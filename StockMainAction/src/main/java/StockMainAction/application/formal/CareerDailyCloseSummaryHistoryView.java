package StockMainAction.application.formal;

import StockMainAction.model.game.CareerCloseSummary;
import StockMainAction.persistence.session.SessionGeneration;
import java.util.List;
import java.util.Objects;

/** Detached, complete Career close-summary history for one session generation. */
public record CareerDailyCloseSummaryHistoryView(
        SessionGeneration generation,
        List<CareerCloseSummary> summaries) {

    public CareerDailyCloseSummaryHistoryView {
        generation = Objects.requireNonNull(generation, "generation");
        summaries = List.copyOf(Objects.requireNonNull(summaries, "summaries"));
        for (int i = 0; i < summaries.size(); i++) {
            CareerCloseSummary summary = Objects.requireNonNull(
                    summaries.get(i), "summary");
            if (summary.day() != i + 1) {
                throw new IllegalArgumentException(
                        "close summaries must be complete and ordered from day one");
            }
        }
    }
}
