package StockMainAction.controller;

import StockMainAction.MatchingEnginePanel;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.PlayerTradeFill;
import StockMainAction.model.core.MatchingMode;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.PriceAlert;
import StockMainAction.model.game.CompetitionStanding;
import StockMainAction.model.game.CompetitionTracker;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.game.GameSettings;
import StockMainAction.model.game.RiskOrder;
import StockMainAction.model.game.RiskOrderManager;
import StockMainAction.model.game.SimulationSpeed;
import StockMainAction.model.account.PlayerAccountFacts;
import StockMainAction.view.ControlView;
import StockMainAction.view.components.PriceAlertPanel;
import StockMainAction.view.components.QuickTradePanel;
import StockMainAction.view.MainView;
import StockMainAction.view.OrderViewer;
import java.util.AbstractMap.SimpleEntry;
import StockMainAction.util.logging.MarketLogger;
import StockMainAction.view.components.PersonalStatsPanel;
import StockMainAction.view.components.GameDashboardPanel;
import StockMainAction.model.core.PersonalStatistics;
import StockMainAction.model.core.QuickTradeConfig;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.model.intelligence.PublicMarketTradeFacts;
import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.TradeExecuted;
import StockMainAction.model.core.TradeExecutedListener;
import StockMainAction.controller.trading.PersonalTradeCoordinator;
import StockMainAction.controller.trading.TradeOutcome;
import StockMainAction.controller.trading.TradeOutcomeStatus;
import StockMainAction.service.MarketInterventionService;
import StockMainAction.model.user.UserAccount;
import StockMainAction.view.TransactionHistoryViewer;
import StockMainAction.view.components.RiskControlPanel;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.LazyFileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingSaveFacade;
import StockMainAction.application.formal.PlayerAccountSnapshot;
import java.awt.Dimension;
import java.awt.Font;
import java.nio.file.Path;
import java.time.Clock;

import javax.swing.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 股票市場控制器 - 負責連接模型與視圖 作為MVC架構中的Controller組件
 */
public class StockMarketController implements StockMarketModel.ModelListener, PriceAlertPanel.PriceAlertPanelListener, QuickTradePanel.QuickTradePanelListener {

    private StockMarketModel model;
    private MainView mainView;
    private ControlView controlView;
    private PriceAlertManager priceAlertManager;
    // Optional 取代裸 null，消除全區散落的 if (personalStatsManager != null) 檢查
    private Optional<PersonalStatisticsManager> personalStatsMgr = Optional.empty();
    private OrderViewer orderViewer;
    private TransactionHistoryViewer transactionHistoryViewer;
    private static final MarketLogger logger = MarketLogger.getInstance();

    // 新增快捷交易相關屬性
    private QuickTradePanel quickTradePanel;
    private QuickTradeManager quickTradeManager;
    private final PersonalTradeCoordinator tradeCoordinator;
    private final MarketInterventionService interventionService;
    private final GameSessionRuntime sessionRuntime;
    private final GameSessionPersistenceService formalPersistence;
    private final FormalTradingQueryFacade formalQueryFacade;
    private final FormalTradingCommandGateway formalCommandGateway;
    private final FormalTradingSaveFacade formalSaveFacade;
    private final CompetitionTracker competitionTracker;
    private String lastDisplayedMarketEvent = "";
    private final RiskOrderManager riskOrderManager;
    private GameSettings gameSettings;
    private volatile List<CompetitionStanding> latestStandings = List.of();
    private String latestScenarioEventText = "尚無事件";
    private final TradeExecutedListener personalTradeListener = this::recordPersonalTrade;
    private volatile GameSessionRuntime.CareerPlayerTradeSubscription careerPlayerTradeSubscription;
    private final StockMarketModel.PublicMarketTradeListener tapeTradeListener = this::forwardPublicTradeToTape;

    static GameSessionPersistenceService createFormalPersistence(
            GameSessionRuntime runtime, Path saveDirectory, Clock clock) {
        return new GameSessionPersistenceService(runtime, new GameSessionSaveCodec(),
                new LazyFileGameSaveRepository(saveDirectory), clock);
    }

    private static GameSessionRuntime createControllerRuntime(StockMarketModel model) {
        StockMarketModel candidate = java.util.Objects.requireNonNull(model, "model");
        if (candidate.isCareerInformationRestricted()) {
            throw new IllegalStateException(
                    "StockMarketController does not support Career model injection");
        }
        return new GameSessionRuntime(candidate);
    }

    private final GameSessionRuntime.SessionListener sessionListener = this::onSessionPublished;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean careerStatisticsIncompleteReported = new AtomicBoolean();

    // 初始資金配置（用於損益計算）—統一由模型提供
    public final double initialRetailCash;
    private final double initialMainForceCash;
    private final double initialPersonalCash;

    /**
     * 構造函數（修正版）
     */
    public StockMarketController(StockMarketModel model, MainView mainView, ControlView controlView) {
        this(createControllerRuntime(model), mainView, controlView,
                new GameSettings(0L, GameMode.BEGINNER, SimulationSpeed.NORMAL));
    }

    public StockMarketController(StockMarketModel model, MainView mainView, ControlView controlView,
            GameSettings gameSettings) {
        this(createControllerRuntime(model), mainView, controlView, gameSettings);
    }

    public StockMarketController(GameSessionRuntime sessionRuntime, MainView mainView,
            ControlView controlView, GameSettings gameSettings) {
        this.sessionRuntime = java.util.Objects.requireNonNull(sessionRuntime, "sessionRuntime");
        StockMarketModel model = sessionRuntime.currentModel();
        this.model = model;
        this.mainView = mainView;
        this.controlView = controlView;
        this.gameSettings = gameSettings == null
                ? new GameSettings(0L, GameMode.BEGINNER, SimulationSpeed.NORMAL)
                : gameSettings;
        if (sessionRuntime.isCurrentSessionNewsSandbox()) {
            this.gameSettings = this.gameSettings.withMode(GameMode.SANDBOX);
        }
        this.tradeCoordinator = new PersonalTradeCoordinator(sessionRuntime);
        this.interventionService = new MarketInterventionService(sessionRuntime);
        Path saveDirectory = Path.of(System.getProperty("user.home", "."),
                ".stock-main-action", "saves");
        this.formalPersistence = createFormalPersistence(
                sessionRuntime, saveDirectory, Clock.systemUTC());
        this.formalQueryFacade = new FormalTradingQueryFacade(sessionRuntime);
        this.formalCommandGateway = new FormalTradingCommandGateway(
                sessionRuntime, formalPersistence);
        this.formalSaveFacade = new FormalTradingSaveFacade(formalPersistence);
        this.competitionTracker = new CompetitionTracker();
        this.riskOrderManager = new RiskOrderManager();
        this.controlView.setPerformanceModeListener(this.mainView::applyPerfMode);

        // 將模型注入主視圖，供工具列事件直接呼叫模型參數
        try {
            this.mainView.setModel(model);
            this.mainView.installProductionTradingDesktop(sessionRuntime,
                    formalQueryFacade, formalCommandGateway, formalSaveFacade);
        } catch (Throwable t) {
            logger.warn("mainView.setModel 初始化失敗（不影響主流程）：" + t.getMessage(), "CONTROLLER_INIT");
            // Keep the pre-promotion formal screen as an explicit compatibility
            // fallback if the promoted composition cannot be constructed.
            try {
                this.mainView.installFormalTradingScreen(formalQueryFacade, formalCommandGateway);
            } catch (Throwable fallbackFailure) {
                logger.error("正式交易畫面 fallback 初始化失敗："
                        + fallbackFailure.getMessage(), "CONTROLLER_INIT");
            }
        }

        //修正：只初始化一次 PriceAlertManager
        this.priceAlertManager = new PriceAlertManager();

        // 初始化初始資金（改由模型提供，若模型無法提供則使用估值）
        double retailAvgFunds = model.getAverageRetailCash();
        this.initialRetailCash = retailAvgFunds > 0 ? retailAvgFunds : 1698000;
        this.initialMainForceCash = model.getMainForce() != null
                ? model.getMainForce().getAccount().getAvailableFunds()
                : 3698000;
        this.initialPersonalCash = model.getInitialPersonalCash();

        // 初始化快捷交易功能
        this.quickTradeManager = new QuickTradeManager();
        this.quickTradePanel = controlView.getQuickTradePanel();
        this.quickTradePanel.setListener(this);  // 設置控制器為監聽器

        quickTradePanel.loadQuickTradeConfigs(quickTradeManager.getAllConfigs());
        // 註冊快捷鍵（需要主視窗）
        quickTradePanel.registerHotkeys(mainView);
        // 初始更新狀態
        updateQuickTradePanelStatus();

        // 安全地初始化個人統計管理器；失敗時保持 Optional.empty()，後續呼叫一律透過 ifPresent/map
        try {
            if (model.isCareerSession()) {
                this.personalStatsMgr = Optional.of(
                        PersonalStatisticsManager.fromPlayerAccountFacts(
                                this::currentPlayerAccountFacts, initialPersonalCash));
            } else {
                UserAccount userAccount = model.getUserInvestor().getAccount();
                this.personalStatsMgr = Optional.of(
                        new PersonalStatisticsManager(userAccount, initialPersonalCash));
            }
            logger.info("個人統計管理器初始化成功", "CONTROLLER_INIT");
        } catch (Exception e) {
            logger.error("初始化個人統計管理器失敗: " + e.getMessage(), "CONTROLLER_INIT");
        }

        if (model.isCareerSession()) {
            bindCareerPlayerTradeStatistics(sessionRuntime.currentGeneration());
        } else if (model.getOrderBook() != null) {
            model.getOrderBook().addTradeExecutedListener(personalTradeListener);
        }

        // 註冊為模型監聽器
        model.addModelListener(this);
        // 註冊成交逐筆監聽：即時推給 OrderBookView/主視窗 Tape
        try {
            model.addPublicMarketTradeListener(tapeTradeListener);
        } catch (Throwable tt) {
            logger.warn("addPublicMarketTradeListener 註冊失敗：" + tt.getMessage(), "CONTROLLER_INIT");
        }
        sessionRuntime.addSessionListener(sessionListener);

        // 初始化按鈕事件
        initializeButtonActions();

        // 設置關閉事件：先停止模擬與介入執行緒，再退出
        mainView.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                requestApplicationClose();
            }
        });

        // 精簡：不自動開啟日誌視窗，保留手動啟用能力

        // 設置價格提醒面板的監聽器
        controlView.getPriceAlertPanel().setListener(this);
        initializeGameDashboard();
        initializeRiskControl();

        // 主力狀態：套用按鈕監聽器
        if (controlView.getMainForceApplyButton() != null) {
            controlView.getMainForceApplyButton().addActionListener(e -> {
                try {
                    String phase = (String) controlView.getMainForcePhaseCombo().getSelectedItem();
                    boolean lock = controlView.getMainForceLockCheck().isSelected();
                    Integer interval = controlView.getMainForceReplaceIntervalOrNull();
                    sessionRuntime.withCurrentSession(current -> {
                        if (current.getMainForce() != null) {
                            current.getMainForce().setManualPhase(phase, lock);
                            if (interval != null) {
                                current.getMainForce().setReplaceIntervalTicks(interval);
                            }
                        }
                        return null;
                    });
                    logger.info("主力手動階段套用：phase=" + phase + ", lock=" + lock, "MAIN_FORCE_PANEL");
                } catch (Exception ex) {
                    logger.error("套用主力手動階段失敗：" + ex.getMessage(), "MAIN_FORCE_PANEL");
                }
            });
        }

        // 只有在統計管理器初始化成功時才設置監聽器
        personalStatsMgr.ifPresent(mgr -> {
            try {
                controlView.getPersonalStatsPanel().setListener(new PersonalStatsPanelListener());
                logger.info("個人統計面板監聽器設置成功", "CONTROLLER_INIT");
            } catch (Exception e) {
                logger.error("設置個人統計面板監聽器失敗: " + e.getMessage(), "CONTROLLER_INIT");
            }
        });

        // 初始化撮合引擎控制
        initializeMatchingEngineControl();

        // 🔄 修正：更新日誌訊息以包含所有功能
        logger.info("控制器初始化完成，包括撮合引擎控制、價格提醒功能和個人統計功能", "CONTROLLER_INIT");
    }

    private void initializeGameDashboard() {
        GameDashboardPanel panel = controlView.getGameDashboardPanel();
        if (panel == null) {
            return;
        }
        panel.applySettings(gameSettings);
        panel.setListener(new GameDashboardPanel.Listener() {
            @Override
            public void onModeChanged(GameMode mode) {
                applyGameMode(mode);
            }

            @Override
            public void onSpeedChanged(SimulationSpeed speed) {
                applySimulationSpeed(speed);
            }

            @Override
            public void onSaveSettings() {
                saveGameSettings();
            }

            @Override
            public void onAiSettingsChanged(boolean enabled, int eliteBotCount) {
                gameSettings = gameSettings.withAiOpponents(enabled, eliteBotCount);
                sessionRuntime.withCurrentSession(current -> {
                    current.configureEliteBots(enabled, eliteBotCount);
                    return null;
                });
                updateCompetition();
            }
        });
        sessionRuntime.withCurrentSession(current -> {
            current.configureEliteBots(gameSettings.isAiApiEnabled(), gameSettings.getEliteBotCount());
            return null;
        });
        applyGameMode(gameSettings.getMode());
        applySimulationSpeed(gameSettings.getSpeed());
        updateCompetition();
    }

    private void initializeRiskControl() {
        RiskControlPanel panel = controlView.getRiskControlPanel();
        if (panel == null) {
            return;
        }
        panel.setListener(new RiskControlPanel.Listener() {
            @Override
            public void onAddRiskOrder(int quantity, double stopLossPct, double takeProfitPct,
                    double trailingPct, boolean oco) {
                addRiskOrder(quantity, stopLossPct, takeProfitPct, trailingPct, oco);
            }

            @Override
            public void onCancelRiskOrders() {
                riskOrderManager.cancelAll();
                updateRiskPanel();
                mainView.appendToInfoArea("已取消全部風控條件單。");
            }
        });
        updateRiskPanel();
    }

    private void addRiskOrder(int quantity, double stopLossPct, double takeProfitPct,
            double trailingPct, boolean oco) {
        try {
            double price = model.getStock().getPrice();
            int holdings = currentPlayerAccountSnapshot().account().availableStocks();
            RiskOrder order = riskOrderManager.addBracketOrder(price, holdings, quantity,
                    stopLossPct, takeProfitPct, trailingPct, oco);
            updateRiskPanel();
            mainView.appendToInfoArea("新增風控條件單：" + order.displayText());
        } catch (Exception ex) {
            mainView.showErrorMessage("新增風控條件單失敗：" + ex.getMessage(), "錯誤");
        }
    }

    private void evaluateRiskOrders(double price) {
        int holdings = currentPlayerAccountSnapshot().account().availableStocks();
        List<RiskOrder.Trigger> triggers = riskOrderManager.evaluate(price, holdings);
        for (RiskOrder.Trigger trigger : triggers) {
            TradeOutcome result = tradeCoordinator.marketSell(trigger.quantity());
            riskOrderManager.completeTrigger(trigger.id(), result.filledQuantity());
            if (result.successful()) {
                mainView.appendToInfoArea(String.format(
                        "風控觸發：%s %s，市價賣出 %d 股，均價 %.2f。",
                        trigger.id(), trigger.reason(), result.filledQuantity(), result.averagePrice()));
            } else {
                mainView.appendToInfoArea("風控觸發但賣出失敗：" + result.reason());
            }
        }
        if (!triggers.isEmpty()) {
            updateCompetition();
        }
        updateRiskPanel();
    }

    private void updateRiskPanel() {
        RiskControlPanel panel = controlView.getRiskControlPanel();
        if (panel == null || model.getStock() == null) {
            return;
        }
        int holdings = currentPlayerAccountSnapshot().account().availableStocks();
        panel.updateMarketState(model.getStock().getPrice(), holdings);
        panel.updateOrders(riskOrderManager.snapshot());
    }

    private void applyGameMode(GameMode mode) {
        if (mode == null) {
            mode = GameMode.BEGINNER;
        }
        boolean newsSandbox = sessionRuntime.isCurrentSessionNewsSandbox();
        if (newsSandbox && mode != GameMode.SANDBOX) {
            GameDashboardPanel panel = controlView.getGameDashboardPanel();
            if (panel != null) panel.applySettings(gameSettings);
            return;
        }
        gameSettings = gameSettings.withMode(mode);
        controlView.setSandboxToolsVisible(mode.isSandboxToolsEnabled());
        mainView.applyPlayerUiMode(mode.getDisplayName(),
                mode == GameMode.SANDBOX, mode == GameMode.PRO || mode == GameMode.SANDBOX);
        configureAiDifficulty(mode);
        syncMainGameHeader();
        if (controlView.getGameDashboardPanel() != null) {
            controlView.getGameDashboardPanel().appendEvent("模式切換：" + mode.getDisplayName());
        }
    }

    private void syncMainGameHeader() {
        CompetitionStanding player = latestStandings.stream().filter(CompetitionStanding::human).findFirst().orElse(null);
        CompetitionStanding leader = latestStandings.isEmpty() ? null : latestStandings.get(0);
        mainView.updateGameHeader(gameSettings.getMode().getDisplayName(),
                gameSettings.getSpeed().getDisplayName(),
                gameSettings.getSeed(),
                player == null ? 0 : player.rank(),
                leader == null ? "-" : leader.traderId(),
                latestScenarioEventText);
    }

    private void configureAiDifficulty(GameMode mode) {
        StockMarketModel.RetailStrategyConfig strategyConfig;
        int eventChance;
        int eventDuration;
        int eventImpact;
        String eventType;
        switch (mode) {
            case BEGINNER -> {
                eventChance = 80;
                eventDuration = 4;
                eventImpact = 70;
                eventType = "一般";
                strategyConfig = new StockMarketModel.RetailStrategyConfig(
                        StockMarketModel.RetailLogicModel.CONSERVATIVE,
                        0.02, 3.0, 0.006, 28.0, 72.0, 0.24, 0.025, 5, 15);
            }
            case PRO -> {
                eventChance = 55;
                eventDuration = 3;
                eventImpact = 62;
                eventType = "新聞";
                strategyConfig = new StockMarketModel.RetailStrategyConfig(
                        StockMarketModel.RetailLogicModel.MIXED,
                        0.04, 7.0, 0.010, 30.0, 70.0, 0.18, 0.02, 2, 8);
            }
            case SANDBOX -> {
                eventChance = 60;
                eventDuration = 3;
                eventImpact = 65;
                eventType = "一般";
                strategyConfig = StockMarketModel.RetailStrategyConfig.defaults();
            }
            default -> throw new IllegalStateException("unsupported game mode: " + mode);
        }
        final int selectedEventChance = eventChance;
        final int selectedEventDuration = eventDuration;
        final int selectedEventImpact = eventImpact;
        final String selectedEventType = eventType;
        final StockMarketModel.RetailStrategyConfig selectedConfig = strategyConfig;
        sessionRuntime.withCurrentSession(current -> {
            current.setEventParams(selectedEventChance, selectedEventDuration,
                    selectedEventImpact, selectedEventType);
            current.setRetailStrategyConfig(selectedConfig);
            return null;
        });
    }

    private void applySimulationSpeed(SimulationSpeed speed) {
        if (speed == null) {
            speed = SimulationSpeed.NORMAL;
        }
        boolean wasRunning = sessionRuntime.isRunning();
        gameSettings = gameSettings.withSpeed(speed);
        syncMainGameHeader();
        if (speed.isPaused()) {
            sessionRuntime.stopAutoPriceFluctuation();
            controlView.getStopButton().setText("繼續");
        } else {
            sessionRuntime.setSimulationPeriodMillis(speed.getPeriodMillis());
            if (wasRunning) {
                sessionRuntime.startAutoPriceFluctuation();
            }
            controlView.getStopButton().setText("停止");
        }
        if (controlView.getGameDashboardPanel() != null) {
            controlView.getGameDashboardPanel().appendEvent("速度切換：" + speed.getDisplayName());
        }
    }

    private void saveGameSettings() {
        try {
            gameSettings.save();
            mainView.appendToInfoArea("遊戲設定已保存：" + GameSettings.settingsFile());
        } catch (Exception ex) {
            mainView.showErrorMessage("保存遊戲設定失敗：" + ex.getMessage(), "錯誤");
        }
    }

    private void updateCompetition() {
        StockMarketModel callbackModel = model;
        GameDashboardPanel panel = controlView.getGameDashboardPanel();
        if (panel == null || callbackModel == null) {
            return;
        }
        if (callbackModel.isCareerInformationRestricted()) {
            return;
        }
        latestStandings = competitionTracker.update(callbackModel.getTraderSnapshots());
        panel.updateCompetition(latestStandings, callbackModel.getEliteAiStatus());
        syncMainGameHeader();
    }

    private void maybeTriggerScenarioEvent() {
        GameDashboardPanel panel = controlView.getGameDashboardPanel();
        var engine = model.getMarketEvents();
        if (engine == null) {
            latestScenarioEventText = "";
            syncMainGameHeader();
            return;
        }
        latestScenarioEventText = engine.status();
        var history = engine.history();
        String text = history.isEmpty() ? "" : history.get(history.size() - 1);
        if (!text.isEmpty() && !text.equals(lastDisplayedMarketEvent)) {
            lastDisplayedMarketEvent = text;
            if (panel != null) panel.appendEvent(text);
            mainView.appendToInfoArea(text);
        }
        syncMainGameHeader();
    }


    /**
     * 初始化按鈕動作
     */
    private void initializeButtonActions() {
        // 停止按鈕事件
        controlView.getStopButton().addActionListener(e -> {
            if (sessionRuntime.isRunning()) {
                sessionRuntime.stopAutoPriceFluctuation();
                controlView.getStopButton().setText("繼續");
                mainView.appendToInfoArea("模擬已暫停。");
                // 禁用快捷交易
                if (quickTradePanel != null) {
                    quickTradePanel.setQuickTradeEnabled(false);
                }
            } else {
                if (gameSettings.getSpeed().isPaused()) {
                    mainView.appendToInfoArea("目前速度設定為暫停，請先在「遊戲進度」切換速度。");
                    return;
                }
                sessionRuntime.startAutoPriceFluctuation();
                controlView.getStopButton().setText("暫停");
                mainView.appendToInfoArea("模擬已繼續。");
                // 啟用快捷交易
                if (quickTradePanel != null) {
                    quickTradePanel.setQuickTradeEnabled(true);
                }
            }
        });

        // 限價買入按鈕事件
        controlView.getLimitBuyButton().addActionListener(e -> handleLimitBuy());

        // 限價賣出按鈕事件
        controlView.getLimitSellButton().addActionListener(e -> handleLimitSell());

        // 市價買入按鈕事件
        controlView.getMarketBuyButton().addActionListener(e -> handleMarketBuy());

        // 市價賣出按鈕事件
        controlView.getMarketSellButton().addActionListener(e -> handleMarketSell());

        // 取消訂單按鈕事件
        controlView.getCancelOrderButton().addActionListener(e -> handleCancelOrders());

        // 查看訂單按鈕事件
        controlView.getViewOrdersButton().addActionListener(e -> {
            if (orderViewer == null || !orderViewer.isDisplayable()) {
                OrderViewer openedViewer = new OrderViewer(model.getOrderBook());
                orderViewer = openedViewer;
                openedViewer.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowClosed(WindowEvent event) {
                        if (orderViewer == openedViewer) {
                            orderViewer = null;
                        }
                    }
                });
            }
            showAndFocus(orderViewer);
        });

        // 成交記錄按鈕事件
        JButton transactionHistoryButton = controlView.getTransactionHistoryButton();
        if (transactionHistoryButton != null) {
            transactionHistoryButton.addActionListener(e -> {
                if (transactionHistoryViewer == null || !transactionHistoryViewer.isDisplayable()) {
                    TransactionHistoryViewer openedViewer = new TransactionHistoryViewer(model);
                    transactionHistoryViewer = openedViewer;
                    openedViewer.addWindowListener(new WindowAdapter() {
                        @Override
                        public void windowClosed(WindowEvent e) {
                            if (transactionHistoryViewer == openedViewer) {
                                transactionHistoryViewer = null;
                            }
                        }
                    });
                }
                showAndFocus(transactionHistoryViewer);

                mainView.appendToInfoArea("打開成交記錄視窗");
            });
        }
    }

    private void forwardPublicTradeToTape(PublicMarketTradeFacts.TradeSample trade) {
        mainView.recordInOutTrade(trade.buyerInitiated(), trade.volume());
        mainView.refreshFormalTradingScreen();
        boolean career = model.isCareerSession();
        double bestBid = career ? 0.0 : trade.price();
        double bestAsk = career ? 0.0 : trade.price();
        boolean slippageAvailable = !career;
        try {
            PublicMarketOrderBookFacts book = model.capturePublicMarketOrderBookFacts();
            if (book.bids().availability() == FactAvailability.AVAILABLE
                    && book.bids().bestPrice() > 0) {
                bestBid = book.bids().bestPrice();
            }
            if (book.asks().availability() == FactAvailability.AVAILABLE
                    && book.asks().bestPrice() > 0) {
                bestAsk = book.asks().bestPrice();
            }
            boolean requiredQuoteAvailable = trade.buyerInitiated()
                    ? book.asks().availability() == FactAvailability.AVAILABLE && bestAsk > 0
                    : book.bids().availability() == FactAvailability.AVAILABLE && bestBid > 0;
            slippageAvailable = career ? requiredQuoteAvailable : true;
        } catch (RuntimeException failure) {
            slippageAvailable = !career;
            String detail = career ? failure.getClass().getSimpleName() : failure.getMessage();
            logger.debugThrottled("逐筆成交 UI 更新失敗：" + detail,
                    "UI_UPDATE", "tape-trade", 60_000);
        }
        mainView.pushTapeTrade(trade.buyerInitiated(), trade.price(),
                trade.volume(), bestBid, bestAsk, slippageAvailable);
    }

    private void onSessionPublished(StockMarketModel oldSession, StockMarketModel newSession,
            SessionGeneration generation) {
        if (closed.get()) return;
        try {
            oldSession.removeModelListener(this);
            oldSession.removePublicMarketTradeListener(tapeTradeListener);
            if (careerPlayerTradeSubscription != null) {
                careerPlayerTradeSubscription.close();
                careerPlayerTradeSubscription = null;
            } else if (!oldSession.isCareerSession() && oldSession.getOrderBook() != null) {
                oldSession.getOrderBook().removeTradeExecutedListener(personalTradeListener);
            }
            newSession.addModelListener(this);
            newSession.addPublicMarketTradeListener(tapeTradeListener);
            if (newSession.isCareerSession()) {
                bindCareerPlayerTradeStatistics(generation);
            } else if (newSession.getOrderBook() != null) {
                newSession.getOrderBook().addTradeExecutedListener(personalTradeListener);
            }
            model = newSession;
            mainView.setModel(newSession);
            mainView.rebindFormalTradingScreen();
            mainView.refreshFormalTradingScreen();
            logger.info("Session publish 已切換至 generation " + generation.value(), "SESSION_PUBLISH");
        } catch (RuntimeException exception) {
            // Publish is already committed; UI rebinding cannot roll back B.
            logger.warn("Session publish 後 UI listener rebinding 失敗："
                    + exception.getMessage(), "SESSION_PUBLISH");
        }
    }

    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        interventionService.close();
        sessionRuntime.removeSessionListener(sessionListener);
        model.removeModelListener(this);
        model.removePublicMarketTradeListener(tapeTradeListener);
        if (careerPlayerTradeSubscription != null) {
            careerPlayerTradeSubscription.close();
            careerPlayerTradeSubscription = null;
        } else if (!model.isCareerSession() && model.getOrderBook() != null) {
            model.getOrderBook().removeTradeExecutedListener(personalTradeListener);
        }
        if (orderViewer != null) orderViewer.dispose();
        if (transactionHistoryViewer != null) transactionHistoryViewer.dispose();
        orderViewer = null;
        transactionHistoryViewer = null;
        controlView.dispose();
        sessionRuntime.close();
    }

    private void bindCareerPlayerTradeStatistics(SessionGeneration generation) {
        GameSessionRuntime.CareerPlayerTradeSubscription subscription = sessionRuntime
                .subscribeCareerPlayerTradeStatistics(generation,
                        this::recordCareerPersonalTrade);
        careerPlayerTradeSubscription = subscription;
        personalStatsMgr.ifPresent(manager ->
                manager.bindTradeFeedStatus(subscription::mayBeIncomplete));
    }

    private void requestApplicationClose() {
        StockMainAction.application.research.PlayerResearchDiscardToken token =
                sessionRuntime.researchDiscardToken();
        boolean hasResearchDraft = mainView.hasUnsubmittedPlayerResearchDraft();
        String warning = (token.hasResearch()
                ? "目前場次的研究假設與筆記不包含在存檔中，關閉後會遺失。\n" : "")
                + (hasResearchDraft ? "尚未儲存的研究表單內容也會遺失。\n" : "");
        if ((token.hasResearch() || hasResearchDraft)
                && JOptionPane.showConfirmDialog(mainView,
                        warning + "確定關閉遊戲嗎？",
                        "關閉遊戲", JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        if (!sessionRuntime.closeIfResearchUnchanged(token)) {
            JOptionPane.showMessageDialog(mainView,
                    "確認期間研究內容已更新，遊戲尚未關閉。請重新確認。",
                    "研究已更新", JOptionPane.WARNING_MESSAGE);
            return;
        }
        close();
        mainView.dispose();
        System.exit(0);
    }

    private static void showAndFocus(JFrame window) {
        if ((window.getExtendedState() & JFrame.ICONIFIED) != 0) {
            window.setExtendedState(window.getExtendedState() & ~JFrame.ICONIFIED);
        }
        if (!window.isVisible()) {
            window.setVisible(true);
        }
        window.toFront();
        window.requestFocusInWindow();
    }

    /**
     * 初始化撮合引擎控制
     */
    public void initializeMatchingEngineControl() {
        MatchingEnginePanel panel = controlView.getMatchingEnginePanel();
        if (panel == null) {
            logger.error("無法獲取撮合引擎面板", "CONTROLLER_INIT");
            return;
        }

        // 設置初始值
        OrderBook orderBook = model.getOrderBook();
        if (orderBook != null) {
            MatchingMode currentMode = orderBook.getMatchingMode();
            panel.updateCurrentMode(currentMode);

            // 添加詳細日誌
            logger.info("初始化撮合引擎面板：當前模式=" + currentMode, "MATCHING_ENGINE");

        } else {
            logger.error("OrderBook 實例為 null", "CONTROLLER_INIT");
        }
    }

    /**
     * 處理限價買入操作（修正版）
     */
    private void handleLimitBuy() {
        // 先輸入股數
        String qtyStr = mainView.showInputDialog("輸入購買股數:", "限價買入", JOptionPane.PLAIN_MESSAGE);
        if (qtyStr == null) {
            return;   // 取消
        }

        // 再輸入價格
        String priceStr = mainView.showInputDialog("輸入掛單價格:", "限價買入", JOptionPane.PLAIN_MESSAGE);
        if (priceStr == null) {
            return; // 取消
        }

        try {
            int quantity = Integer.parseInt(qtyStr.trim());
            double limitPrice = Double.parseDouble(priceStr.trim());

            if (quantity <= 0 || limitPrice <= 0) {
                mainView.showErrorMessage("股數與價格都必須大於 0。", "錯誤");
                return;
            }

            double totalCost = limitPrice * quantity;
            double availableFunds = currentPlayerAccountSnapshot().account()
                    .availableCashCents() / 100.0;
            if (availableFunds < totalCost) {
                mainView.showErrorMessage("資金不足以購買 " + quantity + " 股。", "錯誤");
                return;
            }

            // 送出限價買單
            TradeOutcome outcome = tradeCoordinator.limitBuy(quantity, limitPrice);
            if (!outcome.successful()) {
                mainView.showErrorMessage("限價買入失敗：可能資金不足、市場無對應賣單，或價格超出允許範圍。", "失敗");
                return;
            }

            mainView.appendToInfoArea(String.format("限價買入委託已送出：%d 股 @ %.2f，預留金額 %.2f",
                    quantity, limitPrice, totalCost));

        } catch (NumberFormatException ex) {
            mainView.showErrorMessage("請輸入有效的數字。", "錯誤");
        }
    }

    /**
     * 處理限價賣出操作（修正版）
     */
    private void handleLimitSell() {
        // 先輸入股數
        String qtyStr = mainView.showInputDialog("輸入賣出股數:", "限價賣出", JOptionPane.PLAIN_MESSAGE);
        if (qtyStr == null) {
            return;   // 取消
        }

        // 再輸入價格
        String priceStr = mainView.showInputDialog("輸入掛單價格:", "限價賣出", JOptionPane.PLAIN_MESSAGE);
        if (priceStr == null) {
            return; // 取消
        }

        try {
            int quantity = Integer.parseInt(qtyStr.trim());
            double limitPrice = Double.parseDouble(priceStr.trim());

            if (quantity <= 0 || limitPrice <= 0) {
                mainView.showErrorMessage("股數與價格都必須大於 0。", "錯誤");
                return;
            }

            if (currentPlayerAccountSnapshot().account().availableStocks() < quantity) {
                mainView.showErrorMessage("持股不足以賣出 " + quantity + " 股。", "錯誤");
                return;
            }

            double totalRevenue = limitPrice * quantity;

            // 送出限價賣單
            TradeOutcome outcome = tradeCoordinator.limitSell(quantity, limitPrice);
            if (!outcome.successful()) {
                mainView.showErrorMessage("限價賣出失敗：可能持股不足、市場無對應買單，或價格超出允許範圍。", "失敗");
                return;
            }

            mainView.appendToInfoArea(String.format("限價賣出委託已送出：%d 股 @ %.2f，預估金額 %.2f",
                    quantity, limitPrice, totalRevenue));

        } catch (NumberFormatException ex) {
            mainView.showErrorMessage("請輸入有效的數字。", "錯誤");
        }
    }

    /**
     * 處理市價買入操作（修正版）
     */
    private void handleMarketBuy() {
        String input = mainView.showInputDialog("輸入購買股數:", "市價買入", JOptionPane.PLAIN_MESSAGE);
        if (input == null) {
            return;
        }

        try {
            int quantity = Integer.parseInt(input);
            if (quantity <= 0) {
                mainView.showErrorMessage("股數必須大於0。", "錯誤");
                return;
            }

            TradeOutcome result = tradeCoordinator.marketBuy(quantity);
            if (!result.successful()) {
                mainView.showErrorMessage("市價買入未成交：" + result.reason(), "錯誤");
                return;
            }
            mainView.appendToInfoArea(String.format("市價買入成交 %d 股，均價 %.2f，實際成本 %.2f",
                    result.filledQuantity(), result.averagePrice(), result.totalValue()));
            if (result.status() == TradeOutcomeStatus.PARTIALLY_FILLED) {
                mainView.showInfoMessage("市價買入部分成交，已完成 " + result.filledQuantity()
                        + " 股，剩餘需求未滿足。", "部分成交");
            }
        } catch (NumberFormatException ex) {
            mainView.showErrorMessage("請輸入有效的股數。", "錯誤");
        }
    }

    /**
     * 處理市價賣出操作（修正版）
     */
    private void handleMarketSell() {
        String input = mainView.showInputDialog("輸入賣出股數:", "市價賣出", JOptionPane.PLAIN_MESSAGE);
        if (input == null) {
            return;
        }

        try {
            int quantity = Integer.parseInt(input);
            if (quantity <= 0) {
                mainView.showErrorMessage("股數必須大於0。", "錯誤");
                return;
            }

            TradeOutcome result = tradeCoordinator.marketSell(quantity);
            if (!result.successful()) {
                mainView.showErrorMessage("市價賣出未成交：" + result.reason(), "錯誤");
                return;
            }
            mainView.appendToInfoArea(String.format("市價賣出成交 %d 股，均價 %.2f，實際收入 %.2f",
                    result.filledQuantity(), result.averagePrice(), result.totalValue()));
            if (result.status() == TradeOutcomeStatus.PARTIALLY_FILLED) {
                mainView.showInfoMessage("市價賣出部分成交，已完成 " + result.filledQuantity()
                        + " 股，剩餘需求未滿足。", "部分成交");
            }
        } catch (NumberFormatException ex) {
            mainView.showErrorMessage("請輸入有效的股數。", "錯誤");
        }
    }

    /**
     * 處理取消訂單操作
     */
    private void handleCancelOrders() {
        int confirm = mainView.showConfirmDialog("確定要取消所有掛單嗎？", "確認取消訂單", JOptionPane.YES_NO_OPTION);

        if (confirm == JOptionPane.YES_OPTION) {
            sessionRuntime.cancelAllOrders();
            mainView.appendToInfoArea("所有訂單已取消。");
        }
    }

    /**
     * 啟動模擬
     */
    public void startSimulation() {
        if (gameSettings.getSpeed().isPaused()) {
            controlView.getStopButton().setText("繼續");
            return;
        }
        sessionRuntime.startAutoPriceFluctuation();
    }

    // 已移除自動開啟日誌視窗的方法

    // ======== 模型事件監聽器方法 ========
    @Override
    public void onPriceChanged(double price, double sma) {
        mainView.refreshFormalTradingScreen();
        mainView.updatePriceChart(model.getTimeStep(), price, sma);
        updatePrice(price);

        // 更新快捷交易面板的當前價格
        if (quickTradePanel != null) {
            quickTradePanel.updateCurrentPrice(price);
        }

        personalStatsMgr.ifPresent(mgr -> {
            mgr.updateCurrentPrice(price);
            if (model.getTimeStep() % 10 == 0) {
                SwingUtilities.invokeLater(() ->
                    controlView.getPersonalStatsPanel().updateStatistics(mgr.getStatistics()));
            }
        });
        GameDashboardPanel gamePanel = controlView.getGameDashboardPanel();
        if (model.getTimeStep() % 5 == 0 && gamePanel != null) {
            updateCompetition();
        }
        evaluateRiskOrders(price);
        maybeTriggerScenarioEvent();
    }

    @Override
    public void onTechnicalIndicatorsUpdated(double volatility, double rsi, double wap) {
        StockMarketModel callbackModel = model;
        mainView.refreshFormalTradingScreen();
        mainView.updateTechnicalIndicators(callbackModel.getTimeStep(), volatility, rsi, wap);

        // 統計表格與損益圖不需要每 tick 全量重建。
        if (callbackModel.getTimeStep() % 5 != 0) {
            return;
        }
        if (callbackModel.isCareerInformationRestricted()) {
            return;
        }
        // 同時更新損益圖表
        mainView.updateProfitChart(
                callbackModel.getAverageRetailCash(),
                callbackModel.getAverageRetailStocks(),
                callbackModel.getStock().getPrice(),
                initialRetailCash,
                callbackModel.getMainForce().getAccount().getAvailableFunds(),
                callbackModel.getMainForce().getAccount().getStockInventory(),
                initialMainForceCash
        );

        // 同步更新：散戶資訊表與散戶損益圖
        java.util.List<StockMainAction.model.RetailInvestorAI> investors = callbackModel.getRetailInvestors();
        if (investors != null && !investors.isEmpty()) {
            mainView.updateRetailInfoTable(investors, callbackModel.getStock().getPrice());
            mainView.updateRetailProfitChart(investors, callbackModel.getStock().getPrice(), callbackModel.getInitialRetailCash());
        }

        // 新增：更新「市場參與者」表格（主力/做市/噪音/散戶/個人）
        // 為避免 UI 過度頻繁刷新，這裡每 2 tick 更新一次即可
        try {
            if (callbackModel.getTimeStep() % 2 == 0) {
                mainView.updateTraderInfoTable(callbackModel.getTraderSnapshots());
            }
        } catch (Exception uiEx1) {
            logger.warn("更新市場參與者表格失敗：" + uiEx1.getMessage(), "UI_UPDATE");
        }

        // 新增：更新主力階段與近期趨勢顯示
        try {
            double recentTrend = callbackModel.getMarketAnalyzer().getRecentPriceTrend();
            String phaseName = callbackModel.getMainForce() != null ? callbackModel.getMainForce().getPhaseName() : "-";
            mainView.updateMainForceStatus(phaseName, recentTrend);
            controlView.updateMainForceStatus(phaseName, recentTrend);
        } catch (Exception uiEx2) {
            logger.warn("更新主力狀態顯示失敗：" + uiEx2.getMessage(), "UI_UPDATE");
        }
    }

    @Override
    public void onMACDUpdated(double macdLine, double signalLine, double histogram) {
        if (mainView != null) {
            mainView.updateMACDIndicator(model.getTimeStep(), macdLine, signalLine, histogram);
        }
    }

    @Override
    public void onBollingerBandsUpdated(double upperBand, double middleBand, double lowerBand) {
        if (mainView != null) {
            mainView.updateBollingerBandsIndicator(model.getTimeStep(), upperBand, middleBand, lowerBand);
        }
    }

    @Override
    public void onKDJUpdated(double kValue, double dValue, double jValue) {
        if (mainView != null) {
            mainView.updateKDJIndicator(model.getTimeStep(), kValue, dValue, jValue);
        }
    }

    @Override
    public void onVolumeUpdated(int volume) {
        mainView.updateVolumeChart(model.getTimeStep(), volume);
    }

    @Override
    public void onMarketStateChanged(double retailCash, int retailStocks,
            double mainForceCash, int mainForceStocks,
            double targetPrice, double avgCostPrice,
            double funds, int inventory) {
        mainView.updateMarketStateLabels(
                model.getStock().getPrice(),
                retailCash,
                retailStocks,
                mainForceCash,
                mainForceStocks,
                targetPrice,
                avgCostPrice,
                funds,
                inventory,
                model.getMarketAnalyzer().getWeightedAveragePrice()
        );
    }

    @Override
    public void onUserAccountUpdated(int stockQuantity, double cash, double avgPrice, double targetPrice) {
        mainView.refreshFormalTradingScreen();
        controlView.updateUserInfo(stockQuantity, cash, avgPrice, targetPrice);

        // 更新快捷交易面板的資金和持股
        if (quickTradePanel != null) {
            quickTradePanel.updateAvailableFunds(cash);
            quickTradePanel.updateCurrentHoldings(stockQuantity);
        }
    }

    @Override
    public void onInfoMessage(String message) {
        mainView.appendToInfoArea(message);
    }

    @Override
    public void onOrderBookChanged() {
        StockMarketModel callbackModel = model;
        mainView.refreshFormalTradingScreen();
        if (callbackModel.isCareerInformationRestricted()) {
            return;
        }
        mainView.updateOrderBookDisplay(callbackModel.getOrderBook());
    }

    // ======== 價格提醒事件監聽器方法 ========
    /**
     * 處理添加價格提醒事件 當用戶在UI中點擊"添加提醒"按鈕時觸發
     */
    @Override
    public void onAddAlert(double targetPrice, PriceAlert.AlertType type, boolean sound, boolean popup) {
        try {
            PriceAlert alert = new PriceAlert(targetPrice, type, sound, popup);
            priceAlertManager.addAlert(alert);
            updateAlertDisplay();

            logger.info(String.format("新增價格提醒：%s %.2f，音效=%s，彈窗=%s",
                    type.getDisplayName(), targetPrice, sound, popup), "PRICE_ALERT");

            mainView.appendToInfoArea(String.format("已添加價格提醒：%s %.2f",
                    type.getDisplayName(), targetPrice));
        } catch (Exception e) {
            logger.error("添加價格提醒失敗：" + e.getMessage(), "PRICE_ALERT");
            mainView.showErrorMessage("添加價格提醒失敗：" + e.getMessage(), "錯誤");
        }
    }

    /**
     * 處理刪除價格提醒事件 當用戶在UI中點擊"刪除選中"按鈕時觸發
     */
    @Override
    public void onRemoveAlert(int index) {
        try {
            if (index >= 0 && index < priceAlertManager.getAlerts().size()) {
                PriceAlert removedAlert = priceAlertManager.getAlerts().get(index);
                priceAlertManager.removeAlert(index);
                updateAlertDisplay();

                logger.info(String.format("刪除價格提醒：%s %.2f",
                        removedAlert.getType().getDisplayName(),
                        removedAlert.getTargetPrice()), "PRICE_ALERT");

                mainView.appendToInfoArea("已刪除價格提醒");
            }
        } catch (Exception e) {
            logger.error("刪除價格提醒失敗：" + e.getMessage(), "PRICE_ALERT");
            mainView.showErrorMessage("刪除價格提醒失敗：" + e.getMessage(), "錯誤");
        }
    }

    /**
     * 處理清空所有價格提醒事件 當用戶在UI中點擊"清空全部"按鈕時觸發
     */
    @Override
    public void onClearAllAlerts() {
        try {
            int alertCount = priceAlertManager.getAlerts().size();
            priceAlertManager.clearAllAlerts();
            updateAlertDisplay();

            logger.info("清空所有價格提醒，共" + alertCount + "個", "PRICE_ALERT");
            mainView.appendToInfoArea("已清空所有價格提醒（" + alertCount + "個）");
        } catch (Exception e) {
            logger.error("清空價格提醒失敗：" + e.getMessage(), "PRICE_ALERT");
            mainView.showErrorMessage("清空價格提醒失敗：" + e.getMessage(), "錯誤");
        }
    }

    /**
     * 更新UI中的提醒列表顯示 私有方法，用於同步數據到UI
     */
    private void updateAlertDisplay() {
        SwingUtilities.invokeLater(() -> {
            controlView.getPriceAlertPanel().updateAlertList(priceAlertManager.getAlerts());
        });
    }

    /**
     * 更新當前價格並觸發提醒檢查 這是連接價格變化和提醒系統的關鍵方法
     */
    private void updatePrice(double newPrice) {
        try {
            // 更新價格提醒管理器
            priceAlertManager.updatePrice(newPrice);

            // 更新UI顯示
            controlView.getPriceAlertPanel().updateCurrentPrice(newPrice);

            // 更新提醒列表顯示（如果有提醒被觸發，狀態會改變）
            updateAlertDisplay();

        } catch (Exception e) {
            logger.error("更新價格提醒時發生錯誤：" + e.getMessage(), "PRICE_ALERT");
        }
    }

    /**
     * 重置所有提醒狀態 公開方法，可以從外部調用來重置提醒
     */
    public void resetAllPriceAlerts() {
        try {
            priceAlertManager.resetAllAlerts();
            updateAlertDisplay();

            logger.info("重置所有價格提醒狀態", "PRICE_ALERT");
            mainView.appendToInfoArea("已重置所有價格提醒狀態");
        } catch (Exception e) {
            logger.error("重置價格提醒失敗：" + e.getMessage(), "PRICE_ALERT");
        }
    }

    /**
     * 獲取價格提醒管理器 提供對外接口，用於擴展功能
     */
    public PriceAlertManager getPriceAlertManager() {
        return priceAlertManager;
    }

    // ======== 內部類別與個人統計監聽器方法 ========
    // 定義一個私人統計面板的事件監聽器
    private class PersonalStatsPanelListener implements PersonalStatsPanel.PersonalStatsPanelListener {

        @Override
        public void onRefreshStats() {
            try {
                double currentPrice = model.getStock().getPrice();
                personalStatsMgr.ifPresent(mgr -> {
                    mgr.updateCurrentPrice(currentPrice);
                    controlView.getPersonalStatsPanel().updateStatistics(mgr.getStatistics());
                });
                logger.info("刷新個人統計資料", "PERSONAL_STATS");
            } catch (Exception e) {
                logger.error("刷新個人統計失敗: " + e.getMessage(), "PERSONAL_STATS");
                mainView.showErrorMessage("刷新統計失敗: " + e.getMessage(), "錯誤");
            }
        }

        @Override
        public void onResetStats() {
            try {
                personalStatsMgr.ifPresent(mgr -> {
                    mgr.resetStatistics();
                    controlView.getPersonalStatsPanel().updateStatistics(mgr.getStatistics());
                });
                mainView.appendToInfoArea("個人統計資料已重置");
                logger.info("重置個人統計資料", "PERSONAL_STATS");
            } catch (Exception e) {
                logger.error("重置個人統計失敗: " + e.getMessage(), "PERSONAL_STATS");
                mainView.showErrorMessage("重置統計失敗: " + e.getMessage(), "錯誤");
            }
        }

        @Override
        public void onExportStats() {
            try {
                // 產生統計報告
                String report = generateStatsReport();

                // 顯示報告的對話視窗
                JTextArea reportArea = new JTextArea(report);
                reportArea.setEditable(false);
                reportArea.setFont(new Font("Monospaced", Font.PLAIN, 12));

                JScrollPane scrollPane = new JScrollPane(reportArea);
                scrollPane.setPreferredSize(new Dimension(600, 400));

                JOptionPane.showMessageDialog(
                        controlView,
                        scrollPane,
                        "個人交易統計報告",
                        JOptionPane.INFORMATION_MESSAGE
                );

                // 紀錄日誌
                logger.info("導出個人統計報告", "PERSONAL_STATS");
            } catch (Exception e) {
                // 若導出失敗，紀錄錯誤並顯示錯誤訊息
                logger.error("導出個人統計報告失敗: " + e.getMessage(), "PERSONAL_STATS");
                mainView.showErrorMessage("導出報告失敗: " + e.getMessage(), "錯誤");
            }
        }
    }

    // === 統計報告生成方法 ===
    private String generateStatsReport() {
        PersonalStatistics stats = personalStatsMgr.map(PersonalStatisticsManager::getStatistics).orElse(null);
        if (stats == null) return "個人統計管理器未初始化，無法產生報告。";
        StringBuilder report = new StringBuilder();

        report.append("===============================\n");
        report.append("     個人交易統計報告\n");
        report.append("===============================\n\n");

        report.append("【投資組合概況】\n");
        report.append(String.format("初始資金: %.2f\n", stats.getInitialCash()));
        report.append(String.format("當前投資組合價值: %.2f\n", stats.getCurrentPortfolioValue()));
        report.append(String.format("總損益: %.2f (%.2f%%)\n", stats.getTotalProfitLoss(), stats.getReturnRate()));
        report.append(String.format("  已實現損益: %.2f\n", stats.getTotalProfitLoss() - stats.getUnrealizedProfitLoss()));
        report.append(String.format("  未實現損益: %.2f\n", stats.getUnrealizedProfitLoss()));
        report.append(String.format("今日損益: %.2f\n", stats.getTodayProfitLoss()));
        report.append("\n");

        report.append("【持倉情況】\n");
        report.append(String.format("當前現金: %.2f\n", stats.getCurrentCash()));
        report.append(String.format("當前持股: %d股\n", stats.getCurrentHoldings()));
        report.append(String.format("平均成本價: %.2f\n", stats.getAvgCostPrice()));
        report.append("\n");

        report.append("【交易統計】\n");
        report.append(String.format("總交易次數: %d筆\n", stats.getTotalTrades()));
        report.append(String.format("獲利交易: %d筆\n", stats.getWinningTrades()));
        report.append(String.format("虧損交易: %d筆\n", stats.getLosingTrades()));
        report.append(String.format("勝率: %.1f%%\n", stats.getWinRate()));
        report.append(String.format("平均每筆損益: %.2f\n", stats.getAvgProfitPerTrade()));
        report.append(String.format("盈虧比: %.2f\n", stats.getPayoffRatio()));
        report.append(String.format("平均持倉時間: %.1f 分鐘\n", stats.getAverageHoldingMinutes()));
        report.append("\n");

        report.append("【風險指標】\n");
        report.append(String.format("最大回撤: %.2f%%\n", stats.getMaxDrawdown()));
        report.append(String.format("單筆最大獲利: %.2f\n", stats.getMaxSingleProfit()));
        report.append(String.format("單筆最大虧損: %.2f\n", stats.getMaxSingleLoss()));
        report.append(String.format("風險提示: %s\n", stats.getTradeIntensityWarning()));
        report.append("\n");

        report.append("【最近交易紀錄】\n");
        List<PersonalStatistics.TradeRecord> recentTrades = stats.getTradesByPeriod(PersonalStatistics.StatsPeriod.TODAY);
        if (recentTrades.isEmpty()) {
            report.append("今日無交易紀錄\n");
        } else {
            for (int i = Math.max(0, recentTrades.size() - 10); i < recentTrades.size(); i++) {
                PersonalStatistics.TradeRecord record = recentTrades.get(i);
                report.append(String.format("%s\n", record.toString()));
            }
        }

        report.append("\n===============================\n");
        report.append("報告生成時間: " + java.time.LocalDateTime.now().format(
                java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));

        return report.toString();
    }

    /**
     * 獲取個人統計管理（可能為空）
     */
    public Optional<PersonalStatisticsManager> getPersonalStatisticsManager() {
        return personalStatsMgr;
    }

    /**
     * 手動刷新個人紀錄
     */
    public void refreshPersonalStatistics() {
        double currentPrice = model.getStock().getPrice();
        personalStatsMgr.ifPresent(mgr -> {
            mgr.updateCurrentPrice(currentPrice);
            controlView.getPersonalStatsPanel().updateStatistics(mgr.getStatistics());
        });
    }

    private void recordPersonalTrade(TradeExecuted event) {
        boolean personalBuy = "PERSONAL".equalsIgnoreCase(event.buyerType());
        boolean personalSell = "PERSONAL".equalsIgnoreCase(event.sellerType());
        if (!personalBuy && !personalSell) {
            return;
        }
        personalStatsMgr.ifPresent(manager -> {
            if (personalBuy) {
                manager.recordBuyTrade(event.volume(), event.price(), event.price());
            }
            if (personalSell) {
                manager.recordSellTrade(event.volume(), event.price(), event.price());
            }
            SwingUtilities.invokeLater(() ->
                    controlView.getPersonalStatsPanel().updateStatistics(manager.getStatistics()));
            updateCompetition();
        });
    }

    private void recordCareerPersonalTrade(PlayerTradeFill fill) {
        if (closed.get()) {
            throw new IllegalStateException("Career controller closed before player trade statistics update");
        }
        PersonalStatisticsManager manager = personalStatsMgr.orElseThrow(
                () -> new IllegalStateException("Career personal statistics manager is unavailable"));
        boolean recorded = fill.side() == OrderSide.BUY
                ? manager.tryRecordBuyTrade(fill.quantity(), fill.price(), fill.price())
                : manager.tryRecordSellTrade(fill.quantity(), fill.price(), fill.price());
        if (!recorded) {
            throw new IllegalStateException("Career personal statistics update failed");
        }
        if (manager.hasIncompleteTradeStatistics()
                && careerStatisticsIncompleteReported.compareAndSet(false, true)) {
            logger.warn("Career personal trade statistics may be incomplete", "CAREER_TRADE_STATS");
        }
        SwingUtilities.invokeLater(() -> {
            if (!closed.get()) {
                controlView.getPersonalStatsPanel().updateStatistics(manager.getStatistics());
            }
        });
    }

    // ======== 快捷交易事件監聽器方法 ========
    @Override
    public void onQuickTradeExecute(QuickTradeConfig config) {
        try {
            // 獲取當前帳戶狀態
            var account = currentPlayerAccountSnapshot().account();
            double availableFunds = account.availableCashCents() / 100.0;
            int currentHoldings = account.availableStocks();
            double currentPrice = model.getStock().getPrice();

            // 計算交易參數
            QuickTradeManager.QuickTradeResult result = quickTradeManager.calculateQuickTrade(
                    config, availableFunds, currentHoldings, currentPrice
            );

            if (!result.isSuccess()) {
                mainView.showErrorMessage(result.getMessage(), "快捷交易失敗");
                return;
            }

            // 執行交易
            TradeOutcome tradeOutcome;
            if (config.isBuy()) {
                tradeOutcome = config.isMarketOrder()
                        ? tradeCoordinator.marketBuy(result.getQuantity())
                        : tradeCoordinator.limitBuy(result.getQuantity(), result.getPrice());
            } else {
                tradeOutcome = config.isMarketOrder()
                        ? tradeCoordinator.marketSell(result.getQuantity())
                        : tradeCoordinator.limitSell(result.getQuantity(), result.getPrice());
            }
            boolean success = tradeOutcome.successful();

            if (success) {
                int reportedQuantity = config.isMarketOrder()
                        ? tradeOutcome.filledQuantity() : result.getQuantity();
                double reportedPrice = config.isMarketOrder()
                        ? tradeOutcome.averagePrice() : result.getPrice();
                double reportedTotal = config.isMarketOrder()
                        ? tradeOutcome.totalValue() : result.getTotalAmount();
                // 顯示成功訊息
                String tradeType = config.isBuy() ? "買入" : "賣出";
                if (config.isMarketOrder()) {
                    mainView.appendToInfoArea(String.format("快捷交易成交：%s %d 股 @ %.2f，總金額 %.2f",
                            tradeType, reportedQuantity, reportedPrice, reportedTotal));
                } else {
                    mainView.appendToInfoArea(String.format("快捷交易委託已送出：%s %d 股 @ %.2f",
                            tradeType, reportedQuantity, reportedPrice));
                }

                logger.info(String.format("快捷交易已處理：%s - %s %d 股",
                        config.getName(), tradeType, reportedQuantity), "QUICK_TRADE");
            } else {
                mainView.showErrorMessage("快捷交易執行失敗", "錯誤");
            }

        } catch (Exception e) {
            logger.error("執行快捷交易時發生錯誤：" + e.getMessage(), "QUICK_TRADE");
            mainView.showErrorMessage("快捷交易失敗：" + e.getMessage(), "錯誤");
        }
    }

    @Override
    public void onConfigureQuickTrade() {
        JFrame parent = (mainView != null) ? mainView : controlView;
        StockMainAction.view.components.QuickTradeConfigDialog dialog =
                new StockMainAction.view.components.QuickTradeConfigDialog(parent, quickTradeManager);
        dialog.setVisible(true);
        // 對話框關閉後，重新將最新配置載入面板
        quickTradePanel.loadQuickTradeConfigs(quickTradeManager.getAllConfigs());
        logger.info("快捷交易配置已更新", "QUICK_TRADE");
    }

    @Override
    public void onPreviewQuickTrade(QuickTradeConfig config) {
        // 預覽功能已經在 QuickTradePanel 內部實現
        logger.info("預覽快捷交易：" + config.getName(), "QUICK_TRADE");
    }

    @Override
    public void onPumpPrice(int totalQty, int slices, boolean useMainForce,
            boolean enableLiquidity, int depthLevels, double depthSpanPct,
            boolean enableCounterWallSelfTrade, boolean useOtherTraderFooting) {
        runMarketIntervention(true, totalQty, slices, useMainForce, enableLiquidity, depthLevels, depthSpanPct,
                enableCounterWallSelfTrade, useOtherTraderFooting);
    }

    @Override
    public void onDumpPrice(int totalQty, int slices, boolean useMainForce,
            boolean enableLiquidity, int depthLevels, double depthSpanPct,
            boolean enableCounterWallSelfTrade, boolean useOtherTraderFooting) {
        runMarketIntervention(false, totalQty, slices, useMainForce, enableLiquidity, depthLevels, depthSpanPct,
                enableCounterWallSelfTrade, useOtherTraderFooting);
    }

    private void runMarketIntervention(boolean pump, int totalQty, int slices, boolean useMainForce,
            boolean enableLiquidity, int depthLevels, double depthSpanPct, boolean enableCounterWallSelfTrade,
            boolean useOtherTraderFooting) {
        try {
            MarketInterventionService.Request request = new MarketInterventionService.Request(
                    pump, totalQty, slices, useMainForce, enableLiquidity, depthLevels,
                    depthSpanPct, enableCounterWallSelfTrade, useOtherTraderFooting);
            interventionService.execute(request).whenComplete((result, failure) ->
                    SwingUtilities.invokeLater(() -> {
                        if (failure != null) {
                            Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                            mainView.showErrorMessage("介入失敗：" + cause.getMessage(), "錯誤");
                            return;
                        }
                        String who = result.usedMainForce() ? "主力" : "個人戶";
                        String action = pump ? "拉抬(分批市價買)" : "出貨/打壓(分批市價賣)";
                        mainView.appendToInfoArea(String.format(
                                "【市場介入】%s %s：總量=%d，分批=%d，同側牆=%b(檔=%d,跨度=%.2f%%)，進階(對手牆+自成交)=%b，另一交易者墊腳=%b，嘗試執行=%d",
                                who, action, totalQty, request.slices(), enableLiquidity,
                                request.depthLevels(), request.depthSpanRatio() * 100.0,
                                enableCounterWallSelfTrade, useOtherTraderFooting,
                                result.attemptedQuantity()));
                    }));
        } catch (Exception e) {
            mainView.showErrorMessage("介入失敗：" + e.getMessage(), "錯誤");
        }
    }

    /**
     * 更新快捷交易面板的狀態
     */
    private void updateQuickTradePanelStatus() {
        if (quickTradePanel != null) {
            var account = currentPlayerAccountSnapshot().account();
            double currentPrice = model.getStock().getPrice();

            quickTradePanel.updateCurrentPrice(currentPrice);
            quickTradePanel.updateAvailableFunds(account.availableCashCents() / 100.0);
            quickTradePanel.updateCurrentHoldings(account.availableStocks());
        }
    }

    private PlayerAccountSnapshot currentPlayerAccountSnapshot() {
        return sessionRuntime.readCurrentPlayerAccount();
    }

    private PlayerAccountFacts currentPlayerAccountFacts() {
        PlayerAccountSnapshot snapshot = currentPlayerAccountSnapshot();
        return new PlayerAccountFacts(snapshot.account(), snapshot.averageCostPrice());
    }

    /**
     * 重置快捷交易功能
     */
    public void resetQuickTradePanel() {
        if (quickTradePanel != null) {
            quickTradePanel.reset();
            quickTradePanel.loadQuickTradeConfigs(quickTradeManager.getAllConfigs());
        }
    }
}
