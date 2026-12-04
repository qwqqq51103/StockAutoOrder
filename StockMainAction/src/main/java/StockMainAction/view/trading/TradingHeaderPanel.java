package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Player-facing market and account summary shared by the standalone workspace. */
public final class TradingHeaderPanel extends JPanel {
    private final JLabel symbolLabel = new JLabel("股票");
    private final JLabel priceLabel = new JLabel("--");
    private final JLabel changeLabel = new JLabel("--");
    private final JLabel marketMetaLabel = new JLabel("市場資料載入中…");
    private final JLabel accountTitle = new JLabel("我的資產");
    private final JLabel assetsTitle = new JLabel("總資產");
    private final JLabel cashTitle = new JLabel("可用現金");
    private final JLabel sharesTitle = new JLabel("持股");
    private final JLabel assetsLabel = new JLabel("--");
    private final JLabel cashLabel = new JLabel("--");
    private final JLabel sharesLabel = new JLabel("--");
    private final JPanel marketCard = new JPanel(new BorderLayout(8, 4));
    private final JPanel accountCard = new JPanel(new BorderLayout(0, 6));
    private final JPanel accountMetrics = new JPanel(new GridLayout(2, 3, 14, 2));
    private double lastChange;

    public TradingHeaderPanel() {
        setName("trading-header");
        setLayout(new BorderLayout(16, 0));
        setBorder(BorderFactory.createEmptyBorder(
                UiTokens.SPACE_3, UiTokens.SPACE_4, UiTokens.SPACE_3, UiTokens.SPACE_4));

        JPanel symbolRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        symbolLabel.setFont(UiTokens.SECTION_FONT.deriveFont(18f));
        symbolRow.add(symbolLabel);
        marketCard.add(symbolRow, BorderLayout.NORTH);

        JPanel priceRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        priceLabel.setFont(UiTokens.MARKET_VALUE_FONT.deriveFont(34f));
        changeLabel.setFont(UiTokens.BODY_BOLD_FONT.deriveFont(17f));
        priceRow.add(priceLabel);
        priceRow.add(changeLabel);
        marketCard.add(priceRow, BorderLayout.CENTER);

        marketMetaLabel.setFont(UiTokens.BODY_FONT.deriveFont(12f));
        marketCard.add(marketMetaLabel, BorderLayout.SOUTH);
        add(marketCard, BorderLayout.CENTER);

        accountTitle.setFont(UiTokens.SECTION_FONT.deriveFont(13f));
        accountMetrics.add(assetsTitle);
        accountMetrics.add(cashTitle);
        accountMetrics.add(sharesTitle);
        accountMetrics.add(assetsLabel);
        accountMetrics.add(cashLabel);
        accountMetrics.add(sharesLabel);
        for (JLabel value : new JLabel[] {assetsLabel, cashLabel, sharesLabel}) {
            value.setFont(UiTokens.NUMERIC_FONT.deriveFont(java.awt.Font.BOLD, 15f));
        }
        accountCard.add(accountTitle, BorderLayout.NORTH);
        accountCard.add(accountMetrics, BorderLayout.CENTER);
        accountCard.setBorder(BorderFactory.createEmptyBorder(2, 12, 2, 0));
        accountCard.setPreferredSize(new java.awt.Dimension(470, 76));
        accountCard.setMinimumSize(accountCard.getPreferredSize());
        add(accountCard, BorderLayout.EAST);
        applyPalette();
    }

    public void apply(FormalTradingViewSnapshot snapshot) {
        var market = snapshot.market();
        var account = snapshot.account();
        lastChange = market.priceChange();
        symbolLabel.setText(snapshot.session().symbol());
        priceLabel.setText(FormalTradingUiFormatter.price(market.price()));
        changeLabel.setText(FormalTradingUiFormatter.signedPrice(market.priceChange())
                + "  " + FormalTradingUiFormatter.percent(market.priceChangePercent()));
        applyChangeColor();
        marketMetaLabel.setText("成交量 " + FormalTradingUiFormatter.volume(market.totalVolume())
                + "　買一 " + optionalPrice(market.bestBid())
                + "　賣一 " + optionalPrice(market.bestAsk())
                + "　價差 " + optionalPrice(spread(market)));
        assetsLabel.setText(FormalTradingUiFormatter.money(account.portfolioValue()));
        cashLabel.setText(FormalTradingUiFormatter.money(account.availableCash()));
        sharesLabel.setText(FormalTradingUiFormatter.shares(account.totalShares()));
    }

    public void clear() {
        lastChange = 0.0;
        symbolLabel.setText("股票");
        priceLabel.setText("--");
        changeLabel.setText("--");
        marketMetaLabel.setText("市場資料載入中…");
        assetsLabel.setText("--");
        cashLabel.setText("--");
        sharesLabel.setText("--");
        applyChangeColor();
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.surface());
        marketCard.setBackground(palette.surface());
        accountCard.setBackground(palette.elevated());
        accountTitle.setForeground(palette.text());
        symbolLabel.setForeground(palette.text());
        priceLabel.setForeground(palette.text());
        marketMetaLabel.setForeground(palette.mutedText());
        assetsTitle.setForeground(palette.mutedText());
        cashTitle.setForeground(palette.mutedText());
        sharesTitle.setForeground(palette.mutedText());
        assetsLabel.setForeground(palette.text());
        cashLabel.setForeground(palette.text());
        sharesLabel.setForeground(palette.text());
        accountCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, palette.border()),
                BorderFactory.createEmptyBorder(4, 16, 4, 0)));
        applyChangeColor();
    }

    private void applyChangeColor() {
        changeLabel.setForeground(lastChange > 0 ? UiTokens.MARKET_UP
                : lastChange < 0 ? UiTokens.MARKET_DOWN : UiTokens.MARKET_NEUTRAL);
    }

    private static double spread(FormalTradingViewSnapshot.MarketSummary market) {
        return market.bestBid() > 0 && market.bestAsk() > 0
                ? market.bestAsk() - market.bestBid() : Double.NaN;
    }

    private static String optionalPrice(double value) {
        return Double.isFinite(value) && value > 0
                ? FormalTradingUiFormatter.price(value) : "--";
    }
}
