package report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import model.Meter;
import model.Reading;
import repository.MeterRepository;
import repository.ReadingRepository;
import service.ValidationResult;
import service.ValidationService;

/**
 * Simulated meter feed importer: parses a CSV file of meter readings
 * ({@code meterCode,readingDate,value[,note]}), validates every row through
 * {@link ValidationService}, saves valid readings, and returns a per-row
 * acceptance/rejection summary.
 */
public class CsvReadingImporter {

    public record RowResult(
        int lineNumber,
        String meterCode,
        String rawDate,
        String rawValue,
        boolean accepted,
        String reason
    ) {
    }

    public record ImportResult(
        int totalRows,
        int acceptedCount,
        int rejectedCount,
        List<RowResult> rows
    ) {
    }

    private final MeterRepository meterRepository;
    private final ReadingRepository readingRepository;
    private final ValidationService validationService;

    public CsvReadingImporter(
        MeterRepository meterRepository,
        ReadingRepository readingRepository,
        ValidationService validationService
    ) {
        this.meterRepository = Objects.requireNonNull(meterRepository, "meterRepository must not be null");
        this.readingRepository = Objects.requireNonNull(readingRepository, "readingRepository must not be null");
        this.validationService = Objects.requireNonNull(validationService, "validationService must not be null");
    }

    public ImportResult importFile(Path csvPath) throws IOException {
        Objects.requireNonNull(csvPath, "csvPath must not be null");
        String content = Files.readString(csvPath, StandardCharsets.UTF_8);
        return importCsvContent(content);
    }

    public ImportResult importCsvContent(String csvContent) {
        Objects.requireNonNull(csvContent, "csvContent must not be null");

        Map<String, Meter> metersByCode = new HashMap<>();
        for (Meter meter : meterRepository.findAll()) {
            if (meter.getMeterCode() != null) {
                metersByCode.put(meter.getMeterCode().trim().toUpperCase(Locale.ROOT), meter);
            }
        }

        List<String> lines = splitLines(csvContent);
        List<RowResult> results = new ArrayList<>();
        int accepted = 0;
        int rejected = 0;

        for (int i = 0; i < lines.size(); i++) {
            int lineNumber = i + 1;
            String rawLine = lines.get(i).trim();
            if (rawLine.isEmpty()) {
                continue;
            }
            List<String> cells = parseCsvRow(rawLine);
            if (lineNumber == 1 && isHeaderRow(cells)) {
                continue;
            }

            if (cells.size() < 3) {
                rejected++;
                results.add(new RowResult(
                    lineNumber,
                    !cells.isEmpty() ? cells.get(0) : "",
                    cells.size() > 1 ? cells.get(1) : "",
                    "",
                    false,
                    "Expected at least 3 columns: meterCode, readingDate (YYYY-MM-DD), value."
                ));
                continue;
            }

            String meterCode = cells.get(0).trim();
            String rawDate = cells.get(1).trim();
            String rawValue = cells.get(2).trim();
            String note = cells.size() >= 4 ? cells.get(3).trim() : "Imported via CSV";

            Meter meter = metersByCode.get(meterCode.toUpperCase(Locale.ROOT));
            if (meter == null) {
                rejected++;
                results.add(new RowResult(
                    lineNumber, meterCode, rawDate, rawValue, false,
                    "Unknown meter code: " + meterCode
                ));
                continue;
            }

            LocalDate date;
            try {
                date = LocalDate.parse(rawDate);
            } catch (DateTimeParseException e) {
                rejected++;
                results.add(new RowResult(
                    lineNumber, meterCode, rawDate, rawValue, false,
                    "Invalid date '" + rawDate + "' (expected YYYY-MM-DD)."
                ));
                continue;
            }

            double value;
            try {
                value = Double.parseDouble(rawValue);
            } catch (NumberFormatException e) {
                rejected++;
                results.add(new RowResult(
                    lineNumber, meterCode, rawDate, rawValue, false,
                    "Invalid numeric reading '" + rawValue + "'."
                ));
                continue;
            }

            Reading candidate = new Reading(0, meter.getId(), date, value, LocalDateTime.now(), note);
            ValidationResult validation = validationService.validateForCreate(candidate);
            if (!validation.isValid()) {
                rejected++;
                results.add(new RowResult(
                    lineNumber, meterCode, rawDate, rawValue, false, validation.getMessage()
                ));
                continue;
            }

            readingRepository.save(candidate);
            accepted++;
            results.add(new RowResult(lineNumber, meterCode, rawDate, rawValue, true, "Accepted"));
        }

        return new ImportResult(accepted + rejected, accepted, rejected, results);
    }

    private static boolean isHeaderRow(List<String> cells) {
        if (cells.isEmpty()) {
            return false;
        }
        String first = cells.get(0).trim().toLowerCase(Locale.ROOT);
        return first.equals("metercode") || first.equals("meter_code") || first.equals("meter");
    }

    public static List<String> splitLines(String content) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
                current.append(ch);
            } else if ((ch == '\n' || ch == '\r') && !inQuotes) {
                if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                    i++;
                }
                lines.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    public static List<String> parseCsvRow(String row) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < row.length(); i++) {
            char ch = row.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < row.length() && row.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                inQuotes = true;
            } else if (ch == ',') {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString());
        return cells;
    }
}
