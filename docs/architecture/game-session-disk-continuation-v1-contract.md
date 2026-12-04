# GameSession Disk Continuation V1 Contract

狀態：`PHASE_2F.2D_IMPLEMENTED`

本文件定義從 runtime A 寫入 durable save、拋棄 A、以 fresh runtime B 載入並延續的
正式 proof boundary。它是 same-JVM fresh-runtime proof，不把測試宣稱成完整 OS process
crash／power-loss recovery。

## 1. End-to-end flow

```text
runtime.captureSnapshot()                 [live lifecycle boundary]
  → release gameplay/lifecycle lock
  → GameSessionSaveCodec.encode
  → GameSaveRepository.save

fresh runtime B records expectedGeneration
  → repository.load
  → codec.decode + digest/schema validation
  → GameSessionSnapshotRestoreService.restore [detached]
  → RestoredWorldValidator
  → runtime.publish(detached, expectedGeneration)
  → continue from snapshot tick + 1
```

`GameSessionPersistenceService.save()` 的成功表示 final target 已 replace；
`loadAndPublish()` 的成功表示 B 已完成 atomic publish。load 期間若 root generation
已變動，publish 以 `STALE_SESSION_GENERATION` 拒絕，不能覆蓋較新的 live state。

## 2. Lock 與 transaction boundary

- capture 在既有 runtime/model quiescent lifecycle boundary 內完成；
- encode、file write、file read、decode 與 detached restore 不持有 live gameplay lock；
- 只有最後 `runtime.publish` 進入 root lifecycle lock；
- decode／restore／publish 任一 pre-commit failure 都不清空或部分修改 current A；
- detached token 在 publish failure 會 dispose，成功 publish 後由 B 接管；
- save file 是 immutable input，publish 失敗不能改寫 save。

這個 service 不重播 prefix、不重算 seed、不呼叫普通下單／凍結／結算 API，也不讓
codec 或 repository 直接接觸 live domain。

## 3. Continuation authorities

disk proof 必須以 exact continuation fingerprint 檢查：

- logical tick、price、market inventory；
- `UserAccount`／`AccountLedger` available/frozen resources 與 audit；
- working orders、reservation、sequence high-water 與 FIFO；
- deterministic RNG stream state 與 draw continuity；
- journal、analyzer、candle、event cursor/definition；
- actor runtime、bot strategy、technical indicators；
- active/paused Goal、Goal evidence、Belief state、Risk state 與 T+1 queue；
- first post-publish tick exactly once。

Wrong Belief 仍可保留為 wrong Goal 的正式 continuation；load 不得用 hindsight truth
correction。OrderBook 仍是唯一 matcher，AccountLedger/UserAccount 仍是唯一 writable
accounting truth，price 仍只能由實際 fill 改變。

## 4. Formal proof matrix

V1 required disk matrix：

```text
42       × 500  → 1500
1001     × 500  → 1500
20260911 × 500  → 1500
987654   × 500  → 1500
987654   × 2500 → 5000
987654   × 5000 → 10000
```

每一項都由 A capture/write、關閉 A、建立 fresh placeholder root B、讀取磁碟、detached
restore、atomic publish 後繼續；不能把 A 的原始 snapshot 物件傳給 B。另以 fake clock
跨 24 小時驗證 relative logical state 不被 downtime wall-clock 改變。

## 5. Rollback 與不在本 phase 的內容

V1 rollback 是 actor/runtime owner 層的下一個 orchestration decision；本 phase 已驗證
generation stale rejection、corrupt load transactional no-publish，以及既有 atomic
publish 的 A/B ownership boundary。若 load 失敗，current state 留在 A，不做 silent
goal deletion 或 partial restore。

本 phase 不啟動 Save/Load UI、Career、autosave、cloud/database、encryption/compression、
schema V2、multi-user/multi-stock、Memory、Relationship、Attention 或其他後續 phase。
