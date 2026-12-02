package report;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import model.AreaType;
import model.Building;
import model.Meter;
import model.Reading;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repository.AlertRepository;
import repository.BuildingRepository;
import repository.Database;
import repository.MeterRepository;
import repository.ReadingRepository;
import service.AnomalyService;
import service.ConsumptionService;
import service.RecommendationService;
import service.ValidationService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportAndExportTest {

    @TempDir
    Path tempDir;

    private BuildingRepository buildingRepo;
    private MeterRepository meterRepo;
    private ReadingRepository readingRepo;
    private ReportService reportService;
    private CsvExporter csvExporter;
    private PrintView printView;
    private CsvReadingImporter csvImporter;

    @BeforeEach
    void setUp() {
        Database db = new Database(tempDir.resolve("report_test.db").toString());
        buildingRepo = new BuildingRepository(db);
        meterRepo = new MeterRepository(db);
        readingRepo = new ReadingRepository(db);
        AlertRepository alertRepo = new AlertRepository(db);

        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-20T09:30:00Z"), ZoneOffset.UTC);
        ConsumptionService consumptionService = new ConsumptionService(buildingRepo, meterRepo, readingRepo, fixedClock);
        AnomalyService anomalyService = new AnomalyService(db, readingRepo, meterRepo, alertRepo, consumptionService);
        RecommendationService recommendationService = new RecommendationService();

        reportService = new ReportService(
            consumptionService, anomalyService, recommendationService, buildingRepo, meterRepo, fixedClock
        );
        csvExporter = new CsvExporter();
        printView = new PrintView();
        ValidationService validationService = new ValidationService(readingRepo, meterRepo, fixedClock);
        csvImporter = new CsvReadingImporter(meterRepo, readingRepo, validationService);
    }

    @Test
    void shouldGenerateEmptyReportSafelyWhenNoReadingsExist() {
        Report empty = reportService.generate(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10));
        assertEquals(0.0, empty.getTotalLitres(), 1e-6);
        assertEquals(0.0, empty.getDailyAverage(), 1e-6);
        assertNull(empty.getPeakDay());
        assertTrue(empty.getBuildingTotals().isEmpty());
        assertTrue(empty.getAlerts().isEmpty());
        assertFalse(empty.getRecommendations().isEmpty());
        assertTrue(empty.getAnomalyNote().toLowerCase().contains("possible anomalies"));
    }

    @Test
    void shouldAssembleReportExportEscapedCsvAndGenerateHtmlPrintView() throws Exception {
        Building hostel = buildingRepo.save(
            new Building(0, "Cauvery, \"North\" Hostel", AreaType.HOSTEL, "Main block")
        );
        Building canteen = buildingRepo.save(
            new Building(0, "Central Canteen", AreaType.CANTEEN, "Kitchen")
        );
        Meter hMeter = meterRepo.save(new Meter(0, hostel.getId(), "HST-01", "litres", true));
        Meter cMeter = meterRepo.save(new Meter(0, canteen.getId(), "CNT-01", "litres", true));

        LocalDate start = LocalDate.of(2026, 11, 1);
        double hCum = 10_000.0;
        double cCum = 5_000.0;
        readingRepo.save(new Reading(0, hMeter.getId(), start, hCum, LocalDateTime.now(), "Init"));
        readingRepo.save(new Reading(0, cMeter.getId(), start, cCum, LocalDateTime.now(), "Init"));

        for (int d = 1; d <= 7; d++) {
            hCum += 1000.0;
            cCum += 500.0;
            readingRepo.save(new Reading(0, hMeter.getId(), start.plusDays(d), hCum, LocalDateTime.now(), ""));
            readingRepo.save(new Reading(0, cMeter.getId(), start.plusDays(d), cCum, LocalDateTime.now(), ""));
        }

        // Day 8 spike on hostel meter (+80% over 1000 baseline)
        LocalDate spikeDate = start.plusDays(8);
        hCum += 1800.0;
        cCum += 500.0;
        readingRepo.save(new Reading(0, hMeter.getId(), spikeDate, hCum, LocalDateTime.now(), "Spike"));
        readingRepo.save(new Reading(0, cMeter.getId(), spikeDate, cCum, LocalDateTime.now(), "Normal"));

        Report report = reportService.generate(start, spikeDate);
        assertEquals(12_800.0, report.getTotalLitres(), 1e-6);
        assertEquals(2, report.getBuildingTotals().size());
        assertEquals("Cauvery, \"North\" Hostel", report.getBuildingTotals().get(0).getBuildingName());
        assertEquals(AreaType.HOSTEL, report.getHighestUseAreas().get(0).areaType());
        assertEquals(1, report.getAlerts().size());
        assertEquals("POSSIBLE_ANOMALY", report.getAlerts().get(0).status());

        Path csvPath = tempDir.resolve("audit_report.csv");
        csvExporter.export(report, csvPath);
        String csv = Files.readString(csvPath);
        assertTrue(csv.contains("\"Cauvery, \"\"North\"\" Hostel\""));
        assertTrue(csv.contains("Building Totals"));
        assertTrue(csv.contains("Highest-Use Areas"));
        assertTrue(csv.contains("Possible Anomalies"));
        assertTrue(csv.contains("Conservation Recommendations"));

        Path htmlPath = tempDir.resolve("audit_report.html");
        printView.writeHtml(report, htmlPath);
        String html = Files.readString(htmlPath);
        assertTrue(html.contains("Cauvery, &quot;North&quot; Hostel"));
        assertTrue(html.contains("Highest-Use Areas"));
        assertTrue(html.contains("Conservation Suggestions"));
    }

    @Test
    void shouldImportCsvReadingsWithValidationAcceptAndRejectReasons() {
        Building lab = buildingRepo.save(new Building(0, "Chemistry Lab", AreaType.LAB, ""));
        Meter m1 = meterRepo.save(new Meter(0, lab.getId(), "LAB-10", "litres", true));
        readingRepo.save(new Reading(0, m1.getId(), LocalDate.of(2026, 11, 10), 1000.0, LocalDateTime.now(), "Initial"));

        String csv = """
            meterCode,readingDate,value,note
            LAB-10,2026-11-11,1250,"Morning reading, normal"
            LAB-10,2026-11-12,-50,Negative
            LAB-10,2026-11-12,900,Lower than previous
            LAB-10,2026-11-11,1300,Duplicate date
            UNKNOWN-9,2026-11-12,1500,Unknown meter
            LAB-10,2026-11-12,1600,Valid next day
            """;

        CsvReadingImporter.ImportResult result = csvImporter.importCsvContent(csv);
        assertEquals(6, result.totalRows());
        assertEquals(2, result.acceptedCount());
        assertEquals(4, result.rejectedCount());
        assertEquals(3, readingRepo.findByMeter(m1.getId()).size());
    }
}
