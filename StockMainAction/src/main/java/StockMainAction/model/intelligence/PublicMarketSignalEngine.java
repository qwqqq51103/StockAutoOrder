package StockMainAction.model.intelligence;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Pure deterministic evaluator for public market facts.
 *
 * <p>The engine has no market, account, actor, UI, clock, or random source.
 * It evaluates one immutable frame and returns immutable observations.</p>
 */
public final class PublicMarketSignalEngine {
    public static final long DEFAULT_EXPIRY_TICKS = 2L;
    private static final int PRICE_TREND_WINDOW = 20;
    private static final int MIN_VOLATILITY_PRICES = 9;
    private static final int VOLATILITY_RECENT_CHANGES = 5;
    private static final int MIN_VOLUME_SAMPLES = 6;
    private static final int MIN_FLOW_SAMPLES = 5;
    private static final int MIN_DEPTH_SAMPLES = 5;

    public Evaluation evaluate(PublicMarketFactFrame frame) {
        Objects.requireNonNull(frame, "frame");
        List<SignalObservation> observations = new ArrayList<>();
        Set<MarketSignalType> insufficient = EnumSet.noneOf(MarketSignalType.class);

        evaluatePriceTrend(frame, observations, insufficient);
        evaluateVolatility(frame, observations, insufficient);
        evaluateVolumeSurge(frame, observations, insufficient);
        evaluateTradeFlow(frame, observations, insufficient);
        evaluateOrderBookImbalance(frame, observations, insufficient);
        evaluateSpread(frame, observations, insufficient);
        evaluateLiquidity(frame, observations, insufficient);
        evaluateLargeTrade(frame, observations, insufficient);

        return new Evaluation(
                frame.tick(),
                observations,
                List.copyOf(insufficient),
                List.of());
    }

    private static void evaluatePriceTrend(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        List<Double> prices = frame.price().recentPrices();
        if (prices.size() < 2) {
            insufficient.add(MarketSignalType.PRICE_TREND);
            return;
        }
        double trend = normalizedTrend(prices);
        if (Math.abs(trend) < 0.02) return;
        MarketSignalBias bias = trend > 0 ? MarketSignalBias.UP : MarketSignalBias.DOWN;
        out.add(observation(
                frame, MarketSignalType.PRICE_TREND, bias, MarketSignalCondition.NORMAL,
                strengthForMagnitude(Math.abs(trend), 0.02, 0.10, 0.25),
                qualityForSamples(prices.size()), SignalExplanationKey.PRICE_RECENT_TREND,
                trend, 0.0, prices.size()));
    }

    private static void evaluateVolatility(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        List<Double> prices = frame.price().recentPrices();
        if (prices.size() < MIN_VOLATILITY_PRICES) {
            insufficient.add(MarketSignalType.VOLATILITY_CONDITION);
            return;
        }
        List<Double> changes = relativeChanges(prices);
        int recentCount = Math.min(VOLATILITY_RECENT_CHANGES, changes.size());
        int baselineCount = changes.size() - recentCount;
        if (baselineCount < 3) {
            insufficient.add(MarketSignalType.VOLATILITY_CONDITION);
            return;
        }

        List<Double> recent = changes.subList(changes.size() - recentCount, changes.size());
        List<Double> baseline = changes.subList(0, baselineCount);
        double recentVolatility = standardDeviation(recent);
        double baselineVolatility = standardDeviation(baseline);
        if (baselineVolatility <= 1.0e-12) {
            insufficient.add(MarketSignalType.VOLATILITY_CONDITION);
            return;
        }
        double ratio = recentVolatility / baselineVolatility;
        MarketSignalCondition condition;
        if (ratio >= 1.50) condition = MarketSignalCondition.ELEVATED;
        else if (ratio <= 0.75) condition = MarketSignalCondition.LOW;
        else condition = MarketSignalCondition.NORMAL;
        out.add(observation(
                frame, MarketSignalType.VOLATILITY_CONDITION, MarketSignalBias.NEUTRAL,
                condition, volatilityStrength(ratio),
                qualityForSamples(prices.size()),
                SignalExplanationKey.VOLATILITY_RELATIVE_BASELINE,
                ratio, 1.0, changes.size()));
    }

    private static void evaluateVolumeSurge(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        List<Integer> volumes = frame.volume().recentVolumes();
        if (volumes.size() < MIN_VOLUME_SAMPLES) {
            insufficient.add(MarketSignalType.VOLUME_SURGE);
            return;
        }
        double latest = volumes.get(volumes.size() - 1);
        double baseline = averageExceptLast(volumes);
        if (latest <= 0 || baseline <= 0) {
            insufficient.add(MarketSignalType.VOLUME_SURGE);
            return;
        }
        double ratio = latest / baseline;
        if (ratio < 1.50) return;
        out.add(observation(
                frame, MarketSignalType.VOLUME_SURGE, MarketSignalBias.NEUTRAL,
                MarketSignalCondition.ELEVATED,
                strengthForMagnitude(ratio, 1.50, 2.50, 4.0),
                qualityForSamples(volumes.size()),
                SignalExplanationKey.VOLUME_RELATIVE_BASELINE,
                ratio, 1.0, volumes.size()));
    }

    private static void evaluateTradeFlow(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        List<PublicMarketFactFrame.TradeFlowSample> samples =
                frame.tradeFlow().committedSamples();
        if (frame.tradeFlow().availability() != FactAvailability.AVAILABLE
                || samples.size() < MIN_FLOW_SAMPLES) {
            insufficient.add(MarketSignalType.TRADE_FLOW_PRESSURE);
            return;
        }
        long buyVolume = 0;
        long sellVolume = 0;
        long total;
        try {
            for (PublicMarketFactFrame.TradeFlowSample sample : samples) {
                if (sample.buyerInitiated()) buyVolume = Math.addExact(buyVolume, sample.volume());
                else sellVolume = Math.addExact(sellVolume, sample.volume());
            }
            total = Math.addExact(buyVolume, sellVolume);
        } catch (ArithmeticException overflow) {
            insufficient.add(MarketSignalType.TRADE_FLOW_PRESSURE);
            return;
        }
        if (total <= 0) {
            insufficient.add(MarketSignalType.TRADE_FLOW_PRESSURE);
            return;
        }
        double pressure = (buyVolume - sellVolume) / (double) total;
        if (Math.abs(pressure) < 0.25) return;
        out.add(observation(
                frame,
                MarketSignalType.TRADE_FLOW_PRESSURE,
                pressure > 0 ? MarketSignalBias.BUY_PRESSURE : MarketSignalBias.SELL_PRESSURE,
                MarketSignalCondition.ELEVATED,
                strengthForMagnitude(Math.abs(pressure), 0.25, 0.50, 0.75),
                qualityForSamples(samples.size()),
                SignalExplanationKey.TRADE_FLOW_AGGREGATE,
                pressure, 0.0, samples.size()));
    }

    private static void evaluateOrderBookImbalance(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        PublicMarketFactFrame.OrderBookFacts book = frame.orderBook();
        if (book.bidAvailability() != FactAvailability.AVAILABLE
                || book.askAvailability() != FactAvailability.AVAILABLE) {
            insufficient.add(MarketSignalType.ORDER_BOOK_IMBALANCE);
            return;
        }
        double total = (double) book.bidDepth() + (double) book.askDepth();
        if (total <= 0) {
            insufficient.add(MarketSignalType.ORDER_BOOK_IMBALANCE);
            return;
        }
        double imbalance = ((double) book.bidDepth() - (double) book.askDepth()) / total;
        if (Math.abs(imbalance) < 0.25) return;
        SignalEvidenceQuality quality = book.levels().size() >= 8
                ? SignalEvidenceQuality.HIGH
                : book.levels().size() >= 4 ? SignalEvidenceQuality.MEDIUM : SignalEvidenceQuality.LOW;
        boolean smallVisibleBook = book.levels().size() <= 1
                || relativeToPriorDepth(book) <= 0.25;
        SignalStrength strength = smallVisibleBook
                ? SignalStrength.WEAK
                : strengthForMagnitude(Math.abs(imbalance), 0.25, 0.50, 0.75);
        out.add(observation(
                frame,
                MarketSignalType.ORDER_BOOK_IMBALANCE,
                imbalance > 0 ? MarketSignalBias.BUY_PRESSURE : MarketSignalBias.SELL_PRESSURE,
                MarketSignalCondition.ELEVATED,
                strength,
                quality,
                SignalExplanationKey.ORDER_BOOK_VISIBLE_DEPTH,
                imbalance, 0.0, book.levels().size()));
    }

    private static double relativeToPriorDepth(PublicMarketFactFrame.OrderBookFacts book) {
        if (book.recentDepthSamples().isEmpty()) return 1.0;
        double baseline = book.recentDepthSamples().stream()
                .filter(PublicMarketFactFrame.DepthSample::bothSidesAvailable)
                .mapToDouble(PublicMarketFactFrame.DepthSample::totalDepthAsDouble)
                .average()
                .orElse(0.0);
        if (baseline <= 0.0) return 1.0;
        return ((double) book.bidDepth() + (double) book.askDepth()) / baseline;
    }

    private static void evaluateSpread(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        PublicMarketFactFrame.OrderBookFacts book = frame.orderBook();
        if (book.bidAvailability() != FactAvailability.AVAILABLE
                || book.askAvailability() != FactAvailability.AVAILABLE
                || book.tickSizeAvailability() != FactAvailability.AVAILABLE
                || book.bestBid() <= 0 || book.bestAsk() <= 0 || book.bestAsk() < book.bestBid()) {
            insufficient.add(MarketSignalType.SPREAD_CONDITION);
            return;
        }
        double spreadTicks = Math.max(0.0, book.bestAsk() - book.bestBid()) / book.tickSize();
        MarketSignalCondition condition = spreadTicks <= 1.0
                ? MarketSignalCondition.TIGHT
                : spreadTicks >= 3.0 ? MarketSignalCondition.WIDE : MarketSignalCondition.NORMAL;
        out.add(observation(
                frame, MarketSignalType.SPREAD_CONDITION, MarketSignalBias.NEUTRAL,
                condition, spreadStrength(spreadTicks),
                book.levels().size() >= 6 ? SignalEvidenceQuality.HIGH
                        : book.levels().isEmpty() ? SignalEvidenceQuality.LOW
                        : SignalEvidenceQuality.MEDIUM,
                SignalExplanationKey.SPREAD_IN_TICKS, spreadTicks, 1.0, 1));
    }

    private static void evaluateLiquidity(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        List<PublicMarketFactFrame.DepthSample> history =
                frame.orderBook().recentDepthSamples();
        PublicMarketFactFrame.OrderBookFacts book = frame.orderBook();
        if (book.bidAvailability() != FactAvailability.AVAILABLE
                || book.askAvailability() != FactAvailability.AVAILABLE) {
            insufficient.add(MarketSignalType.LIQUIDITY_THINNESS);
            return;
        }
        List<PublicMarketFactFrame.DepthSample> completeHistory = history.stream()
                .filter(PublicMarketFactFrame.DepthSample::bothSidesAvailable)
                .toList();
        if (completeHistory.size() < MIN_DEPTH_SAMPLES) {
            insufficient.add(MarketSignalType.LIQUIDITY_THINNESS);
            return;
        }
        double baseline = completeHistory.stream()
                .mapToDouble(PublicMarketFactFrame.DepthSample::totalDepthAsDouble)
                .average()
                .orElse(0.0);
        if (baseline <= 0) {
            insufficient.add(MarketSignalType.LIQUIDITY_THINNESS);
            return;
        }
        double current = (double) book.bidDepth() + (double) book.askDepth();
        double ratio = current / baseline;
        if (ratio > 0.75) return;
        out.add(observation(
                frame, MarketSignalType.LIQUIDITY_THINNESS, MarketSignalBias.NEUTRAL,
                MarketSignalCondition.THIN,
                ratio <= 0.50 ? SignalStrength.STRONG : SignalStrength.WEAK,
                qualityForSamples(completeHistory.size()),
                SignalExplanationKey.LIQUIDITY_RELATIVE_BASELINE,
                ratio, 1.0, completeHistory.size()));
    }

    private static void evaluateLargeTrade(
            PublicMarketFactFrame frame,
            List<SignalObservation> out,
            Set<MarketSignalType> insufficient) {
        List<Integer> volumes = frame.volume().recentVolumes();
        if (volumes.size() < MIN_VOLUME_SAMPLES) {
            insufficient.add(MarketSignalType.LARGE_TRADE_ACTIVITY);
            return;
        }
        double latest = volumes.get(volumes.size() - 1);
        double baseline = averageExceptLast(volumes);
        if (latest <= 0 || baseline <= 0) {
            insufficient.add(MarketSignalType.LARGE_TRADE_ACTIVITY);
            return;
        }
        double ratio = latest / baseline;
        if (ratio < 2.0) return;
        out.add(observation(
                frame, MarketSignalType.LARGE_TRADE_ACTIVITY, MarketSignalBias.NEUTRAL,
                MarketSignalCondition.ELEVATED,
                ratio >= 4.0 ? SignalStrength.STRONG : SignalStrength.MODERATE,
                qualityForSamples(volumes.size()),
                SignalExplanationKey.LARGE_TRADE_RELATIVE_BASELINE,
                ratio, 1.0, volumes.size()));
    }

    private static SignalObservation observation(
            PublicMarketFactFrame frame,
            MarketSignalType type,
            MarketSignalBias bias,
            MarketSignalCondition condition,
            SignalStrength strength,
            SignalEvidenceQuality quality,
            SignalExplanationKey explanationKey,
            double observed,
            double baseline,
            int sampleCount) {
        return new SignalObservation(
                type, frame.tick(), frame.tick() + DEFAULT_EXPIRY_TICKS,
                bias, condition, strength, quality, explanationKey,
                new SignalEvidence(observed, baseline, sampleCount));
    }

    private static double normalizedTrend(List<Double> prices) {
        int windowSize = Math.min(PRICE_TREND_WINDOW, prices.size() - 1);
        int start = prices.size() - windowSize - 1;
        double sumX = 0.0;
        double sumY = 0.0;
        for (int index = start; index < prices.size(); index++) {
            int x = index - start;
            sumX += x;
            sumY += prices.get(index);
        }
        int count = windowSize + 1;
        double averageX = sumX / count;
        double averageY = sumY / count;
        double numerator = 0.0;
        double denominator = 0.0;
        for (int index = start; index < prices.size(); index++) {
            int x = index - start;
            numerator += (x - averageX) * (prices.get(index) - averageY);
            denominator += (x - averageX) * (x - averageX);
        }
        if (denominator <= 1.0e-12) return 0.0;
        double slope = numerator / denominator;
        double last = prices.get(prices.size() - 1);
        return clamp(slope * windowSize / last, -1.0, 1.0);
    }

    private static List<Double> relativeChanges(List<Double> prices) {
        List<Double> changes = new ArrayList<>();
        for (int index = 1; index < prices.size(); index++) {
            double previous = prices.get(index - 1);
            double current = prices.get(index);
            changes.add(Math.abs((current - previous) / previous));
        }
        return changes;
    }

    private static double standardDeviation(List<Double> values) {
        if (values.isEmpty()) return 0.0;
        double mean = values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double sum = 0.0;
        for (double value : values) {
            double delta = value - mean;
            sum += delta * delta;
        }
        return Math.sqrt(sum / values.size());
    }

    private static double averageExceptLast(List<Integer> values) {
        if (values.size() <= 1) return 0.0;
        long total = 0;
        for (int index = 0; index < values.size() - 1; index++) total += values.get(index);
        return total / (double) (values.size() - 1);
    }

    private static SignalStrength volatilityStrength(double ratio) {
        double distance = Math.abs(ratio - 1.0);
        if (distance >= 1.0) return SignalStrength.STRONG;
        if (distance >= 0.50) return SignalStrength.MODERATE;
        return SignalStrength.WEAK;
    }

    private static SignalStrength spreadStrength(double spreadTicks) {
        if (spreadTicks >= 5.0) return SignalStrength.STRONG;
        if (spreadTicks >= 3.0 || spreadTicks <= 0.0) return SignalStrength.MODERATE;
        return SignalStrength.WEAK;
    }

    private static SignalStrength strengthForMagnitude(
            double magnitude, double weak, double moderate, double strong) {
        if (magnitude >= strong) return SignalStrength.STRONG;
        if (magnitude >= moderate) return SignalStrength.MODERATE;
        return SignalStrength.WEAK;
    }

    private static SignalEvidenceQuality qualityForSamples(int samples) {
        if (samples >= 12) return SignalEvidenceQuality.HIGH;
        if (samples >= 8) return SignalEvidenceQuality.MEDIUM;
        return SignalEvidenceQuality.LOW;
    }

    private static double clamp(double value, double low, double high) {
        return Math.max(low, Math.min(high, value));
    }

    public record SignalObservation(
            MarketSignalType type,
            long observedTick,
            long expiresTick,
            MarketSignalBias bias,
            MarketSignalCondition condition,
            SignalStrength strength,
            SignalEvidenceQuality evidenceQuality,
            SignalExplanationKey explanationKey,
            SignalEvidence evidence) {
        public SignalObservation {
            type = Objects.requireNonNull(type, "type");
            bias = Objects.requireNonNull(bias, "bias");
            condition = Objects.requireNonNull(condition, "condition");
            strength = Objects.requireNonNull(strength, "strength");
            evidenceQuality = Objects.requireNonNull(evidenceQuality, "evidenceQuality");
            explanationKey = Objects.requireNonNull(explanationKey, "explanationKey");
            evidence = Objects.requireNonNull(evidence, "evidence");
            if (observedTick < 0 || expiresTick < observedTick) {
                throw new IllegalArgumentException("invalid observation ticks");
            }
        }
    }

    public record Evaluation(
            long sourceTick,
            List<SignalObservation> observations,
            List<MarketSignalType> insufficientDataSignals,
            List<MarketSignalType> deferredSignals) {
        public Evaluation {
            if (sourceTick < 0) throw new IllegalArgumentException("sourceTick must not be negative");
            observations = observations == null ? List.of() : List.copyOf(observations);
            insufficientDataSignals = insufficientDataSignals == null
                    ? List.of() : List.copyOf(insufficientDataSignals);
            deferredSignals = deferredSignals == null ? List.of() : List.copyOf(deferredSignals);
        }
    }
}
