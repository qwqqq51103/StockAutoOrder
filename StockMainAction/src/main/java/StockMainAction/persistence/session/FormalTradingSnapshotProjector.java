package StockMainAction.persistence.session;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.formal.PlayerAccountSnapshot;
import StockMainAction.application.formal.PlayerTradeHistorySnapshot;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.StockSnapshot;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.FormalTradingOrderBookFacts;
import StockMainAction.model.intelligence.PlayerWorkingOrdersFacts;
import StockMainAction.model.intelligence.PublicMarketIndicatorsFacts;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.CandlePatternTracker;
import java.util.ArrayList;
import java.util.List;

/** Package-private projector used only while GameSessionRuntime owns the root/model boundary. */
final class FormalTradingSnapshotProjector {
    private static final int EVENT_HISTORY_LIMIT = 12;

    private FormalTradingSnapshotProjector() {
    }

    static FormalTradingViewSnapshot captureTrading(
            StockMarketModel model, SessionGeneration generation) {
        StockSnapshot stock = model.captureStockSnapshot();
        PublicMarketIndicatorsFacts indicators = model.capturePublicMarketIndicatorsFacts();
        FormalTradingOrderBookFacts bookFacts = model.captureFormalTradingOrderBookFacts();
        PublicMarketOrderBookFacts publicBook = bookFacts.publicBook();
        PublicMarketOrderBookFacts.SideFacts bids = publicBook.bids();
        PublicMarketOrderBookFacts.SideFacts asks = publicBook.asks();
        double price = stock.price();
        double previous = stock.previousPrice();
        if (!Double.isFinite(previous) || previous <= 0) previous = price;

        long generationValue = generation.value();
        PlayerAccountSnapshot playerAccount = PlayerAccountSnapshot.fromFacts(
                generationValue, model.capturePlayerAccountFacts());
        PlayerTradeHistorySnapshot playerTrades = PlayerTradeHistorySnapshot.fromFacts(
                generationValue, model.capturePlayerTradeHistoryFacts());
        long bestBidVolume = model.isCareerSession()
                ? bids.bestPriceVolume() : bookFacts.legacyBestBidVolume();
        long bestAskVolume = model.isCareerSession()
                ? asks.bestPriceVolume() : bookFacts.legacyBestAskVolume();

        List<FormalTradingViewSnapshot.CandleView> candles;
        if (model.isCareerInformationRestricted()) {
            candles = captureCandles(model.capturePublicMarketCandleFacts());
        } else {
            CandlePatternTracker.State candleState = model.captureCandlePatternState();
            candles = captureCandles(candleState);
        }
        List<FormalTradingViewSnapshot.WorkingOrder> workingOrders = toWorkingOrders(
                bookFacts.playerWorkingOrders());

        PublicEventsProjection publicEvents = capturePublicEvents(model);
        return new FormalTradingViewSnapshot(
                new FormalTradingViewSnapshot.SessionView(
                        generationValue, model.getTimeStep(),
                        model.getClockMillisForSnapshot(), stock.name()),
                new FormalTradingViewSnapshot.MarketSummary(
                        price, previous, price - previous,
                        previous == 0.0 ? 0.0 : (price - previous) / previous * 100.0,
                        Math.max(0, stock.volume()), Math.max(0, model.getLastTradeVolume()),
                        bids.bestPrice(), bestBidVolume, asks.bestPrice(), bestAskVolume,
                        publicBook.tickSize().value(), bids.availability(), asks.availability(),
                        publicBook.tickSize().availability(),
                        indicators.sma(), indicators.weightedAveragePrice(),
                        indicators.volatility(), indicators.rsi(), indicators.recentPriceTrend()),
                playerAccount.toView(price),
                toOrderLevels(bids),
                toOrderLevels(asks),
                workingOrders,
                playerTrades.trades(),
                candles,
                publicEvents.events(),
                captureParticipants(model),
                publicEvents.availability(),
                bookFacts.playerWorkingOrdersAvailability());
    }

    private static List<FormalTradingViewSnapshot.OrderLevel> toOrderLevels(
            PublicMarketOrderBookFacts.SideFacts side) {
        return side.levels().stream()
                .map(level -> new FormalTradingViewSnapshot.OrderLevel(
                        level.price(), level.remainingVolume(), level.orderCount()))
                .toList();
    }

    private static List<FormalTradingViewSnapshot.WorkingOrder> toWorkingOrders(
            PlayerWorkingOrdersFacts facts) {
        return facts.workingOrders().stream()
                .map(order -> new FormalTradingViewSnapshot.WorkingOrder(
                        order.orderId(), order.side(), order.orderType(), order.status(),
                        order.price(), order.originalVolume(), order.remainingVolume(),
                        order.sequence(), order.timestamp(), order.placementTick()))
                .toList();
    }

    private static List<FormalTradingViewSnapshot.CandleView> captureCandles(
            CandlePatternTracker.State state) {
        List<FormalTradingViewSnapshot.CandleView> result = new ArrayList<>();
        // The tracker retains only a bounded suffix of closed candles. Recover
        // each candle's absolute bucket from the current bucket and suffix size.
        int closedCount = state.closedCandles().size();
        int firstClosedBucket = state.bucket() - closedCount;
        int bucket = firstClosedBucket;
        for (CandlePatternAnalyzer.Candle candle : state.closedCandles()) {
            result.add(new FormalTradingViewSnapshot.CandleView(
                    bucket++, candle.open(), candle.high(), candle.low(), candle.close(),
                    Math.max(0L, (long) candle.volume()), true));
        }
        if (state.bucket() >= 0) {
            result.add(new FormalTradingViewSnapshot.CandleView(
                    state.bucket(), state.open(), state.high(), state.low(), state.close(),
                    state.volume(), false));
        }
        return List.copyOf(result);
    }

    private static List<FormalTradingViewSnapshot.CandleView> captureCandles(
            List<PublicMarketFactFrame.CandleFacts> facts) {
        return facts.stream()
                .map(candle -> new FormalTradingViewSnapshot.CandleView(
                        candle.bucket(), candle.open(), candle.high(), candle.low(), candle.close(),
                        candle.volume(), candle.closed()))
                .toList();
    }

    private static PublicEventsProjection capturePublicEvents(StockMarketModel model) {
        List<FormalTradingViewSnapshot.PublicEvent> result = new ArrayList<>();
        var facts = model.capturePublicMarketEventFacts();
        if (facts.availability() == FactAvailability.UNAVAILABLE) {
            return new PublicEventsProjection(FactAvailability.UNAVAILABLE, List.of());
        }
        if (facts.hasActiveEvent()) {
            result.add(new FormalTradingViewSnapshot.PublicEvent(
                    "ACTIVE", facts.activeTitle(), facts.activeDescription(),
                    facts.activeTick(), facts.activePhase(), true));
        }
        List<String> history = facts.recentHistory();
        int start = Math.max(0, history.size() - EVENT_HISTORY_LIMIT);
        for (int index = history.size() - 1; index >= start; index--) {
            result.add(new FormalTradingViewSnapshot.PublicEvent(
                    "HISTORY", "市場事件紀錄", history.get(index), model.getTimeStep(), 0, false));
        }
        return new PublicEventsProjection(FactAvailability.AVAILABLE, List.copyOf(result));
    }

    private static List<FormalTradingViewSnapshot.ParticipantView> captureParticipants(
            StockMarketModel model) {
        return model.capturePublicParticipantFacts().stream()
                .map(facts -> new FormalTradingViewSnapshot.ParticipantView(
                        facts.participantId(), facts.displayName(), facts.category(),
                        facts.publicDescription(), facts.scope()))
                .toList();
    }

    private record PublicEventsProjection(
            FactAvailability availability,
            List<FormalTradingViewSnapshot.PublicEvent> events) {
    }
}
