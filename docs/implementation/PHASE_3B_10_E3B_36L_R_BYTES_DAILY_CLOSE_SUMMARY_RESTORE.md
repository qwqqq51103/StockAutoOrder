# Phase 3B.10 E3B.36L-R bytes slot-17 daily-close-summary restore

**Phase ID:** `E3B.36L-R.BYTES-DAILY-CLOSE-SUMMARY-RESTORE-1`  
**Status:** `DONE_WITH_RESIDUAL_RISK`

## Goal

Restore slot 17 daily-close-summary history from the same canonical revision-3 bytes cut into the isolated source-free diagnostic target. Source data stays at generation N; the detached target owner is rebased to N+1.

## In Scope

- Extend only `GameSessionRuntime` bytes cut, target readback, private authority/permit issuance and consumption, and coordinator ordering.
- Decode slot 17 `CAREER_DAILY_CLOSE_SUMMARY/PRIMARY#HISTORY` from the same canonical cut.
- Require slot-16 IdentityDay restore and exact readback before slot-17 permit issuance.
- Reuse the existing owner codec, identity/coverage validator, generation rebase helper, and `restoreDetachedSnapshot` seam.
- Record successful slot-17 readback only after the target owner snapshot and aggregate owner identity both match.
- Keep the source-bound slot-17 permit branch unchanged.

## Out of Scope

- Other missing owners, AC6 or all-owner completion, terminal/account/model latches, terminal bytes restore, Career storage, save/load, publication, UI, scheduler, tick, or gameplay changes.
- Changes to the owner, owner codec, validator, rebase helper, envelope/manifest, public model API, or source-bound restore semantics.
- Treating bytes as source-authentic or using slot-17 success to claim continuation completeness.
- Adding or running tests.

## Architecture Decision Reference

- [E3B slot-17 bytes diagnostic ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-daily-close-summary-owner-slot-17), `ADOPTED_WITH_GATES`.
- [Existing bytes-only diagnostic entry](PHASE_3B_10_E3B_36L_R_BYTES_DIAGNOSTIC_ENTRY.md).

## Dependencies

- The same canonical revision-3 cut decodes all owner slots and supplies slot 17 typed payload.
- Slot 16 IdentityDay bytes restore and readback complete before slot 17.
- Existing `CareerDailyCloseSummaryHistoryOwner`, binary codec, identity validator, rebase helper, and detached owner restore seam remain unchanged.

## Affected Modules / Files / Contracts

- **Implementation:** `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java` only.
- **Progress:** this Phase, `docs/architecture/adr-career-exact-continuation-e3b.md`, `docs/architecture/gaps.md`, and `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`.
- No envelope/schema, owner, codec, public API, repository, or source-bound permit contract change.

## Acceptance Criteria

1. Decode slot 17 from the canonical bytes cut; validate owner identity, revision, CareerId, source generation, `COMPLETE` coverage, closed-day count, high-water, and close-summary identity against decoded IdentityDay and existing rules.
2. Keep the source snapshot at N. Use checked N+1 and the existing rebase helper; only coverage-start and entry before/after generations may change.
3. Preserve every other field exactly, including summary values and raw price bits, producer sequences, count, coverage, and high-water.
4. Accept strictly increasing producer sequences with legal gaps. Empty history uses the existing zero confirmed high-water; otherwise it equals the last confirmed row. `lastAssignedSequence` may be greater. Do not require contiguity or equate high-water with entry count.
5. Issue a one-use private bytes child only after slot-16 IdentityDay readback. Bind exact cut, source snapshot, rebased DTO, target model/candidate, new owner, issuing thread, CareerId, and N→N+1 generations. Keep the source-bound child path unchanged.
6. Reuse the owner seam. Mark readback complete only after the child is consumed and the actual target owner's full snapshot equals the rebased DTO, with the same owner instance installed in the root aggregate.
7. On any validation, permit, restore, readback, or cleanup failure, revoke authority and discard the candidate. Do not let partial state escape. Do not fabricate `sourceStamp` or mark all-owner/AC6 complete.
8. Production compile and independent narrow review pass. No tests or diagnostic invocation are run; dynamic restore, permit misuse, and cleanup behavior remain unverified.

## Test Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` once from `StockMainAction/`.
- Independent narrow review checks slot-16 prerequisite, exact cut/owner/generation bindings, sequence-gap semantics, actual target readback, aggregate identity, candidate discard, and unchanged source-bound behavior.
- Do not add/run tests or invoke the diagnostic entry.

## Risks

- The owner seam may mutate the isolated owner before a later permit/readback failure; the only rollback is discarding the private candidate.
- Incorrect sequence normalization or high-water assumptions would alter source semantics.
- Static review and compile do not prove malformed-input, wrong-thread, partial-mutation, cleanup, or lock-interleaving behavior.
- Slot 17 completion remains a partial bytes diagnostic. Other owners, AC6, terminal restore, strict durability, storage, and publication remain open.

## Rollback

Remove only slot-17 bytes decode, permit branch, target owner/readback state, and coordinator ordering from `GameSessionRuntime.java`. Preserve the existing source-bound restore path, owner/codec, envelope, and storage gate. No data migration is required.

## Open Questions / Stop Conditions

No gameplay values remain undecided. Stop if the existing validator/rebase or owner seam cannot preserve the adopted coverage and producer-sequence semantics; do not add fields, normalize sequence values, or relax source-bound gates.

## Implementer Boundary

Modify only private slot-17 bytes restoration in `GameSessionRuntime.java` and the listed progress documents. Do not touch other missing owners, AC6/all-owner, terminal, storage, publication, or UI.

## Outcome / Evidence

- Slot 17 now decodes from the same canonical revision-3 cut after transaction-history readback and before Retail Strategy Config. The existing identity/coverage validator and binary round-trip check run before the existing detached owner restore seam.
- The bytes child binds the exact source and rebased snapshots, candidate target, new owner, issuing thread and Career identity/generations. The target readback gate requires the restored full snapshot and the same owner instance installed in the isolated aggregate. The source-bound permit branch remains separate.
- `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings.
- No tests or diagnostic invocation were run. Malformed input, permit misuse, partial mutation and cleanup behavior remain dynamically unverified; `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable.
- This completes only slot-17 bytes diagnostic restoration. It does not prove source authenticity, all-owner completion, AC6, terminal bytes restoration, Career storage, publication or playable continuation.
