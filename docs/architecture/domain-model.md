# 目標領域模型

## 1. 建模原則

本模型把「角色想做什麼」、「角色以為世界是什麼」、「角色如何執行」和「市場實際發生什麼」分開。所有欄位都要先問它是：

- 市場客觀事實。
- 某個角色的私有狀態。
- 玩家可見的有限投影。
- Sandbox/Debug 才可見的真值。

同一個概念不可同時由 UI、AI 和撮合引擎各自保存一份可寫副本。

## 2. 核心概念與責任

### 2.1 角色與決策概念

| 概念 | Responsibility | Owned state | Must NOT know | Lifecycle / relationships |
|---|---|---|---|---|
| MarketAgent | 持有一名持續市場參與者的決策邊界，協調自己的觀察、信念、目標、策略與下單意圖 | stable agent id、角色狀態、私有決策組件引用、active/inactive | 其他角色的私有真值、未公開事件、玩家未提交意圖、全局正確答案 | 建立→活躍→暫停／受限→退場→回歸；組合 Identity、Personality、Portfolio、Goal、Belief、Memory、Relationship、Execution |
| AgentIdentity | 定義角色是誰以及玩家如何逐步認出它 | id、display name、category、origin、公開描述、辨識標籤 | 角色下一步、真實目標、完整資產或隱藏設定 | 建立後 ID 不變；名稱可有公開別名；與 History、ActorResearch 連結 |
| PersonalityProfile | 把個性轉成穩定但可校準的決策傾向 | aggression、patience、risk tolerance、herding、deception、confidence、reaction latency 等 | 直接決定價格結果；不可覆蓋帳務與風控 | 建立時設定、可因生涯／記憶緩慢漂移；被 Strategy 和 Belief update 讀取 |
| Portfolio | 保存角色可交易的現金、持股、平均成本、凍結資產與風險曝險 | cash、stocks、cost basis、reserved cash/stocks、mark-to-market、liquidation value、concentration | 新聞可信度、角色意圖、UI 版面；不可自行製造資產 | 由 Order/Settlement 更新；跨日保存；與 Risk、Influence、CareerState 連結 |
| AgentGoal | 表達角色想達成的結果，而非這次下哪一單 | goal type、target range、reason、priority、constraints、created/updated time | 不能直接知道其他角色目標；不直接改價格或帳務 | CREATED→ACTIVE→PAUSED→COMPLETED／FAILED／ABORTED；可有主目標與子目標 |
| GoalState | 統一 Goal 生命周期和可驗證狀態轉移 | state、transition reason、timestamp | 不保存完整 Strategy 或 UI 狀態 | 由 AgentGoal 擁有；每次狀態變更寫入 History |
| Belief | 保存角色對市場、事件、其他角色或玩家的解釋 | subject、proposition、confidence、evidence ids、source、last updated、expiry | 客觀真相、另一角色的私有 state、未來事件確定結果 | 建立→更新→增強／削弱→過期→被推翻／封存；由 Observation、News、Memory 更新 |
| BeliefConfidence | 表示分析強度與不確定性，不承諾客觀概率 | bounded score、confidence band、calibration metadata | 不可直接當成勝率、建議或真實概率 | 每次新證據可增減；可衰減；與 PlayerHypothesis 使用相同語意但資料所有者不同 |
| Memory | 保存角色曾經觀察、採取行動、得到結果與學到的偏差 | memory entry、event／trade references、lesson、emotion／salience、retention、expiry | 不可回看未觀察事件；不保存全局 replay 真值 | 寫入→加權→衰減→摘要／封存；由成交、事件、他角互動與錯誤更新 |
| Relationship | 表達角色間會如何互相影響，不是單純好感度 | target agent、trust、defensiveness、imitation weight、competition weight、history refs | 不可變成強制劇情或直接控制對方；不等同玩家 UI 敵我值 | 建立→互動→加深／削弱→暫停；可被角色退出或歷史重算影響 |
| ExecutionStrategy | 將 Goal、Belief、Personality 和 Portfolio 轉成執行方式 | strategy type、sizing、price tolerance、participation、timing、cancel／replace policy | 不可直接改 Stock、帳務或繞過 OrderBook；不持有對手私有資料 | 啟用→執行→部分完成／等待→調整→完成／放棄；與 OrderIntent 一對多 |
| OrderIntent | 描述一次可通過風控與撮合的下單意圖 | side、quantity range、order type、price／slippage limit、validity、reason tag、parent goal id | 不需要知道 OrderBook 內部排列；不保證成交 | CREATED→VALIDATED→SUBMITTED→OPEN／PARTIALLY_FILLED→FILLED／CANCELLED／REJECTED／EXPIRED |
| PlayerHypothesis | 由玩家建立的可反駁推論，保存研究而非系統答案 | subject、claim、confidence、evidence、notes、created/updated、status | 不應由系統偷偷改成正確答案；不揭露 NPC 私有真值 | OPEN→SUPPORTED／WEAKENED→CONFIRMED／REFUTED／EXPIRED；最後仍保留在研究歷史 |

### 2.2 市場與資訊概念

| 概念 | Responsibility | Owned state | Must NOT know | Lifecycle / relationships |
|---|---|---|---|---|
| MarketObservation | 描述某一角色在某時間能看見的市場事實 | observer id、time、price、trade/tape、LOB、volume、liquidity、public news refs、visibility | 其他角色的私有 Goal、Portfolio、未送出 Order、未來事件 | 由 MarketState 於 tick／階段產生；短期 immutable；可寫入 Memory／History |
| MarketIntelligenceSignal | 從多筆公開痕跡聚合成可讀但不下結論的訊號 | type、severity、time window、facts、candidate actors、confidence band、evidence refs | 不可變成「正確買賣」或讀取真實 NPC state | 觀測→聚合→評級→過期／修正；玩家和 NPC 各自可有不同投影 |
| MarketEvent | 描述世界真正發生的基本面、流動性或市場環境事件 | id、type、severity、start/duration、fundamental／liquidity impact、uncertainty、public visibility、reliability、related actors | 不直接設定 Stock.price、不直接命令角色成交、不保證市場方向 | RUMOR／ANTICIPATION→CONFIRMED／REACTION→DIGEST→AFTERMATH／ENDED；可產生多則 News |
| NewsItem | 描述某角色收到的事件訊息 | news id、event ref、source、content、arrival time、credibility、audience、status | 不等同 Event 真值；不保證收件者相信或立即行動 | CREATED→DELIVERED→READ／INTERPRETED→CONFIRMED／DISPUTED／STALE；每名角色可不同 |
| Order | 進入正式市場的可匹配委託 | order id、agent id、side、type、price、original／remaining quantity、sequence、validity、status | 不保存角色完整動機；不自行結算、不直接改市場外部結果 | 建立→驗證／拒絕→OPEN→部分成交→FILLED／CANCELLED／EXPIRED；由 OrderBook 擁有生命週期 |
| MarketInfluence | 量測玩家或角色對市場結構造成的已發生影響 | position share、volume share、aggressive share、depth consumed、price impact、event involvement、window | 不給予直接控價能力；不以總資產單獨決定 | 由實際成交／委託聚合；按日與時間窗計算、衰減、存入 Career |
| MarketAttention | 量測其他角色正在觀察某玩家／角色的程度 | observer、subject、attention score、trigger facts、decay、last noticed | 不代表對方知道真實意圖；不可直接變成敵對劇情 | 由大單、撤單、反覆痕跡、影響力與互動觸發；閒置後衰減；形成 Belief 的輸入 |

### 2.3 生涯與時間概念

| 概念 | Responsibility | Owned state | Must NOT know | Lifecycle / relationships |
|---|---|---|---|---|
| TradingDayState | 管理一天交易的階段、時間與結算邊界 | day number/date、phase、elapsed、speed、pause、market-open/close flags、order policy | 不持有角色私有決策；不直接改價格 | PRE_MARKET→OPEN→INTRADAY→LATE／CLOSE→AFTER_HOURS→NEXT_DAY |
| CareerState | 保存跨日世界與玩家長期生涯 | career id、day、player portfolio、history、hypotheses、influence／attention、agent states、relationships、research、world version | 不把劇情獎勵當資產；不繞過成交造出進度 | NEW→ACTIVE→PAUSED／RECOVERING→COLLAPSED／COMPLETED；含多個 TradingDayState |

## 3. 關係圖的文字版

MarketAgent 聚合 AgentIdentity、PersonalityProfile、Portfolio、AgentGoal、Belief、Memory、Relationship 和 ExecutionStrategy。ExecutionStrategy 產生 OrderIntent；OrderIntent 經風控後轉成 Order；Order 由 OrderBook 撮合並產生 TradeExecuted。成交會更新 Portfolio、MarketObservation、MarketInfluence、MarketAttention、Memory、Relationship 與 History。

MarketEvent 產生一個或多個 NewsItem。角色只收到可見的 NewsItem，再把 NewsItem 和自己的 MarketObservation 轉成 Belief。Belief 與 Personality、Portfolio、Goal 一起影響 ExecutionStrategy。

PlayerHypothesis 是玩家自己的研究資料，不是 NPC Belief 的別名。NPC 對玩家的推測是 NPC 自己的 Belief；兩者可以同時錯誤且互相影響。

CareerState 包住多個 TradingDayState、玩家和重要 NPC 的跨日狀態、世界歷史、事件／新聞、研究和生涯里程碑。Sandbox/Debug 可以讀取完整 aggregate，但 Career UI 只能取得公開或情報投影。

## 4. 可見投影

### Career Actor projection

允許：

- AgentIdentity 的公開名稱或疑似名稱。
- 近期活動量、疑似方向、時間窗、證據與信心區間。
- 角色歷史中玩家已研究或已觀察到的事實。

禁止：

- 目前真實庫存、成本、目標價、完整 Goal、Belief 內容、Memory、未送出委託和預計行動。

### Sandbox TrueState projection

允許 QA/企劃檢查：

- 真實 Goal、Strategy、Portfolio、Belief、Memory、Relationship。
- Event 真值、News 何時送達、每個角色的決策輸入。
- 撮合、凍結、成交與回放識別。

此 projection 不得被 Career repository、Career ViewModel 或一般玩家快捷操作依賴。

## 5. 與現有類別的暫時映射

| 目標概念 | 現有承載或近似 | 映射判定 |
|---|---|---|
| MarketAgent | Trader 加上各 AI 類別 | 暫時介面，不足以保存完整私有領域 |
| AgentIdentity | traderID、displayName、traderType | 只有技術識別，需加入穩定具名角色 |
| PersonalityProfile | RetailInvestorAI profile、BotPersonality、InstitutionalTraderAI.Type | 部分存在，尚未統一 |
| Portfolio | UserAccount → AccountLedger | 帳務核心可重用，需建立領域 facade |
| AgentGoal | `model/agent/AgentGoal`、`GoalState`、`GoalProgress`；Phase 2B 由 `KevinGoalCoordinator` 擁有 | Kevin 已有 immutable Goal 與生命週期；其他角色仍是 Gap |
| Belief | BotSignalEngine／AdaptiveBotStrategy 暫存訊號 | 非持久且偏市場訊號，不是角色信念 |
| Memory | cooldown、peak、realizedPnl 等局部欄位 | 不是可研究的記憶模型 |
| Relationship | 尚無正式類別 | Gap |
| ExecutionStrategy | `model/strategy/ExecutionStrategy`、`ExecutionProposal`、`LegacyRetailExecutionStrategy` | Kevin 已將 legacy strategy 包在 Goal 邊界後，仍沿用既有執行管線 |
| OrderIntent | model/strategy/OrderIntent | 可作為遷移入口 |
| Order | core/Order、OrderBook | 正式撮合核心，優先保留 |
| MarketEvent | ScenarioEventEngine.Frame、MarketEventDefinition | 有事件生命周期雛形，需拆 World Event／News |
| NewsItem | event status／history 字串 | 尚無消息物件與傳播模型 |
| MarketObservation | MarketSnapshot、OrderBookSnapshot、MarketAnalyzer | 部分快照存在，需依 observer 權限裁切 |
| MarketIntelligenceSignal | 指標、大單、Tape、內外盤 UI 資料 | 目前多是 UI 訊號，需 domainize |
| PlayerHypothesis | 尚無正式類別 | Gap |
| MarketInfluence | TraderSnapshot、Competition score 的部分統計 | 需要獨立且由成交證據支撐 |
| MarketAttention | 尚無正式類別 | Gap |
| CareerState | 尚無正式持久化 aggregate | Gap |
| TradingDayState | timeStep、SimulationSpeed | 只有 tick 及速度，尚無交易日 phase |

## 5.1 Phase 2B Kevin 實際切片

`actor.kevin` 的目前流程如下：

`KevinGoalCoordinator` 先以既有 `AccountSnapshot` 與 `MarketSnapshot` 建立／協調 `AgentGoal`，再呼叫既有 `BotStrategy` 一次；`LegacyRetailExecutionStrategy` 將方向檢查結果封裝為 `ExecutionProposal`，並由 `BotDecisionToOrderIntentAdapter` 產生零到一筆既有 `OrderIntent`。接著由原本的 `RetailInvestorAI.executePreparedIntent` 進入 `Trader` 的標準風控與 `IntentExecutor`，最後交給同一個 `OrderBook` 與 `AccountLedger`。

Goal progress 只在 `StockMarketModel` 完成 `OrderBook.processOrders` 後，從 Kevin 原有帳戶的 `AccountSnapshot.totalStocks()` 評估；提交、凍結、未成交、取消或拒絕不會直接完成 Goal。一般反向決策被 Goal 阻擋；帶有結構化 `RISK_OVERRIDE` 的防禦性決策會先令 Goal `PAUSED`，再提交既有意圖。

此切片的 `ExecutionContext` 只攜帶 Kevin 自身的 snapshot、Goal、設定、目前事件效果、自己的 pending buy 數量與唯讀價格規則，不攜帶 `OrderBook` 或任何帳戶變更 handle，也不包含其他角色私有資料或未來事件。功能開關預設為關閉，未啟用時既有零售路徑保持原狀。

## 5.2 Kevin Goal-aware V1 freeze

Phase 2B 的 Kevin vertical slice 已完成 V1 activation decision，接受的 profile 為 V2。這是 Kevin 的 approved behavior profile，不是整個產品的預設策略。

V2 的 opt-in cadence 參數為 tactical re-check 2 ticks、trade cooldown fallback 3 ticks、rejection backoff 3 ticks。Global default 仍為 LEGACY，因此沒有 opt-in 的 Kevin、其他 Retail、MainForce、法人與噪音交易者不會繼承 V2。

新 path 的 canonical domain flow 是：

Goal + TacticalAssessment + RiskRecoveryPolicy → GoalAwareRetailExecutionStrategy → ExecutionProposal → OrderIntent

其中 BotDecision 仍是 legacy producer 的輸入格式，由 adapter 正規化成 TacticalAssessment；GoalDirectionCompatibility 不再負責新 path 的 normal-decision engine，只供 Phase2B compatibility mode。WAIT 不產生 intent，也不代表 accepted trade；HOLD 則代表沒有 actionable 或 executable proposal。

Risk recovery 由 RiskRecoveryPolicy 擁有評估責任，KevinGoalCoordinator 擁有 Goal 的 PAUSED／resume lifecycle。max-pause 不改 GoalType、不自動 resume、不將 BUILD_POSITION 改成 REDUCE_POSITION；只保留 bounded defensive maintenance 與可追蹤的 fallback state。

Goal progress 仍只讀取 settled holdings；任何真正的 matching、price mutation、cash／inventory mutation 都必須回到唯一的 OrderBook、UserAccount 與 AccountLedger。Goal、Tactical、Risk 與 cadence diagnostics 仍屬 model／validation boundary，不投影到正式 UI。

## 5.3 Lao Wang V1 activation freeze

Phase 2B.4F.4 已接受 Lao Wang 的 actor-scoped V1 profile。這是第二個通過正式 gate 的
Retail personality，與已 frozen 的 Kevin，以及已 accepted 的 Black Shark institutional
family，共同提供 common named-agent runtime 的受控 reuse evidence；不代表所有角色都已
完成 migration。

Lao Wang 的正式 runtime composition 為：

`Goal + TacticalAssessment + Risk → GoalAwareRetailExecutionStrategy → ExecutionProposal → OrderIntent`

其 actor-private lifecycle contract 固定保存 thesis invalidation、expiry、meaningful
settled progress、pressure decay、same-direction cooldown 與 structured termination reason。
WAIT 表示 Goal 仍有效但目前方向不適合執行；HOLD 表示沒有可執行 proposal 或不可執行；
ALLOWED 才能通過既有 execution gateway。詳細 frozen parameters 與 activation evidence
分別見：

- `docs/architecture/lao-wang-v1-behavior-contract.md`
- `docs/implementation/phase-2b4f4-lao-wang-v1-activation-report.md`

Global／startup default 仍為 `LEGACY`。Career projection 不能讀取 Lao Wang 的 Goal、
tactical、risk、termination evidence 或 private diagnostics；其他 Retail 不會因這次
acceptance 自動繼承 Lao Wang policy。

## 5.4 Phase 2B.4G Institutional family mapping

`actor.yongsheng_investment` 是 `InstitutionalTraderAI(Type.INVESTMENT_TRUST)` 的
named-agent composition，不是第二個法人模型。其 stable identity、legacy event binding、
profile、Account snapshot 與 own open orders 透過 `InstitutionalRuntimeInput` 進入
`InstitutionalRuntime`；Goal、Tactical、Risk 與 ExecutionProposal 只存在於 private
runtime／validation boundary。

目前已被程式與 fixed-seed evidence 證明的 Institutional common mapping：

| Domain concept | Current implementation | Ownership / boundary |
|---|---|---|
| Identity | `ImportantActorRegistry` + `NamedAgentAdapter` | stable id `actor.yongsheng_investment`；legacy `INVESTMENT_TRUST_1` |
| Tactical | `InstitutionalDecisionSource` → `InstitutionalTacticalPolicyAdapter` → `TacticalAssessment` | actor-owned source；不提交、不改帳務 |
| Goal | `InstitutionalGoalPolicyAdapter` → `BUILD_POSITION`／`REDUCE_POSITION` | runtime lifecycle；progress 只讀 settled holdings |
| Risk | `InstitutionalRiskPolicyAdapter` | invalid quote／cash／stocks feasibility；不採 Kevin recovery |
| Execution | `InstitutionalExecutionStrategy` → `ExecutionProposal` → `OrderIntent` | existing Trader gateway；不直接呼叫 matching |
| Cadence | `InstitutionalLegacyCadenceAdapter` | actor-owned cooldown、stale cancellation、same RNG |
| Settlement | `NamedAgentSettlementObserver` + existing account/order pipeline | OrderBook／AccountLedger 是唯一 truth |
| Visibility | `InstitutionalRuntimeSupport` package-local diagnostics | Career／正式 UI 不收 private state |

WAIT 代表 Goal 仍有效且 tactical evidence 有意義但方向不適合；HOLD 代表沒有 actionable
或 executable proposal、resource blocked 或 no-op；兩者都不產生 OrderIntent。這是
execution disposition，不是把 `GoalDirectionCompatibility` 的 legacy 字串換名。

未由本 phase 證明的 domain 仍是 Gap：Institutional Belief、Memory、Relationship、跨日
Persistence、dealer quote／cancel-replace、林國雄與 Alpha Trading semantics。Phase2B closure
不把這些未完成概念寫成既有功能。

## 5.5 Phase 2C.1 Belief foundation contract

Phase2C.1 將 Belief 定義為 actor-private、可錯誤、bounded、deterministic 的 current
inference；不把 BotSignalEngine 或 AdaptiveBotStrategy 的暫存分數直接升格為 Belief。
正式 domain chain 是：

ActorObservation → EvidenceExtractor → ActorBeliefState → BeliefView

ActorObservation 由 public market／trade flow／redacted order book／delivered event-news
與 own account／own order projection 組成，不攜帶 StockMarketModel、OrderBook、
其他 account 或未送出的 order。Belief state 由 actor stable ID 擁有，Goal 後續只能讀
immutable BeliefView；Belief 不直接建立 Goal、OrderIntent 或成交。

Belief proposition 使用 BeliefSubject + BeliefProposition 作為 key，支援 MARKET、
SECURITY、SELF、PLAYER、NAMED_ACTOR、EVENT、LIQUIDITY；stance 與 non-negative confidence
分離，missing proposition 是 UNKNOWN。Contradiction 透過 bounded signed support、
stance transition 與 deterministic tick decay 修正，不刪除重建 state，也不宣稱 Bayesian
correctness。

Phase2C.1 沒有新增 production Java class，也沒有接入 Kevin、老王、Black Shark、永盛或
其他 actor。實作前的 P1 prerequisites、rollback、Career／Sandbox boundary 與 future
Memory／Relationship seams 見：

- docs/architecture/belief-foundation-contract.md
- docs/architecture/belief-domain-model.md
- docs/architecture/belief-information-boundary.md
- docs/architecture/adr-belief-state-ownership.md
- docs/architecture/phase-2c1-belief-gap-audit.md

## 6. 模型驗收原則

- 任何新概念都必須寫明 owner、可見範圍、生命週期和失效條件。
- 任何能改變價格、帳務或持倉的操作都必須回到 OrderBook／settlement。
- 任何從事件到下單的流程都必須能插入角色自己的 Interpretation／Belief。
- 任何玩家看得到的角色結論都要能追溯到公開 evidence，而不是讀取真值。
- 任何跨日狀態都必須可序列化、可版本化、可用固定 seed 重演。
