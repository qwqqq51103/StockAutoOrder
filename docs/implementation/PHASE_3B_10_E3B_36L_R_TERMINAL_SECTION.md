# Phase 3B.10 E3B.36L-R — Root-Owned Terminal Section

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase implements the adopted [E3B terminal-state envelope ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-career-terminal-state-envelope). It does not enable Career storage, full restoration, publication, or playability.

## Implementation Result

- `CareerTypedEnvelope` and its binary codec now use outer revision 3 with a bounded revision-1 root-owned terminal section. The fixed 37 owner keys/order and slot-36 revision 2 remain unchanged; the decoder rejects outer revision 2 and unsupported terminal-section revisions.
- The trusted root capture reads `careerCollapseOutcome` under the root lock and obtains both ended latches under the model lifecycle lock and account-gate read lock. Only consistent `OPEN` and `COLLAPSED` combinations are accepted; collapse outcome fields must match the same capture stamp.
- The bytes diagnostic path still decodes and canonicalizes all 37 owners, performs the identity/day+RNG diagnostic restore, then revokes authority and destroys the candidate. Terminal bytes do not establish source authority or enable publication.
- The active-root terminal capture admission now checks `ReentrantLock.isHeldByCurrentThread()` (while retaining the single-hold requirement). The prior `Thread.holdsLock()` check could never recognize this lock type and rejected both OPEN and COLLAPSED source captures; an independent narrow review confirmed the actual caller path and unchanged terminal-state predicates.
- `mvn -q -DskipTests compile` passed. Independent narrow review: `PASS_WITH_P2`; the sole P2 was the documentation status synchronization, fixed by this update. No P0/P1 findings.
- After the lock-admission correction, production compile exited 0 and independent re-review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run. Actual source OPEN/COLLAPSED round-trips, contradictory-state rejection, cleanup failure, and lock/thread interleavings remain dynamically unverified.
- No tests were added or run. Runtime OPEN/COLLAPSED round-trips, contradictory-state rejection, malformed-version behavior, cleanup failure, and lock/thread interleavings remain unverified.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.TERMINAL-SECTION-1`

Add a root-owned terminal value section to Career envelope revision 3, capturing a consistent `OPEN` or `COLLAPSED` state from the real root, model, and account at one capture cut. Validate the section through the existing bytes diagnostic path; continue destroying the two-owner candidate immediately.

## In Scope

- Upgrade the private outer Career envelope from revision 2 to revision 3.
- Add a fixed, versioned root-owned terminal section; preserve the exact 37 owner keys and order, every owner codec revision, and slot-36 revision 2.
- Capture the committed root `careerCollapseOutcome`, model gameplay-ended latch, and account mutation-gate latch under the existing root → model → book → account lock order.
- Accept only these same-cut source combinations:
  - `OPEN`: no committed Collapse outcome and both ended latches are false.
  - `COLLAPSED`: a complete committed `COLLAPSED` outcome and both ended latches are true.
- Preserve all committed outcome values, including source generation. Do not recalculate portfolio value, rerun eligibility, or emit a new event.
- Validate terminal discriminant, outcome presence, status, identity/stamp, finite non-negative portfolio value, bounded bytes, enum values, canonical bytes, and trailing data.
- Pass the revision-3 envelope through full 37-slot typed decode/canonical re-encode and the existing bytes-decoded identity/day+RNG diagnostic restore; destroy the isolated candidate and revoke all authorities on every exit.
- Update the E3B parent specification, owner inventory, `gaps.md`, and E1–E4 status index.

## Out of Scope

- Restoring Collapse outcome or ended latches into a candidate.
- Connecting the remaining 35 owner restore adapters or completing cross-owner reconciliation.
- Returning, sealing, executing, publishing, or unquarantining a candidate; starting any scheduler or tick.
- Career save/load, strict durability, repository/slot integration, public APIs, and UI.
- Changing E4.12 trigger or post-Collapse read-only behavior.

## Architecture Decision Reference

- [E3B.36L-R Career Terminal-State Envelope](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-career-terminal-state-envelope).
- [E3B.36L-R bytes-decoded two-owner restore](PHASE_3B_10_E3B_36L_R_BYTES_TWO_OWNER_RESTORE.md).
- [E0 E4.12 Career Collapse lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md).

## Dependencies

- Career envelope revision 2 and all 37 typed owner codecs are complete.
- Bytes-decoded identity/day+RNG restore is implemented and closes/destroys its diagnostic target.
- E4.12 root outcome, model latch, and account mutation-gate latch retain their current semantics.

## Affected Modules / Files / Contracts

- `CareerTypedEnvelope.java` and `CareerTypedEnvelopeBinaryCodec.java`: revision 3 and terminal section contract.
- `GameSessionRuntime.java`: same-cut root-owned terminal capture and diagnostic coordinator input.
- `StockMarketModel.java` and `CareerAccountMutationGate.java`: private read-only latch snapshots if existing capture APIs do not already expose them; do not change latch behavior.
- This Phase, E3B ADR, parent typed-envelope Phase, owner inventory, `gaps.md`, and E1–E4 index.

## Acceptance Criteria

1. Revision 3 retains the exact 37 owner keys/order and all per-slot revisions; slot 36 remains revision 2. The source-free route rejects revision 2 and does not migrate it or interpret it as `OPEN`.
2. The terminal section is a bounded, versioned canonical value section owned by the root; it does not add or reorder an owner slot.
3. Same-cut source capture yields only `OPEN` or `COLLAPSED`. Any disagreement among root outcome, model latch, and account latch, including a missing or unsupported state, fails closed.
4. A `COLLAPSED` section includes a complete committed outcome with status `COLLAPSED`; its CareerId, source generation, day, and simulation tick match the capture stamp; portfolio value is finite and non-negative. `NOT_ELIGIBLE` is not a terminal outcome.
5. An `OPEN` section has no outcome and requires both source latches false.
6. Decode validates terminal section structure and its relationship to outer/bootstrap identity. Decoded bytes are not accepted as proof of historical source, actual latch state, or durable storage.
7. Full 37-slot decode, per-slot canonical readback, and full-envelope byte equality precede the existing identity/day+RNG diagnostic restore. The target and all authority are revoked and destroyed for either terminal state; no candidate is returned or sealed.
8. `CareerStorageCapability` stays `UNSUPPORTED`; no full continuation, durable save/load, or publish claim is made.
9. Future Career publication remains prohibited until trusted source authority, all-owner restore, cross-owner reconciliation, terminal-state restoration, exact continuation, and strict durability gates pass.

## Test Strategy and Expected Evidence

- Follow the current user direction to keep verification narrow: one production compile and one independent narrow source review. Do not add or run broad tests.
- Record any dynamic terminal-state combination, malformed-payload, permit misuse, cleanup-failure, and lock/thread behavior that remains unverified.
- Evidence must show the source capture rejects contradictory/missing state, revision 3 round-trips both allowed terminal values, revision 2 fails closed, and the two-owner diagnostic target remains unreachable after cleanup.

## Risks

- Treating a null root outcome alone as `OPEN` can miss a model/account ended latch.
- Treating the bytes marker as trusted source state could allow a collapsed Career to trade again.
- The two-owner target does not receive the terminal state; target escape would make terminal state and gameplay state disagree.
- E4.12 read-only queries and new-Career identity/history isolation must remain unchanged.

## Rollback

Remove the revision-3 terminal section capture/codec and its diagnostic coordinator wiring; discard any candidate. Preserve live-root E4.12 behavior, V1/V2 save formats, and `CareerStorageCapability.UNSUPPORTED`. If a formal revision-3 save is later written, retain its reader or provide an explicit migration before rollback.

## Open Questions

No gameplay parameter is open. The only accepted terminal source combinations are the two specified above; all others fail closed.

## Implementer Boundary

Only implement the revision-3 root-owned terminal section, same-cut source capture/validation, and existing two-owner diagnostic coordinator wiring. Do not restore terminal latches, connect other owner restores, return candidates, enable storage, or publish. If the three terminal values cannot be proven consistent at the capture cut, reject the capture.
