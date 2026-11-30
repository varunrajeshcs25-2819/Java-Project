package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class DashboardView extends BaseView {

    public DashboardView(UiDataSource data) {
        super(Page.DASHBOARD, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Today's consumption, month-to-date totals and usage trends will appear here.")));
        return scrollPage(content);
    }
}
