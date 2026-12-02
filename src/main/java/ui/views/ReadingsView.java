package ui.views;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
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
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import model.Building;
import model.InvalidReadingException;
import model.Meter;
import model.Reading;
import report.CsvReadingImporter;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Components;
import ui.components.Fields;
import ui.data.UiDataSource;

/**
 * Readings: filterable table of cumulative meter readings, plus a form to
 * add, edit or delete a reading with inline validation.
 */
public class ReadingsView extends BaseView {

    /** One table row: a reading plus the names and daily use worked out for display. */
    public record ReadingRow(Reading reading, String buildingName, int buildingId,
                             String meterCode, Double dailyUse) {
    }

    private static final double FORM_WIDTH = 300;

    private final ObservableList<ReadingRow> rows = FXCollections.observableArrayList();
    private final FilteredList<ReadingRow> filteredRows = new FilteredList<>(rows, r -> true);
    private final ObservableList<Meter> meterOptions = FXCollections.observableArrayList();
    private final ObservableList<Building> buildingOptions = FXCollections.observableArrayList();
    private final Map<Integer, Building> buildingsById = new HashMap<>();
    private final Map<Integer, Meter> metersById = new HashMap<>();

    // filters
    private DatePicker fromPicker;
    private DatePicker toPicker;
    private ComboBox<Building> buildingFilter;
    private TextField searchField;
    private Label countLabel;
    private TableView<ReadingRow> table;
    private Label tablePlaceholder;

    // form
    private Label formTitle;
    private ComboBox<Meter> meterInput;
    private DatePicker dateInput;
    private TextField valueInput;
    private TextField noteInput;
    private Label meterError;
    private Label dateError;
    private Label valueError;
    private Label previousHint;
    private Label formStatus;
    private Button saveButton;
    private Button cancelButton;
    private Button deleteButton;
    private Reading editing;

    public ReadingsView(UiDataSource data) {
        super(Page.READINGS, data);
    }

    @Override
    protected Parent build() {
        VBox tableCard = buildTableCard();
        VBox formCard = buildFormCard();
        HBox.setHgrow(tableCard, Priority.ALWAYS);

        HBox body = new HBox(UiConstants.SPACE_M, tableCard, formCard);
        body.setFillHeight(true);
        VBox.setVgrow(body, Priority.ALWAYS);

        VBox page = new VBox(UiConstants.SPACE_M, body);
        page.getStyleClass().add("page-content");
        return page;
    }

    // ------------------------------------------------------------------- table

    private VBox buildTableCard() {
        LocalDate today = data.today();
        fromPicker = Fields.datePicker(today.minusDays(UiConstants.DEFAULT_TREND_DAYS - 1L));
        toPicker = Fields.datePicker(today);
        fromPicker.setPrefWidth(150);
        toPicker.setPrefWidth(150);
        fromPicker.valueProperty().addListener((o, a, b) -> refresh());
        toPicker.valueProperty().addListener((o, a, b) -> refresh());

        buildingFilter = new ComboBox<>(buildingOptions);
        buildingFilter.setPromptText("All buildings");
        buildingFilter.setConverter(buildingConverter("All buildings"));
        buildingFilter.setPrefWidth(170);
        buildingFilter.valueProperty().addListener((o, a, b) -> applyFilters());

        searchField = new TextField();
        searchField.setPromptText("Meter or note");
        searchField.setPrefWidth(160);
        searchField.textProperty().addListener((o, a, b) -> applyFilters());

        Button reset = Components.secondaryButton("Reset");
        reset.setOnAction(e -> resetFilters());
        reset.setMinWidth(Region.USE_PREF_SIZE);

        HBox filters = new HBox(UiConstants.SPACE_S,
                Fields.field("From", fromPicker),
                Fields.field("To", toPicker),
                Fields.field("Building", buildingFilter),
                Fields.field("Search", searchField),
                reset);
        filters.setAlignment(Pos.BOTTOM_LEFT);

        table = buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        countLabel = Components.secondaryText("");
        Button importCsv = Components.secondaryButton("Import CSV");
        importCsv.setOnAction(e -> importCsv());
        Button edit = Components.secondaryButton("Edit selected");
        edit.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        edit.setOnAction(e -> startEdit(table.getSelectionModel().getSelectedItem()));
        HBox footer = new HBox(UiConstants.SPACE_S, countLabel, Components.hSpacer(), importCsv, edit);
        footer.setAlignment(Pos.CENTER_LEFT);

        VBox card = Components.card(filters, table, footer);
        card.setMinWidth(0);
        return card;
    }

    private TableView<ReadingRow> buildTable() {
        TableView<ReadingRow> t = new TableView<>();
        SortedList<ReadingRow> sorted = new SortedList<>(filteredRows);
        sorted.comparatorProperty().bind(t.comparatorProperty());
        t.setItems(sorted);

        TableColumn<ReadingRow, LocalDate> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().reading().getReadingDate()));
        dateCol.setCellFactory(col -> textCell(UiFormat::date));
        dateCol.setPrefWidth(110);

        TableColumn<ReadingRow, String> buildingCol = new TableColumn<>("Building");
        buildingCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().buildingName()));
        buildingCol.setPrefWidth(170);

        TableColumn<ReadingRow, String> meterCol = new TableColumn<>("Meter");
        meterCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().meterCode()));
        meterCol.setPrefWidth(90);

        TableColumn<ReadingRow, Double> valueCol = new TableColumn<>("Reading");
        valueCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().reading().getValue()));
        valueCol.setCellFactory(col -> textCell(v -> UiFormat.litres(v, false)));
        valueCol.getStyleClass().add("numeric");
        valueCol.setPrefWidth(120);

        TableColumn<ReadingRow, Double> useCol = new TableColumn<>("Daily use");
        useCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().dailyUse()));
        useCol.setCellFactory(col -> textCell(v -> UiFormat.litres(v, false)));
        useCol.getStyleClass().add("numeric");
        useCol.setPrefWidth(100);

        TableColumn<ReadingRow, String> noteCol = new TableColumn<>("Note");
        noteCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().reading().getNote() == null ? "" : c.getValue().reading().getNote()));
        noteCol.setPrefWidth(100);

        t.getColumns().add(dateCol);
        t.getColumns().add(buildingCol);
        t.getColumns().add(meterCol);
        t.getColumns().add(valueCol);
        t.getColumns().add(useCol);
        t.getColumns().add(noteCol);
        t.getSortOrder().add(dateCol);
        dateCol.setSortType(TableColumn.SortType.DESCENDING);
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        tablePlaceholder = Components.secondaryText("");
        t.setPlaceholder(tablePlaceholder);

        t.setRowFactory(tv -> {
            TableRow<ReadingRow> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    startEdit(row.getItem());
                }
            });
            return row;
        });
        return t;
    }

    private static <T> TableCell<ReadingRow, T> textCell(Function<T, String> format) {
        return new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? (empty ? null : "–") : format.apply(item));
            }
        };
    }

    private void resetFilters() {
        LocalDate today = data.today();
        buildingFilter.setValue(null);
        searchField.clear();
        toPicker.setValue(today);
        fromPicker.setValue(today.minusDays(UiConstants.DEFAULT_TREND_DAYS - 1L));
    }

    private void applyFilters() {
        Building building = buildingFilter == null ? null : buildingFilter.getValue();
        String query = searchField == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        filteredRows.setPredicate(row -> {
            if (building != null && row.buildingId() != building.getId()) {
                return false;
            }
            if (query.isEmpty()) {
                return true;
            }
            String note = row.reading().getNote() == null ? "" : row.reading().getNote();
            return row.meterCode().toLowerCase(Locale.ROOT).contains(query)
                    || row.buildingName().toLowerCase(Locale.ROOT).contains(query)
                    || note.toLowerCase(Locale.ROOT).contains(query);
        });
        updateCount();
    }

    private void updateCount() {
        int shown = filteredRows.size();
        countLabel.setText(shown == 1 ? "1 reading" : UiFormat.number(shown) + " readings");
    }

    // -------------------------------------------------------------------- form

    private VBox buildFormCard() {
        formTitle = new Label("Add reading");
        formTitle.getStyleClass().add("card-title");

        meterInput = new ComboBox<>(meterOptions);
        meterInput.setPromptText("Choose a meter");
        meterInput.setConverter(new StringConverter<>() {
            @Override
            public String toString(Meter meter) {
                return meter == null ? "" : meterLabel(meter);
            }

            @Override
            public Meter fromString(String s) {
                return null;
            }
        });
        meterError = Fields.errorLabel();

        dateInput = Fields.datePicker(data.today());
        dateError = Fields.errorLabel();

        valueInput = new TextField();
        valueInput.setPromptText("Cumulative meter value in litres");
        valueError = Fields.errorLabel();

        noteInput = new TextField();
        noteInput.setPromptText("Optional");

        previousHint = Components.secondaryText("");
        previousHint.managedProperty().bind(previousHint.textProperty().isNotEmpty());
        meterInput.valueProperty().addListener((o, a, b) -> {
            Fields.clearError(meterError, meterInput);
            updatePreviousHint();
        });
        dateInput.valueProperty().addListener((o, a, b) -> {
            Fields.clearError(dateError, dateInput);
            updatePreviousHint();
        });
        valueInput.textProperty().addListener((o, a, b) -> Fields.clearError(valueError, valueInput));

        saveButton = Components.primaryButton("Add reading");
        saveButton.setDefaultButton(true);
        saveButton.setOnAction(e -> save());
        cancelButton = Components.secondaryButton("Cancel");
        cancelButton.setOnAction(e -> clearForm());
        cancelButton.setVisible(false);
        cancelButton.managedProperty().bind(cancelButton.visibleProperty());
        HBox actions = new HBox(UiConstants.SPACE_S, saveButton, cancelButton);

        deleteButton = Components.dangerButton("Delete reading");
        deleteButton.setOnAction(e -> deleteEditing());
        deleteButton.setVisible(false);
        deleteButton.managedProperty().bind(deleteButton.visibleProperty());

        formStatus = new Label();
        formStatus.getStyleClass().add("success-text");
        formStatus.setWrapText(true);

        VBox card = Components.card(
                formTitle,
                Fields.field("Meter", meterInput, meterError),
                Fields.field("Reading date", dateInput, dateError),
                Fields.field("Meter reading (L)", valueInput, valueError),
                previousHint,
                Fields.field("Note", noteInput),
                actions,
                formStatus,
                deleteButton);
        card.setPrefWidth(FORM_WIDTH);
        card.setMinWidth(FORM_WIDTH);
        card.setMaxWidth(FORM_WIDTH);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        return card;
    }

    private String meterLabel(Meter meter) {
        Building b = buildingsById.get(meter.getBuildingId());
        return meter.getMeterCode() + " · " + (b == null ? "Unknown building" : b.getName());
    }

    private StringConverter<Building> buildingConverter(String emptyText) {
        return new StringConverter<>() {
            @Override
            public String toString(Building b) {
                return b == null ? emptyText : b.getName();
            }

            @Override
            public Building fromString(String s) {
                return null;
            }
        };
    }

    private void updatePreviousHint() {
        Meter meter = meterInput.getValue();
        LocalDate date = dateInput.getValue();
        if (meter == null || date == null) {
            previousHint.setText("");
            return;
        }
        int meterId = meter.getId();
        runInBackground(() -> data.getPreviousReading(meterId, date), prev -> previousHint.setText(
                prev.map(r -> "Previous: " + UiFormat.litres(r.getValue(), false)
                                + " on " + UiFormat.date(r.getReadingDate()))
                        .orElse("No earlier reading for this meter.")));
    }

    private void startEdit(ReadingRow row) {
        if (row == null) {
            return;
        }
        Reading r = row.reading();
        editing = r;
        formTitle.setText("Edit reading");
        saveButton.setText("Save changes");
        cancelButton.setVisible(true);
        deleteButton.setVisible(true);
        formStatus.setText("");
        meterInput.setValue(metersById.get(r.getMeterId()));
        dateInput.setValue(r.getReadingDate());
        valueInput.setText(plainNumber(r.getValue()));
        noteInput.setText(r.getNote() == null ? "" : r.getNote());
        meterInput.setDisable(true);
        clearErrors();
        valueInput.requestFocus();
    }

    private void clearForm() {
        editing = null;
        formTitle.setText("Add reading");
        saveButton.setText("Add reading");
        cancelButton.setVisible(false);
        deleteButton.setVisible(false);
        meterInput.setDisable(false);
        dateInput.setValue(data.today());
        valueInput.clear();
        noteInput.clear();
        clearErrors();
    }

    private void clearErrors() {
        Fields.clearError(meterError, meterInput);
        Fields.clearError(dateError, dateInput);
        Fields.clearError(valueError, valueInput);
    }

    private static String plainNumber(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private void save() {
        clearErrors();
        formStatus.setText("");
        Meter meter = meterInput.getValue();
        LocalDate date = dateInput.getValue();
        String raw = valueInput.getText() == null ? "" : valueInput.getText().replace(",", "").trim();

        boolean ok = true;
        if (meter == null) {
            Fields.showError(meterError, meterInput, "Choose a meter.");
            ok = false;
        }
        if (date == null) {
            Fields.showError(dateError, dateInput, "Choose a reading date.");
            ok = false;
        }
        double value = 0;
        if (raw.isEmpty()) {
            Fields.showError(valueError, valueInput, "Enter the meter reading in litres.");
            ok = false;
        } else {
            try {
                value = Double.parseDouble(raw);
            } catch (NumberFormatException e) {
                Fields.showError(valueError, valueInput, "Use numbers only, e.g. 245830.");
                ok = false;
            }
        }
        if (!ok) {
            return;
        }

        String note = noteInput.getText() == null || noteInput.getText().isBlank() ? null : noteInput.getText().trim();
        if (editing == null) {
            Reading reading = new Reading(0, meter.getId(), date, value, null, note);
            runInBackground(() -> data.addReading(reading), saved -> {
                String meterCode = meter.getMeterCode();
                clearForm();
                meterInput.setValue(meter);
                formStatus.setText("Reading added for " + meterCode + ".");
                refresh();
            }, this::handleSaveError);
        } else {
            Reading updated = new Reading(editing.getId(), editing.getMeterId(), date, value,
                    editing.getRecordedAt(), note);
            String message = meter.getMeterCode() + " on " + UiFormat.date(date) + "\n"
                    + UiFormat.litres(editing.getValue(), false) + "  →  " + UiFormat.litres(value, false);
            if (!Dialogs.confirm("Save changes to this reading?", message, "Save changes")) {
                return;
            }
            runInBackground(() -> {
                data.updateReading(updated);
                return updated;
            }, saved -> {
                clearForm();
                formStatus.setText("Reading updated.");
                refresh();
            }, this::handleSaveError);
        }
    }

    private void handleSaveError(Throwable error) {
        if (error instanceof InvalidReadingException invalid) {
            InvalidReadingException.Reason reason = invalid.getReason();
            if (reason == InvalidReadingException.Reason.INVALID_METER) {
                Fields.showError(meterError, meterInput, invalid.getMessage());
            } else if (reason == InvalidReadingException.Reason.MISSING_DATE
                    || reason == InvalidReadingException.Reason.FUTURE_DATE
                    || reason == InvalidReadingException.Reason.DUPLICATE_DATE) {
                Fields.showError(dateError, dateInput, invalid.getMessage());
            } else {
                Fields.showError(valueError, valueInput, invalid.getMessage());
            }
            return;
        }
        showError(error);
    }

    private void deleteEditing() {
        if (editing == null) {
            return;
        }
        Reading target = editing;
        Meter meter = metersById.get(target.getMeterId());
        String code = meter == null ? "this meter" : meter.getMeterCode();
        boolean confirmed = Dialogs.confirm("Delete this reading?",
                code + " on " + UiFormat.date(target.getReadingDate()) + " ("
                        + UiFormat.litres(target.getValue(), false) + "). This can't be undone.",
                "Delete", true);
        if (!confirmed) {
            return;
        }
        runInBackground(() -> {
            data.deleteReading(target.getId());
            return target;
        }, deleted -> {
            clearForm();
            formStatus.setText("Reading deleted.");
            refresh();
        });
    }

    private void importCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import meter readings CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File file = chooser.showOpenDialog(table.getScene().getWindow());
        if (file == null) {
            return;
        }
        runInBackground(() -> data.importReadingsCsv(file.toPath()), result -> {
            refresh();
            StringBuilder summary = new StringBuilder();
            summary.append(String.format(
                    "Processed %d row(s): %d accepted, %d rejected.",
                    result.totalRows(), result.acceptedCount(), result.rejectedCount()));
            List<CsvReadingImporter.RowResult> rejected = result.rows().stream()
                    .filter(r -> !r.accepted())
                    .limit(8)
                    .toList();
            if (!rejected.isEmpty()) {
                summary.append("\n\nSample rejected rows:");
                for (CsvReadingImporter.RowResult r : rejected) {
                    summary.append("\n• Line ").append(r.lineNumber()).append(": ").append(r.reason());
                }
            }
            Dialogs.info("CSV import complete", summary.toString());
        }, error -> {
            String message = error instanceof IOException ? error.getMessage() : String.valueOf(error);
            Dialogs.error("Couldn't import CSV", message);
        });
    }

    // ------------------------------------------------------------------ loading

    private record LoadResult(List<Building> buildings, List<Meter> meters, List<ReadingRow> rows) {
    }

    @Override
    public void refresh() {
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        if (from != null && to != null && from.isAfter(to)) {
            rows.clear();
            tablePlaceholder.setText("The From date is after the To date.");
            updateCount();
            return;
        }
        runInBackground(() -> load(from, to), this::show);
    }

    private LoadResult load(LocalDate from, LocalDate to) {
        List<Building> buildings = data.getBuildings();
        List<Meter> meters = data.getMeters();
        Map<Integer, Building> bById = new HashMap<>();
        buildings.forEach(b -> bById.put(b.getId(), b));
        Map<Integer, Meter> mById = new HashMap<>();
        meters.forEach(m -> mById.put(m.getId(), m));

        // load everything up to "to" so the first day in range still has a previous reading
        Map<Integer, TreeMap<LocalDate, Double>> series = new HashMap<>();
        for (Reading r : data.getReadings(null, to)) {
            series.computeIfAbsent(r.getMeterId(), k -> new TreeMap<>()).put(r.getReadingDate(), r.getValue());
        }

        List<ReadingRow> result = data.getReadings(from, to).stream().map(r -> {
            Meter m = mById.get(r.getMeterId());
            Building b = m == null ? null : bById.get(m.getBuildingId());
            Map.Entry<LocalDate, Double> prev = series.getOrDefault(r.getMeterId(), new TreeMap<>())
                    .lowerEntry(r.getReadingDate());
            Double use = prev == null ? null : r.getValue() - prev.getValue();
            return new ReadingRow(r, b == null ? "Unknown" : b.getName(), b == null ? 0 : b.getId(),
                    m == null ? "#" + r.getMeterId() : m.getMeterCode(), use);
        }).toList();
        return new LoadResult(buildings, meters, result);
    }

    private void show(LoadResult result) {
        buildingsById.clear();
        result.buildings().forEach(b -> buildingsById.put(b.getId(), b));
        metersById.clear();
        result.meters().forEach(m -> metersById.put(m.getId(), m));

        Building selectedBuilding = buildingFilter.getValue();
        buildingOptions.setAll(result.buildings());
        if (selectedBuilding != null) {
            buildingFilter.setValue(buildingsById.get(selectedBuilding.getId()));
        }
        Meter selectedMeter = meterInput.getValue();
        meterOptions.setAll(result.meters());
        if (selectedMeter != null) {
            meterInput.setValue(metersById.get(selectedMeter.getId()));
        }

        rows.setAll(result.rows());
        tablePlaceholder.setText(result.meters().isEmpty()
                ? "No readings yet. Add a building and meter, or load demo data in Settings."
                : "No readings in this date range.");
        applyFilters();
    }
}
