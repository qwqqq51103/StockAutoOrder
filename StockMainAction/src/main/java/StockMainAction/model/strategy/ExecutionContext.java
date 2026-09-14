package StockMainAction.model.strategy;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.Objects;

/**
 * Read-only, owner-scoped input for an execution strategy.
 *
 * <p>The price functions are read-only market rules supplied by the model;
 * this context deliberately exposes no OrderBook or account mutation handle.</p>
 */
public record ExecutionContext(
        String ownerAgentId,
        MarketSnapshot marketSnapshot,
        AccountSnapshot accountSnapshot,
        AgentGoal goal,
        GoalProgress goalProgress,
        BotPersonality personality,
        MarketEventDefinition.Effect eventEffect,
        RetailBotConfig config,
        int tick,
        boolean aggressiveOpportunity,
        int pendingOwnBuyStocks,
        double maxMarketSlippageRatio,
        TickSizeProvider tickSizeProvider,
        PriceNormalizer priceNormalizer) {

    public ExecutionContext {
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        marketSnapshot = Objects.requireNonNull(marketSnapshot, "marketSnapshot");
        accountSnapshot = Objects.requireNonNull(accountSnapshot, "accountSnapshot");
        goal = Objects.requireNonNull(goal, "goal");
        goalProgress = Objects.requireNonNull(goalProgress, "goalProgress");
        if (goal.state() != StockMainAction.model.agent.GoalState.ACTIVE
                && goal.state() != StockMainAction.model.agent.GoalState.PAUSED) {
            throw new IllegalArgumentException("execution context requires an active or paused goal");
        }
        if (!ownerAgentId.equals(goal.ownerAgentId())) {
            throw new IllegalArgumentException("goal owner does not match execution owner");
        }
        if (goalProgress.currentSettledShares() != accountSnapshot.totalStocks()
                || goalProgress.targetDeltaShares() != goal.targetDeltaShares()
                || goalProgress.completed()) {
            throw new IllegalArgumentException("goal progress does not match active account goal");
        }
        personality = personality == null ? BotPersonality.BREAKOUT_SCOUT : personality;
        eventEffect = eventEffect == null ? MarketEventDefinition.Effect.none() : eventEffect;
        config = config == null ? RetailBotConfig.defaults() : config;
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (pendingOwnBuyStocks < 0) {
            throw new IllegalArgumentException("pendingOwnBuyStocks must not be negative");
        }
        if (!Double.isFinite(maxMarketSlippageRatio) || maxMarketSlippageRatio < 0.0) {
            throw new IllegalArgumentException("maxMarketSlippageRatio is invalid");
        }
        tickSizeProvider = Objects.requireNonNull(tickSizeProvider, "tickSizeProvider");
        priceNormalizer = Objects.requireNonNull(priceNormalizer, "priceNormalizer");
    }

    @FunctionalInterface
    public interface TickSizeProvider {
        double tickSize(double referencePrice);
    }

    @FunctionalInterface
    public interface PriceNormalizer {
        double normalize(double price);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
