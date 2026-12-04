package StockMainAction.model.agent;

import StockMainAction.model.belief.BeliefProposition;

/** Minimal versioned Lao Wang V1 proposition vocabulary. */
public final class LaoWangBeliefVocabulary {
    public static final BeliefProposition BREAKOUT_GENUINE =
            new BeliefProposition("market", "breakout_genuine", "MARKET_REGIME", 1);
    public static final BeliefProposition BREAKOUT_EXHAUSTED =
            new BeliefProposition("market", "breakout_exhausted", "MARKET_REGIME", 1);
    public static final BeliefProposition BUYING_PRESSURE_STRENGTHENING =
            new BeliefProposition("market", "buying_pressure_strengthening", "TRADE_FLOW", 1);
    public static final BeliefProposition SELLING_PRESSURE_STRENGTHENING =
            new BeliefProposition("market", "selling_pressure_strengthening", "TRADE_FLOW", 1);
    public static final BeliefProposition BID_DEPTH_DOMINANT_V2 =
            new BeliefProposition("market", "bid_depth_dominant", "TRADE_FLOW", 2);
    public static final BeliefProposition ASK_DEPTH_DOMINANT_V2 =
            new BeliefProposition("market", "ask_depth_dominant", "TRADE_FLOW", 2);
    public static final BeliefProposition LIQUIDITY_TIGHTENING =
            new BeliefProposition("market", "liquidity_tightening", "LIQUIDITY", 1);

    private LaoWangBeliefVocabulary() { }
}
