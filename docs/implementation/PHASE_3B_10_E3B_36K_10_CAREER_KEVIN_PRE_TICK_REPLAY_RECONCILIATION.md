# E3B.36K.10 — Career Kevin E0-8 PRE_TICK replay reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Production compile passed; independent narrow Terra Max review `PASS_WITH_RESIDUAL`, no unresolved P0–P3. Authorized by [ADR E3B.36K.10](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k10-kevin-e0-8-pre_tick-input-replay-reconciliation), `ADOPTED_WITH_GATES`.

## Goal

In the private 36K candidate, replay the complete confirmed 36I MODEL PRE_TICK stream into a fresh detached Kevin E0-8 interpretation and compare its exact lazy-initialization/runtime/accumulator state with the same-cut trusted Career owner.

## In Scope

- Require the same trusted Career candidate, tick-zero baseline, complete confirmed MODEL PRE_TICK prefix, K8 L1 match, and K9 L2 match.
- Validate the revisioned Kevin owner identity and its actual initialized/uninitialized state.
- Replay each non-null frame in producer sequence using its recorded consumer tick; null `NO_INPUT` entries skip runtime creation and observation.
- Compare wrapper flags/tick and all Kevin accumulator raw state, or exact `NOT_YET_INITIALIZED` when no non-null frames exist.
- Update the E3B ADR, this Phase, E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Journal-to-frame upstream source completeness, another per-tick receipt, or other consumers/actors.
- Kevin Goal, strategy, submitted orders, transaction outcome, or public presentation changes.
- Archive transition reconstruction, other owner reconciliation, storage, restore/rebind, or UI.
- Claiming all-owner continuation or enabling Career persistence.

## Architecture Decision Reference

- [E3B exact-continuation ADR, E3B.36K.10 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k10-kevin-e0-8-pre_tick-input-replay-reconciliation), `ADOPTED_WITH_GATES`.
- E3B.34 trusted Kevin raw-owner capture, E3B.36I MODEL PRE_TICK history, E3B.36K.3 bootstrap, and K8/K9 exact L1/L2 replay classifications.

## Dependencies

- Same-cut `CareerRawContinuationCandidateFrame` and captured `CAREER_KEVIN_NAMED_ACTOR_MISREAD/PRIMARY#OWNER`.
- `L1_FACT_INPUT_REPLAY_MATCH` and `L2_FACT_INPUT_REPLAY_MATCH` for this same immutable candidate.
- Trusted factory tick-zero baseline and a complete confirmed contiguous 36I MODEL PRE_TICK stream with no pending/in-doubt state.
- Audited single Kevin misread writer: on a successful admitted tick, a non-null frame lazily creates the runtime and is passed to `observeBeforeDecision` before the decision.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: private candidate status, PRE_TICK stream/owner identity checks, detached replay call after admission release.
- `StockMainAction/src/main/java/StockMainAction/model/intelligence/CareerNamedActorInferenceAccumulator.java`: narrowly scoped boolean-only static replay comparator using a fresh internal accumulator and detached expected Kevin owner values.
- Existing `CareerKevinNamedActorMisreadRuntime`, owner snapshot, and 36I input DTO/writer remain unchanged.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, this Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. A positive classification is possible only for the same trusted Career/candidate after K8 and K9 match, with tick-zero bootstrap and the exact same-cut public-input and Kevin-owner stamps.
2. The MODEL PRE_TICK stream proves trusted origin, complete confirmed contiguous prefix, install baseline sequence/tick zero, matching producer identity, event count/high-water, and no pending/in-doubt state.
3. Each input identity/generation/symbol/sequence/consumer tick/source tick/source status is checked. Non-null frames must match recorded status and satisfy `sourceTick < consumerTick`; replay preserves producer order and does not sort, deduplicate, or requery market state.
4. A null `NO_INPUT` frame skips runtime creation and observation. Every non-null frame, including `UNAVAILABLE` and `INCOMPLETE`, is passed unchanged through the original `accept` semantics in a fresh replay.
5. If the entire prefix has no non-null frame, require the exact `NOT_YET_INITIALIZED` owner state with a null initialized body; an empty initialized runtime is not equivalent.
6. Otherwise require initialized state and compare `eligibleDecisionTick`, `breakoutChaseMisread`, and the entire `AccumulatorState`: generation, fixed Kevin threshold/minimum-distinct/minimum-activity configuration, ordered point entries, ordered observation watermarks, last source/support/rising ticks, availability, and every latest-evaluation/evidence field and order.
7. The helper accepts only detached expected state and immutable recorded values, creates its own accumulator, and returns a boolean. It accepts no live runtime/accumulator, exposes no raw getter, and creates or consumes no capture permit.
8. Replay occurs after root/model capture admission locks release and never modifies the live owner, root, model, history, or public view.
9. Any identity, prefix, source, initialization, replay, exception, or raw comparison uncertainty/mismatch is `UNKNOWN`; all captured source and owner snapshots remain unchanged.
10. A match proves only this Kevin PRE_TICK-to-raw-owner relationship. Overall continuation stays `UNKNOWN_UNPROVEN / INCOMPLETE`; Career persistence stays `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Production compile passed; independent narrow Terra Max source review `PASS_WITH_RESIDUAL`, no unresolved P0–P3.
- Do not add or run tests, run the full suite, launch UI, or enable storage.
- Review trusted roster/writer lifecycle, same-cut identity, confirmed input sequence, source-before-consumer ticks, null/unavailable handling, lazy initialization, all wrapper/accumulator fields/order, lock-free replay, and unknown-on-mismatch behavior.

## Risks / Residuals

- Replay time and temporary allocation grow with the full retained PRE_TICK prefix; long-run cost and capacity are unmeasured.
- Source-to-frame upstream correctness, dynamic lock interleavings, failure injection, cross-version algorithm compatibility, other actor consumers, all-owner continuation, and Career durability are not proven.
- The existing archive-completeness gate may reject the candidate before K8–K10 classification; this Phase does not weaken it.
- Source files/Phase docs in the current worktree are untracked; full HEAD-diff attribution remains limited.

## Rollback

Remove only the private K10 replay helper/classification and candidate chain call. Preserve the live Kevin writer, raw owner, and 36I history; return this link to `UNKNOWN`.

## Open Questions / Stop Conditions

There are no gameplay tuning questions. Stop if trusted bootstrap, roster/coordinator lifetime, single writer, complete confirmed prefix, frame-to-consumer timing, actual lazy initialization, or full raw owner comparison cannot be proven. Do not substitute archive transitions, treat null input as a frame, skip unavailable/incomplete input, or broaden to save/UI work.

## Implementer Boundary

Only add detached MODEL PRE_TICK-to-Kevin raw-state replay and `KEVIN_PRE_TICK_REPLAY_MATCH`/`UNKNOWN` classification to the existing private candidate. Do not change the live model writer, owner capture permit, public contracts, other actors, gameplay, storage, or UI.
