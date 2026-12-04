package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTableSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/** Compact player holdings projection; all values originate from the formal snapshot. */
public final class PortfolioSummaryPanel extends JPanel {
    private final DefaultTableModel holdingsModel = new DefaultTableModel(
            new Object[] {"商品", "持股", "平均成本", "現價", "市值", "未實現損益"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable holdingsTable = new JTable(holdingsModel);
    private final JPanel body = new JPanel(new CardLayout());
    private final JScrollPane holdingsScroll = new JScrollPane(holdingsTable);
    private final JLabel title = new JLabel("持倉");
    private final JLabel emptyState = new JLabel("目前沒有持股", SwingConstants.CENTER);
    private final JPanel accountSummary = new JPanel(new GridLayout(2, 4, 16, 0));
    private final JLabel availableCashTitle = metricTitle("可用現金");
    private final JLabel frozenCashTitle = metricTitle("凍結現金");
    private final JLabel availableSharesTitle = metricTitle("可用股數");
    private final JLabel frozenSharesTitle = metricTitle("凍結股數");
    private final JLabel availableCashValue = valueLabel();
    private final JLabel frozenCashValue = valueLabel();
    private final JLabel availableSharesValue = valueLabel();
    private final JLabel frozenSharesValue = valueLabel();
    private TradingDesktopLayoutPolicy.Mode responsiveMode = TradingDesktopLayoutPolicy.Mode.FULL;

    public PortfolioSummaryPanel() {
        setName("trading-portfolio");
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        title.setName("trading-portfolio-title");
        title.setFont(UiTokens.SECTION_FONT);
        add(title, BorderLayout.NORTH);
        body.add(holdingsScroll, "data");
        body.add(emptyState, "empty");
        add(body, BorderLayout.CENTER);
        accountSummary.setName("trading-account-summary");
        accountSummary.setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
        accountSummary.setPreferredSize(new Dimension(0, UiTokens.ACCOUNT_SUMMARY_HEIGHT));
        accountSummary.add(availableCashTitle);
        accountSummary.add(frozenCashTitle);
        accountSummary.add(availableSharesTitle);
        accountSummary.add(frozenSharesTitle);
        accountSummary.add(availableCashValue);
        accountSummary.add(frozenCashValue);
        accountSummary.add(availableSharesValue);
        accountSummary.add(frozenSharesValue);
        add(accountSummary, BorderLayout.SOUTH);
        holdingsTable.setName("trading-holdings-table");
        UiTableSupport.configure(holdingsTable, 1, 2, 3, 4, 5);
        holdingsTable.getColumnModel().getColumn(5).setCellRenderer(new PnlRenderer());
        applyPalette();
        clear();
    }

    /**
     * The minimum trading viewport already exposes the account summary in the
     * header.  Hide this tab's duplicate section title there so the fixed
     * summary row does not overlap it when the detail workspace contracts.
     */
    void setResponsiveMode(TradingDesktopLayoutPolicy.Mode mode) {
        TradingDesktopLayoutPolicy.Mode next = mode == null
                ? TradingDesktopLayoutPolicy.Mode.FULL : mode;
        if (responsiveMode == next) return;
        responsiveMode = next;
        title.setVisible(responsiveMode != TradingDesktopLayoutPolicy.Mode.MINIMUM);
        revalidate();
        repaint();
    }

    public void apply(FormalTradingViewSnapshot snapshot) {
        var account = snapshot.account();
        holdingsModel.setRowCount(0);
        if (account.totalShares() <= 0) {
            emptyState.setText("目前沒有持股");
            show("empty");
        } else {
            double price = snapshot.market().price();
            double cost = account.averageCostPrice();
            double marketValue = account.totalShares() * price;
            double pnl = cost > 0 ? account.totalShares() * (price - cost) : 0.0;
            holdingsModel.addRow(new Object[] {
                snapshot.session().symbol(),
                FormalTradingUiFormatter.shares(account.totalShares()),
                cost > 0 ? FormalTradingUiFormatter.price(cost) : "--",
                FormalTradingUiFormatter.price(price),
                FormalTradingUiFormatter.money(marketValue),
                FormalTradingUiFormatter.signedMoney(pnl)
            });
            show("data");
        }
        availableCashValue.setText(FormalTradingUiFormatter.money(account.availableCash()));
        frozenCashValue.setText(FormalTradingUiFormatter.money(account.frozenCash()));
        availableSharesValue.setText(FormalTradingUiFormatter.shares(account.availableShares()));
        frozenSharesValue.setText(FormalTradingUiFormatter.shares(account.frozenShares()));
    }

    public void clear() {
        holdingsModel.setRowCount(0);
        emptyState.setText("持倉資料載入中…");
        show("empty");
        availableCashValue.setText("--");
        frozenCashValue.setText("--");
        availableSharesValue.setText("--");
        frozenSharesValue.setText("--");
    }

    /**
     * Hidden tabs can retain a very small stale bounds rectangle while the
     * selected detail tab receives the available height.  BorderLayout may
     * otherwise assign a negative center height when the hidden tab is
     * smaller than its title plus account summary.  Clamp only this
     * presentation-owned card; it does not affect the authoritative data.
     */
    @Override
    public void doLayout() {
        super.doLayout();
        if (body.getWidth() < 0 || body.getHeight() < 0) {
            body.setBounds(Math.max(0, body.getX()), Math.max(0, body.getY()),
                    Math.max(0, body.getWidth()), Math.max(0, body.getHeight()));
            body.doLayout();
        }
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.panel());
        title.setForeground(palette.text());
        emptyState.setForeground(palette.mutedText());
        accountSummary.setBackground(palette.panel());
        accountSummary.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, palette.border()),
                BorderFactory.createEmptyBorder(8, 4, 8, 4)));
        availableCashTitle.setForeground(palette.mutedText());
        frozenCashTitle.setForeground(palette.mutedText());
        availableSharesTitle.setForeground(palette.mutedText());
        frozenSharesTitle.setForeground(palette.mutedText());
        availableCashValue.setForeground(palette.text());
        frozenCashValue.setForeground(palette.text());
        availableSharesValue.setForeground(palette.text());
        frozenSharesValue.setForeground(palette.text());
        holdingsTable.setBackground(palette.input());
    }

    private void show(String card) {
        ((CardLayout) body.getLayout()).show(body, card);
    }

    private static JLabel metricTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(UiTokens.BODY_FONT.deriveFont(11f));
        return label;
    }

    private static JLabel valueLabel() {
        JLabel label = new JLabel("--");
        label.setFont(UiTokens.NUMERIC_FONT.deriveFont(java.awt.Font.BOLD, 13f));
        label.setHorizontalAlignment(SwingConstants.RIGHT);
        return label;
    }

    private static final class PnlRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focused, int row, int column) {
            Component component = super.getTableCellRendererComponent(
                    table, value, selected, focused, row, column);
            String text = value == null ? "" : value.toString();
            if (!selected) {
                component.setForeground(text.startsWith("+") ? UiTokens.MARKET_UP
                        : text.startsWith("-") ? UiTokens.MARKET_DOWN
                        : UiTokens.MARKET_NEUTRAL);
            }
            setHorizontalAlignment(SwingConstants.RIGHT);
            setFont(UiTokens.NUMERIC_FONT);
            return component;
        }
    }
}
