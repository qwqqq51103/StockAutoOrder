# Phase 2C.1 — Belief Runtime Flow

日期：2026-09-13  
狀態：**RUNTIME DESIGN READY / LAO_WANG OBSERVE_ONLY WIRED / GOAL_AWARE DEFERRED**

本文件描述現況 tick、Phase2C.2 observe-only 接入點與未來 Goal-aware flow。Phase2C.2 已在 Lao Wang actor boundary 建立 runtime hook；它不改變既有 market／execution 順序，也不建立 Goal-aware hook。

## 1. Current runtime evidence

目前 StockMarketModel.runSimulationTick 的可觀察順序是：

~~~text
advance time
  -> candle / event state update
  -> market makers
  -> noise traders
  -> institutional actors
  -> retail actors
  -> MainForce
  -> OrderBook.processOrders(stock)
  -> settlement observers / inventories / listeners / analyzers
~~~

現況沒有通用 Belief stage。NamedAgentRuntime 目前在 actor decision boundary 組合 input、tactical、Goal、risk、execution；InstitutionalRuntime reuse 已完成，但 Belief／Memory／Relationship 仍是 phase gap。

因此本文件的 pre-decision Belief stage 是 target seam，不是現有行為的描述。

## 2. Target tick ordering

Phase2C.2 建議每個已啟用 actor 在自己的 actor boundary 採用下列順序：

~~~text
tick start
  -> establish immutable observation cut
  -> collect public + own observations
  -> EvidenceExtractor
  -> one pre-decision Belief update
  -> read-only BeliefView
  -> existing Goal evaluation / coordinator
  -> TacticalAssessment
  -> Risk
  -> ExecutionStrategy
  -> OrderIntent
  -> existing Trader gateway
  -> OrderBook matching
  -> UserAccount / AccountLedger settlement
  -> post-settlement observation capture
  -> queue post-settlement evidence for next tick
next tick
  -> apply queued settlement evidence before decision
~~~

核心規則：

- 每 actor 每 tick 最多一次 pre-decision update。
- post-settlement evidence 不在同一 tick 觸發第二次 Goal／execution decision。
- Belief engine 不反向呼叫 StockMarketModel、OrderBook 或 Goal coordinator。
- OrderBook 仍是唯一 matching engine；settlement 仍是唯一 accounting／price mutation path。
- Goal progress 仍只讀取 settled holdings；Belief 不得以 pending order 或 confidence 充當 progress。

## 3. Observation cut

ObservationAdapter 必須在 actor decision 前固定 tick cut：

1. 讀取 public market projection、public tape、aggregate depth、已送達 event/news。
2. 讀取該 actor own account、own order、上個 tick 已 settlement 的結果。
3. 產生 immutable ActorObservation，帶 observer stable ID、tick、phase。
4. 將缺失、未送達、不可見資料保留為 unknown／absent。
5. 以 deterministic key 順序輸出 facts。

同一 tick 中後續 actor 的 order、成交或 private state 不得藉由 reference aliasing 偷渡進先前 observation。未來若產品需要 intra-tick public update，必須另訂 observation phase，不得默默改變既有 snapshot 語意。

## 4. Event timing

目前 event state 在 actor decisions 前由 StockMarketModel 推進，且 role-specific Effect 可能作為 runtime input。Phase2C.1 不重構 ScenarioEventEngine，但 future adapter 必須把：

- actor 實際收到的 public event／news；
- event delivery tick；
- visibility；
- bounded public impact summary；

與 Layer 0 的 raw event truth 分離。Belief 只對已 delivered public projection 形成 evidence；未來 event、未送達 event、raw role-specific impact 不可進 Belief input。

## 5. Post-settlement handling

OrderBook.processOrders 完成後，settlement observer 可記錄：

- own order accepted／rejected／cancelled；
- own partial／full fill；
- own fill price／quantity；
- settled cash／settled holdings 的變化；
- order age 或 resource pressure 的公開／自有部分。

這些只形成下一 tick 的 OWN_EXECUTION／OWN_POSITION evidence。禁止在 processOrders 中途觸發 Belief update、再次呼叫 Goal、直接調整 confidence 或以未 settlement 的 freeze state 宣稱 progress。

## 6. Mode flow

### 6.1 BELIEF_OFF

~~~text
existing legacy / compatibility / goal-aware path
  -> existing decision and execution
  -> no observation adapter
  -> no evidence extraction
  -> no belief state read or write
~~~

OFF 必須與該 actor 原本 mode 完全對齊；Belief 不能因「只是旁路」偷偷消耗 RNG、改變 evaluation cadence、改變 collection ordering 或寫入 execution context。

### 6.2 OBSERVE_ONLY

~~~text
ActorObservation
  -> EvidenceExtractor
  -> ActorBeliefEngine
  -> private state / diagnostic trace
  -> discard BeliefView before existing Goal path
  -> existing execution unchanged
~~~

Observe-only 的 success criterion 不是「角色做出更好交易」，而是：Belief 形成可重播、可錯誤、可解釋的 private trace，且 control／candidate 的 price、order、account、settlement、Goal 與 RNG fingerprint 相同。

### 6.3 GOAL_AWARE

~~~text
ActorObservation
  -> EvidenceExtractor
  -> ActorBeliefEngine
  -> immutable BeliefView
  -> GoalPolicy / GoalCoordinator
  -> Tactical / Risk / Execution
  -> existing OrderIntent / OrderBook path
~~~

GOAL_AWARE 不是 Phase2C.1 或 Phase2C.2 的預設。它必須在 observe-only evidence、boundary tests、rollback tests 與 actor-specific activation contract 通過後，對單一 actor opt-in。

## 7. Goal integration seam

既有 AgentGoalPolicy 可以保留目前 overload。未來新增的 seam 應是 adapter／input record，例如：

~~~text
BeliefAwareGoalInput {
  AgentRuntimeContext runtimeContext;
  AgentGoal goal;
  BeliefView beliefs;
}
~~~

Goal policy 只讀取 BeliefView；不接 ActorBeliefState，不接 ObservationAdapter，不接 truth source。Goal coordinator 繼續負責 create／pause／resume／complete／expire 等 lifecycle；Belief 只能影響 future policy evaluation，不可直接建立 Goal。

## 8. Same-tick recursion guard

禁止下列路徑：

~~~text
Belief update
  -> Goal creates order
  -> same tick settlement / event mutation
  -> Belief update again
  -> Goal creates another order
~~~

實作應以 tick + phase token 或 decision cycle ID 保證：

- 一個 actor 在一個 pre-decision tick 只有一個 belief update；
- post-settlement update 只 queue next-tick evidence；
- diagnostics 不會因讀取造成 update；
- Goal policy 不得回呼 engine update。

## 9. Determinism and RNG

Belief update、observation sorting、evidence aggregation、decay、mode switch 與 diagnostics 都必須 deterministic：

- 不新增 Random；
- 不以 random perception noise 取代錯誤 belief；
- 不用 HashMap iteration order 作為 evidence order；
- 不讓 debug／trace 取樣消耗 actor-owned RNG；
- 不讓 observe-only candidate 改變 legacy route 的 RNG draw order；
- fixed seed 重播應得到相同 belief trace 與相同 market fingerprint。

若 future product 要加入 perception noise，必須使用明確 actor-owned random stream、版本化 draw contract、rollback plan；本 phase 不允許。

## 10. Performance and state bound

建議 Phase2C.2：

- 只選一個 named actor；
- active proposition 上限先採 policy cap 50 以內；
- 每 key 保留最多 3 個 evidence contribution summary；
- 每 actor 每 tick 一次 extraction/update；
- 不保存完整 raw observation history；
- diagnostics 使用 bounded ring buffer 或 summary；
- background actors 先維持 BELIEF_OFF。

若執行時間或記憶體超過 budget，優先縮小 observation vocabulary、proposition cap 與 diagnostics retention，不得取消 ownership boundary。

## 11. Rollback sequence

Mode 變更在 tick boundary 套用：

~~~text
candidate ON
  -> observe / update private belief
  -> verify no market effect
  -> switch BELIEF_OFF
  -> skip all observation / update / read
  -> legacy / frozen route
~~~

保留 inactive private state 可以支援 debug 或後續 resume，但 OFF route 不讀取它。若日後允許 ON 恢復 retained state，必須以 state schema version、last processed tick、policy version 與 explicit resume policy 驗證；不能由 singleton 或 global cache 自動恢復。

## 12. Future execution boundary

即使 GOAL_AWARE 將 BeliefView 傳給 Goal，最終路徑仍必須是：

~~~text
Goal + TacticalAssessment + Risk
  -> GoalAware*ExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing Trader gateway
  -> OrderBook
  -> AccountLedger / UserAccount settlement
~~~

Belief 不建立第二個 planner、不直接呼叫 OrderBook、不直接改 price，不把 confidence 當作成交保證。

## 13. Phase2C.2 verified runtime

目前實際順序為：

~~~text
tick start
  -> apply Lao Wang Belief mode at boundary
  -> existing public/own MarketSnapshot cut
  -> ActorObservationAdapter
  -> queued prior-tick own execution + current observation
  -> one LaoWangBeliefExtractor / ActorBeliefEngine update
  -> discard BeliefView
  -> unchanged Lao Wang legacy or Phase2B candidate execution
  -> OrderBook.processOrders / settlement
  -> queue own committed fills for next tick
~~~

`BELIEF_OFF` 在 pre-decision 不建立 adapter、不呼叫 extractor、不讀 engine view；`OBSERVE_ONLY` 的 diagnostics 只供 package-local tests/support，未進正式 UI。`GOAL_AWARE` 仍被明確拒絕，沒有 Belief → Goal recursion。
