# E3B.36K.11 — Career MODEL PRE_TICK frame source reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Production compile passed; independent narrow Terra Max review `PASS`, no unresolved P0–P3. Authorized by [ADR E3B.36K.11](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k11-model-pre_tick-source-reconciliation), `ADOPTED_WITH_GATES`.

## Goal

In the private detached Career continuation candidate, reconstruct each recorded 36I `MODEL_PRE_TICK` frame from its exact prior-tick L1/L2 public views and compare the complete frame and source availability against the same-cut archive/pass evidence.

## In Scope

- Require the trusted tick-zero bootstrap and exact K8 L1, K9 L2, and K10 Kevin replay classifications for this candidate.
- Replay every confirmed 36I public-market fact in producer order through L1 `evaluate → apply → view`, then L2 `evaluate → apply → view`, retaining each per-tick view.
- Validate same-cut Career/generation/journal identity, complete fact and PRE_TICK prefixes, pass-stamp alignment, and the complete 36E archive sequence and observed-tick bounds.
- Rebuild each non-null PRE_TICK frame from `sourceTick == consumerTick - 1`, including availability, mapping guards, activity order/fields, and rising-price flag; compare the full immutable frame.
- Classify only this source link as `MODEL_PRE_TICK_SOURCE_REPLAY_MATCH` or `UNKNOWN`.
- Update the E3B ADR, E1–E4 progress, owner inventory, this Phase, and the architecture gap.

## Out of Scope

- Any live writer, model/journal state, 36I history, DTO, public API, gameplay, tuning, transaction, persistence, restore, or UI changes.
- Upstream provenance/completeness of the recorded market facts, general transition archive semantics, other consumers, or all-owner continuation.
- Adding or running tests, launching the application/UI, or enabling Career storage.

## Architecture Decision Reference

- [E3B exact-continuation ADR, E3B.36K.11 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k11-model-pre_tick-source-reconciliation), `ADOPTED_WITH_GATES`.
- E3B.36K.3 trusted bootstrap, K8 exact L1 fact replay, K9 exact L2 fact replay, and K10 exact Kevin PRE_TICK consumer replay.

## Dependencies

- The same immutable trusted Career candidate after capture admission locks have been released.
- K8 `L1_FACT_INPUT_REPLAY_MATCH`, K9 `L2_FACT_INPUT_REPLAY_MATCH`, and K10 `KEVIN_PRE_TICK_REPLAY_MATCH`.
- A contiguous confirmed 36I public-fact and PRE_TICK prefix from the trusted tick-zero install baseline.
- Same-cut complete 36E transition archive, journal state, and 36I pass/prevention metadata.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: private candidate coverage, detached L1/L2 view replay, source/availability reconstruction, and exact frame comparison.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, this Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.
- No public contract or persisted format changes.

## Acceptance Criteria

1. Positive classification requires the same trusted Career/candidate, trusted tick-zero baseline, and exact K8/K9/K10 results.
2. Validate complete same-cut 36I fact/PRE_TICK identities, sequence, generation, symbol, consumer/source ticks, coverage, pass stamps, event counts, and prevention history.
3. Validate the complete 36E archive from sequence 1 through high-water, each entry's Career/producer/instance/generation/sequence identity, nondecreasing `observedTick`, and tick bounds within the trusted fact prefix. Any gap or mismatch is `UNKNOWN`.
4. Replay every fact in original order through L1 and L2 `evaluate → apply → view`, retaining the exact per-tick views. Do not use live state or only final K8/K9 views.
5. Reconstruct each non-null PRE_TICK frame from exactly its prior source tick, preserving the production mapping guards, activity order and values, and `risingPriceTrend`; compare all frame fields.
6. Expect `UNAVAILABLE` only when the complete source proves no committed transition source existed by that tick, or a trusted `PREVENTED` pass occurred after the source tick's last completed public-intelligence pass and before this PRE_TICK. Tick-zero uses only the trusted fresh baseline and complete archive proof.
7. A null `NO_INPUT`, incomplete or unidentified source/archive/pass state, exception, or mismatch remains `UNKNOWN`; never infer an empty archive or zero transitions without complete proof.
8. Replay occurs after root/model admission locks release, uses detached snapshots only, and never changes the live producer or owner.
9. A match proves only this captured 36I fact-to-MODEL PRE_TICK relationship. Aggregate continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Production compile passed; independent narrow Terra Max review/re-review `PASS`, with the initial P2 repeated-scan cost closed by monotonic archive/pass cursors.
- Do not add or run tests, run the full suite, launch UI, or enable storage.
- Review exact prior-tick alignment, archive ordering and observed-tick bounds, zero-source and prevented-pass handling, full frame fields/order, detached replay after admission release, and unknown-on-uncertainty behavior.

## Risks / Residuals

- Replay and archive/pass scanning cost O(prefix + archive) time with temporary allocation; long-run performance/capacity is unmeasured.
- Dynamic runtime lock interleavings, cross-version algorithm compatibility, upstream fact provenance, other consumers, all-owner continuation, and Career durability remain unproven.
- The earlier archive-completeness gate can reject a candidate before K11 runs.

## Rollback

Remove only the private K11 source replay/classification and candidate chain call. Preserve live writers, owners, and 36I inputs; return this relationship to `UNKNOWN`.

## Open Questions / Stop Conditions

No gameplay tuning remains open for this slice. Stop classification at `UNKNOWN` if any trusted baseline, complete prefix/archive, exact pass alignment, prior view, availability reason, or full frame comparison cannot be established. Do not change live producer semantics to obtain a positive result.

## Implementer Boundary

Only add detached frame-source reconciliation and `MODEL_PRE_TICK_SOURCE_REPLAY_MATCH`/`UNKNOWN` to the existing private candidate. Keep the live frame writer and all public/persistence/UI boundaries unchanged.
