# Phase 3B.3 — Market Intelligence UI V1 Implementation Report

## 1. Executive Summary

本階段已將既有 Phase 3B.1 的 L1 公開市場訊號，以及 Phase 3B.2 的 L2 匿名參與者活動訊號，接入正式 `TradingDesktopPanel` 的「市場情報」頁籤。

實作完成以下工程目標：

- 建立同一個 session generation、同一個 source tick 的 immutable workspace projection。
- 透過 `FormalTradingQueryFacade` 將交易快照、L1 公開市場情報、L2 匿名活動情報一次交給 UI。
- 以純 presentation model 負責玩家語言、排序、過濾、優先級與 progressive disclosure。
- 保留既有 `OrderBook`、`AccountLedger`、Persistence、RNG、Goal／Belief／Risk／Execution 邊界。
- 新增正式 UI 測試與完整 Maven regression。

工程驗收為 PASS，但本機 Computer Use 找不到可操作的 native Windows Swing window，因此依規格不能宣稱實際桌面視覺驗收通過。

正式決定：

```text
PHASE_3B_3 = REVIEW
MARKET_INTELLIGENCE_UI = REVIEW
ENGINEERING_ACCEPTANCE = PASS
NATIVE_VISUAL_ACCEPTANCE = MANUAL_REQUIRED
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
PHASE_3B_4 = NOT_STARTED
```

## 2. Existing UI Audit

原有正式 UI 已有 `TradingDetailPanel`，其中包含持倉、委託、成交、市場資訊、市場參與者與公開事件頁籤。既有 `TradingDesktopPanel` 已負責查詢、generation guard、背景 refresh 與 EDT publish。

本階段採用既有 detail tab seam：

- 沒有新增第二個 JFrame。
- 沒有新增第二個 trading desktop。
- 沒有建立第二份市場或活動 truth。
- 原有「市場參與者」頁籤仍維持公開身份／類別用途；不把匿名活動訊號誤顯示成具名角色活動。

## 3. Information Architecture

新頁籤固定分成三個主要區域：

1. 市場狀態：八種 L1 訊號的玩家語言摘要。
2. 市場活動：最多三張主要匿名活動卡片，其他活動以隱藏數量 progressive disclosure 表示。
3. 近期變化：由既有 L1／L2 transition projection 產生，最多十筆。

頁首同時顯示「公開市場資料整理」及「僅供觀察，不代表交易建議」說明，避免把情報介面誤解為自動交易建議。

## 4. Production UI Placement

實際 placement：

```text
TradingDesktopPanel
  -> TradingDetailPanel
       -> 市場情報
            -> MarketIntelligencePanel
```

`TradingDetailPanel.apply(...)` 保留原有單一 snapshot overload，並增加帶有 L1／L2 immutable views 的 overload，以維持既有呼叫點相容性。

## 5. L1 Presentation Mapping

`MarketIntelligencePresentationModel` 將八種 `MarketSignalType` 映射為繁體中文：

| L1 類型 | 玩家顯示 |
| --- | --- |
| PRICE_TREND | 近期趨勢 |
| VOLATILITY_CONDITION | 波動狀態 |
| VOLUME_SURGE | 成交量變化 |
| TRADE_FLOW_PRESSURE | 成交壓力 |
| ORDER_BOOK_IMBALANCE | 五檔結構 |
| SPREAD_CONDITION | 買賣價差 |
| LIQUIDITY_THINNESS | 流動性 |
| LARGE_TRADE_ACTIVITY | 大額成交 |

例如 `UP + STRONG` 顯示為「明顯向上」，不顯示原始 enum 名稱。缺少足夠資料時顯示「資料累積中」，而非 `null` 或空白。

台灣市場色彩語意沿用 `UiTokens`：價格向上為紅、向下為綠；五檔買賣偏向不直接套用價格漲跌色，流動性／價差警示另行表達。

## 6. L2 Presentation Mapping

六種 L2 活動映射如下：

| L2 類型 | 玩家顯示 |
| --- | --- |
| LARGE_CAPITAL_ACTIVITY | 大型資金活動 |
| MOMENTUM_CHASING_ACTIVITY | 追價活動 |
| ABSORPTION_ACTIVITY | 依方向顯示承接／壓力受到吸收 |
| CONCENTRATED_SELLING_ACTIVITY | 集中賣壓 |
| LIQUIDITY_PROVISION_ACTIVITY | 流動性供給增加 |
| LIQUIDITY_WITHDRAWAL_ACTIVITY | 流動性下降 |

顯示只使用匿名公開活動語言，不出現 actor name、法人、主力或其他未被 projection 支援的身份推論。

## 7. Absorption Wording

吸收活動採方向相關但非確定性字句：

- SELL_SIDE：`持續承接跡象`，並補充賣方成交壓力存在但價格未同步明顯走弱。
- BUY_SIDE：`買方壓力受到吸收`，並補充買方成交壓力存在但價格未同步明顯走強。
- UNKNOWN／MIXED／LOW：`買賣壓力受到吸收`，並顯示方向不明。

## 8. Attribution Presentation

活動卡片固定顯示：

```text
來源：公開匿名市場活動
```

不顯示具名參與者、不顯示 participant private policy、不顯示 private portfolio，也不把 `BUY_SIDE` 或 `SELL_SIDE` 映射成玩家可見的確定身份。

## 9. Evidence Presentation

UI 使用既有 `ParticipantActivityEvidenceRef` 轉成玩家可讀的證據標籤，例如價格方向、成交量變化、成交壓力、五檔結構、買賣價差、可見深度與大額成交。

`MarketIntelligencePresentationModel` 不重新分析 evidence，也不自行計算活動訊號；證據只作 bounded detail 顯示。

## 10. Conflict Presentation

活動為 `MIXED`、`UNKNOWN` 或證據品質為 `LOW` 時，統一顯示：

```text
方向不明
訊號互相矛盾或證據仍有限，暫不判定方向。
```

此狀態不會轉成買進、賣出、等待、持有或任何交易建議。

## 11. Priority / Filtering

Presentation layer 採 deterministic stable ordering：新鮮度、強度、證據品質、不確定性、最後觀測 tick、活動類型順序。過期訊號不進主要畫面。

限制如下：

- primary activity 最多 3 張。
- 超過 3 張只顯示 bounded hidden count，不擴張畫面。
- 不改變 domain history cap 256。
- 不因 UI 排序或過濾改變任何 runtime state。

## 12. Recent Changes

近期變化由既有 `recentTransitions` projection 組合 L1 與 L2 的最近變化，依 tick 倒序、文字穩定排序，最多保留 10 筆。UI 不建立第二個 transition history，也不修改現有歷史上限。

## 13. Empty / Warm-up States

支援：

- 市場狀態尚在累積時顯示「資料累積中」。
- 沒有當前活動時顯示「目前沒有可辨識的公開活動訊號」。
- 證據不足時顯示「公開活動資料仍在累積中」。
- 初始 render 顯示載入狀態，clear／generation replacement 不保留舊情報。

## 14. Query Boundary

新增 `FormalTradingQueryFacade.readWorkspace()`，在同一個 `GameSessionRuntime.withCurrentSession(...)` 內取得：

```text
FormalTradingViewSnapshot
PublicMarketIntelligenceView
ParticipantActivityView
```

並封裝成 `FormalTradingWorkspaceView`。workspace constructor 強制檢查 symbol 與 source tick 一致，避免 UI 混合不同 tick 的資料。

## 15. Coherent Tick / Generation

`TradingDesktopPanel` background worker 只查詢 immutable workspace；publish 回 EDT 時同時檢查 generation 與 source tick。`onPublished(...)` 會清除 `latestWorkspace` 與 detail panels，舊 session 的情報不會跨 load 留存。

既有 stale result／stale command generation guard 保留；新增 `FormalTradingWorkspaceQueryTest` 證明三份 view 的 source tick 一致。

## 16. EDT / Refresh

查詢仍在既有 worker executor，Swing component mutation 仍由 EDT 執行。既有 `refreshTimer` 與 `refreshQueued` 節流未增加第二個情報 timer，也沒有在 presentation model 中啟動 scheduler。

## 17. Light / Dark Theme

`MarketIntelligencePanel` 使用既有 `UiTokens` 與 `UiPresentationSupport`，支援：

- panel background／foreground。
- section border／secondary text。
- Taiwan market up/down colors。
- warning／info／neutral semantic。

沒有新增獨立 palette 或 hard-coded light-only 顏色。

## 18. Responsive Layout

情報頁使用 scrollable content、bounded card list 與可換行文字，避免窄寬度下把所有 activity 展開成無限高度。既有 production layout 的 headless geometry tests 仍通過。

工程層面對主要 desktop bounds 通過；實際 1280x720、1440x900、1920x1080 的 native readability 尚待人工畫面驗收。

## 19. Accessibility Semantics

方向、證據品質、活動來源與文字本身同時呈現；不依賴顏色作唯一語意。`renderedText()` 作為 test seam 驗證玩家文字 surface，activity title、direction、summary、freshness、evidence 與 attribution 均可被文字讀取。

## 20. Information Leak Audit

本階段 UI 只接收：

```text
FormalTradingViewSnapshot
PublicMarketIntelligenceView
ParticipantActivityView
```

沒有加入 BeliefView、Goal、GoalThesis、GoalDecision、RiskAssessment、private Strategy、Memory、Relationship、NPC private portfolio 或未送出 OrderIntent。

結果：

```text
PRIVATE_COGNITION_LEAK = 0
OWNER_LEAK = 0
NAMED_ACTOR_LEAK = 0
```

## 21. Raw Enum Leak Audit

production presentation model 對 L1／L2 type、bias、strength、quality、freshness 均有明確玩家語言 mapping；測試會檢查 rendered text 不含 raw enum／private cognition token。

結果：

```text
RAW_ENUM_PLAYER_LEAK = 0
```

## 22. Presentation Tests

新增：

- `MarketIntelligencePresentationModelTest`：6 tests，涵蓋 L1 語言、台灣方向語意、吸收文字、衝突／低品質、最多三張 primary、warm-up／過期與 recent changes cap。
- `MarketIntelligencePanelTest`：1 test，涵蓋 headless panel construction、clear、L1 text、raw/private leak。
- `FormalTradingWorkspaceQueryTest`：1 test，涵蓋 immutable workspace source tick／symbol coherence 與 leak absence。

既有 `TradingDetailPanelTest`、`TradingDetailPanelSelectionTest`、`TradingDesktopPanelTest`、`TradingDesktopProductionLayoutTest` 均通過。

## 23. Load / Rebind Test

`TradingDesktopPanel.onPublished(...)` 會清除 intelligence workspace，並沿用既有 generation guard 與 rebind 流程。既有 UI lifecycle／persistence publish tests 加上新 workspace query regression 均通過。

本機無法取得 native window，因此「實際點擊 Load 後情報頁顯示新 session」仍列為人工驗收項目，而非宣稱已完成 native acceptance。

## 24. Performance

沒有新增每 tick 的獨立 Timer 或無界 history。活動 primary 上限為 3、recent changes 上限為 10，evidence 直接使用 bounded refs。query 使用既有 worker／coalescing path。

## 25. Native Visual Evidence

已嘗試使用 Computer Use：啟動 standalone `TradingDesktopDemo` 後，Java process 沒有可 target 的 native main window（`MainWindowHandle = 0`），Computer Use inventory 也沒有可操作的 Windows app；因此沒有偽造 screenshot。

```text
BEFORE_SCREENSHOTS = UNAVAILABLE
AFTER_SCREENSHOTS = UNAVAILABLE
NATIVE_VISUAL_ACCEPTANCE = MANUAL_REQUIRED
```

沒有新增 `docs/ui/evidence/phase-3b3-before/` 或 `phase-3b3-after/` 的虛假證據檔。

## 26. Manual Readability Result

由於執行環境無法取得真正 rendered native Swing window，本項不能判定 PASS。待可操作桌面環境人工確認：

- 市場情報頁籤是否容易找到。
- L1 八列、L2 三張卡片、近期變化是否清楚。
- light／dark theme 對比與台灣紅綠語意。
- 1280x720、1440x900、1920x1080 的實際可讀性。
- warm-up、空活動、衝突與低證據狀態。

## 27. Regression

最終驗證結果：

```text
mvn -q test
Tests run: 650
Failures: 0
Errors: 0
Skipped: 2

mvn -q -DskipTests compile
PASS

git diff --check
PASS (exit code 0)
```

既有 Core Foundation、Persistence、3B.1、3B.2、actor regression、UI lifecycle 與新增 targeted tests 均通過。沒有修改 persistence schema、codec、repository、RNG、OrderBook、AccountLedger 或交易語意。

## 28. P0 / P1 / P2

```text
P0 = 0
P1 = 0
P2 = 0
```

Native visual acceptance pending 是環境限制與人工驗收 gate，不是已發現的 P0／P1／P2 implementation defect。

## 29. Final Decision

```text
PHASE_3B_3 = REVIEW
MARKET_INTELLIGENCE_UI = REVIEW
PLAYER_READABILITY = REVIEW
INFORMATION_HIERARCHY = PASS (engineering)
L1_PRESENTATION = PASS
L2_PRESENTATION = PASS
ATTRIBUTION_PRESENTATION = PASS
GENERATION_REBIND = PASS (automated)
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
3B_1_REOPEN = NONE
3B_2_REOPEN = NONE
ENGINEERING_ACCEPTANCE = PASS
NATIVE_VISUAL_ACCEPTANCE = MANUAL_REQUIRED
```

### 本階段實際新增／修改

新增：

- `FormalTradingWorkspaceView`
- `MarketIntelligencePresentationModel`
- `MarketIntelligencePanel`
- `MarketIntelligencePresentationModelTest`
- `FormalTradingWorkspaceQueryTest`
- `MarketIntelligencePanelTest`

修改：

- `FormalTradingQueryFacade`
- `TradingDesktopPanel`
- `TradingDetailPanel`

既有 dirty worktree 中其他階段的變更未被 revert、reset、clean 或移動；本報告只描述本 Phase 的情報 UI 增量。

### Intentional Behavior Differences

- 正式 trading desktop 多一個「市場情報」頁籤。
- 玩家看到的是公開、匿名、整理後的 L1／L2 市場線索，不是具名角色真值。
- 證據不足與訊號衝突會明確顯示不確定，不會被 UI 轉成確定方向。
- 市場情報只作觀察，不會改變下單、Goal、Belief、Risk、Execution 或 Persistence。

### Remaining Risk / Next Action

下一步只限於人工 native visual acceptance 與必要的狹窄視覺修正；不得在本報告後自動開始 Phase 3B.4、Memory、Relationship、Attention、Career 或其他玩法／角色 migration。
