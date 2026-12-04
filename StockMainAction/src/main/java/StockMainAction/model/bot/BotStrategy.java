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

    /**
     * Kevin-only source cadence seam. Implementations that do not support the
     * opt-in candidate keep the legacy no-op behavior.
     */
    default void configureCooldownCommitMode(CooldownCommitMode mode) { }

    /**
     * Returns the source's computed wait suggestion without committing it.
     * Legacy strategies may return zero; the external cadence policy then uses
     * its configured fallback.
     */
    default int suggestedTradeCooldownTicks() { return 0; }

    /**
     * Read-only observability seam for the source-owned legacy cooldown.
     * Kevin attribution uses it only to explain baseline latency; it never
     * writes or clears the source state through this method.
     */
    default int committedCooldownUntilTick() { return 0; }

    /** Optional bounded continuation seam for stateful local strategies. */
    default BotStrategyContinuationState captureContinuationState() { return null; }

    /** Restore-only counterpart; legacy/stateless strategies remain no-ops. */
    default void restoreContinuationState(BotStrategyContinuationState state) { }

    /** Binds the owning model's restore boundary when this strategy is model-owned. */
    default void bindRestoreMutationGuard(Runnable guard) { }
}
