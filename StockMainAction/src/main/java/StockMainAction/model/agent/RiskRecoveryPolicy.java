package StockMainAction.model.agent;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotRiskManager;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.OrderType;
import java.util.Objects;

/**
 * Deterministic, owner-scoped risk episode policy.
 *
 * <p>It does not submit orders or mutate an account. It evaluates exposure,
 * open-order state, stop distance and stable recovery ticks, while the
 * coordinator owns Goal PAUSED/ACTIVE transitions.</p>
 */
public final class RiskRecoveryPolicy {
    public static final int DEFAULT_REQUIRED_STABLE_TICKS = 3;
    public static final int DEFAULT_MAX_PAUSE_TICKS = 240;

    public enum State {
        NORMAL,
        DEFENSIVE,
        RECOVERING,
        RESOLVED,
        FALLBACK
    }

    public enum Cause {
        NONE,
        LEGACY_RISK_OVERRIDE,
        INVALID_MARKET,
        STOP_DISTANCE,
        POSITION_EXPOSURE,
        OPEN_ORDER_OBSTRUCTION
    }

    public record Evaluation(
            State state,
            Cause cause,
            boolean riskActive,
            boolean defensiveRequired,
            boolean recoverySafe,
            boolean resolved,
            boolean fallbackActive,
            int stableTicks,
            int pauseAgeTicks,
            double stopDistance,
            String reasonCode) {

        public Evaluation {
            state = Objects.requireNonNull(state, "state");
            cause = Objects.requireNonNull(cause, "cause");
            if (stableTicks < 0 || pauseAgeTicks < 0) {
                throw new IllegalArgumentException("risk counters must not be negative");
            }
            if (!Double.isFinite(stopDistance) || stopDistance < 0.0) {
                throw new IllegalArgumentException("stopDistance is invalid");
            }
            String normalizedReason = reasonCode == null ? "" : reasonCode.strip();
            reasonCode = normalizedReason.isEmpty() ? cause.name() : normalizedReason;
        }
    }

    private final int requiredStableTicks;
    private final int maxPauseTicks;
    private String trackedGoalId = "";
    private int stableTicks;
    private int lastEvaluationTick = Integer.MIN_VALUE;
    private Evaluation lastEvaluation;

    public RiskRecoveryPolicy() {
        this(DEFAULT_REQUIRED_STABLE_TICKS, DEFAULT_MAX_PAUSE_TICKS);
    }

    public RiskRecoveryPolicy(int requiredStableTicks, int maxPauseTicks) {
        this.requiredStableTicks = Math.max(1, requiredStableTicks);
        this.maxPauseTicks = Math.max(this.requiredStableTicks, maxPauseTicks);
    }

    public synchronized Evaluation evaluate(
            String goalId,
            MarketSnapshot snapshot,
            BotDecision legacyDecision,
            int pauseAgeTicks) {
        String ownerGoalId = requireNonBlank(goalId, "goalId");
        Objects.requireNonNull(snapshot, "snapshot");
        int age = Math.max(0, pauseAgeTicks);
        if (!ownerGoalId.equals(trackedGoalId)) {
            trackedGoalId = ownerGoalId;
            stableTicks = 0;
            lastEvaluationTick = Integer.MIN_VALUE;
            lastEvaluation = null;
        }

        boolean validMarket = Double.isFinite(snapshot.price()) && snapshot.price() > 0.0
                && Double.isFinite(snapshot.equity()) && snapshot.equity() > 0.0;
        double stopDistance = validMarket ? stopDistance(snapshot) : 0.0;
        boolean hasStocks = snapshot.totalStocks() > 0;
        boolean openOrders = snapshot.openOrderCount() > 0;
        boolean stopBreached = validMarket && hasStocks
                && snapshot.unrealizedReturn() < -stopDistance;
        boolean positionExposure = hasStocks
                && snapshot.positionRatio() > BotRiskManager.SOFT_POSITION_LIMIT_RATIO;
        boolean legacyRiskOverride = legacyDecision != null
                && legacyDecision.riskDisposition() == BotDecision.RiskDisposition.RISK_OVERRIDE;
        // A contained exposure may recover while mark-to-cost is still weak;
        // waiting for a full price rebound would recreate the Phase2B.1 pause.
        boolean recoveryExposureSafe = !hasStocks
                || snapshot.positionRatio() <= BotRiskManager.MIN_TARGET_POSITION_RATIO;
        boolean recoverySafe = validMarket && !openOrders
                && !legacyRiskOverride && recoveryExposureSafe;

        if (snapshot.tick() != lastEvaluationTick) {
            stableTicks = recoverySafe ? stableTicks + 1 : 0;
            lastEvaluationTick = snapshot.tick();
        }
        boolean resolved = recoverySafe && stableTicks >= requiredStableTicks;
        boolean defensiveRequired = validMarket && hasStocks
                && (legacyRiskOverride || stopBreached || positionExposure);
        boolean riskActive = legacyRiskOverride || stopBreached || positionExposure;
        Cause cause = causeOf(validMarket, legacyRiskOverride, stopBreached,
                positionExposure, openOrders);
        boolean fallback = age >= maxPauseTicks && !resolved;
        State state = fallback ? State.FALLBACK
                : resolved ? State.RESOLVED
                : defensiveRequired ? State.DEFENSIVE
                : stableTicks > 0 ? State.RECOVERING : State.NORMAL;
        String reasonCode = fallback ? "RISK_PAUSE_FALLBACK" : cause.name();
        lastEvaluation = new Evaluation(state, cause, riskActive, defensiveRequired,
                recoverySafe, resolved, fallback, stableTicks, age, stopDistance, reasonCode);
        return lastEvaluation;
    }

    /**
     * Builds a defensive recommendation only. The caller still has to pass it
     * through the normal intent adapter and account risk gateway.
     */
    public BotDecision defensiveDecision(
            Evaluation evaluation,
            BotDecision legacyDecision,
            MarketSnapshot snapshot) {
        Objects.requireNonNull(evaluation, "evaluation");
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.totalStocks() <= 0
                || (!evaluation.defensiveRequired() && !evaluation.fallbackActive())) {
            return null;
        }
        double ratio = legacyDecision != null
                && legacyDecision.action() == BotDecision.Action.SELL
                ? legacyDecision.quantityRatio() : 0.25;
        ratio = clamp(ratio, 0.05, 0.25);
        double confidence = legacyDecision == null
                ? 0.95 : Math.max(0.95, legacyDecision.confidence());
        boolean hasBidLiquidity = snapshot.bidVolume() > 0 && snapshot.bestBid() > 0.0;
        OrderType type = hasBidLiquidity ? OrderType.MARKET
                : legacyDecision == null ? OrderType.LIMIT : legacyDecision.orderType();
        int offset = type == OrderType.MARKET ? 0 : -1;
        String reason = "bounded defensive maintenance: " + evaluation.reasonCode();
        return new BotDecision(BotDecision.Action.SELL, type, ratio, offset, confidence,
                reason, BotDecision.RiskDisposition.RISK_OVERRIDE);
    }

    public synchronized void reset(String goalId) {
        if (goalId == null || goalId.equals(trackedGoalId)) {
            stableTicks = 0;
            lastEvaluationTick = Integer.MIN_VALUE;
            lastEvaluation = null;
        }
    }

    public int requiredStableTicks() {
        return requiredStableTicks;
    }

    public int maxPauseTicks() {
        return maxPauseTicks;
    }

    public synchronized Evaluation lastEvaluation() {
        return lastEvaluation;
    }

    /** Pure continuation view for snapshot capture; no recovery evaluation runs. */
    public synchronized StateSnapshot captureState() {
        return new StateSnapshot(trackedGoalId, stableTicks, lastEvaluationTick,
                requiredStableTicks, maxPauseTicks, lastEvaluation);
    }

    /** Restore-only risk episode state; it never re-evaluates the market. */
    public synchronized void restoreState(StateSnapshot state) {
        Objects.requireNonNull(state, "state");
        if (state.requiredStableTicks() != requiredStableTicks
                || state.maxPauseTicks() != maxPauseTicks) {
            throw new IllegalArgumentException("risk policy configuration does not match");
        }
        if (state.stableTicks() < 0 || state.lastEvaluationTick() < Integer.MIN_VALUE
                || state.trackedGoalId() == null) {
            throw new IllegalArgumentException("invalid risk continuation state");
        }
        Evaluation evaluation = state.lastEvaluation();
        if (evaluation != null) {
            if (evaluation.stableTicks() < 0 || evaluation.pauseAgeTicks() < 0) {
                throw new IllegalArgumentException("invalid risk evaluation state");
            }
            evaluation = new Evaluation(evaluation.state(), evaluation.cause(),
                    evaluation.riskActive(), evaluation.defensiveRequired(),
                    evaluation.recoverySafe(), evaluation.resolved(),
                    evaluation.fallbackActive(), evaluation.stableTicks(),
                    evaluation.pauseAgeTicks(), evaluation.stopDistance(),
                    evaluation.reasonCode());
        }
        trackedGoalId = state.trackedGoalId();
        stableTicks = state.stableTicks();
        lastEvaluationTick = state.lastEvaluationTick();
        lastEvaluation = evaluation;
    }

    public record StateSnapshot(
            String trackedGoalId,
            int stableTicks,
            int lastEvaluationTick,
            int requiredStableTicks,
            int maxPauseTicks,
            Evaluation lastEvaluation) {
        public StateSnapshot {
            trackedGoalId = trackedGoalId == null ? "" : trackedGoalId.strip();
            if (stableTicks < 0 || lastEvaluationTick < Integer.MIN_VALUE
                    || requiredStableTicks <= 0 || maxPauseTicks < requiredStableTicks) {
                throw new IllegalArgumentException("invalid risk continuation state");
            }
        }
    }

    /** Raw owner-only continuation copy; unlike StateSnapshot, it preserves partial state. */
    static record OwnerState(
            String trackedGoalId,
            int stableTicks,
            int lastEvaluationTick,
            int requiredStableTicks,
            int maxPauseTicks,
            Evaluation lastEvaluation) { }

    /** Copies exact authoritative fields for the fixed Career owner capture route. */
    synchronized OwnerState captureOwnerState() {
        return new OwnerState(trackedGoalId, stableTicks, lastEvaluationTick,
                requiredStableTicks, maxPauseTicks, lastEvaluation);
    }

    /** Rehydrates the exact owner-only state without applying the legacy snapshot normalization. */
    synchronized void restoreCareerOwnerState(
            CareerKevinRiskRecoveryOwnerSnapshot.PolicyState restored) {
        Objects.requireNonNull(restored, "restored");
        if (restored.requiredStableTicks() != requiredStableTicks
                || restored.maxPauseTicks() != maxPauseTicks) {
            throw new IllegalArgumentException(
                    "Career Kevin risk policy configuration does not match");
        }
        trackedGoalId = restored.trackedGoalId();
        stableTicks = restored.stableTicks();
        lastEvaluationTick = restored.lastEvaluationTick();
        CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState evaluation =
                restored.lastEvaluation();
        lastEvaluation = evaluation == null ? null : new Evaluation(evaluation.state(),
                evaluation.cause(), evaluation.riskActive(), evaluation.defensiveRequired(),
                evaluation.recoverySafe(), evaluation.resolved(), evaluation.fallbackActive(),
                evaluation.stableTicks(), evaluation.pauseAgeTicks(), evaluation.stopDistance(),
                evaluation.reasonCode());
    }

    private static Cause causeOf(
            boolean validMarket,
            boolean legacyRiskOverride,
            boolean stopBreached,
            boolean positionExposure,
            boolean openOrders) {
        if (!validMarket) return Cause.INVALID_MARKET;
        if (legacyRiskOverride) return Cause.LEGACY_RISK_OVERRIDE;
        if (stopBreached) return Cause.STOP_DISTANCE;
        if (positionExposure) return Cause.POSITION_EXPOSURE;
        if (openOrders) return Cause.OPEN_ORDER_OBSTRUCTION;
        return Cause.NONE;
    }

    private static double stopDistance(MarketSnapshot snapshot) {
        double relativeVolatility = Math.max(0.0, snapshot.volatility() / snapshot.price());
        return clamp(0.018 + relativeVolatility * 1.8, 0.018, 0.065);
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
