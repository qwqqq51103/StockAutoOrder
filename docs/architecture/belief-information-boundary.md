# Phase 2C.1 — Belief Information Boundary

日期：2026-09-13  
狀態：**BOUNDARY DEFINED / LAO_WANG OBSERVE-ONLY ADAPTER IMPLEMENTED**

本文件定義 actor 在形成 Belief 前可以看到什麼，以及哪些 repository truth 必須被隔離。Phase2C.2 已以 Lao Wang adapter/runtime 實作第一個 observe-only projection；Career／Sandbox UI 仍不讀 private Belief。

## 1. Three-layer boundary

~~~text
Layer 0 — Domain truth
  StockMarketModel / OrderBook / UserAccount / AccountLedger / actual event state
        │  only through scoped adapter
        ▼
Layer 1 — ActorObservation
  public projections + own projections + explicitly permitted derived facts
        │
        ▼
Layer 2 — Actor-private intelligence
  Evidence -> ActorBeliefState -> BeliefView
~~~

Layer 0 不可被 Belief engine、Goal policy 或正式 UI 直接持有。Layer 2 不可反向寫入 Layer 0；真正的 order／price／settlement 仍只能沿既有 execution gateway 回到 OrderBook。

## 2. Allowed observation matrix

| Input | Actor 可取得的 projection | 可否進 Belief | 限制 |
|---|---|---:|---|
| 公開市場價格／成交 | current price、public tape、volume、時間序列摘要 | 是 | 只能是已發生的 market observation |
| 公開深度 | aggregated bid／ask depth、best quote、spread、imbalance | 是 | 不含他人 order id、Trader object 或未公開 owner |
| 技術指標 | SMA、RSI、MACD、VWAP 等 derived values | 是 | 標示 derived；不是 market truth 或正確方向 |
| 公開事件 | actor 實際被送達的 public event/news projection | 是 | 需有 visibility／delivery／reliability metadata |
| 自己帳戶 | own cash、available cash、settled holdings、average cost、own fill | 是 | 只能 own account projection |
| 自己掛單 | own order status、remaining、side、price、age | 是 | 必須由 owner-filtered projection 產生 |
| 他人已成交行為 | 只有公開 tape／aggregate flow | 是 | 不可反推出未送出的 order 或真實持倉 |
| 其他 actor identity | 只有產品明確公開的 stable identity／公開行為 | 條件式 | display name 不等於 private portfolio |
| Event truth | raw role-specific Effect、未公開 intensity／target | 否 | 必須先轉 PublicEvent／News |
| 全部 OrderBook | OrderBook.snapshot() 的所有 order／trader type | 否 | 此 API 不是 actor-safe observation |
| 其他 account／portfolio | cash、holdings、frozen assets、average cost | 否 | 永遠不可進 Career Belief input |
| 其他 actor Goal／Belief／Memory | 全部 | 否 | actor-private |
| 未來 tick／未發生 event | 全部 | 否 | 不可使用 future truth |

## 3. Current class audit and required adapter

### 3.1 MarketSnapshot

目前 MarketSnapshot 同時帶有 public market fields 與 own account fields（例如 available funds/stocks、total funds/stocks、average cost、open order count）。它適合作為既有 execution context 的 immutable input，但不是 Belief 的通用 public observation。

Phase2C.2 必須以 adapter 或拆分 projection 方式建立：

- PublicMarketObservation：price、indicators、spread、public aggregated depth、public flow。
- OwnAccountObservation：該 actor 的 account snapshot projection。
- OwnOrderObservation：owner-filtered open order projection。
- DerivedMarketObservation：由允許的 public input 計算，明確標示 derived。

不得把同一個含私有欄位的 MarketSnapshot 直接 broadcast 給所有 actor 的 Belief engine。

### 3.2 OrderBook

OrderBook 是唯一 matching engine。它可以提供 top quote／volume 等 public aggregate；但 snapshot() 含 order identity、trader type 等欄位，不能直接成為 actor observation。Future PublicOrderBookObservation 必須：

- 只提供產品規則允許的 aggregate level／volume／best quote；
- own order 另由 owner-filtered projection 提供；
- 不暴露其他 actor 的 order id、object identity、unsubmitted order、account link；
- 不做第二套 matching 或 order state。

### 3.3 Event / News

目前 StockMarketModel.getEventEffect(...) 將 MarketEventDefinition.Effect 依 role／actor 傳入 runtime。這是既有 event execution input，不是完整 public News domain。Belief adapter 不得把 raw effect 當作所有 actor 都知道的真相。

Phase2C.2 先建立 PublicEventObservation／delivery projection seam，至少帶：

~~~text
(eventKey, publicLabel, deliveredToActor, observedTick, visibility, bounded impact summary)
~~~

raw event impact、future event、未送達的 news、global catalog truth 留在 Layer 0。Event refactor 不在 Phase2C.1 實作，但這個 boundary 是 Belief implementation 的 P1 prerequisite。

## 4. ObservationAdapter contract

未來 adapter 形狀應接近：

~~~text
ActorObservation observe(
    ActorIdentity observer,
    PublicMarketSource publicMarket,
    OwnAccountSource ownAccount,
    OwnOrderSource ownOrders,
    PublicEventSource publicEvents,
    long tick
)
~~~

adapter 只能輸出 immutable projection；不能把 source reference、model reference 或 mutable callback 放進 observation。它必須：

1. 確認 observerActorId stable 且與 own account／own order projection 對應。
2. 在同一 tick 固定觀察 cut，避免 extractor 看到跨 tick 混合狀態。
3. 把 absent／not delivered／not observable 保留成 unknown，而不是填入 0 或全局真值。
4. 保留 observed tick、phase、source category 與 derived marker。
5. 以 deterministic ordering 輸出 facts，不讓 HashMap ordering 改變 evidence。

## 5. Formal UI / Career / Sandbox

### 5.1 Career UI

正式 Career UI 可以顯示公開 market data、玩家自己的資料、公開事件／成交與經過產品規則裁切的 intelligence clue；不得顯示：

- NPC 真實 Goal、Strategy、Belief、confidence、evidence source、Memory、Relationship；
- 尚未送出的 order、其他 actor private portfolio、raw ActorBeliefState；
- debug truth comparator 或「這個 belief 是否正確」的 omniscient verdict。

### 5.2 Sandbox / Debug

Sandbox／debug 可在明確 mode gate 下提供 BeliefDiagnosticSnapshot 與 truth comparator，但 comparator：

- 只讀取明確允許的 test／debug truth adapter；
- 不被 production ActorBeliefEngine constructor、Goal policy 或 UI model 依賴；
- 只回傳 redacted diff、proposition key、observed tick、bounded status；
- 不修改 belief、market、order、account 或 RNG；
- 不進入 Career projection，也不能被一般快捷操作呼叫。

## 6. Actor-to-actor visibility

具名 actor 的 stable identity 可被作為 subject，並不代表該 actor 的 private state 可見。例如老王可以因公開成交流或公開 identity clue 對 Kevin 形成 NAMED_ACTOR proposition，但不能讀 Kevin 的 Goal、settled portfolio 以外的 private state、未送出 order 或 Belief。

未來若產品決定公開某些 institutional identity，需新增明確 PublicActorIdentityFact 與 visibility policy；不得因 OrderBook 內部含有 trader type 就自動公開。

## 7. Boundary acceptance tests

Phase2C.2 implementation gate 應至少證明：

- adapter 不返回 StockMarketModel、OrderBook、UserAccount 或 Trader reference；
- actor A 的 observation 不含 actor B 的 private account／order；
- raw OrderBook.snapshot() 不能被直接當成 public observation；
- event 未送達 actor 時不會在其 evidence 中出現；
- 同一 public observation 可對不同 actor 產生不同 evidence；
- BeliefView／diagnostics 不會進正式 UI model 或 Career save；
- observation adapter 是 read-only，不能變更 price、order、cash、holdings 或 settlement。

## 8. Phase2C.2 verified boundary

`ActorObservationAdapter.fromRetailSnapshot(...)` 是目前唯一把既有 `MarketSnapshot`、`AccountSnapshot`、owner-filtered `Order` copies 與 public event label 轉成 `ActorObservation` 的 seam。輸出只保留 primitive/immutable projection；`ActorObservation` 的欄位沒有 `StockMarketModel`、`OrderBook`、`UserAccount`、`Trader`、`Order` 或 callback reference。

Lao Wang 的 Belief extractor 只使用 public market、aggregate quote/depth、derived spread/imbalance、public event label 與下一 tick delivery 的 own execution projection。它不接收其他 actor 的 account/order、raw `OrderBook.snapshot()`、event `Impact`、未送達事件、future event 或 private Goal/Strategy/Risk。
