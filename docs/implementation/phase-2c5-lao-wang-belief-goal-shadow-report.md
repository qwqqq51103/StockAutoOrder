# Phase 2C.5 — Lao Wang Belief → Goal Shadow Implementation & Characterization Report

日期：2026-09-13  
分支：`codex/phase2b2-goal-aware-tactical-strategy`  
Scope：`actor.lao_wang` only  
Status：**Implementation correctness PASS；Shadow V1 REVIEW；GOAL_AWARE NOT ACTIVATED**

> 本報告只記錄 Phase2C.5。Phase2C.6 未開始，沒有進行 GOAL_AWARE activation、Belief tuning、
> Memory／Relationship／Attention／Career 或其他 actor migration。

## 1. Phase objective

把 frozen Cognitive V1 `BeliefView` 接到 Lao Wang 的 actor-private shadow Goal evaluator，形成
`BeliefView → GoalEvidenceAssessment → GoalDecision` 的可重播 vertical slice，同時證明正式
market／account／order／price／RNG path 不變。

## 2. Scope gate

已實作：純 immutable assessment、GOAL_SHADOW mode、shadow lifecycle、risk recovery shadow
state、bounded diagnostics、pause trace、control pair、wrong-belief/conflict/feasibility/
anti-thrash fixtures。未實作：GOAL_AWARE 正式啟用、Goal migration、下單變更、其他 actor。

## 3. Baseline

修改前基線：`mvn -q test` = **421 tests / 0 failures / 0 errors / 2 skipped**。

## 4. 新增 classes

- `GoalThesis`、`GoalEvidenceSupport`、`GoalEvidenceAssessment`、`GoalEvidenceState`。
- `GoalDecision`、`GoalDecisionOperation`、`GoalDecisionReason`、`GoalConflictState`。
- `ShadowGoal`、`ShadowGoalState`、`GoalTacticalSignal`、`CanonicalPauseInterval`。
- `LaoWangBeliefGoalInterpreter`。
- `LaoWangTacticalReconciliation`。
- `LaoWangGoalDecisionCoordinator`。
- `LaoWangGoalShadowRuntime`。
- `LaoWangGoalShadowDiagnostics`、`GoalShadowDiagnosticsSnapshot`、`GoalShadowTrace`。

## 5. 修改 classes

- `BeliefRuntimeMode`：新增 actor-scoped `GOAL_SHADOW`，保留 reserved `GOAL_AWARE`。
- `LaoWangBeliefRuntime`：`OBSERVE_ONLY` 與 `GOAL_SHADOW` 共用 single update seam；仍拒絕
  `GOAL_AWARE`。
- `LaoWangRuntime`：tick-boundary mode apply、shadow runtime、immutable context／view handoff、
  runtime-only diagnostics。
- `StockMarketModel`：只加入 Lao Wang mode wiring、single observation view retention、既有
  decision 後的 shadow evaluation hook、package-local diagnostics accessor；沒有 Goal logic。
- tests：新增純 domain、risk、account feasibility、rollback、`4×1500 + 987654/5000`
  control-pair 測試。

## 6. Final runtime flow

```text
market tick
  → apply Lao Wang Belief mode at tick boundary
  → one ActorObservation / one BeliefRuntime update
  → immutable BeliefView
  → existing legacy or Phase2B-compatible tactical decision exactly once
  → BotDecision adapter → TacticalAssessment / GoalTacticalSignal
  → account/exposure candidate + feasibility boundary
  → LaoWangBeliefGoalInterpreter
  → LaoWangGoalDecisionCoordinator
  → private ShadowGoal + GoalDecision + bounded trace
  → existing actual BotDecision / OrderIntent / OrderBook path unchanged
  → settlement queues own observation for next tick
```

shadow hook 沒有回傳 execution proposal，也沒有進入 `executePreparedIntent`。

## 7. Mode semantics

| Mode | Default | Belief update | Shadow | Actual behavior |
|---|---:|---:|---:|---:|
| `BELIEF_OFF` | yes | no | no | legacy |
| `OBSERVE_ONLY` | no | yes | no | legacy |
| `GOAL_SHADOW` | no | yes | yes | legacy／既有 candidate |
| `GOAL_AWARE` | reserved | setter rejected | unreachable | not activated |

mode request 不會立即切換；只在下一個 `runSimulationTick()` boundary apply。轉換只 reset actor-private
Belief/shadow/diagnostics，不 reset account、actual Goal、market、OrderBook 或 RNG。

## 8. Belief update ownership

`LaoWangBeliefRuntime` 仍是唯一 Belief update owner。`GOAL_SHADOW` 使用相同
`updateAtMostOnce`、post-settlement next-tick queue 與 bounded trace，因此不另開第二個
observation 或 cognitive engine。

## 9. GoalThesis

兩個 deterministic versioned thesis：

- `LAO_CONTRARIAN_ACCUMULATE_WEAKNESS_V1` → `BUILD_POSITION`。
- `LAO_CONTRARIAN_REDUCE_INTO_STRENGTH_V1` → `REDUCE_POSITION`。

thesis 只掛在 `ShadowGoal`，沒有塞入或修改 production `AgentGoal`。

## 10. GoalEvidenceAssessment

assessment 是 immutable qualitative object，包含 candidate/current GoalType、support level、
contradiction、uncertainty、conflict、primary/corroborating/excluded contributor IDs、
sparse/stale/retired/saturation/liquidity guards，以及 create/invalidate raw-evidence eligibility。
沒有單一 scalar `goalScore`，也沒有 raw Evidence history。

## 11. Frozen mapping

| Goal | Primary | Corroborating | Opposite evidence |
|---|---|---|---|
| BUILD | breakout exhausted | selling pressure strengthening | genuine breakout / buying pressure |
| REDUCE | breakout genuine | buying pressure strengthening | exhausted breakout / selling pressure |

single primary 不足以 CREATE；corroborating-only 也不足以 CREATE。

## 12. Account candidate first

shadow 先重用 `LaoWangGoalPolicyAdapter` 的 account/exposure proposal，再檢查可執行性。無現金、
無可用持股、open-order obstruction、invalid market 都只能產生 `NO_GOAL`／diagnostic，不能
合成候選、現金、持股或 short。

## 13. UNKNOWN

`UNKNOWN` 只會增加 uncertainty；不會被 interpreter 轉成 false、opposition 或 safe。沒有足夠
primary+corroborating 時不會 CREATE。

## 14. STALE

STALE contributor 會進 excluded list；STALE-only 不得單獨 CREATE/INVALIDATE。若仍有有效 active
primary evidence，STALE 只會是 uncertainty/context，不會取代 active evidence。

## 15. RETIRED

RETIRED contributor 完全不參與 Goal evidence。`retiredContribution` diagnostics 以 exact zero
作為 regression gate。

## 16. Saturation

buying pressure confidence ≥0.95 會標成 saturated，但仍只能是 corroboration。只有 buying
pressure 而沒有 REDUCE 的 genuine primary 時，create evidence 不成立；characterization
`saturatedBuyingPressureSoleGoalDecision=0`。

## 17. Liquidity

`liquidity_tightening` 只作 uncertainty/context，不作全局 pause/block。primary+corroborating
仍可形成 shadow evidence；不允許 liquidity 單獨 create/invalidate。formal runs 的
`liquidityUnknownTreatedSafe=0`、`liquiditySoleCreate=0`、`liquiditySoleInvalidate=0`。

## 18. Conflict

genuine + exhausted 同時 active 時：無 current shadow Goal → `NO_GOAL/CONFLICT`；已有 current
shadow Goal → `KEEP/CONFLICT`。沒有用 confidence 高低自動裁決方向。

## 19. Tactical reconciliation

`LaoWangTacticalReconciliation` 將已經產生的單次 `BotDecision` adapter 成 typed signal：
`COMPATIBLE`、`MEANINGFUL_OPPOSITE`、`NEUTRAL`、`NO_ACTIONABLE`、`RISK_DEFENSIVE`。
它只作 composite context；不會自行建立、pause、resume 或 invalidate Goal。

## 20. Single coordinator

`LaoWangGoalDecisionCoordinator` 是唯一 shadow Goal mutation owner，負責 create、keep、pause、
resume、invalidate、terminal state、cooldown、cross-direction stabilization 與 bounded clocks。
interpreter 是 pure；`LaoWangGoalLifecyclePolicy` 沒有另外 mutate shadow state。

## 21. CREATE envelope

CREATE 必須同時滿足 primary + corroborating、連續 ≥2 tick、8-tick count ≥3、無 conflict、
account feasible、cooldown 已過。CREATE decision 的 shadow Goal `createdTick=T+1`，不會在同一
tick 產生 opposite execution。

## 22. INVALIDATE envelope

INVALIDATE 必須同時滿足 primary contradiction、連續 ≥3 tick、8-tick count ≥3、settled-only
meaningful progress 沒有前進。invalidated direction 進入 50-tick same-direction cooldown。

## 23. REPLACE semantics

`REPLACE` enum 與 decision contract 保留，但 V1 實際偏好 `INVALIDATE → cross-direction
stabilization → CREATE`。不在同 tick 直接 REPLACE，也不以一個 tactical signal 產生新 Goal。

## 24. Completion-first

settled holdings completion 在 contradiction、risk 或 tactical signal 前處理；同 tick completion
+contradiction 的結果是 shadow `COMPLETED`／`KEEP/COMPLETED`，不是 invalidation。

## 25. Settled progress

progress 只使用 `AccountSnapshot.totalStocks()` 與 shadow baseline。accepted、pending、frozen、
open order、price、MTM、未成交 intent 不算 Goal progress。meaningful progress 沿用 1% rule，
minimum 1 share。

## 26. RiskRecoveryPolicy

shadow runtime 使用既有 `RiskRecoveryPolicy` 的 bounded stable ticks、exposure、open-order、
stop-distance、hysteresis 與 max-pause backstop，轉成 execution-neutral `RiskAssessment`。
它沒有 OrderIntent 或 account mutation authority。

## 27. Risk pause

risk active/defensive 時 current shadow Goal 進 `PAUSED`；Belief update 繼續，但 support /
contradiction evidence clocks freeze。shadow risk pause 不是 actual `AgentGoal.pause()`，因此
actual Goal/history 不會被 shadow hook 觸碰。

## 28. Max-pause fallback

fallback 只維持 `PAUSED`、bounded defensive maintenance assessment 與明確 reason/state；不自動
resume、不把 BUILD 改 REDUCE、不建立 EXIT/FORCED_EXIT/PANIC_SELL、不因單一 signal 建立 Goal。
risk 真正 resolved 且 stable ticks 滿足後，才可 `RESUME` 原 shadow thesis。

## 29. Canonical pause trace

`CanonicalPauseInterval` 是 private bounded trace，記錄 goalId、start/end tick、reason、defensive
tick、fallback、resolved。open interval 也保留在 bounded snapshot；不影響 decision。

## 30. Diagnostics

trace 上限 128；Belief trace 上限仍為 64。每個 shadow point 只保留 actual Goal snapshot、
shadow Goal snapshot、assessment、decision、typed tactical、risk、settled holdings；不保留 raw
Belief history。operation counters、conflict/uncertainty、no-goal/lifetime samples 皆 bounded。

## 31. Information boundary

interpreter 沒有 `StockMarketModel`、`OrderBook`、`Trader`、`AccountLedger`、其他 actor、future
event 或 truth comparator import。StockMarketModel 只做 actor-scoped seam；正式 UI 沒有 shadow
diagnostics projection。

## 32. Actual Goal integrity

shadow evaluation 只呼叫 `runtime.currentGoal()`／`lastProgress()` 的 read-only snapshot；沒有呼叫
`AgentGoal.activate/pause/resume/complete/abort/fail`。actual Goal history 不由 shadow hook 寫入。

## 33. Actual execution integrity

shadow runtime 沒有 `ExecutionProposal`、`OrderIntent` submission、cancel、`OrderBook.processOrders`
或 account mutation API。actual BotDecision／既有 candidate execution 仍照原 call path 進行。

## 34. Price／matching／account invariants

control pair 每 tick 比對 price、transaction count、inventory、retail/institutional/main-force
account snapshot、open order fingerprint；market price 仍只由實際成交改變，`OrderBook` 與
`AccountLedger` ownership 未變。

## 35. Identity／actor isolation

只 wiring `actor.lao_wang` / `RetailInvestor3` / `CONTRARIAN`。Kevin、Black Shark、Yongsheng、
其他 retail 與 institutional actor 不讀取 shadow state，也沒有第二個 Trader／Account／Portfolio。

## 36. Pure domain tests

`LaoWangBeliefGoalShadowDomainTest` 共 6 cases，涵蓋 primary/corroborating mapping、UNKNOWN、
STALE、RETIRED、saturation、conflict、wrong Belief、bounded create/invalidate、無現金、無可用
持股、open-order obstruction、risk pause freeze/resume。

## 37. Control-pair tests

`LaoWangBeliefGoalShadowParityTest` 以 fixed clock 執行 4 個 seed：
`42/1500`、`1001/1500`、`20260911/1500`、`987654/5000`，每 tick 比對 actual fingerprint，
並驗證 Belief update once、shadow evaluation once、inventory invariant、bounded trace、exact-zero
boundary counters。

## 38. Formal characterization evidence

| Seed / ticks | Actual parity | Belief updates | Shadow eval | CREATE | INVALIDATE | PAUSE/RESUME | NO_GOAL | Conflict | Uncertainty |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 / 1500 | PASS | 1500 | 1500 | 2 | 2 | 3 / 3 | 1049 | 0 | 1500 |
| 1001 / 1500 | PASS | 1500 | 1500 | 2 | 1 | 2 / 1 | 693 | 24 | 1500 |
| 20260911 / 1500 | PASS | 1500 | 1500 | 2 | 2 | 2 / 2 | 1091 | 38 | 1492 |
| 987654 / 5000 | PASS | 5000 | 5000 | 10 | 5 | 13 / 13 | 2217 | 25 | 4993 |

所有 run 的 `goalDuplicates=0`、saturated sole=0、liquidity unknown treated safe=0、stale sole
create/invalidate=0、retired contribution=0、same-tick opposite=0。`10000` run 本 phase 未執行。

## 39. Determinism／RNG

GOAL_SHADOW 沒有新增 Random draw、UUID 或 architecture diagnostics random。control pair 在 fixed
seed 下 exact fingerprint parity；Belief update 與 shadow operation 都是 tick-deterministic。

## 40. Intentional behavior differences

只有在明確 opt-in `GOAL_SHADOW` 後，會新增 actor-private Belief update、shadow evidence clock、
shadow GoalDecision、risk/pause diagnostics；這些是觀察差異，不是正式 market behavior 差異。
`GOAL_AWARE`、actual Goal、actual OrderIntent 與正式 UI 行為都沒有升格或改變。

## 41. Remaining risks

1. formal shadow uncertainty 接近全 tick，表示 liquidity／稀疏 evidence 的可解讀性仍需 review。
2. NO_GOAL 比例跨 seed 變化明顯；可能是 frozen Cognitive V1 evidence density，也可能是 account
   feasibility／envelope 的 interaction，不能在本 phase 直接 tuning。
3. 本 phase 尚未執行 `987654/10000`；長跑 activation gate 留待後續 signed-off phase。
4. actual Goal risk lifecycle 與 shadow risk lifecycle 尚未合流；這是刻意的 activation boundary。
5. `REPLACE` 保留 contract 但 V1 以 invalidate-then-create 實作，未來 activation review 需確認
   是否需要 explicit replacement event。

## 42. Health classification

本 implementation 的 architecture／boundary／determinism classification：**COHERENT**。  
Shadow V1 behavioral characterization：**COHERENT_WITH_MINOR_LIMITATIONS → REVIEW**，原因是
uncertainty/no-goal distribution 尚未足以提供 activation authorization。

## 43. Definition of Done mapping

- pure domain：PASS；
- GOAL_SHADOW wiring：PASS；
- single coordinator：PASS；
- actual market/account/order/RNG parity：PASS；
- rollback：PASS；
- `GOAL_AWARE` rejection：PASS；
- formal `4×1500 + 5000` shadow characterization：PASS；
- recommended `10000` run：NOT RUN；
- Shadow V1 ACCEPT_SHADOW：**REVIEW**，不宣告 activation。

## 44. Phase2C.6 readiness

判定：**REVIEW，尚非 READY**。下一階段若要開始，必須先 review uncertainty/no-goal metrics、
完成必要 long-run evidence、重新確認 account／risk／pause semantics，另取得 activation sign-off。
本報告不開始 Phase2C.6。

## 45. Git diff summary

本 phase 主要 diff 為：新增 19 個 shadow domain/runtime/diagnostic Java classes、修改
`BeliefRuntimeMode`、`LaoWangBeliefRuntime`、`LaoWangRuntime`、`StockMarketModel`，新增 2 個
Phase2C.5 test classes，新增本 contract、roadmap status 與本 report。工作樹另含前序 Phase2B／
Phase2C 既有 dirty changes；未執行 reset、clean、revert 或刪除非本 phase 檔案。

## 46. Final gate fields

- A. Phase2C.5：**PASS**（implementation correctness）
- B. Shadow V1：**REVIEW**
- C. GOAL_AWARE：**NOT ACTIVATED**
- D. Production Default：**BELIEF_OFF**
- E. GOAL_SHADOW：**IMPLEMENTED**
- F. Actual Behavior Changed：**NO**（control-pair）
- G. Actual Goal Changed：**NO**（shadow hook）
- H. Belief Parity：**PASS**（control pair／once-per-tick）
- I. Market Parity：**PASS**
- J. GoalThesis：**PASS**
- K. GoalEvidenceAssessment：**PASS**
- L. GoalDecision：**PASS**
- M. Single Coordinator：**PASS**
- N. Tactical Reconciliation：**PASS**
- O. Completion-first：**PASS**
- P. Settled Progress：**PASS**
- Q. UNKNOWN：**PASS**
- R. STALE：**PASS**
- S. RETIRED：**PASS**
- T. Saturation Sole Authority：**0**
- U. Liquidity UNKNOWN Safe：**0**
- V. STALE Sole Decision：**0**
- W. RETIRED Contribution：**0**
- X. Same-tick Opposite Goal：**0**
- Y. Duplicate Belief Update：**0**
- Z. Duplicate Goal Evaluation：**0**
- AA. Anti-thrash Violation：**0**
- AB. Wrong Belief Goal Decision：**PASS**
- AC. Conflict Semantics：**PASS**
- AD. Goal Churn：**REVIEW**（需後續 metrics review）
- AE. No-goal Duration：**REVIEW**（跨 seed 分布需後續判讀）
- AF. Pause Trace：**PASS**
- AG. Determinism：**PASS**
- AH. RNG：**PASS**
- AI. Information Boundary：**PASS**
- AJ. Rollback：**PASS**
- AK. 4x1500：**PASS**
- AL. 5000：**PASS**
- AM. 10000：**NOT_RUN**
- AN. Lao Wang Regression：**PASS**（existing suite + shadow pair）
- AO. Kevin Regression：**PASS**（existing suite）
- AP. Black Shark Regression：**PASS**（existing suite）
- AQ. Yongsheng Regression：**PASS**（existing suite）
- AR. Other Actor Isolation：**PASS**（control pair／scope audit）
- AS. Maven tests：**baseline 421 / 0 / 0 / 2；Phase2C.5 targeted 8 / 0 / 0 / 0；final full run 429 / 0 / 0 / 2**
- AT. Compile：**PASS**
- AU. `git diff --check`：**PASS**（exit 0；僅有既有 LF→CRLF line-ending warnings）
- AV. Shadow Engine Classification：**COHERENT_WITH_MINOR_LIMITATIONS / REVIEW**
- AW. Phase2C.6 Readiness：**REVIEW**
- AX. Recommended Next：`Phase2C.6 GOAL_AWARE Activation Gate / reconciliation`，但尚未開始。
