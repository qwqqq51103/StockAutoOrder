package StockMainAction.model.agent.policy;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.CooldownCommitMode;
import StockMainAction.model.agent.AgentRuntimeContext;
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

    public KevinTacticalPolicyAdapter(BotStrategy source) {
        this(source, new LegacyBotDecisionTacticalAdapter());
    }

    public KevinTacticalPolicyAdapter(
            BotStrategy source,
            LegacyBotDecisionTacticalAdapter tacticalAdapter) {
        this.source = Objects.requireNonNull(source, "source");
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
    }

    @Override
    public synchronized TacticalAssessment assess(
            AgentRuntimeContext context, RetailRuntimeExtension extension) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(extension, "extension");
        BotDecision decision = source.decide(
                context.marketSnapshot(), extension.aggressiveOpportunity());
        lastDecision = decision;
        lastDecisionTick = context.tick();
        return tacticalAdapter.assess(decision, context.tick());
    }

    /** Returns the exact source decision already evaluated for one tick. */
    public synchronized BotDecision decisionFor(int tick) {
        return lastDecisionTick == tick ? lastDecision : null;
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
