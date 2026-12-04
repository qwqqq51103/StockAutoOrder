# Phase 3B.10 E3B.36L-R — Detached Terminal-State Restore

## Status

`DONE_WITH_RESIDUAL_RISK`, under the adopted E3B.36L-R Detached Terminal-State Restore ADR addendum.

This Phase installs and reads back the revision-3 terminal section only in the source-bound `CareerRestoreTarget`. AC4/AC6 remain required runtime preconditions; this Phase does not declare or change their parent completion status. Career storage, candidate return, publication, and playable continuation remain unavailable.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.TERMINAL-RESTORE-1`

After all existing owner readbacks, root restore scopes, and shared-cut checks pass, install the same source-bound envelope's `OPEN` or `COLLAPSED` terminal section before the existing diagnostic seal, then read back the complete target terminal state.

The source outcome generation N remains provenance. The target `CareerCollapseOutcome` is a separate value at generation N+1.

## In Scope

- In `GameSessionRuntime.createCareerRestoreTarget()`, restore terminal state after `reconcileCareerDetachedJournalSharedCut(...)` and before `closeRestoreAuthorityAfterRebuild()`.
- Add a private one-use terminal child authority limited to the source-bound revision-3 terminal section and its exact isolated target.
- `OPEN`: require no target outcome and both target model/account ended latches false, then record explicit terminal readback evidence.
- `COLLAPSED`: reconcile the source outcome with the target's restored close state; set account-ended then model-ended latches; after both succeed, store an N+1 `CareerCollapseOutcome` in the private target and read back all terminal values.
- Make the existing diagnostic seal require terminal readback evidence without changing the fixed 29 owner readbacks or owner manifest.
- On any error, discard the whole target. Never attempt to reverse an irreversible account latch.

## Out of Scope

- Declaring or changing parent AC4/AC6 completion.
- Establishing terminal source authority from the bytes-only diagnostic.
- Changing E4.12 Collapse threshold, result meaning, close flow, or emitting another Collapse event.
- Career storage, save/load, repository, filesystem, publish, candidate return, quarantine release, scheduler, tick, transaction, callback, or UI.
- Changing the 37-owner manifest, owner codecs/revisions, outer envelope schema, or V1/V2 behavior.
- Adding or running tests.

## Architecture Decision Reference

- [E3B ADR](../architecture/adr-career-exact-continuation-e3b.md), addendum **E3B.36L-R Detached Terminal-State Restore**, `ADOPTED_WITH_GATES`.
- [E3B.36L-R Diagnostic Seal Phase](PHASE_3B_10_E3B_36L_R_DIAGNOSTIC_SEAL.md).
- [E4.12 Career Collapse Lifecycle Phase](PHASE_3B_10_E4_12_CAREER_COLLAPSE_LIFECYCLE.md).

## Dependencies

- Source is a trusted, source-bound `CareerRawContinuationCandidateFrame`; use its terminal section and exact revision-3 envelope round-trip.
- The restore target stays `RESTORING`, isolated, and on the issuing thread; target generation is `Math.addExact(sourceGeneration, 1)`.
- Before terminal installation, all existing gates must pass:
  - the 29 fixed owner target readbacks;
  - root owner aggregate completeness;
  - all root restore scopes issued and consumed;
  - exact envelope readback against the same source stamp;
  - `journalSharedCutGatePassed()`.
- Any failed precondition discards the candidate. Do not relax a gate or promote required `UNKNOWN`/incomplete links.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
  - `CareerRestoreTarget`: store target terminal outcome and explicit terminal-readback state; clear the outcome on close.
  - `CareerDetachedRestorePermit`: issue a one-use child bound to source section/cut, target, thread, CareerId, and N→N+1 only after all existing owners, scopes, and shared-cut gates pass.
  - `createCareerRestoreTarget(...)`: call terminal restore after `reconcileCareerDetachedJournalSharedCut(...)` and before `closeRestoreAuthorityAfterRebuild()`.
  - `closeRestoreAuthorityAfterRebuild()`: require terminal readback before revoking authority and setting `SEALED_DIAGNOSTIC`.
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - Add fixed-purpose, restore-only terminal latch installation and target-readback seam.
  - Validate `RESTORING`, restore mutation admission, Career restriction, target identity, and terminal child. Do not reuse the active-root `CareerRootPermit` or `latchCareerGameplayEndedFromRoot(...)`.
  - Under the model lifecycle lock, set account-ended before model-ended and read back both actual values.
- `StockMainAction/src/main/java/StockMainAction/model/user/CareerAccountMutationGate.java`
  - Use the existing irreversible latch/readback only through the model-owned restore seam; add no general-purpose account mutation API.
- Reuse `CareerCollapseOutcome`, `CareerTypedEnvelope.TerminalSection`, the revision-3 codec, close-summary owner, and OrderBook restore contracts without schema/revision changes.

## Acceptance Criteria

1. The terminal section comes from the source-bound revision-3 envelope and matches the exact envelope round-trip, CareerId, source generation N, and capture stamp. A bytes-only `TRUSTED_FACTORY` assertion is not source authority.
2. Install terminal state only after all listed owner readbacks, root scopes, root aggregate, exact envelope readback, and shared-cut gate pass. AC4/AC6 remain runtime prerequisites; this Phase does not declare them globally complete.
3. `OPEN` requires absent source outcome and source latches verified false by trusted capture. Target outcome must be absent and both target latches must read false. Record evidence only after exact target readback.
4. `COLLAPSED` requires a complete source `COLLAPSED` outcome matching CareerId, source generation N, day, and simulation tick. Reject `NOT_ELIGIBLE`, missing, contradictory, or unsupported states.
5. Before handling `COLLAPSED`, the target must be at the same `AFTER_MARKET` day with a matching close summary, no working orders or unresolved close state, and no pacing/resume intent that would restart scheduling.
6. `COLLAPSED` uses a distinct one-use terminal child bound to the exact source section/cut, candidate/model, thread, CareerId, and source N→target N+1. The model restore seam must:
   1. set the account-ended latch;
   2. set the model-ended latch;
   3. only after both succeed, store a new private-target `CareerCollapseOutcome`, rebasing only generation to N+1;
   4. preserve CareerId, day, simulation tick, status, and raw `portfolioValue` bits.
7. Read back the actual target root outcome, model latch, account latch, and required close/pacing state. Record terminal evidence exactly once and only after every check succeeds.
8. Terminal evidence is separate from and does not count toward the original 29 owner readbacks. The existing seal must independently require terminal evidence; consuming a permit or leaving terminal state unprocessed is not readback.
9. If any step fails after the account latch is set, discard the whole isolated target. Do not try to reverse the latch or modify the active source.
10. Success remains `SEALED_DIAGNOSTIC`; the candidate remains private and disposable. Add no storage, publication, scheduler, tick, transaction, callback, or query route.

## Test Strategy / Expected Evidence

Per current user direction, add or run no tests. Run one production `mvn -q -DskipTests compile` and one independent narrow review covering ordering, N/N+1 generation separation, OPEN/COLLAPSED predicates, one-use binding, account→model→target installation order, exact readback, all-or-discard cleanup, and the seal precondition.

Actual OPEN/COLLAPSED runtime round-trips, fault injection, and lock interleavings remain unverified; compile and review do not prove those dynamic behaviors.

## Expected Evidence

- Production compile exit code.
- Independent narrow review with no unresolved P0/P1.
- Source references for the call order, child issue/consume/revoke, model restore seam, target readback, and seal precondition.
- Explicit record that AC4/AC6 remain enforced by existing gates; this Phase does not declare global closure.
- No claim that Career storage, save/load, publication, or playable continuation is enabled.

## Risks / Residuals

- The account-ended latch is irreversible; any later failure can only discard the candidate.
- Under the user's no-test direction, OPEN/COLLAPSED round-trip, failure injection, wrong-thread, permit replay, and lock interleavings remain unverified.
- Any required unknown parent AC4/AC6 link keeps the candidate closed; this Phase does not make it pass.
- Even a successful diagnostic seal leaves `CareerStorageCapability` as `UNSUPPORTED` and no production caller for continuation.

## Rollback

Remove only the terminal child, restore-only model seam, target terminal outcome/readback evidence, pre-seal restore call, and seal precondition. Preserve revision-3 terminal section capture/reader/codec. Dispose any candidate through the existing close/discard path. Do not revert E4.12 live Collapse behavior or alter source terminal bytes.

## Open Questions / Stop Conditions

No gameplay parameter or generation decision remains open; the ADR preserves source outcome generation N and rebases only target outcome generation to N+1.

Stop and discard the candidate if the source section, capture stamp, target close summary, either latch, working-order state, pacing intent, or terminal child does not match. If AC4/AC6 fails, do not skip, relax, or declare it complete.

## Implementer Boundary

Implement only the source-bound terminal restore, private one-use child, model/account latch seam, target outcome/readback, and pre-seal gate in this Phase. Do not change owner restore or AC4/AC6 reconciliation rules, terminal envelope/codec, E4.12 gameplay semantics, storage, publish, target execution, UI, or tests.

## Implementation Evidence

- `GameSessionRuntime.createCareerRestoreTarget(...)` now restores the terminal section after the owner and shared-cut gates and before diagnostic sealing. The private child is bound to the trusted Career lineage, source section/cut, target, thread, and N→N+1 generation; the seal separately requires terminal readback evidence.
- `StockMarketModel` installs only into an isolated `RESTORING` Career candidate. `OPEN` reads back both ended latches as false. `COLLAPSED` requires the matching AFTER_MARKET close, confirmed daily summary, no working orders/reservations, and no running/resume pacing intent; it sets account latch, model latch, then a distinct N+1 target outcome preserving the source `portfolioValue` raw bits.
- Final production `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. No tests were added or run.
- Actual OPEN/COLLAPSED runtime round-trips, fault injection, permit replay/wrong-thread use, and lock interleavings remain unverified. Existing AC4/AC6 gates remain required and may still fail closed. The target remains private/disposable; Career storage is `UNSUPPORTED`, with no save/load, candidate return, publication, or playable continuation.
- Key locations: `GameSessionRuntime.java` terminal restore/seal at lines 6256–6301 and 6378; terminal child at 6492–6543; root issue/consume at 9149–9224; factory ordering at 12797. `StockMarketModel.java` restore/readback seam at 5365–5447.
