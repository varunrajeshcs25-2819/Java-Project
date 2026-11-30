package ui.views;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import model.Alert;
import service.TrendPoint;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Charts;
import ui.components.Components;
import ui.data.BuildingUsage;
import ui.data.UiDataSource;

/**
 * Dashboard: today's and this month's consumption, recent possible
 * anomalies, the daily campus trend and a building comparison.
 */
public class DashboardView extends BaseView {

    private static final int ALERT_WINDOW_DAYS = 7;
    private static final int TREND_TICK_DAYS = 5;

    private record Snapshot(LocalDate today, double todayTotal, double yesterdayTotal, double monthToDate,
                            List<Alert> recentAlerts, List<TrendPoint> trend, List<BuildingUsage> buildings) {
    }

    private final HBox statsRow = new HBox(UiConstants.SPACE_M);
    private final StackPane chartsArea = new StackPane();
    private VBox chartsRow;
    private LineChart<Number, Number> trendChart;
    private NumberAxis trendXAxis;
    private BarChart<Number, String> buildingChart;
    private Label trendSubtitle;
    private Label buildingSubtitle;

    public DashboardView(UiDataSource data) {
        super(Page.DASHBOARD, data);
    }

    @Override
    protected Parent build() {
        statsRow.getChildren().setAll(
                Components.statCard("Today's consumption", "–"),
                Components.statCard("Month to date", "–"),
                Components.statCard("Possible anomalies", "–"),
                Components.statCard("Top-consuming building", "–"));
        statsRow.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        chartsRow = buildCharts();
        chartsArea.getChildren().setAll(chartsRow);
        VBox.setVgrow(chartsArea, Priority.ALWAYS);

        javafx.scene.control.ScrollPane scroll = scrollPage(new VBox(statsRow, chartsArea));
        scroll.setFitToHeight(true);
        return scroll;
    }

    private VBox buildCharts() {
        LocalDate today = data.today();
        trendXAxis = Charts.dateAxis(today.minusDays(UiConstants.DEFAULT_TREND_DAYS - 1L), today, TREND_TICK_DAYS);
        trendChart = new LineChart<>(trendXAxis, Charts.litresAxis());
        trendChart.setLegendVisible(false);
        trendChart.setAnimated(false);
        trendChart.setCreateSymbols(false);
        trendChart.setMinHeight(300);
        trendSubtitle = Components.secondaryText("");
        VBox trendCard = Components.card(cardHeader("Daily campus consumption", trendSubtitle), trendChart);
        VBox.setVgrow(trendChart, Priority.ALWAYS);

        CategoryAxis nameAxis = new CategoryAxis();
        buildingChart = new BarChart<>(Charts.litresAxis(), nameAxis);
        buildingChart.setLegendVisible(false);
        buildingChart.setAnimated(false);
        buildingChart.setBarGap(2);
        buildingChart.setCategoryGap(6);
        buildingChart.setMinHeight(300);
        buildingSubtitle = Components.secondaryText("");
        VBox buildingCard = Components.card(cardHeader("Usage by building", buildingSubtitle), buildingChart);
        VBox.setVgrow(buildingChart, Priority.ALWAYS);

        HBox.setHgrow(trendCard, Priority.ALWAYS);
        HBox.setHgrow(buildingCard, Priority.ALWAYS);
        trendCard.setPrefWidth(560);
        buildingCard.setPrefWidth(420);
        trendCard.setMinWidth(0);
        buildingCard.setMinWidth(0);

        HBox row = new HBox(UiConstants.SPACE_M, trendCard, buildingCard);
        VBox.setVgrow(row, Priority.ALWAYS);
        VBox wrapper = new VBox(row);
        VBox.setVgrow(wrapper, Priority.ALWAYS);
        return wrapper;
    }

    private VBox cardHeader(String title, Label subtitle) {
        Label t = new Label(title);
        t.getStyleClass().add("card-title");
        return new VBox(2, t, subtitle);
    }

    @Override
    public void refresh() {
        runInBackground(this::loadSnapshot, this::show);
    }

    private Snapshot loadSnapshot() {
        LocalDate today = data.today();
        LocalDate from = today.minusDays(UiConstants.DEFAULT_TREND_DAYS - 1L);
        List<TrendPoint> trend = data.getDailyTrend(from, today);
        double yesterday = trend.size() >= 2 ? trend.get(trend.size() - 2).getLitres() : 0;
        return new Snapshot(today,
                data.getTodayTotal(),
                yesterday,
                data.getMonthToDateTotal(),
                data.getAlerts(today.minusDays(ALERT_WINDOW_DAYS - 1L), today),
                trend,
                data.compareBuildings(from, today));
    }

    private void show(Snapshot s) {
        boolean hasData = s.buildings().stream().anyMatch(b -> b.totalLitres() > 0);
        if (!hasData) {
            showEmpty();
            return;
        }
        chartsArea.getChildren().setAll(chartsRow);

        String todayCaption = s.yesterdayTotal() > 0
                ? UiFormat.percent((s.todayTotal() - s.yesterdayTotal()) * 100.0 / s.yesterdayTotal(), true)
                        + " vs yesterday"
                : UiFormat.date(s.today());
        Optional<BuildingUsage> top = s.buildings().stream().findFirst();
        int alertCount = s.recentAlerts().size();
        String alertCaption = alertCount == 0
                ? "None in the last " + ALERT_WINDOW_DAYS + " days"
                : "In the last " + ALERT_WINDOW_DAYS + " days · threshold " + UiFormat.percent(data.getThresholdPercent());

        VBox alertsCard = Components.statCard("Possible anomalies", String.valueOf(alertCount), alertCaption);
        if (alertCount > 0) {
            alertsCard.getChildren().get(1).getStyleClass().add("status-anomaly");
        }
        statsRow.getChildren().setAll(
                Components.statCard("Today's consumption", UiFormat.litres(s.todayTotal()), todayCaption),
                Components.statCard("Month to date", UiFormat.litres(s.monthToDate()),
                        s.today().getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
                                + " " + s.today().getYear()),
                alertsCard,
                Components.statCard("Top-consuming building",
                        top.map(BuildingUsage::buildingName).orElse("–"),
                        top.map(b -> UiFormat.litres(b.totalLitres()) + " · "
                                + UiFormat.percent(b.sharePercent()) + " of campus, last 30 days").orElse("")));
        statsRow.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        showTrend(s);
        showBuildings(s);
    }

    private void showTrend(Snapshot s) {
        LocalDate from = s.trend().isEmpty() ? s.today() : s.trend().get(0).getDate();
        Charts.setDateRange(trendXAxis, from, s.today(), TREND_TICK_DAYS);
        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        double total = 0;
        for (TrendPoint p : s.trend()) {
            series.getData().add(new XYChart.Data<>(p.getDate().toEpochDay(), p.getLitres()));
            total += p.getLitres();
        }
        trendChart.getData().setAll(List.of(series));
        double avg = s.trend().isEmpty() ? 0 : total / s.trend().size();
        trendSubtitle.setText("Last " + s.trend().size() + " days · average " + UiFormat.litres(avg) + " per day");
    }

    private void showBuildings(Snapshot s) {
        // horizontal bars draw bottom-up, so add the smallest first to put the largest on top
        List<BuildingUsage> ordered = new ArrayList<>(s.buildings());
        java.util.Collections.reverse(ordered);
        XYChart.Series<Number, String> series = new XYChart.Series<>();
        for (BuildingUsage b : ordered) {
            series.getData().add(new XYChart.Data<>(b.totalLitres(), b.buildingName()));
        }
        buildingChart.getData().setAll(List.of(series));
        for (int i = 0; i < series.getData().size(); i++) {
            XYChart.Data<Number, String> d = series.getData().get(i);
            BuildingUsage b = ordered.get(i);
            if (d.getNode() != null) {
                Tooltip.install(d.getNode(), new Tooltip(b.buildingName() + "\n"
                        + UiFormat.litres(b.totalLitres(), false) + " (" + UiFormat.percent(b.sharePercent()) + ")"));
            }
        }
        buildingSubtitle.setText("Last 30 days, " + s.buildings().size() + " buildings");
    }

    private void showEmpty() {
        statsRow.getChildren().setAll(
                Components.statCard("Today's consumption", "–"),
                Components.statCard("Month to date", "–"),
                Components.statCard("Possible anomalies", "–"),
                Components.statCard("Top-consuming building", "–"));
        statsRow.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));
        Button settings = Components.secondaryButton("Go to Settings");
        settings.setOnAction(e -> settings.getScene().getAccelerators().entrySet().stream()
                .filter(en -> en.getKey().getName().endsWith("8"))
                .findFirst()
                .ifPresent(en -> en.getValue().run()));
        VBox empty = Components.card(Components.emptyState("No readings yet",
                "Add readings on the Readings screen, or load demo data from Settings.", settings));
        empty.setAlignment(Pos.CENTER);
        chartsArea.getChildren().setAll(empty);
    }
}
