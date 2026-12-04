package StockMainAction.devtools.uiqa;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.formal.FormalTradingWorkspaceView;
import StockMainAction.application.intelligence.PlayerPublicAttribution;
import StockMainAction.application.intelligence.PlayerPublicDirection;
import StockMainAction.application.intelligence.PlayerPublicTransitionHistoryView;
import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.application.intelligence.PlayerPublicTransitionRecord;
import StockMainAction.application.intelligence.PlayerPublicTransitionCursor;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidence;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalExplanationKey;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityEvidenceRef;
import StockMainAction.model.intelligence.activity.ParticipantActivityExplanationKey;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.model.intelligence.activity.ParticipantAttributionLevel;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.view.trading.TradingDesktopPanel;
import StockMainAction.view.ui.UiThemeBootstrap;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JPanel;

/**
 * Project-specific preview adapter for the formal trading desktop.
 *
 * <p>The fixture exposes detached, player-safe data through the existing
 * formal query facade and records commands through the preview gateway.  It
 * deliberately never starts the market scheduler and never creates a save
 * repository.</p>
 */
public final class TradingSwingUiPreviewProvider implements SwingUiPreviewProvider {
    private static final Dimension DEFAULT_SIZE = new Dimension(1_440, 900);

    @Override
    public String id() {
        return "trading-desktop-preview";
    }

    @Override
    public Dimension defaultSize() {
        return new Dimension(DEFAULT_SIZE);
    }

    @Override
    public Component createPreview() {
        UiThemeBootstrap.installDefault();
        TradingPreviewFixture fixture = new TradingPreviewFixture();
        try {
            FormalTradingQueryFacade query = FormalTradingQueryFacade.preview(fixture::workspace);
            FormalTradingCommandGateway commands = FormalTradingCommandGateway.preview(
                    fixture.runtime(), fixture::record);
            TradingDesktopPanel panel = new TradingDesktopPanel(
                    fixture.runtime(), query, commands, null);
            panel.enableSynchronousPreviewLayout();
            return new PreviewShell(fixture, panel);
        } catch (RuntimeException exception) {
            fixture.close();
            throw exception;
        }
    }

    /** Root returned to the generic launcher; close owns the full preview lifecycle. */
    public static final class PreviewShell extends JPanel implements AutoCloseable {
        private final TradingPreviewFixture fixture;
        private final TradingDesktopPanel panel;
        private final AtomicBoolean closed = new AtomicBoolean();

        private PreviewShell(TradingPreviewFixture fixture, TradingDesktopPanel panel) {
            this.fixture = fixture;
            this.panel = panel;
            setName("trading-desktop-preview-shell");
            setLayout(new BorderLayout());
            setMinimumSize(new Dimension(UiTokens.FORMAL_MIN_WIDTH, UiTokens.FORMAL_MIN_HEIGHT));
            setPreferredSize(DEFAULT_SIZE);
            add(panel, BorderLayout.CENTER);
        }

        public TradingDesktopPanel tradingPanel() {
            return panel;
        }

        public GameSessionRuntime runtime() {
            return fixture.runtime();
        }

        public List<FormalTradingCommandGateway.PreviewAction> previewActions() {
            return fixture.previewActions();
        }

        void recordPreviewAction(FormalTradingCommandGateway.PreviewAction action) {
            fixture.record(action);
        }

        @Override
        public void doLayout() {
            super.doLayout();
            // Keep the child panel's preview-only post-layout seam active even
            // when a caller lays out this shell directly.
            panel.doLayout();
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) return;
            try {
                panel.close();
            } finally {
                fixture.close();
            }
        }
    }

    private static final class TradingPreviewFixture implements AutoCloseable {
        private static final Clock CLOCK = Clock.fixed(
                Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);
        private final GameSessionRuntime runtime;
        private final FormalTradingWorkspaceView workspace;
        private final List<FormalTradingCommandGateway.PreviewAction> actions =
                new CopyOnWriteArrayList<>();
        private final AtomicBoolean closed = new AtomicBoolean();

        private TradingPreviewFixture() {
            // The model is only a lifecycle/generation anchor.  No tick,
            // scheduler, persistence service, or production query is started.
            this.runtime = new GameSessionRuntime(new StockMarketModel(90210L, CLOCK));
            this.workspace = buildWorkspace();
        }

        private GameSessionRuntime runtime() {
            return runtime;
        }

        private FormalTradingWorkspaceView workspace() {
            return workspace;
        }

        private void record(FormalTradingCommandGateway.PreviewAction action) {
            actions.add(action);
        }

        private List<FormalTradingCommandGateway.PreviewAction> previewActions() {
            return List.copyOf(actions);
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) runtime.close();
        }

        private static FormalTradingWorkspaceView buildWorkspace() {
            final long tick = 84L;
            final long generation = 1L;
            final long clockMillis = CLOCK.millis();
            final String symbol = "TWA";
            final double price = 128.45;

            FormalTradingViewSnapshot trading = new FormalTradingViewSnapshot(
                    new FormalTradingViewSnapshot.SessionView(
                            generation, (int) tick, clockMillis, symbol),
                    new FormalTradingViewSnapshot.MarketSummary(
                            price, 126.80, 1.65, 1.30,
                            1_250_000, 3_600,
                            128.40, 7_500, 128.50, 5_100,
                            126.90, 127.85, 0.018, 62.4, 1.65),
                    new FormalTradingViewSnapshot.PlayerAccount(
                            245_000.00, 32_000.00, 277_000.00,
                            1_240, 260, 1_500,
                            469_675.00, 121.20),
                    orderBookBuyLevels(),
                    orderBookSellLevels(),
                    workingOrders(clockMillis),
                    trades(clockMillis),
                    candles(),
                    publicEvents(),
                    participants());

            List<MarketSignal> signals = marketSignals(tick);
            List<ParticipantActivitySignal> activities = activities(tick);
            PublicMarketIntelligenceView marketIntelligence = new PublicMarketIntelligenceView(
                    tick, symbol, signals, signals.subList(0, 3), List.of(), List.of(), 18);
            ParticipantActivityView participantActivity = new ParticipantActivityView(
                    tick, activities, activities.subList(0, 2), List.of(), List.of(), 12);
            PlayerPublicTransitionHistoryView history = new PlayerPublicTransitionHistoryView(
                    generation,
                    List.of(new PlayerPublicTransitionRecord(
                            generation, 1L, PlayerPublicTransitionLayer.L1_MARKET_SIGNAL,
                            "PRICE_TREND", PlayerPublicTransitionKind.ACTIVATED,
                            tick, 80L, null, PlayerPublicDirection.UP, SignalStrength.STRONG,
                            PlayerPublicAttribution.UNKNOWN,
                            List.of(new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                                    "recentTrend", "+1.65%")))),
                    new PlayerPublicTransitionCursor(generation, 1L),
                    true, 0L, tick);
            return new FormalTradingWorkspaceView(
                    trading, marketIntelligence, participantActivity, history);
        }

        private static List<FormalTradingViewSnapshot.OrderLevel> orderBookBuyLevels() {
            return List.of(
                    new FormalTradingViewSnapshot.OrderLevel(128.40, 7_500, 12),
                    new FormalTradingViewSnapshot.OrderLevel(128.30, 5_200, 9),
                    new FormalTradingViewSnapshot.OrderLevel(128.20, 4_100, 7),
                    new FormalTradingViewSnapshot.OrderLevel(128.10, 3_400, 6),
                    new FormalTradingViewSnapshot.OrderLevel(128.00, 2_900, 5));
        }

        private static List<FormalTradingViewSnapshot.OrderLevel> orderBookSellLevels() {
            return List.of(
                    new FormalTradingViewSnapshot.OrderLevel(128.50, 5_100, 8),
                    new FormalTradingViewSnapshot.OrderLevel(128.60, 4_600, 7),
                    new FormalTradingViewSnapshot.OrderLevel(128.70, 4_000, 6),
                    new FormalTradingViewSnapshot.OrderLevel(128.80, 3_600, 5),
                    new FormalTradingViewSnapshot.OrderLevel(128.90, 3_000, 4));
        }

        private static List<FormalTradingViewSnapshot.WorkingOrder> workingOrders(long timestamp) {
            return List.of(
                    new FormalTradingViewSnapshot.WorkingOrder(
                            "PV-1001", OrderSide.BUY, OrderType.LIMIT, OrderStatus.NEW,
                            128.30, 200, 200, 1L, timestamp, 82L),
                    new FormalTradingViewSnapshot.WorkingOrder(
                            "PV-1002", OrderSide.SELL, OrderType.LIMIT,
                            OrderStatus.PARTIALLY_FILLED,
                            129.20, 300, 120, 2L, timestamp - 2_000L, 81L),
                    // Synthetic preview-only row to exercise the terminal state renderer.
                    new FormalTradingViewSnapshot.WorkingOrder(
                            "PV-1003", OrderSide.BUY, OrderType.LIMIT, OrderStatus.CANCELLED,
                            127.80, 100, 40, 3L, timestamp - 5_000L, 78L));
        }

        private static List<FormalTradingViewSnapshot.TradeView> trades(long timestamp) {
            return List.of(
                    new FormalTradingViewSnapshot.TradeView(
                            "TR-PV-001", OrderSide.BUY, 127.95, 120,
                            timestamp - 9_000L, 80L, "公開流動性池"),
                    new FormalTradingViewSnapshot.TradeView(
                            "TR-PV-002", OrderSide.SELL, 128.20, 60,
                            timestamp - 4_000L, 83L, "匿名市場參與者"),
                    new FormalTradingViewSnapshot.TradeView(
                            "TR-PV-003", OrderSide.BUY, 128.40, 80,
                            timestamp - 1_500L, 84L, "公開流動性池"));
        }

        private static List<FormalTradingViewSnapshot.CandleView> candles() {
            List<FormalTradingViewSnapshot.CandleView> result = new ArrayList<>();
            for (int bucket = 0; bucket < 36; bucket++) {
                double open = 116.00 + bucket * 0.32;
                double close = open + (bucket % 5 == 0 ? -0.18 : 0.42);
                double high = Math.max(open, close) + 0.55;
                double low = Math.min(open, close) - 0.35;
                result.add(new FormalTradingViewSnapshot.CandleView(
                        bucket, open, high, low, close,
                        15_000L + bucket * 500L, bucket < 35));
            }
            return List.copyOf(result);
        }

        private static List<FormalTradingViewSnapshot.PublicEvent> publicEvents() {
            return List.of(
                    new FormalTradingViewSnapshot.PublicEvent(
                            "ACTIVE", "大型買盤吸收賣壓",
                            "買方在 128.40 附近持續承接可見賣單。", 84, 2, true),
                    new FormalTradingViewSnapshot.PublicEvent(
                            "HISTORY", "市場事件紀錄",
                            "成交量高於近期基準，買方主動成交占比上升。", 81, 1, false),
                    new FormalTradingViewSnapshot.PublicEvent(
                            "HISTORY", "市場事件紀錄",
                            "價差收窄，掛單簿可見深度恢復。", 78, 0, false));
        }

        private static List<FormalTradingViewSnapshot.ParticipantView> participants() {
            return List.of(
                    new FormalTradingViewSnapshot.ParticipantView(
                            "public-momentum", "動能觀察者", "公開行為類型",
                            "追隨價格與成交量同步變化的公開活動。"),
                    new FormalTradingViewSnapshot.ParticipantView(
                            "public-liquidity", "流動性提供者", "公開行為類型",
                            "在買賣兩側維持可見報價深度。"),
                    new FormalTradingViewSnapshot.ParticipantView(
                            "public-capital", "大型資金活動", "匿名公開訊號",
                            "可觀察到較大資金對公開市場壓力的影響。"));
        }

        private static List<MarketSignal> marketSignals(long tick) {
            return List.of(
                    signal(MarketSignalType.PRICE_TREND, MarketSignalBias.UP,
                            MarketSignalCondition.ELEVATED, SignalStrength.STRONG,
                            SignalExplanationKey.PRICE_RECENT_TREND, 1.65, 0.20, 24),
                    signal(MarketSignalType.VOLUME_SURGE, MarketSignalBias.BUY_PRESSURE,
                            MarketSignalCondition.ELEVATED, SignalStrength.STRONG,
                            SignalExplanationKey.VOLUME_RELATIVE_BASELINE, 1_250_000, 800_000, 30),
                    signal(MarketSignalType.ORDER_BOOK_IMBALANCE, MarketSignalBias.BUY_PRESSURE,
                            MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                            SignalExplanationKey.ORDER_BOOK_VISIBLE_DEPTH, 1.18, 1.00, 18),
                    signal(MarketSignalType.SPREAD_CONDITION, MarketSignalBias.NEUTRAL,
                            MarketSignalCondition.TIGHT, SignalStrength.MODERATE,
                            SignalExplanationKey.SPREAD_IN_TICKS, 0.10, 0.20, 18),
                    signal(MarketSignalType.VOLATILITY_CONDITION, MarketSignalBias.UP,
                            MarketSignalCondition.NORMAL, SignalStrength.WEAK,
                            SignalExplanationKey.VOLATILITY_RELATIVE_BASELINE, 0.018, 0.020, 30),
                    signal(MarketSignalType.LARGE_TRADE_ACTIVITY, MarketSignalBias.BUY_PRESSURE,
                            MarketSignalCondition.ELEVATED, SignalStrength.MODERATE,
                            SignalExplanationKey.LARGE_TRADE_RELATIVE_BASELINE, 3_600, 1_800, 12));
        }

        private static MarketSignal signal(
                MarketSignalType type,
                MarketSignalBias bias,
                MarketSignalCondition condition,
                SignalStrength strength,
                SignalExplanationKey explanation,
                double observed,
                double baseline,
                int samples) {
            return new MarketSignal(type, 84L, 84L, 84L, 114L,
                    SignalFreshness.CURRENT, bias, condition, strength,
                    SignalEvidenceQuality.HIGH, explanation,
                    new SignalEvidence(observed, baseline, samples));
        }

        private static List<ParticipantActivitySignal> activities(long tick) {
            return List.of(
                    activity(tick, ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY,
                            ParticipantActivityBias.BUY_SIDE,
                            ParticipantActivityExplanationKey.MOMENTUM_PRICE_VOLUME_FLOW),
                    activity(tick, ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY,
                            ParticipantActivityBias.TWO_SIDED,
                            ParticipantActivityExplanationKey.LIQUIDITY_PROVISION_TIGHT_BALANCED_BOOK),
                    activity(tick, ParticipantActivityType.LARGE_CAPITAL_ACTIVITY,
                            ParticipantActivityBias.BUY_SIDE,
                            ParticipantActivityExplanationKey.LARGE_CAPITAL_PUBLIC_PRESSURE));
        }

        private static ParticipantActivitySignal activity(
                long tick,
                ParticipantActivityType type,
                ParticipantActivityBias bias,
                ParticipantActivityExplanationKey explanation) {
            return new ParticipantActivitySignal(
                    type, bias, SignalStrength.STRONG, SignalEvidenceQuality.HIGH,
                    ParticipantAttributionLevel.UNKNOWN, tick - 4L, tick, tick + 30L,
                    SignalFreshness.CURRENT,
                    List.of(new ParticipantActivityEvidenceRef(
                            MarketSignalType.PRICE_TREND, tick,
                            MarketSignalBias.UP, MarketSignalCondition.ELEVATED,
                            SignalStrength.STRONG, SignalEvidenceQuality.HIGH)),
                    explanation);
        }
    }
}
