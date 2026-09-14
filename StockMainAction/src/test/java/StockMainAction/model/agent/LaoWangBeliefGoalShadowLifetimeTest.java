package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Phase2C.5.2 proposal/activation/terminal timestamp tests. */
public class LaoWangBeliefGoalShadowLifetimeTest {
    private static final String ACTOR = LaoWangRuntime.ACTOR_ID;

    @Test
    public void createAtTActivatesAtTPlusOneAndFirstEligibleCompletionHasZeroActiveTicks() {
        LaoWangGoalShadowRuntime runtime = new LaoWangGoalShadowRuntime(ACTOR, "TEST");
        runtime.applyActiveMode(true);
        LaoWangGoalShadowRuntime.Evaluation created = null;
        for (int tick = 0; tick < 3; tick++) {
            created = runtime.evaluate(context(tick, 0), support(tick), null,
                    BotDecision.hold("fixture"));
        }
        assertEquals(GoalDecisionOperation.CREATE, created.decision().operation());
        assertEquals(2, created.decision().tick());
        assertEquals(3, created.shadowGoal().createdTick());
        assertEquals(2, created.shadowGoal().proposalTick());
        assertEquals(3, created.shadowGoal().activationTick());
        assertEquals(ShadowGoalState.ACTIVE, created.shadowGoal().state());

        LaoWangGoalShadowRuntime.Evaluation completed = runtime.evaluate(
                context(3, 10), support(3), null, BotDecision.hold("fixture"));
        assertEquals(GoalDecisionReason.COMPLETED, completed.decision().reason());
        GoalShadowAttributionSnapshot.GoalLifetimeSample sample = runtime
                .diagnosticsSnapshot().attribution().goalLifetimes().get(0);
        assertEquals(2, sample.proposalTick());
        assertEquals(3, sample.activationTick());
        assertEquals(3, sample.terminalTick());
        assertEquals(0, sample.activeLifetimeTicks());
        assertFalse(sample.terminalizedOnProposalTick());
    }

    @Test
    public void invalidationLifetimeUsesActivationNotProposalTick() {
        LaoWangGoalShadowRuntime runtime = new LaoWangGoalShadowRuntime(ACTOR, "TEST");
        runtime.applyActiveMode(true);
        for (int tick = 0; tick < 3; tick++) {
            runtime.evaluate(context(tick, 0), support(tick), null,
                    BotDecision.hold("fixture"));
        }
        LaoWangGoalShadowRuntime.Evaluation terminal = null;
        for (int tick = 3; tick <= 5; tick++) {
            terminal = runtime.evaluate(context(tick, 0), contradiction(tick), null,
                    BotDecision.hold("fixture"));
        }
        assertEquals(GoalDecisionOperation.INVALIDATE, terminal.decision().operation());
        GoalShadowAttributionSnapshot.GoalLifetimeSample sample = runtime
                .diagnosticsSnapshot().attribution().goalLifetimes().get(0);
        assertNotNull(sample);
        assertEquals(2, sample.proposalTick());
        assertEquals(3, sample.activationTick());
        assertEquals(5, sample.terminalTick());
        assertEquals(2, sample.activeLifetimeTicks());
        assertFalse(sample.terminalizedOnProposalTick());
    }

    private static AgentRuntimeContext context(int tick, long shares) {
        long cash = 100_000;
        MarketSnapshot market = new MarketSnapshot(tick, 10.0, 10.0, 50.0, .1, 0.0,
                9.9, 10.1, 100, 100, cash / 100.0, (int) shares,
                cash / 100.0, (int) shares, shares > 0 ? 10.0 : 0.0, 0,
                0.0, 50.0, 10.0, 100.0, 100, 0.0, "fixture");
        AccountSnapshot account = new AccountSnapshot(cash, 0, (int) shares, 0);
        AgentIdentity identity = new AgentIdentity(ACTOR, "Lao Wang", "RETAIL",
                "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture");
        return AgentRuntimeContext.observation(identity, market, account,
                StockMainAction.model.game.MarketEventDefinition.Effect.none(), 0, 0);
    }

    private static BeliefView support(int tick) {
        return view(tick, LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED,
                LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING);
    }

    private static BeliefView contradiction(int tick) {
        return view(tick, LaoWangBeliefVocabulary.BREAKOUT_GENUINE);
    }

    private static BeliefView view(
            int tick, StockMainAction.model.belief.BeliefProposition... propositions) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        for (StockMainAction.model.belief.BeliefProposition proposition : propositions) {
            values.put(new BeliefKey(BeliefSubject.market(), proposition),
                    new BeliefSnapshot(new BeliefKey(BeliefSubject.market(), proposition),
                            BeliefStance.SUPPORT, .9, BeliefLifecycle.ACTIVE,
                            0, tick, -1, EvidenceCategory.PRICE_ACTION, List.of()));
        }
        return new BeliefView(ACTOR, tick, values);
    }
}
