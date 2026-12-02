package ui.views;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import report.CsvExporter;
import report.PrintView;
import report.Report;
import service.BuildingConsumption;
import service.Recommendation;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Components;
import ui.components.Fields;
import ui.data.UiDataSource;

/**
 * Reports: pick a date range, generate a consumption summary via
 * {@link report.ReportService}, then export it as CSV or print it.
 */
public class ReportsView extends BaseView {

    private final CsvExporter csvExporter = new CsvExporter();
    private final PrintView printView = new PrintView();

    private DatePicker fromPicker;
    private DatePicker toPicker;
    private Label rangeError;
    private Label actionStatus;
    private Button exportButton;
    private Button printButton;
    private Button printHtmlButton;
    private final StackPane reportArea = new StackPane();
    private VBox reportCard;
    private Report current;

    public ReportsView(UiDataSource data) {
        super(Page.REPORTS, data);
    }

    @Override
    protected Parent build() {
        LocalDate today = data.today();
        fromPicker = Fields.datePicker(today.withDayOfMonth(1));
        toPicker = Fields.datePicker(today);
        fromPicker.setPrefWidth(150);
        toPicker.setPrefWidth(150);
        rangeError = Fields.errorLabel();

        Button generate = Components.primaryButton("Generate report");
        generate.setMinWidth(Region.USE_PREF_SIZE);
        generate.setOnAction(e -> generate());

        Button thisMonth = Components.secondaryButton("This month");
        thisMonth.setMinWidth(Region.USE_PREF_SIZE);
        thisMonth.setOnAction(e -> setRange(data.today().withDayOfMonth(1), data.today()));
        Button lastMonth = Components.secondaryButton("Last month");
        lastMonth.setMinWidth(Region.USE_PREF_SIZE);
        lastMonth.setOnAction(e -> {
            LocalDate first = data.today().withDayOfMonth(1).minusMonths(1);
            setRange(first, first.withDayOfMonth(first.lengthOfMonth()));
        });

        exportButton = Components.secondaryButton("Export CSV");
        exportButton.setMinWidth(Region.USE_PREF_SIZE);
        exportButton.setDisable(true);
        exportButton.setOnAction(e -> exportCsv());

        printButton = Components.secondaryButton("Print");
        printButton.setMinWidth(Region.USE_PREF_SIZE);
        printButton.setDisable(true);
        printButton.setOnAction(e -> print());

        printHtmlButton = Components.secondaryButton("Print view");
        printHtmlButton.setMinWidth(Region.USE_PREF_SIZE);
        printHtmlButton.setDisable(true);
        printHtmlButton.setOnAction(e -> openPrintHtmlView());

        HBox controls = new HBox(UiConstants.SPACE_S,
                Fields.field("From", fromPicker),
                Fields.field("To", toPicker),
                thisMonth, lastMonth, generate,
                Components.hSpacer(),
                exportButton, printHtmlButton, printButton);
        controls.setAlignment(Pos.BOTTOM_LEFT);

        actionStatus = new Label();
        actionStatus.getStyleClass().add("success-text");
        actionStatus.managedProperty().bind(actionStatus.textProperty().isNotEmpty());

        VBox controlsCard = Components.card(controls, rangeError, actionStatus);
        controlsCard.setSpacing(UiConstants.SPACE_S);

        reportArea.getChildren().setAll(Components.card(Components.emptyState("No report yet",
                "Choose a date range and click Generate report.")));
        return scrollPage(new VBox(controlsCard, reportArea));
    }

    private void setRange(LocalDate from, LocalDate to) {
        fromPicker.setValue(from);
        toPicker.setValue(to);
    }

    // --------------------------------------------------------------- generate

    private void generate() {
        Fields.clearError(rangeError, fromPicker);
        actionStatus.setText("");
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        if (from == null || to == null) {
            Fields.showError(rangeError, fromPicker, "Choose both dates.");
            return;
        }
        if (from.isAfter(to)) {
            Fields.showError(rangeError, fromPicker, "The From date must be on or before the To date.");
            return;
        }
        if (to.isAfter(data.today())) {
            Fields.showError(rangeError, fromPicker, "The To date can't be in the future.");
            return;
        }
        runInBackground(() -> data.generateReport(from, to), this::show);
    }

    private void show(Report report) {
        current = report;
        boolean hasData = report.getTotalLitres() > 0;
        exportButton.setDisable(!hasData);
        printButton.setDisable(!hasData);
        printHtmlButton.setDisable(!hasData);
        if (!hasData) {
            reportArea.getChildren().setAll(Components.card(Components.emptyState("Nothing to report",
                    "There are no readings between " + UiFormat.date(report.getFrom()) + " and "
                            + UiFormat.date(report.getTo()) + ".")));
            return;
        }
        reportCard = buildReport(report);
        reportArea.getChildren().setAll(reportCard);
    }

    private VBox buildReport(Report r) {
        Label title = new Label("Water consumption report");
        title.getStyleClass().add("card-title");
        Label period = Components.secondaryText(UiFormat.date(r.getFrom()) + " to " + UiFormat.date(r.getTo())
                + " (" + r.getDays() + (r.getDays() == 1 ? " day" : " days") + ") · generated "
                + UiFormat.date(r.getGeneratedAt()));

        HBox stats = new HBox(UiConstants.SPACE_M,
                Components.statCard("Total consumption", UiFormat.litres(r.getTotalLitres())),
                Components.statCard("Daily average", UiFormat.litres(r.getDailyAverage())),
                Components.statCard("Peak day",
                        r.getPeakDay() == null ? "–" : UiFormat.litres(r.getPeakDay().getLitres()),
                        r.getPeakDay() == null ? null : UiFormat.date(r.getPeakDay().getDate())),
                Components.statCard("Possible anomalies", String.valueOf(r.getAlerts().size())));
        stats.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        Label disclaimer = Components.secondaryText(r.getAnomalyNote());

        Label byBuilding = new Label("By building");
        byBuilding.getStyleClass().add("card-title");
        TableView<BuildingConsumption> buildings = buildingTable(r);

        Label byArea = new Label("Highest-use areas");
        byArea.getStyleClass().add("card-title");
        TableView<Report.AreaSummary> areas = areaTable(r);

        Label anomalies = new Label("Possible anomalies");
        anomalies.getStyleClass().add("card-title");
        Node alertsNode = r.getAlerts().isEmpty()
                ? Components.secondaryText("No unusual usage in this period.")
                : alertTable(r.getAlerts());

        Label suggestionsTitle = new Label("Conservation suggestions");
        suggestionsTitle.getStyleClass().add("card-title");
        VBox suggestionsList = new VBox(6);
        for (Recommendation rec : r.getRecommendations()) {
            String scope = rec.getAreaType() != null ? UiFormat.titleCase(rec.getAreaType().name()) : "Campus";
            Label item = Components.secondaryText("• [" + scope + "] " + rec.getTitle() + " — " + rec.getDescription());
            suggestionsList.getChildren().add(item);
        }

        return Components.card(
                new VBox(2, title, period),
                stats,
                disclaimer,
                byBuilding, buildings,
                byArea, areas,
                anomalies, alertsNode,
                suggestionsTitle, suggestionsList);
    }

    private TableView<BuildingConsumption> buildingTable(Report r) {
        TableView<BuildingConsumption> t = new TableView<>();
        t.getItems().setAll(r.getBuildingTotals());
        TableColumn<BuildingConsumption, String> name = new TableColumn<>("Building");
        name.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getBuildingName()));
        TableColumn<BuildingConsumption, String> type = new TableColumn<>("Area type");
        type.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getAreaType() == null
                ? "" : UiFormat.titleCase(c.getValue().getAreaType().name())));
        t.getColumns().add(name);
        t.getColumns().add(type);
        t.getColumns().add(numberCol("Total", b -> UiFormat.litres(b.getTotalLitres())));
        t.getColumns().add(numberCol("Per day", b -> UiFormat.litres(b.getAverageDailyLitres())));
        t.getColumns().add(numberCol("Share", b -> UiFormat.percent(b.getSharePercent())));
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        fitHeight(t, r.getBuildingTotals().size());
        return t;
    }

    private TableView<Report.AreaSummary> areaTable(Report r) {
        TableView<Report.AreaSummary> t = new TableView<>();
        t.getItems().setAll(r.getHighestUseAreas());
        TableColumn<Report.AreaSummary, String> type = new TableColumn<>("Area type");
        type.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().areaType() == null ? "" : UiFormat.titleCase(c.getValue().areaType().name())));
        t.getColumns().add(type);
        t.getColumns().add(numberCol("Total", a -> UiFormat.litres(a.totalLitres())));
        t.getColumns().add(numberCol("Share", a -> UiFormat.percent(a.sharePercent())));
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        fitHeight(t, r.getHighestUseAreas().size());
        return t;
    }

    private TableView<Report.AlertLine> alertTable(List<Report.AlertLine> alerts) {
        TableView<Report.AlertLine> t = new TableView<>();
        t.getItems().setAll(alerts);
        TableColumn<Report.AlertLine, String> date = new TableColumn<>("Date");
        date.setCellValueFactory(c -> new ReadOnlyStringWrapper(UiFormat.date(c.getValue().date())));
        TableColumn<Report.AlertLine, String> building = new TableColumn<>("Building");
        building.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().buildingName()));
        TableColumn<Report.AlertLine, String> meter = new TableColumn<>("Meter");
        meter.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().meterCode()));
        t.getColumns().add(date);
        t.getColumns().add(building);
        t.getColumns().add(meter);
        t.getColumns().add(numberCol("Used", a -> UiFormat.litres(a.actualUse(), false)));
        t.getColumns().add(numberCol("Recent avg", a -> UiFormat.litres(a.baselineUse(), false)));
        t.getColumns().add(numberCol("Increase", a -> UiFormat.percent(a.percentIncrease(), true)));
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        fitHeight(t, alerts.size());
        return t;
    }

    private static <T> TableColumn<T, T> numberCol(String title, java.util.function.Function<T, String> text) {
        TableColumn<T, T> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        col.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : text.apply(item));
            }
        });
        col.getStyleClass().add("numeric");
        col.setSortable(false);
        return col;
    }

    /** Sizes a table to show every row without its own scrollbar. */
    private static void fitHeight(TableView<?> t, int rows) {
        double height = 36 + Math.max(1, rows) * 34 + 2;
        t.setPrefHeight(height);
        t.setMinHeight(height);
        t.setMaxHeight(height);
    }

    // --------------------------------------------------------- export & print

    private void exportCsv() {
        if (current == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export report as CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        chooser.setInitialFileName("water-report-" + current.getFrom() + "-to-" + current.getTo() + ".csv");
        File file = chooser.showSaveDialog(reportArea.getScene().getWindow());
        if (file == null) {
            return;
        }
        Report report = current;
        runInBackground(() -> {
            csvExporter.export(report, file.toPath());
            return file;
        }, saved -> actionStatus.setText("Saved " + saved.getName()), error -> {
            String message = error instanceof IOException ? error.getMessage() : String.valueOf(error);
            Dialogs.error("Couldn't save the CSV file", message);
        });
    }

    private void openPrintHtmlView() {
        if (current == null) {
            return;
        }
        Report report = current;
        runInBackground(() -> printView.exportTempHtmlAndOpen(report),
                path -> actionStatus.setText("Opened print view: " + path.getFileName()),
                error -> Dialogs.error("Couldn't open print view", String.valueOf(error)));
    }

    private void print() {
        if (reportCard == null) {
            return;
        }
        if (printView.printNode(reportCard, reportArea.getScene().getWindow())) {
            actionStatus.setText("Report sent to the printer.");
        }
    }
}
