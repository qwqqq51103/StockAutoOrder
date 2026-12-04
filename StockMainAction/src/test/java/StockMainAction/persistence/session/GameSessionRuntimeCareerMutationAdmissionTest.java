package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.user.CareerAccountMutationGate;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class GameSessionRuntimeCareerMutationAdmissionTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void closeAndAdvanceRejectPendingCheckpointWithoutChangingDayState() throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(1205L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(career)) {
            SessionGeneration generation = runtime.currentGeneration();
            assertTrue(runtime.openCareerMarket(generation, 1));
            setField(career, "careerTradingTicksCompleted", 1_200);
            setField(career, "careerTradingPhase", CareerTradingPhase.CLOSE_PENDING);

            CareerAccountMutationGate gate = careerGate(career);
            CareerAccountMutationGate.CheckpointToken closeToken;
            try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
                closeToken = lease.beginCheckpointPending();
            }
            try {
                expectFailure(() -> runtime.closeCareerTradingDay(generation, 1));
                assertEquals(CareerTradingPhase.CLOSE_PENDING,
                        career.getCareerTradingDaySnapshot().phase());
                assertEquals(1, career.getCareerTradingDaySnapshot().day());
            } finally {
                gate.completeCheckpoint(closeToken);
            }

            assertEquals(CareerCloseStatus.COMPLETED,
                    runtime.closeCareerTradingDay(generation, 1).status());
            CareerAccountMutationGate.CheckpointToken advanceToken;
            try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
                advanceToken = lease.beginCheckpointPending();
            }
            try {
                expectFailure(() -> runtime.advanceCareerDay(generation, 1));
                assertEquals(CareerTradingPhase.AFTER_MARKET,
                        career.getCareerTradingDaySnapshot().phase());
                assertEquals(1, career.getCareerTradingDaySnapshot().day());
            } finally {
                gate.completeCheckpoint(advanceToken);
            }

            assertEquals(CareerTradingPhase.PRE_MARKET,
                    runtime.advanceCareerDay(generation, 1).phase());
            assertEquals(2, career.getCareerTradingDaySnapshot().day());
        }
    }

    private static CareerAccountMutationGate careerGate(StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
        field.setAccessible(true);
        return (CareerAccountMutationGate) field.get(model);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void expectFailure(Runnable operation) {
        try {
            operation.run();
            fail("Career day mutation must be rejected while checkpoint is pending");
        } catch (IllegalStateException expected) {
            // Expected: the root lifecycle command must acquire the shared gate first.
        }
    }
}
