package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.Trader;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.game.ScenarioEventEngine;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class StockMarketModelCareerEventPolicyTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerFixtureBlocksLegacyCapabilityAndOrderRefresh() throws Exception {
        int fixtureModifiers = StockMarketModel.class.getDeclaredMethod(
                "createCareerEventPolicyFixtureForTesting", long.class, Clock.class).getModifiers();
        assertEquals(0, fixtureModifiers & (Modifier.PUBLIC | Modifier.PROTECTED | Modifier.PRIVATE));
        try (StockMarketModel career = StockMarketModel.createCareerEventPolicyFixtureForTesting(99L, CLOCK);
                StockMarketModel legacy = new StockMarketModel(99L, CLOCK)) {
            assertNull(career.getMarketEvents());
            assertNull(field("marketEvents").get(career));
            assertFalse(career.captureAllRngStates().streamIds().contains("rng.event.scenario"));
            assertNotNull(legacy.getMarketEvents());
            assertTrue(legacy.captureAllRngStates().streamIds().contains("rng.event.scenario"));
            assertFalse(career.isNewsSandboxSession());
            assertFalse(career.isNewsStateLatched());

            assertEquals(17, career.getEventEffectiveThresholdOr(17));
            assertEquals(93, career.getEventEffectiveThresholdOr(93));
            assertEquals(1.0, career.getEventPositionScale(), 0.0);
            Field settings = field("eventStrategySettings");
            Object initialSettings = settings.get(career);
            try {
                career.setEventParams(20, 3, 63, "\u65b0\u805e");
                fail("Career isolation must reject legacy event settings");
            } catch (IllegalStateException expected) {
                assertEquals(17, career.getEventEffectiveThresholdOr(17));
                assertEquals(1.0, career.getEventPositionScale(), 0.0);
                assertSame(initialSettings, settings.get(career));
            }
            legacy.setEventParams(20, 3, 63, "\u65b0\u805e");
            assertEquals(68, legacy.getEventEffectiveThresholdOr(17));
            assertEquals(0.85, legacy.getEventPositionScale(), 0.0);
            settings.set(career, settings.get(legacy));
            assertEquals(17, career.getEventEffectiveThresholdOr(17));
            assertEquals(1.0, career.getEventPositionScale(), 0.0);

            var noise = CareerModelTestAccess.noiseTrader(career, 0);
            double price = career.getOrderBook().adjustPriceToUnit(
                    CareerModelTestAccess.stock(career).getPrice() * .95);
            Order order = Order.createLimitBuyOrder(price, 10, noise);
            var beforeOrder = noise.getAccount().snapshot();
            assertTrue(career.getOrderBook().submitBuyOrderResult(order,
                    CareerModelTestAccess.stock(career).getPrice()).accepted());
            var reserved = noise.getAccount().snapshot();
            assertTrue(reserved.frozenCashCents() > beforeOrder.frozenCashCents());

            // A stale cursor would cancel this order if event reconciliation ran.
            @SuppressWarnings("unchecked")
            Map<Trader, String> eventOrderStates = (Map<Trader, String>) field("eventOrderStates").get(career);
            eventOrderStates.put(noise, "1:1");
            Field tickEvent = field("tickEvent");
            field("timeStep").setInt(career, 200);
            var rngBefore = career.captureAllRngStates();
            for (String id : List.of("pump_distribution", "shakeout_accumulate", "bull_trap",
                    "panic_rebound", "rumor_denied", "bear_trap", "unknown_g11")) {
                MarketEventDefinition definition;
                if ("unknown_g11".equals(id)) {
                    var sample = legacy.getMarketEvents().definitions().get(0);
                    definition = new MarketEventDefinition(id, sample.title(), sample.description(),
                            sample.enabled(), sample.weight(), sample.durationTicks(),
                            sample.phaseSwitchPercent(), sample.firstPhase(), sample.secondPhase());
                } else {
                    definition = legacy.getMarketEvents().definitions().stream()
                            .filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
                }
                for (int frameTick : new int[] {0, definition.durationTicks() - 1}) {
                    var frame = new ScenarioEventEngine.Frame(definition, 0, frameTick, 1);
                    assertTrue(frame.effect(MarketEventDefinition.Role.NOISE, noise.getDisplayName()).active());
                    tickEvent.set(career, frame);
                    assertEquals(MarketEventDefinition.Effect.none(),
                            career.getEventEffect(MarketEventDefinition.Role.NOISE, noise.getDisplayName()));
                    career.advanceMarketEventState();
                    assertNull(tickEvent.get(career));
                    assertEquals("1:1", eventOrderStates.get(noise));
                    assertTrue(career.getOrderBook().getBuyOrders().stream()
                            .anyMatch(open -> open.getId().equals(order.getId())));
                    assertEquals(reserved, noise.getAccount().snapshot());
                }
            }
            assertEquals(rngBefore, career.captureAllRngStates());
            assertNull(career.getMarketEvents());
        }
    }

    @Test
    public void ordinaryAndRestoringOriginsStillUseLegacyEvents() {
        try (StockMarketModel direct = new StockMarketModel();
                StockMarketModel restored = StockMarketModel.createRestoreCandidate(5L, CLOCK)) {
            assertNotNull(direct.getMarketEvents());
            assertNotNull(restored.getMarketEvents());
        }
        for (GameMode mode : GameMode.values()) {
            try (StockMarketModel model = StockMarketModel.createProductionSession(5L, CLOCK, mode)) {
                assertNotNull(model.getMarketEvents());
                assertFalse(model.isNewsSandboxSession());
            }
        }
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
