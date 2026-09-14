package StockMainAction.model;

import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.policy.AgentTacticalPolicy;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalBias;
import java.util.Objects;

/**
 * Family-level adapter from the existing institutional decision source to the
 * canonical tactical assessment. It is actor-agnostic; the owner supplies the
 * type profile, event role and actor-owned random stream.
 */
public class InstitutionalTacticalPolicyAdapter implements AgentTacticalPolicy {
    private final InstitutionalTraderAI owner;
    private InstitutionalDecision lastDecision;
    private int lastDecisionTick = -1;

    public InstitutionalTacticalPolicyAdapter(InstitutionalTraderAI owner) {
        this.owner = Objects.requireNonNull(owner, "owner");
    }

    protected final InstitutionalTraderAI owner() {
        return owner;
    }

    @Override
    public synchronized TacticalAssessment assess(AgentRuntimeContext context) {
        Objects.requireNonNull(context, "context");
        InstitutionalDecision decision = owner.assessDecision(
                context.marketSnapshot(), context.publicEventEffect());
        lastDecision = decision;
        lastDecisionTick = context.tick();
        return adapt(decision, context.tick());
    }

    public synchronized InstitutionalDecision decisionFor(int tick) {
        return lastDecisionTick == tick ? lastDecision : null;
    }

    public static TacticalAssessment adapt(InstitutionalDecision decision, int observedTick) {
        Objects.requireNonNull(decision, "decision");
        TacticalBias bias = decision.bullish()
                ? TacticalBias.BULLISH
                : decision.bearish() ? TacticalBias.BEARISH : TacticalBias.NEUTRAL;
        return new TacticalAssessment(
                bias,
                decision.actionable(),
                decision.confidence(),
                toTacticalAction(decision.action()),
                decision.reason(),
                decision.orderType() == null ? OrderType.LIMIT : decision.orderType(),
                decision.actionable() ? decision.quantityRatio() : 0.0,
                decision.priceOffsetTicks(),
                observedTick);
    }

    private static TacticalAction toTacticalAction(InstitutionalDecision.Action action) {
        return switch (action) {
            case BUY -> TacticalAction.BUY;
            case SELL -> TacticalAction.SELL;
            case HOLD -> TacticalAction.HOLD;
        };
    }
}
