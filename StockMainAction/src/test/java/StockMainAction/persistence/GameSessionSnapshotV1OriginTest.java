package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Loaded-V1 session origin guard evidence for Phase 3B.8D.2.1. */
public class GameSessionSnapshotV1OriginTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-04T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void tickZeroV1RestoreCannotEnterDepthV2ThroughEitherEntry() {
        try (StockMarketModel live = new StockMarketModel(20261104L, CLOCK)) {
            GameSessionSnapshot source = live.captureSnapshot();
            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, CLOCK)) {
                StockMarketModel model = restored.model();
                assertEquals(0, model.getTimeStep());
                assertTrue(model.isSnapshotCaptureSupported());

                try {
                    model.setLaoWangBeliefRuntimeMode(
                            BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
                    fail("model setter must reject V1-to-V2 promotion at tick zero");
                } catch (IllegalStateException expected) {
                    // expected
                }
                try {
                    model.getLaoWangRuntime().requestBeliefMode(
                            BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
                    fail("direct actor request must reject V1-to-V2 promotion");
                } catch (IllegalStateException expected) {
                    // expected
                }

                assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                        model.getLaoWangBeliefRequestedMode());
                assertEquals(source.semanticFingerprint(),
                        model.captureSnapshot().semanticFingerprint());
            }
        }
    }
}
