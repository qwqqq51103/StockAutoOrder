# Phase 3B.10 E3B.35: Career player E0-8 candidate owner

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-17). Architecture decision adopted; production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1.

## Goal

Preserve the trusted Career player's E4.6 candidate accumulator as a detached, revisioned continuation owner without enabling save/load or restore.

## In Scope

- Owner `CAREER_PLAYER_NAMED_ACTOR_INFERENCE` / `PRIMARY` / revision 1, bound to the trusted Career root player candidate runtime.
- Exact raw capture of runtime generation and all initialized accumulator state, preserving collection order and actual map entries.
- Private one-use root/model/child capture authority with root lifecycle → model lifecycle → player runtime → accumulator lock order.
- Linked E3B ADR, owner inventory, gaps, master phase list, and GDD progress updates.

## Out of Scope

- Rebuilding from the public transition archive or candidate projection.
- All-owner frame, cross-owner consistency, restore/rebind, Career save/load/publish, strict storage, E3C backend, E4.6 gameplay changes, Kevin state, News, Legacy/Sandbox, and UI.

## Architecture Decision Reference

- [E0-8 named-actor inference ADR](../architecture/adr-career-e0-8-named-actor-inference.md)
- [E3B exact-continuation ADR, E3B.35 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b35-career-player-e0-8-candidate-owner)
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)

## Dependencies

- E4.6 adopted Balanced player candidate and confirmed-frame timing.
- E3A trusted root, quiescent capture boundary, history/failure gates, and existing owner-only capture patterns.
- E3B.34 established the separate Kevin actor-local owner; no state or DTO is shared with that owner.

## Affected Modules / Files / Contracts

- `CareerNamedActorInferenceAccumulator` detached raw owner copy.
- `CareerNamedActorInferenceRuntime` root-owned state copy.
- New immutable `CareerPlayerNamedActorInferenceOwnerSnapshot`.
- `GameSessionRuntime` root permit and owner-only capture route.
- E3B ADR, this Phase, owner inventory, `gaps.md`, E1–E4 master specification, and GDD 09 progress.

## Acceptance Criteria

1. Snapshot identity binds trusted CareerId/origin, exact root/model/runtime/journal references, generation, day/phase/epoch/tick/symbol/journal generation, and fixed owner/revision. Unknown or mismatched capture identity fails closed.
2. Trusted Career runtime must be present and generation-consistent. Null/missing owner fails closed; capture never constructs an empty runtime or accumulator.
3. Snapshot preserves accumulator generation/configuration, every raw key/value in `LinkedHashMap` order, actual `EnumMap` watermark entries, source/support/rising ticks, availability, and the complete latest evaluation with original list order/sentinel. Raw points are not truncated to the public 64-item projection limit.
4. Capture uses private-constructor, one-use, same-thread permits in root lifecycle → model lifecycle → runtime → accumulator order; full stamps are rechecked outside child monitors, child checks do not reacquire root/model/journal/account/OrderBook locks, and permits are revoked in `finally`.
5. Capture rejects untrusted/stale/inactive root, root lifecycle re-entry, active Career history pass, incomplete or failed quiescent gates, wrong generation/journal/runtime/model binding, active tick/root authority/inference frame, and concurrent/mutating state. A valid initial or unavailable candidate is preserved as raw state and does not require a currently confirmed frame.
6. Metadata is `UNKNOWN_UNPROVEN` / `INCOMPLETE`; `CareerStorageCapability` remains `UNSUPPORTED`. No query, all-owner frame, or restore route is added.
7. E4.6 candidate behavior, Kevin, player research, News, Legacy/Sandbox, V1/V2, matching, and UI remain unchanged.

## Implementation Evidence and Acceptance Results

| AC | Result | Evidence |
|---|---|---|
| 1 | PASS_WITH_RESIDUAL | Revision-1 snapshot binds trusted Career identity, generation, day/phase/epoch/tick/symbol/journal generation and the current root/model/runtime/journal through a private capture permit. Unknown-revision decode is not claimed because no decoder/restore route exists. |
| 2 | PASS | Trusted root creation eagerly creates this runtime; missing/null runtime and generation mismatch fail closed. |
| 3 | PASS | Detached DTO preserves all raw point key/value fields and insertion order, actual watermarks, source/support/rising ticks, availability and full latest evaluation. It does not reconstruct from archive/projection or cap raw points to 64. |
| 4 | PASS_WITH_RESIDUAL | Source confirms root → model → runtime → accumulator order, local one-use same-thread permit checks, full stamp checks outside child monitors, and `finally` revocation. Dynamic replay/thread/lock cases remain unverified. |
| 5 | PASS_WITH_RESIDUAL | Root re-entry and active history pass are rejected; model boundary rechecks quiescent state and rejects active root tick permit/inference frame. Initial/unavailable raw state remains capturable. |
| 6 | PASS | Metadata is `UNKNOWN_UNPROVEN` / `INCOMPLETE`; `CareerStorageCapability` remains `UNSUPPORTED`; no query, all-owner frame, or restore was added. |
| 7 | PASS_WITH_RESIDUAL | Scoped review found no E4.6, Kevin, research, News, Legacy/Sandbox, V1/V2, matching, or UI behavior changes. Existing dirty/untracked workspace limits complete diff attribution. |

- Production compile: `mvn -q -DskipTests compile` — PASS after the AC5 rework.
- Independent Terra Max full-phase re-review: `PASS_WITH_RESIDUAL`; initial P1 closed, no unresolved P0/P1.
- Tests: none added or run, per instruction.

## Test Strategy / Expected Evidence

- Per user direction, add or run no tests. Run one production `mvn -q -DskipTests compile` and obtain independent Terra Max source review of field crosswalk, raw order, root/model/child permits, lock order, and fail-closed boundaries.
- Expected evidence: every accumulator field maps to detached state; no archive/projection reconstruction; root runtime null rejects; compile and scoped review results are recorded.

## Risks

- Omitting raw points, de-duplication watermarks, latest evaluation, or generation could change later player candidate queries.
- Incorrect lock order or a stale root/model/journal stamp could produce a mixed owner snapshot.
- The dirty/untracked workspace limits complete baseline diff attribution.
- Permit replay/wrong-thread matrices, dynamic lock interleavings, non-empty state parity, and Legacy/Sandbox parity remain unverified.

## Rollback

Remove only this DTO, capture permits, and owner-only capture route. Do not reset or reconstruct a live candidate accumulator. Keep storage `UNSUPPORTED`; future full-frame capture must reject when this owner is absent.

## Open Questions

- Whether future restore rebind can preserve one exact joint cut across this owner, the public-intelligence journal, and all remaining owners is unresolved and outside this Phase.
- Public archive replay is not an accepted alternative because its input coverage is incomplete.

## Implementer Boundary

Only implement the trusted Career player candidate owner capture and linked documentation. Do not change E4.6 inference behavior, archive semantics, Kevin, all-owner composition, E3C, save/load/restore, News, or UI.
