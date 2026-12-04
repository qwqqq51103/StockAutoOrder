package StockMainAction.model;

import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.account.AccountMutationResult;
import StockMainAction.model.account.AccountOperation;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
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
import java.util.UUID;

/** Explicit bounded binary schema for the fixed 37-participant account owner. */
final class CareerParticipantAccountOwnerBinaryCodec {
    private static final int MAGIC = 0x43504131; // CPA1
    private static final int SCHEMA_REVISION = 3;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 128;
    private static final int MIN_AUDIT_ENTRY_BYTES = 60;
    private static final int MIN_TRADE_LINK_BYTES = 23;

    private CareerParticipantAccountOwnerBinaryCodec() { }

    static byte[] encode(CareerParticipantAccountOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career account encode failed", impossible);
        }
    }

    private static void writeSnapshot(CareerParticipantAccountOwnerSnapshot snapshot,
            DataOutputStream output) throws IOException {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        writeText(output, snapshot.producerKind());
        writeText(output, snapshot.producerInstance());
        output.writeInt(snapshot.revision());
        writeText(output, snapshot.capability().name());
        writeCareerId(output, snapshot.careerId());
        output.writeLong(snapshot.generation());
        output.writeInt(snapshot.day());
        writeText(output, snapshot.phase().name());
        output.writeInt(snapshot.tradingTicksCompleted());
        output.writeLong(snapshot.phaseEpoch());
        output.writeInt(snapshot.simulationTick());
        output.writeInt(snapshot.participantAccounts().size());
        for (CareerParticipantAccountOwnerSnapshot.ParticipantAccount account
                : snapshot.participantAccounts()) {
            validateAuditRows(account.archivedAuditEntries(), account.auditEntries());
            writeText(output, account.participantInstanceId());
            writeText(output, account.accountInstanceId());
            writeText(output, account.role().name());
            output.writeInt(account.constructorOrdinal());
            writeAccountState(output, account.accountState());
            output.writeLong(account.auditSequenceHighWater());
            output.writeLong(account.archivedAuditHighWater());
            output.writeInt(account.archivedAuditEntries().size());
            for (AccountMutationResult entry : account.archivedAuditEntries()) {
                writeAuditEntry(output, entry);
            }
            output.writeLong(account.retainedAuditStartSequence());
            output.writeInt(account.retainedAuditCount());
            output.writeBoolean(account.auditTailTruncated());
            output.writeInt(account.auditEntries().size());
            for (AccountMutationResult entry : account.auditEntries()) {
                writeAuditEntry(output, entry);
            }
            output.writeInt(account.careerTradeAuditLinks().size());
            for (AccountLedger.CareerTradeAuditLink link : account.careerTradeAuditLinks()) {
                output.writeLong(link.auditSequence());
                output.writeLong(link.transactionJournalSequence());
                writeText(output, link.side().name());
            }
        }
    }

    static CareerParticipantAccountOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career account payload length is invalid");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career account schema is unsupported");
            }
            String producerKind = readText(input);
            String producerInstance = readText(input);
            int ownerRevision = input.readInt();
            CareerParticipantAccountOwnerSnapshot.CapabilityState capability = readEnum(input,
                    CareerParticipantAccountOwnerSnapshot.CapabilityState.class);
            CareerId careerId = readCareerId(input);
            long generation = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class);
            int tradingTicksCompleted = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            int participantCount = input.readInt();
            if (participantCount != CareerParticipantAccountOwnerSnapshot.PARTICIPANT_COUNT_V1) {
                throw new IllegalArgumentException("Career account participant count is invalid");
            }
            GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity =
                    new GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit
                            .CaptureIdentity(careerId, generation, day, phase,
                                    tradingTicksCompleted, phaseEpoch, simulationTick);
            List<CareerParticipantAccountOwnerSnapshot.ParticipantAccount> accounts =
                    new ArrayList<>(participantCount);
            for (int participantIndex = 0; participantIndex < participantCount;
                    participantIndex++) {
                String participantId = readText(input);
                String accountId = readText(input);
                CareerParticipantAccountOwnerSnapshot.ParticipantRole role = readEnum(input,
                        CareerParticipantAccountOwnerSnapshot.ParticipantRole.class);
                int constructorOrdinal = input.readInt();
                AccountSnapshot accountState = readAccountState(input);
                long auditSequenceHighWater = input.readLong();
                long archivedAuditHighWater = input.readLong();
                int archivedAuditCount = input.readInt();
                if (archivedAuditCount < 0 || archivedAuditCount > input.available()
                        / MIN_AUDIT_ENTRY_BYTES
                        || archivedAuditHighWater != archivedAuditCount) {
                    throw new IllegalArgumentException(
                            "Career account archive count is invalid");
                }
                List<AccountMutationResult> archivedAuditEntries =
                        new ArrayList<>(archivedAuditCount);
                for (int auditIndex = 0; auditIndex < archivedAuditCount; auditIndex++) {
                    archivedAuditEntries.add(readAuditEntry(input));
                }
                long retainedAuditStartSequence = input.readLong();
                int retainedAuditCount = input.readInt();
                boolean auditTailTruncated = readBoolean(input);
                int auditEntryCount = input.readInt();
                if (retainedAuditCount < 0 || retainedAuditCount > 1_000
                        || auditEntryCount != retainedAuditCount
                        || auditEntryCount > input.available() / MIN_AUDIT_ENTRY_BYTES) {
                    throw new IllegalArgumentException(
                            "Career account retained audit count is invalid");
                }
                List<AccountMutationResult> auditEntries = new ArrayList<>(auditEntryCount);
                for (int auditIndex = 0; auditIndex < auditEntryCount; auditIndex++) {
                    auditEntries.add(readAuditEntry(input));
                }
                int tradeLinkCount = input.readInt();
                if (tradeLinkCount < 0
                        || tradeLinkCount > input.available() / MIN_TRADE_LINK_BYTES) {
                    throw new IllegalArgumentException(
                            "Career trade audit link count is invalid");
                }
                List<AccountLedger.CareerTradeAuditLink> tradeLinks =
                        new ArrayList<>(tradeLinkCount);
                for (int linkIndex = 0; linkIndex < tradeLinkCount; linkIndex++) {
                    long auditSequence = input.readLong();
                    long transactionJournalSequence = input.readLong();
                    AccountLedger.CareerTradeSide side = readEnum(input,
                            AccountLedger.CareerTradeSide.class);
                    tradeLinks.add(new AccountLedger.CareerTradeAuditLink(
                            auditSequence, transactionJournalSequence, side));
                }
                validateAuditRows(archivedAuditEntries, auditEntries);
                accounts.add(new CareerParticipantAccountOwnerSnapshot.ParticipantAccount(
                        participantId, accountId, role, constructorOrdinal, accountState,
                        auditSequenceHighWater, archivedAuditHighWater, archivedAuditEntries,
                        retainedAuditStartSequence,
                        retainedAuditCount, auditTailTruncated, auditEntries, tradeLinks));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career account payload has trailing bytes");
            }
            if (!CareerParticipantAccountOwnerSnapshot.PRODUCER_KIND.equals(producerKind)
                    || !CareerParticipantAccountOwnerSnapshot.PRODUCER_INSTANCE
                            .equals(producerInstance)
                    || ownerRevision != CareerParticipantAccountOwnerSnapshot.REVISION
                    || capability != CareerParticipantAccountOwnerSnapshot.CapabilityState.PRESENT) {
                throw new IllegalArgumentException("Career account owner identity is unsupported");
            }
            CareerParticipantAccountOwnerSnapshot snapshot =
                    new CareerParticipantAccountOwnerSnapshot(identity, accounts);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career account payload is malformed", failure);
        }
    }

    static CareerParticipantAccountOwnerSnapshot roundTrip(
            CareerParticipantAccountOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerParticipantAccountOwnerSnapshot left,
            CareerParticipantAccountOwnerSnapshot right) {
        byte[] expected = encode(left);
        try {
            Objects.requireNonNull(right, "right");
            ComparingOutput comparison = new ComparingOutput(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output);
            } catch (IOException impossible) {
                throw new IllegalStateException(
                        "in-memory Career account comparison failed", impossible);
            }
            return comparison.matches();
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static void requireSupportedSnapshot(
            CareerParticipantAccountOwnerSnapshot snapshot) {
        if (!CareerParticipantAccountOwnerSnapshot.PRODUCER_KIND.equals(snapshot.producerKind())
                || !CareerParticipantAccountOwnerSnapshot.PRODUCER_INSTANCE
                        .equals(snapshot.producerInstance())
                || snapshot.revision() != CareerParticipantAccountOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerParticipantAccountOwnerSnapshot.CapabilityState.PRESENT
                || snapshot.participantAccounts().size()
                        != CareerParticipantAccountOwnerSnapshot.PARTICIPANT_COUNT_V1) {
            throw new IllegalArgumentException("Career account owner identity is unsupported");
        }
    }

    private static void writeAccountState(DataOutputStream output, AccountSnapshot state)
            throws IOException {
        Objects.requireNonNull(state, "state");
        output.writeLong(state.availableCashCents());
        output.writeLong(state.frozenCashCents());
        output.writeInt(state.availableStocks());
        output.writeInt(state.frozenStocks());
    }

    private static void writeAuditEntry(DataOutputStream output, AccountMutationResult entry)
            throws IOException {
        output.writeLong(entry.sequence());
        writeText(output, entry.operation().name());
        output.writeBoolean(entry.success());
        writeFailureReason(output, entry.failureReason());
        writeAccountState(output, entry.before());
        writeAccountState(output, entry.after());
    }

    private static AccountMutationResult readAuditEntry(DataInputStream input)
            throws IOException {
        long sequence = input.readLong();
        AccountOperation operation = readEnum(input, AccountOperation.class);
        boolean success = readBoolean(input);
        String failureReason = readFailureReason(input);
        AccountSnapshot before = readAccountState(input);
        AccountSnapshot after = readAccountState(input);
        return new AccountMutationResult(sequence, operation, success,
                failureReason, before, after);
    }

    /** Validates account semantics across the archive/tail boundary as one producer sequence. */
    private static void validateAuditRows(List<AccountMutationResult> archived,
            List<AccountMutationResult> retained) {
        List<AccountMutationResult> rows = new ArrayList<>(archived.size() + retained.size());
        rows.addAll(archived);
        rows.addAll(retained);
        for (int index = 0; index < rows.size(); index++) {
            AccountMutationResult row = rows.get(index);
            if (index + 1 < rows.size()
                    && isValidSelfTradePair(row, rows.get(index + 1))) {
                index++;
                continue;
            }
            requireMutationSemantics(row.operation(), row.success(), row.failureReason(),
                    row.before(), row.after());
        }
    }

    /**
     * A self-trade is one atomic ledger settlement represented by the existing BUY row and
     * following zero-delta SELL row. Validate the paired net transition without inventing
     * intermediate account states; the concatenated archive and tail preserve the pair.
     */
    private static boolean isValidSelfTradePair(AccountMutationResult buyer,
            AccountMutationResult seller) {
        if (buyer == null || seller == null || !buyer.success() || !seller.success()
                || buyer.failureReason() != null || seller.failureReason() != null
                || buyer.sequence() == Long.MAX_VALUE
                || seller.sequence() != buyer.sequence() + 1L
                || buyer.after() == null || !buyer.after().equals(seller.before())
                || !seller.before().equals(seller.after())) {
            return false;
        }
        AccountSnapshot before = buyer.before();
        AccountSnapshot after = seller.after();
        boolean validBuy = switch (buyer.operation()) {
            case SETTLE_LIMIT_BUY -> before.frozenCashCents() > after.frozenCashCents()
                    && after.availableCashCents() > before.availableCashCents()
                    && after.availableCashCents() - before.availableCashCents()
                            == before.frozenCashCents() - after.frozenCashCents();
            case SETTLE_MARKET_BUY -> before.availableCashCents() == after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents();
            default -> false;
        };
        boolean validSell = switch (seller.operation()) {
            case SETTLE_LIMIT_SELL -> after.availableStocks() > before.availableStocks()
                    && before.frozenStocks() > after.frozenStocks()
                    && after.availableStocks() - before.availableStocks()
                            == before.frozenStocks() - after.frozenStocks();
            case SETTLE_MARKET_SELL -> before.availableStocks() == after.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            default -> false;
        };
        boolean cashConserved = before.availableCashCents() - after.availableCashCents()
                == after.frozenCashCents() - before.frozenCashCents();
        boolean stocksConserved = (long) before.availableStocks() - after.availableStocks()
                == (long) after.frozenStocks() - before.frozenStocks();
        return validBuy && validSell && cashConserved && stocksConserved;
    }

    private static AccountSnapshot readAccountState(DataInputStream input) throws IOException {
        return new AccountSnapshot(input.readLong(), input.readLong(),
                input.readInt(), input.readInt());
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

    private static void writeFailureReason(DataOutputStream output, String reason)
            throws IOException {
        if (reason == null) {
            output.writeByte(0);
        } else if (reason.equals("insufficient available funds")) {
            output.writeByte(1);
        } else if (reason.equals("insufficient available stocks")) {
            output.writeByte(2);
        } else if (reason.equals("insufficient frozen funds")) {
            output.writeByte(3);
        } else if (reason.equals("insufficient frozen stocks")) {
            output.writeByte(4);
        } else if (reason.equals("execution amount exceeds reservation")) {
            output.writeByte(5);
        } else {
            throw new IllegalArgumentException(
                    "Career account failure reason is outside the revision-1 source vocabulary");
        }
    }

    private static String readFailureReason(DataInputStream input) throws IOException {
        return switch (input.readUnsignedByte()) {
            case 0 -> null;
            case 1 -> "insufficient available funds";
            case 2 -> "insufficient available stocks";
            case 3 -> "insufficient frozen funds";
            case 4 -> "insufficient frozen stocks";
            case 5 -> "execution amount exceeds reservation";
            default -> throw new IllegalArgumentException(
                    "Career account failure reason code is unsupported");
        };
    }

    private static void requireMutationSemantics(AccountOperation operation, boolean success,
            String failureReason, AccountSnapshot before, AccountSnapshot after) {
        if (operation == null || before == null || after == null
                || success != (failureReason == null)) {
            throw new IllegalArgumentException(
                    "Career account mutation success/failure metadata is inconsistent");
        }
        if (success) {
            if (!successDeltaMatches(operation, before, after)) {
                throw new IllegalArgumentException(
                        "Career account successful mutation semantics are inconsistent");
            }
            return;
        }
        boolean reasonMatchesOperation = switch (operation) {
            case RESERVE_FUNDS, SUBTRACT_FUNDS ->
                    "insufficient available funds".equals(failureReason);
            case RESERVE_STOCKS, SUBTRACT_STOCKS ->
                    "insufficient available stocks".equals(failureReason);
            case RELEASE_FUNDS, CONSUME_FROZEN_FUNDS ->
                    "insufficient frozen funds".equals(failureReason);
            case RELEASE_STOCKS, CONSUME_FROZEN_STOCKS, SETTLE_LIMIT_SELL ->
                    "insufficient frozen stocks".equals(failureReason);
            case SETTLE_LIMIT_BUY ->
                    "execution amount exceeds reservation".equals(failureReason)
                            || "insufficient frozen funds".equals(failureReason);
            case SETTLE_MARKET_BUY -> "insufficient available funds".equals(failureReason);
            case SETTLE_MARKET_SELL ->
                    "insufficient available stocks".equals(failureReason);
            case ADD_FUNDS, ADD_STOCKS -> false;
        };
        if (!reasonMatchesOperation || !before.equals(after)) {
            throw new IllegalArgumentException(
                    "Career account failed mutation semantics are inconsistent");
        }
    }

    private static boolean successDeltaMatches(AccountOperation operation,
            AccountSnapshot before, AccountSnapshot after) {
        return switch (operation) {
            case RESERVE_FUNDS -> before.availableCashCents() > after.availableCashCents()
                    && after.frozenCashCents() > before.frozenCashCents()
                    && before.availableCashCents() - after.availableCashCents()
                            == after.frozenCashCents() - before.frozenCashCents()
                    && before.availableStocks() == after.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            case RESERVE_STOCKS -> before.availableStocks() > after.availableStocks()
                    && after.frozenStocks() > before.frozenStocks()
                    && before.availableStocks() - after.availableStocks()
                            == after.frozenStocks() - before.frozenStocks()
                    && before.availableCashCents() == after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents();
            case RELEASE_FUNDS -> after.availableCashCents() > before.availableCashCents()
                    && before.frozenCashCents() > after.frozenCashCents()
                    && after.availableCashCents() - before.availableCashCents()
                            == before.frozenCashCents() - after.frozenCashCents()
                    && before.availableStocks() == after.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            case RELEASE_STOCKS -> after.availableStocks() > before.availableStocks()
                    && before.frozenStocks() > after.frozenStocks()
                    && after.availableStocks() - before.availableStocks()
                            == before.frozenStocks() - after.frozenStocks()
                    && before.availableCashCents() == after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents();
            case SETTLE_LIMIT_BUY -> before.frozenCashCents() > after.frozenCashCents()
                    && after.availableCashCents() >= before.availableCashCents()
                    && after.availableCashCents() - before.availableCashCents()
                            < before.frozenCashCents() - after.frozenCashCents()
                    && after.availableStocks() > before.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            case SETTLE_LIMIT_SELL -> after.availableCashCents() > before.availableCashCents()
                    && before.frozenStocks() > after.frozenStocks()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.availableStocks() == after.availableStocks();
            case SETTLE_MARKET_BUY -> before.availableCashCents() > after.availableCashCents()
                    && after.availableStocks() > before.availableStocks()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.frozenStocks() == after.frozenStocks();
            case SETTLE_MARKET_SELL -> after.availableCashCents() > before.availableCashCents()
                    && before.availableStocks() > after.availableStocks()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.frozenStocks() == after.frozenStocks();
            case CONSUME_FROZEN_FUNDS -> before.frozenCashCents() > after.frozenCashCents()
                    && before.availableCashCents() == after.availableCashCents()
                    && before.availableStocks() == after.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            case CONSUME_FROZEN_STOCKS -> before.frozenStocks() > after.frozenStocks()
                    && before.availableCashCents() == after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.availableStocks() == after.availableStocks();
            case ADD_FUNDS -> after.availableCashCents() > before.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.availableStocks() == after.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            case SUBTRACT_FUNDS -> before.availableCashCents() > after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.availableStocks() == after.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            case ADD_STOCKS -> after.availableStocks() > before.availableStocks()
                    && before.availableCashCents() == after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.frozenStocks() == after.frozenStocks();
            case SUBTRACT_STOCKS -> before.availableStocks() > after.availableStocks()
                    && before.availableCashCents() == after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents()
                    && before.frozenStocks() == after.frozenStocks();
        };
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career account text field exceeds limit");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career account text length is invalid");
        }
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career account text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career account boolean is malformed");
        return value == 1;
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType)
            throws IOException {
        String value = readText(input);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career account enum is unsupported", unknown);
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
                throw new IllegalArgumentException("Career account payload exceeds limit");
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
            if (count >= expected.length || expected[(int) count] != (byte) value) equal = false;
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

        private void requireCapacity(int addition) {
            if (addition < 0 || count + (long) addition > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career account payload exceeds limit");
            }
        }
    }
}
