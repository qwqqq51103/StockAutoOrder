# Phase 3B.10 E3A.7 — Career Player Strategy Alias Acceptance

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_ACCEPTANCE` — `DONE_WITH_RESIDUAL_RISK` (2026-11-13)

## Goal

以最窄行為證據驗收既有 `getUserInvestor()` Career guard：Career 不可取得 live `PersonalAI`；Legacy／News Sandbox 保持原 actor identity；Career typed player account query 不依賴此 alias。

## In Scope

- 對既有 Career `getUserInvestor()` denial 與 `GameSessionRuntime.readCurrentPlayerAccount()` 做定向行為測試。
- 對 Legacy 與 News Sandbox `getUserInvestor()` identity compatibility 做定向行為測試。
- 更新 parent Phase、owner inventory 與 `gaps.md` 的驗收結果。

## Out of Scope

- 變更 production getter、玩家策略、交易／帳務或 typed query。
- 驗收其他 raw owner aliases、E3A Gate A/B 或 E3A overall。
- Career startup、save/load/restore/publish、E3B/E3C、E4、原生 UI 或完整 Maven suite。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/implementation/PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_BOUNDARY.md`
- `docs/architecture/career-continuation-owner-inventory.md`

## Dependencies

- 既有 Career `getUserInvestor()` constructor-fixed guard。
- `GameSessionRuntime.readCurrentPlayerAccount()` 的 generation-bound typed facts query。
- Career persistence 與正式 Career 啟動維持 fail closed。

## Affected Modules／Files／Contracts

- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerPlayerStrategyAliasAcceptanceTest.java`
- `docs/implementation/PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_BOUNDARY.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`

## Acceptance Criteria

1. Career `getUserInvestor()` 在回傳 live `PersonalAI` 前以 `IllegalStateException` 拒絕。
2. 同一 Career generation 的 typed player account facts 仍可讀取，且與當前 player account snapshot 相同。
3. Legacy 與 News Sandbox getter 回傳原有 player actor identity。
4. Production caller scan 確認獲准的 Career 路徑不依賴被拒絕的 live getter；Career guard 與 Legacy snapshot/restore production path 不變。
5. 本 Phase 只關閉這個 alias acceptance child；不宣稱 E3A.7 Gate A/B、E3A、Career persistence 或可玩多日循環完成。

## 驗收結果

1. **PASS** — Career `getUserInvestor()` 拒絕回傳 live `PersonalAI`。
2. **PASS** — typed player account query 保持可用；snapshot 與當前 Career player account facts 相同，generation 正確。
3. **PASS** — Legacy 與 News Sandbox 都回傳原 `PersonalAI` identity。
4. **PASS（source／既有行為證據）** — Controller Career 分支走 typed account facts；市場介入在讀 actor 前拒絕 Career；snapshot capture/load 只在非 Career/RESTORING owner 路徑取得 live actor。Legacy capture/restore round-trip 方法通過。
5. **PASS** — 本 Phase 無 production 變更，且 scope 明確保留其他 raw alias、Gate 與 E3A 狀態。

## Test Strategy 與證據

- `mvn -q '-Dtest=StockMarketModelCareerPlayerStrategyAliasAcceptanceTest' test`：2/2 通過。
- `mvn -q '-Dtest=GameSessionSnapshotRestoreTest#captureRestoreRecapturePreservesSemanticFingerprint' test`：1/1 通過，確認 Legacy capture/restore round trip。
- Production caller search：Career controller 使用 typed facts；MarketInterventionService 在 raw getter 前拒絕 Career；snapshot raw actor consumers 位於 Career capture-denied／detached RESTORING 路徑。
- 獨立 Reviewer：PASS，沒有未解 P0／P1；確認呼叫點、相容性與 Phase 範圍符合 ADR。
- 不跑完整 Maven suite 或 UI。

## Expected Evidence

- Career denial 與 typed account query 的定向結果。
- Legacy／News Sandbox actor identity 相容性結果。
- production source caller search。
- 獨立 Reviewer 結論、scoped diff 與 `git diff --check`。

## Risks

- Workspace 外 binary caller 未知；Career getter 封鎖依既有 ADR 為刻意相容性改變。
- 測試使用 test-only reflection helper 讀取 Career fixture identity，不新增 production owner API。
- 無法從本小型 acceptance 證明所有 V1/V2 版本組合或 workspace 外 caller；既有 raw transaction-history alias 的其他測試狀態仍分開追蹤。

## Rollback

若此行為驗收失敗，維持 Career owner alias 關閉，不重新公開 live `PersonalAI`；修正應走 typed player facts/query contract，並依需要重開 ADR。

## Open Questions

無待決產品語義。

## Implementer Boundary

只新增此 Phase 的 focused acceptance test，並更新對應 Phase／owner inventory／gaps 狀態。不得修改 production API、actor 策略、交易／帳務、Career startup/save/load、其他 aliases 或 UI。
