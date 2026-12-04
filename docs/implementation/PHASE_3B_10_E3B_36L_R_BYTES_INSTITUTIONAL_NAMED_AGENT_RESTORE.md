# Phase 3B.10 E3B.36L-R — Bytes Diagnostic Institutional Core and NamedAgent Restore

## Status

`DONE_WITH_RESIDUAL_RISK`. This Phase follows the adopted [Slots 22–23 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-institutional-core-and-named-agent-runtime-owners-slots-22-23). It adds only private diagnostic restore/readback and does not enable Career continuation or playability.

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-INSTITUTIONAL-NAMED-AGENT-RESTORE-1`

Restore and read back fixed manifest slots 22 → 23 (Institutional Core → NamedAgentRuntime) in the existing bytes-only candidate. Destroy the quarantined candidate on every outcome.

## In Scope

- Decode slots 22 and 23 from the same canonical revision-3 cut and validate their owner identity, revisions, capabilities, stamps, and AFTER_MARKET cut.
- Add private one-use bytes authority children and target readbacks in direct dependency order.
- Reuse existing model restore APIs, owner codecs, fixed rosters, account fences, clock links, and exact readbacks.
- Bind both owners to the exact slot-5 participant-account DTO already restored/read back.
- Preserve slot 23 cadence refresh behavior; keep later cadence/tactical owners out of scope and after slot 23 in later work.

## Out of Scope

- Slots 24–26, later tactical/cadence/risk/misread owners, source-factory intermediate reconciliation, and any new gameplay rules/values.
- Changes to DTOs/codecs, public API, source-bound permits, locks, wire, fixed manifest, Event/News, Legacy/Sandbox, Career storage, publication, or UI.
- Candidate sealing/release, decision execution, tick, matching, callback, save/load, or a playability claim.

## Architecture Decision Reference

- [E3B.36L-R Bytes Diagnostic Institutional Core and NamedAgentRuntime Owners (Slots 22–23)](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-institutional-core-and-named-agent-runtime-owners-slots-22-23), adopted 2026-12-02.
- Existing source-bound detached-restore ADR and the actor order-age / NPC decision bytes addenda.

## Dependencies

- The same canonical revision-3 cut and successful existing bytes readbacks through slot 18.
- Slot 21 Noise Trader decision, slot 5 participant accounts, and slot 6 OrderBook already restored and read back.
- Existing target account writer fences, Career logical clock, fixed Institutional/NamedAgent actor rosters, and model restore/readback APIs.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: decoded cut validation, bytes authority/child scopes, ordered restore/readback, and cleanup.
- Existing `StockMarketModel` Institutional Core and NamedAgentRuntime restore methods remain unchanged.
- No changes to owner snapshot/codec, public permit signatures, envelope revision, 37-slot manifest, or storage capability.

## Acceptance Criteria

1. Decode slots 22 and 23 only from the same canonical envelope. Preserve `UNKNOWN_UNPROVEN` / `INCOMPLETE`; encoded `TRUSTED_FACTORY` is not source trust.
2. Restore slot 22 only after slots 21, 5, and 6 have completed their required consumption and target readback. Require exact target, thread, snapshot, and generation N+1.
3. Use the existing model path to restore and read back all seven Institutional actors with their fixed participant/account/model/book/stock bindings.
4. Restore slot 23 only after slot 22, slot 5, and slot 6 readbacks. Require exact target, thread, snapshot, and generation N+1.
5. Use the existing model path to restore and read back all four NamedAgent runtimes and their target roster/account/actor/Goal bindings. Do not recompute owner values.
6. Keep source-bound permit checks unchanged. Any cut, stamp, roster, account-fence, permit, or model readback mismatch fails closed.
7. Record each target owner only after its model restore returns successfully. Revoke all new children/authority and destroy the private candidate on success or failure.
8. Treat slot 23 `refreshCadenceMode()` effects as incomplete until later callback-sensitive owners restore in the adopted order. Slot 25 must validate its Goal handoff against slot 23 `goalAwarePath`; no consistency is presumed.
9. Do not seal, execute, tick, match, callback, publish, store, or expose the candidate; do not claim trusted source, complete continuation, or playability.

## Test Strategy

Per current user direction, add or run no tests. Run only `mvn -q -DskipTests compile` in `StockMainAction/` and request one independent narrow review of direct dependencies, slot 22/23 ordering, source-bound guard preservation, fixed rosters/account bindings, cadence side effects, and candidate cleanup.

## Expected Evidence

- Production compile exits 0.
- Independent narrow review result with P0–P3 findings or `PASS_WITH_RESIDUAL` and specific residuals.
- Source references and documentation closeout; no baseline-diff claim for the untracked runtime source.

## Risks and Residuals

- Slot 23 can refresh cadence/tactical ownership before later owners are restored. The candidate stays inert and disposable; later owner work must follow the adopted order.
- If slot 23 fails after slot 22 mutation, containment is candidate destruction, not per-owner rollback.
- Malformed DTOs, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified under compile-only validation.
- These owners do not prove trusted source or complete shared-cut consistency; the candidate remains unusable.

## Rollback

Remove only the private slots-22/23 bytes decode/restore calls, authority state, and readbacks, returning to candidate destruction after slot 18. Preserve existing source-bound helpers, model APIs, codecs, and prior bytes scopes.

## Open Questions

None. No gameplay values are introduced. Later Belief/Goal handoff constraints remain explicit requirements for their own Phase.

## Implementer Boundary

Only implement private bytes slots-22/23 restore/readback in `GameSessionRuntime.java`. Do not modify model restore APIs, owner snapshots/codecs, public/source-bound routes, or any following owner. No tests.

## Implementation Closeout

- Implemented same-cut byte decode, private one-use authority, exact account-DTO binding, ordered slot 22 → 23 model restore, and target readbacks. Existing source-bound routes and model APIs remain unchanged.
- `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`; no P0–P3 findings. No tests were added or run, per user direction.
- Residual: slot 23 cadence refresh can reset Kevin cadence or tactical ownership; later cadence/tactical owners and slot 25 Goal-handoff agreement remain incomplete. Malformed values, permit/thread misuse, cleanup failure, and lock interleavings were not dynamically exercised. `GameSessionRuntime.java` is untracked, so complete baseline-diff attribution is unavailable.
- The quarantined bytes candidate is still destroyed on every outcome. Source trust, full shared-cut reconciliation, formal Career storage, publication, and playable continuation remain open.
