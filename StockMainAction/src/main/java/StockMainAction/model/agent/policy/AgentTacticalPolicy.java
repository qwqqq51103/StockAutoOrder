package StockMainAction.model.agent.policy;

import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.strategy.TacticalAssessment;

/**
 * Canonical tactical boundary for a named actor.
 *
 * <p>Legacy BotDecision objects must be normalized inside the implementation
 * adapter.  The runtime consumes only TacticalAssessment.</p>
 */
@FunctionalInterface
public interface AgentTacticalPolicy {
    TacticalAssessment assess(StockMainAction.model.agent.AgentRuntimeContext context);

    /** Optional Kevin cadence hook; generic actors may keep the no-op default. */
    default void configureExternalExecutionOutcomeOwnership(boolean externalOwnership) { }

    /** Optional cadence hint; zero means that the runtime fallback is used. */
    default int suggestedTradeCooldownTicks() { return 0; }

    /** Optional read-only source cooldown evidence for diagnostics. */
    default int committedCooldownUntilTick() { return 0; }

    /** Source strategy eligibility remains outside the canonical assessment. */
    default boolean canTakeOpportunity(MarketSnapshot snapshot) { return false; }
}
