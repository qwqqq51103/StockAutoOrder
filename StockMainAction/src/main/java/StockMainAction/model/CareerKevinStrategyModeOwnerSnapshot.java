package StockMainAction.model;

import StockMainAction.model.agent.KevinGoalStrategyMode;
import java.util.Objects;

/** Detached revisioned copy of Kevin's Career execution-mode owner values. */
public final class CareerKevinStrategyModeOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String ACTOR_ID = "actor.kevin";
    public static final String PARTICIPANT_INSTANCE_ID = "RETAIL_INVESTOR:4";

    public enum OwnerKind { CAREER_KEVIN_STRATEGY_MODE }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }

    private final CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity captureIdentity;
    private final KevinGoalStrategyMode modelStrategyMode;
    private final boolean modelMigrationEnabled;
    private final KevinGoalStrategyMode coordinatorStrategyMode;

    CareerKevinStrategyModeOwnerSnapshot(
            CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity captureIdentity,
            KevinGoalStrategyMode modelStrategyMode, boolean modelMigrationEnabled,
            KevinGoalStrategyMode coordinatorStrategyMode) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.modelStrategyMode = Objects.requireNonNull(modelStrategyMode, "modelStrategyMode");
        this.modelMigrationEnabled = modelMigrationEnabled;
        this.coordinatorStrategyMode = Objects.requireNonNull(
                coordinatorStrategyMode, "coordinatorStrategyMode");
    }

    public CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity captureIdentity() {
        return captureIdentity;
    }

    public OwnerKind ownerKind() { return OwnerKind.CAREER_KEVIN_STRATEGY_MODE; }
    public String stableInstanceId() { return STABLE_INSTANCE_ID; }
    public int revision() { return REVISION; }
    public Capability capability() { return Capability.PRESENT; }
    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }
    public StateCoverage stateCoverage() { return StateCoverage.INCOMPLETE; }
    public String actorId() { return ACTOR_ID; }
    public String participantInstanceId() { return PARTICIPANT_INSTANCE_ID; }
    public KevinGoalStrategyMode modelStrategyMode() { return modelStrategyMode; }
    public boolean modelMigrationEnabled() { return modelMigrationEnabled; }
    public KevinGoalStrategyMode coordinatorStrategyMode() { return coordinatorStrategyMode; }
}
