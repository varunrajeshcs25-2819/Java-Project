package ui.data;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import model.Alert;
import model.Meter;
import model.Reading;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import report.CsvExporter;
import report.CsvReadingImporter;
import report.Report;
import repository.Database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiDataSourceIntegrationTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldExerciseLiveDataSourceEndToEndWithDemoDataReportImportAndBackup() throws Exception {
        Path dbFile = tempDir.resolve("live_integration.db");
        Path backupFile = tempDir.resolve("live_backup.db");
        Path csvOut = tempDir.resolve("live_report.csv");
        Path csvIn = tempDir.resolve("meter_feed.csv");

        LiveDataSource live = new LiveDataSource(new Database(dbFile.toString()));
        assertFalse(live.isSampleData());
        assertTrue(live.supportsBackup());

        live.loadDemoData();
        assertTrue(live.isSampleData());
        assertEquals("Sample data", live.getSourceLabel());
        assertTrue(live.getBuildings().size() >= 8);
        assertTrue(live.getTodayTotal() > 0);
        assertTrue(live.getMonthToDateTotal() > 0);

        Meter firstMeter = live.getMeters().get(0);
        firstMeter.setActive(false);
        live.saveMeter(firstMeter);
        assertFalse(live.getMeters().stream()
            .filter(m -> m.getId() == firstMeter.getId())
            .findFirst()
            .orElseThrow()
            .isActive());
        firstMeter.setActive(true);
        live.saveMeter(firstMeter);

        LocalDate today = live.today();
        LocalDate from = today.minusDays(29);
        List<Alert> alerts = live.getAlerts(from, today);
        assertFalse(alerts.isEmpty());
        assertTrue(live.explainAlert(alerts.get(0)).toLowerCase().contains("possible anomaly"));

        Report report = live.generateReport(from, today);
        assertTrue(report.getTotalLitres() > 0);
        assertFalse(report.getBuildingTotals().isEmpty());
        assertFalse(report.getHighestUseAreas().isEmpty());
        assertFalse(report.getRecommendations().isEmpty());

        new CsvExporter().export(report, csvOut);
        assertTrue(Files.exists(csvOut));

        // Import one invalid (negative) and one valid reading on a custom meter
        Meter targetMeter = live.getMeters().get(1);
        List<Reading> meterReadings = live.getReadings(from, today).stream()
            .filter(r -> r.getMeterId() == targetMeter.getId())
            .toList();
        double latestValue = meterReadings.get(0).getValue();
        live.deleteReading(meterReadings.get(0).getId());
        Files.writeString(csvIn,
            "meterCode,readingDate,value,note\n"
                + targetMeter.getMeterCode() + "," + today + ",-5,Bad\n"
                + targetMeter.getMeterCode() + "," + today + "," + (latestValue + 500) + ",Good\n");
        CsvReadingImporter.ImportResult importResult = live.importReadingsCsv(csvIn);
        assertEquals(2, importResult.totalRows());
        assertEquals(1, importResult.acceptedCount());
        assertEquals(1, importResult.rejectedCount());

        live.backupDatabase(backupFile);
        live.removeDemoData();
        assertFalse(live.isSampleData());
        live.restoreDatabase(backupFile);
        assertTrue(live.isSampleData());
    }

    @Test
    void shouldGenerateReportAndImportCsvOnMockDataSource() throws Exception {
        MockDataSource mock = new MockDataSource();
        assertTrue(mock.isSampleData());
        assertFalse(mock.supportsBackup());

        LocalDate today = mock.today();
        Report report = mock.generateReport(today.minusDays(29), today);
        assertTrue(report.getTotalLitres() > 0);
        assertFalse(report.getBuildingTotals().isEmpty());
        assertFalse(report.getHighestUseAreas().isEmpty());
        assertFalse(report.getRecommendations().isEmpty());

        Path csvIn = tempDir.resolve("mock_feed.csv");
        Files.writeString(csvIn, "meterCode,readingDate,value,note\nUNKNOWN,2026-11-01,100,Bad\n");
        CsvReadingImporter.ImportResult importResult = mock.importReadingsCsv(csvIn);
        assertEquals(1, importResult.totalRows());
        assertEquals(0, importResult.acceptedCount());
        assertEquals(1, importResult.rejectedCount());
    }
}
