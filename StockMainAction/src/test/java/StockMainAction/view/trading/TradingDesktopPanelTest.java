package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.model.StockMarketModel;
import StockMainAction.application.research.PlayerHypothesisId;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.application.research.PlayerEvidenceRole;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.awt.Component;
import java.awt.Container;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Headless lifecycle evidence for the standalone composition root. */
public class TradingDesktopPanelTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void panelBindsDetachedSnapshotAndRebindsByGeneration() throws Exception {
        Path directory = temporaryFolder.newFolder("demo-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            runtime.runSimulationTick();
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            TradingDesktopPanel[] panel = new TradingDesktopPanel[1];
            SwingUtilities.invokeAndWait(() -> panel[0] = new TradingDesktopPanel(
                    runtime, new FormalTradingQueryFacade(runtime),
                    new FormalTradingCommandGateway(runtime, persistence)));

            long deadline = System.currentTimeMillis() + 2_000L;
            while (panel[0].latestSnapshot() == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(20L);
            }
            assertNotNull(panel[0].latestSnapshot());
            assertTrue(panel[0].latestSnapshot().toString().contains("CandleView"));
            assertTrue(panel[0].latestSnapshot().toString().indexOf("Belief") < 0);
            String playerText = visibleText(panel[0]);
            assertFalseContains(playerText, "Generation", "bindingEpoch", "projection", "runtime",
                    "K線 bucket", "Tick");

            panel[0].onPublished(null, null, runtime.currentGeneration().next());
            SwingUtilities.invokeAndWait(() -> { });
            assertEquals(1L, panel[0].bindingEpoch());
            panel[0].close();
            SwingUtilities.invokeAndWait(() -> { });
        }
    }

    @Test
    public void researchSuccessFeedbackDoesNotClaimAnOrderWasAccepted() throws Exception {
        Path directory = temporaryFolder.newFolder("research-feedback").toPath();
        try (StockMarketModel model = new StockMarketModel(43L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            TradingDesktopPanel[] panel = new TradingDesktopPanel[1];
            SwingUtilities.invokeAndWait(() -> panel[0] = new TradingDesktopPanel(
                    runtime, new FormalTradingQueryFacade(runtime),
                    new FormalTradingCommandGateway(runtime, persistence)));

            long deadline = System.currentTimeMillis() + 3_000L;
            while (panel[0].latestWorkspace() == null && System.currentTimeMillis() < deadline) {
                Thread.sleep(20L);
            }
            assertNotNull(panel[0].latestWorkspace());
            SwingUtilities.invokeAndWait(() -> {
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                assertTrue(research.createButtonForTest().isEnabled());
                research.createButtonForTest().doClick();
                research.targetFieldForTest().setText("公開市場賣方");
                research.thesisFieldForTest().setText("賣壓可能減弱");
                research.saveButtonForTest().doClick();
            });

            AtomicReference<String> status = new AtomicReference<>("");
            deadline = System.currentTimeMillis() + 3_000L;
            while (System.currentTimeMillis() < deadline) {
                SwingUtilities.invokeAndWait(() -> status.set(panel[0].statusBar().text()));
                if (status.get().contains("研究紀錄已更新")) break;
                Thread.sleep(20L);
            }
            assertTrue(status.get().contains("研究紀錄已更新"));
            assertTrue(status.get().contains("尚未送出委託"));
            assertFalse(status.get().contains("委託已接受"));

            SwingUtilities.invokeAndWait(panel[0]::close);
        }
    }

    @Test
    public void savedResearchCanInformButCannotSubmitManualOrderAndCanBeRevisedAfterward()
            throws Exception {
        Path directory = temporaryFolder.newFolder("research-decision-loop").toPath();
        try (StockMarketModel model = new StockMarketModel(44L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            for (int tick = 0; tick < 40; tick++) runtime.runSimulationTick();
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingCommandGateway gateway = new FormalTradingCommandGateway(runtime, persistence);
            assertEquals(FormalCommandStatus.SAVED,
                    gateway.save(runtime.currentGeneration(), "before-research", "研究前快照").status());
            TradingDesktopPanel[] panel = new TradingDesktopPanel[1];
            SwingUtilities.invokeAndWait(() -> panel[0] = new TradingDesktopPanel(
                    runtime, new FormalTradingQueryFacade(runtime),
                    gateway));
            await(() -> panel[0].latestWorkspace() != null, 5_000L);

            SwingUtilities.invokeAndWait(() -> {
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                research.createButtonForTest().doClick();
                research.targetFieldForTest().setText("公開市場賣方");
                research.thesisFieldForTest().setText("賣壓可能減弱");
                research.notesAreaForTest().setText("先觀察主動賣出變化");
                research.saveButtonForTest().doClick();
            });
            awaitOnEdt(() -> panel[0].playerResearchPanelForTest()
                    .carryButtonForTest().isEnabled(), 8_000L);

            SwingUtilities.invokeAndWait(() -> {
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                assertTrue(research.sourcesListForTest().getModel().getSize() > 0);
                research.sourcesListForTest().setSelectedIndex(0);
                research.evidenceRoleForTest().setSelectedItem(PlayerEvidenceRole.SUPPORTS);
                research.evidenceNoteAreaForTest().setText("觀察到的公開市場線索");
                research.attachButtonForTest().doClick();
            });
            awaitOnEdt(() -> {
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                return research.carryButtonForTest().isEnabled()
                        && research.selectedHypothesisForTest() != null
                        && research.selectedHypothesisForTest().evidence().size() == 1;
            }, 8_000L);

            var accountBeforeSelection = model.getUserInvestor().getAccount().snapshot();
            double priceBeforeSelection = model.getStock().getPrice();
            var playerOrdersBeforeSelection = panel[0].latestSnapshot().workingOrders();
            PlayerHypothesisId[] savedId = new PlayerHypothesisId[1];
            SwingUtilities.invokeAndWait(() -> {
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                savedId[0] = research.selectedHypothesisForTest().id();
                research.carryButtonForTest().doClick();
                assertEquals(savedId[0], panel[0].decisionResearchIdForTest());
                assertTrue(panel[0].orderEntryForTest().decisionReferenceLabelForTest()
                        .getText().contains("公…/賣…"));
                assertTrue(panel[0].orderEntryForTest().decisionReferenceLabelForTest()
                        .getToolTipText().contains("公開市場賣方"));
                assertTrue(panel[0].orderEntryForTest().decisionReferenceLabelForTest()
                        .getToolTipText().contains("賣壓可能減弱"));
                assertTrue(panel[0].orderEntryForTest().submitButtonForTest().isEnabled());
                panel[0].orderEntryForTest().viewDecisionReferenceButtonForTest().doClick();
                assertEquals("決策參考", panel[0].selectedDetailTabTitleForTest());
                assertTrue(panel[0].decisionReferencePanelForTest().contentForTest()
                        .getText().contains("賣壓可能減弱"));
                assertTrue(panel[0].decisionReferencePanelForTest().contentForTest()
                        .getText().contains("支持 1／反證 0／背景 0"));
                assertTrue(panel[0].decisionReferencePanelForTest().contentForTest()
                        .getText().contains("玩家註記：觀察到的公開市場線索"));
            });
            assertEquals(accountBeforeSelection, model.getUserInvestor().getAccount().snapshot());
            assertEquals(priceBeforeSelection, model.getStock().getPrice(), 0.0);
            assertEquals(playerOrdersBeforeSelection, panel[0].latestSnapshot().workingOrders());

            SwingUtilities.invokeAndWait(() -> {
                panel[0].orderEntryForTest().clearDecisionReferenceButtonForTest().doClick();
                assertEquals(null, panel[0].decisionResearchIdForTest());
                assertTrue(panel[0].orderEntryForTest().decisionReferenceLabelForTest()
                        .getText().contains("未帶入研究"));
                panel[0].playerResearchPanelForTest().carryButtonForTest().doClick();
            });
            assertEquals(playerOrdersBeforeSelection, panel[0].latestSnapshot().workingOrders());

            double limitPrice = priceBeforeSelection * 0.5;
            SwingUtilities.invokeAndWait(() -> {
                OrderEntryPanel entry = panel[0].orderEntryForTest();
                entry.buyButtonForTest().setSelected(true);
                entry.typeBoxForTest().setSelectedIndex(1);
                entry.quantityFieldForTest().setText("3");
                entry.priceFieldForTest().setText(Double.toString(limitPrice));
                entry.submitButtonForTest().doClick();
            });
            await(() -> panel[0].latestSnapshot() != null
                    && panel[0].latestSnapshot().workingOrders().stream().anyMatch(order ->
                            order.side() == OrderSide.BUY
                                    && order.orderType() == OrderType.LIMIT
                                    && order.originalVolume() == 3
                                    && Math.abs(order.price() - limitPrice) < 1e-9), 8_000L);

            assertEquals(playerOrdersBeforeSelection.size() + 1,
                    panel[0].latestSnapshot().workingOrders().size());
            String playerOrderId = panel[0].latestSnapshot().workingOrders().stream()
                    .filter(order -> order.side() == OrderSide.BUY
                            && order.orderType() == OrderType.LIMIT
                            && order.originalVolume() == 3
                            && Math.abs(order.price() - limitPrice) < 1e-9)
                    .map(StockMainAction.application.formal.FormalTradingViewSnapshot.WorkingOrder::orderId)
                    .findFirst().orElseThrow();
            runtime.runSimulationTick();
            long observationTick = runtime.currentModel().getTimeStep();
            await(() -> panel[0].latestWorkspace() != null
                    && panel[0].latestWorkspace().sourceTick() >= observationTick, 8_000L);
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(panel[0].selectDetailTabForTest("委託"));
                assertEquals("委託", panel[0].selectedDetailTabTitleForTest());
                assertTrue(panel[0].selectDetailTabForTest("成交"));
                assertEquals("成交", panel[0].selectedDetailTabTitleForTest());
                assertTrue(panel[0].selectDetailTabForTest("市場情報"));
                assertEquals("市場情報", panel[0].selectedDetailTabTitleForTest());
                assertTrue(panel[0].latestWorkspace().publicTransitionHistory().sourceTick()
                        >= observationTick);
                assertTrue(panel[0].selectDetailTabForTest("我的假設"));
            });
            int[] revisedCount = new int[1];
            SwingUtilities.invokeAndWait(() -> {
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                research.notesAreaForTest().setText("下單後觀察：委託仍在簿上");
                research.saveButtonForTest().doClick();
                revisedCount[0] = research.selectedHypothesisForTest().evidence().size();
            });
            await(() -> panel[0].latestWorkspace() != null
                    && panel[0].latestWorkspace().playerResearch().hypotheses().stream()
                            .filter(hypothesis -> hypothesis.id().equals(savedId[0]))
                            .anyMatch(hypothesis -> hypothesis.notes()
                                    .equals("下單後觀察：委託仍在簿上")), 8_000L);
            assertEquals(1, revisedCount[0]);
            assertTrue(panel[0].latestSnapshot().workingOrders().stream().anyMatch(order ->
                    order.orderId().equals(playerOrderId)));
            awaitOnEdt(() -> panel[0].decisionReferencePanelForTest().contentForTest()
                    .getText()
                    .contains("下單後觀察：委託仍在簿上"), 3_000L);

            assertEquals(FormalCommandStatus.ACCEPTED,
                    gateway.deleteHypothesis(runtime.currentGeneration(), savedId[0]).status());
            await(() -> panel[0].latestWorkspace() != null
                    && panel[0].latestWorkspace().playerResearch().hypotheses().stream()
                            .noneMatch(hypothesis -> hypothesis.id().equals(savedId[0])), 8_000L);
            awaitOnEdt(() -> panel[0].decisionResearchIdForTest() == null
                    && panel[0].orderEntryForTest().decisionReferenceLabelForTest()
                            .getText().contains("未帶入研究"), 3_000L);
            assertTrue(panel[0].latestSnapshot().workingOrders().stream().anyMatch(order ->
                    order.orderId().equals(playerOrderId)));

            SwingUtilities.invokeAndWait(panel[0]::close);
        }
    }

    @Test
    public void successfulLoadClearsASelectedDecisionResearchFromTheOldGeneration()
            throws Exception {
        Path directory = temporaryFolder.newFolder("research-decision-generation").toPath();
        try (StockMarketModel model = new StockMarketModel(45L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingCommandGateway gateway = new FormalTradingCommandGateway(runtime, persistence);
            SessionGeneration oldGeneration = runtime.currentGeneration();
            assertEquals(FormalCommandStatus.SAVED,
                    gateway.save(oldGeneration, "empty-research", "空研究快照").status());

            TradingDesktopPanel[] panel = new TradingDesktopPanel[1];
            SwingUtilities.invokeAndWait(() -> panel[0] = new TradingDesktopPanel(
                    runtime, new FormalTradingQueryFacade(runtime), gateway));
            await(() -> panel[0].latestWorkspace() != null, 5_000L);
            PlayerHypothesisId id = gateway.createHypothesis(oldGeneration,
                    "市場買方", "回補可能增加", "等待價格反應").value();
            await(() -> panel[0].latestWorkspace() != null
                    && panel[0].latestWorkspace().playerResearch().hypotheses().stream()
                            .anyMatch(hypothesis -> hypothesis.id().equals(id)), 8_000L);
            awaitOnEdt(() -> {
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                int selected = -1;
                for (int index = 0; index < research.hypothesesListForTest().getModel().getSize(); index++) {
                    if (id.equals(research.hypothesesListForTest().getModel().getElementAt(index).id())) {
                        selected = index;
                        break;
                    }
                }
                if (selected >= 0) research.hypothesesListForTest().setSelectedIndex(selected);
                return research.carryButtonForTest().isEnabled();
            }, 5_000L);
            SwingUtilities.invokeAndWait(() -> {
                panel[0].playerResearchPanelForTest().carryButtonForTest().doClick();
                assertEquals(id, panel[0].decisionResearchIdForTest());
            });

            assertEquals(FormalCommandStatus.LOADED,
                    gateway.load(oldGeneration, "empty-research",
                            runtime.researchDiscardToken()).status());
            await(() -> runtime.currentGeneration().value() == oldGeneration.value() + 1L
                    && panel[0].latestWorkspace() != null
                    && panel[0].latestWorkspace().generation() == runtime.currentGeneration().value(),
                    8_000L);
            awaitOnEdt(() -> panel[0].decisionResearchIdForTest() == null
                    && panel[0].orderEntryForTest().decisionReferenceLabelForTest()
                            .getText().contains("未帶入研究"), 3_000L);
            SwingUtilities.invokeAndWait(panel[0]::close);
        }
    }

    @Test
    public void clearingResearchReferenceCannotBypassPendingProjectionGate() throws Exception {
        Path directory = temporaryFolder.newFolder("research-clear-pending").toPath();
        try (StockMarketModel model = new StockMarketModel(46L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingCommandGateway gateway = new FormalTradingCommandGateway(runtime, persistence);
            SessionGeneration generation = runtime.currentGeneration();
            PlayerHypothesisId id = gateway.createHypothesis(generation,
                    "公開市場賣方", "賣壓可能減弱", "初始觀察").value();
            long initialRevision = runtime.researchDiscardToken().revision();

            TradingDesktopPanel[] panel = new TradingDesktopPanel[1];
            SwingUtilities.invokeAndWait(() -> panel[0] = new TradingDesktopPanel(
                    runtime, new FormalTradingQueryFacade(runtime), gateway));
            await(() -> panel[0].latestWorkspace() != null
                    && panel[0].latestWorkspace().playerResearch().revision() == initialRevision,
                    5_000L);
            SwingUtilities.invokeAndWait(() -> {
                panel[0].stopRefreshTimerForTest();
                PlayerResearchPanel research = panel[0].playerResearchPanelForTest();
                for (int index = 0; index < research.hypothesesListForTest().getModel().getSize(); index++) {
                    if (id.equals(research.hypothesesListForTest().getModel()
                            .getElementAt(index).id())) {
                        research.hypothesesListForTest().setSelectedIndex(index);
                        break;
                    }
                }
                assertTrue(research.carryButtonForTest().isEnabled());
                research.carryButtonForTest().doClick();
                assertEquals(id, panel[0].decisionResearchIdForTest());
            });

            assertEquals(FormalCommandStatus.ACCEPTED, gateway.updateHypothesis(generation, id,
                    "公開市場賣方", "賣壓可能減弱", "更新後觀察", 71,
                    StockMainAction.application.research.PlayerHypothesisStatus.SUPPORTED, "").status());
            long committedRevision = runtime.researchDiscardToken().revision();
            SwingUtilities.invokeAndWait(() -> {
                panel[0].markDecisionResearchProjectionPendingForTest(committedRevision);
                assertTrue(panel[0].decisionResearchPendingForTest());
                assertEquals("研究資料更新中", panel[0].orderEntryForTest()
                        .decisionReferenceLabelForTest().getText());

                panel[0].orderEntryForTest().clearDecisionReferenceButtonForTest().doClick();
                assertEquals(null, panel[0].decisionResearchIdForTest());
                assertTrue(panel[0].decisionResearchPendingForTest());
                panel[0].playerResearchPanelForTest().carryButtonForTest().doClick();
                assertEquals(null, panel[0].decisionResearchIdForTest());
                assertTrue(panel[0].decisionResearchPendingForTest());
            });

            panel[0].requestRefresh();
            await(() -> panel[0].latestWorkspace() != null
                    && panel[0].latestWorkspace().playerResearch().revision() == committedRevision,
                    5_000L);
            awaitOnEdt(() -> !panel[0].decisionResearchPendingForTest()
                    && panel[0].decisionResearchIdForTest() == null, 3_000L);
            SwingUtilities.invokeAndWait(panel[0]::close);
        }
    }

    private static void await(BooleanSupplier condition, long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(20L);
        }
        assertTrue("condition did not become true within " + timeoutMillis + "ms",
                condition.getAsBoolean());
    }

    private static void awaitOnEdt(BooleanSupplier condition, long timeoutMillis) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        AtomicBoolean result = new AtomicBoolean();
        while (System.currentTimeMillis() < deadline) {
            SwingUtilities.invokeAndWait(() -> result.set(condition.getAsBoolean()));
            if (result.get()) return;
            Thread.sleep(20L);
        }
        SwingUtilities.invokeAndWait(() -> result.set(condition.getAsBoolean()));
        assertTrue("EDT condition did not become true within " + timeoutMillis + "ms",
                result.get());
    }

    private static String visibleText(Component component) {
        StringBuilder text = new StringBuilder();
        if (component instanceof JLabel label) text.append(label.getText()).append('\n');
        if (component instanceof JTextArea area) text.append(area.getText()).append('\n');
        if (component instanceof JTextField field) text.append(field.getText()).append('\n');
        if (component instanceof JButton button) text.append(button.getText()).append('\n');
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) text.append(visibleText(child));
        }
        return text.toString();
    }

    private static void assertFalseContains(String text, String... forbidden) {
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        for (String value : forbidden) {
            assertTrue("player-facing UI unexpectedly contains " + value,
                    !lower.contains(value.toLowerCase(java.util.Locale.ROOT)));
        }
    }
}
