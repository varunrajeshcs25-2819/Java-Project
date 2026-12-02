package ui;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import ui.components.Components;
import ui.data.UiDataSource;
import ui.views.AlertsView;
import ui.views.AnalysisView;
import ui.views.BaseView;
import ui.views.BuildingsView;
import ui.views.DashboardView;
import ui.views.HistoryView;
import ui.views.ReadingsView;
import ui.views.ReportsView;
import ui.views.SettingsView;

/**
 * Main window layout: sidebar on the left, page title bar on top and the
 * current screen in the middle.
 */
public class AppShell {

    private final UiDataSource data;
    private final BorderPane root = new BorderPane();
    private final StackPane content = new StackPane();
    private final Label pageTitle = new Label();
    private final Label loadingLabel = new Label("Loading…");
    private final Label sourceBadge = new Label();
    private final ToggleGroup navGroup = new ToggleGroup();

    private final Map<Page, Function<UiDataSource, BaseView>> factories = new EnumMap<>(Page.class);
    private final Map<Page, BaseView> views = new EnumMap<>(Page.class);
    private final Map<Page, ToggleButton> navButtons = new EnumMap<>(Page.class);

    public AppShell(UiDataSource data) {
        this.data = data;
        factories.put(Page.DASHBOARD, DashboardView::new);
        factories.put(Page.BUILDINGS, BuildingsView::new);
        factories.put(Page.READINGS, ReadingsView::new);
        factories.put(Page.ANALYSIS, AnalysisView::new);
        factories.put(Page.ALERTS, AlertsView::new);
        factories.put(Page.REPORTS, ReportsView::new);
        factories.put(Page.HISTORY, HistoryView::new);
        factories.put(Page.SETTINGS, SettingsView::new);

        root.getStyleClass().add("app-root");
        root.setLeft(buildSidebar());

        content.getStyleClass().add("content-area");
        VBox main = new VBox(buildTopBar(), content);
        VBox.setVgrow(content, Priority.ALWAYS);
        root.setCenter(main);
    }

    public Parent getRoot() {
        return root;
    }

    private VBox buildSidebar() {
        Label appName = new Label(UiConstants.APP_TITLE);
        appName.getStyleClass().add("app-name");
        Label appSub = new Label(UiConstants.APP_SUBTITLE);
        appSub.getStyleClass().add("app-subtitle");
        VBox brand = new VBox(2, appName, appSub);
        brand.getStyleClass().add("sidebar-brand");

        VBox nav = new VBox(2);
        nav.getStyleClass().add("sidebar-nav");
        for (Page page : Page.values()) {
            ToggleButton item = new ToggleButton(page.getTitle());
            item.getStyleClass().add("nav-item");
            item.setToggleGroup(navGroup);
            item.setMaxWidth(Double.MAX_VALUE);
            item.setAlignment(Pos.CENTER_LEFT);
            item.setOnAction(e -> navigate(page));
            navButtons.put(page, item);
            nav.getChildren().add(item);
        }

        VBox sidebar = new VBox(UiConstants.SPACE_L, brand, nav);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(UiConstants.SIDEBAR_WIDTH);
        sidebar.setMinWidth(UiConstants.SIDEBAR_WIDTH);
        return sidebar;
    }

    private HBox buildTopBar() {
        pageTitle.getStyleClass().add("page-title");
        loadingLabel.getStyleClass().add("loading-label");
        loadingLabel.setVisible(false);
        loadingLabel.managedProperty().bind(loadingLabel.visibleProperty());

        sourceBadge.getStyleClass().addAll("badge", "amber");
        sourceBadge.managedProperty().bind(sourceBadge.visibleProperty());
        updateSourceBadge();

        HBox bar = new HBox(UiConstants.SPACE_M, pageTitle, Components.hSpacer(), loadingLabel, sourceBadge);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("top-bar");
        return bar;
    }

    private void updateSourceBadge() {
        boolean sample = data.isSampleData();
        sourceBadge.setText(sample ? data.getSourceLabel() : "");
        sourceBadge.setVisible(sample);
    }

    /** Shows a screen, building it the first time and refreshing its data every time. */
    public void navigate(Page page) {
        BaseView view = views.computeIfAbsent(page, p -> {
            BaseView created = factories.get(p).apply(data);
            created.setOnSourceChanged(this::updateSourceBadge);
            return created;
        });
        pageTitle.setText(view.getTitle());
        content.getChildren().setAll(view.getRoot());
        loadingLabel.visibleProperty().unbind();
        loadingLabel.visibleProperty().bind(Bindings.createBooleanBinding(
                () -> view.loadingProperty().get(), view.loadingProperty()));
        ToggleButton button = navButtons.get(page);
        if (!button.isSelected()) {
            button.setSelected(true);
        }
        updateSourceBadge();
        view.refresh();
    }

    /** Ctrl/Cmd + 1..8 jumps to a screen. Also keeps one nav item always selected. */
    public void installShortcuts(Scene scene) {
        Page[] pages = Page.values();
        KeyCode[] digits = {KeyCode.DIGIT1, KeyCode.DIGIT2, KeyCode.DIGIT3, KeyCode.DIGIT4,
            KeyCode.DIGIT5, KeyCode.DIGIT6, KeyCode.DIGIT7, KeyCode.DIGIT8};
        for (int i = 0; i < pages.length && i < digits.length; i++) {
            Page page = pages[i];
            scene.getAccelerators().put(
                    new KeyCodeCombination(digits[i], KeyCombination.SHORTCUT_DOWN), () -> navigate(page));
        }
        navGroup.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            if (newToggle == null && oldToggle != null) {
                oldToggle.setSelected(true);
            }
        });
    }
}
