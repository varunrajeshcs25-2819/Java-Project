package service;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import model.AreaType;
import model.Building;
import model.InvalidReadingException;
import model.InvalidReadingException.Reason;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationServiceTest {

    @TempDir
    Path tempDir;

    private ReadingRepository readingRepo;
    private Meter meter;
    private ValidationService validationService;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        Database db = new Database(tempDir.resolve("validation.db").toString());
        BuildingRepository buildingRepo = new BuildingRepository(db);
        MeterRepository meterRepo = new MeterRepository(db);
        readingRepo = new ReadingRepository(db);

        Building building = buildingRepo.save(new Building(0, "Hostel A", AreaType.HOSTEL, "Main wing"));
        meter = meterRepo.save(new Meter(0, building.getId(), "MTR-001", "litres", true));

        today = LocalDate.of(2026, 11, 20);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC);
        validationService = new ValidationService(readingRepo, meterRepo, fixedClock);
    }

    @Test
    void shouldRejectNegativeFutureAndNonFiniteValues() {
        ValidationResult negative = validationService.validateForCreate(
            new Reading(0, meter.getId(), today, -10.0, LocalDateTime.now(), "")
        );
        assertFalse(negative.isValid());
        assertEquals(Reason.NEGATIVE_VALUE, negative.getFirstReason());
        assertTrue(negative.getMessage().toLowerCase().contains("negative"));

        ValidationResult future = validationService.validateForCreate(
            new Reading(0, meter.getId(), today.plusDays(1), 500.0, LocalDateTime.now(), "")
        );
        assertFalse(future.isValid());
        assertEquals(Reason.FUTURE_DATE, future.getFirstReason());

        ValidationResult nan = validationService.validateForCreate(
            new Reading(0, meter.getId(), today, Double.NaN, LocalDateTime.now(), "")
        );
        assertFalse(nan.isValid());
        assertEquals(Reason.NON_FINITE_VALUE, nan.getFirstReason());
    }

    @Test
    void shouldRejectDuplicateDateAndLowerThanPreviousAndAcceptEqual() {
        readingRepo.save(new Reading(0, meter.getId(), today.minusDays(2), 1000.0, LocalDateTime.now(), "Day 1"));

        ValidationResult duplicate = validationService.validateForCreate(
            new Reading(0, meter.getId(), today.minusDays(2), 1100.0, LocalDateTime.now(), "Dup")
        );
        assertFalse(duplicate.isValid());
        assertEquals(Reason.DUPLICATE_DATE, duplicate.getFirstReason());

        ValidationResult lower = validationService.validateForCreate(
            new Reading(0, meter.getId(), today.minusDays(1), 950.0, LocalDateTime.now(), "Lower")
        );
        assertFalse(lower.isValid());
        assertEquals(Reason.LOWER_THAN_PREVIOUS, lower.getFirstReason());
        assertTrue(lower.getMessage().contains("1000"));

        ValidationResult equal = validationService.validateForCreate(
            new Reading(0, meter.getId(), today.minusDays(1), 1000.0, LocalDateTime.now(), "Zero use")
        );
        assertTrue(equal.isValid());
    }

    @Test
    void shouldValidateEditAgainstPreviousAndNextReadings() {
        readingRepo.save(new Reading(0, meter.getId(), today.minusDays(3), 1000.0, LocalDateTime.now(), "R1"));
        Reading middle = readingRepo.save(
            new Reading(0, meter.getId(), today.minusDays(2), 1500.0, LocalDateTime.now(), "R2")
        );
        readingRepo.save(new Reading(0, meter.getId(), today.minusDays(1), 2000.0, LocalDateTime.now(), "R3"));

        middle.setValue(900.0);
        ValidationResult belowPrev = validationService.validateForUpdate(middle);
        assertFalse(belowPrev.isValid());
        assertEquals(Reason.LOWER_THAN_PREVIOUS, belowPrev.getFirstReason());

        middle.setValue(2200.0);
        ValidationResult aboveNext = validationService.validateForUpdate(middle);
        assertFalse(aboveNext.isValid());
        assertEquals(Reason.HIGHER_THAN_NEXT, aboveNext.getFirstReason());
        assertTrue(aboveNext.getMessage().contains("2000"));

        middle.setValue(1750.0);
        assertTrue(validationService.validateForUpdate(middle).isValid());
    }

    @Test
    void shouldThrowCustomExceptionWhenCallingValidateOrThrow() {
        Reading invalid = new Reading(0, meter.getId(), today, -1.0, LocalDateTime.now(), "");
        InvalidReadingException ex = assertThrows(
            InvalidReadingException.class,
            () -> validationService.validateOrThrow(invalid, false)
        );
        assertEquals(Reason.NEGATIVE_VALUE, ex.getReason());
    }
}
