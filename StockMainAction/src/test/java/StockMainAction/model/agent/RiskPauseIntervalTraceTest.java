package StockMainAction.model.agent;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderType;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RiskPauseIntervalTraceTest {
    @Test
    public void recordsClosedCanonicalPauseIntervalWithCauseAndDuration() {
        KevinGoalDiagnostics diagnostics = new KevinGoalDiagnostics();
        AgentGoal active = goal().activate(1);
        diagnostics.recordGoalTransition(null, active);
        AgentGoal paused = active.pause(2);
        diagnostics.recordRiskPauseCause(2, active.goalId(), "STOP_DISTANCE");
        diagnostics.recordGoalTransition(active, paused);
        diagnostics.recordRiskEvaluation(3, active.goalId(), "STOP_DISTANCE", false, false);
        diagnostics.recordRiskEvaluation(5, active.goalId(), "STOP_DISTANCE", true, false);
        AgentGoal resumed = paused.resume(5);
        diagnostics.recordGoalTransition(paused, resumed);

        KevinGoalDiagnosticsSnapshot snapshot = diagnostics.snapshot(4);
        RiskPauseInterval interval = snapshot.pauseIntervals().get(0);
        assertEquals("actor.kevin.goal.trace", interval.goalId());
        assertEquals(2, interval.startTick());
        assertEquals(5, interval.endTick());
        assertEquals(3, interval.durationTicks());
        assertEquals("STOP_DISTANCE", interval.riskCause());
        assertTrue(interval.closed());
        assertFalse(interval.fallbackActive());
    }

    @Test
    public void exposesOpenPauseIntervalForNextPhaseLongRunTrace() {
        KevinGoalDiagnostics diagnostics = new KevinGoalDiagnostics();
        AgentGoal active = goal().activate(1);
        diagnostics.recordGoalTransition(null, active);
        AgentGoal paused = active.pause(2);
        diagnostics.recordRiskPauseCause(2, active.goalId(), "RISK_PAUSE_FALLBACK");
        diagnostics.recordGoalTransition(active, paused);
        diagnostics.recordRiskEvaluation(10, active.goalId(), "RISK_PAUSE_FALLBACK", false, true);
        diagnostics.recordEndState(paused, new GoalProgress(0, 0, 5, 5, false), 10);

        RiskPauseInterval interval = diagnostics.snapshot(3).pauseIntervals().get(0);
        assertEquals(2, interval.startTick());
        assertEquals(10, interval.endTick());
        assertFalse(interval.closed());
        assertTrue(interval.fallbackActive());
    }

    private static AgentGoal goal() {
        return AgentGoal.created("actor.kevin.goal.trace", "actor.kevin", "台積電",
                GoalType.BUILD_POSITION, 0, 5, 0, "trace");
    }
}
