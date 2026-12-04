# Phase 3B.10 E3A.7 — Career Elite AI status and count query denial

## Status

`DONE_WITH_RESIDUAL_RISK`. Both Elite AI getters are guarded; the two targeted test classes pass 9/9, and independent review found no P0–P3 findings. This is a narrow Gate B query closure under the adopted E3A.7 Career information boundary; it introduces no product values or new public projection.

## Phase ID and Goal

- **Phase ID:** `3B.10E3A.7-CAREER-ELITE-AI-STATUS-QUERY-DENIAL`
- **Goal:** Prevent a caller holding a Career model from reading the legacy Elite AI count or provider/status text while preserving GENERAL, Legacy, Sandbox, and detached RESTORING behavior.

## In Scope

- Make `StockMarketModel.getEliteBotCount()` and `getEliteAiStatus()` reject the immutable `isCareerInformationRestricted()` route before reading or returning their values.
- Extend the existing `StockMarketModelCareerAliasGuardTest` with Career-denial assertions and non-Career compatibility assertions.
- Update the E3A.7 ADR, Career continuation owner inventory, raw-information parent Phase, `gaps.md`, and this child Phase with the caller audit and evidence.

## Out of Scope

- Changing Elite bot activation, count, providers, strategies, RNG, persistence representation, UI, Controller callbacks, or player-facing roster rules.
- Migrating or enabling the Career Controller. Its only `getEliteAiStatus()` consumer already returns on the fixed Career route before the status read.
- Closing other model aliases or declaring E3A.7 Gate A/B, E3, E4, or Career play complete.

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md), including the rule that Career player-visible output is limited to approved public facts, the player's own trading state, and safe errors.
- [E3A.7 raw information boundary parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md), Gate B query-denial requirement.
- No Architecture Gate is reopened: this closes two existing model queries without changing ownership, persistence, or information contracts.

## Current-State Evidence

- `getEliteAiStatus()` returns whether Elite opponents are enabled, the count, and whether they use local adaptive AI or the OpenAI provider. The only production consumer is `StockMarketController.updateCompetition()`, which returns for Career before calling this getter; Career Controller construction is already denied.
- `getEliteBotCount()` returns the model-owned Elite count. Repository production code has no direct caller of this model getter; snapshot/restore code uses detached/general routes and must retain behavior.
- Both methods currently lack a direct Career guard. A caller holding a result from `createCareerSession()` can invoke them.

## Dependencies

- E3A.7's seven public-information rules have been adopted.
- The immutable Career route accessor `isCareerInformationRestricted()` is already present.
- Career Controller callback and construction gates remain closed; this Phase does not remove them.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java`
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- This child Phase.
- Contract: Career direct calls throw a fixed `IllegalStateException`; other routes keep their exact existing values and dispatch.

## Acceptance Criteria

1. Both getters check the immutable Career route before reading the Elite count/list/provider and throw a fixed, non-sensitive `IllegalStateException` for Career.
2. GENERAL, Legacy, Sandbox, and detached RESTORING routes retain their existing count/status values and public method signatures.
3. `StockMarketController.updateCompetition()` remains unchanged and still returns before reading Career NPC standings or Elite status.
4. No AI configuration, RNG, NPC behavior, persistence, UI, or other query alias changes.
5. The child Phase and current owner/gap records do not overstate completion of E3A.7 or Career play.

## Test Strategy

- Extend `StockMarketModelCareerAliasGuardTest` to assert Career denial for both getters and retain expected default values in Legacy and News Sandbox.
- Run only `StockMarketModelCareerAliasGuardTest` and `GameSessionSnapshotRestoreTest`; the latter preserves the detached restore Elite-count route.
- Run a bounded production caller scan and scoped `git diff --check`. Do not run the full suite or UI.

## Expected Evidence

- Source evidence for both fixed-route checks and the existing Controller early return.
- Targeted test result for Career denial and Legacy/Sandbox/RESTORING compatibility.
- Caller scan, scoped diff check, and independent Reviewer result.

## Risks

- A direct Career caller will now receive an exception; the only current production status consumer is already outside the Career path.
- The count/status values remain available to non-Career callers as before; this child does not revise Elite AI behavior or roster visibility.
- Existing test/helper files are currently untracked, so Git may not provide a prior-file baseline; record this evidence limitation if it remains true after implementation.

## Rollback

Revert only the two Career getter guards, corresponding alias assertions, and linked documentation. Do not alter the Controller gate, Elite bot lifecycle, or other E3A.7 boundaries.

## Open Questions

- None. No new gameplay value, message, or roster decision is introduced.

## Implementer Boundary

Modify only the two listed getters, the existing alias-guard test, and the linked documentation. Do not change `getEliteBotCount()` snapshot semantics outside the Career guard, `getEliteAiStatus()` text for non-Career routes, AI behavior, Controller/View code, persistence, or UI.

## Implementation Evidence (2026-11-12)

- `getEliteBotCount()` and `getEliteAiStatus()` now check `isCareerInformationRestricted()` before reading count/list/provider state and throw the same fixed `IllegalStateException` on Career.
- GENERAL/Legacy/News Sandbox getter values and the existing Controller Career early return are unchanged. No production count caller was found; the only production status consumer remains behind the Controller guard. Detached snapshot restoration continues to read the count through the non-Career restore route.
- `mvn -q "-Dtest=StockMarketModelCareerAliasGuardTest,GameSessionSnapshotRestoreTest" test` passed **9/9**. The alias guard verifies Career denial and unchanged default Legacy/News Sandbox values; restore tests retain detached count behavior.
- Scoped caller scan and `git diff --check` passed. Independent Reviewer found no P0–P3 findings. The touched alias-guard test source is untracked, so its earlier baseline cannot be compared from Git; review used the current source and Phase. No full suite or UI was run; this child does not close other E3A.7 aliases or enable Career startup/persistence.
