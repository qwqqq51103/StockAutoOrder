package StockMainAction.model;

import StockMainAction.model.core.StockSnapshot;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Objects;

/** Detached revisioned owner copy of the current Career stock quote state. */
public final class CareerStockQuoteOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_STOCK_QUOTE }

    public enum Capability { PRESENT }

    public enum ProductionContinuity { UNKNOWN_UNPROVEN }

    public enum HistoryCoverage { INCOMPLETE }

    /** Root/model stamp for the exact quiescent capture cut. */
    public record CaptureIdentity(CareerId careerId, long generation, int day,
            CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            long simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || phaseEpoch < 0 || simulationTick < 0 || symbol.isEmpty()) {
                throw new IllegalArgumentException("Career Stock quote identity is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_STOCK_QUOTE;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final HistoryCoverage historyCoverage = HistoryCoverage.INCOMPLETE;
    private final StockSnapshot stockSnapshot;
    private final int lastTradeVolume;

    CareerStockQuoteOwnerSnapshot(CaptureIdentity captureIdentity,
            StockSnapshot stockSnapshot, int lastTradeVolume) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.stockSnapshot = Objects.requireNonNull(stockSnapshot, "stockSnapshot");
        this.lastTradeVolume = lastTradeVolume;
        if (!captureIdentity.symbol().equals(stockSnapshot.name())) {
            throw new IllegalArgumentException("Career Stock name does not match quote identity");
        }
        if (!Double.isFinite(stockSnapshot.price()) || stockSnapshot.price() <= 0.0
                || !Double.isFinite(stockSnapshot.previousPrice())
                || stockSnapshot.previousPrice() <= 0.0
                || stockSnapshot.volume() < 0 || lastTradeVolume < 0) {
            throw new IllegalArgumentException("Career Stock quote state is invalid");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public HistoryCoverage historyCoverage() { return historyCoverage; }
    public StockSnapshot stockSnapshot() { return stockSnapshot; }
    public int lastTradeVolume() { return lastTradeVolume; }
}
