package StockMainAction.model.core;

import java.util.ArrayDeque;
import java.util.List;

/** OrderBook-lock-owned bounded journal of committed public market transitions. */
final class PublicMarketActivityJournal {
    static final int MAX_EVENTS = 256;

    enum CommitStatus { COMMITTED, NOT_COMMITTED, UNKNOWN }

    record CommitEvidence(CommitStatus status, Throwable failure) { }

    record Draft(PublicMarketActivityEvent.Kind kind, OrderSide side,
            double price, long quantity) { }

    record CareerOwnerState(List<PublicMarketActivityEvent> events, long latestSequence,
            long droppedEventCount, long lastDroppedTick, long lastRecordedTick,
            long earliestCompleteTick) {
        CareerOwnerState {
            events = List.copyOf(events);
        }
    }

    static final class PreparedEvent {
        private final PublicMarketActivityEvent.Kind kind;
        private final OrderSide side;
        private final double price;
        private final long quantity;
        private final long sequence;
        private final boolean advancesSequence;
        private final boolean valid;
        private long logicalTick = -1;
        private CareerOrderBookPublicActivityHistoryOwner.PreparedAppend careerHistoryAppend;

        private PreparedEvent(PublicMarketActivityEvent.Kind kind, OrderSide side,
                double price, long quantity, long sequence,
                boolean advancesSequence, boolean valid) {
            this.kind = kind;
            this.side = side;
            this.price = price;
            this.quantity = quantity;
            this.sequence = sequence;
            this.advancesSequence = advancesSequence;
            this.valid = valid;
        }

        PublicMarketActivityEvent immutableSnapshot() {
            return new PublicMarketActivityEvent(
                    logicalTick, sequence, kind, side, price, quantity);
        }

        long sequence() { return sequence; }
        PublicMarketActivityEvent.Kind kind() { return kind; }
        CareerOrderBookPublicActivityHistoryOwner.PreparedAppend careerHistoryAppend() {
            return careerHistoryAppend;
        }
        void careerHistoryAppend(
                CareerOrderBookPublicActivityHistoryOwner.PreparedAppend prepared) {
            careerHistoryAppend = prepared;
        }
    }

    private final ArrayDeque<PreparedEvent> events = new ArrayDeque<>(MAX_EVENTS);
    private long latestSequence;
    private long droppedEventCount;
    private long lastDroppedTick = -1;
    private long lastRecordedTick = -1;
    private long earliestCompleteTick;

    PreparedEvent prepare(PublicMarketActivityEvent.Kind kind,
            OrderSide side, double price, long quantity) {
        return prepareBatch(List.of(new Draft(kind, side, price, quantity)))[0];
    }

    PreparedEvent[] prepareBatch(List<Draft> drafts) {
        PreparedEvent[] prepared = new PreparedEvent[drafts.size()];
        long nextSequence = latestSequence;
        for (int i = 0; i < drafts.size(); i++) {
            Draft draft = drafts.get(i);
            if (nextSequence == Long.MAX_VALUE) {
                prepared[i] = new PreparedEvent(null, null, 0, 0, 0, false, false);
                continue;
            }

            long sequence = ++nextSequence;
            boolean valid = draft != null && draft.kind() != null && draft.side() != null
                    && Double.isFinite(draft.price()) && draft.price() > 0.0
                    && draft.quantity() > 0;
            prepared[i] = new PreparedEvent(
                    valid ? draft.kind() : null,
                    valid ? draft.side() : null,
                    valid ? draft.price() : 0,
                    valid ? draft.quantity() : 0,
                    sequence, true, valid);
        }
        return prepared;
    }

    /** Commits an already allocated event without allocating on the market commit path. */
    void commitPrepared(PreparedEvent prepared, long logicalTick) {
        CommitEvidence evidence = commitPreparedWithEvidence(prepared, logicalTick);
        Throwable failure = evidence.failure();
        if (failure instanceof RuntimeException runtimeFailure) throw runtimeFailure;
        if (failure instanceof Error fatal) throw fatal;
    }

    /** Returns commit evidence from the mutation path itself; no retained-deque scan is used. */
    CommitEvidence commitPreparedWithEvidence(PreparedEvent prepared, long logicalTick) {
        try {
            return commitPreparedCore(prepared, logicalTick);
        } catch (RuntimeException | Error failure) {
            return new CommitEvidence(CommitStatus.UNKNOWN, failure);
        }
    }

    private CommitEvidence commitPreparedCore(PreparedEvent prepared, long logicalTick) {
        if (prepared.advancesSequence) {
            if (prepared.sequence <= latestSequence) {
                recordDrop(logicalTick < 0 ? Long.MAX_VALUE : logicalTick);
                return new CommitEvidence(CommitStatus.NOT_COMMITTED, null);
            }
            if (prepared.sequence > latestSequence + 1 && latestSequence != Long.MAX_VALUE) {
                recordDrop(logicalTick < 0 ? Long.MAX_VALUE : logicalTick);
            }
            latestSequence = prepared.sequence;
        }

        if (!prepared.advancesSequence || !prepared.valid || logicalTick < 0
                || (lastRecordedTick >= 0 && logicalTick < lastRecordedTick)) {
            long missingTick = logicalTick < 0 ? Long.MAX_VALUE
                    : (logicalTick < lastRecordedTick ? lastRecordedTick : logicalTick);
            recordDrop(missingTick);
            return new CommitEvidence(CommitStatus.NOT_COMMITTED, null);
        }
        prepared.logicalTick = logicalTick;
        if (events.size() == MAX_EVENTS) {
            recordDrop(events.removeFirst().logicalTick);
        }
        events.addLast(prepared);
        lastRecordedTick = logicalTick;
        return new CommitEvidence(CommitStatus.COMMITTED, null);
    }

    void beginAtTick(long tick) {
        if (tick < 0 || !events.isEmpty() || latestSequence != 0
                || droppedEventCount != 0 || lastRecordedTick >= 0) {
            throw new IllegalStateException("public activity history can only start on a fresh journal");
        }
        earliestCompleteTick = tick;
        lastRecordedTick = tick;
    }

    PublicMarketActivityFrame snapshot() {
        List<PublicMarketActivityEvent> detachedEvents = new java.util.ArrayList<>(events.size());
        for (PreparedEvent event : events) {
            detachedEvents.add(event.immutableSnapshot());
        }
        return new PublicMarketActivityFrame(
                detachedEvents, latestSequence, droppedEventCount, lastDroppedTick,
                earliestCompleteTick);
    }

    long latestSequence() {
        return latestSequence;
    }

    /** The caller must hold the owning OrderBook engine lock. */
    boolean isPristineBeforeCareerOwnerInstall() {
        return events.isEmpty() && latestSequence == 0 && droppedEventCount == 0
                && lastDroppedTick == -1 && lastRecordedTick == -1
                && earliestCompleteTick == 0;
    }

    /** Exact detached Career owner copy; caller must hold the owning OrderBook engine lock. */
    CareerOwnerState captureCareerOwnerState() {
        List<PublicMarketActivityEvent> detachedEvents =
                new java.util.ArrayList<>(events.size());
        for (PreparedEvent event : events) {
            detachedEvents.add(event.immutableSnapshot());
        }
        return new CareerOwnerState(detachedEvents, latestSequence, droppedEventCount,
                lastDroppedTick, lastRecordedTick, earliestCompleteTick);
    }

    /** Hydrates only a fresh detached target from immutable Career owner values. */
    boolean restoreCareerOwnerState(List<PublicMarketActivityEvent> sourceEvents,
            long sourceLatestSequence, long sourceDroppedEventCount,
            long sourceLastDroppedTick, long sourceLastRecordedTick,
            long sourceEarliestCompleteTick) {
        if (sourceEvents == null || sourceEvents.size() > MAX_EVENTS
                || !isFreshForCareerRestore()
                || sourceLatestSequence < 0 || sourceDroppedEventCount < 0
                || sourceLastDroppedTick < -1 || sourceLastRecordedTick < -1
                || sourceEarliestCompleteTick < 0
                || (sourceDroppedEventCount == 0 && sourceLastDroppedTick != -1)
                || (sourceDroppedEventCount > 0 && sourceLastDroppedTick < 0)) {
            return false;
        }

        List<PreparedEvent> preparedEvents = new java.util.ArrayList<>(sourceEvents.size());
        long previousSequence = 0;
        long previousTick = -1;
        for (PublicMarketActivityEvent event : sourceEvents) {
            if (event == null || event.sequence() <= previousSequence
                    || event.sequence() > sourceLatestSequence
                    || event.logicalTick() < previousTick
                    || event.logicalTick() > sourceLastRecordedTick) {
                return false;
            }
            PreparedEvent prepared = new PreparedEvent(event.kind(), event.side(), event.price(),
                    event.quantity(), event.sequence(), true, true);
            prepared.logicalTick = event.logicalTick();
            preparedEvents.add(prepared);
            previousSequence = event.sequence();
            previousTick = event.logicalTick();
        }

        events.addAll(preparedEvents);
        latestSequence = sourceLatestSequence;
        droppedEventCount = sourceDroppedEventCount;
        lastDroppedTick = sourceLastDroppedTick;
        lastRecordedTick = sourceLastRecordedTick;
        earliestCompleteTick = sourceEarliestCompleteTick;
        return matchesCareerOwnerState(sourceEvents, sourceLatestSequence,
                sourceDroppedEventCount, sourceLastDroppedTick, sourceLastRecordedTick,
                sourceEarliestCompleteTick);
    }

    boolean isFreshForCareerRestore() {
        return events.isEmpty() && latestSequence == 0 && droppedEventCount == 0
                && lastDroppedTick == -1 && lastRecordedTick == -1
                && earliestCompleteTick == 0;
    }

    private boolean matchesCareerOwnerState(List<PublicMarketActivityEvent> expectedEvents,
            long expectedLatestSequence, long expectedDroppedEventCount,
            long expectedLastDroppedTick, long expectedLastRecordedTick,
            long expectedEarliestCompleteTick) {
        if (events.size() != expectedEvents.size()
                || latestSequence != expectedLatestSequence
                || droppedEventCount != expectedDroppedEventCount
                || lastDroppedTick != expectedLastDroppedTick
                || lastRecordedTick != expectedLastRecordedTick
                || earliestCompleteTick != expectedEarliestCompleteTick) {
            return false;
        }
        int index = 0;
        for (PreparedEvent event : events) {
            if (!event.immutableSnapshot().equals(expectedEvents.get(index++))) return false;
        }
        return true;
    }

    private void recordDrop(long tick) {
        if (droppedEventCount < Long.MAX_VALUE) droppedEventCount++;
        lastDroppedTick = Math.max(lastDroppedTick, tick < 0 ? Long.MAX_VALUE : tick);
    }

}
