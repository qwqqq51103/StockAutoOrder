# 桌面 UI／UX 規格

## 1. 文件定位

本文件先記錄目前 Swing UI 的可驗證結構，再提出以 GDD 第八章為基礎的目標資訊架構。目標 UI 尚未實作；不能把下列目標區塊當成現有功能。

產品形態：高資訊密度的桌面交易終端，加上策略模擬與角色研究。不是手機卡片介面，也不是把所有資料藏在多層彈窗裡。

## 2. 現況 UI

### 2.1 啟動與視窗

StockMarketSimulation 在 EDT 建立 MainView、ControlView，交由 StockMarketController 綁定。MainView 是主 JFrame；ControlView 原本為獨立 JFrame，之後透過 MainView.dockControlView 取出 rootPanel 並停靠到右側。

| 元件 | 目前設定 | 證據 |
|---|---|---|
| MainView | 預設 1600×900，最小 1100×700 | MainView.initializeUI，544～549 行 |
| ControlView | 預設 700×750，最小 620×650 | ControlView 建構／初始化，60～63 行 |
| 右側 dock | 最小寬 360，偏好寬 430 | MainView.dockControlView，726～743 行 |
| 主右側分割 | HORIZONTAL_SPLIT，resizeWeight 0.74 | MainView.dockControlView，738～742 行 |
| UI thread | 建構與更新使用 EDT；模型 listener callback 透過 runOnEdt | StockMarketModel.notifyListenersOfUpdates，953～1016 行 |

### 2.2 MainView 大分頁

目前 MainView.initializeUI 在 554～599 行註冊：

- 市場圖表
- 損益表
- 技術指標
- 散戶資訊
- 散戶策略
- 主力策略
- 市場事件
- 參數設定
- 市場參與者
- 噪音詳細／統計

這套結構能提供很多資料，但優先級仍偏向舊的股票分析、參數調整和競賽輔助，尚未以「誰正在做什麼」作為第一視線。

### 2.3 市場圖表分頁

MainView.createMainPanel 位於 1527～1705 行，目前組成：

| 區域 | 目前內容 |
|---|---|
| 左側主要區 | K 線／成交量組合圖、OHLC overlay、K 線快捷控制、信號指示器 |
| 左下 | 圖表標籤、游標數值與狀態列 |
| 右側上 | OrderBookView，包含五檔與委託資訊 |
| 右側下 | 市場訊息、內外盤分析、逐筆 Tape |
| 大分頁外 | 散戶、主力、法人、做市、噪音、事件、設定、損益等資料 |

圖表與情報區使用多層 JSplitPane：

- chartLabelSplitPane：垂直分割，resizeWeight 0.8。
- infoSplitPane：OrderBook 與 infoTabs 垂直分割，resizeWeight 0.7。
- mainSplitPane：圖表區與 infoSplitPane 水平分割，resizeWeight 0.7。

### 2.4 ControlView 分頁

ControlView.java：75～95 行使用左側 JTabbedPane，現有分頁：

- 遊戲進度：GameDashboardPanel。
- 交易操作：限價買入／賣出、市價買入／賣出、取消訂單、查看訂單、成交記錄。
- 快捷交易：QuickTradePanel。
- 風控：RiskControlPanel。
- 價格提醒：PriceAlertPanel。
- 個人統計：PersonalStatsPanel。
- 撮合引擎：MatchingEnginePanel。
- 主力狀態：主力 Phase 只讀資訊加手動干預控制。

ControlView.java：92 行初始化時關閉 Sandbox 工具；436～440 行提供 setSandboxToolsVisible。這是隔離入口，但目前整個資料模型和部分面板還沒有完整的 Career/Sandbox projection 分割。

### 2.5 更新節奏與資料上限

- MainView 使用 ChartUpdateCoordinator，初始延遲約 120 ms。
- MainView 使用 UiUpdateCoordinator，初始化參數約 25 ms。
- 市場摘要 Timer 每 1 秒刷新。
- 圖表／成交／資訊區都有 pending queue 與保留上限，避免長時間執行無限增長。
- StockMarketController.onPriceChanged 會更新圖表、價格、快捷交易、個人統計、競賽、風控與事件摘要。

任何新情報面板都要指定：資料來源、更新頻率、是否允許合併、最大歷史、空值／過期顯示與 Career/Sandbox 權限。

## 3. 目標桌面資訊架構

### 3.1 三個視覺核心

正式 Career 盤中主畫面應同時看見：

1. Market：價格、K 線、成交量、OrderBook、Tape、流動性和交易階段。
2. Actors：重要具名角色、活動、疑似方向、證據強度、研究入口。
3. Player：現金、持倉、成本、風險、工作中委託、成交和玩家痕跡。

建議的視線分配：

    ┌──────────────────────────────────────────────────────────────────────┐
    │ Day / phase / time / price / change / volume / attention / alerts     │
    ├───────────────────────────────┬───────────────────┬──────────────────┤
    │ Market                        │ Actors / Intel    │ Player           │
    │ K-line + volume               │ facts + severity  │ portfolio        │
    │ OrderBook                     │ named actors      │ order entry      │
    │ Tape                          │ hypothesis entry  │ orders + risk    │
    ├───────────────────────────────┴───────────────────┴──────────────────┤
    │ News / My Hypotheses / Positions / Orders / History / Research dock   │
    └──────────────────────────────────────────────────────────────────────┘

這是資訊架構示意，不是要求本階段直接重做 MainView。

### 3.2 Top bar

P0 常駐：

- 生涯日／日期。
- 交易階段：盤前、開盤、盤中、收盤、盤後。
- 市場時間、速度、暫停。
- 最新成交價、漲跌、成交量、成交速度。
- 玩家資產／注意力／風險警示的摘要。

禁止在 Career top bar 顯示：

- NPC 真實 Goal、真實 Portfolio、事件真值或 Debug 旗標。

### 3.3 Market workspace

預設顯示：

- K 線、成交量、VWAP 和可選的少量基本指標。
- 五檔委託簿與深度。
- 逐筆 Tape，包含主動方、價格、數量、速度與滑價。
- 盤中流動性、價差、失衡和大額活動等事實。

行為規則：

- 大單可以被強調，但不可直接標記為假單、主力、出貨或必漲。
- 指標是觀察工具，不能在畫面上直接轉成買賣建議。
- OrderBook、Tape 在盤中應保持一鍵可見，不能每次研究角色都離開主市場。

### 3.4 Actors／Market Intelligence workspace

角色摘要卡或表格可顯示：

- 公開名稱、角色類型或「疑似」名稱。
- 最近活動時間、活動量、疑似方向、信心區間。
- 可追溯 evidence：大單、撤單、分層、吸收、主動成交、反應延遲。
- 玩家自己已確認的研究筆記與假設。

不可顯示：

- 角色真實庫存、平均成本、目標價、完整 Goal、完整 Strategy、Belief 文字、Memory 和未送出 Order。

情報分級：

- Normal：市場日常事實。
- Notable：偏離近期基準的活動。
- Important：可能改變玩家觀察優先順序的聚合證據。

三種分級都不等於交易建議。

### 3.5 Player workspace

常駐：

- 可用現金、凍結現金、可用持股、凍結持股。
- 平均成本、未實現／已實現損益、mark-to-market 和 liquidation value。
- 集中風險、最大單筆風險、工作中委託與部分成交。
- 限價／市價／分批／取消及未來可加入的執行工具。
- 玩家目前被市場注意的證據，而不是一個無法解釋的威力值。

下單確認要揭示：

- 預估消耗的深度、預估滑價、可成交數量與風險。
- 這是玩家執行選擇，不是 NPC 控制或保證獲利。

### 3.6 Bottom dock

建議 P1/P2 分頁：

- Market
- Actors
- News
- My Hypotheses
- Positions
- Orders
- History
- Research

分頁順序可依交易階段調整，但不可用 popup 取代所有常駐資料。

## 4. 交易日階段的畫面重點

| 階段 | P0 | P1 |
|---|---|---|
| 盤前 | 昨收、持倉／現金、新聞、昨日角色痕跡、未完成假設 | 研究歷史、設定觀察清單、隔夜風險 |
| 開盤 | 開盤價、深度、Tape、突發新聞、角色活動 | 假設驗證、流動性變化、快速風險處置 |
| 盤中 | Market、Actors、Player、委託與成交 | 角色研究、情報證據、執行計畫 |
| 收盤 | 停止一般交易、未成交 DAY 單、結算提示 | 隔夜持倉與風險確認 |
| 盤後 | 損益、回撤、成交與角色反應時間線 | 更新假設、研究筆記、隔日準備 |

## 5. Career／Sandbox 分離

### Career

- 只使用公開市場、聚合市場結構和經玩家研究取得的角色情報。
- 所有角色意圖都以疑似、信心、證據和過期狀態表達。
- 不能有完整 NPC inspector、手動指定事件結果、手動切 Phase 或真實 Belief memory。

### Sandbox

- 可以查看 true Goal、Strategy、Portfolio、Belief、Memory、Relationship。
- 可以固定 seed、暫停 tick、手動觸發事件、檢查每次 OrderIntent 和撮合。
- 所有輸出要明確標示 Debug/真值；不可保存回 Career world 或變成正式玩家能力。

## 6. 可用性與視覺規則

- 支援 1920×1080 主要桌面尺寸；最小視窗仍須保證 P0 可操作。
- SplitPane 必須可調整；不能靠固定絕對座標讓主資訊在縮放時消失。
- 高頻資料使用節流、批次更新和明確歷史上限。
- 重要資訊用語意色，避免只靠紅綠色；方向、嚴重度、可信度和錯誤狀態要有文字／符號輔助。
- 避免彈窗疲勞；下單錯誤、部分成交、風險與事件可在主 workspace 或 dock 留下可追溯訊息。
- 字體、密度和數字格式要適合長時間觀察；不要用大卡片把五檔與 Tape 壓成不可用的小區塊。
- 空資料、過期資料、低信心、未知角色和事件未傳播要明確顯示，不以 0 或空白假裝確定。

## 7. UI 驗收清單

- 玩家不離開主 workspace 就能看到價格、五檔、Tape、自己的部位和重要角色摘要。
- 從 Market → Intelligence → Actor → Hypothesis → Order 的主流程可以在一到兩次點擊內完成下一步。
- Career 任何表格／tooltip／log 都沒有 NPC 真值。
- Sandbox 的真值與手動工具有清楚模式標籤，且不會進入 Career save。
- P0 在 1920×1080 與最小支援尺寸仍可讀寫。
- 高頻 tick 下 EDT 不被大批重繪阻塞；資料過期與節流行為有測試。
- 盤前、盤中、盤後的資訊優先順序不同且可被玩家理解。
