package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import java.util.Objects;

/** Internal exact source pair for the current Career L1 depth projection. */
public final class CareerCurrentQuoteDepthSource {
    public enum Status { EXACT, UNKNOWN }

    private final Status status;
    private final CareerId careerId;
    private final long generation;
    private final long ownerSequence;
    private final PublicMarketOrderBookFacts facts;
    private final CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retailQuoteDepth;

    private CareerCurrentQuoteDepthSource(Status status, CareerId careerId,
            long generation, long ownerSequence, PublicMarketOrderBookFacts facts,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retailQuoteDepth) {
        this.status = Objects.requireNonNull(status, "status");
        this.careerId = careerId;
        this.generation = generation;
        this.ownerSequence = ownerSequence;
        this.facts = facts;
        this.retailQuoteDepth = retailQuoteDepth;
        if (status == Status.EXACT) {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(facts, "facts");
            Objects.requireNonNull(retailQuoteDepth, "retailQuoteDepth");
            if (generation <= 0 || ownerSequence < 0) {
                throw new IllegalArgumentException("Career quote/depth source identity is invalid");
            }
        } else if (careerId != null || generation != 0 || ownerSequence != -1
                || facts != null || retailQuoteDepth != null) {
            throw new IllegalArgumentException("unknown quote/depth source must not claim identity");
        }
    }

    static CareerCurrentQuoteDepthSource exact(CareerId careerId, long generation,
            long ownerSequence, PublicMarketOrderBookFacts facts,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retailQuoteDepth) {
        return new CareerCurrentQuoteDepthSource(Status.EXACT, careerId, generation,
                ownerSequence, facts, retailQuoteDepth);
    }

    public static CareerCurrentQuoteDepthSource unknown() {
        return new CareerCurrentQuoteDepthSource(Status.UNKNOWN, null, 0, -1, null, null);
    }

    public Status status() { return status; }
    public CareerId careerId() { return careerId; }
    public long generation() { return generation; }
    public long ownerSequence() { return ownerSequence; }
    public PublicMarketOrderBookFacts facts() { return facts; }
    public CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retailQuoteDepth() {
        return retailQuoteDepth;
    }
    public String producerKind() { return "CAREER_PUBLIC_MARKET_QUOTE_DEPTH"; }
    public String producerInstance() { return "ORDER_BOOK:PRIMARY"; }
}
