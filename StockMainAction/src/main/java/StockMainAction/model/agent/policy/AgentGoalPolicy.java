package StockMainAction.model.agent.policy;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;
import java.util.Optional;

/** Minimal goal boundary used by the named-agent runtime. */
public interface AgentGoalPolicy {
    Optional<GoalProposal> propose(AgentRuntimeContext context);

    /**
     * Optional tactical-aware proposal hook for actors whose Goal must be
     * derived from the already-normalized tactical assessment. Existing
     * compatibility actors keep the original account-only proposal path.
     */
    default Optional<GoalProposal> propose(
            AgentRuntimeContext context, TacticalAssessment tacticalAssessment) {
        return propose(context);
    }

    GoalProgress evaluateProgress(AgentGoal goal, AccountSnapshot accountSnapshot);

    /**
     * Minimal actor-specific continuation seam. The default keeps existing
     * legacy, Kevin, and institutional actors unchanged; Lao Wang overrides
     * it with its private thesis lifecycle evaluator.
     */
    default ContinuationDecision evaluateContinuation(
            AgentRuntimeContext context,
            AgentGoal goal,
            GoalProgress progress,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment,
            ExecutionProposal proposal,
            boolean executionAllowed) {
        return ContinuationDecision.continueDecision();
    }

    /**
     * Allows an actor with a gate-independent lifecycle clock to consume the
     * current tactical observation while execution is blocked. Existing
     * goal-aware actors keep the historical gate-only behavior by default.
     */
    default boolean requiresContinuationEvaluationWhenExecutionBlocked() {
        return false;
    }

    /** Optional actor-local proposal eligibility guard for goal-aware paths. */
    default boolean allowsGoalProposal(GoalProposal proposal, AgentRuntimeContext context) {
        return true;
    }

    /** Compatibility-only pause check; goal-aware risk recovery owns the new path. */
    default boolean riskPauseResolved(AgentRuntimeContext context) {
        return false;
    }

    record GoalProposal(GoalType goalType, int targetDeltaShares, String reasonCategory) {
        public GoalProposal {
            goalType = Objects.requireNonNull(goalType, "goalType");
            if (targetDeltaShares <= 0) {
                throw new IllegalArgumentException("targetDeltaShares must be positive");
            }
            reasonCategory = reasonCategory == null ? "" : reasonCategory.strip();
        }
    }

    record ContinuationDecision(
            Outcome outcome,
            GoalTerminationReason terminationReason,
            String reason,
            String reasonCode) {
        public enum Outcome {
            CONTINUE,
            INVALIDATE,
            EXPIRE
        }

        public ContinuationDecision {
            outcome = Objects.requireNonNull(outcome, "outcome");
            if (outcome == Outcome.CONTINUE && terminationReason != null) {
                throw new IllegalArgumentException(
                        "continue decision must not carry a termination reason");
            }
            if (outcome != Outcome.CONTINUE && terminationReason == null) {
                throw new IllegalArgumentException(
                        "terminal continuation decision requires a termination reason");
            }
            reason = reason == null ? "" : reason.strip();
            reasonCode = reasonCode == null ? "" : reasonCode.strip();
        }

        public static ContinuationDecision continueDecision() {
            return new ContinuationDecision(Outcome.CONTINUE, null, "", "CONTINUE");
        }

        public static ContinuationDecision invalidate(
                GoalTerminationReason reason, String message, String reasonCode) {
            return new ContinuationDecision(
                    Outcome.INVALIDATE, Objects.requireNonNull(reason, "reason"),
                    message, reasonCode);
        }

        public static ContinuationDecision expire(
                GoalTerminationReason reason, String message, String reasonCode) {
            return new ContinuationDecision(
                    Outcome.EXPIRE, Objects.requireNonNull(reason, "reason"),
                    message, reasonCode);
        }
    }
}
