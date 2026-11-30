package model;

/**
 * Custom checked/runtime exception thrown when a water meter reading violates
 * domain validation rules (e.g., negative value, lower than previous reading,
 * higher than next reading on edit, future date, or duplicate meter/date).
 */
public class InvalidReadingException extends RuntimeException {

    public enum Reason {
        NULL_READING,
        INVALID_METER,
        MISSING_DATE,
        FUTURE_DATE,
        NEGATIVE_VALUE,
        NON_FINITE_VALUE,
        DUPLICATE_DATE,
        LOWER_THAN_PREVIOUS,
        HIGHER_THAN_NEXT
    }

    private final Reason reason;

    public InvalidReadingException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public InvalidReadingException(String message) {
        this(null, message);
    }

    public Reason getReason() {
        return reason;
    }
}
