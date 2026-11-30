package service;

import model.AreaType;

/**
 * Actionable water-conservation suggestion produced by {@link RecommendationService}.
 */
public record Recommendation(
    AreaType areaType,
    Priority priority,
    String title,
    String description
) {
    public enum Priority {
        HIGH,
        MEDIUM,
        LOW
    }

    public AreaType getAreaType() {
        return areaType;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String toString() {
        return "[" + priority + "] " + title + ": " + description;
    }
}
