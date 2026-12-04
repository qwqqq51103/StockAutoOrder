package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import java.util.Objects;

/**
 * Read-only account feasibility for a possible institutional Goal.  The
 * target is a Goal exposure delta, not an order quantity, quote, or command.
 */
public record BlackSharkGoalCandidate(
        GoalType goalType,
        int targetDeltaShares,
        Feasibility feasibility,
        String reasonCode) {

    public static final int MAX_TARGET_DELTA_SHARES = 8_000;

    public BlackSharkGoalCandidate {
        goalType = Objects.requireNonNull(goalType, "goalType");
        feasibility = Objects.requireNonNull(feasibility, "feasibility");
        if (targetDeltaShares < 0) {
            throw new IllegalArgumentException("candidate target must not be negative");
        }
        if (feasibility == Feasibility.ELIGIBLE && targetDeltaShares <= 0) {
            throw new IllegalArgumentException("eligible candidate requires a positive target");
        }
        reasonCode = reasonCode == null ? feasibility.name() : reasonCode.strip();
    }

    public boolean eligible() {
        return feasibility == Feasibility.ELIGIBLE && targetDeltaShares > 0;
    }

    public static BlackSharkGoalCandidate build(AccountSnapshot account, MarketSnapshot market) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(market, "market");
        if (!validAccount(account)) return infeasible(GoalType.BUILD_POSITION,
                Feasibility.ACCOUNT_INFEASIBLE);
        if (!validPrice(market)) return infeasible(GoalType.BUILD_POSITION,
                Feasibility.INVALID_MARKET);
        double affordable = account.availableCashCents() / 100.0 / market.price();
        if (!Double.isFinite(affordable) || affordable < 1.0) {
            return infeasible(GoalType.BUILD_POSITION, Feasibility.NO_CASH_CAPACITY);
        }
        int target = boundedPositive(affordable);
        return new BlackSharkGoalCandidate(GoalType.BUILD_POSITION, target,
                target > 0 ? Feasibility.ELIGIBLE : Feasibility.NO_CASH_CAPACITY,
                target > 0 ? "AVAILABLE_CASH_CAPACITY" : Feasibility.NO_CASH_CAPACITY.name());
    }

    public static BlackSharkGoalCandidate reduce(AccountSnapshot account, MarketSnapshot market) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(market, "market");
        if (!validAccount(account)) return infeasible(GoalType.REDUCE_POSITION,
                Feasibility.ACCOUNT_INFEASIBLE);
        if (!validPrice(market)) return infeasible(GoalType.REDUCE_POSITION,
                Feasibility.INVALID_MARKET);
        if (account.totalStocks() <= 0) {
            return infeasible(GoalType.REDUCE_POSITION, Feasibility.NO_SETTLED_SHARES);
        }
        if (account.availableStocks() <= 0) {
            return infeasible(GoalType.REDUCE_POSITION, Feasibility.NO_AVAILABLE_SHARES);
        }
        int target = Math.min(MAX_TARGET_DELTA_SHARES, account.totalStocks());
        return new BlackSharkGoalCandidate(GoalType.REDUCE_POSITION, target,
                target > 0 ? Feasibility.ELIGIBLE : Feasibility.NO_SETTLED_SHARES,
                target > 0 ? "AVAILABLE_SETTLED_EXPOSURE" : Feasibility.NO_SETTLED_SHARES.name());
    }

    private static BlackSharkGoalCandidate infeasible(GoalType type, Feasibility feasibility) {
        return new BlackSharkGoalCandidate(type, 0, feasibility, feasibility.name());
    }

    private static int boundedPositive(double value) {
        if (!Double.isFinite(value) || value <= 0.0) return 0;
        return (int) Math.min(MAX_TARGET_DELTA_SHARES, Math.floor(value));
    }

    private static boolean validPrice(MarketSnapshot market) {
        return Double.isFinite(market.price()) && market.price() > 0.0;
    }

    private static boolean validAccount(AccountSnapshot account) {
        return account.availableCashCents() >= 0 && account.frozenCashCents() >= 0
                && account.availableStocks() >= 0 && account.frozenStocks() >= 0;
    }

    public enum Feasibility {
        ELIGIBLE,
        NO_ACCOUNT_CANDIDATE,
        NO_CASH_CAPACITY,
        NO_SETTLED_SHARES,
        NO_AVAILABLE_SHARES,
        INVALID_MARKET,
        ACCOUNT_INFEASIBLE
    }

    /** Both directional candidates are retained so Belief selects the Goal. */
    public record Candidates(
            BlackSharkGoalCandidate build,
            BlackSharkGoalCandidate reduce) {
        public Candidates {
            build = Objects.requireNonNull(build, "build");
            reduce = Objects.requireNonNull(reduce, "reduce");
            if (build.goalType() != GoalType.BUILD_POSITION
                    || reduce.goalType() != GoalType.REDUCE_POSITION) {
                throw new IllegalArgumentException("candidate directions are invalid");
            }
        }

        public static Candidates from(AgentRuntimeContext context) {
            Objects.requireNonNull(context, "context");
            return new Candidates(
                    BlackSharkGoalCandidate.build(
                            context.accountSnapshot(), context.marketSnapshot()),
                    BlackSharkGoalCandidate.reduce(
                            context.accountSnapshot(), context.marketSnapshot()));
        }

        public static Candidates empty() {
            return new Candidates(
                    infeasible(GoalType.BUILD_POSITION, Feasibility.NO_ACCOUNT_CANDIDATE),
                    infeasible(GoalType.REDUCE_POSITION, Feasibility.NO_ACCOUNT_CANDIDATE));
        }

        public BlackSharkGoalCandidate forType(GoalType type) {
            if (type == null) return null;
            return type == GoalType.BUILD_POSITION ? build : reduce;
        }
    }
}
