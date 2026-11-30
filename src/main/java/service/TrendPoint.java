package service;

import java.time.LocalDate;

/**
 * Represents a single date/consumption pair for trend charts and reports.
 */
public record TrendPoint(LocalDate date, double litres, boolean estimatedFromGap) {

    public TrendPoint(LocalDate date, double litres) {
        this(date, litres, false);
    }

    public LocalDate getDate() {
        return date;
    }

    public double getLitres() {
        return litres;
    }

    public double getValue() {
        return litres;
    }

    public boolean isEstimatedFromGap() {
        return estimatedFromGap;
    }
}
