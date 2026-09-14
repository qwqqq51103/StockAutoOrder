package StockMainAction.model;

import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.NamedAgentRuntime;
import java.util.Objects;
import java.util.function.Supplier;

/** Candidate runtime wrapper for the Yongsheng institutional actor. */
public final class YongshengRuntime {
    private final InstitutionalTraderAI actor;
    private final InstitutionalTacticalPolicyAdapter tacticalAdapter;
    private final InstitutionalGoalPolicyAdapter goalAdapter;
    private final InstitutionalRiskPolicyAdapter riskAdapter;
    private final InstitutionalRuntimeSupport support;
    private final InstitutionalRuntime delegate;

    public YongshengRuntime(AgentIdentity identity, String symbol, InstitutionalTraderAI actor) {
        Objects.requireNonNull(identity, "identity");
        this.actor = Objects.requireNonNull(actor, "actor");
        tacticalAdapter = new InstitutionalTacticalPolicyAdapter(actor);
        goalAdapter = new InstitutionalGoalPolicyAdapter(tacticalAdapter);
        riskAdapter = new InstitutionalRiskPolicyAdapter(tacticalAdapter);
        support = new InstitutionalRuntimeSupport(
                identity.agentId(), actor.legacyCadence(), "Yongsheng");
        delegate = new InstitutionalRuntime(
                identity, symbol, actor, tacticalAdapter, goalAdapter, riskAdapter, support);
    }

    public NamedAgentRuntime.DecisionCycle tick(InstitutionalRuntimeInput input) {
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

    public InstitutionalTacticalPolicyAdapter tacticalAdapter() {
        return tacticalAdapter;
    }

    public InstitutionalGoalPolicyAdapter goalAdapter() {
        return goalAdapter;
    }

    public InstitutionalRiskPolicyAdapter riskAdapter() {
        return riskAdapter;
    }

    public InstitutionalExecutionStrategy executionStrategy() {
        return delegate.executionStrategy();
    }

    public InstitutionalRuntimeSupport support() {
        return support;
    }

    public NamedAgentRuntime runtime() {
        return delegate.runtime();
    }
}
