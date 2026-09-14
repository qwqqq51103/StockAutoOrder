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
| G-02 | 六名重要角色有穩定 Identity 與跨日歷史 | Phase 1 已以 `NamedAgentAdapter` 綁定六名既有 Trader 並提供 runtime attribution；尚無跨日持久化 | 部分（Phase 1） | 六名角色可在目前執行期間被辨識；跨日保存與完整角色歷史仍未完成 | 1、8 |
| G-03 | Goal、Strategy、OrderIntent 分離 | Kevin 已有 `AgentGoal`／`GoalState`／`GoalProgress`、`ExecutionStrategy`、既有 `OrderIntent` 與 legacy adapter；其餘角色仍混合 | 部分（Phase 2B Kevin slice） | Kevin 可區分想達成的持倉結果、策略提案與單次意圖；全體角色仍未完成 | 2 |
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

## 2.1 Phase 2B 實際完成範圍

- 只啟用 `actor.kevin` 的 Goal → Strategy → OrderIntent vertical slice；功能開關預設關閉。
- Goal lifecycle 現在由 `KevinGoalCoordinator` compatibility facade 委派給 `NamedAgentRuntime`，使用既有 `RetailInvestorAI` 帳戶的結算後持股評估進度，不建立第二份 Portfolio。
- `LegacyRetailExecutionStrategy` 可產生 0～N 的提案介面；Kevin 的 legacy adapter 實際最多產生一筆 `OrderIntent`。
- 所有意圖仍經既有 `Trader`／`StrategyPipeline`／`IntentExecutor`／`OrderBook` 與 `AccountLedger`，本階段沒有修改撮合或帳務核心。
- Phase2B.4B 已完成 Kevin-only generic runtime extraction：`AgentRuntimeContext`、Goal/Tactical/Risk policy ports 與 Kevin adapters 已建立；其他 named actor、Belief、Memory、Relationship 仍未接入。
- `MainForceStrategyWithOrderBook`、法人、噪音、事件引擎與 UI 版面不在本切片；Phase 2C 尚未開始。

## 2.2 Phase 2B.3.4 freeze status

- actor.kevin 的 Phase2B Goal-aware V1：**COMPLETE**，Accepted V1 Profile：**V2**。
- Global product default：**LEGACY**；其餘 Retail 與其他重要角色仍是 legacy，沒有被 V2 隱式影響。
- V2 的 remaining regime sensitivity、少量 pause oscillation、cooldown／order-lifetime mismatch 與 trace retention 屬已分類的 V1 accepted risk 或 future hardening，不是未解決的 correctness blocker。
- OrderBook、AccountLedger、settled Goal progress、stable identity 與 private-state information boundary 均維持不變。
- Phase2B.4B Generic Named-Agent Runtime Extraction：**COMPLETE**，但仍是 Kevin-only parity extraction；`NamedAgentRuntime` 尚未由第二名 actor 跨 family 驗證。
- Phase2C：**NOT_STARTED**；G-04、G-05、G-06、其他 named actor 與完整多角色 migration 仍是後續 gap。

## 2.3 Phase 2B.4F.2 design status

- Lao Wang 的 active Goal 在長期相反 tactical evidence 且 settled progress 停滯時，已完成 thesis invalidation、structured termination reason、expiry、re-entry decay 與 anti-thrash 的 contract design；正式決策見 `docs/architecture/decisions/lao-wang-thesis-invalidation.md`。
- 現有 `AgentGoal` 仍只有既有 lifecycle state，尚未保存 structured termination reason；現有 `NamedAgentRuntime` 的 generic replacement semantics 也尚未實作 Lao Wang 的 one-tick invalidation separation。
- threshold replay 已以實際 fixed-seed candidate evidence 驗證 proposed `300 / 180 / 500 / 500` primary envelope；這是 implementation 前的 design evidence，不是 activation validation。
- Production Java 在本 phase 保持不變；下一個獨立 phase 才能實作 lifecycle contract。Phase2C、Belief、Memory、Relationship 與其他 actor 仍未開始。

## 2.4 Phase 2B.4F.3 implementation status

- Phase 2B.4F.3 已補上 Lao Wang actor-private lifecycle state、structured termination reason
  與 named-agent runtime continuation hook；F.2 所述的「尚未實作」是設計 phase 的 historical
  baseline，不再代表目前程式狀態。
- Fixed-seed implementation evidence 已通過 4x1500 加 1x5000 runs：pathological
  987654／Goal1 會在 horizon 前以 THESIS_INVALIDATED_OPPOSITE_EVIDENCE 終止，
  recoverable 1001／Goal1 保留，zero-progress reference 不被強制解讀為 thesis failure。
- 目前仍是 Lao Wang candidate implementation：startup default 為 LEGACY，V1 未被自動接受；
  production Lao risk adapter 沒有引入 Kevin risk-recovery runtime。PAUSED freeze 已由
  actor-local pure policy contract test 覆蓋，是否在後續 phase 建立 Lao 專屬 production pause
  path 留待 activation／後續決策。
- 完整報告：docs/implementation/phase-2b4f3-lao-wang-goal-lifecycle-implementation-report.md。

## 2.5 Phase 2B.4F.4 activation status

- Lao Wang V1 已通過正式 activation gate，狀態為 **ACCEPTED V1 profile**；完整 evidence
  見 `docs/implementation/phase-2b4f4-lao-wang-v1-activation-report.md`，frozen contract
  見 `docs/architecture/lao-wang-v1-behavior-contract.md`。
- 目前已由兩個 Retail personality（Kevin、Lao Wang）與一個 Institutional family
  （Black Shark）驗證 named-agent runtime 的受控 reuse boundary；這是 cross-family
  evidence，不宣稱所有 actor 已完成 generic migration。
- Lao Wang 的 frozen contract 包含 300／180／500／500 thesis gate、3000 active age、
  50 tick same-direction cooldown、settled-only progress、WAIT／HOLD／ALLOWED separation、
  terminal reason 與 deterministic source-once evidence。
- Global／startup default 仍為 `LEGACY`；其他 Retail 不會自動取得 Lao Wang lifecycle
  policy，Kevin V1 維持 `FROZEN`，Black Shark V1 維持 `ACCEPTED`。
- 本次 activation matrix 沒有自然觸發 `GOAL_EXPIRED`，因此 expiry 是 contract-test
  covered、run evidence `NOT_TRIGGERED`，不可把它誤寫成已在長跑觀察到。
- 尚未解決的相鄰 Gap：Belief（G-04）、Memory／Relationship（G-05）、玩家觀察與
  Attention（G-06）、跨日保存（G-13）、完整全角色 migration（G-02／G-03）。
- 下一個建議是 `Phase2B.4G — Yongsheng Institutional Reuse`；Phase2C 建議在
  Yongsheng proof 後開始，而非因 Lao Wang acceptance 自動啟動。

## 2.6 Phase 2B.4G Yongsheng Institutional Reuse / closure status

- `actor.yongsheng_investment` 已以既有 `InstitutionalTraderAI(Type.INVESTMENT_TRUST)`
  完成 common Institutional runtime candidate proof；legacy binding 固定為
  `INVESTMENT_TRUST_1`／`投信 1`，startup mode 仍為 `LEGACY`。
- Black Shark 的 actor-specific adapters 已整理為 common Institutional adapter/runtime
  的 compatibility wrapper；Yongsheng 使用同一 execution／settlement／diagnostics
  boundary，但保留 type profile、event role、account initial state 與 actor-scoped mode。
- `InstitutionalDecision` 已透過 adapter 正規化為 `TacticalAssessment`；Goal-aware path
  真正組合 Goal、Tactical、Risk、`InstitutionalExecutionStrategy`、`ExecutionProposal`
  與 `OrderIntent`。`GoalDirectionCompatibility` 未成為新 path 的 normal-decision engine。
- WAIT／HOLD／ALLOWED 已在 Institutional path 分離；Yongsheng 沒有引入 Kevin 的
  `PAUSED`／hysteresis／max-pause recovery，也沒有新增 EXIT 類 Goal。
- 固定 seed 的 4×1500、5000、10000 stability、replay、rollback、information boundary
  與 account／OrderBook／inventory regression 已由 Phase2B.4G report 證明；Phase2B
  closure contract 已建立。
- 本 phase 沒有解決 G-04 Belief、G-05 Memory／Relationship、G-06 Attention、G-13
  跨日保存，也沒有接入林國雄、Alpha Trading、其他 institutional actor；Phase2C 仍為
  **NOT_STARTED**。

## 2.7 Phase 2C.1 Belief foundation architecture status

- Phase2C.1 已完成 Belief contract、domain model、information boundary、runtime flow、
  state ownership ADR、roadmap 與 gap audit；production Java delta 為 0。
- 本 phase 只把 G-04 Belief 拆成可實作的 observation → evidence → actor-private state →
  read-only view boundary，沒有把 Belief 寫成既有功能，也沒有接入任何 named actor。
- Phase-scoped P0=0；Phase2C.2 前的 8 個 P1 implementation prerequisites 已記錄於
  docs/architecture/phase-2c1-belief-gap-audit.md，包含 MarketSnapshot 權限拆分、
  public OrderBook redaction、event/news delivery seam、private store、tick hook、
  Goal read-only seam 與 test harness。
- Belief 的候選 mode 是 BELIEF_OFF、OBSERVE_ONLY、GOAL_AWARE；預設仍為 OFF。
  OBSERVE_ONLY 不得改變市場、帳務、持股、Goal、OrderBook 或 RNG；GOAL_AWARE 尚未啟用。
- Existing G-09 Event／News、G-10/G-15 market/account invariants、G-16
  Career/Sandbox isolation 與 G-02 stable identity 的既有風險排序不因本節降低。
- 詳細 contract、boundary、flow 與 roadmap 分別見：
  - docs/architecture/belief-foundation-contract.md
  - docs/architecture/belief-information-boundary.md
  - docs/architecture/belief-runtime-flow.md
  - docs/architecture/phase-2c-roadmap.md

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
