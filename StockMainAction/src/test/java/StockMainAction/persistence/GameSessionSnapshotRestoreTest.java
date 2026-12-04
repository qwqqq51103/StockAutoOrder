package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Order;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.restore.SnapshotRestoreException;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.snapshot.GameSessionSnapshotFingerprint;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Focused detached reconstruction and live-isolation evidence for Phase 2F.2B. */
public class GameSessionSnapshotRestoreTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void captureRestoreRecapturePreservesSemanticFingerprint() {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK)) {
            GameSessionSnapshot source = live.captureSnapshot();
            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                assertNotSame(live, restored.model());
                assertNotSame(live.getOrderBook(), restored.model().getOrderBook());
                assertNotSame(live.getRetailInvestors().get(0),
                        restored.model().getRetailInvestors().get(0));
                assertNotSame(live.getRetailInvestors().get(0).getAccount(),
                        restored.model().getRetailInvestors().get(0).getAccount());
                assertEquals(source.semanticFingerprint(), restored.restoredFingerprint());
                assertEquals(source.semanticFingerprint(), restored.model().captureSnapshot()
                        .semanticFingerprint());
            }
        }
    }


    @Test
    public void dynamicEliteStreamsRestoreThroughCodecAndContinueDeterministically() {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel live = new StockMarketModel(20260923L, FIXED_CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(
                        new StockMarketModel(20260923L, FIXED_CLOCK))) {
            live.configureEliteBots(false, 2);
            for (int tick = 0; tick < 40; tick++) live.runSimulationTick();
            GameSessionSnapshot source = live.captureSnapshot();

            assertTrue(source.rng().streams().stream().anyMatch(
                    stream -> "rng.actor.elite_bot.1".equals(stream.streamId())));
            assertTrue(source.rng().streams().stream().anyMatch(
                    stream -> "rng.actor.elite_bot.2".equals(stream.streamId())));

            GameSessionSnapshot decoded = codec.decode(codec.encode(
                    source, SaveId.of("elite-topology"), Instant.parse("2026-09-23T00:00:00Z"))
                    .bytes()).snapshot();
            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(decoded, FIXED_CLOCK)) {
                assertEquals(2, restored.model().getEliteBotCount());
                assertEquals(decoded.semanticFingerprint(), restored.restoredFingerprint());
                assertEquals(decoded.semanticFingerprint(), restored.model().captureSnapshot()
                        .semanticFingerprint());
                root.publish(restored, root.currentGeneration());

                for (int tick = 0; tick < 20; tick++) {
                    live.runSimulationTick();
                    root.runSimulationTick();
                    GameSessionSnapshot expected = live.captureSnapshot();
                    GameSessionSnapshot actual = root.currentModel().captureSnapshot();
                    assertEquals("world tick " + tick, expected.world(), actual.world());
                    assertEquals("market analyzer tick " + tick,
                            expected.marketAnalyzer(), actual.marketAnalyzer());
                    assertEquals("candle tick " + tick, expected.candle(), actual.candle());
                    assertEquals("accounts tick " + tick, expected.accounts(), actual.accounts());
                    assertEquals("rng tick " + tick, expected.rng(), actual.rng());
                    assertEquals("events tick " + tick, expected.events(), actual.events());
                    assertEquals("goal belief risk tick " + tick,
                            expected.goalBeliefRisk(), actual.goalBeliefRisk());
                    assertEquals("pending observations tick " + tick,
                            expected.pendingObservations(), actual.pendingObservations());
                    assertEquals("dynamic elite continuation tick " + tick,
                            GameSessionSnapshotFingerprint.continuationFingerprint(expected),
                            GameSessionSnapshotFingerprint.continuationFingerprint(actual));
                }
            }
        }
    }

    @Test
    public void dynamicEliteTopologyRestoresAtFreshAndRepeatedCaptureBoundaries() {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        int[] eliteCounts = {1, 3};
        for (int eliteCount : eliteCounts) {
            try (StockMarketModel live = new StockMarketModel(1001L + eliteCount, FIXED_CLOCK);
                    GameSessionRuntime root = new GameSessionRuntime(
                            new StockMarketModel(1001L + eliteCount, FIXED_CLOCK))) {
                live.configureEliteBots(false, eliteCount);
                for (int tick = 0; tick < 6; tick++) live.runSimulationTick();

                GameSessionSnapshot first = live.captureSnapshot();
                GameSessionSnapshot repeated = live.captureSnapshot();
                assertEquals("repeated capture count " + eliteCount,
                        first.semanticFingerprint(), repeated.semanticFingerprint());

                GameSessionSnapshot decoded = codec.decode(codec.encode(
                        first, SaveId.of("elite-topology-" + eliteCount),
                        Instant.parse("2026-09-23T00:00:00Z")).bytes()).snapshot();
                try (DetachedRestoredGameSession restored =
                        GameSessionSnapshotRestoreService.restore(decoded, FIXED_CLOCK)) {
                    assertEquals(eliteCount, restored.model().getEliteBotCount());
                    assertEquals(decoded.semanticFingerprint(), restored.restoredFingerprint());
                    root.publish(restored, root.currentGeneration());
                    live.runSimulationTick();
                    root.runSimulationTick();
                    assertEquals("continuation count " + eliteCount,
                            GameSessionSnapshotFingerprint.continuationFingerprint(
                                    live.captureSnapshot()),
                            GameSessionSnapshotFingerprint.continuationFingerprint(
                                    root.currentModel().captureSnapshot()));
                }
            }
        }
    }

    @Test
    public void restoringSamePriceOrdersPreservesFifoSequenceOrder() {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK)) {
            var buyer = live.getRetailInvestors().get(0);
            for (int i = 0; i < 3; i++) {
                var order = live.getOrderBook().createLimitOrder(
                        StockMainAction.model.core.OrderSide.BUY, 8.0, 1, buyer);
                assertTrue(live.getOrderBook().submitBuyOrderResult(
                        order, live.getStock().getPrice()).accepted());
            }
            GameSessionSnapshot source = live.captureSnapshot();
            List<Long> sourceSequences = source.orderBook().workingOrders().stream()
                    .filter(order -> "BUY".equals(order.side()))
                    .map(GameSessionSnapshot.WorkingOrderSnapshot::sequence)
                    .toList();

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                List<Long> restoredSequences = restored.model().getOrderBook().getBuyOrders().stream()
                        .map(Order::getSequence).toList();
                assertEquals(sourceSequences, restoredSequences);
            }
        }
    }

    @Test
    public void restoringAndMutatingDetachedWorldDoesNotMutateLiveWorld() {
        try (StockMarketModel live = new StockMarketModel(1001L, FIXED_CLOCK)) {
            GameSessionSnapshot source = live.captureSnapshot();
            double livePrice = live.getStock().getPrice();
            long liveSequence = live.getOrderBook().currentOrderSequence();
            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                restored.model().getStock().setPrice(livePrice + 1.0);
                assertEquals(Double.doubleToLongBits(livePrice),
                        Double.doubleToLongBits(live.getStock().getPrice()));
                assertEquals(liveSequence, live.getOrderBook().currentOrderSequence());
            }
        }
    }

    @Test
    public void invalidMissingAccountFailsBeforeDetachedWorldIsReturned() {
        try (StockMarketModel live = new StockMarketModel(20260911L, FIXED_CLOCK)) {
            GameSessionSnapshot source = live.captureSnapshot();
            List<GameSessionSnapshot.AccountSnapshot> accounts =
                    new ArrayList<>(source.accounts());
            accounts.remove(accounts.size() - 1);
            GameSessionSnapshot invalid = new GameSessionSnapshot(
                    source.schemaVersion(), source.metadata(), source.session(), source.world(),
                    source.marketAnalyzer(), source.candle(), source.orderBook(), accounts,
                    source.transactionJournal(), source.rng(), source.events(), source.identities(),
                    source.actorRuntimes(), source.goalBeliefRisk(), source.pendingObservations());
            try {
                GameSessionSnapshotRestoreService.restore(invalid, FIXED_CLOCK);
                fail("missing account must be rejected before detached restore");
            } catch (SnapshotRestoreException exception) {
                assertEquals(SnapshotRestoreException.Code.INVALID_SNAPSHOT, exception.code());
            }
        }
    }
}
