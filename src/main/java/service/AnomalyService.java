package service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import model.Alert;
import model.Building;
import model.Meter;
import model.Reading;
import repository.AlertRepository;
import repository.Database;
import repository.MeterRepository;
import repository.ReadingRepository;

/**
 * Detects unusual spikes in daily water consumption by comparing a target day's
 * usage against the trailing N-day average for that meter.
 *
 * <p>Flagged events are always labelled as {@code POSSIBLE_ANOMALY} ("possible anomaly")
 * rather than confirmed leaks, because elevated usage may also reflect valid operational
 * spikes such as hostel refilling or lab testing.
 */
public class AnomalyService {
    public static final double DEFAULT_THRESHOLD_PERCENT = 30.0;
    public static final int DEFAULT_BASELINE_DAYS = 7;
    public static final int DEFAULT_MIN_HISTORY_DAYS = 3;
    public static final String STATUS_POSSIBLE_ANOMALY = "POSSIBLE_ANOMALY";

    private final ReadingRepository readingRepository;
    private final MeterRepository meterRepository;
    private final AlertRepository alertRepository;
    private final Database database;
    private final ConsumptionService consumptionService;

    private double thresholdPercent;
    private int baselineDays;
    private int minHistoryDays;

    public AnomalyService(
        ReadingRepository readingRepository,
        MeterRepository meterRepository,
        ConsumptionService consumptionService
    ) {
        this(readingRepository, meterRepository, null, null, consumptionService, DEFAULT_THRESHOLD_PERCENT);
    }

    public AnomalyService(
        Database database,
        ReadingRepository readingRepository,
        MeterRepository meterRepository,
        AlertRepository alertRepository,
        ConsumptionService consumptionService
    ) {
        this(
            readingRepository,
            meterRepository,
            alertRepository,
            database,
            consumptionService,
            database != null ? database.getAnomalyThresholdPercent() : DEFAULT_THRESHOLD_PERCENT
        );
    }

    private AnomalyService(
        ReadingRepository readingRepository,
        MeterRepository meterRepository,
        AlertRepository alertRepository,
        Database database,
        ConsumptionService consumptionService,
        double initialThresholdPercent
    ) {
        this.readingRepository = Objects.requireNonNull(readingRepository, "readingRepository must not be null");
        this.meterRepository = Objects.requireNonNull(meterRepository, "meterRepository must not be null");
        this.alertRepository = alertRepository;
        this.database = database;
        this.consumptionService = Objects.requireNonNull(consumptionService, "consumptionService must not be null");
        this.thresholdPercent = validatePositiveFinite(initialThresholdPercent, "thresholdPercent");
        this.baselineDays = database != null ? database.getAnomalyBaselineDays() : DEFAULT_BASELINE_DAYS;
        this.minHistoryDays = DEFAULT_MIN_HISTORY_DAYS;
    }

    public synchronized double getThresholdPercent() {
        if (database != null) {
            this.thresholdPercent = database.getAnomalyThresholdPercent();
        }
        return thresholdPercent;
    }

    public synchronized void setThresholdPercent(double thresholdPercent) {
        this.thresholdPercent = validatePositiveFinite(thresholdPercent, "thresholdPercent");
        if (database != null) {
            database.setAnomalyThresholdPercent(this.thresholdPercent);
        }
    }

    public synchronized int getBaselineDays() {
        if (database != null) {
            this.baselineDays = database.getAnomalyBaselineDays();
        }
        return baselineDays;
    }

    public synchronized void setBaselineDays(int baselineDays) {
        if (baselineDays < 1) {
            throw new IllegalArgumentException("baselineDays must be at least 1");
        }
        this.baselineDays = baselineDays;
        if (database != null) {
            database.setAnomalyBaselineDays(baselineDays);
        }
    }

    public int getMinHistoryDays() {
        return minHistoryDays;
    }

    public void setMinHistoryDays(int minHistoryDays) {
        if (minHistoryDays < 1) {
            throw new IllegalArgumentException("minHistoryDays must be at least 1");
        }
        this.minHistoryDays = minHistoryDays;
    }

    /**
     * Evaluates a single meter on {@code date}. Returns an {@link Alert} marked
     * {@code POSSIBLE_ANOMALY} if usage exceeds the trailing baseline average by
     * more than {@link #getThresholdPercent()}, or {@link Optional#empty()} if
     * usage is normal, history is insufficient, or the baseline average is zero.
     */
    public Optional<Alert> detect(int meterId, LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        if (meterId <= 0) {
            return Optional.empty();
        }

        Optional<Meter> meterOpt = meterRepository.findAll().stream()
            .filter(m -> m.getId() == meterId)
            .findFirst();
        if (meterOpt.isPresent() && !meterOpt.get().isActive()) {
            return Optional.empty();
        }
        int buildingId = meterOpt.map(Meter::getBuildingId).orElse(0);
        List<Reading> readings = readingRepository.findByMeter(meterId);
        return evaluateMeterReadings(meterId, buildingId, readings, date);
    }

    /**
     * Runs {@link #detect(int, LocalDate)} and persists the alert if one is triggered
     * and an identical alert for the same meter and date does not already exist.
     */
    public Optional<Alert> detectAndSave(int meterId, LocalDate date) {
        Optional<Alert> detected = detect(meterId, date);
        if (detected.isPresent() && alertRepository != null) {
            Alert alert = detected.get();
            boolean alreadySaved = alertRepository.findByDateRange(date, date).stream()
                .anyMatch(existing -> existing.getMeterId() == meterId && date.equals(existing.getDate()));
            if (!alreadySaved) {
                return Optional.of(alertRepository.save(alert));
            }
        }
        return detected;
    }

    /**
     * Evaluates all active meters on {@code date} concurrently using a bounded thread pool.
     */
    public List<Alert> detectAllForDate(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        List<Meter> activeMeters = meterRepository.findAll().stream()
            .filter(Meter::isActive)
            .toList();
        if (activeMeters.isEmpty()) {
            return List.of();
        }

        Map<Integer, List<Reading>> readingsByMeter = new java.util.LinkedHashMap<>();
        for (Meter meter : activeMeters) {
            readingsByMeter.put(meter.getId(), readingRepository.findByMeter(meter.getId()));
        }

        if (activeMeters.size() == 1) {
            Meter m = activeMeters.get(0);
            return evaluateMeterReadings(m.getId(), m.getBuildingId(), readingsByMeter.get(m.getId()), date)
                .map(List::of)
                .orElse(List.of());
        }

        int threads = Math.min(4, activeMeters.size());
        List<Alert> alerts = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Optional<Alert>>> tasks = new ArrayList<>();
            for (Meter meter : activeMeters) {
                List<Reading> meterReadings = readingsByMeter.get(meter.getId());
                tasks.add(() -> evaluateMeterReadings(meter.getId(), meter.getBuildingId(), meterReadings, date));
            }
            List<Future<Optional<Alert>>> futures = pool.invokeAll(tasks);
            for (Future<Optional<Alert>> future : futures) {
                future.get().ifPresent(alerts::add);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running parallel anomaly detection", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Failed during parallel anomaly detection", e.getCause());
        }

        alerts.sort(Comparator.comparing(Alert::getPercentIncrease).reversed());
        return alerts;
    }

    public List<Alert> detectRange(int meterId, LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return List.of();
        }

        Optional<Meter> meterOpt = meterRepository.findAll().stream()
            .filter(m -> m.getId() == meterId)
            .findFirst();
        if (meterOpt.isPresent() && !meterOpt.get().isActive()) {
            return List.of();
        }
        int buildingId = meterOpt.map(Meter::getBuildingId).orElse(0);
        List<Reading> readings = readingRepository.findByMeter(meterId);

        List<Alert> found = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            evaluateMeterReadings(meterId, buildingId, readings, day).ifPresent(found::add);
        }
        return found;
    }

    public String formatAlertExplanation(Alert alert) {
        return formatAlertExplanation(alert, null, null);
    }

    public String formatAlertExplanation(Alert alert, Meter meter, Building building) {
        Objects.requireNonNull(alert, "alert must not be null");
        String target = buildTargetLabel(alert, meter, building);
        return String.format(
            "Possible anomaly for %s on %s: daily usage of %.1f L was %.1f%% above the %d-day average of %.1f L (threshold: %.1f%%).",
            target,
            alert.getDate(),
            alert.getActualUse(),
            alert.getPercentIncrease(),
            getBaselineDays(),
            alert.getBaselineUse(),
            getThresholdPercent()
        );
    }

    Optional<Alert> evaluateMeterReadings(int meterId, int buildingId, List<Reading> readings, LocalDate date) {
        if (readings == null || readings.size() < 2) {
            return Optional.empty();
        }

        List<Reading> sorted = readings.stream()
            .filter(r -> r != null && r.getReadingDate() != null)
            .sorted(Comparator.comparing(Reading::getReadingDate))
            .toList();
        if (sorted.size() < 2) {
            return Optional.empty();
        }

        LocalDate firstReadingDate = sorted.get(0).getReadingDate();
        NavigableMap<LocalDate, DailyUsageRecord> breakdown = consumptionService.computeDailyBreakdown(sorted);
        DailyUsageRecord targetRecord = breakdown.get(date);
        if (targetRecord == null || !date.isAfter(firstReadingDate)) {
            return Optional.empty();
        }

        double actualUse = targetRecord.litres();
        if (actualUse <= 0.0) {
            return Optional.empty();
        }

        int activeBaselineDays = getBaselineDays();
        LocalDate windowStart = date.minusDays(activeBaselineDays);
        LocalDate windowEnd = date.minusDays(1);
        if (windowEnd.isBefore(firstReadingDate.plusDays(1))) {
            return Optional.empty();
        }

        LocalDate effectiveStart = windowStart.isAfter(firstReadingDate)
            ? windowStart
            : firstReadingDate.plusDays(1);
        if (effectiveStart.isAfter(windowEnd)) {
            return Optional.empty();
        }

        List<DailyUsageRecord> baselineRecords = new ArrayList<>();
        for (DailyUsageRecord rec : breakdown.subMap(effectiveStart, true, windowEnd, true).values()) {
            baselineRecords.add(rec);
        }

        if (baselineRecords.size() < minHistoryDays) {
            return Optional.empty();
        }

        double baselineSum = 0.0;
        for (DailyUsageRecord rec : baselineRecords) {
            baselineSum += rec.litres();
        }
        double baselineAverage = baselineSum / baselineRecords.size();

        // Guard against zero-average baselines (e.g., consecutive equal readings) to avoid Infinity/NaN.
        if (baselineAverage <= 0.0) {
            return Optional.empty();
        }

        double percentIncrease = ((actualUse - baselineAverage) / baselineAverage) * 100.0;
        double activeThreshold = getThresholdPercent();
        if (percentIncrease > activeThreshold) {
            return Optional.of(new Alert(
                0,
                meterId,
                buildingId,
                date,
                actualUse,
                baselineAverage,
                percentIncrease,
                STATUS_POSSIBLE_ANOMALY
            ));
        }
        return Optional.empty();
    }

    private static String buildTargetLabel(Alert alert, Meter meter, Building building) {
        if (building != null && meter != null) {
            return building.getName() + " (" + meter.getMeterCode() + ")";
        }
        if (building != null) {
            return building.getName();
        }
        if (meter != null) {
            return "Meter " + meter.getMeterCode();
        }
        return "Meter #" + alert.getMeterId();
    }

    private static double validatePositiveFinite(double value, String fieldName) {
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new IllegalArgumentException(fieldName + " must be a positive finite number");
        }
        return value;
    }
}
