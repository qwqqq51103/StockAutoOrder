package StockMainAction.model;

import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.account.AccountMutationResult;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.List;
import java.util.Objects;

/** Detached E3B account owner state, not a complete Career continuation or player query. */
public final class CareerParticipantAccountOwnerSnapshot {
    static final String PRODUCER_KIND = "CAREER_PARTICIPANT_ACCOUNT_LEDGER";
    static final String PRODUCER_INSTANCE = "CAREER_ROSTER";
    static final int REVISION = 3;
    static final int PARTICIPANT_COUNT_V1 = 37;

    public enum CapabilityState { PRESENT }

    /** Revision 1 order follows the model's fixed Career constructor roster. */
    public enum ParticipantRole {
        MAIN_FORCE("MAIN_FORCE", 1),
        PLAYER("PLAYER", 1),
        MARKET_MAKER("MARKET_MAKER", 5),
        RETAIL_INVESTOR("RETAIL_INVESTOR", 15),
        INSTITUTIONAL_FOREIGN("INSTITUTIONAL:FOREIGN", 2),
        INSTITUTIONAL_INVESTMENT_TRUST("INSTITUTIONAL:INVESTMENT_TRUST", 2),
        INSTITUTIONAL_DEALER("INSTITUTIONAL:DEALER", 3),
        NOISE_TRADER("NOISE_TRADER", 8);

        private final String prefix;
        private final int count;

        ParticipantRole(String prefix, int count) {
            this.prefix = prefix;
            this.count = count;
        }

        int count() { return count; }

        String participantId(int ordinal) {
            if (ordinal < 1 || ordinal > count) {
                throw new IllegalArgumentException("Career participant ordinal is out of range");
            }
            return prefix + ":" + ordinal;
        }
    }

    /** Exact bounded ledger data for one stable constructor slot. */
    public record ParticipantAccount(
            String participantInstanceId,
            String accountInstanceId,
            ParticipantRole role,
            int constructorOrdinal,
            AccountSnapshot accountState,
            long auditSequenceHighWater,
            long archivedAuditHighWater,
            List<AccountMutationResult> archivedAuditEntries,
            long retainedAuditStartSequence,
            int retainedAuditCount,
            boolean auditTailTruncated,
            List<AccountMutationResult> auditEntries,
            List<AccountLedger.CareerTradeAuditLink> careerTradeAuditLinks) {
        public ParticipantAccount(String participantInstanceId, String accountInstanceId,
                ParticipantRole role, int constructorOrdinal, AccountSnapshot accountState,
                long auditSequenceHighWater, long archivedAuditHighWater,
                List<AccountMutationResult> archivedAuditEntries,
                long retainedAuditStartSequence, int retainedAuditCount,
                boolean auditTailTruncated, List<AccountMutationResult> auditEntries) {
            this(participantInstanceId, accountInstanceId, role, constructorOrdinal, accountState,
                    auditSequenceHighWater, archivedAuditHighWater, archivedAuditEntries,
                    retainedAuditStartSequence, retainedAuditCount, auditTailTruncated,
                    auditEntries, List.of());
        }

        public ParticipantAccount {
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(accountState, "accountState");
            String expectedParticipantId = role.participantId(constructorOrdinal);
            if (!expectedParticipantId.equals(participantInstanceId)
                    || !("ACCOUNT:" + expectedParticipantId).equals(accountInstanceId)) {
                throw new IllegalArgumentException("Career participant/account identity is invalid");
            }
            archivedAuditEntries = List.copyOf(Objects.requireNonNull(
                    archivedAuditEntries, "archivedAuditEntries"));
            auditEntries = List.copyOf(Objects.requireNonNull(auditEntries, "auditEntries"));
            careerTradeAuditLinks = List.copyOf(Objects.requireNonNull(
                    careerTradeAuditLinks, "careerTradeAuditLinks"));
            if (auditSequenceHighWater < 0
                    || archivedAuditHighWater != archivedAuditEntries.size()
                    || retainedAuditCount != auditEntries.size()
                    || retainedAuditCount > 1_000
                    || (auditSequenceHighWater == 0
                            && (!archivedAuditEntries.isEmpty() || !auditEntries.isEmpty()
                            || retainedAuditStartSequence != 0 || auditTailTruncated))
                    || (auditSequenceHighWater > 0 && auditEntries.isEmpty())
                    || (!auditEntries.isEmpty() && (retainedAuditStartSequence <= 0
                            || retainedAuditStartSequence != auditEntries.get(0).sequence()
                            || retainedAuditStartSequence != archivedAuditHighWater + 1
                            || auditTailTruncated != (retainedAuditStartSequence > 1)))) {
                throw new IllegalArgumentException("Career retained audit metadata is invalid");
            }
            validateAccountState(accountState);
            long previousSequence = 0;
            AccountSnapshot previousAfter = null;
            for (AccountMutationResult entry : archivedAuditEntries) {
                if (entry.operation() == null || entry.before() == null || entry.after() == null
                        || entry.sequence() != Math.incrementExact(previousSequence)
                        || (previousAfter != null && !previousAfter.equals(entry.before()))) {
                    throw new IllegalArgumentException("Career archived audit chain is invalid");
                }
                validateAccountState(entry.before());
                validateAccountState(entry.after());
                previousSequence = entry.sequence();
                previousAfter = entry.after();
            }
            for (AccountMutationResult entry : auditEntries) {
                if (entry.operation() == null || entry.before() == null || entry.after() == null
                        || entry.sequence() != Math.incrementExact(previousSequence)
                        || (previousAfter != null && !previousAfter.equals(entry.before()))) {
                    throw new IllegalArgumentException("Career retained audit chain is invalid");
                }
                validateAccountState(entry.before());
                validateAccountState(entry.after());
                previousSequence = entry.sequence();
                previousAfter = entry.after();
            }
            if (previousSequence != auditSequenceHighWater
                    || (auditSequenceHighWater > 0 && !accountState.equals(previousAfter))) {
                throw new IllegalArgumentException("Career retained audit tail differs from its state");
            }
            AccountLedger.validateCareerTradeAuditLinks(auditSequenceHighWater,
                    archivedAuditEntries, auditEntries, careerTradeAuditLinks);
        }

        static ParticipantAccount from(ParticipantRole role, int ordinal,
                AccountLedger.CareerOwnerState ledger) {
            Objects.requireNonNull(ledger, "ledger");
            List<AccountMutationResult> archived = ledger.archivedAuditEntries();
            List<AccountMutationResult> entries = ledger.auditEntries();
            long start = entries.isEmpty() ? 0 : entries.get(0).sequence();
            String participantId = role.participantId(ordinal);
            return new ParticipantAccount(participantId, "ACCOUNT:" + participantId,
                    role, ordinal, ledger.accountState(), ledger.auditSequenceHighWater(),
                    archived.size(), archived, start, entries.size(), start > 1, entries,
                    ledger.careerTradeAuditLinks());
        }
    }

    private final CareerId careerId;
    private final long generation;
    private final int day;
    private final CareerTradingPhase phase;
    private final int tradingTicksCompleted;
    private final long phaseEpoch;
    private final int simulationTick;
    private final List<ParticipantAccount> participantAccounts;

    CareerParticipantAccountOwnerSnapshot(
            GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity,
            List<ParticipantAccount> participantAccounts) {
        Objects.requireNonNull(identity, "identity");
        this.participantAccounts = List.copyOf(
                Objects.requireNonNull(participantAccounts, "participantAccounts"));
        if (this.participantAccounts.size() != PARTICIPANT_COUNT_V1) {
            throw new IllegalStateException("Career participant account manifest size is invalid");
        }
        int index = 0;
        for (ParticipantRole role : ParticipantRole.values()) {
            for (int ordinal = 1; ordinal <= role.count(); ordinal++) {
                ParticipantAccount entry = this.participantAccounts.get(index++);
                if (entry.role() != role || entry.constructorOrdinal() != ordinal) {
                    throw new IllegalStateException("Career participant account manifest is invalid");
                }
            }
        }
        this.careerId = identity.careerId();
        this.generation = identity.generation();
        this.day = identity.day();
        this.phase = identity.phase();
        this.tradingTicksCompleted = identity.tradingTicksCompleted();
        this.phaseEpoch = identity.phaseEpoch();
        this.simulationTick = identity.simulationTick();
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return PRODUCER_KIND; }
    public String producerInstance() { return PRODUCER_INSTANCE; }
    public int revision() { return REVISION; }
    public CapabilityState capability() { return CapabilityState.PRESENT; }
    public long generation() { return generation; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int tradingTicksCompleted() { return tradingTicksCompleted; }
    public long phaseEpoch() { return phaseEpoch; }
    public int simulationTick() { return simulationTick; }
    public List<ParticipantAccount> participantAccounts() { return participantAccounts; }

    private static void validateAccountState(AccountSnapshot state) {
        if (state.availableCashCents() < 0 || state.frozenCashCents() < 0
                || state.availableStocks() < 0 || state.frozenStocks() < 0) {
            throw new IllegalArgumentException("Career account state is invalid");
        }
    }
}
