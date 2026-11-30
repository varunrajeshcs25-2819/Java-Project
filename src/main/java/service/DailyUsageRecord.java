package service;

import java.time.LocalDate;

/**
 * Daily usage computed for one meter on a given date, preserving whether the
 * figure was spread across a multi-day gap between cumulative readings.
 */
public record DailyUsageRecord(LocalDate date, double litres, boolean estimatedFromGap, int spanDays) {

    public DailyUsageRecord(LocalDate date, double litres) {
        this(date, litres, false, 1);
    }
}
