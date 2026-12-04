package StockMainAction.application.research;

import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.SignalStrength;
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

/** Explicit bounded binary schema for the trusted Career research notebook owner. */
public final class CareerPlayerResearchOwnerBinaryCodec {
    private static final int MAGIC = 0x43505231; // CPR1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 64 * 1024;
    private static final int MAX_HYPOTHESES = PlayerResearchNotebook.MAX_HYPOTHESES;
    private static final int MAX_EVIDENCE_PER_HYPOTHESIS =
            PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS;

    private CareerPlayerResearchOwnerBinaryCodec() { }

    public static byte[] encode(CareerPlayerResearchOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupported(snapshot);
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
                output.writeLong(snapshot.notebookGeneration());
                output.writeLong(snapshot.notebookRevision());
                output.writeLong(snapshot.nextHypothesisId());
                output.writeLong(snapshot.nextOrderEvidenceAttachmentId());
                output.writeInt(snapshot.hypotheses().size());
                for (CareerPlayerResearchOwnerSnapshot.HypothesisState hypothesis
                        : snapshot.hypotheses()) {
                    writeHypothesis(output, hypothesis);
                }
                writeCareerId(output, snapshot.stableIdentitySequence().careerId());
                output.writeLong(snapshot.stableIdentitySequence().nextSequence());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career research encode failed", impossible);
        }
    }

    public static CareerPlayerResearchOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career research payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career research schema is unsupported");
            }
            CareerPlayerResearchOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerPlayerResearchOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerPlayerResearchOwnerSnapshot.Capability capability = readEnum(input,
                    CareerPlayerResearchOwnerSnapshot.Capability.class, budget);
            CareerPlayerResearchOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerPlayerResearchOwnerSnapshot.ProductionContinuity.class, budget);
            CareerPlayerResearchOwnerSnapshot.HistoryCoverage coverage = readEnum(input,
                    CareerPlayerResearchOwnerSnapshot.HistoryCoverage.class, budget);
            CareerPlayerResearchOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            long notebookGeneration = input.readLong();
            long notebookRevision = input.readLong();
            long nextHypothesisId = input.readLong();
            long nextOrderEvidenceAttachmentId = input.readLong();
            int hypothesisCount = input.readInt();
            if (hypothesisCount < 0 || hypothesisCount > MAX_HYPOTHESES
                    || hypothesisCount > input.available() / 48) {
                throw new IllegalArgumentException("Career research hypothesis count is invalid");
            }
            budget.consume(512L * hypothesisCount);
            List<CareerPlayerResearchOwnerSnapshot.HypothesisState> hypotheses =
                    new ArrayList<>(hypothesisCount);
            for (int index = 0; index < hypothesisCount; index++) {
                hypotheses.add(readHypothesis(input, budget));
            }
            CareerPlayerResearchOwnerSnapshot.StableIdentitySequence stableSequence =
                    new CareerPlayerResearchOwnerSnapshot.StableIdentitySequence(
                            readCareerId(input), input.readLong());
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career research payload has trailing bytes");
            }
            if (ownerKind != CareerPlayerResearchOwnerSnapshot.OwnerKind.CAREER_PLAYER_RESEARCH
                    || !CareerPlayerResearchOwnerSnapshot.STABLE_INSTANCE_ID.equals(instanceId)
                    || revision != CareerPlayerResearchOwnerSnapshot.REVISION
                    || capability != CareerPlayerResearchOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerPlayerResearchOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerPlayerResearchOwnerSnapshot.HistoryCoverage.INCOMPLETE) {
                throw new IllegalArgumentException("Career research owner metadata is unsupported");
            }
            CareerPlayerResearchOwnerSnapshot snapshot = new CareerPlayerResearchOwnerSnapshot(
                    identity, notebookGeneration, notebookRevision, nextHypothesisId,
                    nextOrderEvidenceAttachmentId, hypotheses, stableSequence);
            requireSupported(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career research payload is malformed", failure);
        }
    }

    public static CareerPlayerResearchOwnerSnapshot roundTrip(
            CareerPlayerResearchOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    public static boolean hasSameEncoding(CareerPlayerResearchOwnerSnapshot left,
            CareerPlayerResearchOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupported(CareerPlayerResearchOwnerSnapshot snapshot) {
        CareerPlayerResearchOwnerSnapshot.CaptureIdentity identity = snapshot.captureIdentity();
        if (snapshot.ownerKind() != CareerPlayerResearchOwnerSnapshot.OwnerKind.CAREER_PLAYER_RESEARCH
                || !CareerPlayerResearchOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerPlayerResearchOwnerSnapshot.REVISION
                || snapshot.capability() != CareerPlayerResearchOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerPlayerResearchOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.historyCoverage()
                        != CareerPlayerResearchOwnerSnapshot.HistoryCoverage.INCOMPLETE
                || identity.origin() != CareerPlayerResearchOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || snapshot.notebookGeneration() != identity.generation()
                || snapshot.notebookRevision() < 0
                || snapshot.nextHypothesisId() < 1
                || snapshot.nextOrderEvidenceAttachmentId() < 1
                || snapshot.hypotheses().size() > MAX_HYPOTHESES
                || !snapshot.stableIdentitySequence().careerId().equals(identity.careerId())
                || snapshot.stableIdentitySequence().nextSequence() < 1) {
            throw new IllegalArgumentException("Career research owner metadata is unsupported");
        }
        for (CareerPlayerResearchOwnerSnapshot.HypothesisState hypothesis
                : snapshot.hypotheses()) {
            if (hypothesis.evidence().size() + hypothesis.tradeEvidence().size()
                            + hypothesis.orderEvidence().size() > MAX_EVIDENCE_PER_HYPOTHESIS) {
                throw new IllegalArgumentException("Career research evidence count exceeds limit");
            }
        }
    }

    private static void writeHypothesis(DataOutputStream output,
            CareerPlayerResearchOwnerSnapshot.HypothesisState state) throws IOException {
        output.writeLong(state.id().generation());
        output.writeLong(state.id().value());
        writeCareerId(output, state.stableId().careerId());
        output.writeLong(state.stableId().sequence());
        writeText(output, state.target());
        writeText(output, state.thesis());
        writeText(output, state.notes());
        output.writeInt(state.confidence());
        writeEnum(output, state.status());
        writeText(output, state.invalidationReason());
        output.writeLong(state.createdTick());
        output.writeLong(state.updatedTick());
        output.writeInt(state.evidence().size());
        for (CareerPlayerResearchOwnerSnapshot.EvidenceState evidence : state.evidence()) {
            writeEvidence(output, evidence);
        }
        output.writeInt(state.tradeEvidence().size());
        for (CareerPlayerResearchOwnerSnapshot.TradeEvidenceState evidence : state.tradeEvidence()) {
            writeTradeEvidence(output, evidence);
        }
        output.writeInt(state.orderEvidence().size());
        for (CareerPlayerResearchOwnerSnapshot.OrderEvidenceState evidence : state.orderEvidence()) {
            writeOrderEvidence(output, evidence);
        }
    }

    private static CareerPlayerResearchOwnerSnapshot.HypothesisState readHypothesis(
            DataInputStream input, DecodeBudget budget) throws IOException {
        PlayerHypothesisId id = new PlayerHypothesisId(input.readLong(), input.readLong());
        CareerResearchHypothesisId stableId = new CareerResearchHypothesisId(
                readCareerId(input), input.readLong());
        String target = readText(input, budget);
        String thesis = readText(input, budget);
        String notes = readText(input, budget);
        int confidence = input.readInt();
        PlayerHypothesisStatus status = readEnum(input, PlayerHypothesisStatus.class, budget);
        String invalidationReason = readText(input, budget);
        long createdTick = input.readLong();
        long updatedTick = input.readLong();
        List<CareerPlayerResearchOwnerSnapshot.EvidenceState> evidence = readList(input, budget,
                MAX_EVIDENCE_PER_HYPOTHESIS, CareerPlayerResearchOwnerBinaryCodec::readEvidence);
        List<CareerPlayerResearchOwnerSnapshot.TradeEvidenceState> tradeEvidence = readList(
                input, budget, MAX_EVIDENCE_PER_HYPOTHESIS,
                CareerPlayerResearchOwnerBinaryCodec::readTradeEvidence);
        List<CareerPlayerResearchOwnerSnapshot.OrderEvidenceState> orderEvidence = readList(
                input, budget, MAX_EVIDENCE_PER_HYPOTHESIS,
                CareerPlayerResearchOwnerBinaryCodec::readOrderEvidence);
        return new CareerPlayerResearchOwnerSnapshot.HypothesisState(id, stableId, target,
                thesis, notes, confidence, status, invalidationReason, createdTick, updatedTick,
                evidence, tradeEvidence, orderEvidence);
    }

    private static void writeEvidence(DataOutputStream output,
            CareerPlayerResearchOwnerSnapshot.EvidenceState evidence) throws IOException {
        PlayerResearchEvidenceSnapshot source = evidence.source();
        output.writeLong(source.sourceGeneration());
        output.writeLong(source.sourceSequence());
        writeText(output, source.symbol());
        writeEnum(output, source.layer());
        writeText(output, source.publicType());
        writeEnum(output, source.transitionKind());
        output.writeLong(source.observedTick());
        writeText(output, source.direction());
        writeEnum(output, source.strength());
        writeText(output, source.summary());
        output.writeBoolean(source.summaryComplete());
        writeEnum(output, evidence.role());
        writeText(output, evidence.note());
    }

    private static CareerPlayerResearchOwnerSnapshot.EvidenceState readEvidence(
            DataInputStream input, DecodeBudget budget) throws IOException {
        PlayerResearchEvidenceSnapshot source = new PlayerResearchEvidenceSnapshot(
                input.readLong(), input.readLong(), readText(input, budget),
                readEnum(input, PlayerPublicTransitionLayer.class, budget),
                readText(input, budget), readEnum(input, PlayerPublicTransitionKind.class, budget),
                input.readLong(), readText(input, budget),
                readEnum(input, SignalStrength.class, budget), readText(input, budget),
                readBoolean(input));
        return new CareerPlayerResearchOwnerSnapshot.EvidenceState(source,
                readEnum(input, PlayerEvidenceRole.class, budget), readText(input, budget));
    }

    private static void writeTradeEvidence(DataOutputStream output,
            CareerPlayerResearchOwnerSnapshot.TradeEvidenceState evidence) throws IOException {
        PlayerResearchTradeEvidenceSnapshot source = evidence.source();
        output.writeLong(source.sourceGeneration());
        writeText(output, source.transactionId());
        writeText(output, source.symbol());
        writeEnum(output, source.playerSide());
        output.writeLong(Double.doubleToRawLongBits(source.price()));
        output.writeInt(source.volume());
        output.writeLong(source.simulationTick());
        writeText(output, source.counterpartyLabel());
        writeEnum(output, source.counterpartyLabelStatus());
        output.writeBoolean(evidence.sourceReceipt() != null);
        if (evidence.sourceReceipt() != null) writeTradeReceipt(output, evidence.sourceReceipt());
        writeEnum(output, evidence.role());
        writeText(output, evidence.note());
    }

    private static CareerPlayerResearchOwnerSnapshot.TradeEvidenceState readTradeEvidence(
            DataInputStream input, DecodeBudget budget) throws IOException {
        PlayerResearchTradeEvidenceSnapshot source = new PlayerResearchTradeEvidenceSnapshot(
                input.readLong(), readText(input, budget), readText(input, budget),
                readEnum(input, OrderSide.class, budget),
                Double.longBitsToDouble(input.readLong()), input.readInt(), input.readLong(),
                readText(input, budget), readEnum(input,
                        PlayerTradeCounterpartyLabelStatus.class, budget));
        CareerPlayerTradeEvidenceSourceReceipt receipt = readBoolean(input)
                ? readTradeReceipt(input, budget) : null;
        return new CareerPlayerResearchOwnerSnapshot.TradeEvidenceState(source, evidenceRole(input,
                budget), readText(input, budget), receipt);
    }

    private static void writeOrderEvidence(DataOutputStream output,
            CareerPlayerResearchOwnerSnapshot.OrderEvidenceState evidence) throws IOException {
        PlayerResearchOrderEvidenceSnapshot source = evidence.source();
        output.writeLong(source.sourceGeneration());
        writeText(output, source.orderId());
        writeText(output, source.symbol());
        writeEnum(output, source.playerSide());
        output.writeLong(Double.doubleToRawLongBits(source.submittedLimitPrice()));
        output.writeLong(Double.doubleToRawLongBits(source.acceptedLimitPrice()));
        output.writeInt(source.cancelledQuantity());
        output.writeInt(source.day());
        output.writeLong(source.logicalTick());
        writeEnum(output, source.cancellationSource());
        writeOrderReceipt(output, evidence.sourceReceipt());
        output.writeLong(evidence.evidenceId().generation());
        output.writeLong(evidence.evidenceId().sequence());
        writeEnum(output, evidence.role());
        writeText(output, evidence.note());
    }

    private static CareerPlayerResearchOwnerSnapshot.OrderEvidenceState readOrderEvidence(
            DataInputStream input, DecodeBudget budget) throws IOException {
        PlayerResearchOrderEvidenceSnapshot source = new PlayerResearchOrderEvidenceSnapshot(
                input.readLong(), readText(input, budget), readText(input, budget),
                readEnum(input, OrderSide.class, budget), Double.longBitsToDouble(input.readLong()),
                Double.longBitsToDouble(input.readLong()), input.readInt(), input.readInt(),
                input.readLong(), readEnum(input,
                        PlayerResearchOrderEvidenceSnapshot.CancellationSource.class, budget));
        CareerPlayerOrderEvidenceSourceReceipt receipt = readOrderReceipt(input, budget);
        PlayerResearchOrderEvidenceId evidenceId = PlayerResearchOrderEvidenceId.issue(
                input.readLong(), input.readLong());
        return new CareerPlayerResearchOwnerSnapshot.OrderEvidenceState(source, receipt,
                evidenceId, evidenceRole(input, budget), readText(input, budget));
    }

    private static CareerPlayerTradeEvidenceSourceReceipt readTradeReceipt(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPlayerTradeEvidenceSourceReceipt(readCareerId(input), input.readLong(),
                readText(input, budget), readText(input, budget), input.readLong());
    }

    private static void writeTradeReceipt(DataOutputStream output,
            CareerPlayerTradeEvidenceSourceReceipt receipt) throws IOException {
        writeCareerId(output, receipt.careerId());
        output.writeLong(receipt.sourceGeneration());
        writeText(output, receipt.producerKind());
        writeText(output, receipt.producerInstance());
        output.writeLong(receipt.producerSequence());
    }

    private static CareerPlayerOrderEvidenceSourceReceipt readOrderReceipt(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPlayerOrderEvidenceSourceReceipt(readCareerId(input), input.readLong(),
                readText(input, budget), readText(input, budget), input.readLong(), input.readInt());
    }

    private static void writeOrderReceipt(DataOutputStream output,
            CareerPlayerOrderEvidenceSourceReceipt receipt) throws IOException {
        writeCareerId(output, receipt.careerId());
        output.writeLong(receipt.sourceGeneration());
        writeText(output, receipt.producerKind());
        writeText(output, receipt.producerInstance());
        output.writeLong(receipt.producerSequence());
        output.writeInt(receipt.day());
    }

    private static <T> List<T> readList(DataInputStream input, DecodeBudget budget, int maximum,
            CheckedReader<T> reader) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > maximum || count > input.available() / 8) {
            throw new IllegalArgumentException("Career research evidence count is invalid");
        }
        budget.consume(256L * count);
        List<T> values = new ArrayList<>(count);
        for (int index = 0; index < count; index++) values.add(reader.read(input, budget));
        return values;
    }

    private static PlayerEvidenceRole evidenceRole(DataInputStream input, DecodeBudget budget)
            throws IOException {
        return readEnum(input, PlayerEvidenceRole.class, budget);
    }

    private static void writeIdentity(DataOutputStream output,
            CareerPlayerResearchOwnerSnapshot.CaptureIdentity identity) throws IOException {
        writeCareerId(output, identity.careerId());
        output.writeLong(identity.generation());
        writeEnum(output, identity.origin());
        output.writeInt(identity.day());
        writeEnum(output, identity.phase());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeInt(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerPlayerResearchOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPlayerResearchOwnerSnapshot.CaptureIdentity(readCareerId(input),
                input.readLong(), readEnum(input,
                        CareerPlayerResearchOwnerSnapshot.Origin.class, budget), input.readInt(),
                readEnum(input, CareerTradingPhase.class, budget), input.readInt(),
                input.readLong(), input.readInt(), readText(input, budget));
    }

    private static void writeCareerId(DataOutputStream output, CareerId careerId)
            throws IOException {
        UUID id = Objects.requireNonNull(careerId, "careerId").value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
    }

    private static CareerId readCareerId(DataInputStream input) throws IOException {
        return new CareerId(new UUID(input.readLong(), input.readLong()));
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
            throw new IllegalArgumentException("Career research enum is unsupported", unknown);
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
            throw new IllegalArgumentException("Career research text is malformed", malformed);
        }
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career research text exceeds its limit");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career research text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career research text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career research boolean is malformed");
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;
        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career research decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    @FunctionalInterface
    private interface CheckedReader<T> {
        T read(DataInputStream input, DecodeBudget budget) throws IOException;
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(8_192); }
        @Override public synchronized void write(int value) {
            ensureCapacityFor(1);
            super.write(value);
        }
        @Override public synchronized void write(byte[] bytes, int offset, int length) {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            ensureCapacityFor(length);
            super.write(bytes, offset, length);
        }
        private void ensureCapacityFor(int additionalBytes) {
            if (additionalBytes < 0 || (long) count + additionalBytes > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career research payload exceeds limit");
            }
        }
    }
}
