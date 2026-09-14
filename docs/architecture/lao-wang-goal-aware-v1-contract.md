# Lao Wang GOAL_AWARE V1 Contract

狀態：Phase 2C.6 controlled activation contract
日期：2026-09-14
Actor：`actor.lao_wang`（legacy binding：`RetailInvestor3`）

## 1. 目的與邊界

本契約定義老王第一次把 Belief-aware Goal decision 接入 production runtime 時的責任邊界。它只允許 Belief 影響老王的實際 `AgentGoal` lifecycle；Belief 不得直接產生 Tactical、Risk、Execution、OrderIntent、Order、Trade 或價格結果。

本 phase 不重新設計 Cognitive V1，不調整 frozen thresholds，不啟動 Memory、Relationship、Attention、Career、其他 actor migration 或正式 NPC UI。全域與 startup default 維持 `BELIEF_OFF`。

## 2. 來源與責任鏈

正式 runtime chain 為：

```text
Observable Market
  → ActorObservation
  → Evidence
  → BeliefView
  → GoalEvidenceAssessment / GoalDecision
  → actual AgentGoal lifecycle
  → TacticalAssessment
  → RiskAssessment
  → ExecutionProposal
  → OrderIntent
  → OrderBook
  → Settlement
```

所有下列邊界必須維持：

```text
Observation != Evidence
Evidence != Belief
Belief != Goal
Goal != Strategy
Strategy != TacticalAssessment
TacticalAssessment != ExecutionProposal
ExecutionProposal != OrderIntent
OrderIntent != Order
Order != Trade
```

`OrderBook` 仍是唯一 matching engine；`UserAccount / AccountLedger` 仍是唯一 writable accounting truth；價格只可由實際成交改變。

## 3. Mode contract

`BeliefRuntimeMode` 是老王 actor-local、tick-boundary-applied 的 mode gate：

| Mode | Belief | Actual Goal owner | Execution |
|---|---|---|---|
| `BELIEF_OFF` | off | existing route | existing |
| `OBSERVE_ONLY` | on | existing Phase2B route | existing |
| `GOAL_SHADOW` | on | shadow Goal runtime | existing Phase2B route |
| `GOAL_AWARE` | on | `LaoWangGoalAwareRuntime` / `LaoWangGoalDecisionCoordinator` | existing `GoalAwareRetailExecutionStrategy` |

`GOAL_AWARE` 只有在老王專用 setter 明確 request 後，於下一個 simulation tick 開始時才生效。`GOAL_SHADOW` 不會自動升級；其他 actor 的 mode 與 runtime 不受影響。

離開 `GOAL_AWARE` 時，mode transition 也只在 tick boundary 發生。若有 live actual Goal，採 Option A：將同一個 Goal handoff 回 Phase2B compatibility runtime 繼續執行；不靜默刪除，也不建立新 Goal。未啟動的 pending CREATE 會被取消並記錄 bounded diagnostic。切出後 Belief engine、Goal evidence clocks 與 actor-private cognitive state 會 reset/park，不得污染 legacy mode。

## 4. Single Goal owner 與 shared decision engine

`LaoWangGoalDecisionCoordinator` 是唯一的 Belief-aware Goal decision engine。它只維護 actor-private `ShadowGoal`、evidence window、cross-direction stabilization 與 same-direction cooldown；不呼叫 `AgentGoal` transition，不碰帳戶、市場或 OrderBook。

同一個 coordinator decision engine 同時供 shadow/aware comparison 使用：

```text
GoalDecision
  ├─ ShadowGoalMutationAdapter       → shadow state
  └─ LaoWangActualGoalMutationAdapter → actual AgentGoal
```

mutation adapter 只翻譯 typed `CREATE / KEEP / PAUSE / RESUME / INVALIDATE`，不重新判斷 confidence、BeliefKey 或 persistence。GOAL_AWARE 下 `LaoWangRuntime.prepare(...)` 被拒絕，避免 generic `NamedAgentRuntime` 與 aware runtime 同 tick 雙寫同一個 Goal。

## 5. Goal lifecycle timing

- `CREATE` 在 T 產生 decision；actual Goal 只在 T+1 boundary 建立並啟用。
- 新 Goal 在 T 不具備 Goal-driven execution eligibility。
- `KEEP` 不重寫 Goal version 或 activation tick。
- `PAUSE` / `RESUME` 不建立新 Goal ID。
- `INVALIDATE` 使用既有 typed terminal transition；V1 不做 same-tick `REPLACE`。
- completion-first：settled holdings 已達 target 時先 `COMPLETED`，同 tick 不可被 contradiction 或 tactical opposite 覆蓋。
- progress 只讀 settled holdings；open order 不是 Goal cognition obstruction。
- cross-direction stabilization 為 3 ticks；same-direction cooldown 為 50 ticks。參數在本 phase frozen，不做 tuning。

## 6. Tactical、Risk 與 Execution

legacy `BotDecision` 先由 adapter 正規化為 `TacticalAssessment`；新 Goal-aware path 不以 `GoalDirectionCompatibility` 作核心 normal-decision engine。每 actor/tick tactical source 只評估一次。

`GoalAwareRetailExecutionStrategy` 接收 `actual Goal + TacticalAssessment + RiskAssessment + existing execution context`，完全不知道哪個 Belief 造成 Goal。其語意為：

- active Goal + meaningful incompatible tactical：`WAIT`，表示 Goal 仍有效但目前方向不適合執行。
- 無 actionable tactical、低信心、不可執行或 no-op：`HOLD`。
- Risk active / defensive / fallback：`RISK_OVERRIDE`，只由既有 `RiskRecoveryPolicy` 提供風險來源。
- 相容且可執行：`ALLOWED`，再透過既有 OrderIntent/account gateway。

老王 legacy source 的 normal allowed path 保留原本 SmartOrderPlanner 選擇的 order type、price offset 與資源語意；`ExecutionUrgency`/`ExecutionStyle` 在 WAIT、risk override、deferred/defensive path 實際約束 proposal semantics，不作只供顯示的裝飾。

Risk recovery 仍由 `RiskRecoveryPolicy` 唯一負責：原 Goal 保持 `PAUSED`，pause 期間可做 bounded defensive maintenance；需要 recovery-safe 且連續 3 stable ticks 才能 resume。`max pause = 240` 時仍是 `PAUSED + defensive maintenance + RISK_PAUSE_FALLBACK`，不自動 resume、不把 BUILD 改 REDUCE、不建立 EXIT/PANIC/new Goal。

## 7. Information boundary

Career/正式 UI 不得顯示 raw NPC `BeliefView`、confidence、GoalThesis、private `GoalDecision`、private Goal state、未送出 Order 或其他 actor private state。GOAL_AWARE runtime 僅使用 actor 可取得的 observation、其 BeliefView、自己的 account snapshot、既有 tactical/risk context；不得讀取 future data、debug truth、其他 actor private state 或未允許的 global account/order-book truth。

Phase2C.6 diagnostics 是 actor-private runtime/test evidence，具有 bounded trace、lifetime、NO_GOAL 與 canonical pause interval 上限，不是正式 UI contract。

## 8. Determinism 與 rollback acceptance

GOAL_AWARE decision path 不新增 `Random`、`ThreadLocalRandom`、`Math.random` 或 random UUID。相同 seed 的 GOAL_AWARE A/B run 必須逐 tick exact replay；GOAL_SHADOW 與 GOAL_AWARE 只在尚未因 actual order/fill 分叉的 immutable decision prefix 比對，不要求後續市場 parity。

rollback 必須通過：

```text
GOAL_AWARE
  → GOAL_SHADOW
  → OBSERVE_ONLY
  → BELIEF_OFF
```

每次 transition 都在 tick boundary 執行；active Goal 依 Option A handoff，private evidence reset，且不得造成 duplicate Goal owner、double execution、double settlement 或 stale Belief leakage。

## 9. 明確禁止

- `Belief → BUY/SELL/OrderIntent` 直通。
- Goal bypass Tactical 或 Risk。
- generic legacy Goal policy 與 aware coordinator 同時 mutation actual Goal。
- same-tick new Goal execution、same-tick opposite Goal、same-tick cognition recursion。
- 用 hindsight correction 修正錯誤 Belief。
- 以 P&L、ROI、win rate 或 competition score 作 activation gate。
- 本 phase 自動變更 production default；default 一律暫留 `BELIEF_OFF`。
