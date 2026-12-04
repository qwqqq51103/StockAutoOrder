# Phase 3B.10 E3A.7 — Career Main Force stock read boundary

## Status

`DONE_WITH_RESIDUAL_RISK`. This is the first consumer migration toward closing the Career `StockMarketModel.getStock()` owner alias. It changes one read in Main Force order maintenance; it does not close the model getter. The targeted Career and Legacy tests pass 6/6; independent review found no P0–P3. The focused test uses reflection on private owner fields, and other raw Stock consumers remain open.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_STOCK_READ_BOUNDARY`

## Goal

Keep Career Main Force's outdated-order price check on the same constructor-injected `Stock` owner while removing that read's dependency on the public `StockMarketModel.getStock()` alias.

## In Scope

- In `MainForceStrategyWithOrderBook.manageOutdatedOrders()`, use the actor's injected `stock.getPrice()` only when `model.isCareerInformationRestricted()` is true.
- Preserve the existing `model.getStock().getPrice()` expression for GENERAL, Legacy, and Sandbox routes.
- Add a focused Career test proving this method uses its injected Stock even if the model's public Stock field is unavailable.
- Record this consumer migration in the raw-information parent and `gaps.md`.

## Out of Scope

- Guarding or changing `StockMarketModel.getStock()`.
- Migrating `GameSessionRuntime`, OrderBook reads/writes, price mutation, tick size, event, or participant consumers.
- Changing lock order, admission receipts, actor decision cadence, cancellation decisions, or matching behavior.
- Career startup, persistence/restore, E3B/E3C, E4, or UI.

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`, Model/session boundary: migrate trusted consumers before denying Career access to a live model owner alias.
- Architect's read-only evidence for this slice: Main Force receives the model's same `Stock` during model bootstrap; `makeDecision()` already reads that injected owner. This single migration adds no API, callback, or lock.

## Dependencies

- `StockMarketModel.initializeMainForce()` must continue injecting the same model-owned Stock into `MainForceStrategyWithOrderBook`.
- `StockMarketModel.isCareerInformationRestricted()` remains the constructor-fixed information route.
- The stock owner is not hot-swapped while this actor is active.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java`
- This Phase, `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`, and `docs/architecture/gaps.md`.
- No public API or persistence contract changes.

## Acceptance Criteria

1. On the fixed Career route, `manageOutdatedOrders()` reads current price through the actor's constructor-injected `Stock` and completes when the model's public Stock field is unavailable.
2. On GENERAL/Legacy/Sandbox routes, the existing `model.getStock().getPrice()` behavior remains unchanged.
3. No order-management cadence, price-deviation calculation, cancellation behavior, lock order, receipt, or price-writing behavior changes.
4. The Career `getStock()` alias remains open; this Phase does not claim owner-alias closure or completion of E3A.7.

## Test Strategy

- Run only `mvn -q -Dtest=StockMarketModelCareerAliasGuardTest,MainForceTargetPriceTest test`.
- The Career test temporarily removes the model's private Stock reference and reflectively invokes the private read-only maintenance method; it restores the reference in `finally`.
- The Legacy test temporarily removes the actor's injected Stock while retaining the model Stock, then invokes the same method; it restores the actor field in `finally`. This directly covers the unchanged Legacy getter branch.
- Do not run the full Maven suite or UI.

## Expected Evidence

- Source diff shows a fixed Career-route branch to injected `stock`, with the original GENERAL expression retained.
- The focused Career and Legacy tests pass.
- Scoped `git diff --check` passes, followed by independent review.

## Risks

- This relies on the existing constructor invariant that the actor's injected Stock is the same model-owned Stock; hot replacement would require reopening this Phase.
- Reflection in the focused test is test-only and does not add a production alias.
- Other Career consumers still call `getStock()`, including OrderBook and GameSessionRuntime; denying the getter before their migrations would break supported internal paths.

## Rollback

Revert only the Career conditional read to the original `model.getStock().getPrice()` expression and remove this Phase's assertion/documentation. This reopens this consumer dependency and leaves the Career owner alias boundary incomplete.

## Open Questions

- None for this consumer migration. The remaining consumers and the design of OrderBook's committed-price capability are separate later Phases.

## Implementer Boundary

Modify only the listed Main Force method, its focused test, and the linked progress records. Do not add a public stock accessor, alter OrderBook, change lifecycle/engine locking, or close `getStock()`.

## Implementation Evidence

- `manageOutdatedOrders()` reads the constructor-injected `stock` on the fixed Career route; GENERAL retains the original model getter expression.
- The focused Career test temporarily clears the model's private Stock field and invokes the read-only maintenance method, then restores the field in `finally`.
- `mvn -q -Dtest=StockMarketModelCareerAliasGuardTest,MainForceTargetPriceTest test`: **6/6 PASS**.
- Scoped `git diff --check` passed for tracked changes. Independent review found no P0–P3; no full-suite or UI validation was run.
