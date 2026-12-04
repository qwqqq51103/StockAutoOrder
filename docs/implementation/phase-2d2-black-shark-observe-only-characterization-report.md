# Phase 2D.2 — Black Shark Observe-only Cognitive Characterization Report

日期：2026-09-14  
Actor：`actor.black_shark_capital`；legacy binding：`InstitutionalTraderAI`（Black Shark）  
Phase：`2D.2`；Decision：**ACCEPT_BLACK_SHARK_COGNITIVE_V1**  
Production default：**Black Shark LEGACY + BELIEF_OFF**

本報告只涵蓋 Black Shark 的 Observe-only Belief V1。沒有開始 Goal Shadow、GOAL_AWARE、
Memory、Relationship、Attention、Career 或其他 actor migration。

## 1. Executive Result

Phase2D.2 已把 Black Shark 接入 actor-scoped、observe-only、bounded、deterministic 的
Belief runtime。Belief 只建立 immutable `BeliefView` 與 private diagnostics，不回饋既有
Institutional decision、cadence、Risk、Execution、OrderBook 或 AccountLedger 路徑。

正式 characterization 的六組 run、same-seed replay、17 個 targeted tests 與完整 Maven
回歸均通過：

```text
formal matrix: 42/1001/20260911/987654 × 1500
soak:          987654 × 5000
stability:     987654 × 10000
full Maven:    467 tests, 0 failures, 0 errors, 2 skipped
```

五個 proposition 全部保留；`market_impact_tolerance` 由 controlled fixture 與 formal
support/contradiction evidence 決定 **ACCEPT**。認知分類為
**COHERENT_WITH_MINOR_LIMITATIONS**：部分 seed 的複合 evidence 稀疏，但不是跨 seed、
跨 horizon 的永久 UNKNOWN，也沒有 state saturation 或 architecture violation。

## 2. Baseline

修改前執行：

```text
mvn -q test
Tests run: 448, Failures: 0, Errors: 0, Skipped: 2
```

此 baseline 是 Phase2D.2 implementation 前的既有 project baseline。修改後完整 Maven
結果為 `467 / 0 / 0 / 2`，增加的 19 個測試方法全部通過。

## 3. Implementation Scope

### Production classes

新增：

- `StockMainAction.model.agent.BlackSharkBeliefRuntimeMode`
- `StockMainAction.model.agent.BlackSharkBeliefVocabulary`
- `StockMainAction.model.agent.BlackSharkBeliefUpdatePolicy`
- `StockMainAction.model.agent.BlackSharkObservationAdapter`
- `StockMainAction.model.agent.BlackSharkBeliefExtractor`
- `StockMainAction.model.agent.BlackSharkBeliefDiagnostics`
- `StockMainAction.model.agent.BlackSharkBeliefRuntime`

修改：

- `StockMainAction.model.BlackSharkRuntime`
- `StockMainAction.model.StockMarketModel`

### Test and support classes

新增 `BlackSharkBeliefCharacterizationTest`、`BlackSharkBeliefRollbackTest`、
`BlackSharkBeliefExtractorTest`、`BlackSharkBeliefInformationBoundaryTest`、
`BlackSharkBeliefRuntimeTest`、`BlackSharkBeliefWrongBeliefTest`、
`BlackSharkObservationAdapterTest` 與 `BlackSharkBeliefTestSupport`。

`BlackSharkBeliefCharacterizationTest` 合併覆蓋 parity、cross-run determinism、long-run
與 observe-only characterization；`BlackSharkBeliefExtractorTest` 覆蓋同一 observation
對不同 actor 的 interpretation boundary，等價涵蓋計畫中的分拆測試責任。

### Documentation

本 phase 追加更新：

- `docs/architecture/black-shark-cognitive-v1-design.md`
- `docs/architecture/phase-2c-roadmap.md`
- 本 implementation report。

## 4. Observation Adapter

runtime 在 Black Shark 每個 simulation tick 的既有 institutional decision 前，從
immutable `InstitutionalRuntimeInput` 建立 `ActorObservation`。輸入只包含：

- public price、SMA/RSI/volatility、candle/flow 等市場觀察；
- public aggregate order-book 的 redacted levels；
- Black Shark 自己的 account/exposure snapshot；
- Black Shark 自己的 bounded working-order summary；
- public event label。

public book 最多投影兩層，移除 owner、order id 與 timestamp；own order summary、own
execution observation 與 public event label 也各有固定上限。adapter 不產生 action、Risk、
OrderIntent 或 Order。

## 5. Information Boundary

實際資訊鏈為：

```text
InstitutionalRuntimeInput
  → BlackSharkObservationAdapter
  → ActorObservation
  → BlackSharkBeliefExtractor
  → ActorBeliefEngine
  → immutable BeliefView + private diagnostics
```

`BeliefView` 不會傳給 `BlackSharkGoalPolicyAdapter`、`NamedAgentRuntime`、
`InstitutionalExecutionStrategy` 或其他 actor。`BlackSharkRuntime` 只把既有 decision／
execution trace 與既有 OrderBook committed transaction 投影成自己的下一 tick observation。

## 6. Forbidden Inputs

以下輸入沒有進入 Black Shark Belief engine：

- future price、future event、hindsight truth；
- other actor 的 private Goal、Belief、Portfolio 或 account；
- raw global account truth；
- full/private OrderBook truth、owner identity、order id 或時間戳；
- market outcome comparator、truth correction 或額外 Random draw。

## 7. Belief Vocabulary

全部 proposition 均使用 `black_shark` namespace，並採 deterministic key：

```text
black_shark.institutional_trend_persistence.v1
black_shark.accumulation_acceptance.v1
black_shark.distribution_risk.v1
black_shark.liquidity_acceptance.v1
black_shark.market_impact_tolerance.v1
```

沒有新增 global action proposition，也沒有把 proposition key 當作 BUY/SELL 開關。

## 8. Final Proposition Set

五個候選命題全部保留。controlled fixture 至少能產生其 support、contradiction 或受
限制的 lifecycle evidence；formal run 也觀察到各命題的 active、UNKNOWN、STALE、
RETIRED 或 support/contradiction 狀態。

## 9. BeliefUpdatePolicy

Black Shark 使用 actor-specific、frozen 的 V1 policy：

| 參數 | 值 |
|---|---:|
| support gain | `0.31` |
| contradiction gain | `0.36` |
| score cap | `1.00` |
| max upward delta / downward delta | `0.24 / 0.32` |
| unknown floor | `0.12` |
| default retention | `0.988` |
| public event / news retention | `0.95 / 0.975` |
| own execution retention | `0.992` |
| stale / retired age | `16 / 64` |
| max belief entries / contributors | `8 / 3` |
| diagnostic trace capacity | `128` |

category weights 也固定在允許範圍內：`PRICE_ACTION=.95`、`TRADE_FLOW=.98`、
`ORDER_BOOK=.82`、`LIQUIDITY=.96`、`OWN_EXECUTION=.88`、`OWN_POSITION=.96`；其他已存在
category 維持 `1.0`。本 phase 沒有 grid search、P&L tuning 或 parameter reopen。

## 10. Evidence Mapping

### 10.1 Trend persistence

需要 trend、public trade flow，以及 price/SMA 或 candle alignment 的組合；單一 technical
signal 不足以形成 institutional trend persistence。

### 10.2 Accumulation acceptance

需要 public positive context、自己的 capacity 與可用 public book。own position evidence
可支持 interpretation，但不會製造 cash、shares、capacity 或任何 order。

### 10.3 Distribution risk

只有在 Black Shark 有 own exposure 且 public trend/flow 不利時形成 interpretation。它
不是 SELL signal，也不會 bypass existing strategy 或 Risk。

### 10.4 Liquidity acceptance

只使用 public/redacted spread、depth、volume 與 flow。own execution 不會被拿來冒充
public liquidity；這是本 phase 特別修正並由 boundary test 保護的責任界線。

### 10.5 Market impact tolerance

使用 public depth/spread 與 Black Shark 自己的 bounded working footprint／execution
context。own rejected execution 可以形成 contradiction；它仍只是 Belief evidence，
不會改 order quantity、price、cancel、cadence 或 Risk。

## 11. Same Observation Different Interpretation

cross-actor fixture 對同一 immutable market observation 的結果不同：Black Shark 產生
institutional trend／distribution／accumulation／liquidity interpretation，而 Lao Wang
只產生其自己的 `market.breakout_genuine.v1` 目標。這證明 actor-specific vocabulary 與
extractor 真的存在，沒有把一套 generic BUY/SELL interpretation 假裝成角色認知。

## 12. Wrong Belief

wrong-belief fixture 先讓 proposition 形成 `SUPPORT`，再以合法觀察提供相反 evidence；
結果在 tick 6 修正為 `OPPOSE`，`lastContradictedTick=6`。沒有讀取後驗 market truth，
也沒有 hindsight comparator。錯誤仍只停留在 private Belief，不會直接形成交易。

## 13. Contradiction

contradiction 由 extractor 的公開相反 evidence 與 own bounded execution context 形成，
交給共享 `ActorBeliefEngine` 更新。diagnostics 只記錄 typed、bounded metrics，不另建
第二套更新器。

## 14. UNKNOWN

沒有足夠 evidence 時為 `UNKNOWN`，不是 false、support、safe、HOLD 或 global block。
`UNKNOWN` 不會觸發 OrderIntent，也不會直接 pause Risk。formal run 的 seed-local sparse
slice 會出現高 UNKNOWN，這是 observation coverage 的 characterization 結果。

## 15. STALE

已存在但超過 fresh window 的 evidence 進入 `STALE`；它表示 freshness loss，不等於
新 contradiction，也不會被拿來產生新 action。V1 stale age 為 16 ticks。

## 16. RETIRED

超過 retired age 的 evidence 進入 `RETIRED`，保留作 bounded history／diagnostics，
但不具 active decision authority。V1 retired age 為 64 ticks。

## 17. Saturation

state capacity 與 contributors 都有硬上限。formal six-run 的最高 proposition saturation
為 liquidity `8.40%`、market impact `1.18%`，遠低於需 review 的高 saturation 情況；沒有
unbounded map、trace 或 contributor growth。

## 18. Own Execution T+1

既有 institutional execution 在當前 tick 完成後，`BlackSharkRuntime` 才把 own submission
與 committed transaction 放入 bounded queue。`BlackSharkBeliefRuntime` 在 settlement
邊界移動 queue，下一次 observation 才讀到 own execution。因此：

```text
execution/fill at T → own execution observation at T+1
```

沒有同 tick `fill → Belief update → new decision` recursion。

## 19. Exactly-once

每 actor/tick 的 observe-only path 維持：

```text
observation <= 1
Belief update <= 1
own execution observation <= 1 per queued event
diagnostic append <= 1 per trace tick
```

formal 六組 run 的 `observation/extraction/update` 都等於 horizon，
`duplicateBeliefUpdate=0`、`duplicateOwnExecutionObservation=0`。duplicate call test 也
驗證 shared engine 的 duplicate guard。

## 20. Bounded State

runtime reset／mode transition 只清理 actor-private Belief、evidence、diagnostics 與
post-settlement queue；不清理 market、account、OrderBook、RNG、tactical 或 cadence state。
V1 預設上限與 constructor 的絕對安全上限為：

```text
belief entries <= 8 by default (constructor absolute guard: 50)
contributors per key <= 3
evidence buffer <= 64
diagnostic trace <= 128
execution queue <= 128
```

constructor 也拒絕超出安全上限的 configuration。

## 21. Determinism

執行 `seed=42`、`1500 ticks` 的兩次 `OBSERVE_ONLY` replay，逐 tick 比較 world state、
BeliefView、evidence、diagnostics 與 Black Shark institutional trace，結果 exact PASS。
新增 cognition classes 的 static boundary audit 也確認沒有新增：

```text
Random / ThreadLocalRandom / Math.random / UUID.randomUUID
```

## 22. BELIEF_OFF vs OBSERVE_ONLY Parity

每一組 formal control pair 都比較：price、tick、transaction count、inventory、所有
account、OrderBook stable fields、last trade、完整 transaction history，以及 Black Shark
source evaluation／decision／intent／execution／cadence trace。六組 pair 全部 exact parity。

這是 observe-only 不改 production path 的安全證據，不是 Goal-aware 或 cognitive value
的 performance claim。

## 23. Formal Run Matrix

| run | horizon | own execution observations | final view entries | result |
|---|---:|---:|---:|---|
| seed 42 | 1500 | 148 | 2 | PASS |
| seed 1001 | 1500 | 245 | 3 | PASS |
| seed 20260911 | 1500 | 234 | 5 | PASS |
| seed 987654 | 1500 | 172 | 5 | PASS |
| seed 987654 | 5000 | 759 | 5 | PASS |
| seed 987654 | 10000 | 1392 | 5 | PASS |

所有 run 的 `maxBeliefEntries=8`、`maxContributors=3`、`traceEntries=128`，
`observation/extraction/update` 均為 horizon，duplicate counters 均為 0。

## 24. Proposition Characterization Summary

以下比例為 formal run 的 tick-level state classification（active / UNKNOWN / STALE /
RETIRED），support/contradiction 為該 run 的累積 evidence 計數：

| run | proposition | active | UNKNOWN | STALE | RETIRED | support / contradiction |
|---|---|---:|---:|---:|---:|---:|
| 42/1500 | trend | 0.0000 | 1.0000 | 0.0000 | 0.0000 | 0 / 0 |
| 42/1500 | accumulation | 0.0000 | 1.0000 | 0.0000 | 0.0000 | 0 / 0 |
| 42/1500 | distribution | 0.0000 | 1.0000 | 0.0000 | 0.0000 | 0 / 0 |
| 42/1500 | liquidity | 0.5553 | 0.0420 | 0.2993 | 0.1033 | 127 / 0 |
| 42/1500 | impact | 0.4673 | 0.0580 | 0.4087 | 0.0660 | 0 / 80 |
| 1001/1500 | trend | 0.0300 | 0.5860 | 0.0320 | 0.3520 | 17 / 0 |
| 1001/1500 | accumulation | 0.0000 | 1.0000 | 0.0000 | 0.0000 | 0 / 0 |
| 1001/1500 | distribution | 0.0000 | 1.0000 | 0.0000 | 0.0000 | 0 / 0 |
| 1001/1500 | liquidity | 0.6140 | 0.0260 | 0.2887 | 0.0713 | 174 / 0 |
| 1001/1500 | impact | 0.3653 | 0.0687 | 0.3960 | 0.1700 | 2 / 72 |
| 20260911/1500 | trend | 0.0180 | 0.1067 | 0.0640 | 0.8113 | 0 / 16 |
| 20260911/1500 | accumulation | 0.0187 | 0.1060 | 0.0640 | 0.8113 | 0 / 16 |
| 20260911/1500 | distribution | 0.0180 | 0.1067 | 0.0640 | 0.8113 | 16 / 0 |
| 20260911/1500 | liquidity | 0.6673 | 0.0360 | 0.2387 | 0.0580 | 230 / 0 |
| 20260911/1500 | impact | 0.3807 | 0.0500 | 0.3567 | 0.2127 | 1 / 78 |
| 987654/1500 | trend | 0.0293 | 0.0493 | 0.1280 | 0.7933 | 4 / 23 |
| 987654/1500 | accumulation | 0.0347 | 0.0440 | 0.1280 | 0.7933 | 6 / 23 |
| 987654/1500 | distribution | 0.0267 | 0.0520 | 0.1280 | 0.7933 | 23 / 3 |
| 987654/1500 | liquidity | 0.5053 | 0.0267 | 0.2973 | 0.1707 | 144 / 0 |
| 987654/1500 | impact | 0.3473 | 0.0427 | 0.3293 | 0.2807 | 1 / 69 |
| 987654/5000 | trend | 0.0198 | 0.0172 | 0.0576 | 0.9054 | 38 / 26 |
| 987654/5000 | accumulation | 0.0124 | 0.0148 | 0.0480 | 0.9248 | 6 / 26 |
| 987654/5000 | distribution | 0.0094 | 0.0178 | 0.0480 | 0.9248 | 26 / 3 |
| 987654/5000 | liquidity | 0.5162 | 0.0450 | 0.3034 | 0.1354 | 465 / 0 |
| 987654/5000 | impact | 0.3776 | 0.0426 | 0.3578 | 0.2220 | 12 / 233 |
| 987654/10000 | trend | 0.0127 | 0.0130 | 0.0451 | 0.9292 | 38 / 38 |
| 987654/10000 | accumulation | 0.0115 | 0.0100 | 0.0403 | 0.9382 | 6 / 45 |
| 987654/10000 | distribution | 0.0080 | 0.0128 | 0.0403 | 0.9389 | 38 / 3 |
| 987654/10000 | liquidity | 0.5618 | 0.0397 | 0.2973 | 0.1012 | 1056 / 0 |
| 987654/10000 | impact | 0.3968 | 0.0396 | 0.3444 | 0.2192 | 13 / 517 |

seed-local 的高 UNKNOWN 主要出現在 trend/accumulation/distribution 的複合條件未同時
滿足；跨 seed/horizon 可見 support、contradiction 與 active evidence，因此不判定為
permanent UNKNOWN。

## 25. 5000

`seed=987654, horizon=5000` 通過 parity、bounded state、exact-once 與 deterministic
characterization。Black Shark own execution observations 為 759；五命題均有可追蹤的
state lifecycle，最高 saturation 仍為 liquidity `3.86%`、impact `0.90%`。

## 26. 10000

`seed=987654, horizon=10000` 通過 stability run。own execution observations 為 1392；
trend/accumulation/distribution 的 aggregate evidence 沒有永久 UNKNOWN，liquidity 與
impact 持續產生 support/contradiction；最高 saturation 為 liquidity `4.55%`、impact
`1.18%`。沒有 unbounded growth、duplicate update 或 replay divergence。

## 27. Other Actor Regression

完整 `mvn -q test` 通過既有 Black Shark legacy/candidate、risk、execution、cadence、
rollback 與 parity tests，也通過 Kevin、Lao Wang、Yongsheng、其他 Retail、OrderBook、
AccountLedger、settlement、market、concurrency 與 UI tests。Observe-only wiring 只在
Black Shark actor identity 下執行；其他 actor 若受影響，只能是共同 public market 改變所
造成的合法間接效果，本 phase 沒有直接寫入其他 actor private state。

## 28. Market Impact Proposition Decision

`market_impact_tolerance`：**ACCEPT**。

理由：

1. controlled fixture 可由 public depth/spread 與 own bounded working footprint 產生
   interpretation；
2. own rejected execution 可形成 contradiction，但不會轉成 SELL、Risk 或 Order；
3. formal run 觀察到 support 與 contradiction，最高 saturation 僅 `1.18%`；
4. adapter／extractor 沒有 raw book owner/id 或他人 private order input；
5. BELIEF_OFF 與 OBSERVE_ONLY production fingerprint exact parity。

## 29. Cognitive Classification

**COHERENT_WITH_MINOR_LIMITATIONS**。

已證明：actor-specific interpretation、錯誤信念可被後續 evidence 修正、UNKNOWN／
STALE／RETIRED 語意、own execution T+1、bounded deterministic state，以及 observe-only
不改 market/account/execution 的安全邊界。限制是部分 seed 的複合 trend/accumulation/
distribution evidence 稀疏；此結果應在後續 Goal Shadow 前作為 characterization context，
不是本 phase 的 tuning authorization。

## 30. Remaining Risks

- 複合 proposition 在特定 regime／seed 可能長時間缺乏同時成立的 public evidence；
- `market_impact_tolerance` 的 impact interpretation 尚未接入 Goal，只有 observe-only
  evidence，不能推論 Goal-level value；
- own execution projection 依賴既有 institutional runtime trace 與 committed transaction
  participant semantics；未建立新的 execution truth；
- 目前 diagnostics 是 actor-private/test-visible，尚未設計正式 UI projection；
- Belief capacity、contributors、evidence、queue 與 trace 已 bounded，但未進行 persistence
  或跨日 restore；
- 沒有以 P&L、ROI、return、competition score 或 win rate 作 acceptance gate。

## 31. Phase Decision

```text
Phase2D.2 = COMPLETE
Decision   = ACCEPT_BLACK_SHARK_COGNITIVE_V1
Default    = Black Shark LEGACY + BELIEF_OFF
```

此 decision 只表示 observe-only Cognitive V1 可安全存在；不等於 Black Shark 已取得
Goal shadow 或 GOAL_AWARE 授權，也不等於 production default 應切換。

## 32. Recommended Next

下一個允許的窄範圍是 **Phase2D.3 — Black Shark Goal Shadow**，前提是另行建立並確認
Goal shadow contract。應重用本 phase 的 immutable `BeliefView`、actor-private diagnostics
與 T+1 execution observation seam；不得複製 Belief engine、直接接 OrderIntent 或跳過
Tactical/Risk。Phase2D.3 在本次執行中**未開始**。

## 33. Git Diff Summary

本 phase working tree 的變更集中於：

- 2 個既有 production Java files：`BlackSharkRuntime`、`StockMarketModel`；
- 7 個 Black Shark Belief production classes；
- 8 個 test/support files；
- Black Shark architecture、roadmap 與本 implementation report。

沒有修改 `OrderBook`、`UserAccount`、`AccountLedger`、`TransactionJournal`、price mutation
或既有 institutional Strategy/Risk/Execution implementation。沒有新增第二個 Trader、
Account、Portfolio、matching engine 或 RNG source。`git diff --check` 最終通過，工作樹中
既有 Phase2D.1 文件變更予以保留，沒有執行 reset/clean/revert。

## 34. Verification Evidence

已執行：

```text
mvn -q test
  Tests run: 467, Failures: 0, Errors: 0, Skipped: 2

mvn -q -Dtest=BlackSharkBeliefRuntimeTest,BlackSharkBeliefExtractorTest,
  BlackSharkBeliefWrongBeliefTest,BlackSharkObservationAdapterTest,
  BlackSharkBeliefInformationBoundaryTest,BlackSharkBeliefRollbackTest test
  Tests run: 17, Failures: 0, Errors: 0, Skipped: 0

mvn -q -Dtest=BlackSharkBeliefCharacterizationTest test
  Tests run: 2, Failures: 0, Errors: 0, Skipped: 0

formal matrix
  42/1001/20260911/987654 × 1500
  987654 × 5000
  987654 × 10000
  all PASS
```

本次 phase completion sequence 已執行並記錄：

```text
mvn -q -DskipTests compile
  PASS

git diff --check
  PASS
```

本報告不宣告任何 Phase2D.3、Goal Shadow、GOAL_AWARE 或後續 actor migration 已開始。
