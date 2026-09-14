package StockMainAction.model.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Immutable typed explanation attached to one shadow decision.
 *
 * <p>Only NO_GOAL decisions carry a primary reason.  The reason list is
 * ordered by the fixed policy precedence and is bounded so diagnostics never
 * become a second history store.</p>
 */
public record GoalDecisionAttribution(
        GoalAttributionReason primaryReason,
        List<GoalAttributionReason> secondaryReasons,
        boolean uncertaintyObserved,
        boolean decisionRelevantUncertainty,
        boolean uncertaintyBlockedDecision,
        boolean primaryUncertain,
        boolean corroborationUncertain,
        boolean conflictUncertain,
        boolean staleContext,
        boolean missingOptionalContext,
        boolean liquidityUnknown,
        boolean liquidityDecisionRelevant,
        boolean saturatedBuyingPressure,
        boolean accountCandidate,
        boolean buildAccountCandidate,
        boolean reduceAccountCandidate,
        boolean bothEvidenceEligible,
        boolean createStreakQualified,
        boolean createWindowQualified,
        boolean contradictionEligible,
        boolean invalidateStreakQualified,
        boolean invalidateWindowQualified,
        boolean settledNoProgress) {

    public GoalDecisionAttribution {
        primaryReason = Objects.requireNonNull(primaryReason, "primaryReason");
        secondaryReasons = bounded(secondaryReasons);
        if (primaryReason == GoalAttributionReason.NONE
                && !secondaryReasons.isEmpty()) {
            throw new IllegalArgumentException("non-decision attribution cannot carry blockers");
        }
    }

    public static GoalDecisionAttribution classify(
            GoalDecision decision, LaoWangGoalDecisionCoordinator.CandidateFeasibility feasibility) {
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(feasibility, "feasibility");
        GoalEvidenceAssessment assessment = decision.assessment();
        GoalEvidenceState state = decision.evidenceState();
        boolean accountCandidate = feasibility != LaoWangGoalDecisionCoordinator.CandidateFeasibility.NO_ACCOUNT_CANDIDATE
                && assessment.candidateGoalType() != null;
        boolean buildCandidate = accountCandidate
                && assessment.candidateGoalType() == GoalType.BUILD_POSITION;
        boolean reduceCandidate = accountCandidate
                && assessment.candidateGoalType() == GoalType.REDUCE_POSITION;
        boolean primaryUncertain = assessment.primaryAvailability().uncertain();
        boolean corroborationUncertain = assessment.corroboratingAvailability().uncertain();
        boolean conflictUncertain = assessment.conflictState() == GoalConflictState.UNCERTAIN;
        boolean staleContext = assessment.primaryAvailability().stale()
                || assessment.corroboratingAvailability().stale()
                || assessment.inversePrimaryAvailability().stale()
                || assessment.liquidityAvailability().stale();
        boolean missingOptionalContext = assessment.liquidityAvailability()
                == GoalEvidenceAvailability.ABSENT;
        boolean liquidityUnknown = assessment.liquidityUncertain();
        boolean bothEvidenceEligible = feasibility
                == LaoWangGoalDecisionCoordinator.CandidateFeasibility.ELIGIBLE
                && assessment.primarySupport() && assessment.corroboratingSupport()
                && assessment.conflictState() == GoalConflictState.NONE
                && !assessment.staleOnly() && !assessment.retiredOnly();
        boolean createStreakQualified = bothEvidenceEligible
                && state.supportStreak() >= LaoWangGoalDecisionCoordinator.CREATE_SUPPORT_STREAK;
        boolean createWindowQualified = bothEvidenceEligible
                && state.supportCountWindow() >= LaoWangGoalDecisionCoordinator.MIN_CREATE_SUPPORT_COUNT;
        boolean contradictionEligible = assessment.invalidateEvidenceEligible();
        boolean invalidateStreakQualified = contradictionEligible
                && state.contradictionStreak()
                >= LaoWangGoalDecisionCoordinator.INVALIDATE_CONTRADICTION_STREAK;
        boolean invalidateWindowQualified = contradictionEligible
                && state.contradictionCountWindow()
                >= LaoWangGoalDecisionCoordinator.MIN_INVALIDATE_CONTRADICTION_COUNT;
        boolean settledNoProgress = state.ticksSinceMeaningfulSettledProgress()
                >= LaoWangGoalDecisionCoordinator.NO_PROGRESS_MIN_TICKS;
        boolean uncertaintyObserved = assessment.uncertainty();

        List<GoalAttributionReason> ordered = orderedReasons(
                decision, feasibility, assessment, state, primaryUncertain,
                corroborationUncertain, conflictUncertain, liquidityUnknown,
                settledNoProgress);
        GoalAttributionReason primaryReason = decision.operation() == GoalDecisionOperation.NO_GOAL
                ? ordered.get(0) : GoalAttributionReason.NONE;
        List<GoalAttributionReason> secondary = decision.operation() == GoalDecisionOperation.NO_GOAL
                ? ordered.subList(1, ordered.size()) : List.of();
        boolean decisionRelevantUncertainty = decision.operation() == GoalDecisionOperation.NO_GOAL
                && (primaryReason == GoalAttributionReason.PRIMARY_UNCERTAIN
                || primaryReason == GoalAttributionReason.CORROBORATION_UNCERTAIN
                || primaryReason == GoalAttributionReason.CONFLICT
                || primaryReason == GoalAttributionReason.PRIMARY_NOT_ACTIVE
                || primaryReason == GoalAttributionReason.CORROBORATION_NOT_ACTIVE)
                && (primaryUncertain || corroborationUncertain || conflictUncertain || staleContext);
        boolean uncertaintyBlockedDecision = decisionRelevantUncertainty;
        boolean liquidityDecisionRelevant = decision.operation() == GoalDecisionOperation.NO_GOAL
                && primaryReason == GoalAttributionReason.LIQUIDITY_CONTEXT_UNCERTAIN;
        return new GoalDecisionAttribution(primaryReason, secondary, uncertaintyObserved,
                decisionRelevantUncertainty, uncertaintyBlockedDecision, primaryUncertain,
                corroborationUncertain, conflictUncertain, staleContext,
                missingOptionalContext, liquidityUnknown, liquidityDecisionRelevant,
                assessment.saturatedBuyingPressure(), accountCandidate, buildCandidate,
                reduceCandidate, bothEvidenceEligible, createStreakQualified,
                createWindowQualified, contradictionEligible, invalidateStreakQualified,
                invalidateWindowQualified, settledNoProgress);
    }

    private static List<GoalAttributionReason> orderedReasons(
            GoalDecision decision,
            LaoWangGoalDecisionCoordinator.CandidateFeasibility feasibility,
            GoalEvidenceAssessment assessment,
            GoalEvidenceState state,
            boolean primaryUncertain,
            boolean corroborationUncertain,
            boolean conflictUncertain,
            boolean liquidityUnknown,
            boolean settledNoProgress) {
        List<GoalAttributionReason> reasons = new ArrayList<>();
        add(reasons, accountReason(feasibility));
        if (riskBlocked(decision.riskAssessment())) add(reasons, GoalAttributionReason.RISK_BLOCK);
        if (assessment.conflictState() != GoalConflictState.NONE || conflictUncertain) {
            add(reasons, GoalAttributionReason.CONFLICT);
        }
        if (assessment.primaryContradiction()) {
            add(reasons, GoalAttributionReason.PRIMARY_CONTRADICTION);
        } else if (primaryUncertain) {
            add(reasons, GoalAttributionReason.PRIMARY_UNCERTAIN);
        } else if (assessment.primaryAvailability() == GoalEvidenceAvailability.ABSENT) {
            add(reasons, GoalAttributionReason.PRIMARY_ABSENT);
        } else if (!assessment.primaryAvailability().active() && !assessment.primarySupport()) {
            add(reasons, GoalAttributionReason.PRIMARY_NOT_ACTIVE);
        }
        if (corroborationUncertain) {
            add(reasons, GoalAttributionReason.CORROBORATION_UNCERTAIN);
        } else if (assessment.corroboratingAvailability() == GoalEvidenceAvailability.ABSENT) {
            add(reasons, GoalAttributionReason.CORROBORATION_ABSENT);
        } else if (!assessment.corroboratingAvailability().active()
                && !assessment.corroboratingSupport()) {
            add(reasons, GoalAttributionReason.CORROBORATION_NOT_ACTIVE);
        }
        if (assessment.createEvidenceEligible()
                && state.supportStreak() < LaoWangGoalDecisionCoordinator.CREATE_SUPPORT_STREAK) {
            add(reasons, GoalAttributionReason.PERSISTENCE_STREAK_NOT_MET);
        } else if (assessment.createEvidenceEligible()
                && state.supportCountWindow()
                < LaoWangGoalDecisionCoordinator.MIN_CREATE_SUPPORT_COUNT) {
            add(reasons, GoalAttributionReason.PERSISTENCE_WINDOW_NOT_MET);
        }
        if (decision.reason() == GoalDecisionReason.SAME_DIRECTION_COOLDOWN) {
            add(reasons, GoalAttributionReason.SAME_DIRECTION_COOLDOWN);
        }
        if (decision.reason() == GoalDecisionReason.CROSS_DIRECTION_STABILIZATION) {
            add(reasons, GoalAttributionReason.CROSS_DIRECTION_STABILIZING);
        }
        if (liquidityUnknown) add(reasons, GoalAttributionReason.LIQUIDITY_CONTEXT_UNCERTAIN);
        if (reasons.isEmpty()) add(reasons, GoalAttributionReason.OTHER_TYPED_REASON);
        return List.copyOf(reasons);
    }

    private static GoalAttributionReason accountReason(
            LaoWangGoalDecisionCoordinator.CandidateFeasibility feasibility) {
        return switch (feasibility) {
            case NO_ACCOUNT_CANDIDATE -> GoalAttributionReason.ACCOUNT_CANDIDATE_ABSENT;
            case NO_CASH_CAPACITY -> GoalAttributionReason.ACCOUNT_NO_CASH;
            case NO_SETTLED_SHARES -> GoalAttributionReason.ACCOUNT_NO_SHARES;
            case OPEN_ORDER_OBSTRUCTION -> GoalAttributionReason.OPEN_ORDER_OBSTRUCTION;
            case INVALID_MARKET -> GoalAttributionReason.MARKET_INVALID;
            case ACCOUNT_INFEASIBLE -> GoalAttributionReason.ACCOUNT_INFEASIBLE;
            case ELIGIBLE -> null;
        };
    }

    private static boolean riskBlocked(StockMainAction.model.agent.policy.RiskAssessment risk) {
        return risk != null && (risk.riskActive() || risk.defensiveRequired()
                || risk.fallbackActive() || risk.state()
                == StockMainAction.model.agent.policy.RiskAssessment.State.DEFENSIVE);
    }

    private static void add(List<GoalAttributionReason> reasons, GoalAttributionReason reason) {
        if (reason != null && reason != GoalAttributionReason.NONE && !reasons.contains(reason)) {
            reasons.add(reason);
        }
    }

    private static List<GoalAttributionReason> bounded(List<GoalAttributionReason> values) {
        if (values == null || values.isEmpty()) return List.of();
        return values.stream().filter(Objects::nonNull).distinct().limit(8).toList();
    }
}
