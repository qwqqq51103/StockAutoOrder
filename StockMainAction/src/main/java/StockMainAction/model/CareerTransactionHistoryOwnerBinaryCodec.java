package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Transaction;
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
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Explicit bounded binary schema for the retained Career transaction-history owner. */
final class CareerTransactionHistoryOwnerBinaryCodec {
    private static final int MAGIC = 0x43544831; // CTH1
    private static final int SCHEMA_REVISION = 3;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 16 * 1024;
    private static final int RETAINED_ROWS = 1_000;
    private static final int MIN_TRANSACTION_BYTES = 192;
    private static final int MIN_FILL_BYTES = 24;
    private static final int MIN_ATTRIBUTION_BYTES = 14;

    private CareerTransactionHistoryOwnerBinaryCodec() { }

    static byte[] encode(CareerTransactionHistoryOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career transaction-history encode failed", impossible);
        }
    }

    private static void writeSnapshot(CareerTransactionHistoryOwnerSnapshot snapshot,
            DataOutputStream output) throws IOException {
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        writeEnum(output, snapshot.ownerKind());
        writeText(output, snapshot.stableInstanceId());
        output.writeInt(snapshot.revision());
        writeEnum(output, snapshot.capability());
        writeEnum(output, snapshot.productionContinuity());
        writeEnum(output, snapshot.historyCoverage());
        writeCareerId(output, snapshot.captureIdentity().careerId());
        output.writeLong(snapshot.captureIdentity().generation());
        writeEnum(output, snapshot.captureIdentity().origin());
        output.writeInt(snapshot.captureIdentity().day());
        writeEnum(output, snapshot.captureIdentity().phase());
        output.writeInt(snapshot.captureIdentity().tradingTicksCompleted());
        output.writeLong(snapshot.captureIdentity().phaseEpoch());
        output.writeInt(snapshot.captureIdentity().simulationTick());
        writeText(output, snapshot.captureIdentity().symbol());
        output.writeInt(snapshot.transactionJournalCapacity());
        output.writeLong(snapshot.transactionHighWater());
        output.writeInt(snapshot.archivedTransactions().size());
        for (CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry
                : snapshot.archivedTransactions()) {
            writeTransactionEntry(output, entry);
        }
        output.writeInt(snapshot.transactions().size());
        for (CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry
                : snapshot.transactions()) {
            writeTransactionEntry(output, entry);
        }
        output.writeInt(snapshot.runtimeTransactions().size());
        for (CareerTransactionHistoryOwnerSnapshot.RuntimeTransactionEntry entry
                : snapshot.runtimeTransactions()) {
            output.writeLong(entry.producerSequence());
            writeTransaction(output, entry.value());
        }
        output.writeInt(snapshot.attributionCapacity());
        output.writeLong(snapshot.attributionHighWater());
        output.writeInt(snapshot.archivedAttributions().size());
        for (CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry entry
                : snapshot.archivedAttributions()) {
            writeAttributionEntry(output, entry);
        }
        output.writeInt(snapshot.attributions().size());
        for (CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry entry
                : snapshot.attributions()) {
            writeAttributionEntry(output, entry);
        }
    }

    static CareerTransactionHistoryOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career transaction-history payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career transaction-history schema is unsupported");
            }
            CareerTransactionHistoryOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerTransactionHistoryOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget, false);
            int revision = input.readInt();
            CareerTransactionHistoryOwnerSnapshot.Capability capability = readEnum(input,
                    CareerTransactionHistoryOwnerSnapshot.Capability.class, budget);
            CareerTransactionHistoryOwnerSnapshot.ProductionContinuity continuity = readEnum(
                    input, CareerTransactionHistoryOwnerSnapshot.ProductionContinuity.class,
                    budget);
            CareerTransactionHistoryOwnerSnapshot.HistoryCoverage coverage = readEnum(input,
                    CareerTransactionHistoryOwnerSnapshot.HistoryCoverage.class, budget);
            CareerId careerId = readCareerId(input);
            long generation = input.readLong();
            CareerTransactionHistoryOwnerSnapshot.Origin origin = readEnum(input,
                    CareerTransactionHistoryOwnerSnapshot.Origin.class, budget);
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
            int tradingTicks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            String symbol = readText(input, budget, false);
            CareerTransactionHistoryOwnerSnapshot.CaptureIdentity identity =
                    new CareerTransactionHistoryOwnerSnapshot.CaptureIdentity(careerId,
                            generation, origin, day, phase, tradingTicks, phaseEpoch,
                            simulationTick, symbol);

            int journalCapacity = input.readInt();
            long transactionHighWater = input.readLong();
            int archivedTransactionCount = input.readInt();
            if (journalCapacity != RETAINED_ROWS || transactionHighWater < 0
                    || archivedTransactionCount < 0
                    || archivedTransactionCount > input.available() / (MIN_TRANSACTION_BYTES + 8)) {
                throw new IllegalArgumentException(
                        "Career archived transaction row count is invalid");
            }
            budget.consume(Math.multiplyExact(512L, archivedTransactionCount));
            List<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry>
                    archivedTransactions = new ArrayList<>(archivedTransactionCount);
            for (int index = 0; index < archivedTransactionCount; index++) {
                archivedTransactions.add(readTransactionEntry(input, budget));
            }
            int transactionCount = input.readInt();
            if (transactionCount < 0
                    || transactionCount > journalCapacity
                    || transactionCount > input.available() / (MIN_TRANSACTION_BYTES + 8)) {
                throw new IllegalArgumentException(
                        "Career transaction-history row count is invalid");
            }
            budget.consume(Math.multiplyExact(512L, transactionCount));
            List<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry> transactions =
                    new ArrayList<>(transactionCount);
            for (int index = 0; index < transactionCount; index++) {
                transactions.add(readTransactionEntry(input, budget));
            }

            int runtimeTransactionCount = input.readInt();
            if (runtimeTransactionCount != transactionCount
                    || runtimeTransactionCount > journalCapacity
                    || runtimeTransactionCount > input.available() / (MIN_TRANSACTION_BYTES + 8)) {
                throw new IllegalArgumentException(
                        "Career runtime transaction tail count is invalid");
            }
            budget.consume(Math.multiplyExact(512L, runtimeTransactionCount));
            List<CareerTransactionHistoryOwnerSnapshot.RuntimeTransactionEntry>
                    runtimeTransactions = new ArrayList<>(runtimeTransactionCount);
            for (int index = 0; index < runtimeTransactionCount; index++) {
                long sequence = input.readLong();
                CareerTransactionHistoryOwnerSnapshot.TransactionValue value =
                        readTransaction(input, budget);
                runtimeTransactions.add(
                        new CareerTransactionHistoryOwnerSnapshot.RuntimeTransactionEntry(
                                sequence, value));
            }

            int attributionCapacity = input.readInt();
            long attributionHighWater = input.readLong();
            int archivedAttributionCount = input.readInt();
            if (attributionCapacity != RETAINED_ROWS || attributionHighWater < 0
                    || archivedAttributionCount < 0
                    || archivedAttributionCount > input.available() / MIN_ATTRIBUTION_BYTES) {
                throw new IllegalArgumentException(
                        "Career archived attribution row count is invalid");
            }
            budget.consume(Math.multiplyExact(128L, archivedAttributionCount));
            List<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry>
                    archivedAttributions = new ArrayList<>(archivedAttributionCount);
            for (int index = 0; index < archivedAttributionCount; index++) {
                archivedAttributions.add(readAttributionEntry(input, budget));
            }
            int attributionCount = input.readInt();
            if (attributionCount < 0
                    || attributionCount > attributionCapacity
                    || attributionCount > input.available() / MIN_ATTRIBUTION_BYTES) {
                throw new IllegalArgumentException(
                        "Career transaction-attribution row count is invalid");
            }
            budget.consume(Math.multiplyExact(128L, attributionCount));
            List<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry> attributions =
                    new ArrayList<>(attributionCount);
            for (int index = 0; index < attributionCount; index++) {
                attributions.add(readAttributionEntry(input, budget));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException(
                        "Career transaction-history payload has trailing bytes");
            }
            if (ownerKind != CareerTransactionHistoryOwnerSnapshot.OwnerKind
                            .CAREER_TRANSACTION_HISTORY
                    || !CareerTransactionHistoryOwnerSnapshot.STABLE_INSTANCE_ID
                            .equals(instanceId)
                    || revision != CareerTransactionHistoryOwnerSnapshot.REVISION
                    || capability != CareerTransactionHistoryOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerTransactionHistoryOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerTransactionHistoryOwnerSnapshot.HistoryCoverage
                            .COMPLETE) {
                throw new IllegalArgumentException(
                        "Career transaction-history owner identity is unsupported");
            }
            CareerTransactionHistoryOwnerSnapshot snapshot =
                    new CareerTransactionHistoryOwnerSnapshot(identity, journalCapacity,
                            transactionHighWater, archivedTransactions, transactions,
                            runtimeTransactions,
                            attributionCapacity, attributionHighWater,
                            archivedAttributions, attributions);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career transaction-history payload is malformed", failure);
        }
    }

    static CareerTransactionHistoryOwnerSnapshot roundTrip(
            CareerTransactionHistoryOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerTransactionHistoryOwnerSnapshot left,
            CareerTransactionHistoryOwnerSnapshot right) {
        byte[] expected = encode(left);
        try {
            Objects.requireNonNull(right, "snapshot");
            requireSupportedSnapshot(right);
            ComparingOutputStream comparison = new ComparingOutputStream(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output);
            }
            return comparison.matches();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career transaction-history comparison failed", impossible);
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static void requireSupportedSnapshot(
            CareerTransactionHistoryOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerTransactionHistoryOwnerSnapshot.OwnerKind
                                .CAREER_TRANSACTION_HISTORY
                || !CareerTransactionHistoryOwnerSnapshot.STABLE_INSTANCE_ID
                        .equals(snapshot.stableInstanceId())
                || snapshot.revision() != CareerTransactionHistoryOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerTransactionHistoryOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerTransactionHistoryOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.historyCoverage()
                        != CareerTransactionHistoryOwnerSnapshot.HistoryCoverage.COMPLETE
                || snapshot.transactionJournalCapacity() != RETAINED_ROWS
                || snapshot.transactions().size() > RETAINED_ROWS
                || snapshot.runtimeTransactions().size() != snapshot.transactions().size()
                || snapshot.attributionCapacity() != RETAINED_ROWS
                || snapshot.attributions().size() > RETAINED_ROWS
                || snapshot.transactionHighWater() != snapshot.attributionHighWater()) {
            throw new IllegalArgumentException(
                    "Career transaction-history owner metadata is unsupported");
        }
    }

    private static void writeTransactionEntry(DataOutputStream output,
            CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry)
            throws IOException {
        Objects.requireNonNull(entry, "transaction history entry");
        output.writeLong(entry.producerSequence());
        writeTransaction(output, entry.value());
    }

    private static CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry
            readTransactionEntry(DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry(
                input.readLong(), readTransaction(input, budget));
    }

    private static void writeAttributionEntry(DataOutputStream output,
            CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry entry)
            throws IOException {
        Objects.requireNonNull(entry, "attribution history entry");
        output.writeLong(entry.producerSequence());
        CareerTransactionHistoryOwnerSnapshot.AttributionValue value = entry.value();
        writeNullableText(output, value.transactionId());
        writeOptionalText(output, value.buyerAgentId());
        writeOptionalText(output, value.sellerAgentId());
    }

    private static CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry
            readAttributionEntry(DataInputStream input, DecodeBudget budget) throws IOException {
        long sequence = input.readLong();
        String transactionId = readText(input, budget, true);
        Optional<String> buyer = readOptionalText(input, budget);
        Optional<String> seller = readOptionalText(input, budget);
        return new CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry(sequence,
                new CareerTransactionHistoryOwnerSnapshot.AttributionValue(
                        transactionId, buyer, seller));
    }

    private static void writeTransaction(DataOutputStream output,
            CareerTransactionHistoryOwnerSnapshot.TransactionValue value) throws IOException {
        Objects.requireNonNull(value, "transaction");
        writeText(output, value.transactionId());
        writeNullableText(output, value.buyerName());
        writeNullableText(output, value.sellerName());
        writeNullableText(output, value.restoredBuyerId());
        writeNullableText(output, value.restoredSellerId());
        writeNullableText(output, value.restoredBuyerAccountId());
        writeNullableText(output, value.restoredSellerAccountId());
        writeDouble(output, value.price());
        output.writeInt(value.volume());
        output.writeLong(value.timestamp());
        writeNullableText(output, value.matchingMode());
        output.writeBoolean(value.buyerInitiated());
        writeEnum(output, value.transactionType());
        output.writeBoolean(value.marketOrder());
        writeNullableText(output, value.initiatingTraderType());
        writeNullableText(output, value.orderType());
        writeDouble(output, value.estimatedPrice());
        writeDouble(output, value.averagePrice());
        writeDouble(output, value.slippage());
        writeDouble(output, value.slippagePercentage());
        output.writeInt(value.requestedVolume());
        output.writeInt(value.actualVolume());
        output.writeBoolean(value.fullyFilled());
        writeNullableText(output, value.failureReason());
        output.writeLong(value.executionStartTime());
        output.writeLong(value.executionEndTime());
        writeDouble(output, value.preTradePrice());
        writeDouble(output, value.postTradePrice());
        output.writeInt(value.availableDepth());
        output.writeLong(value.simulationTick());
        writeOrder(output, value.buyOrder());
        writeOrder(output, value.sellOrder());
        if (value.fills().size() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Career transaction fill count is invalid");
        }
        output.writeInt(value.fills().size());
        for (CareerTransactionHistoryOwnerSnapshot.FillValue fill : value.fills()) {
            Objects.requireNonNull(fill, "fill");
            writeDouble(output, fill.price());
            output.writeInt(fill.volume());
            writeNullableText(output, fill.counterpartyType());
            output.writeLong(fill.timestamp());
            output.writeInt(fill.orderBookDepth());
        }
    }

    private static CareerTransactionHistoryOwnerSnapshot.TransactionValue readTransaction(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String transactionId = readText(input, budget, false);
        String buyerName = readText(input, budget, true);
        String sellerName = readText(input, budget, true);
        String buyerId = readText(input, budget, true);
        String sellerId = readText(input, budget, true);
        String buyerAccountId = readText(input, budget, true);
        String sellerAccountId = readText(input, budget, true);
        double price = readDouble(input);
        int volume = input.readInt();
        long timestamp = input.readLong();
        String matchingMode = readText(input, budget, true);
        boolean buyerInitiated = readBoolean(input);
        Transaction.TransactionType transactionType = readEnum(input,
                Transaction.TransactionType.class, budget);
        boolean marketOrder = readBoolean(input);
        String initiatingTraderType = readText(input, budget, true);
        String orderType = readText(input, budget, true);
        double estimatedPrice = readDouble(input);
        double averagePrice = readDouble(input);
        double slippage = readDouble(input);
        double slippagePercentage = readDouble(input);
        int requestedVolume = input.readInt();
        int actualVolume = input.readInt();
        boolean fullyFilled = readBoolean(input);
        String failureReason = readText(input, budget, true);
        long executionStart = input.readLong();
        long executionEnd = input.readLong();
        double preTradePrice = readDouble(input);
        double postTradePrice = readDouble(input);
        int availableDepth = input.readInt();
        long simulationTick = input.readLong();
        CareerTransactionHistoryOwnerSnapshot.OrderValue buyOrder = readOrder(input, budget);
        CareerTransactionHistoryOwnerSnapshot.OrderValue sellOrder = readOrder(input, budget);
        int fillCount = input.readInt();
        if (fillCount < 0 || fillCount > input.available() / MIN_FILL_BYTES) {
            throw new IllegalArgumentException("Career transaction fill count is invalid");
        }
        budget.consume(Math.multiplyExact(96L, fillCount));
        List<CareerTransactionHistoryOwnerSnapshot.FillValue> fills =
                new ArrayList<>(fillCount);
        for (int index = 0; index < fillCount; index++) {
            fills.add(new CareerTransactionHistoryOwnerSnapshot.FillValue(
                    readDouble(input), input.readInt(), readText(input, budget, true),
                    input.readLong(), input.readInt()));
        }
        return new CareerTransactionHistoryOwnerSnapshot.TransactionValue(transactionId,
                buyerName, sellerName, buyerId, sellerId, buyerAccountId, sellerAccountId,
                price, volume, timestamp, matchingMode, buyerInitiated, transactionType,
                marketOrder, initiatingTraderType, orderType, estimatedPrice, averagePrice,
                slippage, slippagePercentage, requestedVolume, actualVolume, fullyFilled,
                failureReason, executionStart, executionEnd, preTradePrice, postTradePrice,
                availableDepth, simulationTick, buyOrder, sellOrder, fills);
    }

    private static void writeOrder(DataOutputStream output,
            CareerTransactionHistoryOwnerSnapshot.OrderValue value) throws IOException {
        Objects.requireNonNull(value, "order");
        writeText(output, value.orderId());
        writeEnum(output, value.side());
        writeEnum(output, value.orderType());
        writeDouble(output, value.price());
        output.writeInt(value.originalVolume());
        output.writeInt(value.remainingVolume());
        output.writeLong(value.timestamp());
        output.writeLong(value.sequence());
        output.writeLong(value.logicalPlacementTick());
        output.writeBoolean(value.simulation());
        writeEnum(output, value.status());
        writeText(output, value.traderType());
        writeText(output, value.traderDisplayName());
        CareerTransactionHistoryOwnerSnapshot.ParticipantReference participant =
                value.participant();
        writeText(output, participant.participantInstanceId());
        writeEnum(output, participant.role());
        output.writeInt(participant.ordinal());
        writeText(output, participant.accountInstanceId());
    }

    private static CareerTransactionHistoryOwnerSnapshot.OrderValue readOrder(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String orderId = readText(input, budget, false);
        OrderSide side = readEnum(input, OrderSide.class, budget);
        OrderType type = readEnum(input, OrderType.class, budget);
        double price = readDouble(input);
        int originalVolume = input.readInt();
        int remainingVolume = input.readInt();
        long timestamp = input.readLong();
        long sequence = input.readLong();
        long logicalPlacementTick = input.readLong();
        boolean simulation = readBoolean(input);
        OrderStatus status = readEnum(input, OrderStatus.class, budget);
        String traderType = readText(input, budget, false);
        String traderDisplayName = readText(input, budget, false);
        String participantId = readText(input, budget, false);
        CareerParticipantAccountOwnerSnapshot.ParticipantRole role = readEnum(input,
                CareerParticipantAccountOwnerSnapshot.ParticipantRole.class, budget);
        int ordinal = input.readInt();
        String accountId = readText(input, budget, false);
        CareerTransactionHistoryOwnerSnapshot.ParticipantReference participant =
                new CareerTransactionHistoryOwnerSnapshot.ParticipantReference(
                        participantId, role, ordinal, accountId);
        return new CareerTransactionHistoryOwnerSnapshot.OrderValue(orderId, side, type, price,
                originalVolume, remainingVolume, timestamp, sequence, logicalPlacementTick,
                simulation, status, traderType, traderDisplayName, participant);
    }

    private static void writeOptionalText(DataOutputStream output, Optional<String> value)
            throws IOException {
        Optional<String> checked = Objects.requireNonNull(value, "optional text");
        output.writeBoolean(checked.isPresent());
        if (checked.isPresent()) writeText(output, checked.orElseThrow());
    }

    private static Optional<String> readOptionalText(DataInputStream input, DecodeBudget budget)
            throws IOException {
        return readBoolean(input) ? Optional.of(readText(input, budget, false)) : Optional.empty();
    }

    private static void writeCareerId(DataOutputStream output, CareerId careerId)
            throws IOException {
        UUID value = Objects.requireNonNull(careerId, "careerId").value();
        output.writeLong(value.getMostSignificantBits());
        output.writeLong(value.getLeastSignificantBits());
    }

    private static CareerId readCareerId(DataInputStream input) throws IOException {
        return new CareerId(new UUID(input.readLong(), input.readLong()));
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
    }

    private static void writeEnum(DataOutputStream output, Enum<?> value) throws IOException {
        writeText(output, Objects.requireNonNull(value, "enum").name());
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget, false);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException(
                    "Career transaction-history enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        writeTextBytes(output, Objects.requireNonNull(value, "text"));
    }

    private static void writeNullableText(DataOutputStream output, String value)
            throws IOException {
        if (value == null) {
            output.writeInt(-1);
        } else {
            writeTextBytes(output, value);
        }
    }

    private static void writeTextBytes(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value));
            if (encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException(
                        "Career transaction-history text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career transaction-history text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget, boolean nullable)
            throws IOException {
        int length = input.readInt();
        if (length == -1 && nullable) return null;
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career transaction-history text length is invalid");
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
                    "Career transaction-history text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException(
                    "Career transaction-history boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career transaction-history decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() {
            super(16 * 1024);
        }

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
                        "Career transaction-history payload exceeds limit");
            }
        }
    }

    private static final class ComparingOutputStream extends java.io.OutputStream {
        private final byte[] expected;
        private long count;
        private boolean equal = true;

        private ComparingOutputStream(byte[] expected) {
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
                throw new IllegalArgumentException(
                        "Career transaction-history payload exceeds limit");
            }
        }
    }
}
