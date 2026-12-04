package StockMainAction.model.agent;

import StockMainAction.model.CareerKevinCadenceSupportOwnerSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import java.util.Objects;

/**
 * Kevin-only split cadence policy for the Phase2B.3.2B candidate.
 *
 * <p>The policy owns only bounded re-evaluation and execution cadence state.
 * It never calls a strategy, creates an intent, submits an order, mutates an
 * account, advances Goal progress, or replaces {@link RiskRecoveryPolicy}.</p>
 */
public final class KevinCadencePolicy {
    public enum Gate {
        ALLOW_SOURCE_EVALUATION,
        TACTICAL_RECHECK_DELAY,
        TRADE_COOLDOWN,
        RISK_OWNED
    }

    public record Evaluation(
            Gate gate,
            boolean sourceAllowed,
            boolean riskOwned,
            int tick,
            String goalId,
            int recheckNotBeforeTick,
            int tradeCooldownUntilTick,
            int rejectionBackoffUntilTick,
            String fingerprintClass,
            String fingerprintHash,
            String reasonCode) {

        public Evaluation {
            gate = Objects.requireNonNull(gate, "gate");
            goalId = normalize(goalId);
            fingerprintClass = normalize(fingerprintClass);
            fingerprintHash = normalize(fingerprintHash);
            reasonCode = normalize(reasonCode);
            if (tick < 0 || recheckNotBeforeTick < 0 || tradeCooldownUntilTick < 0
                    || rejectionBackoffUntilTick < 0) {
                throw new IllegalArgumentException("cadence values must not be negative");
            }
        }
    }

    public record Fingerprint(String classification, String hash) {
        public Fingerprint {
            classification = normalize(classification);
            hash = normalize(hash);
        }
    }

    private KevinCadenceProfile profile;
    private String currentGoalId = "";
    private int recheckNotBeforeTick;
    private int tradeCooldownUntilTick;
    private int rejectionBackoffUntilTick;
    private String lastFingerprintClass = "";
    private String lastFingerprintHash = "";
    private String lastCadenceReason = "CADENCE_DISABLED";
    private int lastSourceEvaluationTick = Integer.MIN_VALUE;
    private long sourceEvaluations;
    private long sourceSkippedByCadence;
    private long sourceSkippedByTradeCooldown;
    private Evaluation lastEvaluation;

    public KevinCadencePolicy() {
        this(KevinCadenceProfile.disabled());
    }

    public KevinCadencePolicy(KevinCadenceProfile profile) {
        this.profile = Objects.requireNonNull(profile, "profile");
        clearState();
    }

    /** Replaces the opt-in profile and clears all candidate-scoped state. */
    public synchronized void configure(KevinCadenceProfile profile) {
        this.profile = Objects.requireNonNull(profile, "profile");
        clearState();
    }

    public synchronized KevinCadenceProfile profile() {
        return profile;
    }

    public synchronized boolean enabled() {
        return profile.enabled();
    }

    /**
     * Decides whether this tick may call the stateful source strategy.
     * Risk-owned cycles remain source-eligible so risk evaluation and bounded
     * defensive maintenance cannot be frozen by normal trade cadence.
     */
    public synchronized Evaluation beforeSourceEvaluation(
            MarketSnapshot snapshot, String goalId, boolean riskOwned) {
        Objects.requireNonNull(snapshot, "snapshot");
        return beforeSourceEvaluation(snapshot.tick(), goalId, riskOwned);
    }

    public synchronized Evaluation beforeSourceEvaluation(
            int tick, String goalId, boolean riskOwned) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        String normalizedGoalId = requireGoalId(goalId);
        syncGoal(normalizedGoalId);

        if (!profile.enabled()) {
            return remember(new Evaluation(Gate.ALLOW_SOURCE_EVALUATION, true, false,
                    tick, currentGoalId, recheckNotBeforeTick, tradeCooldownUntilTick,
                    rejectionBackoffUntilTick, lastFingerprintClass, lastFingerprintHash,
                    "CADENCE_DISABLED"));
        }
        // Risk ownership bypasses normal trade cadence, but it does not make
        // a second source evaluation in the same tick legal.
        if (lastSourceEvaluationTick == tick) {
            sourceSkippedByCadence++;
            return remember(skip(Gate.TACTICAL_RECHECK_DELAY, tick,
                    "CADENCE_RECHECK_DELAY", "CADENCE_RECHECK_DELAY"));
        }
        if (riskOwned) {
            return remember(new Evaluation(Gate.RISK_OWNED, true, true, tick, currentGoalId,
                    recheckNotBeforeTick, tradeCooldownUntilTick, rejectionBackoffUntilTick,
                    lastFingerprintClass, lastFingerprintHash, "RISK_OWNED"));
        }
        if (tick < tradeCooldownUntilTick) {
            sourceSkippedByTradeCooldown++;
            return remember(skip(Gate.TRADE_COOLDOWN, tick,
                    "TRADE_COOLDOWN", "TRADE_COOLDOWN"));
        }
        int recheckDue = Math.max(recheckNotBeforeTick, rejectionBackoffUntilTick);
        if (tick < recheckDue) {
            sourceSkippedByCadence++;
            return remember(skip(Gate.TACTICAL_RECHECK_DELAY, tick,
                    "CADENCE_RECHECK_DELAY", "CADENCE_RECHECK_DELAY"));
        }
        return remember(new Evaluation(Gate.ALLOW_SOURCE_EVALUATION, true, false,
                tick, currentGoalId, recheckNotBeforeTick, tradeCooldownUntilTick,
                rejectionBackoffUntilTick, lastFingerprintClass, lastFingerprintHash,
                "ALLOW_SOURCE_EVALUATION"));
    }

    /** Records the one actual source call after the pre-source gate allowed it. */
    public synchronized boolean recordSourceEvaluation(int tick, String goalId) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        syncGoal(requireGoalId(goalId));
        if (lastSourceEvaluationTick == tick) return false;
        lastSourceEvaluationTick = tick;
        sourceEvaluations++;
        return true;
    }

    /** WAIT schedules re-evaluation only; it never starts the trade cooldown. */
    public synchronized void recordWait(
            int tick, String goalId, KevinActionabilityTrace actionability) {
        if (!profile.enabled()) return;
        requireTick(tick);
        syncGoal(requireGoalId(goalId));
        rememberFingerprint(actionability, currentGoalId);
        recheckNotBeforeTick = safeAdd(tick, profile.tacticalRecheckIntervalTicks());
        rejectionBackoffUntilTick = 0;
        lastCadenceReason = "TACTICAL_RECHECK_DELAY";
    }

    /** Applies only the cadence consequence of a completed Goal-aware proposal. */
    public synchronized void recordProposal(
            int tick,
            String goalId,
            ExecutionProposal proposal,
            KevinActionabilityTrace actionability) {
        if (!profile.enabled() || proposal == null) return;
        requireTick(tick);
        syncGoal(requireGoalId(goalId));
        // Keep the fingerprint aligned with the current source assessment for
        // ALLOWED/HOLD/RISK_OVERRIDE as well as WAIT. It is bounded evidence
        // for spam analysis; it never decides execution.
        rememberFingerprint(actionability, currentGoalId);
        switch (proposal.disposition()) {
            case WAIT -> recordWait(tick, goalId, actionability);
            case ALLOWED -> {
                if (proposal.intents().isEmpty()) recordNoOpOrRejected(tick, goalId);
            }
            case RISK_OVERRIDE -> recordRiskOutcome(tick, goalId);
            case HOLD, BLOCKED_BY_GOAL -> { }
        }
    }

    /** A compatible no-op or rejected attempt gets only bounded retry backoff. */
    public synchronized void recordNoOpOrRejected(int tick, String goalId) {
        if (!profile.enabled()) return;
        requireTick(tick);
        syncGoal(requireGoalId(goalId));
        rejectionBackoffUntilTick = safeAdd(tick, profile.rejectionBackoffTicks());
        recheckNotBeforeTick = Math.max(recheckNotBeforeTick, rejectionBackoffUntilTick);
        lastCadenceReason = "REJECTION_BACKOFF";
    }

    /**
     * An accepted executable intent starts the external full trade cooldown.
     * The source's already-computed wait is reused when available; the profile
     * value is only a configurable fallback for source implementations that do
     * not expose a suggestion.
     */
    public synchronized void recordAccepted(
            int tick, String goalId, int sourceSuggestedCooldownTicks) {
        if (!profile.enabled()) return;
        requireTick(tick);
        syncGoal(requireGoalId(goalId));
        int duration = sourceSuggestedCooldownTicks > 0
                ? sourceSuggestedCooldownTicks : profile.tradeCooldownTicks();
        tradeCooldownUntilTick = safeAdd(tick, duration);
        recheckNotBeforeTick = 0;
        rejectionBackoffUntilTick = 0;
        lastCadenceReason = "TRADE_COOLDOWN";
    }

    /** Risk-owned outcomes do not consume normal Goal trade cadence. */
    public synchronized void recordRiskOutcome(int tick, String goalId) {
        if (!profile.enabled()) return;
        requireTick(tick);
        syncGoal(requireGoalId(goalId));
        lastCadenceReason = "RISK_OWNED";
    }

    /**
     * Read-only opportunity gate used by StockMarketModel before shared random
     * opportunity selection. It never evaluates the source or mutates state.
     */
    public synchronized boolean allowsNormalOpportunity(int tick, String goalId) {
        if (!profile.enabled()) return true;
        String normalizedGoalId = requireGoalId(goalId);
        if (!normalizedGoalId.equals(currentGoalId)) return true;
        if (tick < tradeCooldownUntilTick) return false;
        return tick >= Math.max(recheckNotBeforeTick, rejectionBackoffUntilTick);
    }

    public synchronized Evaluation lastEvaluation() {
        return lastEvaluation;
    }

    public synchronized int recheckNotBeforeTick() {
        return recheckNotBeforeTick;
    }

    public synchronized int tradeCooldownUntilTick() {
        return tradeCooldownUntilTick;
    }

    public synchronized int rejectionBackoffUntilTick() {
        return rejectionBackoffUntilTick;
    }

    public synchronized String lastFingerprintClass() {
        return lastFingerprintClass;
    }

    public synchronized String lastFingerprintHash() {
        return lastFingerprintHash;
    }

    public synchronized String lastCadenceReason() {
        return lastCadenceReason;
    }

    public synchronized long sourceEvaluations() {
        return sourceEvaluations;
    }

    public synchronized long sourceSkippedByCadence() {
        return sourceSkippedByCadence;
    }

    public synchronized long sourceSkippedByTradeCooldown() {
        return sourceSkippedByTradeCooldown;
    }

    synchronized CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState
            captureCareerKevinCadencePolicyState() {
        return new CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState(
                new CareerKevinCadenceSupportOwnerSnapshot.ProfileState(profile.enabled(),
                        profile.tacticalRecheckIntervalTicks(), profile.tradeCooldownTicks(),
                        profile.rejectionBackoffTicks()),
                currentGoalId, recheckNotBeforeTick, tradeCooldownUntilTick,
                rejectionBackoffUntilTick, lastFingerprintClass, lastFingerprintHash,
                lastCadenceReason, lastSourceEvaluationTick, sourceEvaluations,
                sourceSkippedByCadence, sourceSkippedByTradeCooldown,
                copyEvaluation(lastEvaluation));
    }

    synchronized void restoreCareerCadencePolicyState(
            CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState restored) {
        Objects.requireNonNull(restored, "restored");
        CareerKevinCadenceSupportOwnerSnapshot.ProfileState restoredProfile =
                restored.profile();
        profile = new KevinCadenceProfile(restoredProfile.enabled(),
                restoredProfile.tacticalRecheckIntervalTicks(),
                restoredProfile.tradeCooldownTicks(), restoredProfile.rejectionBackoffTicks());
        currentGoalId = restored.currentGoalId();
        recheckNotBeforeTick = restored.recheckNotBeforeTick();
        tradeCooldownUntilTick = restored.tradeCooldownUntilTick();
        rejectionBackoffUntilTick = restored.rejectionBackoffUntilTick();
        lastFingerprintClass = restored.lastFingerprintClass();
        lastFingerprintHash = restored.lastFingerprintHash();
        lastCadenceReason = restored.lastCadenceReason();
        lastSourceEvaluationTick = restored.lastSourceEvaluationTick();
        sourceEvaluations = restored.sourceEvaluations();
        sourceSkippedByCadence = restored.sourceSkippedByCadence();
        sourceSkippedByTradeCooldown = restored.sourceSkippedByTradeCooldown();
        lastEvaluation = restoreEvaluation(restored.lastEvaluation());
    }

    private static Evaluation restoreEvaluation(
            CareerKevinCadenceSupportOwnerSnapshot.EvaluationState restored) {
        return restored == null ? null : new Evaluation(restored.gate(),
                restored.sourceAllowed(), restored.riskOwned(), restored.tick(),
                restored.goalId(), restored.recheckNotBeforeTick(),
                restored.tradeCooldownUntilTick(), restored.rejectionBackoffUntilTick(),
                restored.fingerprintClass(), restored.fingerprintHash(), restored.reasonCode());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.EvaluationState copyEvaluation(
            Evaluation value) {
        return value == null ? null : new CareerKevinCadenceSupportOwnerSnapshot.EvaluationState(
                value.gate(), value.sourceAllowed(), value.riskOwned(), value.tick(),
                value.goalId(), value.recheckNotBeforeTick(), value.tradeCooldownUntilTick(),
                value.rejectionBackoffUntilTick(), value.fingerprintClass(),
                value.fingerprintHash(), value.reasonCode());
    }

    /** Clears all state for a Goal/mode reset. */
    public synchronized void reset() {
        clearState();
    }

    public synchronized void reset(String goalId) {
        if (goalId == null || goalId.strip().equals(currentGoalId)) clearState();
    }

    /** Builds an immutable trace from the current bounded state. */
    public synchronized KevinCadenceTrace trace(
            Evaluation gateEvaluation,
            ExecutionProposal proposal,
            boolean sourceEvaluated,
            String executionOutcome) {
        Objects.requireNonNull(gateEvaluation, "gateEvaluation");
        String disposition = proposal == null ? "" : proposal.disposition().name();
        String skipReason = gateEvaluation.sourceAllowed() ? "" : gateEvaluation.reasonCode();
        Gate gate = gateEvaluation.gate();
        return new KevinCadenceTrace(
                gateEvaluation.tick(), gateEvaluation.goalId(), gate,
                gateEvaluation.sourceAllowed(), sourceEvaluated, skipReason,
                recheckNotBeforeTick, tradeCooldownUntilTick, rejectionBackoffUntilTick,
                lastFingerprintClass, lastFingerprintHash, disposition, executionOutcome);
    }

    public static Fingerprint fingerprint(
            KevinActionabilityTrace actionability, String goalId) {
        if (actionability == null) return new Fingerprint("UNKNOWN", "");
        String reason = normalizeReason(actionability.reasonCode(), actionability.proposalReason());
        int confidenceBucket = (int) Math.floor(clamp(actionability.tacticalConfidence()) * 10.0);
        String classification = actionability.sourceAction().name()
                + ":" + actionability.tacticalBias().name()
                + ":" + reason;
        String payload = String.join("|", requireGoalId(goalId), classification,
                Integer.toString(confidenceBucket),
                actionability.eventActive() ? "EVENT" : "NO_EVENT");
        String hash = Integer.toUnsignedString(payload.hashCode(), 16);
        return new Fingerprint(classification, hash);
    }

    private Evaluation skip(Gate gate, int tick, String reason, String code) {
        return new Evaluation(gate, false, false, tick, currentGoalId,
                recheckNotBeforeTick, tradeCooldownUntilTick, rejectionBackoffUntilTick,
                lastFingerprintClass, lastFingerprintHash, code == null ? reason : code);
    }

    private Evaluation remember(Evaluation value) {
        lastEvaluation = value;
        lastCadenceReason = value.reasonCode();
        return value;
    }

    private void syncGoal(String goalId) {
        if (!goalId.equals(currentGoalId)) {
            clearState();
            currentGoalId = goalId;
        }
    }

    private void clearState() {
        currentGoalId = "";
        recheckNotBeforeTick = 0;
        tradeCooldownUntilTick = 0;
        rejectionBackoffUntilTick = 0;
        lastFingerprintClass = "";
        lastFingerprintHash = "";
        lastCadenceReason = profile != null && profile.enabled()
                ? "CADENCE_READY" : "CADENCE_DISABLED";
        lastSourceEvaluationTick = Integer.MIN_VALUE;
        sourceEvaluations = 0;
        sourceSkippedByCadence = 0;
        sourceSkippedByTradeCooldown = 0;
        lastEvaluation = null;
    }

    private static int safeAdd(int tick, int duration) {
        long result = (long) Math.max(0, tick) + Math.max(0, duration);
        return result >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) result;
    }

    private static void requireTick(int tick) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
    }

    private void rememberFingerprint(KevinActionabilityTrace actionability, String goalId) {
        Fingerprint value = fingerprint(actionability, goalId);
        lastFingerprintClass = value.classification();
        lastFingerprintHash = value.hash();
    }

    private static String requireGoalId(String goalId) {
        String normalized = Objects.requireNonNull(goalId, "goalId").strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException("goalId must not be blank");
        return normalized;
    }

    private static String normalize(String value) {
        String normalized = value == null ? "" : value.strip();
        return normalized.length() <= 160 ? normalized : normalized.substring(0, 160);
    }

    private static String normalizeReason(String reasonCode, String proposalReason) {
        String value = normalize(reasonCode);
        if (!value.isEmpty()) return value;
        return normalize(proposalReason);
    }

    private static double clamp(double value) {
        return Double.isFinite(value) ? Math.max(0.0, Math.min(1.0, value)) : 0.0;
    }
}
