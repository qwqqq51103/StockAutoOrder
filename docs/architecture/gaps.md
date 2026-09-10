# GDD 與現況差距登錄

## 1. 使用方式

本文件記錄「企劃目標」和「現有程式事實」的差異。Gap 不是立即要修的 bug；它是後續企劃與工程需要排優先級、定義相容策略和建立驗收條件的工作單位。

狀態定義：

- 已有：現況已提供可重用核心，但仍可能需要新的投影或封裝。
- 部分：已有近似欄位／流程，語意、權限或持久性不足。
- 缺少：目前沒有正式能力。
- 風險：目前已有能力與 GDD 核心原則相衝，需優先隔離或重詮釋。

## 2. 差距清單

| ID | GDD 目標 | 現況證據 | 狀態 | 影響 | 建議階段 |
|---|---|---|---|---|---|
| G-01 | 以持續市場參與者和角色博弈作為核心 | StockMarketModel 有主力、做市商、散戶、噪音、法人和玩家，但多數是類型／編號 | 部分 | 玩家容易只辨識成指標和 trader type，難形成角色研究 | 1、6、9 |
| G-02 | 六名重要角色有穩定 Identity 與跨日歷史 | RetailInvestorAI 使用 RetailInvestor 編號；法人是類型加編號；MainForce 為單一主力 | 缺少 | 林國雄等角色無法成為可研究、可記憶的長期對手 | 1 |
| G-03 | Goal、Strategy、OrderIntent 分離 | MainForce Phase、targetPrice、Retail profile、BotDecision 和 model/strategy/OrderIntent 並存但語意混合 | 部分 | 無法精確說明角色想做什麼、如何做、這次單怎麼來 | 2 |
| G-04 | NPC 有可錯誤的 Belief 與 confidence | BotSignalEngine、MarketAnalyzer 和事件 bias 產生數值訊號，但不是持久角色信念 | 部分 | AI 可能看起來像全知或像 indicator 直接下單 | 3 |
| G-05 | NPC 有 Memory 與 Relationship | AI 有 cooldown、peak、realizedPnl、arm history 等局部狀態；沒有正式記憶／關係 | 部分 | 跨日與角色互動缺少可解釋的行為演化 | 4 |
| G-06 | NPC 觀察玩家並形成 PLAYER belief | Player 交易進入同一 OrderBook，也有 TraderSnapshot；無注意力或 NPC 對玩家推理 | 缺少 | 玩家變大後沒有被研究的反作用 | 5 |
| G-07 | Market Intelligence 顯示事實、不給答案 | MainView 已有 K 線、指標、Tape、內外盤、大單、失衡與噪音統計 | 部分 | 資訊存在但未以角色情報和證據鏈組織，且可能被誤解為訊號即答案 | 6、9 |
| G-08 | 玩家可建立 PlayerHypothesis | 目前有資訊區、歷史、搜尋與提醒，沒有正式假設／證據／信心資料 | 缺少 | 核心推理成果無法保存、回顧或被後續市場反駁 | 5、6、8 |
| G-09 | Event 和 News 分離 | ScenarioEventEngine 以 Frame/Effect 對角色提供效果，歷史主要是字串 | 風險 | 事件效果可能被當成所有角色同時知道且同方向，與有限情報原則不一致 | 7 |
| G-10 | 事件只提供條件，不直接產生價格結果 | OrderBook 成交時更新 Stock；MarketEventDefinition 註解也要求不直接改價 | 已有 | 核心不變量已有支撐，但新事件／AI 旁路仍需測試 | 全階段 |
| G-11 | Pump／Dump／Shakeout／Bull Trap 為湧現結果 | MarketEventCatalog 直接包含 pump_distribution、shakeout_accumulate、bull_trap 等 reversal 定義 | 風險 | 事件目錄可能讓玩家把名稱當成保證劇本，而非多角色互動結果 | 7、10 |
| G-12 | 交易日有盤前、開盤、盤中、收盤、盤後 | StockMarketModel 以 timeStep 定期 tick；GameMode／SimulationSpeed 只有模式與速度 | 缺少 | 無法支援盤前假設、收盤清單、隔夜風險與盤後研究 | 8 |
| G-13 | 跨日保存角色、持倉、歷史、事件與研究 | GameSettings 僅保存 seed、mode、speed、AI API、elite bot count；TransactionJournal 有限且在記憶體 | 缺少 | Day 300、NPC 成長／衰退和持續世界無法成立 | 8 |
| G-14 | 資產成長伴隨影響力、注意力、滑價和執行難度 | OrderBook 有深度／滑價／成交；CompetitionTracker 有資產／回撤／score | 部分 | 量測資料分散，尚無玩家影響力和注意力的獨立模型 | 5、8 |
| G-15 | 玩家和 NPC 受同一撮合、帳務、持股限制 | OrderBook 使用 UserAccount/AccountLedger 凍結與結算；有 OrderBook accounting/stress 等測試 | 已有 | 新執行策略若繞過 gateway 會破壞最重要核心 | 全階段 |
| G-16 | Career 與 Sandbox/Debug 明確分離 | GameMode 有 SANDBOX；ControlView 有 setSandboxToolsVisible；仍有主力手動干預與事件控制面板 | 部分／風險 | 真值、手動事件或 Phase 可能經由共用 View/Controller 洩漏到正式模式 | 2、7、9、10 |
| G-17 | Career UI 以 Market、Actors、Player、Intelligence、Hypotheses 為主 | MainView 目前以市場圖表、損益、指標、散戶資訊、策略、事件、參數、參與者、噪音分頁；ControlView 另有交易與競賽 | 部分 | P0 資訊分散，角色推理不是主流程 | 9 |
| G-18 | 競賽只作生涯統計，不是唯一進度 | CompetitionTracker 和 GameDashboardPanel 仍由 Controller 定期更新排名與主畫面 header | 風險 | 舊產品目標會把玩家導向排名，而非研究與市場影響力 | 10 |
| G-19 | 公司基本面與合理價可跨日演化 | 目前有虛構事件與技術指標，沒有正式 FundamentalState／多角色 fair value | 缺少 | 中長期價值分歧與市場時代難成立 | 8 之後 |
| G-20 | 內容／數值由企劃可調且能被測試 | GameSettings、事件設定、主力限制、散戶／噪音設定已可調；許多參數仍散落在類別常數 | 部分 | 平衡調整需要改碼，且難以追蹤 seed、版本與參數差異 | 1、2、7、8 |

## 3. 核心風險排序

### P0：不先處理就會污染玩法方向

- G-09 Event/News 未分離。
- G-10/G-15 價格、撮合、帳務與持股不變量。
- G-16 Career/Sandbox 真值隔離。
- G-02 重要角色沒有穩定 Identity。

### P1：決定第一個可玩垂直切片是否成立

- G-03 Goal／Strategy／OrderIntent。
- G-04 Belief。
- G-06 玩家痕跡與 NPC Attention。
- G-07/G-08 Market Intelligence 與 PlayerHypothesis。
- G-12/G-13 交易日與 Career save。

### P2：長期內容與可擴充性

- G-05 Memory／Relationship。
- G-14 影響力與聲譽的完整校準。
- G-19 FundamentalState／市場時代。
- G-20 企劃數值資料化與工具化。

## 4. 每筆 Gap 的完成格式

後續開發者處理 Gap 時，變更說明至少要包含：

1. 引用的 GDD 章節與本文件 Gap ID。
2. 受影響的現有 class、呼叫鏈和狀態 owner。
3. 新增 domain object 或 adapter 的責任。
4. Career／Sandbox 可見性。
5. 對 OrderBook、帳務、部分成交、滑價、事件價格不變量的影響。
6. 測試、固定 seed、回放或 UI 驗收證據。
7. 尚未解決的相鄰 Gap，不可宣稱整個系統已完成。
