# UI-DEMO-2 — Player Information Architecture & Visual Readability Report

日期：2026-09-22  
範圍：`TradingDesktopDemo` standalone desktop prototype 與共用 presentation component  
狀態：

```text
UI_DEMO_2_ENGINEERING = PASS
TRADING_DESKTOP_DEMO = READY_FOR_VISUAL_REVIEW
VISUAL_EVIDENCE = UNAVAILABLE
MANUAL_VISUAL_ACCEPTANCE = REQUIRED
CORE_FOUNDATION = FROZEN
PERSISTENCE = FROZEN
PRODUCTION_DEFAULT = BELIEF_OFF
PHASE_3B = NOT_STARTED
```

## 1. 結論

UI-DEMO-2 的工程範圍已完成。standalone Demo 已完成玩家資訊層級、文字、版面、主題、
OHLC 圖表、五檔、下單、持倉、詳細資料 tabs、狀態訊息與重繪生命週期的 presentation
整理；所有交易命令仍經既有 gateway，Save／Load 仍經既有 persistence route。

本次完整回歸為 591 tests、0 failures、0 errors、2 skipped。Computer Use 可啟動 Java
process，但目前 session 回報 `apps=[]`，沒有可操作的 native Swing window，因此不能把
工程測試宣稱成視覺驗收。下一個必要動作是人工在可擷取 native desktop 的環境檢查實際
字級、間距、表格密度、圖表可讀性與四種視窗尺寸。

P0：0。P1：0。P2：1，原因是目前環境沒有可保存的 native screenshot；這是驗收環境限制，
不是已觀察到的 domain 或 UI mutation defect。

## 2. Scope 與未變更的 frozen contract

本 phase 只修改 standalone Demo、presentation token/helper、UI formatter、UI projection
consumption 與測試。沒有把 Demo 提升成 MainView、沒有刪除 legacy UI，也沒有開始 Phase 3B。

以下責任保持不變：

- `OrderBook` 仍是唯一撮合 authority。
- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- 價格仍只能由實際成交改變。
- `GameSessionRuntime` 仍是 authoritative live session root。
- `FormalTradingQueryFacade`／`FormalTradingCommandGateway`／
  `GameSessionPersistenceService` 的 boundary 未被繞過。
- RNG、order sequence、Goal、Belief、Risk、actor cognition 與 persistence semantics 未被 UI 改動。

## 3. 修改前 audit

修改前的 standalone Demo 有下列玩家體驗問題：

| 問題 | 原狀 | 處理 |
|---|---|---|
| Header | `Generation`、`Tick` 與市場／帳戶混在一起 | 改為市場主資訊與「我的資產」分區 |
| Chart | 只呈現 close line，x 軸顯示 `K線 bucket`，稀疏資料可能出現負範圍 | 改用既有 `CandleView` 的 OHLC／volume projection，隱藏工程軸標籤並 bounded range |
| 五檔 | 買賣方向與賣盤掃讀順序不符合玩家視線 | 改為賣五→賣一、買一→買五，並補 best bid／ask／spread |
| 下單 | Save／Load 與 order entry 混在同一張卡；CTA 太泛 | Save／Load 移到「遊戲」選單；CTA 帶方向與命令語意 |
| 持倉 | 垂直欄位造成大量空白 | 改為 compact holdings table 與 empty state |
| 詳細 tabs | Tick／工程欄位可見，空資料缺乏語意 | 移除玩家不需要的欄位，補 readable empty state |
| Theme | dark palette 未完整套用至 table／input／scroll pane | 由共用 presentation helper 遞迴套用 token |
| Status | 顯示 Session／Tick 等 runtime 名詞 | 僅保留玩家可理解的狀態回饋 |

## 4. 最終資訊架構與 layout

Demo 的視線順序為：

1. 市場：股票、現價、漲跌、漲跌幅、買一／賣一／價差。
2. 玩家：總資產、可用現金、持股與 frozen account summary。
3. 價格圖：OHLC candles 與 volume。
4. 五檔：賣盤、買盤、best bid／ask／spread。
5. 下單：買進／賣出、市價／限價、價格／股數、估算與 CTA。
6. 下方 tabs：持倉、委託、成交、市場資訊、市場參與者、公開事件。
7. 最底層：Save／Load 結果、交易結果與其他 player-facing status。

`TradingDesktopPanel` 使用既有 split-pane layout，使 chart 取得主要彈性空間；
`ModernTradingWindow` 的 minimum size 保持 desktop 可用下限，沒有使用絕對座標。
目標尺寸為 1280×720、1440×900、1600×900、1920×1080；實際 rendered screenshot 尚未
能在本環境取得，故這些尺寸仍是人工驗收項目。

## 5. 實際新增／修改 classes

### 新增／共用 presentation

- `StockMainAction.view.ui.UiPresentationSupport`：遞迴套用共用 palette、table header、
  selection、input、scroll pane、tabs 與 chart surface。
- `StockMainAction.view.ui.UiTokens`：補足 elevated／input／selection 的 light/dark token。

### Standalone Demo panels

- `TradingHeaderPanel`：市場主資訊與玩家資產分區，current price 為最高層級。
- `MarketChartPanel`：OHLC body／wick／volume、sparse non-negative display range、current
  price marker；維持 `CandleView` immutable projection source。
- `OrderBookPanel`：五檔排序、檔位／價格／數量欄、best bid／ask／spread 與 empty state。
- `OrderEntryPanel`：買／賣 toggle、市價／限價、inline validation、estimate 與方向 CTA；
  移除 Save／Load UI。
- `PortfolioSummaryPanel`：compact holdings table、P/L 語意顏色與無持倉 empty state。
- `TradingDetailPanel`：六個 player-facing tabs、numeric readable table 與 empty state。
- `TradingStatusBar`：只呈現可理解的 ready／save／load／order feedback。

### Shell／formatting／wiring

- `TradingDesktopPanel`：使用正式 current-price projection 更新 chart、移除 order entry 的
  Save／Load listener、保留 gateway／generation guard／rebind。
- `ModernTradingWindow`：Save／Load 移至「遊戲」選單，主題名稱改為玩家用語。
- `TradingDesktopDemo`：錯誤訊息改為玩家可理解標題。
- `FormalTradingUiFormatter`：金額與 feedback 採 compact、繁中、player-facing wording。

## 6. 玩家可見文字稽核

`TradingDesktopPanelTest` 會遞迴掃描目前 standalone component 的 labels、buttons、text
fields 與 text areas，禁止下列工程名詞：

```text
Generation
bindingEpoch
projection
runtime
K線 bucket
Tick
```

此 player-visible scan 結果為 0。source 內仍保留 `GameSessionRuntime`、
`SessionGeneration`、`bindingEpoch` 等 internal lifecycle 名稱，因為它們是防 stale result
與 session replacement 的技術責任，不是玩家可見資訊，不能與 UI leak 混淆。

## 7. 格式、主題與市場語意

- price 固定兩位小數。
- money 使用 `NT$` 與千分位，無意義的 `.00` 不顯示。
- shares 附「股」；percentage 與 P/L 帶明確正負號。
- 台灣市場慣例維持上漲／買進紅色、下跌／賣出綠色；文字仍帶 `+`／`-`，不靠顏色單獨傳遞語意。
- light/dark surface、panel、elevated、input、border、selection、table、scroll pane、
  combo、tabs、chart、order book、order entry 共用 `UiTokens`。

## 8. Chart authority 與 OHLC presentation

資料流仍為：

```text
authoritative CandlePatternTracker state
→ detached FormalTradingViewSnapshot.CandleView
→ MarketChartPanel
→ JFreeChart
```

Swing 不從成交或 price line 重建 OHLC，也不寫回 candle state。新增的稀疏資料測試確認：

- `open/high/low/close/volume/bucket` 不被 chart adapter 修改。
- 初始與稀疏資料顯示範圍不落到負值。
- current price marker 是 presentation-only。
- OHLC／volume renderer 維持既有 UI-DEMO-1 的相容修正。

## 9. 五檔、下單與持倉

Order book 顯示：

```text
賣5 → 賣1
買1 → 買5
```

測試確認每側最多五列、價格與數量來自 immutable projection，並可辨識 best bid／ask／spread。
空資料顯示「目前沒有賣單／買單」，不顯示空集合或內部資料結構。

Order entry：

- market mode 停用價格輸入；limit mode 啟用。
- 數量必須大於 0；錯誤在卡片內 inline 顯示。
- 估算金額標記為 estimate，不改變成交真相。
- CTA 為「送出買進委託／送出賣出委託」。
- Save／Load 不再出現在 OrderEntry，仍由 `FormalTradingCommandGateway` 與 persistence service 執行。

## 10. Boundary audit

| Audit | 結果 | 證據 |
|---|---|---|
| UI second truth | 0 | chart 只消費 `CandleView`；無 UI candle reconstruction |
| private cognition leak | 0 | standalone UI 未匯入 Belief／Goal／Risk private projection |
| direct domain mutation | 0 | order／cancel／save／load 仍走 gateway |
| new RNG | 0 | presentation code 沒有新增 Random／UUID／Math.random |
| stale command guard | PASS | 既有 generation guard 保留，targeted panel test PASS |
| repeated rebind route | PASS | existing facade／persistence regression 全數通過 |
| EDT／refresh contract | PASS | existing UI lifecycle tests 與 full regression PASS |

## 11. 測試與建置證據

Targeted UI batch：

```text
mvn -q clean test-compile                         PASS
mvn -q -Dtest=...TradingDesktopPanelTest,... test PASS
10 tests / 0 failures / 0 errors / 0 skipped
```

Targeted 覆蓋：player-visible text blacklist、OrderEntry 無 Save／Load、五檔排序、稀疏
OHLC display range、current price marker、authoritative bucket 保持、dark/light token smoke。

完整驗證：

```text
mvn -q test                 PASS — 591 tests / 0 failures / 0 errors / 2 skipped
mvn -q -DskipTests compile  PASS
git diff --check             PASS
```

## 12. Computer Use 與視覺證據

本次嘗試以 Computer Use 讀取 desktop state，結果為：

```text
apps = []
native Swing window = not available to CUA surface
screenshots = none
```

另外曾在本機啟動 standalone Demo；Java process 可存活，但沒有可供 Computer Use 操作的
native window handle，已清理該次啟動的 process。故本報告不建立或偽造 before／after
screenshot，也不宣稱 DESKTOP_VISUAL_ACCEPTED。

必須人工重新檢查：1280×720、1440×900、1600×900、1920×1080、chart candle body 寬度、
五檔密度、order entry 可操作性、table row height、dark/light 對比與 Save／Load menu 位置。

## 13. Intentional behavior differences

- 玩家看到的資訊不再包含 Session、Generation、binding epoch、projection、runtime 或無意義 Tick。
- Save／Load 從交易卡移到「遊戲」選單，降低交易與 session 操作混淆。
- 五檔的賣盤改為由賣五掃到賣一；這是 display ordering，不改 immutable source ordering。
- 稀疏 chart 的畫布顯示範圍不再向負值擴張；這是 presentation clamp，不改市場資料。
- 空資料使用 player-facing empty state，不再留下看似故障的空白區。

## 14. Remaining risks

1. Native visual acceptance 尚未完成；目前不能對實際字級、像素間距與四種尺寸做 PASS 宣告。
2. standalone Demo 的 scope 明確不等於 MainView legacy UI 已完成一致化；兩者仍保留 rollback／comparison surface。
3. 文字 blacklist 是 targeted safety net，不是完整人工 UX review；未來若新增 component 仍需加入同等測試。

## 15. Final decision

```text
UI_DEMO_2_ENGINEERING = PASS
TRADING_DESKTOP_DEMO = READY_FOR_VISUAL_REVIEW
VISUAL_DECISION = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
FOUNDATION_REOPEN = NONE
PHASE_3B = NOT_STARTED
```

本 phase 完成後停止，不自動開始 Phase 3B、玩法擴充、Memory、Relationship、Attention、
Career 或其他 actor migration。

## 16. Git diff summary

本工作樹包含前述多個 migration phase 的既有未提交變更；本 phase 的 presentation scope
集中在：

- `StockMainAction/src/main/java/StockMainAction/view/trading/`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiTokens.java`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiPresentationSupport.java`
- 對應 `view/trading`、`view/ui`、`application/formal` targeted tests
- `docs/ui/DESIGN_SYSTEM_V1.md`
- `docs/ui/formal-trading-desktop-v1.md`
- `docs/implementation/UI_DEMO_2_REPORT.md`

沒有使用 reset、clean、checkout、restore 或其他方式覆寫工作樹中的既有變更。
