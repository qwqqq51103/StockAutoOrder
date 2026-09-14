package StockMainAction.model.belief;

import java.util.List;
import java.util.Objects;

/** Immutable typed observation aggregate delivered to one actor's belief runtime. */
public final class ActorObservation {
    private final String observerActorId;
    private final long tick;
    private final ObservationPhase phase;
    private final PublicMarketObservation publicMarket;
    private final PublicOrderBookObservation publicOrderBook;
    private final PublicTradeFlowObservation publicTradeFlow;
    private final OwnAccountObservation ownAccount;
    private final OwnOrderObservation ownOrder;
    private final List<OwnExecutionObservation> ownExecutions;
    private final PublicEventObservation publicEvent;
    private final DerivedMarketObservation derivedMarket;

    public ActorObservation(String observerActorId, long tick, ObservationPhase phase,
            PublicMarketObservation publicMarket,
            PublicOrderBookObservation publicOrderBook,
            PublicTradeFlowObservation publicTradeFlow,
            OwnAccountObservation ownAccount,
            OwnOrderObservation ownOrder,
            List<OwnExecutionObservation> ownExecutions,
            PublicEventObservation publicEvent,
            DerivedMarketObservation derivedMarket) {
        this.observerActorId = requireNonBlank(observerActorId, "observerActorId");
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        this.tick = tick;
        this.phase = Objects.requireNonNull(phase, "phase");
        this.publicMarket = Objects.requireNonNull(publicMarket, "publicMarket");
        this.publicOrderBook = Objects.requireNonNull(publicOrderBook, "publicOrderBook");
        this.publicTradeFlow = Objects.requireNonNull(publicTradeFlow, "publicTradeFlow");
        this.ownAccount = Objects.requireNonNull(ownAccount, "ownAccount");
        this.ownOrder = Objects.requireNonNull(ownOrder, "ownOrder");
        this.ownExecutions = ownExecutions == null ? List.of() : List.copyOf(ownExecutions);
        this.publicEvent = Objects.requireNonNull(publicEvent, "publicEvent");
        this.derivedMarket = Objects.requireNonNull(derivedMarket, "derivedMarket");
    }

    public String observerActorId() { return observerActorId; }
    public long tick() { return tick; }
    public ObservationPhase phase() { return phase; }
    public PublicMarketObservation publicMarket() { return publicMarket; }
    public PublicOrderBookObservation publicOrderBook() { return publicOrderBook; }
    public PublicTradeFlowObservation publicTradeFlow() { return publicTradeFlow; }
    public OwnAccountObservation ownAccount() { return ownAccount; }
    public OwnOrderObservation ownOrder() { return ownOrder; }
    public List<OwnExecutionObservation> ownExecutions() { return ownExecutions; }
    public PublicEventObservation publicEvent() { return publicEvent; }
    public DerivedMarketObservation derivedMarket() { return derivedMarket; }

    public ActorObservation withOwnExecutions(List<OwnExecutionObservation> events) {
        return new ActorObservation(observerActorId, tick, phase, publicMarket, publicOrderBook,
                publicTradeFlow, ownAccount, ownOrder, events, publicEvent, derivedMarket);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
