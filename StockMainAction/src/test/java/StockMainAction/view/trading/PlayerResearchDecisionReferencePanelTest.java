package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerResearchEvidenceSnapshot;
import StockMainAction.application.research.PlayerResearchEvidenceView;
import StockMainAction.application.research.PlayerResearchHypothesisView;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class PlayerResearchDecisionReferencePanelTest {
    @Test
    public void rendersPlayerTextAndEvidenceAsPlainTextWithFreshnessMarkers() throws Exception {
        PlayerResearchDecisionReferencePanel[] panel = new PlayerResearchDecisionReferencePanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchDecisionReferencePanel();
            panel[0].apply(hypothesis("<html><b>散戶</b></html>",
                    "假設文字 <img src=x>",
                    List.of(evidence(PlayerEvidenceRole.SUPPORTS, 1L, false, false),
                            evidence(PlayerEvidenceRole.CONTRADICTS, 2L, true, false),
                            evidence(PlayerEvidenceRole.CONTEXT, 3L, true, true))), true);
        });

        SwingUtilities.invokeAndWait(() -> {
            String content = panel[0].contentForTest().getText();
            assertTrue(panel[0].headingForTest().getText().contains("不是系統認證"));
            assertTrue(panel[0].freshnessForTest().getText().contains("更新中"));
            assertTrue(content.contains("<html><b>散戶</b></html>"));
            assertTrue(content.contains("假設文字 <img src=x>"));
            assertTrue(content.contains("支持 1／反證 1／背景 1"));
            assertTrue(content.contains("玩家認為已確認"));
            assertTrue(content.contains("玩家註記：玩家註記 1"));
            assertTrue(content.contains("[摘要不完整]"));
            assertTrue(content.contains("[來源已離開目前保留範圍]"));
            assertTrue(content.contains("不會自動改變委託"));
            assertFalse(panel[0].contentForTest().isEditable());
        });

        SwingUtilities.invokeAndWait(() -> {
            panel[0].apply(hypothesis("目標", "新假設", List.of()), false);
            assertEquals("目標", panel[0].hypothesisForTest().target());
            assertFalse(panel[0].freshnessForTest().getText().contains("更新中"));
        });
    }

    private static PlayerResearchHypothesisView hypothesis(String target, String thesis,
            List<PlayerResearchEvidenceView> evidence) {
        return new PlayerResearchHypothesisView(new PlayerHypothesisId(5L, 9L),
                target, thesis, "整理筆記", 67, PlayerHypothesisStatus.CONFIRMED,
                "失效原因文字", 1L, 4L, evidence);
    }

    private static PlayerResearchEvidenceView evidence(PlayerEvidenceRole role, long sequence,
            boolean summaryComplete, boolean retained) {
        PlayerResearchEvidenceSnapshot source = new PlayerResearchEvidenceSnapshot(
                5L, sequence, "2330", PlayerPublicTransitionLayer.L1_MARKET_SIGNAL,
                "主動買賣訊號", PlayerPublicTransitionKind.ACTIVATED, sequence,
                "UP", SignalStrength.MODERATE, "成交變化公開摘要 " + sequence, summaryComplete);
        return new PlayerResearchEvidenceView(source, role, "玩家註記 " + sequence, retained);
    }
}
