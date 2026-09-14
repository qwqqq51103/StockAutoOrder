package StockMainAction.devtools.workflow.integration;

import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.SwingUtilities;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * 將一次 read-only snapshot refresh 移到背景執行緒，並只在 UI executor 發布結果。
 */
public final class ControlCenterRefreshCoordinator implements AutoCloseable {
    @FunctionalInterface
    public interface SnapshotLoader {
        ProjectWorkflowViewModel load() throws Exception;
    }

    public interface Listener {
        void onLoading();
        void onSnapshot(ProjectWorkflowViewModel snapshot);
        void onFailure(ProjectWorkflowViewModel staleSnapshot, Throwable failure);
    }

    private final SnapshotLoader loader;
    private final Listener listener;
    private final Executor backgroundExecutor;
    private final Consumer<Runnable> uiExecutor;
    private final boolean ownsExecutor;
    private final AtomicBoolean inFlight = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicReference<ProjectWorkflowViewModel> lastGood = new AtomicReference<>();

    public ControlCenterRefreshCoordinator(SnapshotLoader loader, Listener listener) {
        this(loader, listener, Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "pdcc-snapshot-refresh");
            thread.setDaemon(true);
            return thread;
        }), SwingUtilities::invokeLater, true);
    }

    public ControlCenterRefreshCoordinator(SnapshotLoader loader, Listener listener,
                                            Executor backgroundExecutor, Consumer<Runnable> uiExecutor) {
        this(loader, listener, backgroundExecutor, uiExecutor, false);
    }

    private ControlCenterRefreshCoordinator(SnapshotLoader loader, Listener listener,
                                             Executor backgroundExecutor, Consumer<Runnable> uiExecutor,
                                             boolean ownsExecutor) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.listener = Objects.requireNonNull(listener, "listener");
        this.backgroundExecutor = Objects.requireNonNull(backgroundExecutor, "backgroundExecutor");
        this.uiExecutor = Objects.requireNonNull(uiExecutor, "uiExecutor");
        this.ownsExecutor = ownsExecutor;
    }

    public boolean refresh() {
        if (closed.get() || !inFlight.compareAndSet(false, true)) return false;
        dispatchUi(listener::onLoading);
        try {
            backgroundExecutor.execute(this::loadInBackground);
            return true;
        } catch (RejectedExecutionException ex) {
            inFlight.set(false);
            dispatchUi(() -> listener.onFailure(lastGood.get(), ex));
            return false;
        }
    }

    public boolean isRefreshInFlight() { return inFlight.get(); }
    public ProjectWorkflowViewModel lastGoodSnapshot() { return lastGood.get(); }

    private void loadInBackground() {
        ProjectWorkflowViewModel snapshot = null;
        Throwable failure = null;
        try {
            snapshot = loader.load();
        } catch (Throwable ex) {
            failure = ex;
        }
        ProjectWorkflowViewModel result = snapshot;
        Throwable error = failure;
        if (closed.get()) {
            inFlight.set(false);
            return;
        }
        if (result != null) lastGood.set(result);
        inFlight.set(false);
        if (error == null) dispatchUi(() -> listener.onSnapshot(result));
        else dispatchUi(() -> listener.onFailure(lastGood.get(), error));
    }

    private void dispatchUi(Runnable action) {
        if (closed.get()) return;
        uiExecutor.accept(() -> {
            if (!closed.get()) action.run();
        });
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        inFlight.set(false);
        if (ownsExecutor && backgroundExecutor instanceof ExecutorService service) service.shutdownNow();
    }
}
