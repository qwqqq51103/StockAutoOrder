package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.bot.MarketSnapshot;
import java.util.Objects;
import java.util.function.DoubleUnaryOperator;

/**
 * Institutional execution input. It intentionally contains no retail
 * personality/configuration fields and no mutable account, Trader or OrderBook.
 */
public record InstitutionalExecutionContext(
        String ownerAgentId,
        MarketSnapshot marketSnapshot,
        AccountSnapshot accountSnapshot,
        AgentGoal goal,
        GoalProgress goalProgress,
        MarketEventDefinition.Effect eventEffect,
        int tick,
        InstitutionalOpenOrderSnapshot openOrders,
        DoubleUnaryOperator tickSizeProvider,
        DoubleUnaryOperator priceNormalizer) {

    public InstitutionalExecutionContext {
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        marketSnapshot = Objects.requireNonNull(marketSnapshot, "marketSnapshot");
        accountSnapshot = Objects.requireNonNull(accountSnapshot, "accountSnapshot");
        goal = Objects.requireNonNull(goal, "goal");
        goalProgress = Objects.requireNonNull(goalProgress, "goalProgress");
        eventEffect = eventEffect == null ? MarketEventDefinition.Effect.none() : eventEffect;
        openOrders = Objects.requireNonNull(openOrders, "openOrders");
        tickSizeProvider = Objects.requireNonNull(tickSizeProvider, "tickSizeProvider");
        priceNormalizer = Objects.requireNonNull(priceNormalizer, "priceNormalizer");
        if (tick < 0 || tick != marketSnapshot.tick()) {
            throw new IllegalArgumentException("institutional context tick is invalid");
        }
        if (!ownerAgentId.equals(goal.ownerAgentId())) {
            throw new IllegalArgumentException("goal owner does not match execution owner");
        }
        if (goalProgress.currentSettledShares() != accountSnapshot.totalStocks()
                || goalProgress.targetDeltaShares() != goal.targetDeltaShares()
                || goalProgress.completed()) {
            throw new IllegalArgumentException("goal progress does not match institutional goal");
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
