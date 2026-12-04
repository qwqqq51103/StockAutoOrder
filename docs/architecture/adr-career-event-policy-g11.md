# ADR：Career 事件政策與 G-11 湧現故事隔離

## 狀態

**ACCEPTED — internal policy foundation implemented and reviewed（2026-11-06）。** Architecture Gate 已採納此相容與隔離方向；Phase 3B.10G11 定向驗證完成且 Terra Max Reviewer PASS。Career 公開啟用、產品事件規則、News 與 persistence 仍待 E0／後續 Phase。

## Context

GDD 要求 Pump and Dump、Shakeout、Bull Trap 與 Panic Bargain Buying 由角色和玩家經過委託、撮合、公開資訊互動後形成，作為事後可觀察的故事結果。現有 legacy event catalog 則包含會預先安排角色反應方向的雙階段事件。Career 尚未建立；若直接重用舊 event engine、共用效果或資訊投影，會把預設故事行為及未授權資訊帶進新模式。

G-11 的處理必須保留現有場次與存檔行為。此 ADR 可支援內部 policy foundation；Career 場次建立、事件內容啟用及持久化仍須通過 E0/E3 等後續 gate。

## Current State Evidence

- [GDD 06 §20–24](../gdd/06-events-news-and-market-stories.md#L777) 明列 Pump and Dump、Shakeout、Bull Trap、Panic Bargain Buying 不應作外部 Event，並將它們改寫為交易互動後才辨識的市場故事。GDD 09 §9 亦要求事件不指定價格結果，這些名稱只能作互動後的故事標籤。
- [MarketEventCatalog.defaults()](../../StockMainAction/src/main/java/StockMainAction/model/game/MarketEventCatalog.java#L27) 定義 `pump_distribution`、`shakeout_accumulate`、`rumor_denied`、`panic_rebound`、`bull_trap`、`bear_trap`。`reversal()` 建立啟用的兩階段角色 Impact。
- [ScenarioEventEngine](../../StockMainAction/src/main/java/StockMainAction/model/game/ScenarioEventEngine.java#L40) 暴露 `update()`、`reset()`、`request()`、`configureAutomation()` 與 `advance()`。`request()` 只檢查 ID 是否存在，不以 `enabled` 阻擋手動觸發；自動抽選使用 definitions 的順序與權重；`start()` 記錄標題和完整描述。
- [StockMarketModel.advanceMarketEventState()／getEventEffect()](../../StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java#L571) 推進 legacy event 並向角色提供 raw Effect；[MainForceStrategyWithOrderBook](../../StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java#L533) 與機構策略會依 Effect 調整決策；Effect／phase 切換也會觸發 NPC 委託刷新。實際成交價仍由 [OrderBook](../../StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java#L909) 更新。
- [FormalTradingQueryFacade](../../StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingQueryFacade.java#L312) 與 [PublicMarketFactProvider](../../StockMainAction/src/main/java/StockMainAction/application/intelligence/PublicMarketFactProvider.java#L178) 目前可投影 legacy event 標題、階段與歷史；尚不能直接當成 Career 安全投影。
- Snapshot capture、restore 與 fingerprint 分別保存 event definitions、順序、active frame、history：[capture](../../StockMainAction/src/main/java/StockMainAction/persistence/capture/GameSessionSnapshotService.java#L333)、[restore](../../StockMainAction/src/main/java/StockMainAction/persistence/restore/GameSessionSnapshotRestoreService.java#L256)、[fingerprint](../../StockMainAction/src/main/java/StockMainAction/persistence/snapshot/GameSessionSnapshotFingerprint.java#L207)。`reset()` 會再次讀取全域 defaults。
- [MarketEventEngineTest](../../StockMainAction/src/test/java/StockMainAction/model/game/MarketEventEngineTest.java#L9) 明確驗證 24 個定義及 `pump_distribution` 的兩階段效果；既有事件與 snapshot 測試必須保持舊語義。

## Constraints

1. 正式市場價格只能由 OrderBook 實際成交更新；角色仍受資金、持股、風險及流動性限制。
2. Career 玩家與 NPC 只能使用各自有權取得的公開或已送達資訊，不得讀取 WorldEvent 真值、未送達 News 或 NPC 私有狀態。
3. legacy 場次及既有 V1/V2 的 event catalog、definition 順序、reset、snapshot、fingerprint、restore 與既有 fail-closed gates 維持原語義。
4. G-06 的產品規則與 persistence latch 不變；現有 D2/D3 News runtime 仍限已採納的 Sandbox 場次，Career 不借用或解除 News/G-06 latch。E0-5 已採納 Career 最終 prototype 納入 D2/D3 類型、依收件權限送達的公開 News 反應；Career 自己的 publication／delivery contract、來源與 exact continuation 仍須 Architecture／Phase Gate。
5. 原生 UI 驗收維持在玩法完成後；不能只靠隱藏 UI 控制項建立資訊邊界。

## Decision（已採納：限內部 policy foundation）

1. 未來 Career 需有獨立、建場時固定且不可於場次中切換的 event policy。`3B.10G11` 只建立內部不可變 policy contract 與隔離測試接縫，不建立或發布 Career session，也不接入正式事件、News、公開 factory／command／query 或 persistence。legacy 場次及 V1/V2 restored-origin 繼續沿用現有 policy；未來 Career restore 只可恢復存檔所記錄且已驗證的 policy 版本。
2. policy 在 model/session 邊界同時約束自動抽選、內部事件建立、手動命令、definition 更新／重設、legacy `setEventParams()`／`EventStrategySettings` 讀寫，以及角色 Effect 路徑。Career 不得把可繞過 policy 的 mutable legacy engine 或事件參數通道交給 controller、actor 或共用查詢。僅停用隨機抽選、設 `enabled=false` 或隱藏名稱都不構成隔離。
3. Career 只可使用經核定且符合資訊權限的事件定義。未審核、未知或不符合條件的定義 fail closed；這不是替產品決定 Career 沒有事件。
4. 現有 `pump_distribution`、`shakeout_accumulate`、`bull_trap`、`panic_rebound` 不得作為新 Career 外部事件。故事標籤若實作，須依已發生且玩家可觀察的事實產生，不預告結果或揭露 NPC 真實意圖。
5. 現有 `rumor_denied` 不直接納入 Career：傳聞與澄清可作為資訊內容，但現行共用雙階段 raw Effect 不符合資訊邊界。`bear_trap` 也先不納入，因其名稱及預設雙階段反轉屬結果型模式；重新設計與分類留待產品決定。Career 使用有收件權限的 News 方向已由 E0-5 採納；具體 publication／delivery contract 與來源／頻率仍須 Architecture／Phase Gate。這些限制只排除目前 definition，不禁止未來經批准的合規資訊內容。
6. 本 Phase 不建立或公開 Career session、正式事件、News、query／command route，也不新增或開放 persistence。未來若要建立可執行 Career session，須另立 Phase；在 session 對外可見前建立獨立於 G-06／News 的 fail-closed capability，並在 exact continuation 完成前拒絕 capture、save、root-bound read/load 及 restore/publish。E3 必須把 policy/內容版本與實際啟用的排程、待處理資料、RNG、角色反應狀態納入完整 Career continuation。

## Alternatives

- **直接刪改全域 catalog：不採用。** 會改變 legacy 新場次、reset、definition 順序、權重與既有 snapshot 後續行為。
- **只關閉自動抽選或只隱藏事件名稱：不採用。** 無法阻止手動 request、update/reset、raw Effect 或其他投影路徑。
- **把 Sandbox D2/D3 直接升為 Career：不採用。** 超出已採納範圍，也不能取代 Career 自己的 recipient policy 與 exact continuation。
- **保留獨立 Career policy：建議。** 可隔離 legacy 並逐步接入合規內容；代價是要維護 policy 版本與 Career 專屬驗收。

## Trade-offs

- 本 Phase 以隔離 fixture 驗證 policy 與 legacy 相容性；Career actor/query 尚不存在，因此不可宣稱已驗證 Career actor/query 整合或已完成 Career 事件玩法。
- fail-closed 會暫時排除未審核定義；具體允許的外部事件集合與頻率仍需產品決定。
- G-09 的 News delivery 與 G-16 的 Career/Sandbox/Debug 權限仍是獨立責任；Career News 的產品方向已由 E0-5 採納，但 runtime／contract 尚待後續 Phase。通過 G-11 policy 不等於整體資訊隔離完成。

## Migration

1. 先建立獨立 policy boundary 與隔離 fixture；不得建立 Career 場次、production factory 或呼叫／修改 legacy defaults 作為 Career defaults。
2. 本 Phase 的 fixture 驗證自動、手動、update/reset 與 `setEventParams()`／`EventStrategySettings` 讀寫均受 policy 約束、未知內容 fail closed；設定呼叫被拒後有效門檻與 position scale 不變。不得把 fixture 接入正式場次。Career actor/query 不讀 legacy raw Effect，須待未來 Career 整合 Phase 實際接線後驗收。
3. E0 已採納 Career 最終 prototype 使用有收件權限的 D2/D3 類型 News 反應；仍須另立 Career 專屬 publication／delivery contract 及事件內容／來源／頻率 Phase，不因本 ADR 擴張 Sandbox News。E4 只接入已核定能力。
4. E3 在打開 Career save/load 前完成 policy 及各啟用事件效果的 exact continuation。

## Compatibility

- 不修改 `MarketEventCatalog.defaults()` 的 ID、定義順序、權重、效果或描述；不變更 `ScenarioEventEngine` 的 legacy 行為、snapshot schema、fingerprint 與 restore 語義。
- 既有 legacy event lifecycle、同 seed 行為、reset 及舊 V1/V2 場次維持目前契約；不進行靜默 migration。
- 僅聲明目前已證實的 V1/V2 相容範圍；不代表所有歷史 V1 bytes 或 fingerprint provenance 已完整驗證。
- 內部政策不得由現有場次設定或舊存檔轉換入口選用。

## Rollback

只關閉新 Career policy 的建立／接線入口；不修改舊 catalog、舊場次或舊存檔。新 policy 若已有正式 save，必須保留其版本讀取能力或明確拒絕不支援版本，不得降寫成 V1/V2。由於本 Phase 不開啟存檔，最初 rollback 只需撤回內部 policy 接線。

## Reopen Trigger

- 改變 event policy／definition / continuation contract 或 state owner。
- 擴張 Career 對事件、News、NPC 私有狀態或 WorldEvent truth 的可見權限。
- 讓 Career 使用 Sandbox D2/D3 runtime 或改變其 latch。
- 改動 legacy defaults、definition 順序、RNG 消耗、V1/V2 migration 或 fingerprint。
- 加入直接改價、強制成交或預先指定 Pump/Shakeout/Bull Trap/Panic 結果的行為。

## 對後續 Phase 的限制與待決事項

- `3B.10G11` 只處理內部 policy foundation 與 legacy 相容性；不得建立 Career 公開入口、正式事件 allowlist、事件來源／頻率或 News 接線。
- E0 仍須決定 Career 產品規則與 event policy 使用方式。E1 交易日切片可獨立規劃；E3 在 continuation 完成前不得開存檔；E4 才能把核定 policy 接入完整 Career 垂直循環。
- Product questions：Career 的外部事件內容與來源、頻率與節奏；PRE_MARKET publication contract；`rumor_denied`／`bear_trap` 是否重新設計；是否顯示事後故事標籤及其判定方式。E0-5 已採納 News 反應方向，不能再列為未決。任何決定均不得覆寫 GDD 的湧現故事不變量。

