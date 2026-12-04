package StockMainAction.model.belief;

import StockMainAction.model.core.PublicMarketActivityFrame;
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
    private final PublicMarketDepthObservation publicMarketDepth;
    private final PublicMarketActivityFrame publicMarketActivity;
    private final PublicMarketActivityAvailability publicMarketActivityAvailability;

    public ActorObservation(String observerActorId, long tick, ObservationPhase phase,
            PublicMarketObservation publicMarket,
            PublicOrderBookObservation publicOrderBook,
            PublicTradeFlowObservation publicTradeFlow,
            OwnAccountObservation ownAccount,
            OwnOrderObservation ownOrder,
            List<OwnExecutionObservation> ownExecutions,
            PublicEventObservation publicEvent,
            DerivedMarketObservation derivedMarket) {
        this(observerActorId, tick, phase, publicMarket, publicOrderBook, publicTradeFlow,
                ownAccount, ownOrder, ownExecutions, publicEvent, derivedMarket,
                PublicMarketDepthObservation.unavailable(tick),
                PublicMarketActivityFrame.empty());
    }

    public ActorObservation(String observerActorId, long tick, ObservationPhase phase,
            PublicMarketObservation publicMarket,
            PublicOrderBookObservation publicOrderBook,
            PublicTradeFlowObservation publicTradeFlow,
            OwnAccountObservation ownAccount,
            OwnOrderObservation ownOrder,
            List<OwnExecutionObservation> ownExecutions,
            PublicEventObservation publicEvent,
            DerivedMarketObservation derivedMarket,
            PublicMarketDepthObservation publicMarketDepth) {
        this(observerActorId, tick, phase, publicMarket, publicOrderBook, publicTradeFlow,
                ownAccount, ownOrder, ownExecutions, publicEvent, derivedMarket,
                publicMarketDepth, PublicMarketActivityFrame.empty());
    }

    public ActorObservation(String observerActorId, long tick, ObservationPhase phase,
            PublicMarketObservation publicMarket,
            PublicOrderBookObservation publicOrderBook,
            PublicTradeFlowObservation publicTradeFlow,
            OwnAccountObservation ownAccount,
            OwnOrderObservation ownOrder,
            List<OwnExecutionObservation> ownExecutions,
            PublicEventObservation publicEvent,
            DerivedMarketObservation derivedMarket,
            PublicMarketDepthObservation publicMarketDepth,
            PublicMarketActivityFrame publicMarketActivity) {
        this(observerActorId, tick, phase, publicMarket, publicOrderBook, publicTradeFlow,
                ownAccount, ownOrder, ownExecutions, publicEvent, derivedMarket,
                publicMarketDepth, publicMarketActivity,
                PublicMarketActivityAvailability.UNAVAILABLE);
    }

    public ActorObservation(String observerActorId, long tick, ObservationPhase phase,
            PublicMarketObservation publicMarket,
            PublicOrderBookObservation publicOrderBook,
            PublicTradeFlowObservation publicTradeFlow,
            OwnAccountObservation ownAccount,
            OwnOrderObservation ownOrder,
            List<OwnExecutionObservation> ownExecutions,
            PublicEventObservation publicEvent,
            DerivedMarketObservation derivedMarket,
            PublicMarketDepthObservation publicMarketDepth,
            PublicMarketActivityFrame publicMarketActivity,
            PublicMarketActivityAvailability publicMarketActivityAvailability) {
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
        this.publicMarketDepth = Objects.requireNonNull(publicMarketDepth, "publicMarketDepth");
        this.publicMarketActivity = Objects.requireNonNull(
                publicMarketActivity, "publicMarketActivity");
        this.publicMarketActivityAvailability = Objects.requireNonNull(
                publicMarketActivityAvailability, "publicMarketActivityAvailability");
        if (publicMarketDepth.tick() != tick) {
            throw new IllegalArgumentException("public depth tick must match observation tick");
        }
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
    public PublicMarketDepthObservation publicMarketDepth() { return publicMarketDepth; }
    public PublicMarketActivityFrame publicMarketActivity() { return publicMarketActivity; }
    public PublicMarketActivityAvailability publicMarketActivityAvailability() {
        return publicMarketActivityAvailability;
    }

    public ActorObservation withOwnExecutions(List<OwnExecutionObservation> events) {
        return new ActorObservation(observerActorId, tick, phase, publicMarket, publicOrderBook,
                publicTradeFlow, ownAccount, ownOrder, events, publicEvent, derivedMarket,
                publicMarketDepth, publicMarketActivity, publicMarketActivityAvailability);
    }

    public ActorObservation withPublicMarketDepth(PublicMarketDepthObservation depth) {
        return new ActorObservation(observerActorId, tick, phase, publicMarket, publicOrderBook,
                publicTradeFlow, ownAccount, ownOrder, ownExecutions, publicEvent, derivedMarket,
                depth, publicMarketActivity, publicMarketActivityAvailability);
    }

    public ActorObservation withPublicMarketActivity(PublicMarketActivityFrame activity) {
        return withPublicMarketActivity(activity, PublicMarketActivityAvailability.AVAILABLE);
    }

    public ActorObservation withPublicMarketActivity(PublicMarketActivityFrame activity,
            PublicMarketActivityAvailability availability) {
        return new ActorObservation(observerActorId, tick, phase, publicMarket, publicOrderBook,
                publicTradeFlow, ownAccount, ownOrder, ownExecutions, publicEvent, derivedMarket,
                publicMarketDepth, activity, availability);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
