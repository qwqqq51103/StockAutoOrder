package StockMainAction.model;

import StockMainAction.model.game.CareerCloseResult;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.model.game.CareerTradingPhase;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;

/** Detached revisioned owner copy of trusted Career identity and trading-day state. */
public final class CareerIdentityDayOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_IDENTITY_DAY }

    public enum Capability { PRESENT }

    public enum ProductionContinuity { UNKNOWN_UNPROVEN }

    public enum HistoryCoverage { INCOMPLETE }

    public enum Origin { TRUSTED_FACTORY }

    public enum CloseResultKind { NO_CLOSE_RESULT, COMPLETED }

    /** Identity and logical-time stamp for one trusted quiescent cut. */
    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0) {
                throw new IllegalArgumentException("Career identity/day stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Scheduler intent is data only; scheduler/future/thread handles are never captured. */
    public record RootPacingState(boolean running, boolean resumeAfterCareerPause) { }

    /** Explicitly distinguishes an absent close result from a completed result. */
    public record CloseResultState(CloseResultKind kind, CareerCloseResult result) {
        public CloseResultState {
            Objects.requireNonNull(kind, "kind");
            if (kind == CloseResultKind.NO_CLOSE_RESULT && result != null) {
                throw new IllegalArgumentException("no-close state cannot contain a result");
            }
            if (kind == CloseResultKind.COMPLETED
                    && (result == null || result.status() != CareerCloseStatus.COMPLETED
                            || result.summary() == null)) {
                throw new IllegalArgumentException("completed close state requires its summary");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_IDENTITY_DAY;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final HistoryCoverage historyCoverage = HistoryCoverage.INCOMPLETE;
    private final Instant logicalClockEpoch;
    private final String logicalClockZoneId;
    private final boolean tradingDayHadTrade;
    private final double tradingDayLastTradePrice;
    private final double previousCloseReferencePrice;
    private final long nextAdmissionReceiptId;
    private final CareerSimulationSpeed simulationSpeed;
    private final CloseResultState closeResultState;
    private final RootPacingState rootPacingState;

    CareerIdentityDayOwnerSnapshot(CaptureIdentity captureIdentity,
            Instant logicalClockEpoch, String logicalClockZoneId,
            boolean tradingDayHadTrade, double tradingDayLastTradePrice,
            double previousCloseReferencePrice, long nextAdmissionReceiptId,
            CareerSimulationSpeed simulationSpeed, CloseResultState closeResultState,
            RootPacingState rootPacingState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.logicalClockEpoch = Objects.requireNonNull(logicalClockEpoch, "logicalClockEpoch");
        this.logicalClockZoneId = Objects.requireNonNull(logicalClockZoneId,
                "logicalClockZoneId");
        if (logicalClockZoneId.isBlank()) {
            throw new IllegalArgumentException("logical clock zone id is blank");
        }
        ZoneId.of(logicalClockZoneId);
        this.tradingDayHadTrade = tradingDayHadTrade;
        this.tradingDayLastTradePrice = tradingDayLastTradePrice;
        this.previousCloseReferencePrice = previousCloseReferencePrice;
        this.nextAdmissionReceiptId = nextAdmissionReceiptId;
        this.simulationSpeed = Objects.requireNonNull(simulationSpeed, "simulationSpeed");
        this.closeResultState = Objects.requireNonNull(closeResultState, "closeResultState");
        this.rootPacingState = Objects.requireNonNull(rootPacingState, "rootPacingState");
        if (!Double.isFinite(tradingDayLastTradePrice) || tradingDayLastTradePrice <= 0.0
                || !Double.isFinite(previousCloseReferencePrice)
                || previousCloseReferencePrice <= 0.0 || nextAdmissionReceiptId < 0) {
            throw new IllegalArgumentException("Career identity/day owner state is invalid");
        }
        if (simulationSpeed.isPaused() && rootPacingState.running()
                || !simulationSpeed.isPaused() && rootPacingState.resumeAfterCareerPause()) {
            throw new IllegalArgumentException("Career root pacing state is inconsistent");
        }
        validateCloseResultState(captureIdentity, closeResultState);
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
            throw new IllegalArgumentException("Career phase/tick state is not capturable");
        }
    }

    private static void validateCloseResultState(CaptureIdentity identity,
            CloseResultState closeState) {
        if (closeState.kind() == CloseResultKind.NO_CLOSE_RESULT && identity.day() != 1) {
            throw new IllegalArgumentException(
                    "Career day after day 1 requires the previous completed close result");
        }
        if (identity.phase() == CareerTradingPhase.AFTER_MARKET) {
            if (closeState.kind() != CloseResultKind.COMPLETED
                    || closeState.result().day() != identity.day()) {
                throw new IllegalArgumentException(
                        "after-market state requires the current day's completed close");
            }
            return;
        }
        if (closeState.kind() == CloseResultKind.COMPLETED) {
            if (identity.day() <= 1 || closeState.result().day() != identity.day() - 1) {
                throw new IllegalArgumentException(
                        "open trading-day state has an inconsistent completed close result");
            }
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public HistoryCoverage historyCoverage() { return historyCoverage; }
    public Instant logicalClockEpoch() { return logicalClockEpoch; }
    public String logicalClockZoneId() { return logicalClockZoneId; }
    public boolean tradingDayHadTrade() { return tradingDayHadTrade; }
    public double tradingDayLastTradePrice() { return tradingDayLastTradePrice; }
    public double previousCloseReferencePrice() { return previousCloseReferencePrice; }
    public long nextAdmissionReceiptId() { return nextAdmissionReceiptId; }
    public CareerSimulationSpeed simulationSpeed() { return simulationSpeed; }
    public CloseResultState closeResultState() { return closeResultState; }
    public RootPacingState rootPacingState() { return rootPacingState; }
}
