package service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * Contract for calculating water consumption and daily usage trends from
 * cumulative meter readings.
 */
public interface ConsumptionCalculator {

    double dailyUsage(int meterId, LocalDate date);

    double dailyUsage(LocalDate date);

    double weeklyUsage(int meterId, LocalDate weekEndDate);

    double weeklyUsage(LocalDate weekEndDate);

    double monthlyUsage(int meterId, YearMonth month);

    double monthlyUsage(YearMonth month);

    double usageInRange(int meterId, LocalDate from, LocalDate to);

    List<TrendPoint> trend(LocalDate from, LocalDate to);
}
