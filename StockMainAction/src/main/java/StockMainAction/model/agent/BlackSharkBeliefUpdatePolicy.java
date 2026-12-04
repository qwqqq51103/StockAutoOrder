package StockMainAction.model.agent;

import StockMainAction.model.belief.BeliefCapacityPolicy;
import StockMainAction.model.belief.BeliefDecayPolicy;
import StockMainAction.model.belief.BeliefUpdatePolicy;
import StockMainAction.model.belief.EvidenceCategory;
import java.util.EnumMap;

/**
 * Frozen initial Black Shark cognitive profile.  The values are intentionally
 * institutional-specific and are not copied from Lao Wang's retail profile.
 * They are characterization defaults, not a trading-performance tuning grid.
 */
public final class BlackSharkBeliefUpdatePolicy {
    private BlackSharkBeliefUpdatePolicy() { }

    public static BeliefUpdatePolicy defaults() {
        EnumMap<EvidenceCategory, Double> weights = new EnumMap<>(EvidenceCategory.class);
        for (EvidenceCategory category : EvidenceCategory.values()) weights.put(category, 1.0);
        weights.put(EvidenceCategory.PRICE_ACTION, 0.95);
        weights.put(EvidenceCategory.TRADE_FLOW, 0.98);
        weights.put(EvidenceCategory.ORDER_BOOK, 0.82);
        weights.put(EvidenceCategory.LIQUIDITY, 0.96);
        weights.put(EvidenceCategory.OWN_EXECUTION, 0.88);
        weights.put(EvidenceCategory.OWN_POSITION, 0.96);
        return new BeliefUpdatePolicy(
                0.31, 0.36, 1.0, 0.24, 0.32, 0.12, weights);
    }

    public static BeliefDecayPolicy decay() {
        EnumMap<EvidenceCategory, Double> retention = new EnumMap<>(EvidenceCategory.class);
        for (EvidenceCategory category : EvidenceCategory.values()) retention.put(category, 0.988);
        retention.put(EvidenceCategory.PUBLIC_EVENT, 0.95);
        retention.put(EvidenceCategory.PUBLIC_NEWS, 0.975);
        retention.put(EvidenceCategory.OWN_EXECUTION, 0.992);
        return new BeliefDecayPolicy(retention, 16, 64);
    }

    public static BeliefCapacityPolicy capacity() {
        return new BeliefCapacityPolicy(8, 3, 128);
    }
}
