package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.NamedAgentSettlementObserver;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.AgentRiskPolicy;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Shared institutional runtime composition root. It orchestrates policy
 * evaluation and delegates actual submission to the existing Trader gateway.
 */
public final class InstitutionalRuntime {
    private final InstitutionalTraderAI actor;
    private final InstitutionalTacticalPolicyAdapter tacticalAdapter;
    private final InstitutionalExecutionStrategy executionStrategy;
    private final InstitutionalRuntimeSupport support;
    private final NamedAgentRuntime runtime;

    public InstitutionalRuntime(
            AgentIdentity identity,
            String symbol,
            InstitutionalTraderAI actor,
            InstitutionalTacticalPolicyAdapter tacticalAdapter,
            AgentGoalPolicy goalPolicy,
            AgentRiskPolicy riskPolicy,
            InstitutionalRuntimeSupport support) {
        Objects.requireNonNull(identity, "identity");
        this.actor = Objects.requireNonNull(actor, "actor");
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
        this.executionStrategy = new InstitutionalExecutionStrategy(tacticalAdapter);
        this.support = Objects.requireNonNull(support, "support");
        this.runtime = new NamedAgentRuntime(
                identity, symbol, goalPolicy, tacticalAdapter, riskPolicy,
                null, null, executionStrategy, support);
    }

    public synchronized NamedAgentRuntime.DecisionCycle tick(InstitutionalRuntimeInput input) {
        Objects.requireNonNull(input, "input");
        return tick(() -> input);
    }

    public synchronized NamedAgentRuntime.DecisionCycle tick(
            Supplier<InstitutionalRuntimeInput> inputSupplier) {
        Objects.requireNonNull(inputSupplier, "inputSupplier");
        actor.beginRuntimeCycle();
        InstitutionalRuntimeInput[] selectedInput = new InstitutionalRuntimeInput[1];
        NamedAgentRuntime.DecisionCycle cycle = runtime.prepareInstitutional(() -> {
            InstitutionalRuntimeInput input = Objects.requireNonNull(
                    inputSupplier.get(), "inputSupplier returned null");
            selectedInput[0] = input;
            return input;
        }, true);
        InstitutionalRuntimeInput input = Objects.requireNonNull(
                selectedInput[0], "institutional runtime did not receive an input");
        InstitutionalDecision decision = tacticalAdapter.decisionFor(input.tick());
        if (decision == null) return cycle;

        for (OrderIntent intent : cycle.proposal().intents()) {
            StrategyExecutionResult result = actor.executeIntent(actor.orderBook(), intent);
            actor.recordIntentExecution(intent, result);
            runtime.recordInstitutionalIntentExecution(intent, result, input.tick());
        }
        // Preserve the legacy status/cooldown commit point after the execution
        // attempt; this is required for exact candidate parity.
        actor.applyDecisionOutcome(decision);
        return cycle;
    }

    public synchronized void onAfterSettlement(
            AccountSnapshot account,
            double price,
            int tick,
            InstitutionalOpenOrderSnapshot openOrders) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(openOrders, "openOrders");
        NamedAgentSettlementObserver.observe(
                runtime, account, price, tick,
                openOrders.allOrders().stream()
                        .map(InstitutionalOpenOrderSnapshot.OwnedOrder::id).toList());
        runtime.recordGoalEndState(tick);
    }

    public InstitutionalTraderAI actor() {
        return actor;
    }

    public InstitutionalTacticalPolicyAdapter tacticalAdapter() {
        return tacticalAdapter;
    }

    public InstitutionalExecutionStrategy executionStrategy() {
        return executionStrategy;
    }

    public InstitutionalRuntimeSupport support() {
        return support;
    }

    public NamedAgentRuntime runtime() {
        return runtime;
    }
}
