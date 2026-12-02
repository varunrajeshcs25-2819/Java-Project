package ui.data;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.TreeMap;
import model.Alert;
import model.AreaType;
import model.AuditEntry;
import model.Building;
import model.CanteenMeter;
import model.DepartmentMeter;
import model.HostelMeter;
import model.InvalidReadingException;
import model.LabMeter;
import model.Meter;
import model.Reading;
import report.CsvReadingImporter;
import report.Report;
import report.ReportService;
import service.BuildingConsumption;
import service.RecommendationService;
import service.TrendPoint;
import ui.UiConstants;
import ui.UiFormat;

/**
 * In-memory campus data used while building and demoing the interface.
 * Ten buildings, fourteen meters and about 75 days of daily cumulative
 * readings, with a few days of unusual usage mixed in.
 */
public class MockDataSource implements UiDataSource {

    private static final int DAYS_OF_HISTORY = 75;
    private static final int MIN_BASELINE_POINTS = 5;
    private static final String STATUS_POSSIBLE_ANOMALY = "POSSIBLE_ANOMALY";

    private final List<Building> buildings = new ArrayList<>();
    private final List<Meter> meters = new ArrayList<>();
    private final List<Reading> readings = new ArrayList<>();
    private final List<AuditEntry> auditLog = new ArrayList<>();

    private int nextBuildingId = 1;
    private int nextMeterId = 1;
    private int nextReadingId = 1;
    private int nextAuditId = 1;

    private double thresholdPercent = UiConstants.DEFAULT_THRESHOLD_PERCENT;
    private int baselineDays = UiConstants.DEFAULT_BASELINE_DAYS;

    public MockDataSource() {
        loadDemoData();
    }

    @Override
    public String getSourceLabel() {
        return "Sample data";
    }

    @Override
    public boolean isSampleData() {
        return true;
    }

    @Override
    public LocalDate today() {
        return LocalDate.now();
    }

    // ---------------------------------------------------------------- demo data

    private record BuildingSpec(String name, AreaType type, String notes, int meterCount, double dailyPerMeter) {
    }

    @Override
    public synchronized void loadDemoData() {
        clearAll();
        Random random = new Random(42);

        List<BuildingSpec> specs = List.of(
                new BuildingSpec("Cauvery Hostel", AreaType.HOSTEL, "Men's hostel, 420 residents", 2, 11800),
                new BuildingSpec("Sharavathi Hostel", AreaType.HOSTEL, "Women's hostel, 360 residents", 2, 10400),
                new BuildingSpec("Kabini PG Hostel", AreaType.HOSTEL, "Postgraduate residence", 1, 7600),
                new BuildingSpec("Central Canteen", AreaType.CANTEEN, "Kitchen and dishwashing", 1, 6400),
                new BuildingSpec("North Food Court", AreaType.CANTEEN, "Breakfast and lunch counters", 1, 3900),
                new BuildingSpec("Chemistry Lab Block", AreaType.LAB, "Distillation and cooling lines", 2, 1450),
                new BuildingSpec("Fluid Mechanics Lab", AreaType.LAB, "Test rigs, recirculation tank", 1, 2100),
                new BuildingSpec("CSE Department", AreaType.DEPARTMENT, "Academic block A", 1, 1900),
                new BuildingSpec("Mechanical Department", AreaType.DEPARTMENT, "Lecture halls and workshop", 2, 1600),
                new BuildingSpec("Admin Block", AreaType.DEPARTMENT, "Offices and reception", 1, 950));

        LocalDate end = today();
        LocalDate start = end.minusDays(DAYS_OF_HISTORY - 1L);

        // meter index -> days ago -> multiplier (a few days of unusual usage)
        Map<Integer, Map<Integer, Double>> spikes = new HashMap<>();
        spikes.put(1, Map.of(2, 1.62));
        spikes.put(5, Map.of(9, 1.85));
        spikes.put(7, Map.of(1, 1.58, 23, 1.7));
        spikes.put(10, Map.of(16, 1.66));
        spikes.put(12, Map.of(37, 1.9));

        int meterIndex = 0;
        for (BuildingSpec spec : specs) {
            Building building = new Building(nextBuildingId++, spec.name(), spec.type(), spec.notes());
            buildings.add(building);

            for (int m = 0; m < spec.meterCount(); m++) {
                Meter meter = createMeter(spec.type());
                meter.setId(nextMeterId++);
                meter.setBuildingId(building.getId());
                meter.setMeterCode(String.format("MTR-%03d", meter.getId()));
                meter.setUnit("litres");
                meter.setActive(true);
                meters.add(meter);

                double perMeter = spec.dailyPerMeter() * (0.85 + random.nextDouble() * 0.3);
                double cumulative = Math.round(80_000 + random.nextDouble() * 400_000);
                Map<Integer, Double> meterSpikes = spikes.getOrDefault(meterIndex, Map.of());

                for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
                    if (!day.equals(start)) {
                        int daysAgo = (int) ChronoUnit.DAYS.between(day, end);
                        Double spike = meterSpikes.get(daysAgo);
                        double factor = spike != null ? spike : weekdayFactor(spec.type(), day.getDayOfWeek());
                        double use = perMeter * factor * (0.93 + random.nextDouble() * 0.14);
                        cumulative += Math.round(use);
                    }
                    LocalDateTime recordedAt = day.atTime(8, 30).plusMinutes(random.nextInt(90));
                    readings.add(new Reading(nextReadingId++, meter.getId(), day, cumulative, recordedAt, null));
                }
                meterIndex++;
            }
        }
        seedAuditLog(end);
    }

    @Override
    public synchronized void removeDemoData() {
        clearAll();
    }

    private void clearAll() {
        buildings.clear();
        meters.clear();
        readings.clear();
        auditLog.clear();
        nextBuildingId = 1;
        nextMeterId = 1;
        nextReadingId = 1;
        nextAuditId = 1;
    }

    private static double weekdayFactor(AreaType type, DayOfWeek day) {
        boolean weekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
        if (!weekend) {
            return 1.0;
        }
        return switch (type) {
            case HOSTEL -> 1.06;
            case CANTEEN -> 0.8;
            case LAB, DEPARTMENT -> 0.62;
        };
    }

    private static Meter createMeter(AreaType type) {
        return switch (type) {
            case HOSTEL -> new HostelMeter();
            case LAB -> new LabMeter();
            case CANTEEN -> new CanteenMeter();
            case DEPARTMENT -> new DepartmentMeter();
        };
    }

    private void seedAuditLog(LocalDate end) {
        List<Reading> recent = readings.stream()
                .filter(r -> !r.getReadingDate().isBefore(end.minusDays(3)))
                .sorted(Comparator.comparing(Reading::getRecordedAt))
                .toList();
        for (int i = 0; i < recent.size(); i += 4) {
            Reading r = recent.get(i);
            audit(r.getId(), "ADDED", null, r.getValue(), r.getRecordedAt());
        }
        if (recent.size() > 6) {
            Reading edited = recent.get(5);
            audit(edited.getId(), "EDITED", edited.getValue() - 120, edited.getValue(),
                    edited.getRecordedAt().plusMinutes(42));
        }
    }

    private void audit(int readingId, String action, Double oldValue, Double newValue, LocalDateTime at) {
        auditLog.add(new AuditEntry(nextAuditId++, readingId, action, oldValue, newValue, at));
    }

    // ------------------------------------------------------- buildings & meters

    @Override
    public synchronized List<Building> getBuildings() {
        return new ArrayList<>(buildings);
    }

    @Override
    public synchronized Building saveBuilding(Building building) {
        if (building.getId() == 0) {
            building.setId(nextBuildingId++);
            buildings.add(building);
        } else {
            buildings.replaceAll(b -> b.getId() == building.getId() ? building : b);
        }
        return building;
    }

    @Override
    public synchronized void deleteBuilding(int buildingId) {
        List<Integer> meterIds = meters.stream()
                .filter(m -> m.getBuildingId() == buildingId)
                .map(Meter::getId)
                .toList();
        readings.removeIf(r -> meterIds.contains(r.getMeterId()));
        meters.removeIf(m -> m.getBuildingId() == buildingId);
        buildings.removeIf(b -> b.getId() == buildingId);
    }

    @Override
    public synchronized List<Meter> getMeters() {
        return new ArrayList<>(meters);
    }

    @Override
    public synchronized List<Meter> getMetersForBuilding(int buildingId) {
        return meters.stream().filter(m -> m.getBuildingId() == buildingId).toList();
    }

    @Override
    public synchronized Meter saveMeter(Meter meter) {
        if (meter.getId() == 0) {
            meter.setId(nextMeterId++);
            meters.add(meter);
        } else {
            meters.replaceAll(m -> m.getId() == meter.getId() ? meter : m);
        }
        return meter;
    }

    // ----------------------------------------------------------------- readings

    @Override
    public synchronized List<Reading> getReadings(LocalDate from, LocalDate to) {
        return readings.stream()
                .filter(r -> from == null || !r.getReadingDate().isBefore(from))
                .filter(r -> to == null || !r.getReadingDate().isAfter(to))
                .sorted(Comparator.comparing(Reading::getReadingDate).reversed()
                        .thenComparing(Reading::getMeterId))
                .toList();
    }

    @Override
    public synchronized Optional<Reading> getPreviousReading(int meterId, LocalDate date) {
        return readings.stream()
                .filter(r -> r.getMeterId() == meterId && r.getReadingDate().isBefore(date))
                .max(Comparator.comparing(Reading::getReadingDate));
    }

    @Override
    public synchronized Reading addReading(Reading reading) {
        validate(reading);
        reading.setId(nextReadingId++);
        if (reading.getRecordedAt() == null) {
            reading.setRecordedAt(LocalDateTime.now());
        }
        readings.add(reading);
        audit(reading.getId(), "ADDED", null, reading.getValue(), LocalDateTime.now());
        return reading;
    }

    @Override
    public synchronized void updateReading(Reading reading) {
        validate(reading);
        for (int i = 0; i < readings.size(); i++) {
            Reading existing = readings.get(i);
            if (existing.getId() == reading.getId()) {
                audit(reading.getId(), "EDITED", existing.getValue(), reading.getValue(), LocalDateTime.now());
                readings.set(i, reading);
                return;
            }
        }
        throw new InvalidReadingException("That reading no longer exists.");
    }

    @Override
    public synchronized void deleteReading(int readingId) {
        readings.stream().filter(r -> r.getId() == readingId).findFirst().ifPresent(r -> {
            readings.remove(r);
            audit(readingId, "DELETED", r.getValue(), null, LocalDateTime.now());
        });
    }

    private void validate(Reading reading) {
        if (reading == null) {
            throw new InvalidReadingException(InvalidReadingException.Reason.NULL_READING, "Reading is missing.");
        }
        if (meters.stream().noneMatch(m -> m.getId() == reading.getMeterId())) {
            throw new InvalidReadingException(InvalidReadingException.Reason.INVALID_METER, "Choose a meter.");
        }
        LocalDate date = reading.getReadingDate();
        if (date == null) {
            throw new InvalidReadingException(InvalidReadingException.Reason.MISSING_DATE, "Choose a reading date.");
        }
        if (date.isAfter(today())) {
            throw new InvalidReadingException(InvalidReadingException.Reason.FUTURE_DATE,
                    "Reading date can't be in the future.");
        }
        double value = reading.getValue();
        if (!Double.isFinite(value)) {
            throw new InvalidReadingException(InvalidReadingException.Reason.NON_FINITE_VALUE,
                    "Enter a valid number.");
        }
        if (value < 0) {
            throw new InvalidReadingException(InvalidReadingException.Reason.NEGATIVE_VALUE,
                    "Meter reading can't be negative.");
        }
        List<Reading> sameMeter = readings.stream()
                .filter(r -> r.getMeterId() == reading.getMeterId() && r.getId() != reading.getId())
                .toList();
        if (sameMeter.stream().anyMatch(r -> r.getReadingDate().equals(date))) {
            throw new InvalidReadingException(InvalidReadingException.Reason.DUPLICATE_DATE,
                    "This meter already has a reading on " + UiFormat.date(date) + ".");
        }
        sameMeter.stream()
                .filter(r -> r.getReadingDate().isBefore(date))
                .max(Comparator.comparing(Reading::getReadingDate))
                .filter(prev -> value < prev.getValue())
                .ifPresent(prev -> {
                    throw new InvalidReadingException(InvalidReadingException.Reason.LOWER_THAN_PREVIOUS,
                            "Lower than the previous reading (" + UiFormat.litres(prev.getValue(), false)
                                    + " on " + UiFormat.date(prev.getReadingDate()) + "). Meter values only go up.");
                });
        sameMeter.stream()
                .filter(r -> r.getReadingDate().isAfter(date))
                .min(Comparator.comparing(Reading::getReadingDate))
                .filter(next -> value > next.getValue())
                .ifPresent(next -> {
                    throw new InvalidReadingException(InvalidReadingException.Reason.HIGHER_THAN_NEXT,
                            "Higher than the next reading (" + UiFormat.litres(next.getValue(), false)
                                    + " on " + UiFormat.date(next.getReadingDate()) + ").");
                });
    }

    // -------------------------------------------------------------- consumption

    private Map<Integer, TreeMap<LocalDate, Double>> readingsByMeter() {
        Map<Integer, TreeMap<LocalDate, Double>> byMeter = new HashMap<>();
        for (Reading r : readings) {
            byMeter.computeIfAbsent(r.getMeterId(), k -> new TreeMap<>()).put(r.getReadingDate(), r.getValue());
        }
        return byMeter;
    }

    /** Use on a day = (reading - previous reading), spread evenly if days were skipped. */
    private static double dailyUse(TreeMap<LocalDate, Double> series, LocalDate day) {
        if (series == null) {
            return 0;
        }
        Double value = series.get(day);
        Map.Entry<LocalDate, Double> prev = series.lowerEntry(day);
        if (value == null || prev == null) {
            return 0;
        }
        long gap = ChronoUnit.DAYS.between(prev.getKey(), day);
        return Math.max(0, (value - prev.getValue()) / Math.max(1, gap));
    }

    private double campusUse(Map<Integer, TreeMap<LocalDate, Double>> byMeter, LocalDate day) {
        double total = 0;
        for (TreeMap<LocalDate, Double> series : byMeter.values()) {
            total += dailyUse(series, day);
        }
        return total;
    }

    @Override
    public synchronized double getTodayTotal() {
        return campusUse(readingsByMeter(), today());
    }

    @Override
    public synchronized double getMonthToDateTotal() {
        Map<Integer, TreeMap<LocalDate, Double>> byMeter = readingsByMeter();
        double total = 0;
        for (LocalDate d = today().withDayOfMonth(1); !d.isAfter(today()); d = d.plusDays(1)) {
            total += campusUse(byMeter, d);
        }
        return total;
    }

    @Override
    public synchronized List<TrendPoint> getDailyTrend(LocalDate from, LocalDate to) {
        Map<Integer, TreeMap<LocalDate, Double>> byMeter = readingsByMeter();
        List<TrendPoint> points = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            points.add(new TrendPoint(d, campusUse(byMeter, d)));
        }
        return points;
    }

    @Override
    public synchronized List<BuildingUsage> compareBuildings(LocalDate from, LocalDate to) {
        Map<Integer, TreeMap<LocalDate, Double>> byMeter = readingsByMeter();
        Map<Integer, Double> totals = new HashMap<>();
        for (Meter meter : meters) {
            double sum = 0;
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                sum += dailyUse(byMeter.get(meter.getId()), d);
            }
            totals.merge(meter.getBuildingId(), sum, Double::sum);
        }
        double campus = totals.values().stream().mapToDouble(Double::doubleValue).sum();
        return buildings.stream()
                .map(b -> {
                    double t = totals.getOrDefault(b.getId(), 0.0);
                    return new BuildingUsage(b.getId(), b.getName(), b.getAreaType(), t,
                            campus == 0 ? 0 : t * 100.0 / campus);
                })
                .sorted(Comparator.comparingDouble(BuildingUsage::totalLitres).reversed())
                .toList();
    }

    // ------------------------------------------------------------------- alerts

    @Override
    public synchronized List<Alert> getAlerts(LocalDate from, LocalDate to) {
        Map<Integer, TreeMap<LocalDate, Double>> byMeter = readingsByMeter();
        List<Alert> alerts = new ArrayList<>();
        int id = 1;
        for (Meter meter : meters) {
            TreeMap<LocalDate, Double> series = byMeter.get(meter.getId());
            if (series == null) {
                continue;
            }
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                double actual = dailyUse(series, d);
                if (actual <= 0) {
                    continue;
                }
                double sum = 0;
                int count = 0;
                for (int back = 1; back <= baselineDays; back++) {
                    double use = dailyUse(series, d.minusDays(back));
                    if (use > 0) {
                        sum += use;
                        count++;
                    }
                }
                if (count < MIN_BASELINE_POINTS) {
                    continue;
                }
                double baseline = sum / count;
                double increase = (actual - baseline) * 100.0 / baseline;
                if (increase >= thresholdPercent) {
                    alerts.add(new Alert(id++, meter.getId(), meter.getBuildingId(), d,
                            actual, baseline, increase, STATUS_POSSIBLE_ANOMALY));
                }
            }
        }
        alerts.sort(Comparator.comparing(Alert::getDate).reversed());
        return alerts;
    }

    @Override
    public synchronized String explainAlert(Alert alert) {
        return String.format("Possible anomaly: %s vs %d-day avg %s (+%.0f%%)",
                UiFormat.litres(alert.getActualUse(), false),
                baselineDays,
                UiFormat.litres(alert.getBaselineUse(), false),
                alert.getPercentIncrease());
    }

    // ------------------------------------------------------------ history/settings

    @Override
    public synchronized List<AuditEntry> getAuditLog() {
        List<AuditEntry> copy = new ArrayList<>(auditLog);
        copy.sort(Comparator.comparing(AuditEntry::getTimestamp).reversed());
        return copy;
    }

    @Override
    public synchronized double getThresholdPercent() {
        return thresholdPercent;
    }

    @Override
    public synchronized void setThresholdPercent(double percent) {
        this.thresholdPercent = percent;
    }

    @Override
    public synchronized int getBaselineDays() {
        return baselineDays;
    }

    @Override
    public synchronized void setBaselineDays(int days) {
        this.baselineDays = days;
    }

    @Override
    public synchronized CsvReadingImporter.ImportResult importReadingsCsv(Path csvPath) throws IOException {
        String content = Files.readString(csvPath, StandardCharsets.UTF_8);
        List<String> lines = CsvReadingImporter.splitLines(content);
        Map<String, Meter> metersByCode = new HashMap<>();
        for (Meter m : meters) {
            if (m.getMeterCode() != null) {
                metersByCode.put(m.getMeterCode().trim().toUpperCase(Locale.ROOT), m);
            }
        }
        List<CsvReadingImporter.RowResult> results = new ArrayList<>();
        int accepted = 0;
        int rejected = 0;
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i).trim();
            if (raw.isEmpty()) {
                continue;
            }
            List<String> cells = CsvReadingImporter.parseCsvRow(raw);
            if (i == 0 && !cells.isEmpty() && cells.get(0).trim().toLowerCase(Locale.ROOT).startsWith("meter")) {
                continue;
            }
            if (cells.size() < 3) {
                rejected++;
                results.add(new CsvReadingImporter.RowResult(i + 1, "", "", "", false,
                        "Expected meterCode,readingDate,value"));
                continue;
            }
            String code = cells.get(0).trim();
            String dateStr = cells.get(1).trim();
            String valStr = cells.get(2).trim();
            String note = cells.size() >= 4 ? cells.get(3).trim() : "Imported via CSV";
            Meter meter = metersByCode.get(code.toUpperCase(Locale.ROOT));
            if (meter == null) {
                rejected++;
                results.add(new CsvReadingImporter.RowResult(i + 1, code, dateStr, valStr, false,
                        "Unknown meter code: " + code));
                continue;
            }
            try {
                LocalDate date = LocalDate.parse(dateStr);
                double val = Double.parseDouble(valStr);
                addReading(new Reading(0, meter.getId(), date, val, LocalDateTime.now(), note));
                accepted++;
                results.add(new CsvReadingImporter.RowResult(i + 1, code, dateStr, valStr, true, "Accepted"));
            } catch (DateTimeParseException | NumberFormatException | InvalidReadingException e) {
                rejected++;
                results.add(new CsvReadingImporter.RowResult(i + 1, code, dateStr, valStr, false, e.getMessage()));
            }
        }
        return new CsvReadingImporter.ImportResult(accepted + rejected, accepted, rejected, results);
    }

    @Override
    public synchronized Report generateReport(LocalDate from, LocalDate to) {
        List<TrendPoint> trend = getDailyTrend(from, to);
        double total = trend.stream().mapToDouble(TrendPoint::getLitres).sum();
        double dailyAvg = trend.isEmpty() ? 0.0 : total / trend.size();
        TrendPoint peak = total > 0.0
                ? trend.stream().max(Comparator.comparingDouble(TrendPoint::getLitres)).orElse(null)
                : null;

        long days = Math.max(1L, ChronoUnit.DAYS.between(from, to) + 1L);
        Map<Integer, Building> buildingMap = new HashMap<>();
        for (Building b : buildings) {
            buildingMap.put(b.getId(), b);
        }
        Map<Integer, String> meterCodes = new HashMap<>();
        for (Meter m : meters) {
            meterCodes.put(m.getId(), m.getMeterCode());
        }

        List<BuildingUsage> usages = compareBuildings(from, to);
        List<BuildingConsumption> ranked = new ArrayList<>(usages.size());
        for (int i = 0; i < usages.size(); i++) {
            BuildingUsage u = usages.get(i);
            Building b = buildingMap.getOrDefault(u.buildingId(),
                    new Building(u.buildingId(), u.buildingName(), u.areaType(), ""));
            ranked.add(new BuildingConsumption(i + 1, b, u.totalLitres(), u.totalLitres() / days, u.sharePercent()));
        }

        List<Alert> rawAlerts = getAlerts(from, to);
        List<Report.AlertLine> alertLines = rawAlerts.stream()
                .sorted(Comparator.comparing(Alert::getDate))
                .map(a -> {
                    Building b = buildingMap.get(a.getBuildingId());
                    String bName = b != null ? b.getName() : "Unknown";
                    String mCode = meterCodes.getOrDefault(a.getMeterId(), "#" + a.getMeterId());
                    return new Report.AlertLine(a.getDate(), bName, mCode, a.getActualUse(),
                            a.getBaselineUse(), a.getPercentIncrease(), a.getStatus(), explainAlert(a));
                })
                .toList();

        RecommendationService recService = new RecommendationService();
        return new Report(
                from,
                to,
                LocalDateTime.now(),
                total,
                dailyAvg,
                peak,
                ranked,
                ReportService.summarizeAreas(ranked, total),
                alertLines,
                recService.getCampusRecommendations(ranked, rawAlerts),
                Report.DEFAULT_ANOMALY_NOTE);
    }
}
