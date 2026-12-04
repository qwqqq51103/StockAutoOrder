package StockMainAction.application.research;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.application.intelligence.PlayerPublicAttribution;
import StockMainAction.application.intelligence.PlayerPublicDirection;
import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.application.intelligence.PlayerPublicTransitionRecord;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.core.OrderSide;
import java.util.List;
import org.junit.Test;

public class PlayerResearchNotebookTest {
    @Test
    public void playerCanKeepWrongJudgmentAndDetachedEvidenceAfterSourceExpires() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(7L);
        PlayerHypothesisId id = notebook.create("某類資金", "可能持續承接", "Tick 12 留意量價", 12);
        PlayerPublicTransitionRecord source = source(7L, 1L, "交易量增加");
        PlayerResearchEvidenceSnapshot snapshot = notebook.snapshotSource(source, "2330");
        notebook.attach(id, snapshot, PlayerEvidenceRole.SUPPORTS, "我認為是吸收賣壓", 13);
        notebook.update(id, "某類資金", "可能持續承接", "後續成交沒有延續", 22,
                PlayerHypothesisStatus.REFUTED, "Tick 14 後承接消失", 14);

        var withSource = notebook.snapshot(14, "2330", List.of(source));
        assertEquals(PlayerHypothesisStatus.REFUTED, withSource.hypotheses().get(0).status());
        assertEquals(22, withSource.hypotheses().get(0).confidence());
        assertTrue(withSource.hypotheses().get(0).evidence().get(0).sourceCurrentlyRetained());
        assertEquals("我認為是吸收賣壓", withSource.hypotheses().get(0).evidence().get(0).note());

        var afterExpiry = notebook.snapshot(15, "2330", List.of());
        assertFalse(afterExpiry.hypotheses().get(0).evidence().get(0).sourceCurrentlyRetained());
        assertEquals(snapshot, afterExpiry.hypotheses().get(0).evidence().get(0).source());
    }

    @Test
    public void validatesUnicodeCodePointLimitsAndDuplicateEvidence() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(1L);
        String tooLongTarget = "😀".repeat(PlayerResearchNotebook.MAX_TARGET_CODE_POINTS + 1);
        assertIllegalArgument(() -> notebook.create(tooLongTarget, "推測", "", 0));

        PlayerHypothesisId id = notebook.create("大戶", "賣壓可能減少", "", 0);
        PlayerResearchEvidenceSnapshot source = notebook.snapshotSource(source(1L, 2L, "量縮"), "2330");
        notebook.attach(id, source, PlayerEvidenceRole.CONTEXT, "", 1);
        assertIllegalArgument(() -> notebook.attach(id, source,
                PlayerEvidenceRole.SUPPORTS, "", 1));
        assertIllegalArgument(() -> notebook.attach(id,
                notebook.snapshotSource(source(2L, 3L, "錯場次"), "2330"),
                PlayerEvidenceRole.SUPPORTS, "", 1));
    }

    @Test
    public void sourceSummaryIsBoundedAndMarksTruncation() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(1L);
        List<PlayerPublicTransitionRecord.PlayerPublicEvidence> evidence = java.util.stream.IntStream
                .range(0, 16)
                .mapToObj(index -> new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                        "K" + index, "值".repeat(100)))
                .toList();
        PlayerPublicTransitionRecord source = new PlayerPublicTransitionRecord(1L, 3L,
                PlayerPublicTransitionLayer.L1_MARKET_SIGNAL, "交易量", 
                PlayerPublicTransitionKind.CHANGED, 4L, 2L, null,
                PlayerPublicDirection.UP, SignalStrength.STRONG,
                PlayerPublicAttribution.NOT_APPLICABLE, evidence);

        var option = notebook.snapshot(4L, "2330", List.of(source)).availableEvidence().get(0);
        assertFalse(option.summaryComplete());
        assertEquals(PlayerResearchNotebook.MAX_SOURCE_SUMMARY_CODE_POINTS,
                option.summary().codePointCount(0, option.summary().length()));
    }

    @Test
    public void sourceChoicesAreBoundedToTheTwentyNewestRetainedTransitions() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(1L);
        List<PlayerPublicTransitionRecord> retained = java.util.stream.LongStream.rangeClosed(1L, 25L)
                .mapToObj(sequence -> source(1L, sequence, "來源" + sequence))
                .toList();
        var options = notebook.snapshot(12L, "2330", retained).availableEvidence();
        assertEquals(PlayerResearchNotebook.MAX_SOURCE_OPTIONS, options.size());
        assertEquals(25L, options.get(0).sequence());
        assertEquals(6L, options.get(options.size() - 1).sequence());
    }

    @Test
    public void refusesHypothesisOverflowWithoutEvictingExistingResearch() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(2L);
        for (int i = 0; i < PlayerResearchNotebook.MAX_HYPOTHESES; i++) {
            notebook.create("對象" + i, "推測內容", "", i);
        }
        assertIllegalArgument(() -> notebook.create("超額", "推測內容", "", 65));
        assertEquals(PlayerResearchNotebook.MAX_HYPOTHESES,
                notebook.snapshot(65, "2330", List.of()).hypotheses().size());
    }

    @Test
    public void enforcesEvidenceNoteAndPerHypothesisEvidenceCapacity() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(3L);
        PlayerHypothesisId id = notebook.create("某類買方", "可能持續買進", "", 0);
        assertIllegalArgument(() -> notebook.attach(id,
                notebook.snapshotSource(source(3L, 1L, "量增"), "2330"),
                PlayerEvidenceRole.CONTEXT, "註".repeat(501), 1));
        for (int index = 1; index <= PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS; index++) {
            notebook.attach(id,
                    notebook.snapshotSource(source(3L, index, "來源" + index), "2330"),
                    PlayerEvidenceRole.CONTEXT, "", index);
        }
        assertIllegalArgument(() -> notebook.attach(id,
                notebook.snapshotSource(source(3L, 33L, "超額"), "2330"),
                PlayerEvidenceRole.CONTEXT, "", 40));
        assertEquals(PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS,
                notebook.snapshot(40L, "2330", List.of()).hypotheses().get(0).evidence().size());
    }

    @Test
    public void rejectedUpdateLeavesTheWholeHypothesisAndRevisionUnchanged() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(4L);
        PlayerHypothesisId id = notebook.create("市場賣方", "賣壓可能減少", "原始筆記", 5L);
        var before = notebook.snapshot(5L, "2330", List.of());

        assertIllegalArgument(() -> notebook.update(id, "新對象", "", "新筆記", 80,
                PlayerHypothesisStatus.SUPPORTED, "新原因", 6L));

        assertEquals(before, notebook.snapshot(5L, "2330", List.of()));
        assertEquals(before.revision(), notebook.revision());
    }

    @Test
    public void privateTradeEvidenceIsDetachedRetainedAndSharesTheEvidenceLimit() {
        PlayerResearchNotebook notebook = new PlayerResearchNotebook(8L);
        PlayerHypothesisId id = notebook.create("本人交易", "執行後觀察反應", "", 1L);
        for (int index = 1; index < PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS; index++) {
            notebook.attach(id, notebook.snapshotSource(source(8L, index, "公開" + index), "2330"),
                    PlayerEvidenceRole.CONTEXT, "", index + 1L);
        }
        PlayerResearchTradeEvidenceOption option = tradeOption(8L, "fill-1", "counterparty");
        PlayerResearchTradeEvidenceSnapshot snapshot =
                PlayerResearchTradeEvidenceSnapshot.from(option);
        long beforeAttach = notebook.revision();
        notebook.attachPlayerTradeEvidence(id, snapshot, PlayerEvidenceRole.CONTRADICTS,
                "下單後價格沒有延續", 40L);
        assertEquals(beforeAttach + 1L, notebook.revision());

        var retained = notebook.snapshot(40L, "2330", List.of(), List.of(option));
        var attached = retained.hypotheses().get(0).playerTradeEvidence().get(0);
        assertEquals(snapshot, attached.source());
        assertTrue(attached.sourceCurrentlyRetained());
        assertEquals(1 + PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS - 1,
                retained.hypotheses().get(0).evidence().size()
                        + retained.hypotheses().get(0).playerTradeEvidence().size());
        assertIllegalArgument(() -> notebook.attach(id,
                notebook.snapshotSource(source(8L, 99L, "超額"), "2330"),
                PlayerEvidenceRole.CONTEXT, "", 41L));
        assertIllegalArgument(() -> notebook.attachPlayerTradeEvidence(id, snapshot,
                PlayerEvidenceRole.SUPPORTS, "", 41L));

        var expired = notebook.snapshot(42L, "2330", List.of(), List.of());
        assertFalse(expired.hypotheses().get(0).playerTradeEvidence().get(0)
                .sourceCurrentlyRetained());
        assertEquals(snapshot, expired.hypotheses().get(0).playerTradeEvidence().get(0).source());
        long beforeRemove = notebook.revision();
        notebook.removePlayerTradeEvidence(id, 8L, "fill-1", 43L);
        assertEquals(beforeRemove + 1L, notebook.revision());
        assertTrue(notebook.snapshot(43L, "2330", List.of()).hypotheses().get(0)
                .playerTradeEvidence().isEmpty());
    }

    @Test
    public void playerTradeCounterpartyLabelsAreBoundedAndNeverPromotedToIdentity() {
        var unknown = tradeOption(1L, "unknown", "未記錄身分");
        var legacyUnknown = tradeOption(1L, "legacy", "未記錄身分（舊資料）");
        var blank = tradeOption(1L, "blank", "   ");
        var truncated = tradeOption(1L, "long",
                "😀".repeat(PlayerResearchTradeEvidenceOption.MAX_COUNTERPARTY_LABEL_CODE_POINTS + 3));
        var boundaryWhitespace = tradeOption(1L, "boundary",
                "甲".repeat(PlayerResearchTradeEvidenceOption.MAX_COUNTERPARTY_LABEL_CODE_POINTS - 1)
                        + " 乙");
        var boundaryFallback = tradeOption(1L, "fallback-boundary",
                "未記錄身分" + " ".repeat(
                        PlayerResearchTradeEvidenceOption.MAX_COUNTERPARTY_LABEL_CODE_POINTS)
                        + "乙");
        var unverified = tradeOption(1L, "named", "主力甲");

        assertEquals(PlayerTradeCounterpartyLabelStatus.UNKNOWN, unknown.counterpartyLabelStatus());
        assertEquals(PlayerTradeCounterpartyLabelStatus.UNKNOWN, legacyUnknown.counterpartyLabelStatus());
        assertEquals(PlayerTradeCounterpartyLabelStatus.UNKNOWN, blank.counterpartyLabelStatus());
        assertEquals(PlayerTradeCounterpartyLabelStatus.UNVERIFIED_TRUNCATED,
                truncated.counterpartyLabelStatus());
        assertEquals(PlayerResearchTradeEvidenceOption.MAX_COUNTERPARTY_LABEL_CODE_POINTS,
                truncated.counterpartyLabel().codePointCount(0, truncated.counterpartyLabel().length()));
        assertEquals(PlayerTradeCounterpartyLabelStatus.UNVERIFIED_TRUNCATED,
                boundaryWhitespace.counterpartyLabelStatus());
        assertEquals(PlayerResearchTradeEvidenceOption.MAX_COUNTERPARTY_LABEL_CODE_POINTS - 1,
                boundaryWhitespace.counterpartyLabel().codePointCount(
                        0, boundaryWhitespace.counterpartyLabel().length()));
        assertEquals("未記錄身分", boundaryFallback.counterpartyLabel());
        assertEquals(PlayerTradeCounterpartyLabelStatus.UNVERIFIED_TRUNCATED,
                boundaryFallback.counterpartyLabelStatus());
        assertEquals(PlayerTradeCounterpartyLabelStatus.UNVERIFIED,
                unverified.counterpartyLabelStatus());
    }

    private static PlayerPublicTransitionRecord source(long generation, long sequence, String value) {
        return new PlayerPublicTransitionRecord(generation, sequence,
                PlayerPublicTransitionLayer.L1_MARKET_SIGNAL, value,
                PlayerPublicTransitionKind.ACTIVATED, 12L, 11L, null,
                PlayerPublicDirection.UP, SignalStrength.MODERATE,
                PlayerPublicAttribution.NOT_APPLICABLE,
                List.of(new PlayerPublicTransitionRecord.PlayerPublicEvidence("sample", "count=3")));
    }

    private static PlayerResearchTradeEvidenceOption tradeOption(
            long generation, String id, String counterparty) {
        return PlayerResearchTradeEvidenceOption.capture(generation, id, "2330", OrderSide.BUY,
                100.0, 2, 9L, counterparty);
    }

    private static void assertIllegalArgument(Runnable action) {
        try {
            action.run();
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected input or capacity rejection
        }
    }
}
