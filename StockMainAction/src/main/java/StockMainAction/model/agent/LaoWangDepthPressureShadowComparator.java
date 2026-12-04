package StockMainAction.model.agent;

import StockMainAction.model.belief.PublicMarketDepthObservation;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Compares Lao Wang's legacy order imbalance with anonymous five-level depth.
 * The legacy threshold is only an exploratory reference for this shadow result.
 */
final class LaoWangDepthPressureShadowComparator {
    static final double REFERENCE_THRESHOLD = 0.18;

    private LaoWangDepthPressureShadowComparator() { }

    static Result compare(long tick, double legacyImbalance,
            PublicMarketDepthObservation depth) {
        if (tick < 0 || !Double.isFinite(legacyImbalance)
                || legacyImbalance < -1.0 || legacyImbalance > 1.0) {
            throw new IllegalArgumentException("invalid legacy pressure input");
        }
        Objects.requireNonNull(depth, "depth");
        if (depth.tick() != tick) {
            throw new IllegalArgumentException("depth tick must match observation tick");
        }

        PressureDirection legacyDirection = classify(legacyImbalance);
        if (depth.bids().availability() != PublicMarketDepthObservation.Availability.AVAILABLE
                || depth.asks().availability() != PublicMarketDepthObservation.Availability.AVAILABLE) {
            return new Result(tick, legacyImbalance, legacyDirection,
                    DepthStatus.UNAVAILABLE, OptionalDouble.empty(), Optional.empty());
        }

        boolean buyEmpty = depth.bids().levels().isEmpty();
        boolean sellEmpty = depth.asks().levels().isEmpty();
        if (buyEmpty && sellEmpty) {
            return resultWithoutDepth(tick, legacyImbalance, legacyDirection,
                    DepthStatus.BOTH_SIDES_EMPTY);
        }
        if (buyEmpty) {
            return resultWithoutDepth(tick, legacyImbalance, legacyDirection,
                    DepthStatus.BUY_SIDE_EMPTY);
        }
        if (sellEmpty) {
            return resultWithoutDepth(tick, legacyImbalance, legacyDirection,
                    DepthStatus.SELL_SIDE_EMPTY);
        }

        double buyVolume = totalVolume(depth.bids());
        double sellVolume = totalVolume(depth.asks());
        double totalVolume = buyVolume + sellVolume;
        double depthImbalance = (buyVolume - sellVolume) / totalVolume;
        return new Result(tick, legacyImbalance, legacyDirection, DepthStatus.COMPARABLE,
                OptionalDouble.of(depthImbalance), Optional.of(classify(depthImbalance)));
    }

    private static Result resultWithoutDepth(long tick, double legacyImbalance,
            PressureDirection legacyDirection, DepthStatus status) {
        return new Result(tick, legacyImbalance, legacyDirection, status,
                OptionalDouble.empty(), Optional.empty());
    }

    private static double totalVolume(PublicMarketDepthObservation.SideDepth side) {
        double total = 0.0;
        for (PublicMarketDepthObservation.Level level : side.levels()) {
            total += (double) level.remainingVolume();
        }
        return total;
    }

    private static PressureDirection classify(double imbalance) {
        if (imbalance > REFERENCE_THRESHOLD) return PressureDirection.BUY_PRESSURE;
        if (imbalance < -REFERENCE_THRESHOLD) return PressureDirection.SELL_PRESSURE;
        return PressureDirection.NEUTRAL;
    }

    enum DepthStatus {
        COMPARABLE,
        UNAVAILABLE,
        BOTH_SIDES_EMPTY,
        BUY_SIDE_EMPTY,
        SELL_SIDE_EMPTY
    }

    enum PressureDirection {
        BUY_PRESSURE,
        NEUTRAL,
        SELL_PRESSURE
    }

    record Result(
            long tick,
            double legacyImbalance,
            PressureDirection legacyDirection,
            DepthStatus depthStatus,
            OptionalDouble depthImbalance,
            Optional<PressureDirection> depthDirection) {
        Result {
            if (tick < 0 || !Double.isFinite(legacyImbalance)
                    || legacyImbalance < -1.0 || legacyImbalance > 1.0) {
                throw new IllegalArgumentException("invalid shadow result");
            }
            legacyDirection = Objects.requireNonNull(legacyDirection, "legacyDirection");
            depthStatus = Objects.requireNonNull(depthStatus, "depthStatus");
            depthImbalance = Objects.requireNonNull(depthImbalance, "depthImbalance");
            depthDirection = Objects.requireNonNull(depthDirection, "depthDirection");
            boolean comparable = depthStatus == DepthStatus.COMPARABLE;
            if (comparable != depthImbalance.isPresent()
                    || comparable != depthDirection.isPresent()) {
                throw new IllegalArgumentException("depth values must match comparability status");
            }
            if (depthImbalance.isPresent()) {
                double imbalance = depthImbalance.getAsDouble();
                if (!Double.isFinite(imbalance) || imbalance < -1.0 || imbalance > 1.0) {
                    throw new IllegalArgumentException("invalid depth imbalance");
                }
            }
        }
    }
}
