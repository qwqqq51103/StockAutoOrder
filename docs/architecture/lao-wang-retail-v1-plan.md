# Lao Wang Retail V1 Runtime Plan

狀態：**IMPLEMENTED CANDIDATE / FORMAL ACCEPTANCE REVIEW**

本文件記錄 Phase 2B.4F 對 `actor.lao_wang` 的實際 runtime 邊界、政策審查與
回滾設計。它不是把 Lao Wang 宣告為 startup candidate，也不取代既有
`docs/architecture/migration-plan.md` 的 phase gate。

## 1. Actor identity 與 ownership

| 項目 | 固定值 |
|---|---|
| Stable named identity | `actor.lao_wang` |
| Legacy binding | `RetailInvestor3` |
| Retail slot | `retailInvestors[2]` |
| Personality | `BotPersonality.CONTRARIAN` |
| Runtime mode default | `LEGACY` |
| Writable account | 既有 `RetailInvestor3.getAccount()` |
| Matching engine | 既有 `OrderBook` |

`LaoWangRuntime` 只持有既有 `RetailInvestorAI` 的 reference 與 policy composition；
它不建立 Trader、UserAccount、Portfolio、OrderBook 或第二份交易真相。Identity
binding 仍由 `ImportantActorBinder` 依既有 legacy ID 完成。

## 2. Audit decision

### Goal

結果：**REUSE_WITH_LAOWANG_POLICY**。

既有的 BUILD/REDUCE 與 settled-holdings progress vocabulary 足以表達 Lao Wang V1
的 target exposure，但不能直接重用 Kevin 命名的 `LegacyKevinGoalPolicy`。因此新增
`LaoWangGoalPolicyAdapter`，使用 `CONTRARIAN` 的既有 Retail target ratio，從 account
snapshot 建立 bounded `BUILD_POSITION` 或 `REDUCE_POSITION`；它不呼叫 tactical source，
也不在 tactical 結果之後反推 Goal。

### Tactical

結果：**REUSE**。

`LegacyRetailTacticalPolicyAdapter` 將現有 `BotStrategy` 經由
`LegacyBotDecisionTacticalAdapter` 正規化為 `TacticalAssessment`。它保存同 tick source
decision cache，使 runtime 在執行 gate 之後消費相同 assessment，不重複呼叫 stateful
source。

### Risk

結果：**LEGACY_ONLY**。

Legacy `BotDecision.RiskDisposition` 仍由原 Retail source／compatibility execution
boundary 保留；Lao V1 不把它升格成 Kevin 的 `RiskRecoveryPolicy`、stable-tick pause、
max-pause fallback 或 defensive maintenance。`LaoWangRiskPolicyAdapter` 只提供
canonical invalid-market guard 與 normal risk record，不產生假的 `RISK_OVERRIDE`。

### Cadence

結果：**REUSE_EXISTING_RETAIL**。

不新增 `AgentCadencePolicy`，不使用 `KevinCadencePolicy`、`KevinCadenceProfile` 或
Kevin 的 cooldown。既有 `AdaptiveBotStrategy`／`RegimeAwareBotStrategy` 保有 source
cooldown、event suppression、open-order guard 與 opportunity eligibility。candidate route
在 execution gate 前評估一次 source，維持原始 source state/RNG evaluation cadence。

### Execution strategy

結果：**ADAPTED**。

共用 `GoalAwareRetailExecutionStrategy`，但透過
`forLegacyRetailSource(...)` 建立 canonical-only、legacy-source-semantics mode：
source 已由既有 `SmartOrderPlanner` 決定 market/limit/FOK、quantity ratio 與 price offset，
candidate 不再套用第二次 Kevin-shaped urgency/style transformation。它仍實際形成：

```text
Goal + TacticalAssessment + RiskAssessment
    -> GoalAwareRetailExecutionStrategy
    -> ExecutionProposal
    -> OrderIntent
```

## 3. Runtime flow

```text
StockMarketModel.runSimulationTick()
  -> maintain all Retail orders
  -> read-only opportunity selection
  -> actor.lao_wang route (only when mode=CANDIDATE)
     -> configure source / public event
     -> NamedAgentRuntime.ensureGoalBeforeStrategy
     -> LegacyRetailTacticalPolicyAdapter.evaluateSource (once)
     -> existing RetailInvestorAI.prepareBotExecution
     -> NamedAgentRuntime.prepare (consume same-tick tactical cache)
        -> LaoWangRiskPolicyAdapter
        -> GoalAwareRetailExecutionStrategy
        -> ExecutionProposal
     -> RetailInvestorAI.executePreparedIntent
  -> MainForce route unchanged
  -> OrderBook.processOrders(stock)
  -> NamedAgentSettlementObserver for Lao candidate
  -> analysis / invariant validation
```

Source 評估位於 Goal 建立之後、既有 execution gate 之前。這個位置同時滿足 Goal
先於 candidate execution composition 的邊界，以及 legacy source 的 state/RNG draw
順序。`NamedAgentRuntime` 的 tactical call 在同 tick 只讀 cache；若 gate 關閉，source
仍已經依 legacy 行為評估一次，但不會送出 proposal intent。

Legacy mode 不進上述 candidate route，仍使用原有：

```text
BotStrategy.decide -> RetailInvestorAI.executeBotDecision -> existing intent gateway
```

## 4. Source and personality boundary

Lao Wang 使用 `localBotStrategies[2]` 的 `RegimeAwareBotStrategy(CONTRARIAN, 2)`。runtime
不把 contrarian 的「下跌低接／上漲減碼」語意硬編入 common runtime；這些仍是 source
輸出的 `TacticalAssessment`。沒有建立 Belief、Memory、Relationship 或新的 actor state。

## 5. Goal / WAIT / HOLD semantics

`LaoWangGoalPolicyAdapter` 以 settled account exposure 建立 active Goal。當 Goal 為
`BUILD_POSITION` 時，bullish tactical 可進入 execution；bearish tactical 是 `WAIT`。
當 Goal 為 `REDUCE_POSITION` 時，bearish tactical 可執行；bullish tactical 是 `WAIT`。

- `HOLD`：source 沒有 actionable proposal、confidence 不足、quantity 為 no-op，或
  execution gate／invalid market 使其不可執行。
- `WAIT`：Goal 仍 active、tactical assessment 有方向與足夠 confidence，但方向與
  Goal 不相容；proposal 不含 intent。
- `ALLOWED`：Goal、tactical、risk 與既有資源限制均通過，才產生 `OrderIntent`。
- `RISK_OVERRIDE`：Lao V1 不由 adapter 偽造；真正的 source risk disposition 仍留在
  legacy source boundary。

這是本階段唯一預期的 gameplay-level behavior difference：在 BUILD Goal 期間，legacy
可能執行一個 SELL，而 candidate 將其表達為 WAIT。這不是 tuning 或 contrarian threshold
修改，而是 Goal-aware path 的正式語意；因此 formal exact world parity 仍需 review。

## 6. Information boundary

`AgentGoal`、`TacticalAssessment`、`RiskAssessment`、未送出的 `ExecutionProposal`／
`OrderIntent` 與 source evidence 只存在 model/runtime validation boundary。Lao diagnostics
accessor 為 package-local，沒有新增 UI projection，也沒有把 private state 放進
`AgentRuntimeContext`、正式 Career UI 或 public information panel。

## 7. Rollback and activation

- `StockMarketModel.setLaoWangRuntimeMode(LEGACY|CANDIDATE)` 是 actor-scoped switch。
- `setLaoWangCandidateEnabled(false)` 只切回既有 legacy Retail route。
- rollback 不重建 actor、account、holdings、portfolio、OrderBook，不補造 transaction，
  不修寫 price。
- startup default 維持 `LEGACY`。
- Kevin 的三模式與 Black Shark 的 `LEGACY/CANDIDATE` switch 不受 Lao mode 影響。
- 即使 controlled candidate evidence 可 deterministic replay，也不自動切換 startup。

## 8. Invariants

- `OrderBook` 仍是唯一 matching engine。
- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- Price 只在既有實際成交 pipeline 改變。
- `actor.lao_wang` stable identity 與 `RetailInvestor3` delegate 不變。
- Goal progress 只讀 settlement 後的 settled holdings。
- Retail、institutional、MainForce 的 tick ordering 與 `OrderBook.processOrders()` timing
  不變。
- 新增 runtime/support/diagnostics 沒有 `Random` draw。
- 其他 Retail actor 不進 Lao candidate route。

## 9. Validation boundary

本階段的 correctness validation 使用四個 fixed seeds（42、1001、20260911、987654）
各 500 ticks 的 candidate A/B deterministic replay，另有 150-tick Goal disposition slice、
160-tick legacy characterization 與 candidate->legacy rollback。這不是 Phase2C，也不是
新的長期 gameplay tuning campaign；正式 activation 仍由後續 sign-off 決定。

