package StockMainAction.model.core;

import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.DecodedValues;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.SourceReference;
import StockMainAction.model.game.CareerId;
import StockMainAction.persistence.session.GameSessionRuntime.CareerPublicIntelligenceQuoteDepthSourceRestorePermit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Restore-only source rebinding from the trusted same-cut generation-N quote/depth rows. */
public final class CareerPublicIntelligenceQuoteDepthSourceRestoreBridge {
    private CareerPublicIntelligenceQuoteDepthSourceRestoreBridge() { }

    public static Map<Integer, CareerCurrentQuoteDepthSource> materialize(
            DecodedValues values, CareerOrderBookQuoteDepthHistorySnapshot sourceSnapshot,
            CareerPublicIntelligenceQuoteDepthSourceRestorePermit permit) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(sourceSnapshot, "sourceSnapshot");
        Objects.requireNonNull(permit, "permit");
        permit.assertResolveAllowed(values, sourceSnapshot);
        Map<Integer, CareerCurrentQuoteDepthSource> resolved = new LinkedHashMap<>();
        for (SourceReference reference : values.factProvider().sourceReferences().values()) {
            CareerCurrentQuoteDepthSource source;
            if (reference.status() == CareerCurrentQuoteDepthSource.Status.UNKNOWN) {
                source = CareerCurrentQuoteDepthSource.unknown();
            } else {
                source = exactFromSourceRow(reference, sourceSnapshot);
            }
            permit.recordResolved(reference, source);
            resolved.put(reference.id(), source);
        }
        permit.completeResolution(values, sourceSnapshot, resolved);
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(resolved));
    }

    private static CareerCurrentQuoteDepthSource exactFromSourceRow(SourceReference reference,
            CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        CareerId careerId = Objects.requireNonNull(reference.sourceCareerId(), "sourceCareerId");
        if (snapshot.revision() != CareerOrderBookQuoteDepthHistorySnapshot.REVISION
                || snapshot.coverage() != CareerOrderBookQuoteDepthHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                || snapshot.failureState() != CareerOrderBookQuoteDepthHistorySnapshot.FailureState.COMPLETE
                || snapshot.pendingCount() != 0
                || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(snapshot.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(snapshot.producerInstance())
                || !careerId.equals(snapshot.careerId())
                || snapshot.generation() != reference.sourceGeneration()) {
            throw new IllegalArgumentException("Career exact source owner identity differs");
        }
        CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord row =
                snapshot.rawRecord(reference.ownerSequence());
        if (row == null || row.sequence() != reference.ownerSequence()
                || !row.facts().equals(reference.facts())
                || !row.retailQuoteDepth().equals(reference.retailQuoteDepth())) {
            throw new IllegalArgumentException("Career exact source row values differ");
        }
        return CareerCurrentQuoteDepthSource.exact(careerId, snapshot.generation(),
                row.sequence(), row.facts(), row.retailQuoteDepth());
    }
}
