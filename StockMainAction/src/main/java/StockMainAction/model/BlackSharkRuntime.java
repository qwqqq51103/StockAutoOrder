package StockMainAction.model;

import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.NamedAgentRuntime;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Compatibility wrapper for Black Shark. Runtime orchestration is delegated
 * to the shared InstitutionalRuntime so the frozen candidate path and the
 * Yongsheng path use the same execution/settlement boundary.
 */
public final class BlackSharkRuntime {
    private final InstitutionalTraderAI actor;
    private final BlackSharkTacticalPolicyAdapter tacticalAdapter;
    private final BlackSharkGoalPolicyAdapter goalAdapter;
    private final BlackSharkRiskPolicyAdapter riskAdapter;
    private final InstitutionalExecutionStrategy executionStrategy;
    private final BlackSharkRuntimeSupport support;
    private final InstitutionalRuntime delegate;

    public BlackSharkRuntime(AgentIdentity identity, String symbol, InstitutionalTraderAI actor) {
        Objects.requireNonNull(identity, "identity");
        this.actor = Objects.requireNonNull(actor, "actor");
        tacticalAdapter = new BlackSharkTacticalPolicyAdapter(actor);
        goalAdapter = new BlackSharkGoalPolicyAdapter(tacticalAdapter);
        riskAdapter = new BlackSharkRiskPolicyAdapter(tacticalAdapter);
        executionStrategy = new InstitutionalExecutionStrategy(tacticalAdapter);
        support = new BlackSharkRuntimeSupport(
                identity.agentId(), actor.legacyCadence());
        delegate = new InstitutionalRuntime(
                identity, symbol, actor, tacticalAdapter, goalAdapter, riskAdapter, support);
    }

    public NamedAgentRuntime.DecisionCycle tick(InstitutionalRuntimeInput input) {
        Objects.requireNonNull(input, "input");
        return delegate.tick(input);
    }

    public NamedAgentRuntime.DecisionCycle tick(
            Supplier<InstitutionalRuntimeInput> inputSupplier) {
        return delegate.tick(inputSupplier);
    }

    public void onAfterSettlement(
            StockMainAction.model.account.AccountSnapshot account,
            double price,
            int tick,
            InstitutionalOpenOrderSnapshot openOrders) {
        delegate.onAfterSettlement(account, price, tick, openOrders);
    }

    public InstitutionalTraderAI actor() {
        return actor;
    }

    public BlackSharkTacticalPolicyAdapter tacticalAdapter() {
        return tacticalAdapter;
    }

    public BlackSharkGoalPolicyAdapter goalAdapter() {
        return goalAdapter;
    }

    public BlackSharkRiskPolicyAdapter riskAdapter() {
        return riskAdapter;
    }

    public InstitutionalExecutionStrategy executionStrategy() {
        return executionStrategy;
    }

    public BlackSharkRuntimeSupport support() {
        return support;
    }

    public NamedAgentRuntime runtime() {
        return delegate.runtime();
    }
}
