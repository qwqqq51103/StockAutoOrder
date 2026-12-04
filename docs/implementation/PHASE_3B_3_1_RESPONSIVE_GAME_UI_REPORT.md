# Phase 3B.3.1 — Responsive Game UI & Market Intelligence Visual Redesign Report

## 1. Executive Result

本階段已完成 responsive production implementation 與 Market Intelligence 的 player-facing game-like hierarchy。所有修改停留在 Swing view、presentation projection、layout policy 與 UI 測試；沒有重新開啟 Core Foundation、Persistence 或交易領域契約。

正式判定：

```text
PHASE_3B_3_1 = REVIEW
RESPONSIVE_TRADING_DESKTOP = PASS_ENGINEERING
FULL_MODE = PASS_ENGINEERING
COMPACT_MODE = PASS_ENGINEERING
MINIMUM_MODE = PASS_ENGINEERING
MARKET_INTELLIGENCE_GAME_UI = PASS_ENGINEERING
GAME_LIKE_HIERARCHY = PASS_ENGINEERING
SPLIT_PANE_DEFAULT = PASS_ENGINEERING
MANUAL_DIVIDER_REQUIRED = YES (native screenshot acceptance still required)
ENGINEERING_FIX_COMPLETE = YES
NATIVE_VISUAL_ACCEPTANCE = MANUAL_REQUIRED
FOUNDATION_REOPEN = NONE
3B_1_REOPEN = NONE
3B_2_REOPEN = NONE
PHASE_3B_4 = NOT_STARTED
```

`REVIEW` 不是因為發現 P0/P1；原因是目前執行環境沒有可被 Computer Use 取得的 native Swing window，無法提供真實 rendered screenshot 作為最後的人工視覺驗收證據。

## 2. Scope and Boundary

### In scope

- 將既有 `TradingDesktopPanel` 改為依可用 viewport 尺寸切換 FULL、COMPACT、MINIMUM。
- 保留 chart、OrderBook、OrderEntry 與 lower detail tabs 的可用性。
- 讓 active detail tab 影響下方 workspace 的空間優先級。
- 將既有 L1/L2 Market Intelligence projection 整理成市場概況、狀態摘要、值得注意的活動、最近變化。
- 以既有 immutable public views 擴充 player-facing 描述與 responsive disclosure。
- 補充幾何矩陣、presentation projection、responsive panel 與 native-smoke 對應測試。

### Out of scope

- `OrderBook`、`AccountLedger`、`UserAccount`、price/fill semantics。
- Goal、Belief、Risk、actor cognition、named-agent 行為。
- Persistence、snapshot、codec、repository、RNG、order sequence、generation contract。
- Phase 3B.4 Player Inference、named attribution 或其他新玩法。

## 3. Baseline and Evidence

本階段計畫 baseline 為：

```text
650 tests
0 failures
0 errors
2 skipped
```

實際完整回歸結果為：

```text
Tests run: 655
Failures: 0
Errors: 0
Skipped: 2
```

測試數增加 5，來源是本階段新增的 layout policy、responsive panel 與 Market Intelligence responsive coverage；沒有刪除既有測試。

Computer Use / native visual evidence：

- 已呼叫 Computer Use 取得目前可用桌面 surfaces；回傳 `apps = []`，只有瀏覽器 surface，沒有可控制的 native Swing app。
- 已嘗試啟動 `TradingDesktopDemo`，Java process 可啟動但 `MainWindowHandle = 0`、無 window title，Computer Use 仍無法取得 rendered native window。
- 沒有偽造 screenshot，也沒有將 headless 或無 handle 的 process 當成視覺驗收。
- Before screenshots：`UNAVAILABLE`。
- After screenshots：`UNAVAILABLE`。

因此本報告只能宣告 engineering acceptance，不能宣告 `DESKTOP_VISUAL_ACCEPTED`。

## 4. Production Route

正式交易 surface 仍是：

```text
StockMarketSimulation
→ MainView / Formal Trading surface
→ TradingDesktopPanel
→ FormalTradingQueryFacade / FormalTradingCommandGateway
→ existing runtime / domain boundaries
```

本階段沒有另建第二個 market truth、第二個 query loop 或另一套交易 command route。`TradingDesktopPanel` 仍只負責 view composition、refresh scheduling、generation guard 與 command adapter。

## 5. Responsive Layout Policy

新增 `TradingDesktopLayoutPolicy`，以 panel 的可用 viewport 為輸入，不以 monitor resolution 直接決策：

| Mode | 條件 | 主要行為 |
| --- | --- | --- |
| FULL | width ≥ 1800 且 height ≥ 1000 | chart 與 detail workspace 保留完整比例，完整 order-entry 輔助文字 |
| COMPACT | width 1400–1799 或 height 801–999 | 保留核心交易控制，縮減輔助文字，維持 OrderBook 五檔與 submit |
| MINIMUM | width ≤ 1399 或 height ≤ 800 | trading surface 優先，壓縮 detail 與 order-entry 輔助區，避免核心控制消失 |

必要 divider / minimum policy：

- 主要 body split divider 為 7 px，避免不可拖曳或難以辨識。
- detail priority 分為 `STANDARD`、`INTELLIGENCE`、`TABLE`。
- active Market Intelligence tab 會取得較高 detail ratio；table tab 取得小幅可讀性優先。
- user 已調整的 divider ratio 暫時保留並限制在 bounded range `0.35–0.82`。
- 重新計算 layout 不會建立新的 timer 或 polling loop。
- 在極小 host size 下，先保護 chart/order-book/order-entry 的 trading surface，detail 允許縮小並依自身 scroll 能力承載。

本階段矩陣測試涵蓋：

```text
2560×1440  FULL
1920×1080  FULL
1600×900   COMPACT
1440×900   COMPACT
1366×768   MINIMUM
```

`ResponsiveOrderSideLayout` 保持 OrderBook 在上、OrderEntry 在下；COMPACT/MINIMUM 時隱藏非必要 hint/message，保留買賣、市價/限價、價格/數量與 submit 核心操作。

## 6. Layout Defect Reconciliation

在 production layout test 中發現 Swing `JTabbedPane` 隱藏頁可能保留負的 stale bounds。這不是 domain 狀態問題，但會污染幾何驗證並可能造成下層 `GridLayout` 計算負高度。

已採 presentation-only 防禦：

- `PortfolioSummaryPanel` 在 layout 後對隱藏 stale child 的 container bounds 做非負 clamp。
- layout assertion 僅檢查 visible rendering tree，不把不可見、尚未重新 layout 的 tab child 當成畫面可見元件。
- 沒有修改帳戶資料、持倉、交易或 snapshot。

## 7. Market Intelligence Game-like Hierarchy

`MarketIntelligencePanel` 現在依玩家閱讀順序呈現：

1. `市場概況`：一句話說明目前是暖機、方向分歧、買方偏強、賣方偏強或中性。
2. `市場狀態`：趨勢、買賣壓力、訂單簿、成交活躍、波動、流動性、資料新鮮度等 status tiles。
3. `值得注意的活動`：以匿名、公開可見的 activity signal 形成卡片，包含方向、強度、證據與 freshness。
4. `最近變化`：保留近期變化紀錄，讓玩家從市場痕跡理解判斷如何改變。

資料來源仍限於：

```text
PublicMarketIntelligenceView
ParticipantActivityView
MarketSignal / ParticipantActivitySignal
ParticipantActivityEvidenceRef
```

沒有加入：

- named actor identity 或 participant private portfolio。
- Belief、Goal、GoalThesis、GoalDecision、RiskAssessment、Memory、Relationship。
- BUY/SELL recommendation、勝率暗示或 future order information。
- raw internal enum 直接顯示給玩家。

同一組 L1/L2 input 在三種 responsive mode 下仍保留相同 headline 與相同語意；COMPACT/MINIMUM 只降低 disclosure 數量，不改變結論：

| Disclosure | FULL | COMPACT | MINIMUM |
| --- | ---: | ---: | ---: |
| 主要 activity cards | 3 | 3 | 2 |
| 最近變化 rows | 8 | 6 | 4 |
| 單張 activity 的 evidence chips | 4 | 3 | 2 |

超過顯示上限的資料以 `+N` 表示，不偷偷捨棄存在性。

Presentation wording 例子：

- 暖機：`正在觀察市場…需要更多成交資料才能形成市場判斷。`
- 分歧：`市場方向分歧`，並保留證據有限的說明。
- 活動強度：以分段視覺與文字強度呈現，tooltip 明確說明不代表勝率或買賣建議。
- attribution：`參與者未識別`，不製造假身份。

## 8. Theme, Color, and Readability

- 沿用既有 `UiTokens`、`UiPresentationSupport` 與 palette，不在 panel 內建立第二套色票。
- 台灣市場慣例仍由既有 semantic palette 統一處理：上漲/正向為紅、下跌/負向為綠，並搭配文字與符號，不靠顏色單獨傳達含義。
- 狀態 tile 與 activity card 同時保留文字、標題與結構，避免只靠顏色判斷。
- Market Intelligence 的內容區保留 scrollbar，避免窄版面硬塞造成水平溢出。

## 9. Information Boundary Audit

結果：

```text
PRIVATE_COGNITION_LEAK = 0
OWNER_LEAK = 0
NAMED_ACTOR_LEAK = 0
RAW_ENUM_PLAYER_LEAK = 0
```

程式碼檢查確認 Market Intelligence presentation layer 只匯入 `model.intelligence` 的 public projection 與 activity projection；沒有匯入 Belief、Goal、Risk 或 private actor state。正式 UI 不顯示 debug truth。

`TradingDesktopPanel` 對交易操作仍只呼叫既有 `FormalTradingCommandGateway`；沒有直接寫入 `OrderBook`、`AccountLedger`、`UserAccount` 或 price state。

## 10. Refresh, EDT, and Rebind

- 既有單一 `refreshTimer` 與 `refreshQueued` coalescing 保留；本階段沒有新增第二個 timer、scheduler 或 polling loop。
- Query worker 讀取 workspace，Swing component mutation 仍回到 EDT。
- session generation guard 與 `GameSessionRuntime` publish/rebind route 未改變。
- save/load、stale query、stale command、post-load rebind 仍沿用 Phase 3A 的 boundary。
- Market Intelligence responsive mode 是由既有 detached projection 重新投影，不會重新讀取 domain truth。

## 11. Tests

本階段 targeted 測試：

```text
MarketIntelligenceResponsivePanelTest
MarketIntelligencePresentationModelTest
MarketIntelligencePanelTest
TradingDesktopProductionLayoutTest
TradingDesktopLayoutPolicyTest
TradingDesktopPanelTest
TradingDetailPanelTest
TradingDetailPanelSelectionTest
```

結果：

```text
Targeted: 16 tests, 0 failures, 0 errors, 0 skipped
Full Maven: 655 tests, 0 failures, 0 errors, 2 skipped
Compile: PASS
git diff --check: PASS
Phase-file trailing-whitespace audit: PASS
```

覆蓋重點：

- FULL/COMPACT/MINIMUM mode matrix。
- bounded user divider ratio。
- chart、5 檔 OrderBook、submit、Market Intelligence 與 detail tabs 在可驗證 viewport 下仍存在。
- visible component bounds 非負。
- Market Intelligence 三種 mode 的相同 input / 相同 headline / 有界 disclosure。
- no horizontal scroll requirement。
- private cognition / named actor / raw enum 文本與 projection boundary。
- active tab 改變 detail priority。

## 12. Manual Native Acceptance Checklist

目前尚未完成的不是程式測試，而是 native visual gate。人工驗收仍需在可取得真實 Swing window 的環境確認：

- 2560×1440 與 1920×1080 不需先拖 divider 才能看見完整交易 surface。
- 1600×900 與 1440×900 的 chart、五檔、下單與 intelligence 仍可舒適閱讀。
- 1366×768 不出現核心控制被裁切、submit 消失或 detail workspace 永久餓死。
- Market Intelligence 在約 5 秒內能回答「現在市場大致怎樣、哪些公開活動值得注意、證據有多強」。
- header、chart、OrderBook、OrderEntry、lower tabs、status bar 的實際字級、間距與折行符合產品接受標準。

## 13. Severity Classification

```text
P0 = 0
P1 = 0
P2 = 0 identified code/product defects
```

Native screenshot 缺失是驗收環境限制，不將它偽裝成產品 defect；因此另列為：

```text
MANUAL_NATIVE_VISUAL_REQUIRED
```

## 14. Core and Persistence Integrity

```text
CORE_FOUNDATION = FROZEN
PERSISTENCE = FROZEN
PERSISTENCE_SCHEMA_CHANGE = NONE
FOUNDATION_REOPEN = NONE
```

本階段沒有修改：

- matching authority：`OrderBook`。
- accounting authority：`UserAccount / AccountLedger`。
- fill-only price semantics。
- RNG / order sequence。
- snapshot / restore / atomic publish / codec / repository。
- Goal、Belief、Risk 或 actor runtime。

## 15. Current-phase File Summary

### Production Java / presentation

- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingDesktopLayoutPolicy.java` — 新增 bounded responsive policy。
- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingDesktopPanel.java` — active-tab-aware body split、mode apply、divider retention。
- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingDetailPanel.java` — responsive detail mode 與 tab priority seam。
- `StockMainAction/src/main/java/StockMainAction/view/trading/MarketIntelligencePanel.java` — game-like hierarchy、mode disclosure、evidence presentation。
- `StockMainAction/src/main/java/StockMainAction/view/formal/MarketIntelligencePresentationModel.java` — bounded responsive projection 與 player-facing wording。
- `StockMainAction/src/main/java/StockMainAction/view/trading/OrderEntryPanel.java` — compact mode 隱藏非必要輔助訊息，保留核心交易控制。
- `StockMainAction/src/main/java/StockMainAction/view/trading/PortfolioSummaryPanel.java` — presentation-only stale hidden child bounds 防禦。
- `docs/ui/formal-trading-desktop-v1.md` — 補充 responsive desktop 與 Market Intelligence hierarchy contract。

### Tests

- 新增 `TradingDesktopLayoutPolicyTest`。
- 新增 `MarketIntelligenceResponsivePanelTest`。
- 擴充 `MarketIntelligencePresentationModelTest`。
- 擴充 `TradingDesktopProductionLayoutTest`。

## 16. Remaining Risks and Next Step

剩餘風險只有 native visual acceptance 尚未在本環境完成。後續人工驗收若發現真實視窗的 divider、折行、字級或 spacing 問題，應先以 UI-only 修正處理；只有觸及 P0/P1 foundation 或 persistence contradiction 才可 reopen frozen foundation。

本階段完成後停止。`Phase 3B.4 Player Inference`、named attribution、Memory、Relationship、Attention、Career 與其他玩法均未開始。
