# Phase 2B.3.1 — Kevin Tactical Actionability & Re-entry Analysis

## 1. Executive Result

本階段完成 Kevin 在 `PHASE2B2_GOAL_AWARE` 下的 production-path audit、HOLD reason taxonomy、actionability funnel、WAIT re-entry、HOLD streak、stalled Goal decomposition、PASSIVE funnel、determinism 與 hard-invariant 驗證。

| 項目 | 結果 |
|---|---|
| Phase2B.3.1 behavioral diagnosis / observability | **PASS** |
| Primary HOLD cause（4×1500） | `COOLDOWN`，1,935 / 2,937 HOLD = **65.8836%** |
| Primary HOLD cause（987654 / 5000） | `COOLDOWN`，2,306 / 2,978 HOLD = **77.4345%** |
| Primary HOLD owner layer | `SOURCE_STRATEGY` |
| WAIT → next HOLD（4×1500） | 344 / 345 = **99.7101%** |
| WAIT → next HOLD（5000） | 203 / 203 = **100.0000%** |
| WAIT → normal ALLOWED re-entry within 20 cycles（4×1500） | 160 / 345 = **46.3768%** |
| WAIT → normal ALLOWED re-entry within 20 cycles（5000） | 85 / 203 = **41.8719%** |
| Goal-aware actionability loss | **NO**；observed adapter hold = 0，directional source signal 未被新 path 壓成 HOLD |
| Determinism | **PASS** |
| Account / OrderBook invariants | **PASS** |
| Default mode | `LEGACY` |
| Phase2C | **NOT STARTED** |

核心診斷是：

1. `HOLD` 的主要來源在 legacy source strategy，而不是 TacticalAdapter 或 Goal-aware strategy。5000 tick 的 HOLD 中，`COOLDOWN` 佔 77.4345%，`EVENT_SUPPRESSED` 佔 14.5393%；兩者都在 source strategy 產生。
2. `WAIT` 本身是短 episode，沒有形成 multi-tick WAIT deadlock；但下一個 cycle 幾乎都被 source strategy 的 `COOLDOWN` 重新收斂成 HOLD。這使「立即再進場」為零，但不代表所有 episode 永遠無法 re-enter。
3. 新 Goal-aware path 沒有觀察到 `BUY/SELL → HOLD` 的 actionability loss。4×1500 中 1,171 個 directional source evaluations 全部保留 tactical actionability，且 `adapterHold=0`；5000 soak 662 個亦同樣為 0。
4. PASSIVE style 的主要流失點在 proposal disposition：5000 soak 的 205 個 PASSIVE trace 中，203 個是 WAIT，只有 2 個產生、提交並被接受的 passive intent，觀察窗口內沒有 committed fill。這不是足夠證明 threshold bug 的樣本。

本報告是診斷與下一階段規劃證據，不是 gameplay tuning、activation approval 或 Phase2C 啟動決策。

## 2. Scope / Non-goals

### 2.1 Scope

- 只分析 `actor.kevin`，即 retail investor index 3 及其唯一的 `KevinGoalCoordinator`。
- Candidate mode 為 `PHASE2B2_GOAL_AWARE`。
- 重用 Phase2B.3 seeds：`42`、`1001`、`20260911`、`987654`。
- 執行 4×1500、987654/5000 soak，以及 42/1500 deterministic replay。
- 使用同一次 production decision 的 passive actionability trace；不另外呼叫 stateful strategy 做 shadow decision。
- 分析 HOLD、WAIT、RISK_OVERRIDE、ALLOWED、OrderIntent、submission、acceptance 與 committed fill 之間的關係。

### 2.2 Non-goals

本階段沒有：

- 修改 stable recovery ticks `3`、max pause `240`、urgency `75%`、spread `0.8%`、relative volatility `2%`、confidence threshold、Goal target exposure、cooldown 或 strategy weights。
- 修改 `GoalType`、Goal lifecycle semantics、RiskRecovery policy semantics、Event system 或 OrderBook matching rules。
- 將 default 切換成 `PHASE2B2_GOAL_AWARE`。
- 啟動 Phase2B.3.2 implementation、Phase2C、其他重要 actor、Belief、Memory、Relationship、multi-stock、margin、short 或新的 Portfolio/Account。
- 把 HOLD 數量直接判定為 bug。
- 以 4×1500 或 5000 結果重新做 Phase2B.3 activation gate。

`STALL_WARNING_TICKS=300` 只存在於本次分析 harness，用於把長時間 no-progress 分類成 warning；它不是 gameplay 參數，也不會反向控制 Goal 或 strategy。

## 3. Production Tactical Pipeline Audit

Production code 是本次 runtime truth。實際呼叫鏈如下：

```text
StockMarketModel.runSimulationTick()
  ↓
StockMarketModel.executeRetailInvestorDecisions()
  ↓
Kevin eligibility / ensureGoalBeforeStrategy()
  ↓
RetailInvestorAI.prepareBotExecution(snapshot)
  ↓
KevinGoalCoordinator.prepare(...)
  ↓
PHASE2B2_GOAL_AWARE:
  GoalAwareRetailExecutionStrategy.propose(context)
  ↓
legacy BotStrategy.decide(snapshot, aggressiveOpportunity)
  ↓
RegimeAwareBotStrategy
  → AdaptiveBotStrategy
  → BotSignalEngine.update()/score()
  → BotRiskManager.plan()
  → SmartOrderPlanner.build()
  ↓
BotDecision
  ↓
LegacyBotDecisionTacticalAdapter.assess()
  ↓
TacticalAssessment
  ↓
RiskRecoveryPolicy.evaluate()
  ↓
GoalAwareRetailExecutionStrategy
  → Goal compatibility / WAIT-HOLD decision
  → SmartOrderPlanner.classifyUrgency()/classifyStyle()
  → BotDecision execution semantics
  → BotDecisionToOrderIntentAdapter.adapt()
  ↓
ExecutionProposal
  ↓
OrderIntent
  ↓
RetailInvestorAI.executePreparedIntent()
  → IntentExecutor / existing execution path
  ↓
OrderBook
  ↓
committed Transaction / AccountLedger / settled Goal progress
```

| 層 | 實際 owner / method | 本次觀察到的語意 |
|---|---|---|
| tick orchestration | `StockMarketModel.runSimulationTick()`、`executeRetailInvestorDecisions()` | 為 Kevin 建立 snapshot，維持其他 Retail 的 legacy branch；只有 Kevin candidate mode 進 Goal coordinator。 |
| Goal entry | `KevinGoalCoordinator.ensureGoalBeforeStrategy()`、`prepare()` | 先確保 Goal，再檢查 execution gate；pre-strategy HOLD 也被 trace，但不假裝成 source strategy evaluation。 |
| tactical producer | `RegimeAwareBotStrategy` → `AdaptiveBotStrategy` | 原始 strategy 產生 BUY/SELL/HOLD、quantity ratio、confidence、order type、price offset、reason 與 risk disposition。 |
| signal / regime | `BotSignalEngine` | 使用 price history、momentum、EMA、imbalance、volatility、candle features 建立 `MarketRegime` 與 arm score；其 regime enum 本次未直接投影到 actionability trace。 |
| risk / sizing | `BotRiskManager` 與 `AdaptiveBotStrategy` 內 cooldown、drawdown、event risk | 產生 source HOLD、source risk plan、quantity ratio、risk override；顯式原因可由 source reason 觀察。 |
| legacy planning | `SmartOrderPlanner.build()` | 將 risk plan 轉成 BotDecision 的 MARKET/FOK/LIMIT、offset 與 quantity。 |
| semantic adapter | `LegacyBotDecisionTacticalAdapter`、`TacticalAssessment.from()` | 不猜 source 原因，只保留 source action、bias、confidence、risk disposition、source reason 與 observed tick。 |
| Goal-aware strategy | `GoalAwareRetailExecutionStrategy.propose()` | 組合 Goal、TacticalAssessment、Risk；正式區分 HOLD、WAIT、ALLOWED、RISK_OVERRIDE。 |
| intent conversion | `BotDecisionToOrderIntentAdapter` | 只把可執行的 effective BotDecision 轉成 OrderIntent；本次未發現 directional signal 被此處錯誤轉成 HOLD。 |
| execution | `RetailInvestorAI.executePreparedIntent()`、`IntentExecutor` | 仍使用既有 Trader、Account、OrderBook；新 diagnostics 不提交、不撮合、不改帳。 |
| settlement | `OrderBook`、`Transaction`、`AccountLedger`、`KevinGoalCoordinator.onAfterSettlement()` | committed transaction 才是 fill 與 Goal progress 的依據；open order 或 intent 不會提前增加 Goal progress。 |

重要觀察：`AdaptiveBotStrategy` 本身是 stateful，包含 signal history、cooldown、risk pause、bandit state 與既有 `Random activityRandom`。本階段只新增 passive diagnostics；沒有新增 Random、沒有把 diagnostics 變成第二套 decision engine，也沒有在同一 tick 再跑一次 source strategy。

## 4. BotDecision Semantic Audit

`BotDecision` 的實際欄位為：

```text
action              BUY / SELL / HOLD
orderType           MARKET / LIMIT / FOK
quantityRatio       0..0.25
priceOffsetTicks    -5..5
confidence          0..1
reason              bounded source text
riskDisposition     NORMAL / RISK_OVERRIDE
```

### 4.1 Action 如何產生

`RegimeAwareBotStrategy` 對 Kevin 代理到 `AdaptiveBotStrategy`。後者依 `BotSignalEngine` features、strategy arm、`BotRiskManager.RiskPlan`、event effect、drawdown、inventory、cooldown 與 aggressive opportunity 產生 BotDecision。

### 4.2 HOLD 的資訊壓縮

`BotDecision.hold(reason)` 固定建立：

```text
action = HOLD
quantityRatio = 0
confidence = 0
orderType = LIMIT（constructor default）
priceOffsetTicks = 0
riskDisposition = NORMAL
reason = source reason
```

因此 HOLD 前若 source strategy 沒有保留更早的候選方向，後續層安全可知的只有「source abstained」與 reason text；不能從 `quantityRatio=0` 反推原本是 sizing failure，也不能從 `confidence=0` 反推原始信心真的為零。

### 4.3 本次採取的 truthful boundary

- 保留 `sourceAction`、`sourceOrderType`、`sourceQuantityRatio`、`sourcePriceOffsetTicks`、`sourceConfidence`、`sourceRiskDisposition`、`sourceReason`。
- source HOLD 的 normalized zero confidence 在報告中標記為 `SOURCE_HOLD_NORMALIZED_0`，不當作可靠 confidence evidence。
- 沒有把自由文字 reason 強行拆成不存在於 production 的 `INSUFFICIENT_CASH`、`INSUFFICIENT_SHARES` 或 `NO_DIRECTIONAL_SIGNAL`。
- source directional signal 若有 quantity/confidence，維持其 tactical evidence；final risk defensive SELL 與 raw source action 分開記錄。

### 4.4 Adapter 現有資訊損失

原本 `TacticalAssessment.from()` 只會：

- BUY → `BULLISH`
- SELL → `BEARISH`
- HOLD → `NEUTRAL`
- action 非 HOLD、quantity > 0、confidence ≥ 0.20 → `actionable=true`

它不能復原已被 `BotDecision.hold()` 壓扁的原始方向；但它也沒有額外吞掉仍存在於 BotDecision 的 directional signal。本次 `adapterHold=0`、directional source → final HOLD=0，故未發現 adapter correctness bug。

## 5. TacticalAssessment Information-loss Audit

資訊轉換如下：

```text
AdaptiveBotStrategy / BotDecision
  ├─ source action
  ├─ source quantity ratio
  ├─ source confidence
  ├─ source order / offset
  ├─ source risk disposition
  └─ source reason
          ↓
LegacyBotDecisionTacticalAdapter
          ↓
TacticalAssessment
  ├─ BULLISH / BEARISH / NEUTRAL
  ├─ actionable
  ├─ confidence
  ├─ source action / risk disposition
  └─ source reason
          ↓
GoalAwareRetailExecutionStrategy
  ├─ HOLD：不可執行 tactical / invalid / no quantity
  ├─ WAIT：tactical 有意義但與 Goal 方向不相容
  ├─ ALLOWED：Goal-compatible intent
  └─ RISK_OVERRIDE：bounded defensive maintenance
```

本次觀察的資訊 loss 分成兩種：

1. **既有 source boundary loss**：`BotDecision.hold()` 將不同的 source abstention 共用 HOLD、零 quantity、零 confidence；這是 legacy source data model 的限制。新 trace 透過 source reason 保存能安全觀察到的部分，但不猜測未保存的原始 signal。
2. **Goal-aware path loss**：本次沒有觀察到。4×1500 的 1,171 個 directional source evaluations 全部 `tacticalActionable`，5000 的 662 個亦全部 actionable；`EXECUTION_NOT_FEASIBLE`／adapter hold 為 0。Goal-aware layer 對 compatible signal 產生 360／200 個 normal ALLOWED，並對 risk branch 產生 defensive intent。

這正是 Option 2 的行為證據：

```text
Goal + TacticalAssessment + Risk
  → GoalAwareRetailExecutionStrategy
  → ExecutionProposal
  → OrderIntent
```

新 normal decision path 沒有把 `GoalDirectionCompatibility` 當成唯一 engine；`GoalDirectionCompatibility` 僅保留在 `PHASE2B_COMPATIBILITY` compatibility path。

## 6. Actionability Funnel

本次 trace funnel 的欄位是 observation predicates，不把不同 disposition 的 defensive branch 假裝成一條可相乘的純數學漏斗。`sourceEvaluated` 不包含 execution gate/no-active-goal 的 pre-strategy trace；`intentProduced`、`submitted`、`accepted`、`filled` 則包含 ALLOWED 與 RISK_OVERRIDE 的實際 trace。

| Funnel stage | 4×1500 | 987654 / 5000 | 說明 |
|---|---:|---:|---|
| Decision cycles | 6,000 | 5,000 | 每個 trace sequence 一個決策觀測。 |
| Source strategy evaluated | 5,819 | 4,852 | 其餘為 pre-strategy gate / no active Goal trace。 |
| Directional source signal | 1,171 | 662 | source action BUY 或 SELL。 |
| Confidence sufficient | 1,171 | 662 | directional source confidence ≥ 0.20。 |
| Quantity positive | 1,171 | 662 | directional source quantity ratio > 0。 |
| Risk allows | 4,976 | 4,153 | trace 中 risk active/defensiveRequired 均為 false。 |
| Execution conditions allow | 376 | 216 | tactical actionable、非 active risk 且 intent count > 0 的 observation predicate。 |
| Tactical actionable | 1,171 | 662 | adapter 後仍可執行的 directional tactical assessment。 |
| Goal-compatible | 360 | 200 | final disposition 為 ALLOWED。 |
| ALLOWED | 360 | 200 | normal Goal-compatible proposal。 |
| WAIT | 345 | 203 | tactical 有意義但方向不適合當前 Goal。 |
| HOLD | 2,937 | 2,978 | 按 `KevinHoldReason` 拆解，非單一 aggregate。 |
| RISK_OVERRIDE | 2,358 | 1,619 | risk path，另行維持 risk semantics。 |
| OrderIntent produced | 1,124 | 896 | normal ALLOWED + defensive risk intents。 |
| Execution attempted / submitted | 1,124 / 1,124 | 896 / 896 | attempt 與 accepted submission 分開記錄；本次均有 attempt。 |
| Accepted | 1,092 | 880 | OrderBook submission / existing execution result accepted。 |
| Trace with committed fill | 454 | 350 | 一個 trace 是否有 committed volume，不是 fill volume 總量。 |
| Adapter `EXECUTION_NOT_FEASIBLE` | 0 | 0 | 沒有 observed adapter-level actionability loss。 |

主要結論：actionability 最大的消失點不是 adapter，也不是 Goal-compatible check 把 directional signal 轉成 HOLD；而是 source strategy 根本輸出 source HOLD，或在 source risk/cooldown/event 狀態下不輸出可執行 directional decision。

## 7. HOLD Reason Taxonomy

本次新增 `KevinHoldReason` 作為 diagnostics-oriented、immutable、bounded trace classification。它不進正式 UI、不成為 Account truth、不成為 Goal truth，也不反向控制 strategy。

| Reason | Produced by | Observed at | Meaning | Layer |
|---|---|---|---|---|
| `SOURCE_HOLD` | legacy BotStrategy / source reason | BotDecision → TacticalAssessment | source 明確回傳 HOLD，但 reason 不足以安全歸入更窄類別。 | `SOURCE_STRATEGY` |
| `LOW_CONFIDENCE` | source risk/signal path | source reason 或 directional confidence | 觀察到明確「訊號未達門檻」，或 directional confidence < 0.20；不把 normalized source HOLD confidence 當成真實信心。 | `SOURCE_STRATEGY` |
| `COOLDOWN` | `AdaptiveBotStrategy` | source reason | source strategy 正在 cooldown，刻意不產生新 trade。 | `SOURCE_STRATEGY` |
| `OPEN_ORDER_GUARD` | source execution/risk guard | source reason 或 pre-source execution gate | 已有足夠未成交委託，或 coordinator execution gate 關閉；若是 source reason，layer 可追溯到 risk/source；若是 pre-source gate，屬 execution boundary。 | `RISK` / `EXECUTION`（依 source 是否被呼叫） |
| `MARKET_CONDITION_SUPPRESSED` | source risk / market condition guard | source reason | 明確指出 liquidity 不足或 spread 不適合。 | `SOURCE_STRATEGY` |
| `EVENT_SUPPRESSED` | `AdaptiveBotStrategy.applyEventRisk()` | source reason | event effect 明確暫緩新交易或抑制利空方向加碼。 | `SOURCE_STRATEGY` |
| `NO_ACTIVE_GOAL` | `KevinGoalCoordinator` | pre-strategy gate | 沒有 active Goal；不代表 source strategy evaluated 後 abstained。 | `GOAL_STRATEGY` |
| `INVALID_MARKET_STATE` | risk/strategy boundary | source or Goal-aware pre-execution | market price/equity 無效，不能安全執行。 | `RISK` |
| `ZERO_QUANTITY` | source sizing boundary | source decision | 僅在仍保留 directional source action 但 quantity 明確為零時可分類；本次正式 runs 未觀察到這個 final HOLD case。 | `EXECUTION` |
| `EXECUTION_NOT_FEASIBLE` | intent adapter / resource validation | source directional → no intent | tactical 有方向但既有資源限制讓 intent 不可建立；本次為 0。 | `EXECUTION` |
| `RISK_SUPPRESSED` | risk path | final disposition | 第一版不把 risk suppression 塞回 HOLD；正常 risk path 用 `RISK_OVERRIDE` 與 risk trace 表達。 | `RISK` |
| `WAIT_GOAL_DIRECTION` | Goal-aware strategy | final WAIT | 不屬於 HOLD reason；Goal 有效且 tactical 有意義，但方向不適合。 | `GOAL_STRATEGY` |
| `UNKNOWN_LEGACY_HOLD` | classifier fallback | source reason | 未來新增自由文字 reason 而無法安全歸類時，保留 unknown 比猜測更正確。 | `SOURCE_STRATEGY` |

未建立 `INSUFFICIENT_CASH`、`INSUFFICIENT_SHARES`、`NO_DIRECTIONAL_SIGNAL` 等獨立類別，因為目前 BotDecision/trace 沒有足夠、非推測性的 upstream evidence 可將它們與其他 resource/risk 原因分開。

## 8. HOLD Reason Distribution

### 8.1 HOLD-only denominator

| HOLD reason | 4×1500 count | 4×1500 / HOLD | 5000 count | 5000 / HOLD |
|---|---:|---:|---:|---:|
| `COOLDOWN` | 1,935 | 65.8836% | 2,306 | 77.4345% |
| `EVENT_SUPPRESSED` | 565 | 19.2377% | 433 | 14.5393% |
| `OPEN_ORDER_GUARD` | 179 | 6.0946% | 148 | 4.9698% |
| `LOW_CONFIDENCE` | 216 | 7.3544% | 63 | 2.1155% |
| `SOURCE_HOLD` | 32 | 1.0895% | 16 | 0.5373% |
| `MARKET_CONDITION_SUPPRESSED` | 8 | 0.2724% | 12 | 0.4030% |
| `NO_ACTIVE_GOAL` | 2 | 0.0681% | 0 | 0.0000% |
| **HOLD total** | **2,937** | **100.0000%** | **2,978** | **100.0000%** |

### 8.2 All-decision denominator

- 4×1500：primary `COOLDOWN` 為 1,935 / 6,000 = 32.2500% all decision cycles；HOLD total 為 48.9500%。
- 5000：primary `COOLDOWN` 為 2,306 / 5,000 = 46.1200% all decision cycles；HOLD total 為 59.5600%。

因此「2978 HOLD」不是單一 `NO_ACTIONABLE_TACTICAL` 行為：其中大多數可由 source 的 cooldown/event/open-order/low-confidence evidence 解釋，且沒有把 risk override 混進 normal HOLD。

## 9. HOLD × Goal Type

### 9.1 4×1500

| Goal type | COOLDOWN | EVENT_SUPPRESSED | LOW_CONFIDENCE | MARKET | NO_ACTIVE | OPEN_ORDER | SOURCE_HOLD | Total |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `BUILD_POSITION` | 1,375 | 565 | 188 | 1 | 1 | 174 | 8 | 2,312 |
| `REDUCE_POSITION` | 560 | 0 | 28 | 7 | 1 | 5 | 24 | 625 |
| **Total** | **1,935** | **565** | **216** | **8** | **2** | **179** | **32** | **2,937** |

### 9.2 987654 / 5000

| Goal type | COOLDOWN | EVENT_SUPPRESSED | LOW_CONFIDENCE | MARKET | OPEN_ORDER | SOURCE_HOLD | Total |
|---|---:|---:|---:|---:|---:|---:|---:|
| `BUILD_POSITION` | 1,846 | 433 | 49 | 4 | 144 | 3 | 2,479 |
| `REDUCE_POSITION` | 460 | 0 | 14 | 8 | 4 | 13 | 499 |
| **Total** | **2,306** | **433** | **63** | **12** | **148** | **16** | **2,978** |

`BUILD_POSITION` 的 HOLD 主要由 cooldown 與 event suppression 組成；`REDUCE_POSITION` 也以 cooldown 為主，但 market-condition 與 source hold 相對占比更高。這是 source behavior distribution，尚不能直接推論 Goal policy 需要調參。

## 10. HOLD Streak Analysis

HOLD streak 以 consecutive actionability trace sequence 計算；若中間出現 WAIT、ALLOWED、RISK 或 sequence gap，則切開 episode。

| Scope | HOLD episodes | Average | p50 | p95 | Max |
|---|---:|---:|---:|---:|---:|
| 4×1500 | 834 | 3.521583 | 2 | 15 | 316 |
| 987654 / 5000 | 547 | 5.444241 | 2 | 17 | 146 |

解讀：

- typical HOLD episode 很短，p50 都是 2。
- tail 仍存在長 streak；4×1500 的 max 316 出現在 seed 1001，5000 soak 的 max 是 146。
- 長 HOLD 比 WAIT 更值得進下一階段做 source cooldown / event / open-order policy review；但這仍是 behavior recommendation，不是本階段調參授權。

## 11. WAIT → Next-cycle Analysis

WAIT 定義為：同一 active Goal 仍有效、TacticalAssessment actionable，但 tactical bias 與 Goal type 不相容；它不是 source HOLD，也不是 risk pause。

| Scope | WAIT cycles | WAIT episodes | Next HOLD | Next ALLOWED | Next RISK_OVERRIDE | Next HOLD rate |
|---|---:|---:|---:|---:|---:|---:|
| 4×1500 | 345 | 345 | 344 | 0 | 1 | 99.7101% |
| 987654 / 5000 | 203 | 203 | 203 | 0 | 0 | 100.0000% |

WAIT episode p50/p95/max 均為 1；因此 WAIT 沒有形成自己的 multi-tick deadlock。但 WAIT 下一個 cycle 幾乎全落入 HOLD，且下一 HOLD reason 的 trace 顯示：

| Scope | WAIT → HOLD reason |
|---|---|
| 4×1500 | `COOLDOWN=344` |
| 987654 / 5000 | `COOLDOWN=203` |

這回答了「WAIT 後為什麼幾乎全部 HOLD」：不是 Goal-aware path 將 WAIT 字面改成 HOLD，而是下一 cycle 重新呼叫 source strategy 後，source strategy 以 explicit `COOLDOWN` reason abstain。正式 trace 也保留了 WAIT 的 tactical bias、source action、confidence、quantity、market/account/Goal progress 與下一 cycle state，並未用第二次 shadow strategy call 補資料。

## 12. WAIT Re-entry Horizon

Re-entry 定義為：同一 Goal 尚未 terminal、direction 沒改變，之後出現 active Goal-compatible `ALLOWED` normal execution；`RISK_OVERRIDE` 不算 normal re-entry。

| Horizon | 4×1500 count | 4×1500 % of 345 episodes | 5000 count | 5000 % of 203 episodes |
|---:|---:|---:|---:|---:|
| within 1 cycle | 0 | 0.0000% | 0 | 0.0000% |
| within 3 cycles | 36 | 10.4348% | 16 | 7.8818% |
| within 5 cycles | 42 | 12.1739% | 19 | 9.3596% |
| within 10 cycles | 102 | 29.5652% | 55 | 27.0936% |
| within 20 cycles | 160 | 46.3768% | 85 | 41.8719% |
| no normal re-entry within 20 | 185 | 53.6232% | 118 | 58.1281% |

`noReentryWithin20` 是 horizon metric，不等於 20-cycle 後永遠失敗。episode outcome 另行處理 completed、aborted、risk 與 later re-entry，避免把 terminal Goal 誤算成 actionability failure。

## 13. Re-entry Latency

只對最終觀察到 `ALLOWED_REENTRY` 的 episode 計算 latency；episode 的 `WAIT` 本身不重複計入。

| Scope | Successful re-entry samples | Average latency | p50 | p95 | Max |
|---|---:|---:|---:|---:|---:|
| 4×1500 | 195 | 12.251282 | 10 | 30 | 39 |
| 987654 / 5000 | 112 | 13.589286 | 12 | 33 | 39 |

這表示 WAIT 後確實有 later re-entry，但通常不是下一個 cycle；5000 soak 中只有 41.8719% 在 20 cycles 內 re-enter，成功樣本的 p95 latency 為 33。此健康度不足以支持直接 activation，但沒有觀察到無限等待或持續不變的 WAIT deadlock。

## 14. WAIT Outcome Classification

| Outcome | 4×1500 | 5000 | 語意 |
|---|---:|---:|---|
| `ALLOWED_REENTRY` | 195 | 112 | 同一 Goal 後續正常 compatible ALLOWED。 |
| `GOAL_COMPLETED` | 95 | 90 | episode 後 Goal 在 settled progress 邊界完成，不算 re-entry failure。 |
| `GOAL_ABORTED` | 22 | 1 | episode 後 Goal terminal aborted，不算 re-entry failure。 |
| `RISK` | 33 | 0 | first subsequent risk interruption；不算 normal re-entry。 |
| **Episodes** | **345** | **203** | 每個 run 的 WAIT episode 均只以同一 Goal boundary 計算。 |

本次正式 run 沒有需要列出的 `GOAL_CHANGED` 或 `RUN_ENDED` outcome；若未來 lifecycle 出現，trace analyzer 會保留獨立分類，不會把它們併進 normal re-entry failure。

## 15. Source BUY / SELL / HOLD Distribution

### 15.1 Source action distribution

| Source action | 4×1500 | 5000 |
|---|---:|---:|
| `BUY` | 717 | 382 |
| `SELL` | 454 | 280 |
| `HOLD` | 4,829 | 4,338 |
| **Total decision traces** | **6,000** | **5,000** |

source HOLD 包含 pre-strategy gate 的 HOLD action；若只看 source-evaluated trace，confidence bucket 另以 `SOURCE_HOLD_NORMALIZED_0` 標示，避免把 pre-source 與 source HOLD 混作 upstream strategy evidence。

### 15.2 Source action × final disposition

| Scope | BUY → ALLOWED | BUY → WAIT | BUY → HOLD | BUY → RISK | SELL → ALLOWED | SELL → WAIT | SELL → HOLD | SELL → RISK | HOLD → HOLD | HOLD → RISK |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 4×1500 | 303 | 206 | 0 | 208 | 57 | 139 | 0 | 258 | 2,937 | 1,892 |
| 5000 | 168 | 134 | 0 | 80 | 32 | 69 | 0 | 179 | 2,978 | 1,360 |

重點不是 source HOLD 數量本身，而是 directional source → final HOLD 在正式兩個 scope 都是 0。這是「Goal-aware actionability loss = NO」的主要證據之一。source HOLD → RISK 代表 risk recovery 可在 source abstain 時仍產生 defensive maintenance；它不會被誤算成 normal tactical ALLOWED。

## 16. Confidence Analysis

production confidence scale 是 `0..1`，本次沿用 `TacticalAssessment.MIN_ACTIONABLE_CONFIDENCE=0.20`。只有 directional source confidence 被用於 mean/p50/p95；source HOLD 的 0 是 constructor normalization，不作為真實信心分布。

### 16.1 Directional confidence summary

| Scope / segment | n | Mean | p50 | p95 |
|---|---:|---:|---:|---:|
| 4×1500 directional all | 1,171 | 0.680110 | 0.739768 | 1.000000 |
| 4×1500 ALLOWED | 360 | 0.635978 | 0.620000 | 1.000000 |
| 4×1500 WAIT | 345 | 0.723993 | 0.800000 | 1.000000 |
| 4×1500 RISK_OVERRIDE | 466 | 0.681714 | 0.650000 | 1.000000 |
| 5000 directional all | 662 | 0.748316 | 0.800000 | 1.000000 |
| 5000 ALLOWED | 200 | 0.742696 | 0.800000 | 1.000000 |
| 5000 WAIT | 203 | 0.743685 | 0.800000 | 1.000000 |
| 5000 RISK_OVERRIDE | 259 | 0.756286 | 0.800000 | 1.000000 |

### 16.2 Confidence buckets

| Bucket | 4×1500 source-evaluated | 5000 source-evaluated |
|---|---:|---:|
| `0.00-0.19` | 0 | 0 |
| `0.20-0.49` | 355 | 135 |
| `0.50-0.84` | 441 | 257 |
| `0.85-1.00` | 375 | 270 |
| `SOURCE_HOLD_NORMALIZED_0` | 4,648 | 4,190 |

觀察：正式 source directional sample 全部高於 0.20，因此本次 HOLD 主因不是可觀察 directional low-confidence；`LOW_CONFIDENCE` HOLD 主要來自 source reason 明確指出「訊號未達門檻」，或 future source boundary 的可分類 reason。不能以 normalized source HOLD 的 0 confidence 反推所有 HOLD 都是 low confidence。

## 17. Quantity / Sizing Analysis

### 17.1 Source quantity

4×1500 的 1,171 個 directional source decision 與 5000 的 662 個 directional source decision，其 `sourceQuantityRatio` 均大於 0。故在目前可觀察資料中，沒有「directional source 已存在但 source quantity=0」造成大量 final HOLD 的證據。

### 17.2 Source quantity × intent quantity

| Bucket | 4×1500 | 5000 |
|---|---:|---:|
| `SOURCE_NONZERO : INTENT_NONZERO` | 541 | 311 |
| `SOURCE_NONZERO : INTENT_ZERO` | 630 | 351 |
| `SOURCE_ZERO : INTENT_NONZERO` | 583 | 585 |
| `SOURCE_ZERO : INTENT_ZERO` | 4,065 | 3,605 |

這個 cross-tab 包含 WAIT/HOLD/pre-source/risk traces，因此不能把 `SOURCE_NONZERO:INTENT_ZERO` 直接叫成 adapter rejection；它包含 intentional WAIT、risk proposal without executable defensive quantity、terminal/pre-source trace 等合法狀態。正式 `EXECUTION_NOT_FEASIBLE` classification 為 0，故目前沒有 adapter sizing correctness failure。

## 18. Open-order Interaction

trace 記錄 decision 時的 Kevin `openOrderCount`，並另外追蹤 submitted limit order 是否仍存在、是否 cancelled、是否 committed fill。

### 18.1 Open-order count × disposition

| Scope / open orders | ALLOWED | WAIT | HOLD | RISK_OVERRIDE |
|---|---:|---:|---:|---:|
| 4×1500 / 0 | 164 | 274 | 1,671 | 1,441 |
| 4×1500 / 1–2 | 196 | 71 | 1,087 | 917 |
| 4×1500 / 3+ | 0 | 0 | 179 | 0 |
| 5000 / 0 | 95 | 148 | 1,594 | 934 |
| 5000 / 1–2 | 105 | 55 | 1,236 | 685 |
| 5000 / 3+ | 0 | 0 | 148 | 0 |

`OPEN_ORDER_GUARD` HOLD 只佔 formal HOLD 的 6.0946% 或 soak HOLD 的 4.9698%；但 open orders 會與 HOLD 共存，代表既有委託 discipline 可能是 inactivity 的一部分，不能只看沒有新 intent 就斷定 strategy 沒有 signal。trace 將 open order state 與 source reason 分開，沒有把所有 open-order coexistence 都誤分類成 causal guard。

## 19. Risk Interaction

正常 HOLD 與 risk path 正式分離：

- normal `HOLD` 使用 `KevinHoldReason`。
- `WAIT` 保留 tactical assessment 有意義但 Goal direction 不適合的語意。
- `RISK_OVERRIDE` 由 `RiskRecoveryPolicy` / defensive proposal 表達。
- Goal paused 期間保留 PAUSED；bounded defensive maintenance 可經既有 intent adapter 與 OrderBook 執行。
- risk resolved 後，只有符合 exposure、open-order、hysteresis/stable ticks 的 recovery predicate 才能 resume 原 Goal。

### 19.1 Risk state distribution

| Risk state | 4×1500 | 5000 |
|---|---:|---:|
| `NORMAL` | 4,101 | 3,008 |
| `DEFENSIVE` | 773 | 622 |
| `RECOVERING` | 157 | 119 |
| `RESOLVED` | 807 | 1,040 |
| `FALLBACK` | 162 | 211 |

| Risk cause | 4×1500 | 5000 |
|---|---:|---:|
| `NONE` | 3,373 | 2,584 |
| `OPEN_ORDER_OBSTRUCTION` | 1,784 | 1,717 |
| `STOP_DISTANCE` | 672 | 597 |
| `LEGACY_RISK_OVERRIDE` | 171 | 102 |

### 19.2 Canonical pause interval trace

既有 `KevinGoalDiagnostics.pauseIntervals()` 與 `KevinRiskTrace` 仍是 canonical pause interval evidence；本階段的 `KevinActionabilityTrace` 以同一 tick/Goal identity join source tactical、final disposition、risk state 與 execution outcome，不另造第二套 pause truth。

Phase2B.3 已建立的 canonical pause cross-check 仍適用：

- `RiskRecoveryPolicy.requiredStableTicks = 3`。
- `maxPauseTicks = 240` 是 policy age gate；max-pause fallback 不 resume 原 Goal、不改 BUILD→REDUCE、不新增 EXIT/FORCED_EXIT/PANIC_SELL GoalType。
- 5000 goal-aware soak 的 max observed pause 為 375 ticks；fallback 2 次中的 2 次均有 bounded defensive maintenance；run end 沒有 open pause。
- 以上是既有 Phase2B.3 risk validation 的 canonical pause evidence；Phase2B.3.1 沒有重新修改或重新批准 activation。

## 20. PASSIVE Execution Funnel

`ExecutionStyle.PASSIVE` 的 semantics 不是 display-only：`GoalAwareRetailExecutionStrategy.applyExecutionSemantics()` 會把 BUY 的 limit offset 壓到至少 -1 tick、SELL 推到至少 +1 tick，並維持 `LIMIT`；之後仍經 `BotDecisionToOrderIntentAdapter`、`RetailInvestorAI.executePreparedIntent()` 與 OrderBook。

| Scope | PASSIVE selected | WAIT | HOLD | ALLOWED | Intent | Submitted | Accepted | Committed filled trace |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 4×1500 | 347 | 345 | 0 | 2 | 2 | 2 | 2 | 0 |
| 987654 / 5000 | 205 | 203 | 0 | 2 | 2 | 2 | 2 | 0 |

PASSIVE 主要死在 `selected → WAIT`，而不是 intent conversion 或 submission：5000 的 205 個 PASSIVE trace 中 203 個是 WAIT；只有 2 個到達 ALLOWED/intent/submission/accepted，且觀察窗口中沒有 committed fill。這個結果不能單獨證明 spread/volatility threshold 錯誤，也不能把「沒有 fill」與「沒有 intent」混為一談。

## 21. Urgency × Disposition

### 21.1 4×1500

| Urgency × disposition | Count |
|---|---:|
| `DEFERRED:HOLD` | 2,937 |
| `DEFERRED:WAIT` | 345 |
| `NORMAL:ALLOWED` | 96 |
| `NORMAL:RISK_OVERRIDE` | 1,594 |
| `URGENT:ALLOWED` | 264 |
| `EMERGENCY:RISK_OVERRIDE` | 764 |

### 21.2 987654 / 5000

| Urgency × disposition | Count |
|---|---:|
| `DEFERRED:HOLD` | 2,978 |
| `DEFERRED:WAIT` | 203 |
| `NORMAL:ALLOWED` | 32 |
| `NORMAL:RISK_OVERRIDE` | 923 |
| `URGENT:ALLOWED` | 168 |
| `EMERGENCY:RISK_OVERRIDE` | 696 |

`DEFERRED` 同時出現在 HOLD 與 WAIT，但 canonical semantic field 仍是 `ExecutionProposal.disposition`；urgency 不能取代 disposition。這是值得在後續 architecture review 注意的 overlap，但不是本階段刪 enum 或改語意的理由。

Urgency/style 的實際 execution responsibility 如下：

- `SmartOrderPlanner.classifyUrgency()` 以 aggressive opportunity、supporting flow、confidence 與 Goal remaining gap 判斷 `NORMAL`/`URGENT`；`HOLD` 或低於 tactical confidence gate 時為 `DEFERRED`。
- `SmartOrderPlanner.classifyStyle()` 以既有 spread/relative volatility 語意選 `PASSIVE`；MARKET decision 或 urgent 且 liquidity 足夠時選 `AGGRESSIVE`；其餘為 `NORMAL`。
- `PASSIVE` 實際改變 limit offset；`AGGRESSIVE` 在 liquidity 足夠時實際改成 MARKET；`DEFENSIVE` 由 risk recovery 產生防守語意，通常優先 liquidation liquidity。
- `ExecutionUrgency` 因而影響 style selection 與 effective BotDecision，不是只供 diagnostics 顯示；但 WAIT/HOLD 的 `DEFERRED` 仍不會產生 intent。

## 22. Market-state Correlation

本次使用 production style gates 作為 spread/volatility bucket 參考：spread `>0.008` 標為 WIDE、relative volatility `>0.02` 標為 HIGH；`<100` 的 liquidity bucket 是報告用描述性分組，不是新的 gameplay gate。event state 直接取 production `MarketEventDefinition.Effect.active()`。

### 22.1 4×1500 bucket distribution

```text
NARROW:LOW:AVAILABLE:EVENT_ACTIVE = 1721
NARROW:LOW:AVAILABLE:NO_EVENT    = 493
NO_BOOK:HIGH:AVAILABLE:EVENT_ACTIVE = 7
NO_BOOK:LOW:AVAILABLE:EVENT_ACTIVE  = 3280
NO_BOOK:LOW:AVAILABLE:NO_EVENT      = 228
NO_BOOK:LOW:EMPTY:EVENT_ACTIVE      = 13
NO_BOOK:LOW:EMPTY:NO_EVENT           = 1
WIDE:HIGH:AVAILABLE:EVENT_ACTIVE    = 1
WIDE:LOW:AVAILABLE:EVENT_ACTIVE     = 205
WIDE:LOW:AVAILABLE:NO_EVENT          = 51
```

### 22.2 987654 / 5000 bucket distribution

```text
NARROW:LOW:AVAILABLE:EVENT_ACTIVE = 1506
NARROW:LOW:AVAILABLE:NO_EVENT    = 275
NO_BOOK:HIGH:AVAILABLE:EVENT_ACTIVE = 7
NO_BOOK:LOW:AVAILABLE:EVENT_ACTIVE  = 2896
NO_BOOK:LOW:AVAILABLE:NO_EVENT      = 169
NO_BOOK:LOW:EMPTY:EVENT_ACTIVE       = 2
WIDE:HIGH:AVAILABLE:EVENT_ACTIVE     = 1
WIDE:LOW:AVAILABLE:EVENT_ACTIVE     = 100
WIDE:LOW:AVAILABLE:NO_EVENT          = 44
```

event suppression 的 HOLD count 為 formal 565、soak 433，且全部集中在 `BUILD_POSITION` 的 source event suppression；這與 source `applyEventRisk()` 的 reason semantics 一致。由於 `MarketRegime` enum 尚未進入 actionability trace，本次不對 TREND/RANGE/ILLIQUID/HIGH_VOLATILITY 做猜測性歸因；若後續需要，應另以 passive snapshot field 擴充，而不是讓 diagnostics 讀取 strategy 私有狀態或重新跑 strategy。

## 23. Goal Progress × Disposition

Goal progress 只取 settled holdings；open order、未成交 intent、defensive proposal 都不會提前增加 progress。

### 23.1 4×1500

| Remaining shares bucket | ALLOWED | WAIT | HOLD | RISK_OVERRIDE |
|---|---:|---:|---:|---:|
| `0` | 0 | 0 | 2 | 0 |
| `1–100` | 9 | 44 | 138 | 71 |
| `101–500` | 32 | 49 | 263 | 185 |
| `501+` | 319 | 252 | 2,534 | 2,102 |

### 23.2 987654 / 5000

| Remaining shares bucket | ALLOWED | WAIT | HOLD | RISK_OVERRIDE |
|---|---:|---:|---:|---:|
| `0` | 0 | 0 | 0 | 0 |
| `1–100` | 27 | 42 | 677 | 238 |
| `101–500` | 8 | 15 | 50 | 9 |
| `501+` | 165 | 146 | 2,251 | 1,372 |

大多數觀測仍處於 `501+` remaining，故高 HOLD 不能解讀成「Goal 快完成時 sizing gate 阻擋」。目前資料也不能證明 `75% remaining-gap urgency` 是 HOLD root cause；它只影響 SmartOrderPlanner 的 urgency classification，沒有在本階段改動。

## 24. Stalled Goal Decomposition

分析器把 active Goal 的 no-progress 連續 trace 超過 300 cycles 視為 stalled/dead warning，再拆成 HOLD、WAIT、RISK、ALLOWED、ALLOWED-but-no-fill、accepted orders、committed fill traces 與 settled progress。

| Scope | Goal | Type | Max no-progress | HOLD | WAIT | RISK / PAUSED | ALLOWED | ALLOWED no-fill | Accepted orders | Filled traces | Settled progress |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 4×1500 | `actor.kevin.goal.5` | BUILD_POSITION | 441 | 432 | 11 | 82 | 45 | 38 | 89 | 39 | 1,221 |
| 5000 | `actor.kevin.goal.23` | BUILD_POSITION | 369 | 550 | 15 | 247 | 18 | 13 | 97 | 30 | 0 |

兩個 scope 各有 1 個 warning，root cause ranking 都是 `HOLD`：

- formal row：HOLD 432 大於 RISK 82、ALLOWED 45、WAIT 11、ALLOWED no-fill 38；同時已有 89 accepted orders、39 filled traces、settled progress 1,221，所以不是純 no-fill。
- soak row：HOLD 550 大於 RISK 247、ALLOWED 18、WAIT 15、ALLOWED no-fill 13；settled progress 0，顯示這個 long-running BUILD Goal 的主要問題是 source inactivity/stall，而不是 passive order fill loss。

`RISK / PAUSED` 是 diagnostics decomposition 的 aggregate view；正式 risk state 仍由 `RiskRecoveryPolicy`/`KevinRiskTrace` 保留，沒有把 risk 塞回 normal HOLD。

## 25. 4×1500 Results

所有 run 都使用 `PHASE2B2_GOAL_AWARE`，default mode check 仍是 `LEGACY`。`orders` 是 actionability trace 中實際 execution attempt 數；`accepted` 是 execution result accepted 數；`fills` 是有 committed fill volume 的 trace 數。

| Seed | Cycles | ALLOWED | WAIT | HOLD | RISK | Attempts | Accepted | Filled traces | Re-entry ≤20 | HOLD max | Stalled warnings | Hard |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 42 | 1,459 | 71 | 65 | 511 | 853 | 287 | 278 | 87 | 27 / 65 | 54 | 0 | PASS |
| 1001 | 1,461 | 104 | 115 | 1,017 | 264 | 254 | 241 | 109 | 46 / 115 | 316 | 1 | PASS |
| 20260911 | 1,468 | 81 | 53 | 661 | 705 | 217 | 213 | 99 | 30 / 53 | 48 | 0 | PASS |
| 987654 | 1,431 | 104 | 112 | 748 | 536 | 366 | 360 | 159 | 57 / 112 | 95 | 0 | PASS |
| **Total trace scope** | **6,000 decision traces** | **360** | **345** | **2,937** | **2,358** | **1,124** | **1,092** | **454** | **160 / 345 episodes** | **316** | **1** | **PASS** |

4×1500 的硬性結果為 `violations=[]`；此表是 behavior diagnosis evidence，不是將 candidate 切成 default 的 activation approval。

## 26. 5000 Soak

987654 / 5000 的主要結果：

| Metric | Result |
|---|---:|
| Decision cycles / traces | 5,000 |
| Source strategy evaluated | 4,852 |
| ALLOWED / WAIT / HOLD / RISK | 200 / 203 / 2,978 / 1,619 |
| Directional / confidence sufficient / quantity positive | 662 / 662 / 662 |
| Tactical actionable / Goal-compatible | 662 / 200 |
| Attempted / accepted | 896 / 880 |
| Filled traces | 350 |
| Primary HOLD | COOLDOWN 2,306 / 2,978 = 77.4345% |
| HOLD streak p50 / p95 / max | 2 / 17 / 146 |
| WAIT episodes | 203 |
| WAIT → next HOLD / ALLOWED / RISK | 203 / 0 / 0 |
| Re-entry within 1/3/5/10/20 | 0 / 16 / 19 / 55 / 85 |
| Re-entry within 20 | 41.8719% |
| Successful re-entry latency p50/p95/max | 12 / 33 / 39 |
| PASSIVE selected → allowed → intent → submitted → filled | 205 → 2 → 2 → 2 → 0 |
| Stalled warning | 1；root HOLD |
| Hard invariant | PASS；violations=[] |

此 soak 用來理解 HOLD、WAIT re-entry、stalled Goal 與 PASSIVE funnel；沒有重新做 Phase2B.3 activation decision，也沒有修改 candidate parameters。

## 27. Determinism

42 / 1500 / `PHASE2B2_GOAL_AWARE` 執行兩次，結果：

```text
PHASE2B31_DETERMINISM
result=PASS
fingerprint=46bd5a57596105faa0c3dd3f9139f462f98c79c99c60342a2a9c9d661a74cfdf
stateSequence=b5e642df88210f8e2d23877f4353e7ee143113c5761d3a2bd29bb1f416c0c457
```

canonical fingerprint 包含 transaction、market/account/order state sequence、Goal history、legacy decision trace、risk trace、actionability trace、pause interval 與 ending account；runtime Order UUID 只作 correlation key，在 deterministic canonical representation 中被替換為 `<ORDER_ID>`。兩次 replay 的 market/account/order sequence 與 canonical actionability result 一致。

本次 diagnostics 沒有新增 architecture/diagnostics Random draw，也沒有為了分析第二次呼叫 stateful `BotStrategy`。

## 28. Hard Invariants

每個 4×1500 run 與 5000 soak 都輸出 `hard=true|violations=[]`。

| Invariant | Verification | Result |
|---|---|---|
| 唯一 matching engine | committed transaction 仍只能來自 `OrderBook`；沒有第二套 matching engine。 | PASS |
| 唯一 accounting truth | UserAccount / AccountLedger snapshot、cash、frozen funds、holdings 與 committed transaction 可對齊。 | PASS |
| Price integrity | 沒有 committed transaction 時 price 不得改變；trace/diagnostics 不直接改價。 | PASS |
| Kevin stable identity | `actor.kevin` adapter delegate、RetailInvestorAI owner、coordinator owner id 全程一致。 | PASS |
| 單一 Trader / Account / Portfolio | 未建立第二個 Kevin trader、account 或 portfolio。 | PASS |
| Goal progress boundary | Goal progress 只在 settlement 後依 settled holdings 更新；open order/intent 不增加 progress。 | PASS |
| Other Retail legacy | 其他 Retail 不進 Kevin Goal-aware path，維持 legacy branch。 | PASS |
| No duplicate decision engine | 同一 tick coordinator cycle 不超過一次；analysis 不做 shadow strategy call。 | PASS |
| Proposal safety | WAIT/HOLD 不含 executable intent；terminal/非法狀態不產生不合法 executable proposal。 | PASS |
| Risk separation | PAUSED、defensive maintenance、fallback、resume predicates 維持既有 risk semantics。 | PASS |
| Diagnostics passive | 新 trace 只讀取/記錄，不改 market、Goal、account、orders、timing 或 RNG。 | PASS |
| Information boundary | Goal/Tactical/Risk private state 僅在 private diagnostics/test trace；沒有投影到正式 UI。 | PASS |

## 29. Root Cause Ranking

以下以 987654/5000 為主，並用 4×1500 做 cross-run check；百分比的 HOLD 分母是明確分類後的 HOLD total。

| Rank | Root cause | Evidence | Affected | Layer | Severity | Recommended next action |
|---:|---|---|---:|---|---|---|
| 1 | Source cooldown | 2,306 / 2,978 soak HOLD；formal 1,935 / 2,937。WAIT → next HOLD 203/203，且 next HOLD reason 全為 COOLDOWN。 | 77.4345% soak HOLD；65.8836% formal HOLD | `SOURCE_STRATEGY` | High | Phase2B.3.2 只檢視 cooldown 的 re-entry policy 與體驗意圖；本階段不調 threshold。 |
| 2 | Event suppression | soak 433、formal 565；全部 event suppression HOLD 落在 BUILD_POSITION。 | 14.5393% soak HOLD；19.2377% formal HOLD | `SOURCE_STRATEGY` | Medium | 觀察 event suppression 是否應允許 Goal-aware re-entry；先由企劃定義，不在本階段改 Event。 |
| 3 | Open-order guard / obstruction | soak 148、formal 179 的明確 HOLD reason；open-order bucket 也顯示 HOLD 與未成交委託共存。 | 4.9698% soak HOLD；6.0946% formal HOLD | `RISK`/`EXECUTION` | Medium | 檢視 order discipline 與 Goal target 的關係；不要把所有 open-order coexistence 當 bug。 |
| 4 | Low-confidence source abstention | soak 63、formal 216；directional confidence distribution 本身沒有低於 0.20 的正式 sample。 | 2.1155% soak HOLD；7.3544% formal HOLD | `SOURCE_STRATEGY` | Low–Medium | 只做 source signal reason / confidence semantics review；不直接調 confidence threshold。 |
| 5 | PASSIVE upstream loss | soak PASSIVE 205 中 203 WAIT；只有 2 intent、0 fill。 | 99.0244% PASSIVE selected 在 WAIT | `GOAL_STRATEGY`（selection），之後 execution sample 過小 | Review | Phase2B.3.2 再決定 PASSIVE 是否應對 incompatible tactical 只等待，或需 product-defined re-entry design；不因 2 個 intent 推論 planner bug。 |
| 6 | Goal-aware adapter loss | directional source→final HOLD = 0；`adapterHold=0`。 | 0 observed | `ADAPTER` | None observed | 不建議 adapter fix；保留 trace 作 future regression guard。 |

Stalled Goal 的 root cause 另以 no-progress decomposition 判定：formal 與 soak 各 1 warning，兩者第一大 component 都是 `HOLD`，不是 WAIT、RISK 或 no-fill。

## 30. Recommended Phase2B.3.2 Changes

本節只提出 recommendation，不在 Phase2B.3.1 執行：

1. **`HOLD_REASON_MODELING + SOURCE_COOLDOWN_REENTRY_REVIEW`（首要）**：以本次 explicit `COOLDOWN` evidence 檢視「cooldown 是刻意交易 discipline，還是使 Goal-aware actor 過久不能重試」；設計要先定義 expected re-entry latency，再決定是否需要 candidate policy。
2. **`GOAL_REENTRY_POLICY_REVIEW`**：針對 `WAIT → COOLDOWN → HOLD` sequence，定義 compatible tactical signal 何時可重新進入 normal execution；不要把 WAIT 字面改成 ALLOWED，也不要在沒有 tactical evidence 時強行下單。
3. **`PASSIVE_EXECUTION_TUNING`（次要、需企劃先確認）**：先決定 PASSIVE 是否本來就只服務 compatible signal；若需要觀察 actual passive-limit 行為，再增加足夠 sample 與分層 evidence，不以本次 2 個 intent / 0 fill 直接改 spread 或 volatility gate。
4. **`STALLED_GOAL_POLICY_REVIEW`**：針對 HOLD-dominated no-progress interval 檢查 Goal 是否應有產品層 warning/telemetry；不得把 diagnostics warning 自動轉成新的 GoalType、auto-resume 或 forced exit。
5. **`NO_ADAPTER_FIX_REQUIRED`**：目前沒有 `BUY/SELL → HOLD` 的 adapter loss，Phase2B.3.2 不應以 adapter rewrite 作為預設方向。

以上 recommendation 不包含任何已執行的 threshold、weight、cooldown 或 default change。

## 31. Default Mode

實際 default check：

```text
PHASE2B31_DEFAULT|mode=LEGACY
```

三種 rollback mode 均保留：

| Mode | Role |
|---|---|
| `LEGACY` | 產品預設與最安全回滾點；其他 Retail 與 Kevin 未啟用 migration 時走既有 execution path。 |
| `PHASE2B_COMPATIBILITY` | 保留 Phase2B `GoalDirectionCompatibility` compatibility mode，供比較與回滾。 |
| `PHASE2B2_GOAL_AWARE` | 本次觀測 candidate；Goal + TacticalAssessment + Risk composition，未設為 default。 |

本階段沒有刪除 Legacy、Phase2B compatibility 或 Goal-aware path；沒有把 `GoalDirectionCompatibility` 改名後冒充新 path；沒有影響其他 Retail。

## 32. Phase2C Readiness

判定：**NO**。

原因：

- 正確性已通過，但 behavior health 尚未達到直接擴展 actor/mental-state architecture 的門檻。
- WAIT 沒有形成 multi-tick deadlock，卻有 0% immediate normal re-entry；5000 soak 在 20 cycles 內只有 41.8719% re-entry。
- HOLD 主要由 source cooldown/event suppression 造成，且 stalled Goal 的 no-progress interval 由 HOLD 主導；需要企劃先確認這是否符合預期遊戲行為。
- PASSIVE selected→actual limit sample 極少，不能在沒有更多 product definition 的情況下判斷 execution design 已完成。

因此：

```text
Phase2B.3.1 = PASS
Phase2B.3.2 readiness = YES（可進入下一階段規劃/受控行為 review）
Phase2C readiness = NO
Phase2C = NOT STARTED
Default = LEGACY
```

### 附：Git diff summary

本階段直接新增/修改：

- 新增 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinHoldReason.java`。
- 新增 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinActionabilityTrace.java`。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnostics.java`，加入 bounded actionability trace、execution/fill/cancellation linkage。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnosticsSnapshot.java`，加入 immutable actionability trace snapshot。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java`，接入 pre-strategy 與 goal-aware actionability trace。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/strategy/GoalAwareRetailExecutionStrategy.java`，保存單次 production proposal 的 actionability trace。
- 新增 `StockMainAction/src/test/java/StockMainAction/model/KevinTacticalActionabilityAnalysisTest.java`，執行 4×1500、5000 soak、WAIT horizon、HOLD taxonomy、PASSIVE funnel、stalled decomposition、determinism 與 hard invariants。
- 新增本報告 `docs/implementation/phase-2b31-kevin-tactical-actionability-analysis.md`。

Phase1、Phase2、Phase2B、Phase2B.1、Phase2B.2 與 Phase2B.3 的既有使用者變更均保留；沒有使用 `git reset --hard`、`git checkout --`、刪除、移動或清理非本階段檔案。

本階段沒有修改 `target/`、`logs/` 或 `lib/`，沒有修改正式 UI contract，也沒有新增 RNG。`git diff --check` 最終 exit code 為 0；Windows working tree 可能輸出既有 LF→CRLF warning，但沒有 whitespace error。

## 驗證摘要

已執行：

```text
mvn -q -DskipTests compile
mvn -q '-Dtest=KevinTacticalActionabilityAnalysisTest' '-Dsurefire.useFile=false' test
mvn -q test
git diff --check
```

最終預期結果：

```text
compile: PASS
Phase2B.3.1 analysis: PASS；1 test，0 failures，0 errors，0 skipped
full Maven: PASS；291 tests，0 failures，0 errors，2 skipped
git diff --check: PASS；exit code 0
```
