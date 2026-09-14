# Phase 2C.1 — Belief Domain Model

日期：2026-09-13  
狀態：**CONCEPTUAL MODEL FROZEN / PHASE2C.2 DOMAIN SLICE IMPLEMENTED**

本文件把 belief-foundation-contract.md 轉成 domain model。原始 Phase2C.1 內容保留為設計基線；Phase2C.2 已依此完成小型純 domain slice 與 Lao Wang observation adapter，尚未建立 Belief → Goal 行為整合。

## 1. Domain graph

~~~text
Truth sources
  -> ObservationAdapter(actor scope)
  -> ActorObservation
  -> EvidenceExtractor(actor policy)
  -> Evidence[*]
  -> ActorBeliefEngine
  -> ActorBeliefState (private, bounded)
  -> BeliefView (immutable read-only)
  -> future GoalPolicy / GoalCoordinator
~~~

Settlement 的正確鏈保持獨立：

~~~text
OrderIntent -> Trader gateway -> OrderBook -> actual fill
  -> UserAccount / AccountLedger / Stock price
  -> settlement observation for next tick's Belief evidence
~~~

Belief domain 不取代上述鏈，也不成為第二套 market/account truth。

## 2. Proposed value objects

### 2.1 BeliefSubject

~~~text
BeliefSubject {
  SubjectKind kind;
  String stableKey;
  Optional<String> displayLabel; // never identity
}
~~~

stableKey 需要可序列化、可 equality、可跨 tick 使用。Named actor 使用 actor.kevin、actor.lao_wang、actor.black_shark_capital、actor.yongsheng_investment 等 stable identity；不使用 UI 顯示名或 list position。

### 2.2 BeliefProposition

~~~text
BeliefProposition {
  String namespace;
  String propositionId;
  String category;
  int version;
}
~~~

Proposition 表示「對 subject 的可被支援或反駁的命題」，例如 market.breakout_genuine.v1。它不攜帶本次 evidence 的 confidence，也不直接表示 actor 的 action。Proposition catalog 需要 stable IDs、equality 與 version migration；不要以任意 description 作 equality。

### 2.3 BeliefKey

~~~text
BeliefKey = BeliefSubject + BeliefProposition
~~~

BeliefKey 是 actor-private store 的 map key。不同 actor 可以對相同 key 擁有完全不同的 state；BeliefKey 不包含 owner actor，因為 owner 是 store scope，而不是 subject。

### 2.4 ObservableFact 與 ActorObservation

~~~text
ObservableFact {
  FactCategory category;
  String stableFactKey;
  TypedValue value;
  FactVisibility visibility;
  long observedTick;
  boolean derived;
}

ActorObservation {
  String observerActorId;
  long observedTick;
  ObservationPhase phase;
  List<ObservableFact> facts;
  OwnAccountObservation ownAccount;
  OwnOrderObservation ownOrders;
  OwnExecutionObservation ownExecution;
}
~~~

實作可以依 performance 把 facts 分成 typed projection records；概念上它們都必須是 immutable。derived=true 只表示由可見資料計算出來，不表示它是 truth 或 guaranteed correct。

### 2.5 Evidence

~~~text
Evidence {
  BeliefKey target;
  long observedTick;
  EvidenceCategory category;
  EvidenceSource source;
  EvidenceDirection direction; // SUPPORT | CONTRADICT | NEUTRAL
  double strength;             // [0, 1]
  double reliability;          // [0, 1]
  Freshness freshness;
  String provenanceKey;
  OptionalLong validUntilTick;
}
~~~

EvidenceSource 可包含 PUBLIC_MARKET、PUBLIC_ORDER_BOOK、PUBLIC_EVENT、PUBLIC_NEWS、OWN_EXECUTION、OWN_POSITION，未來保留 MEMORY。它是來源分類，不是「truth verified」標籤。

## 3. Belief state model

### 3.1 Internal state

每個 actor 的 private state 可以概念化為：

~~~text
ActorBeliefState {
  String ownerActorId;
  Map<BeliefKey, BeliefEntry> entries; // bounded
  long lastUpdatedTick;
  StatePolicyVersion policyVersion;
}

BeliefEntry {
  BeliefKey key;
  double signedSupport;       // internal [-cap, +cap]
  BeliefLifecycle lifecycle;
  long firstObservedTick;
  long lastEvidenceTick;
  long lastContradictedTick;
  BoundedEvidenceSummary provenance;
}
~~~

signedSupport 是反證與 stance transition 的更新輔助，不是對外的負 confidence。對外只能透過 BeliefSnapshot／BeliefView 投影：

~~~text
stance = signedSupport > 0 ? SUPPORT : signedSupport < 0 ? OPPOSE : UNKNOWN
confidence = abs(signedSupport)
~~~

當 confidence 低於 policy floor 時，回傳 UNKNOWN 或 STALE。active entry 不應以 confidence=0 假裝存在；missing proposition 與 retired entry 都要保留可辨識的 unknown 語意。

### 3.2 BeliefSnapshot

~~~text
BeliefSnapshot {
  BeliefKey key;
  BeliefStance stance;
  double confidence;
  BeliefLifecycle lifecycle;
  long firstObservedTick;
  long lastEvidenceTick;
  long lastContradictedTick;
  List<EvidenceContributionSummary> topContributors; // bounded, e.g. <= 3
}
~~~

Snapshot 不含 Order、UserAccount、Stock、StockMarketModel、其他 actor 的 private state 或 raw observation。topContributors 只有 category／provenance key／tick／bounded weight，不能變成完整歷史資料庫。

### 3.3 BeliefView

未來對 Goal／diagnostics 的 API 形狀應接近：

~~~text
BeliefView {
  String ownerActorId();
  Optional<BeliefSnapshot> find(BeliefKey key);
  BeliefRead read(BeliefKey key); // SUPPORT / OPPOSE / UNKNOWN + confidence
  boolean isUnknown(BeliefKey key);
  Collection<BeliefSnapshot> boundedSnapshots(BeliefQuery query);
  long observedTick();
}
~~~

所有回傳 collection 都是 immutable／copy-on-read。BeliefView 不提供 update、remove、mutableState、truthValue 或 getModel。

## 4. Policy objects

以下 policy 由 actor family 或 runtime profile 提供，不能偷偷寫成 global constants：

| Policy | 責任 |
|---|---|
| EvidenceExtractionPolicy | observation fact → evidence target、direction、strength、reliability |
| BeliefUpdatePolicy | inertia、gain、delta cap、score cap、active floor |
| BeliefDecayPolicy | category／proposition 的 tick-based freshness、half-life 或 validity window |
| BeliefCapacityPolicy | active／retired entry 上限、eviction、provenance summary 上限 |
| BeliefPriorPolicy | 未來 personality prior；Phase2C.2 建議為 empty |
| BeliefModePolicy | actor-scoped OFF／OBSERVE_ONLY／GOAL_AWARE 與 boundary timing |

## 5. Update algorithm contract

這是 Phase2C.2 的 reference algorithm，不宣稱 production 已實作：

~~~text
for each BeliefKey with current entry:
  current = deterministicDecay(current, elapsedTicks, decayPolicy)

for each key in evidenceBatch:
  signal = sum(
    directionSign(e)
    * e.strength
    * e.reliability
    * freshnessFactor(e)
    * evidencePolicyWeight(e)
  )
  candidate = clamp(current + updateGain * clamp(signal, -1, +1), -scoreCap, +scoreCap)
  next = current + clamp(candidate - current, -maxDownDelta, +maxUpDelta)
  project(next) -> stance + abs(next) confidence
~~~

同一 tick 的 evidence batch 順序必須穩定，例如依 provenanceKey、category、target key 排序後聚合；不能讓 HashMap iteration order 或 diagnostics 影響結果。maxDownDelta 可以比 maxUpDelta 大以表達強反證，但仍應是 actor／proposition policy，而不是隱含常數。

## 6. Contradiction and competing beliefs

- 對同一 BeliefKey 的 CONTRADICT evidence 會降低 signed support，可能使 stance 從 SUPPORT 轉為 UNKNOWN，再轉為 OPPOSE；不刪除整筆 state。
- BREAKOUT_GENUINE 與 BREAKOUT_EXHAUSTED 是兩個 key，允許同時以不同 confidence 存在，供 actor 表達尚未解決的競爭解釋。
- 若產品需要互斥 propositions，互斥關係應在 catalog／policy 中明確定義，不得透過 global truth comparator 自動把其中一個抹除。

## 7. Decay and retirement

Decay 使用 observed tick，不使用 wall clock。不同 evidence category 可以不同 freshness profile；不得所有 belief 共用一個 .99。當：

- observedTick - lastEvidenceTick 超過 validity window，entry 可標 STALE；
- score 長期低於 active floor，entry 可轉 UNKNOWN；
- bounded capacity 需要淘汰，entry 可標 RETIRED，並只保留最小 metadata。

Retired／stale 不得自動生成 Goal 或交易；重新出現 evidence 時可依 policy 建立新的 active assertion，但不等於直接恢復舊 confidence。

## 8. Current repository mapping

| Domain model | 現況 evidence | 判定 |
|---|---|---|
| Observation | MarketSnapshot、OrderBook top/volume、MarketAnalyzer、event effect | 部分存在，但權限混雜，需 adapter |
| Evidence | BotDecision、indicators、event bias、trade／order observations | 來源存在，尚非 Belief evidence |
| Belief | BotSignalEngine／AdaptiveBotStrategy 暫存訊號 | 不持久、無 actor-private proposition contract |
| ActorBeliefState | 無 | P1 implementation gap |
| BeliefView | 無 | P1 future Goal seam gap |
| Memory | cooldown、peak、realized PnL 局部欄位 | 不可直接升格為 Memory |
| Relationship | 無正式 model | future gap |
| Truth comparator | 測試／debug 才可新增 | 不可成為 production dependency |

Phase2B 的 TacticalAssessment、Goal、Risk 與 ExecutionProposal 仍屬 execution domain；Belief 不取代它們，也不把 tactical signal 直接寫入長期 belief，除非後續 extractor 明確定義 evidence category 與 freshness。

## 10. Phase2C.2 implementation mapping

目前 production classes 位於 `StockMainAction.model.belief`；actor-specific extractor、adapter 與 runtime 位於 `StockMainAction.model.agent`。`ActorBeliefEngine` 只接受 immutable `Evidence`，不持有 `StockMarketModel`、`OrderBook`、`UserAccount`、`Trader` 或 `Order`。`BeliefView` 只提供 immutable snapshot/read projection；Goal policy 尚未接收它。

第一版 active entry cap 為 50、每 key provenance summary cap 為 3、diagnostic trace 為 bounded ring。Phase2C.2 不新增 persistence schema、Career save、Memory 或 Relationship。

## 9. Boundedness and persistence

第一版每名 named actor 的 active proposition 數量應有 policy cap，建議起始範圍為 10–50，預設可採 50；每個 key 只保留 bounded top contributors（建議 3）與 counters，不保留完整 raw snapshot history。這避免 tick×actor×stock 無界成長。

Persistence seam 只要求 snapshot／restore-friendly：

- schema version、owner actor ID、policy version、key、signed support／stance、confidence、lifecycle、ticks、bounded provenance 可序列化；
- 本 phase 不新增 DB、Career save format 或跨日 migration；
- intraday、cross-day、long-term retention 必須由後續 Career policy 分別核准。
