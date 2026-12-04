package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerResearchEvidenceOption;
import StockMainAction.application.research.PlayerResearchEvidenceSnapshot;
import StockMainAction.application.research.PlayerResearchEvidenceView;
import StockMainAction.application.research.PlayerResearchHypothesisView;
import StockMainAction.application.research.PlayerResearchWorkspaceView;
import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.persistence.session.SessionGeneration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class PlayerResearchPanelTest {
    @Test
    public void sameGenerationRefreshDoesNotOverwriteAnUnsubmittedEdit() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(new NoopListener());
            PlayerHypothesisId id = new PlayerHypothesisId(1L, 1L);
            panel[0].apply(workspace(1L, 1L, hypothesis(id, "公開對象", "原始推測")));
            panel[0].hypothesesListForTest().setSelectedIndex(0);
            panel[0].targetFieldForTest().setText("玩家尚未提交的修改");
            panel[0].apply(workspace(1L, 2L, hypothesis(id, "更新後對象", "更新後推測")));
        });

        SwingUtilities.invokeAndWait(() -> {
            assertEquals("玩家尚未提交的修改", panel[0].targetFieldForTest().getText());
            assertNotNull(panel[0].saveButtonForTest());
        });
    }

    @Test
    public void acceptedCreateSelectsTheNewHypothesisAfterRefresh() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        AtomicReference<PlayerHypothesisId> newId = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(new NoopListener());
            panel[0].apply(workspace(4L, 0L));
            panel[0].createButtonForTest().doClick();
            panel[0].targetFieldForTest().setText("散戶賣方");
            panel[0].thesisFieldForTest().setText("賣壓可能減弱");
            panel[0].saveButtonForTest().doClick();
            newId.set(new PlayerHypothesisId(4L, 8L));
            panel[0].commandCompleted(new FormalCommandResult<>(
                    FormalCommandStatus.ACCEPTED, new SessionGeneration(4L), newId.get(), "ACCEPTED"));
            panel[0].apply(workspace(4L, 1L, hypothesis(newId.get(), "散戶賣方", "賣壓可能減弱")));
        });
        SwingUtilities.invokeAndWait(() -> {
            JList<?> list = panel[0].hypothesesListForTest();
            assertEquals(0, list.getSelectedIndex());
            assertTrue(panel[0].targetFieldForTest().getText()
                    .contains("散戶"));
        });
    }

    @Test
    public void evidenceSelectionsSurviveRefreshAndEvidenceCommandsKeepDraft() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        RecordingListener listener = new RecordingListener();
        PlayerHypothesisId hypothesisId = new PlayerHypothesisId(5L, 1L);
        PlayerResearchEvidenceOption source8 = source(5L, 8L, "原始摘要");
        PlayerResearchEvidenceView attached7 = attached(5L, 7L, "既有證據");

        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(listener);
            panel[0].apply(workspace(5L, 1L,
                    List.of(hypothesis(hypothesisId, "市場賣方", "賣壓可能減弱",
                            List.of(attached7))),
                    List.of(source8)));
            panel[0].hypothesesListForTest().setSelectedIndex(0);
            panel[0].sourcesListForTest().setSelectedIndex(0);
            panel[0].evidenceListForTest().setSelectedIndex(0);

            panel[0].apply(workspace(5L, 2L,
                    List.of(hypothesis(hypothesisId, "市場賣方", "賣壓可能減弱",
                            List.of(attached(5L, 7L, "更新摘要")))),
                    List.of(source(5L, 8L, "更新中的公開摘要"))));

            assertEquals(8L, panel[0].sourcesListForTest().getSelectedValue().sequence());
            assertEquals(7L, panel[0].evidenceListForTest().getSelectedValue()
                    .source().sourceSequence());
            panel[0].targetFieldForTest().setText("尚未提交的對象草稿");
            panel[0].evidenceNoteAreaForTest().setText("支持這個假設");
            panel[0].attachButtonForTest().doClick();
            panel[0].commandCompleted(new FormalCommandResult<>(
                    FormalCommandStatus.ACCEPTED, new SessionGeneration(5L), null, "ACCEPTED"));
            panel[0].apply(workspace(5L, 3L,
                    List.of(hypothesis(hypothesisId, "市場賣方", "賣壓可能減弱",
                            List.of(attached(5L, 7L, "更新摘要"), attached(5L, 8L, "新證據")))),
                    List.of(source(5L, 8L, "更新中的公開摘要"))));

            assertEquals("尚未提交的對象草稿", panel[0].targetFieldForTest().getText());
            assertTrue(panel[0].hasUnsavedDraft());
            assertEquals(8L, listener.attachedSequence.get());
            assertEquals(7L, panel[0].evidenceListForTest().getSelectedValue()
                    .source().sourceSequence());
            panel[0].removeEvidenceButtonForTest().doClick();
            panel[0].commandCompleted(new FormalCommandResult<>(
                    FormalCommandStatus.ACCEPTED, new SessionGeneration(5L), null, "ACCEPTED"));
            panel[0].apply(workspace(5L, 4L,
                    List.of(hypothesis(hypothesisId, "市場賣方", "賣壓可能減弱",
                            List.of(attached(5L, 8L, "新證據")))),
                    List.of(source(5L, 8L, "更新中的公開摘要"))));

            assertEquals("尚未提交的對象草稿", panel[0].targetFieldForTest().getText());
            assertTrue(panel[0].hasUnsavedDraft());
            assertEquals(7L, listener.removedSequence.get());
            assertEquals(-1, panel[0].evidenceListForTest().getSelectedIndex());
        });
    }

    @Test
    public void sourceSelectionClearsWhenThatPublicSourceExpires() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        PlayerHypothesisId id = new PlayerHypothesisId(6L, 1L);
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(new NoopListener());
            panel[0].apply(workspace(6L, 1L, List.of(hypothesis(id, "對象", "推測")),
                    List.of(source(6L, 9L, "仍保留"))));
            panel[0].sourcesListForTest().setSelectedIndex(0);
            panel[0].apply(workspace(6L, 2L, List.of(hypothesis(id, "對象", "推測")),
                    List.of(source(6L, 10L, "新來源"))));

            assertEquals(-1, panel[0].sourcesListForTest().getSelectedIndex());
            assertTrue(!panel[0].attachButtonForTest().isEnabled());
        });
    }

    @Test
    public void successfulUpdateRetainsSelectionAndDisplaysCommittedValues() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        PlayerHypothesisId id = new PlayerHypothesisId(7L, 1L);
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(new NoopListener());
            panel[0].apply(workspace(7L, 1L, hypothesis(id, "舊對象", "舊推測")));
            panel[0].hypothesesListForTest().setSelectedIndex(0);
            panel[0].targetFieldForTest().setText("新對象");
            panel[0].thesisFieldForTest().setText("新推測");
            panel[0].saveButtonForTest().doClick();
            panel[0].commandCompleted(new FormalCommandResult<>(
                    FormalCommandStatus.ACCEPTED, new SessionGeneration(7L), null, "ACCEPTED"));
            panel[0].apply(workspace(7L, 2L, hypothesis(id, "新對象", "新推測")));

            assertEquals(0, panel[0].hypothesesListForTest().getSelectedIndex());
            assertEquals("新對象", panel[0].targetFieldForTest().getText());
            assertEquals("新推測", panel[0].thesisFieldForTest().getText());
        });
    }

    @Test
    public void generationChangeClearsUnsubmittedResearchDraft() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(new NoopListener());
            assertFalse(panel[0].createButtonForTest().isEnabled());
            panel[0].apply(workspace(8L, 0L));
            assertTrue(panel[0].createButtonForTest().isEnabled());
            panel[0].createButtonForTest().doClick();
            panel[0].targetFieldForTest().setText("場次草稿");
            assertTrue(panel[0].hasUnsavedDraft());
            panel[0].apply(workspace(9L, 0L));

            assertEquals("", panel[0].targetFieldForTest().getText());
            assertTrue(!panel[0].hasUnsavedDraft());
        });
    }

    @Test
    public void unrelatedCommandBusyCannotBeClearedByResearchCompletion() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        PlayerHypothesisId id = new PlayerHypothesisId(10L, 1L);
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(new NoopListener());
            panel[0].apply(workspace(10L, 1L, hypothesis(id, "原對象", "原推測")));
            panel[0].hypothesesListForTest().setSelectedIndex(0);
            panel[0].targetFieldForTest().setText("研究命令中的未提交修改");
            panel[0].saveButtonForTest().doClick();

            panel[0].setBusy(true);
            panel[0].commandCompleted(new FormalCommandResult<>(
                    FormalCommandStatus.REJECTED, new SessionGeneration(10L), null, "REJECTED"));

            assertTrue(!panel[0].targetFieldForTest().isEnabled());
            assertTrue(!panel[0].saveButtonForTest().isEnabled());
            assertTrue(panel[0].hasUnsavedDraft());
            panel[0].setBusy(false);
            assertTrue(panel[0].targetFieldForTest().isEnabled());
            assertEquals("研究命令中的未提交修改", panel[0].targetFieldForTest().getText());
        });
    }

    @Test
    public void evidenceNoteDraftSurvivesRefreshAndClearsAfterAttachOrGenerationChange()
            throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        PlayerHypothesisId id = new PlayerHypothesisId(11L, 1L);
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(new NoopListener());
            panel[0].apply(workspace(11L, 1L,
                    List.of(hypothesis(id, "市場賣方", "賣壓可能減弱")),
                    List.of(source(11L, 12L, "公開轉折"))));
            panel[0].hypothesesListForTest().setSelectedIndex(0);
            panel[0].sourcesListForTest().setSelectedIndex(0);
            panel[0].evidenceNoteAreaForTest().setText("先前支持證據");
            assertTrue(panel[0].hasUnsavedDraft());

            panel[0].apply(workspace(11L, 2L,
                    List.of(hypothesis(id, "市場賣方", "賣壓可能減弱")),
                    List.of(source(11L, 12L, "更新後的公開轉折"))));
            assertEquals("先前支持證據", panel[0].evidenceNoteAreaForTest().getText());

            panel[0].attachButtonForTest().doClick();
            panel[0].commandCompleted(new FormalCommandResult<>(
                    FormalCommandStatus.ACCEPTED, new SessionGeneration(11L), null, "ACCEPTED"));
            assertEquals("", panel[0].evidenceNoteAreaForTest().getText());
            assertTrue(!panel[0].hasUnsavedDraft());

            panel[0].evidenceNoteAreaForTest().setText("載入前的註記");
            panel[0].clearForGeneration(12L);
            assertEquals("", panel[0].evidenceNoteAreaForTest().getText());
            assertTrue(!panel[0].hasUnsavedDraft());
            assertTrue(!panel[0].createButtonForTest().isEnabled());
        });
    }

    @Test
    public void carryRequiresSavedSelectionAndEmitsOnlyTheSelectedHypothesisId() throws Exception {
        PlayerResearchPanel[] panel = new PlayerResearchPanel[1];
        RecordingCarryListener listener = new RecordingCarryListener();
        PlayerHypothesisId id = new PlayerHypothesisId(12L, 4L);
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PlayerResearchPanel(listener);
            panel[0].apply(workspace(12L, 1L,
                    List.of(hypothesis(id, "公開賣方", "賣壓可能減弱")),
                    List.of(source(12L, 9L, "公開賣壓變化"))));
            panel[0].hypothesesListForTest().setSelectedIndex(0);
            panel[0].sourcesListForTest().setSelectedIndex(0);
            assertTrue(panel[0].carryButtonForTest().isEnabled());

            panel[0].evidenceNoteAreaForTest().setText("尚未提交的證據註記");
            assertTrue(panel[0].hasUnsavedDraft());
            assertFalse(panel[0].carryButtonForTest().isEnabled());
            panel[0].carryButtonForTest().doClick();
            assertEquals(null, listener.carriedId.get());

            panel[0].attachButtonForTest().doClick();
            panel[0].commandCompleted(new FormalCommandResult<>(
                    FormalCommandStatus.ACCEPTED, new SessionGeneration(12L), null, "ACCEPTED"));
            assertFalse(panel[0].hasUnsavedDraft());
            panel[0].carryButtonForTest().doClick();
            assertEquals(id, listener.carriedId.get());

            panel[0].createButtonForTest().doClick();
            panel[0].targetFieldForTest().setText("未保存的新假設");
            assertFalse(panel[0].carryButtonForTest().isEnabled());
            panel[0].carryButtonForTest().doClick();
            assertEquals(id, listener.carriedId.get());
        });
    }

    private static PlayerResearchWorkspaceView workspace(long generation, long revision,
            PlayerResearchHypothesisView... hypotheses) {
        return new PlayerResearchWorkspaceView(generation, revision, revision,
                List.of(hypotheses), List.of());
    }

    private static PlayerResearchWorkspaceView workspace(long generation, long revision,
            List<PlayerResearchHypothesisView> hypotheses,
            List<PlayerResearchEvidenceOption> sources) {
        return new PlayerResearchWorkspaceView(generation, revision, revision,
                hypotheses, sources);
    }

    private static PlayerResearchHypothesisView hypothesis(PlayerHypothesisId id,
            String target, String thesis) {
        return hypothesis(id, target, thesis, List.of());
    }

    private static PlayerResearchHypothesisView hypothesis(PlayerHypothesisId id,
            String target, String thesis, List<PlayerResearchEvidenceView> evidence) {
        return new PlayerResearchHypothesisView(id, target, thesis, "", 50,
                PlayerHypothesisStatus.OPEN, "", 0L, 0L, evidence);
    }

    private static PlayerResearchEvidenceOption source(long generation, long sequence,
            String summary) {
        return new PlayerResearchEvidenceOption(generation, sequence, "2330",
                PlayerPublicTransitionLayer.L1_MARKET_SIGNAL, "成交量",
                PlayerPublicTransitionKind.ACTIVATED, sequence, "UP", SignalStrength.MODERATE,
                summary, true);
    }

    private static PlayerResearchEvidenceView attached(long generation, long sequence,
            String note) {
        return new PlayerResearchEvidenceView(new PlayerResearchEvidenceSnapshot(generation,
                sequence, "2330", PlayerPublicTransitionLayer.L1_MARKET_SIGNAL, "成交量",
                PlayerPublicTransitionKind.ACTIVATED, sequence, "UP", SignalStrength.MODERATE,
                "公開摘要 " + sequence, true), PlayerEvidenceRole.SUPPORTS, note, true);
    }

    private static class NoopListener implements PlayerResearchPanel.Listener {
        @Override public void onCreate(String target, String thesis, String notes) { }
        @Override public void onUpdate(PlayerHypothesisId id, String target, String thesis,
                String notes, int confidence, PlayerHypothesisStatus status, String reason) { }
        @Override public void onDelete(PlayerHypothesisId id) { }
        @Override public void onAttachEvidence(PlayerHypothesisId id,
                StockMainAction.application.research.PlayerResearchEvidenceOption source,
                StockMainAction.application.research.PlayerEvidenceRole role, String note) { }
        @Override public void onRemoveEvidence(PlayerHypothesisId id,
                StockMainAction.application.research.PlayerResearchEvidenceView evidence) { }
    }

    private static final class RecordingListener extends NoopListener {
        private final AtomicLong attachedSequence = new AtomicLong(-1L);
        private final AtomicLong removedSequence = new AtomicLong(-1L);

        @Override public void onAttachEvidence(PlayerHypothesisId id,
                PlayerResearchEvidenceOption source, PlayerEvidenceRole role, String note) {
            attachedSequence.set(source.sequence());
        }

        @Override public void onRemoveEvidence(PlayerHypothesisId id,
                PlayerResearchEvidenceView evidence) {
            removedSequence.set(evidence.source().sourceSequence());
        }
    }

    private static final class RecordingCarryListener extends NoopListener {
        private final AtomicReference<PlayerHypothesisId> carriedId = new AtomicReference<>();

        @Override public void onCarryToDecision(PlayerHypothesisId id) {
            carriedId.set(id);
        }
    }
}
