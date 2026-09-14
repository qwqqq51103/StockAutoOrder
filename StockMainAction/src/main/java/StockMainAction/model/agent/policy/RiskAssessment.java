package StockMainAction.model.agent.policy;

import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/** Immutable, execution-neutral result of an actor risk assessment. */
public record RiskAssessment(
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
        String reasonCode,
        TacticalAssessment defensiveAssessment) {

    public enum State { NORMAL, DEFENSIVE, RECOVERING, RESOLVED, FALLBACK }

    public enum Cause {
        NONE,
        LEGACY_RISK_OVERRIDE,
        INVALID_MARKET,
        STOP_DISTANCE,
        POSITION_EXPOSURE,
        OPEN_ORDER_OBSTRUCTION
    }

    public RiskAssessment {
        state = Objects.requireNonNull(state, "state");
        cause = Objects.requireNonNull(cause, "cause");
        if (stableTicks < 0 || pauseAgeTicks < 0) {
            throw new IllegalArgumentException("risk counters must not be negative");
        }
        if (!Double.isFinite(stopDistance) || stopDistance < 0.0) {
            throw new IllegalArgumentException("stopDistance is invalid");
        }
        reasonCode = reasonCode == null || reasonCode.isBlank()
                ? cause.name() : reasonCode.strip();
    }
}
