package ui.views;

import javafx.scene.Parent;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.components.Components;
import ui.data.UiDataSource;

public class ReadingsView extends BaseView {

    public ReadingsView(UiDataSource data) {
        super(Page.READINGS, data);
    }

    @Override
    protected Parent build() {
        VBox content = new VBox(Components.card(
                Components.emptyState("Coming soon", "Daily meter readings will be listed and entered here.")));
        return scrollPage(content);
    }
}
