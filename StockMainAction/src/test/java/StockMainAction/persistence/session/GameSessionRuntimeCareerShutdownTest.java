package StockMainAction.persistence.session;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.user.CareerAccountMutationGate;
import StockMainAction.model.user.UserAccount;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerShutdownTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void modelAliasesCannotRetireOwnerAndAccountAliasesStopAfterRootClose() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1201L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            UserAccount accountAlias = CareerModelTestAccess.userInvestor(model).getAccount();

            expectFailure(IllegalStateException.class, model::retireSession);
            expectFailure(IllegalStateException.class, model::close);
            assertEquals(SessionLifecycleState.ACTIVE, root.lifecycleState());
            assertFalse(model.isSessionRetired());

            root.close();
            assertEquals(SessionLifecycleState.CLOSED, root.lifecycleState());
            assertTrue(model.isClosedForSession());
            model.retireSession();
            model.close();
            expectFailure(IllegalStateException.class, () -> accountAlias.freezeFunds(1.0));
        }
    }

    @Test
    public void retiredRootCanDetachCareerPlayerTradeRouteDuringClose() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1207L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertNull(readField(model, "careerPlayerTradeRoute"));

            GameSessionRuntime.CareerPlayerTradeSubscription subscription =
                    root.subscribeCareerPlayerTradeStatistics(root.currentGeneration(), fill -> { });
            assertNotNull(readField(model, "careerPlayerTradeRoute"));
            ((AtomicInteger) readField(subscription, "pendingDeliveries")).set(1);

            root.close();

            assertEquals(SessionLifecycleState.CLOSED, root.lifecycleState());
            assertTrue(model.isClosedForSession());
            assertTrue("close-time detach must mark pending delivery state incomplete",
                    subscription.mayBeIncomplete());
            assertFalse((Boolean) readField(subscription, "active"));
            assertNull(readField(root, "careerPlayerTradeSubscription"));
            assertNull(readField(model, "careerPlayerTradeRoute"));
        }
    }

    @Test
    public void pendingCheckpointRejectsShutdownWithoutRetiringRootOrModel() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1202L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            CareerAccountMutationGate gate = careerGate(model);
            CareerAccountMutationGate.CheckpointToken token;
            try (CareerAccountMutationGate.CaptureLease capture =
                    gate.acquireExclusiveCaptureLease()) {
                token = capture.beginCheckpointPending();
                expectFailure(IllegalStateException.class, root::close);
                assertEquals(SessionLifecycleState.ACTIVE, root.lifecycleState());
                assertFalse(model.isSessionRetired());
                assertFalse(model.isClosedForSession());
            }

            gate.completeCheckpoint(token);
            root.close();
            assertEquals(SessionLifecycleState.CLOSED, root.lifecycleState());
            assertTrue(model.isClosedForSession());
        }
    }

    @Test
    public void rejectedSecondRootClaimDoesNotCleanUpFirstOwnersModel() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1203L, CLOCK);
                GameSessionRuntime first = new GameSessionRuntime(model)) {
            expectFailure(IllegalStateException.class, () -> new GameSessionRuntime(model));
            assertEquals(SessionLifecycleState.ACTIVE, first.lifecycleState());
            assertFalse(model.isSessionRetired());
            assertFalse(model.isClosedForSession());
            assertTrue(first.isCurrentSessionCareerInformationRestricted());

            first.close();
            assertEquals(SessionLifecycleState.CLOSED, first.lifecycleState());
        }
    }

    @Test
    public void constructorFailureAfterRootSchedulerStartRetiresOnlyItsOwnClaim() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1204L, CLOCK)) {
            model.startAutoPriceFluctuation();
            assertTrue(model.isRunning());
            IllegalStateException injected = new IllegalStateException("injected startup failure");

            IllegalStateException thrown = expectFailure(IllegalStateException.class,
                    () -> new GameSessionRuntime(model,
                            StockMainAction.application.intelligence
                                    .SimulationPublicIntelligenceRetentionPolicy.defaults(),
                            () -> { throw injected; }));

            assertSame(injected, thrown);
            assertTrue(model.isSessionRetired());
            assertTrue(model.isClosedForSession());
            assertFalse(model.isRunning());
            expectFailure(IllegalStateException.class,
                    () -> CareerModelTestAccess.userInvestor(model).getAccount().freezeFunds(1.0));
        }
    }

    @Test
    public void cleanupFailureLeavesRootRetiredAndRepeatedCloseRereportsWithoutRetry()
            throws Exception {
        StockMarketModel model = StockMarketModel.createCareerSession(1205L, CLOCK);
        GameSessionRuntime root = new GameSessionRuntime(model);
        OrderBook delegate = CareerModelTestAccess.orderBook(model);
        CloseFailingOrderBook proxy = new CloseFailingOrderBook(delegate);
        setField(model, "orderBook", proxy);

        IllegalStateException first = expectFailure(IllegalStateException.class, root::close);
        assertEquals("injected order-book cleanup failure", first.getMessage());
        assertEquals(SessionLifecycleState.RETIRED, root.lifecycleState());
        assertTrue(model.isClosedForSession());
        assertEquals(1, proxy.closeCalls.get());
        expectFailure(IllegalStateException.class, model::close);

        IllegalStateException repeated = expectFailure(IllegalStateException.class, root::close);
        assertSame(first, repeated);
        assertEquals(1, proxy.closeCalls.get());
    }

    @Test
    public void legacyCloseFailureKeepsItsExistingRetryBehavior() {
        FailOnceLegacyModel model = new FailOnceLegacyModel();
        try (GameSessionRuntime root = new GameSessionRuntime(model)) {
            expectFailure(IllegalStateException.class, root::close);
            assertEquals(SessionLifecycleState.RETIRED, root.lifecycleState());
            assertFalse(model.isClosedForSession());

            root.close();
            assertEquals(SessionLifecycleState.CLOSED, root.lifecycleState());
            assertTrue(model.isClosedForSession());
            assertEquals(2, model.closeCalls.get());
        }
    }

    private static CareerAccountMutationGate careerGate(StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
        field.setAccessible(true);
        return (CareerAccountMutationGate) field.get(model);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object readField(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static <T extends Throwable> T expectFailure(Class<T> type, ThrowingRunnable action) {
        try {
            action.run();
        } catch (Throwable failure) {
            if (type.isInstance(failure)) return type.cast(failure);
            throw new AssertionError("expected " + type.getSimpleName() + " but got " + failure,
                    failure);
        }
        throw new AssertionError("expected " + type.getSimpleName());
    }

    private static final class CloseFailingOrderBook extends OrderBook {
        private final OrderBook delegate;
        private final AtomicInteger closeCalls = new AtomicInteger();

        private CloseFailingOrderBook(OrderBook delegate) {
            super(null, CLOCK);
            this.delegate = delegate;
        }

        @Override
        public void close() {
            closeCalls.incrementAndGet();
            delegate.close();
            throw new IllegalStateException("injected order-book cleanup failure");
        }
    }

    private static final class FailOnceLegacyModel extends StockMarketModel {
        private final AtomicInteger closeCalls = new AtomicInteger();

        private FailOnceLegacyModel() {
            super(1206L, CLOCK);
        }

        @Override
        public void close() {
            if (closeCalls.incrementAndGet() == 1) {
                throw new IllegalStateException("injected Legacy close failure");
            }
            super.close();
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Throwable;
    }
}
