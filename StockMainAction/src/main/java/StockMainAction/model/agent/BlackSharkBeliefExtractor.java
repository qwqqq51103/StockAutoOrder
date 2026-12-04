package StockMainAction.model.agent;

import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.EvidenceDirection;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.OwnOrderObservation;
import StockMainAction.model.belief.BeliefProposition;
import java.util.ArrayList;
import java.util.List;

/**
 * Black Shark V1 interpretation policy.  It consumes only the immutable
 * actor-scoped observation and emits bounded evidence; it never emits an
 * action, risk decision, execution proposal, order or price.
 */
public final class BlackSharkBeliefExtractor {
    private static final BeliefSubject MARKET = BeliefSubject.market();
    private static final double FOREIGN_POSITION_CAP = 0.34;

    public List<Evidence> extract(ActorObservation observation) {
        if (observation == null) return List.of();
        long tick = observation.tick();
        var market = observation.publicMarket();
        var book = observation.publicOrderBook();
        var flow = observation.publicTradeFlow();
        var own = observation.ownAccount();
        var derived = observation.derivedMarket();

        double price = finiteOrZero(market.price());
        double sma = finiteOrZero(market.sma());
        double trend = signedClamp(market.trend());
        double flowBias = signedClamp(flow.flowBias());
        double candle = signedClamp(market.candlePatternScore());
        double priceVsSma = sma > 0.0 ? signedClamp((price - sma) / sma * 4.0) : 0.0;
        double spreadRatio = finiteOrZero(derived.spreadRatio());
        double depth = Math.max(0.0, book.bidVolume() + (double) book.askVolume());
        double exposureRatio = exposureRatio(own.totalCashCents(), own.totalStocks(), price);
        boolean bookAvailable = book.bestBid() > 0.0 && book.bestAsk() > 0.0 && depth > 0.0;
        boolean publicPositive = trend >= 0.025 && flowBias >= 0.08
                && (priceVsSma >= 0.0 || candle >= 0.04);
        boolean publicNegative = trend <= -0.025 && flowBias <= -0.08
                && (priceVsSma <= 0.0 || candle <= -0.04);

        List<Evidence> evidence = new ArrayList<>();

        // Trend persistence requires more than one public signal.  A single
        // positive trend value is intentionally insufficient.
        if (publicPositive) {
            add(evidence, BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE,
                    tick, EvidenceCategory.PRICE_ACTION, EvidenceSource.DERIVED_PUBLIC,
                    EvidenceDirection.SUPPORT,
                    strength(average(abs(trend), abs(flowBias), abs(priceVsSma)), 0.22),
                    "public.trend_flow_price_alignment");
        } else if (publicNegative) {
            add(evidence, BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE,
                    tick, EvidenceCategory.PRICE_ACTION, EvidenceSource.DERIVED_PUBLIC,
                    EvidenceDirection.CONTRADICT,
                    strength(average(abs(trend), abs(flowBias), abs(priceVsSma)), 0.22),
                    "public.trend_flow_price_break");
        }

        // Accumulation is an institutional interpretation: public direction
        // must be accompanied by own capacity and a currently usable public
        // book.  It does not create capacity or submit a buy order.
        boolean capacityAvailable = exposureRatio < FOREIGN_POSITION_CAP * 0.92
                && own.totalCashCents() > 0;
        boolean liquidityUsable = bookAvailable && spreadRatio <= 0.010 && depth >= 20.0;
        if (publicPositive && capacityAvailable && liquidityUsable) {
            add(evidence, BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE, tick,
                    EvidenceCategory.TRADE_FLOW, EvidenceSource.PUBLIC_MARKET,
                    EvidenceDirection.SUPPORT,
                    strength(average(abs(trend), abs(flowBias), liquidityScore(spreadRatio, depth)), 0.20),
                    "institutional_context.public_flow_capacity");
            add(evidence, BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE, tick,
                    EvidenceCategory.OWN_POSITION, EvidenceSource.OWN_POSITION,
                    EvidenceDirection.SUPPORT, clamp(FOREIGN_POSITION_CAP - exposureRatio),
                    "institutional_context.own_capacity");
        } else if (publicNegative || exposureRatio >= FOREIGN_POSITION_CAP) {
            add(evidence, BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE, tick,
                    EvidenceCategory.OWN_POSITION, EvidenceSource.OWN_POSITION,
                    EvidenceDirection.CONTRADICT,
                    strength(Math.max(abs(trend), abs(flowBias)), 0.20),
                    "institutional_context.capacity_or_direction_break");
        }

        // Distribution risk is a thesis interpretation, not a SELL command.
        // It needs existing exposure, so a flat/no-position actor remains
        // uncertain instead of manufacturing a risk event.
        if (own.totalStocks() > 0 && publicNegative) {
            add(evidence, BlackSharkBeliefVocabulary.DISTRIBUTION_RISK, tick,
                    EvidenceCategory.PRICE_ACTION, EvidenceSource.PUBLIC_MARKET,
                    EvidenceDirection.SUPPORT,
                    strength(average(abs(trend), abs(flowBias), Math.min(1.0, exposureRatio * 2.0)), 0.24),
                    "public.adverse_flow_on_own_exposure");
        } else if (own.totalStocks() > 0 && publicPositive && bookAvailable) {
            add(evidence, BlackSharkBeliefVocabulary.DISTRIBUTION_RISK, tick,
                    EvidenceCategory.TRADE_FLOW, EvidenceSource.PUBLIC_MARKET,
                    EvidenceDirection.CONTRADICT,
                    strength(average(abs(trend), abs(flowBias)), 0.18),
                    "public.accepted_flow_on_own_exposure");
        }

        if (bookAvailable) {
            if (spreadRatio <= 0.006 && depth >= 20.0) {
                add(evidence, BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE, tick,
                        EvidenceCategory.LIQUIDITY, EvidenceSource.PUBLIC_ORDER_BOOK,
                        EvidenceDirection.SUPPORT, liquidityScore(spreadRatio, depth),
                        "public.spread_depth_acceptable");
            } else if (spreadRatio >= 0.012 || depth < 8.0) {
                add(evidence, BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE, tick,
                        EvidenceCategory.LIQUIDITY, EvidenceSource.PUBLIC_ORDER_BOOK,
                        EvidenceDirection.CONTRADICT, liquidityFriction(spreadRatio, depth),
                        "public.spread_depth_fragile");
            }
        }

        // Impact tolerance is deliberately based on the actor's current
        // working footprint and public aggregate depth only.  It does not
        // alter quantity, quote, cadence, cancellation or risk state.
        long workingShares = workingShares(observation.ownOrder());
        if (bookAvailable && workingShares > 0) {
            double footprintRatio = workingShares / Math.max(1.0, depth);
            if (spreadRatio <= 0.008 && footprintRatio <= 0.50) {
                add(evidence, BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE, tick,
                        EvidenceCategory.LIQUIDITY, EvidenceSource.PUBLIC_ORDER_BOOK,
                        EvidenceDirection.SUPPORT,
                        clamp(0.35 + (0.50 - footprintRatio) * 0.65),
                        "actor_local.working_footprint_within_public_depth");
            } else if (spreadRatio >= 0.012 || footprintRatio > 0.90) {
                add(evidence, BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE, tick,
                        EvidenceCategory.OWN_POSITION, EvidenceSource.OWN_POSITION,
                        EvidenceDirection.CONTRADICT,
                        clamp(0.35 + Math.min(0.65, footprintRatio)),
                        "actor_local.working_footprint_pressure");
            }
        }

        for (OwnExecutionObservation execution : observation.ownExecutions()) {
            if (execution == null) continue;
            if (execution.kind() == OwnExecutionKind.REJECTED) {
                add(evidence, BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE, tick,
                        EvidenceCategory.OWN_EXECUTION, EvidenceSource.OWN_EXECUTION,
                        EvidenceDirection.CONTRADICT, 0.38,
                        "own_execution.rejected_footprint");
            }
        }
        return List.copyOf(evidence);
    }

    private static long workingShares(OwnOrderObservation order) {
        return order.orders().stream()
                .filter(value -> value != null && value.status().working() && value.remainingVolume() > 0)
                .mapToLong(OwnOrderObservation.OrderSummary::remainingVolume)
                .sum();
    }

    private static double exposureRatio(long cashCents, int stocks, double price) {
        double equity = Math.max(1.0, Math.max(0L, cashCents) / 100.0
                + Math.max(0, stocks) * Math.max(0.0, price));
        return clamp((Math.max(0, stocks) * Math.max(0.0, price)) / equity);
    }

    private static void add(
            List<Evidence> target,
            BeliefProposition proposition,
            long tick,
            EvidenceCategory category,
            EvidenceSource source,
            EvidenceDirection direction,
            double strength,
            String provenance) {
        target.add(new Evidence(new BeliefKey(MARKET, proposition), tick, category, source,
                direction, clamp(strength), 0.78, 1.0, provenance));
    }

    private static double liquidityScore(double spreadRatio, double depth) {
        double spreadScore = clamp(1.0 - spreadRatio / 0.012);
        double depthScore = clamp(depth / 120.0);
        return clamp(0.45 * spreadScore + 0.55 * depthScore);
    }

    private static double liquidityFriction(double spreadRatio, double depth) {
        return clamp(0.35 + spreadRatio / 0.020 + (depth < 8.0 ? 0.30 : 0.0));
    }

    private static double strength(double value, double floor) {
        return clamp(Math.max(floor, value));
    }

    private static double average(double... values) {
        double sum = 0.0;
        int count = 0;
        for (double value : values) {
            if (Double.isFinite(value)) {
                sum += value;
                count++;
            }
        }
        return count == 0 ? 0.0 : sum / count;
    }

    private static double abs(double value) {
        return Math.abs(value);
    }

    private static double finiteOrZero(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    private static double signedClamp(double value) {
        return Double.isFinite(value) ? Math.max(-1.0, Math.min(1.0, value)) : 0.0;
    }

    private static double clamp(double value) {
        return Double.isFinite(value) ? Math.max(0.0, Math.min(1.0, value)) : 0.0;
    }
}
