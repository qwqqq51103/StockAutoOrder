# Lao Wang Belief → Goal Shadow V1 Contract

日期：2026-09-14  
Phase：Phase2C.5.2  
狀態：**IMPLEMENTED；Shadow V1 ACCEPT_SHADOW；GOAL_AWARE NOT ACTIVATED**

## 1. 目的與邊界

本 contract 定義 `actor.lao_wang` 的 Belief → Goal shadow vertical slice。它允許 production
runtime 在不改變正式市場行為的前提下，依 immutable `BeliefView` 形成 actor-private 的
shadow Goal assessment、bounded GoalDecision 與 characterization trace。

本 contract 不授權 `GOAL_AWARE`，不把 shadow Goal 接到正式 execution，不遷移其他 actor，
也不建立第二個 Trader、Account、Portfolio、OrderBook 或 matching engine。

## 2. Mode contract

| Mode | 預設 | Belief update | Shadow Goal | 正式 execution |
|---|---:|---:|---:|---:|
| `BELIEF_OFF` | 是 | 否 | 否 | 原 legacy |
| `OBSERVE_ONLY` | 否 | 是 | 否 | 原 legacy |
| `GOAL_SHADOW` | 否 | 是 | 是，僅 actor-private | 原 legacy／既有 candidate path |
| `GOAL_AWARE` | 保留 | setter 拒絕 | 不可達 | 不啟用 |

mode request 與 mode application 分離，request 只在下一個 tick boundary 套用。進入或離開
`GOAL_SHADOW` 只 reset Lao Wang 的 Belief、shadow Goal、evidence clock、risk recovery 與
diagnostics；不得 reset actual account、actual Goal、market、OrderBook 或 RNG。

## 3. Domain ownership

- `LaoWangBeliefRuntime`：唯一 actor-local Belief update owner。
- `LaoWangBeliefGoalInterpreter`：純函數式 V1 proposition mapping；不可變更任何 lifecycle。
- `LaoWangGoalDecisionCoordinator`：唯一 shadow Goal lifecycle mutation owner。
- `LaoWangGoalShadowRuntime`：組合 candidate、tactical adapter、risk recovery 與 diagnostics。
- `NamedAgentRuntime`：仍是 production actual Goal owner；Phase2C.5 不把 shadow state 注入其中。
- `StockMarketModel`：只做 actor-scoped mode wiring、immutable view handoff 與 read-only diagnostics
  seam，不承擔 Belief→Goal policy。

## 4. Immutable domain types

- `GoalThesis`：versioned、actor-private thesis；V1 IDs 為
  `LAO_CONTRARIAN_ACCUMULATE_WEAKNESS_V1` 與 `LAO_CONTRARIAN_REDUCE_INTO_STRENGTH_V1`。
- `GoalEvidenceAssessment`：candidate/current GoalType、qualitative support、contradiction、
  uncertainty、conflict、primary/corroborating/excluded contributors 與 guards；沒有單一
  scalar `goalScore`。
- `GoalEvidenceState`：bounded 8-tick window 的 immutable snapshot。
- `GoalDecision`：shadow-only `CREATE/KEEP/PAUSE/RESUME/INVALIDATE/REPLACE/NO_GOAL`。
- `ShadowGoal`／`ShadowGoalState`：不使用 `AgentGoal` transition method 的 private immutable
  shadow lifecycle。

## 5. Frozen proposition mapping

| Shadow Goal | Primary | Corroborating | Contradicting |
|---|---|---|---|
| `BUILD_POSITION` | `market.breakout_exhausted.v1` | `market.selling_pressure_strengthening.v1` | genuine breakout / buying pressure |
| `REDUCE_POSITION` | `market.breakout_genuine.v1` | `market.buying_pressure_strengthening.v1` | exhausted breakout / selling pressure |

這是 contrarian thesis interpretation，不是直接 BUY／SELL rule。Cognitive V1 proposition 與
extractor 未在本 phase 調參。

## 6. Evidence semantics

- `UNKNOWN` 只產生 uncertainty，不視為 false、oppose 或 safe。
- `STALE` 不可單獨 CREATE 或 INVALIDATE。
- `RETIRED` 不對任何 Goal 產生 contribution。
- saturated buying pressure 是 corroboration；沒有 genuine primary 時不可單獨建立或失效化 Goal。
- `liquidity_tightening` 只作 context／uncertainty；不作全局 block。
- genuine 與 exhausted 同時 active：無 current shadow Goal 時 `NO_GOAL`；有 current shadow
  Goal 時 `KEEP`，不自動選 confidence 較高的一側。

## 7. Account candidate boundary

candidate 先由既有 Lao Wang account/exposure proposal rule 產生；account feasibility 與
execution pressure 是兩個不同 boundary：

- `BUILD_POSITION` 需要可用現金足以支付至少一股；
- `REDUCE_POSITION` 需要可用持股；不可 short；
- `OpenOrderExecutionAssessment` 只接受 actor identity-filtered 的 working-order projection，
  用來描述 execution pressure、實際 legacy execution gate 與 shadow trace，不抑制 shadow
  Goal candidate 或 Goal lifecycle；
- working order 定義為 `NEW`／`OPEN`／`PARTIALLY_FILLED` 且 remaining quantity > 0；
  `FILLED`／`CANCELLED`／`REJECTED` 或 remaining quantity = 0 不構成 obstruction；
- 現有 Retail 正式 execution 仍保留 `openOrderCount >= 3` 的既有 pre-decision gate，shadow
  assessment 不建立第二個 execution gate，也不改寫實際下單／撤單；
- 不把 Goal side、order side、order type 或 order id 推論成 Goal-to-order ownership link；
- 不建立 synthetic cash、synthetic shares、synthetic capacity 或 synthetic candidate。

## 8. Lifecycle envelopes

- CREATE：primary + corroborating、support consecutive ≥2、support count ≥3/8；shadow
  decision 在 T 形成，shadow execution eligibility 最早 T+1。
- INVALIDATE：primary contradiction consecutive ≥3、count ≥3/8、settled progress 無 meaningful
  progress；completion-first 優先於 contradiction。
- same-direction cooldown：50 ticks。
- cross-direction stabilization：3 stable eligible ticks / 8；可採先 INVALIDATE、後 CREATE，
  不要求同 tick REPLACE。
- settled progress 使用 existing 1% rule（至少 1 股）；accepted、pending、frozen、price、
  MTM 不算 completion/progress。
- timestamp semantics：decision 在 proposal tick `T` 形成；`createdTick` 與 `activationTick`
  為 `T+1`；terminal tick 不納入 active lifetime，因此
  `activeLifetimeTicks = terminalTick - activationTick`；同 tick proposal terminal 不算
  lifetime anomaly，另以獨立計數觀測，且 `createdTick` 在 Goal lifetime 內保持不變。

## 9. Tactical and risk reconciliation

`LaoWangTacticalReconciliation` 將既有單次 tactical result 正規化為
`COMPATIBLE`、`MEANINGFUL_OPPOSITE`、`NEUTRAL`、`NO_ACTIONABLE` 或 `RISK_DEFENSIVE`。
它只作 composite evidence/context，不是 shadow Goal mutation owner。

`RiskRecoveryPolicy` 在 shadow runtime 以 immutable runtime context 與 legacy decision 形成
`RiskAssessment`。risk pause 時 evidence clocks freeze，但 Belief update 繼續；fallback 保持
`PAUSED + defensive maintenance diagnostic`，不得自動 resume、改 BUILD 為 REDUCE 或建立
EXIT/forced Goal。只有 risk resolved 且通過 stable ticks 才能 `RESUME`。

## 10. Information boundary

interpreter 只接受 `BeliefView`、Goal direction 與 tick；不得接收 `ActorBeliefState`、raw
Evidence history、`StockMarketModel`、`OrderBook`、`Trader`、其他 actor account、future data
或 truth comparator。shadow diagnostics 只提供 package/runtime validation seam，不接入正式
Career UI 或 public actor projection。

## 11. Rollback and invariants

rollback 順序為 `GOAL_SHADOW → OBSERVE_ONLY → BELIEF_OFF`，每次 transition 都 reset actor-private
shadow state。`GOAL_AWARE` 永遠由 setter reject。

不變量：`OrderBook` 仍是唯一 matching engine；`UserAccount/AccountLedger` 仍是唯一 writable
accounting truth；成交價只能由實際成交改變；`actor.kevin` identity 不變；Goal progress 只看
settled holdings；沒有新增 architecture/diagnostics random draw；其他 actor 維持原 path。

## 12. Acceptance posture

Phase2C.5.2 的 open-order semantic、terminal filtering、NO_GOAL overlap attribution 與
Shadow Goal lifetime reconciliation 已通過；因此 Shadow V1 可接受為目前 observe-only
characterization contract（`ACCEPT_SHADOW`）。這不提供 `GOAL_AWARE` activation authorization；
Phase2C.6 仍必須另行執行 activation gate、rollback 與 information-boundary review。
