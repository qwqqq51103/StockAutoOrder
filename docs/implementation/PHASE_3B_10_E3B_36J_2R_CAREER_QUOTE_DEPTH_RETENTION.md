# Phase 3B.10 E3B.36J.2R：Career slot-9 raw／summary 保留

## Phase ID 與狀態

`E3B.36J.2R-CAREER-QUOTE-DEPTH-RETENTION` — `IMPLEMENTED_WITH_RESIDUAL_RISK`。

Architecture Decision：[E3B.36J.2R Career slot-9 raw/summary retention](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3b36j2r-career-slot-9-rawsummary-retention)。

## Goal

在不改來源序號、引用意義或保留既有 raw 資料的前提下，讓 Career slot 9 能以版本化格式表示完整 raw quote/depth rows 與符合已採納 eligibility 的舊摘要；Career storage 仍保持關閉。

## Dependencies

- E3B.36J.2 quote/depth source owner 與其現有序號/high-water。
- E3B.36J.3B.1–.4 consumer provenance、E3B.36K quote/activity、research/reference 與 decision-input reconciliation。
- E3C.8 same-bytes single-target diagnostic；E3C.9 all-owner source evidence 仍未關閉。
- 使用者已採納：最近 30 個交易日 raw、較舊且確定未引用/未供決策的合資格資料每 60 logical ticks 摘要、encoded/decoded whole-envelope 上限 128/256 MiB。

## In Scope

- 增加 slot-9 revisioned raw row／summary segment 資料表示；保留 baseline、穩定 producer sequence 與 high-water。
- Summary segment 保存來源、來源 sequence 範圍、交易日與 logical-tick 桶、筆數、首末及極值；每個來源 sequence 在 raw 或不重疊 summary coverage 中恰有一個表示。
- Capture day 為 D 時，只有 `sourceDay <= D - 30` 的 rows 可進 summary。60-tick 桶以 `(sourceDay, floor(simulationTick / 60))` 對齊絕對 Career tick 0，區間為 `[60k, 60(k+1))`；不得跨日、raw row、sequence gap 或不合格 row。
- Summary 至少含兩筆連續 rows，operation kind 必須完全相同且僅為 `ORDER_ACCEPTANCE` 或 `ORDER_CANCELLATION`；quote price raw bits、完整 `PublicMarketOrderBookFacts` 與完整 retail top-five depth 必須逐欄相同。只有正面證明無 research、G-06、actor decision/query receipt 或其他 exact source reference 時才合格；baseline、trade/mixed、重要語義不明、引用狀態不明或來源不明均保留 raw。因同一段內 display 完全相同，其首末與各 display field extrema 均等於代表值。
- 每個 summary-covered source sequence 保留緊湊 link metadata：原 sequence、完整 lifecycle stamp、operation kind、first/last activity sequence、依序 activity kinds。與 slot 8 的 exact activity link 對帳逐 sequence 比較此原生 metadata；不得從 slot 8 反造 quote/depth link。
- 所有 lookup／36K reconciliation 從 list-index 改為穩定 source sequence lookup；summary 不可用作 raw evidence/reference。
- 更新 slot-9 snapshot revision、inner binary schema、typed-envelope slot codec revision、registry、same-cut candidate reconciliation 及 quarantined restore/readback。
- Legacy slot-9 codec/schema bytes fail closed。Career storage 尚未開啟，無已支援的使用者存檔需要 migration；新診斷從現行 raw source owner 重新擷取，不宣稱跨版本存檔相容。
- 摘要只在 detached capture 產生；不變更 active source owner，不裁切 slot 8 activity、交易、G-06、研究 evidence 或 actor decision history。

## Out of Scope

- Career save/load、storage capability、Windows durability、repository I/O、commit ambiguity、generation rebase、publication 或 producer admission。
- Slot 8 activity summary/eviction；摘要 policy 明確不適用於 activity events。
- Live heap compaction。slot 8、slot 9 nested query-history 與 active source arrays 的 long-session heap growth 仍須後續獨立處理。
- 改變 30 日、60 logical tick、128 MiB 或 256 MiB 的已採納數值。
- Legacy/Sandbox 行為、策略、撮合、公開 query/API 與 UI。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistorySnapshot.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistoryBinaryCodec.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistoryOwner.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerPublicIntelligenceQuoteDepthSourceRestoreBridge.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/career/CareerTypedEnvelope.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/career/CareerTypedOwnerCodecRegistry.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：source lookup、reference reconciliation 與 same-byte candidate。
- Slot 9 only: current snapshot revision 2 → revision 3; inner binary schema 1 → 2; typed-envelope slot codec 1 → 2. Outer envelope revision stays 3 unless the framing itself changes.

## Acceptance Criteria

1. Baseline/high-water 與 source producer sequence 不變；從 baseline 後每個 sequence 恰有一個 raw row 或一個 summary segment coverage，無重疊、缺洞、重新編號或改 baseline。
2. 最新 30 個交易日和所有 pinned/decision-used/important/unknown-provenance rows 原樣保留 raw；只有明確 eligible rows 進 60-tick summaries。
3. Summary 僅涵蓋同一交易日、同一 `[60k,60(k+1))` 桶內至少兩筆連續合格 duplicate rows；保留來源一對一 coverage、count、display first/last/extrema 及每筆原始 activity-link metadata。raw row 中斷時分段，不吞掉 raw row。
4. Research/evidence/decision/query reference 只能解析到同一 Career/generation 的 raw source row；query-history、36I depth receipts、Kevin/Retail deliveries 等所有 exact reference row 必須 pinned raw。summary 覆蓋的 source identity 不能被當成原始 evidence。任何 unknown reference 保持 raw 或使 summary classification 為 UNKNOWN。
5. slot 8 exact activity-link join 對 baseline/raw row/summary link metadata 均逐 sequence 核對 sequence、kind、lifecycle stamp；未知 link coverage 時禁止摘要。新版重新 encode 的來源覆蓋可讀回驗證。Legacy codec/schema、malformed ranges、duplicate/overlap/gap、錯誤高水位或摘要/引用衝突一律 fail closed。
6. 同 bytes detached restore 對 slot 9 執行精確 readback；全 envelope 上限維持 128 MiB encoded／256 MiB decoded，超限拒絕而不刪除來源資料。
7. Slot 8 完整活動歷史與所有既有 failure/UNKNOWN gates 不變；link metadata 仍為 O(n)，不宣稱 live heap 有界。`CareerStorageCapability` 仍為 `UNSUPPORTED`，不宣稱可存讀或跨程序續玩。

## Test Strategy／Expected Evidence

- Production `mvn -q -DskipTests compile`。
- 獨立窄幅 review：raw/summary coverage、stable sequence lookup、reference eligibility、legacy raw decode、codec bounds、同 bytes restore/readback、舊 slot 8/Legacy/Sandbox 相容路徑。
- 依目前使用者要求不新增或執行 tests；不得以靜態 compile/review 宣稱成功動態 round-trip 或容量證明。E3C.9 另行要求的動態成功/失敗 gates 保持分離。

## Risks／Rollback

- 摘要或緊湊 link metadata 若不足以重建所需歷史投影／exact slot-8 join，該 rows 必須維持 raw。
- Capture-time compaction 不會回收 live owner 的已用 heap；不能宣稱長局 memory 有界。
- Rollback 停止新 summary 產生並保留新版 reader；不可將已摘要 payload 降版成舊 raw-prefix 格式，也不可從 summary 反造原始 rows。

## Open Questions／Stop Conditions

產品數值已核准，無待決產品問題。若 consumer/reference roster 不完整、某一來源 lookup 仍假設 sequence 等於 list index、summary 無法保持來源一對一覆蓋、或需要修改 slot 8/其他 owner semantics，停止該部分並重新開啟 ADR。

## Implementer Boundary

僅修改 slot 9 私有 schema/codec、穩定序號 lookup、來源 eligibility reconciliation 與隔離 restore/readback。不可接正式 storage、改 slot 8、改其他 owners、放開 Career latch、實作 live compaction 或 UI。

## Implementation Evidence

- 已加入 revision 3 raw/summary snapshot、schema 2 binary codec、slot 9 codec revision 2 與 restore projection mapping revision 2。舊 slot-9 schema/codec 仍 fail closed。
- Detached envelope capture 只在 activity/current/prior reference coverage 已知且 exact 時分類摘要資格；query-history、36I current/prior depth receipts 與 Kevin/Retail delivery source sequences 會 pinned raw。無法證明時保留 raw。
- 序號查找改用 raw source sequence；slot 8 exact activity-link 對帳改核對每筆 raw record 或 summary link metadata。同 bytes source comparison 逐 sequence 核對 display 與 link metadata。複審時另找到 4 處重建 receipt coverage 仍用 list index；已改為 `rawRecord(sequence)`，缺少 raw source 時回 `UNKNOWN`。
- 最新 `mvn -q -DskipTests compile` 通過。獨立窄幅 review 與修正後 re-review 均無 P0–P3，最終 `PASS`。未新增或執行 tests，未呼叫 continuation diagnostic；dynamic round-trip、malformed payload、容量限制與 128/256 MiB 邊界未驗。
- `CareerStorageCapability` 仍為 `UNSUPPORTED`；此 capture-time compaction 不回收 live heap，也不啟用 Career save/load/續玩。E3C.9 的 same-bytes 動態 gate 與 all-owner source closure 仍獨立未完成。
