# Phase 3B.10 E3A.7 Gate A: Career legacy ModelListener dispatch closure

## Status

`DONE_WITH_RESIDUAL_RISK`. Focused runtime acceptance passed 2/2: a listener inserted directly into Career's public list received no legacy callback, while the typed public-trade listener still received committed fill facts; Legacy and News Sandbox retained the existing payload and callback order. Current-tick indicator behavior is also covered by `StockMarketModelCareerIndicatorSamplesAcceptanceTest` (3/3). Independent review found no unresolved P0–P3; listener generation binding, retired-session delivery, and full Maven/UI behavior remain outside this child.

## Phase ID and Goal

- **Phase ID:** `PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE`
- **Goal:** Close the Career legacy callback escape through `StockMarketModel.listeners`, which callers can directly mutate or replace even if `addModelListener()` were restricted.

## In Scope

- Suppress all old `ModelListener` callback dispatch on the constructor-fixed Career information route, including update/price/indicator, account-label, volume, order-book, and free-text callbacks.
- Keep Career-owned technical-indicator calculations and cached values running before the suppressed update callback.
- Keep `PublicMarketTradeListener` detached public trade facts and all existing typed player/formal queries available.
- Preserve Legacy/Sandbox callback payloads, order, and EDT scheduling.
- Update the adopted E3A.7 ADR status, parent Phase, owner inventory, and `docs/architecture/gaps.md`.

## Out of Scope

- Changing the public `ModelListener` interface or making the public `listeners` field private.
- Adding a replacement Career UI listener/event contract; any future event must be immutable and generation-bound.
- Changing Career transaction, account, technical-indicator, player research, tick, or order-book state updates.
- Career Controller/application startup, UI, save/load/restore/publish, E3B/E3C, or E4.

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md), “Career diagnostics and legacy ModelListener boundary”: isolate legacy listeners at Career dispatch because the list is public and replaceable; typed values must be used for future Career notification.
- Existing player account and formal queries, `PublicMarketTradeFacts` projection, and the Career `PublicMarketTradeListener`.
- [E3A capture and strict-storage gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md): Career persistence remains fail closed.

## Dependencies

- The adopted ADR explicitly requires dispatch-side isolation; no new product or data contract decision is needed.
- Career's only repository `ModelListener` production consumer is the legacy `StockMarketController`, which is not Career-compatible and remains gated; Career player-account/formal reads and public trade facts already have typed paths.
- `isCareerInformationRestricted()` is the immutable constructor-selected routing predicate.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - `notifyListenersOfUpdates()` callback batch after indicator state calculation.
  - `sendInfoMessage()`, `updateLabels()`, `updateVolumeChart()`, `updateOrderBookDisplay()`, and `swingUpdateOrderBookDisplay()`.
  - Existing `notifyAccountState()` and `notifyTransactionAdded()` Career behavior is retained; the typed public-trade dispatch remains active.
- E3A.7 ADR, parent Phase, Career owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. A listener inserted or substituted directly through the public `listeners` field receives no legacy callback from Career price/indicator update, labels/account update, volume update, order-book update, or free-text notification paths.
2. `notifyListenersOfUpdates()` still updates the model-owned technical calculator and cached MACD/K values for Career before it skips listener dispatch.
3. Career `PublicMarketTradeListener` still receives the same immutable public trade projection; player/formal typed queries remain unchanged.
4. Legacy/Sandbox callback values, ordering, and existing EDT scheduling remain unchanged.
5. The change does not alter matching, accounting, transaction publication, order admission, or Career persistence/startup.
6. Production/test compilation, scoped source/callsite checks, focused callback behavior acceptance, and independent review pass. Matching/accounting and Career persistence/startup remain unchanged.

## Test Strategy

- Run `mvn -q '-Dtest=StockMarketModelCareerListenerBoundaryTest' test` for the direct-list Career sentinel and Legacy/News Sandbox callback behavior.
- Source-scan every direct iteration over `listeners` and every dispatch wrapper; confirm the fixed Career route is checked before scheduling or iterating.
- Confirm the Career technical-indicator update work occurs before the listener gate and typed public trade dispatch is on its separate listener list.
- Confirm the focused indicator-sample acceptance still supplies evidence that Career calculations run even though legacy indicator callbacks are suppressed.
- Do not run the full Maven suite or UI.

## Expected Evidence

- Source-located inventory of all `ModelListener` dispatch points.
- Compile result, source/callsite scan, scoped `git diff --check`, and independent Reviewer result.
- Focused test result for Career listener denial, typed fill delivery, and Legacy/News Sandbox callback compatibility.

## Risks

- A future Career view must not rely on the old listener list; it needs typed immutable values and generation handling.
- A direct early return at the start of `notifyListenersOfUpdates()` would stop strategy indicator state updates; the implementation must gate only the callback after those updates.
- This closes the legacy callback outlet only; it does not make the Controller Career-compatible or complete E3A.7 Gate A/B.

## Rollback

Revert only the Career dispatch guards to restore old callback behavior. Career launch and persistence remain gated; do not use rollback to reopen NPC/account/transaction raw getters or logger routes.

## Open Questions

- None. Future Career notifications require a separate typed event contract before implementation.

## Implementer Boundary

- Only modify the listed `StockMarketModel` dispatch sites and the linked progress documents.
- Do not change indicator calculations, Controller/View, typed public trade facts, Legacy/Sandbox callback behavior, transaction/accounting, or Career lifecycle.

## Implementation Evidence

- `mvn -q -DskipTests compile` passed.
- Source scan found every direct `listeners.forEach` dispatch behind a Career fixed-route check; the existing `notifyTransactionAdded()` typed public trade dispatch remains separate and unchanged.
- `notifyListenersOfUpdates()` computes and stores technical indicator state before its Career dispatch gate. Legacy callback bodies and their order are unchanged.
- Scoped `git diff --check` reported no whitespace errors; Git emitted only its normal LF-to-CRLF notice for `docs/architecture/gaps.md`.
- Independent code review found no code P0–P3. It flagged stale compile/source/review status wording in this Phase and ADR; the correction was confirmed by status-only re-review, resolving that documentation P2.
- `mvn -q '-Dtest=StockMarketModelCareerListenerBoundaryTest' test` passed 2/2. A listener placed directly in the public Career list received no price/indicator, account/label, info, volume, or order-book callbacks; Career typed public trade facts still matched the committed partial fill. Legacy and News Sandbox callback payloads and order remained unchanged.
- `StockMarketModelCareerIndicatorSamplesAcceptanceTest` passed 3/3 earlier in this task chain, covering current-tick indicator capture and NPC last-known cache behavior. Source inspection confirms the calculation/cache work remains before the Career callback gate.
- Scoped dispatch scan confirms each direct old-list callback is gated before scheduling/iteration; `notifyTransactionAdded()` sends typed public facts before conditionally skipping only the Legacy/Sandbox free-text callback. Full Maven suite/UI were not run.
- Independent Reviewer found no unresolved P0–P3. Residual limits are listener generation binding, retired-session pending delivery, full Maven/UI regression, and the deliberately deferred Career Controller/view; this child closes only the legacy callback outlet and does not complete E3A.7 Gate A/B.

## Career legacy-listener registration follow-up (2026-11-14)

- `StockMarketModel.addModelListener()` now returns before consulting or retaining the legacy listener on the constructor-fixed Career information route. This prevents the Career model from retaining an observer for a callback surface that Career intentionally never dispatches.
- The dispatch-side checks remain necessary because `listeners` is still public and callers can insert or replace list contents directly. Career typed trade facts and player/formal query routes are unchanged; Legacy/Sandbox registration keeps the original behavior.
- Source review confirms the guard precedes `listeners.contains()` and `listeners.add()`. `StockMarketModelCareerModelListenerRegistrationTest` passed **1/1**, checking Career does not retain the listener and General still does. Its first run exposed a test-proxy `equals()` fixture defect; the fixture was corrected and the same targeted class passed. The existing dispatch acceptance remains valid for direct public-list insertion; overall E3A.7 Gate A/B remains open.
