package StockMainAction.model;

import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.List;
import java.util.Objects;

/** Detached revision 1 bounded activity owner; not a complete Career continuation. */
public final class CareerPublicMarketActivityOwnerSnapshot {
    private static final String PRODUCER_KIND = "CAREER_PUBLIC_MARKET_ACTIVITY";
    private static final String PRODUCER_INSTANCE = "ORDER_BOOK:PRIMARY";
    private static final int REVISION = 1;

    public enum CapabilityState { PRESENT }

    private final CareerId careerId;
    private final long generation;
    private final int day;
    private final CareerTradingPhase phase;
    private final int tradingTicksCompleted;
    private final long phaseEpoch;
    private final int simulationTick;
    private final List<PublicMarketActivityEvent> events;
    private final long latestSequence;
    private final long droppedEventCount;
    private final long lastDroppedTick;
    private final long lastRecordedTick;
    private final long earliestCompleteTick;

    private CareerPublicMarketActivityOwnerSnapshot(
            GameSessionRuntime.CareerPublicMarketActivityCapturePermit.CaptureIdentity identity,
            List<PublicMarketActivityEvent> events, long latestSequence,
            long droppedEventCount, long lastDroppedTick, long lastRecordedTick,
            long earliestCompleteTick) {
        Objects.requireNonNull(identity, "identity");
        this.events = List.copyOf(Objects.requireNonNull(events, "events"));
        if (identity.generation() <= 0 || identity.day() <= 0
                || identity.tradingTicksCompleted() < 0
                || identity.phaseEpoch() < 0 || identity.simulationTick() < 0
                || this.events.size() > 256 || latestSequence < 0 || droppedEventCount < 0
                || lastDroppedTick < -1 || lastRecordedTick < -1 || earliestCompleteTick < 0
                || (droppedEventCount == 0 && lastDroppedTick != -1)
                || (droppedEventCount > 0 && lastDroppedTick < 0)) {
            throw new IllegalArgumentException("Career activity owner state is invalid");
        }
        long previousSequence = 0;
        long previousTick = -1;
        for (PublicMarketActivityEvent event : this.events) {
            Objects.requireNonNull(event, "event");
            if (event.sequence() <= previousSequence || event.sequence() > latestSequence
                    || event.logicalTick() < previousTick
                    || event.logicalTick() > lastRecordedTick) {
                throw new IllegalArgumentException("Career activity owner events are inconsistent");
            }
            previousSequence = event.sequence();
            previousTick = event.logicalTick();
        }
        this.careerId = identity.careerId();
        this.generation = identity.generation();
        this.day = identity.day();
        this.phase = identity.phase();
        this.tradingTicksCompleted = identity.tradingTicksCompleted();
        this.phaseEpoch = identity.phaseEpoch();
        this.simulationTick = identity.simulationTick();
        this.latestSequence = latestSequence;
        this.droppedEventCount = droppedEventCount;
        this.lastDroppedTick = lastDroppedTick;
        this.lastRecordedTick = lastRecordedTick;
        this.earliestCompleteTick = earliestCompleteTick;
    }

    /** Constructs revision 1 only from the bound book permit and a detached journal copy. */
    public static CareerPublicMarketActivityOwnerSnapshot captureFromBook(
            OrderBook candidate, CareerPublicMarketActivityCapturePermit permit,
            GameSessionRuntime.CareerPublicMarketActivityCapturePermit.CaptureIdentity identity,
            List<PublicMarketActivityEvent> events, long latestSequence,
            long droppedEventCount, long lastDroppedTick, long lastRecordedTick,
            long earliestCompleteTick) {
        Objects.requireNonNull(permit, "permit").assertOwnerSnapshotCaptureAllowed(
                Objects.requireNonNull(candidate, "candidate"), identity);
        return new CareerPublicMarketActivityOwnerSnapshot(identity, events, latestSequence,
                droppedEventCount, lastDroppedTick, lastRecordedTick, earliestCompleteTick);
    }

    static CareerPublicMarketActivityOwnerSnapshot decodedFrom(
            GameSessionRuntime.CareerPublicMarketActivityCapturePermit.CaptureIdentity identity,
            List<PublicMarketActivityEvent> events, long latestSequence,
            long droppedEventCount, long lastDroppedTick, long lastRecordedTick,
            long earliestCompleteTick) {
        return new CareerPublicMarketActivityOwnerSnapshot(identity, events, latestSequence,
                droppedEventCount, lastDroppedTick, lastRecordedTick, earliestCompleteTick);
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return PRODUCER_KIND; }
    public String producerInstance() { return PRODUCER_INSTANCE; }
    public int revision() { return REVISION; }
    public CapabilityState capability() { return CapabilityState.PRESENT; }
    public long generation() { return generation; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int tradingTicksCompleted() { return tradingTicksCompleted; }
    public long phaseEpoch() { return phaseEpoch; }
    public int simulationTick() { return simulationTick; }
    public List<PublicMarketActivityEvent> events() { return events; }
    public long latestSequence() { return latestSequence; }
    public long droppedEventCount() { return droppedEventCount; }
    public long lastDroppedTick() { return lastDroppedTick; }
    public long lastRecordedTick() { return lastRecordedTick; }
    public long earliestCompleteTick() { return earliestCompleteTick; }
}
