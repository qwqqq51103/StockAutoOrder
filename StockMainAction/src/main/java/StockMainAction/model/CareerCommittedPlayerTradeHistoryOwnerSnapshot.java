package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;

/** Detached revision-1 copy of the trusted Career player's committed-trade owner. */
public final class CareerCommittedPlayerTradeHistoryOwnerSnapshot {
    public static final int REVISION = 2;
    public static final String PRODUCER_KIND = "PLAYER_COMMITTED_TRADE";
    public static final String PRODUCER_INSTANCE = "PLAYER_PRIMARY";

    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum ContinuationCoverage { INCOMPLETE }
    public enum OwnerCoverage { COMPLETE, INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0
                    || symbol.isBlank() || phase == CareerTradingPhase.CLOSE_PENDING) {
                throw new IllegalArgumentException("Career player-trade capture identity is invalid");
            }
        }
    }

    public record Entry(long producerSequence, long transactionJournalSequence,
            String transactionId, String symbol,
            boolean playerBuyer, boolean playerSeller, double price, int quantity,
            long timestampMillis, long simulationTick) {
        public Entry {
            transactionId = requireNonBlank(transactionId, "transactionId");
            symbol = requireNonBlank(symbol, "symbol");
            if (producerSequence <= 0 || transactionJournalSequence <= 0
                    || !playerBuyer && !playerSeller
                    || !Double.isFinite(price) || price <= 0.0 || quantity <= 0
                    || simulationTick < 0) {
                throw new IllegalArgumentException("Career player-trade entry is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final ContinuationCoverage continuationCoverage = ContinuationCoverage.INCOMPLETE;
    private final String producerKind;
    private final String producerInstance;
    private final long coverageStartTick;
    private final long lastSequence;
    private final OwnerCoverage ownerCoverage;
    private final List<Entry> entries;

    CareerCommittedPlayerTradeHistoryOwnerSnapshot(CaptureIdentity captureIdentity,
            CareerCommittedPlayerTradeHistoryOwner.Snapshot source) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        Objects.requireNonNull(source, "source");
        if (source.revision() != REVISION
                || !PRODUCER_KIND.equals(source.producerKind())
                || !PRODUCER_INSTANCE.equals(source.producerInstance())) {
            throw new IllegalArgumentException("Career player-trade owner revision is unsupported");
        }
        if (!captureIdentity.careerId().equals(source.careerId())
                || source.coverageStartTick() < 0 || source.lastSequence() < 0) {
            throw new IllegalArgumentException("Career player-trade owner identity is mismatched");
        }
        this.producerKind = source.producerKind();
        this.producerInstance = source.producerInstance();
        this.coverageStartTick = source.coverageStartTick();
        this.lastSequence = source.lastSequence();
        this.ownerCoverage = source.coverageStatus() ==
                CareerCommittedPlayerTradeHistoryOwner.CoverageStatus.COMPLETE
                ? OwnerCoverage.COMPLETE : OwnerCoverage.INCOMPLETE;
        this.entries = source.entries().stream()
                .map(entry -> new Entry(entry.producerSequence(),
                        entry.transactionJournalSequence(), entry.transactionId(),
                        entry.symbol(), entry.playerBuyer(), entry.playerSeller(), entry.price(),
                        entry.quantity(), entry.timestampMillis(), entry.simulationTick()))
                .toList();
        if (this.entries.size() != lastSequence) {
            throw new IllegalArgumentException("Career player-trade owner sequence is incomplete");
        }
    }

    static CareerCommittedPlayerTradeHistoryOwnerSnapshot fromDecodedState(
            CaptureIdentity captureIdentity, String producerKind, String producerInstance,
            long coverageStartTick, long lastSequence, OwnerCoverage ownerCoverage,
            List<Entry> entries) {
        return new CareerCommittedPlayerTradeHistoryOwnerSnapshot(captureIdentity,
                producerKind, producerInstance, coverageStartTick, lastSequence,
                ownerCoverage, entries);
    }

    private CareerCommittedPlayerTradeHistoryOwnerSnapshot(CaptureIdentity captureIdentity,
            String producerKind, String producerInstance, long coverageStartTick,
            long lastSequence, OwnerCoverage ownerCoverage, List<Entry> entries) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.producerKind = Objects.requireNonNull(producerKind, "producerKind");
        this.producerInstance = Objects.requireNonNull(producerInstance, "producerInstance");
        this.ownerCoverage = Objects.requireNonNull(ownerCoverage, "ownerCoverage");
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        if (!PRODUCER_KIND.equals(producerKind) || !PRODUCER_INSTANCE.equals(producerInstance)
                || coverageStartTick < 0 || lastSequence < 0
                || lastSequence != this.entries.size()) {
            throw new IllegalArgumentException("Career player-trade decoded owner is invalid");
        }
        this.coverageStartTick = coverageStartTick;
        this.lastSequence = lastSequence;
        long expectedSequence = 1L;
        long previousJournalSequence = 0L;
        for (Entry entry : this.entries) {
            if (entry == null || entry.producerSequence() != expectedSequence
                    || !captureIdentity.symbol().equals(entry.symbol())
                    || entry.simulationTick() > captureIdentity.simulationTick()
                    || entry.transactionJournalSequence() <= previousJournalSequence) {
                throw new IllegalArgumentException(
                        "Career player-trade decoded history is not continuous");
            }
            expectedSequence = Math.incrementExact(expectedSequence);
            previousJournalSequence = entry.transactionJournalSequence();
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public ContinuationCoverage continuationCoverage() { return continuationCoverage; }
    public String producerKind() { return producerKind; }
    public String producerInstance() { return producerInstance; }
    public int revision() { return REVISION; }
    public long coverageStartTick() { return coverageStartTick; }
    public long lastSequence() { return lastSequence; }
    public OwnerCoverage ownerCoverage() { return ownerCoverage; }
    public List<Entry> entries() { return entries; }

    private static String requireNonBlank(String value, String field) {
        String raw = Objects.requireNonNull(value, field);
        if (raw.isBlank()) throw new IllegalArgumentException(field + " is blank");
        return raw;
    }
}
