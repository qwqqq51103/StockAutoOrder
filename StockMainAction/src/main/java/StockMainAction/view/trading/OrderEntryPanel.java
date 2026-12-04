package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerResearchHypothesisView;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Player order input adapter. It never mutates the trading domain. */
public final class OrderEntryPanel extends JPanel {
    public record OrderRequest(boolean buy, boolean market, int quantity, double price) {
        public OrderRequest {
            if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive");
            if (!market && (!Double.isFinite(price) || price <= 0)) {
                throw new IllegalArgumentException("limit price must be positive");
            }
        }
    }

    public interface Listener {
        void onOrder(OrderRequest request);
        default void onViewDecisionReference() { }
        default void onClearDecisionReference() { }
    }

    private final JToggleButton buyButton = new JToggleButton("買進");
    private final JToggleButton sellButton = new JToggleButton("賣出");
    private final JComboBox<String> typeBox = new JComboBox<>(new String[] {"市價", "限價"});
    private final JTextField quantityField = new JTextField("1", 9);
    private final JTextField priceField = new JTextField(9);
    private final JLabel title = new JLabel("下單");
    private final JLabel estimateTitle = new JLabel("預估金額");
    private final JLabel estimateLabel = new JLabel("--");
    private final JLabel hintLabel = new JLabel("市價：依市場價格成交，實際成交價可能不同");
    private final JLabel validationLabel = new JLabel(" ");
    private final JButton submitButton = new JButton("送出買進委託");
    private final JPanel decisionReferenceRow = new JPanel(new BorderLayout(4, 0));
    private final JLabel decisionReferenceLabel = new JLabel("決策依據：未帶入研究");
    private final JButton viewDecisionReferenceButton = new JButton("查看");
    private final JButton clearDecisionReferenceButton = new JButton("清除");
    private final JPanel estimatePanel = new JPanel(new BorderLayout(8, 0));
    private final JPanel form = new JPanel(new GridBagLayout());
    private final JPanel sideButtons = new JPanel(new GridLayout(1, 2, 4, 0));
    private final JPanel messages = new JPanel(new GridLayout(0, 1, 2, 2));
    private final Listener listener;
    private FormalTradingViewSnapshot snapshot;
    private boolean busy;
    private boolean compactLayout;

    public OrderEntryPanel(Listener listener) {
        this.listener = Objects.requireNonNull(listener, "listener");
        setName("trading-order-entry");
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        title.setFont(UiTokens.SECTION_FONT);

        ButtonGroup sideGroup = new ButtonGroup();
        sideGroup.add(buyButton);
        sideGroup.add(sellButton);
        buyButton.setSelected(true);
        buyButton.setName("demo-order-side-buy");
        sellButton.setName("demo-order-side-sell");
        typeBox.setName("demo-order-type");
        quantityField.setName("demo-order-quantity");
        priceField.setName("demo-order-price");
        submitButton.setName("demo-submit-order");
        priceField.setEnabled(false);
        quantityField.setHorizontalAlignment(JTextField.RIGHT);
        priceField.setHorizontalAlignment(JTextField.RIGHT);
        quantityField.setPreferredSize(new Dimension(120, UiTokens.FIELD_HEIGHT));
        priceField.setPreferredSize(new Dimension(120, UiTokens.FIELD_HEIGHT));
        typeBox.setPreferredSize(new Dimension(120, UiTokens.FIELD_HEIGHT));
        quantityField.setToolTipText("輸入大於 0 的股數");
        priceField.setToolTipText("限價模式才可輸入");
        submitButton.setFocusPainted(false);
        submitButton.setFont(UiTokens.BODY_BOLD_FONT);
        submitButton.setPreferredSize(new Dimension(0, 44));
        submitButton.setEnabled(false);

        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 0, 2, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1.0;
        sideButtons.setPreferredSize(new Dimension(120, UiTokens.FIELD_HEIGHT));
        sideButtons.add(buyButton);
        sideButtons.add(sellButton);
        addRow(form, c, 0, "方向", sideButtons);
        addRow(form, c, 1, "類型", typeBox);
        addRow(form, c, 2, "股數", quantityField);
        addRow(form, c, 3, "價格", priceField);
        estimatePanel.add(estimateTitle, BorderLayout.WEST);
        estimatePanel.add(estimateLabel, BorderLayout.EAST);
        c.gridx = 0;
        c.gridy = 4;
        c.gridwidth = 2;
        c.weightx = 1.0;
        c.insets = new Insets(8, 0, 0, 0);
        form.add(estimatePanel, c);
        JPanel decisionActions = new JPanel(new java.awt.FlowLayout(
                java.awt.FlowLayout.TRAILING, 4, 0));
        viewDecisionReferenceButton.setName("trading-view-decision-reference");
        clearDecisionReferenceButton.setName("trading-clear-decision-reference");
        viewDecisionReferenceButton.setMargin(new Insets(2, 6, 2, 6));
        clearDecisionReferenceButton.setMargin(new Insets(2, 6, 2, 6));
        viewDecisionReferenceButton.setPreferredSize(new Dimension(48, 22));
        clearDecisionReferenceButton.setPreferredSize(new Dimension(48, 22));
        decisionActions.add(viewDecisionReferenceButton);
        decisionActions.add(clearDecisionReferenceButton);
        decisionReferenceLabel.setName("trading-decision-reference-summary");
        decisionReferenceLabel.setFont(UiTokens.BODY_FONT.deriveFont(10f));
        decisionReferenceLabel.setToolTipText("研究是玩家自己的判斷，不會自動送出委託");
        decisionReferenceRow.add(decisionReferenceLabel, BorderLayout.CENTER);
        decisionReferenceRow.add(decisionActions, BorderLayout.EAST);

        JPanel top = new JPanel(new BorderLayout(0, 4));
        JPanel titleRow = new JPanel(new BorderLayout(6, 0));
        titleRow.add(title, BorderLayout.WEST);
        titleRow.add(decisionReferenceRow, BorderLayout.CENTER);
        top.add(titleRow, BorderLayout.NORTH);
        top.add(form, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        hintLabel.setFont(UiTokens.BODY_FONT);
        validationLabel.setFont(UiTokens.BODY_FONT);
        messages.add(hintLabel);
        messages.add(validationLabel);
        add(messages, BorderLayout.CENTER);

        JPanel action = new JPanel(new BorderLayout());
        action.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        action.add(submitButton);
        add(action, BorderLayout.SOUTH);

        typeBox.addActionListener(event -> {
            boolean limit = typeBox.getSelectedIndex() == 1;
            priceField.setEnabled(limit && !busy);
            if (!limit) priceField.setText("");
            validationLabel.setText(" ");
            updateHint();
            refreshEstimate();
        });
        buyButton.addActionListener(event -> updateSideStyles());
        sellButton.addActionListener(event -> updateSideStyles());
        DocumentListener inputListener = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { refreshEstimate(); }
            @Override public void removeUpdate(DocumentEvent event) { refreshEstimate(); }
            @Override public void changedUpdate(DocumentEvent event) { refreshEstimate(); }
        };
        quantityField.getDocument().addDocumentListener(inputListener);
        priceField.getDocument().addDocumentListener(inputListener);
        submitButton.addActionListener(event -> submit());
        viewDecisionReferenceButton.addActionListener(
                event -> listener.onViewDecisionReference());
        clearDecisionReferenceButton.addActionListener(
                event -> listener.onClearDecisionReference());
        applyPalette();
        updateHint();
    }

    public void apply(FormalTradingViewSnapshot snapshot) {
        this.snapshot = snapshot;
        validationLabel.setText(" ");
        submitButton.setEnabled(!busy && snapshot != null);
        refreshEstimate();
        updateSideStyles();
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
        buyButton.setEnabled(!busy);
        sellButton.setEnabled(!busy);
        typeBox.setEnabled(!busy);
        quantityField.setEnabled(!busy);
        priceField.setEnabled(!busy && typeBox.getSelectedIndex() == 1);
        submitButton.setEnabled(!busy && snapshot != null);
        updateSideStyles();
    }

    public void applyDecisionResearch(PlayerResearchHypothesisView hypothesis, boolean updating) {
        if (hypothesis == null) {
            decisionReferenceLabel.setText("決策依據：未帶入研究");
            String emptyHint = "在「我的假設」選取已保存研究；也可以不帶研究直接交易";
            decisionReferenceLabel.setToolTipText(emptyHint);
            decisionReferenceLabel.getAccessibleContext().setAccessibleDescription(emptyHint);
            viewDecisionReferenceButton.setEnabled(false);
            clearDecisionReferenceButton.setEnabled(false);
            return;
        }
        int supports = evidenceCount(hypothesis, PlayerEvidenceRole.SUPPORTS);
        int contradicts = evidenceCount(hypothesis, PlayerEvidenceRole.CONTRADICTS);
        int context = evidenceCount(hypothesis, PlayerEvidenceRole.CONTEXT);
        String fullSummary = "標的：" + hypothesis.target()
                + "｜假設：" + hypothesis.thesis()
                + "｜筆記：" + hypothesis.notes()
                + "｜支持 " + supports + "／反證 " + contradicts + "／背景 " + context
                + "｜玩家判斷 " + displayStatus(hypothesis.status())
                + "，手動信心 " + hypothesis.confidence() + "%"
                + (updating ? "｜研究資料更新中" : "");
        String tooltip = "研究參考（純文字）：" + fullSummary;
        decisionReferenceLabel.setText(updating
                ? "研究資料更新中"
                : compactDecisionSummary(hypothesis, supports, contradicts, context));
        decisionReferenceLabel.setToolTipText(tooltip);
        decisionReferenceLabel.getAccessibleContext().setAccessibleDescription(tooltip);
        viewDecisionReferenceButton.setEnabled(true);
        clearDecisionReferenceButton.setEnabled(true);
    }

    JButton viewDecisionReferenceButtonForTest() { return viewDecisionReferenceButton; }
    JButton clearDecisionReferenceButtonForTest() { return clearDecisionReferenceButton; }
    JLabel decisionReferenceLabelForTest() { return decisionReferenceLabel; }
    JToggleButton buyButtonForTest() { return buyButton; }
    JToggleButton sellButtonForTest() { return sellButton; }
    JComboBox<String> typeBoxForTest() { return typeBox; }
    JTextField quantityFieldForTest() { return quantityField; }
    JTextField priceFieldForTest() { return priceField; }
    JButton submitButtonForTest() { return submitButton; }

    /**
     * Uses a presentation-only compact arrangement when the production right
     * column is height-constrained. Every order input remains available; the
     * explanatory hint is omitted temporarily and the controls use a smaller
     * but still readable vertical rhythm.
     */
    public void setCompactLayout(boolean compact) {
        if (compactLayout == compact) return;
        compactLayout = compact;
        hintLabel.setVisible(!compact);
        messages.setVisible(!compact);
        int fieldHeight = compact ? 24 : UiTokens.FIELD_HEIGHT;
        Dimension fieldSize = new Dimension(120, fieldHeight);
        quantityField.setPreferredSize(fieldSize);
        priceField.setPreferredSize(fieldSize);
        typeBox.setPreferredSize(fieldSize);
        sideButtons.setPreferredSize(fieldSize);
        submitButton.setPreferredSize(new Dimension(0, compact ? 32 : 44));
        revalidate();
        repaint();
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.panel());
        title.setForeground(palette.text());
        estimatePanel.setBackground(palette.elevated());
        estimatePanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, palette.border()),
                BorderFactory.createEmptyBorder(7, 8, 7, 8)));
        estimateTitle.setForeground(palette.mutedText());
        estimateLabel.setForeground(UiTokens.INFO);
        hintLabel.setForeground(palette.mutedText());
        validationLabel.setForeground(UiTokens.ERROR);
        decisionReferenceLabel.setForeground(palette.mutedText());
        updateSideStyles();
    }

    private void submit() {
        try {
            boolean buy = buyButton.isSelected();
            boolean market = typeBox.getSelectedIndex() == 0;
            int quantity = Integer.parseInt(quantityField.getText().strip());
            double price = market ? 0.0 : Double.parseDouble(priceField.getText().strip());
            listener.onOrder(new OrderRequest(buy, market, quantity, price));
            validationLabel.setText(" ");
        } catch (IllegalArgumentException exception) {
            validationLabel.setText("請輸入有效的股數與價格");
        }
    }

    private void refreshEstimate() {
        if (snapshot == null) {
            estimateLabel.setText("--");
            return;
        }
        try {
            int quantity = Integer.parseInt(quantityField.getText().strip());
            if (quantity <= 0) throw new NumberFormatException();
            boolean buy = buyButton.isSelected();
            boolean market = typeBox.getSelectedIndex() == 0;
            double price = market
                    ? (buy ? snapshot.market().bestAsk() : snapshot.market().bestBid())
                    : Double.parseDouble(priceField.getText().strip());
            if (!Double.isFinite(price) || price <= 0) {
                estimateLabel.setText("--");
                return;
            }
            estimateLabel.setText(FormalTradingUiFormatter.orderEstimate(price, quantity, !market));
        } catch (NumberFormatException exception) {
            estimateLabel.setText("--");
        }
    }

    private void updateHint() {
        hintLabel.setText(typeBox.getSelectedIndex() == 0
                ? "依市場價格估算；實際成交價可能不同"
                : "依輸入限價估算；實際成交價可能不同");
    }

    private static int evidenceCount(PlayerResearchHypothesisView hypothesis,
            PlayerEvidenceRole role) {
        return (int) hypothesis.evidence().stream().filter(item -> item.role() == role).count();
    }

    private static String shorten(String value, int maxCodePoints) {
        int count = value.codePointCount(0, value.length());
        if (count <= maxCodePoints) return value;
        return value.substring(0, value.offsetByCodePoints(0, maxCodePoints)) + "…";
    }

    private static String displayStatus(PlayerHypothesisStatus status) {
        return switch (status) {
            case OPEN -> "待觀察";
            case SUPPORTED -> "玩家認為受支持";
            case CONFIRMED -> "玩家認為已確認";
            case REFUTED -> "玩家認為已反證";
            case MISLEADING -> "玩家認為可能誤導";
            case INVALIDATED -> "玩家標記失效";
        };
    }

    private String compactDecisionSummary(PlayerResearchHypothesisView hypothesis,
            int supports, int contradicts, int context) {
        String judgment = "我判" + compactStatus(hypothesis.status())
                + hypothesis.confidence() + "%支" + supports + "反" + contradicts + "背" + context;
        String withTargetAndThesis = shorten(hypothesis.target(), 2) + "／"
                + shorten(hypothesis.thesis(), 2) + judgment;
        int availableWidth = decisionReferenceLabel.getWidth();
        if (availableWidth <= 0) availableWidth = 154;
        if (decisionReferenceLabel.getFontMetrics(decisionReferenceLabel.getFont())
                .stringWidth(withTargetAndThesis) <= availableWidth) {
            return withTargetAndThesis;
        }
        return shorten(hypothesis.target(), 1) + "/"
                + shorten(hypothesis.thesis(), 1) + judgment;
    }

    private static String compactStatus(PlayerHypothesisStatus status) {
        return switch (status) {
            case OPEN -> "觀";
            case SUPPORTED -> "支";
            case CONFIRMED -> "確";
            case REFUTED -> "反";
            case MISLEADING -> "誤";
            case INVALIDATED -> "失";
        };
    }

    private void updateSideStyles() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        boolean buy = buyButton.isSelected();
        boolean sideEnabled = buyButton.isEnabled();
        buyButton.setForeground(!sideEnabled ? palette.mutedText()
                : buy ? java.awt.Color.WHITE : UiTokens.MARKET_UP);
        sellButton.setForeground(!sideEnabled ? palette.mutedText()
                : !buy ? java.awt.Color.WHITE : UiTokens.MARKET_DOWN);
        buyButton.setBackground(sideEnabled && buy ? UiTokens.MARKET_UP : palette.elevated());
        sellButton.setBackground(sideEnabled && !buy ? UiTokens.MARKET_DOWN : palette.elevated());
        submitButton.setText(buy ? "送出買進委託" : "送出賣出委託");
        submitButton.setBackground(submitButton.isEnabled()
                ? buy ? UiTokens.MARKET_UP : UiTokens.MARKET_DOWN : palette.elevated());
        submitButton.setForeground(submitButton.isEnabled()
                ? java.awt.Color.WHITE : palette.mutedText());
        submitButton.setToolTipText(typeBox.getSelectedIndex() == 0
                ? "依目前市場價格估算，實際成交價以撮合結果為準"
                : "以指定限價送出委託");
    }

    private static void addRow(JPanel panel, GridBagConstraints c, int row,
            String label, java.awt.Component input) {
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        JLabel labelComponent = new JLabel(label);
        labelComponent.setHorizontalAlignment(JLabel.RIGHT);
        panel.add(labelComponent, c);
        c.gridx = 1;
        c.weightx = 1.0;
        panel.add(input, c);
    }
}
