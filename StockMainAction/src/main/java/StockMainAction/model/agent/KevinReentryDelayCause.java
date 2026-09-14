package StockMainAction.model.agent;

/**
 * Production-supported delay vocabulary for Kevin re-entry attribution.
 *
 * <p>This is an observation taxonomy only.  It does not select a strategy,
 * change cadence, or create an execution outcome.  Each observed tick gets
 * at most one primary cause so latency attribution cannot double count.</p>
 */
public enum KevinReentryDelayCause {
    NONE,
    TACTICAL_RECHECK_DELAY,
    TRADE_COOLDOWN_DELAY,
    REJECTION_BACKOFF_DELAY,
    SOURCE_HOLD_DELAY,
    EVENT_SUPPRESSION_DELAY,
    OPEN_ORDER_DELAY,
    RISK_DELAY,
    NO_COMPATIBLE_SIGNAL_DELAY,
    LEGACY_SOURCE_COOLDOWN_DELAY,
    OTHER_UNKNOWN
}
