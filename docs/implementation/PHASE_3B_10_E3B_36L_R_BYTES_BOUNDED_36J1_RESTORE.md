# Phase 3B.10 E3B.36L-R — Bytes Bounded Activity and 36J.1 History

## Status

`DONE_WITH_RESIDUAL_RISK`. This child Phase follows the adopted [bounded activity and 36J.1 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-bounded-activity-and-36j1-history). It restores only slot 13 bounded activity and slot 8 quarantined mutable history. Slot 9 is decoded for cross-checks only. No storage, publication, or playable continuation is enabled.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-BOUNDED-36J1-RESTORE-1`

Extend the existing revision-3 isolated diagnostic restore with bounded market activity (slot 13) and its dependent 36J.1 public activity history (slot 8), preserving the private N→N+1 projection stage and restore-only quarantine. Destroy the target and clear projections on every outcome.

## In Scope

- Decode slots 13, 8, and 9 from the same canonical envelope cut. Slot 9 is cross-check-only and is not restored.
- Compare only stamp/identity fields actually present in each DTO; preserve `UNKNOWN`/`INCOMPLETE` reference coverage without upgrading it.
- Reuse the existing bounded-source checks for high-water, baseline, contiguous post-baseline prefix, and sequence-plus-complete-value correspondence.
- After OrderBook readback, restore slot 13 and read back its bounded FIFO/counters; establish and read back the slot-8 source-N/target-N+1 immutable projection; then restore/read back the quarantined slot-8 mutable owner under a separate one-use child scope.
- Preserve `careerPublicActivityHistoryInstalled == false`, restore-only quarantine, and all existing source-bound authority checks.
- Clear bytes-owned projection/aggregate state before closing the model on success or failure.

## Out of Scope

- Slot 9 mutable quote/depth/query restoration; all other owners.
- Quarantine removal, live activity query, candidate sealing/return/execution, ticks, scheduler, callbacks, terminal-latch installation, storage, save/load, disk I/O, publication, or UI.
- Any claim of full shared-cut/receipt proof, trusted source, exact continuation, or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Bounded Activity and 36J.1 History](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-bounded-activity-and-36j1-history).
- [Account and OrderBook restore](PHASE_3B_10_E3B_36L_R_BYTES_ACCOUNTS_ORDERBOOK_RESTORE.md).

## Dependencies

- Canonical revision-3 envelope and existing identity/day → quote/analytics → RNG → accounts → OrderBook readbacks.
- Existing bounded activity, projection, and quarantined mutable history restore contracts.
- Slot 13, slot 8, and slot 9 typed DTOs/codecs.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: bytes cut/authority, bounded restore, private projection, mutable owner restore, and cleanup.
- `StockMarketModel.java` and `OrderBook.java`: reuse existing bounded, projection, and quarantined-owner methods; no public signature changes.
- `CareerPublicMarketActivityOwnerSnapshot` (slot 13), `CareerOrderBookPublicActivityHistorySnapshot` (slot 8), and `CareerOrderBookQuoteDepthHistorySnapshot` (slot 9): decode/cross-check only; no schema changes.
- This Phase, parent E3B.36L Phase, owner inventory, `gaps.md`, and E1–E4 index.

## Acceptance Criteria

1. Preserve revision 3, the fixed 37-slot manifest, codec revisions, public APIs, lock order, and source-bound checks. Restore only slots 13 and 8; slot 9 is never installed.
2. Compare each DTO's actual CareerId, generation, day, phase, trading ticks, phase epoch, and simulation tick against the same envelope cut. Do not infer symbols from DTOs without symbol fields.
3. Require the existing bounded-source correspondence: slot-8 source and owner high-water equal slot-13 latest sequence; baseline ≤ latest; slot-8 post-baseline prefix is contiguous; slot-13 retained post-baseline events match slot 8 by sequence and complete event value; slot-9 baseline activity sequence equals slot-8 baseline and slot-9 activity high-water equals slot-13 latest.
4. Require slot 8 and slot 9 to meet their existing `POST_INSTALL_PREFIX`, `COMPLETE`, and zero-pending conditions. Any missing/contradictory stamp, sequence, event, or required coverage fails closed. Do not synthesize pre-baseline links or upgrade `UNKNOWN`.
5. After OrderBook readback, restore slot 13 and read back bounded FIFO/counters. Establish slot-8 projection from source generation N to target generation N+1 and read back its complete ordered prefix before separately restoring the mutable slot-8 owner.
6. Keep the mutable owner quarantined at N+1; `careerPublicActivityHistoryInstalled == false`. Preserve restore-only rejection of prepare/prepareBatch, ordinary owner snapshot, bounded public-activity frame access, and live Career activity stamp scope.
7. Use only private source-free authority bound to the canonical DTO cut, target, thread, generations, and one-use child scopes. Projection stamp adapters remain private to the bytes target and cannot create source-bound permits. Never create a trusted raw frame or mark a partial owner aggregate complete.
8. Revoke all child/root/bootstrap authority on every outcome. Clear projection/aggregate state before closing the target model. No target, handle, or capability escapes.
9. Do not install terminal latches, restore slot 9, connect other owners, or enable storage/publication. Do not claim full continuation or playability.

## Test Strategy and Expected Evidence

- Run `mvn -q -DskipTests compile` only; under current user direction, do not add or run tests.
- Obtain an independent narrow source review of shared-cut/value matching, bounded/projection/mutable order, quarantine, source-bound preservation, and all-outcome cleanup.
- Record dynamic empty/non-empty prefix, high-water/event mismatch, permit/thread misuse, quarantine bypass, cleanup failure, and lock interleavings as unverified.

## Risks

- Incorrectly linking bounded events to 36J.1 history can overstate evidence coverage.
- Releasing quarantine or misbinding N→N+1 can expose source-generation history as current target history.
- Byte-to-byte consistency does not prove historical source authority or global receipt completeness.

## Rollback

Remove the bytes-only slot-13/slot-8 branches and private projection support, returning to the existing account/OrderBook diagnostic restore followed by immediate destruction. Preserve the source-bound path, revision-3 terminal section, and `CareerStorageCapability.UNSUPPORTED`.

## Open Questions

No gameplay value is unresolved. Stop and reopen the ADR if slot 9 restoration, quarantine removal, a public contract, wire change, or lock-order change becomes necessary.

## Implementer Boundary

Only implement slots 13/8 source-free restore, slot-9 cross-check, N→N+1 projection readback, quarantine, and cleanup. Do not add another candidate flow or public restore API.

## Outcome and Acceptance Results

- AC 1–4: Passed by the shared-cut validation before target creation; slot 9 is checked but never installed.
- AC 5–6: Passed by the ordered bounded restore/readback → slot-8 projection → quarantined mutable-owner restore/readback route; the Career public-activity installed flag remains false.
- AC 7–8: Passed by private one-use source-free child scopes and unconditional authority revocation, projection clearing, and candidate close. The existing source-bound route and `ACTIVE` checks remain separate.
- AC 9: Passed; this diagnostic path does not install terminal latches, enable storage/publication, or return a candidate.
- Evidence: `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings.
- Residual: No tests were added or run. Wrong-thread/target and permit misuse, deliberately mismatched high-water/event payloads, quarantine bypass, cleanup failures, and lock interleavings remain dynamically unverified. The bytes cut proves value consistency only, not historical source trust. `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable.
