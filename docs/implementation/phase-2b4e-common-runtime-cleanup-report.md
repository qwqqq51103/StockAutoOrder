# Phase 2B.4E — Common Runtime Targeted Cleanup & Third-Actor Readiness Implementation Report

## 1. Executive Result

**Phase2B.4E：PASS**。本階段完成 `TARGETED_ONLY` common runtime cleanup；
`intended behavior difference = NONE`，沒有新增第三名 actor，也沒有啟動 Phase2C。
Kevin V1 維持 `FROZEN`，Black Shark V1 維持 `ACCEPTED`，startup default 維持
`LEGACY`。

## 2. Scope

本階段實作範圍是：移除 common tactical model 的 legacy producer type coupling、
收斂 common runtime context、明確隔離 Retail／Institutional execution boundary，
以及抽取不改變 ownership 的 settlement observation wiring。

刻意未做：Lao Wang 或其他第三 actor、Kevin／Black Shark tuning、universal cadence、
generic observer、GoalType expansion、RiskAssessment full family split、Belief／
Memory／Relationship、Phase2C 與 global default migration。

## 3. Pre-change Baseline

- 修改前完整 Maven suite：`Tests run: 378, Failures: 0, Errors: 0, Skipped: 2`。
- 修改前 `git diff --check`：PASS。
- 工作樹在本階段開始前已包含前期 Phase2B.4B／4C／4D 與其他使用者變更；本次未
  reset、revert、clean 或移動那些檔案。

## 4. TacticalAssessment Cleanup

`TacticalAssessment` 現在是 family-neutral immutable value object，欄位包含 bias、
actionable、bounded confidence、`TacticalAction`、reason、order metadata 與
observed tick；不再含 `BotDecision.Action` 或 `BotDecision.RiskDisposition`。

Legacy mapping 固定如下：

| Legacy source | Canonical value |
|---|---|
| `BotDecision.Action.BUY` | `TacticalAction.BUY`／`TacticalBias.BULLISH` |
| `BotDecision.Action.SELL` | `TacticalAction.SELL`／`TacticalBias.BEARISH` |
| `BotDecision.Action.HOLD` 或 null | `TacticalAction.HOLD`／neutral、不可執行 |

Legacy 的 quantity、confidence、order type、price offset、reason 由
`LegacyBotDecisionTacticalAdapter` 進行 bounded normalization。`BotDecision` 只在
Retail／Kevin compatibility boundary 重新組回，並不回流成 generic model。

## 5. TacticalAction

新增 `StockMainAction.model.strategy.TacticalAction`，目前只提供 `BUY`、`SELL`、
`HOLD` 與 directional 判斷。Black Shark adapter 直接由 `InstitutionalDecision.Action`
映射到此 enum，不建立假的 `BotDecision`。

## 6. AgentRuntimeContext

`AgentRuntimeContext` 收斂為 immutable common observation：

`AgentIdentity + MarketSnapshot + AccountSnapshot + settled holdings + OpenOrderSummary
+ public event effect + tick`。

已移除 common `aggressiveOpportunity`；common context 不再攜帶 Retail config、
personality、SmartOrderPlanner state 或 Institutional-specific detail，也沒有以固定
`false` 假裝 family extension。

## 7. Family Runtime Extensions

新增：

- `RetailRuntimeExtension`：目前承載 Retail-only `aggressiveOpportunity`。
- `RetailRuntimeSupport`：typed optional Retail support hook。
- `RetailTacticalPolicy`：在既有 `AgentTacticalPolicy` 上提供 Retail extension overload。

`NamedAgentRuntime` 只在 Retail prepare path 建立並傳遞 extension；Institutional path
仍使用 `InstitutionalRuntimeInput`／`InstitutionalExecutionContext`，不接收 Retail
extension。未建立 universal extension registry。

## 8. ExecutionContext Boundary

現有 `ExecutionContext` 明確分類為 **RETAIL_ONLY**，保留其既有名稱與 API，避免
無必要的 package／class big-bang rename。它仍可包含 Retail personality、config、
opportunity、pending buy 與 Retail slippage inputs；這些資料不會上移到
`AgentRuntimeContext`。

Institutional execution 使用獨立 `InstitutionalExecutionContext`，common orchestration
不要求兩個 family 共用 Retail-shaped execution data。

## 9. ExecutionStrategy Boundary

`ExecutionProposal` 的 `sourceAction` 已改為 `TacticalAction`，並保留
`HOLD`／`WAIT`／`ALLOWED`／`RISK_OVERRIDE`／legacy `BLOCKED_BY_GOAL` disposition。

Goal-aware canonical flow 為：

```text
Goal + TacticalAssessment + RiskAssessment
        -> GoalAwareRetailExecutionStrategy
        -> ExecutionProposal
        -> OrderIntent
        -> existing Retail execution gateway
```

`GoalDirectionCompatibility` 不再是 Phase2B.2 normal-decision engine；它只保留在
legacy／compatibility path。Goal-aware path 直接組合 Goal type、tactical bias、risk
assessment 與 Retail execution capability。

## 10. RiskAssessment Decision

本階段沒有把 Kevin-shaped `RiskAssessment` schema 假裝成 universal schema，也沒有
新增或擴大 Black Shark 以 `0`／`false`／`null` 填充 family semantics 的做法。既有
Black Shark compatibility result 的 neutral fields 仍是已知 schema debt，不宣稱為
universal meaning。既有 `RiskRecoveryPolicy`、Kevin risk adapter 與 Black Shark risk
policy 各自維持 family ownership；typed
`RiskAssessment` family hardening 延後為 `FUTURE_HARDENING`。

## 11. StockMarketModel Routing

`StockMarketModel` 只做最小 routing cleanup：Kevin 的 owned open-order IDs 在原有
位置收集後，傳入 coordinator 的 settlement overload；Black Shark 由其 runtime
wrapper 使用同一個窄責任 helper。未改寫 tick loop、actor composition、Random 建立
順序或 `OrderBook.processOrders()` 呼叫位置。

## 12. Settlement Observation

新增 `NamedAgentSettlementObserver`，責任限定為 actor-scoped read-only observation：

```text
existing OrderBook.processOrders()
  -> existing fill/account settlement
  -> runtime.onAfterSettlement(settled account)
  -> runtime record account observation
  -> runtime record owned open-order ids
```

helper 不呼叫 matching engine、不寫帳戶、不寫價格、不建立 transaction，也不直接
改 Goal。既有 Black Shark `recordGoalEndState` callback 仍保留；沒有建立第二份
settlement truth。

## 13. Diagnostics Boundary

`KevinGoalDiagnostics`、`KevinActionabilityTrace` 與 `KevinReentryAttributionTrace`
只在 Kevin actor-specific diagnostics 邊界把 `TacticalAction` 映射回 legacy action
欄位。`RiskPauseInterval` 與既有 Kevin pause diagnostics 仍是 canonical pause
evidence；本階段沒有再造 generic pause truth，也沒有完成 generic observer。

Goal、Tactical、Risk、cadence、pause detail 與 source decision 維持 model／coordinator／
validation boundary，不進正式 UI 或其他 actor 的可讀 state。

## 14. RNG Preservation

本階段新增的 enum、adapter、context extension 與 settlement helper 都沒有
`Random`／`Math.random()`／`ThreadLocalRandom` 建構或 draw。既有 actor RNG ownership、
construction order、conditional draw order 與 fixed-seed replay path 保持不變。

## 15. Kevin Behavior Parity

Kevin goal-aware path 仍由同一個 stateful `KevinTacticalPolicyAdapter` 評估 source
一次；adapter 保存同 tick 的 source decision，`KevinRiskPolicyAdapter` 與 diagnostics
使用該 exact decision，避免第二次 tactical evaluation。

正常流程仍為：paused／invalid／risk defensive／non-actionable／opposite goal 的
既有分支，再進入 goal-compatible execution semantics。三種 rollback mode 均保留：

1. `Legacy`
2. `Phase2B compatibility`
3. `Phase2B.2 goal-aware`

本次沒有改寫 Kevin 的 cadence threshold、Goal progress、risk hysteresis 或 V1 freeze
行為。

## 16. Black Shark Behavior Parity

Black Shark 保留獨立 `InstitutionalDecision` source、tactical adapter、institutional
execution context、risk policy 與 runtime callback。tactical mapping 不再經過假的
Retail `BotDecision`；settlement 仍由既有 OrderBook／account pipeline 完成。

既有 Black Shark parity、determinism、rollback、4×1500、5000 soak 與 stability
regression 均通過；本階段沒有改變其 V1 accepted 行為或啟用狀態。

## 17. Common Contract Compliance

| Contract | Result |
|---|---|
| common tactical boundary 使用 `TacticalAssessment`／`TacticalAction` | PASS |
| common context 不含 Retail／Institutional family state | PASS |
| Retail extension typed、Institutional route isolated | PASS |
| `ExecutionContext` 留在 Retail boundary | PASS |
| `ExecutionProposal` 不依賴 BotDecision type | PASS |
| settlement helper 不擁有 market／account truth | PASS |
| generic cadence／observer 未被誤泛化 | PASS |

## 18. Behavior Difference Audit

- Intended difference：**NONE**。
- Observed difference：**NONE**；沒有重寫 golden baseline、沒有切換 default、沒有
  修改 actor decision vocabulary。
- 除了必要的結構清理外，唯一額外的 source-level clarity change 是 Black Shark
  tactical adapter 的 redundant confidence expression cleanup，輸出語意不變。

## 19. Hard Invariants

以下 invariant regression 保持通過：

- `OrderBook` 仍是唯一 matching engine。
- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- 價格只由實際成交改變。
- `actor.kevin` 與 `actor.black_shark_capital` stable identity 不變。
- 沒有新增 Trader、Account、Portfolio、transaction truth 或 attribution truth。
- Goal progress 仍只讀 settled holdings。
- partial fill、資源凍結、cancel、reject、slippage 與既有 core semantics 共用。
- 沒有新增 architecture／diagnostics Random draw。

## 20. Lao Wang Readiness

**READY（architecture readiness only）**。目前已具備第三名 Retail actor 所需的最小
seam：generic tactical action、Retail-only extension、common observation isolation、
Retail execution boundary 與 actor-scoped settlement wiring；Kevin／Black Shark
regression 也提供了 cross-family evidence。

這不代表 Lao Wang 已實作或已接入。下一 actor 仍必須另立 Phase specification、
policy／Goal contract、fixed-seed evidence、rollback 與 information-boundary tests。

## 21. Phase2C Boundary

**Phase2C：NOT_STARTED**。本階段沒有 Belief、Memory、Relationship、Career persistence、
attention system 或相關 UI／projection 實作。

## 22. Maven Test Result

執行：

```text
mvn -q test
```

結果：**PASS** — `Tests run: 378, Failures: 0, Errors: 0, Skipped: 2`。

此結果包含既有 Kevin／Black Shark 長跑與 parity regression；沒有因本階段另行啟動
新的 Phase2B.3 formal activation campaign。

## 23. Compile Result

執行：

```text
mvn -q -DskipTests compile
```

結果：**PASS**。

## 24. Git Diff Check

執行：

```text
git diff --check
```

結果：**PASS**。既有工作樹含跨前期 phase 的 dirty files，沒有使用 destructive
操作清理；本報告的 phase-only file grouping 以本階段實際修改內容為準。

## 25. Remaining Risks

- `RiskAssessment` 仍帶有 Kevin lifecycle-shaped compatibility fields；下一次若要
  支援更多 family，需另立 typed family risk boundary，不能以 fake defaults 擴充。
- `NamedAgentRuntime` 保留部分歷史 overload／family support composition，這是相容
  seam，不等同於 universal runtime contract 已完成。
- `ExecutionContext` 仍以既有名稱承載 Retail-shaped data；若未來要更名，需獨立
  migration／compatibility phase。
- Lao Wang 尚未實作，因此第三名 Retail actor 的實際 parity 仍是後續驗證風險。

## 26. Recommended Next and Git Diff Summary

建議下一步為建立 `Phase2B.4F` 的 Lao Wang readiness／implementation specification，
或先處理 `RiskAssessment` 的 typed family hardening；在新的 sign-off 前不要變更
startup default，也不要啟動 Phase2C。

本階段新增／修改的主要 production classes：

- `TacticalAction`、`TacticalAssessment`、`ExecutionProposal`。
- `LegacyBotDecisionTacticalAdapter`、`LegacyRetailExecutionStrategy`、
  `GoalAwareRetailExecutionStrategy`。
- `AgentRuntimeContext`、`RetailRuntimeExtension`、`RetailRuntimeSupport`、
  `RetailTacticalPolicy`、`NamedAgentSettlementObserver`。
- `NamedAgentRuntime`、`KevinTacticalPolicyAdapter`、`KevinRiskPolicyAdapter`、
  `KevinGoalCoordinator`、`KevinRuntimeSupport`。
- `KevinActionabilityTrace`、`KevinGoalDiagnostics`、`KevinReentryAttributionTrace`、
  `BlackSharkTacticalPolicyAdapter`、`BlackSharkRuntime`、`StockMarketModel`。

相應的 context／adapter／strategy／routing contract tests 已更新；前期 phase 的
其他 dirty files 均保留。由於工作樹不是本階段開始時的 clean baseline，未把整個
`git diff --stat` 誤報為 Phase2B.4E 專屬數字；可核對的最終 evidence 是上述 phase file
grouping、完整測試結果與 `git diff --check: PASS`。
