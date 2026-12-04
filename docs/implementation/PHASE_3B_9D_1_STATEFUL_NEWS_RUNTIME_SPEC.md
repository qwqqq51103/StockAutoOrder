# Phase 3B.9D.1：隔離的 Stateful News Delivery Runtime

## 狀態

Implementation 與獨立 Reviewer Gate 已完成（PASS，無未解 P0／P1）。此 Phase 僅接線到測試用隔離場次；只處理 News delivery，不輸入或持有 `WorldEvent` 真值；不啟用產品新聞玩法，也不代表 GDD Slice D 已完成。

## Phase ID

`3B.9D.1`

## Goal

在隔離場次中，讓 `StockMarketModel` 成為 stateful News delivery 的唯一 owner，依模擬 logical tick 投遞收件者限定的 immutable 消息，並證明獨立新聞 latch 能封住該場次的 snapshot、save、root-bound read／load 及 publish。D.1 的輸入只有 `NewsDeliveryPlan`；`WorldEvent` 仍只是 3B.9D.0 DTO，尚無 runtime truth owner。

## In Scope

- 新增 package-private stateful news delivery runtime，保存 fixture 的 pending delivery 與已送達資料；只依傳入的 logical tick 推進，不持有 `WorldEvent`。
- 透過 package-private factory 在 `StockMarketModel` 建立時以單一操作安裝 runtime 並 latch 新聞狀態；factory 在回傳 model 前先處理 tick 0 到期消息。只允許建立未加入 session root 的隔離測試場次。
- 在 `runSimulationTick()` 的 lifecycle lock 內推進 runtime；不得抽取 legacy event RNG，也不得改變 legacy event、訂單簿或角色行動。
- 提供僅供同一 model package 測試使用的 recipient query，回傳 immutable `DeliveredNews`，不公開 pending delivery 或 `WorldEvent` 真值。
- 加入與 G-06 分離且不可解除的新聞 persistence latch，涵蓋 snapshot capture、root-bound persistence permission check 與 session publish gate。
- 更新 G-09 gap 與 Phase report，明示 D.1 仍不代表 Slice D 可玩功能完成。

## Out of Scope

- 不建立正式事件目錄、seeded 產品事件、可信度、傳播機率、可見範圍、持續時間或消化等產品規則。
- 不連接玩家或 NPC 的正式查詢入口、Observation、Belief、Goal、OrderIntent 或 market behavior。
- 不修改 `ScenarioEventEngine`、raw legacy `Effect`、Effect 撤單路徑、market query／dashboard／事件設定入口、UI、OrderBook、帳務或存檔 schema。
- 不實作跨日 Career、精確 continuation 或原生 UI。
- 不將 fixture 的 tick、sequence 或 recipient 當成產品預設。

## Architecture Decision Reference

- `docs/architecture/adr-event-news-separation.md`
  - Event／News separation ADR
  - 2026-11-05「隔離的 Stateful News Delivery Runtime」addendum
- `docs/implementation/PHASE_3B_9D_0_EVENT_NEWS_DELIVERY_CONTRACT_SPEC.md`
- `docs/implementation/PHASE_3B_9D_0_EVENT_NEWS_DELIVERY_CONTRACT_REPORT.md`

## Dependencies

- 3B.9D.0 的 `WorldEvent`、`NewsItem`、`NewsDeliveryPlan`、`DeliveredNews`、`NewsDeliveryContract` 已存在。
- G-06 latch 已實作；新聞 latch 必須獨立檢查，不能由 mode 切換、G-06 狀態改變或 restore 流程解除。
- 不依賴 D2.3 Schema 2 release gate，因本 Phase 不增加持久化格式，隔離場次必須 fail closed。
- 不需採納產品規則；產品內容留至後續新聞玩法 Phase。

## Affected Modules／Files／Contracts

預期新增：

- `StockMainAction/src/main/java/StockMainAction/model/StatefulNewsDeliveryRuntime.java`
- `StockMainAction/src/test/java/StockMainAction/model/StatefulNewsDeliveryRuntimeTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelNewsLifecycleTest.java`
- persistence gate 的定向測試；依既有套件命名與 package boundary 放置。

預期修改：

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：隔離 fixture runtime owner、logical-tick 推進、recipient query、新聞 latch 與 snapshot gate。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：`publishAtBoundary` 在 root/session generation 變更前檢查 current model 新聞 latch。
- `docs/architecture/gaps.md` 與本 Phase report。

不得修改 legacy Event／Effect、actor 決策、UI、OrderBook／帳務、codec／repository／schema，或 D2.3 的既有保存格式。

## Acceptance Criteria

1. **Logical tick 推進：** runtime 只依 model logical tick 處理投遞；同一 tick 重複推進不重複送達，較早 tick 不得倒退處理。
2. **投遞與收件者隔離：** 到期前的 fixture 消息不可查到；query 僅回傳指定 recipient 的 `DeliveredNews`，不可含 pending plan、world truth 或其他 recipient 資料。
3. **穩定排序與 sequence：** 依 `(deliverAtTick, sequence)` 排序。不得以最大 sequence 作唯一 cursor；較早 tick sequence 較大、較晚 tick sequence 較小時，兩則消息仍都可投遞。
4. **Immutable projection：** 查詢結果與其中消息不可由呼叫者修改；query 不回傳 runtime 的 pending／truth state。
5. **單一 model owner：** fixture runtime 只由 `StockMarketModel` 持有；建立 factory 在 model 對呼叫端可見前安裝 runtime 並處理 tick 0，之後只由 `runSimulationTick()` 在 lifecycle lock 內推進；package-private seam 不能從 production entry 或 session root 呼叫。
6. **Latch 在先且不可解除：** fixture runtime 與新聞 latch 必須由建立 factory 在回傳 model 前一同建立；不暴露可在一般 model 任意 tick-0 輸入後再安裝的 setter，且沒有 disable/reset seam。
7. **Capture fail closed：**一般 snapshot、validation-only capture 與共用 detached recapture capture gate 都拒絕新聞 latch 場次，不得有只檢查 G-06 而略過新聞 latch 的路徑。
8. **Root persistence fail closed：**目前場次的 save、root-bound read／load，以及直接 `GameSessionRuntime.publish` 在 repository I/O 或 root/session generation 變更前拒絕。測試確認 repository read/write 計數為 0，publish 後 generation 與 current session 不變。
9. **G-06 獨立：**新聞拒絕不依賴 G-06 latch；切換 G-06 狀態或 restore flow 不得解除新聞 latch。至少以 G-06-off 的隔離 session 證明 root persistence gate 生效。
10. **Legacy／restored 相容：**一般直接建構、production factory 與 restored-origin model 不會安裝此測試 runtime 或 latch；runtime 接線不得改變 legacy `ScenarioEventEngine` 狀態、RNG 抽取順序或既有角色行動。
11. **無產品行為擴張：**fixture 不會註冊成新場次預設，不影響 actor 行為、價格、撮合、新聞 UI 或玩家公開查詢。

## Test Strategy

僅執行風險相稱的定向測試、專案 compile 與 `git diff --check`；不跑完整 Maven suite、soak 或 UI/native 驗收。

- `StatefulNewsDeliveryRuntimeTest`：tick 0／後續到期可見性、recipient 隔離、排序、跨 tick sequence 回退、重複推進、immutable projection。
- model lifecycle 測試：model tick 推進、fixture 外 runtime 關閉、legacy event/RNG 未受影響。
- persistence gate 測試：snapshot/validation capture、save/read/load、直接 publish 在 I/O 或 root mutation 前拒絕。
- Reviewer 逐條核對 AC、legacy/restored 相容、persistence bypass path、diff 範圍與 residual risk；未解決 P0/P1 不得標 Done。

## Expected Evidence

- D.1 runtime 及 model owner 的精簡 diff，測試可證明不同 recipient／delivery tick 的不可變投遞結果。
- 獨立新聞 latch 對 snapshot 與 root-bound save/read/load/publish 全面 fail closed 的定向測試結果。
- Compile 與 diff check 通過；無 legacy event、actor、OrderBook、UI 或存檔格式變更。
- Implementation report 對應 AC 結果，明確保留「非產品新聞玩法、沒有 NPC reaction、沒有跨日 Career／continuation」狀態。

## Risks

- fixture seam 若變成可從 production 呼叫的公開入口，可能形成未受產品規則控制的新聞啟用路徑。
- 若只 gate `captureSnapshot()`，validation-only capture 或 root-bound publish 仍可繞過。
- 以全域最大 sequence 作 cursor，可能漏掉較晚 tick 的低 sequence 消息。
- `NewsRecipientId` 本身不是身份授權；D.1 只以 package-private fixture query 測試，正式 query 須由後續可信身份來源綁定。
- D.1 沒有產品事件或角色 reaction；report／Gaps 不得將它描述成已完成新聞玩法。

## Rollback

移除新增 runtime、fixture seam、新聞 latch 接線與對應測試；保留 3B.9D.0 DTO／contract 與既有 legacy event／persistence。不得回寫或降寫任何缺少新聞狀態的 schema。

## Open Questions

- 若 publish gate 測試需要新增公開 test API、修改 restore protocol 或建立可由 production 選取的測試模式，停止並重開 ADR；優先使用既有 package-private 測試 seam。
- `listSaves`／`deleteSave` 不讀取或替換 current session，依既有 persistence service 邊界維持可用；D.1 封鎖 current session save/read/load/publish。
- 可信度、角色差異、消息傳播與正式 recipient 授權留待後續產品決策，D.1 不補值。

## Implementer Boundary

只修改上述 runtime、`StockMarketModel` fixture/tick/persistence gate、`GameSessionRuntime.publish` gate、對應定向測試及進度文件。若需新增公開 API、改 legacy event 行為、接真實 NPC／玩家 query、加入產品數值或改存檔格式，停止相關工作並回報，不得自行擴大 scope。
