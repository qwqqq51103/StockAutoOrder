package StockMainAction.model.agent;

import java.util.Objects;

/** Runtime-only canonical trace for one Kevin risk pause interval. */
public record RiskPauseInterval(
        String goalId,
        int startTick,
        int endTick,
        String riskCause,
        boolean closed,
        boolean fallbackActive) {

    public RiskPauseInterval {
        goalId = requireNonBlank(goalId, "goalId");
        if (startTick < 0 || endTick < startTick) {
            throw new IllegalArgumentException("pause interval ticks are invalid");
        }
        riskCause = riskCause == null || riskCause.isBlank()
                ? "RISK_UNKNOWN" : riskCause.strip();
    }

    public long durationTicks() {
        return Math.max(0L, (long) endTick - startTick);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
