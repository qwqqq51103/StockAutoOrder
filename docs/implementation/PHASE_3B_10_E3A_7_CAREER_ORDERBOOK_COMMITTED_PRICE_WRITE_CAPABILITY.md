# Phase 3B.10 E3A.7 — Career OrderBook committed price-write capability

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase migrates only the Career OrderBook's existing committed-fill write to a model-issued exact-book capability. It preserves the current fill point, receipt and lock checks, `Stock.setPrice()` guard, null-owner no-op, and committed-failure freeze behavior. Four scoped test classes passed 39/39. Terra Max review found no P0/P1/P2; one P3 history-wording suggestion was fixed.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_COMMITTED_PRICE_WRITE_CAPABILITY`

## Goal

Keep Career committed execution prices owned by the model without using `StockMarketModel.getStock()` or a caller-provided `Stock` as the write authority, while preserving matching, settlement, receipt, lock, and failure semantics.

## In Scope

- Add a separate model-issued `CareerOrderBookCommittedPriceWriter`, private-held by the Career model and bound once to its exact `OrderBook`.
- Inject the writer only into that model's Career OrderBook; preserve every existing public constructor descriptor and validate missing/foreign Career writer arguments before publication-executor allocation.
- At the existing write point in `OrderBook.applyBookFillLocked(...)`, route Career writes through the writer. The writer verifies exact model/book identity, fixed Career route, and `assertCareerStockMutationAdmitted()` before delegating to the current model-owned `Stock.setPrice()`.
- Keep the existing `CareerOrderBookStockPriceReader` read-only; do not add a write method to it.
- Preserve `processOrders(Stock)` Career identity admission, and keep Legacy/GENERAL/Sandbox caller-Stock/model-Stock routing unchanged.
- Preserve current no-op behavior when the model Stock is null at the write point.
- Add focused tests for accepted Career committed writes, mutation admission rejection, and the existing post-commit setter-failure/freeze boundary.
- Update this Phase, the owner-alias ADR, `gaps.md`, and the owner inventory with results and residual risk.

## Out of Scope

- Changing the execution-price source, committed-fill timing, previous-price calculation, account/journal order, fill publication, or Career freeze semantics.
- Changing admission receipt types, issuance, validity, lifecycle/engine lock order, or `Stock.setPrice()` guard behavior.
- Creating a general-purpose model setter, a public writer accessor, callbacks, or a `Stock`-returning API.
- Changing Career null-Stock behavior from the current no-op to an exception/freeze.
- Changing `processOrders(Stock)` non-Career behavior, constructors' existing descriptors, `getStock()`, persistence, UI, or other owner consumers.
- Closing the raw `getStock()` alias or claiming E3A.7 Gate A/B complete.

## Architecture Decision Reference

- `docs/architecture/adr-career-stock-owner-alias-migration.md`, OrderBook owner boundary.
- Architect decision for this slice: retain the reviewed `CareerOrderBookStockPriceReader` as read-only and add a separate exact-book writer. Receipt and locks establish an admitted transaction context but do not prove a fill; the writer is reachable only from the existing committed-fill write point.
- The accepted read Phase is `PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_STOCK_PRICE_READ_CAPABILITY`. It passed Terra Max review with one P2 residual: its market-order test does not assert the slippage effect of a changed reference price. This residual does not change the writer contract.

## Dependencies

1. The read-only Career price capability Phase is complete with residual risk documented.
2. The accepted owner-alias ADR and existing Career Stock mutation admission remain in force.
3. Career `Stock.setPrice()` remains the authoritative final guard.
4. Existing post-commit engine failure handling continues to freeze Career without rolling back already committed trade state.

No open product or economic value is introduced by this Phase.

## Affected Modules / Files / Contracts

### Production

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - Create and bind a private Career committed-price writer to the exact model and OrderBook.
  - Reuse `assertCareerStockMutationAdmitted()`; do not add locks or alter receipt issuance.
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
  - Add a compatible constructor overload for writer injection; keep previous descriptors.
  - At `applyBookFillLocked(...)`, choose the writer only for the Career route; keep existing non-Career `stock.setPrice()` / `updateStockPriceLocked()` behavior.
  - Keep FOK, tick `processOrders(Stock)`, market-buy, and market-sell callers flowing through the same fill method.
- `StockMainAction/src/main/java/StockMainAction/model/core/Stock.java`
  - No production change expected; its current synchronized setter and Career admission guard remain authoritative.

### Tests

- Prefer focused additions in `StockMainAction/src/test/java/StockMainAction/model/core/OrderBookCareerStockPriceCommitterTest.java` or the existing Career model/orderbook test if it provides a smaller natural fixture.
- Reuse `StockMarketModelCareerLifecycleTest#committedFillIsPublishedBeforeIdentifiableEngineFailureFreezesCareer` for committed setter failure behavior.
- Reuse the narrow relevant Career admission cases and existing `OrderBookAccountingTest` cases rather than duplicating unrelated settlement coverage.

### Architecture / phase records

- `docs/architecture/adr-career-stock-owner-alias-migration.md`
- `docs/architecture/gaps.md` §2.48
- `docs/architecture/career-continuation-owner-inventory.md`
- This Phase document

## Current-State Constraints

- `OrderBook.applyBookFillLocked(...)` first adjusts remaining order quantities and then writes the execution price. FOK batch commits, continuous matching, tick processing, and market orders converge on this method.
- Career `Stock.setPrice()` requires lifecycle lock, OrderBook engine lock, and a valid `SET_MARKET_DATA` admission receipt. The writer must call the same setter so its guard remains authoritative.
- `processOrders(Stock)` validates a non-null Career argument against the model's owner. Non-Career routes preserve the caller-provided Stock behavior.
- Existing `updateStockPriceLocked()` is a no-op if the model or its Stock is null. This Phase preserves that behavior.
- If the setter fails after account settlement and fill journaling, Career follows the existing committed-engine-failure publication/freeze path; committed account state is not rolled back.
- Architect evidence: OrderBook's current post-commit fill point is in `OrderBook.java`; the admission guard is in `StockMarketModel.assertCareerStockMutationAdmitted()`; `Stock.setPrice()` updates `previousPrice` and current price under its existing guard.

## Acceptance Criteria

1. The Career writer is model-issued, private-held, bound once to the exact Career model and OrderBook, and exposes neither `Stock` nor callback/general setter authority.
2. The quote reader remains read-only. Existing public constructor descriptors remain available; missing/foreign writer on a Career-only construction is rejected before the publication executor is allocated.
3. Career committed fills write the execution price at the existing `applyBookFillLocked(...)` point through the writer and the same `Stock.setPrice()` method; `previousPrice` behavior remains unchanged.
4. Writer admission checks require the existing lifecycle/engine-lock/receipt context. The writer is called only from the existing committed-fill seam; no new trade token, synthetic fill, or price-only mutation path is introduced.
5. FOK, tick `processOrders(Stock)`, market buy, and market sell continue to converge on the same committed-fill write point. Non-Career Stock-selection behavior remains unchanged.
6. A null model Stock retains the current no-op behavior. A setter exception after a committed fill retains the current failure publication and Career freeze behavior without reversing committed account/journal state.
7. Unauthorized direct Career Stock writes remain rejected without changing price state.
8. `getStock()` remains open; this Phase makes no owner-alias closure or overall playable-completion claim.

## Test Strategy

- Add the smallest deterministic targeted test(s) proving a Career committed fill updates current and previous price through the model-owned Stock.
- Cover or reuse one tick/`processOrders(Stock)` commit and one player market commit; rely on bounded source inventory to verify FOK and both market sides still share `applyBookFillLocked(...)` rather than duplicating broad matching tests.
- Run the existing focused committed-fill failure/freeze case and the narrow Career mutation-admission case relevant to `SET_MARKET_DATA`.
- Run only the selected Maven test classes/methods and compilation through Maven's targeted test invocation; do not run the full Maven suite or UI unless a targeted failure shows it is needed. This follows the user's instruction to avoid overvalidation while testing the changed transaction boundary directly.
- Perform a bounded source inventory and scoped `git diff --check`. Do not start services.

## Expected Evidence

- Targeted test output covering successful Career price commit, a Career admission rejection, post-commit failure/freeze, and non-Career compatibility.
- Source evidence showing writer issuance/binding, constructor validation before executor allocation, exact committed-fill-only writer call, and unchanged receipt/lock/setter paths.
- Scoped whitespace check and independent Terra Max review.
- Updated ADR, gap, owner inventory, and this Phase status; record residual risk if review identifies P2/P3.

## Risks

- A writer exposed outside `applyBookFillLocked(...)` could permit a price-only mutation under a valid but unrelated receipt; keep its authority private and its only production call site at the committed-fill point.
- A stale or foreign model/book binding could update the wrong Stock; verify exact identity and resolve the current model owner only at use time.
- Adding lock acquisition or changing receipt timing could invert current lifecycle/engine ordering or change committed failure semantics; do neither.
- Changing null-owner behavior or using a passed `Stock` as Career write authority would be a behavioral change outside this Phase.
- The worktree contains broad earlier dirty changes. Inspect and preserve them; do not attribute unrelated diffs to this Phase.

## Rollback

- Remove only the new writer capability/injection and Career dispatch, restoring the previous `applyBookFillLocked(...)` write split.
- Retain the reviewed read-only capability and its tests/docs.
- Keep public `getStock()` available and preserve Career startup/persistence gates.
- Do not reverse deployed committed trades; continue to use the existing freeze/recovery behavior for committed failures.

## Open Questions

- None for this slice. The writer is separate from the read capability; null-owner behavior, receipt/lock policy, write point, and failure semantics are fixed by the accepted ADR and source evidence.

## Implementer Boundary

Modify only the Career committed-price writer capability and its model-to-OrderBook injection/constructor validation, the Career branch at the existing `applyBookFillLocked(...)` write point, focused tests, and the linked architecture/phase records. Do not change `Stock.setPrice()`, receipt issuance, lock order, fill/accounting/journal order, non-Career behavior, public getters, persistence, or UI.

## Implementation Evidence

- `StockMarketModel` privately creates the writer only for the fixed Career route, injects it into its OrderBook, and binds it once after assigning that exact book. The writer returns no Stock and has no public model getter.
- `OrderBook` keeps all prior constructor descriptors and adds a writer overload. Career capability validation runs before publication-executor allocation; non-Career routing rejects injected Career capabilities.
- `applyBookFillLocked(...)` calls the writer only on Career. The writer checks exact model/book identity, rechecks existing Career stock mutation admission, and delegates to the current model Stock's existing `setPrice()`. Null owner remains a no-op. FOK, tick, market buy, and market sell still converge on this method.
- Targeted command `mvn -q -Dtest=StockMarketModelCareerLifecycleTest,StockMarketModelCareerAliasGuardTest,StockMarketModelCareerMutationAdmissionTest,OrderBookAccountingTest test`: **39/39 PASS**. Includes both a TICK fill and an actual Career player market-buy fill under its player receipt, each asserting current and previous price.
- A first attempt to select individual methods failed in the project's Surefire 2.12.4 selector parser before test execution; rerunning the same bounded scope by four test classes passed. No full suite, service, or UI validation was run.
- Scoped `git diff --check` found no whitespace errors; only existing line-ending conversion warnings appeared. Terra Max review passed with no P0/P1/P2; one P3 history-wording suggestion in `gaps.md` was fixed.

## Review and Residual Risk

- **Review result:** passed; no P0/P1/P2. One P3 requested historical wording in `gaps.md` be marked as point-in-time; that wording was corrected.
- The reviewer confirmed the successful Career player market buy actually filled under the player receipt and verified quantity, average price, current price, and previous price. FOK, player market sell, null-owner behavior, and the wider source baseline were checked by call-chain/source review rather than separate new runtime cases.
- The worktree has extensive earlier dirty/untracked files, so Git cannot independently reconstruct every pre-slice line. Full Maven suite and UI were intentionally not run.
