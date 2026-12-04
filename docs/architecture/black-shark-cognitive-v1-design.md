# Phase2D.1 — Black Shark Cognitive Reuse Design & Shadow Plan

日期：2026-09-14
狀態：**PASS_DESIGN / READY_FOR_BLACK_SHARK_OBSERVE**
產品範圍：`actor.black_shark_capital`（display identity：外資 1）

本文件是 Phase2D.1 的 architecture／source-audit／reuse-boundary／shadow-plan
文件。它不授權 Black Shark 的 Belief production activation，也不修改目前 Java
production behavior。下一個正式 implementation phase 才能建立 Black Shark 的
observe-only cognition。

## 1. Executive decision

Black Shark 應採用「共用認知基礎、institutional actor-specific interpretation、
existing institutional execution」的 reuse 方案：

```text
public observation
  -> institutional observation adapter
  -> BlackSharkBeliefExtractor
  -> shared bounded ActorBeliefEngine
  -> BlackSharkBeliefGoalInterpreter
  -> institutional Goal decision coordinator / shadow adapter
  -> existing institutional TacticalAssessment
  -> existing institutional RiskAssessment
  -> InstitutionalExecutionStrategy
  -> OrderIntent
  -> Trader gateway
  -> OrderBook
  -> AccountLedger settlement
```

其中 Belief 只准影響 Goal evidence／Goal lifecycle；不得直接產生
`TacticalAction`、`RiskAssessment`、`ExecutionProposal`、`OrderIntent`、`Order`、
`Trade` 或價格。

本 phase 的結論如下：

- 現有 Black Shark `LEGACY`／`CANDIDATE` runtime 保持不變，startup default 仍是
  `LEGACY`。
- `InstitutionalTraderAI`、`InstitutionalRuntime`、`InstitutionalDecisionSource`、
  `InstitutionalLegacyCadenceAdapter`、`InstitutionalRiskPolicyAdapter` 與
  `InstitutionalExecutionStrategy` 是既有可重用的 institutional seams，不應被
  Lao Wang retail execution 取代。
- `ActorBeliefEngine`、immutable Belief value types、`Evidence`、`BeliefView` 與
  observation projection 可重用；但 Black Shark 必須有自己的 observation adapter、
  vocabulary、update policy、extractor、GoalThesis 與 Goal interpreter。
- 目前部分「generic 名稱」的 Goal shadow／diagnostic 類別仍直接依賴 Lao Wang
  型別。它們是 reuse fence，不能在 Black Shark phase 直接 import；必須先做純
  domain extraction 或建立 actor-specific adapter。
- 本 phase 不做 Belief parameter tuning、不做 P&L／ROI gate、不做 Black Shark
  `GOAL_SHADOW` 或 `GOAL_AWARE` production wiring。

## 2. Authoritative baseline and scope guard

本設計以以下現況為 authority：

| 層級 | 現況／依據 |
|---|---|
| Black Shark behavior | `docs/architecture/black-shark-v1-behavior-contract.md`；Phase2B.4C-C 已接受 V1，startup default 為 `LEGACY` |
| Cross-family plan | `docs/architecture/black-shark-cross-family-integration-plan.md`；institutional bridge、temporary Goal mapping、cadence 與 risk boundary |
| Shared runtime | `StockMainAction/src/main/java/StockMainAction/model/InstitutionalRuntime.java`、`model/agent/NamedAgentRuntime.java` |
| Belief foundation | `StockMainAction/src/main/java/StockMainAction/model/belief/` |
| Lao Wang cognitive reference | `LaoWangBeliefRuntime`、`LaoWangBeliefExtractor`、`LaoWangBeliefGoalInterpreter`、`LaoWangGoalDecisionCoordinator`；只作比較，不作 Black Shark implementation dependency |
| Test evidence | `BlackSharkLongRunParityTest`、risk／rollback／runtime／tactical adapter tests，以及完整 Maven baseline |

本 phase in scope：

1. Black Shark 現有 source audit。
2. 共用 Belief infrastructure 與 actor-specific cognition 的責任切分。
3. Black Shark V1 candidate propositions、evidence、GoalThesis 與 Belief→Goal mapping。
4. Tactical／Risk／Execution／Account／OrderBook information boundary。
5. Shadow plan、diagnostics、characterization fixtures、phase compression 與 readiness gate。
6. 架構文件、implementation report 與 roadmap 更新。

本 phase out of scope：

- Black Shark production Belief code、observe-only wiring、Goal shadow 或 Goal-aware activation；
- 任何 Black Shark parameter tuning、P&L optimization 或競賽結果 gate；
- Lao Wang、Kevin、Yongsheng、其他 Retail 或 Institutional actor behavior migration；
- Memory、Relationship、Attention、Career persistence、正式 NPC UI；
- 修改 `OrderBook`、`AccountLedger`／`UserAccount` 或價格形成規則；
- generic named-agent runtime 的大規模重寫。

## 3. Black Shark source audit

### 3.1 Runtime composition

`BlackSharkRuntime` 是 compatibility wrapper，負責將 Black Shark actor、三個
institutional adapters、support 與共享 `InstitutionalRuntime` 組合起來。它沒有
自己的市場、帳戶、撮合或結算真相：

| Source | 實際責任 | Phase2D.1 判定 |
|---|---|---|
| `model/BlackSharkRuntime.java` | Black Shark actor-scoped composition／delegation | 保留；未來只加 actor-local cognitive seam |
| `model/BlackSharkRuntimeMode.java` | `LEGACY`／`CANDIDATE` mode | 保留；Belief mode 不得改成全域 default |
| `model/BlackSharkTacticalPolicyAdapter.java` | institutional tactical adapter 的 Black Shark compatibility name | 保留，未來仍只輸出 TacticalAssessment |
| `model/BlackSharkGoalPolicyAdapter.java` | temporary BUILD／REDUCE Goal bridge | 可作 lifecycle bridge 參考；不能視為正式 institutional thesis |
| `model/BlackSharkRiskPolicyAdapter.java` | institutional quote／resource feasibility adapter | 保留為 Risk authority，不接 Belief pause |
| `model/BlackSharkRuntimeSupport.java` | actor-specific runtime diagnostics／reason mapping | 保留 private boundary |
| `model/InstitutionalRuntime.java` | institutional orchestration、execution result 與 post-settlement callback | 重用，但未來需處理 institutional Goal lifetime gap |
| `model/InstitutionalTraderAI.java` | FOREIGN／TRUST／DEALER profile、actor-owned account／RNG／legacy gateway | Black Shark 使用既有第一個 FOREIGN instance，不建立第二個 actor |

### 3.2 Existing institutional decision path

`InstitutionalDecisionSource` 將現有 `InstitutionalTraderAI.makeDecision()` 的
score、action gate、position cap、resource sizing、order type、quote offset 與
cooldown input 抽成 plan-only `InstitutionalDecision`。它仍使用既有 actor-owned
`Random`，保持 legacy draw order，且不直接改帳戶、委託簿、價格或成交。

`InstitutionalLegacyCadenceAdapter` 仍擁有 FOREIGN 的 cooldown、stale-order gate、
price-distance cancel rule 與相關 draw semantics。這不是 Kevin 的 `2/3/3/50`
cadence，也不是 Lao Wang 的 retail cadence；不得因共用 Belief runtime 而覆寫。

### 3.3 Existing integration call chain

Black Shark candidate 現在的實際鏈如下：

```text
StockMarketModel institutional slot
  -> actor.black_shark_capital route
  -> BlackSharkRuntime.tick
  -> InstitutionalRuntime.tick
  -> NamedAgentRuntime.prepareInstitutional
  -> InstitutionalLegacyCadenceAdapter
  -> InstitutionalDecisionSource
  -> BlackSharkTacticalPolicyAdapter
  -> BlackSharkGoalPolicyAdapter (temporary BUILD/REDUCE)
  -> BlackSharkRiskPolicyAdapter
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> same InstitutionalTraderAI Trader gateway
  -> OrderBook.processOrders
  -> AccountLedger settlement
  -> post-settlement runtime observer
```

`StockMarketModel` 仍在同一個 institutional slot 呼叫 Black Shark candidate，
最後由唯一的 `OrderBook` 撮合。這條鏈的 actor identity、account、portfolio、
transaction journal 與 market price authority 都不能被 cognitive reuse 改寫。

## 4. Existing Goal semantics and lifecycle gap

目前 institutional bridge 使用既有 `GoalType.BUILD_POSITION`／
`GoalType.REDUCE_POSITION`，progress 由 settled holdings／settled account snapshot
計算；pending order 不是 Goal progress，也不是 Goal cognition obstruction。

現有 `NamedAgentRuntime.ensureGoal(...)` 的 institutional path 有兩個 Phase2D.1
必須明確保留的差距：

1. `createAndActivate(...)` 目前會在同一次 prepare cycle 建立並 activate Goal，
   不是 Cognition contract 要求的 `CREATE at T -> activation effective at T+1`。
2. active／paused opposite proposal 目前可 abort 後立即建立並 activate 新 Goal，
   具有 same-tick replacement 風險，不符合未來 Black Shark 應採用的
   `INVALIDATE -> separation -> later CREATE`。

這不是本 phase 的 production bug fix scope；它是 Black Shark shadow／activation
前的 lifecycle adapter gate。未來必須用 institutional actor-specific coordinator
或純 lifecycle adapter 修正，不得把 Lao Wang coordinator 直接掛到 Black Shark。

Phase2D future lifecycle contract：

- completion-first；settled progress only；completed 不得被同 tick invalidate；
- CREATE proposal 在 T 產生，actual Goal／execution eligibility 於 T+1；
- no same-tick opposite Goal；cross-direction stabilization 由 Black Shark 自己的
  policy 定義，不能未經 characterization 借用 Lao Wang 的 `3/8`；
- PAUSE 只能由 Risk policy 產生；Belief 可在 pause 期間更新，但不能 pause risk；
- PAUSE／RESUME 不新增 Goal ID，KEEP 不重寫 activation tick；
- open order 是 execution pressure，不是 Goal contradiction；
- max-pause 若需要，採 bounded defensive maintenance + explicit diagnostics，
  不新增 EXIT／PANIC／FORCED_SELL GoalType。

## 5. Institutional character profile

下列是由既有 `InstitutionalTraderAI.Type.FOREIGN`、decision source、cadence、
quote risk 與 Black Shark binding 推出的 **設計 inference**，不是新增已實作行為：

- Black Shark 是 institutional foreign-capital participant，關注趨勢延續、公開流量、
  可承受的執行容量與 inventory distribution。
- 它的行動應具有較明確的 size／capacity／liquidity 條件，而非 Lao Wang 的
  contrarian thesis 與 retail-level pressure interpretation。
- 它會承受可觀測的 market-impact／quote-quality trade-off：同一方向不代表可以
  以任意數量、任意價格、任意時點成交。
- cooldown、stale cancellation、event activity、FOREIGN cap 與 quote/resource
  feasibility 是已有 character，不得被認知層吞掉。
- 它仍可判斷錯誤；Belief 只能形成錯誤或不完整的 institutional thesis，不能透過
  hidden future truth 自動修正。

## 6. Observable information boundary

Black Shark 的 future observation adapter 只能把下列資料組成 immutable
`ActorObservation`／`Evidence`：

### 6.1 Public market

- current／last public price、SMA、RSI、volatility、trend、MACD、stochastic、VWAP；
- candle score／label、last trade volume、average volume；
- derived public return／trend persistence（只能由已觀察 tick 的 public data 推導）。

### 6.2 Public order book and trade flow

- best bid／ask、aggregate bid／ask volume、public depth／levels；
- spread、depth imbalance、last public flow bias；
- 不提供其他 actor 的 individual order owner、private order id 或 private strategy。

### 6.3 Public event/news

- 對 Black Shark 有公開可見性的 event effect、event activity、public news category；
- 不提供 future event、未公布事件或 debug truth。

### 6.4 Own state

- 自己的 available／frozen cash、settled／available／frozen shares；
- 自己的 bounded working-order summary、own execution／fill projection；
- own exposure、capacity、pending pressure 的 primitive snapshot。

`InstitutionalRuntimeInput` 目前刻意沒有 Goal state；future cognitive adapter 也應
維持 Goal／Belief private state 與 public observation 分離，僅由 actor-local runtime
在合法階段組合 immutable context。

## 7. Forbidden information

以下資料不得進入 Black Shark observation、Belief extractor、Goal interpreter 或
正式 UI projection：

- future price、future trade、future event 或 hindsight outcome；
- market engine debug truth、完整 global account registry、其他 actor private Goal／
  Belief／Memory／Relationship／Portfolio；
- 其他 actor 的 raw order owner／private intent；
- 未送出的其他 actor OrderIntent、RiskAssessment 或 internal decision score；
- 全量 private `OrderBook` truth；Belief 只能讀 redacted public orderbook 或自己的
  order projection；
- UI 使用的 raw confidence、BeliefKey、GoalThesis、private GoalDecision；
- 新增的 global Random、`UUID.randomUUID()`、`Math.random()` 或任何為 diagnostics
  而引入的 entropy。

測試可以使用 controlled fixture 的 immutable input 與 debug trace，但測試 harness
不得把 hidden outcome 注入 actor policy 來「修正」錯誤 Belief。

## 8. Cognitive V1 purpose

Black Shark Belief V1 的目的不是預測價格，也不是替代 InstitutionalDecisionSource。
它應回答的是：

1. 公開趨勢／流量是否看起來具有足夠延續性，值得形成 institutional episode？
2. 目前公開深度、spread、flow 與自身 capacity 是否允許 thesis 保持可執行？
3. 是否出現持續的 distribution／execution-friction contradiction，足以影響 Goal
   lifecycle，而不是直接變成 SELL？
4. 某個 institutional Goal 是否仍有可觀察的維持條件，或應等待後續 lifecycle
   decision？

Belief V1 不是：

- BUY／SELL switch；
- Risk pause authority；
- tactical signal；
- execution urgency／style；
- account ledger、matching engine 或 price authority。

## 9. Candidate belief propositions

建議 Black Shark V1 先採五個 namespaced propositions。這些是 Phase2D.2 的
characterization candidates，不是本 phase 寫入 production 的 enum 或 threshold。

| Candidate key | 主要 evidence | Black Shark 語意 | 可影響的 Goal 面向 | 明確不可做的事 |
|---|---|---|---|---|
| `black_shark.institutional_trend_persistence.v1` | public price／trend／return／candle／flow | 公開方向是否呈現可持續的 institutional context | 建立／維持 thesis 的背景證據 | 不等於 BUY、target price 或 future truth |
| `black_shark.accumulation_acceptance.v1` | trend、public flow、own exposure／capacity、own execution | 市場是否仍接受在目前 capacity 下累積 exposure 的 thesis | BUILD_POSITION evidence | 不建立 cash／shares，不直接 OrderIntent |
| `black_shark.distribution_risk.v1` | adverse public trend／flow、failed acceptance、own execution response | 既有 exposure thesis 是否面臨持續分配／反轉風險 | BUILD contradiction 或 REDUCE maintenance evidence | 不自動 SELL、不 bypass Risk |
| `black_shark.liquidity_acceptance.v1` | public spread／aggregate depth／flow／working-order pressure | 公開市場是否可能吸收 bounded institutional participation | thesis maintain、execution context、wait/continue evidence | 不宣稱 safe，不直接決定 order price |
| `black_shark.market_impact_tolerance.v1` | public depth／spread、own size／capacity、order type／working state | 在目前可見流動性下，institutional footprint 是否仍在可接受的 bounded 範圍 | Goal maintain／contradiction 的輔助 evidence | 不寫 price、不自行撮合、不改 quantity cap |

第五項不是把 market impact 做成全局風控真相；它只是一個受限的 actor-local
interpretation。實際 exposure cap、cash／stock feasibility、quote validity 與
order acceptance 仍屬既有 Risk／Execution／OrderBook authority。

## 10. Evidence sources and update personality

### 10.1 Source mapping

共用 foundation 可重用的 source category 是：

| Evidence source | Black Shark future use | Boundary |
|---|---|---|
| `PUBLIC_MARKET` | trend persistence、return、candle、public indicator | 只讀已發生且公開的 market observation |
| `PUBLIC_ORDER_BOOK` | liquidity acceptance、impact tolerance | aggregate／redacted levels；不得讀 owner private state |
| `PUBLIC_EVENT`／`PUBLIC_NEWS` | event context、activity adjustment | 不讀 future／未發布內容 |
| `DERIVED_PUBLIC` | bounded spread／depth／flow derivation | derivation 必須可由同 tick 已有 public input 重算 |
| `OWN_POSITION` | capacity／exposure／thesis feasibility | 只限 Black Shark 自己的 account projection |
| `OWN_EXECUTION` | fill／rejection／partial response、execution friction | post-settlement／next-tick observe；不在同 tick cognition loop |

### 10.2 Personality policy

Black Shark 的 `BeliefUpdatePolicy` 應採 institutional actor-specific immutable
profile：

- update、decay、capacity、lifecycle 仍採 shared bounded engine 的 deterministic
  semantics；
- support／contradiction 權重依 Black Shark proposition 定義，不能複製 Lao Wang
  的 `supportGain`、`contradictionGain`、retention 或 unknown floor；
- 允許 UNKNOWN／STALE／RETIRED；缺少 liquidity data 不得自動變成 global block；
- 不新增 Random draw；同一 immutable observation sequence 必須 exact replay；
- evidence 只影響 private BeliefView，再由 Goal interpreter 依 lifecycle contract
  決策，不可直接把 score 映射成 order。

## 11. Same observation, different interpretation

Phase2D.2 必須建立下列 controlled fixture：

```text
public price rising
trend positive
public buy flow positive
spread narrow
aggregate depth stable
own exposure below cap
```

同一份 immutable public／own observation：

- Lao Wang 可能依 contrarian vocabulary 解讀為 breakout genuine、buying pressure
  strengthening，或在其 own thresholds 下感受到 exhaustion／liquidity tightening；
- Black Shark 應解讀為 `institutional_trend_persistence` 與
  `liquidity_acceptance` 的候選支援，並保留 `market_impact_tolerance` 的不確定性；
- 兩者都不能讀 hidden future outcome，也都可能判斷錯誤。

這個 fixture 的 acceptance 是「同 observation 可以產生 actor-specific、可解釋且
可重現的不同 interpretation」，不是要求兩位 actor 得到相同 confidence 或相同
Goal／Order。

## 12. Wrong Belief semantics

Phase2D.2 需有一個把 hidden future outcome 留在 test harness 外的 wrong-belief
fixture：

1. 先輸入只含當前 public observation 的上升趨勢與 positive flow。
2. Black Shark Belief 形成 trend／accumulation support。
3. 後續公開觀察才出現反轉或 liquidity deterioration。
4. 驗證 Belief 可維持錯誤、衰減、轉為 contradictory／stale，或使 Goal lifecycle
   進入正常 policy branch；不得在 tick T 讀到 tick T+N 的結果。

錯誤的 Belief 可以導致錯誤的 Goal；未來 activation 也允許該 Goal 在既有 Tactical、
Risk、Execution、OrderBook 與 AccountLedger 邊界內造成真實但 bounded 的市場效果。
測試不得用 hindsight 把它改判成「當時其實應該知道」。

## 13. Lao Wang versus Black Shark cognitive difference

| 維度 | Lao Wang | Black Shark V1 |
|---|---|---|
| 角色假設 | contrarian retail investor | institutional foreign-capital participant |
| 主要問題 | breakout／pressure／contradiction 是否支持自己的 thesis | trend persistence、accumulation acceptance、distribution 與 impact capacity |
| liquidity interpretation | 反映自身反向判斷與市場可執行性 | 反映 institutional size 對 public spread／depth 的承受度 |
| Goal meaning | retail BUILD／REDUCE thesis | institutional exposure／distribution episode，先沿用 BUILD／REDUCE vocabulary |
| tactical relation | existing retail TacticalAssessment | existing institutional TacticalAssessment；不可套用 retail execution |
| wrong belief | 可因反證維持錯誤 contrarian thesis | 可因趨勢／流動性／impact 讀錯而形成錯誤 institutional thesis |
| execution cadence | Lao Wang／retail contract | FOREIGN cooldown、stale cancellation、profile cap 與 source draw order |

這張表是 actor contract，不代表本 phase 要改寫 Lao Wang 的 frozen Cognitive V1。

## 14. Black Shark GoalThesis

`AgentGoal` 目前是穩定的 lifecycle record，不應為了 Belief diagnostics 直接塞入
完整 `BeliefView`。建議未來採 actor-private、以 `goalId` 關聯的 typed thesis：

```text
BlackSharkGoalThesis {
  thesisId
  actorId = actor.black_shark_capital
  goalId
  goalType = BUILD_POSITION | REDUCE_POSITION
  entryEvidenceRole
  maintainConditions
  contradictionConditions
  completionCondition
  createdTick
  version
}
```

### BUILD thesis

「在可承受的公開 liquidity／market-impact 條件下，institutional accumulation
opportunity 仍具有足夠的 trend／flow persistence。」

- maintain：trend／flow 與 capacity 仍可支持；公開 depth／spread 沒有使 thesis
  明顯失去 bounded executability。
- contradiction：持續 distribution risk、反向 flow、failed acceptance 或 impact
  tolerance 惡化，且滿足未來 policy 的 persistence／progress 條件。
- completion：settled holdings／exposure delta 達到既定 Goal target；只由 actual
  settlement 推進。

### REDUCE thesis

「在 exposure budget、distribution risk 或 institutional execution friction 惡化
時，降低既有 inventory 是可持續的 risk／position objective。」

- maintain：adverse thesis／exposure condition 仍存在，且 available inventory／
  public liquidity 允許 bounded reduction。
- contradiction：條件恢復且 policy 判定原 reduction thesis 不再有效；不得因此同 tick
  自動建立 BUILD。
- completion：settled holdings／exposure reduction 達標。

以上是 Goal semantics，不是 OrderIntent semantics。它不包含 Belief raw score，
也不把 `BeliefKey` 洩漏給 execution package。

## 15. Belief → Goal mapping

Black Shark future interpreter 只應執行：

```text
BeliefView + current Goal + settled AccountSnapshot + bounded tactical continuation
  -> GoalEvidenceAssessment
  -> GoalDecision
```

建議 mapping：

| Belief context | Goal decision implication | 禁止的 shortcut |
|---|---|---|
| trend persistence + accumulation acceptance qualifying | CREATE／KEEP BUILD evidence，仍須 account candidate、cooldown、risk 與 lifecycle gate | 不得 `support -> BUY` |
| distribution risk persistent + settled no-progress／thesis contradiction | INVALIDATE current BUILD，或形成 REDUCE candidate，依 coordinator contract 分開 tick | 不得直接 SELL |
| liquidity acceptance weak／impact tolerance UNKNOWN | HOLD／NO_GOAL evidence 或延後 Goal evaluation，依 explicit policy | 不得把 UNKNOWN 直接 PAUSE 或 global block |
| current REDUCE + recovery evidence | KEEP／completion-first／later invalidation，不能 same-tick BUILD | 不得 auto reverse |
| stale／retired evidence only | NO new Goal；不單獨 invalidate | 不得把 stale 變成 WAIT／HOLD execution result |
| strong evidence but risk active | Goal 可由 Risk pause；Belief 不擁有 pause | 不得 Belief→RiskAssessment |

`GoalDirectionCompatibility` 若仍存在，只能作 legacy／compatibility mode 的橋接。
新 Black Shark cognitive path 必須由 actor-specific Goal coordinator 組合 Goal、
Belief evidence、institutional tactical continuation 與 Risk result；不能退化為
「把 compatibility blocked 字串換成 WAIT」。

## 16. Goal lifecycle reuse plan

共用部分：

- `AgentGoal`、`GoalType`、`GoalState`、transition API 與 `GoalProgressEvaluator`；
- immutable `GoalDecision`／assessment shape，前提是移除其中對 Lao coordinator 的
  compile-time coupling；
- bounded history、transition diagnostics、settled-only progress invariant。

Black Shark 必須是 adapter／actor-specific 部分：

- `BlackSharkGoalThesis` 與 proposition-to-thesis mapping；
- Black Shark persistence／contradiction／cross-direction thresholds；
- institutional T+1 activation、no same-tick replacement、risk pause handoff；
- existing institutional temporary Goal bridge 與 future cognitive Goal owner 的接合。

不得直接重用 `LaoWangGoalDecisionCoordinator` 作為 Black Shark coordinator。它包含
Lao Wang-specific constants、candidate feasibility、thesis role mapping 與 diagnostics
語意。

## 17. Tactical boundary

Black Shark tactical source 仍是：

```text
InstitutionalDecisionSource
  -> BlackSharkTacticalPolicyAdapter
  -> TacticalAssessment
```

規則：

- 每 actor／tick source evaluation exactly once；
- tactical source 只讀 institutional public input、own bounded state 與既有 actor RNG；
- BeliefView 不進入 `InstitutionalDecisionSource` 或 `InstitutionalExecutionStrategy`；
- TacticalAssessment 可作 Goal composite context，也可產生 WAIT／HOLD／ALLOWED 的
  execution semantics，但不直接 terminalize Black Shark Goal；
- future Goal-aware institutional strategy 的輸入是 actual Goal + TacticalAssessment +
  RiskAssessment + execution context，不是 Belief。

## 18. Risk boundary

現有 `InstitutionalRiskPolicyAdapter` 繼續是 institutional resource／quote feasibility
authority：

- invalid market／quote、available cash、available stocks、position exposure；
- defensive／normal risk result；
- 不採 Kevin 的 `RiskRecoveryPolicy`、hysteresis、max-pause 或 defensive maintenance
  語意，除非另有 Black Shark architecture decision；
- Belief `UNKNOWN`／`STALE`／`CONFLICT` 不可直接 pause risk；
- risk active 時可 pause actual Goal；risk resolved 後由最新 thesis + completion-first
  判斷 RESUME 或 INVALIDATE；
- PAUSE／RESUME 不建立新 Goal ID，也不重寫 activation tick。

## 19. Execution boundary

Black Shark 不應使用 `GoalAwareRetailExecutionStrategy`。現有 institutional execution
責任是：

```text
actual AgentGoal
  + Institutional TacticalAssessment
  + Institutional RiskAssessment
  + InstitutionalExecutionContext
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
```

`ExecutionUrgency`／`ExecutionStyle` 只有在 institutional strategy 真正能改變
submission timing、market／limit choice、quote offset、partial sizing 或 stale-order
maintenance 時才建立。它們不能作為 Belief diagnostics 裝飾，也不能把 Belief
confidence 傳入 execution package。

現階段既有 `InstitutionalDecision` 已包含 order type／price offset／quantity／cooldown
資訊，未來如需 urgency／style，應由 institutional execution／cadence adapter 以
實際語意承擔；不得複製 Kevin enum 但不改 execution。

## 20. Account and exposure boundary

Black Shark cognition 可以讀 own account projection，但不能建立或寫入：

- cash、shares、frozen assets、capacity 或 short position；
- second `Trader`、`UserAccount`、`AccountLedger`、portfolio 或 `OrderBook`；
- pending order 對 Goal 的 ownership link。

唯一 truth：

- `UserAccount`／`AccountLedger` 是 writable accounting truth；
- Goal progress 只用 settled holdings；
- open order 只表達 execution pressure 與 available-resource constraint；
- `InstitutionalOpenOrderSnapshot` 是 owner-scoped read-only projection；
- partial fill、rejection、cancel、freeze、settlement 仍由 existing gateway／
  `OrderBook`／ledger 決定。

## 21. Institutional market-impact semantics

既有 Black Shark runtime 已有 indirect market impact：institutional quantity、order
type、quote offset、stale cancellation 與 OrderBook execution 會改變交易路徑；但
目前沒有獨立的「impact belief」或可觀察 impact policy。

未來 V1 的 market-impact 語意應限定為：

- 使用 public aggregate spread／depth、own bounded size／capacity、working-order
  pressure 與 order type 形成 actor-local interpretation；
- 只影響 Goal thesis maintain／contradiction 或 institutional execution context 的
  eligible assessment；
- 不直接寫 price、不預先宣稱成交、不 bypass Risk、不 bypass OrderBook；
- 真實 price change 仍只在 actual fill 後由 market engine 更新；
- 若 aggregate depth 不足，Belief 可為 UNKNOWN／uncertain，但不可讀全局 truth 或
  把缺資料變成全局風控阻斷。

Phase2D.2 應先測試這個 interpretation 是否能由既有 observation projection 支援，
再決定是否保留第五個 proposition；本 phase 不固定其 threshold。

## 22. Reuse matrix

| Capability | Reuse decision | 接入方式／限制 |
|---|---|---|
| `ActorBeliefEngine` bounded update／decay／view | 共用 | `BlackSharkBeliefRuntime` wrapper；不重用 Lao runtime instance |
| `Evidence`、`BeliefKey`、`BeliefView`、lifecycle enum | 共用 | immutable value；Black Shark namespace 另建 vocabulary |
| `BeliefUpdatePolicy` shape | adapter | Black Shark actor-specific values；不複製 Lao tuning |
| `ActorObservation` projection | 共用 shape | 新增 institutional observation adapter；不能沿用只名為 retail 的 helper 而混淆責任 |
| `LaoWangBeliefExtractor`／vocabulary／interpreter | 不直接重用 | 建立 Black Shark actor-specific components |
| `AgentGoal`／GoalType／GoalState | 共用 | Goal lifecycle adapter；保持 settled-only progress |
| `GoalDecision` pure shape | 條件共用 | 先移除對 Lao coordinator 的 compile-time leakage |
| `LaoWangGoalDecisionCoordinator` | 不重用 | Black Shark 有自己的 interpreter／coordinator |
| `NamedAgentRuntime` orchestration | 條件共用 | institutional lifecycle 必須先補 T+1／no-replace seam |
| `InstitutionalDecisionSource` | 共用 | preserve actor-owned RNG／legacy draw order |
| `InstitutionalLegacyCadenceAdapter` | 共用 | 保留 FOREIGN cooldown／stale cancel；不換 Kevin cadence |
| `InstitutionalTacticalPolicyAdapter` | 共用 | output `TacticalAssessment` exactly once |
| `InstitutionalRiskPolicyAdapter` | 共用 | 唯一 institutional risk authority |
| `InstitutionalExecutionStrategy` | 共用／小幅 adapter | 不接 Belief；輸入 actual Goal + Tactical + Risk |
| `OrderBook`／`UserAccount`／`AccountLedger` | 完全共用 | 唯一 matching／accounting truth |
| formal UI projection | 不擴充 private fields | raw Belief／GoalThesis／decision 只留 debug/test |

## 23. Generic extraction candidates

本 phase **不要求 generic extraction implementation**。未來可候選抽取的純元件只有：

1. `GoalEvidenceWindow`／bounded persistence counter；
2. actor-neutral `GoalDecision`／mutation contract；
3. lifecycle validator（completion-first、T+1、no same-tick reverse、settled progress）；
4. actor-neutral observation adapter interface。

抽取前必須先證明 Black Shark 與 Lao Wang 的 semantics 相同；若只是名稱相同但
threshold、risk、cadence、GoalThesis 或 execution 不同，保持 actor-specific。

## 24. Actor-specific components

未來 Black Shark cognitive slice 應擁有：

- `BlackSharkBeliefRuntime`；
- `BlackSharkBeliefVocabulary`；
- `BlackSharkBeliefUpdatePolicy`；
- `BlackSharkBeliefExtractor`；
- `BlackSharkBeliefGoalInterpreter`；
- `BlackSharkGoalThesis`／actor-private thesis state；
- `BlackSharkGoalDecisionCoordinator` 或 institutional coordinator adapter；
- institutional Goal lifecycle adapter（T+1 activation／no same-tick replacement）；
- institutional observation builder、market-impact interpretation 與 private diagnostics；
- actor-scoped mode／rollback gate，不改 Global default。

## 25. Architecture smell audit

Source audit 發現下列 reuse risk：

| 類別／helper | 現況 smell | Black Shark policy |
|---|---|---|
| `GoalDecisionAttribution` | 使用 `LaoWangGoalDecisionCoordinator` constants／enums | 不直接 import；抽成 pure attribution 或建立 institutional variant |
| `GoalDecisionMutationAudit` | hard-code `LaoWangActualGoalMutationAdapter.MutationResult` | 不作 Black Shark audit target；先抽 actor-neutral mutation result |
| `GoalShadowTrace` | 使用 Lao coordinator `CandidateFeasibility` | 建立 generic immutable feasibility shape 或 Black Shark trace type |
| `ShadowGoal`／`GoalThesis` | `ShadowGoal.create` 使用 `GoalThesis.laoWang()`，GoalThesis 含 Lao constants | 不把此 factory 帶入 Black Shark；future typed thesis required |
| `ActorObservationAdapter.fromRetailSnapshot` | helper 名稱將 common projection 綁 retail | Black Shark 建 institutional adapter，必要時再做 behavior-neutral naming extraction |
| `BeliefRuntimeMode` Javadoc | 目前文件語意偏 Lao Wang runtime | 以 actor-scoped facade 使用；本 phase 不改 enum default |

這些 smell 尚未影響現有 Black Shark `LEGACY`／`CANDIDATE` path，因為目前 Black Shark
沒有 Belief production dependency。因此本 phase 不做 broad refactor；把它們列為
Phase2D.2／2D.3 的 explicit reuse fence。

## 26. Shadow plan

### 26.1 Modes

Black Shark future mode matrix：

| Mode | Belief | actual Goal owner | Tactical／Risk／Execution | 本 phase |
|---|---|---|---|---|
| `LEGACY` | off | existing institutional route | existing | current default |
| `OBSERVE_ONLY` | on | existing institutional route | existing | Phase2D.2 target |
| `GOAL_SHADOW` | on | shadow mutation target only | existing actual route | Phase2D.3 target |
| `GOAL_AWARE` | on | Black Shark coordinator | existing institutional route | Phase2D.4 target |

Global／startup default 維持 `BELIEF_OFF`（Belief runtime）與 Black Shark
`LEGACY`。每一個 opt-in 都必須 actor-scoped、explicit、tick-boundary applied。
`GOAL_SHADOW` 不得自動升級為 `GOAL_AWARE`。

### 26.2 Shared decision, separate mutation

未來 Shadow／Aware 應使用同一個 immutable Goal decision engine：

```text
one BlackSharkGoalDecisionCoordinator
  -> ShadowGoalMutationAdapter
  -> ActualAgentGoalMutationAdapter
```

adapter 只做 decision-to-transition mapping，不重新判斷 confidence、BeliefKey、
persistence 或 account candidate。這才能支持 shadow／aware prefix parity，且不會
形成兩套互相漂移的 Goal policy。

### 26.3 Rollback

future activation 必須驗證：

```text
GOAL_AWARE
  -> GOAL_SHADOW
  -> OBSERVE_ONLY
  -> BELIEF_OFF
```

切換只能在 tick boundary。若 active Belief-created Goal 與既有 institutional
lifecycle 相容，優先讓它在 boundary 後由 existing compatible lifecycle 繼續；若不
相容，使用 typed terminal reason，不得 silent delete。切出 GOAL_AWARE 後，private
Belief／thesis state 必須 reset／park，且 `BELIEF_OFF` 不得讀 retained state。重新
進入 GOAL_AWARE 必須 clean rebuild，不得用 stale evidence 自動 CREATE。

## 27. Diagnostics plan

所有 cognition diagnostics 只存 actor-private／package-local read-only trace，禁止
正式 UI 顯示 raw private state。至少包含：

- actor id、tick、mode、belief update count／duplicate count；
- observed evidence category/source、proposition lifecycle、bounded fingerprint；
- GoalEvidenceAssessment、GoalDecision、decision reason 與 mutation result；
- CREATE／KEEP／PAUSE／RESUME／INVALIDATE／COMPLETED／FAILED／ABORTED／NO_GOAL；
- tactical／risk／execution exactly-once counters；
- Goal `proposalTick`、`activationTick`、`terminalTick`；
- Goal lifetime p50／p75／p90／p95／max、NO_GOAL episode count／duration；
- WAIT／HOLD／ALLOWED／RISK_OVERRIDE、OrderIntent、accepted／rejected、fills；
- same-tick opposite、anti-thrash、duplicate evaluation、rollback handoff；
- observation／belief／goal decision fingerprints，用於同 mode replay，不用來做 P&L gate。

diagnostics 不得新增 RNG draw、改變 account、觸發 mutation 或把 future data 傳回 policy。

## 28. Characterization plan

Phase2D.2 的最小 controlled fixtures：

1. **Same observation / different actor interpretation**：同一 immutable input，Lao
   Wang 與 Black Shark proposition fingerprints 不同但均 deterministic。
2. **No qualifying evidence**：UNKNOWN／STALE only，不 CREATE、不 INVALIDATE。
3. **Persistent institutional evidence**：trend + flow + liquidity／capacity qualifying，
   產生 shadow Goal decision；不直接 OrderIntent。
4. **Temporary liquidity conflict**：Goal valid、tactical continuation meaningful，
   execution 可 WAIT/HOLD，但 Goal 不被 tactical source 直接 terminalize。
5. **Persistent contradiction**：distribution／impact evidence + settled no-progress，
   由 coordinator INVALIDATE；不 same-tick opposite CREATE。
6. **Risk independence**：risk active 只由 Risk policy PAUSE；Belief UNKNOWN 不 pause。
7. **Wrong belief**：後續公開反轉證明 actor 可錯；無 hindsight correction。
8. **Information boundary**：other actor private state、future event、raw book truth 不可注入。
9. **Deterministic replay**：same seed、same mode、same immutable input 逐 tick fingerprint
   exact。
10. **Mutation accounting**：每個 GoalDecision 對應預期 transition 次數，無 duplicate。

正式 activation 的 seed／horizon matrix 應在 2D.4 再執行，沿用專案習慣的
`42`、`1001`、`20260911`、`987654` 與 `5000/10000` stability runs；本 phase
不把它們宣告為 Black Shark activation evidence。

## 29. Phase compression plan

建議將 Black Shark cognitive work 壓縮為四個受控 phase：

| Phase | 內容 | Gate |
|---|---|---|
| 2D.1 | 本文件：source audit、reuse boundary、cognitive contract、shadow plan | `PASS_DESIGN` |
| 2D.2 | Observe-only：institutional observation adapter、Black Shark Belief V1、characterization、determinism、boundary | Belief 不改 market／account／execution；`READY_FOR_SHADOW` |
| 2D.3 | Goal shadow：Black Shark GoalThesis／interpreter、shared decision／separate mutation、T+1、no replace、rollback shadow | decision／lifecycle contract pass |
| 2D.4 | GOAL_AWARE：actor-scoped production Goal ownership、institutional execution bridge、rollback、full activation gate | `ACCEPT_GOAL_AWARE`，但 default 仍 BELIEF_OFF |

若 2D.2 發現 observation projection 不足，下一步只做一個 narrow reconciliation；
不得直接調整整套 Belief parameters 或跳過 shadow。

## 30. Regression evidence

Phase2D.1 不改 Java production source。執行完整 Maven baseline 作為 source audit
安全證據：

```text
mvn -q test
Tests run: 448, Failures: 0, Errors: 0, Skipped: 2
exit code: 0
```

已包含的重點 evidence：

- Black Shark 4×1500、5000、10000、deterministic replay、risk、rollback、runtime
  parity、tactical adapter、institutional decision／execution／cadence tests；
- Kevin／Lao Wang／Yongsheng regression 與既有 Phase2B／Phase2C tests；
- OrderBook、AccountLedger／UserAccount、settlement、price／market、concurrency、UI
  tests。

此 baseline 證明本文件沒有因設計工作改變目前 behavior；它不代表 Black Shark
Belief observe-only 或 GOAL_AWARE 已通過。

## 31. Risks and reopen triggers

### Residual risks

- Black Shark 的 proposition thresholds、support／contradiction gains 尚未 characterization；
- 既有 `InstitutionalRuntime` 的 same-tick activation／opposite replacement 需要在
  shadow 前建立 lifecycle seam；
- common Goal diagnostics 仍有 Lao Wang compile-time leakage；
- aggregate public depth 是否足以支援 `market_impact_tolerance` 仍待 observe-only evidence；
- institutional cadence／stale cancellation 與 Belief update ordering 的 exact-once
  合約需在 2D.2 實跑驗證；
- long NO_GOAL 可能是 actor personality，而不是 bug；需以 opportunity conversion、
  qualifying evidence 與 decision mismatch 判斷，不能只看交易數量。

### Reopen triggers

回到 architecture review 的條件：

- Black Shark Belief 需要讀全局 truth、other actor private state 或 future data；
- Belief 直接產生 OrderIntent／Order 或直接 pause Risk；
- institutional Goal lifecycle 無法滿足 T+1／no same-tick opposite／settled progress；
- reuse 需要修改 OrderBook／AccountLedger truth ownership；
- exact replay 失敗、引入新 Random 或 state 無法 bounded；
- 正式 UI 洩漏 private Belief／GoalThesis。

## 32. Phase2D.1 decision

**PASS_DESIGN**。

Black Shark 已有足夠的 institutional runtime seams 可以進入 Observe-only，但尚未
有足夠證據宣告任何 cognitive production activation。Phase2D.2 的 implementer
boundary 應限於：institutional observation adapter、actor-specific Belief V1、
bounded diagnostics、controlled characterization 與 regression；不得接 actual
Goal、不得接 OrderIntent、不得開始 Phase2D.3 或 Phase2D.4。

推薦下一步：**Phase2D.2 — Black Shark Observe-only Cognitive Characterization**。

production default：**BELIEF_OFF／BlackShark LEGACY**。
Phase2C：**CLOSED FOR NOW**。
Phase2D.2 以外的 Goal-aware activation、Memory、Relationship、Attention、Career
與其他 actor migration：**NOT STARTED**。

---

# Phase2D.2 current-state correction — Observe-only Cognitive V1

日期：2026-09-14
狀態：**IMPLEMENTED / ACCEPT_BLACK_SHARK_COGNITIVE_V1**

Phase2D.2 已完成 Black Shark 的 actor-scoped observe-only cognition。這個 current-state
段落覆蓋前文 Phase2D.1 的「尚未有 production wiring」歷史敘述；它不授權
`GOAL_SHADOW`、`GOAL_AWARE` 或任何 Belief-driven production behavior。

## Final V1 proposition set

五個候選命題全部保留，因為 controlled fixture 與 formal run 都能在合法 observation
coverage 下產生 support／contradiction 或 lifecycle evidence：

```text
black_shark.institutional_trend_persistence.v1
black_shark.accumulation_acceptance.v1
black_shark.distribution_risk.v1
black_shark.liquidity_acceptance.v1
black_shark.market_impact_tolerance.v1
```

`market_impact_tolerance` 的決定是 **ACCEPT**。它只解讀 Black Shark 自己的 bounded
working footprint／capacity 與 public aggregate depth／spread；不改 quantity、price、
cancel、cadence 或 Risk。`liquidity_acceptance` 嚴格只使用 public／redacted depth、
spread、volume 與 flow，own execution 不會被拿來冒充 public liquidity。

## Implemented runtime boundary

```text
StockMarketModel tick boundary
  -> BlackSharkBeliefRuntime.applyModeAtTick
  -> BlackSharkObservationAdapter
  -> BlackSharkBeliefExtractor
  -> shared ActorBeliefEngine
  -> immutable BeliefView + bounded BlackSharkBeliefDiagnostics
  -> existing InstitutionalTraderAI decision/cadence path (unchanged)
  -> existing OrderBook / AccountLedger settlement (unchanged)
  -> own submission/fill projection queued for next observation tick
```

`BlackSharkBeliefRuntime` 沒有 Goal、Tactical、Risk、Execution、OrderIntent、Order、
Transaction 或 price mutation API。`BlackSharkRuntime` 只在既有 institutional route 已
完成 decision／execution 或 OrderBook 已發布成交後，投影 own execution facts；Belief
View 不會回傳給 `BlackSharkGoalPolicyAdapter`、`NamedAgentRuntime` 或
`InstitutionalExecutionStrategy`。

Mode 由 `StockMarketModel` 以 actor-scoped explicit setter 設定，僅在 tick boundary 生效：
`BELIEF_OFF`（startup default）與 `OBSERVE_ONLY`。離開 observe-only 會 reset Belief、
evidence、diagnostics 與 post-settlement queue，但不 reset market、account、OrderBook、
RNG、tactical 或 cadence state。Goal modes 在 Black Shark facade 仍拒絕。

## Frozen institutional policy

`BlackSharkBeliefUpdatePolicy` 使用獨立的 V1 policy：support gain `0.31`、contradiction
gain `0.36`、score cap `1.0`、bounded up/down delta `0.24/0.32`、unknown floor `0.12`；
decay retention 預設 `0.988`，public event/news `0.95/0.975`，own execution `0.992`，
stale／retired age `16/64`，state capacity `8 entries / 3 contributors / 128 trace`。
這是小型、可解釋、deterministic 的初始 profile，不是 grid search 或 P&L tuning。

## Evidence and lifecycle decision

- Trend persistence 至少同時需要 trend、public flow 與 price/SMA 或 candle alignment。
- Accumulation acceptance 必須同時有 public positive context、自己的 capacity 與可用
  public book；不會製造 cash、shares 或 capacity。
- Distribution risk 是有 own exposure 時對 adverse public trend／flow 的解讀，不是 SELL
  signal。
- Liquidity acceptance 僅由 public aggregate spread/depth／flow context 形成。
- Market impact tolerance 只由 public depth/spread 與 own bounded working footprint／
  execution context 形成 actor-local evidence。
- `UNKNOWN` 不是 false、safe 或 contradiction；`STALE` 是 freshness loss；`RETIRED`
  不具 active decision authority。錯誤信念可以在後續公開 contradiction 中被修正，沒有
  truth comparator 或 hindsight correction。

## Characterization result and next gate

`BELIEF_OFF` 與 `OBSERVE_ONLY` 在正式 `42/1001/20260911/987654 × 1500`、
`987654 × 5000`、`987654 × 10000` control pair 中維持 market、account、OrderBook、
order、trade、inventory、Black Shark decision/cadence/intent/execution fingerprint
exact parity；same-seed observe-only replay 也 exact。controlled tests 證明 same
observation 可產生不同 actor interpretation、wrong belief／contradiction、UNKNOWN／
STALE／RETIRED 與 own fill T+1。

formal matrix 顯示 seed-local 的 trend／accumulation／distribution evidence 可能稀疏，
但跨 seed／horizon 不是 permanent UNKNOWN；這是 characterization residual risk，不是
引入未授權 tuning 的理由。正式 report 會保留每命題 lifecycle、support、contradiction、
transition、confidence 與 saturation 數據。

因此 Phase2D.2 可標記 **ACCEPT_BLACK_SHARK_COGNITIVE_V1**，Phase2D.3 可具備
`READY_FOR_GOAL_SHADOW` 前置條件；Black Shark production default 仍是
**LEGACY + BELIEF_OFF**，且本 phase 完成後停止，不自動開始 Phase2D.3。

## Phase2D.3 current-state correction — 2026-09-14

Phase2D.3 已完成 Black Shark 的 actor-local **Goal Shadow V1**，並取得
**ACCEPT_BLACK_SHARK_SHADOW**。本 gate 只接受以下 private chain：

```text
BeliefView
  -> BlackSharkGoalEvidenceAssessment
  -> GoalDecision
  -> BlackSharkShadowGoalMutationAdapter
  -> private BlackSharkShadowGoal
```

`BlackSharkShadowGoalMutationAdapter` 不呼叫 actual `AgentGoal` transition API；
`BlackSharkGoalDecisionCoordinator` 不產生 OrderIntent、Order 或 price/account
mutation。existing institutional source、Tactical、Risk、Execution、OrderBook、
AccountLedger 與 settlement route 保持原有 owner。GOAL_SHADOW 的 actual market path
仍是 LEGACY，並透過 `BlackSharkGoalShadowDiagnostics` 只做 private characterization。

實作已固化：CREATE 在 T 只建立 bounded pending record，T+1 才 active；completion-first、
settled-only progress、persistent contradiction invalidation、cross-direction
stabilization、same-direction cooldown、Risk-only pause/resume、open-order execution
pressure semantics 與 same-tick reverse=0。Tactical 使用既有本 tick trace 的 adapter，
不重複呼叫 source；Belief 不能直接進 Risk、Execution 或 OrderIntent。

正式 `42/1001/20260911/987654 × 1500`、`987654 × 5000`、`987654 × 10000`、
same-seed shadow replay、OBSERVE_ONLY/GOAL_SHADOW actual parity、rollback 與 invariant
fixtures 均通過。分類為 **COHERENT_WITH_MINOR_LIMITATIONS**：某些 seed 有長時間
`PRIMARY_NOT_ACTIVE` 的 NO_GOAL，這是 characterization residual，不在本 phase tuning。

目前仍維持：

- default：`LEGACY + BELIEF_OFF`；
- `GOAL_AWARE`：未授權、未啟動；
- Cognitive V1：frozen；
- Memory、Relationship、Attention、Career、正式 UI：deferred；
- Phase2D.4：僅標記 `READY_FOR_GOAL_AWARE_ACTIVATION_GATE`，不由本文件自動開始。

完整 contract：`docs/architecture/black-shark-goal-shadow-v1-contract.md`；
完整 evidence：`docs/implementation/phase-2d3-black-shark-goal-shadow-report.md`。
