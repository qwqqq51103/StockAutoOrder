# Phase 3B.10 E3B.36L-R — Bytes Accounts and OrderBook Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This child Phase follows the adopted [account and OrderBook ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-participant-accounts-and-orderbook). It restores only zero-based slots 5 and 6 into the existing isolated revision-3 diagnostic target. It does not enable storage, terminal-latch installation, publication, or playable continuation.

## Implementation Result

- The canonical bytes cut now decodes and validates slots 5/6 against the revision-3 capture stamp before creating the target. It rejects any non-`AFTER_MARKET` cut, active working order, or non-zero account freeze.
- The bytes authority now restores the 37 account ledgers after RNG and only issues the OrderBook scope after account readback. Existing model restore methods perform owner state readback; the candidate remains private and is always destroyed.
- `mvn -q -DskipTests compile` passed. Independent narrow source review: `PASS_WITH_RESIDUAL`, no P0–P3 findings. Review could not attribute a baseline diff because the source/Phase/ADR files are untracked in Git.
- No tests were added or run. Controlled malformed/non-empty input execution, wrong-thread/target use, partial-account failure, cleanup failure, and lock interleavings remain dynamically unverified.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-ACCOUNTS-ORDERBOOK-RESTORE-1`

Restore the 37 participant accounts/ledgers (slot 5) and the OrderBook (slot 6) from the same canonical bytes cut, after the existing identity/day → quote/analytics → RNG sequence. Complete owner readback and destroy the candidate on every outcome.

## In Scope

- Validate slot 5 and slot 6 CareerId, generation, day, phase, trading ticks, phase epoch, and simulation tick against each other and the envelope capture stamp. Require `AFTER_MARKET`; these DTOs have no symbol field.
- Before target mutation, validate the fixed 37-participant roster, zero frozen cash/shares, no working orders or reservations, and same-cut account/book reservation correspondence.
- Extend only the private bytes target/authority with one-use, same-thread, same-target account and OrderBook child scopes.
- Restore all participant accounts and individually read back ledger state, audit sequence, and audit tail before restoring OrderBook.
- Restore OrderBook against the exact decoded account snapshot and read back full active-book state, FIFO/indexes, allocator high-water, matching configuration, and reservation correspondence.
- For `OPEN` and `COLLAPSED`, compare terminal state to the same capture stamp; decode only and do not install outcome or ended latches.

## Out of Scope

- All other owners, full cross-owner reconciliation, and any candidate seal/return/execution/publication.
- Terminal outcome or model/account ended-latch installation.
- Career storage, save/load, disk I/O, or UI.
- Changes to public APIs, envelope/wire format, the 37-slot manifest, codec revisions, lock order, source-bound checks, or gameplay rules.
- Any claim of full exact continuation or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Participant Accounts and OrderBook](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-participant-accounts-and-orderbook).
- [Revision-3 terminal section](PHASE_3B_10_E3B_36L_R_TERMINAL_SECTION.md).
- [Bytes quote and analytics restore](PHASE_3B_10_E3B_36L_R_BYTES_QUOTE_ANALYTICS_RESTORE.md).

## Dependencies

- Canonical revision-3 37-owner envelope decode and terminal-section validation.
- Existing bytes target restore order for identity/day → quote/analytics → RNG.
- Existing participant-account and OrderBook restore/readback contracts.
- Adopted Career DAY-order and E2 close semantics: every valid `AFTER_MARKET` state has no working orders, no frozen cash/shares, and no overnight GTC orders.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: bytes decoded cut, private target/authority, preflight, account→OrderBook order, readback, and cleanup.
- `StockMarketModel.java`: reuse `restoreCareerParticipantAccounts(...)` and `restoreCareerOrderBookOwner(...)`; no public signature changes.
- `CareerParticipantAccountOwnerSnapshot`, `CareerOrderBookOwnerSnapshot`, and codecs: decode/validate only; no payload changes.
- This Phase, parent E3B.36L Phase, owner inventory, `gaps.md`, and E1–E4 index.

## Acceptance Criteria

1. Keep canonical revision-3 validation for all 37 slots and the terminal section, byte-for-byte envelope equality, and existing codec revisions. Revision 2 remains rejected.
2. Slots 5 and 6 must match the shared envelope cut on CareerId, generation, day, `AFTER_MARKET` phase, trading ticks, phase epoch, and simulation tick. Missing values or any mismatch fail closed.
3. All 37 roster accounts must have zero frozen cash and shares; the decoded OrderBook must have no working orders or reservations. Preserve and exactly read back allocator/high-water and matching configuration even for an empty book.
4. Validate account↔OrderBook reservation correspondence before account writes. Reject any nonzero freeze, reservation mismatch, controlled contradiction, or non-empty working-book DTO before mutating the target.
5. Restore accounts only after RNG readback. Restore OrderBook only after all 37 ledger/audit readbacks succeed. Read back every raw owner value after each restore.
6. `OPEN` and `COLLAPSED` terminal data is checked against the same capture stamp but never installed. No ended latch, tick, matching, scheduler, or callback is started.
7. Never create a fake source frame or source-bound permit from bytes. The private authority is bound to the exact decoded cut, target, and issuing thread; each child scope is one-use. Existing source-bound route and lock order remain unchanged.
8. On every success or failure, revoke child/root/bootstrap authority and destroy the candidate. A partial account restore may leave partial state only inside the discarded target; do not claim transactional rollback or let the target/handle escape.
9. Do not connect other owners or enable storage/publication. `CareerStorageCapability` remains `UNSUPPORTED`; do not claim save/load, exact continuation, or playability.

## Test Strategy and Expected Evidence

- Run `mvn -q -DskipTests compile` only; under the current user direction, do not add or run tests.
- Obtain an independent narrow source review of owner ordering, preflight, permit binding, raw readback, source-bound preservation, and cleanup.
- Record controlled mismatch/non-empty payload execution, permit/thread misuse, cleanup failure, and lock interleavings as dynamically unverified.

## Risks

- Account restores can partially mutate the private target before failure; safety depends on all-or-discard target containment, not rollback atomicity.
- Canonical bytes do not establish historical `TRUSTED_FACTORY` origin.
- Terminal latches and the remaining owners are still absent, so this candidate remains non-publishable.

## Rollback

Remove the bytes-only slot-5/slot-6 restore scope and return to identity/day → quote/analytics → RNG followed by immediate destruction. Preserve the source-bound path, revision-3 envelope, terminal section, and `CareerStorageCapability.UNSUPPORTED`.

## Open Questions

No gameplay value is unresolved. Stop and reopen the ADR if implementation requires a public API, wire/manifest/revision, lock-order, roster, or source-trust change.

## Implementer Boundary

Only extend the existing private bytes cut/target/authority with slot 5 and slot 6 validation, one-use child scopes, readback, and cleanup. Do not create another candidate flow or modify public model APIs.
