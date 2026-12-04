package StockMainAction.view.formal;

import StockMainAction.application.intelligence.PlayerPublicAttribution;
import StockMainAction.application.intelligence.PlayerPublicDirection;
import StockMainAction.application.intelligence.PlayerPublicTransitionHistoryView;
import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.application.intelligence.PlayerPublicTransitionRecord;
import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Presentation-only interpretation of the simulation-owned public transition
 * journal.
 *
 * <p>This type never evaluates an intelligence engine and never reads a live
 * market model.  It combines the current immutable public projection with
 * immutable journal batches to give the UI three bounded views: CURRENT,
 * RECENT, and HISTORY.</p>
 */
public final class MarketIntelligencePresentationTimeline {
    public static final int CURRENT_LIMIT = 16;
    public static final int RECENT_LIMIT = 6;
    public static final int HISTORY_LIMIT = 20;
    public static final long COALESCING_WINDOW_TICKS = 50L;

    public enum PresentationLifecycle {
        NEW,
        ACTIVE,
        RECENT,
        ARCHIVED
    }

    public enum AcknowledgementState {
        UNREAD,
        ACKNOWLEDGED
    }

    /** Immutable player-facing occurrence; no journal or engine object escapes. */
    public record TimelineItem(
            String presentationId,
            PlayerPublicTransitionLayer sourceLayer,
            String publicType,
            PresentationLifecycle lifecycleState,
            long firstTick,
            long lastTick,
            Long endedTick,
            int occurrenceCount,
            boolean currentlyActive,
            PlayerPublicDirection direction,
            SignalStrength strength,
            PlayerPublicAttribution attribution,
            List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence,
            boolean intermittent,
            AcknowledgementState acknowledgementState,
            boolean startTickKnown) {

        public TimelineItem {
            presentationId = requireText(presentationId, "presentationId");
            sourceLayer = Objects.requireNonNull(sourceLayer, "sourceLayer");
            publicType = requireText(publicType, "publicType");
            lifecycleState = Objects.requireNonNull(lifecycleState, "lifecycleState");
            if (firstTick < -1L || lastTick < -1L) {
                throw new IllegalArgumentException("timeline tick cannot be below -1");
            }
            if (endedTick != null && endedTick < 0L) {
                throw new IllegalArgumentException("endedTick cannot be negative");
            }
            if (occurrenceCount < 1) {
                throw new IllegalArgumentException("occurrenceCount must be positive");
            }
            direction = Objects.requireNonNull(direction, "direction");
            strength = Objects.requireNonNull(strength, "strength");
            attribution = Objects.requireNonNull(attribution, "attribution");
            evidence = evidence == null ? List.of() : List.copyOf(evidence);
            acknowledgementState = Objects.requireNonNull(
                    acknowledgementState, "acknowledgementState");
        }
    }

    /** Immutable snapshot consumed by Swing; all collections are bounded. */
    public record Snapshot(
            long generation,
            long sourceTick,
            List<TimelineItem> current,
            List<TimelineItem> recent,
            List<TimelineItem> history,
            StockMainAction.application.intelligence.PlayerPublicTransitionCursor cursor,
            int unreadCount,
            boolean historyComplete,
            long droppedCount,
            long duplicateIngestionCount,
            long staleGenerationDiscardCount,
            long acknowledgedCount) {

        public Snapshot {
            if (generation < 1L || sourceTick < 0L || unreadCount < 0
                    || droppedCount < 0L || duplicateIngestionCount < 0L
                    || staleGenerationDiscardCount < 0L || acknowledgedCount < 0L) {
                throw new IllegalArgumentException("invalid presentation timeline metadata");
            }
            current = current == null ? List.of() : List.copyOf(current);
            recent = recent == null ? List.of() : List.copyOf(recent);
            history = history == null ? List.of() : List.copyOf(history);
            cursor = Objects.requireNonNull(cursor, "cursor");
            if (cursor.generation() != generation) {
                throw new IllegalArgumentException("timeline cursor generation mismatch");
            }
        }

        public int occurrenceCount() {
            return current.size() + recent.size() + history.size();
        }
    }

    private record OccurrencePayload(
            String baseKey,
            String coalescingKey,
            PlayerPublicTransitionLayer layer,
            String publicType,
            long firstTick,
            boolean startTickKnown,
            PlayerPublicDirection direction,
            SignalStrength strength,
            PlayerPublicAttribution attribution,
            List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence) {

        private OccurrencePayload {
            evidence = evidence == null ? List.of() : List.copyOf(evidence);
        }
    }

    private static final class MutableItem {
        private final String presentationId;
        private final String baseKey;
        private String coalescingKey;
        private PlayerPublicTransitionLayer layer;
        private String publicType;
        private long firstTick;
        private boolean startTickKnown;
        private long lastTick;
        private Long endedTick;
        private int occurrenceCount;
        private boolean active;
        private PlayerPublicDirection direction;
        private SignalStrength strength;
        private PlayerPublicAttribution attribution;
        private List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence;
        private boolean intermittent;
        private boolean unread;

        private MutableItem(String presentationId, OccurrencePayload payload, long observedTick,
                boolean active) {
            this.presentationId = presentationId;
            this.baseKey = payload.baseKey();
            this.coalescingKey = payload.coalescingKey();
            this.layer = payload.layer();
            this.publicType = payload.publicType();
            this.firstTick = payload.firstTick();
            this.startTickKnown = payload.startTickKnown();
            this.lastTick = observedTick;
            this.occurrenceCount = 1;
            this.active = active;
            this.direction = payload.direction();
            this.strength = payload.strength();
            this.attribution = payload.attribution();
            this.evidence = payload.evidence();
        }

        private void update(OccurrencePayload payload, long observedTick) {
            this.coalescingKey = payload.coalescingKey();
            this.layer = payload.layer();
            this.publicType = payload.publicType();
            if (!startTickKnown && payload.startTickKnown()) {
                this.firstTick = payload.firstTick();
                this.startTickKnown = true;
            }
            this.lastTick = Math.max(lastTick, observedTick);
            this.direction = payload.direction();
            this.strength = payload.strength();
            this.attribution = payload.attribution();
            this.evidence = payload.evidence();
        }

        private void updateCurrentProjection(OccurrencePayload payload, long observedTick) {
            // The journal owns occurrence identity.  A current projection may
            // use a newer evidence sample or be delivered after a retained
            // journal batch; it must not rewrite the key used for coalescing
            // future journal transitions.
            if (startTickKnown) {
                // A retained journal occurrence already carries the public
                // transition payload.  Keeping it stable makes a final
                // presentation fingerprint independent of whether the same
                // ticks arrived one-by-one or as a fast-forward batch.
                this.lastTick = Math.max(lastTick, observedTick);
                return;
            }
            this.layer = payload.layer();
            this.publicType = payload.publicType();
            if (!startTickKnown && payload.startTickKnown()) {
                this.firstTick = payload.firstTick();
                this.startTickKnown = true;
            }
            this.lastTick = Math.max(lastTick, observedTick);
            this.direction = payload.direction();
            this.strength = payload.strength();
            this.attribution = payload.attribution();
            this.evidence = payload.evidence();
        }

        private void reactivate(OccurrencePayload payload, long observedTick) {
            occurrenceCount++;
            intermittent = true;
            endedTick = null;
            active = true;
            update(payload, observedTick);
        }

        private void end(long tick) {
            lastTick = Math.max(lastTick, tick);
            endedTick = tick;
            active = false;
        }
    }

    private final List<MutableItem> items = new ArrayList<>();
    private final Map<String, MutableItem> activeByBaseKey = new HashMap<>();
    private long generation = 1L;
    private long sourceTick;
    private StockMainAction.application.intelligence.PlayerPublicTransitionCursor cursor =
            StockMainAction.application.intelligence.PlayerPublicTransitionCursor.atStart(1L);
    private boolean historyComplete = true;
    private long droppedCount;
    private long duplicateIngestionCount;
    private long staleGenerationDiscardCount;
    private long acknowledgedCount;
    private long unreadCount;
    private long nextPresentationSequence;
    private boolean tabSelected;

    /** Binds a clean presentation state to one runtime generation. */
    public synchronized Snapshot resetForGeneration(long nextGeneration) {
        if (nextGeneration < 1L) {
            throw new IllegalArgumentException("generation must be positive");
        }
        generation = nextGeneration;
        sourceTick = 0L;
        cursor = StockMainAction.application.intelligence.PlayerPublicTransitionCursor
                .atStart(nextGeneration);
        items.clear();
        activeByBaseKey.clear();
        historyComplete = true;
        droppedCount = 0L;
        duplicateIngestionCount = 0L;
        staleGenerationDiscardCount = 0L;
        acknowledgedCount = 0L;
        unreadCount = 0L;
        nextPresentationSequence = 0L;
        return snapshot();
    }

    /** Clears presentation state while retaining a valid initial generation. */
    public synchronized Snapshot clear() {
        return resetForGeneration(1L);
    }

    /** Returns the cursor to send with the next read-only workspace query. */
    public synchronized StockMainAction.application.intelligence.PlayerPublicTransitionCursor cursor() {
        return cursor;
    }

    /** Returns the latest immutable presentation snapshot. */
    public synchronized Snapshot snapshot() {
        List<MutableItem> active = items.stream()
                .filter(item -> item.active)
                .sorted(Comparator.comparing((MutableItem item) -> item.layer.ordinal())
                        .thenComparing(item -> item.publicType))
                .limit(CURRENT_LIMIT)
                .toList();
        List<MutableItem> ended = items.stream()
                .filter(item -> !item.active && item.endedTick != null)
                .sorted(Comparator.comparingLong(
                        (MutableItem item) -> item.endedTick).reversed()
                        .thenComparing(item -> item.presentationId))
                .toList();
        List<MutableItem> recent = ended.stream().limit(RECENT_LIMIT).toList();
        List<MutableItem> history = ended.stream().skip(RECENT_LIMIT).limit(HISTORY_LIMIT).toList();
        return new Snapshot(generation, sourceTick,
                active.stream().map(item -> immutable(item, PresentationLifecycle.ACTIVE)).toList(),
                recent.stream().map(item -> immutable(item, PresentationLifecycle.RECENT)).toList(),
                history.stream().map(item -> immutable(item, PresentationLifecycle.ARCHIVED)).toList(),
                cursor, (int) Math.min(Integer.MAX_VALUE, unreadCount), historyComplete,
                droppedCount, duplicateIngestionCount, staleGenerationDiscardCount,
                acknowledgedCount);
    }

    /** Acknowledges the current visible batch without changing journal/current state. */
    public synchronized Snapshot acknowledge() {
        acknowledgeInternal();
        tabSelected = true;
        return snapshot();
    }

    /** Applies the deterministic tab-selection acknowledgement policy. */
    public synchronized Snapshot setTabSelected(boolean selected) {
        tabSelected = selected;
        if (selected) acknowledgeInternal();
        return snapshot();
    }

    /**
     * Ingests one immutable journal response.  The current projection is always
     * reconciled separately, so a dropped activation cannot hide an active
     * condition and a retained transition cannot make an expired condition
     * appear active.
     */
    public synchronized Snapshot ingest(
            long expectedGeneration,
            PublicMarketIntelligenceView market,
            ParticipantActivityView activities,
            PlayerPublicTransitionHistoryView history,
            boolean marketIntelligenceTabSelected) {
        Objects.requireNonNull(market, "market");
        Objects.requireNonNull(activities, "activities");
        Objects.requireNonNull(history, "history");
        if (expectedGeneration < 1L) {
            throw new IllegalArgumentException("expectedGeneration must be positive");
        }
        if (market.sourceTick() != activities.sourceTick()) {
            throw new IllegalArgumentException("public projections must share sourceTick");
        }
        if (expectedGeneration < generation || history.generation() < generation) {
            staleGenerationDiscardCount++;
            return snapshot();
        }
        if (expectedGeneration > generation) resetForGeneration(expectedGeneration);
        if (history.generation() != generation) {
            staleGenerationDiscardCount++;
            return snapshot();
        }
        if (market.sourceTick() < sourceTick) {
            staleGenerationDiscardCount++;
            return snapshot();
        }
        tabSelected = marketIntelligenceTabSelected;
        if (!history.historyCompleteSinceCursor()) historyComplete = false;
        droppedCount = Math.max(droppedCount, history.droppedCount());

        long previousSequence = cursor.lastSeenSequence();
        List<PlayerPublicTransitionRecord> records = history.records().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingLong(PlayerPublicTransitionRecord::sequence))
                .toList();
        for (PlayerPublicTransitionRecord record : records) {
            if (record.generation() != generation) {
                staleGenerationDiscardCount++;
                continue;
            }
            if (record.sequence() <= previousSequence) continue;
            applyRecord(record);
            previousSequence = record.sequence();
        }
        if (history.nextCursor().generation() == generation
                && history.nextCursor().lastSeenSequence() >= cursor.lastSeenSequence()) {
            cursor = history.nextCursor();
        } else if (previousSequence > cursor.lastSeenSequence()) {
            cursor = new StockMainAction.application.intelligence.PlayerPublicTransitionCursor(
                    generation, previousSequence);
        }
        sourceTick = market.sourceTick();
        reconcileCurrent(market, activities);
        trimPresentationState();
        if (tabSelected) acknowledgeInternal();
        return snapshot();
    }

    private void applyRecord(PlayerPublicTransitionRecord record) {
        OccurrencePayload payload = payload(record);
        switch (record.transitionKind()) {
            case ACTIVATED, REACTIVATED -> activate(payload, record.observedTick());
            case CHANGED -> changed(payload, record.observedTick());
            case EXPIRED -> expire(payload, record.observedTick());
        }
    }

    private void activate(OccurrencePayload payload, long observedTick) {
        MutableItem active = activeByBaseKey.get(payload.baseKey());
        if (active != null) {
            if (active.coalescingKey.equals(payload.coalescingKey())) {
                boolean wasUnknown = !active.startTickKnown;
                active.update(payload, observedTick);
                if (wasUnknown) markUnread(active);
                return;
            }
            active.end(observedTick);
            activeByBaseKey.remove(payload.baseKey(), active);
        }
        MutableItem previous = findCoalescibleEnded(payload, observedTick);
        if (previous != null) {
            previous.reactivate(payload, observedTick);
            activeByBaseKey.put(payload.baseKey(), previous);
            markUnread(previous);
            return;
        }
        MutableItem created = createItem(payload, observedTick, true);
        activeByBaseKey.put(payload.baseKey(), created);
        markUnread(created);
    }

    private void changed(OccurrencePayload payload, long observedTick) {
        MutableItem active = activeByBaseKey.get(payload.baseKey());
        if (active != null && active.coalescingKey.equals(payload.coalescingKey())) {
            active.update(payload, observedTick);
            return;
        }
        if (active != null) {
            active.end(observedTick);
            activeByBaseKey.remove(payload.baseKey(), active);
        }
        MutableItem created = createItem(payload, observedTick, true);
        activeByBaseKey.put(payload.baseKey(), created);
        markUnread(created);
    }

    private void expire(OccurrencePayload payload, long observedTick) {
        MutableItem active = activeByBaseKey.get(payload.baseKey());
        if (active == null) return;
        if (!active.coalescingKey.equals(payload.coalescingKey())
                && !sameSemanticState(active, payload)) return;
        active.end(observedTick);
        activeByBaseKey.remove(payload.baseKey(), active);
    }

    private MutableItem createItem(OccurrencePayload payload, long observedTick, boolean active) {
        MutableItem item = new MutableItem(
                generation + ":occurrence:" + (++nextPresentationSequence),
                payload, observedTick, active);
        items.add(item);
        return item;
    }

    private MutableItem findCoalescibleEnded(OccurrencePayload payload, long observedTick) {
        return items.stream()
                .filter(item -> !item.active && item.endedTick != null)
                .filter(item -> item.baseKey.equals(payload.baseKey()))
                .filter(item -> item.coalescingKey.equals(payload.coalescingKey()))
                .filter(item -> observedTick >= item.endedTick
                        && observedTick - item.endedTick <= COALESCING_WINDOW_TICKS)
                .max(Comparator.comparingLong(item -> item.endedTick))
                .orElse(null);
    }

    private void reconcileCurrent(
            PublicMarketIntelligenceView market, ParticipantActivityView activities) {
        List<OccurrencePayload> current = new ArrayList<>();
        for (MarketSignal signal : market.currentSignals()) {
            if (signal.freshness() == SignalFreshness.EXPIRED) continue;
            current.add(payload(signal));
        }
        for (ParticipantActivitySignal signal : activities.currentActivities()) {
            if (signal.freshness() == SignalFreshness.EXPIRED) continue;
            current.add(payload(signal));
        }
        Set<String> currentBases = current.stream()
                .map(OccurrencePayload::baseKey).collect(Collectors.toCollection(HashSet::new));
        for (OccurrencePayload payload : current) {
            MutableItem active = activeByBaseKey.get(payload.baseKey());
            if (active == null) {
                MutableItem ended = findCoalescibleEnded(payload, sourceTick);
                if (ended != null) {
                    ended.active = true;
                    ended.endedTick = null;
                    ended.update(payload, sourceTick);
                    active = ended;
                } else {
                    // A current projection can outlive the bounded journal
                    // suffix.  Its existence is authoritative, but its
                    // original activation tick is not known to this
                    // presentation layer in that case.
                    active = createItem(unknownStart(payload), sourceTick, true);
                }
                activeByBaseKey.put(payload.baseKey(), active);
            } else {
                active.updateCurrentProjection(payload, sourceTick);
            }
        }
        for (MutableItem active : new ArrayList<>(activeByBaseKey.values())) {
            if (!currentBases.contains(active.baseKey)) {
                active.end(sourceTick);
                activeByBaseKey.remove(active.baseKey, active);
            }
        }
    }

    private void trimPresentationState() {
        List<MutableItem> ended = items.stream()
                .filter(item -> !item.active)
                .sorted(Comparator.comparingLong(
                        (MutableItem item) -> item.endedTick == null ? -1L : item.endedTick)
                        .reversed()
                        .thenComparing(item -> item.presentationId))
                .toList();
        Set<MutableItem> retainedEnded = new HashSet<>(ended.stream()
                .limit(RECENT_LIMIT + HISTORY_LIMIT).toList());
        items.removeIf(item -> !item.active && !retainedEnded.contains(item));
        for (MutableItem item : new ArrayList<>(items)) {
            if (item.active) activeByBaseKey.put(item.baseKey, item);
        }
    }

    private void markUnread(MutableItem item) {
        if (tabSelected) return;
        item.unread = true;
        unreadCount++;
    }

    private void acknowledgeInternal() {
        if (unreadCount == 0L) return;
        for (MutableItem item : items) {
            if (item.unread) {
                item.unread = false;
                acknowledgedCount++;
            }
        }
        unreadCount = 0L;
    }

    private static TimelineItem immutable(MutableItem item, PresentationLifecycle lifecycle) {
        return new TimelineItem(item.presentationId, item.layer, item.publicType, lifecycle,
                item.firstTick, item.lastTick, item.endedTick, item.occurrenceCount,
                item.active, item.direction, item.strength, item.attribution, item.evidence,
                item.intermittent,
                item.unread ? AcknowledgementState.UNREAD : AcknowledgementState.ACKNOWLEDGED,
                item.startTickKnown);
    }

    private static OccurrencePayload payload(PlayerPublicTransitionRecord record) {
        String baseKey = baseKey(record.layer(), record.publicType());
        return new OccurrencePayload(baseKey,
                coalescingKey(record.layer(), record.publicType(), record.direction(),
                        record.attribution(), record.evidence()),
                record.layer(), record.publicType(), record.startTick(), true,
                record.direction(), record.strength(), record.attribution(), record.evidence());
    }

    private static OccurrencePayload payload(MarketSignal signal) {
        List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence = List.of(
                new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                        signal.explanationKey().name(), signal.condition().name()));
        PlayerPublicTransitionLayer layer = PlayerPublicTransitionLayer.L1_MARKET_SIGNAL;
        String type = signal.type().name();
        PlayerPublicDirection direction = direction(signal.bias());
        return new OccurrencePayload(baseKey(layer, type),
                coalescingKey(layer, type, direction, PlayerPublicAttribution.NOT_APPLICABLE,
                        evidence), layer, type, signal.observedTick(), true, direction,
                signal.strength(), PlayerPublicAttribution.NOT_APPLICABLE, evidence);
    }

    private static OccurrencePayload payload(ParticipantActivitySignal signal) {
        List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence = signal.evidenceRefs()
                .stream()
                .map(ref -> new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                        ref.signalType().name(), ref.condition().name()))
                .toList();
        PlayerPublicTransitionLayer layer = PlayerPublicTransitionLayer.L2_PARTICIPANT_ACTIVITY;
        String type = signal.activityType().name();
        PlayerPublicDirection direction = direction(signal.bias());
        return new OccurrencePayload(baseKey(layer, type),
                coalescingKey(layer, type, direction,
                        attribution(signal.attributionLevel()), evidence), layer, type,
                signal.firstObservedTick(), true, direction, signal.strength(),
                attribution(signal.attributionLevel()), evidence);
    }

    private static OccurrencePayload unknownStart(OccurrencePayload payload) {
        return new OccurrencePayload(payload.baseKey(), payload.coalescingKey(),
                payload.layer(), payload.publicType(), -1L, false, payload.direction(),
                payload.strength(), payload.attribution(), payload.evidence());
    }

    private static boolean sameSemanticState(MutableItem item, OccurrencePayload payload) {
        return item.baseKey.equals(payload.baseKey())
                && item.direction == payload.direction()
                && item.attribution == payload.attribution();
    }

    private static String baseKey(PlayerPublicTransitionLayer layer, String type) {
        return layer.name() + "|" + type;
    }

    private static String coalescingKey(
            PlayerPublicTransitionLayer layer,
            String type,
            PlayerPublicDirection direction,
            PlayerPublicAttribution attribution,
            List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence) {
        String evidenceKey = evidence == null ? ""
                : evidence.stream().map(PlayerPublicTransitionRecord.PlayerPublicEvidence::key)
                        .sorted().distinct().collect(Collectors.joining(","));
        return baseKey(layer, type) + "|" + direction.name() + "|"
                + attribution.name() + "|" + evidenceKey;
    }

    private static PlayerPublicDirection direction(MarketSignalBias bias) {
        return switch (bias) {
            case UP -> PlayerPublicDirection.UP;
            case DOWN -> PlayerPublicDirection.DOWN;
            case BUY_PRESSURE -> PlayerPublicDirection.BUY_PRESSURE;
            case SELL_PRESSURE -> PlayerPublicDirection.SELL_PRESSURE;
            case BALANCED -> PlayerPublicDirection.BALANCED;
            case NEUTRAL -> PlayerPublicDirection.NEUTRAL;
            case UNKNOWN -> PlayerPublicDirection.UNKNOWN;
        };
    }

    private static PlayerPublicDirection direction(ParticipantActivityBias bias) {
        return switch (bias) {
            case BUY_SIDE -> PlayerPublicDirection.BUY_SIDE;
            case SELL_SIDE -> PlayerPublicDirection.SELL_SIDE;
            case TWO_SIDED -> PlayerPublicDirection.TWO_SIDED;
            case MIXED -> PlayerPublicDirection.MIXED;
            case NEUTRAL -> PlayerPublicDirection.NEUTRAL;
            case UNKNOWN -> PlayerPublicDirection.UNKNOWN;
        };
    }

    private static PlayerPublicAttribution attribution(
            StockMainAction.model.intelligence.activity.ParticipantAttributionLevel level) {
        return switch (level) {
            case UNKNOWN -> PlayerPublicAttribution.UNKNOWN;
            case PARTIAL -> PlayerPublicAttribution.PARTIAL;
            case IDENTIFIED -> PlayerPublicAttribution.IDENTIFIED;
        };
    }

    private static String requireText(String value, String name) {
        String normalized = Objects.requireNonNull(value, name).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(name + " must not be blank");
        return normalized;
    }
}
