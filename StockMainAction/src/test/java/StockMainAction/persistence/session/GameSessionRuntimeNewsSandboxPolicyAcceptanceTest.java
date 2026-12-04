package StockMainAction.persistence.session;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.GameMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class GameSessionRuntimeNewsSandboxPolicyAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void queryReflectsTheStandardSessionPolicies() {
        try (StockMarketModel legacy = new StockMarketModel(8_511L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(legacy)) {
            assertFalse(runtime.isCurrentSessionNewsSandbox());
        }

        try (StockMarketModel sandbox = StockMarketModel.createNewsSandboxSession(
                8_512L, CLOCK, GameMode.SANDBOX);
                GameSessionRuntime runtime = new GameSessionRuntime(sandbox)) {
            assertTrue(runtime.isCurrentSessionNewsSandbox());
        }

        try (StockMarketModel career = StockMarketModel.createCareerSession(8_513L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(career)) {
            assertFalse(runtime.isCurrentSessionNewsSandbox());
        }
    }
}
