# GameSession Snapshot State Inventory

## 1. 目的與盤點基準

本文件是 Phase 2F.1 的 continuation state inventory。盤點對象是
`StockMainAction/src/main/java` 目前真正持有 mutable simulation state 的 owner，目的
是回答「停止在 POST_SETTLEMENT tick boundary 後，下一 tick 要得到相同語意需要保存什麼」。

本文件不是 production DTO，也不把所有現有欄位一律列為可保存。每一項都要同時記錄：

1. owner；
2. state；
3. persistence classification；
4. restore 注意事項；
5. 是否可由其他 authoritative state 重算。

分類定義：

| 分類 | 定義 |
| --- | --- |
| `AUTHORITATIVE_PERSIST` | 會改變載入後下一個正式 tick 的結果，必須保存 |
| `DERIVED_RECOMPUTE` | 由 authoritative state 可純重算，不另存或只作 cache |
| `EPHEMERAL_RESET` | executor、future、listener、EDT callback 等載入即重建/清空 |
| `DEBUG_ONLY_DROP` | 不參與 gameplay decision 的 trace、debug counter、UI 狀態 |
| `CONFIG_REFERENCE` | 由版本化設定/definition identity 解析，不複製執行時設定 |
| `IDENTITY_REFERENCE` | 保存穩定 ID/binding，不保存 Java object identity |

盤點結果與 Phase2F.0-R 相符：P0/P1=0。`OrderBook`、`AccountLedger`、RNG、order
sequence 的 foundation contract 已凍結；Phase2F.1 尚未新增 production snapshot adapter。

## 2. Session 與 tick

| Owner / state | 分類 | 盤點與恢復規則 |
| --- | --- | --- |
| `StockMarketModel.timeStep` | `AUTHORITATIVE_PERSIST` | 保存 capture 所在的 settled tick；load 後第一個 simulation tick 是 `timeStep + 1` |
| simulation mode / actor-scoped mode gates | `AUTHORITATIVE_PERSIST` + `CONFIG_REFERENCE` | 保存 `BELIEF_OFF`、`OBSERVE_ONLY`、`GOAL_SHADOW`、`GOAL_AWARE` 等正式模式與 actor scope；不保存 UI 暫時選項 |
| simulation period / tick ordering version | `CONFIG_REFERENCE` | 以 schema/config reference 驗證，不可由 snapshot 任意改變 tick ordering |
| running flag、executor、scheduled future | `EPHEMERAL_RESET` | load 前停止；publish 後由 session facade 依目前設定重新啟動 |
| `closed` / listener publication state | `EPHEMERAL_RESET` | 不得把 thread/UI lifetime 當成 gameplay state |
| session ID / save metadata / createdAt | `IDENTITY_REFERENCE` / metadata | 保存供 slot、schema、checksum、source session 識別；不參與交易 decision |

Capture 必須落在 `simulationLifecycleLock` 保護的 quiescent point；不能在
`runSimulationTick` 的 participant decision 或 settlement 中途建立 snapshot。

## 3. World、stock、price 與 history

### 3.1 `Stock`

`Stock` 的 symbol、current price、last trade semantic、inventory/capacity 所需狀態屬
`AUTHORITATIVE_PERSIST`。現金、持股與市場 inventory 仍由既有 owner 管理，不可在 restore
時只寫一個 UI 顯示 price。

價格規則不變：

```text
OrderBook actual fill
    → UserAccount settlement
    → Stock.setPrice(executionPrice)
```

restore 只是恢復已驗證的 snapshot world state，不產生 synthetic fill，不重新跑一遍
歷史 event 來「猜」出價格。

### 3.2 `MarketAnalyzer`

`MarketAnalyzer` 的 bounded recent price/transaction window、WAP sums、volatility、
RSI gain/loss history、average、initialization flag、previous close 等會影響下一 tick
策略，列為 `AUTHORITATIVE_PERSIST`。其容量與期間是 `CONFIG_REFERENCE`。

`lastMacdHist`、`lastK` 等在 `StockMarketModel` 中作為技術 cache 的欄位，若可從保存的
bounded window 純重算，列為 `DERIVED_RECOMPUTE`；不以 cache 重算覆蓋更精確的
authoritative window。

### 3.3 `CandlePatternTracker`

ticks-per-candle、current bucket/open/high/low/close/volume、bounded closed candle
list 與下一 signal window 屬 `AUTHORITATIVE_PERSIST` 或以完全相同規則重建的 canonical
state。不能只保存最後 price，否則跨 candle 邊界的下一 tick 行為會改變。

## 4. OrderBook 與工作委託

### 4.1 `OrderBook` owner

`OrderBook` 持有：

- buy/sell price-level queues；
- `ordersById`；
- `activeOrderIdsBySequence`；
- listener/publication executor；
- `OrderSequenceAllocator`；
- matching mode、slippage ratio 與 clock/model reference。

其中 queue、working orders、sequence、matching configuration 是
`AUTHORITATIVE_PERSIST` 或 `CONFIG_REFERENCE`；listener/executor 是
`EPHEMERAL_RESET`；locks 是 runtime lifecycle，不可序列化。

### 4.2 working order snapshot

每筆 detached order 至少要有：

| 欄位 | 分類 | 規則 |
| --- | --- | --- |
| order ID | `IDENTITY_REFERENCE` | session 內唯一；不得 restore 後重新產生 |
| owner/account ID | `IDENTITY_REFERENCE` | 必須可解析到唯一 account/actor binding |
| symbol、side、type、limit price | `AUTHORITATIVE_PERSIST` | 恢復原 execution semantics |
| original quantity、remaining quantity | `AUTHORITATIVE_PERSIST` | `0 < remaining <= original`；terminal 不進 active queue |
| status | `AUTHORITATIVE_PERSIST` | 只允許合法 working status 進 queue |
| order sequence | `AUTHORITATIVE_PERSIST` | positive、unique、<= allocator high-water |
| placement tick / logical age | `AUTHORITATIVE_PERSIST` | 不以磁碟載入時 wall-clock 重新解讀 |
| reservation reference | `AUTHORITATIVE_PERSIST` | 與 account frozen state 做 cross-domain validation |
| live `Order` reference/listener | `EPHEMERAL_RESET` | detached restore 後由 OrderBook restore-only factory 建立 |

現有 `OrderBook.snapshot()` 可作觀測基礎，但它不是完整 persistence contract；未來
adapter 必須補上 account identity、tick/age、reservation 與 schema 語意。

### 4.3 restore-only reconstruction

未來應提供語意清楚的 restore-only 建構入口，處理：

1. 建立 detached order；
2. 將 order 放入正確 side/price queue；
3. 重建 `ordersById` 與 active sequence index；
4. 驗證 FIFO 順序；
5. 不呼叫一般 create/freeze/submit API；
6. 不產生 OrderIntent、fill、transaction 或 price mutation。

目前 `Order.reconstructed(...)` 仍是有限的 package-level seam，不能被宣稱為完整
restore API；此缺口列為未來 bounded P2 implementation，不在本 phase 修改。

## 5. Order sequence

`OrderSequenceAllocator` 的 high-water、下一序號語意與 active sequence validation
直接重用 `docs/architecture/order-sequence-continuation-v1-contract.md`：

- high-water 是 `AUTHORITATIVE_PERSIST`；
- active sequence 集合由 working orders 對照驗證；
- restore 先檢查所有 sequence，再 publish allocator；
- 不因 canonical DTO order 重新 allocate；
- 不使用 process-global hidden counter；
- 不以 UUID 或 object identity 代替 queue sequence。

## 6. Account、Ledger 與 settlement history

### 6.1 `UserAccount` / `AccountLedger`

保存：

- stable account ID（透過 actor binding 或 account adapter）；
- available cash cents、frozen cash cents；
- available shares、frozen shares；
- audit sequence 與必要的 bounded audit trail semantic record；
- symbol/position state 與 settled total。

上述屬 `AUTHORITATIVE_PERSIST`。`AccountLedger.ledgerSequence` 是目前的 lock-order
identity，不是 gameplay truth；不得把 process object identity 當作跨重啟穩定 ID。

restore 必須驗證：

```text
availableCash >= 0
frozenCash >= 0
availableShares >= 0
frozenShares >= 0
availableCash + frozenCash = totalCash
availableShares + frozenShares = totalShares
```

並將 frozen resource 與 working order reservation coverage 交叉比對。不能用
`deposit`、`freeze`、`unfreeze`、`settleTrade` 重新播放 snapshot。

### 6.2 `TransactionJournal`

`TransactionJournal` bounded window 若會被 `getRecentTickImbalance()` 或下一 tick
participant 使用，列為 `AUTHORITATIVE_PERSIST`。保存 detached semantic transaction
record（IDs、tick、price、quantity、side、participants、execution result），不保存 live
`Order` object graph。

超出 bounded window 的歷史可列為 `DEBUG_ONLY_DROP` 或另行 history extension；不能讓
bounded debug log 變成隱含 gameplay truth。`TransactionAttributionIndex` 可由 journal
與 stable participant IDs 重建，列為 `DERIVED_RECOMPUTE`。

## 7. RNG registry 與 scenario events

### 7.1 `DeterministicRandomRegistry`

registry、stream identity、每個 stream 的 state/version、master continuation state
屬 `AUTHORITATIVE_PERSIST`。每個 stream 的 config/name 是 `IDENTITY_REFERENCE` 或
`CONFIG_REFERENCE`。

restore 必須：

- 驗證預期 stream set；
- 拒絕 missing、unknown、duplicate stream；
- 不呼叫 gameplay random 來檢查資料；
- 不以原始 seed replay 代替 state restore；
- 先 detached validate，後以既有 two-phase API 發佈。

直接重用 `docs/architecture/rng-continuation-v1-contract.md`。

### 7.2 `ScenarioEventEngine`

保存：

- active frame / event ID；
- requested event、cancel requested；
- event sequence；
- last automatic start tick；
- automation enabled、interval 與 definition identity；
- event RNG stream reference/state；
- 若 event effect 會影響下一 tick，保存其 bounded semantic payload。

這些多為 `AUTHORITATIVE_PERSIST`；definition body 是 `CONFIG_REFERENCE`；history trace
若不被策略讀取則 `DEBUG_ONLY_DROP`。restore 不得重新呼叫 `advance()` 觸發 event 或
抽取 RNG。

## 8. Actor identity、binding 與 runtime

### 8.1 registry/binding

`ImportantActorRegistry`、`ActorIdentityResolver`、`NamedAgentAdapter` binding、
stable actor ID、legacy binding（例如 Lao Wang → `RetailInvestor3`）屬
`IDENTITY_REFERENCE` / `AUTHORITATIVE_PERSIST`。restore 必須保證：

- 每個 stable actor ID 恰好一個 binding；
- 不新增第二個 Trader/Account/Portfolio；
- `actor.kevin`、`actor.lao_wang`、`actor.black_shark`、`actor.yongsheng` identity
  不因重建 object 而改變；
- actor-specific mode 不會誤套到其他 actor；
- legacy actors 的 binding 可解析且不重複。

### 8.2 common runtime

`NamedAgentRuntime` 的 current goal、last progress、next goal sequence、last terminal
tick、decision cycle、goal-aware path、goal history 等若會影響下一 tick，列為
`AUTHORITATIVE_PERSIST`。history 若只供診斷，可保存 bounded view 或重算。

`LaoWangGoalAwareRuntime` / `BlackShark` runtime 的 active/current/terminal goal、
pending create、last evaluation、risk tick/assessment、mode handoff state 必須與
actor identity 一起恢復；pending `CompletableFuture`、executor、UI callback 是
`EPHEMERAL_RESET`。

## 9. Retail、institutional、main-force 與 adaptive bot

### 9.1 `RetailInvestorAI`

下列屬 `AUTHORITATIVE_PERSIST`：

- cooldown steps、last trade step、consecutive losses；
- average cost、realized PnL、peak price since entry；
- bot order tick / decision cadence；
- 會影響下一次 order decision 的 profile/risk runtime state。

`traderID` 是 `IDENTITY_REFERENCE`；initial cash、risk factor、bias、threshold、weights
是 `CONFIG_REFERENCE`。live account 由 `UserAccount/AccountLedger` 單獨保存。

`OrderAgeTracker` 使用 injected `Clock` 的 creation times 不可直接用磁碟時間延續。未來
adapter 應保存 logical age / remaining cooldown 或恢復明確 clock anchor；不能讓停機
期間 wall-clock elapsed 變成新的 gameplay event。此項是 P2 adapter design，不在本
phase 修改 existing runtime。

### 9.2 `PersonalAI`

`personalAverageCost`、`personalTakeProfitPrice` 等影響下一決策的狀態為
`AUTHORITATIVE_PERSIST`；UI listener 與 derived display 為 `DERIVED_RECOMPUTE` 或
`EPHEMERAL_RESET`。

### 9.3 `AdaptiveBotStrategy` / `EliteBotCoordinator`

Adaptive bandit stats、previous arm/regime/action/equity/stocks、peak equity、cooldown
until tick、risk pause、last inventory change、reference price、event effect 等列為
`AUTHORITATIVE_PERSIST`，因為它們改變下一次 bot decision。strategy configuration 是
`CONFIG_REFERENCE`。

`EliteBotCoordinator` 的 pending future、API ready state、nano timestamp、executor 與
未完成 request 列為 `EPHEMERAL_RESET`；載入後需以安全 fallback/re-initialization policy
開始，不重播尚未完成的外部請求。

### 9.4 `MarketBehavior` / `MainForceStrategyWithOrderBook`

market trend、long-term mean、phase、phase ticks、cooldown、manual lock、next event
tick、order management counter 與 logical order-age 等屬 `AUTHORITATIVE_PERSIST` 或
`CONFIG_REFERENCE`。`MarketBehavior.lastOrderTime` 目前由 injected clock 產生，未來
必須保存相對 cooldown/clock anchor，不把 disk downtime 直接視為可執行等待。

### 9.5 `NoiseTraderAI` / `InstitutionalTraderAI`

cooldown、decision cadence、inventory/risk state 與會影響下一 tick 的 adaptive state
屬 `AUTHORITATIVE_PERSIST`；runtime trace、last decision/intent/result/status 若只供
diagnostic 則 `DEBUG_ONLY_DROP`，若已被下一決策讀取才升格保存。外部 future 與 listener
一律 reset。

## 10. Goal、Belief、Risk 與 own-execution observation

### 10.1 Belief

`ActorBeliefState` 的 actor ID、belief key、score、first/last evidence tick、contradicted
tick、last evidence category、bounded contributors、last update tick、update count 等
是 `AUTHORITATIVE_PERSIST`。duplicate counter 若只作 invariant proof 可
`DEBUG_ONLY_DROP`，但 production audit 需要時必須保存 bounded diagnostic。

`LaoWangBeliefRuntime` / `BlackSharkBeliefRuntime` 的 active/requested mode、last
observation/evidence/view、next queue、current queue phase、last observation tick 屬
authoritative continuation；在 POST_SETTLEMENT current queue 應已消費，next queue 必須
可明確保存。

### 10.2 Goal

`AgentGoal` 的 stable goal ID、owner、symbol、type、baseline/target delta、state、
created/activated/updated tick、reason、termination reason 屬 `AUTHORITATIVE_PERSIST`。
`GoalEvidenceState` 的 support/contradiction windows、cross-direction stabilization、
same-direction cooldown、last decision、last tick 屬 `AUTHORITATIVE_PERSIST`。

Goal progress 必須由 settled holdings 重算/驗證，不保存一個可凌駕帳務的私有持股數。
`KEEP` 不得改寫 activation tick；`PAUSE`/`RESUME` 不得產生新 Goal ID；completion-first
不可被 restore 後的 Belief contradiction 覆蓋。

### 10.3 Risk

`RiskRecoveryPolicy` 的 state、trackedGoalId、stable ticks、last evaluation tick、
required stable ticks、max pause 與 defensive maintenance continuation 屬
`AUTHORITATIVE_PERSIST`。恢復後 Risk 仍是唯一 pause/recovery authority；Belief/Goal
snapshot 不得自行 pause execution。

### 10.4 T+1 own-execution observation

每個 actor 的 pending own-execution observations、產生 tick、預計消費 tick、fill
semantic summary 屬 `AUTHORITATIVE_PERSIST`。在 POST_SETTLEMENT 不可把剛完成 fill
直接餵回同 tick cognition；restore 後仍保持：

```text
fill at T → observation available at T+1
```

## 11. Competition、UI 與 logging

`CompetitionTracker` 若尚未影響正式 order/goal decision，可列
`DEBUG_ONLY_DROP` 或保存 bounded descriptive counters；若未來成為下一 tick 的正式
輸入，必須另開 contract 並升格為 authoritative。不能在本 phase 偷把 score 當作
persistence truth。

Swing view model、EDT callbacks、listener、chart dataset、log viewer、async logging
queue 是 `EPHEMERAL_RESET` 或 `DEBUG_ONLY_DROP`。load 後由現有 UI refresh/read model
重新投影，不能讓 UI singleton 決定 domain restore 結果。

Career private truth boundary 不變：Belief、confidence、GoalThesis、private Goal
Decision、未送出的 Order 與完整 NPC Portfolio 可在 debug/test snapshot 保存，但不得
被正式 Career UI projection 直接暴露。

## 12. 未來 adapter 的 minimum inventory checklist

每個 snapshot adapter 必須回答：

1. 它讀哪一個唯一 domain owner？
2. 欄位屬哪一種 classification？
3. 是否包含會被下一 tick 讀取的 cooldown/queue/window？
4. 是否需要 identity/reference validation？
5. 是否與 account/order/price/journal/RNG 做 cross-domain validation？
6. restore 是否不會重複 freeze、settle、allocate sequence 或 draw RNG？
7. adapter 是否 detached、immutable、canonical、可測試？
8. private state 是否仍與正式 UI projection 分開？

## 13. Inventory 結論

目前已足以進入後續的 bounded implementation planning，但不代表可直接開始
full Save/Load。下一階段若要寫 production adapter，優先順序應為：

1. session/world/stock/analyzer/candle；
2. OrderBook working queue + order sequence；
3. account frozen resources + journal；
4. RNG registry + event engine；
5. actor identity/binding + runtime cadence；
6. Goal/Belief/Risk + T+1 queue；
7. detached validation/publish facade；
8. codec/repository 與 UI rollout（另立 phase）。

所有 implementation 必須先以 test-only fixture 證明 continuity，再逐一接入 production
adapter；不得把未驗證欄位默認寫入或以 seed replay 掩蓋缺口。
