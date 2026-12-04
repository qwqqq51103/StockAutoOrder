# Phase 3B.10 E3A.7 — Career Lao Wang continuation query denial

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_CAREER_LAO_WANG_CONTINUATION_QUERY_DENIAL` — `DONE_WITH_RESIDUAL_RISK` (2026-11-13)

## Goal

阻止普通 Career 呼叫者直接取得 Lao Wang 的精確 actor continuation；保留既有非 Career snapshot/restore 相容路徑。

## In Scope

- 在 `StockMarketModel.captureLaoWangExactContinuationState()` 的 model lifecycle lock 內，讀取 capture boundary 或 actor runtime 前拒絕 constructor-fixed Career information route。
- 記錄 formal capture 與 validation-only assembler 的不同入口，避免把兩者混稱為同一個 Career gate。
- 更新 E3A.7 ADR、owner inventory 與 architecture gap 記錄。

## Out of Scope

- Lao Wang continuation schema、actor decision behavior、belief/goal/risk state、restore implementation、Career DTO/capability、snapshot wire、save/load/publish、Career startup、UI。
- 修改正式 snapshot assembler 或 validation-only capability。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：continuation 為可信內部狀態；Career 不得將其作為一般 query。
- GDD Career information invariant：正式模式不得顯示 NPC 真實 Goal、Belief、Memory、Portfolio 或未送出的 Order。

## Dependencies

- `isCareerInformationRestricted()` 是 constructor-fixed Career information route。
- Career `captureSnapshot()` 仍在 assembler 前 fail closed。
- Validation-only assembly remains a distinct capability-bound route; it must not be described as passing through the formal capture gate.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件。

## Acceptance Criteria

1. Career direct calls throw `IllegalStateException` before reading `snapshotCaptureBoundary` or `laoWangRuntime`.
2. GENERAL, Legacy, Sandbox, and detached `RESTORING` retain the existing successful/denied behavior.
3. Formal Career snapshot capture remains fail closed; validation-only assembly remains capability-bound and separate.
4. No Career DTO, storage, restore, publication, or gameplay behavior is added.

## Test Strategy 與 Expected Evidence

- Targeted tests, if later authorized: Career deny-before-owner-read; Legacy/News Sandbox result parity; detached `RESTORING` capture compatibility; formal and validation-only snapshot route compatibility.
- This implementation turn uses source-order inspection, compile, scoped whitespace/diff checks, and independent review only. Tests are not added or run; dynamic Career denial and non-Career restore/validation behavior remain unverified.

## Acceptance Results

1. **Source PASS** — Career information-route rejection is the first operation after acquiring `simulationLifecycleLock`; it precedes the capture-boundary check and `laoWangRuntime` read.
2. **Source PASS** — Only the fixed Career branch changed. General, Legacy, Sandbox, and detached `RESTORING` do not enter the guard; dynamic compatibility was not exercised.
3. **Source PASS** — Formal Career snapshot capture still rejects before assembly. Validation-only remains a separate capability-bound path; the new direct getter guard applies to it without claiming it passes through the formal gate.
4. **PASS** — No continuation DTO, save/load, restore, publish, or gameplay behavior was added.
5. **Build/static PASS** — `mvn -q -DskipTests compile`, source-order check, `git diff --check`, and documentation trailing-whitespace check passed.
6. **Independent Reviewer PASS** — No unresolved P0–P3. The initial P2 documentation-scope omission was corrected in Gap 2.90 and passed follow-up review.

No tests were added or run. Career dynamic denial and non-Career restore/validation compatibility remain unverified and are recorded as residual risk.

## Risks

- Unknown direct Career callers that previously used this public query now receive `IllegalStateException`.
- Validation-only capture must remain accurately documented as a separate capability route.
- The internal continuation DTO and Career persistence remain unsupported; denying this query does not establish an exact Career save/load contract.

## Rollback

Remove only the Career guard and reopen this query in the inventory/ADR. Keep Career capture, persistence, and publish gates closed.

## Open Questions

None. Existing Career information-boundary decisions determine the behavior; future E3B/E3C continuation requires a separate fixed-purpose capability decision.

## Implementer Boundary

Only modify the named model getter and linked ADR, owner inventory, gap, and Phase record. Do not modify snapshot assembly, continuation DTO, restore, UI, or Career persistence.
