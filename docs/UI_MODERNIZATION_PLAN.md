# Java Swing UI Modernization — UI-M0 現況審計與遷移總計畫

文件狀態：`UI-M0 = UI_M0_PASS`
文件性質：現況審計、邊界確認、後續遷移規劃
最後更新：2026-09-21

本文件是 Java Swing UI Modernization master migration 的 M0 產物。它記錄目前程式的可觀察事實、UI 與 application/domain 的耦合、後續遷移順序與風險；不代表 M1～M10 已完成，也不把目標架構誤寫成目前已有功能。

## 1. Executive Summary

目前專案有兩個同時存在的 UI 表面：

1. 舊有 `MainView`／`ControlView` 系統，功能完整但 `MainView` 是大型 JFrame monolith，直接接觸 `StockMarketModel`、`OrderBook`、策略設定與多種 legacy view。
2. 新的 Formal Trading UI，透過 `FormalTradingQueryFacade` 與 `FormalTradingCommandGateway` 連接 `GameSessionRuntime`，已具備較清楚的 presentation/application adapter boundary。

目前的現況不是「沒有 UI 架構」，而是「新舊 UI 並存，且舊 UI 的責任與資料邊界尚未收斂」。因此後續 modernization 應採增量遷移：保留可工作的 Formal UI adapter 邊界，逐步把仍需玩家使用的 legacy surface 轉成 immutable projection／application command adapter；不對交易核心、撮合、帳務、Persistence 或角色認知做重寫。

M0 審計沒有發現需要立即重開 Core Foundation V1 或 Persistence V1 的 P0/P1 矛盾。主要風險是 UI 層的高耦合、重複樣式語意、資源載入缺乏集中管線、Formal 與 legacy 並存造成的產品一致性，以及目前無法取得實際 native desktop screenshot 的驗收環境限制。

## 2. Scope、Source of Truth 與審計方法

### 2.1 本次掃描範圍

M0 已掃描：

- `StockMainAction/src/main/java/`
- `StockMainAction/src/test/java/`
- `StockMainAction/src/main/resources/`（目前不存在）
- `StockMainAction/pom.xml`
- 相關正式文件：`docs/ui/UI-SPEC.md`、`docs/gdd/08-desktop-ui-ux-information-architecture.md`、`docs/architecture/formal-trading-ui-v1-contract.md`、`docs/architecture/current-state.md`、`docs/architecture/gaps.md`

### 2.2 判讀標記

- **FACT**：可由目前 source、設定或測試直接確認。
- **INFERENCE**：由呼叫鏈、責任分布或多處 source 合併推論，後續實作前仍要保留驗證點。
- **UNKNOWN**：目前沒有足夠證據，不能先當成設計決策。

### 2.3 本階段限制

- M0 不修改 Java、`pom.xml`、domain model、OrderBook、AccountLedger/UserAccount、Persistence、RNG、Goal／Belief／Risk 或 actor runtime。
- M0 不宣稱任何視覺驗收 PASS；實際 native desktop screenshot 在目前環境不可用，屬於後續人工／Computer Use 視覺驗收項目。
- M0 不開始 M1，也不開始 Phase 3B 或其他玩法開發。

## 3. Current UI Architecture

### 3.1 啟動與視窗呼叫鏈

目前正式啟動路徑可整理為：

```text
StockMarketSimulation
  → FlatDarkLaf / fallback LookAndFeel
  → SwingUtilities.invokeLater
  → StockMarketModel + GameSessionRuntime
  → MainView + ControlView
  → StockMarketController
  → MainView.dockControlView(ControlView)
  → MainView.setVisible(true)
  → controller.startSimulation()
```

證據：`StockMainAction/src/main/java/StockMainAction/StockMarketSimulation.java`。入口在 EDT 建立主要 model、runtime、view 與 controller；`MainView` 初始為 `1600×900`、最小 `1100×700`，`ControlView` 初始為 `700×750`、最小 `620×650`。

### 3.2 Formal Trading route

正式交易畫面的 application route 為：

```text
StockMarketController
  → MainView.installFormalTradingScreen(...)
  → FormalTradingScreenPanel
  → FormalTradingQueryFacade / FormalTradingCommandGateway
  → GameSessionRuntime
  → immutable FormalTradingViewSnapshot / guarded commands
```

這條路徑是目前最適合作為後續 UI modernization anchor 的 seam。`FormalTradingScreenPanel` 不直接引用 `StockMarketModel`、`OrderBook` 或 `UserAccount`，而是依賴 application facade/gateway；應保留此邊界並逐步擴充 immutable projection，而不是讓新元件回頭讀 domain truth。

### 3.3 MainView 的目前責任

`StockMainAction/src/main/java/StockMainAction/view/MainView.java` 約 5,390 行，負責：

- 主視窗、主要 tab 與 ControlView docking。
- 市場圖表、K 線／OHLC 顯示、Volume、Tape、技術指標與事件等 legacy presentation。
- 多個 table model、renderer、表單與設定操作。
- 部分 model 直接讀取／設定、UI refresh、主題切換與狀態協調。
- `ChartUpdateCoordinator`、`UiUpdateCoordinator`、pending chart queue 與 1 秒 Swing timer 等生命週期工作。

這使 `MainView` 同時扮演 window shell、presentation、adapter、部分 application coordination 與 domain access，屬於本專案最高風險的 modernization target。

### 3.4 ControlView 的目前責任

`StockMainAction/src/main/java/StockMainAction/view/ControlView.java` 約 468 行，原本是獨立 JFrame，現在可由 `MainView.dockControlView` 放入主視窗右側。其 tab 包含 Game Dashboard、Trading、Quick Trade、Risk Control、Price Alert、Personal Stats、Matching Engine 與 Main Force Status。它同時承擔玩家操作、測試／sandbox 控制及多個 legacy panel 的容器責任；後續必須先區分 player-facing 與 debug/development surface，不能直接整個刪除。

### 3.5 Formal Trading screen 的目前責任

`StockMainAction/src/main/java/StockMainAction/view/formal/FormalTradingScreenPanel.java` 約 652 行，目前具備：

- Header、價格圖表、右側 Order Book／Order Entry。
- 帳戶／持倉、我的委託、我的成交、市場資訊、市場參與者等下方 tab。
- JFreeChart、`DefaultTableModel`、5 個主要 `JTable`。
- 單一 background executor、`refreshQueued` coalescing 與 `bindingEpoch` generation guard。
- `FormalTradingUiFormatter` 集中處理金額、價格、股數與 command feedback。

目前分類為 `PRESENTATION_WITH_APPLICATION_ADAPTER`，建議 `KEEP` 並在後續 M1～M3 逐步 productize，而不是重寫成另一套獨立交易真相。

## 4. UI Inventory

### 4.1 檔案規模

`view/` 目前掃描到 66 個 unique entry，其中 65 個 Java 檔案，另有非 Java entry。代表性檔案：

| 區域 | 檔案 | 規模／角色 | M0 判定 |
|---|---|---:|---|
| 主視窗 | `view/MainView.java` | 約 5,390 行 | HIGH_RISK_LEGACY |
| 控制視窗 | `view/ControlView.java` | 約 468 行 | MIXED_UI_APPLICATION |
| 正式交易 | `view/formal/FormalTradingScreenPanel.java` | 約 652 行 | KEEP / ADAPT |
| 正式 formatter | `view/formal/FormalTradingUiFormatter.java` | 約 97 行 | KEEP / shared helper candidate |
| 委託 | `view/OrderViewer.java` | 約 727 行 | UI_DOMAIN_COUPLED |
| 五檔 | `view/OrderBookView.java` | 約 443 行 | UI_DOMAIN_COUPLED |
| 成交歷史 | `view/TransactionHistoryViewer.java` | 約 159 行 | UI_DOMAIN_COUPLED |
| 快速交易 | `view/components/QuickTradePanel.java` | 約 645 行 | MIXED_UI_APPLICATION |
| 交易歷史 panel | `view/transaction/TransactionHistoryPanel.java` | 約 324 行 | MIXED_UI_APPLICATION |

### 4.2 Swing component inventory

以下是「包含該元件型別的檔案數」，不是 runtime instance 數：

| 元件 | 檔案數 | 元件 | 檔案數 |
|---|---:|---|---:|
| `JFrame`／`JDialog`／`JWindow` | 6 | `JPanel` | 27 |
| `JTable` | 8 | `JList` | 6 |
| `JTabbedPane` | 6 | `JScrollPane` | 18 |
| `JSplitPane` | 4 | `JButton` | 20 |
| `JToggleButton` | 3 | `JLabel` | 24 |
| text field／area | 14 | `JComboBox` | 14 |
| `JSpinner` | 14 | `JMenuBar` | 1 |
| `JToolBar` | 2 | `JOptionPane` | 11 |
| `JTree`／`JRadioButton`／`JSlider` | 0 | `JPopupMenu` | 0 |

### 4.3 Layout inventory

| Layout／作法 | 檔案數 | 判讀 |
|---|---:|---|
| `BorderLayout` | 24 | 目前主要 shell 與 panel 結構 |
| `FlowLayout` | 22 | 小型操作列／label 群組較多 |
| `GridBagLayout` | 10 | 表單與資訊區域，維護成本較高 |
| `GridLayout` | 10 | 固定格狀資訊／設定區 |
| `BoxLayout` | 4 | 垂直／水平堆疊 |
| `CardLayout` | 1 | 少量狀態切換 |
| `GroupLayout`／`SpringLayout` | 0 | 尚未使用 |
| `setLayout(null)` | 0 | 沒有廣泛 null layout |
| `setBounds(...)` | 1 | `MainViewPanelFactory` 的 chart／OHLC layered overlay |

唯一的 `setBounds` 位於 `MainViewPanelFactory.layeredChartWithOhlc`，用於 `JLayeredPane` 中讓圖表填滿容器、讓 OHLC overlay 固定在左上角。它是局部 custom overlay，不應被誤判成整個 UI 都使用 absolute layout；但後續仍需納入 resize 與 DPI 測試。

### 4.4 Table、renderer 與 chart 相關檔案

目前 table／renderer／chart 資料處理散落在：

- `MainView`
- `FormalTradingScreenPanel`
- `OrderBookTable`
- `OrderViewer`
- `TransactionHistoryPanel`
- `TransactionCellRenderer`
- `PersonalStatsPanel`
- `PriceAlertPanel`
- `QuickTradePanel`
- `LogViewerWindow`
- `view/chart/` 下的 chart panel、dataset、coordinator 與 technical indicator helper

主要問題不是沒有元件，而是 formatting、color semantic、空資料狀態、table 欄位與 refresh lifecycle 可能重複實作。M2/M3 應先建立共用 presentation helper，再小範圍替換，不應一次抽象出過大的 component framework。

## 5. Business Coupling Analysis

### 5.1 分類定義

| 分類 | 定義 | 後續策略 |
|---|---|---|
| `PURE_PRESENTATION` | 只處理元件、格式化、renderer 或 immutable view data | KEEP，必要時抽共用 helper |
| `PRESENTATION_WITH_APPLICATION_ADAPTER` | 透過 query／command facade 與應用層互動 | KEEP，作為正式 target seam |
| `MIXED_UI_APPLICATION` | UI 同時協調 command、async、設定或 application flow | ADAPT，逐步拆 controller／adapter |
| `UI_DOMAIN_COUPLED` | UI 直接持有 domain model、listener 或 mutable truth | 高風險遷移，先建立 projection／gateway |
| `HIGH_RISK_LEGACY` | 大型 monolith、跨多個 domain／UI／控制責任 | 只做切片遷移，不做一次性重寫 |

### 5.2 主要耦合證據

- `MainView` 直接 import `StockMarketModel` 與 `OrderBook`，並持有 model field；其部分方法會讀寫 `model.getOrderBook()`、`setMaxMarketSlippageRatio`、`RetailStrategyConfig` 等。
- `OrderViewer` 直接持有 `OrderBook`，建構子接收 core `OrderBook`，並保留取消委託的 legacy 直接耦合痕跡。
- `OrderBookView` 直接依賴 `OrderBook` 與 volume map。
- `TransactionHistoryViewer` 直接實作 `StockMarketModel.TransactionListener` 並接收 model。
- `view/order/OrderViewerCoordinator` 已有 `OrderBookSnapshot.capture(orderBook)` 與 update coalescing，這是可沿用但仍需逐步隔離 listener/domain access 的過渡 seam。
- `RetailStrategySettingsPanel` 直接引用 `StockMarketModel.RetailLogicModel`／`RetailStrategyConfig`，需先判定這是 player-facing 設定還是 sandbox/debug 工具。

這些是 migration targets，不是 M0 要立即修改的缺陷。M0 沒有證據顯示它們已繞過 OrderBook matching 或 AccountLedger；但它們使未來視覺重構容易意外擴大 domain 讀寫範圍，故列為 P1/P2 風險監控項。

### 5.3 Private cognition boundary audit

目前在正常 `view/` source 中未發現 `BeliefView`、`BeliefSnapshot`、`GoalDecision`、`RiskAssessment` 或 `OrderIntent` 的直接 private cognition import；Formal UI 使用的是公開投影／交易 facade。這是目前的良好邊界證據，但後續新增 panel 時仍需以 static import audit 與 projection test 持續維持，不得因「讓 UI 更豐富」而顯示 NPC private truth。

### 5.4 Debug／development surface

`ControlView` 的 Matching Engine、Risk Control、Main Force Status、部分策略與噪音資訊，及 `devtools/workflow/` 相關 surface，不能自動視為正式 player-facing UI。後續需要使用情境 audit，將表面分類為：

- `PLAYER-FACING`
- `SANDBOX/DEBUG`
- `DEVELOPMENT-ONLY`

這項分類完成前，不刪除 legacy tabs，也不把 debug truth 搬入 Formal Trading screen。

## 6. Style、Theme 與 Resource Audit

### 6.1 目前 style 使用量

掃描 `view/` 及相關入口後，包含下列 pattern 的檔案數為：

| Style pattern | 檔案數 |
|---|---:|
| `new Color(...)` | 16 |
| `Color.` | 13 |
| `setForeground` | 14 |
| `setBackground` | 12 |
| `new Font(...)` | 12 |
| `setFont` | 17 |
| `BorderFactory` | 20 |
| `TitledBorder` | 12 |
| `EmptyBorder` | 15 |
| `LineBorder` | 3 |
| `CompoundBorder` | 6 |
| `setPreferredSize` | 11 |
| `setMinimumSize` | 5 |
| `UIManager` | 3 |
| `LookAndFeel` | 2 |

目前樣式語意主要分散在 `MainView`、`MainViewPanelFactory`、各 panel、renderer 與 `UiThemeManager`。這使紅／綠交易語意、dark/light app state、字體與 spacing 容易各自演化。

### 6.2 UiThemeManager 現況

`view/main/UiThemeManager.java` 已有 local dark color map，並以 `UIManager.put(...)`、`updateComponentTreeUI(...)` 套用；啟動入口則先嘗試 `FlatDarkLaf`，失敗時 fallback system LookAndFeel。這代表 FlatLaf 已是實際依賴與 bootstrap 路徑，不需要在 M0 另造 theme engine。

目前尚未形成完整的 token taxonomy：沒有清楚分開 market semantic、application state、surface、border、text、spacing、typography，也沒有看到 theme preference persistence。M1/M2 應以 adapter/token layer 漸進整合，不要一次替換所有既有 hardcoded style。

### 6.3 Resource／icon 現況

- `StockMainAction/src/main/resources/` 目前不存在。
- 唯一找到的 active relative filesystem icon load 是 `OrderViewer.java` 的 `new ImageIcon("icons/orders.png").getImage()`。
- `ControlView` 有被註解掉的 `icons/trade.png` 參考。
- `OrderViewer` 有一個 anonymous `Icon` factory。
- 未找到現有 `getResource`、`getResourceAsStream`、`ImageIO` 或 SVG loader 的正式 UI pipeline。

後續應建立集中 `IconManager`／resource resolver，並讓資源放入 classpath；但 M0 不新增依賴、不移動圖片、不修改 legacy icon loading。

## 7. Dependency Recommendation

### 7.1 FlatLaf

**現況：已使用，建議保留。**

`pom.xml` 已含 FlatLaf `3.6.1`，entry point 已使用 `FlatDarkLaf`，`UiThemeManager` 亦能更新 component tree。後續決策應是：統一 bootstrap 與 token 覆寫責任，避免 MainView、Formal UI、UiThemeManager 各自改 LookAndFeel；不是重新引入另一個 UI toolkit。

### 7.2 MigLayout

**現況：未引入，M0 不新增。**

目前已有 BorderLayout、JSplitPane、GridBagLayout、GridLayout、BoxLayout，且沒有廣泛 null layout。MigLayout 是否值得引入，應在 M1/M3 以 Formal Trading header、order book、order entry 的小型 POC 實測決定；只有能明確降低 GridBag／resize 複雜度時才新增，避免為了流行工具擴大 dependency surface。

### 7.3 SVG icon library

**現況：未引入，尚未決策。**

目前只有零散 PNG path 與 custom Icon。後續可評估 FlatLaf 的 icon 能力或單一 SVG library，但必須先確認 Java 17、打包方式、DPI、dark/light tint、license 與測試支援。M0 不假設具體 library，也不在沒有 icon asset inventory 前加入依賴。

### 7.4 JFreeChart

**現況：已使用，建議保留。**

`pom.xml` 已含 JFreeChart `1.5.4`，Formal Trading screen 與 legacy chart 均依賴它。後續 chart productization 應擴充 immutable OHLC projection，不能在 Swing 中重建第二套 authoritative candle truth。

## 8. Design System 初步定義

本節是後續 M2 的方向，不是 M0 的 Java implementation。

### 8.1 Token 分層

應至少分成：

1. **Surface tokens**：window、panel、elevated panel、table、input、border。
2. **Text tokens**：primary、secondary、muted、inverse、disabled。
3. **Trading semantic tokens**：上漲／買進、下跌／賣出、neutral、成交、掛單、部分成交。
4. **Application state tokens**：success、warning、danger、info、loading、disabled。
5. **Layout tokens**：4、8、12、16、24、32 的 spacing scale，及一致的 border radius／divider。
6. **Typography tokens**：screen title、section title、market value、table header、body、caption、monospace numeric。

交易語意與一般 application state 不應只靠同一個 `green/red` 顏色混用。台灣股票語境下，上漲使用紅色、下跌使用綠色，且必須搭配 `+`／`-`／文字，不可只靠顏色傳遞語意。

### 8.2 Component 原則

- 共用 formatter、status badge、numeric label、table column helper、empty state 與 icon resolver。
- 保持 component API 小而明確；不為每一個 Swing component 建 wrapper。
- immutable snapshot 進入 presentation component，command 只能經 application gateway。
- renderer 只負責 rendering，不重新查詢 domain 或改寫帳務／撮合狀態。

## 9. 後續 Target Architecture

目標不是立即替換所有 class，而是逐步形成以下層次：

```text
GameSessionRuntime / immutable domain projection
          ↓
Application query facade / command gateway
          ↓
FormalTradingViewSnapshot / feature-specific view models
          ↓
Presentation components + centralized UI formatter/theme/icon helpers
          ↓
MainView shell / Formal Trading screen / player-facing tabs
```

另保留：

```text
Legacy MainView / ControlView / debug panels
          ↓ 逐步 adapterize，非一次刪除
Legacy-only or sandbox/development surface
```

核心不變：

- `OrderBook` 是唯一 matching engine。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- 價格只能由實際成交改變。
- UI 不得直接製造 Order、Trade、price、cash 或 shares。
- Private cognition 不進正式 Career/player UI。
- UI refresh、query、command、disk work 維持 EDT／worker 邊界與 generation guard。

## 10. Migration Phases

以下是 master migration 的狀態矩陣。只有 M0 已完成；其餘階段目前都未開始。

| Phase | 主題 | 狀態 | M0 備註 |
|---|---|---|---|
| UI-M0 | Current UI Architecture Audit | `UI_M0_PASS` | 本文件 |
| UI-M1 | Dependencies、LAF、theme bootstrap、resources | `PASS` | `UiThemeBootstrap`、`UiResourceManager` |
| UI-M2 | Design system、tokens、formatter、icon seam | `PASS` | `UiTokens`、`UiTableSupport`、formatter |
| UI-M3 | Formal Trading POC productization | `PASS` | Header + Order Book + Order Entry |
| UI-M4 | MainView shell／navigation convergence | `PASS` | Formal tab shell、duplicate guard |
| UI-M5 | Chart／table／order surface migration | `PASS` | bounded OHLC、tables、empty states |
| UI-M6 | ControlView player/debug separation | `PASS` | sandbox visibility gate |
| UI-M7 | Legacy tab progressive migration | `PASS` | legacy retained、Formal primary |
| UI-M8 | Async、EDT、listener、rebind hardening | `PASS` | EDT rebind、epoch、worker close race |
| UI-M9 | Desktop visual acceptance | `REVIEW` | native evidence unavailable；manual required |
| UI-M10 | Final cleanup、documentation、freeze | `PASS_ENGINEERING` | docs／audit／full regression |

### 10.1 建議的第一個 implementation slice

M1 完成後，M3 應優先針對既有 Formal Trading screen 做小型 POC：

- Header：market state + player account summary。
- Order Book：best bid/ask、spread、depth readability。
- Order Entry：buy/sell、market/limit、price/quantity、estimate、typed feedback。
- Chart：沿用 authoritative immutable candle projection，不在 Swing 重建 OHLC。

POC 的資料必須來自現有 query facade/gateway，不使用 mock data，不改 OrderBook 或 AccountLedger。

## 11. Async、EDT 與生命週期審計

### 11.1 目前已存在的節流／協調

- `MainView`：`ChartUpdateCoordinator(120)`、`UiUpdateCoordinator(25)`、bounded pending chart queue，以及 1 秒 `javax.swing.Timer`。
- `FormalTradingScreenPanel`：單一 daemon worker、`AtomicBoolean refreshQueued`、`AtomicLong bindingEpoch`。
- `TransactionHistoryPanel`：coalescing refresh timer。
- `QuickTradePanel`：executor 與 debounce timer。
- `PersonalStatsPanel`：executor + EDT snapshot apply。
- `OrderViewerCoordinator`：`SwingUpdateCoalescer` 與 fallback timer。

這些現有機制顯示專案已經處理部分 refresh storm 與 stale result 問題，但也代表 listener、executor、timer、chart model 在 rebind／dispose 時需要統一 audit。M8 才處理整體 hardening；M0 不新增第二個 timer、不改既有 coordinator。

### 11.2 必須保留的生命週期規則

- Swing component mutation 只能在 EDT。
- query、command 與 disk work 不阻塞 EDT。
- session generation／binding epoch 不一致的結果必須丟棄。
- Load 後所有正式 UI projection 都要 rebind，不能只更新 header。
- repeated load/rebind 不得累積 listener、worker、timer 或 chart model。

## 12. 測試與驗收現況

目前既有的 UI／adapter／lifecycle 測試涵蓋正式交易 facade、command gateway、Formal screen、formatter、WindowSizing、UiThemeManager、chart、QuickTrade concurrency、MainView lifecycle 與多個 view 行為。代表性測試包括：

- `FormalTradingQueryFacadeTest`
- `FormalTradingCommandGatewayTest`
- `FormalTradingScreenPanelTest`
- `FormalTradingUiFormatterTest`
- `WindowSizingTest`
- `UiThemeManagerTest`
- chart／renderer／dataset 相關測試
- `QuickTradePanelConcurrencyTest`
- MainView／rebind／generation guard 相關測試

最近 Phase 3A.1 既有驗證證據為：`580 tests / 0 failures / 0 errors / 2 skipped`，compile PASS，`git diff --check` PASS。這次 M0 只新增 Markdown 審計文件，未重跑整套 Maven；後續任何 Java UI implementation 都必須重新執行完整回歸。

M0 本身的驗收重點是：

- source、test、pom、resource scope 已掃描。
- 呼叫鏈、責任邊界與 direct coupling 已記錄。
- 不把未知資訊寫成既成事實。
- 不修改 frozen core 或既有 Phase 3A.1 code。
- 後續 phase 有明確 scope、風險與 rollback 方向。

## 13. Risk Assessment

### 13.1 P0／P1 審計結果

- **P0：0（目前靜態審計未發現）**。
- **P1：0（目前沒有足夠證據判定已造成 core correctness／persistence／ownership 破壞）**。

以下是需要在後續 phase 管理的 major risk，但不是 M0 已證實的 P1 defect：

1. `MainView` 直接 domain coupling 與大型 monolith 會讓 broad redesign 容易改到交易真相。
2. `OrderViewer`／`OrderBookView`／`TransactionHistoryViewer` 仍直接依賴 domain 或 model listener，需先加 projection／adapter。
3. Formal UI 與 legacy UI 同時存在，可能讓玩家看到重複或語意不一致的資料表面。
4. ControlView 混合玩家操作與 sandbox/debug controls，分類錯誤會造成資訊邊界洩漏或破壞開發工作流。
5. 主題、顏色、字體與 formatter 分散，容易導致台灣紅／綠語意與狀態色不一致。
6. 相對路徑 icon 與無 `src/main/resources` 使打包、工作目錄與 DPI 行為不穩定。
7. 多個 timer／executor／listener／chart model 的 rebind dispose 若處理不完整，可能產生 stale update 或 memory leak。
8. 目前無 native desktop screenshot 能力，無法在本環境宣稱視覺驗收 PASS。

### 13.2 P2／待處理審計殘留

M0 暫列 6 類 P2／待決策項：

1. native visual evidence／DPI／三種桌面尺寸尚未驗證。
2. icon/resource pipeline 尚未集中化。
3. theme token 與 design system 尚未集中化。
4. Formal／legacy surface 尚未完成產品用途收斂。
5. direct UI/domain coupling 已盤點，但尚未逐一 adapterize。
6. MigLayout 與 SVG library 尚未有 evidence-based dependency decision。

這些不是本 M0 的阻擋條件，但必須在後續 progress 文件中保留。

## 14. Open Questions / Unknowns

以下問題目前刻意保留，不能自行猜測：

- 最終 SVG icon library 是否必要、選哪一套、由誰維護 asset license。
- MigLayout 是否真的能改善目前 Formal／legacy panel 的 resize 與可讀性。
- 哪些 `ControlView`／legacy tabs 是正式 player-facing，哪些應只在 Sandbox/Debug 出現。
- 實際 native desktop 的 DPI、字型可用性、1280×720／1440×900／1920×1080 渲染結果。
- `src/main/resources` 是否要在 M1 建立，以及既有 `icons/` 實體檔案的來源與打包要求。
- legacy chart／Tape／OrderBook view 是否仍被開發流程或測試依賴，需使用情境 audit 後再決定 KEEP、ADAPT 或 LEGACY_ONLY。

## 15. Rollback 與相容策略

後續 modernization 必須維持：

- Formal Trading screen 可獨立保留，legacy MainView／ControlView 不因新 POC 失敗而刪除。
- 新 projection／adapter 若失敗，可回退到既有 screen；不可建立第二套 matching、accounting、price 或 candle truth。
- 主題／icon／layout 改動應以 feature slice 或可逆 bootstrap 控制，保留原本 LAF fallback 與 window sizing。
- 不用 `git reset`、`git clean`、`git checkout .`、`git restore` 清理現有使用者變更。
- 如果 UI 問題被證明是 P0 core correctness 或 P1 ownership／continuation／persistence contradiction，停止 UI phase，提出 `FOUNDATION_REOPEN_REQUIRED`，不可在 UI patch 中偷偷修改核心。

## 16. POC Decision

**M0 建議：通過進入後續 M1/M3 的受控 POC，但不自動開始。**

理由：

- 現有 Formal UI 已有 application adapter、generation guard 與 command boundary。
- 既有 layout 使用 JSplitPane／BorderLayout，沒有廣泛 null layout，具備漸進 productization 基礎。
- FlatLaf、JFreeChart 與 UI lifecycle helper 已存在，不需要先做大型 framework migration。
- 主要問題集中在 UI presentation、資源、樣式與 legacy coupling，而非已證實的 matching/accounting/persistence correctness defect。

後續 POC 的 Definition of Done 應包含：

- 既有 snapshot/gateway 資料正常顯示與操作。
- market／account／chart／order book／order entry 層級清楚。
- no mock data、no direct domain write、no private cognition leak。
- resize、EDT、generation guard、rebind 與 full regression 有證據。
- 若可用 Computer Use／native desktop，補實際 screenshot；否則明確標記 visual unavailable。

## 17. Implementation Result

本次 M0 實際修改只有文件：

- `docs/UI_MODERNIZATION_PLAN.md`
- `docs/implementation/ui-modernization-progress.md`

未修改：

- Java source
- test source
- `pom.xml`
- `src/main/resources`
- Core Foundation V1
- Persistence V1
- OrderBook／AccountLedger／UserAccount
- RNG／OrderSequenceAllocator
- Goal／Belief／Risk／actor runtime
- Phase 3A.1 既有 UI code 與 evidence placeholder

## 18. Remaining Legacy

M0 後仍明確保留的 legacy：

- `MainView` 仍是大型多責任 JFrame。
- `ControlView` 仍混合玩家、sandbox、debug、matching 與策略控制表面。
- `OrderViewer`、`OrderBookView`、`TransactionHistoryViewer` 仍直接接觸 domain/model listener。
- 部分 chart／Tape／renderer／formatting 邏輯仍分散。
- icon 仍有 relative filesystem path。
- Formal Trading 與 legacy tab 仍並存，尚未完成最終產品導航決策。

這些都是後續 migration scope，不代表 M0 失敗。

## 19. Final Architecture Decision at M0

### 19.1 保留的核心責任

```text
OrderBook       = 唯一撮合引擎
AccountLedger   = 唯一可寫帳務真相
Price           = 只能由實際成交改變
Runtime         = 唯一 session / generation owner
Formal UI       = 透過 query facade / command gateway
Legacy UI       = 相容保留，逐步 adapterize
Private state   = 不進正式 player-facing UI
```

### 19.2 M0 Gate

```text
UI-M0                 = UI_M0_PASS
UI-M1..UI-M10         = PENDING
Java implementation   = NOT_STARTED
Core Foundation       = FROZEN
Persistence           = FROZEN
Production Default    = BELIEF_OFF
Foundation Reopen     = NONE
Visual Acceptance     = NOT_EVALUATED / ENVIRONMENT_UNAVAILABLE
Phase 3B              = NOT_STARTED
```

### 19.3 Final decision

目前可安全進入下一個受控 UI implementation phase，但不能宣稱整體 Java Swing UI modernization 已完成，也不能宣稱 desktop visual acceptance 已通過。下一步應由產品／專案決定是否正式啟動 `UI-M1`，再依本文件與 progress matrix 執行。

## 20. UI-M1～UI-M10 Implementation Addendum

本節是使用者明確授權 `START UI-M1` 後的 authoritative implementation result，優先於
本文件前述 M0 時點的「尚未開始」敘述。

### 20.1 Gate

```text
UI-M1 = PASS
UI-M2 = PASS
UI-M3 = PASS
UI-M4 = PASS
UI-M5 = PASS
UI-M6 = PASS
UI-M7 = PASS
UI-M8 = PASS
UI-M9 = REVIEW / MANUAL_VISUAL_ACCEPTANCE_REQUIRED
UI-M10 = PASS_ENGINEERING
Engineering Acceptance = PASS
P0 = 0
P1 = 0
P2 = 1 active visual environment gap
Core Foundation = FROZEN
Persistence = FROZEN
Production Default = BELIEF_OFF
Phase 3B = NOT_STARTED
```

### 20.2 Implementation summary

M1 建立 `UiThemeBootstrap`、`UiResourceManager` 與共用 UI package；M2 建立 `UiTokens`、
`UiTableSupport` 與 formatter extension；M3～M5 productize Formal Trading 的 header、
OHLC／volume、order book、order entry、table、empty state 與 typed feedback；M4/M7 修正
正式 tab 的 primary／rollback coexistence；M6 保留 ControlView 的 explicit sandbox gate；
M8 將 rebind 固定在 EDT，並防護 worker close/rejection race。沒有改動 frozen core 或
遊戲語意。

Formal chart 路徑固定為：

```text
CandlePatternTracker.State
→ FormalTradingViewSnapshot.CandleView
→ bounded DefaultOHLCDataset / volume dataset
→ FormalTradingScreenPanel
```

UI 不建第二套 OHLC、OrderBook、帳務或價格真相。Formal command 仍只經
`FormalTradingCommandGateway`；save/load 仍只經既有 persistence boundary。

### 20.3 Evidence and limitations

M0 後 full-test baseline 為 `580 tests / 0 failures / 0 errors / 2 skipped`；本次 targeted
UI batch 為 `14 tests / 0 failures / 0 errors`。M1～M10 final gate 實際結果為：

```text
mvn -q test                  = 584 tests / 0 failures / 0 errors / 2 skipped
mvn -q -DskipTests compile   = PASS
git diff --check             = PASS
```

完整 static audits、修改檔案與 rollback 詳列於：

- `docs/architecture/UI_ARCHITECTURE_V1.md`
- `docs/ui/DESIGN_SYSTEM_V1.md`
- `docs/implementation/UI_MODERNIZATION_FINAL_REPORT.md`

Computer Use probe 沒有可控制 native Windows application surface（`apps=[]`），故 M9
不得宣稱 visual PASS；before／after screenshot、1280×720、1440×900、1920×1080 的實際
rendered acceptance 留為 `MANUAL_VISUAL_ACCEPTANCE_REQUIRED`。這是 P2，不是 Foundation
reopen 條件。完成 M10 後停止，不自動開始 Phase 3B。
