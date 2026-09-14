# Phase 2B.4A — Generalized Named-Agent Runtime Architecture Plan Report

本報告是架構規劃交付物，不是 production implementation report。Phase2B.4A 的工作結果是定義可安全抽取的 runtime boundary，不是把 runtime 已經泛化完成。

## 1. Phase2B.4A status

**PASS — architecture planning complete；implementation 尚未開始。**

本階段沒有修改 Java production code，沒有接入第二名 actor，沒有修改 Kevin V1 行為，也沒有開始 Phase2C。

## 2. Generalized Runtime Extraction Ready

**YES，但僅代表 READY FOR CONTROLLED PHASE2B.4B KEVIN-PARITY EXTRACTION。**

目前的證據足以支持先抽出 context、policy ports 與 thin runtime facade；不足以支持六名 actor 一次切換或宣稱 generic runtime 已完成。第二名 actor proof 必須等 Phase2B.4B parity PASS 後另行執行。

## 3. Actual files/classes audited

主要 production classes：

- model.agent：ImportantActorRegistry、LegacyActorBinding、ImportantActorBinder、NamedAgentAdapter、ActorIdentityResolver、AgentIdentity、AgentGoal、GoalState、GoalType、GoalProgress、GoalProgressEvaluator、GoalDirectionCompatibility、KevinGoalCoordinator、RiskRecoveryPolicy、RiskPauseInterval、KevinCadencePolicy、KevinCadenceProfile、KevinCadenceTrace。
- model.strategy：ExecutionContext、ExecutionProposal、ExecutionStrategy、ExecutionUrgency、ExecutionStyle、TacticalBias、TacticalAssessment、LegacyBotDecisionTacticalAdapter、GoalAwareRetailExecutionStrategy、LegacyRetailExecutionStrategy、BotDecisionToOrderIntentAdapter、OrderIntent。
- model.bot：BotDecision、BotStrategy、AdaptiveBotStrategy、RegimeAwareBotStrategy、BotRiskManager、SmartOrderPlanner、BotPersonality。
- model：RetailInvestorAI、InstitutionalTraderAI、MarketBehavior、MainForceStrategyWithOrderBook、StockMarketModel。

主要文件：

- StockMainAction/src/main/java/StockMainAction/model/agent/ImportantActorRegistry.java
- StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java
- StockMainAction/src/main/java/StockMainAction/model/strategy/GoalAwareRetailExecutionStrategy.java
- StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java
- docs/architecture/migration-plan.md

## 4. Current runtime truth

### 4.1 Identity

ImportantActorRegistry 是六名重要角色的 stable identity source；ImportantActorBinder 只綁定已建立的 legacy delegate；NamedAgentAdapter 不實作第二個 Trader，也不持有第二個 Account。

### 4.2 Kevin

KevinGoalCoordinator 同時編排 Goal、tactical adapter、risk recovery、cadence、execution strategy 與 settlement callback。真正的 matching、成交、帳務與 price mutation 仍由既有 pipeline 完成。

### 4.3 Other actors

MainForceStrategyWithOrderBook、InstitutionalTraderAI 與 MarketBehavior 仍是各自的 legacy direct behavior，沒有被 Phase2B Kevin runtime 泛化。這是目前正確狀態，不能在本階段假設它們已符合 AgentGoalPolicy。

## 5. Kevin V1 frozen contract

- V1 decision = ACCEPTED。
- Accepted profile = Kevin cadence V2。
- Tactical re-check = 2 ticks。
- Trade cooldown fallback = 3 ticks。
- Rejection backoff = 3 ticks。
- Global default = LEGACY。
- Phase2B = COMPLETE。
- Phase2C = NOT_STARTED。
- baseline full suite = 319 tests / 0 failures / 0 errors / 2 skipped。

Phase2B.4B 必須把上述項目當 parity oracle，不得以抽象重構為理由更新 historical golden。

## 6. Current StockMarketModel coupling

**HIGH。**

StockMarketModel 目前同時負責 simulation tick ordering、market makers、noise、institutional、retail、MainForce、OrderBook settlement、transaction attribution、analysis/listeners、UI-facing notifications、Kevin feature flags、identity binding 與 runtime initialization。它適合作為暫時 composition root，不適合作為未來每名 actor 的 policy owner。

Phase2B.4B 只能把 actor-specific composition 移到 NamedAgentRuntime factory / facade；不能在同一階段重寫 market tick。

## 7. Classification matrix

| 類型 | Classes / components | 決策 |
|---|---|---|
| KEEP | AgentIdentity、AgentGoal、GoalState、GoalProgress、GoalProgressEvaluator、TacticalBias、TacticalAssessment、ExecutionProposal、ExecutionStrategy、OrderIntent | 已有穩定 domain value / port；先保留 API |
| GENERALIZE | ExecutionContext 的 generic subset、Goal-aware composition、identity registry future cardinality | 先以 wrapper / adapter 漸進，避免大搬家 |
| WRAP | KevinGoalCoordinator、RiskRecoveryPolicy、BotStrategy、SmartOrderPlanner、Retail execution path | 保留現行行為，將共通 boundary 包住 |
| EXTRACT_INTERFACE | AgentGoalPolicy、AgentTacticalPolicy、AgentRiskPolicy、未來 AgentCadencePolicy、ExecutionGateway | 只抽真正會由不同 actor提供的 volatility boundary |
| RENAME_LATER | package move、AgentRuntimeContext factory naming、generic strategy class naming | 在 Kevin parity完成前避免 public API / package churn |
| DEFER | MainForce、MarketBehavior、InstitutionalTraderAI 的全面 runtime migration、Belief/Memory/Relationship | 需要各自 domain analysis，不屬 2B.4A |

## 8. Recommended Runtime Owner

**NamedAgentRuntime。**

它是每名 named actor 的薄 orchestrator，負責呼叫 policy、組合 proposal、推進 lifecycle 與回傳 settlement evidence。它不是：

- Trader。
- Account / Portfolio。
- OrderBook。
- SmartOrderPlanner 的替代品。
- 把 Goal、Tactical、Risk、Memory、Relationship 全部塞入的 God object。

KevinGoalCoordinator 應在 Phase2B.4B 暫時保留為 public compatibility facade，內部逐步委派給 NamedAgentRuntime。

## 9. AgentRuntimeContext

**I. AgentContext = YES。推薦名稱：AgentRuntimeContext。**

它應是 immutable context，內容只包括：

- actor identity。
- public MarketSnapshot / future MarketObservation。
- own AccountSnapshot、settled holdings、own open orders。
- public event/news effects。
- tick / trading-day context。
- read-only policy configuration。

它不包含 mutable StockMarketModel、OrderBook、AccountLedger、UI component 或其他 actor 的 private state。

目前 ExecutionContext 仍是 Retail / Kevin-shaped execution input，因此不得直接當成新的 generic AgentContext；Phase2B.4B 應透過 wrapper 或 factory 把 generic subset抽出。

## 10. Goal abstraction

**D. AgentGoalPolicy。**

AgentGoalPolicy 只負責 actor-scoped Goal lifecycle：propose/retain/pause/resume/complete，以及以 settled progress 驗證完成。AgentGoal value object 已經適合保留為 generic domain value。

不在本階段拆出新 GoalType，也不把 EXIT、FORCED_EXIT、PANIC_SELL 加入 fallback。BUILD_POSITION / REDUCE_POSITION 的 Kevin semantics 由 Kevin adapter 保留。

## 11. Tactical abstraction

**E. AgentTacticalPolicy → TacticalAssessment。**

TacticalAssessment 是 canonical normalized value；BotDecision 是 legacy source DTO。兩者關係固定為：

    BotDecision
      -> LegacyBotDecisionTacticalAdapter
      -> TacticalAssessment
      -> AgentTacticalPolicy consumer

未來 Institutional / MainForce / MarketMaker policy 可以直接產生 TacticalAssessment 或其他具體 tactical value，但不應依賴 BotDecision。

## 12. Risk abstraction

**F. AgentRiskPolicy → RiskAssessment；目前 implementation 保留 RiskRecoveryPolicy。**

Risk policy 只能計算 risk disposition、recovery evidence 與 bounded defensive requirement，不直接寫帳戶、不直接 submit order。RiskRecoveryPolicy 的 stable ticks、hysteresis、exposure、open-order obstruction 與 max-pause fallback 都是可測試的 policy evidence，但目前其 default/legacy input仍是 Kevin/retail shaped。

## 13. Cadence abstraction

**G. AgentCadencePolicy 是未來 boundary；KevinCadencePolicy 現在保留 actor-specific。**

2B.4A 不把 2/3/3 變成 global cadence。Cadence abstraction 只有在第二 actor證明 tactical re-check、accepted cooldown、rejection backoff 的 lifecycle 確實共用後，才在 2B.4C 之後落地。

## 14. Execution abstraction

**H. 沿用 ExecutionStrategy / ExecutionProposal；不新增同義 AgentExecutionStrategy interface。**

ExecutionProposal 已能表達 0..N intents、WAIT/HOLD、ALLOWED 與 risk defensive path。generic runtime 應依賴 ExecutionStrategy port；Retail-specific quantity/risk/smart-order mapping 留在 Kevin composition。

ExecutionUrgency / ExecutionStyle 的判斷：

- 若能實際改變 OrderType、limit offset、quantity、time-in-force、aggressive behavior 或其他可觀察 OrderIntent semantics，保留。
- 若只顯示於 diagnostics/UI，刪除該語境中的 enum依賴。

目前 Kevin path 的 SmartOrderPlanner mapping 屬 execution composition，而不是 generic Goal domain。

## 15. WAIT / HOLD semantics

| Disposition | 意義 | OrderIntent |
|---|---|---:|
| HOLD | 無可執行 proposal、低信心、invalid/no-op、不可執行 | 0 |
| WAIT | Goal 仍有效、tactical assessment 有意義，但市場方向不適合該 Goal | 0 |
| ALLOWED | Goal / tactical / risk相容 | 1..N |
| RISK_OVERRIDE | risk recovery 需要 bounded defensive maintenance | 0..N，仍走既有 gateway |

明確矩陣：

| Goal | Tactical | Risk normal | 結果 |
|---|---|---|---|
| BUILD_POSITION | BULLISH | Yes | ALLOWED |
| BUILD_POSITION | BEARISH | Yes | WAIT |
| REDUCE_POSITION | BEARISH | Yes | ALLOWED |
| REDUCE_POSITION | BULLISH | Yes | WAIT |
| any | NEUTRAL / non-actionable | Yes | HOLD |
| any | any | Defensive / unresolved | RISK_OVERRIDE or HOLD |

這是 GoalAware strategy 自己組合的結果；不是 GoalDirectionCompatibility 把 BLOCKED_BY_GOAL 改名成 WAIT。

## 16. Risk recovery and max-pause semantics

Risk episode：

    ACTIVE
      -> PAUSED
      -> bounded defensive maintenance
      -> stable ticks + exposure/order/hysteresis checks
      -> RESOLVED
      -> resume original Goal

max-pause 未 resolved：

- Goal 仍 PAUSED。
- 維持 defensive maintenance capability。
- 寫入 fallback state/diagnostics。
- 不自動 resume。
- 不自動 reverse BUILD → REDUCE。
- 不建立新 Goal。

Canonical pause interval trace 必須是 diagnostics/test evidence，不是帳務或第二份 Goal truth。應追蹤 agent、goal、pause interval、cause、defensive action、open-order obstruction、exposure、stable ticks、resolved/fallback decision。

## 17. Responsibility table

| Layer | Owns | Reads | Writes | Must not know |
|---|---|---|---|---|
| Identity | stable ID/binding | registry/config | identity metadata | account/trades |
| Runtime | policy composition/lifecycle callbacks | AgentRuntimeContext | runtime state/diagnostics | matching/account mutation |
| Goal | current Goal transition | settled progress/public context | Goal state | OrderBook matching |
| Tactical | actor-specific assessment | permitted observation | assessment value | ledger/order submission |
| Risk | risk/recovery decision | exposure/open orders/market validity | risk evidence | direct submit |
| Execution | proposal/order semantics | goal/tactical/risk/market | proposal value | matching/fill truth |
| Gateway | submit accepted intent | OrderIntent | existing order path | strategy private state |
| OrderBook | matching | orders/stock | fills/matching state | private actor policy |
| Ledger | cash/holdings truth | fills | account journal/snapshot | goal rationale |
| Projection | public UI / sandbox views | approved projection | UI only | private Goal/Tactical/Risk |

## 18. Information boundary

Generic runtime may read own state plus public market evidence；不得讀其他 actor 的 private Goal / Risk / Portfolio / Memory / Relationship。StockMarketModel 不得被當作 shortcut omniscience source。所有 proposal、order、fill、settlement 與 UI projection 仍應維持既有 information boundary。

## 19. Dependency direction

推薦方向：

    domain values
      <- policy ports
      <- named runtime
      <- composition root

    legacy bot/retail/institutional/main-force adapters
      -> policy ports / domain values

    execution port
      -> proposal -> order intent
      -> existing gateway -> OrderBook / AccountLedger

目前 model.agent / model.strategy / model.bot 之間的 cycles 不在 2B.4A 一次搬完，而以 adapter先切斷 generic runtime 對 Kevin diagnostics、BotDecision 與 RetailBotConfig 的反向依賴。

## 20. Package and naming decision

未來 target package 可分為：

- model.agent.domain：identity、goal、tactical、risk values。
- model.agent.policy：goal/tactical/risk/cadence ports。
- model.agent.runtime：NamedAgentRuntime、AgentRuntimeContext、factory、gateway。
- model.agent.compat：legacy binding、Kevin facade、legacy adapters。
- model.strategy：ExecutionStrategy、ExecutionProposal、OrderIntent 與 generic execution composition。
- model.bot：legacy retail producer 與 SmartOrderPlanner。

本階段不進行大規模 rename / package move；這些列為 RENAME_LATER。

## 21. Recommended second actor

**M. Recommended second actor：actor.black_shark_capital / Black Shark Capital。**

**N. 一句話原因：它能在不先承擔 MainForce phase machine 或 Market Maker bilateral quote complexity 的情況下，最早驗證 runtime 是否真的脫離 Kevin/Retail assumptions。**

老王的實作成本較低，但只驗證 Retail → Retail；Black Shark 可以測出 TacticalAssessment、RiskPolicy、cadence 與 execution context 是否真正具備 cross-family boundary。

## 22. Migration strategies

| Strategy | 評估 |
|---|---|
| A big-bang | REJECT：rollback與behavior drift風險不可接受 |
| B Kevin → institutional → retail → special | RECOMMENDED：先 parity，再用 Black Shark 做 cross-family proof |
| C Kevin → Lao Wang → retail first | CONDITIONAL：成本較低，但不能作為 generic runtime 完整性證據 |

後續順序建議為 Kevin parity → Black Shark → 永盛/老王 → 林國雄 → Alpha Trading。每個新 actor 都必須在前一個 actor 的 invariants 與 rollback PASS 後才能開始。

## 23. MainForce / Market Maker / Institutional migration risk

**O. MainForce Migration Risk：HIGH。**  
phase、story、manual control、timing、direct OrderBook 與 market influence混合，不能直接映射成 Goal + directional TacticalAssessment。

**P. Market Maker Migration Risk：HIGH。**  
需要 bilateral quote、spread/inventory、cancel-replace 與 0..N execution plan，不能沿用 Kevin 單方向 Goal matrix。

**Q. Institutional Migration Risk：MEDIUM。**  
可透過 legacy adapter 接入，但 sizing、risk threshold、cooldown 與 direct order assumptions 不得重用 retail defaults；Black Shark 是可控的第一個 proof。

## 24. Phase2B.4B parity strategy

**R. Kevin Parity Strategy：先以 immutable context 與 adapter 抽出薄 NamedAgentRuntime，只替換 Kevin Phase2B.2 goal-aware mode 的內部 composition，並用 fixed-seed state/order/settlement/Goal/cadence fingerprints 與既有 319/0/0/2 baseline 證明 zero intended behavior change。**

沒有 parity PASS 就不接第二名 actor、不更新 golden、不改 Global default。

## 25. Phase2B.4B readiness

**S. Phase2B.4B：READY。**

READY 的範圍是受控的 Kevin parity extraction；不是所有 actors 的 generalized runtime activation。下一階段應先建立 tests 與 facade，讓 rollback 可以在同一個 task 內切回原 KevinGoalCoordinator。

## 25.1 File-by-file Change Plan for Phase2B.4B

| File / class | planned change | behavior guard |
|---|---|---|
| model/agent/NamedAgentRuntime.java | 新增薄的 per-agent orchestration root | 不持有 Trader、Account、Portfolio、OrderBook |
| model/agent/AgentRuntimeContext.java | 新增 immutable context / factory seam | 只讀 own state + public observation |
| model/agent/policy/AgentGoalPolicy.java | Goal lifecycle port / Kevin adapter | settled-only progress；不新增 GoalType |
| model/agent/policy/AgentTacticalPolicy.java | TacticalAssessment producer port | generic runtime不直接依賴 BotDecision |
| model/agent/policy/AgentRiskPolicy.java | RiskAssessment / recovery port | policy不直接 submit order |
| model/agent/KevinGoalCoordinator.java | 保留 facade並委派新 runtime | Kevin V2、三種 rollback mode、public API不變 |
| model/strategy/ExecutionContext.java | wrapper/factory抽出 generic subset | 不把 RetailBotConfig偷升格 |
| model/strategy/ExecutionProposal.java | 保留既有 proposal semantics並補 contract tests | WAIT/HOLD zero-intent、0..N不變 |
| model/strategy/GoalAwareRetailExecutionStrategy.java | 切出 generic composition seam | Kevin parity期間 output不變 |
| model/StockMarketModel.java | 只接 Kevin goal-aware runtime wiring | Global LEGACY、其他 actors、tick order不變 |
| model/core/OrderBook.java | 不修改 | 只做 sole matcher regression |
| model/account/AccountLedger.java、UserAccount | 不修改 | 只做 accounting truth regression |
| src/test/.../model/agent/runtime | 新增 generic contract tests | 不新增 architecture/diagnostic Random draw |
| src/test/.../model/agent/Kevin* | 新增 fixed-seed / rollback parity | 不更新 golden掩蓋 drift |

### Phase2B.2 implementation scope carried forward

Phase2B.2 已驗證的是 Kevin-only vertical slice：Goal + TacticalAssessment + RiskRecoveryPolicy → GoalAwareRetailExecutionStrategy → ExecutionProposal → OrderIntent，並沿用既有 RetailInvestorAI、UserAccount、AccountLedger、OrderBook 與 RNG。Phase2B.4B 只能抽取此 path 的邊界，不能把它直接宣稱為六名 actor 的共同 behavior。

## 26. Test plan

### Generic contract

- context immutable / no mutable owner references。
- AgentGoal / GoalProgress settled-only。
- TacticalAssessment legacy adapter mapping。
- WAIT/HOLD zero-intent semantics。
- BUILD + BEARISH = WAIT；REDUCE + BULLISH = WAIT。
- risk pause / bounded maintenance / stable ticks / hysteresis。
- max-pause fallback no resume/no reverse/no new Goal。
- proposal 0..N cardinality。

### Kevin parity

- V2 cadence 2/3/3。
- fixed-seed tactical/proposal/order/settlement/state fingerprints。
- pause interval canonical trace。
- single source call per tick。
- no extra Random draw。
- three rollback modes。

### Invariants

- OrderBook sole matcher。
- AccountLedger/UserAccount sole writable accounting truth。
- price only from fill。
- stable actor.kevin identity。
- no second Trader/Account/Portfolio。
- no private state in formal UI。

Phase2B.3 formal 4×1500 + 5000 activation gate 不在本階段重新執行；只可建立其所需 diagnostics / canonical trace support。

## 27. Definition of Done

- architecture plan 已完成並存檔。
- classification matrix 已完成。
- runtime owner 與 AgentContext 已決定。
- Goal/Tactical/Risk/Cadence/Execution boundaries 已決定。
- WAIT/HOLD、risk recovery、max-pause、0..N 已記錄。
- second actor 已推薦並有 evidence-based reason。
- 三種 rollback、Kevin parity、invariants、information boundary 已定義。
- migration-plan.md 已新增 Phase2B.4A planned architecture，未標示 implementation complete。
- Java production code 未修改。
- Maven test 已重新執行。

## 28. Out of scope

- Phase2B.4B implementation。
- Phase2B.4C second actor integration。
- Phase2C。
- 林國雄、老王、Black Shark、永盛、Alpha Trading 的 production migration。
- Belief / Memory / Relationship。
- 新 GoalType、EXIT / FORCED_EXIT / PANIC_SELL。
- global cadence defaults。
- OrderBook / AccountLedger rewrite。
- UI 顯示 private Goal / Tactical / Risk / pause state。

## 29. Intentional behavior differences

Phase2B.4A 沒有 intentional production behavior difference，因為只建立 architecture plan。Phase2B.4B 的預期 difference 也必須是 NONE；任何 output、order、fill、account、Goal lifecycle、RNG 或 rollback差異都算 parity failure，除非未來另有獨立產品 sign-off。

## 30. Remaining risks

- 現有 GoalAwareRetailExecutionStrategy 仍把 generic decision與Retail execution依賴放在同一類別，Phase2B.4B split時可能出現 package/cycle drift。
- RiskPauseInterval 的目前欄位仍比完整 canonical pause evidence 精簡，需新增 diagnostics contract但不能讓它變第二份 state。
- StockMarketModel coupling 仍高；thin runtime只能降低 actor-specific coupling，不能在一個 phase 解決全部 market orchestration。
- Black Shark proof 尚未執行，因此 cross-family generality 目前仍是 architecture hypothesis。
- Alpha Trading 的 bilateral quote semantics 尚未有 generic execution plan。

## 31. Required result A–W

- A. Phase2B.4A：**PASS**
- B. Generalized Runtime Extraction Ready：**YES（僅 Phase2B.4B Kevin parity extraction）**
- C. Recommended Runtime Owner：**NamedAgentRuntime**
- D. Goal Abstraction：**AgentGoalPolicy**
- E. Tactical Abstraction：**AgentTacticalPolicy → TacticalAssessment**
- F. Risk Abstraction：**AgentRiskPolicy → RiskAssessment；RiskRecoveryPolicy 先作 Kevin implementation**
- G. Cadence Abstraction：**AgentCadencePolicy（planned/later）；KevinCadencePolicy retained**
- H. Execution Abstraction：**既有 ExecutionStrategy / ExecutionProposal；不新增同義 AgentExecutionStrategy**
- I. AgentContext：**YES，AgentRuntimeContext**
- J. Kevin-specific retained：**KevinGoalCoordinator facade、LegacyKevinGoalPolicy、GoalAwareRetailExecutionStrategy（parity期）、LegacyRetailExecutionStrategy、RiskRecoveryPolicy、KevinCadencePolicy/Profile/Trace、KevinActionability/Decision/AcceptedOrder diagnostics、RiskPauseInterval、KevinGoalStrategyMode、Kevin V2 profile與Retail-specific BotRiskManager/SmartOrderPlanner composition**
- K. Components to generalize：**Agent identity/domain values、AgentRuntimeContext、AgentGoalPolicy、AgentTacticalPolicy、AgentRiskPolicy boundary、ExecutionStrategy/ExecutionProposal、ExecutionGateway、GoalProgressEvaluator；legacy BotDecision 只保留 adapter**
- L. StockMarketModel coupling：**HIGH**
- M. Recommended second actor：**actor.black_shark_capital / Black Shark Capital**
- N. Why：**以最低的 special-case complexity 驗證 runtime 是否跨越 Kevin/Retail family。**
- O. MainForce Migration Risk：**HIGH**
- P. Market Maker Migration Risk：**HIGH**
- Q. Institutional Migration Risk：**MEDIUM**
- R. Kevin Parity Strategy：**Kevin-only thin extraction + fixed-seed/state/order/settlement parity，無 intended behavior change。**
- S. Phase2B.4B：**READY**
- T. Maven tests：**PASS — mvn -q test；328 tests / 0 failures / 0 errors / 2 skipped。319/0/0/2 是 Phase2B.3.4 freeze 的歷史 baseline；本次工作樹實際執行數較高，未由本階段新增 Java。**
- U. Global Default：**LEGACY**
- V. Kevin V1：**FROZEN**
- W. Phase2C：**NOT_STARTED**

## 32. Git diff summary

本階段實際新增：

- docs/architecture/generalized-named-agent-runtime-plan.md
- docs/implementation/phase-2b4a-generalized-named-agent-runtime-plan-report.md

本階段實際修改：

- docs/architecture/migration-plan.md：只加入 Phase2B.4A planned architecture section。

本階段沒有修改 StockMainAction Java、test source、pom 或 UI 檔案；工作樹中其他既有 modified/untracked files 屬先前 phases／使用者變更，未在本階段清理或回復。
