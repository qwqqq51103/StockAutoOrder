package StockMainAction.model.intelligence.player;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.PublicMarketActivityEvent;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for the Career G-06 anonymous activity owner. */
public final class CareerAnonymousPlayerActivityOwnerBinaryCodec {
    private static final int MAGIC = 0x43474131; // CGA1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 256;
    private static final int MAX_OBSERVATIONS =
            (int) (MAX_DECODED_BYTES / 256L);
    private static final int MIN_EVENT_BYTES = 42;
    private static final int MIN_OBSERVATION_BYTES = 44;

    private CareerAnonymousPlayerActivityOwnerBinaryCodec() { }

    public static byte[] encode(CareerAnonymousPlayerActivityOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupported(snapshot);
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career G-06 encode failed", impossible);
        }
    }

    private static void writeSnapshot(CareerAnonymousPlayerActivityOwnerSnapshot snapshot,
            DataOutputStream output) throws IOException {
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        writeEnum(output, snapshot.ownerKind());
        writeText(output, snapshot.stableInstanceId());
        output.writeInt(snapshot.revision());
        writeEnum(output, snapshot.capability());
        writeEnum(output, snapshot.productionContinuity());
        writeEnum(output, snapshot.historyCoverage());
        output.writeBoolean(snapshot.enabled());
        writeIdentity(output, snapshot.captureIdentity());
        writeConfig(output, snapshot.config());
        output.writeLong(snapshot.sequenceHighWater());
        output.writeLong(snapshot.lastObservedTick());
        output.writeLong(snapshot.lastCompletedLogicalTickProcessed());
        output.writeInt(snapshot.candidatesBySide().size());
        for (CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates side
                : snapshot.candidatesBySide()) {
            writeEnum(output, side.side());
            output.writeInt(side.candidates().size());
            for (CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState candidate
                    : side.candidates()) {
                writeCandidate(output, candidate);
            }
        }
        output.writeInt(snapshot.consumedFrameObservations().size());
        for (CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation row
                : snapshot.consumedFrameObservations()) {
            writeObservation(output, row);
        }
    }

    public static CareerAnonymousPlayerActivityOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career G-06 payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career G-06 schema is unsupported");
            }
            CareerAnonymousPlayerActivityOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerAnonymousPlayerActivityOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerAnonymousPlayerActivityOwnerSnapshot.Capability capability = readEnum(input,
                    CareerAnonymousPlayerActivityOwnerSnapshot.Capability.class, budget);
            CareerAnonymousPlayerActivityOwnerSnapshot.ProductionContinuity continuity =
                    readEnum(input,
                            CareerAnonymousPlayerActivityOwnerSnapshot.ProductionContinuity.class,
                            budget);
            CareerAnonymousPlayerActivityOwnerSnapshot.HistoryCoverage coverage = readEnum(input,
                    CareerAnonymousPlayerActivityOwnerSnapshot.HistoryCoverage.class, budget);
            boolean enabled = readBoolean(input);
            CareerAnonymousPlayerActivityOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            AnonymousPlayerActivityConfig config = readConfig(input);
            long sequenceHighWater = input.readLong();
            long lastObservedTick = input.readLong();
            long lastCompletedTick = input.readLong();
            int sideCount = input.readInt();
            if (sideCount != OrderSide.values().length
                    || sideCount > input.available() / 8) {
                throw new IllegalArgumentException("Career G-06 side count is invalid");
            }
            budget.consume(128L * sideCount);
            List<CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates> sides =
                    new ArrayList<>(sideCount);
            for (int sideIndex = 0; sideIndex < sideCount; sideIndex++) {
                OrderSide side = readEnum(input, OrderSide.class, budget);
                int candidateCount = input.readInt();
                if (side != OrderSide.values()[sideIndex]
                        || candidateCount < 0
                        || candidateCount > config.candidatesPerSide()
                        || candidateCount > input.available() / 58) {
                    throw new IllegalArgumentException("Career G-06 candidate count is invalid");
                }
                budget.consume(128L * candidateCount);
                List<CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState> candidates =
                        new ArrayList<>(candidateCount);
                for (int candidateIndex = 0; candidateIndex < candidateCount;
                        candidateIndex++) {
                    candidates.add(readCandidate(input, budget, config));
                }
                sides.add(new CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates(
                        side, candidates));
            }
            int observationCount = input.readInt();
            if (observationCount < 0 || observationCount > MAX_OBSERVATIONS
                    || observationCount > input.available() / MIN_OBSERVATION_BYTES) {
                throw new IllegalArgumentException("Career G-06 observation count is invalid");
            }
            budget.consume(256L * observationCount);
            List<CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation> rows =
                    new ArrayList<>(observationCount);
            for (int index = 0; index < observationCount; index++) {
                rows.add(readObservation(input, budget));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException("Career G-06 payload has trailing bytes");
            }
            if (ownerKind != CareerAnonymousPlayerActivityOwnerSnapshot.OwnerKind
                            .G06_ANONYMOUS_PLAYER_ACTIVITY
                    || !CareerAnonymousPlayerActivityOwnerSnapshot.STABLE_INSTANCE_ID
                            .equals(instanceId)
                    || revision != CareerAnonymousPlayerActivityOwnerSnapshot.REVISION
                    || capability != CareerAnonymousPlayerActivityOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerAnonymousPlayerActivityOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerAnonymousPlayerActivityOwnerSnapshot.HistoryCoverage.UNKNOWN) {
                throw new IllegalArgumentException("Career G-06 owner metadata is unsupported");
            }
            CareerAnonymousPlayerActivityOwnerSnapshot snapshot =
                    new CareerAnonymousPlayerActivityOwnerSnapshot(identity, enabled, config,
                            sequenceHighWater, lastObservedTick, lastCompletedTick, sides, rows);
            requireSupported(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career G-06 payload is malformed", failure);
        }
    }

    public static CareerAnonymousPlayerActivityOwnerSnapshot roundTrip(
            CareerAnonymousPlayerActivityOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    public static boolean hasSameEncoding(
            CareerAnonymousPlayerActivityOwnerSnapshot left,
            CareerAnonymousPlayerActivityOwnerSnapshot right) {
        Objects.requireNonNull(left, "left");
        Objects.requireNonNull(right, "right");
        byte[] expected = encode(left);
        try {
            requireSupported(right);
            ComparingOutput comparison = new ComparingOutput(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output);
            }
            return comparison.matches();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career G-06 comparison failed", impossible);
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static void requireSupported(
            CareerAnonymousPlayerActivityOwnerSnapshot snapshot) {
        CareerAnonymousPlayerActivityOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        AnonymousPlayerActivityConfig config = snapshot.config();
        if (snapshot.ownerKind() != CareerAnonymousPlayerActivityOwnerSnapshot.OwnerKind
                        .G06_ANONYMOUS_PLAYER_ACTIVITY
                || !CareerAnonymousPlayerActivityOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerAnonymousPlayerActivityOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerAnonymousPlayerActivityOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerAnonymousPlayerActivityOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.historyCoverage()
                        != CareerAnonymousPlayerActivityOwnerSnapshot.HistoryCoverage.UNKNOWN
                || !snapshot.enabled()
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || !config.equals(AnonymousPlayerActivityConfig.defaults())
                || snapshot.sequenceHighWater() < 0
                || snapshot.lastObservedTick() < -1
                || snapshot.lastCompletedLogicalTickProcessed() < -1
                || snapshot.lastCompletedLogicalTickProcessed() > snapshot.lastObservedTick()
                || snapshot.consumedFrameObservations().size() > MAX_OBSERVATIONS
                || snapshot.candidatesBySide().size() != OrderSide.values().length) {
            throw new IllegalArgumentException("Career G-06 owner scope is unsupported");
        }
        for (int index = 0; index < snapshot.candidatesBySide().size(); index++) {
            CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates side =
                    snapshot.candidatesBySide().get(index);
            if (side.side() != OrderSide.values()[index]
                    || side.candidates().size() > config.candidatesPerSide()) {
                throw new IllegalArgumentException("Career G-06 side state is invalid");
            }
            for (CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState candidate
                    : side.candidates()) {
                if (candidate.side() != side.side()
                        || candidate.createdSequence() <= 0
                        || candidate.createdSequence() > snapshot.sequenceHighWater()
                        || candidate.lastMatchedTick() < 0
                        || candidate.lastMatchedTick() > snapshot.lastObservedTick()
                        || candidate.score() < 0
                        || candidate.score() > config.windowTicks()
                                * config.maximumEvidenceWeightPerTick()
                        || candidate.evidenceTicks() < 0
                        || candidate.evidenceTicks() > config.windowTicks()
                        || candidate.evidenceKinds() < 0
                        || candidate.evidenceKinds() > PublicMarketActivityEvent.Kind.values().length
                        || candidate.attention() < 0
                        || candidate.attention() > config.maximumAttention()
                        || candidate.idleCompleteTicks() < 0
                        || candidate.appliedDecaySteps() < 0
                        || candidate.appliedDecaySteps() > candidate.idleCompleteTicks()
                        || candidate.hypothesisSinceObservationTick() < -1
                        || candidate.hypothesisSinceObservationTick() > snapshot.lastObservedTick()
                        || candidate.evidence().size() > MAX_ENCODED_BYTES / MIN_EVENT_BYTES
                        || candidate.appliedAttentionWeightsByTick().size()
                                > config.windowTicks()
                        || (candidate.pendingEffect()
                                && (!candidate.hypothesis()
                                        || candidate.attention()
                                                < config.attentionEffectThreshold()))) {
                    throw new IllegalArgumentException("Career G-06 candidate state is invalid");
                }
                for (PublicMarketActivityEvent event : candidate.evidence()) {
                    if (event.sequence() > snapshot.sequenceHighWater()
                            || event.logicalTick() > snapshot.lastObservedTick()) {
                        throw new IllegalArgumentException(
                                "Career G-06 candidate evidence is outside its source high-water");
                    }
                }
                for (Map.Entry<Long, Integer> weight
                        : candidate.appliedAttentionWeightsByTick().entrySet()) {
                    if (weight.getKey() < 0
                            || weight.getKey() > snapshot.lastCompletedLogicalTickProcessed()
                            || weight.getValue() <= 0
                            || weight.getValue() > config.maximumAttentionIncreasePerTick()) {
                        throw new IllegalArgumentException(
                                "Career G-06 attention weight entry is invalid");
                    }
                }
            }
        }
        long expectedObservation = 1;
        long expectedHighWater = 0;
        long previousObservationTick = -1;
        for (CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation row
                : snapshot.consumedFrameObservations()) {
            if (row.observationSequence() != expectedObservation
                    || row.previousSourceSequenceHighWater() != expectedHighWater
                    || row.logicalTick() < previousObservationTick
                    || row.logicalTick() > snapshot.lastObservedTick()
                    || row.windowStartTick() != Math.max(0L, row.logicalTick()
                            - config.windowTicks() + 1L)) {
                throw new IllegalArgumentException(
                        "Career G-06 observation prefix is invalid");
            }
            expectedHighWater = Math.max(expectedHighWater, row.frameSourceSequenceHighWater());
            previousObservationTick = row.logicalTick();
            expectedObservation++;
        }
        if (expectedHighWater != snapshot.sequenceHighWater()) {
            throw new IllegalArgumentException("Career G-06 final source high-water is invalid");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerAnonymousPlayerActivityOwnerSnapshot.CaptureIdentity identity)
            throws IOException {
        UUID id = identity.careerId().value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
        output.writeLong(identity.generation());
        output.writeInt(identity.day());
        writeEnum(output, identity.phase());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeLong(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerAnonymousPlayerActivityOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
        long generation = input.readLong();
        int day = input.readInt();
        CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
        int tradingTicks = input.readInt();
        long phaseEpoch = input.readLong();
        long simulationTick = input.readLong();
        String symbol = readText(input, budget);
        return new CareerAnonymousPlayerActivityOwnerSnapshot.CaptureIdentity(careerId,
                generation, day, phase, tradingTicks, phaseEpoch, simulationTick, symbol);
    }

    private static void writeConfig(DataOutputStream output,
            AnonymousPlayerActivityConfig config) throws IOException {
        output.writeInt(config.windowTicks());
        output.writeInt(config.acceptedLimitWeight());
        output.writeInt(config.cancelledLimitWeight());
        output.writeInt(config.settledTradeWeight());
        output.writeInt(config.maximumEvidenceWeightPerTick());
        output.writeInt(config.hypothesisScoreThreshold());
        output.writeInt(config.hypothesisMinimumTicks());
        output.writeInt(config.hypothesisMinimumKinds());
        output.writeInt(config.candidatesPerSide());
        output.writeInt(config.maximumAttention());
        output.writeInt(config.maximumAttentionIncreasePerTick());
        output.writeInt(config.idleGraceTicks());
        output.writeInt(config.decayEveryIdleTicks());
        output.writeInt(config.attentionEffectThreshold());
    }

    private static AnonymousPlayerActivityConfig readConfig(DataInputStream input)
            throws IOException {
        return new AnonymousPlayerActivityConfig(input.readInt(), input.readInt(),
                input.readInt(), input.readInt(), input.readInt(), input.readInt(),
                input.readInt(), input.readInt(), input.readInt(), input.readInt(),
                input.readInt(), input.readInt(), input.readInt(), input.readInt());
    }

    private static void writeCandidate(DataOutputStream output,
            CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState state) throws IOException {
        writeEnum(output, state.side());
        output.writeLong(state.createdSequence());
        writeEvents(output, state.evidence());
        output.writeLong(state.lastMatchedTick());
        output.writeInt(state.score());
        output.writeInt(state.evidenceTicks());
        output.writeInt(state.evidenceKinds());
        output.writeBoolean(state.hypothesis());
        output.writeInt(state.attention());
        output.writeInt(state.idleCompleteTicks());
        output.writeInt(state.appliedDecaySteps());
        output.writeBoolean(state.pendingEffect());
        output.writeLong(state.hypothesisSinceObservationTick());
        output.writeInt(state.appliedAttentionWeightsByTick().size());
        for (Map.Entry<Long, Integer> entry : state.appliedAttentionWeightsByTick().entrySet()) {
            output.writeLong(entry.getKey());
            output.writeInt(entry.getValue());
        }
    }

    private static CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState readCandidate(
            DataInputStream input, DecodeBudget budget, AnonymousPlayerActivityConfig config)
            throws IOException {
        OrderSide side = readEnum(input, OrderSide.class, budget);
        long createdSequence = input.readLong();
        List<PublicMarketActivityEvent> evidence = readEvents(input, budget);
        long lastMatchedTick = input.readLong();
        int score = input.readInt();
        int evidenceTicks = input.readInt();
        int evidenceKinds = input.readInt();
        boolean hypothesis = readBoolean(input);
        int attention = input.readInt();
        int idleCompleteTicks = input.readInt();
        int appliedDecaySteps = input.readInt();
        boolean pendingEffect = readBoolean(input);
        long hypothesisSinceObservationTick = input.readLong();
        int weightCount = input.readInt();
        if (weightCount < 0 || weightCount > config.windowTicks()
                || weightCount > input.available() / 12) {
            throw new IllegalArgumentException("Career G-06 attention weight count is invalid");
        }
        budget.consume(64L * weightCount);
        Map<Long, Integer> weights = new LinkedHashMap<>();
        for (int index = 0; index < weightCount; index++) {
            long tick = input.readLong();
            int weight = input.readInt();
            if (weights.putIfAbsent(tick, weight) != null) {
                throw new IllegalArgumentException("Career G-06 attention tick is duplicated");
            }
        }
        return new CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState(side,
                createdSequence, evidence, lastMatchedTick, score, evidenceTicks, evidenceKinds,
                hypothesis, attention, idleCompleteTicks, appliedDecaySteps, pendingEffect,
                hypothesisSinceObservationTick, weights);
    }

    private static void writeObservation(DataOutputStream output,
            CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation row)
            throws IOException {
        output.writeLong(row.observationSequence());
        output.writeLong(row.logicalTick());
        output.writeLong(row.windowStartTick());
        output.writeLong(row.previousSourceSequenceHighWater());
        output.writeLong(row.frameSourceSequenceHighWater());
        writeEvents(output, row.consumedEvents());
    }

    private static CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation
            readObservation(DataInputStream input, DecodeBudget budget) throws IOException {
        long sequence = input.readLong();
        long logicalTick = input.readLong();
        long windowStart = input.readLong();
        long previousHighWater = input.readLong();
        long frameHighWater = input.readLong();
        List<PublicMarketActivityEvent> events = readEvents(input, budget);
        return new CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation(
                sequence, logicalTick, windowStart, previousHighWater, frameHighWater, events);
    }

    private static void writeEvents(DataOutputStream output,
            List<PublicMarketActivityEvent> events) throws IOException {
        output.writeInt(events.size());
        for (PublicMarketActivityEvent event : events) {
            output.writeLong(event.logicalTick());
            output.writeLong(event.sequence());
            writeEnum(output, event.kind());
            writeEnum(output, event.side());
            output.writeLong(Double.doubleToRawLongBits(event.price()));
            output.writeLong(event.quantity());
        }
    }

    private static List<PublicMarketActivityEvent> readEvents(DataInputStream input,
            DecodeBudget budget) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > input.available() / MIN_EVENT_BYTES) {
            throw new IllegalArgumentException("Career G-06 event count is invalid");
        }
        budget.consume(320L * count);
        List<PublicMarketActivityEvent> events = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            events.add(new PublicMarketActivityEvent(input.readLong(), input.readLong(),
                    readEnum(input, PublicMarketActivityEvent.Kind.class, budget),
                    readEnum(input, OrderSide.class, budget),
                    Double.longBitsToDouble(input.readLong()), input.readLong()));
        }
        return events;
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
            throw new IllegalArgumentException("Career G-06 enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes;
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career G-06 text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career G-06 text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career G-06 text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career G-06 text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career G-06 boolean is invalid");
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career G-06 decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private BoundedOutput() { super(4_096); }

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
                throw new IllegalArgumentException("Career G-06 payload exceeds limit");
            }
        }
    }

    private static final class ComparingOutput extends java.io.OutputStream {
        private final byte[] expected;
        private long count;
        private boolean equal = true;

        private ComparingOutput(byte[] expected) {
            this.expected = Objects.requireNonNull(expected, "expected");
        }

        @Override
        public void write(int value) {
            requireCapacity(1);
            if (count >= expected.length || expected[(int) count] != (byte) value) {
                equal = false;
            }
            count++;
        }

        @Override
        public void write(byte[] values, int offset, int length) {
            Objects.requireNonNull(values, "values");
            if (offset < 0 || length < 0 || length > values.length - offset) {
                throw new IndexOutOfBoundsException();
            }
            requireCapacity(length);
            int comparableLength = (int) Math.min((long) length,
                    Math.max(0L, (long) expected.length - count));
            for (int index = 0; index < comparableLength; index++) {
                if (expected[(int) count + index] != values[offset + index]) equal = false;
            }
            if (comparableLength != length) equal = false;
            count += length;
        }

        private boolean matches() {
            return equal && count == expected.length;
        }

        private void requireCapacity(int additionalBytes) {
            if (additionalBytes < 0 || count + (long) additionalBytes > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career G-06 payload exceeds limit");
            }
        }
    }
}
