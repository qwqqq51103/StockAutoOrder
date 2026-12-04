package StockMainAction.model.intelligence;

import StockMainAction.model.core.OrderSide;
import java.util.List;
import java.util.Objects;

/** Detached, player-private scalar facts for the current five visible order-book levels. */
public record PlayerOrderBookExposureFacts(
        int tick,
        List<Level> buyLevels,
        List<Level> sellLevels) {

    private static final int MAX_LEVELS_PER_SIDE = 5;

    public PlayerOrderBookExposureFacts {
        if (tick < 0) throw new IllegalArgumentException("invalid tick");
        buyLevels = immutableLevels(buyLevels, OrderSide.BUY);
        sellLevels = immutableLevels(sellLevels, OrderSide.SELL);
    }

    private static List<Level> immutableLevels(List<Level> levels, OrderSide side) {
        List<Level> copy = List.copyOf(Objects.requireNonNull(levels, "levels"));
        if (copy.size() > MAX_LEVELS_PER_SIDE) {
            throw new IllegalArgumentException("at most five order-book levels are allowed");
        }
        double previousPrice = side == OrderSide.BUY
                ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
        for (Level level : copy) {
            Objects.requireNonNull(level, "level");
            if (level.side() != side) {
                throw new IllegalArgumentException("order-book level side does not match list");
            }
            boolean correctlyOrdered = side == OrderSide.BUY
                    ? level.price() < previousPrice : level.price() > previousPrice;
            if (!correctlyOrdered) {
                throw new IllegalArgumentException("order-book levels must be strictly ordered");
            }
            previousPrice = level.price();
        }
        return copy;
    }

    public record Level(
            OrderSide side,
            double price,
            long totalRemainingVolume,
            long playerRemainingVolume) {

        public Level {
            side = Objects.requireNonNull(side, "side");
            if (!Double.isFinite(price) || price <= 0.0
                    || totalRemainingVolume <= 0 || playerRemainingVolume < 0
                    || playerRemainingVolume > totalRemainingVolume) {
                throw new IllegalArgumentException("invalid working-order exposure level");
            }
        }

        public double playerShare() {
            return playerRemainingVolume / (double) totalRemainingVolume;
        }
    }
}
