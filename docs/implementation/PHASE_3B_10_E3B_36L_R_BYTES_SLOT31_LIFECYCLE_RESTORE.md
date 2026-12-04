# Phase 3B.10 E3B.36L-R — Slot 31 Lifecycle Admission and Bytes Restore

## Status

`DONE_WITH_RESIDUAL_RISK` under the adopted-with-gates [Slot 31 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-slot-31-kevin-misread-restore-lifecycle-admission). Production compile passed and independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3. No tests were added or run per user direction. This Phase resolves only slot-31 lifecycle admission and private diagnostic restore/readback; it does not authorize candidate execution, persistence, publication, or playable continuation.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-SLOT31-LIFECYCLE-RESTORE-1`

Resolve the slot-31 lifecycle conflict by sharing only the owner's domain validator while keeping capture-specific and restore-specific lifecycle admission separate. Preserve existing source-bound authority and add slot-31 restore/readback to the isolated bytes candidate.

## In Scope

- Extract the existing Kevin misread owner/domain checks into one private model validator.
- Keep a capture-specific admission for the existing trusted-root capture route and both existing capture checks.
- Add a restore-specific admission for the detached `RESTORING` candidate.
- Decode and restore slot 31 from the same canonical revision-3 bytes cut, after its required prior owner readbacks.
- Reuse the existing owner codec, source-bound restore permit, model restore seam, and exact raw-state readback.
- Preserve `NOT_YET_INITIALIZED` as null; preserve and rebind initialized raw accumulator state to target generation N+1.

## Out of Scope

- Slot 35 BotStrategy and any later owner.
- Changes to the active-root capture gate, source capture authority, public permit/API signatures, codec, envelope, manifest, lock order, or gameplay values.
- Storage, save/load, candidate seal/release, ticking, callbacks, execution, publication, UI, or playability.
- Any slot-31 behavior normalization or fabricated capture permit/source frame.

## Architecture Decision Reference

- [E3B.36L-R Slot 31 Kevin Misread Restore Lifecycle Admission](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-slot-31-kevin-misread-restore-lifecycle-admission), status `ADOPTED_WITH_GATES`.
- Existing slot-31 owner DTO, codec, source-bound restore permit, and Career exact-continuation restore chain.

## Dependencies

- Same canonical revision-3 37-owner cut, with successful bytes readbacks through slot 30.
- Slot 31 may be issued only after slots 27, 29, 28, and 30, NamedAgent slot 23, participant accounts slot 5, and OrderBook slot 6 have completed their required readbacks.
- Existing trusted-root capture admission, owner snapshot/codec, exact source-bound restore permit, target Career identity, and target generation N+1.
- Existing AFTER_MARKET / 1200-tick boundary, disabled Event/News state, fixed roster, and Kevin participant/coordinator/strategy/NamedAgent bindings.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`: private shared owner validator; distinct capture and restore lifecycle admission; existing source-bound restore method continues to use its exact permit.
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: slot-31 decoded-cut field/validation, private one-use bytes child, prerequisite ordering, readback, and cleanup.
- Existing slot-31 owner snapshot and codec: reuse unchanged.
- No public contract, codec/envelope revision, manifest, source-bound permit signature, or storage-capability change.

## Acceptance Criteria

1. Extract the existing Kevin misread domain/owner checks into one private validator without changing their semantics.
2. Keep a capture-specific admission that retains the active trusted-root readiness gate, root permit, quiescence/history/close checks, and both existing capture stamp checks. Both capture checks must continue to use this capture-specific route.
3. Add a separate restore-specific admission under `simulationLifecycleLock`. It must require `ensureRestoringSession`, `assertRestoreMutationAllowed`, Career information restrictions, and the model's actual `isRestoreCandidate()` result, then obtain the target day stamp and run the shared owner validator.
4. Do not substitute a caller-supplied boolean, root-owned marker, synthetic capture permit, or weakened `NEW_CAREER` gate for restore admission.
5. Keep Event/News-disabled state, no in-flight inference or temporary mode, fixed 15-retail roster, Kevin participant/coordinator/strategy/NamedAgent bindings, initialization mode, stable identity, duplicate-slot checks, and existing owner boundaries equivalent in capture and restore validation.
6. Preserve the existing exact source-bound restore permit and source/candidate/thread/target checks. Do not manufacture a source frame or route bytes through source-bound authority.
7. Decode slot 31 only from the same canonical revision-3 envelope. Validate owner identity, complete capture stamp, source generation, AFTER_MARKET / 1200-tick boundary, disabled Event/News state, roster, and bindings before restore.
8. Restore slot 31 only after slots 27, 29, 28, 30, 23, 5, and 6 have completed required readbacks. Bind the private one-use bytes child to the exact DTO, cut, candidate, thread, Career identity, and target generation N+1. Reject generation overflow or any mismatch.
9. Reuse the existing model restore seam and require exact raw-state readback before consuming the bytes child or recording target readback. Preserve `NOT_YET_INITIALIZED` as null. For initialized state, preserve raw points, watermarks, evaluation, and generation rebinding without normalization or recomputation.
10. Treat encoded `TRUSTED_FACTORY` as a DTO assertion only; do not claim historical source trust or full-cut proof.
11. Revoke slot-31 child/authority on every outcome. Preserve existing failure propagation and candidate cleanup; the isolated candidate must never escape.
12. Keep slot 35 and later owners out of scope. Do not tick, execute, publish, store, seal, or claim playable continuation.

## Test Strategy

Per current user direction, add or run no tests. Run only one `mvn -q -DskipTests compile` in `StockMainAction/` and request one independent narrow review of capture-gate preservation, restore-specific admission, source-bound permit behavior, prerequisite ordering, raw-state/null/generation readback, and cleanup.

Compile is not lifecycle or readback proof. The narrow review must inspect the distinct admission paths and exact restore/readback code; dynamic lifecycle, mismatch, and failure behavior remains unverified under this test restriction.

## Acceptance Criteria Results

1. **PASS:** one private owner/domain validator is shared; capture and restore lifecycle admission remain separate.
2. **PASS:** capture retains its active trusted-root gate, quiescence/history/close checks and both stamp checks.
3. **PASS:** restore requires `RESTORING`, restore mutation admission, Career information restriction, and the actual restore-candidate state under the lifecycle lock.
4. **PASS:** no caller boolean, root-owned marker, or synthetic capture permit is used to admit restore.
5. **PASS:** shared Event/News, in-flight inference, roster, Kevin identity, and participant/coordinator/strategy bindings remain checked.
6. **PASS:** source-bound restore permit checks and public signature remain unchanged; bytes uses a separate private authority.
7. **PASS:** slot 31 is validated against the same canonical cut, complete capture stamp, fixed AFTER_MARKET/1200-tick boundary, and owner bindings.
8. **PASS:** the bytes child follows required prior owner readbacks and binds exact snapshot/cut/candidate/thread/N+1 generation with overflow rejection.
9. **PASS:** existing raw restore/readback preserves null lazy state and initialized values while rebinding generation.
10. **PASS:** encoded `TRUSTED_FACTORY` remains a DTO assertion only.
11. **PASS (static):** authority/child revocation and candidate disposal remain in the unconditional cleanup path; failure interleavings are unverified.
12. **PASS:** slot 35 and later owners are excluded; candidate execution, storage, publication, and playability remain disabled.

## Implementation Evidence

- `mvn -q -DskipTests compile` exited 0.
- Independent narrow review: `PASS_WITH_RESIDUAL`, no P0–P3 and no blocking findings.
- Review confirmed both capture stamp checks still use capture-specific admission, detached restore uses only restore-specific admission, source-bound gates remain, and slot 31's raw/null readback precedes bytes authority consumption.
- No tests were added or run. Runtime lifecycle, malformed/mismatched inputs, generation overflow execution, wrong-thread use, cleanup failure, and lock interleavings remain dynamically unverified.

## Expected Evidence

- One production compile exits 0.
- Independent narrow review result with findings and residuals; no unresolved P0/P1.
- Source evidence shows both capture checks still use capture-specific admission, detached restore uses only restore-specific admission, and exact slot-31 prerequisites/readback precede child consumption.
- Explicit residual record for unexecuted lifecycle, mismatch, cleanup, and lock-interleaving behavior.

## Stop Conditions

Stop the affected implementation and report the blocker if:

- Either existing capture gate or either capture stamp check would be weakened, bypassed, or routed through restore admission.
- Restore admission cannot positively establish `RESTORING`, `assertRestoreMutationAllowed`, Career restrictions, and `isRestoreCandidate()` without caller-provided authority.
- The exact source-bound permit would need to be weakened, recreated from bytes, or changed publicly.
- Any required owner readback is missing, ordered differently, or does not bind to the same cut/target before slot 31 is issued.
- Slot-31 raw initialized/null state, generation rebinding, or exact readback cannot be preserved.
- Implementation requires changing the codec, manifest, public API, lock order, or gameplay rules; reopen the ADR first.
- Compile fails or the independent review identifies an unresolved P0/P1.
- The only evidence offered for lifecycle or raw-state readback is compile success.

## Risks and Residuals

- The current source-bound restore path has mutually exclusive lifecycle requirements (`RESTORING` followed by a root-owned `NEW_CAREER` check). The Phase must resolve this by separating admission, not by weakening capture authorization.
- Shared validator extraction can accidentally broaden capture or restore eligibility if lifecycle checks are folded together.
- Candidate state may be partially mutated before a later readback failure; cleanup contains the failure but does not provide transactional rollback.
- The source/runtime files are untracked or contain substantial pre-existing workspace changes, so full baseline diff attribution is unavailable.
- Dynamic valid/invalid lifecycle paths, malformed bytes, permit/thread misuse, raw-state mismatch, cleanup failure, and lock interleavings remain unverified because tests are not authorized.
- Slot 35, complete shared-cut/source proof, terminal continuation, durability, formal Career storage, publication, and playable continuation remain open. `CareerStorageCapability` stays `UNSUPPORTED`.

## Rollback

Rollback this Phase as a unit: remove the restore-specific lifecycle admission and slot-31 bytes decode/authority/readback, returning to the known source-bound lifecycle conflict and bytes path ending at slot 30. Preserve the original active-root capture gate, both capture checks, source-bound permit structure, owner codec, prior bytes scopes, and candidate cleanup.

## Open Questions

None within the adopted ADR. Dynamic lifecycle and readback behavior remain explicit residuals under the no-tests constraint.

## Implementer Boundary

Only modify the slot-31 shared validator/admission split in `StockMarketModel.java` and private slot-31 bytes restore/readback in `GameSessionRuntime.java`. Do not weaken capture admission, change public/source-bound permit contracts, modify the codec/manifest, or extend to slot 35. No Project Worker exists, so the Main Agent implements; request one independent Reviewer.
