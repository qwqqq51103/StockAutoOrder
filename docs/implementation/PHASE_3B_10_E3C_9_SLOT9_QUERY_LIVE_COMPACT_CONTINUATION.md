# Phase 3B.10 E3C.9：slot-9 query/live 壓縮與續存容量

## Phase ID 與狀態

`E3C.9-SLOT9-QUERY-LIVE-COMPACT-CONTINUATION` — `IN_PROGRESS_WITH_GATES`。

Parent E3C.9 remains `IN_PROGRESS_WITH_GATES`. Stage 1's same-cut baseline and split-component block screen are complete. The Query event-stream schema/index/source-resume contract is adopted and tracked in its child Phase; its shared-budget, snapshot lifetime, identity and source-readback gates remain open. Other measured owner schemas and source/resume contracts remain `PENDING_ARCHITECTURE`, and Stage 3 is gated by those decisions and all 37-owner source gates.

### Implementation Progress

- 2026-12-04 fixed seed `9361` two-day diagnostic passed 1/1 in 106.725 seconds, including the source-bound quarantined continuation path. The same-cut typed frame is 104,093,969 bytes; current nested query payload is 58,429,272 bytes; `B` (frame minus nested query, including other owners and envelope framing) is 45,664,697 bytes. Replacing the current query payload with the separate global-SoA query-only screen of 7,728,942 bytes gives an optimistic two-day estimate of 53,393,639 bytes; it is not a 30-day result.
- The same cut has 36,505 quote/depth rows. At the existing 45-byte row wire this is a 1,642,725-byte row-only lower bound; the quote/depth owner uses 6,545,942 bytes excluding the nested query because it also contains metadata/tables. Slot-9's full owner payload is 64,975,214 bytes including query.
- Query history has 2,400 passes, 124,975 consumers, 311,842 queries, 37,156 distinct result vectors, 9,587,829 distinct-vector index values, and 75,367,793 returned-order rows summed across query occurrences. This is a row count, not heap bytes.
- Largest owner payloads are `CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY/PRIMARY` 16,258,053 bytes, `CAREER_TRANSACTION_HISTORY/PRIMARY#OWNER` 11,481,686, `CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER` 5,080,962, `CAREER_PUBLIC_MARKET_ACTIVITY/ORDER_BOOK:PRIMARY#POST_INSTALL` 4,119,933, and quote/depth-only 6,545,942. Together they use 43,486,576 bytes (95.23% of B). Other-owner source counts/high-waters remain `UNKNOWN`.
- 最新同切面 slot-9 邏輯預算為 83,113,126 bytes，其中 nested query 70,264,250、quote/depth 與外層狀態 12,848,876；外層 envelope 的 256 MiB `decodedPayloadBudget` 另依 encoded owner payload 長度與 manifest/fixed overhead 計費。
- 修正後的 QCH1 尺寸篩選將五個最大非 Query 區域與 nested Query 分成六段；slot-9 的 quote/depth 區段不含四-byte Query 長度欄位。每段按 64 KiB 分塊，估算含 20-byte container header、16-byte/block directory、17-byte/block header 與壓縮後 block body：

| 區段 | Raw bytes | Blocks | Selected body bytes | Directory bytes | Framed candidate bytes |
|---|---:|---:|---:|---:|---:|
| Tick-input owner | 16,258,053 | 249 | 1,138,847 | 3,984 | 1,147,084 |
| Participant ledger owner | 5,080,962 | 78 | 955,366 | 1,248 | 957,960 |
| Public activity owner | 4,119,933 | 63 | 269,654 | 1,008 | 271,753 |
| Quote/depth portion of slot 9 | 6,545,938 | 100 | 1,008,274 | 1,600 | 1,011,594 |
| Nested Query portion of slot 9 | 58,429,272 | 892 | 4,148,053 | 14,272 | 4,177,509 |
| Transaction history owner | 11,481,686 | 176 | 1,953,003 | 2,816 | 1,958,831 |

- 六段合計 raw 101,915,844 bytes，framed candidates 9,524,731 bytes；其餘未篩選 owner payload 與 envelope framing 保留 2,178,125 bytes，形成 11,702,856-byte two-day frame 尺寸估算。`×15=175,542,840` 僅是風險指標，不是實際 30 日結果或失敗證明。所有 37 個 owner 的原始 payload bytes 已列入完整 frame，QCH1 篩選只涵蓋上述六段。
- 尺寸篩選使用一個最多 65,537-byte 的輸出 scratch，沒有計入 Deflater native memory，也沒有實際算 CRC、inflate 或測量 live-owner allocation；CRC 欄位只計入 17-byte block header。這不是可用 codec、decoded lifecycle gate 或 heap 上限證據。首次把 slot-9 整包（含 Query）當成一段的試算已作廢，沒有用於以上估值。
- 本次 restore 後 JVM used-heap sample 為 11,425,972,288 bytes，未強制 GC 且包含 diagnostic/test 暫存；它不是 peak 或 live-owner heap 證據。
- If the query-only ×15 screen is used only as a risk check, it leaves 1,218,906 bytes per two-day interval for B; measured B is much larger. This indicates that query-only compression is insufficient under that screening assumption, but does not prove a real 30-day failure. The independent Architect scope is a full-owner capacity plan.

## Goal

Preserve adopted 30 trading days of raw detail, query-pinned source rows, 60-logical-tick summaries for eligible unpinned quote/depth rows, the 128 MiB encoded envelope limit, existing outer `decodedPayloadBudget` semantics, envelope revision 3 and the 37-slot manifest, while measuring owner growth, planning bounded representations for the large owner areas, and establishing one real 30-day full-frame continuation result.

## Architecture Decision Reference

- [E3B exact-continuation ADR: E3C.9 slot-9 query live compression and continuation](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c9-slot-9-query-live-compression-and-continuation), `ADOPTED_WITH_GATES` for the bounded container and live-owner lifecycle; owner record schemas and source/resume contracts remain pending.
- [E3C.9 slot-9 query codec capacity measurement](PHASE_3B_10_E3C_9_SLOT9_QUERY_CODEC_CAPACITY_MEASUREMENT.md) supplies the existing two-day C/D screening evidence. The global-SoA 7,728,942-byte estimate is not evidence for the future block-local live format.
- [E3C.9 source all-owner consistent cut](PHASE_3B_10_E3C_9_SOURCE_ALL_OWNER_CONSISTENT_CUT.md) remains the parent source gate; this Phase cannot close other owners' source coverage.

## Dependencies

- E3C.8 same-byte source-bound candidate and single-target restore gates.
- E3C.9 all-owner source coverage, slot-9 query and quote/depth implementations, and E3B.36J.2R retention/pinning rules.
- Fixed seed `9361` two-day Career workload for Stage 1; the completed integrated screen is retained as evidence. No further standalone baseline repeat is needed.
- All other 36 owner source gates before Stage 3. Slot-9 success does not substitute for another owner's evidence.

## In Scope

### Stage 1 — Integrated two-day full-owner baseline and block screen

- The completed seed `9361` diagnostic reports the full 37-owner typed-envelope bytes and all owner payload lengths at one source cut, plus slot-9 query/pass/consumer/result-vector/order counts, returned-order rows across query occurrences, and quote/depth row counts/owner bytes. It screens the five largest non-query areas plus nested Query as six separate 64 KiB QCH1 components.
- Report `B` as full typed-envelope encoded bytes minus the current nested-query payload, including all non-query owners and envelope/framing overhead. Any missing owner or source measure is `UNKNOWN`, never zero.
- Report separately: current full-frame encoded bytes; the outer `decodedPayloadBudget` (encoded owner payload lengths plus manifest/fixed overhead); slot-0's separate compact-retained budget; slot-9's local logical decoded accounting; returned-order row counts; and the method/timing of any JVM heap observation. No one value is presented as an aggregate decoded-object or JVM heap limit.
- The QCH1 size screen includes same-cut header, directory, block-header and output-scratch costs; it has no dictionary and is not an encode/decode validation. Do not infer a full-frame or 30-day pass/fail from ×15.

### Stage 2 — Full-frame owner representation and bounded source capture/restore

This stage remains `PENDING_ARCHITECTURE` for each measured owner whose representation and source/resume contract is not adopted. The Query event-stream logical record schema/index is adopted in the child Query Event Stream Phase; its implementation remains gated there. Preserve each existing owner contract; implement only the representation changes that have an adopted measured ADR:

- For the query owner, append-only immutable chunks plus one published mutable raw tail capped at 65,536 bytes; larger single records stream across blocks.
- At most one 65,536-byte staging buffer. Reserve capacity before publication; publish staged chunk references with query sequence and high-water as one owner transition under the existing root → model → book → engine lock order.
- Use private `QCH1` version 1 bounded blocks: 65,536-byte maximum raw length, RAW or Java 17 raw-DEFLATE (`nowrap`, level 9, `DEFAULT_STRATEGY`, no preset dictionary), DEFLATE only when shorter, big-endian header/directory/body framing, IEEE CRC-32 over raw bytes, checked contiguous offsets and strict complete/trailing-data validation. Retain privately owned immutable input bytes for exact re-emit and receipt binding; canonicality is over logical order/first-use rules, not cross-JDK compressed bytes.
- Capture and restore for each adopted owner use bounded cursors and private copies of unfinished tails. Query capture must not create full result index arrays, a global SoA/`SourcePlan`, a whole-history stream buffer, or a complete row-object graph.
- Preserve source identity and pass/consumer/query sequences. A restore from source generation N builds a quarantined target generation N+1 and continues after the captured high-water without changing prior chunk bytes.
- Before publication, failure may discard staging. Uncertain publication becomes in-doubt and freezes the Career owner. Do not drop data or fall back to an old writer that cannot read a published new-format chunk.

### Stage 3 — One actual 30-day full-frame and continuation gate

- Run the selected deterministic seed through 30 actual trading days, then capture all 37 owners, decode into a quarantined target, perform same-source logical readback and the existing continuation gates.
- Report full-frame encoded bytes; the outer encoded-owner `decodedPayloadBudget`; each owner's existing decoded/retained accounting; and live JVM heap/data growth separately. There is currently no shared 256 MiB decoded-object/JVM heap cap.
- This is a capacity and continuation gate only. It does not establish Windows durability, repository I/O, atomic publication, or `CareerStorageCapability` availability.

## Out of Scope

- Changing retention days, query pins, summary eligibility/cadence, byte limits, outer envelope revision, 37-slot manifest, trading behavior, or order matching. Any owner representation change must retain its adopted source/restore contract and have its own measured ADR scope.
- Windows durability, repository I/O, durable commit/`COMMIT_UNKNOWN`, publication, Career save/load enablement, or cross-process playable restart.
- Career News, gameplay rules, UI, and native UI acceptance.

## Affected Modules／Files／Contracts

- Stage 1: `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java` diagnostic report seam; `StockMainAction/src/test/java/StockMainAction/model/core/CareerOrderBookQueryHistoryCapacityProbe.java`; `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerPlayableLoopTest.java`.
- Stage 2, only after owner-specific ADRs: query owner/snapshot/SoA/binary codec and projection registry; tick-input owner; transaction history owner/archive; participant account-ledger owner/archive; and public-market activity owner. Other owners remain unchanged unless the all-owner capacity plan shows a need and an ADR adopts it.
- Verify before implementation: query snapshot `6→7`, query schema `3→4`, quote/depth snapshot `6→7`, quote/depth schema `5→6`, typed slot-9 codec `5→6`, projection mapping `5→6`. Outer envelope revision 3 and 37-slot manifest remain fixed.
- Career capability remains `UNSUPPORTED`; no new production repository or UI route.

## Acceptance Criteria

1. Stage 1 reports a single source cut's full 37-owner encoded length and owner-level counts/high-waters. `B`, quote/depth counts/bytes, query occurrence/result counts, and live retained-object counts are from the same cut; missing data is `UNKNOWN`.
2. Stage 1 distinguishes full-frame encoded bytes, the outer encoded-owner `decodedPayloadBudget`, owner-local decoded/retained budgets, returned-order row counts and JVM heap observations. There is no current aggregate 256 MiB decoded-object/JVM heap cap. No ×15 result is called a capacity pass or failure.
3. Before Stage 2 code begins, the ADR has adopted each changed owner's source/retention/resume contract plus the measured query/pass/consumer record order, cross-block large-record syntax, per-occurrence seek/index structure, dictionary scope and resulting block-local estimate. An open item in any changed owner contract keeps that owner `PENDING`.
4. Stage 2 preserves every source value and occurrence, order, duplicates, sequence, display string, enum, scalar and raw floating-point bits; block CRC/framing/index checks reject malformed, truncated, overflowed, noncontiguous, trailing, wrong-version and over-budget inputs before unsafe allocation.
5. Stage 2 append reservation/high-water publication is atomic for the owner. A pre-publication failure loses no committed source data; uncertain publication fails closed and freezes. Capture holds no mutable source alias; restore uses private immutable chunks and preserves source cut/receipt identity through N→N+1 quarantine.
6. Stage 3 uses a real 30-day workload and complete 37-owner source set. Full encoded envelope ≤128 MiB and the existing outer encoded-owner budget ≤256 MiB; each owner must pass its own adopted decoded/retained checks. Report live JVM heap separately; do not treat it as capped at 256 MiB.
7. Source-bound readback and existing target gates pass on the same candidate/cut before any `EXACT_CHECKPOINT`; Career save/load and `CareerStorageCapability` remain disabled in this Phase.

## Test Strategy／Expected Evidence

- Stage 1: `mvn -q -DskipTests test-compile` passed; the focused two-day seed `9361` diagnostic passed 1/1 in 106.725 seconds with the split-component block screen and source-bound continuation. The full Maven suite was not run.
- Stage 2: focused container round-trip/corruption/overflow/CRC/trailing tests, source occurrence/order/duplicate tests, reservation/publication failure-freeze tests, and restore high-water/rebase tests; production compile and independent review.
- Stage 3: one complete 30-day fixed-seed diagnostic including full 37-owner capture, bounded decode/readback and continuation comparison. No unrelated stress suite.
- If an owner gate, metric, or real 30-day workload cannot complete, report `UNKNOWN` and retain `CareerStorageCapability=UNSUPPORTED`.

## Risks／Rollback

- Block-local dictionaries and record framing may consume substantially more than the global-SoA screen; the 7,728,942-byte query estimate cannot be applied to the new logical record format.
- A 64 KiB tail bounds only mutable working state; total retained compressed history and other Career source owners still grow with time. The existing outer 256 MiB payload budget is not an aggregate heap/decoded-object cap.
- Before the first new-format append, the path can be disabled. After a new chunk is published, keep its reader for that active Career; do not discard chunks or switch to an unaware writer. If safe decode/rebase is unavailable, freeze the Career owner and retain the bytes.
- Roll back Stage 1 by removing only the diagnostic seam. Stage 2 rollback must preserve every committed chunk and either continue with a compatible reader or fail closed. Storage remains unavailable.

## Open Questions／Stop Conditions

- Architect confirms the screen is sufficient to plan full 37-owner capacity work; no separate seed run is needed before that planning. The standalone QCH1 bounded-transport codec is implemented in [its focused Phase](PHASE_3B_10_E3C_9_QCH1_BOUNDED_TRANSPORT.md), with 6/6 focused tests passing and independent review `PASS` (no unresolved P0/P1/P2/P3). The shared [QCH1 streaming helper](PHASE_3B_10_E3C_9_QCH1_STREAMING_HELPER.md) is now `DONE_WITH_RESIDUAL_RISK` with 10/10 focused tests and Terra Max review `PASS`; it remains disconnected from owners. The slot-9 query/pass/consumer schema, index, large-record, source/readback and budget contract is adopted in the [Query Event Stream ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c9-slot-9-query-event-stream-and-occurrence-cursor). Other changed owners still require their own adopted source/retention/resume/failure contracts before implementation. The implementer must not choose row ordering, large-record syntax, index semantics or dictionary scope.
- Stop before Stage 3 if another owner is `UNKNOWN`, a full 30-day workload cannot run, or either byte budget is exceeded. Do not adjust product limits/retention to pass.
- Residual E3C.9 all-owner source closure and strict Windows durability remain separate parent gates after this Phase.

## Implementer Boundary

Stage 1 measurement is complete. The standalone QCH1 transport codec is implemented. The Query event-stream contract is adopted and its owner implementation is in progress under its child Phase; other owner writers must wait for their source/retention/schema decisions. Do not enable storage, issue checkpoints, add UI or change Career product values.
