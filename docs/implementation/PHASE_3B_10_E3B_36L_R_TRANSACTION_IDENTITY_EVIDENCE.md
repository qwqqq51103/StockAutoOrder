# Phase 3B.10 E3B.36L-R — Transaction Order Identity Evidence

## Status

`DONE_WITH_RESIDUAL_RISK`. Slot-36 revision 2 is wired through envelope dispatch and detached restore input; `mvn -q -DskipTests compile` passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0/P1. No tests were added or run. This phase does not complete Career persistence or playable continuation.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.TXN-IDENTITY-EVIDENCE-1`  
**Goal:** Carry the detached restore seam's transaction-order object-alias evidence in the Career envelope bytes and build the restore sidecar from decoded values.

## In Scope

- Keep the exact 37-slot owner manifest and outer envelope revision 1.
- Upgrade only slot 36's payload codec revision to 2; retain `CareerTransactionHistoryOwnerSnapshot` revision 1 inside that payload.
- Encode ordered transaction buy/sell identity group IDs, group count, and active OrderBook group IDs as bounded value data.
- Decode and canonical-reencode slot 36, then install a detached identity sidecar from the decoded transaction snapshot and evidence.
- Update this Phase, E3B ADR, owner inventory, and `gaps.md` with the result and remaining gates.

## Out of Scope

- 38th owner slot, outer envelope revision change, or transaction owner DTO revision change.
- Filesystem/repository/slot integration, Career save/load, source-free bootstrap/restore authority, candidate caller/execution, quarantine release, publication, scheduler/callback changes, public APIs, UI, V1/V2, Legacy, or Sandbox behavior.
- Claiming cross-process restoration, complete continuation, or playability.

## Dependencies and Architecture Reference

- Adopted E3B.36L and E3B.36L-R detached restore decisions.
- Adopted E3B.36L-R Transaction Order Identity Evidence Versioning addendum.
- The existing 36K same-cut transaction snapshot, OrderBook owner, private identity sidecar, and transaction-history restore permit.

## Affected Files and Contracts

- `CareerTypedEnvelope.java` and `CareerTypedEnvelopeBinaryCodec.java`: explicit per-slot revision allowlist.
- `CareerTypedOwnerCodecRegistry.java`: revision-aware slot-36 dispatch and canonical encoding.
- New slot-36 revision-2 payload codec/value DTO under `persistence/career/`.
- `GameSessionRuntime.java`: encode captured sidecar values and install decoded evidence instead of rebinding the original sidecar.
- E3B ADR, this Phase, owner inventory, `gaps.md`, and the E1–E4 status index.

## Acceptance Criteria

1. Outer envelope remains revision 1 with the exact ordered 37 owner keys; slots 0–35 remain revision 1 and slot 36 requires revision 2 for exact decode.
2. The revision-2 payload contains revision-1 transaction owner bytes plus an ordered buy/sell group vector of exactly `2 * transactionCount`, dense first-appearance group IDs, `groupCount`, and strictly ascending active group IDs.
3. Reject unsupported revisions, invalid/overflowing counts, missing or repeated groups, out-of-range/unsorted active groups, inconsistent transaction identity, malformed or trailing data, budget overflow, and non-canonical bytes.
4. Decoding yields no source Java object reference. After outer stamp/manifest checks, install the decoded transaction snapshot and build its identity sidecar solely from decoded value evidence; existing restore permits and target OrderBook reconciliation remain unchanged.
5. A rejected payload or reconciliation failure discards the detached candidate and leaves the active source root unchanged.
6. Documentation clearly states that slot-36 revision 1 is insufficient for exact detached restore and that this phase does not enable storage, source-free restore, candidate execution, publication, or playability.

## Test Strategy and Expected Evidence

- Per current user direction, add or run no tests.
- Run one production compile and obtain a narrow independent source review.
- Record malformed, non-empty, permit/thread, lock, and failure-injection behavior as dynamically unverified.

## Risks and Rollback

- A group-vector error can merge or split transaction `Order` aliases and change later fill behavior.
- If any per-slot code assumes every payload revision is 1, the new allowlist must be applied consistently in owner construction, binary decode, typed dispatch, canonical readback, and detached installation.
- Rollback removes the new payload codec/dispatch and decoded sidecar installation, discards the detached candidate, and preserves the active root and all existing save formats.

## Open Questions

None for this value-only slice. Source-free restore authority, controlled execution, strict durability, and Career publish remain separate architecture gates.

## Implementer Boundary

Only slot-36 Career payload framing/dispatch and private detached restore input may change. Do not add a caller to the private target factory or widen execution, storage, publication, scheduler, callback, or public-query authority.

## Outcome

- Slot 36 now carries the revision-1 transaction owner bytes plus first-appearance ordered transaction buy/sell identity groups and sorted active-book group IDs in its revision-2 payload. The 37 owner keys and outer envelope revision 1 remain unchanged.
- Decode validates the group vector and canonical bytes. The private candidate checks exact source-sidecar value equality before installing the decoded transaction snapshot and a new sidecar built from decoded evidence; the later transaction restore permit retains its existing source-snapshot-to-target-snapshot rebind check.
- Slot-36 revision 1 is rejected for this exact restore route because it has no identity evidence. No save/load, caller, execution, or publish route was added.
- Production compile passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0/P1. No tests were added or run; malformed/non-empty runtime behavior and permit/thread/lock interleavings remain dynamically unverified. Maximum-payload JVM heap peak and a clean Git baseline diff are unavailable; retain as residual risks.
