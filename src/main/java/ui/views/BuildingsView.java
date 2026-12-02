package ui.views;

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
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import model.AreaType;
import model.Building;
import model.Meter;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Components;
import ui.components.Fields;
import ui.data.Meters;
import ui.data.UiDataSource;

/**
 * Buildings & Meters: searchable list of campus buildings, a form to add or
 * edit a building, and the meters installed in the selected building.
 */
public class BuildingsView extends BaseView {

    /** Table row: a building and how many meters it has. */
    public record BuildingRow(Building building, int meterCount) {
    }

    private static final double SIDE_WIDTH = 320;

    private final ObservableList<BuildingRow> rows = FXCollections.observableArrayList();
    private final FilteredList<BuildingRow> filteredRows = new FilteredList<>(rows, r -> true);
    private final ObservableList<Meter> meterRows = FXCollections.observableArrayList();
    private final Map<Integer, List<Meter>> metersByBuilding = new HashMap<>();
    private List<Meter> allMeters = List.of();

    private TextField searchField;
    private ComboBox<AreaType> typeFilter;
    private TableView<BuildingRow> table;
    private Label countLabel;
    private Label tablePlaceholder;

    // building form
    private Label formTitle;
    private TextField nameInput;
    private ComboBox<AreaType> typeInput;
    private TextField notesInput;
    private Label nameError;
    private Label typeError;
    private Label formStatus;
    private Button saveButton;
    private Button cancelButton;
    private Button deleteButton;
    private Building editing;

    // meters
    private Label metersTitle;
    private TableView<Meter> meterTable;
    private TextField meterCodeInput;
    private Label meterError;
    private Button addMeterButton;
    private Button toggleActiveButton;

    public BuildingsView(UiDataSource data) {
        super(Page.BUILDINGS, data);
    }

    @Override
    protected Parent build() {
        VBox listCard = buildListCard();
        HBox.setHgrow(listCard, Priority.ALWAYS);

        VBox side = new VBox(UiConstants.SPACE_M, buildFormCard(), buildMetersCard());
        side.setPrefWidth(SIDE_WIDTH);
        side.setMinWidth(SIDE_WIDTH);
        side.setMaxWidth(SIDE_WIDTH);

        HBox body = new HBox(UiConstants.SPACE_M, listCard, side);
        VBox.setVgrow(body, Priority.ALWAYS);
        VBox page = new VBox(body);
        page.getStyleClass().add("page-content");
        return page;
    }

    // -------------------------------------------------------------------- list

    private VBox buildListCard() {
        searchField = new TextField();
        searchField.setPromptText("Building name or notes");
        searchField.setPrefWidth(220);
        searchField.textProperty().addListener((o, a, b) -> applyFilters());

        typeFilter = new ComboBox<>(FXCollections.observableArrayList(AreaType.values()));
        typeFilter.getItems().add(0, null);
        typeFilter.setConverter(areaTypeConverter("All area types"));
        typeFilter.setCellFactory(lv -> areaTypeCell("All area types"));
        typeFilter.setButtonCell(areaTypeCell("All area types"));
        typeFilter.setPromptText("All area types");
        typeFilter.setPrefWidth(170);
        typeFilter.valueProperty().addListener((o, a, b) -> applyFilters());

        Button newBuilding = Components.secondaryButton("New building");
        newBuilding.setMinWidth(Region.USE_PREF_SIZE);
        newBuilding.setOnAction(e -> {
            table.getSelectionModel().clearSelection();
            clearForm();
            nameInput.requestFocus();
        });

        HBox filters = new HBox(UiConstants.SPACE_S,
                Fields.field("Search", searchField),
                Fields.field("Area type", typeFilter),
                Components.hSpacer(),
                newBuilding);
        filters.setAlignment(Pos.BOTTOM_LEFT);

        table = new TableView<>();
        SortedList<BuildingRow> sorted = new SortedList<>(filteredRows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);

        TableColumn<BuildingRow, String> nameCol = new TableColumn<>("Building");
        nameCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().building().getName()));
        nameCol.setPrefWidth(200);

        TableColumn<BuildingRow, String> typeCol = new TableColumn<>("Area type");
        typeCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                UiFormat.titleCase(c.getValue().building().getAreaType() == null
                        ? "" : c.getValue().building().getAreaType().name())));
        typeCol.setPrefWidth(110);

        TableColumn<BuildingRow, Integer> metersCol = new TableColumn<>("Meters");
        metersCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().meterCount()));
        metersCol.getStyleClass().add("numeric");
        metersCol.setPrefWidth(80);

        TableColumn<BuildingRow, String> notesCol = new TableColumn<>("Notes");
        notesCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().building().getNotes() == null ? "" : c.getValue().building().getNotes()));
        notesCol.setPrefWidth(220);

        table.getColumns().add(nameCol);
        table.getColumns().add(typeCol);
        table.getColumns().add(metersCol);
        table.getColumns().add(notesCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tablePlaceholder = Components.secondaryText("");
        table.setPlaceholder(tablePlaceholder);
        VBox.setVgrow(table, Priority.ALWAYS);

        table.getSelectionModel().selectedItemProperty().addListener((o, a, row) -> {
            if (row != null) {
                startEdit(row.building());
            }
            showMeters(row == null ? null : row.building());
        });

        countLabel = Components.secondaryText("");
        VBox card = Components.card(filters, table, countLabel);
        card.setMinWidth(0);
        return card;
    }

    private javafx.scene.control.ListCell<AreaType> areaTypeCell(String emptyText) {
        return new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(AreaType type, boolean empty) {
                super.updateItem(type, empty);
                setText(empty ? emptyText : (type == null ? emptyText : UiFormat.titleCase(type.name())));
            }
        };
    }

    private StringConverter<AreaType> areaTypeConverter(String emptyText) {
        return new StringConverter<>() {
            @Override
            public String toString(AreaType type) {
                return type == null ? emptyText : UiFormat.titleCase(type.name());
            }

            @Override
            public AreaType fromString(String s) {
                return null;
            }
        };
    }

    private void applyFilters() {
        AreaType type = typeFilter.getValue();
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        filteredRows.setPredicate(row -> {
            Building b = row.building();
            if (type != null && b.getAreaType() != type) {
                return false;
            }
            if (query.isEmpty()) {
                return true;
            }
            String notes = b.getNotes() == null ? "" : b.getNotes();
            return b.getName().toLowerCase(Locale.ROOT).contains(query)
                    || notes.toLowerCase(Locale.ROOT).contains(query);
        });
        int n = filteredRows.size();
        countLabel.setText(n == 1 ? "1 building" : n + " buildings");
    }

    // -------------------------------------------------------------------- form

    private VBox buildFormCard() {
        formTitle = new Label("New building");
        formTitle.getStyleClass().add("card-title");

        nameInput = new TextField();
        nameInput.setPromptText("e.g. Cauvery Hostel");
        nameError = Fields.errorLabel();
        nameInput.textProperty().addListener((o, a, b) -> Fields.clearError(nameError, nameInput));

        typeInput = new ComboBox<>(FXCollections.observableArrayList(AreaType.values()));
        typeInput.setConverter(areaTypeConverter("Choose area type"));
        typeInput.setPromptText("Choose area type");
        typeError = Fields.errorLabel();
        typeInput.valueProperty().addListener((o, a, b) -> Fields.clearError(typeError, typeInput));

        notesInput = new TextField();
        notesInput.setPromptText("Optional");

        saveButton = Components.primaryButton("Add building");
        saveButton.setOnAction(e -> saveBuilding());
        cancelButton = Components.secondaryButton("Cancel");
        cancelButton.setOnAction(e -> {
            table.getSelectionModel().clearSelection();
            clearForm();
        });
        cancelButton.setVisible(false);
        cancelButton.managedProperty().bind(cancelButton.visibleProperty());

        deleteButton = Components.dangerButton("Delete");
        deleteButton.setOnAction(e -> deleteBuilding());
        deleteButton.setVisible(false);
        deleteButton.managedProperty().bind(deleteButton.visibleProperty());

        saveButton.setMinWidth(Region.USE_PREF_SIZE);
        cancelButton.setMinWidth(Region.USE_PREF_SIZE);
        deleteButton.setMinWidth(Region.USE_PREF_SIZE);
        HBox actions = new HBox(UiConstants.SPACE_S, saveButton, cancelButton, Components.hSpacer(), deleteButton);
        actions.setAlignment(Pos.CENTER_LEFT);

        formStatus = new Label();
        formStatus.getStyleClass().add("success-text");
        formStatus.managedProperty().bind(formStatus.textProperty().isNotEmpty());

        VBox card = Components.card(formTitle,
                Fields.field("Name", nameInput, nameError),
                Fields.field("Area type", typeInput, typeError),
                Fields.field("Notes", notesInput),
                actions,
                formStatus);
        card.setSpacing(12);
        return card;
    }

    private void startEdit(Building b) {
        editing = b;
        formTitle.setText("Edit building");
        saveButton.setText("Save changes");
        cancelButton.setVisible(true);
        deleteButton.setVisible(true);
        nameInput.setText(b.getName());
        typeInput.setValue(b.getAreaType());
        notesInput.setText(b.getNotes() == null ? "" : b.getNotes());
        formStatus.setText("");
        Fields.clearError(nameError, nameInput);
        Fields.clearError(typeError, typeInput);
    }

    private void clearForm() {
        editing = null;
        formTitle.setText("New building");
        saveButton.setText("Add building");
        cancelButton.setVisible(false);
        deleteButton.setVisible(false);
        nameInput.clear();
        typeInput.setValue(null);
        notesInput.clear();
        Fields.clearError(nameError, nameInput);
        Fields.clearError(typeError, typeInput);
    }

    private void saveBuilding() {
        formStatus.setText("");
        String name = nameInput.getText() == null ? "" : nameInput.getText().trim();
        AreaType type = typeInput.getValue();
        boolean ok = true;
        if (name.isEmpty()) {
            Fields.showError(nameError, nameInput, "Enter a building name.");
            ok = false;
        } else if (rows.stream().anyMatch(r -> r.building().getName().equalsIgnoreCase(name)
                && (editing == null || r.building().getId() != editing.getId()))) {
            Fields.showError(nameError, nameInput, "A building with this name already exists.");
            ok = false;
        }
        if (type == null) {
            Fields.showError(typeError, typeInput, "Choose an area type.");
            ok = false;
        }
        if (!ok) {
            return;
        }
        String notes = notesInput.getText() == null || notesInput.getText().isBlank()
                ? null : notesInput.getText().trim();
        boolean isNew = editing == null;
        Building building = new Building(isNew ? 0 : editing.getId(), name, type, notes);
        runInBackground(() -> data.saveBuilding(building),
                saved -> reload(saved.getId(), isNew ? "Building added." : "Changes saved."),
                error -> Fields.showError(nameError, nameInput, String.valueOf(error.getMessage())));
    }

    private void deleteBuilding() {
        if (editing == null) {
            return;
        }
        Building target = editing;
        int meterCount = metersByBuilding.getOrDefault(target.getId(), List.of()).size();
        String detail = meterCount == 0
                ? "This can't be undone."
                : "Its " + (meterCount == 1 ? "meter" : meterCount + " meters")
                        + " and all their readings will be removed too. This can't be undone.";
        if (!Dialogs.confirm("Delete " + target.getName() + "?", detail, "Delete building", true)) {
            return;
        }
        runInBackground(() -> {
            data.deleteBuilding(target.getId());
            return target;
        }, deleted -> {
            clearForm();
            reload(-1, deleted.getName() + " deleted.");
        });
    }

    // ------------------------------------------------------------------ meters

    private VBox buildMetersCard() {
        metersTitle = new Label("Meters");
        metersTitle.getStyleClass().add("card-title");

        meterTable = new TableView<>(meterRows);
        TableColumn<Meter, String> codeCol = new TableColumn<>("Code");
        codeCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getMeterCode()));
        TableColumn<Meter, String> unitCol = new TableColumn<>("Unit");
        unitCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getUnit()));
        TableColumn<Meter, Boolean> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().isActive()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Boolean active, boolean empty) {
                super.updateItem(active, empty);
                setText(empty || active == null ? null : (active ? "Active" : "Inactive"));
                getStyleClass().remove("text-secondary");
                if (!empty && Boolean.FALSE.equals(active)) {
                    getStyleClass().add("text-secondary");
                }
            }
        });
        meterTable.getColumns().add(codeCol);
        meterTable.getColumns().add(unitCol);
        meterTable.getColumns().add(statusCol);
        meterTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        meterTable.setPrefHeight(170);
        meterTable.setPlaceholder(Components.secondaryText("Select a building to see its meters."));

        meterCodeInput = new TextField();
        meterCodeInput.setPromptText("Meter code");
        meterError = Fields.errorLabel();
        meterCodeInput.textProperty().addListener((o, a, b) -> Fields.clearError(meterError, meterCodeInput));
        addMeterButton = Components.secondaryButton("Add meter");
        addMeterButton.setMinWidth(Region.USE_PREF_SIZE);
        addMeterButton.setOnAction(e -> addMeter());
        HBox.setHgrow(meterCodeInput, Priority.ALWAYS);
        HBox addRow = new HBox(UiConstants.SPACE_S, meterCodeInput, addMeterButton);

        toggleActiveButton = Components.secondaryButton("Mark inactive");
        toggleActiveButton.disableProperty().bind(meterTable.getSelectionModel().selectedItemProperty().isNull());
        toggleActiveButton.setOnAction(e -> toggleActive());
        meterTable.getSelectionModel().selectedItemProperty().addListener((o, a, m) ->
                toggleActiveButton.setText(m != null && !m.isActive() ? "Mark active" : "Mark inactive"));

        VBox card = Components.card(metersTitle, meterTable, addRow, meterError, toggleActiveButton);
        card.setSpacing(12);
        setMeterControlsEnabled(false);
        return card;
    }

    private void setMeterControlsEnabled(boolean enabled) {
        meterCodeInput.setDisable(!enabled);
        addMeterButton.setDisable(!enabled);
    }

    private void showMeters(Building b) {
        Fields.clearError(meterError, meterCodeInput);
        if (b == null) {
            metersTitle.setText("Meters");
            meterRows.clear();
            meterCodeInput.clear();
            setMeterControlsEnabled(false);
            return;
        }
        metersTitle.setText("Meters in " + b.getName());
        meterRows.setAll(metersByBuilding.getOrDefault(b.getId(), List.of()));
        meterCodeInput.setText(Meters.nextCode(allMeters));
        setMeterControlsEnabled(true);
        meterTable.setPlaceholder(Components.secondaryText("No meters yet. Add one below."));
    }

    private void addMeter() {
        BuildingRow selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        String code = meterCodeInput.getText() == null ? "" : meterCodeInput.getText().trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) {
            Fields.showError(meterError, meterCodeInput, "Enter a meter code.");
            return;
        }
        if (allMeters.stream().anyMatch(m -> code.equalsIgnoreCase(m.getMeterCode()))) {
            Fields.showError(meterError, meterCodeInput, code + " is already used by another meter.");
            return;
        }
        Building b = selected.building();
        Meter meter = Meters.forAreaType(b.getAreaType());
        meter.setBuildingId(b.getId());
        meter.setMeterCode(code);
        meter.setUnit("litres");
        meter.setActive(true);
        runInBackground(() -> data.saveMeter(meter), saved -> reload(b.getId(), null),
                error -> Fields.showError(meterError, meterCodeInput, String.valueOf(error.getMessage())));
    }

    private void toggleActive() {
        Meter m = meterTable.getSelectionModel().getSelectedItem();
        BuildingRow selected = table.getSelectionModel().getSelectedItem();
        if (m == null || selected == null) {
            return;
        }
        boolean wasActive = m.isActive();
        m.setActive(!wasActive);
        int buildingId = selected.building().getId();
        runInBackground(() -> data.saveMeter(m), saved -> reload(buildingId, null), error -> {
            m.setActive(wasActive);
            Fields.showError(meterError, meterCodeInput, error instanceof UnsupportedOperationException
                    ? "Meters can't be marked inactive yet." : String.valueOf(error.getMessage()));
        });
    }

    // ----------------------------------------------------------------- loading

    private record LoadResult(List<Building> buildings, List<Meter> meters) {
    }

    @Override
    public void refresh() {
        BuildingRow selected = table.getSelectionModel().getSelectedItem();
        reload(selected == null ? -1 : selected.building().getId(), null);
    }

    /** Reloads everything, reselects the building with this id (none if -1), then shows the status text. */
    private void reload(int selectBuildingId, String status) {
        runInBackground(() -> new LoadResult(data.getBuildings(), data.getMeters()), result -> {
            allMeters = result.meters();
            metersByBuilding.clear();
            for (Meter m : result.meters()) {
                metersByBuilding.computeIfAbsent(m.getBuildingId(), k -> new java.util.ArrayList<>()).add(m);
            }
            rows.setAll(result.buildings().stream()
                    .map(b -> new BuildingRow(b, metersByBuilding.getOrDefault(b.getId(), List.of()).size()))
                    .toList());
            tablePlaceholder.setText(result.buildings().isEmpty()
                    ? "No buildings yet. Add one with the form, or load demo data in Settings."
                    : "No buildings match these filters.");
            applyFilters();

            table.getItems().stream()
                    .filter(r -> r.building().getId() == selectBuildingId)
                    .findFirst()
                    .ifPresentOrElse(r -> {
                        table.getSelectionModel().select(r);
                        showMeters(r.building());
                    }, () -> {
                        table.getSelectionModel().clearSelection();
                        showMeters(null);
                    });
            if (status != null) {
                formStatus.setText(status);
            }
        });
    }
}
