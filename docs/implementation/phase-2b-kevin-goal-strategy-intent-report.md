# Phase 2B — Kevin Goal／Strategy／OrderIntent Vertical Slice 實作報告

> 實作狀態：Phase 2B 完成（YES）。
>
> 工作分支：`codex/phase1-gameplay-spec`。
>
> 實作範圍：只處理 `actor.kevin`／既有 `RetailInvestor4`／`BotPersonality.BREAKOUT_SCOUT`；功能開關預設為 OFF。
>
> 明確未做：其他五名重要角色、完整 Goal Engine、Belief、Memory、Relationship、Event／News、Career persistence、UI layout、cancel／replace migration。

本報告記錄實際程式行為與驗收證據。工作樹在本階段開始前已存在 Phase 1 未提交變更；本報告只把本次 Phase 2B 的新增與修改列為實作範圍，不回復或清理那些既有變更。

## 1. Implemented Classes

### 1.1 Goal domain

| 類別 | 實際責任 |
|---|---|
| `GoalType` | 僅提供 `BUILD_POSITION` 與 `REDUCE_POSITION`。 |
| `GoalState` | 提供 `CREATED`、`ACTIVE`、`PAUSED`、`COMPLETED`、`ABORTED`、`FAILED` 與 terminal 判斷。 |
| `AgentGoal` | immutable 的 owner、symbol、Goal type、啟用時 settled-share baseline、relative target delta、生命週期 tick 與原因類別。 |
| `GoalProgress` | immutable 的 current settled shares、progress、remaining、target 與 completed 結果。 |
| `GoalProgressEvaluator` | 從既有 `AccountSnapshot.totalStocks()` 計算 Goal progress，不累加第二份持倉。 |
| `LegacyKevinGoalPolicy` | 在 legacy `BotDecision` 之前，依 Kevin 自己的市場／帳戶 snapshot 與既有 target exposure 常數產生 `Optional<GoalProposal>`。 |
| `GoalDirectionCompatibility` | 以結構化風險 metadata 判定 BUY／SELL 是否符合 active Goal。 |
| `KevinGoalCoordinator` | 唯一擁有 Kevin current Goal、transition history、progress evaluation 與一次決策協調的 actor-scoped coordinator。 |

### 1.2 Strategy／execution domain

| 類別 | 實際責任 |
|---|---|
| `ExecutionContext` | 傳給 Strategy 的 owner-scoped、唯讀輸入；包含 active Goal 與目前 `GoalProgress`。 |
| `ExecutionProposal` | 保留 0～N intents 的未提交結果，並攜帶 `HOLD`、`ALLOWED`、`BLOCKED_BY_GOAL`、`RISK_OVERRIDE` disposition。 |
| `ExecutionStrategy` | 允許未來 0～N 的策略契約；預設 `decide()` 回傳 intent list。 |
| `LegacyRetailExecutionStrategy` | 只呼叫一次既有 `BotStrategy`，套用 Goal direction boundary，再委派 adapter。 |
| `BotDecisionToOrderIntentAdapter` | 純粹把既有 `BotDecision` 映射成現有 `OrderIntent`；不選 Goal、不做結算、不呼叫 OrderBook。 |

## 2. Modified Classes

### 2.1 Production classes

| 類別 | 本次修改 |
|---|---|
| `StockMarketModel` | 建立 Kevin coordinator；加入預設 OFF 的 actor-scoped flag；在 Kevin 的 legacy eligibility probe 前先建立 Goal；ON 時只走 coordinator path；在 `OrderBook.processOrders()` 完成後觸發 progress evaluation。 |
| `RetailInvestorAI` | 把既有 bot order maintenance／open-order gate 抽成 `prepareBotExecution()`；新增 `executePreparedIntent()`，仍使用原本 `Trader.executeIntent()` pipeline；保留 `executeBotDecision()` 相容舊 caller。 |
| `BotDecision` | 加入 `RiskDisposition.NORMAL／RISK_OVERRIDE`；保留原六參數 constructor，既有 caller 預設為 NORMAL。 |
| `SmartOrderPlanner` | 將 `RiskPlan.defensive()` 轉成結構化 `RISK_OVERRIDE` metadata；沒有以 reason 字串搜尋風險。 |
| `BotRiskManager` | 只新增 `legacyTargetPositionRatio()`，讓 Kevin Goal policy 讀取既有 target baseline；不改既有 `plan()` 行為。 |

### 2.2 明確未修改的禁止範圍

本次 Phase 2B 沒有修改：

- `OrderBook`
- `UserAccount`
- `AccountLedger`
- `MainForceStrategyWithOrderBook`
- `InstitutionalTraderAI`
- `MarketBehavior`
- `NoiseTraderAI`
- `ScenarioEventEngine`
- `MainView` layout

工作樹中的 `MainView.java`、`CompetitionTracker.java` 與相關 Phase 1 測試／identity 檔案在本階段開始前已是使用者既有未提交變更；Phase 2B 沒有把 Goal metadata 接到它們的 public projection。

## 3. Goal Ownership

- `StockMarketModel` 在既有六名角色 binding 完成後，以 `actor.kevin` adapter 驗證 delegate 正是 `retailInvestors.get(3)`，再建立一個 `KevinGoalCoordinator`。
- `KevinGoalCoordinator` 是 Kevin 的 Goal owner；`AgentGoal` 本身不持有 `UserAccount`、`AccountLedger`、`OrderBook`、`Random`、Strategy、Order 或 current cash／shares copy。
- `NamedAgentAdapter` 與 Phase 1 一樣只包裝既有 `RetailInvestorAI`；沒有新增 Trader、帳戶或第二個 Portfolio。
- `GoalProgress` 也是每次由既有帳戶 snapshot 計算的 immutable 結果，不是 coordinator 內部可寫的持倉累計器。

## 4. Goal Selection Source

Kevin 的 Goal 來源是 `LegacyKevinGoalPolicy`，不是 final `BotDecision`：

1. 讀取 Kevin 的 `MarketSnapshot`、Kevin 自己的 `AccountSnapshot` 與 `BREAKOUT_SCOUT` personality。
2. 以既有 `BotRiskManager` 的 bounded target exposure（Kevin 為 4.2%，仍受 2%～6% 邊界）估算目標 settled shares。
3. 以 `targetShares - currentSettledShares` 產生 `BUILD_POSITION` 或 `REDUCE_POSITION` 的 delta；零差距則不建立 Goal。
4. 這個 policy 不呼叫 `BotStrategy`、不產生 final order price、不下單、不修改帳戶，也不接觸 OrderBook。

實際 tick 順序先呼叫 `ensureGoalBeforeStrategy()`，再執行既有 `selectAggressiveOpportunityBots()` 的 strategy eligibility probe；真正的 `prepare()` 內也再次先 reconcile Goal，再呼叫 `LegacyRetailExecutionStrategy.propose()`。因此 Goal 不是看見 BUY／SELL 後才補上的事後標籤。

## 5. Goal Lifecycle

實際 transition 如下：

| 情境 | 實際 transition |
|---|---|
| 新目標 | `CREATED → ACTIVE`；同一個 decision selection cycle 內完成，不產生無意義的 OBSERVE Goal。 |
| 同方向仍未完成 | 保留原 `goalId`、baseline 與 target；不因每 tick 重算而重建。 |
| 目標方向明確改變 | 舊 Goal `ACTIVE／PAUSED → ABORTED`，建立新的 sequence ID，再 `CREATED → ACTIVE`。不直接修改同一 Goal 的 type。 |
| 一般暫停 | `PAUSED` 不會產生普通 Goal execution；目前由 risk override 觸發。 |
| 風險恢復 | 若同方向 policy 仍成立且 `riskPauseResolved()` 通過，`PAUSED → ACTIVE`；否則維持 PAUSED。 |
| 實際達標 | 在結算後確認 progress 達 target，`ACTIVE／PAUSED → COMPLETED`。 |
| terminal 同 tick | 完成後同一 tick 不建立 Goal B，也不進入第二次 Strategy execution。 |
| FAILED | enum 與 immutable transition 已提供，但本切片沒有把單次 reject、cancel、no-fill 或 partial fill 誤判為 FAILED；真正 failure policy 留待後續 domain decision。 |

Goal history 保存狀態轉換快照，Goal ID 使用 `actor.kevin.goal.<sequence>`，不使用隨機 UUID。

## 6. Goal Target

Phase 2B 採產品已確認的 activation baseline relative settled-share delta：

- `baselineSettledShares` 是 Goal 建立時 Kevin 既有帳戶的 `totalStocks()`。
- `targetDeltaShares` 是正數的相對變化量。
- `BUILD_POSITION` 的 target settled holdings = `baseline + targetDelta`。
- `REDUCE_POSITION` 的 target settled holdings = `max(0, baseline - targetDelta)`。
- 不要求精準等於 target；progress 大於或等於 target 即完成，允許 overshoot。
- Goal 不保存 current shares copy；目前持股永遠從原帳戶讀取。

## 7. Goal Progress

`GoalProgressEvaluator` 只以 Goal baseline 與同一個 `AccountSnapshot.totalStocks()` 計算：

- `BUILD_POSITION`：`max(0, currentSettledShares - baselineSettledShares)`。
- `REDUCE_POSITION`：`max(0, baselineSettledShares - currentSettledShares)`。
- `remaining = max(0, targetDeltaShares - progress)`。
- `completed = progress >= targetDeltaShares`。

`StockMarketModel` 只有在 `OrderBook.processOrders(stock)` 成功返回並釋放撮合鎖後，才呼叫 `KevinGoalCoordinator.onAfterSettlement()`。因此下列狀態不會直接推進 Goal：

- submitted／accepted intent
- reserved cash／reserved shares
- open order quantity
- cancelled／rejected order
- no-fill

部分成交只會反映在結算後帳戶實際持股；overshoot 會完成 Goal。測試以 no-fill／rejected／cancelled 保持相同 settled snapshot、reserved sell 保持 total holdings，以及實際 settlement 後達標三種證據覆蓋這個規則。

## 8. Strategy Integration

啟用後的 Kevin execution path 是：

```text
StockMarketModel.executeRetailInvestorDecisions()
  → ensureGoalBeforeStrategy()
  → legacy eligibility probe（Goal 已存在）
  → RetailInvestorAI.prepareBotExecution()
  → KevinGoalCoordinator.prepare()
  → LegacyRetailExecutionStrategy.propose()
  → existing BotStrategy.decide(snapshot, aggressive)（恰一次）
  → GoalDirectionCompatibility
  → BotDecisionToOrderIntentAdapter
  → 0 或 1 筆 OrderIntent
  → RetailInvestorAI.executePreparedIntent()
  → Trader.executeIntent()
  → StrategyPipeline／AccountRiskPolicy／IntentExecutor
  → existing OrderBook／AccountLedger
```

`ExecutionStrategy` 的 contract 允許 0～N intents，但 `LegacyRetailExecutionStrategy` 在 Phase 2B 只產生 0～1 筆。HOLD、低信心、無可用數量或 open-order gate 都不送假單。其他 retail（包含老王）仍走原本 `BotDecision → executeBotDecision` 路徑。

## 9. Direction Constraint

`GoalDirectionCompatibility` 對每次 legacy `BotDecision` 做明確判定：

| Active Goal | Legacy decision | 結果 |
|---|---|---|
| `BUILD_POSITION` | BUY 且信心足夠 | `ALLOWED`，交給 adapter。 |
| `BUILD_POSITION` | HOLD／低信心 | `HOLD`，空 intent list。 |
| `BUILD_POSITION` | 普通 SELL | `BLOCKED_BY_GOAL`，空 intent list。 |
| `REDUCE_POSITION` | SELL 且信心足夠 | `ALLOWED`，交給 adapter。 |
| `REDUCE_POSITION` | HOLD／低信心 | `HOLD`，空 intent list。 |
| `REDUCE_POSITION` | 普通 BUY | `BLOCKED_BY_GOAL`，空 intent list。 |

不會把 SELL 靜默反轉成 BUY，也不會讓 Goal type 跟著 final BotDecision 改寫。Direction filter 只限制普通 execution；風險覆寫另走下一節的明確 lifecycle。

## 10. Risk Override

`BotDecision` 新增最小結構化 metadata：

```text
RiskDisposition.NORMAL
RiskDisposition.RISK_OVERRIDE
```

`SmartOrderPlanner` 把既有 `RiskPlan.defensive() == true` 標成 `RISK_OVERRIDE`，涵蓋既有停損、回撤限制或風險回收類 decision；adapter 與 direction filter 不靠 `reason.contains("stop")`。

當 active Goal 收到反向的 `RISK_OVERRIDE`：

1. `LegacyRetailExecutionStrategy` 回傳 `RISK_OVERRIDE` proposal 與反向 `OrderIntent`。
2. `KevinGoalCoordinator` 在 proposal 返回後立即將 Goal `ACTIVE → PAUSED`，並寫入 history。
3. Model 只在 Goal 已進入 PAUSED 的 coordinator 結果之後呼叫 `executePreparedIntent()`；risk action 仍通過既有 AccountRiskPolicy／OrderBook。
4. 後續 tick 不會繼續以普通 Goal execution 大量反向下單；只有 risk pause recovery 成功才 resume。

因此 BUILD Goal 的風險 SELL 不會被算成 negative BUILD progress，也不會假裝原 Goal 仍完全 ACTIVE。

## 11. OrderIntent

現有 `StockMainAction.model.strategy.OrderIntent` record 沒有修改，欄位仍是：

```text
side, type, quantity, price, reason
```

`BotDecisionToOrderIntentAdapter` 使用現有 `OrderIntent.market()`、`limit()`、`fok()` factory，保留原本 quantity、tick、price normalization、market price 0 與 FOK／LIMIT semantics。沒有把 Goal、Strategy、cancel、replace、lifecycle 或 fill state 塞進 OrderIntent，也沒有新增 IntentEnvelope。

## 12. Double Execution Prevention

- `kevinGoalStrategyMigrationEnabled` 是 `StockMarketModel` 的 actor-scoped flag，預設 `false`。
- OFF：Kevin 完全沿用原本 local `BotStrategy.decide()` → `RetailInvestorAI.executeBotDecision()`。
- ON：index 3 只走 `KevinGoalCoordinator` 分支；分支內不再呼叫 `executeBotDecision()`，只呼叫 `executePreparedIntent()`。
- `LegacyRetailExecutionStrategy` 每次 `propose()` 只呼叫一次 legacy `BotStrategy.decide()`；pre-goal selection 不執行 strategy decision。
- 同一 tick 的 eligibility check 只是既有 read-only `canTakeOpportunity()`，且已在其前建立 Goal，不會送單或消耗第二次 decision。
- 固定 seed model integration test 驗證開關 ON 的單 tick `decisionCycleCount == 1`；200 tick flag-on short soak 也確認 coordinator cycle count 不超過 tick 數。

## 13. Account Integrity

**沒有新增第二份 Portfolio 或 Account。**

- Kevin 仍是 Phase 1 綁定的 `retailInvestors.get(3)`，仍使用同一個 `UserAccount → AccountLedger`。
- `AgentGoal` 僅保存 baseline／target delta，不保存 cash、available shares、frozen shares、average cost 或 portfolio object。
- adapter 只讀 `AccountSnapshot`；quantity 與 hard position limit 計算所需的 pending buy 數量也由 model 提供 owner-only scalar。
- intent 最終由既有 `Trader.executeIntent()` 執行，帳務 reserve／settlement 仍由原管線處理。
- 測試驗證 actual settlement 由既有 `UserAccount.settleTrade()` 改變 holdings 後才完成 Goal；單純 Goal／adapter 操作不改帳戶。

## 14. OrderBook Integrity

本次沒有修改 `OrderBook.java`，也沒有新增旁路撮合器。所有新增 path 只：

- 讀取既有 own buy orders、tick size、price normalizer 與 market slippage scalar。
- 由 `RetailInvestorAI.executePreparedIntent()` 呼叫既有 `executeIntent()`。
- 經既有 `StrategyPipeline`、`AccountRiskPolicy`、`IntentExecutor` 後進入同一個 OrderBook。

限價、市價、FOK、價格／時間優先、部分成交、凍結／解凍、settlement、slippage、庫存守恆與不可裸空語意未改；Goal progress 也沒有讀 accepted order 當成 fill。

## 15. RNG Integrity

- Goal、GoalProgress、direction filter、adapter 與 coordinator 沒有使用 `Random`。
- Goal ID 使用 deterministic sequence counter，不使用 UUID 或 root／child RNG。
- Kevin 的既有 `RetailInvestorAI`、`RegimeAwareBotStrategy`、`AdaptiveBotStrategy` 初始化順序與 random construction 未移動。
- flag OFF 不建立 Goal、也不進新 execution branch，因此既有 baseline path 不受新 Goal 計算影響。
- flag ON 只使用已產生的 snapshot／設定／event effect；沒有為 shadow comparison 再跑一次有狀態 strategy。

## 16. Information Boundary

`ExecutionContext` 只含：

- `ownerAgentId`
- Kevin 自己的 `MarketSnapshot`
- Kevin 自己的 `AccountSnapshot`
- Kevin 自己的 active `AgentGoal` 與 `GoalProgress`
- Kevin 的 `BotPersonality`
- 當前分配給 Kevin 的 `Event Effect`
- shared retail config、tick、aggressive opportunity
- Kevin 自己的 pending buy scalar、slippage scalar 與唯讀價格規則

Context 沒有 `OrderBook` type、account mutation handle、其他 actor 的 Account／Goal／Strategy／Memory、未發布玩家意圖、未來事件或未來價格。`BotDecisionToOrderIntentAdapter` 也沒有策略、帳戶或撮合 mutation。

Phase 2B 沒有新增正式 UI projection；`TraderSnapshot`、`MainView`、Competition intelligence 沒有新增 Goal／progress／strategy／risk／goal ID 欄位。Model 的 coordinator getter 為 package-scoped 測試／內部 wiring 使用，不接 Career UI。

## 17. Tests

### 17.1 本次新增測試

| 測試 | 覆蓋 |
|---|---|
| `AgentGoalTest` | CREATED→ACTIVE、PAUSED／resume、COMPLETED、ABORTED 與 terminal invalid transition。 |
| `GoalProgressEvaluatorTest` | BUILD partial／overshoot、REDUCE、frozen shares、no-fill／rejected／cancelled 不推進。 |
| `LegacyKevinGoalPolicyTest` | upstream build／reduce target selection，不依賴 final BotDecision。 |
| `KevinGoalCoordinatorTest` | Goal before legacy path、deterministic ID、actual settlement completion、risk override pause／opposite intent。 |
| `GoalExecutionStrategyTest` | BUILD／REDUCE compatibility、HOLD、普通反向阻擋、risk override、legacy decision exactly once。 |
| `BotDecisionToOrderIntentAdapterTest` | BUY conversion、hold／zero quantity、read-only account snapshot。 |
| `BotDecisionRiskDispositionTest` | backward-compatible constructor、structured metadata、defensive plan propagation。 |
| `StockMarketModelKevinGoalIntegrationTest` | flag default OFF、Phase 1 delegate reuse、flag-on one-cycle、200 tick account invariant soak。 |

### 17.2 實際驗證結果

| 指令 | 結果 |
|---|---|
| `mvn -q -DskipTests compile` | 通過。 |
| `mvn -q test` | 通過；270 tests、0 failures、0 errors、2 skipped。 |
| `git diff --check` | 通過；Git 僅回報既有／預期的 LF→CRLF warning，沒有 whitespace error。 |

未啟動完整 Swing Desktop 做人工 smoke test；本次沒有修改 MainView layout，且既有 headless UI regression 已包含在完整 Maven test。

## 18. Behavior Differences

以下是刻意且可解釋的差異：

1. **Feature flag OFF**：Kevin 的正式執行行為維持 legacy path；新 Goal 物件不參與下單。
2. **Feature flag ON、方向一致**：保留既有 BotDecision direction、quantity ratio、order type、price offset、confidence 與既有 risk gateway；主要改變是責任邊界與觀測點。
3. **Feature flag ON、普通方向衝突**：active `BUILD_POSITION` 阻止普通 SELL；active `REDUCE_POSITION` 阻止普通 BUY。這是本 Phase 必要的 Goal execution constraint。
4. **Feature flag ON、risk override**：反向風險 action 可以執行，但 Goal 會先由 ACTIVE 進入 PAUSED，後續不再以普通 Goal execution 持續反向下單。
5. **內部狀態**：新增 Goal history／progress／disposition，但沒有把這些 private state 接到玩家 UI 或 public actor projection。

這不是把 AI 改成更聰明的版本，而是受控的 behavior-preserving migration；方向衝突的阻擋是唯一主要的 intentional gameplay semantics change。

## 19. Git Diff Summary

### 19.1 本次 Phase 2B 新增 production

- `StockMainAction/src/main/java/StockMainAction/model/agent/GoalType.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/GoalState.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/AgentGoal.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/GoalProgress.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/GoalProgressEvaluator.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/LegacyKevinGoalPolicy.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/GoalDirectionCompatibility.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/ExecutionContext.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/ExecutionProposal.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/ExecutionStrategy.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/LegacyRetailExecutionStrategy.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/BotDecisionToOrderIntentAdapter.java`

### 19.2 本次 Phase 2B 修改 production

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java`
- `StockMainAction/src/main/java/StockMainAction/model/bot/BotDecision.java`
- `StockMainAction/src/main/java/StockMainAction/model/bot/BotRiskManager.java`
- `StockMainAction/src/main/java/StockMainAction/model/bot/SmartOrderPlanner.java`

### 19.3 本次新增測試與文件

- `StockMainAction/src/test/java/StockMainAction/model/agent/AgentGoalTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/agent/GoalProgressEvaluatorTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/agent/LegacyKevinGoalPolicyTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/agent/KevinGoalCoordinatorTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/strategy/GoalExecutionStrategyTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/strategy/BotDecisionToOrderIntentAdapterTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/bot/BotDecisionRiskDispositionTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelKevinGoalIntegrationTest.java`
- `docs/implementation/phase-2b-kevin-goal-strategy-intent-report.md`
- `docs/architecture/domain-model.md`
- `docs/architecture/gaps.md`
- `docs/architecture/migration-plan.md`

Phase 1 已存在的 `docs/implementation/phase-1*`、identity production／test、`CompetitionTracker`、`MainView` 與 participant projection 變更均保留，沒有在本階段回復或混入 Phase 2B 語意。

## 20. Remaining Gaps

Phase 2B 完成不代表整體 AI architecture 或 GDD 已完成。剩餘風險與下一階段缺口如下：

- Goal 目前是 Kevin 專用、記憶體內 state；沒有跨日或 save/load persistence。
- `FAILED` 的真正 domain failure policy 尚未定義；單次 reject／cancel／no-fill 仍保持 active／paused 語意。
- 沒有完整的 cancel／replace／requote／multi-layer execution command；Kevin 目前最多一筆 NEW ORDER Intent。
- `RiskDisposition` 是最小 metadata；未來若有 recovery／hard exposure 等更多分類，需要由產品與風控共同擴充 enum semantics。
- flag-on 已做單 tick 與 200 tick short soak，但 1500 tick 的既有 Retail soak 是 flag OFF；正式將 flag 設為 ON 前仍應做更長的固定 seed comparison／soak。
- 沒有 Belief、Memory、Relationship、Attention、Influence、PlayerHypothesis 或有限情報的正式 actor research projection。
- 沒有把 Goal history 接到 Career UI，也沒有新增 Debug projection；後續若要可視化，必須維持 Career／Sandbox 權限隔離。
- 老王、林國雄、Black Shark Capital、永盛投資、Alpha Trading 與其他背景 Retail 尚未進入 Goal migration。
- MainForce legacy Phase、Event／News separation、TradingDayState、Career save／load 與完整 UI redesign 均維持原 Gap。

## Phase 2B A–J 完成回報

### A. Phase 2B 是否完成

**YES。** Kevin 已有可執行且可測試的 Goal → Strategy → OrderIntent vertical slice；完整 Maven regression 通過。

### B. Goal 是否真的先於 Strategy

**YES。** `StockMarketModel` 在 Kevin 的 legacy eligibility probe 前呼叫 `ensureGoalBeforeStrategy()`；`KevinGoalCoordinator.prepare()` 也在 `executionStrategy.propose()` 前執行 `ensureGoal()`。`ExecutionContext` 強制要求 active Goal 與未完成、且和同一 `AccountSnapshot` 對齊的 `GoalProgress`。Coordinator、strategy compatibility 與 integration tests 均驗證這個順序。

### C. Goal 是否真的影響 Execution

**YES。** `BUILD_POSITION` 會允許正常 BUY、阻擋普通 SELL；`REDUCE_POSITION` 會允許正常 SELL、阻擋普通 BUY。反向防禦決策必須帶 `RISK_OVERRIDE`，並在提交前讓 Goal `ACTIVE → PAUSED`。

### D. 是否建立第二份 Portfolio

**NO。** Goal 只保存 baseline／delta；Kevin 仍使用 Phase 1 的原 `RetailInvestorAI`、`UserAccount` 與 `AccountLedger`。

### E. 是否修改 OrderBook

**NO。** 沒有修改 `OrderBook` source 或撮合語意；新意圖仍走既有 pipeline。

### F. 是否有 Double Execution

**NO。** flag ON 分支不呼叫舊 `executeBotDecision()`，只呼叫一次 coordinator strategy 與 `executePreparedIntent()`；flag-on one-tick test 的 `decisionCycleCount` 為 1，200 tick soak 也沒有超過 tick 數。

### G. Test Result

`mvn -q -DskipTests compile` 通過；`mvn -q test` 通過：**270 tests、0 failures、0 errors、2 skipped**；`git diff --check` 通過。

### H. Intentional Behavior Difference

只有在 flag ON 且 legacy direction 與 active Goal 衝突時，普通反向委託會被阻擋；明確的 structured risk override 可反向執行，但 Goal 會先進入 PAUSED。其餘 flag OFF 與方向一致路徑維持既有行為語意。

### I. Remaining Risk

主要剩餘風險是 flag-on 尚未做完整 1500 tick soak、Goal 尚未持久化、Risk／FAILED semantics 仍是最小切片、其他角色與 Belief／Memory／UI 尚未遷移；不影響本 Phase 的編譯、測試與 OrderBook／帳務邊界結論。

### J. Recommendation

**YES，建議在產品／QA review 並完成更長 flag-on fixed-seed soak 後進入 Phase 2C；本次不自動開始 Phase 2C。**
