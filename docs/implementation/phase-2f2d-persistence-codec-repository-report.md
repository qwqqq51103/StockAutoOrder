# Phase 2F.2D — Versioned Persistence Codec、Repository 與 Process-Restart Proof

## 1. Executive Result

本階段已完成 durable persistence V1 的實作與驗證。結論為：

```text
Phase                  = 2F.2D
Decision               = PASS_DURABLE_PERSISTENCE
Codec                  = PERSISTENCE_CODEC_V1_COMPLETE
Repository             = SAVE_REPOSITORY_V1_COMPLETE
Disk continuation      = DISK_CONTINUATION_V1_COMPLETE
CORE_FOUNDATION_V1     = FROZEN
P0 / P1 / blocking P2  = 0 / 0 / 0
Production default     = BELIEF_OFF
Phase 2F.2E            = NOT STARTED
```

save 由 runtime A 寫入 durable file，A 關閉後以沒有使用 A live object graph 的 fresh runtime B 從檔案讀取、decode、detached restore、atomic publish，並在六組正式 continuation matrix 中與 uninterrupted control 維持逐 tick fingerprint 相同。

## 2. Baseline 與 Scope

本階段沿用 Phase 2F.0-R、2F.1、2F.2A、2F.2B、2F.2C 的 snapshot、detached restore、atomic publish 與 deterministic continuation contract。既有 baseline 為 557 tests、0 failures、0 errors、2 skipped；本次新增 13 個 persistence tests，最終完整 Maven suite 為 570 tests、0 failures、0 errors、2 skipped。

本階段只處理：

- `GameSessionSnapshot` 的 versioned UTF-8 JSON codec。
- envelope、schema、metadata 與 payload SHA-256 integrity。
- byte-oriented save repository 與 Windows 上的 atomic replacement / force evidence。
- typed failure、size bound、SaveId path safety、same-slot concurrency。
- disk save → fresh runtime load → detached restore → atomic publish → exact continuation proof。

沒有開始 Save/Load UI、slot UI、autosave、Career、Memory、Relationship、Attention、cloud/database/network、encryption/compression、schema V2 或其他 actor migration。

## 3. 實際新增 Production Classes

本階段新增 10 個 production Java 檔案：

1. `SaveId`
2. `SaveRepositoryException`
3. `AtomicReplacementMode`
4. `DirectorySyncMode`
5. `SaveWriteResult`
6. `GameSaveRepository`
7. `FileGameSaveRepository`
8. `SaveCodecException`
9. `GameSessionSaveCodec`
10. `GameSessionPersistenceService`

既有 Phase 2F.2C 的 `GameSessionRuntime`、`DetachedRestoredGameSession`、snapshot capture/restore 與 `publish(expectedGeneration)` 被重用，沒有另建第二個 session root、matching engine 或 accounting truth。

## 4. 最終 Runtime Flow

### Save

```text
GameSessionRuntime.captureSnapshot()
    → quiescent POST_SETTLEMENT snapshot
    → release gameplay/lifecycle lock
    → GameSessionSaveCodec.encode(snapshot, SaveId, savedAt)
    → FileGameSaveRepository.save(SaveId, bytes)
    → same-directory temp
    → complete write + FileChannel.force(true)
    → atomic replace
    → best-effort directory force evidence
```

capture 是 gameplay lifecycle boundary；encode 與 disk write 不在 live gameplay lock 內執行。save success 只在 final target 已完成 replace 後回傳。

### Load / Publish

```text
runtime.currentGeneration()
    → repository.load(saveId)
    → codec.decode(bytes)
    → DTO validation
    → GameSessionSnapshotRestoreService.restore(snapshot, clock)
    → detached validation
    → runtime.publish(detached, expectedGeneration)
    → one reference swap + generation increment
    → retire / close old runtime A
```

repository read、JSON parse、decode 與 detached restore 都在 live gameplay lock 外執行；只有最後的 publish commit 使用 runtime lifecycle lock。任何 decode、restore 或 stale-generation failure 都不會改變目前 live root。

## 5. Persistence Codec V1

| 欄位 | V1 決定 |
|---|---|
| Format | UTF-8 JSON |
| Format magic | `STOCK_GAME_SAVE` |
| Envelope version | `1` |
| Snapshot schema | `1` |
| Build version | `UNKNOWN`（目前 runtime 沒有正式 build version） |
| Unknown fields | `IGNORE_UNKNOWN` |
| Integrity | SHA-256，僅計算 canonical payload bytes |
| Save size bound | `64 MiB` / `67,108,864` bytes |
| Save id | `[A-Za-z0-9][A-Za-z0-9._-]*`，最長 64，拒絕 `..` 與 path separator |
| JSON non-finite number | 以字串輸出，例如技術指標的 `NaN` sentinel |
| Java native serialization | 未使用 |

使用既有 dependency：`com.fasterxml.jackson.core:jackson-databind:2.17.2`；沒有新增 Maven dependency。

codec 先檢查 envelope required fields、magic、版本、logical tick、payloadBytes、integrity algorithm/digest，再 canonicalize payload 並 decode immutable snapshot。缺少 required field、invalid UTF-8/JSON、unknown enum、wrong magic、unsupported version、digest mismatch、size overflow 與 snapshot validation failure 均以 `SaveCodecException` typed code fail-closed。

未知 future fields 依 V1 policy 忽略；未知 enum 則拒絕。`logicalTick` 必須與 snapshot session tick 相同；`savedAt` 只作 persistence metadata，不取代 logical tick。

## 6. Repository V1 與 Durability

`GameSaveRepository` 是純 byte-oriented boundary，沒有 `OrderBook`、`UserAccount`、Actor、Goal、Belief 或 Risk domain reference。`FileGameSaveRepository` 的寫入流程如下：

1. 驗證 bounded `SaveId` 與 max bytes。
2. 以同一 save directory 建立 temporary file。
3. 完整寫入並 `FileChannel.force(true)`。
4. 優先 `ATOMIC_MOVE + REPLACE_EXISTING`；平台不支援時退到 `REPLACE_EXISTING`，並回報實際 mode。
5. 嘗試 force containing directory；Windows 平台回報 `PLATFORM_LIMITED` 時不虛報完整 directory fsync。
6. 只有 replace 成功後才回傳 `SaveWriteResult`；失敗時清理本次 temp，既有 target 保持不變。

V1 對每個 repository instance 的每個 SaveId 使用 fair `ReentrantLock`，因此同一 JVM 的 save/save、save/load 不會讀到半份內容。V1 不宣稱跨 process advisory lock；不同 process 同時寫同一 slot 仍是後續 persistence hardening 的範圍。

本機 Windows 證據：

```text
seed=42, tick=500:
  payloadBytes=2,611,578
  envelopeBytes=2,611,938
  replacement=ATOMIC_MOVE
  directorySync=PLATFORM_LIMITED

seed=987654, tick=5000:
  payloadBytes=9,945,396
  envelopeBytes=9,945,757
  replacement=ATOMIC_MOVE
  directorySync=PLATFORM_LIMITED
```

## 7. Fresh Runtime / Disk Continuation Proof

測試 `GameSessionPersistenceServiceTest.freshRuntimeDiskMatrixMatchesUninterruptedContinuation` 對每個案例建立 control 與 source A；A capture/save 後關閉，再建立 placeholder B，B 僅透過 repository file load、decode、detached restore 與 publish 取得 state。A 的 live object graph 沒有傳入 B restore，original snapshot side-channel 為 0。

正式 matrix：

| Seed | Save tick | Continue to | 結果 |
|---:|---:|---:|---|
| 42 | 500 | 1500 | EXACT |
| 1001 | 500 | 1500 | EXACT |
| 20260911 | 500 | 1500 | EXACT |
| 987654 | 500 | 1500 | EXACT |
| 987654 | 2500 | 5000 | EXACT |
| 987654 | 5000 | 10000 | EXACT |

另外以 fake clock 驗證 save 後跨 24 小時 downtime，logical continuation 仍 EXACT；calendar time 不會改寫 simulation tick 或 deterministic authorities。

`loadRejectsStaleGenerationWithoutPublishingDetachedState` 驗證 read/restore 期間 live runtime generation 改變時，load 以 `STALE_SESSION_GENERATION` 拒絕，detached state 不會 publish，現有 runtime fingerprint 保持不變。corrupt save load 也驗證 transactional no-mutation。

## 8. Invariant Audit

| Invariant | 結果 |
|---|---|
| `OrderBook` 唯一 matching engine | PASS；codec/repository 不建立 matcher |
| `UserAccount` / `AccountLedger` 唯一 writable accounting truth | PASS；restore 重用既有 detached adapter |
| price 只能由實際 fill 改變 | PASS；disk path 沒有價格 mutation |
| actor stable identity / no second Trader、Account、Portfolio | PASS |
| Goal progress settled holdings only | PASS；未修改既有 Goal lifecycle |
| no new gameplay RNG | PASS；新增 persistence classes audit = 0 |
| RNG / order sequence / FIFO | EXACT；六組 matrix fingerprint 通過 |
| transaction journal / analyzer / candle / event / actor runtime | EXACT；包含 continuation fingerprint |
| active / paused Goal | EXACT；由既有 snapshot restore contract 處理 |
| Belief / Risk boundary | UNCHANGED；codec 不讀取 live cognition，restore 使用既有 state adapters |
| T+1 / Bot strategy / technical indicators | EXACT；NaN quote policy 保留 technical state |
| private state → formal UI | PASS；本階段沒有 UI wiring |

Persistence package 靜態 audit 結果：

```text
codec direct StockMarketModel references = 0
repository domain references            = 0
codec gameplay mutation sites           = 0
repository gameplay mutation sites      = 0
new gameplay RNG sources                = 0
native Java serialization               = 0
```

## 9. Tests 與 Evidence

本階段新增測試檔案 4 個：

1. `GameSessionSaveCodecTest`：roundtrip/determinism、NaN quoting、unknown field、missing required、corrupt/truncated、wrong magic、unknown enum、version/size。
2. `FileGameSaveRepositoryTest`：first save/overwrite、temp cleanup、failed replacement preserves old save、same-slot concurrent save/load race、typed bounds/path failure。
3. `GameSessionPersistenceServiceTest`：transactional load failure、六組 fresh-runtime disk matrix、24h downtime、stale generation。
4. `GameSessionPersistenceSizeEvidenceTest`：代表性 payload/envelope bytes 與實際 atomic/directory sync mode。

驗證結果：

```text
targeted codec tests       = 4 passed
targeted repository tests  = 4 passed
targeted service tests     = 4 passed
targeted size evidence     = 1 passed
full Maven suite           = 570 tests, 0 failures, 0 errors, 2 skipped
compile                    = PASS
git diff --check           = PASS
```

## 10. Intentional Behavior Differences / Non-goals

- save/load 只增加 durable boundary；不改 market、matching、accounting、RNG、sequence、Goal、Belief、Risk 或 actor decision semantics。
- load 後 B 的 runtime generation 依既有 publish contract 增加；這是 session ownership transition，不是 gameplay tick 改寫。
- envelope 的 `savedAt` 可以因 wall clock 不同而改變，但不會影響 logical continuation。
- Windows 目前 `directorySync=PLATFORM_LIMITED` 是 honest capability report，不把 file force 誤稱為 directory fsync。
- V1 只保證同 JVM、同 repository instance 的 per-slot serialization；跨 process same-slot lock 尚未提供。
- 本階段 proof 是 fresh-runtime / process-restart semantic proof；測試不依賴 A snapshot side-channel，但沒有宣稱 crash-injection 或真正 forked OS process 的 multi-process locking proof。
- 沒有新增 Save/Load UI、autosave 或 default mode rollout。

## 11. Code Review / Risks

Implementation review 對本 phase 的新增 boundary 未發現 P0/P1。已知 bounded residual risks：

1. 多 process 同 slot 寫入未以 OS file lock 協調；V1 明確不宣稱此能力。
2. directory fsync 在本機 Windows provider 回報 platform limited；file content 仍在 replace 前 force。
3. repository root 是 application-configured directory；SaveId 本身只允許 bounded token，target path 有 lexical containment 與 target symlink rejection。
4. `gameBuildVersion` 仍為 `UNKNOWN`，後續若要跨 build migration 必須另建 version policy，不可把 V1 decoder 靜默當成 migration engine。
5. 64 MiB bound 仍允許數 MB 級 snapshot；若未來 actor/state 增長，需另做 storage budget review，不在本 phase 偷加 compression。

## 12. Git Diff Summary

本階段 phase-local diff 為：

- 10 個 production persistence codec/repository/service Java classes。
- 4 個 persistence test classes。
- 3 個 architecture contract docs。
- 1 個 implementation report（本檔）。
- `docs/architecture/gaps.md` 新增 Phase2F.2D status section；未改寫既有 Phase 狀態。

完整 worktree 同時包含使用者先前 Phase2B–2F.2C 的 dirty changes；本階段沒有 reset、clean、checkout 或回復那些既有變更。

## 13. Phase2F.2E Readiness

Phase2F.2D 的 durable codec、repository、transactional load 與 fresh-runtime continuation proof 已完成；因此可以在未來另立 Phase2F.2E persistence hardening / recovery scope。但本次到此停止，沒有自動開始 Phase2F.2E，也沒有開始 UI、autosave、cloud 或任何後續 gameplay phase。

