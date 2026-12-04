package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.BlackSharkBeliefVocabulary;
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
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.List;

/** Shared deterministic fixtures for the Phase2D.2 Black Shark tests. */
public final class BlackSharkBeliefTestSupport {
    public static final String ACTOR_ID = "actor.black_shark_capital";

    private BlackSharkBeliefTestSupport() { }

    public enum MarketShape {
        POSITIVE,
        NEGATIVE,
        NEUTRAL,
        TREND_ONLY
    }

    public static ActorObservation observation(long tick, MarketShape shape, int stocks) {
        return observation(ACTOR_ID, tick, shape, stocks, List.of(), List.of());
    }

    public static ActorObservation observation(
            long tick, MarketShape shape, int stocks,
            List<OwnOrderObservation.OrderSummary> orders,
            List<OwnExecutionObservation> executions) {
        return observation(ACTOR_ID, tick, shape, stocks, orders, executions);
    }

    public static ActorObservation observation(
            String actorId, long tick, MarketShape shape, int stocks,
            List<OwnOrderObservation.OrderSummary> orders,
            List<OwnExecutionObservation> executions) {
        boolean positive = shape == MarketShape.POSITIVE || shape == MarketShape.TREND_ONLY;
        boolean negative = shape == MarketShape.NEGATIVE;
        double price = positive ? 102.0 : negative ? 98.0 : 100.0;
        double sma = positive ? 100.0 : negative ? 100.0 : 100.0;
        double trend = positive ? 0.40 : negative ? -0.40 : 0.0;
        double flow = shape == MarketShape.TREND_ONLY ? 0.0 : positive ? 0.35 : negative ? -0.35 : 0.0;
        double candle = positive ? 0.25 : negative ? -0.25 : 0.0;
        double bid = positive ? 101.8 : negative ? 97.8 : 99.9;
        double ask = positive ? 102.2 : negative ? 98.2 : 100.1;
        int bidVolume = positive ? 80 : negative ? 45 : 10;
        int askVolume = positive ? 60 : negative ? 95 : 10;
        double spreadRatio = Math.max(0.0, (ask - bid) / price);
        double imbalance = (double) (bidVolume - askVolume) / (bidVolume + askVolume);
        return new ActorObservation(actorId, tick, ObservationPhase.PRE_DECISION,
                new PublicMarketObservation(tick, price, sma, 55.0, 0.02, trend,
                        positive ? 0.18 : negative ? -0.18 : 0.0,
                        positive ? 58.0 : negative ? 42.0 : 50.0,
                        price, 1_000.0, positive || negative ? 120 : 0,
                        candle, positive ? "UP_CONTINUATION" : negative ? "DOWN_BREAK" : "FLAT"),
                new PublicOrderBookObservation(tick, bid, ask, bidVolume, askVolume,
                        List.of(new PublicOrderBookObservation.PriceLevel(
                                ObservedOrderSide.BUY, bid, bidVolume),
                                new PublicOrderBookObservation.PriceLevel(
                                        ObservedOrderSide.SELL, ask, askVolume))),
                new PublicTradeFlowObservation(tick, positive || negative ? 120 : 0, flow),
                new OwnAccountObservation(tick, 1_000_000_000L, 0, Math.max(0, stocks), 0),
                new OwnOrderObservation(tick, orders), executions,
                new PublicEventObservation(tick, "", "NONE", false, ""),
                new DerivedMarketObservation(tick, spreadRatio, imbalance));
    }

    public static OwnOrderObservation.OrderSummary workingOrder(
            ObservedOrderSide side, int originalVolume, int remainingVolume) {
        return new OwnOrderObservation.OrderSummary(side, ObservedOrderType.LIMIT,
                side == ObservedOrderSide.BUY ? 101.8 : 98.2,
                originalVolume, remainingVolume, ObservedOrderStatus.OPEN);
    }

    public static OwnExecutionObservation settledFill(long tick, ObservedOrderSide side, int volume) {
        return new OwnExecutionObservation(tick, StockMainAction.model.belief.OwnExecutionKind.SETTLED_FILL,
                side, ObservedOrderType.LIMIT, side == ObservedOrderSide.BUY ? 101.8 : 98.2,
                volume, true, "test settlement");
    }

    public static InstitutionalRuntimeInput institutionalInput(long tick, int stocks) {
        return institutionalInput(tick, stocks, new InstitutionalOpenOrderSnapshot(List.of(), List.of()));
    }

    public static InstitutionalRuntimeInput institutionalInput(
            long tick, int stocks, InstitutionalOpenOrderSnapshot openOrders) {
        MarketSnapshot market = new MarketSnapshot((int) tick, 100.0, 100.0, 55.0, 0.02, 0.30,
                99.9, 100.1, 80, 60, 10_000_000.0, stocks,
                10_000_000.0, stocks, 100.0, openOrders.orderCount(),
                0.10, 55.0, 100.0, 1_000.0, 120, 0.20, "UP_CONTINUATION");
        return new InstitutionalRuntimeInput(ACTOR_ID, market,
                new AccountSnapshot(1_000_000_000L, 0, stocks, 0),
                MarketEventDefinition.Effect.none(), (int) tick, openOrders,
                ignored -> 0.01, value -> value);
    }

    public static InstitutionalOpenOrderSnapshot ownedWorkingOrder(
            ObservedOrderSide side, int volume) {
        InstitutionalOpenOrderSnapshot.OwnedOrder order =
                new InstitutionalOpenOrderSnapshot.OwnedOrder(
                        "private-order-id", side == ObservedOrderSide.BUY ? OrderSide.BUY : OrderSide.SELL,
                        OrderType.LIMIT, OrderStatus.OPEN,
                        side == ObservedOrderSide.BUY ? 99.9 : 100.1,
                        volume, volume, 1_000L, 1L);
        return side == ObservedOrderSide.BUY
                ? new InstitutionalOpenOrderSnapshot(List.of(order), List.of())
                : new InstitutionalOpenOrderSnapshot(List.of(), List.of(order));
    }

    public static String blackSharkKey(String propositionId) {
        return "market|" + BlackSharkBeliefVocabulary.all().stream()
                .filter(value -> value.propositionId().equals(propositionId))
                .findFirst().orElseThrow().qualifiedId();
    }
}
