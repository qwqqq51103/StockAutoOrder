package StockMainAction.model.agent.policy;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.CooldownCommitMode;
import StockMainAction.model.KevinNewsObservation;
import StockMainAction.model.CareerKevinCadenceSupportOwnerSnapshot;
import StockMainAction.model.RestoreMutationGuard;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.RetailRuntimeExtension;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/** Normalizes the legacy Kevin BotStrategy into TacticalAssessment once per tick. */
public final class KevinTacticalPolicyAdapter implements RetailTacticalPolicy {
    private final BotStrategy source;
    private final LegacyBotDecisionTacticalAdapter tacticalAdapter;
    private BotDecision lastDecision;
    private int lastDecisionTick = -1;
    private KevinNewsObservation newsObservation;
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();

    public KevinTacticalPolicyAdapter(BotStrategy source) {
        this(source, new LegacyBotDecisionTacticalAdapter());
    }

    public KevinTacticalPolicyAdapter(
            BotStrategy source,
            LegacyBotDecisionTacticalAdapter tacticalAdapter) {
        this.source = Objects.requireNonNull(source, "source");
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
    }

    public void bindCareerOwnerRestoreMutationGuard(Runnable ownerGuard) {
        restoreMutationGuard.bind(ownerGuard);
    }

    @Override
    public synchronized TacticalAssessment assess(
            AgentRuntimeContext context, RetailRuntimeExtension extension) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(extension, "extension");
        BotDecision decision = source.decide(
                context.marketSnapshot(), extension.aggressiveOpportunity());
        if (decision != null && newsObservation != null
                && newsObservation.tick() == context.tick()
                && !newsObservation.deliveredNews().isEmpty()) {
            decision = KevinNewsInterpretation.apply(
                    decision, newsObservation.deliveredNews(), context.tick());
        }
        lastDecision = decision;
        lastDecisionTick = context.tick();
        return tacticalAdapter.assess(decision, context.tick());
    }

    /** Returns the exact source decision already evaluated for one tick. */
    public synchronized BotDecision decisionFor(int tick) {
        return lastDecisionTick == tick ? lastDecision : null;
    }

    /** Installs only Kevin's already-delivered observation for one decision tick. */
    public synchronized void configureNewsObservation(KevinNewsObservation observation) {
        newsObservation = Objects.requireNonNull(observation, "observation");
    }

    /** Fixed-purpose detached cache copy for the trusted Career Kevin owner. */
    public synchronized CareerKevinCadenceSupportOwnerSnapshot.TacticalState
            captureCareerKevinTacticalStateFromCoordinator(
                    KevinGoalCoordinator.CareerKevinTacticalCapturePermit permit) {
        Objects.requireNonNull(permit, "permit");
        try {
            permit.consumeFor(this);
            if (newsObservation != null) {
                throw new IllegalStateException(
                        "Career Kevin tactical capture requires News observation to be null");
            }
            BotDecision decision = lastDecision;
            CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState detached = decision == null
                    ? null : new CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState(
                            decision.action(), decision.orderType(), decision.quantityRatio(),
                            decision.priceOffsetTicks(), decision.confidence(), decision.reason(),
                            decision.riskDisposition());
            return new CareerKevinCadenceSupportOwnerSnapshot.TacticalState(
                    detached, lastDecisionTick);
        } finally {
            permit.revoke();
        }
    }

    /** Rehydrates Kevin's detached tactical cache while the owner model is RESTORING. */
    public synchronized void restoreCareerOwnerState(
            CareerKevinCadenceSupportOwnerSnapshot.TacticalState restored) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restored, "restored");
        if (newsObservation != null) {
            throw new IllegalStateException(
                    "Career Kevin tactical restore requires News observation to be null");
        }
        CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState decision =
                restored.lastDecision();
        lastDecision = decision == null ? null : new BotDecision(decision.action(),
                decision.orderType(), decision.quantityRatio(), decision.priceOffsetTicks(),
                decision.confidence(), decision.reason(), decision.riskDisposition());
        lastDecisionTick = restored.lastDecisionTick();
        CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState actualDecision =
                lastDecision == null ? null
                        : new CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState(
                                lastDecision.action(), lastDecision.orderType(),
                                lastDecision.quantityRatio(), lastDecision.priceOffsetTicks(),
                                lastDecision.confidence(), lastDecision.reason(),
                                lastDecision.riskDisposition());
        if (!new CareerKevinCadenceSupportOwnerSnapshot.TacticalState(
                actualDecision, lastDecisionTick).equals(restored)) {
            throw new IllegalStateException(
                    "Career Kevin tactical cache detached readback failed");
        }
    }

    @Override
    public void configureExternalExecutionOutcomeOwnership(boolean externalOwnership) {
        source.configureCooldownCommitMode(externalOwnership
                ? CooldownCommitMode.EXTERNAL_EXECUTION_OUTCOME
                : CooldownCommitMode.LEGACY_SOURCE_DECISION);
    }

    @Override
    public int suggestedTradeCooldownTicks() {
        return source.suggestedTradeCooldownTicks();
    }

    @Override
    public int committedCooldownUntilTick() {
        return source.committedCooldownUntilTick();
    }

    @Override
    public boolean canTakeOpportunity(StockMainAction.model.bot.MarketSnapshot snapshot) {
        return source.canTakeOpportunity(snapshot);
    }

    public BotStrategy source() {
        return source;
    }
}
