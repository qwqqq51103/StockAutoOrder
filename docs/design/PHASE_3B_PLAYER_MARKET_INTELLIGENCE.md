# Phase 3B.0 — Player Market Intelligence Foundation Audit

## 1. 文件定位與結論摘要

本文件是 Phase 3B.0 的現況 audit 與設計基線，不是 production implementation plan，也不是新的 domain contract。它整理目前 repository 已存在的 public／observable data、actor attribution 路徑、玩家資訊邊界、可安全延伸的 market signal foundation，以及 Phase 3B.1～3B.6 的受控順序。

本階段不新增 Java production code、不新增 signal class、不修改 Swing UI、不修改 OrderBook、AccountLedger、Snapshot、Codec、Repository、RNG、Goal、Belief、Risk 或任何 NPC／市場行為。PublicMarketFact、MarketSignal、ParticipantActivitySignal、PlayerInference 在本文件中都是設計語彙，尚未宣告為正式型別。

### Phase 3B.0 決定

| 項目 | 結果 |
|---|---|
| PHASE_3B_0 | PASS_DESIGN |
| PLAYER_INFORMATION_BOUNDARY | READY；必須遵守本文件的來源與 attribution 限制 |
| PUBLIC_SIGNAL_FOUNDATION | READY；可進入受控的 3B.1 projection／signal foundation |
| PRIVATE_COGNITION_LEAK | 0；正式 player-facing projection／view 路徑的靜態 audit 未發現 |
| FOUNDATION_REOPEN | FOUNDATION_REOPEN_NONE |
| PERSISTENCE | PERSISTENCE_REOPEN_NONE；未來跨 session 的 player inference／解鎖情報仍須另做 schema review |
| 目前允許的下一步 | 只有 Phase 3B.1 的 public fact／signal foundation design-to-implementation |
| 本階段禁止 | Phase 3B.2 以後 implementation、Career、Memory、Relationship、Rumor、News expansion、Whale progression、Depth Bar、Technical Indicator expansion |

READY 的含義是「邊界與資料來源足以安全開始下一個受控 foundation phase」，不是宣告現在已經有完整的 Market Intelligence domain，也不是宣告任何訊號具有預測真值。

---

## 2. Authoritative baseline 與不可重開的核心邊界

本 audit 以以下既有契約為前提：

- Core Foundation V1 = frozen。
- Persistence V1 = frozen。
- OrderBook 是唯一 matching authority；正式成交價只能由實際撮合結果改變。
- UserAccount／AccountLedger 是唯一 writable accounting truth。
- GameSessionRuntime 是 authoritative live session root。
- FormalTradingQueryFacade 是正式 Trading Desktop 的 read boundary。
- FormalTradingCommandGateway 是正式 Trading Desktop 的 command boundary。
- GameSessionPersistenceService 是 save/load boundary。
- Career／正式玩家畫面只能接收 public market projection、玩家自己的帳務／委託／成交，以及已明確標記為 public 的 participant identity／description。
- NPC 的 Belief、Goal、GoalThesis、GoalDecision、RiskAssessment、private Strategy、Memory、Relationship、NPC portfolio、未送出 OrderIntent 與 debug truth 不得成為一般玩家資訊。

正確的 production chain 是：

~~~text
authoritative market state
  -> public read-only projection
  -> bounded deterministic signal
  -> player-facing evidence / uncertainty
  -> player inference
  -> existing player command boundary
  -> OrderBook / settlement
~~~

禁止退化成：

~~~text
NPC private runtime
  -> player intelligence
  -> automatic order

signal
  -> direct price mutation
~~~

---

## 3. Audit 方法與證據範圍

本階段以 source、既有 formal projection、belief observation primitive、架構契約、GDD 第四章、UI 與測試交叉核對。未修改 production code、測試或 persistence schema。

| 類別 | 來源 | 本次判讀 |
|---|---|---|
| Formal read boundary | StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingQueryFacade.java | 單一 session snapshot capture；可作未來 public projection 入口 |
| Formal detached aggregate | StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingViewSnapshot.java | 已有 market、candle、order book aggregate、player data、public event、participant projection |
| Formal/UI contracts | docs/architecture/formal-trading-ui-v1-contract.md、docs/architecture/UI_ARCHITECTURE_V1.md | 已明確列出可見與禁止資料 |
| Domain model | docs/architecture/domain-model.md | MarketObservation 與 MarketIntelligenceSignal 仍是 partial／未 domainized gap |
| Public primitives | model/belief/PublicMarketObservation.java、PublicOrderBookObservation.java、PublicTradeFlowObservation.java、DerivedMarketObservation.java | 有可重用 public shape，但需要 future bounded adapter |
| Market facts | StockMarketModel、MarketAnalyzer、CandlePatternTracker、OrderBook | facts 來自 fill、bounded analyzer、candle state、aggregate order book |
| Participant identity | AgentIdentity、NamedAgentAdapter、ActorIdentityResolver、ImportantActorRegistry | identity metadata 與 private trading state 分離 |
| Attribution | Transaction、TransactionAttribution、TransactionAttributionIndex、TransactionJournal | 內部可追蹤，但不是直接公開的 player intelligence contract |
| Product rules | docs/gdd/04-player-information-and-inference.md | 支援分層資訊、不完整證據、可錯誤推理與 confirmed／speculative／false |
| Formal tests | FormalTradingQueryFacadeTest 與相關 formal tests | detached、player-only、無 core live type、無 Belief／Goal／Risk 字串洩漏 |

本文件中的「目前存在」只指 source 可證明的現況；「建議」與「未來」不視為已實作。

---

## 4. 目前可用的 Public／Observable Data Inventory

### 4.1 市場價格、指標與 bounded candle

正式 facade 已可讀取 current／previous price、change、change percent、total stock volume、last trade volume、SMA、WAP、volatility、RSI、recent trend、best bid／ask、bid／ask volume，以及由 CandlePatternTracker.State 投影的 bucket／open／high／low／close／volume／closed candle。

權威性判斷：

- 價格與成交量必須回溯到 actual fill／transaction path；
- candle projection 只能讀既有 authoritative candle／analyzer state；
- UI 或 intelligence layer 不得自行重建另一份 OHLC truth；
- 指標是 bounded derived observation，不是 NPC belief，也不是未來方向保證；
- MarketAnalyzer 現有 period／尺度不能在本 phase 被重新解釋成任意長期指標。

### 4.2 Public order book

FormalTradingQueryFacade 將 OrderBook 聚合為五檔 OrderLevel，每層只有 price、volume、order count，沒有 owner。PublicOrderBookObservation 也明確排除 individual orders／owners。

可用於 future public facts 的是 aggregate depth、best bid／ask、spread、level volume；以下不得直接成為玩家情報：

- Order 的 live Trader reference；
- raw order id、sequence、account、frozen asset；
- legacy 完整 owner rows；
- 尚未成交的 NPC order；
- 任何由 owner 反推出 Goal／Strategy 的內部 truth。

因此五檔可支援 imbalance、spread、depth、liquidity signal，但不能聲稱某個已知角色正在某一檔掛單。

### 4.3 Public trade flow、成交與 Tape

現有資料包含 Transaction 的 price、volume、buyer／seller、buyerInitiated、order type、tick；bounded TransactionJournal；以及 view/chart 端 TradeTapeMetrics 的 trade count、volume、buy／sell percentage、rate、average slippage、streak。TransactionStatisticsModel 也有 bounded count、volume、amount、average price、market／limit count、buyer／seller initiated count。

這些資料分散於 core、legacy view 與 sidecar：

- TradeTapeMetrics 是 view/chart rolling metrics，不是正式 public intelligence contract；
- TransactionStatisticsModel 是 transaction view derived model；
- TransactionAttributionIndex 是 runtime-only named attribution sidecar；
- TradeExecuted 的 trader type 不等於 player 可見的 named actor activity。

所以本 phase 只列為候選來源，不宣告已有可直接供 Career 使用的 public tape domain。

### 4.4 Public events

ScenarioEventEngine.frame()／history() 已經由 formal facade 投影為 bounded PublicEvent，包含 kind、title、description、tick、phase、active。它是 public event fact 候選，但不是完整 news／source／credibility model；事件不可直接設定價格，MainView event settings／debug controls 也不是 player intelligence source。

### 4.5 Public participant identity

AgentIdentity 是 immutable public identity metadata，不含 trading state。ImportantActorRegistry 提供 stable agent id、display name、category、legacy binding、important flag、public description。Formal ParticipantView 只使用 participant id、display name、category、public description。

identity 可以告訴玩家「誰存在」，不能證明「此刻正在交易」，更不能證明 private Goal／Belief。

### 4.6 玩家自己的資料

正式 facade 另外提供玩家自己的 cash、shares、portfolio value、average cost、working orders、trades 與 counterparty label。這是 private-to-player data，不是一般 NPC public information。未來 intelligence projection 不得把 player account／order object 塞進 market-wide signal，也不得公開其他 actor 的同等欄位。

---

## 5. Participant Data Inventory 與可見性分類

### 5.1 正式 public identity

正式 ParticipantView 是目前最乾淨的 participant projection，只顯示 identity、category、public description，符合 formal UI contract。它可以作未來 Participants UI 的 identity base，但不能被誤命名為 activity、intent 或 portfolio。

### 5.2 StockMarketModel.TraderSnapshot

StockMarketModel.getTraderSnapshots() 可取得 trader type、agent id、public display name、role、available／frozen funds、available／frozen stocks、total assets、profit percentage 與 extra status。這是較寬的 participant／debug／ranking資料，不自動等於 public Career intelligence。

以下欄位屬 private／debug-sensitive：

- NPC cash、frozen cash；
- NPC shares、frozen shares；
- total assets、profit；
- extra 中的 strategy phase、execution status、institutional status 等 runtime detail。

MainView.applyPlayerUiMode 現況把相關市場參與者與噪音詳細資訊限制在 advanced／sandbox visibility，這是現況防線；future intelligence 必須靠 typed projection 維持，而不能只依賴 tab 隱藏。

| 資料 | Formal player-facing | Career intelligence | Sandbox／Debug |
|---|---:|---:|---:|
| public display name | 可 | 可 | 可 |
| public category／role | 可，須符合公開設定 | 可 | 可 |
| public description | 可 | 可 | 可 |
| NPC available／frozen cash | 不可 | 不可，除非另定 aggregate public fact | 可 |
| NPC available／frozen shares | 不可 | 不可，除非另定 aggregate public fact | 可 |
| NPC total assets／profit | 不可 | 不可作第一批 signal | 可／legacy |
| strategy／execution extra | 不可 | 不可 | 可 |

identity metadata、observed activity、inferred intent 必須分離：

~~~text
identity metadata != observed activity != inferred intent
~~~

---

## 6. Actor Attribution Trace

### 6.1 目前內部鏈

~~~text
AgentIdentity / NamedAgentAdapter
  -> existing legacy Trader
  -> Order.trader / traderAccount
  -> OrderBook matching
  -> Transaction live orders / recorded buyer-seller names
  -> TransactionAttribution sidecar
  -> bounded TransactionJournal / model listeners
~~~

責任分工：

- AgentIdentity 只保存 public identity metadata；
- NamedAgentAdapter 只是已存在 Trader 的 identity facade，不建立第二個 Trader、Account 或 Portfolio；
- Order.trader 是 matching runtime 的 live owner reference；
- Transaction 保存 committed trade 的 buyer／seller metadata，可由 live trader、display name、legacy type 或 restored id 得到 label；
- TransactionAttribution／Index 是 runtime sidecar，協助內部 stable agent id attribution；
- TransactionJournal 是 bounded committed transaction history。

### 6.2 可給玩家的 attribution

玩家看到的 attribution 必須先經過 public policy：

- 五檔 order book：aggregate，不公開 owner；
- general market tape：先公開 price／volume／directional flow aggregate，不公開每筆 private owner；
- 玩家自己的成交：可顯示既有 counterparty label，但只代表該筆成交的可見對手方標籤；
- named participant activity：只有 public evidence 與 attribution policy 明確支持後才能進 Participants UI。

目前 FormalTradingQueryFacade 取 Transaction.getSellerName()／getBuyerName() 顯示玩家成交對手方。它沒有暴露 Belief、Goal、Risk 或 private portfolio，因此不是 cognition leak；但不能把該 label 擴張成「所有 market order 都能公開識別」。這是 3B.2 的 policy issue，不在本 phase 偷改。

### 6.3 不可直接 reuse 的內部資料

Phase 3B 不得讓 player intelligence 直接讀 TransactionAttributionIndex sidecar truth、Order.trader live object、NPC account／Goal／Strategy／Belief、legacy raw owner rows 或未成交 order 的 actor identity。未來 named activity 必須經 public adapter，把 committed、observable、合規 evidence 轉成 bounded attribution。

---

## 7. L0～L4 Player Information Layer

### L0 — Public Market Facts

current／previous price、OHLC、actual traded volume、last trade volume、bounded trade prints／aggregate tape、best bid／ask、spread、五檔 depth、public events、public participant identity／category／description。L0 回答「發生了什麼」，不回答「為什麼發生」。

### L1 — Deterministic Market Structure Signals

從 L0 推導 price trend、volume surge、trade-flow pressure、order-book imbalance、spread condition、liquidity thinness、volatility condition、large-trade aggregate。可以顯示 direction、strength band、freshness、evidence quality，但不能顯示 NPC private confidence 或結論式真相。

### L2 — Participant Activity Signals

從 public flow 與 attribution policy 推導 unknown aggressive buying／selling、market-maker-like two-sided liquidity、institution-like block activity，或在政策允許時的 named activity。不能直接說某 actor 的 Goal、Strategy 或 Belief。

### L3 — Player Inference

玩家自己的 hypothesis、notes、watchlist、confidence、confirmed／speculative／false 判斷。它可以錯、可以被證據推翻，不得由 debug truth 自動修正；若跨 session 保存，須另做 authoritative persisted player progression schema review。

### L4 — Debug／Sandbox Truth

NPC 真實 Goal、Strategy、Belief、Risk、private evidence、confidence、thesis、full portfolio／cash／frozen asset、unsent OrderIntent、raw owner、runtime diagnostics。L4 只能在 Sandbox／Debug／test surface 使用。

~~~text
L0 public facts
  -> L1 market signals
  -> L2 public participant activity
  -> L3 player inference

L4 debug truth
  -/-> Career player information
~~~

---

## 8. 四種設計概念的邊界

### PublicMarketFact

描述指定 tick 可由玩家觀察的 market／world fact。建議包含 fact type、tick、symbol、bounded value、source、freshness、public visibility、evidence reference；禁止 live Trader／Order／Account、NPC private state、future event、direct price mutation 或 hidden global truth。

### MarketSignal

對 public facts 做 bounded deterministic interpretation，不主張真相。建議包含 typed id、direction、strength band、evidence quality、observed／expires tick、source references、player-safe explanation。evidence quality 是證據品質，不是 NPC Belief confidence。

### ParticipantActivitySignal

描述 public participant-like activity pattern，必須分離 activity kind、direction、attribution level、evidence window、public label、freshness／expiry。不得包含 actor Goal、Strategy、Belief、portfolio、unsent order 或 private risk。

### PlayerInference

保存玩家自己的解讀與不確定性，可包含 player hypothesis、evidence refs、player confidence、SPECULATIVE／SUPPORTED／CONFIRMED／REFUTED／MISLEADING status、created／updated tick。要進 gameplay 或跨 session 前必須先做 persistence schema review；本 phase 不建立。

---

## 9. Phase 3B.1 首批 Signal Set（8 個候選）

| # | Signal | 主要 public source | 現況可用度 | 玩家語意 | 明確禁止 |
|---:|---|---|---|---|---|
| 1 | PRICE_TREND | current price、bounded candle、MarketAnalyzer recent trend | Ready | 近期價格方向／變化狀態 | 不得宣稱未來必漲跌 |
| 2 | VOLATILITY_CONDITION | MarketAnalyzer volatility、bounded price history | Ready | 波動偏高／偏低／一般 | 不得讀 NPC risk 或 future event |
| 3 | VOLUME_SURGE | last trade volume、bounded average、candle volume | Ready with window contract | 成交量是否相對基準放大 | 不得改寫 volume truth |
| 4 | TRADE_FLOW_PRESSURE | committed fills buyerInitiated／volume aggregate、future public tape adapter | Conditional | 主動買／賣成交壓力 | 不得標示交易者 owner |
| 5 | ORDER_BOOK_IMBALANCE | aggregate five-level bid／ask volume、PublicOrderBookObservation | Ready | 可見深度偏向買方或賣方 | 不得讀 individual owner |
| 6 | SPREAD_CONDITION | best bid／ask、spread、bounded spread history | Ready | spread 緊／寬或變化 | 不得創造成交或報價 |
| 7 | LIQUIDITY_THINNESS | five-level depth、level availability、recent public fills | Ready with definition | 可見深度變薄、執行可能更困難 | 不得讀 NPC frozen asset |
| 8 | LARGE_TRADE_ACTIVITY | bounded committed transaction volume relative to public baseline | Conditional | 相對大型的成交活動 | 不得直接命名為某 actor block |

首批不加入更多 RSI／MACD／KDJ、named actor intention、absorption、shakeout、bull trap 等訊號。每個 signal 都必須由 immutable public input deterministic 重建，不得引入 Random、timer、simulation loop 或 price writer。

signal 產生規則：

1. 每個 authoritative tick 最多一次 public input capture。
2. 以 tick／source key 去重，同類連續訊號可 coalesce。
3. strength 與 evidence quality 使用 bounded band／enum。
4. 過期 signal 不得繼續顯示為 current。
5. UI 顯示「觀察到」與「推測」的差異。
6. 不讀 future tick、debug truth、other actor private state。
7. worker／domain adapter 計算，Swing 只消費 immutable detached projection。

---

## 10. Attribution Levels

### UNKNOWN

知道有 public activity，但無法安全歸屬，例如 aggregate aggressive buying、相對大型成交或 depth 被快速消耗。UI 只能說市場出現買方主動成交增加，不能說是哪個人。

### PARTIAL

只能辨識 public class／behavior pattern，例如 institution-like、market-maker-like、large participant-like。UI 必須保留不確定性，不得顯示成 confirmed actor。

### IDENTIFIED

只有在 evidence 來自 committed public data、public attribution policy 明確允許、identity mapping 是玩家可見規則或已解鎖情報、具備 bounded evidence window／tick／freshness／expiry，且沒有讀取 actor private state 時才可用。IDENTIFIED 只代表活動 attribution，不代表意圖已知。

硬分離：

~~~text
IDENTIFIED actor != currently active
IDENTIFIED actor != activity direction
IDENTIFIED actor != Goal
IDENTIFIED actor != Strategy
IDENTIFIED actor != Belief
~~~

---
## 11. Formal Market Intelligence UI 設計（只設計、不實作）

未來正式 UI 可以在現有 Formal Trading Desktop 的資訊層次下新增一個 public market intelligence workspace，不應另開第二個 market truth 或第二個 refresh loop。

### 11.1 建議區塊

1. **市場訊號**
   - signal name；
   - current direction／strength；
   - evidence quality；
   - observed tick／freshness；
   - 一句 player-safe explanation。
2. **訊號時間軸**
   - bounded recent signal history；
   - 同一 signal coalesce；
   - expired signal visually separated；
   - no unlimited event log。
3. **證據摘要**
   - 只列 public facts：price、volume、depth、spread、trade flow、event；
   - 不列 internal IDs、runtime object、Goal／Belief。
4. **玩家觀察／假設入口（後續 3B.4）**
   - 先只保留設計位置；
   - 本 phase 不建立 persistence、不新增 command。

### 11.2 顯示語意

- 「市場訊號」不是「交易建議」；
- 「買壓增加」不是「應該買」；
- UNKNOWN／PARTIAL／IDENTIFIED 必須可見；
- stale／expired signal 不得偽裝成 current；
- quality／strength 必須搭配文字，不依賴顏色 alone；
- 保留台灣股票語境與既有繁中 UI；
- 不顯示 NPC private truth 來增加畫面豐富度。

### 11.3 與既有 Formal UI 的關係

未來 projection 應仍透過：

~~~text
GameSessionRuntime
  -> FormalTradingQueryFacade 或同等 read boundary
  -> detached public intelligence projection
  -> Swing EDT refresh
~~~

不要從 MainView、ControlView、legacy OrderTableModel 或 Swing chart model 直接讀 core truth。

---

## 12. Participants UI 設計（只設計、不實作）

Participants UI 應分成「公開身分」與「公開活動」，不能把目前 raw trader snapshot table 直接搬進來。

### 12.1 V1 建議欄位

| 欄位 | 可用資料 | 限制 |
|---|---|---|
| 名稱 | AgentIdentity.displayName | 只表示公開身份 |
| 類別 | public category／role | 不代表目前持倉或意圖 |
| 公開說明 | publicDescription | 不得寫 private thesis |
| 可觀察活動 | future ParticipantActivitySignal | 沒有 evidence 就顯示「尚無足夠公開資料」 |
| Attribution | UNKNOWN／PARTIAL／IDENTIFIED | 必須帶 freshness／evidence |
| 最近觀察 tick | public observation tick | 不顯示 internal lifecycle |

### 12.2 明確不放入

- available／frozen cash；
- shares／portfolio／profit；
- current Goal／Goal progress；
- Strategy phase；
- Belief key／confidence；
- Risk state；
- unsent OrderIntent；
- private memory／relationship；
- 由 debug／test 直接生成的「已知行為」。

### 12.3 Legacy surface 分類

| 既有 surface | Phase 3B 分類 | 理由 |
|---|---|---|
| Formal ParticipantView | KEEP／future public identity base | 已是 detached、public-only |
| Formal TradingDetailPanel participant tab | KEEP | 可承載 public identity，不應直接承載 private activity truth |
| MainView.createTraderInfoPanel | LEGACY／DEBUG_ONLY | 含 NPC cash、shares、assets、profit、status |
| view/order.OrderBookSnapshot raw all-orders rows | LEGACY／DEBUG_ONLY | 含 trader type、raw order details |
| ControlView market intervention／matching controls | SANDBOX／DEBUG_ONLY | 不是 player intelligence |
| TransactionAttributionIndex | INTERNAL_RUNTIME | 不直接作 UI source |

本階段不刪除 legacy surface，也不修改其 visibility；只在後續 implementation 時禁止把它們誤用為正式 player intelligence source。

---

## 13. 玩家玩法循環（後續實作應保留的產品語意）

Phase 3B 的玩家循環應是：

~~~text
觀察 public market facts
  -> 閱讀 bounded market signals
  -> 形成自己的 hypothesis
  -> 觀察 participant activity evidence
  -> 決定是否下單
  -> FormalTradingCommandGateway
  -> OrderBook matching
  -> AccountLedger settlement
  -> 新的 public facts
~~~

產品要求：

- 系統提供 evidence，不替玩家做完整結論；
- signals 可以錯、過期或互相矛盾；
- participant attribution 可以 UNKNOWN／PARTIAL；
- 玩家可能誤判，錯誤假設不被 debug truth 自動修正；
- 玩家下單仍走既有 command、matching、accounting、settlement；
- signal 不自動產生 player OrderIntent；
- signal 不改變價格、不繞過 Risk、不能操作 NPC Goal。

這個循環符合 GDD 第四章的「資訊是不完整的、玩家可以誤判、研究與推理是玩法」原則。

---

## 14. Private Cognition Boundary Audit

### 14.1 已檢查的正式路徑

已交叉檢查：

- FormalTradingQueryFacade；
- FormalTradingViewSnapshot；
- TradingDesktopPanel、TradingDetailPanel；
- FormalTradingScreenPanel；
- FormalTradingQueryFacadeTest；
- UI_ARCHITECTURE_V1.md 與 formal-trading-ui-v1-contract.md。

結果：

- snapshot 沒有 StockMarketModel、UserAccount、Trader、Order live core type；
- formal projection／view 沒有 Belief、Goal、GoalThesis、GoalDecision、RiskAssessment、private Strategy、Memory、Relationship、future OrderIntent；
- participants 只使用 identity／category／public description；
- player working orders／trades 僅投影玩家自己的資料；
- snapshot.toString() 測試未見 Belief／Goal／Risk 字串；
- 靜態 rg audit 在 formal application／view path 沒有 private cognition getter／import leak。

### 14.2 Legacy raw data 的處置

StockMarketModel.TraderSnapshot、legacy trader info table、raw order viewer 仍存在較寬資料；它們不是本 phase 新增的 leak，且現況 player mode 以 advanced／sandbox visibility gate。它們必須在 future UI migration 中維持 DEBUG_ONLY／PRIVATE_FORBIDDEN 分類，不能因新增 intelligence tab 而直接 reuse。

### 14.3 Audit 結論

PRIVATE_COGNITION_LEAK = 0。

此結論只涵蓋已檢查的正式 player-facing projection／view path；不表示 repository 的 debug／sandbox source 本身沒有 private truth，也不表示未來新增 adapter 可以跳過 boundary review。

---

## 15. Data Provenance 與可觀察性要求

未來每個 public fact／signal 都應能回答：

1. 它來自哪一個 authoritative 或既有 bounded projection？
2. 對應哪個 observed tick？
3. freshness／expiry 是什麼？
4. 是 direct fact 還是 derived signal？
5. 是否包含 actor attribution？若有，level 是 UNKNOWN、PARTIAL 還是 IDENTIFIED？
6. 是否可能因 bounded history 被淘汰？
7. 玩家看到的是 evidence，還是 player inference？

建議 future projection 使用 typed source labels：

- MARKET_PRICE；
- SETTLED_TRADE_FLOW；
- AGGREGATED_ORDER_BOOK；
- CANDLE_HISTORY；
- PUBLIC_EVENT；
- PUBLIC_IDENTITY。

source label 不應包含 runtime implementation detail，也不應把 BeliefKey、Goal id、Risk reason 等 private identifier 洩漏出去。

---

## 16. Persistence 分類

Phase 3B.0 不改 persistence，但先分類未來資料，以避免把 ephemeral signal 誤寫進 authoritative snapshot。

### 16.1 EPHEMERAL

可在 session publish／UI refresh 期間存在，重開即可消失：

- current active signal；
- signal explanation；
- current freshness countdown；
- UI sorting／filter；
- expired signal display cache；
- worker-side calculation cache。

### 16.2 DERIVED_REBUILDABLE

可以從既有 authoritative persisted market／trade／event history 重建：

- bounded public signal history；
- volume／flow aggregate window；
- spread／depth／imbalance history；
- participant activity summary；
- public evidence index；
- market intelligence display cache。

預設不新增 snapshot schema；先確認 existing bounded journal、candle state、event state 與 tick ordering 足以 deterministic rebuild。

### 16.3 AUTHORITATIVE_PERSISTED

只有在產品要求跨 session 保留，且資料會影響玩家 progression 或 future gameplay 時才進入：

- player hypotheses／notes；
- player-confirmed／refuted inference history；
- intelligence unlock／research progress；
- player marks、watchlist 或 durable observation skill state。

這些是玩家資料，不是 NPC Belief。要進 snapshot 前，必須另開 persistence schema review、versioning、fingerprint、restore、migration、rollback 與 information-boundary tests。

### 16.4 目前不應 persisted 的資料

- NPC private Goal／Belief／Strategy；
- internal attribution sidecar；
- current worker cache；
- UI-only signal ordering；
- raw debug truth。

---

## 17. Performance、Retention 與 Determinism

### 17.1 計算責任

- 每 authoritative tick 對 public facts 做一次 bounded capture；
- signal engine 在 domain／application worker 計算；
- Swing 只收到 immutable detached view；
- 不新增第二個 simulation loop、10ms timer 或每個 panel 自己的 polling；
- 不在 UI 重建 OHLC、trade flow 或 actor attribution truth。

### 17.2 Retention policy

第一版應使用 bounded policy，而不是 unlimited append：

- current signals：依 signal type 保存最近有效值；
- history：依 tick window 或固定上限；
- 相同 signal／direction／strength 在連續 ticks 可 coalesce；
- signal 更新要有 observed tick、last changed tick、expires tick；
- expired signal 進入 bounded recent history 或淘汰；
- participant activity 只保存 public evidence summary，不保存 live actor／Order reference。

固定容量應在 3B.1 由測試與 UI 需求決定；本文件不硬編一個會取代現有 journal／candle retention 的全域數值。任何候選實作都必須證明 load／rebind／long run 不會造成 unbounded state。

### 17.3 Determinism

- 同一 immutable public input 應得到同一 signal output；
- 不新增 Random、ThreadLocalRandom、Math.random、random UUID；
- signal 排序使用 tick、typed id、穩定 tie-breaker；
- 不使用 future market state；
- 不把 debug truth 作為 hidden correction；
- seeded replay 的 market state 仍由既有 core 決定，intelligence layer 只能讀取。

### 17.4 EDT 與 refresh

future UI 必須沿用現有 refreshQueued／generation guard／post-publish rebind discipline：

- worker result 必須檢查 session generation；
- stale query result 丟棄；
- load 期間 disable conflicting command；
- load／rebind 不可留下舊 signal history 或 listener；
- 不得讓 old session 的 signal render 到 new session。

---

## 18. Phase 3B.1～3B.6 Roadmap

### Phase 3B.1 — Public Market Intelligence Foundation

**目標**

- 定義 public fact projection；
- 將 8 個 candidate signal 收斂成 typed contract；
- 建立 bounded、deterministic、read-only signal history；
- 保留 existing FormalTradingQueryFacade 與 core ownership。

**預計範圍**

- application／domain public intelligence adapter；
- immutable public fact／signal projection；
- source／freshness／expiry；
- unit／boundary／determinism tests。

**Gate**

- no live core object；
- no private cognition；
- no owner leak；
- no second candle／price truth；
- bounded retention；
- same input exact output；
- no persistence schema change。

**必須停止**

- 需要讀 NPC Goal／Belief 才能產生 signal；
- 需要直接讀 individual pending order owner；
- 需要改 OrderBook／AccountLedger；
- 需要改 tick order 或價格 semantics。

### Phase 3B.2 — Participant Activity Signals

**目標**

- 從 committed public trade／depth evidence 建立 activity signal；
- 落實 UNKNOWN／PARTIAL／IDENTIFIED；
- 明確處理 counterparty label 與 named activity 的 public policy。

**不允許**

- 直接公開 TransactionAttributionIndex；
- 將 identity registry 當作 current activity；
- 將 activity 改寫成 actor Goal／Belief。

**Gate**

- anonymity test；
- attribution evidence／expiry test；
- named activity only with explicit policy；
- other actor private state isolation。

### Phase 3B.3 — Market Intelligence UI

**目標**

- 在 Formal Trading Desktop 增加 public signal／evidence workspace；
- 與 chart、order book、market info、participants 協調資訊優先級；
- 支援 empty、stale、unknown、partial、identified states。

**Gate**

- UI 只接 detached projection；
- EDT／generation／rebind stable；
- screenshot／native smoke；
- no private cognition leak；
- no second refresh loop。

### Phase 3B.4 — Player Inference／Uncertainty

**目標**

- 讓玩家建立自己的 hypothesis、notes、evidence links 與狀態；
- 保留 wrong／refuted／misleading；
- 不由 NPC truth 自動校正玩家判斷。

**前置條件**

- persistence schema review；
- PlayerInference 與 NPC Belief model 分離；
- save／load／version／restore／rollback contract。

**Gate**

- player inference can be wrong；
- no debug truth leak；
- cross-session semantics explicit；
- no automatic order generation。

### Phase 3B.5 — Gameplay Loop Integration

**目標**

- 將 public intelligence 接入玩家研究、觀察與決策回饋；
- 仍由玩家 command 主動下單；
- 保持 OrderBook／AccountLedger／settlement invariants。

**Gate**

- signal does not bypass command gateway；
- no direct price mutation；
- no automatic NPC behavior change；
- public evidence bounded and explainable；
- player can ignore or misread signal。

### Phase 3B.6 — Characterization／Freeze

**目標**

- seeded long-run characterization；
- retention／performance／save-load evidence；
- public signal contract freeze；
- document false positive、stale、unknown、partial behavior。

**Gate**

- no unbounded memory；
- deterministic replay；
- no information leak；
- no claim that signal equals truth or guarantees performance。

Phase 3B.6 完成後才可決定是否需要更高階的 player intelligence、research progression 或 named actor activity expansion。

---

## 19. Risks、Open Questions 與 Out of Scope

### 19.1 目前風險

1. **Trade counterparty label 的 public semantics 尚未完全 typed**：正式玩家成交表已有 label，但不能把它擴張為全市場 actor attribution。
2. **Public trade-flow aggregate 分散在 view／core／sidecar**：3B.1／3B.2 需要 adapter，不能直接把 legacy TradeTapeMetrics 當 domain truth。
3. **事件目前缺乏 typed provenance／credibility**：不能把 event description 直接變成 bullish／bearish truth。
4. **Legacy participant snapshot 欄位過寬**：future UI reuse 容易把 NPC cash／shares／status 洩漏為 public intelligence。
5. **現有指標尺度有限**：SMA／volatility／recent trend 的 time window 必須在 signal contract 明確記錄，避免 UI 以名稱製造長期市場假象。
6. **玩家 inference 的 persistence 尚未決定**：若跨 session 保存，必須重新進 persistence schema review。

### 19.2 Open questions（留到對應 phase）

- 玩家是否可在何種 public evidence 下看到 named activity？
- IDENTIFIED 是否需要研究／情報解鎖，還是某些交易事件天然公開？
- counterparty label 是 execution receipt 的 public fact，還是只限玩家自己的 history？
- signal history 的 tick window 與 UI retention 上限？
- public event 是否需要 source、credibility、confirmed／rumor typed model？
- player inference 是否影響 gameplay，還是第一版只作 observation notebook？

### 19.3 Out of scope

本階段不做：

- Phase 3B.1 以外的 implementation；
- Career mode；
- Relationship、Memory、Rumor；
- News expansion；
- Whale progression；
- Depth Bar；
- Technical Indicator expansion；
- NPC belief／goal／strategy redesign；
- named actor migration；
- automatic player trading；
- P&L optimization；
- formal UI screenshot redesign；
- Persistence V2／snapshot schema；
- removal of legacy debug surfaces。

---

## 20. P0／P1／P2 分類

### P0

0。

本次沒有修改 core、matching、accounting、price、snapshot、restore 或 command semantics，也沒有發現正式 UI 直接繞過這些邊界。

### P1

0。

正式 player-facing path 未發現 private cognition leak、future data、NPC account truth、live core object leak 或第二個 market truth。現有 participant raw snapshot 雖然資料過寬，但已被歸類為 legacy／advanced／sandbox surface；本 phase 不把它提升為正式 intelligence source。

### P2／設計風險

目前保留以下 non-blocking design risks：

- named counterparty／participant activity attribution 尚未完成 typed public policy；
- public trade-flow source 尚未抽成 formal intelligence projection；
- event credibility／provenance 尚未 domainized；
- future player inference persistence 尚未設計。

這些不阻擋 Phase 3B.0 PASS_DESIGN，但在其對應 phase gate 前不能把候選能力宣稱為完成。

---

## 21. Phase 3B.0 Definition of Done 對照

| Acceptance item | 結果 |
|---|---|
| Audit current public／observable market data | 完成；見第 4 節 |
| Audit participant data | 完成；見第 5 節 |
| Trace actor attribution | 完成；見第 6 節 |
| Define L0～L4 | 完成；見第 7 節 |
| Define public fact／signal／inference boundary | 完成；見第 8 節 |
| Propose first signal set <= 8–10 | 完成；8 個候選，見第 9 節 |
| Define UNKNOWN／PARTIAL／IDENTIFIED | 完成；見第 10 節 |
| Design Market Intelligence UI | 完成，僅設計；見第 11 節 |
| Design Participants UI | 完成，僅設計；見第 12 節 |
| Audit private cognition leak | 完成，0；見第 14 節 |
| Classify persistence | 完成；見第 16 節 |
| Define performance／retention | 完成；見第 17 節 |
| Define 3B.1～3B.6 roadmap | 完成；見第 18 節 |
| Modify production Java／pom／Persistence／UI | 未修改，符合 scope |
| Add signal classes／gameplay／NPC behavior | 未新增，符合 scope |
| Add only designated design document | 是 |

---

## 22. Final Phase Decision

~~~text
PHASE_3B_0 = PASS_DESIGN
PLAYER_INFORMATION_BOUNDARY = READY
PUBLIC_SIGNAL_FOUNDATION = READY
PRIVATE_COGNITION_LEAK = 0
FOUNDATION_REOPEN = FOUNDATION_REOPEN_NONE
PERSISTENCE = PERSISTENCE_REOPEN_NONE
~~~

目前 production default、Core Foundation、Persistence V1、Formal UI command/query boundary 全部維持不變。

下一個允許的工作只能是：

~~~text
Phase 3B.1
Public Market Intelligence Foundation
~~~

且必須以本文件的 L0／L1 boundary、八個 candidate signal 的來源限制、bounded retention、deterministic projection 與 no-private-state rule 作為 implementation gate。

完成本次文件後停止；本文件不授權自動開始 Phase 3B.1，也不授權任何 Career、Memory、Relationship、Rumor、News、Whale、Depth Bar、Technical Indicator 或其他 actor migration.
