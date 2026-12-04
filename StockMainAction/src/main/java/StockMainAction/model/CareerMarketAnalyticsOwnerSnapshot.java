package StockMainAction.model;

import StockMainAction.controller.TechnicalIndicatorsCalculator;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.TechnicalIndicatorSampleFacts;
import StockMainAction.model.strategy.CandlePatternTracker;
import java.util.Objects;

/** Detached bounded owner copy of Career market-analysis state. */
public final class CareerMarketAnalyticsOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_MODEL_MARKET_ANALYTICS }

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
                throw new IllegalArgumentException("Career market analytics identity is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_MODEL_MARKET_ANALYTICS;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final HistoryCoverage historyCoverage = HistoryCoverage.INCOMPLETE;
    private final MarketAnalyzer.State marketAnalyzerState;
    private final TechnicalIndicatorsCalculator.State technicalIndicatorsState;
    private final TechnicalIndicatorSampleFacts macdHistogramSample;
    private final TechnicalIndicatorSampleFacts kSample;
    private final double lastMacdHist;
    private final double lastK;
    private final CandlePatternTracker.State candlePatternState;

    CareerMarketAnalyticsOwnerSnapshot(CaptureIdentity captureIdentity,
            MarketAnalyzer.State marketAnalyzerState,
            TechnicalIndicatorsCalculator.State technicalIndicatorsState,
            TechnicalIndicatorSampleFacts macdHistogramSample,
            TechnicalIndicatorSampleFacts kSample, double lastMacdHist, double lastK,
            CandlePatternTracker.State candlePatternState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.marketAnalyzerState = Objects.requireNonNull(marketAnalyzerState,
                "marketAnalyzerState");
        this.technicalIndicatorsState = Objects.requireNonNull(technicalIndicatorsState,
                "technicalIndicatorsState");
        this.macdHistogramSample = Objects.requireNonNull(macdHistogramSample,
                "macdHistogramSample");
        this.kSample = Objects.requireNonNull(kSample, "kSample");
        this.lastMacdHist = lastMacdHist;
        this.lastK = lastK;
        this.candlePatternState = Objects.requireNonNull(candlePatternState,
                "candlePatternState");
        requireCurrentOrUnavailable(macdHistogramSample, captureIdentity.simulationTick(),
                "macdHistogramSample");
        requireCurrentOrUnavailable(kSample, captureIdentity.simulationTick(), "kSample");
    }

    private static void requireCurrentOrUnavailable(TechnicalIndicatorSampleFacts sample,
            long captureTick, String fieldName) {
        if (sample.availability() == FactAvailability.AVAILABLE
                && sample.sourceTick().orElseThrow() != captureTick) {
            throw new IllegalArgumentException(fieldName + " is stale for the capture tick");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public HistoryCoverage historyCoverage() { return historyCoverage; }
    public MarketAnalyzer.State marketAnalyzerState() { return marketAnalyzerState; }
    public TechnicalIndicatorsCalculator.State technicalIndicatorsState() {
        return technicalIndicatorsState;
    }
    public TechnicalIndicatorSampleFacts macdHistogramSample() { return macdHistogramSample; }
    public TechnicalIndicatorSampleFacts kSample() { return kSample; }
    public double lastMacdHist() { return lastMacdHist; }
    public double lastK() { return lastK; }
    public CandlePatternTracker.State candlePatternState() { return candlePatternState; }
}
