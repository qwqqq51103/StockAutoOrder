# Phase 2F.0 — Core Foundation Freeze Audit Report

日期：2026-09-14
分支：`codex/phase2b2-goal-aware-tactical-strategy`
Phase：`2F.0`
Scope：audit only；production code change=`0`

## 1. Executive Result

本 phase 完成 Core Foundation 的只讀 ownership、state、persistence-readiness、UI
boundary 與 future extension audit。現行 market/account/matching/settlement ownership
可保持：`OrderBook` 是唯一 matcher，`UserAccount / AccountLedger` 是唯一 writable
accounting truth，成交價由 committed fill 更新。baseline regression 沒有 P0 correctness
failure。

但 exact Save/Load continuation 尚未有足夠 foundation。找到兩個 P1：

- `P1-RNG-STATE-CAPTURE`：分散式 `java.util.Random` 僅有 startup seed，沒有 current
  state capture/restore。
- `P1-ORDER-SEQUENCE-CONTINUATION`：`Order.NEXT_SEQUENCE` 是 process-global static
  allocator，無法保證 restore 後新 equal-price order 的 FIFO continuation。

因此結論是：

```text
Phase2F.0 = FAIL
Foundation = FAIL_FOUNDATION
Core Foundation V1 = NOT_READY
Next = FOUNDATION_FIX
```

本報告沒有修正上述缺口，也沒有啟動 Phase2F.0.1、Phase2F.0.2、Phase2F.1、正式 UI、
Career、Memory、Relationship、Attention、third actor或任何 GOAL_AWARE default rollout。

## 2. Baseline

Audit 前 baseline：

```text
mvn -q test
Tests run: 501, Failures: 0, Errors: 0, Skipped: 2
```

這個數字是現行 repo 的真實 baseline，通過的是既有 unit/integration/long-run/invariant
範圍；它不包含 Save/Load、跨 process RNG state continuation 或 active order restore proof。

## 3. Audit Scope

審計了 `StockMarketModel`／tick、Stock、OrderBook、Order、Transaction、TransactionJournal、
UserAccount、AccountLedger、inventory、AgentIdentity、ImportantActorRegistry、各 actor
binding、AgentGoal／GoalProgress、Belief／Evidence／T+1 queue、Tactical／Risk／Execution／
OrderIntent、Retail、Institutional、MainForce、MarketMaker、Noise、ScenarioEventEngine、
RNG、GameSettings、initialization／close／restart、Swing UI、EDT、diagnostics與logging。

Static search 包含 Random families、UUID、serialization、Thread／Executor／lock、wall-clock、
actor/account identity comparison、price/account/goal direct mutation，以及 Swing listener／
timer。原有 dirty worktree 完整保留；本 phase只新增本 audit的兩份 Markdown。

## 4. Current Core Ownership Graph

```text
StockMarketModel
  ├─ Stock
  ├─ OrderBook ─ sole matcher / reservation / fill gateway
  │    └─ committed fill → UserAccount.settleTrade → Stock.setPrice
  ├─ UserAccount → AccountLedger ─ sole writable cash/stock truth
  ├─ TransactionJournal ─ bounded history, not complete truth store
  ├─ actor collections + ImportantActorRegistry + ActorIdentityResolver
  ├─ actor runtimes: observation/evidence/belief/goal/tactical/risk/execution
  ├─ ScenarioEventEngine ─ event state/effect, not price authority
  └─ scheduler + lifecycle lock + EDT publication

OrderIntent → actor gateway → OrderBook → Order / fill → settlement
fill → Stock / AccountLedger / TransactionJournal
fill → own execution observation queue → next tick cognition
```

目前未發現第二個 matcher、第二個 writable account 或正式 price truth。主要 foundation
問題是缺少跨上述 owner 的 Session continuation contract。

## 5. Authoritative State Inventory

| State | Current owner | Authority | Future persistence classification | Current result |
| --- | --- | --- | --- | --- |
| tick / trading-day position | `StockMarketModel` | authoritative | must persist | GAP |
| Stock price / previous / volume | `Stock`, price committed by `OrderBook` | market result | persist or rebuild from complete fills | owner PASS, restore GAP |
| working order levels/queues | `OrderBook` | authoritative | must persist exactly | GAP |
| order remaining/status/price | `Order` / `OrderBook` | authoritative | must persist | GAP |
| Order ID / owner binding | `Order` + trader/account reference | identity metadata | persist stable owner IDs and schema fields | GAP |
| FIFO sequence | `Order.NEXT_SEQUENCE` | authoritative matching input | persist and continue | P1 GAP |
| available/frozen cash/stocks | `AccountLedger` | authoritative | must persist atomically | GAP |
| market inventory | model aggregate from accounts | derived | recompute/validate | READY as derived |
| committed transactions | OrderBook settlement callback | history/result | bounded history or future event/aggregate | GAP/P2 |
| actor ID | `AgentIdentity` / registry | authoritative identity | persist stable IDs | READY |
| actor binding | model collections/resolver | runtime binding | persist/rebind by stable IDs | GAP |
| actor policy state | actor runtime/policy | continuation state | family-specific DTO | GAP |
| actor/event RNG state | model/components/actors | continuation state | exact capture/restore | P1 GAP |
| current Goal | actor Goal-aware runtime | authoritative actor intent | persist lifecycle state | GAP |
| pending Goal CREATE | Goal runtime | authoritative delayed transition | persist T+1 pending state | GAP |
| Goal progress | evaluator from settled account | derived | recompute | READY as derived |
| Belief entries | ActorBeliefEngine | actor-private state | minimal state | GAP |
| pending own-execution evidence | belief runtime | continuation state | preserve ordered queue | GAP |
| cognition mode | actor runtime | control state | explicit actor-scoped mode only | GAP |
| event frame/request/history | ScenarioEventEngine | active public context | versioned state | GAP |
| locks/executors/UI timers | runtime/UI | ephemeral | never persist | EPHEMERAL |
| diagnostics/logs | bounded private/history views | non-authoritative | optional bounded trace | P2 |

## 6. Persistent vs Ephemeral Classification

### Must persist for exact continuation

```text
schema/version/session metadata
tick and session/trading-day state
Stock state and committed-fill cursor
OrderBook working orders, FIFO sequence and owner/account bindings
Account available/frozen balances
stable actor IDs and actor/account bindings
all actor policy state and current RNG stream state
current Goal, pending T+1 CREATE, Goal sequence and lifecycle fields
minimal Belief state and pending observation queues
active event frame, sequence/request/cancel state and event RNG
determinism-affecting configuration
```

### Rebuildable derived state

Goal progress、aggregate market inventory、UI projections、charts、public summaries與 Career
statistics可由 authoritative state／future aggregates重建；不能由 restore code猜測缺失
欄位。

### Ephemeral

simulation thread、locks、executors、Swing components/timers、listeners、cache、object
references與 debug-only UI state不得進入 save format。

## 7. GameSession Boundary

目前沒有 first-class `GameSession` aggregate。`StockMarketModel` 同時持有市場、actors、
event engine、runtime modes與scheduler；`StockMarketSimulation.main()`又負責 settings與
Swing bootstrap。

判定：

```text
GameSession Aggregate = RECOMMENDED_ADAPTER_ONLY
```

未來可先以 thin adapter encapsulate existing owners，不需要重寫 OrderBook／AccountLedger。
但 adapter不能在 P1 RNG/sequence boundary未解決時宣稱可產生合法 exact snapshot。

## 8. Simulation Clock Ownership

`StockMarketModel.timeStep` 是唯一 simulation tick counter，`runSimulationTick()` 在
`simulationLifecycleLock` 下執行；scheduler只負責呼叫，不應成為 domain clock。`Clock` 被
注入 model，然後供部分 order/log timestamp使用；save boundary應以 simulation tick作
continuation identity，不以 wall-clock 恢復行為。

判定：clock owner清楚；trading-day/session clock尚未形成 persistence state，屬 P2 GAP。

## 9. Canonical Tick Ordering

現行 ordering清楚：

```text
timeStep++ / mode boundary
→ candle + ScenarioEventEngine.advance
→ market makers
→ noise traders
→ institutional actors
→ retail actors
→ MainForce
→ OrderBook.processOrders
→ AccountLedger settlement / Stock price commit
→ post-settlement Goal progress / Belief observation hooks
→ analyzer / UI EDT publication
→ inventory validation
```

同 tick 不允許 `fill → Belief → new Goal → Order` recursive loop；own fill observation在
後續 tick。tick ownership=`PASS`，canonical ordering=`CLEAR`。

## 10. Recommended Save Boundary

建議：

```text
POST_SETTLEMENT
```

需要在 `OrderBook` matching／settlement與必要 post-settlement runtime hooks完成後、UI
async publication前，由未來 `GameSession` 在 lifecycle lock下capture。這能使 save代表
一致的 committed tick prefix，而不是混入 EDT timer或下一 tick。

現況只確定 boundary，尚未有可執行 capture protocol。

## 11. Atomic Snapshot

目前 `Stock.snapshot()`、`AccountLedger.snapshot()`、`OrderBook.snapshot()`等是個別
read-only projections，但沒有跨 subsystem atomic snapshot、version stamp、validator或
restore。`GameSettings.save()`也只是直接寫 properties，非 live save且非 atomic replace。

因此：

```text
Atomic Snapshot Feasible = NO
```

未來要同時實作 logical tick atomicity與檔案 atomicity（temporary file、flush/close、
atomic replace/fallback、version/checksum/validation），本 phase不實作。

## 12. OrderBook Persistence

`OrderBook` 持有 buy/sell `TreeMap`、每價位 `Deque<Order>`、`ordersById`、engine lock、
matching mode與slippage。它是唯一 live matcher；`snapshot()`只輸出 active order projections，
沒有 restore gateway。`OrderSnapshot`缺少 stable owner/account ID、timestamp與部分重建所需
欄位。

判定：`OrderBook Restore = GAP`。補法應是 restore-aware factory/adapter，不能建立第二個
matcher或把 matching authority移到 persistence layer。

## 13. FIFO Restore

現行 FIFO 使用 price levels、queue與 immutable `Order.sequence`，current tests可證明 fresh
runtime 的順序；沒有跨 load後插入 equal-price order的驗證。sequence allocator是 process
global，故 exact FIFO restore=`GAP`、並構成 P1。

## 14. Order Identity / Sequence

`Order` constructor 以 `UUID.randomUUID()` 建立 ID，以 static `AtomicLong NEXT_SEQUENCE`
建立 sequence。existing ID可作為 persisted opaque ID，但沒有 stable actor/account ownership
欄位的完整 Order DTO，也沒有 restore-aware sequence allocator。UUID生成本身先列 P2
identity/replay metadata concern；sequence continuation列 P1。

## 15. Working Orders

`ordersById`只保存 working orders；terminal `FILLED`／`CANCELLED`／`REJECTED`或 remaining
zero 不應被當作 active obstruction。snapshot目前只涵蓋 active levels，沒有把它們重新
放回 live queue的 API，故 working-order restore=`GAP`。

## 16. Frozen Resources

submit/cancel/fill會由 OrderBook與AccountLedger共同管理 frozen cash/stocks；AccountSnapshot
可觀察 available/frozen totals。未來 restore必須同時重建 working orders與 frozen resources，
並核對每筆 reservation；目前沒有 coordinated restore/validator，故 `GAP`。

## 17. Transaction / Journal

成交真相在 OrderBook commit與AccountLedger settlement；`Transaction`保留 order/trader object
references，`TradeExecuted`是事件／投影資料，`TransactionJournal`是 bounded deque。它們不應
在 load後成為第二個 accounting或price truth。完整 transaction restore=`GAP`；未來可使用
stable DTO或append-only aggregate。

## 18. Accounting

`UserAccount` facade與`AccountLedger`唯一寫入帳本，使用 cents與available/frozen stocks，
settlement有lock ordering與immutable snapshots。沒有發現第二個 writable ledger。Accounting
owner=`PASS`，但無 public restore/fromSnapshot與stable account ID，accounting persistence=
`GAP`（P2）。

## 19. Inventory

`StockMarketModel.calculateMarketInventory()`從 MainForce、retail、user、market makers、
noise、institutional accounts的 available+frozen stocks聚合；它是 invariant check，不是
第二份可寫 inventory。Goal progress仍只看 settled holdings。inventory restore可由 accounts
recompute並 validate，但目前沒有 snapshot/restorer，判定=`GAP`。

## 20. Actor Identity

`AgentIdentity` immutable record 提供 stable `agentId`、display、category、legacyTraderId、
type與important flags；resolver支援 stable ID/legacy binding/object identity。current
重要 actor identity沒有 collision，`actor.kevin`、`actor.lao_wang`、`actor.black_shark_capital`
與`actor.yongsheng_investment`維持不變。

Actor identity restore方向=`READY`；restore implementation仍需另開 persistence phase。

## 21. Actor Registry / Binding

`ImportantActorRegistry`集中描述重要 actor；model在完成 actor collections後以 type/index/
legacy identity bind。這使 current runtime binding可工作，但沒有 save loader/factory把
stable ID重新綁回新 actor/account graph，且 index仍存在 legacy coupling。`Actor Binding
Restore = GAP`，可由 adapter／factory處理，不需要另造 actor truth。

## 22. Object Reference Risks

`Transaction`與`Order`含 live object references（trader/account/order互相關聯）；若直接
serialize object graph會把 lock、runtime與UI coupling一併帶入，並可能在 load後產生 stale
reference或第二份 truth。應保存 stable IDs與純值 DTO，再由 registry/account factory rebind。
現況未使用 Java serialization，boundary classification=`CLEAN`；未來 direct object graph
save是禁止事項。

## 23. AgentGoal Persistence

`AgentGoal` immutable record只含 goal identity、owner、symbol、type、settled baseline/target、
state、created/activated/updated ticks、reason與termination reason，不含 account/market/order
reference。現行 Goal lifecycle contract coherent；但 runtime沒有 snapshot/restore。current
Goal restore=`GAP`，應保留 typed lifecycle fields與 actor-private metadata，不從 UI或Belief
猜測。

## 24. Pending Goal CREATE

Lao Wang／Black Shark／generic runtime持有 pending CREATE與next Goal sequence；CREATE T在
T+1 activate，不能在 T提交 Goal-driven intent。pending CREATE是 authoritative continuation
state，現在沒有 restore API，故 `GAP`。load validator須檢查 proposal/activation tick與
duplicate ID，不能直接把 pending提升成 active。

## 25. Belief Persistence

`ActorBeliefEngine`持有 actor-private entries、last update tick、update count、contributors
與bounded lifecycle fields；runtime還有 next-tick observation queues。選擇：

```text
Belief Persistence Decision = PERSIST_MINIMAL
```

只存 exact continuation所需 current belief、ticks、必要 contributor/lifecycle data與 pending
queue，不存完整 debug trace、不將 Belief變正式 UI truth。現況無 transfer/restore API，為 GAP。

## 26. Evidence / T+1 Queue

own execution observation由 fill後送入後續 tick，避免 same-tick cognition recursion。Lao Wang
與 Black Shark runtime各有 current/next tick queue；queue ordering與消費 tick屬 continuation
state。現況沒有 capture/restore或 queue checksum，`T+1 Queue Restore = GAP`。

## 27. Cognition Modes

Belief modes為 actor-scoped runtime state：`BELIEF_OFF`、`OBSERVE_ONLY`、`GOAL_SHADOW`、
`GOAL_AWARE`；default仍 BELIEF_OFF，GOAL_AWARE explicit opt-in、tick boundary生效。mode
handoff會 reset/park private cognitive state，live Goal依既有 rollback contract處理。

模式本身的 runtime boundary清楚，但 saved mode／pending request／epoch沒有 persistence
contract，`Cognition Mode Restore = GAP`。BELIEF_OFF load後也必須不讀 retained Belief。

## 28. RNG Inventory

production `Random` 出現在：

- `StockMarketModel` master與`childRandom()`；
- `RetailInvestorAI`、`MarketBehavior`、`NoiseTraderAI`；
- `MainForceStrategyWithOrderBook`、`PersonalAI`；
- `InstitutionalTraderAI`、`InstitutionalDecisionSource`、`InstitutionalLegacyCadenceAdapter`；
- `ScenarioEventEngine`；
- `AdaptiveBotStrategy` dedicated activity random。

未發現 production `ThreadLocalRandom`、`Math.random`或 Java object serialization。UUID只用於
Order與`TradeExecuted` identity/correlation。審計 inventory=`INCOMPLETE`，因無 stream registry
與 current state capture。

## 29. RNG Ownership

master random在 model；child random於 initialize時由 parent draw出；部分 policy／actor／event
各自保有 Random。這些 stream對 tick continuation都是有意義的 domain state，但目前沒有
session-owned inventory、stable stream ID或集中 restore owner。判定=`AMBIGUOUS`。

## 30. RNG Restore

只保存 startup seed無法描述每個 stream在 tick T的 draw position。重新 new model或重新 new
event engine會產生 fresh streams，不等於從 T狀態繼續。此 finding影響 exact Save/Load、
replay與persistent world，且無法用普通 DTO補足：`java.util.Random` current state沒有本專案
API，reflection hack也不允許。判定=`GAP`，severity=`P1-RNG-STATE-CAPTURE`。本 phase不替換
Random implementation。

## 31. Events

`ScenarioEventEngine`持有 definitions、active frame、request/cancel state、event sequence、
bounded history與Random；`advance(tick)`以事件狀態與隨機選擇更新 frame，effect只改變 actor
context/behavior，不直接改 price。active frame/sequence/request/cancel/history policy與 RNG
都需 future restore；目前無 API，`Event Restore = GAP`。

## 32. MainForce

MainForce由 `MainForceStrategyWithOrderBook` 經 model建立，持有自己的 account/order gateway、
policy與Random。它仍共用 OrderBook/AccountLedger；未有 restore DTO/factory或 RNG state capture。
判定=`MainForce Restore = GAP`，不是現行 matching/account ownership defect。

## 33. MarketMaker

Market makers是 `MarketBehavior` list，經同一 model tick先提交雙邊訂單，並共用 OrderBook與
各自資金／持股 boundary。policy、inventory、working orders與Random均要在 future save中
分別還原；目前無 actor factory/state adapter，判定=`GAP`。

## 34. Institutional

Institutional actors由 `InstitutionalTraderAI` 管理；Black Shark與Yongsheng已有 stable ID、
Belief/Goal runtime與 production default rollback boundary，其餘 institutional維持 legacy。
這些 actor的 Goal/Belief/policy/cadence/RNG state目前都沒有 persistence restore；判定=`GAP`。
本 phase不開始新 institutional migration。

## 35. Retail

Retail actors由 `RetailInvestorAI` list管理；Kevin、Lao Wang已經有 actor-local Goal-aware／
Belief seams，其餘 retail仍 legacy。各 actor account binding、policy、open orders、Goal/Belief
（若 active）與 RNG需分開保存；目前無通用 persistence adapter，判定=`GAP`。既有 defaults與
rollback modes維持不變。

## 36. Configuration

`GameSettings` 只保存 startup seed、mode、speed、AI flags與elite count到
`.stock-main-action/game.properties`。它不是 live simulation save；`save()`直接 output stream
寫檔，沒有 version/checksum/atomic replace/corrupt-save recovery。configuration persistence
需與 session state分離，current=`GAP`。

## 37. Versioning / Migration

目前沒有 save schema/version、codec version、migration registry或 backward-compatibility
validator。future save必須明確區分 application settings、session snapshot與Career progression，
並以 versioned DTO migration，而不是 serialize live classes。判定=`Save Versioning = GAP`。

## 38. Serialization Boundary

production source未找到 `Serializable`、ObjectInputStream或ObjectOutputStream；這是正面訊號，
表示 domain目前沒有被 serializer coupling。未來仍必須維持：純值 snapshot/DTO→codec→repository，
禁止直接 serialize Swing、locks、executor、AI object graph或account references。判定=`CLEAN`。

## 39. Snapshot / Restore Layer

零散 immutable snapshots已存在（Stock、Account、OrderBook、BeliefView、runtime diagnostics），
但沒有 root snapshot、capture coordinator、restore coordinator、cross-owner validator或
rebind factory。判定：

```text
Snapshot Layer = GAP
Restore Layer = GAP
```

這是 P1 deterministic seam完成後的 Phase2F.1主要 scope，不在本 phase實作。

## 40. UI Mutation Audit

找到至少兩條 concrete legacy view→domain mutation paths：

1. `OrderViewer` 取消委託時直接呼叫 `orderBook.cancelOrder(orderId)`；
2. `MarketEventSettingsPanel` 透過 `Supplier<ScenarioEventEngine>`直接呼叫 event
   `update/request/cancel/reset`。

另有 controller→model setter/config path與model暴露 live mutable object getter。故：

```text
UI Direct Domain Mutation = 2+ concrete paths + live model mutators
```

不是 current P0；正式 UI前需 command facade。

## 41. UI Command Boundary

`StockMarketController`、`PersonalTradeCoordinator`／service已承擔部分 command協調，但
view仍能取得 domain mutator。判定=`NEEDS_ADAPTER`。未來 command只送 intent/validated
parameters，不讓 UI寫 account、price、Goal或matching state。

## 42. UI Query Boundary

views可從 model取得 Stock、OrderBook、account與部分 actor-derived data；list copy不代表
元素immutable。正式 UI需 query/projection facade，判定=`NEEDS_PROJECTION`。

## 43. Information Projection

目前正式 UI沒有證據顯示 raw BeliefView、confidence、GoalThesis、private GoalDecision、
private Goal或 unsubmitted NPC order；debug/test diagnostics仍是不同 boundary。Career UI
必須只給 public projection與玩家允許的 market trace。判定=`PASS`（formal UI尚未實作）。

## 44. Threading / EDT

simulation scheduler由 lifecycle lock串行；OrderBook有 engine lock與單一 publication executor；
model listener多經 `SwingUtilities.invokeLater`；Swing timers/coalescers在 EDT更新。當前
threading model=`CLEAR`，但 root snapshot必須在 tick boundary讀 immutable state，不可從 UI
timer拼接半個 tick。

## 45. Simulation Pause/Resume

`startAutoPriceFluctuation()`／`stopAutoPriceFluctuation()`與`close()`使用 lifecycle lock，
scheduler cleanup可理解；`setSimulationPeriodMillis()`在 lock內調整週期。沒有 first-class
save-aware pause boundary或 resume-from-snapshot contract，現況 reset/load=`REVIEW`／P2。

## 46. New Game / Reset

new game主要由 `StockMarketSimulation.main()` 建立 settings/model/view，model constructor與
`initializeSimulation()`建立 actor graph；沒有明確 in-place `newGame/resetSession` API。close
可停止 scheduler、OrderBook與provider，但不能證明 initialize重用舊 graph時所有 references
已完全隔離。判定：

```text
New Game Construction = SCATTERED
Reset Semantics = REVIEW
```

需由 future GameSession factory/disposal contract處理，不在此 phase修補。

## 47. Career Readiness

Career應由 Session authoritative state、settled transactions、account、events與 progression
aggregates衍生，不得建立第二個 account/portfolio truth。目前 exact continuation被兩個 P1
阻塞，且尚無 save/session aggregate；實作判定=`BLOCKED`，沒有開始 Career。

## 48. Memory / Relationship / Attention Readiness

觀察→evidence→belief邊界及 actor-private state提供未來 extension direction；Memory、
Relationship、Attention可作 bounded actor-private／observation pre-filter layer，不得成為
matching、account、risk或price owner。架構判定均為 `READY`（僅 readiness，不代表已實作或
本 phase開工）。

## 49. Third Cognitive Actor Readiness

stable `AgentIdentity`、actor-local Belief engine、Goal runtime、tactical/risk/execution
seams與 family adapters足以另開受控 third-actor phase；目前 registry仍是既有 descriptors，
沒有新增 actor。判定=`READY`，不等於現在 migration。

## 50. Diagnostics / Logging

Goal／Belief runtime diagnostics是 actor-private且有 bounded history/counters；market log與
TransactionJournal是觀測／history，不是第二 truth。production UI不應投影 raw private state。
現行 diagnostics boundary=`PASS`。未來 save validation/error report可引用 bounded diagnostic
code，但不可依賴 log文字恢復 domain state。

## 51. Validation / Corrupt Save

目前沒有 save format、root checksum、schema validator、cross-owner invariant validator、
corrupt-save quarantine或 atomic recovery。future validator至少需檢查：non-negative cash/
shares、frozen resource與working order一致、FIFO sequence唯一／遞增、Goal tick合法、stable
identity唯一、Belief queue tick合法、event/RNG state存在。判定=`GAP`。

## 52. Architecture Matrix

| Boundary | Current owner | Status |
| --- | --- | --- |
| market matching | `OrderBook` | PASS |
| accounting | `UserAccount / AccountLedger` | PASS |
| price commit | OrderBook committed fill | PASS |
| observation/evidence/belief | actor-local runtimes | PASS |
| Goal lifecycle | actor coordinator + typed mutation adapter | PASS |
| Tactical | existing tactical source | PASS |
| Risk/pause | risk policy/recovery | PASS |
| Execution/OrderIntent | execution strategy + actor gateway | PASS |
| session aggregate | none; model coordination center | RECOMMENDED_ADAPTER_ONLY |
| UI command/query | controller + live model API | NEEDS_ADAPTER/PROJECTION |
| persistence | none beyond startup settings | BLOCKED by P1 |

## 53. Persistence Matrix

| Area | Required future state | Current status |
| --- | --- | --- |
| tick/Stock | committed tick prefix | GAP |
| OrderBook/FIFO | working orders + exact sequence | P1 GAP |
| frozen resources | reservations + account balances | GAP |
| transactions | stable event/aggregate policy | GAP/P2 |
| actors | stable IDs + binding + policy/RNG | GAP; identity ready |
| Goals | current/pending/history/sequence | GAP |
| Belief | minimal state + queues | GAP |
| events | frame/request/sequence/RNG | GAP |
| Session | root capture/restore | GAP |
| codec/repository | version/atomic/corrupt recovery | GAP |
| UI | command/query/projection | NEEDS_ADAPTER/PROJECTION |

## 54. P0 Blockers

```text
P0 = 0
```

沒有發現 current price bypass、second matcher/account、negative shares、double settlement、
current actor identity collision、或 accepted path的 same-tick cognition recursion。這個結果
受 `501/0/0/2` baseline與production static audit支持。

## 55. P1 Blockers

### `P1-RNG-STATE-CAPTURE`

Class/field/runtime：`StockMarketModel.random`、`childRandom()`、actor/policy Random與
`ScenarioEventEngine.random`在建構時取得 seed，之後於 tick/event/actor decisions中消耗；
沒有 root capture/restore。Failure scenario是 save tick T後以同一 startup seed載入 T state，
下一 tick的 draw position與原 session不同。影響 exact Save/Load、replay、Career/world
continuation；普通 DTO無法從 `java.util.Random` current state推回，reflection也不是可接受
adapter。Severity P1。

### `P1-ORDER-SEQUENCE-CONTINUATION`

Class/field/runtime：`Order.NEXT_SEQUENCE`為 static `AtomicLong`；OrderBook依 immutable
sequence執行 equal-price FIFO，snapshot只有 active order values沒有 restore allocator。
跨 process load後 static counter從0開始，新 order可能拿到比 saved sequence=100更小的
sequence，改變 FIFO與後續 market path。影響 exact Save/Load、replay與persistent orderbook；
僅增加 DTO欄位無法控制 process-global allocator，需 Session-owned sequence seam。Severity P1。

## 56. P2 Backlog

P1 remediation完成後的順序：

1. versioned `GameSession` adapter、POST_SETTLEMENT root snapshot與restore validator；
2. OrderBook restore DTO/factory、stable owner/account fields、working queue/frozen-resource
   reconciliation；
3. AccountLedger restore factory與stable account ID；
4. actor registry rebind、family state DTO、Goal/Belief/T+1/event restore；
5. transaction aggregate/history policy、Career derived projection；
6. UI command facade、immutable query/projection與EDT snapshot seam；
7. new-game/reset/load failure lifecycle；
8. UUID/timestamp/schema/replay metadata hardening、bounded journal policy。

P2 不代表可在 Phase2F.0順手實作。

## 57. Frozen Subsystem Reopen Analysis

```text
Frozen Subsystems Requiring Reopen = NONE
```

沒有 concrete evidence要求重開 OrderBook、AccountLedger、AgentGoal、Risk、Execution、
Cognitive V1或 production defaults。P1 remediation是補 deterministic continuation ownership；
若實作必須變更 frozen domain ownership，另開 Architecture Decision與 phase。

## 58. Formal UI Readiness

架構上可由 command adapter + immutable public projection + EDT snapshot seam完成，且目前
沒有 private NPC cognition正式 UI leak：

```text
FORMAL_UI_ARCHITECTURE_READY
```

本 phase沒有新增 UI，也沒有把 raw NPC state公開。

## 59. Persistence Readiness

目前沒有 exact RNG/sequence continuation、root snapshot、restore layer、versioned codec、
repository或 atomic save；故：

```text
PERSISTENCE_ARCHITECTURE_BLOCKED
```

需先完成 Phase2F.0.1／2F.0.2，才回到 Phase2F.1 contract。

## 60. Career Readiness

Career architecture必須建立在可驗證的 Session continuation與derived aggregates上；目前
P1 blocker尚未解除，故：

```text
CAREER_ARCHITECTURE_BLOCKED
```

沒有開始 Career code、leaderboard、Memory、Relationship或Attention。

## 61. Regression

文件建立後的 final verification：

```text
mvn -q test                = 501 tests / 0 failures / 0 errors / 2 skipped (PASS)
mvn -q -DskipTests compile = PASS
git diff --check           = PASS
```

本次只新增 Markdown audit docs，沒有 production code 變更；既有 dirty worktree 內容均保留。
既有 regression failure 若出現，不會改 golden 或 production code 來掩蓋，會保留為未通過證據。

## 62. Foundation Decision

```text
Phase2F.0             = FAIL
Foundation Decision   = FAIL_FOUNDATION
Classification        = NEEDS_RECONCILIATION
P0                    = 0
P1                    = 2
Production code       = 0 changes
Core Foundation V1   = NOT_READY
```

現行 correctness foundation可保留，但 persistence-ready freeze不能通過；不能把缺少
continuation state誤寫成「未來可由同 seed猜回」。

## 63. Recommended Next

只建議下一步：

```text
FOUNDATION_FIX
  → Phase2F.0.1 — RNG Persistence / Continuation Seam
  → Phase2F.0.2 — Order Sequence Ownership / FIFO Continuation Seam
  → review / regression
  → 再考慮 Phase2F.1 — Persistence / Session Contract
```

本 report完成後停止。不得自動開始 Phase2F.1、正式 Save UI、Career、Memory、Relationship、
Attention、third actor或 default GOAL_AWARE rollout。
