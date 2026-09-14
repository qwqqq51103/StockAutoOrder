package StockMainAction.model.bot;

/**
 * Controls which layer is allowed to commit the adaptive source cooldown.
 *
 * <p>The legacy mode is the default for every retail strategy.  The external
 * mode is an opt-in seam used only by Kevin's Goal-aware cadence candidate;
 * it does not remove the legacy cooldown state or change other retail bots.</p>
 */
public enum CooldownCommitMode {
    LEGACY_SOURCE_DECISION,
    EXTERNAL_EXECUTION_OUTCOME
}
