package ui.views;

import java.util.Optional;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import ui.UiConstants;

/**
 * Confirmation and error dialogs styled like the rest of the app.
 */
public final class Dialogs {

    private Dialogs() {
    }

    public static boolean confirm(String title, String message, String confirmText) {
        return confirm(title, message, confirmText, false);
    }

    public static boolean confirm(String title, String message, String confirmText, boolean destructive) {
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(AlertType.NONE);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        ButtonType ok = new ButtonType(confirmText, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(cancel, ok);
        style(alert.getDialogPane());
        alert.getDialogPane().lookupButton(ok).getStyleClass().add(destructive ? "danger" : "primary");
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ok;
    }

    public static void error(String title, String message) {
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        style(alert.getDialogPane());
        alert.showAndWait();
    }

    public static void info(String title, String message) {
        javafx.scene.control.Alert alert = new javafx.scene.control.Alert(AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        style(alert.getDialogPane());
        alert.showAndWait();
    }

    private static void style(DialogPane pane) {
        pane.getStylesheets().add(Dialogs.class.getResource(UiConstants.STYLESHEET).toExternalForm());
        pane.setGraphic(null);
        pane.setMinWidth(420);
    }
}
