package ui.data;

import model.AreaType;

/**
 * One row of a building comparison: total litres used in a date range.
 */
public record BuildingUsage(int buildingId, String buildingName, AreaType areaType,
                            double totalLitres, double sharePercent) {
}
