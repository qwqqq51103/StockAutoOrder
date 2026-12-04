package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/** Phase2D.3 proof that Goal Shadow does not change the actual production path. */
public class BlackSharkGoalShadowParityTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void observeOnlyAndGoalShadowHaveExactActualParityForTheLegacyRoute() {
        try (StockMarketModel observeOnly = new StockMarketModel(42L, CLOCK);
                StockMarketModel shadow = new StockMarketModel(42L, CLOCK)) {
            observeOnly.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
            shadow.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);

            for (int tick = 0; tick < 1_500; tick++) {
                observeOnly.runSimulationTick();
                shadow.runSimulationTick();
                assertEquals("actual market/account/order drift at tick " + tick,
                        fingerprint(observeOnly), fingerprint(shadow));
                assertEquals("Belief input drift at tick " + tick,
                        observeOnly.getBlackSharkBeliefDiagnostics().currentView().fingerprint(),
                        shadow.getBlackSharkBeliefDiagnostics().currentView().fingerprint());
                assertEquals("actual Black Shark source drift at tick " + tick,
                        institutionalTraceFingerprint(observeOnly),
                        institutionalTraceFingerprint(shadow));
            }

            assertEquals(1_500L, shadow.getBlackSharkBeliefDiagnostics().updateCount());
            assertEquals(1_500L, shadow.getBlackSharkGoalShadowDiagnostics().evaluationCount());
            assertEquals(0L, shadow.getBlackSharkGoalShadowDiagnostics()
                    .duplicateShadowGoalEvaluationCount());
            assertEquals(BlackSharkRuntimeMode.LEGACY, shadow.getBlackSharkRuntimeMode());
            assertTrue(shadow.getBlackSharkGoalShadowDiagnostics().boundedState());
        }
    }

    @Test
    public void blackSharkGoalShadowIsNotProjectedIntoFormalTraderSnapshots() {
        try (StockMarketModel model = new StockMarketModel(1_001L, CLOCK)) {
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
            model.runSimulationTick();
            assertTrue(model.getTraderSnapshots().stream()
                    .noneMatch(snapshot -> snapshot.extra.contains("Belief")
                            || snapshot.extra.contains("Goal")));
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_SHADOW,
                    model.getBlackSharkBeliefRuntimeMode());
        }
    }

    private static String institutionalTraceFingerprint(StockMarketModel model) {
        InstitutionalTraderAI actor = model.getInstitutionalInvestors().get(0);
        InstitutionalTraderAI.RuntimeTrace trace = actor.runtimeTrace();
        return String.valueOf(trace.tick()) + '|'
                + cadenceFingerprint(trace.cadenceGate()) + '|'
                + String.valueOf(trace.decision()) + '|'
                + intentFingerprint(trace.intent()) + '|'
                + executionFingerprint(trace.executionResult()) + '|'
                + trace.sourceEvaluated();
    }

    private static String cadenceFingerprint(InstitutionalLegacyCadenceAdapter.Gate gate) {
        if (gate == null) return "";
        return gate.sourceAllowed() + ":" + gate.reasonCode() + ":"
                + gate.cooldownBefore() + ":" + gate.cooldownAfterEntry() + ":"
                + gate.cancellationGateOpened() + ":" + gate.cancelledOrderCount() + ":"
                + gate.cancellationAttempts().stream()
                        .map(attempt -> attempt.side() + ":" + attempt.orderType() + ":"
                                + attempt.ageTicks() + ":"
                                + Double.doubleToLongBits(attempt.priceDistance()) + ":"
                                + attempt.eligible() + ":" + attempt.cancelResult() + ":"
                                + attempt.remainingVolume())
                        .collect(Collectors.joining(",")) + ":"
                + ownedOrdersFingerprint(gate.ownedOrdersAfterMaintenance());
    }

    private static String ownedOrdersFingerprint(InstitutionalOpenOrderSnapshot snapshot) {
        if (snapshot == null) return "";
        return snapshot.allOrders().stream()
                .map(order -> order.side() + ":" + order.type() + ":" + order.status() + ":"
                        + Double.doubleToLongBits(order.price()) + ":" + order.originalVolume()
                        + ":" + order.remainingVolume())
                .collect(Collectors.joining(","));
    }

    private static String intentFingerprint(OrderIntent intent) {
        return intent == null ? "" : intent.side() + ":" + intent.type() + ":"
                + intent.quantity() + ":" + Double.doubleToLongBits(intent.price())
                + ":" + intent.reason();
    }

    private static String executionFingerprint(StrategyExecutionResult result) {
        if (result == null) return "";
        String submission = result.submission() == null ? "" : result.submission().accepted()
                + ":" + result.submission().failureReason();
        String execution = result.execution() == null ? "" : result.execution().requestedVolume()
                + ":" + result.execution().filledVolume() + ":"
                + Double.doubleToLongBits(result.execution().averagePrice()) + ":"
                + Double.doubleToLongBits(result.execution().totalValue()) + ":"
                + result.execution().failureReason();
        return result.accepted() + ":" + submission + ":" + execution + ":"
                + result.failureReason();
    }

    private static String fingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder();
        value.append(model.getTimeStep()).append('|')
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.calculateMarketInventory()).append('|')
                .append(model.getTransactionHistory().size()).append('|');
        value.append(model.getTraderSnapshots().stream()
                .map(BlackSharkGoalShadowParityTest::snapshotFingerprint)
                .collect(Collectors.joining(";"))).append('|');
        value.append(orders(model.getOrderBook().getBuyOrders())).append('|')
                .append(orders(model.getOrderBook().getSellOrders())).append('|')
                .append(model.getTransactionHistory().stream()
                        .map(BlackSharkGoalShadowParityTest::transactionFingerprint)
                        .collect(Collectors.joining(";")));
        return value.toString();
    }

    private static String snapshotFingerprint(StockMarketModel.TraderSnapshot snapshot) {
        return snapshot.traderType + ':' + snapshot.agentId + ':'
                + Double.doubleToLongBits(snapshot.availableFunds) + ':'
                + Double.doubleToLongBits(snapshot.frozenFunds) + ':'
                + snapshot.availableStocks + ':' + snapshot.frozenStocks + ':'
                + Double.doubleToLongBits(snapshot.totalAssets) + ':'
                + snapshot.extra;
    }

    private static String orders(List<Order> values) {
        return values.stream()
                .map(order -> order.getTrader().getTraderType() + ':' + order.getSide() + ':'
                        + order.getOrderType() + ':'
                        + Double.doubleToLongBits(order.getPrice()) + ':'
                        + order.getOriginalVolume() + ':' + order.getVolume() + ':'
                        + order.getStatus())
                .collect(Collectors.joining(","));
    }

    private static String transactionFingerprint(Transaction transaction) {
        return String.valueOf(transaction.getTransactionType()) + ':'
                + Double.doubleToLongBits(transaction.getPrice()) + ':'
                + transaction.getVolume() + ':' + transaction.getActualVolume() + ':'
                + Double.doubleToLongBits(transaction.getAveragePrice()) + ':'
                + transaction.getBuyerName() + ':' + transaction.getSellerName();
    }
}
