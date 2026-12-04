# Phase 3B.10 E3B.33: Career named Institutional tactical cache owner

## Status

`DONE_WITH_RESIDUAL_RISK`

## Goal

Capture the raw tactical decision cache for the two fixed named Institutional actors as one detached revision-1 owner snapshot, without changing gameplay or enabling persistence.

## In Scope

- Fixed slots: Black Shark `actor.black_shark_capital` / `INSTITUTIONAL:FOREIGN:1`, then Yongsheng `actor.yongsheng_investment` / `INSTITUTIONAL:INVESTMENT_TRUST:1`.
- Each adapter's raw nullable `lastDecision` and raw `lastDecisionTick`; all 21 immutable `InstitutionalDecision` fields are copied without recomputation or normalization.
- Trusted root → model lifecycle → one tactical adapter monitor at a time, with one-use root and slot-bound child permits.
- E3B ADR, owner inventory, Gap record, E3 parent status, and GDD progress note.

## Out of Scope

- Gameplay decisions, Goal/Belief/Risk/support, InstitutionalTraderAI core/cadence, mode capture beyond an admission check, all-owner frame, restore, save/load/publish, E3C, Career News/events, Legacy/Sandbox changes, tests, and UI.

## Architecture Decision Reference

- [E3B exact continuation ADR: E3B.33 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b33-career-named-institutional-tactical-cache-owner)
- [Career owner/mutation inventory](../architecture/career-continuation-owner-inventory.md)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)

## Dependencies

- E3A trusted Career root/quiescent boundary, E3B.4 fixed participant/account roster, E3B.18 Institutional core/cadence, E3B.20 named Goal runtime, and E3B.26 Black Shark Belief owner.
- Source gates: confirm all tactical `assess()` writers run under the Career model lifecycle; no Career-accessible wrapper/adapter alias bypasses the root; exact actor/runtime/adapter class and slot bindings; and no adapter-to-model/root reverse lock path.

## Affected Modules / Files / Contracts

- New `CareerNamedInstitutionalTacticalOwnerSnapshot` immutable DTO.
- `InstitutionalTacticalPolicyAdapter`: package-private synchronized exact copy seam guarded by a private-constructor child permit.
- `StockMarketModel`: fixed actor/runtime/adapter identity validation, root permit consumption, sequential child capture, and stamp rechecks.
- `GameSessionRuntime`: trusted root one-use capture permit and root-owned route.
- This Phase, E3B ADR, owner inventory, `gaps.md`, E1–E4 master specification, and GDD 09 progress.

## Acceptance Criteria

1. Capture accepts only a fresh trusted Career root at the existing ready/quiescent model cut; it fails closed for stale generation/stamp, wrong root/model/thread, reused permit, non-Career origin, close/frozen/in-doubt state, or unsupported wrapper mode.
2. The snapshot contains exactly the two fixed slots in declared order, bound to exact named actor, institutional role/ordinal, actor instance, wrapper, and distinct tactical adapter references.
3. Each slot preserves raw `lastDecisionTick` and nullable `lastDecision`. A present decision preserves all 21 source fields, including raw reason/status, event inputs, price/quantity, cooldown and RNG draw count. No value is inferred, normalized, or repaired.
4. The DTO is detached and immutable. Capture only reads adapter-owned values; it does not call `assess`, advance ticks, evaluate Goal/Risk, execute orders, call callbacks, draw RNG, access account/OrderBook locks, or perform I/O.
5. Capture checks Black Shark and Yongsheng wrapper mode is `LEGACY`; mode is only a capture gate and is not represented as saved state. E3B.18 core, E3B.20 Goal, E3B.26 Belief, actor traces, and other owner values are not duplicated or inferred.
6. Root/model stamps are checked before and after the two sequential adapter copies. Each child permit is bound to one adapter and checks only its local monitor/reference/thread capability, avoiding reverse model/root locking.
7. Career `CareerStorageCapability` remains `UNSUPPORTED`; this owner is not an all-owner frame and does not enable restore, save/load, News, or gameplay mode changes.

## Test Strategy

- Do not add or run tests per the user's direction to keep verification light.
- Run one production `mvn -q -DskipTests compile` after implementation and obtain a narrow independent source review of the raw field crosswalk, all `assess()` writers, root/model/adapter lock order, permit binding, immutability, and scope.
- Permit replay/wrong-thread runtime behavior, non-empty candidate values, and Legacy/Sandbox parity remain explicit residuals.

## Expected Evidence

- Source callsite crosswalk for the only two adapter writers and their Career model lifecycle admission.
- Stable two-slot actor/account/runtime/adapter binding and root/model stamp-bound permit chain.
- Production compile result and independent review outcome.
- Phase AC closeout and source-scope record; no test or runtime claim.

## Risks

- Reconstructing decisions from another owner or tick could change future Goal/Risk/execution behavior.
- An unlisted external adapter alias or writer outside the model lifecycle would invalidate the atomic capture cut.
- The two-slot DTO does not prove cross-owner consistency or complete NPC continuation; Career storage remains closed.

## Rollback

Remove only the DTO, root/model/child permits, adapter copy seam, and linked documentation. Do not mutate or reset any live tactical cache, and do not enable Career storage.

## Open Questions

None. Any newly found writer, alias, identity mismatch, or reverse lock route keeps the affected criterion pending and returns the boundary to Architect.

## Implementer Boundary

Implement only the files/contracts listed above. Do not change Institutional decisions, actor modes, Goal/Belief/Risk/support behavior, OrderBook/account behavior, Career persistence capability, E3C/E4, Legacy/Sandbox, or UI.

## Closeout

- AC1–AC7: `PASS` by source review. The implementation binds the two fixed slots and raw 21-field decision cache, uses detached immutable state, and keeps the root → model → one adapter lock order without account/OrderBook monitors.
- Production `mvn -q -DskipTests compile`: `PASS` after the final lock-scope correction.
- Independent source review: `PASS_WITH_RESIDUAL`; the initial P1 caused by reusing the account-locking full roster validator was removed. Re-review found no P0–P3.
- No tests were added or run, per the user's direction to keep verification light.
- Residual: permit replay/wrong-thread behavior, dynamic lock interleavings, non-empty cache values, Legacy/Sandbox parity, and complete dirty-tree attribution were not dynamically verified. This owner is not an all-owner frame; Career restore/save/load/publish remain disabled and `CareerStorageCapability` remains `UNSUPPORTED`.
