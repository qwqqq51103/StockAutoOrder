package StockMainAction.view.trading;

import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerResearchEvidenceView;
import StockMainAction.application.research.PlayerResearchHypothesisView;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/** Read-only player-authored research reference shown beside manual order entry. */
final class PlayerResearchDecisionReferencePanel extends JPanel {
    private final JLabel heading = new JLabel("尚未帶入交易決策研究");
    private final JLabel freshness = new JLabel("在「我的假設」選取一份已保存假設後，可在此查看研究依據。");
    private final JTextArea content = new JTextArea();
    private PlayerResearchHypothesisView hypothesis;
    private boolean updating;

    PlayerResearchDecisionReferencePanel() {
        setName("player-research-decision-reference");
        setLayout(new BorderLayout(6, 6));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JPanel header = new JPanel(new BorderLayout(4, 4));
        header.add(heading, BorderLayout.NORTH);
        header.add(freshness, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        content.setName("player-research-decision-reference-content");
        content.setEditable(false);
        content.setLineWrap(true);
        content.setWrapStyleWord(true);
        content.setText("選取研究不會自動決定方向、價格、數量或送出委託。");
        JScrollPane scroll = new JScrollPane(content);
        scroll.setName("player-research-decision-reference-scroll");
        add(scroll, BorderLayout.CENTER);
        setMinimumSize(new Dimension(180, 120));
        applyPalette();
    }

    void apply(PlayerResearchHypothesisView next, boolean nextUpdating) {
        if (next == null) {
            boolean changed = hypothesis != null || updating;
            hypothesis = null;
            updating = false;
            heading.setText("尚未帶入交易決策研究");
            freshness.setText("在「我的假設」選取一份已保存假設後，可在此查看研究依據。");
            setContentIfChanged("選取研究不會自動決定方向、價格、數量或送出委託。");
            if (changed) freshness.setForeground(UiTokens.currentPalette().mutedText());
            return;
        }
        hypothesis = Objects.requireNonNull(next, "next");
        boolean freshnessChanged = updating != nextUpdating;
        updating = nextUpdating;
        heading.setText("交易決策參考（玩家研究，不是系統認證）");
        freshness.setText(updating
                ? "研究資料更新中；以下保留最近一次已保存版本。"
                : "可忽略或自行判斷這份研究；下單仍由玩家手動輸入並確認。");
        if (freshnessChanged) {
            freshness.setForeground(updating ? UiTokens.WARNING
                    : UiTokens.currentPalette().mutedText());
        }
        setContentIfChanged(format(next));
    }

    void clearForGeneration() {
        apply(null, false);
    }

    PlayerResearchHypothesisView hypothesisForTest() {
        return hypothesis;
    }

    JLabel headingForTest() {
        return heading;
    }

    JLabel freshnessForTest() {
        return freshness;
    }

    JTextArea contentForTest() {
        return content;
    }

    void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.panel());
        heading.setForeground(palette.text());
        freshness.setForeground(updating ? UiTokens.WARNING : palette.mutedText());
        content.setBackground(palette.input());
        content.setForeground(palette.text());
        content.setCaretColor(palette.text());
    }

    private void setContentIfChanged(String text) {
        if (Objects.equals(content.getText(), text)) return;
        content.setText(text);
        content.setCaretPosition(0);
    }

    private static String format(PlayerResearchHypothesisView value) {
        StringBuilder text = new StringBuilder();
        text.append("推測對象（玩家填寫）：").append(value.target()).append('\n')
                .append("玩家假設：").append(value.thesis()).append('\n')
                .append("玩家判斷：").append(displayStatus(value.status()))
                .append("；手動信心：").append(value.confidence()).append("%\n")
                .append("建立 Tick：").append(value.createdTick())
                .append("；更新 Tick：").append(value.updatedTick()).append('\n')
                .append("研究筆記：\n")
                .append(value.notes().isBlank() ? "（無）" : value.notes()).append('\n')
                .append("失效原因：\n")
                .append(value.invalidationReason().isBlank()
                        ? "（無）" : value.invalidationReason()).append('\n')
                .append("公開證據（支持 ").append(count(value, PlayerEvidenceRole.SUPPORTS))
                .append("／反證 ").append(count(value, PlayerEvidenceRole.CONTRADICTS))
                .append("／背景 ").append(count(value, PlayerEvidenceRole.CONTEXT)).append("）\n");

        if (value.evidence().isEmpty()) {
            text.append("目前沒有附加證據。\n");
        } else {
            int index = 1;
            for (PlayerResearchEvidenceView evidence : value.evidence()) {
                var source = evidence.source();
                text.append('\n').append(index++).append(". ")
                        .append(displayRole(evidence.role())).append("｜")
                        .append(source.symbol()).append(" Tick ").append(source.observedTick())
                        .append("｜").append(source.publicType()).append("／")
                        .append(source.transitionKind()).append('\n')
                        .append("方向：").append(source.direction())
                        .append("；強度：").append(source.strength()).append('\n')
                        .append("公開摘要：").append(source.summary());
                if (!source.summaryComplete()) text.append(" [摘要不完整]");
                if (!evidence.sourceCurrentlyRetained()) {
                    text.append(" [來源已離開目前保留範圍]");
                }
                if (!evidence.note().isBlank()) {
                    text.append('\n').append("玩家註記：").append(evidence.note());
                }
                text.append('\n');
            }
        }
        text.append("\n此參考不會自動改變委託，也不代表研究已被市場或系統證實。\n");
        return text.toString();
    }

    private static int count(PlayerResearchHypothesisView hypothesis, PlayerEvidenceRole role) {
        return (int) hypothesis.evidence().stream().filter(item -> item.role() == role).count();
    }

    private static String displayRole(PlayerEvidenceRole role) {
        return switch (role) {
            case SUPPORTS -> "支持";
            case CONTRADICTS -> "反證";
            case CONTEXT -> "背景";
        };
    }

    private static String displayStatus(PlayerHypothesisStatus status) {
        return switch (status) {
            case OPEN -> "待觀察";
            case SUPPORTED -> "玩家認為受支持";
            case CONFIRMED -> "玩家認為已確認";
            case REFUTED -> "玩家認為已反證";
            case MISLEADING -> "玩家認為可能誤導";
            case INVALIDATED -> "玩家已標記失效";
        };
    }
}
