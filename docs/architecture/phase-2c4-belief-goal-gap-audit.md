# Phase 2C.4 — Belief → Goal Gap Audit

日期：2026-09-13
狀態：**DESIGN AUDIT COMPLETE；P0=0；P1=0 unresolved；GOAL_AWARE NOT ACTIVATED**
audit target：`actor.lao_wang`

## 1. Audit method

本 audit 將三種資料分開：

1. **Current fact**：可由現有 Java／測試／既有 architecture docs 證明的行為；
2. **Target contract**：Phase2C.4 選定、但尚未實作的 design；
3. **Implementation gap**：Phase2C.5 必須實作與測試的差距。

本 phase 不以改 Java 消除 gap；所有 gap 都保留在下一 phase 的 implementation boundary。

## 2. Current fact inventory

| area | current evidence | current behavior |
|---|---|---|
| Belief owner | `LaoWangBeliefRuntime` + `ActorBeliefEngine` | actor-local、bounded、observe-only |
| public view | `BeliefView` | immutable snapshots；沒有 update/raw state API |
| belief mode | `BELIEF_OFF`、`OBSERVE_ONLY`、reserved `GOAL_AWARE` | default OFF；GOAL_AWARE currently rejected |
| propositions | five frozen V1 keys | no Goal consumer |
| Goal | `AgentGoal` | BUILD／REDUCE outcome，不含 GoalThesis |
| Goal proposal | `LaoWangGoalPolicyAdapter` | 依 account/exposure gap 提出 candidate，不讀 Belief |
| Goal progress | `GoalProgressEvaluator` | settled holdings only |
| tactical | `TacticalAssessment` | per-tick normalized legacy source |
| lifecycle | `LaoWangGoalLifecyclePolicy` | tactical opposite evidence accumulator，可產生 thesis invalidation |
| execution | `GoalAwareRetailExecutionStrategy` | Goal + Tactical + Risk → ExecutionProposal → OrderIntent |
| compatibility | `GoalDirectionCompatibility` | compatibility route；不是新 Goal-aware core |
| risk | `RiskAssessment` + existing recovery semantics | Risk pause / defensive maintenance separate from Belief |
| matching/accounting | `OrderBook` / `UserAccount` / `AccountLedger` | existing unique truth owners |
| UI boundary | private diagnostics only | Goal／Belief／Tactical／Risk 不進正式 UI |

## 3. Contract gaps and resolution

| ID | gap | impact | selected resolution | next phase |
|---|---|---|---|---|
| G-01 | BeliefView 尚未接 Goal | Belief 目前沒有 gameplay effect | 只經 actor-specific GoalBeliefInterpreter | Phase2C.5 pure + shadow |
| G-02 | `AgentGoal` 沒有 thesis | Belief rationale 無 typed owner | separate immutable `GoalThesis` linked by goalId | Phase2C.5 |
| G-03 | Goal decision 沒有 typed operation | create/keep/invalidate semantics 分散 | `GoalDecision` single coordinator result | Phase2C.5 |
| G-04 | tactical policy 可直接產生 lifecycle terminal outcome | 未來若 Belief 另立 state machine 會 dual-owner | adapt tactical output to signal；coordinator sole mutation owner | Phase2C.5 |
| G-05 | `NamedAgentRuntime.ensureGoal` 早於 tactical／Belief decision | target flow 需要一次完整 Goal evidence cut | shadow first；future aware reorder behind mode gate | Phase2C.5 |
| G-06 | current mode 沒有 `GOAL_SHADOW` | 沒有 isolated parity seam | design selected；不在本 phase wiring | Phase2C.5 |
| G-07 | current Goal creation 同 tick activation | 可能造成 same-tick cognitive recursion／opposite replacement risk | one-tick separation + next-tick activation contract | Phase2C.5 |
| G-08 | Goal evidence persistence 只有 tactical accumulator | Belief lifecycle semantics 未定義 | hybrid streak + bounded window；不保存 full Belief history | Phase2C.5 |
| G-09 | saturation／sparse liquidity 未有 Goal policy | 可能把飽和 signal 當 authority、把 sparse 當 global block | role normalization + exact-zero metrics | Phase2C.5 |
| G-10 | Risk pause 與 Belief pause 邊界未接 | 可能把 uncertainty 誤當 risk | RiskRecoveryPolicy only；Belief update while pause，Goal clocks freeze | Phase2C.5 |
| G-11 | cross-direction stabilization 尚未存在 | invalidation 後可能 churn | 3 stable eligible / 8 window，same-direction 50 保留 | Phase2C.5 |
| G-12 | canonical pause trace 不是 Belief contract | 長跑無法重建 pause/recovery | define bounded private interval schema | Phase2C.5 diagnostics |
| G-13 | Belief wrong-case 目前只證明 cognitive wrongness | 尚未證明 wrong Belief 如何導致 deterministic Goal decision | synthetic Belief-only fixture，禁止 truth correction | Phase2C.5 |
| G-14 | final activation evidence 不存在 | 不可宣稱 GOAL_AWARE ready | 本 phase 只 design；formal 4×1500 + 5000 deferred | Phase2C.6 or equivalent |

## 4. Architecture and boundary audit

### 4.1 Passed constraints

- `BeliefView` 是 immutable public boundary；不把 `ActorBeliefState` 或 raw Evidence 傳出。
- Goal consumer 的 input 可限縮為 `BeliefView` + `AgentRuntimeContext` + current Goal／
  settled progress；不需要 `StockMarketModel`、`OrderBook`、Trader 或 other actor state。
- Belief 只在 Goal layer 被消費；不進 Tactical、Risk、Execution、OrderIntent。
- `OrderBook`、`UserAccount`／`AccountLedger`、settled-only progress 的 ownership 沒有
  被新設計改寫。
- Actor scope 只有 `actor.lao_wang`；Kevin、Black Shark、Yongsheng、其他 Retail 保持
  Belief OFF／legacy。
- 沒有新 random source、truth comparator、future data 或正式 UI projection。

### 4.2 Remaining implementation checks

Phase2C.5 必須以 code/test 證明：

- `GOAL_SHADOW` 完全不 mutation actual Goal/account/order/market；
- same source／same tick 不被 Belief path 重複 evaluation；
- shadow state reset 不改 legacy RNG fingerprint；
- Goal decision 只由 single coordinator mutation；
- direct imports from Belief package to OrderBook／AccountLedger 不存在；
- private fields 不進 Career UI／save；
- mode rollback 在 tick boundary 生效；
- wrong Belief fixture 不取得 future／truth comparator。

## 5. Semantic audit

| semantic | selected contract | forbidden shortcut |
|---|---|---|
| UNKNOWN | uncertainty；不 support／contradict／safe | UNKNOWN=OPPOSE、UNKNOWN=SAFE |
| STALE | 不足 freshness；不作 false | STALE=反向真相 |
| RETIRED | no contribution | RETIRED 作 invalidation |
| saturated buying pressure | corroboration only；sole authority=0 | confidence 越接近 1 越直接建／殺 Goal |
| sparse liquidity | optional uncertainty；不 global block | liquidity unknown → safe 或 all-goal pause |
| conflict | existing Goal KEEP；no current Goal NO_GOAL | 選單一 side 強行 create/replace |
| wrong Belief | deterministic wrong Goal allowed | 用 hindsight truth 修正 actor decision |
| Goal progress | settled holdings only | pending/open/frozen/mark-to-market |
| risk pause | risk-only PAUSE；bounded defensive maintenance | belief uncertainty → PAUSED |
| completion | first precedence | belief invalidation 覆蓋 completion |
| same tick | no opposite Goal/replacement | invalidate + create in same tick |
| WAIT | meaningful incompatible tactical | Belief uncertainty 直接命名 WAIT |
| HOLD | no executable/no-op/low confidence/block | HOLD 變成 Goal type |

## 6. Review severity

Severity 定義依 Project workflow：P0 Critical、P1 Major、P2 Minor、P3 Suggestion。

### P0 — 0

目前沒有發現：

- Belief 直接寫 OrderBook／AccountLedger；
- 第二個 Trader／Account／Portfolio；
- truth comparator 或 future data 進 runtime；
- 破壞 OrderBook／accounting／price invariants；
- rollback 不可行。

### P1 — 0 unresolved

下列設計風險已被 contract 明確封住，未形成 unresolved P1：

- dual invalidation owner：由 single coordinator contract 解決；
- Belief uncertainty 變 risk pause：由 ownership rule 排除；
- saturated pressure sole authority：exact-zero metric + corroboration gate；
- same-tick opposite Goal：one-tick separation + metric；
- private inference UI leakage：information boundary + no UI scope。

### P2 — follow-up / non-blocking

- provisional 2/3/8 persistence envelope 尚未 characterise；
- `breakout_genuine`／`breakout_exhausted` 的 future contradiction evidence coverage 仍有限；
- sparse liquidity 可能使 shadow `NO_GOAL` 比例偏高；
- current runtime ordering 尚未改成 target order；
- canonical pause trace 尚未有 production shadow implementation。

以上不是本 phase 的 failure；它們是 Phase2C.5 implementation／characterization input，
不可被誤寫成已驗證的 gameplay tuning。

## 7. Scope and rollback audit

本 phase 實際允許修改只有：

- `docs/architecture/belief-goal-contract.md`；
- `docs/architecture/lao-wang-belief-goal-v1-design.md`；
- `docs/architecture/belief-goal-runtime-flow.md`；
- 本 gap audit；
- implementation report；
- roadmap／migration status bookkeeping。

沒有修改 production Java、沒有新增 test class、沒有新增 mode wiring、沒有改 build 或
dependency。回滾 design 文件不會改 runtime；若 Phase2C.5 shadow 失敗，回到
`OBSERVE_ONLY` 或 `BELIEF_OFF`，既有 Phase2B 三模式不受影響。

## 8. Readiness conclusion

Phase2C.4 的設計可進入 Phase2C.5，前提是下一 phase 嚴格先實作 pure assessment 與
isolated shadow，再做 parity／long-run characterization；不得直接把 `GOAL_AWARE` 打開。
