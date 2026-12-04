# Phase 3B.10 E3B.36L-R — Bytes Slot 4 Committed Player-Trade History Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [Bytes Slot 4 Committed Player-Trade History ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-slot-4-committed-player-trade-history). It does not enable Career storage, publication, or playable continuation.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-COMMITTED-PLAYER-TRADE-RESTORE-1`

Restore only zero-based slot 4, `PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY`, from the same canonical revision-3 bytes cut. Preserve the source rows and sequence at generation N, restore into the private `RESTORING` target at N+1, complete ordered field/sequence readback, then destroy the candidate on every outcome.

## In Scope

- Decode slot 4 from the existing canonical revision-3 cut; validate the fields represented by the DTO against the envelope and target without inferring absent fields.
- Extend the existing private bytes target/authority delegation with one single-use slot-4 child scope.
- Follow the existing source-factory restore order: slot 4 follows completed readback for identity/day, quote/analytics, RNG, accounts, OrderBook, slot 13 bounded activity, slot 8 history projection/owner, and slot 9 quote/depth/query.
- Preserve the distinction between source-factory ordering and the direct slot-4 permit checks. The existing source-bound slot-4 checks remain limited to their actual dependencies: accounts, OrderBook, slot-8 projection, and slot-9 projection.
- Reuse the existing model and owner restore/readback; do not replay trades or infer slot-7/slot-36 transaction links.
- Revoke authorities, clear projection/aggregate state, and destroy the isolated candidate after success or failure.

## Out of Scope

- Slot 7 LIMIT history, slot 36 transaction identity, G-06, or any other owner.
- Trade replay, matching, account mutation, callbacks, scheduler/ticks, candidate return/seal/execute/publish, terminal-latch installation, Career storage, save/load, or UI.
- Changes to revision 3, the 37-slot manifest, owner codecs, public permit/model method signatures, source-bound checks, or lock order.
- Any claim of trusted historical source, complete transaction history, exact continuation, or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Slot 4 Committed Player-Trade History](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-slot-4-committed-player-trade-history), adopted 2026-12-01.
- Existing diagnostic restore prerequisites: [Bytes 36J.2](PHASE_3B_10_E3B_36L_R_BYTES_36J2_RESTORE.md), [Bytes bounded activity and 36J.1](PHASE_3B_10_E3B_36L_R_BYTES_BOUNDED_36J1_RESTORE.md), and [Bytes accounts and OrderBook](PHASE_3B_10_E3B_36L_R_BYTES_ACCOUNTS_ORDERBOOK_RESTORE.md).

## Dependencies

- Canonical revision-3 full-envelope decode and byte equality, including terminal-section validation.
- Completed diagnostic readback through slot 9, with the target still private and quarantined.
- Existing committed-player-trade DTO/codec, private source-bound permit checks, and model/owner restore seam.
- The source-bound owner restore order and N→N+1 target-generation mapping.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: slot-4 decode access, private sealed bytes/source-bound authority delegation, restore sequencing, and cleanup. Keep public `targetGenerationFor` and `consumeFor` signatures unchanged.
- `StockMarketModel.java`: reuse the existing committed-player-trade restore method and its Career-cut/N→N+1 checks; do not change the public signature.
- `CareerCommittedPlayerTradeHistoryOwner.java`: reuse pristine-owner validation and ordered value/sequence readback; do not change source semantics.
- Slot-4 snapshot/codec and envelope: decode and validate only; no schema, revision, or wire changes.
- This Phase document only; other documentation updates belong to the parent implementation closeout if required.

## Acceptance Criteria

1. Decode only slot 4 from the same canonical revision-3 cut. Compare represented CareerId, source generation N, day, phase, trading ticks, phase epoch, simulation tick, symbol, producer identity, revision, coverage, and mode with the envelope/target as applicable. Do not infer fields absent from the DTO.
2. Require completed readback for the preceding owners in source-factory order: identity/day, quote/analytics, RNG, accounts, OrderBook, slot 13, slot 8 projection/owner, and slot 9 projection/paired owners. Preserve the source permit's existing direct dependency checks; do not treat every prior owner as a direct slot-4 permit gate.
3. Issue exactly one private bytes child scope for the exact decoded slot-4 DTO, issuing thread, private `RESTORING` target, and source N→target N+1. The existing public child-permit and model method signatures remain unchanged. The bytes authority must not fabricate a source frame or source-bound permit; source-bound `ACTIVE`-root checks remain unchanged.
4. Reuse the existing model/owner restore. Require the committed-trade target owner is pristine and has zero of its own prepared reservations; use the target bootstrap coverage-start stamp. The shared bytes cut separately requires an empty AFTER_MARKET OrderBook and zero frozen account cash/shares. No separate OrderBook prepared-reservation counter/API is introduced. Restore entries in original order with every field unchanged; require producer sequences contiguous from 1 and `lastSequence == entries.size()`. Empty history is valid. All rows must use the same symbol and have no tick later than the capture cut.
5. Complete existing field-by-field and sequence readback before recording slot 4 restored. Do not replay matching, emit effects/callbacks, or infer links to slot 7 or slot 36.
6. Fail closed on canonical/type/revision, identity/cut, owner, target, thread, one-use, overflow, or readback mismatch. `TRUSTED_FACTORY` and `COMPLETE` encoded values remain format values only; they do not prove historical trust or global history completeness.
7. On every outcome revoke child/root/bootstrap authority, clear projection/aggregate state, and close the candidate. Partial writes are contained by destroying the private candidate; do not claim transactional rollback inside it and do not allow a candidate/handle to escape.
8. Preserve quarantine, slot-9 `UNKNOWN` provenance, terminal-section handling, and `CareerStorageCapability.UNSUPPORTED`. No storage, publish, save/load, exact-continuation, or playability claim is permitted.

## Test Strategy and Expected Evidence

- Run `mvn -q -DskipTests compile` only; do not add or run tests under the current user direction.
- Obtain an independent narrow review of ordering, one-use bytes authority binding, unchanged source-bound checks, exact row/sequence readback, and all-outcome cleanup.
- Record empty history, malformed/cut-mismatched bytes, overflow, permit/thread misuse, partial restore, cleanup failure, and lock interleavings as dynamically unverified.

## Risks

- Treating encoded `TRUSTED_FACTORY` or `COMPLETE` as proof would promote untrusted bytes into source authority.
- Reordering before slot-9 readback or skipping an actual direct permit dependency could weaken existing restore guarantees.
- A partial owner write is safe only while the target remains private and is discarded; in-target rollback is not guaranteed.
- Slot 4 alone does not reconcile LIMIT lifecycle (slot 7) or transaction object identity (slot 36), and does not establish complete player trade history.

## Rollback

Remove only the bytes-only slot-4 authority/target delegation and restore call, returning to the existing slot-13/8/9 diagnostic path followed by candidate destruction. Preserve source-bound behavior, live source state, terminal behavior, and storage/publication gates.

## Open Questions

No gameplay values are pending. Stop and reopen the ADR if implementation requires slot 7/36, a public-contract or wire change, altered source/provenance semantics, a lock-order change, or candidate escape/execution.

## Implementer Boundary

Implement only slot-4 decode validation, private authority delegation, existing model/owner restore and readback, and cleanup. Do not modify slot 7, slot 36, G-06, storage, or playable-continuation behavior. Because the slice restores player trade history and touches session restore ordering, create the Worker with `model=gpt-6.1-terra`, `reasoning_effort=max`, and a separate independent Reviewer with the same explicit model/reasoning settings.

## Outcome and Acceptance Results

- AC 1–2: Passed. Slot 4 is decoded from the exact canonical revision-3 cut; all preceding owner readbacks remain required in factory order, while direct source-bound permit dependencies remain unchanged.
- AC 3–5: Passed. The bytes child is single-use and bound to the exact DTO, issuing thread, private `RESTORING` target, and source N→target N+1. Existing model/owner restore performs pristine/zero-own-prepared-reservation validation and full ordered value/sequence readback; no trades are replayed.
- AC 6–8: Passed. Slot 9 provenance remains `UNKNOWN`, existing quarantine and terminal handling remain, and all outcomes revoke authority, clear projections, and destroy the candidate. No storage, publish, or playable-continuation path is enabled.
- Evidence: `mvn -q -DskipTests compile` passed with exit 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run.
- Residual: Empty-history execution, malformed/cut-mismatched input, overflow, permit/thread misuse, partial restore, cleanup failure, and lock interleavings remain dynamically unverified. `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable. Slot 7/36 reconciliation and all Career source-trust, storage, and publish gates remain open.
