package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.Objects;

/**
 * Immutable, owner-scoped input for a named-agent runtime.
 *
 * <p>The context is an observation boundary rather than a second source of
 * truth.  It contains snapshots and bounded execution capabilities only; it
 * deliberately does not carry a model, Trader, UserAccount, OrderBook,
 * mutable portfolio, or another actor's private state.</p>
 */
public record AgentRuntimeContext(
        AgentIdentity identity,
        MarketSnapshot marketSnapshot,
        AccountSnapshot accountSnapshot,
        long settledHoldings,
        OpenOrderSummary openOrderSummary,
        MarketEventDefinition.Effect publicEventEffect,
        int tick) {

    public AgentRuntimeContext {
        identity = Objects.requireNonNull(identity, "identity");
        marketSnapshot = Objects.requireNonNull(marketSnapshot, "marketSnapshot");
        accountSnapshot = Objects.requireNonNull(accountSnapshot, "accountSnapshot");
        openOrderSummary = Objects.requireNonNull(openOrderSummary, "openOrderSummary");
        publicEventEffect = publicEventEffect == null
                ? MarketEventDefinition.Effect.none() : publicEventEffect;
        if (tick < 0 || tick != marketSnapshot.tick()) {
            throw new IllegalArgumentException("runtime context tick is invalid");
        }
        if (settledHoldings < 0 || settledHoldings != accountSnapshot.totalStocks()) {
            throw new IllegalArgumentException("settled holdings must match account snapshot");
        }
    }

    public String agentId() {
        return identity.agentId();
    }

    public static AgentRuntimeContext observation(
            AgentIdentity identity,
            MarketSnapshot marketSnapshot,
            AccountSnapshot accountSnapshot,
            MarketEventDefinition.Effect publicEventEffect,
            int pendingOwnBuyShares,
            int pendingOwnSellShares) {
        Objects.requireNonNull(marketSnapshot, "marketSnapshot");
        return new AgentRuntimeContext(
                identity,
                marketSnapshot,
                accountSnapshot,
                accountSnapshot.totalStocks(),
                new OpenOrderSummary(
                        Math.max(0, marketSnapshot.openOrderCount()),
                        pendingOwnBuyShares,
                        pendingOwnSellShares),
                publicEventEffect,
                marketSnapshot.tick());
    }

    /** Immutable summary of this actor's currently visible open-order state. */
    public record OpenOrderSummary(
            int openOrderCount,
            int pendingBuyShares,
            int pendingSellShares) {

        public OpenOrderSummary {
            if (openOrderCount < 0 || pendingBuyShares < 0 || pendingSellShares < 0) {
                throw new IllegalArgumentException("open-order summary values must not be negative");
            }
        }

        public int pendingShares() {
            long total = (long) pendingBuyShares + pendingSellShares;
            return total >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
        }
    }
}
