package StockMainAction.application.intelligence;

import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.ArchivedTransition;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage;
import StockMainAction.model.game.CareerId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Immutable page of already-confirmed, player-public Career transitions. */
public record CareerPublicIntelligenceResearchPage(
        CareerId careerId,
        long generation,
        long coverageStartTick,
        long lastCompletedPassTick,
        long anchorHighWater,
        long confirmedHighWater,
        HistoryCoverage historyCoverage,
        ArchivePassOutcome lastArchivePassOutcome,
        List<ArchivedTransition> records,
        Optional<CareerPublicIntelligenceResearchCursor> nextCursor) {

    public CareerPublicIntelligenceResearchPage {
        Objects.requireNonNull(careerId, "careerId");
        Objects.requireNonNull(historyCoverage, "historyCoverage");
        Objects.requireNonNull(lastArchivePassOutcome, "lastArchivePassOutcome");
        records = List.copyOf(Objects.requireNonNull(records, "records"));
        nextCursor = Objects.requireNonNull(nextCursor, "nextCursor");
        if (generation < 1L || coverageStartTick < 0L || lastCompletedPassTick < -1L
                || anchorHighWater < 0L || confirmedHighWater < anchorHighWater
                || records.size() > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Career public-research page is invalid");
        }
        long previousSequence = Math.addExact(anchorHighWater, 1L);
        for (ArchivedTransition item : records) {
            Objects.requireNonNull(item, "record");
            if (!item.identity().careerId().equals(careerId)
                    || item.record().generation() != generation
                    || item.identity().sequence() != item.record().sequence()
                    || item.record().sequence() > anchorHighWater
                    || item.record().sequence() >= previousSequence) {
                throw new IllegalArgumentException("Career public-research page order is invalid");
            }
            previousSequence = item.record().sequence();
        }
        nextCursor.ifPresent(cursor -> {
            if (!cursor.careerId().equals(careerId) || cursor.generation() != generation
                    || cursor.anchorHighWater() != anchorHighWater) {
                throw new IllegalArgumentException("Career public-research continuation is invalid");
            }
        });
    }

    public static final int MAX_PAGE_SIZE = 20;
}
