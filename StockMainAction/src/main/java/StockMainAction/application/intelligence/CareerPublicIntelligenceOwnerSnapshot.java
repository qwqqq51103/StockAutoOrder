package StockMainAction.application.intelligence;

import StockMainAction.application.intelligence.SimulationOwnedPublicIntelligenceJournal.CareerOwnerState;
import StockMainAction.application.intelligence.SimulationPublicIntelligenceRetentionPolicy;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.core.CareerCurrentQuoteDepthSource;
import StockMainAction.model.core.CareerOrderBookQuoteDepthHistorySnapshot;
import StockMainAction.persistence.session.CareerPublicIntelligenceTickInputHistorySnapshot;
import StockMainAction.model.intelligence.BoundedMarketSignalState;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.model.intelligence.activity.BoundedParticipantActivityState;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Detached bounded state of the trusted Career root public-intelligence owner. */
public final class CareerPublicIntelligenceOwnerSnapshot {
    public static final String PRODUCER_KIND = "CAREER_ROOT_PUBLIC_INTELLIGENCE";
    public static final String PRODUCER_INSTANCE = "PRIMARY";
    public static final int REVISION = 8;

    public enum CapabilityState { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum HistoryCoverage { INCOMPLETE, UNKNOWN }
    public enum ArchivePassOutcome { NONE, RESERVED, COMPLETED, PREVENTED, IN_DOUBT }

    /** Stable owner key; record generation remains provenance, not identity. */
    public record ArchivedTransitionIdentity(CareerId careerId, String producerKind,
            String producerInstance, long sequence) {
        public ArchivedTransitionIdentity {
            Objects.requireNonNull(careerId, "careerId");
            producerKind = Objects.requireNonNull(producerKind, "producerKind").strip();
            producerInstance = Objects.requireNonNull(producerInstance, "producerInstance").strip();
            if (producerKind.isEmpty() || producerInstance.isEmpty() || sequence < 1L) {
                throw new IllegalArgumentException("Career archived transition identity is invalid");
            }
        }
    }

    public record ArchivedTransition(ArchivedTransitionIdentity identity,
            PlayerPublicTransitionRecord record) {
        public ArchivedTransition {
            Objects.requireNonNull(identity, "identity");
            Objects.requireNonNull(record, "record");
            if (identity.sequence() != record.sequence()) {
                throw new IllegalArgumentException("Career archive stable key sequence differs");
            }
        }
    }

    public record TransitionArchiveMetadata(long archiveHighWater,
            long lastCompletedPassTick, ArchivePassOutcome lastPassOutcome,
            long lastPreparationStamp, long activePassStamp,
            boolean failureAuthorityOutstanding, boolean candidatePending,
            long pendingCandidateSequence, long pendingCandidatePassStamp) {
        public TransitionArchiveMetadata {
            Objects.requireNonNull(lastPassOutcome, "lastPassOutcome");
            if (archiveHighWater < 0L || lastCompletedPassTick < -1L
                    || lastPreparationStamp < 0L || activePassStamp < 0L
                    || pendingCandidateSequence < 0L || pendingCandidatePassStamp < 0L
                    || candidatePending != (pendingCandidateSequence > 0L)
                    || candidatePending != (pendingCandidatePassStamp > 0L)
                    || (failureAuthorityOutstanding && activePassStamp == 0L
                    && (lastPassOutcome != ArchivePassOutcome.IN_DOUBT
                    || lastPreparationStamp == 0L))) {
                throw new IllegalArgumentException("Career transition archive metadata is invalid");
            }
        }
    }

    /** Immutable detached full archive and its local pass metadata. */
    public record TransitionArchiveState(List<ArchivedTransition> entries,
            TransitionArchiveMetadata metadata) {
        public TransitionArchiveState {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
            Objects.requireNonNull(metadata, "metadata");
            long expectedSequence = 1L;
            for (ArchivedTransition entry : entries) {
                Objects.requireNonNull(entry, "entry");
                if (entry.identity().sequence() != expectedSequence) {
                    throw new IllegalArgumentException("Career archive entries are not a prefix");
                }
                expectedSequence = Math.addExact(expectedSequence, 1L);
            }
            if (metadata.archiveHighWater() != entries.size()) {
                throw new IllegalArgumentException("Career archive high-water differs from entries");
            }
        }
    }

    /** Provider cache with explicit cached-frame presence. */
    public record FactProviderState(List<PublicMarketFactProvider.DepthSampleSource> depthHistory,
            long cachedTick, boolean cachedFramePresent, PublicMarketFactFrame cachedFrame,
            PublicMarketFactProvider.QuoteSourceSnapshot cachedQuoteSourceSnapshot,
            CareerCurrentQuoteDepthSource cachedCurrentDepthSource,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                    cachedCurrentDepthReceipt,
            List<CareerCurrentQuoteDepthSource> cachedPriorDepthSources,
            List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                    cachedPriorDepthReceipts,
            int cachedRawLastTradeVolume) {
        public FactProviderState(List<PublicMarketFactProvider.DepthSampleSource> depthHistory,
                long cachedTick, boolean cachedFramePresent, PublicMarketFactFrame cachedFrame,
                CareerCurrentQuoteDepthSource cachedCurrentDepthSource,
                CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                        cachedCurrentDepthReceipt,
                List<CareerCurrentQuoteDepthSource> cachedPriorDepthSources,
                List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                        cachedPriorDepthReceipts) {
            this(depthHistory, cachedTick, cachedFramePresent, cachedFrame, null,
                    cachedCurrentDepthSource, cachedCurrentDepthReceipt, cachedPriorDepthSources,
                    cachedPriorDepthReceipts, 0);
        }

        public FactProviderState(List<PublicMarketFactProvider.DepthSampleSource> depthHistory,
                long cachedTick, boolean cachedFramePresent, PublicMarketFactFrame cachedFrame,
                PublicMarketFactProvider.QuoteSourceSnapshot cachedQuoteSourceSnapshot,
                CareerCurrentQuoteDepthSource cachedCurrentDepthSource,
                CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                        cachedCurrentDepthReceipt,
                List<CareerCurrentQuoteDepthSource> cachedPriorDepthSources,
                List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                        cachedPriorDepthReceipts) {
            this(depthHistory, cachedTick, cachedFramePresent, cachedFrame,
                    cachedQuoteSourceSnapshot, cachedCurrentDepthSource,
                    cachedCurrentDepthReceipt, cachedPriorDepthSources, cachedPriorDepthReceipts,
                    0);
        }

        public FactProviderState {
            depthHistory = List.copyOf(Objects.requireNonNull(depthHistory, "depthHistory"));
            cachedPriorDepthSources = List.copyOf(Objects.requireNonNull(
                    cachedPriorDepthSources, "cachedPriorDepthSources"));
            cachedPriorDepthReceipts = List.copyOf(Objects.requireNonNull(
                    cachedPriorDepthReceipts, "cachedPriorDepthReceipts"));
            if (cachedFramePresent != (cachedFrame != null)
                    || (cachedQuoteSourceSnapshot != null && !cachedFramePresent)
                    || depthHistory.size() > 64) {
                throw new IllegalArgumentException("Career depth cache state is invalid");
            }
            if (cachedFramePresent != (cachedCurrentDepthSource != null)
                    || cachedFramePresent != (cachedCurrentDepthReceipt != null)) {
                throw new IllegalArgumentException("Career cached depth source state is invalid");
            }
            if ((cachedFramePresent
                        && cachedPriorDepthSources.size()
                            != cachedFrame.orderBook().recentDepthSamples().size())
                    || cachedPriorDepthSources.size() > 64
                    || (cachedCurrentDepthReceipt != null
                        && cachedPriorDepthReceipts.size() != cachedPriorDepthSources.size())
                    || (cachedCurrentDepthReceipt == null
                        && !cachedPriorDepthReceipts.isEmpty())) {
                throw new IllegalArgumentException("Career prior-depth cache receipt state is invalid");
            }
            for (PublicMarketFactProvider.DepthSampleSource entry : depthHistory) {
                Objects.requireNonNull(entry, "depthHistory entry");
            }
            for (CareerCurrentQuoteDepthSource source : cachedPriorDepthSources) {
                Objects.requireNonNull(source, "cached prior-depth source");
            }
        }
    }

    /** Source-free decoded reference. EXACT values do not confer source authority. */
    public record SourceReference(int id, CareerCurrentQuoteDepthSource.Status status,
            CareerId sourceCareerId, long sourceGeneration, long ownerSequence,
            PublicMarketOrderBookFacts facts,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retailQuoteDepth) {
        public SourceReference {
            Objects.requireNonNull(status, "status");
            if (id <= 0) throw new IllegalArgumentException("Career source reference id is invalid");
            if (status == CareerCurrentQuoteDepthSource.Status.EXACT) {
                Objects.requireNonNull(sourceCareerId, "sourceCareerId");
                Objects.requireNonNull(facts, "facts");
                Objects.requireNonNull(retailQuoteDepth, "retailQuoteDepth");
                if (sourceGeneration <= 0 || ownerSequence < 0) {
                    throw new IllegalArgumentException("Career exact source reference is invalid");
                }
            } else if (sourceCareerId != null || sourceGeneration != 0 || ownerSequence != -1
                    || facts != null || retailQuoteDepth != null) {
                throw new IllegalArgumentException("Career UNKNOWN reference claims source data");
            }
        }
    }

    /** A prior public depth sample linked to its local source-reference id. */
    public record DepthSampleReference(PublicMarketFactFrame.DepthSample sample,
            int sourceReferenceId) {
        public DepthSampleReference {
            Objects.requireNonNull(sample, "sample");
            if (sourceReferenceId <= 0) {
                throw new IllegalArgumentException("Career depth sample source id is invalid");
            }
        }
    }

    /** Provider values decoded without constructing any exact source handle. */
    public record FactProviderValues(List<DepthSampleReference> depthHistory,
            long cachedTick, PublicMarketFactFrame cachedFrame,
            PublicMarketFactProvider.QuoteSourceSnapshot cachedQuoteSourceSnapshot,
            int cachedCurrentSourceReferenceId,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                    cachedCurrentDepthReceipt,
            List<Integer> cachedPriorSourceReferenceIds,
            List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                    cachedPriorDepthReceipts,
            int cachedRawLastTradeVolume, Map<Integer, SourceReference> sourceReferences) {
        public FactProviderValues {
            depthHistory = List.copyOf(Objects.requireNonNull(depthHistory, "depthHistory"));
            cachedPriorSourceReferenceIds = List.copyOf(Objects.requireNonNull(
                    cachedPriorSourceReferenceIds, "cachedPriorSourceReferenceIds"));
            cachedPriorDepthReceipts = List.copyOf(Objects.requireNonNull(
                    cachedPriorDepthReceipts, "cachedPriorDepthReceipts"));
            sourceReferences = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(
                    Objects.requireNonNull(sourceReferences, "sourceReferences")));
            if (cachedTick < -1L || cachedRawLastTradeVolume < 0
                    || cachedCurrentSourceReferenceId < 0
                    || depthHistory.size() > 64 || cachedPriorSourceReferenceIds.size() > 64
                    || (cachedFrame == null) != (cachedCurrentSourceReferenceId == 0)
                    || (cachedFrame == null) != (cachedCurrentDepthReceipt == null)
                    || (cachedFrame == null && !cachedPriorSourceReferenceIds.isEmpty())
                    || (cachedFrame != null && cachedPriorSourceReferenceIds.size()
                            != cachedFrame.orderBook().recentDepthSamples().size())
                    || (cachedCurrentDepthReceipt != null
                        && cachedPriorDepthReceipts.size() != cachedPriorSourceReferenceIds.size())
                    || (cachedCurrentDepthReceipt == null && !cachedPriorDepthReceipts.isEmpty())) {
                throw new IllegalArgumentException("Career decoded provider values are invalid");
            }
            int expectedId = 1;
            for (Map.Entry<Integer, SourceReference> entry : sourceReferences.entrySet()) {
                if (entry.getKey() != expectedId || entry.getValue() == null
                        || entry.getValue().id() != expectedId) {
                    throw new IllegalArgumentException(
                            "Career source-reference table is not a dense ordered prefix");
                }
                expectedId++;
            }
            for (DepthSampleReference sample : depthHistory) {
                requireReference(sourceReferences, sample.sourceReferenceId());
            }
            if (cachedCurrentSourceReferenceId != 0) {
                requireReference(sourceReferences, cachedCurrentSourceReferenceId);
            }
            for (int id : cachedPriorSourceReferenceIds) requireReference(sourceReferences, id);
        }

        private static void requireReference(Map<Integer, SourceReference> references, int id) {
            if (!references.containsKey(id)) {
                throw new IllegalArgumentException("Career source-reference id is unresolved");
            }
        }
    }

    /** Complete decoded root values; source handles are intentionally absent. */
    public record DecodedValues(long coverageStartTick, CaptureStamp stamp,
            CareerOwnerState journal, BoundedMarketSignalState.CareerOwnerState l1,
            BoundedParticipantActivityState.CareerOwnerState l2,
            FactProviderValues factProvider, TransitionArchiveState transitionArchive,
            boolean committedSourcePresent) {
        public DecodedValues {
            Objects.requireNonNull(stamp, "stamp");
            Objects.requireNonNull(journal, "journal");
            Objects.requireNonNull(l1, "l1");
            Objects.requireNonNull(l2, "l2");
            Objects.requireNonNull(factProvider, "factProvider");
            Objects.requireNonNull(transitionArchive, "transitionArchive");
        }
    }

    /** Complete Career and journal stamp captured while the root/model boundary is held. */
    public record CaptureStamp(CareerId careerId, long generation, int day,
            CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            long simulationTick, String symbol, long journalGeneration) {
        public CaptureStamp {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0
                    || simulationTick < 0 || symbol.isEmpty() || journalGeneration <= 0) {
                throw new IllegalArgumentException("Career public-intelligence stamp is invalid");
            }
        }
    }

    private final long coverageStartTick;
    private final CaptureStamp stamp;
    private final CareerOwnerState journal;
    private final BoundedMarketSignalState.CareerOwnerState l1;
    private final BoundedParticipantActivityState.CareerOwnerState l2;
    private final FactProviderState factProvider;
    private final TransitionArchiveState transitionArchive;
    private final boolean committedSourcePresent;

    CareerPublicIntelligenceOwnerSnapshot(long coverageStartTick, CaptureStamp stamp,
            CareerOwnerState journal,
            BoundedMarketSignalState.CareerOwnerState l1,
            BoundedParticipantActivityState.CareerOwnerState l2,
            PublicMarketFactProvider.CareerOwnerState factProvider,
            CareerPublicIntelligenceTransitionArchive.State transitionArchive,
            boolean committedSourcePresent) {
        this.stamp = Objects.requireNonNull(stamp, "stamp");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.committedSourcePresent = committedSourcePresent;
        if (coverageStartTick < 0L || coverageStartTick > stamp.simulationTick()
                || coverageStartTick > journal.lastProducedSimulationTick()) {
            throw new IllegalArgumentException("Career public-intelligence coverage start is invalid");
        }
        this.coverageStartTick = coverageStartTick;
        this.l1 = Objects.requireNonNull(l1, "l1");
        this.l2 = Objects.requireNonNull(l2, "l2");
        PublicMarketFactProvider.CareerOwnerState providerState =
                Objects.requireNonNull(factProvider, "factProvider");
        this.factProvider = new FactProviderState(providerState.depthHistory(),
                providerState.cachedTick(), providerState.cachedFrame() != null,
                providerState.cachedFrame(), providerState.cachedQuoteSourceSnapshot(),
                providerState.cachedCurrentDepthSource(),
                providerState.cachedCurrentDepthReceipt(), providerState.cachedPriorDepthSources(),
                providerState.cachedPriorDepthReceipts(),
                providerState.cachedRawLastTradeVolume());
        CareerPublicIntelligenceTransitionArchive.State archiveState =
                Objects.requireNonNull(transitionArchive, "transitionArchive");
        List<ArchivedTransition> archived = archiveState.entries().stream()
                .map(record -> archiveEntry(stamp.careerId(), stamp.journalGeneration(), record))
                .toList();
        this.transitionArchive = new TransitionArchiveState(archived,
                new TransitionArchiveMetadata(archiveState.archiveHighWater(),
                        archiveState.lastCompletedPassTick(),
                        ArchivePassOutcome.valueOf(archiveState.lastPassOutcome().name()),
                        archiveState.lastPreparationStamp(), archiveState.activePassStamp(),
                        archiveState.failureAuthorityOutstanding(), archiveState.candidatePending(),
                        archiveState.pendingCandidateSequence(),
                        archiveState.pendingCandidatePassStamp()));
        if (journal.generation() != stamp.journalGeneration()
                || !journal.symbol().equals(stamp.symbol())) {
            throw new IllegalArgumentException("Career public-intelligence owner stamp differs");
        }
        if (journal.sourceConfirmedHighWater() != journal.nextSequence()
                || archiveState.archiveHighWater() != journal.sourceConfirmedHighWater()
                || archiveState.activePassStamp() != 0L
                || archiveState.failureAuthorityOutstanding()
                || archiveState.candidatePending()
                || archiveState.lastPassOutcome() == CareerPublicIntelligenceTransitionArchive.PassOutcome.RESERVED
                || archiveState.lastPassOutcome() == CareerPublicIntelligenceTransitionArchive.PassOutcome.IN_DOUBT) {
            throw new IllegalArgumentException(
                    "Career public-intelligence dual-write prefix is not confirmed");
        }
        if (journal.transitions().size() > journal.retentionPolicy().maxRecords()
                || l1.transitions().size() > 256 || l2.transitions().size() > 256
                || factProvider.depthHistory().size() > 64) {
            throw new IllegalArgumentException("Career public-intelligence state exceeds its bound");
        }
    }

    public CareerId careerId() { return stamp.careerId(); }
    public String producerKind() { return PRODUCER_KIND; }
    public String producerInstance() { return PRODUCER_INSTANCE; }
    public int revision() { return REVISION; }
    public long coverageStartTick() { return coverageStartTick; }
    public CapabilityState capability() { return CapabilityState.PRESENT; }
    public CaptureStamp stamp() { return stamp; }
    public long generation() { return stamp.generation(); }
    public int day() { return stamp.day(); }
    public CareerTradingPhase phase() { return stamp.phase(); }
    public int tradingTicksCompleted() { return stamp.tradingTicksCompleted(); }
    public long phaseEpoch() { return stamp.phaseEpoch(); }
    public long simulationTick() { return stamp.simulationTick(); }
    public String symbol() { return stamp.symbol(); }
    public long journalGeneration() { return stamp.journalGeneration(); }
    public SimulationPublicIntelligenceRetentionPolicy retentionPolicy() {
        return journal.retentionPolicy();
    }
    public CareerOwnerState journal() { return journal; }
    public BoundedMarketSignalState.CareerOwnerState l1() { return l1; }
    public BoundedParticipantActivityState.CareerOwnerState l2() { return l2; }
    public FactProviderState factProvider() { return factProvider; }
    public TransitionArchiveState transitionArchive() { return transitionArchive; }
    public boolean committedSourcePresent() { return committedSourcePresent; }

    /** Returns a fixed value DTO and an identity-based source-reference table. */
    public DecodedValues decodedValues() {
        Map<CareerCurrentQuoteDepthSource, Integer> ids = new java.util.IdentityHashMap<>();
        Map<Integer, SourceReference> references = new LinkedHashMap<>();
        List<DepthSampleReference> depth = factProvider.depthHistory().stream()
                .map(entry -> new DepthSampleReference(entry.sample(),
                        referenceId(entry.source(), ids, references)))
                .toList();
        int currentId = factProvider.cachedCurrentDepthSource() == null ? 0
                : referenceId(factProvider.cachedCurrentDepthSource(), ids, references);
        List<Integer> priorIds = factProvider.cachedPriorDepthSources().stream()
                .map(source -> referenceId(source, ids, references)).toList();
        return new DecodedValues(coverageStartTick, stamp, journal, l1, l2,
                new FactProviderValues(depth, factProvider.cachedTick(), factProvider.cachedFrame(),
                        factProvider.cachedQuoteSourceSnapshot(), currentId,
                        factProvider.cachedCurrentDepthReceipt(), priorIds,
                        factProvider.cachedPriorDepthReceipts(),
                        factProvider.cachedRawLastTradeVolume(), references), transitionArchive,
                committedSourcePresent);
    }

    /** Rebuilds a snapshot from decoded values and a source bridge's resolved handles. */
    public static CareerPublicIntelligenceOwnerSnapshot fromDecodedValues(
            DecodedValues decoded, Map<Integer, CareerCurrentQuoteDepthSource> resolvedSources) {
        Objects.requireNonNull(decoded, "decoded");
        Objects.requireNonNull(resolvedSources, "resolvedSources");
        FactProviderValues values = decoded.factProvider();
        if (!resolvedSources.keySet().equals(values.sourceReferences().keySet())) {
            throw new IllegalArgumentException("Career resolved source-reference table differs");
        }
        Map<Integer, CareerCurrentQuoteDepthSource> sources = new LinkedHashMap<>();
        for (Map.Entry<Integer, SourceReference> entry : values.sourceReferences().entrySet()) {
            CareerCurrentQuoteDepthSource source = Objects.requireNonNull(
                    resolvedSources.get(entry.getKey()), "resolved source");
            requireResolvedSource(entry.getValue(), source);
            sources.put(entry.getKey(), source);
        }
        List<PublicMarketFactProvider.DepthSampleSource> history = values.depthHistory().stream()
                .map(entry -> new PublicMarketFactProvider.DepthSampleSource(entry.sample(),
                        sources.get(entry.sourceReferenceId())))
                .toList();
        CareerCurrentQuoteDepthSource current = values.cachedCurrentSourceReferenceId() == 0
                ? null : sources.get(values.cachedCurrentSourceReferenceId());
        List<CareerCurrentQuoteDepthSource> prior = values.cachedPriorSourceReferenceIds().stream()
                .map(sources::get).toList();
        requireReceiptMatches(values.cachedCurrentDepthReceipt(), current, decoded.stamp().careerId());
        for (int index = 0; index < values.cachedPriorDepthReceipts().size(); index++) {
            requireReceiptMatches(values.cachedPriorDepthReceipts().get(index), prior.get(index),
                    decoded.stamp().careerId());
        }
        PublicMarketFactProvider.CareerOwnerState provider =
                new PublicMarketFactProvider.CareerOwnerState(history, values.cachedTick(),
                        values.cachedFrame(), current, values.cachedCurrentDepthReceipt(), prior,
                        values.cachedPriorDepthReceipts(), values.cachedQuoteSourceSnapshot(),
                        values.cachedRawLastTradeVolume());
        CareerPublicIntelligenceTransitionArchive.State archive = archiveFor(decoded);
        return new CareerPublicIntelligenceOwnerSnapshot(decoded.coverageStartTick(), decoded.stamp(),
                decoded.journal(), decoded.l1(), decoded.l2(), provider, archive,
                decoded.committedSourcePresent());
    }

    public boolean hasSameEncodedValues(CareerPublicIntelligenceOwnerSnapshot other) {
        return other != null && StockMainAction.persistence.session
                .CareerPublicIntelligenceOwnerSnapshotBinaryCodec.hasSameEncoding(this, other);
    }

    private static int referenceId(CareerCurrentQuoteDepthSource source,
            Map<CareerCurrentQuoteDepthSource, Integer> ids,
            Map<Integer, SourceReference> references) {
        Integer existing = ids.get(source);
        if (existing != null) return existing;
        int id = references.size() + 1;
        CareerCurrentQuoteDepthSource.Status status = source.status();
        SourceReference reference = status == CareerCurrentQuoteDepthSource.Status.EXACT
                ? new SourceReference(id, status, source.careerId(), source.generation(),
                        source.ownerSequence(), source.facts(), source.retailQuoteDepth())
                : new SourceReference(id, status, null, 0L, -1L, null, null);
        ids.put(source, id);
        references.put(id, reference);
        return id;
    }

    private static void requireResolvedSource(SourceReference expected,
            CareerCurrentQuoteDepthSource actual) {
        if (actual.status() != expected.status()) {
            throw new IllegalArgumentException("Career resolved source status differs");
        }
        if (expected.status() == CareerCurrentQuoteDepthSource.Status.EXACT
                && (!expected.sourceCareerId().equals(actual.careerId())
                    || expected.sourceGeneration() != actual.generation()
                    || expected.ownerSequence() != actual.ownerSequence()
                    || !expected.facts().equals(actual.facts())
                    || !expected.retailQuoteDepth().equals(actual.retailQuoteDepth()))) {
            throw new IllegalArgumentException("Career resolved exact source differs");
        }
    }

    private static void requireReceiptMatches(
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt receipt,
            CareerCurrentQuoteDepthSource source, CareerId careerId) {
        if (receipt == null) return;
        if (receipt.status()
                == CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceStatus.EXACT) {
            if (source == null || source.status() != CareerCurrentQuoteDepthSource.Status.EXACT
                    || !careerId.equals(receipt.factInputKey().careerId())
                    || !source.careerId().equals(receipt.sourceCareerId())
                    || source.generation() != receipt.sourceGeneration()
                    || !source.producerKind().equals(receipt.sourceProducerKind())
                    || !source.producerInstance().equals(receipt.sourceProducerInstance())
                    || source.ownerSequence() != receipt.sourceOwnerSequence()) {
                throw new IllegalArgumentException("Career exact source receipt differs");
            }
        } else if (source == null
                || source.status() != CareerCurrentQuoteDepthSource.Status.UNKNOWN
                || !careerId.equals(receipt.factInputKey().careerId())) {
            throw new IllegalArgumentException("Career UNKNOWN source receipt differs");
        }
    }

    private static CareerPublicIntelligenceTransitionArchive.State archiveFor(
            DecodedValues decoded) {
        TransitionArchiveState archive = decoded.transitionArchive();
        List<PlayerPublicTransitionRecord> entries = archive.entries().stream().map(entry -> {
            if (!entry.identity().careerId().equals(decoded.stamp().careerId())
                    || !PRODUCER_KIND.equals(entry.identity().producerKind())
                    || !PRODUCER_INSTANCE.equals(entry.identity().producerInstance())
                    || entry.record().generation() != decoded.stamp().journalGeneration()) {
                throw new IllegalArgumentException("Career decoded archive identity differs");
            }
            return entry.record();
        }).toList();
        TransitionArchiveMetadata metadata = archive.metadata();
        return new CareerPublicIntelligenceTransitionArchive.State(entries,
                metadata.archiveHighWater(), metadata.lastCompletedPassTick(),
                CareerPublicIntelligenceTransitionArchive.PassOutcome.valueOf(
                        metadata.lastPassOutcome().name()), metadata.lastPreparationStamp(),
                metadata.activePassStamp(), metadata.failureAuthorityOutstanding(),
                metadata.candidatePending(), metadata.pendingCandidateSequence(),
                metadata.pendingCandidatePassStamp());
    }

    static ArchivedTransition archiveEntry(CareerId careerId,
            PlayerPublicTransitionRecord record) {
        Objects.requireNonNull(record, "record");
        return new ArchivedTransition(new ArchivedTransitionIdentity(careerId, PRODUCER_KIND,
                PRODUCER_INSTANCE, record.sequence()), record);
    }

    private static ArchivedTransition archiveEntry(CareerId careerId, long journalGeneration,
            PlayerPublicTransitionRecord record) {
        Objects.requireNonNull(record, "record");
        if (record.generation() != journalGeneration) {
            throw new IllegalArgumentException(
                    "Career archive record provenance differs from its journal");
        }
        return archiveEntry(careerId, record);
    }
    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }
    public HistoryCoverage rootTransitionHistoryCoverage() {
        return journal.droppedCount() == 0 ? HistoryCoverage.UNKNOWN : HistoryCoverage.INCOMPLETE;
    }
    public HistoryCoverage l1TransitionHistoryCoverage() { return HistoryCoverage.UNKNOWN; }
    public HistoryCoverage l2TransitionHistoryCoverage() { return HistoryCoverage.UNKNOWN; }
    public HistoryCoverage depthHistoryCoverage() { return HistoryCoverage.UNKNOWN; }
}
