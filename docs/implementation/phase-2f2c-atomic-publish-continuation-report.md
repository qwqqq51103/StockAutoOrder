# Phase 2F.2C — Atomic Session Publish & Deterministic Continuation Implementation Report

日期：2026-09-19  
Phase：`2F.2C`  
範圍：in-memory `Snapshot → Detached Restore → Atomic Publish → Continue`

## 1. Executive Result

Phase2F.2C 的 implementation correctness 已完成：

- `GameSessionRuntime` 成為 production authoritative session root。
- detached restore graph 具備一次性 `DETACHED → PUBLISHED / DISPOSED` lifecycle。
- A→B publish 只在 POST_SETTLEMENT／quiescent boundary 做一次 reference commit。
- pre-commit failure 保留 A；post-commit cleanup failure 保留 B，沒有危險的雙向 rollback。
- tick、capture、player command、market intervention 與 controller mutation routes 受同一
  root lock ordering 控制。
- U（uninterrupted）與 R（capture→detached restore→publish→continue）不重播 prefix，
  required continuation matrix exact。
- `OrderBook`、帳務、價格、RNG algorithm、sequence ownership、Goal／Belief／Risk
  semantics 沒有被重寫。

本 phase 沒有開始 JSON、repository、disk save/load、Save UI、Career persistence 或
Phase2F.2D。

## 2. 實際新增與修改 classes

### 2.1 Session ownership / publish

新增：

- `StockMainAction.persistence.session.GameSessionRuntime`
- `SessionLifecycleState`
- `SessionGeneration`
- `SessionPublishException`

修改：

- `StockMarketModel`：session lifecycle flags、model lock seam、detached activation、
  retirement、quiescent capture boundary、late callback gate。
- `DetachedRestoredGameSession`：一次性 detached token lifecycle。
- `StockMarketSimulation`：application entry 建立 root。
- `StockMarketController`：scheduler、command、configuration mutation 與 listener
  handoff 接到 root。
- `PersonalTradeCoordinator`：trade commands 改由 root 執行。
- `MarketInterventionService`：介入工作在 root current session 上執行。
- `OrderBook`：retired late-publication 的 non-blocking guard；matching algorithm 未改。

### 2.2 Continuation state / fingerprint

新增：

- `StockMainAction.persistence.continuation.GameplayContinuationFingerprint`
- `StockMainAction.model.bot.BotStrategyContinuationState`

修改：

- `GameSessionSnapshot`：bot continuation、technical indicator snapshot、event
  title/description 的 backward-compatible DTO fields。
- `GameSessionSnapshotService`：capture bot strategy、technical state 與 event definition
  原始 iteration order。
- `GameSessionSnapshotRestoreService`：restore bot/technical state、event labels 與
  event-order cursor；沒有 normal tick/replay。
- `GameSessionSnapshotFingerprint`：continuation-only projection、ephemeral field
  exclusions、bot/technical state、event order preservation。
- `BotStrategy`、`AdaptiveBotStrategy`、`RegimeAwareBotStrategy`、`BotSignalEngine`：
  bounded strategy continuation capture/restore。
- `TechnicalIndicatorsCalculator`：bounded internal state capture/restore。

## 3. Final runtime flow

```text
GameSessionRuntime.current()
    │
    ├─ runSimulationTick()
    │    └─ model.lifecycleLock → existing tick → OrderBook → settlement
    │                              → POST_SETTLEMENT boundary
    │
    ├─ captureSnapshot()
    │    └─ model.captureSnapshot() at the same quiescent boundary
    │
    ├─ player / intervention / configuration command
    │    └─ root lock → current model lifecycle lock → domain operation
    │
    └─ publish(detached, expectedGeneration)
         ├─ validate token / generation / A boundary / B detached boundary
         ├─ prepare and activate B without gameplay work
         ├─ commit current reference + generation once
         ├─ retire and cleanup A
         └─ listener/UI rebind after commit
```

`StockMarketModel` 仍是 gameplay state owner；root 不持有第二份 market、account、
OrderBook、Goal、Belief 或 Risk state。

## 4. Session ownership and single active session

- `GameSessionRuntime` 以 `AtomicReference<SessionSlot>` 暴露唯一 current session。
- `activeSessionCount()` 對未 closed root 固定回報 1；closed root 回報 0。
- generation 初值為 1，每次成功 publish 遞增一次；generation 是 application lifecycle
  metadata，不進 gameplay fingerprint。
- production routes 不可保留 A 作為 fallback current model。
- A 可以在 test object 中被檢查，但 publish commit 後 A 一定 `retired/closed`，不能再
  tick、接受 command 或生產 callback mutation。

## 5. Quiescent boundary / lock ordering / commit point

正式 ordering：

```text
GameSessionRuntime.lifecycleLock
  → StockMarketModel.simulationLifecycleLock
    → StockMarketModel.orderBookLock
      → existing OrderBook domain lock
```

publish 先使 root 進入 `QUIESCING`，再由 A/B 各自驗證 boundary。實際 commit point 是
`current.set(new SessionSlot(B, nextGeneration))` 與同批 generation update；此後 root
進 `PUBLISHING`，A 才被 retire。沒有 A/B incremental hybrid。

先前 callback 反向取得 model lock 造成的死結已移除；OrderBook publication 只做
retired flag non-blocking check，避免 tick 持 model lock 等待 callback。

## 6. Normal publish and failure handling

### Normal publish

`GameSessionRuntimePublishTest` 驗證 B 成為 current、generation=2、A retired、detached
token=PUBLISHED，且 A 不能再 tick、B 可以繼續。

### Pre-commit failure

`BEFORE_COMMIT` failure 驗證：

- A 仍是 current、usable。
- generation 不變。
- B 被 rejected/disposed。
- 沒有 partial reference swap。

### Post-commit cleanup failure

`AFTER_REFERENCE_SWAP_BEFORE_OLD_CLEANUP` failure 驗證：

- B 仍是 authoritative current。
- generation 已遞增。
- A 已 retired，不可恢復為 current。
- failure code 是 `POST_COMMIT_CLEANUP_FAILED`。

### Stale / double / disposed

wrong expected generation、同一 detached token 第二次 publish、已 disposed token 都會
拒絕；concurrent publish with same expected generation 只允許一個 commit。

## 7. Controller, scheduler and listener handoff

- `StockMarketSimulation` 不再把裸 model 同時交給各個 production route，而是建立
  一個 `GameSessionRuntime`。
- root scheduler 是 primary tick owner；legacy model scheduler 仍保留相容 API，但
  publish activation 會停止 detached/retired model 的 scheduler。
- personal trade、cancel all、matching mode、market intervention 都走 root。
- 主力手動設定、AI 設定、event parameters、retail strategy config mutation 也走 root，
  避免 publish 期間寫入舊 model。
- publish listener 解除 A 的 model／transaction／trade listener，再綁定 B，更新
  controller model field 與 MainView model。
- listener/UI handoff failure 屬 post-commit；不會嘗試把 B 換回 A。

## 8. Detached lifecycle and no replay

`DetachedRestoredGameSession` 建立時把 restored model 標記為 detached，禁止 tick、
normal command 與 scheduler。只有 publish commit 會 consumption token 並 activate B。

restore/publish 沒有呼叫：

- `runSimulationTick`、OrderBook processing、normal order submit 或 settlement。
- Goal、Belief、Risk evaluation。
- event advance、RNG draw、sequence allocation。
- prefix replay。

## 9. Deterministic continuation fingerprint

`GameplayContinuationFingerprint` 包含 market、accounting、working order/FIFO sequence、
RNG、journal、event、actor runtime、Goal、Belief、Risk、T+1、analyzer、candle、bot
strategy 與 technical indicator continuation state。

排除 snapshot ID、generation、object identity、UI/log identity、capture-relative wall-clock
age 與 gameplay-independent transaction/order UUID map keys；working order 的 sequence、
side、price、remaining、owner 與 future allocation state 仍保留。

## 10. Continuation gap fixes

短續行 initially exposed three real restore gaps，均以 restore-only adapter 修正：

1. `AdaptiveBotStrategy`／`BotSignalEngine` 的 signal history、bandit 與 previous fields。
2. `TechnicalIndicatorsCalculator` 的 bounded history、EMA/MACD/KDJ/Bollinger state
   與 last outputs。
3. Scenario event definitions 的 list iteration order、title/description，以及
   restore 後 event-order reconciliation cursor。

這些修正沒有改 event weighted selection algorithm、OrderBook matching、AccountLedger
settlement、RNG stream 演算法或 tick ordering。

## 11. Formal continuation matrix

`GameSessionRuntimeContinuationTest` 實際通過：

| Seed | Checkpoint | End | 結果 |
|---:|---:|---:|---|
| 42 | 500 | 1500 | EXACT |
| 1001 | 500 | 1500 | EXACT |
| 20260911 | 500 | 1500 | EXACT |
| 987654 | 500 | 1500 | EXACT |
| 987654 | 2500 | 5000 | EXACT |
| 987654 | 5000 | 10000 | EXACT |

另有 `42@10→60` 每 tick exact short fixture。既有
`BlackSharkGoalAwareActivationGateTest` 保留 seed 42／1500 tick 的 same-seed
GOAL_AWARE replay evidence；本 phase 沒有把 GOAL_AWARE 改成 global default。

## 12. Expected publish delta audit

在 publish commit 本身，以下 delta 皆應為 0；publish correctness tests 與 continuation
fingerprint 驗證支持此邊界：

| 項目 | Publish delta |
|---|---:|
| logical tick | 0 |
| price | 0 |
| cash / shares / frozen resources | 0 |
| OrderBook mutation / matching / settlement | 0 |
| sequence allocation | 0 |
| gameplay RNG draw | 0 |
| Goal mutation | 0 |
| Belief update | 0 |
| Risk evaluation | 0 |
| event advance | 0 |
| dual-live session | 0 |
| old-session production mutation after commit | 0 |

## 13. Invariants and information boundary

- `OrderBook` 仍是唯一 matcher；沒有第二撮合引擎。
- `UserAccount / AccountLedger` 仍是唯一 writable accounting truth；沒有第二帳戶或
  settlement path。
- price 只由 actual fill 改變；publish 不寫 price。
- Goal progress 仍只使用 settled holdings；pending T+1 不會在 publish 被消費。
- Belief 不直接讀取 publish root 以產生 OrderIntent；Goal／Strategy／Tactical／Risk／
  Execution／OrderIntent 邊界未被放寬。
- private Goal、Belief、Risk、thesis 與 snapshot truth 沒有加入正式 UI；它們只出現在
  test/restore diagnostics。
- `BELIEF_OFF` 是 default；Lao Wang／Black Shark GOAL_AWARE 仍是 explicit actor-scoped
  mode，其他 actor 不會因 publish seam 被切換。
- `marketCapacity` 仍為 `DERIVED`，沒有第二個 writable owner。

## 14. Tests and evidence

新增／修改的 Phase2F.2C test：

- `GameSessionRuntimePublishTest`：normal publish、pre-commit failure、post-commit
  failure、stale/double/disposed token、publish-vs-publish serialization。
- `GameSessionRuntimeContinuationTest`：short exact continuation 與 required formal
  matrix。

既有 Phase2F.2B restore coverage 仍保留 active/paused Goal、Risk、T+1、24h fake-clock
與 cross-domain restore checks；既有 Phase2D GOAL_AWARE deterministic replay、Kevin、
Lao Wang、Black Shark、Yongsheng、BELIEF_OFF、GOAL_SHADOW 與 core accounting/matching
regressions 仍作 full Maven regression。

最終驗證結果：

- `mvn -q -DskipTests compile`：PASS。
- `mvn -q test`：PASS；557 tests、0 failures、0 errors、2 skipped。
- `git diff --check`：PASS；Git 僅回報既有工作樹檔案的 LF→CRLF warning，沒有 whitespace error。

## 15. Intentional behavior differences

- publish 後 application generation 會改變；它是 lifecycle metadata，不是 gameplay
  difference。
- A 的 scheduler／listener 在 commit 後停止或 rebind；這是 ownership handoff，不是
  gameplay decision。
- continuation fingerprint 不比較 capture-relative age、snapshot ID 與 gameplay-
  independent UUID；這是為了比較真正 gameplay state，而不是 object identity。
- GOAL_AWARE 的真實 market divergence 若由 actor decision 造成，允許出現在後續
  branch；本 phase 的 U/R matrix 使用相同 mode 與相同 checkpoint，publish 本身不得
  造成 delta。

## 16. Remaining risks

- 本 phase 仍是 in-memory seam；process restart、JSON schema compatibility、repository
  durability 與 disk atomicity 尚未實作。
- UI viewer 若在 publish 前已開啟，listener rebind 有 post-commit UI timing risk；它不會
  回寫 gameplay，但應在未來 UI persistence phase 做專門驗證。
- 裸 `StockMarketModel` 相容 API 仍可被測試或非 application caller 直接使用；這不會
  變成 production current owner，但未來應逐步集中至 root facade。
- `marketCapacity` 仍為 derived placeholder，沿用 Phase2F.2A/B 的 P2 limitation。
- post-commit cleanup failure 已安全地保留 B，但若外部 UI handoff 失敗，需透過 diagnostics
  讓 operator 知道 B 已是 authoritative session。

## 17. Phase2F.2D readiness

`Phase2F.2C` 的 atomic publish 與 deterministic continuation seam 已達到可交付
correctness。若要開始後續工作，下一階段只能另立 Phase2F.2D 來處理 codec/repository
或指定的 persistence boundary；本次沒有自動開始 Phase2F.2D。

## 18. Git diff summary

本次 Phase2F.2C 變更集中於：

- session root、lifecycle、generation、publish exception 與 detached token。
- model/order callback lifecycle guard 與 application controller/service routing。
- snapshot continuation adapters、fingerprint 與 deterministic tests。
- atomic publish contract、deterministic continuation contract、gaps status 與本報告。

既有工作樹中的 Phase2B～Phase2F.2B 變更均保留，沒有使用 `git reset`、`git clean`、
`git checkout` 或 `git restore` 清理其他工作。
