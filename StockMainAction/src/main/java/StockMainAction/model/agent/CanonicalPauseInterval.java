package StockMainAction.model.agent;

import java.util.Objects;

/** Bounded private pause trace used for shadow characterization only. */
public record CanonicalPauseInterval(
        String goalId,
        int startTick,
        int endTick,
        GoalDecisionReason reason,
        int defensiveTicks,
        boolean fallbackObserved,
        boolean resolved) {

    public CanonicalPauseInterval {
        goalId = Objects.requireNonNull(goalId, "goalId");
        if (startTick < 0 || endTick < -1 || (endTick >= 0 && endTick < startTick)
                || defensiveTicks < 0) {
            throw new IllegalArgumentException("invalid canonical pause interval");
        }
        reason = Objects.requireNonNull(reason, "reason");
    }

    public CanonicalPauseInterval withTick(int tick, boolean defensive, boolean fallback) {
        if (tick < startTick) throw new IllegalArgumentException("pause tick precedes start");
        return new CanonicalPauseInterval(goalId, startTick, tick, reason,
                defensive ? defensiveTicks + 1 : defensiveTicks,
                fallbackObserved || fallback, resolved);
    }

    public CanonicalPauseInterval close(int tick, boolean resolved) {
        if (tick < startTick) throw new IllegalArgumentException("pause close precedes start");
        return new CanonicalPauseInterval(goalId, startTick, tick, reason,
                defensiveTicks, fallbackObserved, resolved);
    }
}
