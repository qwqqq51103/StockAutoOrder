package StockMainAction.model;

import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.agent.BlackSharkBeliefUpdatePolicy;
import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.BeliefCapacityPolicy;
import StockMainAction.model.belief.BeliefDecayPolicy;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefProposition;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefSubjectKind;
import StockMainAction.model.belief.BeliefUpdatePolicy;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.EvidenceContributionSummary;
import StockMainAction.model.belief.EvidenceDirection;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/** Explicit bounded revision-1 schema for Black Shark's detached Belief owner. */
final class CareerBlackSharkBeliefOwnerBinaryCodec {
    private static final int MAGIC = 0x43425331; // CBS1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_TEXT_BYTES = 4_096;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_COLLECTION_ITEMS = 1_000_000;
    private static final Comparator<BeliefKey> KEY_ORDER =
            Comparator.comparing(BeliefKey::qualifiedId)
                    .thenComparing(key -> key.subject().kind().name())
                    .thenComparing(key -> key.subject().stableKey())
                    .thenComparing(key -> key.proposition().namespace())
                    .thenComparing(key -> key.proposition().propositionId())
                    .thenComparing(key -> key.proposition().category())
                    .thenComparingInt(key -> key.proposition().version());

    private CareerBlackSharkBeliefOwnerBinaryCodec() { }

    static byte[] encode(CareerBlackSharkBeliefOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeEnum(output, snapshot.ownerKind());
                writeText(output, snapshot.stableInstanceId());
                writeText(output, snapshot.actorId());
                writeText(output, snapshot.participantInstanceId());
                output.writeInt(snapshot.revision());
                writeEnum(output, snapshot.capability());
                writeEnum(output, snapshot.productionContinuity());
                writeEnum(output, snapshot.stateCoverage());
                writeIdentity(output, snapshot.captureIdentity());
                writeEnum(output, snapshot.modelCachedMode());
                writeRuntimeState(output, snapshot.runtimeState());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career Black Shark Belief encode failed", impossible);
        }
    }

    static CareerBlackSharkBeliefOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief schema is unsupported");
            }
            CareerBlackSharkBeliefOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerBlackSharkBeliefOwnerSnapshot.OwnerKind.class, budget);
            String stableId = readText(input, budget);
            String actorId = readText(input, budget);
            String participantId = readText(input, budget);
            int revision = input.readInt();
            CareerBlackSharkBeliefOwnerSnapshot.Capability capability = readEnum(input,
                    CareerBlackSharkBeliefOwnerSnapshot.Capability.class, budget);
            CareerBlackSharkBeliefOwnerSnapshot.ProductionContinuity continuity = readEnum(
                    input, CareerBlackSharkBeliefOwnerSnapshot.ProductionContinuity.class, budget);
            CareerBlackSharkBeliefOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerBlackSharkBeliefOwnerSnapshot.StateCoverage.class, budget);
            CareerBlackSharkBeliefOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            BlackSharkBeliefRuntimeMode cachedMode = readEnum(input,
                    BlackSharkBeliefRuntimeMode.class, budget);
            CareerBlackSharkBeliefOwnerSnapshot.RuntimeState runtimeState =
                    readRuntimeState(input, budget);
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief payload has trailing bytes");
            }
            if (ownerKind != CareerBlackSharkBeliefOwnerSnapshot.OwnerKind
                            .CAREER_BLACK_SHARK_BELIEF
                    || !CareerBlackSharkBeliefOwnerSnapshot.STABLE_INSTANCE_ID.equals(stableId)
                    || !CareerBlackSharkBeliefOwnerSnapshot.ACTOR_ID.equals(actorId)
                    || !CareerBlackSharkBeliefOwnerSnapshot.PARTICIPANT_INSTANCE_ID
                            .equals(participantId)
                    || revision != CareerBlackSharkBeliefOwnerSnapshot.REVISION
                    || capability != CareerBlackSharkBeliefOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerBlackSharkBeliefOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerBlackSharkBeliefOwnerSnapshot.StateCoverage.INCOMPLETE) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief owner metadata is invalid");
            }
            CareerBlackSharkBeliefOwnerSnapshot snapshot =
                    new CareerBlackSharkBeliefOwnerSnapshot(identity, cachedMode, runtimeState);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career Black Shark Belief payload is malformed", failure);
        }
    }

    static CareerBlackSharkBeliefOwnerSnapshot roundTrip(
            CareerBlackSharkBeliefOwnerSnapshot snapshot) {
        byte[] encoded = encode(snapshot);
        CareerBlackSharkBeliefOwnerSnapshot decoded = decode(encoded);
        if (!Arrays.equals(encoded, encode(decoded))) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief round-trip encoding differs");
        }
        return decoded;
    }

    static boolean hasSameEncoding(CareerBlackSharkBeliefOwnerSnapshot left,
            CareerBlackSharkBeliefOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(
            CareerBlackSharkBeliefOwnerSnapshot snapshot) {
        CareerBlackSharkBeliefOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        CareerBlackSharkBeliefOwnerSnapshot.RuntimeState state = snapshot.runtimeState();
        ActorBeliefEngine.ContinuationState engineState = state.engineState();
        BeliefCapacityPolicy capacity = engineState.capacityPolicy();
        if (snapshot.ownerKind()
                        != CareerBlackSharkBeliefOwnerSnapshot.OwnerKind
                                .CAREER_BLACK_SHARK_BELIEF
                || !CareerBlackSharkBeliefOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerBlackSharkBeliefOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerBlackSharkBeliefOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerBlackSharkBeliefOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerBlackSharkBeliefOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin() != CareerBlackSharkBeliefOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || snapshot.modelCachedMode() != BlackSharkBeliefRuntimeMode.BELIEF_OFF
                || state.activeMode() != BlackSharkBeliefRuntimeMode.BELIEF_OFF
                || state.requestedMode() != BlackSharkBeliefRuntimeMode.BELIEF_OFF
                || !CareerBlackSharkBeliefOwnerSnapshot.ACTOR_ID.equals(state.actorId())
                || state.maxBeliefEntries() < 1 || state.maxBeliefEntries() > 50
                || state.maxContributorsPerKey() < 1 || state.maxContributorsPerKey() > 3
                || state.maxBeliefEntries() != capacity.maxEntries()
                || state.maxContributorsPerKey() != capacity.maxContributorsPerKey()
                || state.currentTickExecutions().size()
                        + state.nextTickExecutions().size() > 128
                || state.processedNewsIds().size() > 512
                || state.lastObservationTick() < -1
                || state.lastSubmissionObservationTick() < -1
                || state.lastObservationTick() > identity.simulationTick()
                || state.lastSubmissionObservationTick() > identity.simulationTick()
                || state.lastView().observedTick() > identity.simulationTick()
                || engineState.version() != ActorBeliefEngine.ContinuationState.CURRENT_VERSION
                || !CareerBlackSharkBeliefOwnerSnapshot.ACTOR_ID.equals(engineState.actorId())
                || !engineState.updatePolicy().equals(BlackSharkBeliefUpdatePolicy.defaults())
                || !engineState.decayPolicy().equals(BlackSharkBeliefUpdatePolicy.decay())
                || engineState.lastUpdateTick() > identity.simulationTick()) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief snapshot scope is unsupported");
        }
        ActorBeliefEngine preflight = new ActorBeliefEngine(
                state.actorId(), engineState.updatePolicy(), engineState.decayPolicy(), capacity);
        preflight.restoreContinuationState(engineState);
    }

    private static void writeIdentity(DataOutputStream output,
            CareerBlackSharkBeliefOwnerSnapshot.CaptureIdentity identity) throws IOException {
        UUID careerId = identity.careerId().value();
        output.writeLong(careerId.getMostSignificantBits());
        output.writeLong(careerId.getLeastSignificantBits());
        output.writeLong(identity.generation());
        writeEnum(output, identity.origin());
        output.writeInt(identity.day());
        writeEnum(output, identity.phase());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeInt(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerBlackSharkBeliefOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
        long generation = input.readLong();
        CareerBlackSharkBeliefOwnerSnapshot.Origin origin = readEnum(input,
                CareerBlackSharkBeliefOwnerSnapshot.Origin.class, budget);
        int day = input.readInt();
        CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
        int ticks = input.readInt();
        long phaseEpoch = input.readLong();
        int simulationTick = input.readInt();
        String symbol = readText(input, budget);
        return new CareerBlackSharkBeliefOwnerSnapshot.CaptureIdentity(careerId,
                generation, origin, day, phase, ticks, phaseEpoch, simulationTick, symbol);
    }

    private static void writeRuntimeState(DataOutputStream output,
            CareerBlackSharkBeliefOwnerSnapshot.RuntimeState state) throws IOException {
        writeText(output, state.actorId());
        writeEnum(output, state.activeMode());
        writeEnum(output, state.requestedMode());
        output.writeInt(state.maxBeliefEntries());
        output.writeInt(state.maxContributorsPerKey());
        output.writeLong(state.lastObservationTick());
        output.writeLong(state.lastSubmissionObservationTick());
        output.writeInt(state.lastEvidence().size());
        for (Evidence evidence : state.lastEvidence()) writeEvidence(output, evidence);
        writeBeliefView(output, state.lastView());
        writeExecutions(output, state.currentTickExecutions());
        writeExecutions(output, state.nextTickExecutions());
        List<String> newsIds = state.processedNewsIds().stream().sorted().toList();
        output.writeInt(newsIds.size());
        for (String newsId : newsIds) writeText(output, newsId);
        writeEngineContinuation(output, state.engineState());
    }

    private static CareerBlackSharkBeliefOwnerSnapshot.RuntimeState readRuntimeState(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String actorId = readText(input, budget);
        BlackSharkBeliefRuntimeMode activeMode = readEnum(input,
                BlackSharkBeliefRuntimeMode.class, budget);
        BlackSharkBeliefRuntimeMode requestedMode = readEnum(input,
                BlackSharkBeliefRuntimeMode.class, budget);
        int maxBeliefEntries = input.readInt();
        int maxContributorsPerKey = input.readInt();
        long lastObservationTick = input.readLong();
        long lastSubmissionObservationTick = input.readLong();
        int evidenceCount = readCount(input, budget, MAX_COLLECTION_ITEMS, 4, 128,
                "last evidence");
        List<Evidence> evidence = new ArrayList<>(evidenceCount);
        for (int index = 0; index < evidenceCount; index++) {
            evidence.add(readEvidence(input, budget));
        }
        BeliefView view = readBeliefView(input, budget);
        List<OwnExecutionObservation> current = readExecutions(input, budget);
        List<OwnExecutionObservation> next = readExecutions(input, budget);
        int newsCount = readCount(input, budget, 512, 4, 64, "processed news IDs");
        Set<String> newsIds = new HashSet<>(Math.max(1, newsCount * 2));
        for (int index = 0; index < newsCount; index++) {
            if (!newsIds.add(readText(input, budget))) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief has duplicate processed News IDs");
            }
        }
        ActorBeliefEngine.ContinuationState engineState =
                readEngineContinuation(input, budget);
        return new CareerBlackSharkBeliefOwnerSnapshot.RuntimeState(actorId,
                activeMode, requestedMode, maxBeliefEntries, maxContributorsPerKey,
                lastObservationTick, lastSubmissionObservationTick, evidence, view,
                current, next, newsIds, engineState);
    }

    private static void writeEvidence(DataOutputStream output, Evidence evidence)
            throws IOException {
        writeBeliefKey(output, evidence.target());
        output.writeLong(evidence.observedTick());
        writeEnum(output, evidence.category());
        writeEnum(output, evidence.source());
        writeEnum(output, evidence.direction());
        writeDouble(output, evidence.strength());
        writeDouble(output, evidence.reliability());
        writeDouble(output, evidence.freshness());
        writeText(output, evidence.provenanceKey());
        output.writeBoolean(evidence.validUntilTick().isPresent());
        if (evidence.validUntilTick().isPresent()) {
            output.writeLong(evidence.validUntilTick().getAsLong());
        }
    }

    private static Evidence readEvidence(DataInputStream input, DecodeBudget budget)
            throws IOException {
        BeliefKey key = readBeliefKey(input, budget);
        long observedTick = input.readLong();
        EvidenceCategory category = readEnum(input, EvidenceCategory.class, budget);
        EvidenceSource source = readEnum(input, EvidenceSource.class, budget);
        EvidenceDirection direction = readEnum(input, EvidenceDirection.class, budget);
        double strength = readDouble(input);
        double reliability = readDouble(input);
        double freshness = readDouble(input);
        String provenance = readText(input, budget);
        OptionalLong validUntil = readBoolean(input)
                ? OptionalLong.of(input.readLong()) : OptionalLong.empty();
        return new Evidence(key, observedTick, category, source, direction,
                strength, reliability, freshness, provenance, validUntil);
    }

    private static void writeBeliefView(DataOutputStream output, BeliefView view)
            throws IOException {
        writeText(output, view.ownerActorId());
        output.writeLong(view.observedTick());
        List<Map.Entry<BeliefKey, BeliefSnapshot>> entries = view.snapshots().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(KEY_ORDER)).toList();
        output.writeInt(entries.size());
        for (Map.Entry<BeliefKey, BeliefSnapshot> entry : entries) {
            writeBeliefKey(output, entry.getKey());
            writeBeliefSnapshot(output, entry.getValue());
        }
    }

    private static BeliefView readBeliefView(DataInputStream input, DecodeBudget budget)
            throws IOException {
        String owner = readText(input, budget);
        long observedTick = input.readLong();
        int count = readCount(input, budget, 50, 4, 256, "Belief view entries");
        Map<BeliefKey, BeliefSnapshot> snapshots = new HashMap<>(Math.max(1, count * 2));
        for (int index = 0; index < count; index++) {
            BeliefKey mapKey = readBeliefKey(input, budget);
            BeliefSnapshot snapshot = readBeliefSnapshot(input, budget);
            if (snapshots.putIfAbsent(mapKey, snapshot) != null) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief view has duplicate keys");
            }
        }
        return new BeliefView(owner, observedTick, snapshots);
    }

    private static void writeBeliefSnapshot(DataOutputStream output, BeliefSnapshot snapshot)
            throws IOException {
        writeBeliefKey(output, snapshot.key());
        writeEnum(output, snapshot.stance());
        writeDouble(output, snapshot.confidence());
        writeEnum(output, snapshot.lifecycle());
        output.writeLong(snapshot.firstObservedTick());
        output.writeLong(snapshot.lastEvidenceTick());
        output.writeLong(snapshot.lastContradictedTick());
        writeNullableEnum(output, snapshot.lastEvidenceCategory());
        writeContributors(output, snapshot.contributors());
    }

    private static BeliefSnapshot readBeliefSnapshot(DataInputStream input,
            DecodeBudget budget) throws IOException {
        BeliefKey key = readBeliefKey(input, budget);
        BeliefStance stance = readEnum(input, BeliefStance.class, budget);
        double confidence = readDouble(input);
        BeliefLifecycle lifecycle = readEnum(input, BeliefLifecycle.class, budget);
        long firstObservedTick = input.readLong();
        long lastEvidenceTick = input.readLong();
        long lastContradictedTick = input.readLong();
        EvidenceCategory category = readNullableEnum(input, EvidenceCategory.class, budget);
        List<EvidenceContributionSummary> contributors = readContributors(input, budget);
        return new BeliefSnapshot(key, stance, confidence, lifecycle,
                firstObservedTick, lastEvidenceTick, lastContradictedTick,
                category, contributors);
    }

    private static void writeExecutions(DataOutputStream output,
            List<OwnExecutionObservation> executions) throws IOException {
        output.writeInt(executions.size());
        for (OwnExecutionObservation value : executions) {
            output.writeLong(value.tick());
            writeEnum(output, value.kind());
            writeEnum(output, value.side());
            writeEnum(output, value.type());
            writeDouble(output, value.price());
            output.writeInt(value.volume());
            output.writeBoolean(value.accepted());
            writeText(output, value.reason());
        }
    }

    private static List<OwnExecutionObservation> readExecutions(DataInputStream input,
            DecodeBudget budget) throws IOException {
        int count = readCount(input, budget, 128, 4, 96, "own execution observations");
        List<OwnExecutionObservation> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            result.add(new OwnExecutionObservation(input.readLong(),
                    readEnum(input, OwnExecutionKind.class, budget),
                    readEnum(input, ObservedOrderSide.class, budget),
                    readEnum(input, ObservedOrderType.class, budget),
                    readDouble(input), input.readInt(), readBoolean(input),
                    readText(input, budget)));
        }
        return List.copyOf(result);
    }

    private static void writeEngineContinuation(DataOutputStream output,
            ActorBeliefEngine.ContinuationState state) throws IOException {
        output.writeInt(state.version());
        writeText(output, state.actorId());
        writeUpdatePolicy(output, state.updatePolicy());
        writeDecayPolicy(output, state.decayPolicy());
        BeliefCapacityPolicy capacity = state.capacityPolicy();
        output.writeInt(capacity.maxEntries());
        output.writeInt(capacity.maxContributorsPerKey());
        output.writeInt(capacity.maxDiagnosticEntries());
        output.writeLong(state.lastUpdateTick());
        output.writeLong(state.updateCount());
        output.writeLong(state.duplicateUpdateCount());
        output.writeInt(state.beliefs().size());
        for (ActorBeliefEngine.BeliefContinuation belief : state.beliefs()) {
            writeBeliefKey(output, belief.key());
            writeDouble(output, belief.score());
            output.writeLong(belief.firstObservedTick());
            output.writeLong(belief.lastEvidenceTick());
            output.writeLong(belief.lastContradictedTick());
            writeNullableEnum(output, belief.lastEvidenceCategory());
            writeContributors(output, belief.contributors());
        }
    }

    private static ActorBeliefEngine.ContinuationState readEngineContinuation(
            DataInputStream input, DecodeBudget budget) throws IOException {
        int version = input.readInt();
        String actorId = readText(input, budget);
        BeliefUpdatePolicy updatePolicy = readUpdatePolicy(input, budget);
        BeliefDecayPolicy decayPolicy = readDecayPolicy(input, budget);
        BeliefCapacityPolicy capacity = new BeliefCapacityPolicy(
                input.readInt(), input.readInt(), input.readInt());
        long lastUpdateTick = input.readLong();
        long updateCount = input.readLong();
        long duplicateUpdateCount = input.readLong();
        int count = readCount(input, budget, 50, 4, 256, "belief continuation entries");
        List<ActorBeliefEngine.BeliefContinuation> beliefs = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            BeliefKey key = readBeliefKey(input, budget);
            double score = readDouble(input);
            long firstObservedTick = input.readLong();
            long lastEvidenceTick = input.readLong();
            long lastContradictedTick = input.readLong();
            EvidenceCategory category = readNullableEnum(input, EvidenceCategory.class, budget);
            List<EvidenceContributionSummary> contributors = readContributors(input, budget);
            beliefs.add(new ActorBeliefEngine.BeliefContinuation(key, score,
                    firstObservedTick, lastEvidenceTick, lastContradictedTick,
                    category, contributors));
        }
        return new ActorBeliefEngine.ContinuationState(version, actorId, updatePolicy,
                decayPolicy, capacity, lastUpdateTick, updateCount,
                duplicateUpdateCount, beliefs);
    }

    private static void writeUpdatePolicy(DataOutputStream output, BeliefUpdatePolicy policy)
            throws IOException {
        writeDouble(output, policy.supportGain());
        writeDouble(output, policy.contradictionGain());
        writeDouble(output, policy.scoreCap());
        writeDouble(output, policy.maxUpDelta());
        writeDouble(output, policy.maxDownDelta());
        writeDouble(output, policy.unknownFloor());
        for (EvidenceCategory category : EvidenceCategory.values()) {
            writeDouble(output, policy.categoryWeights().get(category));
        }
    }

    private static BeliefUpdatePolicy readUpdatePolicy(DataInputStream input,
            DecodeBudget budget) throws IOException {
        double supportGain = readDouble(input);
        double contradictionGain = readDouble(input);
        double scoreCap = readDouble(input);
        double maxUpDelta = readDouble(input);
        double maxDownDelta = readDouble(input);
        double unknownFloor = readDouble(input);
        Map<EvidenceCategory, Double> weights = new java.util.EnumMap<>(EvidenceCategory.class);
        for (EvidenceCategory category : EvidenceCategory.values()) {
            weights.put(category, readDouble(input));
        }
        return new BeliefUpdatePolicy(supportGain, contradictionGain, scoreCap,
                maxUpDelta, maxDownDelta, unknownFloor, weights);
    }

    private static void writeDecayPolicy(DataOutputStream output, BeliefDecayPolicy policy)
            throws IOException {
        for (EvidenceCategory category : EvidenceCategory.values()) {
            writeDouble(output, policy.retentionByCategory().get(category));
        }
        output.writeInt(policy.staleAfterTicks());
        output.writeInt(policy.retireAfterTicks());
    }

    private static BeliefDecayPolicy readDecayPolicy(DataInputStream input,
            DecodeBudget budget) throws IOException {
        Map<EvidenceCategory, Double> retention = new java.util.EnumMap<>(EvidenceCategory.class);
        for (EvidenceCategory category : EvidenceCategory.values()) {
            retention.put(category, readDouble(input));
        }
        return new BeliefDecayPolicy(retention, input.readInt(), input.readInt());
    }

    private static void writeContributors(DataOutputStream output,
            List<EvidenceContributionSummary> contributors) throws IOException {
        output.writeInt(contributors.size());
        for (EvidenceContributionSummary value : contributors) {
            writeEnum(output, value.category());
            writeEnum(output, value.source());
            writeText(output, value.provenanceKey());
            output.writeLong(value.observedTick());
            writeDouble(output, value.signedContribution());
        }
    }

    private static List<EvidenceContributionSummary> readContributors(DataInputStream input,
            DecodeBudget budget) throws IOException {
        int count = readCount(input, budget, 3, 4, 48, "belief contributors");
        List<EvidenceContributionSummary> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            result.add(new EvidenceContributionSummary(
                    readEnum(input, EvidenceCategory.class, budget),
                    readEnum(input, EvidenceSource.class, budget),
                    readText(input, budget), input.readLong(), readDouble(input)));
        }
        return List.copyOf(result);
    }

    private static void writeBeliefKey(DataOutputStream output, BeliefKey key)
            throws IOException {
        BeliefSubject subject = key.subject();
        writeEnum(output, subject.kind());
        writeText(output, subject.stableKey());
        writeText(output, subject.displayLabel());
        BeliefProposition proposition = key.proposition();
        writeText(output, proposition.namespace());
        writeText(output, proposition.propositionId());
        writeText(output, proposition.category());
        output.writeInt(proposition.version());
    }

    private static BeliefKey readBeliefKey(DataInputStream input, DecodeBudget budget)
            throws IOException {
        BeliefSubject subject = BeliefSubject.of(
                readEnum(input, BeliefSubjectKind.class, budget),
                readText(input, budget), readText(input, budget));
        BeliefProposition proposition = new BeliefProposition(readText(input, budget),
                readText(input, budget), readText(input, budget), input.readInt());
        return new BeliefKey(subject, proposition);
    }

    private static void writeEnum(DataOutputStream output, Enum<?> value) throws IOException {
        writeText(output, Objects.requireNonNull(value, "enum value").name());
    }

    private static <E extends Enum<E>> E readEnum(DataInputStream input,
            Class<E> enumType, DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief enum value is unsupported", invalid);
        }
    }

    private static void writeNullableEnum(DataOutputStream output, Enum<?> value)
            throws IOException {
        output.writeBoolean(value != null);
        if (value != null) writeEnum(output, value);
    }

    private static <E extends Enum<E>> E readNullableEnum(DataInputStream input,
            Class<E> enumType, DecodeBudget budget) throws IOException {
        return readBoolean(input) ? readEnum(input, enumType, budget) : null;
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value != 0 && value != 1) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief boolean encoding is invalid");
        }
        return value == 1;
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        ByteBuffer utf8;
        try {
            utf8 = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(Objects.requireNonNull(value, "text")));
        } catch (CharacterCodingException invalid) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief text is not valid Unicode", invalid);
        }
        byte[] encoded = new byte[utf8.remaining()];
        utf8.get(encoded);
        if (encoded.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief text exceeds its bound");
        }
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    private static String readText(DataInputStream input, DecodeBudget budget)
            throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief text length is invalid");
        }
        budget.consume(32L + length);
        byte[] encoded = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(encoded)).toString();
        } catch (CharacterCodingException invalid) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief text is not valid UTF-8", invalid);
        }
    }

    private static int readCount(DataInputStream input, DecodeBudget budget,
            int maximum, int minimumEncodedBytes, long decodedBytesPerItem, String field)
            throws IOException {
        int count = input.readInt();
        if (count < 0 || count > maximum
                || (long) count * minimumEncodedBytes > input.available()) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief " + field + " count is invalid");
        }
        budget.consume(decodedBytesPerItem * count);
        return count;
    }

    private static final class DecodeBudget {
        private long consumed;

        private void consume(long amount) {
            if (amount < 0 || consumed > MAX_DECODED_BYTES - amount) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief decoded budget exceeded");
            }
            consumed += amount;
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        @Override
        public synchronized void write(int value) {
            ensureCapacity(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] values, int offset, int length) {
            Objects.checkFromIndexSize(offset, length, values.length);
            ensureCapacity(length);
            super.write(values, offset, length);
        }

        private void ensureCapacity(int additional) {
            if (additional < 0 || count > MAX_ENCODED_BYTES - additional) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief encoded budget exceeded");
            }
        }
    }
}
