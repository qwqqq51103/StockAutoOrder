# Phase 3B.10 E3A.7 Gate A：Career market inventory aggregate denial

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-13). The public Career query rejects before participant-account reads, and the private Career audit path plus Legacy/Sandbox compatibility passed focused runtime acceptance.

## Phase ID and Goal

- **Phase ID:** `PHASE_3B_10_E3A_7_CAREER_MARKET_INVENTORY_AGGREGATE_DENIAL`
- **Goal:** Prevent ordinary Career callers from querying the aggregate shares held across NPC and player accounts while preserving the model's private inventory-conservation audit and Legacy/Sandbox behavior.

## In Scope

- Make `StockMarketModel.calculateMarketInventory()` reject the fixed Career information route before reading any actor or account.
- Keep the existing calculation behind a private model-owned helper used by the internal Career `validateMarketInventory()` audit; preserve virtual public dispatch for Legacy/Sandbox audit calls.
- Preserve the result and audit behavior for Legacy/Sandbox and detached non-Career models.
- Record the narrow boundary in the E3A.7 ADR, owner inventory, parent Phase, and `docs/architecture/gaps.md`.

## Out of Scope

- Changing inventory conservation, account totals, initialization values, or audit wording.
- Adding a public market-inventory fact or an NPC wealth projection.
- Changing other actor/account getters, UI, Career launch, save/load, E3B/E3C, or E4.

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md), public-market/player-private/trusted-internal separation.
- [E3A capture and strict-storage gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md), active-owner inventory remains open and Career persistence remains fail closed.
- [Career continuation owner/mutation inventory](../architecture/career-continuation-owner-inventory.md).

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` is the constructor-fixed Career route.
- `validateMarketInventory()` is the only production callsite of the public aggregate method; it uses the private helper only on Career and preserves the public virtual call on other routes.
- Existing Legacy/Sandbox callers may continue using `calculateMarketInventory()`.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerMarketInventoryAggregateAcceptanceTest.java`
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- `docs/architecture/gaps.md`

## Acceptance Criteria

1. A Career call to `calculateMarketInventory()` throws `IllegalStateException` before any participant/account read.
2. `validateMarketInventory()` continues to compute and log the same internal inventory audit through a private helper on Career; Legacy/Sandbox continue using the prior virtual public call path.
3. Legacy/Sandbox calls retain the prior aggregate value and audit decomposition.
4. No new public inventory/wealth query is introduced; no Career startup or persistence path is enabled.

## Test Strategy

- Compile production sources and perform a scoped caller/source check.
- Focused acceptance covers the Career reject-before-owner-read boundary, the internal Career audit path, Legacy virtual public dispatch/value, and Sandbox aggregate value/audit path.
- Run only `StockMarketModelCareerMarketInventoryAggregateAcceptanceTest`; do not run the full suite or UI for this slice.

## Expected Evidence

- Guard ordering before the private calculation is entered.
- Production callsite search showing only the internal audit uses the private helper and no Career production consumer depends on the public getter.
- Production compile output and scoped diff/whitespace inspection.
- `StockMarketModelCareerMarketInventoryAggregateAcceptanceTest`: 2/2 passed.
- Independent Reviewer: PASS, no unresolved P0/P1. The initial review's ADR status mismatch was corrected and re-reviewed.

## Acceptance Results

1. **PASS** — Career `calculateMarketInventory()` throws the fixed `IllegalStateException` while the first owner reference is deliberately null; the guard wins before the private calculation can dereference it. Source ordering confirms this precedes all participant/account reads.
2. **PASS** — `validateMarketInventory()` completes on Career via the private helper. On Legacy, a tracking subclass confirms validation still dispatches virtually through the public method; Sandbox audit invocation also completes.
3. **PASS** — Legacy and Sandbox aggregate values remain `650,000`; both audit invocations complete without changing the existing calculation or audit body.
4. **PASS** — No new public query, Career startup, or persistence route was added.

## Risks

- A future internal Career subsystem must not call the public method as a trusted shortcut; it must use a dedicated private model path or approved typed projection.
- The Career Controller remains independently gated; this change does not make its constructor or UI Career-compatible.

## Rollback

Revert only the Career guard and helper split together. If reverted, mark this alias open again and keep Career access to any consumer that could reveal aggregate actor holdings disabled.

## Open Questions

- None. This applies the already adopted rule that Career queries expose approved public facts and player-private facts, not participant portfolio aggregates.

## Implementer Boundary

- Only change `StockMarketModel`'s inventory query and internal audit call plus the linked progress documents.
- Do not change account calculations, audit schema, public market facts, player projections, save format, Career startup, or UI.

## Implementation Evidence

- `calculateMarketInventory()` now rejects the fixed Career route before reading participant accounts.
- Career `validateMarketInventory()` uses the same calculation through a private helper; Legacy/Sandbox retain the prior public virtual call path and logging body.
- No production subclasses of `StockMarketModel` or production callers of `calculateMarketInventory()` were found in the repository search.
- `mvn -q -DskipTests compile` passed.
- Production source search found `validateMarketInventory()` as the only production callsite of the public query, and no other production consumer. On Career it uses the private helper; the public method itself delegates to that helper only after its Career guard.
- `git diff --check` reported no whitespace errors; Git emitted only its normal LF-to-CRLF notice for the pre-existing `gaps.md` line-ending style.
- `mvn -q '-Dtest=StockMarketModelCareerMarketInventoryAggregateAcceptanceTest' test`: 2/2 passed.
- Independent Reviewer confirmed the new test's null-owner sentinel, Career private audit, Legacy virtual dispatch, and Sandbox value/audit evidence; no unresolved P0/P1 remains.
- No full Maven suite or UI work was included.
