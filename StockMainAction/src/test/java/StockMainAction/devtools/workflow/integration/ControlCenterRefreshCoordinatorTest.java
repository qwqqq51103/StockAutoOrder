package StockMainAction.devtools.workflow.integration;

import StockMainAction.devtools.workflow.view.PdccTestFixtures;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ReviewStatus;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

public class ControlCenterRefreshCoordinatorTest {
    @Test(timeout = 5000)
    public void successfulLoadRunsOffCallerAndPublishesThroughUiExecutor() throws Exception {
        ExecutorService background = Executors.newSingleThreadExecutor();
        ExecutorService ui = Executors.newSingleThreadExecutor();
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<Thread> loaderThread = new AtomicReference<>();
        AtomicReference<Thread> uiThread = new AtomicReference<>();
        AtomicReference<ProjectWorkflowViewModel> value = new AtomicReference<>();
        Thread caller = Thread.currentThread();
        try {
            ControlCenterRefreshCoordinator coordinator = new ControlCenterRefreshCoordinator(() -> {
                loaderThread.set(Thread.currentThread());
                return PdccTestFixtures.viewModel(false, ReviewStatus.PENDING, "Unknown");
            }, new ControlCenterRefreshCoordinator.Listener() {
                @Override public void onLoading() { uiThread.set(Thread.currentThread()); }
                @Override public void onSnapshot(ProjectWorkflowViewModel snapshot) {
                    uiThread.set(Thread.currentThread()); value.set(snapshot); received.countDown();
                }
                @Override public void onFailure(ProjectWorkflowViewModel stale, Throwable failure) { received.countDown(); }
            }, background, task -> ui.execute(task));
            assertTrue(coordinator.refresh());
            assertTrue(received.await(3, TimeUnit.SECONDS));
            assertNotNull(value.get());
            assertNotSame(caller, loaderThread.get());
            assertNotSame(loaderThread.get(), uiThread.get());
            coordinator.close();
        } finally {
            background.shutdownNow();
            ui.shutdownNow();
        }
    }

    @Test
    public void duplicateRefreshIsRejectedWhileOneIsInFlight() {
        AtomicReference<Runnable> pending = new AtomicReference<>();
        ControlCenterRefreshCoordinator coordinator = new ControlCenterRefreshCoordinator(() ->
                PdccTestFixtures.viewModel(false, ReviewStatus.PENDING, "Unknown"),
                noOpListener(), pending::set, Runnable::run);
        try {
            assertTrue(coordinator.refresh());
            assertFalse(coordinator.refresh());
            assertNotNull(pending.get());
            pending.get().run();
            assertFalse(coordinator.isRefreshInFlight());
        } finally {
            coordinator.close();
        }
    }

    @Test(timeout = 5000)
    public void failedRefreshKeepsLastGoodSnapshotAsStale() throws Exception {
        ExecutorService background = Executors.newSingleThreadExecutor();
        ExecutorService ui = Executors.newSingleThreadExecutor();
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch first = new CountDownLatch(1);
        CountDownLatch failure = new CountDownLatch(1);
        AtomicReference<ProjectWorkflowViewModel> stale = new AtomicReference<>();
        ControlCenterRefreshCoordinator coordinator = new ControlCenterRefreshCoordinator(() -> {
            if (calls.getAndIncrement() == 0) return PdccTestFixtures.viewModel(false, ReviewStatus.PENDING, "Unknown");
            throw new IllegalStateException("simulated refresh failure");
        }, new ControlCenterRefreshCoordinator.Listener() {
            @Override public void onLoading() { }
            @Override public void onSnapshot(ProjectWorkflowViewModel snapshot) { first.countDown(); }
            @Override public void onFailure(ProjectWorkflowViewModel snapshot, Throwable error) {
                stale.set(snapshot); failure.countDown();
            }
        }, background, task -> ui.execute(task));
        try {
            assertTrue(coordinator.refresh());
            assertTrue(first.await(3, TimeUnit.SECONDS));
            assertTrue(coordinator.refresh());
            assertTrue(failure.await(3, TimeUnit.SECONDS));
            assertNotNull(stale.get());
            assertTrue(stale.get().header().projectName().contains("Sample"));
        } finally {
            coordinator.close();
            background.shutdownNow();
            ui.shutdownNow();
        }
    }

    private static ControlCenterRefreshCoordinator.Listener noOpListener() {
        return new ControlCenterRefreshCoordinator.Listener() {
            @Override public void onLoading() { }
            @Override public void onSnapshot(ProjectWorkflowViewModel snapshot) { }
            @Override public void onFailure(ProjectWorkflowViewModel stale, Throwable failure) { }
        };
    }
}
