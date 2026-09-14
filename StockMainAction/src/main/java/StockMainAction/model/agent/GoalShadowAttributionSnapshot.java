package StockMainAction.model.agent;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Bounded, actor-private attribution aggregates for Phase2C.5.1.
 *
 * <p>This is diagnostics data only. It contains counters and capped samples,
 * never the complete tick history and never a writable domain object.</p>
 */
public record GoalShadowAttributionSnapshot(
        Map<GoalAttributionReason, Long> primaryNoGoalReasonCounts,
        Map<GoalAttributionReason, Long> secondaryNoGoalReasonCounts,
        long uncertaintyTicks,
        long decisionRelevantUncertaintyTicks,
        long uncertaintyBlockedDecisionTicks,
        long primaryUncertainTicks,
        long corroborationUncertainTicks,
        long conflictUncertainTicks,
        long staleContextTicks,
        long missingOptionalContextTicks,
        long liquidityUnknownTicks,
        long liquidityUnknownDecisionRelevantTicks,
        long liquidityUnknownBlockedCreateTicks,
        long liquidityUnknownBlockedInvalidateTicks,
        long saturatedBuyingPressureTicks,
        long saturatedPressureDecisionRelevantTicks,
        long saturatedPressureSoleGoalDecision,
        long ticksWithBuildAccountCandidate,
        long ticksWithReduceAccountCandidate,
        long ticksWithNoAccountCandidate,
        long noCashTicks,
        long noSharesTicks,
        long openOrderObstructionTicks,
        long marketInvalidTicks,
        long noGoalCandidateTicks,
        long noGoalAllTicks,
        long buildPrimaryEligibleTicks,
        long buildCorroborationEligibleTicks,
        long buildBothEligibleTicks,
        long reducePrimaryEligibleTicks,
        long reduceCorroborationEligibleTicks,
        long reduceBothEligibleTicks,
        long createStreakQualifiedTicks,
        long createWindowQualifiedTicks,
        long createDecisions,
        long invalidateContradictionEligibleTicks,
        long invalidateStreakQualifiedTicks,
        long invalidateWindowQualifiedTicks,
        long invalidateNoProgressTicks,
        long invalidateDecisions,
        long opportunityEpisodeCount,
        long opportunityConvertedToCreate,
        long opportunityExpiredWithoutCreate,
        long openOpportunityEpisodes,
        List<Integer> opportunityTimeToCreate,
        List<GoalOpportunityEpisode> opportunityEpisodes,
        List<GoalLifetimeSample> goalLifetimes,
        Map<ShadowGoalState, Long> terminalStates,
        List<Integer> candidateNoGoalDurations,
        List<Integer> noGoalDurations,
        int openNoGoalDuration,
        int openCandidateNoGoalDuration,
        long directionReversals) {
    private static final int MAX_SAMPLES = 256;

    public GoalShadowAttributionSnapshot {
        primaryNoGoalReasonCounts = copyCounts(primaryNoGoalReasonCounts);
        secondaryNoGoalReasonCounts = copyCounts(secondaryNoGoalReasonCounts);
        terminalStates = copyStates(terminalStates);
        opportunityTimeToCreate = bounded(opportunityTimeToCreate);
        opportunityEpisodes = bounded(opportunityEpisodes);
        goalLifetimes = bounded(goalLifetimes);
        candidateNoGoalDurations = bounded(candidateNoGoalDurations);
        noGoalDurations = bounded(noGoalDurations);
        if (opportunityTimeToCreate.size() > MAX_SAMPLES
                || opportunityEpisodes.size() > MAX_SAMPLES
                || goalLifetimes.size() > MAX_SAMPLES
                || candidateNoGoalDurations.size() > MAX_SAMPLES
                || noGoalDurations.size() > MAX_SAMPLES) {
            throw new IllegalArgumentException("attribution samples must be bounded");
        }
        if (openNoGoalDuration < 0 || openCandidateNoGoalDuration < 0) {
            throw new IllegalArgumentException("open episode durations must not be negative");
        }
        validateCounters();
    }

    public static GoalShadowAttributionSnapshot empty() {
        long z = 0L;
        return new GoalShadowAttributionSnapshot(
                Map.<GoalAttributionReason, Long>of(),
                Map.<GoalAttributionReason, Long>of(),
                z, z, z, z, z, z, z, z, z, z, z, z, z, z,
                z, z, z, z, z, z, z, z, z, z, z, z, z, z,
                z, z, z, z, z, z, z, z, z, z, z, z, z, z,
                List.<Integer>of(),
                List.<GoalOpportunityEpisode>of(),
                List.<GoalLifetimeSample>of(),
                Map.<ShadowGoalState, Long>of(),
                List.<Integer>of(),
                List.<Integer>of(),
                0, 0, z);
    }

    private void validateCounters() {
        long[] values = {
            uncertaintyTicks, decisionRelevantUncertaintyTicks, uncertaintyBlockedDecisionTicks,
            primaryUncertainTicks, corroborationUncertainTicks, conflictUncertainTicks,
            staleContextTicks, missingOptionalContextTicks, liquidityUnknownTicks,
            liquidityUnknownDecisionRelevantTicks, liquidityUnknownBlockedCreateTicks,
            liquidityUnknownBlockedInvalidateTicks, saturatedBuyingPressureTicks,
            saturatedPressureDecisionRelevantTicks, saturatedPressureSoleGoalDecision,
            ticksWithBuildAccountCandidate, ticksWithReduceAccountCandidate,
            ticksWithNoAccountCandidate, noCashTicks, noSharesTicks, openOrderObstructionTicks,
            marketInvalidTicks, noGoalCandidateTicks, noGoalAllTicks,
            buildPrimaryEligibleTicks, buildCorroborationEligibleTicks, buildBothEligibleTicks,
            reducePrimaryEligibleTicks, reduceCorroborationEligibleTicks, reduceBothEligibleTicks,
            createStreakQualifiedTicks, createWindowQualifiedTicks, createDecisions,
            invalidateContradictionEligibleTicks, invalidateStreakQualifiedTicks,
            invalidateWindowQualifiedTicks, invalidateNoProgressTicks, invalidateDecisions,
            opportunityEpisodeCount, opportunityConvertedToCreate,
            opportunityExpiredWithoutCreate, openOpportunityEpisodes, directionReversals
        };
        for (long value : values) {
            if (value < 0) throw new IllegalArgumentException("attribution counter must not be negative");
        }
    }

    private static Map<GoalAttributionReason, Long> copyCounts(
            Map<GoalAttributionReason, Long> values) {
        EnumMap<GoalAttributionReason, Long> copy = new EnumMap<>(GoalAttributionReason.class);
        if (values != null) values.forEach((key, value) -> {
            if (key != null && value != null && value < 0) {
                throw new IllegalArgumentException("attribution count must not be negative");
            }
            if (key != null && value != null && value > 0) copy.put(key, value);
        });
        return Map.copyOf(copy);
    }

    private static Map<ShadowGoalState, Long> copyStates(Map<ShadowGoalState, Long> values) {
        EnumMap<ShadowGoalState, Long> copy = new EnumMap<>(ShadowGoalState.class);
        if (values != null) values.forEach((key, value) -> {
            if (key != null && value != null && value < 0) {
                throw new IllegalArgumentException("terminal count must not be negative");
            }
            if (key != null && value != null && value > 0) copy.put(key, value);
        });
        return Map.copyOf(copy);
    }

    private static <T> List<T> bounded(List<T> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    public record GoalOpportunityEpisode(
            GoalType goalType,
            int startTick,
            int endTick,
            int duration,
            boolean convertedToCreate,
            boolean expiredWithoutCreate,
            boolean openAtSnapshot,
            boolean reachedStreak,
            boolean reachedWindow) {
        public GoalOpportunityEpisode {
            if (goalType == null || startTick < 0 || endTick < startTick || duration < 1) {
                throw new IllegalArgumentException("invalid opportunity episode");
            }
            if (convertedToCreate && expiredWithoutCreate) {
                throw new IllegalArgumentException("opportunity cannot both convert and expire");
            }
        }
    }

    public record GoalLifetimeSample(
            String goalId,
            GoalType goalType,
            ShadowGoalState terminalState,
            int createdTick,
            int terminalTick,
            int duration) {
        public GoalLifetimeSample {
            if (goalId == null || goalId.isBlank() || goalType == null
                    || terminalState == null || !terminalState.terminal()
                    || createdTick < 0 || terminalTick < createdTick || duration < 0) {
                throw new IllegalArgumentException("invalid Goal lifetime sample");
            }
        }

        /**
         * CREATE is emitted one tick before the shadow Goal becomes eligible;
         * the existing createdTick field is the activation-compatible field.
         */
        public int proposalTick() {
            return Math.max(0, createdTick - 1);
        }

        public int activationTick() {
            return createdTick;
        }

        /** Exclusive active lifetime: terminalTick - activationTick. */
        public int activeLifetimeTicks() {
            return duration;
        }

        /** A same-tick terminal means terminalized on the CREATE proposal tick. */
        public boolean terminalizedOnProposalTick() {
            return terminalTick == proposalTick();
        }
    }
}
