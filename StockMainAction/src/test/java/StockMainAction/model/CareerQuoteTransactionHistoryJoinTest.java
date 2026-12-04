package StockMainAction.model;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.CareerParticipantAccountOwnerSnapshot.ParticipantRole;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.CareerCloseResult;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerCloseSummary;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.TechnicalIndicatorSampleFacts;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.Test;

public class CareerQuoteTransactionHistoryJoinTest {
    private static final CareerId CAREER_ID = new CareerId(
            UUID.fromString("12345678-1234-5678-9abc-123456789abc"));

    @Test
    public void latestFillPriceAndWholeTransactionVolumeMustMatchQuote() throws Exception {
        CareerTransactionHistoryOwnerSnapshot history = history(transaction(
                10.3, 5, List.of(fill(10.0, 2), fill(10.5, 3))));

        assertTrue(matchesLatestCommittedTransaction(quote(10.5, 5), history));
        assertFalse(matchesLatestCommittedTransaction(quote(10.3, 5), history));
        assertFalse(matchesLatestCommittedTransaction(quote(10.5, 3), history));
    }

    @Test
    public void noTransactionHistoryDoesNotClaimQuoteProvenance() throws Exception {
        CareerTransactionHistoryOwnerSnapshot emptyHistory = new CareerTransactionHistoryOwnerSnapshot(
                transactionIdentity(), 1_000, 0, List.of(), List.of(), List.of(),
                1_000, 0, List.of(), List.of());

        assertFalse(matchesLatestCommittedTransaction(quote(100.0, 0), emptyHistory));
        assertTrue(matchesTradingDayTradeMarker(identityDay(false, 100.0, 100.0), emptyHistory));
        assertFalse(matchesTradingDayTradeMarker(identityDay(false, 100.0, 99.0), emptyHistory));
    }

    @Test
    public void tradedDayMarkerMustMatchLatestTransactionPrice() throws Exception {
        CareerTransactionHistoryOwnerSnapshot history = history(transaction(
                10.3, 5, List.of(fill(10.0, 2), fill(10.5, 3))));

        assertTrue(matchesTradingDayTradeMarker(identityDay(true, 10.3, 10.0), history));
        assertFalse(matchesTradingDayTradeMarker(identityDay(true, 10.5, 10.0), history));
    }

    @Test
    public void latestMarketAnalyzerValuesMustMatchCurrentQuote() throws Exception {
        CareerStockQuoteOwnerSnapshot quote = quote(10.5, 5);

        assertTrue(matchesLatestMarketAnalyzerQuote(analyzerState(
                List.of(10.0, 10.5), List.of(10.0, 10.5), List.of(2, 5)), quote));
        assertFalse(matchesLatestMarketAnalyzerQuote(analyzerState(
                List.of(10.0, 10.3), List.of(10.0, 10.3), List.of(2, 5)), quote));
        assertFalse(matchesLatestMarketAnalyzerQuote(analyzerState(
                List.of(10.0, 10.5), List.of(10.0, 10.5), List.of(2, 3)), quote));
        assertFalse(matchesLatestMarketAnalyzerQuote(analyzerState(
                List.of(), List.of(), List.of()), quote));
    }

    @Test
    public void availableIndicatorSampleMustMatchItsLastKnownValue() throws Exception {
        TechnicalIndicatorSampleFacts current =
                TechnicalIndicatorSampleFacts.available(1.25, 1_200);

        assertTrue(matchesAvailableIndicatorSampleWithLastKnown(current, 1.25));
        assertFalse(matchesAvailableIndicatorSampleWithLastKnown(current, 1.5));
        assertTrue(matchesAvailableIndicatorSampleWithLastKnown(
                TechnicalIndicatorSampleFacts.unavailable(), Double.NaN));
    }

    private static boolean matchesLatestCommittedTransaction(
            CareerStockQuoteOwnerSnapshot quote,
            CareerTransactionHistoryOwnerSnapshot history) throws Exception {
        Class<?> candidateFrame = Class.forName(GameSessionRuntime.class.getName()
                + "$CareerRawContinuationCandidateFrame");
        Method join = candidateFrame.getDeclaredMethod("matchesLatestCommittedTransaction",
                CareerStockQuoteOwnerSnapshot.class, CareerTransactionHistoryOwnerSnapshot.class);
        join.setAccessible(true);
        return (boolean) join.invoke(null, quote, history);
    }

    private static boolean matchesTradingDayTradeMarker(
            CareerIdentityDayOwnerSnapshot identityDay,
            CareerTransactionHistoryOwnerSnapshot history) throws Exception {
        Class<?> candidateFrame = Class.forName(GameSessionRuntime.class.getName()
                + "$CareerRawContinuationCandidateFrame");
        Method join = candidateFrame.getDeclaredMethod("matchesTradingDayTradeMarker",
                CareerIdentityDayOwnerSnapshot.class, CareerTransactionHistoryOwnerSnapshot.class);
        join.setAccessible(true);
        return (boolean) join.invoke(null, identityDay, history);
    }

    private static boolean matchesLatestMarketAnalyzerQuote(MarketAnalyzer.State analyzer,
            CareerStockQuoteOwnerSnapshot quote) throws Exception {
        Class<?> candidateFrame = Class.forName(GameSessionRuntime.class.getName()
                + "$CareerRawContinuationCandidateFrame");
        Method join = candidateFrame.getDeclaredMethod("matchesLatestMarketAnalyzerQuote",
                MarketAnalyzer.State.class, CareerStockQuoteOwnerSnapshot.class);
        join.setAccessible(true);
        return (boolean) join.invoke(null, analyzer, quote);
    }

    private static boolean matchesAvailableIndicatorSampleWithLastKnown(
            TechnicalIndicatorSampleFacts sample, double lastKnown) throws Exception {
        Class<?> candidateFrame = Class.forName(GameSessionRuntime.class.getName()
                + "$CareerRawContinuationCandidateFrame");
        Method join = candidateFrame.getDeclaredMethod(
                "matchesAvailableIndicatorSampleWithLastKnown",
                TechnicalIndicatorSampleFacts.class, double.class);
        join.setAccessible(true);
        return (boolean) join.invoke(null, sample, lastKnown);
    }

    private static MarketAnalyzer.State analyzerState(List<Double> priceHistory,
            List<Double> transactionPrices, List<Integer> volumes) {
        int totalVolume = volumes.stream().mapToInt(Integer::intValue).sum();
        double totalPriceVolume = 0.0;
        for (int index = 0; index < Math.min(transactionPrices.size(), volumes.size()); index++) {
            totalPriceVolume += transactionPrices.get(index) * volumes.get(index);
        }
        return new MarketAnalyzer.State(2, 100, priceHistory, transactionPrices, volumes,
                0.0, totalPriceVolume, totalVolume, 14, List.of(), List.of(),
                0.0, 0.0, false, null);
    }

    private static CareerIdentityDayOwnerSnapshot identityDay(boolean hadTrade,
            double lastTradePrice, double previousClosePrice) {
        CareerIdentityDayOwnerSnapshot.CaptureIdentity identity =
                new CareerIdentityDayOwnerSnapshot.CaptureIdentity(CAREER_ID, 1,
                        CareerIdentityDayOwnerSnapshot.Origin.TRUSTED_FACTORY, 1,
                        CareerTradingPhase.AFTER_MARKET, 1_200, 1, 1_200);
        double closeReference = hadTrade ? lastTradePrice : previousClosePrice;
        return new CareerIdentityDayOwnerSnapshot(identity, Instant.EPOCH, "UTC", hadTrade,
                lastTradePrice, previousClosePrice, 0, CareerSimulationSpeed.PAUSED,
                new CareerIdentityDayOwnerSnapshot.CloseResultState(
                        CareerIdentityDayOwnerSnapshot.CloseResultKind.COMPLETED,
                        new CareerCloseResult(1, CareerCloseStatus.COMPLETED,
                                new CareerCloseSummary(1, closeReference, hadTrade))),
                new CareerIdentityDayOwnerSnapshot.RootPacingState(false, false));
    }

    private static CareerStockQuoteOwnerSnapshot quote(double price, int lastTradeVolume) {
        return new CareerStockQuoteOwnerSnapshot(
                new CareerStockQuoteOwnerSnapshot.CaptureIdentity(CAREER_ID, 1, 1,
                        CareerTradingPhase.AFTER_MARKET, 1_200, 1, 1_200, "TEST"),
                new StockMainAction.model.core.StockSnapshot("TEST", price, 100.0, 0),
                lastTradeVolume);
    }

    private static CareerTransactionHistoryOwnerSnapshot history(
            CareerTransactionHistoryOwnerSnapshot.TransactionValue value) {
        CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry =
                new CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry(1, value);
        CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry attribution =
                new CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry(1,
                        new CareerTransactionHistoryOwnerSnapshot.AttributionValue(
                                value.transactionId(), Optional.empty(), Optional.empty()));
        return new CareerTransactionHistoryOwnerSnapshot(transactionIdentity(),
                1_000, 1, List.of(), List.of(entry),
                List.of(new CareerTransactionHistoryOwnerSnapshot.RuntimeTransactionEntry(1, value)),
                1_000, 1, List.of(), List.of(attribution));
    }

    private static CareerTransactionHistoryOwnerSnapshot.CaptureIdentity transactionIdentity() {
        return new CareerTransactionHistoryOwnerSnapshot.CaptureIdentity(CAREER_ID, 1,
                CareerTransactionHistoryOwnerSnapshot.Origin.TRUSTED_FACTORY, 1,
                CareerTradingPhase.AFTER_MARKET, 1_200, 1, 1_200, "TEST");
    }

    private static CareerTransactionHistoryOwnerSnapshot.TransactionValue transaction(
            double averagePrice, int totalVolume,
            List<CareerTransactionHistoryOwnerSnapshot.FillValue> fills) {
        CareerTransactionHistoryOwnerSnapshot.ParticipantReference buyer =
                participant(ParticipantRole.PLAYER, 1);
        CareerTransactionHistoryOwnerSnapshot.ParticipantReference seller =
                participant(ParticipantRole.MAIN_FORCE, 1);
        return new CareerTransactionHistoryOwnerSnapshot.TransactionValue(
                "TX-1", "Player", "MainForce", null, null, null, null,
                averagePrice, totalVolume, 1L, "PRICE_TIME", true,
                Transaction.TransactionType.MARKET_ORDER, true, "PLAYER", "MARKET_BUY",
                10.0, averagePrice, 0.0, 0.0, totalVolume, totalVolume, true, null,
                1L, 1L, 10.0, 10.5, 10, 1_200,
                order("BUY-1", OrderSide.BUY, buyer),
                order("SELL-1", OrderSide.SELL, seller), fills);
    }

    private static CareerTransactionHistoryOwnerSnapshot.ParticipantReference participant(
            ParticipantRole role, int ordinal) {
        String id = role.participantId(ordinal);
        return new CareerTransactionHistoryOwnerSnapshot.ParticipantReference(
                id, role, ordinal, "ACCOUNT:" + id);
    }

    private static CareerTransactionHistoryOwnerSnapshot.OrderValue order(
            String id, OrderSide side,
            CareerTransactionHistoryOwnerSnapshot.ParticipantReference participant) {
        return new CareerTransactionHistoryOwnerSnapshot.OrderValue(id, side, OrderType.MARKET,
                10.0, 5, 0, 1L, 1L, 1L, false, OrderStatus.FILLED,
                side == OrderSide.BUY ? "PLAYER" : "MAIN_FORCE", participant.participantInstanceId(),
                participant);
    }

    private static CareerTransactionHistoryOwnerSnapshot.FillValue fill(double price, int volume) {
        return new CareerTransactionHistoryOwnerSnapshot.FillValue(
                price, volume, "MAIN_FORCE", 1L, 1);
    }
}
