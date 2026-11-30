package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class ReportsView extends BaseView {

    public ReportsView(UiDataSource data) {
        super(Page.REPORTS, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Generate a usage report for any date range and export it as CSV.")));
        return scrollPage(content);
    }
}
