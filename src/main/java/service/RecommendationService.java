package service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import model.Alert;
import model.AreaType;
import model.Building;
import service.Recommendation.Priority;

/**
 * Generates practical, area-specific water conservation recommendations
 * tailored to campus hostels, laboratories, canteens, and academic departments.
 */
public class RecommendationService {
    private static final double HIGH_USAGE_MULTIPLIER = 1.25;
    private static final Map<AreaType, List<Recommendation>> AREA_CATALOG = createCatalog();

    public List<Recommendation> getRecommendations(AreaType areaType) {
        if (areaType == null) {
            return List.of();
        }
        return AREA_CATALOG.getOrDefault(areaType, List.of());
    }

    public List<String> getRecommendationTexts(AreaType areaType) {
        return getRecommendations(areaType).stream()
            .map(rec -> rec.title() + ": " + rec.description())
            .toList();
    }

    public List<Recommendation> getRecommendationsForBuilding(
        Building building,
        List<Alert> buildingAlerts,
        double buildingUsage,
        double averageBuildingUsage
    ) {
        Objects.requireNonNull(building, "building must not be null");
        List<Recommendation> suggestions = new ArrayList<>();

        if (buildingAlerts != null && !buildingAlerts.isEmpty()) {
            double maxSpike = buildingAlerts.stream()
                .mapToDouble(Alert::getPercentIncrease)
                .max()
                .orElse(0.0);
            suggestions.add(new Recommendation(
                building.getAreaType(),
                Priority.HIGH,
                "Investigate recent possible anomaly in " + building.getName(),
                String.format(
                    "%d possible anomaly alert(s) recorded (peak +%.1f%% above baseline). Inspect supply valves, concealed lines, and after-hours flow.",
                    buildingAlerts.size(),
                    maxSpike
                )
            ));
        }

        if (averageBuildingUsage > 0.0 && buildingUsage > averageBuildingUsage * HIGH_USAGE_MULTIPLIER) {
            suggestions.add(new Recommendation(
                building.getAreaType(),
                Priority.HIGH,
                "Audit high-volume usage in " + building.getName(),
                String.format(
                    "Consumption (%.0f L) is more than 25%% above the campus building average (%.0f L). Prioritize fixture checks and meter sub-zoning.",
                    buildingUsage,
                    averageBuildingUsage
                )
            ));
        }

        suggestions.addAll(getRecommendations(building.getAreaType()));
        return Collections.unmodifiableList(suggestions);
    }

    public List<Recommendation> getCampusRecommendations(
        List<BuildingConsumption> rankedBuildings,
        List<Alert> alerts
    ) {
        List<Recommendation> results = new ArrayList<>();
        Set<String> seenTitles = new LinkedHashSet<>();

        if (alerts != null && !alerts.isEmpty()) {
            Recommendation anomalySummary = new Recommendation(
                null,
                Priority.HIGH,
                "Review active possible anomalies",
                String.format(
                    "%d possible anomaly event(s) were flagged in the selected period. Verify physical meters and inspect downstream plumbing before assuming a confirmed leak.",
                    alerts.size()
                )
            );
            results.add(anomalySummary);
            seenTitles.add(anomalySummary.title());
        }

        if (rankedBuildings != null && !rankedBuildings.isEmpty()) {
            BuildingConsumption top = rankedBuildings.get(0);
            if (top.totalLitres() > 0.0) {
                for (Recommendation rec : getRecommendations(top.getAreaType())) {
                    if (seenTitles.add(rec.title())) {
                        results.add(rec);
                    }
                }
            }
        }

        for (AreaType type : AreaType.values()) {
            for (Recommendation rec : getRecommendations(type)) {
                if (seenTitles.add(rec.title())) {
                    results.add(rec);
                }
            }
        }
        return Collections.unmodifiableList(results);
    }

    private static Map<AreaType, List<Recommendation>> createCatalog() {
        Map<AreaType, List<Recommendation>> map = new EnumMap<>(AreaType.class);

        map.put(AreaType.HOSTEL, List.of(
            new Recommendation(
                AreaType.HOSTEL,
                Priority.HIGH,
                "Check overhead tank overflow and float valves",
                "Inspect roof tank ball valves and overflow pipes weekly to prevent silent continuous spilling during pump cycles."
            ),
            new Recommendation(
                AreaType.HOSTEL,
                Priority.HIGH,
                "Monitor night-time baseline flow",
                "Compare meter readings between midnight and 5:00 AM; steady non-zero flow indicates leaking cisterns or underground lines."
            ),
            new Recommendation(
                AreaType.HOSTEL,
                Priority.MEDIUM,
                "Install low-flow aerators and repair cisterns",
                "Fit tap aerators in washrooms and service dual-flush toilet mechanisms to cut per-resident daily draw."
            )
        ));

        map.put(AreaType.CANTEEN, List.of(
            new Recommendation(
                AreaType.CANTEEN,
                Priority.HIGH,
                "Switch to batch and two-sink dishwashing",
                "Avoid rinsing utensils under continuously running taps; pre-soak cookware in tubs before a final rinse."
            ),
            new Recommendation(
                AreaType.CANTEEN,
                Priority.MEDIUM,
                "Fit trigger spray nozzles on wash stations",
                "Install automatic shut-off spray guns on pre-rinse stations and kitchen floor-cleaning hoses."
            ),
            new Recommendation(
                AreaType.CANTEEN,
                Priority.LOW,
                "Reuse RO reject water for cleaning",
                "Divert drinking-water purifier reject lines into storage drums for kitchen floor mopping and exterior washing."
            )
        ));

        map.put(AreaType.LAB, List.of(
            new Recommendation(
                AreaType.LAB,
                Priority.HIGH,
                "Use closed-loop cooling water recirculation",
                "Replace single-pass tap cooling on condensers, distillation rigs, and hydraulic benches with recirculating chillers or sump tanks."
            ),
            new Recommendation(
                AreaType.LAB,
                Priority.HIGH,
                "Shut off bench taps and aspirators after experiments",
                "Post end-of-session checklists requiring students and lab staff to close supply valves and water-jet aspirators immediately."
            ),
            new Recommendation(
                AreaType.LAB,
                Priority.MEDIUM,
                "Batch-wash laboratory glassware",
                "Collect glassware in soaking trays for scheduled batch rinsing rather than washing single items under running taps."
            )
        ));

        map.put(AreaType.DEPARTMENT, List.of(
            new Recommendation(
                AreaType.DEPARTMENT,
                Priority.HIGH,
                "Audit washroom leaks and auto-flush timers",
                "Inspect urinal flush valves, push-taps, and restroom cisterns for stuck valves or overly long flush durations."
            ),
            new Recommendation(
                AreaType.DEPARTMENT,
                Priority.MEDIUM,
                "Check water cooler overflow and drain lines",
                "Verify drinking-water cooler float valves and drip trays so continuous trickle losses are caught early."
            ),
            new Recommendation(
                AreaType.DEPARTMENT,
                Priority.LOW,
                "Standardize bucket-and-mop housekeeping",
                "Use measured buckets instead of open hoses for corridor, classroom, and staircase cleaning."
            )
        ));

        return Collections.unmodifiableMap(map);
    }
}
