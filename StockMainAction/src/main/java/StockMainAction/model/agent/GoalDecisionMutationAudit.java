package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Actor-private audit that reconciles typed Goal decisions with the single
 * actual Goal mutation target. It does not make lifecycle decisions.
 */
public final class GoalDecisionMutationAudit {
    private long createDecisions;
    private long invalidateDecisions;
    private long pauseDecisions;
    private long resumeDecisions;
    private long completionDecisions;
    private long actualCreates;
    private long actualInvalidations;
    private long actualPauses;
    private long actualResumes;
    private long actualCompletions;
    private long pendingCreates;
    private long createMismatches;
    private long invalidateMismatches;
    private long pauseMismatches;
    private long resumeMismatches;
    private long completionMismatches;
    private long unexpectedMutations;

    public synchronized void reset() {
        createDecisions = 0;
        invalidateDecisions = 0;
        pauseDecisions = 0;
        resumeDecisions = 0;
        completionDecisions = 0;
        actualCreates = 0;
        actualInvalidations = 0;
        actualPauses = 0;
        actualResumes = 0;
        actualCompletions = 0;
        pendingCreates = 0;
        createMismatches = 0;
        invalidateMismatches = 0;
        pauseMismatches = 0;
        resumeMismatches = 0;
        completionMismatches = 0;
        unexpectedMutations = 0;
    }

    public synchronized void recordDecision(
            GoalDecision decision,
            LaoWangActualGoalMutationAdapter.MutationResult mutation) {
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(mutation, "mutation");
        switch (decision.operation()) {
            case CREATE -> {
                createDecisions++;
                if (mutation.kind() == LaoWangActualGoalMutationAdapter.MutationKind.CREATE_SCHEDULED) {
                    pendingCreates++;
                } else {
                    createMismatches++;
                    if (mutation.kind() != LaoWangActualGoalMutationAdapter.MutationKind.NONE) {
                        unexpectedMutations++;
                    }
                }
            }
            case INVALIDATE -> {
                invalidateDecisions++;
                if (mutation.kind() == LaoWangActualGoalMutationAdapter.MutationKind.INVALIDATED) {
                    actualInvalidations++;
                } else {
                    invalidateMismatches++;
                }
            }
            case PAUSE -> {
                pauseDecisions++;
                if (mutation.kind() == LaoWangActualGoalMutationAdapter.MutationKind.PAUSED) {
                    actualPauses++;
                } else {
                    pauseMismatches++;
                }
            }
            case RESUME -> {
                resumeDecisions++;
                if (mutation.kind() == LaoWangActualGoalMutationAdapter.MutationKind.RESUMED) {
                    actualResumes++;
                } else {
                    resumeMismatches++;
                }
            }
            case KEEP -> {
                if (decision.reason() == GoalDecisionReason.COMPLETED) {
                    completionDecisions++;
                    if (mutation.kind() == LaoWangActualGoalMutationAdapter.MutationKind.COMPLETED) {
                        actualCompletions++;
                    } else {
                        completionMismatches++;
                    }
                } else if (mutation.mutated()) {
                    unexpectedMutations++;
                }
            }
            case NO_GOAL -> {
                if (mutation.mutated()) unexpectedMutations++;
            }
            case REPLACE -> unexpectedMutations++;
        }
        if (mutation.contractMismatch()) unexpectedMutations++;
    }

    /** Reconciles the delayed CREATE when the T+1 boundary activates it. */
    public synchronized void recordActivatedCreate(boolean activated) {
        if (activated && pendingCreates > 0) {
            pendingCreates--;
            actualCreates++;
        } else if (activated) {
            createMismatches++;
        }
    }

    /** A pending CREATE is intentionally parked when leaving GOAL_AWARE. */
    public synchronized void cancelPendingCreate() {
        if (pendingCreates > 0) pendingCreates--;
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(
                createDecisions, invalidateDecisions, pauseDecisions, resumeDecisions,
                completionDecisions, actualCreates, actualInvalidations, actualPauses,
                actualResumes, actualCompletions, pendingCreates, createMismatches,
                invalidateMismatches, pauseMismatches, resumeMismatches,
                completionMismatches, unexpectedMutations);
    }

    public record Snapshot(
            long createDecisions,
            long invalidateDecisions,
            long pauseDecisions,
            long resumeDecisions,
            long completionDecisions,
            long actualCreates,
            long actualInvalidations,
            long actualPauses,
            long actualResumes,
            long actualCompletions,
            long pendingCreates,
            long createMismatches,
            long invalidateMismatches,
            long pauseMismatches,
            long resumeMismatches,
            long completionMismatches,
            long unexpectedMutations) {
        public long totalMismatches() {
            return createMismatches + invalidateMismatches + pauseMismatches
                    + resumeMismatches + completionMismatches + unexpectedMutations;
        }
    }
}
