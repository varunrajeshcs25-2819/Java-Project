package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class HistoryView extends BaseView {

    public HistoryView(UiDataSource data) {
        super(Page.HISTORY, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Every added, edited and deleted reading will be logged here.")));
        return scrollPage(content);
    }
}
