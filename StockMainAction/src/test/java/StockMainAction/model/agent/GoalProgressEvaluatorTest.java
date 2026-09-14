package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GoalProgressEvaluatorTest {
    private final GoalProgressEvaluator evaluator = new GoalProgressEvaluator();

    @Test
    public void buildProgressUsesSettledTotalAndCompletesOnOvershoot() {
        AgentGoal goal = AgentGoal.created("g", "actor.kevin", "台積電",
                GoalType.BUILD_POSITION, 10, 5, 1, "test").activate(1);

        GoalProgress noFill = evaluator.evaluate(goal, new AccountSnapshot(100_000, 0, 10, 0));
        GoalProgress partial = evaluator.evaluate(goal, new AccountSnapshot(100_000, 0, 13, 0));
        GoalProgress overshoot = evaluator.evaluate(goal, new AccountSnapshot(100_000, 0, 16, 0));

        assertEquals(0L, noFill.progressShares());
        assertFalse(noFill.completed());
        assertEquals(3L, partial.progressShares());
        assertEquals(2L, partial.remainingShares());
        assertEquals(6L, overshoot.progressShares());
        assertTrue(overshoot.completed());
    }

    @Test
    public void reduceProgressDoesNotTreatFrozenSharesAsSettlement() {
        AgentGoal goal = AgentGoal.created("g", "actor.kevin", "台積電",
                GoalType.REDUCE_POSITION, 10, 4, 1, "test").activate(1);

        GoalProgress reservedOnly = evaluator.evaluate(goal, new AccountSnapshot(100_000, 0, 6, 4));
        GoalProgress settled = evaluator.evaluate(goal, new AccountSnapshot(100_000, 0, 6, 0));

        assertEquals(10L, reservedOnly.currentSettledShares());
        assertEquals(0L, reservedOnly.progressShares());
        assertEquals(6L, settled.currentSettledShares());
        assertEquals(4L, settled.progressShares());
        assertTrue(settled.completed());
    }

    @Test
    public void noFillRejectedAndCancelledOutcomesRemainAtTheSameProgress() {
        AgentGoal goal = AgentGoal.created("g", "actor.kevin", "台積電",
                GoalType.BUILD_POSITION, 10, 5, 1, "test").activate(1);
        AccountSnapshot unchangedSettledAccount = new AccountSnapshot(100_000, 0, 10, 0);

        GoalProgress noFill = evaluator.evaluate(goal, unchangedSettledAccount);
        GoalProgress rejected = evaluator.evaluate(goal, unchangedSettledAccount);
        GoalProgress cancelled = evaluator.evaluate(goal, unchangedSettledAccount);

        assertEquals(0L, noFill.progressShares());
        assertEquals(0L, rejected.progressShares());
        assertEquals(0L, cancelled.progressShares());
        assertFalse(noFill.completed() || rejected.completed() || cancelled.completed());
    }
}
