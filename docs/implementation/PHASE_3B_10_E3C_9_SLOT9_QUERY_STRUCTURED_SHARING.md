# Phase 3B.10 E3C.9：Slot 9 Nested Query History 無損結構共用

## Phase ID 與狀態

`E3C.9-SLOT9-NESTED-QUERY-STRUCTURED-SHARING` — `DONE_WITH_RESIDUAL`。

## Implementation Progress (2026-12-03)

- Implemented query snapshot revision 5 and binary schema 2 with first-use canonical pass-manifest, consumer-payload, order-row, ordered result-vector, query-payload, and per-occurrence tables. Pass/consumer/query occurrences keep their own sequence, ordinal, source sequence, and payload reference. Shared rows preserve raw price bits, result order, duplicate multiplicity, and empty vectors.
- Decode builds compact tables with lazy pass/consumer/query views; codec estimation counts compact occurrences and unique manifest/payload/order/vector entries. Canonical order, duplicate table values, orphan entries, bad references, and the existing 128 MiB encoded / 256 MiB decoded limits fail closed. Quote/depth decoded accounting scans all rows and summaries with saturating checked additions before deciding whether the limit is exceeded.
- Quote/depth snapshot/schema, typed slot-9 codec, and restore projection mapping advanced to revision 4/3, 3, and 3 respectively. Compact value readback compares source-position occurrence and table values, including raw floating-point bits. Outer envelope framing and 37-slot manifest are unchanged.
- Production compile passed. `CareerOrderBookQueryHistoryStructuredSharingTest` passed 1/1, covering two passes sharing one manifest table entry and manifest list, repeated/empty result vectors, duplicate elements, raw floating-point payload bits, canonical re-encode, obsolete schema, invalid index, and over-budget rejection. Fixed seed `9361` completed a full 1,200-tick Career day and slot-9 quote/depth encode/decode/re-encode passed 1/1 within the adopted limits.
- Independent re-review passed with no P0/P1 findings. Residual P2: the seed test exercises source capture and codec readback but not the candidate projection's decoded-cut/receipt binding; production projection checks remain present. This child Phase does not close global E3C.9 source gates, issue `EXACT_CHECKPOINT`, or enable Career storage; 30-day capacity and the full 37-slot continuation remain unproven.
- 2026-12-03 two-day seed `9361` source-cut measurement exposed the adopted decoded-budget stop condition: nested query estimate 416,218,244 bytes plus 86,339,152 bytes of quote/depth records, totaling 502,557,396 bytes. The implementation above remains valid for its one-day child scope; the follow-up [primitive SoA and quarantined restore Phase](PHASE_3B_10_E3C_9_SLOT9_COMPACT_SOA_RESTORE.md) replaces the restored object-list representation and keeps both byte limits unchanged.

## Goal

在保留每次 OrderBook query occurrence、來源位置及結果順序的前提下，以可逆、具上限的表格／索引表示重複 immutable query payload，讓 slot 9 在既有 128 MiB encoded／256 MiB decoded 邊界內完成同一來源切面的編碼、解碼與隔離 readback。此 Phase 不關閉 E3C.9 global owner-source coverage，不核發 `EXACT_CHECKPOINT`，不啟用 Career storage。

## Architecture Decision Reference

[E3C.9 Slot-9 Nested Query Structured Sharing](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-nested-query-structured-sharing)，`ADOPTED_WITH_GATES`。

## Dependencies

- 已採納 E3B.36J.2R quote/depth retention：最近 30 個交易日 raw、符合資格的較舊資料依 60 logical ticks 摘要；128 MiB encoded／256 MiB decoded 上限。
- E3C.8 single-target same-bytes source-bound candidate 與現有 typed envelope slot-9 codec。
- E3C.9 source-all-owner-consistent-cut Phase；其 global owner coverage、source-complete evidence 與 target `INCOMPLETE` 相容轉換仍是獨立 gate。
- 無受支援的 Career user save；新舊 slot-9 payload 不需遷移。

## In Scope

- 依 occurrence first-use 順序建立 deterministic canonical tables/references，用於 nested query-history occurrences、consumer manifest、immutable `OrderInput` rows 與有序結果向量。
- 每筆 occurrence 保留 sequence、consumer sequence、ordinal、quote/depth source sequence、kind、side、count、predicate/tolerance 原始 bits、結果 multiplicity 與順序。
- 只有所有欄位完全相等的 immutable row/payload/result vector 才可共用；vector equality 包含元素索引與順序。不以 sequence、order ID、tick、價格或 hash 相等推定來源相同。
- Capture、encode、decode、detached target 與 exact readback 直接使用 compact representation；避免建立第二份完整 expanded object graph。
- 綁定同一 trusted source snapshot、capture cut、receipt 與 occurrence position；逐欄 exact 比較取代新 compact slot-9 projection 的 Java reference identity 比較。
- 使用 checked arithmetic，在配置 table/index 前檢查數量、索引、encoded/decoded 預算與 canonical 順序；任何缺漏、重複、越界、非 canonical 或超限資料 fail closed。
- 更新巢狀 owner 與 typed slot revisions，拒絕舊 slot-9 bytes。

## Out of Scope

- 改變 30 日／60 tick retention、128/256 MiB 上限或 query-pinned quote/depth raw 保留規則。
- 截斷、摘要、重排或改寫 live source owner history；宣稱 live heap 或 30 日容量已受限。
- 改變 active writer、撮合、交易策略、Career 可見資訊、鎖序、Legacy/Sandbox 或外層 envelope manifest/framing。
- 關閉其他 E3C.9 owner-source gates、啟用 repository I/O／durability／atomic publication、Career save/load、producer release、或核發 `EXACT_CHECKPOINT`。
- UI 與原生 UI 驗收。

## Affected Modules／Files／Contracts

- `CareerOrderBookQueryHistorySnapshot.java`、`CareerOrderBookQueryHistoryBinaryCodec.java`：query occurrence 與 canonical value/result tables。
- `CareerOrderBookQuoteDepthHistorySnapshot.java`、`CareerOrderBookQuoteDepthHistoryBinaryCodec.java`：slot-9 compact nested query representation、budget 與 source reference checks。
- `CareerTypedEnvelope.java` 的 `expectedCodecRevision(9)`、`CareerTypedOwnerCodecRegistry.java`：slot-9 revision routing。
- `GameSessionRuntime.java`：raw candidate envelope capture、slot-9 `CareerQuoteDepthHistoryRestoreProjection`、source-bound exact readback；不得把 E3C.8 seal 宣稱為 E3C.9 checkpoint。
- Slot-9 owner payload revision contract：query snapshot `4→5`／binary schema `1→2`；quote/depth snapshot `3→4`／binary schema `2→3`；typed slot-9 codec `2→3`；restore projection mapping `2→3`。
- 外層 envelope framing 與 37-slot manifest 不變；Career storage status 維持 `UNSUPPORTED`。
- 對應 `StockMainAction/src/test/java/StockMainAction/model/core/` 與 `StockMainAction/src/test/java/StockMainAction/persistence/session/` focused tests。

## Acceptance Criteria

1. 每個來源 query occurrence 都保留原序號、consumer／ordinal、quote source sequence、query 欄位、scalar result 與獨立結果；完全重複的 payload 可以共用，但不合併 occurrence。
2. `OrderInput` equality 包含完整身份／狀態／角色欄位、價格 raw bits、數量、時間等所有欄位；結果向量只有元素索引與順序完全相同才共用，並保留原順序、重複元素及空結果。浮點 predicate/tolerance raw bits 與 sentinel round-trip 不變。
3. Canonical encode → decode → re-encode bytes 相同；compact projection 在相同 source cut、receipt 與 occurrence position 下逐欄完全相符。不同來源位置即使值相同也不能互換。
4. 表格、索引、來源位置或預算被篡改／缺漏／重複／越界／溢位／超限時，在不建立不受控大物件圖的前提下 fail closed；清除暫存 bytes 與候選 authority。
5. 新 slot-9 encoded 與 decoded accounting 均使用 canonical compact representation、checked arithmetic 與既有 128 MiB／256 MiB 上限；不得降低 constants 或靠 estimate early-stop 漏算。
6. Nested query revision 4/schema 1、quote/depth revision 3/schema 2、slot-9 codec 2、projection 2 的舊 payload 會 fail closed；外層 framing/manifest 維持原 revision。
7. 固定 seed `9361` 的 AFTER_MARKET／1,200-tick 實際來源切面不再於 slot-9 budget gate 因現有展開表示而拒絕；若其他 E3C.9 source gate 仍拒絕，測試需能獨立定位 slot-9 codec/readback 結果，不能把 global diagnostic failure 誤記成 slot-9 pass。
8. 成功或失敗都不修改 active Career 歷史、不發布 target、不啟用 save/load；`CareerStorageCapability=UNSUPPORTED`，且 global E3C.9 gates 未完成前絕不核發 `EXACT_CHECKPOINT`。

## Test Strategy／Expected Evidence

- Production `mvn -q -DskipTests compile`。
- 少量 focused tests：含多次相同及不同 query occurrence、重複／空結果、raw floating-point bits 的 canonical round-trip；一個無效索引或缺 source negative；一個超限／overflow fail-closed check。
- 針對 seed `9361`、1,200 tick AFTER_MARKET source，確認 slot-9 compact encode/decode/readback 可在核准邊界內完成；保留其他 global owner gate 的獨立結果。
- 獨立窄幅 Reviewer 檢查 revisions、canonicality、same-cut binding、exact readback、allocation budget、old-byte fail-closed、clear/rollback。不要跑 full Maven suite；不以 codec fixture 代替 E3C.9 AC6 global diagnostic。

## Risks

- 錯誤的 value interning 可能把不同 query identity 或結果順序合併。
- 解碼時整批展開仍可能超出實際配置預算，即使 encoded bytes 已縮小。
- 若 source position／receipt binding 遺失，value equality 可能被誤當成 trusted provenance。
- 其他 owner 或 128 MiB encoded cap 可能成為下一個 gate；此 Phase 不代表 30 日容量完成。

## Rollback

停用新版 slot-9 compact capture／codec／restore，恢復既有 fail-closed 診斷；保留 live history 原樣，不清理或重寫資料。舊／新 slot-9 bytes 不互相解讀，Career storage 維持 `UNSUPPORTED`。

## Open Questions／Stop Conditions

沒有待定產品數值。若無法在不整批展開的情況下維持 exact projection，canonical encoding 無法保留 occurrence identity，或實際 fixture 仍超過既有上限，停止該部分並依 ADR 回 Architect；不得放寬預算、改 retention 或發 checkpoint。

## Implementer Boundary

只修改本 Phase 列出的 slot-9 snapshot、codec、detached projection/readback 與 focused tests。不得修改 live source history、其他 owner、外層 envelope、存檔 repository、交易／AI 行為或 UI。逐項對應 Acceptance Criteria，保留現有 E3C.9 global status 與 rollback 路徑。
