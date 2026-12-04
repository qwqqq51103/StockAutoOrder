# UI-DEMO-2.2 最終視覺與資訊呈現整理報告

日期：2026-09-22  
範圍：Standalone Trading Desktop Demo 既有 Swing 元件的視覺與資訊呈現 polish  
狀態：`UI_DEMO_2_2_ENGINEERING = PASS`  
Demo 狀態：`READY_FOR_FINAL_VISUAL_ACCEPTANCE`

## 1. Executive Decision

本階段完成 UI-DEMO-2.2 的工程範圍。修改集中於既有 standalone demo 元件的版面配置、資訊密度、表格呈現、帳戶摘要、委託簿可視範圍、空狀態與下單提示；沒有修改正式 `MainView`、Production Promotion、Phase 3B 或任何遊戲玩法。

自動化驗證結果：

- Maven：595 tests、0 failures、0 errors、2 skipped
- Compile：PASS
- `git diff --check`：PASS
- Foundation reopen：NONE
- Persistence reopen：NONE
- P0/P1：0/0

目前仍不能把 post-change 的 native desktop render 宣告為已完成人工視覺驗收。先前使用者提供的 native dark-theme screenshot 已確認資訊架構、暗色主題與玩家可讀性；本次執行環境的 Computer Use surface 沒有可用 native app handle，因此 post-change screenshots 未由本次執行產生。故本階段保留 `READY_FOR_FINAL_VISUAL_ACCEPTANCE`，等待人工以實際 native window 進行最後確認。

## 2. Scope Boundary

本次只處理：

- `TradingDesktopPanel`
- `TradingHeaderPanel` 既有資訊層級的相容維持
- `MarketChartPanel` 既有 accepted chart projection 的相容維持
- `OrderBookPanel`
- `OrderEntryPanel`
- `PortfolioSummaryPanel`
- `TradingDetailPanel`
- `TradingStatusBar` 既有狀態呈現的相容維持
- `UiTokens`、`UiTableSupport`、`UiPresentationSupport`
- 對應 component / presentation tests

明確未修改：

- OrderBook 撮合責任
- UserAccount / AccountLedger 帳務真實來源
- 成交價與成交結算語意
- RNG、order sequence、tick ordering
- Goal、Belief、Risk、AI 行為
- Persistence / Snapshot / Restore
- 正式 `MainView` 生產路徑
- Legacy UI 刪除或 Production Promotion

## 3. Findings And Changes

### 3.1 Account Summary

原本 bottom detail 以一行長字串顯示帳戶狀態，資訊密度高且不利於掃讀。本次改為 compact structured Account Summary Row：

| 欄位 | 語意 |
| --- | --- |
| 可用現金 | 可再下單使用的現金 |
| 凍結現金 | 目前被委託保留的現金 |
| 可用股數 | 可再賣出的股數 |
| 凍結股數 | 目前被賣出委託保留的股數 |

使用兩列四欄的輕量 metric layout，沒有新增 JTable，也沒有做成四張厚重卡片。高度使用 `UiTokens.ACCOUNT_SUMMARY_HEIGHT = 58`，符合 48–64px 的 compact target。

Header 原有的總資產、可用現金、持股摘要仍是主摘要；Holdings detail 仍保留市值、平均成本與損益。Account Summary Row 不重複這些資訊，只補足 frozen / available 分拆。

### 3.2 Order Book 5+5 Visibility

既有模型已提供賣五至賣一、買一至買五。本次將兩側 scroll pane 設為：

```text
VERTICAL_SCROLLBAR_NEVER
HORIZONTAL_SCROLLBAR_NEVER
```

並以 5 rows + header 的 viewport / minimum sizing 讓五檔完整呈現，不建立第二份 order book data，也不填入虛構委託。空檔位繼續顯示 `--`。

這項修改的最終 1280x720 是否在所有 native DPI / Look-and-Feel 組合下完整容納，仍須人工 screenshot 確認；自動測試已確認 scroll policy 與 row sizing contract。

### 3.3 Bottom Detail And Empty States

bottom detail 的空狀態改為短而明確的玩家語句：

- `目前沒有持股`
- `目前沒有市場資訊`
- `目前沒有公開事件`
- `目前沒有可顯示的市場參與者`

空狀態採較小的 `UiTokens.DETAIL_EMPTY_PADDING = 8`，不再使用會把底部區域撐高的 body-size / 16px 垂直 padding。沒有 working order 時取消按鈕隱藏；有可取消委託時才顯示，避免空狀態出現無效操作。

### 3.4 Vertical Allocation

`TradingDesktopPanel` 的主要上下 split resize weight 從 `0.68` 調整為 `0.78`，把較多高度保留給 chart、order book 與 order entry，減少 bottom detail 在小型 desktop window 佔用的高度。這是 layout-only 調整，不改變 query 或 command flow。

### 3.5 Order Entry Polish

保留既有 market / limit、buy / sell、quantity validation 與 command semantics，僅改善呈現：

- 共用 `UiTokens.FIELD_HEIGHT = 28`
- side / type buttons 與欄位高度一致
- label 右對齊
- market / limit estimate hint 動態區分
- estimate 仍明確標示實際成交價可能不同

目前提示：

- 市價：`依市場價格估算；實際成交價可能不同`
- 限價：`依輸入限價估算；實際成交價可能不同`

沒有自行加入整張 1000 股限制，也沒有改變 market / limit 的 domain 行為。

### 3.6 Table Presentation System

沿用並補強共用的 `UiTableSupport` / `UiPresentationSupport` / `UiTokens`：

- table header 使用統一高度與 muted foreground
- numeric 欄位維持右對齊，文字欄位左對齊
- 關閉 horizontal / vertical grid lines，降低 debug-table 感
- scroll pane 改用輕量 top separator
- table header 保留 subtle bottom separator
- light / dark palette 由共用 presentation support 套用

本次沒有為個別 table 建立互相衝突的 palette 或 renderer。

### 3.7 Chart / Header / Status

Chart 仍使用既有 accepted projection 與 renderer；本階段沒有建立第二份 candle truth、重建 OHLC 或改動 chart domain data。Header 既有 Market / Player 分區、現價與帳戶摘要維持；Status bar 仍是公開狀態與操作結果的 presentation boundary。

## 4. Responsive And Visual Acceptance Matrix

| 區域 | 工程驗證 | Native post-change screenshot |
| --- | --- | --- |
| Desktop launch | 未改 standalone launch contract | 待人工確認 |
| 1280x720 | component / sizing contract PASS | 待人工確認 |
| 1440x900 | component / sizing contract PASS | 待人工確認 |
| 1920x1080 | component / sizing contract PASS | 待人工確認 |
| Header | 既有 binding regression PASS | 待人工確認 |
| Account summary | 4 欄 structured row PASS | 待人工確認 |
| OHLC / chart | existing chart tests PASS | 待人工確認 |
| Volume | existing projection / chart path preserved | 待人工確認 |
| Order book | 5+5 models、scroll policy PASS | 待人工確認實際無裁切 |
| Order entry | market / limit semantics regression PASS | 待人工確認 |
| Holdings / Orders / Trades | existing bindings preserved | 待人工確認 |
| Save / Load / Rebind | no change; full regression PASS | 待人工確認 |
| Dark / Light theme | shared palette path preserved | 待人工確認 |

Visual vocabulary：

```text
ENGINEERING = PASS
VISUAL_EVIDENCE = USER_NATIVE_DARK_SCREENSHOT_ACCEPTED / POST_CHANGE_NATIVE_CAPTURE_UNAVAILABLE
DESKTOP_VISUAL_ACCEPTANCE = MANUAL_REVIEW_REQUIRED
```

## 5. Boundary And Invariant Audit

### 5.1 Second Truth

PASS。UI 只讀 immutable / existing projections；OrderBook、AccountLedger、成交與價格來源沒有新增副本。Order book 隱藏 scrollbar 不改資料模型。

### 5.2 Private Cognition Boundary

PASS。本次沒有把 Belief、Goal、GoalThesis、Strategy、RiskAssessment、Memory、Relationship、NPC private portfolio 或 future OrderIntent 加入 player-facing demo。

### 5.3 Direct Domain Mutation

PASS。本次沒有新增 UI 對 matching、accounting、settlement、price 或 persistence 的直接 mutation。既有 command gateway / adapter 邊界維持。

### 5.4 EDT / Refresh / Rebind

PASS。修改只涉及 Swing view presentation 與既有 update path；full regression 中的 UI lifecycle、generation guard、save/load/rebind 與 stale command 測試全部通過。

### 5.5 Frozen Foundation / Persistence

PASS。沒有觸碰 Core Foundation V1 或 Persistence V1 contract，沒有觸發 `FOUNDATION_REOPEN_REQUIRED`。

## 6. Tests

本次新增／加強的 targeted coverage：

- `PortfolioSummaryPanelTest`：四個 account summary 欄位、無重複總資產、compact holdings empty state
- `TradingDetailPanelTest`：玩家可讀 empty states、無 working order 時隱藏取消操作
- `OrderBookPanelTest`：sell / buy 五檔與 vertical scrollbar policy
- `UiTableSupportTest`：header / grid presentation contract

Targeted run：

```text
15 tests / 0 failures / 0 errors / 0 skipped
```

Full run：

```text
Tests run: 595, Failures: 0, Errors: 0, Skipped: 2
```

## 7. Build And Diff Checks

```text
mvn -q test
PASS — 595 tests, 0 failures, 0 errors, 2 skipped

mvn -q -DskipTests compile
PASS

git diff --check
PASS
```

因 repository 在本階段開始前已有多個 migration phase 的未提交變更，`git diff --stat` 會包含既有 dirty worktree。UI-DEMO-2.2 本次 delta 限定於以下 presentation files 與 tests；沒有回復、清理或覆寫其他 phase 的使用者變更。

## 8. Modified Files In This Phase

Production / presentation：

- `StockMainAction/src/main/java/StockMainAction/view/trading/PortfolioSummaryPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/OrderBookPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingDetailPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/OrderEntryPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingDesktopPanel.java`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiTokens.java`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiTableSupport.java`
- `StockMainAction/src/main/java/StockMainAction/view/ui/UiPresentationSupport.java`

Tests：

- `StockMainAction/src/test/java/StockMainAction/view/trading/PortfolioSummaryPanelTest.java`
- `StockMainAction/src/test/java/StockMainAction/view/trading/TradingDetailPanelTest.java`
- `StockMainAction/src/test/java/StockMainAction/view/trading/OrderBookPanelTest.java`
- `StockMainAction/src/test/java/StockMainAction/view/ui/UiTableSupportTest.java`

Documentation：

- `docs/ui/DESIGN_SYSTEM_V1.md`
- `docs/implementation/UI_DEMO_2_2_REPORT.md`

## 9. P0 / P1 / P2

- P0：0
- P1：0
- P2：0 個新增 blocker
- Visual review：1 個環境限制，屬 `MANUAL_VISUAL_ACCEPTANCE_REQUIRED`，不是 domain 或 persistence defect

## 10. Remaining Risks

1. 本次環境沒有可用的 native Computer Use app handle，無法替 post-change render 產生 1280x720、1440x900、1920x1080 screenshots。
2. OrderBook scrollbars 已關閉且自動測試通過，但實際 native DPI / Look-and-Feel 仍需確認五檔不被裁切。
3. `TradingDesktopPanel` 的 0.78 vertical resize weight 需由人工確認在小視窗下仍保留 bottom tabs、account summary 與 status bar 的可讀高度。
4. 以上風險都不涉及 frozen core correctness；若 native review 發現問題，後續應限於 UI layout / tokens / renderer 調整。

## 11. Out Of Scope / Future Backlog

- 不開始 Phase 3B
- 不做 Production Promotion
- 不修改正式 MainView
- 不刪除 legacy UI
- 不新增玩法、NPC、Memory、Relationship、Attention、Career
- 不做專業 TradingView 級 chart interactions
- 不做跨股票 workspace、tutorial 或 achievements

## 12. Final Status

```text
UI_DEMO_2_2_ENGINEERING = PASS
DEMO = READY_FOR_FINAL_VISUAL_ACCEPTANCE
VISUAL = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
PRODUCTION_PROMOTION = NOT_STARTED
PHASE_3B = NOT_STARTED
```

下一步只需進行本階段的人工 native visual acceptance；完成後停止，不自動進入 Phase 3B。
