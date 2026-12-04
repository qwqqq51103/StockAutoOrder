# Phase E3C.9-SLOT36-4-CAREER-EVICTION-ARCHIVE

## 狀態

`DONE_WITH_RESIDUAL_RISK`。本 slot-36／slot-4 子切片完成；Career storage 持續為 `UNSUPPORTED`，不啟用存檔、讀檔或 UI。E3C.9 整體仍有其他 owner 與 same-bytes gates 未完成。

## Goal

保留 Career slot 36 被 1,000 筆尾端淘汰的交易／歸因不可變來源，並以 slot-4 producer sequence 與 transaction ID 取代 tick 推測，讓淘汰不再抹除來源證據。

## In Scope

- Career 專用 slot-36 transaction 與 attribution lossless archive，保留既有 1,000 筆 active tail。
- 每筆 committed fill 在 book mutation 後建立穩定 ID 與不可變成交事實；整批資料須在第一個 Trader／NPC／listener callback 前凍結。Archive 不保存 mutable `Transaction`／`Order` alias。
- 對最近 1,000 筆 runtime `Transaction` 及其 `Order` identity groups 保存獨立同切續玩值，並與 slot 6 活躍委託 alias 對接；歷史事實與目前 `remainingVolume`／`status` 可不同。
- 支援同一撮合命令內多筆已結算但尚未發布的順序預留；只可逆序釋放已確認未提交的尾端 `PREPARED`。
- 共用交易 producer sequence、唯一 transaction ID、slot-4 精確序號 crosswalk。
- Preflight archive／sequence capacity；跨 attribution、actor callback、journal 的不確定失敗標記 source incomplete 並 freeze 後續 Career order mutation。
- 更新 slot-36／slot-4 snapshot、codec、source evidence、detached restore/readback、typed slot revisions、ADR、Phase 與 Gaps。

## Out of Scope

- 其他 E3C.9 owner、same-bytes dynamic diagnostic、durability、repository I/O、Career persistence enablement、UI、archive pruning/summarization、30-day capacity claim。
- 改變 Legacy／Sandbox retention 或行為、既有 active tail 容量、128 MiB encoded／256 MiB decoded whole-envelope limits。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md` → `Reopen Addendum: E3C.9 Career transaction archive and slot-4 sequence crosswalk`。
- Slot-5 Career archive: `Reopen Addendum: E3C.9 Career account audit eviction archive`。

## Dependencies

- E3C.8 same-bytes candidate restore boundary and E3C.9 common owner cut.
- Existing Career committed-trade publication scope, slot-36 capture/restore owner, slot-4 committed player trade owner, and participant roster identity.
- The slot-5 Career archive child Phase is complete with residual risk; E3C.9 remains `IN_PROGRESS_WITH_GATES`.

## Affected Modules / Files / Contracts

- `model/core/TransactionJournal.java`, `model/agent/TransactionAttributionIndex.java`, `model/StockMarketModel.java`, Career committed-trade writer scope.
- `CareerTransactionHistoryOwnerSnapshot.java`, `CareerTransactionHistoryOwnerBinaryCodec.java`, slot-36 typed codec registry.
- `CareerCommittedPlayerTradeHistoryOwner.java`, its snapshot/binary codec and slot-4 typed codec registry.
- `persistence/session/GameSessionRuntime.java`, detached restore/readback, E3C.9 Phase/ADR/Gaps.

## Acceptance Criteria

1. Career slot 36 preserves every evicted transaction and attribution as immutable historical values, with a shared contiguous producer sequence and unique nonblank transaction ID; the existing 1,000-row active tails are unchanged.
2. Each fill has a stable ID and immutable fact captured after its book mutation; every value in a publication batch is frozen before the first actor callback. Archive entries contain no live transaction/order/trader/account aliases. The retained tail separately restores its current runtime Transaction/Order identity groups and slot-6 aliases.
3. Reserved, settled and published high-waters remain ordered across multiple fills in one command. Sequence and archive capacity are preflighted before irreversible settlement. Only a confirmed-uncommitted tail reservation can be released, in reverse order. Any uncertain post-commit/index/callback/journal/cleanup failure marks slot-36 journal and attribution plus affected slot 4 incomplete, freezes later Career order mutations, and makes capture fail closed.
4. Slot-4 player trade entries carry the exact slot-36 journal sequence. Reconciliation uses sequence + transaction ID and existing trade facts; no tick boundary heuristic remains.
5. Archive facts plus active tail preserve provenance/high-waters through codec round-trip and detached restore. Restore installs only bounded active rows in journal/index, restores high-waters and archive separately, and exact readback matches. Tail live runtime values (B) restore shared `Transaction`/`Order` aliases and slot-6 active order bindings without using immutable fact values (A) to overwrite current order state.
6. Old owner revisions without archive/sequence provenance remain fail-closed. Legacy/Sandbox semantics, active tails, and envelope limits remain unchanged; no persistence API is enabled.
7. Production compile succeeds and independent Terra Max review has no unresolved P0/P1. Per current instruction, do not add/run tests or invoke continuation diagnostic.

## Test Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` only.
- Request a focused independent Terra Max review of writer preflight, shared sequence, callback failure latch, immutable snapshot capture, slot-4 crosswalk, restore, and compatibility.
- Do not add/run tests or call E3C.9 continuation diagnostics. Record unverified dynamic interleavings and same-bytes gates.

## Implementation Evidence

- Slot 36 now keeps immutable committed facts (A) separate from current runtime values (B) for the retained 1,000 transactions. Owner revision/schema are 3; the typed slot-36 payload revision is 4. Detached restore rebuilds runtime transaction/order identity groups from B and retains the exact slot-6 active-order bindings; slot-4 reconciliation continues to use A.
- Regular fills and FOK fills freeze each A value immediately after its book mutation and before actor callbacks. FOK captures each fill before the next fill can mutate a shared Order.
- Final `mvn -q -DskipTests compile` exited 0. Independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. No tests or continuation diagnostic were run per instruction.

## Risks

- Slot-36 publication occurs after a committed match; a failure between attribution, actor callback, and journal append cannot be compensated. All related history must fail closed and later Career order writes stop.
- Runtime `Order` aliases may advance or be canceled after a historical fill; immutable facts and the retained live alias view must remain separate through capture, codec, and restore.
- Immutable archive is lifetime-growing and can exceed the existing envelope budget. The adopted 30-day capacity is unproven.
- Existing source already truncated without archive cannot be reconstructed.
- FOK multi-fill, mutable Order alias restore, failure injection, and same-bytes continuation remain dynamically unverified; this child phase does not establish Career persistence readiness.

## Rollback

Disable this Career-only archive/crosswalk route and keep Career storage unsupported. Preserve archive values and any valid archive-bearing candidate; do not downgrade it or change Legacy/Sandbox behavior.

## Open Questions

None. The shared sequence is the next slot-36 journal producer sequence reserved by the trusted Career committed-trade preflight. Historical transaction values use the existing scalar transaction/order/fill projection captured before actor callbacks. Any source that cannot prove these boundaries remains incomplete.

## Implementer Boundary

Only the listed Career slot-36 archive, slot-4 exact sequence crosswalk, detached codec/restore provenance, and required documentation may change. No UI, envelope limit changes, archive summarization, Legacy/Sandbox behavior changes, or persistence activation.
