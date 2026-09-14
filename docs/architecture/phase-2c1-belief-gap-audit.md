# Phase 2C.1 — Belief Gap Audit

日期：2026-09-13  
範圍：repository truth、architecture readiness、Phase2C.2 prerequisite  
版本：v1

本 audit 只評估 Phase2C Belief foundation 的缺口，不重新打開 Phase2B，也不把既有 phase 的歷史「NOT_STARTED」文字改寫成錯誤的完成宣稱。

## 1. Audit conclusion

- Phase2C.1 architecture／contract 設計：**PASS**。
- 本 phase production Java delta：**0**。
- Phase-scoped P0 blocker：**0**。
- Phase-scoped P1 implementation prerequisite：**8**。
- P2 safe defer：**8**。
- P3 optional：**6**。
- Existing project risk register 的 G-09 Event／News separation 仍可維持既有 P0 產品風險排序；本 audit 將其拆成 Phase2C implementation prerequisite P1-EVENT-01，並沒有降低既有風險等級。
- P1 缺口不是本 phase 的失敗；它們是 Phase2C.2 開始 production implementation 前必須逐項消化的工作。

## 2. Evidence inspected

### 2.1 Architecture and GDD

- docs/architecture/current-state.md：StockMarketModel 同時擁有市場、撮合、actor、事件、分析與 UI callback；現行 tick 沒有 Belief stage。
- docs/architecture/target-architecture.md：已描述 World → MarketObservation → intelligence → agent private domains → Goal → OrderIntent → gateway → OrderBook → settlement。
- docs/architecture/domain-model.md：Belief 目前只有 BotSignalEngine／AdaptiveBotStrategy 的近似映射；Memory、Relationship、News、Attention、Career persistence 仍為 gap。
- docs/architecture/gaps.md：G-04 Belief、G-05 Memory／Relationship、G-06 Attention、G-13 cross-day persistence 未完成。
- docs/gdd/04-player-information-and-inference.md：玩家應由痕跡推理，不看 NPC truth。
- docs/gdd/06-events-news-and-market-stories.md：event、news、story 必須分離；不同 actor 可以得到不同資訊與解讀。
- docs/gdd/07-career-long-term-world.md：跨日 state、memory、relationship 是未來 long-term seam。
- docs/gdd/09-next-phase-gameplay-plan.md：Belief → Goal 的玩法方向是目標設計，不是目前 implementation。

### 2.2 Runtime and domain classes

已檢查：

- AgentRuntimeContext、InstitutionalRuntimeInput、InstitutionalExecutionContext；
- MarketSnapshot、StockMarketModel.createInstitutionalMarketSnapshot；
- NamedAgentRuntime、AgentGoalPolicy、AgentTacticalPolicy、AgentRiskPolicy；
- TacticalAssessment、MarketEventDefinition、ScenarioEventEngine；
- InstitutionalOpenOrderSnapshot、OrderBook snapshot/top/volume API；
- NamedAgentSettlementObserver、Transaction attribution；
- phase-2b common runtime、phase-2b closure contract 與 Phase2B reports。

結論：existing runtime 已有 immutable execution context、stable actor identity、owner-filtered own open-order projection、Goal／Tactical／Risk／Execution separation，以及 OrderBook／AccountLedger invariant evidence；但尚未有 Belief-specific observation、state、view 或 mode。

## 3. Gap classification

### P0：本 phase scope 內阻止 architecture contract 成立

**0 筆。**

本 phase 能在不宣稱 runtime 已實作的前提下，先定義 contract、boundary、ownership、flow 與 migration gate。OrderBook、UserAccount／AccountLedger、price、stable identity 與 formal UI boundary 的硬不變量已被現有 Phase2B contract 與本 phase 文件列為不可破壞 guardrails。

### P1：Phase2C.2 開始前必須處理的 implementation prerequisite

| ID | 缺口 | 現況證據 | 影響 | Phase2C.2 前置處置 |
|---|---|---|---|---|
| P1-OBS-01 | 沒有 actor-scoped ActorObservation aggregate | AgentRuntimeContext 是 execution-shaped；MarketSnapshot 混有 own account fields | Belief 可能讀到過寬或混合 input | 建立 immutable observation projections + adapter |
| P1-OBS-02 | MarketSnapshot public／own 權限未拆開 | MarketSnapshot 同時有 market indicators 與 funds/stocks/average cost/open orders | 同一 snapshot broadcast 會造成 information leak | 分拆 PublicMarketObservation、OwnAccountObservation、Derived projection |
| P1-INFO-01 | 缺少 redacted public OrderBook projection | OrderBook.snapshot() 含 order identity／trader type；只有 top/volume 可直接使用 | 直接讀 snapshot 會看到他人 private order metadata | 建立 PublicOrderBookObservation；own order 維持 owner filter |
| P1-EVENT-01 | Event truth 尚未與 public News／delivery fully split | getEventEffect 直接以 role／actor 供 runtime | raw effect 不能成為公共 belief evidence | 建立 PublicEventObservation seam；不在此 phase 重構事件引擎 |
| P1-STATE-01 | 沒有 ActorBeliefState／engine／bounded store | repository 沒有 persistent proposition store | 無法形成錯誤且可衰減的 actor-private belief | 先做純 domain update／decay／view |
| P1-TICK-01 | runSimulationTick 沒有 pre/post belief hook | current path 直到 OrderBook settlement 才結束 | 可能重複決策或把未 settlement 當 evidence | 加入 tick boundary、pre-update once、post-settlement queue |
| P1-GOAL-01 | Goal policy 沒有 BeliefView input seam | AgentGoalPolicy 目前接受 runtime／tactical，無 read-only belief input | GOAL_AWARE 會被迫讀 mutable state 或重寫 Goal | 新增 future input adapter／overload；本 phase 不接行為 |
| P1-TEST-01 | 沒有 Belief-specific test harness | 現有 tests 覆蓋 market/account/strategy，但無 false belief／decay／boundary suite | 無法證明 observe-only 不改行為 | 建立 pure domain、boundary、determinism、rollback tests |

### P2：可安全延後，不阻止第一個 observe-only slice

| ID | 缺口 | 延後理由 |
|---|---|---|
| P2-PERSIST-01 | Career／跨日 storage | 本 phase 只要求 snapshot-friendly seam，不新增 DB |
| P2-MEM-01 | Memory evidence source implementation | contract 預留 MEMORY，不依賴 Memory class |
| P2-REL-01 | Relationship prior／weight | 先以 actor policy weight，不引入 relationship aggregate |
| P2-ATTN-01 | Attention／what to inspect | observe-only 第一版可用固定 bounded observation set |
| P2-PLAYER-01 | PlayerHypothesis | PLAYER subject 只定義 key；不實作 player inference |
| P2-MULTI-01 | Multi-stock／regime catalog | 先用可擴充 subject／proposition key，不做全市場 engine |
| P2-UI-01 | Formal UI／Career ViewModel | boundary 先封閉，正式 UI 不讀 private state |
| P2-CATALOG-01 | 完整 personality prior／evidence tuning catalog | Phase2C.2 先用 empty prior、明確 test policy |

### P3：可選或不在 foundation gate

| ID | 缺口 | 判定 |
|---|---|---|
| P3-NARRATIVE-01 | raw evidence narrative／完整歷史 | Memory／story layer，不是 current belief |
| P3-PROB-01 | full Bayesian／probabilistic inference | 不符合 V1 可解釋 bounded 優先順序 |
| P3-NOISE-01 | perception noise | 會引入 RNG contract，V1 不需要 |
| P3-IDENTITY-01 | 完整公開 actor identity resolution | 必須由產品 visibility policy 另行核准 |
| P3-STORY-01 | 直接把 belief 轉成 pump/dump/story label | story 是多角色互動結果，不是單一 belief truth |
| P3-TUNING-01 | 大規模 decay／confidence tuning dashboard | activation 後才有足夠 evidence |

## 4. Existing boundary risks retained

下列既有 project-level risk 不因本 audit 被降級：

- G-09 Event／News 未完整分離；
- G-10／G-15 price、matching、account、inventory invariant；
- G-16 Career／Sandbox truth isolation；
- G-02 named identity。

本 phase 的文件只提供 Belief implementation 所需的 reconciliation target；任何 Phase2C.2 code 必須在 implementation report 中重新引用這些 risk 與 acceptance evidence。

## 7. Phase2C.2 reconciliation addendum

本節是對上述 Phase2C.1 gap baseline 的現況更新，不改寫原始 audit 結論：

| Gap | Phase2C.2 現況 | 判定 |
|---|---|---|
| P1-OBS-01 | `ActorObservation` 與 immutable typed projections 已建立，僅由 Lao Wang adapter 使用 | RESOLVED FOR V1 |
| P1-OBS-02 | `MarketSnapshot` 已經 adapter split 成 public／own／derived projection；execution snapshot 本身保留 | RESOLVED FOR V1 |
| P1-INFO-01 | 使用 aggregate `PublicOrderBookObservation`；未呼叫 `OrderBook.snapshot()`，own order 另行 owner-filter | RESOLVED FOR V1 |
| P1-EVENT-01 | 建立 `PublicEventObservation`；raw `Effect.Impact` 不進 Belief | RESOLVED_WITH_LIMITED_SEAM |
| P1-STATE-01 | bounded `ActorBeliefState`／engine／decay／view 已實作 | RESOLVED FOR V1 |
| P1-TICK-01 | tick-boundary mode、一次 pre-decision update、post-settlement next-tick queue 已實作 | RESOLVED FOR V1 |
| P1-GOAL-01 | 只保留 immutable `BeliefView` future seam，沒有 Goal production route | DEFERRED_WITH_SAFE_SEAM |
| P1-TEST-01 | pure/boundary/parity/long-run test harness 已建立；正式 Phase2C.3 characterization 尚未開始 | RESOLVED_FOR_2C2 / CHARACTERIZATION_DEFERRED |

Phase2C.2 的剩餘限制是 event/news 仍非完整 News domain、Belief 不 persistence、只接 Lao Wang、extractor vocabulary 仍是 V1 bounded slice；這些不是本 phase 偷渡完成的功能。

## 5. Recommended reconciliation order

1. 先完成 pure Belief domain value、update、decay、View 與 deterministic tests。
2. 建立 actor-scoped observation projections；先處理 MarketSnapshot split 與 public orderbook redaction。
3. 建立 public event/news delivery adapter，不把 raw Effect broadcast。
4. 接一名 actor 的 OBSERVE_ONLY route，保留 BELIEF_OFF control。
5. 驗證 no-RNG-drift、no-account-mutation、no-UI-leak、false belief、same observation different actor。
6. 只有上述 gate 通過後，才評估 GOAL_AWARE seam；Memory／Relationship／Career save 另 phase 處理。

## 6. Classification rule for future changes

若 implementation 發現：

- Belief 必須讀取全局 model／other actor private state；
- Belief engine 必須直接改 Goal／OrderBook／AccountLedger；
- observe-only 無法保持 control fingerprint；
- public event／order boundary 仍無法裁切；
- 一個 tick 必須進行多次 hidden re-decision；

則應將該 issue 升級為 P0 architecture review，停止該部分，不得以 workaround 偷渡。
