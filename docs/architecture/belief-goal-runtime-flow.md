# Phase 2C.4 — Belief-aware Goal Runtime Flow

日期：2026-09-13
狀態：**TARGET FLOW DESIGNED；CURRENT PRODUCTION FLOW UNCHANGED**
scope：`actor.lao_wang` only

## 1. Flow status

本文件同時標示兩條 flow：

- **Current verified flow**：Phase2C.3／Phase2B 現在實際執行的 flow。Belief observe-only
  更新後被丟棄；Goal 不讀 Belief。
- **Target Phase2C.5 shadow／future aware flow**：本 phase 設計的 tick order。先以
  isolated shadow state 驗證，不直接替換 production path。

Phase2C.4 沒有修改 `StockMarketModel`、`LaoWangRuntime`、`NamedAgentRuntime` 或任何
production enum，因此兩者不可在本文件中被混稱為已實作。

## 2. Current verified production flow

目前 Lao Wang actor boundary 的實際順序如下：

```text
tick T start
  -> apply Lao Wang Belief mode at tick boundary
  -> establish existing MarketSnapshot / AccountSnapshot cut
  -> build ActorObservation (only when OBSERVE_ONLY)
  -> deliver queued T-1 own execution observations
  -> LaoWangBeliefExtractor
  -> ActorBeliefEngine.updateAtMostOnce(T)
  -> discard immutable BeliefView before Goal path
  -> legacy or Phase2B candidate source / NamedAgentRuntime
  -> TacticalAssessment / RiskAssessment / ExecutionProposal
  -> OrderIntent -> existing Trader gateway
  -> OrderBook matching
  -> UserAccount / AccountLedger settlement and price mutation
  -> queue own accepted/fill facts for T+1
```

在 current Phase2B candidate path，`ensureGoalBeforeStrategy` 仍可能在 tactical source
前先處理 Goal；`LaoWangGoalLifecyclePolicy` 的 tactical continuation 也仍是目前 Goal
invalidation evidence owner。這些都是 Phase2C.5 implementation 的 gap，不在 Phase2C.4
偷偷修 production。

## 3. Target flow: one actor, one decision cycle

Phase2C.5 的 shadow／future aware implementation 必須遵守：

```text
T start
  1. apply actor mode at tick boundary
  2. establish one immutable public/own observation cut
  3. deliver only queued own observations from T-1
  4. ActorObservationAdapter -> ActorObservation
  5. LaoWangBeliefExtractor -> Evidence
  6. ActorBeliefEngine.updateAtMostOnce(T)
  7. immutable BeliefView
  8. GoalBeliefInterpreter -> GoalEvidenceAssessment
  9. Goal evaluation exactly once -> immutable GoalEvaluationFrame
       (candidate/thesis/lifecycle inputs only; no mutation)
 10. read current Goal lifecycle state and settled GoalProgress once
 11. normalized legacy source -> TacticalAssessment exactly once
 12. RiskPolicy -> RiskAssessment exactly once
 13. LaoWangGoalDecisionCoordinator resolves the one composite GoalDecision
       and applies at most one Goal lifecycle transition
 14. Goal + TacticalAssessment + RiskAssessment
       -> GoalAwareRetailExecutionStrategy
       -> ExecutionProposal
       -> OrderIntent
 15. existing Trader gateway -> OrderBook matching
 16. AccountLedger / UserAccount settlement
 17. after settlement, record goal progress and queue own facts for T+1
T+1
  -> deliver queued facts before the next pre-decision Belief update
```

### 3.1 Exactly-once rules

- 每 actor／tick 只有一個 observation cut。
- 每 actor／tick 只有一次 `ActorBeliefEngine.updateAtMostOnce`。
- 每 actor／tick 只有一次 `GoalBeliefInterpreter` evaluation。
- 每 actor／tick 只有一次純 `GoalEvaluationFrame`；它不直接 mutate Goal。
- 每 actor／tick 只有一次 `TacticalAssessment` source evaluation；不要為 Belief、Goal、
  execution 各呼叫一次 stateful `BotDecision` source。
- 每 actor／tick 只有一次 `RiskAssessment` evaluation。
- `GoalDecisionCoordinator` 只在 Tactical/Risk input 已完成後做一次 composite decision；
  這是同一次 Goal lifecycle evaluation 的 finalization，不得重新呼叫 interpreter 或
  重新讀取 stateful source。
- 每 actor／tick 對同一 Goal 只有一次 `GoalDecision`／lifecycle mutation。
- settlement 不在同 tick 觸發第二次 cognition；own accepted/fill facts 一律 queue 到 T+1。

## 4. Target decision precedence

`LaoWangGoalDecisionCoordinator` 的順序固定如下：

```text
START
  -> verify actor/tick/Goal identity
  -> COMPLETION_FIRST from settled holdings
  -> if risk active or Goal PAUSED: PAUSE / defensive maintenance path
  -> read latest BeliefEvidenceAssessment + TacticalContinuationSignal
  -> if no current Goal:
       account candidate?
         no  -> NO_GOAL
         yes -> belief thesis gate + stability gate
                  pass -> CREATE (new Goal starts at boundary)
                  fail -> NO_GOAL
  -> if current Goal:
       risk still frozen? -> KEEP_PAUSED / no replacement
       thesis conflict/unknown/stale? -> KEEP
       unified persistent contradiction + no progress? -> INVALIDATE
       otherwise -> KEEP
  -> terminal Goal from previous tick?
       wait one tick, then apply replacement/candidate stability rules
```

### 4.1 Completion-first example

如果 settled holdings 在 T 已達成 BUILD target，同一 T 的 Belief 可能同時顯示 genuine
breakout、tactical SELL 或 risk pressure；結果仍是 `COMPLETED / TARGET_REACHED`。任何
Belief invalidation evidence 只能留在 bounded diagnostics，不得覆蓋完成結果。

### 4.2 No same-tick opposite Goal

若 BUILD Goal 在 T 通過 invalidation：

```text
T:       BUILD ACTIVE -> ABORTED(THESIS_INVALIDATED_...)
T:       zero new Goal, zero opposite intent
T+1:     evaluate candidate; cross-direction stability starts
T+3+:    only after selected stable window may REPLACE/CREATE
```

既有 same-direction cooldown 仍為 50 ticks。`T+1` 的 candidate 也不能因一個 tactical
signal 或單一 Belief 建立 REDUCE。

## 5. Risk pause flow

```text
NORMAL Goal
  -> RiskAssessment active
  -> Goal PAUSED
  -> bounded defensive maintenance (existing execution/risk rules)
  -> Belief may update once per tick
  -> Goal evidence streak / age / progress clocks freeze
  -> risk exposure/open-order/hysteresis/stable-tick recovery
     ├─ unresolved -> PAUSED
     ├─ max pause reached -> PAUSED + fallback diagnostic
     └─ resolved -> resume boundary
                         -> completion-first
                         -> latest BeliefGoal assessment
                         ├─ thesis valid -> RESUME original Goal
                         ├─ contradiction gate -> INVALIDATE original Goal
                         └─ insufficient/conflict -> keep conservative state until next normal tick
```

max-pause fallback 不是新 Goal：

- 不自動 Resume；
- 不自動 BUILD→REDUCE；
- 不新增 EXIT／FORCED_EXIT／PANIC_SELL；
- 不因一個 tactical／belief signal 造新 Goal；
- 可繼續 bounded defensive maintenance；
- 必須留 `MAX_PAUSE_FALLBACK_PENDING`／`MAX_PAUSE_FALLBACK_ACTIVE` private trace。

Belief uncertainty 不得進入這條 risk pause path；`UNKNOWN` 只影響 Goal evidence eligibility。

## 6. Execution flow after Goal decision

`GoalDecision` 完成後，execution 仍由既有 Phase2B.2 composition 負責：

```text
GoalDecision (lifecycle only)
  + current AgentGoal snapshot
  + TacticalAssessment
  + RiskAssessment
       |
       v
GoalAwareRetailExecutionStrategy
       |
       +-- compatible actionable + feasible -> ALLOWED
       +-- incompatible but meaningful       -> WAIT
       +-- HOLD/no-op/low confidence/gate     -> HOLD
       +-- risk defensive                    -> RISK_OVERRIDE
       v
ExecutionProposal -> OrderIntent -> existing submission gateway
```

BeliefView 不被 strategy 讀取；strategy 不知道 proposition key、belief confidence 或
thesis evidence source。這是避免 Belief→Order 偷渡的最後邊界。

## 7. Settlement and progress flow

OrderBook 完成撮合後：

1. 寫入既有 AccountLedger／UserAccount；
2. 只有 settled holdings 可更新 `GoalProgress`；
3. `GoalProgress.completed()` 可在 settlement observer 使 Goal 完成，但仍遵守
   completion-first 與一次 lifecycle transition；
4. own accepted/fill/cancel/reject facts 只 queue 給 T+1 的 Belief observation；
5. 不用 pending order、frozen cash、accepted quantity、mark-to-market 或 price movement
   假裝 Goal progress。

## 8. GOAL_SHADOW flow

`GOAL_SHADOW` 是 Phase2C.5 target，不是 Phase2C.4 implementation。它的 execution：

```text
actual observation -> actual frozen BeliefView
                         |
                         +-> existing path (unchanged)
                         |
                         +-> isolated Lao Wang Goal shadow state
                               -> GoalEvidenceAssessment
                               -> GoalDecision proposal
                               -> metrics / bounded trace only
```

Shadow path 必須：

- 不呼叫會改 actual `AgentGoal` 的 transition method；
- 不建立 actual Goal ID、OrderIntent 或 pending order；
- 不呼叫 OrderBook、AccountLedger、price setter 或 execution gateway；
- 不改 actual account／holdings／open-order state；
- 不消耗 Random，也不改 legacy source evaluation count；
- 使用 deterministic synthetic sequence 或 read-only current snapshots；
- 若 shadow accumulator 需要 state，只能存在 actor-local shadow state，並在 mode boundary
  reset／versioned。

## 9. Mode transition and rollback flow

```text
BELIEF_OFF
  -> no adapter / no update / no Belief read

OBSERVE_ONLY
  -> update private view -> discard before Goal

GOAL_SHADOW
  -> update private view -> isolated Goal decision -> discard mutation

GOAL_AWARE (reserved)
  -> only after shadow parity, invariant regression and activation sign-off
```

切換在 tick boundary 套用。回滾時：

1. finish current tick，不在中途改 mode；
2. next boundary reset actor-local shadow／Belief state according to mode contract；
3. `BELIEF_OFF` 不讀 retained Belief／shadow state；
4. actor 回到 Legacy、Phase2B compatibility 或 Phase2B.2 goal-aware path；
5. other Retail／Kevin／Black Shark／Yongsheng 不受影響。

## 10. Canonical pause interval trace

Phase2C.4 只定義 trace schema，不執行 formal 4×1500／5000 activation run。每個 closed
或 open interval 的 bounded private row：

```text
CanonicalPauseInterval {
  actorId
  goalId
  startTick
  endTick?                 // open interval uses absent value
  durationTicks
  riskCause
  startRiskState / endRiskState
  startExposure / endExposure
  startOpenOrders / endOpenOrders
  defensiveProposalTicks
  defensiveIntentTicks
  defensiveCommittedFills
  recoveryStableTicks
  maxPauseReached
  closed
  outcome = RESUMED | INVALIDATED_AFTER_RECOVERY | STILL_PAUSED | FALLBACK_PENDING
}
```

Trace 的輸出排序固定為 `(actorId, goalId, startTick)`；不依賴 map order，不進正式 UI。

## 11. Targeted file plan for Phase2C.5

以下是 implementation plan，不是本 phase 的修改清單：

| future file / class | responsibility | guard |
|---|---|---|
| `model/agent/GoalThesis` | immutable bounded thesis contract | 不放 Belief engine/reference |
| `model/agent/GoalEvidenceAssessment` | normalized role-level result | 不放 raw Evidence |
| `model/agent/GoalDecision` | one lifecycle proposal | 不放 OrderIntent |
| `model/agent/policy/LaoWangBeliefGoalPolicy` | actor-specific interpreter | 只讀 BeliefView + scoped context |
| `model/agent/policy/LaoWangGoalDecisionCoordinator` | sole Goal lifecycle owner | completion/risk/separation precedence |
| `LaoWangGoalLifecyclePolicy` adapter seam | expose typed tactical continuation signal | compatibility path unchanged |
| `LaoWangBeliefRuntime` | add actor-local shadow mode | mode boundary + bounded state |
| `LaoWangRuntime` | pass immutable view to shadow/aware seam | no account/model leakage |
| `NamedAgentRuntime` | one decision-cycle integration | source/risk exactly once |
| `StockMarketModel` | actor-scoped mode wiring | default OFF/legacy |
| Phase2C.5 test fixtures | pure, shadow, parity, long-run, conflict, rollback | no truth correction |

本 phase 未建立以上 Java classes，也未改 enum wiring。`BeliefRuntimeMode.GOAL_AWARE` 現在
仍保留 reserved guard。
