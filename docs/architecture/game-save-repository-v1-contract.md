# Game Save Repository V1 Contract

狀態：`PHASE_2F.2D_IMPLEMENTED`

本文件定義 versioned save bytes 與 durable file 之間的 repository boundary。它是
byte-oriented，刻意不知道任何 game domain class。

## 1. API 與 ownership

```java
interface GameSaveRepository {
    SaveWriteResult save(SaveId saveId, byte[] contents);
    byte[] load(SaveId saveId);
    List<SaveId> listSaveIds();
    void delete(SaveId saveId);
}
```

implementation 為 `FileGameSaveRepository`；`SaveId` 是 bounded token，不接受任意
caller `Path`。repository 不 import `StockMarketModel`、`OrderBook`、`UserAccount`、
Goal、Belief 或 Risk，也不解析 JSON。

`listSaveIds()` 只列出 bounded、regular、非 symbolic-link 的 slot identifier；它不讀取、
解碼或還原 snapshot。`delete()` 只刪除指定 slot，並在同一 JVM 內與該 slot 的 save/load
共用鎖。正式 inventory 的 metadata inspection 與 corrupted/unsupported 分類由
`GameSessionPersistenceService` 與 `GameSessionSaveCodec.inspect()` 負責，不下沉到
repository。

檔案目標為 injected `saveDirectory` 下的：

```text
<safeSaveId>.save.json
```

`SaveId` 限制長度 64，僅允許英數字、`.`、`_`、`-` 的 bounded token，拒絕空值、
`..`、slash、backslash、colon 與其他 path traversal 形狀。target 會再做 normalized
parent/containment check；symbolic-link save target 拒絕。

## 2. Atomic write

每次 save：

```text
same-directory temp file
  → write all bytes
  → FileChannel.force(true)
  → ATOMIC_MOVE + REPLACE_EXISTING
  → directory force best effort
```

temp 不會寫到其他 filesystem，且不使用 delete-before-write。因此 replace 前的
failure 保留舊 valid save。若 platform 拒絕 `ATOMIC_MOVE`，V1 明確退回
`REPLACE_EXISTING` 並回報 `BEST_EFFORT_ATOMIC_REPLACE`，不能宣稱同等的 power-loss
atomicity。temp cleanup 僅清理本次建立、同 directory 的 own temp path。

`SaveWriteResult` 回報：bytes、實際 replacement mode、file force 與 directory sync
mode。directory fsync 在不支援的 platform 回報 `PLATFORM_LIMITED`；V1 不宣稱
absolute power-loss durability。

## 3. Concurrency

同一 JVM 以 `SaveId` 為 key 使用 fair per-slot `ReentrantLock`，所以同 slot 的 save
與 load 不會讀到半個檔案；load 只能觀察舊完整檔或新完整檔。不同 slot 不互相阻塞。
V1 不做 multi-process lock；跨 JVM 同 slot writer coordination 明確為
`NOT_SUPPORTED_V1`，不能被包裝成已完成能力。

## 4. Size、failure 與 typed errors

default `MAX_SAVE_BYTES = 64 MiB`。save 先檢查 byte array，load 先以 `Files.size`
檢查，再讀入 memory；超過上限回傳 `SAVE_TOO_LARGE`。missing、read、write、directory、
atomic replace、path escape 與 invalid id 都以 `SaveRepositoryException` typed code
回報，不讓 parser／filesystem exception 直接成為 API contract。

repository save 成功的定義是 final target 已完成 replace；僅 temp 寫入或 force 成功
不算 save success。

## 5. Implementation boundary

主要 implementation：

- `SaveId`
- `GameSaveRepository`
- `FileGameSaveRepository`
- `SaveRepositoryException`
- `SaveWriteResult`
- `AtomicReplacementMode`
- `DirectorySyncMode`

repository 不執行 encode/decode、snapshot validation、restore、publish 或任何
gameplay lock。`GameSessionPersistenceService` 負責把 repository 與 runtime seam
接起來。

## 6. Save Manager compatibility boundary

Save Manager 透過 application/persistence facade 使用 repository inventory。slot 的
player-facing display name 是 codec envelope 的 optional metadata，不是 repository
authority，也不改變 payload digest、snapshot semantic fingerprint 或 restore route。
列出清單時只使用 envelope 與有限 payload projection metadata；真正 Load 仍必須走
`GameSessionPersistenceService.loadAndPublish()` 的 decode、detached restore、validation
與 atomic publish 路徑。

## 7. 已知 V1 限制

- 沒有 Save/Load UI、slot listing UI、autosave、cloud、資料庫、加密或壓縮；
- 沒有跨 process lock 或 crash-recovery journal；
- non-atomic fallback 與 directory fsync platform limitation 必須被保留在 diagnostics
  與 implementation report，不得隱藏。
