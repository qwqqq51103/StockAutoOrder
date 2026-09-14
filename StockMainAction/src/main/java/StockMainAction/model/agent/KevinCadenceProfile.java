package StockMainAction.model.agent;

/**
 * Kevin-only experimental cadence settings.
 *
 * <p>These values are engineering candidate values, not product-final tuning
 * and are deliberately kept outside {@code RetailBotConfig} so other retail
 * actors cannot inherit the candidate accidentally.</p>
 */
public record KevinCadenceProfile(
        boolean enabled,
        int tacticalRecheckIntervalTicks,
        int tradeCooldownTicks,
        int rejectionBackoffTicks) {

    public KevinCadenceProfile {
        if (!enabled) {
            tacticalRecheckIntervalTicks = 0;
            tradeCooldownTicks = 0;
            rejectionBackoffTicks = 0;
        } else {
            tacticalRecheckIntervalTicks = boundedPositive(
                    tacticalRecheckIntervalTicks, "tacticalRecheckIntervalTicks");
            tradeCooldownTicks = boundedPositive(tradeCooldownTicks, "tradeCooldownTicks");
            rejectionBackoffTicks = boundedPositive(
                    rejectionBackoffTicks, "rejectionBackoffTicks");
        }
    }

    /** Candidate is off; all existing source cadence remains authoritative. */
    public static KevinCadenceProfile disabled() {
        return new KevinCadenceProfile(false, 0, 0, 0);
    }

    /**
     * Initial engineering candidate.  It is intentionally opt-in and must not
     * be interpreted as a final gameplay value before A/B sign-off.
     */
    public static KevinCadenceProfile experimentalCandidate() {
        return experimentalCandidate(6);
    }

    /**
     * Builds a Kevin-only cadence candidate with the approved tuning seam.
     *
     * <p>Only the tactical re-check interval is variable in the controlled
     * tuning phase.  Trade cooldown and rejection backoff intentionally stay
     * at the Phase2B.3.2B candidate values.</p>
     */
    public static KevinCadenceProfile experimentalCandidate(int tacticalRecheckIntervalTicks) {
        return new KevinCadenceProfile(true, tacticalRecheckIntervalTicks, 3, 3);
    }

    /** Short alias for test and tooling call sites. */
    public static KevinCadenceProfile candidate() {
        return experimentalCandidate();
    }

    private static int boundedPositive(int value, String field) {
        if (value < 1 || value > 1000) {
            throw new IllegalArgumentException(field + " must be between 1 and 1000");
        }
        return value;
    }
}
