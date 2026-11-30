package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class AlertsView extends BaseView {

    public AlertsView(UiDataSource data) {
        super(Page.ALERTS, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Days with unusual usage will be listed here.")));
        return scrollPage(content);
    }
}
