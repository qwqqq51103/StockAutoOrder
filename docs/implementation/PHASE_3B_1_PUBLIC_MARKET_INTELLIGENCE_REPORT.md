# Phase 3B.1 — Public Market Intelligence Foundation Implementation Report

## 1. Executive Summary

本階段已完成 public market intelligence foundation 的第一個可執行 vertical slice。實作建立了：

```text
Authoritative Market State
→ PublicMarketFactProvider
→ immutable PublicMarketFactFrame
→ pure PublicMarketSignalEngine
→ BoundedMarketSignalState
→ detached PublicMarketIntelligenceView
```

本階段沒有把市場訊號接到 Goal、Strategy、Risk、Execution、OrderIntent、Order、Trade 或 Price，也沒有把 private NPC cognition 暴露給正式 UI。`FormalTradingQueryFacade` 只增加 detached query route，並依 session generation 清除 query-side cache。

正式結果：

```text
PHASE_3B_1 = PASS
PUBLIC_FACT_FOUNDATION = PASS
MARKET_SIGNAL_ENGINE = PASS
INFORMATION_BOUNDARY = PASS
DETERMINISM = PASS
RETENTION = PASS
TRADE_FLOW_PRESSURE = IMPLEMENTED
LARGE_TRADE_ACTIVITY = IMPLEMENTED
PRIVATE_COGNITION_LEAK = 0
OWNER_LEAK = 0
PERSISTENCE_SCHEMA_CHANGE = NONE
FOUNDATION_REOPEN = NONE
```

characterization 長跑與完整 Maven 回歸均通過。訊號分布中 `VOLATILITY_CONDITION`、`ORDER_BOOK_IMBALANCE` 與 `TRADE_FLOW_PRESSURE` 出現偏高 active 比率，已記為 P2 語意校準風險；本階段不以調參美化分布，也沒有因此修改 frozen core 或擴大 scope。

## 2. Source Audit

| 來源 | 本階段處理 | 邊界結論 |
|---|---|---|
| `FormalTradingQueryFacade` | 增加 `readMarketIntelligence()` | 正式 query boundary；不直接暴露 live model/core object |
| `FormalTradingViewSnapshot` | 審查既有 projection，未改成 intelligence truth | 維持既有正式 UI snapshot contract |
| `StockMarketModel` | 由 application adapter 讀取 tick、Stock、OrderBook、交易紀錄、K 線與事件公開摘要 | 仍由 market model 擁有 tick；provider 不擁有 model |
| `MarketAnalyzer` | 審查既有技術分析與公開價格資料 | 沒有把 analyzer private/strategy state 升格為 player intelligence truth |
| `CandlePatternTracker` | 使用既有 `captureCandlePatternState()` | OHLC/volume 只作 detached public candle facts |
| `OrderBook` aggregate | 讀取可見前五檔價格與數量並丟棄 owner | `OrderBook` 仍是唯一 matching authority |
| `TransactionJournal` | 使用已成交交易的公開 price/volume/`buyerInitiated` 欄位 | 不建立 owner/actor attribution index |
| `TransactionStatisticsModel` | 審查，未作新的 authority | 不新增第二份統計 truth |
| `TradeTapeMetrics` | 審查既有 tape 指標，未繞過 journal 另建交易來源 | 本階段以 committed journal public facts 為 adapter source |
| `PublicMarketObservation` | 審查既有 public observation 形狀 | 未把 private actor 權限帶入新 projection |
| `PublicOrderBookObservation` | 審查 | 新 provider 只輸出 scalar depth facts |
| `PublicTradeFlowObservation` | 審查 | 以 detached `TradeFlowFacts` 實作相同 public boundary |
| `DerivedMarketObservation` | 審查 | 新 signal engine 不依賴 debug/global truth |
| `ScenarioEventEngine` | 讀取 active event 與 bounded public history | 僅保留公開事件摘要，不接事件 private control state |

未修改：`OrderBook` ownership、`UserAccount`/`AccountLedger`、price fill-only semantics、RNG registry、Goal/Belief/Risk runtime、persistence codec/repository/restore contract。

## 3. Public Fact Architecture

新增主要 class：

```text
StockMainAction.model.intelligence.MarketSignalType
StockMainAction.model.intelligence.MarketSignalBias
StockMainAction.model.intelligence.MarketSignalCondition
StockMainAction.model.intelligence.SignalStrength
StockMainAction.model.intelligence.SignalEvidenceQuality
StockMainAction.model.intelligence.SignalFreshness
StockMainAction.model.intelligence.SignalExplanationKey
StockMainAction.model.intelligence.SignalEvidence
StockMainAction.model.intelligence.PublicMarketFactFrame
StockMainAction.model.intelligence.MarketSignal
StockMainAction.model.intelligence.PublicMarketSignalEngine
StockMainAction.model.intelligence.BoundedMarketSignalState
StockMainAction.model.intelligence.PublicMarketIntelligenceView

StockMainAction.application.intelligence.PublicMarketFactProvider
StockMainAction.application.intelligence.PublicMarketIntelligenceRuntime
```

`PublicMarketFactFrame` 是 immutable record，只含 scalar、bounded immutable list 與 public summaries。它不含 `Order`、`Transaction`、Trader、Account、Portfolio、Belief、Goal、Risk 或 live aggregate reference。

## 4. Tick Capture Boundary

正式呼叫鏈為：

```text
FormalTradingQueryFacade.readMarketIntelligence()
→ GameSessionRuntime.withCurrentSession(...)
→ SessionGeneration check
→ PublicMarketIntelligenceRuntime.read(model)
→ PublicMarketFactProvider.capture(model)
→ PublicMarketSignalEngine.evaluate(frame)
→ BoundedMarketSignalState.apply(evaluation)
→ PublicMarketIntelligenceView
```

capture 是 query-side canonical boundary：同一個 `StockMarketModel` tick 只保留一份 detached frame；同 tick 的重複 read 回傳同一份 bounded view，不會重跑 engine。runtime 不建立 scheduler、timer、background loop 或第二個 simulation clock，亦不擁有 market tick。

呼叫點位於既有正式 session query boundary；tick/settlement 仍由 `StockMarketModel` 與既有 runtime 負責。這保留 post-settlement read semantics，同時不把 intelligence query 反向插入 matching 或 settlement。

## 5. Signal Type Model

候選型別固定為八種，沒有增加額外自由字串型別：

```text
PRICE_TREND
VOLATILITY_CONDITION
VOLUME_SURGE
TRADE_FLOW_PRESSURE
ORDER_BOOK_IMBALANCE
SPREAD_CONDITION
LIQUIDITY_THINNESS
LARGE_TRADE_ACTIVITY
```

方向使用 `MarketSignalBias`，條件使用 `MarketSignalCondition`，強度只有 `WEAK`、`MODERATE`、`STRONG`，不是機率或勝率。`SignalExplanationKey` 是 bounded typed key；沒有在 domain signal 中放完整 UI sentence。

## 6. Implemented Signals

| Signal | 公開輸入 | 輸出語意 |
|---|---|---|
| `PRICE_TREND` | 最近成交價，最多 20 筆 | 正規化回歸斜率達門檻後產生 UP/DOWN |
| `VOLATILITY_CONDITION` | 最近價格變化 | 近期 5 個變化與較早 baseline 比較，輸出 LOW/NORMAL/ELEVATED |
| `VOLUME_SURGE` | committed trade volume | 最新成交量相對前段平均達 1.5 倍以上 |
| `TRADE_FLOW_PRESSURE` | committed journal 的 buyer-initiated volume | 買賣成交量壓力差達絕對值 0.25 以上 |
| `ORDER_BOOK_IMBALANCE` | OrderBook 前五檔兩側聚合 depth | bid/ask depth imbalance 達絕對值 0.25 以上 |
| `SPREAD_CONDITION` | best bid、best ask、tick size | 以 tick 數輸出 TIGHT/NORMAL/WIDE |
| `LIQUIDITY_THINNESS` | 當前 depth 與 bounded depth history | 當前 depth 相對 baseline 降至 0.75 以下 |
| `LARGE_TRADE_ACTIVITY` | committed trade volume | 最新量相對前段平均達 2.0 倍以上 |

`TRADE_FLOW_PRESSURE` 與 `LARGE_TRADE_ACTIVITY` 已落在可用 public source：只使用已成交 journal 的公開欄位，沒有依賴尚未存在的 owner attribution 或 private order identity。

## 7. Deferred Signals

本階段沒有將八種 candidate signal 標成 deferred：

```text
deferredSignals = []
```

這不表示訊號具有預測性，也不表示已經可直接作玩家建議；只表示每個 signal 都能由目前可驗證的 public facts 產生 bounded typed observation。未來若要加入 sentiment、participant attribution、event impact 或 inference，必須另經 phase boundary 與 information audit。

## 8. Signal Semantics

engine 是 stateless pure evaluator：一個 immutable `PublicMarketFactFrame` 對應一個 immutable `Evaluation`。訊號只描述市場狀態或 observable pressure，不描述：

```text
BUY / SELL command
player action
NPC intent
Goal completion
Risk override
future price
profit probability
```

訊號不進入 `GoalAwareRetailExecutionStrategy`、`OrderIntent` 或任何 NPC policy。`MarketSignal` 的 semantic identity 由 typed type/bias/condition/strength/quality/explanation 組合決定，不使用 random UUID、wall-clock timestamp 或 runtime object identity。

## 9. Threshold / Window Definitions

目前 frozen first-pass 定義如下：

| Signal | 最低資料與窗口 | 第一版門檻 |
|---|---|---|
| Price trend | 至少 2 筆，最多 20 筆價格 | `abs(normalized trend) >= 0.02` |
| Volatility | 至少 9 價格；recent 5、baseline 至少 3 changes | ratio `>= 1.50` elevated、`<= 0.75` low |
| Volume surge | 至少 6 筆 volume | latest/baseline `>= 1.50` |
| Trade flow | 至少 5 筆 committed sample | `abs((buy-sell)/total) >= 0.25` |
| Order-book imbalance | 當前 visible depth `> 0` | `abs((bid-ask)/(bid+ask)) >= 0.25`；小樣本降為 WEAK |
| Spread | best bid/ask 可用 | `<= 1` tick tight、`>= 3` ticks wide |
| Liquidity thinness | 至少 5 個 prior depth samples | current/baseline `<= 0.75` thin；`<= 0.50` strong |
| Large trade | 至少 6 筆 volume | latest/baseline `>= 2.0`，`>= 4.0` strong |

Order-book 沒有 arbitrary absolute-share gate；深度訊號以當前可見資料與自身 bounded history 判斷，並用 visible level count / relative depth 降低小樣本誤讀。

## 10. Startup / Insufficient Data

資料不足時，engine 回傳 typed `insufficientDataSignals`，不把缺資料誤轉成中性訊號、交易建議或 HOLD/WAIT：

```text
price history < minimum → PRICE_TREND
price baseline insufficient → VOLATILITY_CONDITION
volume history insufficient → VOLUME_SURGE / LARGE_TRADE_ACTIVITY
committed flow samples insufficient → TRADE_FLOW_PRESSURE
visible depth absent → ORDER_BOOK_IMBALANCE
best bid/ask unavailable or crossed → SPREAD_CONDITION
depth history insufficient → LIQUIDITY_THINNESS
```

實際 startup 長跑中 `insufficientDataSignals` 只反映 warm-up 或資料條件，沒有因 UNKNOWN 產生下游 action。

## 11. Freshness / Expiry

signal freshness 完全由 simulation tick 決定：

```text
DEFAULT_EXPIRY_TICKS = 2
tick < expiresTick → CURRENT
tick == expiresTick → AGING
tick > expiresTick → remove / EXPIRED accounting
```

沒有 `System.currentTimeMillis()`、日期時間或 real-time timer。相同 semantic observation 會刷新 `lastObservedTick` 與 expiry，但不新增 transition；語意改變才新增 bounded transition。

## 12. Retention / Coalescing

| 狀態 | 上限／策略 |
|---|---|
| frame recent prices/volumes/flow/depth | 每類最多 64 筆 |
| candle facts | 最多 64 筆 detached facts |
| public event history | 最多 12 筆 |
| current signals | 每個 `MarketSignalType` 最多一筆 |
| transition history | 最多 256 筆 |
| same semantic signal | coalesce，不增加 transition |
| expired current signal | 依 tick 移除並計數 |

characterization 中 `maxHistory=256`、`transitions=256` 長期維持上限，且 `coalescedObservationCount`、`expiredSignalCount` 有實際累積，證明 retention 不是無限 append。

## 13. Formal Query Integration

`FormalTradingQueryFacade` 新增：

```java
PublicMarketIntelligenceView readMarketIntelligence()
```

此方法：

1. 透過 `GameSessionRuntime.withCurrentSession` 取得目前 authoritative session。
2. 以 `SessionGeneration` 偵測 session replacement。
3. generation 改變時 reset provider、signal state、history 與 last view。
4. 回傳 detached `PublicMarketIntelligenceView`。

未修改 `FormalTradingViewSnapshot` 的既有資料責任，也未把 signal raw facts 直接塞入 UI view。正式 UI 仍可在後續 phase 透過 query projection 使用，這一階段沒有開始 UI productization 或 participant/inference phase。

## 14. Information Boundary Audit

`model.intelligence` package 的 boundary test 以 reflection 與 source scan 檢查 forbidden dependencies，包括：

```text
ActorBeliefState, BeliefView, AgentGoal, GoalDecision, GoalThesis,
RiskAssessment, TacticalAssessment, ExecutionProposal, OrderIntent,
UserAccount, AccountLedger, TransactionAttributionIndex
```

結果：沒有 forbidden private cognition、goal、risk、execution 或 account type 進入 public signal domain。

application provider 只作明確 capture adapter，允許讀取 `StockMarketModel`、`OrderBook`、`Order` 與 `Transaction` 的 public/aggregate fields；它不保留 live references，也不把這些型別放進 `PublicMarketFactFrame` 或 `PublicMarketIntelligenceView`。

## 15. Private Cognition Isolation

本階段沒有讀取、複製或投影：

```text
Belief / confidence
Goal / GoalThesis / GoalDecision
Strategy / TacticalAssessment
RiskAssessment / RiskRecoveryPolicy
Memory / Relationship / career state
NPC private portfolio or account
future OrderIntent
```

同一份 public facts 可供不同 private cognition 使用，但 signal output 不含 owner、actor name、account、portfolio 或推定意圖。private cognition leak audit 結果：

```text
PRIVATE_COGNITION_LEAK = 0
```

## 16. Owner Anonymity

OrderBook capture 只依價格聚合 volume，保留 bid/ask side、price、quantity 與最多五檔；order owner、actor identity、trader name、account identity 被刻意丟棄。交易 flow 使用 `buyerInitiated` 這個市場可觀察方向欄位，不追溯買方或賣方 owner。

結果：

```text
OWNER_LEAK = 0
TransactionAttributionIndex = not introduced
```

## 17. Determinism

已驗證：

- 同一 immutable frame 重複 evaluate 100 次，結果 exact equal。
- 同一 seed / 同一初始 state 的 public intelligence runtime replay 逐 tick exact equal。
- characterization seed matrix 只使用既有 deterministic simulation；intelligence engine 沒有新增 `Random`、`ThreadLocalRandom`、`Math.random`、`UUID.randomUUID` 或 wall-clock source。
- query-side cache 同 tick canonicalize，不因 read 次數引入額外 evaluation。

`GOAL_AWARE`、Belief、NPC policy 與 public signal engine 沒有互相讀取；本階段的 determinism 是 public-facts-to-signal determinism，不是把不同 private actor world 強行變成同一個結果。

## 18. Mutation Purity

`PublicMarketSignalEngine` 不可寫入 market/account/NPC/RNG。provider 只建立 detached frame，runtime 只修改自己的 bounded query-side cache/state。

測試確認 repeated intelligence read 不改變：

```text
market price
transaction count/journal
account cash/shares
OrderBook matching state
NPC decision state
RNG state
```

因此 public intelligence 不會繞過 `OrderBook`、`AccountLedger` 或 `GameSessionRuntime`。

## 19. Save / Load / Generation

本階段沒有新增 persistence field、codec field、repository schema 或 snapshot schema：

```text
PERSISTENCE_SCHEMA_CHANGE = NONE
```

intelligence state 是 query-side derived cache，不是 authoritative session state。`FormalTradingQueryFacade` 以 generation reset 避免 load 後保留前一 session 的 current signal、transition history 或 depth baseline。targeted test 驗證：save/load 後 generation 改變、source tick 重新從 restored session 讀取、舊 history 不會混入新 session。

Load 的 atomic publish、detached restore、RNG continuation 與 existing persistence semantics 均未修改。

## 20. Characterization Matrix

正式執行：

```text
42 × 1500
1001 × 1500
20260911 × 1500
987654 × 1500
987654 × 5000
987654 × 10000
```

每一 run 檢查 tick 單調、current type 不重複、history bounded、deferred typed list、無 runtime exception。結果摘要：

| Seed / ticks | active signal observations / 1000 | insufficient / 1000 | max current | max history | coalesced | expired | deferred end |
|---|---:|---:|---:|---:|---:|---:|---:|
| 42 / 1500 | 4728.6667 | 1002.0000 | 7 | 256 | 5065 | 390 | 0 |
| 1001 / 1500 | 4664.6667 | 1039.3333 | 8 | 256 | 5040 | 349 | 0 |
| 20260911 / 1500 | 4760.6667 | 995.3333 | 7 | 256 | 5215 | 322 | 0 |
| 987654 / 1500 | 4473.3333 | 988.0000 | 8 | 256 | 4845 | 353 | 0 |
| 987654 / 5000 | 4536.6000 | 1030.6000 | 8 | 256 | 16984 | 1062 | 0 |
| 987654 / 10000 | 4529.5000 | 995.2000 | 8 | 256 | 32540 | 2351 | 0 |

各 signal type 在完整長跑中均有合法 typed output；`SPREAD_CONDITION` 會因 startup / quote availability 較稀疏，這是資料條件，不是 fallback 造訊號。

## 21. Performance

characterization 總計 21,000 simulation ticks，使用 bounded frame history、bounded signal transition history 與 per-tick single evaluation。`987654 × 10000` 仍能在測試矩陣內完成，沒有觀察到無界記憶體成長、second loop、listener 累積或 model reference retention。

本階段沒有新增 UI timer、background worker、market loop 或 persistence write。若後續要把 projection 接入正式 Swing UI，仍需遵守既有 EDT/query worker/refresh coalescing contract。

## 22. Regression

Targeted：

```text
PublicMarketSignalEngineTest + PublicMarketIntelligenceBoundaryTest
+ PublicMarketIntelligenceRuntimeTest
11 tests / 0 failures / 0 errors
```

Characterization：

```text
PublicMarketIntelligenceCharacterizationTest
1 test / 0 failures / 0 errors
```

完整 Maven 回歸：

```text
mvn -q test
627 tests / 0 failures / 0 errors / 2 skipped
```

建置與差異檢查：

```text
mvn -q -DskipTests compile  → PASS
git diff --check             → PASS (exit 0)
```

`git diff --check` 顯示既有 dirty worktree 的 CRLF conversion warnings，但沒有 whitespace error，且沒有因此改寫或清理既有檔案。

## 23. P0 / P1 / P2

```text
P0 = 0
P1 = 0
P2 = 1
```

P2 residual：characterization 顯示 `VOLATILITY_CONDITION`、`ORDER_BOOK_IMBALANCE` 與 `TRADE_FLOW_PRESSURE` 在現有 simulation 的 active 比率偏高，可能需要下一個明確 phase 做語意/threshold calibration、玩家呈現優先級與解釋性研究。這不是 correctness、ownership、information boundary、determinism 或 retention defect；本階段刻意不為了讓 distribution 好看而調參。

沒有發現：

```text
second OrderBook
second AccountLedger truth
price mutation without fill
private cognition leak
owner leak
future-data read
RNG source insertion
unbounded state
persistence schema contradiction
```

## 24. Final Decision

```text
PHASE_3B_1 = PASS
PUBLIC_FACT_FOUNDATION = PASS
MARKET_SIGNAL_ENGINE = PASS
INFORMATION_BOUNDARY = PASS
DETERMINISM = PASS
RETENTION = PASS
TRADE_FLOW_PRESSURE = IMPLEMENTED
LARGE_TRADE_ACTIVITY = IMPLEMENTED
PRIVATE_COGNITION_LEAK = 0
OWNER_LEAK = 0
PERSISTENCE_SCHEMA_CHANGE = NONE
FOUNDATION_REOPEN = NONE
```

本階段完成的是可驗證、bounded、deterministic、player-safe 的 public fact/signal foundation；不是正式 UI 呈現、participant activity、player inference、Goal integration 或 trading advice system。依 phase stop rule，報告完成後停止，不自動開始後續 Phase 3B、participant activity、player inference 或其他玩法擴充。

