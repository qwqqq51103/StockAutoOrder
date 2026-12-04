package StockMainAction.application.research;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Detached revisioned owner copy of the trusted Career player research notebook. */
public final class CareerPlayerResearchOwnerSnapshot {
    public static final int REVISION = 3;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_PLAYER_RESEARCH }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum HistoryCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }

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
                throw new IllegalArgumentException("Career research capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    public record EvidenceState(PlayerResearchEvidenceSnapshot source,
            PlayerEvidenceRole role, String note) {
        public EvidenceState {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(note, "note");
        }
    }

    public record TradeEvidenceState(PlayerResearchTradeEvidenceSnapshot source,
            PlayerEvidenceRole role, String note,
            CareerPlayerTradeEvidenceSourceReceipt sourceReceipt) {
        public TradeEvidenceState {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(note, "note");
        }

        public TradeEvidenceState(PlayerResearchTradeEvidenceSnapshot source,
                PlayerEvidenceRole role, String note) {
            this(source, role, note, null);
        }
    }

    public record OrderEvidenceState(PlayerResearchOrderEvidenceSnapshot source,
            CareerPlayerOrderEvidenceSourceReceipt sourceReceipt,
            PlayerResearchOrderEvidenceId evidenceId,
            PlayerEvidenceRole role, String note) {
        public OrderEvidenceState {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(sourceReceipt, "sourceReceipt");
            Objects.requireNonNull(evidenceId, "evidenceId");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(note, "note");
        }
    }

    public record HypothesisState(PlayerHypothesisId id,
            CareerResearchHypothesisId stableId, String target, String thesis, String notes,
            int confidence, PlayerHypothesisStatus status, String invalidationReason,
            long createdTick, long updatedTick, List<EvidenceState> evidence,
            List<TradeEvidenceState> tradeEvidence,
            List<OrderEvidenceState> orderEvidence) {
        public HypothesisState(PlayerHypothesisId id,
                CareerResearchHypothesisId stableId, String target, String thesis, String notes,
                int confidence, PlayerHypothesisStatus status, String invalidationReason,
                long createdTick, long updatedTick, List<EvidenceState> evidence,
                List<TradeEvidenceState> tradeEvidence) {
            this(id, stableId, target, thesis, notes, confidence, status, invalidationReason,
                    createdTick, updatedTick, evidence, tradeEvidence, List.of());
        }

        public HypothesisState {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(stableId, "stableId");
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(thesis, "thesis");
            Objects.requireNonNull(notes, "notes");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(invalidationReason, "invalidationReason");
            evidence = List.copyOf(Objects.requireNonNull(evidence, "evidence"));
            tradeEvidence = List.copyOf(Objects.requireNonNull(tradeEvidence, "tradeEvidence"));
            orderEvidence = List.copyOf(Objects.requireNonNull(orderEvidence, "orderEvidence"));
            if (target.isBlank() || thesis.isBlank() || confidence < 0 || confidence > 100
                    || createdTick < 0 || updatedTick < 0) {
                throw new IllegalArgumentException("Career research hypothesis state is invalid");
            }
        }
    }

    public record StableIdentitySequence(CareerId careerId, long nextSequence) {
        public StableIdentitySequence {
            Objects.requireNonNull(careerId, "careerId");
            if (nextSequence < 1) {
                throw new IllegalArgumentException("Career research sequence is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_PLAYER_RESEARCH;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final HistoryCoverage historyCoverage = HistoryCoverage.INCOMPLETE;
    private final long notebookGeneration;
    private final long notebookRevision;
    private final long nextHypothesisId;
    private final long nextOrderEvidenceAttachmentId;
    private final List<HypothesisState> hypotheses;
    private final StableIdentitySequence stableIdentitySequence;

    CareerPlayerResearchOwnerSnapshot(CaptureIdentity captureIdentity,
            long notebookGeneration, long notebookRevision, long nextHypothesisId,
            long nextOrderEvidenceAttachmentId,
            List<HypothesisState> hypotheses, StableIdentitySequence stableIdentitySequence) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.notebookGeneration = notebookGeneration;
        this.notebookRevision = notebookRevision;
        this.nextHypothesisId = nextHypothesisId;
        this.nextOrderEvidenceAttachmentId = nextOrderEvidenceAttachmentId;
        this.hypotheses = List.copyOf(Objects.requireNonNull(hypotheses, "hypotheses"));
        this.stableIdentitySequence = Objects.requireNonNull(
                stableIdentitySequence, "stableIdentitySequence");
        if (notebookGeneration != captureIdentity.generation()
                || nextHypothesisId < 1 || nextOrderEvidenceAttachmentId < 1
                || this.hypotheses.size() > PlayerResearchNotebook.MAX_HYPOTHESES
                || !stableIdentitySequence.careerId().equals(captureIdentity.careerId())) {
            throw new IllegalArgumentException("Career player research owner stamp is inconsistent");
        }
        validateHypotheses();
    }

    private void validateHypotheses() {
        Set<Long> localIds = new HashSet<>();
        Set<CareerResearchHypothesisId> stableIds = new HashSet<>();
        Set<Long> orderEvidenceAttachmentIds = new HashSet<>();
        long maxLocalId = 0;
        long maxStableSequence = 0;
        long maxOrderEvidenceAttachmentId = 0;
        for (HypothesisState hypothesis : hypotheses) {
            if (hypothesis == null
                    || hypothesis.id().generation() != notebookGeneration
                    || !hypothesis.stableId().careerId().equals(captureIdentity.careerId())
                    || !localIds.add(hypothesis.id().value())
                    || !stableIds.add(hypothesis.stableId())
                    || hypothesis.evidence().size() + hypothesis.tradeEvidence().size()
                            + hypothesis.orderEvidence().size()
                            > PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS) {
                throw new IllegalArgumentException("Career research hypothesis identity is invalid");
            }
            maxLocalId = Math.max(maxLocalId, hypothesis.id().value());
            maxStableSequence = Math.max(maxStableSequence, hypothesis.stableId().sequence());
            Set<String> evidenceIds = new HashSet<>();
            for (EvidenceState evidenceState : hypothesis.evidence()) {
                PlayerResearchEvidenceSnapshot source = evidenceState.source();
                if (source.sourceGeneration() != notebookGeneration
                        || !evidenceIds.add(source.sourceGeneration() + ":" + source.sourceSequence())) {
                    throw new IllegalArgumentException("Attached public evidence identity is invalid");
                }
            }
            Set<String> tradeEvidenceIds = new HashSet<>();
            for (TradeEvidenceState evidenceState : hypothesis.tradeEvidence()) {
                PlayerResearchTradeEvidenceSnapshot source = evidenceState.source();
                if (source.sourceGeneration() != notebookGeneration
                        || !tradeEvidenceIds.add(source.sourceGeneration() + ":" + source.transactionId())) {
                    throw new IllegalArgumentException("Attached trade evidence identity is invalid");
                }
                CareerPlayerTradeEvidenceSourceReceipt receipt = evidenceState.sourceReceipt();
                if (receipt != null
                        && (!receipt.careerId().equals(captureIdentity.careerId())
                                || receipt.sourceGeneration() != source.sourceGeneration())) {
                    throw new IllegalArgumentException(
                            "Attached trade evidence receipt identity is invalid");
                }
            }
            Set<CareerPlayerOrderEvidenceSourceReceipt> orderEvidenceIds = new HashSet<>();
            for (OrderEvidenceState evidenceState : hypothesis.orderEvidence()) {
                PlayerResearchOrderEvidenceSnapshot source = evidenceState.source();
                CareerPlayerOrderEvidenceSourceReceipt receipt = evidenceState.sourceReceipt();
                PlayerResearchOrderEvidenceId evidenceId = evidenceState.evidenceId();
                if (source.sourceGeneration() != notebookGeneration
                        || receipt.sourceGeneration() != notebookGeneration
                        || !receipt.careerId().equals(captureIdentity.careerId())
                        || receipt.day() != source.day()
                        || evidenceId.generation() != notebookGeneration
                        || evidenceId.sequence() >= nextOrderEvidenceAttachmentId
                        || !orderEvidenceAttachmentIds.add(evidenceId.sequence())
                        || !orderEvidenceIds.add(receipt)) {
                    throw new IllegalArgumentException(
                            "Attached order evidence identity is invalid");
                }
                maxOrderEvidenceAttachmentId = Math.max(
                        maxOrderEvidenceAttachmentId, evidenceId.sequence());
            }
        }
        if (nextHypothesisId <= maxLocalId
                || stableIdentitySequence.nextSequence() <= maxStableSequence
                || nextOrderEvidenceAttachmentId <= maxOrderEvidenceAttachmentId) {
            throw new IllegalArgumentException("Career research owner allocator is behind its IDs");
        }
    }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING, AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid || phase == CareerTradingPhase.CLOSE_PENDING) {
            throw new IllegalArgumentException("Career research stamp is not capturable");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public HistoryCoverage historyCoverage() { return historyCoverage; }
    public long notebookGeneration() { return notebookGeneration; }
    public long notebookRevision() { return notebookRevision; }
    public long nextHypothesisId() { return nextHypothesisId; }
    public long nextOrderEvidenceAttachmentId() { return nextOrderEvidenceAttachmentId; }
    public List<HypothesisState> hypotheses() { return hypotheses; }
    public StableIdentitySequence stableIdentitySequence() { return stableIdentitySequence; }

    /** Exact revision-3 value comparison used by the detached restore permit. */
    public boolean hasSameEncodedValues(CareerPlayerResearchOwnerSnapshot other) {
        return other != null && CareerPlayerResearchOwnerBinaryCodec.hasSameEncoding(this, other);
    }
}
