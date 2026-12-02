package ui.views;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Pos;
import javafx.print.PageLayout;
import javafx.print.PrinterJob;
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
import javafx.scene.transform.Scale;
import javafx.stage.FileChooser;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Components;
import ui.components.Fields;
import ui.data.BuildingUsage;
import ui.data.UiDataSource;
import ui.data.mock.UiCsvExport;
import ui.data.mock.UiReport;

/**
 * Reports: pick a date range, generate a consumption summary, then export
 * it as CSV or print it.
 */
public class ReportsView extends BaseView {

    private DatePicker fromPicker;
    private DatePicker toPicker;
    private Label rangeError;
    private Label actionStatus;
    private Button exportButton;
    private Button printButton;
    private final StackPane reportArea = new StackPane();
    private VBox reportCard;
    private UiReport current;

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

        HBox controls = new HBox(UiConstants.SPACE_S,
                Fields.field("From", fromPicker),
                Fields.field("To", toPicker),
                thisMonth, lastMonth, generate,
                Components.hSpacer(),
                exportButton, printButton);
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
        runInBackground(() -> UiReport.generate(data, from, to), this::show);
    }

    private void show(UiReport report) {
        current = report;
        boolean hasData = report.totalLitres() > 0;
        exportButton.setDisable(!hasData);
        printButton.setDisable(!hasData);
        if (!hasData) {
            reportArea.getChildren().setAll(Components.card(Components.emptyState("Nothing to report",
                    "There are no readings between " + UiFormat.date(report.from()) + " and "
                            + UiFormat.date(report.to()) + ".")));
            return;
        }
        reportCard = buildReport(report);
        reportArea.getChildren().setAll(reportCard);
    }

    private VBox buildReport(UiReport r) {
        Label title = new Label("Water consumption report");
        title.getStyleClass().add("card-title");
        Label period = Components.secondaryText(UiFormat.date(r.from()) + " to " + UiFormat.date(r.to())
                + " (" + r.days() + (r.days() == 1 ? " day" : " days") + ") · generated "
                + UiFormat.date(r.generatedAt()));

        HBox stats = new HBox(UiConstants.SPACE_M,
                Components.statCard("Total consumption", UiFormat.litres(r.totalLitres())),
                Components.statCard("Daily average", UiFormat.litres(r.dailyAverage())),
                Components.statCard("Peak day",
                        r.peakDay() == null ? "–" : UiFormat.litres(r.peakDay().getLitres()),
                        r.peakDay() == null ? null : UiFormat.date(r.peakDay().getDate())),
                Components.statCard("Possible anomalies", String.valueOf(r.alerts().size())));
        stats.getChildren().forEach(n -> HBox.setHgrow(n, Priority.ALWAYS));

        Label byBuilding = new Label("By building");
        byBuilding.getStyleClass().add("card-title");
        TableView<BuildingUsage> buildings = buildingTable(r);

        Label anomalies = new Label("Possible anomalies");
        anomalies.getStyleClass().add("card-title");
        Node alertsNode = r.alerts().isEmpty()
                ? Components.secondaryText("No unusual usage in this period.")
                : alertTable(r.alerts());

        VBox card = Components.card(new VBox(2, title, period), stats, byBuilding, buildings, anomalies, alertsNode);
        return card;
    }

    private TableView<BuildingUsage> buildingTable(UiReport r) {
        TableView<BuildingUsage> t = new TableView<>();
        t.getItems().setAll(r.buildings());
        TableColumn<BuildingUsage, String> name = new TableColumn<>("Building");
        name.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().buildingName()));
        TableColumn<BuildingUsage, String> type = new TableColumn<>("Area type");
        type.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().areaType() == null
                ? "" : UiFormat.titleCase(c.getValue().areaType().name())));
        t.getColumns().add(name);
        t.getColumns().add(type);
        t.getColumns().add(numberCol("Total", b -> UiFormat.litres(b.totalLitres())));
        t.getColumns().add(numberCol("Per day", b -> UiFormat.litres(b.totalLitres() / r.days())));
        t.getColumns().add(numberCol("Share", b -> UiFormat.percent(b.sharePercent())));
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        fitHeight(t, r.buildings().size());
        return t;
    }

    private TableView<UiReport.AlertLine> alertTable(List<UiReport.AlertLine> alerts) {
        TableView<UiReport.AlertLine> t = new TableView<>();
        t.getItems().setAll(alerts);
        TableColumn<UiReport.AlertLine, String> date = new TableColumn<>("Date");
        date.setCellValueFactory(c -> new ReadOnlyStringWrapper(UiFormat.date(c.getValue().date())));
        TableColumn<UiReport.AlertLine, String> building = new TableColumn<>("Building");
        building.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().buildingName()));
        TableColumn<UiReport.AlertLine, String> meter = new TableColumn<>("Meter");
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
        chooser.setInitialFileName("water-report-" + current.from() + "-to-" + current.to() + ".csv");
        File file = chooser.showSaveDialog(reportArea.getScene().getWindow());
        if (file == null) {
            return;
        }
        UiReport report = current;
        runInBackground(() -> {
            UiCsvExport.write(report, file.toPath());
            return file;
        }, saved -> actionStatus.setText("Saved " + saved.getName()), error -> {
            String message = error instanceof IOException ? error.getMessage() : String.valueOf(error);
            Dialogs.error("Couldn't save the CSV file", message);
        });
    }

    private void print() {
        if (reportCard == null) {
            return;
        }
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            Dialogs.error("No printer found", "Set up a printer (or Save as PDF) and try again.");
            return;
        }
        if (!job.showPrintDialog(reportArea.getScene().getWindow())) {
            return;
        }
        PageLayout layout = job.getJobSettings().getPageLayout();
        double scale = Math.min(1.0, Math.min(
                layout.getPrintableWidth() / reportCard.getBoundsInParent().getWidth(),
                layout.getPrintableHeight() / reportCard.getBoundsInParent().getHeight()));
        Scale transform = new Scale(scale, scale);
        reportCard.getTransforms().add(transform);
        boolean printed = job.printPage(reportCard);
        reportCard.getTransforms().remove(transform);
        if (printed) {
            job.endJob();
            actionStatus.setText("Report sent to the printer.");
        } else {
            Dialogs.error("Printing failed", "The report couldn't be printed.");
        }
    }
}
