# Phase 3B.10 E3C.9：Slot-9 Query Event Stream Owner

## Phase ID 與狀態

`E3C.9-SLOT9-QUERY-EVENT-STREAM-OWNER` — `IN_PROGRESS_WITH_GATES`（Query event owner 已接入；共享預算與 snapshot bounded gate 尚未通過）。

本 Phase 有明確的 Stage 0 gate：增量 QCH1 sealed-block／lease API 和 focused checks 通過前，禁止修改 query owner 寫入路徑。Phase 完成不代表 Career 存讀、30 日容量或可跨程序續玩已開啟。

### Progress

- 2026-12-04 current update: Quote/Depth source capture and candidate summarization now reserve compact storage and temporary reference/work scratch on the shared slot-9 budget before allocation. Candidate reference sets are built only after reservation and capped at owner row coverage. A summary candidate does not own or close the source Query snapshot; the runtime closes the candidate after slot-9 encoding. Production compile passes and the touched-file diff check is clean; tests were not run. Candidate encode buffer/copy overlap accounting, trusted-source readback receipt, and N+1 publication remain open.
- Stage 0 Gate 0 passed: `Qch1StreamingContainerTest` passed 13/13 and the independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0/P1. The initial Stage 1 focused owner tests passed 3/3 before the latest changes.
- Stage 1 is not accepted: query capture now freezes QCH1 blocks and primitive occurrence offsets into an event-backed snapshot; schema 4 writes the bounded container directly, and decode rebuilds event indexes and validates records without the production SoA/`SourcePlan` route. Snapshot revision 7 now matches the adopted contract. Live snapshots seed the canonical manifest table so `List.get()` order cannot change manifest resolution. Paired restore now passes the source query snapshot's slot-9 pool through Quote/Depth decode into Query QCH container, index and scan-scratch reservations. Query/Quote-Depth snapshots now expose idempotent close through the nested event stream, and the diagnostic candidate closes source and decoded snapshots after its sole target is discarded; capture and decode failure paths retain and release a decoded slot-9 snapshot. Full-prefix REF decoding reuses the prior immutable returned-orders list, and decoder results avoid a redundant `QueryRecord` copy. RAW results now retain budget-reserved primitive row offsets; REF results retain only middle-row offsets and links to the prior immutable view. `OrderInput` rows decode on demand; weak-value interning preserves equal row/list identity while full row values or wire bytes prove equality. The current production compile passes; this latest slice has no focused test evidence. Quote/Depth compact allocations and complete candidate/source accounting remain unbudgeted.
- Latest implementation increment separates pool identity from generation authority, removes fresh N+1 pool creation, and carries the live source handle through the paired restore permit. Bytes-only diagnostic restore remains standalone and unpromotable. Paired restore closes a staged Query owner if validation/readback fails before attachment. `mvn -q -Dtest=CareerOrderBookSlot9LifecycleHandleTest test` passed 1/1 before the latest changes, covering shared-pool aggregate accounting and rejection of standalone, cross-Career, and wrong-generation promotion. Frozen event-backed snapshots, diagnostic snapshot release, Query nested-decode pool propagation, REF full-prefix alias preservation, lazy returned-order views, and weak-value interning are implemented; production compile passes. Focused tests for the newest lazy-view slice remain unrun; independent review is complete with no P0/P1 and its P2 findings fixed. Complete candidate/source accounting, Quote/Depth reservation, shared capture transaction, trusted-source readback receipt, and N+1 publication remain open.
- Latest lazy-view budget correction reserves the 192-byte interner entry before constructing each retained `OrderInput` or `ReturnedOrderList`; reserves each row text view and UTF-8 decode scratch before decoding; reserves transient normalization scratch before `OrderInput.strip()` can allocate; and transfers text/offset leases into the weak interner. Interner table and collision-bucket arrays are budgeted before growth. REF suffix-only views with no middle rows keep a valid event position, and shared event-stream cursor reads are synchronized. Raw-byte equality is used only when wire text is already canonical; otherwise comparison uses normalized public fields and raw price bits. Decode failure closes the staged event reader and its nested leases. `openRawInput()` now creates its `ReadSession` before incrementing active count and closes it if wrapper allocation fails. `mvn -q -DskipTests compile` passed after these changes. Independent narrow review confirmed no P0/P1 and cleared the prior P2 findings. Focused tests were not run per current task direction; remaining shared budget, source readback and publication gates keep the Phase at `IN_PROGRESS_WITH_GATES`.
- Quote/Depth source-bound compact decode performs a mark/reset count pass over row, stamp, display, fact/retail vector, activity-kind, and summary data, reserves retained compact storage from the shared slot-9 pool before allocation, and reserves validation scratch for the validation interval. Live owner snapshot capture preflights a conservative retained-storage upper bound and scratch reservation from row/display/vector/activity counts before creating compact rows. The scratch lease remains active through compact construction and snapshot validation, then releases; the successful snapshot retains its storage lease until close. Failed capture releases both reservations and closes the paired Query snapshot, including QD owner preflight rejection. Snapshot close is terminal, saved row/summary/activity views fail closed, compact array references (including display and vector storage) are cleared, and then the storage lease releases. Validation scratch charges 64 bytes per stamp/vector entry plus fixed table overhead. Decode failures close the staged quote/depth/query owners. The standalone diagnostic decoder remains isolated when no source pool is supplied. Pool/Career identity is checked before the count pass, and budget reservation creates its closeable lease before increasing used bytes. Production compile passes. Independent re-review cleared decode close/scratch handling and live source-capture reservation/cleanup with no P0/P1/P2 findings; tests were not run. Candidate/source capture overlap accounting, trusted-source readback receipt, and N+1 publication remain open.
- Non-blocking evidence gaps: QCH1 compose tests prove legacy-codec interoperability and decoded values, but do not compare source compressed payload bytes directly; same-budget rejection has no negative test. Composition preserves the source payload slice without recompression.

## Goal

以 QCH1 v1 event stream、primitive occurrence offset indexes 與 bounded cursor-backed immutable lists，取代 query owner 的 nested full object graphs；保留公開值、順序、raw double bits、`assertSame` identity、source readback 和 fail-closed 語義。

## Architecture Decision References

- [E3B exact-continuation ADR：E3C.9 Slot-9 Query Event Stream and Occurrence Cursor](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c9-slot-9-query-event-stream-and-occurrence-cursor)，狀態 `ADOPTED_WITH_GATES`。
- [E3B exact-continuation ADR：E3C.9 Slot-9 Shared Runtime Budget](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-shared-runtime-budget)，狀態 `ADOPTED_WITH_GATES`。
- [E3B exact-continuation ADR：E3C.9 Generation Handles and Continuous Slot-9 Pool](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-generation-handles-and-continuous-slot-9-pool)，狀態 `ADOPTED_WITH_GATES`。
- [E3B exact-continuation ADR：QCH1 bounded streaming transport](../architecture/adr-career-exact-continuation-e3b.md#addendum-qch1-bounded-streaming-transport)，狀態 `ADOPTED_WITH_GATES`。
- [E3C.9 full-frame owner capacity Phase](PHASE_3B_10_E3C_9_SLOT9_QUERY_LIVE_COMPACT_CONTINUATION.md)，狀態 `IN_PROGRESS_WITH_GATES`。

## Dependencies

- 已實作的 `StockMainAction.util.qch1.Qch1StreamingContainer` 與 `Qch1AllocationBudget`；本 Phase 的 Stage 0 只增量新增 sealed-block／lease／組框能力，既有 `encode(InputStream)` 與 byte-array API 保持不變。
- E3C.8 source-bound capture/readback、現有 OrderBook `engineLock` 與 Career fail-stop/in-doubt 路徑。
- `OrderBook` 的 slot-9 owner 安裝／restore lifecycle、共同 capture cut，以及新增的單一 256 MiB `CareerOrderBookSlot9LifecycleBudget`。Query 與 Quote/Depth 必須收到同一帳本實例；不得各建一份額度。

## In Scope

### Stage 0：QCH1 incremental sealed-block／lease API

- 在 `StockMainAction.util.qch1` 新增封存單一 1..65,536-byte raw block 的能力，保留 immutable block/container lease、raw/encoded lengths、mode、CRC，並可依 ordinal 輸出既有 block header 和原始 payload，不重壓縮。
- 支援用一組 block leases 組成單一 QCH1 v1 container；container header/directory/body 以兩次 metadata pass 輸出，不展開完整 raw stream。
- 使用 checked arithmetic 驗證 `20 + 33*blockCount + sum(encodedLen)`、完整 container limit 及 caller frame remaining。每項 allocation 先取得 reservation；ownership transfer、container close、lease close 恰好釋放一次。
- 已有 cursor 或 block lease 時 container close 必須拒絕且保留資料；decoded container 的多個 block slice 共用一份 private encoded allocation，只計一次。空 tail 不產生空 block。
- **Gate 0：** partial/full blocks、ordinal output、reassembly、exact payload preservation、lease/close、frame limit、reservation rollback、I/O cleanup focused checks 和窄幅 review 都通過後，才可開始 Stage 1。

### Stage 1：Query owner event stream 與 slot-9 shared budget

- 僅接 query history owner。依實際時序輸出 QUERY→CONSUMER→PASS；QUERY 在其 consumer 前，PASS 只於 `completePass` 後輸出。每筆 record 使用 9-byte length-delimited header，任何 record、文字、`OrderInput` 或單筆大型 query 均可跨任意 QCH1 block。
- Query snapshot `6→7`、nested query schema `3→4`；quote/depth snapshot `6→7`、schema `5→6`；typed slot-9 codec `5→6`；projection mapping `5→6`。Outer envelope revision 3、37-slot manifest 不變；舊／未知 slot-9 revisions fail closed。
- 每 16 個 query 為一組；組首結果 RAW。REF 僅回看同組前 4 筆。依完整 `OrderInput` 欄位及原始 double bits 選最長 non-overlap prefix/suffix，內嵌中段；只有實際 inline 中段比 RAW 小才採 REF，平手選最近前筆。Restore 驗 group/lookback、計數、prefix/suffix 最大性與 deterministic tie-break；hash 不可作相等證明。
- Pass manifest index 維持跨所有 pass 之完整值首次出現的全域 index。Snapshot list、相等 returned-orders、相等 `OrderInput`、相等 manifest list 維持既有 public `assertSame`；使用 snapshot-local thread-safe weak-value intern，full compare 確認相等，無預算即 fail closed。
- Pass／consumer/query 各有 wire 外 primitive sequence→raw-offset index；restore 從完整結構／CRC scan 以 checked reservation 建立，依 QCH directory 尋址。Snapshot `List` 支援 `size/get/iteration/order/duplicates`；cursor-backed public views 不保留完整 row graph、完整 result vector 或 global `SourcePlan`，iteration 不留下 cursor/Inflater。
- Long record／UTF-8 使用 checked count pass 與 bounded write pass，逐位元組確認 count/write 相符；不配置完整 `OrderInput` row、result vector 或 UTF-8 byte array。Restore 透過現有 constructors 驗證。
- Live owner 以 immutable compressed block leases 加一個 ≤65,536-byte raw tail 保存已發布資料；每次 query 使用獨立 staging tail/block。於既有 `engineLock` 範圍與 detached returned values、captured EXACT quote/depth source 逐筆比較，預留所有 blocks/indexes 後原子發布 head/high-water；發布前失敗丟棄 staging，結果不明沿用 in-doubt freeze。
- Snapshot 只接受無 active pass/consumer 的完整 cut；重用 sealed block leases、copy/seal 當下 tail。Restore 保留原 QCH encoded bytes，rebase source generation N→quarantined target N+1；舊 blocks 不變，high-water 不重複。
- `OrderBook` 建立單一 source-bound 256 MiB slot-9 allocation pool，並另用 immutable generation handle 記錄 Career、generation、root identity、source/restore-target/standalone role 與 permit identity。Query／Quote-Depth owner 驗 handle；QCH1 leases 永遠綁 pool object identity。
- 36J.1 activity-owner restore 不建立 slot-9 pool。配對的 Quote/Depth+Query restore permit 完成 source-cut、root、generation、thread 驗證後，才可由 live source handle 衍生隔離中的 N+1 restore-target handle；N+1 不可 append 或 source capture。只有未來另行授權的原子 publication 才能以同 pool 建立 N+1 source handle並支援 N+2；本 Phase 不開啟 publication。
- Quarantined target restore、source snapshot、typed candidate 與 decoded restore 共用同一 source pool。僅無 source 身分的 standalone decode 可建獨立 pool，且其結果不得升格為 source-bound target。
- Quote/Depth 保留現有 raw owner rows、prepare/commit、retention 與 pins；只把同一帳本傳入 `CompactRows.fromLists`。compact columns、stamp/display/summary strings/views、canonical lookup、validation scratch 及 old+new growth 在配置／擴容前預留；暫存工作結束即釋放，成功 snapshot 以 lease 保持計費至其生命週期結束。不得在分配後才估算扣款。
- 同一帳本計入 query encoded payload/copies、leases、directory/index/hash arrays、tail/stage、views/intern/cache、cursor/compression scratch、candidate/restore copies，以及 Quote/Depth compact snapshot/decode scratch。共享 immutable allocation 依 allocation identity 計一次；不同 copy 各計一次。primitive arrays 使用 `align8(32 + capacity*width)`，不可在 QCH1 已計過 alignment/header 後重複加計。
- Source-bound typed slot-9 candidate/restore 僅透過必要的 codec/runtime budget context 傳入同一帳本；decoder 的 `encodedBytesAlreadyCounted` 語義保留。quote + nested query 解碼共用同一 remaining，不能把同時存活的 query source 與 quote compact scratch 用 `max` 代替相加。完整 37-owner frame 仍由原 outer encoded-owner budget 管理，不另設 global heap cap。

## Out of Scope

- 其他 36 owners、Quote/Depth raw source owner 表示／retention／pins、其他 Career source、Legacy/Sandbox 行為、撮合與交易玩法。僅允許前述 quote/depth compact snapshot/decode 帳本接線。
- Career repository、strict Windows durability、原子 publication、`EXACT_CHECKPOINT`、`CareerStorageCapability` 啟用或可跨程序續玩。
- UI、完整 Maven suite、30 日 workload；只允許 Stage 1 後執行一次整合兩日容量診斷。
- 更改 30 日 retention、query pinning、quote/depth summary、外層 envelope 或 37-slot manifest。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/util/qch1/`：Stage 0 sealed blocks、leases 和 QCH1 composition API。
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistoryOwner.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistoryEventStream.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistorySnapshot.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistorySoA.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistoryBinaryCodec.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookSlot9LifecycleBudget.java`（新增 source-bound 唯一帳本）
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`（共同建立、注入、quarantine restore context）
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistoryOwner.java`（只接 shared budget 至 snapshot builder）
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistorySnapshot.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistoryBinaryCodec.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/` slot-9 typed envelope/owner codec context，以及 `GameSessionRuntime.java` source-bound candidate/restore path（只傳 budget context，不改其他 slots 或 revisions）。
- Existing query-history structured-sharing/codec tests and a new focused event-stream owner test class.

## Acceptance Criteria

1. **Stage 0:** API seals legal full/partial blocks, leases preserve data until release, ordinal output preserves block bytes/CRC, and leases assemble into valid QCH1 v1 bytes with checked container/frame sizing. Existing streaming and byte-array APIs keep their behavior. Allocation, lease and I/O failure paths release reservations and never publish a partial container.
2. **Framing/records:** QUERY→CONSUMER→PASS order, 9-byte lengths, sequences, raw offsets, count/write equality, cross-block records, UTF-8 strictness, explicit enum/boolean validation and exact header/count rules round-trip. Truncation, extra bytes, overflow or malformed data fail closed.
3. **RAW/REF:** Group boundaries, 1–4 lookback, RAW group heads, duplicate occurrences/order, maximum non-overlap prefix/suffix, strict save requirement, nearest tie-break and canonical restore checks are enforced.
4. **Compatibility:** All existing public values, raw bits, first-use manifest indexes and structured-sharing `assertSame` behavior remain. Cursor-backed lists do not retain open cursors/Inflaters after iteration or failure.
5. **Source/atomicity:** Full trusted-source readback precedes receipt. Reservation succeeds before publication. Pre-publication failure preserves high-water; uncertain commit enters existing in-doubt freeze. Snapshot rejects active pass/consumer and does not alias mutable tail.
6. **Budget/revisions:** Query and Quote/Depth source/candidate/restore use the exact same source-bound ledger instance. All new arrays, copies, views, scratch and old+new growth reserve before allocation; existing query/quote values and high-waters survive budget failure. Revisions match the adopted ADR; outer revision/manifest remain unchanged and `CareerStorageCapability` remains `UNSUPPORTED`.
7. **Budget lifecycle:** Focused fixtures prove aggregate over-budget rejection even when each reservation individually fits; shared allocation is charged once across N→N+1 and a simulated authorized N+1→N+2 while distinct copies are charged separately; temporary failure releases its reservations; repeated close is harmless; retained views stay valid; generation/root/role/permit mismatches fail closed; and quarantine restore cannot create a fresh source-bound allowance. Standalone quote+nested-query decode shares one independent pool and cannot be promoted.
8. **Capacity evidence:** After Stage 1 budget wiring, record actual query bytes and same-cut full-frame bytes once using the new schema. This is diagnostic only and must not be presented as a 30-day or full-frame gate pass.

## Test Strategy／Expected Evidence

- **Stage 0 only:** focused utility tests for 1-byte/partial/full blocks, lease composition, `20 + 33*n + sum(encodedLen)`, existing byte-array codec interoperability, close/open lease rules, frame-limit rejection, reservation rollback after partial acquisitions, and borrowed InputStream/OutputStream I/O failures. Implementation copies source payload slices without recompression; the current test proves legacy-codec interoperability, not byte-for-byte payload identity.
- **Stage 1:** expand `CareerOrderBookQueryHistoryStructuredSharingTest` for manifest index, identity, raw bits, duplicates and order. Add focused owner fixtures for cross-block large records, 17-query group boundary, REF legal/illegal/tie/fallback, UTF-8 count/write, cursor-backed list access/cleanup, source mismatch, active pass snapshot rejection, reservation rollback, atomic high-water and quarantine rebase. Add narrow shared-budget fixtures for source identity, aggregate-over-limit rejection, quote snapshot allocation rollback, old+new overlap, shared versus copied bytes, lease release order, and standalone versus source-bound decode context. Do not rerun the two-day seed solely for budget accounting.
- Run focused Stage 0 tests, then independent narrow review. After Gate 0, run focused query owner/codec tests and production compile; run one integrated two-day capacity diagnostic on the new format and a narrow independent review. Do not run the full Maven suite, old seed `9361` standalone probe, 30-day workload or UI.

## Risks／Rollback

- The current owner creates one `OrderInput` per returned order and public tests require identity sharing. Breaking these identities or rebuilding the full graph would regress public behavior or defeat the bounded representation.
- A larger shareable block API can weaken container-close/lease guarantees; Gate 0 review must check reference counts, shared encoded allocation charging and exact-once release before Stage 1 starts.
- No measured size from the prior global-SoA/vector screen transfers to this event schema. The integrated two-day measure is a diagnostic; only one actual 30-day full-frame 37-owner run can prove capacity.
- Before first new-format publication, rollback may disable the new owner writer. After publication, keep the reader until that Career ends; never discard history or resume with an unaware writer. Freeze on unsafe source readback, budget, rebase or commit uncertainty.

## Open Questions／Stop Conditions

- Stage 0 API ownership/reference semantics must match the adopted ADR. If achieving exact payload preservation, shared-byte accounting, or container close leases requires changing QCH1 v1 framing/limits, stop and reopen the ADR.
- If query source/value comparison, `assertSame` compatibility, manifest index, or lock/publication order cannot be preserved within the adopted budget, keep query owner write disabled and return to Architect. Do not substitute hash equality, drop occurrences, or materialize a full history as fallback.
- Any required change to another owner or to the outer envelope/manifest is outside this Phase and requires a separate architecture decision.

## Implementer Boundary

Stage 0 modifies only `util.qch1` plus its focused tests and must pass an independent narrow review before Stage 1 begins. Stage 1 may modify the Query owner, the minimum shared-budget plumbing in `OrderBook`, Quote/Depth compact snapshot/codec, source-bound slot-9 typed codec context, and directly related tests. It must preserve Quote/Depth source-row prepare/commit/retention. Do not change other owners, product limits, gameplay, Career storage capability, repository/durability, wire/schema revisions, or UI.
