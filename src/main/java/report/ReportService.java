package report;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import model.Alert;
import model.AreaType;
import model.Building;
import model.Meter;
import report.Report.AlertLine;
import report.Report.AreaSummary;
import repository.BuildingRepository;
import repository.MeterRepository;
import service.AnomalyService;
import service.BuildingConsumption;
import service.ConsumptionService;
import service.Recommendation;
import service.RecommendationService;
import service.TrendPoint;

/**
 * Assembles a complete {@link Report} for a selected date range using the
 * domain consumption, anomaly, and recommendation services.
 */
public class ReportService {
    private final ConsumptionService consumptionService;
    private final AnomalyService anomalyService;
    private final RecommendationService recommendationService;
    private final BuildingRepository buildingRepository;
    private final MeterRepository meterRepository;
    private final Clock clock;

    public ReportService(
        ConsumptionService consumptionService,
        AnomalyService anomalyService,
        RecommendationService recommendationService,
        BuildingRepository buildingRepository,
        MeterRepository meterRepository
    ) {
        this(
            consumptionService,
            anomalyService,
            recommendationService,
            buildingRepository,
            meterRepository,
            Clock.systemDefaultZone()
        );
    }

    public ReportService(
        ConsumptionService consumptionService,
        AnomalyService anomalyService,
        RecommendationService recommendationService,
        BuildingRepository buildingRepository,
        MeterRepository meterRepository,
        Clock clock
    ) {
        this.consumptionService = Objects.requireNonNull(consumptionService, "consumptionService must not be null");
        this.anomalyService = Objects.requireNonNull(anomalyService, "anomalyService must not be null");
        this.recommendationService = Objects.requireNonNull(recommendationService, "recommendationService must not be null");
        this.buildingRepository = Objects.requireNonNull(buildingRepository, "buildingRepository must not be null");
        this.meterRepository = Objects.requireNonNull(meterRepository, "meterRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public Report generate(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("Start date (" + from + ") must not be after end date (" + to + ").");
        }

        List<TrendPoint> trend = consumptionService.trend(from, to);
        double totalLitres = trend.stream().mapToDouble(TrendPoint::getLitres).sum();
        double dailyAverage = trend.isEmpty() ? 0.0 : totalLitres / trend.size();
        TrendPoint peakDay = totalLitres > 0.0
            ? trend.stream().max(Comparator.comparingDouble(TrendPoint::getLitres)).orElse(null)
            : null;

        List<BuildingConsumption> buildingTotals = consumptionService.compareBuildings(from, to);
        List<AreaSummary> highestUseAreas = summarizeAreas(buildingTotals, totalLitres);

        Map<Integer, Building> buildingsById = new HashMap<>();
        for (Building b : buildingRepository.findAll()) {
            buildingsById.put(b.getId(), b);
        }
        Map<Integer, Meter> metersById = new HashMap<>();
        List<Meter> meters = meterRepository.findAll();
        for (Meter m : meters) {
            metersById.put(m.getId(), m);
        }

        List<Alert> rawAlerts = new ArrayList<>();
        for (Meter meter : meters) {
            rawAlerts.addAll(anomalyService.detectRange(meter.getId(), from, to));
        }
        rawAlerts.sort(Comparator.comparing(Alert::getDate).thenComparing(Alert::getMeterId));

        List<AlertLine> alertLines = new ArrayList<>(rawAlerts.size());
        for (Alert alert : rawAlerts) {
            Building building = buildingsById.get(alert.getBuildingId());
            Meter meter = metersById.get(alert.getMeterId());
            String buildingName = building != null ? building.getName() : "Unknown building";
            String meterCode = meter != null ? meter.getMeterCode() : "#" + alert.getMeterId();
            String explanation = anomalyService.formatAlertExplanation(alert, meter, building);
            alertLines.add(new AlertLine(
                alert.getDate(),
                buildingName,
                meterCode,
                alert.getActualUse(),
                alert.getBaselineUse(),
                alert.getPercentIncrease(),
                alert.getStatus(),
                explanation
            ));
        }

        List<Recommendation> recommendations = recommendationService.getCampusRecommendations(buildingTotals, rawAlerts);

        return new Report(
            from,
            to,
            LocalDateTime.now(clock),
            totalLitres,
            dailyAverage,
            peakDay,
            buildingTotals,
            highestUseAreas,
            alertLines,
            recommendations,
            Report.DEFAULT_ANOMALY_NOTE
        );
    }

    public static List<AreaSummary> summarizeAreas(List<BuildingConsumption> buildingTotals, double totalLitres) {
        Map<AreaType, Double> byArea = new EnumMap<>(AreaType.class);
        for (AreaType type : AreaType.values()) {
            byArea.put(type, 0.0);
        }
        for (BuildingConsumption bc : buildingTotals) {
            if (bc.getAreaType() != null) {
                byArea.merge(bc.getAreaType(), bc.getTotalLitres(), Double::sum);
            }
        }
        return byArea.entrySet().stream()
            .filter(e -> e.getValue() > 0.0 || !buildingTotals.isEmpty())
            .sorted(Map.Entry.<AreaType, Double>comparingByValue(Comparator.reverseOrder())
                .thenComparing(e -> e.getKey().name()))
            .map(e -> new AreaSummary(
                e.getKey(),
                e.getValue(),
                totalLitres > 0.0 ? (e.getValue() * 100.0) / totalLitres : 0.0
            ))
            .toList();
    }
}
