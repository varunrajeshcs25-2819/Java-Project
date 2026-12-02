package report;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import javafx.print.PageLayout;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.transform.Scale;
import javafx.stage.Window;
import report.Report.AlertLine;
import report.Report.AreaSummary;
import service.BuildingConsumption;
import service.Recommendation;

/**
 * Produces a clean, black-on-white, page-friendly HTML report view and also
 * supports JavaFX {@link PrinterJob} printing.
 */
public class PrintView {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);

    public String generateHtml(Report report) {
        Objects.requireNonNull(report, "report must not be null");
        StringBuilder html = new StringBuilder();
        html.append("""
            <!DOCTYPE html>
            <html lang="en">
            <head>
            <meta charset="UTF-8">
            <title>Campus Water Audit Report</title>
            <style>
              body { font-family: "Segoe UI", Arial, sans-serif; color: #111; background: #fff; margin: 28px; line-height: 1.45; }
              h1 { font-size: 20px; margin: 0 0 4px 0; }
              h2 { font-size: 14px; margin: 20px 0 8px 0; border-bottom: 1px solid #bbb; padding-bottom: 3px; text-transform: uppercase; letter-spacing: 0.04em; }
              .meta { color: #444; font-size: 12px; margin-bottom: 14px; }
              .summary { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin: 12px 0; }
              .box { border: 1px solid #ccc; padding: 8px 10px; }
              .box .label { font-size: 11px; color: #555; }
              .box .val { font-size: 16px; font-weight: 600; margin-top: 2px; }
              .note { border-left: 3px solid #333; padding: 6px 10px; background: #f7f7f7; font-size: 12px; margin: 10px 0; }
              table { width: 100%; border-collapse: collapse; font-size: 12px; margin-top: 6px; }
              th, td { border: 1px solid #ccc; padding: 6px 8px; text-align: left; }
              th { background: #f2f2f2; font-weight: 600; }
              td.num, th.num { text-align: right; }
              ul { margin: 6px 0 0 18px; padding: 0; font-size: 12px; }
              li { margin-bottom: 5px; }
              @media print { body { margin: 12mm; } .no-print { display: none; } }
            </style>
            </head>
            <body>
            """);

        html.append("<h1>Campus Water Conservation &amp; Consumption Report</h1>\n");
        html.append("<div class=\"meta\">Period: ")
            .append(escapeHtml(DATE_FMT.format(report.getFrom())))
            .append(" to ")
            .append(escapeHtml(DATE_FMT.format(report.getTo())))
            .append(" (").append(report.getDays()).append(report.getDays() == 1 ? " day" : " days").append(")")
            .append(" &middot; Generated on ").append(escapeHtml(DT_FMT.format(report.getGeneratedAt())))
            .append("</div>\n");

        html.append("<div class=\"summary\">\n");
        appendSummaryBox(html, "Total Consumption", formatLitres(report.getTotalLitres()));
        appendSummaryBox(html, "Daily Average", formatLitres(report.getDailyAverage()));
        appendSummaryBox(html, "Peak Day", report.getPeakDay() == null
            ? "None"
            : formatLitres(report.getPeakDay().getLitres()) + " (" + DATE_FMT.format(report.getPeakDay().getDate()) + ")");
        appendSummaryBox(html, "Possible Anomalies", String.valueOf(report.getAlerts().size()));
        html.append("</div>\n");

        html.append("<div class=\"note\">").append(escapeHtml(report.getAnomalyNote())).append("</div>\n");

        html.append("<h2>Building Totals</h2>\n");
        if (report.getBuildingTotals().isEmpty()) {
            html.append("<p>No building consumption data recorded for this range.</p>\n");
        } else {
            html.append("<table><thead><tr><th>Rank</th><th>Building</th><th>Area Type</th><th class=\"num\">Total (L)</th><th class=\"num\">Daily Avg (L)</th><th class=\"num\">Share %</th></tr></thead><tbody>\n");
            for (BuildingConsumption bc : report.getBuildingTotals()) {
                html.append("<tr><td>").append(bc.getRank())
                    .append("</td><td>").append(escapeHtml(bc.getBuildingName()))
                    .append("</td><td>").append(escapeHtml(bc.getAreaType() != null ? bc.getAreaType().name() : ""))
                    .append("</td><td class=\"num\">").append(formatNumber(bc.getTotalLitres()))
                    .append("</td><td class=\"num\">").append(formatNumber(bc.getAverageDailyLitres()))
                    .append("</td><td class=\"num\">").append(String.format(Locale.ROOT, "%.1f%%", bc.getSharePercent()))
                    .append("</td></tr>\n");
            }
            html.append("</tbody></table>\n");
        }

        html.append("<h2>Highest-Use Areas</h2>\n");
        if (report.getHighestUseAreas().isEmpty()) {
            html.append("<p>No area consumption data recorded for this range.</p>\n");
        } else {
            html.append("<table><thead><tr><th>Area Type</th><th class=\"num\">Total (L)</th><th class=\"num\">Share %</th></tr></thead><tbody>\n");
            for (AreaSummary area : report.getHighestUseAreas()) {
                html.append("<tr><td>").append(escapeHtml(area.areaType().name()))
                    .append("</td><td class=\"num\">").append(formatNumber(area.totalLitres()))
                    .append("</td><td class=\"num\">").append(String.format(Locale.ROOT, "%.1f%%", area.sharePercent()))
                    .append("</td></tr>\n");
            }
            html.append("</tbody></table>\n");
        }

        html.append("<h2>Possible Anomalies</h2>\n");
        if (report.getAlerts().isEmpty()) {
            html.append("<p>No possible anomalies flagged in this period.</p>\n");
        } else {
            html.append("<table><thead><tr><th>Date</th><th>Building</th><th>Meter</th><th class=\"num\">Used (L)</th><th class=\"num\">Baseline Avg (L)</th><th class=\"num\">Increase %</th><th>Status</th></tr></thead><tbody>\n");
            for (AlertLine a : report.getAlerts()) {
                html.append("<tr><td>").append(escapeHtml(DATE_FMT.format(a.date())))
                    .append("</td><td>").append(escapeHtml(a.buildingName()))
                    .append("</td><td>").append(escapeHtml(a.meterCode()))
                    .append("</td><td class=\"num\">").append(formatNumber(a.actualUse()))
                    .append("</td><td class=\"num\">").append(formatNumber(a.baselineUse()))
                    .append("</td><td class=\"num\">").append(String.format(Locale.ROOT, "+%.1f%%", a.percentIncrease()))
                    .append("</td><td>").append(escapeHtml(a.status()))
                    .append("</td></tr>\n");
            }
            html.append("</tbody></table>\n");
        }

        html.append("<h2>Conservation Suggestions</h2>\n<ul>\n");
        for (Recommendation rec : report.getRecommendations()) {
            String scope = rec.getAreaType() != null ? rec.getAreaType().name() : "CAMPUS";
            html.append("<li><strong>[").append(escapeHtml(scope)).append(" · ")
                .append(escapeHtml(rec.getPriority().name())).append("] ")
                .append(escapeHtml(rec.getTitle())).append(":</strong> ")
                .append(escapeHtml(rec.getDescription())).append("</li>\n");
        }
        html.append("</ul>\n");
        html.append("<script class=\"no-print\">/* Open print dialog manually via browser Ctrl+P if needed */</script>\n");
        html.append("</body>\n</html>\n");
        return html.toString();
    }

    public Path writeHtml(Report report, Path outputPath) throws IOException {
        Objects.requireNonNull(report, "report must not be null");
        Objects.requireNonNull(outputPath, "outputPath must not be null");
        Path resolved = outputPath.toAbsolutePath();
        if (resolved.getParent() != null) {
            Files.createDirectories(resolved.getParent());
        }
        Files.writeString(resolved, generateHtml(report), StandardCharsets.UTF_8);
        return resolved;
    }

    public Path exportTempHtmlAndOpen(Report report) throws IOException {
        Path tempHtml = Files.createTempFile("water-audit-report-", ".html");
        writeHtml(report, tempHtml);
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(tempHtml.toUri());
        }
        return tempHtml;
    }

    public boolean printNode(Node reportNode, Window owner) {
        Objects.requireNonNull(reportNode, "reportNode must not be null");
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            return false;
        }
        if (!job.showPrintDialog(owner)) {
            return false;
        }
        PageLayout layout = job.getJobSettings().getPageLayout();
        double width = Math.max(1.0, reportNode.getBoundsInParent().getWidth());
        double height = Math.max(1.0, reportNode.getBoundsInParent().getHeight());
        double scale = Math.min(1.0, Math.min(layout.getPrintableWidth() / width, layout.getPrintableHeight() / height));
        Scale transform = new Scale(scale, scale);
        reportNode.getTransforms().add(transform);
        try {
            boolean printed = job.printPage(reportNode);
            if (printed) {
                job.endJob();
            }
            return printed;
        } finally {
            reportNode.getTransforms().remove(transform);
        }
    }

    private static void appendSummaryBox(StringBuilder html, String label, String value) {
        html.append("<div class=\"box\"><div class=\"label\">")
            .append(escapeHtml(label))
            .append("</div><div class=\"val\">")
            .append(escapeHtml(value))
            .append("</div></div>\n");
    }

    private static String formatLitres(double litres) {
        return formatNumber(litres) + " L";
    }

    private static String formatNumber(double value) {
        return String.format(Locale.ENGLISH, "%,.0f", value);
    }

    public static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;");
    }
}
