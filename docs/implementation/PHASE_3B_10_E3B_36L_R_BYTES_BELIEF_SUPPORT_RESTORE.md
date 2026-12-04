# Phase 3B.10 E3B.36L-R — Bytes Diagnostic Belief and Support Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [Slots 24–26 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-belief-and-support-owners-slots-24-26). It adds only private diagnostic restore/readback and does not enable Career continuation or playability.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-BELIEF-SUPPORT-RESTORE-1`

Restore and read back fixed manifest slots 24 → 25 → 26 (Black Shark Belief → Lao Wang Belief → Lao Wang Support) from the same canonical revision-3 bytes cut. Keep the candidate private and destroy it on every outcome.

## In Scope

- Decode slots 24, 25, and 26 from the same canonical revision-3 envelope; validate each owner’s identity, revision, capability, stamp, mode, and actor bindings.
- Add private one-use bytes authority children and target readbacks in dependency order: slot 24 requires 23/22/5/6; slot 25 requires 24/23/22/5/6; slot 26 requires 25/23/22/5/6.
- Preserve Black Shark’s captured raw Belief engine state and related runtime queues, ordering, view/evidence, and processed News IDs even when `BELIEF_OFF`.
- Before slot 25 mutation, enforce `compatibilityGoalHandoffActive == slot23.LaoWang.goalAwarePath == false`. Reject any mismatch; never normalize a `true` value to `false`.
- Preserve slot 26’s exact binding to `RetailInvestor3`, the Lao Wang wrapper, and `localBotStrategies[2]`.
- Reuse existing model restore APIs, codecs, locks, bindings, and exact readback. Preserve source-bound checks and contracts.
- Keep all candidate mutation isolated. The terminal section remains decode-only and is not installed.

## Out of Scope

- Slot 35 BotStrategy and other later cadence/tactical owners.
- Any new gameplay values, mode changes, behavior normalization, or strategy-readiness claim.
- Changes to owner snapshots/codecs, public APIs, source-bound permits, locks, envelope revision, fixed 37-slot manifest, Event/News behavior, or Legacy/Sandbox behavior.
- Candidate sealing, release, ticking, callback execution, decisions, matching, publication, storage, save/load, or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Diagnostic Belief and Support Owners (Slots 24–26)](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-belief-and-support-owners-slots-24-26).
- Existing source-bound restore decisions and owner restore contracts for Black Shark Belief, Lao Wang Belief, and Lao Wang Support.

## Dependencies

- Same canonical revision-3 37-owner cut, with existing bytes readbacks through slots 22 → 23.
- Slot 24 direct prerequisites: slots 23, 22, 5, and 6.
- Slot 25 direct prerequisites: slots 24, 23, 22, 5, and 6.
- Slot 26 direct prerequisites: slots 25, 23, 22, 5, and 6.
- Existing candidate account bindings, Career logical clock, fixed actor identities, owner codecs, and model restore/readback APIs.
- Slot 35 remains later. Slot 25 cadence refresh effects do not establish that slot 35 or other later tactical owners are restored.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: bytes cut validation, private authority/child scopes, ordered restore/readback, and cleanup.
- Existing `StockMarketModel` and Lao Wang / Black Shark restore methods remain unchanged.
- Existing owner snapshots and codecs remain unchanged.
- No changes to envelope revision, manifest, public permit signatures, storage capability, or source-bound restore path.

## Acceptance Criteria

1. Decode slots 24–26 only from the same canonical revision-3 envelope. Validate each owner’s actual identity, revision, capability, Career ID, source generation, symbol, day, phase, ticks, phase epoch, simulation tick, and owner-specific bindings against the accepted cut.
2. Treat encoded `TRUSTED_FACTORY` only as a DTO assertion. Preserve `UNKNOWN_UNPROVEN` / `INCOMPLETE`; bytes do not establish historical source trust or full-cut proof.
3. Restore slot 24 only after slots 23, 22, 5, and 6 have completed the required consumption and target readback. Preserve Black Shark’s actual encoded Belief state while `BELIEF_OFF`; do not synthesize empty engine, queue, order, view, evidence, or processed-News state, and do not reconstruct raw state from a view.
4. Before slot 25 mutation, require `compatibilityGoalHandoffActive == slot23.LaoWang.goalAwarePath == false`, along with the adopted LEGACY / BELIEF_OFF / V1 / V2 disabled state, Event/News policy, stamps, and logical ticks. Reject mismatch before mutation. Never turn `true` into `false` to force agreement.
5. Restore and read back slot 25 through the existing model path. Any `setGoalAwarePath(false)` or cadence/tactical refresh side effects remain confined to the disposable candidate. Do not claim that these side effects restore later tactical or cadence owners.
6. Restore slot 26 only after slot 25 and its direct prerequisites have completed readback. Preserve exact object bindings to the same `RetailInvestor3`, Lao Wang wrapper, and `localBotStrategies[2]`; restore and read back existing support counters, nullable values, trace, watermark, and other encoded values without synthesis or normalization.
7. Each bytes child is one-use and bound to the exact owner DTO, decoded cut, candidate, issuing thread, direct prerequisite readbacks, and target generation N+1. Keep source-bound root/snapshot/thread/target/generation checks and public permit signatures unchanged.
8. Record each target owner readback only after the existing model restore returns with exact readback success. Any cut, stamp, mode, handoff, roster, identity, permit, or model readback mismatch fails closed.
9. Revoke all children and authority and destroy the entire candidate on success or failure. A later owner failure after earlier private mutations is contained by discarding the candidate; do not claim per-owner rollback atomicity.
10. Keep the candidate quarantined and `RESTORING`. Do not install terminal latches, tick, execute decisions, match, run callbacks, seal, store, publish, or expose it. Do not claim trusted source, complete continuation, or playability.

## Test Strategy

Per current user direction, add or run no tests. Run only one `mvn -q -DskipTests compile` in `StockMainAction/` and request one independent narrow review of slot ordering and dependencies, Belief raw-state preservation, Goal-handoff rejection, Lao Wang object bindings, source-bound checks, and candidate cleanup.

## Expected Evidence

- One production compile exits 0.
- Independent narrow review result with findings and residuals; no unresolved P0/P1.
- AC-to-source evidence and documentation closeout. Do not claim runtime behavior from compile-only evidence.

## Risks and Residuals

- `BELIEF_OFF` does not prove that Black Shark runtime state is empty. Dropping captured engine, queue, evidence, view, or processed-News state would change continuation.
- Slot 25 must reject contradictory handoff state before mutation; normalizing the flag would hide a cross-owner inconsistency.
- Slot 25 restore may refresh cadence or tactical cooldown ownership before slot 35 and other later owners are restored.
- A later failure can follow partial mutation inside the candidate; safety depends on candidate isolation and disposal, not per-owner rollback.
- Malformed-state, permit/thread misuse, cleanup-failure, and lock-interleaving behavior remain dynamically unverified under the compile-only scope.
- This Phase does not prove historical source trust, full shared-cut consistency, storage, publication, or playable continuation.

## Rollback

Remove only the private bytes slots-24/25/26 decode, authority, ordered restore, and target-readback calls, returning candidate cleanup to after slot 23. Preserve prior bytes scopes, source-bound restore paths, model APIs, and owner codecs.

## Open Questions

None within the adopted decision. No gameplay value is introduced. Stop and reopen the ADR if implementation requires changing mode or handoff semantics, object bindings, owner schemas, lock order, public APIs, or source-trust claims.

## Implementer Boundary

Only implement private bytes restore/readback for slots 24 → 25 → 26 in `GameSessionRuntime.java`. Do not modify model restore APIs, owner snapshots/codecs, public or source-bound paths, or slot 35 and later owners. Keep the candidate isolated and disposable. This project has no Project Worker, so the Main Agent implements; request one independent Reviewer after the compile-only check.

## Implementation Closeout

- Implemented same-cut decode and metadata checks for slots 24–26, one-use bytes authority children, and ordered model restore/readback after slots 22 → 23. Black Shark's original DTO is passed directly to its model restore; no `BELIEF_OFF` state is synthesized as empty.
- Slot 25 is rejected before mutation unless its compatibility handoff equals slot 23 Lao Wang `goalAwarePath` and both are false. Slot 26 uses the existing model route that checks RetailInvestor3, Lao Wang wrapper, and `localBotStrategies[2]` bindings.
- `mvn -q -DskipTests compile` passed after correcting the `BeliefRuntimeMode` package reference. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run.
- Residual: slot 25 can refresh cadence/tactical cooldown ownership before slot 35 and other later owners restore. Malformed input, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified; `GameSessionRuntime.java` is untracked, so complete baseline-diff attribution is unavailable.
- Candidate remains quarantined and is destroyed on every outcome. Historical source trust, complete shared-cut consistency, formal storage, publication, and playable continuation remain open.
