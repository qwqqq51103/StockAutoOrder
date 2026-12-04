package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;

/** Detached install-after prefix of the trusted Career OrderBook activity producer. */
public final class CareerOrderBookPublicActivityHistorySnapshot {
    public static final int REVISION = 1;

    public enum Coverage { POST_INSTALL_PREFIX }
    public enum FailureState { COMPLETE }

    public record ActivityRecord(PublicMarketActivityEvent event,
            CareerPublicActivityLifecycleStamp lifecycleStamp) {
        public ActivityRecord {
            Objects.requireNonNull(event, "event");
            Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
            if (event.logicalTick() != lifecycleStamp.simulationTick()) {
                throw new IllegalArgumentException(
                        "Career activity event and lifecycle stamp ticks differ");
            }
        }
    }

    private final CareerId careerId;
    private final long generation;
    private final int installDay;
    private final CareerTradingPhase installPhase;
    private final int installTradingTicksCompleted;
    private final long installPhaseEpoch;
    private final int installSimulationTick;
    private final long baselineSourceSequence;
    private final int day;
    private final CareerTradingPhase phase;
    private final int tradingTicksCompleted;
    private final long phaseEpoch;
    private final int simulationTick;
    private final long sourceHighWater;
    private final long ownerHighWater;
    private final int pendingEventCount;
    private final List<ActivityRecord> activities;

    CareerOrderBookPublicActivityHistorySnapshot(
            CareerId careerId, long generation,
            int installDay, CareerTradingPhase installPhase,
            int installTradingTicksCompleted, long installPhaseEpoch,
            int installSimulationTick, long baselineSourceSequence,
            int day, CareerTradingPhase phase, int tradingTicksCompleted,
            long phaseEpoch, int simulationTick, long sourceHighWater,
            long ownerHighWater, int pendingEventCount, List<ActivityRecord> activities) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.installPhase = Objects.requireNonNull(installPhase, "installPhase");
        this.phase = Objects.requireNonNull(phase, "phase");
        this.activities = List.copyOf(Objects.requireNonNull(activities, "activities"));
        if (generation <= 0 || installDay <= 0 || installTradingTicksCompleted < 0
                || installTradingTicksCompleted > 1_200 || installPhaseEpoch < 0
                || installSimulationTick < 0 || baselineSourceSequence < 0 || day <= 0
                || tradingTicksCompleted < 0 || tradingTicksCompleted > 1_200
                || phaseEpoch < 0 || simulationTick < 0 || sourceHighWater < 0
                || ownerHighWater < baselineSourceSequence || sourceHighWater != ownerHighWater
                || pendingEventCount != 0) {
            throw new IllegalArgumentException("Career activity history identity is invalid");
        }
        long expectedSequence = baselineSourceSequence;
        long previousTick = installSimulationTick;
        long previousEpoch = installPhaseEpoch;
        int previousDay = installDay;
        for (ActivityRecord activity : this.activities) {
            Objects.requireNonNull(activity, "activity");
            PublicMarketActivityEvent event = activity.event();
            CareerPublicActivityLifecycleStamp stamp = activity.lifecycleStamp();
            expectedSequence = Math.addExact(expectedSequence, 1L);
            if (event.sequence() != expectedSequence || event.logicalTick() < previousTick
                    || event.logicalTick() > simulationTick || stamp.day() < previousDay
                    || stamp.day() > day || stamp.phaseEpoch() < previousEpoch
                    || stamp.phaseEpoch() > phaseEpoch
                    || stamp.simulationTick() > simulationTick) {
                throw new IllegalArgumentException("Career activity history prefix is inconsistent");
            }
            previousTick = event.logicalTick();
            previousEpoch = stamp.phaseEpoch();
            previousDay = stamp.day();
        }
        if (expectedSequence != ownerHighWater) {
            throw new IllegalArgumentException("Career activity history high-water is inconsistent");
        }
        this.generation = generation;
        this.installDay = installDay;
        this.installTradingTicksCompleted = installTradingTicksCompleted;
        this.installPhaseEpoch = installPhaseEpoch;
        this.installSimulationTick = installSimulationTick;
        this.baselineSourceSequence = baselineSourceSequence;
        this.day = day;
        this.tradingTicksCompleted = tradingTicksCompleted;
        this.phaseEpoch = phaseEpoch;
        this.simulationTick = simulationTick;
        this.sourceHighWater = sourceHighWater;
        this.ownerHighWater = ownerHighWater;
        this.pendingEventCount = pendingEventCount;
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return "CAREER_PUBLIC_MARKET_ACTIVITY"; }
    public String producerInstance() { return "ORDER_BOOK:PRIMARY"; }
    public int revision() { return REVISION; }
    public Coverage coverage() { return Coverage.POST_INSTALL_PREFIX; }
    public FailureState failureState() { return FailureState.COMPLETE; }
    public int pendingEventCount() { return pendingEventCount; }
    public long generation() { return generation; }
    public int installDay() { return installDay; }
    public CareerTradingPhase installPhase() { return installPhase; }
    public int installTradingTicksCompleted() { return installTradingTicksCompleted; }
    public long installPhaseEpoch() { return installPhaseEpoch; }
    public int installSimulationTick() { return installSimulationTick; }
    public long baselineSourceSequence() { return baselineSourceSequence; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int tradingTicksCompleted() { return tradingTicksCompleted; }
    public long phaseEpoch() { return phaseEpoch; }
    public int simulationTick() { return simulationTick; }
    public long sourceHighWater() { return sourceHighWater; }
    public long ownerHighWater() { return ownerHighWater; }
    public List<ActivityRecord> activities() { return activities; }
    public List<PublicMarketActivityEvent> events() {
        return activities.stream().map(ActivityRecord::event).toList();
    }
}
