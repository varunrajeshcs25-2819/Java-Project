package report;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import model.AreaType;
import service.BuildingConsumption;
import service.Recommendation;
import service.TrendPoint;

/**
 * Immutable campus water consumption audit report for a selected date range.
 */
public final class Report {
    public static final String DEFAULT_ANOMALY_NOTE =
        "Note: Flagged alerts represent possible anomalies where daily usage exceeded the configured "
            + "baseline threshold. Verify meter readings and inspect plumbing before treating an alert as a leak.";

    public record AreaSummary(AreaType areaType, double totalLitres, double sharePercent) {
    }

    public record AlertLine(
        LocalDate date,
        String buildingName,
        String meterCode,
        double actualUse,
        double baselineUse,
        double percentIncrease,
        String status,
        String explanation
    ) {
    }

    private final LocalDate from;
    private final LocalDate to;
    private final LocalDateTime generatedAt;
    private final double totalLitres;
    private final double dailyAverage;
    private final TrendPoint peakDay;
    private final List<BuildingConsumption> buildingTotals;
    private final List<AreaSummary> highestUseAreas;
    private final List<AlertLine> alerts;
    private final List<Recommendation> recommendations;
    private final String anomalyNote;

    public Report(
        LocalDate from,
        LocalDate to,
        LocalDateTime generatedAt,
        double totalLitres,
        double dailyAverage,
        TrendPoint peakDay,
        List<BuildingConsumption> buildingTotals,
        List<AreaSummary> highestUseAreas,
        List<AlertLine> alerts,
        List<Recommendation> recommendations,
        String anomalyNote
    ) {
        this.from = Objects.requireNonNull(from, "from must not be null");
        this.to = Objects.requireNonNull(to, "to must not be null");
        this.generatedAt = Objects.requireNonNull(generatedAt, "generatedAt must not be null");
        this.totalLitres = totalLitres;
        this.dailyAverage = dailyAverage;
        this.peakDay = peakDay;
        this.buildingTotals = Collections.unmodifiableList(List.copyOf(buildingTotals));
        this.highestUseAreas = Collections.unmodifiableList(List.copyOf(highestUseAreas));
        this.alerts = Collections.unmodifiableList(List.copyOf(alerts));
        this.recommendations = Collections.unmodifiableList(List.copyOf(recommendations));
        this.anomalyNote = anomalyNote != null && !anomalyNote.isBlank() ? anomalyNote : DEFAULT_ANOMALY_NOTE;
    }

    public LocalDate getFrom() {
        return from;
    }

    public LocalDate getTo() {
        return to;
    }

    public LocalDateTime getGeneratedAt() {
        return generatedAt;
    }

    public long getDays() {
        return Math.max(0L, ChronoUnit.DAYS.between(from, to) + 1L);
    }

    public double getTotalLitres() {
        return totalLitres;
    }

    public double getDailyAverage() {
        return dailyAverage;
    }

    public TrendPoint getPeakDay() {
        return peakDay;
    }

    public List<BuildingConsumption> getBuildingTotals() {
        return buildingTotals;
    }

    public List<AreaSummary> getHighestUseAreas() {
        return highestUseAreas;
    }

    public List<AlertLine> getAlerts() {
        return alerts;
    }

    public List<Recommendation> getRecommendations() {
        return recommendations;
    }

    public String getAnomalyNote() {
        return anomalyNote;
    }
}
