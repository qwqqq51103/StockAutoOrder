package StockMainAction.model.core;

import StockMainAction.model.CareerTransactionHistoryCapturePermit;
import StockMainAction.model.CareerTransactionHistoryOwnerSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.time.Clock;
import java.util.Objects;

/**
 * 完整整合版交易記錄類 - 支持限價單和市價單的詳細記錄 保持與原有系統的完全兼容性，同時增加市價單增強功能
 */
public class Transaction {

    /**
     * 交易類型枚舉
     */
    public enum TransactionType {
        LIMIT_ORDER("限價單"),
        MARKET_ORDER("市價單"),
        FOK_ORDER("FOK單");

        private final String displayName;

        TransactionType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    /**
     * 市價單填單記錄 - 記錄每筆部分成交的詳細信息
     */
    public static class FillRecord {

        private double price;           // 成交價格
        private int volume;            // 成交數量
        private String counterpartyType; // 對手方類型
        private long timestamp;        // 成交時間戳
        private int orderBookDepth;    // 當時訂單簿深度位置

        public FillRecord(double price, int volume, String counterpartyType, int orderBookDepth) {
            this(price, volume, counterpartyType, orderBookDepth, Clock.systemUTC());
        }

        FillRecord(double price, int volume, String counterpartyType, int orderBookDepth, Clock clock) {
            this.price = price;
            this.volume = volume;
            this.counterpartyType = counterpartyType;
            this.orderBookDepth = orderBookDepth;
            this.timestamp = Objects.requireNonNull(clock, "clock").millis();
        }

        private FillRecord(double price, int volume, String counterpartyType,
                long timestamp, int orderBookDepth) {
            this.price = price;
            this.volume = volume;
            this.counterpartyType = counterpartyType;
            this.timestamp = timestamp;
            this.orderBookDepth = orderBookDepth;
        }

        // Getters
        public double getPrice() {
            return price;
        }

        public int getVolume() {
            return volume;
        }

        public String getCounterpartyType() {
            return counterpartyType;
        }

        public long getTimestamp() {
            return timestamp;
        }

        public int getOrderBookDepth() {
            return orderBookDepth;
        }

        public double getTotalValue() {
            return price * volume;
        }

        @Override
        public String toString() {
            return String.format("%.2f×%d股(對手:%s,深度:%d)",
                    price, volume, counterpartyType, orderBookDepth);
        }
    }

    // === 原有屬性（保持完全兼容） ===
    private String id;
    private Order buyOrder;
    private Order sellOrder;
    private String buyerName;
    private String sellerName;
    /** Stable detached participant metadata for historical records without live orders. */
    private String restoredBuyerId;
    private String restoredSellerId;
    private String restoredBuyerAccountId;
    private String restoredSellerAccountId;

    /** Called by the matching engine before publishing a committed fill. */
    void captureParticipants(Order buy, Order sell) {
        buyOrder = Objects.requireNonNull(buy, "buy");
        sellOrder = Objects.requireNonNull(sell, "sell");
        buyerName = buy.getTrader().getDisplayName();
        sellerName = sell.getTrader().getDisplayName();
    }

    public String getBuyerName() { return participantName(true); }
    public String getSellerName() { return participantName(false); }

    private String participantName(boolean buyer) {
        String recorded = buyer ? buyerName : sellerName;
        if (recorded != null) return recorded;
        Trader trader = buyer ? getBuyer() : getSeller();
        if (trader != null) return trader.getDisplayName();
        // Legacy market records only retained categories; never invent a missing individual ID.
        if (isMarketOrder) {
            if (buyer == buyerInitiated) return Trader.displayType(initiatingTraderType);
            if (fillRecords != null && !fillRecords.isEmpty()) return fillRecords.stream()
                    .map(fill -> Trader.displayType(fill.getCounterpartyType())).distinct()
                    .collect(java.util.stream.Collectors.joining("、"));
        }
        String restored = buyer ? restoredBuyerId : restoredSellerId;
        return restored == null ? "未記錄身分（舊資料）" : restored;
    }
    private double price;
    private int volume;
    private long timestamp;
    private String matchingMode;
    private boolean buyerInitiated;

    // === 新增：交易類型和市價單相關屬性 ===
    private TransactionType transactionType;
    private boolean isMarketOrder;
    private String initiatingTraderType;        // 發起交易的交易者類型
    private String orderType;                   // MARKET_BUY, MARKET_SELL, LIMIT_BUY, LIMIT_SELL

    // 市價單特有屬性
    private double estimatedPrice;              // 預估價格（市價單下單時的參考價）
    private double averagePrice;                // 平均成交價（市價單可能多次填單）
    private double slippage;                    // 滑價（實際均價與預估價的差異）
    private double slippagePercentage;          // 滑價百分比
    private int requestedVolume;                // 請求交易量（市價單原始請求）
    private int actualVolume;                   // 實際成交量
    private boolean fullyFilled;                // 是否完全成交
    private String failureReason;               // 失敗或部分成交原因
    private long executionStartTime;            // 執行開始時間
    private long executionEndTime;              // 執行結束時間

    // 詳細填單記錄（主要用於市價單）
    private List<FillRecord> fillRecords;
    private final Clock clock;

    // 市場狀態信息
    private double preTradePrice;               // 交易前股價
    private double postTradePrice;              // 交易後股價
    private int availableDepth;                 // 可用訂單簿深度
    /** Simulation tick at which the matching engine published this record. */
    private long simulationTick = -1;

    private Transaction(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.fillRecords = new ArrayList<>();
    }

    // === 原有構造函數（保持完全兼容） ===
    public Transaction(String id, Order buyOrder, Order sellOrder,
            double price, int volume, long timestamp) {
        this(id, buyOrder, sellOrder, price, volume, timestamp, Clock.systemUTC());
    }

    public Transaction(String id, Order buyOrder, Order sellOrder,
            double price, int volume, long timestamp, Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.id = id;
        this.buyOrder = buyOrder;
        this.sellOrder = sellOrder;
        this.price = price;
        this.volume = volume;
        this.timestamp = timestamp;

        // 初始化新增屬性（保持兼容性）
        this.transactionType = TransactionType.LIMIT_ORDER;
        this.isMarketOrder = false;
        this.fillRecords = new ArrayList<>();
        this.fullyFilled = true; // 限價單默認完全成交
        this.actualVolume = volume;
        this.requestedVolume = volume;
        this.averagePrice = price;
        this.executionStartTime = timestamp;
        this.executionEndTime = timestamp;
        this.estimatedPrice = price;
        this.slippage = 0.0;
        this.slippagePercentage = 0.0;

        // 根據訂單類型設置orderType
        if (buyOrder != null && sellOrder != null) {
            if (buyOrder.isMarketOrder()) {
                this.orderType = "MARKET_BUY";
                this.transactionType = TransactionType.MARKET_ORDER;
                this.isMarketOrder = true;
            } else if (sellOrder.isMarketOrder()) {
                this.orderType = "MARKET_SELL";
                this.transactionType = TransactionType.MARKET_ORDER;
                this.isMarketOrder = true;
            } else if (buyOrder.isFillOrKill() || sellOrder.isFillOrKill()) {
                this.orderType = buyOrder.isFillOrKill() ? "FOK_BUY" : "FOK_SELL";
                this.transactionType = TransactionType.FOK_ORDER;
            } else {
                this.orderType = "LIMIT_ORDER";
            }
        }
    }

    // === 新增：市價單專用構造函數 ===
    public Transaction(String id, String initiatingTraderType, String orderType,
            int requestedVolume, double estimatedPrice, double preTradePrice) {
        this(id, initiatingTraderType, orderType, requestedVolume, estimatedPrice,
                preTradePrice, Clock.systemUTC());
    }

    public Transaction(String id, String initiatingTraderType, String orderType,
            int requestedVolume, double estimatedPrice, double preTradePrice, Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.id = id;
        this.initiatingTraderType = initiatingTraderType;
        this.orderType = orderType;
        this.requestedVolume = requestedVolume;
        this.estimatedPrice = estimatedPrice;
        this.preTradePrice = preTradePrice;
        this.timestamp = clock.millis();
        this.executionStartTime = timestamp;

        // 設置為市價單交易
        this.transactionType = TransactionType.MARKET_ORDER;
        this.isMarketOrder = true;
        this.fillRecords = new ArrayList<>();
        this.actualVolume = 0;
        this.fullyFilled = false;
        this.price = estimatedPrice; // 初始設置為預估價格
        this.volume = 0; // 將在填單時累計
        this.averagePrice = estimatedPrice;
        this.slippage = 0.0;
        this.slippagePercentage = 0.0;

        // 設置買方發起標誌
        this.buyerInitiated = "MARKET_BUY".equals(orderType);
    }

    /** Pure data used by the restore-only transaction reconstruction seam. */
    public record DetachedState(
            String id,
            long timestamp,
            long ageMillisAtCapture,
            double price,
            int volume,
            String orderType,
            String transactionType,
            String initiatingTraderType,
            double estimatedPrice,
            double averagePrice,
            double slippage,
            double slippagePercentage,
            int requestedVolume,
            int actualVolume,
            boolean fullyFilled,
            String failureReason,
            double preTradePrice,
            double postTradePrice,
            boolean buyerInitiated,
            String matchingMode,
            long simulationTick,
            String buyerId,
            String sellerId,
            String buyerAccountId,
            String sellerAccountId) {
        public DetachedState {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("transaction id is required");
            if (!Double.isFinite(price) || !Double.isFinite(estimatedPrice)
                    || !Double.isFinite(averagePrice) || !Double.isFinite(slippage)
                    || !Double.isFinite(slippagePercentage) || !Double.isFinite(preTradePrice)
                    || !Double.isFinite(postTradePrice) || volume < 0 || requestedVolume < 0
                    || actualVolume < 0 || ageMillisAtCapture < -1 || simulationTick < -1) {
                throw new IllegalArgumentException("invalid detached transaction state");
            }
        }
    }

    /**
     * Reconstructs journal data without replaying a match, settlement, price
     * update, listener callback, or transaction attribution callback.
     */
    public static Transaction restoreDetached(DetachedState state, Clock clock) {
        Objects.requireNonNull(state, "state");
        Clock restoreClock = Objects.requireNonNull(clock, "clock");
        long restoredTimestamp = state.timestamp();
        if (state.ageMillisAtCapture() >= 0) {
            long now = restoreClock.millis();
            restoredTimestamp = now < state.ageMillisAtCapture()
                    ? Long.MIN_VALUE : now - state.ageMillisAtCapture();
        }
        boolean market = state.orderType() != null
                && state.orderType().toUpperCase(java.util.Locale.ROOT).contains("MARKET");
        Transaction transaction = market
                ? new Transaction(state.id(), state.initiatingTraderType(), state.orderType(),
                        state.requestedVolume(), state.estimatedPrice(), state.preTradePrice(), restoreClock)
                : new Transaction(state.id(), null, null, state.price(), state.volume(),
                        restoredTimestamp, restoreClock);
        transaction.timestamp = restoredTimestamp;
        transaction.price = state.price();
        transaction.volume = state.volume();
        transaction.orderType = state.orderType();
        transaction.transactionType = state.transactionType() == null
                ? (market ? TransactionType.MARKET_ORDER : TransactionType.LIMIT_ORDER)
                : TransactionType.valueOf(state.transactionType());
        transaction.isMarketOrder = market || transaction.transactionType == TransactionType.MARKET_ORDER;
        transaction.initiatingTraderType = state.initiatingTraderType();
        transaction.estimatedPrice = state.estimatedPrice();
        transaction.averagePrice = state.averagePrice();
        transaction.slippage = state.slippage();
        transaction.slippagePercentage = state.slippagePercentage();
        transaction.requestedVolume = state.requestedVolume();
        transaction.actualVolume = state.actualVolume();
        transaction.fullyFilled = state.fullyFilled();
        transaction.failureReason = state.failureReason();
        transaction.preTradePrice = state.preTradePrice();
        transaction.postTradePrice = state.postTradePrice();
        transaction.buyerInitiated = state.buyerInitiated();
        transaction.matchingMode = state.matchingMode();
        transaction.simulationTick = state.simulationTick();
        transaction.restoredBuyerId = normalize(state.buyerId());
        transaction.restoredSellerId = normalize(state.sellerId());
        transaction.restoredBuyerAccountId = normalize(state.buyerAccountId());
        transaction.restoredSellerAccountId = normalize(state.sellerAccountId());
        transaction.fillRecords = new ArrayList<>();
        return transaction;
    }

    /** Exact restore-only factory for the private detached Career history seam. */
    static Transaction restoreCareerHistoryValue(
            CareerTransactionHistoryOwnerSnapshot.TransactionValue value,
            Order restoredBuyOrder, Order restoredSellOrder, Clock targetClock) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(restoredBuyOrder, "restoredBuyOrder");
        Objects.requireNonNull(restoredSellOrder, "restoredSellOrder");
        Transaction transaction = new Transaction(targetClock);
        transaction.id = value.transactionId();
        transaction.buyOrder = restoredBuyOrder;
        transaction.sellOrder = restoredSellOrder;
        transaction.buyerName = value.buyerName();
        transaction.sellerName = value.sellerName();
        transaction.restoredBuyerId = value.restoredBuyerId();
        transaction.restoredSellerId = value.restoredSellerId();
        transaction.restoredBuyerAccountId = value.restoredBuyerAccountId();
        transaction.restoredSellerAccountId = value.restoredSellerAccountId();
        transaction.price = value.price();
        transaction.volume = value.volume();
        transaction.timestamp = value.timestamp();
        transaction.matchingMode = value.matchingMode();
        transaction.buyerInitiated = value.buyerInitiated();
        transaction.transactionType = value.transactionType();
        transaction.isMarketOrder = value.marketOrder();
        transaction.initiatingTraderType = value.initiatingTraderType();
        transaction.orderType = value.orderType();
        transaction.estimatedPrice = value.estimatedPrice();
        transaction.averagePrice = value.averagePrice();
        transaction.slippage = value.slippage();
        transaction.slippagePercentage = value.slippagePercentage();
        transaction.requestedVolume = value.requestedVolume();
        transaction.actualVolume = value.actualVolume();
        transaction.fullyFilled = value.fullyFilled();
        transaction.failureReason = value.failureReason();
        transaction.executionStartTime = value.executionStartTime();
        transaction.executionEndTime = value.executionEndTime();
        transaction.preTradePrice = value.preTradePrice();
        transaction.postTradePrice = value.postTradePrice();
        transaction.availableDepth = value.availableDepth();
        transaction.simulationTick = value.simulationTick();
        transaction.fillRecords = new ArrayList<>(value.fills().size());
        for (CareerTransactionHistoryOwnerSnapshot.FillValue fill : value.fills()) {
            transaction.fillRecords.add(new FillRecord(fill.price(), fill.volume(),
                    fill.counterpartyType(), fill.timestamp(), fill.orderBookDepth()));
        }
        return transaction;
    }

    static boolean matchesCareerHistoryValue(Transaction transaction,
            CareerTransactionHistoryOwnerSnapshot.TransactionValue value,
            Order expectedBuyOrder, Order expectedSellOrder, Clock expectedClock) {
        if (transaction == null || value == null || expectedBuyOrder == null
                || expectedSellOrder == null || transaction.clock != expectedClock
                || transaction.buyOrder != expectedBuyOrder
                || transaction.sellOrder != expectedSellOrder
                || !Objects.equals(transaction.id, value.transactionId())
                || !Objects.equals(transaction.buyerName, value.buyerName())
                || !Objects.equals(transaction.sellerName, value.sellerName())
                || !Objects.equals(transaction.restoredBuyerId, value.restoredBuyerId())
                || !Objects.equals(transaction.restoredSellerId, value.restoredSellerId())
                || !Objects.equals(transaction.restoredBuyerAccountId,
                        value.restoredBuyerAccountId())
                || !Objects.equals(transaction.restoredSellerAccountId,
                        value.restoredSellerAccountId())
                || Double.compare(transaction.price, value.price()) != 0
                || transaction.volume != value.volume()
                || transaction.timestamp != value.timestamp()
                || !Objects.equals(transaction.matchingMode, value.matchingMode())
                || transaction.buyerInitiated != value.buyerInitiated()
                || transaction.transactionType != value.transactionType()
                || transaction.isMarketOrder != value.marketOrder()
                || !Objects.equals(transaction.initiatingTraderType,
                        value.initiatingTraderType())
                || !Objects.equals(transaction.orderType, value.orderType())
                || Double.compare(transaction.estimatedPrice, value.estimatedPrice()) != 0
                || Double.compare(transaction.averagePrice, value.averagePrice()) != 0
                || Double.compare(transaction.slippage, value.slippage()) != 0
                || Double.compare(transaction.slippagePercentage,
                        value.slippagePercentage()) != 0
                || transaction.requestedVolume != value.requestedVolume()
                || transaction.actualVolume != value.actualVolume()
                || transaction.fullyFilled != value.fullyFilled()
                || !Objects.equals(transaction.failureReason, value.failureReason())
                || transaction.executionStartTime != value.executionStartTime()
                || transaction.executionEndTime != value.executionEndTime()
                || Double.compare(transaction.preTradePrice, value.preTradePrice()) != 0
                || Double.compare(transaction.postTradePrice, value.postTradePrice()) != 0
                || transaction.availableDepth != value.availableDepth()
                || transaction.simulationTick != value.simulationTick()
                || transaction.fillRecords.size() != value.fills().size()) {
            return false;
        }
        for (int index = 0; index < value.fills().size(); index++) {
            FillRecord actual = transaction.fillRecords.get(index);
            CareerTransactionHistoryOwnerSnapshot.FillValue expected = value.fills().get(index);
            if (Double.compare(actual.price, expected.price()) != 0
                    || actual.volume != expected.volume()
                    || !Objects.equals(actual.counterpartyType, expected.counterpartyType())
                    || actual.timestamp != expected.timestamp()
                    || actual.orderBookDepth != expected.orderBookDepth()) {
                return false;
            }
        }
        return true;
    }

    // === 市價單專用方法 ===
    /**
     * 添加填單記錄（市價單用）
     */
    void addFillRecord(double fillPrice, int fillVolume, String counterpartyType, int depth) {
        FillRecord fill = new FillRecord(fillPrice, fillVolume, counterpartyType, depth, clock);
        fillRecords.add(fill);

        // 更新累計數據
        actualVolume += fillVolume;
        volume = actualVolume; // 保持原有屬性同步

        // 重新計算平均價格
        double totalValue = fillRecords.stream()
                .mapToDouble(FillRecord::getTotalValue)
                .sum();
        if (actualVolume > 0) {
            averagePrice = totalValue / actualVolume;
            price = averagePrice; // 保持原有屬性同步
        }
    }

    /**
     * 完成市價單交易記錄
     */
    void completeMarketOrderTransaction(double postTradePrice, int availableDepth, String failureReason) {
        this.executionEndTime = clock.millis();
        this.postTradePrice = postTradePrice;
        this.availableDepth = availableDepth;
        this.failureReason = failureReason;
        this.fullyFilled = (actualVolume == requestedVolume);

        // 計算滑價
        if (actualVolume > 0 && estimatedPrice > 0) {
            this.slippage = averagePrice - estimatedPrice;
            this.slippagePercentage = (slippage / estimatedPrice) * 100;
        }
    }

    /**
     * 獲取交易執行時間（毫秒）
     */
    public long getExecutionTimeMs() {
        return executionEndTime - executionStartTime;
    }

    /**
     * 獲取填單次數
     */
    public int getFillCount() {
        return fillRecords.size();
    }

    /**
     * 獲取最佳成交價格（市價單用）
     */
    public double getBestFillPrice() {
        if (fillRecords.isEmpty()) {
            return price;
        }

        if ("MARKET_BUY".equals(orderType)) {
            return fillRecords.stream().mapToDouble(FillRecord::getPrice).min().orElse(price);
        } else {
            return fillRecords.stream().mapToDouble(FillRecord::getPrice).max().orElse(price);
        }
    }

    /**
     * 獲取最差成交價格（市價單用）
     */
    public double getWorstFillPrice() {
        if (fillRecords.isEmpty()) {
            return price;
        }

        if ("MARKET_BUY".equals(orderType)) {
            return fillRecords.stream().mapToDouble(FillRecord::getPrice).max().orElse(price);
        } else {
            return fillRecords.stream().mapToDouble(FillRecord::getPrice).min().orElse(price);
        }
    }

    /**
     * 獲取價格分布摘要
     */
    public String getPriceDistributionSummary() {
        if (!isMarketOrder || fillRecords.isEmpty()) {
            return String.format("單一價格: %.2f", price);
        }

        double bestPrice = getBestFillPrice();
        double worstPrice = getWorstFillPrice();
        double priceSpread = Math.abs(worstPrice - bestPrice);

        return String.format("價格分布: %.2f~%.2f (價差%.2f)",
                bestPrice, worstPrice, priceSpread);
    }

    /**
     * 生成詳細的交易描述
     */
    public String getDetailedDescription() {
        StringBuilder desc = new StringBuilder();

        if (isMarketOrder) {
            desc.append(String.format("%s %s: %d/%d股 @均價%.2f",
                    transactionType.getDisplayName(),
                    orderType.contains("BUY") ? "買入" : "賣出",
                    actualVolume, requestedVolume, averagePrice));

            if (Math.abs(slippagePercentage) > 0.01) {
                desc.append(String.format(" (滑價%.2f%%)", slippagePercentage));
            }

            if (fillRecords.size() > 1) {
                desc.append(String.format(" [%d次填單]", fillRecords.size()));
            }
        } else {
            desc.append(String.format("%s: %d股 @%.2f",
                    transactionType.getDisplayName(), volume, price));

            if (buyOrder != null && sellOrder != null) {
                desc.append(String.format(" (%s→%s)",
                        getTraderTypeDisplay(buyOrder.getTrader().getTraderType()),
                        getTraderTypeDisplay(sellOrder.getTrader().getTraderType())));
            }
        }

        return desc.toString();
    }

    /**
     * 交易者類型顯示轉換
     */
    private String getTraderTypeDisplay(String traderType) {
        switch (traderType) {
            case "RETAIL_INVESTOR":
                return "散戶";
            case "MAIN_FORCE":
                return "主力";
            case "PERSONAL":
                return "個人";
            case "MarketBehavior":
                return "市場";
            default:
                return traderType;
        }
    }

    // === 原有的 Getter 和 Setter 方法（保持完全兼容） ===
    public String getId() {
        return id;
    }

    public Order getBuyOrder() {
        return buyOrder;
    }

    public Order getSellOrder() {
        return sellOrder;
    }

    public Trader getBuyer() {
        if (buyOrder != null) {
            return buyOrder.getTrader();
        }
        // 如果是市價賣單，返回null（因為沒有特定的買方）
        return null;
    }

    public Trader getSeller() {
        if (sellOrder != null) {
            return sellOrder.getTrader();
        }
        // 如果是市價買單，返回null（因為沒有特定的賣方）
        return null;
    }

    public String getRestoredBuyerId() { return restoredBuyerId; }
    public String getRestoredSellerId() { return restoredSellerId; }
    public String getRestoredBuyerAccountId() { return restoredBuyerAccountId; }
    public String getRestoredSellerAccountId() { return restoredSellerAccountId; }

    public double getPrice() {
        return price;
    }

    public int getVolume() {
        return volume;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getMatchingMode() {
        return matchingMode;
    }

    void setMatchingMode(String mode) {
        this.matchingMode = mode;
    }

    public boolean isBuyerInitiated() {
        return buyerInitiated;
    }

    void setBuyerInitiated(boolean initiated) {
        this.buyerInitiated = initiated;
    }

    // === 新增的 Getter 和 Setter 方法 ===
    public TransactionType getTransactionType() {
        return transactionType;
    }

    public boolean isMarketOrder() {
        return isMarketOrder;
    }

    public String getInitiatingTraderType() {
        return initiatingTraderType;
    }

    public String getOrderType() {
        return orderType;
    }

    public double getEstimatedPrice() {
        return estimatedPrice;
    }

    public double getAveragePrice() {
        return averagePrice;
    }

    public double getSlippage() {
        return slippage;
    }

    public double getSlippagePercentage() {
        return slippagePercentage;
    }

    public int getRequestedVolume() {
        return requestedVolume;
    }

    public int getActualVolume() {
        return actualVolume;
    }

    public boolean isFullyFilled() {
        return fullyFilled;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public List<FillRecord> getFillRecords() {
        return new ArrayList<>(fillRecords);
    }

    /**
     * Returns a detached value copy for the trusted Career transaction-history owner.
     * The owner permit binds this exact transaction and its two embedded orders.
     */
    public CareerTransactionHistoryOwnerSnapshot.TransactionValue
            copyCareerHistoryOwnerValue(
                    CareerTransactionHistoryCapturePermit.TransactionCopyPermit permit) {
        Objects.requireNonNull(permit, "permit");
        CareerTransactionHistoryCapturePermit.ParticipantBindings participants =
                permit.consumeFor(this, buyOrder, sellOrder);
        List<CareerTransactionHistoryOwnerSnapshot.FillValue> fills = new ArrayList<>();
        for (FillRecord fill : fillRecords) {
            fills.add(new CareerTransactionHistoryOwnerSnapshot.FillValue(
                    fill.getPrice(), fill.getVolume(), fill.getCounterpartyType(),
                    fill.getTimestamp(), fill.getOrderBookDepth()));
        }
        return new CareerTransactionHistoryOwnerSnapshot.TransactionValue(
                id, buyerName, sellerName, restoredBuyerId, restoredSellerId,
                restoredBuyerAccountId, restoredSellerAccountId, price, volume, timestamp,
                matchingMode, buyerInitiated, transactionType, isMarketOrder,
                initiatingTraderType, orderType, estimatedPrice, averagePrice, slippage,
                slippagePercentage, requestedVolume, actualVolume, fullyFilled, failureReason,
                executionStartTime, executionEndTime, preTradePrice, postTradePrice,
                availableDepth, simulationTick,
                copyOrderValue(buyOrder, participants.buyer()),
                copyOrderValue(sellOrder, participants.seller()), fills);
    }

    private static CareerTransactionHistoryOwnerSnapshot.OrderValue copyOrderValue(
            Order order, CareerTransactionHistoryOwnerSnapshot.ParticipantReference participant) {
        Trader trader = Objects.requireNonNull(order, "order").getTrader();
        Objects.requireNonNull(trader, "order.trader");
        return new CareerTransactionHistoryOwnerSnapshot.OrderValue(
                order.getId(), order.getSide(), order.getOrderType(), order.getPrice(),
                order.getOriginalVolume(), order.getVolume(), order.getTimestamp(),
                order.getSequence(), order.getLogicalPlacementTick(), order.isSimulation(),
                order.getStatus(), trader.getTraderType(), trader.getDisplayName(), participant);
    }

    public double getPreTradePrice() {
        return preTradePrice;
    }

    public double getPostTradePrice() {
        return postTradePrice;
    }

    public int getAvailableDepth() {
        return availableDepth;
    }

    public long getExecutionStartTime() {
        return executionStartTime;
    }

    public long getExecutionEndTime() {
        return executionEndTime;
    }

    /**
     * Returns the logical simulation tick bound by StockMarketModel when the
     * committed fill is published.  Legacy records may return {@code -1}.
     */
    public long getSimulationTick() {
        return simulationTick;
    }

    /** Metadata seam; it never changes transaction semantics. */
    public void bindSimulationTick(long tick) {
        if (tick < 0) throw new IllegalArgumentException("simulation tick must not be negative");
        if (simulationTick >= 0 && simulationTick != tick) {
            throw new IllegalStateException("transaction simulation tick is already bound");
        }
        simulationTick = tick;
    }

    /**
     * 判斷是否為成功的交易
     */
    public boolean isSuccessful() {
        return actualVolume > 0;
    }

    /**
     * 獲取成交率（百分比）
     */
    public double getFillRate() {
        if (requestedVolume <= 0) {
            return 0.0;
        }
        return (double) actualVolume / requestedVolume * 100.0;
    }

    /**
     * 獲取總成交金額
     */
    public double getTotalValue() {
        if (isMarketOrder && !fillRecords.isEmpty()) {
            return fillRecords.stream().mapToDouble(FillRecord::getTotalValue).sum();
        }
        return price * volume;
    }

    /**
     * 覆寫toString方法，提供更豐富的信息
     */
    @Override
    public String toString() {
        if (isMarketOrder) {
            return String.format("Transaction[%s] %s: %d/%d股@%.2f 滑價%.2f%% [%dms]",
                    id.substring(0, Math.min(8, id.length())),
                    orderType,
                    actualVolume,
                    requestedVolume,
                    averagePrice,
                    slippagePercentage,
                    getExecutionTimeMs()
            );
        } else {
            return String.format("Transaction[%s] %s: %d股@%.2f %s",
                    id.substring(0, Math.min(8, id.length())),
                    transactionType.getDisplayName(),
                    volume,
                    price,
                    matchingMode != null ? matchingMode : ""
            );
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
