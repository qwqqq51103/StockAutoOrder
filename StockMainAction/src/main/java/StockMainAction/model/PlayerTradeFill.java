package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
import java.util.Objects;

/** Detached, player-private facts for one committed fill side. */
public record PlayerTradeFill(OrderSide side, double price, int quantity) {
    public PlayerTradeFill {
        Objects.requireNonNull(side, "side");
        if (!Double.isFinite(price) || price <= 0.0) {
            throw new IllegalArgumentException("price must be finite and positive");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
    }
}
