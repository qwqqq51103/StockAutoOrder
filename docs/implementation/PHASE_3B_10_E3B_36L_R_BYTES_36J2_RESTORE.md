# Phase 3B.10 E3B.36L-R — Bytes 36J.2 Quote/Depth and Nested Query

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [36J.2 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-362-quotedepth-and-nested-query). It extends only the private revision-3 diagnostic restore. It does not enable storage, publication, or playable continuation.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-36J2-RESTORE-1`

Add slot-9 immutable projection and the paired mutable quote/depth plus nested-query restore/readback. Keep source data at generation N, target data at N+1, and both mutable owner slots quarantined.

## In Scope

- Decode the slot-9 `CareerOrderBookQuoteDepthHistorySnapshot` and its nested query snapshot from the same canonical revision-3 envelope cut; the nested object must be the exact object contained by slot 9.
- Reuse the existing same-cut identity, baseline, sequence, install-stamp, high-water, row-count, coverage, prefix, and nested reference checks.
- After slots 13 and 8 and OrderBook have completed readback, establish and read back the private N→N+1 slot-9 projection; then use one paired child scope to restore/read back both mutable owners and attach them together under the existing lock order.
- Keep byte-sourced quote/activity reference coverage `UNKNOWN`; do not replay query, consumer, or event behavior.
- Revoke authority, clear projections/aggregate state, and destroy the target on every outcome.

## Out of Scope

- Any other owner or slot, slot-8/slot-9 quarantine removal, query/consumer/event replay, ticks, callbacks, terminal latch installation, sealing, execution, storage, save/load, publication, or playable continuation.
- Full 36I/pass/receipt and cross-owner reconciliation; trusted historical source proof; changing `UNKNOWN` to `EXACT`.

## Architecture Decision Reference

- [E3B.36L-R Bytes 36J.2 Quote/Depth and Nested Query](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-362-quotedepth-and-nested-query).
- [Bytes bounded activity and 36J.1 restore](PHASE_3B_10_E3B_36L_R_BYTES_BOUNDED_36J1_RESTORE.md).

## Dependencies

- Canonical revision-3 envelope and the existing private `RESTORING` target.
- Completed readback for identity/day, quote/analytics, RNG, accounts, OrderBook, slot 13 bounded activity, and slot 8 projection plus quarantined mutable owner.
- Slot 9 quote/depth revision 2 and nested query revision 4 codecs; existing paired model/book restore contract.
- Existing private `CareerActivityProjectionStamp` value adapter; bytes target raw `sourceStamp` remains null.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: slot-9 decode/cross-check, private projection, one-use projection and paired mutable-owner scopes, and cleanup.
- `StockMarketModel.java` and `OrderBook.java`: reuse paired restore/readback and the current lifecycle → order-book → engine lock order; no public signature changes.
- `CareerOrderBookQuoteDepthHistorySnapshot` and its nested query snapshot: decode/projection/readback only; no schema changes.
- This Phase, parent E3B.36L Phase, owner inventory, `gaps.md`, and E1–E4 index.

## Acceptance Criteria

1. Decode slot 9 only from the same canonical revision-3 cut. Compare only fields represented by the DTOs to the same-cut identity/stamp; do not infer missing symbols or fields. The nested query snapshot is the exact nested object carried by the slot-9 DTO.
2. Require completed readbacks for slot 13, slot 8, and OrderBook before slot-9 projection or mutable restore. Retain existing identity, baseline, install-stamp, owner sequence, high-water, row-count, and cross-owner checks.
3. Establish the source-N/target-N+1 slot-9 immutable projection and read back quote/depth, pass/consumer, and nested-query values before issuing the separate paired mutable-owner scope.
4. Restore both mutable owners under the existing lifecycle → order-book → engine lock sequence. Read back all fields and ordered rows before attaching the pair. Use only existing `allowedQueryKinds`; do not replay consumers, queries, or events.
5. Preserve byte-sourced quote/activity reference coverage as `UNKNOWN`; local byte consistency must not establish historical source `EXACT`. Keep `lastPassStamp` equal to the last completed pass, or zero if no pass exists. A legal baseline-only quote and empty query history (`queryHighWater == -1`) remain valid.
6. Fail closed on canonical/type/revision or identity/cut mismatch; baseline, sequence, row-count, high-water, or install-stamp mismatch; nested pass→consumer→query prefix, roster, ordinal, sequence, reference-range, or quote-source high-water mismatch; unsupported consumer; pending work; incomplete/failure coverage; occupied target slots; wrong thread/target; permit replay; or readback failure.
7. Preserve source-bound raw-stamp identity/value checks. The private neutral stamp adapter is not public and cannot create a trusted raw frame or source-bound permit. `sourceStamp == null` aggregates remain incomplete.
8. Keep slot-8 and slot-9 mutable owners quarantined and public installed/access flags false. Revoke children/root/bootstrap authority, clear projections/aggregate state, and close the candidate on every success/failure outcome. No partial pair or capability escapes.
9. Do not install terminal latches or enable storage/publication. Do not claim full shared-cut proof, trusted source, exact continuation, or playability.

## Test Strategy and Expected Evidence

- Run `mvn -q -DskipTests compile` only; do not add or run tests under the current user direction.
- Obtain an independent narrow review of exact nested-object binding, `UNKNOWN` preservation, paired attach/readback, source-bound authority preservation, and all-outcome cleanup.
- Record baseline-only/empty-query, nested-prefix mismatch, permit misuse, lock interleaving, readback failure, and cleanup failure as dynamically unverified.

## Risks

Incorrect N→N+1 projection or an incomplete pair readback could mislabel source state as target state. Treating local DTO agreement as `EXACT` would overstate provenance. Releasing quarantine would bypass the remaining reconciliation gates.

## Rollback

Remove only the bytes slot-9 projection and paired mutable restore delegation, returning to the slot-13/slot-8 diagnostic route followed by candidate destruction. Preserve source-bound behavior, quarantine, terminal section, and `CareerStorageCapability.UNSUPPORTED`.

## Open Questions

No gameplay values are pending. Stop and reopen the ADR if public contracts, wire/schema revisions, lock order, source classification, quarantine, or the allowed owner scope must change.

## Implementer Boundary

Only implement slot-9 projection and paired quote/depth plus nested-query restore/readback with all-outcome cleanup. Do not add a production caller, new owner, public restore API, or candidate execution path.

## Outcome and Acceptance Results

- AC 1–3: Passed. The canonical cut keeps the nested query object identity; existing same-cut/high-water checks remain required, and projection/readback completes after slots 13, 8, and OrderBook.
- AC 4: Passed. The existing model/book paired restore reads back both mutable owners under the established lifecycle → order-book → engine lock sequence before attaching them together.
- AC 5–8: Passed. Source-bound raw-stamp identity checks remain; the bytes branch uses its private value adapter with `UNKNOWN` coverage and does not run query/event behavior. The absent raw stamp continues to prevent aggregate completion.
- AC 9: Passed. The target remains private and quarantined, authorities are revoked, projections are cleared, and the candidate is destroyed on every outcome.
- Evidence: `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings.
- Residual: No tests were added or run. Baseline-only/empty-query values, permit misuse, nested mismatch inputs, lock interleavings, and cleanup failures remain dynamically unverified. Bytes consistency does not establish historical source trust; `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable.
