package StockMainAction.application.research;

import StockMainAction.application.intelligence.PlayerPublicTransitionRecord;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.intelligence.PlayerTradeHistoryFacts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Runtime-owned bounded mutable notebook. All calls are serialized by the runtime lifecycle lock. */
public final class PlayerResearchNotebook {
    public static final int MAX_HYPOTHESES = 64;
    public static final int MAX_SOURCE_OPTIONS = 20;
    public static final int MAX_PLAYER_TRADE_SOURCE_OPTIONS = PlayerTradeHistoryFacts.LIMIT;
    public static final int MAX_EVIDENCE_PER_HYPOTHESIS = 32;
    public static final int MAX_TARGET_CODE_POINTS = 100;
    public static final int MAX_THESIS_CODE_POINTS = 200;
    public static final int MAX_NOTES_CODE_POINTS = 4_000;
    public static final int MAX_EVIDENCE_NOTE_CODE_POINTS = 500;
    public static final int MAX_SOURCE_SUMMARY_CODE_POINTS = 1_200;

    private final long generation;
    private final CareerResearchIdentitySequence careerResearchIdentitySequence;
    // Keep this bounded map below its first resize threshold so put() cannot resize after linking.
    private final Map<Long, Hypothesis> hypotheses =
            new LinkedHashMap<>(MAX_HYPOTHESES * 2);
    private long nextId = 1L;
    private long nextOrderEvidenceAttachmentId = 1L;
    private long revision;

    public PlayerResearchNotebook(long generation) {
        this(generation, null);
    }

    public PlayerResearchNotebook(long generation,
            CareerResearchIdentitySequence careerResearchIdentitySequence) {
        if (generation < 1) throw new IllegalArgumentException("generation must be positive");
        this.generation = generation;
        this.careerResearchIdentitySequence = careerResearchIdentitySequence;
    }

    public long generation() { return generation; }
    public long revision() { return revision; }
    public boolean hasResearch() { return !hypotheses.isEmpty(); }

    public PlayerHypothesisId create(String target, String thesis, String notes, long tick) {
        if (hypotheses.size() >= MAX_HYPOTHESES) {
            throw new IllegalArgumentException("研究冊最多可建立 64 個假設");
        }
        validateTick(tick);
        String validatedTarget = requiredText(target, "對象", 1, MAX_TARGET_CODE_POINTS);
        String validatedThesis = requiredText(thesis, "推測內容", 1, MAX_THESIS_CODE_POINTS);
        String validatedNotes = optionalText(notes, "研究筆記", MAX_NOTES_CODE_POINTS);
        long nextRevision = Math.incrementExact(revision);
        long id = nextId;
        long nextIdAfterCreate = Math.incrementExact(id);
        PlayerHypothesisId publicId = new PlayerHypothesisId(generation, id);
        Hypothesis value;
        if (careerResearchIdentitySequence == null) {
            value = new Hypothesis(publicId, null, validatedTarget, validatedThesis,
                    validatedNotes, 50, PlayerHypothesisStatus.OPEN, "", tick, tick);
            hypotheses.put(id, value);
        } else {
            value = careerResearchIdentitySequence.commitNextHypothesisId(stableId -> {
                Hypothesis created = new Hypothesis(publicId, stableId, validatedTarget,
                        validatedThesis, validatedNotes, 50, PlayerHypothesisStatus.OPEN,
                        "", tick, tick);
                hypotheses.put(id, created);
                return created;
            });
        }
        nextId = nextIdAfterCreate;
        revision = nextRevision;
        return value.id;
    }

    public void update(PlayerHypothesisId id, String target, String thesis, String notes,
            int confidence, PlayerHypothesisStatus status, String invalidationReason, long tick) {
        Hypothesis current = require(id);
        validateTick(tick);
        if (confidence < 0 || confidence > 100) {
            throw new IllegalArgumentException("信心需介於 0 到 100");
        }
        String validatedTarget = requiredText(target, "對象", 1, MAX_TARGET_CODE_POINTS);
        String validatedThesis = requiredText(thesis, "推測內容", 1, MAX_THESIS_CODE_POINTS);
        String validatedNotes = optionalText(notes, "研究筆記", MAX_NOTES_CODE_POINTS);
        PlayerHypothesisStatus validatedStatus = Objects.requireNonNull(status, "status");
        String validatedInvalidationReason = optionalText(invalidationReason,
                "失效原因", MAX_NOTES_CODE_POINTS);
        long nextRevision = Math.incrementExact(revision);

        current.target = validatedTarget;
        current.thesis = validatedThesis;
        current.notes = validatedNotes;
        current.confidence = confidence;
        current.status = validatedStatus;
        current.invalidationReason = validatedInvalidationReason;
        current.updatedTick = tick;
        revision = nextRevision;
    }

    public void delete(PlayerHypothesisId id) {
        require(id);
        long nextRevision = Math.incrementExact(revision);
        hypotheses.remove(id.value());
        revision = nextRevision;
    }

    public void attach(PlayerHypothesisId id, PlayerResearchEvidenceSnapshot source,
            PlayerEvidenceRole role, String note, long tick) {
        Hypothesis hypothesis = require(id);
        validateTick(tick);
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(role, "role");
        String validatedNote = optionalText(note, "證據註記", MAX_EVIDENCE_NOTE_CODE_POINTS);
        if (source.sourceGeneration() != generation) {
            throw new IllegalArgumentException("公開來源不屬於目前場次");
        }
        if (hypothesis.evidenceCount() >= MAX_EVIDENCE_PER_HYPOTHESIS) {
            throw new IllegalArgumentException("每個假設最多可附加 32 筆證據");
        }
        if (hypothesis.evidence.stream().anyMatch(item -> sameSource(item.source, source))) {
            throw new IllegalArgumentException("此公開來源已附加到假設");
        }
        long nextRevision = Math.incrementExact(revision);
        Evidence evidence = new Evidence(source, role, validatedNote);
        hypothesis.evidence.add(evidence);
        hypothesis.updatedTick = tick;
        revision = nextRevision;
    }

    public void attachPlayerTradeEvidence(PlayerHypothesisId id,
            PlayerResearchTradeEvidenceSnapshot source, PlayerEvidenceRole role,
            String note, long tick) {
        attachPlayerTradeEvidence(id, source, null, role, note, tick);
    }

    /** Trusted Career E4.11 route; receipt remains private to the research owner snapshot. */
    public void attachCareerPlayerTradeEvidence(PlayerHypothesisId id,
            PlayerResearchTradeEvidenceSnapshot source,
            CareerPlayerTradeEvidenceSourceReceipt sourceReceipt,
            PlayerEvidenceRole role, String note, long tick) {
        Objects.requireNonNull(sourceReceipt, "sourceReceipt");
        CareerResearchIdentitySequence identitySequence = careerResearchIdentitySequence;
        if (identitySequence == null
                || !identitySequence.careerId().equals(sourceReceipt.careerId())
                || sourceReceipt.sourceGeneration() != generation) {
            throw new IllegalArgumentException(
                    "Career trade evidence receipt does not belong to this notebook");
        }
        attachPlayerTradeEvidence(id, source, sourceReceipt, role, note, tick);
    }

    private void attachPlayerTradeEvidence(PlayerHypothesisId id,
            PlayerResearchTradeEvidenceSnapshot source,
            CareerPlayerTradeEvidenceSourceReceipt sourceReceipt,
            PlayerEvidenceRole role, String note, long tick) {
        Hypothesis hypothesis = require(id);
        validateTick(tick);
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(role, "role");
        String validatedNote = optionalText(note, "證據註記", MAX_EVIDENCE_NOTE_CODE_POINTS);
        if (source.sourceGeneration() != generation) {
            throw new IllegalArgumentException("本人成交來源不屬於目前場次");
        }
        if (sourceReceipt != null
                && (sourceReceipt.sourceGeneration() != source.sourceGeneration()
                        || careerResearchIdentitySequence == null
                        || !sourceReceipt.careerId().equals(
                                careerResearchIdentitySequence.careerId()))) {
            throw new IllegalArgumentException("本人成交收據不屬於目前場次");
        }
        if (hypothesis.evidenceCount() >= MAX_EVIDENCE_PER_HYPOTHESIS) {
            throw new IllegalArgumentException("每個假設最多可附加 32 筆證據");
        }
        if (hypothesis.playerTradeEvidence.stream().anyMatch(item -> sameTradeSource(item.source, source))) {
            throw new IllegalArgumentException("此本人成交已附加到假設");
        }
        long nextRevision = Math.incrementExact(revision);
        TradeEvidence evidence = new TradeEvidence(source, role, validatedNote, sourceReceipt);
        hypothesis.playerTradeEvidence.add(evidence);
        hypothesis.updatedTick = tick;
        revision = nextRevision;
    }

    /** Trusted Career route; the source receipt is retained only in the owner copy. */
    public void attachCareerPlayerOrderEvidence(PlayerHypothesisId id,
            PlayerResearchOrderEvidenceSnapshot source,
            CareerPlayerOrderEvidenceSourceReceipt sourceReceipt,
            PlayerEvidenceRole role, String note, long tick) {
        Hypothesis hypothesis = require(id);
        validateTick(tick);
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(sourceReceipt, "sourceReceipt");
        Objects.requireNonNull(role, "role");
        String validatedNote = optionalText(note, "證據註記", MAX_EVIDENCE_NOTE_CODE_POINTS);
        CareerResearchIdentitySequence identitySequence = careerResearchIdentitySequence;
        if (source.sourceGeneration() != generation
                || sourceReceipt.sourceGeneration() != generation
                || sourceReceipt.day() != source.day()
                || identitySequence == null
                || !identitySequence.careerId().equals(sourceReceipt.careerId())) {
            throw new IllegalArgumentException("本人撤單來源收據不屬於目前場次");
        }
        if (hypothesis.evidenceCount() >= MAX_EVIDENCE_PER_HYPOTHESIS) {
            throw new IllegalArgumentException("每個假設最多可附加 32 筆證據");
        }
        if (hypothesis.orderEvidence.stream().anyMatch(item ->
                item.sourceReceipt().equals(sourceReceipt))) {
            throw new IllegalArgumentException("此本人撤單已附加到假設");
        }
        long sequence = nextOrderEvidenceAttachmentId;
        long nextSequence = Math.incrementExact(sequence);
        long nextRevision = Math.incrementExact(revision);
        PlayerResearchOrderEvidenceId evidenceId =
                PlayerResearchOrderEvidenceId.issue(generation, sequence);
        OrderEvidence evidence = new OrderEvidence(source, sourceReceipt,
                evidenceId, role, validatedNote);
        hypothesis.orderEvidence.add(evidence);
        nextOrderEvidenceAttachmentId = nextSequence;
        hypothesis.updatedTick = tick;
        revision = nextRevision;
    }

    public void removeEvidence(PlayerHypothesisId id, long sourceGeneration, long sourceSequence,
            long tick) {
        Hypothesis hypothesis = require(id);
        validateTick(tick);
        int evidenceIndex = -1;
        for (int i = 0; i < hypothesis.evidence.size(); i++) {
            PlayerResearchEvidenceSnapshot source = hypothesis.evidence.get(i).source;
            if (source.sourceGeneration() == sourceGeneration
                    && source.sourceSequence() == sourceSequence) {
                evidenceIndex = i;
                break;
            }
        }
        if (evidenceIndex < 0) throw new IllegalArgumentException("找不到要移除的公開證據");
        long nextRevision = Math.incrementExact(revision);
        hypothesis.evidence.remove(evidenceIndex);
        hypothesis.updatedTick = tick;
        revision = nextRevision;
    }

    public void removePlayerTradeEvidence(PlayerHypothesisId id, long sourceGeneration,
            String transactionId, long tick) {
        Hypothesis hypothesis = require(id);
        validateTick(tick);
        String sourceId = Objects.requireNonNull(transactionId, "transactionId");
        int evidenceIndex = -1;
        for (int i = 0; i < hypothesis.playerTradeEvidence.size(); i++) {
            PlayerResearchTradeEvidenceSnapshot source =
                    hypothesis.playerTradeEvidence.get(i).source;
            if (source.sourceGeneration() == sourceGeneration
                    && source.transactionId().equals(sourceId)) {
                evidenceIndex = i;
                break;
            }
        }
        if (evidenceIndex < 0) {
            throw new IllegalArgumentException("找不到要移除的本人成交證據");
        }
        long nextRevision = Math.incrementExact(revision);
        hypothesis.playerTradeEvidence.remove(evidenceIndex);
        hypothesis.updatedTick = tick;
        revision = nextRevision;
    }

    /** Removes one attached order fact by its notebook-issued opaque identity. */
    public void removePlayerOrderEvidence(PlayerHypothesisId id,
            PlayerResearchOrderEvidenceId evidenceId, long tick) {
        Hypothesis hypothesis = require(id);
        validateTick(tick);
        Objects.requireNonNull(evidenceId, "evidenceId");
        if (evidenceId.generation() != generation) {
            throw new IllegalArgumentException("本人撤單證據所屬場次已變更");
        }
        int evidenceIndex = -1;
        for (int i = 0; i < hypothesis.orderEvidence.size(); i++) {
            if (hypothesis.orderEvidence.get(i).evidenceId().equals(evidenceId)) {
                evidenceIndex = i;
                break;
            }
        }
        if (evidenceIndex < 0) {
            throw new IllegalArgumentException("找不到要移除的本人撤單證據");
        }
        long nextRevision = Math.incrementExact(revision);
        hypothesis.orderEvidence.remove(evidenceIndex);
        hypothesis.updatedTick = tick;
        revision = nextRevision;
    }

    public PlayerResearchWorkspaceView snapshot(long tick, String symbol,
            List<PlayerPublicTransitionRecord> retainedSources) {
        return snapshot(tick, symbol, retainedSources, List.of());
    }

    public PlayerResearchWorkspaceView snapshot(long tick, String symbol,
            List<PlayerPublicTransitionRecord> retainedSources,
            List<PlayerResearchTradeEvidenceOption> retainedPlayerTrades) {
        validateTick(tick);
        String cleanSymbol = Objects.requireNonNull(symbol, "symbol").strip();
        Set<SourceKey> retained = new HashSet<>();
        Set<PlayerTradeSourceKey> retainedTrades = new HashSet<>();
        List<PlayerResearchEvidenceOption> options = new ArrayList<>();
        List<PlayerResearchTradeEvidenceOption> tradeOptions = new ArrayList<>();
        if (retainedSources != null) {
            retainedSources.stream().filter(record -> record.generation() == generation)
                    .forEach(record -> retained.add(
                            new SourceKey(record.generation(), record.sequence())));
            retainedSources.stream().filter(record -> record.generation() == generation)
                    .sorted(Comparator.comparingLong(PlayerPublicTransitionRecord::sequence).reversed())
                    .limit(MAX_SOURCE_OPTIONS)
                    .forEach(record -> options.add(toOption(record, cleanSymbol)));
        }
        if (retainedPlayerTrades != null) {
            retainedPlayerTrades.stream().filter(option -> option.generation() == generation)
                    .forEach(option -> retainedTrades.add(
                            new PlayerTradeSourceKey(option.generation(), option.transactionId())));
            retainedPlayerTrades.stream().filter(option -> option.generation() == generation)
                    .limit(MAX_PLAYER_TRADE_SOURCE_OPTIONS).forEach(tradeOptions::add);
        }
        List<PlayerResearchHypothesisView> views = hypotheses.values().stream()
                .map(item -> item.view(retained, retainedTrades))
                .toList();
        return new PlayerResearchWorkspaceView(generation, revision, tick, views, options,
                tradeOptions);
    }

    /** Copies authoritative Career notebook state only under the active root permit. */
    public CareerPlayerResearchOwnerSnapshot captureCareerOwnerSnapshotFromRoot(
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerPlayerResearchOwnerCapturePermit rootPermit) {
        Objects.requireNonNull(rootPermit, "rootPermit");
        CareerResearchIdentitySequence identitySequence = careerResearchIdentitySequence;
        if (identitySequence == null) {
            throw new IllegalStateException(
                    "Career research owner requires its stable identity sequence");
        }
        CareerId sequenceCareerId = identitySequence.careerId();
        CareerPlayerResearchOwnerSnapshot.CaptureIdentity identity =
                rootPermit.consumeFor(this, identitySequence, sequenceCareerId);
        CareerResearchIdentitySequence.State sequenceState =
                identitySequence.captureStateForOwnerCopy();
        if (!sequenceCareerId.equals(sequenceState.careerId())) {
            throw new IllegalStateException("Career research identity sequence changed owner");
        }
        List<CareerPlayerResearchOwnerSnapshot.HypothesisState> copiedHypotheses =
                new ArrayList<>(hypotheses.size());
        for (Map.Entry<Long, Hypothesis> entry : hypotheses.entrySet()) {
            Hypothesis hypothesis = entry.getValue();
            if (hypothesis == null || entry.getKey() == null
                    || entry.getKey().longValue() != hypothesis.id.value()) {
                throw new IllegalStateException("Career research notebook index is inconsistent");
            }
            List<CareerPlayerResearchOwnerSnapshot.EvidenceState> evidence =
                    hypothesis.evidence.stream()
                            .map(item -> new CareerPlayerResearchOwnerSnapshot.EvidenceState(
                                    item.source(), item.role(), item.note()))
                            .toList();
            List<CareerPlayerResearchOwnerSnapshot.TradeEvidenceState> tradeEvidence =
                    hypothesis.playerTradeEvidence.stream()
                            .map(item -> new CareerPlayerResearchOwnerSnapshot.TradeEvidenceState(
                                    item.source(), item.role(), item.note(), item.sourceReceipt()))
                            .toList();
            List<CareerPlayerResearchOwnerSnapshot.OrderEvidenceState> orderEvidence =
                    hypothesis.orderEvidence.stream()
                            .map(item -> new CareerPlayerResearchOwnerSnapshot.OrderEvidenceState(
                                    item.source(), item.sourceReceipt(), item.evidenceId(),
                                    item.role(), item.note()))
                            .toList();
            copiedHypotheses.add(new CareerPlayerResearchOwnerSnapshot.HypothesisState(
                    hypothesis.id, hypothesis.stableId, hypothesis.target, hypothesis.thesis,
                    hypothesis.notes, hypothesis.confidence, hypothesis.status,
                    hypothesis.invalidationReason, hypothesis.createdTick,
                    hypothesis.updatedTick, evidence, tradeEvidence, orderEvidence));
        }
        CareerPlayerResearchOwnerSnapshot.StableIdentitySequence stableSequence =
                new CareerPlayerResearchOwnerSnapshot.StableIdentitySequence(
                        sequenceState.careerId(), sequenceState.nextSequence());
        rootPermit.assertConsumedActiveFor(this, identitySequence,
                sequenceState.careerId(), identity);
        return new CareerPlayerResearchOwnerSnapshot(identity, generation, revision, nextId,
                nextOrderEvidenceAttachmentId, copiedHypotheses, stableSequence);
    }

    /** Rebuilds the captured Career notebook inside one unpublished detached generation. */
    public void restoreCareerOwnerSnapshotFromDetached(
            CareerPlayerResearchOwnerSnapshot snapshot,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerPlayerResearchOwnerRestorePermit restorePermit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(restorePermit, "restorePermit");
        CareerPlayerResearchOwnerSnapshot decodedSnapshot =
                CareerPlayerResearchOwnerBinaryCodec.roundTrip(snapshot);
        if (!CareerPlayerResearchOwnerBinaryCodec.hasSameEncoding(snapshot, decodedSnapshot)) {
            throw new IllegalStateException(
                    "Career PlayerResearch binary round-trip changed the source owner");
        }
        restorePermit.bindDecodedSnapshotForRestore(decodedSnapshot);
        snapshot = decodedSnapshot;
        CareerResearchIdentitySequence identitySequence = careerResearchIdentitySequence;
        CareerPlayerResearchOwnerSnapshot.CaptureIdentity identity = snapshot.captureIdentity();
        CareerPlayerResearchOwnerSnapshot.StableIdentitySequence stableSequence =
                snapshot.stableIdentitySequence();
        CareerResearchIdentitySequence.State currentSequenceState = identitySequence == null
                ? null : identitySequence.captureStateForOwnerCopy();
        if (identitySequence == null || !identity.careerId().equals(stableSequence.careerId())
                || currentSequenceState == null
                || !currentSequenceState.careerId().equals(stableSequence.careerId())
                || currentSequenceState.nextSequence() != stableSequence.nextSequence()
                || snapshot.notebookGeneration() != identity.generation()
                || revision != 0L || nextId != 1L || nextOrderEvidenceAttachmentId != 1L
                || !hypotheses.isEmpty()) {
            throw new IllegalArgumentException(
                    "Career research detached restore target is not a fresh matching owner");
        }
        long targetGeneration = restorePermit.targetGenerationFor(snapshot);
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(identity.generation(), 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career research source generation cannot be advanced", overflow);
        }
        if (generation != targetGeneration || targetGeneration != expectedTargetGeneration) {
            throw new IllegalArgumentException(
                    "Career research target generation is not the next generation");
        }

        Map<Long, Hypothesis> restored = new LinkedHashMap<>();
        for (CareerPlayerResearchOwnerSnapshot.HypothesisState state : snapshot.hypotheses()) {
            validateTick(state.createdTick());
            validateTick(state.updatedTick());
            if (!state.stableId().careerId().equals(identity.careerId())) {
                throw new IllegalArgumentException("Career hypothesis stable identity changed");
            }
            PlayerHypothesisId targetId = new PlayerHypothesisId(
                    targetGeneration, state.id().value());
            Hypothesis hypothesis = new Hypothesis(targetId, state.stableId(),
                    requiredText(state.target(), "對象", 1, MAX_TARGET_CODE_POINTS),
                    requiredText(state.thesis(), "推測內容", 1, MAX_THESIS_CODE_POINTS),
                    optionalText(state.notes(), "研究筆記", MAX_NOTES_CODE_POINTS),
                    state.confidence(), Objects.requireNonNull(state.status(), "status"),
                    optionalText(state.invalidationReason(), "失效原因", MAX_NOTES_CODE_POINTS),
                    state.createdTick(), state.updatedTick());
            for (CareerPlayerResearchOwnerSnapshot.EvidenceState evidence : state.evidence()) {
                PlayerResearchEvidenceSnapshot source = evidence.source();
                if (source.sourceGeneration() != identity.generation()) {
                    throw new IllegalArgumentException(
                            "Career public evidence source generation changed");
                }
                hypothesis.evidence.add(new Evidence(new PlayerResearchEvidenceSnapshot(
                        targetGeneration, source.sourceSequence(), source.symbol(), source.layer(),
                        source.publicType(), source.transitionKind(), source.observedTick(),
                        source.direction(), source.strength(), source.summary(),
                        source.summaryComplete()), evidence.role(), evidence.note()));
            }
            for (CareerPlayerResearchOwnerSnapshot.TradeEvidenceState evidence
                    : state.tradeEvidence()) {
                PlayerResearchTradeEvidenceSnapshot source = evidence.source();
                if (source.sourceGeneration() != identity.generation()) {
                    throw new IllegalArgumentException(
                            "Career trade evidence source generation changed");
                }
                CareerPlayerTradeEvidenceSourceReceipt sourceReceipt = evidence.sourceReceipt();
                CareerPlayerTradeEvidenceSourceReceipt targetReceipt = sourceReceipt == null
                        ? null : new CareerPlayerTradeEvidenceSourceReceipt(
                                identity.careerId(), targetGeneration,
                                sourceReceipt.producerKind(), sourceReceipt.producerInstance(),
                                sourceReceipt.producerSequence());
                hypothesis.playerTradeEvidence.add(new TradeEvidence(
                        new PlayerResearchTradeEvidenceSnapshot(targetGeneration,
                                source.transactionId(), source.symbol(), source.playerSide(),
                                source.price(), source.volume(), source.simulationTick(),
                                source.counterpartyLabel(), source.counterpartyLabelStatus()),
                        evidence.role(), evidence.note(), targetReceipt));
            }
            for (CareerPlayerResearchOwnerSnapshot.OrderEvidenceState evidence
                    : state.orderEvidence()) {
                PlayerResearchOrderEvidenceSnapshot source = evidence.source();
                CareerPlayerOrderEvidenceSourceReceipt sourceReceipt = evidence.sourceReceipt();
                PlayerResearchOrderEvidenceId sourceEvidenceId = evidence.evidenceId();
                if (source.sourceGeneration() != identity.generation()
                        || sourceReceipt.sourceGeneration() != identity.generation()
                        || sourceEvidenceId.generation() != identity.generation()) {
                    throw new IllegalArgumentException(
                            "Career order evidence source generation changed");
                }
                hypothesis.orderEvidence.add(new OrderEvidence(
                        new PlayerResearchOrderEvidenceSnapshot(targetGeneration,
                                source.orderId(), source.symbol(), source.playerSide(),
                                source.submittedLimitPrice(), source.acceptedLimitPrice(),
                                source.cancelledQuantity(), source.day(), source.logicalTick(),
                                source.cancellationSource()),
                        new CareerPlayerOrderEvidenceSourceReceipt(identity.careerId(),
                                targetGeneration, sourceReceipt.producerKind(),
                                sourceReceipt.producerInstance(), sourceReceipt.producerSequence(),
                                sourceReceipt.day()),
                        PlayerResearchOrderEvidenceId.issue(targetGeneration,
                                sourceEvidenceId.sequence()), evidence.role(), evidence.note()));
            }
            if (restored.put(targetId.value(), hypothesis) != null) {
                throw new IllegalArgumentException("Career research local identity is duplicated");
            }
        }
        if (snapshot.nextHypothesisId() <= restored.keySet().stream()
                        .mapToLong(Long::longValue).max().orElse(0L)
                || snapshot.nextOrderEvidenceAttachmentId() < 1L) {
            throw new IllegalArgumentException("Career research allocators are invalid");
        }

        hypotheses.putAll(restored);
        nextId = snapshot.nextHypothesisId();
        nextOrderEvidenceAttachmentId = snapshot.nextOrderEvidenceAttachmentId();
        revision = snapshot.notebookRevision();
        if (generation != targetGeneration || hypotheses.size() != restored.size()
                || !readbackHypothesisStates(hypotheses).equals(
                        rebaseHypothesisStatesForReadback(snapshot, targetGeneration))
                || nextId != snapshot.nextHypothesisId()
                || nextOrderEvidenceAttachmentId != snapshot.nextOrderEvidenceAttachmentId()
                || revision != snapshot.notebookRevision()
                || !identitySequence.matchesState(stableSequence.careerId(),
                        stableSequence.nextSequence())) {
            throw new IllegalStateException("Career PlayerResearch target readback failed");
        }
        restorePermit.consumeFor(this, identitySequence, snapshot);
    }

    private static List<CareerPlayerResearchOwnerSnapshot.HypothesisState>
            readbackHypothesisStates(Map<Long, Hypothesis> target) {
        List<CareerPlayerResearchOwnerSnapshot.HypothesisState> result =
                new ArrayList<>(target.size());
        for (Map.Entry<Long, Hypothesis> entry : target.entrySet()) {
            Hypothesis hypothesis = entry.getValue();
            if (entry.getKey() == null || hypothesis == null
                    || entry.getKey().longValue() != hypothesis.id.value()) {
                throw new IllegalStateException(
                        "Career research target hypothesis index differs from its owner");
            }
            List<CareerPlayerResearchOwnerSnapshot.EvidenceState> evidence =
                    hypothesis.evidence.stream()
                            .map(item -> new CareerPlayerResearchOwnerSnapshot.EvidenceState(
                                    item.source(), item.role(), item.note()))
                            .toList();
            List<CareerPlayerResearchOwnerSnapshot.TradeEvidenceState> tradeEvidence =
                    hypothesis.playerTradeEvidence.stream()
                            .map(item -> new CareerPlayerResearchOwnerSnapshot.TradeEvidenceState(
                                    item.source(), item.role(), item.note(), item.sourceReceipt()))
                            .toList();
            List<CareerPlayerResearchOwnerSnapshot.OrderEvidenceState> orderEvidence =
                    hypothesis.orderEvidence.stream()
                            .map(item -> new CareerPlayerResearchOwnerSnapshot.OrderEvidenceState(
                                    item.source(), item.sourceReceipt(), item.evidenceId(),
                                    item.role(), item.note()))
                            .toList();
            result.add(new CareerPlayerResearchOwnerSnapshot.HypothesisState(
                    hypothesis.id, hypothesis.stableId, hypothesis.target, hypothesis.thesis,
                    hypothesis.notes, hypothesis.confidence, hypothesis.status,
                    hypothesis.invalidationReason, hypothesis.createdTick,
                    hypothesis.updatedTick, evidence, tradeEvidence, orderEvidence));
        }
        return List.copyOf(result);
    }

    private static List<CareerPlayerResearchOwnerSnapshot.HypothesisState>
            rebaseHypothesisStatesForReadback(CareerPlayerResearchOwnerSnapshot snapshot,
                    long targetGeneration) {
        CareerPlayerResearchOwnerSnapshot.CaptureIdentity identity = snapshot.captureIdentity();
        List<CareerPlayerResearchOwnerSnapshot.HypothesisState> result =
                new ArrayList<>(snapshot.hypotheses().size());
        for (CareerPlayerResearchOwnerSnapshot.HypothesisState sourceState
                : snapshot.hypotheses()) {
            List<CareerPlayerResearchOwnerSnapshot.EvidenceState> evidence =
                    sourceState.evidence().stream().map(item -> {
                        PlayerResearchEvidenceSnapshot source = item.source();
                        return new CareerPlayerResearchOwnerSnapshot.EvidenceState(
                                new PlayerResearchEvidenceSnapshot(targetGeneration,
                                        source.sourceSequence(), source.symbol(), source.layer(),
                                        source.publicType(), source.transitionKind(),
                                        source.observedTick(), source.direction(), source.strength(),
                                        source.summary(), source.summaryComplete()),
                                item.role(), item.note());
                    }).toList();
            List<CareerPlayerResearchOwnerSnapshot.TradeEvidenceState> tradeEvidence =
                    sourceState.tradeEvidence().stream().map(item -> {
                        PlayerResearchTradeEvidenceSnapshot source = item.source();
                        CareerPlayerTradeEvidenceSourceReceipt receipt = item.sourceReceipt();
                        CareerPlayerTradeEvidenceSourceReceipt targetReceipt = receipt == null
                                ? null : new CareerPlayerTradeEvidenceSourceReceipt(
                                        identity.careerId(), targetGeneration,
                                        receipt.producerKind(), receipt.producerInstance(),
                                        receipt.producerSequence());
                        return new CareerPlayerResearchOwnerSnapshot.TradeEvidenceState(
                                new PlayerResearchTradeEvidenceSnapshot(targetGeneration,
                                        source.transactionId(), source.symbol(),
                                        source.playerSide(), source.price(), source.volume(),
                                        source.simulationTick(), source.counterpartyLabel(),
                                        source.counterpartyLabelStatus()),
                                item.role(), item.note(), targetReceipt);
                    }).toList();
            List<CareerPlayerResearchOwnerSnapshot.OrderEvidenceState> orderEvidence =
                    sourceState.orderEvidence().stream().map(item -> {
                        PlayerResearchOrderEvidenceSnapshot source = item.source();
                        CareerPlayerOrderEvidenceSourceReceipt receipt = item.sourceReceipt();
                        PlayerResearchOrderEvidenceId evidenceId = item.evidenceId();
                        return new CareerPlayerResearchOwnerSnapshot.OrderEvidenceState(
                                new PlayerResearchOrderEvidenceSnapshot(targetGeneration,
                                        source.orderId(), source.symbol(), source.playerSide(),
                                        source.submittedLimitPrice(), source.acceptedLimitPrice(),
                                        source.cancelledQuantity(), source.day(),
                                        source.logicalTick(), source.cancellationSource()),
                                new CareerPlayerOrderEvidenceSourceReceipt(identity.careerId(),
                                        targetGeneration, receipt.producerKind(),
                                        receipt.producerInstance(), receipt.producerSequence(),
                                        receipt.day()),
                                PlayerResearchOrderEvidenceId.issue(
                                        targetGeneration, evidenceId.sequence()),
                                item.role(), item.note());
                    }).toList();
            result.add(new CareerPlayerResearchOwnerSnapshot.HypothesisState(
                    new PlayerHypothesisId(targetGeneration, sourceState.id().value()),
                    sourceState.stableId(), sourceState.target(), sourceState.thesis(),
                    sourceState.notes(), sourceState.confidence(), sourceState.status(),
                    sourceState.invalidationReason(), sourceState.createdTick(),
                    sourceState.updatedTick(), evidence, tradeEvidence, orderEvidence));
        }
        return List.copyOf(result);
    }

    public PlayerResearchEvidenceSnapshot snapshotSource(
            PlayerPublicTransitionRecord record, String symbol) {
        Objects.requireNonNull(record, "record");
        if (record.generation() != generation) throw new IllegalArgumentException("公開來源場次已變更");
        PlayerResearchEvidenceOption option = toOption(record,
                Objects.requireNonNull(symbol, "symbol").strip());
        return new PlayerResearchEvidenceSnapshot(option.generation(), option.sequence(),
                option.symbol(), option.layer(), option.publicType(), option.transitionKind(),
                option.observedTick(), option.direction(), option.strength(), option.summary(),
                option.summaryComplete());
    }

    private Hypothesis require(PlayerHypothesisId id) {
        Objects.requireNonNull(id, "id");
        if (id.generation() != generation) throw new IllegalArgumentException("假設不屬於目前場次");
        Hypothesis result = hypotheses.get(id.value());
        if (result == null) throw new IllegalArgumentException("找不到這個假設");
        return result;
    }

    private static PlayerResearchEvidenceOption toOption(
            PlayerPublicTransitionRecord record, String symbol) {
        StringBuilder summary = new StringBuilder();
        summary.append(record.layer()).append(" / ").append(record.publicType())
                .append(" / ").append(record.transitionKind())
                .append(" / ").append(record.direction())
                .append(" / ").append(record.strength());
        for (var item : record.evidence()) {
            summary.append("\n").append(item.key()).append(": ").append(item.data());
        }
        boolean complete = codePoints(summary.toString()) <= MAX_SOURCE_SUMMARY_CODE_POINTS;
        String bounded = truncateCodePoints(summary.toString(), MAX_SOURCE_SUMMARY_CODE_POINTS);
        return new PlayerResearchEvidenceOption(record.generation(), record.sequence(), symbol,
                record.layer(), record.publicType(), record.transitionKind(), record.observedTick(),
                record.direction().name(), record.strength(), bounded, complete);
    }

    private static boolean sameSource(PlayerResearchEvidenceSnapshot left,
            PlayerResearchEvidenceSnapshot right) {
        return left.sourceGeneration() == right.sourceGeneration()
                && left.sourceSequence() == right.sourceSequence();
    }

    private static boolean sameTradeSource(PlayerResearchTradeEvidenceSnapshot left,
            PlayerResearchTradeEvidenceSnapshot right) {
        return left.sourceGeneration() == right.sourceGeneration()
                && left.transactionId().equals(right.transactionId());
    }

    private static String requiredText(String value, String label, int min, int max) {
        String result = Objects.requireNonNull(value, label).strip();
        int length = codePoints(result);
        if (length < min || length > max) {
            throw new IllegalArgumentException(label + "長度需為 " + min + " 到 " + max + " 個字元");
        }
        return result;
    }

    private static String optionalText(String value, String label, int max) {
        String result = value == null ? "" : value;
        if (codePoints(result) > max) {
            throw new IllegalArgumentException(label + "不可超過 " + max + " 個字元");
        }
        return result;
    }

    private static int codePoints(String value) {
        return value.codePointCount(0, value.length());
    }

    private static String truncateCodePoints(String value, int max) {
        int count = codePoints(value);
        if (count <= max) return value;
        return value.substring(0, value.offsetByCodePoints(0, max));
    }

    private static void validateTick(long tick) {
        if (tick < 0) throw new IllegalArgumentException("simulation tick must not be negative");
    }

    private record SourceKey(long generation, long sequence) { }
    private record PlayerTradeSourceKey(long generation, String transactionId) { }

    private static final class Hypothesis {
        private final PlayerHypothesisId id;
        private final CareerResearchHypothesisId stableId;
        private String target;
        private String thesis;
        private String notes;
        private int confidence;
        private PlayerHypothesisStatus status;
        private String invalidationReason;
        private final long createdTick;
        private long updatedTick;
        private final List<Evidence> evidence = new ArrayList<>();
        private final List<TradeEvidence> playerTradeEvidence = new ArrayList<>();
        private final List<OrderEvidence> orderEvidence = new ArrayList<>();

        private Hypothesis(PlayerHypothesisId id, CareerResearchHypothesisId stableId,
                String target, String thesis, String notes,
                int confidence, PlayerHypothesisStatus status, String invalidationReason,
                long createdTick, long updatedTick) {
            this.id = id;
            this.stableId = stableId;
            this.target = target;
            this.thesis = thesis;
            this.notes = notes;
            this.confidence = confidence;
            this.status = status;
            this.invalidationReason = invalidationReason;
            this.createdTick = createdTick;
            this.updatedTick = updatedTick;
        }

        private int evidenceCount() {
            return evidence.size() + playerTradeEvidence.size() + orderEvidence.size();
        }

        private PlayerResearchHypothesisView view(Set<SourceKey> retained,
                Set<PlayerTradeSourceKey> retainedTrades) {
            List<PlayerResearchEvidenceView> evidenceViews = evidence.stream()
                    .map(item -> new PlayerResearchEvidenceView(item.source, item.role, item.note,
                            retained.contains(new SourceKey(item.source.sourceGeneration(),
                                    item.source.sourceSequence()))))
                    .toList();
            List<PlayerResearchTradeEvidenceView> tradeEvidenceViews = playerTradeEvidence.stream()
                    .map(item -> new PlayerResearchTradeEvidenceView(item.source, item.role, item.note,
                            retainedTrades.contains(new PlayerTradeSourceKey(
                                    item.source.sourceGeneration(), item.source.transactionId()))))
                    .toList();
            List<PlayerResearchOrderEvidenceView> orderEvidenceViews = orderEvidence.stream()
                    .map(item -> new PlayerResearchOrderEvidenceView(item.evidenceId(),
                            item.source(), item.role(), item.note()))
                    .toList();
            return new PlayerResearchHypothesisView(id, target, thesis, notes, confidence,
                    status, invalidationReason, createdTick, updatedTick, evidenceViews,
                    tradeEvidenceViews, orderEvidenceViews);
        }
    }

    private record Evidence(PlayerResearchEvidenceSnapshot source,
            PlayerEvidenceRole role, String note) { }

    private record TradeEvidence(PlayerResearchTradeEvidenceSnapshot source,
            PlayerEvidenceRole role, String note,
            CareerPlayerTradeEvidenceSourceReceipt sourceReceipt) { }

    private record OrderEvidence(PlayerResearchOrderEvidenceSnapshot source,
            CareerPlayerOrderEvidenceSourceReceipt sourceReceipt,
            PlayerResearchOrderEvidenceId evidenceId,
            PlayerEvidenceRole role, String note) { }
}
