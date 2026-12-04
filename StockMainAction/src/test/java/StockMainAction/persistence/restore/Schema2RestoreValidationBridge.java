package StockMainAction.persistence.restore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

import StockMainAction.model.DetachedSchema2RecaptureVerifier;
import StockMainAction.model.MarketBehavior;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.strategy.OrderAgeTracker;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.lang.reflect.Field;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.concurrent.atomic.AtomicBoolean;

/** Test-source bridge to the exact production detached schema-2 restore core. */
public final class Schema2RestoreValidationBridge {
    private Schema2RestoreValidationBridge() { }

    public static DetachedRestoredGameSession restore(GameSessionSnapshot snapshot, Clock clock) {
        if (snapshot.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            throw new IllegalArgumentException("schema 2 snapshot is required");
        }
        return GameSessionSnapshotRestoreService.restoreForValidationOnly(snapshot, clock);
    }

    public static void validateDtoBeforeModel(GameSessionSnapshot snapshot) {
        GameSessionSnapshotPreValidator.validateForValidationOnly(snapshot);
    }

    public static void assertExactActorState(DetachedRestoredGameSession detached,
            GameSessionSnapshot source) {
        assertEquals(source.laoWangDepthV2Continuation().state(),
                modelForTest(detached).captureLaoWangExactContinuationState());
    }

    public static void assertDifferentModel(DetachedRestoredGameSession detached,
            StockMarketModel source) {
        assertNotSame(source, modelForTest(detached));
    }

    /** Executes a real one-share match, runs the settlement hook, and captures the detached cut. */
    public static GameSessionSnapshot fillLaoWangBuyAgainstMarketMaker(
            DetachedRestoredGameSession detached) {
        StockMarketModel model = modelForTest(detached);
        RetailInvestorAI laoWang = model.getRetailInvestors().stream()
                .filter(value -> LaoWangRuntime.LEGACY_TRADER_ID.equals(value.getTraderID()))
                .findFirst().orElseThrow();
        MarketBehavior marketMaker = model.getMarketMakers().get(0);
        double price = model.getStock().getPrice();
        Order buy = model.getOrderBook().createLimitOrder(OrderSide.BUY, price, 1, laoWang);
        Order sell = model.getOrderBook().createLimitOrder(OrderSide.SELL, price, 1, marketMaker);
        if (!model.getOrderBook().submitBuyOrderResult(buy, price).accepted()
                || !model.getOrderBook().submitSellOrderResult(sell, price).accepted()) {
            throw new AssertionError("fixture orders were not accepted");
        }
        model.getOrderBook().processOrders(model.getStock());
        if (buy.getStatus() != OrderStatus.FILLED || sell.getStatus() != OrderStatus.FILLED) {
            throw new AssertionError("fixture orders did not execute a real fill");
        }
        model.getLaoWangRuntime().onAfterSettlement(model.getTimeStep(), price, List.of());
        return StockMainAction.model.Schema2SnapshotValidationBridge.capture(model);
    }

    public static void verifyRecapture(DetachedRestoredGameSession detached,
            GameSessionSnapshot source) {
        DetachedSchema2RecaptureVerifier.verify(modelForTest(detached), source);
    }

    public static Map<String, Long> captureRetailOrderAges(
            DetachedRestoredGameSession detached, long nowMillis) {
        return retailOwner(modelForTest(detached), null).captureOrderAgesForSnapshot(nowMillis);
    }

    public static Map<String, Long> captureRetailOrderPlacementTicks(
            DetachedRestoredGameSession detached) {
        return retailOwner(modelForTest(detached), null).captureBotOrderTicksForSnapshot();
    }

    public static boolean isRetailOrderOlderThan(
            DetachedRestoredGameSession detached, String orderId, long maximumAgeMillis) {
        StockMarketModel model = modelForTest(detached);
        RetailInvestorAI retail = retailOwner(model, orderId);
        try {
            Field field = RetailInvestorAI.class.getDeclaredField("orderAges");
            field.setAccessible(true);
            return ((OrderAgeTracker) field.get(retail)).isOlderThan(orderId, maximumAgeMillis);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("test could not inspect restored retail order ages", exception);
        }
    }

    public static boolean manageRetailOrder(DetachedRestoredGameSession detached,
            String orderId, int tick, int lifetime) {
        StockMarketModel model = modelForTest(detached);
        Order active = Stream.concat(model.getOrderBook().getBuyOrders().stream(),
                model.getOrderBook().getSellOrders().stream())
                .filter(order -> orderId.equals(order.getId())).findFirst().orElseThrow();
        if (!(active.getTrader() instanceof RetailInvestorAI retail)) {
            throw new AssertionError("restored alias order is not owned by a retail actor");
        }
        try {
            Field field = RetailInvestorAI.class.getDeclaredField("orderBook");
            field.setAccessible(true);
            if (field.get(retail) != model.getOrderBook()) {
                throw new AssertionError("restored retail actor is not bound to the restored order book");
            }
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("test could not inspect restored retail order-book binding", exception);
        }
        retail.maintainBotOrders(tick, lifetime);
        return Stream.concat(model.getOrderBook().getBuyOrders().stream(),
                model.getOrderBook().getSellOrders().stream())
                .anyMatch(order -> orderId.equals(order.getId()));
    }

    public static void requestModeForTest(DetachedRestoredGameSession detached,
            BeliefRuntimeMode mode) {
        modelForTest(detached).setLaoWangBeliefRuntimeMode(mode);
    }

    public static void applyBeliefModeAtTickForTest(
            DetachedRestoredGameSession detached, long tick) {
        modelForTest(detached).getLaoWangRuntime().applyBeliefModeAtTick(tick);
    }

    public static boolean modelClosedForTest(DetachedRestoredGameSession detached) {
        return modelForTest(detached).isClosedForSession();
    }

    public static long modelClockMillisForTest(DetachedRestoredGameSession detached) {
        return modelForTest(detached).getClockMillisForSnapshot();
    }

    public static boolean validationClockReleasedForTest(DetachedRestoredGameSession detached) {
        try {
            Field leaseField = DetachedRestoredGameSession.class.getDeclaredField("validationClock");
            leaseField.setAccessible(true);
            Object lease = leaseField.get(detached);
            Field releasedField = lease.getClass().getDeclaredField("released");
            releasedField.setAccessible(true);
            return ((AtomicBoolean) releasedField.get(lease)).get();
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("test could not inspect schema-2 clock lease", exception);
        }
    }

    private static StockMarketModel modelForTest(DetachedRestoredGameSession detached) {
        try {
            Field field = DetachedRestoredGameSession.class.getDeclaredField("model");
            field.setAccessible(true);
            return (StockMarketModel) field.get(detached);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("test could not inspect schema-2 detached owner", exception);
        }
    }

    private static RetailInvestorAI retailOwner(StockMarketModel model, String orderId) {
        if (orderId != null) {
            for (Order order : model.getOrderBook().getBuyOrders()) {
                if (orderId.equals(order.getId()) && order.getTrader() instanceof RetailInvestorAI retail) {
                    return retail;
                }
            }
            for (Order order : model.getOrderBook().getSellOrders()) {
                if (orderId.equals(order.getId()) && order.getTrader() instanceof RetailInvestorAI retail) {
                    return retail;
                }
            }
        }
        return model.getRetailInvestors().get(0);
    }
}
