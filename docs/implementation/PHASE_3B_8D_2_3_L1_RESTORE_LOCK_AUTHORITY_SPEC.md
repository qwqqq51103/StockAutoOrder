# Phase Specification：3B.8D.2.3-L1 — Restore authority 與 lock order 修復

## 狀態

**PASS（2026-11-05 獨立 Terra Max re-review；無未解 P0–P3）。** AC1–7 均通過。L2 bootstrap 前置 Phase 亦已 PASS。L1 re-review 發現的 retired restore candidate RNG seam 已補 owner guard、保留 `sessionDetached` 額外拒絕，27/27 受影響定向測試通過並經 Reviewer re-review。此 PASS 僅涵蓋 L1 restore authority／lock-order，不開啟 D2.3 Schema 2 正式 Gate。

**歷史 Reviewer 阻擋項（L2 PASS 已修復）：**（1）Black Shark、Yongsheng、Kevin、Lao Wang runtime 欄位先發布、後綁 guard；（2）actor 帳戶在全部 actor 建立後才批次綁 guard，且 constructor 可吞初始化例外返回部分 model。第二次 `Random.nextLong()` fault path 可觸發部分 market maker 建立後的失敗。此段保留原 L1 No Pass 歷史，不表示當前 source 仍有相同缺口。

**本輪 L1 re-review 發現／修正：**`restoreAllRngStates()` 原自訂條件漏掉 `sessionRetired`；已保留既有 root/detached/G-06/origin/closed checks，並在 registry mutation 前呼叫 `assertRestoreMutationAllowed()`。測試以兩份不同 seed snapshot 證明 active candidate 合法還原、retired candidate 拒絕且狀態不變，並確認 detached candidate 仍拒絕。此 finding 的 re-review 通過，並納入 L1 AC3 最終 PASS。

**定向證據：**L2 的 7 個目標類別共 48/48，涵蓋 bootstrap、guard inheritance、G-06、RNG continuation、restore、Schema 2 validation、publish race 與 snapshot capture。L1 RNG 修正後執行 `StockMarketModelG06LifecycleTest`、`GameSessionSnapshotRestoreTest`、`GameSessionSnapshotSchema2ValidationTest` 共 27/27；舊 L1 race／fingerprint 測試結果仍按其原執行時點分開記錄，不合併成同一輪執行。完整 Maven suite 未執行。

**最終 Review 摘要：**AC1–3 owner guard／caller inventory／hydrate lifecycle 通過；AC4 elite/core/close lock order 通過；AC5 Kevin runtime 通過；AC6 正式 restore 與負向 fixture 通過；AC7 persistence gate 邊界通過。Reviewer 無未解 P0–P3。

## 2026-11-13 narrow owner-guard follow-up

後續 source inventory 發現 `StockMarketModel.restoreDetachedLaoWangExactContinuation()` 雖在原 Phase 的 model-level restore seam 範圍內，卻未直接呼叫 `assertRestoreMutationAllowed()`。此方法現在在 lifecycle lock 內、既有 detached/tick 檢查與 mutation 前執行 owner guard，與 ADR 的 model restore authority 一致。

此次只補齊入口 guard，沒有改動合法 detached restore 的 state、tick boundary、Lao Wang continuation 或 Schema 2 gate。`mvn -q -DskipTests compile` 通過，source guard ordering、`git diff --check` 及相關文件 whitespace check 通過。獨立 Reviewer PASS，沒有未解 P0–P3。沒有新增或執行測試；原 Phase 測試證據仍是 2026-11-05 的執行結果，不視為本次 follow-up 的動態驗收；正式 detached restore 的本次動態行為未驗證。

**實作前 Stop Gate：**先確認下列 inventory 與目前 source 一致，且每個 model-bound restore mutator 都能在 lifecycle lock 持有期間完成。若出現 inventory 外呼叫者、無法歸屬 owner lifecycle 的路徑，或 child 取得後回頭等待 lifecycle 的方法，停止並更新 ADR／本 Phase，不得猜測放寬。

## Phase ID

`3B.8D.2.3-L1_RESTORE_LOCK_AUTHORITY`

## Goal

讓 model-bound restore-only mutation 在未持有正確 owner lifecycle lock 時立即拒絕，並修正已定位的 lifecycle、model monitor 與 child monitor 鎖序，維持合法 detached restore。此 Phase 不開啟 Schema 2 正式 save／load／publish Gate。

## Architecture Decision Reference

- `docs/architecture/adr-lao-wang-depth-v2-continuation-3b8d.md`：既有 restore authority、D2.0 lock-order 決策與「Restore mutation guard 鎖序增補（2026-11-05）」。
- `docs/implementation/PHASE_3B_8D_2_3_SCHEMA_2_FORMAL_PERSISTENCE_SPEC.md`：D2.3 正式 Gate、AC 與 fail-closed 限制。

## Dependencies

- D2.0 state／lock audit、D2.1 actor continuation seam 與 D2.2 validation-only Gate 已完成。
- D2.3 正式 Schema 2 save／load／publish Gate 維持 Pending／fail closed；AC11 V1 provenance 維持 PARTIAL。
- 本 Phase 的 caller inventory 與 stop gate 完成後才能開始 production edits。

## In Scope

1. 保留 `RestoreMutationGuard` 現有 one-time `Runnable` owner binding。`StockMarketModel.assertRestoreMutationAllowed()` 在檢查既有授權狀態前，以 `Thread.holdsLock(simulationLifecycleLock)` 做非阻塞驗證；未持鎖即拒絕，不在 child monitor 內等待 lifecycle。
2. 將正式 `GameSessionSnapshotRestoreService.restoreCore()` 的 model-bound hydrate 序列放在 model lifecycle lock 內，涵蓋事件、世界／分析、帳戶、working orders、交易 journal、RNG、actor、named continuation、V1-origin 標記與 restored-world validation。錯誤清理在釋放 lifecycle 後沿用既有 detached candidate close／clock release 行為。
3. Model-level restore-only seams 必須自行在 lifecycle lock 內驗證並完成 mutation，或只能由已持 lifecycle 的 coordinator 呼叫。至少核對並涵蓋 `restoreDetachedCoreState`、technical indicators、analyzer、candle、journal、event-order state、Lao Wang exact continuation、RNG topology 與 RNG state restore。
4. 修正 `StockMarketModel.configureEliteBots()` 的 `this` → lifecycle 反序，改成 lifecycle → `this`（如仍需要）；拒絕 closed／retired model 的重新配置。核對 `close()`：保持先標記 lifecycle 狀態、釋放 lifecycle 後才等待 worker／取得 `this` 清理，不產生反向等待或已關閉後重建資源。
5. 在 `initializeKevinGoalCoordinator()` 將 model-owned Kevin `NamedAgentRuntime` 綁定既有 owner restore guard，並確認此 runtime 對外可達前完成綁定。
6. 修正只受新 authority 契約影響的 fixtures：
   - `GameSessionSnapshotSchema2ValidationTest.unlockedChildV2RestoreDuringPublicCaptureFailsFastAndPreservesSchemaOneCut`
   - `GameSessionSnapshotSchema2ValidationTest.terminalAndClearedGoalProgressRetainsItsPreFillSampleAcrossRestore`
   - `GameSessionSnapshotDepthV2FingerprintTest.detachedRecaptureChecksExactDiagnosticIdOutsideFingerprint`
   - `GameSessionRuntimePublishGateRaceTest` 中以普通 live model 直接建立 detached token 的 fixtures
   - `GameSessionSnapshotSchema2ValidationTest.kevinRuntimeRestoreWithoutOwnerLifecycleLockFailsFastAndPreservesState`
   - `StockMarketModelG06LifecycleTest.closedModelCannotReconfigureEliteBots`
   - `GameSessionSnapshotRestoreTest.dynamicEliteStreamsRestoreThroughCodecAndContinueDeterministically`
7. Fixtures 使用正式 restore path，或明確驗證未授權操作 fail fast 且 state 不變；不得在 restore 完成後成功執行 restore-only mutation。允許以負向測試呼叫 restore-only API 並確認拒絕與狀態不變；不得新增 production token bypass。

## Restore Caller／Owner Inventory

### 使用 `RestoreMutationGuard` 的 child restore mutators

- 黑鯊：`BlackSharkRuntime` 的 Goal Shadow、Goal-aware evaluation count、Belief restore；`BlackSharkBeliefRuntime` continuation；`BlackSharkGoalAwareRuntime` continuation／exact continuation／evaluation count；`BlackSharkGoalShadowRuntime` continuation。
- 老王：`LaoWangRuntime` exact continuation／Goal Shadow／evaluation count／Belief restore；`LaoWangBeliefRuntime` continuation；`LaoWangGoalAwareRuntime` continuation／exact continuation／evaluation count；`LaoWangGoalShadowRuntime` continuation；`LaoWangRuntimeSupport` continuation；`LaoWangGoalLifecyclePolicy` continuation。
- 共用／其他：`NamedAgentRuntime` exact 與一般 continuation；`AdaptiveBotStrategy` continuation。
- 上述同步 parent restore 會委派到未各自綁 guard 的私有／巢狀 `ActorBeliefEngine`、Goal decision coordinator、risk policy、diagnostics、Bot signal 與 random／allocator state；這些委派必須仍在 parent restore 與 model lifecycle 邊界內完成。

### 直接呼叫 model owner guard 的 child restore mutators

- `OrderBook`：兩個 `restoreOrderSequenceState` overload、`restoreWorkingOrders`、`restorePublicMarketActivityHistoryAtTick`。
- Actor／strategy：`RetailInvestorAI.restoreContinuationState`、`MainForceStrategyWithOrderBook.restoreContinuationState`、`InstitutionalTraderAI.restoreContinuationState`、`NoiseTraderAI.restoreContinuationState`、`PersonalAI.restorePersonalContinuation`、`MarketBehavior.restoreSnapshotState`。

### Model-owned binding points

- L2 current source inventory：六類 actor 的每個 `UserAccount` facade 先綁 owner guard 再發布 actor field／list；四 named runtime 以 local 變數設定及 bind 後才賦 owner 欄位；`MarketAnalyzer`／`ScenarioEventEngine` 同樣先 staging/bind 再發布，Stock 保留 constructor guard。`OrderBook` 及 Retail／Institutional／MainForce／Personal／Noise／MarketBehavior 仍走 model guard，該 public guard 現為 final，避免 subclass no-op override。
- Kevin 現況：`KevinGoalCoordinator.runtime()` 的 `NamedAgentRuntime` 先完成 owner guard binding，後發布 coordinator/runtime field（`StockMarketModel.java` 初始化段）；早期「先發布後綁」屬原 L1 review 時的歷史狀態，須由本次獨立 re-review 確認當前順序與合法 restore。
- `Stock.restoreState`、`UserAccount.restoreState` facade 兩個 overload、`MarketAnalyzer.restoreState` 與 `ScenarioEventEngine.restoreState` 使用 owner guard；`UserAccount` 的 `AccountLedger` 欄位為 private，兩個 ledger restore overload 由 facade 在 lifecycle／owner guard 邊界內呼叫，ledger 本身沒有 model guard。未發現公開 ledger alias 或 model-owned restore 直達路徑；standalone ledger 維持既有行為。應驗證上述 private ownership／call path，不得把 ledger 記為已綁 guard。
- 獨立建構且未綁 model 的測試物件保留目前 standalone 行為；不得將 standalone callback 誤當正式 restore authority。

### Coordinator 與鎖序路徑

- `GameSessionSnapshotRestoreService.restoreCore()` 是正式 detached hydration coordinator；先由 model lifecycle 包住所有 guarded mutation，再呼叫既有完成／validation transition。
- `StockMarketModel` 的 restore-only seams 在 lifecycle lock 下完成；`restoreAllRngStates` 保留原較嚴格的 detached-candidate 拒絕，並在 registry restore 前再次執行 final owner guard，以拒絕已退休 candidate。
- 主要順序：root／runtime → model lifecycle → model `this`（若需要）→ OrderBook engine／actor／child monitor。Guard 本身不取得 lifecycle。

## Out of Scope

- 不開啟 Schema 2 save／load／publish Gate。
- 不處理 D2.3 AC11 的歷史 V1 bytes／fingerprint provenance。
- 不修改 schema、fingerprint、V1 payload、帳務或 OrderBook 撮合語義。
- 不全面改寫一般同步查詢，不擴大至 ADR 未指定的 lock refactor。
- 不宣稱重現或排除所有死鎖。
- 不修改 G-06 規則／session latch、Event-News、原生 UI 或存檔 continuation 範圍。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：owner guard、`configureEliteBots`、`restoreDetachedCoreState`、model-level restore seams、Kevin binding 與 close/lifecycle audit。
- `StockMainAction/src/main/java/StockMainAction/persistence/restore/GameSessionSnapshotRestoreService.java`：正式 hydrate lifecycle 範圍。
- Inventory 列出的 model child／actor／strategy restore mutators與其既有 binding 點；只在實際 caller 必須符合新持鎖契約時修改。
- `StockMainAction/src/test/java/StockMainAction/persistence/GameSessionSnapshotSchema2ValidationTest.java`。
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimePublishGateRaceTest.java`。
- 必要時更新 validation-only test bridge；不得新增 production bypass。

## Acceptance Criteria

1. `assertRestoreMutationAllowed()` 在 caller 未持有正確 lifecycle monitor 時立即 fail fast；拒絕不改變受保護狀態。`RestoreMutationGuard` 的 Runnable binding 形式不變。
2. 上方 caller／binding inventory 與 source 一致；每個 model-bound restore mutator 的 owner lock、允許階段與 mutation 邊界明確。遇到新呼叫點或未綁 owner 時停止，不得漏放。
3. 正式 detached hydrate 與指定 coordinator／child mutation 採 lifecycle → coordinator／child 鎖序；不再有 child monitor 持有期間等待 lifecycle 的 guard 路徑。
4. `configureEliteBots`、`restoreDetachedCoreState` 與 `close` 符合 ADR 鎖序，保留配置、restore 與清理行為；closed／retired model 不會重建 elite resources。
5. Kevin runtime 的未授權 restore mutation fail fast；正式 detached restore 仍可完整完成。
6. stale fixtures 不再以普通 live model 包裝 restore token，也不在 restore 完成後成功改寫 restore-only state；負向測試可呼叫 API 驗證 fail-fast 與狀態不變。保留原測試意圖並使用正式 restore authority。
7. 不改變 V1 契約、schema、fingerprint、G-06／News persistence gate 或 D2.3 release Gate；報告明確說明未重現死鎖，AC11 仍 PARTIAL。

## Test Strategy 與 Expected Evidence

只執行本 Phase 受影響的定向驗證：

- lifecycle monitor 持有／未持有時的 restore guard 准入、立即拒絕與狀態不變。
- 合法 detached V1／validation-only Schema 2 restore、Kevin guard、`configureEliteBots`／RNG topology 與 close/lifecycle regression。
- 上列受影響的 schema validation 與 publish gate fixtures；視修改範圍補 compile。
- `git diff --check` 及 scoped whitespace check。

Expected evidence：caller／binding inventory、鎖序對照、合法與非法 restore 結果、受影響 fixture 結果、限定 diff、D2.3 fail-closed 狀態及獨立 Reviewer 結果。測試只能驗證指定授權與鎖序路徑，不宣稱重現或排除全部死鎖，也不代表 D2.3 全 AC 通過。

## Risks

- `Thread.holdsLock` 必須檢查同一個 owner lifecycle monitor；檢查錯物件會造成誤拒或漏放。
- Fail-fast 可能暴露 caller inventory 以外的直接 restore 呼叫；發現後須停止，不能放寬 guard。
- `close` 與 elite coordinator 配置順序調整可能影響退出／清理時序。
- 使用 test-only bypass 修補 stale fixtures 會削弱 authority evidence；應走正式 restore route 或驗證 fail-fast。
- 本 Phase 未處理跨 owner capture consistency；即使本 Phase PASS，正式 D2.3 release Gate 仍須完成其 AC 與 provenance 要求。

## Rollback

回退本 Phase 的 owner guard fail-fast、指定 lifecycle／model lock-order 修改、Kevin guard binding 及相關 fixtures。保留既有 V1 contract、G-06／News fail-closed 與 D2.3 formal V2 Gate；rollback 後不得宣稱 D2.3 可發布。

## Open Questions

- 實作前 source 是否出現本 inventory 未列的新 guard call site／binding point？若有，先停下並更新 inventory。
- Unknown-schema 情境若無法由正式 restore 發出 token，測試應驗證 prevalidation 拒絕，不得建立不可信 production token。
- 本 Phase PASS 不代表跨 owner exact capture consistency 或 D2.3 AC11 provenance 已解決。

## Implementer Boundary

只修改 ADR 指定的 owner guard、正式 hydrate lifecycle 範圍、model-level restore seams、`configureEliteBots`／`restoreDetachedCoreState`／必要的 close 路徑、Kevin guard binding 與上述受影響 fixtures。不得改 `RestoreMutationGuard` binding 形式、重構一般查詢、擴大至 inventory 外路徑、改 schema／fingerprint 或開啟 D2.3 Gate。遇到鎖序、restore authority 或 inventory 與 ADR 不符時停止並交回 Architect。完成後由獨立 Reviewer 檢查本 Phase ADR、inventory、鎖序、fixtures、diff 與定向驗證證據。
