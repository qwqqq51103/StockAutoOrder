package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import StockMainAction.model.game.GameMode;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Focused acceptance evidence for the Career player-strategy owner alias. */
public class StockMarketModelCareerPlayerStrategyAliasAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerHidesLivePlayerActorButTypedAccountQueryRemainsAvailable() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_320L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertCareerAliasRejected(model::getUserInvestor);

            var accountFacts = runtime.readCurrentPlayerAccount();
            assertNotNull(accountFacts);
            assertEquals(1L, accountFacts.generation());
            assertEquals(CareerModelTestAccess.userInvestor(model).getAccount().snapshot(),
                    accountFacts.account());
        }
    }

    @Test
    public void legacyAndNewsSandboxKeepTheOriginalPlayerActorIdentity() {
        try (StockMarketModel legacy = new StockMarketModel(8_321L, CLOCK)) {
            assertSame(CareerModelTestAccess.userInvestor(legacy), legacy.getUserInvestor());
        }

        try (StockMarketModel sandbox = StockMarketModel.createNewsSandboxSession(
                8_322L, CLOCK, GameMode.SANDBOX)) {
            assertSame(CareerModelTestAccess.userInvestor(sandbox), sandbox.getUserInvestor());
        }
    }

    private static void assertCareerAliasRejected(ObjectSupplier supplier) {
        try {
            supplier.get();
            fail("Career must not expose its live PersonalAI strategy owner");
        } catch (IllegalStateException expected) {
            // Typed player queries remain available through the session root.
        }
    }

    @FunctionalInterface
    private interface ObjectSupplier {
        Object get();
    }
}
