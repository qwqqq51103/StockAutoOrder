# Phase 2B.4F.2 — Lao Wang Goal Lifecycle / Thesis Invalidation Design Report

## Report metadata

- Phase：`Phase 2B.4F.2`
- Date：2026-09-13
- Nature：Product Behavior Contract Design + Architecture Specification
- Result：`PASS`（design complete；implementation 尚未開始）
- Production Java：`UNCHANGED`
- Actor：`actor.lao_wang`
- Legacy binding：`RetailInvestor3`
- Personality：`CONTRARIAN`
- Startup default：`LEGACY`
- Kevin V1：`FROZEN`
- Black Shark V1：`ACCEPTED`
- Phase2C：`NOT_STARTED`

本階段只完成 contract design、architecture decision 與 analysis-only threshold replay。
沒有修改 `src/main/java`、沒有 tuning production behavior、沒有開始 activation 或
Phase2C。

## 1. Executive Decision

### 1.1 Decision

本 phase 的 thesis invalidation contract 已設計完成，判定 `PASS`。建議下一個
implementation phase 採用：

```text
existing ABORTED state
+
structured GoalTerminationReason
+
hybrid non-contiguous opposite evidence
+
settled no-progress gate
+
bounded age safety backstop
```

這不是直接宣告 Lao Wang V1 已 activation ready；它是讓 implementation 可以開始的
設計輸出。正式 activation 必須在 implementation 後重新執行固定 seed validation。

### 1.2 Final design choices

| Dimension | Decision |
|---|---|
| Lifecycle state | `REUSE_ABORTED` |
| Termination reason | `STRUCTURED` |
| Opposite evidence | `HYBRID` |
| No-progress required | `YES` |
| Expiry | `SAFETY_BACKSTOP` |
| Re-entry decay | `DECAY` |
| Completion priority | `COMPLETION_FIRST` |
| Auto Goal reversal | `FORBIDDEN` |
| Direct trading on invalidation | `FORBIDDEN` |
| Existing open orders | `LEAVE_TO_EXISTING_MAINTENANCE` |
| Anti-thrash | `COOLDOWN` |
| New generic GoalLifecyclePolicy | `DEFER` |

### 1.3 Core contract sentence

```text
Goal provides persistence
evidence provides correction
progress provides validation
invalidation provides exit
```

WAIT 不被刪除；它會變成「evidence 尚未達到 invalidation gate 時的合法 persistence」。

### 1.4 實際新增／修改的 classes 與檔案

- Production classes 新增：無。
- Production classes 修改：無。
- Analysis-only class 新增：`StockMainAction.model.LaoWangGoalLifecycleThresholdSimulationTest`。
- 既有 production class、Goal runtime、OrderBook、AccountLedger、UI 與其他 actor
  path：均未由本 phase 修改。
- Architecture／report artifacts：本報告、lifecycle contract plan、thesis invalidation
  ADR，以及 `gaps.md` 的 phase-status metadata。

## 2. Current Lifecycle Gap

Phase2B.4F.1 已證明 current Goal-aware WAIT path 在架構上確實存在，但 Goal 可以在
長期相反 tactical evidence 下保持 ACTIVE：

- 11,000 ticks、29 Goals；
- 3,312 WAIT ticks、154 ALLOWED ticks；
- WAIT → ALLOWED within 20 ticks：28 / 3,312 = 0.8454%；
- longest no-progress：4,957 ticks；
- `987654 @ 5000 / Goal1`：BUILD_POSITION、settled progress 1,200、1,616 opposite
  assessments、0 compatible ALLOWED after first opposite、ending ACTIVE；
- potential lock-in windows：5。

現有 `CREATED`、`ACTIVE`、`PAUSED`、`COMPLETED`、`ABORTED`、`FAILED` 能表示成功、風險
暫停、替換與一般停止，但不能回答：

```text
這個 Goal 沒完成，為什麼在長期 evidence 已不支持時仍然繼續 ACTIVE？
```

目前 production `AgentGoal` 沒有 structured termination reason，`AgentGoalPolicy` 也
沒有 continuation／thesis evaluation seam。這是 design gap，不是本 phase 要直接修改
production 的理由。

## 3. Domain Definitions

### Goal completion

settled holdings 達成 Goal objective，例如 BUILD 的 target settled shares reached。
Completion 是成功，不是 thesis invalidation。

### Thesis invalidation

Goal 尚未完成，但支持 Goal 的原始 thesis 已被長期、可執行、具品質的相反 evidence
推翻，且 settled progress 停滯。它只終止原 Goal：

```text
BUILD_POSITION → ABORTED(reason=THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
REDUCE_POSITION → ABORTED(reason=THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
```

不自動建立相反 Goal，不直接交易。

### Replacement

Higher-priority Goal policy 主動選擇另一個 Goal。Replacement 是 policy priority change，
不是 thesis proof failure；兩者必須在 structured reason 與 trace 中分開。

### Abort / failed

- `ABORTED` 是 terminal state；reason 說明停止原因。
- `FAILED` 保留給 execution／system failure，不用來包裝正常 thesis invalidation。

### Risk pause

Risk pause 是 execution safety state，與 Goal thesis 不同。PAUSED 期間不因 risk state
自動 invalidation，也不引入 Kevin RiskRecovery semantics。

### WAIT / HOLD

```text
WAIT = active Goal + meaningful opposite tactical + invalidation threshold not reached
HOLD = no actionable tactical proposal / source HOLD / low confidence / no-op / feasibility block
```

HOLD 不是 contrary evidence，也不刷新或清除 evidence counter。

## 4. Completion vs Invalidation vs Replacement

| Concept | Trigger | State result | Can create opposite Goal? | Trading side effect |
|---|---|---|---:|---|
| Completion | settled target reached | `COMPLETED` | No | no forced trade |
| Thesis invalidation | hybrid opposite evidence + no-progress + age | `ABORTED` + structured reason | No | no new intent |
| Replacement | explicit higher-priority Goal proposal | old Goal `ABORTED` + `REPLACED` | only later normal evaluation | no forced reversal |
| Abort | explicit existing stop path | `ABORTED` | No | existing path semantics |
| Risk pause | risk policy active | `PAUSED` | No | bounded defensive path only if separately owned |
| Expiry | bounded active age reached | `ABORTED` + `GOAL_EXPIRED` | No | no forced trade |

### Priority

1. Settled target completion。
2. Risk pause／defensive safety（freeze lifecycle evidence）。
3. Explicit existing replacement。
4. Thesis invalidation gate。
5. Age safety backstop。
6. Resource／open-order／execution block（只產生 HOLD／maintenance outcome，不直接
   宣稱 thesis invalid）。

如果 resource 不足與 thesis gate 同時出現，resource 是 execution outcome；在 risk 未
active 時，若 thesis gate 已達標，Goal reason 仍可為 thesis invalidation。若 risk 已
active，先維持 PAUSED，待 risk path 結束後再判斷。

## 5. Opposite Evidence Model

### 5.1 Decision: HYBRID

採用：

```text
opposite actionable count
+ confidence-weighted pressure
+ no-progress duration
+ evidence age
```

Opposite 定義：

```text
BUILD_POSITION + actionable TacticalAction.SELL
REDUCE_POSITION + actionable TacticalAction.BUY
```

`TacticalAssessment.actionable()` 必須為 true；source HOLD、低於 actionable confidence、
quantity zero 或非方向性結果不計入。

### 5.2 Proposed V1 envelope

```text
oppositeEvidenceCount >= 300
weightedOppositePressure >= 180
ticksSinceMeaningfulProgress >= 500
oppositeEvidenceAge >= 500
```

四個條件需同時成立，才產生 `THESIS_INVALIDATED_OPPOSITE_EVIDENCE`。

`180` 是品質門檻，約等於 300 次、平均 confidence 0.60 的 evidence；它不是把
confidence 當客觀勝率，而是避免大量低品質 signal 取得單獨 termination authority。

### 5.3 Counter behavior

- opposite action：`count += 1`、`pressure += confidence`。
- source HOLD：count／pressure 不變。
- compatible `ALLOWED`：pressure 減半，lifetime count 不歸零。
- meaningful settled progress：pressure 乘以 0.75，刷新 no-progress timer。
- compatible 但被 resource／risk 阻擋：不視為成功 re-entry，不自動降低 pressure。
- counter 以 Goal ID scope 保存；Goal terminal 後不移植到下一個 Goal。

### 5.4 Why not the other options

| Option | Decision | Reason |
|---|---|---|
| Raw count only | Reject as complete contract | 沒有 quality、progress、age guard |
| Weighted score only | Reject as complete contract | legacy confidence 尚未跨 seed 校準 |
| Fixed time window only | Reject | source HOLD cadence 會切碎 evidence |
| Hybrid | **Accept** | 同時保留 persistence、品質、進度與 bounded duration |

## 6. No-progress Model

### 6.1 Source of truth

```text
Goal progress = GoalProgress.progressShares()
```

只使用 settled account holdings。以下都不可刷新 progress：

- pending order；
- accepted order；
- frozen asset；
- mark-to-market；
- price change；
- submitted but unfilled intent。

### 6.2 Meaningful progress

```text
meaningfulProgressDelta = max(1, ceil(targetDeltaShares * 1%))
```

只有相對 target 足夠的 settled delta 才刷新 `ticksSinceMeaningfulProgress`。這避免
大型 Goal 以 `+1 share` 永久延長生命。

`progressRatio = settledProgress / targetDeltaShares` 作為 normalized diagnostics，
不取代 settled progress，也不使用 price 或 asset value。

### 6.3 Required gate

no-progress 是 thesis invalidation 的必要條件，不可只因 opposite evidence 次數到達
就終止 Goal。這保留短期相反訊號造成 WAIT 的空間。

## 7. Expiry Model

### 7.1 Decision

`G = SAFETY_BACKSTOP`，不是一般 gameplay thesis rule。

建議：

```text
maxActiveGoalAge = 3,000 active ticks
```

Expiry 的語意是「Goal 在有限 runtime 內活太久」，不是「市場已證明 thesis 錯誤」。
因此 termination reason 為 `GOAL_EXPIRED`，不寫成 `THESIS_INVALIDATED`。

### 7.2 Age accounting

- 從 Goal activation 開始計算 active age。
- 若未來 Goal 進入 risk `PAUSED`，pause duration 不算普通 tactical active age；evidence
  與 no-progress timer 同步 freeze。
- 不採用 Kevin 的 2/3/3 trade cadence 或 risk recovery counter。
- expiry 仍須 completion-first；已完成的 Goal 不得被標記 expired。

### 7.3 Why a backstop is needed

`1001/Goal17` 與 `20260911/Goal9` 都是 zero-progress active Goal，但在 1500 ticks 內
尚未達到本提案的 300 opposite count。它們不應因短期 evidence 被過早 invalidation；
若長時間仍無有效結束，max-age backstop 提供第二條可解釋退出路徑。

## 8. Re-entry / Evidence Decay

### 8.1 Compatible re-entry

`BUILD + BUY` 或 `REDUCE + SELL` 的 compatible `ALLOWED`：

- 代表原 Goal 再次可執行；
- 不代表 Goal completed；
- 不自動建立新 Goal；
- pressure 減半，但 lifetime count 不歸零；
- no-progress timer 只有在實際 settled meaningful progress 時才刷新。

### 8.2 Decay choice

選 `DECAY`，而非 `RESET`：

```text
one compatible ALLOWED ≠ complete refutation of prior contrary evidence
```

這避免 `100 opposite evidence → one BUY → counter=0`。若未來 evidence 長期反轉，
多次 compatible ALLOWED 與實際 settled progress 會逐步降低 pressure；若沒有進度，
仍可能再次達到 gate。

### 8.3 HOLD behavior

HOLD 不增加 opposite evidence，也不降低 pressure。它只表示當 tick 沒有可執行 tactical
proposal，不能被當成支持或反對 Goal 的證據。

## 9. Threshold Simulation

### 9.1 Method

新增 analysis-only test：

`StockMainAction/src/test/java/StockMainAction/model/LaoWangGoalLifecycleThresholdSimulationTest.java`

它重新執行實際 candidate route：

```text
42 / 1500
1001 / 1500
20260911 / 1500
987654 / 1500
987654 / 5000
```

共取得 29 個 Goal series，於 test memory 中套用 hypothetical threshold；不 mutate
`AgentGoal`、Account、OrderBook、Price 或 production policy。threshold simulation 不
使用 P&L、assets、return 作目標。

為避免結果過度樂觀，replay gate 對 pressure 採保守的 non-reset 累計；它沒有把未來
實作的 decay 當成可以掩蓋 pathological case 的條件。這不是 production behavior。

### 9.2 Required 5×5 grid

每格格式為：

```text
W / R / Z
W = would-invalidate Goal count
R = recoverable 1001/Goal1 被過早 invalidated count
Z = zero-progress Goal 被 invalidated count
```

| No-progress \ Opposite | 10 | 25 | 50 | 100 | 200 |
|---:|---:|---:|---:|---:|---:|
| 20 | 11/3/4 | 7/1/2 | 6/1/1 | 6/1/1 | 5/1/0 |
| 50 | 8/1/3 | 7/1/2 | 6/1/1 | 6/1/1 | 5/1/0 |
| 100 | 7/1/2 | 7/1/2 | 6/1/1 | 6/1/1 | 5/1/0 |
| 250 | 7/1/2 | 7/1/2 | 6/1/1 | 6/1/1 | 5/1/0 |
| 500 | 5/1/0 | 5/1/0 | 5/1/0 | 5/1/0 | 5/1/0 |

所有 grid cells 的 `naturalCompletionInvalidated=0`，且都能命中 987654/5000
pathological reference；但所有 grid cells 也都會過早傷害 `1001/Goal1`。因此規格
提供的最高 opposite threshold 200 不足以形成 V1 envelope。

### 9.3 Boundary check

額外測試 boundary：

```text
opposite=300
no-progress=500
weighted pressure floor=180
evidence age=500
```

結果：

```text
wouldInvalidate = 3
recoverableInvalidated = 0
naturalCompletionInvalidated = 0
zeroProgressInvalidated = 0
pathologicalInvalidated = true
```

這個 boundary 會處理 42/1500 與 987654/1500、987654/5000 類型的長期 lock-in，
保留 1001/Goal1 的 later-compatible recovery counterfactual；zero-progress short
windows 則留給 max-age safety backstop，不靠低 count 直接殺死。

### 9.4 Interpretation

`300/500` 是 design starting envelope，不是經由收益最佳化得到的 magic number。它的
選擇依據是：

- 能辨識已觀察的 5000-tick pathological case；
- 不以 single signal 或低 persistence 作終止；
- 不過早殺死已觀察的 recoverable Goal；
- 不把 zero-progress case 誤解成已被充分證明的 thesis failure；
- 保留後續 implementation fixed-seed revalidation 空間。

## 10. False Invalidation Analysis

### 10.1 Recoverable counterexample

`1001 @ 1500 / Goal1`：

- 256 opposite assessments；
- first opposite 後有 18 次 compatible ALLOWED；
- progress 由 1,787 增至 10,504；
- 最終 Goal 由 replacement 結束。

5×5 grid 的最高 `opposite=200` 仍會把它過早 invalidation；`300/500` boundary 將
它保留。這證明單純 `10 SELL → invalidate BUILD` 或 `200 + 500` 都太敏感。

### 10.2 Zero-progress cases

`1001/Goal17` 與 `20260911/Goal9` 在 review horizon 內為 0 settled progress，分別有
44／126 opposite evidence 且保持 ACTIVE。提案不以 44／126 直接宣判 thesis invalid，
而以：

1. sustained evidence + 300 count 的 primary gate；
2. 3,000 active ticks 的 expiry backstop；
3. actor-private diagnostics；

提供區分「尚未證明失效」與「活太久」的路徑。

### 10.3 Completion safety

模擬所有 25 個 cells 都沒有 natural completion 被 invalidation 先截斷。Implementation
仍必須以 completion-first unit test 固定此優先序。

## 11. Pathological Goal Analysis

### 11.1 Required pathological reference

```text
seed=987654
horizon=5000
Goal=BUILD_POSITION / actor.lao_wang.goal.1
settled progress=1200
opposite assessments=1616
no-progress after first opposite=4952
ending state=ACTIVE
```

在 proposed envelope：

```text
count >= 300                 PASS
pressure >= 180              PASS（無 compatible ALLOWED reset）
no-progress >= 500           PASS
evidence age >= 500          PASS
→ ABORTED / THESIS_INVALIDATED_OPPOSITE_EVIDENCE
```

因此 `P = WOULD_INVALIDATE`。

### 11.2 No direct market action

Invalidation 只停止追求原 Goal：

- 不 market sell holdings；
- 不 market buy；
- 不改 price；
- 不寫 AccountLedger；
- 不取消尚未被證明為 Goal-owned 的 open order；
- 不同 tick 建立相反 Goal。

## 12. State Matrix

| Goal state | Tactical | Evidence | Progress | Result |
|---|---|---|---|---|
| ACTIVE BUILD | actionable BUY | below threshold | meaningful or recent | `ALLOWED`，繼續 BUILD |
| ACTIVE BUILD | actionable SELL | below threshold | no-progress 尚未達標 | `WAIT`，累積 opposite evidence |
| ACTIVE BUILD | actionable SELL | threshold reached | no-progress + age reached | `ABORTED` + thesis reason |
| ACTIVE BUILD | HOLD | 不計 opposite | any | `HOLD`，Goal 保持 ACTIVE |
| ACTIVE REDUCE | actionable SELL | below threshold | meaningful or recent | `ALLOWED`，繼續 REDUCE |
| ACTIVE REDUCE | actionable BUY | below threshold | no-progress 尚未達標 | `WAIT`，累積 opposite evidence |
| ACTIVE REDUCE | actionable BUY | threshold reached | no-progress + age reached | `ABORTED` + thesis reason |
| ACTIVE any | any | any | target reached | `COMPLETED` 優先 |
| ACTIVE any | any | any | risk active | `PAUSED`／risk path，freeze lifecycle evidence |
| ACTIVE any | any | any | resource blocked | `HOLD`／existing maintenance，不等於 thesis invalid |

## 13. Termination Reasons

### 13.1 Minimal V1 vocabulary

| Reason | State | Meaning |
|---|---|---|
| `TARGET_REACHED` | COMPLETED | settled objective reached |
| `THESIS_INVALIDATED_OPPOSITE_EVIDENCE` | ABORTED | hybrid contrary evidence + no-progress + age |
| `GOAL_EXPIRED` | ABORTED | active-age safety backstop |
| `REPLACED` | ABORTED | explicit higher-priority Goal replacement |

`MANUAL_ABORT`、`RESOURCE_UNAVAILABLE`、完整 reason universe 不在本次最小 contract。既有
`FAILED` 保留給 system／execution failure。

### 13.2 Storage proposal

下一個 implementation phase 應將 termination reason 放進 immutable terminal Goal
snapshot，或建立能與 Goal ID 一對一關聯的 immutable `GoalTermination` event。只存在
log 不足以支援 diagnostics、replay 與 history。

## 14. Evaluation Timing

### 14.1 Two-stage timing

```text
T start
  → settled AccountSnapshot / existing progress check
  → completion-first
  → ensure current Goal
  → source once
  → TacticalAssessment adapter
  → independent RiskAssessment
  → lifecycle continuation evaluation
  → WAIT/HOLD/ALLOWED or terminal transition
  → execution gateway
  → OrderBook matching / settlement
  → post-settlement GoalProgress
```

### 14.2 Invalidation timing

Thesis invalidation 在 tactical 已 normalization、risk 已判斷、execution 尚未建立新 intent
時評估。若 gate 成立：

```text
Goal A ACTIVE at T
→ Goal A ABORTED at T with structured reason
→ no Goal B and no new intent at T
→ next Goal evaluation at T+1 or later
```

completion 在 tick 開始的 settled state 先判斷，post-settlement 若達標也必須優先完成，
不得被 pending invalidation 蓋掉。

### 14.3 No double evaluation

每 tick／每 Goal 只能有一個 lifecycle decision。不能 `evaluate → mutate → evaluate`
再做第二次 transition。stateful tactical source 也只能用同 tick cached assessment。

## 15. Open Orders on Invalidation

### Decision

`LEAVE_TO_EXISTING_MAINTENANCE`。

目前尚未證明每一張 open order 都有可靠 Goal ownership attribution；因此：

```text
invalidate Goal
→ stop creating new intents for that Goal
→ existing open orders remain under existing order maintenance
```

Lifecycle policy 不直接 cancel、改 order、改價格或新增 Goal-owned order mapping。若
後續發現 invalidation 後的 stale order 是安全問題，應另開 order maintenance decision，
不在本 contract 偷渡。

既有 order 之後成交時，可作為歷史 settlement observation；不可讓已 terminal Goal
重新變回 ACTIVE，也不可重新建立 thesis。

## 16. Anti-thrash Design

### 16.1 Decision

`M = COOLDOWN`。

必要最小規則：

1. invalidation tick 不建立新 Goal；
2. 下一 tick 才能再次進行一般 Goal proposal；
3. 同方向 Goal 在 invalidation 後至少 50 ticks 不可重新建立；
4. cooldown 只屬 Lao Wang Goal lifecycle，不是 trade cadence；
5. repeated invalidation 要留下 count／reason／tick diagnostics。

### 16.2 Why not reset-only

若 invalidation 後立刻清空所有 lifecycle state，current exposure policy 可能下一 tick
又建立相同 BUILD，形成：

```text
invalidate BUILD
→ recreate BUILD
→ invalidate BUILD
```

50-tick same-direction cooldown 提供最低 hysteresis，但不把 Kevin 2/3/3 cadence 引入
Lao Wang。

## 17. RNG / State Ownership

- lifecycle evaluator deterministic；不得 Random。
- evidence accumulator、pressure、no-progress、age、cooldown 都是 actor-private
  runtime state。
- `AgentGoal` 仍是 immutable value object；transition 產生新 snapshot。
- `OrderBook` 是唯一 matching engine。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- price 只能由 actual fill 改變。
- Goal progress 只用 settled holdings。
- lifecycle policy 不直接操作 market、account、order book。

## 18. Information Boundary

可用：

- 自身 `TacticalAssessment`；
- 自身 settled `GoalProgress`；
- 自身 AccountSnapshot、open-order summary、execution result；
- public market observation、tick/time；
- 自身 Goal 與 actor-local lifecycle state。

禁止：

- other actor Goal／Strategy／Belief／Memory／Portfolio；
- hidden event truth／future state；
- global oracle；
- 任何把 private reason 送入正式 Career UI 的 projection。

Sandbox／Debug 未來可顯示 exact lifecycle reason；本 phase 不改 UI。

## 19. Proposed V1 Contract

### 19.1 Behavioral contract

```text
WAIT remains valid below invalidation threshold.
HOLD never counts as contrary evidence.
Opposite evidence accumulates across HOLD gaps.
Persistent opposite evidence + no settled progress + age invalidates the Goal.
Completion wins over invalidation.
Invalidation uses ABORTED + structured reason.
Invalidation never reverses Goal direction or directly trades.
Invalidation does not create a same-tick replacement.
Same-direction recreation is cooldown-bounded.
Expiry is a safety backstop, not thesis proof.
Risk pause remains independent.
```

### 19.2 Ownership

目前不新增 generic `AgentGoalLifecyclePolicy`。下一個 implementation phase 讓
`LaoWangGoalPolicyAdapter` 擁有 `evaluateContinuation(...)` 等價責任；如 runtime 需要
hook，優先在現有 `AgentGoalPolicy` 增加 default continuation method，其他 actor default
為 CONTINUE，避免新增 universal magic numbers。

## 20. Unit Test Plan

下一個 implementation phase 建立 `LaoWangGoalLifecyclePolicyTest`，用純 deterministic
policy scenario，不依賴完整 stochastic market：

1. temporary opposite evidence → WAIT；
2. single SELL／BUY 不會 invalidation；
3. SELL/HOLD/SELL 仍累積同一 Goal evidence；
4. HOLD 不計 opposite；
5. persistent opposite + no settled progress → INVALIDATED；
6. compatible ALLOWED 降低 pressure 但不 reset count；
7. meaningful settled progress 刷新 timer；
8. `+1 share` 不會在大型 target 永久刷新 timer；
9. completion beats invalidation；
10. invalidation 不反轉 Goal；
11. invalidation 不改 Account／OrderBook／Price；
12. existing open orders 留給 maintenance；
13. same-direction recreation 受 cooldown 約束；
14. expiry 與 thesis invalidation reason 分離；
15. risk pause freezes lifecycle evidence；
16. no Random／同 tick 不重複 transition。

本 phase 已新增的 threshold replay 不是 production policy unit test；它只負責以實際
4F.1 candidate evidence 驗證 envelope。

### 20.2 本 phase 實際執行的驗證

```text
mvn -q -Dtest=LaoWangGoalLifecycleThresholdSimulationTest test  PASS
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0

mvn -q -DskipTests compile                                      PASS

mvn -q test                                                     PASS
Tests run: 384, Failures: 0, Errors: 0, Skipped: 2

git diff --check                                                PASS
```

完整 Maven suite 包含本工作樹先前 Phase2B／Black Shark 變更的回歸測試；因此這是
current-worktree regression evidence，不把它誤稱為只由本 phase 產生的測試集合。
`git diff --check` 沒有 whitespace error；Git 對既有 CRLF 檔案提出的 line-ending
normalization warning 不構成 diff check failure。

本 phase 沒有新增或修改 `src/main/java`。工作樹仍包含前面 phase 已存在的 production
Java 變更，本報告不將那些既有變更歸入本 phase，也不對其做 revert。

### 20.3 Git diff / scope summary

本 phase 的實際 artifact scope 為：

- 新增 `docs/architecture/lao-wang-goal-lifecycle-contract-plan.md`；
- 新增 `docs/architecture/decisions/lao-wang-thesis-invalidation.md`；
- 新增本報告；
- 新增 `LaoWangGoalLifecycleThresholdSimulationTest`，僅供 analysis-only replay；
- 在既有 `docs/architecture/gaps.md` 增加 Phase2B.4F.2 design-status gap；
- 沒有新增／修改 production class、Goal runtime、OrderBook、AccountLedger 或 UI。

目前 working tree 的 aggregate `git diff --stat` 顯示 17 個 tracked files、1,214
insertions、101 deletions，並另含多個前面 Phase2B／Black Shark 的 untracked artifacts；
該 aggregate 不等於本 phase delta。就本 phase scope 而言，production Java delta 為零，
所有新增內容均為 architecture／implementation report／analysis test 或 gap metadata。

## 21. Integration Test Plan

implementation 後重新執行：

```text
42 / 1500
1001 / 1500
20260911 / 1500
987654 / 1500
987654 / 5000
```

量測至少：

- WAIT count／duration／exit reasons；
- re-entry within 1/3/5/10/20 ticks；
- opposite evidence count、pressure、age、decay；
- invalidation count／reason／tick；
- Goal completion／replacement／expiry；
- no-progress longest and active-end Goal；
- same-direction re-entry／thrash；
- open orders after invalidation；
- source exactly once、determinism、RNG fingerprint；
- OrderBook／AccountLedger／settled progress／identity／rollback invariants。

這是 future implementation validation，不是本 phase 的 activation gate；本 phase 不啟動
正式 Phase2B.3 long-run activation campaign。

## 22. Acceptance Criteria

### Design acceptance

- [x] Completion、invalidation、replacement、abort、risk pause、WAIT、HOLD 已分離。
- [x] Lifecycle state 選擇為 reuse ABORTED，不新增 INVALIDATED state。
- [x] Structured termination reason vocabulary 已縮到 V1 最小集合。
- [x] Opposite evidence 不受 HOLD cadence 切碎。
- [x] HOLD 明確不計入 opposite evidence。
- [x] No-progress 只使用 settled GoalProgress。
- [x] Relative meaningful progress 已定義。
- [x] Expiry 與 thesis invalidation 已分離。
- [x] Compatible re-entry 的 pressure decay／不 reset 規則已定義。
- [x] One-tick separation、completion priority、risk/resource precedence 已定義。
- [x] Open-order policy、anti-thrash、RNG、information boundary 已定義。
- [x] New generic GoalLifecyclePolicy decision 為 DEFER。
- [x] Threshold simulation 完成 5×5 grid 與 selected boundary check。
- [x] Pathological 987654 Goal 在 selected envelope 下會 invalidation。
- [x] Recoverable 1001 Goal1 在 selected envelope 下保留。
- [x] Production Java unchanged。

### Implementation gate that remains

以下不是本 phase failure，而是下一 phase 必須證明的 hard gate：

- same pathological 5000-tick lock-in 不再存在；
- single opposite signal 不會大量誤殺 Goal；
- no same-direction thrash；
- no auto direction reversal；
- no account／matching／price mutation；
- no RNG drift；
- Kevin／Black Shark regression remains green。

## 23. Remaining Risks

1. `300/180/500/500` 與 `3,000/50` 仍是 proposed behavior envelope，不是 activation-
   validated tuning。
2. Threshold replay 對 pressure 採保守 non-reset，尚未證明 decay 在完整 runtime 中的
   interaction；implementation 後需重跑。
3. `AgentGoal` 目前尚未保存 structured termination reason；這是下一 implementation
   phase 的 contract migration。
4. 目前 open order 尚未有 Goal-owned attribution；leave-to-maintenance 可能讓舊單在
   invalidation 後成交。
5. `NamedAgentRuntime` 現有 general replacement semantics 可能同 tick 建新 Goal；
   Lao Wang invalidation path 必須單獨 enforce one-tick separation。
6. Zero-progress short Goals 在 selected primary gate 下不一定立即 invalidation，需由
   active-age backstop 與後續 integration evidence 驗證。
7. 固定五組 run 是 contract evidence，不等同正式廣泛 statistical validation。
8. 沒有跨日 persistence、Belief、Memory、Relationship 或 Career UI；本 phase 不處理。

## 24. Recommended Next

建議下一個獨立 sign-off phase：

```text
Phase 2B.4F.3 — Lao Wang Goal Lifecycle / Thesis Invalidation Implementation
```

該 phase 才可修改 production Java，並必須先實作 pure policy tests，再重跑固定 seed
integration validation。不得自動開始 Phase2C、Belief、Memory、Relationship、其他 actor
或正式 activation gate。

## Design artifacts

- `docs/architecture/lao-wang-goal-lifecycle-contract-plan.md`
- `docs/architecture/decisions/lao-wang-thesis-invalidation.md`
- `docs/implementation/phase-2b4f2-lao-wang-goal-lifecycle-design-report.md`
- `StockMainAction/src/test/java/StockMainAction/model/LaoWangGoalLifecycleThresholdSimulationTest.java`
