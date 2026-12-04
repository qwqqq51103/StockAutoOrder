# Formal Trading Desktop V1

## 文件狀態

Phase 3A.1 已完成 UI productization implementation 與 automated acceptance；
UI-PROMOTION-1 已將同一個 accepted `TradingDesktopPanel` 接入 production `MainView`，
但尚未完成 production route 的原生桌面視覺驗收，
但目前執行環境無法擷取原生 Swing 視窗，因此狀態是：

```text
AUTOMATED_UI_ACCEPTANCE_ONLY
VISUAL_EVIDENCE_UNAVAILABLE
```

這不是 Core Foundation 或 Persistence reopen。正式 production default 仍為
`BELIEF_OFF`。

## 1. 畫面定位與資訊層級

Formal Trading 是玩家主要交易入口，保留 MainView 的 legacy tabs 作為相容／研究
介面，不把 legacy 真值或 debug 操作混入正式 projection。正式畫面的資訊優先順序是：

1. 市場狀態：股票、現價、漲跌、成交量、買一／賣一與價差。
2. 玩家狀態：總資產、可用／凍結現金、持股、估值與未實現損益。
3. 價格圖：OHLC K 線與成交量。
4. 五檔：買賣盤價格、數量與筆數。
5. 下單：買進／賣出、市價／限價、股數、價格與估算金額。
6. 玩家資料：帳戶／持倉、我的委託、我的成交。
7. 公開市場資料：市場指標、公開事件、公開參與者。

主要 layout 是：上方 header；中央左側 chart、右側 order book 與 order entry；下方
tabs。`JSplitPane` 保持 chart 為主要可伸縮空間，交易側欄維持最小可用寬度。

## 2. Desktop sizing 與 resize 行為

- MainView 現行預設尺寸：`1600×900`。
- MainView 現行最小尺寸：`1100×700`。
- Formal chart 的 preferred size 約為 `620×360`。
- Formal right sidebar preferred width 約為 `320`、最小寬度 `300`。
- chart／sidebar 與上／下區域使用 `JSplitPane`，不依賴絕對座標。
- 縮放時應由 chart 取得主要彈性空間；sidebar、下單欄與 lower tabs 不應消失。

目前 1280×720、1440×900、1920×1080 的實際 rendered 結果尚未能在此工作階段
擷取，需人工視覺驗收完成最後 gate。

## 3. Taiwan market visual convention

正式畫面採台灣股票語境：上漲以紅色、下跌以綠色、中性以深灰表示。漲跌文字仍帶
`+`／`-`／數值，不以顏色作為唯一語意。OHLC renderer 同樣採上漲紅、下跌綠，避免
header 與 chart 使用相反慣例。

## 4. Numeric formatter

`FormalTradingUiFormatter` 是正式畫面的集中格式化責任，統一處理：

- 價格：兩位小數。
- 金額：`NT$`、千分位與兩位小數。
- 持股：千分位並附「股」。
- 百分比：正值顯示 `+`，並附 `%`。
- 成交量、委託數量、方向、委託類型與狀態：繁體中文一致用語。

command feedback 將 typed result 轉成玩家可理解文字；不把 exception class、stack
trace、internal package name 或 repository detail 放進正式 UI。

## 5. OHLC／volume chart

資料流為：

```text
authoritative CandlePatternTracker state
→ detached FormalTradingViewSnapshot.CandleView
→ JFreeChart DefaultOHLCDataset + volume dataset
→ Swing TradingDesktopPanel
```

畫面不在 Swing 端重新推導 open/high/low/close，也不建立第二份市場 candle truth。
`CandleView` 提供 bucket、OHLC、volume、closed；畫面使用 bucket 作為 chart x 軸，並
將 volume 放在較小的下方 subplot。現有 tracker 對 closed candle 保持 bounded history
（20 根），因此 UI 不會因 tick 無限重建歷史資料。

本 phase 不加入繪圖工具、複雜縮放、多圖表或大量指標；市場指標仍放在市場資訊 tab。

## 6. Order book 與 order entry

Order book 顯示五檔買盤與五檔賣盤，欄位為價格、數量、筆數，並清楚標出買一、賣一
與價差。數據由 immutable projection 取得，UI 不直接讀寫 OrderBook。

Order entry 明確分離：

- 方向：買進／賣出。
- 類型：市價／限價。
- 市價：價格欄位停用，使用對手一檔作為「非保證成交價」估算。
- 限價：價格欄位啟用，估算為限價乘股數。
- 股數：必須是大於 0 的數字；沒有自行加入 domain 未定義的整張限制。

送出、取消、儲存、載入期間會停用互相衝突的命令控制；實際 mutation 仍只經過
`FormalTradingCommandGateway` 與 generation guard。

## 7. 下方資料 tabs

- 帳戶／持倉：現金、凍結現金、持股、凍結持股、平均成本、市值與估算未實現損益。
- 我的委託：方向、類型、價格、原始量、已成交、剩餘、狀態與 placement tick，並可
  取消選取中的工作委託。
- 我的成交：tick、方向、成交價、數量、成交金額與對手方。
- 市場資訊：成交量、SMA、WAP、RSI、波動率、近期趨勢、價差與公開事件。
- 市場參與者：公開識別、名稱、類別與公開描述；沒有資料時不捏造 private activity。

空資料以空表／公開事件空區呈現，不把 `null`、exception 或 debug collection dump
當作玩家訊息。

## 8. Save／load 與 rebind

Save／load 仍經既有 persistence service。Formal UI 只送出 command，不接觸 codec、
repository、OrderBook 或 AccountLedger。執行中顯示「儲存中…／載入中…」，完成後顯示
玩家可理解的成功或失敗訊息；load 後透過 generation-bound rebind 清空舊 rows、chart
dataset 與 projection state，再載入新 session。

rebind 使用單一 background worker、EDT apply、`AtomicBoolean refreshQueued` 與
`bindingEpoch`。舊 generation 的查詢結果不會寫入新 session；失敗 load 不取代目前
session。

## 9. Formal／debug boundary

正式 projection 可顯示公開市場事實與玩家自己的帳戶／委託／成交。禁止顯示：

- Belief、confidence、Goal、GoalThesis、GoalDecision。
- NPC private Strategy、RiskAssessment、Memory、Relationship。
- NPC private portfolio、未送出 OrderIntent 或 debug truth。

legacy tabs 不在本 phase 盲目刪除；它們仍作相容或 development surface。production
預設使用 `TradingDesktopPanel`，`FormalTradingScreenPanel` 保留為 rollback／compatibility
surface；`TradingDesktopDemo`／`ModernTradingWindow` 保留為 standalone demo 與 native
visual review 入口。完整
Career／Sandbox capability separation 與 participant intelligence projection 仍是後續
工作，不因本文件宣稱完成。

## 13. Phase 3B.3.1 responsive game UI

Phase 3B.3.1 將正式交易桌面調整為 presentation-only 的 responsive layout。視窗依
可用 viewport 分為三種模式：

| 模式 | 判定 | 版面行為 |
| --- | --- | --- |
| FULL | 寬度至少 1800 且高度至少 1000 | 完整 spacing、四欄市場狀態、雙欄活動卡、較完整 recent changes |
| COMPACT | 寬度至少 1400 且未達 FULL | 縮小 spacing、兩欄市場狀態、較少 recent changes |
| MINIMUM | 寬度低於 1400 或高度不超過 800 | compact controls、兩欄狀態 chips、最多兩項 evidence 與 bounded overflow |

已驗證的規格 viewport 是 `2560×1440`、`1920×1080`、`1600×900`、`1440×900` 與
`1366×768`。chart／交易側欄／下方 detail workspace 使用既有兩層 `JSplitPane`；
layout policy 只計算 divider 與 presentation density，不讀取或改變 domain state。預設
divider 會依 active detail tab 為市場情報提供較足夠的高度；使用者手動拖曳後會暫時保留
其 divider ratio，下一次 fresh layout 或安全 clamp 才重新套用。

### 13.1 Market Intelligence hierarchy

市場情報不再只是 label-value 表單，而是：

1. 市場概況：以既有 L1 訊號組成單一玩家語言 headline，例如「買方略占優」、「市場方向分歧」或「正在觀察市場…」。
2. 市場狀態：八張 bounded status tiles；近期趨勢、成交壓力、成交量變化、流動性為主要 tiles。
3. 值得注意的活動：最多三張匿名活動卡，顯示圖示、方向、活動強度、玩家語言摘要、bounded evidence chips、freshness 與「參與者未識別」。
4. 最近變化：FULL 最多 8、COMPACT 最多 6、MINIMUM 最多 4，且不建立新的 market history。

所有文字、圖示、語意色彩與 Taiwan market red／green convention 仍由既有
`UiTokens`／presentation model 管理；不顯示 raw enum、private cognition、具名 actor、
recommendation 或未送出的 order。市場情報的 responsive mode 只改變 disclosure 數量與
空間密度，同一份 immutable input 在三種模式保持相同市場含義。

### 13.2 Responsive acceptance boundary

Headless geometry tests 已涵蓋上述五個 viewport、active intelligence tab、五檔買賣盤、
下單提交、chart、detail tabs、無負 bounds 與 hidden-tab safe layout。native Swing 視窗的
實際字級、留白、滑鼠拖曳與視覺舒適度仍需人工桌面驗收；在無法取得 native screenshot
的環境，不將 engineering PASS 誤宣稱為 visual acceptance PASS。

## 10. 驗收限制

本次 Java desktop process 確實啟動並產生市場 tick，但 CUA session 沒有 native
window/app 可操作或擷取，雖然 process 曾回報非零 `MainWindowHandle` 與
`股票市場模擬 (MVC版)` 標題；故 `docs/ui/evidence/phase-3a1-before/` 與
`docs/ui/evidence/phase-3a1-after/` 只保存環境限制 README，沒有 screenshot。必須在
可擷取原生桌面的環境重新驗證實際字級、間距、表格可讀性、chart body 寬度與三種
視窗尺寸，之後才能改判 `DESKTOP_VISUAL_ACCEPTED`。

Computer Use 在本 phase 也捕捉到一次真實的 OHLC renderer 問題：
`DefaultOHLCDataset` 不符合 `WIDTHMETHOD_INTERVALDATA` 所要求的
`IntervalXYDataset`。Formal UI 已改用相容的 `WIDTHMETHOD_AVERAGE`，並用 detached
dataset 的 offscreen 實際繪製 regression 防止回歸；第二次 desktop launch 的
`UI_RENDER_EXCEPTIONS=0`。這證明 Computer Use 可協助啟動、觀察與找出 log-visible UI
錯誤，但仍不能取代原生 Swing 的人工視覺驗收。

## 11. Production promotion — UI-PROMOTION-1

正式 application flow 為：

```text
StockMarketSimulation
→ StockMarketController
→ MainView.installProductionTradingDesktop
→ TradingDesktopPanel
→ FormalTradingQueryFacade / FormalTradingCommandGateway
```

production 不再把 legacy `FormalTradingScreenPanel` 當作預設 formal tab；controller
仍保留建構失敗時的 legacy fallback。`ControlView` 不再 dock 到 player-facing workspace，
避免在 1280×720 等 desktop 尺寸侵蝕 chart／order entry 的可用寬度，但 class 與既有
debug／rollback 路徑仍保留。

## 12. Standalone Trading Desktop Demo — UI-DEMO-2

UI-DEMO-2 的改動只作用於 `TradingDesktopDemo` 及其可重用 presentation component，
不改寫或刪除 `MainView`。Demo 與 production 共用相同的 immutable query projection、
`FormalTradingCommandGateway` 與 `GameSessionPersistenceService`；Save／Load 改由
application-level「遊戲」選單觸發，OrderEntry 只保留交易命令。

Demo 的 header、圖表、五檔、下單、持倉與 detail tabs 已按玩家資訊層級整理，並使用
`UiTokens`／`UiPresentationSupport` 統一 dark/light surface。玩家可見面不顯示 session、
generation、binding epoch、projection、runtime 或無意義的 Tick 等工程名詞。此節不改變
正式 Formal screen 的 frozen domain boundary；Demo 的 native rendered visual review 仍須
在可控制的桌面環境完成。
