package StockMainAction.model.agent;

import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.EvidenceDirection;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.belief.PublicMarketDepthObservation;
import java.util.ArrayList;
import java.util.List;

/**
 * Lao Wang V1 actor-specific observation policy. It emits bounded evidence,
 * never a truth value and never an order/Goal decision.
 */
public final class LaoWangBeliefExtractor {
    private static final BeliefSubject MARKET = BeliefSubject.market();

    public List<Evidence> extract(ActorObservation observation) {
        return extract(observation, LaoWangPressurePolicy.ORDER_VOLUME_V1);
    }

    public List<Evidence> extractDepthV2(ActorObservation observation) {
        return extract(observation, LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2);
    }

    private List<Evidence> extract(
            ActorObservation observation, LaoWangPressurePolicy pressurePolicy) {
        if (observation == null) return List.of();
        long tick = observation.tick();
        var market = observation.publicMarket();
        var book = observation.publicOrderBook();
        var derived = observation.derivedMarket();
        List<Evidence> evidence = new ArrayList<>();

        double trend = finiteOrZero(market.trend());
        double rsi = finiteOrZero(market.rsi());
        double volatility = finiteOrZero(market.volatility());
        if (trend > 0.04) {
            add(evidence, LaoWangBeliefVocabulary.BREAKOUT_GENUINE, tick,
                    EvidenceCategory.PRICE_ACTION, EvidenceSource.PUBLIC_MARKET,
                    EvidenceDirection.SUPPORT, clamp(Math.abs(trend) * 1.8), "price_action.trend");
        } else if (trend < -0.04) {
            add(evidence, LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, tick,
                    EvidenceCategory.PRICE_ACTION, EvidenceSource.PUBLIC_MARKET,
                    EvidenceDirection.SUPPORT, clamp(Math.abs(trend) * 1.4), "price_action.reversal");
        }
        if (trend > 0.18 && (rsi >= 68.0 || volatility >= 0.04)) {
            add(evidence, LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, tick,
                    EvidenceCategory.PRICE_ACTION, EvidenceSource.DERIVED_PUBLIC,
                    EvidenceDirection.SUPPORT, clamp(0.25 + Math.abs(trend)), "price_action.exhaustion");
        }

        if (pressurePolicy == LaoWangPressurePolicy.ORDER_VOLUME_V1) {
            double imbalance = derived.orderBookImbalance();
            if (imbalance > 0.18) {
                add(evidence, LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING, tick,
                        EvidenceCategory.ORDER_BOOK, EvidenceSource.PUBLIC_ORDER_BOOK,
                        EvidenceDirection.SUPPORT, clamp(Math.abs(imbalance) * 1.5),
                        "order_book.buy_pressure");
            } else if (imbalance < -0.18) {
                add(evidence, LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, tick,
                        EvidenceCategory.ORDER_BOOK, EvidenceSource.PUBLIC_ORDER_BOOK,
                        EvidenceDirection.SUPPORT, clamp(Math.abs(imbalance) * 1.5),
                        "order_book.sell_pressure");
            }
        } else {
            addDepthPressure(evidence, observation.publicMarketDepth(), tick);
        }

        double depth = Math.max(0.0, book.bidVolume() + (double) book.askVolume());
        if (derived.spreadRatio() >= 0.006 || depth <= 80.0) {
            double strength = derived.spreadRatio() >= 0.006
                    ? clamp(derived.spreadRatio() * 45.0) : 0.25;
            add(evidence, LaoWangBeliefVocabulary.LIQUIDITY_TIGHTENING, tick,
                    EvidenceCategory.LIQUIDITY, EvidenceSource.DERIVED_PUBLIC,
                    EvidenceDirection.SUPPORT, strength, "liquidity.spread_depth");
        }
        return List.copyOf(evidence);
    }

    private static void addDepthPressure(
            List<Evidence> target, PublicMarketDepthObservation depth, long tick) {
        if (depth == null
                || depth.bids().availability() != PublicMarketDepthObservation.Availability.AVAILABLE
                || depth.asks().availability() != PublicMarketDepthObservation.Availability.AVAILABLE
                || depth.bids().levels().isEmpty()
                || depth.asks().levels().isEmpty()) {
            return;
        }
        double bidVolume = totalDepth(depth.bids());
        double askVolume = totalDepth(depth.asks());
        double total = bidVolume + askVolume;
        if (!(total > 0.0) || !Double.isFinite(total)) return;
        double imbalance = (bidVolume - askVolume) / total;
        if (!Double.isFinite(imbalance) || imbalance == 0.0) return;
        if (imbalance > 0.0) {
            add(target, LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2, tick,
                    EvidenceCategory.ORDER_BOOK, EvidenceSource.PUBLIC_ORDER_BOOK,
                    EvidenceDirection.SUPPORT, Math.abs(imbalance),
                    "order_book.depth5.bid_dominant.v2");
        } else {
            add(target, LaoWangBeliefVocabulary.ASK_DEPTH_DOMINANT_V2, tick,
                    EvidenceCategory.ORDER_BOOK, EvidenceSource.PUBLIC_ORDER_BOOK,
                    EvidenceDirection.SUPPORT, Math.abs(imbalance),
                    "order_book.depth5.ask_dominant.v2");
        }
    }

    private static double totalDepth(PublicMarketDepthObservation.SideDepth side) {
        double total = 0.0;
        for (PublicMarketDepthObservation.Level level : side.levels()) {
            total += level.remainingVolume();
        }
        return total;
    }

    private static void add(List<Evidence> target, StockMainAction.model.belief.BeliefProposition proposition,
            long tick, EvidenceCategory category, EvidenceSource source,
            EvidenceDirection direction, double strength, String provenance) {
        target.add(new Evidence(new BeliefKey(MARKET, proposition), tick, category, source,
                direction, clamp(strength), 0.75, 1.0, provenance));
    }

    private static double finiteOrZero(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
