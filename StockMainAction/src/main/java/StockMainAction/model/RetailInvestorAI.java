package StockMainAction.model;

import StockMainAction.model.user.UserAccount;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Trader;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.BotRiskManager;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.OrderAgeTracker;
import StockMainAction.model.strategy.StrategyExecutionResult;
import java.util.function.UnaryOperator;
import java.util.Random;
import java.time.Clock;
import java.text.DecimalFormat;
import StockMainAction.model.random.DeterministicRandom;
import StockMainAction.util.logging.MarketLogger;
import StockMainAction.util.logging.DecisionFactorLogger;
import StockMainAction.model.core.Transaction;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI散戶行為，實現 Trader 接口，自動輸入下單金額
 */
public class RetailInvestorAI implements Trader {

    private final Random random;
    private final Random randProfile; // 每位散戶專屬隨機源（由 traderID 決定）
    private boolean careerProfileRandomTransferred;
    private double buyThreshold = 0.95; // 調低門檻以增加買入機會
    private double sellThreshold = 3.5; // 調低門檻以增加賣出機會
    private boolean ignoreThreshold = false;
    private String traderID; // 散戶的唯一標識符
    private final double initialCash; // 新增：每位散戶的初始資金
    private UserAccount account;
    private OrderBook orderBook; // 亦可在 makeDecision 時指定
    private Stock stock;  // 股票實例
    private DecimalFormat decimalFormat = new DecimalFormat("#,##0.00"); // 格式化價格顯示
    enum MarketLogLevel {
        DEBUG,
        DEBUG_THROTTLED,
        INFO,
        WARN,
        ERROR
    }

    private final StockMarketModel diagnosticOwnerModel;
    private final RetailInvestorAIMarketLogger logger;

    /** Routes this actor's diagnostics through its constructor-captured model owner. */
    private final class RetailInvestorAIMarketLogger {
        private void debug(String message, String category) {
            write(MarketLogLevel.DEBUG, message, category, null, 0L);
        }

        private void debugThrottled(String message, String category, String key, long intervalMs) {
            write(MarketLogLevel.DEBUG_THROTTLED, message, category, key, intervalMs);
        }

        private void info(String message, String category) {
            write(MarketLogLevel.INFO, message, category, null, 0L);
        }

        private void warn(String message, String category) {
            write(MarketLogLevel.WARN, message, category, null, 0L);
        }

        private void error(String message, String category) {
            write(MarketLogLevel.ERROR, message, category, null, 0L);
        }

        private void write(
                MarketLogLevel level,
                String message,
                String category,
                String throttleKey,
                long throttleIntervalMs) {
            StockMarketModel owner = diagnosticOwnerModel;
            if (owner == null) {
                writeGeneralMarketLog(level, message, category, throttleKey, throttleIntervalMs);
                return;
            }
            owner.recordRetailInvestorAIMarketLog(
                    RetailInvestorAI.this, level, message, category,
                    throttleKey, throttleIntervalMs);
        }
    }

    private static void writeGeneralMarketLog(
            MarketLogLevel level,
            String message,
            String category,
            String throttleKey,
            long throttleIntervalMs) {
        MarketLogger generalLogger = MarketLogger.getInstance();
        switch (level) {
            case DEBUG:
                generalLogger.debug(message, category);
                break;
            case DEBUG_THROTTLED:
                generalLogger.debugThrottled(
                        message, category, throttleKey, throttleIntervalMs);
                break;
            case INFO:
                generalLogger.info(message, category);
                break;
            case WARN:
                generalLogger.warn(message, category);
                break;
            case ERROR:
                generalLogger.error(message, category);
                break;
            default:
                throw new IllegalArgumentException("Unsupported RetailInvestorAI log level");
        }
    }


    private void logOptionalFailure(Exception ex) {
        logger.debugThrottled("散戶策略選配訊號降級：" + ex.getMessage(),
                "STRATEGY_FALLBACK", "retail", 60_000);
    }
    private StockMarketModel model;

    // 訂單管理相關
    private final OrderAgeTracker orderAges;
    private final Clock orderAgeClock;
    private final java.util.Map<String, Integer> botOrderTicks = new java.util.HashMap<>();
    private volatile String botExecutionStatus = "尚未決策";
    public String getBotExecutionStatus() { return botExecutionStatus; }

    /** Read-only logical cooldown state for the Phase 2F.2A capture seam. */
    public int getCooldownStepsForSnapshot() { return Math.max(0, cooldownSteps); }

    /** Read-only logical last-trade tick for the Phase 2F.2A capture seam. */
    public int getLastTradeStepForSnapshot() { return lastTradeStep < 0 ? -1 : lastTradeStep; }

    /** Read-only bounded loss counter for the Phase 2F.2A capture seam. */
    public int getConsecutiveLossesForSnapshot() { return Math.max(0, consecutiveLosses); }

    /** Read-only trailing reference used by the existing retail risk logic. */
    public double getPeakPriceSinceEntryForSnapshot() { return Math.max(0.0, peakPriceSinceEntry); }

    /** Relative order-age state; absolute Clock timestamps never leave the owner. */
    public Map<String, Long> captureOrderAgesForSnapshot(long captureClockMillis) {
        return orderAges.captureAgesAt(captureClockMillis);
    }

    final boolean usesCareerOrderAgeClock(StockMarketModel expectedModel,
            Clock expectedClock) {
        return model == expectedModel && orderAgeClock == expectedClock;
    }

    final boolean usesSystemUtcOrderAgeClock() {
        return orderAgeClock.getClass() == Clock.systemUTC().getClass()
                && orderAgeClock.getZone().equals(java.time.ZoneOffset.UTC);
    }

    final Map<String, Long> captureCareerOrderAgeMapFromRoot(
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerActorOrderAgeOwnerCapturePermit rootPermit,
            CareerActorOrderAgeOwnerSnapshot.CaptureIdentity identity) {
        if (model == null) {
            throw new IllegalStateException("Retail Career order-age owner is unavailable");
        }
        return model.captureCareerActorOrderAgeMapFromActor(
                rootPermit, identity, this, orderAges);
    }

    /** Logical order-lifetime ticks used by the existing bot order manager. */
    public Map<String, Long> captureBotOrderTicksForSnapshot() {
        return botOrderTicks.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        entry -> (long) Math.max(0, entry.getValue())));
    }

    /** Logical cadence counter used by the existing cancellation check. */
    public int getOrderManagementCounterForSnapshot() {
        return Math.max(0, orderCancelCounter);
    }

    /** Restore-only continuation seam for retail and PersonalAI owners. */
    public void restoreContinuationState(
            int restoredCooldownSteps,
            int restoredLastTradeStep,
            double restoredAverageCostPrice,
            double restoredRealizedPnl,
            int restoredConsecutiveLosses,
            double restoredPeakPriceSinceEntry,
            long restoredOrderManagementCounter,
            Map<String, Long> restoredOrderAges,
            Map<String, Long> restoredBotOrderTicks,
            long restoreClockMillis) {
        if (model != null) model.assertRestoreMutationAllowed();
        if (restoredCooldownSteps < 0 || restoredConsecutiveLosses < 0
                || restoredOrderManagementCounter < 0
                || restoredOrderManagementCounter > Integer.MAX_VALUE
                || !Double.isFinite(restoredAverageCostPrice)
                || !Double.isFinite(restoredRealizedPnl)
                || !Double.isFinite(restoredPeakPriceSinceEntry)
                || restoredAverageCostPrice < 0 || restoredPeakPriceSinceEntry < 0) {
            throw new IllegalArgumentException("invalid retail continuation state");
        }
        orderAges.restoreAgesAt(restoreClockMillis,
                restoredOrderAges == null ? Map.of() : restoredOrderAges);
        botOrderTicks.clear();
        if (restoredBotOrderTicks != null) {
            for (Map.Entry<String, Long> entry : restoredBotOrderTicks.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank()
                        || entry.getValue() == null || entry.getValue() < 0
                        || entry.getValue() > Integer.MAX_VALUE) {
                    throw new IllegalArgumentException("invalid bot order placement tick");
                }
                botOrderTicks.put(entry.getKey(), entry.getValue().intValue());
            }
        }
        cooldownSteps = restoredCooldownSteps;
        lastTradeStep = restoredLastTradeStep < 0 ? -999999 : restoredLastTradeStep;
        averageCostPrice = restoredAverageCostPrice;
        realizedPnl = restoredRealizedPnl;
        consecutiveLosses = restoredConsecutiveLosses;
        peakPriceSinceEntry = restoredPeakPriceSinceEntry;
        orderCancelCounter = (int) restoredOrderManagementCounter;
    }

    final void restoreCareerOrderAgeState(Map<String, Long> orderAgesById,
            long restoreClockMillis) {
        if (model != null) model.assertRestoreMutationAllowed();
        orderAges.restoreAgesAt(restoreClockMillis,
                orderAgesById == null ? Map.of() : orderAgesById);
    }

    public void maintainBotOrders(int tick, int lifetime) {
        assertCareerDecisionMutationAdmitted();
        if (orderBook == null) return;
        List<Order> own = new ArrayList<>();
        own.addAll(orderBook.getBuyOrders().stream().filter(o -> o.getTrader() == this).toList());
        own.addAll(orderBook.getSellOrders().stream().filter(o -> o.getTrader() == this).toList());
        java.util.Set<String> activeOrderIds = own.stream()
                .map(Order::getId)
                .collect(Collectors.toSet());
        botOrderTicks.keySet().retainAll(activeOrderIds);
        if (model != null && model.isCareerSession()) {
            orderAges.retain(activeOrderIds);
        }
        for (Order order : own) {
            int created = botOrderTicks.computeIfAbsent(order.getId(), id -> tick);
            if (tick - created >= lifetime && orderBook.cancelOrder(order.getId())) {
                botOrderTicks.remove(order.getId());
                orderAges.remove(order.getId());
            }
        }
    }
    private int orderCancelCounter = 0;
    private static final int ORDER_CANCEL_INTERVAL = 30; // 每30個決策週期檢查一次
    private static final long MAX_ORDER_AGE_MS = 180000; // 3分鐘

    // 每位散戶的策略型別與風格參數
    private enum StrategyProfile { MOMENTUM, CONTRARIAN, VALUE, SCALPER, AGGRESSIVE, CONSERVATIVE, SWING }
    private final StrategyProfile profile;
    private final double riskFactor;          // 0.5 ~ 1.8，放大/縮小下單量（略強化）
    private final double marketOrderBias;     // 0.0 ~ 1.0，偏好市價單比率
    private final double fokBias;             // 0.0 ~ 0.4，偏好 FOK 的少量概率（略強化）

    // 停損和止盈價格
    private Double stopLossPrice = null;
    private Double takeProfitPrice = null;

    // === 損益/成本追蹤（讓散戶能「學會」不亂交易） ===
    private double averageCostPrice = 0.0;  // 目前持倉平均成本（簡化版）
    private double realizedPnl = 0.0;       // 已實現損益（相對於平均成本）
    private int consecutiveLosses = 0;      // 連續虧損次數（用於冷卻）
    private int lastTradeStep = -999999;    // 最近成交的 timeStep（避免過度交易）
    private int cooldownSteps = 0;          // 冷卻剩餘步數
    private double peakPriceSinceEntry = 0; // 進場後最高價（用於移動停損）

    // 風險管理參數（可由 UI/Model 動態調整）
    private double riskPerTrade = 0.03; // 每次交易使用可用資金的目標比例（例如 0.03 = 3%）

    // 快取：本 tick 使用的策略設定（避免到處 null-check）
    private transient StockMarketModel.RetailStrategyConfig retailCfgCache = null;

    /* ==== 依技術面計算掛單價的權重（可視需要調整） ==== */
    private double smaWeight = 0.50;   // 價格偏離 SMA 的影響
    private double rsiWeight = 0.30;   // RSI 超買超賣的影響
    private double volatilityWeight = 0.20;   // 波動度的影響

    /* 偏移上限（%）；避免掛到離現價過遠的位置 */
    private double maxOffsetRatio = 0.08;   // 最多 ±8%

    /**
     * 構造函數
     *
     * @param initialCash 初始現金
     * @param traderID 散戶的唯一標識符
     * @param model 市場模型
     */
    public RetailInvestorAI(double initialCash, String traderID, StockMarketModel model) {
        this(initialCash, traderID, model, new DeterministicRandom(), Clock.systemUTC());
    }

    public RetailInvestorAI(double initialCash, String traderID, StockMarketModel model, Random random) {
        this(initialCash, traderID, model, random, Clock.systemUTC());
    }

    public RetailInvestorAI(double initialCash, String traderID, StockMarketModel model,
            Random random, Clock clock) {
        this.traderID = traderID;
        this.model = model;
        this.diagnosticOwnerModel = model;
        this.logger = new RetailInvestorAIMarketLogger();
        this.random = java.util.Objects.requireNonNull(random, "random");
        this.orderAgeClock = java.util.Objects.requireNonNull(clock, "clock");
        this.orderAges = new OrderAgeTracker(orderAgeClock);
        this.randProfile = new DeterministicRandom(traderID.hashCode());
        this.initialCash = initialCash;

        // 設置隨機的買入和賣出門檻
        this.buyThreshold = 0.01 + randProfile.nextDouble() * 0.05; // 1% 到 6%
        this.sellThreshold = 0.03 + randProfile.nextDouble() * 0.09; // 3% 到 12%

        // 隨機決定該散戶是否忽略門檻（改保守：降低亂交易機率）
        this.ignoreThreshold = randProfile.nextDouble() < 0.10;

        // 初始化帳戶
        this.account = new UserAccount(initialCash, 0);

        logger.info("【散戶AI】建立成功，ID: " + traderID + "，初始資金: " + initialCash, "RETAIL_INVESTOR_INIT");

        // === 指派策略型別與風格參數（每位散戶不同且可重現） ===
        this.profile = pickProfileByHash(traderID);
        // 風格：風險、下單偏好因策略不同而異
        switch (this.profile) {
            case MOMENTUM:
                this.riskFactor = 1.35;
                this.marketOrderBias = 0.75;
                this.fokBias = 0.08;
                // 偏重動能：SMA/RSI/波動權重
                this.smaWeight = 0.30; this.rsiWeight = 0.30; this.volatilityWeight = 0.40;
                this.maxOffsetRatio = 0.06;
                break;
            case CONTRARIAN:
                this.riskFactor = 1.05;
                this.marketOrderBias = 0.35;
                this.fokBias = 0.12;
                // 逆向：更信任均線/RSI
                this.smaWeight = 0.55; this.rsiWeight = 0.35; this.volatilityWeight = 0.10;
                this.maxOffsetRatio = 0.10;
                break;
            case VALUE:
                this.riskFactor = 0.95;
                this.marketOrderBias = 0.25;
                this.fokBias = 0.18;
                // 價值：更看重均線
                this.smaWeight = 0.60; this.rsiWeight = 0.20; this.volatilityWeight = 0.20;
                this.maxOffsetRatio = 0.12;
                break;
            case SCALPER:
            default:
                this.riskFactor = 1.6;
                this.marketOrderBias = 0.85;
                this.fokBias = 0.02;
                // 剝頭皮：重視波動
                this.smaWeight = 0.20; this.rsiWeight = 0.20; this.volatilityWeight = 0.60;
                this.maxOffsetRatio = 0.04;
                break;
        }
    }

    private StrategyProfile pickProfileByHash(String id) {
        int h = Math.abs(id.hashCode());
        int mod = h % 100;
        if (mod < 25) return StrategyProfile.MOMENTUM;
        if (mod < 50) return StrategyProfile.CONTRARIAN;
        if (mod < 75) return StrategyProfile.VALUE;
        return StrategyProfile.SCALPER;
    }

    // ========== Trader 介面實作 ==========
    @Override
    public UserAccount getAccount() {
        return account;
    }

    boolean isBoundToRetailInvestorDiagnosticOwner(StockMarketModel candidate) {
        return diagnosticOwnerModel == candidate;
    }

    final boolean isBoundToCareerRetailCoreOwner(StockMarketModel candidateModel,
            OrderBook candidateOrderBook, Stock candidateStock, Clock candidateClock) {
        return model == candidateModel && diagnosticOwnerModel == candidateModel
                && orderBook == candidateOrderBook && stock == candidateStock
                && orderAgeClock == candidateClock && account != null
                && account.getClass() == UserAccount.class;
    }

    final boolean isBoundToCareerPersonalOwner(StockMarketModel candidateModel,
            UserAccount candidateAccount) {
        return model == candidateModel && diagnosticOwnerModel == candidateModel
                && orderBook == null && stock == null
                && account == candidateAccount && account != null
                && account.getClass() == UserAccount.class && usesSystemUtcOrderAgeClock();
    }

    final CareerRetailCoreOwnerSnapshot.ActorState captureCareerRetailCoreStateForOwner(
            StockMarketModel.CareerRetailCoreDecisionCapturePermit permit) {
        java.util.Objects.requireNonNull(permit, "permit").consumeFor(this);
        return captureCareerRetailCoreStateRaw();
    }

    final CareerRetailCoreOwnerSnapshot.ActorState captureCareerPersonalBaseStateForOwner(
            StockMarketModel.CareerPersonalAIDecisionCapturePermit permit) {
        java.util.Objects.requireNonNull(permit, "permit")
                .assertRetailInvestorBaseStateCaptureFor(this);
        return captureCareerRetailCoreStateRaw();
    }

    private CareerRetailCoreOwnerSnapshot.ActorState captureCareerRetailCoreStateRaw() {
        StockMarketModel.RetailStrategyConfig cachedConfig = retailCfgCache;
        return new CareerRetailCoreOwnerSnapshot.ActorState(
                careerProfileRandomTransferred,
                buyThreshold,
                sellThreshold,
                ignoreThreshold,
                profile.name(),
                riskFactor,
                marketOrderBias,
                fokBias,
                stopLossPrice,
                takeProfitPrice,
                averageCostPrice,
                realizedPnl,
                consecutiveLosses,
                lastTradeStep,
                cooldownSteps,
                peakPriceSinceEntry,
                orderCancelCounter,
                botOrderTicks,
                riskPerTrade,
                cachedConfig != null,
                cachedConfig == null ? 0 : cachedConfig.lossCooldownPerLoss,
                cachedConfig == null ? 0 : cachedConfig.minTradeWaitTicks,
                smaWeight,
                rsiWeight,
                volatilityWeight,
                maxOffsetRatio);
    }

    /** Rehydrates this actor's exact fixed Career retail decision-core owner. */
    final void restoreCareerRetailCoreStateFromModel(
            CareerRetailCoreOwnerSnapshot snapshot,
            CareerRetailCoreOwnerSnapshot.ActorState state,
            StockMarketModel.CareerRetailCoreOwnerRestorePermit permit, int ordinal) {
        java.util.Objects.requireNonNull(snapshot, "snapshot");
        java.util.Objects.requireNonNull(state, "state");
        java.util.Objects.requireNonNull(permit, "permit").consumeFor(
                this, snapshot, state, ordinal);
        restoreCareerRetailCoreState(state);
        if (!captureCareerRetailCoreStateRaw().equals(state)) {
            throw new IllegalStateException(
                    "Career retail actor core detached readback failed");
        }
    }

    /** Applies the inherited retail fields carried by the separate player owner. */
    final void restoreCareerPersonalBaseStateFromModel(
            CareerRetailCoreOwnerSnapshot.ActorState state) {
        if (getClass() != PersonalAI.class || model == null || !model.isCareerSession()) {
            throw new IllegalStateException(
                    "Career PersonalAI base state target is incompatible");
        }
        restoreCareerRetailCoreState(java.util.Objects.requireNonNull(state, "state"));
        if (!captureCareerRetailCoreStateRaw().equals(state)) {
            throw new IllegalStateException(
                    "Career PersonalAI inherited retail-state readback failed");
        }
    }

    private void restoreCareerRetailCoreState(
            CareerRetailCoreOwnerSnapshot.ActorState state) {
        if (model == null) {
            throw new IllegalStateException("Career retail actor model is unavailable");
        }
        model.assertRestoreMutationAllowed();
        StrategyProfile restoredProfile = StrategyProfile.valueOf(state.strategyProfileName());
        if (restoredProfile != profile
                || Double.compare(state.riskFactor(), riskFactor) != 0
                || Double.compare(state.marketOrderBias(), marketOrderBias) != 0
                || Double.compare(state.fokBias(), fokBias) != 0
                || !Double.isFinite(state.buyThreshold())
                || !Double.isFinite(state.sellThreshold())
                || !Double.isFinite(state.averageCostPrice())
                || state.averageCostPrice() < 0.0
                || !Double.isFinite(state.realizedPnl())
                || state.consecutiveLosses() < 0 || state.cooldownSteps() < 0
                || !Double.isFinite(state.peakPriceSinceEntry())
                || state.peakPriceSinceEntry() < 0.0 || state.orderCancelCounter() < 0
                || !Double.isFinite(state.riskPerTrade()) || state.riskPerTrade() < 0.0
                || state.riskPerTrade() > 0.5
                || !Double.isFinite(state.smaWeight()) || !Double.isFinite(state.rsiWeight())
                || !Double.isFinite(state.volatilityWeight())
                || !Double.isFinite(state.maxOffsetRatio())
                || invalidPositivePrice(state.stopLossPrice())
                || invalidPositivePrice(state.takeProfitPrice())) {
            throw new IllegalArgumentException(
                    "Career retail actor state is incompatible with the fixed actor");
        }
        for (Map.Entry<String, Integer> entry : state.botOrderTicks().entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || entry.getValue() < 0
                    || entry.getValue() > model.getTimeStep()) {
                throw new IllegalArgumentException("invalid Career retail bot-order tick state");
            }
        }
        StockMarketModel.RetailStrategyConfig currentConfig =
                model.retailStrategyConfigForActorDecision();
        if (state.retailConfigCachePresent()) {
            if (currentConfig == null
                    || currentConfig.lossCooldownPerLoss
                            != state.cachedLossCooldownPerLoss()
                    || currentConfig.minTradeWaitTicks != state.cachedMinTradeWaitTicks()) {
                throw new IllegalArgumentException(
                        "Career retail actor config cache differs from model config owner");
            }
        } else if (state.cachedLossCooldownPerLoss() != 0
                || state.cachedMinTradeWaitTicks() != 0) {
            throw new IllegalArgumentException(
                    "Career retail actor absent config cache has nonzero cached values");
        }

        careerProfileRandomTransferred = state.careerProfileRandomTransferred();
        buyThreshold = state.buyThreshold();
        sellThreshold = state.sellThreshold();
        ignoreThreshold = state.ignoreThreshold();
        stopLossPrice = state.stopLossPrice();
        takeProfitPrice = state.takeProfitPrice();
        averageCostPrice = state.averageCostPrice();
        realizedPnl = state.realizedPnl();
        consecutiveLosses = state.consecutiveLosses();
        lastTradeStep = state.lastTradeStep();
        cooldownSteps = state.cooldownSteps();
        peakPriceSinceEntry = state.peakPriceSinceEntry();
        orderCancelCounter = state.orderCancelCounter();
        botOrderTicks.clear();
        botOrderTicks.putAll(state.botOrderTicks());
        riskPerTrade = state.riskPerTrade();
        retailCfgCache = state.retailConfigCachePresent() ? currentConfig : null;
        smaWeight = state.smaWeight();
        rsiWeight = state.rsiWeight();
        volatilityWeight = state.volatilityWeight();
        maxOffsetRatio = state.maxOffsetRatio();
    }

    private static boolean invalidPositivePrice(Double value) {
        return value != null && (!Double.isFinite(value) || value <= 0.0);
    }

    void bindTradingContext(OrderBook orderBook, Stock stock) {
        OrderBook boundOrderBook = java.util.Objects.requireNonNull(orderBook, "orderBook");
        Stock boundStock = java.util.Objects.requireNonNull(stock, "stock");
        if (model != null && model.isCareerSession()
                && (this.orderBook != null || this.stock != null)) {
            if (this.orderBook != boundOrderBook || this.stock != boundStock) {
                throw new IllegalStateException("Career retail market owners are already bound");
            }
            return;
        }
        this.orderBook = boundOrderBook;
        this.stock = boundStock;
    }

    @Override
    public String getTraderType() {
        return "RETAIL_INVESTOR";
    }

    @Override public String getDisplayName() { return "散戶（" + traderID + "）"; }

    @Override
    public void updateAfterTransaction(String type, int volume, double price) {
        assertCareerTradeMutationAdmitted();
        double transactionAmount = price * volume;

        if ("buy".equals(type)) {
            // === 平均成本更新（限價買成交）===
            int newPos = getTotalPosition();
            int prevPos = Math.max(0, newPos - volume);
            if (newPos > 0) {
                averageCostPrice = (averageCostPrice * prevPos + price * volume) / newPos;
                peakPriceSinceEntry = Math.max(peakPriceSinceEntry, price);
            }
            touchTradeStep();
            logger.info(String.format("【散戶-限價買入更新】散戶 %s 買入 %d 股，價格 %.2f", traderID, volume, price), "RETAIL_TRANSACTION");
        } else if ("sell".equals(type)) {
            // 限價單賣出
            // === 已實現損益更新（限價賣成交；庫存已由撮合端 consumeFrozenStocks）===
            double pnlDelta = 0.0;
            if (averageCostPrice > 0) {
                pnlDelta = (price - averageCostPrice) * volume;
                realizedPnl += pnlDelta;
            }
            onRealizedPnlDelta(pnlDelta);
            int posNow = getTotalPosition();
            if (posNow <= 0) {
                averageCostPrice = 0.0;
                peakPriceSinceEntry = 0.0;
                stopLossPrice = null;
                takeProfitPrice = null;
            }
            touchTradeStep();
            logger.info(String.format("【散戶-限價賣出更新】散戶 %s 賣出 %d 股，價格 %.2f", traderID, volume, price), "RETAIL_TRANSACTION");
        }

        // 通過 model 更新 UI
        if (model != null) {
            model.updateLabels();
        }
    }

    @Override
    public void updateAverageCostPrice(String type, int volume, double price) {
        assertCareerTradeMutationAdmitted();
        double transactionAmount = price * volume;

        if ("buy".equals(type)) {
            // 扣款並加股
            int newPos = getTotalPosition();
            int prevPos = Math.max(0, newPos - volume);
            if (newPos > 0) {
                averageCostPrice = (averageCostPrice * prevPos + price * volume) / newPos;
                peakPriceSinceEntry = Math.max(peakPriceSinceEntry, price);
            }
            touchTradeStep();
            logger.info(String.format("【散戶-市價買入更新】散戶 %s 買入 %d 股，價格 %.2f", traderID, volume, price), "RETAIL_TRANSACTION");
        } else if ("sell".equals(type)) {
            // 扣股並加款
            // 市價賣：此處會直接扣可用庫存（非 freeze）
            double pnlDelta = 0.0;
            if (averageCostPrice > 0) {
                pnlDelta = (price - averageCostPrice) * volume;
                realizedPnl += pnlDelta;
            }
            onRealizedPnlDelta(pnlDelta);
            int posNow = getTotalPosition();
            if (posNow <= 0) {
                averageCostPrice = 0.0;
                peakPriceSinceEntry = 0.0;
                stopLossPrice = null;
                takeProfitPrice = null;
            }
            touchTradeStep();
            logger.info(String.format("【散戶-市價賣出更新】散戶 %s 賣出 %d 股，價格 %.2f", traderID, volume, price), "RETAIL_TRANSACTION");
        }

        // 通過 model 更新 UI
        if (model != null) {
            model.updateLabels();
        }
    }

    /** Applies one committed fill using its settlement-time position transition. */
    public void onCommittedFillWithPositionReceipt(String type, int volume, double price,
            long positionBefore, long positionAfter, boolean marketOrder,
            boolean sameAccount) {
        assertCareerTradeMutationAdmitted();
        if (sameAccount) {
            touchTradeStep();
            logger.info(String.format("【散戶同帳戶成交】散戶 %s %s %d 股，持倉成本與損益不變",
                    traderID, "buy".equals(type) ? "買入" : "賣出", volume),
                    "RETAIL_TRANSACTION");
            if (model != null) model.updateLabels();
            return;
        }
        if ("buy".equals(type)) {
            if (positionAfter > 0) {
                averageCostPrice = (averageCostPrice * positionBefore + price * volume)
                        / positionAfter;
                peakPriceSinceEntry = Math.max(peakPriceSinceEntry, price);
            }
            touchTradeStep();
            logger.info(String.format("【散戶-%s買入更新】散戶 %s 買入 %d 股，價格 %.2f",
                    marketOrder ? "市價" : "限價", traderID, volume, price), "RETAIL_TRANSACTION");
        } else if ("sell".equals(type)) {
            double pnlDelta = averageCostPrice > 0
                    ? (price - averageCostPrice) * volume : 0.0;
            realizedPnl += pnlDelta;
            onRealizedPnlDelta(pnlDelta);
            if (positionAfter == 0) {
                averageCostPrice = 0.0;
                peakPriceSinceEntry = 0.0;
                stopLossPrice = null;
                takeProfitPrice = null;
            }
            touchTradeStep();
            logger.info(String.format("【散戶-%s賣出更新】散戶 %s 賣出 %d 股，價格 %.2f",
                    marketOrder ? "市價" : "限價", traderID, volume, price), "RETAIL_TRANSACTION");
        }
        if (model != null) model.updateLabels();
    }

    // ========== 核心行為決策 ==========
    /**
     * 散戶行為決策
     *
     * @param stock 股票實例
     * @param orderBook 訂單簿實例
     * @param simulation 模擬實例
     */
    public void makeDecision(Stock stock, OrderBook orderBook, StockMarketModel model) {
        assertCareerDecisionMutationAdmitted(model);
        if (this.model != null && this.model.isCareerSession()
                && (stock != this.stock || orderBook != this.orderBook)) {
            throw new IllegalStateException("Career retail decision must use its bound market owners");
        }
        // 如果傳入的 model 不為 null，更新當前實例的 model 引用
        if (model != null) {
            this.model = model;
        }
        
        // 定期執行訂單管理
        orderCancelCounter++;
        if (orderCancelCounter >= ORDER_CANCEL_INTERVAL) {
            orderCancelCounter = 0;
            cancelOutdatedOrders();
        }
        
        try {
            logger.debug(String.format(
                    "散戶%s 決策分析開始：可用資金=%.2f, 當前股價=%.2f",
                    traderID, account.getAvailableFunds(), stock.getPrice()
            ), "RETAIL_INVESTOR_DECISION");

            this.orderBook = orderBook; // 如需使用私有函式下單時需有此參考
            double availableFunds = account.getAvailableFunds();
            double currentPrice = stock.getPrice();
            double sma = model.calculateMarketSmaForActor();
            double rsi = model.getMarketRsiForActor();
            double volatility = model.getCachedMarketVolatilityForActor();
            StringBuilder decisionReason = new StringBuilder();

            // === 讀取 UI/Model 下發的散戶策略設定 ===
            StockMarketModel.RetailStrategyConfig cfg = this.model == null
                    ? null : this.model.retailStrategyConfigForActorDecision();
            if (cfg == null) cfg = StockMarketModel.RetailStrategyConfig.defaults();
            this.retailCfgCache = cfg;
            // 套用可調參數
            this.riskPerTrade = Math.max(0.0, Math.min(0.5, cfg.riskPerTrade));

            // === 冷卻：連續虧損/過度交易時暫停出手（提高長期勝率） ===
            tickCooldown();
            if (cooldownSteps > 0) {
                if (model != null) model.sendInfoMessage(String.format("【散戶%s】冷卻中（剩餘 %d）\n", traderID, cooldownSteps));
                return;
            }

            // === 成交環境檢查：價差過大不做（避免被滑價/被動成交磨損） ===
            double bestBid = 0.0, bestAsk = 0.0, mid = currentPrice;
            try {
                List<Order> topBuys = orderBook.getTopBuyOrders(1);
                List<Order> topSells = orderBook.getTopSellOrders(1);
                if (!topBuys.isEmpty() && topBuys.get(0) != null) bestBid = topBuys.get(0).getPrice();
                if (!topSells.isEmpty() && topSells.get(0) != null) bestAsk = topSells.get(0).getPrice();
                if (bestBid > 0 && bestAsk > 0 && bestBid <= bestAsk) mid = (bestBid + bestAsk) / 2.0;
            } catch (Exception ignore) { logOptionalFailure(ignore); }
            double spreadRatio = (bestBid > 0 && bestAsk > 0 && mid > 0) ? (bestAsk - bestBid) / mid : 0.0;
            double spreadLimit = Math.max(0.0, Math.min(0.05, cfg.spreadLimitRatio));
            if (spreadRatio > spreadLimit) {
                return;
            }

            // === 訊號：趨勢 + MACD/KDJ + RSI ===
            double trend = 0.0;
            try { trend = model.getMarketTrendUsingMaForActor(); }
            catch (Exception ignore) { logOptionalFailure(ignore); }
            double macdHist = Double.NaN, k = Double.NaN;
            try { macdHist = model.readLastMacdHistForActor(); }
            catch (Exception ignore) { logOptionalFailure(ignore); }
            try { k = model.readLastKForActor(); }
            catch (Exception ignore) { logOptionalFailure(ignore); }

            boolean hasPos = getTotalPosition() > 0;
            // 更新移動停損參考
            if (hasPos) peakPriceSinceEntry = Math.max(peakPriceSinceEntry, currentPrice);

            // === 先做「有倉位」的退出/保護（比進場更重要）===
            if (hasPos) {
                // 移動停損：從高點回落一定比例就減倉/出清
                double trail = 0.0;
                double volRatio = (currentPrice > 0) ? Math.abs(volatility) / currentPrice : 0.0;
                trail = Math.max(0.01, Math.min(0.05, 0.012 + 2.5 * volRatio)); // 1%~5%
                if (peakPriceSinceEntry > 0 && currentPrice < peakPriceSinceEntry * (1.0 - trail)) {
                    int sellAmt = Math.max(1, (int) Math.floor(getAccumulatedStocks() * 0.5));
                    double px = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                    限價賣出操作(sellAmt, px);
                    decisionReason.append("【移動停損】回落 ").append(String.format("%.2f%%", trail * 100))
                            .append(" 減倉 ").append(sellAmt).append(" 股\n");
                }

                // 反轉退出：趨勢轉弱 + 動能翻負 → 出一半
                boolean momentumFlipDown = (!Double.isNaN(macdHist) && macdHist < 0) || (!Double.isNaN(k) && k > 80);
                double trendExit = Math.max(0.0, Math.min(1.0, cfg.trendEntry)); // 用同一門檻（簡化）
                if (trend < -trendExit && momentumFlipDown && getAccumulatedStocks() > 0) {
                    int sellAmt = Math.max(1, (int) Math.floor(getAccumulatedStocks() * 0.5));
                    double px = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                    限價賣出操作(sellAmt, px);
                    decisionReason.append("【趨勢轉弱】減倉 ").append(sellAmt).append(" 股\n");
                }
            }

            // 每次決策時，動態調整買/賣門檻
            double dynamicBuyThreshold = buyThreshold * (0.8 + 0.4 * random.nextDouble());
            double dynamicSellThreshold = sellThreshold * (0.8 + 0.4 * random.nextDouble());

            logger.debug(String.format(
                    "散戶%s 動態門檻：買入門檻=%.4f, 賣出門檻=%.4f, 是否忽略門檻=%b",
                    traderID, dynamicBuyThreshold, dynamicSellThreshold, ignoreThreshold
            ), "RETAIL_INVESTOR_DECISION");

            if (this.orderBook == null) {
                this.orderBook = orderBook; // 確保每次執行時有訂單簿
                logger.debug(String.format(
                        "散戶%s 初始化訂單簿",
                        traderID
                ), "RETAIL_INVESTOR_DECISION");
            }

            if (this.stock == null) {
                this.stock = stock; // 確保 stock 不為 null
                logger.debug(String.format(
                        "散戶%s 初始化股票參考",
                        traderID
                ), "RETAIL_INVESTOR_DECISION");
            }

            // 可能改變是否忽略門檻
            boolean previousIgnoreThreshold = ignoreThreshold;
            if (random.nextDouble() < 0.1) {
                ignoreThreshold = !ignoreThreshold;
                logger.debug(String.format(
                        "散戶%s 忽略門檻狀態變更：從 %b 變更為 %b",
                        traderID, previousIgnoreThreshold, ignoreThreshold
                ), "RETAIL_INVESTOR_DECISION");
            }

            if (!Double.isNaN(sma)) {
                double priceDifferenceRatio = (currentPrice - sma) / sma;
                priceDifferenceRatio = Math.max(-0.5, Math.min(priceDifferenceRatio, 0.5));
                double actionProbability = random.nextDouble();

                logger.debug(String.format(
                        "散戶%s 市場分析：SMA=%.2f, 價格差異比率=%.4f, 執行概率=%.4f, RSI=%.2f, 波動性=%.4f",
                        traderID, sma, priceDifferenceRatio, actionProbability, rsi, volatility
                ), "RETAIL_INVESTOR_DECISION");

                // 先嘗試依個人策略型別執行一次行為，但改成「訊號足夠強」才允許
                double allowTrend = Math.max(0.0, Math.min(1.0, cfg.trendEntry));
                double allowMacd = Math.max(0.0, Math.min(1.0, cfg.macdHistEntry));
                boolean allowProfile = (Math.abs(trend) > allowTrend) || (!Double.isNaN(macdHist) && Math.abs(macdHist) > allowMacd);
                if (allowProfile) {
                    boolean acted = actByProfile(currentPrice, sma, rsi, volatility,
                            actionProbability, availableFunds, decisionReason, stock);
                    if (acted) {
                        if (model != null) model.sendInfoMessage(decisionReason.toString());
                        logger.debug(String.format(
                                "散戶%s 以個人策略完成決策：%s",
                                traderID, decisionReason.toString()
                        ), "RETAIL_INVESTOR_DECISION");
                        return;
                    }
                }

                // 停損 / 止盈
                logger.debug(String.format(
                        "散戶%s 檢查停損/止盈：停損價=%.2f, 止盈價=%.2f, 當前價格=%.2f",
                        traderID, stopLossPrice != null ? stopLossPrice : 0.0, takeProfitPrice != null ? takeProfitPrice : 0.0, currentPrice
                ), "RETAIL_INVESTOR_STOP_POINTS");
                handleStopLossTakeProfit(currentPrice, decisionReason);

                // 忽略門檻
                if (this.shouldIgnoreThreshold()) {
                    logger.info(String.format(
                            "散戶%s 忽略門檻策略：可用資金=%.2f, 價格差異比率=%.4f",
                            traderID, availableFunds, priceDifferenceRatio
                    ), "RETAIL_INVESTOR_DECISION");

                    if (availableFunds >= currentPrice && priceDifferenceRatio < 0 && actionProbability > 0.3) {
                        int buyAmount = calculateTransactionVolume(availableFunds, currentPrice, volatility);
                        decisionReason.append("【忽略門檻】隨機決定買入 ").append(buyAmount).append(" 股。");
                        logger.debug(String.format(
                                "散戶%s 忽略門檻買入：計算買入量=%d",
                                traderID, buyAmount
                        ), "RETAIL_INVESTOR_BUY");

                        if (random.nextBoolean()) {
                            logger.debug(String.format(
                                    "散戶%s 選擇市價買入，嘗試買入數量=%d",
                                    traderID, buyAmount
                            ), "RETAIL_INVESTOR_BUY");
                            int actualBuy = 市價買入操作(buyAmount);
                            if (actualBuy > 0) {
                                logger.info(String.format(
                                        "散戶%s 忽略門檻市價買入成功：買入 %d 股",
                                        traderID, actualBuy
                                ), "RETAIL_INVESTOR_BUY");
                                decisionReason.append("【成功】市價買入 " + actualBuy + " 股。\n");
                                setStopLossAndTakeProfit(currentPrice, volatility);
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 忽略門檻市價買入失敗：買入量 %d",
                                        traderID, buyAmount
                                ), "RETAIL_INVESTOR_BUY");
                            }
                        } else {
                            double buyLimitPrice = computeBuyLimitPrice(currentPrice, sma, rsi, volatility);
                            logger.debug(String.format(
                                    "散戶%s 選擇限價買入，嘗試買入數量=%d，限價=%.2f",
                                    traderID, buyAmount, buyLimitPrice
                            ), "RETAIL_INVESTOR_BUY");
                            int actualBuy = 限價買入操作(buyAmount, buyLimitPrice);
                            if (actualBuy > 0) {
                                logger.info(String.format(
                                        "散戶%s 忽略門檻限價買入成功：買入 %d 股，價格=%.2f",
                                        traderID, actualBuy, buyLimitPrice
                                ), "RETAIL_INVESTOR_BUY");
                                decisionReason.append("【成功】限價買入 " + actualBuy + " 股，價格 " + decimalFormat.format(buyLimitPrice) + "。\n");
                                setStopLossAndTakeProfit(currentPrice, volatility);
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 忽略門檻限價買入失敗：買入量 %d，限價=%.2f",
                                        traderID, buyAmount, buyLimitPrice
                                ), "RETAIL_INVESTOR_BUY");
                                //decisionReason.append("【失敗】限價買入。資金或賣單量不足。\n");
                            }
                        }
                    } else if (getAccumulatedStocks() > 0 && priceDifferenceRatio > 0 && actionProbability > 0.3) {
                        int sellAmount = calculateSellVolume(priceDifferenceRatio, volatility);
                        logger.debug(String.format(
                                "散戶%s 忽略門檻賣出：計算賣出量=%d",
                                traderID, sellAmount
                        ), "RETAIL_INVESTOR_SELL");
                        decisionReason.append("【忽略門檻】隨機決定賣出 ").append(sellAmount).append(" 股。");

                        if (random.nextBoolean()) {
                            logger.debug(String.format(
                                    "散戶%s 選擇市價賣出，嘗試賣出數量=%d",
                                    traderID, sellAmount
                            ), "RETAIL_INVESTOR_SELL");
                            int actualSell = 市價賣出操作(sellAmount);
                            if (actualSell > 0) {
                                logger.info(String.format(
                                        "散戶%s 忽略門檻市價賣出成功：賣出 %d 股",
                                        traderID, actualSell
                                ), "RETAIL_INVESTOR_SELL");
                                decisionReason.append("【成功】市價賣出 ").append(actualSell).append(" 股。\n");
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 忽略門檻市價賣出失敗：賣出量 %d",
                                        traderID, sellAmount
                                ), "RETAIL_INVESTOR_SELL");
                                //decisionReason.append("【失敗】市價賣出。持股或買單量不足。\n");
                            }
                        } else {
                            double sellLimitPrice = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                            logger.debug(String.format(
                                    "散戶%s 選擇限價賣出，嘗試賣出數量=%d，限價=%.2f",
                                    traderID, sellAmount, sellLimitPrice
                            ), "RETAIL_INVESTOR_SELL");
                            int actualSell = 限價賣出操作(sellAmount, sellLimitPrice);
                            if (actualSell > 0) {
                                logger.info(String.format(
                                        "散戶%s 忽略門檻限價賣出成功：賣出 %d 股，價格=%.2f",
                                        traderID, actualSell, sellLimitPrice
                                ), "RETAIL_INVESTOR_SELL");
                                decisionReason.append("【成功】限價賣出 ").append(actualSell).append(" 股，價格 " + decimalFormat.format(sellLimitPrice) + "。\n");
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 忽略門檻限價賣出失敗：賣出量 %d，限價=%.2f",
                                        traderID, sellAmount, sellLimitPrice
                                ), "RETAIL_INVESTOR_SELL");
                                //decisionReason.append("【失敗】限價賣出。持股或買單量不足。\n");
                            }
                        }

                        stopLossPrice = null;
                        takeProfitPrice = null;
                        logger.debug(String.format(
                                "散戶%s 重置停損/止盈設定",
                                traderID
                        ), "RETAIL_INVESTOR_STOP_POINTS");
                    }
                } else {
                    // 遵循門檻
                    logger.debug(String.format(
                            "散戶%s 遵循門檻策略：價格差異比率=%.4f, 買入門檻=%.4f, 賣出門檻=%.4f",
                            traderID, priceDifferenceRatio, -dynamicBuyThreshold, dynamicSellThreshold
                    ), "RETAIL_INVESTOR_DECISION");

                    if (priceDifferenceRatio < -dynamicBuyThreshold && availableFunds >= currentPrice && actionProbability > 0.2) {
                        int buyAmount = calculateTransactionVolume(availableFunds, currentPrice, volatility);
                        logger.debug(String.format(
                                "散戶%s 遵循門檻買入：計算買入量=%d",
                                traderID, buyAmount
                        ), "RETAIL_INVESTOR_BUY");
                        decisionReason.append(String.format("【遵循門檻】股價低於 SMA 的 %.2f%% 門檻，買入 %d 股。",
                                dynamicBuyThreshold * 100, buyAmount));

                        if (random.nextBoolean()) {
                            logger.debug(String.format(
                                    "散戶%s 選擇市價買入，嘗試買入數量=%d",
                                    traderID, buyAmount
                            ), "RETAIL_INVESTOR_BUY");
                            int actualBuy = 市價買入操作(buyAmount);
                            if (actualBuy > 0) {
                                logger.info(String.format(
                                        "散戶%s 遵循門檻市價買入成功：買入 %d 股",
                                        traderID, actualBuy
                                ), "RETAIL_INVESTOR_BUY");
                                decisionReason.append("【成功】市價買入 " + actualBuy + " 股。\n");
                                setStopLossAndTakeProfit(currentPrice, volatility);
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 遵循門檻市價買入失敗：買入量 %d",
                                        traderID, buyAmount
                                ), "RETAIL_INVESTOR_BUY");
                                //decisionReason.append("【失敗】市價買入。資金或掛單量不足。\n");
                            }
                        } else {
                            double buyLimitPrice = computeBuyLimitPrice(currentPrice, sma, rsi, volatility);
                            logger.debug(String.format(
                                    "散戶%s 選擇限價買入，嘗試買入數量=%d，限價=%.2f",
                                    traderID, buyAmount, buyLimitPrice
                            ), "RETAIL_INVESTOR_BUY");
                            int actualBuy = 限價買入操作(buyAmount, buyLimitPrice);
                            if (actualBuy > 0) {
                                logger.info(String.format(
                                        "散戶%s 遵循門檻限價買入成功：買入 %d 股，價格=%.2f",
                                        traderID, actualBuy, buyLimitPrice
                                ), "RETAIL_INVESTOR_BUY");
                                decisionReason.append("【成功】限價買入 " + actualBuy + " 股，價格 " + decimalFormat.format(buyLimitPrice) + "。\n");
                                setStopLossAndTakeProfit(currentPrice, volatility);
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 遵循門檻限價買入失敗：買入量 %d，限價=%.2f",
                                        traderID, buyAmount, buyLimitPrice
                                ), "RETAIL_INVESTOR_BUY");
                                //decisionReason.append("【失敗】限價買入。資金或賣單量不足。\n");
                            }
                        }
                    } else if (priceDifferenceRatio > dynamicSellThreshold && getAccumulatedStocks() > 0 && actionProbability > 0.2) {
                        int sellAmount = calculateSellVolume(priceDifferenceRatio, volatility);
                        logger.debug(String.format(
                                "散戶%s 遵循門檻賣出：計算賣出量=%d",
                                traderID, sellAmount
                        ), "RETAIL_INVESTOR_SELL");
                        decisionReason.append(String.format("【遵循門檻】股價高於 SMA 的 %.2f%% 門檻，賣出 %d 股。",
                                dynamicSellThreshold * 100, sellAmount));

                        if (random.nextBoolean()) {
                            logger.debug(String.format(
                                    "散戶%s 選擇市價賣出，嘗試賣出數量=%d",
                                    traderID, sellAmount
                            ), "RETAIL_INVESTOR_SELL");
                            int actualSell = 市價賣出操作(sellAmount);
                            if (actualSell > 0) {
                                logger.info(String.format(
                                        "散戶%s 遵循門檻市價賣出成功：賣出 %d 股",
                                        traderID, actualSell
                                ), "RETAIL_INVESTOR_SELL");
                                decisionReason.append("【成功】市價賣出 " + actualSell + " 股。\n");
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 遵循門檻市價賣出失敗：賣出量 %d",
                                        traderID, sellAmount
                                ), "RETAIL_INVESTOR_SELL");
                                //decisionReason.append("【失敗】市價賣出。持股或買單量不足。\n");
                            }
                        } else {
                            double sellLimitPrice = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                            logger.debug(String.format(
                                    "散戶%s 選擇限價賣出，嘗試賣出數量=%d，限價=%.2f",
                                    traderID, sellAmount, sellLimitPrice
                            ), "RETAIL_INVESTOR_SELL");
                            int actualSell = 限價賣出操作(sellAmount, sellLimitPrice);
                            if (actualSell > 0) {
                                logger.info(String.format(
                                        "散戶%s 遵循門檻限價賣出成功：賣出 %d 股，價格=%.2f",
                                        traderID, actualSell, sellLimitPrice
                                ), "RETAIL_INVESTOR_SELL");
                                decisionReason.append("【成功】限價賣出 ").append(actualSell).append(" 股，價格 " + decimalFormat.format(sellLimitPrice) + "。\n");
                            } else {
                                logger.warn(String.format(
                                        "散戶%s 遵循門檻限價賣出失敗：賣出量 %d，限價=%.2f",
                                        traderID, sellAmount, sellLimitPrice
                                ), "RETAIL_INVESTOR_SELL");
                                //decisionReason.append("【失敗】限價賣出。持股或買單量不足。\n");
                            }
                        }

                        stopLossPrice = null;
                        takeProfitPrice = null;
                        logger.debug(String.format(
                                "散戶%s 重置停損/止盈設定",
                                traderID
                        ), "RETAIL_INVESTOR_STOP_POINTS");
                    } else if (random.nextDouble() < Math.max(0.0, Math.min(0.2, cfg.randomTradeProb))) {
                        logger.debug(String.format(
                                "散戶%s 觸發隨機交易機制，執行概率=%.4f",
                                traderID, random.nextDouble()
                        ), "RETAIL_INVESTOR_RANDOM");
                        executeRandomTransaction(availableFunds, currentPrice, decisionReason, stock);
                    }
                }

                // RSI 判斷
                double rsiBuy = Math.max(0.0, Math.min(100.0, cfg.rsiBuy));
                double rsiSell = Math.max(0.0, Math.min(100.0, cfg.rsiSell));
                StockMarketModel.RetailLogicModel mode = cfg.model != null ? cfg.model : StockMarketModel.RetailLogicModel.MIXED;

                boolean allowRsiBuy = (mode != StockMarketModel.RetailLogicModel.TREND_FOLLOW); // 趨勢追隨預設不靠超賣抄底
                boolean allowRsiSell = true;

                if (mode == StockMarketModel.RetailLogicModel.MEAN_REVERT) {
                    // 均值回歸：更強調「回到均線附近」
                    if (sma > 0 && currentPrice > sma * 1.01) allowRsiBuy = false;
                }
                if (mode == StockMarketModel.RetailLogicModel.CONSERVATIVE) {
                    allowRsiBuy = allowRsiBuy && (trend > -0.2);
                }

                if (allowRsiBuy && rsi < rsiBuy && availableFunds >= currentPrice && trend > -0.4) {
                    int buyAmount = calculateTransactionVolume(availableFunds, currentPrice, volatility);
                    decisionReason.append("【RSI < 30】買入訊號，嘗試買入 ").append(buyAmount).append(" 股。");
                    logger.info(String.format(
                            "散戶%s RSI 買入策略：RSI=%.2f, 可用資金=%.2f",
                            traderID, rsi, availableFunds
                    ), "RETAIL_INVESTOR_RSI_BUY");
                    // RSI 超賣：改用限價（避免掃單滑價），並用新定價靠檔提高成交率
                    double buyPx = computeBuyLimitPrice(currentPrice, sma, rsi, volatility);
                    int actualBuy = 限價買入操作(buyAmount, buyPx);
                    if (actualBuy > 0) {
                        logger.info(String.format(
                                "散戶%s RSI 買入成功：買入 %d 股，RSI=%.2f",
                                traderID, actualBuy, rsi
                        ), "RETAIL_INVESTOR_RSI_BUY");
                        decisionReason.append("【成功】限價買入 " + actualBuy + " 股。\n");
                        setStopLossAndTakeProfit(currentPrice, volatility);
                    } else {
                        logger.warn(String.format(
                                "散戶%s RSI 買入失敗：買入量 %d，RSI=%.2f",
                                traderID, buyAmount, rsi
                        ), "RETAIL_INVESTOR_RSI_BUY");
                        //decisionReason.append("【失敗】市價買入。資金或掛單量不足。\n");
                    }
                } else if (allowRsiSell && rsi > rsiSell && getAccumulatedStocks() > 0) {
                    int sellAmount = calculateSellVolume(priceDifferenceRatio, volatility);
                    decisionReason.append("【RSI > 70】賣出訊號，嘗試賣出 ").append(sellAmount).append(" 股。");
                    logger.info(String.format(
                            "散戶%s RSI 賣出策略：RSI=%.2f, 持股數量=%d",
                            traderID, rsi, getAccumulatedStocks()
                    ), "RETAIL_INVESTOR_RSI_SELL");
                    // RSI 超買：改用限價（避免砍賣），並用新定價靠檔提高成交率
                    double sellPx = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                    int actualSell = 限價賣出操作(sellAmount, sellPx);
                    if (actualSell > 0) {
                        logger.info(String.format(
                                "散戶%s RSI 賣出成功：賣出 %d 股，RSI=%.2f",
                                traderID, actualSell, rsi
                        ), "RETAIL_INVESTOR_RSI_SELL");
                        decisionReason.append("【成功】限價賣出 ").append(actualSell).append(" 股。\n");
                    } else {
                        logger.warn(String.format(
                                "散戶%s RSI 賣出失敗：賣出量 %d，RSI=%.2f",
                                traderID, sellAmount, rsi
                        ), "RETAIL_INVESTOR_RSI_SELL");
                        //decisionReason.append("【失敗】市價賣出。持股或買單量不足。\n");
                    }
                    stopLossPrice = null;
                    takeProfitPrice = null;
                    logger.debug(String.format(
                            "散戶%s 重置停損/止盈設定",
                            traderID
                    ), "RETAIL_INVESTOR_STOP_POINTS");
                }

                if (model != null) {
                    model.sendInfoMessage(decisionReason.toString());
                } else {
                    logger.warn(String.format(
                            "散戶%s 無法更新 UI，model 為 null",
                            traderID
                    ), "RETAIL_INVESTOR_DECISION");
                }
                logger.debug(String.format(
                        "散戶%s 決策完成，結果：%s",
                        traderID, decisionReason.toString()
                ), "RETAIL_INVESTOR_DECISION");
            } else {
                if (model != null) {
                    model.sendInfoMessage("【散戶】尚無法計算 SMA，暫無決策。\n");
                } else {
                    logger.warn(String.format(
                            "散戶%s 無法更新 UI，model 為 null",
                            traderID
                    ), "RETAIL_INVESTOR_DECISION");
                }
                logger.warn(String.format(
                        "散戶%s 無法計算 SMA，暫無決策",
                        traderID
                ), "RETAIL_INVESTOR_DECISION");
            }
        } catch (Exception e) {
            logger.error(String.format(
                    "散戶%s 決策過程異常：%s",
                    traderID, e.getMessage()
            ), "RETAIL_INVESTOR_DECISION");

            // 詳細的異常堆棧
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            e.printStackTrace(pw);
            logger.error(sw.toString(), "RETAIL_INVESTOR_DECISION");
        }
    }

// ========== 停損/止盈處理 ==========
    private void handleStopLossTakeProfit(double currentPrice, StringBuilder decisionReason) {
        // 停損
        if (stopLossPrice != null && currentPrice <= stopLossPrice) {
            logger.info(String.format(
                    "散戶%s 觸發停損：停損價=%.2f, 當前價格=%.2f",
                    traderID, stopLossPrice, currentPrice
            ), "RETAIL_INVESTOR_STOP_LOSS");

            int sellAll = getAccumulatedStocks();
            if (sellAll > 0) {
                logger.debug(String.format(
                        "散戶%s 停損賣出：嘗試賣出數量=%d",
                        traderID, sellAll
                ), "RETAIL_INVESTOR_STOP_LOSS");

                int actualSell = 市價賣出操作(sellAll);
                if (actualSell > 0) {
                    logger.info(String.format(
                            "散戶%s 停損賣出成功：賣出 %d 股",
                            traderID, actualSell
                    ), "RETAIL_INVESTOR_STOP_LOSS");
                    decisionReason.append("【停損觸發】市價賣出全部 ").append(actualSell).append(" 股。\n");
                } else {
                    logger.warn(String.format(
                            "散戶%s 停損賣出失敗：賣出量 %d",
                            traderID, sellAll
                    ), "RETAIL_INVESTOR_STOP_LOSS");
                    //decisionReason.append("【停損觸發】失敗，持股或買單量不足。\n");
                }
            }
            stopLossPrice = null;
            takeProfitPrice = null;
            logger.debug(String.format(
                    "散戶%s 停損後重置停損/止盈設定",
                    traderID
            ), "RETAIL_INVESTOR_STOP_POINTS");
        }
        // 止盈
        if (takeProfitPrice != null && currentPrice >= takeProfitPrice) {
            logger.info(String.format(
                    "散戶%s 觸發止盈：止盈價=%.2f, 當前價格=%.2f",
                    traderID, takeProfitPrice, currentPrice
            ), "RETAIL_INVESTOR_TAKE_PROFIT");

            int sellAll = getAccumulatedStocks();
            if (sellAll > 0) {
                logger.debug(String.format(
                        "散戶%s 止盈賣出：嘗試賣出數量=%d",
                        traderID, sellAll
                ), "RETAIL_INVESTOR_TAKE_PROFIT");

                int actualSell = 市價賣出操作(sellAll);
                if (actualSell > 0) {
                    logger.info(String.format(
                            "散戶%s 止盈賣出成功：賣出 %d 股",
                            traderID, actualSell
                    ), "RETAIL_INVESTOR_TAKE_PROFIT");
                    decisionReason.append("【止盈觸發】市價賣出全部 ").append(actualSell).append(" 股。\n");
                } else {
                    logger.warn(String.format(
                            "散戶%s 止盈賣出失敗：賣出量 %d",
                            traderID, sellAll
                    ), "RETAIL_INVESTOR_TAKE_PROFIT");
                    //decisionReason.append("【止盈觸發】失敗，持股或買單量不足。\n");
                }
            }
            stopLossPrice = null;
            takeProfitPrice = null;
            logger.debug(String.format(
                    "散戶%s 止盈後重置停損/止盈設定",
                    traderID
            ), "RETAIL_INVESTOR_STOP_POINTS");
        }
    }

    // ========== 隨機操作 ==========
    /**
     * 隨機交易 - 增強版，加入不同訂單類型
     */
    private void executeRandomTransaction(double availableFunds, double currentPrice, StringBuilder decisionReason, Stock stock) {
        double sma = model.calculateMarketSmaForActor();
        double rsi = model.getMarketRsiForActor();
        double volatility = model.getCachedMarketVolatilityForActor();

        // 選擇交易類型
        String txType = random.nextDouble() < 0.5 ? "buy" : "sell";
        logger.debug(String.format(
                "散戶%s 隨機交易：選擇交易類型=%s, 可用資金=%.2f, 當前價格=%.2f",
                traderID, txType, availableFunds, currentPrice
        ), "RETAIL_INVESTOR_RANDOM");

        if ("buy".equals(txType) && availableFunds >= currentPrice) {
            int buyAmount = random.nextInt(50) + 1; // 1~50 股
            logger.debug(String.format(
                    "散戶%s 隨機買入：決定買入數量=%d",
                    traderID, buyAmount
            ), "RETAIL_INVESTOR_RANDOM");

            // 選擇訂單類型
            double orderTypeRandom = random.nextDouble();
            if (orderTypeRandom < 0.4) {
                // 40% 機率市價單
                logger.debug(String.format(
                        "散戶%s 隨機買入：選擇市價單，機率=%.4f",
                        traderID, orderTypeRandom
                ), "RETAIL_INVESTOR_RANDOM");

                int actualBuy = 市價買入操作(buyAmount);
                if (actualBuy > 0) {
                    logger.info(String.format(
                            "散戶%s 隨機市價買入成功：買入 %d 股",
                            traderID, actualBuy
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】市價買入 ").append(actualBuy).append(" 股。\n");
                    setStopLossAndTakeProfit(currentPrice, model.getCachedMarketVolatilityForActor());
                } else {
                    logger.warn(String.format(
                            "散戶%s 隨機市價買入失敗：買入量 %d",
                            traderID, buyAmount
                    ), "RETAIL_INVESTOR_RANDOM");
                }
            } else if (orderTypeRandom < 0.9) {
                // 50% 機率限價單
                double buyLimitPrice = computeBuyLimitPrice(currentPrice, sma, rsi, volatility);
                logger.debug(String.format(
                        "散戶%s 隨機買入：選擇限價單，機率=%.4f, 限價=%.2f",
                        traderID, orderTypeRandom, buyLimitPrice
                ), "RETAIL_INVESTOR_RANDOM");

                int actualBuy = 限價買入操作(buyAmount, buyLimitPrice);
                if (actualBuy > 0) {
                    logger.info(String.format(
                            "散戶%s 隨機限價買入成功：買入 %d 股，價格=%.2f",
                            traderID, actualBuy, buyLimitPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】限價買入 ").append(actualBuy).append(" 股，價格 " + decimalFormat.format(buyLimitPrice) + "。\n");
                    setStopLossAndTakeProfit(currentPrice, model.getCachedMarketVolatilityForActor());
                } else {
                    logger.warn(String.format(
                            "散戶%s 隨機限價買入失敗：買入量 %d，限價=%.2f",
                            traderID, buyAmount, buyLimitPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                }
            } else {
                // 10% 機率FOK單
                double buyPrice = computeBuyLimitPrice(currentPrice, sma, rsi, volatility);
                logger.debug(String.format(
                        "散戶%s 隨機買入：選擇FOK單，機率=%.4f, 價格=%.2f",
                        traderID, orderTypeRandom, buyPrice
                ), "RETAIL_INVESTOR_RANDOM");

                boolean success = executeIntent(orderBook, OrderIntent.fok(OrderSide.BUY,
                        buyAmount, buyPrice, "retail random FOK buy")).accepted();
                if (success) {
                    logger.info(String.format(
                            "散戶%s 隨機FOK買入成功：買入 %d 股，價格=%.2f",
                            traderID, buyAmount, buyPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】FOK買入 ").append(buyAmount).append(" 股，價格 " + decimalFormat.format(buyPrice) + "。\n");
                    setStopLossAndTakeProfit(currentPrice, model.getCachedMarketVolatilityForActor());
                } else {
                    logger.warn(String.format(
                            "散戶%s 隨機FOK買入失敗：買入量 %d，價格=%.2f",
                            traderID, buyAmount, buyPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】FOK買入失敗，無法完全滿足。\n");
                }
            }
        } else if (getAccumulatedStocks() > 0) {
            int sellAmount = random.nextInt(getAccumulatedStocks()) + 1;
            logger.debug(String.format(
                    "散戶%s 隨機賣出：決定賣出數量=%d, 持股數量=%d",
                    traderID, sellAmount, getAccumulatedStocks()
            ), "RETAIL_INVESTOR_RANDOM");

            // 選擇訂單類型
            double orderTypeRandom = random.nextDouble();
            if (orderTypeRandom < 0.4) {
                // 40% 機率市價單
                logger.debug(String.format(
                        "散戶%s 隨機賣出：選擇市價單，機率=%.4f",
                        traderID, orderTypeRandom
                ), "RETAIL_INVESTOR_RANDOM");

                int actualSell = 市價賣出操作(sellAmount);
                if (actualSell > 0) {
                    logger.info(String.format(
                            "散戶%s 隨機市價賣出成功：賣出 %d 股",
                            traderID, actualSell
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】市價賣出 ").append(actualSell).append(" 股。\n");
                } else {
                    logger.warn(String.format(
                            "散戶%s 隨機市價賣出失敗：賣出量 %d",
                            traderID, sellAmount
                    ), "RETAIL_INVESTOR_RANDOM");
                }
            } else if (orderTypeRandom < 0.9) {
                // 50% 機率限價單
                double sellLimitPrice = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                logger.debug(String.format(
                        "散戶%s 隨機賣出：選擇限價單，機率=%.4f, 限價=%.2f",
                        traderID, orderTypeRandom, sellLimitPrice
                ), "RETAIL_INVESTOR_RANDOM");

                int actualSell = 限價賣出操作(sellAmount, sellLimitPrice);
                if (actualSell > 0) {
                    logger.info(String.format(
                            "散戶%s 隨機限價賣出成功：賣出 %d 股，價格=%.2f",
                            traderID, actualSell, sellLimitPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】限價賣出 ").append(actualSell).append(" 股，價格 " + decimalFormat.format(sellLimitPrice) + "。\n");
                } else {
                    logger.warn(String.format(
                            "散戶%s 隨機限價賣出失敗：賣出量 %d，限價=%.2f",
                            traderID, sellAmount, sellLimitPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                }
            } else {
                // 10% 機率FOK單
                double sellPrice = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                logger.debug(String.format(
                        "散戶%s 隨機賣出：選擇FOK單，機率=%.4f, 價格=%.2f",
                        traderID, orderTypeRandom, sellPrice
                ), "RETAIL_INVESTOR_RANDOM");

                boolean success = executeIntent(orderBook, OrderIntent.fok(OrderSide.SELL,
                        sellAmount, sellPrice, "retail random FOK sell")).accepted();
                if (success) {
                    logger.info(String.format(
                            "散戶%s 隨機FOK賣出成功：賣出 %d 股，價格=%.2f",
                            traderID, sellAmount, sellPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】FOK賣出 ").append(sellAmount).append(" 股，價格 " + decimalFormat.format(sellPrice) + "。\n");
                } else {
                    logger.warn(String.format(
                            "散戶%s 隨機FOK賣出失敗：賣出量 %d，價格=%.2f",
                            traderID, sellAmount, sellPrice
                    ), "RETAIL_INVESTOR_RANDOM");
                    decisionReason.append("【隨機操作】FOK賣出失敗，無法完全滿足。\n");
                }
            }

            stopLossPrice = null;
            takeProfitPrice = null;
            logger.debug(String.format(
                    "散戶%s 隨機賣出後重置停損/止盈設定",
                    traderID
            ), "RETAIL_INVESTOR_STOP_POINTS");
        } else {
            logger.debug(String.format(
                    "散戶%s 隨機交易：無法執行交易，資金不足或無持股",
                    traderID
            ), "RETAIL_INVESTOR_RANDOM");
        }
    }

    /**
     * 根據技術指標回傳「買單」理想掛價
     */
    private double computeBuyLimitPrice(double currentPrice, double sma,
            double rsi, double volatility) {

        if (orderBook == null) return currentPrice;

        // 取最佳一檔，避免「買單掛到現價以上」變成追買
        double bestBid = 0.0, bestAsk = 0.0;
        try {
            List<Order> topBuys = orderBook.getTopBuyOrders(1);
            List<Order> topSells = orderBook.getTopSellOrders(1);
            if (!topBuys.isEmpty() && topBuys.get(0) != null) bestBid = topBuys.get(0).getPrice();
            if (!topSells.isEmpty() && topSells.get(0) != null) bestAsk = topSells.get(0).getPrice();
        } catch (Exception ignore) { logOptionalFailure(ignore); }

        // 波動以「比例」處理（MarketAnalyzer 的 volatility 是價格標準差，需除以價格）
        double volRatio = (currentPrice > 0) ? Math.abs(volatility) / currentPrice : 0.0;

        // 基礎折價：預設買在現價下方；越波動→折價越多；越超賣/低於均線→折價越少（更願意成交）
        double baseDiscount = 0.002; // 0.2%
        double smaWant = (sma > 0) ? (sma - currentPrice) / sma : 0.0;               // 低於均線→正
        double rsiWant = (Double.isNaN(rsi)) ? 0.0 : (50.0 - rsi) / 100.0;          // RSI<50→正
        double want = smaWant * (0.5 * smaWeight) + rsiWant * (0.5 * rsiWeight);    // 想買越強→越靠近現價
        double discount = baseDiscount + (volRatio * 0.8 * volatilityWeight) - want;

        // 折價限制：0% ~ maxOffsetRatio（保守：不允許掛到現價以上）
        discount = Math.max(0.0, Math.min(discount, maxOffsetRatio));

        double px = currentPrice * (1.0 - discount);

        // 盡量貼近 bestBid（提高成交率又不追價）
        if (bestBid > 0) {
            double tick = orderBook.getTickSize(bestBid);
            px = Math.max(px, bestBid);                 // 不低於買一太多（避免永遠買不到）
            px = Math.min(px, bestBid + tick);          // 最高只加一個 tick
        }
        if (bestAsk > 0) px = Math.min(px, bestAsk);    // 絕不高於賣一

        return orderBook.adjustPriceToUnit(px);
    }

    /**
     * 根據技術指標回傳「賣單」理想掛價
     */
    private double computeSellLimitPrice(double currentPrice, double sma,
            double rsi, double volatility) {

        if (orderBook == null) return currentPrice;

        double bestBid = 0.0, bestAsk = 0.0;
        try {
            List<Order> topBuys = orderBook.getTopBuyOrders(1);
            List<Order> topSells = orderBook.getTopSellOrders(1);
            if (!topBuys.isEmpty() && topBuys.get(0) != null) bestBid = topBuys.get(0).getPrice();
            if (!topSells.isEmpty() && topSells.get(0) != null) bestAsk = topSells.get(0).getPrice();
        } catch (Exception ignore) { logOptionalFailure(ignore); }

        double volRatio = (currentPrice > 0) ? Math.abs(volatility) / currentPrice : 0.0;

        double basePremium = 0.002; // 0.2%
        double smaWant = (sma > 0) ? (currentPrice - sma) / sma : 0.0;              // 高於均線→正
        double rsiWant = (Double.isNaN(rsi)) ? 0.0 : (rsi - 50.0) / 100.0;          // RSI>50→正
        double want = smaWant * (0.5 * smaWeight) + rsiWant * (0.5 * rsiWeight);
        double premium = basePremium + (volRatio * 0.8 * volatilityWeight) + want;
        premium = Math.max(0.0, Math.min(premium, maxOffsetRatio));

        double px = currentPrice * (1.0 + premium);

        // 盡量貼近 bestAsk（提高成交率又不砍價）
        if (bestAsk > 0) {
            double tick = orderBook.getTickSize(bestAsk);
            px = Math.min(px, bestAsk);                // 不高於賣一太多（避免永遠賣不掉）
            px = Math.max(px, bestAsk - tick);         // 最低只讓一個 tick
        }
        if (bestBid > 0) px = Math.max(px, bestBid);   // 絕不低於買一

        return orderBook.adjustPriceToUnit(px);
    }

    // ========== 實際掛單操作 (成功/失敗印出) ==========
    /**
     * 修改散戶AI類的市價買入操作方法 - 使用新的市價單API
     */
    private int 市價買入操作(int buyAmount) {
        double price = stock.getPrice();
        double totalCost = price * buyAmount;
        double funds = account.getAvailableFunds();

        if (stock == null) {
            return 0;
        }

        if (orderBook == null) {
            return 0;
        }

        if (funds < totalCost) {
            // 資金不足
            return 0;
        }

        // 市價單門檻化：僅在強趨勢與高速度時允許
        try {
            double tps = model != null ? model.readRecentTPSForActor(40) : 0.0;
            double imb = model != null ? model.readRecentTickImbalanceForActor(40) : 0.0;
            boolean strongFlow = (tps >= 2.0) && (imb > 0.15); // 可調參
            if (!strongFlow) {
                // 降級為限價單：貼近買一/賣一之間（避免追買）
                double px = stock.getPrice();
                try {
                    List<Order> topBuys = orderBook.getTopBuyOrders(1);
                    List<Order> topSells = orderBook.getTopSellOrders(1);
                    double bestBid = (!topBuys.isEmpty() && topBuys.get(0) != null) ? topBuys.get(0).getPrice() : 0.0;
                    double bestAsk = (!topSells.isEmpty() && topSells.get(0) != null) ? topSells.get(0).getPrice() : 0.0;
                    if (bestBid > 0) {
                        double tick = orderBook.getTickSize(bestBid);
                        px = bestBid + tick; // 只加一檔，提高成交但不跨太多
                    }
                    if (bestAsk > 0) px = Math.min(px, bestAsk);
                } catch (Exception ignore) { logOptionalFailure(ignore); }
                px = orderBook.adjustPriceToUnit(px);
                return submitTrackedLimitOrder(OrderSide.BUY, buyAmount, px,
                        "retail limit buy") ? buyAmount : 0;
            }
        } catch (Exception ignore) { logOptionalFailure(ignore); }

        // 使用新的市價買單API
        var result = executeIntent(orderBook, OrderIntent.market(OrderSide.BUY,
                buyAmount, "retail market buy"));
        return result.execution() != null ? result.execution().filledVolume() : 0;
    }

    /**
     * 修改散戶AI類的市價賣出操作方法 - 使用新的市價單API
     */
    private int 市價賣出操作(int sellAmount) {
        int hold = getAccumulatedStocks();
        if (hold < sellAmount) {
            // 持股不足
            return 0;
        }

        // 市價單門檻化：僅在強趨勢與高速度時允許
        try {
            double tps = model != null ? model.readRecentTPSForActor(40) : 0.0;
            double imb = model != null ? model.readRecentTickImbalanceForActor(40) : 0.0;
            boolean strongFlow = (tps >= 2.0) && (imb < -0.15); // 可調參
            if (!strongFlow) {
                // 降級為限價單：貼近賣一/買一之間（避免砍賣）
                double px = stock.getPrice();
                try {
                    List<Order> topBuys = orderBook.getTopBuyOrders(1);
                    List<Order> topSells = orderBook.getTopSellOrders(1);
                    double bestBid = (!topBuys.isEmpty() && topBuys.get(0) != null) ? topBuys.get(0).getPrice() : 0.0;
                    double bestAsk = (!topSells.isEmpty() && topSells.get(0) != null) ? topSells.get(0).getPrice() : 0.0;
                    if (bestAsk > 0) {
                        double tick = orderBook.getTickSize(bestAsk);
                        px = bestAsk - tick; // 只讓一檔，提高成交但不砍太多
                    }
                    if (bestBid > 0) px = Math.max(px, bestBid);
                } catch (Exception ignore) { logOptionalFailure(ignore); }
                px = orderBook.adjustPriceToUnit(px);
                return submitTrackedLimitOrder(OrderSide.SELL, sellAmount, px,
                        "retail limit sell") ? sellAmount : 0;
            }
        } catch (Exception ignore) { logOptionalFailure(ignore); }

        // 使用新的市價賣單API
        var result = executeIntent(orderBook, OrderIntent.market(OrderSide.SELL,
                sellAmount, "retail market sell"));
        return result.execution() != null ? result.execution().filledVolume() : 0;
    }

    /** Executes a validated machine intent through the same risk and order pipeline as every other trader. */
    public boolean prepareBotExecution(MarketSnapshot snapshot) {
        if (snapshot == null) return false;
        assertCareerDecisionMutationAdmitted();
        if (orderBook == null && model != null && !model.isCareerSession()
                && model.getOrderBook() != null && model.getStock() != null) {
            bindTradingContext(model.getOrderBook(), model.getStock());
        }
        if (orderBook == null) return false;
        orderCancelCounter++;
        if (orderCancelCounter >= ORDER_CANCEL_INTERVAL) {
            orderCancelCounter = 0;
            cancelOutdatedOrders();
        }
        if (snapshot.openOrderCount() >= 3) {
            refreshOwnOrders();
            return false;
        }
        return true;
    }

    /**
     * Executes an already converted intent through the existing Trader pipeline.
     * The caller must invoke {@link #prepareBotExecution(MarketSnapshot)} once
     * before this method; this method never runs the legacy decision conversion.
     */
    public StrategyExecutionResult executePreparedIntent(OrderIntent intent, MarketSnapshot snapshot) {
        if (intent == null) {
            return new StrategyExecutionResult(false, null, null, "intent 不可為 null");
        }
        if (snapshot == null) {
            return new StrategyExecutionResult(false, null, null, "snapshot 不可為 null");
        }
        assertCareerDecisionMutationAdmitted();
        if (orderBook == null && model != null && !model.isCareerSession()
                && model.getOrderBook() != null && model.getStock() != null) {
            bindTradingContext(model.getOrderBook(), model.getStock());
        }
        if (orderBook == null) {
            return new StrategyExecutionResult(false, null, null, "OrderBook 尚未綁定");
        }
        StrategyExecutionResult result = executeIntent(orderBook, intent);
        if (result.accepted() && intent.type() == OrderType.LIMIT && result.submission() != null) {
            trackOrderCreation(result.submission().orderId());
            botOrderTicks.put(result.submission().orderId(), snapshot.tick());
        }
        botExecutionStatus = result.accepted()
                ? intent.side() + " " + intent.quantity() + "股：" + intent.reason()
                : "委託未接受：" + result.failureReason();
        return result;
    }

    /** Executes a validated machine decision through the existing intent pipeline. */
    public boolean executeBotDecision(BotDecision decision, MarketSnapshot snapshot) {
        return executeBotDecision(decision, snapshot, UnaryOperator.identity());
    }

    /** Executes a validated decision after a narrowly scoped intent-size adapter. */
    public boolean executeBotDecision(BotDecision decision, MarketSnapshot snapshot,
            UnaryOperator<OrderIntent> intentAdapter) {
        if (decision == null || snapshot == null) return false;
        assertCareerDecisionMutationAdmitted();
        java.util.Objects.requireNonNull(intentAdapter, "intentAdapter");
        if (!prepareBotExecution(snapshot)) return orderBook != null;
        botExecutionStatus = decision.reason();
        if (decision.action() == BotDecision.Action.HOLD || decision.confidence() < 0.20) return true;

        OrderSide side = decision.action() == BotDecision.Action.BUY ? OrderSide.BUY : OrderSide.SELL;
        int quantity;
        if (side == OrderSide.BUY) {
            quantity = (int) Math.floor(account.getAvailableFunds() * decision.quantityRatio()
                    / Math.max(0.01, snapshot.price()));
            quantity = Math.min(quantity, maxBotBuyQuantityWithinHardLimit(snapshot, decision));
        } else {
            quantity = (int) Math.floor(account.getStockInventory() * decision.quantityRatio());
            if (decision.quantityRatio() > 0 && account.getStockInventory() > 0)
                quantity = Math.max(1, quantity);
        }
        if (quantity <= 0) {
            botExecutionStatus = "無可下單數量（可用資金／持股／部位限制）";
            return true;
        }

        OrderIntent intent;
        if (decision.orderType() == OrderType.MARKET) {
            intent = OrderIntent.market(side, quantity, "elite AI: " + decision.reason());
        } else {
            double reference = side == OrderSide.BUY && snapshot.bestBid() > 0.0
                    ? snapshot.bestBid()
                    : side == OrderSide.SELL && snapshot.bestAsk() > 0.0
                            ? snapshot.bestAsk() : snapshot.price();
            double tick = orderBook.getTickSize(reference);
            double price = orderBook.adjustPriceToUnit(Math.max(0.01,
                    reference + decision.priceOffsetTicks() * tick));
            intent = decision.orderType() == OrderType.FOK
                    ? OrderIntent.fok(side, quantity, price, "elite AI: " + decision.reason())
                    : OrderIntent.limit(side, quantity, price, "elite AI: " + decision.reason());
        }
        intent = intentAdapter.apply(intent);
        if (intent == null) {
            botExecutionStatus = "委託略過：注意力效果將數量縮至零";
            return true;
        }
        var result = executeIntent(orderBook, intent);
        if (result.accepted() && decision.orderType() == OrderType.LIMIT && result.submission() != null) {
            trackOrderCreation(result.submission().orderId());
            botOrderTicks.put(result.submission().orderId(), snapshot.tick());
        }
        botExecutionStatus = result.accepted()
                ? decision.action() + " " + intent.quantity() + "股：" + decision.reason()
                : "委託未接受：" + result.failureReason();
        return result.accepted();
    }

    /**
     * Final bot-side guard shared by local and API decisions. Outstanding buy orders reserve
     * position headroom so several accepted orders cannot jointly cross the 15% hard limit.
     */
    private int maxBotBuyQuantityWithinHardLimit(MarketSnapshot snapshot, BotDecision decision) {
        double markPrice = Math.max(0.01, Math.max(snapshot.price(), snapshot.bestAsk()));
        if (decision.orderType() == OrderType.MARKET) {
            markPrice *= 1.0 + orderBook.getMaxMarketSlippageRatio();
        } else {
            double reference = snapshot.bestBid() > 0.0 ? snapshot.bestBid() : snapshot.price();
            double tick = orderBook.getTickSize(reference);
            double limitPrice = orderBook.adjustPriceToUnit(Math.max(0.01,
                    reference + decision.priceOffsetTicks() * tick));
            markPrice = Math.max(markPrice, limitPrice);
        }
        double equity = account.getTotalFunds() + account.getTotalStocks() * markPrice;
        long pendingBuyStocks = queryBuyOrdersAtCareerCallsite(
                OrderBook.CareerOrderBookQueryCallsite.RETAIL_DECISION_PENDING_BUY).stream()
                .filter(order -> order.getTrader() == this)
                .mapToLong(Order::getVolume)
                .sum();
        double projectedPositionRatio = (account.getTotalStocks() + pendingBuyStocks)
                * markPrice / Math.max(0.01, equity);
        if (projectedPositionRatio >= BotRiskManager.SOFT_POSITION_LIMIT_RATIO) return 0;
        long maxPositionStocks = (long) Math.floor(
                equity * BotRiskManager.HARD_POSITION_LIMIT_RATIO / markPrice);
        long remaining = maxPositionStocks - account.getTotalStocks() - pendingBuyStocks;
        return remaining <= 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, remaining);
    }

    private void refreshOwnOrders() {
        List<Order> ownOrders = new ArrayList<>();
        ownOrders.addAll(queryBuyOrdersAtCareerCallsite(
                OrderBook.CareerOrderBookQueryCallsite.RETAIL_DECISION_REFRESH_OWN_BUY)
                .stream().filter(o -> o.getTrader() == this).toList());
        ownOrders.addAll(querySellOrdersAtCareerCallsite(
                OrderBook.CareerOrderBookQueryCallsite.RETAIL_DECISION_REFRESH_OWN_SELL)
                .stream().filter(o -> o.getTrader() == this).toList());
        for (Order order : ownOrders) {
            boolean cancelled = orderBook.cancelOrder(order.getId());
            if (cancelled || model == null || !model.isCareerSession()) {
                orderAges.remove(order.getId());
            }
        }
    }

    private List<Order> queryBuyOrdersAtCareerCallsite(
            OrderBook.CareerOrderBookQueryCallsite callsite) {
        try (OrderBook.CareerOrderBookQueryCallsiteScope ignored =
                orderBook.beginCareerOrderBookQueryCallsite(callsite)) {
            return orderBook.getBuyOrders();
        }
    }

    private List<Order> querySellOrdersAtCareerCallsite(
            OrderBook.CareerOrderBookQueryCallsite callsite) {
        try (OrderBook.CareerOrderBookQueryCallsiteScope ignored =
                orderBook.beginCareerOrderBookQueryCallsite(callsite)) {
            return orderBook.getSellOrders();
        }
    }

    /**
     * 限價買入操作 - 增強版，支援多種訂單類型
     *
     * @param amount 欲買股數
     * @param suggestedPrice 系統計算的建議價格
     * @return 實際買入股數 (0=失敗)
     */
    private int 限價買入操作(int amount, double suggestedPrice) {
        double funds = account.getAvailableFunds();
        double currentPrice = stock.getPrice();

        // 處理價格輸入 - 使用智能決策或手動輸入
        double finalPrice = 處理買入價格輸入(amount, suggestedPrice, currentPrice, funds);

        if (finalPrice <= 0) {
            return 0;
        }

        // 檢查資金
        double totalCost = finalPrice * amount;
        if (funds < totalCost) {
            return 0;
        }

        // 決定訂單類型 (根據隨機性和當前模式)
        if (random.nextDouble() < 0.1) {
            // 10% 機率使用FOK訂單
            boolean success = executeIntent(orderBook, OrderIntent.fok(OrderSide.BUY,
                    amount, finalPrice, "retail FOK buy")).accepted();
            if (success) {
                logger.info("提交FOK買單成功：" + amount + " 股，價格 " + finalPrice, "RETAIL_INVESTOR_DECISION");
                return amount;
            } else {
                logger.info("提交FOK買單失敗：無法完全滿足，quantity=" + amount, "RETAIL_INVESTOR_DECISION");
                return 0;
            }
        } else {
            // 90% 機率使用普通限價單
            return submitTrackedLimitOrder(OrderSide.BUY, amount, finalPrice,
                    "retail limit buy") ? amount : 0;
        }
    }

    /**
     * 處理買入價格輸入 - 增強版，讓AI散戶可以根據市場情況自由決定價格
     *
     * @param amount 買入數量
     * @param suggestedPrice 建議價格
     * @param currentPrice 當前市價
     * @param funds 可用資金
     * @return 最終決定的價格
     */
    private double 處理買入價格輸入(int amount, double suggestedPrice, double currentPrice, double funds) {
        return 智能決定買入價格(suggestedPrice, currentPrice);
    }

    /**
     * 智能決定買入價格 考慮多種因素來確定一個合理的買入價格
     *
     * @param suggestedPrice 系統建議價格
     * @param currentPrice 當前市價
     * @return 智能決定的買入價格
     */
    private double 智能決定買入價格(double suggestedPrice, double currentPrice) {
        // 獲取市場分析數據
        double sma = model.calculateMarketSmaForActor();
        double rsi = model.getMarketRsiForActor();
        double volatility = model.getCachedMarketVolatilityForActor();

        logger.debug(String.format(
                "散戶%s 智能買入定價開始：當前價格=%.2f, 建議價格=%.2f, SMA=%.2f, RSI=%.2f, 波動性=%.4f",
                traderID, currentPrice, suggestedPrice, sma, rsi, volatility
        ), "RETAIL_INVESTOR_PRICING");

        // 1. 基於市場狀況的決策因子
        double marketConditionFactor = 0.0;

        // 1.1 RSI因子 (RSI低時更願意買入，但價格可能會更低)
        double rsiFactor = 0.0;
        if (!Double.isNaN(rsi)) {
            // RSI < 30 (超賣) - 願意更接近市價買入
            // RSI > 70 (超買) - 應該出價更低以等待回調
            if (rsi < 30) {
                rsiFactor = 0.02; // 願意付出接近市價
            } else if (rsi > 70) {
                rsiFactor = -0.05; // 降低買入價以等待回調
            } else {
                // 30-70 之間線性映射
                rsiFactor = 0.02 - ((rsi - 30) / 40.0) * 0.07;
            }
        }

        // 1.2 波動率因子 (高波動應該更謹慎)
        double volatilityFactor = Math.min(-0.01 * volatility * 100, -0.001);

        // 1.3 價格與SMA的關係 (低於SMA時更願意買入)
        double smaDiffFactor = 0.0;
        if (!Double.isNaN(sma) && sma > 0) {
            double priceDiffPercent = (currentPrice - sma) / sma;
            if (priceDiffPercent < -0.05) {
                // 已經低於SMA 5%，可能是好買點
                smaDiffFactor = 0.01;
            } else if (priceDiffPercent > 0.05) {
                // 高於SMA 5%，應該等待下跌
                smaDiffFactor = -0.02;
            } else {
                // 接近SMA，適度調整
                smaDiffFactor = -priceDiffPercent * 0.2;
            }
        }

        // 2. 個性化因子 (每個散戶有不同特性)
        double personalityFactor = 0.0;

        // 2.1 隨機性 (模擬散戶常有的不理性)
        double randomFactor = (random.nextDouble() - 0.5) * 0.04;

        // 2.2 風險偏好 (可以根據traderID固定或其他特徵來決定)
        double riskAppetite = (traderID.hashCode() % 10) / 100.0; // -0.05 ~ 0.04

        // 2.3 急迫感 (想要快速成交還是願意等待更好價格)
        double urgencyFactor = 0.0;
        if (ignoreThreshold) {
            // 忽略閾值的交易者通常更急迫
            urgencyFactor = 0.02;
        } else {
            // 遵守閾值的通常更有耐心
            urgencyFactor = -0.01;
        }

        // 3. 市場技術分析建議價與當前價的差異
        double suggestedDiff = (suggestedPrice - currentPrice) / currentPrice;
        double technicalFactor = suggestedDiff * 0.5; // 採納50%的技術建議

        // 4. 綜合所有因子
        marketConditionFactor = rsiFactor + volatilityFactor + smaDiffFactor;
        personalityFactor = randomFactor + riskAppetite + urgencyFactor;

        // 計算最終價格調整因子 (各因子權重可調)
        double priceFactor = marketConditionFactor * 0.5 + personalityFactor * 0.3 + technicalFactor * 0.2;

        // 限制調整範圍在 -8% ~ +3% 之間 (買入價通常不會高太多)
        priceFactor = Math.max(-0.08, Math.min(priceFactor, 0.03));

        // 計算最終價格
        double finalPrice = currentPrice * (1 + priceFactor);

        // 調整為市場最小單位並返回
        double adjustedPrice = orderBook.adjustPriceToUnit(finalPrice);

        logger.debug(String.format(
                "散戶%s 智能買入定價因子：RSI因子=%.4f, 波動因子=%.4f, SMA因子=%.4f, 隨機因子=%.4f, 風險偏好=%.4f, 急迫因子=%.4f",
                traderID, rsiFactor, volatilityFactor, smaDiffFactor, randomFactor, riskAppetite, urgencyFactor
        ), "RETAIL_INVESTOR_PRICING");

        logger.info(String.format(
                "散戶%s 智能買入定價結果：市價=%.2f, 計算價格=%.2f, 價格調整=%.2f%%, 市場因子=%.4f, 個性因子=%.4f, 技術因子=%.4f",
                traderID, currentPrice, adjustedPrice, priceFactor * 100, marketConditionFactor, personalityFactor, technicalFactor
        ), "RETAIL_INVESTOR_PRICING");

        return adjustedPrice;
    }

    /**
     * 限價賣出操作 - 增強版，支援多種訂單類型
     *
     * @param amount 欲賣股數
     * @param suggestedPrice 系統計算的建議價格
     * @return 實際賣出股數 (0=失敗)
     */
    private int 限價賣出操作(int amount, double suggestedPrice) {
        int hold = getAccumulatedStocks();
        double currentPrice = stock.getPrice();

        // 檢查持股是否足夠
        if (hold < amount) {
            return 0;
        }

        // 處理價格輸入 - 使用智能決策或手動輸入
        double finalPrice = 處理賣出價格輸入(amount, suggestedPrice, currentPrice, hold);

        if (finalPrice <= 0) {
            return 0; // 使用者取消或輸入錯誤
        }

        // 決定訂單類型 (根據隨機性和當前模式)
        if (random.nextDouble() < 0.1) {
            // 10% 機率使用FOK訂單
            boolean success = executeIntent(orderBook, OrderIntent.fok(OrderSide.SELL,
                    amount, finalPrice, "retail FOK sell")).accepted();
            if (success) {
                logger.info("提交FOK賣單成功：" + amount + " 股，價格 " + finalPrice, "RETAIL_INVESTOR_DECISION");
                return amount;
            } else {
                logger.info("提交FOK賣單失敗：無法完全滿足，quantity=" + amount, "RETAIL_INVESTOR_DECISION");
                return 0;
            }
        } else {
            // 90% 機率使用普通限價單
            return submitTrackedLimitOrder(OrderSide.SELL, amount, finalPrice,
                    "retail limit sell") ? amount : 0;
        }
    }

    /**
     * 處理賣出價格輸入 - 增強版，讓AI散戶可以根據市場情況自由決定價格
     *
     * @param amount 賣出數量
     * @param suggestedPrice 建議價格
     * @param currentPrice 當前市價
     * @param hold 持有股數
     * @return 最終決定的價格
     */
    private double 處理賣出價格輸入(int amount, double suggestedPrice, double currentPrice, int hold) {
        return 智能決定賣出價格(suggestedPrice, currentPrice);
    }

    /**
     * 智能決定賣出價格 考慮多種因素來確定一個合理的賣出價格
     *
     * @param suggestedPrice 系統建議價格
     * @param currentPrice 當前市價
     * @return 智能決定的賣出價格
     */
    private double 智能決定賣出價格(double suggestedPrice, double currentPrice) {
        // 獲取市場分析數據
        double sma = model.calculateMarketSmaForActor();
        double rsi = model.getMarketRsiForActor();
        double volatility = model.getCachedMarketVolatilityForActor();

        logger.debug(String.format(
                "散戶%s 智能賣出定價開始：當前價格=%.2f, 建議價格=%.2f, SMA=%.2f, RSI=%.2f, 波動性=%.4f",
                traderID, currentPrice, suggestedPrice, sma, rsi, volatility
        ), "RETAIL_INVESTOR_PRICING");

        // 1. 基於市場狀況的決策因子
        double marketConditionFactor = 0.0;

        // 1.1 RSI因子 (RSI高時更願意賣出，但希望價格更高)
        double rsiFactor = 0.0;
        if (!Double.isNaN(rsi)) {
            // RSI > 70 (超買) - 市場可能會繼續上漲，要求更高價格
            // RSI < 30 (超賣) - 市場可能還會下跌，應盡快賣出
            if (rsi > 70) {
                rsiFactor = 0.03; // 要求更高價格
            } else if (rsi < 30) {
                rsiFactor = -0.02; // 接受更低價格以確保成交
            } else {
                // 30-70 之間線性映射
                rsiFactor = -0.02 + ((rsi - 30) / 40.0) * 0.05;
            }
        }

        logger.debug(String.format(
                "散戶%s 智能賣出RSI因子：RSI=%.2f, RSI因子=%.4f",
                traderID, rsi, rsiFactor
        ), "RETAIL_INVESTOR_PRICING");

        // 1.2 波動率因子 (高波動時要求風險溢價)
        double volatilityFactor = Math.min(0.02 * volatility * 100, 0.05);

        logger.debug(String.format(
                "散戶%s 智能賣出波動因子：波動性=%.4f, 波動因子=%.4f",
                traderID, volatility, volatilityFactor
        ), "RETAIL_INVESTOR_PRICING");

        // 1.3 價格與SMA的關係 (高於SMA時更願意賣出)
        double smaDiffFactor = 0.0;
        if (!Double.isNaN(sma) && sma > 0) {
            double priceDiffPercent = (currentPrice - sma) / sma;
            if (priceDiffPercent > 0.05) {
                // 已經高於SMA 5%，可能是好賣點
                smaDiffFactor = 0.02;
            } else if (priceDiffPercent < -0.05) {
                // 低於SMA 5%，應該等待反彈
                smaDiffFactor = 0.04;
            } else {
                // 接近SMA，適度調整
                smaDiffFactor = priceDiffPercent * 0.3;
            }
        }

        logger.debug(String.format(
                "散戶%s 智能賣出SMA因子：SMA=%.2f, 價格差異百分比=%.2f%%, SMA因子=%.4f",
                traderID, sma, (sma > 0 ? ((currentPrice - sma) / sma) * 100 : 0), smaDiffFactor
        ), "RETAIL_INVESTOR_PRICING");

        // 2. 個性化因子 (每個散戶有不同特性)
        double personalityFactor = 0.0;

        // 2.1 隨機性 (模擬散戶常有的不理性)
        double randomFactor = (random.nextDouble() - 0.3) * 0.05; // 偏向略高的隨機值

        logger.debug(String.format(
                "散戶%s 智能賣出隨機因子：隨機因子=%.4f",
                traderID, randomFactor
        ), "RETAIL_INVESTOR_PRICING");

        // 2.2 風險偏好 (可以根據traderID固定或其他特徵來決定)
        double riskAppetite = (traderID.hashCode() % 10) / 100.0; // -0.05 ~ 0.04

        logger.debug(String.format(
                "散戶%s 智能賣出風險偏好：風險偏好=%.4f, traderID=%s",
                traderID, riskAppetite, traderID
        ), "RETAIL_INVESTOR_PRICING");

        // 2.3 急迫感 (想要快速成交還是願意等待更好價格)
        double urgencyFactor = 0.0;
        if (ignoreThreshold) {
            // 忽略閾值的交易者通常更急迫
            urgencyFactor = -0.01;
        } else {
            // 遵守閾值的通常更有耐心
            urgencyFactor = 0.02;
        }

        logger.debug(String.format(
                "散戶%s 智能賣出急迫因子：忽略門檻=%b, 急迫因子=%.4f",
                traderID, ignoreThreshold, urgencyFactor
        ), "RETAIL_INVESTOR_PRICING");

        // 3. 市場技術分析建議價與當前價的差異
        double suggestedDiff = (suggestedPrice - currentPrice) / currentPrice;
        double technicalFactor = suggestedDiff * 0.6; // 採納60%的技術建議

        logger.debug(String.format(
                "散戶%s 智能賣出技術因子：建議價格=%.2f, 當前價格=%.2f, 差異百分比=%.2f%%, 技術因子=%.4f",
                traderID, suggestedPrice, currentPrice, suggestedDiff * 100, technicalFactor
        ), "RETAIL_INVESTOR_PRICING");

        // 4. 綜合所有因子
        marketConditionFactor = rsiFactor + volatilityFactor + smaDiffFactor;
        personalityFactor = randomFactor + riskAppetite + urgencyFactor;

        // 計算最終價格調整因子 (各因子權重可調)
        double priceFactor = marketConditionFactor * 0.45 + personalityFactor * 0.3 + technicalFactor * 0.25;

        logger.debug(String.format(
                "散戶%s 智能賣出綜合因子：市場因子=%.4f(權重=45%%), 個性因子=%.4f(權重=30%%), 技術因子=%.4f(權重=25%%)",
                traderID, marketConditionFactor, personalityFactor, technicalFactor
        ), "RETAIL_INVESTOR_PRICING");

        // 限制調整範圍在 -3% ~ +8% 之間 (賣出價通常不會低太多)
        double originalPriceFactor = priceFactor;
        priceFactor = Math.max(-0.03, Math.min(priceFactor, 0.08));

        if (originalPriceFactor != priceFactor) {
            logger.debug(String.format(
                    "散戶%s 智能賣出範圍調整：原始調整因子=%.4f, 限制後因子=%.4f",
                    traderID, originalPriceFactor, priceFactor
            ), "RETAIL_INVESTOR_PRICING");
        }

        // 計算最終價格
        double finalPrice = currentPrice * (1 + priceFactor);

        // 調整為市場最小單位並返回
        double adjustedPrice = orderBook.adjustPriceToUnit(finalPrice);

        if (finalPrice != adjustedPrice) {
            logger.debug(String.format(
                    "散戶%s 智能賣出市場單位調整：計算價格=%.4f, 調整後價格=%.4f",
                    traderID, finalPrice, adjustedPrice
            ), "RETAIL_INVESTOR_PRICING");
        }

        logger.info(String.format(
                "散戶%s 智能賣出定價結果：市價=%.2f, 計算價格=%.2f, 價格調整=%.2f%%, 市場因子=%.4f, 個性因子=%.4f, 技術因子=%.4f",
                traderID, currentPrice, adjustedPrice, priceFactor * 100, marketConditionFactor, personalityFactor, technicalFactor
        ), "RETAIL_INVESTOR_PRICING");

        return adjustedPrice;
    }

    // ========== 工具/輔助函數 ==========
    /**
     * 計算交易量，根據波動性調整頭寸大小
     */
    private int calculateTransactionVolume(double availableFunds, double currentPrice, double volatility) {
        // 波動性高 -> 減少頭寸（注意 volatility 是「價格標準差」，先轉成比例）
        double maxShares = (currentPrice > 0) ? (availableFunds / currentPrice) : 0.0;
        double volRatio = (currentPrice > 0) ? Math.abs(volatility) / currentPrice : 0.0;

        // 散戶保守：單筆使用資金比例（riskPerTrade）再乘個人風格，但有硬上限
        double base = riskPerTrade; // 例如 3%
        double eventScale = 1.0;
        try { if (model != null) eventScale = model.getEventPositionScale(); }
        catch (Exception ignore) { logOptionalFailure(ignore); }
        // 指標倉位縮放：MACD 多頭偏 >0 放大、空頭 <0 縮小；K>80 減倉，K<20 放大
        double techScale = 1.0;
        try {
            double macdHist = model.readLastMacdHistForActor();
            double k = model.readLastKForActor();
            if (!Double.isNaN(macdHist)) {
                techScale *= (1.0 + Math.max(-0.2, Math.min(0.2, macdHist * 0.5))); // ±20%
            }
            if (!Double.isNaN(k)) {
                if (k > 80) techScale *= 0.85; else if (k < 20) techScale *= 1.15;
            }
        } catch (Exception ignore) { logOptionalFailure(ignore); }
        double desiredShares = maxShares * base * this.riskFactor * eventScale * techScale;

        // 波動越大越縮（比原先更強）
        desiredShares *= 1.0 / (1.0 + 5.0 * volRatio);

        // 硬上限：單筆最多動用可買股數的 12%（避免一口氣把錢打光）
        desiredShares = Math.min(desiredShares, maxShares * 0.12);

        int result = (int) Math.max(1, Math.floor(desiredShares));

        logger.debug(String.format(
                "散戶%s 計算買入量：可用資金=%.2f, 當前價格=%.2f, 波動性=%.4f, 風險係數=%.4f, 計算結果=%d",
                traderID, availableFunds, currentPrice, volatility, riskPerTrade, result
        ), "RETAIL_INVESTOR_VOLUME");

        return result;
    }

    /**
     * 計算賣出量，根據波動性調整頭寸大小
     */
    private int calculateSellVolume(double priceDifferenceRatio, double volatility) {
        double eventScale = 1.0;
        try { if (model != null) eventScale = model.getEventPositionScale(); }
        catch (Exception ignore) { logOptionalFailure(ignore); }
        double positionSize = getAccumulatedStocks() * (0.15 + 0.45 * random.nextDouble()) * (1 / (1 + volatility)) * eventScale;
        int result = (int) Math.max(1, positionSize);

        logger.debug(String.format(
                "散戶%s 計算賣出量：當前持股=%d, 價格差異比率=%.4f, 波動性=%.4f, 計算結果=%d",
                traderID, getAccumulatedStocks(), priceDifferenceRatio, volatility, result
        ), "RETAIL_INVESTOR_VOLUME");

        return result;
    }

    /**
     * 設置停損 & 止盈價格
     */
    private void setStopLossAndTakeProfit(double currentPrice, double volatility) {
        // 用「波動比例」設停損/止盈；基準以平均成本為主（更貼近真實交易）
        double basePrice = (averageCostPrice > 0) ? averageCostPrice : currentPrice;
        double volRatio = (basePrice > 0) ? Math.abs(volatility) / basePrice : 0.0;
        double slPct = Math.max(0.01, Math.min(0.05, 0.012 + 2.0 * volRatio));   // 1% ~ 5%
        double tpPct = Math.max(0.015, Math.min(0.08, 0.020 + 3.0 * volRatio)); // 1.5% ~ 8%

        stopLossPrice = basePrice * (1.0 - slPct);
        takeProfitPrice = basePrice * (1.0 + tpPct);

        logger.debug(String.format(
                "散戶%s 設置新停損/止盈點：入場價=%.2f, 停損價=%.2f, 止盈價=%.2f, 波動性=%.4f",
                traderID, basePrice, stopLossPrice, takeProfitPrice, volatility
        ), "RETAIL_INVESTOR_STOP_POINTS");
    }

    // === 損益/冷卻輔助 ===
    private int getTotalPosition() {
        try { return account != null ? account.getTotalStocks() : 0; } catch (Exception ignore) { return 0; }
    }

    private void touchTradeStep() {
        try { if (model != null) lastTradeStep = model.getTimeStep(); }
        catch (Exception ignore) { logOptionalFailure(ignore); }
    }

    private void onRealizedPnlDelta(double pnlDelta) {
        if (pnlDelta < 0) {
            consecutiveLosses++;
        } else if (pnlDelta > 0) {
            consecutiveLosses = 0;
        }
        // 連虧越多，冷卻越久（避免一路凹單）
        if (consecutiveLosses >= 2) {
            int perLoss = 20;
            try {
                StockMarketModel.RetailStrategyConfig cfg = retailCfgCache != null ? retailCfgCache : StockMarketModel.RetailStrategyConfig.defaults();
                perLoss = Math.max(0, Math.min(500, cfg.lossCooldownPerLoss));
            } catch (Exception ignore) { logOptionalFailure(ignore); }
            cooldownSteps = Math.min(500, perLoss * consecutiveLosses);
        }
    }

    private void tickCooldown() {
        if (cooldownSteps > 0) cooldownSteps--;
        // 防過度交易：剛成交後至少等幾個 tick
        int minWait = 2 + Math.min(8, consecutiveLosses * 2);
        try {
            StockMarketModel.RetailStrategyConfig cfg = retailCfgCache != null ? retailCfgCache : StockMarketModel.RetailStrategyConfig.defaults();
            minWait = Math.max(0, Math.min(200, cfg.minTradeWaitTicks)) + Math.min(20, consecutiveLosses * 2);
        } catch (Exception ignore) { logOptionalFailure(ignore); }
        try {
            if (model != null && (model.getTimeStep() - lastTradeStep) < minWait) {
                cooldownSteps = Math.max(cooldownSteps, minWait - (model.getTimeStep() - lastTradeStep));
            }
        } catch (Exception ignore) { logOptionalFailure(ignore); }
    }

    private void assertCareerDecisionMutationAdmitted() {
        assertCareerDecisionMutationAdmitted(model);
    }

    private void assertCareerDecisionMutationAdmitted(StockMarketModel requestedModel) {
        StockMarketModel owner = model;
        boolean careerRequested = requestedModel != null && requestedModel.isCareerSession();
        if ((owner == null || !owner.isCareerSession()) && !careerRequested) return;
        if (owner == null || !owner.isCareerSession() || requestedModel != owner) {
            throw new IllegalStateException("Career retail decision must use its bound model");
        }
        owner.assertCareerOrderAdmissionAllowed(
                StockMarketModel.CareerOrderMutation.PROCESS_ORDERS, null, this);
    }

    private void assertCareerTradeMutationAdmitted() {
        if (model != null && model.isCareerSession()) {
            model.assertCareerOrderAdmissionAllowed(
                    StockMarketModel.CareerOrderMutation.RECORD_TRANSACTION, null, this);
        }
    }

    /**
     * 是否忽略門檻
     */
    public boolean shouldIgnoreThreshold() {
        return ignoreThreshold;
    }

    /**
     * 獲取散戶持股
     */
    public int getAccumulatedStocks() {
        return account.getStockInventory();
    }

    /**
     * 獲取散戶現金
     */
    public double getCash() {
        return account.getAvailableFunds();
    }

    /**
     * 散戶 ID
     */
    public String getTraderID() {
        return traderID;
    }

    /**
     * 初始資金（用於個別損益計算）
     */
    public double getInitialCash() {
        return initialCash;
    }

    public double getAverageCostPrice() { return averageCostPrice; }

    public double getRealizedPnl() { return realizedPnl; }

    /**
     * 買入門檻
     */
    public double getBuyThreshold() {
        return buyThreshold;
    }

    /**
     * 賣出門檻
     */
    public double getSellThreshold() {
        return sellThreshold;
    }

    /** Package-local RNG ownership seam for the model continuation registry. */
    Random gameplayRandom() {
        if (model != null && model.isCareerSession()) {
            throw new IllegalStateException("Career retail gameplay RNG is owned by the model registry");
        }
        return random;
    }

    /** Profile initialization stream; it is captured even though production use is constructor-only. */
    Random profileRandom() {
        if (model != null && model.isCareerSession()) {
            if (careerProfileRandomTransferred) {
                throw new IllegalStateException("Career retail profile RNG was already transferred");
            }
            careerProfileRandomTransferred = true;
        }
        return randProfile;
    }

    /**
     * 動量交易 (若需要可擴充)
     */
    private int calculateMomentumVolume(double volatility) {
        return (int) (500 * volatility * (0.8 + random.nextDouble() * 0.4));
    }

    private boolean actByProfile(double currentPrice, double sma, double rsi, double volatility,
                                 double actionProbability, double availableFunds,
                                 StringBuilder decisionReason, Stock stock) {
        try {
            // 個人化下單量倍率
            double riskAdj = Math.max(0.5, Math.min(this.riskFactor, 1.5));

            switch (this.profile) {
                case MOMENTUM: {
                    // 趨勢向上且波動偏高 → 偏好市價追價小量買入
                    if (sma > 0 && currentPrice > sma && volatility > 0.02 && actionProbability < 0.35) {
                        int buyAmount = (int) Math.max(1, calculateTransactionVolume(availableFunds, currentPrice, volatility) * 0.5 * riskAdj);
                        if (buyAmount > 0) {
                            if (random.nextDouble() < marketOrderBias) {
                                int done = 市價買入操作(buyAmount);
                                if (done > 0) {
                                    decisionReason.append("[MOMENTUM] 市價追漲 ").append(done).append(" 股\n");
                                    setStopLossAndTakeProfit(currentPrice, volatility);
                                    return true;
                                }
                            } else {
                                double px = computeBuyLimitPrice(currentPrice, sma, rsi, volatility * 0.8);
                                int done = 限價買入操作(buyAmount, px);
                                if (done > 0) {
                                    decisionReason.append("[MOMENTUM] 限價跟隨 ").append(done).append(" 股 @").append(px).append("\n");
                                    setStopLossAndTakeProfit(currentPrice, volatility);
                                    return true;
                                }
                            }
                        }
                    }
                    break;
                }
                case CONTRARIAN: {
                    // 當前價顯著偏離 SMA 就反向操作
                    if (sma > 0) {
                        double diff = (currentPrice - sma) / sma;
                        if (diff < -0.04 && availableFunds >= currentPrice && actionProbability < 0.5) {
                            // 低於均線 → 逆向買入
                            int buyAmount = (int) Math.max(1, calculateTransactionVolume(availableFunds, currentPrice, volatility) * 0.7 * riskAdj);
                            double px = computeBuyLimitPrice(currentPrice, sma, rsi, volatility);
                            int done = 限價買入操作(buyAmount, px);
                            if (done > 0) {
                                decisionReason.append("[CONTRARIAN] 逆向抄底 ").append(done).append(" 股 @").append(px).append("\n");
                                setStopLossAndTakeProfit(currentPrice, volatility);
                                return true;
                            }
                        } else if (diff > 0.06 && getAccumulatedStocks() > 0 && actionProbability < 0.5) {
                            // 高於均線 → 逆向獲利了結
                            int sellAmount = (int) Math.max(1, calculateSellVolume(diff, volatility) * 0.6 * riskAdj);
                            double px = computeSellLimitPrice(currentPrice, sma, rsi, volatility);
                            int done = 限價賣出操作(sellAmount, px);
                            if (done > 0) {
                                decisionReason.append("[CONTRARIAN] 逆向了結 ").append(done).append(" 股 @").append(px).append("\n");
                                return true;
                            }
                        }
                    }
                    break;
                }
                case VALUE: {
                    // 低估（價格低於 SMA 一定幅度）才分批買入，偏好多用 FOK 小筆成交
                    if (sma > 0) {
                        double diff = (currentPrice - sma) / sma;
                        if (diff < -0.08 && actionProbability < 0.4) {
                            int buyAmount = (int) Math.max(1, calculateTransactionVolume(availableFunds, currentPrice, volatility) * 0.4 * riskAdj);
                            double px = computeBuyLimitPrice(currentPrice, sma, rsi, volatility * 1.2);
                            if (random.nextDouble() < fokBias) {
                                boolean ok = executeIntent(orderBook, OrderIntent.fok(OrderSide.BUY,
                                        buyAmount, px, "retail value FOK buy")).accepted();
                                if (ok) {
                                    decisionReason.append("[VALUE] FOK 價值買入 ").append(buyAmount).append(" 股 @").append(px).append("\n");
                                    setStopLossAndTakeProfit(currentPrice, volatility);
                                    return true;
                                }
                            } else {
                                int done = 限價買入操作(buyAmount, px);
                                if (done > 0) {
                                    decisionReason.append("[VALUE] 限價價值買入 ").append(done).append(" 股 @").append(px).append("\n");
                                    setStopLossAndTakeProfit(currentPrice, volatility);
                                    return true;
                                }
                            }
                        }
                    }
                    break;
                }
                case SCALPER: {
                    // 高波動/微利快進快出：小量市價單
                    if (volatility > 0.03) {
                        if (actionProbability < 0.3 && availableFunds >= currentPrice) {
                            int buyAmount = Math.max(1, (int) (5 * riskAdj));
                            int done = 市價買入操作(buyAmount);
                            if (done > 0) {
                                decisionReason.append("[SCALPER] 市價快進 ").append(done).append(" 股\n");
                                setStopLossAndTakeProfit(currentPrice, volatility);
                                return true;
                            }
                        } else if (actionProbability > 0.7 && getAccumulatedStocks() > 0) {
                            int sellAmount = Math.max(1, (int) (5 * riskAdj));
                            int done = 市價賣出操作(sellAmount);
                            if (done > 0) {
                                decisionReason.append("[SCALPER] 市價快出 ").append(done).append(" 股\n");
                                return true;
                            }
                        }
                    }
                    break;
                }
            }
        } catch (Exception e) {
            logger.warn("actByProfile 異常：" + e.getMessage(), "RETAIL_INVESTOR_DECISION");
        }
        return false;
    }
    
    /**
     * 取消過時或不合理的訂單
     */
    private void cancelOutdatedOrders() {
        if (orderBook == null) return;

        Stock currentStock = stock;
        if (currentStock == null && model != null && !model.isCareerSession()) {
            currentStock = model.getStock();
        }
        if (currentStock == null) return;
        
        double currentPrice = currentStock.getPrice();
        java.util.List<Order> myOrders = new java.util.ArrayList<>();
        
        // 收集所有自己的訂單
        myOrders.addAll(queryBuyOrdersAtCareerCallsite(
                OrderBook.CareerOrderBookQueryCallsite.RETAIL_DECISION_STALE_CANCEL_BUY).stream()
            .filter(o -> o.getTrader() == this)
            .collect(Collectors.toList()));
        myOrders.addAll(querySellOrdersAtCareerCallsite(
                OrderBook.CareerOrderBookQueryCallsite.RETAIL_DECISION_STALE_CANCEL_SELL).stream()
            .filter(o -> o.getTrader() == this)
            .collect(Collectors.toList()));

        orderAges.retain(myOrders.stream()
                .map(Order::getId)
                .collect(Collectors.toSet()));
        
        for (Order order : myOrders) {
            boolean shouldCancel = false;
            String reason = "";
            
            // 基本取消規則
            // 1. 訂單年齡過大
            if (orderAges.isOlderThan(order.getId(), MAX_ORDER_AGE_MS)) {
                shouldCancel = true;
                reason = "訂單存在時間過長";
            }
            
            // 2. 價格偏離過大（根據策略調整）
            double priceDeviation = Math.abs(order.getPrice() - currentPrice) / currentPrice;
            double maxDeviation = getMaxPriceDeviation();
            
            if (priceDeviation > maxDeviation) {
                shouldCancel = true;
                reason = String.format("價格偏離過大 (%.2f%%)", priceDeviation * 100);
            }
            
            // 3. 策略特定的取消邏輯
            if (!shouldCancel && shouldCancelByStrategy(order, currentPrice)) {
                shouldCancel = true;
                reason = "策略特定條件觸發";
            }
            
            // 執行取消
            if (shouldCancel) {
                boolean cancelled = orderBook.cancelOrder(order.getId());
                if (cancelled || model == null || !model.isCareerSession()) {
                    orderAges.remove(order.getId());
                    logger.info(String.format(
                        "【散戶訂單取消】%s %s訂單，價格=%.2f，原因=%s",
                        traderID, order.getType(), order.getPrice(), reason
                    ), "RETAIL_ORDER_CANCEL");
                }
            }
        }
    }
    
    /**
     * 根據當前策略獲取最大價格偏離
     */
    private double getMaxPriceDeviation() {
        switch (profile) {
            case AGGRESSIVE: return 0.15; // 激進型：15%
            case CONSERVATIVE: return 0.05; // 保守型：5%
            case MOMENTUM: return 0.20; // 動量型：20%
            case CONTRARIAN: return 0.12; // 逆勢型：12%
            case SCALPER: return 0.03; // 短線型：3%
            case SWING: return 0.10; // 波段型：10%
            case VALUE: return 0.08; // 價值型：8%
            default: return 0.10;
        }
    }
    
    /**
     * 根據策略判斷是否取消訂單
     */
    private boolean shouldCancelByStrategy(Order order, double currentPrice) {
        switch (profile) {
            case SCALPER:
                // 短線型：對小波動敏感，快速調整
                return Math.abs(order.getPrice() - currentPrice) / currentPrice > 0.02;
                
            case MOMENTUM:
                // 動量型：如果價格趨勢改變則取消
                if (order.getType().equals("buy") && currentPrice < order.getPrice() * 0.95) {
                    return true;
                }
                if (order.getType().equals("sell") && currentPrice > order.getPrice() * 1.05) {
                    return true;
                }
                break;
                
            case CONSERVATIVE:
                // 保守型：嚴格控制風險
                if (orderAges.isOlderThan(order.getId(), 60_000)) {
                    return true; // 1分鐘未成交就取消
                }
                break;
        }
        return false;
    }
    
    /**
     * 記錄訂單創建時間
     */
    private void trackOrderCreation(String orderId) {
        if (orderId != null) {
            orderAges.track(orderId);
        }
    }

    private boolean submitTrackedLimitOrder(OrderSide side, int quantity, double price, String reason) {
        var result = executeIntent(orderBook, OrderIntent.limit(side, quantity, price, reason));
        if (result.accepted() && result.submission() != null) {
            trackOrderCreation(result.submission().orderId());
            return true;
        }
        logger.warn("限價委託提交失敗：" + result.failureReason(), "RETAIL_ORDER_SUBMIT");
        return false;
    }
}
