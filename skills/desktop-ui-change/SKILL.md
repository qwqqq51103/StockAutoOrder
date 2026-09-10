# Desktop UI Change Skill

## 用途

當需求涉及 Java Swing MainView、ControlView、主 workspace、分割窗格、圖表、OrderBook、Tape、角色情報、玩家交易面板、Career/Sandbox UI 或資訊架構時使用。

## 必讀資料

1. docs/gdd/08-desktop-ui-ux-information-architecture.md。
2. docs/ui/UI-SPEC.md。
3. MainView、ControlView、MainViewLayoutBuilder、MainViewPanelFactory、StockMarketController 與受影響 component。
4. 相關 Swing UI 測試與 WindowSizing、UiUpdateCoordinator、ChartUpdateCoordinator。

## 執行流程

### 1. 先確認現況

不能猜測 runtime layout。先記錄：

- JFrame、JPanel、JTabbedPane、JSplitPane、dock 和 scroll hierarchy。
- 預設／最小尺寸、resizeWeight、固定寬高與可收合區域。
- 資料來源、listener callback、Timer、EDT 和節流。
- Career-only、Sandbox-only 與共享面板。

### 2. 依資訊優先級設計

Career 盤中 P0：

- 價格／K 線、五檔、Tape。
- 玩家資產、持倉、委託、風險。
- 重要角色活動摘要與事實型 Market Intelligence。

P1：

- News、Actor research、Orders、Risk、PlayerHypothesis、Events。

P2：

- History、Research、Career statistics、角色時間線。

P3：

- Sandbox true Goal、Strategy、Portfolio、Belief、Memory、Relationship 與事件控制。

主流程應是 Market → Intelligence → Actor → Hypothesis → Order，不是 Indicator → Buy/Sell。

### 3. 實作限制

- UI 不直接操作撮合、帳務或 AI 私有狀態。
- Career 不得以 tooltip、表格、log、debug string 或錯誤 fallback 洩漏真值。
- 高頻資料必須在 EDT 以節流／批次更新；不得讓重繪阻塞市場撮合。
- 保留 SplitPane 可調整性、最小尺寸、資訊密度、空值／過期狀態。
- 顏色不能是唯一語意；方向、可信度、嚴重度和錯誤要有文字／符號。
- 避免為每筆 tick 建立 popup；重要事件要有可追溯 history。

### 4. 驗證

- 以實際 UI hierarchy 檢查 1920×1080 與最小支援尺寸。
- 測試 ViewModel／formatter／節流／更新 coordinator。
- 檢查 Career/Sandbox projection 的欄位與權限。
- 手動檢查 Swing EDT、縮放、分割窗格、滾動與長時間資料上限。

## 交付格式

回報需列出：

- 受影響的畫面與實際元件 hierarchy。
- P0/P1/P2/P3 調整。
- 資料來源、更新頻率與 thread boundary。
- Career/Sandbox 可見性。
- 尺寸、可用性、測試與手動檢查結果。
