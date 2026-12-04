package StockMainAction.persistence.session;

import static org.junit.Assert.*;

import StockMainAction.model.CareerCommittedTradeOrderBookAccountCaptureCut;
import StockMainAction.model.CareerCommittedPlayerTradeHistoryOwnerSnapshot;
import StockMainAction.model.CareerParticipantAccountOwnerSnapshot;
import StockMainAction.model.NoiseTradingConfig;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Stock;
import StockMainAction.model.testing.CareerModelTestAccess;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import org.junit.Test;

public class GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-17T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void capturesThreeOwnersAtOneStampAfterFillAndKeepsRouteUsableAfterStaleGeneration()
            throws Exception {
        try (Fixture fixture = new Fixture(9_361L)) {
            double price = fixture.stock.getPrice();
            fixture.ask(price, 1);
            assertTrue(fixture.root.executeMarketBuyResult(fixture.generation, 1).isFilled());
            fixture.bid(price, 2);

            try {
                fixture.root.captureCareerCommittedTradeOrderBookAccountCut(
                        new SessionGeneration(fixture.generation.value() + 1));
                fail("stale generation must fail closed");
            } catch (IllegalStateException expected) {
                // This rejected admission must not consume the live owner state.
            }

            CareerCommittedTradeOrderBookAccountCaptureCut cut =
                    fixture.root.captureCareerCommittedTradeOrderBookAccountCut(fixture.generation);
            var stamp = cut.captureIdentity();

            assertEquals(1, cut.committedTrades().entries().size());
            assertEquals(1L, cut.committedTrades().lastSequence());
            assertEquals("PLAYER_COMMITTED_TRADE", cut.committedTrades().producerKind());
            var playerAccount = cut.accounts().participantAccounts().stream()
                    .filter(account -> account.role()
                            == CareerParticipantAccountOwnerSnapshot.ParticipantRole.PLAYER)
                    .findFirst().orElseThrow();
            var noiseTraderAccount = cut.accounts().participantAccounts().stream()
                    .filter(account -> account.role()
                            == CareerParticipantAccountOwnerSnapshot.ParticipantRole.NOISE_TRADER
                            && account.constructorOrdinal() == 1)
                    .findFirst().orElseThrow();
            assertEquals(1, playerAccount.careerTradeAuditLinks().size());
            assertEquals(1, noiseTraderAccount.careerTradeAuditLinks().size());
            assertEquals(cut.committedTrades().lastSequence(),
                    playerAccount.careerTradeAuditLinks().get(0).transactionJournalSequence());
            assertEquals(cut.committedTrades().lastSequence(),
                    noiseTraderAccount.careerTradeAuditLinks().get(0).transactionJournalSequence());
            assertEquals(AccountLedger.CareerTradeSide.BUY,
                    playerAccount.careerTradeAuditLinks().get(0).side());
            assertEquals(AccountLedger.CareerTradeSide.SELL,
                    noiseTraderAccount.careerTradeAuditLinks().get(0).side());
            assertEquals(37, cut.accounts().participantAccounts().size());
            assertEquals(1, cut.orderBook().buyLevels().size());
            assertEquals(1, cut.orderBook().buyLevels().get(0).orders().size());
            assertEquals("NOISE_TRADER:2",
                    cut.orderBook().buyLevels().get(0).orders().get(0).participantInstanceId());
            assertEquals(List.of("PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY",
                            "CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER",
                            "CAREER_ORDER_BOOK/CAREER_ORDER_BOOK"), cut.includedOwners());
            assertEquals(CareerCommittedTradeOrderBookAccountCaptureCut.ProductionContinuity.UNKNOWN_UNPROVEN,
                    cut.productionContinuity());
            assertEquals(CareerCommittedTradeOrderBookAccountCaptureCut.ContinuationCoverage.INCOMPLETE,
                    cut.continuationCoverage());

            assertSameStamp(stamp, cut.accounts());
            assertSameStamp(stamp, cut.orderBook());
            assertEquals(fixture.root.getCareerTradingDaySnapshot(fixture.generation).day(), stamp.day());
            assertEquals(fixture.root.getCareerTradingDaySnapshot(fixture.generation).phase(), stamp.phase());
            assertEquals(fixture.root.getCareerTradingDaySnapshot(fixture.generation).tradingTicksCompleted(),
                    stamp.tradingTicksCompleted());
        }
    }

    @Test
    public void realCareerTickKeepsNpcMarketFillAndJournalLinksLive() throws Exception {
        try (Fixture fixture = new Fixture(9_362L, new NoiseTradingConfig(
                true, 1, 1, 1, 1, 0.0, 1.0, 0.0, 0.015))) {
            fixture.root.runSimulationTick();

            List<StockMainAction.model.core.Transaction> transactions =
                    CareerModelTestAccess.transactionHistory(fixture.model);
            assertTrue("Noise Trader must execute an immediate market sell",
                    transactions.stream().anyMatch(transaction ->
                            transaction.getSeller() instanceof StockMainAction.model.NoiseTraderAI));
            CareerCommittedTradeOrderBookAccountCaptureCut cut =
                    fixture.root.captureCareerCommittedTradeOrderBookAccountCut(
                            fixture.generation);
            assertEquals("EXACT", rawCandidateTradeOwnerTransactionStatus(
                    fixture.root, fixture.generation));
            assertEquals(1, fixture.root.getCareerTradingDaySnapshot(fixture.generation)
                    .tradingTicksCompleted());
            long foundNoiseSellSequence = -1L;
            for (int index = 0; index < transactions.size(); index++) {
                if (transactions.get(index).getSeller()
                        instanceof StockMainAction.model.NoiseTraderAI) {
                    foundNoiseSellSequence = index + 1L;
                    break;
                }
            }
            final long noiseSellSequence = foundNoiseSellSequence;
            assertTrue(noiseSellSequence > 0L);
            var linksAtFill = cut.accounts().participantAccounts().stream()
                    .flatMap(account -> account.careerTradeAuditLinks().stream())
                    .filter(link -> link.transactionJournalSequence() == noiseSellSequence)
                    .toList();
            assertEquals(2, linksAtFill.size());
            assertEquals(1, linksAtFill.stream().filter(link ->
                    link.side() == AccountLedger.CareerTradeSide.BUY).count());
            assertEquals(1, linksAtFill.stream().filter(link ->
                    link.side() == AccountLedger.CareerTradeSide.SELL).count());
        }
    }

    private static void assertSameStamp(
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity tradeStamp,
            StockMainAction.model.CareerParticipantAccountOwnerSnapshot owner) {
        assertEquals(tradeStamp.careerId(), owner.careerId());
        assertEquals(tradeStamp.generation(), owner.generation());
        assertEquals(tradeStamp.day(), owner.day());
        assertEquals(tradeStamp.phase(), owner.phase());
        assertEquals(tradeStamp.tradingTicksCompleted(), owner.tradingTicksCompleted());
        assertEquals(tradeStamp.phaseEpoch(), owner.phaseEpoch());
        assertEquals(tradeStamp.simulationTick(), owner.simulationTick());
    }

    private static void assertSameStamp(
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity tradeStamp,
            StockMainAction.model.CareerOrderBookOwnerSnapshot owner) {
        assertEquals(tradeStamp.careerId(), owner.careerId());
        assertEquals(tradeStamp.generation(), owner.generation());
        assertEquals(tradeStamp.day(), owner.day());
        assertEquals(tradeStamp.phase(), owner.phase());
        assertEquals(tradeStamp.tradingTicksCompleted(), owner.tradingTicksCompleted());
        assertEquals(tradeStamp.phaseEpoch(), owner.phaseEpoch());
        assertEquals(tradeStamp.simulationTick(), owner.simulationTick());
    }

    private static final class Fixture implements AutoCloseable {
        private final StockMarketModel model;
        private final GameSessionRuntime root;
        private final SessionGeneration generation;
        private final OrderBook book;
        private final Stock stock;

        private Fixture(long seed) throws Exception {
            this(seed, null);
        }

        private Fixture(long seed, NoiseTradingConfig noiseTradingConfig) throws Exception {
            root = GameSessionRuntime.createCareer(seed, CLOCK);
            model = modelForTest(root);
            if (noiseTradingConfig != null) {
                setField(model, "noiseTradingConfig", noiseTradingConfig);
            }
            generation = root.currentGeneration();
            root.stopAutoPriceFluctuation();
            book = CareerModelTestAccess.orderBook(model);
            stock = CareerModelTestAccess.stock(model);
            assertTrue(root.openCareerMarket(generation, 1));
        }

        private void ask(double price, int quantity) {
            Order order = Order.createLimitSellOrder(price, quantity,
                    CareerModelTestAccess.noiseTrader(model, 0));
            withTickAdmission(model, () -> {
                assertTrue(book.submitSellOrderResult(order, price).accepted());
                return null;
            });
        }

        private void bid(double price, int quantity) {
            Order order = Order.createLimitBuyOrder(price, quantity,
                    CareerModelTestAccess.noiseTrader(model, 1));
            withTickAdmission(model, () -> {
                assertTrue(book.submitBuyOrderResult(order, price).accepted());
                return null;
            });
        }

        @Override
        public void close() { root.close(); }
    }

    private static <T> T withTickAdmission(StockMarketModel model, Supplier<T> action) {
        try {
            Class<?> purposeType = Class.forName(
                    "StockMainAction.model.StockMarketModel$CareerAdmissionPurpose");
            Object tickPurpose = Arrays.stream(purposeType.getEnumConstants())
                    .filter(value -> "TICK".equals(value.toString())).findFirst().orElseThrow();
            Method admission = StockMarketModel.class.getDeclaredMethod(
                    "withCareerOrderAdmission", purposeType, Supplier.class);
            admission.setAccessible(true);
            Field lifecycleLock = StockMarketModel.class.getDeclaredField("simulationLifecycleLock");
            lifecycleLock.setAccessible(true);
            synchronized (lifecycleLock.get(model)) {
                @SuppressWarnings("unchecked")
                T result = (T) admission.invoke(model, tickPurpose, action);
                return result;
            }
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static StockMarketModel modelForTest(GameSessionRuntime root) throws Exception {
        Field currentField = GameSessionRuntime.class.getDeclaredField("current");
        currentField.setAccessible(true);
        Object slot = ((java.util.concurrent.atomic.AtomicReference<?>) currentField.get(root)).get();
        Field modelField = slot.getClass().getDeclaredField("model");
        modelField.setAccessible(true);
        return (StockMarketModel) modelField.get(slot);
    }

    private static String rawCandidateTradeOwnerTransactionStatus(GameSessionRuntime root,
            SessionGeneration generation) throws Exception {
        Method capture = GameSessionRuntime.class.getDeclaredMethod(
                "captureCareerRawContinuationCandidateFrame", SessionGeneration.class);
        capture.setAccessible(true);
        Object candidate = capture.invoke(root, generation);
        Method status = candidate.getClass().getDeclaredMethod(
                "tradeOwnerTransactionReferenceStatus");
        status.setAccessible(true);
        return status.invoke(candidate).toString();
    }

    private static void setField(Object instance, String name, Object value) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(instance, value);
    }
}
