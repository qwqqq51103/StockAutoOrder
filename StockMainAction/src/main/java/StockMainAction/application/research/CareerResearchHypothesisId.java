package StockMainAction.application.research;

import StockMainAction.model.game.CareerId;
import java.util.Objects;

/** Stable internal identity for a hypothesis within one Career. */
public record CareerResearchHypothesisId(CareerId careerId, long sequence) {
    public CareerResearchHypothesisId {
        Objects.requireNonNull(careerId, "careerId");
        if (sequence < 1) throw new IllegalArgumentException("sequence must be positive");
    }
}
