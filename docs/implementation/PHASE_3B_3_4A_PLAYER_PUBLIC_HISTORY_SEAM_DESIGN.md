# PHASE 3B.3.4A — Player-Public Transition History Seam

## Architecture & Semantic Impact Audit

> 本文件只記錄 Phase 3B.3.4A 的 architecture／semantic impact audit 與 test-side characterization。
> 本 phase 沒有 production implementation，沒有建立 PresentationTimeline 或 player-public transition journal，
> 沒有修改 Phase 3B.1、Phase 3B.2、Persistence V1 或 Phase 3B.3.4 production behavior。

## 1. Executive result

### Phase decision

`PASS_DESIGN`

本 phase 已完成：

- current code-level ownership map；
- Formal query 的 derived-state side-effect audit；
- L1／L2 engine 與 bounded state 的 cadence sensitivity audit；
- Mode A／Mode B 的 required seed／horizon characterization；
- Option A／B／C 比較；
- 建議的 simulation-owned player-public history seam、immutable record、cursor、bounded retention、generation 與 persistence classification；
- implementation gate 與必須保留的 information boundary。

目前 production 的 fast-forward observability gap 仍存在，因本 phase 明確禁止 production implementation。因此本文件的
`PASS_DESIGN` 不代表 `Phase 3B.3.4` 已恢復，也不代表 PresentationTimeline 已可使用。

### Recommendation

建議採用 **Option C：simulation-owned player-public intelligence journal using existing engines without changing their public
signal／activity definitions**。

這個選項保留 Phase 3B.1／3B.2 的 signal vocabulary、direction／strength mapping、expiry constants、L2 confirmation
contract 與 information boundary；但**不會保留目前 query cadence 所造成的 operational output 完全相同**。實作前必須把
「L1／L2 的 evaluation ownership 從 Formal query 移至 simulation tick」明確列為 execution ownership／cadence contract
的 controlled change，並在下一個 implementation phase 取得對應的 architecture／phase sign-off。

## 2. Scope and non-goals

### 本 phase 已執行

- 讀取並對照 `StockMarketModel`、`GameSessionRuntime`、public intelligence application runtime、L1／L2 engine／bounded
  state、Formal query facade、workspace projection 與既有 boundary／characterization tests。
- 建立純 test-side 的
  `StockMainAction.application.intelligence.PublicIntelligenceCadenceImpactCharacterizationTest`。
- 以固定 seed、固定 Clock、相同 simulation prefix，比較目前 query cadence surrogate 與 every-simulation-tick cadence。
- 驗證兩種 mode 的 authoritative public market history fingerprint 相同，並量測 L1／L2 output 的預期差異。

### 明確沒有執行

- 沒有修改任何 production Java source。
- 沒有把 L1／L2 engine 接到 simulation tick。
- 沒有建立 `PresentationTimeline`、`PlayerPublicTransitionJournal` 或等價 production class。
- 沒有修改 `OrderBook`、`AccountLedger`、`UserAccount`、price／fill semantics、RNG、event scheduling 或 persistence snapshot。
- 沒有修改 Phase 3B.1／3B.2 的 signal／activity definition。
- 沒有 resume Phase 3B.3.4，也沒有開始 Phase 3B.4。

## 3. Current code-level ownership map

| 元件 | 目前 caller／入口 | 執行時機與 thread | 目前擁有的 mutable state | Calling frequency 對行為的影響 |
|---|---|---|---|---|
| `GameSessionRuntime`／`StockMarketModel.runSimulationTick()` | `GameSessionRuntime.runSimulationTick()` 將一次完整 tick 路由到 model；root scheduler 使用 `game-session-simulation`。model 另保留 legacy scheduler compatibility。 | simulation scheduler thread 或 deterministic test caller；`GameSessionRuntime` lifecycle lock 內再取得 model lifecycle lock；`StockMarketModel.timeStep` 在 tick 開始遞增。 | authoritative market、order、transaction、account interaction 與 actor runtime 所需的 simulation state；`StockMarketModel` 在 settlement 與 analyzer 完成後進入 snapshot boundary。 | 這是唯一 simulation tick authority。沒有 query 才推進 tick；tick frequency 是所有 public observation 的時間基準。 |
| `PublicMarketFactProvider` | `PublicMarketIntelligenceRuntime.read(model)` 透過 `FormalTradingQueryFacade` 呼叫；不是 simulation scheduler caller。 | 目前是 Formal query worker，在 `withCurrentSession`／model lifecycle boundary 內讀取。 | `cachedTick`、`cachedFrame`、`depthHistory`；`PublicMarketFactFrame.MAX_HISTORY = 64`。 | 是 cadence-sensitive。相同 tick 會 cache；只有被 query 的 tick 會 append depth sample，因而改變後續 order-book depth baseline。 |
| `PublicMarketIntelligenceRuntime` | `FormalTradingQueryFacade.readMarketIntelligence(model)` 呼叫。 | 目前 query worker；沒有自己的 scheduler。 | L1 `PublicMarketSignalEngine`、`BoundedMarketSignalState`、`lastEvaluatedTick`、`lastView` 與 provider。 | 是 cadence-sensitive。只在 query tick evaluate／apply；同 tick coalesce，tick 倒退則 reset。activation、expiry、transition、retention 與 type distribution 都因此依賴 query cadence。 |
| `PublicMarketSignalEngine` | 由 `PublicMarketIntelligenceRuntime` 呼叫 `evaluate(frame)`。 | 沿用 caller thread；目前是 query worker。 | engine 本身沒有以 query 次數保存 L1 lifecycle 的 mutable state；輸出由 detached public frame 決定。 | 對固定 frame 是 deterministic function；但 frame 的 `depthHistory` 與 observation sample 由 provider cadence 決定，因此整體 public output 仍 cadence-sensitive。 |
| `BoundedMarketSignalState` | `PublicMarketIntelligenceRuntime` 在 engine evaluation 後呼叫 `apply(evaluation)`，再呼叫 `view(tick)`。 | query worker。 | current signal map、最多 256 筆 transition history、coalesced／expired counters。 | 高度 cadence-sensitive。expiry 使用 observed tick、same semantic signal 會 refresh／coalesce、不同 observed signal 才新增 transition；skip tick 時不會執行這些 state transition。 |
| `ParticipantActivityEngine` | `ParticipantActivityRuntime.read(market)` 以 L1 `PublicMarketIntelligenceView` 呼叫 `evaluate(market)`。 | query worker；目前沒有自己的 scheduler。 | engine 本身是 deterministic L1-to-L2 evaluator，不讀 actor private state。 | cadence-sensitive。L2 的 input 是被觀察到的 L1 view；2-of-last-3 confirmation 是 evaluated observations，不是自動補齊的 simulation ticks。 |
| `BoundedParticipantActivityState` | `ParticipantActivityRuntime` 在 L2 engine evaluation 後呼叫 `apply(evaluation)`，再取得 `view(tick)`。 | query worker。 | current activity、candidate windows、`lastAppliedTick`、最多 256 筆 transition history、activation／expiry／conflict／coalesced counters。 | 高度 cadence-sensitive。`MIN_CONFIRMATIONS = 2`、`CONFIRMATION_WINDOW_TICKS = 3` 是 evaluation sample window；missing query ticks 會改變 candidate、activation、expiry 與 transition history。 |
| `FormalTradingQueryFacade` | `TradingDesktopPanel` 的 coalesced 250ms Swing refresh timer 將 query 工作放到 worker；`readWorkspace()` 透過 `GameSessionRuntime.withCurrentSession` 取得 detached projections。 | worker 讀取；回到 EDT 僅套用仍符合 binding／generation 的結果。 | L1／L2 runtime reference 與 `intelligenceGeneration`；generation 改變時 reset L1／L2 runtime。 | 目前不只是 observe。每個新的 observed tick 會觸發 L1/L2 evaluation 與 state mutation；同 tick query 由 cache／coalescing 避免重複。 |
| `FormalTradingWorkspaceView` | 由 `FormalTradingQueryFacade.readWorkspace()` 建立，交給 `TradingDesktopPanel`。 | immutable detached result；EDT 僅 render。 | 無 mutable engine state；建構時驗證 trading／L1／L2 projection 的 source tick 與 symbol 一致。 | 本身不造成 cadence；它只暴露 query runtime 目前已產生的結果，因此會繼承上游 query-bound semantics。 |

### Tick 與 lock 結論

目前沒有第二個 production simulation loop。Swing refresh timer 是 UI query timer，不是 simulation scheduler；但它間接成為
L1／L2 state advancement 的 owner。這是本 phase 要拆開的責任，而不是再增加一個 timer 或 polling loop。

## 4. Query side-effect audit

### 結果

| 問題 | 結果 | 證據與分類 |
|---|---|---|
| Formal query 是否造成 L1 evaluation？ | **YES** | `readWorkspace()` → `readMarketIntelligence()` → `PublicMarketIntelligenceRuntime.read()` → `PublicMarketSignalEngine.evaluate()`。 |
| Formal query 是否造成 L1 transition state mutation？ | **YES** | `BoundedMarketSignalState.apply()` 更新 current／transition／coalesced／expired state。 |
| Formal query 是否造成 L2 evaluation？ | **YES** | `readWorkspace()` 讀取 L1 後，`ParticipantActivityRuntime.read()` 呼叫 `ParticipantActivityEngine.evaluate()`。 |
| Formal query 是否造成 L2 transition state mutation？ | **YES** | `BoundedParticipantActivityState.apply()` 更新 candidate window、current、transition 與 counters。 |
| Formal query 是否修改 authoritative market／account／OrderBook？ | **NO** | 既有 runtime test 驗證 query 不改 model／account；本 phase 沒有發現 query bypass matching 或 accounting。 |

目前狀態應分類為：

> **application-layer derived-state side effect／query-driven public intelligence evaluation**。

這不是 `OrderBook` 或 `AccountLedger` 類型的 domain mutation，但違反理想原則：

> Query 應該只觀察已存在的 public intelligence，不應決定 public intelligence 是否存在。

因此 fast-forward 後無法補回的 transition 是架構責任問題，不是單純 UI refresh 頻率問題。

## 5. Engine call-frequency and cadence sensitivity

### L1 provider and engine

1. Provider 以 `cachedTick` 保證同 tick query 不重複 capture，但只有 query 到的 tick 才會更新 `depthHistory`。
2. L1 engine 對傳入 frame 是純 deterministic evaluator；它不會自行讀取 future，也不會因 query 呼叫直接修改 authoritative model。
3. 然而 frame 內的 order-book depth history 是 query sample history，不是完整 simulation-tick history，所以同一 authoritative market prefix 在 Mode A／Mode B 的 input frame sequence 不同。
4. `BoundedMarketSignalState` 只有在 `apply()`／`view()` 的 observed tick 上做 expiry；目前沒有獨立的 simulation-tick expiry clock。
5. L1 transition history 上限為 256；sample cadence 改變同一 retention window 內能留下的 transition 數量與去重結果。

### L2 provider and state

1. L2 engine 消費的是當下被 query 的 L1 view，而不是直接消費每一個 simulation tick 的 L1 evaluation。
2. `BoundedParticipantActivityState` 以最近 3 個 **evaluated observations** 中至少 2 次確認為 activation；`100, 101, 102` 與 `100, 103` 不是同一件事。
3. `lastAppliedTick` 只防止同 tick 重複 apply，不會為缺失 tick 補上 candidate。
4. L2 expiry 仍以 observed/evaluated tick 執行；沒有 query 的 active interval 不會留下可供事後重建的 L2 transition。
5. L2 transition history 同樣受 256 筆上限、semantic coalescing 與 sample cadence 影響。

### Cadence sensitivity summary

| 語意面向 | L1 | L2 | 判定 |
|---|---|---|---|
| activation | current signal 只在 observed frame 被 apply | 2-of-3 evaluated L1 observations | cadence-sensitive |
| expiry | `tick > expiresTick` 於 observed apply／view 執行 | 同樣只在 evaluated/apply/view 執行 | cadence-sensitive |
| transition history | skipped signals 不會被追加 | missed L1 activity 無法通過 candidate window | cadence-sensitive |
| strength／direction／state | fixed frame definition 不變；sampled depth 可改變 frame | 由 sampled L1 view 決定 | definition stable, output cadence-sensitive |
| candidate window | L1 current／coalescing state 只見 query samples | 3 evaluated observations | cadence-sensitive |
| retention | 256 transitions per observed state | 256 transitions per observed state | cadence-sensitive |
| deduplication／coalescing | semantic same observed result refreshes current | semantic same activity refreshes current | cadence-sensitive |
| determinism | fixed seed + fixed query schedule 可 replay | fixed seed + fixed query schedule 可 replay | deterministic per schedule, not schedule-invariant |

## 6. Replay comparison

### Harness contract

新增的 test-only harness：

`StockMainAction/src/test/java/StockMainAction/application/intelligence/PublicIntelligenceCadenceImpactCharacterizationTest.java`

模式定義：

- **Mode A**：目前 production query cadence 的 deterministic surrogate，固定每 2 個 simulation ticks query 一次，並保留 tick 0 初次 query。這是對目前約 200ms simulation／250ms UI refresh 的可重現 characterization surrogate，不宣稱等於每一次 native Swing worker scheduling。
- **Mode B**：每一個 simulation tick evaluate 一次，包含 tick 0 初次 query。
- 兩個 mode 使用獨立 model，固定 `Clock`、相同 seed、相同 tick horizon。
- 每次比較都先驗證 authoritative public market history fingerprint 相同，再比較 L1／L2 view 與 state metrics。
- L1 activation 是當前 view 中 signal type 從前一個觀察 view 新進入的 characterization metric；L1／L2 transition count 是整段 run 中由 runtime view 收集的 deduplicated transition set size，不把它誤稱為未來 journal 的 canonical event count。

### Required matrix result

數字格式：`Mode A / Mode B`。`common mismatch` 是相同 tick 上兩個 view 不相等的數量。

| Seed @ ticks | Queries | L1 activation | L1 expiry | L1 transitions | L2 activation | L2 expiry | L2 transitions | L1 common mismatch | L2 common mismatch | authoritative history |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 42 @ 1500 | 751 / 1501 | 269 / 329 | 332 / 389 | 909 / 1176 | 136 / 147 | 134 / 145 | 195 / 320 | 750 | 750 | equal |
| 1001 @ 1500 | 751 / 1501 | 221 / 314 | 272 / 349 | 862 / 1170 | 117 / 143 | 117 / 143 | 165 / 284 | 750 | 748 | equal |
| 20260911 @ 1500 | 751 / 1501 | 206 / 287 | 245 / 322 | 876 / 1195 | 118 / 154 | 118 / 154 | 174 / 312 | 750 | 749 | equal |
| 987654 @ 1500 | 751 / 1501 | 229 / 317 | 261 / 352 | 801 / 1102 | 108 / 146 | 106 / 144 | 152 / 281 | 750 | 727 | equal |
| 987654 @ 5000 | 2501 / 5001 | 700 / 953 | 816 / 1061 | 2530 / 3361 | 354 / 485 | 354 / 485 | 470 / 864 | 2500 | 2477 | equal |
| 987654 @ 10000 | 5001 / 10001 | 1632 / 2171 | 1857 / 2350 | 5669 / 7593 | 820 / 1060 | 820 / 1060 | 1109 / 2046 | 5000 | 4977 | equal |

### Signal type distributions

下表列出每個 type 在整段 run 被收集到的 transition set 數量；格式仍為 `Mode A / Mode B`。

| Seed @ ticks | `VOLATILITY_CONDITION` | `LIQUIDITY_THINNESS` | `TRADE_FLOW_PRESSURE` | `SPREAD_CONDITION` | `PRICE_TREND` | `LARGE_TRADE_ACTIVITY` | `ORDER_BOOK_IMBALANCE` | `VOLUME_SURGE` |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 @ 1500 | 335 / 426 | 177 / 256 | 74 / 86 | 6 / 7 | 24 / 25 | 70 / 95 | 96 / 108 | 127 / 173 |
| 1001 @ 1500 | 316 / 391 | 168 / 258 | 74 / 86 | 7 / 15 | 32 / 33 | 64 / 93 | 95 / 138 | 106 / 156 |
| 20260911 @ 1500 | 310 / 419 | 125 / 217 | 107 / 121 | 17 / 23 | 28 / 29 | 65 / 104 | 116 / 124 | 108 / 158 |
| 987654 @ 1500 | 290 / 366 | 129 / 235 | 76 / 84 | 14 / 17 | 33 / 34 | 57 / 87 | 102 / 133 | 100 / 146 |
| 987654 @ 5000 | 942 / 1159 | 471 / 738 | 203 / 225 | 26 / 37 | 106 / 108 | 183 / 292 | 289 / 345 | 310 / 457 |
| 987654 @ 10000 | 2131 / 2742 | 979 / 1452 | 543 / 607 | 96 / 142 | 179 / 183 | 422 / 651 | 596 / 735 | 723 / 1081 |

### Activity type distributions

| Seed @ ticks | `ABSORPTION_ACTIVITY` | `LARGE_CAPITAL_ACTIVITY` | `CONCENTRATED_SELLING_ACTIVITY` | `MOMENTUM_CHASING_ACTIVITY` | `LIQUIDITY_PROVISION_ACTIVITY` |
|---|---:|---:|---:|---:|---:|
| 42 @ 1500 | 126 / 195 | 68 / 115 | 1 / 7 | 0 / 2 | 0 / 1 |
| 1001 @ 1500 | 91 / 152 | 69 / 125 | 4 / 6 | 1 / 1 | 0 / 0 |
| 20260911 @ 1500 | 94 / 159 | 69 / 138 | 8 / 11 | 3 / 4 | 0 / 0 |
| 987654 @ 1500 | 83 / 148 | 61 / 121 | 6 / 9 | 1 / 2 | 1 / 1 |
| 987654 @ 5000 | 267 / 463 | 186 / 362 | 12 / 27 | 4 / 11 | 1 / 1 |
| 987654 @ 10000 | 638 / 1127 | 432 / 838 | 32 / 66 | 6 / 14 | 1 / 1 |

### Why the outputs differ

1. Mode B sees every public frame；Mode A skips half of the evaluated frames in this surrogate，因此 L1 的 active signal、expiry detection 與 transition history 不可能相同。
2. `PublicMarketFactProvider.depthHistory` 只保留已被 capture 的 depth sample；Mode B 的後續 frame 具有更密的 public depth context，會讓 L1 signal evaluation input 不同，即使 authoritative price／transaction history fingerprint 相同。
3. L1 state 的 expiry、coalescing 與 256-record retention 是依 observed tick apply；Mode A 可能在一個 query 看到 signal 已經過期，但無法知道中間是否曾發生另一個 transient signal。
4. L2 的 2-of-3 confirmation 是「被 evaluate 的 observation」而不是 simulation tick index 的自動 window；Mode B 提供更多候選與 confirmation opportunity，因此 activation／activity type／transition counts 改變。
5. L2 會消費已改變的 L1 current view；因此 L1 cadence difference 會向下游傳播，但不是第二套 L2 truth。
6. 所有六個 run 都維持 authoritative history equal，證明差異來自 public intelligence evaluation／state cadence，不是 simulation、RNG、OrderBook、account 或 price path 被 harness 改變。

## 7. Option A / B / C comparison

| 選項 | Semantic impact | Duplication／second-truth risk | Memory／determinism | Query purity | Persistence／save-load | 3B.1／3B.2 compatibility | Future 3B.4 | Complexity | 判定 |
|---|---|---|---|---|---|---|---|---|---|
| **A. Move existing L1/L2 evaluation to simulation tick** | 最大。直接把目前 query cadence semantics 改成 every-tick semantics；activation、expiry、transition、L2 candidate／confirmation、retention 與 type distribution 都會改變。 | 若完全遷移則低；若保留現有 query runtime 則會形成雙 owner／第二套 state。 | 可 bounded、deterministic；既有 256 limits 可沿用。 | 好；query 可變為純 read。 | 可維持 derived-rebuildable，不必進 snapshot。 | **不保持目前 query-cadence output exact parity**；必須 reopen execution ownership。 | 好，但 migration surface 大。 | 中～高。 | 不作為第一選擇。 |
| **B. 保留 query semantics，另建 simulation-owned public fact/event history 供事後重建** | 理論上保留 query semantics，但單純 facts／events 不足以重建目前 stateful L1/L2：還需要 query sample schedule、depth history、expiry／candidate baseline 與 deterministic replay cursor。 | 高。若另外 replay engines，容易形成另一個 evaluator；若只存 facts，則無法保證 reconstruction。 | 要存更多 raw public facts，bound 會更難定；replay deterministic 但實作複雜。 | 不改善目前 query side effect，除非再引入第二條 evaluator。 | 若要求跨 load 保留完整 replay history，容易逼迫 persistence schema 擴張。 | 可保留現況，但無法自然解決 missed transition。 | 對 timeline 的 reconstruction contract 不夠穩定。 | 高。 | 不採用。 |
| **C. Simulation-owned player-public intelligence journal，reuse existing engines** | 中度、可明確界定。保留 engine definitions／public contract，但 evaluation owner 改成 simulation tick；output cadence 會改變，需明示此 semantic impact。 | 只在 journal 成為 L1/L2 derived state 的單一 owner 時低；implementation 必須禁止 query runtime 另行 evaluate。 | immutable bounded records；不新增 RNG；固定 tick sequence 可 deterministic replay。 | 最佳；query 只讀 journal／cursor。 | `DERIVED_REBUILDABLE`；generation load 時 reset／rebuild，不改 Persistence V1。 | 保留 signal/activity definitions，但**不保持 query cadence exact parity**；需一次明確 ownership／cadence reopen。 | 最適合；PresentationTimeline 可消費 cursor，不需再讀 engine。 | 中。 | **推薦**。 |

## 8. Recommended architecture — Option C

### Proposed owner

提議新增一個明確 application／simulation seam（名稱僅為設計名稱，未在本 phase 建立）：

`SimulationOwnedPlayerPublicIntelligenceJournal`

它是 player-public derived history 的單一 owner，責任是：

1. 在既有 simulation tick 完成 authoritative settlement、public market facts 穩定後，取得該 tick 的 detached public frame。
2. 每個 simulation tick 僅執行一次既有 L1 engine 與既有 L2 engine／state transition。
3. 將 state transition 轉成 immutable、bounded、player-safe transition records。
4. 保存 current derived state 與 bounded history，但不成為 market／account／OrderBook truth。
5. 對 query facade 提供 cursor-based read；query 不再呼叫 engine，也不推進 public intelligence state。

概念 runtime flow：

```text
GameSessionRuntime / StockMarketModel simulation tick
    → public fact frame at completed tick
    → PublicMarketSignalEngine (existing definition)
    → BoundedMarketSignalState (single simulation-owned L1 state)
    → ParticipantActivityEngine (existing definition)
    → BoundedParticipantActivityState (single simulation-owned L2 state)
    → SimulationOwnedPlayerPublicIntelligenceJournal
    → FormalTradingQueryFacade cursor read
    → FormalTradingWorkspaceView
    → TradingDesktopPanel / later PresentationTimeline
```

實作 phase 必須同時完成 owner handoff：

- 不可讓 `PublicMarketIntelligenceRuntime` 仍在 query 內 evaluate 同一個 tick；
- 不可讓 `ParticipantActivityRuntime` 另建第二份 current／candidate／transition state；
- 既有 runtime 若需保留 compatibility API，只能成為 journal 的 read adapter，不得保留獨立 policy／state；
- query worker 與 EDT 都只能消費 immutable detached output。

### 3B.1／3B.2 semantics distinction

本建議**保留**：

- `MarketSignalType` 與既有 L1 public signal definitions；
- 既有 strength／direction／state mapping；
- L1 expiry constants 與 bounded transition policy；
- `ParticipantActivityType`、public attribution level 與既有 L2 mapping；
- 2-of-3／3-observation candidate confirmation contract；
- private cognition boundary 與 read-only public input boundary。

本建議**不保留**：

- 「只有玩家查詢到的 tick 才算一次 L1/L2 evaluation」這個目前 query-owned operational cadence；
- 由 Swing refresh／worker schedule 決定 public transition 是否被建立的行為。

因此應在 implementation gate 明文記錄：

> Option C 是「保留 signal／activity definitions、改變 evaluation ownership／cadence」；不是「current Phase 3B.1／3B.2 output exact parity」。

## 9. Immutable player-public transition record contract（design only）

以下是 implementation phase 應採用的最小欄位候選；本 phase 沒有建立 class：

```text
PlayerPublicTransitionRecord {
    generation                 // session generation
    sequence                   // monotonic per generation; query cursor identity
    layer                     // L1_MARKET_SIGNAL | L2_PARTICIPANT_ACTIVITY
    publicType                // existing typed public signal/activity enum
    transitionKind            // ACTIVATED | CHANGED | EXPIRED | REACTIVATED
    observedTick              // simulation tick which emitted this record
    startTick                 // first public observation of this transition
    endTick                   // optional; present when expiry is known
    publicDirectionOrState    // bounded public enum/value
    publicStrengthBucket      // bounded public bucket, not raw private score
    publicAttributionLevel    // existing public attribution category if applicable
    publicEvidenceKey         // bounded public evidence key/data only
}
```

設計限制：

- immutable；不保存 `Belief`、Goal、Risk、TacticalAssessment、ExecutionProposal、private Strategy、private owner、private target 或 account truth。
- `publicType` 必須是 typed public enum／bounded value，不用 private object identity。
- `publicEvidenceKey` 只能描述玩家可合法知道的 market/public activity evidence；不得把 raw engine debug string、actor private ID 或 future data 塞入。
- expiry record 應沿用既有 state 的 `tick > expiresTick` 語意，在 simulation-owned every-tick apply 中於第一個確定 expiry tick 產生；不得用 UI query 時間補造。
- coalesced refresh 不應偽造新 transition；若產品需要「仍然存在」資訊，應由 current projection 表達，不應增加無意義 journal churn。

### Deterministic identity

不使用 UUID、wall clock、object identity 或 random。建議 identity 為：

```text
transitionId = (generation, sequence)
```

其中 `sequence` 由 journal 在 simulation tick 內依固定順序配置：先處理 L1，再處理 L2；同一層內依 engine／state 提供的穩定 typed ordering。相同 seed、相同 tick input、相同 generation 下會得到相同 sequence。`generation` 防止 Session A 的 record 被 Session B 解讀。

exactly-once 規則：

1. journal 保存 `lastProducedSimulationTick`；同一 tick 的 re-entry 不再 evaluate／append。
2. tick 正常推進但沒有 transition 時，只更新 last-produced marker，不產生空 record。
3. query 只以 `(generation, sequence)` 讀取，重複使用相同 cursor 不造成 ingestion 或 engine evaluation。

## 10. Bounded retention and cursor contract

### Candidate bounded policy

以下是 implementation phase 的 candidate，尚未凍結為 production constant：

```text
MAX_RECORDS    = 512
RETENTION_TICKS = 600
drop policy    = oldest records first, while count or tick-age bound is exceeded
```

實際實作時必須先以 UI 使用情境與 long-run memory characterization 調整；不得使用無界 list。

若 oldest record 被淘汰：

- 每一個 generation 維護 bounded／monotonic `droppedCount`；
- query cursor 落在 retained earliest sequence 之前時，回傳 `historyCompleteSinceCursor = false`；
- response 必須帶 `droppedCount` 或等價明確數字，UI 必須能顯示「部分歷史已被淘汰」，不能假裝 history complete；
- cursor generation 不符時，回傳 generation reset／cursor invalidated 語意，由 facade 重新取得 current head，不得拼接兩個 session。

### Query cursor response

設計為：

```text
PlayerPublicTransitionHistoryView {
    generation
    records
    nextCursor
    historyCompleteSinceCursor
    droppedCount
    sourceTick
}

Cursor = (generation, lastSeenSequence)
```

query operation 應是純 read：

```text
readPublicTransitions(cursor X)
    → records where sequence > X.lastSeenSequence
    → nextCursor = latest returned/observed sequence
    → completeness metadata
```

不得因 query cursor read 再呼叫 L1／L2 engine、重算 expiry 或修改 current state。

## 11. New game／save／load／rebind generation semantics

| 操作 | journal／cursor 行為 |
|---|---|
| New Game | 建立新的 session generation；journal current／history／sequence 清空；舊 cursor 立即失效。 |
| Save | 不把這份 derived public history 寫入 Persistence V1；save 本身不改 journal。 |
| Load | 先依既有 detached restore／validation／atomic publish 替換 authoritative session；publish 後以新 generation 建立／清空 journal，不能把 Session A record 帶入 B。 |
| UI rebind | `FormalTradingQueryFacade` 以 runtime generation 判斷 stale binding；舊 worker 結果與舊 cursor 丟棄；新 workspace 只讀新 generation。 |
| Failed load | current session 不變，journal／generation 不變；UI 回復可用狀態，不得先清空 current session 再等待 load。 |

這樣可同時符合 atomic publish 與「No stale transition from Session A in Session B」。

## 12. Persistence classification

### Classification

`DERIVED_REBUILDABLE`

理由：

1. history record 只由 authoritative restored public market facts、既有 deterministic L1/L2 engines 與 bounded state 推導。
2. 不包含 market price、OrderBook、account、RNG、order sequence 或 actor private cognition 的新 truth。
3. 其用途是 player-facing observability，並非 simulation continuation 必需 state。
4. Load 後可以從新 generation 的 restored session 重新建立後續 public history；舊 UI history 不必被當作 gameplay truth 保存。

因此：

```text
PERSISTENCE_REOPEN_REQUIRED = NO
```

這不代表未來永遠不需要 persistence。若產品後來要求「Save → Load 後畫面必須保留 load 前完整 public transition timeline，且 cursor／sequence 跨 process 完全連續」，那會把 history 升級為 `AUTHORITATIVE_PERSISTED`，必須另開 persistence contract phase；本 phase 不做該變更。

## 13. Deterministic continuation and no second simulation

預期 Option C 的 journal pipeline：

- 不呼叫 `Random`、`ThreadLocalRandom`、`Math.random`、random UUID 或任何新 RNG source；
- 不寫 `OrderBook`、`AccountLedger`、`UserAccount`、`TransactionJournal` 或 stock price；
- 不產生 order、trade、settlement 或 event schedule；
- 不讀 future price、future event 或 actor private Goal／Belief／Risk／Strategy；
- 不改變 actor cognition；
- 在既有 simulation lifecycle lock 內讀取 detached public facts，然後只更新 public derived state／bounded records；
- 不建立 background polling、Swing timer 或第二個 simulation scheduler。

因此預期 determinism 是：

```text
same seed + same tick sequence + same public input
→ same public transition records
```

而不是：

```text
same seed + different query cadence
→ exact same public transition records
```

本 phase 的 replay harness 已證明後者目前不成立，也正是改 ownership 的理由。

## 14. Threading and performance gate

implementation phase 的建議插入點是既有 simulation tick 完成 market／settlement 後、對外 snapshot boundary 前後的明確 single point；精確順序必須由該 phase 以 code evidence 決定，不可在 query worker 補做。

必要約束：

- journal update 在既有 simulation lifecycle lock 內完成，避免同一 tick 同時有 query／publish race；
- 不在 EDT 執行 engine 或 market capture；
- query worker 只取 immutable detached history view；
- history 與 state 都 bounded，避免 10000 tick 以上 unbounded growth；
- 每 tick 的成本是固定 engine evaluation 加 bounded state update，不能建立第二輪完整 simulation；
- save/load generation publish 與 journal reset 必須使用既有 generation／binding guard；
- implementation test 必須包含 slow query、new generation publish、old result discard 與 repeated rebind。

## 15. Information boundary

Option C 的 journal input 只允許：

- public price／volume／trade flow／order-book public depth／spread 等 `PublicMarketFactFrame`；
- L1 public signal view；
- L2 public activity view；
- bounded public state。

禁止：

- NPC Goal、Belief、Risk、TacticalAssessment、ExecutionProposal、private Strategy、private Portfolio、owner／actor private ID；
- raw global account truth、future event、future price、unsettled hidden state；
- 為了讓 UI 看起來豐富而把 internal diagnostics 直接塞進 record。

required implementation test concept：

```text
same public market history
+ different private NPC Goal / Belief / Strategy / Risk / owner state
→ exact same player-public transition records
```

本 phase 既有 `PublicMarketIntelligenceBoundaryTest` 與 `ParticipantActivityBoundaryTest` 均通過；audit 未發現 private cognition leak。

## 16. Tests and evidence

### New test-side characterization

```text
mvn -q "-Dtest=StockMainAction.application.intelligence.PublicIntelligenceCadenceImpactCharacterizationTest" test
```

結果：

```text
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
```

### Intelligence／boundary regression

```text
mvn -q "-Dtest=StockMainAction.application.intelligence.PublicMarketIntelligenceRuntimeTest,StockMainAction.application.intelligence.ParticipantActivityRuntimeTest,StockMainAction.application.intelligence.PublicMarketIntelligenceCharacterizationTest,StockMainAction.application.intelligence.ParticipantActivityCharacterizationTest,StockMainAction.model.intelligence.PublicMarketIntelligenceBoundaryTest,StockMainAction.model.intelligence.activity.ParticipantActivityBoundaryTest,StockMainAction.application.intelligence.PublicIntelligenceCadenceImpactCharacterizationTest" test
```

結果：

```text
Tests run: 17, Failures: 0, Errors: 0, Skipped: 0
```

證明範圍：

- 既有 L1/L2 runtime cache／reset／read-only behavior 仍通過；
- 既有 characterization matrix 仍通過；
- public intelligence information boundary 仍通過；
- Mode A／Mode B six-run characterization 通過；
- authoritative history 在兩種 cadence 間相同，但 L1/L2 public output 差異可觀察。

### Repository final checks

本 phase 新增一個 test-side characterization test，因此完整 test count 比先前 baseline 增加一個：

```text
mvn -q test
Tests run: 687, Failures: 0, Errors: 0, Skipped: 4

mvn -q -DskipTests compile
PASS

git diff --check
PASS
```

`git diff --check` 只有既有 dirty worktree 的 LF／CRLF conversion warnings，沒有 whitespace error。

## 17. Risks and implementation gate

### 必須在 implementation phase 先處理

1. **Ownership handoff risk**：不能同時保留 query runtime evaluator 與 simulation-owned evaluator。這是最重要的 dual-owner gate。
2. **Cadence semantic change**：Option C 不等於 current query cadence exact parity；需把 3B.1／3B.2 的 execution ownership／cadence contract 重新明示，但不重寫 signal definitions。
3. **Expiry event semantics**：現有 state 是 observed-tick expiry；every-tick seam 必須明確在 `expiresTick + 1` 的 simulation evaluation 產生 deterministic expiry record。
4. **Provider depth history**：`PublicMarketFactProvider.depthHistory` 必須移至 journal-owned observation context，否則 query 仍會改變 input frame。
5. **Cursor／generation handoff**：load／new game／rebind 時，舊 generation cursor 與 worker result 必須不可見。
6. **Retention visibility**：history 被淘汰時必須回報 completeness／dropped count，不能 silently truncate。
7. **Performance**：every-tick evaluation 必須以 bounded state 執行，不能引入第二個 polling／simulation loop。
8. **Native cadence gap**：本 phase 的 Mode A 是固定 stride surrogate，不是 native Windows Swing worker scheduling 的完整測量；這是 P2 characterization limitation，應在 implementation／native acceptance phase 補測。

### Implementation acceptance criteria

下一個 implementation phase 至少必須證明：

- one simulation tick → at most one L1 evaluation、one L2 evaluation、one journal production；
- Formal query 不再呼叫 engine 或推進 L1/L2 transition state；
- cursor read idempotent；
- record immutable、player-safe、bounded；
- no second OrderBook／Account／simulation／signal definition；
- no private cognition leak；
- New Game／Load／rebind generation isolation；
- Save／Load 不改 Persistence V1 semantics；
- same seed same tick sequence deterministic；
- existing Phase 3B.1／3B.2 definition tests remain meaningful，並新增 cadence migration expected-delta characterization；
- 在完成上述 implementation 前，不得 resume Phase 3B.3.4 presentation work。

## 18. Finding classification

```text
P0 = 0
P1 = 1  (inherited production fast-forward observability gap; intentionally not fixed in this audit-only phase)
P2 = 1  (Mode A is a fixed cadence surrogate, not a native Swing scheduling measurement)
```

P1 是 Phase 3B.3.4 既有 blocker，不是本 phase 新增的 production regression；本 phase 的 design result 已將修正路徑收斂至
Option C，但沒有假裝 audit 已完成修復。

## 19. Final status fields

```text
PHASE_3B_3_4A = PASS_DESIGN

CURRENT_QUERY_CAUSES_L1_EVALUATION = YES

CURRENT_QUERY_CAUSES_L2_EVALUATION = YES

QUERY_CADENCE_AFFECTS_PUBLIC_OUTPUT = YES

EVERY_TICK_EVALUATION_CHANGES_L1_OUTPUT = YES

EVERY_TICK_EVALUATION_CHANGES_L2_OUTPUT = YES

RECOMMENDED_OPTION = C

PUBLIC_HISTORY_OWNERSHIP = SimulationOwnedPlayerPublicIntelligenceJournal

QUERY_CURSOR_CONTRACT = READY

PRIVATE_COGNITION_LEAK = 0

SECOND_TRUTH = NONE

SECOND_SIMULATION_LOOP = NONE

PERSISTENCE_CLASSIFICATION = DERIVED_REBUILDABLE

PERSISTENCE_REOPEN_REQUIRED = NO

FOUNDATION_REOPEN_REQUIRED = NO

P0 = 0

P1 = 1

P2 = 1

READY_FOR_3B_3_4A_IMPLEMENTATION = YES

READY_TO_RESUME_3B_3_4 = NO

READY_FOR_PHASE_3B_4 = NO
```

## 20. Stop rule

本 phase 在 design／audit／characterization 完成後停止。不得自行：

- 實作 public transition journal；
- 修改 production L1/L2 ownership；
- 修改 3B.1／3B.2；
- 修改 Persistence；
- resume PresentationTimeline；
- 開始 Phase 3B.4。
