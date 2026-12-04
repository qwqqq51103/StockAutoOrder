# Phase 3B.10 E3B.36L-R — Bytes-Decoded Two-Owner Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. The architecture decision is adopted with gates. The private bytes-only two-owner restore is implemented; production compile passed and independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. No tests were added or run. This Phase does not make Career persistence available or restore a playable session.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-TWO-OWNER-RESTORE-1`  
**Goal:** Accept only Career envelope bytes, create an immutable decoded cut, restore identity/day and RNG into a private isolated `RESTORING` model, complete exact readback, and destroy the candidate immediately.

## In Scope

- Add a private bytes-only coordinator, immutable decoded cut, and one-use authority/scope adapters limited to identity/day and RNG.
- Defensively copy and decode the full revision-2 envelope with all 37 owner slots; require canonical per-owner payload readback and whole-envelope byte equality before target creation.
- Cross-check envelope/bootstrap metadata and identity/day shared-cut values. Check RNG only for CareerId, generation, day, phase, and logical tick that its DTO actually carries.
- Create the target from decoded seed and identity/day logical-clock epoch/zone; calculate target generation with `Math.addExact(sourceGeneration, 1)`.
- Reuse existing model identity/day and RNG restore methods, their typed child-permit consumption, and exact readback without weakening live-root checks.
- Revoke all authority and close the target on both success and failure; report cleanup failure as failure.
- Update the E3B ADR, this Phase, E1-E4 index, owner inventory, and `gaps.md`.

## Out of Scope

- Re-encoding or changing envelope revision 2, bootstrap metadata, the 37 owner slots, or slot 36 revision 2.
- Using a live root, raw frame, notebook, journal, caller-supplied model, clock, or callback.
- Restoring other owners, completing cross-owner reconciliation, sealing or returning any candidate or candidate handle.
- Tick, matching, orders, callbacks, scheduler, publication, public API, disk I/O, repository/slot, Career save/load, or strict durability.
- Quarantine release, trusted-lineage claims, full restore, exact continuation, or playability claims.
- Persisting E4.12 Collapse. Missing Collapse outcome and model/account latch values remain unknown and cannot imply an active Career.

## Architecture Decision Reference

- [E3B.36L-R Bytes-Decoded Isolated Identity/Day and RNG Restore](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-decoded-isolated-identityday-and-rng-restore), `ADOPTED_WITH_GATES`.
- Prerequisites: E3B.36L typed envelope, E3B.36L-R transaction identity evidence, and E3B.36L-R bytes-decoded bootstrap metadata.

## Dependencies

- Outer envelope revision 2, bootstrap metadata, fixed 37-slot typed manifest, and slot-36 revision-2 payload.
- Existing `CareerIdentityDayOwnerSnapshot`, `CareerRngOwnerSnapshot`, typed model restore methods, and owner readback.
- Private target construction in `StockMarketModel` and the current Career `RESTORING` lifecycle.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: bytes coordinator, immutable decoded cut, source-free authority, private two-owner target/scope adapters, and guaranteed target cleanup.
- `StockMarketModel.java`: create an isolated target and invoke the existing typed restores only through the new private scopes; preserve live-root guards.
- This Phase, E3B ADR, E1-E4 index, `career-continuation-owner-inventory.md`, and `gaps.md`.

## Acceptance Criteria

1. The coordinator accepts only `byte[]`; it checks the existing size cap, makes a defensive copy, rejects unsupported revision/invalid metadata, decodes all 37 typed slots, canonical re-encodes each slot and the complete envelope, and requires byte equality before creating a target.
2. The decoded cut is immutable values only. `TRUSTED_FACTORY` and EventFacts route values are used only for format/cross-field consistency and cannot establish trusted lineage, bootstrap coverage, research closure, EventFacts source closure, or non-Collapse status.
3. The target uses decoded seed and identity/day logical-clock epoch/zone, runs as an unpublished Career `RESTORING` model, and uses `Math.addExact` for N→N+1 generation. Invalid identity/day cut, missing required metadata, target mismatch, or overflow fails closed.
4. A one-use authority is bound to the exact decoded cut, CareerId, source/target generation, exact target model, `RESTORING` state, and issuing thread. It grants only the identity/day and RNG scopes, each consumed once against the exact snapshot and target.
5. Identity/day and all 69 RNG streams complete existing typed model readback. Do not add synthetic RNG `phaseEpoch` or symbol checks. Root pacing is retained only as data; no scheduler starts.
6. The bytes-only route has no reference to the active root, raw frame, notebook, or journal. Existing live-root current-slot/source-frame/generation/thread checks remain unchanged and no other owner permit is delegated.
7. No success or failure path returns the candidate or an accessible handle. All authorities are revoked and the target is closed; cleanup failure is surfaced and cannot be reported as success.
8. The Phase and gap records state that the two-owner diagnostic restore is not a complete Career candidate, persistence, exact continuation, or playable restart. Collapse state and un-restored owner/reference coverage remain unknown.
9. Run one production compile and obtain an independent narrow source review. Per user direction, add or run no tests; record non-empty restore, failure cleanup, permit/thread misuse, and lock interleavings as unverified.

## Test Strategy / Expected Evidence

- `mvn -q -DskipTests compile` in `StockMainAction/`.
- Narrow source review of bytes-only entry, canonical decoding, exact authority binding and consumption, two owner readback, unchanged live-root path, and cleanup on success/failure.
- No tests are added or run. Dynamic malformed/non-empty bytes, failure injection, thread/lock interleavings, and cleanup behavior remain unverified.

## Risks

- Treating bytes fields as source proof could elevate unverified data to a trusted Career.
- Omitting an owner from canonical decoding or reusing the raw-frame constructor could grant false bootstrap coverage.
- Escaping partial targets or authorities could bypass owner closure and quarantine.
- E4.12 Collapse outcome plus model/account ended latches are absent from this envelope. Any future publish must prove the source is non-terminal or add complete terminal-state persistence/restoration first.

## Rollback

Remove only the bytes coordinator, decoded cut, two-owner scopes/authority, and target construction route; revoke authorities and discard unpublished targets. Preserve active roots, existing source-bound restore, existing saves, and `CareerStorageCapability.UNSUPPORTED`.

## Open Questions / Stop Conditions

- No gameplay values remain open for this slice.
- Stop if the implementation requires changing trusted-origin classification, owner schemas, lock order, or the 37-slot manifest, or if a partial candidate could escape or survive cleanup.

## Implementer Boundary

Implement only the source-free bytes coordinator, immutable decoded cut, identity/day and RNG restore scopes, and immediate destruction. Do not change envelope metadata/payloads, other owner restores, live-root source-bound authority, quarantine, storage, or publication.

## Implementation Outcome

- Added a private static bytes-only diagnostic coordinator. It clones bounded input, decodes all 37 typed slots, requires canonical whole-envelope byte equality, and cross-checks bootstrap, identity/day, and RNG cut fields before creating a target.
- Added a private decoded cut, private sealed two-owner restore target/authority interfaces, and one-use identity/day and RNG scopes. Existing model restore methods and live-root authority path are retained.
- Candidate creation uses the decoded seed and logical clock. Identity/day and 69 RNG streams are restored and read back; all permits are revoked and the unpublished target is closed in `finally` on success or failure. The coordinator returns no target or handle.
- `mvn -q -DskipTests compile` passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. Tests were not added or run. Runtime restore, permit misuse, failure cleanup, and lock/thread interleavings remain dynamically unverified. No bytes coordinator caller, storage route, or playable restore is enabled.
