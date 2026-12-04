# Phase 3B.10 E3B.36L-R — Bytes Diagnostic Institutional Tactical and Kevin Runtime Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [Slots 27, 29, 28, and 30 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-institutional-tactical-and-kevin-runtime-owners-slots-27-29-28-30). Production compile passed and the independent narrow review found no P0–P3. No tests were added or run per user direction. The candidate remains diagnostic, private, and disposable; this Phase does not enable Career continuation or playability.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-TACTICAL-KEVIN-RESTORE-1`

Restore and read back fixed manifest slots 27 → 29 → 28 → 30 from the same canonical revision-3 bytes cut. Preserve the callback-sensitive restore order and destroy the isolated candidate on every outcome.

## In Scope

- Decode and validate slots 27, 29, 28, and 30 from the same canonical revision-3 envelope:
  - Slot 27: `CAREER_NAMED_INSTITUTIONAL_TACTICAL/PRIMARY#OWNER`
  - Slot 29: `CAREER_KEVIN_STRATEGY_MODE/PRIMARY#OWNER`
  - Slot 28: `CAREER_KEVIN_CADENCE_SUPPORT/PRIMARY#OWNER`
  - Slot 30: `CAREER_KEVIN_RISK_RECOVERY/PRIMARY#OWNER`
- Preserve exact restore order 27 → 29 → 28 → 30.
- Reuse the existing model restore APIs, adapters, coordinator, paired profile state, shared RiskRecovery instance, and exact readbacks.
- Keep slot 31 excluded. Its known lifecycle P1 remains a separate ADR/Phase gate and must not be weakened or described as fixed here.

## Out of Scope

- Slot 31 lifecycle conflict or any slot-31 restore attempt.
- Slot 35 BotStrategy or other later owners.
- Changing DTOs/codecs, public APIs, source-bound permits, locks, manifest, wire revision, Career/Legacy/Sandbox behavior, or gameplay values.
- Candidate sealing, release, ticking, callback execution, strategy decisions, matching, publication, storage, save/load, or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Diagnostic Institutional Tactical and Kevin Runtime Owners (Slots 27, 29, 28, 30)](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-institutional-tactical-and-kevin-runtime-owners-slots-27-29-28-30), adopted 2026-12-02.
- Existing source-bound owner restore contracts for Institutional Tactical, Kevin Strategy Mode, Kevin Cadence Support, and Kevin Risk Recovery.

## Dependencies

- Same canonical revision-3 cut; bytes readbacks through slots 24 → 25 → 26 and slots 22 → 23 must have completed.
- Direct dependencies: slot 27 requires 26/23/22/5/6; slot 29 requires 27/23/5/6; slot 28 requires 29/23/5/6; slot 30 requires 28/29/23/5/6.
- Existing participant account bindings, candidate model clock, fixed actors/adapters, Kevin coordinator, paired cadence profiles, tactical/support snapshots, and shared RiskRecovery policy instance.
- Slot 31 remains blocked by its separate lifecycle P1.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: decoded-cut validation, private bytes authority/children, ordered restore/readback, and cleanup.
- Existing `StockMarketModel` restore methods, actor adapters, coordinator, owner snapshots, and codecs remain unchanged.
- No changes to source-bound routes, public permit signatures, envelope revision, 37-slot manifest, or storage capability.

## Acceptance Criteria

1. Decode slots 27, 29, 28, and 30 only from the same canonical revision-3 envelope. Validate owner metadata, stamps, identity, mode, participant bindings, and same-cut values before target mutation.
2. Preserve encoded `UNKNOWN_UNPROVEN` / `INCOMPLETE`. Encoded `TRUSTED_FACTORY` remains a DTO assertion only and does not establish historical source trust or full-cut proof.
3. Restore slot 27 only after slots 26, 23, 22, 5, and 6 have completed required consumption and readback. Reuse the existing model path to restore and read back the fixed Black Shark and Yongsheng tactical adapter caches, including nullable and sentinel fields and exact actor/adapter bindings.
4. Restore slot 29 only after slot 27, 23, 5, and 6 readbacks. Reuse the existing Kevin strategy-mode and coordinator-mode setter and exact model/coordinator/NamedAgent readback. Preserve its existing mode-refresh behavior; do not count cadence or paused-goal risk side effects as restoration of slots 28 or 30.
5. Restore slot 28 only after slot 29, 23, 5, and 6 readbacks. Restore and read back both captured cadence profiles, coordinator cadence/support state, tactical cache, nullable/sentinel values, and paired Kevin strategy identity. Do not infer these values from slot 29's refresh.
6. Restore slot 30 only after slots 28, 29, 23, 5, and 6 readbacks. Preserve the captured RiskRecovery episode/policy values in the same shared policy instance; do not replace, recompute, or replay it. Require existing exact readback.
7. Issue each private one-use bytes child only after its direct prerequisites are read back. Bind it to the exact owner DTO, decoded cut, candidate, issuing thread, and target generation N+1. Keep all source-bound checks unchanged.
8. Record each target owner only after its existing model restore returns successfully with exact readback. Any cut, stamp, identity, mode, binding, permit, or model mismatch fails closed.
9. Revoke all children/authority and destroy the candidate on success or failure. If a later owner fails after prior candidate mutation, discard the entire candidate; do not claim per-owner rollback atomicity.
10. Keep slot 31 excluded. Do not weaken its root capture gate, change its lifecycle guard, or claim its P1 is fixed by this Phase.
11. Keep the candidate private and quarantined. Do not tick, execute decisions, run callbacks, match, seal, store, publish, or expose it. Do not claim source trust, complete continuation, or playability.

## Test Strategy

Per current user direction, add or run no tests. Run only one `mvn -q -DskipTests compile` in `StockMainAction/` and request one independent narrow review of owner order, direct prerequisites, callback effects, adapter/coordinator/profile bindings, shared RiskRecovery identity/readback, source-bound guard preservation, slot-31 exclusion, and candidate cleanup.

## Acceptance Criteria Results

1. **PASS:** all four owners decode from the same canonical revision-3 cut; metadata, stamps, identities, modes, participant bindings, and cross-cut values are checked before restore.
2. **PASS:** encoded `UNKNOWN_UNPROVEN` / `INCOMPLETE` remain unpromoted; `TRUSTED_FACTORY` is not treated as historical source proof.
3. **PASS:** slot 27 follows its direct readbacks and restores both fixed tactical adapters through the existing model seam.
4. **PASS:** slot 29 follows slot 27 and retains the existing mode refresh behavior; its side effects are not counted as slots 28/30 restoration.
5. **PASS:** slot 28 restores and reads back its captured cadence/support values after the slot-29 callback.
6. **PASS:** slot 30 restores the captured values in the same shared RiskRecovery instance and reads them back.
7. **PASS:** children are one-use and bound to the exact DTO, decoded cut, candidate, thread, and N→N+1 generation; source-bound checks remain present.
8. **PASS:** readback is recorded only after the existing model restore succeeds; mismatches fail closed.
9. **PASS (static):** the cleanup path revokes authority and closes the candidate. Cleanup-failure behavior remains dynamically unverified.
10. **PASS:** slot 31 is excluded; its lifecycle P1 is unchanged.
11. **PASS:** the candidate remains quarantined and disposable; no execution, publication, storage, or playability is enabled.

## Implementation Evidence

- `mvn -q -DskipTests compile` exited 0.
- Independent narrow review: `PASS_WITH_RESIDUAL`, no P0–P3 and no blocking findings.
- No tests were added or run. The review statically confirmed the callback-sensitive 27 → 29 → 28 → 30 order, one-use authority/readback chain, shared RiskRecovery identity, unchanged source-bound gates, slot-31 exclusion, and candidate cleanup.

## Expected Evidence

- One production compile exits 0.
- Independent narrow review result with findings and residuals; no unresolved P0/P1.
- AC-to-source evidence and documentation closeout. Compile-only evidence does not establish dynamic restore behavior.

## Risks and Residuals

- Slot 29 can refresh cadence or paused-goal risk state. The adopted 27 → 29 → 28 → 30 order is required so later owners restore their own captured state afterward.
- Slot 30 must retain the same shared RiskRecovery instance; replacing it would break the existing ownership contract.
- A later owner may fail after earlier owners have mutated the private candidate. Safety depends on candidate isolation and disposal, not per-owner rollback.
- Malformed DTOs, callback effects, permit/thread misuse, cleanup failures, and lock interleavings remain dynamically unverified under compile-only validation.
- Slot 35 BotStrategy and later owners remain outside this Phase; the four restored owners do not establish complete continuation.
- Slot 31 remains blocked by its separate lifecycle P1. This Phase does not close that gate or enable playable continuation.

## Rollback

Remove only private bytes decode, authority, ordered restore, and target readback for slots 27, 29, 28, and 30, returning candidate cleanup to after slot 26. Preserve all prior bytes scopes, source-bound restore methods, model APIs, and owner codecs.

## Open Questions

None within the adopted decision. Slot 31's lifecycle P1 remains a separate architecture and Phase gate.

## Implementer Boundary

Only implement private bytes restore/readback for slots 27 → 29 → 28 → 30 in `GameSessionRuntime.java`. Do not change model restore APIs, snapshots/codecs, public or source-bound paths, or slot 31. Keep the candidate isolated and disposable. This project has no Project Worker, so the Main Agent implements; request one independent Reviewer after the compile-only check.
