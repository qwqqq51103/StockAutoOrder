# PRODUCTION-SMOKE-FIX-3 Implementation Report

## 1. Executive Decision

**PRODUCTION-SMOKE-FIX-3 = PASS**（以 automated production-like persistence
reproduction 為準）

```text
CAPTURE_RESTORE_RECAPTURE = PASS
DETERMINISTIC_CONTINUATION = PASS
FOUNDATION_REOPEN_NONE
PERSISTENCE_REPAIR_ACCEPTED
```

本次處理的是正式 Native Smoke 發現的 P1 persistence correctness blocker：
Save／Load routing 已能抵達真正的 Load route，但 detached restore 在有成交紀錄、
使用 live `Clock.systemUTC()` 時，因 restore/recapture 期間的 relative age 漂移而
錯誤拒絕 snapshot。

本次沒有關閉或放寬 fingerprint validation，沒有改變 OrderBook、AccountLedger、
price fill-only、RNG、order sequence、Goal、Belief、Risk 或 UI command semantics。

## 2. Native Failure

Production native smoke 的前置狀態：

```text
BATCH_CANCEL_NATIVE = PASS
SAVE_ROUTE = PASS
LOAD_ROUTE = reaches real detached restore
LOAD_STATE_EQUIVALENCE = FAIL
PRODUCTION_FUNCTIONAL_SMOKE = BLOCKED
P1 = 1
```

錯誤為：

```text
capture/restore/recapture fingerprint mismatch;
source=<sha256>, restored=<sha256>
```

這不是 Save／Load menu wiring defect，也不是 repository decode failure；失敗發生在
detached world 的 cross-domain validation。

## 3. Automated Reproduction

新增 `ProductionSmokeFix3PersistenceTest`，以 production-like 的 live
`Clock.systemUTC()` 建立：

- seed `987654`；
- 500 simulation ticks；
- 約 500 筆 transaction journal records；
- fresh detached restore；
- capture → restore → recapture validation。

修復前此 fixture 穩定得到 `CROSS_DOMAIN_MISMATCH`。同一 fixture 在 fixed clock 下的
既有測試原本已通過，因此也證明 native failure 的觸發條件是 restore/recapture 期間
實際經過的 wall-clock，而不是單純 snapshot schema 缺欄位。

另外新增並通過：

- live-clock journal restore；
- deterministic advancing-clock journal restore，覆蓋 restore／recapture 期間
  `millis()` 持續前進的情境；
- live-clock codec encode/decode/restore；
- live-clock dynamic elite topology 2-stream restore；
- bounded structural diff category/path assertion。

## 4. Source Fingerprint（修復前）

一次修復前 live-clock reproduction 的證據：

```text
source    = 86aedb226b7e85f6f200ae5cd92ce76d627209e513dc8c9423fdac8c140e926e
recaptured= 66a36a07e0a22dc8f251515d53d478fae3de5168da555c3c9d472a2944583866
```

每次 live-clock run 的 hash 會因當次 wall-clock 與成交數量不同而變化；上列 hash
是本次實際修復前 reproduction 的保存證據，不是 hard-coded golden value。

## 5. Recaptured Fingerprint（修復後）

修復後 validator 在 frozen validation clock 內完成 source/recapture semantic
fingerprint exact comparison，`DetachedRestoredGameSession.restoredFingerprint()`
與 source fingerprint 相等；live-clock、codec 與 dynamic-elite targeted tests 均
通過。

測試沒有把 source hash 覆蓋回 recaptured hash；recaptured snapshot 仍由 detached
model 真實 capture 產生。

## 6. Structural Diff

新增：

```text
StockMainAction.persistence.diagnostic.SnapshotStructuralDiff
```

它是 bounded、side-effect-free、record/list/map/array-aware 的 diagnostic utility，
輸出：

```text
category
path
source value
recaptured value
```

並支援：

```text
MISSING
EXTRA
DIFFERENT_VALUE
DIFFERENT_ORDER
TYPE_MISMATCH
ACCESS_FAILURE
```

`RestoredWorldValidator` 只有在明確設定：

```text
stock.persistence.restore.structuralDiff=true
```

時才把最多 20 個差異附加到錯誤 diagnostics；預設 production path 維持 bounded
原始錯誤訊息。這個 switch 不會改變 acceptance、fingerprint 或 fail-closed 行為。

修復前 first differences 的代表輸出：

```text
DIFFERENT_VALUE path=$.metadata.capturedAtEpochMillis
DIFFERENT_VALUE path=$.transactionJournal.records[0].timestamp
DIFFERENT_VALUE path=$.transactionJournal.records[0].ageMillisAtCapture
    source=2469, recaptured=2480
```

metadata 與 absolute transaction timestamp 沒有進 semantic fingerprint；真正造成
canonical hash 改變的第一個欄位是 transaction relative age。

## 7. First Differing Domain / Field

```text
First differing domain = transactionJournal
First differing canonical field = records[0].ageMillisAtCapture
Category = DIFFERENT_VALUE
```

後續同一 records 的 timestamp／age 都以相同方向漂移。沒有觀察到：

- missing／extra OrderBook working order；
- account cash／shares／audit mismatch；
- order sequence／FIFO mismatch；
- RNG stream、draw count、Gaussian cache mismatch；
- event definition／active frame mismatch；
- Goal／Belief／Risk／pending T+1 omission；
- stable actor/account identity mismatch。

## 8. Root Cause

`Transaction.restoreDetached(...)` 依 snapshot 的 `ageMillisAtCapture` 與 restore clock
re-anchor absolute timestamp。其他 actor adapters 也依同一 clock re-anchor relative
order age／market behavior age。

原本 restore path 直接把 caller 的 live clock 注入 detached model：

```text
live clock
→ construct / restore adapters
→ restore 完成後經過數毫秒
→ recapture 重新取 now
→ relative age 增加
→ semantic fingerprint mismatch
```

因此是 restore bootstrap／validation window 自己造成的 state representation drift，
不是成交、帳務、撮合或 RNG state 未還原。

## 9. Why Previous Tests Missed It

既有 Phase 2F persistence tests 主要使用 `Clock.fixed(...)`，其中：

- restore 時每次 `clock.millis()` 相同；
- transaction re-anchor 與 recapture 的 relative age 相同；
- active event、24 小時 downtime、dynamic elite 與 long continuation 因此通過。

Native production 使用 `Clock.systemUTC()`，且 journal 有實際成交資料；restore 本身
需要時間，這個 fixture 才暴露 validation clock drift。

## 10. Interaction With Elite RNG Repair

上一個 FIX-1 的 `prepareDetachedRngTopology(...)` 保持不變。audit 結果：

- 只依 snapshot stream inventory 判定 dynamic elite owner topology；
- 不呼叫 gameplay tick、matching、settlement 或 event advancement；
- 不新增 Random、UUID random、Math.random 或其他 RNG source；
- strict `DeterministicRandomRegistry.restoreAllRngStates(...)` 仍做完整 stream set、
  algorithm、state、Gaussian cache 與 draw-count validation；
- dynamic elite 1、2、3 topology 的既有 tests 仍通過；
- 本次 structural diff first canonical difference 不在 RNG。
## 11. Repair Classification

```text
TYPE B — Restore bootstrap / validation side effect
MINIMAL_PERSISTENCE_REPAIR
```

不是：

```text
TYPE A — restore omission
TYPE C — unordered collection canonicalization
TYPE D — snapshot schema defect
TYPE E — frozen foundation ownership/semantic defect
```

不需要 `PERSISTENCE_SCHEMA_REVIEW_REQUIRED`，也不需要
`FOUNDATION_REOPEN_REQUIRED`。

## 12. Repair Details

新增 `RestoreValidationClock`（restore service private adapter）：

1. restore 開始時從 caller clock 取一次 validation anchor；
2. detached `StockMarketModel`、`DetachedActors`、working order／journal restore、
   actor continuation 與 `RestoredWorldValidator` recapture 共用同一 frozen clock；
3. validation 成功後，在回傳 `DetachedRestoredGameSession` 前釋放 wrapper；
4. 回傳後 detached model 仍使用 caller 的 live clock，未把遊戲永久凍結。

這不是重新計算或抹除 relative age；它只避免 restore proof 的執行時間被錯誤算成
snapshot state 差異。fingerprint 欄位、strict mismatch exception 與 validator
fail-closed 行為均保留。

## 13. Final Runtime Flow

```text
decode snapshot
→ pre-validation
→ sample restore validation clock
→ construct detached StockMarketModel with wrapper clock
→ prepare dynamic RNG topology
→ restore event/world/analyzer/candle
→ restore accounts and working orders/FIFO
→ restore journal and relative age
→ restore exact RNG registry state
→ restore actor / Goal / Belief / Risk / pending T+1 state
→ capture recaptured snapshot under same frozen clock
→ validate snapshot + actor/account graph
→ exact semantic fingerprint comparison
→ release validation clock
→ return detached session
→ atomic publish by existing GameSessionRuntime
```

Restore 沒有 tick、matching、settlement、event advance、Goal decision、Belief update、
Risk re-evaluation、sequence allocation 或 UI publish。

## 14. Capture / Restore / Recapture Equality

修復後 acceptance：

```text
source semanticFingerprint
== frozen validation recaptured semanticFingerprint
== DetachedRestoredGameSession.restoredFingerprint
```

外部在 detached session 回傳後立即再次 capture 時，live relative age 可以自然增加；
這是 clock transformation，不是 restore loss。後續 live continuation 使用既有
gameplay continuation proof 與 deterministic fixed-clock matrix，不把正常 wall-clock
流逝誤判為 persistence mismatch。

## 15. Deterministic Continuation

既有 Phase 2F continuation proof 與本次 targeted regression 均維持：

- fixed-clock fresh restore 後 continuation fingerprint exact；
- seed `42`、`1001`、`20260911`、`987654` matrix 保持通過；
- `987654` 的 5000 → 10000 continuation 保持通過；
- dynamic elite topology 1／2／3 保持通過；
- 24 小時 downtime 的 logical tick／event／queue／cooldown 語意保持不變。

## 16. Persistence Boundary Audit

| Domain | Audit result |
|---|---|
| Session / tick | restore-only direct state；無 tick advance |
| World / price | `Stock.restoreState`；沒有直接造價，價格仍只由 fill 改變 |
| Analyzer / candle | direct state restore；無新增 candle truth |
| OrderBook / FIFO | `restoreWorkingOrders` + persisted sequence/high-water；未 submit/match |
| Account / ledger | `UserAccount.restoreState`；未 freeze/unfreeze/settle |
| Transaction journal | detached reconstruction；relative age 用 frozen validation clock re-anchor |
| RNG | topology preparation + strict full state restore；無額外 draw |
| Events | definitions/frame/history direct restore；無 event advance |
| Identities | fresh actor/account graph + stable IDs；無第二個 owner |
| Actor continuation | direct bounded state restore；不重新執行 AI |
| Goal / Belief / Risk | direct continuation adapters；不重新決策、不由 Belief 直達 Order |
| Pending observations | 保留 T+1 source/delivery tick；不在 restore 消費 |

## 17. Foundation Boundary Audit

```text
OrderBook = sole matching authority              PASS
UserAccount / AccountLedger = accounting truth  PASS
Price fill-only semantics                       PASS
RNG ownership / deterministic state              PASS
Order sequence / FIFO                            PASS
GameSessionRuntime = live session root          PASS
Production default = BELIEF_OFF                 UNCHANGED
Goal / Belief / Risk ownership                   UNCHANGED
```

本次只調整 persistence restore validation clock seam，沒有重新開啟 Core Foundation V1。

## 18. Tests

新增：

```text
ProductionSmokeFix3PersistenceTest
```

涵蓋：

- live-clock 500-tick journal restore；
- deterministic advancing-clock 500-tick journal restore；
- live-clock codec encode/decode/restore；
- live-clock dynamic elite 2-stream topology；
- structural diff path/category。

既有相關回歸：

```text
GameSessionSnapshotRestoreTest
GameSessionSnapshotRestoreCoverageTest
GameSessionPersistenceServiceTest
GameSessionRuntimeContinuationTest
```

仍涵蓋 fresh、ticks、working orders、partial-fill restore、events、Goal／Belief／Risk、
dynamic RNG、codec、disk downtime、atomic publish 與 continuation。
## 19. Regression

最終 command 結果：

```text
mvn -q test
Result: Tests run: 608, Failures: 0, Errors: 0, Skipped: 2

mvn -q -DskipTests compile
Result: PASS (exit code 0)

git diff --check
Result: PASS (exit code 0; 僅有既有／工作樹檔案的 LF/CRLF line-ending warnings，沒有 whitespace error)
```

full regression、compile 與 diff check 均通過；沒有以 targeted tests 取代 full
regression。

## 20. P0 / P1 / P2

- **P0：0** — 沒有 domain corruption、第二個 matcher／accounting truth、price
  mutation 或 partial publish。
- **P1：0（修復後）** — FIX-3 capture/restore/recapture blocker 已由 live-clock
  automated reproduction 與 full regression 覆蓋。
- **P2：0（本 FIX-3 scope）** — native UI click-through 不是本 persistence fix 的
  acceptance；既有 native smoke 仍可另行執行，但不會偽造證據。

## 21. Rollback

若需要回滾，可只回退 `RestoreValidationClock` 與 FIX-3 diagnostic wiring；不需回退
OrderBook、AccountLedger、RNG topology、codec、repository 或 Save/Load UI routing。
回滾會重新暴露 live-clock native mismatch，因此應只在下一個等價 persistence repair
已就緒時使用。

## 22. Remaining Risks / Out of Scope

- 本次沒有重新執行 native desktop click-through；native environment 若再次報錯，需
  分別區分 UI command routing 與 persistence restore error，不可用 UI workaround 掩蓋。
- structural diff 是 bounded diagnostics，不是正式 UI data source；不得把 snapshot
  private fields 顯示給玩家。
- 未開始 Phase 3B、UI redesign、Memory、Relationship、Attention、Career 或其他新
  功能。

## 23. Final Status

```text
PRODUCTION_SMOKE_FIX_3 = PASS
CAPTURE_RESTORE_RECAPTURE = PASS
DETERMINISTIC_CONTINUATION = PASS
FOUNDATION_REOPEN = NONE
PERSISTENCE_REPAIR = ACCEPTED
```

完成後停止，不自動開始 Phase 3B。
