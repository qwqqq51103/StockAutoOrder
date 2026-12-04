package StockMainAction.persistence.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.GameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.repository.SaveWriteResult;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Public save gates reject V2 before writing to the byte repository. */
public class GameSessionPersistenceV2SaveGateTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void bothSaveOverloadsRejectV2BeforeRepositoryIo() {
        AtomicInteger writes = new AtomicInteger();
        GameSaveRepository repository = new GameSaveRepository() {
            @Override
            public SaveWriteResult save(SaveId saveId, byte[] contents) {
                writes.incrementAndGet();
                return null;
            }

            @Override
            public byte[] load(SaveId saveId) {
                throw new UnsupportedOperationException("not used by save gate test");
            }
        };
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionPersistenceService service = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(), repository, CLOCK);
            expectUnsupportedCapture(() -> service.save(SaveId.of("v2")));
            expectUnsupportedCapture(() -> service.save(
                    SaveId.of("v2-generation"), "V2", runtime.currentGeneration()));
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            expectUnsupportedCapture(() -> service.save(SaveId.of("v2-off")));
            expectUnsupportedCapture(() -> service.save(
                    SaveId.of("v2-off-generation"), "V2 off", runtime.currentGeneration()));
            assertEquals(0, writes.get());
        }
    }

    private static void expectUnsupportedCapture(Runnable action) {
        try {
            action.run();
            fail("V2 save must be rejected before codec/repository work");
        } catch (SnapshotCaptureException expected) {
            assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION, expected.code());
        }
    }
}
