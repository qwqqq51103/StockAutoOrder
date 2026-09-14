package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.DerivedMarketObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderStatus;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.ObservationPhase;
import StockMainAction.model.belief.OwnAccountObservation;
import StockMainAction.model.belief.OwnOrderObservation;
import StockMainAction.model.belief.PublicEventObservation;
import StockMainAction.model.belief.PublicMarketObservation;
import StockMainAction.model.belief.PublicOrderBookObservation;
import StockMainAction.model.belief.PublicTradeFlowObservation;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Trader;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Converts existing execution snapshots into a safe typed observation. This
 * adapter is the only Phase2C.2 bridge that reads legacy Order/Account objects.
 */
public final class ActorObservationAdapter {
    private ActorObservationAdapter() { }

    public static ActorObservation fromRetailSnapshot(
            String actorId,
            MarketSnapshot snapshot,
            AccountSnapshot account,
            Collection<Order> candidateOwnOrders,
            Trader owner,
            MarketEventDefinition.Effect eventEffect,
            ObservationPhase phase) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(owner, "owner");
        long tick = snapshot.tick();
        List<OwnOrderObservation.OrderSummary> orders = new ArrayList<>();
        if (candidateOwnOrders != null) {
            for (Order order : candidateOwnOrders) {
                if (order == null || order.getTrader() != owner) continue;
                orders.add(new OwnOrderObservation.OrderSummary(
                        order.getSide() == StockMainAction.model.core.OrderSide.BUY
                                ? ObservedOrderSide.BUY : ObservedOrderSide.SELL,
                        ObservedOrderType.valueOf(order.getOrderType().name()),
                        order.getPrice(), order.getOriginalVolume(), order.getVolume(),
                        ObservedOrderStatus.valueOf(order.getStatus().name())));
            }
        }
        PublicMarketObservation publicMarket = new PublicMarketObservation(
                tick, snapshot.price(), snapshot.sma(), snapshot.rsi(), snapshot.volatility(),
                snapshot.trend(), snapshot.macdHistogram(), snapshot.stochasticK(), snapshot.vwap(),
                snapshot.averageVolume(), snapshot.lastTradeVolume(), snapshot.candlePatternScore(),
                snapshot.candlePatternLabel());
        List<PublicOrderBookObservation.PriceLevel> levels = new ArrayList<>();
        if (snapshot.bestBid() > 0.0) {
            levels.add(new PublicOrderBookObservation.PriceLevel(
                    ObservedOrderSide.BUY, snapshot.bestBid(), snapshot.bidVolume()));
        }
        if (snapshot.bestAsk() > 0.0) {
            levels.add(new PublicOrderBookObservation.PriceLevel(
                    ObservedOrderSide.SELL, snapshot.bestAsk(), snapshot.askVolume()));
        }
        PublicOrderBookObservation publicBook = new PublicOrderBookObservation(
                tick, snapshot.bestBid(), snapshot.bestAsk(), snapshot.bidVolume(),
                snapshot.askVolume(), levels);
        PublicTradeFlowObservation flow = new PublicTradeFlowObservation(
                tick, Math.max(0, snapshot.lastTradeVolume()), 0.0);
        OwnAccountObservation ownAccount = new OwnAccountObservation(
                tick, account.availableCashCents(), account.frozenCashCents(),
                account.availableStocks(), account.frozenStocks());
        OwnOrderObservation ownOrder = new OwnOrderObservation(tick, orders);
        PublicEventObservation publicEvent = safeEvent(tick, eventEffect);
        double spreadRatio = snapshot.spreadRatio();
        DerivedMarketObservation derived = new DerivedMarketObservation(
                tick, Double.isFinite(spreadRatio) ? Math.max(0.0, spreadRatio) : 0.0,
                clamp(snapshot.orderBookImbalance(), -1.0, 1.0));
        return new ActorObservation(actorId, tick, phase, publicMarket, publicBook, flow,
                ownAccount, ownOrder, List.of(), publicEvent, derived);
    }

    public static ActorObservation fromRetailSnapshot(
            String actorId,
            MarketSnapshot snapshot,
            AccountSnapshot account,
            Collection<Order> candidateOwnOrders,
            Trader owner,
            MarketEventDefinition.Effect eventEffect) {
        return fromRetailSnapshot(actorId, snapshot, account, candidateOwnOrders, owner,
                eventEffect, ObservationPhase.PRE_DECISION);
    }

    private static PublicEventObservation safeEvent(long tick, MarketEventDefinition.Effect effect) {
        if (effect == null || !effect.active()) {
            return new PublicEventObservation(tick, "", "NONE", false, "");
        }
        String label = bounded(effect.label(), 80);
        return new PublicEventObservation(tick, label, "RETAIL_PUBLIC_EVENT", true,
                "delivered-public-label");
    }

    private static String bounded(String value, int max) {
        String normalized = value == null ? "" : value.strip();
        return normalized.length() <= max ? normalized : normalized.substring(0, max);
    }

    private static double clamp(double value, double low, double high) {
        return Double.isFinite(value) ? Math.max(low, Math.min(high, value)) : 0.0;
    }
}
