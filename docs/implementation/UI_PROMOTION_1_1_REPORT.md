# UI-PROMOTION-1.1 — Production Native OrderBook Layout Fix Report

## 1. 執行結果

- `UI-PROMOTION-1.1 = PASS`
- `PRODUCTION_TRADING_DESKTOP = READY_FOR_NATIVE_REVIEW`
- `DESKTOP_VISUAL_ACCEPTANCE = UNAVAILABLE`
- `FOUNDATION_REOPEN = NONE`
- `PERSISTENCE_REOPEN = NONE`
- `P0 = 0`
- `P1 = 0`
- `P2 = 0`（本階段沒有已知的產品程式缺陷；原生視窗無法取得屬於環境限制）

本階段只修正 production `TradingDesktopPanel` 內的 OrderBook／OrderEntry 版面配置。沒有修改撮合、帳務、價格、策略、Goal、Belief、Risk、Session 或 Persistence contract。

## 2. Baseline 與工作區狀態

Phase UI-PROMOTION-1 已完成 production trading desktop wiring，並將正式畫面接到既有的 `FormalTradingQueryFacade`、`FormalTradingCommandGateway`、`GameSessionPersistenceService` 與 generation guard。

本次工作在既有 dirty worktree 上進行，沒有執行 `git reset`、`git clean`、`git checkout` 或 `git restore`。工作區中存在前面 Phase 累積的未提交／未追蹤 UI、Persistence、actor 與文件變更；本報告只歸因本階段列出的 UI layout 與 targeted test 變更。

## 3. Root Cause

### 3.1 Production 與 standalone demo 的 layout 不同

standalone `ModernTradingWindow` 直接把 `TradingDesktopPanel` 放在內容區，並以約 `1440x900` 的完整內容高度佈局。production `MainView` 則還包含 `MainDashboardStrip`、主 tabbed pane 與外框 padding，因此正式 trading tab 可取得的垂直空間更少。

### 3.2 原始 right column 的固定配置造成 OrderBook 被壓縮

原始 `TradingDesktopPanel` 使用：

```text
right = BorderLayout
OrderBook = CENTER
OrderEntry = SOUTH
right minimum = 330 x 420
OrderEntry preferred height ≈ 305
```

`BorderLayout.SOUTH` 會優先保留 OrderEntry 的 preferred height，剩餘高度才交給 OrderBook。Headless production-like layout probe 在修改前得到：

| 內容尺寸 | top split 高度 | OrderBook 高度 | 結果 |
|---:|---:|---:|---|
| 1120x720 | 388 | 75 | 幾乎只有標題列 |
| 1440x900 | 528 | 215 | 五檔垂直堆疊被裁切 |
| 1920x1080 | 668 | 355 | 仍低於完整 preferred 高度 |

OrderBook 的垂直 scrollbar 本來就設定為 `NEVER`，因此這不是資料缺失，而是 viewport 在 production host 被配置到不足以容納五檔資料列；畫面只剩標題的症狀由此產生。

## 4. Demo／Production 差異與修正策略

保留 standalone demo 的正常大尺寸語意：

```text
賣盤（賣5 → 賣1）
買盤（買1 → 買5）
OrderEntry
```

對 production 的窄高 desktop layout 增加 presentation-only fallback：

```text
高度足夠：賣盤在上、買盤在下；OrderEntry 在下方
高度不足：賣盤與買盤左右並排；OrderEntry 仍在下方但採 compact layout
```

此 fallback 只改 component bounds 與可見提示，不建立新資料來源、不重建 OrderBook snapshot，也不改變任何 command 或 domain state。

## 5. 實際修改

### `OrderBookPanel`

- 將 sell／buy level stack 改為 `ResponsiveBooksLayout`。
- 正常高度採上下排列；高度不足時改為左右排列，讓兩邊各自保有完整五列。
- constrained horizontal mode 隱藏額外的「賣盤／買盤」heading，以騰出垂直空間；資料列本身仍保留 `賣5`…`賣1`、`買1`…`買5` 語意。
- scroll pane 維持垂直 scrollbar `NEVER`。
- viewport minimum／preferred height 以五列與 header 所需高度計算，沒有引入假 row。

### `TradingDesktopPanel`

- 將 right column 改為 `ResponsiveOrderSideLayout`，明確擁有 `OrderBook` 在上、`OrderEntry` 在下的配置責任。
- 為 right column 設定至少可用的 width 與由子元件推導的 preferred／minimum height。
- 在 constrained height 下先將 OrderEntry 切換至 compact presentation，再把剩餘高度提供給 OrderBook。
- 保留 lower details tab 的可達性，不把全部垂直空間永久吃給 OrderBook。

### `OrderEntryPanel`

- 新增 presentation-only `setCompactLayout(boolean)`。
- compact mode 隱藏說明性 hint、縮短欄位與 Submit button 的 preferred height。
- BUY／SELL、MARKET／LIMIT、價格、數量、驗證與 Submit 仍全部存在且可見；沒有刪除下單能力，也沒有變更輸入驗證或 command gateway。
- normal layout 會恢復原本的欄位間距、hint 與 button 高度。

### Regression test

新增：

`StockMainAction/src/test/java/StockMainAction/view/trading/TradingDesktopProductionLayoutTest.java`

測試以 `MainWindowShell + MainDashboardStrip + JTabbedPane + TradingDesktopPanel` 建立 production-like host，驗證 `1280x720`、`1440x900`、`1600x900`、`1920x1080` 四種尺寸，並檢查：

- sell table 與 buy table 的 `rowCount` 都是 5；
- row ordering 與既有 `--` placeholder contract 不被改變；
- 垂直 scrollbar 維持 `NEVER`；
- 兩個 viewport 均可容納 header 加五列；
- OrderBook 不會退化成 title-only；
- OrderEntry 與 Submit action 仍可見；
- lower detail tabs 仍有可用高度。

測試檢查 bounds contract，不做 pixel-perfect assertion。

`StockMarketControllerUiLifecycleTest` 的本次差異只是在既有 dirty worktree 內修正 reflection checked exception 的測試編譯包裝；沒有 production behavior change。

## 6. 五檔 OrderBook contract

本階段沒有修改 `OrderBook`、snapshot、projection 或 matching engine。Formal UI 仍遵守：

```text
賣5
賣4
賣3
賣2
賣1

買1
買2
買3
買4
買5
```

每側固定五列；缺少的市場 level 仍顯示 `--`。Best Ask、Spread、Best Bid 仍由既有 UI projection／derived display 使用，不在 Swing component 內捏造訂單或深度。

## 7. 測試與驗證結果

### Targeted UI regression

```text
mvn -q -Dtest=StockMainAction.view.trading.TradingDesktopProductionLayoutTest test
PASS
```

完整 targeted UI 組合：

```text
mvn -q -Dtest=StockMainAction.view.trading.OrderBookPanelTest,StockMainAction.view.trading.TradingDesktopProductionLayoutTest,StockMainAction.view.trading.TradingDesktopPanelTest,StockMainAction.view.trading.OrderEntryPanelTest,StockMainAction.view.trading.TradingDetailPanelTest,StockMainAction.controller.StockMarketControllerUiLifecycleTest test
Tests run: 8, Failures: 0, Errors: 0, Skipped: 2
```

### Full regression

```text
mvn -q test
Tests run: 596, Failures: 0, Errors: 0, Skipped: 2
```

### Compile

```text
mvn -q -DskipTests compile
PASS
```

### Diff check

```text
git diff --check
PASS
```

Git 只回報既有工作區檔案的 LF／CRLF warning，沒有 whitespace error。

## 8. Native visual evidence

本次依 Computer Use workflow 先檢查可用的 native app surface；`cua.getState()` 回報 `apps: []`，只有瀏覽器 tabs，沒有可控制的 Windows Swing native window。因此本階段沒有產生原生視窗 screenshot，也沒有宣稱 desktop visual acceptance PASS。

```text
VISUAL_EVIDENCE_UNAVAILABLE
MANUAL_VISUAL_ACCEPTANCE_REQUIRED
```

目前可宣稱的是 production-like layout geometry 與自動化 UI lifecycle／binding regression PASS；仍需在可啟動 native Swing window 的環境人工檢查實際 FlatLaf 字體、DPI、邊框與四種解析度的視覺密度。

## 9. Architecture 與 invariants audit

本階段沒有 foundation 或 persistence reopen：

- `OrderBook` 仍是唯一 matching authority。
- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- 價格仍只由實際成交改變。
- `GameSessionRuntime` 仍是 authoritative live session root。
- `FormalTradingQueryFacade` 仍是 UI query boundary。
- `FormalTradingCommandGateway` 仍是 UI command boundary。
- save/load、generation guard、post-publish rebind 沒有被繞過。
- 沒有新增第二份 OHLC、OrderBook、帳戶、訂單或撮合真相。
- 沒有 UI 直接 mutate domain。
- 沒有新增 Random、future data 或 cognition truth。
- 沒有把 Belief、Goal、GoalThesis、RiskAssessment、private Strategy、Memory 或 NPC private portfolio 放進正式 UI。
- 沒有修改其他 actor 行為或 production default。

結果：

```text
UI second truth = 0
fake order / fake row = 0
direct domain mutation = 0
private cognition leak = 0
```

## 10. Layout rollback

本次修正集中在 `OrderBookPanel`、`OrderEntryPanel` 與 `TradingDesktopPanel` 的 view/layout layer。既有 `FormalTradingScreenPanel` compatibility／rollback path 沒有刪除；若 native review 顯示 compact layout 需要調整，可回退 layout implementation，不需要重開 Core Foundation 或 Persistence V1。

## 11. Remaining risks

唯一尚待人工確認的項目是 native rendered evidence：

1. 實際 FlatLaf／Windows DPI 下，四種尺寸的文字、heading、表格列高與按鈕是否仍清楚。
2. constrained horizontal OrderBook 在實際 production window 中，sell／buy 兩側的欄寬與對比是否舒適。
3. native window resize、不同系統字型與高 DPI scaling 是否造成額外 layout rounding 差異。

這些是 manual visual acceptance 項目，不是目前已觀測到的 P0/P1 correctness defect。

## 12. Review Gate

完成 scoped diff、呼叫鏈、layout contract、production-like geometry test、full regression、compile 與 diff check 的獨立 review。結果如下：

- P0 Critical：無。
- P1 Major：無。
- P2 Minor：無具體可定位的程式缺陷。
- P3 Suggestion：native Windows rendered screenshot 可在下一個可用的 Computer Use native surface 進行人工確認，但不阻擋本階段 engineering PASS。
- Scope creep：未發現；沒有修改 frozen core、persistence 或 gameplay semantics。
- Review decision：`RECOMMEND PASS / READY_FOR_NATIVE_REVIEW`。

## 13. Decision

```text
UI-PROMOTION-1.1 = PASS
PRODUCTION_TRADING_DESKTOP = READY_FOR_NATIVE_REVIEW
DESKTOP_VISUAL_ACCEPTANCE = UNAVAILABLE
MANUAL_VISUAL_ACCEPTANCE_REQUIRED
FOUNDATION_REOPEN_NONE
PERSISTENCE_REOPEN_NONE
```

本階段完成後停止；沒有開始 Phase 3B、depth bar、legacy UI cleanup 或其他 UI enhancement。
