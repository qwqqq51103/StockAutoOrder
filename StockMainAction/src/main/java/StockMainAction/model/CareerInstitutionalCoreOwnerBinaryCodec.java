package StockMainAction.model;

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
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded revision-1 schema for the fixed seven Career Institutional actors. */
final class CareerInstitutionalCoreOwnerBinaryCodec {
    private static final int MAGIC = 0x43494331; // CIC1
    private static final int SCHEMA_REVISION = 1;
    private static final int ACTOR_SLOTS = 7;
    private static final int MAX_TOTAL_ORDER_AGES = 200_000;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_ENCODED_BYTES = 16 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 32L * 1024 * 1024;

    private CareerInstitutionalCoreOwnerBinaryCodec() { }

    static byte[] encode(CareerInstitutionalCoreOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeEnum(output, snapshot.ownerKind());
                writeText(output, snapshot.stableInstanceId());
                output.writeInt(snapshot.revision());
                writeEnum(output, snapshot.capability());
                writeEnum(output, snapshot.productionContinuity());
                writeEnum(output, snapshot.stateCoverage());
                writeIdentity(output, snapshot.captureIdentity());
                output.writeInt(snapshot.actorSlots().size());
                for (CareerInstitutionalCoreOwnerSnapshot.ActorSlot slot : snapshot.actorSlots()) {
                    writeText(output, slot.participantInstanceId());
                    writeEnum(output, slot.role());
                    output.writeInt(slot.ordinal());
                    writeText(output, slot.accountInstanceId());
                    writeText(output, slot.institutionTypeCode());
                    CareerInstitutionalCoreOwnerSnapshot.ActorState state = slot.state();
                    output.writeInt(state.cooldownTicks());
                    writeText(output, state.status());
                    output.writeBoolean(state.careerLegacyCadenceTransferred());
                    output.writeInt(state.firstSeenOrderAges().size());
                    for (CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge age
                            : state.firstSeenOrderAges()) {
                        output.writeLong(age.orderSequence());
                        output.writeInt(age.firstSeenTick());
                    }
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career Institutional encode failed", impossible);
        }
    }

    static CareerInstitutionalCoreOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Institutional payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Institutional schema is unsupported");
            }
            CareerInstitutionalCoreOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerInstitutionalCoreOwnerSnapshot.OwnerKind.class, budget);
            String stableId = readText(input, budget);
            int revision = input.readInt();
            CareerInstitutionalCoreOwnerSnapshot.Capability capability = readEnum(input,
                    CareerInstitutionalCoreOwnerSnapshot.Capability.class, budget);
            CareerInstitutionalCoreOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerInstitutionalCoreOwnerSnapshot.ProductionContinuity.class, budget);
            CareerInstitutionalCoreOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerInstitutionalCoreOwnerSnapshot.StateCoverage.class, budget);
            CareerInstitutionalCoreOwnerSnapshot.CaptureIdentity identity = readIdentity(input,
                    budget);
            int slotCount = input.readInt();
            if (slotCount != ACTOR_SLOTS) {
                throw new IllegalArgumentException(
                        "Career Institutional actor slot count is invalid");
            }
            List<CareerInstitutionalCoreOwnerSnapshot.ActorSlot> slots =
                    new ArrayList<>(ACTOR_SLOTS);
            int totalOrderAges = 0;
            for (int index = 0; index < ACTOR_SLOTS; index++) {
                String participantId = readText(input, budget);
                CareerParticipantAccountOwnerSnapshot.ParticipantRole role = readEnum(input,
                        CareerParticipantAccountOwnerSnapshot.ParticipantRole.class, budget);
                int ordinal = input.readInt();
                String accountId = readText(input, budget);
                String institutionTypeCode = readText(input, budget);
                int cooldown = input.readInt();
                String status = readText(input, budget);
                boolean transferred = readBoolean(input);
                int ageCount = input.readInt();
                if (ageCount < 0 || ageCount > MAX_TOTAL_ORDER_AGES - totalOrderAges
                        || ageCount > input.available() / 12) {
                    throw new IllegalArgumentException(
                            "Career Institutional order-age count is invalid");
                }
                totalOrderAges += ageCount;
                budget.consume((long) ageCount * 40L);
                List<CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge> ages =
                        new ArrayList<>(ageCount);
                for (int ageIndex = 0; ageIndex < ageCount; ageIndex++) {
                    ages.add(new CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge(
                            input.readLong(), input.readInt()));
                }
                CareerInstitutionalCoreOwnerSnapshot.ActorState state =
                        new CareerInstitutionalCoreOwnerSnapshot.ActorState(
                                cooldown, status, transferred, ages);
                slots.add(new CareerInstitutionalCoreOwnerSnapshot.ActorSlot(participantId,
                        role, ordinal, accountId, institutionTypeCode, state));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career Institutional payload has trailing bytes");
            }
            CareerInstitutionalCoreOwnerSnapshot snapshot =
                    new CareerInstitutionalCoreOwnerSnapshot(identity, slots);
            if (ownerKind != CareerInstitutionalCoreOwnerSnapshot.OwnerKind
                            .CAREER_INSTITUTIONAL_CORE
                    || !CareerInstitutionalCoreOwnerSnapshot.STABLE_INSTANCE_ID.equals(stableId)
                    || revision != CareerInstitutionalCoreOwnerSnapshot.REVISION
                    || capability != CareerInstitutionalCoreOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerInstitutionalCoreOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerInstitutionalCoreOwnerSnapshot.StateCoverage.INCOMPLETE) {
                throw new IllegalArgumentException(
                        "Career Institutional owner metadata is invalid");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career Institutional payload is malformed", failure);
        }
    }

    static CareerInstitutionalCoreOwnerSnapshot roundTrip(
            CareerInstitutionalCoreOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerInstitutionalCoreOwnerSnapshot left,
            CareerInstitutionalCoreOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerInstitutionalCoreOwnerSnapshot snapshot) {
        CareerInstitutionalCoreOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        if (snapshot.ownerKind() != CareerInstitutionalCoreOwnerSnapshot.OwnerKind
                        .CAREER_INSTITUTIONAL_CORE
                || !CareerInstitutionalCoreOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerInstitutionalCoreOwnerSnapshot.REVISION
                || snapshot.capability() != CareerInstitutionalCoreOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerInstitutionalCoreOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerInstitutionalCoreOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin() != CareerInstitutionalCoreOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || snapshot.actorSlots().size() != ACTOR_SLOTS) {
            throw new IllegalArgumentException(
                    "Career Institutional owner scope is unsupported");
        }
        int totalOrderAges = 0;
        for (CareerInstitutionalCoreOwnerSnapshot.ActorSlot slot : snapshot.actorSlots()) {
            if (slot.state().status().isBlank()) {
                throw new IllegalArgumentException(
                        "Career Institutional actor status is invalid");
            }
            totalOrderAges = Math.addExact(totalOrderAges,
                    slot.state().firstSeenOrderAges().size());
            if (totalOrderAges > MAX_TOTAL_ORDER_AGES) {
                throw new IllegalArgumentException(
                        "Career Institutional order-age count exceeds the limit");
            }
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerInstitutionalCoreOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerInstitutionalCoreOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerInstitutionalCoreOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerInstitutionalCoreOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget), input.readInt(),
                input.readLong(), input.readInt(), readText(input, budget));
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
            throw new IllegalArgumentException(
                    "Career Institutional enum is unsupported", unknown);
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
            throw new IllegalArgumentException(
                    "Career Institutional text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career Institutional text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career Institutional text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career Institutional text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException(
                    "Career Institutional boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career Institutional decoded content exceeds limit");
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
                throw new IllegalArgumentException(
                        "Career Institutional payload exceeds limit");
            }
        }
    }
}
