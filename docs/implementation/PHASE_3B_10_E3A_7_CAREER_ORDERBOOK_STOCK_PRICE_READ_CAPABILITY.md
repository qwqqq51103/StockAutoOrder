# Phase 3B.10 E3A.7 — Career OrderBook stock-price read capability

## Status

`DONE_WITH_RESIDUAL_RISK`. The two Career OrderBook current-price read paths now use a model-issued scalar capability. Price writes, the raw `getStock()` alias, and settlement order remain unchanged. The targeted alias/capability test passed 8/8. Independent Terra Max review found no P0/P1; one P2 remains because the market-order test does not assert how a changed reference price affects the slippage boundary.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_STOCK_PRICE_READ_CAPABILITY`

## Goal

Allow Career OrderBook to read the current model-owned stock price without calling the public raw-owner `StockMarketModel.getStock()` getter.

## In Scope

- Add a private-constructor, model-held `CareerOrderBookStockPriceReader` capability bound to its exact Career model and OrderBook.
- Because OrderBook is constructed before Stock, resolve the model-owned Stock only when the scalar read is invoked; do not capture an uninitialized Stock.
- Pass the capability only from `StockMarketModel.initializeSimulationCore()` to its Career OrderBook.
- Preserve existing public constructor descriptors. Any fixed Career OrderBook construction without the model-issued capability must reject before publication-executor allocation; non-Career construction rejects a Career-only capability.
- Route Career `OrderBook.getCurrentStockPrice()` and `modelStockPriceOrBest()` through the capability. Keep the existing GENERAL/Legacy/Sandbox getter paths and price fallback behavior.
- Add narrowly targeted tests for Career scalar read/market-order reference behavior and cross-model/book identity rejection.
- Update the owner-alias ADR, raw-information parent, and `gaps.md`.

## Out of Scope

- `updateStockPriceLocked()` or `applyBookFillLocked()` price writes; keep the current committed-fill write path unchanged.
- Tick `processOrders(stock)` write path, fill ordering, settlement, receipt issuance, exception/freeze behavior, or engine/lifecycle lock order.
- Career `StockMarketModel.getStock()` denial.
- GameSessionRuntime symbol reads, already handled by the preceding Phase.
- Career startup, persistence/restore, E3B/E3C, E4, or UI.

## Architecture Decision Reference

- `docs/architecture/adr-career-stock-owner-alias-migration.md`, “OrderBook owner boundary — deferred implementation”: the capability must be private-held, fixed-purpose, model/book-bound, return a scalar, and add no lifecycle/engine lock to price reads.
- `docs/architecture/adr-career-information-boundary-e3a7.md`, Model/session boundary: migrate trusted consumers before denying live owner getters.

## Dependencies

- `StockMarketModel` constructs the OrderBook before constructing its `Stock`; the read capability must late-resolve owner stock at use time.
- Existing Career `Stock.setPrice()` guard remains authoritative for writes and requires current lifecycle/engine locks plus a valid `SET_MARKET_DATA` receipt.
- Market buy/sell currently call `modelStockPriceOrBest()` under `OrderBook.engineLock`; public `getCurrentStockPrice()` may be called without that lock. The capability must support both contexts without acquiring lifecycle or engine locks.
- Main Force stock-read and GameSessionRuntime symbol-read children are complete; the raw model getter remains open for OrderBook writes.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java` or a focused Career stock-access test.
- Relevant existing Career mutation/lifecycle tests as narrowly required.
- This Phase, `docs/architecture/adr-career-stock-owner-alias-migration.md`, the raw-information parent, and `docs/architecture/gaps.md`.
- Contract addition: only the model-issued capability may return a current-price scalar to its exact Career OrderBook; it returns no Stock reference and provides no write operation in this Phase.

## Acceptance Criteria

1. The model creates the capability only for its constructor-fixed Career route and injects it only into the OrderBook built by that model.
2. The capability rejects the wrong model/book identity and reads the owner Stock only after initialization.
3. Career `getCurrentStockPrice()` and both market-order reference paths read through the capability without calling `model.getStock()`.
4. GENERAL/Legacy/Sandbox keep the previous model getter and fallback behavior.
5. `updateStockPriceLocked()`, `applyBookFillLocked()`, tick `processOrders(stock)`, account settlement, receipts, lock order, and fill publication order are unchanged.
6. No getter guard is added; raw Career `getStock()` remains available for the still-unmigrated committed price-write path.

## Test Strategy

- Run the smallest targeted set that covers the Career capability guard plus Career market-order reference/read path and one existing Legacy OrderBook price behavior test.
- Verify the capability's Career construction gate executes before publication-executor allocation by source review, and test that a reader rejects another model's OrderBook; avoid starting services or the UI.
- Run a bounded source check that both Career read sites use the capability and the write sites remain textually on the original route.
- Do not run the full Maven suite or UI.

## Expected Evidence

- Source locations showing exact model/book binding, late stock resolution, read-only scalar operation, and two migrated Career call sites.
- Targeted test output, scoped whitespace check, and independent review.
- Explicit diff/evidence that fill write code, existing receipt guards, and constructor descriptors are preserved.

## Risks

- Constructor overload changes can accidentally move Career validation after executor allocation; validation must occur before executor creation.
- A read capability that captures the Stock during OrderBook construction would capture `null` because model bootstrap constructs the book first.
- Requiring lifecycle locking for a read can invert the existing engine-lock → Stock monitor path; do not add such locking.
- Other OrderBook code and Career writes still depend on `getStock()`. This Phase cannot be described as closing that alias.
- The worktree contains extensive unrelated dirty source; review must assess the scoped capability and read sites without reverting or attributing other changes.

## Rollback

Restore the two Career reads to the original model getter, remove the capability injection and its tests/docs, and keep the raw getter open. Do not leave the Career getter denied while reverting the capability.

## Open Questions

- None for read-only capability semantics. Receipt-backed price writes and the later Career getter denial remain separate Phases.

## Implementer Boundary

Modify only the Career stock-price read capability, its model-to-OrderBook injection/constructor validation, the two read call sites, focused tests, and linked records. Do not change price writes, matching/fill/accounting order, receipts, lock policy, persistence, UI, or `getStock()`.

## Implementation Evidence

- Career model construction creates the private-constructor reader before OrderBook construction, injects it into the exact Career book, then binds the completed book identity. The owner Stock is resolved at read time after model bootstrap.
- `getCurrentStockPrice()` and `modelStockPriceOrBest()` use the capability on Career; their GENERAL/Legacy/Sandbox getter paths and existing market-order fallback remain unchanged.
- `updateStockPriceLocked()`, `applyBookFillLocked()`, and tick `processOrders(stock)` remain on the existing write path. Constructor validation rejects missing/foreign Career-only capability before creating the publication executor.
- `mvn -q -Dtest=StockMarketModelCareerAliasGuardTest test`: **8/8 PASS**.
- Bounded source inventory confirms both Career read sites and unchanged write sites. Scoped `git diff --check` reported no whitespace errors; only existing line-ending conversion warnings appeared.
- Independent Terra Max review found no P0/P1 and approved the Phase with one P2 residual: the Career market-buy case checks a non-null result but does not test a changed stock price's effect on the slippage boundary. The reviewer also notes the extensive pre-existing dirty worktree prevents reconstructing a clean pre-slice diff baseline. No full Maven suite or UI validation was run.

## Review and Residual Risk

- **Review result:** passed; no P0/P1, one P2, no P3.
- **P2:** `StockMarketModelCareerAliasGuardTest` verifies the Career price scalar and exercises the market-buy reference path, but does not assert fill/slippage behavior after the reference price changes. The production reference value participates in the buy/sell slippage limits. Keep this as follow-up evidence debt; no incorrect production calculation was identified.
- **Diff baseline:** the worktree contains extensive earlier uncommitted changes, so the reviewer inspected the current price-write, receipt, and fill paths but could not prove from Git history alone that every such line was unchanged by this slice.
- **Validation boundary:** the focused 8/8 test passed. The full Maven suite, UI, and live playability were not verified.
