package StockMainAction.model.agent;

import java.util.List;

/**
 * Immutable, runtime-only diagnostics for the Kevin Phase 2B validation path.
 *
 * <p>This type is intentionally not projected into UI snapshots, competition
 * intelligence, market intelligence, persistence, or save/load state.</p>
 */
public record KevinGoalDiagnosticsSnapshot(
        long decisionTicks,
        long strategyCycles,
        long buyDecisions,
        long sellDecisions,
        long holdDecisions,
        long normalDirectionalDecisions,
        long blockedByGoalDecisions,
        long allowedProposals,
        long allowedIntents,
        long riskOverrideDecisions,
        long orderAttempts,
        long submittedOrders,
        long rejectedOrders,
        long cancelledOrders,
        long immediateFilledOrders,
        long partialFills,
        long submittedTicks,
        long fillTicks,
        long committedKevinTransactions,
        long kevinBuyVolume,
        long kevinSellVolume,
        long marketTransactions,
        long marketVolume,
        double marketMinPrice,
        double marketMaxPrice,
        double endingPrice,
        long goalsCreated,
        long buildGoalsCreated,
        long reduceGoalsCreated,
        long completedGoals,
        long abortedGoals,
        long pausedGoals,
        long resumedGoals,
        long failedGoals,
        long buildToReduceTransitions,
        long reduceToBuildTransitions,
        long maxGoalDurationTicks,
        double averageCompletedGoalDurationTicks,
        long maxActiveNoProgressTicks,
        long activeNoProgressTicksAtEnd,
        long deadGoalWarnings,
        long stalledGoalWarnings,
        long riskPauseCount,
        long pauseConditionChecks,
        long pauseResolvedChecks,
        long resolvedPauseStillPausedTicks,
        long longestResolvedToResumeTicks,
        long longestPausedTicks,
        long pausedTicksAtEnd,
        boolean pausedAtEnd,
        boolean activeGoalAtEnd,
        String endingGoalState,
        boolean pauseConditionResolvedAtEnd,
        String endingGoalId,
        String longestGoalId,
        String deadGoalId,
        String stalledGoalId,
        double endingAvailableCash,
        double endingTotalCash,
        int endingShares,
        double endingAssets,
        double peakAssets,
        double maxDrawdown,
        int goalHistorySize,
        long lastTick,
        long waitDecisions,
        long passiveStyleProposals,
        long normalStyleProposals,
        long aggressiveStyleProposals,
        long defensiveStyleProposals,
        long deferredUrgencyProposals,
        long normalUrgencyProposals,
        long urgentUrgencyProposals,
        long emergencyUrgencyProposals,
        long riskFallbackDecisions,
        List<RiskPauseInterval> pauseIntervals,
        long defensiveOrders,
        long defensiveFills,
        List<KevinDecisionTrace> decisionTrace,
        List<KevinRiskTrace> riskTrace,
        List<KevinActionabilityTrace> actionabilityTrace,
        long sourceEvaluations,
        long sourceSkippedByCadence,
        long sourceSkippedByTradeCooldown,
        List<KevinCadenceTrace> cadenceTrace,
        List<KevinReentryAttributionTrace> reentryAttributionTrace,
        List<KevinAcceptedOrderTrace> acceptedOrderTrace) {

    public KevinGoalDiagnosticsSnapshot {
        pauseIntervals = pauseIntervals == null ? List.of() : List.copyOf(pauseIntervals);
        decisionTrace = decisionTrace == null ? List.of() : List.copyOf(decisionTrace);
        riskTrace = riskTrace == null ? List.of() : List.copyOf(riskTrace);
        actionabilityTrace = actionabilityTrace == null ? List.of() : List.copyOf(actionabilityTrace);
        cadenceTrace = cadenceTrace == null ? List.of() : List.copyOf(cadenceTrace);
        reentryAttributionTrace = reentryAttributionTrace == null
                ? List.of() : List.copyOf(reentryAttributionTrace);
        acceptedOrderTrace = acceptedOrderTrace == null
                ? List.of() : List.copyOf(acceptedOrderTrace);
    }

    public static KevinGoalDiagnosticsSnapshot empty() {
        return new KevinGoalDiagnosticsSnapshot(
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, Double.NaN, Double.NaN, Double.NaN,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0.0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, false, false, "NONE", false,
                "", "", "", "",
                0.0, 0.0, 0, 0.0, 0.0, 0.0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, List.of(),
                0, 0, List.of(), List.of(), List.of(), 0, 0, 0, List.of(), List.of(), List.of());
    }
}
