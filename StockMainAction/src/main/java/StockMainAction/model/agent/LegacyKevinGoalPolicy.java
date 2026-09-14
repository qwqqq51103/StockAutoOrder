package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotRiskManager;
import StockMainAction.model.bot.MarketSnapshot;
import java.util.Objects;
import java.util.Optional;

/**
 * Pre-strategy compatibility policy for Kevin's desired exposure direction.
 *
 * <p>This is intentionally upstream of {@code BotDecision}. It exposes only
 * a bounded desired position direction and target delta; it never calculates
 * an order price, touches an account, or calls the matching engine.</p>
 */
public final class LegacyKevinGoalPolicy {
    public Optional<GoalProposal> propose(
            MarketSnapshot snapshot,
            AccountSnapshot account,
            BotPersonality personality) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(account, "account");
        BotPersonality actorPersonality = personality == null
                ? BotPersonality.BREAKOUT_SCOUT : personality;
        double price = snapshot.price();
        if (!Double.isFinite(price) || price <= 0.0) return Optional.empty();

        long totalCashCents = account.totalCashCents();
        long currentShares = account.totalStocks();
        double equity = totalCashCents / 100.0 + currentShares * price;
        if (!Double.isFinite(equity) || equity <= 0.0) return Optional.empty();

        double targetRatio = BotRiskManager.legacyTargetPositionRatio(actorPersonality);
        long targetShares = boundedTargetShares(equity * targetRatio / price);
        long delta = targetShares - currentShares;
        if (delta == 0L) return Optional.empty();

        if (delta > 0) {
            return Optional.of(new GoalProposal(
                    GoalType.BUILD_POSITION,
                    boundedDelta(delta),
                    "legacy-target-exposure"));
        }
        return Optional.of(new GoalProposal(
                GoalType.REDUCE_POSITION,
                boundedDelta(-delta),
                "legacy-target-exposure"));
    }

    /** Conservative recovery check for a Goal paused by a defensive decision. */
    public boolean riskPauseResolved(MarketSnapshot snapshot) {
        if (snapshot == null || !Double.isFinite(snapshot.price()) || snapshot.price() <= 0.0) {
            return false;
        }
        if (snapshot.totalStocks() <= 0) return true;
        double relativeVolatility = Math.max(0.0, snapshot.volatility() / snapshot.price());
        double stopDistance = clamp(0.018 + relativeVolatility * 1.8, 0.018, 0.065);
        return snapshot.openOrderCount() == 0 && snapshot.unrealizedReturn() >= -stopDistance;
    }

    private static long boundedTargetShares(double raw) {
        if (!Double.isFinite(raw) || raw <= 0.0) return 0L;
        return Math.min(Integer.MAX_VALUE, (long) Math.floor(raw));
    }

    private static int boundedDelta(long raw) {
        if (raw <= 0L) throw new IllegalArgumentException("goal delta must be positive");
        return (int) Math.min(Integer.MAX_VALUE, raw);
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }

    public record GoalProposal(GoalType goalType, int targetDeltaShares, String reasonCategory) {
        public GoalProposal {
            goalType = Objects.requireNonNull(goalType, "goalType");
            if (targetDeltaShares <= 0) {
                throw new IllegalArgumentException("targetDeltaShares must be positive");
            }
            reasonCategory = reasonCategory == null ? "" : reasonCategory.strip();
        }
    }
}
