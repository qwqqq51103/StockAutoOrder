# Phase 2C.4 — Lao Wang Controlled Belief → Goal Design Report

日期：2026-09-13
Phase：**Phase2C.4**
性質：**DESIGN / CONTRACT / BOUNDARY / SEMANTICS / ACTIVATION PLANNING**
角色範圍：`actor.lao_wang` only
結論：**PASS_DESIGN；GOAL_AWARE NOT ACTIVATED**

## 1. Executive result

Phase2C.4 已完成 Belief → Goal 的 controlled contract design，沒有開始 production
implementation，也沒有改變正式 Java 行為。

選定的核心不是讓 Belief 直接控制交易，而是：

```text
BeliefView
  -> LaoWangBeliefGoalInterpreter
  -> GoalEvidenceAssessment
  -> single LaoWangGoalDecisionCoordinator
  -> GoalDecision
  -> existing Goal lifecycle
  -> Goal + TacticalAssessment + RiskAssessment
  -> GoalAwareRetailExecutionStrategy
  -> ExecutionProposal -> OrderIntent -> OrderBook / settlement
```

Belief 只在 Goal layer 被消費；它不讀寫 Tactical、Risk、Execution、OrderIntent、
OrderBook 或帳務。`GOAL_SHADOW` 被選為 Phase2C.5 的下一個 implementation target，
但本 phase 沒有把 mode 寫入 production enum，也沒有解除 `GOAL_AWARE` reserved guard。

## 2. 實際新增／修改 classes

### Production Java classes

**沒有新增或修改 production Java class。**

### Tests

**沒有新增或修改 test class。** Phase2C.5 所需 test class、fixture、metrics 與 gate 已
寫入 test plan，留待下一階段 implementation。

### 本 phase 實際新增／修改文件

- `docs/architecture/belief-goal-contract.md`
- `docs/architecture/lao-wang-belief-goal-v1-design.md`
- `docs/architecture/belief-goal-runtime-flow.md`
- `docs/architecture/phase-2c4-belief-goal-gap-audit.md`
- `docs/implementation/phase-2c4-belief-goal-design-report.md`
- `docs/architecture/phase-2c-roadmap.md`（Phase2C.4 status bookkeeping）
- `docs/architecture/migration-plan.md`（Phase2C.4 status bookkeeping）

既有 dirty worktree 中屬於前期 Phase2B／Phase2C 的 Java、測試與文件變更均未回復、未
清理、未重寫。

## 3. Final runtime flow

### 3.1 Current production flow（unchanged）

```text
tick T
  -> observation cut
  -> optional LaoWang OBSERVE_ONLY Belief update once
  -> discard BeliefView before Goal path
  -> existing Legacy / Phase2B candidate runtime
  -> TacticalAssessment -> RiskAssessment -> ExecutionProposal
  -> OrderIntent -> existing gateway -> OrderBook
  -> settlement -> queue own facts for T+1
```

目前 `BeliefRuntimeMode.GOAL_AWARE` 仍不可啟用，老王 Belief 不影響 Goal。這是本 phase
刻意保留的 production behavior。

### 3.2 Target shadow / future aware flow

```text
T start
  -> apply actor mode at boundary
  -> one immutable public/own observation cut
  -> deliver queued own facts from T-1
  -> ActorObservationAdapter
  -> EvidenceExtractor
  -> ActorBeliefEngine.updateAtMostOnce(T)
  -> immutable BeliefView
  -> LaoWangBeliefGoalInterpreter
  -> GoalEvidenceAssessment
  -> legacy source normalize once -> TacticalAssessment
  -> RiskPolicy -> RiskAssessment
  -> settled GoalProgress/current Goal snapshot
  -> one GoalDecision by single coordinator
  -> at most one lifecycle mutation
  -> Goal + Tactical + Risk -> existing execution strategy
  -> ExecutionProposal -> OrderIntent -> OrderBook
  -> AccountLedger/UserAccount settlement
  -> queue own observations for T+1
```

`GOAL_SHADOW` 將上述 Belief/Goal decision 放在 isolated shadow state；actual Goal、account、
order、price、market、RNG 與 legacy source trace 不得改變。

## 4. TacticalAssessment mapping and Goal thesis

### 4.1 Selected mapping

| Goal | primary support | corroboration | contradiction | special rule |
|---|---|---|---|---|
| BUILD_POSITION | `breakout_exhausted` | `selling_pressure_strengthening` | `breakout_genuine`；buying pressure 只作 counter-context | selling pressure 不可單獨等於 safe buy |
| REDUCE_POSITION | `breakout_genuine` | `buying_pressure_strengthening` | `breakout_exhausted`／selling pressure | buying pressure saturation 不可單獨建／替換 |

`liquidity_tightening` 只作 uncertainty／execution context，從不直接支持或反駁 Goal。
Mapping 是老王的 contrarian interpretation，不是 global mapper，也不是 hindsight truth。

### 4.2 Belief state normalization

- `UNKNOWN`：不 support、不 contradict、不 safe；可記 uncertainty。
- `STALE`：不把過期證據當反向事實；不能 sole create/invalidate。
- `RETIRED`：完全不貢獻。
- `ACTIVE`：還要經 confidence band、role、freshness、conflict 與 persistence gate。
- saturated buying pressure：只可 corroborate；sole Goal decision exact zero。
- sparse liquidity：不可 global block；UNKNOWN 不可 treated as safe。

## 5. WAIT / HOLD semantics

Belief 本身不回傳 WAIT/HOLD execution disposition：

- `WAIT`：Goal 仍有效、tactical assessment 有意義但方向不合；
  `BUILD_POSITION + normal BEARISH → WAIT`、`REDUCE_POSITION + normal BULLISH → WAIT`。
- `HOLD`：沒有可執行 tactical proposal、低信心、no-op、不可行、gate closed 或 terminal
  transition。
- Belief evidence 不足時，Goal layer 是 `NO_GOAL` 或 `KEEP`；不能把 uncertainty 直接
  改名為 WAIT，也不能轉成 risk pause。

## 6. Selected Goal decision model

採用 bounded immutable `GoalDecision`：

```text
CREATE | KEEP | PAUSE | RESUME | INVALIDATE | REPLACE | NO_GOAL
```

- `CREATE`：account candidate + thesis + persistence + stability 全通過；
- `KEEP`：現有 Goal 有效或 evidence 不足以終止；
- `PAUSE`／`RESUME`：RiskRecoveryPolicy only；
- `INVALIDATE`：persistent contradiction + no settled progress，由 unified coordinator
  唯一產生；
- `REPLACE`：terminal 後、至少跨 tick，且 cross-direction stable；
- `NO_GOAL`：沒有可行 account candidate 或 thesis gate 未通過。

### 6.1 Persistence

選定 hybrid：`consecutive streak + bounded 8-tick accumulated window + settled no-progress`。
Phase2C.5 shadow starting envelope：

```text
CREATE: 2 consecutive + 3 qualifying / 8 + primary/corroborating pair
INVALIDATE: 3 consecutive + 3 contradiction / 8 + settled no-progress
cross-direction: 3 stable eligible / 8
same-direction cooldown: existing 50 ticks
```

這些是 shadow characterization inputs，不是 production tuning 或 activation guarantee。

## 7. Tactical invalidation reconciliation

比較結果：

- Option A「Belief replaces Tactical」：拒絕，會把 V1 cognitive confidence 升格成 truth，
  並破壞 Phase2B tactical protection。
- Option B「Belief contributes existing accumulator」：**選定**。Belief 與 tactical
  各保留 typed channel，最後由 single coordinator 產生一次 GoalDecision；不粗暴相加
  raw confidence。
- Option C「Belief higher-level gate、Tactical still independent terminal engine」：拒絕
  為獨立架構，因會有 dual lifecycle owner；只保留其 execution boundary 精神。

`GoalDirectionCompatibility` 只保留 Legacy／Phase2B compatibility；新 path 不可只把
`BLOCKED_BY_GOAL` 字面改成 `WAIT`。

## 8. RiskRecoveryPolicy and max-pause fallback

- Risk 觸發後原 Goal 保持 `PAUSED`。
- paused tick Belief 可以更新，但 Goal age、evidence streak、no-progress 與 cooldown
  clocks freeze。
- bounded defensive maintenance 依 exposure、open orders、hysteresis、stable ticks；
  Belief UNKNOWN/conflict 不能自行 pause。
- max-pause 仍是 `PAUSED + MAX_PAUSE_FALLBACK_PENDING/ACTIVE`；不自動 resume、不 reverse、
  不新增 EXIT／FORCED_EXIT／PANIC_SELL、不因單一 signal 建 Goal。
- risk resolved 後才可在 resume boundary 重新讀最新 Belief；只 resume 原 Goal，或由同一
  coordinator 明確作後續 invalidation；不在 pause 中 replacement。

canonical pause interval trace：

```text
actorId, goalId, startTick, endTick?, duration,
riskCause, exposure start/end, open-order start/end,
defensive proposal/intent/fill counts,
stable recovery ticks, maxPauseReached, closed, outcome
```

## 9. Three-mode rollback

### Existing execution rollback

```text
Legacy
  -> Phase2B compatibility
  -> Phase2B.2 goal-aware
```

三者保留，無刪除或升格 global default。

### Belief-local rollback

```text
BELIEF_OFF -> OBSERVE_ONLY -> GOAL_SHADOW -> reserved GOAL_AWARE
```

Phase2C.4 的 actual state 是 `BELIEF_OFF` default／`OBSERVE_ONLY` explicit；`GOAL_SHADOW`
只定義 target；`GOAL_AWARE` 未 activation。mode 在 tick boundary 生效，OFF 不讀 retained
shadow state。

## 10. Invariants and information boundary

- `OrderBook` 唯一 matching engine。
- `UserAccount`／`AccountLedger` 唯一 writable accounting truth。
- Price 只能由實際成交改變。
- Goal progress 只用 settled holdings。
- stable `actor.lao_wang`／`RetailInvestor3` identity 不變。
- 不新增 Trader／Account／Portfolio。
- BeliefView 不含 mutable engine／other actor／future truth；Goal 不讀 raw evidence。
- Belief 不進 Tactical、Risk、Execution、OrderIntent、OrderBook。
- private Goal／Thesis／Belief／Risk diagnostics 不進正式 UI/Career save。
- 不新增 architecture／diagnostic Random draw。
- other Retail、Kevin、Black Shark、Yongsheng 保持原 mode。

## 11. Phase2C.5 test plan

下一階段至少建立以下測試；本 phase 僅完成 specification：

| test | minimum assertion |
|---|---|
| `BeliefGoalPolicyPureTest` | same immutable view → same assessment/decision；role mapping；unknown/stale/retired/saturation/liquidity |
| `LaoWangBeliefGoalShadowTest` | shadow computes CREATE/KEEP/INVALIDATE/REPLACE without actual mutation |
| `LaoWangBeliefGoalShadowParityTest` | OFF／OBSERVE_ONLY／SHADOW control pair price/order/account/RNG/source parity |
| `LaoWangBeliefGoalShadowLongRunTest` | fixed seeds 4×1500 + 5000 characterization；bounded traces/metrics |
| `LaoWangBeliefConflictTest` | competing beliefs → conflict；no forced direction |
| `LaoWangBeliefAntiThrashTest` | 50-tick same direction；3/8 cross direction；no same-tick opposite Goal |
| `LaoWangBeliefWrongBeliefTest` | synthetic wrong Belief yields deterministic uncorrected GoalDecision |
| `LaoWangBeliefGoalRollbackTest` | SHADOW→OBSERVE_ONLY→OFF restores unchanged legacy behavior |

Metrics must include proposal counts/rates per 1000, lifetime, reversals, conflicts, uncertainty
blocks, saturation sole trigger, sparse-liquidity sole block, UNKNOWN-as-safe, STALE sole
decision, RETIRED contribution, same-tick opposite Goal, anti-thrash and canonical pause intervals。

Exact-zero requirements：

```text
saturated buying pressure sole Goal decision = 0
liquidity UNKNOWN treated SAFE = 0
STALE sole create/invalidate = 0
RETIRED contribution = 0
same-tick opposite Goal = 0
```

## 12. Definition of Done for this design phase

- Belief consumer boundary is typed and actor-scoped。
- GoalThesis／GoalEvidenceAssessment／GoalDecision semantics are explicit。
- A/B/C tactical reconciliation is recorded and Option B selected。
- UNKNOWN／STALE／RETIRED／saturation／sparse liquidity semantics are non-ambiguous。
- risk pause／recovery／max-pause fallback are separate from Belief uncertainty。
- completion-first、settled-only、no same-tick opposite Goal、same-direction cooldown are explicit。
- GOAL_SHADOW rollback and diagnostics are defined without production activation。
- Phase2C.5 tests and metrics are ready。
- production behavior difference is NONE。
- independent document review：PASS；P0=0、未解決 P1=0；P2 residual risks 已記錄於 gap audit。

## 13. Verification evidence

### Baseline before Phase2C.4 documents

```text
mvn -q test
Tests run: 421, Failures: 0, Errors: 0, Skipped: 2
```

### Final verification

```text
mvn -q -DskipTests compile
PASS

mvn -q test
PASS — Tests run: 421, Failures: 0, Errors: 0, Skipped: 2

git diff --check
PASS — exit code 0；僅有既有 LF/CRLF normalization warning，沒有 whitespace error。
```

本 phase 仍沒有 production Java／test source change，因此 final Java behavior 與 baseline
相同；上述 test 是 final document state 的 regression confirmation。

## 14. Remaining risks and next phase

Residual risks：

- current Belief V1 的 buying-pressure saturation 仍需 shadow guard；
- liquidity proposition sparse，可能造成 candidate evidence 不足；
- production extractor 的 contradiction coverage 尚未擴大；
- current runtime ordering／same-tick Goal activation 尚未由 shadow 以外的 implementation
  改造；
- provisional 2/3/8 persistence envelope 未經 Phase2C.5 characterization。

Phase2C.5 readiness：**READY**，但只准從 pure policy + isolated `GOAL_SHADOW` 開始。
不得直接開始正式 activation campaign；正式 4×1500 + 5000 gate 應在 Phase2C.6（或
另行明確編號的等價 activation phase）簽核。

Phase2C：不開始 Phase2C.5 以外的 actor migration、Memory、Relationship、Career 或 UI。

## 15. Git diff summary

本 phase scope 內的變更如下：

- 新增 5 份 Phase2C.4 architecture／implementation design 文件；
- 更新 `docs/architecture/phase-2c-roadmap.md`，記錄 Phase2C.4 完成、Phase2C.5 ready、
  Phase2C.6 activation gate 與 Phase2C.7 deferred seams；
- 更新 `docs/architecture/migration-plan.md`，記錄本 phase 的 contract、boundary、
  rollback 與 readiness status；
- production Java、test source、Maven dependency、runtime mode wiring：0 change；
- `git diff --check`：PASS，exit code 0；輸出中的 LF/CRLF warning 是既有工作區換行
  正規化提示，不是 whitespace error。

工作區其餘未提交內容屬於前期 Phase2B／Phase2C phases；本 phase 沒有 revert、清理或
改寫那些內容。
