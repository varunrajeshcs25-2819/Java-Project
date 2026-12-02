package ui.data.mock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import ui.UiFormat;
import ui.data.BuildingUsage;

/**
 * Temporary CSV export used by the Reports screen until the team's
 * report.CsvExporter is on main.
 */
public final class UiCsvExport {

    private UiCsvExport() {
    }

    public static void write(UiReport report, Path file) throws IOException {
        StringBuilder csv = new StringBuilder();
        line(csv, "Campus water consumption report");
        line(csv, "From", UiFormat.date(report.from()));
        line(csv, "To", UiFormat.date(report.to()));
        line(csv, "Generated", UiFormat.date(report.generatedAt()));
        line(csv, "Total litres", plain(report.totalLitres()));
        line(csv, "Average litres per day", plain(report.dailyAverage()));
        if (report.peakDay() != null) {
            line(csv, "Peak day", UiFormat.date(report.peakDay().getDate()), plain(report.peakDay().getLitres()));
        }
        csv.append('\n');

        line(csv, "Building", "Area type", "Total litres", "Average litres per day", "Share %");
        for (BuildingUsage b : report.buildings()) {
            line(csv, b.buildingName(),
                    b.areaType() == null ? "" : UiFormat.titleCase(b.areaType().name()),
                    plain(b.totalLitres()),
                    plain(b.totalLitres() / report.days()),
                    String.format(Locale.ROOT, "%.1f", b.sharePercent()));
        }
        csv.append('\n');

        line(csv, "Date", "Building", "Meter", "Litres used", "Recent average litres", "Increase %", "Status");
        for (UiReport.AlertLine a : report.alerts()) {
            line(csv, UiFormat.date(a.date()), a.buildingName(), a.meterCode(),
                    plain(a.actualUse()), plain(a.baselineUse()),
                    String.format(Locale.ROOT, "%.1f", a.percentIncrease()), "Possible anomaly");
        }
        Files.writeString(file, csv.toString(), StandardCharsets.UTF_8);
    }

    private static String plain(double litres) {
        return String.valueOf(Math.round(litres));
    }

    private static void line(StringBuilder csv, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(escape(cells[i]));
        }
        csv.append('\n');
    }

    private static String escape(String cell) {
        if (cell == null) {
            return "";
        }
        if (cell.contains(",") || cell.contains("\"") || cell.contains("\n")) {
            return "\"" + cell.replace("\"", "\"\"") + "\"";
        }
        return cell;
    }
}
