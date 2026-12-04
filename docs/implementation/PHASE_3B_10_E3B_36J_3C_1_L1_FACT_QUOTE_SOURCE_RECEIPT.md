# E3B.36J.3C.1 — L1 Fact Quote-Source Receipt

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-24). Authorized by the adopted E3B exact-continuation ADR addendum “E3B.36J.3C.1 L1 fact quote source receipt”.

## Goal

For each confirmed trusted Career L1 fact input, preserve and reconcile the exact immutable `StockSnapshot` used to produce its name, current-price, and previous-price fields.

## In Scope

- Preserve the provider's exact `StockSnapshot` beside the cached frame; same-tick cache hits reuse both. Detached owner state carries only name and raw current/previous-price bits, not volume.
- Add a revisioned private receipt to each 36I fact input, bound to its EventKey, CareerId, generation, consumer tick, pass stamp, fixed source kind/instance, and raw name/current/previous-price values.
- Reconcile all confirmed receipts and the latest provider cache in the private 36K candidate. Exactness requires source identity plus provider-equivalent value conversion; otherwise retain `UNKNOWN`.
- Update this Phase, the E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Recent prices/trades, volume, depth, candles, quote-to-trade causality, upstream Stock mutation origin, or any other consumer.
- Changes to `PublicMarketFactFrame`, `StockSnapshot`, public DTOs, gameplay, matching, Legacy/Sandbox behavior, storage, restore, publish, or UI.
- Tests, dynamic lock interleaving/failure injection, capacity proof, or broad validation.

## Architecture Decision Reference

- E3B exact-continuation ADR addendum “E3B.36J.3C.1 L1 fact quote source receipt”, `ADOPTED_WITH_GATES`.
- Existing E3B.36I fact reservation/failure authority, E3B.36J.3B.1/.2 receipts, and E3B.36K.12 depth-only reconciliation.

## Dependencies

- Trusted Career root tick and active 36I history/failure permit through pass confirmation.
- The existing provider → 36I event path and same-cut 36K candidate.
- Existing first-acquisition order: root lifecycle → model lifecycle → journal monitor → fact-provider monitor → Stock monitor. `captureStockSnapshot` re-enters the already-held model lifecycle on the same thread before taking the Stock monitor.

## Affected Modules / Files / Contracts

- `application/intelligence/PublicMarketFactProvider.java`: paired frame/snapshot capture and cache.
- `application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`: detached provider cache snapshot.
- `application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`: pass capture and 36I event handoff.
- `persistence/session/CareerPublicIntelligenceTickInputHistoryOwner.java` and `CareerPublicIntelligenceTickInputHistorySnapshot.java`: receipt ownership, validation, revision.
- `persistence/session/GameSessionRuntime.java`: 36K quote-source reconciliation and immutable candidate-copy preservation.
- This Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. A receipt is bound to the same fact EventKey, CareerId, generation, producer sequence, consumer tick, and pass stamp. Never infer a source from matching ticks or values.
2. Receipt values come from the exact `StockSnapshot` used to build the frame; do not reread the model after frame creation.
3. Same-tick cache hits return the original frame and the same snapshot without recapturing.
4. The 36K candidate marks quote-source coverage `EXACT` only if every receipt identity is valid and:
   - `frame.symbol == (rawName == null ? "" : rawName.strip())`;
   - frame current price equals provider `positiveOr(rawPrice, 0.01)`;
   - frame previous price equals provider `positiveOr(rawPreviousPrice, normalizedCurrentPrice)`.
   Preserve the provider's evaluation order and compare raw double bits.
5. Empty history, old/missing receipt, or any identity/value/cache mismatch remains `UNKNOWN`; no backfill. The 36I revision increases narrowly.
6. The active 36I failure authority covers receipt recording through pass confirmation. No public frame, gameplay, storage, or UI contract changes.

## Test Strategy / Expected Evidence

- One `mvn -q -DskipTests compile` in `StockMainAction/`.
- Independent narrow source review of lock order, exact snapshot/frame/cache pairing, 36I identity binding, candidate reconciliation and immutable-copy preservation.
- Do not add/run tests, launch the application, inspect UI, or run broad validation.

## Risks / Residuals

- Each tick adds a small receipt/cache value; 30-day capacity and save-budget fit remain unverified.
- Runtime lock interleavings and failure injection remain unverified.
- Exact coverage proves only the StockSnapshot fields listed above; it does not prove upstream quote causality, complete L1 provenance, all-owner continuation, or Career storage eligibility.

## Rollback

Stop recording receipts for new Career roots and keep quote-source coverage `UNKNOWN`. Preserve existing raw 36I histories; do not hot-unload an active root or clear an in-doubt latch. Career storage stays unsupported.

## Open Questions / Stop Conditions

No product decision is pending. Stop the affected linkage if the exact snapshot cannot be carried with the cached frame, if lock order differs, or if the active 36I permit no longer covers append through confirmation. Keep coverage `UNKNOWN`; do not infer by tick/value.

## Implementer Boundary

Modify only the listed private provider/cache, 36I receipt/revision, 36K classification/copy state, and listed documentation. Do not broaden into other public-market fields, consumers, persistence, restore, publish, gameplay, or UI.

## Implementation Outcome

- **AC1 — PASS:** each quote receipt is attached to the same fact EventKey and validated against CareerId, generation, producer sequence, consumer tick, and pass stamp.
- **AC2 — PASS:** the provider captures one `StockSnapshot`, builds the frame from it, and passes that same object to the 36I recorder.
- **AC3 — PASS:** a same-tick cache hit returns the original cached frame and the same `StockSnapshot` object.
- **AC4 — PASS:** private 36K coverage checks each confirmed receipt against normalized name and provider-equivalent current/previous-price conversion using raw bits; latest receipt is compared to the detached quote-only cache value.
- **AC5 — PASS:** 36I revision is 8; empty prefix, missing/old receipt, or identity/value/cache mismatch remains `UNKNOWN`.
- **AC6 — PASS:** receipt recording stays inside the existing root-issued 36I pass permit and confirmation/failure path; no additional publication boundary was added.
- **Verification:** production `mvn -q -DskipTests compile` passed. Independent Reviewer re-review found no unresolved P0/P1/P2 after one initial P2 was fixed by removing full `StockSnapshot` from detached owner state. No tests were added or run.
- **Residuals:** dynamic lock interleavings, runtime failure injection, 30-day capacity/save-budget fit, and complete source/runtime diff attribution remain unverified. Detached state carries only quote name/current/previous raw bits, excluding volume. This is not proof of upstream quote causality, trade/volume/candle provenance, all-owner continuation, storage eligibility, restore, or UI.
