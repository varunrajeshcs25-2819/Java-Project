package ui.views;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import model.AuditEntry;
import model.Meter;
import model.Reading;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Components;
import ui.components.Fields;
import ui.data.UiDataSource;

/**
 * History: every reading that was added, edited or deleted, newest first.
 */
public class HistoryView extends BaseView {

    /** Table row: an audit entry plus what it refers to, if that reading still exists. */
    public record HistoryRow(AuditEntry entry, String readingLabel) {
    }

    private static final String ALL = "All changes";

    private final ObservableList<HistoryRow> rows = FXCollections.observableArrayList();
    private final FilteredList<HistoryRow> filteredRows = new FilteredList<>(rows, r -> true);
    private ComboBox<String> actionFilter;
    private TextField searchField;
    private Label countLabel;
    private Label placeholder;

    public HistoryView(UiDataSource data) {
        super(Page.HISTORY, data);
    }

    @Override
    protected Parent build() {
        actionFilter = new ComboBox<>(FXCollections.observableArrayList(ALL, "Added", "Edited", "Deleted"));
        actionFilter.setValue(ALL);
        actionFilter.setPrefWidth(160);
        actionFilter.valueProperty().addListener((o, a, b) -> applyFilter());

        searchField = new TextField();
        searchField.setPromptText("Meter code or date");
        searchField.setPrefWidth(220);
        searchField.textProperty().addListener((o, a, b) -> applyFilter());

        Label note = Components.secondaryText("Changes to readings are logged automatically.");
        HBox filters = new HBox(UiConstants.SPACE_S,
                Fields.field("Show", actionFilter),
                Fields.field("Search", searchField),
                Components.hSpacer(), note);
        filters.setAlignment(Pos.BOTTOM_LEFT);

        TableView<HistoryRow> table = buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        countLabel = Components.secondaryText("");

        VBox card = Components.card(filters, table, countLabel);
        VBox.setVgrow(card, Priority.ALWAYS);
        VBox page = new VBox(card);
        page.getStyleClass().add("page-content");
        return page;
    }

    private TableView<HistoryRow> buildTable() {
        TableView<HistoryRow> t = new TableView<>();
        SortedList<HistoryRow> sorted = new SortedList<>(filteredRows);
        sorted.comparatorProperty().bind(t.comparatorProperty());
        t.setItems(sorted);

        TableColumn<HistoryRow, LocalDateTime> when = new TableColumn<>("When");
        when.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().entry().getTimestamp()));
        when.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDateTime v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty || v == null ? null : UiFormat.date(v));
            }
        });
        when.setPrefWidth(160);

        TableColumn<HistoryRow, String> action = new TableColumn<>("Action");
        action.setCellValueFactory(c -> new ReadOnlyStringWrapper(UiFormat.titleCase(c.getValue().entry().getAction())));
        action.setPrefWidth(90);

        TableColumn<HistoryRow, String> reading = new TableColumn<>("Reading");
        reading.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().readingLabel()));
        reading.setPrefWidth(230);

        TableColumn<HistoryRow, String> oldValue = valueColumn("Old value", e -> e.getOldValue());
        TableColumn<HistoryRow, String> newValue = valueColumn("New value", e -> e.getNewValue());
        TableColumn<HistoryRow, String> change = new TableColumn<>("Change");
        change.setCellValueFactory(c -> {
            AuditEntry e = c.getValue().entry();
            if (e.getOldValue() == null || e.getNewValue() == null) {
                return new ReadOnlyStringWrapper("");
            }
            double diff = e.getNewValue() - e.getOldValue();
            return new ReadOnlyStringWrapper((diff >= 0 ? "+" : "-") + UiFormat.litres(Math.abs(diff), false));
        });
        change.getStyleClass().add("numeric");
        change.setPrefWidth(100);

        t.getColumns().add(when);
        t.getColumns().add(action);
        t.getColumns().add(reading);
        t.getColumns().add(oldValue);
        t.getColumns().add(newValue);
        t.getColumns().add(change);
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        t.getSortOrder().add(when);
        when.setSortType(TableColumn.SortType.DESCENDING);

        placeholder = Components.secondaryText("");
        t.setPlaceholder(placeholder);
        return t;
    }

    private TableColumn<HistoryRow, String> valueColumn(String title,
                                                       java.util.function.Function<AuditEntry, Double> value) {
        TableColumn<HistoryRow, String> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> {
            Double v = value.apply(c.getValue().entry());
            return new ReadOnlyStringWrapper(v == null ? "–" : UiFormat.litres(v, false));
        });
        col.getStyleClass().add("numeric");
        col.setPrefWidth(120);
        return col;
    }

    private void applyFilter() {
        String action = actionFilter.getValue();
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        filteredRows.setPredicate(row -> {
            if (action != null && !ALL.equals(action) && !action.equalsIgnoreCase(row.entry().getAction())) {
                return false;
            }
            return query.isEmpty() || row.readingLabel().toLowerCase(Locale.ROOT).contains(query);
        });
        int n = filteredRows.size();
        countLabel.setText(n == 1 ? "1 change" : UiFormat.number(n) + " changes");
    }

    @Override
    public void refresh() {
        runInBackground(this::load, loaded -> {
            rows.setAll(loaded);
            placeholder.setText("No changes yet. Adding, editing or deleting a reading will show up here.");
            applyFilter();
        });
    }

    private List<HistoryRow> load() {
        Map<Integer, Meter> meters = new HashMap<>();
        data.getMeters().forEach(m -> meters.put(m.getId(), m));
        Map<Integer, Reading> readings = new HashMap<>();
        data.getReadings(null, null).forEach(r -> readings.put(r.getId(), r));
        return data.getAuditLog().stream().map(e -> {
            Reading r = readings.get(e.getReadingId());
            String label;
            if (r == null) {
                label = "Deleted reading";
            } else {
                Meter m = meters.get(r.getMeterId());
                label = (m == null ? "Meter #" + r.getMeterId() : m.getMeterCode())
                        + " · " + UiFormat.date(r.getReadingDate());
            }
            return new HistoryRow(e, label);
        }).toList();
    }
}
