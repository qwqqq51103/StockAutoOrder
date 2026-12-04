# Black Shark GOAL_AWARE V1 Contract

狀態：**Phase2D.4 ACCEPT_GOAL_AWARE（actor-scoped opt-in）**  
日期：2026-09-14  
Actor：`actor.black_shark_capital`  
Legacy binding：`InstitutionalTraderAI / FOREIGN_1`  
Production default：`LEGACY + BELIEF_OFF`

本文件是 Black Shark 從 Goal Shadow 進入實際 `AgentGoal` lifecycle 的正式邊界。它不改變
全域 startup default，也不授權其他 actor、Memory、Relationship、Attention 或 Career
migration。

## 1. Baseline and scope

Phase2D.1 的 actor-specific cognitive design、Phase2D.2 的 observe-only Belief V1 與
Phase2D.3 的 Goal Shadow V1 已 frozen/accepted。本 phase 只把已接受的 Belief-aware
Goal decision 接到既有 actual Goal domain；不重寫 Black Shark cognitive vocabulary、
threshold、Institutional framework、OrderBook 或 accounting。

允許的唯一 cognition-to-production bridge 是：

```text
ActorObservation → Evidence → BeliefView
    → BlackSharkGoalEvidenceAssessment → GoalDecision → actual AgentGoal
```

之後仍是既有 institutional path：

```text
actual AgentGoal → Institutional TacticalAssessment
    → Institutional RiskAssessment → InstitutionalExecutionStrategy
    → ExecutionProposal → OrderIntent → InstitutionalTraderAI gateway
    → OrderBook → settlement → own execution observation at T+1
```

Belief 不得直接進入 Tactical、Risk、ExecutionProposal、quantity、price、order type、
OrderIntent、Order、Trade 或 price mutation。

## 2. Actor-scoped mode contract

`BlackSharkBeliefRuntimeMode` 是 Black Shark 專屬的 explicit、tick-boundary gate：

| mode | Belief | actual Goal owner | execution path |
| --- | --- | --- | --- |
| `BELIEF_OFF` | off；不讀 retained Belief | existing/legacy Institutional owner | existing path |
| `OBSERVE_ONLY` | active | existing/legacy Institutional owner | existing path |
| `GOAL_SHADOW` | active | existing/legacy actual owner；private shadow only | existing path |
| `GOAL_AWARE` | active | `BlackSharkGoalAwareRuntime` | existing institutional execution |

呼叫 `StockMarketModel.setBlackSharkBeliefRuntimeMode(GOAL_AWARE)` 只會建立 pending
request；下一個 simulation tick 開始前才套用。shared `BeliefRuntimeMode.GOAL_AWARE`
仍被拒絕，避免 accidental global activation。`GOAL_SHADOW` 不會自動升級。

`BlackSharkRuntimeMode` 的既有 `LEGACY/CANDIDATE` compatibility selector 保留不變；
它不是 GOAL_AWARE 的 global switch。GOAL_AWARE branch 只在 institutional loop 對
Black Shark stable actor identity dispatch，其他 institutional actor 不會共享此模式。

## 3. Single actual Goal ownership

GOAL_AWARE 啟用前，`NamedAgentRuntime`/既有 Institutional delegate 是 actual Goal
owner。GOAL_AWARE 套用時，runtime 先將既有 live Goal detach，再由
`BlackSharkGoalAwareRuntime` 接管。GOAL_AWARE tick 內不呼叫會 mutate same Goal 的
legacy `NamedAgentRuntime.prepareInstitutional`；因此不存在雙 owner。

離開 GOAL_AWARE 時，`BlackSharkGoalAwareRuntime.handoffState()` 在 mode boundary：

1. pending CREATE 尚未 activation 時取消，並留下 typed audit state；
2. live `ACTIVE/PAUSED` Goal 以相同 Goal ID、state、progress、history、activationTick
   交回 existing `NamedAgentRuntime`；
3. 沒有 live Goal 時不產生虛構 terminal transition；
4. actor-private aware coordinator、thesis projection 與 diagnostics reset。

因此 mode switch 不會靜默刪除合法 actual Goal。重新進入 GOAL_AWARE 會建立 clean
cognitive decision epoch；不會拿舊 Belief/evidence 自動 CREATE。

## 4. Shared decision engine and mutation split

Shadow 與 Aware 共用同一個：

```text
BlackSharkBeliefGoalInterpreter
        ↓
BlackSharkGoalDecisionCoordinator
        ↓
typed GoalDecision
```

同一組 immutable `BeliefView`、account snapshot、candidate feasibility、
`TacticalAssessment` 與 `RiskAssessment` 必須得到相同 `GoalDecision`。差別只在 mutation
target：

```text
GoalDecision → BlackSharkShadowGoalMutationAdapter
GoalDecision → BlackSharkActualGoalMutationAdapter → AgentGoal transition API
```

`BlackSharkActualGoalMutationAdapter` 不重新判斷 Belief、confidence、threshold、
persistence、tactical direction 或 risk；它只將 typed operation 翻譯為既有
`AgentGoal` transition。它不提交 OrderIntent，也不接觸 OrderBook/account truth。

## 5. Goal lifecycle contract

- `CREATE`：在 T 只建立 deterministic actor-scoped `PendingCreate`；actual Goal 在 T+1
  boundary 以 `actor.black_shark_capital.goal.N` 建立並 `ACTIVE`。T 不可執行新 Goal。
- `KEEP`：維持同一 Goal ID 與 activation tick；不重寫 lifecycle metadata。
- `COMPLETED`：settled target 已達成時由 completion-first 優先處理；使用 existing
  typed `TARGET_REACHED` reason，不能同 tick 再 `INVALIDATE`。
- `INVALIDATE`：只在 frozen contradiction/no-progress envelope 滿足時，將同一 actual
  Goal 以 existing typed `THESIS_INVALIDATED_OPPOSITE_EVIDENCE` abort；不建立 opposite
  Goal。
- `PAUSE`/`RESUME`：只由傳入 `InstitutionalRiskPolicyAdapter` 的 defensive/resolved
  risk context 產生；沿用同一 Goal ID，pause 期間 evidence clock freeze，Belief 仍更新。
- `REPLACE`：Black Shark V1 unreachable/unused；反向 Goal 必須先 terminalize，之後經
  stabilization/cooldown 在較後 tick CREATE。

Goal progress 僅使用 settled holdings/account snapshot。working/open order 是 execution
pressure，不是 cognition obstruction，也不製造假 `Goal → Order` ownership link。

## 6. Frozen evidence envelope

本 phase 不調參，沿用 Phase2D.3 frozen contract：

```text
evidence window                  = 24 ticks
CREATE support streak            = 3
CREATE support count             = 5 / 24
INVALIDATE contradiction streak  = 4
INVALIDATE contradiction count   = 6 / 24
settled no-progress              = 6 ticks
cross-direction stabilization    = 5 ticks
same-direction cooldown          = 80 ticks
target cap                      = 8000 shares
```

五個 Black Shark propositions、BeliefUpdatePolicy V1、gain/retention、UNKNOWN/STALE/
RETIRED semantics 全部保持 frozen。UNKNOWN/STALE/RETIRED 只影響 Goal evidence
qualification/no-goal attribution，不能自行變成 Risk pause、WAIT 或 HOLD。

## 7. Tactical, Risk and execution boundaries

Tactical 來源仍是既有 `BlackSharkTacticalPolicyAdapter`/Institutional decision source，
每 actor/tick 至多一次；Belief 不重算 Tactical。當 actual Goal active：

```text
compatible actionable tactical → existing institutional proposal may be ALLOWED
meaningful opposite tactical   → Goal KEEP；execution disposition = WAIT
neutral/no actionable           → HOLD
```

Risk 唯一 pause/recovery authority 是 `InstitutionalRiskPolicyAdapter`。Goal-aware path
使用其 already-evaluated decision overload，避免 tactical source 被第二次評估；Risk
每 tick 至多一次。Risk active 會 pause actual Goal，risk resolved 後先 completion-first、
再以 latest thesis 決定 RESUME 或 INVALIDATE，不自動反轉 Goal。

Execution 繼續使用 `InstitutionalExecutionStrategy`，不新增 retail strategy。既有
institutional decision source/strategy/gateway 保有 quantity、quote、order type、
cadence、open-order gate 與 submission semantics。`ExecutionUrgency/ExecutionStyle`
只沿用既有 `ExecutionProposal` metadata；本 phase 不新增裝飾性 Black Shark enum，也不
讓 Belief 讀寫這些欄位。

## 8. OrderBook, accounting and price truth

- `OrderBook` 是唯一 matching engine；actual gateway 的 OrderIntent 才能產生 Order。
- `UserAccount/AccountLedger` 是唯一 writable accounting truth；Goal 不能製造 cash、
  shares、capacity 或 short position。
- settlement 一次完成；own fill 在 T 成交後只於 T+1 進入 Belief observation queue。
- price 只能因實際 fill 改變；market/account/order/inventory invariant 必須在 Aware
  分叉後仍成立。
- Open orders 依 `NEW/OPEN/PARTIALLY_FILLED` 且 remaining > 0 判斷 working；terminal
  orders 不造成 stale obstruction。

## 9. Determinism and information boundary

Goal-aware cognition、coordinator、Goal ID 與 diagnostics 不新增 `Random`、
`ThreadLocalRandom`、`Math.random` 或 `UUID.randomUUID`。same seed + same GOAL_AWARE
mode 必須 exact replay；與 Shadow/Legacy 在 actual market divergence 後不要求 market
parity。

Black Shark private path 不讀 future price/event/trade、其他 actor private Goal/Belief/
account、full private OrderBook truth、MainForce hidden stage 或 debug truth。正式 UI 不
投影 Belief、confidence、GoalThesis、private GoalDecision、unsubmitted order；這些只
存在 actor-private diagnostics/test seam。

## 10. Bounded diagnostics and acceptance

Diagnostics 是 bounded actor-private trace，記錄 lifecycle operation、Goal lifetime
(ALL/BUILD/REDUCE)、NO_GOAL episode/reason、WAIT/HOLD/ALLOWED、OrderIntent、accepted/
rejected/fills、pause interval、mutation audit、duplicate counters 與 source cadence。
Opportunity metrics 使用明確命名：`rawEvidenceTicks`、`qualifyingEvidenceTicks`、
`feasibleCandidateTicks`、`createEligibleTicks`、`actualCreateMutations`；它們不是宣稱
subset relationship 的 funnel。

本 contract 的 activation gate：single owner、shared decision parity、T+1、
completion-first、settled-only、Risk-only pause、no same-tick opposite/new execution、
exact-once、rollback、determinism、account/order/market safety、information boundary
與 4×1500 + 5000 + 10000 全部通過。接受只代表 safe actor-scoped mode 存在；default 仍
`LEGACY + BELIEF_OFF`。

## 11. Out of scope and reopen triggers

本 phase 不開始：Black Shark default rollout、第三名 actor、Lao Wang/Kevin/Yongsheng
behavior change、Memory、Relationship、Attention、Career、formal NPC UI、P&L tuning
或 generic Institutional refactor。

若 future work 需要改變 OrderBook/account ownership、引入 persistent cognitive state、
改變 frozen envelope、讓 Belief 越過 Goal boundary，必須重新開 architecture/phase
review；不得以本 contract 推論額外授權。
