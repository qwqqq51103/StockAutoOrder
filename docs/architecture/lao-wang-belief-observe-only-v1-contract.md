# Lao Wang Belief Observe-only V1 Contract

日期：2026-09-13  
狀態：**ACCEPT_OBSERVE_ONLY / GOAL_AWARE NOT ACTIVATED**  
適用 actor：`actor.lao_wang`（legacy `RetailInvestor3`、`CONTRARIAN`）

## 1. Purpose

本文件是 Phase2C.2 第一個 production Belief slice 的 actor-scoped contract。它只允許老王從有限、immutable、已裁切的觀察形成私有 current belief；不改變老王既有 execution、Goal、Tactical、Risk、OrderIntent、OrderBook、帳務、價格或正式 UI。

## 2. Mode contract

| Mode | default | 觀察／更新 | 對交易行為 | 切換 |
|---|---:|---:|---:|---|
| `BELIEF_OFF` | 是 | 不建立 adapter、不讀取、不更新 | 完全沿既有 legacy／candidate route | tick boundary |
| `OBSERVE_ONLY` | 否 | 每個 actor tick 一次 immutable observation/update | 不影響任何 execution decision | tick boundary |
| `GOAL_AWARE` | 否 | enum 保留，但 Phase2C.2 setter 明確拒絕 | 不可啟用 | reserved |

Explicit enable 會 reset actor-private Belief state，避免隱含 resume retained state。OFF 期間不讀取 engine view；正式 Career UI 與 save 不取得 Belief state。

## 3. Observation boundary

`ActorObservationAdapter.fromRetailSnapshot(...)` 將既有 execution-shaped `MarketSnapshot` 拆成：

- `PublicMarketObservation`：price、indicators、public tape 摘要與 candle signal；
- `PublicOrderBookObservation`：best quote、aggregate volume、spread 與有限 price level；
- `PublicTradeFlowObservation`、`DerivedMarketObservation`：公開／derived flow 與 imbalance；
- `OwnAccountObservation`：自己的 available/frozen cash/stocks primitive projection；
- `OwnOrderObservation`：owner-filtered side/type/price/remaining/status，無 ID／Trader／timestamp；
- `OwnExecutionObservation`：accepted/rejected/settled fill，無 order／transaction identity；
- `PublicEventObservation`：已送達的 public label/category/bounded summary。

Belief domain 不持有 `StockMarketModel`、`OrderBook`、`UserAccount`、`Trader`、`Order` 或 mutable callback。`OrderBook.snapshot()` 不進 adapter。raw `MarketEventDefinition.Effect.Impact`、未送達／未來事件與其他 actor private state 不進 observation。

## 4. V1 proposition vocabulary

老王 extractor 目前只使用 `market` subject 和下列 versioned propositions：

| Proposition | 主要 evidence | V1 mapping |
|---|---|---|
| `market.breakout_genuine.v1` | PRICE_ACTION／public trend | positive trend 提供 bounded support |
| `market.breakout_exhausted.v1` | PRICE_ACTION／RSI／volatility／reversal | high trend + overheat 或 negative reversal 提供 bounded support |
| `market.buying_pressure_strengthening.v1` | ORDER_BOOK imbalance | positive aggregate imbalance 提供 bounded support |
| `market.selling_pressure_strengthening.v1` | ORDER_BOOK imbalance | negative aggregate imbalance 提供 bounded support |
| `market.liquidity_tightening.v1` | LIQUIDITY spread/depth | wide spread 或 shallow aggregate depth 提供 bounded support |

Indicators 是 observation/evidence source，不是 proposition truth。Extractor 不做 profit optimization、不讀 truth comparator、不建立 Goal。

## 5. Update and decay

`ActorBeliefEngine` 使用 deterministic bounded weighted update：

~~~text
signedEvidence = direction × strength × reliability × freshness × categoryWeight
candidate = clamp(previous + gain(direction) × signedEvidence)
delta = bounded(maxUpDelta / maxDownDelta)
~~~

contradiction gain 和 down delta 可以比 support 大，但仍受 cap 限制。普通單 tick 反證先回到 UNKNOWN hysteresis floor，避免 stance 震盪；重複或足夠強的反證才能跨越 bounded floor。衰減只使用 observed tick；category retention、STALE、RETIRED threshold 均由 policy 決定，不使用 universal `.99` magic rule，也不使用 Bayesian wording。

對外只提供 `BeliefSnapshot`／`BeliefRead`／`BeliefView`：`SUPPORT`、`OPPOSE`、`UNKNOWN`、conviction confidence `[0,1]`、lifecycle 與最多三個 provenance summary。engine 的 signed score 不對外暴露。

## 6. Tick and settlement contract

~~~text
tick T start
  -> apply mode at boundary
  -> create immutable public/own observation
  -> deliver queued own events from T-1
  -> one extractor/update
  -> discard BeliefView
  -> existing Lao Wang legacy or Phase2B candidate route
  -> OrderBook matching / UserAccount settlement
  -> queue own accepted/fill facts for T+1
~~~

T 的 committed fill 不在 T 重新決策；只有 T+1 pre-decision 才可作為 own execution observation。沒有同 tick Belief→Goal recursion。

## 7. Invariants and rollback

- `OrderBook` 是唯一 matching engine。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- 價格只能由實際成交改變。
- `actor.kevin`、institutional actors、其他 Retail 的 route 不受本 slice 影響。
- 不建立第二 Trader、Account、Portfolio。
- Belief 不建立／終止／pause／resume／replace Goal，不產生 Tactical/Risk/OrderIntent。
- `BELIEF_OFF`、Phase2B compatibility 與既有 Legacy／candidate path 可獨立回滾。

## 8. Evidence gate

Phase2C.2 acceptance evidence：pure domain、boundary redaction、mode timing、post-settlement next-tick、default OFF、control-pair exact parity、fixed-seed determinism、帳務／庫存 invariant，以及 `42/1001/20260911/987654 × 1500`、`987654 × 5000` support runs。Phase2C.3 characterization 與 GOAL_AWARE activation 不屬本 contract。
