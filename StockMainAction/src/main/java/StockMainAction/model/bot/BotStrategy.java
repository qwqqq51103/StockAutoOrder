package StockMainAction.model.bot;

@FunctionalInterface
public interface BotStrategy {
    BotDecision decide(MarketSnapshot snapshot);

    /** Marks a market-level opportunity allocated to this bot for the current tick. */
    default BotDecision decide(MarketSnapshot snapshot, boolean aggressiveOpportunity) {
        return decide(snapshot);
    }

    /** Applies the latest UI settings without recreating strategy learning state. */
    default void configure(RetailBotConfig config) { }
}
