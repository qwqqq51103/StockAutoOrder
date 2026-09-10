package StockMainAction.view.transaction;

import StockMainAction.model.core.Transaction;
import StockMainAction.model.core.Trader;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableRowSorter;

/** Complete transaction history surface backed by bounded incremental models. */
public final class TransactionHistoryPanel extends JPanel {
    public enum View {
        ALL, BUY, SELL, PERSONAL, MARKET, LIMIT
    }

    public static final int DEFAULT_MAX_ROWS = 2_000;
    public static final int DEFAULT_MAX_CHART_POINTS = 500;
    private static final int REFRESH_DELAY_MS = 250;

    private final int maxTransactions;
    private final Map<View, TransactionTableModel> tableModels = new EnumMap<>(View.class);
    private final Map<View, JTable> tables = new EnumMap<>(View.class);
    private final TransactionStatisticsModel statisticsModel;
    private final TransactionChartModel chartModel;
    private final Deque<Transaction> transactions = new ArrayDeque<>();
    private final BoundedTransactionIds seenTransactionIds;
    private final AtomicBoolean disposed = new AtomicBoolean();
    private final Timer refreshTimer;
    private final TransactionChartPanel chartPanel;
    private final JLabel countLabel = new JLabel();
    private final JLabel volumeLabel = new JLabel();
    private final JLabel amountLabel = new JLabel();
    private final JLabel averagePriceLabel = new JLabel();
    private final JLabel orderTypeLabel = new JLabel();
    private final JLabel activeSideLabel = new JLabel();
    private final JLabel lastUpdateLabel = new JLabel();
    private final DecimalFormat integerFormat = new DecimalFormat("#,##0");
    private final DecimalFormat priceFormat = new DecimalFormat("#,##0.00");
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss");
    private boolean derivedViewsDirty = true;

    public TransactionHistoryPanel() {
        this(DEFAULT_MAX_ROWS, DEFAULT_MAX_CHART_POINTS);
    }

    public TransactionHistoryPanel(int maxTransactions, int maxChartPoints) {
        if (maxTransactions <= 0) {
            throw new IllegalArgumentException("maxTransactions must be positive");
        }
        this.maxTransactions = maxTransactions;
        this.seenTransactionIds = new BoundedTransactionIds(maxTransactions);
        this.statisticsModel = new TransactionStatisticsModel(maxTransactions);
        this.chartModel = new TransactionChartModel(maxChartPoints);
        for (View view : View.values()) {
            tableModels.put(view, new TransactionTableModel(maxTransactions));
        }

        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        setBackground(new Color(245, 245, 245));
        add(createSummaryPanel(), BorderLayout.NORTH);

        chartPanel = new TransactionChartPanel(chartModel);
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                createTableTabs(), chartPanel);
        splitPane.setResizeWeight(0.72);
        splitPane.setContinuousLayout(true);
        add(splitPane, BorderLayout.CENTER);

        refreshTimer = new Timer(REFRESH_DELAY_MS, event -> refreshDerivedViews());
        refreshTimer.setCoalesce(true);
        refreshDerivedViews();
    }

    public boolean addTransaction(Transaction transaction) {
        if (disposed.get() || !seenTransactionIds.add(transaction)) {
            return false;
        }
        if (transactions.size() == maxTransactions) {
            transactions.removeFirst();
        }
        transactions.addLast(transaction);

        tableModels.get(View.ALL).addTransaction(transaction);
        tableModels.get(isBuyerInitiated(transaction) ? View.BUY : View.SELL)
                .addTransaction(transaction);
        tableModels.get(transaction.isMarketOrder() ? View.MARKET : View.LIMIT)
                .addTransaction(transaction);
        if (isPersonal(transaction)) {
            tableModels.get(View.PERSONAL).addTransaction(transaction);
        }
        statisticsModel.addTransaction(transaction);
        chartModel.addTransaction(transaction);
        derivedViewsDirty = true;
        return true;
    }

    public int addTransactions(List<Transaction> batch) {
        if (batch == null || batch.isEmpty() || disposed.get()) {
            return 0;
        }
        int added = 0;
        for (Transaction transaction : batch) {
            if (addTransaction(transaction)) {
                added++;
            }
        }
        return added;
    }

    public void clear() {
        transactions.clear();
        seenTransactionIds.clear();
        for (TransactionTableModel tableModel : tableModels.values()) {
            tableModel.clear();
        }
        statisticsModel.clear();
        chartModel.clear();
        derivedViewsDirty = true;
        refreshDerivedViews();
    }

    public List<Transaction> getTransactions() {
        return new ArrayList<>(transactions);
    }

    public TransactionTableModel getTableModel(View view) {
        return tableModels.get(view);
    }

    public TransactionStatisticsModel getStatisticsModel() {
        return statisticsModel;
    }

    public TransactionChartModel getChartModel() {
        return chartModel;
    }

    public void setRefreshActive(boolean active) {
        if (active && !disposed.get()) {
            refreshDerivedViews();
            if (!refreshTimer.isRunning()) {
                refreshTimer.start();
            }
        } else {
            refreshTimer.stop();
        }
    }

    public boolean isRefreshTimerRunning() {
        return refreshTimer.isRunning();
    }

    public void dispose() {
        if (disposed.compareAndSet(false, true)) {
            refreshTimer.stop();
        }
    }

    private JPanel createSummaryPanel() {
        JPanel panel = new JPanel(new GridLayout(1, 7, 8, 0));
        panel.setBackground(new Color(48, 63, 159));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        for (JLabel label : List.of(countLabel, volumeLabel, amountLabel, averagePriceLabel,
                orderTypeLabel, activeSideLabel, lastUpdateLabel)) {
            label.setForeground(Color.WHITE);
            label.setFont(new Font("Microsoft JhengHei", Font.BOLD, 13));
            label.setHorizontalAlignment(SwingConstants.CENTER);
            panel.add(label);
        }
        return panel;
    }

    private JTabbedPane createTableTabs() {
        JTabbedPane tabs = new JTabbedPane();
        addTableTab(tabs, "全部成交", View.ALL);
        addTableTab(tabs, "買方主動", View.BUY);
        addTableTab(tabs, "賣方主動", View.SELL);
        addTableTab(tabs, "我的成交", View.PERSONAL);
        addTableTab(tabs, "市價單", View.MARKET);
        addTableTab(tabs, "限價單", View.LIMIT);
        tabs.setForegroundAt(1, TransactionCellRenderer.BUY_COLOR);
        tabs.setForegroundAt(2, TransactionCellRenderer.SELL_COLOR);
        return tabs;
    }

    private void addTableTab(JTabbedPane tabs, String title, View view) {
        JTable table = new JTable(tableModels.get(view)) {
            @Override public String getToolTipText(java.awt.event.MouseEvent event) {
                int row = rowAtPoint(event.getPoint());
                int column = columnAtPoint(event.getPoint());
                if (row < 0 || column < 0) return null;
                int modelColumn = convertColumnIndexToModel(column);
                return modelColumn == 7 || modelColumn == 8
                        ? String.valueOf(getValueAt(row, column)) : null;
            }
        };
        table.getColumnModel().getColumn(7).setPreferredWidth(190);
        table.getColumnModel().getColumn(8).setPreferredWidth(190);
        tables.put(view, table);
        TableRowSorter<TransactionTableModel> sorter =
                new TableRowSorter<>(tableModels.get(view));
        sorter.setSortsOnUpdates(true);
        sorter.setSortKeys(List.of(new RowSorter.SortKey(0, SortOrder.DESCENDING)));
        table.setRowSorter(sorter);
        table.setFillsViewportHeight(true);
        table.setRowHeight(28);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(new Color(63, 81, 181));
        table.setSelectionForeground(Color.WHITE);
        table.setShowVerticalLines(false);
        TransactionCellRenderer renderer = new TransactionCellRenderer();
        table.setDefaultRenderer(Object.class, renderer);
        table.setDefaultRenderer(String.class, renderer);
        table.setDefaultRenderer(Date.class, renderer);
        table.setDefaultRenderer(Double.class, renderer);
        table.setDefaultRenderer(Integer.class, renderer);
        JTableHeader header = table.getTableHeader();
        header.setFont(header.getFont().deriveFont(Font.BOLD));
        header.setBackground(new Color(55, 71, 79));
        header.setForeground(Color.WHITE);
        header.setReorderingAllowed(false);
        tabs.addTab(title, new JScrollPane(table));
    }

    private void refreshDerivedViews() {
        if (!derivedViewsDirty) {
            return;
        }
        TransactionStatisticsModel.Statistics statistics = statisticsModel.snapshot();
        countLabel.setText("成交筆數  " + integerFormat.format(statistics.transactionCount()));
        volumeLabel.setText("成交量  " + integerFormat.format(statistics.totalVolume()));
        amountLabel.setText("成交額  " + priceFormat.format(statistics.totalAmount()));
        averagePriceLabel.setText("均價  " + priceFormat.format(statistics.averagePrice()));
        orderTypeLabel.setText("市價 / 限價  " + statistics.marketOrderCount()
                + " / " + statistics.limitOrderCount());
        activeSideLabel.setText("<html><span style='color:#9BE7A1'>主動買 "
                + statistics.buyerInitiatedCount()
                + "</span> / <span style='color:#FFB3B3'>主動賣 "
                + statistics.sellerInitiatedCount() + "</span></html>");
        Transaction latest = transactions.peekLast();
        lastUpdateLabel.setText(latest == null
                ? "自動更新  --:--:--"
                : "自動更新  ● " + timeFormat.format(new Date(latest.getTimestamp())));
        chartPanel.repaint();
        derivedViewsDirty = false;
    }

    JTable getTable(View view) {
        return tables.get(view);
    }

    int getRememberedTransactionIdCount() {
        return seenTransactionIds.size();
    }

    private static boolean isPersonal(Transaction transaction) {
        return isPersonal(transaction.getBuyer())
                || isPersonal(transaction.getSeller())
                || "PERSONAL".equals(transaction.getInitiatingTraderType());
    }

    private static boolean isPersonal(Trader trader) {
        return trader != null && "PERSONAL".equals(trader.getTraderType());
    }

    private static boolean isBuyerInitiated(Transaction transaction) {
        return transaction.isBuyerInitiated()
                || "MARKET_BUY".equals(transaction.getOrderType())
                || "FOK_BUY".equals(transaction.getOrderType());
    }

    private static final class TransactionChartPanel extends JPanel {
        private final TransactionChartModel model;

        private TransactionChartPanel(TransactionChartModel model) {
            this.model = model;
            setBackground(Color.WHITE);
            setBorder(BorderFactory.createTitledBorder("成交價格走勢"));
            setPreferredSize(new Dimension(380, 300));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            List<Transaction> points = model.snapshot();
            Graphics2D g2 = (Graphics2D) graphics.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                if (points.isEmpty()) {
                    g2.setColor(Color.GRAY);
                    g2.drawString("暫無成交資料", Math.max(12, getWidth() / 2 - 40), getHeight() / 2);
                    return;
                }

                int left = 44;
                int right = Math.max(left + 1, getWidth() - 18);
                int top = 28;
                int bottom = Math.max(top + 1, getHeight() - 36);
                double min = points.stream().mapToDouble(Transaction::getPrice).min().orElse(0);
                double max = points.stream().mapToDouble(Transaction::getPrice).max().orElse(min);
                double range = Math.max(0.01, max - min);

                g2.setColor(new Color(210, 210, 210));
                g2.drawLine(left, bottom, right, bottom);
                g2.drawLine(left, top, left, bottom);
                g2.setColor(new Color(33, 150, 243));
                g2.setStroke(new BasicStroke(1.5f));
                int previousX = left;
                int previousY = priceY(points.get(0).getPrice(), min, range, top, bottom);
                for (int index = 1; index < points.size(); index++) {
                    int x = left + index * (right - left) / Math.max(1, points.size() - 1);
                    int y = priceY(points.get(index).getPrice(), min, range, top, bottom);
                    g2.drawLine(previousX, previousY, x, y);
                    previousX = x;
                    previousY = y;
                }
                g2.setColor(Color.DARK_GRAY);
                g2.drawString(String.format("%.2f", max), 4, top + 5);
                g2.drawString(String.format("%.2f", min), 4, bottom);
            } finally {
                g2.dispose();
            }
        }

        private static int priceY(double price, double min, double range, int top, int bottom) {
            return bottom - (int) Math.round((price - min) / range * (bottom - top));
        }
    }
}
