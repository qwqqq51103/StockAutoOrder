package StockMainAction.model;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.controller.TechnicalIndicatorsCalculator;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Behavioral evidence for Career NPC owner aliases and legacy/Sandbox compatibility. */
public class StockMarketModelCareerAliasGuardTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-11T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerRejectsPublicNpcActorAndRuntimeAliases() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(811L, CLOCK)) {
            assertCareerAliasRejected(model::getMainForce);
            assertCareerAliasRejected(model::getMarketMakers);
            assertCareerAliasRejected(model::getNoiseTraders);
            assertCareerAliasRejected(model::getInstitutionalInvestors);
            assertCareerAliasRejected(model::getRetailInvestors);
            assertCareerAliasRejected(model::getBlackSharkRuntimeForVerification);
            assertCareerAliasRejected(model::getYongshengRuntimeForVerification);
            assertCareerAliasRejected(model::getLaoWangRuntime);
            assertCareerAliasRejected(model::getKevinGoalCoordinator);
            assertCareerAliasRejected(model::getMarketAnalyzer);
            assertCareerAliasRejected(model::getEliteBotCount);
            assertCareerAliasRejected(model::getEliteAiStatus);
            assertCareerAliasRejected(model::captureTechnicalIndicatorsState);
            assertCareerAliasRejected(model::getInitialRetailCash);
            assertCareerAliasRejected(model::getInitialMainForceCash);
            assertCareerAliasRejected(model::getStock);
            assertEquals(10_000_000.0, model.getInitialPersonalCash(), 0.0);
        }
    }

    @Test
    public void careerMarketSymbolQueryReturnsOnlyTheCareerSymbol() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(816L, CLOCK)) {
            assertEquals(CareerModelTestAccess.stock(model).getName(),
                    model.getCareerMarketSymbol());
        }

        try (StockMarketModel model = new StockMarketModel(817L, CLOCK)) {
            assertCareerAliasRejected(() -> model.getCareerMarketSymbol());
        }
    }

    @Test
    public void careerOrderBookReadsCurrentPriceThroughItsModelCapability() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(818L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            OrderBook book = CareerModelTestAccess.orderBook(model);
            assertEquals(CareerModelTestAccess.stock(model).getPrice(),
                    book.getCurrentStockPrice(), 0.0);
            assertNotNull(runtime.executeMarketBuyResult(1));
        }
    }

    @Test
    public void careerOrderBookStockReaderRejectsAnotherModelsBook() throws Exception {
        try (StockMarketModel owner = StockMarketModel.createCareerSession(819L, CLOCK);
                StockMarketModel other = StockMarketModel.createCareerSession(820L, CLOCK)) {
            StockMarketModel.CareerOrderBookStockPriceReader reader =
                    careerStockPriceReader(owner);
            OrderBook otherBook = CareerModelTestAccess.orderBook(other);
            try {
                reader.currentPrice(otherBook);
                fail("Career price reader must reject an OrderBook owned by another model");
            } catch (IllegalStateException expected) {
                // The model/book identity boundary rejects the cross-model read.
            }
        }
    }

    @Test
    public void careerOrderBookCommittedPriceWriterRejectsAnotherModelsBook() throws Exception {
        try (StockMarketModel owner = StockMarketModel.createCareerSession(821L, CLOCK);
                StockMarketModel other = StockMarketModel.createCareerSession(822L, CLOCK)) {
            StockMarketModel.CareerOrderBookCommittedPriceWriter writer =
                    careerCommittedPriceWriter(owner);
            OrderBook otherBook = CareerModelTestAccess.orderBook(other);
            var before = CareerModelTestAccess.stock(owner).snapshot();
            try {
                writer.commitCommittedFillPrice(otherBook, before.price() + 1.0);
                fail("Career committed price writer must reject another model's OrderBook");
            } catch (IllegalStateException expected) {
                // The model/book identity boundary rejects the cross-model write.
            }
            assertEquals(before, CareerModelTestAccess.stock(owner).snapshot());
        }
    }

    @Test
    public void careerMainForceOrderMaintenanceUsesItsInjectedStock() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(814L, CLOCK)) {
            Field stockField = StockMarketModel.class.getDeclaredField("stock");
            stockField.setAccessible(true);
            Object modelStock = stockField.get(model);
            assertNotNull(modelStock);

            Field mainForceField = StockMarketModel.class.getDeclaredField("mainForce");
            mainForceField.setAccessible(true);
            Object mainForce = mainForceField.get(model);
            assertNotNull(mainForce);

            Method maintenance = MainForceStrategyWithOrderBook.class
                    .getDeclaredMethod("manageOutdatedOrders");
            maintenance.setAccessible(true);

            stockField.set(model, null);
            try {
                maintenance.invoke(mainForce);
            } finally {
                stockField.set(model, modelStock);
            }
        }
    }

    @Test
    public void legacyMainForceOrderMaintenanceKeepsModelStockPath() throws Exception {
        try (StockMarketModel model = new StockMarketModel(815L, CLOCK)) {
            MainForceStrategyWithOrderBook mainForce = model.getMainForce();
            Field stockField = MainForceStrategyWithOrderBook.class.getDeclaredField("stock");
            stockField.setAccessible(true);
            Object injectedStock = stockField.get(mainForce);
            assertNotNull(injectedStock);

            Method maintenance = MainForceStrategyWithOrderBook.class
                    .getDeclaredMethod("manageOutdatedOrders");
            maintenance.setAccessible(true);

            stockField.set(mainForce, null);
            try {
                maintenance.invoke(mainForce);
            } finally {
                stockField.set(mainForce, injectedStock);
            }
        }
    }

    @Test
    public void newsSandboxRetainsNpcActorAndRuntimeAccess() {
        try (StockMarketModel model = StockMarketModel.createNewsSandboxSession(
                812L, CLOCK, GameMode.SANDBOX)) {
            assertSame(CareerModelTestAccess.stock(model), model.getStock());
            assertNotNull(model.getMainForce());
            assertFalse(model.getMarketMakers().isEmpty());
            assertFalse(model.getNoiseTraders().isEmpty());
            assertFalse(model.getInstitutionalInvestors().isEmpty());
            assertFalse(model.getRetailInvestors().isEmpty());
            assertNotNull(model.getBlackSharkRuntimeForVerification());
            assertNotNull(model.getYongshengRuntimeForVerification());
            assertNotNull(model.getLaoWangRuntime());
            assertEquals(Optional.empty(), model.getKevinGoalCoordinator());
            assertSame(model.getMarketAnalyzer(), model.getMarketAnalyzer());
            assertEquals(0, model.getEliteBotCount());
            assertEquals("未啟用菁英對手", model.getEliteAiStatus());
            assertEquals(TechnicalIndicatorsCalculator.State.empty(),
                    model.captureTechnicalIndicatorsState());
            assertEquals(5_000_000.0, model.getInitialRetailCash(), 0.0);
            assertEquals(8_000_000.0, model.getInitialMainForceCash(), 0.0);
            assertEquals(model.getStock().getPrice(), model.getOrderBook().getCurrentStockPrice(), 0.0);
        }
    }

    @Test
    public void legacySessionRetainsNpcActorAndRuntimeAccess() {
        try (StockMarketModel model = new StockMarketModel(813L, CLOCK)) {
            assertSame(CareerModelTestAccess.stock(model), model.getStock());
            assertNotNull(model.getMainForce());
            assertFalse(model.getMarketMakers().isEmpty());
            assertFalse(model.getNoiseTraders().isEmpty());
            assertFalse(model.getInstitutionalInvestors().isEmpty());
            assertFalse(model.getRetailInvestors().isEmpty());
            assertNotNull(model.getBlackSharkRuntimeForVerification());
            assertNotNull(model.getYongshengRuntimeForVerification());
            assertNotNull(model.getLaoWangRuntime());
            assertTrue(model.getKevinGoalCoordinator().isPresent());
            assertSame(model.getMarketAnalyzer(), model.getMarketAnalyzer());
            assertEquals(0, model.getEliteBotCount());
            assertEquals("未啟用菁英對手", model.getEliteAiStatus());
            assertEquals(TechnicalIndicatorsCalculator.State.empty(),
                    model.captureTechnicalIndicatorsState());
            assertEquals(5_000_000.0, model.getInitialRetailCash(), 0.0);
            assertEquals(8_000_000.0, model.getInitialMainForceCash(), 0.0);
            assertEquals(model.getStock().getPrice(), model.getOrderBook().getCurrentStockPrice(), 0.0);
        }
    }

    private static void assertCareerAliasRejected(Runnable access) {
        try {
            access.run();
            fail("Career must reject public NPC owner aliases");
        } catch (IllegalStateException expected) {
            // The Career boundary rejects access before exposing the owner.
        }
    }

    private static StockMarketModel.CareerOrderBookStockPriceReader careerStockPriceReader(
            StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(
                "careerOrderBookStockPriceReader");
        field.setAccessible(true);
        return (StockMarketModel.CareerOrderBookStockPriceReader) field.get(model);
    }

    private static StockMarketModel.CareerOrderBookCommittedPriceWriter
            careerCommittedPriceWriter(StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(
                "careerOrderBookCommittedPriceWriter");
        field.setAccessible(true);
        return (StockMarketModel.CareerOrderBookCommittedPriceWriter) field.get(model);
    }
}
