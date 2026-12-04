package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefProposition;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalBias;
import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Deterministic fixtures shared by the Phase2D.3 Black Shark tests. */
public final class BlackSharkGoalShadowTestSupport {
    public static final String ACTOR_ID = BlackSharkGoalThesis.ACTOR_ID;
    public static final String SYMBOL = "台積電";

    private BlackSharkGoalShadowTestSupport() { }

    public static AgentIdentity identity() {
        return new AgentIdentity(ACTOR_ID, "Black Shark Capital", "INSTITUTIONAL",
                "FOREIGN_1", "FOREIGN", true, "test actor");
    }

    public static AgentRuntimeContext context(int tick) {
        return context(tick, 100_000_000L, 1_000);
    }

    public static AgentRuntimeContext context(int tick, long availableCashCents, int shares) {
        MarketSnapshot market = new MarketSnapshot(
                tick, 10.0, 10.0, 50.0, 0.02, 0.30,
                9.9, 10.1, 80, 60,
                availableCashCents / 100.0, shares,
                availableCashCents / 100.0, shares,
                shares > 0 ? 10.0 : 0.0, 0,
                0.10, 55.0, 10.0, 1_000.0, 120, 0.20,
                "UP_CONTINUATION");
        return AgentRuntimeContext.observation(identity(), market,
                new AccountSnapshot(availableCashCents, 0, shares, 0),
                MarketEventDefinition.Effect.none(), 0, 0);
    }

    public static BlackSharkGoalCandidate.Candidates candidates(int tick) {
        return BlackSharkGoalCandidate.Candidates.from(context(tick));
    }

    public static BeliefView buildView(int tick) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        values.put(key(BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE),
                snapshot(BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE,
                        BeliefStance.SUPPORT, BeliefLifecycle.ACTIVE, .90, tick));
        values.put(key(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE),
                snapshot(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE,
                        BeliefStance.SUPPORT, BeliefLifecycle.ACTIVE, .80, tick));
        values.put(key(BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE),
                snapshot(BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE,
                        BeliefStance.SUPPORT, BeliefLifecycle.ACTIVE, .70, tick));
        // Impact is context only.  It must not become a sole Goal authority.
        values.put(key(BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE),
                snapshot(BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE,
                        BeliefStance.UNKNOWN, BeliefLifecycle.ACTIVE, 0.0, tick));
        return new BeliefView(ACTOR_ID, tick, values);
    }

    public static BeliefView buildViewWithLiquidityUnknown(int tick) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>(buildView(tick).snapshots());
        values.put(key(BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE),
                snapshot(BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE,
                        BeliefStance.UNKNOWN, BeliefLifecycle.ACTIVE, 0.0, tick));
        return new BeliefView(ACTOR_ID, tick, values);
    }

    public static BeliefView buildAndDistributionContradictionView(int tick) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>(buildView(tick).snapshots());
        values.put(key(BlackSharkBeliefVocabulary.DISTRIBUTION_RISK),
                snapshot(BlackSharkBeliefVocabulary.DISTRIBUTION_RISK,
                        BeliefStance.SUPPORT, BeliefLifecycle.ACTIVE, .90, tick));
        return new BeliefView(ACTOR_ID, tick, values);
    }

    public static BeliefView reduceView(int tick) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        values.put(key(BlackSharkBeliefVocabulary.DISTRIBUTION_RISK),
                snapshot(BlackSharkBeliefVocabulary.DISTRIBUTION_RISK,
                        BeliefStance.SUPPORT, BeliefLifecycle.ACTIVE, .90, tick));
        values.put(key(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE),
                snapshot(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE,
                        BeliefStance.OPPOSE, BeliefLifecycle.ACTIVE, .80, tick));
        values.put(key(BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE),
                snapshot(BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE,
                        BeliefStance.OPPOSE, BeliefLifecycle.ACTIVE, .70, tick));
        values.put(key(BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE),
                snapshot(BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE,
                        BeliefStance.UNKNOWN, BeliefLifecycle.ACTIVE, 0.0, tick));
        return new BeliefView(ACTOR_ID, tick, values);
    }

    public static BeliefView primaryOnlyBuildView(int tick) {
        return new BeliefView(ACTOR_ID, tick, Map.of(
                key(BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE),
                snapshot(BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE,
                        BeliefStance.SUPPORT, BeliefLifecycle.ACTIVE, .90, tick)));
    }

    public static BeliefView unknownView(int tick) {
        return uniformView(tick, BeliefStance.UNKNOWN, BeliefLifecycle.UNKNOWN);
    }

    public static BeliefView staleView(int tick) {
        return uniformView(tick, BeliefStance.SUPPORT, BeliefLifecycle.STALE);
    }

    public static BeliefView retiredView(int tick) {
        return uniformView(tick, BeliefStance.SUPPORT, BeliefLifecycle.RETIRED);
    }

    public static TacticalAssessment neutralTactical(int tick) {
        return TacticalAssessment.neutral(tick);
    }

    public static TacticalAssessment bullishTactical(int tick) {
        return new TacticalAssessment(TacticalBias.BULLISH, true, .80,
                TacticalAction.BUY, "fixture bullish", tick);
    }

    public static TacticalAssessment bearishTactical(int tick) {
        return new TacticalAssessment(TacticalBias.BEARISH, true, .80,
                TacticalAction.SELL, "fixture bearish", tick);
    }

    public static TacticalAssessment lowConfidenceTactical(int tick) {
        return new TacticalAssessment(TacticalBias.BULLISH, true, .10,
                TacticalAction.BUY, "fixture low confidence", tick);
    }

    public static RiskAssessment normalRisk() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, true, true, false, 0, 0, 0.0, "NORMAL", null);
    }

    public static RiskAssessment defensiveRisk() {
        return new RiskAssessment(RiskAssessment.State.DEFENSIVE,
                RiskAssessment.Cause.STOP_DISTANCE, true, true, false, false,
                false, 0, 1, .02, "DEFENSIVE", null);
    }

    public static RiskAssessment resolvedRisk() {
        return new RiskAssessment(RiskAssessment.State.RESOLVED, RiskAssessment.Cause.NONE,
                false, false, true, true, false, 1, 0, 0.0, "RESOLVED", null);
    }

    public static BeliefKey key(BeliefProposition proposition) {
        return new BeliefKey(BeliefSubject.market(), proposition);
    }

    private static BeliefView uniformView(
            int tick, BeliefStance stance, BeliefLifecycle lifecycle) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        for (BeliefProposition proposition : BlackSharkBeliefVocabulary.all()) {
            values.put(key(proposition), snapshot(proposition, stance, lifecycle,
                    stance == BeliefStance.UNKNOWN ? 0.0 : .50, tick));
        }
        return new BeliefView(ACTOR_ID, tick, values);
    }

    private static BeliefSnapshot snapshot(
            BeliefProposition proposition, BeliefStance stance,
            BeliefLifecycle lifecycle, double confidence, int tick) {
        long evidenceTick = lifecycle == BeliefLifecycle.ACTIVE ? tick : Math.max(0, tick - 20L);
        return new BeliefSnapshot(key(proposition), stance, confidence, lifecycle,
                evidenceTick, evidenceTick, -1, EvidenceCategory.PRICE_ACTION, List.of());
    }
}
