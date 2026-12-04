# Phase 3B.10 E3C.9：Slot-9 Compact SoA Restore

## Phase ID 與狀態

`E3C.9-SLOT9-COMPACT-SOA-RESTORE` — `IN_PROGRESS`；依 [slot-9 primitive query SoA ADR reopen](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-primitive-query-soa-and-quarantined-restore)，`ADOPTED_WITH_GATES`。

## Goal

將 Career nested query history 改為 primitive SoA 欄位陣列與共用 UTF-8 blob，並讓 quarantined restore owner 保持 immutable compact snapshot。固定 seed `9361` 第二日收盤來源必須在現有 encoded／decoded 預算內通過 slot-9 capture、codec、quarantined restore 及 exact source-bound readback。

## In Scope

- 依 ADR 將 pass、manifest、consumer、query、order row、result vector 與字串資料改用 canonical primitive column／offset 表示。
- 保留每次 query occurrence 的 sequence、consumer、ordinal、quote source sequence、predicate raw bits、返回順序、重複與空結果。
- 將 `CareerOrderBookQueryHistoryOwner` 的 quarantined restore 改為持有 private immutable decoded compact snapshot，避免整批展開 query/pass 記錄。
- 更新 compact snapshot API、codec、slot-9 typed codec dispatch 與 `CareerQuoteDepthHistoryRestoreProjection` source-bound readback。
- Nested query decode 僅借用外層 bytes 的限長 slice；解碼完成後不得保留其別名，也不得配置完整 query 子 payload 複本。
- 保持本 Phase 只作用於 detached diagnostic/restore-only target；不開啟 candidate execution、producer release 或 storage。

## Out of Scope

- 改變 30 trading-day detailed history、60-logical-tick eligible quote/depth summary cadence、128 MiB encoded／256 MiB decoded 上限或 query-pinned raw semantics。
- 改動 live history writer、OrderBook query/交易行為、Legacy/Sandbox、其他 owner、外層 envelope framing 或 37-slot manifest。
- 改變 quote/depth raw row 欄位表示；此工作由後續 [E3C.9-SLOT9-QUOTE-DEPTH-COMPACT](PHASE_3B_10_E3C_9_SLOT9_QUOTE_DEPTH_COMPACT.md) 處理，不納入本 Phase。
- Career storage、repository I/O、strict durability、`EXACT_CHECKPOINT`、atomic publication、producer release／rebase、UI 與原生 UI 驗收。

## Architecture Decision Reference

- [E3B ADR — E3C.9 slot-9 nested query primitive SoA and quarantined restore](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-primitive-query-soa-and-quarantined-restore)，`ADOPTED_WITH_GATES`。
- [E3B ADR — E3C.9 nested query structured sharing](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-nested-query-structured-sharing)。
- [E3B.36J.2R quote/depth retention](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3b36j2r-career-slot-9-rawsummary-retention)。

## Dependencies

- Existing slot-9 nested query structured-sharing implementation and its same-source exact readback.
- E3C.8 single-target same-bytes source-bound candidate and diagnostic cleanup.
- The two-day seed `9361` capacity evidence recorded in [Gap 2.294](../architecture/gaps.md#2294-e3c9-first-same-byte-detached-target-diagnostic-2026-12-03).
- The adopted fixed retention and budget values; this Phase introduces no product decision.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistorySnapshot.java`：primitive SoA immutable representation, index/cursor access and no-cache lazy compatibility views.
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistoryBinaryCodec.java`：fixed big-endian columns, UTF-8 blob, fixed enum codes, checked bounds, canonical validation and budget accounting.
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistoryOwner.java`：quarantined compact owner binding, no `passes/queries.addAll(...)`, exact compact readback and mutation rejection.
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistorySnapshot.java` and `CareerOrderBookQuoteDepthHistoryBinaryCodec.java`：nested payload revision, aggregate slot-9 budget and source pin verification; quote/depth raw row representation remains unchanged.
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：`CareerQuoteDepthHistoryRestoreProjection` uses compact cursor/readback while retaining receipt/thread/source/cut/target bindings.
- `CareerTypedEnvelope.java` and `CareerTypedOwnerCodecRegistry.java`：slot-9 typed codec revision routing only; outer envelope revision and 37-slot manifest do not change.
- Focused tests under `StockMainAction/src/test/java/StockMainAction/model/core/` and `StockMainAction/src/test/java/StockMainAction/persistence/session/`.

## Acceptance Criteria

1. Seed `9361` at the second trading-day AFTER_MARKET cut completes slot-9 encode, decode, quarantined restore and same-source exact readback. Record nested-query, quote/depth, arrays/string blob, required scratch and total costs; query cost is counted once. Nested decode uses a bounded slice and allocates no full query-byte copy.
2. The capture, decoded candidate, owner restore and readback retain compact SoA data without materializing the full query object graph. Every occurrence and source position remains exact; raw double bits, result order, duplicates and empty results round-trip unchanged.
3. Source identity remains bound to the same Career/generation, cut, sealed bytes, receipt, candidate, target and issuing thread. The quarantined owner is immutable and rejects mutation; no target is published and no checkpoint is issued.
4. Negative tests reject malformed enum codes, non-monotone or out-of-range offsets, missing/duplicate/noncanonical rows, invalid sequence prefixes, truncated blobs, invalid UTF-8, integer overflow and over-budget input before unbounded allocation.
5. Query snapshot revision `5→6`, query schema `2→3`, quote/depth snapshot revision `4→5`, quote/depth schema `3→4`, slot-9 typed codec `3→4`, and restore projection mapping `3→4` are enforced. Old slot-9 bytes fail closed; outer envelope framing and manifest remain unchanged.
6. If the nested query representation satisfies its budget but the quote/depth component still causes the full slot-9 cut to exceed either fixed limit, the diagnostic remains fail closed and this Phase does not claim completion or expand into quote/depth raw row redesign.
7. `CareerStorageCapability` remains `UNSUPPORTED`; all other E3C.9 global source gates remain independent.

## Test Strategy／Expected Evidence

- Run only focused codec and owner checks: canonical SoA round-trip; bounded-slice exact decode and truncation rejection; empty/duplicate/reordered vectors and raw double bits; malformed index/blob or over-budget fail-closed cases.
- Run the fixed-seed `9361` two-day same-byte continuation diagnostic once and capture per-component and aggregate budget evidence.
- Run production `mvn -q -DskipTests compile` and an independent narrow review of column layout, checked arithmetic, source-position binding, immutable owner retention, cleanup and old-byte rejection. Do not run the full Maven suite.

## Risks

- Deriving sequence from row index without proving a contiguous zero-based prefix could forge source coverage.
- Offset/blob corruption, enum mapping drift or SoA column misalignment could associate a query with the wrong consumer or source quote.
- A lazy compatibility API can still expand the object graph if an internal path calls `addAll`, `toArray`, or `List.copyOf`.
- Budget accounting can miss scratch buffers or simultaneous old/new arrays; a passing two-day estimate does not prove 30-day capacity or actual JVM peak heap.

## Rollback

Disable the new slot-9 SoA decoder and quarantined restore route, restore the existing fail-closed diagnostic, and keep `CareerStorageCapability=UNSUPPORTED`. Do not truncate or rewrite live history; never decode new bytes as an older slot-9 revision.

## Open Questions／Stop Conditions

No product values or representation choices remain open. If two-day source still exceeds either fixed byte limit, if owner/readback materializes the full list, if exact source positions cannot be preserved, or if required cleanup/revocation is incomplete, stop that subpart and return to Architect. Do not reduce estimates or change retention/budgets.

## Implementer Boundary

Only change slot-9 nested query representation, quarantined restore owner, source-bound projection/readback, revision routing, focused tests and directly related documentation. Do not modify active source history, other owners, trading behavior, storage, UI or product rules.

## Implementation Checkpoint (2026-12-03)

- Production `mvn -q -DskipTests compile` passed after the source-side preflight change.
- Source capture now builds a budgeted canonical `SourcePlan` and fills SoA columns directly; it no longer creates per-occurrence/query-payload/result-vector wrapper lists or boxed result-index vectors. Each unique source-map entry is charged 192 bytes, resize checks include old/new bucket tables, and the combined map plus final-column charge is checked before column allocation.
- Focused seed `9361` test runs through day 2 close and passed after the direct builder, 192-byte charge, and complete cost accounting: `1` test, `0` failures/errors, `86.137 sec`. It captured the second-day AFTER_MARKET source, encoded/decoded slot-9, compared compact query values and exact encoding, then completed the quarantined source-bound continuation diagnostic.
- Focused `CareerOrderBookQueryHistoryStructuredSharingTest` passed: `1` test, `0` failures/errors. Independent re-review found no P0/P1/P2/P3 findings after the direct builder and budget-charge changes.
- The current two-day source passes the fixed codec encoded/decoded limits. After bounded nested decoding, logical slot-9 decoded-budget use is `155,338,018` bytes: nested query decoded state `68,998,866` plus quote/depth and outer state `86,339,152`; the nested encoded-query copy is `0`. Nested-query components are primitive columns/string blob `57,197,248`, decoded string views `2,885,274`, canonical lookup tables `5,266,552`, SoA scratch `3,645,696`, and fixed overhead `4,096`. The prior `212,533,702` result included the removed 57,195,684-byte nested copy; the earlier `502,557,396` estimate is pre-SoA baseline evidence.
- The focused seed `9361` two-day test passed 1/1 in 89.571 sec with slot-9 encode/decode, compact-value and exact-encoding comparisons, explicit slot-1 replay match, and quarantined source-bound continuation diagnostic. The bounded-slice/truncation codec test passed 1/1 in 0.139 sec. AC 1 is re-run against the no-copy decoder. Independent re-review found no P0–P3 for bounded parsing, alias lifetime, budget accounting or replay gate. This is not a JVM peak-heap measurement. Phase remains `IN_PROGRESS`: malformed enum/offset/canonical-row/UTF-8/overflow cases in AC 4 remain unexercised. Thirty-day capacity, other E3C.9 owner gates, durability, storage, and playable restart remain open.
