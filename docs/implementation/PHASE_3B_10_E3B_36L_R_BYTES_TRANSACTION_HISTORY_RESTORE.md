# Phase 3B.10 E3B.36L-R — Bytes Slot 36 Transaction History Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. Production compile passed twice; independent narrow review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. This Phase follows the adopted [Bytes Diagnostic Slot 36 Transaction History Restore ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-slot-36-transaction-history-restore) and existing E3B.36L-R.AC4 Slice 2 source-bound decision. It does not authorize storage, publication, or playable continuation.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-TRANSACTION-HISTORY-RESTORE-1`

Restore only zero-based slot 36 from the same canonical revision-3 bytes cut, preserve its encoded alias partition as private target-side assertions, restore and read back transaction journal FIFO and attribution insertion order, reconcile retained player trades against slot 4, then destroy the quarantined candidate.

## In Scope

- Decode slot 36 `CAREER_TRANSACTION_HISTORY/PRIMARY#OWNER` only from the same canonical revision-3 envelope; require slot payload codec revision 2 and owner revision 1.
- Validate owner stamp, transaction DTO fields, identity group vector, group count, active-book group set, roster references, cut values, and codec canonical/length rules.
- Require completed restore/readback of identity/day, quote/analytics, RNG, slots 5/6, slot 13, slots 8/9, slot 4, and slot 7 before slot 36, preserving source factory order.
- Add a private, single-use bytes diagnostic authority/child bound to the exact cut, DTO/assertions, target model/book, issuing thread, and generation N→N+1. Preserve source-bound `ACTIVE` root, source frame/snapshot/sidecar, permit, and public API checks.
- Reuse existing model/OrderBook/owner restore seams and the existing restore-only transaction construction route; keep `Transaction.restoreDetached` and source-bound behavior unchanged.
- Build one target `Order` per asserted group; preserve repeated group IDs as legal sharing assertions and distinct groups as distinct object identities. Require the active-book group set to be empty for the adopted AFTER_MARKET cut.
- Restore fixed-roster references, target `CareerLogicalClock`, every captured transaction/order/fill scalar and timestamp, TransactionJournal FIFO, and attribution index insertion order independently, each with the existing 1,000-entry bound.
- Preserve `UNKNOWN_UNPROVEN` / `INCOMPLETE`; complete byte-value, object-partition, clock, FIFO, attribution, and slot-4 readback. Revoke authority and destroy the candidate on success or failure.

## Out of Scope

- Any other owner, G-06, transaction replay, order submission/cancel, tick/callback execution, candidate return/publication, terminal latch, storage, save/load, or exact continuation.
- Promoting bytes alias assertions to proof of source Java object identity, trusted source provenance, completeness, or playability.
- Changes to source-bound AC4 Slice 2 checks, public APIs, DTO/schema, outer revision 3, 37-owner manifest, slot-36 codec revision 2, owner revision 1, Legacy/Sandbox, or lock order.

## Architecture Decision Reference

- [E3B.36L-R.AC4 Slice 2 — Transaction and Player LIMIT History Restore](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-rac4-detached-transaction-and-player-limit-history-restore).
- [E3B.36L-R Bytes Diagnostic Slot 36 Transaction History Restore](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-slot-36-transaction-history-restore), adopted 2026-12-01.

## Dependencies

- Canonical revision-3 envelope, slot-36 revision-2 payload, and the existing fixed roster/cut validation.
- Source-factory prior owner readbacks in the order specified above; direct source-bound slot-36 permit dependencies remain slots 5, 6, 4, and 7.
- Existing AC4 Slice 2 model/owner restore contract, target logical clock, and empty AFTER_MARKET OrderBook.
- Decoded bytes are assertions only and grant no historical source trust.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: bytes slot-36 decode, private authority/target, restore order, and cleanup.
- Existing `StockMarketModel`, `Transaction`, `TransactionJournal`, OrderBook, and slot-36 owner restore seam: reuse current boundaries; no public contract changes.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, this Phase, owner inventory, `gaps.md`, and E1–E4 implementation status: reflect the adopted decision and closeout evidence without revising AC4 Slice 2.

## Acceptance Criteria

1. Slot 36 is decoded from the same canonical revision-3 cut and validates exact owner stamp/DTO/identity evidence. Revision-1 payloads without identity evidence fail closed. Envelope revision, 37 slots, other owner revisions, and slot-36 payload revision remain unchanged.
2. Slot 36 restore starts only after all required prior owner readbacks. Source-bound checks and lock order remain intact; bytes never enter source-bound authority.
3. The identity vector contains exactly two entries per retained transaction; group IDs are non-negative, dense, and numbered by first appearance. Repeated group IDs are valid and represent alias assertions.
4. The active-book group set is sorted, unique, a subset of valid groups, and empty for the current AFTER_MARKET cut. Empty history is not required: transaction vector and group count may be nonzero.
5. Each asserted group maps to one target `Order` shared by its positions; different groups remain different objects even when IDs/scalars match. Do not claim this proves source-object identity.
6. Transactions, embedded orders, and fills bind to the target Career roster and logical clock; all captured fields, status/type/market flags, timestamps, and fill data survive exact readback. Do not use a restore path that drops captured fields.
7. TransactionJournal FIFO and attribution insertion order are restored and read back independently with their existing 1,000-entry bounds; do not infer one from the other or regenerate attribution.
8. Preserve provenance/completeness state. Required missing data, unresolved references, cut/stamp/value mismatch, alias mismatch, or readback mismatch fail closed.
9. Reconcile slot 36 to slot 4 with the existing trade identity/value/sequence and bounded-eviction rules. Do not impose a slot-7↔36 one-to-one assumption.
10. All outcomes revoke authority, clear aggregate/projection state, and destroy the private candidate. No candidate, handle, terminal latch, storage, or gameplay execution escapes.

## Test Strategy

Per current user direction, add or run no tests. Run only `mvn -q -DskipTests compile` in `StockMainAction/` and request an independent narrow review of group encoding/aliases, empty active-book rule, target references/clock, transaction factory, journal/index readback, slot-4 reconciliation, source-bound checks, and cleanup.

## Expected Evidence

- Production compile exit code 0.
- Independent narrow review result with P0–P3 findings or `PASS_WITH_RESIDUAL` and specific residuals.
- Current source references and closeout notes; no claim of Git diff attribution if the existing runtime file remains untracked.

**Evidence:** `mvn -q -DskipTests compile` exited 0 before and after the P2 fix. Independent review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. The review's P2 finding about repeated full-owner encoding on group queries was fixed by keeping exact encoded-value comparison at snapshot binding and using bound object identity for subsequent calls.

## Risks and Residuals

- Rejecting repeated vector group IDs would break legal alias sharing; merging distinct groups by equal values would create false object identity.
- Treating byte assertions as source proof would overstate provenance.
- Journal and attribution order may differ; joining or regenerating them would alter captured history.
- Malformed/non-empty history, permit/thread misuse, partial restore, failure cleanup, and lock interleavings remain dynamically unverified under the requested compile-only scope.
- Large-payload performance was not measured. The initial repeated full-owner encoding on group queries was removed and re-reviewed.
- `GameSessionRuntime.java` is untracked, so complete baseline diff attribution for preserving source-bound checks is unavailable.

## Rollback

Remove only the bytes slot-36 restore delegation, the bytes-specific constructor/authority branch in the existing nested permit, target assertion binding, and readback, returning to candidate destruction after slot 7. Preserve the source-bound constructor/behavior, slot-36 codec, and AC4 Slice 2 path.

## Open Questions

None for this bounded diagnostic slice; no gameplay value or user decision is required.

## Implementer Boundary

Only implement the slot-36 bytes diagnostic restore, private decoded alias assertions, restore-only transaction construction/readback, independent journal/index restoration, existing slot-4 reconciliation, and cleanup. Do not modify source-bound AC4 Slice 2 behavior or expand to any other owner. No tests.
