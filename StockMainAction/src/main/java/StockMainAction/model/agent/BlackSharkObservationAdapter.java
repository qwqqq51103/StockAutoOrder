package StockMainAction.model.agent;

import StockMainAction.model.InstitutionalOpenOrderSnapshot;
import StockMainAction.model.InstitutionalRuntimeInput;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.DerivedMarketObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderStatus;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.ObservationPhase;
import StockMainAction.model.belief.OwnAccountObservation;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.OwnOrderObservation;
import StockMainAction.model.belief.PublicEventObservation;
import StockMainAction.model.belief.PublicMarketObservation;
import StockMainAction.model.belief.PublicOrderBookObservation;
import StockMainAction.model.belief.PublicTradeFlowObservation;
import StockMainAction.model.bot.MarketSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Projects the institutional runtime input into Black Shark's safe
 * observation boundary.  It never exposes owner/order identity or a mutable
 * account/order-book reference.
 */
public final class BlackSharkObservationAdapter {
    private static final int MAX_PUBLIC_LEVELS = 2;
    private static final int MAX_OWN_ORDERS = 32;
    private static final int MAX_OWN_EXECUTIONS = 64;

    private BlackSharkObservationAdapter() { }

    public static ActorObservation from(InstitutionalRuntimeInput input) {
        Objects.requireNonNull(input, "input");
        return from(input, List.of(), input.marketSnapshot().orderBookImbalance());
    }

    public static ActorObservation from(InstitutionalRuntimeInput input, double flowBias) {
        Objects.requireNonNull(input, "input");
        return from(input, List.of(), flowBias);
    }

    public static ActorObservation from(
            InstitutionalRuntimeInput input,
            List<OwnExecutionObservation> ownExecutions,
            double flowBias) {
        Objects.requireNonNull(input, "input");
        MarketSnapshot snapshot = input.marketSnapshot();
        AccountSnapshot account = input.accountSnapshot();
        long tick = input.tick();
        List<OwnOrderObservation.OrderSummary> orders = new ArrayList<>();
        for (InstitutionalOpenOrderSnapshot.OwnedOrder order : input.openOrders().allOrders()) {
            if (orders.size() >= MAX_OWN_ORDERS || order == null) break;
            orders.add(new OwnOrderObservation.OrderSummary(
                    order.side() == StockMainAction.model.core.OrderSide.BUY
                            ? ObservedOrderSide.BUY : ObservedOrderSide.SELL,
                    ObservedOrderType.fromLabel(order.type().name()),
                    finiteNonNegative(order.price()),
                    order.originalVolume(),
                    Math.max(0, order.remainingVolume()),
                    ObservedOrderStatus.fromLabel(order.status().name())));
        }

        List<PublicOrderBookObservation.PriceLevel> levels = new ArrayList<>();
        if (snapshot.bestBid() > 0.0) {
            levels.add(new PublicOrderBookObservation.PriceLevel(
                    ObservedOrderSide.BUY, snapshot.bestBid(), Math.max(0, snapshot.bidVolume())));
        }
        if (snapshot.bestAsk() > 0.0 && levels.size() < MAX_PUBLIC_LEVELS) {
            levels.add(new PublicOrderBookObservation.PriceLevel(
                    ObservedOrderSide.SELL, snapshot.bestAsk(), Math.max(0, snapshot.askVolume())));
        }

        PublicMarketObservation market = new PublicMarketObservation(
                tick, snapshot.price(), snapshot.sma(), snapshot.rsi(), snapshot.volatility(),
                snapshot.trend(), snapshot.macdHistogram(), snapshot.stochasticK(), snapshot.vwap(),
                snapshot.averageVolume(), Math.max(0, snapshot.lastTradeVolume()),
                snapshot.candlePatternScore(), snapshot.candlePatternLabel());
        PublicOrderBookObservation book = new PublicOrderBookObservation(
                tick, finiteNonNegative(snapshot.bestBid()), finiteNonNegative(snapshot.bestAsk()),
                Math.max(0, snapshot.bidVolume()), Math.max(0, snapshot.askVolume()), levels);
        PublicTradeFlowObservation flow = new PublicTradeFlowObservation(
                tick, Math.max(0, snapshot.lastTradeVolume()), clamp(flowBias, -1.0, 1.0));
        OwnAccountObservation ownAccount = new OwnAccountObservation(
                tick, Math.max(0, account.availableCashCents()), Math.max(0, account.frozenCashCents()),
                Math.max(0, account.availableStocks()), Math.max(0, account.frozenStocks()));
        OwnOrderObservation ownOrder = new OwnOrderObservation(tick, orders);
        List<OwnExecutionObservation> boundedExecutions = ownExecutions == null
                ? List.of() : ownExecutions.stream().filter(Objects::nonNull)
                        .limit(MAX_OWN_EXECUTIONS).toList();
        PublicEventObservation event = safeEvent(tick, input.eventEffect());
        DerivedMarketObservation derived = new DerivedMarketObservation(
                tick,
                finiteNonNegative(snapshot.spreadRatio()),
                clamp(snapshot.orderBookImbalance(), -1.0, 1.0));
        return new ActorObservation(
                input.ownerAgentId(), tick, ObservationPhase.PRE_DECISION,
                market, book, flow, ownAccount, ownOrder, boundedExecutions, event, derived);
    }

    private static PublicEventObservation safeEvent(
            long tick, StockMainAction.model.game.MarketEventDefinition.Effect effect) {
        if (effect == null || !effect.active()) {
            return new PublicEventObservation(tick, "", "NONE", false, "");
        }
        String label = bounded(effect.label(), 80);
        return new PublicEventObservation(
                tick, label, "INSTITUTIONAL_PUBLIC_EVENT", true, "delivered-public-label");
    }

    private static String bounded(String value, int max) {
        String normalized = value == null ? "" : value.strip();
        return normalized.length() <= max ? normalized : normalized.substring(0, max);
    }

    private static double finiteNonNegative(double value) {
        return Double.isFinite(value) ? Math.max(0.0, value) : 0.0;
    }

    private static double clamp(double value, double low, double high) {
        return Double.isFinite(value) ? Math.max(low, Math.min(high, value)) : 0.0;
    }
}
