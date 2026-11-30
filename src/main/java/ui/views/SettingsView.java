package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class SettingsView extends BaseView {

    public SettingsView(UiDataSource data) {
        super(Page.SETTINGS, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Anomaly threshold and sample data options will appear here.")));
        return scrollPage(content);
    }
}
