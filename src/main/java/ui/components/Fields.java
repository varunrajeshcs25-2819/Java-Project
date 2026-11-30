package ui.components;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Control;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import ui.UiConstants;

/**
 * Form field helpers: labelled fields with an inline error line, and date
 * pickers that use the app's dd MMM yyyy format.
 */
public final class Fields {

    private Fields() {
    }

    public static DatePicker datePicker(LocalDate initial) {
        DatePicker picker = new DatePicker(initial);
        picker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : UiConstants.DATE_FORMAT.format(date);
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                try {
                    return LocalDate.parse(text.trim(), UiConstants.DATE_FORMAT);
                } catch (DateTimeParseException e) {
                    return picker.getValue();
                }
            }
        });
        picker.setPromptText(UiConstants.DATE_PATTERN);
        picker.setMaxWidth(Double.MAX_VALUE);
        return picker;
    }

    public static Label errorLabel() {
        Label error = new Label();
        error.getStyleClass().add("field-error");
        error.setWrapText(true);
        error.setVisible(false);
        error.managedProperty().bind(error.visibleProperty());
        return error;
    }

    public static VBox field(String label, Node input) {
        return field(label, input, null);
    }

    public static VBox field(String label, Node input, Label error) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        if (input instanceof Control control) {
            control.setMaxWidth(Double.MAX_VALUE);
        }
        VBox box = new VBox(UiConstants.SPACE_XS, l, input);
        if (error != null) {
            box.getChildren().add(error);
        }
        return box;
    }

    public static void showError(Label error, Node input, String message) {
        error.setText(message);
        error.setVisible(true);
        if (!input.getStyleClass().contains("invalid")) {
            input.getStyleClass().add("invalid");
        }
    }

    public static void clearError(Label error, Node input) {
        error.setText("");
        error.setVisible(false);
        input.getStyleClass().remove("invalid");
    }
}
