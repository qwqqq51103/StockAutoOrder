package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ResearchProjectionRevisionGateTest {
    @Test
    public void staleProjectionCannotSatisfyASecondSuccessfulResearchCommand() {
        ResearchProjectionRevisionGate gate = new ResearchProjectionRevisionGate();

        gate.commandSucceeded(5L, 4L);
        assertTrue(gate.isPending());
        assertEquals(5L, gate.pendingRevision());

        gate.projectionArrived(5L);
        assertFalse(gate.isPending());

        // The second command committed revision 6 while the displayed projection is still 5.
        gate.commandSucceeded(6L, 5L);
        assertTrue(gate.isPending());
        assertEquals(6L, gate.pendingRevision());

        gate.projectionArrived(5L);
        assertTrue(gate.isPending());
        gate.projectionArrived(6L);
        assertFalse(gate.isPending());
    }

    @Test
    public void projectionThatArrivedBeforeCommandCallbackDoesNotCreateFalsePendingState() {
        ResearchProjectionRevisionGate gate = new ResearchProjectionRevisionGate();
        gate.commandSucceeded(5L, 4L);
        gate.projectionArrived(6L);

        gate.commandSucceeded(6L, 6L);

        assertFalse(gate.isPending());
    }
}
