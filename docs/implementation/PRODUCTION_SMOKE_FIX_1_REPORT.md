# PRODUCTION-SMOKE-FIX-1 Implementation Report

## 1. Executive Decision

**PRODUCTION-SMOKE-FIX-1 = PASS**

本次只處理兩個 production smoke defect：

1. Save/Load 後 detached session 無法恢復動態 elite RNG stream。
2. 正式交易畫面在 refresh／排序後以 JTable row index 維持委託選取，造成選取錯位與批次取消體驗不可靠。

Core Foundation、OrderBook、AccountLedger／UserAccount、交易撮合、價格語意與既有 persistence schema 均未被放寬或重寫。

## 2. Baseline and Scope

- Baseline：既有 persistence、formal trading UI、actor runtime 與長跑 regression。
- 本次實際完整回歸：`601 tests / 0 failures / 0 errors / 2 skipped`。
- 既有工作樹包含前期 Phase 變更；本報告只列本次 defect 所涉及的 production／test 檔案，不將其他既有 dirty worktree 變更誤列為本次 scope。
- 未開始 Phase 3B、chart depth、legacy UI cleanup 或其他玩法／actor migration。

## 3. Defect A — RNG Save/Load Restore Failure

### 3.1 Reproduction

在修補前，以 `StockMarketModel.configureEliteBots(false, 2)` 建立兩個動態 stream，捕捉 snapshot 後直接建立 fresh detached model 進行 restore，穩定重現：

```text
detached RNG restore failed: RNG snapshot stream set mismatch:
missing=[], extra=[rng.actor.elite_bot.1, rng.actor.elite_bot.2]
```

重現證明 snapshot capture 已包含 dynamic streams，但 detached constructor 沒有重建相同 owner topology。

### 3.2 Root Cause

- `StockMarketModel.configureEliteBots(...)` 是 dynamic elite owner 的正式建立／替換點。
- elite coordinator 的 gameplay RNG 以 `rng.actor.elite_bot.1..3` 註冊到 `DeterministicRandomRegistry`。
- `GameSessionSnapshotService` 已正確捕捉 registry 的完整 stream set。
- detached restore 原本只呼叫 `new StockMarketModel(seed, clock)`，未依 snapshot 的 dynamic topology 建立 elite owner。
- `DeterministicRandomRegistry.restoreAllRngStates(...)` 的 strict exact-set validation 正確拒絕 mismatch；這不是應被忽略的錯誤。

### 3.3 Repair

新增 restore-only topology seam：

- `StockMarketModel.prepareDetachedRngTopology(RngSnapshot)`
  - 從 snapshot inventory 判斷目前支援的 elite stream count（1～3）。
  - 只重建動態 owner；不執行 gameplay draw、不推進 tick、不自動補未知 stream。
  - malformed／unsupported stream ID 不會被吞掉，仍留給 strict registry validation 拒絕。
- `GameSessionSnapshotRestoreService.restore(...)`
  - detached model 建立後、actors/world restore 前，先呼叫 topology preparation。
  - 後續仍呼叫原本的 strict `restoreAllRngStates`。
- `EliteBotCoordinator.fallbackStrategyForSnapshot()`
  - 讓 restore continuation 使用動態 elite owner 所持有的 fallback strategy，而不是錯誤地使用同 index 的 local strategy。

這是 **MINIMAL_PERSISTENCE_REPAIR**：沒有變更 RNG algorithm、stream naming、snapshot format、strict validation、drawCount、Gaussian cache 或 RNG ownership。

### 3.4 Dynamic Lifecycle / Capture / Restore Evidence

已驗證：

- elite count 2：執行 40 ticks → capture → codec encode/decode → fresh detached restore → publish activation → 續跑 20 ticks。
- elite count 1 與 3：fresh restore、repeated capture、codec round-trip、publish 後續跑。
- repeated capture semantic fingerprint 保持一致。
- restore 後 elite count 與 snapshot topology 一致。
- world、market analyzer、candle、accounts、RNG、events、goal/belief/risk、pending observations 逐 tick 一致。
- future process UUID 不作為 continuation equality；使用既有 `continuationFingerprint` 比較語意續跑結果。

Final test：

```text
GameSessionSnapshotRestoreTest.dynamicEliteStreamsRestoreThroughCodecAndContinueDeterministically
GameSessionSnapshotRestoreTest.dynamicEliteTopologyRestoresAtFreshAndRepeatedCaptureBoundaries
```

## 4. Defect B — Stable Working-Order Selection and Batch Cancel

### 4.1 Root Cause

正式交易畫面的 orders table refresh 會重建 rows；原本的 Swing selection 是 row-position state。當 refresh 改變排序、部分成交或移除 terminal order 時，row index 不再代表同一個 authoritative order。

### 4.2 Stable Selection Contract

新增 UI-only `WorkingOrderSelectionModel`：

- selection 以 immutable projection 的 stable `orderId` 保存，不使用 JTable row index。
- refresh 以目前 snapshot replace projection。
- `NEW`、`OPEN`、`PARTIALLY_FILLED` 且 `remainingVolume > 0` 才是 cancellable。
- 部分成交但仍有剩餘量的 ID 會保留。
- FILLED／CANCELLED／REJECTED、remaining=0 或已從 projection 消失的 ID 會移除。
- 「全選可取消」只選取當前 snapshot；之後新增的 future order 不會被隱式選取。
- table reorder 後透過 model row ↔ view row conversion 還原視覺選取。
- generation rebind 呼叫 `details.clear()`，清除不相容的舊選取。

order ID 仍只存在 table model 的 internal column，正式玩家畫面不把它當主要欄位呈現。

### 4.3 Batch Cancel Semantics

`TradingDesktopPanel` 在 UI/application layer 將選取 ID snapshot 成 immutable list，逐筆呼叫既有 `FormalTradingCommandGateway.cancel(...)`：

- 非 atomic batch；一筆的 race 不會改變其他 ID 的 identity。
- `CANCELLED` 累計成功數。
- gateway 回傳 rejected 時累計「已成交或不可取消」；現有 gateway contract 只有 Boolean，不臆測更細的 filled reason。
- `STALE_SESSION` 停止使用舊 generation 繼續送出，未嘗試項目歸入過期數。
- failed／unexpected result 累計失敗數。
- UI 顯示逐筆處理、非原子及部分結果，不顯示 stack trace 或 enum implementation detail。

`FormalTradingCommandGateway` 仍是唯一正式 UI mutation boundary；`StockMarketModel.cancelPersonalOrder` 仍透過 model lock 與 `OrderBook.cancelOrder` 執行 ownership／accounting release。

### 4.4 Selection / Race Evidence

已通過：

- stable ID 跨 refresh／reorder 保留。
- selected order 部分成交仍保留。
- terminal／消失 order 會移除。
- select-all 只涵蓋當前可取消 snapshot，future order 不會被選取。
- Swing EDT refresh 後，A 從 row 0 移至 row 1 仍取消 A，不會取消同位置的 B。
- gateway 取消已終端委託時回傳 rejected 並提供玩家可理解的「找不到可取消的委託」。
- batch callback 使用 immutable ID list；每個 ID 仍重用單筆 cancel command。

## 5. Final Runtime Flow

### Save / Load

```text
live tick boundary
→ capture complete RNG registry
→ disk codec / repository
→ fresh detached StockMarketModel
→ prepare dynamic RNG owner topology
→ restore world / account / order book / journal / actor continuation
→ strict full RNG restore
→ detached validation
→ atomic publish
→ post-publish rebind
→ continue
```

### Working-Order Cancel

```text
FormalTradingQueryFacade snapshot
→ WorkingOrderSelectionModel keyed by orderId
→ refresh/reorder preserves compatible IDs
→ UI captures current selected IDs
→ FormalTradingCommandGateway.cancel(generation, orderId) per ID
→ StockMarketModel ownership check
→ OrderBook cancellation and accounting release
→ refresh projection and partial-result feedback
```

## 6. Boundary and Invariant Audit

- `OrderBook` 仍是唯一 matching authority。
- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- price 仍只由實際 fill 改變。
- RNG 仍由 project-owned `StatefulRandom`／registry 擁有；沒有新增 random source、UUID random、current-time seed 或 draw。
- `GameSessionRuntime` 仍是 live session root；UI 不直接替換 model。
- `FormalTradingQueryFacade` 仍是 UI read boundary。
- `FormalTradingCommandGateway` 仍是 UI mutation boundary。
- UI selection model 不持有 domain object、OrderBook、Account 或 private cognition truth。
- `BeliefView`、Goal、GoalThesis、RiskAssessment、future OrderIntent 與其他 private cognition 沒有進入正式 player projection。
- stale generation guard 與 post-publish rebind 沒有被移除。
- batch cancel 不建立第二個 matcher、第二個 accounting truth 或 UI second truth。

Static audit observed only formal facade／composition-root references to domain types; `TradingDesktopPanel`／`TradingDetailPanel` 沒有直接 mutation of OrderBook 或 Account。

## 7. Test and Build Evidence

### Targeted

```text
mvn -q "-Dtest=FormalTradingCommandGatewayTest,TradingDetailPanelTest,TradingDetailPanelSelectionTest,WorkingOrderSelectionModelTest,GameSessionSnapshotRestoreTest" test
13 tests / 0 failures / 0 errors
```

### Full regression

```text
mvn -q test
601 tests / 0 failures / 0 errors / 2 skipped
```

涵蓋既有 actor、strategy、OrderBook、accounting、persistence、formal UI、save/load、runtime continuation、theme／chart／table 與新增 selection／restore tests。

### Additional checks

```text
mvn -q -DskipTests compile
git diff --check
```

兩者均 PASS。此前曾因 `target/classes` 存在 stale partial bytecode 而出現 Maven `Nothing to compile` 與 `Uncompilable code` 不一致；已在不觸碰 source dirty changes 的前提下執行 `mvn -q clean compile` 重建 generated target，之後 targeted 與 full regression 均通過。

本次依使用者先前指定的 Computer Use 方向嘗試取得 native desktop target；Computer Use session 回報 `apps=[]`，沒有可操作的 Windows native application，因此沒有偽造 native screenshot／click-through 證據。此項仍標記為 `MANUAL_NATIVE_SMOKE_REQUIRED`。

## 8. Functional Smoke Matrix

| Area | Result | Evidence |
|---|---|---|
| Market Buy / Sell | PASS | `FormalTradingCommandGatewayTest` existing route regression |
| Limit Buy / Sell | PASS | gateway route and accounting／OrderBook assertions |
| Working order projection | PASS | `FormalTradingViewSnapshot`／detail panel tests |
| Partial fill selection retention | PASS | selection model test |
| Full fill / terminal removal | PASS | selection model and repeated refresh tests |
| Single cancel | PASS | gateway command test |
| Batch cancel ID dispatch | PASS | UI batch callback and per-ID gateway route |
| Batch partial result semantics | PASS | command result categorization and stale stop logic; no atomicity claim |
| Holdings / frozen cash / shares | PASS | existing formal gateway/accounting regression |
| Trades | PASS | existing formal projection tests and full regression |
| Save / continue / Load / Rebind | PASS | gateway, runtime publish, persistence and UI rebind tests |
| Native desktop click-through smoke | REVIEW | this phase used headless automated evidence; no new native screenshot evidence was produced |

## 9. P0 / P1 / P2

- P0：`0`
- P1：`0`
- P2：`1` verification gap — native desktop click-through／screenshot smoke was not separately executed in this defect-fix pass. It does not block the two code-level repairs, but remains a manual acceptance item for the already existing desktop UI productization scope.

## 10. Persistence / Foundation Decision

```text
FOUNDATION_REOPEN_NONE
PERSISTENCE_REPAIR_ACCEPTED
MINIMAL_PERSISTENCE_REPAIR
```

No schema migration is required. The repair reconstructs the owner topology required by the existing exact stream set before invoking the unchanged strict restore validator.

## 11. Remaining Risks

1. Dynamic RNG topology recognition is intentionally bounded to the currently supported `rng.actor.elite_bot.1..3` family. A future dynamic stream family needs an explicit restore topology adapter rather than silently accepting arbitrary IDs.
2. The current cancel gateway returns Boolean for a non-cancellable ID, so the UI correctly reports the bounded combined category「已成交或不可取消」rather than claiming a filled/not-cancellable distinction that the command contract does not provide.
3. The full automated suite is headless. Native desktop visual／mouse／keyboard smoke remains a separate manual acceptance concern.
4. Existing dirty worktree contains earlier project phases; no reset／clean／restore of unrelated source was performed.

## 12. Final Status

```text
PRODUCTION-SMOKE-FIX-1 = PASS
RNG_RESTORE = PASS
BATCH_CANCEL = PASS
FOUNDATION_REOPEN = FOUNDATION_REOPEN_NONE
PERSISTENCE = PERSISTENCE_REPAIR_ACCEPTED
```

下一步僅限人工確認 native desktop smoke；本次不自動開始 Phase 3B、depth／chart redesign、legacy cleanup 或其他玩法 phase。
