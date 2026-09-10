# 分階段遷移計畫

## 1. 遷移原則

這是一個仍可執行的 Java Swing 專案，不能以大爆炸重寫取代現有市場。遷移要保持可啟動、可撮合、可測試，每一階段都以一個完整但小的垂直切片結束。

共同規則：

- OrderBook 是唯一正式撮合核心。
- UserAccount/AccountLedger 是資金與持股的單一可寫來源。
- Stock 價格由成交形成，事件和 NPC 不可旁路 setPrice。
- 新 domain object 先透過 adapter、facade、snapshot 或 projection 接入。
- Career 與 Sandbox 的資料權限在第一個可見功能出現前就要定義。
- 先保留舊 AI 和舊 UI 的啟動路徑，逐步把輸出改成新的模型。
- 每階段都要有固定 seed、測試與明確 Definition of Done。

## 2. 路線總覽

| 階段 | 主題 | 主要產出 | 依賴 |
|---|---|---|---|
| 0 | 基線與文件 | 現況、目標、領域、UI、Gap、測試基線 | 已完成本階段文件初始化 |
| 1 | 持續命名角色 | 六名重要角色 Identity 與穩定歷史 | 0 |
| 2 | Goal／Strategy 分離 | Goal、GoalState、OrderIntent 邊界 | 1 |
| 3 | Belief | 角色有限信念與信心更新 | 2 |
| 4 | Memory／Relationship | 角色跨互動記憶與關係權重 | 3 |
| 5 | 玩家觀察與注意力 | 玩家痕跡、NPC 對玩家的 Belief、Attention | 3、4 |
| 6 | Market Intelligence | 事實型市場情報與角色研究 | 1、5 |
| 7 | Event／News 重詮釋 | 世界事件、新聞傳播與角色解讀 | 3、6 |
| 8 | Career 與跨日世界 | 存檔、生涯、交易日、世界演化 | 4、7 |
| 9 | UI 資訊架構 | Market／Actors／Player 主流程與 projections | 5、6、8 |
| 10 | 移除舊競賽中心 | 競賽降為統計，淘汰舊 Master phase 依賴 | 8、9 |

## 3. Phase 0：基線、測試與架構捕捉

### 目標

把「目前能做什麼」與「GDD 想做什麼」分開，讓後續工程不會把 Gap 誤當 bug 直接修改。

### 目前類別／檔案

- StockMarketSimulation、StockMarketModel、StockMarketController。
- OrderBook、Order、Stock、UserAccount、AccountLedger、TransactionJournal。
- MainForceStrategyWithOrderBook、MarketBehavior、RetailInvestorAI、NoiseTraderAI、InstitutionalTraderAI。
- ScenarioEventEngine、CompetitionTracker、GameSettings、GameMode。
- MainView、ControlView、GameDashboardPanel、OrderBookView。

### 新概念

- current-state、target-architecture、domain-model、migration-plan、UI-SPEC、gaps。
- 四個執行 Skills 與本 AGENTS.md 規範。

### 遷移方式

- 匯入 doc/ 八章到 docs/gdd/，原始文件保留。
- 使用固定 seed 及現有測試建立行為基線。
- 不修改 Java production code。

### 相容性

- 程式啟動、既有 UI、舊 AI、撮合與測試不變。

### 測試／驗收

- 文件路徑齊全。
- git diff --check 通過。
- 若執行 mvn -q test，記錄結果；若本階段不執行，需在回報標示。

### Definition of Done

- 任何後續任務都能指出適用 GDD、現況 class、Gap 和回歸檢查。

## 4. Phase 1：持續命名的重要角色

### 目標

讓林國雄、Black Shark Capital、永盛投資、Alpha Trading、Kevin、老王在多個 tick 與多個交易日中維持可辨識的身份與歷史。

### 目前類別／檔案

- Trader、StockMarketModel 的角色清單與初始化。
- MainForceStrategyWithOrderBook、InstitutionalTraderAI、RetailInvestorAI、MarketBehavior、NoiseTraderAI。
- StockMarketModel.getTraderSnapshots。

### 新概念

- MarketAgent、AgentIdentity、角色目錄、重要／背景角色分類。

### 遷移方式

- 建立 NamedAgentAdapter 或等價 facade，把既有 Trader 包成具名角色。
- 舊 traderType 保留作 legacy type；所有歷史新寫入 stable agent id。
- 先只對六名重要角色提供完整 Identity；背景 AI 使用 generated/background id。

### 相容性

- 舊 AI 仍實作 Trader。
- OrderBook 仍只處理 Trader/Order，不依賴新角色描述。
- 舊 UI 可繼續顯示角色類型；新研究 UI 顯示公開 Identity。

### 測試／驗收

- 同一 seed 建立兩次，六名角色 ID、名稱與初始化順序一致。
- 跨 tick 和成交後角色 history 能以同一 ID 聚合。
- 背景角色升格時不會複製成兩個帳戶或移失持倉。

### Definition of Done

- 玩家可以在歷史裡分辨「哪一名具名角色」留下痕跡，但看不到其私有真值。

## 5. Phase 2：Goal、Strategy、OrderIntent 分離

### 目標

把目前主力 Phase、散戶 profile、法人 score 與實際下單路徑分成「結果目標、執行策略、一次委託意圖」。

### 目前類別／檔案

- MainForceStrategyWithOrderBook.makeDecision 與 Phase。
- RetailInvestorAI.makeDecision、model/bot/AdaptiveBotStrategy。
- model/strategy/OrderIntent、IntentExecutor、StrategyPipeline、OrderAgeTracker。

### 新概念

- AgentGoal、GoalState、ExecutionStrategy、OrderIntent。

### 遷移方式

- 先將既有 Phase/profile 映射成 legacy goal／strategy，不立即刪除。
- 執行策略只產生 OrderIntent；Risk gateway 將其轉成既有 Order。
- 既有直接下單方法先包在 LegacyExecutionStrategy。

### 相容性

- OrderBook、帳務與 UI 下單結果不變。
- MainForce 手動 Phase 只在 Sandbox/Debug 作為測試控制，不成為 Career 玩家情報。

### 測試／驗收

- 相同輸入下，Intent 產生、風控拒絕、Order submit、成交結果可分別測試。
- Goal 狀態不會因單一未成交 Order 直接錯誤標記完成。
- 取消、部分成交、過期後 Strategy 能處理剩餘意圖。

### Definition of Done

- 日誌能分辨 Goal、Strategy、Intent、Order 四層，且任何一層都不能直接改價或繞過帳務。

## 6. Phase 3：Belief 與有限信念

### 目標

讓重要角色依自己的觀察、新聞、記憶和個性形成可能錯誤的信念，而不是讀取全局答案。

### 目前類別／檔案

- MarketSnapshot、BotSignalEngine、AdaptiveBotStrategy。
- ScenarioEventEngine.getEventEffect。
- MarketAnalyzer、OrderBook snapshot、TradeExecuted。

### 新概念

- Belief、BeliefConfidence、ActorObservation、EvidenceRef。

### 遷移方式

- 先把現有分數與 event bias 轉成一種可解釋的 belief evidence，不宣稱為真值。
- 為每名重要角色生成權限裁切的 MarketObservation。
- 以規則式更新器先驗證信心增減，再考慮更複雜模型。

### 相容性

- 舊策略仍可使用原本的數值訊號；新 Belief 先作旁路記錄與可選輸入。
- 不把 Belief 內容送到 Career UI 的角色摘要。

### 測試／驗收

- 角色看不到另一角色未送出的 Order、Portfolio 或未公開 Event。
- 同一公開資訊對不同 Personality 能產生不同 confidence/action。
- 反證出現時 confidence 下降；沒有新證據時可衰減或過期。

### Definition of Done

- 至少一個重要角色會因證據改變判斷，也能保留錯誤判斷結果。

## 7. Phase 4：Memory 與 Relationship

### 目標

使角色記得過去互動與失敗，並以行為權重表達模仿、防備、競爭或信任。

### 目前類別／檔案

- RetailInvestorAI 的成本、連敗冷卻與 peak 欄位。
- AdaptiveBotStrategy 的 arm history、cooldown、peak equity。
- TransactionJournal、MarketLogger。

### 新概念

- Memory、MemoryRetention、Relationship、RelationshipUpdate。

### 遷移方式

- 將局部 cooldown／peak 等欄位保留為策略內部狀態，同時把可研究的結果寫入 Memory。
- 只對可觀察互動建立 Relationship event，不讓角色存取對方全局內心。
- Memory 依 salience、重複證據與時間衰減。

### 相容性

- 不改變帳務和撮合。
- 舊交易歷史仍可讀；新 Memory 使用 transaction id／event id 引用而非複製結算真相。

### 測試／驗收

- 角色能因過去被某種行為誤導而改變日後反應。
- 記憶過期不會刪除已發生的歷史。
- Relationship 不直接強制對方下單或決定價格。

### Definition of Done

- 角色研究時間線能顯示可觀察互動和後果，不會把內心解釋冒充成公開事實。

## 8. Phase 5：玩家觀察、痕跡與注意力

### 目標

讓玩家成為市場的一部分：可透過執行方式管理自己的痕跡，也會被 NPC 逐步觀察和推測。

### 目前類別／檔案

- PersonalAI、PersonalTradeService、PersonalTradeCoordinator。
- OrderBook 的玩家 Order、TradeExecuted。
- StockMarketController 的玩家交易與 UI 更新。

### 新概念

- MarketInfluence、MarketAttention、PlayerHypothesis、PlayerObservation。

### 遷移方式

- 從實際玩家 Order/Trade 建立聚合痕跡，不讀玩家 UI 私有輸入。
- 先加入玩家手動 Hypothesis repository；系統只保存與反饋證據，不自動判對。
- 由每個 NPC 以自己的 observation 建立 PLAYER_* belief。

### 相容性

- 玩家原本限價／市價／快捷交易流程不變。
- 影響力先作旁路統計，不直接改變價格或給玩家能力。

### 測試／驗收

- 玩家大單確實影響 depth consumed、slippage 或 attention 指標。
- 拆單、被動掛單和市價單留下不同可觀察痕跡。
- NPC 只取得聚合市場痕跡，不能讀取玩家未提交計畫。

### Definition of Done

- 玩家可寫「某角色可能在吸籌」並以成交／深度／歷史作證據；另一 NPC 可建立不同解釋。

## 9. Phase 6：Market Intelligence

### 目標

將散落在指標、Tape、OrderBook 查詢和 MainView 的線索整理為事實型市場情報。

### 目前類別／檔案

- MarketAnalyzer、TechnicalIndicatorsCalculator。
- OrderBookSnapshot、OrderBookView、TradeTapeMetrics、InOutTradeWindow。
- MainView 的大單、失衡、訊號與噪音統計。

### 新概念

- MarketIntelligenceSignal、EvidenceBundle、ActorActivitySummary、severity。

### 遷移方式

- 先用 immutable signal 封裝已有計算結果。
- 將每個 signal 綁定時間窗與 evidence id。
- 建立 Career projection 與 Sandbox projection 兩條輸出。

### 相容性

- 既有指標畫面保留。
- 新 Intelligence 不顯示買賣建議或真實角色意圖。

### 測試／驗收

- signal 能由公開資料重建。
- signal 過期、降級、來源不足時能標記不確定，而非補出答案。
- 角色 identification 從未知到疑似再到高信心有可追溯證據。

### Definition of Done

- 玩家能以情報面板開始研究角色，不必先進 Debug。

## 10. Phase 7：Event／News 重詮釋

### 目標

把現有事件效果轉為世界事件、新聞傳播與角色個別解讀，消除固定結果依賴。

### 目前類別／檔案

- ScenarioEventEngine、MarketEventCatalog、MarketEventDefinition。
- StockMarketModel.advanceMarketEventState、getEventEffect。
- Controller 的 maybeTriggerScenarioEvent 與市場事件設定面板。

### 新概念

- MarketEvent、NewsItem、EventLifecycle、SourceReliability、ActorInterpretation。

### 遷移方式

- EventCompatibilityAdapter 先把 Frame/Effect 映射成世界事件與暫時角色效果。
- 新增新聞來源、送達時間、公開範圍、可信度與狀態。
- 將拉高出貨、洗盤吸籌、突破失敗等從 event outcome 改為可由市場互動標記的 StoryTag。

### 相容性

- 保留現有 24 個定義作測試資料或 legacy scenario。
- 不改變 OrderBook 價格形成流程。
- Sandbox 可以手動觸發事件；Career 只能按世界規則觸發或收到新聞。

### 測試／驗收

- Event 不直接呼叫 Stock.setPrice。
- 同一 Event 對不同角色可因 Personality、Portfolio、Expectation 和 News arrival 不同而產生不同意圖。
- News 可以延遲、失真、被忽略或被證偽。

### Definition of Done

- 事件測試驗證的是條件、傳播與反應差異，不是固定漲跌。

## 11. Phase 8：Career 與持續世界

### 目標

將 tick 模擬提升為可保存 20～30 日的交易日與生涯。

### 目前類別／檔案

- StockMarketModel.timeStep、SimulationSpeed。
- GameSettings.save/load。
- TransactionJournal、MarketLogger、CompetitionTracker。

### 新概念

- CareerState、TradingDayState、SaveMetadata、CareerRepository、WorldHistory。

### 遷移方式

- 先定義版本化 domain snapshot，不直接序列化 Swing 或 AI 類別。
- 以收盤邊界保存玩家、六名 NPC、市場、事件、新聞、研究、影響力與關係。
- 第一版 DAY 委託收盤取消，持倉跨日保留。

### 相容性

- GameSettings 繼續保存啟動參數；Career save 使用新的獨立檔案格式。
- 舊的單日啟動仍可從 seed 建立新世界。

### 測試／驗收

- save/load 後資金、持股、成本、歷史、角色 ID、event state 和研究完全一致。
- 相同 seed 與相同輸入可重現相同結果。
- 異常中斷不會產生半份可被讀取的存檔。

### Definition of Done

- Day 1 與 Day 20 的角色、歷史、籌碼和研究狀態能被玩家感受到不同。

## 12. Phase 9：UI 資訊架構

### 目標

讓桌面 UI 的第一視線從「指標／排行」移到「市場／角色／玩家／情報／假設」。

### 目前類別／檔案

- MainView、ControlView、MainViewLayoutBuilder、MainViewPanelFactory。
- MainView 的市場圖表、OrderBook、Tape、參與者表、事件與設定分頁。
- StockMarketController 與 ModelListener callback。

### 新概念

- MarketViewModel、ActorResearchViewModel、NewsViewModel、HypothesisViewModel、PlayerViewModel。

### 遷移方式

- 先加 view model／projection，讓原本元件仍消費現有 callback。
- 分階段把角色摘要、情報與假設加入主 workspace。
- 將真值面板與手動干預移至 Sandbox/Debug workspace。

### 相容性

- 保留圖表、五檔、Tape、下單與風控。
- 保留最小尺寸、EDT、節流、SplitPane 和密集資訊特色。

### 測試／驗收

- 1920×1080 與最小支援尺寸不遮蔽 P0。
- Career 沒有真值欄位；Sandbox 才有 inspector。
- UI 更新不因高頻 tick 阻塞撮合或 EDT。

### Definition of Done

- 玩家主流程可由 Market → Intelligence → Actor → Hypothesis → Order 完成，不需依賴舊競賽頁。

## 13. Phase 10：競賽與舊 Master phase 降級

### 目標

完成 GDD 產品轉向，把 Competition 變成 Career 統計，把舊主力 Master Phase 從正式真相降為相容／Sandbox 工具。

### 目前類別／檔案

- CompetitionTracker、CompetitionStanding、GameDashboardPanel。
- MainForceStrategyWithOrderBook 的 Phase 與 MainForceLimitsPanel。
- ControlView 主力狀態分頁。

### 新概念

- Career milestone、market influence history、actor story history、Sandbox scenario control。

### 遷移方式

- CompetitionTracker 改名或包成 CareerStatisticsService，保留歷史資料轉換。
- MainForce Phase 只作 legacy execution profile；正式 Career 使用 Goal／Strategy。
- 將手動切 Phase、事件指定、完整角色真值明確標記為 Sandbox。

### 相容性

- 舊存檔若存在只含排行／Phase 的資料，提供一次性讀取轉換，不把它偽裝成完整 Career。
- 舊 UI 入口可暫留，但不能讓 Career 流程依賴其真值。

### 測試／驗收

- Career 排行不存在時，玩家仍能以研究、資產、歷史和影響力完成生涯。
- Sandbox 手動干預不會污染正式 Career save。
- 舊競賽統計的回撤計算仍可作 Career 報表，但不控制 NPC。

### Definition of Done

- 新手能理解遊戲目標是研究與市場生存；排行只是結果資料，不再是唯一勝負條件。

## 14. 每階段共同回歸閘門

在任何階段合併前，至少檢查：

- 限價、市價、FOK、部分成交、價格時間優先與取消。
- 凍結現金、凍結持股、成交後資產與不可裸空。
- 事件沒有直接改 Stock 價格。
- NPC 沒有讀取全局真值或未來事件。
- 玩家和 NPC 使用同一 OrderBook 與結算。
- Career 與 Sandbox 沒有資料／UI／存檔洩漏。
- 固定 seed 的重演結果與新舊 adapter 行為可解釋。
- Swing EDT、節流、最小尺寸與長時間 history 上限。
