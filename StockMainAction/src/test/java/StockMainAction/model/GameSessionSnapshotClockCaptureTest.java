package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.Test;

/** Verifies relative clock state is detached from wall-clock downtime. */
public class GameSessionSnapshotClockCaptureTest {
    @Test
    public void marketMakerCooldownIsCapturedAsRelativeAge() {
        MutableClock clock = new MutableClock(Instant.parse("2026-09-14T00:00:00Z"));
        try (StockMarketModel model = new StockMarketModel(42L, clock)) {
            GameSessionSnapshot initial = model.captureSnapshot();
            GameSessionSnapshot.MarketBehaviorSnapshot initialMarketState = marketState(initial);
            assertEquals(0, initialMarketState.timeStep());
            assertEquals(-1L, initialMarketState.lastOrderAgeMillis());

            model.runSimulationTick();
            GameSessionSnapshot captured = model.captureSnapshot();
            GameSessionSnapshot.MarketBehaviorSnapshot marketState = marketState(captured);
            assertEquals(1, marketState.timeStep());
            assertTrue(marketState.lastOrderAgeMillis() >= -1L);
            assertEquals(2_000L, marketState.orderCooldownMillis());

            long capturedAge = marketState.lastOrderAgeMillis();
            clock.advance(Duration.ofHours(24));

            // The detached snapshot cannot age merely because the process clock moved.
            assertEquals(capturedAge, marketState(captured).lastOrderAgeMillis());
        }
    }

    private static GameSessionSnapshot.MarketBehaviorSnapshot marketState(
            GameSessionSnapshot snapshot) {
        return snapshot.actorRuntimes().stream()
                .filter(runtime -> "MARKET_MAKER".equals(runtime.family()))
                .findFirst()
                .orElseThrow()
                .continuation()
                .marketBehavior();
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        private void advance(Duration duration) {
            current = current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
