# Phase 3B.10 E3A.7 — Career technical-indicator continuation query denial

## Status

`DONE_WITH_RESIDUAL_RISK`. This child applies the adopted Career information boundary to one public continuation getter. Targeted acceptance passed 12/12 and independent review found no P0–P3. Career exact continuation, persistence, and snapshot capture remain fail closed; the alias-guard test source is untracked in the broader dirty worktree, so its original baseline cannot be reconstructed from Git.

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_TECHNICAL_INDICATOR_CONTINUATION_QUERY_DENIAL`

## Goal

Prevent ordinary Career callers from reading `TechnicalIndicatorsCalculator.State`, while preserving the existing Legacy, Sandbox, snapshot capture, and detached restore behavior.

## In Scope

- Deny `StockMarketModel.captureTechnicalIndicatorsState()` on the constructor-fixed Career information route before accessing `technicalCalculator`.
- Verify the existing snapshot service remains compatible for non-Career sessions.
- Record the child result in the E3A.7 ADR, raw-information parent, owner inventory, and `gaps.md`.

## Out of Scope

- Changing indicator calculations, indicator callbacks, restore logic, snapshot schema, or Career storage/capture support.
- Adding a Career continuation DTO or trusted bypass.
- Enabling Career startup, E3B/E3C persistence, multi-day gameplay, or UI.

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`, “公開市場、玩家私人與可信內部分界”: continuation is trusted-internal state and must not become an ordinary Career query.
- `docs/architecture/adr-career-persistence-e3a.md`: Career snapshot capture remains fail closed until exact continuation and storage are approved and implemented.

## Dependencies

- `StockMarketModel.captureSnapshot()` rejects Career before `GameSessionSnapshotService` assembles a snapshot.
- `GameSessionSnapshotService.captureAnalyzer()` uses this getter for the existing non-Career capture path.
- No Career production consumer may depend on this public getter.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java`
- `StockMainAction/src/test/java/StockMainAction/persistence/GameSessionSnapshotCaptureTest.java` (verification only)
- This Phase and linked E3A.7 architecture/gap documents.
- No snapshot DTO, restore contract, matching, accounting, or UI changes.

## Acceptance Criteria

1. Career calls to `captureTechnicalIndicatorsState()` throw `IllegalStateException` before reading the calculator or returning an empty/default state.
2. Legacy and News Sandbox still receive the same empty initial continuation state from this getter.
3. Legacy snapshot capture still serializes indicator continuation through the existing service route; snapshot and restore formats remain unchanged.
4. No Career persistence, startup, or UI path is enabled.

## Test Strategy

- Run only `StockMarketModelCareerAliasGuardTest` and `GameSessionSnapshotCaptureTest`.
- Do not run the full Maven suite or UI.
- The Career denial assertion plus non-Career state checks cover the public getter boundary; the snapshot class verifies its existing internal consumer remains compatible.

## Expected Evidence

- Career denial and Legacy/News Sandbox empty-state assertions.
- Targeted test results for the alias guard and legacy snapshot capture.
- Scoped whitespace check and independent review of the narrow code/test/docs change.

## Risks

- Direct Career callers that previously used this public getter will now receive `IllegalStateException`; repository call-site search found no Career production consumer.
- This getter returns detached state, but the state includes bounded price history and EMA/MACD continuation fields; it remains internal continuation rather than an approved Career query.
- Career exact continuation remains unavailable; Career capture and storage stay fail closed.

## Rollback

Remove only the Career denial and its tests/docs. If rolled back, mark this boundary open again; do not use rollback to enable Career snapshot capture or persistence.

## Open Questions

- None. This follows the adopted continuation privacy rule and introduces no new product values.

## Implementer Boundary

Modify only the named getter, its targeted alias-guard assertions, and the linked architecture/gap records. Do not alter indicator calculations, snapshot assembly/format, restoration, other getters, Career startup, persistence, or UI.

## Implementation Evidence

- `captureTechnicalIndicatorsState()` rejects the fixed Career information route before reading the calculator reference or calling `captureState()`; Legacy/News Sandbox behavior is unchanged.
- `mvn -q '-Dtest=StockMarketModelCareerAliasGuardTest,GameSessionSnapshotCaptureTest' test`: **12/12 PASS**.
- Career denial plus Legacy/News Sandbox empty-state compatibility are asserted; the existing Legacy snapshot capture test remains green. No full suite or UI was run.
- Independent Reviewer found no P0–P3. This child closes one query only; other continuation owners and overall E3A.7 Gate A/B remain open.
