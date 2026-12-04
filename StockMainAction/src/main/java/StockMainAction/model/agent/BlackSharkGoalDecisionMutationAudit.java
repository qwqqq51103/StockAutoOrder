package StockMainAction.model.agent;

import java.util.EnumMap;
import java.util.Map;

/**
 * Actor-local audit proving that one shadow Goal decision maps to one bounded
 * private lifecycle mutation.  It is diagnostics/test evidence, not a second
 * lifecycle owner.
 */
public final class BlackSharkGoalDecisionMutationAudit {
    private final EnumMap<GoalDecisionOperation, Long> decisionCounts =
            new EnumMap<>(GoalDecisionOperation.class);
    private final EnumMap<BlackSharkShadowGoalMutationAdapter.MutationKind, Long> mutationCounts =
            new EnumMap<>(BlackSharkShadowGoalMutationAdapter.MutationKind.class);
    private long decisionCount;
    private long mutationCount;
    private long pendingCreateCount;
    private long actualCreateCount;
    private long completionCount;
    private long invalidationCount;
    private long pauseCount;
    private long resumeCount;
    private long contractMismatchCount;
    private long activationMismatchCount;

    public synchronized void reset() {
        decisionCounts.clear();
        mutationCounts.clear();
        decisionCount = 0;
        mutationCount = 0;
        pendingCreateCount = 0;
        actualCreateCount = 0;
        completionCount = 0;
        invalidationCount = 0;
        pauseCount = 0;
        resumeCount = 0;
        contractMismatchCount = 0;
        activationMismatchCount = 0;
    }

    public synchronized void recordDecision(
            GoalDecision decision,
            BlackSharkShadowGoalMutationAdapter.MutationResult mutation) {
        if (decision == null || mutation == null) {
            throw new IllegalArgumentException("decision and mutation are required");
        }
        decisionCount++;
        decisionCounts.merge(decision.operation(), 1L, Long::sum);
        mutationCounts.merge(mutation.kind(), 1L, Long::sum);
        if (mutation.mutated()) mutationCount++;
        if (mutation.contractMismatch()) contractMismatchCount++;
        switch (decision.operation()) {
            case CREATE -> {
                if (mutation.kind()
                        == BlackSharkShadowGoalMutationAdapter.MutationKind.CREATE_SCHEDULED) {
                    pendingCreateCount++;
                } else if (!mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case INVALIDATE -> {
                if (mutation.kind()
                        == BlackSharkShadowGoalMutationAdapter.MutationKind.INVALIDATED) {
                    invalidationCount++;
                } else if (mutation.kind()
                        != BlackSharkShadowGoalMutationAdapter.MutationKind.COMPLETED
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case PAUSE -> {
                if (mutation.kind() == BlackSharkShadowGoalMutationAdapter.MutationKind.PAUSED) {
                    pauseCount++;
                } else if (mutation.kind()
                        != BlackSharkShadowGoalMutationAdapter.MutationKind.NONE
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case RESUME -> {
                if (mutation.kind() == BlackSharkShadowGoalMutationAdapter.MutationKind.RESUMED) {
                    resumeCount++;
                } else if (mutation.kind()
                        != BlackSharkShadowGoalMutationAdapter.MutationKind.NONE
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case KEEP -> {
                if (decision.reason() == GoalDecisionReason.COMPLETED) {
                    if (mutation.kind()
                            == BlackSharkShadowGoalMutationAdapter.MutationKind.COMPLETED) {
                        completionCount++;
                    } else if (!mutation.contractMismatch()) {
                        contractMismatchCount++;
                    }
                } else if (mutation.kind()
                        != BlackSharkShadowGoalMutationAdapter.MutationKind.NONE
                        && mutation.kind()
                        != BlackSharkShadowGoalMutationAdapter.MutationKind.COMPLETED
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case NO_GOAL -> {
                if (mutation.kind()
                        != BlackSharkShadowGoalMutationAdapter.MutationKind.NONE
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case REPLACE -> {
                if (!mutation.contractMismatch()) contractMismatchCount++;
            }
        }
    }

    public synchronized void recordActivatedCreate(boolean activated) {
        if (activated) actualCreateCount++;
        else activationMismatchCount++;
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(decisionCount, mutationCount, pendingCreateCount,
                actualCreateCount, completionCount, invalidationCount, pauseCount,
                resumeCount, contractMismatchCount, activationMismatchCount,
                Map.copyOf(decisionCounts), Map.copyOf(mutationCounts));
    }

    public record Snapshot(
            long decisionCount,
            long mutationCount,
            long pendingCreateCount,
            long actualCreateCount,
            long completionCount,
            long invalidationCount,
            long pauseCount,
            long resumeCount,
            long contractMismatchCount,
            long activationMismatchCount,
            Map<GoalDecisionOperation, Long> decisionCounts,
            Map<BlackSharkShadowGoalMutationAdapter.MutationKind, Long> mutationCounts) {
        public Snapshot {
            decisionCounts = decisionCounts == null ? Map.of() : Map.copyOf(decisionCounts);
            mutationCounts = mutationCounts == null ? Map.of() : Map.copyOf(mutationCounts);
        }

        public long totalMismatches() {
            return contractMismatchCount + activationMismatchCount;
        }

        public long decisions(GoalDecisionOperation operation) {
            return decisionCounts.getOrDefault(operation, 0L);
        }

        public long mutations(BlackSharkShadowGoalMutationAdapter.MutationKind kind) {
            return mutationCounts.getOrDefault(kind, 0L);
        }
    }
}
