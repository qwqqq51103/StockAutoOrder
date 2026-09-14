# Lao Wang Thesis Invalidation Architecture Decision

## Status

`PROPOSED — Phase 2B.4F.2 design complete; implementation pending separate sign-off`

本 decision 只批准設計方向，不代表 production Java 已實作或 Lao Wang 已達 activation
ready。

## Context

Phase 2B.4F.1 對 `actor.lao_wang` candidate route 的 review 顯示：

- formal evidence：11,000 ticks、29 Goals、3,312 WAIT ticks、154 ALLOWED ticks；
- WAIT → ALLOWED within 20 ticks：28 / 3,312 = 0.8454%；
- longest no-progress Goal：4,957 ticks；
- `987654 @ 5000 / Goal1` 為 BUILD_POSITION，settled progress 1,200、opposite
  assessments 1,616、compatible ALLOWED after first opposite 為 0、結束仍 ACTIVE；
- potential lock-in windows：5；
- current WAIT semantics 本身符合「Goal 有效但方向不適合」，但缺乏 Goal-level thesis
  invalidation / expiry contract。

現有 lifecycle state 為 `CREATED`、`ACTIVE`、`PAUSED`、`COMPLETED`、`ABORTED`、
`FAILED`。`AgentGoal` 沒有 structured termination reason；`AgentGoalPolicy` 沒有
continuation evaluation hook。若直接把 WAIT 改成 ABORT 或把 Goal direction flip 寫進
generic runtime，會破壞 WAIT／HOLD 分離、actor ownership 與 rollback boundary。

## Constraints

1. 不修改 OrderBook、UserAccount、AccountLedger、price mutation 或 settlement truth。
2. 不新增第二個 Trader、Account、Portfolio 或 matching engine。
3. 不引入 Belief、Memory、Relationship、EvidenceGraph。
4. 不使用 hidden future state、other actor private Goal 或 global oracle。
5. 不把 HOLD 當 opposite evidence。
6. 不因 single BUY／SELL 自動 invalidate、replace 或翻轉 Goal。
7. 不讓 invalidated BUILD 自動 REDUCE，也不讓 invalidated REDUCE 自動 BUILD。
8. 不把 Lao Wang semantics 升格為 universal Kevin／Black Shark contract。
9. 保留 Legacy、Phase2B compatibility、Phase2B.2 goal-aware rollback。
10. Lifecycle evaluation 必須 deterministic，不能新增 Random draw。

## Decision

### 1. Reuse ABORTED with structured reason

不新增 `INVALIDATED` state。使用現有 `ABORTED` terminal state，並增加最小 structured
termination reason vocabulary：

```text
TARGET_REACHED
THESIS_INVALIDATED_OPPOSITE_EVIDENCE
GOAL_EXPIRED
REPLACED
```

`TARGET_REACHED` 對應 COMPLETED；其餘三項對應 ABORTED。`FAILED` 保留既有 execution／
system failure 語意。`RESOURCE_UNAVAILABLE` 是 execution outcome，不直接終止 Goal。

reason 應進 immutable Goal terminal history 或同等 immutable termination event；不能只
寫 log 字串。

### 2. Hybrid evidence gate

採用 hybrid model：

```text
opposite actionable count across non-contiguous ticks
+
confidence-weighted decaying pressure
+
settled meaningful-progress timer
+
evidence age
```

初始 behavior envelope：

```text
count >= 300
pressure >= 180
no-progress >= 500 ticks
evidence age >= 500 ticks
```

opposite evidence 僅由 actionable opposite BUY／SELL 累積；HOLD 不增加。compatible
ALLOWED 將 pressure 減半但不 reset lifetime count；meaningful settled progress 將
pressure 乘 0.75 並刷新 no-progress timer。這避免一個 compatible tick 抹除長期證據，
也避免 source HOLD cadence 把證據切碎。

### 3. Relative meaningful progress

```text
meaningfulProgressDelta = max(1, ceil(targetDeltaShares * 1%))
```

進度只來自 settled `GoalProgress`。pending／accepted／frozen／mark-to-market 不算
進度。

### 4. Safety expiry only

V1 有 bounded max-age safety backstop：`3,000 active ticks`。Expiry 與 thesis
invalidation 分開；expiry 只回答「Goal 活太久」，不宣稱 thesis 已被反證。Risk PAUSED
期間應凍結 active age／evidence，且不引入 Kevin RiskRecovery semantics。

### 5. One-tick separation and anti-thrash

在 tick T 觸發 invalidation：

```text
Goal A ACTIVE
→ Goal A ABORTED(reason=THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
→ no new Goal / no new intent in T
→ normal Goal proposal resumes at T+1 or later
```

同方向 re-evaluation 另受 50-tick actor-local cooldown。這是 Goal lifecycle cooldown，
不是 Kevin 2/3/3 trade cadence，也不會改變其他 actor。

### 6. Conservative open-order policy

目前不證明 Goal-owned order attribution 足夠可靠，因此 invalidation 時：

```text
stop creating new intents for invalidated Goal
leave existing open orders to existing order maintenance
```

Lifecycle policy 不直接 cancel、market sell、market buy、force exit、寫帳務或改價格。

### 7. Generic port decision

`AgentGoalLifecyclePolicy = DEFER`。先讓 `LaoWangGoalPolicyAdapter` 擁有 actor-specific
continuation evaluator；若 runtime 需要接點，優先在既有 `AgentGoalPolicy` 增加 default
hook，default 為 CONTINUE，不建立全新 universal interface。

## Alternatives considered

### Alternative A — Add INVALIDATED lifecycle state

拒絕。它在當前 semantics 與 ABORTED 都是 terminal stop，只會增加每個 actor、legacy
adapter、history、UI projection 與 rollback 的 state surface；reason 已足以區分原因。

### Alternative B — Raw count only

拒絕作為完整 contract。它能跨 HOLD 累積，但忽略 confidence quality、no-progress 與
evidence age；容易把高頻短期反向訊號當成 thesis failure。

### Alternative C — Weighted score only

拒絕作為完整 contract。legacy confidence 尚未校準成跨 seed 的可比較機率，少量高信心
signal 不應單獨取得 Goal termination authority。

### Alternative D — Fixed time window only

拒絕。老王 source cadence 會在 SELL 之間插入 HOLD；窄窗可能錯過跨 cadence 的 persistent
contrary evidence。

### Alternative E — Immediate replacement / direction flip

拒絕。它會把 evidence correction 與 Goal creation 混成同一 decision，破壞 traceability，
並違反不得自動 BUILD↔REDUCE reversal 的產品決策。

## Consequences

### Positive

- WAIT 保留為合法、可解釋的短期 persistence state。
- source HOLD 不再切碎 Goal-level evidence。
- pathological active/no-progress Goal 有 deterministic exit。
- recoverable Goal 不會被低 threshold grid 過早殺死；1001/Goal1 是明確 counterexample。
- completion、invalidation、replacement、expiry、risk pause、WAIT、HOLD 各有清楚
  domain responsibility。
- 不需要 Belief／Memory 就能完成 V1 lifecycle correction。

### Costs / risks

- 需要讓 AgentGoal history 保存 structured termination reason。
- 需要 actor-local mutable accumulator 與 cooldown state。
- 既有 NamedAgentRuntime 的 same-tick replacement path 必須對 Lao Wang invalidation
  分支加以隔離。
- invalidated 前已存在的 open orders 可能仍然成交，需由既有 order maintenance 處理。
- 300／180／500／500 與 3,000／50 是 behavior envelope，仍需 implementation phase
  fixed-seed revalidation；不能直接視為 activation KPI。

## Migration and implementation boundary

1. 新增 immutable termination reason value；保留既有 constructors 的 compatibility default。
2. 建立 Lao Wang private lifecycle evaluator／state，禁止放入 generic runtime magic numbers。
3. 在 Goal-aware path 每 tick 只呼叫一次 continuation evaluation。
4. completion first、risk independent、invalidation before execution、post-settlement
   progress 的 timing 依 plan 實作。
5. 產生 actor-private diagnostics，但不進 Career UI。
6. 先以 pure policy tests，再以 4×1500 + 5000 fixed-seed integration validation。

## Compatibility and rollback

- Legacy path 不執行 thesis invalidation。
- Phase2B compatibility path 保留 legacy GoalDirectionCompatibility semantics。
- Phase2B.2 goal-aware path 才可啟用新 Lao Wang lifecycle contract。
- rollback 只切換 actor route，不重建帳戶、持倉、OrderBook 或價格。
- Kevin V1 與 Black Shark V1 不使用此 actor-specific threshold／cooldown。

## Reopen triggers

需重新開 Architecture Gate 的情況：

- 想加入獨立 INVALIDATED state；
- 想把 contract 泛化給 Kevin／Black Shark／第三 actor；
- 想取消 open orders、forced liquidation 或新增 EXIT GoalType；
- 想讓 Belief／Memory／Relationship 成為 V1 prerequisite；
- 想跨日持久化 evidence；
- implementation 仍保留 5000-tick pathological lock-in，或出現大量 single-signal
  false invalidation／same-direction thrash；
- 需要改變 tick order、Random ownership、settlement timing、OrderBook 或帳務 truth。

## References

- `docs/architecture/lao-wang-goal-lifecycle-contract-plan.md`
- `docs/implementation/phase-2b4f1-lao-wang-goal-direction-review.md`
- `StockMainAction/src/test/java/StockMainAction/model/LaoWangGoalDirectionReviewTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/LaoWangGoalLifecycleThresholdSimulationTest.java`

