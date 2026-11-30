package service;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import model.AreaType;
import model.Building;
import model.Meter;
import model.Reading;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repository.BuildingRepository;
import repository.Database;
import repository.MeterRepository;
import repository.ReadingRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsumptionServiceTest {

    @TempDir
    Path tempDir;

    private BuildingRepository buildingRepo;
    private MeterRepository meterRepo;
    private ReadingRepository readingRepo;
    private ConsumptionService consumptionService;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        Database db = new Database(tempDir.resolve("consumption.db").toString());
        buildingRepo = new BuildingRepository(db);
        meterRepo = new MeterRepository(db);
        readingRepo = new ReadingRepository(db);

        today = LocalDate.of(2026, 11, 20);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC);
        consumptionService = new ConsumptionService(buildingRepo, meterRepo, readingRepo, fixedClock);
    }

    @Test
    void shouldComputeDailyWeeklyMonthlyAndGapSpreadCorrectly() {
        Building hostel = buildingRepo.save(new Building(0, "Hostel A", AreaType.HOSTEL, ""));
        Meter m1 = meterRepo.save(new Meter(0, hostel.getId(), "M-1", "litres", true));

        // Nov 10: baseline 1000 (0.0 usage)
        // Nov 11: 1400 -> 400
        // Nov 12: 1400 -> 0 (equal reading)
        // Nov 15 (3-day gap from Nov 12): 2300 -> 900 spread as 300/day on Nov 13, 14, 15
        readingRepo.save(new Reading(0, m1.getId(), LocalDate.of(2026, 11, 10), 1000.0, LocalDateTime.now(), ""));
        readingRepo.save(new Reading(0, m1.getId(), LocalDate.of(2026, 11, 11), 1400.0, LocalDateTime.now(), ""));
        readingRepo.save(new Reading(0, m1.getId(), LocalDate.of(2026, 11, 12), 1400.0, LocalDateTime.now(), ""));
        readingRepo.save(new Reading(0, m1.getId(), LocalDate.of(2026, 11, 15), 2300.0, LocalDateTime.now(), ""));

        assertEquals(0.0, consumptionService.dailyUsage(m1.getId(), LocalDate.of(2026, 11, 10)), 1e-6);
        assertEquals(400.0, consumptionService.dailyUsage(m1.getId(), LocalDate.of(2026, 11, 11)), 1e-6);
        assertEquals(0.0, consumptionService.dailyUsage(m1.getId(), LocalDate.of(2026, 11, 12)), 1e-6);
        assertEquals(300.0, consumptionService.dailyUsage(m1.getId(), LocalDate.of(2026, 11, 13)), 1e-6);
        assertEquals(300.0, consumptionService.dailyUsage(m1.getId(), LocalDate.of(2026, 11, 14)), 1e-6);
        assertEquals(300.0, consumptionService.dailyUsage(m1.getId(), LocalDate.of(2026, 11, 15)), 1e-6);

        assertEquals(1300.0, consumptionService.monthlyUsage(m1.getId(), YearMonth.of(2026, 11)), 1e-6);
        assertEquals(900.0, consumptionService.weeklyUsage(m1.getId(), LocalDate.of(2026, 11, 18)), 1e-6);
        assertEquals(1300.0, consumptionService.monthToDateTotal(), 1e-6);

        List<TrendPoint> trend = consumptionService.meterTrend(
            m1.getId(), LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 15)
        );
        assertEquals(6, trend.size());
        assertTrue(trend.get(3).isEstimatedFromGap());
    }

    @Test
    void shouldCompareBuildingsRankAndAggregateByAreaType() {
        Building hostel = buildingRepo.save(new Building(0, "Cauvery Hostel", AreaType.HOSTEL, ""));
        Building lab = buildingRepo.save(new Building(0, "Hydraulics Lab", AreaType.LAB, ""));
        Building canteen = buildingRepo.save(new Building(0, "Main Canteen", AreaType.CANTEEN, ""));

        Meter hm = meterRepo.save(new Meter(0, hostel.getId(), "H-1", "litres", true));
        Meter lm = meterRepo.save(new Meter(0, lab.getId(), "L-1", "litres", true));
        Meter cm = meterRepo.save(new Meter(0, canteen.getId(), "C-1", "litres", true));

        LocalDate d1 = today.minusDays(2);
        LocalDate d2 = today.minusDays(1);

        readingRepo.save(new Reading(0, hm.getId(), d1, 10_000.0, LocalDateTime.now(), ""));
        readingRepo.save(new Reading(0, hm.getId(), d2, 16_000.0, LocalDateTime.now(), "")); // 6000

        readingRepo.save(new Reading(0, lm.getId(), d1, 5_000.0, LocalDateTime.now(), ""));
        readingRepo.save(new Reading(0, lm.getId(), d2, 6_000.0, LocalDateTime.now(), "")); // 1000

        readingRepo.save(new Reading(0, cm.getId(), d1, 8_000.0, LocalDateTime.now(), ""));
        readingRepo.save(new Reading(0, cm.getId(), d2, 11_000.0, LocalDateTime.now(), "")); // 3000

        List<BuildingConsumption> ranked = consumptionService.compareBuildings(d1, today);
        assertEquals(3, ranked.size());
        assertEquals("Cauvery Hostel", ranked.get(0).getBuildingName());
        assertEquals(1, ranked.get(0).getRank());
        assertEquals(6000.0, ranked.get(0).getTotalLitres(), 1e-6);
        assertEquals(60.0, ranked.get(0).getSharePercent(), 1e-6);

        assertEquals("Main Canteen", ranked.get(1).getBuildingName());
        assertEquals("Hydraulics Lab", ranked.get(2).getBuildingName());

        Map<AreaType, Double> byArea = consumptionService.usageByAreaType(d1, today);
        assertEquals(6000.0, byArea.get(AreaType.HOSTEL), 1e-6);
        assertEquals(3000.0, byArea.get(AreaType.CANTEEN), 1e-6);
        assertEquals(1000.0, byArea.get(AreaType.LAB), 1e-6);
        assertEquals(0.0, byArea.get(AreaType.DEPARTMENT), 1e-6);
    }
}
