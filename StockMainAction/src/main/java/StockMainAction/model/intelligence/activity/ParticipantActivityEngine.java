package StockMainAction.model.intelligence.activity;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Pure deterministic L1-to-L2 evaluator.
 *
 * <p>The engine describes anonymous public activity patterns.  It never reads
 * an actor registry, an order owner, an account, cognition, or a mutable
 * market object.</p>
 */
public final class ParticipantActivityEngine {
    public static final long DEFAULT_EXPIRY_TICKS = 2L;
    public static final int CONFIRMATION_WINDOW_TICKS = 3;
    public static final int MIN_CONFIRMATIONS = 2;

    public Evaluation evaluate(PublicMarketIntelligenceView market) {
        Objects.requireNonNull(market, "market");
        SignalIndex signals = new SignalIndex(market.currentSignals());
        List<ActivityObservation> observations = new ArrayList<>();
        EnumSet<ParticipantActivityType> insufficient = EnumSet.noneOf(ParticipantActivityType.class);
        EnumSet<ParticipantActivityType> conflicts = EnumSet.noneOf(ParticipantActivityType.class);

        evaluateLargeCapital(market, signals, observations, insufficient, conflicts);
        evaluateMomentum(market, signals, observations, insufficient, conflicts);
        evaluateAbsorption(market, signals, observations, insufficient, conflicts);
        evaluateConcentratedSelling(market, signals, observations, insufficient, conflicts);
        evaluateLiquidityProvision(market, signals, observations, insufficient, conflicts);
        evaluateLiquidityWithdrawal(market, signals, observations, insufficient, conflicts);

        return new Evaluation(
                market.sourceTick(), observations, List.copyOf(insufficient), List.of(),
                List.copyOf(conflicts));
    }

    private static void evaluateLargeCapital(
            PublicMarketIntelligenceView market,
            SignalIndex signals,
            List<ActivityObservation> out,
            Set<ParticipantActivityType> insufficient,
            Set<ParticipantActivityType> conflicts) {
        MarketSignal large = signals.get(MarketSignalType.LARGE_TRADE_ACTIVITY);
        MarketSignal volume = signals.get(MarketSignalType.VOLUME_SURGE);
        MarketSignal flow = signals.get(MarketSignalType.TRADE_FLOW_PRESSURE);
        MarketSignal book = signals.get(MarketSignalType.ORDER_BOOK_IMBALANCE);
        if (large == null) {
            markIfInsufficient(market, MarketSignalType.LARGE_TRADE_ACTIVITY,
                    ParticipantActivityType.LARGE_CAPITAL_ACTIVITY, insufficient);
            return;
        }
        if (volume == null && flow == null) return;

        ParticipantActivityBias bias = pressureBias(flow, book);
        boolean conflict = flow != null && book != null && isOppositePressure(flow.bias(), book.bias());
        if (conflict) conflicts.add(ParticipantActivityType.LARGE_CAPITAL_ACTIVITY);
        List<ParticipantActivityEvidenceRef> refs = refs(large, volume, flow, book);
        out.add(observation(
                market.sourceTick(), ParticipantActivityType.LARGE_CAPITAL_ACTIVITY, bias,
                strengthFor(refs, conflict), qualityFor(refs, conflict), refs,
                ParticipantActivityExplanationKey.LARGE_CAPITAL_PUBLIC_PRESSURE));
    }

    private static void evaluateMomentum(
            PublicMarketIntelligenceView market,
            SignalIndex signals,
            List<ActivityObservation> out,
            Set<ParticipantActivityType> insufficient,
            Set<ParticipantActivityType> conflicts) {
        MarketSignal trend = signals.get(MarketSignalType.PRICE_TREND);
        MarketSignal volume = signals.get(MarketSignalType.VOLUME_SURGE);
        MarketSignal flow = signals.get(MarketSignalType.TRADE_FLOW_PRESSURE);
        if (trend == null) {
            markIfInsufficient(market, MarketSignalType.PRICE_TREND,
                    ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY, insufficient);
            return;
        }
        if (volume == null || flow == null) return;
        if (!trendMatchesPressure(trend.bias(), flow.bias())) {
            conflicts.add(ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY);
            return;
        }
        List<ParticipantActivityEvidenceRef> refs = refs(trend, volume, flow);
        out.add(observation(
                market.sourceTick(), ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY,
                trend.bias() == MarketSignalBias.UP
                        ? ParticipantActivityBias.BUY_SIDE : ParticipantActivityBias.SELL_SIDE,
                strengthFor(refs, false), qualityFor(refs, false), refs,
                ParticipantActivityExplanationKey.MOMENTUM_PRICE_VOLUME_FLOW));
    }

    private static void evaluateAbsorption(
            PublicMarketIntelligenceView market,
            SignalIndex signals,
            List<ActivityObservation> out,
            Set<ParticipantActivityType> insufficient,
            Set<ParticipantActivityType> conflicts) {
        MarketSignal flow = signals.get(MarketSignalType.TRADE_FLOW_PRESSURE);
        MarketSignal large = signals.get(MarketSignalType.LARGE_TRADE_ACTIVITY);
        MarketSignal volume = signals.get(MarketSignalType.VOLUME_SURGE);
        MarketSignal trend = signals.get(MarketSignalType.PRICE_TREND);
        if (flow == null) {
            markIfInsufficient(market, MarketSignalType.TRADE_FLOW_PRESSURE,
                    ParticipantActivityType.ABSORPTION_ACTIVITY, insufficient);
            return;
        }
        if (large == null && volume == null) return;
        if (trend == null
                && market.insufficientDataSignals().contains(MarketSignalType.PRICE_TREND)) {
            insufficient.add(ParticipantActivityType.ABSORPTION_ACTIVITY);
            return;
        }
        if (trend != null && trendMatchesPressure(trend.bias(), flow.bias())) return;

        List<ParticipantActivityEvidenceRef> refs = refs(flow, large, volume, trend);
        out.add(observation(
                market.sourceTick(), ParticipantActivityType.ABSORPTION_ACTIVITY,
                pressureBias(flow, null), strengthFor(refs, false), qualityFor(refs, false), refs,
                ParticipantActivityExplanationKey.ABSORPTION_PRESSURE_WITH_LIMITED_PRICE_MOVE));
    }

    private static void evaluateConcentratedSelling(
            PublicMarketIntelligenceView market,
            SignalIndex signals,
            List<ActivityObservation> out,
            Set<ParticipantActivityType> insufficient,
            Set<ParticipantActivityType> conflicts) {
        MarketSignal flow = signals.get(MarketSignalType.TRADE_FLOW_PRESSURE);
        MarketSignal large = signals.get(MarketSignalType.LARGE_TRADE_ACTIVITY);
        MarketSignal volume = signals.get(MarketSignalType.VOLUME_SURGE);
        MarketSignal trend = signals.get(MarketSignalType.PRICE_TREND);
        MarketSignal book = signals.get(MarketSignalType.ORDER_BOOK_IMBALANCE);
        if (flow == null) {
            markIfInsufficient(market, MarketSignalType.TRADE_FLOW_PRESSURE,
                    ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY, insufficient);
            return;
        }
        if (flow.bias() != MarketSignalBias.SELL_PRESSURE
                || (large == null && volume == null)) return;
        boolean downward = trend != null && trend.bias() == MarketSignalBias.DOWN;
        boolean sellDepth = book != null && book.bias() == MarketSignalBias.SELL_PRESSURE;
        if (!downward && !sellDepth) return;
        boolean conflict = book != null && book.bias() == MarketSignalBias.BUY_PRESSURE;
        if (conflict) {
            conflicts.add(ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY);
            return;
        }
        List<ParticipantActivityEvidenceRef> refs = refs(flow, large, volume, trend, book);
        out.add(observation(
                market.sourceTick(), ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY,
                ParticipantActivityBias.SELL_SIDE, strengthFor(refs, false), qualityFor(refs, false), refs,
                ParticipantActivityExplanationKey.CONCENTRATED_SELLING_PUBLIC_PRESSURE));
    }

    private static void evaluateLiquidityProvision(
            PublicMarketIntelligenceView market,
            SignalIndex signals,
            List<ActivityObservation> out,
            Set<ParticipantActivityType> insufficient,
            Set<ParticipantActivityType> conflicts) {
        MarketSignal spread = signals.get(MarketSignalType.SPREAD_CONDITION);
        if (spread == null) {
            markIfInsufficient(market, MarketSignalType.SPREAD_CONDITION,
                    ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY, insufficient);
            return;
        }
        if (spread.condition() != MarketSignalCondition.TIGHT
                || signals.get(MarketSignalType.LIQUIDITY_THINNESS) != null
                || signals.get(MarketSignalType.ORDER_BOOK_IMBALANCE) != null
                || market.insufficientDataSignals().contains(MarketSignalType.ORDER_BOOK_IMBALANCE)) {
            return;
        }
        List<ParticipantActivityEvidenceRef> refs = refs(spread);
        out.add(observation(
                market.sourceTick(), ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY,
                ParticipantActivityBias.TWO_SIDED, SignalStrength.WEAK,
                SignalEvidenceQuality.MEDIUM, refs,
                ParticipantActivityExplanationKey.LIQUIDITY_PROVISION_TIGHT_BALANCED_BOOK));
    }

    private static void evaluateLiquidityWithdrawal(
            PublicMarketIntelligenceView market,
            SignalIndex signals,
            List<ActivityObservation> out,
            Set<ParticipantActivityType> insufficient,
            Set<ParticipantActivityType> conflicts) {
        MarketSignal thin = signals.get(MarketSignalType.LIQUIDITY_THINNESS);
        MarketSignal spread = signals.get(MarketSignalType.SPREAD_CONDITION);
        if (thin == null) {
            markIfInsufficient(market, MarketSignalType.LIQUIDITY_THINNESS,
                    ParticipantActivityType.LIQUIDITY_WITHDRAWAL_ACTIVITY, insufficient);
            return;
        }
        if (spread == null || spread.condition() != MarketSignalCondition.WIDE) return;
        List<ParticipantActivityEvidenceRef> refs = refs(thin, spread,
                signals.get(MarketSignalType.ORDER_BOOK_IMBALANCE));
        out.add(observation(
                market.sourceTick(), ParticipantActivityType.LIQUIDITY_WITHDRAWAL_ACTIVITY,
                ParticipantActivityBias.NEUTRAL, strengthFor(refs, false), qualityFor(refs, false), refs,
                ParticipantActivityExplanationKey.LIQUIDITY_WITHDRAWAL_THIN_WIDE_BOOK));
    }

    private static void markIfInsufficient(
            PublicMarketIntelligenceView market,
            MarketSignalType signalType,
            ParticipantActivityType activityType,
            Set<ParticipantActivityType> insufficient) {
        if (market.insufficientDataSignals().contains(signalType)) insufficient.add(activityType);
    }

    private static ActivityObservation observation(
            long tick,
            ParticipantActivityType type,
            ParticipantActivityBias bias,
            SignalStrength strength,
            SignalEvidenceQuality quality,
            List<ParticipantActivityEvidenceRef> refs,
            ParticipantActivityExplanationKey explanationKey) {
        return new ActivityObservation(
                type, tick, bias, strength, quality, ParticipantAttributionLevel.UNKNOWN,
                refs, explanationKey);
    }

    private static List<ParticipantActivityEvidenceRef> refs(MarketSignal... signals) {
        return java.util.Arrays.stream(signals)
                .filter(Objects::nonNull)
                .sorted(java.util.Comparator.comparing(signal -> signal.type().ordinal()))
                .map(signal -> new ParticipantActivityEvidenceRef(
                        signal.type(), signal.lastObservedTick(), signal.bias(), signal.condition(),
                        signal.strength(), signal.evidenceQuality()))
                .toList();
    }

    private static ParticipantActivityBias pressureBias(MarketSignal flow, MarketSignal book) {
        MarketSignalBias flowBias = flow == null ? null : flow.bias();
        MarketSignalBias bookBias = book == null ? null : book.bias();
        if (flowBias != null && bookBias != null) {
            if (flowBias == bookBias) return toActivityBias(flowBias);
            if (isPressure(flowBias) && isPressure(bookBias)) return ParticipantActivityBias.MIXED;
        }
        if (flowBias != null) return toActivityBias(flowBias);
        if (bookBias != null) return toActivityBias(bookBias);
        return ParticipantActivityBias.UNKNOWN;
    }

    private static ParticipantActivityBias toActivityBias(MarketSignalBias bias) {
        return switch (bias) {
            case BUY_PRESSURE, UP -> ParticipantActivityBias.BUY_SIDE;
            case SELL_PRESSURE, DOWN -> ParticipantActivityBias.SELL_SIDE;
            case BALANCED -> ParticipantActivityBias.TWO_SIDED;
            default -> ParticipantActivityBias.UNKNOWN;
        };
    }

    private static boolean trendMatchesPressure(MarketSignalBias trend, MarketSignalBias pressure) {
        return (trend == MarketSignalBias.UP && pressure == MarketSignalBias.BUY_PRESSURE)
                || (trend == MarketSignalBias.DOWN && pressure == MarketSignalBias.SELL_PRESSURE);
    }

    private static boolean isOppositePressure(MarketSignalBias left, MarketSignalBias right) {
        return (left == MarketSignalBias.BUY_PRESSURE && right == MarketSignalBias.SELL_PRESSURE)
                || (left == MarketSignalBias.SELL_PRESSURE && right == MarketSignalBias.BUY_PRESSURE);
    }

    private static boolean isPressure(MarketSignalBias bias) {
        return bias == MarketSignalBias.BUY_PRESSURE || bias == MarketSignalBias.SELL_PRESSURE;
    }

    private static SignalStrength strengthFor(
            List<ParticipantActivityEvidenceRef> refs, boolean conflict) {
        if (conflict) return SignalStrength.WEAK;
        boolean allStrong = refs.size() >= 3 && refs.stream()
                .allMatch(ref -> ref.strength() == SignalStrength.STRONG);
        if (allStrong) return SignalStrength.STRONG;
        return refs.size() >= 3 ? SignalStrength.MODERATE : SignalStrength.WEAK;
    }

    private static SignalEvidenceQuality qualityFor(
            List<ParticipantActivityEvidenceRef> refs, boolean conflict) {
        if (conflict) return refs.size() >= 3
                ? SignalEvidenceQuality.MEDIUM : SignalEvidenceQuality.LOW;
        if (refs.size() >= 3) return SignalEvidenceQuality.HIGH;
        if (refs.size() == 2) return SignalEvidenceQuality.MEDIUM;
        return SignalEvidenceQuality.LOW;
    }

    private static final class SignalIndex {
        private final Map<MarketSignalType, MarketSignal> values =
                new EnumMap<>(MarketSignalType.class);

        private SignalIndex(List<MarketSignal> signals) {
            for (MarketSignal signal : signals) values.put(signal.type(), signal);
        }

        private MarketSignal get(MarketSignalType type) {
            return values.get(type);
        }
    }

    public record ActivityObservation(
            ParticipantActivityType activityType,
            long observedTick,
            ParticipantActivityBias bias,
            SignalStrength strength,
            SignalEvidenceQuality evidenceQuality,
            ParticipantAttributionLevel attributionLevel,
            List<ParticipantActivityEvidenceRef> evidenceRefs,
            ParticipantActivityExplanationKey explanationKey) {
        public ActivityObservation {
            activityType = Objects.requireNonNull(activityType, "activityType");
            bias = Objects.requireNonNull(bias, "bias");
            strength = Objects.requireNonNull(strength, "strength");
            evidenceQuality = Objects.requireNonNull(evidenceQuality, "evidenceQuality");
            attributionLevel = Objects.requireNonNull(attributionLevel, "attributionLevel");
            evidenceRefs = evidenceRefs == null ? List.of() : List.copyOf(evidenceRefs);
            explanationKey = Objects.requireNonNull(explanationKey, "explanationKey");
            if (observedTick < 0 || evidenceRefs.isEmpty()) {
                throw new IllegalArgumentException("invalid activity observation");
            }
            if (attributionLevel != ParticipantAttributionLevel.UNKNOWN) {
                throw new IllegalArgumentException("V1 activity attribution must remain UNKNOWN");
            }
        }
    }

    public record Evaluation(
            long sourceTick,
            List<ActivityObservation> observations,
            List<ParticipantActivityType> insufficientEvidence,
            List<ParticipantActivityType> deferredTypes,
            List<ParticipantActivityType> conflictedTypes) {
        public Evaluation {
            if (sourceTick < 0) throw new IllegalArgumentException("sourceTick must not be negative");
            observations = observations == null ? List.of() : List.copyOf(observations);
            insufficientEvidence = insufficientEvidence == null
                    ? List.of() : List.copyOf(insufficientEvidence);
            deferredTypes = deferredTypes == null ? List.of() : List.copyOf(deferredTypes);
            conflictedTypes = conflictedTypes == null ? List.of() : List.copyOf(conflictedTypes);
        }
    }
}
