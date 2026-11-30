package app;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;
import ui.AppShell;
import ui.Page;
import ui.UiConstants;
import ui.data.MockDataSource;
import ui.data.UiDataSource;

public class MainApp extends Application {

    @Override
    public void start(Stage stage) {
        // Swap to the database-backed source here once it is wired up.
        UiDataSource dataSource = new MockDataSource();

        AppShell shell = new AppShell(dataSource);
        Scene scene = new Scene(shell.getRoot(), UiConstants.WINDOW_WIDTH, UiConstants.WINDOW_HEIGHT);
        scene.getStylesheets().add(MainApp.class.getResource(UiConstants.STYLESHEET).toExternalForm());
        shell.installShortcuts(scene);

        stage.setTitle(UiConstants.APP_TITLE);
        stage.setMinWidth(UiConstants.MIN_WIDTH);
        stage.setMinHeight(UiConstants.MIN_HEIGHT);
        stage.setScene(scene);
        shell.navigate(Page.DASHBOARD);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
