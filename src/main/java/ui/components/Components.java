package ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import ui.UiConstants;

/**
 * Small builders for the pieces every screen reuses: cards, stat cards,
 * buttons and empty states.
 */
public final class Components {

    private Components() {
    }

    // ------------------------------------------------------------------ buttons

    public static Button primaryButton(String text) {
        return button(text, "primary");
    }

    public static Button secondaryButton(String text) {
        return button(text, "secondary");
    }

    public static Button dangerButton(String text) {
        return button(text, "danger");
    }

    private static Button button(String text, String styleClass) {
        Button b = new Button(text);
        b.getStyleClass().add(styleClass);
        return b;
    }

    // -------------------------------------------------------------------- cards

    public static VBox card(Node... children) {
        VBox box = new VBox(UiConstants.SPACE_M, children);
        box.getStyleClass().add("card");
        return box;
    }

    public static VBox card(String heading, Node content) {
        Label title = new Label(heading);
        title.getStyleClass().add("card-title");
        VBox.setVgrow(content, Priority.ALWAYS);
        return card(title, content);
    }

    public static VBox statCard(String label, String value) {
        return statCard(label, value, null);
    }

    public static VBox statCard(String label, String value, String caption) {
        Label l = new Label(label);
        l.getStyleClass().add("stat-label");
        Label v = new Label(value);
        v.getStyleClass().add("stat-value");
        VBox box = new VBox(UiConstants.SPACE_XS, l, v);
        if (caption != null && !caption.isBlank()) {
            Label c = new Label(caption);
            c.getStyleClass().add("stat-caption");
            box.getChildren().add(c);
        }
        box.getStyleClass().addAll("card", "stat-card");
        box.setMinWidth(0);
        return box;
    }

    // ------------------------------------------------------------- empty states

    public static VBox emptyState(String title, String message) {
        Label t = new Label(title);
        t.getStyleClass().add("empty-title");
        Label m = new Label(message);
        m.getStyleClass().add("empty-message");
        m.setWrapText(true);
        m.setMaxWidth(420);
        VBox box = new VBox(UiConstants.SPACE_S, t, m);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("empty-state");
        return box;
    }

    public static VBox emptyState(String title, String message, Button action) {
        VBox box = emptyState(title, message);
        VBox.setMargin(action, new javafx.geometry.Insets(UiConstants.SPACE_S, 0, 0, 0));
        box.getChildren().add(action);
        return box;
    }

    // ------------------------------------------------------------------- layout

    public static Region hSpacer() {
        Region r = new Region();
        javafx.scene.layout.HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    public static Label secondaryText(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("text-secondary");
        l.setWrapText(true);
        return l;
    }
}
