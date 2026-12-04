package StockMainAction.model.intelligence;

import StockMainAction.model.core.OrderSide;
import java.util.List;
import java.util.Objects;

/**
 * Detached public projection of the visible top five price levels on each
 * side. The two sides are captured independently and carry no order identity.
 */
public record PublicMarketOrderBookFacts(
        TickSizeFacts tickSize,
        SideFacts bids,
        SideFacts asks) {

    public PublicMarketOrderBookFacts {
        tickSize = Objects.requireNonNull(tickSize, "tickSize");
        bids = Objects.requireNonNull(bids, "bids");
        asks = Objects.requireNonNull(asks, "asks");
    }

    public static PublicMarketOrderBookFacts unavailable() {
        return new PublicMarketOrderBookFacts(
                TickSizeFacts.unavailable(),
                SideFacts.unavailable(OrderSide.BUY),
                SideFacts.unavailable(OrderSide.SELL));
    }

    public record TickSizeFacts(FactAvailability availability, double value) {
        public TickSizeFacts {
            availability = Objects.requireNonNull(availability, "availability");
            if (availability == FactAvailability.AVAILABLE
                    ? !Double.isFinite(value) || value <= 0
                    : Double.compare(value, 0.0) != 0) {
                throw new IllegalArgumentException("tick size does not match its availability");
            }
        }

        public static TickSizeFacts unavailable() {
            return new TickSizeFacts(FactAvailability.UNAVAILABLE, 0.0);
        }
    }

    public record SideFacts(
            OrderSide side,
            FactAvailability availability,
            List<Level> levels,
            long visibleDepth) {
        public SideFacts {
            side = Objects.requireNonNull(side, "side");
            availability = Objects.requireNonNull(availability, "availability");
            levels = levels == null ? List.of() : List.copyOf(levels);
            if (levels.size() > 5 || visibleDepth < 0) {
                throw new IllegalArgumentException("invalid public order book side");
            }
            if (availability == FactAvailability.UNAVAILABLE
                    && (!levels.isEmpty() || visibleDepth != 0)) {
                throw new IllegalArgumentException("unavailable side cannot expose partial values");
            }
            long calculatedDepth = 0;
            for (Level level : levels) {
                Objects.requireNonNull(level, "level");
                calculatedDepth = Math.addExact(calculatedDepth, level.remainingVolume());
            }
            if (availability == FactAvailability.AVAILABLE && calculatedDepth != visibleDepth) {
                throw new IllegalArgumentException("visible depth does not match its levels");
            }
            for (int index = 1; index < levels.size(); index++) {
                double previous = levels.get(index - 1).price();
                double current = levels.get(index).price();
                if (side == OrderSide.BUY ? previous <= current : previous >= current) {
                    throw new IllegalArgumentException("public order book levels are not price sorted");
                }
            }
        }

        public static SideFacts unavailable(OrderSide side) {
            return new SideFacts(side, FactAvailability.UNAVAILABLE, List.of(), 0);
        }

        public double bestPrice() {
            return levels.isEmpty() ? 0.0 : levels.get(0).price();
        }

        public long bestPriceVolume() {
            return levels.isEmpty() ? 0L : levels.get(0).remainingVolume();
        }
    }

    public record Level(double price, long remainingVolume, int orderCount) {
        public Level {
            if (!Double.isFinite(price) || price <= 0 || remainingVolume <= 0 || orderCount <= 0) {
                throw new IllegalArgumentException("invalid public order book level");
            }
        }
    }
}
