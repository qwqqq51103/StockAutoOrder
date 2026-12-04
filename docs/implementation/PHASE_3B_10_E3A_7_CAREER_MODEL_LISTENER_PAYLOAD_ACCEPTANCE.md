# Phase 3B.10 E3A.7 — Career ModelListener payload acceptance

## Status

`DONE_WITH_RESIDUAL_RISK`. This acceptance-only child adds runtime evidence for the existing Career account/trade callback isolation; production behavior is not changed. The targeted test passes 2/2 and independent re-review found no P0–P3. Exact EDT scheduling, generation binding, retired-model delivery, and other listener lifecycle paths remain outside this child.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_PAYLOAD_ACCEPTANCE`

## Goal

Verify that Career's old mutable `ModelListener` list cannot deliver private account values or free-form trade text, while its approved detached public trade facts remain available and Legacy/News Sandbox callback behavior remains compatible.

## In Scope

- Insert a listener directly into the public `StockMarketModel.listeners` list to exercise the route that bypasses `addModelListener()`.
- Verify Career account callbacks and free-form text are suppressed, including the trade-summary path after an actual partial player fill.
- Verify the typed public trade sample still arrives, and Career raw `TransactionListener` registration is rejected.
- Verify Legacy and News Sandbox account callback payloads, callback order, free-form messages, volume callback, and raw transaction callback remain available.

## Out of Scope

- Changing production callback code, listener API or Swing layout.
- Proving all `ModelListener` methods safe, listener generation binding, retired-model delivery, publish/swap, or general listener exception isolation.
- Completing E3A.7 Gate A/B, Career startup, persistence, E3B/E3C, E4, or UI acceptance.

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`, Career ModelListener account/text isolation.
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_REMAINING_MODEL_LISTENER_PAYLOAD_ISOLATION.md`.
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`, Gate A callback boundary.

## Dependencies

- Career `notifyAccountState()` returns before reading or dispatching actor/account fields.
- Career `notifyTransactionAdded()` retains typed `PublicMarketTradeListener` facts and suppresses the old `ModelListener.onInfoMessage` trade summary.
- Career raw `TransactionListener` registration is denied; Legacy and Sandbox retain their existing behavior.

## Affected Modules／Files／Contracts

- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerListenerBoundaryTest.java`
- This acceptance Phase and linked E3A.7 ADR, owner inventory, parent Phase, and `docs/architecture/gaps.md`.
- No production source files.

## Acceptance Criteria

1. A Career listener inserted directly into the public mutable list receives no `onMarketStateChanged`, `onUserAccountUpdated`, or `onInfoMessage` callbacks after account refresh, arbitrary message send, and an actual player partial fill.
2. The same Career fill still produces detached scalar `PublicMarketTradeFacts.TradeSample` values; raw Career transaction listener registration is rejected.
3. Legacy and News Sandbox still dispatch the same account values, free-form messages, trade summary, and volume value in the existing callback order; the raw transaction listener receives the original transaction.
4. No production callback, trading, matching, accounting, or UI behavior is modified by this acceptance child.
5. This result does not close other callback lifecycle/generation paths or declare E3A.7, Career startup, or the game complete.

## Test Strategy

- Run only `mvn -q -Dtest=StockMarketModelCareerListenerBoundaryTest test`.
- Do not run the full Maven suite or UI.
- Confirm the listener proxy was placed directly in the public list and the Career trade sample came from a committed player fill.
- Drain the event queue after the pre-fill simulation tick, capture the typed sample count, then assert the newly delivered buyer-initiated sample volumes sum to the player's `ExecutionResult.filledVolume()`.

## Expected Evidence

- Career denial and typed public trade delivery assertions.
- Legacy/News Sandbox callback order and payload assertions.
- Targeted test result and independent review of this test-only diff.

## Risks

- The test proves only the listed callback paths and does not establish generation-bound delivery or stale callback suppression after model replacement.
- The existing `ModelListener` API remains broad; other public scalar callbacks and lifecycle rules require separate inventory/evidence.
- Several workspace files are untracked, so Git HEAD cannot reconstruct a complete pre-existing baseline for this change.

## Rollback

Remove only the test and acceptance evidence. Production behavior is unchanged; the original callback isolation remains implemented and the existing child Phase returns to its previous `PENDING_ACCEPTANCE` evidence state.

## Open Questions

- None. No new public information rule or product value is introduced.

## Implementer Boundary

Modify only test fixtures and linked documentation. Do not change `StockMarketModel`, listener contracts, trading/accounting, persistence, Career launch, or UI.

## Implementation Evidence

- `mvn -q -Dtest=StockMarketModelCareerListenerBoundaryTest test`: **2/2 PASS**.
- Career tests directly mutate the public listener list, prove private account/text callbacks remain absent, and observe only post-baseline buyer-initiated samples from the actual partial player fill; their summed `actualVolume` equals `ExecutionResult.filledVolume()`.
- Legacy and News Sandbox tests compare callback order and account/volume payloads, retain both message callbacks, and verify the original transaction object reaches the raw listener.
- Independent Reviewer re-review cleared the initial P2 sample-attribution finding; no unresolved P0–P3 remain for this child.
