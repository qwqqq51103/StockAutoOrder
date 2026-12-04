# UI-DEMO-2.1 Native Visual Reconciliation Report

日期：2026-09-22
範圍：standalone Trading Desktop Demo 的 presentation reconciliation
基線：`UI-DEMO-2_ENGINEERING = PASS`、`VISUAL_REVIEW = REQUIRED`

## 1. Executive Result

本階段完成既有 Trading Desktop Demo 的限定 presentation 修正，沒有新增玩法、
facade、gateway、domain model、UI framework 或新的資料真相。

```text
UI_DEMO_2_1_ENGINEERING = PASS
DEMO = READY_FOR_FINAL_VISUAL_REVIEW
VISUAL_EVIDENCE = UNAVAILABLE
MANUAL_VISUAL_ACCEPTANCE = REQUIRED
P0 = 0
P1 = 0
P2 = 0
CORE_FOUNDATION = FROZEN
PERSISTENCE = FROZEN
PRODUCTION_PROMOTION = NOT_STARTED
PHASE_3B = NOT_STARTED
```

`Computer Use` 在本工作階段回報 `apps=[]`，無法取得 native Swing desktop surface。
曾實際啟動 standalone Demo；Java process 可存活，但沒有可供 CUA 取得的 native
window handle。因此沒有偽造 screenshot，也不能宣稱 `DESKTOP_VISUAL_ACCEPTED`。

## 2. Native Findings Used

本階段依使用者提供的 native screenshot findings 進行最後 reconciliation：

- 金額與損益不應以無意義的小數顯示；價格保留兩位小數，百分比保留兩位小數。
- Header 應提高現價的視覺優先級，並區分市場資訊與玩家資訊。
- Order Book 固定顯示五檔，缺少來源資料時顯示 `--`，不得以 fake order 填充。
- Order Entry 的 CTA、欄位間距、估算金額與 disabled state 要更清楚。
- 稀疏 K 線必須保持 candle body 可讀，且不能修改 immutable candle projection。
- 減少巢狀框線，並使 light／dark palette 具有一致的 surface hierarchy。

這些 findings 只影響 presentation，不改變正式 domain 行為。

## 3. Actual Changes

### 3.1 Numeric formatting

`FormalTradingUiFormatter` 現在只在顯示層以 half-up rounding 將 money 顯示為整數：

```text
10000074.7 -> NT$10,000,075
74.7       -> +NT$75
-74.7      -> -NT$75
0          -> NT$0
```

price 仍為兩位小數，percentage 仍為兩位小數；底層 `double`、account、ledger、
成交與計算值沒有被改寫。

### 3.2 Header and account hierarchy

`TradingHeaderPanel` 提高現價與漲跌字級，並以較輕的 account separator 取代完整
標題框，將 `MARKET` 與 `PLAYER` 資訊分組。這是 hierarchy／spacing 調整，不新增
任何 account projection。

### 3.3 Order Book

`OrderBookPanel` 固定每側五列：

```text
賣5
賣4
賣3
賣2
賣1
---
買1
買2
買3
買4
買5
```

來源資料不足時只填入 `--` presentation placeholder；不建立 fake `Order`、不改動
來源 list、不改變 best-first source ordering。表格改用 compact row height，並保留
清楚的五檔標題與 best bid／ask 閱讀順序。

### 3.4 Order Entry

`OrderEntryPanel` 改為明確的「下單」標題與獨立「預估金額」區塊。Submit CTA
使用接近全寬的較高按鈕，欄位採一致 padding 與數值右對齊。市價／限價語意不變：

- 市價：價格欄位停用。
- 限價：價格欄位啟用。
- busy 或尚未有 snapshot：送出按鈕停用，且 disabled 視覺明確。

估算仍是 UI estimate，不被當成 guaranteed fill price。

### 3.5 Chart

`MarketChartPanel` 維持 `CandleView` immutable projection 作為唯一資料來源，只調整
JFreeChart renderer 的 candle width／gap，使稀疏資料的 body 不會縮成不可讀的細線。
既有非負 domain range 與 current-price marker 保持不變；Swing 不重建 OHLC，沒有第二
份 candle truth，也沒有新增 candle。

### 3.6 Holdings, tables, borders, and themes

- `PortfolioSummaryPanel` 移除過重的 outer titled border，保留清楚的「持倉」標題。
- `UiTableSupport` 統一較緊湊的 row/header height、intercell spacing 與 numeric alignment。
- `UiPresentationSupport` 使用低對比 scroll-pane border，減少 nested-box 感。
- `UiTokens` 調整 light surface／panel／elevated／input 的差異，並讓 light button
  使用同一 elevated token；dark palette 仍沿用既有 semantic palette。
- Taiwan market convention 未改變：上漲／買進為紅、下跌／賣出為綠，且仍搭配文字或
  正負號，不以顏色作唯一語意。

## 4. Architecture and Boundary Audit

本階段沒有修改：

- `OrderBook` sole matching authority。
- `UserAccount`／`AccountLedger` sole accounting truth。
- price only changes through actual fills。
- RNG、order sequence、Goal、Belief、Risk、actor cognition。
- persistence codec、snapshot、restore、atomic publish、generation contract。
- `MainView`、legacy deletion、production promotion 或 Phase 3B。

檢查結果：

```text
UI second truth                  = 0
private cognition leak           = 0 in targeted player-visible blacklist tests
direct domain mutation           = 0 in changed presentation code
authoritative candle mutation    = 0
fake order creation for display  = 0
new architecture/framework      = 0
new RNG/order-sequence source    = 0
```

UI 仍只透過既有 snapshot／presentation data 顯示內容；private Belief、Goal、Risk、
Strategy、future OrderIntent 與 NPC private state 沒有加入正式玩家畫面。

## 5. Tests

本階段 targeted coverage 包含：

- money／signed money integer formatting。
- fixed five-level order book、sell5-to-sell1 display mapping 與 `--` placeholders。
- OrderEntry submit CTA enabled／disabled semantics。
- OHLC projection immutable、bucket 不變與 bounded candle width。
- light／dark token smoke。
- Trading Desktop panel construction 與 player-visible blacklist。

清理 stale compiled test classes 後，targeted batch 結果為：

```text
11 tests / 0 failures / 0 errors / 0 skipped
```

## 6. Build and Regression Evidence

最終完整回歸：

```text
mvn -q test
Tests run: 592
Failures: 0
Errors: 0
Skipped: 2
```

完整測試包含既有 actor long-run、OrderBook／accounting、persistence／restore、RNG
continuation、Swing UI 與本階段 targeted tests；沒有 golden rewrite。

```text
mvn -q -DskipTests compile  PASS
git diff --check          PASS
```

## 7. Evidence Matrix

```text
Before screenshots = UNAVAILABLE
After screenshots  = UNAVAILABLE
Computer Use       = apps=[]
Native window      = unavailable to current CUA surface
```

因此下列尺寸尚未取得實際 rendered native evidence：

```text
1280x720   = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
1440x900   = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
1920x1080  = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
```

## 8. P0 / P1 / P2 Classification

```text
P0 = 0
P1 = 0
P2 = 0
```

缺少 native screenshot 是目前的環境能力限制與 visual review gate，不是已觀察到的
presentation defect；仍必須由人工在可取得 native Swing window 的環境完成最後視覺驗收。

## 9. Intentional Behavior Differences

- money／P&L 只在 UI 顯示層四捨五入成整數，避免把浮點尾數呈現給玩家。
- order book 缺檔顯示 `--`，不再隨來源深度變化造成 layout jump。
- order entry 估算金額獨立呈現，CTA 在 busy／無 snapshot 時明確 disabled。
- 稀疏 candle 的 body width 由 renderer bounded，資料 bucket 與 OHLC 不變。
- light surface hierarchy 與 compact table spacing 更接近產品畫面。

以上差異皆不改變交易語意、成交結果或 persistence 行為。

## 10. Remaining Risks

1. 尚未在本環境完成實際 native rendered visual acceptance；字級、像素間距、四種
   desktop 尺寸與 dark/light 對比仍需人工確認。
2. standalone Demo 與既有 `MainView` legacy surface 的共存仍是刻意保留的 rollback／
   comparison 狀態；本階段沒有刪除 legacy UI。
3. targeted blacklist 與 lifecycle tests 不能取代真實玩家的可讀性檢查。

## 11. Final Decision

```text
UI-DEMO-2.1 ENGINEERING = PASS
DEMO = READY_FOR_FINAL_VISUAL_REVIEW
VISUAL = DESKTOP_VISUAL_ENVIRONMENT_UNAVAILABLE
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
PROMOTION = NOT_STARTED
PHASE_3B = NOT_STARTED
```

本階段完成後停止，等待人工 native screenshot review；不自動開始 promotion、
MainView／legacy deletion 或 Phase 3B。

## 12. Git Diff Summary

本工作樹包含前述 migration phases 的既有未提交變更；本階段新增／修改的 presentation
範圍集中於：

- `StockMainAction/src/main/java/StockMainAction/view/formal/FormalTradingUiFormatter.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingHeaderPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/OrderBookPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/OrderEntryPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/PortfolioSummaryPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/MarketChartPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiTokens.java`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiTableSupport.java`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiPresentationSupport.java`
- 對應 formatter、order book、order entry、chart 與 token tests。

沒有使用 reset、clean、checkout、restore 或其他方式覆寫工作樹中的既有變更；本次
只清理了 Maven stale compiled test output 以取得可信的 targeted test compile。
