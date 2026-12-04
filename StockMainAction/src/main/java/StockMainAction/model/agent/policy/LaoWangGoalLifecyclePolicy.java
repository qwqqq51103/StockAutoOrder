package StockMainAction.model.agent.policy;

import StockMainAction.model.RestoreMutationGuard;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Lao Wang-only Goal continuation state machine.
 *
 * <p>The policy stores behavioral evidence for the current Goal only. It does
 * not own an account, holdings, open orders, market price, matching, or any
 * random source. The runtime supplies settled progress and the already
 * normalized tactical/execution observations.</p>
 */
public final class LaoWangGoalLifecyclePolicy {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    public void bindRestoreMutationGuard(Runnable guard) { restoreMutationGuard.bind(guard); }
    public static final int OPPOSITE_EVIDENCE_THRESHOLD = 300;
    public static final double WEIGHTED_OPPOSITE_PRESSURE_THRESHOLD = 180.0;
    public static final int NO_PROGRESS_THRESHOLD = 500;
    public static final int OPPOSITE_EVIDENCE_AGE_THRESHOLD = 500;
    public static final int MAX_ACTIVE_GOAL_AGE = 3_000;
    public static final int SAME_DIRECTION_RECREATION_COOLDOWN = 50;
    public static final double REENTRY_PRESSURE_DECAY = 0.5;
    public static final double PROGRESS_PRESSURE_DECAY = 0.75;
    public static final int MEANINGFUL_PROGRESS_PERCENT = 1;
    private static final double PRESSURE_COMPARISON_EPSILON = 1.0e-9;

    private final Map<GoalType, Integer> sameDirectionCooldownUntil =
            new EnumMap<>(GoalType.class);

    private String currentGoalId = "";
    private GoalType currentGoalType;
    private GoalState lastGoalState;
    private int oppositeEvidenceCount;
    private double weightedOppositePressure;
    private int firstOppositeActiveAge = -1;
    private int lastMeaningfulProgressActiveAge;
    private long lastMeaningfulProgressShares;
    private int activeGoalAge;
    private int lastEvaluatedTick = -1;
    private GoalTerminationReason lastTerminationReason;
    private Evaluation lastEvaluation;

    /**
     * Evaluates and records one lifecycle observation for one Goal/tick.
     * Repeated calls for the same Goal/tick return the cached result and do
     * not mutate the accumulator a second time.
     */
    public synchronized Evaluation evaluate(
            AgentGoal goal,
            GoalProgress progress,
            TacticalAssessment tactical,
            RiskAssessment risk,
            ExecutionProposal proposal,
            boolean executionAllowed,
            int tick) {
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(progress, "progress");
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (tick < goal.createdTick()) {
            throw new IllegalArgumentException("lifecycle tick precedes Goal creation");
        }
        if (tactical != null && tactical.observedTick() != tick) {
            throw new IllegalArgumentException("tactical assessment tick does not match lifecycle tick");
        }
        if (lastEvaluation != null
                && currentGoalId.equals(goal.goalId())
                && lastEvaluation.tick() == tick) {
            return lastEvaluation;
        }
        if (lastEvaluatedTick > tick && currentGoalId.equals(goal.goalId())) {
            throw new IllegalArgumentException("lifecycle ticks must be monotonic");
        }

        boolean goalChanged = !currentGoalId.equals(goal.goalId());
        if (goalChanged) startGoal(goal, progress, tick);

        boolean riskFrozen = lifecycleFrozen(goal, risk, proposal);
        advanceActiveClock(goal, riskFrozen, tick);

        if (goal.isTerminal()) {
            return remember(new Evaluation(
                    tick, goal.goalId(), goal.goalType(), Outcome.CONTINUE, null,
                    false, false, false, riskFrozen,
                    oppositeEvidenceCount, weightedOppositePressure,
                    oppositeEvidenceAge(), ticksSinceMeaningfulProgress(), activeGoalAge,
                    lastMeaningfulProgressShares,
                    sameDirectionCooldownRemaining(goal.goalType(), tick)));
        }

        if (progress.completed()) {
            // Completion is resolved by NamedAgentRuntime before this hook. The
            // explicit outcome makes the precedence testable without allowing
            // the lifecycle policy to mutate a terminal Goal itself.
            return remember(new Evaluation(
                    tick, goal.goalId(), goal.goalType(), Outcome.TARGET_REACHED,
                    GoalTerminationReason.TARGET_REACHED, false, false, false,
                    riskFrozen, oppositeEvidenceCount, weightedOppositePressure,
                    oppositeEvidenceAge(), ticksSinceMeaningfulProgress(), activeGoalAge,
                    lastMeaningfulProgressShares,
                    sameDirectionCooldownRemaining(goal.goalType(), tick)));
        }

        boolean meaningfulProgress = false;
        boolean oppositeEvidence = false;
        boolean compatibleAllowed = false;
        if (!riskFrozen && goal.state() == GoalState.ACTIVE) {
            long progressDelta = progress.progressShares() - lastMeaningfulProgressShares;
            if (progressDelta >= meaningfulProgressDelta(goal.targetDeltaShares())) {
                meaningfulProgress = true;
                lastMeaningfulProgressShares = progress.progressShares();
                lastMeaningfulProgressActiveAge = activeGoalAge;
                weightedOppositePressure *= PROGRESS_PRESSURE_DECAY;
            }

            if (isActionable(tactical)) {
                oppositeEvidence = isOpposite(goal.goalType(), tactical);
                if (oppositeEvidence) {
                    if (oppositeEvidenceCount < Integer.MAX_VALUE) {
                        oppositeEvidenceCount++;
                    }
                    weightedOppositePressure += tactical.confidence();
                    if (firstOppositeActiveAge < 0) {
                        firstOppositeActiveAge = activeGoalAge;
                    }
                } else if (isCompatible(goal.goalType(), tactical)
                        && executionAllowed
                        && proposal != null
                        && proposal.disposition() == ExecutionProposal.Disposition.ALLOWED) {
                    compatibleAllowed = true;
                    weightedOppositePressure *= REENTRY_PRESSURE_DECAY;
                }
            }
        }

        Outcome outcome = Outcome.CONTINUE;
        GoalTerminationReason reason = null;
        if (!riskFrozen && goal.state() == GoalState.ACTIVE) {
            if (passesThesisGate()) {
                outcome = Outcome.THESIS_INVALIDATED;
                reason = GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE;
                sameDirectionCooldownUntil.put(
                        goal.goalType(), tick + SAME_DIRECTION_RECREATION_COOLDOWN);
                lastTerminationReason = reason;
            } else if (activeGoalAge >= MAX_ACTIVE_GOAL_AGE) {
                outcome = Outcome.EXPIRED;
                reason = GoalTerminationReason.GOAL_EXPIRED;
                lastTerminationReason = reason;
            }
        }

        return remember(new Evaluation(
                tick, goal.goalId(), goal.goalType(), outcome, reason,
                oppositeEvidence, compatibleAllowed, meaningfulProgress, riskFrozen,
                oppositeEvidenceCount, weightedOppositePressure,
                oppositeEvidenceAge(), ticksSinceMeaningfulProgress(), activeGoalAge,
                lastMeaningfulProgressShares,
                sameDirectionCooldownRemaining(goal.goalType(), tick)));
    }

    /** Returns whether the actor may create this direction at the given tick. */
    public synchronized boolean allowsGoalProposal(GoalType goalType, int tick) {
        Objects.requireNonNull(goalType, "goalType");
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        return tick >= sameDirectionCooldownUntil.getOrDefault(goalType, -1);
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(
                currentGoalId,
                currentGoalType,
                oppositeEvidenceCount,
                weightedOppositePressure,
                oppositeEvidenceAge(),
                ticksSinceMeaningfulProgress(),
                activeGoalAge,
                lastMeaningfulProgressShares,
                lastTerminationReason,
                lastEvaluatedTick,
                Map.copyOf(sameDirectionCooldownUntil));
    }

    /** Captures the raw lifecycle clocks and cached same-tick result. */
    public synchronized ContinuationState captureContinuationState() {
        return new ContinuationState(ContinuationState.CURRENT_VERSION,
                currentGoalId, currentGoalType, lastGoalState, oppositeEvidenceCount,
                weightedOppositePressure, firstOppositeActiveAge,
                lastMeaningfulProgressActiveAge, lastMeaningfulProgressShares,
                activeGoalAge, lastEvaluatedTick, lastTerminationReason,
                sameDirectionCooldownUntil, lastEvaluation);
    }

    /** Restores an exact detached lifecycle state without evaluating a Goal. */
    public synchronized void restoreContinuationState(ContinuationState restored) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restored, "restored");
        currentGoalId = restored.currentGoalId();
        currentGoalType = restored.currentGoalType();
        lastGoalState = restored.lastGoalState();
        oppositeEvidenceCount = restored.oppositeEvidenceCount();
        weightedOppositePressure = restored.weightedOppositePressure();
        firstOppositeActiveAge = restored.firstOppositeActiveAge();
        lastMeaningfulProgressActiveAge = restored.lastMeaningfulProgressActiveAge();
        lastMeaningfulProgressShares = restored.lastMeaningfulProgressShares();
        activeGoalAge = restored.activeGoalAge();
        lastEvaluatedTick = restored.lastEvaluatedTick();
        lastTerminationReason = restored.lastTerminationReason();
        sameDirectionCooldownUntil.clear();
        sameDirectionCooldownUntil.putAll(restored.sameDirectionCooldownUntil());
        lastEvaluation = restored.lastEvaluation();
    }

    private void startGoal(AgentGoal goal, GoalProgress progress, int tick) {
        currentGoalId = goal.goalId();
        currentGoalType = goal.goalType();
        lastGoalState = goal.state();
        oppositeEvidenceCount = 0;
        weightedOppositePressure = 0.0;
        firstOppositeActiveAge = -1;
        activeGoalAge = goal.state() == GoalState.ACTIVE
                ? Math.max(0, tick - goal.activatedTick()) : 0;
        lastMeaningfulProgressActiveAge = activeGoalAge;
        lastMeaningfulProgressShares = progress.progressShares();
        lastEvaluatedTick = -1;
        lastEvaluation = null;
    }

    private void advanceActiveClock(AgentGoal goal, boolean riskFrozen, int tick) {
        if (lastEvaluatedTick >= 0
                && goal.state() == GoalState.ACTIVE
                && !riskFrozen
                && lastGoalState == GoalState.ACTIVE) {
            long elapsed = (long) tick - lastEvaluatedTick;
            activeGoalAge = safeAdd(activeGoalAge, elapsed);
        }
        lastGoalState = goal.state();
        lastEvaluatedTick = tick;
    }

    private boolean passesThesisGate() {
        return oppositeEvidenceCount >= OPPOSITE_EVIDENCE_THRESHOLD
                && weightedOppositePressure + PRESSURE_COMPARISON_EPSILON
                        >= WEIGHTED_OPPOSITE_PRESSURE_THRESHOLD
                && ticksSinceMeaningfulProgress() >= NO_PROGRESS_THRESHOLD
                && oppositeEvidenceAge() >= OPPOSITE_EVIDENCE_AGE_THRESHOLD;
    }

    private boolean lifecycleFrozen(
            AgentGoal goal, RiskAssessment risk, ExecutionProposal proposal) {
        if (goal.state() == GoalState.PAUSED) return true;
        if (proposal != null
                && proposal.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE) {
            return true;
        }
        if (risk == null) return false;
        return risk.riskActive()
                || risk.defensiveRequired()
                || risk.state() == RiskAssessment.State.DEFENSIVE
                || risk.state() == RiskAssessment.State.RECOVERING
                || risk.state() == RiskAssessment.State.FALLBACK;
    }

    private boolean isActionable(TacticalAssessment tactical) {
        return tactical != null && tactical.actionable()
                && tactical.sourceAction().directional();
    }

    private boolean isOpposite(GoalType goalType, TacticalAssessment tactical) {
        return (goalType == GoalType.BUILD_POSITION && tactical.sourceAction() == TacticalAction.SELL)
                || (goalType == GoalType.REDUCE_POSITION && tactical.sourceAction() == TacticalAction.BUY);
    }

    private boolean isCompatible(GoalType goalType, TacticalAssessment tactical) {
        return (goalType == GoalType.BUILD_POSITION && tactical.sourceAction() == TacticalAction.BUY)
                || (goalType == GoalType.REDUCE_POSITION && tactical.sourceAction() == TacticalAction.SELL);
    }

    private int meaningfulProgressDelta(int targetDeltaShares) {
        long relative = ((long) targetDeltaShares * MEANINGFUL_PROGRESS_PERCENT + 99L) / 100L;
        return (int) Math.max(1L, relative);
    }

    private int oppositeEvidenceAge() {
        return firstOppositeActiveAge < 0
                ? 0 : Math.max(0, activeGoalAge - firstOppositeActiveAge);
    }

    private int ticksSinceMeaningfulProgress() {
        return Math.max(0, activeGoalAge - lastMeaningfulProgressActiveAge);
    }

    private int sameDirectionCooldownRemaining(GoalType goalType, int tick) {
        return Math.max(0, sameDirectionCooldownUntil.getOrDefault(goalType, -1) - tick);
    }

    private Evaluation remember(Evaluation evaluation) {
        lastEvaluation = evaluation;
        return evaluation;
    }

    private static int safeAdd(int base, long delta) {
        if (delta <= 0) return base;
        long result = (long) base + delta;
        return result >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) result;
    }

    public enum Outcome {
        CONTINUE,
        TARGET_REACHED,
        THESIS_INVALIDATED,
        EXPIRED
    }

    public record Evaluation(
            int tick,
            String goalId,
            GoalType goalType,
            Outcome outcome,
            GoalTerminationReason terminationReason,
            boolean oppositeEvidence,
            boolean compatibleAllowed,
            boolean meaningfulProgress,
            boolean riskFrozen,
            int oppositeEvidenceCount,
            double weightedOppositePressure,
            int oppositeEvidenceAge,
            int ticksSinceMeaningfulProgress,
            int activeGoalAge,
            long lastMeaningfulProgressShares,
            int sameDirectionCooldownRemaining) {
        public Evaluation {
            if (tick < 0 || goalId == null || goalId.isBlank()
                    || goalType == null || outcome == null
                    || oppositeEvidenceCount < 0 || !Double.isFinite(weightedOppositePressure)
                    || weightedOppositePressure < 0.0 || oppositeEvidenceAge < 0
                    || ticksSinceMeaningfulProgress < 0 || activeGoalAge < 0
                    || lastMeaningfulProgressShares < 0 || sameDirectionCooldownRemaining < 0) {
                throw new IllegalArgumentException("invalid Lao Wang lifecycle evaluation");
            }
            if (outcome == Outcome.THESIS_INVALIDATED
                    && terminationReason != GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE) {
                throw new IllegalArgumentException("thesis outcome requires thesis reason");
            }
            if (outcome == Outcome.EXPIRED
                    && terminationReason != GoalTerminationReason.GOAL_EXPIRED) {
                throw new IllegalArgumentException("expiry outcome requires expiry reason");
            }
            if (outcome == Outcome.TARGET_REACHED
                    && terminationReason != GoalTerminationReason.TARGET_REACHED) {
                throw new IllegalArgumentException("completion outcome requires target reason");
            }
        }
    }

    public record ContinuationState(
            int version,
            String currentGoalId,
            GoalType currentGoalType,
            GoalState lastGoalState,
            int oppositeEvidenceCount,
            double weightedOppositePressure,
            int firstOppositeActiveAge,
            int lastMeaningfulProgressActiveAge,
            long lastMeaningfulProgressShares,
            int activeGoalAge,
            int lastEvaluatedTick,
            GoalTerminationReason lastTerminationReason,
            Map<GoalType, Integer> sameDirectionCooldownUntil,
            Evaluation lastEvaluation) {
        public static final int CURRENT_VERSION = 1;

        public ContinuationState {
            currentGoalId = currentGoalId == null ? "" : currentGoalId.strip();
            sameDirectionCooldownUntil = sameDirectionCooldownUntil == null
                    ? Map.of() : Map.copyOf(sameDirectionCooldownUntil);
            if (version != CURRENT_VERSION || oppositeEvidenceCount < 0
                    || !Double.isFinite(weightedOppositePressure)
                    || weightedOppositePressure < 0.0 || firstOppositeActiveAge < -1
                    || lastMeaningfulProgressActiveAge < 0
                    || lastMeaningfulProgressShares < 0 || activeGoalAge < 0
                    || lastEvaluatedTick < -1) {
                throw new IllegalArgumentException("invalid Lao Wang lifecycle continuation");
            }
            boolean hasGoal = !currentGoalId.isEmpty();
            if (hasGoal != (currentGoalType != null)
                    || hasGoal != (lastGoalState != null)
                    || hasGoal != (lastEvaluatedTick >= 0)
                    || firstOppositeActiveAge > activeGoalAge
                    || lastMeaningfulProgressActiveAge > activeGoalAge) {
                throw new IllegalArgumentException("inconsistent Lao Wang lifecycle owner state");
            }
            if (!hasGoal && (oppositeEvidenceCount != 0
                    || weightedOppositePressure != 0.0 || firstOppositeActiveAge != -1
                    || activeGoalAge != 0 || lastMeaningfulProgressShares != 0
                    || lastTerminationReason != null || lastEvaluation != null)) {
                throw new IllegalArgumentException("empty lifecycle owner has non-empty clocks");
            }
            for (Map.Entry<GoalType, Integer> cooldown : sameDirectionCooldownUntil.entrySet()) {
                if (cooldown.getKey() == null || cooldown.getValue() == null
                        || cooldown.getValue() < 0) {
                    throw new IllegalArgumentException("invalid Lao Wang lifecycle cooldown");
                }
            }
            if (lastEvaluation != null && (!lastEvaluation.goalId().equals(currentGoalId)
                    || lastEvaluation.goalType() != currentGoalType
                    || lastEvaluation.tick() != lastEvaluatedTick)) {
                throw new IllegalArgumentException("cached lifecycle evaluation owner mismatch");
            }
        }
    }

    public record Snapshot(
            String goalId,
            GoalType goalType,
            int oppositeEvidenceCount,
            double weightedOppositePressure,
            int oppositeEvidenceAge,
            int ticksSinceMeaningfulProgress,
            int activeGoalAge,
            long lastMeaningfulProgressShares,
            GoalTerminationReason lastTerminationReason,
            int lastEvaluatedTick,
            Map<GoalType, Integer> sameDirectionCooldownUntil) {
        public Snapshot {
            goalId = goalId == null ? "" : goalId;
            if (oppositeEvidenceCount < 0 || !Double.isFinite(weightedOppositePressure)
                    || weightedOppositePressure < 0.0 || oppositeEvidenceAge < 0
                    || ticksSinceMeaningfulProgress < 0 || activeGoalAge < 0
                    || lastMeaningfulProgressShares < 0 || lastEvaluatedTick < -1) {
                throw new IllegalArgumentException("invalid Lao Wang lifecycle snapshot");
            }
            sameDirectionCooldownUntil = sameDirectionCooldownUntil == null
                    ? Map.of() : Map.copyOf(sameDirectionCooldownUntil);
        }
    }
}
