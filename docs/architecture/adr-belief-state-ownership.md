# ADR — Belief State Ownership and Observation Boundary

日期：2026-09-13  
狀態：**ACCEPTED FOR PHASE2C.2 DESIGN / NOT IMPLEMENTED**  
編號：ADR-BELIEF-STATE-OWNERSHIP

## Context

Phase2B 已證明 named-agent runtime 可以在保留既有 OrderBook、UserAccount／AccountLedger、stable actor identity、Goal／Tactical／Risk／Execution boundary 的前提下遷移。Phase2C 要加入可能錯誤的 Belief，但目前 repository 的 MarketSnapshot、event effect、OrderBook snapshot 與 StockMarketModel 都含有比單一 actor 應得更多的資訊。

若 Belief state 放在 StockMarketModel、OrderBook、AccountLedger 或 global cache，會造成：

- actor 之間共用或污染 private inference；
- Belief engine 取得未送出的 order、其他 portfolio 或 raw event truth；
- Career UI 可能沿既有 model getter 洩漏 NPC private state；
- Goal／execution 直接依賴 mutable global state；
- rollback 無法證明不影響既有 runtime。

## Current-state evidence

- AgentRuntimeContext、InstitutionalRuntimeInput 與 InstitutionalExecutionContext 是 immutable execution-shaped inputs，不是 Belief observation。
- MarketSnapshot 混有 public market indicators 與 own account fields。
- OrderBook.snapshot() 可看見所有 order 的內部欄位，不能直接作 actor-safe public observation。
- StockMarketModel.getEventEffect(...) 目前供 role-specific runtime 使用，不等於 Public News／delivery model。
- 目前沒有 ActorBeliefState、BeliefView、proposition store 或 Belief mode。
- Phase2B reports 已保留 Career UI private-state boundary、OrderBook sole matching 與 AccountLedger sole accounting invariant。

## Decision

### 1. State ownership

每名 actor 各自擁有一個 actor-private、bounded 的 ActorBeliefState。它由 actor-scoped BeliefEngine／runtime 持有，不放在：

- StockMarketModel；
- OrderBook；
- UserAccount 或 AccountLedger；
- global database aggregate；
- formal UI ViewModel；
- shared singleton。

Owner identity 使用 stable actor ID。State 只由該 actor 的 observation／evidence pipeline 更新。

### 2. Input boundary

BeliefEngine 只接受 immutable ActorObservation 與 actor policy。它不得直接依賴 StockMarketModel、OrderBook、UserAccount、Trader、其他 actor runtime 或 raw event truth。

ObservationAdapter 負責把 Layer 0 truth 投影成：

- public market／trade flow／aggregate orderbook；
- delivered public event／news；
- own account／own orders／own execution；
- 明確標示 derived 的 market facts。

### 3. Read boundary

Goal、Tactical、Risk 與 diagnostics 只可取得 immutable BeliefView；不提供 mutable store、raw evidence history、truth comparator、global model getter 或其他 actor state。

Belief 只提供 information input，不直接建立 Goal、OrderIntent、price 或 settlement。

### 4. Mode and rollback

Belief mode actor-scoped，最小集合為 BELIEF_OFF、OBSERVE_ONLY、GOAL_AWARE：

- BELIEF_OFF：不觀察、不更新、不讀取，走現有 legacy／compatibility／goal-aware execution path。
- OBSERVE_ONLY：更新 private state，但 BeliefView 不進 Goal，市場與帳務結果必須與 control 相同。
- GOAL_AWARE：後續 phase 才可把 immutable BeliefView 傳給 Goal policy，且必須保留 OFF rollback。

Mode 只在 tick boundary 切換。可保留 inactive state 供受控 debug，但 OFF route 不得讀取它；ON resume semantics 必須由 activation contract 另行批准。

### 5. Invariants

本 decision 不改變：

- OrderBook 是唯一 matching engine；
- UserAccount／AccountLedger 是唯一 writable accounting truth；
- price 只能由實際成交改變；
- Goal progress 只使用 settled holdings；
- actor.kevin 等 stable identity；
- private Goal／Tactical／Risk／Belief 不進正式 UI；
- diagnostics 不新增 Random draw。

## Alternatives considered

### A. 把 Belief 放在 StockMarketModel

拒絕。這會讓 world owner 變成 actor-private inference owner，最容易造成 cross-actor leakage 與 global mutable state。

### B. 直接讓 BeliefEngine 讀 StockMarketModel getter

拒絕。這是 omniscient shortcut，無法證明 information boundary，也會把 snapshot 權限與 domain inference 綁死。

### C. 以單一 actor score／BotSignalEngine 取代 proposition model

拒絕。單一 bullish score 無法表達競爭命題、subject identity、contradiction、unknown 或 bounded evidence provenance。

### D. 立即把 BeliefView 接進所有 Goal

拒絕。需要先完成 observe-only、false belief、same-observation-different-actor、no-RNG-drift、rollback 與 UI boundary evidence；全角色 migration 不在 Phase2C.1。

## Trade-offs

- 需要新增 observation adapter 與 redaction projection，短期 class／contract 數量增加。
- Actor-private store 比 global score 有較高測試與 persistence 成本，但可以保留錯誤、actor 差異與 rollback。
- Observe-only 第一版不會立即改變玩法行為，但可以先驗證 information quality 與 belief dynamics。
- retain-but-inactive rollback 簡化 debug continuity；resume state 可能帶來版本／seed差異，因此不預設自動 resume。

## Migration

1. 實作純 domain value、evidence update、decay、BeliefView 與 bounded store。
2. 將 MarketSnapshot 拆成 public／own projection；建立 redacted public orderbook。
3. 建立 public event／news delivery adapter。
4. 以一名 actor 開 OBSERVE_ONLY，並以 BELIEF_OFF 作 fixed-seed control。
5. 通過 deterministic、boundary、immutability、no-RNG-drift、no-account-mutation tests。
6. 後續才評估單一 actor GOAL_AWARE；不得因觀察 evidence 直接建立 Goal。

## Compatibility and rollback

- Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三種既有 execution mode 不刪除、不改名。
- Belief default 為 BELIEF_OFF；其他 actor 維持既有 behavior。
- 若 observe-only 造成任何 market／account／RNG fingerprint difference，停用該 actor Belief mode，回到 OFF，不修改 OrderBook 或帳務以補償。
- 若 private state schema 不相容，丟棄或隔離 inactive state，不將舊 state 強行套到新的 Goal behavior。
- 任何 GOAL_AWARE activation 都必須 actor-scoped、可回退且有 frozen contract。

## Reopen triggers

下列任一情況發生時，必須重新做 architecture review：

- 不使用 adapter 就無法實作 Belief；
- Belief 需要其他 actor private data 或未來 event；
- Goal 需要 mutable Belief state；
- observe-only 改變 control market／account／RNG fingerprint；
- Belief state 無法 bounded 或無法 versioned snapshot；
- Career UI 需求要求顯示 raw NPC Belief／confidence／evidence；
- 需要引入 perception random stream 或跨執行緒 shared state。


