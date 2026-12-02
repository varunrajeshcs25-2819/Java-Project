package ui.views;

import java.io.File;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import ui.Page;
import ui.UiConstants;
import ui.UiFormat;
import ui.components.Components;
import ui.components.Fields;
import ui.data.UiDataSource;

/**
 * Settings: how sensitive anomaly checks are, and loading or clearing the
 * demo data.
 */
public class SettingsView extends BaseView {

    private static final double MIN_THRESHOLD = 5;
    private static final double MAX_THRESHOLD = 200;
    private static final int MIN_DAYS = 3;
    private static final int MAX_DAYS = 30;

    private TextField thresholdInput;
    private TextField daysInput;
    private Label thresholdError;
    private Label daysError;
    private Label anomalyStatus;
    private Label example;
    private Label dataSummary;
    private Label dataStatus;
    private Label backupStatus;

    public SettingsView(UiDataSource data) {
        super(Page.SETTINGS, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(buildAnomalyCard(), buildDataCard());
        if (data.supportsBackup()) {
            content.getChildren().add(buildBackupCard());
        }
        return scrollPage(content);
    }

    // ---------------------------------------------------------------- anomaly

    private VBox buildAnomalyCard() {
        Label title = new Label("Possible anomaly checks");
        title.getStyleClass().add("card-title");
        Label intro = Components.secondaryText("A day is flagged when a meter uses more than its recent average "
                + "by at least the threshold below.");

        thresholdInput = new TextField();
        thresholdInput.setPrefColumnCount(6);
        thresholdError = Fields.errorLabel();
        thresholdInput.textProperty().addListener((o, a, b) -> {
            Fields.clearError(thresholdError, thresholdInput);
            updateExample();
        });

        daysInput = new TextField();
        daysInput.setPrefColumnCount(6);
        daysError = Fields.errorLabel();
        daysInput.textProperty().addListener((o, a, b) -> {
            Fields.clearError(daysError, daysInput);
            updateExample();
        });

        VBox thresholdField = Fields.field("Threshold (%)", thresholdInput, thresholdError);
        VBox daysField = Fields.field("Compare with the last (days)", daysInput, daysError);
        thresholdField.setPrefWidth(220);
        daysField.setPrefWidth(220);
        HBox fields = new HBox(UiConstants.SPACE_M, thresholdField, daysField);

        example = Components.secondaryText("");

        Button save = Components.primaryButton("Save");
        save.setMinWidth(Region.USE_PREF_SIZE);
        save.setOnAction(e -> saveAnomalySettings());
        Button reset = Components.secondaryButton("Reset to defaults");
        reset.setMinWidth(Region.USE_PREF_SIZE);
        reset.setOnAction(e -> {
            thresholdInput.setText(plain(UiConstants.DEFAULT_THRESHOLD_PERCENT));
            daysInput.setText(String.valueOf(UiConstants.DEFAULT_BASELINE_DAYS));
        });
        anomalyStatus = new Label();
        anomalyStatus.getStyleClass().add("success-text");
        HBox actions = new HBox(UiConstants.SPACE_S, save, reset, anomalyStatus);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox card = Components.card(new VBox(4, title, intro), fields, example, actions);
        card.setMaxWidth(720);
        return card;
    }

    private void updateExample() {
        Double t = parseDouble(thresholdInput.getText());
        Integer d = parseInt(daysInput.getText());
        if (t == null || d == null || t <= 0) {
            example.setText("");
            return;
        }
        double avg = 1000;
        example.setText("Example: if a meter averages " + UiFormat.litres(avg, false) + " a day over the last "
                + d + " days, a day above " + UiFormat.litres(avg * (1 + t / 100.0), false) + " is flagged.");
    }

    private void saveAnomalySettings() {
        anomalyStatus.setText("");
        Double threshold = parseDouble(thresholdInput.getText());
        Integer days = parseInt(daysInput.getText());
        boolean ok = true;
        if (threshold == null || threshold < MIN_THRESHOLD || threshold > MAX_THRESHOLD) {
            Fields.showError(thresholdError, thresholdInput,
                    "Enter a number from " + plain(MIN_THRESHOLD) + " to " + plain(MAX_THRESHOLD) + ".");
            ok = false;
        }
        if (days == null || days < MIN_DAYS || days > MAX_DAYS) {
            Fields.showError(daysError, daysInput, "Enter a whole number from " + MIN_DAYS + " to " + MAX_DAYS + ".");
            ok = false;
        }
        if (!ok) {
            return;
        }
        double t = threshold;
        int d = days;
        runInBackground(() -> {
            data.setThresholdPercent(t);
            data.setBaselineDays(d);
            return t;
        }, saved -> anomalyStatus.setText("Saved. Alerts now use " + UiFormat.percent(t) + " over " + d + " days."));
    }

    // ------------------------------------------------------------------- data

    private VBox buildDataCard() {
        Label title = new Label("Demo data");
        title.getStyleClass().add("card-title");
        Label intro = Components.secondaryText("Demo data fills the app with sample campus buildings, meters and "
                + "about 75 days of readings, so every screen can be shown without typing data in.");
        dataSummary = Components.secondaryText("");

        Button load = Components.secondaryButton("Load demo data");
        load.setMinWidth(Region.USE_PREF_SIZE);
        load.setOnAction(e -> loadDemo());
        Button remove = Components.dangerButton("Remove demo data");
        remove.setMinWidth(Region.USE_PREF_SIZE);
        remove.setOnAction(e -> removeDemo());
        dataStatus = new Label();
        dataStatus.getStyleClass().add("success-text");
        HBox actions = new HBox(UiConstants.SPACE_S, load, remove, dataStatus);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox card = Components.card(new VBox(4, title, intro), dataSummary, actions);
        card.setMaxWidth(720);
        return card;
    }

    private void loadDemo() {
        if (!Dialogs.confirm("Load demo data?",
                "This replaces what is in the app now with the sample campus data.", "Load demo data")) {
            return;
        }
        runInBackground(() -> {
            data.loadDemoData();
            return true;
        }, done -> {
            dataStatus.setText("Demo data loaded.");
            notifySourceChanged();
            refresh();
        });
    }

    private void removeDemo() {
        if (!Dialogs.confirm("Remove demo data?",
                "All sample buildings, meters and readings will be removed. Screens will show empty states "
                        + "until new data is added.", "Remove", true)) {
            return;
        }
        runInBackground(() -> {
            data.removeDemoData();
            return true;
        }, done -> {
            dataStatus.setText("Demo data removed.");
            notifySourceChanged();
            refresh();
        });
    }

    // --------------------------------------------------------- backup/restore

    private VBox buildBackupCard() {
        Label title = new Label("Database backup & restore");
        title.getStyleClass().add("card-title");
        Label intro = Components.secondaryText(
                "Save a clean copy of the SQLite database file or restore from a previous backup.");

        Button backupBtn = Components.secondaryButton("Back up database...");
        backupBtn.setMinWidth(Region.USE_PREF_SIZE);
        backupBtn.setOnAction(e -> backupDatabase());

        Button restoreBtn = Components.secondaryButton("Restore backup...");
        restoreBtn.setMinWidth(Region.USE_PREF_SIZE);
        restoreBtn.setOnAction(e -> restoreDatabase());

        backupStatus = new Label();
        backupStatus.getStyleClass().add("success-text");
        HBox actions = new HBox(UiConstants.SPACE_S, backupBtn, restoreBtn, backupStatus);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox card = Components.card(new VBox(4, title, intro), actions);
        card.setMaxWidth(720);
        return card;
    }

    private void backupDatabase() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Back up database");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SQLite database (*.db)", "*.db"));
        chooser.setInitialFileName("water_audit_backup_" + data.today() + ".db");
        File file = chooser.showSaveDialog(thresholdInput.getScene().getWindow());
        if (file == null) {
            return;
        }
        runInBackground(() -> {
            data.backupDatabase(file.toPath());
            return file;
        }, saved -> backupStatus.setText("Backup saved to " + saved.getName()));
    }

    private void restoreDatabase() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Restore database from backup");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SQLite database (*.db)", "*.db"));
        File file = chooser.showOpenDialog(thresholdInput.getScene().getWindow());
        if (file == null) {
            return;
        }
        if (!Dialogs.confirm("Restore database?",
                "This replaces the current database with " + file.getName() + ".", "Restore", true)) {
            return;
        }
        runInBackground(() -> {
            data.restoreDatabase(file.toPath());
            return file;
        }, restored -> {
            backupStatus.setText("Restored from " + restored.getName());
            notifySourceChanged();
            refresh();
        });
    }

    // ---------------------------------------------------------------- loading

    private record Snapshot(double threshold, int days, int buildings, int meters, int readings) {
    }

    @Override
    public void refresh() {
        runInBackground(() -> new Snapshot(data.getThresholdPercent(), data.getBaselineDays(),
                data.getBuildings().size(), data.getMeters().size(), data.getReadings(null, null).size()), s -> {
            thresholdInput.setText(plain(s.threshold()));
            daysInput.setText(String.valueOf(s.days()));
            anomalyStatus.setText("");
            dataSummary.setText("Data source: " + data.getSourceLabel() + " · "
                    + s.buildings() + " buildings, " + s.meters() + " meters, "
                    + UiFormat.number(s.readings()) + " readings");
        });
    }

    private static String plain(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static Double parseDouble(String text) {
        try {
            return text == null || text.isBlank() ? null : Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer parseInt(String text) {
        try {
            return text == null || text.isBlank() ? null : Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
