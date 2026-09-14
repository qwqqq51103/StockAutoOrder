package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AgentRuntimeContextTest {
    private static final Set<String> FORBIDDEN_MUTABLE_TRUTH_TYPES = Set.of(
            "StockMainAction.model.StockMarketModel",
            "StockMainAction.model.core.OrderBook",
            "StockMainAction.model.account.AccountLedger",
            "StockMainAction.model.user.UserAccount",
            "StockMainAction.model.RetailInvestorAI",
            "StockMainAction.model.core.Trader");

    private static final Set<String> FORBIDDEN_FAMILY_TYPES = Set.of(
            "StockMainAction.model.bot.RetailBotConfig",
            "StockMainAction.model.bot.BotPersonality",
            "StockMainAction.model.strategy.ExecutionContext",
            "StockMainAction.model.InstitutionalExecutionContext",
            "StockMainAction.model.InstitutionalRuntimeInput");

    @Test
    public void contextCarriesOnlyImmutableObservationBoundary() {
        assertTrue(AgentRuntimeContext.class.isRecord());
        for (RecordComponent component : AgentRuntimeContext.class.getRecordComponents()) {
            assertFalse("mutable truth leaked through " + component.getName(),
                    FORBIDDEN_MUTABLE_TRUTH_TYPES.contains(component.getType().getName()));
            assertFalse("family-specific input leaked through " + component.getName(),
                    FORBIDDEN_FAMILY_TYPES.contains(component.getType().getName()));
        }
        for (Field field : NamedAgentRuntime.class.getDeclaredFields()) {
            assertFalse("runtime stores mutable truth " + field.getName(),
                    FORBIDDEN_MUTABLE_TRUTH_TYPES.contains(field.getType().getName()));
        }
    }

    @Test
    public void observationUsesSettledAccountAndOwnOpenOrderSummary() {
        AgentIdentity identity = identity();
        AccountSnapshot account = new AccountSnapshot(100_000, 20_000, 12, 3);
        MarketSnapshot snapshot = snapshot(7, account, 2);

        AgentRuntimeContext context = AgentRuntimeContext.observation(
                identity, snapshot, account, null, 4, 1);

        assertEquals(15L, context.settledHoldings());
        assertEquals(15, context.accountSnapshot().totalStocks());
        assertEquals(2, context.openOrderSummary().openOrderCount());
        assertEquals(4, context.openOrderSummary().pendingBuyShares());
        assertEquals(1, context.openOrderSummary().pendingSellShares());
        assertEquals(5, context.openOrderSummary().pendingShares());
        assertEquals(7, context.tick());
        assertFalse(hasComponent("aggressiveOpportunity"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void settledHoldingsCannotDivergeFromAccountSnapshot() {
        AccountSnapshot account = new AccountSnapshot(100_000, 0, 2, 0);
        new AgentRuntimeContext(
                identity(), snapshot(1, account, 0), account, 1,
                new AgentRuntimeContext.OpenOrderSummary(0, 0, 0), null, 1);
    }

    private static boolean hasComponent(String name) {
        for (RecordComponent component : AgentRuntimeContext.class.getRecordComponents()) {
            if (component.getName().equals(name)) return true;
        }
        return false;
    }

    private static AgentIdentity identity() {
        return new AgentIdentity(
                "actor.test", "Test actor", "TEST", "trader.test", "RETAIL", false,
                "test identity");
    }

    private static MarketSnapshot snapshot(int tick, AccountSnapshot account, int openOrders) {
        return new MarketSnapshot(
                tick, 100.0, 100.0, 50.0, 0.0, 0.0,
                99.0, 101.0, 1_000, 1_000,
                account.availableCashCents() / 100.0, account.availableStocks(),
                account.totalCashCents() / 100.0, account.totalStocks(),
                account.totalStocks() > 0 ? 100.0 : 0.0, openOrders,
                0.0, 50.0, 100.0, 1_000.0, 10);
    }
}
