package StockMainAction.model.agent;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AgentGoalTest {
    @Test
    public void lifecycleKeepsRelativeTargetAndTerminalState() {
        AgentGoal created = AgentGoal.created(
                "actor.kevin.goal.1", "actor.kevin", "台積電",
                GoalType.BUILD_POSITION, 100, 25, 4, "test");

        assertEquals(GoalState.CREATED, created.state());
        assertEquals(125L, created.targetSettledShares());

        AgentGoal active = created.activate(4);
        AgentGoal paused = active.pause(5);
        AgentGoal resumed = paused.resume(6);
        AgentGoal completed = resumed.complete(7);
        AgentGoal aborted = active.abort(8);

        assertEquals(GoalState.ACTIVE, active.state());
        assertEquals(GoalState.PAUSED, paused.state());
        assertEquals(GoalState.ACTIVE, resumed.state());
        assertEquals(GoalState.COMPLETED, completed.state());
        assertEquals(GoalState.ABORTED, aborted.state());
        assertTrue(completed.isTerminal());
    }

    @Test(expected = IllegalStateException.class)
    public void completedGoalCannotBeActivatedAgain() {
        AgentGoal.created("g", "actor.kevin", "台積電", GoalType.REDUCE_POSITION,
                100, 20, 1, "test").activate(1).complete(2).activate(3);
    }
}
