# Phase E3C.9-SLOT7-SAFE-RELEASE-HIGH-WATER

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Slot-7 high-water evidence 與 FOK／一般成交／撤單 fail-closed cleanup 已實作；production compile 通過，獨立 Terra Max 複審為 `PASS_WITH_RESIDUAL`，未發現未解決 P0/P1。未執行測試、fault injection 或 continuation diagnostic。Career persistence 維持 `UNSUPPORTED`；本 Phase 不啟用存檔或讀檔。

## Goal

為已安全釋放的 slot-7 intent/event reservation 保留序號消耗證據，使 capture 可核對 high-water 缺口；已分配序號永不回收或重用。

## In Scope

- 在可信 Career player LIMIT owner 記錄 `safeReleasedEventCount` 與 `safeReleasedIntentCount`，新 owner 皆為 0。
- 僅在可信 `PREPARED → RELEASED` 且可證明尚未 mutation／結果為 `NOT_COMMITTED` 時，對應計數器才執行 checked increment。
- Capture 拒絕 pending／`IN_DOUBT`，驗證 event 序號唯一、遞增且符合 `lastEventSequence == events.size() + safeReleasedEventCount`。
- 驗證 `lastIntentSequence == 已發布 ACCEPTED／REJECTED intent 數 + safeReleasedIntentCount`；FILL／CANCEL 不建立新 intent。
- continuation wrapper revision 2→3；slot-7 binary schema／typed envelope codec revision 1→2。
- 同步 trusted capture、restore、same-bytes owner binding；保持現有 no-cap、no-eviction、no-retention 語義。
- 僅修正 `OrderBook` 與 `StockMarketModel` 中既有 reservation/settlement 失敗路徑的 fail-closed cleanup：FOK initiator reservation 或 settlement 已嘗試後遇 UNKNOWN／exception 不得 release，slot 4／slot 7 reservations 逐筆 best-effort 標為 `IN_DOUBT`；marker 或 `beginCareerSettlementFailure` 失敗仍執行 sticky freeze。FOK `NOT_COMMITTED` 後資金／持股釋放例外、slot 4／7 reservation prepare 部分成功後的 cleanup／suppression 失敗、一般成交與撤單的 marker 失敗，都不得略過必要 cleanup 或 freeze。slot 4 journal 與 owner marker 分開 best-effort；slot-7 fill wrapper cleanup 在 caller 完成 slot-4 cleanup 後才凍結。只補異常處理，保留正常成功、已確認 commit 與一般拒絕流程；此 addendum 恢復既有 E3B.3 fail-closed 契約，不新增 ADR 決策。

## Out of Scope

- 新增 event cap、淘汰、清理、摘要或 retention policy。
- 不改 slot 4／6 owner contract、撮合、一般市場規則、Legacy／Sandbox、UI 或 public API；只補上列 abnormal cleanup/freeze 分支，不改正常交易結果。
- 啟用 Career save/load、執行 dynamic continuation diagnostic、runtime fault injection 或測試套件。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md` → `Reopen Addendum: E3C.9 slot-7 safe-release high-water evidence`。
- 原始 lifecycle contract：`docs/implementation/PHASE_3B_10_E3B_3_CAREER_PLAYER_LIMIT_ORDER_HISTORY.md`。

## Dependencies

- E3B.3 trusted Career player LIMIT owner、reservation lifecycle 與 typed NOT_COMMITTED outcomes。
- E3C.9 slot-7 capture／restore、codec 與 same-bytes value binding。
- E3C.9 overall source cut 與 Career persistence disabled boundary。

## Affected Modules / Files / Contracts

- `model/CareerPlayerLimitOrderHistoryOwner.java`
- `model/CareerPlayerLimitOrderOwnerSnapshot.java`
- `model/CareerPlayerLimitOrderContinuationOwnerSnapshot.java`
- `model/CareerPlayerLimitOrderContinuationBinaryCodec.java`
- `model/StockMarketModel.java`、`model/core/OrderBook.java` release/capture call paths
- `persistence/career/CareerTypedEnvelope.java`、`CareerTypedOwnerCodecRegistry.java`
- This Phase, E3C.9 ADR addendum, and relevant architecture gap.

## Acceptance Criteria

1. Fresh trusted owner starts both counters at zero; trusted capture carries them into wrapper, encoded bytes, decoded wrapper and source binding.
2. Only a proven pre-mutation／`NOT_COMMITTED` reservation can transition once from `PREPARED` to `RELEASED` and increment its matching counter using checked arithmetic. Unknown or post-commit failures do not increment either counter and remain fail-closed.
3. Event and intent release counts correspond to their own reservation types and cannot substitute for one another. Allocated sequence values are never reused.
4. Capture validates no pending reservation, unique strictly increasing event sequence values, and both high-water equations. Invalid counts, overflow, duplicate intents, gaps without release evidence, or incomplete state reject capture.
5. Wrapper revision 3 and slot-7 schema/codec revision 2 round-trip through the existing trusted capture/restore and same-bytes binding. Old slot-7 bytes are rejected; no old payload is promoted by deriving counts from high-water minus event count.
6. No hard cap, eviction, retention, Career persistence, Legacy/Sandbox, UI, or outer envelope behavior changes.
7. FOK initiator reservation or settlement attempted then UNKNOWN／exception never releases reservations; it best-effort marks every still-`PREPARED` slot-4/slot-7 reservation and continues after an individual marker failure. A marker or `beginCareerSettlementFailure` failure still reaches the sticky freeze; safe-release counters do not increase.
8. If FOK returns `NOT_COMMITTED` but releasing the initiator's reserved cash/stocks throws or reports an unproven result, Career mutation freezes and the failure is not returned as a normal rejection.
9. Slot-4/slot-7 reservation preparation cleanup attempts remaining releases/markers and the sticky freeze even when cleanup or suppression handling fails. Slot-7 inner cleanup must leave admission open for its caller to resolve slot 4, then freeze; UNKNOWN cleanup does not allocate iterators or replacement outcomes before reaching `beginCareerSettlementFailure`/freeze.
10. Slot-4 journal and committed-trade owner markers are attempted independently; failure in one does not skip the other.
11. Ordinary fill and cancellation marker failures do not skip their existing sticky Career freeze.
12. Changes cover abnormal cleanup only; normal success, confirmed commit, ordinary rejection, owner contracts, DTO/schema/capacity rules and Career persistence remain unchanged (`UNSUPPORTED`).
13. Production compile succeeds and independent Terra Max review finds no unresolved P0/P1. Do not run tests or continuation diagnostics.

## Test Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` only.
- Request a focused independent Terra Max review of every release caller, counter transitions, high-water validation, codec revisions, source binding, and the FOK/ordinary fill/cancellation abnormal cleanup and sticky-freeze boundaries.
- Do not run tests, fault injection or E3C.9 dynamic diagnostics. Record that release interleavings, malformed bytes and dynamic same-bytes behavior remain unverified.

## Risks

- A release counter increment without positive proof could make an unexplained sequence gap appear complete.
- Any missed release writer, repeated transition, integer overflow or stale revision could invalidate completeness evidence.
- The no-cap history can still exceed process memory or the 128 MiB encoded envelope budget; this Phase does not prove 30-day capacity.

## Rollback

Disable the new slot-7 capture/restore evidence path and keep Career persistence `UNSUPPORTED`. Roll back only the abnormal cleanup/freeze hunks if needed; retain the slot-7 counter/schema change. Do not downgrade revision-3 wrapper or codec-2 values into the old schema; Legacy/Sandbox and live E3B.3 event behavior remain unchanged.

## Open Questions

None. If a release path cannot prove no mutation or `NOT_COMMITTED`, it must remain fail-closed and be returned to Architect; the implementer must not infer a safe release. UNKNOWN and cleanup exceptions are never converted into safe releases.

## Implementer Boundary

Only the listed slot-7 owner, wrapper, codec, release/capture wiring, typed codec registry, `OrderBook`／`StockMarketModel` abnormal cleanup and sticky-freeze paths described above, and required documentation may change. Keep all unrelated dirty/untracked work. The project has no Project Worker; the Main Agent executes the approved Phase, followed by the independent Terra Max reviewer.
