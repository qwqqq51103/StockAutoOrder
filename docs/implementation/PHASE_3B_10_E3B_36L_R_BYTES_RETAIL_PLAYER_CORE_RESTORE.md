# Phase 3B.10 E3B.36L-R — Bytes Retail Config, PersonalAI and Retail Core Restore

## Status

`DONE_WITH_RESIDUAL_RISK` under the adopted-with-gates ADR addendum. This Phase extends only the private canonical-bytes diagnostic and does not enable storage, publication, or playable continuation.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-RETAIL-PLAYER-CORE-RESTORE-1`

Restore and read back slots `34 → 33 → 32` from the same canonical revision-3 envelope. Continue the existing callback-safe restore sequence afterward; keep the candidate isolated and destroy it on success or failure.

## In Scope

- After TransactionHistory readback, and before MainForce/NPC plus slots 24–31 and 35, restore slot 34 Retail Strategy Config, slot 33 PersonalAI, then slot 32 Retail Core.
- Give each owner its own private one-use bytes authority child; reuse existing DTOs/codecs, model seams, and model/actor readback.
- Add each successful owner readback to subsequent diagnostic prerequisite gates.
- Update this Phase, the E3B ADR, `gaps.md`, owner inventory, and the E1–E4 progress index at closeout.

## Out of Scope

- Changes to owners outside slots 32–34 or cross-owner state derivation.
- Changes to source-bound permits/restore, public API, DTO/codec/manifest revisions, lock order, or gameplay rules.
- Career storage, save/load, seal, publish, tick, runnable continuation, playable restart, or UI.
- Claims that bytes prove source-object authenticity, same-cut authenticity, or full continuation.

## Architecture Decision Reference

- [E3B ADR](../architecture/adr-career-exact-continuation-e3b.md), addendum “Private Bytes Retail Configuration、PersonalAI 與 Retail Core 恢復（slots 34 → 33 → 32）”, `ADOPTED_WITH_GATES`.
- Existing E3B.21/.22/.24 capture decisions and private bytes diagnostic boundary.

## Dependencies

- The same canonical revision-3 envelope, private `RESTORING` candidate, and existing bytes diagnostic.
- Existing slot-5 participant accounts, slot-6 OrderBook, and all readbacks through TransactionHistory.
- AFTER_MARKET, 1,200 trading ticks, exact capture stamp, and strict order `34 → 33 → 32`.
- Slot 33 waits for slot-34 readback; slot 32 waits for slot-33 readback. Later restore order remains unchanged.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: bytes decode, private children, restore sequence, readback gates, cleanup.
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`: reuse `restoreCareerRetailStrategyConfigOwner`, `restoreCareerPersonalAIOwner`, and `restoreCareerRetailCoreOwner` without signature changes.
- Existing owner snapshots/binary codecs, restore permits, and actor restore contracts; preserve their current revisions and boundaries.
- Phase closeout plus `docs/architecture/gaps.md`, owner inventory, and E1–E4 index.

## Acceptance Criteria

1. Decode slots 34, 33, and 32 from the same canonical envelope. Validate each exact owner kind, `PRIMARY#OWNER`, revision/capability, CareerId, generation, day, phase, trading ticks, phase epoch, simulation tick, symbol, and envelope capture stamp. Missing, unknown, mismatched, or cross-cut values fail closed.
2. Restore slot 34 only after accounts, OrderBook, and existing prerequisites; require exact model config/activity and `randomTradeProb` readback.
3. Restore slot 33 only after slot 34 readback. Preserve exact `PLAYER:1`/`ACCOUNT:PLAYER:1`, PersonalAI subclass state, nullable values, complete inherited ActorState, and model/book/stock/clock context.
4. Restore slot 32 only after slot 33 readback. Require the fixed 15 unique RetailInvestor/account bindings and per-actor complete ActorState readback, preserving nullable values, cache present/absent, stale `botOrderTicks`, and profile RNG transfer latch.
5. Each private child binds the exact cut, snapshot, candidate, thread, source generation N, and checked target N+1; it is consumed once and rejects cross-owner, cut, thread, candidate, stale, or revoked use.
6. Record each readback only after the model seam returns normally, the child is consumed, and all prior readbacks succeed. Permit consumption or snapshot self-equality is not readback evidence.
7. Keep bytes `TRUSTED_FACTORY` as a DTO assertion only. Preserve source-bound authority, active-root checks, and public model signatures; do not impersonate an active root.
8. Every mismatch fails closed without defaults, normalization, cross-owner derivation, retry, or successful readback marking. Revoke all children/authority and close the candidate on every outcome, preserving primary and cleanup failures.
9. This Phase does not establish shared-cut/source proof, all-owner consistency, storage, publication, or playable continuation; it does not tick, trade, draw RNG, or run gameplay.

## Test Strategy / Expected Evidence

Per user direction, add or run no tests. Run one `mvn -q -DskipTests compile` in `StockMainAction/` and obtain one independent narrow review of ordering, dependencies, three owner readbacks, authority binding, source-bound preservation, and all-outcome cleanup. Compile does not prove lifecycle, readback, or dynamic behavior.

## Risks / Residuals

- An owner seam may partially mutate the isolated candidate before an exception; the Phase guarantees disposal, not atomic rollback.
- Actor raw config/cache must match exactly; no defaults can fill missing information.
- Wrong-thread, partial write, cleanup failure, lock interleavings, and RNG cross-binding remain dynamically unverified under compile-only scope.

## Expected Evidence

- Production compile exit code.
- Independent narrow review with no unresolved P0/P1.
- AC-to-source references for ordering, child issuance/consumption, model readback, and cleanup.
- No storage, publication, or playability claim.

## Rollback

Remove only slots 34→33→32 bytes decode, children, ordering, and readback gates. Restore the prior bytes diagnostic sequence and destroy its candidate. Preserve owner capture, DTO/codecs, model seams, source-bound permits, and prior bytes owners.

## Open Questions / Stop Conditions

No new gameplay values are open. Stop if prerequisites or owner metadata mismatch; config/cache cannot be read back exactly; actor identity/roster differs; implementation needs defaults/normalization; source-bound gates, public API, or lock order must change; or cleanup cannot keep the candidate isolated. Compile failure or unresolved P0/P1 review findings block Done.

## Implementer Boundary

Only connect slots 34→33→32 after TransactionHistory readback and before MainForce/NPC and slots 24–31/35; then continue the existing sequence. Do not modify other owners, source-bound restore/capture, model API signatures, DTO/codecs, storage, publication, or gameplay.

## Implementation Closeout

All nine acceptance criteria are satisfied by the private diagnostic path. Slots 34, 33, and 32 decode from one canonical envelope and validate the exact owner identity/stamp before candidate mutation. Independent one-use children enforce the 34→33→32 order and bind the exact cut, snapshot, candidate, thread, and source N→checked target N+1. Existing model seams restore and read back the full RetailStrategyConfig, PersonalAI parent/subclass state, and all fifteen RetailCore actor/account states. The later MainForce/NPC and owner sequence is gated on RetailCore readback. The source-bound permit branch and model signatures remain unchanged; failure cleanup revokes the authority and closes the isolated candidate.

`mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run per user direction. Malformed payloads, wrong-thread/permit misuse, partial mutation, cleanup failure, lock interleavings, and RNG cross-owner binding remain dynamically unverified. The runtime and phase files are untracked in the current worktree, limiting baseline diff attribution. The candidate is still diagnostic-only and discarded; shared-cut/source proof, candidate sealing, E3C durability, formal save/load, publication, and playable continuation remain open.
