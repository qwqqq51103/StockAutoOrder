package StockMainAction.model.agent;

/**
 * Retail-only runtime input that must not be placed in the common
 * {@link AgentRuntimeContext} observation.
 *
 * <p>The opportunity flag is allocated by the existing retail market
 * selection path. It remains an input to the Kevin compatibility adapter and
 * is not a generic actor capability.</p>
 */
public record RetailRuntimeExtension(boolean aggressiveOpportunity) {
    public static RetailRuntimeExtension none() {
        return new RetailRuntimeExtension(false);
    }
}
