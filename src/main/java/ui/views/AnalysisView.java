package ui.views;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import service.TrendPoint;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Charts;
import ui.components.Components;
import ui.data.BuildingUsage;
import ui.data.UiDataSource;

/**
 * Analysis: campus usage over time (daily, weekly or monthly) and a
 * building-by-building comparison of the current period with the one before.
 */
public class AnalysisView extends BaseView {

    /** The three ways of grouping usage. */
    public enum Period {
        DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly");

        private final String label;

        Period(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private static final int DAILY_DAYS = 30;
    private static final int WEEKS = 8;
    private static final int MONTHS = 3;

    /** One bar or point on the trend chart. */
    private record Bucket(String label, LocalDate from, LocalDate to, double litres) {
    }

    private record Result(Period period, List<Bucket> buckets, List<TrendPoint> daily,
                          String currentLabel, String previousLabel,
                          List<BuildingUsage> current, List<BuildingUsage> previous) {
    }

    private final ToggleGroup periodGroup = new ToggleGroup();
    private final HBox statsRow = new HBox(UiConstants.SPACE_M);
    private final StackPane trendArea = new StackPane();
    private final StackPane body = new StackPane();
    private VBox content;
    private LineChart<Number, Number> dailyChart;
    private NumberAxis dailyAxis;
    private BarChart<String, Number> bucketChart;
    private BarChart<Number, String> compareChart;
    private Label trendTitle;
    private Label trendSubtitle;
    private Label compareTitle;
    private Label compareSubtitle;

    public AnalysisView(UiDataSource data) {
        super(Page.ANALYSIS, data);
    }

    @Override
    protected Parent build() {
        HBox toggles = new HBox(0);
        toggles.getStyleClass().add("segmented");
        for (Period p : Period.values()) {
            ToggleButton b = new ToggleButton(p.getLabel());
            b.setUserData(p);
            b.setToggleGroup(periodGroup);
            b.getStyleClass().add("segment");
            if (p == Period.values()[0]) {
                b.getStyleClass().add("first");
            } else if (p == Period.values()[Period.values().length - 1]) {
                b.getStyleClass().add("last");
            }
            toggles.getChildren().add(b);
        }
        periodGroup.selectedToggleProperty().addListener((o, oldT, newT) -> {
            if (newT == null) {
                oldT.setSelected(true);
            } else {
                refresh();
            }
        });
        Label hint = Components.secondaryText("Group campus usage by day, week or month.");
        HBox controls = new HBox(UiConstants.SPACE_M, toggles, hint);
        controls.setAlignment(Pos.CENTER_LEFT);

        dailyAxis = Charts.dateAxis(data.today().minusDays(DAILY_DAYS - 1L), data.today(), 5);
        dailyChart = new LineChart<>(dailyAxis, Charts.litresAxis());
        dailyChart.setLegendVisible(false);
        dailyChart.setAnimated(false);
        dailyChart.setCreateSymbols(false);

        bucketChart = new BarChart<>(new CategoryAxis(), Charts.litresAxis());
        bucketChart.setLegendVisible(false);
        bucketChart.setAnimated(false);
        bucketChart.setCategoryGap(18);

        trendTitle = cardTitle("");
        trendSubtitle = Components.secondaryText("");
        trendArea.setMinHeight(280);
        trendArea.setPrefHeight(300);
        VBox trendCard = Components.card(new VBox(2, trendTitle, trendSubtitle), trendArea);

        compareChart = new BarChart<>(Charts.litresAxis(), new CategoryAxis());
        compareChart.setAnimated(false);
        compareChart.setBarGap(1);
        compareChart.setCategoryGap(8);
        compareChart.setMinHeight(360);
        compareTitle = cardTitle("");
        compareSubtitle = Components.secondaryText("");
        VBox compareCard = Components.card(new VBox(2, compareTitle, compareSubtitle), compareChart);

        content = new VBox(UiConstants.SPACE_M, statsRow, trendCard, compareCard);
        body.getChildren().setAll(content);

        VBox page = new VBox(UiConstants.SPACE_M, Components.card(controls), body);
        periodGroup.selectToggle(periodGroup.getToggles().get(0));
        return scrollPage(page);
    }

    private Label cardTitle(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("card-title");
        return l;
    }

    private Period selectedPeriod() {
        return periodGroup.getSelectedToggle() == null
                ? Period.DAILY : (Period) periodGroup.getSelectedToggle().getUserData();
    }

    @Override
    public void refresh() {
        Period period = selectedPeriod();
        runInBackground(() -> load(period), this::show);
    }

    // ----------------------------------------------------------------- loading

    private Result load(Period period) {
        LocalDate today = data.today();
        return switch (period) {
            case DAILY -> loadDaily(today);
            case WEEKLY -> loadWeekly(today);
            case MONTHLY -> loadMonthly(today);
        };
    }

    private Result loadDaily(LocalDate today) {
        List<TrendPoint> daily = data.getDailyTrend(today.minusDays(DAILY_DAYS - 1L), today);
        LocalDate curFrom = today.minusDays(6);
        LocalDate prevTo = curFrom.minusDays(1);
        LocalDate prevFrom = prevTo.minusDays(6);
        return new Result(Period.DAILY, List.of(), daily,
                "Last 7 days", "Previous 7 days",
                data.compareBuildings(curFrom, today), data.compareBuildings(prevFrom, prevTo));
    }

    private Result loadWeekly(LocalDate today) {
        LocalDate firstDay = today.minusDays(WEEKS * 7L - 1);
        Map<LocalDate, Double> byDay = toMap(data.getDailyTrend(firstDay, today));
        List<Bucket> buckets = new ArrayList<>();
        for (int i = WEEKS - 1; i >= 0; i--) {
            LocalDate to = today.minusDays(i * 7L);
            LocalDate from = to.minusDays(6);
            buckets.add(new Bucket("w/e " + UiFormat.shortDate(to), from, to, sum(byDay, from, to)));
        }
        LocalDate curFrom = today.minusDays(27);
        LocalDate prevTo = curFrom.minusDays(1);
        return new Result(Period.WEEKLY, buckets, List.of(),
                "Last 4 weeks", "Previous 4 weeks",
                data.compareBuildings(curFrom, today), data.compareBuildings(prevTo.minusDays(27), prevTo));
    }

    private Result loadMonthly(LocalDate today) {
        YearMonth current = YearMonth.from(today);
        LocalDate firstDay = current.minusMonths(MONTHS - 1L).atDay(1);
        Map<LocalDate, Double> byDay = toMap(data.getDailyTrend(firstDay, today));
        List<Bucket> buckets = new ArrayList<>();
        for (int i = MONTHS - 1; i >= 0; i--) {
            YearMonth ym = current.minusMonths(i);
            LocalDate from = ym.atDay(1);
            LocalDate to = i == 0 ? today : ym.atEndOfMonth();
            String label = ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + ym.getYear()
                    + (i == 0 ? " (to date)" : "");
            buckets.add(new Bucket(label, from, to, sum(byDay, from, to)));
        }
        // compare month-to-date with the same days of last month
        YearMonth previous = current.minusMonths(1);
        int day = Math.min(today.getDayOfMonth(), previous.lengthOfMonth());
        String curName = current.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        String prevName = previous.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        return new Result(Period.MONTHLY, buckets, List.of(),
                curName + " 1–" + today.getDayOfMonth(), prevName + " 1–" + day,
                data.compareBuildings(current.atDay(1), today),
                data.compareBuildings(previous.atDay(1), previous.atDay(day)));
    }

    /** "Previous 7 days" -> "previous 7 days"; month names keep their capital. */
    private static String inSentence(String label) {
        if (label.startsWith("Previous ") || label.startsWith("Last ")) {
            return Character.toLowerCase(label.charAt(0)) + label.substring(1);
        }
        return label;
    }

    private static Map<LocalDate, Double> toMap(List<TrendPoint> points) {
        Map<LocalDate, Double> map = new HashMap<>();
        points.forEach(p -> map.put(p.getDate(), p.getLitres()));
        return map;
    }

    private static double sum(Map<LocalDate, Double> byDay, LocalDate from, LocalDate to) {
        double total = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            total += byDay.getOrDefault(d, 0.0);
        }
        return total;
    }

    // ----------------------------------------------------------------- display

    private void show(Result r) {
        double curTotal = r.current().stream().mapToDouble(BuildingUsage::totalLitres).sum();
        double prevTotal = r.previous().stream().mapToDouble(BuildingUsage::totalLitres).sum();
        if (curTotal <= 0 && prevTotal <= 0) {
            body.getChildren().setAll(Components.card(Components.emptyState("Nothing to analyse yet",
                    "Add readings on the Readings screen, or load demo data from Settings.")));
            return;
        }
        body.getChildren().setAll(content);
        showStats(r, curTotal, prevTotal);
        showTrend(r);
        showComparison(r);
    }

    private void showStats(Result r, double curTotal, double prevTotal) {
        String change = prevTotal > 0
                ? UiFormat.percent((curTotal - prevTotal) * 100.0 / prevTotal, true)
                : "–";
        String changeCaption = prevTotal > 0
                ? (curTotal >= prevTotal ? "More than " : "Less than ") + inSentence(r.previousLabel())
                : "No earlier data to compare";
        BuildingUsage biggestRise = null;
        double rise = 0;
        for (BuildingUsage cur : r.current()) {
            double before = r.previous().stream().filter(p -> p.buildingId() == cur.buildingId())
                    .mapToDouble(BuildingUsage::totalLitres).findFirst().orElse(0);
            if (cur.totalLitres() - before > rise) {
                rise = cur.totalLitres() - before;
                biggestRise = cur;
            }
        }
        statsRow.getChildren().setAll(
                Components.statCard(r.currentLabel(), UiFormat.litres(curTotal), "Campus total"),
                Components.statCard(r.previousLabel(), UiFormat.litres(prevTotal), "Campus total"),
                Components.statCard("Change", change, changeCaption),
                Components.statCard("Largest increase",
                        biggestRise == null ? "None" : biggestRise.buildingName(),
                        biggestRise == null ? "No building used more" : "+" + UiFormat.litres(rise)));
        statsRow.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));
    }

    private void showTrend(Result r) {
        if (r.period() == Period.DAILY) {
            LocalDate today = data.today();
            Charts.setDateRange(dailyAxis, today.minusDays(DAILY_DAYS - 1L), today, 5);
            XYChart.Series<Number, Number> s = new XYChart.Series<>();
            r.daily().forEach(p -> s.getData().add(new XYChart.Data<>(p.getDate().toEpochDay(), p.getLitres())));
            dailyChart.getData().setAll(List.of(s));
            trendArea.getChildren().setAll(dailyChart);
            trendTitle.setText("Daily campus usage");
            trendSubtitle.setText("Last " + DAILY_DAYS + " days");
            return;
        }
        XYChart.Series<String, Number> s = new XYChart.Series<>();
        for (Bucket b : r.buckets()) {
            s.getData().add(new XYChart.Data<>(b.label(), b.litres()));
        }
        bucketChart.getData().setAll(List.of(s));
        for (int i = 0; i < r.buckets().size(); i++) {
            Bucket b = r.buckets().get(i);
            XYChart.Data<String, Number> d = s.getData().get(i);
            if (d.getNode() != null) {
                Tooltip.install(d.getNode(), new Tooltip(UiFormat.date(b.from()) + " – " + UiFormat.date(b.to())
                        + "\n" + UiFormat.litres(b.litres(), false)));
            }
        }
        trendArea.getChildren().setAll(bucketChart);
        boolean weekly = r.period() == Period.WEEKLY;
        trendTitle.setText(weekly ? "Weekly campus usage" : "Monthly campus usage");
        trendSubtitle.setText(weekly ? "Last " + WEEKS + " weeks, each ending on the date shown"
                : "Last " + MONTHS + " months; the current month is only up to today");
    }

    private void showComparison(Result r) {
        // horizontal bars draw bottom-up, so the largest current building goes last
        List<BuildingUsage> order = new ArrayList<>(r.current());
        java.util.Collections.reverse(order);
        Map<Integer, Double> before = new HashMap<>();
        r.previous().forEach(p -> before.put(p.buildingId(), p.totalLitres()));

        XYChart.Series<Number, String> cur = new XYChart.Series<>();
        cur.setName(r.currentLabel());
        XYChart.Series<Number, String> prev = new XYChart.Series<>();
        prev.setName(r.previousLabel());
        for (BuildingUsage b : order) {
            cur.getData().add(new XYChart.Data<>(b.totalLitres(), b.buildingName()));
            prev.getData().add(new XYChart.Data<>(before.getOrDefault(b.buildingId(), 0.0), b.buildingName()));
        }
        double max = 0;
        for (BuildingUsage b : r.current()) {
            max = Math.max(max, Math.max(b.totalLitres(), before.getOrDefault(b.buildingId(), 0.0)));
        }
        Charts.fitAxis((NumberAxis) compareChart.getXAxis(), max, 5);
        compareChart.getData().setAll(List.of(cur, prev));
        compareTitle.setText("Building comparison");
        compareSubtitle.setText(r.currentLabel() + " (blue) vs " + inSentence(r.previousLabel()) + " (grey)");
    }
}
