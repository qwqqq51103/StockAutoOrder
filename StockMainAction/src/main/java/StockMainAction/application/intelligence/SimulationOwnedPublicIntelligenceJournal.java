package StockMainAction.application.intelligence;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.CareerPublicIntelligenceCaptureIdentity;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.CareerPublicIntelligenceTickInputHistorySnapshot;
import StockMainAction.model.intelligence.BoundedMarketSignalState;
import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.PublicMarketSignalEngine;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.BoundedParticipantActivityState;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityEngine;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.model.game.CareerId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Single simulation-owned producer of player-public L1/L2 intelligence.
 *
 * <p>The owner is called once after an authoritative simulation tick has
 * completed.  Query methods only return immutable detached projections and
 * never invoke an engine, advance state, or capture market facts.</p>
 */
public final class SimulationOwnedPublicIntelligenceJournal {
    /** Immutable, read-only copy of the restored provider's terminal public-fact cache. */
    public record FactProviderCachePreview(long cachedTick,
            PublicMarketFactFrame cachedFrame,
            PublicMarketFactProvider.QuoteSourceSnapshot cachedQuoteSourceSnapshot,
            int cachedRawLastTradeVolume) {
        public FactProviderCachePreview {
            if (cachedTick < -1L || cachedRawLastTradeVolume < 0
                    || (cachedFrame == null && cachedTick != -1L)
                    || (cachedFrame != null && cachedFrame.tick() != cachedTick)) {
                throw new IllegalArgumentException("detached fact-provider cache preview is invalid");
            }
        }
    }

    /** Immutable read-only projection used only while validating a detached restore candidate. */
    public record DetachedCareerInferencePreview(boolean committedSourcePresent,
            boolean inferenceFrameConfirmed, long generation, String symbol,
            long lastProducedSimulationTick, PublicMarketIntelligenceView marketView,
            ParticipantActivityView activityView, long nextSequence,
            long sourceConfirmedHighWater, long droppedCount, long archiveHighWater,
            long lastCompletedPassTick,
            CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome lastPassOutcome,
            long lastPreparationStamp, long activePassStamp,
            boolean failureAuthorityOutstanding, boolean candidatePending,
            long pendingCandidateSequence, long pendingCandidatePassStamp,
            List<PlayerPublicTransitionRecord> targetResearchEvidenceTransitions,
            FactProviderCachePreview factProviderCache) {
        public DetachedCareerInferencePreview(boolean committedSourcePresent,
                boolean inferenceFrameConfirmed, long generation, String symbol,
                long lastProducedSimulationTick, PublicMarketIntelligenceView marketView,
                ParticipantActivityView activityView, long nextSequence,
                long sourceConfirmedHighWater, long droppedCount, long archiveHighWater,
                long lastCompletedPassTick,
                CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome lastPassOutcome,
                long lastPreparationStamp, long activePassStamp,
                boolean failureAuthorityOutstanding, boolean candidatePending,
                long pendingCandidateSequence, long pendingCandidatePassStamp,
                List<PlayerPublicTransitionRecord> targetResearchEvidenceTransitions) {
            this(committedSourcePresent, inferenceFrameConfirmed, generation, symbol,
                    lastProducedSimulationTick, marketView, activityView, nextSequence,
                    sourceConfirmedHighWater, droppedCount, archiveHighWater,
                    lastCompletedPassTick, lastPassOutcome, lastPreparationStamp,
                    activePassStamp, failureAuthorityOutstanding, candidatePending,
                    pendingCandidateSequence, pendingCandidatePassStamp,
                    targetResearchEvidenceTransitions,
                    new FactProviderCachePreview(-1L, null, null, 0));
        }

        public DetachedCareerInferencePreview {
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            Objects.requireNonNull(marketView, "marketView");
            Objects.requireNonNull(activityView, "activityView");
            Objects.requireNonNull(lastPassOutcome, "lastPassOutcome");
            Objects.requireNonNull(factProviderCache, "factProviderCache");
            targetResearchEvidenceTransitions = List.copyOf(Objects.requireNonNull(
                    targetResearchEvidenceTransitions, "targetResearchEvidenceTransitions"));
            Set<Long> evidenceSequences = new HashSet<>();
            for (PlayerPublicTransitionRecord record : targetResearchEvidenceTransitions) {
                if (record.generation() != generation
                        || !evidenceSequences.add(record.sequence())) {
                    throw new IllegalArgumentException(
                            "detached research archive preview is invalid");
                }
            }
            if (generation <= 0 || symbol.isEmpty() || lastProducedSimulationTick < 0
                    || nextSequence < 0 || sourceConfirmedHighWater < 0 || droppedCount < 0
                    || archiveHighWater < 0 || lastCompletedPassTick < -1
                    || lastPreparationStamp < 0 || activePassStamp < 0
                    || pendingCandidateSequence < 0 || pendingCandidatePassStamp < 0) {
                throw new IllegalArgumentException(
                        "detached public-intelligence preview is invalid");
            }
        }
    }

    /** Immutable-by-convention state published only after the Career archive append succeeds. */
    private static final class CareerCommittedSourceState {
        private final ArrayDeque<PlayerPublicTransitionRecord> transitions;
        private final EnumMap<PlayerPublicTransitionKind, Long> l1TransitionCounts;
        private final EnumMap<PlayerPublicTransitionKind, Long> l2TransitionCounts;
        private final long nextSequence;
        private final long sourceConfirmedHighWater;
        private final long droppedCount;

        private CareerCommittedSourceState(
                ArrayDeque<PlayerPublicTransitionRecord> transitions,
                EnumMap<PlayerPublicTransitionKind, Long> l1TransitionCounts,
                EnumMap<PlayerPublicTransitionKind, Long> l2TransitionCounts,
                long nextSequence, long sourceConfirmedHighWater, long droppedCount) {
            this.transitions = transitions;
            this.l1TransitionCounts = l1TransitionCounts;
            this.l2TransitionCounts = l2TransitionCounts;
            this.nextSequence = nextSequence;
            this.sourceConfirmedHighWater = sourceConfirmedHighWater;
            this.droppedCount = droppedCount;
        }
    }

    /** Detached raw fields owned by this root journal; signed counters are not normalized. */
    public record CareerOwnerState(long generation, String symbol,
            SimulationPublicIntelligenceRetentionPolicy retentionPolicy,
            long lastProducedSimulationTick, long nextSequence, long sourceConfirmedHighWater,
            long droppedCount,
            long l1EvaluationCount, long l2EvaluationCount, long productionPassCount,
            Map<PlayerPublicTransitionKind, Long> l1TransitionCounts,
            Map<PlayerPublicTransitionKind, Long> l2TransitionCounts,
            Set<StockMainAction.model.intelligence.MarketSignalType> seenL1Types,
            Set<ParticipantActivityType> seenL2Types,
            List<PlayerPublicTransitionRecord> transitions,
            PublicMarketIntelligenceView currentMarketView,
            ParticipantActivityView currentActivityView,
            Map<StockMainAction.model.intelligence.MarketSignalType, MarketSignal> lastL1Current,
            Map<ParticipantActivityType, ParticipantActivitySignal> lastL2Current) {
        public CareerOwnerState {
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            Objects.requireNonNull(retentionPolicy, "retentionPolicy");
            if (generation < 1L || lastProducedSimulationTick < 0L
                    || nextSequence < 0L || sourceConfirmedHighWater < 0L
                    || sourceConfirmedHighWater > nextSequence || droppedCount < 0L) {
                throw new IllegalArgumentException("Career public-intelligence journal state is invalid");
            }
            l1TransitionCounts = immutableEnumMap(PlayerPublicTransitionKind.class,
                    l1TransitionCounts);
            l2TransitionCounts = immutableEnumMap(PlayerPublicTransitionKind.class,
                    l2TransitionCounts);
            seenL1Types = immutableEnumSet(
                    StockMainAction.model.intelligence.MarketSignalType.class, seenL1Types);
            seenL2Types = immutableEnumSet(ParticipantActivityType.class, seenL2Types);
            transitions = List.copyOf(Objects.requireNonNull(transitions, "transitions"));
            Objects.requireNonNull(currentMarketView, "currentMarketView");
            Objects.requireNonNull(currentActivityView, "currentActivityView");
            lastL1Current = immutableEnumMap(
                    StockMainAction.model.intelligence.MarketSignalType.class, lastL1Current);
            lastL2Current = immutableEnumMap(ParticipantActivityType.class, lastL2Current);
        }

        private static <E extends Enum<E>, V> Map<E, V> immutableEnumMap(
                Class<E> enumType, Map<E, V> values) {
            EnumMap<E, V> copy = new EnumMap<>(Objects.requireNonNull(enumType, "enumType"));
            copy.putAll(Objects.requireNonNull(values, "values"));
            return Collections.unmodifiableMap(copy);
        }

        private static <E extends Enum<E>> Set<E> immutableEnumSet(
                Class<E> enumType, Set<E> values) {
            EnumSet<E> copy = EnumSet.noneOf(Objects.requireNonNull(enumType, "enumType"));
            copy.addAll(Objects.requireNonNull(values, "values"));
            return Collections.unmodifiableSet(copy);
        }
    }

    private final long generation;
    private final long coverageStartTick;
    private final SimulationPublicIntelligenceRetentionPolicy retentionPolicy;
    private PublicMarketFactProvider factProvider;
    private final PublicMarketSignalEngine l1Engine;
    private BoundedMarketSignalState l1State;
    private final ParticipantActivityEngine l2Engine;
    private BoundedParticipantActivityState l2State;
    private final CareerPublicIntelligenceTransitionArchive transitionArchive;
    private CareerPublicIntelligenceTransitionArchive.Reservation activeCareerHistoryReservation;
    private long activeCareerHistoryPreparationStamp;
    private PlayerPublicTransitionRecord stagedCareerCandidate;
    private CareerCommittedSourceState stagedCareerSourceState;
    private CareerCommittedSourceState careerCommittedSourceState;
    private long pendingCareerCandidateSequence;
    private long pendingCareerCandidatePassStamp;
    private long sourceConfirmedHighWater;
    private final ArrayDeque<PlayerPublicTransitionRecord> transitions = new ArrayDeque<>();
    private final EnumSet<StockMainAction.model.intelligence.MarketSignalType> seenL1Types =
            EnumSet.noneOf(StockMainAction.model.intelligence.MarketSignalType.class);
    private final EnumSet<ParticipantActivityType> seenL2Types =
            EnumSet.noneOf(ParticipantActivityType.class);
    private final EnumMap<PlayerPublicTransitionKind, Long> l1TransitionCounts =
            new EnumMap<>(PlayerPublicTransitionKind.class);
    private final EnumMap<PlayerPublicTransitionKind, Long> l2TransitionCounts =
            new EnumMap<>(PlayerPublicTransitionKind.class);

    private final String symbol;
    private long lastProducedSimulationTick;
    private long nextSequence;
    private long droppedCount;
    private long l1EvaluationCount;
    private long l2EvaluationCount;
    private long journalProductionPassCount;
    private PublicMarketIntelligenceView currentMarketView;
    private ParticipantActivityView currentActivityView;
    private EnumMap<StockMainAction.model.intelligence.MarketSignalType, MarketSignal> lastL1Current;
    private EnumMap<ParticipantActivityType, ParticipantActivitySignal> lastL2Current;

    public SimulationOwnedPublicIntelligenceJournal(
            long generation, long initialTick, String symbol) {
        this(generation, initialTick, symbol,
                SimulationPublicIntelligenceRetentionPolicy.defaults());
    }

    public SimulationOwnedPublicIntelligenceJournal(
            long generation,
            long initialTick,
            String symbol,
            SimulationPublicIntelligenceRetentionPolicy retentionPolicy) {
        if (generation < 1 || initialTick < 0) {
            throw new IllegalArgumentException("invalid journal generation/tick");
        }
        this.generation = generation;
        this.coverageStartTick = initialTick;
        this.symbol = Objects.requireNonNull(symbol, "symbol").strip();
        this.retentionPolicy = Objects.requireNonNull(retentionPolicy, "retentionPolicy");
        this.factProvider = new PublicMarketFactProvider();
        this.l1Engine = new PublicMarketSignalEngine();
        this.l1State = new BoundedMarketSignalState();
        this.l2Engine = new ParticipantActivityEngine();
        this.l2State = new BoundedParticipantActivityState();
        this.transitionArchive = new CareerPublicIntelligenceTransitionArchive(generation);
        this.lastProducedSimulationTick = initialTick;
        this.currentMarketView = emptyMarketView(initialTick, this.symbol);
        this.currentActivityView = emptyActivityView(initialTick);
        this.lastL1Current = new EnumMap<>(StockMainAction.model.intelligence.MarketSignalType.class);
        this.lastL2Current = new EnumMap<>(ParticipantActivityType.class);
        for (PlayerPublicTransitionKind kind : PlayerPublicTransitionKind.values()) {
            l1TransitionCounts.put(kind, 0L);
            l2TransitionCounts.put(kind, 0L);
        }
    }

    /** Produces one public intelligence pass for one completed simulation tick. */
    public synchronized void produce(StockMarketModel model) {
        Objects.requireNonNull(model, "model");
        producePass(model, null);
    }

    private void producePass(StockMarketModel model,
            GameSessionRuntime.CareerPublicIntelligenceTickInputPassPermit tickInputPermit) {
        if (careerCommittedSourceState != null && tickInputPermit == null) {
            throw new IllegalStateException(
                    "trusted Career production requires the tick-input history authority");
        }
        if (careerCommittedSourceState != null && activeCareerHistoryReservation == null) {
            throw new IllegalStateException(
                    "Career public intelligence production requires the trusted root");
        }
        long tick = model.getTimeStep();
        if (tick < lastProducedSimulationTick) {
            throw new IllegalStateException("public intelligence tick moved backwards");
        }
        if (tick == lastProducedSimulationTick) return;

        PublicMarketFactProvider.CareerCaptureResult careerCaptured =
                factProvider.captureForCareer(model, tickInputPermit == null ? null : () ->
                        tickInputPermit.captureCareerCurrentQuoteDepthSource(model, this));
        PublicMarketFactProvider.CaptureResult captured = careerCaptured.capture();
        PublicMarketFactFrame frame = captured.frame();
        if (tickInputPermit != null) {
            var receipts = tickInputPermit.recordPublicMarketFactInput(model, this, frame,
                    careerCaptured.stockSnapshot(), careerCaptured.rawLastTradeVolume(),
                    captured.currentDepthSource(), captured.priorDepthSources());
            factProvider.bindCachedDepthReceipts(frame, receipts.current(), receipts.prior().stream()
                    .map(CareerPublicIntelligenceTickInputHistorySnapshot.PriorDepthSourceReceipt
                            ::sourceReceipt)
                    .toList());
        }
        PublicMarketSignalEngine.Evaluation l1Evaluation = l1Engine.evaluate(frame);
        l1State.apply(l1Evaluation);
        PublicMarketIntelligenceView l1View = l1State.view(
                tick, frame.symbol(), l1Evaluation.insufficientDataSignals(),
                l1Evaluation.deferredSignals());
        appendL1Transitions(tick, l1View);

        ParticipantActivityEngine.Evaluation l2Evaluation = l2Engine.evaluate(l1View);
        l2State.apply(l2Evaluation);
        ParticipantActivityView l2View = l2State.view(
                tick, l2Evaluation.insufficientEvidence(), l2Evaluation.deferredTypes());
        appendL2Transitions(tick, l2View);

        currentMarketView = l1View;
        currentActivityView = l2View;
        lastL1Current = l1Current(l1View);
        lastL2Current = l2Current(l2View);
        lastProducedSimulationTick = tick;
        l1EvaluationCount++;
        l2EvaluationCount++;
        journalProductionPassCount++;
    }

    /** Reserve archive capacity for one trusted Career tick before model mutation. */
    public synchronized long prepareCareerHistoryFromRoot(StockMarketModel model,
            GameSessionRuntime.CareerHistoryPreparationPermit permit) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(permit, "permit");
        long preparationStamp = permit.consumeForJournal(model, this);
        if (!model.isCareerSession() || !model.isCareerInformationRestricted()
                || model.getTimeStep() < 0 || activeCareerHistoryReservation != null
                || activeCareerHistoryPreparationStamp != 0L
                || pendingCareerCandidateSequence != 0L
                || stagedCareerCandidate != null || stagedCareerSourceState != null
                || committedSourceConfirmedHighWater() != committedNextSequence()) {
            throw new IllegalStateException("Career public intelligence preparation is unavailable");
        }
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                transitionArchive.reserveEligibleTick(committedNextSequence(), model.getTimeStep(),
                        preparationStamp);
        activeCareerHistoryReservation = reservation;
        activeCareerHistoryPreparationStamp = preparationStamp;
        return committedNextSequence();
    }

    /** Cleanly cancel an unconsumed archive reservation after a confirmed no-op. */
    public synchronized boolean cancelCareerHistoryPreparationFromRoot(StockMarketModel model,
            GameSessionRuntime.CareerHistoryCancellationPermit permit) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(permit, "permit");
        long preparationStamp = permit.consumeForJournal(model, this);
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                requireActiveCareerHistoryReservation(preparationStamp);
        CareerPublicIntelligenceTransitionArchive.Metadata archiveState = transitionArchive.metadata();
        if (archiveState.failureAuthorityOutstanding()) {
            transitionArchive.markFailureAuthorityRevoked(reservation);
        }
        CareerPublicIntelligenceTransitionArchive.CancellationOutcome outcome =
                transitionArchive.cancelUnconsumedReservation(
                        reservation, committedNextSequence());
        activeCareerHistoryReservation = null;
        activeCareerHistoryPreparationStamp = 0L;
        return outcome == CareerPublicIntelligenceTransitionArchive.CancellationOutcome.PREVENTED;
    }

    /** Produce one trusted Career source/archive dual-write pass after its model tick. */
    public synchronized void produceCareerHistoryFromRoot(StockMarketModel model,
            GameSessionRuntime.CareerHistoryWriterPermit permit,
            GameSessionRuntime.CareerPublicIntelligenceTickInputPassPermit tickInputPermit) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(permit, "permit");
        Objects.requireNonNull(tickInputPermit, "tickInputPermit");
        long preparationStamp = permit.consumeForJournal(model, this);
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                requireActiveCareerHistoryReservation(preparationStamp);
        transitionArchive.markFailureAuthorityIssued(reservation);
        producePass(model, tickInputPermit);
        CareerPublicIntelligenceTransitionArchive.Metadata archiveState = transitionArchive.metadata();
        if (committedSourceConfirmedHighWater() != committedNextSequence()
                || archiveState.archiveHighWater() != committedSourceConfirmedHighWater()
                || archiveState.activePassStamp() != preparationStamp) {
            throw new IllegalStateException("Career public intelligence dual-write prefix is uncertain");
        }
    }

    /** Complete the archive pass, or retain its in-doubt state after a tick/write failure. */
    public synchronized void completeCareerHistoryFromRoot(StockMarketModel model,
            GameSessionRuntime.CareerHistoryCompletionPermit permit) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(permit, "permit");
        boolean inDoubt = permit.consumeCompletionForJournal(model, this);
        CareerPublicIntelligenceTransitionArchive.Metadata archiveState = transitionArchive.metadata();
        if (inDoubt) {
            if (activeCareerHistoryPreparationStamp != 0L) {
                if (archiveState.activePassStamp() != 0L) {
                    CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                            requireActiveCareerHistoryReservation(activeCareerHistoryPreparationStamp);
                    if (archiveState.failureAuthorityOutstanding()) {
                        transitionArchive.markFailureAuthorityRevoked(reservation);
                    }
                    transitionArchive.markInDoubt(reservation);
                } else if (archiveState.lastPassOutcome()
                        != CareerPublicIntelligenceTransitionArchive.PassOutcome.IN_DOUBT) {
                    throw new IllegalStateException(
                            "Career transition archive cannot be marked in doubt");
                }
                activeCareerHistoryReservation = null;
                activeCareerHistoryPreparationStamp = 0L;
            }
            return;
        }
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                requireActiveCareerHistoryReservation(activeCareerHistoryPreparationStamp);
        if (archiveState.failureAuthorityOutstanding()) {
            transitionArchive.markFailureAuthorityRevoked(reservation);
            archiveState = transitionArchive.metadata();
        }
        if (lastProducedSimulationTick != model.getTimeStep()
                || pendingCareerCandidateSequence != 0L
                || pendingCareerCandidatePassStamp != 0L || stagedCareerCandidate != null
                || stagedCareerSourceState != null
                || committedSourceConfirmedHighWater() != committedNextSequence()
                || archiveState.archiveHighWater() != committedSourceConfirmedHighWater()) {
            throw new IllegalStateException("Career public intelligence dual-write pass is incomplete");
        }
        transitionArchive.completePass(reservation, model.getTimeStep());
        activeCareerHistoryReservation = null;
        activeCareerHistoryPreparationStamp = 0L;
    }

    private CareerPublicIntelligenceTransitionArchive.Reservation
            requireActiveCareerHistoryReservation(long preparationStamp) {
        if (preparationStamp <= 0L || preparationStamp != activeCareerHistoryPreparationStamp
                || activeCareerHistoryReservation == null
                || activeCareerHistoryReservation.outcome()
                        != CareerPublicIntelligenceTransitionArchive.PassOutcome.RESERVED) {
            throw new IllegalStateException("Career public intelligence reservation is inactive");
        }
        return activeCareerHistoryReservation;
    }

    public synchronized PublicMarketIntelligenceView currentMarketView(
            long expectedTick, String expectedSymbol) {
        assertReadBoundary(expectedTick, expectedSymbol);
        return currentMarketView;
    }

    public synchronized ParticipantActivityView currentActivityView(long expectedTick) {
        if (expectedTick != lastProducedSimulationTick) {
            throw new IllegalStateException("public intelligence projection is not at the current tick");
        }
        return currentActivityView;
    }

    /** Internal source gate for E0-8: only a fully completed Career dual-write pass is usable. */
    public synchronized boolean isCareerInferenceFrameConfirmed(long expectedTick) {
        if (expectedTick < 0 || expectedTick != lastProducedSimulationTick
                || currentMarketView.sourceTick() != expectedTick
                || currentActivityView.sourceTick() != expectedTick
                || careerCommittedSourceState == null
                || pendingCareerCandidateSequence != 0L
                || pendingCareerCandidatePassStamp != 0L
                || stagedCareerCandidate != null || stagedCareerSourceState != null) {
            return false;
        }
        CareerPublicIntelligenceTransitionArchive.Metadata state = transitionArchive.metadata();
        return state.lastCompletedPassTick() == expectedTick
                && state.lastPassOutcome()
                        == CareerPublicIntelligenceTransitionArchive.PassOutcome.COMPLETED
                && !state.failureAuthorityOutstanding()
                && !state.candidatePending()
                && committedSourceConfirmedHighWater() == committedNextSequence()
                && state.archiveHighWater() == committedSourceConfirmedHighWater();
    }

    /**
     * Copies one immutable read cut from an unpublished restore target. It never evaluates or
     * publishes a frame and consumes a purpose-bound permit before exposing the copied state.
     */
    public synchronized DetachedCareerInferencePreview previewCareerInferenceAfterDetachedRestore(
            GameSessionRuntime.CareerPublicIntelligenceJournalPreviewPermit permit,
            CareerPublicIntelligenceOwnerSnapshot sourceSnapshot,
            List<Long> requestedResearchEvidenceSequences) {
        Objects.requireNonNull(permit, "permit");
        Objects.requireNonNull(sourceSnapshot, "sourceSnapshot");
        List<Long> requestedSequences = List.copyOf(Objects.requireNonNull(
                requestedResearchEvidenceSequences, "requestedResearchEvidenceSequences"));
        Set<Long> uniqueRequestedSequences = new HashSet<>();
        for (Long sequence : requestedSequences) {
            if (sequence == null || sequence < 1L || !uniqueRequestedSequences.add(sequence)) {
                throw new IllegalArgumentException(
                        "detached research archive request contains an invalid sequence");
            }
        }
        boolean expectedCommittedSourcePresent = permit.consumeFor(this, sourceSnapshot);
        CareerPublicIntelligenceOwnerSnapshot.CaptureStamp stamp = sourceSnapshot.stamp();
        CareerOwnerState sourceState = sourceSnapshot.journal();
        CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveMetadata sourceArchive =
                sourceSnapshot.transitionArchive().metadata();
        CareerPublicIntelligenceTransitionArchive.Metadata targetArchive =
                transitionArchive.metadata();
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(stamp.generation(), 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalStateException(
                    "Career public-intelligence preview generation overflow", overflow);
        }
        if (generation != expectedTargetGeneration || !symbol.equals(stamp.symbol())
                || lastProducedSimulationTick != stamp.simulationTick()
                || (careerCommittedSourceState != null) != expectedCommittedSourcePresent
                || nextSequence != sourceState.nextSequence()
                || sourceConfirmedHighWater != sourceState.sourceConfirmedHighWater()
                || droppedCount != sourceState.droppedCount()
                || targetArchive.archiveHighWater() != sourceArchive.archiveHighWater()
                || targetArchive.archiveSize() != targetArchive.archiveHighWater()
                || targetArchive.lastCompletedPassTick() != sourceArchive.lastCompletedPassTick()
                || !targetArchive.lastPassOutcome().name().equals(
                        sourceArchive.lastPassOutcome().name())
                || targetArchive.lastPreparationStamp() != sourceArchive.lastPreparationStamp()
                || targetArchive.activePassStamp() != sourceArchive.activePassStamp()
                || targetArchive.failureAuthorityOutstanding()
                        != sourceArchive.failureAuthorityOutstanding()
                || targetArchive.candidatePending() != sourceArchive.candidatePending()
                || targetArchive.pendingCandidateSequence()
                        != sourceArchive.pendingCandidateSequence()
                || targetArchive.pendingCandidatePassStamp()
                        != sourceArchive.pendingCandidatePassStamp()) {
            throw new IllegalStateException(
                    "Career detached public-intelligence preview differs from its source cut");
        }
        List<PlayerPublicTransitionRecord> targetResearchEvidenceTransitions = new ArrayList<>(
                requestedSequences.size());
        for (long sequence : requestedSequences) {
            if (sequence > targetArchive.archiveHighWater()) {
                throw new IllegalArgumentException(
                        "detached research archive request exceeds the confirmed prefix");
            }
            PlayerPublicTransitionRecord record = transitionArchive.findConfirmed(
                    sequence, targetArchive.archiveHighWater());
            if (record != null && record.generation() == expectedTargetGeneration
                    && record.sequence() == sequence) {
                targetResearchEvidenceTransitions.add(record);
            }
        }
        PublicMarketFactProvider.CareerOwnerState providerState =
                factProvider.captureCareerOwnerState();
        FactProviderCachePreview factProviderCache = new FactProviderCachePreview(
                providerState.cachedTick(), providerState.cachedFrame(),
                providerState.cachedQuoteSourceSnapshot(),
                providerState.cachedRawLastTradeVolume());
        return new DetachedCareerInferencePreview(expectedCommittedSourcePresent,
                isCareerInferenceFrameConfirmed(stamp.simulationTick()), generation, symbol,
                lastProducedSimulationTick, currentMarketView, currentActivityView,
                committedNextSequence(), committedSourceConfirmedHighWater(),
                committedDroppedCount(), targetArchive.archiveHighWater(),
                targetArchive.lastCompletedPassTick(),
                CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.valueOf(
                        targetArchive.lastPassOutcome().name()),
                targetArchive.lastPreparationStamp(), targetArchive.activePassStamp(),
                targetArchive.failureAuthorityOutstanding(), targetArchive.candidatePending(),
                targetArchive.pendingCandidateSequence(),
                targetArchive.pendingCandidatePassStamp(), targetResearchEvidenceTransitions,
                factProviderCache);
    }

    public synchronized PlayerPublicTransitionHistoryView readTransitions(
            PlayerPublicTransitionCursor cursor) {
        Objects.requireNonNull(cursor, "cursor");
        ArrayDeque<PlayerPublicTransitionRecord> retained = committedTransitions();
        long latestSequence = committedNextSequence();
        long currentDroppedCount = committedDroppedCount();
        PlayerPublicTransitionCursor head = new PlayerPublicTransitionCursor(generation, latestSequence);
        if (cursor.generation() != generation) {
            return new PlayerPublicTransitionHistoryView(
                    generation, List.of(), head, false, currentDroppedCount, lastProducedSimulationTick);
        }

        long earliest = retained.isEmpty() ? latestSequence + 1L : retained.peekFirst().sequence();
        boolean complete = cursor.lastSeenSequence() >= earliest - 1L;
        List<PlayerPublicTransitionRecord> records = retained.stream()
                .filter(record -> record.sequence() > cursor.lastSeenSequence())
                .toList();
        PlayerPublicTransitionCursor next = records.isEmpty()
                ? (complete ? cursor : head)
                : new PlayerPublicTransitionCursor(generation, latestSequence);
        return new PlayerPublicTransitionHistoryView(
                generation, records, next, complete, currentDroppedCount, lastProducedSimulationTick);
    }

    /** Reads one detached page from the Career archive's confirmed source prefix. */
    public synchronized CareerPublicIntelligenceResearchPage readCareerResearchPage(
            GameSessionRuntime.CareerPublicResearchArchiveAccessPermit permit,
            CareerPublicIntelligenceResearchCursor cursor) {
        Objects.requireNonNull(permit, "permit");
        StockMainAction.model.CareerPublicIntelligenceCaptureIdentity identity =
                permit.consumeForJournal(this,
                        GameSessionRuntime.CareerPublicResearchArchiveAccessPermit.Purpose.READ_PAGE);
        CareerId careerId = identity.careerId();
        long expectedGeneration = identity.generation();
        CareerPublicIntelligenceTransitionArchive.Metadata metadata =
                requireConfirmedCareerArchive(expectedGeneration);
        long anchorHighWater;
        long nextSequenceExclusive;
        if (cursor == null) {
            anchorHighWater = metadata.archiveHighWater();
            nextSequenceExclusive = Math.addExact(anchorHighWater, 1L);
        } else {
            if (!cursor.careerId().equals(careerId)
                    || !cursor.producerKind().equals(
                            CareerPublicIntelligenceOwnerSnapshot.PRODUCER_KIND)
                    || !cursor.producerInstance().equals(
                            CareerPublicIntelligenceOwnerSnapshot.PRODUCER_INSTANCE)
                    || cursor.generation() != expectedGeneration
                    || cursor.anchorHighWater() > metadata.archiveHighWater()) {
                throw new IllegalArgumentException(
                        "Career public-research cursor is stale or mismatched");
            }
            anchorHighWater = cursor.anchorHighWater();
            nextSequenceExclusive = cursor.nextSequenceExclusive();
        }

        CareerPublicIntelligenceTransitionArchive.ReadPage archivePage =
                transitionArchive.readPage(anchorHighWater, nextSequenceExclusive,
                        CareerPublicIntelligenceResearchPage.MAX_PAGE_SIZE);
        List<CareerPublicIntelligenceOwnerSnapshot.ArchivedTransition> records =
                archivePage.records().stream().map(record ->
                        new CareerPublicIntelligenceOwnerSnapshot.ArchivedTransition(
                                new CareerPublicIntelligenceOwnerSnapshot.ArchivedTransitionIdentity(
                                        careerId,
                                        CareerPublicIntelligenceOwnerSnapshot.PRODUCER_KIND,
                                        CareerPublicIntelligenceOwnerSnapshot.PRODUCER_INSTANCE,
                                        record.sequence()),
                                record)).toList();
        java.util.Optional<CareerPublicIntelligenceResearchCursor> nextCursor =
                java.util.Optional.empty();
        if (!records.isEmpty()) {
            long oldestSequenceOnPage = records.get(records.size() - 1).record().sequence();
            if (oldestSequenceOnPage > 1L) {
                nextCursor = java.util.Optional.of(new CareerPublicIntelligenceResearchCursor(
                        careerId, CareerPublicIntelligenceOwnerSnapshot.PRODUCER_KIND,
                        CareerPublicIntelligenceOwnerSnapshot.PRODUCER_INSTANCE,
                        expectedGeneration, anchorHighWater, oldestSequenceOnPage));
            }
        }
        return new CareerPublicIntelligenceResearchPage(careerId, expectedGeneration,
                coverageStartTick, archivePage.metadata().lastCompletedPassTick(),
                anchorHighWater, metadata.archiveHighWater(),
                committedDroppedCount() == 0L
                        ? CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN
                        : CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.INCOMPLETE,
                CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.valueOf(
                        archivePage.metadata().lastPassOutcome().name()), records, nextCursor);
    }

    /** Revalidates a stable Career archive identity against the current confirmed prefix. */
    public synchronized PlayerPublicTransitionRecord findConfirmedCareerResearchSource(
            GameSessionRuntime.CareerPublicResearchArchiveAccessPermit permit,
            CareerPublicIntelligenceOwnerSnapshot.ArchivedTransitionIdentity identity) {
        Objects.requireNonNull(permit, "permit");
        Objects.requireNonNull(identity, "identity");
        StockMainAction.model.CareerPublicIntelligenceCaptureIdentity accessIdentity =
                permit.consumeForJournal(this,
                        GameSessionRuntime.CareerPublicResearchArchiveAccessPermit.Purpose.RESOLVE_SOURCE);
        CareerId careerId = accessIdentity.careerId();
        long expectedGeneration = accessIdentity.generation();
        CareerPublicIntelligenceTransitionArchive.Metadata metadata =
                requireConfirmedCareerArchive(expectedGeneration);
        if (!identity.careerId().equals(careerId)
                || !identity.producerKind().equals(
                        CareerPublicIntelligenceOwnerSnapshot.PRODUCER_KIND)
                || !identity.producerInstance().equals(
                        CareerPublicIntelligenceOwnerSnapshot.PRODUCER_INSTANCE)) {
            return null;
        }
        PlayerPublicTransitionRecord record = transitionArchive.findConfirmed(
                identity.sequence(), metadata.archiveHighWater());
        if (record == null || record.generation() != expectedGeneration) return null;
        return record;
    }

    private CareerPublicIntelligenceTransitionArchive.Metadata
            requireConfirmedCareerArchive(long expectedGeneration) {
        CareerPublicIntelligenceTransitionArchive.Metadata metadata =
                transitionArchive.metadata();
        if (expectedGeneration != generation
                || committedSourceConfirmedHighWater() != committedNextSequence()
                || metadata.archiveHighWater() != committedSourceConfirmedHighWater()
                || metadata.archiveSize() != metadata.archiveHighWater()
                || activeCareerHistoryReservation != null
                || activeCareerHistoryPreparationStamp != 0L
                || pendingCareerCandidateSequence != 0L
                || pendingCareerCandidatePassStamp != 0L
                || stagedCareerCandidate != null || stagedCareerSourceState != null
                || metadata.activePassStamp() != 0L
                || metadata.failureAuthorityOutstanding() || metadata.candidatePending()
                || metadata.lastPassOutcome()
                        == CareerPublicIntelligenceTransitionArchive.PassOutcome.RESERVED
                || metadata.lastPassOutcome()
                        == CareerPublicIntelligenceTransitionArchive.PassOutcome.IN_DOUBT) {
            throw new IllegalStateException("Career public-intelligence archive is unavailable");
        }
        return metadata;
    }

    public synchronized PlayerPublicTransitionCursor headCursor() {
        return new PlayerPublicTransitionCursor(generation, committedNextSequence());
    }

    public synchronized List<PlayerPublicTransitionRecord> retainedTransitions() {
        return List.copyOf(committedTransitions());
    }

    /** Revalidates a retained source identity at the journal boundary. */
    public synchronized PlayerPublicTransitionRecord findRetainedTransition(
            long expectedGeneration, long sequence) {
        if (expectedGeneration != generation || sequence < 1) return null;
        return committedTransitions().stream()
                .filter(record -> record.sequence() == sequence)
                .findFirst()
                .orElse(null);
    }

    public synchronized PublicIntelligenceJournalMetrics metrics() {
        ArrayDeque<PlayerPublicTransitionRecord> retained = committedTransitions();
        long earliest = retained.isEmpty() ? 0L : retained.peekFirst().sequence();
        Map<PlayerPublicTransitionKind, Long> l1Counts = committedL1TransitionCounts();
        Map<PlayerPublicTransitionKind, Long> l2Counts = committedL2TransitionCounts();
        return new PublicIntelligenceJournalMetrics(
                generation, lastProducedSimulationTick, l1EvaluationCount, l2EvaluationCount,
                journalProductionPassCount, l1State.coalescedObservationCount(),
                l1State.expiredSignalCount(), l2State.candidateCount(), l2State.activationCount(),
                l2State.expiryCount(), l2State.coalescedObservationCount(), l2State.conflictCount(),
                retained.size(), committedDroppedCount(), earliest, committedNextSequence(),
                l1Counts, l2Counts, l2State.candidateCounts(),
                l2State.activationCounts(), l2State.expiryCounts(), l2State.coalescedCounts(),
                l2State.conflictCounts());
    }

    public synchronized SimulationPublicIntelligenceRetentionPolicy retentionPolicy() {
        return retentionPolicy;
    }

    public long generation() { return generation; }

    public String symbol() { return symbol; }

    /** Trusted-root-only bounded copy; this method never evaluates or creates a public view. */
    public synchronized CareerPublicIntelligenceOwnerSnapshot captureCareerOwnerSnapshot(
            StockMarketModel.CareerPublicIntelligenceCapturePermit permit) {
        Objects.requireNonNull(permit, "permit");
        CareerPublicIntelligenceCaptureIdentity identity =
                permit.consumeForOwnerSnapshot(this);
        CareerPublicIntelligenceOwnerSnapshot.CaptureStamp stamp =
                new CareerPublicIntelligenceOwnerSnapshot.CaptureStamp(identity.careerId(),
                        identity.generation(), identity.day(), identity.phase(),
                        identity.tradingTicksCompleted(), identity.phaseEpoch(),
                        identity.simulationTick(), identity.symbol(), identity.journalGeneration());
        if (identity.journalGeneration() != generation || !identity.symbol().equals(symbol)) {
            throw new IllegalStateException("Career public-intelligence stamp is stale");
        }
        if (committedSourceConfirmedHighWater() != committedNextSequence()
                || activeCareerHistoryPreparationStamp != 0L
                || pendingCareerCandidateSequence != 0L
                || stagedCareerCandidate != null || stagedCareerSourceState != null) {
            throw new IllegalStateException(
                    "Career public intelligence history is unavailable");
        }
        CareerOwnerState journalState = new CareerOwnerState(generation, symbol, retentionPolicy,
                lastProducedSimulationTick, committedNextSequence(),
                committedSourceConfirmedHighWater(), committedDroppedCount(), l1EvaluationCount,
                l2EvaluationCount, journalProductionPassCount, committedL1TransitionCounts(),
                committedL2TransitionCounts(), seenL1Types, seenL2Types,
                List.copyOf(committedTransitions()),
                currentMarketView, currentActivityView, lastL1Current, lastL2Current);
        return new CareerPublicIntelligenceOwnerSnapshot(coverageStartTick, stamp, journalState,
                l1State.captureCareerOwnerState(), l2State.captureCareerOwnerState(),
                factProvider.captureCareerOwnerState(), transitionArchive.snapshot(),
                careerCommittedSourceState != null);
    }

    /** Rebuilds this unpublished Career journal from its trusted same-cut owner snapshot. */
    public synchronized void restoreCareerOwnerSnapshotFromDetached(
            CareerPublicIntelligenceOwnerSnapshot snapshot,
            GameSessionRuntime.CareerPublicIntelligenceJournalRestorePermit permit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        long targetGeneration = permit.targetGenerationFor(this, snapshot);
        boolean sourceCommittedPresent = permit.sourceCommittedPresentFor(this, snapshot);
        CareerPublicIntelligenceOwnerSnapshot.CaptureStamp stamp = snapshot.stamp();
        CareerOwnerState sourceState = snapshot.journal();
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(stamp.generation(), 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career public-intelligence generation cannot be advanced", overflow);
        }
        if (snapshot.revision() != CareerPublicIntelligenceOwnerSnapshot.REVISION
                || snapshot.capability() != CareerPublicIntelligenceOwnerSnapshot.CapabilityState.PRESENT
                || !CareerPublicIntelligenceOwnerSnapshot.PRODUCER_KIND.equals(
                        snapshot.producerKind())
                || !CareerPublicIntelligenceOwnerSnapshot.PRODUCER_INSTANCE.equals(
                        snapshot.producerInstance())
                || stamp.phase() != StockMainAction.model.game.CareerTradingPhase.AFTER_MARKET
                || stamp.tradingTicksCompleted() != 1_200
                || stamp.journalGeneration() != stamp.generation()
                || sourceState.generation() != stamp.journalGeneration()
                || sourceState.lastProducedSimulationTick() != stamp.simulationTick()
                || sourceState.currentMarketView().sourceTick()
                        != sourceState.lastProducedSimulationTick()
                || sourceState.currentActivityView().sourceTick()
                        != sourceState.lastProducedSimulationTick()
                || !sourceState.symbol().equals(stamp.symbol())
                || targetGeneration != expectedTargetGeneration
                || generation != targetGeneration
                || !symbol.equals(stamp.symbol())
                || !retentionPolicy.equals(sourceState.retentionPolicy())
                || coverageStartTick != snapshot.coverageStartTick()
                || sourceState.sourceConfirmedHighWater() != sourceState.nextSequence()
                || sourceCommittedPresent != snapshot.committedSourcePresent()
                || currentMarketView.sourceTick() != coverageStartTick
                || currentActivityView.sourceTick() != coverageStartTick
                || careerCommittedSourceState != null
                || !transitions.isEmpty() || nextSequence != 0L || sourceConfirmedHighWater != 0L
                || lastProducedSimulationTick != coverageStartTick) {
            throw new IllegalArgumentException(
                    "Career public-intelligence detached owner state is invalid");
        }
        if (sourceState.transitions().stream()
                .anyMatch(record -> record.generation() != stamp.journalGeneration())
                || snapshot.transitionArchive().entries().stream()
                        .anyMatch(entry -> entry.record().generation()
                                != stamp.journalGeneration())) {
            throw new IllegalArgumentException(
                    "Career public-intelligence transition provenance differs from source");
        }

        CareerOwnerState restoredState = rebaseJournalState(sourceState, targetGeneration);
        CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveMetadata archiveMetadata =
                snapshot.transitionArchive().metadata();
        CareerPublicIntelligenceTransitionArchive.State restoredArchive =
                new CareerPublicIntelligenceTransitionArchive.State(
                        snapshot.transitionArchive().entries().stream()
                                .map(entry -> rebaseTransition(entry.record(), targetGeneration))
                                .toList(),
                        archiveMetadata.archiveHighWater(),
                        archiveMetadata.lastCompletedPassTick(),
                        CareerPublicIntelligenceTransitionArchive.PassOutcome.valueOf(
                                archiveMetadata.lastPassOutcome().name()),
                        snapshot.transitionArchive().metadata().lastPreparationStamp(),
                        snapshot.transitionArchive().metadata().activePassStamp(),
                        snapshot.transitionArchive().metadata().failureAuthorityOutstanding(),
                        snapshot.transitionArchive().metadata().candidatePending(),
                        snapshot.transitionArchive().metadata().pendingCandidateSequence(),
                        snapshot.transitionArchive().metadata().pendingCandidatePassStamp());
        CareerPublicIntelligenceOwnerSnapshot.FactProviderState provider =
                snapshot.factProvider();
        PublicMarketFactProvider.CareerOwnerState restoredProvider =
                new PublicMarketFactProvider.CareerOwnerState(provider.depthHistory(),
                        provider.cachedTick(), provider.cachedFrame(),
                        provider.cachedCurrentDepthSource(), provider.cachedCurrentDepthReceipt(),
                        provider.cachedPriorDepthSources(), provider.cachedPriorDepthReceipts(),
                        provider.cachedQuoteSourceSnapshot(), provider.cachedRawLastTradeVolume());

        transitions.addAll(restoredState.transitions());
        seenL1Types.addAll(restoredState.seenL1Types());
        seenL2Types.addAll(restoredState.seenL2Types());
        l1TransitionCounts.putAll(restoredState.l1TransitionCounts());
        l2TransitionCounts.putAll(restoredState.l2TransitionCounts());
        lastProducedSimulationTick = restoredState.lastProducedSimulationTick();
        nextSequence = restoredState.nextSequence();
        sourceConfirmedHighWater = restoredState.sourceConfirmedHighWater();
        droppedCount = restoredState.droppedCount();
        l1EvaluationCount = restoredState.l1EvaluationCount();
        l2EvaluationCount = restoredState.l2EvaluationCount();
        journalProductionPassCount = restoredState.productionPassCount();
        currentMarketView = restoredState.currentMarketView();
        currentActivityView = restoredState.currentActivityView();
        lastL1Current = new EnumMap<>(StockMainAction.model.intelligence.MarketSignalType.class);
        lastL1Current.putAll(restoredState.lastL1Current());
        lastL2Current = new EnumMap<>(ParticipantActivityType.class);
        lastL2Current.putAll(restoredState.lastL2Current());
        careerCommittedSourceState = sourceCommittedPresent
                ? new CareerCommittedSourceState(
                        new ArrayDeque<>(restoredState.transitions()),
                        enumMap(restoredState.l1TransitionCounts()),
                        enumMap(restoredState.l2TransitionCounts()), restoredState.nextSequence(),
                        restoredState.sourceConfirmedHighWater(), restoredState.droppedCount())
                : null;
        l1State = BoundedMarketSignalState.restoreCareerOwnerState(snapshot.l1());
        l2State = BoundedParticipantActivityState.restoreCareerOwnerState(snapshot.l2());
        factProvider = PublicMarketFactProvider.restoreCareerOwnerState(restoredProvider);
        transitionArchive.restoreCareerOwnerState(restoredArchive);
        CareerOwnerState readback = new CareerOwnerState(generation, symbol, retentionPolicy,
                lastProducedSimulationTick, nextSequence, sourceConfirmedHighWater, droppedCount,
                l1EvaluationCount, l2EvaluationCount, journalProductionPassCount,
                l1TransitionCounts, l2TransitionCounts, seenL1Types, seenL2Types,
                List.copyOf(transitions), currentMarketView, currentActivityView,
                lastL1Current, lastL2Current);
        CareerCommittedSourceState committedReadback = careerCommittedSourceState;
        boolean committedMatches = sourceCommittedPresent == (committedReadback != null)
                && (!sourceCommittedPresent
                        || (committedReadback.nextSequence == restoredState.nextSequence()
                                && committedReadback.sourceConfirmedHighWater
                                        == restoredState.sourceConfirmedHighWater()
                                && committedReadback.droppedCount == restoredState.droppedCount()
                                && List.copyOf(committedReadback.transitions).equals(
                                        restoredState.transitions())
                                && committedReadback.l1TransitionCounts.equals(
                                        enumMap(restoredState.l1TransitionCounts()))
                                && committedReadback.l2TransitionCounts.equals(
                                        enumMap(restoredState.l2TransitionCounts()))));
        if (!readback.equals(restoredState)
                || !l1State.captureCareerOwnerState().equals(snapshot.l1())
                || !l2State.captureCareerOwnerState().equals(snapshot.l2())
                || !factProvider.captureCareerOwnerState().equals(restoredProvider)
                || !transitionArchive.snapshot().equals(restoredArchive)
                || !committedMatches) {
            throw new IllegalStateException(
                    "Career public-intelligence target readback failed");
        }
        permit.consumeFor(this, snapshot);
    }

    private static CareerOwnerState rebaseJournalState(CareerOwnerState source,
            long targetGeneration) {
        return new CareerOwnerState(targetGeneration, source.symbol(), source.retentionPolicy(),
                source.lastProducedSimulationTick(), source.nextSequence(),
                source.sourceConfirmedHighWater(), source.droppedCount(),
                source.l1EvaluationCount(), source.l2EvaluationCount(),
                source.productionPassCount(), source.l1TransitionCounts(),
                source.l2TransitionCounts(), source.seenL1Types(), source.seenL2Types(),
                source.transitions().stream()
                        .map(record -> rebaseTransition(record, targetGeneration)).toList(),
                source.currentMarketView(), source.currentActivityView(),
                source.lastL1Current(), source.lastL2Current());
    }

    private static PlayerPublicTransitionRecord rebaseTransition(
            PlayerPublicTransitionRecord source, long targetGeneration) {
        return new PlayerPublicTransitionRecord(targetGeneration, source.sequence(),
                source.layer(), source.publicType(), source.transitionKind(),
                source.observedTick(), source.startTick(), source.endTick(), source.direction(),
                source.strength(), source.attribution(), source.evidence());
    }

    private static EnumMap<PlayerPublicTransitionKind, Long> enumMap(
            Map<PlayerPublicTransitionKind, Long> source) {
        EnumMap<PlayerPublicTransitionKind, Long> copy =
                new EnumMap<>(PlayerPublicTransitionKind.class);
        copy.putAll(source);
        return copy;
    }

    private void appendL1Transitions(long tick, PublicMarketIntelligenceView view) {
        EnumMap<StockMainAction.model.intelligence.MarketSignalType, MarketSignal> next = l1Current(view);
        for (StockMainAction.model.intelligence.MarketSignalType type
                : StockMainAction.model.intelligence.MarketSignalType.values()) {
            MarketSignal before = lastL1Current.get(type);
            MarketSignal after = next.get(type);
            if (before == null && after == null) continue;
            PlayerPublicTransitionKind kind;
            MarketSignal source;
            if (after == null) {
                kind = PlayerPublicTransitionKind.EXPIRED;
                source = before;
            } else if (before == null) {
                kind = seenL1Types.contains(type)
                        ? PlayerPublicTransitionKind.REACTIVATED
                        : PlayerPublicTransitionKind.ACTIVATED;
                source = after;
                seenL1Types.add(type);
            } else if (tick > before.expiresTick()) {
                kind = PlayerPublicTransitionKind.REACTIVATED;
                source = after;
                seenL1Types.add(type);
            } else if (!before.semanticallyEquals(after)) {
                kind = PlayerPublicTransitionKind.CHANGED;
                source = after;
            } else {
                continue;
            }
            long sequence = beginTransitionCandidate();
            append(recordForL1(sequence, tick, type, kind, source));
        }
    }

    private void appendL2Transitions(long tick, ParticipantActivityView view) {
        EnumMap<ParticipantActivityType, ParticipantActivitySignal> next = l2Current(view);
        for (ParticipantActivityType type : ParticipantActivityType.values()) {
            ParticipantActivitySignal before = lastL2Current.get(type);
            ParticipantActivitySignal after = next.get(type);
            if (before == null && after == null) continue;
            PlayerPublicTransitionKind kind;
            ParticipantActivitySignal source;
            if (after == null) {
                kind = PlayerPublicTransitionKind.EXPIRED;
                source = before;
            } else if (before == null) {
                kind = seenL2Types.contains(type)
                        ? PlayerPublicTransitionKind.REACTIVATED
                        : PlayerPublicTransitionKind.ACTIVATED;
                source = after;
                seenL2Types.add(type);
            } else if (tick > before.expiresTick()) {
                kind = PlayerPublicTransitionKind.REACTIVATED;
                source = after;
                seenL2Types.add(type);
            } else if (!before.semanticallyEquals(after)) {
                kind = PlayerPublicTransitionKind.CHANGED;
                source = after;
            } else {
                continue;
            }
            long sequence = beginTransitionCandidate();
            append(recordForL2(sequence, tick, type, kind, source));
        }
    }

    private PlayerPublicTransitionRecord recordForL1(
            long sequence,
            long tick,
            StockMainAction.model.intelligence.MarketSignalType type,
            PlayerPublicTransitionKind kind,
            MarketSignal signal) {
        return new PlayerPublicTransitionRecord(
                generation, sequence, PlayerPublicTransitionLayer.L1_MARKET_SIGNAL,
                type.name(), kind, tick, signal.observedTick(),
                kind == PlayerPublicTransitionKind.EXPIRED ? tick : null,
                direction(signal.bias()), signal.strength(), PlayerPublicAttribution.NOT_APPLICABLE,
                List.of(new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                        signal.explanationKey().name(),
                        "observed=" + Double.toString(signal.evidence().observedValue())
                                + ";baseline=" + Double.toString(signal.evidence().baselineValue())
                                + ";samples=" + signal.evidence().sampleCount())));
    }

    private PlayerPublicTransitionRecord recordForL2(
            long sequence,
            long tick,
            ParticipantActivityType type,
            PlayerPublicTransitionKind kind,
            ParticipantActivitySignal signal) {
        List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence = new ArrayList<>();
        for (var ref : signal.evidenceRefs()) {
            evidence.add(new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                    ref.signalType().name(),
                    "observedTick=" + ref.observedTick()
                            + ";bias=" + ref.signalBias().name()
                            + ";condition=" + ref.condition().name()
                            + ";strength=" + ref.strength().name()
                            + ";quality=" + ref.quality().name()));
        }
        return new PlayerPublicTransitionRecord(
                generation, sequence, PlayerPublicTransitionLayer.L2_PARTICIPANT_ACTIVITY,
                type.name(), kind, tick, signal.firstObservedTick(),
                kind == PlayerPublicTransitionKind.EXPIRED ? tick : null,
                direction(signal.bias()), signal.strength(),
                attribution(signal.attributionLevel()), evidence);
    }

    private long beginTransitionCandidate() {
        long candidateSequence = Math.addExact(committedNextSequence(), 1L);
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                activeCareerHistoryReservation;
        if (reservation == null) {
            // Preserve the bounded producer's existing consumed-sequence behavior.
            nextSequence = candidateSequence;
            return candidateSequence;
        }
        if (pendingCareerCandidateSequence != 0L || stagedCareerCandidate != null
                || activeCareerHistoryPreparationStamp <= 0L) {
            throw new IllegalStateException("Career transition candidate staging is occupied");
        }
        pendingCareerCandidateSequence = candidateSequence;
        pendingCareerCandidatePassStamp = activeCareerHistoryPreparationStamp;
        transitionArchive.prepareCandidate(reservation, candidateSequence);
        return candidateSequence;
    }

    private void append(PlayerPublicTransitionRecord record) {
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                activeCareerHistoryReservation;
        if (reservation != null) {
            if (pendingCareerCandidateSequence == 0L
                    || pendingCareerCandidatePassStamp != activeCareerHistoryPreparationStamp
                    || record.sequence() != pendingCareerCandidateSequence
                    || record.sequence() != Math.addExact(committedNextSequence(), 1L)
                    || stagedCareerCandidate != null || stagedCareerSourceState != null) {
                throw new IllegalStateException("Career transition source candidate is stale");
            }
            CareerCommittedSourceState candidateState = prepareCareerSourceCandidate(record);
            stagedCareerCandidate = record;
            stagedCareerSourceState = candidateState;
            transitionArchive.appendArchiveCandidate(reservation, record);
            // One reference publication makes source rows, counters, retention, and
            // confirmed sequence visible together after the archive append succeeds.
            careerCommittedSourceState = candidateState;
            stagedCareerCandidate = null;
            stagedCareerSourceState = null;
            pendingCareerCandidateSequence = 0L;
            pendingCareerCandidatePassStamp = 0L;
            return;
        }
        if (careerCommittedSourceState != null) {
            throw new IllegalStateException(
                    "Career public intelligence production requires the trusted root");
        }
        commitSourceRecord(record);
        sourceConfirmedHighWater = nextSequence;
    }

    private CareerCommittedSourceState prepareCareerSourceCandidate(
            PlayerPublicTransitionRecord record) {
        CareerCommittedSourceState current = careerCommittedSourceState;
        ArrayDeque<PlayerPublicTransitionRecord> sourceTransitions =
                current == null ? transitions : current.transitions;
        ArrayDeque<PlayerPublicTransitionRecord> candidateTransitions =
                new ArrayDeque<>(Math.max(1, Math.addExact(sourceTransitions.size(), 1)));
        for (PlayerPublicTransitionRecord sourceRecord : sourceTransitions) {
            candidateTransitions.addLast(sourceRecord);
        }
        EnumMap<PlayerPublicTransitionKind, Long> candidateL1Counts = new EnumMap<>(
                current == null ? l1TransitionCounts : current.l1TransitionCounts);
        EnumMap<PlayerPublicTransitionKind, Long> candidateL2Counts = new EnumMap<>(
                current == null ? l2TransitionCounts : current.l2TransitionCounts);
        long candidateDroppedCount = current == null ? droppedCount : current.droppedCount;
        long baseSequence = current == null ? nextSequence : current.nextSequence;
        long baseHighWater = current == null ? sourceConfirmedHighWater
                : current.sourceConfirmedHighWater;
        if (baseHighWater != baseSequence
                || record.sequence() != Math.addExact(baseSequence, 1L)) {
            throw new IllegalStateException("Career source candidate does not extend the committed prefix");
        }

        candidateTransitions.addLast(record);
        increment(record.layer() == PlayerPublicTransitionLayer.L1_MARKET_SIGNAL
                ? candidateL1Counts : candidateL2Counts, record.transitionKind());
        while (candidateTransitions.size() > retentionPolicy.maxRecords()) {
            candidateTransitions.removeFirst();
            candidateDroppedCount++;
        }
        while (!candidateTransitions.isEmpty()
                && record.observedTick() - candidateTransitions.peekFirst().observedTick()
                        > retentionPolicy.retentionTicks()) {
            candidateTransitions.removeFirst();
            candidateDroppedCount++;
        }
        return new CareerCommittedSourceState(candidateTransitions, candidateL1Counts,
                candidateL2Counts, record.sequence(), record.sequence(), candidateDroppedCount);
    }

    private long committedNextSequence() {
        return careerCommittedSourceState == null
                ? nextSequence : careerCommittedSourceState.nextSequence;
    }

    private long committedSourceConfirmedHighWater() {
        return careerCommittedSourceState == null
                ? sourceConfirmedHighWater : careerCommittedSourceState.sourceConfirmedHighWater;
    }

    private long committedDroppedCount() {
        return careerCommittedSourceState == null
                ? droppedCount : careerCommittedSourceState.droppedCount;
    }

    private ArrayDeque<PlayerPublicTransitionRecord> committedTransitions() {
        return careerCommittedSourceState == null
                ? transitions : careerCommittedSourceState.transitions;
    }

    private Map<PlayerPublicTransitionKind, Long> committedL1TransitionCounts() {
        return careerCommittedSourceState == null
                ? l1TransitionCounts : careerCommittedSourceState.l1TransitionCounts;
    }

    private Map<PlayerPublicTransitionKind, Long> committedL2TransitionCounts() {
        return careerCommittedSourceState == null
                ? l2TransitionCounts : careerCommittedSourceState.l2TransitionCounts;
    }

    private void commitSourceRecord(PlayerPublicTransitionRecord record) {
        transitions.addLast(record);
        increment(record.layer() == PlayerPublicTransitionLayer.L1_MARKET_SIGNAL
                ? l1TransitionCounts : l2TransitionCounts, record.transitionKind());
        while (transitions.size() > retentionPolicy.maxRecords()) {
            transitions.removeFirst();
            droppedCount++;
        }
        while (!transitions.isEmpty()
                && record.observedTick() - transitions.peekFirst().observedTick()
                        > retentionPolicy.retentionTicks()) {
            transitions.removeFirst();
            droppedCount++;
        }
    }

    private static void increment(
            EnumMap<PlayerPublicTransitionKind, Long> counts,
            PlayerPublicTransitionKind kind) {
        counts.merge(kind, 1L, Long::sum);
    }

    private void assertReadBoundary(long expectedTick, String expectedSymbol) {
        if (expectedTick != lastProducedSimulationTick) {
            throw new IllegalStateException("public intelligence projection is not at the current tick");
        }
        if (expectedSymbol != null && !symbol.equals(expectedSymbol.strip())) {
            throw new IllegalArgumentException("public intelligence symbol mismatch");
        }
    }

    private static EnumMap<StockMainAction.model.intelligence.MarketSignalType, MarketSignal> l1Current(
            PublicMarketIntelligenceView view) {
        EnumMap<StockMainAction.model.intelligence.MarketSignalType, MarketSignal> result =
                new EnumMap<>(StockMainAction.model.intelligence.MarketSignalType.class);
        for (MarketSignal signal : view.currentSignals()) result.put(signal.type(), signal);
        return result;
    }

    private static EnumMap<ParticipantActivityType, ParticipantActivitySignal> l2Current(
            ParticipantActivityView view) {
        EnumMap<ParticipantActivityType, ParticipantActivitySignal> result =
                new EnumMap<>(ParticipantActivityType.class);
        for (ParticipantActivitySignal signal : view.currentActivities()) {
            result.put(signal.activityType(), signal);
        }
        return result;
    }

    private static PublicMarketIntelligenceView emptyMarketView(long tick, String symbol) {
        return new PublicMarketIntelligenceView(tick, symbol, List.of(), List.of(), List.of(), List.of(), 0);
    }

    private static ParticipantActivityView emptyActivityView(long tick) {
        return new ParticipantActivityView(tick, List.of(), List.of(), List.of(), List.of(), 0);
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
}
