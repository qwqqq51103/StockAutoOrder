# Phase 3B.10 E3A.7 — Career runtime stock-symbol read migration

## Status

`DONE_WITH_RESIDUAL_RISK`. The six active/root-claim Career market-symbol reads in `GameSessionRuntime` now use the accepted fixed-purpose String query. GENERAL keeps the prior getter behavior, and `StockMarketModel.getStock()` remains open. Targeted tests pass 23/23; independent review found no P0/P1/P3 and recorded one P2 test-coverage residual.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_RUNTIME_STOCK_SYMBOL_READ_MIGRATION`

## Goal

Keep the market symbol available to Career session and research projections without exposing a live `Stock` owner through `StockMarketModel.getStock()`.

## In Scope

- Add `StockMarketModel.getCareerMarketSymbol()` as a `public final`, Career-only, fixed-purpose query that reads the model-owned `Stock.getName()` and returns only a `String`.
- Reject the query outside the constructor-fixed Career information route.
- Migrate the six active/root-claim `GameSessionRuntime` call sites, using the new model query for Career and the original `model.getStock().getName()` expression for GENERAL.
- Add focused tests for the query's Career contract and run existing Career runtime capture/research tests.
- Update the stock-owner alias ADR, raw-information parent, and `gaps.md`.

## Out of Scope

- `publishAtBoundary()` detached RESTORING preparation at `newModel.getStock().getName()` (currently near line 1409); preserve this Legacy path exactly.
- Guarding or changing `StockMarketModel.getStock()`.
- OrderBook stock-price reads/writes, new capabilities, matching, receipts, locks, tick-size, or price source.
- Career startup, persistence/restore, E3B/E3C, E4, or UI.

## Architecture Decision Reference

- `docs/architecture/adr-career-stock-owner-alias-migration.md` — accepted Career-only symbol query contract, runtime migration, RESTORING exclusion, compatibility, rollback, and reopen triggers.
- `docs/architecture/adr-career-information-boundary-e3a7.md`, Model/session boundary — trusted consumers migrate before Career raw owner getters are denied.

## Dependencies

- `StockMarketModel` owns a constructor-fixed Career information route and a stable model-owned `Stock` whose name is immutable.
- `GameSessionRuntime` already holds the root lifecycle lock for active root queries; the new query must not acquire that lock again or ask the caller to provide callbacks.
- `captureStockSnapshot()` remains unsuitable for root claim, RESTORING candidates, and engine-lock call paths.
- The prior `PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_STOCK_READ_BOUNDARY` is `DONE_WITH_RESIDUAL_RISK`; its migration does not close the raw getter.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java`
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerCaptureTest.java`
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimePlayerResearchTest.java`
- This Phase, `docs/architecture/adr-career-stock-owner-alias-migration.md`, `docs/architecture/adr-career-information-boundary-e3a7.md`, the raw-information parent, and `docs/architecture/gaps.md`.
- Contract addition: Career callers may obtain only the current market symbol as a String; no Stock reference, callback, or general market-data query is added.

## Acceptance Criteria

1. `getCareerMarketSymbol()` returns the model-owned stock name on the fixed Career route and throws before reading it on non-Career routes.
2. The six in-scope Career call sites use the Career-only query; GENERAL retains the original model getter behavior.
3. The detached RESTORING `publishAtBoundary()` symbol read remains unchanged.
4. The six migrated source sites pass the symbol from the Career-only query to the existing runtime projections without changing their other facts or generation boundaries; the fixed-purpose query's scalar result is directly tested.
5. No lifecycle/engine lock ordering, session generation, event, journal, research, or publication behavior changes; `getStock()` remains open.

## Test Strategy

- Run only `mvn -q -Dtest=StockMarketModelCareerAliasGuardTest,GameSessionRuntimeCareerCaptureTest,GameSessionRuntimePlayerResearchTest test`.
- Assert the Career-only query result and non-Career denial in the targeted alias-guard test.
- Use the existing Career capture/research cases to exercise runtime projections and root claim; do not run the full Maven suite or UI.
- Perform a bounded source check for all six migrated call sites and confirm the RESTORING publication call remains as before.

## Expected Evidence

- Source evidence for the fixed-purpose Career-only String method and all six call sites.
- Targeted test results, scoped whitespace check, and independent review.
- Explicit evidence that line 1409 RESTORING preparation is unchanged and `getStock()` is still not guarded.

## Risks

- `GameSessionRuntime` construction performs root claim before the active runtime is published; the new query must work in that lifecycle state without calling `ensureSessionCommandable()` or taking lifecycle locks.
- The method uses `Stock.getName()`, which synchronizes on the Stock monitor; it must not call back into the model or acquire other locks.
- `StockMarketModelCareerAliasGuardTest` and some runtime tests live in a dirty/untracked worktree; record this baseline limitation if it affects review evidence.
- OrderBook remains a required consumer of `getStock()` and still prevents getter denial.

## Rollback

Restore the six original getter reads and remove `getCareerMarketSymbol()` together with its test and progress records. Do not add a Career getter guard as part of rollback; the alias remains open until all required consumers are migrated.

## Open Questions

- None for this accepted scalar contract. The deferred OrderBook capability remains a separate Architecture/Phase gate.

## Implementer Boundary

Modify only the fixed-purpose model query, the six active/root-claim runtime symbol reads, focused tests, and linked documents. Do not alter the RESTORING publish read, OrderBook, locking, matching, storage, UI, or `getStock()` behavior.

## Implementation Evidence

- `StockMarketModel.getCareerMarketSymbol()` rejects non-Career routes before reading the owner and returns only `stock.getName()` on Career; it acquires no model lifecycle or OrderBook engine lock.
- The six intended `GameSessionRuntime` callers use the Career projection through `currentMarketSymbol()` or the equivalent route branch. GENERAL retains `model.getStock().getName()`; `publishAtBoundary()` retains its direct `newModel.getStock().getName()` RESTORING path.
- `mvn -q -Dtest=StockMarketModelCareerAliasGuardTest,GameSessionRuntimeCareerCaptureTest,GameSessionRuntimePlayerResearchTest test`: **23/23 PASS**.
- Bounded source inventory confirmed the six migrated caller sites and unchanged RESTORING call. Independent review found no P0/P1/P3 and recorded the following P2 residual.

## Residual Risk

- **P2 — Per-projection symbol assertions are incomplete.** Career runtime capture/research tests execute the existing paths but do not directly assert `symbol()` on every formal/public/research evidence DTO. The source inventory confirms the shared query route and the alias-guard test asserts the query's scalar value. Add per-projection symbol assertions if a later change alters these projection contracts.
- Full Maven suite and UI behavior were not tested.
