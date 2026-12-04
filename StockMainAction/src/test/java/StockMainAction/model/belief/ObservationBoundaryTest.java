package StockMainAction.model.belief;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.agent.ActorObservationAdapter;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.core.PublicMarketActivityFrame;
import StockMainAction.model.game.MarketEventDefinition;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class ObservationBoundaryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void adapterSeparatesPublicOwnAndDeliveredEventData() {
        RetailInvestorAI owner = new RetailInvestorAI(1000.0, "RetailInvestor3", null,
                new Random(1), CLOCK);
        RetailInvestorAI other = new RetailInvestorAI(1000.0, "Other", null,
                new Random(2), CLOCK);
        Order own = new Order(OrderSide.BUY, 10.0, 4, owner, true, OrderType.LIMIT, CLOCK);
        Order foreign = new Order(OrderSide.SELL, 10.0, 5, other, true, OrderType.LIMIT, CLOCK);
        MarketSnapshot snapshot = new MarketSnapshot(7, 10.0, 9.8, 72.0, 0.05,
                0.30, 9.9, 10.1, 100, 50, 1000.0, 10, 1000.0, 10,
                8.0, 1, 0.2, 70.0, 10.0, 100.0, 6);
        MarketEventDefinition.Effect effect = new MarketEventDefinition.Effect(
                "公開事件", new MarketEventDefinition.Impact(1.0, 1.0, 2.0, 2.0, 1.0, 2.0));
        ActorObservation observation = ActorObservationAdapter.fromRetailSnapshot(
                "actor.lao_wang", snapshot,
                new AccountSnapshot(100_000, 20_000, 10, 2),
                List.of(own, foreign), owner, effect);

        assertEquals(1, observation.ownOrder().orders().size());
        assertEquals(100, observation.publicOrderBook().bidVolume());
        assertEquals("公開事件", observation.publicEvent().publicLabel());
        assertTrue(observation.publicEvent().delivered());
        assertFalse(observation.publicEvent().boundedSummary().contains("2.0"));
        assertEquals(12, observation.ownAccount().totalStocks());
        assertEquals(0, observation.ownExecutions().size());
        assertEquals(PublicMarketDepthObservation.Availability.UNAVAILABLE,
                observation.publicMarketDepth().bids().availability());
        assertTrue(observation.publicMarketActivity().events().isEmpty());
        assertEquals(PublicMarketActivityAvailability.UNAVAILABLE,
                observation.publicMarketActivityAvailability());
    }

    @Test
    public void ownExecutionProjectionPreservesOptionalPublicDepth() {
        ActorObservation base = ActorObservationAdapter.fromRetailSnapshot(
                "actor.lao_wang",
                new MarketSnapshot(7, 10.0, 9.8, 72.0, 0.05,
                        0.30, 9.9, 10.1, 100, 50, 1000.0, 10, 1000.0, 10,
                        8.0, 1, 0.2, 70.0, 10.0, 100.0, 6),
                new AccountSnapshot(100_000, 20_000, 10, 2),
                List.of(), new RetailInvestorAI(1000.0, "Owner", null,
                        new Random(3), CLOCK), null);
        PublicMarketDepthObservation depth = new PublicMarketDepthObservation(7,
                PublicMarketDepthObservation.SideDepth.available(
                        ObservedOrderSide.BUY,
                        List.of(new PublicMarketDepthObservation.Level(9.9, 12))),
                PublicMarketDepthObservation.SideDepth.available(
                        ObservedOrderSide.SELL, List.of()));

        ActorObservation projected = base.withPublicMarketDepth(depth).withOwnExecutions(List.of());

        assertEquals(depth, projected.publicMarketDepth());
    }

    @Test
    public void publicActivityFrameSurvivesObservationCopyMethods() {
        ActorObservation base = ActorObservationAdapter.fromRetailSnapshot(
                "actor.lao_wang",
                new MarketSnapshot(7, 10.0, 9.8, 72.0, 0.05,
                        0.30, 9.9, 10.1, 100, 50, 1000.0, 10, 1000.0, 10,
                        8.0, 1, 0.2, 70.0, 10.0, 100.0, 6),
                new AccountSnapshot(100_000, 20_000, 10, 2),
                List.of(), new RetailInvestorAI(1000.0, "Owner", null,
                        new Random(3), CLOCK), null);
        PublicMarketActivityFrame activity = new PublicMarketActivityFrame(
                List.of(new PublicMarketActivityEvent(7, 1,
                        PublicMarketActivityEvent.Kind.TRADE_SETTLED,
                        OrderSide.BUY, 10.0, 5)), 1, 0, -1);

        ActorObservation projected = base.withPublicMarketActivity(activity)
                .withOwnExecutions(List.of());

        assertEquals(activity, projected.publicMarketActivity());
        assertEquals(PublicMarketActivityAvailability.AVAILABLE,
                projected.publicMarketActivityAvailability());
    }
}
