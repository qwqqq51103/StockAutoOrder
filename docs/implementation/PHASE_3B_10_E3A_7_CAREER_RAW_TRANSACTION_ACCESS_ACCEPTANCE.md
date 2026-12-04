# Phase 3B.10 E3A.7 — Career raw transaction access acceptance

## Status

`DONE_WITH_RESIDUAL_RISK`. The three targeted test classes passed 22/22, and independent review found no unresolved P0–P3 findings. Residual limitations are the untracked test baseline and source-only evidence for fixed-route behavior under `sessionOrigin` mutation.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE`

## Goal

Behaviorally accept the existing Career raw transaction access boundary while preserving existing raw access in GENERAL and News Sandbox sessions.

## In Scope

- Update `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerListenerBoundaryTest.java` only.
- On a Career model, assert that raw transaction listener registration, full/recent transaction history, and transaction attribution lookup/list access reject with the existing `IllegalStateException` boundary.
- On GENERAL and News Sandbox models, assert that a recorded transaction remains available through full/recent history and attribution APIs, that raw transaction listener callbacks remain available, and that typed projection → raw listener → ModelListener summary order is preserved.
- Preserve the existing Career typed public trade projection checks in the same boundary test.
- To directly exercise the Career dispatch guard despite denied public registration, the test may insert a raw-listener sentinel into the model's private listener collection by test-only reflection; do not add a production or shared test accessor for this.
- After acceptance, update the two raw transaction fixed-route child records, the E3A.7 parent progress, `gaps.md`, and the owner inventory. Main Agent owns those progress-document updates.

## Out of Scope

- Any production source, public API/signature, transaction journal/attribution ownership, listener lifecycle, matching, settlement, UI, Career startup, or persistence change.
- Guarding `removeTransactionListener()`; no Career raw listener can be registered through the guarded public route, and listener lifecycle is separately scoped.
- Completing E3A.7 Gate A/B, full E3A, E3B/E3C, or E4.
- Expanding to every Legacy/Sandbox test or the full Maven suite.

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md` — Career一般呼叫端不得取得 raw `Transaction` 或 attribution；資訊 route 固定於 model 建構時。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md` — Gate A consumer migration precedes Gate B raw-access denial.
- Existing implementation records: `PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_FIXED_ROUTE.md` and `PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_LISTENER_FIXED_ROUTE.md`.

No new Architecture Decision is needed; this Phase verifies existing contracts without changing their boundary.

## Dependencies

- `StockMarketModel.assertRawTransactionAccessAvailable()` uses `isCareerInformationRestricted()` before the guarded raw reads/registration.
- `notifyTransactionAdded()` uses the same fixed information route before raw listener dispatch.
- `StockMarketModelCareerCloseTest` and `StockMarketModelCareerLifecycleTest` use `CareerModelTestAccess.transactionHistory(model)` for Career-owned journal assertions.
- Career raw persistence and Career launch remain fail closed.

## Affected Modules / Files / Contracts

- Implementer-owned file: `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerListenerBoundaryTest.java`.
- Main Agent progress records after review:
  - `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_FIXED_ROUTE.md`
  - `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_LISTENER_FIXED_ROUTE.md`
  - `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
  - `docs/architecture/adr-career-information-boundary-e3a7.md`
  - `docs/architecture/gaps.md`
  - `docs/architecture/career-continuation-owner-inventory.md`
- Contract: Career raw history/attribution APIs remain unavailable; GENERAL/Legacy/News Sandbox access remains compatible; typed Career public trade facts remain available.

## Acceptance Criteria

1. Career attempts to register a raw `TransactionListener` and call `getTransactionHistory()`, `getRecentTransactions(int)`, `getTransactionAttribution(String)`, and `getTransactionAttributions()` each receive the existing `IllegalStateException` before raw listener storage or raw owner reads.
2. GENERAL and News Sandbox models retain access to a transaction recorded in the model through full/recent history and attribution APIs; raw listeners still receive the recorded transaction in the existing typed-projection → raw-listener → ModelListener-summary order.
3. Career typed public trade projection continues to publish the existing safe trade facts for a player fill; even with a test-only injected sentinel, no raw `Transaction` becomes a Career callback.
4. The Career close and lifecycle fixtures continue to use the test-only transaction-history accessor; production getter/guard behavior is unchanged.
5. The focused three-class test selection passes, and no production file is changed by this Phase.
6. This Phase records acceptance evidence for two fixed-route children only; it does not mark E3A.7 Gate A/B or overall playability complete.

## Test Strategy

- In `StockMainAction/`, run only:
  `mvn -q "-Dtest=StockMarketModelCareerListenerBoundaryTest,StockMarketModelCareerCloseTest,StockMarketModelCareerLifecycleTest" test`
- Run scoped whitespace/diff checks for the named test and progress documents.
- Do not run the full Maven suite, UI, or unrelated model tests.

## Expected Evidence

- Direct Career denial assertions for all five raw transaction entry points.
- GENERAL and News Sandbox positive assertions for history/recent history/attribution and existing raw listener delivery.
- Career typed public trade facts remain present and do not expose raw `Transaction` objects through the tested route.
- Focused Surefire result, scoped source review, and independent Terra Max review.

## Risks

- The test source and several related Career regression fixtures are untracked in the current worktree, so Git cannot reconstruct their pre-Phase baseline.
- A failure caused by a production contract defect is outside this test-only scope; stop and propose a separate implementation Phase rather than weakening the guard.
- This is endpoint-level evidence only; it does not prove every production consumer in the parent E3A.7 inventory is migrated.

## Rollback

Remove only the assertions added to `StockMarketModelCareerListenerBoundaryTest.java`. Do not relax the fixed Career route, raw transaction guards, or Career persistence/startup gates.

## Open Questions

None. The privacy and GENERAL/News Sandbox compatibility contracts are already adopted and specified.

## Implementer Boundary

- Worker owns only `StockMarketModelCareerListenerBoundaryTest.java`.
- Main Agent owns this Phase record and progress documents after review.
- Preserve all unrelated dirty and untracked work. Do not change production code.
- Because this Phase covers transaction information boundaries, use a Worker and an independent Reviewer.

## Implementation Evidence (2026-11-12)

- The Worker changed only `StockMarketModelCareerListenerBoundaryTest.java`. Career assertions cover raw listener registration, full/recent history, single attribution lookup, and attribution-list access, all preserving the existing `IllegalStateException` message.
- For direct dispatch evidence despite public registration being denied, the test uses reflection to add a raw-listener sentinel to the Career model's private listener collection. After a real player fill and EDT drain, the sentinel remains empty while typed public trade facts are still observed. The exact listener object rejected by `addTransactionListener()` is absent from the private collection, whose size is unchanged.
- GENERAL and News Sandbox assertions confirm the recorded synthetic transaction is available through history/recent history and both attribution queries, and raw listeners still receive that transaction in typed projection → raw listener → ModelListener summary order.
- The existing Career close and lifecycle tests use `CareerModelTestAccess.transactionHistory(model)` for Career-owned journal assertions.
- `mvn -q "-Dtest=StockMarketModelCareerListenerBoundaryTest,StockMarketModelCareerCloseTest,StockMarketModelCareerLifecycleTest" test`: **22 tests, 0 failures, 0 errors, 0 skipped** (2 + 9 + 11).
- Production source was not changed by the Worker. The boundary test source is untracked, so Git cannot reconstruct its pre-Phase diff; the Worker checked its in-memory before/after scope and UTF-8/LF/whitespace. The fixed route's behavior under reflective `sessionOrigin` mutation remains source-backed, not dynamically tested.
- Independent Terra Max review found no unresolved P0–P3 findings. It confirmed the rejected listener is absent, the GENERAL/News Sandbox cross-listener order is covered, and the targeted Surefire result is 22/22. The Worker used in-memory before/after comparison because the test source is untracked; fixed-route behavior under `sessionOrigin` mutation remains source-backed rather than dynamically tested. Gate A/B, full Maven suite, and UI remain outside this Phase.

## Acceptance Results

1. **PASS** — the five Career raw entry points throw the existing `IllegalStateException`; the rejected listener object is not present in the private collection and the collection size is unchanged.
2. **PASS** — GENERAL and News Sandbox retain full/recent history, attribution lookup/list, and raw callback access; the common sequence is typed projection → raw listener → ModelListener summary.
3. **PASS** — the injected Career raw-listener sentinel receives no callback after a real player fill, while typed public trade facts remain available.
4. **PASS** — Career close and lifecycle fixture history reads use `CareerModelTestAccess.transactionHistory(model)`; this Phase changed no production source.
5. **PASS** — the specified three-class Maven selection passed 22/22 with no failures/errors/skips; scoped whitespace checks passed.
6. **PASS** — this closes only the two raw transaction route acceptance children; E3A.7 Gate A/B and overall playability remain incomplete.
