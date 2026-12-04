package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;

/** Detached revisioned copy of the trusted Career player LIMIT-order lifecycle owner. */
public final class CareerPlayerLimitOrderOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String PRODUCER_KIND = "PLAYER_LIMIT_ORDER";
    public static final String PRODUCER_INSTANCE = "PLAYER_PRIMARY";

    public enum Origin { TRUSTED_FACTORY }
    public enum CoverageStatus { COMPLETE }
    public enum EventKind { REJECTED, ACCEPTED, FILL, CANCELLED }
    public enum CancellationSource { MANUAL_SINGLE, CANCEL_ALL, CAREER_CLOSE }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0
                    || symbol.isBlank()) {
                throw new IllegalArgumentException("Career limit-order capture stamp is invalid");
            }
            boolean validPhaseTick = switch (phase) {
                case PRE_MARKET -> tradingTicksCompleted == 0;
                case OPEN -> tradingTicksCompleted <= 179;
                case INTRADAY -> tradingTicksCompleted >= 180 && tradingTicksCompleted <= 959;
                case LATE -> tradingTicksCompleted >= 960 && tradingTicksCompleted <= 1_199;
                case CLOSE_PENDING, AFTER_MARKET -> tradingTicksCompleted == 1_200;
            };
            if (!validPhaseTick || phase == CareerTradingPhase.CLOSE_PENDING) {
                throw new IllegalArgumentException("Career limit-order phase/tick stamp is invalid");
            }
        }
    }

    public record Event(long eventSequence, long intentSequence, EventKind kind,
            String orderId, OrderSide side, double submittedPrice, double adjustedPrice,
            int originalQuantity, int fillQuantity, int remainingQuantity,
            int dayNumber, long logicalTick, long orderBookSequence,
            CancellationSource cancellationSource,
            StockMainAction.model.StockMarketModel.CareerPlayerLimitOrderRejectionCategory
                    rejectionCategory,
            long tradeProducerSequence) {
        public Event {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(side, "side");
            if (eventSequence <= 0 || intentSequence <= 0
                    || !Double.isFinite(submittedPrice) || submittedPrice <= 0.0
                    || !Double.isFinite(adjustedPrice) || adjustedPrice < 0.0
                    || originalQuantity <= 0 || fillQuantity < 0 || remainingQuantity < 0
                    || dayNumber <= 0 || logicalTick < 0 || orderBookSequence < 0
                    || tradeProducerSequence < 0
                    || (kind == EventKind.REJECTED) != (rejectionCategory != null)
                    || (kind == EventKind.CANCELLED) != (cancellationSource != null)
                    || (kind == EventKind.FILL) != (tradeProducerSequence > 0)
                    || (kind == EventKind.REJECTED) == (orderId != null)
                    || (orderId != null && orderId.isBlank())
                    || (kind == EventKind.REJECTED) != (orderBookSequence == 0)
                    || (kind == EventKind.ACCEPTED
                            && (adjustedPrice <= 0.0 || fillQuantity != 0
                            || remainingQuantity != originalQuantity))
                    || (kind == EventKind.REJECTED
                            && (adjustedPrice != 0.0 || fillQuantity != 0
                            || remainingQuantity != 0))
                    || (kind == EventKind.FILL
                            && (adjustedPrice <= 0.0 || fillQuantity <= 0))
                    || (kind == EventKind.CANCELLED
                            && (adjustedPrice <= 0.0 || fillQuantity != 0
                            || remainingQuantity <= 0))) {
                throw new IllegalArgumentException("Career limit-order event snapshot is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final long coverageStartTick;
    private final long lastIntentSequence;
    private final long lastEventSequence;
    private final CoverageStatus coverageStatus;
    private final List<Event> events;

    CareerPlayerLimitOrderOwnerSnapshot(CaptureIdentity captureIdentity,
            CareerPlayerLimitOrderHistoryOwner.Snapshot source) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        Objects.requireNonNull(source, "source");
        if (!source.careerId().equals(captureIdentity.careerId())
                || !PRODUCER_KIND.equals(source.producerKind())
                || !PRODUCER_INSTANCE.equals(source.producerInstance())
                || source.revision() != REVISION
                || source.coverageStatus() != CareerPlayerLimitOrderHistoryOwner.CoverageStatus.COMPLETE) {
            throw new IllegalArgumentException("Career limit-order owner copy differs from revision 1");
        }
        this.coverageStartTick = source.coverageStartTick();
        this.lastIntentSequence = source.lastIntentSequence();
        this.lastEventSequence = source.lastEventSequence();
        this.coverageStatus = CoverageStatus.COMPLETE;
        this.events = source.events().stream().map(event -> new Event(
                event.eventSequence(), event.intentSequence(), EventKind.valueOf(event.kind().name()),
                event.orderId(), event.side(), event.submittedPrice(), event.adjustedPrice(),
                event.originalQuantity(), event.fillQuantity(), event.remainingQuantity(),
                event.dayNumber(), event.logicalTick(), event.orderBookSequence(),
                event.cancellationSource() == null ? null
                        : CancellationSource.valueOf(event.cancellationSource().name()),
                event.rejectionCategory(), event.tradeProducerSequence())).toList();
        if (coverageStartTick < 0 || lastIntentSequence < 0 || lastEventSequence < 0
                || events.size() > lastEventSequence) {
            throw new IllegalArgumentException("Career limit-order owner high-water is invalid");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public long coverageStartTick() { return coverageStartTick; }
    public long lastIntentSequence() { return lastIntentSequence; }
    public long lastEventSequence() { return lastEventSequence; }
    public CoverageStatus coverageStatus() { return coverageStatus; }
    public List<Event> events() { return events; }
}
