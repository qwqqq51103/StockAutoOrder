# Design System V1 — StockMainAction Desktop UI

狀態：`IMPLEMENTED_FOR_FORMAL_SURFACE_AND_TRADING_DEMO`
日期：2026-09-22

## 1. 使用範圍

這是一個小型 Swing presentation token layer，不是新的 UI framework，也不取代
FlatLaf、JFreeChart 或既有 legacy component。正式交易畫面優先採用；legacy surface
可逐步導入，導入失敗可回退，不得因此修改 domain。

## 2. Token layers

`StockMainAction.view.ui.UiTokens` 提供：

- spacing：`4 / 8 / 12 / 16 / 24`；
- surface：light／dark window surface、panel、elevated、input、border、text、muted text、selection；
- semantic：`MARKET_UP`、`MARKET_DOWN`、`MARKET_NEUTRAL`、`INFO`、`SUCCESS`、
  `WARNING`、`ERROR`；
- layout：Formal screen minimum `1120×720`、一般 table row height `24`、compact order-book row height `22`；
- typography：body、section、market value、numeric monospace；
- compatibility map：`darkDefaults()` 供既有 `UiThemeManager` restore/apply 使用。

## 3. Trading color convention

此專案以台灣股票語境為主：

| 語意 | 顏色 | 文字要求 |
|---|---|---|
| 上漲／買進 | 紅 `MARKET_UP` | 必須同時顯示 `+` 或「買進／上漲」 |
| 下跌／賣出 | 綠 `MARKET_DOWN` | 必須同時顯示 `-` 或「賣出／下跌」 |
| 無變化 | 灰 `MARKET_NEUTRAL` | 顯示 0 或「無變化」 |
| 資訊／估算 | 藍 `INFO` | 必須標「估算」或資訊用途 |

顏色不能是唯一語意來源；table、label、tooltip 與 numeric sign 要能在無法辨色時仍
讀懂。Chart 的 up/down candle、header change 與 order entry 應使用同一 convention。

## 4. Number and terminology rules

`FormalTradingUiFormatter` 是正式畫面的集中 formatter：

- price：兩位小數；
- money：`NT$`、千分位、顯示層 half-up rounding 為整數；P/L 使用 `+NT$75`／`-NT$75`，不把浮點尾數暴露給玩家；
- percentage：正值有 `+`；
- shares：千分位並附「股」；
- volume：千分位；
- order status：統一使用「新委託、掛單中、部分成交、已成交、已取消、遭拒絕」；
- side：統一「買進／賣出」；type：統一「市價／限價」；
- market estimate：附「非保證成交價」，不把 estimate 當作 fill truth。

玩家-facing label 優先使用繁體中文；專業縮寫如 `OHLC`、`SMA`、`WAP`、`RSI` 可保留。

## 5. Component rules

### Tables

`UiTableSupport.configure` 統一 row height、header、sorting、numeric right alignment、
numeric monospace 與 non-editable presentation model。文字欄左對齊，數字欄右對齊；
empty state 使用玩家可理解文字，不顯示 `null`、`[]` 或 exception。

### Formal order entry

買賣方向、委託類型、股數、價格、估算與 submit action 必須在同一視線群組。市價模式
停用 price input；限價模式啟用。Submit label 會反映「送出買進委託／送出賣出委託」。
Save／Load 與交易命令分區，執行期間 command controls disabled。

### Chart

Formal chart 只接 immutable `CandleView`，顯示 OHLC body、wick 與 volume。UI 可限制
visible window（目前 240），不得在 Swing 由成交或 price line 重建 authoritative candle。
Standalone Trading Desktop Demo 使用相同的 `CandleView → MarketChartPanel` 路徑；稀疏
資料的顯示範圍由 presentation layer bounded 到非負區間，不改動 authoritative bucket。

### UI-DEMO-2.1 reconciliation

Order book 固定每側五列，缺少來源資料時使用 `--` placeholder，不建立 fake order；
賣盤顯示順序為賣5至賣1，買盤為買1至買5。Order entry 使用獨立 estimate summary、
全寬較高 CTA 與可辨識的 disabled state。稀疏 candle 的 body width 由 chart renderer
bounded，仍只消費 immutable `CandleView`。Light surface、panel、elevated、input
與 button 使用同一組 palette hierarchy，避免不同 panel 自建色盤。

### UI-DEMO-2.2 final presentation polish

持倉 detail 的底部 account summary 使用四欄 compact projection：可用現金、凍結現金、
可用股數、凍結股數；不重複 Header 的總資產、可用現金或持股，也不以單行字串或厚重
card 呈現。Order book 的五檔 table 固定保留 5+5 rows，vertical scrollbar policy 為
`NEVER`，缺檔仍以 `--` 佔位。Empty state 使用短句與較小 vertical padding；取消委託
按鈕只在有 working orders 時出現。Player-facing tables 取消垂直／水平重 grid，改由
row spacing、header separator 與 surface 差異維持可讀性。

### Status and feedback

使用 `[INFO]`、`[成功]`、`[注意]`、`[錯誤]` 等可讀文字。typed result 透過
`FormalTradingUiFormatter.commandFeedback` 映射；不把 exception class、stack trace、
repository path 或 internal enum dump 顯示給玩家。

## 6. Responsive desktop rules

- chart 是主要可伸縮區域；右側 order book／order entry 保留可用最小寬度；
- bottom detail tabs 使用 scroll tab policy，不把重要 tab 推出視窗；
- Formal screen minimum size 為 `1120×720`，避免壓縮到不可用；
- 既有 MainView／ControlView window sizing 仍由 `WindowSizing`／既有 shell 控制；
- 1280×720、1440×900、1920×1080 的 rendered visual acceptance 仍需在可控制 native
  desktop 環境人工完成。

## 7. Resource and theme usage

LAF 由 `UiThemeBootstrap` 在 startup 安裝；theme toggle 仍由 `UiThemeManager` compatibility
API 處理。資源由 `UiResourceManager` 使用 classpath lookup；禁止新增相對 process
working-directory 依賴。缺少 optional asset 必須 graceful fallback。

## 8. Accessibility and empty state baseline

Formal controls 使用穩定 `name`（例如 `order-side`、`order-type`、`order-quantity`、
`submit-order`、`save-session`），供 automated UI/lifecycle test 與後續 accessibility
工具定位。Empty state 需說明目前沒有資料，不能讓 table 看起來像故障。

## 9. Standalone Trading Desktop Demo UI-DEMO-2 delta

`TradingDesktopDemo` 導入相同 token 與 presentation helper，但仍是獨立 demo surface，
不取代 `MainView`、不升格為正式 production shell，也不改動 domain 或 persistence
ownership。其玩家資訊層級為市場／帳戶／圖表／五檔／下單／持倉與細節 tabs；Save／Load
移至 application-level「遊戲」選單。玩家可見文字不包含 `Generation`、`bindingEpoch`、
`projection`、`runtime`、`K線 bucket` 或無意義的 `Tick`。

深色／淺色主題會同步套用至 panel、table、scroll pane、input、combo、tabs、chart、
order book 與 order entry；共用 palette 仍由 `UiTokens` 提供，個別元件不自建產品色盤。

## 10. Out of scope

本 V1 不包含 MigLayout、SVG library、TradingView clone、drawing tools、Fibonacci、
multi-chart、tutorial、Career、Memory、Relationship、Attention、participant inference
gameplay、新 actor 或 Phase 3B。
