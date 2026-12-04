# GameSession Restore V1 Implementation Contract

## 1. 狀態與邊界

本文件是 Phase 2F.2B 的 implementation contract。它將 Phase 2F.1 的 atomic
restore design 與 Phase 2F.2A 的 immutable snapshot 落成為「只建立 detached
world、不 publish」的 production seam。

| 項目 | Phase 2F.2B 決定 |
| --- | --- |
| Snapshot schema | `GameSessionSnapshot.schemaVersion = 1` |
| Restore result | `DetachedRestoredGameSession` |
| Live publish / swap | 明確未實作；留給 Phase 2F.2C |
| Default mode | `BELIEF_OFF` 維持不變 |
| Foundation | `CORE_FOUNDATION_V1` frozen |
| Persistence format | JSON、codec、repository、disk I/O 均未實作 |
| Gameplay | 不 replay、不 advance tick、不 matching、不 settlement |

本 phase 的唯一成功結果是：

```text
validated Snapshot V1
    → new StockMarketModel
    → restore-only owner adapters
    → cross-domain validation
    → detached, internally consistent world
```

不允許把結果寫回目前執行中的 `StockMarketModel`，也不接受 restore 失敗後以
空白新局或部分載入狀態代替。

## 2. Authoritative owner 與資訊邊界

Restore 適應既有 frozen owners，不建立第二套 domain truth：

| 領域 | 唯一權威 | Restore 方式 |
| --- | --- | --- |
| matching | `OrderBook` | `restoreWorkingOrders` 重建 queue/FIFO，不呼叫 submit |
| accounting | `UserAccount` / `AccountLedger` | `UserAccount.restoreState` 載入 available/frozen/audit |
| price | `Stock`，由實際 fill 改變 | restore 只載入 `StockSnapshot`，不製造成交 |
| order sequence | `OrderSequenceAllocator` / `OrderBook` | direct high-water restore |
| RNG | `DeterministicRandomRegistry` | fresh registry validation 後 exact state restore |
| Goal | actor-owned Goal runtime | direct continuation adapter |
| Belief | actor-owned belief runtime | direct view/queue continuation adapter |
| Risk | actor-owned risk policy | direct recovery state adapter |
| event | `ScenarioEventEngine` | direct event frame/state restore，不呼叫 `advance` |
| identity | existing actor resolver/registry | fresh actors 對回 stable actor/account binding |

Snapshot 內不含 live `Trader`、`UserAccount`、`AgentGoal`、Belief runtime、Risk
runtime、`Clock`、Random、executor、listener 或 Swing object。Restore 也不得取得
原 live graph 的 reference；`DetachedActors` 只從新建的 model 建立 directory。

重要 actor 的 stable binding 必須保留：

```text
actor.kevin
actor.lao_wang
actor.black_shark_capital
actor.yongsheng_investment
actor.lin_guo_xiong
actor.alpha_trading
```

`marketCapacity` 目前沒有獨立 authoritative owner，因此其 V1 分類固定為
`DERIVED`，值必須等於 capture 時的 `marketInventory`。Restore 不建立 capacity
manager，也不把此欄位升格成第二個庫存真相。

## 3. Runtime flow

正式入口：

```text
GameSessionSnapshotRestoreService.restore(snapshot, clock)
    → GameSessionSnapshotPreValidator
    → new StockMarketModel(seedReference, clock)
    → DetachedActors directory validation
    → require frozen core owners
    → restore event definitions/frame
    → restore world/analyzer/candle/core tick
    → restore UserAccount/AccountLedger state
    → restore working Orders/FIFO/high-water
    → restore bounded transaction journal
    → restore all RNG streams
    → restore actor family continuation
    → restore named Goal/Belief/Risk continuation
    → RestoredWorldValidator
    → DetachedRestoredGameSession
```

所有步驟發生在新建 model 上。任何步驟失敗都會關閉 detached model 並丟出
`SnapshotRestoreException`；方法不會回傳半完成世界。沒有 live model 參數，也沒有
publish callback，故本 phase 不可能從 restore service 觸發 live swap。

## 4. Pre-validation

`GameSessionSnapshotPreValidator` 先呼叫既有 DTO validator，再檢查 restore-specific
contract：

- schema 必須是 V1，ruleset 必須是 `CORE_FOUNDATION_V1`；
- session 必須是 seeded deterministic session，tick 必須可落在既有 runtime 的
  integer continuation 範圍；
- symbol 必須符合目前 frozen model（`台積電`），journal capacity 必須是 1000；
- `marketCapacity == marketInventory`；
- RNG format、stream ID uniqueness、state range、Gaussian cache shape 合法；
- root pending observation 必須與每個 named actor 的 current/next queue 相同，且
  delivery tick 嚴格晚於 source tick；
- Belief mode 只能使用 `BELIEF_OFF`、`OBSERVE_ONLY`、`GOAL_SHADOW`、`GOAL_AWARE`。

DTO validator 同時拒絕 duplicate order ID/sequence、sequence 超過 high-water、
unknown owner/account、future logical age、reservation mismatch、invalid Goal
owner、future evidence、invalid Risk state、invalid event 與不合法 pending queue。

## 5. Restore-only adapters

### 5.1 World、analyzer、candle、event

`Stock.restoreState`、`MarketAnalyzer.restoreState`、`CandlePatternTracker.restoreState`
與 `StockMarketModel.restoreDetachedCoreState` 只載入已驗證的 detached state。Event
使用 `ScenarioEventEngine.restoreState` 載入 definitions、active frame、history、
request/cancel 與 sequence；不呼叫 event automatic advance，也不抽 event RNG。

### 5.2 Account 與 working order

每個 snapshot account 先依 stable actor ID 對到新 actor 的唯一 account，再透過
`UserAccount.restoreState` 載入 available/frozen cash/shares 與 audit trail。這不是
`freeze`、`unfreeze` 或 settlement；因此 restore 不會 double-freeze。

Working order 透過 `Order.restoreWorkingOrder` 建立 detached order，再由
`OrderBook.restoreWorkingOrders` 一次性載入 active BUY/SELL queue 與
`OrderSequenceState`。此 path 不使用 `createLimitOrder`、normal submit、matching
或 order sequence allocation；同價委託仍依 persisted sequence 維持 FIFO。

Restore 過程中發現多筆同批帳務 audit 的 `before → after` 斷鏈時，現有
`AccountLedger` 以每一筆 settlement mutation 的前一筆 after state 維持連續 audit
chain；這是為了保住 frozen accounting invariant，不是新增第二個帳務 owner。

### 5.3 RNG 與 sequence

新 model constructor 只做既有 runtime 的安全初始化；restore 隨後把完整 snapshot
stream set 交給 frozen `DeterministicRandomRegistry.restoreAllRngStates`。registry
先驗證完整 stream set，再 mutation；缺 stream、未知 stream、duplicate stream、
algorithm/version/state 不符都 fail closed。Restore path 不使用 gameplay random
draw，亦不新增 `Random`、`ThreadLocalRandom`、`Math.random` 或 random UUID。

Order high-water 直接由 snapshot 載入，並要求不低於所有 active sequence。後續測試可
證明 restore 後下一個新 order 從 persisted high-water 後繼續，但本 phase 不把後續
gameplay continuation 宣稱為 Phase 2F.2C proof。

### 5.4 Actor、Goal、Belief、Risk、T+1

family actor 使用各自既有 restore seam 載入 cadence、order age、market behavior、
phase、loss/cost 與其他 bounded continuation。named actors 依 snapshot mode pair
載入 Kevin、Lao Wang、Black Shark、Yongsheng 的 runtime。

Goal 直接重建 actual/terminal/history/evidence/progress；progress 仍由 detached
account 的 settled holdings 驗證，不由 Belief 或 open order 產生。Lao Wang、Black
Shark 的 GOAL_AWARE continuation 經 actor-local mutation/runtime seam 載入，沒有
重新跑 Goal decision。Belief 直接載入 immutable view、belief state、diagnostic
fingerprint 與 current/next own-execution queue；不以 restore 時的市場 truth 重算
belief。Risk 直接載入 recovery policy continuation；不在 restore 時 pause、resume
或重新評估。

pending observation 保留 source tick → delivery tick（T+1）語意，restore 不消費
queue。Belief view 的 observed/update clock 以 snapshot update tick 為準，不以最新
evidence tick 代替，因為 stale evidence 是合法的 continuation state。

### 5.5 Clock re-anchor

絕對 wall-clock 不作遊戲進度 authority：

- `Transaction.restoreDetached` 以 snapshot 的 relative age 與 restore clock 建立
  新 timestamp anchor；
- `MarketBehavior` 載入 relative `lastOrderAgeMillis` 與 cooldown duration；
- `OrderAgeTracker`、retail/main-force managed order age 使用 relative age 與新 clock；
- logical tick、order placement tick、Goal tick、pending delivery tick 不因 downtime
  改寫；
- clock 前進 24 小時不會 advance simulation、expire logical cooldown 或消費 queue。

### 5.6 Restore validation clock

`GameSessionSnapshotRestoreService` 在 detached restore 開始時，從 caller 提供的
`Clock` 取一次 validation anchor，並以 restore-only `RestoreValidationClock` 包住
detached model、所有 restore adapter 與 `RestoredWorldValidator` 的 recapture。這個
window 內不會因 constructor、逐筆 transaction re-anchor 或 validation 本身而推進
relative wall-clock age；因此 source snapshot 與 validation recapture 使用相同的
capture-relative representation。

validation 成功後，wrapper 在 `DetachedRestoredGameSession` 回傳前釋放，detached
model 仍使用 caller 的 live clock。這不是停住遊戲時間，也不是把 age 從
fingerprint 移除；它只避免 restore proof 在自身執行期間製造新的時間差。回傳後若
立即再次 capture，transaction／actor order age 可以自然前進；此類 live-clock
recapture 的續跑比較應使用既有 `continuationFingerprint`，而不把正常 wall-clock
流逝誤判成 restore omission。

## 6. Cross-domain validation

`RestoredWorldValidator` 在 detached graph 上完成最後檢查：

1. 在 frozen restore-validation clock 下 capture detached graph 一次並再次執行
   snapshot validator；
2. source 與 recapture semantic fingerprint 必須 exact；metadata 的 snapshot ID 與
   capture wall-clock 不影響 fingerprint；
3. actor object 不可重複、account object 不可被多 actor share；
4. 每個 working order 必須指向 detached actor 的同一個 account object；
5. `order.trader.account == order.traderAccount` 必須成立；
6. 不做 repair、不做 replay、不做 tick、不做 submit、不做 settle、不分配 sequence。

Fingerprint exact 是 root-level evidence；identity graph checks 是 runtime owner
evidence。兩者任一失敗都回報 typed `CROSS_DOMAIN_MISMATCH`。

## 7. Error model 與 isolation

`SnapshotRestoreException` 提供 bounded `Code`：

```text
INVALID_SNAPSHOT
UNSUPPORTED_SCHEMA
RULESET_MISMATCH
UNSUPPORTED_CONTINUATION
UNKNOWN_ACTOR
UNKNOWN_ACCOUNT
INVALID_ORDER
INVALID_GOAL
INVALID_BELIEF
INVALID_RISK
INVALID_EVENT
RNG_MISMATCH
CROSS_DOMAIN_MISMATCH
RESTORE_FAILED
```

失敗時只 dispose 新建 detached graph；原 live world 沒有被傳入 restore service，也
沒有 mutation adapter 能觸碰原 graph。因此 invalid snapshot 與 detached mutation
測試都必須證明 live tick、price、sequence、account、order 與 snapshot fingerprint
保持不變。

## 8. Formal acceptance matrix

Phase 2F.2B 的必要證據：

| 類別 | fixture / 結果 |
| --- | --- |
| initial、working BUY/SELL、partial fill、high-water | exact round-trip |
| FIFO、reservation、account audit | exact / validator pass |
| RNG advanced、Gaussian cache、sequence | exact state |
| active Goal、paused Goal、Risk pause | exact Goal/Risk state |
| wrong Belief、BELIEF_OFF、actor-scoped GOAL_AWARE | preserved / no correction / no leakage |
| pending T+1、active event、24h clock downtime | exact relative continuation |
| six important actor identity | exact stable binding |
| invalid account/order/RNG/actor/Goal/pending | reject before detached world returned |
| live isolation / object independence | pass |
| `42/1001/20260911/987654 × 1500` | exact fingerprint |
| `987654 × 5000` | exact fingerprint |

這些測試都是 capture → restore → recapture；本 phase 不把 A/B 繼續跑到同一未來
tick 當主要 acceptance，也不宣稱 live atomic publish 已完成。

## 9. Rollback 與後續 phase

本 phase rollback 語意是建構失敗即丟棄 detached graph，原 live graph 不變。沒有
live mode switch、沒有 UI model swap、沒有 repository rollback。Phase 2F.2C 才能
在 quiescent boundary 設計並驗證 detached graph 的 atomic publish；在此之前不得把
`DetachedRestoredGameSession` 接成正式 save/load 或 production session replacement。

## 10. Definition of Done

- V1 snapshot 可在 pre-validation 後重建為全新 detached world；
- account/order/RNG/event/actor/Goal/Belief/Risk/T+1/clock state 有 restore-only seam；
- source fingerprint 與 recapture fingerprint exact；
- live world、shared mutable owner、double-freeze、gameplay replay、sequence draw、
  RNG draw 都為零；
- formal matrix 與 invalid snapshot rejection 通過；
- compile、full Maven、`git diff --check` 通過；
- contract 與 implementation report 已建立；
- Phase 2F.2C、JSON、repository、disk I/O、UI、Career persistence 均未開始。
