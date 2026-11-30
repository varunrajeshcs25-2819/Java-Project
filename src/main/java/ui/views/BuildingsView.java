package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class BuildingsView extends BaseView {

    public BuildingsView(UiDataSource data) {
        super(Page.BUILDINGS, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Campus buildings and their water meters will be listed here.")));
        return scrollPage(content);
    }
}
