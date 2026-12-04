package StockMainAction.model;

import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.game.GameMode;
import StockMainAction.model.core.Stock;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.user.CareerAccountMutationGate;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.Test;

public class StockMarketModelCareerMutationAdmissionTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerConfigurationSettersRejectPendingCheckpointWithoutMutation() throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(1201L, CLOCK)) {
            CareerAccountMutationGate gate = careerGate(career);
            StockMarketModel.NoiseAdaptiveConfig originalAdaptive =
                    CareerModelTestAccess.noiseAdaptiveConfig(career);
            NoiseTradingConfig originalNoise = CareerModelTestAccess.noiseTradingConfig(career);
            StockMarketModel.RetailStrategyConfig originalRetail =
                    CareerModelTestAccess.retailStrategyConfig(career);
            BlackSharkRuntimeMode originalBlackShark =
                    CareerModelTestAccess.blackSharkRuntimeMode(career);

            CareerAccountMutationGate.CheckpointToken token;
            try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
                token = lease.beginCheckpointPending();
            }
            try {
                expectFailure(IllegalStateException.class,
                        () -> career.setNoiseAdaptiveConfig(
                                StockMarketModel.NoiseAdaptiveConfig.defaults()));
                expectFailure(IllegalStateException.class,
                        () -> career.setNoiseTradingConfig(
                                NoiseTradingConfig.defaults()));
                expectFailure(IllegalStateException.class,
                        () -> career.setRetailStrategyConfig(
                                StockMarketModel.RetailStrategyConfig.defaults()));
                expectFailure(IllegalStateException.class,
                        () -> career.setBlackSharkRuntimeMode(
                                BlackSharkRuntimeMode.CANDIDATE));

                assertSame(originalAdaptive, CareerModelTestAccess.noiseAdaptiveConfig(career));
                assertSame(originalNoise, CareerModelTestAccess.noiseTradingConfig(career));
                assertSame(originalRetail, CareerModelTestAccess.retailStrategyConfig(career));
                assertEquals(originalBlackShark,
                        CareerModelTestAccess.blackSharkRuntimeMode(career));
            } finally {
                gate.completeCheckpoint(token);
            }
        }
    }

    @Test
    public void legacyModelConfigurationRemainsAvailable() {
        try (StockMarketModel legacy = StockMarketModel.createProductionSession(
                1202L, CLOCK, GameMode.BEGINNER)) {
            legacy.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);
            assertEquals(BlackSharkRuntimeMode.CANDIDATE,
                    legacy.getBlackSharkRuntimeMode());
        }
    }

    @Test
    public void careerDirectStockAndAnalyzerWritesRejectWithoutMutation() {
        try (StockMarketModel career = StockMarketModel.createCareerSession(1207L, CLOCK)) {
            Stock stock = CareerModelTestAccess.stock(career);
            MarketAnalyzer analyzer = CareerModelTestAccess.marketAnalyzer(career);
            StockMainAction.model.core.StockSnapshot stockBefore = stock.snapshot();
            MarketAnalyzer.State analyzerBefore = analyzer.captureState();

            expectFailure(IllegalStateException.class,
                    () -> stock.setPrice(stockBefore.price() + 1.0));
            expectFailure(IllegalStateException.class,
                    () -> stock.setVolume(stockBefore.volume() + 1));
            expectFailure(IllegalStateException.class,
                    () -> analyzer.addPrice(stockBefore.price() + 1.0));
            expectFailure(IllegalStateException.class,
                    () -> analyzer.addTransaction(stockBefore.price() + 1.0, 1));

            assertEquals(stockBefore, stock.snapshot());
            assertEquals(analyzerBefore, analyzer.captureState());
        }
    }

    @Test
    public void careerStockAndAnalyzerRejectLockedWritesWithoutAdmissionReceipt() throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(1209L, CLOCK)) {
            Stock stock = CareerModelTestAccess.stock(career);
            MarketAnalyzer analyzer = CareerModelTestAccess.marketAnalyzer(career);
            var stockBefore = stock.snapshot();
            var analyzerBefore = analyzer.captureState();
            Object lifecycleLock = objectField(career, "simulationLifecycleLock");
            ReentrantLock orderBookLock =
                    (ReentrantLock) objectField(career, "orderBookLock");
            ReentrantLock engineLock =
                    (ReentrantLock) objectField(CareerModelTestAccess.orderBook(career), "engineLock");

            synchronized (lifecycleLock) {
                orderBookLock.lock();
                engineLock.lock();
                try {
                    IllegalStateException failure = expectFailure(IllegalStateException.class,
                            () -> stock.setPrice(stockBefore.price() + 1.0));
                    assertEquals("Career OrderBook mutation is not admitted in this phase",
                            failure.getMessage());
                } finally {
                    engineLock.unlock();
                    orderBookLock.unlock();
                }
            }
            synchronized (lifecycleLock) {
                IllegalStateException failure = expectFailure(IllegalStateException.class,
                        () -> analyzer.addTransaction(stockBefore.price() + 1.0, 1));
                assertEquals("Career OrderBook mutation is not admitted in this phase",
                        failure.getMessage());
            }

            assertEquals(stockBefore, stock.snapshot());
            assertEquals(analyzerBefore, analyzer.captureState());
        }
    }

    @Test
    public void legacyStockAndAnalyzerWritesRemainAvailable() {
        try (StockMarketModel legacy = StockMainAction.model.StockMarketModel.createProductionSession(
                1208L, CLOCK, GameMode.BEGINNER)) {
            Stock stock = legacy.getStock();
            MarketAnalyzer analyzer = legacy.getMarketAnalyzer();
            StockMainAction.model.core.StockSnapshot stockBefore = stock.snapshot();
            MarketAnalyzer.State analyzerBefore = analyzer.captureState();
            double nextPrice = stockBefore.price() + 1.0;

            stock.setPrice(nextPrice);
            stock.setVolume(stockBefore.volume() + 1);
            analyzer.addPrice(nextPrice);

            assertEquals(nextPrice, stock.getPrice(), 0.0);
            assertEquals(stockBefore.volume() + 1, stock.getVolume());
            MarketAnalyzer.State afterPrice = analyzer.captureState();
            assertEquals(nextPrice,
                    afterPrice.recentPriceData().get(afterPrice.recentPriceData().size() - 1), 0.0);

            double transactionPrice = nextPrice + 2.0;
            analyzer.addTransaction(transactionPrice, 3);
            MarketAnalyzer.State afterTransaction = analyzer.captureState();
            assertEquals(transactionPrice,
                    afterTransaction.recentTransactionPrices().get(
                            afterTransaction.recentTransactionPrices().size() - 1), 0.0);
            assertEquals(3, afterTransaction.recentVolumes().get(
                    afterTransaction.recentVolumes().size() - 1).intValue());
        }
    }

    @Test
    public void careerTickAndTradingDayCommandsRejectPendingCheckpoint() throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(1203L, CLOCK)) {
            assertTrue(career.openCareerMarket());
            int tickBeforeCheckpoint = career.getTimeStep();
            StockMainAction.model.game.CareerSimulationSpeed speedBeforeCheckpoint =
                    career.getCareerSimulationSpeed();
            CareerAccountMutationGate gate = careerGate(career);
            CareerAccountMutationGate.CheckpointToken token;
            try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
                token = lease.beginCheckpointPending();
            }
            try {
                expectFailure(IllegalStateException.class, career::runSimulationTick);
                expectFailure(IllegalStateException.class, career::openCareerMarket);
                expectFailure(IllegalStateException.class,
                        () -> career.setCareerSimulationSpeed(
                                StockMainAction.model.game.CareerSimulationSpeed.FAST));
                assertEquals(tickBeforeCheckpoint, career.getTimeStep());
                assertEquals(speedBeforeCheckpoint, career.getCareerSimulationSpeed());
                assertEquals(StockMainAction.model.game.CareerTradingPhase.OPEN,
                        career.getCareerTradingDaySnapshot().phase());
            } finally {
                gate.completeCheckpoint(token);
            }
        }
    }

    @Test
    public void careerOrderCommandsRejectPendingCheckpointBeforeChangingBookOrAccount()
            throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(1206L, CLOCK)) {
            assertTrue(career.openCareerMarket());
            double restingPrice = CareerModelTestAccess.stock(career).getPrice() * 0.5;
            var existing = career.executeLimitBuyResult(1, restingPrice);
            assertTrue(existing.accepted());

            var accountBefore = CareerModelTestAccess.userInvestor(career).getAccount().snapshot();
            var sequenceBefore = CareerModelTestAccess.orderBook(career).captureOrderSequenceState();
            int buyOrdersBefore = CareerModelTestAccess.orderBook(career).getBuyOrders().size();
            long receiptSequenceBefore = longField(career, "careerNextAdmissionReceiptId");
            CareerAccountMutationGate gate = careerGate(career);
            CareerAccountMutationGate.CheckpointToken token;
            try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
                token = lease.beginCheckpointPending();
            }
            try {
                expectFailure(IllegalStateException.class,
                        () -> career.executeLimitBuyResult(1, restingPrice));
                expectFailure(IllegalStateException.class,
                        () -> career.cancelPersonalOrder(existing.orderId()));
                assertEquals(accountBefore,
                        CareerModelTestAccess.userInvestor(career).getAccount().snapshot());
                assertEquals(sequenceBefore, CareerModelTestAccess.orderBook(career).captureOrderSequenceState());
                assertEquals(buyOrdersBefore, CareerModelTestAccess.orderBook(career).getBuyOrders().size());
                assertEquals(receiptSequenceBefore,
                        longField(career, "careerNextAdmissionReceiptId"));
            } finally {
                gate.completeCheckpoint(token);
            }
            assertTrue(career.cancelPersonalOrder(existing.orderId()));
        }
    }

    private static CareerAccountMutationGate careerGate(StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
        field.setAccessible(true);
        return (CareerAccountMutationGate) field.get(model);
    }

    private static long longField(StockMarketModel model, String name) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getLong(model);
    }

    private static Object objectField(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static <T extends Throwable> T expectFailure(Class<T> expected, Runnable action) {
        try {
            action.run();
        } catch (Throwable failure) {
            if (expected.isInstance(failure)) return expected.cast(failure);
            throw new AssertionError(
                    "expected " + expected.getSimpleName() + " but got " + failure, failure);
        }
        throw new AssertionError("expected " + expected.getSimpleName());
    }
}
