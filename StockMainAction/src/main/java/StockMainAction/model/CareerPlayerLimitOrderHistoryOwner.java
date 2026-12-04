package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.game.CareerId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Authoritative, model-private lifecycle history for new trusted Career player LIMIT orders. */
final class CareerPlayerLimitOrderHistoryOwner {
    static final String PRODUCER_KIND = "PLAYER_LIMIT_ORDER";
    static final String PRODUCER_INSTANCE = "PLAYER_PRIMARY";
    static final int REVISION = 1;

    enum CoverageStatus { COMPLETE, INCOMPLETE }
    enum ReservationState { PREPARED, PUBLISHED, RELEASED, IN_DOUBT }
    enum EventKind { REJECTED, ACCEPTED, FILL, CANCELLED }
    enum CancellationSource { MANUAL_SINGLE, CANCEL_ALL, CAREER_CLOSE }

    record Event(long eventSequence, long intentSequence, EventKind kind,
            String orderId, OrderSide side, double submittedPrice, double adjustedPrice,
            int originalQuantity, int fillQuantity, int remainingQuantity,
            int dayNumber, long logicalTick, long orderBookSequence,
            CancellationSource cancellationSource,
            StockMarketModel.CareerPlayerLimitOrderRejectionCategory rejectionCategory,
            long tradeProducerSequence) {
        Event {
            if (eventSequence <= 0 || intentSequence <= 0 || kind == null || side == null
                    || !Double.isFinite(submittedPrice) || submittedPrice <= 0.0
                    || !Double.isFinite(adjustedPrice) || adjustedPrice < 0.0
                    || originalQuantity <= 0 || fillQuantity < 0 || remainingQuantity < 0
                    || dayNumber <= 0 || logicalTick < 0 || orderBookSequence < 0
                    || tradeProducerSequence < 0) {
                throw new IllegalArgumentException("invalid Career player limit-order event");
            }
            if ((kind == EventKind.REJECTED) != (rejectionCategory != null)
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
                throw new IllegalArgumentException("Career player limit-order event payload mismatch");
            }
        }
    }

    record Snapshot(CareerId careerId, String producerKind, String producerInstance,
            int revision, long coverageStartTick, long lastIntentSequence,
            long lastEventSequence, CoverageStatus coverageStatus, List<Event> events) {
        Snapshot {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(producerKind, "producerKind");
            Objects.requireNonNull(producerInstance, "producerInstance");
            Objects.requireNonNull(coverageStatus, "coverageStatus");
            events = List.copyOf(Objects.requireNonNull(events, "events"));
        }
    }

    record ActiveOrderEntry(OrderKey key, long intentSequence, OrderSide side,
            double submittedPrice, double adjustedPrice, int originalQuantity) {
        ActiveOrderEntry {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(side, "side");
            if (intentSequence <= 0 || !Double.isFinite(submittedPrice) || submittedPrice <= 0.0
                    || !Double.isFinite(adjustedPrice) || adjustedPrice <= 0.0
                    || originalQuantity <= 0) {
                throw new IllegalArgumentException("invalid active Career player order metadata");
            }
        }
    }

    record ContinuationSnapshot(Snapshot owner, List<ActiveOrderEntry> activeOrders,
            long safeReleasedEventCount, long safeReleasedIntentCount) {
        ContinuationSnapshot {
            Objects.requireNonNull(owner, "owner");
            activeOrders = List.copyOf(Objects.requireNonNull(activeOrders, "activeOrders"));
            if (safeReleasedEventCount < 0 || safeReleasedIntentCount < 0
                    || safeReleasedIntentCount > safeReleasedEventCount) {
                throw new IllegalArgumentException("invalid safe-release counters");
            }
        }
    }

    record OrderKey(String orderId, long orderBookSequence) {
        OrderKey {
            if (orderId == null || orderId.isBlank() || orderBookSequence <= 0) {
                throw new IllegalArgumentException("invalid Career player order key");
            }
        }
    }

    static final class Intent {
        private final CareerPlayerLimitOrderHistoryOwner owner;
        private final long intentSequence;
        private final long eventSequence;
        private final OrderSide side;
        private final double submittedPrice;
        private final int quantity;
        private final int dayNumber;
        private final long logicalTick;
        private final Thread issuingThread;
        private ReservationState state = ReservationState.PREPARED;

        private Intent(CareerPlayerLimitOrderHistoryOwner owner, long intentSequence,
                long eventSequence, OrderSide side, double submittedPrice, int quantity,
                int dayNumber, long logicalTick, Thread issuingThread) {
            this.owner = owner;
            this.intentSequence = intentSequence;
            this.eventSequence = eventSequence;
            this.side = side;
            this.submittedPrice = submittedPrice;
            this.quantity = quantity;
            this.dayNumber = dayNumber;
            this.logicalTick = logicalTick;
            this.issuingThread = issuingThread;
        }

        long intentSequence() { return intentSequence; }
        OrderSide side() { return side; }
        double submittedPrice() { return submittedPrice; }
        int quantity() { return quantity; }
        int dayNumber() { return dayNumber; }
        long logicalTick() { return logicalTick; }
        boolean isPreparedByCurrentThread(CareerPlayerLimitOrderHistoryOwner expectedOwner) {
            return owner == expectedOwner && state == ReservationState.PREPARED
                    && issuingThread == Thread.currentThread();
        }
    }

    static final class Reservation {
        private final CareerPlayerLimitOrderHistoryOwner owner;
        private final long eventSequence;
        private final long intentSequence;
        private final EventKind kind;
        private final String orderId;
        private final OrderSide side;
        private final double submittedPrice;
        private final double adjustedPrice;
        private final int originalQuantity;
        private final int fillQuantity;
        private final int remainingQuantity;
        private final int dayNumber;
        private final long logicalTick;
        private final long orderBookSequence;
        private final CancellationSource cancellationSource;
        private final StockMarketModel.CareerPlayerLimitOrderRejectionCategory rejectionCategory;
        private long tradeProducerSequence;
        private ReservationState state = ReservationState.PREPARED;

        private Reservation(CareerPlayerLimitOrderHistoryOwner owner, long eventSequence,
                long intentSequence, EventKind kind, String orderId,
                OrderSide side, double submittedPrice,
                double adjustedPrice, int originalQuantity, int fillQuantity,
                int remainingQuantity, int dayNumber, long logicalTick,
                long orderBookSequence, CancellationSource cancellationSource,
                StockMarketModel.CareerPlayerLimitOrderRejectionCategory rejectionCategory) {
            this.owner = owner;
            this.eventSequence = eventSequence;
            this.intentSequence = intentSequence;
            this.kind = kind;
            this.orderId = orderId;
            this.side = side;
            this.submittedPrice = submittedPrice;
            this.adjustedPrice = adjustedPrice;
            this.originalQuantity = originalQuantity;
            this.fillQuantity = fillQuantity;
            this.remainingQuantity = remainingQuantity;
            this.dayNumber = dayNumber;
            this.logicalTick = logicalTick;
            this.orderBookSequence = orderBookSequence;
            this.cancellationSource = cancellationSource;
            this.rejectionCategory = rejectionCategory;
        }

        ReservationState state() { return state; }
        long eventSequence() { return eventSequence; }
    }

    private record ActiveOrder(long intentSequence, OrderSide side, double submittedPrice,
            double adjustedPrice, int originalQuantity) { }

    private final CareerId careerId;
    private final Object trustedRootOrigin;
    private final long coverageStartTick;
    private final ArrayList<Event> events = new ArrayList<>();
    private final java.util.HashMap<OrderKey, ActiveOrder> activePlayerLimitOrders =
            new java.util.HashMap<>();
    private long lastIntentSequence;
    private long lastEventSequence;
    private long safeReleasedEventCount;
    private long safeReleasedIntentCount;
    private int preparedReservations;
    private CoverageStatus coverageStatus = CoverageStatus.COMPLETE;

    CareerPlayerLimitOrderHistoryOwner(CareerId careerId, Object trustedRootOrigin,
            long coverageStartTick) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.trustedRootOrigin = Objects.requireNonNull(trustedRootOrigin, "trustedRootOrigin");
        if (coverageStartTick < 0) throw new IllegalArgumentException("invalid coverage start tick");
        this.coverageStartTick = coverageStartTick;
    }

    boolean authorizesRootClaim(CareerId candidateId, Object origin) {
        return careerId.equals(candidateId) && trustedRootOrigin == origin;
    }

    Intent beginIntent(OrderSide side, double submittedPrice, int quantity,
            int dayNumber, long logicalTick) {
        if (coverageStatus != CoverageStatus.COMPLETE || side == null
                || !Double.isFinite(submittedPrice) || submittedPrice <= 0.0
                || quantity <= 0 || dayNumber <= 0 || logicalTick < 0) {
            throw new IllegalStateException("Career player order history cannot admit this intent");
        }
        long nextIntent = Math.incrementExact(lastIntentSequence);
        long nextEvent = Math.incrementExact(lastEventSequence);
        int nextPreparedReservations = Math.incrementExact(preparedReservations);
        events.ensureCapacity(Math.addExact(events.size(), nextPreparedReservations));
        Intent intent = new Intent(this, nextIntent, nextEvent, side, submittedPrice,
                quantity, dayNumber, logicalTick, Thread.currentThread());
        lastIntentSequence = nextIntent;
        lastEventSequence = nextEvent;
        preparedReservations = nextPreparedReservations;
        return intent;
    }

    void publishAccepted(Intent intent, double adjustedPrice, OrderKey order) {
        requireIntent(intent);
        Objects.requireNonNull(order, "order");
        if (!Double.isFinite(adjustedPrice) || adjustedPrice <= 0.0) {
            throw new IllegalArgumentException("invalid accepted player limit order");
        }
        if (activePlayerLimitOrders.containsKey(order)) {
            throw new IllegalStateException("Career player order key was already accepted");
        }
        activePlayerLimitOrders.put(order, new ActiveOrder(intent.intentSequence,
                intent.side, intent.submittedPrice, adjustedPrice, intent.quantity));
        appendIntent(intent, EventKind.ACCEPTED, adjustedPrice, 0, intent.quantity,
                order.orderId(), order.orderBookSequence(), null, null);
    }

    void publishRejected(Intent intent,
            StockMarketModel.CareerPlayerLimitOrderRejectionCategory category) {
        requireIntent(intent);
        Objects.requireNonNull(category, "category");
        appendIntent(intent, EventKind.REJECTED, 0.0, 0, 0, null, 0, null, category);
    }

    Reservation prepareFill(OrderKey order, int fillQuantity, int remainingQuantity,
            int dayNumber, long logicalTick) {
        ActiveOrder active = activePlayerLimitOrders.get(Objects.requireNonNull(order, "order"));
        if (active == null) return null;
        if (fillQuantity <= 0 || remainingQuantity < 0 || dayNumber <= 0 || logicalTick < 0) {
            throw new IllegalArgumentException("invalid player resting-order fill payload");
        }
        return reservation(0L, active.intentSequence(), EventKind.FILL, order.orderId(),
                active.side(), active.submittedPrice(), active.adjustedPrice(),
                active.originalQuantity(), fillQuantity,
                remainingQuantity, dayNumber, logicalTick, order.orderBookSequence(),
                null, null, true);
    }

    Reservation prepareCancellation(OrderKey order, int remainingQuantity,
            int dayNumber, long logicalTick, CancellationSource source) {
        ActiveOrder active = activePlayerLimitOrders.get(Objects.requireNonNull(order, "order"));
        if (active == null) return null;
        if (remainingQuantity <= 0 || dayNumber <= 0 || logicalTick < 0
                || active.adjustedPrice() <= 0.0) {
            throw new IllegalArgumentException("invalid player limit-order cancellation payload");
        }
        return reservation(0L, active.intentSequence(), EventKind.CANCELLED, order.orderId(),
                active.side(), active.submittedPrice(), active.adjustedPrice(),
                active.originalQuantity(), 0,
                remainingQuantity, dayNumber, logicalTick, order.orderBookSequence(),
                Objects.requireNonNull(source, "source"), null, true);
    }

    void publishFill(Reservation reservation, long tradeProducerSequence,
            OrderKey order, boolean fullyFilled) {
        requireReservation(reservation);
        if (reservation.kind != EventKind.FILL || tradeProducerSequence <= 0
                || !reservation.orderId.equals(order.orderId())
                || reservation.orderBookSequence != order.orderBookSequence()
                || fullyFilled != (reservation.remainingQuantity == 0)) {
            throw new IllegalStateException("Career player fill is missing its trade reference");
        }
        reservation.tradeProducerSequence = tradeProducerSequence;
        append(reservation, tradeProducerSequence);
        if (fullyFilled) activePlayerLimitOrders.remove(order);
    }

    void publishCancellation(Reservation reservation, OrderKey order) {
        requireReservation(reservation);
        if (reservation.kind != EventKind.CANCELLED
                || !reservation.orderId.equals(order.orderId())
                || reservation.orderBookSequence != order.orderBookSequence()) {
            throw new IllegalStateException("Career cancellation reservation has the wrong kind");
        }
        append(reservation, 0L);
        activePlayerLimitOrders.remove(order);
    }

    void release(Reservation reservation) {
        requireReservation(reservation);
        if (preparedReservations <= 0) {
            throw new IllegalStateException(
                    "Career player LIMIT reservation accounting is inconsistent");
        }
        long nextSafeReleasedEventCount = Math.incrementExact(safeReleasedEventCount);
        int nextPreparedReservations = Math.decrementExact(preparedReservations);
        reservation.state = ReservationState.RELEASED;
        safeReleasedEventCount = nextSafeReleasedEventCount;
        preparedReservations = nextPreparedReservations;
    }

    void releaseIntent(Intent intent) {
        requireIntent(intent);
        if (preparedReservations <= 0) {
            throw new IllegalStateException(
                    "Career player LIMIT intent accounting is inconsistent");
        }
        long nextSafeReleasedEventCount = Math.incrementExact(safeReleasedEventCount);
        long nextSafeReleasedIntentCount = Math.incrementExact(safeReleasedIntentCount);
        int nextPreparedReservations = Math.decrementExact(preparedReservations);
        intent.state = ReservationState.RELEASED;
        safeReleasedEventCount = nextSafeReleasedEventCount;
        safeReleasedIntentCount = nextSafeReleasedIntentCount;
        preparedReservations = nextPreparedReservations;
    }

    void markIntentInDoubt(Intent intent) {
        requireIntent(intent);
        intent.state = ReservationState.IN_DOUBT;
        preparedReservations--;
        coverageStatus = CoverageStatus.INCOMPLETE;
    }

    void markInDoubt(Reservation reservation) {
        requireReservation(reservation);
        reservation.state = ReservationState.IN_DOUBT;
        preparedReservations--;
        coverageStatus = CoverageStatus.INCOMPLETE;
    }

    boolean markInDoubtIfPrepared(Reservation reservation) {
        if (reservation == null || reservation.owner != this) {
            throw new IllegalStateException("Career player limit history reservation is foreign");
        }
        if (reservation.state != ReservationState.PREPARED) return false;
        reservation.state = ReservationState.IN_DOUBT;
        preparedReservations--;
        coverageStatus = CoverageStatus.INCOMPLETE;
        return true;
    }

    void markIncomplete() { coverageStatus = CoverageStatus.INCOMPLETE; }

    Snapshot snapshot() {
        if (coverageStatus != CoverageStatus.COMPLETE || preparedReservations != 0) {
            throw new IllegalStateException(
                    "Career player limit-order history is not complete for capture");
        }
        validateSafeReleaseAccounting();
        return new Snapshot(careerId, PRODUCER_KIND, PRODUCER_INSTANCE, REVISION,
                coverageStartTick, lastIntentSequence, lastEventSequence,
                coverageStatus, events);
    }

    ContinuationSnapshot continuationSnapshot() {
        Snapshot owner = snapshot();
        List<ActiveOrderEntry> activeOrders = new ArrayList<>(activePlayerLimitOrders.size());
        for (Map.Entry<OrderKey, ActiveOrder> entry : activePlayerLimitOrders.entrySet()) {
            ActiveOrder active = entry.getValue();
            activeOrders.add(new ActiveOrderEntry(entry.getKey(), active.intentSequence(),
                    active.side(), active.submittedPrice(), active.adjustedPrice(),
                    active.originalQuantity()));
        }
        return new ContinuationSnapshot(owner, activeOrders,
                safeReleasedEventCount, safeReleasedIntentCount);
    }

    boolean hasPreparedReservations() { return preparedReservations != 0; }
    CoverageStatus coverageStatus() { return coverageStatus; }
    CareerId careerId() { return careerId; }
    long coverageStartTick() { return coverageStartTick; }
    boolean isPristineForDetachedRestore() {
        return events.isEmpty() && activePlayerLimitOrders.isEmpty()
                && lastIntentSequence == 0L && lastEventSequence == 0L
                && safeReleasedEventCount == 0L && safeReleasedIntentCount == 0L
                && preparedReservations == 0 && coverageStatus == CoverageStatus.COMPLETE;
    }

    void restoreDetachedContinuationSnapshot(
            CareerPlayerLimitOrderContinuationOwnerSnapshot source) {
        Objects.requireNonNull(source, "source");
        CareerPlayerLimitOrderOwnerSnapshot ownerSnapshot = source.revision1Owner();
        CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity identity =
                ownerSnapshot.captureIdentity();
        if (!isPristineForDetachedRestore() || !careerId.equals(identity.careerId())
                || ownerSnapshot.coverageStatus()
                        != CareerPlayerLimitOrderOwnerSnapshot.CoverageStatus.COMPLETE
                || ownerSnapshot.coverageStartTick() != coverageStartTick
                || ownerSnapshot.lastIntentSequence() < 0L
                || ownerSnapshot.lastEventSequence() < 0L
                || ownerSnapshot.events().size() > ownerSnapshot.lastEventSequence()
                || !source.hasValidSafeReleaseAccounting()) {
            throw new IllegalStateException(
                    "Career player LIMIT target owner is not compatible and pristine");
        }

        ArrayList<Event> restoredEvents = new ArrayList<>(ownerSnapshot.events().size());
        Map<OrderKey, Event> acceptedByOrder = new java.util.HashMap<>();
        long previousEventSequence = 0L;
        for (CareerPlayerLimitOrderOwnerSnapshot.Event event : ownerSnapshot.events()) {
            if (event.eventSequence() <= previousEventSequence
                    || event.eventSequence() > ownerSnapshot.lastEventSequence()
                    || event.intentSequence() > ownerSnapshot.lastIntentSequence()) {
                throw new IllegalArgumentException(
                        "Career player LIMIT source event ordering/high-water is invalid");
            }
            Event restored = new Event(event.eventSequence(), event.intentSequence(),
                    EventKind.valueOf(event.kind().name()), event.orderId(), event.side(),
                    event.submittedPrice(), event.adjustedPrice(), event.originalQuantity(),
                    event.fillQuantity(), event.remainingQuantity(), event.dayNumber(),
                    event.logicalTick(), event.orderBookSequence(),
                    event.cancellationSource() == null ? null
                            : CancellationSource.valueOf(event.cancellationSource().name()),
                    event.rejectionCategory(), event.tradeProducerSequence());
            restoredEvents.add(restored);
            previousEventSequence = event.eventSequence();
            if (restored.kind() == EventKind.ACCEPTED) {
                OrderKey key = new OrderKey(restored.orderId(), restored.orderBookSequence());
                if (acceptedByOrder.put(key, restored) != null) {
                    throw new IllegalArgumentException(
                            "Career player LIMIT source repeats an accepted order key");
                }
            }
        }

        java.util.HashMap<OrderKey, ActiveOrder> restoredActive = new java.util.HashMap<>();
        for (CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder active
                : source.activeOrders()) {
            OrderKey key = new OrderKey(active.orderId(), active.orderBookSequence());
            Event accepted = acceptedByOrder.get(key);
            if (active.intentSequence() > ownerSnapshot.lastIntentSequence()
                    || accepted == null || accepted.intentSequence() != active.intentSequence()
                    || accepted.side() != active.side()
                    || Double.compare(accepted.submittedPrice(), active.submittedPrice()) != 0
                    || Double.compare(accepted.adjustedPrice(), active.adjustedPrice()) != 0
                    || accepted.originalQuantity() != active.originalQuantity()
                    || accepted.remainingQuantity() != active.originalQuantity()
                    || restoredActive.put(key, new ActiveOrder(active.intentSequence(),
                            active.side(), active.submittedPrice(), active.adjustedPrice(),
                            active.originalQuantity())) != null) {
                throw new IllegalArgumentException(
                        "Career player LIMIT source active metadata differs from ACCEPTED history");
            }
        }

        events.ensureCapacity(restoredEvents.size());
        events.addAll(restoredEvents);
        activePlayerLimitOrders.putAll(restoredActive);
        lastIntentSequence = ownerSnapshot.lastIntentSequence();
        lastEventSequence = ownerSnapshot.lastEventSequence();
        safeReleasedEventCount = source.safeReleasedEventCount();
        safeReleasedIntentCount = source.safeReleasedIntentCount();
        coverageStatus = CoverageStatus.COMPLETE;
        if (!matchesDetachedContinuationSnapshot(source)) {
            throw new IllegalStateException(
                    "Career player LIMIT detached owner readback differs from its source");
        }
    }

    boolean matchesDetachedContinuationSnapshot(
            CareerPlayerLimitOrderContinuationOwnerSnapshot expected) {
        if (expected == null || preparedReservations != 0
                || coverageStatus != CoverageStatus.COMPLETE) return false;
        if (!expected.hasValidSafeReleaseAccounting()
                || safeReleasedEventCount != expected.safeReleasedEventCount()
                || safeReleasedIntentCount != expected.safeReleasedIntentCount()) return false;
        CareerPlayerLimitOrderOwnerSnapshot sourceOwner = expected.revision1Owner();
        Snapshot current = new Snapshot(careerId, PRODUCER_KIND, PRODUCER_INSTANCE, REVISION,
                coverageStartTick, lastIntentSequence, lastEventSequence, coverageStatus, events);
        CareerPlayerLimitOrderOwnerSnapshot currentOwner =
                new CareerPlayerLimitOrderOwnerSnapshot(sourceOwner.captureIdentity(), current);
        if (currentOwner.coverageStartTick() != sourceOwner.coverageStartTick()
                || currentOwner.lastIntentSequence() != sourceOwner.lastIntentSequence()
                || currentOwner.lastEventSequence() != sourceOwner.lastEventSequence()
                || currentOwner.coverageStatus() != sourceOwner.coverageStatus()
                || !currentOwner.events().equals(sourceOwner.events())) return false;

        java.util.HashMap<OrderKey, ActiveOrderEntry> expectedActive = new java.util.HashMap<>();
        for (CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder active
                : expected.activeOrders()) {
            OrderKey key = new OrderKey(active.orderId(), active.orderBookSequence());
            if (expectedActive.put(key, new ActiveOrderEntry(key, active.intentSequence(),
                    active.side(), active.submittedPrice(), active.adjustedPrice(),
                    active.originalQuantity())) != null) return false;
        }
        java.util.HashMap<OrderKey, ActiveOrderEntry> currentActive = new java.util.HashMap<>();
        for (Map.Entry<OrderKey, ActiveOrder> entry : activePlayerLimitOrders.entrySet()) {
            ActiveOrder active = entry.getValue();
            currentActive.put(entry.getKey(), new ActiveOrderEntry(entry.getKey(),
                    active.intentSequence(), active.side(), active.submittedPrice(),
                    active.adjustedPrice(), active.originalQuantity()));
        }
        return currentActive.equals(expectedActive);
    }

    boolean containsOrder(OrderKey order) {
        return activePlayerLimitOrders.containsKey(Objects.requireNonNull(order, "order"));
    }

    boolean matchesActiveOrderKeys(Set<OrderKey> orderKeys) {
        Objects.requireNonNull(orderKeys, "orderKeys");
        return activePlayerLimitOrders.keySet().equals(orderKeys);
    }

    private Reservation reservation(long eventSequence, long intentSequence,
            EventKind kind, String orderId, OrderSide side,
            double submittedPrice, double adjustedPrice,
            int originalQuantity, int fillQuantity, int remainingQuantity, int dayNumber,
            long logicalTick, long orderBookSequence, CancellationSource cancelSource,
            StockMarketModel.CareerPlayerLimitOrderRejectionCategory rejectionCategory,
            boolean reserveNewEvent) {
        long nextEventSequence = eventSequence;
        int nextPreparedReservations = preparedReservations;
        if (reserveNewEvent) {
            nextEventSequence = Math.incrementExact(lastEventSequence);
            nextPreparedReservations = Math.incrementExact(preparedReservations);
            events.ensureCapacity(Math.addExact(events.size(), nextPreparedReservations));
        }
        Reservation result = new Reservation(this, nextEventSequence, intentSequence, kind,
                orderId, side, submittedPrice, adjustedPrice, originalQuantity, fillQuantity,
                remainingQuantity, dayNumber, logicalTick, orderBookSequence,
                cancelSource, rejectionCategory);
        if (reserveNewEvent) {
            lastEventSequence = nextEventSequence;
            preparedReservations = nextPreparedReservations;
        }
        return result;
    }

    private void validateSafeReleaseAccounting() {
        if (safeReleasedEventCount < 0 || safeReleasedIntentCount < 0
                || safeReleasedIntentCount > safeReleasedEventCount
                || Math.addExact((long) events.size(), safeReleasedEventCount)
                        != lastEventSequence) {
            throw new IllegalStateException(
                    "Career player LIMIT safe-release event evidence is incomplete");
        }
        java.util.HashSet<Long> publishedIntents = new java.util.HashSet<>();
        long previousEventSequence = 0L;
        for (Event event : events) {
            if (event.eventSequence() <= previousEventSequence
                    || event.eventSequence() > lastEventSequence
                    || event.intentSequence() > lastIntentSequence
                    || event.eventSequence() < event.intentSequence()) {
                throw new IllegalStateException(
                        "Career player LIMIT event sequence evidence is invalid");
            }
            previousEventSequence = event.eventSequence();
            if ((event.kind() == EventKind.ACCEPTED || event.kind() == EventKind.REJECTED)
                    && !publishedIntents.add(event.intentSequence())) {
                throw new IllegalStateException(
                        "Career player LIMIT intent publication is duplicated");
            }
        }
        if (Math.addExact((long) publishedIntents.size(), safeReleasedIntentCount)
                != lastIntentSequence) {
            throw new IllegalStateException(
                    "Career player LIMIT safe-release intent evidence is incomplete");
        }
    }

    private void append(Reservation reservation, long tradeProducerSequence) {
        requireReservation(reservation);
        Event event = new Event(reservation.eventSequence, reservation.intentSequence,
                reservation.kind, reservation.orderId, reservation.side, reservation.submittedPrice,
                reservation.adjustedPrice, reservation.originalQuantity,
                reservation.fillQuantity, reservation.remainingQuantity,
                reservation.dayNumber, reservation.logicalTick,
                reservation.orderBookSequence, reservation.cancellationSource,
                reservation.rejectionCategory, tradeProducerSequence);
        events.add(event);
        reservation.state = ReservationState.PUBLISHED;
        preparedReservations--;
    }

    private void appendIntent(Intent intent, EventKind kind, double adjustedPrice,
            int fillQuantity, int remainingQuantity, String orderId, long orderBookSequence,
            CancellationSource cancelSource,
            StockMarketModel.CareerPlayerLimitOrderRejectionCategory rejectionCategory) {
        Event event = new Event(intent.eventSequence, intent.intentSequence, kind,
                orderId, intent.side, intent.submittedPrice, adjustedPrice, intent.quantity,
                fillQuantity, remainingQuantity, intent.dayNumber, intent.logicalTick,
                orderBookSequence, cancelSource, rejectionCategory, 0L);
        events.add(event);
        intent.state = ReservationState.PUBLISHED;
        preparedReservations--;
    }

    private void requireIntent(Intent intent) {
        if (intent == null || intent.owner != this || !intent.isPreparedByCurrentThread(this)) {
            throw new IllegalStateException("Career player limit intent is not active");
        }
    }

    private void requireReservation(Reservation reservation) {
        if (reservation == null || reservation.owner != this
                || reservation.state != ReservationState.PREPARED) {
            throw new IllegalStateException("Career player limit history reservation is invalid");
        }
    }

}
