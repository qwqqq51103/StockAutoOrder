package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Bounded internal evidence for one Kevin cadence decision.
 *
 * <p>This is not a public UI or gameplay truth model.  It records whether a
 * stateful source evaluation was allowed/skipped and the resulting cadence
 * deadlines without storing the source's full market reasoning.</p>
 */
public record KevinCadenceTrace(
        int tick,
        String goalId,
        KevinCadencePolicy.Gate gate,
        boolean sourceAllowed,
        boolean sourceEvaluated,
        String skipReason,
        int recheckNotBeforeTick,
        int tradeCooldownUntilTick,
        int rejectionBackoffUntilTick,
        String fingerprintClass,
        String fingerprintHash,
        String proposalDisposition,
        String executionOutcome) {

    public KevinCadenceTrace {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        goalId = normalize(goalId);
        gate = Objects.requireNonNull(gate, "gate");
        skipReason = normalize(skipReason);
        fingerprintClass = normalize(fingerprintClass);
        fingerprintHash = normalize(fingerprintHash);
        proposalDisposition = normalize(proposalDisposition);
        executionOutcome = normalize(executionOutcome);
        if (recheckNotBeforeTick < 0 || tradeCooldownUntilTick < 0
                || rejectionBackoffUntilTick < 0) {
            throw new IllegalArgumentException("cadence deadlines must not be negative");
        }
    }

    public KevinCadenceTrace withExecutionOutcome(String outcome) {
        return new KevinCadenceTrace(tick, goalId, gate, sourceAllowed, sourceEvaluated,
                skipReason, recheckNotBeforeTick, tradeCooldownUntilTick,
                rejectionBackoffUntilTick, fingerprintClass, fingerprintHash,
                proposalDisposition, outcome);
    }

    private static String normalize(String value) {
        String normalized = value == null ? "" : value.strip();
        return normalized.length() <= 160 ? normalized : normalized.substring(0, 160);
    }
}
