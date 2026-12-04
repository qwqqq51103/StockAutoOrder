package StockMainAction.model.agent;

import StockMainAction.model.belief.BeliefProposition;
import java.util.List;

/** Versioned, actor-specific proposition vocabulary for Black Shark V1. */
public final class BlackSharkBeliefVocabulary {
    public static final BeliefProposition INSTITUTIONAL_TREND_PERSISTENCE =
            proposition("institutional_trend_persistence", "MARKET_REGIME");
    public static final BeliefProposition ACCUMULATION_ACCEPTANCE =
            proposition("accumulation_acceptance", "INSTITUTIONAL_EXPOSURE");
    public static final BeliefProposition DISTRIBUTION_RISK =
            proposition("distribution_risk", "INSTITUTIONAL_EXPOSURE");
    public static final BeliefProposition LIQUIDITY_ACCEPTANCE =
            proposition("liquidity_acceptance", "LIQUIDITY");
    public static final BeliefProposition MARKET_IMPACT_TOLERANCE =
            proposition("market_impact_tolerance", "EXECUTION_CONTEXT");
    public static final BeliefProposition NEWS_DIRECTIONAL_OUTLOOK =
            proposition("news_directional_outlook", "PUBLIC_NEWS");

    private static final List<BeliefProposition> ALL = List.of(
            INSTITUTIONAL_TREND_PERSISTENCE,
            ACCUMULATION_ACCEPTANCE,
            DISTRIBUTION_RISK,
            LIQUIDITY_ACCEPTANCE,
            MARKET_IMPACT_TOLERANCE,
            NEWS_DIRECTIONAL_OUTLOOK);

    private BlackSharkBeliefVocabulary() { }

    public static List<BeliefProposition> all() {
        return ALL;
    }

    private static BeliefProposition proposition(String id, String category) {
        return new BeliefProposition("black_shark", id, category, 1);
    }
}
