# Phase 3B.10 E3B.36L-R — Bytes Quote and Analytics Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [bytes quote and analytics ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-quote-and-analytics-owners). It does not enable full Career restoration, storage, publication, or playability.

## Implementation Result

- The immutable bytes cut now decodes slot 14 analytics and slot 15 quote from the exact revision-3 envelope and validates both identities/stamps against the shared capture cut.
- The private diagnostic authority permits identity/day first, the quote/analytics pair second, and RNG only after both quote/analytics readback. It reuses the existing public pair permit and model restore method; the source-bound active-root and snapshot checks remain in place.
- The candidate stays `RESTORING`; terminal state is decoded only. Success and failure revoke authorities and close/destroy the target; no storage or publish path was added.
- `mvn -q -DskipTests compile` passed. Independent narrow source review and docs-only re-review: `PASS_WITH_RESIDUAL`, no unresolved P0–P2. The stale Phase-status P2 is closed.
- No tests were added or run. Populated byte restore, wrong-thread/target use, cleanup failure, and lock interleavings remain dynamically unverified.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-QUOTE-ANALYTICS-RESTORE-1`

Extend the revision-3 bytes-only diagnostic restore to restore slot 14 model analytics and slot 15 stock quote as one paired owner scope. Order is identity/day → quote and analytics → RNG. The target stays `RESTORING` and is destroyed on every outcome.

## In Scope

- Read the slot-14 and slot-15 DTOs from the immutable canonical decoded cut and cross-check identity/stamps with each other and the envelope/shared cut.
- Extend the private bytes target and authority with a one-use paired quote/analytics scope.
- Reuse the existing `CareerQuoteAnalyticsRestorePermit` and `StockMarketModel.restoreCareerQuoteAndAnalytics(...)` public method signature, joint mutation and raw-state readback.
- Keep full 37-slot and terminal-section decode/canonical re-encode and complete envelope byte equality before target creation.
- Require the quote/analytics pair readback to complete before RNG restoration.
- Revoke all child/root/bootstrap authority and destroy the target on success, exception, or cleanup failure.

## Out of Scope

- Any other owner restoration or full cross-owner reconciliation.
- Installing Collapse outcome or model/account ended latches.
- Candidate sealing, return, execution, publication, scheduler, or any external handle.
- Career storage, save/load, disk I/O, schema or owner payload revision changes, and UI.
- Any claim of full restore, exact continuation, or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Quote and Analytics Owners](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-quote-and-analytics-owners).
- [Bytes-decoded identity/day and RNG restore](PHASE_3B_10_E3B_36L_R_BYTES_TWO_OWNER_RESTORE.md).
- [Root-owned terminal section](PHASE_3B_10_E3B_36L_R_TERMINAL_SECTION.md).

## Dependencies

- Revision-3 Career envelope, fixed 37-slot manifest, slot-36 revision 2, and terminal-section validation.
- Existing bytes target identity/day and RNG restore plus immediate destruction.
- Existing source-bound quote/analytics joint restore contract and model raw-state readback.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: decoded cut access, private target/authority, paired permit delegation, restore order, readback, cleanup.
- `StockMarketModel.java`: reuse existing paired restore method without signature or contract changes.
- Quote/analytics owner DTOs/codecs: decode only; no schema change.
- This Phase, E3B parent Phase, owner inventory, `gaps.md`, and E1–E4 index.

## Acceptance Criteria

1. Only revision-3 bytes are accepted. All 37 slots and terminal section are decoded and validated, canonical re-encoded, and compared byte-for-byte before target creation. Revision 2 is rejected without migration.
2. Decoded bytes remain value assertions and do not establish historical `TRUSTED_FACTORY` origin, terminal truth, or restore eligibility.
3. Only after identity/day readback may the bytes authority issue one paired scope for slot 14 analytics and slot 15 quote. The scope binds the exact cut, CareerId, source/target generations, stamp, target model, and issuing thread. Replay, wrong target/thread, or mismatch fails closed.
4. The pair matches the envelope/shared cut and existing pair validation. The existing model restore runs once and reads back both owners completely; only then may RNG restore proceed.
5. Existing source-bound active-root, source-snapshot, generation, thread, target, and readback checks remain intact. No fake source frame or source-bound permit is created from bytes. Public permit class and model method signatures remain unchanged.
6. The terminal section is decoded and structurally validated only. No Collapse outcome or ended latch is installed. The candidate remains `RESTORING` and starts no tick, matching, scheduler, or callback.
7. Every success and failure path revokes all authorities and destroys the target. Cleanup failure cannot be reported as success. No candidate, handle, storage, or publish capability is returned.
8. No other owner, storage, or publication path is enabled; documentation makes no full restore, save/load, exact-continuation, or playability claim.

## Test Strategy and Expected Evidence

- Run one `mvn -q -DskipTests compile` and obtain an independent narrow source review.
- Do not add or run broad tests under the current user direction.
- Record non-empty payload execution, failure injection, wrong-thread/target use, cleanup failure, and lock interleavings as unverified.

## Risks

- Treating a `TRUSTED_FACTORY` byte value as source proof crosses the trust boundary.
- Partial authority or split pair restore can break joint atomicity.
- An escaped partial target can expose inconsistent state.
- Terminal bytes are not installed; full E4.12 persistence and latch restoration remain a hard publish gate.

## Rollback

Remove the bytes quote/analytics read, paired child scope, and restore step; return to identity/day plus RNG followed by target destruction. Preserve revision-3 envelope and terminal section, the source-bound path, and `CareerStorageCapability.UNSUPPORTED`.

## Open Questions

No gameplay or architecture question remains. If public APIs, owner schemas, source-bound checks, lock order, or candidate containment must change, stop and reopen the decision rather than widening this Phase.

## Implementer Boundary

Only extend the existing bytes decoded cut, private target/authority, and paired quote/analytics restore. Do not add a public entry point or a second candidate lifecycle.
