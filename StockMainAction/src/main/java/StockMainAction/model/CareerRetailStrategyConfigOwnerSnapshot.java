package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Objects;

/** Detached revisioned model configuration for the trusted Career retail family. */
public final class CareerRetailStrategyConfigOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_RETAIL_CONFIG }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }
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
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0
                    || simulationTick < 0 || symbol.isBlank()) {
                throw new IllegalArgumentException("Career retail config capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** All fields are copied as scalars; no live config or record reference is retained. */
    public record ActivityState(double signalScale, int maxCooldownTicks,
            int recoveryTicks, int orderLifetimeTicks, double largeOrderProbability,
            double largeBuyMin, double largeBuyMax) { }

    /** Raw current fields of StockMarketModel.RetailStrategyConfig. */
    public record ConfigState(String modelName, double riskPerTrade,
            double opportunityEventsPerMinute, double randomTradeProb,
            double spreadLimitRatio, double rsiBuy, double rsiSell,
            double trendEntry, double macdHistEntry, int minTradeWaitTicks,
            int lossCooldownPerLoss, ActivityState activity) {
        public ConfigState {
            modelName = Objects.requireNonNull(modelName, "modelName");
            Objects.requireNonNull(activity, "activity");
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_RETAIL_CONFIG;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final ConfigState configState;

    CareerRetailStrategyConfigOwnerSnapshot(CaptureIdentity captureIdentity,
            ConfigState configState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.configState = Objects.requireNonNull(configState, "configState");
    }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING, AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid || phase == CareerTradingPhase.CLOSE_PENDING) {
            throw new IllegalArgumentException(
                    "Career retail config phase/tick state is not capturable");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public ConfigState configState() { return configState; }
}
