# Phase 3B.10 E3A.7 — News Sandbox Policy Query 定向驗收

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_NEWS_SANDBOX_POLICY_QUERY_ACCEPTANCE` — `DONE_WITH_RESIDUAL_RISK`（2026-11-13）

此 acceptance-only 子 Phase 為既有 query 增加窄範圍行為證據；不改變父 Phase 的產品或架構契約。

## Goal

以一個 JUnit class 驗證 `GameSessionRuntime.isCurrentSessionNewsSandbox()` 對標準 Legacy、News Sandbox、Career 場次分別回傳 `false`、`true`、`false`，並核對既有 query 與 Controller 接線。

## In Scope

- 新增一個 JUnit class，使用標準 model factory 建立三種場次並驗證 policy boolean。
- 執行該測試 class 的一次 targeted Maven 命令。
- 以窄 source scan 確認 query 不接收 callback、不回傳 model/policy object，且 Controller constructor 與 `applyGameMode()` 使用該 query。
- 更新本文件、既有 News Sandbox Policy Query Phase、E3A.7 parent progress 與 `gaps.md` 的驗收狀態與證據。

## Out of Scope

- 修改 production code、既有父 Phase 契約或 Architecture Decision。
- 測試舊 virtual getter 的 workspace 外 subclass override、其他 session policy、Controller callback、Career launch、Gate A/B 或 Career persistence。
- 修改 UI、執行原生 UI 驗收或完整 Maven suite。

## Architecture Decision Reference

- [Career model lifecycle callback boundary ADR](../architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md)
- [E3A.7 Career raw-information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)
- [既有 News Sandbox Policy Query Phase](PHASE_3B_10_E3A_7_NEWS_SANDBOX_POLICY_QUERY.md)

## Dependencies

- `GameSessionRuntime.isCurrentSessionNewsSandbox()` 已存在，透過 root-owned helper 呼叫 `StockMarketModel.isNewsSandboxSessionPolicy()`。
- 標準 Legacy、News Sandbox 與 Career model factory 已存在；本 Phase 不推導或改變任何政策值。
- Career persistence、正式 Career Controller/UI 啟動仍維持 fail closed。

## Affected Modules／Files／Contracts

- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeNewsSandboxPolicyAcceptanceTest.java`
- `docs/implementation/PHASE_3B_10_E3A_7_NEWS_SANDBOX_POLICY_QUERY.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- `docs/architecture/gaps.md`

## Acceptance Criteria

1. Legacy 標準場次 query 回傳 `false`。
2. News Sandbox 標準場次 query 回傳 `true`。
3. Career 標準場次 query 回傳 `false`。
4. Source scan 確認 query 只回傳 `boolean`、不接收 callback；model policy accessor 為 final 並直接讀取 private final policy；Controller constructor 與 `applyGameMode()` 兩處皆使用 root query。
5. 本子 Phase 只新增指定測試 class 與追蹤驗收狀態的文件；無 production、原父 Phase 契約、UI、Career launch 或 persistence 變更。

## Acceptance Results

1. **PASS** — Legacy 標準 session 回傳 `false`。
2. **PASS** — News Sandbox 標準 session 回傳 `true`。
3. **PASS** — Career 標準 session 回傳 `false`。
4. **PASS（source）** — query 簽名為 `boolean` 且僅透過 root-owned helper 讀取 final model policy accessor；Controller constructor 與 `applyGameMode()` 都呼叫新 query。
5. **PASS（scope）** — 僅新增本 Phase 指定測試 class 與驗收追蹤文件；production code、舊父 Phase 契約及 UI 均未修改。

## Test Results

- `mvn -q '-Dtest=GameSessionRuntimeNewsSandboxPolicyAcceptanceTest' test`：1/1 通過，0 failures、0 errors、0 skipped。
- Source scan 命中 `GameSessionRuntime.isCurrentSessionNewsSandbox()`、`StockMarketModel.isNewsSandboxSessionPolicy()`，以及 Controller constructor 與 `applyGameMode()` 兩個 callsites。
- 獨立 Reviewer：PASS，無 P0–P3 發現；同意本 acceptance child 可標為 `DONE_WITH_RESIDUAL_RISK`。

## Residual Risk

- Workspace 外子類若覆寫舊 virtual getter，與新 query 以 private final policy 為準的相容性未驗證；repository 內未找到舊 getter override。Career Controller 啟動仍未提供。

## Test Strategy

只執行：

```powershell
mvn -q '-Dtest=GameSessionRuntimeNewsSandboxPolicyAcceptanceTest' test
```

再執行 Phase 指定的窄 source scan；不跑其他測試、完整 Maven suite 或 UI。

## Expected Evidence

- 指定 JUnit class 的三種標準場次結果。
- Source scan 命中 query 簽名／helper、final policy accessor，以及 Controller 兩個 callsite。
- 測試輸出與受影響檔案符合本 Phase scope。

## Risks

- 測試使用的 model 與 runtime 必須透過 try-with-resources 關閉，避免遺留 scheduler。
- 本 Phase 不驗證 workspace 外 subclass 對舊 virtual getter 的覆寫相容，也不證明 Career Controller 可啟動。

## Rollback

移除唯一新增的測試 class，並將本子 Phase 和既有 query Phase 恢復為尚未驗收狀態；無 production 或存檔狀態需要回復。

## Open Questions

無新增產品值或待決規則。

## Implementer Boundary

只新增指定測試 class、執行指定 targeted Maven 命令、完成窄 source scan，並更新列明文件的驗收狀態／證據。不得修改 production code、原父 Phase 契約、ADR、其他測試、UI、Career launch 或存檔行為。
