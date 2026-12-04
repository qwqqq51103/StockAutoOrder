package StockMainAction.model.agent;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Actor-local audit for the Black Shark production Goal owner.
 *
 * <p>This class reconciles one shared {@link GoalDecision} with the one
 * mutation adapter result. It is evidence only; it never decides a Goal
 * transition and deliberately has no dependency on another actor's runtime.</p>
 */
public final class BlackSharkGoalAwareMutationAudit {
    private final EnumMap<GoalDecisionOperation, Long> decisionCounts =
            new EnumMap<>(GoalDecisionOperation.class);
    private final EnumMap<BlackSharkActualGoalMutationAdapter.MutationKind, Long> mutationCounts =
            new EnumMap<>(BlackSharkActualGoalMutationAdapter.MutationKind.class);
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
            BlackSharkActualGoalMutationAdapter.MutationResult mutation) {
        Objects.requireNonNull(decision, "decision");
        Objects.requireNonNull(mutation, "mutation");
        decisionCount++;
        decisionCounts.merge(decision.operation(), 1L, Long::sum);
        mutationCounts.merge(mutation.kind(), 1L, Long::sum);
        if (mutation.mutated()) mutationCount++;
        if (mutation.contractMismatch()) contractMismatchCount++;
        switch (decision.operation()) {
            case CREATE -> {
                if (mutation.kind()
                        == BlackSharkActualGoalMutationAdapter.MutationKind.CREATE_SCHEDULED) {
                    pendingCreateCount++;
                } else if (!mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case INVALIDATE -> {
                if (mutation.kind()
                        == BlackSharkActualGoalMutationAdapter.MutationKind.INVALIDATED) {
                    invalidationCount++;
                } else if (mutation.kind()
                        != BlackSharkActualGoalMutationAdapter.MutationKind.COMPLETED
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case PAUSE -> {
                if (mutation.kind() == BlackSharkActualGoalMutationAdapter.MutationKind.PAUSED) {
                    pauseCount++;
                } else if (mutation.kind()
                        != BlackSharkActualGoalMutationAdapter.MutationKind.NONE
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case RESUME -> {
                if (mutation.kind() == BlackSharkActualGoalMutationAdapter.MutationKind.RESUMED) {
                    resumeCount++;
                } else if (mutation.kind()
                        != BlackSharkActualGoalMutationAdapter.MutationKind.NONE
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case KEEP -> {
                if (decision.reason() == GoalDecisionReason.COMPLETED) {
                    completionCount++;
                    if (mutation.kind()
                            != BlackSharkActualGoalMutationAdapter.MutationKind.COMPLETED
                            && !mutation.contractMismatch()) {
                        contractMismatchCount++;
                    }
                } else if (mutation.kind()
                        != BlackSharkActualGoalMutationAdapter.MutationKind.NONE
                        && mutation.kind()
                        != BlackSharkActualGoalMutationAdapter.MutationKind.COMPLETED
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case NO_GOAL -> {
                if (mutation.kind()
                        != BlackSharkActualGoalMutationAdapter.MutationKind.NONE
                        && !mutation.contractMismatch()) {
                    contractMismatchCount++;
                }
            }
            case REPLACE -> {
                if (!mutation.contractMismatch()) contractMismatchCount++;
            }
        }
    }

    /** Reconciles a delayed CREATE at the exact T+1 boundary. */
    public synchronized void recordActivatedCreate(boolean activated) {
        if (activated && pendingCreateCount > 0) {
            pendingCreateCount--;
            actualCreateCount++;
        } else if (activated) {
            activationMismatchCount++;
        }
    }

    /** A pending CREATE is parked, with evidence, during actor-mode rollback. */
    public synchronized void cancelPendingCreate() {
        if (pendingCreateCount > 0) pendingCreateCount--;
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
            Map<BlackSharkActualGoalMutationAdapter.MutationKind, Long> mutationCounts) {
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

        public long mutations(BlackSharkActualGoalMutationAdapter.MutationKind kind) {
            return mutationCounts.getOrDefault(kind, 0L);
        }
    }
}
