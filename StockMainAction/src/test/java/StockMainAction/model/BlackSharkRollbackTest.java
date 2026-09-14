package StockMainAction.model;

import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.*;

public class BlackSharkRollbackTest {
    @Test
    public void modeRollbackKeepsStableIdentityAndLegacyDelegate() {
        try (StockMarketModel model = new StockMarketModel(9L, Clock.systemUTC())) {
            InstitutionalTraderAI actor = model.getInstitutionalInvestors().get(0);
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());
            assertSame(actor, model.getNamedActor("actor.black_shark_capital").orElseThrow().getDelegate());

            model.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);
            assertTrue(model.isBlackSharkCandidateEnabled());
            assertSame(actor, model.getNamedActor("actor.black_shark_capital").orElseThrow().getDelegate());

            model.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.LEGACY);
            assertFalse(model.isBlackSharkCandidateEnabled());
            assertSame(actor, model.getNamedActor("actor.black_shark_capital").orElseThrow().getDelegate());
        }
    }
}
