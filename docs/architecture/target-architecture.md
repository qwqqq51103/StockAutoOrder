# 目標架構

## 1. 目標

目標架構把目前以 StockMarketModel 為中心的模擬器，逐步演化成「市場引擎、持續角色、有限資訊、跨日生涯與桌面情報介面」彼此分工的系統。這不是要求一次重寫；它是後續每個垂直切片應該靠近的責任邊界。

目標架構必須同時保留兩件事：

1. 現有 OrderBook、帳務結算、現貨限制、部分成交與測試已提供的正確性。
2. GDD 要求的角色推理、錯誤、記憶、關係、玩家影響力和持續世界。

## 2. 目標執行流

正式 Career 的主要資料流：

TradingDayState
→ Market Engine 推進時間與階段
→ Market State 產生每個角色可見的 MarketObservation
→ Market Intelligence 聚合市場痕跡
→ Agent 依自己的 Observation、Belief、Memory、Relationship 和 Portfolio 評估 Goal
→ Execution Strategy 產生 OrderIntent
→ Risk/Execution Gateway 驗證現金、庫存、流動性、價格與風險
→ Order/Matching Gateway 交給既有 OrderBook
→ Trade/History 寫入成交、價格、角色痕跡與盤後研究資料
→ Agent 更新 Belief、Memory、Relationship、Attention
→ UI ViewModel 發布 Career 可見資訊

Sandbox 則在相同市場與撮合規則上，額外允許 Debug/Inspector 取得真值；真值輸出只能由 Sandbox 讀取權限產生，不能從共享 ViewModel 混入 Career。

## 3. 元件邊界

### 3.1 Market Engine

責任：

- 推進 tick、交易日、盤前、開盤、盤中、收盤和盤後。
- 按明確順序請求角色決策、處理委託、觸發成交後事件與結算。
- 提供 seed、Clock、pause、speed 和 deterministic replay 入口。

擁有狀態：

- TradingDayState、當前 phase、simulation time、seed、世界版本與 tick 結果。

不可知道：

- 角色的真實內心語意，不替角色決定 Goal。
- UI 版面，不直接操作 Swing 元件。

目前對應：

- StockMarketModel.startAutoPriceFluctuation、runSimulationTick、initializeSimulation。

遷移原則：

- 先把 runSimulationTick 的階段邊界抽成可測試的 application service；保留舊入口作相容 facade。

### 3.2 Order / Matching Gateway

責任：

- 接受合法 OrderIntent 轉換出的 Order。
- 維持價格時間優先、限價／市價／FOK、取消、凍結、部分成交、滑價與成交價規則。
- 發布成交事件和委託簿快照。

擁有狀態：

- 委託簿、委託生命週期、撮合序號、凍結資產所需的執行上下文。

不可知道：

- NPC 真正想達成的 Goal、其他角色的 Belief、玩家的私有假設。
- 事件是否「應該」上漲或下跌。

目前對應：

- OrderBook、Order、OrderSnapshot、ExecutionResult、TradeExecuted。

遷移原則：

- OrderBook 是正式市場唯一撮合核心；新模組只能透過 gateway/adapter 呼叫，禁止複製第二套撮合。

### 3.3 Market State

責任：

- 維護股票價格、歷史成交、量能、五檔、流動性、籌碼集中與公司基本面。
- 產生依時間、角色權限與公開程度裁切的 MarketObservation。

擁有狀態：

- Stock、市場時間序列、流動性狀態、可公開的市場快照。

不可知道：

- 角色未送出的委託、真實 Goal、私有 Memory。
- 玩家應該做出的決策。

目前對應：

- Stock、MarketAnalyzer、TechnicalIndicatorsCalculator、StockMarketModel 的市場欄位。

### 3.4 Agent Identity / Personality / Portfolio

責任：

- 定義持續角色的穩定 ID、顯示名稱、角色類型、個性、風險偏好和資產帳本。
- 將角色的可見資料與內部真值分成不同 projection。

擁有狀態：

- AgentIdentity、PersonalityProfile、Portfolio、RiskProfile、active/inactive。

不可知道：

- 不可替其他角色維護其私有內心狀態。
- Portfolio 不直接知道新聞傳播規則或 UI。

目前對應：

- Trader、UserAccount、AccountLedger、各 AI 類別中的 traderID、account、profile 和風險欄位。

遷移原則：

- 先以 NamedAgentAdapter 包住既有 Trader；AccountLedger/UserAccount 保持單一帳務來源，Portfolio 先以查詢模型或 facade 接入。

### 3.5 Goal / Belief / Memory / Relationship

責任：

- Goal 表達角色想完成的結果與生命周期。
- Belief 表達角色對市場、事件、其他角色或玩家的有限且可能錯誤的看法。
- Memory 保存角色遇到過的證據、結果、教訓與可衰減研究。
- Relationship 保存角色間的行為影響權重、信任／防備與歷史互動，不等同 UI 好感度。

擁有狀態：

- 私有 goal stack、belief confidence、memory entries、relationship weights。

不可知道：

- 不可讀取市場全局真值；任何真值解答器只屬 Sandbox Inspector。
- 不可把 belief confidence 直接當成客觀機率或勝率。

目前對應：

- 目前沒有正式 domain object；MainForce phase、RetailInvestorAI 欄位、AdaptiveBotStrategy 內部狀態是部分替代物。

### 3.6 Execution Strategy / OrderIntent

責任：

- 把 Goal 與 Belief 轉成可執行、受風控限制的下單意圖。
- 支援被動、分層、參與率、追價、試單、等待、撤換與退出等執行方式。

擁有狀態：

- 執行計畫、訂單年齡、參與率、價格容忍、最大滑價與取消理由。

不可知道：

- 不可直接修改 Stock 價格或帳戶餘額。
- 不應把 indicator 結果直接等同 BUY/SELL，除非角色策略明確定義該轉換。

目前對應：

- model/strategy/OrderIntent、IntentExecutor、StrategyPipeline、OrderAgeTracker、SmartOrderPlanner 與既有 AI 下單方法。

### 3.7 Market Intelligence

責任：

- 由公開成交、委託、深度、撤單、價量與角色活動產生事實型訊號。
- 管理訊號重要程度、證據來源、時間窗、可能對象與可見權限。
- 將角色識別呈現為逐步增加的假設與信心，而非直接揭露真值。

擁有狀態：

- MarketIntelligenceSignal、ObservationWindow、ActorActivitySummary、evidence links。

不可知道：

- 不可提供「正確買賣答案」。
- 不可從內部 NPC domain 讀私有 Portfolio/Goal 再偽裝成市場證據。

目前對應：

- MarketAnalyzer、Tape、OrderBook 快照、MainView 的大單／內外盤／指標與部分交易者類型查詢。

### 3.8 Event / News

責任：

- Event 是世界事實；News 是角色收到的訊息。
- 管理事件生命周期、預期差、來源可信度、傳播延遲、公開範圍與角色解讀入口。

擁有狀態：

- MarketEvent、NewsItem、EventLifecycle、SourceReliability、ActorInterpretation。

不可知道：

- Event 不直接設定價格或替角色完成交易。
- News 不保證接受者相信，也不保證所有角色同時收到。

目前對應：

- ScenarioEventEngine、MarketEventCatalog、MarketEventDefinition。

遷移原則：

- 先把現有 Frame/Effect 包在 EventCompatibilityAdapter，再逐步加入 News 與 Actor Interpretation。

### 3.9 Career / Persistence

責任：

- 保存日期、交易日、玩家與 NPC 持續狀態、事件新聞、歷史、研究、關係與世界演化。
- 提供原子 save/load、版本號、schema migration、seed 與回放識別。

擁有狀態：

- CareerState、TradingDayState、SaveMetadata、WorldHistory。

不可知道：

- Persistence 不替市場決定結果，不繞過 OrderBook 造出交易。
- UI 不直接寫存檔格式。

目前對應：

- GameSettings 只保存 seed/mode/speed/AI 設定；TransactionJournal 與 Logger 是記憶體／日誌，不是 Career save。

### 3.10 History / Research

責任：

- 保存成交、角色活動摘要、事件／新聞、玩家假設、結果與研究標籤。
- 支援盤後時間線、跨日搜尋與事實回放。

擁有狀態：

- HistoryEntry、HypothesisRecord、ResearchNote、StoryTag。

不可知道：

- 不應自動把歷史整理成唯一正解。
- 不修改過去成交或角色內部真值。

### 3.11 Player Influence / Market Attention

責任：

- 從真實玩家委託和成交計算市場影響力、注意力、痕跡和其他角色可見的聚合訊號。
- 區分財富、影響力、注意力與聲譽。

擁有狀態：

- MarketInfluence、MarketAttention、PlayerHypothesis、ReputationHistory。

不可知道：

- 不可直接控制 NPC 或價格。
- 不以單一 UI 分數代替造成影響的實際市場證據。

### 3.12 UI ViewModel

責任：

- 將 Career 或 Sandbox 權限範圍內的快照轉成 Swing 可消費資料。
- 管理更新頻率、節流、分頁、workspace 與可見性。

擁有狀態：

- MarketViewModel、ActorResearchViewModel、PlayerViewModel、NewsViewModel、HypothesisViewModel、HistoryViewModel。

不可知道：

- View 不直接讀取 NPC 私有欄位。
- View 不執行撮合、帳務結算或 AI 決策。

目前對應：

- MainView、ControlView、StockMarketController、ModelListener callback 與各 View component。

### 3.13 Sandbox / Debug

責任：

- 提供 QA、企劃與平衡測試可重現 seed、指定事件、查看真實 Agent state、凍結 tick、檢查撮合與輸出 replay。

擁有狀態：

- DebugSession、InspectorPermission、ScenarioControl、TrueStateProjection。

不可知道：

- 不可被 Career 的一般流程依賴。
- 不可把手動干預、指定事件結果或真實 state 變成正式玩家能力。

目前對應：

- GameMode.SANDBOX、ControlView.setSandboxToolsVisible、MarketEventSettingsPanel、MainForce 手動干預與 MatchingEnginePanel。

## 4. 邊界與依賴規則

依賴方向應逐步收斂為：

UI → Application/Controller → Domain Services → Market/Agent/History/Persistence

其中：

- Order/Matching 只接受合法命令，永遠不反向依賴 View。
- Agent 可讀取自己的 Portfolio 與受權限裁切的 Observation，不可查詢另一名 Agent 的真值。
- Event 只發布 World Event／News，不能呼叫 Stock.setPrice。
- Career persistence 使用 domain snapshot，不把 Swing 元件或 AI 類別直接序列化。
- Debug projection 與 Career projection 必須是不同型別或明確權限封裝，而不是同一個可選欄位。

## 5. 與現有程式的相容策略

### 5.1 保留既有核心

OrderBook、UserAccount/AccountLedger、TransactionJournal、Stock 與現有核心測試先視為穩定核心。新功能以 facade、adapter、snapshot、listener 或 domain service 接入。

### 5.2 避免雙重真相

- 資金與持股只允許一個可寫來源。
- 價格只允許成交流程更新。
- 角色 Identity 產生穩定 ID 後，舊 traderType 只作相容顯示欄位。
- 事件真實生命週期只由 Event domain 擁有；舊 Effect 只是給既有策略的相容投影。

### 5.3 漸進替換

每一階段都要同時保留：

- 舊 UI 可啟動。
- 舊 AI 可下單。
- 舊測試可驗證帳務與撮合。
- 新 projection 不會把 Career 真值洩漏給玩家。

## 6. 目標完成定義

目標架構並非新增一批空類別就算完成。每個邊界至少需要：

- 明確的輸入／輸出與狀態所有權。
- Career 與 Sandbox 可見資料測試。
- 可重現 seed 或時間控制。
- 與現有 OrderBook/帳務整合的垂直切片。
- 不變量測試與舊功能回歸證據。
