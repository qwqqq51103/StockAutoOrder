package StockMainAction.application.intelligence;

import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import java.util.Map;

/** Detached diagnostics for characterization; it contains no private state. */
public record PublicIntelligenceJournalMetrics(
        long generation,
        long lastProducedSimulationTick,
        long l1EvaluationCount,
        long l2EvaluationCount,
        long journalProductionPassCount,
        long l1CoalescedObservationCount,
        long l1ExpiredSignalCount,
        long l2CandidateCount,
        long l2ActivationCount,
        long l2ExpiryCount,
        long l2CoalescedObservationCount,
        long l2ConflictCount,
        int retainedRecordCount,
        long droppedCount,
        long earliestRetainedSequence,
        long latestSequence,
        Map<PlayerPublicTransitionKind, Long> l1TransitionCounts,
        Map<PlayerPublicTransitionKind, Long> l2TransitionCounts,
        Map<ParticipantActivityType, Long> l2CandidateCounts,
        Map<ParticipantActivityType, Long> l2ActivationCounts,
        Map<ParticipantActivityType, Long> l2ExpiryCounts,
        Map<ParticipantActivityType, Long> l2CoalescedCounts,
        Map<ParticipantActivityType, Long> l2ConflictCounts) {

    public PublicIntelligenceJournalMetrics {
        if (generation < 1 || lastProducedSimulationTick < 0
                || l1EvaluationCount < 0 || l2EvaluationCount < 0
                || journalProductionPassCount < 0 || l1CoalescedObservationCount < 0
                || l1ExpiredSignalCount < 0 || l2CandidateCount < 0
                || l2ActivationCount < 0 || l2ExpiryCount < 0
                || l2CoalescedObservationCount < 0 || l2ConflictCount < 0
                || retainedRecordCount < 0
                || droppedCount < 0 || earliestRetainedSequence < 0 || latestSequence < 0) {
            throw new IllegalArgumentException("invalid journal metrics");
        }
        l1TransitionCounts = l1TransitionCounts == null ? Map.of() : Map.copyOf(l1TransitionCounts);
        l2TransitionCounts = l2TransitionCounts == null ? Map.of() : Map.copyOf(l2TransitionCounts);
        l2CandidateCounts = l2CandidateCounts == null ? Map.of() : Map.copyOf(l2CandidateCounts);
        l2ActivationCounts = l2ActivationCounts == null ? Map.of() : Map.copyOf(l2ActivationCounts);
        l2ExpiryCounts = l2ExpiryCounts == null ? Map.of() : Map.copyOf(l2ExpiryCounts);
        l2CoalescedCounts = l2CoalescedCounts == null ? Map.of() : Map.copyOf(l2CoalescedCounts);
        l2ConflictCounts = l2ConflictCounts == null ? Map.of() : Map.copyOf(l2ConflictCounts);
    }
}
