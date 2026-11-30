package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class AnalysisView extends BaseView {

    public AnalysisView(UiDataSource data) {
        super(Page.ANALYSIS, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Daily, weekly and monthly comparisons will appear here.")));
        return scrollPage(content);
    }
}
