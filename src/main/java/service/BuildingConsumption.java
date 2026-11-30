package service;

import model.AreaType;
import model.Building;

/**
 * Aggregated consumption summary and ranking entry for a single building over
 * a selected date range.
 */
public record BuildingConsumption(
    int rank,
    Building building,
    double totalLitres,
    double averageDailyLitres,
    double sharePercent
) {
    public int getRank() {
        return rank;
    }

    public Building getBuilding() {
        return building;
    }

    public int getBuildingId() {
        return building.getId();
    }

    public String getBuildingName() {
        return building.getName();
    }

    public AreaType getAreaType() {
        return building.getAreaType();
    }

    public double getTotalLitres() {
        return totalLitres;
    }

    public double getAverageDailyLitres() {
        return averageDailyLitres;
    }

    public double getSharePercent() {
        return sharePercent;
    }
}
