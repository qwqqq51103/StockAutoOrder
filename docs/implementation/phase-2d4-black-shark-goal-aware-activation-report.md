# Phase2D.4 — Black Shark GOAL_AWARE Activation Gate

日期：2026-09-14  
Actor：`actor.black_shark_capital`  
Legacy binding：`InstitutionalTraderAI / FOREIGN_1`  
Family：Institutional  
Phase：`2D.4`

Implementation decision：`PASS / ACCEPT_GOAL_AWARE`  
Engine classification：`COHERENT`  
Production default：`LEGACY + BELIEF_OFF`  
Phase2D status：`COMPLETE / BLACK_SHARK_COGNITIVE_AGENT_V1_COMPLETE`

## 1. Executive Result

Phase2D.4 已將 Black Shark 已接受的 Belief-aware Goal decision 接到實際
`AgentGoal` lifecycle，並通過 actor-scoped activation、T+1、single owner、risk
recovery、rollback、determinism、accounting、matching、price 與 regression gate。

正式鏈路為：

```text
Observable Market
  → ActorObservation
  → BlackShark BeliefView
  → BlackSharkGoalEvidenceAssessment
  → shared BlackSharkGoalDecisionCoordinator
  → BlackSharkActualGoalMutationAdapter
  → actual AgentGoal
  → existing Institutional TacticalAssessment
  → existing Institutional RiskAssessment
  → InstitutionalExecutionStrategy
  → ExecutionProposal / OrderIntent
  → InstitutionalTraderAI gateway
  → OrderBook
  → settlement
  → own execution observation at T+1
```

Belief 沒有直接進入 Tactical、Risk、Execution、OrderIntent、Order、Trade 或
price。GOAL_AWARE 與 GOAL_SHADOW 只在相同 immutable input prefix 上要求 decision
parity；一旦 actual order/fill 改變市場，後續市場與 actor 結果自然分歧，這是預期
behavior delta，不是 exact market parity gate。

## 2. Baseline

Phase2D.4 開始前沿用 Phase2D.3 baseline：`491 tests / 0 failures / 0 errors /
2 skipped`。

完成實作後完整 Maven 回歸：`501 tests / 0 failures / 0 errors / 2 skipped`。
其中新增 Phase2D.4 targeted tests 為 10 個：activation gate 7 個、lifecycle
fixture 3 個，結果 `10 / 0 / 0 / 0`。

第一次完整回歸曾由逐 tick price invariant 測試報告 2 個失敗；追查後確認是
`TransactionJournal` 的 1000 筆 bounded history 在新增成交時維持 size=1000，
測試錯把 history size 不變判成沒有 fill。測試已改為比對最後一筆 Transaction ID；
沒有修改 production price、matching 或 accounting code，修正後完整回歸通過。

## 3. Activation Scope

本 phase 僅對 `actor.black_shark_capital` 開放 explicit、actor-scoped、tick-boundary
`GOAL_AWARE`。包含：

- actual `AgentGoal` ownership transition；
- shared Belief-to-Goal decision 與 actual mutation adapter；
- CREATE T / actual activation T+1；
- completion-first、settled-only progress、persistent invalidation、cross-direction
  stabilization、same-direction cooldown；
- Risk-only PAUSE/RESUME、active Goal rollback 與 clean re-entry；
- bounded private diagnostics、mutation audit、pause trace、formal matrix 與 invariant
  regression。

不包含 Belief proposition redesign、Cognitive V1 tuning、P&L optimization、Memory、
Relationship、Attention、Career、formal NPC UI、其他 actor migration 或 production
default rollout。

## 4. GOAL_AWARE Mode / 實際新增／修改 classes

本 phase 新增的 actual Goal-aware production classes：

- `StockMainAction.model.agent.BlackSharkActualGoalMutationAdapter`
- `StockMainAction.model.agent.BlackSharkGoalAwareRuntime`
- `StockMainAction.model.agent.BlackSharkGoalAwareTrace`
- `StockMainAction.model.agent.BlackSharkGoalAwareDiagnostics`
- `StockMainAction.model.agent.BlackSharkGoalAwareDiagnosticsSnapshot`
- `StockMainAction.model.agent.BlackSharkGoalAwareMutationAudit`

本 phase 修改的 production classes：

- `StockMainAction.model.BlackSharkRuntime`
- `StockMainAction.model.InstitutionalRiskPolicyAdapter`
- `StockMainAction.model.StockMarketModel`

本 phase 新增測試：

- `BlackSharkGoalAwareActivationGateTest`：7 tests；正式 `4×1500 + 5000 + 10000`
  與 same-seed replay、mode gate、prefix parity、price/account/order safety。
- `BlackSharkGoalAwareLifecycleTest`：3 deterministic fixtures；risk pause/recovery、
  completion/wrong-belief、pending/paused rollback。

沿用且未另造第二套 policy 的 Phase2D.1–2D.3 domain：
`BlackSharkBeliefRuntime`、`BlackSharkBeliefGoalInterpreter`、
`BlackSharkGoalDecisionCoordinator`、`BlackSharkGoalShadowRuntime`、
`BlackSharkShadowGoalMutationAdapter`、`BlackSharkTacticalReconciliation` 與既有
institutional tactical/risk/execution adapters。

## 5. Final runtime flow

每個 simulation tick 的實際 flow 為：

```text
tick-boundary mode apply
  → enter GOAL_AWARE 時建立 clean aware epoch，或 adopt existing live Goal
  → Black Shark public observation / Belief update
  → existing institutional cadence gate
  → existing InstitutionalDecisionSource（若 cadence allowed）
  → TacticalAssessment；cadence skip 時使用本 tick neutral assessment
  → InstitutionalRiskPolicyAdapter（使用 already-evaluated decision overload）
  → own account/open-order snapshot 與 candidate feasibility
  → BlackSharkGoalEvidenceAssessment
  → BlackSharkGoalDecisionCoordinator（一次）
  → BlackSharkActualGoalMutationAdapter（一次）
  → actual Goal active 且未完成/paused 時才進 InstitutionalExecutionStrategy
  → ExecutionProposal / OrderIntent
  → actor gateway / OrderBook
  → settlement
  → settled progress update
  → own fill observation queue at T+1
```

Institutional loop 的 GOAL_AWARE branch 僅在 Black Shark actor 上執行；Yongsheng、
其他 institutional actor 與所有 retail actor 不會因該 branch 直接改變 private policy。

## 6. Domain ownership / Production Goal Ownership

```text
Observation          → StockMarketModel / public observation boundary
Evidence             → BlackSharkBeliefRuntime
BeliefView           → BlackSharkBeliefRuntime
GoalEvidence         → BlackSharkBeliefGoalInterpreter
GoalDecision         → BlackSharkGoalDecisionCoordinator
Actual Goal mutation → BlackSharkActualGoalMutationAdapter
TacticalAssessment   → existing InstitutionalTacticalPolicyAdapter
RiskAssessment       → existing InstitutionalRiskPolicyAdapter
Execution            → existing InstitutionalExecutionStrategy
OrderIntent gateway  → InstitutionalTraderAI
Matching             → OrderBook
Accounting           → UserAccount / AccountLedger
Settlement           → existing OrderBook/account settlement path
```

Goal-aware runtime 沒有 account、portfolio、matching 或 price write authority。

## 7. GOAL_AWARE Mode matrix

| Mode | Belief | actual Goal owner | execution path |
| --- | --- | --- | --- |
| `BELIEF_OFF` | off；不讀 retained Belief | existing institutional delegate | existing legacy |
| `OBSERVE_ONLY` | on；observe only | existing institutional delegate | existing legacy |
| `GOAL_SHADOW` | on；private shadow Goal | existing institutional delegate | existing legacy |
| `GOAL_AWARE` | on；active | `BlackSharkGoalAwareRuntime` + shared coordinator/adapter | existing institutional execution |

全域/startup default 保持 `LEGACY + BELIEF_OFF`。shared `BeliefRuntimeMode.GOAL_AWARE`
仍不是 global switch；只有 Black Shark 專屬 enum 經 actor-scoped setter 明確要求才可
到達 GOAL_AWARE，並於 tick boundary 套用。

## 8. Existing Actual Goal Ownership Audit / Single Actual Goal Owner

GOAL_AWARE 套用前，existing institutional delegate 是 actual Goal owner。模式切換時：

1. `BlackSharkGoalAwareRuntime.activateFresh()` 建立 clean aware epoch；
2. 若 delegate 有 live `ACTIVE/PAUSED` Goal，aware runtime 以相同 Goal、progress、
   history 與 sequence 接管；
3. delegate 呼叫 `detachCurrentGoalForExternalHandoff()`，不再 mutate 同一個 actual Goal；
4. GOAL_AWARE tick 內只由 aware runtime 的 coordinator + actual mutation adapter
   維護 lifecycle。

因此沒有 legacy policy 與 Belief-aware coordinator 同時 mutate 同一 Goal。實際 owner
為 `BlackSharkGoalAwareRuntime`，其 decision owner 是 `BlackSharkGoalDecisionCoordinator`，
mutation owner 是 `BlackSharkActualGoalMutationAdapter`；final gate label 為
`BELIEF_AWARE_COORDINATOR`。

## 9. Single Coordinator / Shared Decision Engine

GOAL_SHADOW 與 GOAL_AWARE 共用同一個：

```text
BlackSharkBeliefGoalInterpreter
→ BlackSharkGoalEvidenceAssessment
→ BlackSharkGoalDecisionCoordinator
→ typed GoalDecision
```

差異只在 mutation target：

```text
GoalDecision → BlackSharkShadowGoalMutationAdapter
GoalDecision → BlackSharkActualGoalMutationAdapter → AgentGoal transition API
```

adapter 不重新判斷 Belief、confidence、persistence 或 threshold。相同 immutable
`BeliefView`、account snapshot、candidate feasibility、TacticalAssessment、RiskAssessment
的 prefix parity fixture 通過，未維護 ShadowGoalPolicy/AwareGoalPolicy 兩套 business logic。

## 10. Shadow/Aware Decision Parity / Actual Goal Mutation Adapter

`BlackSharkActualGoalMutationAdapter` 只映射 typed lifecycle operation：
`CREATE_SCHEDULED`、`PAUSED`、`RESUMED`、`COMPLETED`、`INVALIDATED` 或
`CONTRACT_MISMATCH`。它：

- 只呼叫既有 `AgentGoal.created/activate/pause/resume/complete/abort` transition API；
- 不建立 OrderIntent，不呼叫 OrderBook，不修改 AccountLedger；
- 不新增 global random UUID；
- 以 `BlackSharkGoalAwareMutationAudit` 對 decision 與 mutation 做一對一核對。

## 11. Goal Creation (CREATE)

符合 frozen Goal envelope 時，T 只產生 deterministic actor-scoped `PendingCreate`：

```text
actual Goal ID = actor.black_shark_capital.goal.N
decision Goal ID = actor.black_shark_capital.shadow.goal.N
```

CREATE decision 與 pending mutation 的 mismatch 在 formal runs 為 0；pending CREATE
不會在 T 變成 actual Goal，也不會讓 T 產生新 Goal-driven OrderIntent。

## 12. T+1 Activation

`BlackSharkActualGoalMutationAdapter.activatePending(...)` 僅接受
`activationTick == proposalTick + 1`，並在 T+1 建立與 activate actual `AgentGoal`。
修正後 `createdTick` 與 `activatedTick` 均為實際 activation boundary；proposal T 留在
private trace/decision metadata。deterministic test 驗證：

```text
GoalDecision.CREATE at T
actual AgentGoal == null at T
actual AgentGoal ACTIVE at T+1
no Goal-driven OrderIntent at T
```

## 13. Goal Keep (KEEP)

KEEP 保留同一 Goal ID、state、progress、lifecycle version 與 activation tick；不重寫
`activationTick`。temporary tactical conflict 只會保留 Goal，後續由 execution strategy
決定 WAIT/HOLD/ALLOWED。

## 14. Goal Completion / Completion-first

`AgentGoal.completed(settledHoldings)` 先於 Belief contradiction、tactical opposite
與 risk context 判斷。settled target 已達成時：

```text
GoalDecision KEEP(reason=COMPLETED)
→ actual mutation COMPLETED
```

不得在同 tick `COMPLETED → INVALIDATE`。completion fixture 驗證 actual Goal 為
`COMPLETED` 且 actual invalidation 為 0。

## 15. Goal Invalidation (INVALIDATE)

V1 frozen envelope：contradiction streak `4`、window count `6/24`，且 settled
no-progress 至少 `6` ticks；completion-first 優先。符合條件時由 coordinator 產生
`INVALIDATE`，adapter 對同一 actual Goal 使用既有 typed
`THESIS_INVALIDATED_OPPOSITE_EVIDENCE` abort。沒有同 tick opposite Goal CREATE、
REPLACE 或 auto reverse。

## 16. Cross-direction Stabilization

上一個 Goal 被 INVALIDATE 後，反向候選必須先經 `5` 個 stable ticks；沒有直接把
BUILD 改成 REDUCE，也沒有把 REDUCE 改成 BUILD。正式 runs 的 same-tick opposite 與
anti-thrash violations 均為 0。

## 17. Same-direction Cooldown

同方向重新 CREATE 沿用 `80` ticks cooldown。第一 activation gate 不調整此 envelope，
也沒有因 long NO_GOAL 自動縮短 cooldown。diagnostics 會記錄 cooldown/no-goal reason，
但不將 descriptive metrics 當作 tuning gate。

## 18. Risk Pause (PAUSE)

Risk 是唯一 pause authority。傳入 defensive/blocked RiskAssessment 時，live actual
Goal 由 `ACTIVE → PAUSED`；不建立新 Goal ID。PAUSE 期間：

- Belief 仍正常更新；
- Goal evidence clock freeze；
- open order 仍只是 execution pressure；
- actual Goal 不會因 UNKNOWN、STALE、CONFLICT 被 Belief 直接 pause。

Phase2D.4 沒有新增另一個 Black Shark max-pause policy；existing institutional risk
policy 的 bounded defensive maintenance/fallback 語意保留。沒有新增 EXIT、
FORCED_EXIT、PANIC_SELL 或新 GoalType，也不會自動 reverse。

## 19. Risk Recovery / Resume (RESUME)

Risk resolved 後按以下順序處理：

```text
completion-first
→ latest Belief thesis check
→ RESUME same Goal ID 或 INVALIDATE same Goal ID
```

`RESUME` 不建立新 Goal、不改 BUILD/REDUCE 方向。lifecycle fixture 驗證 paused
Goal 在 recovery 後以相同 ID、相同 activation tick resume；若 recovery 後 thesis
仍持續矛盾，最終 INVALIDATE 原 Goal。

## 20. Tactical Reconciliation / Tactical Boundary

Tactical source 仍是既有 Institutional source；每個 actor/tick 的 tactical boundary
只記錄一次。既有 institutional cadence gate 可以跳過 source generator，此時採本 tick
neutral `TacticalAssessment`；這是 existing cadence semantics，不是重複評估。

Goal-aware matrix：

| Goal / tactical | Goal decision | Execution proposal |
| --- | --- | --- |
| active Goal + meaningful incompatible tactical | `KEEP` | `WAIT` |
| no actionable / low-confidence / no-op | lifecycle unchanged | `HOLD` |
| compatible actionable tactical + risk clear | `KEEP` | `ALLOWED` |
| no active actual Goal | `NO_GOAL` / pending lifecycle | `HOLD`，不得執行新 Goal |

Tactical opposite 不再直接 terminalize Goal；它只進 composite context。

## 21. Risk Assessment Boundary

`InstitutionalRiskPolicyAdapter` 新增 already-evaluated institutional decision overload，
讓 GOAL_AWARE 使用已有 source decision，而不再為 risk 第二次評估 tactical source。
Risk 每 tick 至多一次；GOAL_AWARE diagnostics 的 targeted/formal duplicate risk count
為 0。Belief 不得建立 risk pause，也不得把 UNKNOWN/STALE/CONFLICT 映射成 risk state。

## 22. Institutional Execution Boundary / Execution Rates

GOAL_AWARE 重用 `InstitutionalExecutionStrategy`，沒有新增 Lao Wang/retail strategy，
也沒有把 BeliefView、BeliefKey 或 confidence 放入 execution input。實際 execution input
仍為 actual Goal、TacticalAssessment、RiskAssessment 與既有 institutional execution
context。

`ExecutionUrgency`／`ExecutionStyle` 沒有新增 Black Shark 專屬裝飾 enum，也沒有只為
diagnostics 保留。現有 `ExecutionProposal` metadata 仍由既有 strategy semantics 產生；
真正影響 execution 的是 risk defensive、WAIT/HOLD/ALLOWED 與既有 institutional
order type、quantity、price mapping。沒有另造第二個 execution authority。

## 23. Open Order Semantics

沿用 `InstitutionalOpenOrderSnapshot` 與既有 gateway/open-order semantics。working order
仍是 active execution pressure，不是 Goal cognition obstruction：不得因
`BUILD + existing SELL` 直接 invalidation，也不得因 `BUILD + existing BUY` 認定 order
屬於 Goal。沒有新增 Goal→Order ownership link；terminal order 或 remaining=0 不會被
當成 active obstruction。retail 的 existing `openOrderCount >= 3` gate 也未受 Black Shark
branch 改寫。

## 24. Settled-only Goal Progress

Goal progress 只使用 `AccountSnapshot` 的 settled holdings。open/frozen order quantity、
pending order 或未結算 execution 不會推進 Goal。所有 formal runs 維持
`initial market inventory = final market inventory = 650000`，account safety assertions
逐 tick 通過。

## 25. Same-tick Recursion / Exactly-once

本 phase 明確阻止：

```text
Goal T → Order T → Fill T → Belief T → Goal T
```

CREATE T 只 schedule；actual execution 至少在 T+1 才有資格。實際成交 facts 只進入
T+1 Belief observation queue。每 actor/tick diagnostics 觀測到：

```text
Belief update       ≤ 1
Tactical boundary   ≤ 1
Risk evaluation     ≤ 1
Goal evaluation     ≤ 1
Goal mutation       ≤ 1
Execution compose   ≤ 1
```

## 26. Wrong Belief

wrong-belief fixture 讓錯誤 Belief 形成錯誤 actual Goal，沒有 test policy 透過 hindsight
把它修正成 truth。錯誤 Goal 可以產生實際 OrderIntent/fill，但仍必須通過既有 Risk、
account、execution、OrderBook 與 settlement boundary；fixture 通過。

## 27. Information Boundary

Black Shark private path 不讀：future price/event/trade、其他 actor private Goal/Belief/
account、full private OrderBook truth、debug truth 或未送出的他人 order。正式 UI 沒有
投影 Belief、confidence、GoalThesis、private GoalDecision、actual private Goal 或
unsubmitted Order；資料只存在 actor-private runtime diagnostics/test seam。

## 28. Opportunity Metric Reconciliation

GOAL_AWARE diagnostics 新增並分開記錄：

```text
rawEvidenceTicks        = assessment 有 raw opportunity 的 ticks
qualifyingEvidenceTicks = 通過 evidence qualification 的 ticks
feasibleCandidateTicks  = selected candidate account eligible 的 ticks
createEligibleTicks     = coordinator 產生 CREATE proposal 的 ticks
actualCreateMutations   = T+1 實際 Goal activation 次數
```

這五個值不是可直接相除的 funnel：`feasibleCandidateTicks` 可以因 account candidate
存在而大於 raw evidence ticks。因此本 gate 的 `Funnel subset validity = NOT_A_FUNNEL`；
只核對 `CREATE → actualCreate` 一對一，不設定 opportunity conversion 百分比 acceptance。

## 29. Lao Semantic Leakage Audit

對 Black Shark production classes 與 `BlackSharkRuntime` 做 actor-specific semantic scan：

```text
BLACK_SHARK_COGNITIVE_PRODUCTION_LEAKAGE = 0
```

沒有讀取 Lao Wang 的 Goal、Belief proposition 或 cognitive state。測試中的跨 actor
比較字串只用於 information-boundary audit，不是 production dependency。

## 30. Goal Lifetime

Goal lifecycle diagnostics 記錄 aggregate 與 `BUILD_POSITION`／`REDUCE_POSITION` by-type
的 p50/p95/max，且 trace/lifetime/no-goal/pause collections bounded。formal summary：

| Run | Goal lifetime p50/p95/max | BUILD n/p50/p95/max | REDUCE n/p50/p95/max |
| --- | ---: | ---: | ---: |
| 42×1500 | 0/0/0 | 0/0/0/0 | 0/0/0/0 |
| 1001×1500 | 0/0/0 | 0/0/0/0 | 0/0/0/0 |
| 20260911×1500 | 0/0/0 | 0/0/0/0 | 0/0/0/0 |
| 987654×1500 | 370/465/465 | 1/370/370/370 | 1/465/465/465 |
| 987654×5000 | 370/465/465 | 1/370/370/370 | 1/465/465/465 |
| 987654×10000 | 370/465/465 | 1/370/370/370 | 1/465/465/465 |

formal test 同時核對 trace ≤128、lifetime/no-goal/pause collections ≤256，均通過。

## 31. NO_GOAL Episodes

長 NO_GOAL 是本 actor 的 accepted characterization residual，主要 reason 為
`PRIMARY_NOT_ACTIVE`，不單獨視為 implementation defect。只有在 strong qualifying
evidence、account candidate、無 risk/cooldown 且 coordinator 應 CREATE 卻沒有 CREATE
時才算 defect；本矩陣未出現 CREATE mismatch。

| Run | NO_GOAL | rate/1000 | reason breakdown | episode p50/p95/max |
| --- | ---: | ---: | --- | ---: |
| 42×1500 | 1500 | 1000 | PRIMARY_NOT_ACTIVE=1500 | 1499/1499/1499 |
| 1001×1500 | 1190 | 793 | PRIMARY_NOT_ACTIVE=1186, INSUFFICIENT_EVIDENCE=4 | 1190/1190/1190 |
| 20260911×1500 | 439 | 293 | PRIMARY_NOT_ACTIVE=435, INSUFFICIENT_EVIDENCE=4 | 439/439/439 |
| 987654×1500 | 661 | 441 | PRIMARY_NOT_ACTIVE=653, INSUFFICIENT_EVIDENCE=8 | 35/621/621 |
| 987654×5000 | 4161 | 832 | PRIMARY_NOT_ACTIVE=4153, INSUFFICIENT_EVIDENCE=8 | 35/4121/4121 |
| 987654×10000 | 6597 | 660 | PRIMARY_NOT_ACTIVE=6585, INSUFFICIENT_EVIDENCE=12 | 35/6558/6558 |

## 32. Goal Churn

輸出中的 churn 為 `CREATE / INVALIDATE / direction reversal per 1000`；formal values
依序為 `0/0/0`、`1/0/0`、`1/0/0`、`1/1/1`、`0/0/0`、`0/0/0`。實際 lifecycle
event count 仍由 `createDecisions`、`invalidateDecisions` 與 mutation audit 保存。
沒有 same-tick opposite、anti-thrash 或 unbounded churn violation；低 churn 與高
NO_GOAL 是本 frozen policy 的行為特徵，不在 gate 期間 tuning。

## 33. WAIT / HOLD / ALLOWED Execution Rates

Black Shark GOAL_AWARE 正式分離：

- `WAIT`：Goal 仍有效，TacticalAssessment 有意義但方向不適合執行該 Goal；
- `HOLD`：沒有可執行 tactical proposal、低信心、不可執行或 no-op；
- `ALLOWED`：Goal、Tactical、Risk 與 institutional execution context 全部可執行；
- `RISK_OVERRIDE`：本 production diagnostics matrix 未出現，Risk pause 由 lifecycle
  PAUSE 表達。

formal ranges：WAIT `0–140`、HOLD `1500–9749`、ALLOWED `0–111`、RISK_OVERRIDE `0`。
其中 `BUILD + bearish/meaningful opposite → WAIT`、`REDUCE + bullish/meaningful
opposite → WAIT` 由 existing institutional execution strategy mapping 驗證；Belief
UNKNOWN/STALE 本身不產生 WAIT/HOLD。

## 34. Orders / Fills / Order Safety

formal ranges：OrderIntent `0–111`、accepted `0–111`、rejected `0`、actor fill
`0–27`。`CREATE` proposal tick 沒有 Goal-driven intent；actual Goal activation 後
才可依 institutional tactical/risk/execution path產生 intent。fills 由 committed
transaction callback 記錄一次，沒有 diagnostics double count；transaction history
本身是 capped 1000 筆，不能用 size 當 fill existence 判斷。

## 35. Accounting Safety

逐 tick gate 通過：

- `cash >= 0`、frozen cash `>= 0`；
- available shares `>= 0`、frozen shares `>= 0`；
- 無 short position、double freeze 或 duplicate settlement；
- Goal 不製造 cash、shares、capacity 或 synthetic position；
- `UserAccount / AccountLedger` 仍是唯一 writable accounting truth。

所有 formal run market inventory 維持 650000；wrong-belief real Goal fixture 也未破壞
accounting safety。

## 36. Market Safety

`OrderBook` 仍是唯一 matching engine；actual Order 只由 actor gateway 提交的 OrderIntent
產生。price invariant 逐 tick 通過：price 改變時最後一筆 Transaction ID 必須改變，
因此 price change 必須伴隨新的 committed fill。沒有新增 direct price mutation、second
matcher 或 test-only price correction。

## 37. Determinism

`seed=42 × 1500` 的兩次 GOAL_AWARE replay 通過 exact canonical state fingerprint。
測試同時涵蓋 transaction、order、account、Goal lifecycle、Belief view 與 diagnostics
state；沒有新增 `Random`、`ThreadLocalRandom`、`Math.random`、`UUID.randomUUID`。

允許 Aware 與 Shadow/Legacy 的 market path diverge；determinism gate 是
`GOAL_AWARE A == GOAL_AWARE B`，不是 `GOAL_AWARE == GOAL_SHADOW` 的市場 exact parity。

## 38. Rollback

已驗證：

```text
GOAL_AWARE
  → GOAL_SHADOW
  → OBSERVE_ONLY
  → BELIEF_OFF
```

mode switch 只在 tick boundary 生效。若有 live actual Goal，採 Option A：以相同 Goal ID、
state、settled progress、history、activation tick handoff 回 existing institutional
delegate；不得靜默刪除。若只有 pending CREATE，會取消 pending 並保留 typed diagnostic，
不建立 actual Goal。離開 GOAL_AWARE 會 reset/park actor-private evidence；BELIEF_OFF
不讀 retained Belief。再次 re-entry 會建立 clean epoch，不會用 stale evidence 自動 CREATE。

## 39. Other Actor Isolation

`StockMarketModel` 的 GOAL_AWARE branch 使用 Black Shark actor identity/type gate；
其他 institutional actor 維持 `investor.makeDecision()`，Kevin、Lao Wang、Yongsheng、
retail、MainForce 與 MarketMaker 沒有直接接到 Black Shark private runtime。其他 actor
若因公開市場成交/價格改變而間接受影響，屬合法 public-market effect；private mode、
Belief、Goal 或 account state 沒有直接寫入。

## 40. 4×1500 formal matrix

| Seed×ticks | CREATE/actual | COMPLETE | INVALIDATE/actual | PAUSE/RESUME | NO_GOAL (rate/1000) | WAIT/HOLD/ALLOWED | Intent accepted/rejected/fills | sameTick/antiThrash/duplicates |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 42×1500 | 0/0 | 0 | 0/0 | 0/0 | 1500 (1000) | 0/1500/0 | 0/0/0/0 | 0/0/0 |
| 1001×1500 | 1/1 | 0 | 0/0 | 0/0 | 1190 (793) | 11/1475/14 | 14/14/0/1 | 0/0/0 |
| 20260911×1500 | 1/1 | 0 | 0/0 | 0/0 | 439 (293) | 46/1431/23 | 23/23/0/4 | 0/0/0 |
| 987654×1500 | 2/2 | 1 | 1/1 | 0/0 | 661 (441) | 31/1436/33 | 33/33/0/8 | 0/0/0 |

每列最後的 zero triple 依序為 `same-tick opposite / anti-thrash / duplicate total`；
細分 duplicate counters（Belief/Tactical/Risk/Goal evaluation/Goal mutation）全部為 0。

## 41. 5000 run

`987654 × 5000`：CREATE/actual `2/2`、COMPLETE `1`、INVALIDATE/actual `1/1`、
PAUSE/RESUME `0/0`、NO_GOAL `4161`（`832/1000`）、WAIT/HOLD/ALLOWED
`31/4936/33`、OrderIntent/accepted/rejected/fills `33/33/0/8`、Goal lifetime
`370/465/465`、NO_GOAL episode `35/4121/4121`、opportunity
`2368/52/847/2/2`、source evaluations `656`、cadence gate blocks `8688`。

## 42. 10000 run

`987654 × 10000`：CREATE/actual `3/3`、COMPLETE `1`、INVALIDATE/actual `1/1`、
PAUSE/RESUME `0/0`、NO_GOAL `6597`（`660/1000`）、WAIT/HOLD/ALLOWED
`140/9749/111`、OrderIntent/accepted/rejected/fills `111/111/0/27`、Goal lifetime
`370/465/465`、NO_GOAL episode `35/6558/6558`、opportunity
`5354/75/3415/3/3`、source evaluations `1321`、cadence gate blocks `17358`。

## 43. Regression

最終驗證證據：

- targeted Phase2D.4：`10 tests / 0 failures / 0 errors / 0 skipped`；
- full Maven：`501 tests / 0 failures / 0 errors / 2 skipped`；
- Phase2D.2/2D.3 Black Shark Belief、Shadow、rollback、parity、long-run 與 legacy
  tests：PASS；
- institutional execution/risk/cadence、OrderBook/accounting、Kevin、Lao Wang、
  Yongsheng 與既有 Phase2B regression：PASS；
- `mvn -q -DskipTests compile`：PASS；
- `git diff --check`：PASS（僅有既有 CRLF/LF normalization warning，無 whitespace error）。

GOAL_SHADOW、OBSERVE_ONLY、BELIEF_OFF 仍可用，未因 GOAL_AWARE activation 刪除 shadow
infrastructure，也未改變 production default。

## 44. Remaining Risks

1. Black Shark Aware 長 NO_GOAL 仍以 `PRIMARY_NOT_ACTIVE` 為主；這是 frozen V1
   characterization residual，尚未以 tuning 或 P&L 目標處理。
2. 本次 random formal matrix 沒有自然產生 Aware PAUSE interval；Risk PAUSE、KEEP
   paused、RESUME 與 recovery 後 INVALIDATE 由 deterministic lifecycle fixture 驗證，
   後續 rollout 仍應保留 targeted risk soak。
3. source evaluation 數量受既有 institutional cadence gate 影響；本 phase 將 tactical
   boundary exactly-once 與 source generator skip 分開記錄，沒有把 cadence skip 誤報成
   duplicate。
4. transaction history 是 bounded 1000 筆；長跑分析必須使用 actor-private fill
   diagnostics 或 transaction identity，不可用 history size 推論成交。
5. GOAL_AWARE 尚未成為 default；rollout 需要獨立 sign-off，不在 Phase2D.4 自動發生。

## 45. Activation Decision / Production Default / Recommended Next

### Activation Decision

本 phase gate 結論：

```text
Phase2D.4                         = PASS
Black Shark GOAL_AWARE            = ACCEPT_GOAL_AWARE
Engine classification              = COHERENT
Production default                 = LEGACY + BELIEF_OFF
Remaining blocker                  = NONE
Phase2D                            = COMPLETE
```

### Production Default

這代表 Black Shark 存在安全、可回滾、架構邊界完整的 actor-scoped GOAL_AWARE mode，
不代表立即 rollout 為 default，也不宣稱優於 Legacy/Shadow。

### Recommended Next

建議下一步只另行進行 controlled rollout decision；本 phase 完成後停止，不自動開始 Memory、Relationship、
Attention、Career、formal UI 或其他 actor migration。
