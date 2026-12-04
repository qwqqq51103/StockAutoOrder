# Formal Trading UI V1 Contract

狀態：`IMPLEMENTED`  
Phase：`3A — Formal Trading UI V1 Foundation & Main Trading Screen`  
日期：2026-09-20

## 1. 目的與邊界

本 contract 定義正式交易畫面如何讀取與改變一個現有的 game session。它是應用層
adapter contract，不重新定義撮合、帳務、價格、Goal、Risk 或 persistence 的 domain
ownership。

正式路徑固定為：

```text
Swing UI
  -> FormalTradingQueryFacade / FormalTradingCommandGateway
  -> GameSessionRuntime
  -> current StockMarketModel
  -> OrderBook / AccountLedger / existing strategy and event state
```

Persistence 路徑固定為：

```text
Swing UI
  -> FormalTradingCommandGateway
  -> GameSessionPersistenceService
  -> GameSessionRuntime capture / detached restore / atomic publish
```

本 phase 不建立第二個 market、account、portfolio、matching engine 或 UI state truth。

## 2. Query contract

`FormalTradingQueryFacade.snapshot()` 在同一個 `GameSessionRuntime` boundary 捕捉一個
aggregate，並回傳 immutable `FormalTradingViewSnapshot`。Projection 至少包含：

- `SessionView`：generation、tick、clock、symbol。
- `MarketSummary`：price、change、volume、best bid/ask、SMA、WAP、volatility、RSI、
  recent trend。
- `PlayerAccount`：available/frozen/total cash、available/frozen/total shares、估值、
  average cost。
- 聚合後的五檔 bid/ask `OrderLevel`。
- 僅玩家自己的 working orders；working 定義沿用 `NEW`、`OPEN`、
  `PARTIALLY_FILLED` 且 remaining > 0。
- 僅玩家自己的成交 `TradeView`。
- detached `CandleView`、公開事件與公開參與者。

所有 nested records 都以 value 欄位與 defensive immutable list 傳遞。畫面不可保留
`StockMarketModel`、`UserAccount`、`Order`、`Trader` 或其他可變 domain reference。
一次 snapshot 的欄位必須來自同一 session generation；若 session 在 capture 前後變更，
runtime boundary 使 query 失敗而不交付混合 aggregate。

## 3. Command contract

`FormalTradingCommandGateway` 是正式 UI 唯一 mutation entry：

| Command | Domain route | Result |
| --- | --- | --- |
| market buy/sell | `GameSessionRuntime.executeMarket*Result(generation, ...)` | `FILLED`、`PARTIALLY_FILLED` 或 `REJECTED` |
| limit buy/sell | `GameSessionRuntime.executeLimit*Result(generation, ...)` | `ACCEPTED` 或 `REJECTED` |
| cancel | `GameSessionRuntime.cancelPersonalOrder(generation, orderId)` | `CANCELLED` 或 `REJECTED` |
| save | `GameSessionPersistenceService.save(saveId, generation)` | `SAVED` |
| load | `GameSessionPersistenceService.loadAndPublish(saveId, generation)` | `LOADED` |

所有 command 先檢查畫面攜帶的 `SessionGeneration`。generation 不符時回傳 typed
`STALE_SESSION`，不得改變帳戶、委託簿、交易紀錄或 current session。runtime 內再以
lifecycle lock 做第二層檢查，避免 check-then-mutate race。

取消只能取消玩家本人委託，且實際取消仍由 `OrderBook` 執行；UI 不直接呼叫
`OrderBook.cancelOrder`。

## 4. Ownership matrix

| 資料／行為 | 唯一 owner | Formal UI 責任 |
| --- | --- | --- |
| session current/publish/generation | `GameSessionRuntime` | 綁定 projection 與 command token |
| matching / fill | `OrderBook` | 顯示 detached 結果 |
| cash / holdings / settlement | `UserAccount` / `AccountLedger` | 顯示 account projection |
| price change | actual committed fills | 顯示 market summary；不可自行寫價 |
| persistence capture/restore | `GameSessionPersistenceService` + runtime | 只發 save/load command |
| chart/table rows | Swing component models | 暫存畫面資料，不是 domain truth |

## 5. Information boundary

正式 UI 可顯示公開市場事實、玩家自己的帳戶／委託／成交，以及公開 participant identity
與公開描述。不得顯示或透過 projection、tooltip、command result 洩漏：

- NPC private Goal、Strategy、Belief、confidence、thesis、Risk assessment；
- NPC private cash、shares、portfolio、memory、relationship；
- 尚未送出的 NPC Order 或 debug-only truth。

Sandbox／debug surface 的真值權限不因本 contract 擴大；Career rollout 不在 Phase 3A。

## 6. Swing lifecycle contract

- `FormalTradingScreenPanel` 是 `JPanel`，由既有 `MainView` 以「正式交易」tab 掛入。
- UI worker 使用單一 daemon executor；query、command 與 file I/O 不在 EDT 執行。
- 所有 Swing model、label、chart 更新在 EDT 執行。
- refresh 使用 `AtomicBoolean` coalescing；model callback 只提出 refresh，不建立第二個
  simulation loop。
- publish/load 後 controller 呼叫 rebind；panel 清除舊 session 的 player rows，增加
  binding epoch，拒絕舊工作結果並重新抓取 snapshot。
- panel close 會停止 worker，避免關閉視窗後 listener/task 寫入已不存在的元件。

## 7. Compatibility and non-goals

既有 MainView、ControlView、legacy personal command path 與 actor modes 保留。Formal UI
是可回溯的 adapter，不取代 Core Foundation V1 或 Persistence V1。Phase 3A 不處理完整
Career/Sandbox capability gate、autosave、跨程序 save lock、完整 OHLC workspace 重做、
Belief/Goal UI、Memory、Relationship 或其他 actor migration。

## 8. Phase 3A.1 productization contract

Phase 3A.1 只調整 Formal UI 的 presentation、immutable projection consumption 與
application command feedback，不改變 Core Foundation V1、Persistence V1、OrderBook、
AccountLedger、price fill-only、generation publish 或 actor cognition ownership。

Formal screen 的 chart data path 為：

```text
CandlePatternTracker.State
→ detached FormalTradingViewSnapshot.CandleView
→ DefaultOHLCDataset + bounded volume dataset
→ FormalTradingScreenPanel
```

`CandleView` 的 `open`、`high`、`low`、`close`、`volume` 與 `bucket` 是 projection
欄位；Swing 不得由 price line 重新建造 authoritative OHLC，也不得以 UI dataset
改寫 market state。畫面可使用 bucket 作為顯示軸，closed candle history 仍遵守既有
bounded source。

`FormalTradingUiFormatter` 是玩家可見數字、方向、委託狀態與 typed command result
的集中 presentation responsibility。formatter 不判斷交易可否執行、不建立價格、不
改變 OrderBook 或 AccountLedger。

Formal desktop layout 使用 header、chart／right-sidebar split、bottom tabs；MainView
的既有 preferred／minimum window contract 與 legacy tabs 保留。視覺色彩採台灣股票
慣例（上漲紅、下跌綠），並以正負號與文字補足顏色語意。

save／load 期間 UI 僅經 `FormalTradingCommandGateway`；load 後仍必須透過 generation-bound
rebind 清理舊 projection。單一 worker、refresh coalescing、EDT apply 與 binding epoch
不得因 chart 或 table productization 被移除。

本 phase 的狀態為 `AUTOMATED_UI_ACCEPTANCE_ONLY`。目前執行環境沒有可擷取的 native
Swing window，因此 desktop screenshots、三種實際 resize 尺寸與 rendered visual
acceptance 仍是 open P2 gate；不得將此 contract 解讀為 `DESKTOP_VISUAL_ACCEPTED`。
