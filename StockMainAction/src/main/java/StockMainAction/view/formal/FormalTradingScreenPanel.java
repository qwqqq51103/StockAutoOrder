package StockMainAction.view.formal;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.application.research.PlayerResearchDiscardToken;
import StockMainAction.view.ui.UiTableSupport;
import StockMainAction.view.ui.UiThread;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.CandlestickRenderer;
import org.jfree.chart.renderer.xy.XYBarRenderer;
import org.jfree.data.xy.DefaultOHLCDataset;
import org.jfree.data.xy.OHLCDataItem;
import org.jfree.data.xy.XYBarDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

/**
 * Phase 3A formal trading screen.  The panel renders only a detached query
 * snapshot and sends only scalar commands to the gateway.
 */
public final class FormalTradingScreenPanel extends JPanel implements AutoCloseable {
    private static final int MAX_VISIBLE_CANDLES = 240;
    private final FormalTradingQueryFacade queryFacade;
    private final FormalTradingCommandGateway commandGateway;
    private final ExecutorService background = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "formal-trading-ui-worker");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean refreshQueued = new AtomicBoolean();
    private final AtomicLong bindingEpoch = new AtomicLong();
    private volatile boolean closed;
    private volatile FormalTradingViewSnapshot latestSnapshot;

    private final JLabel generationLabel = new JLabel("session --");
    private final JLabel tickLabel = new JLabel("tick --");
    private final JLabel symbolLabel = new JLabel("股票 --");
    private final JLabel priceLabel = new JLabel("價格 --");
    private final JLabel changeLabel = new JLabel("漲跌 --");
    private final JLabel marketLabel = new JLabel("市場資料載入中…");
    private final JLabel playerSummaryLabel = new JLabel("玩家資料載入中…");
    private final JLabel accountLabel = new JLabel("帳戶資料載入中…");
    private final JLabel marketInfoLabel = new JLabel("市場指標載入中…");
    private final JLabel statusLabel = new JLabel("等待 session projection…");
    private final JTextField quantityField = new JTextField("1", 7);
    private final JTextField priceField = new JTextField("", 7);
    private final JLabel estimateLabel = new JLabel("估算金額：--");
    private final JComboBox<String> sideBox = new JComboBox<>(new String[] {"買入", "賣出"});
    private final JComboBox<String> typeBox = new JComboBox<>(new String[] {"市價", "限價"});
    private final JTextField saveSlotField = new JTextField("slot-1", 10);
    private final JButton submitButton = new JButton("送出委託");
    private final JButton cancelButton = new JButton("取消選取委託");
    private final JButton saveButton = new JButton("儲存");
    private final JButton loadButton = new JButton("載入");

    private final DefaultTableModel buyBookModel = tableModel("價格", "數量", "筆數");
    private final DefaultTableModel sellBookModel = tableModel("價格", "數量", "筆數");
    private final DefaultTableModel workingOrderModel = tableModel(
            "訂單編號", "方向", "類型", "委託價", "原始", "已成交", "剩餘", "狀態", "Tick");
    private final DefaultTableModel tradeModel = tableModel(
            "Tick", "方向", "成交價", "數量", "成交金額", "對手方");
    private final DefaultTableModel participantModel = tableModel(
            "識別", "名稱", "類別", "公開描述");
    private final JTable buyBookTable = new JTable(buyBookModel);
    private final JTable sellBookTable = new JTable(sellBookModel);
    private final JTable workingOrderTable = new JTable(workingOrderModel);
    private final JTable tradeTable = new JTable(tradeModel);
    private final JTable participantTable = new JTable(participantModel);
    private final JTextArea eventArea = new JTextArea();
    private final JFreeChart priceChart;
    private XYPlot candlePlot;
    private XYPlot volumePlot;

    public FormalTradingScreenPanel(FormalTradingQueryFacade queryFacade,
            FormalTradingCommandGateway commandGateway) {
        this.queryFacade = Objects.requireNonNull(queryFacade, "queryFacade");
        this.commandGateway = Objects.requireNonNull(commandGateway, "commandGateway");
        this.priceChart = createPriceChart();
        buildUi();
        requestRefresh();
    }

    private void buildUi() {
        setLayout(new BorderLayout(8, 8));
        setName("formal-trading-screen");
        setMinimumSize(new Dimension(UiTokens.FORMAL_MIN_WIDTH, UiTokens.FORMAL_MIN_HEIGHT));
        setBorder(BorderFactory.createEmptyBorder(
                UiTokens.SPACE_2, UiTokens.SPACE_2, UiTokens.SPACE_2, UiTokens.SPACE_2));
        add(createHeader(), BorderLayout.NORTH);

        ChartPanel chartPanel = new ChartPanel(priceChart);
        chartPanel.setName("formal-price-chart");
        chartPanel.setPreferredSize(new Dimension(620, 360));
        chartPanel.setMouseWheelEnabled(true);
        chartPanel.setBorder(BorderFactory.createTitledBorder("價格與成交量"));

        JPanel rightSidebar = new JPanel(new BorderLayout(6, 6));
        rightSidebar.add(createOrderBookPanel(), BorderLayout.NORTH);
        rightSidebar.add(createCommandPanel(), BorderLayout.CENTER);
        rightSidebar.setPreferredSize(new Dimension(320, 0));
        rightSidebar.setMinimumSize(new Dimension(300, 360));

        JSplitPane top = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                chartPanel, rightSidebar);
        top.setResizeWeight(0.70);
        top.setDividerSize(7);

        JTabbedPane details = new JTabbedPane();
        details.setName("formal-detail-tabs");
        details.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        details.addTab("帳戶／持倉", createAccountPanel());
        details.addTab("我的委託", createWorkingOrdersPanel());
        details.addTab("我的成交", new JScrollPane(tradeTable));
        details.addTab("市場資訊", createMarketInfoPanel());
        details.addTab("市場參與者", new JScrollPane(participantTable));

        JSplitPane body = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, details);
        body.setResizeWeight(0.66);
        body.setDividerSize(7);
        add(body, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
        configureTables();
        updateCommandEnabledState(false);
    }

    private JFreeChart createPriceChart() {
        NumberAxis domainAxis = new NumberAxis("K線序號");
        domainAxis.setAutoRangeIncludesZero(false);

        NumberAxis priceAxis = new NumberAxis("價格");
        priceAxis.setAutoRangeIncludesZero(false);
        CandlestickRenderer candleRenderer = new CandlestickRenderer();
        // DefaultOHLCDataset implements OHLCDataset, not IntervalXYDataset;
        // the average-data width mode keeps the renderer compatible with the
        // detached authoritative projection without introducing another truth.
        candleRenderer.setAutoWidthMethod(CandlestickRenderer.WIDTHMETHOD_AVERAGE);
        candleRenderer.setUpPaint(UiTokens.MARKET_UP);
        candleRenderer.setDownPaint(UiTokens.MARKET_DOWN);
        candleRenderer.setUseOutlinePaint(false);
        candleRenderer.setDrawVolume(false);
        candlePlot = new XYPlot(
                new DefaultOHLCDataset("OHLC", new OHLCDataItem[0]),
                null, priceAxis, candleRenderer);
        candlePlot.setDomainGridlinesVisible(false);

        NumberAxis volumeAxis = new NumberAxis("成交量");
        volumeAxis.setAutoRangeIncludesZero(true);
        XYBarRenderer volumeRenderer = new XYBarRenderer();
        volumeRenderer.setShadowVisible(false);
        volumeRenderer.setDrawBarOutline(false);
        volumeRenderer.setSeriesPaint(0, UiTokens.INFO);
        XYSeriesCollection emptyVolume = new XYSeriesCollection(new XYSeries("成交量"));
        volumePlot = new XYPlot(
                new XYBarDataset(emptyVolume, 0.8),
                null, volumeAxis, volumeRenderer);
        volumePlot.setDomainGridlinesVisible(false);

        CombinedDomainXYPlot combined = new CombinedDomainXYPlot(domainAxis);
        combined.setGap(6.0);
        combined.add(candlePlot, 4);
        combined.add(volumePlot, 1);
        return new JFreeChart("公開價格走勢（OHLC）", JFreeChart.DEFAULT_TITLE_FONT,
                combined, false);
    }

    private JPanel createHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 4));
        JPanel identity = new JPanel(new BorderLayout(8, 2));
        JPanel title = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        symbolLabel.setFont(UiTokens.SECTION_FONT.deriveFont(18f));
        priceLabel.setFont(UiTokens.MARKET_VALUE_FONT);
        symbolLabel.setForeground(UiTokens.currentPalette().text());
        title.add(symbolLabel);
        title.add(priceLabel);
        title.add(changeLabel);
        identity.add(title, BorderLayout.NORTH);
        identity.add(marketLabel, BorderLayout.CENTER);
        identity.setBorder(BorderFactory.createTitledBorder("市場"));
        header.add(identity, BorderLayout.CENTER);

        JPanel player = new JPanel(new BorderLayout());
        playerSummaryLabel.setFont(UiTokens.BODY_FONT);
        player.add(playerSummaryLabel, BorderLayout.CENTER);
        player.setBorder(BorderFactory.createTitledBorder("玩家"));
        player.setPreferredSize(new Dimension(360, 70));
        header.add(player, BorderLayout.EAST);

        JPanel session = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        session.add(generationLabel);
        session.add(tickLabel);
        header.add(session, BorderLayout.SOUTH);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTokens.currentPalette().border()),
                BorderFactory.createEmptyBorder(
                        UiTokens.SPACE_2, UiTokens.SPACE_2, UiTokens.SPACE_2, UiTokens.SPACE_2)));
        return header;
    }

    private JPanel createOrderBookPanel() {
        JPanel panel = new JPanel(new GridLayout(2, 1, 4, 4));
        panel.setName("formal-order-book");
        buyBookTable.setPreferredScrollableViewportSize(new Dimension(250, 120));
        sellBookTable.setPreferredScrollableViewportSize(new Dimension(250, 120));
        panel.add(titledTable("五檔買盤", buyBookTable));
        panel.add(titledTable("五檔賣盤", sellBookTable));
        return panel;
    }

    private JPanel createCommandPanel() {
        JPanel root = new JPanel(new BorderLayout(6, 6));
        root.setName("formal-order-entry");
        root.setBorder(BorderFactory.createTitledBorder("交易命令"));
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.WEST;
        addFormRow(form, c, 0, "方向", sideBox);
        addFormRow(form, c, 1, "類型", typeBox);
        addFormRow(form, c, 2, "股數", quantityField);
        addFormRow(form, c, 3, "價格", priceField);
        addFormRow(form, c, 4, "估算", estimateLabel);
        sideBox.setName("order-side");
        typeBox.setName("order-type");
        quantityField.setName("order-quantity");
        priceField.setName("order-price");
        submitButton.setName("submit-order");
        saveButton.setName("save-session");
        loadButton.setName("load-session");
        estimateLabel.setForeground(UiTokens.INFO);
        priceField.setToolTipText("限價模式才可輸入；市價模式使用當前對手價估算");
        typeBox.addActionListener(event -> {
            priceField.setEnabled(typeBox.getSelectedIndex() == 1);
            updateSubmitLabel();
            refreshOrderEstimate();
        });
        sideBox.addActionListener(event -> {
            updateSubmitLabel();
            refreshOrderEstimate();
        });
        quantityField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { refreshOrderEstimate(); }
            @Override public void removeUpdate(DocumentEvent event) { refreshOrderEstimate(); }
            @Override public void changedUpdate(DocumentEvent event) { refreshOrderEstimate(); }
        });
        priceField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { refreshOrderEstimate(); }
            @Override public void removeUpdate(DocumentEvent event) { refreshOrderEstimate(); }
            @Override public void changedUpdate(DocumentEvent event) { refreshOrderEstimate(); }
        });
        priceField.setEnabled(false);
        updateSubmitLabel();
        submitButton.addActionListener(event -> submitOrder());
        cancelButton.addActionListener(event -> cancelSelectedOrder());

        JPanel buttons = new JPanel(new GridLayout(0, 1, 4, 4));
        buttons.add(submitButton);
        JPanel save = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        save.setBorder(BorderFactory.createTitledBorder("Session 儲存／載入"));
        save.add(new JLabel("存檔槽位"));
        save.add(saveSlotField);
        saveButton.addActionListener(event -> saveSession());
        loadButton.addActionListener(event -> loadSession());
        save.add(saveButton);
        save.add(loadButton);

        root.add(form, BorderLayout.NORTH);
        root.add(buttons, BorderLayout.CENTER);
        root.add(save, BorderLayout.SOUTH);
        return root;
    }

    private JPanel createAccountPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        accountLabel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        panel.add(accountLabel, BorderLayout.NORTH);
        JLabel boundary = new JLabel("<html>帳戶、持倉與估值由同一 session projection 提供；正式 UI 不持有 UserAccount。"
                + "<br>未實現損益為畫面層依現價與平均成本計算的估算值。</html>");
        boundary.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        panel.add(boundary, BorderLayout.CENTER);
        return panel;
    }

    private JPanel createWorkingOrdersPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(new JScrollPane(workingOrderTable), BorderLayout.CENTER);
        workingOrderTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                cancelButton.setEnabled(!closed && latestSnapshot != null
                        && hasCancelableSelection());
            }
        });
        panel.add(cancelButton, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createMarketInfoPanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        marketInfoLabel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        eventArea.setEditable(false);
        eventArea.setLineWrap(true);
        eventArea.setWrapStyleWord(true);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                titledLabel("市場指標", marketInfoLabel),
                titledText("公開事件", eventArea));
        split.setResizeWeight(0.6);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private static void addFormRow(JPanel panel, GridBagConstraints c, int row,
            String label, java.awt.Component input) {
        c.gridx = 0;
        c.gridy = row;
        panel.add(new JLabel(label), c);
        c.gridx = 1;
        panel.add(input, c);
    }

    private static JPanel titledTable(String title, JTable table) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private static JPanel titledLabel(String title, JLabel label) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(label, BorderLayout.CENTER);
        return panel;
    }

    private static JPanel titledText(String title, JTextArea textArea) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(new JScrollPane(textArea), BorderLayout.CENTER);
        return panel;
    }

    private void configureTables() {
        configureTable(buyBookTable, 0, 1, 2);
        configureTable(sellBookTable, 0, 1, 2);
        configureTable(workingOrderTable, 3, 4, 5, 6, 8);
        configureTable(tradeTable, 0, 2, 3, 4);
        configureTable(participantTable);
    }

    private static void configureTable(JTable table, int... numericColumns) {
        UiTableSupport.configure(table, numericColumns);
    }

    private static DefaultTableModel tableModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    public void requestRefresh() {
        if (closed || !refreshQueued.compareAndSet(false, true)) return;
        long requestEpoch = bindingEpoch.get();
        try {
            background.execute(() -> {
            FormalTradingViewSnapshot snapshot = null;
            RuntimeException failure = null;
            try {
                snapshot = queryFacade.snapshot();
            } catch (RuntimeException exception) {
                failure = exception;
            }
            FormalTradingViewSnapshot captured = snapshot;
            RuntimeException capturedFailure = failure;
            SwingUtilities.invokeLater(() -> {
                boolean rerun = requestEpoch != bindingEpoch.get();
                refreshQueued.set(false);
                if (closed) return;
                if (capturedFailure != null) {
                    statusLabel.setText("正式 UI projection 失敗：" + safeMessage(capturedFailure));
                } else if (requestEpoch == bindingEpoch.get() && captured != null) {
                    latestSnapshot = captured;
                    applySnapshot(captured);
                }
                if (rerun) requestRefresh();
            });
            });
        } catch (RejectedExecutionException ignored) {
            refreshQueued.set(false);
        }
    }

    private void applySnapshot(FormalTradingViewSnapshot snapshot) {
        var session = snapshot.session();
        var market = snapshot.market();
        var account = snapshot.account();
        generationLabel.setText("generation " + session.generation());
        tickLabel.setText("tick " + session.tick());
        symbolLabel.setText(session.symbol());
        priceLabel.setText(FormalTradingUiFormatter.price(market.price()));
        changeLabel.setText(FormalTradingUiFormatter.signedPrice(market.priceChange())
                + " (" + FormalTradingUiFormatter.percent(market.priceChangePercent()) + ")");
        changeLabel.setForeground(market.priceChange() > 0 ? UiTokens.MARKET_UP
                : market.priceChange() < 0 ? UiTokens.MARKET_DOWN : UiTokens.MARKET_NEUTRAL);
        double spread = market.bestBid() > 0 && market.bestAsk() > 0
                ? market.bestAsk() - market.bestBid() : Double.NaN;
        marketLabel.setText("成交量 " + FormalTradingUiFormatter.volume(market.totalVolume())
                + "｜買一 " + FormalTradingUiFormatter.price(market.bestBid())
                + "｜賣一 " + FormalTradingUiFormatter.price(market.bestAsk())
                + "｜價差 " + FormalTradingUiFormatter.optional(spread));
        playerSummaryLabel.setText("<html>總資產 " + FormalTradingUiFormatter.money(account.portfolioValue())
                + "<br>可用現金 " + FormalTradingUiFormatter.money(account.availableCash())
                + "｜持股 " + FormalTradingUiFormatter.shares(account.totalShares()) + "</html>");
        double unrealized = account.totalShares() > 0 && account.averageCostPrice() > 0
                ? (market.price() - account.averageCostPrice()) * account.totalShares() : 0.0;
        accountLabel.setText("<html><b>帳戶</b>　可用現金 "
                + FormalTradingUiFormatter.money(account.availableCash()) + "　凍結現金 "
                + FormalTradingUiFormatter.money(account.frozenCash()) + "　總現金 "
                + FormalTradingUiFormatter.money(account.totalCash()) + "<br><b>持倉</b>　可用 "
                + FormalTradingUiFormatter.shares(account.availableShares()) + "　凍結 "
                + FormalTradingUiFormatter.shares(account.frozenShares()) + "　合計 "
                + FormalTradingUiFormatter.shares(account.totalShares()) + "<br><b>估值</b>　市值 "
                + FormalTradingUiFormatter.money(account.portfolioValue()) + "　平均成本 "
                + FormalTradingUiFormatter.price(account.averageCostPrice()) + "　未實現損益 "
                + FormalTradingUiFormatter.signedMoney(unrealized) + "</html>");
        marketInfoLabel.setText("<html>成交量：" + FormalTradingUiFormatter.volume(market.totalVolume())
                + "　最後成交量：" + FormalTradingUiFormatter.volume(market.lastTradeVolume())
                + "<br>SMA：" + FormalTradingUiFormatter.optional(market.sma())
                + "　WAP：" + FormalTradingUiFormatter.optional(market.weightedAveragePrice())
                + "　RSI：" + FormalTradingUiFormatter.optional(market.rsi())
                + "<br>波動率：" + FormalTradingUiFormatter.optional(market.volatility())
                + "　近期趨勢：" + FormalTradingUiFormatter.signedPrice(market.recentTrend())
                + "　買一／賣一價差：" + FormalTradingUiFormatter.optional(spread) + "</html>");
        applyBook(buyBookModel, snapshot.buyLevels());
        applyBook(sellBookModel, snapshot.sellLevels());
        applyWorkingOrders(snapshot.workingOrders());
        applyTrades(snapshot.playerTrades());
        applyParticipants(snapshot.participants());
        applyEvents(snapshot.publicEvents());
        applyCandles(snapshot.candles());
        refreshOrderEstimate();
        statusLabel.setText("projection generation " + session.generation()
                + "／tick " + session.tick() + " 已更新");
        updateCommandEnabledState(true);
    }

    private void applyBook(DefaultTableModel model, List<FormalTradingViewSnapshot.OrderLevel> levels) {
        model.setRowCount(0);
        if (levels.isEmpty()) {
            model.addRow(new Object[] {"目前無可見掛單", "", ""});
            return;
        }
        for (var level : levels) model.addRow(new Object[] {
                FormalTradingUiFormatter.price(level.price()),
                FormalTradingUiFormatter.volume(level.volume()), level.orderCount()});
    }

    private void applyWorkingOrders(List<FormalTradingViewSnapshot.WorkingOrder> orders) {
        workingOrderModel.setRowCount(0);
        if (orders.isEmpty()) {
            workingOrderModel.addRow(new Object[] {"目前沒有活動委託", "", "", "", "", "", "", "", ""});
            return;
        }
        for (var order : orders) workingOrderModel.addRow(new Object[] {
                order.orderId(), FormalTradingUiFormatter.side(order.side()),
                FormalTradingUiFormatter.orderType(order.orderType()),
                FormalTradingUiFormatter.price(order.price()),
                FormalTradingUiFormatter.volume(order.originalVolume()),
                FormalTradingUiFormatter.volume(order.originalVolume() - order.remainingVolume()),
                FormalTradingUiFormatter.volume(order.remainingVolume()),
                FormalTradingUiFormatter.orderStatus(order.status()), order.placementTick()});
    }

    private void applyTrades(List<FormalTradingViewSnapshot.TradeView> trades) {
        tradeModel.setRowCount(0);
        if (trades.isEmpty()) {
            tradeModel.addRow(new Object[] {"目前沒有成交紀錄", "", "", "", "", ""});
            return;
        }
        for (var trade : trades) tradeModel.addRow(new Object[] {
                trade.simulationTick() < 0 ? "-" : trade.simulationTick(),
                FormalTradingUiFormatter.side(trade.playerSide()),
                FormalTradingUiFormatter.price(trade.price()),
                FormalTradingUiFormatter.volume(trade.volume()),
                FormalTradingUiFormatter.money(trade.price() * trade.volume()),
                trade.counterparty()});
    }

    private void applyParticipants(List<FormalTradingViewSnapshot.ParticipantView> participants) {
        participantModel.setRowCount(0);
        if (participants.isEmpty()) {
            participantModel.addRow(new Object[] {"目前沒有公開參與者資料", "", "", ""});
            return;
        }
        for (var participant : participants) participantModel.addRow(new Object[] {
                participant.participantId(), participant.displayName(), participant.category(),
                participant.publicDescription()});
    }

    private void applyEvents(List<FormalTradingViewSnapshot.PublicEvent> events) {
        if (events.isEmpty()) {
            eventArea.setText("目前沒有公開事件。");
            eventArea.setCaretPosition(0);
            return;
        }
        StringBuilder text = new StringBuilder();
        for (var event : events) {
            if (text.length() > 0) text.append('\n');
            text.append(event.active() ? "[作用中] " : "[紀錄] ")
                    .append(event.title()).append("｜").append(event.description());
        }
        eventArea.setText(text.toString());
        eventArea.setCaretPosition(0);
    }

    private void applyCandles(List<FormalTradingViewSnapshot.CandleView> candles) {
        int start = Math.max(0, candles.size() - MAX_VISIBLE_CANDLES);
        OHLCDataItem[] items = new OHLCDataItem[candles.size() - start];
        XYSeries volume = new XYSeries("成交量");
        for (int index = start; index < candles.size(); index++) {
            var candle = candles.get(index);
            Date x = new Date(candle.bucket());
            items[index - start] = new OHLCDataItem(x, candle.open(), candle.high(), candle.low(),
                    candle.close(), candle.volume());
            volume.add(candle.bucket(), candle.volume());
        }
        DefaultOHLCDataset ohlc = new DefaultOHLCDataset("OHLC", items);
        ohlc.sortDataByDate();
        candlePlot.setDataset(ohlc);
        volumePlot.setDataset(new XYBarDataset(new XYSeriesCollection(volume), 0.8));
    }

    private void refreshOrderEstimate() {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) {
            estimateLabel.setText("估算金額：--");
            return;
        }
        int quantity;
        try {
            quantity = Integer.parseInt(quantityField.getText().strip());
        } catch (NumberFormatException exception) {
            estimateLabel.setText("估算金額：請輸入有效股數");
            return;
        }
        if (quantity <= 0) {
            estimateLabel.setText("估算金額：請輸入大於 0 的股數");
            return;
        }
        boolean limit = typeBox.getSelectedIndex() == 1;
        double referencePrice;
        String prefix;
        if (limit) {
            try {
                referencePrice = Double.parseDouble(priceField.getText().strip());
            } catch (NumberFormatException exception) {
                estimateLabel.setText("估算金額：請輸入限價");
                return;
            }
            prefix = "限價估算";
        } else {
            boolean buy = sideBox.getSelectedIndex() == 0;
            referencePrice = buy ? snapshot.market().bestAsk() : snapshot.market().bestBid();
            prefix = "市價估算";
            if (!Double.isFinite(referencePrice) || referencePrice <= 0) {
                estimateLabel.setText("市價估算：目前沒有可參考的對手價");
                return;
            }
        }
        if (!Double.isFinite(referencePrice) || referencePrice <= 0) {
            estimateLabel.setText("估算金額：請輸入有效價格");
            return;
        }
        estimateLabel.setText(prefix + "："
                + FormalTradingUiFormatter.orderEstimate(referencePrice, quantity, limit));
    }

    private void updateSubmitLabel() {
        submitButton.setText(sideBox.getSelectedIndex() == 0 ? "送出買進委託" : "送出賣出委託");
        submitButton.setToolTipText(typeBox.getSelectedIndex() == 0
                ? "依目前對手價估算，實際成交價以撮合結果為準"
                : "以指定限價送出委託");
    }

    private void submitOrder() {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) return;
        int quantity;
        double price = 0.0;
        try {
            quantity = Integer.parseInt(quantityField.getText().strip());
            if (typeBox.getSelectedIndex() == 1) price = Double.parseDouble(priceField.getText().strip());
        } catch (NumberFormatException exception) {
            showMessage("請輸入有效的股數／價格", JOptionPane.WARNING_MESSAGE);
            return;
        }
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        boolean buy = sideBox.getSelectedIndex() == 0;
        boolean limit = typeBox.getSelectedIndex() == 1;
        final double requestedPrice = price;
        runCommand("委託處理中…", () -> limit
                ? (buy ? commandGateway.limitBuy(generation, quantity, requestedPrice)
                       : commandGateway.limitSell(generation, quantity, requestedPrice))
                : (buy ? commandGateway.marketBuy(generation, quantity)
                       : commandGateway.marketSell(generation, quantity)));
    }

    private void cancelSelectedOrder() {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        int selected = workingOrderTable.getSelectedRow();
        if (snapshot == null || selected < 0) return;
        int row = workingOrderTable.convertRowIndexToModel(selected);
        String orderId = String.valueOf(workingOrderModel.getValueAt(row, 0));
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        runCommand("取消委託中…", () -> commandGateway.cancel(generation, orderId));
    }

    private void saveSession() {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) return;
        String slot = saveSlotField.getText().strip();
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        runCommand("儲存中…", () -> commandGateway.save(generation, slot));
    }

    private void loadSession() {
        FormalTradingViewSnapshot snapshot = latestSnapshot;
        if (snapshot == null) return;
        String slot = saveSlotField.getText().strip();
        SessionGeneration generation = new SessionGeneration(snapshot.generation());
        PlayerResearchDiscardToken token = queryFacade.researchDiscardToken();
        String warning = token.hasResearch()
                ? "目前場次研究不包含在存檔中，載入後會遺失。\n\n" : "";
        if (JOptionPane.showConfirmDialog(this,
                warning + "確定載入所選存檔嗎？目前遊戲將被替換。", "載入遊戲",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }
        runCommand("載入中…", () -> commandGateway.load(generation, slot, token));
    }

    private void runCommand(CommandSupplier command) {
        runCommand("處理中…", command);
    }

    private void runCommand(String pendingMessage, CommandSupplier command) {
        statusLabel.setText("[INFO] " + pendingMessage);
        updateCommandEnabledState(false);
        try {
            background.execute(() -> {
            FormalCommandResult<?> result;
            try {
                result = command.get();
            } catch (RuntimeException exception) {
                result = null;
            }
            FormalCommandResult<?> completed = result;
            SwingUtilities.invokeLater(() -> {
                if (closed) return;
                statusLabel.setText(completed == null
                        ? "[錯誤] 操作失敗，請稍後重試"
                        : FormalTradingUiFormatter.commandFeedback(completed));
                if (completed != null && (completed.status() == FormalCommandStatus.STALE_SESSION
                        || completed.status() == FormalCommandStatus.LOADED)) {
                    bindingEpoch.incrementAndGet();
                }
                requestRefresh();
                updateCommandEnabledState(true);
            });
            });
        } catch (RejectedExecutionException ignored) {
            // close() won the lifecycle race; no UI result may be published.
        }
    }

    private void updateCommandEnabledState(boolean enabled) {
        submitButton.setEnabled(enabled);
        cancelButton.setEnabled(enabled && hasCancelableSelection());
        saveButton.setEnabled(enabled);
        loadButton.setEnabled(enabled);
        sideBox.setEnabled(enabled);
        typeBox.setEnabled(enabled);
        quantityField.setEnabled(enabled);
        priceField.setEnabled(enabled && typeBox.getSelectedIndex() == 1);
        saveSlotField.setEnabled(enabled);
    }

    private boolean hasCancelableSelection() {
        if (latestSnapshot == null || workingOrderTable.getSelectedRow() < 0) return false;
        int selected = workingOrderTable.convertRowIndexToModel(workingOrderTable.getSelectedRow());
        if (selected < 0 || selected >= workingOrderModel.getRowCount()) return false;
        String orderId = String.valueOf(workingOrderModel.getValueAt(selected, 0));
        return latestSnapshot.workingOrders().stream()
                .anyMatch(order -> order.orderId().equals(orderId));
    }

    private void showMessage(String message, int type) {
        if (SwingUtilities.isEventDispatchThread()) {
            JOptionPane.showMessageDialog(this, message, "正式交易", type);
        } else {
            SwingUtilities.invokeLater(() -> showMessage(message, type));
        }
    }

    private static String safeMessage(RuntimeException exception) {
        return "市場資料暫時無法更新，請稍後重試";
    }

    /** Called by the controller after a session publish. */
    public void rebindAfterSessionPublish() {
        UiThread.runOnEdt(this::rebindAfterSessionPublishOnEdt);
    }

    private void rebindAfterSessionPublishOnEdt() {
        if (closed) return;
        bindingEpoch.incrementAndGet();
        latestSnapshot = null;
        generationLabel.setText("session --");
        tickLabel.setText("tick --");
        symbolLabel.setText("股票 --");
        priceLabel.setText("價格 --");
        changeLabel.setText("漲跌 --");
        marketLabel.setText("市場資料重新載入中…");
        playerSummaryLabel.setText("玩家資料重新載入中…");
        accountLabel.setText("帳戶資料重新載入中…");
        marketInfoLabel.setText("市場指標重新載入中…");
        workingOrderModel.setRowCount(0);
        tradeModel.setRowCount(0);
        participantModel.setRowCount(0);
        eventArea.setText("");
        candlePlot.setDataset(new DefaultOHLCDataset("OHLC", new OHLCDataItem[0]));
        volumePlot.setDataset(new XYBarDataset(
                new XYSeriesCollection(new XYSeries("成交量")), 0.8));
        updateCommandEnabledState(false);
        requestRefresh();
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            background.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface CommandSupplier { FormalCommandResult<?> get(); }
}
