# Phase 3B.10 E2 — Career close test fixture compatibility

## Status

`DONE_WITH_RESIDUAL_RISK`. Focused acceptance passed 9/9 and independent Terra Max review found no P0/P1. Review recorded two P2 test-evidence limitations: the global-listener negative assertion is subject to logger filtering, and timeout cleanup is not guaranteed to terminate if the worker deadlocks. The fixture and history-access updates remain test-only.

## Phase ID

`PHASE_3B_10_E2_CAREER_CLOSE_TEST_FIXTURE_COMPATIBILITY`

## Goal

Restore the existing Career close regression class as usable E2 evidence after Career OrderBook capability enforcement and raw transaction getter denial.

## In Scope

- Update `StockMarketModelCareerCloseTest` only.
- Keep a `CloseBookProxy` as an inert test shell (`super(null, CLOCK)`) that delegates order reads and cancellation to the original model-owned Career OrderBook.
- Keep order cancellation, account release, public activity recording, and Career receipt checks on that original OrderBook.
- Replace direct Career transaction-history getter reads with the existing test-only `CareerModelTestAccess.transactionHistory(model)` helper.
- Add a narrow assertion that calling the inert proxy outside an admitted close operation cannot cancel the delegated Career order.
- Update the stale observer test so the global `MarketLogger.LogListener` detects leakage only. Drain the EDT after close, assert Career `PERSONAL_AI` and `CAREER_CLOSE` diagnostics did not reach the global listener, and keep the expected `IN_DOUBT` result/close return.

## Out of Scope

- Any production source, public API, capability ownership, lock order, matching, settlement, close/day-transition behavior, save/load, or UI change.
- Reopening `getTransactionHistory()` or another Career raw owner alias.
- Repairing unrelated tests or running the full Maven suite.

## Architecture Decision Reference

- `docs/architecture/adr-career-day-lifecycle-e0.md` — existing E2 close and per-order retry rules.
- `docs/architecture/adr-career-information-boundary-e3a7.md` — Career raw-history access remains denied.
- No new Architecture Decision is needed because only test fixture wiring changes.

## Dependencies

- E1/E2 Career close and next-day behavior are implemented.
- Career `OrderBook` requires model-owned analyzer, price-reader, and committed-price-writer capabilities for a Career-bound instance.
- `CareerModelTestAccess.transactionHistory(model)` already provides test-only journal access.

## Affected Modules / Files / Contracts

- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerCloseTest.java`
  - The `CloseBookProxy` constructor currently creates a second Career OrderBook without its model-owned capabilities.
  - Career history assertions currently call the denied public raw-history getter.
  - The proxy must delegate to the original Career OrderBook so cancellation still passes through its model admission check and receipt validation.

## Acceptance Criteria

1. All 9 tests in `StockMarketModelCareerCloseTest` pass with zero failures and zero errors.
2. Career transaction-history assertions use only `CareerModelTestAccess.transactionHistory(model)`; no production getter guard changes.
3. `CloseBookProxy` delegates all close cancellation and order reads to the original model-owned Career OrderBook; it does not cancel via its inert superclass book.
4. An out-of-admission cancellation through the proxy is rejected by the delegated Career OrderBook and leaves the working order intact.
5. The observer test does not wait for global Career logger callbacks or reenter the root from a listener. After the EDT queue is drained, the global listener observed no matching player-cancel or Career-close diagnostic, and the close call returned with the expected `IN_DOUBT` status.
6. The diff contains only the named test file; E2 close semantics, account values, activity journal, and retry/freeze assertions remain intact.

## Test Strategy

- Run `mvn -q "-Dtest=StockMarketModelCareerCloseTest" test` in `StockMainAction/`.
- Run scoped `git diff --check` for the test file and this Phase record.
- Do not run the full Maven suite or UI.

## Expected Evidence

- 9/9 focused test result.
- Diff review showing only fixture delegation and test-only raw-history access changes.
- Source evidence that the delegate's `OrderBook.cancelOrder()` invokes the existing model Career admission check.
- Source evidence that Career `PersonalAI` and `StockMarketModel` logger facades write to private buffers and do not call global listeners.
- Independent Terra Max review because the tests exercise trading close, account release, and cross-day state.

## Risks

- If any close assertion accidentally reads the proxy's empty superclass book instead of the delegate, the fixture would stop testing real Career state. Keep delegation for `getBuyOrders()`, `getSellOrders()`, and `cancelOrder()` and retain assertions against the delegate's activity journal and account state.
- The inert proxy has no Career model reference; its `cancelOrder()` must always delegate. The explicit unauthorized-cancel assertion proves the delegate still enforces the receipt boundary.
- The test source is untracked in the current worktree, so a clean Git baseline may not be reconstructable.

## Rollback

- Revert only this test fixture repair. Keep production capability enforcement, raw-history denial, and all existing E2 close behavior unchanged.

## Open Questions

- None. If the test cannot preserve delegated Career receipt enforcement without production changes, stop and report the Phase as blocked rather than adding a production seam.

## Implementer Boundary

- The Worker owns only `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerCloseTest.java`.
- Do not edit production code, other tests, or this Phase file. The Main Agent owns progress documentation after review.
- This transaction/close fixture task requires a `gpt-6.1-terra` Worker and independent `gpt-6.1-terra` Reviewer, both at `max` reasoning.

## Root Cause and Initial Implementation Evidence (2026-11-12)

- The Worker changed only this Phase's named test file: the proxy now has an inert null-model superclass and delegates order reads/cancel to the original model-owned Career OrderBook; raw transaction assertions use the test-only history accessor; the unauthorized delegated cancel is rejected without changing the working order.
- Before the observer expectation was corrected, the focused class reported **8/9 pass, 1 failure, 0 errors**. The remaining observer test expected Career `PERSONAL_AI` and `CAREER_CLOSE` records to reach the global `MarketLogger.LogListener`.
- Root-cause source evidence: Career `PersonalAI` routes through `StockMarketModel.recordPersonalAIMarketLog()` into its private model buffer; Career close diagnostics route through `recordStockMarketModelLog()` into a separate private model buffer. Both buffers synchronously append bounded data and invoke no listener. The approved PersonalAI and StockMarketModel logger Phases prohibit sending Career records to the global listener; the old observer assertion was stale and its timeout was not a production close deadlock.
- Planner reconciled the test contract: the listener now serves only as a leakage detector; the test drains the EDT queue and asserts that no matching Career diagnostic escapes, while preserving the expected close result. Do not change production logging or weaken the Career privacy boundary.
- The first run after the fixture migration passed 8/9 with one failure in the stale positive-listener assertion; the subsequent corrected run is recorded below. This work remains test-only and does not claim E3A.7 or overall playability complete.

## Implementation Evidence (2026-11-12)

- The Worker changed only `StockMarketModelCareerCloseTest.java`: five `CloseBookProxy` instances use an inert `super(null, CLOCK)` shell, while order reads/cancellation still delegate to the original model-owned Career OrderBook. The Career raw-history assertions now use `CareerModelTestAccess.transactionHistory(model)`.
- The proxy rejects an out-of-admission cancel through the original Career OrderBook; the test confirms the order and account snapshot remain unchanged.
- The stale observer test now runs close through a bounded executor, confirms `IN_DOUBT` returned, drains the EDT, and asserts the global listener did not see a matching PersonalAI cancel or Career close diagnostic. It no longer expects a global callback or reenters the root from that callback; it does not inspect the private buffers or assert listener reentrancy behavior.
- `mvn -q "-Dtest=StockMarketModelCareerCloseTest" test`: **9 tests, 0 failures, 0 errors, 0 skipped**.
- The production logger routes were not changed. The test file is untracked in this worktree, so Git cannot reconstruct its pre-Phase baseline; source review and the 9/9 test result are the available evidence.
- Independent Terra Max review found no P0/P1 blockers. It recorded two P2 residuals: (1) the listener negative assertion can be masked by global level/category filtering unless a same-category/level positive sentinel is calibrated; (2) the three-second Future timeout does not guarantee process cleanup if the worker remains deadlocked, because session close can still wait on the root lock. The reviewer also noted that the test no longer dynamically proves observer reentrancy/lock ordering, and that untracked test sources prevent a baseline diff comparison. These limits do not contradict the scoped 9/9 result or the source-backed Career-private logger route. Full Maven suite, UI, and overall playability remain outside this Phase.

## Acceptance Results

1. **PASS** — the focused Maven run completed 9 tests with zero failures, errors, or skips; the close path returned the expected `IN_DOUBT` result within the test timeout.
2. **PASS** — Career history assertions use `CareerModelTestAccess.transactionHistory(model)`; no production getter guard was changed in this Phase.
3. **PASS** — the inert proxy delegates order reads and cancellation to the original model-owned Career OrderBook.
4. **PASS** — the proxy's out-of-admission cancellation is rejected, and the working order/account snapshot assertions remain intact.
5. **PASS WITH LIMITATION** — after EDT drain, the listener saw no matching Career diagnostics. Review notes that global logger filtering could mask an accidental emission; the test does not claim private-buffer completeness or observer reentrancy/lock-order proof.
6. **PASS WITH BASELINE LIMITATION** — the Worker changed only the named test source and production source was not edited for this Phase. Because the test source is untracked, Git cannot independently reconstruct its pre-Phase diff; review confirmed the close/account/activity/retry assertions remain in the source.
