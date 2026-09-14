package StockMainAction.model.strategy;

/**
 * Family-neutral tactical direction produced by an actor's tactical source.
 *
 * <p>This value is intentionally smaller than any actor-specific decision
 * DTO. It is not an order command and it does not carry risk lifecycle
 * semantics.</p>
 */
public enum TacticalAction {
    BUY,
    SELL,
    HOLD;

    public boolean directional() {
        return this == BUY || this == SELL;
    }
}
