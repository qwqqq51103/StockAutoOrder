# GameSession Snapshot V1 Implementation Contract

## 1. 狀態與適用範圍

本文件是 Phase 2F.2A 的 implementation contract，將 Phase 2F.1 的
`GameSession` persistence design 落成為「只捕捉、不恢復」的 production seam。

| 項目 | 狀態 |
| --- | --- |
| Phase | 2F.2A |
| Snapshot schema | `1` |
| Capture boundary | `POST_SETTLEMENT / QUIESCENT_TICK_BOUNDARY` |
| Capture decision | `PASS_CAPTURE`（以 implementation report 的最終驗證結果為準） |
| CORE_FOUNDATION_V1 | `FROZEN` |
| Production default | `BELIEF_OFF` |
| Restore / codec / repository | 本 phase 明確未實作 |

本 contract 不改寫 matching、accounting、RNG、order sequence、tick ordering、
Goal、Belief、Risk 或 Execution 的 ownership。Snapshot 是 detached data
representation，不是第二套 runtime truth。

## 2. Scope boundary

### In scope

- immutable、detached、schema-versioned `GameSessionSnapshot`；
- session/world/market/analyzer/candle/order book/account/journal/RNG/event/identity/
  actor/Goal-Belief-Risk/pending-observation DTO；
- existing domain owner 的 pure capture seam；
- canonical collection ordering 與 defensive copy；
- model-coordinated quiescent capture；
- cross-domain detached validation、typed capture error 與 semantic fingerprint；
- logical tick、logical order age 與 relative wall-clock age representation；
- capture purity、completeness、boundary 與 deterministic fingerprint tests。

### Out of scope

- `restore`、`fromSnapshot`、detached reconstruction、atomic publish；
- JSON/Jackson/Gson codec、repository、save slot、disk I/O、autosave、Save/Load UI；
- Memory、Relationship、Attention、Career UI、其他 actor migration；
- 以 snapshot 回放 seed、事件、Goal interpreter 或一般 submit/freeze/settle API。

## 3. Root schema

實際 root：

```text
GameSessionSnapshot(schemaVersion = 1)
├── metadata                 // snapshot id / capture time；不進 continuation fingerprint
├── session                  // tick / seed reference / mode gate / ruleset
├── world                    // symbol / price / volume / inventory summary
├── marketAnalyzer           // bounded analytical state
├── candle                   // current + bounded closed candle state
├── orderBook                // matching config / sequence high-water / working orders
├── accounts                 // AccountLedger/UserAccount detached state + audit chain
├── transactionJournal       // bounded semantic transaction records
├── rng                      // registered stateful gameplay streams
├── events                   // active/request/cancel/sequence/definitions/history
├── identities               // stable actor/account/legacy binding
├── actorRuntimes            // bounded family runtime state
├── goalBeliefRisk           // actor-private Goal / evidence / Belief / Risk state
└── pendingObservations      // fill-at-T → delivery-at-T+1 detached observations
```

主要 DTO 都是 Java records。每個 nested `List` 使用 `List.copyOf`，map 使用
sorted defensive copy；DTO 不持有 `OrderBook`、`UserAccount`、`Trader`、live
`AgentGoal`、Belief runtime、Random、Clock、executor、future、thread、lock、listener
或 Swing 元件。

## 4. Authoritative owner 與 capture mapping

Capture coordinator 只做 quiescence check、呼叫 owner read seam、canonical assembly
與 validation。以下是實際的 12 個 logical owner mappings；它們集中在
`GameSessionSnapshotService`，不是假造 12 個重複 domain service。

| # | Authority | 實際 owner / read seam | Snapshot representation |
| ---: | --- | --- | --- |
| 1 | session / world / clock sample | `StockMarketModel.getTimeStep()`、`getSeedReference()`、`getLastTradeVolume()`、`Stock.snapshot()`、`getClockMillisForSnapshot()` | `SessionSnapshot`、`WorldSnapshot`、metadata |
| 2 | market analyzer | `MarketAnalyzer.captureState()` | `MarketAnalyzerSnapshot` |
| 3 | candle | `StockMarketModel.captureCandlePatternState()` → `CandlePatternTracker.captureState()` | `CandleSnapshot` |
| 4 | matching / orders | `OrderBook.captureWorkingOrderStates(...)`、`captureOrderSequenceState()` | `OrderBookSnapshot`、`WorkingOrderSnapshot` |
| 5 | accounting | `UserAccount.snapshot()`、`auditTrail()` | `AccountSnapshot`、`AccountAuditEntry` |
| 6 | transaction history | `StockMarketModel.getTransactionHistory()`、journal capacity | `TransactionJournalSnapshot` |
| 7 | gameplay RNG | `StockMarketModel.captureAllRngStates()` | `RngSnapshot` |
| 8 | scenario event | `ScenarioEventEngine.captureState()` | `EventSnapshot` |
| 9 | identity / binding | `ActorIdentityResolver`、`ImportantActorRegistry`、identity-based `ActorDirectory` | `IdentitySnapshot` |
| 10 | actor runtime | existing family getters、`OrderAgeTracker.captureAgesAt(...)`、`MarketBehavior.captureSnapshotState(...)` | `ActorRuntimeSnapshot`、`ActorContinuationSnapshot` |
| 11 | Goal / Belief / Risk | existing named runtime capture/evidence/risk read seams | `GoalBeliefRiskSnapshot` 及 nested DTO |
| 12 | pending T+1 | Lao/Black belief runtime current/next queues | `PendingObservationSnapshot` |

重要 actor identity 必須穩定解析為：
`actor.kevin`、`actor.lao_wang`、`actor.black_shark_capital`、
`actor.yongsheng_investment`、`actor.lin_guo_xiong`、`actor.alpha_trading`。
Capture 不建立第二個 Trader、Account 或 Portfolio。

## 5. Runtime flow 與 boundary

正式入口為：

```text
StockMarketModel.captureSnapshot()
  → synchronized(simulationLifecycleLock)
  → verify closed=false and snapshotCaptureBoundary=true
  → lock orderBookLock
  → GameSessionSnapshotService.captureAtQuiescentBoundary()
  → capture detached owner state
  → canonical assembly
  → GameSessionSnapshotValidator.validate(snapshot)
  → return immutable snapshot
  → release orderBookLock / lifecycle lock
```

`StockMarketModel.runSimulationTick()` 在 tick 開始將
`snapshotCaptureBoundary=false`，完成 participant decisions、matching、settlement、
price update、Goal/Belief/Risk post-settlement、journal/analyzer/candle/event update
後於 `finally` 設回 `true`。因此正式 capture 只能在下一 tick 尚未開始的 quiescent
boundary 取樣，不會切入 participant decision 或 settlement 中段。

`GameSessionSnapshotService` 自身是 read/assemble coordinator，不 advance tick、
不抽 RNG、不分配 order sequence、不 submit/cancel/fill、不 freeze/unfreeze/settle、
不建立或終止 Goal、不更新 Belief/Risk、不 advance event、不消費 T+1 queue，也不做
任何檔案或網路 I/O。直接呼叫 `captureAtQuiescentBoundary()` 也會經 model lifecycle
facade：先取得 `simulationLifecycleLock`、驗證 model lifecycle 與
`snapshotCaptureBoundary`，再依 `simulationLifecycleLock → orderBookLock` 執行原有
read/assemble/validate。另一執行緒遇到正在進行的 tick／model route 會等待至鎖釋放後，
再於完成的 POST_SETTLEMENT boundary capture；同執行緒在 mid-tick 重入則回
`NOT_QUIESCENT`。正式 canonical API 仍是 `StockMarketModel.captureSnapshot()`。

Capture bridge 的 Supplier callback 僅供 service 的純讀取與 detached DTO 組裝；不得做
I/O、改變 gameplay/session state、保留 callback，或重入外部 session route。此限制目前
由內部呼叫方式與文件維持，Java 型別未能強制；如需擴大 callback 使用者或權限，必須重開
Architecture Decision。

## 6. Clock / logical-age contract

不得把 absolute wall-clock timestamp 當 continuation authority。相對語意如下：

| State | Existing clock source | Capture representation | Downtime semantics |
| --- | --- | --- | --- |
| working Order age | `OrderBook` logical tick | `logicalPlacementTick` + `logicalAgeTicks` | 不由載入時間重算 |
| `OrderAgeTracker` | injected `Clock.millis()` | `trackedOrderAgesMillis`（相對 age） | future restore 以新 clock re-anchor，不把 downtime 加進 age |
| `MarketBehavior.lastOrderTime` | injected `Clock.millis()` | `MarketBehaviorSnapshot.lastOrderAgeMillis` + cooldown duration；不保存 absolute last-order timestamp | future restore 使用 relative age；不直接等待歷史 wall-clock |
| MarketBehavior trend state | simulation call count / mutable fields | `timeStep`、`marketTrend`、`longTermMeanPrice` | logical state detached |
| transaction timing used by tape-speed logic | transaction clock timestamp | `ageMillisAtCapture`；`timestamp` 僅作歷史 metadata，fingerprint 不使用它作 authority | future restore 可依 relative age re-anchor |
| injected Clock object | owner constructor dependency | 不進 DTO | 由新 session/runtime 注入 |
| `System.nanoTime()` in `EliteBotCoordinator` | latency/async diagnostic | 不進 gameplay snapshot | future request/future reset；不影響 model continuation |
| UI/log timestamps | view/logger clock | 不進 authoritative snapshot | 不屬 gameplay time |

`MarketBehavior` 的 current runtime timing semantics 沒有改成 tick cooldown；本 phase
只新增 bounded pure read seam，將其 continuation representation 改為相對 age。第一個
capture 後即使外部 wall clock 前進，已返回的 detached snapshot 不會自行變化。

## 7. Cross-domain validation

`GameSessionSnapshotValidator` 只讀 DTO，失敗以
`SnapshotCaptureException(Code.VALIDATION_FAILED, ...)` 回報。驗證包括：

- schema、quiescent boundary、tick、mode gate 與 stable identity 完整性；
- account owner/account ID、audit sequence/chain/high-water；
- working order status、side、price、remaining quantity、sequence/FIFO、logical age；
- working BUY/SELL reservation 與 frozen cash/shares 精確覆蓋；
- journal bounded window、participant identity、tick 與 relative age；
- RNG stream uniqueness、state range、Gaussian cache invariants；
- event definition/active frame/request/cancel/sequence/phase；
- actor runtime directory、relative order age、market-maker state；
- Goal progress 只能與 settled account snapshot 對照；
- Goal evidence、Belief key/contributor/queue、Risk pause/recovery state；
- pending observation 的 source tick 與嚴格 `deliveryTick > sourceTick`。

任何缺少 authoritative read seam 的欄位都不能以空值靜默補上；capture 會以 typed
`INVALID_LIVE_STATE` 或 `UNSUPPORTED_CONTINUATION` fail closed。

## 8. Fingerprint / determinism

`GameSessionSnapshotFingerprint` 使用明確 SHA-256 canonical encoder，不使用 Java
serialization、record `toString()`、object identity、HashMap iteration 或 RNG draw。
metadata 的 `snapshotId` 與 `capturedAtEpochMillis` 排除；canonical semantic fields
包含 root 所有 continuation sections。transaction absolute `timestamp` 是 historical
metadata，relative `ageMillisAtCapture` 才是 clock continuation field。

同一固定-clock、無 live mutation 的 repeated capture 必須 fingerprint exact；不同
insertion order 的 detached root 若語意等價，fingerprint 相同，但 validator 仍拒絕
不符合正式 canonical order 的 root。

## 9. Frozen boundaries / information boundary

本 contract 不改變：

```text
OrderBook                 = sole matcher
UserAccount/AccountLedger = sole writable accounting truth
actual fill               = only price mutation source
Goal progress             = settled holdings only
fill at T                 → own observation available at T+1
RiskRecoveryPolicy        = pause/recovery authority
Belief                    ≠ direct OrderIntent
Goal                      ≠ bypass Tactical / Risk / Execution
```

Belief、GoalEvidence、Risk、pending observation 屬 actor-private detached data，可供
debug/test snapshot validation 使用，但不得由 snapshot DTO 直接成為正式 UI projection。
Career UI 不得顯示 raw NPC Belief、confidence、GoalThesis、private Goal decision、
未送出 Order 或完整 NPC portfolio。

## 10. Compatibility / rollback

- `BELIEF_OFF` 維持 production/startup default；snapshot capture 不會改變 actor mode。
- `GOAL_AWARE` 仍是 actor-scoped opt-in；capture 不會自動啟用任何 cognition mode。
- Existing Legacy、Phase2B compatibility、Phase2C/2D actor-scoped paths 保持不變。
- 若本 phase implementation 需回滾，只需停用 `StockMarketModel.captureSnapshot()` 的
  呼叫或回退本 phase capture DTO/seam；不需要改 matching/accounting/RNG/sequence。
- pre-existing RNG-only `restoreAllRngStates(...)` 是 Phase2F.0.1 foundation seam，
  不是本 phase 的 GameSession restore，不能視為 snapshot restore。

## 11. Known bounded risks

1. 現有 model 沒有獨立 public market-capacity owner；`WorldSnapshot.marketCapacity`
   目前以 captured account inventory 作 conservative bounded value，未宣稱完整
   market-supply restore。
2. `GameSessionSnapshotService` public method 假設 caller 已在 model quiescence；正式
   production caller 必須使用 `StockMarketModel.captureSnapshot()` 的 lifecycle lock。
3. relative wall-clock age 已捕捉，但 restore/re-anchor policy 尚未實作；這是下一個
   restore phase 的 bounded seam，不是本 phase 偷做 Save/Load 的理由。
4. current legacy `MainForce`/tape-speed path 仍使用 existing injected Clock；snapshot
   已保存 journal record relative ages，未改變本 phase 的 gameplay timing semantics。
5. pending cognitive queues 只對目前有 queue capture seam 的 Lao Wang/Black Shark
   runtime 展開；其他 actor 目前沒有相同 pending Belief queue owner。

以上為 P2 bounded follow-up，沒有 P0/P1 foundation reopen evidence。
