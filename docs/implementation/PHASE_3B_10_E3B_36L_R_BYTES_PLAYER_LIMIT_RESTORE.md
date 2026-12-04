# Phase 3B.10 E3B.36L-R — Bytes Diagnostic Player LIMIT History Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [Bytes Diagnostic Player LIMIT History Restore ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-player-limit-history-restore) and the existing E3B.36L-R.AC4 Slice 1 source-bound decision. It does not enable Career storage, publication, or playable continuation.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-PLAYER-LIMIT-RESTORE-1`

Restore only zero-based slot 7, `PLAYER_LIMIT_ORDER/PLAYER_PRIMARY`, from the same canonical revision-3 bytes cut. Cross-check every slot-7 LIMIT FILL against slot-4 committed player-trade values, complete target readback at generation N+1, and destroy the isolated candidate on every outcome.

## In Scope

- Decode and validate only slot 7 (`CareerPlayerLimitOrderContinuationOwnerSnapshot`, wrapper revision 2 / history revision 1) from the exact canonical revision-3 cut.
- Preserve source-factory ordering and require completed diagnostic readback for identity/day, quote/analytics, RNG, slots 5/6, slot 13, slots 8/9, and slot 4 before slot 7.
- Keep source-factory prior-readback requirements distinct from the source-bound slot-7 permit's direct dependencies: slots 5, 6, and 4 only.
- Extend the existing private sealed bytes diagnostic authority/target with one single-use slot-7 child; preserve existing public permit/model signatures and all source-bound `ACTIVE`-root checks.
- Cross-check slot-7 FILL events against slot-4 committed trades using the existing value rules before restore.
- Reuse the existing model/owner/OrderBook restore and exact readback; preserve event order, legal event-sequence holes, high-waters, active mappings, and target-owned Career origin capability.
- Revoke authority, clear projections/aggregate state, and destroy the private candidate on success or failure.

## Out of Scope

- Slot 36 transaction identity, G-06, or any other owner.
- Trade replay, matching, order submission/cancellation, synthetic fills, callbacks, ticks, candidate return/seal/execute/publish, terminal-latch installation, storage, save/load, or UI.
- Changes to envelope revision 3, the 37-slot manifest, owner codecs, public APIs, source-bound restore behavior, or lock order.
- Any claim of historical source trust, complete global history, slot-36 linkage, exact continuation, or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Diagnostic Player LIMIT History Restore](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-player-limit-history-restore), adopted 2026-12-01.
- [E3B.36L-R.AC4 Slice 1](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-rac4-detached-transaction-and-player-limit-history-restore): preserve its source-bound LIMIT restore decision unchanged.
- [Bytes slot-4 committed player-trade restore](PHASE_3B_10_E3B_36L_R_BYTES_COMMITTED_PLAYER_TRADE_RESTORE.md).

## Dependencies

- Canonical revision-3 full-envelope decode and terminal-section validation.
- Completed diagnostic readback for identity/day, quote/analytics, RNG, participant accounts (slot 5), OrderBook (slot 6), bounded activity (slot 13), 36J.1 history (slot 8), 36J.2 quote/depth/query (slot 9), and committed player trades (slot 4).
- Existing AC4 Slice 1 source-bound permit, `CareerLimitHistoryFourOwnerCaptureCut` value rules, and target model/owner restore contract.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: slot-7 decode access, private bytes authority/target delegation, slot-4 FILL cross-check, source-factory restore ordering, readback, and cleanup.
- `StockMarketModel.java`: reuse `restoreCareerPlayerLimitOrderHistoryOwner(...)` and its target OrderBook/owner relationship checks under the existing lifecycle → model OrderBook → engine locks; do not change the public signature.
- `CareerPlayerLimitOrderHistoryOwner` and slot-7 DTO/codec: preserve existing source semantics, wrapper/history revisions, event order, and fields; no schema changes.
- Slot-4 committed-player-trade DTO: value lookup only; do not add transaction-identity joins.
- This Phase document only; any implementation status/index updates belong to the implementation closeout.

## Acceptance Criteria

1. Decode slot 7 only from the exact canonical revision-3 cut. Validate represented CareerId, producer identity, source generation N, day, phase, trading ticks, phase epoch, simulation tick, symbol, wrapper/history revisions, origin, coverage, high-waters, and bootstrap coverage start against the envelope and target as applicable. Do not infer absent DTO fields.
2. Require prior diagnostic readbacks in source-factory order: identity/day, quote/analytics, RNG, slots 5/6, slot 13, slots 8/9, then slot 4 before slot 7. Separately preserve the source-bound slot-7 permit's actual direct dependencies as slots 5, 6, and 4 only; slots 8/9 are not direct slot-7 permit gates.
3. For every slot-7 FILL, resolve its committed-trade producer sequence to a slot-4 trade and require matching symbol, fill quantity, and player BUY/SELL side. Duplicate committed-trade sequences, missing references, or value mismatches fail closed. Do not require every committed trade to have a LIMIT FILL; one self-trade may support distinct BUY and SELL FILL events. Preserve legal LIMIT event-sequence holes.
4. Require the target LIMIT owner is pristine, has no prepared reservations, uses the target's own Career origin capability and compatible bootstrap coverage, and belongs to the fixed player roster. The accepted AFTER_MARKET target book is empty; slot-7 historical LIMIT events may be non-empty, but its active-order map must agree with the empty target book.
5. Restore through the existing model/owner path at target generation N+1. Preserve accepted/rejected/fill/cancel event order, exact high-waters, each event field, active mappings, and the target-bootstrap coverage start. Complete existing field-by-field, active-map, and sequence readback before recording restore success. Do not copy the source origin capability or treat byte `TRUSTED_FACTORY`/`COMPLETE` values as proof of trust or global completeness.
6. Extend only the private sealed bytes diagnostic authority/target with a single-use child bound to the exact decoded slot-7 snapshot object, same cut, issuing thread, private target model and OrderBook, and N→N+1 generation. Preserve `bindTargetOrderBookFor`, `assertUsableFor`, `targetGenerationFor`, and `consumeFor` signatures. Do not fabricate a trusted source frame or issue a source-bound permit from bytes; leave the existing source-bound `ACTIVE`-root, exact-frame/snapshot, target, thread, one-use, Career-cut, and N→N+1 checks unchanged.
7. Fail closed on cut/identity, FILL reference, target/order, authority, thread, one-use, owner, high-water, overflow, or readback mismatch. Revoke child/root/bootstrap authority, clear projections/aggregate state, and close the candidate on every outcome. Partial writes are contained by destroying the isolated candidate; do not claim transactional rollback inside it.
8. Preserve the empty-history and zero-activity cases. Keep terminal handling and quarantine unchanged; do not restore slot 36, infer transaction object identity, replay trades, or enable storage/publication.

## Test Strategy and Expected Evidence

- Run `mvn -q -DskipTests compile` only; do not add or run tests under the current user direction.
- Obtain an independent narrow review of source-factory ordering versus direct permit dependencies, FILL value reconciliation, unchanged source-bound checks, owner readback, and all-outcome cleanup.
- Record malformed/cut-mismatched bytes, empty/non-empty event prefixes, FILL reference mismatch, permit/thread misuse, partial restore, cleanup failure, and lock interleavings as dynamically unverified.

## Risks

- Requiring one-to-one trade-to-FILL mapping would reject valid self-trades; allowing missing or mismatched FILL references would bypass the adopted four-owner value rule.
- Treating encoded `TRUSTED_FACTORY` or `COMPLETE` as source proof would promote untrusted bytes into authority.
- A partial owner write is safe only while the candidate remains private and is discarded; in-target rollback is not guaranteed.
- Slot 36 object identity, remaining owners, complete shared-cut/36I reconciliation, and formal durability remain unresolved gates.

## Rollback

Remove only the bytes slot-7 child/authority/target/readback and private slot-4 FILL-reference value check; return to slot-4 diagnostic restore followed by candidate destruction. Do not alter active source state or the adopted source-bound AC4 Slice 1 behavior.

## Open Questions

No gameplay values are pending. Stop and reopen the ADR before slot 36 or any other owner, a public/wire change, altered source/coverage semantics, changed LIMIT FILL linkage, changed lock/lifetime rules, candidate escape/execution, terminal-latch installation, or storage/publication.

## Implementer Boundary

Implement only slot-7 bytes decode validation, slot-4 FILL value cross-check, private one-use delegation, existing model/owner restore/readback, and cleanup. Do not modify slot 36, G-06, storage, or playable-continuation behavior. Because this slice touches player order history and OrderBook consistency, create the Worker with `model=gpt-6.1-terra`, `reasoning_effort=max`, and a separate independent Reviewer with the same explicit settings.

## Outcome and Acceptance Results

- AC 1–2: Passed. Slot 7 is decoded from the same canonical cut, validated against represented stamps/high-waters, and restored only after required diagnostic owner readbacks. Source factory order and direct permit dependencies remain distinct.
- AC 3–5: Passed. Every slot-7 FILL is linked by producer sequence to a slot-4 trade with matching symbol, quantity, and player side; legal event-sequence holes and valid self-trade BUY/SELL rows remain allowed. Existing model/owner/OrderBook validation performs target-roster, empty-active-map, full ordered event/value/high-water readback.
- AC 6–8: Passed. The single-use bytes child binds the exact DTO/cut, thread, private target/book, and N→N+1. Every outcome reaches authority revocation and the target clear/close path; no replay, slot 36, storage, or publication path was added.
- Evidence: `mvn -q -DskipTests compile` passed with exit 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run.
- Residual: Malformed/cut-mismatched bytes, empty/non-empty history runtime, FILL mismatch cases, permit/thread misuse, partial restore, cleanup failure, and lock interleavings remain dynamically unverified. `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable. Historical source trust, slot 36 linkage, storage, and playable continuation remain open.
