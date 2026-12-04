# E3B.36K.7 — Career Player E0-8 POST_PASS replay reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Authorized by [ADR E3B.36K.7](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k7-career-player-e0-8-accumulator-reconciliation-from-36i-post_pass-inputs), `ADOPTED_WITH_GATES`.

## Goal

In the private 36K candidate, replay the complete confirmed 36I POST_PASS inputs into a fresh detached accumulator and compare every raw field with the same-cut Career player E0-8 accumulator owner.

## In Scope

- Require same-cut trusted Career lineage, the tick-zero install baseline, and a complete confirmed contiguous POST_PASS prefix.
- Replay immutable frames in original producer-sequence order with existing `accept` semantics.
- Compare every raw accumulator field and collection order; classify exact replay match or preserve raw data with `UNKNOWN`.
- Update the E3B ADR, this Phase, E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Any change to live accumulator writes, E0-8 policy, 36I writers, input DTOs, other streams/owners, or decisions.
- Replay from transition archive, PRE_TICK inputs, or public candidate views.
- UI, Career persistence, restore/rebind, compaction, or all-owner completeness claims.

## Architecture Decision Reference

- [E3B exact-continuation ADR, E3B.36K.7 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k7-career-player-e0-8-accumulator-reconciliation-from-36i-post_pass-inputs), `ADOPTED_WITH_GATES`.
- Existing E3B.35 player owner, 36I trusted tick-input history, and 36K.1–36K.6 same-cut candidate.

## Dependencies

- E3B.35 trusted player inference owner capture.
- E3B.36I trusted POST_PASS stream with complete confirmed prefix.
- E3B.36K.2 raw candidate, K3 tick-zero baseline, and same-cut owner capture.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: private candidate validation, detached replay, and private link classification.
- `StockMainAction/src/main/java/StockMainAction/model/intelligence/CareerNamedActorInferenceAccumulator.java`: a narrowly scoped raw-state copy/comparison helper for detached replay only; do not change `accept` or live writes.
- Existing `CareerPlayerNamedActorInferenceOwnerSnapshot` and `CareerPublicIntelligenceTickInputHistorySnapshot` contracts remain unchanged.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, this Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. Replay is available only for the same fresh trusted Career candidate; Career/root/runtime/generation/journal/capture identity must match.
2. The POST_PASS stream proves trusted-factory origin, tick-zero install baseline, contiguous producer sequence, confirmed high-water, and no pending/in-doubt/failure state; otherwise classify `UNKNOWN`.
3. Replay follows the original producer sequence without sorting, deduplicating, or merging by tick.
4. A `NO_INPUT` entry with no frame skips `accept`; each recorded non-null frame, including `UNAVAILABLE` and `INCOMPLETE`, is passed to the existing `accept` method unchanged.
5. Replay uses a new detached accumulator configured from the captured owner; it never reads, mutates, or replaces the live accumulator.
6. A zero-entry stream is compared with the genuine initial state of a new accumulator; it cannot be treated as an automatic match.
7. Comparison includes every raw `AccumulatorState` field and order: generation/configuration, ordered point key/value pairs, ordered watermarks, source/support/rising ticks, availability, and every latest-evaluation field/list.
8. Only a full confirmed-prefix and full raw-state match is `PLAYER_POST_PASS_REPLAY_MATCH`; any uncertain source, replay failure, or mismatch preserves both raw snapshots and remains `UNKNOWN`.
9. Transition archive, PRE_TICK stream, and public candidate view are not substitutes. Live writer, policy, other owners/streams, public DTOs, and gameplay semantics remain unchanged.
10. Overall continuation stays `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage stays `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Run production compile and obtain an independent narrow Terra Max source review.
- Do not add or run tests, run the full suite, or launch UI.
- Review the audited single writer, tick-zero baseline, confirmed prefix/high-water, producer-order replay, `NO_INPUT`, unavailable/incomplete handling, fresh detached state, genuine empty-state comparison, complete raw field/order comparison, and `UNKNOWN` behavior.

## Risks / Residuals

- Replay is O(prefix length) and allocates temporary state; dynamic long-run cost is not measured.
- Source/replay equality does not prove other actor inputs, quote/depth consumption, all-owner completeness, or storage durability.
- Runtime interleavings, process failure, and capacity/save-budget fit remain unverified.

## Rollback

Remove only the private replay/classification and read-only helper. Keep the live E0-8 accumulator and 36I history untouched; classify the link as `UNKNOWN`. Career storage remains disabled.

## Open Questions / Stop Conditions

Stop if the tick-zero baseline, complete confirmed prefix, single writer, captured configuration, or complete raw-state comparison cannot be proven without changing live semantics. Do not substitute archive rows, ticks, or public views. Stop if replay touches the live accumulator or drops/reorders a recorded frame.

## Implementer Boundary

Only implement detached POST_PASS replay, complete raw-state comparison, private `PLAYER_POST_PASS_REPLAY_MATCH`/`UNKNOWN` classification, and the listed documentation. Do not change live E0-8 or 36I writers, policy, public DTOs, other owners/streams, UI, or storage.

## Implementation Evidence and Closeout

- **AC1–AC4：PASS（source review）** — replay is limited to the same trusted candidate and complete tick-zero-based confirmed prefix, uses producer order, skips `NO_INPUT`, and passes every non-null frame unchanged to the existing accumulator logic.
- **AC5–AC8：PASS（source review）** — replay runs after root/model admission returns, on a new detached accumulator configured from the captured owner. Record equality checks all raw state and list order, including the zero-event initial state; any source, replay, or comparison uncertainty remains `UNKNOWN` without changing either captured owner.
- **AC9–AC10：PASS（scope evidence）** — no archive/PRE_TICK/public-view substitute or live/public/storage change was added. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
- **Verification:** `mvn -q -DskipTests compile` passed. Independent narrow Terra Max review found no P0/P1 blocker. No tests were added or run.

### Residual Risk

Each candidate capture copies and replays the full POST_PASS prefix, so work and temporary allocation grow with prefix length. Long-run cost and capacity/save-budget fit were not measured. Other actor/source provenance, all-owner completeness, runtime interleavings, process durability, and Career persistence remain open.
