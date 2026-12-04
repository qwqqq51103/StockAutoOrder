package StockMainAction.model.intelligence.activity;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidence;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalExplanationKey;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.List;

public final class ParticipantActivityTestSupport {
    private ParticipantActivityTestSupport() {
    }

    public static PublicMarketIntelligenceView view(long tick, MarketSignal... signals) {
        return view(tick, List.of(), signals);
    }

    public static PublicMarketIntelligenceView view(
            long tick, List<MarketSignalType> insufficient, MarketSignal... signals) {
        return new PublicMarketIntelligenceView(
                tick, "TEST", List.of(signals), List.of(), insufficient, List.of(), 0);
    }

    public static MarketSignal signal(
            MarketSignalType type,
            long tick,
            MarketSignalBias bias,
            MarketSignalCondition condition,
            SignalStrength strength) {
        return new MarketSignal(
                type, tick, tick, tick, tick + 2, SignalFreshness.CURRENT,
                bias, condition, strength, SignalEvidenceQuality.HIGH,
                explanation(type), new SignalEvidence(1.0, 1.0, 12));
    }

    private static SignalExplanationKey explanation(MarketSignalType type) {
        return switch (type) {
            case PRICE_TREND -> SignalExplanationKey.PRICE_RECENT_TREND;
            case VOLATILITY_CONDITION -> SignalExplanationKey.VOLATILITY_RELATIVE_BASELINE;
            case VOLUME_SURGE -> SignalExplanationKey.VOLUME_RELATIVE_BASELINE;
            case TRADE_FLOW_PRESSURE -> SignalExplanationKey.TRADE_FLOW_AGGREGATE;
            case ORDER_BOOK_IMBALANCE -> SignalExplanationKey.ORDER_BOOK_VISIBLE_DEPTH;
            case SPREAD_CONDITION -> SignalExplanationKey.SPREAD_IN_TICKS;
            case LIQUIDITY_THINNESS -> SignalExplanationKey.LIQUIDITY_RELATIVE_BASELINE;
            case LARGE_TRADE_ACTIVITY -> SignalExplanationKey.LARGE_TRADE_RELATIVE_BASELINE;
        };
    }
}
