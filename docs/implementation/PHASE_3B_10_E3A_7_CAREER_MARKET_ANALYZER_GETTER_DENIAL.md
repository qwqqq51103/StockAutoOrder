# Phase 3B.10 E3A.7 — Career MarketAnalyzer raw getter denial

## Status

`DONE_WITH_RESIDUAL_RISK`. The Career getter guard and test-fixture migration are implemented; four targeted test classes pass 32/32 after a clean rebuild, and independent review found no P0–P3 findings. The E3A.7 ADR already requires closing this raw Career owner alias after trusted readers and the committed-fill writer have migrated; remaining production callsites are Career-gated or detached. No new product decision or architecture-boundary change is required.

## Phase ID and Goal

- **Phase ID:** `3B.10E3A.7-CAREER-MARKET-ANALYZER-GETTER-DENIAL`
- **Goal:** Prevent ordinary Career callers from receiving the live model-owned `MarketAnalyzer`, while preserving the existing GENERAL/Legacy/Sandbox getter dispatch and Career's model-owned indicator/read and committed-fill/write routes.

## In Scope

- Make `StockMarketModel.getMarketAnalyzer()` fail closed on the constructor-fixed `isCareerInformationRestricted()` route before returning the live owner.
- Preserve the existing non-Career getter implementation, non-final/virtual dispatch, and returned analyzer identity.
- Add test-only reflective access through `CareerModelTestAccess` for Career mutation-admission tests that intentionally exercise analyzer mutation guards.
- Extend `StockMarketModelCareerAliasGuardTest` to prove Career denial and continued GENERAL/Legacy/News Sandbox getter availability; migrate the two Career reads in `StockMarketModelCareerMutationAdmissionTest` to the test-only helper.
- Update the E3A.7 ADR, owner/mutation inventory, raw-information parent progress, and `gaps.md`.

## Out of Scope

- Changing `MarketAnalyzer` APIs, indicator calculations, tick ordering, transaction/analyzer publication order, or the Career recorder capability.
- Migrating or enabling `StockMarketController`, Career capture, restore, publication, Career `GameMode`, or application startup. Their current Career routes remain gated; restore remains detached Legacy/RESTORING.
- Closing `getStock()` or any other raw alias, closing Gate A/B, implementing E3B/E3C/E4, changing persistence, or touching UI code/layout.
- Changing GENERAL/Legacy/Sandbox object identity, subclass override dispatch, or existing API signature.

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md), especially the NPC MarketAnalyzer read migration and committed-fill capability decisions; both explicitly leave public getter closure to a separate consumer-audit Phase.
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md), Stock/MarketAnalyzer owner row and E3A.7 raw aliases.
- [Career OrderBook committed-fill capability Phase](PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_MARKET_ANALYZER_PUBLISH_CAPABILITY.md).

## Current-State Evidence

- Before this Phase, `StockMarketModel.getMarketAnalyzer()` returned the live `marketAnalyzer` at `StockMarketModel.java:5822-5824`.
- Career actor reads use `actorMarketAnalyzer()` and package-private scalar operations at `StockMarketModel.java:5826-5863`; they do not require the public getter.
- Career OrderBook committed-fill writes use the model-owned recorder capability; the public getter appears only in the non-Career branch of `OrderBook.recordTransactionActive()` at `OrderBook.java:1695-1704`.
- Remaining production getter callers are `StockMarketController.java:1033,1083`, `GameSessionSnapshotService.java:149`, and `GameSessionSnapshotRestoreService.java:193`. Career Controller/runtime access is rejected before these callbacks, Career capture is rejected by `ensureSnapshotCaptureSupported()` before snapshot assembly, and restore constructs a detached `RESTORING` model.
- Before this Phase, the two Career reads in `StockMarketModelCareerMutationAdmissionTest.java:78,100` existed only to verify the analyzer's mutation guard; this Phase migrated them to the test-only helper. `StockMarketModelG06LifecycleTest` and the other direct test reads use GENERAL/Legacy/RESTORING models and need no change.

## Dependencies

- `PHASE_3B_10_E3A_7_CAREER_NPC_MARKET_ANALYZER_READ_BOUNDARY` provides model-owned Career actor reads.
- `PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_MARKET_ANALYZER_PUBLISH_CAPABILITY` provides the Career committed-fill write route.
- Existing E3A.7 fixed Career route, Controller denial, snapshot fail-closed, and detached restore boundaries remain in force.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerMutationAdmissionTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/testing/CareerModelTestAccess.java`
- E3A.7 information-boundary ADR, owner inventory, raw-information parent Phase, `gaps.md`, and this child Phase.
- Public getter descriptor remains unchanged; Career call behavior changes from returning a live owner to throwing `IllegalStateException`.

## Acceptance Criteria

1. A Career call to `getMarketAnalyzer()` throws before returning or otherwise exposing the raw owner, using the immutable `isCareerInformationRestricted()` route.
2. GENERAL, Legacy, and News Sandbox calls still return the existing analyzer and retain the same virtual getter dispatch and object identity.
3. Career NPC indicator reads still use model-owned primitive methods; Career committed-fill history still uses the existing private recorder capability. No calculation, tick, or publication ordering changes.
4. Career capture remains rejected before the snapshot assembler reaches `getMarketAnalyzer()`; detached restore validation continues to use its existing RESTORING/Legacy getter route; unsupported Career Controller callbacks remain gated.
5. The two Career analyzer mutation-guard fixtures use `CareerModelTestAccess` only; no production accessor or test bypass is added.
6. No UI, layout, Career startup, save/load, or unrelated raw aliases change.

## Test Strategy

- Add the denial assertion to `StockMarketModelCareerAliasGuardTest` and retain direct mutation/rejection state checks in `StockMarketModelCareerMutationAdmissionTest` through the test-only field reader.
- Run only `StockMarketModelCareerAliasGuardTest`, `StockMarketModelCareerMutationAdmissionTest`, `GameSessionSnapshotCaptureTest`, and `GameSessionSnapshotSchema2ValidationTest` to cover the changed boundary, Career capture rejection, and detached restore compatibility. Do not run the full suite or launch the UI.
- Run a bounded production/test callsite scan and scoped whitespace/diff check; independently review the Phase, exact diff, and existing Career gates.

## Expected Evidence

- Targeted test result for Career denial, non-Career getter availability, and unchanged analyzer mutation-rejection state.
- Source scan showing no unguarded Career production consumer of the public getter; remaining calls are confined to Legacy/Sandbox or already-gated/detached paths.
- Compile/source/diff evidence and independent Reviewer result.

## Risks

- A caller holding a Career model directly will now receive an exception; this is the intended closure of the raw-owner escape hatch.
- Future Career Controller, capture, restore, or indicator consumers must use approved immutable projections/fixed-purpose capabilities before their current gates can be opened.
- The public getter remains usable for non-Career models by design; this Phase does not make `MarketAnalyzer` itself immutable or close other aliases.

## Rollback

Revert only the Career getter guard, test-only fixture migration, and linked documentation together. If the raw Career getter is restored, keep Career startup/capture/publish gates closed and mark this alias open again in the owner inventory and gaps.

## Open Questions

- None. No new gameplay values or public information semantics are introduced.

## Implementer Boundary

Modify only the listed getter, test-only accessor/fixtures, and linked documentation. Do not change analyzer internals, other raw getters, callbacks, transaction/accounting behavior, persistence, Career startup, or UI. If a repository Career consumer is discovered that needs the live analyzer, stop and migrate it through an approved fixed-purpose route before denial.

## Implementation Evidence (2026-11-12)

- `getMarketAnalyzer()` now checks the immutable Career information route and throws before returning the live field; non-Career behavior and the method's virtual dispatch remain unchanged.
- Added `CareerModelTestAccess.marketAnalyzer()` for test-only state inspection. The two Career mutation-admission fixtures use it; the alias guard test asserts Career denial and repeated getter identity for Legacy and News Sandbox.
- `mvn -q clean "-Dtest=StockMarketModelCareerAliasGuardTest,StockMarketModelCareerMutationAdmissionTest,GameSessionSnapshotCaptureTest,GameSessionSnapshotSchema2ValidationTest" test` passed **32/32**. A first targeted run hit stale compiled `Uncompilable code` output while Maven reported main classes up to date. The standard clean rebuild replaced that stale output, then the same test set passed.
- A bounded caller scan found only the documented gated/detached/non-Career production calls; scoped `git diff --check` reported no whitespace errors. Independent Reviewer found no P0–P3 findings. The existing test/helper source files are untracked in Git, so no tracked baseline diff is available for those files; review used the current source and formal Phase. Broader Career startup, save/load, all other raw aliases, Gate A/B, E3B/E3C, E4 and UI remain outside this child Phase.
