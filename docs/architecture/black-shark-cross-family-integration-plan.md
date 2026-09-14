# Phase2B.4C-A — Black Shark Cross-family Integration Plan

## 文件定位

本文件是 Phase2B.4C-A 的 architecture／integration contract plan。它只描述如何把既有 `InstitutionalTraderAI` 的 FOREIGN family legacy runtime 接到 generalized named-agent runtime；本階段不修改 production Java、不改變 Black Shark 的實際行為、不啟用 Black Shark mode，也不開始 Phase2C。

本文件的事實來源依序為：

1. `StockMainAction/src/main/java/StockMainAction/model/InstitutionalTraderAI.java`
2. `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
3. `StockMainAction/src/main/java/StockMainAction/model/Trader.java`
4. `StockMainAction/src/main/java/StockMainAction/model/strategy/StrategyPipeline.java`
5. `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
6. `StockMainAction/src/main/java/StockMainAction/model/account/AccountLedger.java`
7. `docs/architecture/generalized-named-agent-runtime-plan.md`
8. `docs/implementation/phase-2b4b-generic-runtime-kevin-parity-report.md`

### 本階段結論

- Black Shark 可進入受控的 Phase2B.4C-B implementation planning：**READY**。
- 這不是「把 `InstitutionalTraderAI` 直接包成一個 tactical policy」的工作。最重要的前置是先把 side-effect-free institutional decision extraction、institutional risk/cadence adapter 與 read-only owned-order observation 補出來。
- `actor.black_shark_capital` 必須解析到既有第一個 FOREIGN delegate（legacy name `FOREIGN_1`），不是建立第二個 Trader、Account 或 Portfolio。
- Goal 先以既有 `BUILD_POSITION`／`REDUCE_POSITION` 做 temporary mapping；不新增 GoalType。正式 target exposure、participation budget 或 flow schedule 仍是後續設計議題。
- Risk 不直接重用 Kevin 的 `RiskRecoveryPolicy`。Black Shark 先採 institutional bounds／resource／quote validity 的 adapter；不擴散 Kevin 的 stable tick、max-pause 或 defensive fallback semantics。
- Generic cadence 不在本階段宣告完成。FOREIGN 的 legacy cooldown 與 order cancellation cadence 必須先由 actor-scoped adapter 保留。
- `OrderBook` 仍是唯一 matching engine，`UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth，settled holdings 仍是 progress 的唯一來源。

## 1. Executive Recommendation

建議採用 strangler integration：保留 `InstitutionalTraderAI.makeDecision()` 作為 legacy baseline，先建立 Black Shark 專用的 plan-only decision source，再由 `Goal + TacticalAssessment + RiskAssessment` 組成 `ExecutionProposal`，最後仍經既有 `Trader.executeIntent`／`StrategyPipeline`／`IntentExecutor`／`OrderBook`。

Phase2B.4C-B 的實作 gate 應為：

- 首先能在 actor-scoped flag 下建立 Black Shark 的同一個 delegate identity。
- Legacy 與 candidate path 在 fixed seed、event identity、RNG draw order、decision／order／fill／cash／share 結果上可比較。
- Candidate path 只可產生既有 `OrderIntent`，不可直接操作 `OrderBook` 或 `AccountLedger`。
- 新 path 不得把 retail 的 `BotPersonality`、`RetailBotConfig`、`aggressiveOpportunity` 填入假資料來取得型別相容。
- 沒有 parity evidence 前，Black Shark 維持 legacy；Global default 永遠是 `LEGACY`。

## 2. Current Institutional Runtime

目前一個 institutional actor 的 production flow 為：

```text
StockMarketModel.runSimulationTick
  -> InstitutionalTraderAI.makeDecision()
      -> cancelStaleOrders()
      -> StockMarketModel event effect / MarketAnalyzer / candle / OrderBook quote
      -> local score + actionChance + position/resource/cap checks
      -> OrderIntent.market(...) 或 OrderIntent.limit(...)
      -> Trader.executeIntent(...)
          -> StrategyPipeline(AccountRiskPolicy + IntentExecutor)
              -> OrderBook market/limit submission
                  -> OrderBook.processOrders(stock)
                      -> AccountLedger settlement / transaction attribution
```

`InstitutionalTraderAI` 現在同時持有 `StockMarketModel`、`OrderBook`、`Stock`、`UserAccount` 與 per-actor `Random`。`makeDecision()` 把觀察、訊號分數、活動機率、倉位上限、資源 sizing、market／limit 選擇、價格偏移與 cooldown 寫在同一個方法中。這是 Phase2B.4C-B 最大的 extraction seam，也是目前不應直接包裝 side-effectful method 的原因。

目前 FOREIGN／TRUST／DEALER 都是同一類別的 type profile，只以 `Type` 常數改變 cooldown、position cap、資金比例、權重與單量上限。Black Shark 是其中第一個 FOREIGN delegate，不是另一種底層交易者。

## 3. Black Shark Identity

正式 stable identity：

| 欄位 | Phase2B.4C-A 決定 |
|---|---|
| `AgentIdentity.id` | `actor.black_shark_capital` |
| display name | `Black Shark Capital` |
| registry category | `INSTITUTIONAL_FOREIGN` |
| legacy binding | `InstitutionalTraderAI.Type.FOREIGN` ordinal 1，即 `FOREIGN_1` |
| delegate | `model.getInstitutionalInvestors().get(0)` 的既有 instance |
| account | delegate 的既有 `UserAccount`／`AccountLedger` |
| portfolio | delegate 的既有持股與 frozen state |
| initial profile | 現有第一個 FOREIGN 的現金／持股設定，不另建一份 |

`ImportantActorBinder.resolveInstitutional` 以 type 加 ordinal 找 delegate，因此 stable identity 與 legacy display name 必須同時保留。事件索引目前使用 display name；candidate path 必須保留 `FOREIGN_1` 的 event key，避免只因改用 stable id 就改變 event effect 與 RNG 結果。

不得：

- new `InstitutionalTraderAI` 代表 Black Shark；
- new `UserAccount`、`AccountLedger` 或 portfolio；
- 用 named adapter 自行提交 order；
- 以一個 tactical signal 臨時建立新 Goal。

## 4. StockMarketModel Wiring

現有 wiring 的責任如下：

| 位置 | 現況 | B 階段應保留／調整 |
|---|---|---|
| initialization | 依固定 count 建立 2 Foreign、2 Trust、3 Dealer，各自取得 child `Random` | 保留 list 順序與 child seed；Black Shark 只做 actor-scoped route |
| important actor binding | registry descriptor 綁到第一個 FOREIGN | 保留同一 delegate 與同一 account |
| tick order | market makers → noise → institutions → retail → main force → `processOrders` | candidate Black Shark 仍在 institution slot，settlement 次序不變 |
| event refresh | 以 role + display name 找 effect，必要時取消 actor 自己的 open orders | candidate 必須維持 event key 與 cancellation 時點 |
| order matching | `OrderBook.processOrders(stock)` | 不繞過、不複製 |
| settlement | `AccountLedger` 透過 existing OrderBook fill path | 不新增 accounting truth |
| transaction attribution | delegate identity／display name 進 attribution | stable identity adapter 不得改寫 legacy event semantics |
| UI projection | 顯示資金、持股、資產、status 等 public projection | 不把 Goal／Tactical／Risk／未送出 intent 放入正式 UI |

目前 `StockMarketModel` 對 institutional actor 的 coupling 屬 **HIGH**：model 直接持有 list 並呼叫 `makeDecision()`，actor 又反向持有 model。這是現況風險，不是 Phase2B.4C-A 的理由去做全體 institutional loop refactor。B 階段應以一個 Black Shark actor-scoped branch 把有效改動邊界控制在 MEDIUM，再以 parity tests 決定是否需要後續抽取。

## 5. InstitutionalTraderAI Responsibilities

目前責任與 target owner：

| 行為 | 現有 owner | 目標 owner／adapter |
|---|---|---|
| 讀取價格、SMA、trend、candle、event、top bid/ask | `InstitutionalTraderAI` + `StockMarketModel` | public observation factory；保留 legacy adapter |
| 計算 trend／mean／pattern／event bias | `makeDecision()` | `InstitutionalDecisionSource` 的 plan-only extraction |
| random score noise、action chance、market/limit chance | actor `Random` | 同一 per-actor RNG owner，保留 draw order |
| FOREIGN max position、cash ratio、share cap | `Type` + `makeDecision()` | immutable institutional profile projection + risk/sizing adapter |
| sell inventory guard | `makeDecision()` + account | `BlackSharkRiskPolicyAdapter`／execution feasibility |
| stale order cancellation | `cancelStaleOrders()` | owned-order maintenance adapter；不可由 generic runtime 讀 private 他人訂單 |
| cooldown | `InstitutionalTraderAI.cooldown` | `InstitutionalLegacyCadenceAdapter`；先不升格為 global cadence |
| market/limit order construction | `makeDecision()` | execution adapter，仍建立既有 `OrderIntent` |
| order submission | `Trader.executeIntent` | existing execution gateway |
| matching | `OrderBook` | 不變 |
| cash/shares settlement | `AccountLedger` | 不變 |
| post-fill callback | 現在 institutional no-op | 如需觀察，只做 read-only observer，不新增 accounting state |

## 6. State Ownership

| State | authoritative owner | candidate runtime 使用方式 |
|---|---|---|
| cash、available cash、frozen cash | `AccountLedger` | read snapshot；只由 existing submission／settlement 修改 |
| settled stocks、available stocks、frozen stocks | `AccountLedger` | read snapshot；Goal progress 只用 settled holdings |
| open order status／remaining／frozen resource | `OrderBook` + `Order` + ledger freeze state | read-only owned-order projection；不複製成第二本 ledger |
| price | `Stock`，且只能由 actual match 更新 | public `MarketSnapshot` |
| event effect | `ScenarioEventEngine`／model event API | public-equivalent event observation；保留 legacy key |
| FOREIGN profile constants | `InstitutionalTraderAI.Type` | read-only profile projection，避免 duplicate constants |
| tactical score／action candidate | 目前是 local variable | B 階段的 immutable plan-only `InstitutionalDecision` candidate |
| cooldown | 目前 actor field | actor-scoped cadence adapter；不可先與 Kevin cadence 混合 |
| Goal lifecycle | candidate `NamedAgentRuntime` | Black Shark coordinator／runtime；不能改寫 ledger |
| diagnostics | test/support observer | actor-scoped、read-only；不進正式 UI，不驅動 RNG 或 decision |

必須把 `InstitutionalDecision` 視為 plan snapshot，而不是新的市場真相。它只能描述這一輪從既有 public input 與 actor-owned state 推出的候選行動；真正的資產、委託、成交與價格仍由現有 domain owner 決定。

## 7. RNG Ownership

目前 RNG ownership 是 **CLEAR**：

- `StockMarketModel(seed, clock)` 建立 model `Random`。
- institutional initialization 透過 `childRandom()` 為每個 actor 建立獨立 `Random`。
- `InstitutionalTraderAI` 持有並消耗自己的 RNG。
- `ScenarioEventEngine` 使用 model 另行產生的 seed。
- event effect 仍以 definition／sequence／role／display identity 產生 deterministic effect。

B 階段 parity hard gate：

1. actor 建立順序與 child seed consumption 不變。
2. plan extraction 不得額外呼叫 `Random`；若把既有計算拆成 source，draw 順序與 conditional draw 順序必須一致。
3. cancellation random draw 的發生時點必須與 legacy 相同。
4. market／limit random draw 與 quantity ratio random draw 必須保持順序。
5. diagnostics、trace、observer、test fingerprint 不得新增 random draw。
6. event lookup 所用 legacy display identity 不得被 stable named id 取代。

## 8. Tactical Source

目前 tactical source 的核心是：

```text
trend = clamp(recentTrend * 8)
mean = clamp((SMA - price) / SMA * 10)
pattern = candle pattern score
eventBias = event impact
score = weighted trend/mean/pattern/event + random noise
actionChance = f(abs(score), event activity)
```

之後還有：`abs(score) < 0.08` 的 no-op、方向決定、max position cap、inventory guard、cash／inventory sizing、quantity cap、top quote、market／limit chance 與價格偏移。這個順序也是現有行為的一部分。

目前 `makeDecision()` 直接進行 stale cancellation 與 `executeIntent`，因此不能直接被 `AgentTacticalPolicy.assess()` 呼叫；那會把 tactical assessment 變成有 side effect 的黑盒。B 階段應先抽出：

```text
InstitutionalDecisionSource.assess(planInput)
  -> InstitutionalDecision
```

此 source 必須是 plan-only，保留現有 score、action chance、direction、ratio、order type、price base／offset、reason 與 cancellation maintenance decision 所需資料；submission 與 cancellation 應交由不同 execution／maintenance adapter 執行。若為保留 exact parity 而需要讓 source 返回既有 random-derived candidate，該 candidate 仍必須在同一 actor RNG 上依原順序產生。

## 9. TacticalAssessment Fit

現有 `TacticalAssessment` 欄位足以承接第一版的方向與 execution hint，但無法完整表達 institutional score、action chance、profile cap 與 legacy cancellation。結論為 **ADAPTER**，不是直接 wrapper，也不是擴大 generic assessment 成為 institutional dump。

| Institutional decision | `TacticalAssessment` mapping |
|---|---|
| score direction positive | `TacticalBias.BULLISH` |
| score direction negative | `TacticalBias.BEARISH` |
| score below legacy threshold／activity suppressed／no quantity | `actionable=false`、必要時 `NEUTRAL` 或 source reason |
| normalized confidence | clamp 到 assessment confidence；必須保留 source score in diagnostics，不以 confidence 取代原 action gate |
| BUY／SELL | `sourceAction` |
| market／limit | `orderType` |
| quantity candidate | `quantityRatio`，但 final quantity 仍由 account/profile feasibility 再算 |
| price adjustment | `priceOffsetTicks` |
| event／cap／resource reason | `sourceReason`／risk assessment，不藏在 bias |

`BotDecision` adapter 只適用 Kevin compatibility／legacy retail。不得把 institutional path 假造為 `BotDecision` 後再當 canonical model；若要共用型別，應以 `InstitutionalDecision` 到 `TacticalAssessment` 的明確 adapter 完成。

## 10. Goal Mapping

第一版採 **TEMPORARY** mapping：

| Institutional intent | temporary `AgentGoal` |
|---|---|
| positive directional candidate 且低於 FOREIGN max position | `BUILD_POSITION` |
| negative directional candidate 且已有可賣庫存 | `REDUCE_POSITION` |
| no actionable candidate／event inactive／resource 不足 | 保持 current Goal 或不建立新 Goal；產出 HOLD |
| existing goal 與目前 tactical 方向相反 | 有意義但不適合執行時產出 WAIT；不得把它誤寫成 BLOCKED_BY_GOAL |

這個 mapping 只能暫時表達「建立／減少持倉」，尚不能完整表達：

- target exposure；
- participation rate；
- event-driven flow budget；
- multi-order execution schedule；
- institutional rebalance／inventory band；
- max position cap 以外的 portfolio mandate。

因此本階段不新增 `INSTITUTIONAL_ACCUMULATE`、`EXIT`、`FORCED_EXIT` 或其他 GoalType，也不因單一 tactical signal 建立新 Goal。`BlackSharkGoalPolicyAdapter` 應以 actor-owned account、current price、FOREIGN profile cap 與既有 episode context 產生 deterministic temporary goal snapshot；若未來需要正式 mandate，另開 architecture decision。

特殊邊界：legacy 在 bullish 但已達 `maxPosition` 時會把 `buy` 改為 false，之後可能走 sell／no-inventory branch。此行為必須納入 parity characterization，不可由 temporary BUILD／REDUCE mapping 擅自修正為更「合理」的目標。

## 11. GoalPolicy Plan

`BlackSharkGoalPolicyAdapter` 的輸入只可包含：

- Black Shark stable identity 與 FOREIGN profile projection；
- 自己的 settled／available／frozen account snapshot；
- 自己的 owned-order snapshot；
- public market snapshot、event effect、tick；
- legacy institutional decision candidate 或其 plan input。

它不可讀取其他 actor 的 private Goal、Risk、Portfolio、Memory、未送出 intent 或 future event。Goal progress 由 settled holdings／settled fill 產生，不以 pending order 或 proposed quantity 當進度。

Goal lifecycle 的第一版原則：

1. legacy route 仍由 `makeDecision()` 管理，candidate route 才由 named runtime 管理。
2. Goal 只在確實需要把一個可持續方向保留成 episode 時建立；單一 signal 的 HOLD 不建立新 Goal。
3. `BUILD_POSITION + normal BEARISH` 與 `REDUCE_POSITION + normal BULLISH` 為 WAIT。
4. low confidence、no-op、resource/quote 不可執行、無 intent 皆為 HOLD。
5. 不把 Kevin 的 risk pause／fallback lifecycle 套到 Black Shark。

## 12. Risk Model

現有 institutional risk／feasibility controls：

- `maxPosition` cap；
- buy 需要 available funds；
- sell 需要 inventory；
- ratio 與 quantity cap；
- `price > 0`；
- event activity／volume multiplier 可抑制 action 或縮小數量；
- 需要 order book quote 才能走 market order；
- stale orders 依 price distance 取消；
- existing `StrategyPipeline`／`AccountRiskPolicy` 仍會檢查 account risk。

現有 model 沒有：

- loss threshold 或 stop distance；
- stable recovery ticks；
- max pause duration；
- Kevin-style defensive maintenance；
- institutional-specific rejection backoff；
- explicit order portfolio obstruction state；
- target exposure completion state。

因此不能把「position cap」解讀成 Kevin `RiskRecoveryPolicy` 的 risk episode，也不能在 B 階段自動加入 max-pause fallback。

## 13. RiskPolicy Plan

建議 candidate path 建立 `BlackSharkRiskPolicyAdapter`，責任是把既有 institutional checks 統一成 `RiskAssessment`，但不改變其原本語意：

- `NORMAL`：market／resource／cap 可讓候選 intent 進入 execution；
- `RESOURCE_LIMIT` 或等價 blocked assessment：資金、庫存、quantity、position cap 不允許；
- `INVALID_MARKET`：price、quote、tick、normalization 不可執行；
- `OPEN_ORDER_MAINTENANCE`：只在 exact legacy behavior 要求時，產出 bounded cancellation maintenance signal，不等於 Kevin defensive risk。

adapter 不得：

- 呼叫 Kevin `RiskRecoveryPolicy` 的 3 stable ticks／240 max pause 預設；
- 自動把 BUILD 轉 REDUCE；
- 自動 resume 或建立 fallback Goal；
- 讓 risk policy 直接 submit、cancel 或 mutate account；
- 用 diagnostics 結果影響 risk decision。

## 14. Cadence Semantics

FOREIGN 的既有 cadence：

- `baseCooldown = 11`；
- decision 入口先檢查 `cooldown-- > 0`，通過後才做 stale cancellation；
- no-op／action chance 不足時 cooldown 約為 `baseCooldown / 2`；
- inventory、quantity 或 position limit branch 會使用 base cooldown；
- successful candidate 會依 event activity 調整 cooldown；
- stale cancellation 本身另有約 30% random gate 與 1.2% price distance threshold；
- legacy 沒有 rejected-specific backoff；intent attempt 後仍會 commit cooldown semantics。

結論是 **Generic Cadence = NOT_YET**。`AgentCadencePolicy` 尚未被證明能無損表達 institutional 的 cooldown、cancellation gate、activity adjustment、rejection/no-op branches。B 階段先使用 `InstitutionalLegacyCadenceAdapter`，保留 FOREIGN 的實際語意；不得套用 Kevin frozen V2 的 2/3/3。

若未來要抽 generic cadence，必須先以至少兩個 family 的 parity evidence 證明：cadence 不只是顯示值，而能影響 decision evaluation、order cancellation、submission timing 或 re-entry semantics。

## 15. ExecutionContext Audit

目前 `ExecutionContext` 的欄位不是完整 generic context：

| 欄位 | Black Shark 判定 | 原因／B 階段動作 |
|---|---|---|
| owner agent id | 可用 | `actor.black_shark_capital` |
| `MarketSnapshot` | 可用但需 institutional factory | 目前建立入口偏 Retail，需 public observation factory |
| `AccountSnapshot` | 可用 | 從同一 `AccountLedger` read snapshot |
| `AgentGoal`／`GoalProgress` | adapter 提供 | temporary BUILD／REDUCE；settled-only progress |
| personality | 不可直接使用 | `BotPersonality` 是 Kevin／Retail-specific；不得填 dummy |
| `RetailBotConfig` | 不可直接使用 | 不可把 retail sizing／cooldown 帶入 institutional |
| event definition/effect | 可用 | 必須保留 legacy role/name lookup |
| tick | 可用 | model tick |
| `aggressiveOpportunity` | 不可直接使用 | institutional market chance 與 event aggression 不等於 retail gate |
| pending own buy stocks | 不足 | 需要完整 owned-order observation |
| slippage／tick／normalizer | 可重用 domain primitive | 只在 existing OrderIntent semantics 中使用 |

因此 `ExecutionContext = WITH_ADAPTER`。B 階段應新增 generic input factory／overload 或更中性的 `AgentExecutionContext`，而不是把 retail-only 欄位灌入假值。

## 16. Execution Adapter

candidate runtime 應遵循：

```text
Goal + TacticalAssessment + RiskAssessment
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> existing OrderIntent
  -> Trader.executeIntent
  -> StrategyPipeline
  -> OrderBook
```

第一版 `ExecutionProposal` 允許 0..N intents，但 Black Shark legacy parity slice 先限制為每輪最多一個新 intent；stale cancellation 是 maintenance action，應有明確的 maintenance adapter，不偷偷包成第二個 directional order。

`OrderIntent` 已能表達：

- BUY／SELL；
- MARKET／LIMIT；
- quantity；
- limit price；
- reason。

因此第一版不需要新增 execution contract。`ExecutionUrgency`／`ExecutionStyle` 只有在 adapter 能實際改變 market／limit、price offset、submission timing 或 cancellation／maintenance semantics 時才保留；不能為了 diagnostics 建立 Institutional-only 裝飾 enum。Kevin 的 style／urgency semantics 不得直接移植到 Black Shark。

## 17. Open-order Observation

現有 `AgentRuntimeContext.OpenOrderSummary` 只提供 count、pending buy shares、pending sell shares，不足以重現 `cancelStaleOrders()` 的：

- owner identity；
- order id；
- side；
- type；
- limit price；
- remaining quantity；
- timestamp／sequence／age；
- status。

因此判定 **EXTENSION_REQUIRED**。B 階段應由 `OrderBook` 產生 read-only `OwnedOrderSnapshot`／`InstitutionalOpenOrderSnapshot`，只篩選當前 actor 的 orders，供 cadence／maintenance／execution feasibility 使用。它不能：

- 建立第二本 open-order ledger；
- 代替 OrderBook status；
- 將其他 actors 的 orders 提供給 private strategy；
- 直接改變 order status。

若只要先完成 minimum slice，可先保留 summary 作 risk hint，再以 exact legacy cancellation parity test 強制 richer snapshot 在第二個 implementation increment 補齊。

## 18. Settlement

settlement path 必須保持：

1. `OrderIntent` 經 `Trader.executeIntent`／`StrategyPipeline`。
2. MARKET 由 `OrderBook.marketBuy/marketSell` 立即撮合；LIMIT 由 `OrderBook.submit...` 進入 book。
3. 每 tick 由 `OrderBook.processOrders(stock)` 依既有 matching rules 撮合。
4. actual fill 才能改變 price。
5. cash、available/frozen cash、settled/frozen stocks 由同一 `AccountLedger` 原子更新。
6. progress 只讀 settled holdings；pending order 不算完成。
7. transaction attribution 仍指向同一 delegate／stable actor projection。

Black Shark candidate path 不得直接呼叫 `AccountLedger` 做「預先入帳」，也不得在 strategy layer 模擬 fill。所有 partial fill、rejection、cancel、frozen resource 與 price impact 都由既有 domain owner 決定。

## 19. Information Boundary

Black Shark private policy 可取得：

- public price／SMA／trend／candle／order-book top levels；
- public event effect；
- 自己的 account／settled holdings／frozen resources；
- 自己的 open orders；
- 自己的 stable identity、FOREIGN profile 與 runtime state。

不得取得：

- Kevin 或其他 actor 的 Goal、Tactical、Risk、Belief、Memory、Relationship；
- 其他 actor 尚未送出的 OrderIntent；
- future event 或 hidden event truth；
- global portfolio／資金真值的非公開 projection；
- formal Career UI 不應顯示的 private state。

目前 `StockMarketModel`／event API 的 direct model reference 屬 `LEGACY_TECH_DEBT`，但沒有證據顯示 institutional runtime 目前讀取其他角色的 private state。B 階段應以 observation port 限制依賴，而非把無證據的 omniscience 當成新功能。

## 20. Diagnostics

Phase2B.4C-B 應準備 actor-scoped、read-only trace，至少包含：

- legacy／candidate mode；
- stable id、legacy delegate name；
- tick；
- tactical source score/action gate/result；
- Goal type/state；
- risk assessment reason；
- cadence before/after；
- order intent type／side／quantity／price；
- cancellation candidate／accepted cancellation；
- submitted／accepted／filled／partial／rejected；
- settled progress delta；
- RNG checkpoint 或 draw count（不可增加 draw）。

這些 trace 只供 test/support／Sandbox diagnostic；不得進正式 Career UI，不得成為 decision input，不得改變 order、price、account 或 RNG。Generic `AgentRuntimeObserver` 暫定 **DEFER**，先建立 `BlackSharkRuntimeObserver` 或 institutional-specific support，待第二個 family 證明欄位確實共用後再抽象化。

## 21. Cross-family Gap Matrix

| Capability | Kevin generic runtime | Institutional legacy | Decision | Allowed action |
|---|---|---|---|---|
| stable identity | 已有 registry／adapter | FOREIGN ordinal + display name | 共用 identity，保留 delegate binding | `WRAP` |
| market/account context | 有 immutable context | 有 account/market，但 factory 偏 Retail | 建 generic input adapter | `ADAPT` |
| goal | BUILD/REDUCE + progress | 只有 cap／direction，無 mandate | temporary mapping | `ADAPT` |
| tactical | `TacticalAssessment` | `makeDecision()` side-effectful | 先 extract plan-only source | `EXTRACT` |
| risk | Kevin recovery semantics | resource/cap/quote checks | institutional risk adapter | `ADAPT` |
| cadence | Kevin 2/3/3 | FOREIGN 11 + cancellation gate | 先 actor-scoped legacy adapter | `DEFER` |
| execution | `ExecutionProposal`／`OrderIntent` | `OrderIntent` 已足夠 | 保留 existing contract | `REUSE` |
| open orders | summary + Kevin support | stale cancellation 需 detail | owned-order snapshot | `ADAPT` |
| settlement | OrderBook + AccountLedger | 同一 existing path | 不變 | `REUSE` |
| diagnostics | Kevin support | 尚無 generic observer | actor-scoped first | `DEFER` |
| random | actor-scoped | actor-scoped | preserve draw order | `WRAP` |
| rollback | mode/actor flag | 尚未有 candidate mode | actor-scoped switch | `WRAP` |

## 22. Runtime Composition

目標 runtime composition：

```text
StockMarketModel (institutional tick slot)
  -> BlackSharkCoordinator / actor-scoped route
      -> NamedAgentRuntime
          -> AgentRuntimeContext (institutional factory)
          -> BlackSharkGoalPolicyAdapter
          -> BlackSharkTacticalPolicyAdapter
              -> InstitutionalDecisionSource (side-effect-free)
          -> BlackSharkRiskPolicyAdapter
          -> InstitutionalLegacyCadenceAdapter
          -> InstitutionalExecutionStrategy
              -> ExecutionProposal
                  -> OrderIntent
                      -> existing Trader gateway
                          -> StrategyPipeline
                              -> OrderBook
  -> existing OrderBook.processOrders
  -> existing AccountLedger settlement
```

其中 `BlackSharkCoordinator` 只有在需要保留 `StockMarketModel` 原呼叫形狀、處理 legacy/candidate routing 與 post-settlement observation 時才建立；不得為了類別對稱而新增空殼 coordinator。其他 Foreign、Trust、Dealer 仍走 legacy。

## 23. Rollback

回滾採 actor-scoped strangler flag：

```text
Black Shark mode = LEGACY
  -> InstitutionalTraderAI.makeDecision()

Black Shark mode = CANDIDATE (future, opt-in only)
  -> adapter/runtime path
```

要求：

- Global default 維持 `LEGACY`。
- Kevin 的 Legacy／Phase2B compatibility／Phase2B.2 goal-aware 三模式不受 Black Shark flag 影響。
- 若 candidate 失敗，只切回 Black Shark legacy，不移除 registry、delegate 或 account。
- rollback 不可重建 account、重設 holdings、補造 transaction 或改寫 price。
- rollback evidence 必須包含同一 seed、同一 actor identity、同一 OrderBook／AccountLedger integrity。

## 24. Test Strategy

Phase2B.4C-B 的測試分層：

1. **Characterization**：先固定 FOREIGN_1 在多 seed 下的 decision／cooldown／cancel／order type／quantity／price offset。
2. **Decision source contract**：plan-only，無 submission、無 account mutation、無 OrderBook mutation。
3. **Tactical mapping**：score threshold、event suppression、no-op、BUY／SELL／HOLD、confidence 與 quantity ratio。
4. **Goal matrix**：BUILD／REDUCE、WAIT／HOLD、cap edge、no inventory、no cash。
5. **Risk contract**：resource／cap／invalid quote／empty book；確認不套 Kevin recovery。
6. **Cadence parity**：base cooldown 11、half cooldown、activity adjustment、stale cancellation random gate、rejection/no-op semantics。
7. **Open-order contract**：owned-only snapshot、remaining shares、price distance cancellation、partial fill 後 snapshot。
8. **Execution integration**：candidate 只能產 `OrderIntent`，所有 fill 仍由 OrderBook。
9. **Settlement invariants**：cash／stock／frozen resource／journal／price integrity。
10. **Fixed-seed parity**：legacy vs candidate 的 draws、event identity、decision／order／fill／ending state。
11. **Rollback**：candidate → legacy 與 global default legacy。
12. **Information boundary**：沒有 private state 或未送出 intent 進 Career/UI projection。

本階段不執行新的 Black Shark 4×1500、5000 或 activation gate；那些屬 B implementation 完成後另開的 validation scope。

## 25. Phase2B.4C-B Implementation Plan

建議的受控順序：

1. 建立 FOREIGN_1 characterization fixture 與 actor-scoped mode flag。
2. 從 `InstitutionalTraderAI.makeDecision()` 抽出不改 RNG 順序的 `InstitutionalDecisionSource`／immutable `InstitutionalDecision`；先不移除 legacy method。
3. 建立 institutional public market/account/open-order input factory。
4. 建立 `OwnedOrderSnapshot`，以 OrderBook read-only projection 支援 stale cancellation parity。
5. 建立 `BlackSharkTacticalPolicyAdapter`，將 decision mapping 到 `TacticalAssessment`。
6. 建立 `BlackSharkGoalPolicyAdapter`，只使用 temporary BUILD／REDUCE semantics。
7. 建立 `BlackSharkRiskPolicyAdapter`；不引入 Kevin `RiskRecoveryPolicy`。
8. 建立 `InstitutionalLegacyCadenceAdapter`，固定 FOREIGN 11 與 legacy branches。
9. 建立 `InstitutionalExecutionStrategy`／execution adapter，產生既有 OrderIntent。
10. 在 `StockMarketModel` 加入僅 Black Shark 的 candidate routing，其他 institution 與 Global default 保持 legacy。
11. 接入 actor-scoped observer／canonical decision trace；不進 formal UI。
12. 逐層跑 unit、contract、integration、fixed-seed parity 與 invariants；全部通過後才討論 activation validation。

Candidate class names 是 implementation proposal，不是本階段已存在的 production class；任何新增 public contract 仍須在 B 階段逐一 review。

## 26. Risks

| Risk | 影響 | 緩解 |
|---|---|---|
| extraction 改變 RNG draw order | fixed-seed 行為漂移 | characterization + draw-order assertions |
| temporary Goal 遺失 cap／sell fallback 語意 | quantity／direction parity 失敗 | cap-edge tests；必要時保留 legacy decision candidate |
| 用 Kevin risk semantics 污染 institutional actor | 行為大幅改變 | institutional-specific risk adapter，禁止共享 recovery defaults |
| context 灌入 Retail 欄位 | hidden coupling／錯誤 sizing | generic input factory；禁止 dummy personality/config |
| open-order summary 不足 | stale cancellation／resource parity 失敗 | owned-order read-only snapshot |
| model↔actor coupling 過高 | regression 範圍擴張 | actor-scoped strangler route，不改全體 loop |
| duplicate account／portfolio | accounting divergence | identity binder 與 same-instance assertions |
| diagnostics 影響行為 | 非 deterministic 或資訊洩漏 | observer read-only、無 RNG、private fields 不進 UI |
| event display identity 改變 | event effect／RNG drift | 保留 `FOREIGN_1` key |
| premature generic abstraction | 兩個 family 未證明共用 | cadence／observer 先 DEFER |

## 27. Phase2C Boundary

Phase2B.4C-A 與後續 B 都不包含：

- 林國雄、老王、永盛投資、Alpha Trading；
- Black Shark 的 Belief、Memory、Relationship；
- 新的 market narrative、guaranteed Pump／Dump／Shakeout／Panic；
- new GoalType（EXIT、FORCED_EXIT、PANIC_SELL 等）；
- new accounting truth 或 new matching engine；
- Career UI 顯示 private Goal／Tactical／Risk／Memory；
- Kevin V1 再調參或新的 activation gate。

Phase2C 仍為 **NOT_STARTED**。Phase2B.4C 只處理 Black Shark 與 generalized runtime 的 cross-family integration boundary，不能藉由 adapter 名稱提前引入 Belief／Memory／Relationship。

## 28. Phase2B.4C-B Implementation Result

本節保留 Phase2B.4C-A 的 planning history，記錄 B implementation 的實際結果。Black Shark candidate runtime 已完成 production wiring 與受控 parity slice，但尚未 activation；Global default 仍為 LEGACY。

### 實際落地的 runtime composition

本次實作形成下列實際呼叫鏈：

StockMarketModel 的 institutional tick slot
→ actor.black_shark_capital 的 actor-scoped route
→ BlackSharkRuntime
→ NamedAgentRuntime.prepareInstitutional
→ InstitutionalLegacyCadenceAdapter 的 cooldown／stale-order gate
→ InstitutionalDecisionSource
→ BlackSharkTacticalPolicyAdapter
→ BlackSharkGoalPolicyAdapter 的 temporary BUILD_POSITION／REDUCE_POSITION
→ BlackSharkRiskPolicyAdapter
→ InstitutionalExecutionStrategy
→ ExecutionProposal
→ 既有 OrderIntent
→ 同一個 InstitutionalTraderAI 的 Trader.executeIntent
→ StrategyPipeline／OrderBook／AccountLedger。

StockMarketModel 仍在同一個 tick 位置呼叫 OrderBook.processOrders；candidate runtime 不直接撮合、不直接寫帳、不直接改價格。結算後只讀取同一帳戶與 owned-order snapshot，更新 runtime progress／diagnostics。

### 實際新增與修改責任

- 新增 InstitutionalProfile、InstitutionalDecision、InstitutionalDecisionSource。
- 新增 InstitutionalLegacyCadenceAdapter、InstitutionalOpenOrderSnapshot、InstitutionalRuntimeInput、InstitutionalExecutionContext。
- 新增 BlackSharkGoalPolicyAdapter、BlackSharkTacticalPolicyAdapter、BlackSharkRiskPolicyAdapter、InstitutionalExecutionStrategy。
- 新增 BlackSharkRuntime、BlackSharkRuntimeMode、BlackSharkRuntimeSupport。
- InstitutionalTraderAI 保留 makeDecision 及既有 Trader identity，並將 decision extraction 接到同一個 actor-owned Random、OrderBook、UserAccount。
- NamedAgentRuntime 增加 institutional input／execution overload；既有 Kevin constructor、legacy compatibility path 與 goal-aware path 保留。
- StockMarketModel 只對 actor.black_shark_capital 增加 LEGACY／CANDIDATE actor-scoped route；其他 InstitutionalTraderAI 仍走原 makeDecision。

### Parity 與 rollback 結果

- actor.black_shark_capital 綁定既有第一個 FOREIGN delegate，即 FOREIGN_1；沒有新增 Trader、Account、Portfolio 或 matching engine。
- Event identity 仍使用 Role.FOREIGN 與既有 display name 外資 1；stable id 只作 runtime identity，不取代 legacy event key。
- InstitutionalDecisionSource 的 domain side effects 為零；它只消耗原 actor-owned Random，並保留 legacy decision branch 的 draw order。
- Legacy FOREIGN characterization 以 fixed seed、fixed clock、160 ticks 通過。
- Legacy 與 candidate 的固定 seed、固定 clock、120 ticks controlled parity 通過；價格、成交筆數、Black Shark account snapshot、最終 market inventory 一致，candidate 有實際 source evaluation。
- Black Shark 預設 LEGACY，切回 LEGACY 不會重建 account、portfolio、OrderBook 或 transaction。
- 本階段沒有執行新的 Black Shark 4×1500、5000、10000 activation campaign；正式 activation gate 保留給 Phase2B.4C-C。

### 尚未宣告完成的事項

- Institutional generic cadence 尚未抽成 Global AgentCadencePolicy；FOREIGN 的 cooldown 11、half cooldown、activity adjustment 與 stale cancellation 仍由 actor-specific adapter 擁有。
- Generic diagnostics observer 尚未抽象化；BlackSharkRuntimeSupport 是 actor-scoped、read-only support。
- Temporary Goal mapping 尚未代表正式 institutional mandate、target exposure 或 participation budget。
- Black Shark activation、long-run campaign、正式 career gameplay sign-off 尚未開始。

因此 Phase2B.4C-B 的 implementation parity scope 可結案，但 Black Shark activation 狀態維持 NOT_STARTED，下一階段才可進行正式 long-run validation 與 activation decision。

## 29. Phase2B.4C-C Long-run Validation & Activation Result

本節追加 Phase2B.4C-C 的正式 validation result；前述 Phase2B.4C-A planning history 與 Phase2B.4C-B implementation result 保留不覆寫。

### Activation decision

- **Phase2B.4C-C = PASS**。
- **Black Shark V1 = ACCEPT_V1**。
- Formal seeds `42`、`1001`、`20260911`、`987654` 各 1500 ticks：legacy／candidate 全部 actor 與 world fingerprint parity PASS。
- Seed `987654` 5000 ticks：full pair parity PASS。
- Seed `42` candidate A／B：deterministic replay PASS。
- Seed `987654` 10000 ticks：candidate stability checkpoint PASS；不作為 10000-tick pair gate。
- 沒有 first divergence、unexplained RNG drift、account／market／cancellation divergence 或 second truth。

### Validation boundary

本次只接受 Black Shark candidate profile 與 architecture contract，不自動切換啟動預設：

- Black Shark startup default 仍為 `LEGACY`。
- Global default 仍為 `LEGACY`。
- Kevin V1 維持 frozen V2。
- `FOREIGN_2`、Trust、Dealer 與其他 Retail 維持 legacy。
- Generic `AgentCadencePolicy` 判定為 `NOT_YET`，沒有在本階段抽取或啟用。
- Phase2C、其他 named actor、Belief／Memory／Relationship 都是 **NOT_STARTED**。

### Canonical validation trace

為支援本 gate，`InstitutionalTraderAI.RuntimeTrace` 與 `InstitutionalLegacyCadenceAdapter.CancellationTrace` 提供 actor-scoped、package-local、read-only evidence：

- source decision、cooldown gate、random draw count、OrderIntent、gateway result；
- stale order 的 stable run-local key、age、price distance、eligibility、cancel result、remaining volume；
- UUID、wall clock、process-global order sequence 不進 deterministic fingerprint；
- trace／hash 沒有 RNG、帳戶寫入、OrderBook mutation 或 UI projection side effect。

### Invariant and rollback result

`OrderBook`、`UserAccount`／`AccountLedger`、transaction journal、price formation、stable actor identity、settled-only Goal progress 與 information boundary 全部維持。`LEGACY ↔ CANDIDATE` rollback 只切 actor-scoped route，不重建帳戶、持倉、委託簿或成交紀錄。

正式報告：

- `docs/implementation/phase-2b4c-c-black-shark-long-run-activation-report.md`
- `docs/architecture/black-shark-v1-behavior-contract.md`

若進入下一階段，推薦先做 **Phase2B.4D — Multi-Agent Runtime Architecture Review**，而不是再調整 Black Shark 行為或直接啟動 Phase2C。
