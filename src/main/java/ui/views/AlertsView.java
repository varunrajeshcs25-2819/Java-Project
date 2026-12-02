package ui.views;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import model.Alert;
import model.AreaType;
import model.Building;
import model.Meter;
import service.Recommendation;
import service.RecommendationService;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Components;
import ui.components.Fields;
import ui.data.UiDataSource;

/**
 * Alerts: days where a meter used noticeably more than its recent average,
 * with a plain explanation for each.
 */
public class AlertsView extends BaseView {

    /** Table row: an alert plus the names, area type, and explanation shown for it. */
    public record AlertRow(Alert alert, String buildingName, AreaType areaType, String meterCode, String explanation) {
    }

    private final RecommendationService recommendationService = new RecommendationService();
    private final ObservableList<AlertRow> rows = FXCollections.observableArrayList();
    private final FilteredList<AlertRow> filteredRows = new FilteredList<>(rows, r -> true);
    private final ObservableList<Building> buildingOptions = FXCollections.observableArrayList();

    private DatePicker fromPicker;
    private DatePicker toPicker;
    private ComboBox<Building> buildingFilter;
    private TableView<AlertRow> table;
    private Label summary;
    private Label tablePlaceholder;
    private Label detailTitle;
    private Label detailText;
    private Label detailNumbers;
    private Label detailSuggestions;

    public AlertsView(UiDataSource data) {
        super(Page.ALERTS, data);
    }

    @Override
    protected Parent build() {
        LocalDate today = data.today();
        fromPicker = Fields.datePicker(today.minusDays(UiConstants.DEFAULT_TREND_DAYS - 1L));
        toPicker = Fields.datePicker(today);
        fromPicker.setPrefWidth(150);
        toPicker.setPrefWidth(150);
        fromPicker.valueProperty().addListener((o, a, b) -> refresh());
        toPicker.valueProperty().addListener((o, a, b) -> refresh());

        buildingFilter = new ComboBox<>(buildingOptions);
        buildingFilter.setPrefWidth(200);
        buildingFilter.setPromptText("All buildings");
        buildingFilter.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Building b) {
                return b == null ? "All buildings" : b.getName();
            }

            @Override
            public Building fromString(String s) {
                return null;
            }
        });
        buildingFilter.valueProperty().addListener((o, a, b) -> applyFilter());

        Button reset = Components.secondaryButton("Reset");
        reset.setMinWidth(Region.USE_PREF_SIZE);
        reset.setOnAction(e -> {
            buildingFilter.setValue(null);
            toPicker.setValue(data.today());
            fromPicker.setValue(data.today().minusDays(UiConstants.DEFAULT_TREND_DAYS - 1L));
        });

        summary = Components.secondaryText("");
        HBox filters = new HBox(UiConstants.SPACE_S,
                Fields.field("From", fromPicker),
                Fields.field("To", toPicker),
                Fields.field("Building", buildingFilter),
                reset);
        filters.setAlignment(Pos.BOTTOM_LEFT);

        table = buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        VBox listCard = Components.card(filters, table, summary);
        VBox.setVgrow(listCard, Priority.ALWAYS);

        VBox page = new VBox(UiConstants.SPACE_M, listCard, buildDetailCard());
        page.getStyleClass().add("page-content");
        return page;
    }

    private TableView<AlertRow> buildTable() {
        TableView<AlertRow> t = new TableView<>();
        SortedList<AlertRow> sorted = new SortedList<>(filteredRows);
        sorted.comparatorProperty().bind(t.comparatorProperty());
        t.setItems(sorted);

        TableColumn<AlertRow, LocalDate> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().alert().getDate()));
        dateCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                setText(empty || d == null ? null : UiFormat.date(d));
            }
        });
        dateCol.setPrefWidth(110);

        TableColumn<AlertRow, String> buildingCol = new TableColumn<>("Building");
        buildingCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().buildingName()));
        buildingCol.setPrefWidth(170);

        TableColumn<AlertRow, String> meterCol = new TableColumn<>("Meter");
        meterCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().meterCode()));
        meterCol.setPrefWidth(90);

        TableColumn<AlertRow, Double> actualCol = numberColumn("Used", a -> a.getActualUse(), false);
        TableColumn<AlertRow, Double> baselineCol = numberColumn("Recent avg", a -> a.getBaselineUse(), false);
        TableColumn<AlertRow, Double> increaseCol = numberColumn("Increase", a -> a.getPercentIncrease(), true);

        TableColumn<AlertRow, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new ReadOnlyStringWrapper("Possible anomaly"));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty ? null : s);
                getStyleClass().remove("status-anomaly");
                if (!empty) {
                    getStyleClass().add("status-anomaly");
                }
            }
        });
        statusCol.setPrefWidth(130);

        t.getColumns().add(dateCol);
        t.getColumns().add(buildingCol);
        t.getColumns().add(meterCol);
        t.getColumns().add(actualCol);
        t.getColumns().add(baselineCol);
        t.getColumns().add(increaseCol);
        t.getColumns().add(statusCol);
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        t.getSortOrder().add(dateCol);
        dateCol.setSortType(TableColumn.SortType.DESCENDING);

        tablePlaceholder = Components.secondaryText("");
        t.setPlaceholder(tablePlaceholder);
        t.getSelectionModel().selectedItemProperty().addListener((o, a, row) -> showDetail(row));
        return t;
    }

    private TableColumn<AlertRow, Double> numberColumn(String title, java.util.function.ToDoubleFunction<Alert> value,
                                                       boolean isPercent) {
        TableColumn<AlertRow, Double> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(value.applyAsDouble(c.getValue().alert())));
        col.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Double v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty || v == null ? null
                        : isPercent ? UiFormat.percent(v, true) : UiFormat.litres(v, false));
            }
        });
        col.getStyleClass().add("numeric");
        col.setPrefWidth(110);
        return col;
    }

    // ------------------------------------------------------------------ detail

    private VBox buildDetailCard() {
        detailTitle = new Label("Select an alert to see the details");
        detailTitle.getStyleClass().add("card-title");
        detailText = new Label();
        detailText.setWrapText(true);
        detailNumbers = Components.secondaryText("");
        detailSuggestions = Components.secondaryText("");
        detailSuggestions.managedProperty().bind(detailSuggestions.textProperty().isNotEmpty());
        Label note = Components.secondaryText(
                "This flags unusual usage compared with the meter's own recent days. "
                        + "Check the meter and the readings around this date before acting on it.");
        VBox card = Components.card(detailTitle, detailText, detailNumbers, detailSuggestions, note);
        card.setSpacing(UiConstants.SPACE_S);
        return card;
    }

    private void showDetail(AlertRow row) {
        if (row == null) {
            detailTitle.setText("Select an alert to see the details");
            detailText.setText("");
            detailNumbers.setText("");
            detailSuggestions.setText("");
            return;
        }
        Alert a = row.alert();
        detailTitle.setText(row.buildingName() + " · " + row.meterCode() + " · " + UiFormat.date(a.getDate()));
        detailText.setText(row.explanation());
        double extra = a.getActualUse() - a.getBaselineUse();
        detailNumbers.setText("About " + UiFormat.litres(extra, false) + " more than a typical day for this meter.");

        List<Recommendation> tips = recommendationService.getRecommendations(row.areaType());
        if (tips.isEmpty()) {
            detailSuggestions.setText("");
        } else {
            StringBuilder sb = new StringBuilder("Suggested checks: ");
            for (int i = 0; i < Math.min(2, tips.size()); i++) {
                if (i > 0) {
                    sb.append(" · ");
                }
                sb.append(tips.get(i).getTitle());
            }
            detailSuggestions.setText(sb.toString());
        }
    }

    // ----------------------------------------------------------------- loading

    private void applyFilter() {
        Building b = buildingFilter.getValue();
        filteredRows.setPredicate(row -> b == null || row.alert().getBuildingId() == b.getId());
        int n = filteredRows.size();
        summary.setText((n == 1 ? "1 possible anomaly" : n + " possible anomalies")
                + " · threshold " + UiFormat.percent(data.getThresholdPercent())
                + " above the " + data.getBaselineDays() + "-day average");
    }

    private record LoadResult(List<Building> buildings, List<AlertRow> rows) {
    }

    @Override
    public void refresh() {
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        if (from == null || to == null || from.isAfter(to)) {
            rows.clear();
            tablePlaceholder.setText("Choose a valid date range.");
            applyFilter();
            return;
        }
        runInBackground(() -> load(from, to), this::show);
    }

    private LoadResult load(LocalDate from, LocalDate to) {
        List<Building> buildings = data.getBuildings();
        Map<Integer, Building> bById = new HashMap<>();
        buildings.forEach(b -> bById.put(b.getId(), b));
        Map<Integer, Meter> mById = new HashMap<>();
        data.getMeters().forEach(m -> mById.put(m.getId(), m));

        List<AlertRow> result = data.getAlerts(from, to).stream().map(a -> {
            Building b = bById.get(a.getBuildingId());
            Meter m = mById.get(a.getMeterId());
            return new AlertRow(a,
                    b == null ? "Unknown" : b.getName(),
                    b == null ? null : b.getAreaType(),
                    m == null ? "#" + a.getMeterId() : m.getMeterCode(),
                    data.explainAlert(a));
        }).toList();
        return new LoadResult(buildings, result);
    }

    private void show(LoadResult result) {
        Building selected = buildingFilter.getValue();
        buildingOptions.setAll(result.buildings());
        if (selected != null) {
            result.buildings().stream().filter(b -> b.getId() == selected.getId())
                    .findFirst().ifPresent(buildingFilter::setValue);
        }
        rows.setAll(result.rows());
        tablePlaceholder.setText(result.buildings().isEmpty()
                ? "No readings yet. Add readings or load demo data in Settings."
                : "No unusual usage in this date range.");
        applyFilter();
        if (!table.getItems().isEmpty()) {
            table.getSelectionModel().selectFirst();
        } else {
            showDetail(null);
        }
    }
}
