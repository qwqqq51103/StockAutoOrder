# E3B.36K.2 — Career Raw Owner Capture Completion

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23)

Production compile passed. Independent review `PASS_WITH_RESIDUAL`; the initial P1 on custom owner aliases was fixed by deriving manifest keys from each snapshot's owner/producer metadata. The daily-close key now also comes from its snapshot metadata. No tests were added or run.

## Goal

Extend the private 36K.1 raw candidate so every currently inventoried non-ephemeral Career owner has a detached snapshot captured under the same root/model admission.

The result remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; this phase does not prove bootstrap coverage, exact cross-owner source continuity, or storage eligibility.

## In Scope

- Reuse the root-owned owner capture routes inside the existing candidate admission through a private, thread-scoped capture context. The context is active only while the outer root/model lifecycle lock is already held and is removed in `finally`.
- Capture remaining owner-only snapshots for RNG, event/news policy, OrderBook activity state, market analytics/quote, identity/day, daily close summaries, transaction history, order age, and every current actor/strategy owner family.
- Preserve owner keys and detached raw snapshots in the private candidate; reject duplicate keys or any owner capture failure.
- Keep all original owner snapshot coverage and source metadata; do not infer missing state.

## Out of Scope

- Bootstrap no-gap proof, source/reference reconciliation across every owner, 36J.3B all-actor observation provenance, quote/depth compaction, capacity proof, persistence, restore/publish, and UI.
- Changes to player/NPC decisions, market execution, Legacy, or Sandbox.

## Architecture Decision Reference

Reuse the adopted E3B exact-continuation ADR and 36K.1. The private capture context reuses one existing root/model lifecycle admission and introduces no new public API, owner authority, or persistence contract.

## Dependencies

- E3B.36A–36K.1 and current `career-continuation-owner-inventory.md`.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: scoped same-admission route and private raw owner entries.
- `PHASE_3B_10_E3B_36K_2_CAREER_RAW_OWNER_COMPLETION.md`, owner inventory, gaps, and E1–E4 progress.
- No save/load schema or storage capability changes.

## Acceptance Criteria

1. Every non-ephemeral owner currently listed in the inventory is represented once in the candidate, including fixed actor and strategy slots; duplicate or missing owner keys reject capture.
2. All owner snapshots are captured while the same outer root and model lifecycle admission is held; wrapper routes do not create separate timestamp-only captures or admit a second root/model lifecycle.
3. Existing one-use owner permits are revoked in `finally`; owner pending, failure, `IN_DOUBT`, or frozen gates continue to reject the candidate.
4. Candidate data remains detached raw snapshots; unknown source/bootstrap/reference coverage is preserved as unknown and is not upgraded from tick/time equality.
5. Overall coverage remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`, and persistence remains unauthorized.
6. Existing owner capture APIs and Legacy/Sandbox behavior remain unchanged.

## Verification Strategy

- One production compile and independent narrow source review of the scoped admission, candidate owner manifest, permit revocation, and fail-closed behavior.
- No tests are added or run, per the user's instruction to keep validation narrow.

## Risks

- The scoped re-entry route must be impossible to activate outside the private raw candidate capture and must always be cleared on exceptions.
- This phase captures owners but does not prove bootstrap completeness or semantic cross-owner continuity.
- Runtime lock/failure interleavings and dynamic owner-capture failures were not exercised.

## Rollback

Disable the private raw candidate route and remove the scoped capture context. Existing owner capture APIs and live market state remain unchanged.

## Stop Conditions

Stop if a wrapper can execute without the active outer admission, if any owner route needs a new authority/lock order, if a fixed slot is unaccounted for, or if a required owner is pending/frozen/uncapturable.

## Implementer Boundary

Only the private raw candidate owner manifest and same-admission owner capture path, plus the listed progress documents. Do not add persistence, compaction, gameplay behavior, or UI.
