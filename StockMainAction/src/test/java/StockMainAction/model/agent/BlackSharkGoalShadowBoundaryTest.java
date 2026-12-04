package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import StockMainAction.model.belief.BeliefRuntimeMode;
import org.junit.Test;

/** Phase2D.3 information and mode boundary tests. */
public class BlackSharkGoalShadowBoundaryTest {
    @Test
    public void interpreterRequiresTheBlackSharkOwnerAndCurrentObservationTick() {
        BlackSharkBeliefGoalInterpreter interpreter = new BlackSharkBeliefGoalInterpreter();
        expectIllegalArgument(
                () -> interpreter.assess(new StockMainAction.model.belief.BeliefView(
                        "actor.other", 2, java.util.Map.of()), 2));
        expectIllegalArgument(
                () -> interpreter.assess(BlackSharkGoalShadowTestSupport.buildView(2), 3));
    }

    @Test
    public void sharedBeliefGoalModesRemainCompatibilityRejections() {
        BlackSharkBeliefRuntime runtime = new BlackSharkBeliefRuntime(
                BlackSharkGoalShadowTestSupport.ACTOR_ID);
        expectIllegalArgument(
                () -> runtime.requestMode(BeliefRuntimeMode.GOAL_SHADOW));
        expectIllegalArgument(
                () -> runtime.requestMode(BeliefRuntimeMode.GOAL_AWARE));
        assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF, runtime.mode());
    }

    @Test
    public void shadowRuntimeHasNoEvaluationAuthorityWhenInactive() {
        BlackSharkGoalShadowRuntime runtime = new BlackSharkGoalShadowRuntime(
                BlackSharkGoalShadowTestSupport.ACTOR_ID,
                BlackSharkGoalShadowTestSupport.SYMBOL);
        try {
            runtime.evaluate(BlackSharkGoalShadowTestSupport.context(0),
                    BlackSharkGoalShadowTestSupport.buildView(0),
                    BlackSharkGoalShadowTestSupport.candidates(0), null);
            fail("inactive shadow runtime must not evaluate");
        } catch (IllegalStateException expected) {
            // Inactive is an explicit actor-local gate.
        }
    }

    private static void expectIllegalArgument(Runnable action) {
        try {
            action.run();
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // Expected boundary rejection.
        }
    }
}
