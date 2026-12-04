# Phase 3B.10G11：Career 事件政策隔離實作報告

## 狀態

`DONE — TERRA MAX REVIEW PASS`（2026-11-06）。本結論只涵蓋內部 policy foundation，不表示 Career 場次、事件玩法、actor/query 接線或存檔已開放。

## 實作摘要

- 在 `StockMarketModel` 加入 package-private 隔離測試 fixture；該 policy 不建立 legacy `ScenarioEventEngine`，也不註冊 `rng.event.scenario`。
- 內部 fixture 不回傳 legacy event engine；`getEventEffect()` 回傳中性效果，事件推進不執行 `refreshEventOrders()`。
- Career policy 拒絕 `setEventParams()`；threshold 與 position-scale getter 固定回呼叫端 fallback 與 `1.0`，不採用 legacy `EventStrategySettings`。
- 保持一般/default、BEGINNER／PRO／SANDBOX、restore-origin 與 opt-in News Sandbox 的既有 policy 分流。
- 沒有修改 `MarketEventCatalog.defaults()`、`ScenarioEventEngine`、snapshot schema、Career public factory、News/G-06、UI 或 persistence。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| 1. 一般場次與 News Sandbox 相容 | PASS | `StockMarketModelCareerEventPolicyTest#ordinaryAndRestoringOriginsStillUseLegacyEvents`；`StockMarketModelNewsLifecycleTest#productionNewsPolicyIsSandboxOnlyAndPublishesAtNextTick`；`#blackSharkStartsGoalAwareAndConsumesEachDeliveredNewsOnce`。 |
| 2. fixture 不建立 legacy event capability 或 event RNG | PASS | `careerFixtureBlocksLegacyCapabilityAndOrderRefresh` 核對 engine 為 null、沒有 `rng.event.scenario`，呼叫事件推進前後 RNG snapshot 相同。 |
| 3. query／Effect／設定 fail closed | PASS | 同一 policy test 核對 event query 為 null、injected frame 不會回傳 raw Effect、setter 拒絕；即使測試注入舊設定，threshold／scale 仍回傳中性值。Legacy 設定正向對照通過。 |
| 4. 隔離事件不撤 NPC 單；legacy 撤單仍釋放資金 | PASS | policy test 對 7 個 reversal／未知定義的兩個 phase frame 核對既有 NPC 委託與 reservation 保留；`MarketEventSoakTest#eventTransitionCancelsNpcOrdersButNeverPersonalOrders` 核對 legacy 對照中玩家單保留、受影響 NPC 單撤除且可用／凍結現金恢復。 |
| 5. 未核定原型不進入 policy | PASS | policy test 涵蓋 `pump_distribution`、`shakeout_accumulate`、`bull_trap`、`panic_rebound`、`rumor_denied`、`bear_trap` 與未知 ID；fixture 不建立可觸發的事件 catalog/engine。Legacy catalog 保持可用。 |
| 6. 已驗證的 legacy／snapshot 範圍維持 | PASS（限定範圍） | `MarketEventEngineTest#catalogAndReversalLifecycle`、`#settingsAreSnapshotsAndCancelIsTickBounded`、`GameSessionSnapshotRestoreTest#dynamicEliteStreamsRestoreThroughCodecAndContinueDeterministically`、`GameSessionSnapshotSchema2ValidationTest#schemaTwoRestoreUsesExactActorStateAndPublicRestoreRejectsIt`、`GameSessionSnapshotSchema2EventDefinitionTest`。Reviewer 以記憶體反向移除八處 policy 增量後，重建的 182,529-byte 檔案 SHA-256 與 Worker 記錄的實作前 hash 相符；`bootstrapOnce()` 前後均為 934 bytes，hash 相同。原始 baseline 未持久化，完整歷史 seed parity 與所有 V1 bytes provenance 不在本 Phase 證明範圍。 |
| 7. 不開 Career public route／News／snapshot state | PASS | 變更限制於 `StockMarketModel` 的內部 policy、兩個定向測試；無 Career public factory/session、事件 allowlist、Career News、actor/query integration 或 persistence schema 變更。 |

## 驗證與 Review

- 依 Phase Spec 的 9 個 Maven 單一 selector 分別執行，10 個不同測試通過；新增 `StockMarketModelCareerEventPolicyTest` 在最後一次修改斷言後重跑，2/2 通過。
- 初次混合多類別與方法 selector 被舊版 Surefire 2.12.4 provider 在測試執行前拒絕（`StringIndexOutOfBoundsException`）；改為單 selector 後所有指定測試通過。
- `git diff --check` 通過。Git 對 `MarketEventSoakTest.java` 顯示 LF/CRLF 轉換提醒；工作目錄原行尾保留。
- 獨立 Terra Max Reviewer：**PASS，No findings（P0–P3）**；未重跑測試，且未要求 re-review。

## Residual Risk 與後續 Gate

- package-private fixture 沒有 production caller，但同 package 程式仍可手動將 DIRECT model 交給 `GameSessionRuntime`；持有 fixture 的 caller 亦能取得可接受外部 `Effect` 的 Kevin coordinator。建立正式 Career session 或 actor/query 接線前，必須重審並關閉此邊界。
- 原始 baseline bytes 未作持久保存；反向重建吻合 Worker 記錄的 hash，但 baseline hash 的取得時間依 Worker 工具紀錄。完整歷史 fixed-seed／V1 bytes provenance 未驗證。
- E0 Career 決策、Career public session、事件內容／來源／頻率、Career News、exact continuation／persistence、G-09/G-16 integration 與原生 UI 仍未完成；G-11 整體維持風險狀態。

## Rollback

只移除本 Phase 的八處 policy 增量、新增測試檔與兩項測試 assertion。`StockMarketModel.java` 原已包含其他未提交修改，禁止整檔還原或清理。
