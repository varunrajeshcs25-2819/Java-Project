package service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import model.Building;
import model.InvalidReadingException;
import model.InvalidReadingException.Reason;
import model.Meter;
import model.Reading;
import repository.MeterRepository;
import repository.ReadingRepository;

/**
 * Validates meter readings, buildings, and meters before persistence.
 * Returns clear, human-readable messages for UI display and also supports
 * throwing {@link InvalidReadingException} for programmatic callers.
 */
public class ValidationService {
    private final ReadingRepository readingRepository;
    private final MeterRepository meterRepository;
    private final Clock clock;

    public ValidationService(ReadingRepository readingRepository) {
        this(readingRepository, null, Clock.systemDefaultZone());
    }

    public ValidationService(ReadingRepository readingRepository, MeterRepository meterRepository) {
        this(readingRepository, meterRepository, Clock.systemDefaultZone());
    }

    public ValidationService(ReadingRepository readingRepository, MeterRepository meterRepository, Clock clock) {
        this.readingRepository = Objects.requireNonNull(readingRepository, "readingRepository must not be null");
        this.meterRepository = meterRepository;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public ValidationResult validateForCreate(Reading reading) {
        return validate(reading, false, LocalDate.now(clock));
    }

    public ValidationResult validateForUpdate(Reading reading) {
        return validate(reading, true, LocalDate.now(clock));
    }

    public ValidationResult validate(Reading reading, boolean isEdit) {
        return validate(reading, isEdit, LocalDate.now(clock));
    }

    public ValidationResult validate(Reading reading, boolean isEdit, LocalDate referenceToday) {
        List<String> errors = new ArrayList<>();
        List<Reason> reasons = new ArrayList<>();

        if (reading == null) {
            errors.add("Reading details are required.");
            reasons.add(Reason.NULL_READING);
            return ValidationResult.invalid(errors, reasons);
        }

        if (reading.getMeterId() <= 0) {
            errors.add("Please select a valid water meter.");
            reasons.add(Reason.INVALID_METER);
        } else if (meterRepository != null) {
            boolean meterExists = meterRepository.findAll().stream()
                .anyMatch(m -> m.getId() == reading.getMeterId());
            if (!meterExists) {
                errors.add("Selected water meter (ID " + reading.getMeterId() + ") was not found.");
                reasons.add(Reason.INVALID_METER);
            }
        }

        LocalDate readingDate = reading.getReadingDate();
        if (readingDate == null) {
            errors.add("Reading date is required.");
            reasons.add(Reason.MISSING_DATE);
        } else if (referenceToday != null && readingDate.isAfter(referenceToday)) {
            errors.add("Reading date (" + readingDate + ") cannot be in the future.");
            reasons.add(Reason.FUTURE_DATE);
        }

        double value = reading.getValue();
        boolean finiteValue = Double.isFinite(value);
        if (!finiteValue) {
            errors.add("Meter reading must be a valid finite number.");
            reasons.add(Reason.NON_FINITE_VALUE);
        } else if (value < 0.0) {
            errors.add("Meter reading cannot be negative (entered " + formatValue(value) + ").");
            reasons.add(Reason.NEGATIVE_VALUE);
        }

        if (reading.getMeterId() > 0 && readingDate != null && finiteValue && value >= 0.0) {
            List<Reading> meterReadings = readingRepository.findByMeter(reading.getMeterId());

            boolean duplicateDate = meterReadings.stream()
                .filter(existing -> !isSameEditedReading(existing, reading, isEdit))
                .anyMatch(existing -> readingDate.equals(existing.getReadingDate()));
            if (duplicateDate) {
                errors.add("A reading for this meter already exists on " + readingDate + ".");
                reasons.add(Reason.DUPLICATE_DATE);
            }

            Optional<Reading> previousReading = meterReadings.stream()
                .filter(existing -> !isSameEditedReading(existing, reading, isEdit))
                .filter(existing -> existing.getReadingDate() != null && existing.getReadingDate().isBefore(readingDate))
                .max(Comparator.comparing(Reading::getReadingDate));

            if (previousReading.isPresent() && value < previousReading.get().getValue()) {
                Reading prev = previousReading.get();
                errors.add(String.format(
                    "Reading (%s) cannot be lower than the previous reading of %s on %s.",
                    formatValue(value), formatValue(prev.getValue()), prev.getReadingDate()
                ));
                reasons.add(Reason.LOWER_THAN_PREVIOUS);
            }

            Optional<Reading> nextReading = meterReadings.stream()
                .filter(existing -> !isSameEditedReading(existing, reading, isEdit))
                .filter(existing -> existing.getReadingDate() != null && existing.getReadingDate().isAfter(readingDate))
                .min(Comparator.comparing(Reading::getReadingDate));

            if (nextReading.isPresent() && value > nextReading.get().getValue()) {
                Reading next = nextReading.get();
                errors.add(String.format(
                    "Reading (%s) cannot be higher than the next recorded reading of %s on %s.",
                    formatValue(value), formatValue(next.getValue()), next.getReadingDate()
                ));
                reasons.add(Reason.HIGHER_THAN_NEXT);
            }
        }

        return errors.isEmpty() ? ValidationResult.ok() : ValidationResult.invalid(errors, reasons);
    }

    public void validateOrThrow(Reading reading, boolean isEdit) {
        ValidationResult result = validate(reading, isEdit);
        if (!result.isValid()) {
            throw new InvalidReadingException(result.getFirstReason(), result.getMessage());
        }
    }

    public void validateOrThrow(Reading reading, boolean isEdit, LocalDate referenceToday) {
        ValidationResult result = validate(reading, isEdit, referenceToday);
        if (!result.isValid()) {
            throw new InvalidReadingException(result.getFirstReason(), result.getMessage());
        }
    }

    public ValidationResult validateBuilding(Building building) {
        List<String> errors = new ArrayList<>();
        List<Reason> reasons = new ArrayList<>();
        if (building == null) {
            errors.add("Building details are required.");
        } else {
            if (building.getName() == null || building.getName().isBlank()) {
                errors.add("Building name is required.");
            }
            if (building.getAreaType() == null) {
                errors.add("Area type (HOSTEL, LAB, CANTEEN, or DEPARTMENT) is required.");
            }
        }
        return errors.isEmpty() ? ValidationResult.ok() : ValidationResult.invalid(errors, reasons);
    }

    public ValidationResult validateMeter(Meter meter) {
        List<String> errors = new ArrayList<>();
        List<Reason> reasons = new ArrayList<>();
        if (meter == null) {
            errors.add("Meter details are required.");
        } else {
            if (meter.getBuildingId() <= 0) {
                errors.add("Meter must be assigned to a valid building.");
            }
            if (meter.getMeterCode() == null || meter.getMeterCode().isBlank()) {
                errors.add("Meter code is required.");
            }
            if (meter.getUnit() == null || meter.getUnit().isBlank()) {
                errors.add("Measurement unit is required.");
            }
        }
        return errors.isEmpty() ? ValidationResult.ok() : ValidationResult.invalid(errors, reasons);
    }

    private boolean isSameEditedReading(Reading existing, Reading candidate, boolean isEdit) {
        return isEdit && candidate.getId() > 0 && existing.getId() == candidate.getId();
    }

    private static String formatValue(double value) {
        if (value == Math.rint(value)) {
            return String.format("%.0f", value);
        }
        return String.format("%.2f", value);
    }
}
