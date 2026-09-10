# 目前架構現況

## 1. 文件目的與證據範圍

本文件只描述目前程式已存在的結構與行為，不把 GDD 目標當成已完成功能。勘查範圍為：

- 入口：StockMainAction/src/main/java/StockMainAction/StockMarketSimulation.java
- 生產程式：StockMainAction/src/main/java/StockMainAction/
- 測試：StockMainAction/src/test/java/StockMainAction/
- 設定：StockMainAction/pom.xml、GameSettings、命令列參數與現有測試設定

目前 Git 基線為 ec79aeb「Refine automatic order placement and trading workflow」。本次分支只新增規格文件，不改變下列現況。

## 2. 啟動與主要呼叫鏈

目前啟動路徑是：

StockMarketSimulation.main
→ SwingUtilities.invokeLater
→ GameSettings.load
→ 建立 StockMarketModel(seed, Clock)
→ 建立 MainView 與 ControlView
→ 建立 StockMarketController
→ MainView.dockControlView
→ StockMarketController.startSimulation
→ StockMarketModel.startAutoPriceFluctuation
→ ScheduledExecutorService 定期呼叫 runSimulationTick

證據位置：

- StockMarketSimulation.java：25～66 行負責 LAF、設定、Model/View/Controller 建立與啟動。
- GameSettings.java：35～69 行讀寫遊戲設定；98～100 行指定使用者設定檔位置。
- StockMarketModel.java：818～839 行建立單執行緒排程器。
- StockMarketController.java：747～753 行開始模擬。

StockMarketModel 同時持有市場、撮合、所有 NPC、玩家、事件、交易歷史、分析器、設定與 UI 監聽器，因此目前是最大的協調與耦合中心。

## 3. 現有分層與責任

| 層 | 目前主要類別 | 已確認責任 |
|---|---|---|
| 啟動 | StockMarketSimulation | 建立 Swing 應用與三個主要 MVC 物件 |
| Model 協調 | StockMarketModel | 建立市場與角色、執行 tick、推進事件、請求撮合、計算分析、發送快照與通知 |
| Controller | StockMarketController | 綁定按鈕、玩家交易、風控、價格提醒、競賽更新、事件摘要與 UI callback |
| View | MainView、ControlView | 主圖表與資訊分頁、右側控制視窗、玩家交易與設定 |
| 市場核心 | Stock、Order、OrderBook、Transaction、TransactionJournal | 股票價格、委託、撮合、成交事件與有限交易歷史 |
| 帳務 | UserAccount、AccountLedger、AccountSnapshot、AccountMutationResult | 資金／持股、可用／凍結狀態、跨帳戶結算與稽核軌跡 |
| 角色策略 | MainForceStrategyWithOrderBook、MarketBehavior、RetailInvestorAI、NoiseTraderAI、InstitutionalTraderAI | 產生角色行動、下單、維持／撤換委託與風險限制 |
| 策略支援 | model/strategy、model/bot | OrderIntent、StrategyPipeline、風控、訊號、機器人市場快照與執行規劃 |
| 事件 | ScenarioEventEngine、MarketEventCatalog、MarketEventDefinition | 隨機／手動啟動事件、事件期間、分段效果與歷史 |
| 遊戲狀態 | GameSettings、GameMode、SimulationSpeed、CompetitionTracker | 模式、速度、seed、AI 設定、排行與回撤統計 |
| 日誌 | MarketLogger、AsyncMarketLogger、LogicAudit、LogViewerWindow | 市場、策略、審計與非同步日誌 |

## 4. 市場初始化與目前角色人口

StockMarketModel.initializeSimulation 的目前順序是：

1. 建立 OrderBook，撮合模式設為 TWSE_STRICT。
2. 建立單一 Stock，名稱為台積電，初始價格 10，初始數量參數為 1000。
3. 建立做市商。
4. 建立 MarketAnalyzer。
5. 建立單一 MainForceStrategyWithOrderBook。
6. 建立初始散戶清單。
7. 建立外資、投信、自營商 InstitutionalTraderAI。
8. 建立玩家 PersonalAI 與 PersonalTradeService。
9. 建立 NoiseTraderAI 清單。

主要預設值在 StockMarketModel.java：378～400 行：

- 散戶 15 名，單名初始現金 5,000,000。
- 個人戶初始現金 10,000,000。
- 做市商 5 名，單名初始現金 6,500,000、持股 50,000。
- 噪音交易者 8 名，單名初始現金 3,000,000、持股 30,000。
- 外資 2 名、投信 2 名、自營商 3 名，並分配預設持股。
- 交易歷史上限為 1,000 筆。

這些是目前模擬參數，不是 GDD 最終經濟數值。GDD 目標中的六名具名重要角色目前尚未以穩定 Identity 建模；現有名稱主要是 Personal、MainForce、做市商編號、NoiseTrader 編號、RetailInvestor 編號與法人類型加編號。

## 5. 一個 simulation tick 的實際流程

StockMarketModel.runSimulationTick 位於 856～947 行，目前可確認的順序如下：

1. 在 simulationLifecycleLock 下遞增 timeStep。
2. 更新 CandlePatternTracker，並推進 ScenarioEventEngine。
3. 逐一執行 MarketBehavior，讓做市商掛出雙邊流動性。
4. 逐一執行 NoiseTraderAI，依噪音、自適應品質與事件效果產生小額行動。
5. 逐一執行 InstitutionalTraderAI。
6. 執行散戶決策，包含既有 bot strategy／coordinator 流程。
7. 執行 MainForceStrategyWithOrderBook.makeDecision。
8. 在 orderBookLock 下呼叫 OrderBook.processOrders(stock)。
9. 更新 MarketAnalyzer、TechnicalIndicatorsCalculator 與市場監聽器。
10. 透過 validateMarketInventory 檢查市場總庫存。

這是「每個角色先提交或執行意圖，再集中撮合」的 tick 模型；它還不是 GDD 所描述的盤前、開盤、盤中、收盤、盤後交易日狀態機。

## 6. 訂單簿、價格與帳務現況

### 6.1 OrderBook

OrderBook.java 使用：

- buyLevels：以價格降序排列的 TreeMap。
- sellLevels：以價格升序排列的 TreeMap。
- 每個價格層級用 Deque 維持時間順序。
- ordersById：委託索引。
- engineLock：包住委託簿變更與帳務結算。
- publicationExecutor：成交提交後再非同步發布 callback。

一般限價委託會先依價格跳動單位調整價格，再由 UserAccount 凍結資金或持股，最後進入委託簿。OrderBook.processOrders 在 246～279 行使用價格優先與時間序號決定成交價，並以實際成交更新 Stock。

OrderBook 同時支援：

- 限價買賣。
- 市價買賣。
- FOK 立即成交或取消。
- 取消單。
- 市價最大滑價限制，預設 10%。
- 五檔、成交、依交易者類型查詢與快照。

### 6.2 價格不變量

OrderBook.applyBookFillLocked 在 599～605 行於成交後呼叫 Stock.setPrice；當 stock 參數為 null 時則走模型價格更新。主要事件定義的註解也說明事件只改變決策偏誤，不直接改價。

因此目前設計上「正式價格由成交形成」已有核心支撐；後續變更仍必須把所有直接 setPrice 呼叫列入回歸檢查，避免事件、AI 或 UI 旁路造價。

### 6.3 帳務

UserAccount 以 AccountLedger 作為底層帳簿。AccountLedger 以 cents 保存可用／凍結現金與可用／凍結持股，並提供跨帳戶原子結算、資產快照和最多 1,000 筆稽核軌跡。OrderBook 在撮合前要求資產凍結，成交時呼叫 UserAccount.settleTrade 或 settleTrades。

目前帳務核心較完整，但 AccountLedger 屬於 core/account 新邊界，角色與撮合仍透過 UserAccount 和 Trader 介面使用；日後導入新的 Portfolio 時需要 Adapter，不能讓兩套帳務來源同時變成真相。

## 7. NPC 與玩家現況

### 7.1 MainForceStrategyWithOrderBook

目前主力是單一類別、單一帳戶，內部有待機、吸籌、拉抬、出貨、洗盤 Phase，並會依 SMA、RSI、波動、趨勢、Tape、五檔牆面與事件效果決策。UI 目前能顯示或手動切換主力 Phase。

這與 GDD 的 Goal／Strategy／Belief 分離尚有差距：Phase 同時承擔了狀態、企劃語意和行動導向，且「主力」仍是系統類型而非持續命名的角色 Identity。

### 7.2 RetailInvestorAI 與 model/bot

RetailInvestorAI 以 traderID、隨機 profile、風險因子、市價偏好、FOK 偏好、停損／止盈、成本與連敗冷卻等欄位形成散戶差異。model/bot 另外提供 BotPersonality、BotSignalEngine、AdaptiveBotStrategy、RegimeAwareBotStrategy、EliteBotCoordinator、BotRiskManager 與 SmartOrderPlanner。

目前已有「訊號 → 風控 → 下單規劃」的可重用片段，但還沒有 GDD 要求的角色 Belief、可研究的 Memory、Relationship 或對玩家注意力模型。

### 7.3 Noise、Market Maker、Institution

- MarketBehavior 主要負責雙邊報價與流動性。
- NoiseTraderAI 以小額、較隨機、可自適應的主動交易增加成交與波動，並維護訂單。
- InstitutionalTraderAI 以外資、投信、自營商 Type 及趨勢／均值／型態／事件加權產生方向性行動。

它們能影響彼此的共同市場結果，但目前不是共享一個可查詢的 Agent domain model，且重要角色與背景角色的邊界尚未落地。

### 7.4 玩家

PersonalAI 繼承 RetailInvestorAI；PersonalTradeService 與 PersonalTradeCoordinator 提供玩家交易協調，StockMarketController 綁定主畫面按鈕、快捷交易、風控單、價格提醒與成交回傳。

目前玩家可以透過真實 OrderBook 下單，並取得自己的現金、持股、平均成本、損益、委託與成交資訊；但玩家假設、研究筆記、影響力、注意力和 NPC 對玩家的信念尚未成為正式持久領域資料。

## 8. 事件、競賽與遊戲模式現況

### 8.1 事件

ScenarioEventEngine.java：

- 以 seed 建立隨機事件目錄。
- 支援自動抽選、手動 request、cancel、持續 tick 與事件歷史。
- MarketEventDefinition 以角色 Role、方向、活躍度、量能倍率、主動成交傾向和價差倍率描述效果。
- 目前事件效果透過 StockMarketModel.getEventEffect 供角色讀取。

MarketEventCatalog 目前有 24 個虛構場景，其中包含財報、展望、股利、訂單、供應鏈、利率、外資、指數、流動性、拉高出貨、洗盤吸籌、突破失敗誘多等定義。這些內容可作為遷移輸入，但 GDD 要求把 Pump／Shakeout／Bull Trap 等重新降為互動結果，不應直接視為保證結果事件。

事件目前是「一個作用中的 Frame 對各角色給效果」，尚未真正拆成 World Event、News、Source、Propagation、Actor Interpretation。

### 8.2 競賽

CompetitionTracker 每次以 TraderSnapshot 計算資產、獲利率、最大回撤與 score，並排序產生 CompetitionStanding。StockMarketController 會更新 GameDashboardPanel 和主畫面遊戲標頭。

因此目前產品表層仍把「排行／競賽」當成主要進度表現；GDD 目標是把競賽降為 Career 統計，將「研究角色、判讀市場、影響力和生涯歷史」放到核心。

### 8.3 模式與設定

GameMode 目前有 BEGINNER、PRO、SANDBOX；只有 SANDBOX 回報 sandboxToolsEnabled。GameSettings 會保存 seed、mode、speed、AI API 開關和 elite bot 數量到使用者 home 下的 .stock-main-action/game.properties。

這個模式旗標可作為未來 Career/Sandbox 的入口，但目前尚不是完整的資料權限邊界。

## 9. 歷史與持久化現況

- TransactionJournal 在記憶體中保存有限成交歷史。
- MarketLogger、AsyncMarketLogger、LogicAudit 會保存執行與審計日誌，但日誌不是可載入的 Career 世界狀態。
- GameSettings.save 只保存啟動與模擬設定。
- 目前未找到可保存／載入玩家持倉、NPC 狀態、事件生命週期、新聞、角色關係、研究紀錄、跨日日期或市場完整歷史的 Career save model。

因此 GDD 的持續世界、Day 300 差異、跨日 NPC 記憶與盤後研究目前都是主要 Gap。

## 10. Swing UI 現況

### 10.1 MainView

MainView 是 JFrame，預設尺寸 1600×900、最小尺寸 1100×700。主要大分頁目前包含：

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

市場圖表分頁內部由多層 JSplitPane 組合：

- 圖表與市場資訊左右分割，resizeWeight 約 0.7。
- 圖表與下方標籤垂直分割，resizeWeight 約 0.8。
- 訂單簿與市場資訊垂直分割，resizeWeight 約 0.7。
- 市場資訊內含市場訊息、內外盤分析、逐筆 Tape。

MainView.java：544～599 行負責初始化大分頁與視窗；1527～1705 行負責市場圖表、OrderBook、資訊分頁與分割配置；726～750 行把 ControlView 側欄 dock 到右側，側欄最小寬 360、偏好寬 430。

### 10.2 ControlView

ControlView 是獨立 JFrame，預設尺寸 700×750、最小尺寸 620×650，使用左側 JTabbedPane。主要分頁有遊戲進度、交易操作、快捷交易、風控、價格提醒、個人統計、撮合引擎與主力狀態。

ControlView.java：65～95 行建立根面板與分頁；436～440 行提供 Sandbox 工具顯示開關；458～464 行以 SwingUtilities.invokeLater 更新玩家資訊。

### 10.3 更新與執行緒

StockMarketModel.notifyListenersOfUpdates 會計算價格、SMA、波動、RSI、WAP、MACD、布林帶與 KDJ，再將 listener callback 排到 EDT。MainView 另有 ChartUpdateCoordinator、UiUpdateCoordinator 與每秒一次的市場摘要 Timer。

UI 變更必須保留 EDT 邊界、更新節流、最小尺寸、SplitPane 可調整性與長時間資料上限。

## 11. 測試覆蓋現況

目前測試已涵蓋：

- AccountLedger、OrderBook accounting、validation、stress、partial fill、FOK、market order 與交易識別。
- StockMarketModel 併發與長時間市場／事件 soak。
- MainForce、Institutional、Retail、Noise、Bot strategy 與策略管線。
- ScenarioEventEngine、CompetitionTracker、GameSettings、RiskOrderManager。
- K 線、技術指標、Tape、內外盤、圖表節流與 Swing 元件。

測試仍以現有 class 和 tick 行為為主，尚未覆蓋 GDD 要求的 persistent Identity、Goal、Belief、Memory、Relationship、PlayerHypothesis、Attention、Career save/load、盤前／盤後狀態和 Career/Sandbox 資訊隔離。

## 12. 目前主要技術債與耦合

1. StockMarketModel 同時承擔世界、角色協調、事件、分析、歷史與 UI 通知。
2. UserAccount/AccountLedger、Trader snapshot 與新 Portfolio 概念尚未統一成單一領域真相。
3. MainForce Phase、Retail profile、Bot strategy、Event effect 對角色意圖的表達層級不一致。
4. 重要 NPC 身分、記憶、信念、關係、對玩家注意力沒有持久化結構。
5. 事件直接把角色效果提供給策略，尚未經過 News 與 Actor Interpretation。
6. CompetitionTracker 依 trader id 維護峰值，仍是單次模擬排行導向。
7. UI 以圖表、指標、設定和排行組織資訊，尚未以 Actors、Intelligence、Hypotheses 為主流程。
8. 設定檔保存的是遊戲參數，不是可恢復的持續市場世界。

詳細差距與每一項的相容策略見 docs/architecture/gaps.md；目標邊界見 target-architecture.md。
