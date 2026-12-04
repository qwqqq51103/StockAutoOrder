# UI Architecture V1

狀態：`ENGINEERING_ACCEPTED_WITH_MANUAL_VISUAL_ACCEPTANCE_REQUIRED`
Phase：`UI-M1 → UI-M10`
日期：2026-09-21

## 1. 目的與非目標

本文件定義 Java Swing player-facing UI 的 V1 責任邊界與 migration 結果。這是
presentation／application adapter 架構，不重新定義市場、帳務、撮合、價格、RNG、
Persistence 或角色認知。

本次 modernization 只處理：

- desktop LAF bootstrap、共用 UI tokens、classpath resource seam；
- Formal Trading 的資訊層級、表格／圖表／下單呈現與空狀態；
- MainView 的正式 tab 生命週期與 legacy coexistence；
- ControlView 的 player／sandbox visibility seam；
- EDT、worker、generation epoch、rebind 與 close race 的 presentation hardening；
- documentation、static boundary audit 與 automated acceptance。

本次不處理：Core Foundation、Persistence contract、OrderBook、AccountLedger、價格
語意、RNG、order sequence、Goal、Belief、Risk、actor runtime、Phase 3B 或新玩法。

## 2. Runtime layering

```text
GameSessionRuntime
        │
        ├── FormalTradingQueryFacade.snapshot()
        │       └── immutable FormalTradingViewSnapshot
        │
        └── FormalTradingCommandGateway
                ├── trading/cancel commands
                └── save/load commands
                         │
                         ▼
                 TradingDesktopPanel
                         │
          UiTokens / UiTableSupport / UiResourceManager
                         │
                 Swing components on EDT
```

`TradingDesktopPanel` 不持有 `StockMarketModel`、`OrderBook`、`UserAccount`、
`AccountLedger`、`Order` 或 NPC private state。查詢資料由 facade 在同一 runtime
generation boundary detached 後交給 UI；任何 mutation 只能通過 command gateway。

`FormalTradingScreenPanel` 保留為 Phase 3A compatibility／rollback surface，不再是
production player-facing tab 的預設 owner。

legacy `MainView`、`ControlView`、`OrderViewer` 與其他舊 panel 仍保留為相容 surface。
它們不是新的 authoritative domain owner；本次只建立共用 presentation seam，沒有一次性
重寫 legacy domain coupling。

## 3. Ownership matrix

| 責任 | 唯一 owner | UI 允許的工作 |
|---|---|---|
| 撮合／成交 | `OrderBook` | 顯示 detached result；不直接撮合 |
| 資金／持股／結算 | `UserAccount`／`AccountLedger` | 顯示 projection；不直接寫帳 |
| 價格 | 實際成交結果 | 顯示 market summary／chart；不由畫面造價 |
| live session／generation | `GameSessionRuntime` | 攜帶 generation token，接受 rebind |
| save/load | `GameSessionPersistenceService` | 經 gateway 發 command，顯示 typed feedback |
| public chart data | `FormalTradingViewSnapshot.CandleView` | 轉成 JFreeChart dataset，不重建真相 |
| player-facing formatting | `FormalTradingUiFormatter` | 格式化，不判斷交易可否執行 |
| theme／presentation | `UiTokens`、`UiThemeManager` | 套用視覺 token，不改 domain state |

## 4. UI-M1～M10 實作結果

| Phase | 結果 | 主要 evidence |
|---|---|---|
| UI-M1 | `PASS` | `UiThemeBootstrap`、`UiResourceManager`、Maven compile |
| UI-M2 | `PASS` | `UiTokens`、`UiTableSupport`、formatter integration、targeted tests |
| UI-M3 | `PASS` | Formal header／order book／order entry／typed feedback |
| UI-M4 | `PASS` | MainView formal tab shell、palette-aware dock、duplicate guard |
| UI-M5 | `PASS` | immutable OHLC bounded window、table formatting、empty states |
| UI-M6 | `PASS` | `ControlView.setSandboxToolsVisible` state seam、default hidden |
| UI-M7 | `PASS` | legacy tabs retained、formal tab remains primary／rollback surface |
| UI-M8 | `PASS` | EDT rebind、epoch guard、worker rejection／close hardening |
| UI-M9 | `REVIEW` | native Swing surface unavailable；需人工 visual acceptance |
| UI-M10 | `PASS_ENGINEERING` | docs、audit、full regression；visual remains manual gate |

## 5. Formal Trading presentation contract

畫面 hierarchy 為：

1. header：市場（symbol、current price、change、volume、best bid／ask、spread）與玩家
   （total assets、available cash、shares）分區顯示；
2. main workspace：OHLC／volume chart、五檔買賣盤、交易命令；
3. detail tabs：帳戶／持倉、我的委託、我的成交、市場資訊、市場參與者；
4. status：公開事件與操作結果。

市價／限價、買進／賣出、估算金額及非保證成交價均在 UI 上明確標示。市價的 price
field disabled；限價才啟用。估算只是 presentation estimate，實際價格仍由撮合結果
決定。

Chart 使用 `CandleView.open/high/low/close/volume/bucket`，只顯示最近 bounded window
（目前 240 根），不改動 authoritative candle history。台灣股票語境的上漲／買進為紅、
下跌／賣出為綠，並同時使用正負號與文字，不只依賴顏色。

## 6. Thread、generation 與 lifecycle

- Swing component、table model、chart dataset、label mutation 只在 EDT。
- facade query、command、save/load 不在 EDT 執行；Formal screen 仍使用單一 daemon
  worker。
- `refreshQueued` coalesces refresh request；不新增第二個 simulation loop 或高頻 timer。
- `bindingEpoch` 使 load／publish 後的舊 snapshot 不可寫回新 session。
- rebind 入口使用 `UiThread.runOnEdt`，清除舊 rows／chart dataset／status，再提出新 query。
- close 與 worker rejection race 會 fail closed；關閉後不再 publish UI result。
- MainView 重裝 Formal tab 時先移除舊 component、close 舊 worker，再插入新 tab，避免
  duplicate tab、listener 或 worker 殘留。

## 7. Information boundary

正式 UI 僅使用公開市場 projection、玩家自己的 account／orders／trades、公開事件與
公開 participant description。以下不得進入正式畫面或其 projection：Belief、Goal、
GoalThesis、GoalDecision、RiskAssessment、private Strategy、Memory、Relationship、
NPC portfolio／cash／shares、future OrderIntent、debug truth。

本次 static audit 對 `src/main/java/StockMainAction/view` 未發現 private cognition import；
Formal facade 的 participant projection 只使用 public identity／description。ControlView
的 matching／main-force intervention tabs 仍由既有 sandbox visibility gate 控制，並未搬入
Formal Trading。

## 8. Resource、theme 與 rollback

- `UiThemeBootstrap` 是 startup LAF policy 的唯一新入口，保留 FlatDarkLaf → system LAF
  fallback；production default 與 domain mode 不變。
- `UiThemeManager` 維持既有 `apply(boolean, Component)` compatibility API，dark defaults
  改由 `UiTokens` 提供。
- `UiResourceManager` 使用 classpath lookup；不存在的 icon 會回傳 null，不依賴 process
  working directory。既有 `OrderViewer` icon 已改走此 seam。
- legacy tabs 不刪除，Formal screen 可移除／重裝；若 productization regression，保留
  legacy surface 與原有 command route 作 rollback。

## 9. Static audit checklist

| Audit | 結果 |
|---|---|
| UI second truth | `0`：chart 只由 `CandleView` 建 dataset |
| private cognition leak | `0` 個 Formal／view private cognition import |
| direct Formal domain mutation | `0`：只經 facade／gateway |
| EDT boundary | `PASS`：EDT apply + `UiThread` rebind |
| listener／worker lifecycle | `PASS`：single worker、close shutdown、duplicate formal tab guard |
| save/load/rebind | `PASS`：existing generation guard + rebind tests |
| trading command route | `PASS`：gateway tests + existing command regression |
| theme switching | `PASS`：UiThemeManager compatibility test |
| legacy classification | `PASS`：Formal primary；legacy retained；sandbox tabs gated |

## 10. Freeze statement

```text
Core Foundation V1 = FROZEN
Persistence V1      = FROZEN
Production Default  = BELIEF_OFF
Phase 3B            = NOT_STARTED
```

如果後續發現 UI operation 造成帳務、撮合、price、persistence 或 session ownership
破壞，必須停止並標記 `FOUNDATION_REOPEN_REQUIRED`；視覺偏好、間距、字體、table sizing
或需要新增 projection 欄位本身不是 reopen 理由。

## 11. UI-DEMO-1 standalone desktop composition

`UI-DEMO-1` 新增的 `TradingDesktopDemo` 仍是獨立的 `JFrame` composition root，並
保留作為 demo／manual visual review 入口。UI-PROMOTION-1 將同一個
`TradingDesktopPanel` composition 安裝到 production `MainView` 的正式 tab；不刪除
`FormalTradingScreenPanel`、`MainView` 或 `ControlView`。它們只重用同一個 production
session 與 application boundary：

```text
TradingDesktopDemo
  → GameSessionRuntime
  → FormalTradingQueryFacade
  → immutable FormalTradingViewSnapshot
  → TradingDesktopPanel / reusable trading panels

Order entry / cancel / save / load
  → FormalTradingCommandGateway
  → existing runtime / GameSessionPersistenceService
```

`TradingDesktopPanel` 只負責生命週期、refresh coalescing、generation／binding epoch
與 EDT composition；`TradingHeaderPanel`、`MarketChartPanel`、`OrderBookPanel`、
`OrderEntryPanel`、`PortfolioSummaryPanel`、`TradingDetailPanel` 與
`TradingStatusBar` 都只消費 immutable projection 或向上回傳 scalar command request。
Demo 不建立第二個 `OrderBook`、帳戶、portfolio、candle history 或市場 simulation。

OHLC 圖表由 `CandleView` 建立完整替換的 JFreeChart OHLC／volume datasets；正常
refresh 不經過 `clear → empty repaint → add`，非法 bucket／OHLC projection 會保留
上一個有效畫面。bounded 240 根只是 presentation window，不改 authoritative candle
history。native desktop screenshot 若不可取得，只能標示
`DESKTOP_VISUAL_ENVIRONMENT_UNAVAILABLE`，不得將 headless／offscreen test 宣稱為
視覺驗收。

## 12. UI-PROMOTION-1 production integration

production application 的正式入口現在是：

```text
StockMarketSimulation
  → StockMarketController
  → MainView.installProductionTradingDesktop(...)
  → TradingDesktopPanel
  → FormalTradingQueryFacade / FormalTradingCommandGateway
```

`TradingDesktopPanel` 與 standalone demo 共用相同的 query／command／persistence
boundary、single worker、refresh coalescing、EDT apply、generation guard 與
`GameSessionRuntime.SessionListener` rebind。controller 的 session publish callback
只保留對 legacy screen 的 explicit rebind；production panel 自己接收 publish event，
避免同一次 publish 重複遞增 binding epoch。

legacy surface classification：

| Surface | UI-PROMOTION-1 分類 | 說明 |
|---|---|---|
| `TradingDesktopPanel` | `KEEP_PRODUCTION / MIGRATED` | accepted player-facing formal tab |
| `TradingDesktopDemo` / `ModernTradingWindow` | `KEEP_DEBUG / KEEP_ROLLBACK` | standalone visual／integration entry |
| `FormalTradingScreenPanel` | `KEEP_ROLLBACK / KEEP_COMPATIBILITY` | 舊正式 tab，保留可回退安裝 |
| `ControlView` | `KEEP_DEBUG / HIDDEN_FROM_PLAYER` | 不再 dock 到 production workspace，仍供 debug／rollback |
| `OrderViewer`、`TransactionHistoryViewer` 與舊 tabs | `KEEP_ROLLBACK / KEEP_DEBUG` | 不盲刪除，沿用既有開啟路徑 |

若 promoted panel 建構失敗，controller 會嘗試安裝 legacy formal screen；此 fallback
不改變任何 domain owner。promotion 仍不改變 `OrderBook`、`UserAccount /
AccountLedger`、`GameSessionRuntime`、persistence、價格或玩法語意。
