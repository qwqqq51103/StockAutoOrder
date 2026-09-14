# Phase 2C.6 — Lao Wang GOAL_AWARE Activation Report

日期：2026-09-14
Actor：`actor.lao_wang`（legacy binding：`RetailInvestor3`）
Production default：`BELIEF_OFF`
本報告只涵蓋 Phase2C.6；沒有啟動後續 rollout、Memory、Relationship、Attention、Career 或其他 actor migration。

## 1. Executive Result

Phase2C.6 Implementation Gate：`PASS`。
GOAL_AWARE：`ACCEPT_GOAL_AWARE`。
Engine classification：`COHERENT_WITH_MINOR_LIMITATIONS`。

老王的 accepted Belief-aware Goal decision 已能在 actor-scoped opt-in 下成為 actual `AgentGoal` 的唯一 lifecycle owner；Goal decision、Tactical、Risk、Execution、OrderBook 與 Accounting 邊界均維持。允許的行為差異已出現，但沒有以 P&L、ROI、win rate 或競賽分數作為 gate。

主要 residual 是既有 cognitive envelope 造成的長時間 `NO_GOAL / PRIMARY_NOT_ACTIVE` episode。Phase2C.6 contract 明確要求先 characterise，不得在 activation gate 中自行 tuning；因此這是可命名的 minor limitation，不是本次 implementation blocker。

## 2. Baseline

修改前先執行 `mvn -q test`：

```text
Tests run: 439, Failures: 0, Errors: 0, Skipped: 2
```

本 phase 沿用既有 Phase2B、Phase2C.1–2C.5.2 的 frozen Cognitive V1 與 Goal envelope，沒有修改：

- `breakout_genuine`
- `breakout_exhausted`
- `buying_pressure_strengthening`
- `selling_pressure_strengthening`
- `liquidity_tightening`
- support/contradiction gain、retention、unknown/stale/retired threshold
- create/invalidate/cross-direction/cooldown threshold

## 3. Activation Scope

只新增老王的 actor-local production activation seam：

### 新增 classes

- `LaoWangGoalAwareRuntime`
- `LaoWangActualGoalMutationAdapter`
- `GoalDecisionMutationAudit`
- `LaoWangGoalAwareDiagnostics`
- `LaoWangGoalAwareDiagnosticsSnapshot`
- `LaoWangGoalAwareTrace`

### 主要修改 classes

- `LaoWangRuntime`
- `LaoWangBeliefRuntime`
- `LaoWangGoalDecisionCoordinator`
- `ShadowGoal`
- `NamedAgentRuntime`
- `LaoWangRiskPolicyAdapter`
- `LegacyRetailTacticalPolicyAdapter`
- `BeliefRuntimeMode`
- `StockMarketModel`

### 測試

- `LaoWangGoalAwareActivationGateTest`
- `LaoWangGoalAwareBoundaryTest`
- 更新 `LaoWangBeliefRuntimeTest`
- 更新 `LaoWangBeliefGoalShadowParityTest`

這些變更是 actor-local gate 與 shared decision/mutation boundary；沒有重寫 common named-agent runtime、其他 Retail、Kevin、Black Shark、Yongsheng 或 Institutional policy。

## 4. GOAL_AWARE Mode

Mode default 沒有改變：`BELIEF_OFF`。request 只會先寫入 actor-local requested mode，於下一個 simulation tick 開始處理。GOAL_AWARE 僅能透過老王專用 setter 明確 opt-in，不會由 `GOAL_SHADOW` 自動升級。

正式 mode matrix：

| Mode | Belief | Actual Goal owner | Execution |
|---|---|---|---|
| `BELIEF_OFF` | off | existing route | existing |
| `OBSERVE_ONLY` | on | existing Phase2B route | existing |
| `GOAL_SHADOW` | on | shadow runtime | existing Phase2B route |
| `GOAL_AWARE` | on | `LaoWangGoalAwareRuntime` / shared coordinator | existing `GoalAwareRetailExecutionStrategy` |

## 5. Production Goal Ownership

GOAL_AWARE 下，`LaoWangGoalAwareRuntime` 內的 `LaoWangGoalDecisionCoordinator` 與 `LaoWangActualGoalMutationAdapter` 是唯一 actual Goal lifecycle path。`LaoWangRuntime.prepare(...)` 在 aware active 時會拒絕 generic path，避免 `NamedAgentRuntime` 與 aware runtime 同時 mutation 同一個 Goal。

離開 GOAL_AWARE 時，actual live Goal 不會消失；本 phase 採已驗證的 Option A，將同一個 Goal 在 tick boundary handoff 回 compatibility `NamedAgentRuntime`。只有尚未 activation 的 pending CREATE 會被取消並留下 bounded diagnostic。

## 6. Single Coordinator

`LaoWangGoalDecisionCoordinator` 是唯一 decision engine，shadow 與 aware 使用同一套 evidence、cross-direction stabilization、same-direction cooldown、completion-first 與 risk pause/recovery decision 邏輯。

它只維護 actor-private `ShadowGoal` 與 bounded evidence state，不直接呼叫 `AgentGoal` transition、不建立 OrderIntent、不讀寫 account、OrderBook、Trade 或 price。

每 actor/tick 的 decision、mutation 與 execution composition 都有 single-owner guard；formal matrix 的 duplicate counters 全為 0。

## 7. Shadow/Aware Decision Parity

comparison 採 immutable decision prefix，而非要求市場全程 exact parity：

```text
same immutable inputs
  → shared LaoWangGoalDecisionCoordinator
  → ShadowGoal mutation target / actual AgentGoal mutation target
```

`LaoWangGoalAwareBoundaryTest` 以相同 `BeliefView`、account、tactical、risk 與候選 Goal 逐 tick 驗證 shadow/aware `GoalDecision` 相同。GOAL_AWARE 一旦送單並成交，市場與後續觀察自然可能分叉，這是 expected behavior delta。

## 8. Actual Goal Mutation Adapter

`LaoWangActualGoalMutationAdapter` 只做 typed decision translation：

```text
CREATE     → pending CREATE，T+1 activate
KEEP       → no lifecycle mutation；COMPLETED reason 才 complete
PAUSE      → existing Goal.pause
RESUME     → existing Goal.resume
INVALIDATE → existing Goal.abort(typed THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
NO_GOAL    → no mutation
REPLACE    → rejected as Phase2C.6 V1 contract mismatch
```

adapter 不重新判斷 Belief confidence、BeliefKey、persistence 或 tactical/risk。`GoalDecisionMutationAudit` 會核對 decision count 與實際 transition count。

## 9. Goal Creation

CREATE decision 在 T 形成，`PendingCreate` 保存 `proposalTick=T` 與 `activationTick=T+1`。T 的 actual Goal 仍為 null，故 T 不可能提交 Goal-driven OrderIntent；T+1 boundary 才建立 deterministic actual Goal ID `actor.lao_wang.goal.N` 並 activate。

formal runs 中所有 CREATE decision 都有相符的 actual create mutation：

| Run | CREATE decision | actual CREATE | mismatch |
|---|---:|---:|---:|
| 42 × 1500 | 2 | 2 | 0 |
| 1001 × 1500 | 2 | 2 | 0 |
| 20260911 × 1500 | 2 | 2 | 0 |
| 987654 × 1500 | 3 | 3 | 0 |
| 987654 × 5000 | 13 | 13 | 0 |
| 987654 × 10000 | 18 | 18 | 0 |

## 10. Goal Keep

active Goal 在沒有 completion、risk pause 或 qualifying contradiction 時維持 `KEEP`。KEEP 不建立新 Goal、不改變 Goal ID、不重寫 `activationTick`，settled progress 只由 account snapshot 重新計算。

temporary incompatible tactical 只進入 execution `WAIT`，不會由 tactical source 直接 terminalize Goal。

## 11. Goal Completion

coordinator 在 Belief contradiction 與 tactical reconciliation 前先檢查 settled target。settled holdings 已達目標時回傳 `KEEP / COMPLETED`；mutation adapter 將同一個 actual Goal transition 到 `COMPLETED`。

`LaoWangGoalAwareBoundaryTest` 驗證 completion-first：即使同 tick 傳入 contradictory evidence 與 opposite tactical，仍先完成，不能再 `INVALIDATE`。

## 12. Goal Invalidation

只有在 frozen contradiction envelope、settled no-progress 與既有 lifecycle條件同時成立時，coordinator 才回傳 `INVALIDATE`。actual path 使用既有 typed `AgentGoal.abort`，理由為 `THESIS_INVALIDATED_OPPOSITE_EVIDENCE`；不是 same-tick REPLACE，也不會同 tick 建立 opposite Goal。bounded diagnostics 另外明確記錄 actual terminal state：此路徑的 invalidation 會計入 `ABORTED`，frozen V1 沒有產生 `FAILED`，因此 `FAILED=0`；`COMPLETED` 也獨立計數，不能被 invalidation 覆蓋。

formal matrix：`actualInvalidate == invalidateDecision`，每個 run mismatch 均為 0。

## 13. Cross-direction Stabilization

cross-direction 新候選沿用 3/8 stabilization。V1 不做 same-tick opposite Goal；同 tick `REPLACE` 被 hard gate 拒絕。formal matrix 的 `sameTickOppositeGoal=0`，且所有 `antiThrashViolations=0`。

## 14. Cooldown

same-direction cooldown 維持 50 ticks；本 phase 沒有 tuning。Goal creation rate 與 lifecycle trace 由 bounded diagnostics 記錄，供後續 characterization 使用，但沒有以頻率或 P&L 作 gate。

## 15. Risk Pause

Risk 仍由 existing `RiskRecoveryPolicy` 唯一評估；其輸入是 legacy source decision、market snapshot、exposure、open order state 與 pause age，不讀 Belief。Risk active/defensive/fallback 時：

```text
actual Goal → PAUSED
RiskRecoveryPolicy → bounded defensive maintenance
Goal evidence clock → freeze
```

formal matrix 中 pause 與 actual pause 完全相符：4、5、2、2、20、35 次（依各 run）。既有 `RiskRecoveryPolicyTest` 同時覆蓋 stable recovery、open order recovery obstruction 與 max-pause fallback。

若 current repo 的 max-pause 設定為 240 ticks，GOAL_AWARE 保留此值。超過上限時只維持 `PAUSED + bounded defensive maintenance`，並留下 fallback diagnostics/state；不自動 Resume、不把 `BUILD_POSITION` 改成 `REDUCE_POSITION`、不建立新 Goal，也不引入 EXIT/PANIC 類 GoalType。

canonical pause interval trace 使用 bounded actor-private `CanonicalPauseInterval`，欄位為 `goalId`、`startTick`、`endTick`、typed `reason`、`defensiveTicks`、`fallbackObserved` 與 `resolved`。interval 在 `PAUSE` 開始、每個 paused tick 累積 defensive/fallback 狀態，並在 `RESUME`、`COMPLETED` 或 `INVALIDATE` 時關閉；不改寫 Goal activation tick、不建立新 Goal ID。正式矩陣的 interval 數為 `4、5、2、2、20、35`，且 pause/resume/mutation audit 均無 mismatch。

## 16. Resume

Risk resolved 且達 required stable ticks 後，由 coordinator 依下列順序處理：

```text
completion-first
→ latest Belief thesis check
→ RESUME 或 INVALIDATE
```

RESUME 使用同一個 Goal ID，不建立新 Goal；pause 期間 evidence clock 不前進。formal matrix 的 RESUME decision 與 actual resume 一一相符。

## 17. Tactical Reconciliation

每 tick 的 legacy `BotDecision` 先由 adapter 正規化成 `TacticalAssessment`。mapping 為：

| Legacy BotDecision | TacticalAssessment |
|---|---|
| `BUY` | `BULLISH` / `BUY` |
| `SELL` | `BEARISH` / `SELL` |
| `HOLD` | `NEUTRAL` / `HOLD` |

`actionable` 必須是非 HOLD、數量大於 0 且 confidence 至少 `.20`；order type、quantity ratio、price offset 作為既有 execution hints 保留。source 每 tick 只評估一次，GOAL_AWARE 不再另外呼叫 source。

## 18. WAIT

`WAIT` 與 `HOLD` 已正式分離：

```text
live Goal
+ meaningful tactical assessment
+ tactical direction incompatible with Goal
→ WAIT / DEFERRED / PASSIVE
```

因此 `BUILD_POSITION + normal BEARISH` 與 `REDUCE_POSITION + normal BULLISH` 會 WAIT。WAIT 不帶 OrderIntent，且不改 Goal lifecycle。

## 19. HOLD

下列情況為 HOLD：沒有 actionable tactical、低 confidence、execution gate 關閉、Goal 尚未在 T+1 activation、Goal 已 terminal 或沒有可執行數量。HOLD 不表示 Goal 被否定，也不由 Belief 的 UNKNOWN/STALE 單獨產生。

WAIT 的 trace 會要求 live active Goal、actionable tactical 與 opposite direction；HOLD 的 trace 必須沒有 intents。formal trace semantics 全數通過。

## 20. Execution Boundary

production chain 實際落地為：

```text
BeliefView
→ GoalEvidenceAssessment
→ GoalDecision
→ actual AgentGoal
→ TacticalAssessment
→ RiskAssessment
→ GoalAwareRetailExecutionStrategy
→ ExecutionProposal
→ OrderIntent
→ existing RetailInvestorAI execution gateway
→ OrderBook
→ settlement
```

`GoalAwareRetailExecutionStrategy` 不接收 `BeliefView`、`BeliefKey` 或 confidence，也不知道哪一個 Belief 形成 Goal；沒有 `Belief → OrderIntent` 直通。

`ExecutionUrgency` / `ExecutionStyle` 不是 display-only enum：`WAIT` 會映射為 `DEFERRED` / `PASSIVE`，Risk override 會映射為 `EMERGENCY` / `DEFENSIVE`，並由既有 execution mapping 傳入 OrderIntent/planner 語意。正常 Lao Wang order shape 仍由 legacy source 與 `SmartOrderPlanner` 擁有，因此本 phase 的結論是「已實際影響 execution semantics，但沒有建立第二套 normal order policy」。

## 21. Open Order Semantics

沿用 Phase2C.5.2 contract：open order 是 execution pressure，不是 Goal cognition obstruction。working order 定義仍是 `NEW / OPEN / PARTIALLY_FILLED` 且 remaining > 0；`FILLED / CANCELLED / REJECTED` 或 remaining=0 不算 active obstruction。

existing retail execution gate `openOrderCount >= 3` 保留在 `prepareBotExecution`。Goal candidate feasibility 不會把 open order 當成 Belief contradiction，也沒有建立 Goal→Order ownership link。

## 22. Settled Progress

Goal progress 只使用 `AccountSnapshot` 的 settled holdings。aware runtime 的 `onAfterSettlement` 在 OrderBook settlement 後採樣 account；KEEP、completion 與 invalidation 都不以 open/frozen/unsettled quantity 假裝達標。

## 23. Same-tick Recursion

同一 tick 的順序是：mode boundary → observation/Belief → source tactical → risk → Goal decision/mutation → execution → OrderBook settlement → next-tick own-execution observation。own fill 在 T 只 queue，T+1 才進 Belief observation；沒有 `Goal → Order → Fill → Belief → Goal` 同 tick recursion。

## 24. Wrong Belief

錯誤 Belief 不會被 hindsight truth correction 修正；它可以產生錯誤但 bounded 的 actual Goal，並使後續 OrderIntent/fill/市場路徑自然改變。`LaoWangGoalAwareBoundaryTest` 驗證 decision boundary 不依賴 truth lookup；formal safety checks 則驗證錯誤不會突破 account、risk、execution、matching、settlement 邊界。

## 25. Goal Lifetime

diagnostics 以 actor-private bounded lifetime samples 記錄 p50/p95/max。各 formal run 的結果：

| Run | lifetime p50 | p95 | max |
|---|---:|---:|---:|
| 42 × 1500 | 216 | 542 | 542 |
| 1001 × 1500 | 584 | 584 | 584 |
| 20260911 × 1500 | 55 | 392 | 392 |
| 987654 × 1500 | 54 | 319 | 319 |
| 987654 × 5000 | 139 | 778 | 778 |
| 987654 × 10000 | 139 | 2294 | 2294 |

這些是描述性 lifecycle evidence，不是 performance gate。

## 26. NO_GOAL

`NO_GOAL` 主要 reason 維持 `PRIMARY_NOT_ACTIVE / SUPPORT_ENVELOPE_NOT_MET` 類型。長 episode 仍存在，尤其 `20260911 × 1500` 的 open episode 為 668 ticks、`987654 × 10000` 的 open episode 為 239 ticks；這符合 Phase2C.5.2 已知 residual。

只有在 strong qualifying evidence、account candidate、no risk、no cooldown 都成立卻無法 CREATE 時，才會視為 implementation defect。本次 CREATE mutation audit 未發現這類 mismatch。

## 27. Goal Churn

4×1500、5000、10000 的 same-tick opposite 與 anti-thrash violations 全為 0。CREATE、INVALIDATE、cross-direction stabilization 與 cooldown 均由 shared coordinator 統一管理，因此沒有觀察到短期 BUILD/abort/REDUCE/abort 破壞 contract 的 churn。

分類：`HEALTHY`；長 NO_GOAL 另列為 minor characterization limitation，不等同於 churn failure。

## 28. Execution Rates

下表是 formal run 的 counts；括號為每 1000 ticks 的範圍：

| 指標 | counts（依 runs） | rate range |
|---|---|---:|
| WAIT | 18, 1, 15, 15, 20, 39 | 0.67–12.00 / 1000 |
| HOLD | 982, 1319, 1340, 1291, 3526, 6793 | 654.67–893.33 / 1000 |
| ALLOWED | 19, 60, 41, 31, 59, 105 | 10.50–40.00 / 1000 |
| RISK_OVERRIDE | 481, 120, 104, 163, 1395, 3063 | 104.00–306.30 / 1000 |
| OrderIntent | 84, 73, 107, 128, 366, 633 | 48.67–85.33 / 1000 |
| fills | 17, 3, 24, 34, 68, 118 | 2.00–22.67 / 1000 |

WAIT/HOLD 差異來自 tactical compatibility 與 actionability；Risk Override 來自 existing risk policy，沒有 Belief 直接升級風險。

## 29. Order Safety

formal run 檢查：

- 每 decision 最多產生一組 expected intents。
- active order volume > 0。
- active order status 只允許 NEW/OPEN/PARTIALLY_FILLED 且 remaining > 0。
- 不把 terminal order 當成 active obstruction。
- accepted/rejected execution result 只回報一次。

結果：`PASS`。

## 30. Accounting Safety

formal run 每 tick 檢查所有 retail、institutional 與 main force account 的 available/frozen cash/stocks 不為負，且 Lao Wang 不新增 account、不製造 cash、shares 或 capacity。市場 inventory 維持 `650000`，與初始 inventory 相同。

結果：`PASS`；沒有 duplicate settlement 或 double freeze evidence。

## 31. Market Safety

GOAL_AWARE 沒有新增 matcher 或價格寫入點。`OrderBook` 是唯一 matching engine；現有 `OrderBook` source audit 顯示 `Stock.setPrice` 只在 fill/commit 路徑更新。formal run 每 tick 的市場 inventory、價格有效性與交易歷史單調性檢查通過。

結果：`PASS`。

## 32. Determinism

GOAL_AWARE decision/diagnostics path 沒有新增 `Random`、`ThreadLocalRandom`、`Math.random`、`UUID.randomUUID`。`LaoWangGoalAwareActivationGateTest` 執行 seed 42 的兩次 1500-tick GOAL_AWARE replay，逐 tick canonical fingerprint exact 相等：

```text
PHASE2C6_DETERMINISM|seed=42|ticks=1500|PASS
```

這不要求 GOAL_SHADOW 與 GOAL_AWARE 的後續市場 exact parity；只要求 same-seed aware replay exact。

## 33. Rollback

已實作並測試：

```text
GOAL_AWARE
→ GOAL_SHADOW
→ OBSERVE_ONLY
→ BELIEF_OFF
```

每次 request 於 tick boundary apply。active actual Goal 採 Option A handoff 回 Phase2B runtime，保留原 Goal ID、state、progress 與 history；不產生 silent deletion。離開 aware 時 evidence、Belief queue、Goal coordinator state reset/park；再次 re-entry 不會用 stale evidence 自動 CREATE。

## 34. Information Boundary

GOAL_AWARE execution package 的 static boundary test 確認沒有 import `model.belief`、`BeliefView`、`BeliefSnapshot` 或 `BeliefKey`。正式 UI 沒有新增 raw Belief、confidence、GoalThesis、private GoalDecision、未送出 Order 或其他 actor private state。

結果：`PASS`。

## 35. Other Actor Isolation

StockMarketModel 的 GOAL_AWARE branch 僅在老王的 `LAO_WANG_RETAIL_INDEX` 啟用；Kevin、Black Shark、Yongsheng、其他 Retail、Institutional 與 MainForce 沒有被切換到老王 mode。其他 actor 只可能因公開市場成交與價格變化而間接受影響，沒有直接讀寫其 private state。

## 36. 4×1500

四組 frozen formal run 均通過：

```text
42 × 1500
1001 × 1500
20260911 × 1500
987654 × 1500
```

每組均為：evaluation/tactical/risk exactly once、mutation audit mismatch 0、same-tick opposite 0、anti-thrash 0、account inventory invariant pass。

## 37. 5000

`987654 × 5000` 通過；13 CREATE、9 completion、4 invalidation、20 pause、16 resume，所有 decision/mutation 對應 mismatch 0，duplicates 0，same-tick opposite 0，anti-thrash 0。

## 38. 10000

`987654 × 10000` 通過；18 CREATE、13 completion、5 invalidation、35 pause、30 resume，633 OrderIntent、118 fills，duplicates 0，same-tick opposite 0，anti-thrash 0，account inventory invariant pass。長 NO_GOAL 仍被保留為 descriptive residual，沒有被錯誤當成 safety failure。

## 39. Regression

已通過的 targeted evidence：

- `LaoWangBeliefRuntimeTest`：GOAL_AWARE explicit opt-in 與 tick-boundary apply。
- `LaoWangBeliefGoalShadowParityTest`：shadow 保留、aware explicit activation。
- `LaoWangGoalAwareBoundaryTest`：shared decision parity、T+1 mutation、completion-first、execution Belief import audit。
- `LaoWangGoalAwareActivationGateTest`：actor scope、single owner、rollback、4×1500/5000/10000、deterministic replay、invariants。
- 既有 RiskRecovery、GoalAware execution、Phase2B/Phase2C actor regression suites。

最終完整 Maven 結果：

```text
Tests run: 448, Failures: 0, Errors: 0, Skipped: 2
```

另完成：

```text
mvn -q -DskipTests compile  → PASS
git diff --check             → PASS
```

`git diff --check` 僅回報既有工作樹的 LF/CRLF 轉換 warning，沒有 whitespace error。未改寫 golden 或因長跑差異刪除既有 regression。

## 40. Remaining Risks

1. `PRIMARY_NOT_ACTIVE` 仍會造成長 NO_GOAL episodes；本 phase 未調參，後續若要處理只能另開 narrow reconciliation。
2. Lao Wang legacy source 的 normal order shape 仍由既有 SmartOrderPlanner/source semantics 擁有；本 phase 沒有把 urgency/style 擴張成第二套 order policy。
3. diagnostics 是 bounded runtime/test evidence，不是正式 NPC UI；UI/formal career information boundary 仍維持 deferred。
4. `tx=1000` 是現有 bounded transaction journal 容量；fills counter 是 execution result count，兩者不可混作總成交量。
5. 本 phase 沒有對收益、ROI 或競賽優勢作任何結論。

上述均不是目前 activation blocker；Production default 仍保持 `BELIEF_OFF`。

## 41. Activation Decision

```text
Phase2C.6 = PASS
GOAL_AWARE = ACCEPT_GOAL_AWARE
```

接受理由：single actual Goal owner、shared decision/mutation parity、T+1 creation、completion-first、settled-only progress、tactical/risk/execution exactly-once、no direct Belief→Order、rollback、deterministic replay、accounting、matching、price、information boundary 與 other actor isolation 均有測試證據。

## 42. Production Default

```text
Production Default = BELIEF_OFF
```

`ACCEPT_GOAL_AWARE` 只表示安全且 coherent 的 actor-scoped opt-in mode 已存在，不代表本 phase 自動 rollout 或修改 startup default。

## 43. Recommended Next

```text
STOP AFTER PHASE2C.6
```

若產品之後要繼續，下一個工作只能另行決定 controlled rollout / default decision，或針對長 `PRIMARY_NOT_ACTIVE` episode 做一個明確、窄範圍的 reconciliation。不要在本 phase 自動開始 Memory、Relationship、Attention、Career、Phase2C.7 或其他 actor migration。

## 附錄 A — Formal run raw summary

| Seed | Ticks | Ops (`RESUME/INVALIDATE/CREATE/KEEP/PAUSE/NO_GOAL`) | WAIT | HOLD | ALLOWED | RISK_OVERRIDE | Intent | Accepted/Rejected | Fills | Goal p50/p95/max | NO_GOAL p50/p95/max | Open NO_GOAL | Pause intervals |
|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|---|---|---:|---:|
| 42 | 1500 | 4/2/2/750/4/738 | 18 | 982 | 19 | 481 | 84 | 84/0 | 17 | 216/542/542 | 352/380/380 | 6 | 4 |
| 1001 | 1500 | 5/1/2/889/5/598 | 1 | 1319 | 60 | 120 | 73 | 73/0 | 3 | 584/584/584 | 249/349/349 | 0 | 5 |
| 20260911 | 1500 | 2/2/2/443/2/1049 | 15 | 1340 | 41 | 104 | 107 | 106/1 | 24 | 55/392/392 | 128/253/253 | 668 | 2 |
| 987654 | 1500 | 2/2/3/475/2/1016 | 15 | 1291 | 31 | 163 | 128 | 127/1 | 34 | 54/319/319 | 411/556/556 | 0 | 2 |
| 987654 | 5000 | 16/4/13/2588/20/2359 | 20 | 3526 | 59 | 1395 | 366 | 364/2 | 68 | 139/778/778 | 117/556/556 | 40 | 20 |
| 987654 | 10000 | 30/5/18/5499/35/4413 | 39 | 6793 | 105 | 3063 | 633 | 630/3 | 118 | 139/2294/2294 | 168/1057/1057 | 239 | 35 |

## 附錄 B — Phase2C.6 source/diff summary

本 phase 的 functional diff 集中在老王 mode gate、actual Goal owner、shared coordinator mutation seam、diagnostics 與 tests。worktree 在 phase 開始前已有大量 Phase2B/2C 變更；本次沒有 reset、clean、checkout、restore 或移動那些使用者變更。完整 working-tree status 不應被解讀為只有本 phase 的 diff。
