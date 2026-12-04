# Phase 3B.10 E3B.34: Career Kevin E0-8 misread owner

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-17). Architecture adopted, implementation compiled, and Terra Max source review completed with no unresolved P0/P1.

## Goal

Capture Kevin's E4.6 actor-local E0-8 inference state as one detached, revisioned Career owner so future exact continuation can preserve the state that affects Kevin's later decisions.

## In Scope

- Owner `CAREER_KEVIN_NAMED_ACTOR_MISREAD` / `PRIMARY` / revision 1, bound to `actor.kevin` / `RETAIL_INVESTOR:4`.
- Preserve the runtime's actual lazy-uninitialized state or all initialized runtime and accumulator fields without normalization or recomputation.
- Root-to-model one-use capture permits and the fixed root lifecycle → model lifecycle → Kevin runtime → accumulator lock order.
- Update the E3B ADR, owner inventory, progress gaps, parent phase, and GDD progress.

## Out of Scope

- Player-side `CareerNamedActorInferenceRuntime`; it is a separate root owner and remains an inventory gap.
- All-owner frame, cross-owner consistency, restore/rebind, Career save/load/publish, strict storage, E3C backend, gameplay changes, News, Legacy/Sandbox, and UI.

## Architecture Decision Reference

- [E0-8 named-actor inference ADR](../architecture/adr-career-e0-8-named-actor-inference.md)
- [E3B exact-continuation ADR, E3B.34 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b34-career-kevin-e0-8-misread-owner)
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)

## Dependencies

- E4.6 adopted E0-8 behavior and actor-local Kevin runtime.
- E3A trusted Career root, quiescent capture boundary, and existing admission/failure gates.
- Existing E3B fixed-purpose owner capture pattern.

## Affected Modules / Files / Contracts

- `CareerNamedActorInferenceAccumulator` exact detached owner copy.
- `CareerKevinNamedActorMisreadRuntime` exact detached state copy.
- New immutable `CareerKevinNamedActorMisreadOwnerSnapshot`.
- `StockMarketModel` exact Kevin binding, model permit, capture route, and quiescent checks.
- `GameSessionRuntime` root permit and owner-only capture route.
- E3B.34 Phase, E3B ADR, owner inventory, `gaps.md`, E1–E4 master specification, and GDD 09 progress.

## Acceptance Criteria

1. The DTO identity binds trusted CareerId/origin, exact generation, day/phase/epoch/tick/symbol, and fixed Kevin actor/participant slot. Unknown or mismatched identity/revision fails closed.
2. The owner body distinguishes `NOT_YET_INITIALIZED` (the actual model runtime is `null`) from `INITIALIZED`. Capture never creates a runtime or synthesizes an empty accumulator.
3. An initialized copy preserves `eligibleDecisionTick`, `breakoutChaseMisread`, accumulator generation/configuration, every ordered raw evidence point and key, every actual last-counted activity tick, source/support/rising ticks, availability, and the complete raw latest evaluation including list order and unavailable sentinel. It does not rebuild state from the public projection or truncate raw points to the 64-item projection limit.
4. Capture uses a private-constructor, one-use root permit and exact model/runtime binding under root lifecycle → model lifecycle → Kevin runtime → accumulator locks. It rechecks the full capture stamp outside child monitors and revokes permits in `finally`.
5. Capture rejects an active tick/root authority, active inference frame, temporary Kevin Goal path or mode, pending previous mode, non-quiescent/frozen/incomplete root, unavailable News-disabled policy, or mismatched Kevin participant/coordinator binding. It does not acquire account/OrderBook locks or invoke callbacks, decisions, ticks, RNG, or I/O.
6. The owner is internal only with `UNKNOWN_UNPROVEN` production continuity and `INCOMPLETE` coverage. `CareerStorageCapability` remains `UNSUPPORTED`; no all-owner frame or player query is added.
7. Legacy/Sandbox, E4.6 behavior, V1/V2, matching, News, and UI remain unchanged.

## Implementation Evidence and Acceptance Results

| AC | Result | Evidence |
|---|---|---|
| 1 | PASS_WITH_RESIDUAL | Revision-1 snapshot is created only through the trusted root/model capture route and binds the Career id, generation, day/phase/epoch/tick/symbol, and fixed Kevin slot. Unknown-revision decode behavior is not claimed because no decoder/restore route exists. |
| 2 | PASS | A null model runtime produces `NOT_YET_INITIALIZED`; capture does not instantiate a runtime or accumulator. |
| 3 | PASS | Detached DTO maps all runtime markers, ordered raw points, actual de-duplication watermarks, accumulator settings/ticks/availability, and full latest evaluation. Raw points are not truncated to the 64-item public evidence cap. |
| 4 | PASS_WITH_RESIDUAL | Source confirms one-use root/model/runtime/accumulator permit chain, fixed lock order, out-of-child-monitor stamp rechecks, and `finally` revocation. Dynamic lock interleavings and permit replay/wrong-thread variants were not exercised. |
| 5 | PASS_WITH_RESIDUAL | Source rejects active tick/inference state, temporary Kevin mode/path, News/Event state, non-quiescent root, and mismatched actor binding. The coordinator's only construction site passes roster slot 4 and its owner is `private final`; no extra runtime identity anchor is needed. Dynamic failures were not exercised. |
| 6 | PASS | Snapshot metadata remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; `CareerStorageCapability` stays `UNSUPPORTED`; no all-owner or player candidate owner was added. |
| 7 | PASS_WITH_RESIDUAL | Scoped source review found no gameplay, Legacy/Sandbox, V1/V2, matching, News, or UI behavior change. Existing dirty/untracked work limits complete diff attribution. |

- Production compile: `mvn -q -DskipTests compile` — PASS.
- Independent Terra Max source review: `PASS_WITH_RESIDUAL`; no unresolved P0/P1.
- Tests: none added or run, per instruction.

## Test Strategy / Expected Evidence

- Per user direction, add or run no tests. Run one production `mvn -q -DskipTests compile` and obtain independent source review of raw-field crosswalk, lazy state, permits, lock order, Kevin binding, and scope.
- Expected evidence: each accumulator field maps to a detached DTO field; `null` is represented as `NOT_YET_INITIALIZED`; capture has no gameplay side effects; Career storage remains closed.

## Risks

- Omitting points, last-counted ticks, latest evaluation, or the outer misread marker can change Kevin's future behavior.
- Treating the player's candidate accumulator as Kevin's state would violate actor-local ownership.
- Current generation is capture provenance, not a persistent identity; a future restore needs an explicit trusted rebind and joint journal/frame cut.
- Dirty and untracked workspace changes limit complete baseline diff attribution.
- Permit replay/wrong-thread/stale-stamp matrices, non-empty state parity, dynamic lock interleavings, and Legacy/Sandbox runtime parity remain unverified.

## Rollback

Remove only this DTO, capture permits, capture seam, and documentation. Do not mutate/reset a live Kevin owner. Keep storage `UNSUPPORTED`; any later full frame must reject this owner if absent.

## Open Questions

- Whether the root-side player candidate accumulator needs exact continuation remains a separate owner decision; this Phase does not infer that requirement.
- The all-owner frame and 20–30 day capacity/history completeness remain incomplete.

## Implementer Boundary

Only implement the Kevin E0-8 owner capture and linked documentation. Do not change E4.6 inference behavior, E3C, all-owner composition, save/load, News, UI, or another actor.
