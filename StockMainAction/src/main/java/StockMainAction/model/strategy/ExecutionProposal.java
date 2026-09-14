package StockMainAction.model.strategy;

import java.util.List;
import java.util.Objects;

/**
 * One strategy-cycle result.
 *
 * <p>WAIT is intentionally distinct from HOLD: WAIT means an active Goal
 * exists and tactical evidence was meaningful, but execution is deferred.
 * The additional urgency/style fields are consumed by the Goal-aware path to
 * alter the resulting existing OrderIntent semantics.</p>
 */
public record ExecutionProposal(
        List<OrderIntent> intents,
        Disposition disposition,
        String reason,
        TacticalAction sourceAction,
        ExecutionUrgency urgency,
        ExecutionStyle style,
        String reasonCode) {

    public enum Disposition {
        HOLD,
        WAIT,
        ALLOWED,
        BLOCKED_BY_GOAL,
        RISK_OVERRIDE
    }

    /** Backward-compatible constructor for callers that do not need metadata. */
    public ExecutionProposal(List<OrderIntent> intents, Disposition disposition, String reason) {
        this(intents, disposition, reason, inferAction(intents),
                defaultUrgency(disposition), defaultStyle(disposition),
                defaultReasonCode(disposition));
    }

    /** Backward-compatible constructor for existing diagnostics-aware callers. */
    public ExecutionProposal(
            List<OrderIntent> intents,
            Disposition disposition,
            String reason,
            TacticalAction sourceAction) {
        this(intents, disposition, reason, sourceAction,
                defaultUrgency(disposition), defaultStyle(disposition),
                defaultReasonCode(disposition));
    }

    public ExecutionProposal {
        intents = intents == null ? List.of() : List.copyOf(intents);
        if (intents.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("intents must not contain null");
        }
        disposition = Objects.requireNonNull(disposition, "disposition");
        reason = reason == null ? "" : reason.strip();
        sourceAction = sourceAction == null ? inferAction(intents) : sourceAction;
        urgency = urgency == null ? defaultUrgency(disposition) : urgency;
        style = style == null ? defaultStyle(disposition) : style;
        reasonCode = normalizeReasonCode(reasonCode, disposition);
        if ((disposition == Disposition.HOLD
                || disposition == Disposition.WAIT
                || disposition == Disposition.BLOCKED_BY_GOAL)
                && !intents.isEmpty()) {
            throw new IllegalArgumentException("hold, wait, or blocked proposal cannot contain intents");
        }
        if (disposition == Disposition.WAIT && urgency != ExecutionUrgency.DEFERRED) {
            throw new IllegalArgumentException("wait proposal must be deferred");
        }
        if (disposition == Disposition.RISK_OVERRIDE && style != ExecutionStyle.DEFENSIVE) {
            throw new IllegalArgumentException("risk override proposal must be defensive");
        }
    }

    public static ExecutionProposal hold(String reason) {
        return hold(TacticalAction.HOLD, reason);
    }

    /** Hold factory with an actor-owned diagnostic reason code. */
    public static ExecutionProposal hold(String reason, String reasonCode) {
        return hold(TacticalAction.HOLD, reason, reasonCode);
    }

    /** Generic hold factory for runtime boundaries that do not expose BotDecision. */
    public static ExecutionProposal hold(
            String reason,
            ExecutionUrgency urgency,
            ExecutionStyle style,
            String reasonCode) {
        return hold(TacticalAction.HOLD, reason, urgency, style, reasonCode);
    }

    public static ExecutionProposal hold(TacticalAction action, String reason) {
        return hold(action, reason, ExecutionUrgency.DEFERRED,
                ExecutionStyle.NORMAL, "NO_ACTIONABLE_TACTICAL");
    }

    /** Hold factory with default execution metadata and an explicit code. */
    public static ExecutionProposal hold(
            TacticalAction action, String reason, String reasonCode) {
        return new ExecutionProposal(List.of(), Disposition.HOLD, reason, action,
                defaultUrgency(Disposition.HOLD), defaultStyle(Disposition.HOLD), reasonCode);
    }

    public static ExecutionProposal hold(
            TacticalAction action,
            String reason,
            ExecutionUrgency urgency,
            ExecutionStyle style,
            String reasonCode) {
        return new ExecutionProposal(List.of(), Disposition.HOLD, reason, action,
                urgency, style, reasonCode);
    }

    public static ExecutionProposal wait(String reason) {
        return wait(TacticalAction.HOLD, reason);
    }

    public static ExecutionProposal wait(TacticalAction action, String reason) {
        return wait(action, reason, ExecutionUrgency.DEFERRED,
                ExecutionStyle.PASSIVE, "TACTICAL_OPPOSITE");
    }

    /** Wait factory with default execution metadata and an explicit code. */
    public static ExecutionProposal wait(
            TacticalAction action, String reason, String reasonCode) {
        return new ExecutionProposal(List.of(), Disposition.WAIT, reason, action,
                defaultUrgency(Disposition.WAIT), defaultStyle(Disposition.WAIT), reasonCode);
    }

    public static ExecutionProposal wait(
            TacticalAction action,
            String reason,
            ExecutionUrgency urgency,
            ExecutionStyle style,
            String reasonCode) {
        return new ExecutionProposal(List.of(), Disposition.WAIT, reason, action,
                urgency, style, reasonCode);
    }

    public static ExecutionProposal blocked(String reason) {
        return blocked(TacticalAction.HOLD, reason);
    }

    public static ExecutionProposal blocked(TacticalAction action, String reason) {
        return new ExecutionProposal(List.of(), Disposition.BLOCKED_BY_GOAL, reason, action,
                ExecutionUrgency.DEFERRED, ExecutionStyle.NORMAL, "GOAL_COMPATIBILITY_BLOCKED");
    }

    public static ExecutionProposal allowed(OrderIntent intent, String reason) {
        return allowed(intent, inferAction(intent), reason);
    }

    public static ExecutionProposal allowed(
            OrderIntent intent,
            TacticalAction action,
            String reason) {
        return allowed(intent, action, reason, ExecutionUrgency.NORMAL,
                ExecutionStyle.NORMAL, "GOAL_COMPATIBLE");
    }

    /** Allowed factory with default execution metadata and an explicit code. */
    public static ExecutionProposal allowed(
            OrderIntent intent,
            TacticalAction action,
            String reason,
            String reasonCode) {
        return new ExecutionProposal(intent == null ? List.of() : List.of(intent),
                intent == null ? Disposition.HOLD : Disposition.ALLOWED, reason, action,
                intent == null ? defaultUrgency(Disposition.HOLD) : defaultUrgency(Disposition.ALLOWED),
                intent == null ? defaultStyle(Disposition.HOLD) : defaultStyle(Disposition.ALLOWED),
                reasonCode);
    }

    public static ExecutionProposal allowed(
            OrderIntent intent,
            TacticalAction action,
            String reason,
            ExecutionUrgency urgency,
            ExecutionStyle style,
            String reasonCode) {
        return new ExecutionProposal(intent == null ? List.of() : List.of(intent),
                intent == null ? Disposition.HOLD : Disposition.ALLOWED, reason, action,
                urgency, style, reasonCode);
    }

    public static ExecutionProposal riskOverride(OrderIntent intent, String reason) {
        return riskOverride(intent, inferAction(intent), reason);
    }

    public static ExecutionProposal riskOverride(
            OrderIntent intent,
            TacticalAction action,
            String reason) {
        return riskOverride(intent, action, reason, ExecutionUrgency.EMERGENCY,
                ExecutionStyle.DEFENSIVE, "RISK_OVERRIDE");
    }

    public static ExecutionProposal riskOverride(
            OrderIntent intent,
            TacticalAction action,
            String reason,
            ExecutionUrgency urgency,
            ExecutionStyle style,
            String reasonCode) {
        return new ExecutionProposal(intent == null ? List.of() : List.of(intent),
                Disposition.RISK_OVERRIDE, reason, action, urgency, style, reasonCode);
    }

    private static ExecutionUrgency defaultUrgency(Disposition disposition) {
        return disposition == Disposition.RISK_OVERRIDE
                ? ExecutionUrgency.EMERGENCY
                : disposition == Disposition.WAIT || disposition == Disposition.HOLD
                        ? ExecutionUrgency.DEFERRED : ExecutionUrgency.NORMAL;
    }

    private static ExecutionStyle defaultStyle(Disposition disposition) {
        return disposition == Disposition.RISK_OVERRIDE
                ? ExecutionStyle.DEFENSIVE
                : disposition == Disposition.WAIT ? ExecutionStyle.PASSIVE
                        : ExecutionStyle.NORMAL;
    }

    private static String defaultReasonCode(Disposition disposition) {
        return switch (disposition) {
            case HOLD -> "NO_ACTIONABLE_TACTICAL";
            case WAIT -> "TACTICAL_OPPOSITE";
            case ALLOWED -> "GOAL_COMPATIBLE";
            case BLOCKED_BY_GOAL -> "GOAL_COMPATIBILITY_BLOCKED";
            case RISK_OVERRIDE -> "RISK_OVERRIDE";
        };
    }

    private static String normalizeReasonCode(String reasonCode, Disposition disposition) {
        String value = reasonCode == null ? "" : reasonCode.strip();
        return value.isEmpty() ? defaultReasonCode(disposition) : value;
    }

    private static TacticalAction inferAction(List<OrderIntent> intents) {
        if (intents == null || intents.isEmpty() || intents.get(0) == null) {
            return TacticalAction.HOLD;
        }
        return inferAction(intents.get(0));
    }

    private static TacticalAction inferAction(OrderIntent intent) {
        if (intent == null) return TacticalAction.HOLD;
        return intent.side() == StockMainAction.model.core.OrderSide.BUY
                ? TacticalAction.BUY : TacticalAction.SELL;
    }
}
