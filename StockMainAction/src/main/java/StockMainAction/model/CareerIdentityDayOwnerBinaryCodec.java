package StockMainAction.model;

import StockMainAction.model.game.CareerCloseResult;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerCloseSummary;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerSimulationSpeed;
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
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for the revision-1 Career identity/day owner. */
final class CareerIdentityDayOwnerBinaryCodec {
    private static final int MAGIC = 0x43494431; // CID1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 32 * 1024;
    private static final int MAX_ZONE_ID_BYTES = 256;

    private CareerIdentityDayOwnerBinaryCodec() { }

    static byte[] encode(CareerIdentityDayOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(512);
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeText(output, snapshot.ownerKind().name(), 64);
                writeText(output, snapshot.stableInstanceId(), 64);
                output.writeInt(snapshot.revision());
                writeText(output, snapshot.capability().name(), 64);
                writeText(output, snapshot.productionContinuity().name(), 64);
                writeText(output, snapshot.historyCoverage().name(), 64);

                CareerIdentityDayOwnerSnapshot.CaptureIdentity identity =
                        snapshot.captureIdentity();
                UUID careerId = identity.careerId().value();
                output.writeLong(careerId.getMostSignificantBits());
                output.writeLong(careerId.getLeastSignificantBits());
                output.writeLong(identity.generation());
                writeText(output, identity.origin().name(), 64);
                output.writeInt(identity.day());
                writeText(output, identity.phase().name(), 64);
                output.writeInt(identity.tradingTicksCompleted());
                output.writeLong(identity.phaseEpoch());
                output.writeInt(identity.simulationTick());

                output.writeLong(snapshot.logicalClockEpoch().getEpochSecond());
                output.writeInt(snapshot.logicalClockEpoch().getNano());
                writeText(output, snapshot.logicalClockZoneId(), MAX_ZONE_ID_BYTES);
                output.writeBoolean(snapshot.tradingDayHadTrade());
                output.writeDouble(snapshot.tradingDayLastTradePrice());
                output.writeDouble(snapshot.previousCloseReferencePrice());
                output.writeLong(snapshot.nextAdmissionReceiptId());
                writeText(output, snapshot.simulationSpeed().name(), 64);

                CareerIdentityDayOwnerSnapshot.CloseResultState closeState =
                        snapshot.closeResultState();
                writeText(output, closeState.kind().name(), 64);
                if (closeState.kind()
                        == CareerIdentityDayOwnerSnapshot.CloseResultKind.COMPLETED) {
                    CareerCloseResult result = closeState.result();
                    output.writeInt(result.day());
                    writeText(output, result.status().name(), 64);
                    CareerCloseSummary summary = result.summary();
                    output.writeInt(summary.day());
                    output.writeDouble(summary.referencePrice());
                    output.writeBoolean(summary.hadTrade());
                }

                CareerIdentityDayOwnerSnapshot.RootPacingState pacing =
                        snapshot.rootPacingState();
                output.writeBoolean(pacing.running());
                output.writeBoolean(pacing.resumeAfterCareerPause());
            }
            byte[] encoded = buffer.toByteArray();
            if (encoded.length > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career identity/day payload exceeds limit");
            }
            return encoded;
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career identity/day encode failed",
                    impossible);
        }
    }

    static CareerIdentityDayOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career identity/day payload length is invalid");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career identity/day payload schema is unsupported");
            }
            CareerIdentityDayOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerIdentityDayOwnerSnapshot.OwnerKind.class, 64);
            String stableInstanceId = readText(input, 64);
            int ownerRevision = input.readInt();
            CareerIdentityDayOwnerSnapshot.Capability capability = readEnum(input,
                    CareerIdentityDayOwnerSnapshot.Capability.class, 64);
            CareerIdentityDayOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerIdentityDayOwnerSnapshot.ProductionContinuity.class, 64);
            CareerIdentityDayOwnerSnapshot.HistoryCoverage historyCoverage = readEnum(input,
                    CareerIdentityDayOwnerSnapshot.HistoryCoverage.class, 64);
            if (ownerKind != CareerIdentityDayOwnerSnapshot.OwnerKind.CAREER_IDENTITY_DAY
                    || !CareerIdentityDayOwnerSnapshot.STABLE_INSTANCE_ID
                            .equals(stableInstanceId)
                    || ownerRevision != CareerIdentityDayOwnerSnapshot.REVISION
                    || capability != CareerIdentityDayOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerIdentityDayOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || historyCoverage != CareerIdentityDayOwnerSnapshot.HistoryCoverage
                            .INCOMPLETE) {
                throw new IllegalArgumentException(
                        "Career identity/day owner identity or revision is unsupported");
            }

            CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
            long generation = input.readLong();
            CareerIdentityDayOwnerSnapshot.Origin origin = readEnum(input,
                    CareerIdentityDayOwnerSnapshot.Origin.class, 64);
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, 64);
            int ticks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            CareerIdentityDayOwnerSnapshot.CaptureIdentity identity =
                    new CareerIdentityDayOwnerSnapshot.CaptureIdentity(careerId, generation,
                            origin, day, phase, ticks, phaseEpoch, simulationTick);

            long logicalClockSeconds = input.readLong();
            int logicalClockNanos = input.readInt();
            if (logicalClockNanos < 0 || logicalClockNanos > 999_999_999) {
                throw new IllegalArgumentException(
                        "Career identity/day logical clock nanos are invalid");
            }
            Instant logicalClockEpoch = Instant.ofEpochSecond(
                    logicalClockSeconds, logicalClockNanos);
            String logicalClockZoneId = readText(input, MAX_ZONE_ID_BYTES);
            boolean tradingDayHadTrade = readBoolean(input);
            double tradingDayLastTradePrice = input.readDouble();
            double previousCloseReferencePrice = input.readDouble();
            long nextAdmissionReceiptId = input.readLong();
            CareerSimulationSpeed simulationSpeed = readEnum(input,
                    CareerSimulationSpeed.class, 64);

            CareerIdentityDayOwnerSnapshot.CloseResultKind closeKind = readEnum(input,
                    CareerIdentityDayOwnerSnapshot.CloseResultKind.class, 64);
            CareerIdentityDayOwnerSnapshot.CloseResultState closeState;
            if (closeKind == CareerIdentityDayOwnerSnapshot.CloseResultKind.NO_CLOSE_RESULT) {
                closeState = new CareerIdentityDayOwnerSnapshot.CloseResultState(closeKind, null);
            } else {
                int closeDay = input.readInt();
                CareerCloseStatus closeStatus = readEnum(input, CareerCloseStatus.class, 64);
                int summaryDay = input.readInt();
                double summaryReferencePrice = input.readDouble();
                boolean summaryHadTrade = input.readBoolean();
                CareerCloseSummary summary = new CareerCloseSummary(
                        summaryDay, summaryReferencePrice, summaryHadTrade);
                CareerCloseResult result = new CareerCloseResult(
                        closeDay, closeStatus, summary);
                closeState = new CareerIdentityDayOwnerSnapshot.CloseResultState(
                        closeKind, result);
            }

            CareerIdentityDayOwnerSnapshot.RootPacingState pacing =
                    new CareerIdentityDayOwnerSnapshot.RootPacingState(
                            readBoolean(input), readBoolean(input));
            if (input.available() != 0) {
                throw new IllegalArgumentException(
                        "Career identity/day payload has trailing bytes");
            }
            return new CareerIdentityDayOwnerSnapshot(identity, logicalClockEpoch,
                    logicalClockZoneId, tradingDayHadTrade, tradingDayLastTradePrice,
                    previousCloseReferencePrice, nextAdmissionReceiptId, simulationSpeed,
                    closeState, pacing);
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career identity/day payload is malformed",
                    failure);
        }
    }

    static CareerIdentityDayOwnerSnapshot roundTrip(
            CareerIdentityDayOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerIdentityDayOwnerSnapshot left,
            CareerIdentityDayOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerIdentityDayOwnerSnapshot snapshot) {
        if (snapshot.revision() != CareerIdentityDayOwnerSnapshot.REVISION
                || snapshot.ownerKind()
                        != CareerIdentityDayOwnerSnapshot.OwnerKind.CAREER_IDENTITY_DAY
                || !CareerIdentityDayOwnerSnapshot.STABLE_INSTANCE_ID
                        .equals(snapshot.stableInstanceId())
                || snapshot.capability() != CareerIdentityDayOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerIdentityDayOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.historyCoverage()
                        != CareerIdentityDayOwnerSnapshot.HistoryCoverage.INCOMPLETE) {
            throw new IllegalArgumentException(
                    "Career identity/day owner identity or revision is unsupported");
        }
    }

    private static void writeText(DataOutputStream output, String value, int maximumBytes)
            throws IOException {
        byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maximumBytes) {
            throw new IllegalArgumentException("Career identity/day text field exceeds limit");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, int maximumBytes) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > maximumBytes || length > input.available()) {
            throw new IllegalArgumentException("Career identity/day text length is invalid");
        }
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career identity/day text is malformed",
                    malformed);
        }
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType,
            int maximumBytes) throws IOException {
        String value = readText(input, maximumBytes);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career identity/day enum is unsupported",
                    unknown);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career identity/day boolean is malformed");
        }
        return value == 1;
    }
}
