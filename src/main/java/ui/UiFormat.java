package ui;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Formatting helpers so numbers, units and dates look the same everywhere.
 */
public final class UiFormat {

    private UiFormat() {
    }

    private static NumberFormat wholeNumber() {
        NumberFormat f = NumberFormat.getNumberInstance(UiConstants.LOCALE);
        f.setMaximumFractionDigits(0);
        return f;
    }

    private static NumberFormat oneDecimal() {
        NumberFormat f = NumberFormat.getNumberInstance(UiConstants.LOCALE);
        f.setMinimumFractionDigits(1);
        f.setMaximumFractionDigits(1);
        return f;
    }

    public static String number(double value) {
        return wholeNumber().format(value);
    }

    /** Litres, switching to kL for large values. */
    public static String litres(double value) {
        return litres(value, true);
    }

    /** Litres; when compact is false the value is always shown in L. */
    public static String litres(double value, boolean compact) {
        if (compact && Math.abs(value) >= UiConstants.LARGE_UNIT_FROM) {
            return oneDecimal().format(value / 1000.0) + " " + UiConstants.UNIT_LARGE;
        }
        return wholeNumber().format(value) + " " + UiConstants.UNIT;
    }

    public static String percent(double value) {
        return percent(value, false);
    }

    public static String percent(double value, boolean signed) {
        String text = oneDecimal().format(Math.abs(value)) + "%";
        if (!signed) {
            return value < 0 ? "-" + text : text;
        }
        return (value < 0 ? "-" : "+") + text;
    }

    public static String date(LocalDate date) {
        return date == null ? "" : UiConstants.DATE_FORMAT.format(date);
    }

    public static String date(LocalDateTime dateTime) {
        return dateTime == null ? "" : UiConstants.DATE_TIME_FORMAT.format(dateTime);
    }

    public static String shortDate(LocalDate date) {
        return date == null ? "" : UiConstants.SHORT_DATE_FORMAT.format(date);
    }

    /** "HOSTEL" -> "Hostel". */
    public static String titleCase(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String lower = raw.replace('_', ' ').toLowerCase(UiConstants.LOCALE);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
