package StockMainAction.model.agent;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class KevinCadencePolicyTest {
    @Test
    public void waitSchedulesRecheckWithoutStartingTradeCooldown() {
        KevinCadencePolicy policy = new KevinCadencePolicy(
                new KevinCadenceProfile(true, 3, 8, 2));

        KevinCadencePolicy.Evaluation initial = policy.beforeSourceEvaluation(
                10, "actor.kevin.goal.1", false);
        assertTrue(initial.sourceAllowed());
        assertTrue(policy.recordSourceEvaluation(10, "actor.kevin.goal.1"));

        policy.recordWait(10, "actor.kevin.goal.1", null);

        assertEquals(13, policy.recheckNotBeforeTick());
        assertEquals(0, policy.tradeCooldownUntilTick());
        KevinCadencePolicy.Evaluation delayed = policy.beforeSourceEvaluation(
                12, "actor.kevin.goal.1", false);
        assertFalse(delayed.sourceAllowed());
        assertEquals(KevinCadencePolicy.Gate.TACTICAL_RECHECK_DELAY, delayed.gate());
        assertEquals(1L, policy.sourceSkippedByCadence());

        assertTrue(policy.beforeSourceEvaluation(13, "actor.kevin.goal.1", false).sourceAllowed());
    }

    @Test
    public void acceptedIntentStartsFullCooldownUsingSourceSuggestion() {
        KevinCadencePolicy policy = new KevinCadencePolicy(
                new KevinCadenceProfile(true, 3, 8, 2));

        policy.recordAccepted(20, "actor.kevin.goal.1", 11);

        assertEquals(31, policy.tradeCooldownUntilTick());
        KevinCadencePolicy.Evaluation blocked = policy.beforeSourceEvaluation(
                30, "actor.kevin.goal.1", false);
        assertFalse(blocked.sourceAllowed());
        assertEquals(KevinCadencePolicy.Gate.TRADE_COOLDOWN, blocked.gate());
        assertEquals(1L, policy.sourceSkippedByTradeCooldown());
        assertTrue(policy.beforeSourceEvaluation(31, "actor.kevin.goal.1", false).sourceAllowed());
    }

    @Test
    public void rejectedAttemptUsesBoundedBackoffOnly() {
        KevinCadencePolicy policy = new KevinCadencePolicy(
                new KevinCadenceProfile(true, 3, 8, 2));

        policy.recordNoOpOrRejected(5, "actor.kevin.goal.1");

        assertEquals(0, policy.tradeCooldownUntilTick());
        assertEquals(7, policy.rejectionBackoffUntilTick());
        assertFalse(policy.beforeSourceEvaluation(6, "actor.kevin.goal.1", false).sourceAllowed());
        assertEquals(KevinCadencePolicy.Gate.TACTICAL_RECHECK_DELAY,
                policy.beforeSourceEvaluation(6, "actor.kevin.goal.1", false).gate());
        assertTrue(policy.beforeSourceEvaluation(7, "actor.kevin.goal.1", false).sourceAllowed());
    }

    @Test
    public void riskOwnedCycleIsNotBlockedByNormalTradeCooldown() {
        KevinCadencePolicy policy = new KevinCadencePolicy(
                new KevinCadenceProfile(true, 3, 8, 2));
        policy.recordAccepted(20, "actor.kevin.goal.1", 11);

        KevinCadencePolicy.Evaluation evaluation = policy.beforeSourceEvaluation(
                21, "actor.kevin.goal.1", true);

        assertTrue(evaluation.sourceAllowed());
        assertEquals(KevinCadencePolicy.Gate.RISK_OWNED, evaluation.gate());
    }

    @Test
    public void resetClearsGoalScopedStateAndCounters() {
        KevinCadencePolicy policy = new KevinCadencePolicy(KevinCadenceProfile.experimentalCandidate());
        policy.recordAccepted(20, "actor.kevin.goal.1", 5);
        policy.reset("actor.kevin.goal.1");

        assertEquals(0, policy.tradeCooldownUntilTick());
        assertEquals(0, policy.recheckNotBeforeTick());
        assertEquals(0L, policy.sourceEvaluations());
        assertEquals("", policy.lastFingerprintHash());
    }
}
