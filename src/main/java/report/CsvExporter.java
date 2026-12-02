package report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import report.Report.AlertLine;
import report.Report.AreaSummary;
import service.BuildingConsumption;
import service.Recommendation;

/**
 * Exports a {@link Report} to RFC-4180 compliant CSV with a metadata header
 * and clearly separated sections for buildings, area types, alerts, and suggestions.
 */
public class CsvExporter {
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public void export(Report report, Path targetPath) throws IOException {
        Objects.requireNonNull(report, "report must not be null");
        Objects.requireNonNull(targetPath, "targetPath must not be null");
        Path resolved = targetPath.toAbsolutePath();
        if (resolved.getParent() != null) {
            Files.createDirectories(resolved.getParent());
        }
        Files.writeString(resolved, toCsv(report), StandardCharsets.UTF_8);
    }

    public String toCsv(Report report) {
        Objects.requireNonNull(report, "report must not be null");
        StringBuilder csv = new StringBuilder();

        appendRow(csv, "Campus Water Conservation & Consumption Report");
        appendRow(csv, "From", report.getFrom().toString());
        appendRow(csv, "To", report.getTo().toString());
        appendRow(csv, "Generated On", DATE_TIME_FMT.format(report.getGeneratedAt()));
        appendRow(csv, "Total Consumption (L)", formatWhole(report.getTotalLitres()));
        appendRow(csv, "Daily Average (L)", formatDecimal(report.getDailyAverage()));
        if (report.getPeakDay() != null) {
            appendRow(
                csv,
                "Peak Day",
                report.getPeakDay().getDate().toString(),
                formatWhole(report.getPeakDay().getLitres()) + " L"
            );
        } else {
            appendRow(csv, "Peak Day", "None");
        }
        appendRow(csv, "Alert Disclaimer", report.getAnomalyNote());
        csv.append('\n');

        appendRow(csv, "Building Totals");
        appendRow(csv, "Rank", "Building", "Area Type", "Total Litres", "Daily Average (L)", "Share %");
        for (BuildingConsumption bc : report.getBuildingTotals()) {
            appendRow(
                csv,
                String.valueOf(bc.getRank()),
                bc.getBuildingName(),
                bc.getAreaType() != null ? bc.getAreaType().name() : "",
                formatDecimal(bc.getTotalLitres()),
                formatDecimal(bc.getAverageDailyLitres()),
                formatOneDecimal(bc.getSharePercent())
            );
        }
        csv.append('\n');

        appendRow(csv, "Highest-Use Areas");
        appendRow(csv, "Area Type", "Total Litres", "Share %");
        for (AreaSummary area : report.getHighestUseAreas()) {
            appendRow(
                csv,
                area.areaType().name(),
                formatDecimal(area.totalLitres()),
                formatOneDecimal(area.sharePercent())
            );
        }
        csv.append('\n');

        appendRow(csv, "Possible Anomalies");
        appendRow(csv, "Date", "Building", "Meter", "Actual Use (L)", "Baseline Avg (L)", "Increase %", "Status", "Explanation");
        for (AlertLine alert : report.getAlerts()) {
            appendRow(
                csv,
                alert.date().toString(),
                alert.buildingName(),
                alert.meterCode(),
                formatDecimal(alert.actualUse()),
                formatDecimal(alert.baselineUse()),
                formatOneDecimal(alert.percentIncrease()),
                alert.status(),
                alert.explanation()
            );
        }
        csv.append('\n');

        appendRow(csv, "Conservation Recommendations");
        appendRow(csv, "Priority", "Area Type", "Title", "Description");
        for (Recommendation rec : report.getRecommendations()) {
            appendRow(
                csv,
                rec.getPriority().name(),
                rec.getAreaType() != null ? rec.getAreaType().name() : "CAMPUS",
                rec.getTitle(),
                rec.getDescription()
            );
        }

        return csv.toString();
    }

    public static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",")
            || value.contains("\"")
            || value.contains("\n")
            || value.contains("\r")
            || (!value.isEmpty() && (Character.isWhitespace(value.charAt(0))
                || Character.isWhitespace(value.charAt(value.length() - 1))));
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static void appendRow(StringBuilder sb, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(cells[i]));
        }
        sb.append('\n');
    }

    private static String formatWhole(double value) {
        return String.valueOf(Math.round(value));
    }

    private static String formatOneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String formatDecimal(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
