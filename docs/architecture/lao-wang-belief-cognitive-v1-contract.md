# Lao Wang Belief Cognitive V1 Contract

日期：2026-09-13  
狀態：**ACCEPT_COGNITIVE_V1 / OBSERVE_ONLY；GOAL_AWARE NOT ACTIVATED**  
適用角色：`actor.lao_wang`（legacy `RetailInvestor3`、`CONTRARIAN`、retail index 2）

## 1. Contract purpose

本文件是 Phase2C.3 characterization 後凍結的老王 V1 cognitive contract。它凍結
「老王如何從有限公開觀察形成目前 belief」的 domain 語意，不凍結任何
Belief → Goal、Belief → Tactical、Belief → Risk 或 Belief → OrderIntent 的行為映射。

本 contract 的接受條件是：belief 能形成、能衰減、可以在反證下修正、可以產生錯誤判斷，且
bounded、deterministic、沒有真值／未來資料洩漏，也不改變 OBSERVE_ONLY 以外的市場行為。
characterization 中觀察到的 pressure saturation 與 liquidity sparsity 被保留為非阻擋的
V1 limitation；本階段不以 P&L、勝率或 hindsight alignment 做參數調優。

## 2. Actor identity and ownership

| 欄位 | 凍結值 |
|---|---|
| stable actor | `actor.lao_wang` |
| legacy trader | `RetailInvestor3` |
| existing delegate | `RetailInvestorAI`，retail index 2 |
| personality | `CONTRARIAN` |
| Belief owner | actor-local `LaoWangBeliefRuntime`／`ActorBeliefEngine` |
| account／portfolio | 沿用既有 owner；不建立第二份 |

Belief runtime 不擁有 Trader、Account、Portfolio、OrderBook 或價格；它只持有 bounded
private inference state。`OrderBook`、`UserAccount`／`AccountLedger` 與 `Stock` 的 truth
ownership 不變。

## 3. Frozen proposition vocabulary

所有 proposition 都以 `market` subject、version `v1`、穩定 qualified id 保存：

| Qualified proposition | Category | V1 cognitive meaning |
|---|---|---|
| `market.breakout_genuine.v1` | `MARKET_REGIME` | 公開價格趨勢看起來有持續突破的可能 |
| `market.breakout_exhausted.v1` | `MARKET_REGIME` | 突破／上行可能過熱、反轉或已失去延續性 |
| `market.buying_pressure_strengthening.v1` | `TRADE_FLOW` | 公開 aggregate order-book imbalance 顯示買方壓力增強 |
| `market.selling_pressure_strengthening.v1` | `TRADE_FLOW` | 公開 aggregate order-book imbalance 顯示賣方壓力增強 |
| `market.liquidity_tightening.v1` | `LIQUIDITY` | spread 變寬或 aggregate depth 變薄，執行條件變緊 |

不得因單一 signal 臨時建立新 proposition；新增 proposition 必須另立版本化 contract。

## 4. Observation and evidence boundary

唯一 production input 是 actor-scoped immutable `ActorObservation`。adapter 只提供：

- `PublicMarketObservation`：price、SMA、RSI、volatility、trend、公開 indicators、tape 摘要；
- `PublicOrderBookObservation`：best quote、aggregate bid/ask volume、有限 level projection；
- `PublicTradeFlowObservation` 與 `DerivedMarketObservation`；
- `OwnAccountObservation`、owner-filtered `OwnOrderObservation`、延遲一 tick 的
  primitive `OwnExecutionObservation`；
- 已送達的 bounded `PublicEventObservation`。

Belief route 不取得 `StockMarketModel`、`OrderBook.snapshot()`、`UserAccount`、`Trader`、
raw `Order`、其他 actor private state、未提交 order、未送達／未來 event、raw event impact
或 production truth comparator。`lastEvidence` 只在 package-local bounded diagnostics 中
保留最多 16 筆 immutable evidence；它不是 UI、Career save 或 Goal input。

## 5. Frozen extractor mapping

| Observation pattern | Evidence | Direction |
|---|---|---|
| `trend > 0.04` | `PRICE_ACTION / PUBLIC_MARKET` → breakout genuine | `SUPPORT` |
| `trend < -0.04` | `PRICE_ACTION / PUBLIC_MARKET` → breakout exhausted | `SUPPORT` |
| `trend > 0.18` 且 RSI 過熱或 volatility 高 | `PRICE_ACTION / DERIVED_PUBLIC` → breakout exhausted | `SUPPORT` |
| `orderBookImbalance > 0.18` | `ORDER_BOOK / PUBLIC_ORDER_BOOK` → buying pressure | `SUPPORT` |
| `orderBookImbalance < -0.18` | `ORDER_BOOK / PUBLIC_ORDER_BOOK` → selling pressure | `SUPPORT` |
| spread ratio ≥ 0.006 或 aggregate depth ≤ 80 | `LIQUIDITY / DERIVED_PUBLIC` → liquidity tightening | `SUPPORT` |

strength、reliability 與 freshness 全在 `[0,1]` 內並以 deterministic clamp 處理。這些
是 actor interpretation 的 bounded evidence，不是 market truth。現行 extractor 的自然
market path 產生 support evidence；`CONTRADICT` 語意由 domain engine 保留並由
synthetic characterization fixture 驗證，不得以 truth comparator 自動補出反證。

## 6. Frozen update semantics

V1 使用 deterministic bounded signed-support accumulator；private score 不對外暴露：

```text
signedEvidence = direction × strength × reliability × freshness × categoryWeight
candidate = clamp(previous + gain(direction) × signedEvidence)
delta      = clamp(delta, -maxDownDelta, +maxUpDelta)
score      = clamp(candidate, -scoreCap, +scoreCap)
confidence = abs(score)
```

目前 default policy 為：`supportGain=0.26`、`contradictionGain=0.42`、`scoreCap=1.0`、
`maxUpDelta=0.28`、`maxDownDelta=0.42`、`unknownFloor=0.10`。同 tick 只允許一次
`updateAtMostOnce`；duplicate tick 不再套用 evidence。evidence 先依 stable qualified id、
category、source、direction、provenance 排序並去重，因此不依賴 HashMap iteration order。

公開 `BeliefSnapshot` 只提供 `SUPPORT`、`OPPOSE`、`UNKNOWN`、非負 confidence、lifecycle、
tick 與 bounded provenance summary；confidence 不是正確率，也不是交易勝率。

## 7. Contradiction and revision

反證保留原 key，以較強 down gain／down delta 修正 score。普通單 tick sign conflict 若仍
在 hysteresis floor 內先回到 `UNKNOWN`，避免立即在 SUPPORT／OPPOSE 間震盪；持續或足夠強
的反證才可改變 stance。Phase2C.3 fixture 已證明：support belief 可形成、連續
contradiction 可使其離開 SUPPORT、之後無 evidence 仍可 decay。

正式 extractor 尚未把所有市場反向結果自動編成 `CONTRADICT`；這是 V1 evidence coverage
限制，不由本階段擅自新增 truth-based comparator。未來若增加 contradiction evidence，必須
從 actor 可見 public observation 產生，並重跑本 characterization gate。

## 8. Decay and lifecycle

decay 只使用 observed tick，不使用 wall-clock 或 random。default retention 多數 category
為 `0.985`；`PUBLIC_EVENT=0.94`、`PUBLIC_NEWS=0.97`、`OWN_EXECUTION=0.99`；
`STALE` 門檻為 12 ticks，`RETIRED` 門檻為 48 ticks。

| Lifecycle | 語意 |
|---|---|
| `UNKNOWN` | evidence 不足或 confidence 低於 floor |
| `ACTIVE` | 近期 evidence 足夠、可讀取 stance |
| `STALE` | 曾形成但 evidence 已過 freshness window |
| `RETIRED` | 逾期或 bounded capacity policy 淘汰；不代表反向為真 |

characterization 的 synthetic fixture 量得 confidence：`0.260000 → 0.223530`（10 ticks）
→ `0.142044`（30 ticks）→ `0.000000`（60 ticks）；正式 runs 觀察到 UNKNOWN、STALE、
RETIRED 及部分 `STALE → ACTIVE` recovery。

## 9. Capacity and diagnostics

- Belief entries ≤ 50；每 key provenance contribution ≤ 3；diagnostic trace ≤ 64。
- `lastEvidence` diagnostics ≤ 16；不保存 every-belief-every-tick production history。
- 每 actor 每 tick 最多一次 extraction/update。
- diagnostics 只作 package-local test/support evidence，不進正式 Career UI 或 save。

## 10. Runtime and tick contract

```text
tick T start
  → apply Belief mode at boundary
  → existing market / institutional activity
  → create existing MarketSnapshot
  → ActorObservationAdapter
  → deliver queued own facts from T-1
  → LaoWangBeliefExtractor
  → ActorBeliefEngine.updateAtMostOnce(T)
  → bounded diagnostics; discard read-only view
  → unchanged Lao Wang legacy / existing candidate route
  → Trader gateway → OrderBook matching
  → AccountLedger / UserAccount settlement and price mutation
  → queue own accepted/fill facts for T+1
```

同 tick 不形成 Belief → Goal recursion；Belief view 不傳入 `NamedAgentRuntime`。

## 11. Goal and execution isolation

本 contract 不定義：

- Belief → Goal creation、pause、resume、replacement；
- Belief → `TacticalAssessment`、`RiskAssessment`、`ExecutionProposal`、`OrderIntent`；
- WAIT／HOLD／REDUCE／EXIT／PANIC 等 execution semantics；
- `ExecutionUrgency`／`ExecutionStyle` 的任何新用途。

Phase2B 已凍結的 Goal／Strategy／Risk／OrderIntent path 維持原責任邊界。Phase2C.4 只能
在另立 design contract 後，以 immutable `BeliefView` 作 Goal policy input。

## 12. Determinism, rollback and invariants

- 不新增 architecture、diagnostics 或 trace random draw。
- `BELIEF_OFF` 是 default；`OBSERVE_ONLY` 是 explicit opt-in；`GOAL_AWARE` 仍被拒絕。
- OFF／OBSERVE_ONLY 的 mode 切換在 tick boundary 生效並 reset actor-private state。
- `OrderBook` 是唯一 matching engine；`UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- 價格只能由實際成交改變；Goal progress 只使用 settled holdings。
- 不新增 Trader、Account、Portfolio；`actor.kevin`、Black Shark、Yongsheng、其他 Retail 不受本 contract 影響。
- Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三種既有 rollback mode 保留。

## 13. Characterization acceptance

Phase2C.3 formal evidence：

- seeds `42/1001/20260911/987654 × 1500`：全部 exact control-pair parity；
- `987654 × 5000`：PASS；
- `987654 × 10000`：PASS；
- seed 42 × 1500 belief/evidence digest replay：PASS；
- wrong belief：formal runs OBSERVED；contradiction/revision/decay：fixture PASS；
- formal runs 無 suspicious lock-in、短窗 stance flip 或 pending diagnostic drop；
- cross-proposition effective evidence dominant source 約 `0.724576–0.820755`，未達
  `>95%` single-signal collapse；
- competing breakout propositions 只有低量 co-active interval，無 opposite stance；
- account、inventory、OrderBook、price、RNG fingerprint parity 保持。

Per-proposition non-blocking observations：`buying_pressure_strengthening` 在部分／多數
長跑 confidence saturation ≥ 50%；`liquidity_tightening` 長期 UNKNOWN ≥ 95%。這兩項被列為
V1 characterization limitation，不以 P&L 或 hindsight 調參，不阻擋本 cognitive contract
freeze，且 Phase2C.4 必須把它們當作輸入不確定性處理。

## 14. Future phase gate

本文件不授權 Phase2C.4 implementation 或 activation。下一階段若開始，只能先做
「Lao Wang Controlled Belief → Goal Contract Design」：定義哪些 immutable BeliefView 欄位
可被 Goal 讀取、如何處理 UNKNOWN／STALE／saturation／sparse evidence，以及 OFF／OBSERVE_ONLY
rollback。完成 design、adapter、information boundary 與 parity gate 後，才可另行決定是否
建立 GOAL_AWARE implementation。

