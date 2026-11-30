package service;

import java.util.Collections;
import java.util.List;
import model.InvalidReadingException;

/**
 * Immutable result returned by {@link ValidationService} containing validation status
 * and human-readable messages ready to display in UI forms or import logs.
 */
public final class ValidationResult {
    private final boolean valid;
    private final List<String> errors;
    private final List<InvalidReadingException.Reason> reasons;

    private ValidationResult(boolean valid, List<String> errors, List<InvalidReadingException.Reason> reasons) {
        this.valid = valid;
        this.errors = Collections.unmodifiableList(errors);
        this.reasons = Collections.unmodifiableList(reasons);
    }

    public static ValidationResult ok() {
        return new ValidationResult(true, List.of(), List.of());
    }

    public static ValidationResult invalid(List<String> errors, List<InvalidReadingException.Reason> reasons) {
        return new ValidationResult(false, List.copyOf(errors), List.copyOf(reasons));
    }

    public boolean isValid() {
        return valid;
    }

    public List<String> getErrors() {
        return errors;
    }

    public List<InvalidReadingException.Reason> getReasons() {
        return reasons;
    }

    public String getFirstError() {
        return errors.isEmpty() ? "" : errors.get(0);
    }

    public InvalidReadingException.Reason getFirstReason() {
        return reasons.isEmpty() ? null : reasons.get(0);
    }

    public String getMessage() {
        return valid ? "" : String.join(" ", errors);
    }
}
