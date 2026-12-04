package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.intelligence.PlayerPublicTransitionCursor;
import StockMainAction.application.intelligence.PlayerPublicTransitionHistoryView;
import StockMainAction.application.research.PlayerResearchEvidenceOption;
import StockMainAction.application.research.PlayerResearchEvidenceView;
import StockMainAction.application.research.PlayerResearchHypothesisView;
import StockMainAction.application.research.PlayerResearchWorkspaceView;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTableSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.util.List;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.ListSelectionModel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.event.ChangeListener;
import javax.swing.table.DefaultTableModel;

/** Lower information workspace containing only public/player projections. */
public final class TradingDetailPanel extends JPanel {
    public interface Listener {
        void onCancel(String orderId);

        default void onCancelBatch(List<String> orderIds) {
            if (orderIds == null) return;
            for (String orderId : orderIds) onCancel(orderId);
        }

        default void onResearchCreate(String target, String thesis, String notes) { }
        default void onResearchUpdate(PlayerHypothesisId id, String target, String thesis,
                String notes, int confidence, PlayerHypothesisStatus status,
                String invalidationReason) { }
        default void onResearchDelete(PlayerHypothesisId id) { }
        default void onResearchAttach(PlayerHypothesisId id, PlayerResearchEvidenceOption source,
                PlayerEvidenceRole role, String note) { }
        default void onResearchRemove(PlayerHypothesisId id, PlayerResearchEvidenceView evidence) { }
        default void onResearchCarryToDecision(PlayerHypothesisId id) { }
    }

    private final PortfolioSummaryPanel portfolio;
    private final Listener listener;
    private final DefaultTableModel ordersModel = model(
            "方向", "類型", "委託價", "原始", "已成交", "剩餘", "狀態", "orderId");
    private final DefaultTableModel tradesModel = model(
            "方向", "成交價", "數量", "成交金額", "對手方");
    private final DefaultTableModel participantsModel = model(
            "名稱", "類別", "公開說明");
    private final JTable ordersTable = new JTable(ordersModel);
    private final JTable tradesTable = new JTable(tradesModel);
    private final JTable participantsTable = new JTable(participantsModel);
    private final JPanel ordersContent = new JPanel(new CardLayout());
    private final JPanel tradesContent = new JPanel(new CardLayout());
    private final JPanel participantsContent = new JPanel(new CardLayout());
    private final MarketIntelligencePanel intelligence = new MarketIntelligencePanel();
    private final PlayerResearchPanel playerResearch;
    private final PlayerResearchDecisionReferencePanel decisionReference =
            new PlayerResearchDecisionReferencePanel();
    private final JLabel ordersEmpty = emptyLabel("目前沒有未成交委託");
    private final JLabel tradesEmpty = emptyLabel("尚無成交紀錄");
    private final JLabel participantsEmpty = emptyLabel("目前沒有可顯示的市場參與者");
    private final JLabel intelligenceTabTitle = new JLabel("市場情報");
    private final JLabel intelligenceUnreadBadge = new JLabel();
    private final JLabel marketInfo = new JLabel("市場資訊載入中…");
    private final JTextArea events = new JTextArea();
    private final JButton selectAllButton = new JButton("全選可取消");
    private final JButton clearSelectionButton = new JButton("清除選取");
    private final JButton cancelButton = new JButton("取消選取委託");
    private final WorkingOrderSelectionModel orderSelection = new WorkingOrderSelectionModel();
    private final JTabbedPane tabs = new JTabbedPane();
    private boolean replacingOrders;
    private boolean busy;
    private TradingDesktopLayoutPolicy.Mode responsiveMode = TradingDesktopLayoutPolicy.Mode.FULL;

    public TradingDetailPanel(PortfolioSummaryPanel portfolio, Listener listener) {
        this.portfolio = Objects.requireNonNull(portfolio, "portfolio");
        this.listener = Objects.requireNonNull(listener, "listener");
        this.playerResearch = new PlayerResearchPanel(new PlayerResearchPanel.Listener() {
            @Override public void onCreate(String target, String thesis, String notes) {
                TradingDetailPanel.this.listener.onResearchCreate(target, thesis, notes);
            }
            @Override public void onUpdate(PlayerHypothesisId id, String target, String thesis,
                    String notes, int confidence, PlayerHypothesisStatus status,
                    String invalidationReason) {
                TradingDetailPanel.this.listener.onResearchUpdate(id, target, thesis, notes,
                        confidence, status, invalidationReason);
            }
            @Override public void onDelete(PlayerHypothesisId id) {
                TradingDetailPanel.this.listener.onResearchDelete(id);
            }
            @Override public void onAttachEvidence(PlayerHypothesisId id,
                    PlayerResearchEvidenceOption source, PlayerEvidenceRole role, String note) {
                TradingDetailPanel.this.listener.onResearchAttach(id, source, role, note);
            }
            @Override public void onRemoveEvidence(PlayerHypothesisId id,
                    PlayerResearchEvidenceView evidence) {
                TradingDetailPanel.this.listener.onResearchRemove(id, evidence);
            }
            @Override public void onCarryToDecision(PlayerHypothesisId id) {
                TradingDetailPanel.this.listener.onResearchCarryToDecision(id);
            }
        });
        setName("trading-details");
        setLayout(new BorderLayout());
        tabs.setName("trading-detail-tabs");
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.addTab("持倉", portfolio);
        tabs.addTab("委託", ordersTab());
        tabs.addTab("成交", tradesTab());
        tabs.addTab("市場情報", intelligence);
        tabs.setTabComponentAt(3, intelligenceTabHeader());
        tabs.addTab("市場資訊", marketTab());
        tabs.addTab("市場參與者", participantsTab());
        tabs.addTab("公開事件", new JScrollPane(events));
        tabs.addTab("我的假設", playerResearch);
        tabs.addTab("決策參考", decisionReference);
        tabs.addChangeListener(event -> {
            intelligence.cancelPendingRefreshAnchor();
            acknowledgeMarketIntelligenceIfSelected();
        });
        add(tabs, BorderLayout.CENTER);

        configureTables();
        events.setName("trading-public-events");
        events.setEditable(false);
        events.setLineWrap(true);
        events.setWrapStyleWord(true);
        selectAllButton.addActionListener(event -> selectAllCancellableOrders());
        clearSelectionButton.addActionListener(event -> clearOrderSelection());
        cancelButton.addActionListener(event -> cancelSelectedOrders());
        ordersTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        ordersTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !replacingOrders) syncSelectionFromTable();
        });
        hideInternalOrderIdColumn();
        applyPalette();
        clear();
    }

    public void setResponsiveMode(TradingDesktopLayoutPolicy.Mode mode) {
        TradingDesktopLayoutPolicy.Mode next = mode == null
                ? TradingDesktopLayoutPolicy.Mode.FULL : mode;
        if (responsiveMode == next) return;
        responsiveMode = next;
        portfolio.setResponsiveMode(responsiveMode);
        intelligence.setResponsiveMode(responsiveMode);
        int rowHeight = responsiveMode == TradingDesktopLayoutPolicy.Mode.FULL
                ? UiTokens.TABLE_ROW_HEIGHT : UiTokens.COMPACT_TABLE_ROW_HEIGHT;
        ordersTable.setRowHeight(rowHeight);
        tradesTable.setRowHeight(rowHeight);
        participantsTable.setRowHeight(rowHeight);
        revalidate();
        repaint();
    }

    public void addTabSelectionListener(ChangeListener listener) {
        tabs.addChangeListener(Objects.requireNonNull(listener, "listener"));
    }

    TradingDesktopLayoutPolicy.DetailPriority detailPriority() {
        int index = tabs.getSelectedIndex();
        if (index == 3) return TradingDesktopLayoutPolicy.DetailPriority.INTELLIGENCE;
        if (index == 1 || index == 2 || index == 5 || index == 6 || index == 7 || index == 8) {
            return TradingDesktopLayoutPolicy.DetailPriority.TABLE;
        }
        return TradingDesktopLayoutPolicy.DetailPriority.STANDARD;
    }

    TradingDesktopLayoutPolicy.Mode responsiveMode() {
        return responsiveMode;
    }

    int selectedTabIndex() {
        return tabs.getSelectedIndex();
    }

    String selectedTabTitle() {
        int index = tabs.getSelectedIndex();
        return index < 0 ? "NONE" : tabs.getTitleAt(index);
    }

    java.awt.Rectangle tabBounds() {
        return new java.awt.Rectangle(tabs.getBounds());
    }

    Rectangle selectedContentBounds() {
        Component selected = tabs.getSelectedComponent();
        return selected == null ? new Rectangle() : new Rectangle(selected.getBounds());
    }

    Rectangle intelligenceBounds() {
        return new Rectangle(intelligence.getBounds());
    }

    Dimension intelligenceMinimumSize() {
        return new Dimension(intelligence.getMinimumSize());
    }

    Dimension intelligencePreferredSize() {
        return new Dimension(intelligence.getPreferredSize());
    }

    javax.swing.JScrollPane intelligenceScrollPane() {
        return intelligence.scrollPane();
    }

    TradingDesktopLayoutTrace.ContentSnapshot layoutTraceContent() {
        return intelligence.layoutTraceContent();
    }

    void setLayoutTrace(TradingDesktopLayoutTrace trace) {
        intelligence.setLayoutTrace(trace);
    }

    void disposeLayoutTraceListeners() {
        intelligence.disposeTraceListeners();
    }

    void disposeMarketIntelligence() {
        intelligence.dispose();
    }

    void cancelMarketIntelligenceRefreshAnchor() {
        intelligence.cancelPendingRefreshAnchor();
    }

    PlayerPublicTransitionCursor publicIntelligenceCursor() {
        return intelligence.presentationCursor();
    }

    void acknowledgeMarketIntelligenceIfSelected() {
        if (tabs.getSelectedIndex() == 3) {
            intelligence.acknowledge();
            updateIntelligenceBadge();
        }
    }

    int intelligenceUnreadCount() {
        return intelligence.unreadCount();
    }

    int intelligencePreferredHeight() {
        return intelligence.getPreferredSize().height;
    }

    void applyMarketIntelligenceForTest(
            PublicMarketIntelligenceView marketIntelligence,
            ParticipantActivityView participantActivity) {
        intelligence.apply(marketIntelligence, participantActivity);
        updateIntelligenceBadge();
    }

    public void apply(FormalTradingViewSnapshot snapshot) {
        apply(snapshot, null, null);
    }

    public void apply(
            FormalTradingViewSnapshot snapshot,
            PublicMarketIntelligenceView marketIntelligence,
            ParticipantActivityView participantActivity) {
        apply(snapshot, marketIntelligence, participantActivity, null);
    }

    public void apply(
            FormalTradingViewSnapshot snapshot,
            PublicMarketIntelligenceView marketIntelligence,
            ParticipantActivityView participantActivity,
            PlayerPublicTransitionHistoryView transitionHistory) {
        apply(snapshot, marketIntelligence, participantActivity, transitionHistory, null);
    }

    public void apply(
            FormalTradingViewSnapshot snapshot,
            PublicMarketIntelligenceView marketIntelligence,
            ParticipantActivityView participantActivity,
            PlayerPublicTransitionHistoryView transitionHistory,
            PlayerResearchWorkspaceView researchWorkspace) {
        portfolio.apply(snapshot);
        replaceOrders(snapshot.workingOrders());
        replaceTrades(snapshot.playerTrades());
        replaceParticipants(snapshot.participants());
        if (transitionHistory == null) {
            intelligence.apply(marketIntelligence, participantActivity);
        } else {
            intelligence.apply(marketIntelligence, participantActivity, transitionHistory,
                    snapshot.generation(), tabs.getSelectedIndex() == 3);
        }
        if (researchWorkspace != null) playerResearch.apply(researchWorkspace);
        updateIntelligenceBadge();
        var market = snapshot.market();
        double spread = market.bestBid() > 0 && market.bestAsk() > 0
                ? market.bestAsk() - market.bestBid() : Double.NaN;
        marketInfo.setText("<html><b>市場摘要</b>　成交量 "
                + FormalTradingUiFormatter.volume(market.totalVolume())
                + "　最後成交 " + FormalTradingUiFormatter.volume(market.lastTradeVolume())
                + "<br>SMA " + FormalTradingUiFormatter.optional(market.sma())
                + "　WAP " + FormalTradingUiFormatter.optional(market.weightedAveragePrice())
                + "　RSI " + FormalTradingUiFormatter.optional(market.rsi())
                + "<br>波動 " + FormalTradingUiFormatter.optional(market.volatility())
                + "　趨勢 " + FormalTradingUiFormatter.signedPrice(market.recentTrend())
                + "　價差 " + optionalPrice(spread) + "</html>");
        StringBuilder eventText = new StringBuilder();
        for (FormalTradingViewSnapshot.PublicEvent event : snapshot.publicEvents()) {
            if (eventText.length() > 0) eventText.append('\n');
            eventText.append(event.active() ? "[進行中] " : "[紀錄] ")
                    .append(event.title()).append("：").append(event.description());
        }
        events.setText(eventText.length() == 0 ? "目前沒有公開事件" : eventText.toString());
        events.setCaretPosition(0);
    }

    public void clear() {
        clearIntelligenceState(1L, false);
    }

    void clearForGeneration(long generation) {
        clearIntelligenceState(generation, true);
    }

    private void clearIntelligenceState(long generation, boolean bindGeneration) {
        portfolio.clear();
        orderSelection.clear();
        replaceOrders(List.of());
        replaceTrades(List.of());
        replaceParticipants(List.of());
        if (bindGeneration) {
            intelligence.resetForGeneration(generation);
            playerResearch.clearForGeneration(generation);
        } else {
            intelligence.clear();
            playerResearch.clearForGeneration(Math.max(1L, generation));
        }
        decisionReference.clearForGeneration();
        marketInfo.setText("目前沒有市場資訊");
        events.setText("目前沒有公開事件");
        updateSelectionControls();
        updateIntelligenceBadge();
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
        playerResearch.setBusy(busy);
        updateSelectionControls();
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.panel());
        marketInfo.setForeground(palette.text());
        events.setBackground(palette.input());
        events.setForeground(palette.text());
        ordersEmpty.setForeground(palette.mutedText());
        tradesEmpty.setForeground(palette.mutedText());
        participantsEmpty.setForeground(palette.mutedText());
        intelligenceTabTitle.setForeground(palette.text());
        intelligenceUnreadBadge.setForeground(UiTokens.WARNING);
        intelligenceUnreadBadge.setBackground(palette.elevated());
        selectAllButton.setForeground(palette.text());
        clearSelectionButton.setForeground(palette.text());
        cancelButton.setForeground(palette.text());
        portfolio.applyPalette();
        intelligence.applyPalette();
        playerResearch.applyPalette();
        decisionReference.applyPalette();
        updateIntelligenceBadge();
    }

    private JPanel intelligenceTabHeader() {
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        header.setName("market-intelligence-tab-header");
        header.setOpaque(false);
        intelligenceTabTitle.setName("market-intelligence-tab-title");
        intelligenceUnreadBadge.setName("market-intelligence-unread-badge");
        intelligenceUnreadBadge.setFont(UiTokens.BODY_FONT.deriveFont(11f));
        intelligenceUnreadBadge.setBorder(BorderFactory.createEmptyBorder(1, 4, 1, 4));
        intelligenceUnreadBadge.setOpaque(true);
        header.add(intelligenceTabTitle);
        header.add(intelligenceUnreadBadge);
        updateIntelligenceBadge();
        return header;
    }

    private void updateIntelligenceBadge() {
        int unread = intelligence.unreadCount();
        intelligenceUnreadBadge.setText(unread > 99 ? "99+" : Integer.toString(unread));
        intelligenceUnreadBadge.setVisible(unread > 0);
    }

    public void researchCommandCompleted(FormalCommandResult<?> result) {
        playerResearch.commandCompleted(result);
    }

    public PlayerResearchPanel playerResearchPanel() {
        return playerResearch;
    }

    void applyDecisionReference(PlayerResearchHypothesisView hypothesis, boolean updating) {
        decisionReference.apply(hypothesis, updating);
    }

    void clearDecisionReference() {
        decisionReference.clearForGeneration();
    }

    void showDecisionReference() {
        tabs.setSelectedComponent(decisionReference);
    }

    boolean selectTabForTest(String title) {
        for (int index = 0; index < tabs.getTabCount(); index++) {
            if (title.equals(tabs.getTitleAt(index))) {
                tabs.setSelectedIndex(index);
                return true;
            }
        }
        return false;
    }

    PlayerResearchDecisionReferencePanel decisionReferencePanelForTest() {
        return decisionReference;
    }

    private JPanel ordersTab() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        ordersContent.add(new JScrollPane(ordersTable), "data");
        ordersContent.add(ordersEmpty, "empty");
        panel.add(ordersContent, BorderLayout.CENTER);
        JPanel actions = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.TRAILING, 6, 4));
        actions.add(selectAllButton);
        actions.add(clearSelectionButton);
        actions.add(cancelButton);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel tradesTab() {
        JPanel panel = new JPanel(new BorderLayout());
        tradesContent.add(new JScrollPane(tradesTable), "data");
        tradesContent.add(tradesEmpty, "empty");
        panel.add(tradesContent, BorderLayout.CENTER);
        return panel;
    }

    private JPanel participantsTab() {
        JPanel panel = new JPanel(new BorderLayout());
        participantsContent.add(new JScrollPane(participantsTable), "data");
        participantsContent.add(participantsEmpty, "empty");
        panel.add(participantsContent, BorderLayout.CENTER);
        return panel;
    }

    private JPanel marketTab() {
        JPanel panel = new JPanel(new BorderLayout());
        marketInfo.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        panel.add(marketInfo, BorderLayout.NORTH);
        return panel;
    }

    private void replaceOrders(List<FormalTradingViewSnapshot.WorkingOrder> orders) {
        List<FormalTradingViewSnapshot.WorkingOrder> currentOrders =
                orders == null ? List.of() : List.copyOf(orders);
        orderSelection.replace(currentOrders);
        replacingOrders = true;
        try {
            ordersTable.clearSelection();
            ordersModel.setRowCount(currentOrders.size());
            for (int row = 0; row < currentOrders.size(); row++) {
                var order = currentOrders.get(row);
                int filled = order.originalVolume() - order.remainingVolume();
                Object[] values = {
                    FormalTradingUiFormatter.side(order.side()),
                    FormalTradingUiFormatter.orderType(order.orderType()),
                    FormalTradingUiFormatter.price(order.price()),
                    FormalTradingUiFormatter.volume(order.originalVolume()),
                    FormalTradingUiFormatter.volume(filled),
                    FormalTradingUiFormatter.volume(order.remainingVolume()),
                    FormalTradingUiFormatter.orderStatus(order.status()), order.orderId()
                };
                for (int column = 0; column < values.length; column++) {
                    ordersModel.setValueAt(values[column], row, column);
                }
            }
            if (ordersTable.getRowSorter() instanceof javax.swing.DefaultRowSorter<?, ?> sorter) {
                sorter.allRowsChanged();
                sorter.sort();
            }
            restoreTableSelection();
        } finally {
            replacingOrders = false;
        }
        show(ordersContent, currentOrders.isEmpty() ? "empty" : "data");
        updateSelectionControls();
    }

    private void replaceTrades(List<FormalTradingViewSnapshot.TradeView> trades) {
        tradesModel.setRowCount(0);
        if (trades == null || trades.isEmpty()) {
            show(tradesContent, "empty");
            return;
        }
        for (var trade : trades) {
            tradesModel.addRow(new Object[] {
                FormalTradingUiFormatter.side(trade.playerSide()),
                FormalTradingUiFormatter.price(trade.price()),
                FormalTradingUiFormatter.volume(trade.volume()),
                FormalTradingUiFormatter.money(trade.price() * trade.volume()),
                trade.counterparty()
            });
        }
        show(tradesContent, "data");
    }

    private void replaceParticipants(List<FormalTradingViewSnapshot.ParticipantView> participants) {
        participantsModel.setRowCount(0);
        if (participants == null || participants.isEmpty()) {
            show(participantsContent, "empty");
            return;
        }
        for (var participant : participants) {
            participantsModel.addRow(new Object[] {
                participant.displayName(), participant.category(), participant.publicDescription()
            });
        }
        show(participantsContent, "data");
    }

    private void configureTables() {
        UiTableSupport.configure(ordersTable, 2, 3, 4, 5);
        UiTableSupport.configure(tradesTable, 1, 2, 3);
        UiTableSupport.configure(participantsTable);
        ordersTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        tradesTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        participantsTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
    }

    private void hideInternalOrderIdColumn() {
        if (ordersTable.getColumnModel().getColumnCount() > 7) {
            ordersTable.removeColumn(ordersTable.getColumnModel().getColumn(7));
        }
    }

    private void selectAllCancellableOrders() {
        orderSelection.selectAllCancellable();
        restoreTableSelection();
        updateSelectionControls();
    }

    private void clearOrderSelection() {
        orderSelection.clear();
        replacingOrders = true;
        try {
            ordersTable.clearSelection();
        } finally {
            replacingOrders = false;
        }
        updateSelectionControls();
    }

    void cancelSelectedOrders() {
        List<String> selectedIds = orderSelection.selectedCancellableIds();
        if (!selectedIds.isEmpty()) listener.onCancelBatch(selectedIds);
    }

    private void syncSelectionFromTable() {
        orderSelection.clear();
        for (int viewRow : ordersTable.getSelectedRows()) {
            int modelRow = ordersTable.convertRowIndexToModel(viewRow);
            Object id = ordersModel.getValueAt(modelRow, 7);
            if (id != null) orderSelection.select(id.toString());
        }
        updateSelectionControls();
    }

    private void restoreTableSelection() {
        for (int modelRow = 0; modelRow < ordersModel.getRowCount(); modelRow++) {
            Object id = ordersModel.getValueAt(modelRow, 7);
            if (id != null && orderSelection.isSelected(id.toString())) {
                int viewRow = ordersTable.convertRowIndexToView(modelRow);
                if (viewRow >= 0) ordersTable.addRowSelectionInterval(viewRow, viewRow);
            }
        }
    }

    private void updateSelectionControls() {
        boolean hasOrders = ordersModel.getRowCount() > 0;
        boolean hasSelection = orderSelection.hasSelection();
        selectAllButton.setVisible(hasOrders);
        clearSelectionButton.setVisible(hasOrders);
        cancelButton.setVisible(hasOrders);
        selectAllButton.setEnabled(!busy && hasOrders);
        clearSelectionButton.setEnabled(!busy && hasSelection);
        cancelButton.setEnabled(!busy && hasSelection);
        cancelButton.setText(hasSelection
                ? "取消選取委託 (" + orderSelection.selectedCancellableIds().size() + ")"
                : "取消選取委託");
    }

    /** Package-private UI evidence seam; state remains detached and ID-based. */
    List<String> selectedOrderIds() { return orderSelection.selectedCancellableIds(); }

    /** Package-private UI evidence seam for selection/reorder tests. */
    javax.swing.JTable ordersTable() { return ordersTable; }

    private static void show(JPanel card, String name) {
        ((CardLayout) card.getLayout()).show(card, name);
    }

    private static JLabel emptyLabel(String text) {
        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setBorder(BorderFactory.createEmptyBorder(
                UiTokens.DETAIL_EMPTY_PADDING, 8, UiTokens.DETAIL_EMPTY_PADDING, 8));
        label.setFont(UiTokens.BODY_FONT);
        return label;
    }

    private static String optionalPrice(double value) {
        return Double.isFinite(value) && value > 0
                ? FormalTradingUiFormatter.price(value) : "--";
    }

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }
}
