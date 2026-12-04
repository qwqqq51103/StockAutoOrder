package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import StockMainAction.model.game.GameMode;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Focused acceptance for the Career market-inventory aggregate boundary. */
public class StockMarketModelCareerMarketInventoryAggregateAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);
    private static final AtomicInteger LEGACY_PUBLIC_CALLS = new AtomicInteger();

    @Test
    public void careerPublicAggregateRejectsBeforeOwnerReadAndPrivateAuditStillRuns()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_330L, CLOCK)) {
            Field mainForce = StockMarketModel.class.getDeclaredField("mainForce");
            mainForce.setAccessible(true);
            Object originalMainForce = mainForce.get(model);
            mainForce.set(model, null);
            try {
                try {
                    model.calculateMarketInventory();
                    fail("Career must reject the aggregate inventory query");
                } catch (IllegalStateException expected) {
                    // The fixed Career guard runs before the private calculation dereferences owners.
                    assertEquals("Career aggregate inventory access is restricted",
                            expected.getMessage());
                }
            } finally {
                mainForce.set(model, originalMainForce);
            }

            model.validateMarketInventory();
        }
    }

    @Test
    public void legacyAndSandboxKeepTheAggregateValueAndLegacyAuditDispatch() {
        try (StockMarketModel model = new PublicDispatchTrackingModel(8_331L, CLOCK)) {
            assertEquals(650_000, model.calculateMarketInventory());
            LEGACY_PUBLIC_CALLS.set(0);

            model.validateMarketInventory();

            assertEquals("Legacy audit keeps virtual public dispatch", 1,
                    LEGACY_PUBLIC_CALLS.get());
        }

        try (StockMarketModel sandbox = StockMarketModel.createNewsSandboxSession(
                8_332L, CLOCK, GameMode.SANDBOX)) {
            assertEquals(650_000, sandbox.calculateMarketInventory());
            sandbox.validateMarketInventory();
        }
    }

    private static final class PublicDispatchTrackingModel extends StockMarketModel {
        private PublicDispatchTrackingModel(long seed, Clock clock) {
            super(seed, clock);
        }

        @Override
        public int calculateMarketInventory() {
            LEGACY_PUBLIC_CALLS.incrementAndGet();
            return super.calculateMarketInventory();
        }
    }
}
