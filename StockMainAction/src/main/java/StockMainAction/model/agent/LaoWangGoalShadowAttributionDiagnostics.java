package StockMainAction.model.agent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Bounded streaming attribution collector for the Lao Wang shadow runtime.
 * It owns counters and capped samples only; it never retains a full tick
 * history or participates in Goal/execution decisions.
 */
final class LaoWangGoalShadowAttributionDiagnostics {
    private static final int MAX_SAMPLES = 256;

    private final EnumMap<GoalAttributionReason, Long> primaryReasons =
            new EnumMap<>(GoalAttributionReason.class);
    private final EnumMap<GoalAttributionReason, Long> secondaryReasons =
            new EnumMap<>(GoalAttributionReason.class);
    private final EnumMap<ShadowGoalState, Long> terminalStates =
            new EnumMap<>(ShadowGoalState.class);
    private final Deque<Integer> opportunityTimeToCreate = new ArrayDeque<>();
    private final Deque<GoalShadowAttributionSnapshot.GoalOpportunityEpisode> opportunityEpisodes =
            new ArrayDeque<>();
    private final Deque<GoalShadowAttributionSnapshot.GoalLifetimeSample> goalLifetimes =
            new ArrayDeque<>();
    private final Deque<Integer> candidateNoGoalDurations = new ArrayDeque<>();
    private final Deque<Integer> noGoalDurations = new ArrayDeque<>();

    private long uncertaintyTicks;
    private long decisionRelevantUncertaintyTicks;
    private long uncertaintyBlockedDecisionTicks;
    private long primaryUncertainTicks;
    private long corroborationUncertainTicks;
    private long conflictUncertainTicks;
    private long staleContextTicks;
    private long missingOptionalContextTicks;
    private long liquidityUnknownTicks;
    private long liquidityUnknownDecisionRelevantTicks;
    private long liquidityUnknownBlockedCreateTicks;
    private long liquidityUnknownBlockedInvalidateTicks;
    private long saturatedBuyingPressureTicks;
    private long saturatedPressureDecisionRelevantTicks;
    private long saturatedPressureSoleGoalDecision;
    private long ticksWithBuildAccountCandidate;
    private long ticksWithReduceAccountCandidate;
    private long ticksWithNoAccountCandidate;
    private long noCashTicks;
    private long noSharesTicks;
    private long openOrderObstructionTicks;
    private long marketInvalidTicks;
    private long noGoalCandidateTicks;
    private long noGoalAllTicks;
    private long buildPrimaryEligibleTicks;
    private long buildCorroborationEligibleTicks;
    private long buildBothEligibleTicks;
    private long reducePrimaryEligibleTicks;
    private long reduceCorroborationEligibleTicks;
    private long reduceBothEligibleTicks;
    private long createStreakQualifiedTicks;
    private long createWindowQualifiedTicks;
    private long createDecisions;
    private long invalidateContradictionEligibleTicks;
    private long invalidateStreakQualifiedTicks;
    private long invalidateWindowQualifiedTicks;
    private long invalidateNoProgressTicks;
    private long invalidateDecisions;
    private long opportunityEpisodeCount;
    private long opportunityConvertedToCreate;
    private long opportunityExpiredWithoutCreate;
    private long directionReversals;
    private int noGoalStartTick = -1;
    private int candidateNoGoalStartTick = -1;
    private int lastTick = -1;
    private GoalType lastCreatedGoalType;
    private String lastTerminalGoalId;
    private OpportunityState opportunity;

    void reset() {
        primaryReasons.clear();
        secondaryReasons.clear();
        terminalStates.clear();
        opportunityTimeToCreate.clear();
        opportunityEpisodes.clear();
        goalLifetimes.clear();
        candidateNoGoalDurations.clear();
        noGoalDurations.clear();
        uncertaintyTicks = 0;
        decisionRelevantUncertaintyTicks = 0;
        uncertaintyBlockedDecisionTicks = 0;
        primaryUncertainTicks = 0;
        corroborationUncertainTicks = 0;
        conflictUncertainTicks = 0;
        staleContextTicks = 0;
        missingOptionalContextTicks = 0;
        liquidityUnknownTicks = 0;
        liquidityUnknownDecisionRelevantTicks = 0;
        liquidityUnknownBlockedCreateTicks = 0;
        liquidityUnknownBlockedInvalidateTicks = 0;
        saturatedBuyingPressureTicks = 0;
        saturatedPressureDecisionRelevantTicks = 0;
        saturatedPressureSoleGoalDecision = 0;
        ticksWithBuildAccountCandidate = 0;
        ticksWithReduceAccountCandidate = 0;
        ticksWithNoAccountCandidate = 0;
        noCashTicks = 0;
        noSharesTicks = 0;
        openOrderObstructionTicks = 0;
        marketInvalidTicks = 0;
        noGoalCandidateTicks = 0;
        noGoalAllTicks = 0;
        buildPrimaryEligibleTicks = 0;
        buildCorroborationEligibleTicks = 0;
        buildBothEligibleTicks = 0;
        reducePrimaryEligibleTicks = 0;
        reduceCorroborationEligibleTicks = 0;
        reduceBothEligibleTicks = 0;
        createStreakQualifiedTicks = 0;
        createWindowQualifiedTicks = 0;
        createDecisions = 0;
        invalidateContradictionEligibleTicks = 0;
        invalidateStreakQualifiedTicks = 0;
        invalidateWindowQualifiedTicks = 0;
        invalidateNoProgressTicks = 0;
        invalidateDecisions = 0;
        opportunityEpisodeCount = 0;
        opportunityConvertedToCreate = 0;
        opportunityExpiredWithoutCreate = 0;
        directionReversals = 0;
        noGoalStartTick = -1;
        candidateNoGoalStartTick = -1;
        lastTick = -1;
        lastCreatedGoalType = null;
        lastTerminalGoalId = null;
        opportunity = null;
    }

    void record(GoalShadowTrace point) {
        lastTick = point.tick();
        GoalDecision decision = point.decision();
        GoalEvidenceAssessment assessment = point.assessment();
        GoalDecisionAttribution attribution = point.attribution();
        GoalType candidateType = assessment.candidateGoalType();

        if (decision.operation() == GoalDecisionOperation.NO_GOAL) {
            noGoalAllTicks++;
            if (attribution.accountCandidate()) {
                noGoalCandidateTicks++;
            }
            addReason(primaryReasons, attribution.primaryReason());
            attribution.secondaryReasons().forEach(reason -> addReason(secondaryReasons, reason));
        }

        recordUncertainty(attribution, decision);
        recordAccount(point, candidateType);
        recordEvidence(candidateType, assessment);
        recordFunnels(decision, attribution);
        recordNoGoalEpisode(decision, attribution, point.tick());
        recordOpportunity(point);
        recordLifecycle(point);

        if (decision.operation() == GoalDecisionOperation.CREATE) {
            createDecisions++;
            if (candidateType != null && lastCreatedGoalType != null
                    && candidateType != lastCreatedGoalType) {
                directionReversals++;
            }
            if (candidateType != null) lastCreatedGoalType = candidateType;
        }
        if (decision.operation() == GoalDecisionOperation.INVALIDATE) invalidateDecisions++;
    }

    GoalShadowAttributionSnapshot snapshot() {
        List<GoalShadowAttributionSnapshot.GoalOpportunityEpisode> episodes =
                new ArrayList<>(opportunityEpisodes);
        if (opportunity != null && lastTick >= opportunity.startTick) {
            episodes.add(opportunity.toEpisode(lastTick, true, false));
        }
        while (episodes.size() > MAX_SAMPLES) episodes.remove(0);
        int openNoGoalDuration = noGoalStartTick < 0 || lastTick < noGoalStartTick
                ? 0 : lastTick - noGoalStartTick + 1;
        int openCandidateDuration = candidateNoGoalStartTick < 0 || lastTick < candidateNoGoalStartTick
                ? 0 : lastTick - candidateNoGoalStartTick + 1;
        return new GoalShadowAttributionSnapshot(
                primaryReasons, secondaryReasons, uncertaintyTicks,
                decisionRelevantUncertaintyTicks, uncertaintyBlockedDecisionTicks,
                primaryUncertainTicks, corroborationUncertainTicks, conflictUncertainTicks,
                staleContextTicks, missingOptionalContextTicks, liquidityUnknownTicks,
                liquidityUnknownDecisionRelevantTicks, liquidityUnknownBlockedCreateTicks,
                liquidityUnknownBlockedInvalidateTicks, saturatedBuyingPressureTicks,
                saturatedPressureDecisionRelevantTicks, saturatedPressureSoleGoalDecision,
                ticksWithBuildAccountCandidate, ticksWithReduceAccountCandidate,
                ticksWithNoAccountCandidate, noCashTicks, noSharesTicks,
                openOrderObstructionTicks, marketInvalidTicks, noGoalCandidateTicks,
                noGoalAllTicks, buildPrimaryEligibleTicks, buildCorroborationEligibleTicks,
                buildBothEligibleTicks, reducePrimaryEligibleTicks,
                reduceCorroborationEligibleTicks, reduceBothEligibleTicks,
                createStreakQualifiedTicks, createWindowQualifiedTicks, createDecisions,
                invalidateContradictionEligibleTicks, invalidateStreakQualifiedTicks,
                invalidateWindowQualifiedTicks, invalidateNoProgressTicks, invalidateDecisions,
                opportunityEpisodeCount, opportunityConvertedToCreate,
                opportunityExpiredWithoutCreate, opportunity == null ? 0 : 1,
                List.copyOf(opportunityTimeToCreate), List.copyOf(episodes),
                List.copyOf(goalLifetimes), terminalStates,
                List.copyOf(candidateNoGoalDurations), List.copyOf(noGoalDurations),
                openNoGoalDuration, openCandidateDuration, directionReversals);
    }

    private void recordUncertainty(
            GoalDecisionAttribution attribution, GoalDecision decision) {
        if (attribution.uncertaintyObserved()) uncertaintyTicks++;
        if (attribution.decisionRelevantUncertainty()) decisionRelevantUncertaintyTicks++;
        if (attribution.uncertaintyBlockedDecision()) uncertaintyBlockedDecisionTicks++;
        if (attribution.primaryUncertain()) primaryUncertainTicks++;
        if (attribution.corroborationUncertain()) corroborationUncertainTicks++;
        if (attribution.conflictUncertain()) conflictUncertainTicks++;
        if (attribution.staleContext()) staleContextTicks++;
        if (attribution.missingOptionalContext()) missingOptionalContextTicks++;
        if (attribution.liquidityUnknown()) {
            liquidityUnknownTicks++;
            if (attribution.liquidityDecisionRelevant()) {
                liquidityUnknownDecisionRelevantTicks++;
            }
            if (attribution.liquidityDecisionRelevant()
                    && decision.operation() == GoalDecisionOperation.NO_GOAL) {
                liquidityUnknownBlockedCreateTicks++;
            }
            if (attribution.liquidityDecisionRelevant()
                    && decision.operation() == GoalDecisionOperation.INVALIDATE) {
                liquidityUnknownBlockedInvalidateTicks++;
            }
        }
        if (attribution.saturatedBuyingPressure()) {
            saturatedBuyingPressureTicks++;
            if (attribution.bothEvidenceEligible()) saturatedPressureDecisionRelevantTicks++;
            GoalEvidenceAssessment assessment = decision.assessment();
            if ((decision.operation() == GoalDecisionOperation.CREATE
                    || decision.operation() == GoalDecisionOperation.INVALIDATE)
                    && !assessment.primarySupport() && !assessment.primaryContradiction()) {
                saturatedPressureSoleGoalDecision++;
            }
        }
    }

    private void recordAccount(GoalShadowTrace point, GoalType candidateType) {
        switch (point.candidateFeasibility()) {
            case NO_ACCOUNT_CANDIDATE -> ticksWithNoAccountCandidate++;
            default -> {
                if (candidateType == GoalType.BUILD_POSITION) ticksWithBuildAccountCandidate++;
                if (candidateType == GoalType.REDUCE_POSITION) ticksWithReduceAccountCandidate++;
            }
        }
        switch (point.candidateFeasibility()) {
            case NO_CASH_CAPACITY -> noCashTicks++;
            case NO_SETTLED_SHARES -> noSharesTicks++;
            case INVALID_MARKET -> marketInvalidTicks++;
            default -> { }
        }
        if (point.openOrderExecutionAssessment().legacyCandidateWouldObstruct()
                || point.candidateFeasibility()
                == LaoWangGoalDecisionCoordinator.CandidateFeasibility.OPEN_ORDER_OBSTRUCTION) {
            openOrderObstructionTicks++;
        }
    }

    private void recordEvidence(GoalType candidateType, GoalEvidenceAssessment assessment) {
        if (candidateType == GoalType.BUILD_POSITION) {
            if (assessment.primarySupport()) buildPrimaryEligibleTicks++;
            if (assessment.corroboratingSupport()) buildCorroborationEligibleTicks++;
            if (assessment.primarySupport() && assessment.corroboratingSupport()) {
                buildBothEligibleTicks++;
            }
        } else if (candidateType == GoalType.REDUCE_POSITION) {
            if (assessment.primarySupport()) reducePrimaryEligibleTicks++;
            if (assessment.corroboratingSupport()) reduceCorroborationEligibleTicks++;
            if (assessment.primarySupport() && assessment.corroboratingSupport()) {
                reduceBothEligibleTicks++;
            }
        }
    }

    private void recordFunnels(GoalDecision decision, GoalDecisionAttribution attribution) {
        if (attribution.createStreakQualified()) createStreakQualifiedTicks++;
        if (attribution.createWindowQualified()) createWindowQualifiedTicks++;
        if (attribution.contradictionEligible()) invalidateContradictionEligibleTicks++;
        if (attribution.invalidateStreakQualified()) invalidateStreakQualifiedTicks++;
        if (attribution.invalidateWindowQualified()) invalidateWindowQualifiedTicks++;
        if (attribution.contradictionEligible() && attribution.settledNoProgress()) {
            invalidateNoProgressTicks++;
        }
    }

    private void recordNoGoalEpisode(
            GoalDecision decision, GoalDecisionAttribution attribution, int tick) {
        if (decision.operation() == GoalDecisionOperation.NO_GOAL) {
            if (noGoalStartTick < 0) noGoalStartTick = tick;
            if (attribution.accountCandidate()) {
                if (candidateNoGoalStartTick < 0) candidateNoGoalStartTick = tick;
            } else {
                closeCandidateNoGoal(tick - 1);
            }
            return;
        }
        closeNoGoal(tick - 1);
        closeCandidateNoGoal(tick - 1);
    }

    private void recordOpportunity(GoalShadowTrace point) {
        GoalEvidenceAssessment assessment = point.assessment();
        GoalDecisionAttribution attribution = point.attribution();
        GoalType type = assessment.candidateGoalType();
        boolean eligible = assessment.currentGoalType() == null
                && attribution.bothEvidenceEligible();
        if (opportunity != null && (!eligible || opportunity.goalType() != type)) {
            closeOpportunity(point.tick() - 1, false);
        }
        if (!eligible || type == null) return;
        if (opportunity == null) {
            opportunity = new OpportunityState(type, point.tick());
            opportunityEpisodeCount++;
        }
        opportunity.reachedStreak |= attribution.createStreakQualified();
        opportunity.reachedWindow |= attribution.createWindowQualified();
        if (point.decision().operation() == GoalDecisionOperation.CREATE) {
            closeOpportunity(point.tick(), true);
        }
    }

    private void recordLifecycle(GoalShadowTrace point) {
        ShadowGoal goal = point.shadowGoal();
        if (goal == null || !goal.state().terminal()
                || lastTerminalGoalId != null && lastTerminalGoalId.equals(goal.goalId())) return;
        lastTerminalGoalId = goal.goalId();
        terminalStates.merge(goal.state(), 1L, Long::sum);
        addSample(goalLifetimes, new GoalShadowAttributionSnapshot.GoalLifetimeSample(
                goal.goalId(), goal.goalType(), goal.state(), goal.createdTick(),
                point.tick(), goal.activeLifetimeTicks(point.tick())));
    }

    private void closeOpportunity(int endTick, boolean converted) {
        if (opportunity == null) return;
        int end = Math.max(opportunity.startTick, endTick);
        GoalShadowAttributionSnapshot.GoalOpportunityEpisode episode =
                opportunity.toEpisode(end, false, converted);
        addSample(opportunityEpisodes, episode);
        if (converted) {
            opportunityConvertedToCreate++;
            addSample(opportunityTimeToCreate, end - opportunity.startTick);
        } else {
            opportunityExpiredWithoutCreate++;
        }
        opportunity = null;
    }

    private void closeNoGoal(int endTick) {
        if (noGoalStartTick < 0) return;
        int end = Math.max(noGoalStartTick, endTick);
        addSample(noGoalDurations, end - noGoalStartTick + 1);
        noGoalStartTick = -1;
    }

    private void closeCandidateNoGoal(int endTick) {
        if (candidateNoGoalStartTick >= 0) {
            int end = Math.max(candidateNoGoalStartTick, endTick);
            addSample(candidateNoGoalDurations, end - candidateNoGoalStartTick + 1);
        }
        candidateNoGoalStartTick = -1;
    }

    private static void addReason(
            Map<GoalAttributionReason, Long> target, GoalAttributionReason reason) {
        if (reason == null || reason == GoalAttributionReason.NONE) {
            throw new IllegalStateException("NO_GOAL attribution must have one typed primary reason");
        }
        target.merge(reason, 1L, Long::sum);
    }

    private static <T> void addSample(Deque<T> target, T value) {
        target.addLast(value);
        while (target.size() > MAX_SAMPLES) target.removeFirst();
    }

    private static final class OpportunityState {
        private final GoalType goalType;
        private final int startTick;
        private boolean reachedStreak;
        private boolean reachedWindow;

        private OpportunityState(GoalType goalType, int startTick) {
            this.goalType = goalType;
            this.startTick = startTick;
        }

        private GoalType goalType() { return goalType; }
        private int startTick() { return startTick; }

        private GoalShadowAttributionSnapshot.GoalOpportunityEpisode toEpisode(
                int endTick, boolean open, boolean converted) {
            int end = Math.max(startTick, endTick);
            return new GoalShadowAttributionSnapshot.GoalOpportunityEpisode(
                    goalType, startTick, end, end - startTick + 1,
                    converted, !converted && !open, open, reachedStreak, reachedWindow);
        }
    }
}
