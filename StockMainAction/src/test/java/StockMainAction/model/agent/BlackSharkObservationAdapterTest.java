package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.BlackSharkBeliefTestSupport;
import StockMainAction.model.InstitutionalRuntimeInput;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Phase2D.2 redaction, projection and bounded-observation tests. */
public class BlackSharkObservationAdapterTest {
    @Test
    public void projectionKeepsPublicAggregatesAndOwnPrimitiveSummariesOnly() {
        InstitutionalRuntimeInput input = BlackSharkBeliefTestSupport.institutionalInput(7, 20,
                BlackSharkBeliefTestSupport.ownedWorkingOrder(ObservedOrderSide.BUY, 12));
        List<OwnExecutionObservation> executions = new ArrayList<>();
        for (int tick = 0; tick < 70; tick++) {
            executions.add(new OwnExecutionObservation(7, OwnExecutionKind.REJECTED,
                    ObservedOrderSide.BUY, ObservedOrderType.LIMIT, 100.0, 1, false, "capacity"));
        }
        ActorObservation observation = BlackSharkObservationAdapter.from(input, executions, 0.75);
        assertEquals(BlackSharkBeliefTestSupport.ACTOR_ID, observation.observerActorId());
        assertEquals(7L, observation.tick());
        assertEquals(2, observation.publicOrderBook().publicLevels().size());
        assertEquals(1, observation.ownOrder().orders().size());
        assertEquals(64, observation.ownExecutions().size());
        assertEquals(0.75, observation.publicTradeFlow().flowBias(), 0.0);
        assertTrue(observation.ownOrder().orders().get(0).status().working());
        assertFalse("private order identity must not cross the observation boundary",
                observation.ownOrder().orders().get(0).toString().contains("private-order-id"));
    }

    @Test
    public void ownExecutionProjectionDoesNotExposeOrderOrTransactionIdentity() {
        OwnExecutionObservation execution = new OwnExecutionObservation(2,
                OwnExecutionKind.SETTLED_FILL, ObservedOrderSide.SELL,
                ObservedOrderType.MARKET, 100.0, 3, true, "settled fill observed on next tick");
        assertFalse(execution.toString().contains("orderId"));
        assertFalse(execution.toString().contains("transactionId"));
        assertTrue(execution.kind() == OwnExecutionKind.SETTLED_FILL);
    }
}
