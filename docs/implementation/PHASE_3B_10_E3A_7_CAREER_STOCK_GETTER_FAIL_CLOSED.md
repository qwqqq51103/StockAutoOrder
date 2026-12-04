# Phase 3B.10 E3A.7 — Career Stock getter fail-closed

## Status

`DONE_WITH_RESIDUAL_RISK`. Terra Max independent review found no P0/P1. A P2 compatibility-evidence gap and the documented `CareerClose` test errors remain; this Phase closes only the public Career `getStock()` alias, while all other E3A.7 gates remain open.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_STOCK_GETTER_FAIL_CLOSED`

## Goal

Prevent ordinary Career callers from obtaining the live model-owned `Stock` through `StockMarketModel.getStock()`, while preserving the getter's identity and behavior for GENERAL, Legacy, News Sandbox, and detached RESTORING models.

## In Scope

- Guard `StockMarketModel.getStock()` before returning the field when the constructor-fixed `isCareerInformationRestricted()` route is active.
- Keep the public method descriptor, virtual dispatch, and no-lock behavior; non-Career routes continue returning the same Stock instance (including existing null behavior during construction).
- Add `CareerModelTestAccess.stock(model)` as a test-only fixture helper and migrate direct raw owner access in Career tests.
- Explicitly test Career denial, GENERAL/Legacy/News Sandbox compatibility, and a RESTORING path.
- Update the owner-alias ADR, E3A.7 parent, `gaps.md`, owner inventory, and this Phase.

## Out of Scope

- Changing any other public alias (`getOrderBook`, `getMarketAnalyzer`, actor/runtime getters), Stock setter admission, or OrderBook reader/writer behavior.
- Changing the Controller/View, Career UI, Career launch, snapshot capture/storage, restore semantics, matching, receipt issuance, locks, settlement, or transaction history.
- Making `getStock()` final, adding locks, introducing a new production Stock query, or changing non-Career getter results.
- Declaring E3A.7 Gate A/B, E3B/E3C/E4, or overall playability complete.

## Architecture Decision Reference

- `docs/architecture/adr-career-stock-owner-alias-migration.md` — all trusted production Career consumers must migrate or be explicitly gated before denying the getter.
- `docs/architecture/adr-career-information-boundary-e3a7.md` and `docs/architecture/career-continuation-owner-inventory.md` — Career must not expose live mutable owners.
- Re-inventory evidence: Main Force reads its injected Stock on Career; six active/root-claim runtime symbol reads use `getCareerMarketSymbol()`; OrderBook quote/price writes use exact-book capabilities; Retail's late getter fallback is non-Career-only; MarketIntervention rejects Career before owner access; Controller Career initialization/callbacks are gated; Career capture rejects before the snapshot assembler; restore runs through detached RESTORING state.

No new Architecture Decision is required. If implementation reveals a reachable Career production call still depending on the raw getter, stop and plan that consumer migration instead of bypassing this guard.

## Dependencies

1. Career Main Force, runtime symbol, OrderBook read, and OrderBook committed-write children are reviewed and documented.
2. Career capture/launch/save gates and detached RESTORING behavior remain unchanged.
3. The production call-site inventory is complete for the current tree; no repository subclass overrides `getStock()`.

## Affected Modules / Files / Contracts

### Production

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - Guard `getStock()` before reading/returning the owner on Career only. Do not add a lock or make the method final.

### Test-only and Career fixtures

- `StockMainAction/src/test/java/StockMainAction/model/testing/CareerModelTestAccess.java`
  - Add `public static Stock stock(StockMarketModel model)` using the existing private reflective field helper. Do not add production access.
- Career tests with actual Career calls to `getStock()`:
  - `CareerTradeFailureBoundaryTest`
  - `GameSessionRuntimeCareerCaptureTest`
  - `PlayerOrderBookExposureQueryTest`
  - `PlayerWorkingOrdersQueryTest`
  - `StockMarketModelCareerAliasGuardTest`
  - `StockMarketModelCareerCloseTest`
  - `StockMarketModelCareerEventPolicyTest`
  - `StockMarketModelCareerLifecycleTest`
  - `StockMarketModelCareerTradeHistoryPrivacyTest`
  - `StockMarketModelCareerMutationAdmissionTest`
- `GameSessionRuntimePlayerResearchTest` uses `getStock()` on its Legacy live model while preparing player-trade evidence; it has no Career getter call and is intentionally unchanged.
- `GameSessionSnapshotRestoreTest` exercises `getStock()` on a detached restored model while checking detached-world isolation; the test does not explicitly compare getter identity.

### Documents

- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- `docs/architecture/adr-career-stock-owner-alias-migration.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md` §2.48
- This Phase file

## Acceptance Criteria

1. `getStock()` throws a fixed safe `IllegalStateException` before returning the live field on the constructor-fixed Career route.
2. The method remains public and virtual with its existing signature; no new lock or Stock-returning Career accessor is added.
3. GENERAL, Legacy, News Sandbox, and detached RESTORING routes return the same Stock identity and retain existing null behavior.
4. The current production inventory contains no reachable Career path relying on raw `getStock()`; remaining textual references are non-Career fallbacks, pre-owner-return Career gates, or detached RESTORING use.
5. Career test fixtures use the test-only accessor; a Career caller test proves public getter denial and compatibility tests prove other route identities.
6. OrderBook price/receipt/fill behavior, snapshot/restore gates, and other aliases are unchanged.
7. Only the `getStock()` owner alias is marked closed; overall E3A.7 remains pending.

## Test Strategy

- Run the directly affected Career test classes listed above as one bounded Surefire selection, plus `GameSessionSnapshotRestoreTest`.
- Include the Career denial and Legacy/News Sandbox identity assertions in `StockMarketModelCareerAliasGuardTest`.
- Perform one bounded production/test caller scan to confirm each remaining use is non-Career-only, gated before getter access, or RESTORING-only. Confirm no getter override exists in the repository.
- Run scoped `git diff --check`; do not run the full Maven suite or UI unless a targeted failure requires it.

## Expected Evidence

- Source line showing the Career route check happens before `return stock` and no lock/final modifier was introduced.
- Test output for affected Career fixtures, non-Career identity, and snapshot restore.
- Caller inventory, scoped diff, and independent Terra Max review because this is a high-risk mutable market-owner boundary.
- Updated progress docs that retain E3A.7 `PENDING` and list remaining owner aliases/gates.

## Risks

- Existing Career tests that use the public getter as a fixture will fail until migrated to the test-only helper; do not add a production bypass to satisfy tests.
- A future Career Controller/UI path must use an approved safe projection and remain gated until that exists.
- External subclasses may call or override the getter; no repository override was found. Preserve virtual dispatch to avoid an unnecessary compatibility break outside the known codebase.
- The worktree has extensive earlier dirty/untracked changes; modify only this Phase's files and preserve existing user work.

## Rollback

- Remove only the Career guard and test-only fixture substitutions/helper, restoring the getter alias to open.
- Keep Main Force, runtime symbol, and OrderBook capability migrations in place.
- Keep Career launch/save/restore gates and every other alias boundary unchanged.
- Reopen the `getStock()` item in the owner inventory and E3A.7 gap records.

## Open Questions

- None. External subclass behavior is unknown; retain a virtual method and only change the fixed Career route.

## Implementer Boundary

Modify only `getStock()`'s Career guard, the test-only Stock accessor, the listed Career fixture call sites, focused compatibility assertions, and the linked records. Do not modify production consumers, Controller/View, OrderBook, Stock mutation logic, or persistence behavior. Main Agent may implement directly because no Project Worker is configured; if delegated, the high-risk Worker and independent Reviewer must be explicitly created as gpt-6.1-terra/max.

## Implementation Evidence (2026-11-12)

- `StockMarketModel.getStock()` now checks the constructor-fixed Career information route and throws a fixed `IllegalStateException` before returning the owner. The method remains public, virtual, and lock-free. Its non-Career branch returns the existing `stock` field directly.
- Career test fixtures now read the private Stock only through `CareerModelTestAccess.stock(model)`. `StockMarketModelCareerAliasGuardTest` verifies Career denial plus Legacy/News Sandbox identity compatibility. `GameSessionSnapshotRestoreTest` exercises the detached restored getter and isolated Stock mutation, but does not directly compare getter identity.
- Bounded production scan found remaining calls only on non-Career fallback branches, Controller/intervention/capture paths gated before Career use, detached RESTORING preparation/restore, or the already-migrated capability branches. No production consumer migration was needed for this child.
- The focused selection of 11 relevant classes passed **64/64**: `CareerTradeFailureBoundaryTest`, `GameSessionRuntimeCareerCaptureTest`, `PlayerOrderBookExposureQueryTest`, `PlayerWorkingOrdersQueryTest`, `StockMarketModelCareerAliasGuardTest`, `StockMarketModelCareerEventPolicyTest`, `StockMarketModelCareerLifecycleTest`, `StockMarketModelCareerTradeHistoryPrivacyTest`, `StockMarketModelCareerMutationAdmissionTest`, `GameSessionSnapshotRestoreTest`, and `GameSessionRuntimePlayerResearchTest` (Legacy live model player-research path).
- `StockMarketModelCareerCloseTest` was run separately: 9 tests, 0 assertion failures, 7 errors. Five errors come from its `CloseBookProxy` constructing a Career OrderBook without the model-owned analyzer capability; two come from direct raw transaction-history getter calls already denied by the separate E3A.7 history boundary. Neither error is raised by the new `getStock()` guard. Repairing those fixtures or reopening the history alias is outside this Phase; this remains a test residual.
- P2 compatibility residual: Legacy and News Sandbox Stock identity are directly asserted; GENERAL and `NEW_PRODUCTION` identity plus constructor-period null behavior are source-only (the non-Career branch directly returns the field). Detached restore uses the getter and preserves isolated Stock state, but does not directly assert repeated-getter identity. `StockMarketModelCareerAliasGuardTest` and `CareerModelTestAccess` are untracked in this worktree, so Git cannot reconstruct their pre-Phase baseline.
- Independent Terra Max review: no unresolved P0/P1/P2 after correcting the Legacy live-model test description and historical progress wording. The P2 evidence limitations above and the `CareerClose` errors remain explicit residuals.
- Scoped `git diff --check` passed. Full Maven suite and UI were not run. E3A.7 Gate A/B, Career startup/persistence, and overall playability remain pending.
