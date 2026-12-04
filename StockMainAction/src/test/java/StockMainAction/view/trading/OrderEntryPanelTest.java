package StockMainAction.view.trading;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerResearchEvidenceSnapshot;
import StockMainAction.application.research.PlayerResearchEvidenceView;
import StockMainAction.application.research.PlayerResearchHypothesisView;
import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.model.intelligence.SignalStrength;
import java.awt.Component;
import java.awt.Container;
import java.awt.FontMetrics;
import java.util.List;
import java.util.Locale;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Save/load belongs to the application menu, while this panel owns trading only. */
public class OrderEntryPanelTest {
    @Test
    public void orderEntryHasNoSaveLoadControlsAndUsesPlayerFacingSubmitText() throws Exception {
        OrderEntryPanel[] panel = new OrderEntryPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new OrderEntryPanel(request -> { });
            panel[0].apply(snapshot());
        });
        String text = visibleText(panel[0]).toLowerCase(Locale.ROOT);
        assertFalse(text.contains("儲存"));
        assertFalse(text.contains("載入"));
        assertTrue(text.contains("送出買進委託"));
        JButton submit = findButton(panel[0], "demo-submit-order");
        assertNotNull(submit);
        assertTrue(submit.isEnabled());
        SwingUtilities.invokeAndWait(() -> panel[0].setBusy(true));
        assertFalse(submit.isEnabled());
        SwingUtilities.invokeAndWait(() -> panel[0].setBusy(false));
        assertTrue(submit.isEnabled());
    }

    @Test
    public void decisionReferenceSummaryIsPlayerOwnedAndViewOrClearNeverSubmitsAnOrder()
            throws Exception {
        OrderEntryPanel[] panel = new OrderEntryPanel[1];
        AtomicInteger orders = new AtomicInteger();
        AtomicInteger views = new AtomicInteger();
        AtomicInteger clears = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new OrderEntryPanel(new OrderEntryPanel.Listener() {
                @Override public void onOrder(OrderEntryPanel.OrderRequest request) {
                    orders.incrementAndGet();
                }
                @Override public void onViewDecisionReference() { views.incrementAndGet(); }
                @Override public void onClearDecisionReference() { clears.incrementAndGet(); }
            });
            panel[0].apply(snapshot());
            panel[0].setSize(330, 500);
            layoutRecursively(panel[0]);
            PlayerResearchHypothesisView hypothesis = hypothesisWithRoles();
            panel[0].applyDecisionResearch(hypothesis, true);
            String tooltip = panel[0].decisionReferenceLabelForTest().getToolTipText();
            assertTrue(tooltip.contains("研究參考（純文字）：標的：<html><b>相同標的長文字</b></html>"));
            assertTrue(tooltip.contains("假設：賣壓可能減弱並觀察回補資金是否增加"));
            assertTrue(tooltip.contains("筆記：玩家筆記"));
            assertTrue(tooltip.contains("支持 1／反證 1／背景 1"));
            assertTrue(tooltip.contains("玩家判斷"));
            assertFalse(BasicHTML.isHTMLString(tooltip));
            assertEquals(tooltip, panel[0].decisionReferenceLabelForTest()
                    .getAccessibleContext().getAccessibleDescription());
            assertEquals("研究資料更新中", panel[0].decisionReferenceLabelForTest().getText());
            panel[0].applyDecisionResearch(hypothesisWithRoles("大型賣方",
                    "賣壓可能減弱並觀察回補資金是否增加"), false);
            JLabel summary = panel[0].decisionReferenceLabelForTest();
            assertTrue(summary.getText().contains("大型…"));
            assertTrue(summary.getText().contains("／賣壓…"));
            assertTrue(summary.getText().contains("我判確71%"));
            assertTrue(summary.getText().contains("支1反1背1"));
            FontMetrics metrics = summary.getFontMetrics(summary.getFont());
            assertTrue("compact decision summary must remain visible at minimum order width: text="
                    + summary.getText() + ", labelWidth=" + summary.getWidth(),
                    metrics.stringWidth(summary.getText()) <= summary.getWidth());
            String firstHypothesisSummary = summary.getText();
            panel[0].applyDecisionResearch(hypothesisWithRoles("大型賣方",
                    "主力可能加大出貨"), false);
            assertFalse(firstHypothesisSummary.equals(summary.getText()));
            panel[0].viewDecisionReferenceButtonForTest().doClick();
            panel[0].clearDecisionReferenceButtonForTest().doClick();
            assertEquals(0, orders.get());
            assertEquals(1, views.get());
            assertEquals(1, clears.get());

            panel[0].applyDecisionResearch(null, false);
            assertFalse(panel[0].viewDecisionReferenceButtonForTest().isEnabled());
            assertFalse(panel[0].clearDecisionReferenceButtonForTest().isEnabled());
            String emptyDescription = panel[0].decisionReferenceLabelForTest()
                    .getAccessibleContext().getAccessibleDescription();
            assertEquals(panel[0].decisionReferenceLabelForTest().getToolTipText(), emptyDescription);
            assertFalse(emptyDescription.contains("大型賣方"));
            assertFalse(emptyDescription.contains("主力可能加大出貨"));
            assertFalse(emptyDescription.contains("玩家筆記"));
        });
    }

    private static String visibleText(Component component) {
        StringBuilder text = new StringBuilder();
        if (component instanceof JLabel label) text.append(label.getText()).append('\n');
        if (component instanceof JButton button) text.append(button.getText()).append('\n');
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) text.append(visibleText(child));
        }
        return text.toString();
    }

    private static JButton findButton(Component component, String name) {
        if (component instanceof JButton button && name.equals(button.getName())) return button;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JButton found = findButton(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void layoutRecursively(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) layoutRecursively(nested);
        }
    }

    private static FormalTradingViewSnapshot snapshot() {
        return new FormalTradingViewSnapshot(
                new FormalTradingViewSnapshot.SessionView(1, 1, 0, "台積電"),
                new FormalTradingViewSnapshot.MarketSummary(100, 99, 1, 1,
                        100, 10, 99, 20, 101, 20, 100, 100, 0.2, 50, 0.1),
                new FormalTradingViewSnapshot.PlayerAccount(10_000, 0, 10_000,
                        0, 0, 0, 10_000, 0),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private static PlayerResearchHypothesisView hypothesisWithRoles() {
        return hypothesisWithRoles("<html><b>相同標的長文字</b></html>",
                "賣壓可能減弱並觀察回補資金是否增加");
    }

    private static PlayerResearchHypothesisView hypothesisWithRoles(String target) {
        return hypothesisWithRoles(target, "賣壓可能減弱並觀察回補資金是否增加");
    }

    private static PlayerResearchHypothesisView hypothesisWithRoles(String target, String thesis) {
        return new PlayerResearchHypothesisView(new PlayerHypothesisId(3L, 1L),
                target, thesis, "玩家筆記", 71,
                PlayerHypothesisStatus.CONFIRMED, "", 1L, 2L,
                List.of(evidence(PlayerEvidenceRole.SUPPORTS, 1L),
                        evidence(PlayerEvidenceRole.CONTRADICTS, 2L),
                        evidence(PlayerEvidenceRole.CONTEXT, 3L)));
    }

    private static PlayerResearchEvidenceView evidence(PlayerEvidenceRole role, long sequence) {
        PlayerResearchEvidenceSnapshot source = new PlayerResearchEvidenceSnapshot(
                3L, sequence, "2330", PlayerPublicTransitionLayer.L1_MARKET_SIGNAL,
                "成交量", PlayerPublicTransitionKind.ACTIVATED, sequence, "UP",
                SignalStrength.MODERATE, "公開摘要 " + sequence, sequence != 1L);
        return new PlayerResearchEvidenceView(source, role, "玩家註記 " + sequence,
                sequence != 2L);
    }
}
