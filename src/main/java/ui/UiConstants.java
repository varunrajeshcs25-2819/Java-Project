package ui;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Shared sizes, formats and labels used across every screen.
 */
public final class UiConstants {

    private UiConstants() {
    }

    public static final String APP_TITLE = "Campus Water Audit";
    public static final String APP_SUBTITLE = "Consumption monitoring";

    public static final double WINDOW_WIDTH = 1280;
    public static final double WINDOW_HEIGHT = 800;
    public static final double MIN_WIDTH = 1024;
    public static final double MIN_HEIGHT = 680;
    public static final double SIDEBAR_WIDTH = 216;

    public static final double SPACE_XS = 4;
    public static final double SPACE_S = 8;
    public static final double SPACE_M = 16;
    public static final double SPACE_L = 24;
    public static final double SPACE_XL = 32;

    public static final Locale LOCALE = Locale.of("en", "IN");
    public static final String DATE_PATTERN = "dd MMM yyyy";
    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern(DATE_PATTERN, Locale.ENGLISH);
    public static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
    public static final DateTimeFormatter SHORT_DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);

    public static final String UNIT = "L";
    public static final String UNIT_LARGE = "kL";
    public static final double LARGE_UNIT_FROM = 10_000;

    public static final double DEFAULT_THRESHOLD_PERCENT = 30.0;
    public static final int DEFAULT_BASELINE_DAYS = 7;
    public static final int DEFAULT_TREND_DAYS = 30;

    public static final String STYLESHEET = "/styles/app.css";
}
