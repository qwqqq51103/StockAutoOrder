# Phase 2C.1 — Belief Foundation Contract

日期：2026-09-13  
狀態：**FOUNDATION COMPLETE / PHASE2C.2 OBSERVE-ONLY IMPLEMENTED / GOAL_AWARE NOT ACTIVATED**  
適用範圍：重要具名角色的 Belief foundation；不包含任何角色行為啟用。

本文件起源於 Phase 2C.1 的主要 domain contract，並在 Phase2C.2 實作後以本文件末尾的 verified implementation addendum 標示現況。它保留 Phase2C.1 的語意、ownership、資訊邊界、更新與 rollback 規則；Phase2C.2 只把 Lao Wang 的 OBSERVE_ONLY slice 接入，既有 Phase2B 行為仍依 frozen contract 執行。

## 1. 設計目標與非目標

### 1.1 目標

Belief 必須讓一名角色依自己的可見證據形成「可能正確、也可能錯誤」的目前判斷，並且：

- Truth、ObservableFact、Observation、Evidence、Belief、Goal、Memory、Relationship 各自有不同責任。
- 相同公開 observation 可以被不同 actor 解讀成不同 evidence strength、stance 與 confidence。
- 反證會修正既有 belief，而不是每 tick 刪掉重建。
- confidence 是 0 到 1 的 conviction magnitude，不是 polarity，也不是正確率。
- 沒有資料時是 UNKNOWN，不是「反向為真」，也不是把所有新 belief 初始化為 0.5。
- 更新、衰減、模式切換與 diagnostics 都是 deterministic，不引入新的 architecture 或 diagnostics random draw。
- private Belief 不會穿透到正式 Career UI。
- 未來 Goal 只能取得 immutable、read-only BeliefView，不能取得 mutable store。

### 1.2 非目標

本 contract 不建立以下 production behavior：

- 不接入 Kevin、老王、Black Shark Capital、永盛投資或其他 actor 的 Belief behavior。
- 不實作 Memory、Relationship、Attention、PlayerHypothesis、Career save 或正式 UI。
- 不將 Belief 直接轉成 Goal、OrderIntent、價格、成交或帳務異動。
- 不改寫 OrderBook、UserAccount、AccountLedger、Stock 或現有 matching／settlement。
- 不宣稱使用 Bayesian inference、真實市場機率或全局 omniscient correction。
- 不在本 phase 執行 Phase2C.2 的 observe-only runtime implementation。

## 2. Normative terminology

本文件使用下列語意：

| 名稱 | 定義 | 不得混用 |
|---|---|---|
| Truth | 市場、帳戶、成交、事件與其他 domain aggregate 的實際狀態 | 不是 actor 可以直接讀取的 Belief input |
| ObservableFact | 某 observer 在某 tick 可取得的單一、已裁切事實 | 不是對事實的解釋 |
| Observation | 同一 observer、tick、phase 的 immutable fact bundle | 不是全局 Model snapshot |
| Evidence | 對某 proposition 有 support／contradiction 方向的可追溯輸入 | 不是已證明正確的資訊 |
| Belief | actor 對 subject／proposition 的目前私有 stance 與 confidence | 不是 Truth 或 Goal |
| Goal | actor 想達成的結果 | 不由 Belief 自動建立 |
| TacticalAssessment | 當下 execution 方向與可行性的 assessment | 不屬於 Phase2C.1 Belief |
| Memory | 保留過去經驗的長期資料 | 不是當下 inference |
| Relationship | actor 對其他 actor 的長期模型 | 不嵌入 Belief state |

任何將 Truth 直接命名為 belief、將 confidence 當成正確率，或將 observation 的數值欄位直接視為 belief，均違反本 contract。

## 3. Domain contract

### 3.1 Belief identity

每個 belief 由下列 immutable identity 組成：

~~~text
BeliefKey = (BeliefSubject, BeliefProposition)
~~~

BeliefKey 是 actor-private store 的唯一 key。同一 subject 上的不同 proposition 可以同時存在，例如：

~~~text
(SECURITY:stock-A, BREAKOUT_GENUINE)
(SECURITY:stock-A, BREAKOUT_EXHAUSTED)
~~~

這兩個 proposition 可以各自有不同 stance／confidence；不能用單一 marketScore 把它們壓成一個數字。

### 3.2 BeliefSubject

BeliefSubject 是 typed subject value，至少支援：

- MARKET：整體市場或市場狀態。
- SECURITY：股票／標的；必須使用 stable security key。
- SELF：目前 actor 自身的執行、持倉或資源認知。
- PLAYER：玩家的可觀察行為模型，不等於玩家真實 portfolio。
- NAMED_ACTOR：其他具名 actor；必須使用 stable actor identity，例如 actor.lao_wang，不可使用 display name、array index 或 object identity。
- EVENT：公開可見的事件或事件主題；不能直接攜帶未公開 event truth。
- LIQUIDITY：市場流動性、深度或滑價條件。

Subject 需要可擴充的 stable key。新增 subject kind 不得改變既有 key 的語意或讓 UI display label 成為 identity。

### 3.3 BeliefProposition

BeliefProposition 是可版本化的穩定 proposition value，而不是一個無限增長的單一 enum，也不是任意 raw string。它至少包含：

~~~text
(namespace, propositionId, category, version)
~~~

第一批候選 vocabulary 可包含：

- BREAKOUT_GENUINE
- BREAKOUT_EXHAUSTED
- CAPITAL_ACCUMULATING
- CAPITAL_DISTRIBUTING
- LIQUIDITY_TIGHTENING
- LIQUIDITY_AVAILABLE
- PUBLIC_NEWS_PRICED_IN
- PLAYER_ACCUMULATING
- PLAYER_DISTRIBUTING

此清單是 V1 vocabulary seed，不是完成的 market-regime engine。未來新增 proposition 必須保留 stable serialization、equality、namespace、版本與 migration policy。

### 3.4 Stance 與 confidence

Belief 的公開語意是：

~~~text
BeliefSnapshot =
  (BeliefKey, Stance, confidence, lifecycle, timestamps, provenance summary)
~~~

其中：

- Stance = SUPPORT | OPPOSE | UNKNOWN。
- confidence ∈ [0, 1]，表示對目前 stance 的 conviction magnitude。
- confidence 永遠非負；不得用負 confidence 表示反向判斷。
- SUPPORT 與 OPPOSE 是 polarity／stance；confidence 不是 polarity。
- 缺少 proposition 或尚未達到 active floor 時，read API 回傳 UNKNOWN。
- UNKNOWN 不是 OPPOSE，也不是 confidence=0 的「確定不相信」。
- active belief 應有 policy-defined minimum confidence floor；低於 floor 時轉為 UNKNOWN 或 STALE，不得保留一個看似有效但沒有 conviction 的 assertion。

為了讓反證可以連續修正，domain engine 可以在 private state 內保存 bounded signed support accumulator [-1, +1]：正值映射 SUPPORT，負值映射 OPPOSE，絕對值映射 confidence。這個 accumulator 是更新實作細節，不是可供 Goal 或 UI 任意讀取的另一個 truth channel。

### 3.5 Belief lifecycle

最小 lifecycle：

| 狀態 | 語意 |
|---|---|
| UNKNOWN | 沒有足夠 evidence 形成 active assertion；也代表 missing proposition |
| ACTIVE | 近期有足夠 evidence，存在可讀取的 stance／confidence |
| STALE | 曾經存在，但 evidence 已超過 freshness／validity policy |
| RETIRED | 被 bounded store 淘汰或 proposition policy 退役；不等同反向為真 |

STALE 與 RETIRED 是 lifecycle metadata，不得被 Goal 當作自動的 SELL／EXIT 指令。若 read-only BeliefView 不暴露歷史 lifecycle，missing／stale 仍必須回傳明確 UNKNOWN semantics，而不是靜默轉成 false。

## 4. Observation 與 Evidence contract

### 4.1 ActorObservation

未來 runtime 交給 belief engine 的唯一 input 是 actor-scoped immutable ActorObservation：

~~~text
ActorObservation(
  observerActorId,
  observedTick,
  phase = PRE_DECISION | POST_SETTLEMENT,
  publicMarket,
  publicTradeFlow,
  publicOrderBook,
  publicEventNews,
  derivedMarket,
  ownAccount,
  ownOrders,
  ownExecution
)
~~~

每個 projection 只包含該 actor 有權取得的欄位；缺失欄位以 unknown／absent 表示，不以全局 snapshot 補齊。ActorObservation 不攜帶 StockMarketModel、OrderBook、UserAccount、可變 collection、其他 actor private portfolio 或未送出的 Order reference。

### 4.2 Evidence

Evidence 是 immutable、可追溯且不宣稱正確的更新 input，至少包含：

~~~text
Evidence(
  target = BeliefKey,
  observedTick,
  category,
  source,
  direction = SUPPORT | CONTRADICT | NEUTRAL,
  strength ∈ [0,1],
  reliability ∈ [0,1],
  freshness,
  provenanceKey,
  validUntil / expiry policy
)
~~~

- strength 表示本次 observation 對 proposition 的訊號幅度。
- reliability 表示來源／量測在該 actor policy 下的可信程度，不是事實正確率。
- freshness 由 tick-based policy 計算，不使用 wall-clock 隨機性。
- provenanceKey 只保存最小、可序列化的來源識別；不得保存 raw snapshot reference。
- NEUTRAL 不應推高或降低 belief；沒有 observation 的項目不是 neutral evidence，而是 UNKNOWN／absent。

V1 category 可由以下集合開始：PRICE_ACTION、TRADE_FLOW、ORDER_BOOK、LIQUIDITY、PUBLIC_EVENT、PUBLIC_NEWS、OWN_EXECUTION、OWN_POSITION。Indicators 是 observation／evidence source，不應自動成為 belief。

### 4.3 Evidence extraction

EvidenceExtractor 是 observation → evidence 的 boundary。它可以依 actor family、personality 或 policy 不同而有不同 mapping；同一 ActorObservation 不保證所有 actor 得到相同 strength、reliability 或 target proposition。Extractor 不得讀取 global truth 以外的未公開欄位，也不得直接提交 OrderIntent。

## 5. Deterministic update and decay

Phase2C.2 應採可解釋、bounded、非 Bayesian 命名的更新模型。建議 contract 如下：

1. 以過去 elapsed ticks 與 proposition／category policy 將 private signed support 向 0 衰減。
2. 對同一 tick 的 evidence 依 direction × strength × reliability × freshness × policyWeight 聚合成 signedEvidence ∈ [-1, +1]。
3. 以 updateGain 加入 aggregate，並套用 scoreCap、maxUpDelta、maxDownDelta。
4. 將 signed score 映射為 public Stance 與 confidence = abs(score)。
5. 低於 active floor 或超過 evidence validity window 時，標記 UNKNOWN／STALE。

這是 inertia／bounded weighted update，不得在文件、log 或 UI 中稱為 Bayesian posterior。強 contradiction 可以因 category policy 擁有較大的 maxDownDelta，但仍受上限、tick 順序與 actor policy 約束。不可使用所有 proposition 共用的 magic .99 衰減。

Initial state 是空 store。若未來加入 personality prior，必須是明確的 BeliefPriorPolicy，並標示為 actor 假設而非 market truth；Phase2C.2 observe-only 第一版建議不注入 prior。

## 6. Ownership and access

- 每個重要 actor 擁有自己的 ActorBeliefState；它不是 StockMarketModel、OrderBook、UserAccount、AccountLedger 或 global database 的欄位。
- BeliefEngine 只能收到 ActorObservation 與 actor policy；禁止 constructor 直接接 StockMarketModel 或透過 getter 旁路讀取 global truth。
- Goal／Tactical／Risk 只能收到 immutable、read-only BeliefView，不能取得 mutable store、raw evidence、其他 actor state 或 debug truth comparator。
- BeliefView 必須提供 missing proposition 的明確 unknown result，並限量提供 provenance summary；不提供 raw observation、raw order、帳戶 reference 或 object identity。
- production UI、Career projection、一般玩家快捷操作不得依賴 Belief private state。

## 7. Runtime modes and rollback

模式採 actor-scoped 三態：

| Mode | observation/evidence | Belief update | 是否影響 Goal／交易 |
|---|---:|---:|---:|
| BELIEF_OFF | 否 | 否 | 否；必須走既有 legacy／frozen route |
| OBSERVE_ONLY | 是 | 是 | 否；只產生 private state／diagnostic |
| GOAL_AWARE | 是 | 是 | Phase2C.4 以 read-only BeliefView opt-in |

BELIEF_OFF 是第一級 rollback，不是「confidence 全部歸零」。切換應在 tick boundary 生效；OFF route 不得讀取或更新 belief。若產品保留 actor-private state，OFF 期間可留在 inactive store 供受控 debug，但不得影響市場、Goal、RNG、帳務或正式 UI；是否在日後 ON 時 resume retained state，必須由後續 activation contract 明確指定，不能由 engine 隱含。

## 8. Future Goal seam

未來 Goal-aware integration 的責任鏈應是：

~~~text
ActorObservation
  -> EvidenceExtractor
  -> ActorBeliefEngine
  -> immutable BeliefView
  -> GoalPolicy / GoalCoordinator
  -> TacticalAssessment
  -> Risk
  -> ExecutionStrategy
~~~

Belief 不直接建立 Goal，也不直接改 Goal state。Goal coordinator 仍擁有 Goal lifecycle；Belief 只作為 read-only information input。若同一 tick Goal 更新又造成新的 observation，不得在同一 tick 重新進入 Belief→Goal recursion。

## 9. Testable contract

Phase2C.2 以前必須能測試下列 behavior，不需要建立真實 market result：

- truth 與 belief 可分離；production belief engine 沒有 truth getter。
- false belief 可以形成且不會被 production omniscient comparator 自動修正。
- 同一 observation 對兩個 actor 可得到不同 belief。
- support 與 contradiction 會改變 stance／confidence，但不刪除重建整個 state。
- stale evidence 的 deterministic decay 與 retirement 可重播。
- missing proposition 是 UNKNOWN，不是 false 或 confidence 0 的反向斷言。
- OBSERVE_ONLY 不改 price、OrderBook、cash、holdings、settlement、Goal 或 RNG draw。
- BELIEF_OFF 與既有 legacy path 的 market/account/order fingerprint 完全一致。
- immutable BeliefView 不會暴露 mutable collections、raw order/account references 或其他 actor state。

## 10. Compatibility rule

Phase2B 的 Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三種 rollback mode 仍是既有 execution boundary；Phase2C 新增的是 actor-scoped Belief mode，不能移除或改名上述三種既有 mode。未來 Belief integration 必須預設 OFF，並且以 adapter 接入，不得重寫 OrderBook、AccountLedger 或 Phase2B frozen behavior。

## 11. Phase2C.2 verified implementation addendum

- 已實作 `StockMainAction.model.belief` 純 domain：stable subject／versioned proposition／key、evidence、bounded deterministic update、tick decay、lifecycle、capacity、immutable view/read。
- 已實作 typed `ActorObservation` projections；`MarketSnapshot` 只透過 `ActorObservationAdapter` 分成 public market、public aggregate order book、own account、own order、own execution、public event 與 derived market。
- `OrderBook.snapshot()` 未進入 Belief adapter；own order 不保留 order ID、Trader、timestamp；public event 只保留 delivered label/bounded summary，不保留 raw `Effect.Impact`。
- 已接入 `actor.lao_wang` 的 `BELIEF_OFF`／`OBSERVE_ONLY`；mode 在 tick boundary 套用，OFF 不讀取或更新 Belief，OBSERVE_ONLY 不改 Goal、Tactical、Risk、OrderIntent、OrderBook、帳務、價格或 RNG。
- `GOAL_AWARE` enum 保留作 future mode，但 setter 會拒絕啟用；本階段沒有 Belief → Goal production route。
- verified evidence 見 `docs/architecture/lao-wang-belief-observe-only-v1-contract.md` 與 `docs/implementation/phase-2c2-belief-observe-only-report.md`。
