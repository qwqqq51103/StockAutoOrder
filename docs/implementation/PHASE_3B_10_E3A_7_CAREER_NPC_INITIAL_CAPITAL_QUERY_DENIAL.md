# Phase 3B.10 E3A.7 — Career NPC initial-capital query denial

## Status

`DONE_WITH_RESIDUAL_RISK`. This child applies the adopted Career information boundary to two public NPC funding-baseline getters. Player-owned initial capital and all Legacy/Sandbox behavior remain unchanged. The targeted alias-guard test passes 3/3; independent review found no P0–P3. The test source has no reconstructable Git baseline in the dirty worktree, and this child does not close E3A.7.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_NPC_INITIAL_CAPITAL_QUERY_DENIAL`

## Goal

Prevent ordinary Career callers from reading the initial cash baselines of retail NPCs and Main Force, which are not approved Career public-market facts.

## In Scope

- Deny `getInitialRetailCash()` and `getInitialMainForceCash()` on the constructor-fixed Career information route before returning their fields.
- Preserve `getInitialPersonalCash()` for the player's own account.
- Verify Legacy and News Sandbox keep their existing getter values.
- Update the E3A.7 ADR, owner inventory, raw-information parent, and `gaps.md`.

## Out of Scope

- Changing any initial-capital values, actor initialization, profit calculations, trading, or account state.
- Designing a public competitor portfolio/wealth display or new Career DTO.
- Career startup, persistence, E3B/E3C, E4, or UI.

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`, “公開市場、玩家私人與可信內部分界”: NPC portfolio/owner data is not a Career public query; an unapproved fact remains unavailable.
- `docs/gdd/01-core-positioning.md`: the player has no more true information than other market participants.
- The adopted E3A.7 public-information rules do not include these NPC starting-cash baselines.

## Dependencies

- `isCareerInformationRestricted()` uses the constructor-fixed Career information route.
- The only current production caller of `getInitialRetailCash()` is the legacy Controller profit-chart path; the Career Controller is not an eligible Career consumer. No production caller was found for `getInitialMainForceCash()`.
- `getInitialPersonalCash()` describes the player, not an NPC, and remains available.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java`
- This Phase and linked E3A.7 architecture/gap documents.
- No account, actor initialization, chart calculation, or UI changes.

## Acceptance Criteria

1. Career calls to `getInitialRetailCash()` and `getInitialMainForceCash()` throw `IllegalStateException` before returning NPC funding values.
2. Career `getInitialPersonalCash()` remains available and unchanged.
3. Legacy and News Sandbox retain their existing retail/Main Force starting-cash values.
4. No Career public portfolio query, startup, persistence, or UI path is added.

## Test Strategy

- Run only `mvn -q -Dtest=StockMarketModelCareerAliasGuardTest test`.
- Do not run the full Maven suite or UI.
- Assert Career denial for the two NPC values, retained player-only value, and existing Legacy/News Sandbox values.

## Expected Evidence

- Career denial and non-Career compatibility assertions.
- Targeted alias-guard test result, scoped whitespace check, and independent review.

## Risks

- Direct Career callers that previously read these values will receive `IllegalStateException`; the current Career Controller is not enabled and no production Career consumer was found.
- This denies two baseline queries only; it does not define a Career public wealth or ranking projection.
- The shared alias-guard test source is untracked in the broad dirty worktree, so Git cannot reconstruct its original baseline.

## Rollback

Remove only the two Career guards and their assertions/docs. This reopens a Career NPC-funding query and must not be described as closing E3A.7 Gate A/B.

## Open Questions

- None for this fail-closed query boundary. Any future Career disclosure of NPC starting capital requires an explicit public-information contract.

## Implementer Boundary

Modify only the two named getters, the targeted alias-guard test, and linked architecture/gap records. Do not change NPC budgets, player cash, account state, chart/UI behavior, persistence, or unrelated getters.

## Implementation Evidence

- `getInitialRetailCash()` and `getInitialMainForceCash()` reject the fixed Career route before returning their NPC values. `getInitialPersonalCash()` remains available.
- `StockMarketModelCareerAliasGuardTest` verifies Career denial plus the unchanged Legacy/News Sandbox values.
- `mvn -q -Dtest=StockMarketModelCareerAliasGuardTest test`: **3/3 PASS**.
- Independent review: no P0–P3 findings; review was limited to this getter boundary and the recorded callsite/test evidence.
