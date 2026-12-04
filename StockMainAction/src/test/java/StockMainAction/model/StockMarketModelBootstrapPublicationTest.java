package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.core.OrderSequenceState;
import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class StockMarketModelBootstrapPublicationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-05T00:00:00Z"), ZoneOffset.UTC);
    private static final ThreadLocal<LifecycleDispatchCounters> LIFECYCLE_DISPATCH_COUNTERS =
            new ThreadLocal<>();

    @Test
    public void initializationFailureRethrowsOriginalFailureAfterPartialActorConstruction() {
        IllegalStateException failure = new IllegalStateException("injected second RNG draw failure");
        CountingRandom random = new CountingRandom(2, failure);

        try {
            new StockMarketModel(random, CLOCK);
            fail("constructor must not return a partially initialized model");
        } catch (IllegalStateException actual) {
            assertSame(failure, actual);
        }
        assertEquals(2, random.callCount());
    }

    @Test
    public void constructorFailureCleanupDoesNotDispatchOverridableLifecycleMethods() {
        IllegalStateException failure = new IllegalStateException("injected second RNG draw failure");
        CountingRandom random = new CountingRandom(2, failure);
        LifecycleDispatchCounters counters = new LifecycleDispatchCounters();

        LIFECYCLE_DISPATCH_COUNTERS.set(counters);
        try {
            new LifecycleOverrideModel(random, CLOCK);
            fail("constructor must propagate its initialization failure");
        } catch (IllegalStateException actual) {
            assertSame(failure, actual);
        } finally {
            LIFECYCLE_DISPATCH_COUNTERS.remove();
        }

        assertEquals(0, counters.closeCalls.get());
        assertEquals(0, counters.stopCalls.get());
    }

    @Test
    public void repeatedPublicInitializationFailsBeforeChangingModelOrRng() {
        CountingRandom random = new CountingRandom(-1, null);
        try (StockMarketModel model = new StockMarketModel(random, CLOCK)) {
            int drawsBefore = random.callCount();
            var orderBookBefore = model.getOrderBook();
            var stockBefore = model.getStock();
            var makerBefore = model.getMarketMakers().get(0);
            var retailBefore = model.getRetailInvestors().get(0);
            var institutionalBefore = model.getInstitutionalInvestors().get(0);
            var noiseBefore = model.getNoiseTraders().get(0);
            var personalBefore = model.getUserInvestor();
            var blackSharkBefore = model.getBlackSharkRuntimeForVerification();
            var yongshengBefore = model.getYongshengRuntimeForVerification();
            var kevinBefore = model.getKevinGoalCoordinator().orElseThrow();
            var laoWangBefore = model.getLaoWangRuntime();
            var eventEngineBefore = model.getMarketEvents();

            try {
                model.initializeSimulation();
                fail("constructor-owned initialization must not be repeatable");
            } catch (IllegalStateException expected) {
                // The legacy method signature remains, but reinitialization is rejected.
            }

            assertEquals(drawsBefore, random.callCount());
            assertSame(orderBookBefore, model.getOrderBook());
            assertSame(stockBefore, model.getStock());
            assertSame(makerBefore, model.getMarketMakers().get(0));
            assertSame(retailBefore, model.getRetailInvestors().get(0));
            assertSame(institutionalBefore, model.getInstitutionalInvestors().get(0));
            assertSame(noiseBefore, model.getNoiseTraders().get(0));
            assertSame(personalBefore, model.getUserInvestor());
            assertSame(blackSharkBefore, model.getBlackSharkRuntimeForVerification());
            assertSame(yongshengBefore, model.getYongshengRuntimeForVerification());
            assertSame(kevinBefore, model.getKevinGoalCoordinator().orElseThrow());
            assertSame(laoWangBefore, model.getLaoWangRuntime());
            assertSame(eventEngineBefore, model.getMarketEvents());
        }
    }

    @Test
    public void everyModelOwnedAccountFacadeIsGuardedBeforeActorPublication() {
        try (StockMarketModel model = new StockMarketModel(20261105L, CLOCK)) {
            List<UserAccount> accounts = new ArrayList<>();
            accounts.add(model.getMainForce().getAccount());
            accounts.add(model.getUserInvestor().getAccount());
            model.getMarketMakers().forEach(actor -> accounts.add(actor.getAccount()));
            model.getRetailInvestors().forEach(actor -> accounts.add(actor.getAccount()));
            model.getInstitutionalInvestors().forEach(actor -> accounts.add(actor.getAccount()));
            model.getNoiseTraders().forEach(actor -> accounts.add(actor.getAccount()));

            for (UserAccount account : accounts) {
                var stateBefore = account.snapshot();
                var auditBefore = account.auditTrail();
                try {
                    account.restoreState(stateBefore, auditBefore);
                    fail("model-owned account restore must require the owner lifecycle lock");
                } catch (IllegalStateException expected) {
                    assertEquals(stateBefore, account.snapshot());
                    assertEquals(auditBefore, account.auditTrail());
                }
            }
        }
    }

    @Test
    public void restoreGuardIsFinalAndProtectsAccountAndOrderBookEntryPoints() throws Exception {
        assertTrue(Modifier.isFinal(StockMarketModel.class
                .getMethod("assertRestoreMutationAllowed").getModifiers()));

        try (StockMarketModel model = new ClockOverrideModel(CLOCK)) {
            UserAccount account = model.getUserInvestor().getAccount();
            var accountState = account.snapshot();
            var accountAudit = account.auditTrail();
            try {
                account.restoreState(accountState, accountAudit);
                fail("a subclass-owned model must retain its account owner guard");
            } catch (IllegalStateException expected) {
                assertEquals(accountState, account.snapshot());
                assertEquals(accountAudit, account.auditTrail());
            }

            OrderSequenceState sequenceBefore = model.getOrderBook().captureOrderSequenceState();
            try {
                model.getOrderBook().restoreOrderSequenceState(sequenceBefore);
                fail("a subclass-owned model must retain its OrderBook owner guard");
            } catch (IllegalStateException expected) {
                assertEquals(sequenceBefore, model.getOrderBook().captureOrderSequenceState());
            }
        }
    }

    private static final class CountingRandom extends Random {
        private static final long serialVersionUID = 1L;

        private final int failOnCall;
        private final RuntimeException failure;
        private int calls;

        private CountingRandom(int failOnCall, RuntimeException failure) {
            this.failOnCall = failOnCall;
            this.failure = failure;
        }

        @Override
        public long nextLong() {
            calls++;
            if (calls == failOnCall) throw failure;
            return 9000L + calls;
        }

        private int callCount() {
            return calls;
        }
    }

    private static final class LifecycleOverrideModel extends StockMarketModel {
        private LifecycleOverrideModel(Random random, Clock clock) {
            super(random, clock);
        }

        @Override
        public void close() {
            LIFECYCLE_DISPATCH_COUNTERS.get().closeCalls.incrementAndGet();
            super.close();
        }

        @Override
        public void stopAutoPriceFluctuation() {
            LIFECYCLE_DISPATCH_COUNTERS.get().stopCalls.incrementAndGet();
            super.stopAutoPriceFluctuation();
        }
    }

    private static final class ClockOverrideModel extends StockMarketModel {
        private ClockOverrideModel(Clock clock) {
            super(20261105L, clock);
        }

        @Override
        public long getClockMillisForSnapshot() {
            return super.getClockMillisForSnapshot();
        }
    }

    private static final class LifecycleDispatchCounters {
        private final AtomicInteger closeCalls = new AtomicInteger();
        private final AtomicInteger stopCalls = new AtomicInteger();
    }
}
