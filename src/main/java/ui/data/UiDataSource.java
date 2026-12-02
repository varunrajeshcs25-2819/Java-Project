package ui.data;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import model.Alert;
import model.AuditEntry;
import model.Building;
import model.Meter;
import model.Reading;
import report.CsvReadingImporter;
import report.Report;
import service.TrendPoint;

/**
 * Everything the screens need from the data layer. The UI only talks to this
 * interface, so the sample implementation and the database-backed one can be
 * swapped in MainApp without touching any screen.
 */
public interface UiDataSource {

    /** Short label shown in the top bar, e.g. "Sample data". */
    String getSourceLabel();

    boolean isSampleData();

    LocalDate today();

    // Buildings and meters
    List<Building> getBuildings();

    Building saveBuilding(Building building);

    void deleteBuilding(int buildingId);

    List<Meter> getMeters();

    List<Meter> getMetersForBuilding(int buildingId);

    Meter saveMeter(Meter meter);

    // Readings (cumulative meter values)
    List<Reading> getReadings(LocalDate from, LocalDate to);

    Optional<Reading> getPreviousReading(int meterId, LocalDate date);

    /** @throws model.InvalidReadingException when the reading breaks a validation rule */
    Reading addReading(Reading reading);

    /** @throws model.InvalidReadingException when the reading breaks a validation rule */
    void updateReading(Reading reading);

    void deleteReading(int readingId);

    CsvReadingImporter.ImportResult importReadingsCsv(Path csvPath) throws IOException;

    // Consumption
    double getTodayTotal();

    double getMonthToDateTotal();

    List<TrendPoint> getDailyTrend(LocalDate from, LocalDate to);

    List<BuildingUsage> compareBuildings(LocalDate from, LocalDate to);

    // Possible anomalies
    List<Alert> getAlerts(LocalDate from, LocalDate to);

    String explainAlert(Alert alert);

    // Reports
    Report generateReport(LocalDate from, LocalDate to);

    // History
    List<AuditEntry> getAuditLog();

    // Settings & maintenance
    double getThresholdPercent();

    void setThresholdPercent(double percent);

    int getBaselineDays();

    void setBaselineDays(int days);

    void loadDemoData();

    void removeDemoData();

    default boolean supportsBackup() {
        return false;
    }

    default void backupDatabase(Path targetPath) {
        throw new UnsupportedOperationException("Database backup is only supported with SQLite storage.");
    }

    default void restoreDatabase(Path sourcePath) {
        throw new UnsupportedOperationException("Database restore is only supported with SQLite storage.");
    }
}
