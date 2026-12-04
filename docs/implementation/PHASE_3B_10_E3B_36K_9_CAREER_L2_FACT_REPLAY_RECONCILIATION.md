# E3B.36K.9 — Career L2 activity replay reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Authorized by [ADR E3B.36K.9](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k9-l2-activity-replay-from-confirmed-public-market-facts), `ADOPTED_WITH_GATES`.

## Goal

In the private 36K candidate, replay the complete confirmed 36I fact prefix through freshly reconstructed per-tick L1 views into detached L2 state, then compare its raw state and final journal outputs with the same-cut trusted Career L2 owner.

## In Scope

- Require the same trusted Career cut, tick-zero baseline, complete confirmed fact prefix, and successful K8 `L1_FACT_INPUT_REPLAY_MATCH` classification.
- After root/model capture admission releases, reconstruct every L1 view and replay the exact live L1-to-L2 evaluation/apply/view order with fresh engines and states.
- Compare the full L2 raw owner and specified final activity outputs; uncertainty remains `UNKNOWN`.
- Update the E3B ADR, this Phase, E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Upstream price/trade/candle/depth source completeness or new input receipts.
- `l2TransitionCounts`, `seenL2Types`, journal/archive transition reconstruction or archive dual-write reconciliation.
- L3/actor cognition, PRE_TICK/Kevin, PlayerResearch, other owners, restore/rebind, public DTOs, gameplay, storage, or UI changes.
- Claiming all-owner continuation or enabling Career persistence.

## Architecture Decision Reference

- [E3B exact-continuation ADR, E3B.36K.9 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k9-l2-activity-replay-from-confirmed-public-market-facts), `ADOPTED_WITH_GATES`.
- E3B.36I confirmed fact stream, E3B.36K.3 tick-zero bootstrap, and K8's same-cut L1 reconciliation.

## Dependencies

- Trusted fresh Career with the existing E3B.36I confirmed fact prefix and same-cut L1/L2 snapshots.
- K8 classification `L1_FACT_INPUT_REPLAY_MATCH`; otherwise K9 remains `UNKNOWN`.
- Audited live writer order: L1 `evaluate → apply → view`, L1 transition append, then L2 `evaluate → apply → view` using the same immutable L1 view.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: private candidate status and detached L1/L2 replay only.
- Existing `PublicMarketSignalEngine`, `BoundedMarketSignalState`, `ParticipantActivityEngine`, `BoundedParticipantActivityState`, `CareerPublicIntelligenceOwnerSnapshot`, and `CareerPublicIntelligenceTickInputHistorySnapshot` contracts remain unchanged.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, this Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. Positive classification requires same trusted Career root/generation/journal/capture identity, tick-zero baseline, complete confirmed contiguous fact prefix, and K8 `L1_FACT_INPUT_REPLAY_MATCH`.
2. Every original immutable fact is checked against producer sequence, Career/generation, symbol, source/consumer/frame tick, and captured status. No sorting, tick deduplication, or market requery is allowed.
3. Replay starts only after root/model admission releases and creates fresh detached L1/L2 engines and states. For each fact, call L1 `evaluate → apply → view`; pass that exact reconstructed view through L2 `evaluate → apply → view`. Do not use only K8's final view. Skip `appendL1Transitions`: it is an archive producer side effect and does not mutate the immutable L1 view passed to L2.
4. Full `BoundedParticipantActivityState.CareerOwnerState` equality covers current values, every candidate-window key and ordered observation list, five per-type count maps, ordered transitions, `lastAppliedTick`, and all five aggregate counters.
5. Compare journal `currentActivityView`, `lastL2Current`, L2 evaluation count, and last produced simulation tick. Production-pass count and 36I prefix count are consistency gates only.
6. A zero-input prefix compares a fresh raw L2 state with `lastAppliedTick == -1`, the real tick-zero empty activity view, and empty last-current map; it is not automatically accepted.
7. `l2TransitionCounts`, `seenL2Types`, archive transitions, and archive dual-write remain outside this classification.
8. Any source, baseline, K8, replay, raw state, or final output uncertainty/mismatch preserves all captured owners and returns `UNKNOWN`.
9. Live writers, DTOs, player-visible views, gameplay, Career storage capability, and UI are unchanged.
10. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career persistence remains `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Run production compile and independent narrow Terra Max source review only.
- Do not add or run tests, run the full suite, launch UI, or enable storage.
- Review K8 prerequisite and fact prefix, lock-free replay, reconstruction of every L1 view, exact L2 evaluate/apply/view ordering, all raw fields/order/counters, zero-input constructor state, final output comparisons, and `UNKNOWN` on uncertainty.

## Risks / Residuals

- Replaying the full prefix adds O(prefix length) time and temporary allocation; capacity and 30-day performance are unmeasured.
- The existing archive-completeness gate may reject the candidate before K8/K9 classification. This Phase does not weaken it.
- Equality does not prove upstream fact correctness, archive dual-write, other consumers, runtime interleavings, cross-version algorithm compatibility, process durability, or Career storage.

## Rollback

Remove only the private L2 replay/classification. Keep live L1/L2 owners, 36I input history, and captured raw snapshots unchanged; return this link to `UNKNOWN`.

## Open Questions / Stop Conditions

Stop if the K8 match, trusted baseline, full prefix, single writer/order, exact intermediate L1 view reconstruction, or full raw/output comparison cannot be established with existing immutable inputs. Do not substitute archive rows, use only the final L1 view, or broaden the slice to another consumer, save path, or UI.

## Implementer Boundary

Only add the private detached 36I fact-to-L1-to-L2 replay and `L2_FACT_INPUT_REPLAY_MATCH`/`UNKNOWN` status to the existing candidate. Do not change live writers, public contracts, other reconciliation families, gameplay, storage, or UI.

## Implementation Evidence and Closeout

- **AC1–AC5：PASS（source review）** — K8 match and trusted complete prefix gate the replay. It runs after root/model admission releases, rebuilds each L1 view from the original fact, and processes L2 in the existing order without archive producer side effects.
- **AC6–AC8：PASS（source review）** — record equality covers all L2 raw owner fields and nested window order; the final activity view/current map, evaluation count, and tick are compared. Zero inputs compare the fresh state with `lastAppliedTick = -1` and the tick-zero empty outputs. Any uncertainty or mismatch remains `UNKNOWN`.
- **AC9–AC10：PASS（scope evidence）** — no live writer, public DTO, archive state, UI, or storage behavior changed. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
- **Verification:** `mvn -q -DskipTests compile` passed. Independent narrow Terra Max review found no P0/P1; no tests were added or run.

### Residual Risk

The existing archive-completeness gate may reject the capture before K8/K9 classification. Full-prefix replay cost/capacity, runtime interleavings, and cross-version engine compatibility are unmeasured. A match proves only the captured L2 consumer state against the recorded facts under the current single-writer algorithm; it does not prove upstream facts or other consumers.
