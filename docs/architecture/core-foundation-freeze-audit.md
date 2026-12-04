# Phase 2F.0 — Core Foundation Freeze Audit

日期：2026-09-14
分支：`codex/phase2b2-goal-aware-tactical-strategy`
審計性質：只讀 architecture / ownership / persistence-readiness / UI-readiness audit
審計結論：`FOUNDATION_FIX_REQUIRED`
Production code 變更：`0`

## 1. Executive decision

本次審計沒有發現目前已運行的市場撮合、帳務結算、持股安全或價格更新存在
P0 correctness defect。`OrderBook`、`UserAccount / AccountLedger` 與實際成交價格
的現行 ownership 可以繼續作為 Core Foundation 的基礎。

但是，審計找到兩個具體 P1 foundation blocker：

1. `P1-RNG-STATE-CAPTURE`：模擬與事件／Actor policy 使用多個分散的
   `java.util.Random`，目前只保存 startup seed，沒有 tick 內部 RNG state 的 capture／
   restore seam。以相同 seed 重新建構不能保證 Save/Load 後的下一個 tick 與原執行完全
   相同。
2. `P1-ORDER-SEQUENCE-CONTINUATION`：`Order.NEXT_SEQUENCE` 是 process-global
   `AtomicLong`。`OrderBook` 依 `Order.sequence` 執行 price-time priority，但目前沒有
   Session-owned sequence allocator 或 restore API；跨 process load 後新委託可能拿到比
   已載入 working order 更小的 sequence，破壞相同價格下的 FIFO continuation。

這兩項不是用 DTO、檔案格式或 UI adapter 就能安全掩蓋的欄位缺失，而是 continuation
ownership boundary 缺失。因此本階段不能宣告 `PASS_FOUNDATION`，也不能開始
Phase2F.1 persistence implementation。

```text
P0 = 0
P1 = 2
P2 = multiple, documented below
P3 = non-blocking cleanup only

FOUNDATION_FIX_REQUIRED
```

本文件只記錄現況、證據、缺口與最小後續 remediation scope；沒有修改任何 production
class，也沒有執行 Phase2F.1、Save/Load、正式 UI、Career 或其他 actor migration。

## 2. Audit scope and evidence

### 2.1 規範與文件

審計使用：

- `C:\Users\chiat\.codex\AGENTS.md`
- `C:\Users\chiat\Desktop\自動掛單版本\AGENTS.md`
- `docs/architecture/current-state.md`
- `docs/architecture/target-architecture.md`
- `docs/architecture/gaps.md`
- Phase2C / Phase2D implementation reports 與現有 source/test
- 使用者提供的 Phase2F.0 authoritative specification

### 2.2 審計範圍

已檢查 Simulation/Tick、`StockMarketModel`、`OrderBook`、`Order`、`Transaction`、
`TransactionJournal`、`UserAccount`、`AccountLedger`、inventory、actor identity／
registry、`AgentGoal` lifecycle、Belief／Evidence、Tactical／Risk／Execution／
`OrderIntent`、Retail、Institutional、MainForce、MarketMaker、Noise、Events、RNG、
UI/model boundary、diagnostics、configuration、initialization、close／restart。

Static audit 也覆蓋 `Random`、`ThreadLocalRandom`、`Math.random`、UUID、Java
serialization、Swing Timer、Thread／Executor、locking、wall-clock calls、actor/account
identity comparison，以及 `setPrice`、account mutation 與 UI listener／timer。

### 2.3 Baseline

在本 audit 文件建立前執行的 baseline：

```text
mvn -q test
Tests run: 501, Failures: 0, Errors: 0, Skipped: 2
```

此 baseline 證明現行測試範圍內的 regression 與 invariants 維持通過；它不等同於
Save/Load continuation、跨 process FIFO continuation 或 RNG state restore 已被證明。

工作樹原本已有 Phase2B～Phase2D 相關 dirty changes。本 phase 保留該狀態，沒有
reset、clean、checkout、restore 或覆蓋非本次文件的修改。

## 3. Current ownership graph

```text
StockMarketModel
  ├─ one Stock
  ├─ one OrderBook ───────────── sole matching engine
  │    ├─ working order levels / FIFO queues
  │    ├─ order reservation / cancellation
  │    └─ fill commit → UserAccount.settleTrade → Stock.setPrice
  ├─ UserAccount / AccountLedger ─ sole writable cash/stock truth
  ├─ TransactionJournal ─ bounded committed-transaction history / audit view
  ├─ actor collections and ImportantActorRegistry
  │    ├─ AgentIdentity / stable actor IDs
  │    ├─ RetailInvestorAI / PersonalAI / NoiseTraderAI
  │    ├─ InstitutionalTraderAI
  │    ├─ MainForceStrategyWithOrderBook
  │    └─ MarketBehavior / MarketMaker
  ├─ actor-local runtimes
  │    ├─ Observation → Evidence → Belief
  │    ├─ Goal / AgentGoal lifecycle
  │    ├─ TacticalAssessment
  │    ├─ RiskAssessment / RiskRecoveryPolicy
  │    └─ ExecutionProposal → OrderIntent gateway
  ├─ ScenarioEventEngine ─ public event context/effects, not price authority
  └─ scheduler / lifecycle lock / UI EDT notifications

OrderIntent → actor order gateway → OrderBook → committed fill
committed fill → AccountLedger/UserAccount + Stock + TransactionJournal
committed fill → own execution observation queue → next tick cognition
```

Ownership conclusion：目前沒有找到第二個 matching engine、第二個 writable account 或
第二個正式價格 truth。真正需要補強的是「上述 owners 如何形成一個可原子 capture／
restore 的 Session boundary」，而不是把 ownership 移到 UI、Goal、Belief 或事件。

## 4. Canonical tick order and save boundary

### 4.1 現行 tick order

`StockMarketModel.runSimulationTick()` 在 `simulationLifecycleLock` 下執行，現況順序為：

```text
1. timeStep++
2. 在 tick boundary 套用 actor mode request
3. 更新 candle tracker / event state
4. market makers 提交訂單
5. noise traders 提交訂單
6. institutional actors（含 Black Shark / Yongsheng branch）決策
7. retail actors（含 Kevin / Lao Wang branch）決策
8. MainForce 決策
9. OrderBook.processOrders(stock)
10. OrderBook fill commit / AccountLedger settlement / Stock price update
11. post-settlement Goal progress、Belief queue 與 execution observation hooks
12. analyzer / model listener / Swing EDT notifications
13. market inventory validation
```

在同一 tick 內，actual fill 不會同步回到同一 tick 的 Belief→Goal→Order recursion；
own execution observation 進入後續 tick queue。新增 actor cognition 不得繞過這個順序。

### 4.2 建議 Save boundary

建議未來的 canonical logical snapshot boundary 為：

```text
POST_SETTLEMENT
```

也就是第 11 步的必要 post-settlement domain hooks 完成後、第 12 步 UI asynchronous
publication 之前，在 `simulationLifecycleLock` 內由未來 `GameSession` 取得 immutable
snapshot。這樣可同時包含：

- 已更新的 `timeStep`、Stock state 與 committed fills；
- AccountLedger 的 available/frozen cash/stocks；
- OrderBook working orders、FIFO sequence、reservation/frozen resource；
- actor Goal、pending T+1 CREATE、Belief queue、event frame 與 RNG state；
- 尚未送入下個 tick 的 own execution observation；
- mode、configuration 與 session metadata。

目前這只是 boundary decision，不是可直接使用的 snapshot。現在缺少跨 subsystem 的
atomic capture、RNG state、sequence restore 與 restore validator，因此 `Atomic Snapshot
Feasible = NO`，不可把目前各個 `snapshot()` 方法拼成一個聲稱可還原的 save。

### 4.3 Atomicity definition

未來需分開定義兩層 atomicity：

1. **Logical tick atomicity**：只在 POST_SETTLEMENT boundary capture，所有 authoritative
   state 來自同一個 tick prefix，不能混入 UI timer 或下一 tick mutation。
2. **File atomicity**：先寫同目錄 temporary file，flush／close 後以 atomic replace 或
   明確 fallback replace 完成；保留上一份 valid save，並帶 schema/version/checksum
   與 validation。

兩層都尚未實作。

## 5. State inventory

| State | 現況 owner / mutation | authoritative? | 續接保存分類 | restore dependency | 審計判定 |
| --- | --- | --- | --- | --- | --- |
| `timeStep` | `StockMarketModel` tick coordinator | 是 | 必須保存 | Session snapshot boundary | GAP |
| Stock price / previous price / volume | `Stock`; production price commit 由 `OrderBook` | 價格是市場結果 | 必須保存或由完整 fill log 重建 | fill/order/account consistency | READY owner / GAP restore |
| `OrderBook` levels / queues | `OrderBook` + fair engine lock | 是 | 必須保存 | exact working-order restore | GAP |
| working Order fields | `Order` / `OrderBook.ordersById` | 是 | 必須保存 | owner/account/type/status/remaining/sequence | GAP |
| order ID | `Order` UUID，現有 order 會留在 snapshot | correlation key | 保存 existing IDs | deterministic/new-ID policy | GAP/P2 |
| FIFO sequence | `Order.NEXT_SEQUENCE` static allocator | 是 | 必須保存並續接 | Session-owned allocator | **P1** |
| available/frozen cash | `AccountLedger` | 是 | 必須保存 | atomic account restore | P2 GAP |
| available/frozen stocks | `AccountLedger` | 是 | 必須保存 | no-short/frozen consistency | P2 GAP |
| aggregate inventory | `StockMarketModel` derived check | 否，從 account/positions derive | 不另造 truth | rebuild/validate | READY derive |
| committed Transaction | `OrderBook` → model journal | fill history | bounded history only currently | stable DTO/reference policy | P2 GAP |
| `TransactionJournal` | bounded deque, capacity 1000 | 非完整 market truth | bounded diagnostic history | journal policy | `BOUNDED_HISTORY` |
| AgentIdentity | immutable identity record / registry | 是 | 必須保存 ID/version | stable-ID rebinding | READY |
| actor→legacy binding | `StockMarketModel` lists + resolver | runtime binding | 保存 stable binding/config | loader/factory rebinding | P2 GAP |
| actor policy state | actor-specific runtime/policy classes | 是 for continuation | persist required state | per-family state DTO | GAP |
| actor RNG streams | each actor / model component owns `Random` | 是 for continuation | full current state | RNG capture/restore seam | **P1** |
| current `AgentGoal` | actor Goal-aware runtime / lifecycle adapter | 是 | 必須保存 | typed transition state | P2 GAP |
| pending CREATE | Goal-aware runtime | 是 | 必須保存 | T+1 activation tick and ID sequence | P2 GAP |
| Goal history | actor-private bounded list | diagnostics/history | bounded optional | history schema | P2 GAP |
| settled Goal progress | `GoalProgressEvaluator` from account snapshot | derived | recompute from settled holdings | account + Goal restore | READY derive |
| Belief state | `ActorBeliefEngine` / actor runtime | actor-private truth | `PERSIST_MINIMAL` | current entries, ticks, contributor/lifecycle fields | P2 GAP after P1 seam |
| pending Belief/execution queues | Lao Wang / Black Shark runtime | continuation state | must preserve or explicitly reset | queue ordering and tick | GAP |
| cognition mode | actor-local runtime requested/active mode | runtime control | persist explicit opt-in only | boundary handoff policy | P2 GAP |
| event definitions/config | `ScenarioEventEngine` | configuration | persist versioned config | codec/validation | P2 GAP |
| active event frame/history | `ScenarioEventEngine` | active public context/history | persist active frame; history policy explicit | event sequence + RNG | GAP |
| simulation scheduler | `StockMarketModel` | no | never persist running thread | reconstruct after load | EPHEMERAL |
| locks / executors | engine/runtime/UI | no | never persist | reconstruct | EPHEMERAL |
| UI widgets/timers | Swing views | no | never persist | projection from state | EPHEMERAL |
| diagnostics/log buffers | actor-private bounded diagnostics / logger | no market truth | optional bounded trace | no correctness dependency | P2 |
| startup `GameSettings` | `GameSettings` properties file | configuration only | existing config, not live save | version/atomic file policy | P2 GAP |

## 6. Persistence classification matrix

### 6.1 必須保存的 authoritative continuation state

未來 exact continuation 至少需要：

```text
session/schema/version metadata
simulation tick and trading-day/session state
stock state and last committed fill identity
OrderBook working orders, levels, remaining volume, sequence, owner/account binding
frozen cash/stocks and all account balances
stable actor IDs and stable actor-to-account bindings
actor policy state and every owned RNG stream current state
current Goal, Goal state, activatedTick, updatedTick, pending CREATE and next Goal sequence
minimal Belief state and pending T+1 observation queues
active event frame, event sequence/request/cancellation state and event RNG state
configuration that affects deterministic continuation
```

### 6.2 可重建的 derived state

以下可以從 authoritative snapshot 或 event history 重建，但必須有明確 validator，不能
在 restore 時猜測：

- Goal progress（只由 settled holdings 計算）；
- aggregate market inventory；
- market analysis / chart series（若非 save contract 的 history）；
- UI ViewModel／表格／圖表；
- Career summary（由交易、帳務、事件與已保存的 progression aggregate 產生）；
- public projections。

### 6.3 不應保存的 ephemeral state

simulation thread、lock、executor、Swing component、EDT timer、listener reference、
debug-only object reference 與 cache 不得進入 domain save format。它們應在 load 後由
已驗證的 state 建立。

## 7. Subsystem audit

### 7.1 Simulation / `StockMarketModel`

`StockMarketModel` 是目前最大的 coordination center：持有市場、所有 actor collection、
event engine、runtime mode 與 scheduler。它以一個 lifecycle lock 串住 tick，並在
`initializeSimulation()` 建立整個 runtime graph。這對現行單一模擬可行，但尚未有明確
`GameSession` aggregate、session ID、trading-day state 或 snapshot/restorer。

結論：current ownership coherent；future persistence needs a thin Session adapter first,
但不能在未處理兩項 P1 continuation blocker 前宣稱 ready。

### 7.2 `OrderBook` / Order / FIFO / working orders

`OrderBook` 使用 buy/sell `TreeMap`、每價位 `Deque<Order>`、`ordersById` 與 fair
`ReentrantLock`。submit、reserve、match、cancel、fill commit 均在其 authority 內。
`processOrders()` 依 price-time priority 處理；`commitFillLocked()` 先完成 account
settlement，再由 `Stock.setPrice()` 更新成交價。`snapshot()` 是 read-only active-order
projection，但沒有 `restore()`。

目前 `OrderSnapshot` 僅包含 id、side、type、status、price、original/remaining volume、
sequence、traderType；缺少 stable owner agent/account ID、timestamp、simulation flag 等
restore identity 欄位。已保存 snapshot 也無法重新注入 live order queues。

因此：

- sole matcher：PASS；
- current FIFO correctness：baseline scope PASS；
- exact FIFO after load：P1 GAP；
- working order / frozen resource restore：GAP；
- full order identity restore：GAP；
- second matcher/account：未發現。

### 7.3 `UserAccount` / `AccountLedger` / inventory

`UserAccount` 是 facade，`AccountLedger` 是唯一 writable cash/stock ledger。ledger 以 cents
保存 cash、available/frozen stocks，settlement 使用 account lock ordering；immutable
`AccountSnapshot` 已可供 read-only invariant checks。production search 只找到
`AccountLedger` 的 funds/stocks mutation，沒有第二個 account truth。

目前沒有 public restore/fromSnapshot，也沒有 account stable ID。這是 future persistence
adapter／factory 的 P2 gap，不是當前 accounting correctness blocker。市場 inventory
由各 account 的 available+frozen stocks 聚合驗證，不應在 save format 新增第二份可寫
inventory truth。

### 7.4 Transaction / Journal / settlement

成交的 authoritative mutation 是 OrderBook fill commit 與 AccountLedger settlement；
`TransactionJournal` 是 capacity 1000 的 bounded history。`Transaction` 保留 order／
trader object references，`TradeExecuted` 是 immutable event-like projection，並使用
UUID correlation ID。這些適合 current diagnostics/UI history，不是可直接拿來作跨版本
append-only persistence event store。

結論：Journal classification=`BOUNDED_HISTORY`。長期 Career 統計或跨日 replay 需要
明確 aggregate/event DTO，但 capped journal 本身是 P2，不把它誤報成 P1。

### 7.5 Actor identity / binding / registry

`AgentIdentity` 提供穩定 `agentId`、display/category/legacy ID/type/important metadata；
`ActorIdentityResolver` 以 object identity、agent ID、legacy trader ID 做 runtime resolution；
`ImportantActorRegistry` 集中保存重要 actor descriptor。Kevin、Lao Wang、Black Shark、
Yongsheng 等 current stable IDs 不因 Save/Load 設計而需要改名。

目前 binding 最終仍依 `StockMarketModel` 的 actor list 與重要 actor index／legacy type
檢查完成，沒有 loader/rebinder/factory 將 saved stable ID 接回新 object graph。這是
P2 adapter gap；未發現目前 actor identity collision。

### 7.6 AgentGoal / lifecycle / pending CREATE

`AgentGoal` 是 immutable record，不含 account、portfolio、market、order 或 strategy
reference；Goal progress 從 settled account snapshot 計算。Lao Wang、Black Shark 與
generic `NamedAgentRuntime` 各自持有 current Goal、bounded history、pending create、
next sequence、last progress 與 diagnostics。actual mutation 由 typed adapter 呼叫
既有 transition API；CREATE T→activation T+1、completion-first、no same-tick reverse
等 contract 已在現行 tests／reports 中建立。

目前無 Goal snapshot/restore。未來必須保存 current Goal、pending CREATE、activation／
updated tick、terminal state、next sequence 與 actor-private thesis metadata；Goal history
可 bounded optional。不得讓 UI 或 save codec自行從 Belief 重新猜 Goal lifecycle。

### 7.7 Belief / Evidence / observation

`ActorBeliefEngine` 保存 actor-local mutable belief entries、last update tick、update count、
duplicate count 與 bounded contributor summaries，輸出 immutable `BeliefView`。Lao Wang／
Black Shark runtime 還有 current/next tick execution observation queues、mode與diagnostics。

建議 persistence classification=`PERSIST_MINIMAL`：保存能維持語義與 deterministic
continuation 的 current belief entries、last evidence/update ticks、必要 contributor／
lifecycle metadata 及 pending own-execution queue；不保存完整 debug trace，也不把 Belief
變成 public UI truth。現在沒有 transfer/restore API，屬 P2 implementation gap，但 exact
continuation 仍受 RNG P1 共同阻塞。

### 7.8 Tactical / Risk / Execution / OrderIntent

current chain 維持：

```text
Goal → TacticalAssessment → RiskAssessment → ExecutionProposal → OrderIntent → OrderBook
```

Goal-aware strategy 不讀 BeliefView／BeliefKey，Risk 是 pause/recovery authority，Execution
只產生 proposal，OrderIntent 仍經 actor gateway 送入 OrderBook。`WAIT`／`HOLD` 與 Goal
lifecycle 不混成 Belief direct order path。這些 domain boundaries coherent，沒有要求
把每一次 execution proposal 當成 persistent Goal truth；future save 只需保存仍 active
的 working orders／pending queues／policy state。

### 7.9 Actor families

目前 family 與主要 owner 如下：

| Family | Current runtime | Persistence implication | Audit |
| --- | --- | --- | --- |
| Retail | `RetailInvestorAI`、Kevin/Lao Wang runtime、其他 retail legacy | actor ID、account binding、policy/RNG、Goal/Belief when active | shared seam ready, no migration |
| Institutional | `InstitutionalTraderAI`、Black Shark/Yongsheng runtime、其他 institutional | type/binding、policy/RNG、Goal/Belief when active | shared seam ready, no migration |
| MainForce | `MainForceStrategyWithOrderBook` | position/account/policy/RNG | future adapter |
| MarketMaker | `MarketBehavior` list | inventory/account/policy/RNG | future adapter |
| Noise | `NoiseTraderAI` list | account/policy/RNG | future adapter |
| Player | `PersonalAI` / user account | account/trading history/config | future adapter |

所有 family 仍使用同一 OrderBook/account boundary。沒有開始第三 cognitive actor migration。

### 7.10 Events

`ScenarioEventEngine` 持有 definitions、active frame、request/cancel state、event sequence、
bounded history 與一個 `Random`。事件 effect 改變 actor context／behavior，不直接 set
price。事件 active state、sequence、request/cancel state與 RNG 需要進入未來 snapshot；
目前沒有 capture/restore，為 P2 implementation gap，並與 RNG P1 相連。

### 7.11 RNG inventory and ownership

production `Random` inventory 包含：

- `StockMarketModel` master random 與 `childRandom()` streams；
- `RetailInvestorAI`、`MarketBehavior`、`NoiseTraderAI`；
- `MainForceStrategyWithOrderBook`、`PersonalAI`；
- `InstitutionalTraderAI`、`InstitutionalDecisionSource`、
  `InstitutionalLegacyCadenceAdapter`；
- `ScenarioEventEngine`；
- `AdaptiveBotStrategy` 的 dedicated activity random。

未發現 production `ThreadLocalRandom`、`Math.random` 或 Java object serialization。仍有
`UUID.randomUUID()` 用於 Order ID 與 `TradeExecuted` correlation ID；這些目前是 opaque
identity/correlation metadata，不可代替 RNG state continuation。

`Random` 的 current internal state沒有 project-level API；目前只在 construction 時從
startup seed／parent draw 建立。RNG ownership distributed across model and actors，沒有
一個可捕獲的 authoritative stream inventory，因此 `AI RNG inventory = INCOMPLETE`、
`RNG ownership = AMBIGUOUS`、`continuation = GAP`，並形成 P1。

### 7.12 Configuration / initialization / reset / restart

`GameSettings` 只保存 seed、mode、speed、AI flags、elite count 等 startup settings 到
`.stock-main-action/game.properties`；`save()` 直接寫 output stream，尚非 live game save，
也沒有 atomic replace、version、checksum 或 corrupt-save recovery contract。

`StockMarketSimulation.main()` 負責 Swing bootstrap，`StockMarketModel` constructor／
`initializeSimulation()` 建立 runtime graph。`startAutoPriceFluctuation()`、
`stopAutoPriceFluctuation()`、`close()` 有 lifecycle lock與 scheduler shutdown，但沒有
first-class in-place `newGame/resetSession` restore flow。`initializeSimulation()` 是
initializer，不應在未定義舊 object graph disposal 的情況下被當作 save/load reset API。

結論：construction=`SCATTERED`、reset/restart=`REVIEW`；這是 P2 lifecycle design gap，
不是本次 P1 的無聲修復理由。

## 8. UI / model boundary audit

### 8.1 Current command boundary

Controller (`StockMarketController`、`PersonalTradeCoordinator`／service) 已承擔部分
command 協調；但 model 仍暴露 live `Stock`、`OrderBook`、actor lists、`ScenarioEventEngine`
與多個 setter/config method。現行 view 仍有直接 domain mutation path，例如：

1. `OrderViewer` 的取消按鈕在 EDT callback 中直接呼叫 `orderBook.cancelOrder(orderId)`；
2. `MarketEventSettingsPanel` 透過 `Supplier<ScenarioEventEngine>` 直接呼叫 event
   `update/request/cancel/reset`。

另有 controller→model 的 command-like setter，但尚未形成正式 immutable command contract。
因此 `Direct UI mutation paths = 2+ concrete legacy paths`，正式 UI status=
`NEEDS_ADAPTER`，不是 P0：未來可由 command facade 收斂，且不需要改 OrderBook／AccountLedger
ownership。

### 8.2 Query / projection boundary

目前 view 從 model 讀 Stock、OrderBook、account與 actor-derived data；部分 API 回傳 list
copy，但元素仍是 live domain object。正式 UI 需要 immutable public projection／snapshot，
並禁止把 private Belief、GoalThesis、private GoalDecision、完整 private portfolio 或
未送出的 order projection送到 Career UI。`AW = NEEDS_PROJECTION`、`AZ = NEEDS_SNAPSHOT_SEAM`。

目前沒有證據顯示正式 UI panel 讀取 Lao Wang／Black Shark 的 raw BeliefView、confidence、
GoalThesis 或 private Goal；debug/test diagnostic seam 可存在，但必須持續隔離。因此
`Information boundary = PASS`。

### 8.3 Threading / EDT

simulation scheduler 使用 model lifecycle lock；OrderBook 有自己的 engine lock與單一
publication executor；model listener notifications透過 `SwingUtilities.invokeLater`／
EDT；view timers與coalescers在 Swing side。現況 threading ownership 可理解且 baseline
通過，但未來 capture 必須在 tick boundary產生 immutable projection，不可讓 UI timer
直接讀取半完成 state。`Threading = CLEAR`、`EDT snapshot seam = NEEDS_SNAPSHOT_SEAM`。

## 9. Architecture and persistence readiness matrix

| Capability | Current owner boundary | Current status | Why |
| --- | --- | --- | --- |
| stable actor identity | `AgentIdentity` / registry | READY | stable IDs exist |
| single matching engine | `OrderBook` | READY | one matcher and lock |
| single accounting truth | `UserAccount` / `AccountLedger` | READY | no duplicate writable ledger found |
| price fill-only | `OrderBook.commitFillLocked` → `Stock.setPrice` | READY | production call-site audit + tests |
| exact RNG continuation | distributed `Random` | BLOCKED / P1 | no current-state capture |
| exact FIFO continuation | `Order.sequence` / static allocator | BLOCKED / P1 | no session-owned restore |
| OrderBook restore | `OrderBook.snapshot()` only | GAP | no restore gateway |
| account restore | `AccountSnapshot` only | GAP | no restore factory/API |
| Goal/Belief restore | runtime state only | GAP | no DTO/restore seam |
| event restore | `ScenarioEventEngine` state only | GAP | no capture/restore |
| UI command/query | controller + live model APIs | NEEDS ADAPTER/PROJECTION | legacy direct paths remain |
| Career derived layer | possible from authoritative state | BLOCKED for implementation | persistence foundation not ready |
| third cognitive actor extension | actor-local/shared runtime seams | READY_WITH_SCOPE | no migration in this phase |

## 10. P0 findings

### P0 count: 0

沒有找到以下現行 violation：

- second `OrderBook` matcher；
- second writable `AccountLedger`／account truth；
- price update bypassing the production fill path；
- negative settled shares、synthetic cash/shares、double settlement（baseline tests pass）；
- current same-tick Belief→Order recursive loop in accepted actor paths；
- actor identity collision in current registry/resolver；
- current production private Belief/Goal leak into formal UI。

`Stock.setPrice()` 本身仍是 public mutation API，屬未來 hardening/P2 concern；production
search 中實際價格寫入集中在 `OrderBook` fill path，尚不足以判定 current P0。

## 11. P1 findings and evidence

### P1-1 — `P1-RNG-STATE-CAPTURE`

| Required evidence | Finding |
| --- | --- |
| class / field | `StockMarketModel.random`、`StockMarketModel.childRandom()`；各 actor/policy 的 private `Random`；`ScenarioEventEngine.random` |
| method / flow | constructor 只以 seed 建立 streams；`runSimulationTick()` 逐 actor/event 消耗 random；沒有 capture/restore method |
| current test evidence | `501/0/0/2` baseline 與 same-seed long-run 可證明同一 fresh process/setup 的 replay，不證明 mid-run Save/Load continuation |
| failure scenario | 在 tick T save 後，新 process 以原 startup seed 建構 object graph，若直接載入 T state，所有 stream 的 draw position／child stream state無法對齊；下一 tick 的 actor decision/event frame可能不同 |
| future feature affected | exact Save/Load、deterministic Career continuation、replay、cross-day persistent world |
| why adapter cannot solve | `java.util.Random` current internal state沒有 domain API；僅存 startup seed不足；reflection hack被禁止且不應繞過 ownership，需要 explicit stateful RNG seam/owner |
| severity | P1 foundation blocker |

此 finding 不是要求在本 phase替換所有 random，也不是 current simulation 的 P0 nondeterminism
指控；它是未來「從 snapshot 下一 tick繼續」的不可證明 boundary。

### P1-2 — `P1-ORDER-SEQUENCE-CONTINUATION`

| Required evidence | Finding |
| --- | --- |
| class / field | `Order.NEXT_SEQUENCE` 是 process-global `AtomicLong`；`Order` constructor以 `incrementAndGet()` 建立 immutable `sequence` |
| method / flow | `OrderBook` submit 將 working orders放入 price levels/queues，matching 依 price-time/sequence；`OrderBook.snapshot()`只讀出 active order，沒有 restore／allocator handoff |
| current test evidence | current OrderBook/FIFO tests與 baseline通過；未有跨 process restore後插入新 equal-price order 的 test |
| failure scenario | saved working order sequence=100 載入新 process後 static counter從0開始；新 equal-price order可能拿到 sequence=1，造成比 saved order先撮合，改變 price-time FIFO |
| future feature affected | exact Save/Load、replay、persistent order book、跨日 continuation、deterministic market outcome |
| why adapter cannot solve | snapshot多存一個 sequence仍不能安全控制 process-global immutable allocator；必須把 sequence ownership移到 Session/OrderBook或建立明確 restore-aware allocator |
| severity | P1 foundation blocker |

Order UUID 同樣需要未來明確 identity policy；因 existing IDs 可保存、且目前是 opaque
correlation key，先列為 P2 schema/replay concern，不把它膨脹成第三個 P1。

## 12. P2 backlog (non-silent, future scope)

P1 remediation完成後，才可依序處理下列 P2：

1. `Phase2F.1` thin `GameSession` adapter、POST_SETTLEMENT immutable snapshot、versioned
   DTO、codec、repository、atomic save／load、corrupt-save validation。
2. `OrderBook` restore contract：stable owner/account ID、timestamp policy、matching mode、
   working-order reconstruction、FIFO queue validation、frozen resource reconciliation。
3. `AccountLedger`／`UserAccount` restore factory：保留唯一 writable truth，加入 stable
   account ID與 no-short／double-freeze validator。
4. actor factory／registry rebind：stable `AgentIdentity`→existing actor/account，避免
   list index成為 save identity；各 actor family policy/RNG state DTO。
5. Goal／Belief／T+1 queue／event frame restore；Goal progress仍由 settled holdings
   derive；private state不進 formal UI。
6. Transaction history/aggregate strategy：bounded journal不冒充完整 event store；Career
   需要另定義 append-only aggregate或summary。
7. formal UI command facade、immutable public projection、EDT snapshot refresh；移除
   view直接持有 domain mutator的 legacy paths。
8. canonical new-game/reset/restart lifecycle、session disposal與 load failure recovery。

這些是範圍清楚的 follow-up，沒有在 Phase2F.0 偷渡 implementation。

## 13. P3 items

以下不阻擋 foundation freeze：命名／package cleanup、把 UUID correlation改成更可讀格式、
擴充 bounded diagnostics、移除部分 live getter、wall-clock timestamp整理。它們不得在
P1 remediation中順手擴大成 broad refactor。

## 14. Future systems readiness

### 14.1 GameSession

現在的 architecture需要 `GameSession` 作為 adapter／aggregate boundary，但不需要先把
`StockMarketModel`、`OrderBook` 或 `AccountLedger` 全部重寫。判定為：

```text
GameSession = RECOMMENDED_ADAPTER_ONLY
```

在 P1 deterministic continuation boundary補好前，不可宣稱完整 persistence-ready。

### 14.2 Formal UI

目前 UI 已有 controller、EDT更新與多個 snapshot-like read，但仍有 direct mutation與
live domain getter。透過 command adapter + immutable projection可在不改核心 truth owner
的情況下完成：

```text
FORMAL_UI_ARCHITECTURE_READY
```

這是 architecture readiness，不是本 phase建立 UI。

### 14.3 Career / world progression

Career 應是從 Session authoritative state、settled transactions、account、events與
progression aggregates derive的 layer，不得創造第二個 account／portfolio truth。現階段
因 exact continuation P1 尚未解決，實作判定：

```text
CAREER_ARCHITECTURE_BLOCKED
```

### 14.4 Memory / Relationship / Attention

未來可在 actor-private observation/evidence pre-filter或bounded state layer擴充；不得
成為 matching、account、risk或price owner。本 audit不實作、不調參，也不重開 frozen
domain。

### 14.5 Third cognitive actor

`ActorIdentity`、Belief engine、Goal runtime、tactical/risk/execution seam與 family
adapter已提供 bounded extension direction；registry目前仍是既有重要 actor descriptor
集合，尚未進行第三 actor migration。因此判定：

```text
THIRD_COGNITIVE_ACTOR_ARCHITECTURE_READY
```

「Ready」只代表可以另開受控 phase，不代表現在新增 actor。

## 15. Reopen analysis

```text
Frozen core subsystem reopen = NONE
```

本 audit 沒有要求重開 OrderBook matching、AccountLedger ownership、AgentGoal contract、
Cognitive V1、Risk authority、Execution boundary或actor production default。P1 remediation
是新增 deterministic continuation seam；若 implementation 需要改變上述 ownership，應另開
Architecture Decision與 explicit phase，不得在 Phase2F.1默默完成。

## 16. Minimal remediation proposal

因兩個 P1 都屬 deterministic continuation foundation，建議拆成兩個明確、不可偷渡的
remediation scope：

```text
Phase2F.0.1 — RNG Persistence / Continuation Seam
  只處理 RNG inventory、owner、capture/restore contract、state validation與replay proof。

Phase2F.0.2 — Order Sequence Ownership / FIFO Continuation Seam
  只處理 session-owned sequence allocator、restore handoff、equal-price FIFO proof。
```

這兩 phase完成並 review通過後，才可回到 `Phase2F.1 — Persistence / Session Contract`。
本文件不啟動任何一項。

## 17. Final audit decision

| Item | Result |
| --- | --- |
| P0 correctness blocker | `0` |
| P1 foundation blocker | `2` |
| single matching/account/price truth | `PASS` |
| canonical tick ownership | `PASS` |
| atomic snapshot feasible now | `NO` |
| GameSession decision | `RECOMMENDED_ADAPTER_ONLY` |
| formal UI architecture | `FORMAL_UI_ARCHITECTURE_READY` |
| persistence architecture | `PERSISTENCE_ARCHITECTURE_BLOCKED` |
| Career architecture | `CAREER_ARCHITECTURE_BLOCKED` |
| third cognitive actor architecture | `THIRD_COGNITIVE_ACTOR_ARCHITECTURE_READY` |
| production code changed | `0` |
| Phase2F.0 | `FAIL` |
| Foundation decision | `FAIL_FOUNDATION` |
| next action | `FOUNDATION_FIX` |

在 P1 remediation以前，保持所有既有 production defaults與 rollback modes；不要開始
Phase2F.1、formal UI、Career、Memory、Relationship、Attention、third actor或任何
default GOAL_AWARE rollout。
