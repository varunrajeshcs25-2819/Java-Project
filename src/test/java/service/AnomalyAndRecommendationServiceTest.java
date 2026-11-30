package service;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import model.Alert;
import model.AreaType;
import model.Building;
import model.CanteenMeter;
import model.DepartmentMeter;
import model.HostelMeter;
import model.LabMeter;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnomalyAndRecommendationServiceTest {

    @TempDir
    Path tempDir;

    private Database db;
    private BuildingRepository buildingRepo;
    private MeterRepository meterRepo;
    private ReadingRepository readingRepo;
    private AlertRepository alertRepo;
    private AnomalyService anomalyService;
    private RecommendationService recommendationService;

    @BeforeEach
    void setUp() {
        db = new Database(tempDir.resolve("anomaly.db").toString());
        buildingRepo = new BuildingRepository(db);
        meterRepo = new MeterRepository(db);
        readingRepo = new ReadingRepository(db);
        alertRepo = new AlertRepository(db);
        ConsumptionService consumptionService = new ConsumptionService(buildingRepo, meterRepo, readingRepo);
        anomalyService = new AnomalyService(db, readingRepo, meterRepo, alertRepo, consumptionService);
        recommendationService = new RecommendationService();
    }

    @Test
    void shouldHandleEdgeCasesFirstReadingEqualReadingsAndZeroAverageSafely() {
        Building b = buildingRepo.save(new Building(0, "Lab Block", AreaType.LAB, ""));
        Meter meter = meterRepo.save(new Meter(0, b.getId(), "LAB-01", "litres", true));

        LocalDate start = LocalDate.of(2026, 11, 1);

        // Edge case 1: First reading only
        readingRepo.save(new Reading(0, meter.getId(), start, 1000.0, LocalDateTime.now(), "Init"));
        assertTrue(anomalyService.detect(meter.getId(), start).isEmpty());

        // Edge case 2 & 3: Equal readings for 5 days -> daily usage = 0, baseline average = 0
        for (int i = 1; i <= 5; i++) {
            readingRepo.save(new Reading(0, meter.getId(), start.plusDays(i), 1000.0, LocalDateTime.now(), "Idle"));
            assertTrue(anomalyService.detect(meter.getId(), start.plusDays(i)).isEmpty());
        }

        // Now usage jumps from 0-average baseline to 500 -> must not divide by zero / produce Infinity
        readingRepo.save(new Reading(0, meter.getId(), start.plusDays(6), 1500.0, LocalDateTime.now(), "Resume"));
        assertTrue(anomalyService.detect(meter.getId(), start.plusDays(6)).isEmpty());
    }

    @Test
    void shouldDetectPossibleAnomalyWhenExceedingThresholdAndPersistThreshold() {
        Building hostel = buildingRepo.save(new Building(0, "Cauvery Hostel", AreaType.HOSTEL, ""));
        Meter meter = meterRepo.save(new Meter(0, hostel.getId(), "HST-01", "litres", true));

        LocalDate start = LocalDate.of(2026, 11, 1);
        double cumulative = 10_000.0;
        readingRepo.save(new Reading(0, meter.getId(), start, cumulative, LocalDateTime.now(), "Init"));

        // 7 baseline days of 1000 L/day
        for (int d = 1; d <= 7; d++) {
            cumulative += 1000.0;
            readingRepo.save(new Reading(0, meter.getId(), start.plusDays(d), cumulative, LocalDateTime.now(), ""));
        }

        // Day 8: +25% (1250 L) -> below default 30% threshold
        LocalDate day8 = start.plusDays(8);
        cumulative += 1250.0;
        readingRepo.save(new Reading(0, meter.getId(), day8, cumulative, LocalDateTime.now(), ""));
        assertTrue(anomalyService.detect(meter.getId(), day8).isEmpty());

        // Lowering threshold to 20% persists in DB and triggers on Day 8
        anomalyService.setThresholdPercent(20.0);
        assertEquals(20.0, db.getAnomalyThresholdPercent(), 1e-6);

        Optional<Alert> alertOpt = anomalyService.detect(meter.getId(), day8);
        assertTrue(alertOpt.isPresent());
        Alert alert = alertOpt.get();
        assertEquals("POSSIBLE_ANOMALY", alert.getStatus());
        assertEquals(1250.0, alert.getActualUse(), 1e-6);
        assertEquals(1000.0, alert.getBaselineUse(), 1e-6);
        assertEquals(25.0, alert.getPercentIncrease(), 1e-6);

        String explanation = anomalyService.formatAlertExplanation(alert, meter, hostel);
        assertTrue(explanation.toLowerCase().contains("possible anomaly"));
        assertFalse(explanation.toLowerCase().contains("confirmed leak"));
        assertTrue(explanation.contains("1250.0"));
        assertTrue(explanation.contains("1000.0"));
    }

    @Test
    void shouldRunParallelDetectionAcrossMultipleMeters() {
        Building b1 = buildingRepo.save(new Building(0, "Hostel 1", AreaType.HOSTEL, ""));
        Building b2 = buildingRepo.save(new Building(0, "Canteen 1", AreaType.CANTEEN, ""));
        Meter m1 = meterRepo.save(new Meter(0, b1.getId(), "M-1", "litres", true));
        Meter m2 = meterRepo.save(new Meter(0, b2.getId(), "M-2", "litres", true));

        LocalDate start = LocalDate.of(2026, 11, 1);
        double c1 = 1000.0;
        double c2 = 2000.0;
        readingRepo.save(new Reading(0, m1.getId(), start, c1, LocalDateTime.now(), ""));
        readingRepo.save(new Reading(0, m2.getId(), start, c2, LocalDateTime.now(), ""));

        for (int d = 1; d <= 5; d++) {
            c1 += 500.0;
            c2 += 500.0;
            readingRepo.save(new Reading(0, m1.getId(), start.plusDays(d), c1, LocalDateTime.now(), ""));
            readingRepo.save(new Reading(0, m2.getId(), start.plusDays(d), c2, LocalDateTime.now(), ""));
        }

        LocalDate spikeDay = start.plusDays(6);
        readingRepo.save(new Reading(0, m1.getId(), spikeDay, c1 + 900.0, LocalDateTime.now(), "Spike"));
        readingRepo.save(new Reading(0, m2.getId(), spikeDay, c2 + 520.0, LocalDateTime.now(), "Normal"));

        List<Alert> alerts = anomalyService.detectAllForDate(spikeDay);
        assertEquals(1, alerts.size());
        assertEquals(m1.getId(), alerts.get(0).getMeterId());
    }

    @Test
    void shouldProvideTailoredRecommendationsAndMeterCategoryInheritance() {
        for (AreaType type : AreaType.values()) {
            List<Recommendation> recs = recommendationService.getRecommendations(type);
            assertFalse(recs.isEmpty(), "Expected recommendations for " + type);
        }

        Building hostel = new Building(1, "Cauvery Hostel", AreaType.HOSTEL, "");
        Alert sampleAlert = new Alert(1, 1, 1, LocalDate.of(2026, 11, 18), 16000, 10000, 60.0, "POSSIBLE_ANOMALY");
        List<Recommendation> buildingRecs = recommendationService.getRecommendationsForBuilding(
            hostel, List.of(sampleAlert), 16000.0, 9000.0
        );
        assertTrue(buildingRecs.get(0).title().toLowerCase().contains("possible anomaly"));

        Meter hostelMeter = new HostelMeter(1, 1, "H-1", "litres", true);
        Meter labMeter = new LabMeter(2, 2, "L-1", "litres", true);
        Meter canteenMeter = new CanteenMeter(3, 3, "C-1", "litres", true);
        Meter deptMeter = new DepartmentMeter(4, 4, "D-1", "litres", true);

        assertEquals("HOSTEL", hostelMeter.getCategoryLabel());
        assertEquals(HostelMeter.HOSTEL_THRESHOLD_PERCENT, hostelMeter.getDefaultAnomalyThresholdPercent());
        assertEquals("LAB", labMeter.getCategoryLabel());
        assertEquals("CANTEEN", canteenMeter.getCategoryLabel());
        assertEquals("DEPARTMENT", deptMeter.getCategoryLabel());
    }
}
