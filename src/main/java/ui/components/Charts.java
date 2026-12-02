package ui.components;

import java.time.LocalDate;
import javafx.scene.chart.NumberAxis;
import javafx.util.StringConverter;
import ui.UiFormat;

/**
 * Axis helpers so every chart formats litres and dates the same way.
 */
public final class Charts {

    private Charts() {
    }

    /** Value axis showing litres (L / kL), starting at zero. */
    public static NumberAxis litresAxis() {
        return litresAxis(true);
    }

    /** Value axis showing litres; when fromZero is false it zooms in on the data. */
    public static NumberAxis litresAxis(boolean fromZero) {
        NumberAxis axis = new NumberAxis();
        axis.setForceZeroInRange(fromZero);
        axis.setMinorTickVisible(false);
        axis.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number value) {
                double v = value.doubleValue();
                return Math.abs(v) >= 1000
                        ? UiFormat.number(v / 1000.0) + " kL"
                        : UiFormat.number(v) + " L";
            }

            @Override
            public Number fromString(String s) {
                return 0;
            }
        });
        return axis;
    }

    /** X axis where each value is a LocalDate stored as its epoch day. */
    public static NumberAxis dateAxis(LocalDate from, LocalDate to, int tickDays) {
        NumberAxis axis = new NumberAxis(from.toEpochDay(), to.toEpochDay(), tickDays);
        axis.setAutoRanging(false);
        axis.setMinorTickVisible(false);
        axis.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return UiFormat.shortDate(LocalDate.ofEpochDay(Math.round(value.doubleValue())));
            }

            @Override
            public Number fromString(String s) {
                return 0;
            }
        });
        return axis;
    }

    /** Sets a value axis to 0..a round number above max, with about the given number of ticks. */
    public static void fitAxis(NumberAxis axis, double max, int ticks) {
        double rawStep = Math.max(1, max) / ticks;
        double magnitude = Math.pow(10, Math.floor(Math.log10(rawStep)));
        double step = magnitude;
        for (double m : new double[] {1, 2, 2.5, 5, 10}) {
            if (magnitude * m >= rawStep) {
                step = magnitude * m;
                break;
            }
        }
        axis.setAutoRanging(false);
        axis.setLowerBound(0);
        axis.setUpperBound(Math.ceil(max / step) * step);
        axis.setTickUnit(step);
    }

    /** Moves the date axis to a new range without rebuilding the chart. */
    public static void setDateRange(NumberAxis axis, LocalDate from, LocalDate to, int tickDays) {
        axis.setLowerBound(from.toEpochDay());
        axis.setUpperBound(to.toEpochDay());
        axis.setTickUnit(tickDays);
    }
}
