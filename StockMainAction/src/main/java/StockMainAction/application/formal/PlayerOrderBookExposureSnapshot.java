package StockMainAction.application.formal;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.intelligence.PlayerOrderBookExposureFacts;
import java.util.List;
import java.util.Objects;

/** Detached, player-private view of the player's remaining quantity in visible book levels. */
public record PlayerOrderBookExposureSnapshot(
        long generation,
        int tick,
        List<Level> buyLevels,
        List<Level> sellLevels) {

    private static final int MAX_LEVELS_PER_SIDE = 5;

    public PlayerOrderBookExposureSnapshot {
        if (generation <= 0 || tick < 0) {
            throw new IllegalArgumentException("invalid session coordinate");
        }
        buyLevels = immutableLevels(buyLevels, OrderSide.BUY);
        sellLevels = immutableLevels(sellLevels, OrderSide.SELL);
    }

    public static PlayerOrderBookExposureSnapshot fromFacts(
            long generation, PlayerOrderBookExposureFacts facts) {
        Objects.requireNonNull(facts, "facts");
        return new PlayerOrderBookExposureSnapshot(
                generation,
                facts.tick(),
                facts.buyLevels().stream().map(PlayerOrderBookExposureSnapshot::fromFact).toList(),
                facts.sellLevels().stream().map(PlayerOrderBookExposureSnapshot::fromFact).toList());
    }

    private static Level fromFact(PlayerOrderBookExposureFacts.Level level) {
        return new Level(level.side(), level.price(),
                level.totalRemainingVolume(), level.playerRemainingVolume());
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
                throw new IllegalArgumentException("invalid order-book exposure level");
            }
        }

        /** Returns the player's share of this visible level, from zero through one. */
        public double playerShare() {
            return playerRemainingVolume / (double) totalRemainingVolume;
        }
    }
}
