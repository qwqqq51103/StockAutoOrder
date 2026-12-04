# Phase2D.1 — Black Shark Cognitive Reuse Design & Shadow Plan Report

日期：2026-09-14
Phase：**2D.1 — Black Shark Cognitive Reuse Design & Shadow Plan**
結果：**PASS_DESIGN**
下一階段：**READY_FOR_BLACK_SHARK_OBSERVE**

本 report 是設計／source audit phase 的完成證據，不是 Black Shark cognitive
production implementation report。本 phase 沒有新增或修改 Java class，沒有啟用
Black Shark Belief、Goal Shadow 或 GOAL_AWARE，也沒有開始 Phase2D.2。

## 1. Executive Result

Phase2D.1 通過設計 gate。現有 Black Shark `LEGACY`／`CANDIDATE` 行為與 startup
default 保持不變；可共用的 Belief foundation、institutional runtime seams、
information boundary、Goal lifecycle adapter boundary 與 shadow plan 已完成定義。

結論是：

- cognitive architecture reuse：**COHERENT**，但採 actor-specific adapter，不把
  Lao Wang implementation 直接複製或掛接到 Black Shark；
- Belief infrastructure：可重用 shared immutable foundation，但需要 Black Shark
  observation／extractor／vocabulary／GoalThesis adapter；
- Black Shark 可進入 Observe-only phase；尚未取得 Goal shadow 或 Goal-aware activation
  authorization；
- production default 維持 `BELIEF_OFF`／Black Shark `LEGACY`。

## 2. Current Baseline

### 2.1 Product baseline

| 項目 | Baseline |
|---|---|
| actor | `actor.black_shark_capital` |
| display identity | 外資 1 |
| delegate | 既有 `InstitutionalTraderAI.Type.FOREIGN` 第一個 instance |
| Black Shark mode | `LEGACY`／`CANDIDATE`，actor-scoped |
| startup default | `LEGACY` |
| Belief default | `BELIEF_OFF` |
| matching truth | `OrderBook` 唯一 matcher |
| accounting truth | `UserAccount`／`AccountLedger` 唯一 writable truth |
| price authority | actual fill 後的既有 market pipeline |
| current cognitive status | Black Shark 尚無 Belief production path |

### 2.2 Verification baseline

本 phase 開始前執行完整 Maven regression：

```text
mvn -q test
Tests run: 448, Failures: 0, Errors: 0, Skipped: 2
exit code: 0
```

另於文件完成後執行：

```text
mvn -q -DskipTests compile       PASS
git diff --check                 PASS
```

## 3. Black Shark Source Audit

實際 inspected source 與責任如下：

| Source | 實際責任 | Phase2D.1 判定 |
|---|---|---|
| `StockMainAction/src/main/java/StockMainAction/model/BlackSharkRuntime.java` | compatibility wrapper、actor-local composition、delegation | 保留 |
| `.../BlackSharkRuntimeMode.java` | `LEGACY`／`CANDIDATE` mode | 保留；不改 global default |
| `.../BlackSharkTacticalPolicyAdapter.java` | institutional tactical adapter | 共用 institutional seam |
| `.../BlackSharkGoalPolicyAdapter.java` | temporary BUILD／REDUCE bridge | 只作現況 compatibility evidence |
| `.../BlackSharkRiskPolicyAdapter.java` | institutional resource／quote feasibility | 保留為 Risk authority |
| `.../BlackSharkRuntimeSupport.java` | actor-facing private runtime diagnostics | 保留 |
| `.../InstitutionalRuntime.java` | institutional prepare／execution result／settlement callback | 可重用但 lifecycle 需 future hardening |
| `.../InstitutionalTraderAI.java` | profile、account、RNG、Trader gateway | 既有 FOREIGN delegate，不建立第二個 |
| `.../InstitutionalDecisionSource.java` | side-effect-free decision extraction | 保留 draw order／actor-owned RNG |
| `.../InstitutionalLegacyCadenceAdapter.java` | FOREIGN cooldown、stale cancellation gate | 不換成 Kevin／Lao cadence |
| `.../InstitutionalOpenOrderSnapshot.java` | owner-scoped read-only open order view | 可作 observation／execution context |
| `.../InstitutionalExecutionStrategy.java` | Goal + institutional tactical + Risk → proposal | Black Shark execution seam |
| `.../StockMarketModel.java` | actor binding、institutional slot、OrderBook tick | 僅保留現有 actor-scoped route |

沒有發現 Black Shark current production path 直接依賴 `LaoWangBeliefRuntime`、
`LaoWangBeliefExtractor` 或 `LaoWangGoalDecisionCoordinator`。發現的 generic-name
Lao leakage 已列為 reuse fence，詳見第 29 節。

## 4. Existing Behavior Chain

目前已實作、並由 Black Shark parity tests 證明的 candidate chain：

```text
StockMarketModel institutional slot
  -> actor.black_shark_capital
  -> BlackSharkRuntime
  -> InstitutionalRuntime
  -> NamedAgentRuntime.prepareInstitutional
  -> InstitutionalLegacyCadenceAdapter
  -> InstitutionalDecisionSource
  -> BlackSharkTacticalPolicyAdapter
  -> BlackSharkGoalPolicyAdapter (temporary BUILD/REDUCE)
  -> BlackSharkRiskPolicyAdapter
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing InstitutionalTraderAI Trader gateway
  -> OrderBook.processOrders
  -> AccountLedger settlement
```

設計中的 future cognitive chain：

```text
public/own observation
  -> BlackSharkObservationAdapter
  -> BlackSharkBeliefExtractor
  -> shared ActorBeliefEngine
  -> BlackSharkBeliefGoalInterpreter
  -> BlackShark GoalDecisionCoordinator / shadow adapter
  -> existing Institutional TacticalAssessment
  -> existing Institutional RiskAssessment
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> OrderBook
  -> AccountLedger settlement
```

兩條鏈的 matching、accounting、settlement 與 price authority 相同。future chain
增加的唯一 production ownership 是 Belief-aware Goal lifecycle，不是 Belief-to-order
shortcut。

## 5. Existing Goal Semantics

目前 Black Shark temporary Goal bridge 只使用：

- `GoalType.BUILD_POSITION`；
- `GoalType.REDUCE_POSITION`；
- `AgentGoal` transition API；
- `GoalProgressEvaluator` 的 settled holdings semantics。

`BUY` 暫時對應 BUILD、`SELL` 暫時對應 REDUCE、`HOLD` 不產生可執行 Goal proposal。
這只是 institutional compatibility bridge，不等於正式 mandate、target exposure、
participation budget 或 cognitive thesis。

重要現況差距：`NamedAgentRuntime.ensureGoal(...)` 的 institutional route 目前會
同 tick create／activate，且 opposite active／paused proposal 可能 abort 後立即
create／activate。這不應在 future Black Shark cognitive path 中直接視為合格的
T+1／no-same-tick-replace contract；Phase2D.3 必須以 adapter 或明確 lifecycle seam
處理。

## 6. Existing Tactical Semantics

`InstitutionalDecisionSource` 是 Black Shark 現有 tactical/action candidate source：

- 以 public trend／mean／pattern／event 與 actor-owned RNG 產出 immutable
  `InstitutionalDecision`；
- 包含 direction、confidence、quantity、order type、price offset 與 reason；
- source 本身不改 account、OrderBook、price 或 settlement；
- `BlackSharkTacticalPolicyAdapter` 將它轉成 `TacticalAssessment`；
- 每 actor／tick 應只 evaluate 一次。

Belief future 只提供 Goal evidence，不能改寫 tactical source，也不能把
`BeliefView` 加進 execution package。

## 7. Existing Risk Semantics

`InstitutionalRiskPolicyAdapter` 負責 institutional feasibility：

- invalid market／quote；
- available cash；
- available stocks；
- position exposure／resource feasibility。

它不是 Kevin 的 `RiskRecoveryPolicy`，目前沒有把 Lao／Kevin 的 hysteresis、stable
ticks、max-pause 或 bounded defensive maintenance 直接套入 Black Shark 的證據。

future Black Shark 若需要 PAUSE／RESUME，必須仍由 institutional Risk policy 擁有：

```text
Risk active -> PAUSE current Goal
Risk resolved -> completion-first + latest thesis -> RESUME or INVALIDATE
```

Belief `UNKNOWN`、`STALE` 或 `CONFLICT` 不得直接 pause Risk。

## 8. Existing Execution Semantics

Black Shark 使用 `InstitutionalExecutionStrategy`，不使用 retail
`GoalAwareRetailExecutionStrategy`。目前 execution matrix：

| Actual Goal | Tactical | Risk | Existing result |
|---|---|---|---|
| none | any | normal | `HOLD`／no Goal |
| BUILD | compatible BUY／bullish | normal | `ALLOWED`，映射 institutional intent |
| REDUCE | compatible SELL／bearish | normal | `ALLOWED`，映射 institutional intent |
| active Goal | opposite tactical | normal | `WAIT`／tactical incompatibility |
| any | non-actionable／zero quantity | normal | `HOLD` |
| any | any | defensive | `HOLD`／risk disposition |

這個表描述既有 institutional execution seam，不是本 phase 啟用新 Black Shark
behavior。future Belief 不會建立新的 execution strategy；它只能透過 actual Goal
lifecycle 間接影響後續 Tactical／Risk／Execution composition。

## 9. Institutional Character Profile

依 `InstitutionalTraderAI.Type.FOREIGN`、decision source、cadence、quote risk 與
Black Shark binding 做出的設計 inference：

- Black Shark 是 institutional foreign-capital participant；
- 它的 episode 應關注 trend persistence、public flow、exposure capacity 與
  distribution／execution friction；
- institutional size 與 public depth／spread 之間存在可觀察的 market-impact trade-off；
- FOREIGN cooldown、stale cancellation、event activity、profile cap 與 source draw
  order 是既有 character，不應由 Belief runtime 取代；
- 它可以形成錯誤 Belief、錯誤 Goal 與 bounded real market consequence。

以上是 contract inference，不是宣稱已有 Black Shark cognitive implementation。

## 10. Observable Information Boundary

future Black Shark observation adapter 只允許：

1. public price、SMA、RSI、volatility、trend、MACD、stochastic、VWAP、candle、
   volume 與已發生的 derived return／trend；
2. redacted public order book：best bid／ask、aggregate depth、spread、imbalance；
3. public trade flow、public event／news effect；
4. 自己的 available／frozen cash、settled／available／frozen shares；
5. 自己的 bounded working-order summary、own execution／fill projection；
6. 由上述已觀察資料 deterministic 推導的 public／own primitives。

所有輸入應透過 immutable `ActorObservation`／`Evidence` 或等價 projection 進入
cognitive layer。

## 11. Forbidden Information

禁止進入 Black Shark cognitive path 或正式 UI：

- future price、future trade、future event、hindsight outcome；
- global debug truth、完整 global account registry；
- other actor private Goal／Belief／Memory／Relationship／Portfolio／Risk；
- other actor order owner、private order id、未送出的 OrderIntent；
- full private OrderBook truth；只准 public redaction 與 own projection；
- raw private Belief／confidence／GoalThesis／GoalDecision 的正式 UI projection；
- `Random`、`ThreadLocalRandom`、`Math.random`、`UUID.randomUUID` 等新增 cognition／
  diagnostics entropy。

Test fixture 可以持有 hidden outcome 供事後判讀，但不得把 outcome 回饋給 actor policy。

## 12. Cognitive V1 Purpose

Black Shark Cognitive V1 的 scope 是形成 bounded institutional interpretation，並
服務 Goal evidence：

- trend／flow 是否看起來有延續性；
- accumulation acceptance 是否仍合理；
- distribution／execution friction 是否構成持續 contradiction；
- liquidity／impact 是否仍在 actor 可承受的 bounded context。

它不是 price predictor、BUY／SELL switch、Risk authority、Tactical source、execution
style、OrderIntent generator 或 accounting／matching owner。

## 13. Candidate Belief Propositions

Phase2D.1 定義五個 candidate keys；它們尚未寫入 Java、尚未定 threshold、尚未做
parameter tuning：

| # | Candidate key | 語意 |
|---:|---|---|
| 1 | `black_shark.institutional_trend_persistence.v1` | public trend／return／flow 是否具有可持續 context |
| 2 | `black_shark.accumulation_acceptance.v1` | 在 current capacity 下市場是否仍接受 accumulation thesis |
| 3 | `black_shark.distribution_risk.v1` | adverse public condition 是否持續威脅既有 exposure thesis |
| 4 | `black_shark.liquidity_acceptance.v1` | public spread／depth／flow 是否可能吸收 bounded institutional participation |
| 5 | `black_shark.market_impact_tolerance.v1` | own bounded size 與 public depth／spread 的 footprint 是否仍可接受 |

每一項只產生 Belief state／evidence role；不產生 BUY、SELL、quantity、price、
OrderIntent 或 Risk pause。

## 14. Evidence Sources

| Source | 用途 | 限制 |
|---|---|---|
| `PUBLIC_MARKET` | trend／return／candle／indicator | 只讀已發生 public input |
| `PUBLIC_ORDER_BOOK` | liquidity／impact interpretation | aggregate／redacted levels |
| `PUBLIC_EVENT`／`PUBLIC_NEWS` | event context | 不含 future／未發布事件 |
| `DERIVED_PUBLIC` | bounded spread／depth／flow derivation | 必須可由同 tick public input 重算 |
| `OWN_POSITION` | capacity／exposure／progress context | 只限 own account projection |
| `OWN_EXECUTION` | fill／reject／partial execution friction | post-settlement／next-tick observation |

open order 的語意是 execution pressure，不是 Goal cognition obstruction；也不能
因為 `BUILD + existing SELL` 就直接 invalidate，或因為 `BUILD + existing BUY` 就
假設該 order 屬於 Goal。

## 15. Belief Update Personality

共享的 `ActorBeliefEngine` 可提供：

- deterministic update／decay；
- immutable `BeliefView`；
- bounded capacity／evidence；
- lifecycle `UNKNOWN`／`ACTIVE`／`STALE`／`RETIRED`；
- duplicate update guard 與 stable fingerprint。

Black Shark 需要 actor-specific `BeliefUpdatePolicy`，不能直接沿用 Lao Wang 的
support／contradiction gain、retention、unknown floor、stale threshold 或 retired
threshold。V1 的 priority 是 character coherence、boundedness、replayability，而非
讓 proposition 更快變成 ACTIVE。

## 16. Wrong Belief Semantics

同一 observation sequence 可先支持 trend／accumulation，後續 public observation
才顯示反轉或 liquidity deterioration。Black Shark 可以：

- 暫時維持錯誤 Belief；
- 依後續 evidence decay／contradict／stale；
- 讓錯誤 Belief 形成錯誤 Goal；
- 在 future GOAL_AWARE 中透過既有 Tactical、Risk、Execution、OrderBook 與
  AccountLedger 產生真實但 bounded 的市場影響。

不可用 hindsight truth 修正 tick T 的 actor interpretation，也不可因測試知道未來
就把錯誤 Belief 改判為不可能。

## 17. Lao Wang vs Black Shark Cognitive Difference

| 維度 | Lao Wang | Black Shark |
|---|---|---|
| actor identity | contrarian retail | institutional foreign capital |
| vocabulary | breakout／pressure／liquidity tightening | trend persistence／accumulation／distribution／impact |
| Goal thesis | retail BUILD／REDUCE contradiction | institutional exposure／distribution episode |
| evidence meaning | 反向判斷與個人 thesis | participation capacity、flow、depth 與 execution friction |
| tactical path | retail Tactical + retail execution | institutional Tactical + institutional execution |
| cadence | Lao frozen contract | FOREIGN cooldown／stale cancellation |
| wrong belief | contrarian thesis 可錯 | institutional trend／liquidity／impact interpretation 可錯 |

Black Shark 不可直接複製 Lao Wang 的 proposition key、extractor、interpreter、
coordinator 或 GoalThesis factory。

## 18. GoalThesis

建議 future 使用 actor-private typed `BlackSharkGoalThesis`，以 `goalId` 關聯，
不修改 `AgentGoal` record 來內嵌整個 `BeliefView`：

```text
thesisId / actorId / goalId / goalType
entryEvidenceRole / maintainConditions
contradictionConditions / completionCondition
createdTick / version
```

BUILD thesis 的核心是「在可承受 public liquidity／impact 條件下，institutional
accumulation opportunity 仍具 trend／flow persistence」。REDUCE thesis 的核心是
「在 exposure budget、distribution risk 或 execution friction 惡化時，降低
inventory 是可持續的 position objective」。

completion 永遠依 settled holdings／settled exposure；pending proposal 不算 progress。

## 19. Belief→Goal Mapping

future interpreter 的唯一責任是：

```text
BeliefView + current Goal + settled AccountSnapshot + tactical continuation context
  -> GoalEvidenceAssessment
  -> GoalDecision
```

| Belief context | Goal implication | 不允許 |
|---|---|---|
| trend persistence + accumulation acceptance qualifying | CREATE／KEEP BUILD evidence | `Belief -> BUY` |
| persistent distribution risk + settled no-progress | INVALIDATE BUILD，或在分離 tick 後產生 REDUCE candidate | direct SELL |
| liquidity／impact UNKNOWN | NO_GOAL／uncertain evidence，依 explicit Goal policy | UNKNOWN -> WAIT／PAUSE |
| current REDUCE + recovery evidence | KEEP／completion-first／later invalidate | same-tick BUILD |
| stale／retired only | 不 CREATE；不單獨 invalidate | stale -> execution command |
| Risk active | Risk pause current Goal | Belief -> RiskAssessment |

`GoalDirectionCompatibility` 可保留給 legacy／compatibility mode，但不得成為新
Black Shark cognitive path 的核心 normal-decision engine。

## 20. Lifecycle Reuse

可重用：`AgentGoal`、`GoalType`、`GoalState`、transition API、
`GoalProgressEvaluator`、bounded history 與 settled-progress invariant。

需要 Black Shark adapter：

- thesis mapping、persistence／contradiction policy；
- T+1 creation／activation timing；
- no same-tick opposite replacement；
- institutional pause／resume boundary；
- mutation target 與 private thesis state。

現況 institutional `NamedAgentRuntime` 的同 tick create／activate 與 immediate
replacement 不能無條件重用；它是 future shadow phase 的 required hardening item。

## 21. Tactical Boundary

future production chain 維持：

```text
InstitutionalDecisionSource
  -> BlackSharkTacticalPolicyAdapter
  -> TacticalAssessment
```

Tactical source exactly once per actor／tick。TacticalAssessment 可以作 Goal composite
context、產生 WAIT／HOLD／ALLOWED execution outcome，但不直接 terminalize Goal。

## 22. Risk Boundary

Risk 仍由 `InstitutionalRiskPolicyAdapter` 擁有。Belief engine：

- 不 pause Risk；
- 不建立 defensive order；
- 不使用 hidden global safety truth；
- 不把 unknown liquidity 變成 global block。

若 future Black Shark 有 pause interval，trace 至少要記 `pauseStartTick`、
`pauseEndTick`、reason、risk state、resume／invalidate result；PAUSE 不新增 Goal ID。

## 23. Execution Boundary

Black Shark future Goal-aware route 應維持：

```text
actual Goal + Institutional TacticalAssessment + Institutional RiskAssessment
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
```

`BeliefView`、`BeliefKey`、confidence、GoalThesis 不進 execution package。

目前 Black Shark 沒有實際使用 `ExecutionUrgency`／`ExecutionStyle`。本 phase 不新建
裝飾性 enum；只有當 institutional strategy 實際改變 submission timing、market／limit、
quote offset、partial sizing 或 stale maintenance 時，才在 institutional domain
建立相應責任。既有 `InstitutionalDecision` 的 order type／price offset／cooldown
已提供部分等價能力，未來應先重用，不重複建立無語意的欄位。

## 24. Account/Exposure Boundary

Black Shark cognitive layer 可讀 own account／exposure projection，但不得寫入：

- cash、shares、frozen resource、capacity 或 short position；
- second Trader／Account／Portfolio／OrderBook；
- pending order 與 Goal 的虛構 ownership link。

settled progress 只從 actual settlement 取得。所有 order、fill、cancel、freeze、
partial execution 與 settlement 仍由 existing Trader gateway、`OrderBook`、
`AccountLedger` 決定。

## 25. Market-impact Considerations

目前 Black Shark 已透過 quantity、order type、quote offset、stale cancellation 與
OrderBook 間接造成 institutional market impact，但尚無獨立 cognitive impact model。

future `market_impact_tolerance` 的語意只能是 actor-local interpretation：

- 使用 public aggregate depth／spread、own bounded size／capacity、working pressure；
- 可影響 Goal thesis maintain／contradiction 或 execution context 的 eligibility；
- 不預先宣稱 fill、不寫 price、不 bypass Risk 或 OrderBook；
- true price change 只可由 actual fill；
- public depth 不足時可 UNKNOWN，不能讀 full private book 或 global truth。

## 26. Reuse Matrix

| 元件 | 決策 | 原因 |
|---|---|---|
| `ActorBeliefEngine` | reuse | bounded deterministic foundation |
| `Evidence`／`BeliefKey`／`BeliefView` | reuse | immutable value boundary |
| `BeliefUpdatePolicy` | adapter | Black Shark 不可套 Lao tuning |
| `ActorObservation` projection | reuse shape + adapter | Black Shark 需 institutional extractor |
| `InstitutionalDecisionSource` | reuse | 保留 FOREIGN RNG／source semantics |
| `InstitutionalLegacyCadenceAdapter` | reuse | 保留 cooldown／stale cancellation |
| `BlackSharkTacticalPolicyAdapter` | reuse | existing tactical normalization |
| `InstitutionalRiskPolicyAdapter` | reuse | existing resource／quote authority |
| `InstitutionalExecutionStrategy` | reuse／future small adapter | 不接 Belief，保留 institutional execution |
| `AgentGoal`／`GoalType`／`GoalState` | reuse | lifecycle／progress vocabulary |
| `LaoWangBeliefRuntime`／Extractor／Interpreter | no direct reuse | actor semantics different |
| `LaoWangGoalDecisionCoordinator` | no direct reuse | Lao thresholds／thesis semantics |
| `OrderBook`／`UserAccount`／`AccountLedger` | exact reuse | unique truth owners |

## 27. Generic Extraction Candidates

本 phase 不做 generic extraction implementation。後續只候選純元件：

1. actor-neutral bounded `GoalEvidenceWindow`；
2. pure `GoalDecision`／mutation contract；
3. lifecycle validator（completion-first、T+1、no same-tick reverse）；
4. actor-neutral observation adapter interface。

必須先證明 semantics 相同才抽取；相同名稱但不同 threshold、cadence、risk 或
thesis 的內容維持 actor-specific。

## 28. Actor-specific Components

Phase2D.2 以後預計建立：

- `BlackSharkBeliefRuntime`；
- `BlackSharkBeliefVocabulary`；
- `BlackSharkBeliefUpdatePolicy`；
- `BlackSharkBeliefExtractor`；
- `BlackSharkBeliefGoalInterpreter`；
- `BlackSharkGoalThesis`；
- `BlackSharkGoalDecisionCoordinator` 或 institutional coordinator adapter；
- institutional observation／impact adapter；
- actor-scoped mode／rollback gate；
- private diagnostics／trace collector。

本 phase 沒有建立以上 Java class。

## 29. Architecture Smell Audit

已確認的 Lao Wang-specific leakage：

| 類別 | Leakage | 判定 |
|---|---|---|
| `GoalDecisionAttribution` | 依賴 `LaoWangGoalDecisionCoordinator` constants／enums | future Black Shark 不可直接 import |
| `GoalDecisionMutationAudit` | hard-code `LaoWangActualGoalMutationAdapter.MutationResult` | 先抽 actor-neutral result |
| `GoalShadowTrace` | 使用 Lao coordinator `CandidateFeasibility` | 建 generic 或 Black Shark trace |
| `ShadowGoal`／`GoalThesis` | factory 使用 `GoalThesis.laoWang()` 與 Lao constants | 建 typed Black Shark thesis |
| `ActorObservationAdapter.fromRetailSnapshot` | common projection helper 名稱綁 retail | Black Shark 建 institutional adapter |
| `BeliefRuntimeMode` Javadoc | current wording 偏 Lao Wang | 用 actor-scoped facade；不在本 phase改 default |

這些 dependency 沒有進入現有 Black Shark production path，因此不阻擋
`PASS_DESIGN`；它們是 Phase2D.2／2D.3 implementer 的 compile-time reuse fence。

## 30. Diagnostics Plan

future Black Shark diagnostics 只允許 actor-private／package-local／read-only：

- mode、tick、belief update／duplicate count；
- proposition lifecycle、bounded fingerprint、evidence source／category；
- GoalEvidenceAssessment、GoalDecision、mutation result；
- CREATE／KEEP／PAUSE／RESUME／INVALIDATE／COMPLETED／FAILED／ABORTED／NO_GOAL；
- `proposalTick`、`activationTick`、`terminalTick`、pause interval；
- tactical／risk／goal／execution exactly-once counters；
- Goal lifetime、NO_GOAL episode、conversion、churn、WAIT／HOLD／ALLOWED、orders、fills；
- rollback ownership handoff、same-tick opposite、anti-thrash、duplicate evaluation；
- deterministic mode replay fingerprint。

不記 raw NPC private state 到正式 UI；diagnostics 不得新增 Random、改帳或觸發 decision。

## 31. Characterization Plan

Phase2D.2 的 minimum fixtures：

- same immutable observation → Lao Wang／Black Shark different interpretation；
- UNKNOWN／STALE only → no Goal creation／invalidation；
- persistent trend + flow + capacity → shadow Goal evidence，不直接 order；
- temporary tactical conflict → Goal persistence 與 execution WAIT/HOLD 分開；
- persistent distribution／impact contradiction + settled no-progress → invalidation；
- Risk active／resolved → pause／resume authority separation；
- wrong Belief → possible wrong Goal，但 no hindsight correction；
- information boundary、no RNG insertion、no account／price mutation；
- same seed same Black Shark mode exact replay；
- GoalDecision → mutation one-to-one audit。

正式 seed matrix 預留 `42`、`1001`、`20260911`、`987654 × 1500`，以及
`987654 × 5000/10000`；這些不屬 Phase2D.1 新 activation evidence。

## 32. Phase Compression Plan

| Phase | Scope | Completion gate |
|---|---|---|
| 2D.1 | 本次設計、source audit、reuse fence、shadow plan | `PASS_DESIGN` |
| 2D.2 | Observe-only、Black Shark Belief V1、characterization、boundary／replay | `READY_FOR_SHADOW` |
| 2D.3 | Goal shadow、GoalThesis、shared decision／separate mutation、T+1／no replace | shadow lifecycle pass |
| 2D.4 | GOAL_AWARE actual Goal ownership、institutional execution bridge、rollback／activation gate | `ACCEPT_GOAL_AWARE` 或 review |

每個 phase 都維持 actor-scoped opt-in；不得由 observe-only 自動升級。

## 33. Regression

已通過：

- Black Shark `4×1500` formal parity、`5000` soak、`10000` stability、replay；
- Black Shark risk、rollback、runtime parity、tactical adapter、institutional
  decision／execution／cadence／open-order tests；
- Kevin、Lao Wang、Yongsheng regression；
- existing Phase2B／Phase2C、OrderBook、AccountLedger／UserAccount、settlement、
  price、concurrency、market、UI tests。

完整結果：`448 / 0 / 0 / 2`。

## 34. Remaining Risks

1. proposition threshold、gain、retention 與 lifecycle parameter 尚未 characterization；
2. institutional runtime 的 same-tick create／activate 與 opposite replacement 需在
   shadow 前 harden；
3. common Goal diagnostics 有 Lao Wang compile-time leakage；
4. aggregate public depth 是否足以支援 impact proposition 尚未證明；
5. institutional cadence 與 Belief update ordering 的 exact-once 需在 observe-only 實跑；
6. long NO_GOAL 可能是 personality behavior，不能只用交易量判定；
7. market-impact interpretation 不能被誤解成額外 price／risk truth。

這些是後續 evidence risk，不是本設計 phase 的 unresolved P0/P1 blocker。

## 35. Decision

**PASS_DESIGN**。

Black Shark cognitive reuse architecture 已定義完成，且不需改變目前 production
behavior。Belief foundation 可 reuse；actor-specific interpretation、GoalThesis、
lifecycle adapter 與 institutional execution boundary 已明確分離。

## 36. Recommended Next

推薦：**Phase2D.2 — Black Shark Observe-only Cognitive Characterization**。

Phase2D.2 implementer 只可做：

- institutional observation adapter；
- Black Shark actor-specific Belief V1；
- bounded private diagnostics；
- controlled fixtures、deterministic replay 與 regression。

不得自動開始：Black Shark Goal shadow、GOAL_AWARE activation、Memory、Relationship、
Attention、Career、其他 actor migration 或 Phase2D.3。

## Git Diff Summary

本次預期變更：

- 新增 `docs/architecture/black-shark-cognitive-v1-design.md`；
- 新增本 report；
- 更新 `docs/architecture/phase-2c-roadmap.md`，補上 Phase2C current gate 與 Phase2D.1 current status；
- Java production source：**0 files changed**；
- test source：**0 files changed**；
- no golden rewrite、no `git reset`／`git clean`／`git checkout`。
