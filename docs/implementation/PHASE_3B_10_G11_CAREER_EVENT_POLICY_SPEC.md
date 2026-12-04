# Phase Specification：3B.10G11 Career 事件政策隔離

## 狀態

**READY_FOR_IMPLEMENTATION — 僅限 ADR 所定義的 internal policy foundation。** 不代表 Career 場次、事件玩法或存檔已開放。

## Goal

在 model/session 邊界建立未來 Career 使用的 legacy-event isolation policy。該 policy 必須阻擋 legacy 事件自動／手動觸發、definition 修改與重設，以及 raw `Effect` 外流；既有 legacy 場次和 V1/V2 事件/RNG/snapshot 語義維持不變。

## In Scope

- 增加固定於新 Career root 的內部 policy contract 與 package-private 隔離測試 seam。
- 在該 policy 下 fail closed：自動抽選、手動命令、內部事件建立、definition update/reset、raw `Effect` 與 legacy event query 均不可用。
- 將未核定定義排除於未來 Career policy；明確排除目前 `pump_distribution`、`shakeout_accumulate`、`bull_trap`、`panic_rebound`。
- `rumor_denied` 與 `bear_trap` 的既有 definitions 不進入 Career policy；是否重新設計及納入留待產品決策。
- 以最小定向測試保護 legacy catalog、seed/RNG、reset 與既有 snapshot 語義。

## Out of Scope

- Career public factory/session、`GameMode.CAREER` 或任何使用者可見 Career 啟動路徑。
- Career 正向事件清單、來源、頻率、數值、手動觸發規則或故事標籤判定。
- D2/D3 News 接線、News/G-06 latch 變更、G-09 完成或 G-16 權限整合。
- Career exact continuation、snapshot schema、fingerprint、save/load/restore/publish。
- 修改 `MarketEventCatalog.defaults()`／legacy `ScenarioEventEngine` 行為、UI 或原生 UI acceptance。

## Architecture Decision Reference

- [ADR：Career 事件政策與 G-11 湧現故事隔離](../architecture/adr-career-event-policy-g11.md) 已採納，限 internal policy foundation；Career public enablement 仍待 E0。
- [ADR：世界事件與新聞傳播分離](../architecture/adr-event-news-separation.md)；existing/restored sessions 保留建立時 policy，不得只隱藏 UI 或關閉自動抽選。
- [Gaps G-11](../architecture/gaps.md#L28) 仍為風險；本 Phase 不宣告 G-11 整體完成。

## Dependencies

- Architect 已完成架構複核；主代理採納本 Phase 的狹窄 policy 邊界。
- E0 不阻擋 internal policy contract、fail-closed enforcement 與定向測試。
- E0 阻擋 Career public factory/session、事件內容／來源／頻率決策、News 接線及 Career persistence。不得為完成本 Phase 暗中新增這些能力。
- 若 E0 後續決策改變本 ADR 的 policy 或 compatibility boundary，停止衝突範圍並重開 Architecture Gate。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：`SessionGamePolicy`、event engine 初始化、`getMarketEvents()`、`getEventEffect()`、`advanceMarketEventState()`、`refreshEventOrders()`、`setEventParams()`、`getEventEffectiveThresholdOr()`、`getEventPositionScale()` 是主要 model 邊界；後兩者被 RetailInvestorAI 與 MainForceStrategyWithOrderBook 消費。
- `StockMainAction/src/main/java/StockMainAction/model/game/ScenarioEventEngine.java`：保留 legacy 行為；新內部 policy 不可向 controller 或 query 暴露 mutable engine。
- `StockMainAction/src/main/java/StockMainAction/model/game/MarketEventCatalog.java`：保留現有 legacy defaults、ID、順序、權重、效果與描述。
- 相關測試：`StockMainAction/src/test/java/StockMainAction/model/` 與 `StockMainAction/src/test/java/StockMainAction/model/game/MarketEventEngineTest.java`。
- Snapshot capture／restore／fingerprint 與 V1/V2 contracts 不修改。

## Acceptance Criteria

1. 現有預設建構、一般 BEGINNER／PRO／預設 SANDBOX 與 restored-origin 場次維持原 legacy policy；明確 opt-in 的 `SANDBOX_EVENT_NEWS` 場次維持既有 News policy、actor 接線與獨立 latch，不退回 legacy。
2. 內部 Career policy fixture 不建立／推進可用的 legacy event capability，也不消耗 `rng.event.scenario`。
3. fixture 中自動抽選、手動 request/cancel、definition update/reset、raw `Effect`、legacy event query 及 `setEventParams()`／`EventStrategySettings` 讀寫均 fail closed。拒絕設定後有效 threshold 與 position scale 不變；fixture 不連到正式 session、controller 或 UI。Legacy 正向對照仍可設定既有 threshold／position scale。
4. fixture 不因 legacy Effect／phase 變化呼叫 `refreshEventOrders()`，不造成 event-driven NPC 撤單；legacy 對照仍在既有事件／phase 轉換時撤除受影響 NPC 委託並釋放 reservation。OrderBook 一般撤單與資產釋放語義不變。
5. 四個已指定的 reversal prototypes 不會被新 policy 啟動；`rumor_denied`、`bear_trap` 不列入新 policy，但 legacy definitions 不變。
6. 不修改 `MarketEventCatalog.defaults()`、`ScenarioEventEngine` 的排序／reset／抽選／RNG 實作、`StockMarketModel.bootstrapOnce()` 的 `rng.event.scenario` seed draw／registration 順序或 legacy tick 的 `advance`→`refreshEventOrders` 順序，也不改 snapshot/fingerprint；以本 Phase 列出的 lifecycle、deterministic restore 與 V1/V2 測試核對目前已驗證範圍。不宣稱重新建立完整歷史 seed 基準，也不延伸宣稱所有歷史 V1 bytes provenance 均已驗證。
7. 不新增 Career public entry、事件 allowlist、Career News、actor/query integration 或 snapshot state。

## Test Strategy

遵守「不要過度驗證」，只執行最小定向範圍：

- 一個新增 model-level policy 測試，使用 package-private fixture 驗證 auto/manual、update/reset、raw Effect/query 與 `setEventParams`／設定值查詢均 fail closed，並確認拒絕呼叫後 threshold／position scale 不變；同一測試包含 legacy 設定可用的正向對照。
- 重用 [MarketEventSoakTest#eventTransitionCancelsNpcOrdersButNeverPersonalOrders](../../StockMainAction/src/test/java/StockMainAction/model/MarketEventSoakTest.java#L9) 作 legacy 正向撤單對照，並補查受影響 NPC 的 reservation 釋放；Career fixture 對照則不得撤單。
- 只選現有相容性方法：`MarketEventEngineTest#catalogAndReversalLifecycle`（24 個 definitions、unique ID、手動 phase lifecycle）、`#settingsAreSnapshotsAndCancelIsTickBounded`（active definition snapshot 與 tick-bounded cancel）、`GameSessionSnapshotRestoreTest#dynamicEliteStreamsRestoreThroughCodecAndContinueDeterministically`（codec、V1 detached restore、RNG／fingerprint）、`GameSessionSnapshotSchema2ValidationTest#schemaTwoRestoreUsesExactActorStateAndPublicRestoreRejectsIt`（V2 validation-only 與 public fail-closed），以及 `GameSessionSnapshotSchema2EventDefinitionTest` active-definition regression。
- 確認既有 `SANDBOX_EVENT_NEWS` 不回退：`StockMarketModelNewsLifecycleTest#productionNewsPolicyIsSandboxOnlyAndPublishesAtNextTick` 與 `#blackSharkStartsGoalAwareAndConsumesEachDeliveredNewsOnce`。不跑全套測試。

Career actor/query 尚不存在；本 Phase 只驗證內部 fixture，不可宣稱 Career actor/query 整合已驗收。

## Expected Evidence

- 新 policy 定向測試證明事件、參數設定及查詢隔離；legacy 撤單正向對照證明受影響單的 reservation 仍正確釋放。
- 目標式 legacy／News／snapshot 測試證明既有事件 lifecycle、撤單正向路徑、News latch 與目前已驗證的 V1/V2 restore 範圍維持。definition 順序、reset 與所有歷史 seed parity 不由本 Phase 測試宣稱；以 event catalog/engine source 不在變更範圍記錄為限制。
- 靜態 diff 確認 `StockMarketModel.bootstrapOnce()` 事件 RNG seed draw／registration 及 LEGACY `advanceMarketEventState()` 的 advance/refresh 次序不變；若實作移動或改寫任一路徑，補一個短固定 seed＋RNG snapshot 前後對照。
- Git diff 顯示沒有 Career public route、UI、D2/D3、G-06、事件 defaults 或 persistence schema 變更。

## Risks

- raw `Effect` consumer 分散；漏一處可能造成隱藏事件狀態外流。
- 只隱藏 UI 或停用自動抽選，不能阻止手動觸發、update/reset、`setEventParams`、raw `Effect` 或委託刷新。
- event engine 與 RNG/snapshot 相連；改初始化可能破壞舊 seed 或 continuation。
- event-driven 撤單會影響 OrderBook 委託與凍結資產；變更必須只對新 policy 生效。

## Rollback

只撤回新 policy foundation 的內部接線；不得變更 legacy 場次、catalog、V1/V2 存檔或既有 latch。本 Phase 不開啟 save，因此不需資料遷移；後續 Career save 由獨立 continuation Phase 處理。

## Open Questions

- Career 正向事件內容、來源、頻率與數值待 E0／後續產品決策。
- `rumor_denied`、`bear_trap` 是否重新設計後納入待產品決策。
- Career News 接線、公開權限與 persistence 待 E0 與 exact-continuation Phase。
- 是否加入事後市場故事標籤及其判定方式待產品決策。

以上未決事項均不阻擋 internal policy foundation；Implementer 不得自行補猜。

## Implementer Boundary

只修改內部 model/session policy foundation 與最小定向測試。不得新增 Career public factory/session、UI、事件內容、News、G-06 或存檔能力；不得改動 legacy bootstrap RNG draw／registration 順序。E0 未完成時，任何測試 fixture 不得讓玩家或一般 controller 使用 Career policy；若實作需要新增公開入口，停止並回報，另立 Phase。

此切片影響 event-driven OrderBook cancellation，屬交易高風險範圍。主代理建立 Worker 時須明確指定 `model=gpt-6.1-terra`、`reasoning_effort=max`，並另建獨立 Reviewer，同樣指定 Terra Max Max。
