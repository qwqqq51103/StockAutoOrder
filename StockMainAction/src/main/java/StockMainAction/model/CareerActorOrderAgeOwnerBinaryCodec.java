package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

/** Explicit bounded binary schema for Career actor-local order-age timestamps. */
final class CareerActorOrderAgeOwnerBinaryCodec {
    private static final int MAGIC = 0x43414f31; // CAO1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;
    // Leaves headroom for decoded String/TreeMap entries under the approved
    // 256 MiB decoded-content ceiling.
    private static final int MAX_TOTAL_ORDER_IDS = 200_000;

    private CareerActorOrderAgeOwnerBinaryCodec() { }

    static byte[] encode(CareerActorOrderAgeOwnerSnapshot snapshot) {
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
                writeEnum(output, snapshot.historyCoverage());
                writeIdentity(output, snapshot.captureIdentity());
                output.writeInt(snapshot.actorSlots().size());
                int totalOrderIds = 0;
                for (CareerActorOrderAgeOwnerSnapshot.ActorSlot slot : snapshot.actorSlots()) {
                    writeText(output, slot.participantInstanceId());
                    writeEnum(output, slot.role());
                    output.writeInt(slot.ordinal());
                    writeEnum(output, slot.clockBinding());
                    TreeMap<String, Long> ordered = new TreeMap<>(slot.creationTimesMillis());
                    totalOrderIds = Math.addExact(totalOrderIds, ordered.size());
                    if (totalOrderIds > MAX_TOTAL_ORDER_IDS) {
                        throw new IllegalArgumentException(
                                "Career order-age entry count exceeds limit");
                    }
                    output.writeInt(ordered.size());
                    for (Map.Entry<String, Long> entry : ordered.entrySet()) {
                        writeText(output, entry.getKey());
                        output.writeLong(Objects.requireNonNull(entry.getValue(), "createdAt"));
                    }
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career order-age encode failed", impossible);
        }
    }

    static CareerActorOrderAgeOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career order-age payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career order-age schema is unsupported");
            }
            CareerActorOrderAgeOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerActorOrderAgeOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerActorOrderAgeOwnerSnapshot.Capability capability = readEnum(input,
                    CareerActorOrderAgeOwnerSnapshot.Capability.class, budget);
            CareerActorOrderAgeOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerActorOrderAgeOwnerSnapshot.ProductionContinuity.class, budget);
            CareerActorOrderAgeOwnerSnapshot.HistoryCoverage coverage = readEnum(input,
                    CareerActorOrderAgeOwnerSnapshot.HistoryCoverage.class, budget);
            CareerActorOrderAgeOwnerSnapshot.CaptureIdentity identity = readIdentity(input, budget);
            int slotCount = input.readInt();
            if (slotCount != 17) {
                throw new IllegalArgumentException("Career order-age actor count is invalid");
            }
            budget.consume(128L * slotCount);
            List<CareerActorOrderAgeOwnerSnapshot.ActorSlot> slots =
                    new ArrayList<>(slotCount);
            int totalOrderIds = 0;
            for (int index = 0; index < slotCount; index++) {
                String participantId = readText(input, budget);
                CareerParticipantAccountOwnerSnapshot.ParticipantRole role = readEnum(input,
                        CareerParticipantAccountOwnerSnapshot.ParticipantRole.class, budget);
                int ordinal = input.readInt();
                CareerActorOrderAgeOwnerSnapshot.ClockBinding clockBinding = readEnum(input,
                        CareerActorOrderAgeOwnerSnapshot.ClockBinding.class, budget);
                int entryCount = input.readInt();
                if (entryCount < 0 || entryCount > MAX_TOTAL_ORDER_IDS - totalOrderIds
                        || entryCount > input.available() / 13) {
                    throw new IllegalArgumentException("Career order-age entry count is invalid");
                }
                totalOrderIds += entryCount;
                budget.consume(128L * entryCount);
                Map<String, Long> entries = new TreeMap<>();
                String previousKey = null;
                for (int item = 0; item < entryCount; item++) {
                    String orderId = readText(input, budget);
                    long createdAt = input.readLong();
                    if (orderId.isBlank() || (previousKey != null
                            && previousKey.compareTo(orderId) >= 0)
                            || entries.put(orderId, createdAt) != null) {
                        throw new IllegalArgumentException(
                                "Career order-age entries are not canonical");
                    }
                    previousKey = orderId;
                }
                slots.add(new CareerActorOrderAgeOwnerSnapshot.ActorSlot(participantId, role,
                        ordinal, clockBinding, entries));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career order-age payload has trailing bytes");
            }
            if (ownerKind != CareerActorOrderAgeOwnerSnapshot.OwnerKind.CAREER_ACTOR_ORDER_AGE
                    || !CareerActorOrderAgeOwnerSnapshot.STABLE_INSTANCE_ID.equals(instanceId)
                    || revision != CareerActorOrderAgeOwnerSnapshot.REVISION
                    || capability != CareerActorOrderAgeOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerActorOrderAgeOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerActorOrderAgeOwnerSnapshot.HistoryCoverage.INCOMPLETE) {
                throw new IllegalArgumentException("Career order-age owner identity is unsupported");
            }
            CareerActorOrderAgeOwnerSnapshot snapshot =
                    new CareerActorOrderAgeOwnerSnapshot(identity, slots);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career order-age payload is malformed", failure);
        }
    }

    static CareerActorOrderAgeOwnerSnapshot roundTrip(
            CareerActorOrderAgeOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerActorOrderAgeOwnerSnapshot left,
            CareerActorOrderAgeOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerActorOrderAgeOwnerSnapshot snapshot) {
        if (snapshot.ownerKind() != CareerActorOrderAgeOwnerSnapshot.OwnerKind.CAREER_ACTOR_ORDER_AGE
                || !CareerActorOrderAgeOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerActorOrderAgeOwnerSnapshot.REVISION
                || snapshot.capability() != CareerActorOrderAgeOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerActorOrderAgeOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.historyCoverage()
                        != CareerActorOrderAgeOwnerSnapshot.HistoryCoverage.INCOMPLETE
                || snapshot.captureIdentity().origin()
                        != CareerActorOrderAgeOwnerSnapshot.Origin.TRUSTED_FACTORY
                || snapshot.captureIdentity().phase() != CareerTradingPhase.AFTER_MARKET
                || snapshot.captureIdentity().tradingTicksCompleted() != 1_200
                || snapshot.actorSlots().size() != 17) {
            throw new IllegalArgumentException("Career order-age owner metadata is unsupported");
        }
        int totalOrderIds = 0;
        for (CareerActorOrderAgeOwnerSnapshot.ActorSlot slot : snapshot.actorSlots()) {
            totalOrderIds = Math.addExact(totalOrderIds, slot.creationTimesMillis().size());
            if (totalOrderIds > MAX_TOTAL_ORDER_IDS) {
                throw new IllegalArgumentException("Career order-age entry count exceeds limit");
            }
            for (Map.Entry<String, Long> entry : slot.creationTimesMillis().entrySet()) {
                String orderId = Objects.requireNonNull(entry.getKey(), "orderId");
                if (orderId.isBlank()) {
                    throw new IllegalArgumentException("Career order-age order ID is blank");
                }
                Objects.requireNonNull(entry.getValue(), "createdAt");
            }
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerActorOrderAgeOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerActorOrderAgeOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerActorOrderAgeOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerActorOrderAgeOwnerSnapshot.Origin.class, budget),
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
            throw new IllegalArgumentException("Career order-age enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career order-age text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career order-age text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career order-age text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career order-age text is malformed", malformed);
        }
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career order-age decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(1_024); }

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
                throw new IllegalArgumentException("Career order-age payload exceeds limit");
            }
        }
    }
}
