# Phase 2F.2A — GameSession Snapshot Capture Implementation Report

## 1. Executive Result

| 項目 | 結果 |
| --- | --- |
| Phase | 2F.2A |
| Decision | `PASS_CAPTURE` |
| Snapshot contract | `CAPTURE_V1_COMPLETE` |
| CORE_FOUNDATION_V1 | `FROZEN` |
| P0 / P1 | `0 / 0` |
| Production default | `BELIEF_OFF` |
| Restore / JSON / repository / disk I/O | `NOT IMPLEMENTED`（本 phase out of scope） |
| Phase2F.2B | 未開始 |

本 phase 證明的邊界是：

```text
LIVE WORLD
    ↓ pure capture at quiescent boundary
IMMUTABLE DETACHED GameSessionSnapshot(schema=1)
```

不宣稱 snapshot 已可 load、reconstruct、serialize、存檔或 atomic publish。

## 2. Baseline 與 final verification

Authoritative baseline 是 Phase2F.0-R：`PASS / FREEZE_FOUNDATION`、P0=0、P1=0、
P2=10、CORE_FOUNDATION_V1 frozen、production default `BELIEF_OFF`；baseline 為
`527 tests, 0 failures, 0 errors, 2 skipped`。

本 phase 新增 6 個 targeted tests；final Maven regression 為：

```text
Tests run: 533
Failures: 0
Errors: 0
Skipped: 2
```

必要命令均通過：

```text
mvn -q test                         PASS
mvn -q -DskipTests compile          PASS
git diff --check                    PASS
```

## 3. 實際新增／修改 classes

### 3.1 Snapshot production classes

| Class | 責任 |
| --- | --- |
| `GameSessionSnapshot` | schema-versioned immutable root 與 31 個 public snapshot record declarations |
| `GameSessionSnapshotFingerprint` | metadata-excluding canonical SHA-256 semantic fingerprint |
| `SnapshotCaptureException` | typed fail-closed capture error：quiescence、identity、validation、continuation |
| `GameSessionSnapshotService` | model-coordinated owner capture、canonical assembly、validation；無 simulation logic |
| `GameSessionSnapshotValidator` | detached DTO-only cross-domain validator；不 mutate |

### 3.2 Existing owner read seams used/extended

| Owner | Phase2F.2A seam |
| --- | --- |
| `StockMarketModel` | quiescent capture API、shared capture clock sample、RNG/world/journal/runtime access |
| `OrderBook` / `Order` | working order detached state、sequence/FIFO、logical placement age |
| `UserAccount` / `AccountLedger` | detached account snapshot、audit chain、frozen reservation coverage |
| `MarketAnalyzer` / `CandlePatternTracker` | pure immutable state capture |
| `ScenarioEventEngine` / `TransactionJournal` | pure event/journal state capture |
| `MarketBehavior` | `SnapshotState`：logical step/trend/mean/relative last-order age/cooldown |
| `OrderAgeTracker` | relative `captureAgesAt(...)`，不輸出 absolute creation time |
| `RetailInvestorAI` | order age、bot placement ticks、cancel cadence read seam |
| `MainForceStrategyWithOrderBook` | order age、management counter、next event tick、target/peak read seam |
| named actor / belief / goal / risk runtimes | existing bounded capture/evidence/risk read seams |

## 4. Snapshot DTO 與 adapter count

- Snapshot DTO count：`31` 個 `public record` declarations in
  `GameSessionSnapshot.java`，包含 root 與 nested records；`MarketBehavior.SnapshotState`
  是 owner read DTO，不計入 snapshot DTO count。
- Capture adapter count：`12` 個 logical owner mappings，集中由一個
  `GameSessionSnapshotService` orchestration；沒有新增第二套 domain model。
- All root/nested collections 使用 defensive copy；actor continuation maps、event
  impacts、belief contributors、Goal history、pending queues 與 journal records 都是
  detached data。

## 5. Final runtime flow

```text
completed participant decisions
→ OrderBook matching
→ AccountLedger/UserAccount settlement
→ fill-only stock price update
→ Goal/Belief/Risk post-settlement and T+1 transition
→ journal/analyzer/candle/event state settled
→ snapshotCaptureBoundary = true
→ StockMarketModel.captureSnapshot()
   → lifecycle lock
   → orderBook lock
   → owner adapters
   → canonical DTO assembly
   → GameSessionSnapshotValidator
   → detached snapshot return
```

`runSimulationTick()` 以 `snapshotCaptureBoundary=false` 包住整個 tick；`finally`
恢復 quiescent flag。capture 沒有任何 tick hook 會重新執行 participant 或 cognition。

## 6. Completeness matrix

| Domain | Authoritative state | DTO | Adapter / evidence | Status |
| --- | --- | --- | --- | --- |
| Session/world | tick、seed ref、price、volume、inventory summary | `SessionSnapshot` / `WorldSnapshot` | `StockMarketModel` + `Stock.snapshot()` | PASS |
| Analyzer | bounded price/volume/RSI/WAP state | `MarketAnalyzerSnapshot` | `MarketAnalyzer.captureState()` | PASS |
| Candle | current bucket/OHLCV/signal/closed candles | `CandleSnapshot` | `CandlePatternTracker.captureState()` | PASS |
| OrderBook | working BUY/SELL、remaining、status、FIFO、reservation、high-water | `OrderBookSnapshot` / `WorkingOrderSnapshot` | `OrderBook.captureWorkingOrderStates()` | PASS |
| Account | available/frozen cash/shares、audit chain | `AccountSnapshot` | `UserAccount.snapshot()` / `auditTrail()` | PASS |
| Journal | bounded semantic records、tick、participants、relative age | `TransactionJournalSnapshot` | `getTransactionHistory()` | PASS |
| RNG | stream identity/state/draw/Gaussian cache | `RngSnapshot` | registry capture | PASS |
| Event | active/request/cancel/sequence/definitions/history | `EventSnapshot` | `ScenarioEventEngine.captureState()` | PASS |
| Identity | six important actors + all bindings | `IdentitySnapshot` | resolver/registry/directory | PASS |
| Actor runtime | cadence、loss、cost、phase、order tracker、maker state | `ActorRuntimeSnapshot` / continuation DTO | family read seams | PASS |
| Goal | actual/terminal/history/evidence/progress | `GoalBeliefRiskSnapshot` / `GoalSnapshot` | named/common runtime reads | PASS |
| Belief/Risk | bounded belief view/queues、risk recovery | nested belief/risk DTO | actor runtime pure captures | PASS |
| Pending T+1 | source/delivery tick and execution semantic | `PendingObservationSnapshot` | Lao/Black current/next queues | PASS |

Progress is computed against detached account settled holdings only. No snapshot field is
allowed to become a private accounting truth.

## 7. Clock matrix

| Component | Existing source | Gameplay relevance | Snapshot representation | Downtime result |
| --- | --- | --- | --- | --- |
| `OrderBook` order age | logical model tick | yes | placement tick + logical age | does not advance |
| `OrderAgeTracker` | injected `Clock.millis()` | yes | relative age map by order ID | re-anchorable; no absolute authority |
| `MarketBehavior.lastOrderTime` | injected `Clock.millis()` | yes | relative `lastOrderAgeMillis` + `orderCooldownMillis` | stored snapshot does not age by itself |
| MarketBehavior trend/mean | mutable logical state | yes | `timeStep` / trend / mean | logical continuation |
| transaction tape speed | transaction timestamp + current Clock | existing strategy input | relative `ageMillisAtCapture`; absolute timestamp metadata only | restore can re-anchor later |
| injected Clock object | owner constructor dependency | no | 不進 DTO | 由新 session/runtime 注入 |
| `System.nanoTime()` in `EliteBotCoordinator` | latency/async diagnostic | no authoritative model continuation | omitted/reset | not gameplay time |
| UI/log timestamps | view/logger clock | no | omitted | not gameplay time |

The phase does not change existing gameplay clock semantics. It only adds relative-age read
seams and avoids storing an absolute clock value as the continuation authority. Future restore
must use the captured relative age and a new session anchor.

## 8. Purity matrix

| Authority | Before / after capture | Delta |
| --- | --- | ---: |
| Tick | same `StockMarketModel.getTimeStep()` | 0 |
| Price / volume | same `Stock` state | 0 |
| Accounts | same available/frozen state and audit high-water | 0 |
| Working orders | same IDs/status/remaining/reservations | 0 |
| Order sequence | same high-water | 0 |
| Gameplay RNG | same registry snapshot/draw state | 0 |
| Goal | no lifecycle evaluation/mutation | 0 |
| Belief | no update and no queue consumption | 0 |
| Risk | no evaluation/pause/recovery | 0 |
| Event | no `advance()` or random draw | 0 |
| T+1 queues | same current/next queue contents | 0 |

Evidence is provided by repeated capture fingerprint tests, initial-state capture tests,
working-order/frozen-resource fixture and 50-tick live capture fixture. Capture also rejects
plain non-stateful gameplay `Random` with typed `UNSUPPORTED_CONTINUATION` instead of making
an unsafe empty RNG snapshot.

## 9. Canonical ordering

| Collection | Canonical key/order |
| --- | --- |
| Accounts | actor/owner ID |
| Actors | actor ID |
| Working orders | BUY before SELL, price ascending, sequence ascending, order ID |
| RNG | stream ID |
| Goals | actor ID; goal history keeps captured chronological order |
| Beliefs | belief key / qualified ID |
| Pending observations | actor, delivery tick, source tick, source identity, semantic and order fields |
| Journal | bounded journal insertion order |
| Events | definition/event ID; history keeps engine order |

DTO constructors defensively sort maps；the validator rejects noncanonical root list order.
Fingerprint independently sorts semantic collections where insertion order is not part of
the domain meaning.

## 10. Frozen boundaries / invariant regression

- `OrderBook` remains the sole matcher；capture never submits/cancels/fills。
- `UserAccount` / `AccountLedger` remains the sole writable accounting truth；capture never
  freezes/unfreezes/settles。
- Price remains fill-only；snapshot capture never calls price mutation。
- Actor identity is stable；capture builds an identity map and never creates an actor。
- Goal progress remains settled-only；Belief/Goal/Risk state is read-only at capture。
- T+1 own-execution semantics remain source tick → delivery tick `+1`。
- `BELIEF_OFF` remains default；GOAL_AWARE remains actor-scoped and opt-in。
- no new gameplay Random、`ThreadLocalRandom`、`Math.random` or `UUID.randomUUID` draw。
- no private NPC state is wired into formal UI。

## 11. Tests added / changed

1. `GameSessionSnapshotCaptureTest`
   - initial detached/validated capture and repeated fingerprint；
   - typed unsupported legacy Random failure；
   - working BUY、logical placement age、frozen cash and sequence high-water；
   - canonical root ordering rejection。
2. `GameSessionSnapshotTickCaptureTest`
   - 50 real simulation ticks、bounded journal、RNG、actor/Goal directory and repeat fingerprint。
3. `GameSessionSnapshotClockCaptureTest`
   - MarketBehavior `SnapshotState` capture with controllable Clock；
   - no absolute last-order timestamp in DTO；
   - a returned snapshot remains unchanged after external wall-clock advancement。

Targeted evidence：`6 tests, 0 failures, 0 errors, 0 skipped`。
Full evidence：`533 tests, 0 failures, 0 errors, 2 skipped`。

## 12. Explicit non-implementation checklist

| Item | Result |
| --- | --- |
| GameSession restore | NO |
| detached reconstruction | NO |
| atomic publish | NO |
| JSON/Jackson/Gson codec | NO |
| repository/save slot | NO |
| disk I/O/autosave | NO |
| Save/Load UI | NO |
| matching semantics | unchanged |
| accounting semantics | unchanged |
| RNG contract | unchanged |
| order-sequence contract | unchanged |
| Goal lifecycle | unchanged |
| Belief boundary | unchanged |
| Risk authority | unchanged |
| tick ordering | unchanged |

## 13. Risks / intentional limitations

1. No independent market-capacity owner exists in current model；`marketCapacity` is a
   conservative inventory-derived value and must be reconciled before full restore.
2. Public service direct calls rely on the caller's quiescence coordination；the canonical
   model facade supplies lifecycle and OrderBook lock order.
3. Relative age capture is ready, but actual re-anchor/reconstruction is intentionally deferred
   to Phase2F.2B；this is not a hidden restore implementation。
4. Existing legacy tape-speed calculations still use their injected Clock at runtime；the
   capture DTO retains relative transaction age without silently changing this gameplay path.
5. Current pending cognitive queues are captured for actor runtimes that expose them (Lao
   Wang/Black Shark)；actors without such queues have none in the current owner inventory.

These are bounded P2 follow-ups. No P0/P1 evidence requires reopening CORE_FOUNDATION_V1.

## 14. Phase2F.2B readiness

The capture side is ready for a separately approved restore design/implementation phase:

- schema and detached validation boundary exists；
- order sequence and RNG state are already frozen foundation seams；
- relative clock-age representation exists；
- working-order reservation and account frozen coverage are cross-validated；
- no current implementation adds restore, repository or disk I/O。

Phase2F.2B is **not started**. Next phase must first define detached reconstruction and
validation-before-mutation/atomic publish, including the market-capacity and clock re-anchor
limitations above.

## 15. Git diff summary

Phase2F.2A implementation adds the `persistence.snapshot` root/fingerprint DTO layer,
`persistence.capture` coordinator/error layer and `persistence.validation` validator；it
adds only bounded read seams to existing model owners and three focused capture tests. No
Maven dependency、UI、Career、new actor、matching/accounting rewrite、golden rewrite、
destructive Git operation、restore method、codec、repository or disk I/O was added.

The worktree also contains earlier Phase2B–2F foundation changes；this report attributes the
snapshot-specific files and read seams above to 2F.2A and leaves unrelated prior changes
untouched.
