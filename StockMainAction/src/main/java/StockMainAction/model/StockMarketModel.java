package StockMainAction.model;
import StockMainAction.model.core.Trader;

import StockMainAction.controller.TechnicalIndicatorsCalculator;
import StockMainAction.model.agent.ActorIdentityResolver;
import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.ImportantActorBinder;
import StockMainAction.model.agent.ImportantActorRegistry;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinCadenceProfile;
import StockMainAction.model.agent.KevinGoalDiagnosticsSnapshot;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.LaoWangRuntimeMode;
import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.agent.GoalShadowDiagnosticsSnapshot;
import StockMainAction.model.agent.LaoWangGoalAwareDiagnosticsSnapshot;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.agent.TransactionAttribution;
import StockMainAction.model.agent.TransactionAttributionIndex;
import StockMainAction.model.agent.ActorObservationAdapter;
import StockMainAction.model.agent.OwnerOpenOrderDiagnostic;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefDiagnosticSnapshot;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.core.MatchingMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.core.TransactionJournal;
import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.EliteBotCoordinator;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.OpenAiDecisionProvider;
import StockMainAction.model.bot.RegimeAwareBotStrategy;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.CandlePatternTracker;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.service.PersonalTradeService;
import StockMainAction.util.logging.MarketLogger;
import StockMainAction.util.logging.LogicAudit;
import java.util.AbstractMap.SimpleEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.time.Clock;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;
import javax.swing.SwingUtilities;
import StockMainAction.model.user.UserAccount;

/**
 * 股票市場模型 - 包含核心業務邏輯 作為MVC架構中的Model組件
 */
public class StockMarketModel implements AutoCloseable {

    private static final int LAO_WANG_RETAIL_INDEX = 2;
    private static final int KEVIN_RETAIL_INDEX = 3;

    // 市場核心對象
    private Stock stock;
    private OrderBook orderBook;
    private MarketAnalyzer marketAnalyzer;
    // 多個做市商（提供雙邊流動性）
    private List<MarketBehavior> marketMakers;
    private MainForceStrategyWithOrderBook mainForce;
    private List<RetailInvestorAI> retailInvestors;
    private PersonalAI userInvestor;
    private PersonalTradeService personalTradeService;
    // 小額噪音交易者（主動吃單/侵略性掛單，增加成交與波動）
    private List<NoiseTraderAI> noiseTraders;
    private List<InstitutionalTraderAI> institutionalInvestors;
    private final ImportantActorRegistry importantActorRegistry = ImportantActorRegistry.defaults();
    private volatile ActorIdentityResolver actorIdentityResolver = ActorIdentityResolver.empty();
    private volatile List<NamedAgentAdapter> namedActorAdapters = List.of();
    private final CandlePatternTracker candlePatternTracker = new CandlePatternTracker(10);
    private volatile List<EliteBotCoordinator> eliteBots = List.of();
    private volatile List<BotStrategy> localBotStrategies = List.of();
    private volatile KevinGoalCoordinator kevinGoalCoordinator;
    private volatile KevinGoalStrategyMode kevinGoalStrategyMode = KevinGoalStrategyMode.LEGACY;
    private volatile boolean kevinGoalStrategyMigrationEnabled;
    private volatile KevinCadenceProfile kevinCadenceProfile = KevinCadenceProfile.disabled();
    private volatile LaoWangRuntimeMode laoWangRuntimeMode = LaoWangRuntimeMode.LEGACY;
    private volatile LaoWangRuntime laoWangRuntime;
    private volatile BeliefRuntimeMode laoWangBeliefRuntimeMode = BeliefRuntimeMode.BELIEF_OFF;
    private volatile BlackSharkRuntimeMode blackSharkRuntimeMode = BlackSharkRuntimeMode.LEGACY;
    private volatile BlackSharkRuntime blackSharkRuntime;
    private volatile YongshengRuntimeMode yongshengRuntimeMode = YongshengRuntimeMode.LEGACY;
    private volatile YongshengRuntime yongshengRuntime;
    private volatile int eliteBotCount;
    private OpenAiDecisionProvider openAiDecisionProvider;
    private volatile int lastTradeVolume;

    private record BotMarketFrame(double price, double sma, double rsi, double volatility,
            double trend, double bestBid, double bestAsk, int bidVolume, int askVolume,
            double macdHistogram, double stochasticK, double vwap, double averageVolume,
            int lastTradeVolume, java.util.Map<RetailInvestorAI, Integer> openOrders) { }

    /**
     * 噪音交易者自適應參數（由 UI/分析推送） - longHitRate01 / shortHitRate01: B(+10根)
     * 做多/做空命中率，範圍 0..1 - sampleN: 統計樣本數（太小則 NoiseTrader 不啟用自適應）
     */
    public static final class NoiseSignalQuality {

        public final double longHitRate01;
        public final double shortHitRate01;
        public final int sampleN;
        public final long updatedAtMs;
        public final boolean enabled;

        public NoiseSignalQuality(double longHitRate01, double shortHitRate01, int sampleN, long updatedAtMs, boolean enabled) {
            this.longHitRate01 = longHitRate01;
            this.shortHitRate01 = shortHitRate01;
            this.sampleN = sampleN;
            this.updatedAtMs = updatedAtMs;
            this.enabled = enabled;
        }
    }

    /**
     * Noise trader 自適應參數（可由 UI 調整）
     */
    public static final class NoiseAdaptiveConfig {

        public final boolean enabled;          // 是否啟用自適應
        public final int sampleMin;            // 最小樣本數（小於此值不啟用）
        public final double followHi;          // avgHit >= followHi → 順勢
        public final double followLo;          // avgHit <= followLo → 逆勢
        public final double biasWeight;        // 多空命中率差對買賣偏好影響係數（0..1）
        public final int maxChaseTicks;        // 追價tick上限（順勢且命中率高才追）
        public final double marketProbMin;     // 市價單比例下限
        public final double marketProbMax;     // 市價單比例上限
        public final double cancelProbBase;    // 撤單基礎機率（avgHit=0.5附近）
        public final double cancelProbSlope;   // 撤單機率斜率（命中率越低越容易撤）
        public final double replaceThBase;     // 撤單閾值基礎（偏離mid比例）
        public final double replaceThSlope;    // 撤單閾值斜率（命中率越低越容易撤）

        public NoiseAdaptiveConfig(
                boolean enabled,
                int sampleMin,
                double followHi,
                double followLo,
                double biasWeight,
                int maxChaseTicks,
                double marketProbMin,
                double marketProbMax,
                double cancelProbBase,
                double cancelProbSlope,
                double replaceThBase,
                double replaceThSlope
        ) {
            this.enabled = enabled;
            this.sampleMin = sampleMin;
            this.followHi = followHi;
            this.followLo = followLo;
            this.biasWeight = biasWeight;
            this.maxChaseTicks = maxChaseTicks;
            this.marketProbMin = marketProbMin;
            this.marketProbMax = marketProbMax;
            this.cancelProbBase = cancelProbBase;
            this.cancelProbSlope = cancelProbSlope;
            this.replaceThBase = replaceThBase;
            this.replaceThSlope = replaceThSlope;
        }

        public static NoiseAdaptiveConfig defaults() {
            return new NoiseAdaptiveConfig(
                    true,
                    30,
                    0.55,
                    0.45,
                    0.35,
                    3,
                    0.05,
                    0.85,
                    0.15,
                    1.0,
                    0.004,
                    0.01
            );
        }
    }

    private volatile NoiseAdaptiveConfig noiseAdaptiveConfig = NoiseAdaptiveConfig.defaults();
    private volatile NoiseTradingConfig noiseTradingConfig = NoiseTradingConfig.defaults();
    public NoiseTradingConfig getNoiseTradingConfig() { return noiseTradingConfig; }
    public void setNoiseTradingConfig(NoiseTradingConfig value) {
        noiseTradingConfig = java.util.Objects.requireNonNull(value);
    }

    private volatile NoiseSignalQuality noiseSignalQuality;

    public void setNoiseAdaptiveConfig(NoiseAdaptiveConfig cfg) {
        if (cfg == null) {
            return;
        }
        // 最小保護與夾值
        int sampleMin = Math.max(0, cfg.sampleMin);
        double followHi = Math.max(0.0, Math.min(1.0, cfg.followHi));
        double followLo = Math.max(0.0, Math.min(1.0, cfg.followLo));
        if (followLo > followHi) {
            double t = followLo;
            followLo = followHi;
            followHi = t;
        }
        double biasWeight = Math.max(0.0, Math.min(1.0, cfg.biasWeight));
        int maxChaseTicks = Math.max(0, Math.min(10, cfg.maxChaseTicks));
        double mpMin = Math.max(0.0, Math.min(1.0, cfg.marketProbMin));
        double mpMax = Math.max(0.0, Math.min(1.0, cfg.marketProbMax));
        if (mpMin > mpMax) {
            double t = mpMin;
            mpMin = mpMax;
            mpMax = t;
        }
        double cancelBase = Math.max(0.0, Math.min(1.0, cfg.cancelProbBase));
        double cancelSlope = Math.max(0.0, Math.min(5.0, cfg.cancelProbSlope));
        double repBase = Math.max(0.0, Math.min(0.1, cfg.replaceThBase));
        double repSlope = Math.max(0.0, Math.min(0.2, cfg.replaceThSlope));

        noiseAdaptiveConfig = new NoiseAdaptiveConfig(
                cfg.enabled, sampleMin, followHi, followLo, biasWeight, maxChaseTicks,
                mpMin, mpMax, cancelBase, cancelSlope, repBase, repSlope
        );
        // 立刻用新 sampleMin 重新計算 enabled（避免 UI 變更後要等下一輪）
        NoiseSignalQuality q = noiseSignalQuality;
        noiseSignalQuality = new NoiseSignalQuality(q.longHitRate01, q.shortHitRate01, q.sampleN, clock.millis(),
                cfg.enabled && q.sampleN >= sampleMin);
    }

    public NoiseAdaptiveConfig getNoiseAdaptiveConfig() {
        return noiseAdaptiveConfig;
    }

    public void setNoiseSignalQuality(double longHitRate01, double shortHitRate01, int sampleN) {
        double lh = Double.isFinite(longHitRate01) ? Math.max(0.0, Math.min(1.0, longHitRate01)) : 0.5;
        double sh = Double.isFinite(shortHitRate01) ? Math.max(0.0, Math.min(1.0, shortHitRate01)) : 0.5;
        int n = Math.max(0, sampleN);
        NoiseAdaptiveConfig cfg = noiseAdaptiveConfig;
        boolean en = cfg.enabled && n >= Math.max(0, cfg.sampleMin);
        noiseSignalQuality = new NoiseSignalQuality(lh, sh, n, clock.millis(), en);
    }

    public NoiseSignalQuality getNoiseSignalQuality() {
        return noiseSignalQuality;
    }

    // =========================
    // [RETAIL] 散戶策略模型設定（由 UI 設定）
    // =========================
    public enum RetailLogicModel {
        MIXED,          // 混合：保留既有邏輯（預設）
        TREND_FOLLOW,   // 趨勢追隨：趨勢/動能確認才進場
        MEAN_REVERT,    // 均值回歸：超買超賣 + 回到均線附近
        CONSERVATIVE    // 保守：更嚴格進場、低亂交易
    }

    public static final class RetailStrategyConfig {
        public final RetailLogicModel model;
        public final double riskPerTrade;      // 0..1（例如 0.03 = 3%）
        public final double opportunityEventsPerMinute; // 全體散戶每分鐘預期積極事件數
        /** Legacy per-bot/tick approximation retained for the old strategy path. */
        public final double randomTradeProb;
        public final double spreadLimitRatio;  // 0..1（價差比例上限，超過就不交易）
        public final double rsiBuy;            // 0..100
        public final double rsiSell;           // 0..100
        public final double trendEntry;        // 0..1（MA 趨勢強度門檻）
        public final double macdHistEntry;     // >=0（MACD histogram 絕對值門檻）
        public final int minTradeWaitTicks;    // 最小交易間隔（ticks）
        public final int lossCooldownPerLoss;  // 連虧冷卻：每多 1 次連虧增加 ticks
        public final StockMainAction.model.bot.RetailActivityConfig activity;

        public RetailStrategyConfig(
                RetailLogicModel model,
                double riskPerTrade,
                double opportunityEventsPerMinute,
                double spreadLimitRatio,
                double rsiBuy,
                double rsiSell,
                double trendEntry,
                double macdHistEntry,
                int minTradeWaitTicks,
                int lossCooldownPerLoss
        ) {
            this(model, riskPerTrade, opportunityEventsPerMinute, spreadLimitRatio,
                    rsiBuy, rsiSell, trendEntry, macdHistEntry, minTradeWaitTicks,
                    lossCooldownPerLoss, StockMainAction.model.bot.RetailActivityConfig.defaults());
        }

        public RetailStrategyConfig(RetailLogicModel model, double riskPerTrade,
                double opportunityEventsPerMinute, double spreadLimitRatio, double rsiBuy,
                double rsiSell, double trendEntry, double macdHistEntry, int minTradeWaitTicks,
                int lossCooldownPerLoss, StockMainAction.model.bot.RetailActivityConfig activity) {
            this.activity = activity == null
                    ? StockMainAction.model.bot.RetailActivityConfig.defaults() : activity;
            this.model = model == null ? RetailLogicModel.MIXED : model;
            this.riskPerTrade = riskPerTrade;
            this.opportunityEventsPerMinute = opportunityEventsPerMinute;
            this.randomTradeProb = Math.max(0.0, opportunityEventsPerMinute) / (60.0 * 15.0);
            this.spreadLimitRatio = spreadLimitRatio;
            this.rsiBuy = rsiBuy;
            this.rsiSell = rsiSell;
            this.trendEntry = trendEntry;
            this.macdHistEntry = macdHistEntry;
            this.minTradeWaitTicks = minTradeWaitTicks;
            this.lossCooldownPerLoss = lossCooldownPerLoss;
        }

        public static RetailStrategyConfig defaults() {
            return new RetailStrategyConfig(
                    RetailLogicModel.MIXED,
                    0.03,   // 3%
                    5.0,    // 全體散戶每分鐘約 5 筆積極事件
                    0.008,  // 0.8%
                    30.0,
                    70.0,
                    0.20,
                    0.02,
                    3,
                    20
            );
        }
    }

    private volatile RetailStrategyConfig retailStrategyConfig = RetailStrategyConfig.defaults();

    public RetailStrategyConfig getRetailStrategyConfig() {
        return retailStrategyConfig;
    }

    public void setRetailStrategyConfig(RetailStrategyConfig cfg) {
        if (cfg == null) return;
        // 夾值保護（避免 UI 填錯造成極端行為）
        RetailLogicModel m = cfg.model == null ? RetailLogicModel.MIXED : cfg.model;
        double risk = Double.isFinite(cfg.riskPerTrade) ? Math.max(0.001, Math.min(0.15, cfg.riskPerTrade)) : 0.03;
        double events = Double.isFinite(cfg.opportunityEventsPerMinute)
                ? Math.max(0.0, Math.min(60.0, cfg.opportunityEventsPerMinute)) : 5.0;
        double spr = Double.isFinite(cfg.spreadLimitRatio) ? Math.max(0.0, Math.min(0.05, cfg.spreadLimitRatio)) : 0.008;
        double rb = Double.isFinite(cfg.rsiBuy) ? Math.max(0.0, Math.min(100.0, cfg.rsiBuy)) : 30.0;
        double rs = Double.isFinite(cfg.rsiSell) ? Math.max(0.0, Math.min(100.0, cfg.rsiSell)) : 70.0;
        double te = Double.isFinite(cfg.trendEntry) ? Math.max(0.0, Math.min(1.0, cfg.trendEntry)) : 0.20;
        double me = Double.isFinite(cfg.macdHistEntry) ? Math.max(0.0, Math.min(1.0, cfg.macdHistEntry)) : 0.02;
        int wait = Math.max(0, Math.min(200, cfg.minTradeWaitTicks));
        int lossCd = Math.max(0, Math.min(500, cfg.lossCooldownPerLoss));

        retailStrategyConfig = new RetailStrategyConfig(m, risk, events, spr, rb, rs, te, me, wait, lossCd, cfg.activity);
        try {
            logger.info(String.format("更新散戶策略模型：%s, risk=%.2f%%, events=%.1f/min, spread<=%.2f%%",
                    m, risk * 100.0, events, spr * 100.0), "RETAIL_CONFIG");
        } catch (Exception ex) {
            logger.warn("Retail strategy configuration log failed: " + ex.getMessage(), "RETAIL_CONFIG");
        }
    }

    // 模擬控制
    private int timeStep;
    private ScheduledExecutorService executorService;
    private ScheduledFuture<?> simulationFuture;
    private final Object simulationLifecycleLock = new Object();
    private volatile boolean isRunning = false;
    private volatile int simulationPeriodMillis = 1000;
    private final Random random;
    private final Clock clock;
    private final StockMainAction.model.game.ScenarioEventEngine marketEvents;
    private volatile StockMainAction.model.game.ScenarioEventEngine.Frame tickEvent;
    private final java.util.Map<Trader, String> eventOrderStates = new java.util.IdentityHashMap<>();

    private void refreshEventOrders() {
        java.util.Map<Trader, StockMainAction.model.game.MarketEventDefinition.Role> roles = new java.util.IdentityHashMap<>();
        roles.put(mainForce, StockMainAction.model.game.MarketEventDefinition.Role.MAIN_FORCE);
        marketMakers.forEach(t -> roles.put(t, StockMainAction.model.game.MarketEventDefinition.Role.MARKET_MAKER));
        noiseTraders.forEach(t -> roles.put(t, StockMainAction.model.game.MarketEventDefinition.Role.NOISE));
        retailInvestors.forEach(t -> roles.put(t, StockMainAction.model.game.MarketEventDefinition.Role.RETAIL));
        if (institutionalInvestors != null) institutionalInvestors.forEach(t -> roles.put(t,
                switch (t.getInstitutionType()) {
                    case FOREIGN -> StockMainAction.model.game.MarketEventDefinition.Role.FOREIGN;
                    case INVESTMENT_TRUST -> StockMainAction.model.game.MarketEventDefinition.Role.INVESTMENT_TRUST;
                    case DEALER -> StockMainAction.model.game.MarketEventDefinition.Role.DEALER;
                }));
        java.util.Set<Trader> changed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        roles.forEach((trader, role) -> {
            var effect = getEventEffect(role, trader.getDisplayName());
            String key = effect.active() ? tickEvent.sequence() + ":" + tickEvent.phase() : "";
            String previous = eventOrderStates.put(trader, key);
            if (!key.equals(previous == null ? "" : previous)) changed.add(trader);
        });
        if (changed.isEmpty()) return;
        var orders = new java.util.ArrayList<>(orderBook.getBuyOrders());
        orders.addAll(orderBook.getSellOrders());
        for (Order order : orders) if (changed.contains(order.getTrader())) orderBook.cancelOrder(order.getId());
    }

    public StockMainAction.model.game.ScenarioEventEngine getMarketEvents() { return marketEvents; }
    public StockMainAction.model.game.MarketEventDefinition.Effect getEventEffect(
            StockMainAction.model.game.MarketEventDefinition.Role role, String identity) {
        var frame = tickEvent;
        return frame == null ? StockMainAction.model.game.MarketEventDefinition.Effect.none() : frame.effect(role, identity);
    }
    /** Advances event state and reconciles stale NPC orders before actor decisions. */
    void advanceMarketEventState() {
        tickEvent = marketEvents.advance(timeStep);
        refreshEventOrders();
    }
    private volatile boolean closed;

    // 配置參數
    private double initialRetailCash = 5000000, initialMainForceCash = 8000000;
    // 個人戶（PERSONAL）初始資金：獨立於散戶初始資金，避免共用造成統計/行為混淆
    private double initialPersonalCash = 10000000;
    private int initialRetails = 15;

    // === 玩法參數（可自行調整）===
    private int marketMakerCount = 5;      // 建議 2~5
    private int noiseTraderCount = 8;      // 建議 3~10
    private double marketMakerInitialCash = 6500000; // 每個做市商初始現金
    private int marketMakerInitialStocks = 50000;     // 每個做市商初始持股
    private double noiseTraderInitialCash = 3000000;   // 每個噪音交易者初始現金
    private int noiseTraderInitialStocks = 30000;      // 每個噪音交易者初始持股（部分庫存移交三大法人）
    private static final int FOREIGN_COUNT = 2, TRUST_COUNT = 2, DEALER_COUNT = 3;
    private static final int FOREIGN_INITIAL_STOCKS = 40000, TRUST_INITIAL_STOCKS = 25000, DEALER_INITIAL_STOCKS = 10000;

    // 用於報酬率計算：記錄初始化時的股價（讓初始持股能換算成初始淨值）
    private double initialStockPrice = 10.0;

    // 🆕 成交記錄列表
    private static final int MAX_TRANSACTION_HISTORY = 1000;
    private final TransactionJournal transactionJournal =
            new TransactionJournal(MAX_TRANSACTION_HISTORY);
    private final TransactionAttributionIndex transactionAttributionIndex =
            new TransactionAttributionIndex(MAX_TRANSACTION_HISTORY);

    // 線程安全鎖
    private final ReentrantLock orderBookLock = new ReentrantLock();
    private final ReentrantLock marketAnalyzerLock = new ReentrantLock();

    // 日誌記錄器
    private static final MarketLogger logger = MarketLogger.getInstance();

    // 加技術指標計算器作為成員變數
    private TechnicalIndicatorsCalculator technicalCalculator;

    // 最近一次計算的技術指標值（供策略/風控倉位縮放使用）
    private volatile double lastMacdHist = Double.NaN;
    private volatile double lastK = Double.NaN;

    // window/consecutive 屬於 View 的圖表事件偵測；模型只保留策略真正會消費的設定。
    private volatile EventStrategySettings eventStrategySettings =
            new EventStrategySettings(65, 0, 1.0, "一般");

    private record EventStrategySettings(
            int baseThreshold, int thresholdBoost, double positionScale, String mode) { }

    // 模型監聽器介面 - 用於通知View更新
    public interface ModelListener {

        void onPriceChanged(double price, double sma);

        void onTechnicalIndicatorsUpdated(double volatility, double rsi, double wap);

        // 新增：MACD指標更新事件
        void onMACDUpdated(double macdLine, double signalLine, double histogram);

        // 新增：布林帶指標更新事件  
        void onBollingerBandsUpdated(double upperBand, double middleBand, double lowerBand);

        // 新增：KDJ指標更新事件
        void onKDJUpdated(double kValue, double dValue, double jValue);

        void onVolumeUpdated(int volume);

        void onMarketStateChanged(double retailCash, int retailStocks,
                double mainForceCash, int mainForceStocks,
                double targetPrice, double avgCostPrice,
                double funds, int inventory);

        void onUserAccountUpdated(int stockQuantity, double cash, double avgPrice, double targetPrice);

        void onInfoMessage(String message);

        void onOrderBookChanged();
    }

    /**
     * 交易者快照（提供 UI 顯示用）
     */
    public static class TraderSnapshot {

        public final String traderType;   // 例如 PERSONAL / MAIN_FORCE / MarketBehavior / NoiseTrader1...
        /** Stable identity for a named actor; null for legacy-only/background actors. */
        public final String agentId;
        /** Public display name for a named actor; null keeps the legacy display fallback. */
        public final String publicDisplayName;
        public final String role;         // 類別：個人 / 主力 / 做市 / 噪音 / 散戶
        public final double availableFunds;
        public final double frozenFunds;
        public final int availableStocks;
        public final int frozenStocks;
        public final double totalAssets;
        public final double profitPct;    // 獲利百分比（%），正=獲利、負=虧損
        public final String extra;        // 例如主力 Phase

        public TraderSnapshot(String traderType, String role,
                double availableFunds, double frozenFunds,
                int availableStocks, int frozenStocks,
                double totalAssets, double profitPct, String extra) {
            this(traderType, role, availableFunds, frozenFunds, availableStocks, frozenStocks,
                    totalAssets, profitPct, extra, null, null);
        }

        public TraderSnapshot(String traderType, String role,
                double availableFunds, double frozenFunds,
                int availableStocks, int frozenStocks,
                double totalAssets, double profitPct, String extra,
                String agentId, String publicDisplayName) {
            this.traderType = traderType;
            this.agentId = agentId;
            this.publicDisplayName = publicDisplayName;
            this.role = role;
            this.availableFunds = availableFunds;
            this.frozenFunds = frozenFunds;
            this.availableStocks = availableStocks;
            this.frozenStocks = frozenStocks;
            this.totalAssets = totalAssets;
            this.profitPct = profitPct;
            this.extra = extra;
        }

        public String getAgentId() {
            return agentId;
        }

        public String getPublicDisplayName() {
            return publicDisplayName;
        }
    }

    private TraderSnapshot buildTraderSnapshot(
            Trader trader,
            String traderType,
            String role,
            double availableFunds,
            double frozenFunds,
            int availableStocks,
            int frozenStocks,
            double totalAssets,
            double profitPct,
            String extra) {
        AgentIdentity identity = actorIdentityResolver.resolve(trader).orElse(null);
        return new TraderSnapshot(
                traderType,
                role,
                availableFunds,
                frozenFunds,
                availableStocks,
                frozenStocks,
                totalAssets,
                profitPct,
                extra,
                identity == null ? null : identity.agentId(),
                identity == null ? null : identity.displayName());
    }

    /**
     * 提供給 UI：列出所有市場參與者（主力/做市商/噪音/散戶/個人）的資金與持股快照
     */
    public List<TraderSnapshot> getTraderSnapshots() {
        List<TraderSnapshot> out = new ArrayList<>();
        double px = (stock != null ? stock.getPrice() : 0.0);

        // 主力
        if (mainForce != null && mainForce.getAccount() != null) {
            UserAccount acc = mainForce.getAccount();
            double assets = acc.getTotalFunds() + acc.getTotalStocks() * px;
            double initAssets = initialMainForceCash; // 主力初始持股預設 0
            double pct = (initAssets > 0) ? ((assets - initAssets) / initAssets * 100.0) : 0.0;
            out.add(buildTraderSnapshot(
                    mainForce,
                    mainForce.getTraderType(),
                    "主力",
                    acc.getAvailableFunds(),
                    acc.getFrozenFunds(),
                    acc.getStockInventory(),
                    acc.getFrozenStocks(),
                    assets,
                    pct,
                    mainForce.getPhaseName()
            ));
        }

        // 做市商（多個）
        if (marketMakers != null) {
            for (int i = 0; i < marketMakers.size(); i++) {
                MarketBehavior mm = marketMakers.get(i);
                if (mm == null || mm.getAccount() == null) {
                    continue;
                }
                UserAccount acc = mm.getAccount();
                double assets = acc.getTotalFunds() + acc.getTotalStocks() * px;
                double initAssets = marketMakerInitialCash + marketMakerInitialStocks * initialStockPrice;
                double pct = (initAssets > 0) ? ((assets - initAssets) / initAssets * 100.0) : 0.0;
                out.add(buildTraderSnapshot(
                        mm,
                        "MarketMaker" + (i + 1),
                        "做市",
                        acc.getAvailableFunds(),
                        acc.getFrozenFunds(),
                        acc.getStockInventory(),
                        acc.getFrozenStocks(),
                        assets,
                        pct,
                        ""
                ));
            }
        }

        // 噪音交易者（多個）
        if (noiseTraders != null) {
            for (NoiseTraderAI nt : noiseTraders) {
                if (nt == null || nt.getAccount() == null) {
                    continue;
                }
                UserAccount acc = nt.getAccount();
                double assets = acc.getTotalFunds() + acc.getTotalStocks() * px;
                double initAssets = noiseTraderInitialCash + noiseTraderInitialStocks * initialStockPrice;
                double pct = (initAssets > 0) ? ((assets - initAssets) / initAssets * 100.0) : 0.0;
                out.add(buildTraderSnapshot(
                        nt,
                        nt.getTraderType(),
                        "噪音",
                        acc.getAvailableFunds(),
                        acc.getFrozenFunds(),
                        acc.getStockInventory(),
                        acc.getFrozenStocks(),
                        assets,
                        pct,
                        ""
                ));
            }
        }

        // 三大法人
        if (institutionalInvestors != null) {
            for (InstitutionalTraderAI investor : institutionalInvestors) {
                if (investor == null || investor.getAccount() == null) continue;
                UserAccount acc = investor.getAccount();
                double assets = acc.getTotalFunds() + acc.getTotalStocks() * px;
                double initAssets = investor.getInitialAssets();
                double pct = initAssets > 0 ? (assets - initAssets) / initAssets * 100.0 : 0.0;
                out.add(buildTraderSnapshot(investor, investor.getDisplayName(), investor.getInstitutionType().label(),
                        acc.getAvailableFunds(), acc.getFrozenFunds(), acc.getStockInventory(), acc.getFrozenStocks(),
                        assets, pct, investor.getStatus()));
            }
        }

        // 散戶（多個）
        if (retailInvestors != null) {
            for (int i = 0; i < retailInvestors.size(); i++) {
                RetailInvestorAI ri = retailInvestors.get(i);
                if (ri == null || ri.getAccount() == null) {
                    continue;
                }
                UserAccount acc = ri.getAccount();
                double assets = acc.getTotalFunds() + acc.getTotalStocks() * px;
                double initAssets = initialRetailCash; // 散戶初始持股預設 0
                double pct = (initAssets > 0) ? ((assets - initAssets) / initAssets * 100.0) : 0.0;
                out.add(buildTraderSnapshot(
                        ri,
                        ri.getTraderType(),
                        "散戶",
                        acc.getAvailableFunds(),
                        acc.getFrozenFunds(),
                        acc.getStockInventory(),
                        acc.getFrozenStocks(),
                        assets,
                        pct,
                        (i < eliteBots.size() ? eliteBots.get(i).status() : localBotStatus(i))
                                + "；" + ri.getBotExecutionStatus()
                ));
            }
        }

        // 個人
        if (userInvestor != null && userInvestor.getAccount() != null) {
            UserAccount acc = userInvestor.getAccount();
            double assets = acc.getTotalFunds() + acc.getTotalStocks() * px;
            double initAssets = initialPersonalCash; // 個人戶初始持股預設 0
            double pct = (initAssets > 0) ? ((assets - initAssets) / initAssets * 100.0) : 0.0;
            out.add(buildTraderSnapshot(
                    userInvestor,
                    userInvestor.getTraderType(),
                    "個人",
                    acc.getAvailableFunds(),
                    acc.getFrozenFunds(),
                    acc.getStockInventory(),
                    acc.getFrozenStocks(),
                    assets,
                    pct,
                    ""
            ));
        }

        return out;
    }

    public List<ModelListener> listeners = new CopyOnWriteArrayList<>();

    // 成交紀錄監聽器介面 - 用於通知View更新
    public interface TransactionListener {

        void onTransactionAdded(Transaction transaction);
    }

    private List<TransactionListener> transactionListeners = new CopyOnWriteArrayList<>();

    /**
     * 構造函數
     */
    public StockMarketModel() {
        this(new Random(), Clock.systemUTC());
    }

    public StockMarketModel(long randomSeed, Clock clock) {
        this(new Random(randomSeed), clock);
    }

    public StockMarketModel(Random random, Clock clock) {
        this.random = java.util.Objects.requireNonNull(random, "random");
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
        this.noiseSignalQuality = new NoiseSignalQuality(0.5, 0.5, 0, clock.millis(), false);
        initializeSimulation();
        this.technicalCalculator = new TechnicalIndicatorsCalculator();
        this.marketEvents = new StockMainAction.model.game.ScenarioEventEngine(random.nextLong());
    }

    // 設定事件模式參數（由 UI 下發）
    public void setEventParams(int window, int consecutive, int baseThreshold, String mode) {
        String normalizedMode = mode == null ? "一般" : mode;
        int normalizedThreshold = Math.max(1, Math.min(99, baseThreshold));
        int thresholdBoost = "新聞".equals(normalizedMode) ? 5 : "財報".equals(normalizedMode) ? 10 : 0;
        double positionScale = "新聞".equals(normalizedMode) ? 0.85 : "財報".equals(normalizedMode) ? 0.70 : 1.0;
        eventStrategySettings = new EventStrategySettings(
                normalizedThreshold, thresholdBoost, positionScale, normalizedMode);
        // 通知 UI
        sendInfoMessage(String.format("事件模式：%s（視窗=%d，連續=%d，門檻+%d%%，倉位係數=%.2f）",
                normalizedMode, Math.max(1, window), Math.max(1, consecutive), thresholdBoost, positionScale));
    }

    // 取得事件模式下的有效門檻值（若未設定則回傳傳入的預設）
    public int getEventEffectiveThresholdOr(int fallback) {
        EventStrategySettings settings = eventStrategySettings;
        int base = settings.baseThreshold() > 0 ? settings.baseThreshold() : fallback;
        int eff = base + settings.thresholdBoost();
        if (eff < 1) {
            eff = 1;
        }
        if (eff > 99) {
            eff = 99;
        }
        return eff;
    }

    // 倉位縮放係數（散戶/主力用）
    public double getEventPositionScale() {
        return eventStrategySettings.positionScale();
    }

    /**
     * 初始化模擬環境
     */
    public void initializeSimulation() {
        logger.info("初始化股票市場模型", "MODEL_INIT");
        try {
            // 初始化訂單簿
            orderBook = new OrderBook(this, clock);
            logger.info("OrderBook 初始化完成", "MODEL_INIT");
            // 設置默認撮合模式（台股固定）
            orderBook.setMatchingMode(MatchingMode.TWSE_STRICT);
            logger.info("設置默認撮合模式：" + orderBook.getMatchingMode(), "MODEL_INIT");

            stock = new Stock("台積電", 10, 1000);
            try { initialStockPrice = stock.getPrice(); }
            catch (Exception ex) {
                initialStockPrice = 10.0;
                logger.warn("Initial stock price fallback: " + ex.getMessage(), "MODEL_INIT");
            }

            // 初始化做市商（多個）
            initializeMarketMakers(marketMakerCount);

            timeStep = 0;
            marketAnalyzer = new MarketAnalyzer(2); // 設定適當的SMA週期

            // 初始化主力
            mainForce = new MainForceStrategyWithOrderBook(
                    orderBook, stock, this, initialMainForceCash, childRandom(), clock);

            // 初始化散戶
            initializeRetailInvestors(initialRetails);

            // 初始化三大法人；初始持股由原噪音庫存重新分配，市場總股數維持不變。
            initializeInstitutionalInvestors();

            // 初始化用戶投資者
            userInvestor = new PersonalAI(
                    initialPersonalCash, "Personal", this, orderBook, stock, childRandom());
            personalTradeService = new PersonalTradeService(userInvestor);

            // 初始化噪音交易者（多個）
            initializeNoiseTraders(noiseTraderCount);

            // 所有既有 AI 建立完成後才做身份綁定；此步驟不建立新的 Trader 或帳戶。
            initializeImportantActors();

            logger.info("市場模型初始化完成", "MODEL_INIT");
        } catch (Exception e) {
            logger.error("市場模型初始化失敗: " + e.getMessage(), "MODEL_INIT");
        }
    }

    private void initializeMarketMakers(int count) {
        marketMakers = new ArrayList<>();
        int n = Math.max(0, count);
        for (int i = 0; i < n; i++) {
            // 注意：舊的 marketBehaviorGash 可能是負值（會導致無法掛買單），改用正的初始資金/持股
            MarketBehavior mm = new MarketBehavior(
                    stock != null ? stock.getPrice() : 10.0,
                    marketMakerInitialCash,
                    marketMakerInitialStocks,
                    this,
                    orderBook,
                    childRandom(), clock
            );
            mm.setDisplayName("做市商 " + (i + 1));
            marketMakers.add(mm);
        }
    }

    private double getMarketMakersTotalFunds() {
        if (marketMakers == null) {
            return 0.0;
        }
        double sum = 0.0;
        for (MarketBehavior mm : marketMakers) {
            if (mm != null && mm.getAccount() != null) {
                sum += mm.getAccount().getAvailableFunds();
            }
        }
        return sum;
    }

    private int getMarketMakersTotalStocks() {
        if (marketMakers == null) {
            return 0;
        }
        int sum = 0;
        for (MarketBehavior mm : marketMakers) {
            if (mm != null && mm.getAccount() != null) {
                sum += mm.getAccount().getStockInventory();
                sum += mm.getAccount().getFrozenStocks();
            }
        }
        return sum;
    }

    private void initializeNoiseTraders(int count) {
        noiseTraders = new ArrayList<>();
        int n = Math.max(0, count);
        for (int i = 0; i < n; i++) {
            NoiseTraderAI nt = new NoiseTraderAI(
                    noiseTraderInitialCash,
                    noiseTraderInitialStocks,
                    "NoiseTrader" + (i + 1),
                    this,
                    orderBook,
                    stock,
                    childRandom()
            );
            noiseTraders.add(nt);
        }
    }

    private void initializeImportantActors() {
        List<NamedAgentAdapter> bound = ImportantActorBinder.bind(
                importantActorRegistry,
                mainForce,
                marketMakers,
                institutionalInvestors,
                retailInvestors);
        ActorIdentityResolver resolver = new ActorIdentityResolver(bound);
        transactionAttributionIndex.clear();
        actorIdentityResolver = resolver;
        namedActorAdapters = resolver.namedActors();
        initializeBlackSharkRuntime();
        initializeYongshengRuntime();
        initializeKevinGoalCoordinator();
        initializeLaoWangRuntime();
        logger.info("六位重要 NPC identity binding 完成", "MODEL_INIT");
    }

    private void initializeBlackSharkRuntime() {
        blackSharkRuntime = null;
        NamedAgentAdapter blackShark = actorIdentityResolver
                .findAdapter("actor.black_shark_capital")
                .orElseThrow(() -> new IllegalStateException(
                        "actor.black_shark_capital identity binding missing"));
        if (!(blackShark.getDelegate() instanceof InstitutionalTraderAI institutional)) {
            throw new IllegalStateException(
                    "actor.black_shark_capital must reuse InstitutionalTraderAI");
        }
        if (institutional.getInstitutionType() != InstitutionalTraderAI.Type.FOREIGN) {
            throw new IllegalStateException(
                    "actor.black_shark_capital must bind FOREIGN delegate");
        }
        blackSharkRuntime = new BlackSharkRuntime(
                blackShark.getIdentity(), stock.getName(), institutional);
    }

    private void initializeYongshengRuntime() {
        yongshengRuntime = null;
        NamedAgentAdapter yongsheng = actorIdentityResolver
                .findAdapter("actor.yongsheng_investment")
                .orElseThrow(() -> new IllegalStateException(
                        "actor.yongsheng_investment identity binding missing"));
        if (!(yongsheng.getDelegate() instanceof InstitutionalTraderAI institutional)) {
            throw new IllegalStateException(
                    "actor.yongsheng_investment must reuse InstitutionalTraderAI");
        }
        if (institutional.getInstitutionType() != InstitutionalTraderAI.Type.INVESTMENT_TRUST) {
            throw new IllegalStateException(
                    "actor.yongsheng_investment must bind INVESTMENT_TRUST delegate");
        }
        yongshengRuntime = new YongshengRuntime(
                yongsheng.getIdentity(), stock.getName(), institutional);
    }

    private void initializeKevinGoalCoordinator() {
        kevinGoalCoordinator = null;
        if (retailInvestors == null || localBotStrategies == null
                || retailInvestors.size() <= KEVIN_RETAIL_INDEX
                || localBotStrategies.size() <= KEVIN_RETAIL_INDEX) return;
        NamedAgentAdapter kevin = actorIdentityResolver.findAdapter("actor.kevin")
                .orElseThrow(() -> new IllegalStateException("actor.kevin identity binding missing"));
        RetailInvestorAI owner = retailInvestors.get(KEVIN_RETAIL_INDEX);
        if (kevin.getDelegate() != owner) {
            throw new IllegalStateException("actor.kevin must reuse retail investor index 3");
        }
        kevinGoalCoordinator = new KevinGoalCoordinator(
                kevin.getAgentId(), stock.getName(), owner,
                localBotStrategies.get(KEVIN_RETAIL_INDEX), BotPersonality.BREAKOUT_SCOUT);
        kevinGoalCoordinator.setCadenceProfile(kevinCadenceProfile);
        kevinGoalCoordinator.setStrategyMode(kevinGoalStrategyMode);
    }

    private void initializeLaoWangRuntime() {
        laoWangRuntime = null;
        if (retailInvestors == null || localBotStrategies == null
                || retailInvestors.size() <= LAO_WANG_RETAIL_INDEX
                || localBotStrategies.size() <= LAO_WANG_RETAIL_INDEX) return;
        NamedAgentAdapter laoWang = actorIdentityResolver.findAdapter(LaoWangRuntime.ACTOR_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "actor.lao_wang identity binding missing"));
        RetailInvestorAI owner = retailInvestors.get(LAO_WANG_RETAIL_INDEX);
        if (laoWang.getDelegate() != owner) {
            throw new IllegalStateException("actor.lao_wang must reuse retail investor index 2");
        }
        if (!"RetailInvestor3".equals(owner.getTraderID())
                || BotPersonality.forIndex(LAO_WANG_RETAIL_INDEX)
                        != BotPersonality.CONTRARIAN) {
            throw new IllegalStateException("actor.lao_wang legacy personality binding mismatch");
        }
        laoWangRuntime = new LaoWangRuntime(
                laoWang.getIdentity(),
                stock.getName(),
                owner,
                localBotStrategies.get(LAO_WANG_RETAIL_INDEX));
        laoWangRuntime.setMode(laoWangRuntimeMode);
        laoWangRuntime.requestBeliefMode(laoWangBeliefRuntimeMode);
    }

    /**
     * 初始化多個自動化散戶
     */
    private void initializeRetailInvestors(int numberOfInvestors) {
        retailInvestors = new ArrayList<>();
        List<BotStrategy> localStrategies = new ArrayList<>();
        for (int i = 0; i < numberOfInvestors; i++) {
            RetailInvestorAI investor = new RetailInvestorAI(
                    initialRetailCash, "RetailInvestor" + (i + 1), this, childRandom(), clock);
            investor.bindTradingContext(orderBook, stock);
            retailInvestors.add(investor);
            localStrategies.add(new RegimeAwareBotStrategy(BotPersonality.forIndex(i), i));
        }
        localBotStrategies = List.copyOf(localStrategies);
    }

    private Random childRandom() {
        return new Random(random.nextLong());
    }

    /**
     * 啟動自動價格波動
     */
    public void startAutoPriceFluctuation() {
        synchronized (simulationLifecycleLock) {
            if (closed) {
                throw new IllegalStateException("StockMarketModel is closed");
            }
            if (isRunning) return;

        logger.info("啟動市場價格波動模擬", "MARKET_SIMULATION");

        int initialDelay = 0;
        int period = simulationPeriodMillis; // 執行間隔（單位：毫秒）

            isRunning = true;
            executorService = Executors.newScheduledThreadPool(1);
            ScheduledExecutorService scheduledExecutor = executorService;
            simulationFuture = executorService.scheduleAtFixedRate(() -> {
                synchronized (simulationLifecycleLock) {
                    if (!closed && isRunning && executorService == scheduledExecutor
                            && !Thread.currentThread().isInterrupted()) runSimulationTick();
                }
            }, initialDelay, period, TimeUnit.MILLISECONDS);
        }
    }

    private void initializeInstitutionalInvestors() {
        institutionalInvestors = new ArrayList<>();
        for (int i = 1; i <= FOREIGN_COUNT; i++) institutionalInvestors.add(new InstitutionalTraderAI(
                InstitutionalTraderAI.Type.FOREIGN, i, 20_000_000, FOREIGN_INITIAL_STOCKS,
                this, orderBook, stock, childRandom()));
        for (int i = 1; i <= TRUST_COUNT; i++) institutionalInvestors.add(new InstitutionalTraderAI(
                InstitutionalTraderAI.Type.INVESTMENT_TRUST, i, 12_000_000, TRUST_INITIAL_STOCKS,
                this, orderBook, stock, childRandom()));
        for (int i = 1; i <= DEALER_COUNT; i++) institutionalInvestors.add(new InstitutionalTraderAI(
                InstitutionalTraderAI.Type.DEALER, i, 8_000_000, DEALER_INITIAL_STOCKS,
                this, orderBook, stock, childRandom()));
    }

    /** Shared single-tick path for the scheduler and package-local deterministic simulations. */
    void runSimulationTick() {
        synchronized (simulationLifecycleLock) {
            if (closed) throw new IllegalStateException("StockMarketModel is closed");
            try {
                timeStep++;
                LaoWangRuntime beliefRuntime = laoWangRuntime;
                if (beliefRuntime != null) beliefRuntime.applyBeliefModeAtTick(timeStep);
                candlePatternTracker.update(timeStep - 1, stock.getPrice(), lastTradeVolume);
                advanceMarketEventState();

                // 1. 市場行為：模擬市場的訂單提交
                try {
                    double vol = marketAnalyzer.calculateVolatility();
                    int recentVol = (int) marketAnalyzer.getRecentAverageVolume();

                    // 1a. 多個做市商：提供雙邊掛單
                    if (marketMakers != null) {
                        for (MarketBehavior mm : marketMakers) {
                            try {
                                mm.marketFluctuation(stock, orderBook, vol, recentVol);
                            } catch (Exception ex) {
                                logger.warn("Market maker tick failed: " + ex.getMessage(), "MARKET_BEHAVIOR");
                            }
                        }
                    }

                    // 1b. 噪音交易者：小額主動吃單/侵略性掛單，增加成交機會
                    if (noiseTraders != null) {
                        NoiseSignalQuality q = noiseSignalQuality;
                        NoiseAdaptiveConfig cfg = noiseAdaptiveConfig;
                        for (NoiseTraderAI nt : noiseTraders) {
                            try {
                                nt.setNoiseSignalQuality(q);
                                nt.setNoiseAdaptiveConfig(cfg);
                                nt.setTradingConfig(noiseTradingConfig);
                                nt.makeDecision();
                            } catch (Exception ex) {
                                logger.warn("Noise trader tick failed: " + ex.getMessage(), "MARKET_BEHAVIOR");
                            }
                        }
                    }
                    logger.info(String.format("市場行為模擬：時間步長 %d", timeStep), "MARKET_BEHAVIOR");
                } catch (Exception e) {
                    logger.error("市場行為模擬發生錯誤：" + e.getMessage(), "MARKET_BEHAVIOR");
                }

                // 1c. 三大法人：不同週期、倉位及事件敏感度的方向性交易。
                if (institutionalInvestors != null) {
                    for (InstitutionalTraderAI investor : institutionalInvestors) {
                        try {
                            if (isBlackSharkCandidate(investor)) {
                                executeBlackSharkCandidate();
                            } else if (isYongshengCandidate(investor)) {
                                executeYongshengCandidate();
                            } else {
                                investor.makeDecision();
                            }
                        }
                        catch (Exception ex) { logger.warn(investor.getDisplayName() + " tick failed: " + ex.getMessage(), "INSTITUTIONAL_BEHAVIOR"); }
                    }
                }

                // 2. 散戶行為：執行散戶決策
                try {
                    executeRetailInvestorDecisions();
                } catch (Exception e) {
                    logger.error("散戶決策發生錯誤：" + e.getMessage(), "RETAIL_BEHAVIOR");
                }

                // 3. 主力行為：執行主力決策
                try {
                    mainForce.makeDecision();
                } catch (Exception e) {
                    logger.error("主力決策發生錯誤：" + e.getMessage(), "MAINFORCE_BEHAVIOR");
                }

                // 4. 處理訂單簿，撮合訂單（需加鎖保護）
                boolean settlementCommitted = false;
                try {
                    orderBookLock.lock(); // 加鎖
                    orderBook.processOrders(stock);
                    settlementCommitted = true;
                } catch (Exception e) {
                    logger.error("訂單簿處理發生錯誤：" + e.getMessage(), "ORDER_PROCESSING");
                } finally {
                    orderBookLock.unlock(); // 解鎖
                }
                if (settlementCommitted && isBlackSharkCandidateRuntimeActive()) {
                    try {
                        InstitutionalTraderAI actor = blackSharkRuntime.actor();
                        blackSharkRuntime.onAfterSettlement(
                                actor.getAccount().snapshot(), stock.getPrice(), timeStep,
                                InstitutionalOpenOrderSnapshot.ownedBy(orderBook, actor));
                    } catch (Exception e) {
                        logger.error("Black Shark Goal 結算進度更新發生錯誤：" + e.getMessage(), "GOAL_PROGRESS");
                    }
                }
                if (settlementCommitted && isYongshengCandidateRuntimeActive()) {
                    try {
                        InstitutionalTraderAI actor = yongshengRuntime.actor();
                        yongshengRuntime.onAfterSettlement(
                                actor.getAccount().snapshot(), stock.getPrice(), timeStep,
                                InstitutionalOpenOrderSnapshot.ownedBy(orderBook, actor));
                    } catch (Exception e) {
                        logger.error("Yongsheng Goal 結算進度更新發生錯誤：" + e.getMessage(), "GOAL_PROGRESS");
                    }
                }
                if (settlementCommitted && kevinGoalStrategyMigrationEnabled
                        && kevinGoalCoordinator != null) {
                    try {
                        List<String> kevinOpenOrderIds = new ArrayList<>();
                        orderBook.getBuyOrders().stream()
                                .filter(order -> order.getTrader() == retailInvestors.get(KEVIN_RETAIL_INDEX))
                                .map(Order::getId)
                                .forEach(kevinOpenOrderIds::add);
                        orderBook.getSellOrders().stream()
                                .filter(order -> order.getTrader() == retailInvestors.get(KEVIN_RETAIL_INDEX))
                                .map(Order::getId)
                                .forEach(kevinOpenOrderIds::add);
                        kevinGoalCoordinator.onAfterSettlement(
                                timeStep, stock.getPrice(), kevinOpenOrderIds);
                    } catch (Exception e) {
                        logger.error("Kevin Goal 結算進度更新發生錯誤：" + e.getMessage(), "GOAL_PROGRESS");
                    }
                }
                if (settlementCommitted && isLaoWangCandidateRuntimeActive()) {
                    try {
                        List<String> laoWangOpenOrderIds = new ArrayList<>();
                        orderBook.getBuyOrders().stream()
                                .filter(order -> order.getTrader()
                                        == retailInvestors.get(LAO_WANG_RETAIL_INDEX))
                                .map(Order::getId)
                                .forEach(laoWangOpenOrderIds::add);
                        orderBook.getSellOrders().stream()
                                .filter(order -> order.getTrader()
                                        == retailInvestors.get(LAO_WANG_RETAIL_INDEX))
                                .map(Order::getId)
                                .forEach(laoWangOpenOrderIds::add);
                        laoWangRuntime.onAfterSettlement(
                                timeStep, stock.getPrice(), laoWangOpenOrderIds);
                    } catch (Exception e) {
                        logger.error("Lao Wang Goal 結算進度更新發生錯誤：" + e.getMessage(), "GOAL_PROGRESS");
                    }
                }
                if (settlementCommitted && isLaoWangBeliefRuntimeActive()) {
                    try {
                        laoWangRuntime.onBeliefAfterSettlement(timeStep);
                    } catch (Exception e) {
                        logger.error("Lao Wang Belief 結算觀察佇列更新發生錯誤："
                                + e.getMessage(), "BELIEF_OBSERVATION");
                    }
                }

                // 5. 更新市場分析數據
                try {
                    marketAnalyzerLock.lock(); // 加鎖

                    // 通知監聽器市場狀態更新
                    notifyListenersOfUpdates();
                } catch (Exception e) {
                    logger.error("市場分析數據更新發生錯誤：" + e.getMessage(), "MARKET_ANALYSIS");
                } finally {
                    marketAnalyzerLock.unlock(); // 解鎖
                    validateMarketInventory();
                }
            } catch (Exception e) {
                logger.error("主模擬流程發生未處理的錯誤：" + e.getMessage(), "MARKET_SIMULATION");
            }
        }
    }

    private boolean isBlackSharkCandidate(InstitutionalTraderAI investor) {
        return blackSharkRuntimeMode == BlackSharkRuntimeMode.CANDIDATE
                && blackSharkRuntime != null
                && blackSharkRuntime.actor() == investor;
    }

    private boolean isBlackSharkCandidateRuntimeActive() {
        return blackSharkRuntimeMode == BlackSharkRuntimeMode.CANDIDATE
                && blackSharkRuntime != null;
    }

    private boolean isYongshengCandidate(InstitutionalTraderAI investor) {
        return yongshengRuntimeMode == YongshengRuntimeMode.CANDIDATE
                && yongshengRuntime != null
                && yongshengRuntime.actor() == investor;
    }

    private boolean isYongshengCandidateRuntimeActive() {
        return yongshengRuntimeMode == YongshengRuntimeMode.CANDIDATE
                && yongshengRuntime != null;
    }

    private boolean isLaoWangCandidate(int retailIndex) {
        return retailIndex == LAO_WANG_RETAIL_INDEX
                && (laoWangRuntimeMode == LaoWangRuntimeMode.CANDIDATE
                || laoWangRuntime != null && laoWangRuntime.isCompatibilityGoalHandoffActive())
                && !isLaoWangGoalAwareRuntimeActive()
                && laoWangRuntime != null;
    }

    private boolean isLaoWangCandidateRuntimeActive() {
        return laoWangRuntime != null
                && (laoWangRuntimeMode == LaoWangRuntimeMode.CANDIDATE
                || laoWangRuntime.isCompatibilityGoalHandoffActive()
                || isLaoWangGoalAwareRuntimeActive());
    }

    private boolean isLaoWangGoalAware(int retailIndex) {
        return retailIndex == LAO_WANG_RETAIL_INDEX
                && isLaoWangGoalAwareRuntimeActive();
    }

    private boolean isLaoWangGoalAwareRuntimeActive() {
        return laoWangRuntime != null && laoWangRuntime.isGoalAwareActive();
    }

    private boolean isLaoWangBeliefRuntimeActive() {
        return laoWangRuntime != null
                && (laoWangRuntime.beliefMode() == BeliefRuntimeMode.OBSERVE_ONLY
                || laoWangRuntime.beliefMode() == BeliefRuntimeMode.GOAL_SHADOW
                || laoWangRuntime.beliefMode() == BeliefRuntimeMode.GOAL_AWARE);
    }

    private void executeBlackSharkCandidate() {
        BlackSharkRuntime runtime = blackSharkRuntime;
        if (runtime == null) return;
        runtime.tick(this::createBlackSharkRuntimeInput);
    }

    private void executeYongshengCandidate() {
        YongshengRuntime runtime = yongshengRuntime;
        if (runtime == null) return;
        runtime.tick(this::createYongshengRuntimeInput);
    }

    private InstitutionalRuntimeInput createBlackSharkRuntimeInput() {
        BlackSharkRuntime runtime = blackSharkRuntime;
        if (runtime == null) throw new IllegalStateException("Black Shark runtime is unavailable");
        InstitutionalTraderAI actor = runtime.actor();
        NamedAgentAdapter identity = actorIdentityResolver
                .findAdapter("actor.black_shark_capital")
                .orElseThrow(() -> new IllegalStateException(
                        "actor.black_shark_capital identity binding missing"));
        InstitutionalOpenOrderSnapshot openOrders =
                InstitutionalOpenOrderSnapshot.ownedBy(orderBook, actor);
        MarketSnapshot snapshot = createInstitutionalMarketSnapshot(actor, openOrders);
        MarketEventDefinition.Effect eventEffect = getEventEffect(
                MarketEventDefinition.Role.FOREIGN, actor.getDisplayName());
        return new InstitutionalRuntimeInput(
                identity.getAgentId(), snapshot, actor.getAccount().snapshot(), eventEffect,
                timeStep, openOrders, orderBook::getTickSize, orderBook::adjustPriceToUnit);
    }

    private InstitutionalRuntimeInput createYongshengRuntimeInput() {
        YongshengRuntime runtime = yongshengRuntime;
        if (runtime == null) throw new IllegalStateException("Yongsheng runtime is unavailable");
        InstitutionalTraderAI actor = runtime.actor();
        NamedAgentAdapter identity = actorIdentityResolver
                .findAdapter("actor.yongsheng_investment")
                .orElseThrow(() -> new IllegalStateException(
                        "actor.yongsheng_investment identity binding missing"));
        InstitutionalOpenOrderSnapshot openOrders =
                InstitutionalOpenOrderSnapshot.ownedBy(orderBook, actor);
        MarketSnapshot snapshot = createInstitutionalMarketSnapshot(actor, openOrders);
        MarketEventDefinition.Effect eventEffect = getEventEffect(
                MarketEventDefinition.Role.INVESTMENT_TRUST, actor.getDisplayName());
        return new InstitutionalRuntimeInput(
                identity.getAgentId(), snapshot, actor.getAccount().snapshot(), eventEffect,
                timeStep, openOrders, orderBook::getTickSize, orderBook::adjustPriceToUnit);
    }

    /**
     * 通知所有監聽器更新
     */
    public void notifyListenersOfUpdates() {
        double price = stock.getPrice();
        double sma = marketAnalyzer.calculateSMA();
        double volatility = marketAnalyzer.calculateVolatility();
        double rsi = marketAnalyzer.getRSI();
        double wap = marketAnalyzer.getWeightedAveragePrice();

        // 計算新的技術指標（避免單次指標異常中斷整個模擬 tick）
        double[] macdResult = null;
        double[] bollingerResult = null;
        double[] kdjResult = null;
        try {
            if (technicalCalculator != null) {
                // 更新技術指標計算器的價格數據（改為使用近期高低價，避免KDJ失真）
                double high = marketAnalyzer.getRecentHigh(20);
                double low = marketAnalyzer.getRecentLow(20);
                if (Double.isNaN(high)) high = price;
                if (Double.isNaN(low)) low = price;
                technicalCalculator.updatePriceData(price, high, low);

                try { macdResult = technicalCalculator.calculateMACD(); }
                catch (RuntimeException ex) { logger.warn("MACD calculation failed: " + ex.getClass().getSimpleName() + ": " + ex.getMessage(), "MARKET_ANALYSIS"); }
                try { bollingerResult = technicalCalculator.calculateBollingerBands(); }
                catch (Exception ex) { logger.warn("Bollinger calculation failed: " + ex.getMessage(), "MARKET_ANALYSIS"); }
                try { kdjResult = technicalCalculator.calculateKDJ(); }
                catch (Exception ex) { logger.warn("KDJ calculation failed: " + ex.getMessage(), "MARKET_ANALYSIS"); }
            }
        } catch (Exception ex) {
            logger.warn("Technical indicator update failed: " + ex.getMessage(), "MARKET_ANALYSIS");
        }

        // 保存最近一次指標值
        if (macdResult != null) {
            lastMacdHist = macdResult[2];
        }
        if (kdjResult != null) {
            lastK = kdjResult[0];
        }

        final double[] macd = macdResult;
        final double[] bollinger = bollingerResult;
        final double[] kdj = kdjResult;
        runOnEdt(() -> listeners.forEach(listener -> {
            // 原有的通知
            listener.onPriceChanged(price, sma);
            listener.onTechnicalIndicatorsUpdated(volatility, rsi, wap);

            // 新增的技術指標通知
            if (macd != null) {
                listener.onMACDUpdated(macd[0], macd[1], macd[2]);
            }

            if (bollinger != null) {
                listener.onBollingerBandsUpdated(bollinger[0], bollinger[1], bollinger[2]);
            }

            if (kdj != null) {
                listener.onKDJUpdated(kdj[0], kdj[1], kdj[2]);
            }

            // 原有的其他通知
            notifyAccountState(listener);
            listener.onOrderBookChanged();
        }));
    }

    private void notifyAccountState(ModelListener listener) {
        listener.onMarketStateChanged(
                getAverageRetailCash(),
                getAverageRetailStocks(),
                mainForce.getAccount().getAvailableFunds(),
                mainForce.getAccount().getStockInventory(),
                mainForce.getTargetPrice(),
                mainForce.getAverageCostPrice(),
                getMarketMakersTotalFunds(),
                getMarketMakersTotalStocks()
        );
        listener.onUserAccountUpdated(
                userInvestor.getAccount().getStockInventory(),
                userInvestor.getAccount().getAvailableFunds(),
                userInvestor.getAverageCostPrice(),
                userInvestor.getTakeProfitPrice()
        );
    }

    // ===== 指標值 Getter（NaN 表示暫無） =====
    public double getLastMacdHist() {
        return lastMacdHist;
    }

    public double getLastK() {
        return lastK;
    }


    // ===== 近期 Tape 統計（供策略與風控使用） =====
    public double getRecentTPS(int n) {
        try {
            java.util.List<Transaction> recent = getRecentTransactions(Math.max(1, n));
            if (recent.isEmpty()) {
                return 0.0;
            }
            long now = clock.millis();
            long earliest = recent.get(0).getTimestamp();
            double secs = Math.max(1.0, (now - earliest) / 1000.0);
            return recent.size() / secs;
        } catch (Exception e) {
            return 0.0;
        }
    }

    public double getRecentVPS(int n) {
        try {
            java.util.List<Transaction> recent = getRecentTransactions(Math.max(1, n));
            if (recent.isEmpty()) {
                return 0.0;
            }
            long now = clock.millis();
            long earliest = recent.get(0).getTimestamp();
            double secs = Math.max(1.0, (now - earliest) / 1000.0);
            long vol = 0;
            for (Transaction t : recent) {
                vol += t.getVolume();
            }
            return vol / secs;
        } catch (Exception e) {
            return 0.0;
        }
    }

    public double getRecentTickImbalance(int n) {
        try {
            java.util.List<Transaction> recent = getRecentTransactions(Math.max(1, n));
            if (recent.isEmpty()) {
                return 0.0;
            }
            int buy = 0, sell = 0;
            for (Transaction t : recent) {
                if (t.isBuyerInitiated()) {
                    buy++;
                } else {
                    sell++;
                }
            }
            int tot = Math.max(1, buy + sell);
            return (buy - sell) / (double) tot; // [-1,1]
        } catch (Exception e) {
            return 0.0;
        }
    }

    public void setSimulationPeriodMillis(int periodMillis) {
        int bounded = Math.max(50, Math.min(10_000, periodMillis));
        boolean restart;
        synchronized (simulationLifecycleLock) {
            if (simulationPeriodMillis == bounded) {
                return;
            }
            simulationPeriodMillis = bounded;
            restart = isRunning;
        }
        if (restart) {
            stopAutoPriceFluctuation();
            startAutoPriceFluctuation();
        }
    }

    public int getSimulationPeriodMillis() {
        return simulationPeriodMillis;
    }

    /**
     * 停止自動價格波動
     */
    public void stopAutoPriceFluctuation() {
        ScheduledExecutorService executorToStop;
        ScheduledFuture<?> futureToCancel;
        synchronized (simulationLifecycleLock) {
            if (!isRunning && executorService == null) return;
            logger.info("停止市場價格波動模擬", "MARKET_SIMULATION");
            isRunning = false;
            futureToCancel = simulationFuture;
            executorToStop = executorService;
            simulationFuture = null;
            executorService = null;
        }

        // 先取消週期任務（shutdown 並不一定會停止已提交的 scheduleAtFixedRate 任務）
        try {
            if (futureToCancel != null) futureToCancel.cancel(true);
        } catch (Exception ex) {
            logger.warn("Simulation task cancellation failed: " + ex.getMessage(), "MARKET_SIMULATION");
        }
        if (executorToStop != null && !executorToStop.isShutdown()) {
            executorToStop.shutdownNow();
            try {
                if (!executorToStop.awaitTermination(800, TimeUnit.MILLISECONDS)) {
                    executorToStop.shutdownNow();
                    logger.warn("強制關閉模擬執行緒池", "MARKET_SIMULATION");
                }
            } catch (InterruptedException e) {
                executorToStop.shutdownNow();
                logger.error(e, "MARKET_SIMULATION");
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public void close() {
        synchronized (simulationLifecycleLock) {
            if (closed) {
                return;
            }
            closed = true;
        }
        stopAutoPriceFluctuation();
        if (orderBook != null) {
            orderBook.close();
        }
        synchronized (this) {
            if (openAiDecisionProvider != null) {
                openAiDecisionProvider.close();
                openAiDecisionProvider = null;
            }
            eliteBots = List.of();
            localBotStrategies = List.of();
            kevinGoalCoordinator = null;
            laoWangRuntime = null;
        }
    }

    /**
     * 讓所有自動化散戶做出決策並提交訂單
     */
    private void executeRetailInvestorDecisions() {
        for (RetailInvestorAI investor : retailInvestors) {
            investor.maintainBotOrders(timeStep, retailStrategyConfig.activity.orderLifetimeTicks());
        }
        List<EliteBotCoordinator> coordinators = eliteBots;
        List<BotStrategy> localStrategies = localBotStrategies;
        BotMarketFrame frame = createBotMarketFrame();
        RetailBotConfig botConfig = currentRetailBotConfig();
        if (kevinGoalStrategyMigrationEnabled && kevinGoalCoordinator != null
                && retailInvestors.size() > KEVIN_RETAIL_INDEX) {
            // The eligibility probe below is still a legacy strategy call; establish Kevin's Goal first.
            kevinGoalCoordinator.ensureGoalBeforeStrategy(
                    createMarketSnapshot(frame, retailInvestors.get(KEVIN_RETAIL_INDEX)));
        }
        java.util.Set<Integer> aggressiveBots = selectAggressiveOpportunityBots(
                frame, botConfig, coordinators, localStrategies);
        for (int i = 0; i < retailInvestors.size(); i++) {
            RetailInvestorAI investor = retailInvestors.get(i);
            MarketSnapshot snapshot = createMarketSnapshot(frame, investor);
            var eventEffect = getEventEffect(StockMainAction.model.game.MarketEventDefinition.Role.RETAIL,
                    investor.getDisplayName());
            BeliefView laoWangBeliefView = null;
            List<OwnerOpenOrderDiagnostic> laoWangOpenOrderDiagnostics = List.of();
            if (i == LAO_WANG_RETAIL_INDEX && isLaoWangBeliefRuntimeActive()) {
                LaoWangRuntime runtime = laoWangRuntime;
                List<Order> ownOpenOrders = laoWangOpenOrders(investor);
                ActorObservation observation = ActorObservationAdapter.fromRetailSnapshot(
                        LaoWangRuntime.ACTOR_ID,
                        snapshot,
                        investor.getAccount().snapshot(),
                        ownOpenOrders,
                        investor,
                        eventEffect);
                laoWangOpenOrderDiagnostics = ownOpenOrders.stream()
                        .map(order -> OwnerOpenOrderDiagnostic.fromOwnedOrder(
                                order, investor, LaoWangRuntime.ACTOR_ID))
                        .filter(java.util.Objects::nonNull)
                        .toList();
                // Belief observation remains actor-local. GOAL_SHADOW retains
                // this immutable view for shadow evaluation only; production
                // Goal/execution continues on the existing path below.
                laoWangBeliefView = runtime.observeBeliefPreDecision(observation);
            }
            if (isLaoWangGoalAware(i)) {
                LaoWangRuntime runtime = laoWangRuntime;
                runtime.configure(botConfig);
                runtime.configureEvent(eventEffect);
                TacticalAssessment tactical = runtime.evaluateSource(
                        snapshot, aggressiveBots.contains(i));
                boolean executionAllowed = investor.prepareBotExecution(snapshot);
                NamedAgentRuntime.DecisionCycle cycle = runtime.prepareGoalAware(
                        snapshot,
                        botConfig,
                        eventEffect,
                        laoWangBeliefView,
                        tactical,
                        aggressiveBots.contains(i),
                        executionAllowed,
                        pendingOwnBuyStocks(investor),
                        orderBook.getMaxMarketSlippageRatio(),
                        orderBook::getTickSize,
                        orderBook::adjustPriceToUnit);
                for (var intent : cycle.proposal().intents()) {
                    var result = investor.executePreparedIntent(intent, snapshot);
                    runtime.recordPreparedIntentExecution(intent, result, snapshot.tick());
                }
            } else if (isLaoWangCandidate(i)) {
                LaoWangRuntime runtime = laoWangRuntime;
                runtime.configure(botConfig);
                runtime.configureEvent(eventEffect);
                // Keep the legacy source's state/RNG evaluation point while
                // still creating the Goal before tactical execution.
                runtime.ensureGoalBeforeStrategy(snapshot);
                runtime.evaluateSource(snapshot, aggressiveBots.contains(i));
                boolean executionAllowed = investor.prepareBotExecution(snapshot);
                NamedAgentRuntime.DecisionCycle cycle = runtime.prepare(
                        snapshot,
                        botConfig,
                        eventEffect,
                        aggressiveBots.contains(i),
                        executionAllowed,
                        pendingOwnBuyStocks(investor),
                        orderBook.getMaxMarketSlippageRatio(),
                        orderBook::getTickSize,
                        orderBook::adjustPriceToUnit);
                if (i == LAO_WANG_RETAIL_INDEX && laoWangBeliefView != null
                        && runtime.isBeliefGoalShadowActive()) {
                    runtime.evaluateBeliefGoalShadow(
                            snapshot, investor.getAccount().snapshot(), eventEffect,
                            laoWangBeliefView, runtime.tacticalPolicy().decisionFor(snapshot.tick()),
                            laoWangOpenOrderDiagnostics);
                }
                for (var intent : cycle.proposal().intents()) {
                    var result = investor.executePreparedIntent(intent, snapshot);
                    runtime.recordPreparedIntentExecution(intent, result, snapshot.tick());
                }
            } else if (i < coordinators.size()) {
                coordinators.get(i).configure(botConfig);
                coordinators.get(i).configureEvent(eventEffect);
                BotDecision decision = coordinators.get(i).decide(snapshot, aggressiveBots.contains(i));
                if (i == LAO_WANG_RETAIL_INDEX && laoWangBeliefView != null
                        && laoWangRuntime != null && laoWangRuntime.isBeliefGoalShadowActive()) {
                    laoWangRuntime.evaluateBeliefGoalShadow(
                            snapshot, investor.getAccount().snapshot(), eventEffect,
                            laoWangBeliefView, decision, laoWangOpenOrderDiagnostics);
                }
                investor.executeBotDecision(decision, snapshot);
            } else {
                BotStrategy strategy = i < localStrategies.size()
                        ? localStrategies.get(i) : new RegimeAwareBotStrategy(BotPersonality.forIndex(i), i);
                if (i == KEVIN_RETAIL_INDEX && kevinGoalStrategyMigrationEnabled
                        && kevinGoalCoordinator != null) {
                    kevinGoalCoordinator.configure(botConfig);
                    kevinGoalCoordinator.configureEvent(eventEffect);
                    boolean executionAllowed = investor.prepareBotExecution(snapshot);
                    KevinGoalCoordinator.DecisionCycle cycle = kevinGoalCoordinator.prepare(
                            snapshot,
                            botConfig,
                            eventEffect,
                            aggressiveBots.contains(i),
                            executionAllowed,
                            pendingOwnBuyStocks(investor),
                            orderBook.getMaxMarketSlippageRatio(),
                            orderBook::getTickSize,
                            orderBook::adjustPriceToUnit);
                    for (var intent : cycle.proposal().intents()) {
                        var result = investor.executePreparedIntent(intent, snapshot);
                        kevinGoalCoordinator.recordPreparedIntentExecution(intent, result, snapshot.tick());
                    }
                } else {
                    strategy.configure(botConfig);
                    strategy.configureEvent(eventEffect);
                    BotDecision decision = strategy.decide(snapshot, aggressiveBots.contains(i));
                    if (i == LAO_WANG_RETAIL_INDEX && laoWangBeliefView != null
                            && laoWangRuntime != null && laoWangRuntime.isBeliefGoalShadowActive()) {
                        laoWangRuntime.evaluateBeliefGoalShadow(
                                snapshot, investor.getAccount().snapshot(), eventEffect,
                                laoWangBeliefView, decision, laoWangOpenOrderDiagnostics);
                    }
                    investor.executeBotDecision(decision, snapshot);
                }
            }
        }
    }

    private int pendingOwnBuyStocks(RetailInvestorAI investor) {
        long pending = orderBook.getBuyOrders().stream()
                .filter(order -> order.getTrader() == investor)
                .mapToLong(Order::getVolume)
                .sum();
        return pending >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0L, pending);
    }

    private List<Order> laoWangOpenOrders(RetailInvestorAI investor) {
        List<Order> result = new ArrayList<>();
        orderBook.getBuyOrders().stream()
                .filter(order -> order.getTrader() == investor)
                .forEach(result::add);
        orderBook.getSellOrders().stream()
                .filter(order -> order.getTrader() == investor)
                .forEach(result::add);
        return List.copyOf(result);
    }

    private RetailBotConfig currentRetailBotConfig() {
        RetailStrategyConfig cfg = retailStrategyConfig;
        RetailBotConfig.LogicMode mode = RetailBotConfig.LogicMode.valueOf(cfg.model.name());
        return new RetailBotConfig(mode, cfg.riskPerTrade, cfg.spreadLimitRatio,
                cfg.rsiBuy, cfg.rsiSell, cfg.trendEntry, cfg.macdHistEntry,
                cfg.minTradeWaitTicks, cfg.lossCooldownPerLoss, cfg.activity);
    }

    /** Allocates a market-wide expected event rate, independent of bot count and tick speed. */
    private java.util.Set<Integer> selectAggressiveOpportunityBots(BotMarketFrame frame, RetailBotConfig config,
            List<EliteBotCoordinator> coordinators, List<BotStrategy> localStrategies) {
        int population = retailInvestors == null ? 0 : retailInvestors.size();
        double eventsPerTick = expectedRetailEventsPerTick(
                retailStrategyConfig.opportunityEventsPerMinute, simulationPeriodMillis);
        int eventCount = (int) Math.floor(eventsPerTick);
        if (random.nextDouble() < eventsPerTick - eventCount) eventCount++;
        List<Integer> eligible = new ArrayList<>();
        if (eventCount > 0) for (int i = 0; i < population; i++) {
            MarketSnapshot snapshot = createMarketSnapshot(frame, retailInvestors.get(i));
            boolean ready;
            if (i < coordinators.size()) {
                EliteBotCoordinator bot = coordinators.get(i);
                bot.configure(config);
                ready = bot.canTakeOpportunity(snapshot);
            } else if (i < localStrategies.size()) {
                BotStrategy bot = localStrategies.get(i);
                bot.configure(config);
                ready = bot.canTakeOpportunity(snapshot);
                if (ready && i == KEVIN_RETAIL_INDEX && kevinGoalCoordinator != null
                        && kevinGoalCoordinator.isCadenceCandidateEnabled()) {
                    // The source seam ignores its legacy cooldown in candidate
                    // mode; the coordinator owns the external cadence gate.
                    // This remains read-only and avoids a second source call.
                    ready = kevinGoalCoordinator.canTakeOpportunity(snapshot);
                }
            } else ready = false;
            if (ready) eligible.add(i);
        }
        eventCount = Math.min(eligible.size(), eventCount);
        java.util.Set<Integer> selected = new java.util.HashSet<>();
        while (selected.size() < eventCount) selected.add(eligible.remove(random.nextInt(eligible.size())));
        return selected;
    }

    static double expectedRetailEventsPerTick(double eventsPerMinute, int periodMillis) {
        return Math.max(0.0, eventsPerMinute) * Math.max(1, periodMillis) / 60_000.0;
    }

    public synchronized void configureEliteBots(boolean apiEnabled, int requestedCount) {
        int count = Math.max(0, Math.min(3, requestedCount));
        if (openAiDecisionProvider != null) {
            openAiDecisionProvider.close();
            openAiDecisionProvider = null;
        }
        if (apiEnabled && count > 0) {
            try {
                openAiDecisionProvider = OpenAiDecisionProvider.fromEnvironment(
                        Path.of(System.getProperty("user.dir", ".")));
            } catch (Exception ex) {
                logger.warn("OpenAI 對手無法啟用，自動改用本機自適應：" + ex.getMessage(), "ELITE_AI");
            }
        }
        List<EliteBotCoordinator> configured = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            configured.add(new EliteBotCoordinator("RetailInvestor" + (i + 1), openAiDecisionProvider,
                    BotPersonality.forIndex(i)));
        }
        eliteBotCount = count;
        eliteBots = List.copyOf(configured);
    }

    public int getEliteBotCount() { return eliteBotCount; }

    public String getEliteAiStatus() {
        if (eliteBots.isEmpty()) return "未啟用菁英對手";
        if (openAiDecisionProvider == null) return eliteBotCount + " 位本機自適應 AI";
        return eliteBotCount + " 位 OpenAI 菁英 AI（失敗自動降級）";
    }

    private String localBotStatus(int index) {
        List<BotStrategy> strategies = localBotStrategies;
        if (index >= 0 && index < strategies.size()
                && strategies.get(index) instanceof RegimeAwareBotStrategy) {
            RegimeAwareBotStrategy local = (RegimeAwareBotStrategy) strategies.get(index);
            return "本機策略：" + local.status();
        }
        return "本機策略";
    }

    private BotMarketFrame createBotMarketFrame() {
        List<Order> bids = orderBook.getTopBuyOrders(5);
        List<Order> asks = orderBook.getTopSellOrders(5);
        double bestBid = bids.isEmpty() ? 0.0 : bids.get(0).getPrice();
        double bestAsk = asks.isEmpty() ? 0.0 : asks.get(0).getPrice();
        int bidVolume = bids.stream().mapToInt(Order::getVolume).sum();
        int askVolume = asks.stream().mapToInt(Order::getVolume).sum();
        java.util.Map<RetailInvestorAI, Integer> openOrders = new java.util.IdentityHashMap<>();
        java.util.stream.Stream.concat(orderBook.getBuyOrders().stream(), orderBook.getSellOrders().stream())
                .map(Order::getTrader)
                .filter(RetailInvestorAI.class::isInstance)
                .map(RetailInvestorAI.class::cast)
                .forEach(trader -> openOrders.merge(trader, 1, Integer::sum));
        return new BotMarketFrame(stock.getPrice(), marketAnalyzer.calculateSMA(), marketAnalyzer.getRSI(),
                marketAnalyzer.calculateVolatility(), marketAnalyzer.getRecentPriceTrend(), bestBid, bestAsk,
                bidVolume, askVolume, getLastMacdHist(), getLastK(), marketAnalyzer.getWeightedAveragePrice(),
                marketAnalyzer.getRecentAverageVolume(), lastTradeVolume, openOrders);
    }

    private MarketSnapshot createMarketSnapshot(BotMarketFrame frame, RetailInvestorAI investor) {
        UserAccount account = investor.getAccount();
        return new MarketSnapshot(timeStep, frame.price(), frame.sma(), frame.rsi(), frame.volatility(),
                frame.trend(), frame.bestBid(), frame.bestAsk(), frame.bidVolume(), frame.askVolume(),
                account.getAvailableFunds(), account.getStockInventory(), account.getTotalFunds(),
                account.getTotalStocks(), investor.getAverageCostPrice(), frame.openOrders().getOrDefault(investor, 0),
                frame.macdHistogram(), frame.stochasticK(), frame.vwap(), frame.averageVolume(),
                frame.lastTradeVolume(), getCandlePatternSignal().score(), getCandlePatternSignal().label());
    }

    /**
     * Builds the institutional observation from the same market/account
     * objects used by the legacy actor. It performs no random draw and does
     * not submit, cancel, match, or settle an order.
     */
    MarketSnapshot createInstitutionalMarketSnapshot(InstitutionalTraderAI investor) {
        return createInstitutionalMarketSnapshot(
                investor, InstitutionalOpenOrderSnapshot.ownedBy(orderBook, investor));
    }

    private MarketSnapshot createInstitutionalMarketSnapshot(
            InstitutionalTraderAI investor, InstitutionalOpenOrderSnapshot openOrders) {
        UserAccount account = investor.getAccount();
        List<Order> bids = orderBook.getTopBuyOrders(1);
        List<Order> asks = orderBook.getTopSellOrders(1);
        double bestBid = bids.isEmpty() ? 0.0 : bids.get(0).getPrice();
        double bestAsk = asks.isEmpty() ? 0.0 : asks.get(0).getPrice();
        int bidVolume = bids.isEmpty() ? 0 : bids.get(0).getVolume();
        int askVolume = asks.isEmpty() ? 0 : asks.get(0).getVolume();
        CandlePatternAnalyzer.Signal candle = getCandlePatternSignal();
        return new MarketSnapshot(
                timeStep, stock.getPrice(), marketAnalyzer.calculateSMA(), marketAnalyzer.getRSI(),
                marketAnalyzer.getVolatility(), marketAnalyzer.getRecentPriceTrend(),
                bestBid, bestAsk, bidVolume, askVolume, account.getAvailableFunds(),
                account.getStockInventory(), account.getTotalFunds(), account.getTotalStocks(),
                0.0, openOrders.orderCount(), getLastMacdHist(), getLastK(),
                marketAnalyzer.getWeightedAveragePrice(), marketAnalyzer.getRecentAverageVolume(),
                lastTradeVolume, candle.score(), candle.label());
    }

    /**
     * 獲取散戶平均金錢
     */
    public double getAverageRetailCash() {
        return retailInvestors.stream()
                .mapToDouble(investor -> investor.getAccount().getAvailableFunds())
                .average()
                .orElse(0.0);
    }

    /**
     * 獲取散戶平均股票數量
     */
    public int getAverageRetailStocks() {
        int totalStocks = 0;
        for (RetailInvestorAI investor : retailInvestors) {
            totalStocks += investor.getAccount().getStockInventory();
        }
        return retailInvestors.size() > 0 ? totalStocks / retailInvestors.size() : 0;
    }

    /**
     * 檢查市場庫存
     */
    public void validateMarketInventory() {
        int calculatedInventory = calculateMarketInventory();
        int initialInventory = calculateExpectedInitialInventory();
        if (calculatedInventory != initialInventory) {
            String msg = "市場庫存檢查: 設定值(全市場初始總股數)=" + initialInventory
                    + "，做市商合計持股=" + getMarketMakersTotalStocks()
                    + "，總計算庫存=" + calculatedInventory;
            logger.error(msg, "MODEL_INIT");
            LogicAudit.warn("INVENTORY_CHECK", msg);
        } else {
            LogicAudit.info("INVENTORY_CHECK", "ok total=" + calculatedInventory);
        }
    }

    private int calculateExpectedInitialInventory() {
        int marketMakerStocks = Math.multiplyExact(
                Math.max(0, marketMakerCount), Math.max(0, marketMakerInitialStocks));
        int noiseStocks = Math.multiplyExact(
                Math.max(0, noiseTraderCount), Math.max(0, noiseTraderInitialStocks));
        int institutionalStocks = FOREIGN_COUNT * FOREIGN_INITIAL_STOCKS
                + TRUST_COUNT * TRUST_INITIAL_STOCKS + DEALER_COUNT * DEALER_INITIAL_STOCKS;
        return Math.addExact(Math.addExact(marketMakerStocks, noiseStocks), institutionalStocks);
    }

    /**
     * 計算市場庫存
     */
    public int calculateMarketInventory() {
        int totalInventory = 0;

        // 以帳戶帳本為準：可用 + 凍結
        int mainForceAvail = mainForce.getAccount().getStockInventory();
        int mainForceFrozen = mainForce.getAccount().getFrozenStocks();
        totalInventory += mainForceAvail + mainForceFrozen;

        int sumRetailAvail = 0;
        int sumRetailFrozen = 0;
        for (RetailInvestorAI investor : retailInvestors) {
            sumRetailAvail += investor.getAccount().getStockInventory();
            sumRetailFrozen += investor.getAccount().getFrozenStocks();
        }
        totalInventory += sumRetailAvail + sumRetailFrozen;

        if (userInvestor != null) {
            totalInventory += userInvestor.getAccount().getStockInventory();
            totalInventory += userInvestor.getAccount().getFrozenStocks();
        }

        // 做市商帳戶（合計）
        int marketAvail = 0;
        int marketFrozen = 0;
        if (marketMakers != null) {
            for (MarketBehavior mm : marketMakers) {
                if (mm != null && mm.getAccount() != null) {
                    marketAvail += mm.getAccount().getStockInventory();
                    marketFrozen += mm.getAccount().getFrozenStocks();
                }
            }
        }
        totalInventory += marketAvail + marketFrozen;

        // 噪音交易者帳戶（合計）
        int noiseAvail = 0;
        int noiseFrozen = 0;
        if (noiseTraders != null) {
            for (NoiseTraderAI noiseTrader : noiseTraders) {
                if (noiseTrader != null && noiseTrader.getAccount() != null) {
                    noiseAvail += noiseTrader.getAccount().getStockInventory();
                    noiseFrozen += noiseTrader.getAccount().getFrozenStocks();
                }
            }
        }
        totalInventory += noiseAvail + noiseFrozen;

        int institutionalAvail = 0, institutionalFrozen = 0;
        if (institutionalInvestors != null) for (InstitutionalTraderAI investor : institutionalInvestors) {
            institutionalAvail += investor.getAccount().getStockInventory();
            institutionalFrozen += investor.getAccount().getFrozenStocks();
        }
        totalInventory += institutionalAvail + institutionalFrozen;

        // 稽核分解
        LogicAudit.info("INVENTORY_BREAKDOWN", String.format(
                "main(avail=%d,frozen=%d) retail(avail=%d,frozen=%d) user(a=%d,f=%d) market(a=%d,f=%d) noise(a=%d,f=%d) institutional(a=%d,f=%d)",
                mainForceAvail, mainForceFrozen,
                sumRetailAvail, sumRetailFrozen,
                userInvestor != null ? userInvestor.getAccount().getStockInventory() : 0,
                userInvestor != null ? userInvestor.getAccount().getFrozenStocks() : 0,
                marketAvail, marketFrozen,
                noiseAvail, noiseFrozen, institutionalAvail, institutionalFrozen));

        return totalInventory;
    }

    /**
     * 計算市價買入的實際成交數量和成本
     */
    public SimpleEntry<Integer, Double> calculateActualCost(List<Order> sellOrders, int quantity) {
        double actualCost = 0.0;
        int actualQuantity = 0;
        int remainingQuantity = quantity;

        for (Order sellOrder : sellOrders) {
            if (remainingQuantity <= 0) {
                break;
            }
            int transactionVolume = Math.min(remainingQuantity, sellOrder.getVolume());
            actualCost += transactionVolume * sellOrder.getPrice();
            actualQuantity += transactionVolume;
            remainingQuantity -= transactionVolume;
        }

        return new SimpleEntry<>(actualQuantity, actualCost);
    }

    /**
     * 計算市價賣出的實際收入
     */
    public SimpleEntry<Integer, Double> calculateActualRevenue(List<Order> buyOrders, int quantity) {
        double actualRevenue = 0.0;
        int actualQuantity = 0;
        int remainingQuantity = quantity;

        for (Order buyOrder : buyOrders) {
            if (remainingQuantity <= 0) {
                break;
            }
            int transactionVolume = Math.min(remainingQuantity, buyOrder.getVolume());
            actualRevenue += transactionVolume * buyOrder.getPrice();
            actualQuantity += transactionVolume;
            remainingQuantity -= transactionVolume;
        }

        return new SimpleEntry<>(actualQuantity, actualRevenue);
    }

    /**
     * 市價買入操作
     */
    public boolean executeMarketBuy(int quantity) {
        return executeMarketBuyResult(quantity).filledVolume() > 0;
    }

    public ExecutionResult executeMarketBuyResult(int quantity) {
        return personalTradeService.marketBuy(quantity);
    }

    /**
     * 市價賣出操作
     */
    public boolean executeMarketSell(int quantity) {
        return executeMarketSellResult(quantity).filledVolume() > 0;
    }

    public ExecutionResult executeMarketSellResult(int quantity) {
        return personalTradeService.marketSell(quantity);
    }

    /**
     * 限價買入操作
     */
    public boolean executeLimitBuy(int quantity, double price) {
        return executeLimitBuyResult(quantity, price).accepted();
    }

    public OrderSubmissionResult executeLimitBuyResult(int quantity, double price) {
        return personalTradeService.limitBuy(quantity, price);
    }

    /**
     * 限價賣出操作
     */
    public boolean executeLimitSell(int quantity, double price) {
        return executeLimitSellResult(quantity, price).accepted();
    }

    public OrderSubmissionResult executeLimitSellResult(int quantity, double price) {
        return personalTradeService.limitSell(quantity, price);
    }

    /**
     * 更改撮合模式
     */
    public void changeMatchingMode(MatchingMode mode) {
        try {
            if (orderBook != null) {
                orderBook.setMatchingMode(mode);
                updateLabels();
                updateOrderBookDisplay();
                logger.info("模型層成功更改撮合模式：" + mode, "MARKET_MODEL");
            } else {
                logger.error("無法更改撮合模式：OrderBook 為 null", "MARKET_MODEL");
            }
        } catch (Exception e) {
            logger.error("更改撮合模式時發生錯誤：" + e.getMessage(), "MARKET_MODEL");
        }
    }

    /**
     * 發送資訊訊息給所有監聽器
     *
     * @param message 要發送的訊息
     */
    public void sendInfoMessage(String message) {
        runOnEdt(() -> listeners.forEach(listener -> listener.onInfoMessage(message)));
    }

    /**
     * 添加模型監聽器
     */
    public void addModelListener(ModelListener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /**
     * 移除模型監聽器
     */
    public void removeModelListener(ModelListener listener) {
        listeners.remove(listener);
    }

    /**
     * 更新界面標籤 替代 simulation.updateLabels() 方法
     */
    public void updateLabels() {
        // 委託與成交熱路徑只更新帳戶／市場標籤；價格與技術指標由模擬 tick 統一取樣。
        runOnEdt(() -> listeners.forEach(this::notifyAccountState));
    }

    /**
     * 更新交易量圖表
     *
     * @param txVolume 交易量
     */
    public void updateVolumeChart(int txVolume) {
        runOnEdt(() -> listeners.forEach(listener -> listener.onVolumeUpdated(txVolume)));
    }

    /**
     * 更新訂單簿顯示
     */
    public void updateOrderBookDisplay() {
        runOnEdt(() -> listeners.forEach(ModelListener::onOrderBookChanged));
    }

    /**
     * 多線程安全地更新訂單簿顯示
     */
    public void swingUpdateOrderBookDisplay() {
        // 在 Swing 線程中更新訂單簿顯示
        SwingUtilities.invokeLater(() -> {
            updateOrderBookDisplay();
        });
    }

    /**
     * 取消所有訂單
     */
    public void cancelAllOrders() {
        orderBookLock.lock();
        try {
            // 取消所有買單
            for (Order order : new ArrayList<>(orderBook.getBuyOrders())) {
                orderBook.cancelOrder(order.getId());
            }

            // 取消所有賣單
            for (Order order : new ArrayList<>(orderBook.getSellOrders())) {
                orderBook.cancelOrder(order.getId());
            }

        } finally {
            orderBookLock.unlock();
        }
    }

    // 添加成交記錄的方法
    public void addTransaction(Transaction transaction) {
        lastTradeVolume = transaction == null ? 0 : Math.max(0, transaction.getVolume());
        if (transaction != null) {
            TransactionAttribution attribution =
                    TransactionAttribution.from(transaction, actorIdentityResolver);
            transactionAttributionIndex.record(attribution);
            if (kevinGoalStrategyMigrationEnabled && kevinGoalCoordinator != null) {
                kevinGoalCoordinator.recordCommittedTransaction(transaction, attribution, timeStep);
            }
            if (isLaoWangCandidateRuntimeActive()) {
                laoWangRuntime.recordCommittedTransaction(transaction, attribution, timeStep);
            }
            if (isLaoWangBeliefRuntimeActive()) {
                laoWangRuntime.recordBeliefCommittedTransaction(transaction, attribution, timeStep);
            }
        }
        transactionJournal.add(transaction);
        notifyTransactionAdded(transaction);
    }

    private void notifyTransactionAdded(Transaction transaction) {
        runOnEdt(() -> {
            transactionListeners.forEach(listener -> listener.onTransactionAdded(transaction));
            listeners.forEach(listener -> listener.onInfoMessage(String.format(
                    "新成交：%s %d股 @ %.2f",
                    transaction.isBuyerInitiated() ? "買入" : "賣出",
                    transaction.getVolume(), transaction.getPrice())));
        });
    }

    public void addTransactionListener(TransactionListener listener) {
        if (!transactionListeners.contains(listener)) {
            transactionListeners.add(listener);
        }
    }

    public void removeTransactionListener(TransactionListener listener) {
        transactionListeners.remove(listener);
    }

    // 獲取成交記錄
    public List<Transaction> getTransactionHistory() {
        return transactionJournal.all();
    }

    // 獲取最近N筆成交記錄
    public List<Transaction> getRecentTransactions(int n) {
        return transactionJournal.recent(n);
    }

    public ImportantActorRegistry getImportantActorRegistry() {
        return importantActorRegistry;
    }

    public ActorIdentityResolver getActorIdentityResolver() {
        return actorIdentityResolver;
    }

    public List<NamedAgentAdapter> getNamedActors() {
        return namedActorAdapters;
    }

    public Optional<NamedAgentAdapter> getNamedActor(String agentId) {
        return actorIdentityResolver.findAdapter(agentId);
    }

    /** Black Shark-only rollback switch; default is the unchanged legacy path. */
    public BlackSharkRuntimeMode getBlackSharkRuntimeMode() {
        return blackSharkRuntimeMode;
    }

    public void setBlackSharkRuntimeMode(BlackSharkRuntimeMode mode) {
        blackSharkRuntimeMode = java.util.Objects.requireNonNull(mode, "mode");
    }

    public void setBlackSharkCandidateEnabled(boolean enabled) {
        setBlackSharkRuntimeMode(enabled
                ? BlackSharkRuntimeMode.CANDIDATE : BlackSharkRuntimeMode.LEGACY);
    }

    public boolean isBlackSharkCandidateEnabled() {
        return blackSharkRuntimeMode == BlackSharkRuntimeMode.CANDIDATE
                && blackSharkRuntime != null;
    }

    /** Runtime-only actor-scoped diagnostics; private Goal/Tactical/Risk data stays out of UI. */
    BlackSharkRuntimeSupport.Snapshot getBlackSharkRuntimeDiagnostics() {
        BlackSharkRuntime runtime = blackSharkRuntime;
        return runtime == null ? new BlackSharkRuntimeSupport.Snapshot(
                "actor.black_shark_capital", 0, 0, 0, 0, 0,
                null, null, null, null, null, null) : runtime.support().snapshot();
    }

    /** Yongsheng-only rollback switch; startup remains the unchanged legacy path. */
    public YongshengRuntimeMode getYongshengRuntimeMode() {
        return yongshengRuntimeMode;
    }

    public void setYongshengRuntimeMode(YongshengRuntimeMode mode) {
        yongshengRuntimeMode = java.util.Objects.requireNonNull(mode, "mode");
    }

    public void setYongshengCandidateEnabled(boolean enabled) {
        setYongshengRuntimeMode(enabled
                ? YongshengRuntimeMode.CANDIDATE : YongshengRuntimeMode.LEGACY);
    }

    public boolean isYongshengCandidateEnabled() {
        return yongshengRuntimeMode == YongshengRuntimeMode.CANDIDATE
                && yongshengRuntime != null;
    }

    /** Runtime-only actor-scoped diagnostics; private Goal/Tactical/Risk data stays out of UI. */
    InstitutionalRuntimeSupport.Snapshot getYongshengRuntimeDiagnostics() {
        YongshengRuntime runtime = yongshengRuntime;
        return runtime == null ? new InstitutionalRuntimeSupport.Snapshot(
                "actor.yongsheng_investment", 0, 0, 0, 0, 0,
                null, null, null, null, null, null) : runtime.support().snapshot();
    }

    /** Lao Wang-only rollback switch; startup remains the unchanged legacy path. */
    public LaoWangRuntimeMode getLaoWangRuntimeMode() {
        return laoWangRuntimeMode;
    }

    public void setLaoWangRuntimeMode(LaoWangRuntimeMode mode) {
        LaoWangRuntimeMode selected = java.util.Objects.requireNonNull(mode, "mode");
        laoWangRuntimeMode = selected;
        LaoWangRuntime runtime = laoWangRuntime;
        if (runtime != null) runtime.setMode(selected);
    }

    public void setLaoWangCandidateEnabled(boolean enabled) {
        setLaoWangRuntimeMode(enabled
                ? LaoWangRuntimeMode.CANDIDATE : LaoWangRuntimeMode.LEGACY);
    }

    public boolean isLaoWangCandidateEnabled() {
        return laoWangRuntimeMode == LaoWangRuntimeMode.CANDIDATE
                && laoWangRuntime != null;
    }

    /** Lao Wang-only Phase2C.2 belief switch; requested changes apply next tick. */
    public BeliefRuntimeMode getLaoWangBeliefRuntimeMode() {
        LaoWangRuntime runtime = laoWangRuntime;
        return runtime == null ? laoWangBeliefRuntimeMode : runtime.beliefMode();
    }

    public BeliefRuntimeMode getLaoWangBeliefRequestedMode() {
        LaoWangRuntime runtime = laoWangRuntime;
        return runtime == null ? laoWangBeliefRuntimeMode : runtime.requestedBeliefMode();
    }

    public void setLaoWangBeliefRuntimeMode(BeliefRuntimeMode mode) {
        BeliefRuntimeMode selected = java.util.Objects.requireNonNull(mode, "mode");
        laoWangBeliefRuntimeMode = selected;
        LaoWangRuntime runtime = laoWangRuntime;
        if (runtime != null) runtime.requestBeliefMode(selected);
    }

    public void setLaoWangObserveOnlyEnabled(boolean enabled) {
        setLaoWangBeliefRuntimeMode(enabled
                ? BeliefRuntimeMode.OBSERVE_ONLY : BeliefRuntimeMode.BELIEF_OFF);
    }

    public boolean isLaoWangObserveOnlyEnabled() {
        return getLaoWangBeliefRuntimeMode() == BeliefRuntimeMode.OBSERVE_ONLY;
    }

    /** Runtime-only validation evidence; private Belief state is not UI data. */
    BeliefDiagnosticSnapshot getLaoWangBeliefDiagnostics() {
        LaoWangRuntime runtime = laoWangRuntime;
        return runtime == null
                ? BeliefDiagnosticSnapshot.empty(LaoWangRuntime.ACTOR_ID)
                : runtime.beliefDiagnosticsSnapshot();
    }

    /** Runtime-only Phase2C.5 shadow evidence; never projected to formal UI. */
    GoalShadowDiagnosticsSnapshot getLaoWangGoalShadowDiagnostics() {
        LaoWangRuntime runtime = laoWangRuntime;
        return runtime == null
                ? GoalShadowDiagnosticsSnapshot.empty(LaoWangRuntime.ACTOR_ID)
                : runtime.goalShadowDiagnosticsSnapshot();
    }

    /** Runtime-only actual GOAL_AWARE evidence; never projected to formal UI. */
    LaoWangGoalAwareDiagnosticsSnapshot getLaoWangGoalAwareDiagnostics() {
        LaoWangRuntime runtime = laoWangRuntime;
        return runtime == null
                ? LaoWangGoalAwareDiagnosticsSnapshot.empty(LaoWangRuntime.ACTOR_ID)
                : runtime.goalAwareDiagnosticsSnapshot(timeStep);
    }

    /** Runtime-only validation evidence; private actor state is not UI data. */
    LaoWangRuntimeSupport.Snapshot getLaoWangRuntimeDiagnostics() {
        LaoWangRuntime runtime = laoWangRuntime;
        return runtime == null
                ? LaoWangRuntimeSupport.empty(LaoWangRuntime.ACTOR_ID)
                : runtime.diagnosticsSnapshot();
    }

    /** Package-local validation hook; it never exposes a second Trader/account. */
    LaoWangRuntime getLaoWangRuntime() {
        return laoWangRuntime;
    }

    /** Phase 2B feature flag; disabled by default and scoped to actor.kevin. */
    public boolean isKevinGoalStrategyMigrationEnabled() {
        return kevinGoalStrategyMigrationEnabled;
    }

    /** Returns the rollback-safe Kevin strategy mode. */
    public KevinGoalStrategyMode getKevinGoalStrategyMode() {
        return kevinGoalStrategyMode;
    }

    /** Returns the Kevin-only opt-in cadence profile; it is disabled by default. */
    public KevinCadenceProfile getKevinCadenceProfile() {
        return kevinCadenceProfile;
    }

    /** Enables/disables the Kevin-only Phase2B.3.2B candidate profile. */
    public void setKevinCadenceProfile(KevinCadenceProfile profile) {
        KevinCadenceProfile selected = java.util.Objects.requireNonNull(profile, "profile");
        kevinCadenceProfile = selected;
        KevinGoalCoordinator coordinator = kevinGoalCoordinator;
        if (coordinator != null) coordinator.setCadenceProfile(selected);
    }

    public void setKevinCadenceCandidateEnabled(boolean enabled) {
        setKevinCadenceProfile(enabled
                ? KevinCadenceProfile.experimentalCandidate()
                : KevinCadenceProfile.disabled());
    }

    public boolean isKevinCadenceCandidateEnabled() {
        KevinGoalCoordinator coordinator = kevinGoalCoordinator;
        return coordinator != null && coordinator.isCadenceCandidateEnabled();
    }

    /** Selects Legacy, Phase2B compatibility, or Phase2B.2 goal-aware execution for Kevin. */
    public void setKevinGoalStrategyMode(KevinGoalStrategyMode mode) {
        KevinGoalStrategyMode selected = java.util.Objects.requireNonNull(mode, "mode");
        kevinGoalStrategyMode = selected;
        kevinGoalStrategyMigrationEnabled = selected != KevinGoalStrategyMode.LEGACY;
        KevinGoalCoordinator coordinator = kevinGoalCoordinator;
        if (coordinator != null) coordinator.setStrategyMode(selected);
    }

    public void setKevinGoalStrategyMigrationEnabled(boolean enabled) {
        setKevinGoalStrategyMode(enabled
                ? KevinGoalStrategyMode.PHASE2B_COMPATIBILITY
                : KevinGoalStrategyMode.LEGACY);
    }

    Optional<KevinGoalCoordinator> getKevinGoalCoordinator() {
        return Optional.ofNullable(kevinGoalCoordinator);
    }

    /** Runtime-only diagnostics accessor for package-local validation tests. */
    KevinGoalDiagnosticsSnapshot getKevinGoalDiagnostics() {
        KevinGoalCoordinator coordinator = kevinGoalCoordinator;
        if (coordinator == null || !kevinGoalStrategyMigrationEnabled) {
            return KevinGoalDiagnosticsSnapshot.empty();
        }
        coordinator.recordGoalEndState(timeStep);
        return coordinator.diagnosticsSnapshot();
    }

    public Optional<TransactionAttribution> getTransactionAttribution(String transactionId) {
        return transactionAttributionIndex.find(transactionId);
    }

    public List<TransactionAttribution> getTransactionAttributions() {
        return transactionAttributionIndex.all();
    }

    private static void runOnEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) action.run();
        else SwingUtilities.invokeLater(action);
    }

    // ======== Getter 方法 ========
    public Stock getStock() {
        return stock;
    }

    public OrderBook getOrderBook() {
        return orderBook;
    }

    public MarketAnalyzer getMarketAnalyzer() {
        return marketAnalyzer;
    }

    public MainForceStrategyWithOrderBook getMainForce() {
        return mainForce;
    }

    public PersonalAI getUserInvestor() {
        return userInvestor;
    }

    // 新增：取得做市商清單（唯讀快照）
    public List<MarketBehavior> getMarketMakers() {
        return marketMakers == null ? new ArrayList<>() : new ArrayList<>(marketMakers);
    }

    // 新增：取得噪音交易者清單（唯讀快照）
    public List<NoiseTraderAI> getNoiseTraders() {
        return noiseTraders == null ? new ArrayList<>() : new ArrayList<>(noiseTraders);
    }

    public List<InstitutionalTraderAI> getInstitutionalInvestors() {
        return institutionalInvestors == null ? new ArrayList<>() : new ArrayList<>(institutionalInvestors);
    }

    public CandlePatternAnalyzer.Signal getCandlePatternSignal() { return candlePatternTracker.signal(); }

    // 新增：取得散戶清單（唯讀快照）
    public List<RetailInvestorAI> getRetailInvestors() {
        return new ArrayList<>(retailInvestors);
    }

    // 新增：取得初始資金設定
    public double getInitialRetailCash() {
        return initialRetailCash;
    }

    public double getInitialPersonalCash() {
        return initialPersonalCash;
    }

    public double getInitialMainForceCash() {
        return initialMainForceCash;
    }

    public boolean isRunning() {
        return isRunning;
    }

    public int getTimeStep() {
        return timeStep;
    }
}
