package ui;

/**
 * The screens reachable from the sidebar, in sidebar order.
 */
public enum Page {
    DASHBOARD("Dashboard"),
    BUILDINGS("Buildings & Meters"),
    READINGS("Readings"),
    ANALYSIS("Analysis"),
    ALERTS("Alerts"),
    REPORTS("Reports"),
    HISTORY("History"),
    SETTINGS("Settings");

    private final String title;

    Page(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }
}
