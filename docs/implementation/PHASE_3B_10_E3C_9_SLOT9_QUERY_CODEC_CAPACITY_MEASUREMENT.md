# Phase 3B.10 E3C.9：slot-9 query codec 容量量測

## Phase ID 與狀態

`E3C.9-SLOT9-QUERY-CODEC-CAPACITY-MEASUREMENT` — `IN_PROGRESS_WITH_GATES`；依 E3B ADR E3C.9 slot-9 query 表示重開 addendum，`ADOPTED_WITH_GATES`。

### Implementation Progress

- 2026-12-04 fixed seed `9361` two-day screening passed 1/1 in 103.722 seconds. Current nested query payload: 58,429,272 bytes; raw primitive columns: 58,429,148 bytes; logical slot-9 budget: 83,113,126 bytes. The 1,024-value XOR/varint candidate measured 15,413,462 bytes and the fixed-parameter Deflate candidate 19,409,587 bytes across 50 columns/13,777 blocks on Java `17.0.12+8-LTS-286`. Neither candidate supports a 30-day claim; their ×15 figures are risk estimates only.
- 2026-12-04 result-vector screen passed 1/1 in 99.362 seconds. It measured 37,156 distinct vectors and 38,351,316 raw `int` index bytes. With 16-vector reference resets and a four-vector lookback, it selected RAW for 2,323 vectors, prefix/suffix for 34,810, and positional bitmap for 23; vector payload plus 26-byte per-vector metadata and 8-byte reset-group index was 7,767,836 bytes.
- 2026-12-04 secondary screen compressed the bounded vector stream in 64 KiB raw-DEFLATE blocks (level 9, nowrap, default strategy), with 17 bytes charged per block index. The compressed vector stream measured 2,557,998 bytes; the resulting query-only screening estimate, including the other XOR/varint columns, was 7,728,942 bytes. Its ×15 value is 115,934,130 bytes, leaving only an estimated 18,283,598 bytes under 128 MiB for all non-query owners. These are risk estimates, not production frame measurements or a 30-day result.
- The two-day distinct-vector index total is 9,587,829 values. The live query owner creates and retains `OrderInput` objects for result rows; this establishes at least that many live `OrderInput` instances in the sampled two-day history, before repeated query occurrences. It is an object-count lower bound, not a heap measurement or a 30-day failure claim. Snapshot-only compression cannot reduce this live source growth.
- The prior independent review of the query/vector screen found no P0/P1; its two documentation/evidence P2 findings were corrected and re-reviewed. The newly added integrated split-component QCH1 screen is under separate review in the live-compression Phase.

## Goal

在不改變 Career 產品保留規則與目前 production wire 的前提下，量測 slot-9 nested query 的分塊無損編碼候選，確認是否值得進入 production codec/restore Phase。這個 Phase 不宣稱兩日或 30 日容量通過。

## Architecture Decision Reference

[E3B ADR：E3C.9 slot-9 nested query block codec capacity measurement](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-query-block-codec-capacity-measurement)，`ADOPTED_WITH_GATES`。

## Dependencies

- E3C.9 source-all-owner consistent-cut、slot-9 query SoA、slot-9 quote/depth compact 與 E3B.36J.2R raw/summary retention。
- 固定 seed `9361` 的兩日 `AFTER_MARKET` 來源切面。
- 保持 30 trading days 詳細歷史、60 logical ticks 合資格摘要、128 MiB encoded、256 MiB decoded、外層 envelope revision 3 與 37-slot manifest。

## In Scope

- 在測量工具中比較同一份 nested-query primitive columns 的兩個有界候選：
  1. 每欄每區塊最多 1,024 筆；long/int 欄以 XOR residual 加 shortest unsigned varint，byte 欄原樣保存；逐欄/逐區塊選較短表示，同長選 RAW。每個區塊重設 predecessor，計入固定 header/index。
  2. 相同 canonical column block 使用 raw DEFLATE，固定 level 9、nowrap、default strategy；較短時採壓縮，否則 RAW。報告記錄 Java runtime，這個候選僅供本次量測，不能視為跨 JDK canonical production codec。
- 另以 `resultVectorOffsets` 劃分向量，參照每 16 筆重置、最多檢查前四筆；每個向量選最小的 RAW、共同前綴/後綴加 bit-packed 中段，或等長向量的位置變更 bitmap 加 bit-packed 變更值。Bitmap 是逐位置差異，不是集合成員圖；順序與重複值都保留。再以 64 KiB raw-DEFLATE 區塊壓縮該候選 stream，並計入每塊索引成本；這仍是 screen，不是 production random-access wire。
- 比較 current nested query payload、候選的編碼大小，並逐區塊重建後與來源原始值比對；涵蓋 raw floating-point bits、source positions、所有 occurrences、順序及 duplicates。欄位估算保留既有全域 SoA sharing，不能當成未來 block-local dictionary 的 production 容量。向量 screen 先建立完整測量用 stream；此配置方式不可搬入 production capture。
- 若兩日結果顯示候選有容量機會，再由獨立後續 Phase 量完整 30 日 37-owner frame 與 256 MiB 同時存活 lifecycle charge；這個 Phase 不可用線性外推宣稱通過。

## Out of Scope

- 修改 production writer、snapshot ownership、DTO、schema/revision、restore 或 `EXACT_CHECKPOINT`。
- 變更 retention、query pinning、摘要資格、128/256 MiB 上限、Career storage、repository I/O、durability、producer release 或 UI。
- 將 whole-payload 壓縮或測量結果宣稱為可隨機讀取的 production 格式。

## Affected Modules／Files／Contracts

- 僅限 slot-9 query 測量 helper、固定 seed 兩日診斷接線與本 Phase/ADR/gap 文件。
- Production 目標 revision（尚未升版）：query snapshot `6→7` / nested query schema `3→4`；quote/depth snapshot `6→7` / schema `5→6`；typed slot-9 codec `5→6`；projection mapping `5→6`。外層 envelope revision 3、37-slot manifest 不變。
- 舊 slot-9 payload 維持 fail closed；目前不支援 Career 存檔，故沒有格式遷移。

## Acceptance Criteria

1. 兩種欄位候選使用同一來源 cut；選中的 XOR/varint 或 Deflate block 逐 byte round-trip，且 shortest varint、RAW tie-break 規則固定。
2. 報告 current query payload、每候選 bytes、block/index overhead、primitive-column breakdown、Java runtime 與實際兩日 logical slot-9 budget；不可稱為完整候選 frame 或 production payload。
3. 報告 result-vector reset/reference 限制、模式數量及全部 per-vector/index metadata；原始 vector encoding 為 7,767,836 bytes，64 KiB Deflate stream 為 2,557,998 bytes。Deflate stream 只驗證 block inflate round-trip，不構成 production offset/index 或 random-access 驗證。
4. 報告 query-only 候選估算 7,728,942 bytes 與 ×15 風險估算 115,934,130 bytes；剩餘約 18,283,598 bytes 仍須供全部非 query owners 共用。兩日切面不可用 ×15 外推宣稱通過或必敗。下一步先定義同切面完整 37-owner B 與 live-source 壓縮/讀回 Phase，再於其後執行一次完整 30 日 gate。
5. 所有 size/count/offset 計算使用 checked arithmetic；超過既有上限時 fail closed。`CareerStorageCapability` 維持 `UNSUPPORTED`。

## Test Strategy／Expected Evidence

- 只跑固定 seed 9361 的 slot-9 兩日容量診斷及相關 codec round-trip；不跑 full Maven suite。
- `mvn -q -DskipTests compile`；獨立窄幅 review 核對數值編碼、RAW tie-break、runtime 標示、上限計算及無 production 路由。
- 30 日 workload、全 owner capacity、同-byte continuation 與 strict durability 均不是本 Phase 的已驗證項目。

## Risks

- 最新兩日 nested query payload 是 58,429,272 bytes；XOR/varint 候選 15,413,462 bytes；Deflate 兩次切面結果為 19,409,587 與 19,409,570 bytes。加入 64 KiB block Deflate 後 query-only screen 估算為 7,728,942 bytes，×15 約 115,934,130 bytes；只剩約 18,283,598 bytes 給所有其他 owner。這是容量風險估算，不是 30 日通過或失敗證據。
- 兩日 distinct vectors 含 9,587,829 個 int index values（原始 38,351,316 bytes）。live query owner 至少保留同量級的 `OrderInput` 實例；這不是 heap bytes 測量。前一個、不同切面的 quote/depth 資料有 36,312 rows；現行 45 bytes/row 約 1,634,040 bytes，不能與最新 query cut 直接合併，但已足以要求下一次完整 owner 診斷同時量 quote/depth。
- 較早 ADR 記錄的 57,195,684 bytes 是歷史切面；容量決策以最新固定 seed 診斷值為準。
- 現有 SoA 以全域 sharing 建表；本 Phase 的欄位篩選不等同 block-local dictionary 的 production 容量。測量結果只決定是否進下一個更完整的格式 Phase。
- Deflate 輸出可能隨 JDK/zlib runtime 改變；不得直接當成可跨版本 canonical bytes。

## Rollback

移除測量 helper/診斷接線與此 Phase 記錄；production wire、fail-closed 行為、保存規則和 Career capability 不變。

## Open Questions

- 後續 Architect/Planner Phase 必須先取得同切面完整 37-owner bytes、source counts 與 quote/depth row/bytes，再定義 live immutable compressed chunks + bounded mutable tail、直接寫入 bounded blocks、restore cursor、decoded lifecycle budget、producer high-water/reservation/freeze/lock/rebase contract。live JVM heap 與既有 256 MiB decoded lifecycle accounting 分開報告。
- 若無候選有容量機會，回 Architect 重開同一 slot-9 表示 ADR；不得調高 byte limits、縮短保留期或刪 query-pinned source。

## Implementer Boundary

只修改隔離的容量量測 helper、seed 9361 兩日診斷接線及指定文件。禁止 production codec promotion、live writer/ownership 改動、restore、存檔能力切換與無關重構。
