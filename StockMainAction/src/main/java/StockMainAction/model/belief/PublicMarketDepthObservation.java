package StockMainAction.model.belief;

import java.util.List;
import java.util.Objects;

/** Anonymous, detached price-level depth visible to an actor. */
public record PublicMarketDepthObservation(long tick, SideDepth bids, SideDepth asks) {
    public static final int MAX_LEVELS_PER_SIDE = 5;

    public PublicMarketDepthObservation {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        bids = Objects.requireNonNull(bids, "bids");
        asks = Objects.requireNonNull(asks, "asks");
        if (bids.side() != ObservedOrderSide.BUY || asks.side() != ObservedOrderSide.SELL) {
            throw new IllegalArgumentException("depth sides are reversed");
        }
    }

    public static PublicMarketDepthObservation unavailable(long tick) {
        return new PublicMarketDepthObservation(tick,
                SideDepth.unavailable(ObservedOrderSide.BUY),
                SideDepth.unavailable(ObservedOrderSide.SELL));
    }

    public record SideDepth(
            ObservedOrderSide side,
            Availability availability,
            List<Level> levels) {
        public SideDepth {
            if (side != ObservedOrderSide.BUY && side != ObservedOrderSide.SELL) {
                throw new IllegalArgumentException("a depth side is required");
            }
            availability = Objects.requireNonNull(availability, "availability");
            levels = levels == null ? List.of() : List.copyOf(levels);
            if (levels.size() > MAX_LEVELS_PER_SIDE) {
                throw new IllegalArgumentException("too many price levels");
            }
            if (availability == Availability.UNAVAILABLE && !levels.isEmpty()) {
                throw new IllegalArgumentException("unavailable depth cannot contain levels");
            }
            validateOrdering(side, levels);
        }

        public static SideDepth unavailable(ObservedOrderSide side) {
            return new SideDepth(side, Availability.UNAVAILABLE, List.of());
        }

        public static SideDepth available(ObservedOrderSide side, List<Level> levels) {
            return new SideDepth(side, Availability.AVAILABLE, levels);
        }

        private static void validateOrdering(ObservedOrderSide side, List<Level> levels) {
            double previous = side == ObservedOrderSide.BUY
                    ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
            for (Level level : levels) {
                Objects.requireNonNull(level, "level");
                if (side == ObservedOrderSide.BUY && level.price() >= previous) {
                    throw new IllegalArgumentException("buy depth must be strictly descending");
                }
                if (side == ObservedOrderSide.SELL && level.price() <= previous) {
                    throw new IllegalArgumentException("sell depth must be strictly ascending");
                }
                previous = level.price();
            }
        }
    }

    public record Level(double price, long remainingVolume) {
        public Level {
            if (!Double.isFinite(price) || price <= 0.0 || remainingVolume <= 0) {
                throw new IllegalArgumentException("invalid public depth level");
            }
        }
    }

    public enum Availability {
        AVAILABLE,
        UNAVAILABLE
    }
}
