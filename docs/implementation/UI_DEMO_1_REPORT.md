# UI-DEMO-1 — Standalone Trading Desktop Prototype + OHLC Refresh Bug Investigation Report

## 1. Executive result

本次完成 `UI-DEMO-1` 的工程實作與 OHLC refresh root-cause 修正。獨立 Demo 已可由
production runtime／query／command／persistence boundary 組合，且沒有建立第二套市場、
撮合、帳務、portfolio 或 candle truth。因目前 Computer Use inventory 沒有可控制的
native app，沒有偽造 desktop screenshot；因此工程結果可交人工視覺驗收，但不是視覺
驗收 PASS。

```text
OHLC_REFRESH_BUG       = FIXED
TRADING_DESKTOP_DEMO   = READY_FOR_VISUAL_REVIEW
VISUAL_EVIDENCE        = UNAVAILABLE
MANUAL_VISUAL_REVIEW   = REQUIRED
Core Foundation        = FROZEN
Persistence            = FROZEN
Production default     = BELIEF_OFF
Phase 3B               = NOT STARTED
Foundation reopen      = NONE
```

## 2. Scope and frozen contracts

本次只修改 presentation、application adapter 與一個已確認為 projection bug 的
`FormalTradingQueryFacade` candle mapping。下列責任沒有重開或改寫：

- `OrderBook` 仍是唯一 matching authority。
- `UserAccount / AccountLedger` 仍是唯一 writable accounting truth。
- 價格仍只能由實際成交改變。
- `GameSessionRuntime` 仍是唯一 live session root 與 generation boundary。
- RNG、order sequence、tick ordering、Goal、Belief、Risk、actor cognition 與 persistence
  semantics 均未因 Demo 改變。
- `BELIEF_OFF`、legacy `MainView`／`ControlView`／Formal screen 均保留。

## 3. Entry point and final runtime flow

獨立入口：

```text
StockMainAction.view.trading.TradingDesktopDemo
```

由 IDE／既有 Maven classpath 啟動時，runtime flow 為：

```text
TradingDesktopDemo.main
  → GameSettings + production StockMarketModel
  → GameSessionRuntime
  → GameSessionPersistenceService
  → FormalTradingQueryFacade / FormalTradingCommandGateway
  → ModernTradingWindow (independent JFrame)
  → TradingDesktopPanel
  → reusable player-facing panels
```

資料刷新：

```text
GameSessionRuntime
  → FormalTradingQueryFacade.snapshot()
  → immutable FormalTradingViewSnapshot
  → single background query worker
  → bindingEpoch / generation check
  → Swing EDT applySnapshot()
```

玩家操作：

```text
OrderEntryPanel / detail cancel / save / load
  → scalar request callback
  → FormalTradingCommandGateway
  → existing runtime or GameSessionPersistenceService
  → typed FormalCommandResult
  → player-readable status on EDT
```

`TradingDesktopPanel` 只持有 runtime／facade／gateway 作為 lifecycle/application seam；
它不持有 `OrderBook`、`UserAccount`、`AccountLedger`、`Order` 或 NPC private state，也
不直接執行 domain mutation。`onPublished` 會遞增 `bindingEpoch`，清理舊 presentation
state，再重新取得 snapshot；關閉時停止 Swing timer、移除 session listener 並 shutdown
single worker。

## 4. 實際新增／修改 classes

### Production presentation/application adapter

| Class | 結果 |
| --- | --- |
| `StockMainAction.view.trading.TradingDesktopDemo` | standalone demo composition root；使用 production `StockMarketModel`／runtime，不創造第二個遊戲。 |
| `ModernTradingWindow` | 獨立 `JFrame`、menu theme switch、save/load／refresh composition；不改 `MainView`。 |
| `TradingDesktopPanel` | single worker、250ms coalesced presentation refresh、generation／binding epoch、command routing、session listener lifecycle。 |
| `TradingHeaderPanel` | 市場與玩家狀態分區顯示。 |
| `MarketChartPanel` | detached OHLC／volume chart、bounded 240、完整 dataset replacement。 |
| `OrderBookPanel` | 五檔賣／買委託簿及 best bid／ask／spread。 |
| `OrderEntryPanel` | 買進／賣出、市價／限價、數量／價格驗證、估算金額、save/load controls。 |
| `PortfolioSummaryPanel` | 玩家帳戶／持倉及安全 derived metrics。 |
| `TradingDetailPanel` | 持倉、委託、成交、市場資訊、參與者、公開事件 tabs。 |
| `TradingStatusBar` | INFO／SUCCESS／WARNING／ERROR 的玩家可讀回饋。 |
| `FormalTradingQueryFacade` | 修正 bounded candle suffix 的 absolute bucket mapping。 |
| `UiTokens` / `UiThemeManager` | light palette seam 與 theme palette order 收尾；不改 domain。 |

### Tests

- `FormalTradingCandleProjectionTest`：連續 260 ticks、bounded suffix、bucket 順序、
  OHLC validity、非負成交量與 live bucket continuity。
- `MarketChartPanelTest`：invalid duplicate bucket 不清除上一個有效 dataset；300 根輸入
  僅顯示 bounded 240 根。
- `TradingDesktopPanelTest`：production facade／gateway／runtime composition、detached
  snapshot、private cognition exclusion、generation rebind 與 close lifecycle。

## 5. OHLC refresh bug investigation

### 5.1 Trace and reproduction

已沿呼叫鏈檢查：

```text
CandlePatternTracker
  → FormalTradingQueryFacade.captureCandles
  → FormalTradingViewSnapshot.CandleView
  → MarketChartPanel / existing Formal chart
  → JFreeChart dataset
  → EDT apply / repaint
```

在超過 bounded closed-candle history 後，detached projection 會出現類似：

```text
closed suffix = 0,1,...,19
live bucket   = 21
```

這不是合法的連續 presentation sequence；回歸測試會在應為第一個 absolute bucket `1`
時取得 `0`，並因此重現問題。`CandlePatternTracker` 的 bounded deque 本身沒有被改寫，
也沒有發現 duplicate authoritative candle 或 trade-history reconstruction。

### 5.2 Root cause

`CandlePatternTracker.State` 的 closed candle 是 bounded suffix，live candle 的 `bucket`
則是 simulation 的 absolute bucket。舊的 `captureCandles` 對 closed suffix 重新以 `0`
開始編號，再把 absolute live bucket 接到尾端，造成 closed 與 live 使用兩套座標系。history
滾動後就會出現 backward／gap sequence；chart dataset 可能因此拒絕、錯位或在 refresh
期間呈現空畫面。

### 5.3 Fix

現在 closed candle projection 的第一個 bucket 為：

```text
firstClosedBucket = state.bucket() - closedCount
```

接著依序產生 contiguous absolute bucket，live candle 使用原本的 `state.bucket()`。
這只修正 immutable projection mapping，沒有修改 tracker history、成交、價格或市場
狀態。

`MarketChartPanel` 每次 valid apply 都先從同一份 `CandleView` 建立 OHLC／volume replacement
datasets，再在 EDT 一次替換兩個 plot dataset；plot notification 在替換期間關閉，避免
`dataset.clear → empty repaint → add` 的 transient empty path。非法 bucket／OHLC 不會
清空上一個有效畫面。`clear()` 只在明確 session rebind 時使用，不是正常 refresh workaround。

沒有使用 sleep、額外高頻 timer、忽略例外、減慢 simulation、duplicate candle 或從
trade history 重新推導 OHLC 的修法。

## 6. Reusable UI and product behavior

### 6.1 Layout and information hierarchy

```text
header: 市場狀態 | 玩家資產／現金／持股
main:   OHLC + volume chart | 五檔 order book | order entry
lower:  持倉 | 委託 | 成交 | 市場資訊 | 參與者 | 公開事件
footer: 操作結果／公開狀態
```

`ModernTradingWindow` 預設 1440×900，minimum size 為 1120×720；layout target 包含
1280×720、1440×900、1600×900、1920×1080。由於本環境沒有 native app surface，這些
尺寸的實際 rendered readability 仍待人工驗收，不能由 headless tests 代替。

### 6.2 Chart

圖表顯示 body、wick、open/high/low/close、volume、bucket／price axes，使用最近最多
240 根 presentation window。成交量與價格由同一份 `CandleView` projection 建立；沒有
第二份 authoritative history。

### 6.3 Order book and order entry

Order book 顯示賣 5 至賣 1、買 1 至買 5、price／quantity 與 best bid／ask／spread。
Order entry 明確區分買進／賣出、市價／限價；市價停用 price field，限價才啟用；數量
必須是正整數，但沒有新增 domain 未定義的整張限制。估算金額明確標示 estimate，實際
成交仍由既有 gateway／OrderBook 決定。

### 6.4 Theme and conventions

- 既有 FlatLaf bootstrap 與 `UiTokens` 保留，新增 light palette 供 independent window
  切換；dark／light 都不改 gameplay mode。
- Taiwan convention：上漲／買進為紅、下跌／賣出為綠，並保留正負號與文字，不只靠顏色。
- 玩家畫面不顯示 Belief、Goal、GoalThesis、GoalDecision、RiskAssessment、private
  Strategy、Memory、Relationship、NPC private portfolio 或 future OrderIntent。

## 7. Boundary audits

| Audit | Result | Evidence |
| --- | --- | --- |
| UI second truth | `0` | chart 只消費 `CandleView`；沒有本地 candle history owner。 |
| private cognition leak | `0` | trading package 對 `BeliefView`、`GoalDecision`、`GoalThesis`、`RiskAssessment`、`OrderIntent` 等搜尋無匹配。 |
| direct domain mutation | `0` | command 僅經 `FormalTradingCommandGateway`；Demo 只在 composition root 建立 production model。 |
| EDT discipline | `PASS` | background query／command，EDT apply／clear／theme／dataset mutation。 |
| listener lifecycle | `PASS` | add/remove session listener 對稱；close 停止 timer 與 worker。 |
| refresh coalescing | `PASS` | single `refreshQueued`，沒有第二個 simulation loop。 |
| save/load/rebind | `PASS` | gateway + existing persistence service + binding epoch。 |
| RNG insertion | `0` | trading package 沒有新增 Random／UUID.randomUUID／Math.random。 |
| formal/debug separation | `PASS` | standalone player-facing panels；legacy／ControlView 保留。 |

## 8. Test and verification result

### Targeted

```text
mvn -q -Dtest=FormalTradingCandleProjectionTest,MarketChartPanelTest,TradingDesktopPanelTest test
4 tests / 0 failures / 0 errors / 0 skipped
```

### Full regression

```text
mvn -q test
588 tests / 0 failures / 0 errors / 2 skipped
```

另外已完成：

```text
mvn -q -DskipTests compile = PASS
git diff --check            = PASS（exit code 0；Git 僅回報既有換行格式 warning）
```

完整 regression 包含既有 core、OrderBook、accounting、actor、goal／belief、persistence、
legacy Swing 與 UI modernization 測試；未因本次 Demo 修改任何 golden behavior。

## 9. Computer Use and visual evidence

本次呼叫 Computer Use inventory 後得到：

```text
apps = []
```

只有瀏覽器 surface，沒有可選取的 native Swing app，且目前 CUA API 沒有可用的 native
window listing。故本 phase 不產生 before／after screenshot，也不把 headless／dataset／
offscreen evidence 冒充 rendered visual evidence。

```text
Before screenshots = UNAVAILABLE
After screenshots  = UNAVAILABLE
Visual decision    = DESKTOP_VISUAL_ENVIRONMENT_UNAVAILABLE
Next human action  = 在可控制 native desktop 的環境啟動 Demo，檢查 1280×720、1440×900、
                     1600×900、1920×1080，並擷取畫面作人工驗收
```

## 10. Severity and acceptance matrix

```text
P0 = 0
P1 = 0
P2 = 1（native visual evidence unavailable；不影響工程 correctness）
```

| Decision | Result |
| --- | --- |
| OHLC_REFRESH_BUG | `FIXED` |
| TRADING_DESKTOP_DEMO | `READY_FOR_VISUAL_REVIEW` |
| Desktop visual acceptance | `MANUAL_VISUAL_ACCEPTANCE_REQUIRED` |
| Core foundation reopen | `NONE` |
| Persistence changes | `NONE` |
| MainView／legacy replacement | `NO` |
| Phase 3B | `NOT STARTED` |

## 11. Intentional behavior differences

- Demo 是獨立 `JFrame`，因此與 `MainView` 的 legacy tab 同時存在；這是 rollback／comparison
  surface，不是 production promotion。
- chart 正常 refresh 改成 replacement dataset，不保留中間 empty repaint；明確 rebind 時
  仍會先清理舊 binding，再接受新 session snapshot。
- Demo 使用 250ms presentation refresh coalescing；simulation tick speed 與 authoritative
  market update 沒有因此變慢或另立 loop。
- UI 顯示的是 detached public/player projection；private actor cognition 的不可見性是
  intentional behavior，不是資料缺失 bug。

## 12. Remaining risks and recommended next

剩餘風險只集中在沒有 native screenshot 的 P2 visual gate：實機 DPI、字型、JFreeChart
axis readability、split-pane 比例、table column 寬度、focus／keyboard usability 與
window resize 尚未由 Computer Use 證明。下一步是：

1. 在可控 native desktop 環境啟動 `TradingDesktopDemo`。
2. 擷取 whole window、chart/order book、order entry、lower tabs，以及指定尺寸畫面。
3. 若視覺驗收通過，再由人工決定是否將 Demo 的 reusable panels 回接正式 product surface。

本報告不授權 promotion、不開始 Phase 3B，也不開始任何後續 gameplay／actor migration。

## 13. Git diff summary

本次 relevant diff：

- 1 個 production projection fix：`FormalTradingQueryFacade.captureCandles`。
- 10 個 standalone demo／reusable Swing production classes。
- 2 個 UI theme／token compatibility updates。
- 3 個 targeted test classes（合計 4 tests）。
- 1 個 architecture contract update、1 個 gap tracking update、1 個 implementation report。

工作樹本來就包含前述 phases 的大量既有修改；本報告不把那些既有變更誤列為本次
UI-DEMO-1 scope，也沒有執行 reset／clean／revert。

## 14. Stop state

```text
UI-DEMO-1 = COMPLETE_FOR_ENGINEERING_SCOPE
OHLC_REFRESH_BUG = FIXED
TRADING_DESKTOP_DEMO = READY_FOR_VISUAL_REVIEW
MANUAL_VISUAL_ACCEPTANCE_REQUIRED
STOP
```
