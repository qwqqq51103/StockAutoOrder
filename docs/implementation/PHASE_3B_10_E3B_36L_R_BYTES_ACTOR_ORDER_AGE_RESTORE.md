# Phase 3B.10 E3B.36L-R — Bytes Diagnostic Actor Order-Age Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [Actor Order-Age Bytes ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-actor-order-age-owner-slot-18). It adds only private diagnostic restore/readback and does not enable Career continuation or playability.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-ACTOR-ORDER-AGE-RESTORE-1`

Restore and read back fixed manifest slot 18 (`CAREER_ACTOR_ORDER_AGE/PRIMARY#OWNER`) in the existing source-free bytes diagnostic after slots 19 → 20 → 21 succeed. Keep the candidate isolated and destroy it on every outcome.

## In Scope

- Decode slot 18 from the same canonical revision-3 envelope and validate its exact revision-1 owner metadata, capture stamp, 17-slot roster, and clock bindings.
- Add one private bytes authority child and target readback, requiring the prior slots 19 → 20 → 21 readbacks.
- Reuse `StockMarketModel.restoreCareerActorOrderAgeOwner`, its existing codec round-trip, clock conversion, and per-tracker readback without changing its API.
- Preserve the accepted order-ID-to-timestamp mapping semantics.

## Out of Scope

- Adding order-generation identity, filtering ages by empty OrderBook/LIMIT history, or changing the owner DTO, codec, manifest, wire, or source-bound restore.
- Changing the 17 actor roster or clock bindings: Main Force and 15 Retail trackers use the candidate model clock; Player uses `SYSTEM_UTC`.
- Adjusting time for offline duration or claiming cross-process wall-clock continuity beyond the fields in the DTO.
- Any remaining owner, terminal latch, candidate seal, decision execution, tick, matching, publication, formal save/load, or Career playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Diagnostic Actor Order-Age Owner (Slot 18)](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-actor-order-age-owner-slot-18), adopted 2026-12-02.
- [Slots 19–21 decision-owner ADR](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-npc-decision-owners-slots-19-21).
- Existing E3B.13 actor order-age owner decision and source-bound restore seam.

## Dependencies

- Same canonical revision-3 bytes cut with existing readbacks through slot 36 and slots 19 → 20 → 21.
- Existing source-bound direct permit prerequisites: identity/day, quote/analytics, and OrderBook.
- Existing `CareerActorOrderAgeOwnerSnapshot` revision-1 DTO, fixed roster, candidate `CareerLogicalClock`, and model-level restore/readback.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: slot-18 bytes validation, private permit, target readback, and ordered coordinator call.
- `StockMarketModel.restoreCareerActorOrderAgeOwner` and its owner codec remain unchanged.
- No change to public permits, typed envelope, 37-slot manifest, owner revision, or order-age mapping semantics.

## Acceptance Criteria

1. Decode slot 18 from the same canonical revision-3 cut and validate owner kind/stable ID/revision/capability, Career ID, source generation N, origin assertion, day/phase/ticks/epoch/simulation tick/symbol, fixed 17 actor slots, and each slot's clock binding.
2. Do not treat the encoded `TRUSTED_FACTORY` value as source trust. Preserve `UNKNOWN_UNPROVEN` production continuity and `INCOMPLETE` history coverage.
3. Issue a private one-use bytes child only after identity/day, quote/analytics, and OrderBook are read back and slots 19 → 20 → 21 have all completed model readback. Bind the child to the same decoded snapshot, candidate, thread, and target generation N+1.
4. Restore slot 18 after slot 19 so the Main Force age map cleared by slot 19 is restored from the accepted slot-18 DTO. Do not claim that other source-factory intermediates were restored.
5. Reuse the existing model codec and exact readback for all 17 trackers. The model-clock timestamp is read once for Main Force and 15 Retail trackers; the player `SYSTEM_UTC` timestamp is read once for its tracker. Keep the existing fail-closed future-time, overflow, and lossy-saturation guards.
6. Preserve each actor's current order-ID-to-timestamp map. Do not filter by current book state, infer order generations, merge IDs across actors, or use LIMIT history to rewrite the maps.
7. Any malformed DTO, cut/stamp/roster/clock/permit mismatch, or model readback failure fails closed. Revoke all authorities and destroy the private candidate on success or failure; do not claim per-tracker rollback.
8. Do not execute, tick, match, callback, publish, store, seal, or expose the candidate; do not claim trusted source, complete continuation, or playability.

## Test Strategy

Per current user direction, add or run no tests. Run only `mvn -q -DskipTests compile` in `StockMainAction/` and request one independent narrow review of slot-18 DTO checks, 19→20→21→18 ordering, preserved source permit guards, roster/clock behavior, ID mapping, and candidate cleanup.

## Expected Evidence

- Production compile exits 0.
- Independent narrow review result with P0–P3 findings or `PASS_WITH_RESIDUAL` and specific residuals.
- Runtime/model source references and documentation closeout; no baseline-diff claim for the untracked runtime source.

## Risks and Residuals

- The accepted tracker semantics key timestamps by order ID; ID reuse remains ambiguous by design and is not upgraded by this Phase.
- The DTO carries creation times but no source wall-clock capture time. The existing player `SYSTEM_UTC` restore does not prove that age excludes time offline or that system clocks remained continuous; a future timestamp, overflow, or non-reversible age still rejects.
- Malformed DTOs, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified under the compile-only scope.
- The remaining owners and shared-cut/source proof are incomplete; this private diagnostic candidate remains unusable.

## Implementation Closeout

- **Acceptance:** AC1–AC8 are implemented. Slot 18 is decoded and checked against its fixed 17-slot roster and two clock bindings, then restored/read back after slots 19 → 20 → 21. The source-bound permit guards and accepted order-ID semantics remain in place.
- **Evidence:** `mvn -q -DskipTests compile` exited 0. No tests were added or run. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings.
- **Residual boundary:** Order-ID reuse remains ambiguous by the accepted contract; PLAYER wall-clock/offline-time behavior is not proven across processes. Malformed input, permit/thread misuse, cleanup, and lock interleavings remain dynamically unverified. The runtime file was already untracked, so full baseline-diff attribution is unavailable.
- **Playable status:** The candidate is destroyed on success or failure. Other owners, shared-cut/source proof, storage and publication remain incomplete; `CareerStorageCapability` stays `UNSUPPORTED`.

## Rollback

Remove only the slot-18 bytes decode/restore coordinator call, its private authority/readback state, and slot-18 cut validation. Return to candidate destruction after slots 19 → 20 → 21. Preserve source-bound permits, existing model restore/API, owner codec, and prior bytes restore scopes.

## Open Questions

None. The existing order-ID semantics and actor clock bindings were already adopted; this Phase introduces no gameplay parameter.

## Implementer Boundary

Only implement private slot-18 bytes diagnostic restore/readback in `GameSessionRuntime.java`. Do not modify the model restore method, owner snapshot/codec, source-bound path, or other owner scopes. No tests.
