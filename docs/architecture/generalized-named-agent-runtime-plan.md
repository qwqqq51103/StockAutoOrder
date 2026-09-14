# Phase 2B.4A — Generalized Named-Agent Runtime Architecture Plan

狀態：PLANNED ARCHITECTURE，尚未進入實作。  
範圍：Kevin V1 freeze 之後的架構泛化規劃。  
本文件不是 Phase2B.4B implementation plan，也不代表任何第二名角色已接入新的 runtime。

## 1. 決策摘要

Phase2B.4A 的結論是：可以開始 Phase2B.4B 的 Kevin parity-only runtime extraction，但尚未準備好把所有重要角色一次切換到共同 runtime。

推薦的核心形狀：

    StockMarketModel
      -> NamedAgentRuntime（每名 named actor 一個薄 orchestration root）
           -> AgentRuntimeContext（immutable、權限裁切的輸入）
           -> AgentGoalPolicy
           -> AgentTacticalPolicy -> TacticalAssessment
           -> AgentRiskPolicy -> RiskAssessment
           -> AgentCadencePolicy（先保留為未來邊界）
           -> ExecutionStrategy -> ExecutionProposal -> OrderIntent
           -> 既有 Trader / IntentExecutor / StrategyPipeline
      -> OrderBook -> Trade -> AccountLedger / UserAccount

NamedAgentRuntime 不應成為新的巨型 Agent 物件，也不應持有帳戶、投資組合、OrderBook 或第二份持倉。它只負責組合 actor-scoped policies、推進 lifecycle、呼叫既有 execution gateway，以及將 settlement 結果回饋給 GoalProgressEvaluator。

Phase2B.4B 只抽取 Kevin 已存在的責任邊界，要求意圖行為、RNG 順序、成交結果、帳務結果與 V1 fingerprint 維持 parity。Phase2B.4C 才能以第二名角色驗證抽象是否真的跨越 Retail 邊界。

## 2. 證據標記與讀取範圍

- [P] production fact：由目前 Java 原始碼、測試或執行資料直接確認。
- [D] documentation fact：由 GDD、architecture 或既有 phase report 定義。
- [I] recommendation / inference：本文件對下一階段的架構建議，不是目前 production truth。

本次分析已交叉閱讀：

- docs/gdd/01～09 的角色、資訊邊界、交易與系統規則。
- docs/architecture/current-state.md、domain-model.md、target-architecture.md、gaps.md、migration-plan.md。
- docs/architecture/kevin-v1-behavior-contract.md。
- docs/implementation/phase-2b2-goal-aware-tactical-strategy-implementation-report.md。
- docs/implementation/phase-2b3.1-kevin-tactical-actionability-analysis-report.md。
- docs/implementation/phase-2b3.2-kevin-cooldown-goal-aware-reentry-policy-report.md。
- docs/implementation/phase-2b3.2b-kevin-cadence-policy-implementation-report.md。
- docs/implementation/phase-2b3.2c-kevin-cadence-duration-attribution-tuning-plan.md。
- docs/implementation/phase-2b3.2d-kevin-controlled-cadence-tuning-report.md。
- docs/implementation/phase-2b3.3-kevin-goal-aware-final-activation-gate-report.md。
- docs/implementation/phase-2b3.3a-historical-control-drift-reconciliation-report.md。
- docs/implementation/phase-2b3.4-kevin-v1-activation-freeze-report.md。
- 目前 model.agent、model.strategy、model.bot、RetailInvestorAI、InstitutionalTraderAI、MarketBehavior、MainForceStrategyWithOrderBook 與 StockMarketModel 的呼叫鏈。

本階段不修改上述 Java production code，不修改 GDD，不實作第二名 actor，不開始 Phase2C。

## 3. 不可改變的前置狀態

以下是後續 extraction 的 hard constraints：

1. Kevin V1 = ACCEPTED，frozen profile = V2。
2. Kevin tactical re-check = 2 ticks，trade cooldown fallback = 3 ticks，rejection backoff = 3 ticks。
3. Kevin 的 canonical path 為 Goal + TacticalAssessment + RiskRecoveryPolicy → GoalAwareRetailExecutionStrategy → ExecutionProposal → OrderIntent。
4. WAIT 與 HOLD 已正式分離；GoalDirectionCompatibility 不得回到新 path 的 normal-decision engine。
5. 原 Goal 在 risk episode 中保持 PAUSED；max-pause 只做 bounded defensive maintenance 與 explicit fallback diagnostics。
6. Global default = LEGACY；其他 Retail 不得因 Kevin freeze 自動改走 goal-aware。
7. Phase2B = COMPLETE；Phase2C = NOT_STARTED。
8. baseline full suite = 319 tests，0 failures，0 errors，2 skipped。
9. OrderBook 是唯一 matching engine。
10. UserAccount / AccountLedger 是唯一 writable accounting truth。
11. Price 只能由實際成交改變。
12. actor.kevin、既有 Trader、既有 Account 與 Portfolio cardinality 不得變動。
13. Goal progress 只能從 settled holdings 計算。
14. 不新增 architecture、diagnostics 或 plan validation 的 Random draw。
15. private Goal / Tactical / Risk state 不得進入正式 UI。

## 4. 目前 named-agent identity 架構

### 4.1 穩定 identity 與 legacy binding

[P] ImportantActorRegistry 已提供六名角色的穩定 identity 與 legacy binding：

| Stable ID | 顯示名 | 分類 | 目前 legacy delegate |
|---|---|---|---|
| actor.lin_guo_xiong | 林國雄 | LOCAL_CAPITAL / MAIN_FORCE | MainForce |
| actor.black_shark_capital | Black Shark Capital | INSTITUTIONAL_FOREIGN | FOREIGN_1 |
| actor.yongsheng_investment | 永盛投資 | INSTITUTIONAL_TRUST | INVESTMENT_TRUST_1 |
| actor.alpha_trading | Alpha Trading | MARKET_MAKER | MarketMaker1 |
| actor.kevin | Kevin | RETAIL_BREAKOUT | RetailInvestor4，retail ordinal 4 |
| actor.lao_wang | 老王 | RETAIL_CONTRARIAN | RetailInvestor3，retail ordinal 3 |

Stable ID 的唯一真實來源是 ImportantActorRegistry；例如林國雄現有 ID 是 actor.lin_guo_xiong，本階段不改名。

LegacyActorBinding 是相容性定位資料，不是第二份 identity。ImportantActorBinder 只把 descriptors 綁到已建立的 legacy object；NamedAgentAdapter 保留原始 Trader，不重新實作 Trader，也不建立新帳戶。

### 4.2 identity 層的責任界線

- ImportantActorRegistry：持有 identity metadata 與 legacy locator，不持有 market state。
- ImportantActorBinder：把既有 object 綁成 named actor，檢查 duplicate delegate。
- NamedAgentAdapter：提供 identity facade，保留原始 Trader / UserAccount。
- ActorIdentityResolver：由 Trader identity、stable agentId、legacy traderId 做 immutable lookup。
- NamedAgentRuntime：未來持有每個 actor 的 policy composition，不取代上述 identity registry。

這個分層已足以支援 Phase2B.4B；不需要在 2B.4A 改名或移動 identity classes。

## 5. 目前 Kevin runtime 的真實責任

KevinGoalCoordinator 目前同時做了幾種責任：

- Kevin-only Goal 建立、續用、完成、暫停與恢復。
- 從 RetailInvestorAI 的 AccountSnapshot 計算 settled GoalProgress。
- 呼叫 legacy BotStrategy，並以 LegacyBotDecisionTacticalAdapter 轉成 TacticalAssessment。
- 協調 GoalAwareRetailExecutionStrategy 與 LegacyRetailExecutionStrategy。
- 呼叫 RiskRecoveryPolicy、KevinCadencePolicy 與相關 diagnostics。
- 在 settlement 後處理完成與 risk pause 的 lifecycle。
- 將 ExecutionProposal 的 OrderIntent 交回 RetailInvestorAI 的既有 prepared-intent path。

[P] 這個 coordinator 目前沒有直接寫 OrderBook 或帳簿；下單與結算仍由既有 RetailInvestorAI、Trader、IntentExecutor、StrategyPipeline、OrderBook 與 AccountLedger 完成。

[I] 這個類別正是 Phase2B.4B 的 extraction seam，但不可直接複製成一個支援所有角色的新巨型 coordinator。應保留 Kevin facade，將共通 orchestration 放到薄的 NamedAgentRuntime，actor-specific policy 留在 policy implementation。

## 6. 現有重要 actor 的 runtime 差異

| Actor | 現有核心 | 可共享的概念 | 不可直接泛化的部分 | 建議順序 |
|---|---|---|---|---|
| Kevin | RetailInvestorAI + BotStrategy + KevinGoalCoordinator | Goal、TacticalAssessment、Risk、Cadence、ExecutionProposal | breakout personality、retail sizing、Kevin cadence、re-entry | 2B.4B parity |
| 老王 | RetailInvestorAI + RegimeAwareBotStrategy | retail account/order pipeline、tactical source、basic cadence seam | contrarian policy、不同 goal/re-entry | 第二批候選 |
| Black Shark | InstitutionalTraderAI | actor identity、market observation、risk、single/multi intent gateway | institutional sizing、large position、institutional cooldown/direct order behavior | 第一個跨 family proof |
| 永盛 | InstitutionalTraderAI | 與 Black Shark 多數 institutional seam | mean-reversion / trust-specific sizing | Black Shark 後 |
| 林國雄 | MainForceStrategyWithOrderBook | market observation、goal/story/phase 的高階概念 | phase machine、manual controls、direct OrderBook、market influence | 後期 |
| Alpha Trading | MarketBehavior | identity、execution gateway、risk/inventory | 雙邊報價、spread、inventory、quote replacement、0..N intents | 最後 |

## 7. current-state component classification matrix

| Component / class | Current owner | Kevin-specific | Retail-specific | Recommendation | Reason |
|---|---|---:|---:|---|---|
| ImportantActorRegistry | identity layer | No | No | GENERALIZE | 已是 named identity source，但目前對六名角色有固定 cardinality 假設 |
| LegacyActorBinding | identity compatibility | No | No | KEEP | 只作 migration locator，不應升格為 domain identity |
| ImportantActorBinder | composition root | No | No | WRAP | 先作現有 delegate binder，未來由 runtime factory 呼叫 |
| NamedAgentAdapter | identity facade | No | No | KEEP | 不建新 Trader，不持有 account |
| ActorIdentityResolver | lookup | No | No | KEEP | immutable identity lookup，可共用 |
| AgentIdentity | domain value | No | No | KEEP | 穩定 identity contract |
| AgentGoal | domain value | No | No | KEEP | 已與 account、strategy、order 分離 |
| GoalState / GoalType | goal domain | BUILD/REDUCE 目前偏 Kevin | Retail goal slice | KEEP | 不在 2B.4A 新增 PROVIDE_LIQUIDITY 等 GoalType |
| GoalProgress / Evaluator | derived read model | No | No | KEEP | 由 settled AccountSnapshot 推導，不能另存持倉 |
| GoalDirectionCompatibility | legacy compatibility | No | Retail-facing | KEEP | 只供 compatibility path，不得作 Phase2B.4A 新 path core |
| TacticalBias | strategy domain value | No | No | KEEP | canonical normalized directional signal |
| TacticalAssessment | strategy domain value | No | No | KEEP | BotDecision 只透過 adapter 進入此邊界 |
| LegacyBotDecisionTacticalAdapter | compatibility adapter | No | Yes | WRAP | 讓 legacy BotDecision 不污染 generic runtime |
| BotDecision | legacy bot DTO | No | Yes | KEEP | 只保留 legacy DTO，不升格為 generic domain model |
| BotStrategy / AdaptiveBotStrategy | retail source | Kevin uses it | Yes | WRAP | 先以 AgentTacticalPolicy adapter 包裝 |
| RegimeAwareBotStrategy | local retail source | Kevin profile uses it | Yes | KEEP | 不視為 generic actor policy |
| BotRiskManager | retail risk | No | Yes | KEEP | 保持 retail owner；constants 與 target position 是 retail assumptions |
| SmartOrderPlanner | retail execution planner | Used by Kevin path | Yes | WRAP | 只有在實際影響 OrderIntent semantics 時才保留 urgency/style |
| ExecutionContext | execution input | Current path retail-shaped | Yes | GENERALIZE | 不直接當成全域 AgentContext |
| ExecutionProposal | execution value | No | No | KEEP | 已支援 zero-to-many intents 與 WAIT/HOLD |
| ExecutionStrategy | execution port | No | No | KEEP | 已是較穩定的 strategy seam，不新增同義 interface |
| ExecutionUrgency / ExecutionStyle | execution semantics | Kevin path uses | Retail planner-shaped | KEEP | 必須映射到 order type、price、size、TIF 或其他實際欄位 |
| BotDecisionToOrderIntentAdapter | compatibility adapter | No | Yes | WRAP | 不做 Goal/Risk/Account decision |
| GoalAwareRetailExecutionStrategy | Kevin retail strategy | Yes in current form | Yes | WRAP | Goal-aware decision 本身可泛化，但 quantity/planner/risk dependencies 尚未分離 |
| LegacyRetailExecutionStrategy | Kevin compatibility | Yes | Yes | WRAP | rollback 與 Phase2B compatibility required |
| RiskRecoveryPolicy | Kevin retail risk episode | Kevin defaults | Retail-shaped | WRAP | policy semantics可共用，default與risk source不可先假設共用 |
| KevinCadencePolicy/Profile/Trace | Kevin cadence | Yes | No | KEEP | 保持 Kevin-specific；2B.4A 不把 Kevin 數值變成 global defaults |
| RiskPauseInterval | Kevin diagnostic trace | Yes | No | KEEP | 保持 diagnostic-only；現況 trace 不是 generic pause evidence 完整模型 |
| KevinGoalCoordinator | Kevin runtime | Yes | Yes | WRAP | 以 facade 保留 parity，逐步抽出薄 runtime |
| RetailInvestorAI | legacy delegate | No | Yes | KEEP | account/order submission 與 legacy compatibility owner |
| InstitutionalTraderAI | institutional delegate | No | No | DEFER | 需第二 family proof，不可套 Kevin retail strategy |
| MainForceStrategyWithOrderBook | main-force delegate | No | No | DEFER | phase/story/market influence 混合，風險最高 |
| MarketBehavior | market-maker delegate | No | No | DEFER | bilateral quote 與 inventory/spread 不等於 directional retail path |
| StockMarketModel | market composition root | No | No | GENERALIZE | 先保留 orchestrator 與 mode wiring，再搬移 composition |
| OrderBook | matching engine | No | No | KEEP | 唯一 matching engine |
| AccountLedger / UserAccount | accounting truth | No | No | KEEP | 唯一 writable accounting truth |
| AgentGoalPolicy / AgentTacticalPolicy / AgentRiskPolicy | target policy boundary | No | No | EXTRACT_INTERFACE | Phase2B.4B 以 Kevin adapters 實作，不先泛化所有 actors |
| AgentCadencePolicy | target policy boundary | No | No | EXTRACT_INTERFACE | 第二 actor證明共通 cadence 後才建立 concrete implementation |
| Legacy package names / public API moves | migration naming | No | No | RENAME_LATER | parity phase避免無關 public API churn |

## 8. abstraction candidate evaluation

### 8.1 NamedAgentRuntime

結論：NEEDED_NOW，但只作薄的 per-agent orchestration root。

它應負責：

- 接受 AgentRuntimeContext 與 actor policy composition。
- 執行 goal → tactical → risk → execution 的順序。
- 維護 actor-scoped lifecycle token、目前 Goal reference 與 diagnostics hook。
- 在 settlement callback 後委派 GoalProgressEvaluator。
- 把 proposals 送進既有 IntentExecutor / Trader pipeline。

它不得負責：

- 建立或寫入 UserAccount、AccountLedger、OrderBook。
- 直接計算成交價。
- 讀取其他 actor 的 private Goal、Risk、Portfolio、Memory。
- 把 UI projection 當成 domain state。
- 持有一套新 Trader 或新 Portfolio。

### 8.2 AgentRuntimeContext

結論：NEEDED_NOW，作為 immutable、權限裁切的 runtime input。

推薦內容：

- AgentIdentity。
- public MarketSnapshot / future MarketObservation。
- own AccountSnapshot 與 settled holdings。
- own open-order summary。
- public event/news effect。
- tick / trading-day context。
- actor policy configuration reference。
- execution capability / feature flags（read-only）。

不放入：

- StockMarketModel mutable reference。
- OrderBook mutable reference。
- other actors’ private state。
- UI component。
- Belief / Memory / Relationship（Phase2C 以前不實作）。

目前 ExecutionContext 是 Kevin retail execution input，含 BotPersonality、RetailBotConfig、aggressive opportunity 等 retail-shaped data；Phase2B.4B 應建立 AgentRuntimeContext wrapper，不應直接 rename ExecutionContext。

### 8.3 AgentGoalPolicy

結論：NEEDED_NOW 作為 boundary，implementation 仍保留 Kevin adapter。

第一版只需要涵蓋：

- propose / retain / pause / resume / complete 的 actor-scoped lifecycle。
- 以 settled progress 判斷完成。
- 不持有 account、OrderBook 或另一份 shares。

第一版不拆成大量 GoalSelector、GoalTransitionEngine、GoalStoryEngine。等第二 actor證明 selection 與 lifecycle 確實不同，再拆較細的 ports。

### 8.4 AgentTacticalPolicy

結論：NEEDED_NOW。推薦名稱為 AgentTacticalPolicy，輸出固定為 TacticalAssessment。

legacy BotStrategy / BotDecision 的關係：

    BotStrategy -> BotDecision -> LegacyBotDecisionTacticalAdapter -> TacticalAssessment

未來 MainForce、Institutional、MarketMaker 可以各自提供不依賴 BotDecision 的 AgentTacticalPolicy implementation；BotDecision 不進入 generic runtime。

### 8.5 AgentRiskPolicy

結論：NEEDED_NOW 作為邊界，RiskRecoveryPolicy 先以 Kevin implementation 保留。

它應回傳 immutable RiskAssessment 或等價 risk disposition：

- NORMAL / DEFENSIVE / PAUSED / RECOVERING / RESOLVED / FALLBACK。
- cause、confidence、required maintenance、recovery evidence。

policy 不得直接 submit order。bounded defensive maintenance 必須仍經過同一個 execution proposal 與 OrderBook/account path。

### 8.6 AgentCadencePolicy

結論：LATER。現在保留 KevinCadencePolicy/Profile/Trace，不把 Kevin 的 2/3/3 變成全域規則。

目前只定義未來 boundary 的問題：

- source evaluation gate。
- tactical re-check interval。
- accepted trade cooldown。
- rejected proposal backoff。
- stable ticks / hysteresis。

在第二 actor尚未證明 cadence 是真正共通能力前，不應強行把 Kevin-specific state machine 改名成 AgentCadencePolicy。

### 8.7 AgentExecutionStrategy

結論：不新增同義 interface。使用現有 ExecutionStrategy 作為 execution port，未來由 generic goal-aware composition 實作。

現有 ExecutionProposal 已能表達：

- HOLD：沒有可執行 proposal。
- WAIT：Goal 有效、tactical assessment 有意義，但方向暫不適合。
- ALLOWED：可提交 1..N intents。
- RISK_OVERRIDE：由 risk policy 驅動 bounded defensive maintenance。
- BLOCKED_BY_GOAL：只留給 legacy compatibility semantics，不作新的 normal decision。

ExecutionUrgency 與 ExecutionStyle 只有在實際改變 OrderIntent 的 order type、limit price offset、quantity、time-in-force、是否 aggressive 或其他 execution semantics 時才保留。若只進入 log 或 UI，應刪除該分支上的欄位，不保留裝飾性 enum。

## 9. Recommended architecture

### 9.1 Composition root

StockMarketModel 在 Phase2B.4B 仍是 composition root，但不再直接了解 Kevin 的每個 policy transition。它只負責：

- 建立市場核心與既有 actors。
- 建立 ImportantActorRegistry / bindings。
- 依 feature flag 建立 actor runtime。
- 在既有 tick 邊界提供 snapshot。
- 呼叫 runtime prepare / submit。
- 在 settlement 後呼叫 runtime onSettlement。

這是先抽 composition、不先搬所有 market orchestration 的 strangler seam。

### 9.2 Runtime composition

NamedAgentRuntime 建議由以下 ports 組合：

    NamedAgentRuntime
      - AgentRuntimeContextFactory
      - AgentGoalPolicy
      - AgentTacticalPolicy
      - AgentRiskPolicy
      - optional AgentCadencePolicy
      - ExecutionStrategy
      - GoalProgressEvaluator
      - ExecutionGateway
      - RuntimeDiagnosticsSink（非 UI）

Kevin V1 仍可由 KevinGoalCoordinator 作 facade：

    KevinGoalCoordinator facade
      -> NamedAgentRuntime(Kevin composition)
      -> legacy/compatibility mode adapters

在 parity 未通過前，不移除 KevinGoalCoordinator，不直接改變 StockMarketModel 的 fallback path。

## 10. Proposed runtime flow

### 10.1 Normal decision

    1. StockMarketModel 完成 market snapshot 建立
    2. AgentRuntimeContextFactory 產生 Kevin 的 read-only context
    3. AgentGoalPolicy ensure / retain current Goal
    4. AgentCadencePolicy（若 enabled）決定是否可重新評估
    5. AgentTacticalPolicy 產生 TacticalAssessment
    6. AgentRiskPolicy 產生 RiskAssessment
    7. ExecutionStrategy 組合 Goal + Tactical + Risk
    8. 回傳 ExecutionProposal
    9. ExecutionGateway 將 OrderIntent 交給既有 RetailInvestorAI / Trader pipeline
   10. OrderBook processOrders 唯一完成 matching
   11. AccountLedger / UserAccount 完成 settlement
   12. AgentRuntime.onSettlement 以 settled AccountSnapshot 更新 GoalProgress

### 10.2 WAIT / HOLD

| 狀態 | 前提 | 是否有 intent | 是否代表 Goal 無效 | 典型例子 |
|---|---|---:|---:|---|
| HOLD | 無 proposal、低信心、invalid/no-op、不可執行 | 否 | 否 | TacticalAssessment 不 actionable |
| WAIT | Goal 有效且 assessment 有意義，但方向不適合目前 Goal | 否 | 否 | BUILD_POSITION + normal BEARISH |
| ALLOWED | Goal 與 tactical direction 相容且 risk normal | 是 | 否 | BUILD_POSITION + BULLISH |
| RISK_OVERRIDE | risk episode 需要 bounded maintenance | 可能是 | 否，Goal 進 PAUSED | 只允許受控 defensive action |
| BLOCKED_BY_GOAL | legacy compatibility 表達 | 否 | 不一定 | Phase2B compatibility path |

新 goal-aware path 的 normal decision 不呼叫 GoalDirectionCompatibility 來產生 WAIT；它直接讀 Goal、TacticalAssessment、RiskAssessment 後組合 ExecutionProposal。

### 10.3 Risk recovery / max-pause

    active Goal
       -> risk detected
       -> Goal = PAUSED
       -> bounded defensive maintenance（若 exposure/open-order state 允許）
       -> stable ticks + hysteresis + exposure/order checks
       -> RESOLVED
       -> resume original Goal

若超過 max-pause 仍未 resolved：

- Goal 維持 PAUSED。
- 只保留 defensive maintenance capability。
- 記錄 explicit fallback state/diagnostics。
- 不自動 resume。
- 不把 BUILD_POSITION 改成 REDUCE_POSITION。
- 不建立 EXIT、FORCED_EXIT、PANIC_SELL。
- 不因單一 tactical signal 建立新 Goal。

### 10.4 Canonical pause interval trace

Phase2B.4B 應將目前 Kevin-only RiskPauseInterval 的最小資料，整理為可供測試讀取的 canonical pause evidence，但不進正式 UI。至少應包含：

- agentId、goalId。
- pause start tick / end tick。
- risk cause 與 risk state transitions。
- defensive maintenance attempted / accepted / rejected。
- open-order obstruction evidence。
- exposure snapshot summary。
- required stable ticks / observed stable ticks。
- resolved tick 或 unresolved fallback tick。
- fallbackActive 與 resume decision。

這個 trace 是 diagnostics/test evidence，不是第二份 Goal state，也不取代 AccountLedger。

## 11. Domain ownership

| Responsibility | Owner | Reads | Writes | Must not know |
|---|---|---|---|---|
| Stable actor identity | ImportantActorRegistry | descriptors/config | registry metadata only | account/order/market state |
| Legacy binding | ImportantActorBinder / NamedAgentAdapter | existing actor objects | binding map | new Trader/account |
| Runtime orchestration | NamedAgentRuntime | context + policy outputs | runtime lifecycle/diagnostics | other actors’ private state |
| Goal lifecycle | AgentGoalPolicy | own progress, public context | current Goal state | OrderBook matching |
| Goal progress | GoalProgressEvaluator | settled AccountSnapshot | derived GoalProgress | proposed/unsettled intent |
| Tactical assessment | AgentTacticalPolicy | allowed observation | TacticalAssessment value | account mutation |
| Legacy tactical adaptation | LegacyBotDecisionTacticalAdapter | BotDecision | TacticalAssessment value | generic runtime internals |
| Risk assessment/recovery | AgentRiskPolicy / RiskRecoveryPolicy | exposure, open orders, market validity, hysteresis | risk state/decision evidence | direct order submission |
| Cadence | KevinCadencePolicy now; AgentCadencePolicy later | tick/source outcome/settlement outcome | cadence state | account truth |
| Execution semantics | ExecutionStrategy / SmartOrderPlanner | Goal, tactical, risk, market context | ExecutionProposal value | matching and ledger mutation |
| Intent submission | ExecutionGateway / existing Trader path | OrderIntent | accepted order through existing gateway | direct price mutation |
| Matching | OrderBook | orders + stock book | trades/matching state | agent Goal/private state |
| Accounting | AccountLedger / UserAccount | fills | cash/holdings/ledger | strategic rationale |
| Public projection | UI projection layer | approved public facts | view state only | private Goal/Tactical/Risk |

## 12. Information boundary

### 12.1 Named-agent runtime may read

- own AgentIdentity and public role/category。
- public market snapshot、order book public view、public trades、public events/news。
- own AccountSnapshot、settled holdings、own cash and own open-order summary。
- own current Goal and own lifecycle state。
- own policy configuration and diagnostics context。

### 12.2 Named-agent runtime must not read

- another actor’s private Goal、Risk state、Portfolio strategy、Memory、Belief 或 Relationship。
- StockMarketModel mutable internals as a shortcut。
- AccountLedger internals to bypass normal settlement。
- UI components or UI-only caches。
- future Phase2C private state before its own capability is introduced。

### 12.3 Public UI boundary

Career / public projection 只能看到允許的 identity、public market behavior、公開交易紀錄與可觀察結果。Goal、TacticalAssessment、RiskRecoveryPolicy、CadenceTrace、pause diagnostics 屬 Sandbox / diagnostics，不能直接進正式 UI。

## 13. Dependency direction

### 13.1 Target dependency graph

    model.core / account
          ↑
    agent domain values
          ↑
    agent policy ports
          ↑
    agent runtime
          ↑
    StockMarketModel composition root

    legacy bot / retail / institutional / main-force adapters
          -> agent policy ports and domain values

    ExecutionStrategy
          -> ExecutionProposal -> OrderIntent
          -> existing IntentExecutor / Trader
          -> OrderBook / AccountLedger only through existing gateway

### 13.2 Current cycles to remove incrementally

目前的 conceptual cycle 是：

    model.agent -> model.bot / model.strategy
    model.strategy -> model.agent / model.bot
    model.bot -> model.strategy
    StockMarketModel -> 全部 legacy actor classes

Phase2B.4B 不進行大規模 package move，而以 adapter 與新介面先切斷：

- generic runtime 不 import Kevin diagnostics。
- generic TacticalAssessment 不 import BotDecision。
- BotDecision adapter 依賴 domain value，不反向讓 domain value依賴 bot。
- SmartOrderPlanner 的 retail-specific decision 保留在 adapter / execution composition。
- StockMarketModel 仍是外層 composition root，避免 runtime 反向持有 model。

## 14. Package and naming plan

這是目標命名，不是本階段立即搬檔案的指令：

    StockMainAction.model.agent.domain
      AgentIdentity, AgentGoal, GoalState, GoalType, GoalProgress
      TacticalBias, TacticalAssessment, RiskAssessment

    StockMainAction.model.agent.policy
      AgentGoalPolicy, AgentTacticalPolicy, AgentRiskPolicy
      AgentCadencePolicy

    StockMainAction.model.agent.runtime
      NamedAgentRuntime, AgentRuntimeContext
      AgentRuntimeContextFactory, ExecutionGateway

    StockMainAction.model.agent.compat
      LegacyActorBinding, NamedAgentAdapter, ActorIdentityResolver
      Kevin-specific adapters and compatibility facades

    StockMainAction.model.strategy
      ExecutionStrategy, ExecutionProposal, OrderIntent
      generic goal-aware execution composition

    StockMainAction.model.bot
      BotDecision, BotStrategy, AdaptiveBotStrategy, SmartOrderPlanner
      retail-only producers and compatibility adapters

Phase2B.4B 使用 wrapper / facade 優先；package move、class rename 與 public API rename 屬 RENAME_LATER，避免在 parity phase 引入大量非必要 diff。

## 15. Execution semantics and cardinality

### 15.1 Urgency / Style

ExecutionUrgency 與 ExecutionStyle 必須是 execution contract 的一部分，而不是 diagnostics labels。保留條件：

- urgency 能影響是否允許 aggressive opportunity、是否立即送出、是否使用較高可成交性。
- style 能影響 OrderType、price offset、quantity ratio、time-in-force 或等價欄位。
- adapter/test 能證明同一個 TacticalAssessment 在不同 urgency/style 下產生不同而可觀察的 OrderIntent semantics。

如果某個 enum value只供日誌顯示，應從該 path 移除，不新增抽象。

### 15.2 1..N intents

ExecutionProposal 已可表示 0..N OrderIntent。Kevin V1 每 tick 多數情況為 0 或 1，但不能把此偶然限制升格成 generic contract。

Market maker 未來需要：

- bid / ask 同時存在。
- quote cancel / replace。
- inventory-aware bilateral execution。
- 可能的 0..N new intents 與 cancellation plan。

因此 Phase2B.4B 只驗證 proposal cardinality 不被破壞，不把 MarketBehavior 硬塞進 Kevin 的 retail execution path。

## 16. Recommended second actor

推薦 Phase2B.4C 的第一個 proof actor 是：

**actor.black_shark_capital / Black Shark Capital**。

理由：

- 它與 Kevin 不同 actor family，能驗證 AgentTacticalPolicy、AgentRiskPolicy、AgentRuntimeContext 是否真的脫離 BotDecision 與 RetailBotConfig。
- 它仍然比 MainForce 與 Alpha Trading 更適合做第一個跨 family proof：不先處理 phase machine、market influence、雙邊 quote replacement。
- 它可以保留 InstitutionalTraderAI 的 legacy delegate，先透過 adapter 接入既有 OrderBook / AccountLedger。

老王是低風險的第二個 retail candidate，但若先選老王，測試可能只證明 Retail → Retail 泛化，無法及早暴露 institutional sizing、cadence 與 risk boundary 的問題。

選 Black Shark 不代表本階段已實作它；Phase2B.4A 只做選擇與 adapter shape 設計。

## 17. Migration strategy comparison

| Strategy | 內容 | 優點 | 風險 | 評價 |
|---|---|---|---|---|
| A：big-bang runtime | 一次把六名 actor換成 NamedAgentRuntime | 文件與類別較快集中 | behavior drift、OrderBook/account regression、rollback困難 | REJECT |
| B：Kevin → institutional → retail → special actors | 先 Kevin parity，再 Black Shark/永盛，再老王，最後 MainForce/MM | 先驗證跨 family，風險有階梯 | 需維持多種 compatibility seam | ACCEPT |
| C：retail family first | Kevin → 老王 → 其他 retail，再 institutional | implementation 最快 | 容易把 retail assumptions 偽裝成 generic，晚才發現 MM/MainForce 不相容 | CONDITIONAL |

推薦 B 的 strangler 版本：

1. 2B.4B：只抽 Kevin generic runtime，zero intended behavior change。
2. 2B.4C：Black Shark adapter proof；先不修改其他 actors。
3. 後續：永盛與老王依測試結果決定順序。
4. 再後：林國雄先拆 phase / market-influence responsibilities。
5. 最後：Alpha Trading 以 bilateral quote / 0..N / cancel-replace contract 接入。

## 18. Actor-specific migration hazards

### 林國雄 / MainForce

MainForceStrategyWithOrderBook 目前把 phase machine、story intent、manual phase control、timing/cooldown、direct OrderBook order submission、Random 與 model reference 混在一起。不能把吸籌／拉抬／出貨直接當作 BUILD_POSITION／REDUCE_POSITION Goal，也不能先把 phase enum 改名成 Strategy。

安全順序應是：

1. 把 public market influence 與 private phase intent 分開。
2. 把 direct OrderBook submit 改成受控 OrderIntent / influence command boundary。
3. 為 phase transition 建立 deterministic state evidence。
4. 再判斷哪些 phase 是 Goal、哪些是 Tactical、哪些是 execution style。

風險等級：HIGH。

### Alpha Trading / Market Maker

MarketBehavior 是雙邊流動性與 inventory/spread 行為，不是單一 BUY/SELL direction。它需要同時管理 bid、ask、撤單與 replace，並可能每次產生 0..N intents。若沿用 Kevin 的單方向 Goal matrix，會產生錯誤的 WAIT/HOLD 語意或破壞 quote continuity。

風險等級：HIGH。Alpha 應最後接入，且需先定義 QuotePlan 或等價 execution capability，不在 Phase2B.4A 偷渡。

### Institutional actors

InstitutionalTraderAI 具備不同 position scale、cooldown、risk threshold 與 legacy direct order assumptions。它比 MainForce/MM 容易包裝，但不能直接重用 RetailBotConfig、BotRiskManager constants、BREAKOUT_SCOUT personality 或 Kevin cadence。

Black Shark 是最適合的第一個非-retail proof；永盛可在同一 institutional adapter family 上驗證第二種 tactical style。

風險等級：MEDIUM（Black Shark first proof）；若直接同時泛化兩名 institutional actor，風險升為 HIGH。

## 19. Phase2B.4B implementation boundary

Phase2B.4B 的 objective：

> 將 Kevin 已驗證的 Goal-aware orchestration 抽成最小 named-agent runtime seam，在不改變 Kevin V1 行為的前提下，讓下一名非-retail actor可以透過 policy adapter 接入。

允許：

- 新增 AgentRuntimeContext immutable wrapper。
- 新增 AgentGoalPolicy / AgentTacticalPolicy / AgentRiskPolicy 的最小 ports。
- 新增薄的 NamedAgentRuntime。
- 將 KevinGoalCoordinator 保留為 facade / compatibility bridge。
- 將 canonical pause interval evidence 抽成 diagnostics/test boundary。
- 加入 generic contract tests 與 Kevin parity tests。
- 只在 Kevin opt-in mode wiring 新 runtime。

禁止：

- Black Shark、老王、永盛、林國雄、Alpha Trading 接入。
- Phase2C、Belief、Memory、Relationship。
- 新增 GoalType 或新 fallback Goal。
- 變更 Global default。
- 改寫 OrderBook、AccountLedger、UserAccount truth model。
- 把 BotDecision 變 canonical domain model。
- 把 Kevin cadence constants 變 global defaults。
- 修改歷史 goldens 以掩蓋 drift。

## 20. Phase2B.4B step plan

### Step 0：baseline and freeze check

- 保存 dirty worktree 狀態，不清理使用者變更。
- 執行 Kevin V1 contract tests 與 baseline full suite。
- 確認 Global LEGACY、Kevin V2、Phase2C NOT_STARTED。

### Step 1：context seam

- 建立 AgentRuntimeContext / factory。
- 只由 MarketSnapshot、AccountSnapshot、settled holdings、own order summary 與 public event 建構。
- 保留 ExecutionContext；不直接將 retail fields 提升成 generic fields。

### Step 2：policy ports

- AgentGoalPolicy：以 adapter 包住 LegacyKevinGoalPolicy / coordinator lifecycle。
- AgentTacticalPolicy：以 adapter 包住 BotStrategy + LegacyBotDecisionTacticalAdapter。
- AgentRiskPolicy：以 adapter 包住 RiskRecoveryPolicy。
- AgentCadencePolicy 暫不實作 global default；保留 KevinCadencePolicy 與 opt-in hook。

### Step 3：thin runtime

- 抽出 NamedAgentRuntime 的 orchestration。
- KevinGoalCoordinator 保留 public compatibility API。
- 確保每 tick source 只呼叫一次，並維持原 RNG / random child creation order。

### Step 4：execution boundary

- 使用既有 ExecutionStrategy / ExecutionProposal。
- 將 RetailBotConfig、BotRiskManager、SmartOrderPlanner 的 retail assumptions 留在 Kevin composition。
- 只有實際影響 OrderIntent semantics 的 urgency/style mapping 才進 generic path。

### Step 5：Kevin-only wiring

- StockMarketModel 只對 Kevin 的 Phase2B.2 goal-aware mode 接入新 runtime。
- Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三個 rollback modes 全部保留。
- 其他 Retail 與五名重要 actor保持現行 path。

### Step 6：parity and invariant verification

- fixed-seed fingerprint、state fingerprint、Goal lifecycle、WAIT/HOLD、pause/resume、cadence、rollback。
- OrderBook / AccountLedger / price / identity / settled-only progress regression。
- 任何 intended behavior difference 都阻斷 merge。

### File-by-file Change Plan for Phase2B.4B

| File / class | 預定處理 | 明確限制 |
|---|---|---|
| model/agent/NamedAgentRuntime.java | 新增薄的 Kevin-capable orchestration root | 不持有 Trader、Account、Portfolio、OrderBook |
| model/agent/AgentRuntimeContext.java | 新增 immutable runtime context / factory output | 只含 own state 與 public observation，不含 mutable model reference |
| model/agent/policy/AgentGoalPolicy.java | 新增最小 Goal lifecycle port 或等價 adapter seam | 不新增 GoalType，不取代 AgentGoal value object |
| model/agent/policy/AgentTacticalPolicy.java | 新增 tactical policy port | output 是 TacticalAssessment，不是 BotDecision |
| model/agent/policy/AgentRiskPolicy.java | 新增 risk policy port | 只回傳 RiskAssessment/evidence，不直接 submit order |
| model/agent/KevinGoalCoordinator.java | 保留相容 facade，逐步委派 NamedAgentRuntime | 三種 rollback mode、Kevin V2 與 public compatibility API 不變 |
| model/strategy/ExecutionContext.java | 以 wrapper/factory抽出 generic subset | 不把 retail fields 偷升格成 AgentContext |
| model/strategy/ExecutionProposal.java | 保留 semantics，補 generic contract tests | WAIT/HOLD zero-intent、0..N cardinality 不變 |
| model/strategy/GoalAwareRetailExecutionStrategy.java | 將 generic goal-aware組合與 retail mapping切出 seam | Kevin parity期保留 retail class 與既有 output |
| model/strategy/LegacyBotDecisionTacticalAdapter.java | 作為 legacy tactical boundary | 不讓 generic policy直接依賴 BotDecision |
| model/agent/RiskRecoveryPolicy.java | 以 AgentRiskPolicy adapter 包裝 | PAUSED、bounded maintenance、max-pause fallback 不改語意 |
| model/agent/KevinCadencePolicy.java | 只保留 Kevin implementation | 2/3/3 不提升為 global default |
| model/StockMarketModel.java | 只增加 Kevin goal-aware runtime wiring | Global LEGACY、其他 actors、tick ordering不變 |
| model/core/OrderBook.java | 不修改 matcher | invariant regression only |
| model/account/AccountLedger.java、UserAccount | 不修改 truth owner | 所有成交仍走既有 settlement |
| src/test/java/StockMainAction/model/agent/runtime | 新增 generic contract tests | 不使用 production Random 以外的 architecture draw |
| src/test/java/StockMainAction/model/agent/Kevin* | 新增 parity / rollback assertions | 不更新 historical golden 來掩蓋 drift |

### Phase2B.2 Implementation Scope carried forward

Phase2B.2 的已驗證範圍仍是 Kevin-only：Goal + TacticalAssessment + RiskRecoveryPolicy → GoalAwareRetailExecutionStrategy → ExecutionProposal → OrderIntent，使用既有 RetailInvestorAI、UserAccount、AccountLedger、OrderBook 與 RNG。Phase2B.4B 只能抽取這條已驗證 path 的責任邊界；不能把 Phase2B.2 的 Kevin assumptions 宣稱為所有 named actor 的 domain truth。

## 21. Test plan

### 21.1 Generic contract tests

- AgentRuntimeContext 不包含 mutable model/account/orderbook references。
- AgentGoal 與 progress 不會由 unfilled proposal 或 open order直接完成。
- TacticalAssessment mapping：BUY / SELL / HOLD / null、confidence、quantity、risk disposition。
- WAIT 與 HOLD 都不產生 intent，但原因與 transition 不混淆。
- BUILD_POSITION + normal BEARISH = WAIT。
- REDUCE_POSITION + normal BULLISH = WAIT。
- risk pause 時 original Goal 維持 PAUSED。
- recovery 必須滿足 exposure、open-order、hysteresis、stable tick 條件後才能 resume。
- max-pause 只產生 fallback diagnostics，不 resume、不 reverse、不 create new Goal。
- ExecutionProposal 支援 0..N；不因 Kevin 多數為 0/1 而限制 cardinality。

### 21.2 Kevin parity tests

- V2 2/3/3 cadence。
- accepted/rejected/recheck/cooldown sequence。
- Goal completion 僅使用 settled holdings。
- identical fixed seed 下 tactical / proposal / order / settlement trace一致。
- no additional Random draw from adapter、diagnostics 或 canonical trace。
- Legacy、Phase2B compatibility、Phase2B.2 goal-aware rollback。
- existing 319/0/0/2 baseline 不變。

### 21.3 Integration invariants

- OrderBook 仍是唯一 matcher。
- 所有成交仍經既有 AccountLedger/UserAccount。
- Price 只有 Trade/fill 能改變。
- actor.kevin delegate identity 不變。
- 不新增 Trader、Account、Portfolio。
- private state 不出現在 formal UI projection。

### 21.4 Long-run scope

Phase2B.4A 不執行 Phase2B.3 的正式 4×1500 + 5000 activation gate。Phase2B.4B 可以新增 canonical trace 與 rerunnable support tests，但正式 activation campaign、second actor long-run、golden update 留給其明確 phase。

## 22. Parity oracle and rollback

Parity oracle 的優先序：

1. OrderBook / account invariants。
2. accepted order / fill / settlement 結果。
3. Goal lifecycle、WAIT/HOLD、risk pause interval。
4. tactical/proposal traces。
5. RNG/fingerprint 與歷史 goldens。

任何 trace metadata 的差異若不影響 state，仍需標記為 intentional 或修正；不得直接更新 golden。

三種 rollback mode：

| Mode | 用途 | 預設 |
|---|---|---|
| LEGACY | 原 Retail BotDecision / direct compatibility path | Global default |
| PHASE2B_COMPATIBILITY | 已有 Goal compatibility，但保留 legacy decision semantics | Kevin opt-in |
| PHASE2B2_GOAL_AWARE | Goal + TacticalAssessment + Risk → ExecutionProposal | Kevin explicit opt-in |

Phase2B.4B 的 runtime extraction 不是第四種對外 behavior mode；它只替換 2B2 goal-aware mode 內部 composition，並保留上述三個 external rollback choices。

## 23. Risk register

| Risk | Likelihood | Impact | Mitigation |
|---|---:|---:|---|
| 過度泛化，抽象只適用 Kevin | Medium | High | 先做 contract ports，第二 actor proof 前不擴 GoalType |
| Kevin V1 drift | Medium | High | fixed-seed parity、golden 不更新、single source call assertion |
| BotDecision 洩漏到 generic runtime | High | High | TacticalAssessment + explicit legacy adapter |
| Retail quantity/risk 洩漏 | High | High | SmartOrderPlanner/BotRiskManager 留在 retail composition |
| StockMarketModel coupling 未下降 | High | High | thin runtime + composition root only |
| 新增 RNG 改變歷史行為 | Medium | High | 不新增 random；保留 construction order |
| 重複 Account/Portfolio truth | Low | High | identity/cardinality/invariant tests |
| private policy state 進 UI | Medium | High | typed projection boundary + UI regression |
| GoalType explosion | Medium | Medium | 2B.4A 不加 PROVIDE_LIQUIDITY / EXIT 等 type |
| MainForce direct order bypass | High | High | deferred，先拆 phase/influence |
| Market maker 0..N / quote replace 不相容 | High | High | Alpha last，支援 future QuotePlan |
| canonical pause trace 被誤當 domain state | Medium | Medium | runtime diagnostics only，不能寫 Goal/account |

## 24. Definition of Done for Phase2B.4A plan

- 已產出本 architecture plan 與 implementation report。
- 已對 current classes 做 KEEP / GENERALIZE / WRAP / EXTRACT_INTERFACE / RENAME_LATER / DEFER classification。
- 已明確指定 NamedAgentRuntime、AgentRuntimeContext 與 policy boundaries。
- 已說明 Goal/Tactical/Risk/Cadence/Execution 的 owner、input、output 與禁止耦合。
- 已說明 WAIT/HOLD、risk recovery、max-pause fallback 與 0..N intent semantics。
- 已推薦一名非-retail second actor，並說明為何不是只選老王。
- 已分析 MainForce、Market Maker、Institutional 的 migration hazard。
- 已定義 Kevin parity、rollback 與 invariants。
- 已明確 Phase2B.4B scope 與 Phase2C out of scope。
- 已執行 Maven test；未因本計畫修改 production Java。

## 25. Final architecture decisions

1. Recommended runtime owner：NamedAgentRuntime，薄 orchestration root，不是 state mega-object。
2. Agent context：YES，名稱為 AgentRuntimeContext；先 wrapper，後續再分 observation/capability。
3. Goal abstraction：AgentGoalPolicy；Kevin policy 先 adapter，Goal value object 已可保留。
4. Tactical abstraction：AgentTacticalPolicy → TacticalAssessment；BotDecision 只在 legacy adapter 邊界存在。
5. Risk abstraction：AgentRiskPolicy → RiskAssessment；RiskRecoveryPolicy 先保留 Kevin implementation。
6. Cadence abstraction：AgentCadencePolicy 是未來 boundary；KevinCadencePolicy 先保持 actor-specific。
7. Execution abstraction：沿用 ExecutionStrategy / ExecutionProposal，不新增同義 AgentExecutionStrategy interface。
8. Recommended second actor：actor.black_shark_capital。
9. MainForce risk = HIGH；Market Maker risk = HIGH；Institutional first proof risk = MEDIUM。
10. Phase2B.4B = READY for controlled Kevin parity extraction only。
11. Phase2C = NOT_STARTED。

## 26. Phase2B.4B implementation result (2026-09-12)

本節是 Phase2B.4B 的實作結果，保留前述 Phase2B.4A 的架構決策與限制，不把規劃文字改寫成事後設計。

### Result

- **Phase2B.4B = COMPLETE — Kevin parity extraction PASS。**
- `NamedAgentRuntime` 已成為薄 orchestration seam；`KevinGoalCoordinator` 保留為 public compatibility facade。
- `AgentRuntimeContext`、`AgentGoalPolicy`、`AgentTacticalPolicy`、`AgentRiskPolicy` 與 `RiskAssessment` 已建立。
- Kevin 使用 `KevinGoalPolicyAdapter`、`KevinTacticalPolicyAdapter`、`KevinRiskPolicyAdapter`；Kevin cadence 與 diagnostics 由 `KevinRuntimeSupport` 留在 actor-specific boundary。
- Generic runtime 不直接依賴 `BotDecision`、`KevinCadencePolicy`、`KevinGoalDiagnostics` 或 `KevinActionabilityTrace`；legacy tactical DTO 只在 Kevin adapter／support 邊界正規化或重建。
- `ExecutionContext` 沒有被 rename；既有 `ExecutionStrategy`／`ExecutionProposal`／`OrderIntent` execution boundary 保留，且 proposal 仍支援 `0..N` intents。
- 沒有新增 Trader、Account、Portfolio、OrderBook、AccountLedger 或第二名 actor；沒有進入 Phase2C。

### Runtime and parity evidence

實際 path 為：

```text
StockMarketModel
  -> KevinGoalCoordinator facade
       -> NamedAgentRuntime
            -> AgentGoalPolicy
            -> AgentTacticalPolicy -> TacticalAssessment
            -> AgentRiskPolicy -> RiskAssessment
            -> GoalAwareRetailExecutionStrategy
            -> ExecutionProposal -> existing OrderIntent / execution path
```

`WAIT`、`HOLD`、Goal lifecycle、bounded risk pause、Kevin V2 cadence、settled-only progress 與三種 rollback mode 均由 existing regression／contract controls 驗證。固定 seed 42 的 V6 historical controls 仍為 `trace=05cda0f20a54218c`、`state=277d5c34fca33bdb`、`source=1053`；未更新任何 golden。完整 evidence 見 `docs/implementation/phase-2b4b-generic-runtime-kevin-parity-report.md`。

本階段沒有新增 Phase2B.3 activation campaign；既有 regression test 仍可能輸出 activation／long-run diagnostics，但 gate 維持 deferred 或未啟動的既有語意。

### Current status after implementation

- Global default：`LEGACY`。
- Kevin V1：frozen V2，未回歸。
- External modes：`LEGACY`、`PHASE2B_COMPATIBILITY`、`PHASE2B2_GOAL_AWARE`，沒有增加第四種 mode。
- Phase2B.4C：僅在本階段 parity evidence 完整後 **READY for later planning**；不在本階段接入 Black Shark。
- Phase2C：`NOT_STARTED`。
