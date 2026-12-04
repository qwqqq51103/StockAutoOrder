# Phase 3B.10 E3B.36L-R — Bytes Diagnostic NPC Decision Owners

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [Bytes Diagnostic NPC Decision Owners ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-npc-decision-owners-slots-19-21). It adds only a private diagnostic restore and does not enable Career continuation or playability.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-NPC-DECISIONS-RESTORE-1`

After slot 36 readback, restore and read back the three adjacent decision owners in dependency order: slot 19 Main Force, slot 20 Market Maker, and slot 21 Noise Trader. Cross-check slot 12's disabled Event/News policy without restoring or marking it consumed. Destroy the quarantined candidate on every outcome.

## In Scope

- Decode only slots 19, 20, and 21 from the same canonical revision-3 envelope and validate their revision-1 DTOs and actual identity/stamp fields.
- Decode slot 12 for a value-only disabled-policy cross-check; do not issue a slot-12 permit or record a slot-12 readback.
- Add private one-use bytes authority children and target readback for slots 19 → 20 → 21 after existing bytes readback through slot 36.
- Reuse the existing `StockMarketModel` restore methods, codec round-trips, writer fences, Career logical clock, locks, fixed actor/account rosters, and model-owned state comparisons.
- Bind slot 21 to the exact participant-account DTO already restored from slot 5.
- Record each owner as read back only after its model restore returns successfully; clear children and candidate through the existing cleanup path.

## Out of Scope

- Slot 18 actor-order-age restoration; research, close, intelligence, retail, G-06, or any other intermediate/following owner.
- Claiming complete source-factory ordering or restoring omitted owners.
- Installing a terminal latch, sealing, ticking, executing decisions/trades/callbacks, returning/publishing the candidate, or enabling storage/save/load.
- Changing source-bound permits/checks, public API, DTO/wire/manifest revisions, lock order, Event/News behavior, or Legacy/Sandbox behavior.
- Treating bytes `TRUSTED_FACTORY`, the slot-12 check, or partial target readbacks as trusted source proof, full shared-cut proof, exact continuation, or playability.

## Architecture Decision Reference

- [E3B.36L-R Bytes Diagnostic NPC Decision Owners (Slots 19–21)](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-npc-decision-owners-slots-19-21), adopted 2026-12-02.
- Existing E3B.R2 Event/News disabled-policy owner decision and source-bound restore seams.

## Dependencies

- Existing canonical revision-3 bytes path and all prior private readbacks through slot 36, including identity/day, accounts, OrderBook, and player trade/LIMIT/transaction history.
- Existing fixed target roster, CareerLogicalClock, account writer-fence, and the three model restore/readback methods.
- Slot-12 DTO fields available for policy value comparison only; no inference of fields absent from that DTO.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: decoded cut validation, bytes authority/child scopes, slot 12 check, ordered restore/readback, and cleanup.
- Existing `StockMarketModel` restore methods for Main Force, Market Maker, and Noise Trader remain unchanged; their model readback remains the evidence source.
- This Phase, the E3B ADR, `gaps.md`, owner inventory, and the E1–E4 status index receive closeout evidence.

## Acceptance Criteria

1. Read slots 19–21 from the same canonical revision-3 envelope and fixed 37-slot manifest; no codec or wire revision changes.
2. Validate slot 12's actual DTO values for Career ID, generation, day, phase, logical tick, producer/policy identity, and disabled Event/News state. Reject incompatible policy bytes. Keep slot 12 cross-check-only and do not mark it restored.
3. Restore only in direct dependency order 19 → 20 → 21 after slot 36 readback. Do not claim the intervening source-factory owners were restored or consumed.
4. Each private child binds its exact snapshot, candidate model, issuing thread, and target generation N+1. Preserve each source-bound guard; slot 21 also binds the exact slot-5 account snapshot.
5. Slot 19 restores the fixed `MAIN_FORCE:1` state through the existing model path. Record the owner readback only after exact model comparison succeeds. Keep the resulting empty order-age map explicitly incomplete because slot 18 remains unrestored; never execute the candidate.
6. Slot 20 restores and reads back all five Market Maker actors, ordinals, participant/account bindings, model and Career clock links, and stored decision values through the existing model path.
7. Slot 21 restores and reads back all eight Noise Trader actors and stored model/actor settings using the exact account snapshot; do not recompute values or add defaults.
8. Any cut, DTO, disabled-policy, roster, account fence, clock, permit, or model readback mismatch fails closed. On success or failure, revoke all new children/authority and destroy the private candidate.
9. Keep omitted owners and source coverage unknown/incomplete. Do not install a terminal latch, execute or expose the candidate, or claim exact continuation/playability.

## Test Strategy

Per current user direction, add or run no tests. Run only `mvn -q -DskipTests compile` in `StockMainAction/` and request one independent narrow review of slot-12 value checks, dependency order, permit binding, actor/account roster readbacks, slot-18 residual, source-bound checks, and cleanup.

## Expected Evidence

- Production compile exits 0.
- Independent narrow review result, with any P0–P3 findings or `PASS_WITH_RESIDUAL` and specific residuals.
- Current source references and documentation closeout; no baseline-diff claim for the untracked runtime source.

## Risks and Residuals

- Slots 19–21 are restored ahead of omitted source-factory intermediates; the candidate is diagnostic only and remains unusable.
- Slot 19 sets Main Force order-age state empty; this is not the source value while slot 18 is unrestored. Slot 18 requires a later decision/Phase after slot 19.
- A later actor restore can fail after earlier private candidate state was changed; containment is whole-candidate destruction, not per-owner rollback.
- Malformed DTOs, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified under the compile-only scope.

## Implementation Closeout

- **Acceptance:** AC1–AC9 are implemented in the private bytes route. Slots 19 → 20 → 21 restore after slot 36 and each readback is recorded only after the existing model restore succeeds. Slot 12 remains a value-only disabled-policy check; slot 21 binds the exact slot-5 DTO.
- **Evidence:** `mvn -q -DskipTests compile` exited 0. No tests were added or run. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings.
- **Residual boundary:** The candidate is destroyed on success or failure. Slot 18 remains unrestored, so the Main Force order-age map is incomplete. Dynamic malformed-input, permit/thread misuse, cleanup, and lock-interleaving behavior remain unverified; the runtime file was already untracked, so full baseline-diff attribution is unavailable.
- **Playable status:** This private restore slice does not establish trusted source, complete continuation, storage, or playable restart. `CareerStorageCapability` remains `UNSUPPORTED`.

## Rollback

Remove only the bytes slots-19–21 decode/restore delegation, their private permit/readback state, and slot-12 cross-check, returning to candidate destruction after slot 36. Preserve existing source-bound helpers, model APIs, and DTO codecs.

## Open Questions

None for this private diagnostic slice. Slot 18, remaining owners, source trust, full shared-cut proof, terminal continuation, durability, formal storage, and publication remain separate work.

## Implementer Boundary

Only implement the private bytes slots-19–21 restore/readback and slot-12 disabled-policy cross-check. Do not change source-bound restores or expand to other owners. No tests.
