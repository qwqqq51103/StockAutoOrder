package StockMainAction.model.agent;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.CareerNamedActorInferencePolicy;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for Kevin's private E0-8 misread accumulator. */
public final class CareerKevinNamedActorMisreadOwnerBinaryCodec {
    private static final int MAGIC = 0x434b4d31; // CKM1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 64 * 1024;
    private static final long MAX_DECODED_BYTES = 256 * 1024;
    private static final int MAX_POINTS = 64;
    private static final int MAX_ACTIVITY_TYPES = ParticipantActivityType.values().length;

    private CareerKevinNamedActorMisreadOwnerBinaryCodec() { }

    public static byte[] encode(CareerKevinNamedActorMisreadOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeEnum(output, snapshot.ownerKind());
                writeText(output, snapshot.stableInstanceId());
                output.writeInt(snapshot.revision());
                writeEnum(output, snapshot.capability());
                writeEnum(output, snapshot.productionContinuity());
                writeEnum(output, snapshot.stateCoverage());
                writeText(output, snapshot.actorId());
                writeText(output, snapshot.participantInstanceId());
                writeIdentity(output, snapshot.identity());
                writeEnum(output, snapshot.runtimeState().initializationState());
                CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState initialized =
                        snapshot.runtimeState().initialized();
                output.writeBoolean(initialized != null);
                if (initialized != null) {
                    output.writeLong(initialized.eligibleDecisionTick());
                    output.writeBoolean(initialized.breakoutChaseMisread());
                    writeAccumulator(output, initialized.accumulator());
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career Kevin misread encode failed", impossible);
        }
    }

    public static CareerKevinNamedActorMisreadOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Kevin misread payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Kevin misread schema is unsupported");
            }
            CareerKevinNamedActorMisreadOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerKevinNamedActorMisreadOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerKevinNamedActorMisreadOwnerSnapshot.Capability capability = readEnum(input,
                    CareerKevinNamedActorMisreadOwnerSnapshot.Capability.class, budget);
            CareerKevinNamedActorMisreadOwnerSnapshot.ProductionContinuity continuity = readEnum(
                    input, CareerKevinNamedActorMisreadOwnerSnapshot.ProductionContinuity.class,
                    budget);
            CareerKevinNamedActorMisreadOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerKevinNamedActorMisreadOwnerSnapshot.StateCoverage.class, budget);
            String actorId = readText(input, budget);
            String participantId = readText(input, budget);
            CareerKevinNamedActorMisreadOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            CareerKevinNamedActorMisreadOwnerSnapshot.InitializationState initialization =
                    readEnum(input,
                            CareerKevinNamedActorMisreadOwnerSnapshot.InitializationState.class,
                            budget);
            boolean hasInitializedState = readBoolean(input);
            CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState initialized = null;
            if (hasInitializedState) {
                initialized = new CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState(
                        input.readLong(), readBoolean(input), readAccumulator(input, budget));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career Kevin misread payload has trailing bytes");
            }
            if (ownerKind
                            != CareerKevinNamedActorMisreadOwnerSnapshot.OwnerKind
                                    .CAREER_KEVIN_NAMED_ACTOR_MISREAD
                    || !CareerKevinNamedActorMisreadOwnerSnapshot.STABLE_INSTANCE_ID
                            .equals(instanceId)
                    || revision != CareerKevinNamedActorMisreadOwnerSnapshot.REVISION
                    || capability != CareerKevinNamedActorMisreadOwnerSnapshot.Capability.PRESENT
                    || continuity
                            != CareerKevinNamedActorMisreadOwnerSnapshot.ProductionContinuity
                                    .UNKNOWN_UNPROVEN
                    || coverage
                            != CareerKevinNamedActorMisreadOwnerSnapshot.StateCoverage.INCOMPLETE
                    || !CareerKevinNamedActorMisreadOwnerSnapshot.ACTOR_ID.equals(actorId)
                    || !CareerKevinNamedActorMisreadOwnerSnapshot.PARTICIPANT_INSTANCE_ID
                            .equals(participantId)) {
                throw new IllegalArgumentException("Career Kevin misread owner identity is unsupported");
            }
            CareerKevinNamedActorMisreadOwnerSnapshot snapshot =
                    new CareerKevinNamedActorMisreadOwnerSnapshot(identity,
                            new CareerKevinNamedActorMisreadOwnerSnapshot.RuntimeState(
                                    initialization, initialized));
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career Kevin misread payload is malformed", failure);
        }
    }

    public static CareerKevinNamedActorMisreadOwnerSnapshot roundTrip(
            CareerKevinNamedActorMisreadOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    public static boolean hasSameEncoding(CareerKevinNamedActorMisreadOwnerSnapshot left,
            CareerKevinNamedActorMisreadOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(
            CareerKevinNamedActorMisreadOwnerSnapshot snapshot) {
        CareerKevinNamedActorMisreadOwnerSnapshot.CaptureIdentity identity = snapshot.identity();
        if (snapshot.ownerKind()
                        != CareerKevinNamedActorMisreadOwnerSnapshot.OwnerKind
                                .CAREER_KEVIN_NAMED_ACTOR_MISREAD
                || !CareerKevinNamedActorMisreadOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerKevinNamedActorMisreadOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerKevinNamedActorMisreadOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerKevinNamedActorMisreadOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerKevinNamedActorMisreadOwnerSnapshot.StateCoverage.INCOMPLETE
                || !CareerKevinNamedActorMisreadOwnerSnapshot.ACTOR_ID.equals(snapshot.actorId())
                || !CareerKevinNamedActorMisreadOwnerSnapshot.PARTICIPANT_INSTANCE_ID.equals(
                        snapshot.participantInstanceId())
                || identity.origin()
                        != CareerKevinNamedActorMisreadOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200) {
            throw new IllegalArgumentException("Career Kevin misread owner metadata is unsupported");
        }
        CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState initialized =
                snapshot.runtimeState().initialized();
        if (initialized != null) {
            if (identity.generation() == Long.MAX_VALUE) {
                throw new IllegalArgumentException("Career Kevin misread generation cannot advance");
            }
            long targetGeneration = identity.generation() + 1L;
            CareerKevinNamedActorMisreadRuntime preflight =
                    new CareerKevinNamedActorMisreadRuntime(targetGeneration);
            preflight.restoreCareerOwnerStateFromModel(initialized, identity.generation(),
                    targetGeneration, identity.simulationTick());
        }
    }

    private static void writeAccumulator(DataOutputStream output,
            CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState state) throws IOException {
        output.writeLong(state.generation());
        output.writeInt(state.threshold());
        output.writeInt(state.minimumDistinctTicks());
        output.writeInt(state.minimumActivityTypes());
        output.writeInt(state.points().size());
        for (CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry entry : state.points()) {
            writeEnum(output, entry.key().activityType());
            output.writeLong(entry.key().firstObservedTick());
            writeEvidence(output, entry.point());
        }
        output.writeInt(state.lastCountedObservationTicks().size());
        for (CareerKevinNamedActorMisreadOwnerSnapshot.LastCountedObservationTick item
                : state.lastCountedObservationTicks()) {
            writeEnum(output, item.activityType());
            output.writeLong(item.tick());
        }
        output.writeLong(state.lastSourceTick());
        output.writeLong(state.lastSupportingTick());
        output.writeLong(state.lastRisingPriceTick());
        output.writeBoolean(state.available());
        writeEvaluation(output, state.latest());
    }

    private static CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState readAccumulator(
            DataInputStream input, DecodeBudget budget) throws IOException {
        long generation = input.readLong();
        int threshold = input.readInt();
        int minimumTicks = input.readInt();
        int minimumTypes = input.readInt();
        int pointCount = input.readInt();
        if (pointCount < 0 || pointCount > MAX_POINTS || pointCount > input.available() / 56) {
            throw new IllegalArgumentException("Career Kevin misread point count is invalid");
        }
        budget.consume(256L * pointCount);
        List<CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry> points =
                new ArrayList<>(pointCount);
        for (int index = 0; index < pointCount; index++) {
            CareerKevinNamedActorMisreadOwnerSnapshot.ObservationKey key =
                    new CareerKevinNamedActorMisreadOwnerSnapshot.ObservationKey(
                            readEnum(input, ParticipantActivityType.class, budget),
                            input.readLong());
            points.add(new CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry(key,
                    readEvidence(input, budget)));
        }
        int watermarkCount = input.readInt();
        if (watermarkCount < 0 || watermarkCount > MAX_ACTIVITY_TYPES
                || watermarkCount > input.available() / 12) {
            throw new IllegalArgumentException("Career Kevin misread watermark count is invalid");
        }
        budget.consume(128L * watermarkCount);
        List<CareerKevinNamedActorMisreadOwnerSnapshot.LastCountedObservationTick> watermarks =
                new ArrayList<>(watermarkCount);
        for (int index = 0; index < watermarkCount; index++) {
            watermarks.add(new CareerKevinNamedActorMisreadOwnerSnapshot.LastCountedObservationTick(
                    readEnum(input, ParticipantActivityType.class, budget), input.readLong()));
        }
        long lastSource = input.readLong();
        long lastSupporting = input.readLong();
        long lastRising = input.readLong();
        boolean available = readBoolean(input);
        CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState latest =
                readEvaluation(input, budget);
        return new CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState(generation,
                threshold, minimumTicks, minimumTypes, points, watermarks, lastSource,
                lastSupporting, lastRising, available, latest);
    }

    private static void writeEvaluation(DataOutputStream output,
            CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState state) throws IOException {
        output.writeBoolean(state.available());
        output.writeLong(state.sourceTick());
        output.writeInt(state.score());
        output.writeInt(state.supportingDistinctTicks());
        output.writeInt(state.supportingActivityTypes().size());
        for (ParticipantActivityType type : state.supportingActivityTypes()) writeEnum(output, type);
        output.writeBoolean(state.meetsThreshold());
        output.writeBoolean(state.risingPriceConfirmed());
        if (state.evidence().size() > MAX_POINTS) {
            throw new IllegalArgumentException("Career Kevin misread evidence count exceeds limit");
        }
        output.writeInt(state.evidence().size());
        for (CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint point : state.evidence()) {
            writeEvidence(output, point);
        }
    }

    private static CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState readEvaluation(
            DataInputStream input, DecodeBudget budget) throws IOException {
        boolean available = readBoolean(input);
        long sourceTick = input.readLong();
        int score = input.readInt();
        int supportingTicks = input.readInt();
        int supportingTypeCount = input.readInt();
        if (supportingTypeCount < 0 || supportingTypeCount > MAX_ACTIVITY_TYPES
                || supportingTypeCount > input.available() / 4) {
            throw new IllegalArgumentException(
                    "Career Kevin misread supporting type count is invalid");
        }
        budget.consume(64L * supportingTypeCount);
        List<ParticipantActivityType> supportingTypes = new ArrayList<>(supportingTypeCount);
        for (int index = 0; index < supportingTypeCount; index++) {
            supportingTypes.add(readEnum(input, ParticipantActivityType.class, budget));
        }
        boolean meetsThreshold = readBoolean(input);
        boolean rising = readBoolean(input);
        int evidenceCount = input.readInt();
        if (evidenceCount < 0 || evidenceCount > MAX_POINTS
                || evidenceCount > input.available() / 48) {
            throw new IllegalArgumentException("Career Kevin misread evaluation evidence is invalid");
        }
        budget.consume(192L * evidenceCount);
        List<CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint> evidence =
                new ArrayList<>(evidenceCount);
        for (int index = 0; index < evidenceCount; index++) {
            evidence.add(readEvidence(input, budget));
        }
        return new CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState(available, sourceTick,
                score, supportingTicks, supportingTypes, meetsThreshold, rising, evidence);
    }

    private static void writeEvidence(DataOutputStream output,
            CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint point) throws IOException {
        output.writeLong(point.sourceTick());
        output.writeLong(point.firstObservedTick());
        writeEnum(output, point.activityType());
        writeEnum(output, point.bias());
        writeEnum(output, point.strength());
        writeEnum(output, point.evidenceQuality());
        output.writeInt(point.signedWeight());
    }

    private static CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint readEvidence(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint(input.readLong(),
                input.readLong(), readEnum(input, ParticipantActivityType.class, budget),
                readEnum(input, ParticipantActivityBias.class, budget),
                readEnum(input, SignalStrength.class, budget),
                readEnum(input, SignalEvidenceQuality.class, budget), input.readInt());
    }

    private static void writeIdentity(DataOutputStream output,
            CareerKevinNamedActorMisreadOwnerSnapshot.CaptureIdentity identity)
            throws IOException {
        UUID id = Objects.requireNonNull(identity, "identity").careerId().value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
        output.writeLong(identity.generation());
        writeEnum(output, identity.origin());
        output.writeInt(identity.day());
        writeEnum(output, identity.phase());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeInt(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerKevinNamedActorMisreadOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerKevinNamedActorMisreadOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerKevinNamedActorMisreadOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readInt(), readText(input, budget));
    }

    private static void writeEnum(DataOutputStream output, Enum<?> value) throws IOException {
        writeText(output, Objects.requireNonNull(value, "enum").name());
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> type,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career Kevin misread enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes;
        try {
            java.nio.ByteBuffer encoded = java.nio.charset.StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
        } catch (java.nio.charset.CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Kevin misread text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > 128) {
            throw new IllegalArgumentException("Career Kevin misread text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > 128 || length > input.available()) {
            throw new IllegalArgumentException("Career Kevin misread text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Kevin misread text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career Kevin misread boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career Kevin misread decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(4_096); }

        @Override
        public synchronized void write(int value) {
            ensureCapacityFor(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            ensureCapacityFor(length);
            super.write(bytes, offset, length);
        }

        private void ensureCapacityFor(int additionalBytes) {
            if (additionalBytes < 0 || (long) count + additionalBytes > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career Kevin misread payload exceeds limit");
            }
        }
    }
}
