# Phase 3B.2 — Participant Activity Signals V1 Implementation Report

## 1. Executive Summary

Phase 3B.2 已完成一個只讀、匿名、可重建的 L1 → L2 participant activity vertical slice。實際鏈路為：

```text
PublicMarketIntelligenceView (L1)
→ ParticipantActivityEngine
→ BoundedParticipantActivityState
→ ParticipantActivityView (L2)
→ FormalTradingQueryFacade.readParticipantActivity()
```

本階段沒有把 activity signal 接到 Goal、Belief、Risk、Strategy、Execution、OrderIntent、Order、Trade 或 Price，也沒有新增 actor registry、transaction attribution index、persistence 欄位或正式 UI。所有 attribution 均固定為 `UNKNOWN`。

正式結果：

```text
PHASE_3B_2 = PASS
PARTICIPANT_ACTIVITY_FOUNDATION = PASS
L1_TO_L2_BOUNDARY = PASS
PRIVATE_COGNITION_LEAK = 0
OWNER_LEAK = 0
NAMED_ACTOR_LEAK = 0
ATTRIBUTION_V1 = ANONYMOUS_ONLY
DETERMINISM = PASS
RETENTION = PASS
PERSISTENCE_SCHEMA_CHANGE = NONE
FOUNDATION_REOPEN = NONE
3B_1_REOPEN = NONE
```

3B.2 的 characterization、deterministic replay、pattern fixtures、bounded long-run 與完整 Maven regression 均通過。L1 既有訊號分布與 L2 activity 稀疏度／衝突度仍有 P2 calibration follow-up，但不構成 implementation blocker。

## 2. Source Audit

| 來源 | 審查／修改 | 邊界結論 |
|---|---|---|
| `PublicMarketIntelligenceView` | 作為唯一 L2 輸入 | detached L1 public facts，不含 live aggregate |
| `PublicMarketIntelligenceRuntime` | 重用既有 L1 runtime | 沒有建立第二個 market polling truth |
| `FormalTradingQueryFacade` | 增加 `readParticipantActivity()` 與 generation reset | 正式 query boundary；只回傳 immutable L2 view |
| `FormalTradingViewSnapshot.ParticipantView` | 未修改 | 正式 UI participant identity projection 維持原 contract |
| `TraderSnapshot` / legacy participant UI | 審查但未重用為 L2 truth | 避免把 legacy/debug 寬資料帶入新 public activity model |
| `TransactionAttribution` / actor registry | 明確排除 | 沒有 owner、actor、trader attribution |
| `OrderBook` / `AccountLedger` / `UserAccount` | 未修改 | matching/accounting ownership 不變 |
| Goal / Belief / Risk / Strategy runtime | 未修改、無 import | L2 不影響 actor cognition 或 execution |

本階段新增的主要 production classes 位於：

```text
StockMainAction.model.intelligence.activity
StockMainAction.application.intelligence.ParticipantActivityRuntime
```

## 3. L1 → L2 Architecture

正式 runtime flow：

```text
FormalTradingQueryFacade.readParticipantActivity()
→ GameSessionRuntime.withCurrentSession(...)
→ readMarketIntelligence(model)
→ SessionGeneration check
→ PublicMarketIntelligenceRuntime.read(model)
→ ParticipantActivityRuntime.read(PublicMarketIntelligenceView)
→ ParticipantActivityEngine.evaluate(view)
→ BoundedParticipantActivityState.apply(evaluation)
→ immutable ParticipantActivityView
```

`ParticipantActivityEngine` 只消費 L1 detached view；它不讀取 `StockMarketModel`、actor、account、order、transaction owner 或 private cognition。`ParticipantActivityRuntime` 只擁有 query-side、可丟棄的 bounded temporal state，不擁有 market truth。

## 4. Activity Taxonomy

V1 固定六種 typed pattern，沒有自由字串 activity type：

| Type | 主要 public evidence |
|---|---|
| `LARGE_CAPITAL_ACTIVITY` | large trade + volume surge 或 trade-flow pressure |
| `MOMENTUM_CHASING_ACTIVITY` | price trend + volume surge + 同向 trade-flow pressure |
| `ABSORPTION_ACTIVITY` | pressure + large/volume，且沒有同方向 price trend |
| `CONCENTRATED_SELLING_ACTIVITY` | sell pressure + large/volume + down trend 或 sell-side depth |
| `LIQUIDITY_PROVISION_ACTIVITY` | tight spread、非 thin、非明顯 imbalance、order book 足夠 |
| `LIQUIDITY_WITHDRAWAL_ACTIVITY` | thin book + wide spread |

候選數量受控在六種，符合本階段 6–8 種 bounded taxonomy scope。

## 5. Activity Semantics

Activity 表達「公開市場痕跡較像哪一類活動模式」，不是表達誰正在做、為什麼做或下一步一定會做什麼。

| Pattern | 正向條件 | 負向／衝突語意 |
|---|---|---|
| Large capital | large trade 與 volume/flow 至少一項 corroboration | flow/book 相反時標記 conflict，bias 可為 `MIXED` |
| Momentum chasing | trend、volume、flow 三者同向 | 任一方向不一致時不產生確定 observation |
| Absorption | pressure + size/volume，價格沒有同步同向 trend | `PRICE_TREND` insufficient 時 deferred；不宣稱 hidden absorber |
| Concentrated selling | sell pressure + size/volume + down/depth | buy-side book 衝突時標記 conflict，不強行 certainty |
| Liquidity provision | tight、balanced、非 thin | order book insufficient 時不產生活動 |
| Liquidity withdrawal | thin + wide spread | 缺少任一必要證據時保持 insufficient/deferred |

Bias 只表示 public pressure/context：`BUY_SIDE`、`SELL_SIDE`、`TWO_SIDED`、`NEUTRAL`、`MIXED` 或 `UNKNOWN`，不是 owner intent。

## 6. Evidence Composition

每個 `ParticipantActivitySignal` 只保留：

```text
activityType
bias
SignalStrength
SignalEvidenceQuality
attributionLevel
firstObservedTick / lastObservedTick / expiresTick
SignalFreshness
bounded ParticipantActivityEvidenceRef list
typed ParticipantActivityExplanationKey
```

Evidence ref 只引用既有 L1 `MarketSignalType`、bias、condition、strength、quality 與 observed tick；不保存 raw `Order`、`Transaction`、account value、actor id 或 private state。Numeric L1 evidence 不是 owner attribution，也沒有被轉成 UI sentence。

## 7. Temporal Confirmation

`BoundedParticipantActivityState` 採用簡單 bounded confirmation，而非 Goal-style lifecycle：

```text
candidate window = 3 ticks
minimum confirmation = 2 observations
same-bias confirmation required
```

單一 tick evidence 只進 candidate／deferred state，不會立即形成 current activity。兩次同 pattern、同 bias 的觀察在三 tick window 內才可 activation。不同 bias 不會被視為同一個確定活動。

## 8. Hysteresis / Expiry

實作的 bounded temporal semantics：

```text
expiry = 2 ticks after last refresh
candidate window = 3 ticks
transition history cap = 256
same semantic observation = refresh/coalesce
same tick read = cached, no re-evaluation
```

current signal 在 evidence 暫時缺失時不會立刻閃爍消失；超過 expiry 才移除。不同 semantic signal 必須重新通過 confirmation 才替換 current activity。沒有無界 history、無界 candidate map 或 wall-clock timer。

## 9. Conflict Handling

衝突 evidence 會落到下列 bounded 結果之一：

```text
conflictedTypes
MIXED bias
LOW / WEAK evidence quality
deferred type
no activity observation
```

Engine 不將互相矛盾的 trend、flow、book 證據強行合成單一確定 participant story。`conflictCounts()`、`insufficientEvidence` 與 `deferredTypes` 可供 test／future diagnostics 使用，但不會進正式玩家 UI。

## 10. ParticipantActivitySignal Model

新增 immutable `ParticipantActivitySignal` record，並由 constructor defensive-copy 所有 collection。`ParticipantActivityView` 也是 detached immutable record，包含 current activities、recent transitions、insufficient/deferred types 與 bounded history size。

`ParticipantActivityAttributionLevel` 目前只允許／實際使用 `UNKNOWN`。constructor 會將任何輸入正規化為匿名 attribution，防止 caller 以 activity signal 偽造 identity。

## 11. Player-safe Projection

正式可讀 projection 是 `ParticipantActivityView`，不包含：

```text
actor id / trader id / account id
cash / shares / portfolio
Goal / Belief / Risk / Strategy
Order / OrderIntent / Transaction owner
private explanation
```

本階段沒有修改 `TradingDesktopPanel`、Participants tab、Market Info、chart 或任何正式 UI，因此沒有把 L2 private-like data 暴露到玩家畫面。

## 12. Attribution Boundary

V1 的明確語意為：

```text
Participant activity ≠ participant identity
Participant activity ≠ transaction owner
Participant activity ≠ actor intent
```

沒有 `TransactionAttributionIndex`、沒有 owner lookup、沒有 named-agent registry lookup，也沒有以 participant name／account state 回填 signal。

## 13. UNKNOWN / PARTIAL / IDENTIFIED Design

`ParticipantAttributionLevel` 預留三段 boundary：

```text
UNKNOWN     = 僅有匿名 public pattern；Phase 3B.2 實際啟用
PARTIAL     = 未來有 bounded public correlation，但仍不能宣稱 actor identity
IDENTIFIED  = 未來有明確、產品允許的公開 identity evidence；本階段不啟用
```

本 phase 禁止將 `PARTIAL` 或 `IDENTIFIED` 當成 fallback，也禁止從 `UNKNOWN` 自動升級。任何未來 activation 必須另立 phase、information contract 與 leak audit。

## 14. Formal Query Integration

正式 route：

```java
FormalTradingQueryFacade.readParticipantActivity()
```

它重用同一個 `readMarketIntelligence(model)` L1 query result，沒有第二個 poller、timer 或 market snapshot truth。這個方法目前供 application/test boundary 使用；UI 不在本階段接線。

## 15. Generation Isolation

`FormalTradingQueryFacade` 在偵測到新的 `SessionGeneration` 時，同時 reset：

```text
PublicMarketIntelligenceRuntime
ParticipantActivityRuntime
```

因此 load／atomic publish 後不會沿用舊 session 的 candidate、current activity、transition history、hysteresis 或 expiry state。same-generation 同 tick read 使用 cache；backwards tick 會被 bounded state 拒絕。

## 16. Persistence Classification

Participant activity state 是 derived、query-side、可從新的 L1 history rebuild 的資料：

```text
PERSISTENCE_SCHEMA_CHANGE = NONE
```

沒有修改 `GameSessionSnapshot`、codec、repository、restore、atomic publish、RNG continuation 或 order sequence continuation。load 後 activity state 由新 session L1 data 重新形成。

## 17. Private Cognition Isolation

production activity classes 沒有 import 或呼叫：

```text
Goal / Belief / Risk / Strategy / OrderIntent
```

也沒有讀取 `LaoWang`、`Kevin`、`BlackShark`、`Yongsheng` 或其他 actor runtime。participant activity 不會改變任何 actor decision、goal lifecycle、risk pause 或 execution proposal。

## 18. Owner Anonymity

所有實作 signal 的 attribution 都為：

```text
ParticipantAttributionLevel.UNKNOWN
```

即使 L1 存在 trade flow pressure、large trade activity 或 order-book depth，也只代表 public market pattern，不代表某個 NPC、玩家或 institution。test fixture 也沒有注入 named owner。

## 19. Named Actor Leak Audit

完成兩層 audit：

1. `ParticipantActivityBoundaryTest` 對 activity model／runtime 的 forbidden vocabulary 進行 boundary assertion。
2. production source `rg` audit 檢查 `TransactionAttribution`、`NamedAgent`、`Goal`、`Belief`、`Risk`、`Strategy`、`OrderIntent`、`OrderBook`、`AccountLedger`、`UserAccount` 與 random/time API。

結果：

```text
PRIVATE_COGNITION_LEAK = 0
OWNER_LEAK = 0
NAMED_ACTOR_LEAK = 0
RNG / WALL_CLOCK SOURCE = 0
```

## 20. Determinism

`ParticipantActivityEngine` 是 pure deterministic evaluator；state transition 只依 source tick、L1 input 與固定 bounded constants。沒有新增：

```text
Random
ThreadLocalRandom
UUID.randomUUID
Math.random
System.currentTimeMillis
Instant.now
```

`ParticipantActivityDeterminismTest` 對固定 30-tick public evidence sequence 做 100 次 fresh-runtime replay，full `ParticipantActivityView` 序列完全一致。

## 21. Mutation Purity

engine test 驗證：

```text
evaluate(L1 view) 不改變 L1 view
evaluate 同一 input 可重複呼叫
state mutation 只發生在 query-side bounded state
返回 collection 為 immutable / defensive copy
```

`ParticipantActivityRuntimeTest` 同時驗證 same-tick cache、reset 與 candidate-to-current transition；activity layer 沒有直接 mutation market/account/order state 的入口。

## 22. Bounded State

bounded proof：

```text
每個 activity type 最多保留 3 tick candidate window
transition history 最多 256
current map 以 enum key bounded
expiry 由 tick 計算，不依 wall clock
```

完整 characterization 中 `maxHistory=256`，1500／5000／10000 horizons 沒有無界成長。`maxCurrent` 觀測最高為 4，且由固定六種 type map 受控。

## 23. Pattern Fixtures

`ParticipantActivityEngineTest` 與 `ParticipantActivityBoundaryTest` 覆蓋：

| Fixture | 驗證 |
|---|---|
| A | large capital activity 的 large trade + corroboration |
| B | momentum chasing 的 trend + volume + flow 同向 |
| C | concentrated selling 的 sell pressure + size/depth |
| D | liquidity provision 的 tight/balanced book |
| E | liquidity withdrawal 的 thin + wide book |
| F | insufficient/conflicting evidence 不形成 forced certainty |
| Temporal | candidate 需 2/3 confirmation、expiry、coalescing、generation reset |
| Absorption | limited price move + pressure + size/volume，且不宣稱 hidden owner |

## 24. Absorption Characterization

Absorption 使用可觀察語意：有 pressure 與 large/volume，但沒有同方向 price trend；若 trend evidence 明確不足，會 deferred，而不是補猜價格結果。bias 表示 observed pressure side，不表示「某個大戶正在吸收」。

在 characterization 中，`ABSORPTION_ACTIVITY` 是最常見且最穩定的 coherent bounded pattern；這與 fixture 的公開 flow／volume 組合有關，不是 acceptance performance gate。Large capital 亦出現較高 conflict，momentum 在多數 seed 為 conflict-heavy；均已保留為 P2 calibration evidence。

## 25. Long-run Characterization Matrix

執行 matrix：

```text
42 × 1500
1001 × 1500
20260911 × 1500
987654 × 1500
987654 × 5000
987654 × 10000
```

觀測摘要如下；數字為 `active activity samples / 1000 ticks`，僅作 characterization：

| Seed / horizon | Active / 1000 | Max current | Max history | 主要觀察 |
|---|---:|---:|---:|---|
| 42 / 1500 | 752.0 | 3 | 256 | absorption dominant；large/momentum conflict |
| 1001 / 1500 | 704.7 | 3 | 256 | absorption dominant；provision sparse |
| 20260911 / 1500 | 789.3 | 4 | 256 | conflict-heavy large/momentum |
| 987654 / 1500 | 673.3 | 3 | 256 | absorption/coherent bounded |
| 987654 / 5000 | 628.8 | 3 | 256 | bounded，withdrawal absent |
| 987654 / 10000 | 719.8 | 3 | 256 | bounded，long-run deterministic |

各 type 的 candidate／activation／expiry／coalescing／conflict counters 已輸出至 `target/phase-3b-2-participant-activity-characterization.txt`。沒有以 activity frequency 設定硬性 pass gate。

## 26. Gameplay Value Review

本 vertical slice 提供未來玩家可理解的 public hypothesis layer：

```text
市場痕跡比較像大額資金活動？
比較像追價？
比較像賣壓集中？
流動性正在提供還是撤出？
```

它不提供「誰做的」、不提供「一定會漲跌」、不產生買賣建議，也不直接影響玩家或 NPC 行為。這符合以 market traces 推理 participant activity、但維持情報不完備的產品方向。

## 27. 3B.1 P2 Interaction

Phase 3B.1 的部分 L1 active ratio／liquidity sparse 分布仍可在 characterization 中觀察到；3B.2 沒有藉由降低 threshold 或改寫 L1 semantics 來美化結果。

本階段記錄的 P2：

```text
L1 某些 signal 組合仍偏密集，造成 absorption/large activity 交疊
liquidity withdrawal 在正式 long-run seed 中稀疏或未出現
momentum 與 large activity 的 conflict ratio 偏高
```

這些是後續 calibration／產品呈現議題，不是 L1 ownership、information boundary 或 L2 correctness defect；`3B_1_REOPEN = NONE`。

## 28. Performance

engine 使用 enum map、bounded deque 與 immutable projection，沒有新增 scheduler、background worker 或每 tick 無界掃描。定向 test 組合 14 tests 通過；characterization 16,000 ticks（4×1500 + 5000 + 10000）完成，未發現 memory growth 或 state cap violation。

正式 acceptance 以 deterministic、bounded、no-leak 與 full regression 為主，不以毫秒數或 activity count 作 gameplay performance gate。

## 29. Regression

定向測試：

```text
ParticipantActivityEngineTest       6 tests, 0 failures
ParticipantActivityBoundaryTest     2 tests, 0 failures
ParticipantActivityRuntimeTest      5 tests, 0 failures
ParticipantActivityDeterminismTest  1 test,  0 failures
```

Characterization：

```text
ParticipantActivityCharacterizationTest  1 test, 0 failures
```

完整驗證：

```text
mvn -q test                 PASS — 642 tests, 0 failures, 0 errors, 2 skipped
mvn -q -DskipTests compile  PASS
git diff --check            PASS
```

既有 UI、persistence、RNG、OrderSequence、Kevin、Black Shark、Yongsheng、Lao Wang 與 core regression 均在完整 suite 中通過。`git diff --check` 顯示的是既有 Windows line-ending conversion warning，沒有 whitespace failure。

## 30. P0 / P1 / P2

| Severity | 結果 |
|---|---|
| P0 | 0；沒有改變 matching、accounting、price、persistence 或 actor ownership |
| P1 | 0；沒有 private cognition leak、owner attribution、第二 truth 或 nondeterminism |
| P2 | 有；L1 activity density、absorption overlap、withdrawal sparsity、conflict calibration 需後續觀察 |

P2 不阻擋本階段完成；沒有修改 frozen foundation 來繞過問題，也沒有開始 Phase 3B.3。

## 31. Final Decision

```text
PHASE_3B_2 = PASS
PARTICIPANT_ACTIVITY_FOUNDATION = PASS
L1_TO_L2_BOUNDARY = PASS
PRIVATE_COGNITION_LEAK = 0
OWNER_LEAK = 0
NAMED_ACTOR_LEAK = 0
ATTRIBUTION_V1 = ANONYMOUS_ONLY
DETERMINISM = PASS
RETENTION = PASS
PERSISTENCE_SCHEMA_CHANGE = NONE
FOUNDATION_REOPEN = NONE
3B_1_REOPEN = NONE
READY_FOR_PHASE_3B_3 = YES
PHASE_3B_3 = NOT_STARTED
```

本報告完成後停止。下一階段若要開始，應另行執行 Phase 3B.3 的產品／企劃 scope review；本 phase 不自動啟動任何 actor attribution、participant inference、Goal、Memory、Relationship、Attention 或其他玩法 migration。
