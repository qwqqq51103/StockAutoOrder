# ADR — Career Stock owner alias migration

## Status

Accepted for phased implementation on 2026-11-12. This decision adds no new market fact or gameplay value. It applies the existing E3A.7 rule: migrate trusted consumers before denying Career access to a live model owner alias.

## Context and current-state evidence

- `StockMarketModel.getStock()` returns the live `Stock` owner on GENERAL/Legacy/News Sandbox and detached RESTORING routes. Career now rejects the public getter before returning that owner; direct Career `Stock.setPrice()` and `setVolume()` mutations also require model/order-book admission receipts.
- Immutable Career quote reads already use `captureStockSnapshot()`. That method takes the model lifecycle lock and requires a commandable active session, so it is not a general replacement for reads during root claim or while OrderBook holds its engine lock.
- `MainForceStrategyWithOrderBook.manageOutdatedOrders()` previously read `model.getStock().getPrice()`. Model bootstrap injects the same `Stock` into Main Force, and Career has now migrated that single read to the injected owner while GENERAL keeps the previous getter.
- `GameSessionRuntime` reads the stock symbol at six Career-active/root-claim points: initial root claim; formal trading workspace; public market intelligence; player research workspace; research evidence attachment; and player trade-evidence projection.
- `publishAtBoundary()` constructs a journal from `newModel.getStock().getName()` while the new model is still a detached RESTORING candidate. That Legacy publication path is lifecycle-sensitive and is explicitly excluded from mechanical replacement.
- OrderBook reads the current stock price and commits price writes in existing matching paths. Price writes are governed by the model lifecycle lock, the applicable engine lock, and an admission receipt. OrderBook migration therefore requires a separate owner capability design and acceptance evidence.

## Constraints

- Career may receive only public market facts and fixed-purpose scalar metadata; a live `Stock` owner must not escape.
- Do not call `captureStockSnapshot()` during root claim, from a RESTORING candidate, or while holding an OrderBook engine lock if that would acquire the lifecycle lock in reverse order.
- Preserve tick, fill, receipt, price-write, and account-settlement order. Do not synthesize quote changes or add a public mutation bridge.
- GENERAL, Legacy, News Sandbox, and detached RESTORING behavior remain compatible until each has an explicitly scoped migration.
- A query method crossing from `StockMarketModel` to the session package must return only a fixed-purpose `String`; it must not accept caller callbacks or expose a general owner/data accessor.

## Decision

### Main Force consumer

On the fixed Career information route, `manageOutdatedOrders()` reads `stock.getPrice()` from the `Stock` injected into the Main Force actor at model construction. GENERAL retains `model.getStock().getPrice()`. No new lock, callback, model accessor, or OrderBook change is introduced.

### Session symbol projection

Add a `public final` fixed-purpose model query, `getCareerMarketSymbol()`, that:

1. rejects calls unless the constructor-fixed Career information route is active;
2. reads `getName()` from the model-owned `stock` field directly;
3. returns only the symbol `String`;
4. does not acquire the lifecycle or engine lock, invoke caller code, or return `Stock`.

In the six active/root-claim `GameSessionRuntime` call sites, Career uses this query while GENERAL uses the original `model.getStock().getName()` expression. `publishAtBoundary()` RESTORING preparation at its current call site is unchanged.

### OrderBook owner boundary — deferred implementation

When OrderBook migration is scheduled, preserve its existing public constructor descriptors for non-Career callers. A Career book may receive only model-issued, private-held, fixed-purpose capabilities bound to the exact model and book. The quote reader remains read-only and may return a price scalar without acquiring lifecycle/engine locks. Committed price writes use a separate Career writer capability; it verifies the current lifecycle/engine-lock/receipt conditions and delegates to the same `Stock.setPrice()` guard. The writer is only invoked at the existing `applyBookFillLocked()` committed-fill write point: receipt and locks prove an admitted transaction context, but do not independently prove that a fill occurred. Neither capability exposes a public getter/setter, caller callback, or `Stock` reference. The existing `updateStockPriceLocked()` null-owner no-op behavior is preserved. Each capability migration requires its own Phase and focused matching/receipt/failure evidence.

## Alternatives considered

- **Deny `getStock()` before migrating consumers:** rejected; it breaks Career Main Force, root/session symbol reads, and OrderBook price handling.
- **Replace every read with `captureStockSnapshot()`:** rejected for root claim, RESTORING candidates, and engine-lock paths because the snapshot method acquires lifecycle state and requires an active commandable session.
- **Expose a general scalar/owner callback API:** rejected; it expands query or mutation authority and obscures which facts are available in Career.
- **Move price writes or combine fill logic:** rejected; it risks changing committed-fill ordering, lock ownership, receipt checks, and frozen failure semantics.

## Trade-offs

- A Career-only symbol query adds a narrow cross-package model method but preserves the model as owner and returns no mutable alias.
- Main Force reads the same injected owner already used by its decision path; Legacy retains the old dynamic model getter semantics.
- The owner alias stays open until all reachable trusted consumers, including OrderBook and runtime readers, have separate migration evidence.
- These boundaries protect normal application call paths; they are not an in-process reflection or hostile-plugin security boundary.

## Migration and compatibility

1. Main Force order-maintenance read migrated; fixed-seed Career and Legacy focused tests passed 6/6 and independent review found no P0–P3 (`PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_STOCK_READ_BOUNDARY.md`).
2. Migrate the six active/root-claim session symbol reads through the Career-only String query; leave the RESTORING publication call unchanged. The implementation and targeted Career runtime tests are tracked in `../implementation/PHASE_3B_10_E3A_7_CAREER_RUNTIME_STOCK_SYMBOL_READ_MIGRATION.md`; its targeted tests passed 23/23 and independent review found no P0/P1/P3, with a P2 residual for per-projection symbol assertions.
3. Implemented the read-only Career OrderBook scalar capability in `../implementation/PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_STOCK_PRICE_READ_CAPABILITY.md`; its targeted alias/capability test passed 8/8 and Terra Max review passed with one P2 slippage-effect assertion gap. Receipt-backed OrderBook price writes remain a separate Phase that must preserve exact receipt and lock order.
4. The separate committed Career price writer is implemented at the existing `applyBookFillLocked()` write point; its four focused test classes passed 39/39, including a Career player receipt market fill. Terra Max review found no P0/P1/P2, and its P3 history-wording suggestion was fixed. It preserves the quote reader's read-only contract, receipt/lock checks, null-owner no-op, and post-commit failure boundary. See `../implementation/PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_COMMITTED_PRICE_WRITE_CAPABILITY.md`.
5. The production consumer re-inventory found no remaining reachable Career raw Stock dependency: Main Force, six runtime symbol reads, and OrderBook price reads/writes are migrated; remaining Controller/intervention/capture uses are Career-gated, and restore uses a detached RESTORING model. The public `getStock()` now denies only on the constructor-fixed Career route; 11 focused classes passed 64/64. `StockMarketModelCareerCloseTest` retains seven unrelated fixture/API errors documented in `../implementation/PHASE_3B_10_E3A_7_CAREER_STOCK_GETTER_FAIL_CLOSED.md`. Other route identity and all other alias/persistence gates remain separate.

GENERAL/Legacy/News Sandbox getter behavior is unchanged. Career public symbol and quote facts remain the same. Any future stock hot-swap, multi-symbol session, changed price source, or changed receipt/lock order reopens this ADR before further migration.

## Rollback

Rollback a consumer migration together with its Career-only accessor or capability and its test/documentation. Do not close `getStock()` while any required internal consumer still depends on it. Rollback reopens the affected owner alias and keeps Career launch/persistence gates closed; it must not be reported as completing E3A.7.

## Reopen triggers

- Stock replacement, multiple symbols, or a new market identity source.
- Any change to fill commit order, price source, lifecycle/engine lock order, admission receipts, or frozen failure semantics.
- Career snapshot restore/publish or Controller access becomes enabled.
- A new public consumer can obtain the symbol query/capability outside the intended Career runtime path.

