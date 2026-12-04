package StockMainAction.model.core;

import java.util.Objects;

/** Owner-free scalar description of one publicly observable market transition. */
public record PublicMarketActivityEvent(
        long logicalTick,
        long sequence,
        Kind kind,
        OrderSide side,
        double price,
        long quantity) {

    public PublicMarketActivityEvent {
        if (logicalTick < 0 || sequence <= 0 || !Double.isFinite(price)
                || price <= 0.0 || quantity <= 0) {
            throw new IllegalArgumentException("invalid public market activity event");
        }
        kind = Objects.requireNonNull(kind, "kind");
        side = Objects.requireNonNull(side, "side");
    }

    public enum Kind {
        LIMIT_ORDER_ACCEPTED,
        LIMIT_ORDER_CANCELLED,
        TRADE_SETTLED
    }
}
