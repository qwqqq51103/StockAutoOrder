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
    default void configureEvent(StockMainAction.model.game.MarketEventDefinition.Effect effect) { }

    /** Read-only eligibility check; must not advance learning or consume a decision. */
    default boolean canTakeOpportunity(MarketSnapshot snapshot) { return false; }
}
