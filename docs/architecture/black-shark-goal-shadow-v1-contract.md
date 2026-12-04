# Phase2D.3 — Black Shark Goal Shadow V1 Contract

日期：2026-09-14
Actor：`actor.black_shark_capital`；legacy binding：`InstitutionalTraderAI / FOREIGN_1`
Phase：`2D.3`
狀態：**IMPLEMENTED / ACCEPT_BLACK_SHARK_SHADOW**
Production default：**LEGACY + BELIEF_OFF**
GOAL_AWARE：**NOT AUTHORIZED / NOT ACTIVATED**

本文件是 Black Shark Phase2D.3 的 current contract。它把 Phase2D.1 的 reuse
設計與 Phase2D.2 已接受的 Cognitive V1，收斂成 actor-local、shadow-only 的
Belief → Goal lifecycle seam。Shadow Goal 只供 characterization、rollback 與
下一個 activation gate 的輸入；它不是 production `AgentGoal`，也不是交易命令。

## 1. Decision and scope

本 phase 只驗證以下鏈路：

```text
Observable Market
  -> BlackSharkObservationAdapter
  -> Evidence
  -> frozen BlackSharkBeliefRuntime / BeliefView
  -> BlackSharkBeliefGoalInterpreter
  -> BlackSharkGoalEvidenceAssessment
  -> BlackSharkGoalDecisionCoordinator
  -> BlackSharkShadowGoalMutationAdapter
  -> private BlackSharkShadowGoal
```

這條 shadow chain 在 private Goal lifecycle 後停止。後續 production path 仍按原有
Institutional route 執行：

```text
existing InstitutionalDecisionSource
  -> BlackSharkTacticalPolicyAdapter / TacticalAssessment
  -> InstitutionalRiskPolicyAdapter / RiskAssessment
  -> InstitutionalExecutionStrategy
  -> OrderIntent
  -> OrderBook
  -> AccountLedger / UserAccount settlement
```

本 phase in scope：Black Shark 的 GoalThesis、Belief-to-Goal interpreter、typed
candidate、shared decision shape、shadow lifecycle、T+1 activation、cross-direction
separation、same-direction cooldown、risk pause/resume shadow trace、bounded
diagnostics、actor-scoped mode gate、rollback、formal characterization。

本 phase out of scope：actual `AgentGoal` mutation、GOAL_AWARE、Belief 直接進入
Tactical/Risk/Execution/OrderIntent、Memory、Relationship、Attention、Career、正式
NPC UI、P&L tuning、其他 actor migration、OrderBook 或帳務重寫。

## 2. Mode contract

Black Shark 使用 actor-local `BlackSharkBeliefRuntimeMode`：

| Mode | Belief | Shadow Goal | Actual production route |
| --- | --- | --- | --- |
| `BELIEF_OFF` | off | off | existing legacy |
| `OBSERVE_ONLY` | on | off | existing legacy |
| `GOAL_SHADOW` | on | on, private only | existing legacy |

全域 startup default 保持 `LEGACY + BELIEF_OFF`。`GOAL_SHADOW` 必須由 Black Shark
actor-scoped setter 明確要求，並於下一個 tick boundary apply；`OBSERVE_ONLY` 不會
自動升級。shared `BeliefRuntimeMode.GOAL_SHADOW` 與 `GOAL_AWARE` 仍由 Black Shark
compatibility facade 拒絕，避免全域 enum 呼叫繞過 actor-local gate。

離開 `GOAL_SHADOW` 時，只 reset Black Shark private Belief、evidence、Goal Shadow、
cooldown、pending queue 與 diagnostics；不重置 market、account、OrderBook、RNG、
legacy cadence、actual AgentGoal 或 execution state。重新進入時從乾淨的 actor-private
cognitive state 建立，不使用 stale evidence 自動 CREATE。

## 3. Domain ownership

| 元件 | 責任 | 明確不擁有 |
| --- | --- | --- |
| `BlackSharkBeliefRuntime` | frozen Cognitive V1、bounded `BeliefView`、T+1 own execution observation | Goal、Risk、Order |
| `BlackSharkBeliefGoalInterpreter` | 把 `BeliefView` 正規化成 Black Shark Goal evidence | future truth、Tactical、Risk、Execution |
| `BlackSharkGoalCandidate` | 用 immutable account/market snapshot 判斷方向性 exposure feasibility | order quantity、quote、cancel、cash/share mutation |
| `BlackSharkGoalDecisionCoordinator` | 每 tick 產生唯一 typed `GoalDecision` | `AgentGoal`、OrderIntent、Account、Market |
| `BlackSharkShadowGoalMutationAdapter` | 把 decision 寫入 private `BlackSharkShadowGoal` | Belief threshold 重判、actual Goal、Order |
| `BlackSharkGoalShadowDiagnostics` | bounded private trace、lifetime、no-goal、pause 與 mutation audit | 正式 UI、domain authority |
| `BlackSharkRuntime` | 在 existing institutional source cycle 後組合 immutable shadow context | actual production lifecycle ownership |
| `StockMarketModel` | tick boundary 與既有 route wiring | second matcher、second accounting truth |

Shadow runtime 不呼叫 `AgentGoal` transition API；trace 中的 actual Goal 只是一個
read-only snapshot，用來證明沒有被 shadow mutation 改寫。

## 4. Frozen Belief and evidence mapping

Phase2D.2 的五個 proposition 與參數保持 frozen：

```text
black_shark.institutional_trend_persistence.v1
black_shark.accumulation_acceptance.v1
black_shark.distribution_risk.v1
black_shark.liquidity_acceptance.v1
black_shark.market_impact_tolerance.v1

supportGain=0.31, contradictionGain=0.36, cap=1.00
maxUp=0.24, maxDown=0.32, unknownFloor=0.12, retention=0.988
event/news=existing, ownExecution=0.992
stale=16, retired=64, maxEntries=8, contributors=3, trace=128
```

Goal evidence role 僅採 `PRIMARY`、`CORROBORATING`、`CONTEXT`、`CONTRADICTING`、
`NONE`。V1 mapping：

| Belief evidence | BUILD_POSITION | REDUCE_POSITION | 限制 |
| --- | --- | --- | --- |
| accumulation acceptance | primary | contradiction context | 不創造持股或現金 |
| distribution risk | contradiction | primary | 不直接產生 SELL |
| institutional trend persistence | corroborating support | adverse/reversing corroboration | 不直接產生 Tactical |
| liquidity acceptance | corroborating support | deterioration corroboration | public liquidity interpretation only |
| market impact tolerance | context | context | 不作 sole authority |

`BUILD_POSITION` 的 thesis 是 institutional accumulation；`REDUCE_POSITION` 的
thesis 是 distribution、execution friction 或 unfavorable context。兩者都必須有
primary evidence 與 independent corroborating evidence；不要求五個 proposition
全部 active。`UNKNOWN`、`STALE`、`RETIRED` 不會被轉成支持，且不會單獨產生 WAIT、
HOLD、Risk pause 或 Order。

## 5. Candidate and threshold envelope

`BlackSharkGoalCandidate` 只讀 `AccountSnapshot` 與 `MarketSnapshot`：

- BUILD 使用 available cash 與有效 market price 計算 bounded exposure target；
- REDUCE 使用 settled total shares 與 available shares 判斷 exposure candidate；
- candidate 是 Goal exposure delta，不是 Order quantity、quote 或 cancel 指令；
- target 上限 `8,000` shares；不能製造 cash、shares、capacity、short position。

本 phase 沒有參數 tuning 或 exhaustive grid search。所採 envelope 是小型、可解釋、
由 architecture／controlled fixture／characterization 驅動的 institutional profile：

```text
evidence window              = 24 ticks
CREATE support streak        = 3 consecutive
CREATE support count         = 5 / 24
INVALIDATE contradiction    = 4 consecutive
INVALIDATE contradiction    = 6 / 24
no-progress minimum          = 6 ticks
cross-direction stabilization= 5 stable ticks
same-direction cooldown     = 80 ticks
```

這些數字不是複製 Lao Wang 的 envelope，也不代表已通過 P&L 或 performance gate。

## 6. Goal lifecycle contract

只有既有 `BUILD_POSITION` 與 `REDUCE_POSITION`，不新增 EXIT、FORCED_EXIT、PANIC 或
其他 GoalType。每 tick 的 coordinator 只產生一個 `GoalDecision`：

```text
CREATE | KEEP | PAUSE | RESUME | INVALIDATE | NO_GOAL
```

CREATE lifecycle：

```text
decision CREATE at T
  -> PendingShadowCreate(proposalTick=T, activationTick=T+1)
  -> active ShadowGoal at T+1
```

T 不會建立 active Shadow Goal，也不會在 T 提交由該新 Goal 驅動的 OrderIntent。T+1
activation 不是第二次 Goal evaluation，不會產生同 tick cognition recursion。

KEEP 不改 Goal ID、activation tick 或 lifecycle version，只可更新 settled progress
metadata。PAUSE／RESUME 使用同一 Goal ID；PAUSE 只由既有 Risk context 觸發，RESUME
先確認 Risk 已 resolved，再做 completion-first 與最新 thesis check。INVALIDATE 只在
持續 contradiction、window count 與 settled no-progress envelope 同時成立時發生。

completion-first 永遠優先：settled holdings 已達 target 時，先 `COMPLETED`，不可被
同 tick contradiction 或 tactical opposite 覆蓋。Progress 只使用 settled holdings，
不使用 open order volume 或未成交 quantity。

INVALIDATE 與 opposite CREATE 分離；不使用 same-tick REPLACE。跨方向須經 5 個 stable
ticks，且同方向 CREATE 在 invalidation 後受 80-tick cooldown。same-tick opposite
Goal 必須為 0。

## 7. Tactical, Risk and open orders

既有 institutional decision source 與 tactical adapter 每 actor/tick 只執行一次。
Shadow path 對既有 `InstitutionalTraderAI.RuntimeTrace` 使用 typed adapter 取得
`TacticalAssessment`，不再呼叫 source。`BlackSharkTacticalReconciliation` 只產生
continuation context：

```text
COMPATIBLE | MEANINGFUL_OPPOSITE | NEUTRAL | NO_ACTIONABLE | RISK_DEFENSIVE
```

active Goal + meaningful incompatible tactical 是 `WAIT` 語意，但不 terminalize
Shadow Goal；沒有 actionable、低信心或 no-op 才是 `HOLD`。兩者都是 diagnostics／
continuation classification，不是 Belief 直接下單。

Risk 仍由既有 `InstitutionalRiskPolicyAdapter` 唯一負責。Belief 不可 pause Risk，也
不可將 UNKNOWN／STALE／CONFLICT 直接升成 pause。Shadow 可讀取同 tick 已產生的
RiskAssessment 以模擬 PAUSE／RESUME lifecycle；actual execution 不受 shadow result
改寫。Risk pause 期間 Belief 仍更新，但 Goal evidence clock freeze；Risk resolved
後才 resume 或 invalidate。

Open order 是 execution pressure，不是 Goal cognition obstruction；terminal order
或 remaining=0 不算 active obstruction，也不建立 Goal→Order ownership link。既有
`openOrderCount >= 3` execution gate 與所有 actual execution semantics 維持原樣。

## 8. Matching, accounting and information boundary

下列 ownership 不變：

- `OrderBook` 是唯一 matching engine；
- `UserAccount / AccountLedger` 是唯一 writable accounting truth；
- settlement 只發生一次；
- price 只能因實際 fill 改變；
- `actor.black_shark_capital` stable identity 不變；
- 不新增第二個 Trader、Account 或 Portfolio。

Shadow 不輸出 `OrderIntent`，不呼叫 execution，沒有 price／cash／shares／capacity
mutation。Goal、Belief、confidence、thesis、private diagnostics 不進 formal Career
UI；package-local diagnostics 只供 test/debug。Shadow 可讀的資料限於該 actor 的
immutable market/account/open-order summary、既有 TacticalAssessment、既有
RiskAssessment 與 own execution T+1 observation。

## 9. Determinism, bounds and rollback

Phase2D.3 production code 不新增 `Random`、`ThreadLocalRandom`、`Math.random` 或
`UUID.randomUUID`。Goal ID 使用 deterministic actor-scoped monotonic sequence：

```text
actor.black_shark_capital.shadow.goal.1
```

private trace 最多 128；goal lifetime 最多 256；no-goal duration 最多 256；pause
interval 最多 128；terminal ID audit 亦有上限。same seed GOAL_SHADOW replay 必須逐
tick exact，OBSERVE_ONLY 與 GOAL_SHADOW 則要求 actual legacy world exact parity，
而不是把 shadow diagnostics 當成 market parity。

rollback 只在 tick boundary：

```text
GOAL_SHADOW -> OBSERVE_ONLY -> BELIEF_OFF
```

目前選擇「停止新的 shadow ownership、清除 private shadow state、保留 existing
production path」語意。因 Phase2D.3 沒有 actual Belief-created AgentGoal，所以不
存在 silent actual Goal deletion；actual AgentGoal、market、account、OrderBook、
RNG、cadence 與 legacy execution 都保持不變。

## 10. Next gate

本 contract 的接受只代表 Black Shark 有一條 bounded、deterministic、不觸碰 production
Goal／execution 的 Goal Shadow seam：

```text
Phase2D.3 = COMPLETE / ACCEPT_BLACK_SHARK_SHADOW
Phase2D.4 = READY_FOR_GOAL_AWARE_ACTIVATION_GATE
```

不代表 GOAL_AWARE 已授權，也不改變 `LEGACY + BELIEF_OFF` default。Phase2D.4 必須
另行取得明確 sign-off，並重新驗證 actual Goal owner、rollback handoff、Belief→Goal
與 existing Tactical/Risk/Execution 的最後邊界。
