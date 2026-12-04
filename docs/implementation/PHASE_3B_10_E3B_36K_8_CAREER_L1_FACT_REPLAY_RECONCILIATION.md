# E3B.36K.8 — Career L1 fact-input replay reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Authorized by [ADR E3B.36K.8](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k8-l1-fact-input-replay-reconciliation), `ADOPTED_WITH_GATES`.

## Goal

In the private 36K candidate, replay the complete confirmed 36I public-market-fact prefix into fresh detached L1 state and compare its raw state and specified final journal outputs with the same-cut trusted Career owner.

## In Scope

- Require same-cut trusted Career lineage, tick-zero installation baseline, and a complete confirmed contiguous 36I fact-input prefix.
- Replay immutable facts after root/model capture admission releases, preserving producer sequence and the exact `evaluate → apply → view` order.
- Compare complete raw L1 state, final L1 view/current map, evaluation count, and final tick; classify exact match or preserve raw state with `UNKNOWN`.
- Update the E3B ADR, this Phase, E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Upstream price, trade, candle, or depth-source reconciliation.
- `l1TransitionCounts`, `seenL1Types`, transition/archive replay, or archive dual-write reconciliation.
- L2, PRE_TICK/Kevin, player POST_PASS, other owners, restore/rebind, public DTOs, gameplay, storage, and UI changes.
- Claiming all-owner completeness or enabling Career persistence.

## Architecture Decision Reference

- [E3B exact-continuation ADR, E3B.36K.8 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k8-l1-fact-input-replay-reconciliation), `ADOPTED_WITH_GATES`.
- Existing E3B.36I trusted fact stream and E3B.36K.1–36K.7 private same-cut candidate.

## Dependencies

- E3B.36I trusted public-market-fact stream with complete confirmed prefix.
- E3B.36K.3 tick-zero bootstrap baseline.
- E3B.36K.1–36K.7 same-cut detached owner capture and private candidate.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: private candidate validation, detached replay, and L1-only link classification.
- Existing `PublicMarketSignalEngine`, `BoundedMarketSignalState`, `CareerPublicIntelligenceOwnerSnapshot`, and `CareerPublicIntelligenceTickInputHistorySnapshot` contracts remain unchanged.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, this Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. Replay is available only for the same fresh trusted Career candidate; Career/generation/journal/capture identity and tick-zero install baseline must match.
2. The fact stream proves trusted-factory origin, complete confirmed prefix, baseline sequence/tick zero, contiguous producer sequence, and no pending/in-doubt state; otherwise classify `UNKNOWN`.
3. Every event identity, generation, symbol, consumer tick, source tick, frame tick, and captured-source status matches its recorded sequence. Replay uses original immutable frames in producer order without sorting, deduplicating, or requerying market state.
4. For every input, replay calls the existing `evaluate(frame)`, `apply(evaluation)`, and `view(consumerTick, symbol, insufficientSignals, deferredSignals)` in order; no `view` expiry/removal side effect is skipped.
5. Comparison includes every raw L1 owner field: complete current map/values, ordered transitions, coalesced observation count, and expired-signal count.
6. Compare journal final `currentMarketView`, `lastL1Current`, L1 evaluation count, and last produced simulation tick. Journal production-pass count and 36I prefix count are consistency gates. Do not compare or claim `l1TransitionCounts`, `seenL1Types`, or archive state.
7. A zero-input prefix is compared against the fresh state's genuine empty raw state and initial empty view at tick zero; it is not automatically accepted.
8. Any lineage, prefix, source, replay, or state/output mismatch preserves both raw snapshots and remains `UNKNOWN`.
9. Replay runs after root/model capture locks release, touches only fresh detached objects, and never modifies the live writer, DTOs, public views, or storage capability.
10. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career persistence remains `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Run production compile and obtain an independent narrow Terra Max source review.
- Do not add or run tests, run the full suite, launch UI, or enable storage.
- Review capture identity and confirmed prefix, replay after lock release, original producer order, `evaluate → apply → view`, constructor-zero-input behavior, all raw/final comparisons, and mismatch-to-`UNKNOWN` handling.

## Risks / Residuals

- Replay traverses the full retained fact prefix; time and temporary allocation grow with prefix length. Capacity and 30-day performance are not measured.
- The existing eight-owner capture may reject before L1 classification when its independent archive-completeness gate fails. K8 intentionally leaves that gate unchanged; this can conservatively prevent a K8 result but cannot turn a mismatch into a match.
- Equality does not prove that upstream market facts are complete, that other consumers are reconciled, or that the archive dual-write is exact.
- Runtime interleavings, failure injection, process durability, other-owner reconciliation, and Career persistence remain unverified.

## Rollback

Remove only the private replay/classification. Keep the live L1 owner, 36I fact input history, and detached raw snapshots untouched; return this link to `UNKNOWN`.

## Open Questions / Stop Conditions

Stop if the trusted tick-zero baseline, complete confirmed prefix, exact same-cut L1 owner, or full raw/final-output comparison cannot be established using the existing immutable inputs and owner APIs. Do not substitute archive rows or other consumer streams, copy transition-producer semantics, or expand to save/UI behavior.

## Implementer Boundary

Only implement the private 36I fact-to-detached-L1 replay and `L1_FACT_INPUT_REPLAY_MATCH`/`UNKNOWN` classification in the existing candidate. Keep transition/archive reconciliation separate and do not change gameplay, live writers, public APIs, storage, or UI.

## Implementation Evidence and Closeout

- **AC1–AC4：PASS（source review）** — same-cut trusted lineage and tick-zero 36I fact prefix are required; replay starts after root/model admission returns, preserves the original sequence, and calls `evaluate → apply → view` for every immutable frame.
- **AC5–AC8：PASS（source review）** — full L1 raw state, final journal view/current map, L1 evaluation count, and final tick are compared, including the genuine empty state. Uncertain source or mismatch remains `UNKNOWN` with both captured owners unchanged.
- **AC9–AC10：PASS（scope evidence）** — transition/archive semantics, live writers, DTOs, UI, and storage capability were not changed. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
- **Verification:** `mvn -q -DskipTests compile` passed. Independent narrow Terra Max review found no P0/P1; no tests were added or run.

### Residual Risk

The existing eight-owner candidate still has an independent archive-completeness gate, so capture may reject before K8 can classify L1. Replay cost/capacity and runtime interleavings remain unmeasured; upstream source completeness, other consumers, all-owner continuation, and Career durability remain open.
