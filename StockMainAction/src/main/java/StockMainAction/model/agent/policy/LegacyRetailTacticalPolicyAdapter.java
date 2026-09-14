package StockMainAction.model.agent.policy;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.CooldownCommitMode;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.RetailRuntimeExtension;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/**
 * Family-neutral adapter for an existing Retail BotStrategy source.
 *
 * <p>The adapter is intentionally actor-agnostic. It owns only the one-tick
 * source decision cache needed to let {@code NamedAgentRuntime} consume the
 * normalized tactical result without evaluating a stateful legacy source a
 * second time.</p>
 */
public final class LegacyRetailTacticalPolicyAdapter implements RetailTacticalPolicy {
    private final BotStrategy source;
    private final LegacyBotDecisionTacticalAdapter tacticalAdapter;
    private BotDecision lastDecision;
    private TacticalAssessment lastAssessment;
    private int lastDecisionTick = -1;
    private long sourceEvaluationCount;
    private long duplicateSourceEvaluationCount;

    public LegacyRetailTacticalPolicyAdapter(BotStrategy source) {
        this(source, new LegacyBotDecisionTacticalAdapter());
    }

    public LegacyRetailTacticalPolicyAdapter(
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
        if (lastDecisionTick == context.tick() && lastAssessment != null) {
            return lastAssessment;
        }
        return evaluateSource(context.marketSnapshot(), extension.aggressiveOpportunity());
    }

    /** Evaluates the stateful source once before the existing Retail gate. */
    public synchronized TacticalAssessment evaluateSource(
            MarketSnapshot snapshot, boolean aggressiveOpportunity) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (lastDecisionTick == snapshot.tick() && lastAssessment != null) {
            duplicateSourceEvaluationCount++;
            return lastAssessment;
        }
        BotDecision decision = source.decide(snapshot, aggressiveOpportunity);
        lastDecision = decision;
        lastDecisionTick = snapshot.tick();
        lastAssessment = tacticalAdapter.assess(decision, snapshot.tick());
        sourceEvaluationCount++;
        return lastAssessment;
    }

    /** Returns the exact source decision evaluated for the requested tick. */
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
    public boolean canTakeOpportunity(MarketSnapshot snapshot) {
        return source.canTakeOpportunity(snapshot);
    }

    public BotStrategy source() {
        return source;
    }

    public synchronized long sourceEvaluationCount() {
        return sourceEvaluationCount;
    }

    public synchronized long duplicateSourceEvaluationCount() {
        return duplicateSourceEvaluationCount;
    }
}
