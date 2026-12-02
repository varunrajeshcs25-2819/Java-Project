package ui.data.mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import model.Alert;
import model.Building;
import model.Meter;
import service.TrendPoint;
import ui.data.BuildingUsage;
import ui.data.UiDataSource;

/**
 * Temporary report used by the Reports screen until the team's
 * report.ReportService is on main. Built only from UiDataSource calls.
 */
public record UiReport(LocalDate from, LocalDate to, LocalDateTime generatedAt,
                       double totalLitres, double dailyAverage, TrendPoint peakDay,
                       List<BuildingUsage> buildings, List<AlertLine> alerts) {

    /** One possible anomaly, with names filled in for display and export. */
    public record AlertLine(LocalDate date, String buildingName, String meterCode,
                            double actualUse, double baselineUse, double percentIncrease) {
    }

    public long days() {
        return ChronoUnit.DAYS.between(from, to) + 1;
    }

    public static UiReport generate(UiDataSource data, LocalDate from, LocalDate to) {
        List<TrendPoint> trend = data.getDailyTrend(from, to);
        double total = trend.stream().mapToDouble(TrendPoint::getLitres).sum();
        TrendPoint peak = trend.stream().max(Comparator.comparingDouble(TrendPoint::getLitres)).orElse(null);

        Map<Integer, String> buildingNames = new HashMap<>();
        for (Building b : data.getBuildings()) {
            buildingNames.put(b.getId(), b.getName());
        }
        Map<Integer, String> meterCodes = new HashMap<>();
        for (Meter m : data.getMeters()) {
            meterCodes.put(m.getId(), m.getMeterCode());
        }
        List<AlertLine> alerts = data.getAlerts(from, to).stream()
                .sorted(Comparator.comparing(Alert::getDate))
                .map(a -> new AlertLine(a.getDate(),
                        buildingNames.getOrDefault(a.getBuildingId(), "Unknown"),
                        meterCodes.getOrDefault(a.getMeterId(), "#" + a.getMeterId()),
                        a.getActualUse(), a.getBaselineUse(), a.getPercentIncrease()))
                .toList();

        return new UiReport(from, to, LocalDateTime.now(), total,
                trend.isEmpty() ? 0 : total / trend.size(), peak,
                data.compareBuildings(from, to), alerts);
    }
}
