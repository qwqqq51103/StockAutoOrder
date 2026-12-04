package StockMainAction.application.formal;

import StockMainAction.model.game.CareerId;
import java.util.Objects;

/** Immutable result of a player's after-market Career end decision. */
public record CareerCollapseOutcome(
        CareerId careerId,
        long generation,
        int day,
        int simulationTick,
        double portfolioValue,
        Status status) {

    public enum Status { COLLAPSED, NOT_ELIGIBLE }

    public CareerCollapseOutcome {
        Objects.requireNonNull(careerId, "careerId");
        Objects.requireNonNull(status, "status");
        if (generation <= 0 || day < 1 || simulationTick < 0
                || !Double.isFinite(portfolioValue) || portfolioValue < 0) {
            throw new IllegalArgumentException("invalid Career collapse outcome");
        }
    }
}
