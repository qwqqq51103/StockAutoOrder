# Phase 2F.2B — Detached Restore Adapters & Cross-domain Reconstruction Implementation Report

## 1. Executive Result

Phase2F.2B 已完成：

```text
Decision: PASS_RESTORE
Restore Contract: DETACHED_RESTORE_V1_COMPLETE
Production default: BELIEF_OFF
Phase2F.2C: NOT STARTED
```

本 phase 將 Phase2F.2A 的 immutable `GameSessionSnapshot` V1，透過
`GameSessionSnapshotRestoreService` 重建為一個全新的 detached `StockMarketModel`。
Restore 只使用 restore-only adapters，不把 detached world publish 回 live world，也不
執行 replay、tick、matching、settlement、normal order submit 或 Goal／Belief／Risk
evaluation。

驗證結果：

- full Maven：`550 tests, 0 failures, 0 errors, 2 skipped`；
- Phase2F.2B targeted restore：`17 tests, 0 failures, 0 errors, 0 skipped`；
- formal restore matrix：`42 / 1001 / 20260911 / 987654 × 1500` 與
  `987654 × 5000` 全部 capture → restore → recapture fingerprint exact；
- invalid snapshot rejection、live isolation、active／paused Goal、Risk pause、T+1
  pending observation、FIFO、partial fill、high-water、24 小時 downtime 全部通過；
- `mvn -q -DskipTests compile` 與 `git diff --check` 通過。

## 2. Scope and Boundaries

### In scope

- Snapshot V1 pre-validation；
- detached `StockMarketModel` 建構與 owner graph 重建；
- world、market analyzer、candle、event、account、working order、journal、RNG、
  actor continuation、Goal、Belief、Risk 與 pending T+1 restore；
- clock re-anchor 與 relative age preservation；
- restore 後 cross-domain validation；
- typed restore error 與失敗隔離；
- Phase2F.2B formal fixtures、long-run support 與 regression evidence。

### Out of scope

- live session publish、swap、mode switch、atomic replacement；
- JSON、codec、repository、save/load、disk I/O；
- gameplay replay continuation proof、tick advance、matching、settlement；
- UI、Career persistence、Memory、Relationship、Attention、其他 actor migration；
- Phase2F.2C implementation。

## 3. Actual Classes Added or Modified

### Production

新增 `StockMainAction.persistence.restore`：

- `SnapshotRestoreException`：bounded typed restore error code；
- `DetachedRestoredGameSession`：detached model、source snapshot 與 recapture fingerprint
  的結果容器；
- `GameSessionSnapshotPreValidator`：snapshot DTO validator 之上的 restore-specific
  contract gate；
- `GameSessionSnapshotRestoreService`：detached reconstruction coordinator；
- `RestoredWorldValidator`：cross-domain graph、account binding 與 recapture fingerprint
  validator。

修改：

- `AccountLedger`：補上 restore-only state seam；並修正同一批 settlement mutation
  以同一筆 `before` state 記錄而造成 audit chain 斷鏈的問題。現在每筆 mutation 都以
  連續的 `before → after` state 記錄；accounting authority、settlement ownership、
  cash／stock semantics 均未改變。

本 phase 沿用 Phase2F.2A 與 Core Foundation 已建立的 `StockMarketModel`、
`OrderBook`、`Order`、`Transaction`、`UserAccount`、RNG registry、actor restore seam
與 snapshot DTO；沒有建立第二個 matching engine、account owner、portfolio owner 或
market-capacity manager。

### Tests

- `GameSessionSnapshotRestoreTest`：initial restore、object independence、FIFO 與 live
  isolation；
- `GameSessionSnapshotInvalidRestoreTest`：duplicate／high-water order、缺 RNG、unknown
  actor／Goal、非法 pending delivery rejection；
- `GameSessionSnapshotRestoreCoverageTest`：working BUY／SELL、frozen reservation、
  partial fill、high-water continuation、T+1、active event、24h downtime、重要 actor
  identity、active Goal、paused Goal；
- `GameSessionSnapshotRestoreLongRunTest`：正式 seed／horizon restore matrix。

## 4. Final Runtime Flow

```text
GameSessionSnapshotRestoreService.restore(snapshot, clock)
  → GameSessionSnapshotPreValidator
  → new StockMarketModel(seedReference, clock)
  → DetachedActors directory validation
  → frozen core owner check
  → ScenarioEventEngine restore
  → Stock / MarketAnalyzer / Candle / core tick restore
  → UserAccount / AccountLedger direct restore
  → working Order / FIFO / order high-water restore
  → bounded TransactionJournal restore with new clock anchor
  → complete DeterministicRandomRegistry state restore
  → family actor continuation restore
  → Kevin / Lao Wang / Black Shark / Yongsheng Goal-Belief-Risk restore
  → pending T+1 queue restore without consumption
  → RestoredWorldValidator
  → DetachedRestoredGameSession
```

任何步驟失敗都會 close 新建的 detached model，轉為
`SnapshotRestoreException`；restore service 沒有 live model 參數，也沒有 publish
callback，因此不能從本 phase 觸發 live replacement。

## 5. Snapshot Pre-validation

除了既有 `GameSessionSnapshotValidator`，本 phase 增加以下 gate：

- schema 必須為 `1`，ruleset 必須為 `CORE_FOUNDATION_V1`；
- session 必須 seeded，logical tick 必須可由目前 runtime 表示；
- symbol、journal capacity 與目前 frozen model contract 必須一致；
- `marketCapacity` 必須等於 capture 時的 `marketInventory`；
- RNG stream ID 不可重複，algorithm／version／state／Gaussian cache 必須合法；
- root pending observations 必須與 named actor current／next queue 一致，delivery tick
  必須嚴格晚於 source tick；
- Belief mode 僅接受 `BELIEF_OFF`、`OBSERVE_ONLY`、`GOAL_SHADOW`、`GOAL_AWARE`；
- order ID／sequence、owner／account、reservation、Goal owner、future evidence、Risk
  state、event state 與 pending queue 均 fail closed。

Restore 之前的 validation 不會先配置或返回一個可被 caller 使用的 detached world。

## 6. Detached World and Domain Ownership

| 領域 | Phase2F.2B owner | restore 行為 |
| --- | --- | --- |
| Matching | `OrderBook` | direct working queue／FIFO restore，不呼叫 submit |
| Accounting | `UserAccount`／`AccountLedger` | direct state／audit restore，不 freeze、settle 或合成 mutation |
| Price | `Stock`，由實際 fill 改變 | 只載入 snapshot price，不製造 fill |
| Order sequence | `OrderSequenceAllocator`／`OrderBook` | direct high-water restore，不 allocation |
| RNG | `DeterministicRandomRegistry` | validate complete stream set 後 exact restore |
| Goal | actor-owned runtime | direct continuation restore，不重新判斷 |
| Belief | actor-owned runtime | direct view／state／queue restore，不用 truth 重算 |
| Risk | actor-owned policy | direct recovery restore，不 pause／resume evaluation |
| Event | `ScenarioEventEngine` | direct frame/history restore，不 advance |
| Identity | existing actor directory | fresh actors 對回 stable identity/account binding |

detached graph 中每個 actor 都有自己的 `Trader` 與 `UserAccount` object。working
order 的 `trader`、`traderAccount` 與 detached actor account 必須是同一 object；不能
共享 mutable account。六個重要 identity 均保留：

```text
actor.kevin
actor.lao_wang
actor.black_shark_capital
actor.yongsheng_investment
actor.lin_guo_xiong
actor.alpha_trading
```

## 7. Goal / Belief / Risk / T+1 Semantics

- Goal actual、terminal、history、evidence、progress 直接重建；progress 仍只以
  detached account 的 settled holdings 驗證；
- Lao Wang、Black Shark 的 GOAL_AWARE state 只恢復 actor-private continuation，不重跑
  coordinator，也不在 restore 時建立新 Goal；
- Belief view、belief entries、diagnostic fingerprint 與 current／next own-execution
  queue 直接恢復；Belief `observedTick` 以 snapshot update tick 為準，因此合法的
  stale evidence 不會因 restore 被錯誤當成最新觀察；
- Risk recovery policy 直接恢復，不由 restore 觸發 PAUSE、RESUME 或 invalidation；
- pending observation 保留 source tick → delivery tick 的 T+1 語意，restore 不消費 queue；
- restore 不建立 Goal → Order ownership link，也不把 open order 當成 Goal cognition
  obstruction。

## 8. Clock Re-anchor and Downtime

Restore 對 wall-clock 採 re-anchor，不把 downtime 轉成 gameplay progress：

- transaction 使用 snapshot relative age 與 restore clock 建立新 timestamp；
- `MarketBehavior`、`OrderAgeTracker`、retail／main-force managed order age 使用
  relative age；
- logical tick、placement tick、Goal tick、pending delivery tick 保持原值；
- clock 前進 24 小時不會 advance simulation、expire logical cooldown 或 consume queue。

active event、transaction age、order age、cooldown remaining 在相同 logical state 下均
可被 recapture fingerprint 證明一致。

## 9. Cross-domain Validation and Error Isolation

`RestoredWorldValidator` 完成：

1. detached graph 的 actor／account identity uniqueness；
2. working order 的 detached account binding；
3. recapture snapshot DTO validation；
4. source semantic fingerprint 與 restored semantic fingerprint exact comparison；
5. 不 repair、不 replay、不 advance、不 submit、不 settle、不 allocation。

任一 mismatch 都轉為 `CROSS_DOMAIN_MISMATCH`。其他 malformed state 依 bounded
`SnapshotRestoreException.Code` 分類，包括 `INVALID_SNAPSHOT`、`INVALID_ORDER`、
`INVALID_GOAL`、`INVALID_BELIEF`、`INVALID_RISK`、`INVALID_EVENT`、`RNG_MISMATCH` 與
`RESTORE_FAILED`。失敗只 dispose detached graph，live graph 不會被傳入或修改。

## 10. marketCapacity Classification

目前 repository 沒有獨立的 market-capacity authoritative owner。Phase2F.2B 因此維持：

```text
marketCapacity = DERIVED
value = capture-time marketInventory
```

Restore 只驗證並載入這個 bounded derived value，不建立假的 capacity manager，也不將
它升格為第二個 inventory truth。這是已知、明確記錄的 P2 limitation，不影響 detached
restore purity。

## 11. Formal Test Evidence

### Targeted Phase2F.2B

```text
GameSessionSnapshotRestoreTest              4 passed
GameSessionSnapshotInvalidRestoreTest      4 passed
GameSessionSnapshotRestoreCoverageTest     8 passed
GameSessionSnapshotRestoreLongRunTest      1 passed
Total                                     17 passed
```

### Formal restore matrix

每個 case 均為 source capture → detached restore → detached recapture，要求 semantic
fingerprint exact：

| Seed | Horizon | Result |
| ---: | ---: | --- |
| 42 | 1500 | PASS |
| 1001 | 1500 | PASS |
| 20260911 | 1500 | PASS |
| 987654 | 1500 | PASS |
| 987654 | 5000 | PASS |

Coverage fixtures 另外證明：

- working BUY／SELL reservations 與同價 FIFO preserved；
- partial fill 的 original quantity、remaining quantity、sequence preserved；
- persisted order sequence high-water gap preserved，後續新 order 從 high-water 後開始；
- pending T+1 queue 未被 restore 消費；
- active event、journal relative age 與 24h downtime preserved；
- actor-scoped GOAL_AWARE mode 與六個重要 identity preserved；
- active Goal 的 lifecycle／settled progress preserved；
- paused Goal、Risk pause、defensive continuation 與 Goal identity preserved；
- malformed order／RNG／actor／Goal／pending state 在 detached result 返回前拒絕。

### Regression

```text
mvn -q -DskipTests compile : PASS
mvn -q test                        : 550 tests, 0 failures, 0 errors, 2 skipped
git diff --check                   : PASS
```

full Maven 仍包含既有 Kevin、Lao Wang、Black Shark、Yongsheng、Core Foundation、
RNG／sequence、OrderBook、accounting、event、UI 與 snapshot capture regression；沒有
改寫 golden result。

## 12. Purity and Invariant Evidence

| Check | Result |
| --- | --- |
| live world mutation during restore | 0 |
| shared mutable actor/account owner | 0 |
| double freeze | 0 |
| gameplay replay / tick advance | 0 |
| normal order submit / matching / settlement | 0 |
| sequence allocation during restore | 0 |
| gameplay RNG draw after constructor bootstrap | 0 |
| duplicate settlement | 0 |
| negative cash／shares | 0 |
| stale terminal order obstruction | 0 |
| second `OrderBook` matcher | 0 |
| second accounting truth | 0 |
| price mutation without fill | 0 |
| future evidence／future logical age | 0 |
| private Goal／Belief／Risk leakage to formal UI | 0 |
| new restore-path random／UUID source | 0 |

`OrderBook` 仍是唯一 matcher，`UserAccount / AccountLedger` 仍是唯一 writable
accounting truth，price 仍只能由實際 fill 改變；Goal progress 仍只使用 settled holdings。
新 model constructor 的既有初始化 draw 是本 contract 明確允許的 bootstrap 行為；完整
snapshot RNG stream set 會在 detached world 返回前 exact restore，因此對外 continuation
看到的 RNG state 與 source 相同，沒有額外 gameplay draw 或 RNG drift。

## 13. Intentional Behavior Difference

本 phase 唯一有意的 domain-level code correction 是 `AccountLedger` 的 audit chain
連續性：同一批多筆 settlement 以前可能各自以 batch 起點作 `before`，使 immutable
snapshot capture 的 audit validation 看到斷鏈；現在每筆 mutation 使用前一筆 after
作為下一筆 before。這不改變 cash、stock、freeze、settlement 或 owner semantics，只
使既有 accounting truth 能被正確保存與還原。

其他玩法與 actor 行為沒有因 detached restore 而改變；restore 只重建 snapshot 代表的
state，不執行任何新的 cognition 或 gameplay。

## 14. Rollback and Operational Meaning

Phase2F.2B 的 rollback 是建構失敗即丟棄 detached graph，原 live world 保持不變。由於
本 phase 沒有 live publish／swap，因此不需要在本 phase 定義 live ownership handoff。

三個 production persistence 邊界保持清楚：

```text
capture snapshot → detached restore → (Phase2F.2C 才能設計) atomic live publish
```

本 phase 沒有修改 production default，也沒有把 detached result 接到正式 save/load。

## 15. Git Diff Summary

本 phase 直接新增／修改的檔案：

- production restore classes：5 個；
- `StockMainAction/src/main/java/StockMainAction/model/account/AccountLedger.java`：
  restore seam 與 audit chain continuity correction；
- restore tests：4 個；
- `docs/architecture/game-session-restore-v1-implementation-contract.md`；
- 本報告；
- `docs/architecture/gaps.md` 的 Phase2F.2B status。

目前 working tree 同時包含前序 Phase2B～Phase2F.2A 的使用者變更；本 phase 沒有
reset、clean、checkout、restore unrelated file，也沒有把前序 dirty diff 視為本 phase
新增內容。

## 16. Remaining Risks

- `marketCapacity` 仍是 inventory-derived bounded placeholder，待未來有明確 owner 時再
  重新評估；
- restore 後的 detached world continuation 與 live publish atomicity 尚未驗證，這是
  Phase2F.2C 的責任；
- JSON／repository／disk persistence 尚未存在，因此本報告只證明 in-memory DTO
  capture／restore；
- restore-specific 10000 tick matrix 非本 phase mandatory gate，既有 actor long-run
  tests 的 10000 tick regression 不等同於 live publish proof；
- `AccountLedger` 的 audit chain correction 應在後續 accounting review 持續保留回歸
  測試。

## 17. Phase2F.2C Readiness

具備開始 Phase2F.2C planning 的基礎 evidence：

- V1 snapshot 可完整重建 detached world；
- source／recapture fingerprint exact；
- actor/account/order ownership graph validated；
- invalid input fail closed；
- full regression clean。

但本 phase 不自動開始 Phase2F.2C。下一階段若獲得明確授權，應只處理 quiescent
boundary、atomic publish／swap、live ownership handoff、failure rollback 與 publish 後
continuation proof；不得把 JSON、UI 或 Career persistence 混入本 phase。

## 18. Final Status

```text
Phase2F.2B = COMPLETE
Decision = PASS_RESTORE
Restore Contract = DETACHED_RESTORE_V1_COMPLETE
Foundation = CORE_FOUNDATION_V1 FROZEN
Production Default = BELIEF_OFF
Phase2F.2C = NOT STARTED
```
