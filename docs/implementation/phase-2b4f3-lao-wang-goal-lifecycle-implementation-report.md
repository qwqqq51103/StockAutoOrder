# Phase 2B.4F.3 — Lao Wang Goal Lifecycle / Thesis Invalidation Implementation Report

## 1. Executive Result

Phase 2B.4F.3 實作結果為 PASS。

本 phase 將 Lao Wang 的 Goal lifecycle contract 接入既有 named-agent goal-aware runtime：

Goal persistence → TacticalAssessment correction evidence → settled GoalProgress validation
→ actor-private lifecycle continuation → terminal ABORTED reason。

已完成的 fixed-seed implementation validation：

- 42 / 1500
- 1001 / 1500
- 20260911 / 1500
- 987654 / 1500
- 987654 / 5000

結果符合本 phase 的兩個 hard reference：

- pathological 987654 / 5000 / Goal1 在 horizon 前以
  THESIS_INVALIDATED_OPPOSITE_EVIDENCE 終止。
- recoverable 1001 / Goal1 未被 300-count primary gate 誤殺，且保留可恢復的 progress
  與後續 compatible ALLOWED evidence。

本 phase 只完成 implementation correctness 與固定種子驗證，不執行正式 activation
decision，也沒有開始 Phase2C。

## 2. Scope

### In scope

- actor.lao_wang
- Legacy binding：RetailInvestor3
- Personality：CONTRARIAN
- Goal lifecycle continuation / thesis invalidation
- structured termination reason
- evidence accumulator、meaningful settled progress、expiry、re-entry decay、anti-thrash
- candidate runtime integration
- fixed-seed implementation evidence
- Kevin / Black Shark / other-actor regression
- architecture、gap、migration 與 implementation report 更新

### Out of scope

- Lao Wang V1 activation acceptance
- Phase 2B.4F.4
- Kevin behavior、cadence、risk mechanics 或 golden update
- Black Shark behavior tuning
- 林國雄、老王以外角色、永盛投資、Alpha Trading、Phase2C
- Belief、Memory、Relationship、Attention
- 新增 INVALIDATED、EXIT、FORCED_EXIT、PANIC_SELL GoalType
- 正式 4x1500 + 5000 activation gate

## 3. Pre-change Baseline

Phase 2B.4F.2 已完成 contract design，但當時 production Java 尚未保存
structured termination reason，也沒有 Lao Wang-specific one-tick invalidation separation。

本次 baseline 的重要特徵：

- AgentGoal 已有 CREATED、ACTIVE、PAUSED、COMPLETED、ABORTED 等 state，但沒有 terminal
  reason。
- NamedAgentRuntime 已有 generic Goal replacement 與 Kevin goal-aware route。
- Lao Wang startup default 是 LEGACY，candidate route 可由受控設定啟用。
- OrderBook、AccountLedger、settled holdings 與既有 account/trader binding 是既有真相來源。
- Career/UI 不應暴露 actor-private Goal、tactical、risk lifecycle state。

## 4. 實際新增／修改 classes

### 新增

- StockMainAction/model/agent/GoalTerminationReason
- StockMainAction/model/agent/policy/LaoWangGoalLifecyclePolicy
- StockMainAction/src/test/java/StockMainAction/model/agent/LaoWangGoalLifecyclePolicyTest
- StockMainAction/src/test/java/StockMainAction/model/LaoWangGoalLifecycleImplementationTest

### 修改

- StockMainAction/model/agent/AgentGoal
- StockMainAction/model/agent/policy/AgentGoalPolicy
- StockMainAction/model/agent/policy/LaoWangGoalPolicyAdapter
- StockMainAction/model/agent/NamedAgentRuntime
- StockMainAction/src/test/java/StockMainAction/model/LaoWangGoalLifecycleThresholdSimulationTest

### 未引入的 actor-specific dependency

Lao Wang lifecycle 沒有依賴 Kevin 的 risk recovery、cadence、source state 或 private
diagnostics。LaoWangRiskPolicyAdapter 仍是既有的最小 risk adapter；本 phase 沒有為 Lao
偽造一條 Kevin 式 production PAUSED path。

## 5. Termination Reason Model

新增 GoalTerminationReason minimal vocabulary：

| Reason | Semantics |
|---|---|
| TARGET_REACHED | settled GoalProgress 達到 target |
| THESIS_INVALIDATED_OPPOSITE_EVIDENCE | 四項 primary thesis gate 同時成立 |
| GOAL_EXPIRED | active Goal age 達到 3000 ticks 且尚未完成 |
| REPLACED | 既有 generic replacement 或 legacy abort 相容語意 |

不新增 INVALIDATED state。thesis invalidation 使用既有 ABORTED state，並將 reason 寫入
immutable AgentGoal snapshot，與 Goal ID 一起進入 goal history。

completion-first 由 runtime 的 existing GoalProgress reconciliation 優先處理；若完成與
thesis gate 同 tick 發生，結果是 COMPLETED + TARGET_REACHED，不會被 thesis reason 覆蓋。

## 6. Lifecycle State Ownership

LaoWangGoalLifecyclePolicy 是 Lao Wang actor-private 的 evidence / lifecycle owner。
它只保存：

- current Goal ID / GoalType
- opposite evidence count
- weighted opposite pressure
- first opposite evidence age
- meaningful progress timer 與 settled progress marker
- active logical age
- same-direction cooldown
- last termination reason

它不擁有：

- UserAccount / AccountLedger
- settled holdings
- open order
- OrderBook
- price
- matching
- settlement
- random source

AgentGoalPolicy 只增加最小 default continuation hook；其他 actor 的 default 行為為
CONTINUE。所有 Lao Wang 數值與 lifecycle decision 仍由 LaoWangGoalPolicyAdapter 組合
LaoWangGoalLifecyclePolicy。

## 7. Evidence Accumulator

每個 Goal ID 開始時 reset evidence。terminal Goal 的 evidence 不會轉移到下一個 Goal。
同一 Goal / tick 的重複 lifecycle evaluation 會回傳 cached evaluation，避免同一 tick
重複累加。

### Opposite evidence

- BUILD_POSITION + actionable SELL：count 加 1，pressure 加 confidence。
- REDUCE_POSITION + actionable BUY：count 加 1，pressure 加 confidence。
- TacticalAssessment.actionable 必須為 true，且 source action 必須為 directional。
- evidence 可以跨越 HOLD gap 持續存在，不使用 contiguous window。

### HOLD

HOLD 不會：

- 增加 opposite evidence
- 清除 opposite evidence
- 衰減 pressure
- refresh no-progress timer

HOLD 是 neutral observation，不是 thesis recovery，也不是 thesis failure。

## 8. Meaningful Progress

meaningfulProgressDelta：

max(1, ceil(targetDeltaShares * 1%))

只有 settled GoalProgress 的 progressShares delta 達到門檻時才算 meaningful progress。

meaningful progress 的效果：

- lastMeaningfulProgressShares 更新
- ticksSinceMeaningfulProgress refresh
- weightedOppositePressure 乘以 0.75
- lifetime opposite count 不清零

禁止使用 pending order、accepted order、frozen shares、mark-to-market、price movement
或 submitted intent refresh progress timer。

大型 Goal 的 +1 share 若小於 1% threshold，不會 refresh timer；此行為已有 pure
contract test。

## 9. Re-entry Decay

只有 compatible tactical direction 且 execution proposal 實際為 ALLOWED、execution gate
也開啟時，才視為 compatible re-entry：

- weightedOppositePressure 乘以 0.5
- lifetime opposite evidence count 不變
- Goal 不會因一次 compatible observation 自動完成

compatible WAIT、HOLD、risk override、gate closed 或其他不可執行 proposal 都不會假裝
recovery 已發生。

## 10. Expiry

active logical Goal age 達到 3000 active ticks 且 Goal 尚未完成時：

- Goal state：ABORTED
- termination reason：GOAL_EXPIRED

completion-first 仍優先於 expiry。PAUSED 或 risk-frozen duration 不計入正常 active
age；opposite evidence age 與 no-progress timer 也會 freeze。

本 phase 沒有把 GOAL_EXPIRED 映射成 thesis invalidation；兩者在 Goal snapshot、
history、diagnostics 與測試中可區分。

## 11. Anti-thrash

thesis invalidation 時只終止原 Goal：

- invalidation tick 不建立新 Goal。
- invalidation tick 不建立 opposite Goal。
- invalidation tick 不送出新的 trading intent。
- BUILD 不會自動轉成 REDUCE。
- REDUCE 不會自動轉成 BUILD。

同方向 Goal recreation cooldown 為 50 ticks。Lao Wang proposal eligibility 會拒絕
cooldown window 內的同方向 Goal；cooldown 結束後才恢復正常 proposal eligibility。

## 12. Final Runtime Flow

實際 runtime flow：

1. tick start。
2. 取得 settled AccountSnapshot 與既有 market observation。
3. completion-first reconciliation。
4. ensure current Goal；Goal ID 尚未存在時才建立。
5. 對 stateful tactical source 做一次 evaluation。
6. 由 adapter 將 legacy BotDecision 正規化成 TacticalAssessment。
7. 由 RiskPolicy 建立 RiskAssessment。
8. GoalAware route 產生 ExecutionProposal。
9. LaoWangGoalPolicyAdapter 將 Goal、settled GoalProgress、TacticalAssessment、Risk 與
   proposal 交給 actor-private lifecycle policy。
10. continuation outcome 為 CONTINUE 時保留 WAIT、HOLD 或 ALLOWED 的 execution meaning。
11. thesis invalidation / expiry 時將原 Goal 寫成 ABORTED + structured reason，並回傳
    zero-intent HOLD terminal proposal。
12. 非 terminal 且 gate closed 時，proposal 轉成 HOLD；不重複呼叫 tactical source。
13. execution gateway 仍使用既有 prepared-intent path。
14. OrderBook 處理提交、撮合與成交。
15. settlement 完成後由 AccountSnapshot 更新 settled-only GoalProgress。

這是真正的 actor Goal-aware continuation path，不是將
GoalDirectionCompatibility 的字面值由 BLOCKED_BY_GOAL 改名成 WAIT。

## 13. Evaluation Timing and Single Evaluation

每 tick / Goal 最多一個 lifecycle transition。runtime 不會執行：

evaluate → mutate → evaluate again

Lao Wang tactical source 每 model tick 的 source evaluation count 必須等於 horizon，
duplicate source evaluation 必須為 0。lifecycle policy 只讀同一次 cached
TacticalAssessment。

若在 T tick invalidation：

Goal A ACTIVE at T → Goal A ABORTED at T
→ reason THESIS_INVALIDATED_OPPOSITE_EVIDENCE
→ zero new intent at T
→ zero new Goal at T

下一次 normal Goal evaluation 才可能建立後續 Goal，並受 50 tick 同方向 cooldown
約束。

## 14. WAIT / HOLD / ALLOWED Semantics

| Decision | Meaning |
|---|---|
| WAIT | Goal 仍有效、tactical assessment 有意義，但方向與 Goal 不相容，暫不執行 |
| HOLD | 沒有可執行 tactical proposal、低信心、不可執行、no-op、gate closed 或 terminal transition |
| ALLOWED | proposal 通過 Goal-aware strategy、risk 與 execution gateway，可交給既有 execution path |

具體方向：

- BUILD_POSITION + normal BEARISH：WAIT。
- REDUCE_POSITION + normal BULLISH：WAIT。
- 短暫相反證據：Goal 保留 ACTIVE。
- 長期相反證據並同時通過 primary gate：Goal ABORTED，reason 為
  THESIS_INVALIDATED_OPPOSITE_EVIDENCE。

terminal transition 的 HOLD 是 zero-intent diagnostic outcome，不會變成 order。

## 15. Pathological Reference

987654 / 5000 / Goal1 是 pathological hard gate。

既有 reference evidence 是：

- opposite evidence 1616
- no-progress 4957
- 舊行為在 horizon 仍 ACTIVE

新 implementation 對同一 fixed seed：

- Goal1 於 5000 tick horizon 前終止。
- final state 為 ABORTED。
- reason 為 THESIS_INVALIDATED_OPPOSITE_EVIDENCE。
- termination evidence 的 count、pressure、no-progress 與 opposite age 全部滿足
  300 / 180 / 500 / 500。

這修正的是 pathological lock-in，不代表所有相反 tactical signal 都會立即終止 Goal。

## 16. Recoverable Reference

1001 / 1500 / Goal1 是 recoverable hard gate。

既有 reference evidence 是：

- opposite evidence 256
- 後續 compatible evidence 18
- settled progress 1787 → 10504

新 implementation 驗證：

- Goal1 沒有以 THESIS_INVALIDATED_OPPOSITE_EVIDENCE 終止。
- opposite count 未達 300-count primary gate。
- settled progress 與 compatible ALLOWED observation 不會被錯誤視為 thesis failure。
- progress / compatible recovery 的 pressure decay 不清零 lifetime count。

## 17. Zero-progress Cases

重新驗證：

- 1001 / Goal17
- 20260911 / Goal9

兩者均沒有被硬套 thesis invalidation reason。zero progress 本身不是 thesis failure；
若未來達到 active age backstop，合法結果是 GOAL_EXPIRED，而不是自動推導
THESIS_INVALIDATED_OPPOSITE_EVIDENCE。

## 18. Integration Matrix

| Seed | Horizon | Goals | Thesis invalidated | Expired | Active end | WAIT | HOLD | ALLOWED | Source |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 | 1500 | 2 | 1 | 0 | 1 | 453 | 974 | 24 | 1500 |
| 1001 | 1500 | 17 | 0 | 0 | 1 | 346 | 1067 | 86 | 1500 |
| 20260911 | 1500 | 9 | 0 | 0 | 1 | 408 | 1076 | 16 | 1500 |
| 987654 | 1500 | 2 | 1 | 0 | 1 | 455 | 982 | 14 | 1500 |
| 987654 | 5000 | 6 | 5 | 0 | 1 | 1531 | 3210 | 14 | 5000 |

所有 fixed-seed run 都符合 source evaluations = horizon，且 duplicate source evaluation = 0。

## 19. Invalidation Metrics

每一筆 lifecycle termination evidence 會關聯：

- Goal ID
- GoalType
- termination reason
- opposite evidence count
- weighted opposite pressure
- opposite evidence age
- ticks since meaningful progress
- active Goal age
- evaluation tick

implementation test 直接從 policy snapshot 與 Goal history 交叉核對：

- snapshot reason 與 terminal Goal reason 必須一致。
- terminal Goal 的 updated tick 不得晚於 lifecycle evaluation evidence。
- thesis termination evidence 必須滿足四項 primary envelope。
- Goal owner 必須為 actor.lao_wang。

## 20. Thrash Metrics

fixed-seed guard：

- same-direction Goal recreated within 50 ticks：0。
- invalidation tick 建立 opposite Goal：0。
- invalidated BUILD 自動產生 REDUCE：0。
- invalidated REDUCE 自動產生 BUILD：0。
- invalidation tick 發出 SELL / BUY intent：0。

## 21. Determinism

42 / 1500 candidate route 會重跑兩次，使用 Goal history、termination evidence、
decision、order、account、market 與 diagnostics counter 組成 fingerprint；兩次結果一致。

LaoWangGoalLifecyclePolicy 對同一 Goal / tick 會回傳 cache，且沒有時間、執行緒或隨機
造成的 evidence drift。

## 22. RNG Preservation

通過項目：

- stateful tactical source evaluation exactly once per model tick。
- duplicate source evaluation count = 0。
- lifecycle policy source code 不使用 Random、Math.random 或 ThreadLocalRandom。
- lifecycle transition 不新增任何 architecture / diagnostics random draw。

## 23. Account / Settlement

fixed-seed implementation run 驗證：

- Lao Wang reuse 既有 RetailInvestor owner。
- owner 與既有 account identity 綁定。
- retail available funds、frozen funds、stock inventory、frozen stocks 不為負。
- Goal progress 只取 settlement 後 AccountSnapshot 的 settled holdings。
- lifecycle policy 自身不寫入 account、funds、shares 或 frozen state。

## 24. OrderBook / Market

fixed-seed implementation run 驗證：

- candidate route 綁定既有 OrderBook。
- market inventory 在 run 前後守恆。
- lifecycle transition 不直接 submit、cancel 或 match order。
- price 仍只能由既有實際成交結果改變。
- terminal Goal 仍可保留既有 open-order maintenance 的正常生命週期；後續成交只記錄
  settlement history，不會讓 ABORTED Goal revive。

## 25. Rollback

Lao Wang 可由 CANDIDATE rollback 到 LEGACY：

- actor binding 仍是同一個 RetailInvestor3。
- account 仍是同一個既有 account。
- OrderBook 仍是同一個既有 OrderBook。
- holdings、settlement 與市場真相不切換到第二套資料。
- legacy route 不執行 Lao Wang lifecycle continuation gate。

全系統仍保留三種既有 rollback mode：

- Legacy
- Phase2B compatibility
- Phase2B.2 goal-aware

本 phase 沒有刪除任何 legacy 或 Phase2B path。

## 26. Kevin Regression

最初 full-suite regression 發現一個 runtime ordering regression：若 generic goal-aware
route 在 execution gate closed 時也照常呼叫 onDecision，Kevin 的 decision observation
count 會被改變。

修正方式是加入 capability-scoped hook：

- default actor 不要求 blocked-tick lifecycle observation。
- 只有 Lao Wang policy 宣告 requiresContinuationEvaluationWhenExecutionBlocked。
- Kevin cadence / decision observation 回到既有 frozen semantics。

修正後 Kevin targeted suite 通過 5 tests，full Maven suite 亦通過，沒有更新 Kevin
golden。

## 27. Black Shark Regression

Black Shark V1 controls、long-run、parity、risk、rollback 與 tactical tests 均通過。
Black Shark 不會套用 Lao Wang 的 300 / 180 / 500 / 500、3000 age 或 50 cooldown。

## 28. Other Actor Isolation

只有 LaoWangGoalPolicyAdapter override lifecycle continuation 與 proposal cooldown。
AgentGoalPolicy 的 generic default 是 neutral CONTINUE；Kevin、Black Shark、institutional
runtime 與其他 Retail 不會自動取得 Lao Wang 的數值。

## 29. Information Boundary

termination reason、evidence accumulator、active age、cooldown、private Goal history
仍屬 actor-private runtime truth：

- 不加入正式 Career UI。
- 不透過 MainView named-actor projection 暴露。
- 不把 goal、tactical、risk truth 轉成一般玩家可見資訊。
- fixed-seed / debug diagnostics 只存在測試與受控 runtime evidence，不改 UI contract。

## 30. Hard Invariants

本 phase 維持：

- OrderBook 是唯一 matching engine。
- UserAccount / AccountLedger 是唯一 writable accounting truth。
- price 只能由實際成交改變。
- actor.kevin stable identity 不變。
- 不新增第二個 Trader、Account 或 Portfolio。
- Goal progress 只使用 settled holdings。
- lifecycle 不讀全局真值、未送出 order、別的 actor private Goal 或未來事件。
- 不新增 architecture / diagnostics random draw。
- 其他 Retail 維持 legacy。

## 31. Unit Tests

### Lao Wang lifecycle pure policy

LaoWangGoalLifecyclePolicyTest：13 tests，通過。

涵蓋：

- temporary opposite → ACTIVE + WAIT
- HOLD gap evidence persistence
- HOLD neutral
- 四項 primary boundary 與 one-below threshold
- compatible ALLOWED pressure half / count unchanged
- blocked compatible 不視為 recovery
- meaningful settled progress pressure 0.75 / timer refresh
- large Goal tiny progress
- completion precedence
- expiry
- PAUSED freeze
- Goal isolation / terminal non-revival

### Fixed-seed implementation

LaoWangGoalLifecycleImplementationTest：通過。

涵蓋 4x1500 + 1x5000、pathological、recoverable、zero-progress、Goal ID、
termination reason、source exactly once、determinism、cooldown、no auto reverse、
owner/account/OrderBook binding、inventory conservation 與 non-negative account state。

### Threshold replay

LaoWangGoalLifecycleThresholdSimulationTest：通過。

以實際 candidate route replay 4x1500 + 1x5000，測試 5x5 hypothetical threshold grid，
並確認 selected 300 / 500 comparison 同時保留 pathological / recoverable distinction。

## 32. Canonical Pause Interval Trace

本 phase 沒有將 Kevin RiskRecovery mechanics 移植到 Lao Wang production route。現行
LaoWangRiskPolicyAdapter 只在既有 invalid-market 條件下回報 risk 狀態，因此本次
candidate fixed-seed runs 沒有創造假的 production PAUSED interval。

可驗證的 canonical pure-policy pause trace 是：

ACTIVE observation at logical age 2
→ PAUSED observation at model tick 100
→ RESUMED observation at model tick 101

在 pause interval 內：

- activeGoalAge 維持 2。
- opposite evidence count 維持 1。
- no-progress timer 沒有因 wall-clock tick 增加。
- resume 後只恢復 logical active clock。

這符合「若 Lao 尚無 PAUSED production path，先以 pure policy contract test 覆蓋 freeze」
的 F.3 scope；是否在後續 phase 建立 Lao 專屬 risk pause / bounded maintenance 另行決策。

## 33. Maven / Compile / Static Check

### Compile

執行：

mvn -q -DskipTests compile

結果：PASS。

### Full Maven

執行：

mvn -q test

結果：

- Tests run：398
- Failures：0
- Errors：0
- Skipped：2

### Diff check

執行：

git diff --check

結果：PASS（本報告與架構文件更新後再次執行）。

## 34. Remaining Risks

1. Lao Wang V1 尚未 activation。startup default 仍為 LEGACY，candidate implementation
   correctness 不等於產品 acceptance。
2. Lao Wang production risk adapter 仍沒有 Kevin 式 PAUSED / bounded defensive maintenance
   runtime；本 phase 只覆蓋 actor-local pure-policy freeze contract，沒有擴大 risk scope。
3. Zero-progress Goal 在短 horizon 可以仍然 ACTIVE；這是 contract 允許的狀態，後續
   activation gate 需檢查 expiry backstop 是否與產品節奏相容。
4. Fixed-seed evidence 證明 deterministic correctness 與 pathological exit，但尚未證明
   長期經濟性、玩家可讀性、所有 market regime 的行為品質或 UI 呈現。
5. 工作樹包含前面 phases 的既有未提交修改與 untracked artifacts；本報告的 aggregate
   git diff summary 不能被解讀為 F.3-only commit。

## 35. Recommended Next

建議下一步為 Phase 2B.4F.4 Activation Gate / V1 decision，先維持：

- Lao Wang startup default：LEGACY
- Lao Wang V1：CANDIDATE
- Kevin V1：FROZEN
- Black Shark V1：ACCEPTED
- Phase2C：NOT_STARTED

下一 phase 應做 activation decision、必要的 product behavior review 與 rollback readiness
確認；不要在本 phase 自動修改 numeric envelope，也不要開始 Phase2C。

## 36. Git Diff Summary

### F.3 direct implementation files

- AgentGoal lifecycle snapshot 增加 termination reason。
- AgentGoalPolicy 增加最小 continuation capability hook。
- 新增 GoalTerminationReason。
- 新增 LaoWangGoalLifecyclePolicy。
- LaoWangGoalPolicyAdapter 接入 lifecycle evaluation、terminal mapping 與 cooldown。
- NamedAgentRuntime 接入 actor capability-scoped blocked observation、one-tick terminal
  separation 與 zero-intent terminal proposal。
- 新增 pure policy、fixed-seed implementation test，並更新 threshold replay test。
- 新增本 implementation report；更新 lifecycle contract plan、migration plan、gaps。

### 工作樹 aggregate 狀態

在本次 report 產生前，git diff --stat 顯示 17 個既有 tracked files，合計
1214 insertions、101 deletions；git status 同時顯示前階段的大量 untracked runtime、
strategy、test 與 architecture artifacts。這些變更包含整個 Phase2B migration history，
不能全部歸因於 Phase2B.4F.3，也沒有在本 phase 清理或回復使用者既有修改。
