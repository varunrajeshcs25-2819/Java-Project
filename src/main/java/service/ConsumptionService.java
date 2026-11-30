package service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import model.AreaType;
import model.Building;
import model.Meter;
import model.Reading;
import repository.BuildingRepository;
import repository.MeterRepository;
import repository.ReadingRepository;

/**
 * Domain service that derives daily, weekly, monthly, and comparative water
 * consumption metrics from cumulative meter readings.
 *
 * <p><strong>Gap handling policy:</strong> When two consecutive readings for a
 * meter are more than one day apart (e.g., missed weekend or holiday logs),
 * the cumulative difference {@code current - previous} is spread evenly across
 * the elapsed days {@code (previousDate, currentDate]} and flagged with
 * {@code estimatedFromGap = true}. This preserves exact total consumption
 * without creating artificial spikes on the first day back.
 */
public class ConsumptionService implements ConsumptionCalculator {
    public static final int DAYS_IN_WEEK_WINDOW = 7;

    private final BuildingRepository buildingRepository;
    private final MeterRepository meterRepository;
    private final ReadingRepository readingRepository;
    private final Clock clock;

    public ConsumptionService(
        BuildingRepository buildingRepository,
        MeterRepository meterRepository,
        ReadingRepository readingRepository
    ) {
        this(buildingRepository, meterRepository, readingRepository, Clock.systemDefaultZone());
    }

    public ConsumptionService(
        BuildingRepository buildingRepository,
        MeterRepository meterRepository,
        ReadingRepository readingRepository,
        Clock clock
    ) {
        this.buildingRepository = Objects.requireNonNull(buildingRepository, "buildingRepository must not be null");
        this.meterRepository = Objects.requireNonNull(meterRepository, "meterRepository must not be null");
        this.readingRepository = Objects.requireNonNull(readingRepository, "readingRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public double dailyUsage(int meterId, LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        NavigableMap<LocalDate, DailyUsageRecord> breakdown = computeDailyBreakdown(readingRepository.findByMeter(meterId));
        DailyUsageRecord record = breakdown.get(date);
        return record != null ? record.litres() : 0.0;
    }

    public double dailyUsage(Building building, LocalDate date) {
        Objects.requireNonNull(building, "building must not be null");
        return dailyUsageForBuilding(building.getId(), date);
    }

    public double dailyUsageForBuilding(int buildingId, LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        List<Meter> meters = meterRepository.findByBuilding(buildingId);
        return sumMetersInRange(meters, date, date);
    }

    @Override
    public double dailyUsage(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        return campusUsageInRange(date, date);
    }

    public double todayTotal() {
        return todayTotal(LocalDate.now(clock));
    }

    public double todayTotal(LocalDate today) {
        return dailyUsage(today);
    }

    @Override
    public double weeklyUsage(int meterId, LocalDate weekEndDate) {
        Objects.requireNonNull(weekEndDate, "weekEndDate must not be null");
        LocalDate from = weekEndDate.minusDays(DAYS_IN_WEEK_WINDOW - 1L);
        return usageInRange(meterId, from, weekEndDate);
    }

    @Override
    public double weeklyUsage(LocalDate weekEndDate) {
        Objects.requireNonNull(weekEndDate, "weekEndDate must not be null");
        LocalDate from = weekEndDate.minusDays(DAYS_IN_WEEK_WINDOW - 1L);
        return campusUsageInRange(from, weekEndDate);
    }

    public double weeklyUsageForBuilding(int buildingId, LocalDate weekEndDate) {
        Objects.requireNonNull(weekEndDate, "weekEndDate must not be null");
        LocalDate from = weekEndDate.minusDays(DAYS_IN_WEEK_WINDOW - 1L);
        return usageInRangeForBuilding(buildingId, from, weekEndDate);
    }

    public Map<LocalDate, Double> weeklyBreakdown(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return Collections.emptyMap();
        }

        Map<LocalDate, Double> grouped = new LinkedHashMap<>();
        for (TrendPoint point : trend(from, to)) {
            LocalDate weekStart = point.date().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            grouped.merge(weekStart, point.litres(), Double::sum);
        }
        return grouped;
    }

    @Override
    public double monthlyUsage(int meterId, YearMonth month) {
        Objects.requireNonNull(month, "month must not be null");
        return usageInRange(meterId, month.atDay(1), month.atEndOfMonth());
    }

    @Override
    public double monthlyUsage(YearMonth month) {
        Objects.requireNonNull(month, "month must not be null");
        return campusUsageInRange(month.atDay(1), month.atEndOfMonth());
    }

    public double monthlyUsageForBuilding(int buildingId, YearMonth month) {
        Objects.requireNonNull(month, "month must not be null");
        return usageInRangeForBuilding(buildingId, month.atDay(1), month.atEndOfMonth());
    }

    public Map<YearMonth, Double> monthlyBreakdown(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return Collections.emptyMap();
        }

        Map<YearMonth, Double> grouped = new LinkedHashMap<>();
        for (TrendPoint point : trend(from, to)) {
            YearMonth month = YearMonth.from(point.date());
            grouped.merge(month, point.litres(), Double::sum);
        }
        return grouped;
    }

    public double monthToDateTotal() {
        return monthToDateTotal(LocalDate.now(clock));
    }

    public double monthToDateTotal(LocalDate asOfDate) {
        Objects.requireNonNull(asOfDate, "asOfDate must not be null");
        LocalDate monthStart = asOfDate.withDayOfMonth(1);
        return campusUsageInRange(monthStart, asOfDate);
    }

    @Override
    public double usageInRange(int meterId, LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return 0.0;
        }
        NavigableMap<LocalDate, DailyUsageRecord> breakdown = computeDailyBreakdown(readingRepository.findByMeter(meterId));
        return sumBreakdownInRange(breakdown, from, to);
    }

    public double usageInRangeForBuilding(int buildingId, LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return 0.0;
        }
        List<Meter> meters = meterRepository.findByBuilding(buildingId);
        return sumMetersInRange(meters, from, to);
    }

    public double campusUsageInRange(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return 0.0;
        }
        List<Meter> meters = meterRepository.findAll();
        return sumMetersInRange(meters, from, to);
    }

    /**
     * Compares all registered buildings over {@code [from, to]} and returns them
     * ranked from highest to lowest total consumption.
     */
    public List<BuildingConsumption> compareBuildings(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return List.of();
        }

        List<Building> buildings = buildingRepository.findAll();
        if (buildings.isEmpty()) {
            return List.of();
        }

        Map<Integer, NavigableMap<LocalDate, DailyUsageRecord>> meterBreakdowns = computeAllMeterBreakdownsParallel(
            meterRepository.findAll()
        );
        Map<Integer, List<Meter>> metersByBuilding = new HashMap<>();
        for (Meter meter : meterRepository.findAll()) {
            metersByBuilding.computeIfAbsent(meter.getBuildingId(), k -> new ArrayList<>()).add(meter);
        }

        long daysCount = ChronoUnit.DAYS.between(from, to) + 1;
        Map<Building, Double> totals = new LinkedHashMap<>();
        double campusTotal = 0.0;

        for (Building building : buildings) {
            double buildingTotal = 0.0;
            for (Meter meter : metersByBuilding.getOrDefault(building.getId(), List.of())) {
                NavigableMap<LocalDate, DailyUsageRecord> breakdown = meterBreakdowns.get(meter.getId());
                if (breakdown != null) {
                    buildingTotal += sumBreakdownInRange(breakdown, from, to);
                }
            }
            totals.put(building, buildingTotal);
            campusTotal += buildingTotal;
        }

        List<Map.Entry<Building, Double>> sorted = totals.entrySet().stream()
            .sorted(Map.Entry.<Building, Double>comparingByValue(Comparator.reverseOrder())
                .thenComparing(e -> e.getKey().getName(), String.CASE_INSENSITIVE_ORDER))
            .toList();

        List<BuildingConsumption> ranked = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            Building building = sorted.get(i).getKey();
            double total = sorted.get(i).getValue();
            double avgDaily = total / daysCount;
            double sharePct = campusTotal > 0.0 ? (total / campusTotal) * 100.0 : 0.0;
            ranked.add(new BuildingConsumption(i + 1, building, total, avgDaily, sharePct));
        }
        return ranked;
    }

    public Optional<BuildingConsumption> topConsumingBuilding(LocalDate from, LocalDate to) {
        List<BuildingConsumption> ranked = compareBuildings(from, to);
        return ranked.isEmpty() ? Optional.empty() : Optional.of(ranked.get(0));
    }

    public Map<AreaType, Double> usageByAreaType(LocalDate from, LocalDate to) {
        Map<AreaType, Double> totals = new EnumMap<>(AreaType.class);
        for (AreaType type : AreaType.values()) {
            totals.put(type, 0.0);
        }
        for (BuildingConsumption bc : compareBuildings(from, to)) {
            if (bc.getAreaType() != null) {
                totals.merge(bc.getAreaType(), bc.getTotalLitres(), Double::sum);
            }
        }
        return totals;
    }

    @Override
    public List<TrendPoint> trend(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return List.of();
        }
        Map<Integer, NavigableMap<LocalDate, DailyUsageRecord>> breakdowns = computeAllMeterBreakdownsParallel(
            meterRepository.findAll()
        );
        return buildTrendFromBreakdowns(breakdowns.values(), from, to);
    }

    public List<TrendPoint> trend(int buildingId, LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return List.of();
        }
        Map<Integer, NavigableMap<LocalDate, DailyUsageRecord>> breakdowns = computeAllMeterBreakdownsParallel(
            meterRepository.findByBuilding(buildingId)
        );
        return buildTrendFromBreakdowns(breakdowns.values(), from, to);
    }

    public List<TrendPoint> meterTrend(int meterId, LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            return List.of();
        }
        NavigableMap<LocalDate, DailyUsageRecord> breakdown = computeDailyBreakdown(readingRepository.findByMeter(meterId));
        return buildTrendFromBreakdowns(List.of(breakdown), from, to);
    }

    /**
     * Converts a meter's chronological cumulative readings into per-day usage records.
     * The very first reading establishes the baseline counter (0.0 usage on that date).
     * Multi-day gaps between readings are distributed evenly across {@code (prevDate, currDate]}.
     */
    public NavigableMap<LocalDate, DailyUsageRecord> computeDailyBreakdown(List<Reading> rawReadings) {
        NavigableMap<LocalDate, DailyUsageRecord> dailyMap = new TreeMap<>();
        if (rawReadings == null || rawReadings.isEmpty()) {
            return dailyMap;
        }

        List<Reading> sorted = rawReadings.stream()
            .filter(r -> r != null && r.getReadingDate() != null)
            .sorted(Comparator.comparing(Reading::getReadingDate))
            .toList();

        if (sorted.isEmpty()) {
            return dailyMap;
        }

        Reading previous = sorted.get(0);
        dailyMap.put(previous.getReadingDate(), new DailyUsageRecord(previous.getReadingDate(), 0.0, false, 1));

        for (int i = 1; i < sorted.size(); i++) {
            Reading current = sorted.get(i);
            long spanDays = ChronoUnit.DAYS.between(previous.getReadingDate(), current.getReadingDate());
            if (spanDays <= 0) {
                continue;
            }
            double delta = Math.max(0.0, current.getValue() - previous.getValue());
            double perDay = delta / spanDays;
            boolean gapSpread = spanDays > 1;
            for (long offset = 1; offset <= spanDays; offset++) {
                LocalDate day = previous.getReadingDate().plusDays(offset);
                dailyMap.put(day, new DailyUsageRecord(day, perDay, gapSpread, (int) spanDays));
            }
            previous = current;
        }
        return dailyMap;
    }

    private double sumMetersInRange(List<Meter> meters, LocalDate from, LocalDate to) {
        if (meters.isEmpty() || from.isAfter(to)) {
            return 0.0;
        }
        Map<Integer, NavigableMap<LocalDate, DailyUsageRecord>> breakdowns = computeAllMeterBreakdownsParallel(meters);
        double total = 0.0;
        for (NavigableMap<LocalDate, DailyUsageRecord> breakdown : breakdowns.values()) {
            total += sumBreakdownInRange(breakdown, from, to);
        }
        return total;
    }

    private double sumBreakdownInRange(
        NavigableMap<LocalDate, DailyUsageRecord> breakdown,
        LocalDate from,
        LocalDate to
    ) {
        double sum = 0.0;
        for (DailyUsageRecord rec : breakdown.subMap(from, true, to, true).values()) {
            sum += rec.litres();
        }
        return sum;
    }

    private List<TrendPoint> buildTrendFromBreakdowns(
        Iterable<NavigableMap<LocalDate, DailyUsageRecord>> breakdowns,
        LocalDate from,
        LocalDate to
    ) {
        List<TrendPoint> points = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            double total = 0.0;
            boolean anyGap = false;
            for (NavigableMap<LocalDate, DailyUsageRecord> breakdown : breakdowns) {
                DailyUsageRecord rec = breakdown.get(day);
                if (rec != null) {
                    total += rec.litres();
                    anyGap |= rec.estimatedFromGap();
                }
            }
            points.add(new TrendPoint(day, total, anyGap));
        }
        return points;
    }

    /**
     * Computes daily usage breakdowns concurrently across meters using a bounded
     * thread pool after reading each meter's raw series.
     */
    private Map<Integer, NavigableMap<LocalDate, DailyUsageRecord>> computeAllMeterBreakdownsParallel(List<Meter> meters) {
        if (meters.isEmpty()) {
            return Collections.emptyMap();
        }
        if (meters.size() == 1) {
            Meter m = meters.get(0);
            return Map.of(m.getId(), computeDailyBreakdown(readingRepository.findByMeter(m.getId())));
        }

        // Load readings sequentially to avoid SQLite write/read lock contention, then analyze in parallel.
        Map<Integer, List<Reading>> readingsByMeter = new LinkedHashMap<>();
        for (Meter meter : meters) {
            readingsByMeter.put(meter.getId(), readingRepository.findByMeter(meter.getId()));
        }

        int threads = Math.min(4, meters.size());
        Map<Integer, NavigableMap<LocalDate, DailyUsageRecord>> result = new LinkedHashMap<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Map.Entry<Integer, NavigableMap<LocalDate, DailyUsageRecord>>>> tasks = new ArrayList<>();
            for (Map.Entry<Integer, List<Reading>> entry : readingsByMeter.entrySet()) {
                tasks.add(() -> Map.entry(entry.getKey(), computeDailyBreakdown(entry.getValue())));
            }
            List<Future<Map.Entry<Integer, NavigableMap<LocalDate, DailyUsageRecord>>>> futures = pool.invokeAll(tasks);
            for (Future<Map.Entry<Integer, NavigableMap<LocalDate, DailyUsageRecord>>> future : futures) {
                Map.Entry<Integer, NavigableMap<LocalDate, DailyUsageRecord>> computed = future.get();
                result.put(computed.getKey(), computed.getValue());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while computing meter consumption breakdowns", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Failed while computing meter consumption breakdowns", e.getCause());
        }
        return result;
    }
}
