# Phase 2C.4 — Controlled Belief → Goal Contract

日期：2026-09-13
狀態：**DESIGN COMPLETE — PASS_DESIGN；GOAL_AWARE NOT ACTIVATED**
適用角色：`actor.lao_wang`（legacy `RetailInvestor3`）
本文件性質：Domain Contract／Boundary／Semantics／Rollback Design

## 1. Contract purpose

本文件定義 Phase2C.4 的唯一目標：讓老王的 frozen Cognitive V1 `BeliefView` 在未來可以
受控地影響 **Goal layer**，同時保留 Belief、Goal、TacticalAssessment、RiskAssessment、
ExecutionProposal、OrderIntent 的責任分離。

本 phase 只完成 design。它沒有把 `BeliefView` 傳入 production Goal path、沒有新增
`GOAL_SHADOW` enum、沒有改變 Java runtime、沒有開始正式 long-run activation gate。這個
停止點是刻意的：Phase2C.3 已證明 Cognitive V1 可以錯誤、衰減且 deterministic，但尚未
證明哪些 belief 應該足以改變 Goal lifecycle。

### 1.1 Frozen Cognitive V1 input

Goal consumer 只能讀 Phase2C.3 已凍結的 immutable public view：

| proposition | V1 狀態 |
|---|---|
| `market.breakout_genuine.v1` | frozen |
| `market.breakout_exhausted.v1` | frozen |
| `market.buying_pressure_strengthening.v1` | frozen；已知可能 saturation |
| `market.selling_pressure_strengthening.v1` | frozen |
| `market.liquidity_tightening.v1` | frozen；已知可能 sparse |

V1 update policy 仍是 `supportGain=.26`、`contradictionGain=.42`、`scoreCap=1.0`、
`maxUpDelta=.28`、`maxDownDelta=.42`、`unknownFloor=.10`、`retention=.985`、
`STALE=12`、`RETIRED=48`；Goal policy 不得重算或修改這些值。

## 2. Recommended architecture

採用 **Option B：single composite Goal evidence ledger**，並保留 execution boundary 的
分離語意：

```text
AgentRuntimeContext
       + immutable BeliefView
       + current AgentGoal / settled GoalProgress
       + TacticalAssessment
       + RiskAssessment
       + account/open-order feasibility
          |
          v
LaoWangBeliefGoalInterpreter
          |
          v
GoalEvidenceAssessment  ---- legacy tactical signal adapter
          |                         |
          +-----------+-------------+
                      v
        LaoWangGoalDecisionCoordinator
                      |
                      v
               immutable GoalDecision
                      |
       +--------------+---------------+
       |                              |
       v                              v
 Goal lifecycle              Goal + Tactical + Risk
 (create/keep/pause/...)      -> GoalAwareRetailExecutionStrategy
                                      -> ExecutionProposal
                                      -> OrderIntent
                                      -> existing gateway / OrderBook
```

「single composite」不是把所有 confidence 粗暴相加。它表示同一個 coordinator 是唯一
可以為 Goal 產生 `CREATE`、`INVALIDATE`、`REPLACE`、`PAUSE`、`RESUME` 的 owner；Belief
與 Tactical 各自保留 typed channel、freshness、role 與 persistence，最後以明確的
precedence rule 組合。任何 policy 不可各自呼叫 `AgentGoal.abort()` 後再讓另一個 policy
補救。

### 2.1 Domain objects

以下是 Phase2C.5 可以實作的最小 typed shape；本 phase 不建立 Java class。

#### `GoalThesis`

`GoalThesis` 是 Goal 的有限、可版本化、bounded 的「為什麼這個結果值得追求」描述，
不是 `BeliefView` 的複製品，也不是 Belief snapshot history。它至少包含：

```text
GoalThesis {
  actorId
  goalId / candidateGoalType
  thesisKind
  primarySupportPropositions
  corroboratingPropositions
  contradictionPropositions
  persistenceProfile
  contractVersion
}
```

Lao Wang 以 actor-specific thesis kind 實作；不把相同 proposition-to-goal mapping 假設
成所有 Retail 的 universal mapper。Goal 本身仍只表示 asset outcome，不能持有
`ActorBeliefState`、account reference 或 OrderBook reference。

#### `GoalEvidenceAssessment`

這是 `LaoWangBeliefGoalInterpreter` 對一個 tick 的 immutable normalization：

```text
GoalEvidenceAssessment {
  actorId
  observedTick
  candidateGoalType / currentGoalType
  supportBand
  contradictionBand
  uncertaintyBand
  conflictState
  primaryContributorKeys <= 2
  corroboratingContributorKeys <= 3
  excludedContributorKeys <= 3
  saturationGuardApplied
  sparseLiquidityGuardApplied
  eligibleForCreate
  eligibleForInvalidate
  reasonCode
}
```

它只保存 role-level summary，不保存 raw `Evidence`、engine score、完整 Belief history、
其他 actor state 或 future outcome。`UNKNOWN`、`STALE`、`RETIRED` 必須在這一層先被
正規化，不得讓 downstream 把缺資料誤當反證。

#### `GoalEvidenceState`

這是 actor-private、Goal-scoped、bounded 的 lifecycle memory。它只保留：

- current `goalId` 與 thesis version；
- support／contradiction 的 consecutive streak；
- 最近 bounded window（建議 8 個 classification slot）的合格 tick count；
- first／last qualifying tick、last meaningful settled progress tick；
- conflict、uncertainty、saturation-sole-trigger、sparse-liquidity-sole-block counters；
- last `GoalDecision` reason 與 cross-direction stabilization state。

它不保留每 tick 的完整 `BeliefView`，也不取代 `ActorBeliefEngine` 的 bounded state。

#### `GoalDecision`

`GoalDecision` 是唯一給 coordinator 後續 lifecycle 使用的 immutable result：

```text
operation = CREATE | KEEP | PAUSE | RESUME | INVALIDATE | REPLACE | NO_GOAL
reasonCode
goalId / candidateGoalType
thesisVersion
evidenceAssessment
riskState
settledProgressSummary
observedTick
```

`PAUSE` 與 `RESUME` 只有 RiskRecoveryPolicy 可以提出；Belief uncertainty 不得偽裝成
risk pause。`GoalDecision` 不含 `ExecutionProposal`、`OrderIntent`、raw Order、價格或
帳務 mutation callback。

## 3. Domain ownership

| domain | 唯一 owner | Phase2C.4 boundary |
|---|---|---|
| public observation / own projection | `ActorObservationAdapter` | 只產生 immutable observation |
| Belief update / lifecycle | `ActorBeliefEngine` | 只更新 actor-private inference |
| Belief read contract | `BeliefView` | Goal 只能讀 immutable view |
| Belief→Goal semantics | `LaoWangBeliefGoalInterpreter` | actor-specific、pure、bounded |
| Goal thesis / evidence persistence | `LaoWangGoalDecisionCoordinator` | 不持有 raw Belief engine |
| Goal state transition | coordinator + existing `AgentGoal` transition API | 一 tick 一次 lifecycle mutation |
| tactical meaning | `TacticalAssessment` / existing tactical adapter | 不讀 Belief |
| risk / recovery | `RiskAssessment` + `RiskRecoveryPolicy` | Belief 不得觸發 risk pause |
| execution semantics | `GoalAwareRetailExecutionStrategy` | Goal + Tactical + Risk |
| OrderIntent | existing execution strategy / adapter | Belief 不可直接建立 |
| matching | `OrderBook` | 唯一 matching engine |
| accounting | `UserAccount` / `AccountLedger` | 唯一 writable truth |
| settled progress | `GoalProgressEvaluator` | 只讀 settled holdings |

`GoalDirectionCompatibility` 仍可存在於 Legacy／Phase2B compatibility path，但不能是
新 Belief-aware normal path 的核心 decision engine。

## 4. Goal lifecycle semantics

### 4.1 Operation definitions

| operation | meaning | owner / guard |
|---|---|---|
| `CREATE` | 帳戶 exposure candidate 可行，且該 candidate thesis 通過 Belief hybrid gate | account feasibility + actor policy |
| `KEEP` | 既有 Goal 仍有效，證據不足以終止或替換 | coordinator |
| `PAUSE` | 風險 episode 尚未解除，原 Goal 保持 `PAUSED` | RiskRecoveryPolicy only |
| `RESUME` | risk resolved、hysteresis/stable ticks 通過，原 Goal 經最新 evidence 重新檢查 | RiskRecoveryPolicy + coordinator |
| `INVALIDATE` | current Goal thesis 的 typed contradiction 已持續且 settled progress 未改善 | coordinator only |
| `REPLACE` | 舊 Goal 已正常終止且新 candidate 通過 separation / stability | next tick only |
| `NO_GOAL` | 沒有可行 exposure candidate 或 Belief gate 未通過 | coordinator；不等於 risk |

Belief 可以影響 `CREATE`、`KEEP`、`INVALIDATE` 的 evidence qualification；它不能單獨
建立 opposite Goal、不能把 `BUILD_POSITION` 直接改成 `REDUCE_POSITION`、不能取消既有
order，也不能寫帳務。

### 4.2 Completion-first

每一次 Goal evaluation 的 deterministic precedence 固定為：

1. 先用 settled holdings 判斷 target 是否達成；已達成就 `COMPLETED`，不被 Belief 或
   Tactical contradiction 覆蓋。
2. 若 Risk active／current Goal `PAUSED`，執行 risk pause semantics；Belief 可更新但
   lifecycle clocks freeze。
3. 若沒有 current Goal，先由 account／exposure policy 產生 candidate，再檢查 thesis。
4. 對 current Goal 組合 Belief evidence、tactical continuation signal、settled
   progress 與 feasibility。
5. 只有 unified gate 通過才 `INVALIDATE`；否則 `KEEP`。
6. `REPLACE` 只能在舊 Goal 已 terminal、至少跨過一個 tick，且 cross-direction
   stabilization 通過後發生。

同一 tick 不允許 `COMPLETED → INVALIDATE`、`INVALIDATE → CREATE` 或
`PAUSE → RESUME → CREATE` 的遞迴。

## 5. Persistence and anti-thrash contract

### 5.1 Selected persistence model: hybrid

採用 **consecutive + accumulated bounded window** 的 hybrid，而非只用連續或只用總量：

- consecutive streak 防止零星 signal 立即建 Goal／殺 Goal；
- bounded window 防止 source cadence 造成一個短暫缺 tick 就完全忘掉有效 evidence；
- settled no-progress 是 Goal outcome guard，不允許單靠 Belief confidence 終止 Goal；
- unknown／stale／retired 不會重設已累積的合格 evidence，但也不會增加合格 evidence。

Phase2C.5 的第一個 shadow envelope 建議如下，僅供 characterization，不是 activation
threshold：

```text
boundedWindow = 8 ticks
create:      qualified support streak >= 2
             AND qualified support count in window >= 3
             AND primary + corroborating role present
invalidate:  qualified contradiction streak >= 3
             AND contradiction count in window >= 3
             AND settled no-progress guard true
cross-dir:   at least 3 stable eligible ticks in an 8-tick window
same-dir:    existing 50-tick cooldown remains unchanged
```

具體數值必須在 Phase2C.5 以 shadow metrics 重新 characterization；它們不能在本文件
被解讀成勝率、P&L 或 production activation promise。

### 5.2 Cooldown and separation

- Lao Wang 既有 same-direction recreation cooldown `50 ticks` 保留。
- 任一 Goal invalidation tick 不建立新 Goal，也不產生 opposite `OrderIntent`。
- cross-direction candidate 即使方向不同，也至少要先經過一個 tick separation，並以
  3/8 的 stable eligible observations 通過 cross-direction stabilization。
- stabilization 期間若出現 conflict、risk pause、UNKNOWN-only 或 feasibility fail，
  該候選 episode 不可計為 stable tick。
- `CREATE`、`REPLACE` 產生的 Goal 下一 tick 才能進入一般 execution decision；不要在
  decision tick 內遞迴呼叫 Belief update。

## 6. UNKNOWN / STALE / RETIRED semantics

| Belief lifecycle | Goal evidence meaning | permitted effect |
|---|---|---|
| `UNKNOWN` | 沒有足夠可用證據；不是 false、不是 safe、不是 oppose | 不能單獨 create/invalidate；可記 uncertainty；不觸發 risk pause |
| `STALE` | 曾有證據但 freshness 不足；不能把 stale 當成反向事實 | 不增加 support/contradiction；不能單獨 create/invalidate；可要求新鮮 corroboration |
| `RETIRED` | bounded store 已退役；對現在 Goal 沒有有效 contribution | 完全不貢獻、不作反證、不視為 safe |
| `ACTIVE` | 可依 stance、confidence、role 與 goal policy 判斷 | 仍須通過 hybrid persistence 與 conflict guard |

`UNKNOWN` 的正確語意是「不知道」，不是「市場安全」；因此
`liquidity UNKNOWN treated SAFE = 0` 必須是 exact-zero contract。另一方面，UNKNOWN
也不能把所有 Goal 一律擋住：已有 Goal 可以 `KEEP`，可執行 tactical 仍由 strategy
決定 WAIT／HOLD／ALLOWED。

## 7. Saturation and sparse liquidity

### 7.1 Saturated pressure

`buying_pressure_strengthening` 在 Cognitive V1 中可能長時間接近 `0.975–1.0`。Goal
policy 必須：

- 將接近 cap 的 confidence 視為 saturation band，而不是額外可信度；
- 把 buying pressure 放在 actor-specific corroborating／counter-context role，不能
  單獨滿足 CREATE 或 INVALIDATE；
- 要求另一個 primary／independent proposition 或 sustained tactical/settled evidence；
- 以 shadow metric `saturatedPressureSoleGoalDecision` 驗證 exact zero。

因此 `saturated buying pressure sole Goal decision = 0` 是 hard invariant，不是統計期望。

### 7.2 Sparse liquidity

`liquidity_tightening` 是 execution uncertainty context：

- 不直接創造或終止 Goal；
- 不把 UNKNOWN 填成「liquidity safe」；
- 可以降低新 Goal 的 evidence eligibility、要求其他 confirmation，或讓已有 Goal
  暫時保持 `KEEP`；
- 不把 Belief uncertainty 轉成 `RiskAssessment.PAUSED`；
- 不可單獨 block 所有 Goal，也不可單獨 trigger opposite thesis。

必須記錄 `sparseLiquiditySoleBlock`，確保實作沒有把 sparse proposition 偷渡成全局
死鎖條件。

## 8. Competing beliefs

conflict 在 **goal-relative role normalization** 後判定，而不是只看兩個 raw snapshot
是否同時 `SUPPORT`。例如 `breakout_genuine` 與 `breakout_exhausted` 同時 ACTIVE，
或一個 primary support 與一個 primary contradiction 在同一新鮮 window 內同時 qualified，
即標記 `CONFLICTED`。

conflict policy：

- 沒有 current Goal：`NO_GOAL`，不能靠 conflict 猜一個方向。
- 有 current Goal：`KEEP`，不因一邊 signal 立即 invalidate。
- Tactical 若仍有方向性且與 current Goal 不相容，execution strategy 仍可產生正式
  `WAIT`；若 tactical 沒有可執行意義，則是 `HOLD`。
- conflict episode 只記 bounded diagnostics，不洩漏正式 UI。
- risk 仍獨立由 RiskRecoveryPolicy 判斷；conflict 不等於 pause。

## 9. Tactical invalidation reconciliation

Phase2C.4 明確比較三種方案：

### Option A — Belief replaces tactical invalidation

否決。這會把 V1 cognitive score 直接升格為 Goal truth，破壞 Phase2B 已驗證的
TacticalAssessment lifecycle evidence，並讓 Belief coverage 不足時改變既有 lock-in／
completion 邊界。

### Option B — Belief contributes to the existing accumulator（selected）

採用，但不是把 raw confidence 相加。未來把現在 `LaoWangGoalLifecyclePolicy` 的結果
轉為 immutable `TacticalContinuationSignal`，再把 Belief normalization 給出的
`GoalEvidenceAssessment` 放進同一個 `GoalEvidenceState`。state 分開保存：

```text
tactical opposite/actionability channel
belief thesis support/contradiction channel
settled progress/no-progress channel
risk freeze/recovery channel
```

最後只由 `LaoWangGoalDecisionCoordinator` 產生一次 `GoalDecision`。現有 lifecycle policy
不能在新 path 自己 abort，再由 Belief policy 做第二次判斷。Phase2B compatibility path
仍可沿用現有 tactical lifecycle，以確保 rollback。

### Option C — Belief higher-level gate, tactical remains execution correction

部分適合 boundary，但若保留目前 tactical policy 作為另一個獨立 terminal owner，會形成
兩套 invalidation state machine，造成優先序、cooldown 和 pause freeze 不一致。因此不選
作為獨立架構；其有價值的部分（Belief 不改 execution semantics）已納入 Option B。

### Selected reconciliation rule

新 `GOAL_SHADOW`／未來 `GOAL_AWARE` path 使用 Option B：一個 coordinator、一個 Goal
decision、兩個 typed evidence channel。`GoalDirectionCompatibility` 不參與新 normal
decision；它只留在 Legacy／Phase2B compatibility。舊 tactical evidence 仍可保護已驗證
的 invalidation 行為，但不能繞過 completion-first、risk pause 與 same-tick separation。

## 10. Risk pause and bounded defensive maintenance

Belief lifecycle 與 risk lifecycle 嚴格分離：

1. risk trigger 後原 Goal 保持 `PAUSED`；不建立 replacement。
2. paused tick 仍可進行一次 Belief update，讓 uncertainty／freshness 自然演進；但
   Goal evidence streak、no-progress clock、same-direction cooldown 與 Goal age freeze。
3. bounded defensive maintenance 只能沿既有 RiskAssessment、exposure、open-order state、
   hysteresis、stable ticks 執行；不能因 Belief UNKNOWN 或 conflict 自己 pause。
4. max-pause reached 後狀態仍是 `PAUSED`，並增加 bounded `MAX_PAUSE_FALLBACK_PENDING`
   diagnostic；不自動 resume、不把 BUILD 改 REDUCE、不新增 EXIT／FORCED_EXIT／PANIC_SELL、
   不因單一 signal 建新 Goal。
5. risk resolved 且 recovery stable ticks 通過後，先在 resume boundary 讀最新 immutable
   BeliefView；若 thesis 仍可維持才 `RESUME`，否則在同一個 coordinator 產生明確的
   `INVALIDATE` 或 `KEEP_PAUSED_UNTIL_NEXT_NORMAL_TICK`，不可偷偷替換。

canonical pause interval trace（private test/support only）至少包含：

```text
actorId, goalId, startTick, endTick?, duration,
riskCause, start/end exposure, start/end open-order summary,
defensive proposal/order/fill counts,
stableRecoveryTicks, maxPauseReached, terminal/resume outcome
```

## 11. Account, execution and progress invariants

- Goal candidate 必須通過現有 account cash、available shares、frozen assets、open-order
  obstruction 與 exposure feasibility；Belief 不可創造 cash、shares 或 short position。
- Goal progress 只使用 settled holdings；pending／accepted／open／cancelled order 不計入
  progress。
- Belief 只可進入 Goal decision input；不可進 `TacticalAssessment`、`RiskAssessment`、
  `ExecutionProposal`、`OrderIntent` 或 `OrderBook`。
- 最終 execution 仍是：

```text
Goal + TacticalAssessment + RiskAssessment
  -> GoalAwareRetailExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing Trader gateway
  -> OrderBook
  -> AccountLedger / UserAccount settlement
```

- `OrderBook` 是唯一 matching engine；`UserAccount`／`AccountLedger` 是唯一 writable
  accounting truth；成交價只能由實際成交改變。
- 不新增 Trader、Account、Portfolio；`actor.lao_wang` stable identity 與
  `RetailInvestor3` binding 不變。

## 12. WAIT / HOLD boundary

Belief 不直接產生 execution disposition。Goal decision 與 execution proposal 的語意
分開：

| layer | WAIT | HOLD |
|---|---|---|
| Goal | 不使用 WAIT 作 lifecycle state | 不使用 HOLD 作 Goal state |
| Tactical/Execution | Goal 仍有效，assessment 有意義但方向不適合 | 沒有可執行 proposal、低信心、no-op、不可行或 gate closed |
| Belief | 只能提供 evidence，不能把 UNKNOWN 命名成 WAIT | evidence 不足可讓 Goal candidate 不成立；不代表 risk pause |

因此：`BUILD_POSITION + normal BEARISH → WAIT`、`REDUCE_POSITION + normal BULLISH →
WAIT` 仍由 Goal-aware execution strategy 決定；若 Belief 不足以建立 candidate，結果是
`NO_GOAL` 或既有 Goal 的 `KEEP`，不是把所有情況硬轉成 WAIT。

## 13. Determinism and information boundary

- 每 actor 每 tick 只能有一次 observation、一次 Belief update、一次 Goal evidence
  evaluation、一次 lifecycle decision。
- 禁止 same-tick recursive cognition；settlement facts 只在 T+1 送達。
- 不新增 architecture／diagnostic／shadow random draw；不改 actor-owned RNG draw order。
- evidence／candidate／contributor 以 stable qualified id、role、tick 排序；不得依賴
  HashMap iteration order。
- Goal consumer 不取得 `ActorBeliefState`、`ActorBeliefEngine`、raw Evidence、
  StockMarketModel、OrderBook mutable snapshot、其他 actor private state 或 future event。
- private Goal／thesis／Belief／Tactical／Risk diagnostics 不進正式 Career UI、save 或
  一般玩家資訊面板；只保留 bounded test/support projection。

## 14. Rollback modes

三組既有 Phase2B mode 必須保留，並加上 Belief actor-local mode：

```text
Legacy                   -> existing Retail path
Phase2B compatibility    -> GoalDirectionCompatibility / compatibility adapters
Phase2B.2 goal-aware     -> Goal + Tactical + Risk execution path

BELIEF_OFF               -> no observation, no Belief read, no Goal evidence
OBSERVE_ONLY             -> Belief updates, view discarded before Goal
GOAL_SHADOW              -> compute Belief-aware GoalDecision in isolated shadow state;
                            actual Goal/account/order/market unchanged
GOAL_AWARE               -> reserved; not activated by Phase2C.4
```

`BELIEF_OFF` 是 default；mode 只在 tick boundary 套用並 reset／version private shadow state。
切回 OFF 後，legacy／compatibility／goal-aware execution 不讀 retained Belief state。

## 15. Non-goals and scope stop

本 contract 不授權：

- 本 phase 的 production Java implementation 或 GOAL_AWARE activation；
- Kevin、Black Shark、Yongsheng、林國雄、老王以外角色、Alpha Trading、Phase2C；
- Memory、Relationship、Attention、Career persistence、Belief→UI；
- 新增 `EXIT`、`FORCED_EXIT`、`PANIC_SELL` GoalType；
- 自動 BUILD↔REDUCE reverse；
- Belief→Tactical／Risk／Execution／OrderIntent direct path；
- 修改 OrderBook、AccountLedger、UserAccount、price mutation 或 settlement ownership；
- 以 hindsight truth comparator 修正 wrong Belief；wrong Belief 導致 wrong Goal 是允許且必須
  能被測試的結果。
