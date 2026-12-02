package ui.data;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import model.Alert;
import model.AuditEntry;
import model.Building;
import model.Meter;
import model.Reading;
import report.CsvReadingImporter;
import report.Report;
import report.ReportService;
import repository.AlertRepository;
import repository.AuditRepository;
import repository.BuildingRepository;
import repository.Database;
import repository.DemoDataLoader;
import repository.MeterRepository;
import repository.ReadingRepository;
import service.AnomalyService;
import service.BuildingConsumption;
import service.ConsumptionService;
import service.RecommendationService;
import service.TrendPoint;
import service.ValidationResult;
import service.ValidationService;
import ui.UiFormat;

/**
 * UiDataSource backed by the team's SQLite database, repositories and
 * services. The UI never touches SQL; everything goes through these classes.
 */
public class LiveDataSource implements UiDataSource {

    private static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);
    private static final LocalDate LATEST = LocalDate.of(9999, 12, 31);

    private final Database database;
    private final BuildingRepository buildingRepository;
    private final MeterRepository meterRepository;
    private final ReadingRepository readingRepository;
    private final AuditRepository auditRepository;
    private final DemoDataLoader demoDataLoader;
    private final ValidationService validationService;
    private final ConsumptionService consumptionService;
    private final AnomalyService anomalyService;
    private final RecommendationService recommendationService;
    private final ReportService reportService;
    private final CsvReadingImporter csvReadingImporter;

    public LiveDataSource() {
        this(new Database());
    }

    public LiveDataSource(Database database) {
        this.database = database;
        this.buildingRepository = new BuildingRepository(database);
        this.meterRepository = new MeterRepository(database);
        this.readingRepository = new ReadingRepository(database);
        this.auditRepository = new AuditRepository(database);
        AlertRepository alertRepository = new AlertRepository(database);
        this.demoDataLoader = new DemoDataLoader(database);
        this.validationService = new ValidationService(readingRepository, meterRepository);
        this.consumptionService = new ConsumptionService(buildingRepository, meterRepository, readingRepository);
        this.anomalyService = new AnomalyService(database, readingRepository, meterRepository,
                alertRepository, consumptionService);
        this.recommendationService = new RecommendationService();
        this.reportService = new ReportService(consumptionService, anomalyService,
                recommendationService, buildingRepository, meterRepository);
        this.csvReadingImporter = new CsvReadingImporter(meterRepository, readingRepository, validationService);
    }

    @Override
    public String getSourceLabel() {
        return isSampleData() ? "Sample data" : "Database: " + database.getDbPath().getFileName();
    }

    @Override
    public boolean isSampleData() {
        return database.hasDemoData();
    }

    @Override
    public LocalDate today() {
        return LocalDate.now();
    }

    // ------------------------------------------------------- buildings & meters

    @Override
    public synchronized List<Building> getBuildings() {
        return buildingRepository.findAll();
    }

    @Override
    public synchronized Building saveBuilding(Building building) {
        ValidationResult result = validationService.validateBuilding(building);
        if (!result.isValid()) {
            throw new IllegalArgumentException(result.getMessage());
        }
        if (building.getId() == 0) {
            return buildingRepository.save(building);
        }
        buildingRepository.update(building);
        return building;
    }

    @Override
    public synchronized void deleteBuilding(int buildingId) {
        buildingRepository.delete(buildingId);
    }

    @Override
    public synchronized List<Meter> getMeters() {
        return meterRepository.findAll();
    }

    @Override
    public synchronized List<Meter> getMetersForBuilding(int buildingId) {
        return meterRepository.findByBuilding(buildingId);
    }

    @Override
    public synchronized Meter saveMeter(Meter meter) {
        ValidationResult result = validationService.validateMeter(meter);
        if (!result.isValid()) {
            throw new IllegalArgumentException(result.getMessage());
        }
        if (meter.getId() == 0) {
            return meterRepository.save(meter);
        }
        meterRepository.update(meter);
        return meter;
    }

    // ----------------------------------------------------------------- readings

    @Override
    public synchronized List<Reading> getReadings(LocalDate from, LocalDate to) {
        List<Reading> list = new ArrayList<>(readingRepository.findByDateRange(
                from == null ? EARLIEST : from, to == null ? LATEST : to));
        list.sort(Comparator.comparing(Reading::getReadingDate).reversed().thenComparing(Reading::getMeterId));
        return list;
    }

    @Override
    public synchronized Optional<Reading> getPreviousReading(int meterId, LocalDate date) {
        return readingRepository.findLatestBefore(meterId, date);
    }

    @Override
    public synchronized Reading addReading(Reading reading) {
        validationService.validateOrThrow(reading, false);
        return readingRepository.save(reading);
    }

    @Override
    public synchronized void updateReading(Reading reading) {
        validationService.validateOrThrow(reading, true);
        readingRepository.update(reading);
    }

    @Override
    public synchronized void deleteReading(int readingId) {
        readingRepository.delete(readingId);
    }

    @Override
    public synchronized CsvReadingImporter.ImportResult importReadingsCsv(Path csvPath) throws IOException {
        return csvReadingImporter.importFile(csvPath);
    }

    // -------------------------------------------------------------- consumption

    @Override
    public synchronized double getTodayTotal() {
        return consumptionService.todayTotal(today());
    }

    @Override
    public synchronized double getMonthToDateTotal() {
        return consumptionService.monthToDateTotal(today());
    }

    @Override
    public synchronized List<TrendPoint> getDailyTrend(LocalDate from, LocalDate to) {
        return consumptionService.trend(from, to);
    }

    @Override
    public synchronized List<BuildingUsage> compareBuildings(LocalDate from, LocalDate to) {
        List<BuildingUsage> list = new ArrayList<>();
        for (BuildingConsumption bc : consumptionService.compareBuildings(from, to)) {
            list.add(new BuildingUsage(bc.getBuildingId(), bc.getBuildingName(), bc.getAreaType(),
                    bc.getTotalLitres(), bc.getSharePercent()));
        }
        list.sort(Comparator.comparingDouble(BuildingUsage::totalLitres).reversed());
        return list;
    }

    // ------------------------------------------------------------------- alerts

    @Override
    public synchronized List<Alert> getAlerts(LocalDate from, LocalDate to) {
        List<Alert> alerts = new ArrayList<>();
        for (Meter meter : meterRepository.findAll()) {
            alerts.addAll(anomalyService.detectRange(meter.getId(), from, to));
        }
        alerts.sort(Comparator.comparing(Alert::getDate).reversed());
        return alerts;
    }

    @Override
    public synchronized String explainAlert(Alert alert) {
        return String.format("Possible anomaly: %s vs %d-day avg %s (+%.0f%%)",
                UiFormat.litres(alert.getActualUse(), false),
                anomalyService.getBaselineDays(),
                UiFormat.litres(alert.getBaselineUse(), false),
                alert.getPercentIncrease());
    }

    // ------------------------------------------------------------------ reports

    @Override
    public synchronized Report generateReport(LocalDate from, LocalDate to) {
        return reportService.generate(from, to);
    }

    // --------------------------------------------------------- history/settings

    @Override
    public synchronized List<AuditEntry> getAuditLog() {
        return auditRepository.findAll();
    }

    @Override
    public synchronized double getThresholdPercent() {
        return anomalyService.getThresholdPercent();
    }

    @Override
    public synchronized void setThresholdPercent(double percent) {
        anomalyService.setThresholdPercent(percent);
    }

    @Override
    public synchronized int getBaselineDays() {
        return anomalyService.getBaselineDays();
    }

    @Override
    public synchronized void setBaselineDays(int days) {
        anomalyService.setBaselineDays(days);
    }

    @Override
    public synchronized void loadDemoData() {
        demoDataLoader.loadDemoData();
    }

    @Override
    public synchronized void removeDemoData() {
        demoDataLoader.removeDemoData();
    }

    @Override
    public boolean supportsBackup() {
        return true;
    }

    @Override
    public synchronized void backupDatabase(Path targetPath) {
        database.backupDatabase(targetPath);
    }

    @Override
    public synchronized void restoreDatabase(Path sourcePath) {
        database.restoreDatabase(sourcePath);
    }
}
