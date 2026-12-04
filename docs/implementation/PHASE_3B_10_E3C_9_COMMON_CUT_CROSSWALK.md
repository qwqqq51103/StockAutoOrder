# Phase E3C.9-COMMON-CUT-CROSSWALK

## 狀態

`DONE_WITH_RESIDUAL_RISK`。本 Phase 沿用既有 trusted raw-candidate root admission，補齊 slot 5 account settlement link 到 slot 36 transaction history 的逐 fill 核對，並將結果納入 slot 4/5/36 common-cut crosswalk。Career storage 維持 `UNSUPPORTED`。

## Goal

在同一個 trusted Career raw candidate 中，證明 slot 4 player trade、slot 5 participant account audit link 與 slot 36 transaction history 使用相同 capture identity；以預留 `transactionJournalSequence` 將每筆帳務 BUY/SELL audit link 精確對到交易列及 participant。任何缺漏或歧義維持 `UNKNOWN`，不提升 source coverage。

## In Scope

- 沿用 `captureCareerRawContinuationCandidateFrame` 的單一 root lifecycle admission、既有 owner permits、slot 4/5 composite book cut 與 slot 36 capture；不另建 capture route。
- 保留現有 slot 4 player-trade → slot 36 journal sequence、transaction ID 與成交欄位 crosswalk。
- 新增 slot 5 account link → slot 36 journal sequence、BUY/SELL participant identity crosswalk；每筆 transaction 必須恰有一個買方與一個賣方 link，self-trade 兩個 side 可屬同一 participant account。
- 讓 common-cut crosswalk 結果成為 raw candidate source-bound same-bytes gate 的必要條件。
- 增加一項真實 Career root tick/capture focused test，使用實際 NPC 成交確認兩側關聯。

## Out of Scope

- 新 capture API、owner DTO、codec/schema/wire、公開查詢 API、settlement 行為或 Legacy/Sandbox 行為變更。
- 其他 slot 的 all-owner completeness、30-day capacity、same-bytes round-trip 全部 gates、Windows durability、repository I/O、Career save/load、UI。

## Architecture Decision Reference

- [E3B exact-continuation ADR：source all-owner consistent cut](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-source-all-owner-consistent-cut)
- [E3B exact-continuation ADR：settlement-to-account audit link](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-career-settlement-to-account-audit-link)
- [E3C.9 settlement-link Phase](PHASE_3B_10_E3C_9_SETTLEMENT_LINK.md)

## Dependencies

- E3B.36C slot 4/5/book common cut and E3C.9 slot 36 transaction history owner.
- E3C.9 settlement-link Phase, including slot-5 revision-3 audit sidecar.
- E3C.8 source-bound candidate and existing `CareerTransactionOrderIdentitySidecar` source evidence.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: raw candidate source crosswalk and same-bytes gate.
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest.java`: one real Career tick/capture assertion.
- This Phase, E3B ADR implementation evidence, `docs/architecture/gaps.md`, and E1–E4 progress index.
- No owner wire or public API changes.

## Acceptance Criteria

1. Slot 4/5 and slot 36 capture identities match the same candidate career, generation, day, phase, tick, epoch, simulation tick and symbol.
2. Every slot 4 player trade joins by its reserved journal sequence and matching transaction identity/facts; every journal trade involving the player is represented exactly once by slot 4.
3. Every slot 5 settlement link resolves to a slot 36 transaction with the same journal sequence and the account matching the linked BUY or SELL participant.
4. Every slot 36 transaction has exactly one BUY-side and one SELL-side slot-5 link. Self-trade retains two distinct side links under the same sequence and participant account.
5. Missing, duplicate, wrong-side, wrong-account, missing-sequence or inconsistent transaction data returns `UNKNOWN` and prevents the crosswalk from satisfying the source-bound same-bytes gate.
6. No Career storage, global source completeness, 30-day capacity, or durable continuation claim is introduced.

## Test Strategy / Expected Evidence

- One fixed-seed root Career tick creates an immediate NPC transaction, captures the raw candidate, and asserts the slot 4/5/36 trade crosswalk is `EXACT`.
- Run only the settlement-link and raw-candidate focused tests plus production compile if source changes require it; do not run the full Maven suite.
- Independent Terra Max review checks sequence uniqueness, participant side mapping, self-trade, incomplete source fail-closed behavior, same root admission, and unchanged storage gate.

## Risks

- A sidecar link could resolve to the correct transaction sequence but the wrong participant account or side.
- A malformed or incomplete transaction source could look complete if a join uses IDs or value similarity instead of reserved sequence.
- A status marker could become detached from the decoded same bytes if not required at the source-bound candidate gate.

## Rollback

Remove the new account/journal crosswalk and its gate integration. Keep the existing slot-4/player-trade crosswalk and `CareerStorageCapability.UNSUPPORTED`; do not downgrade or synthesize settlement links.

## Open Questions / Stop Conditions

No product values are pending. Stop if an account settlement link cannot be joined from the exact reserved journal sequence, if any participant role/account identity is ambiguous, or if the current root admission does not exclude a reachable Career writer.

## Implementer Boundary

Only the raw candidate account-to-journal validator, its required same-bytes gate, the focused capture test, and the listed progress documents may change. Do not alter settlement, capture locking, owner schemas, persistence behavior, other modes, or UI.

## Implementation Evidence (2026-12-03)

- `GameSessionRuntime.CareerRawContinuationCandidateFrame` now reconciles slot-5 account settlement links against slot-36 transaction journal rows by reserved journal sequence. It checks account ID, participant ID, role and constructor ordinal for the linked BUY/SELL side; every journal transaction must have exactly one link per side. A self-trade may use the same participant account for both sides. Missing, duplicate, orphaned, wrong-side, wrong-account or incomplete links remain `UNKNOWN`.
- The resulting crosswalk status is required by the existing source-bound same-bytes gate. The trusted candidate still uses its existing single root admission and common capture stamp; no owner wire or Career storage capability changed.
- The focused real Career root-tick test captures an NPC market fill, asserts both account-side links, and asserts the raw candidate crosswalk is `EXACT`: `mvn -q "-Dtest=GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest#realCareerTickKeepsNpcMarketFillAndJournalLinksLive" test` passed 1/1.
- Independent Terra Max review found no unresolved P0/P1 and cleared the Reviewer gate.
- Residual: self-trade, malformed/wrong-side/wrong-account, duplicate/orphan links and archive behavior beyond 1,000 transactions were not dynamically exercised. Other slot owners, global E3C.9 completeness, 30-day capacity, dynamic same-bytes continuation, durability/repository, and Career save/load remain open; `CareerStorageCapability` remains `UNSUPPORTED`.
