package StockMainAction.application.formal;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.intelligence.FactAvailability;
import java.util.List;
import java.util.Objects;

/**
 * Immutable, detached projection consumed by the formal trading UI.
 *
 * <p>This type deliberately contains no StockMarketModel, Trader, UserAccount,
 * Order, or other live core reference.  A snapshot is one coherent view of a
 * single session generation and simulation tick.</p>
 */
public record FormalTradingViewSnapshot(
        SessionView session,
        MarketSummary market,
        PlayerAccount account,
        List<OrderLevel> buyLevels,
        List<OrderLevel> sellLevels,
        List<WorkingOrder> workingOrders,
        List<TradeView> playerTrades,
        List<CandleView> candles,
        List<PublicEvent> publicEvents,
        List<ParticipantView> participants,
        FactAvailability publicEventsAvailability,
        FactAvailability workingOrdersAvailability) {

    public FormalTradingViewSnapshot(
            SessionView session, MarketSummary market, PlayerAccount account,
            List<OrderLevel> buyLevels, List<OrderLevel> sellLevels,
            List<WorkingOrder> workingOrders, List<TradeView> playerTrades,
            List<CandleView> candles, List<PublicEvent> publicEvents,
            List<ParticipantView> participants) {
        this(session, market, account, buyLevels, sellLevels, workingOrders,
                playerTrades, candles, publicEvents, participants,
                FactAvailability.AVAILABLE, FactAvailability.AVAILABLE);
    }

    public FormalTradingViewSnapshot(
            SessionView session, MarketSummary market, PlayerAccount account,
            List<OrderLevel> buyLevels, List<OrderLevel> sellLevels,
            List<WorkingOrder> workingOrders, List<TradeView> playerTrades,
            List<CandleView> candles, List<PublicEvent> publicEvents,
            List<ParticipantView> participants,
            FactAvailability publicEventsAvailability) {
        this(session, market, account, buyLevels, sellLevels, workingOrders,
                playerTrades, candles, publicEvents, participants,
                publicEventsAvailability, FactAvailability.AVAILABLE);
    }

    public FormalTradingViewSnapshot {
        session = Objects.requireNonNull(session, "session");
        market = Objects.requireNonNull(market, "market");
        account = Objects.requireNonNull(account, "account");
        buyLevels = immutable(buyLevels, "buyLevels");
        sellLevels = immutable(sellLevels, "sellLevels");
        workingOrders = immutable(workingOrders, "workingOrders");
        playerTrades = immutable(playerTrades, "playerTrades");
        candles = immutable(candles, "candles");
        publicEvents = immutable(publicEvents, "publicEvents");
        participants = immutable(participants, "participants");
        publicEventsAvailability = Objects.requireNonNull(
                publicEventsAvailability, "publicEventsAvailability");
        workingOrdersAvailability = Objects.requireNonNull(
                workingOrdersAvailability, "workingOrdersAvailability");
        if (workingOrdersAvailability == FactAvailability.UNAVAILABLE && !workingOrders.isEmpty()) {
            throw new IllegalArgumentException("unavailable player orders cannot expose partial values");
        }
    }

    public long generation() { return session.generation(); }
    public int tick() { return session.tick(); }

    private static <T> List<T> immutable(List<T> values, String name) {
        Objects.requireNonNull(values, name);
        return List.copyOf(values);
    }

    public record SessionView(long generation, int tick, long clockMillis, String symbol) {
        public SessionView {
            if (generation <= 0 || tick < 0 || clockMillis < 0) {
                throw new IllegalArgumentException("invalid session view");
            }
            symbol = requireText(symbol, "symbol");
        }
    }

    public record MarketSummary(
            double price,
            double previousPrice,
            double priceChange,
            double priceChangePercent,
            int totalVolume,
            int lastTradeVolume,
            double bestBid,
            long bestBidVolume,
            double bestAsk,
            long bestAskVolume,
            double tickSize,
            FactAvailability bidAvailability,
            FactAvailability askAvailability,
            FactAvailability tickSizeAvailability,
            double sma,
            double weightedAveragePrice,
            double volatility,
            double rsi,
            double recentTrend) {
        public MarketSummary(
                double price, double previousPrice, double priceChange,
                double priceChangePercent, int totalVolume, int lastTradeVolume,
                double bestBid, int bestBidVolume, double bestAsk, int bestAskVolume,
                double sma, double weightedAveragePrice, double volatility,
                double rsi, double recentTrend) {
            this(price, previousPrice, priceChange, priceChangePercent, totalVolume,
                    lastTradeVolume, bestBid, bestBidVolume, bestAsk, bestAskVolume,
                    0.0, FactAvailability.AVAILABLE, FactAvailability.AVAILABLE,
                    FactAvailability.UNAVAILABLE, sma, weightedAveragePrice,
                    volatility, rsi, recentTrend);
        }

        public MarketSummary {
            bidAvailability = Objects.requireNonNull(bidAvailability, "bidAvailability");
            askAvailability = Objects.requireNonNull(askAvailability, "askAvailability");
            tickSizeAvailability = Objects.requireNonNull(tickSizeAvailability, "tickSizeAvailability");
            if (!Double.isFinite(price) || price <= 0 || !Double.isFinite(previousPrice)
                    || previousPrice <= 0 || !Double.isFinite(priceChange)
                    || !Double.isFinite(priceChangePercent) || totalVolume < 0
                    || lastTradeVolume < 0 || !Double.isFinite(bestBid) || bestBid < 0
                    || bestBidVolume < 0 || !Double.isFinite(bestAsk) || bestAsk < 0
                    || bestAskVolume < 0 || !Double.isFinite(volatility)
                    || !Double.isFinite(recentTrend)) {
                throw new IllegalArgumentException("invalid market summary");
            }
            if ((bidAvailability == FactAvailability.UNAVAILABLE
                        && (bestBid != 0 || bestBidVolume != 0))
                    || (askAvailability == FactAvailability.UNAVAILABLE
                        && (bestAsk != 0 || bestAskVolume != 0))
                    || (bestBid == 0 && bestBidVolume != 0)
                    || (bestAsk == 0 && bestAskVolume != 0)
                    || (tickSizeAvailability == FactAvailability.AVAILABLE
                        ? !Double.isFinite(tickSize) || tickSize <= 0
                        : Double.compare(tickSize, 0.0) != 0)) {
                throw new IllegalArgumentException("market book values do not match availability");
            }
            if (!Double.isFinite(sma)) sma = Double.NaN;
            if (!Double.isFinite(weightedAveragePrice)) weightedAveragePrice = Double.NaN;
            if (!Double.isFinite(rsi)) rsi = Double.NaN;
        }
    }

    public record PlayerAccount(
            double availableCash,
            double frozenCash,
            double totalCash,
            int availableShares,
            int frozenShares,
            int totalShares,
            double portfolioValue,
            double averageCostPrice) {
        public PlayerAccount {
            if (!Double.isFinite(availableCash) || availableCash < 0
                    || !Double.isFinite(frozenCash) || frozenCash < 0
                    || !Double.isFinite(totalCash) || totalCash < 0
                    || availableShares < 0 || frozenShares < 0 || totalShares < 0
                    || !Double.isFinite(portfolioValue) || portfolioValue < 0
                    || !Double.isFinite(averageCostPrice) || averageCostPrice < 0) {
                throw new IllegalArgumentException("invalid player account projection");
            }
        }
    }

    public record OrderLevel(double price, long volume, int orderCount) {
        public OrderLevel {
            if (!Double.isFinite(price) || price <= 0 || volume <= 0 || orderCount <= 0) {
                throw new IllegalArgumentException("invalid order level");
            }
        }
    }

    public record WorkingOrder(
            String orderId,
            OrderSide side,
            OrderType orderType,
            OrderStatus status,
            double price,
            int originalVolume,
            int remainingVolume,
            long sequence,
            long timestamp,
            long placementTick) {
        public WorkingOrder {
            orderId = requireText(orderId, "orderId");
            side = Objects.requireNonNull(side, "side");
            orderType = Objects.requireNonNull(orderType, "orderType");
            status = Objects.requireNonNull(status, "status");
            if (!Double.isFinite(price) || price <= 0 || originalVolume <= 0
                    || remainingVolume <= 0 || remainingVolume > originalVolume
                    || sequence <= 0 || timestamp < 0 || placementTick < -1) {
                throw new IllegalArgumentException("invalid working order");
            }
        }
    }

    public record TradeView(
            String transactionId,
            OrderSide playerSide,
            double price,
            int volume,
            long timestamp,
            long simulationTick,
            String counterparty) {
        public TradeView {
            transactionId = requireText(transactionId, "transactionId");
            playerSide = Objects.requireNonNull(playerSide, "playerSide");
            if (!Double.isFinite(price) || price <= 0 || volume <= 0 || timestamp < 0) {
                throw new IllegalArgumentException("invalid trade view");
            }
            counterparty = counterparty == null || counterparty.isBlank()
                    ? "未記錄身分" : counterparty.strip();
        }
    }

    public record CandleView(
            int bucket,
            double open,
            double high,
            double low,
            double close,
            long volume,
            boolean closed) {
        public CandleView {
            if (bucket < 0 || !Double.isFinite(open) || open <= 0
                    || !Double.isFinite(high) || high < open
                    || !Double.isFinite(low) || low <= 0 || low > high
                    || !Double.isFinite(close) || close <= 0 || volume < 0) {
                throw new IllegalArgumentException("invalid candle view");
            }
        }
    }

    public record PublicEvent(
            String kind,
            String title,
            String description,
            int tick,
            int phase,
            boolean active) {
        public PublicEvent {
            kind = requireText(kind, "kind");
            title = requireText(title, "title");
            description = description == null ? "" : description.strip();
            if (tick < 0 || phase < 0) throw new IllegalArgumentException("invalid public event");
        }
    }

    public record ParticipantView(
            String participantId,
            String displayName,
            String category,
            String publicDescription,
            StockMainAction.model.intelligence.PublicParticipantFacts.Scope scope) {
        public ParticipantView(
                String participantId, String displayName, String category, String publicDescription) {
            this(participantId, displayName, category, publicDescription,
                    StockMainAction.model.intelligence.PublicParticipantFacts.Scope
                            .CURRENT_SESSION_PUBLIC_IDENTITY);
        }

        public ParticipantView {
            participantId = requireText(participantId, "participantId");
            displayName = requireText(displayName, "displayName");
            category = requireText(category, "category");
            publicDescription = publicDescription == null ? "" : publicDescription.strip();
            scope = Objects.requireNonNull(scope, "scope");
            if (scope == StockMainAction.model.intelligence.PublicParticipantFacts.Scope.STATIC_WORLD_ROSTER
                    && !publicDescription.isEmpty()) {
                throw new IllegalArgumentException("static roster entries cannot expose descriptions");
            }
        }
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
