package ui.views;

import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import ui.Page;
import ui.UiConstants;
import ui.data.UiDataSource;

/**
 * Parent of every screen. A screen builds its layout once in build() and
 * reloads its data in refresh(), which the shell calls each time the screen
 * is opened.
 */
public abstract class BaseView {

    protected final UiDataSource data;
    private final Page page;
    private final SimpleBooleanProperty loading = new SimpleBooleanProperty(false);
    private int runningTasks = 0;
    private Parent root;
    private Runnable onSourceChanged;

    protected BaseView(Page page, UiDataSource data) {
        this.page = page;
        this.data = data;
    }

    public void setOnSourceChanged(Runnable onSourceChanged) {
        this.onSourceChanged = onSourceChanged;
    }

    protected void notifySourceChanged() {
        if (onSourceChanged != null) {
            onSourceChanged.run();
        }
    }

    public Page getPage() {
        return page;
    }

    public String getTitle() {
        return page.getTitle();
    }

    /** Builds the layout the first time it is needed. */
    public final Parent getRoot() {
        if (root == null) {
            root = build();
        }
        return root;
    }

    protected abstract Parent build();

    /** Reload data. Screens with data override this. */
    public void refresh() {
    }

    public ReadOnlyBooleanProperty loadingProperty() {
        return loading;
    }

    /** Standard page container: vertical content with page padding, scrollable. */
    protected ScrollPane scrollPage(VBox content) {
        content.getStyleClass().add("page-content");
        content.setSpacing(UiConstants.SPACE_M);
        content.setFillWidth(true);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("page-scroll");
        return scroll;
    }

    /** Runs work off the JavaFX thread and hands the result back on it. */
    protected <T> void runInBackground(Callable<T> work, Consumer<T> onSuccess) {
        runInBackground(work, onSuccess, this::showError);
    }

    protected <T> void runInBackground(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        setRunning(+1);
        task.setOnSucceeded(e -> {
            setRunning(-1);
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(e -> {
            setRunning(-1);
            onError.accept(task.getException());
        });
        Thread thread = new Thread(task, "ui-" + page.name().toLowerCase() + "-loader");
        thread.setDaemon(true);
        thread.start();
    }

    private void setRunning(int delta) {
        runningTasks = Math.max(0, runningTasks + delta);
        loading.set(runningTasks > 0);
    }

    protected void showError(Throwable error) {
        Dialogs.error("Something went wrong", error == null ? "Unknown error." : error.getMessage());
    }
}
