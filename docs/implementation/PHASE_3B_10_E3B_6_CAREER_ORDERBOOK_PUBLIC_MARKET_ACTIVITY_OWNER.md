# Phase 3B.10 E3B.6：Career OrderBook Public Market Activity Owner

## Phase 狀態

**DONE_WITH_RESIDUAL_RISK**。AC1–AC9 均通過 source／scope review；獨立 Reviewer 無 P0–P3 findings。不需新增 ADR。Career persistence 繼續 fail closed。

**後續共用編譯證據（2026-11-14）：**依 [shared compile bridge ADR](../architecture/adr-e3b-owner-capture-compile-bridge.md)，`captureUnderEngineLock` 成為受 permit／thread／book／model lifecycle／lock／stamp／one-use 檢查約束的 public bridge；constructor/issuance 邊界仍受限。production compile 通過。新增 bridge 的 replay、錯誤路徑及鎖行為未由動態測試驗證。

## Goal

為 trusted Career 建立 `PublicMarketActivityJournal` 專屬的 revision 1 immutable owner DTO，原樣保留 bounded retained events 及 `lastRecordedTick`。此 DTO 是單一 owner snapshot，不是 all-owner frame。

## In Scope

- 新增 Career 專用、revision 1、`PRESENT` 的 public market activity DTO 與 one-use capture permit。
- 在 root/model quiescent gate 通過後，於同一 OrderBook `engineLock` 下複製 journal 狀態。
- 保存 FIFO retained events，以及 `latestSequence`、`droppedEventCount`、`lastDroppedTick`、`lastRecordedTick`、`earliestCompleteTick`。
- event 保存 logical tick、sequence、kind、side、price、quantity。
- 更新 Phase、owner inventory 與 gaps。

## Out of Scope

- OrderBook active working state／account reservation（由 E3B.5 覆蓋）。
- Root-owned L1/L2 public intelligence、depth cache。
- G-06、NPC actor state、actor-local `OrderAgeTracker`。
- 新增 history writer、改 journal mutation、retention、256 容量或壓縮。
- E3B.3、E3C、Career save/load/restore/publish、UI。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：owner-specific immutable DTO、trusted identity、capture admission、鎖序與 E3C 邊界。
- [Career owner inventory](../architecture/career-continuation-owner-inventory.md)：OrderBook activity bounded retention/completeness gap。
- `PublicMarketActivityJournal` 的完整 authoritative metadata；不得使用缺少 `lastRecordedTick` 的 `PublicMarketActivityFrame`。

沿用既有 E3B ADR，不需新增 ADR。若日後新增 writer、跨執行緒 producer、修改 retention/壓縮或鎖序，須重新開啟架構決策。

## Dependencies

- E3A trusted Career root/model capture admission 與 lifecycle gate。
- E3B.1 trusted Career identity/origin。
- `OrderBook.engineLock` 對 `PublicMarketActivityJournal` 的既有 owner 邊界。
- 不讀 account，不依賴 E3B.4/3B.5 DTO，不取得 account exclusive。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/PublicMarketActivityJournal.java`：新增只讀 detached owner state copy，含全部 journal metadata；不改 write/retention。
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`：engine lock 內 Career capture route。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：trusted Career、quiescent boundary、stamp route。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：root lifecycle 與 one-use permit。
- 新增 Career activity DTO 與 model capture permit。
- 更新 `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md` 與本 Phase 文件。

Owner manifest 固定 owner kind `CAREER_PUBLIC_MARKET_ACTIVITY`、OrderBook singleton instance、revision `1`、capability `PRESENT`。Capture stamp 包含 CareerId、generation、day、phase、trading ticks、phase epoch、simulation tick。

鎖序固定為 `root lifecycle → model lifecycle → model orderBookLock → OrderBook.engineLock`。Permit 綁定 root、model、book、thread、generation、CareerId 與 stamp，一次性使用並在 route 結束時 revoke。此 Phase 不取 account exclusive、不加額外鎖、不跑 callback/I/O。

## Acceptance Criteria

1. 只有 trusted Career 內部路徑能取得 DTO；錯誤 thread/model/book/generation/stamp、重用 permit 或不符合既有 quiescent/failure/latch gate 均 fail closed。
2. DTO 保存固定 owner manifest、完整 Career capture stamp 與每筆 retained event 欄位。
3. DTO 保存 journal 的實際 `latestSequence`、`droppedEventCount`、`lastDroppedTick`、`lastRecordedTick`、`earliestCompleteTick`，不得從 event tail 推導或修復。
4. 保留 journal 原始 FIFO 順序與 capacity bound；可有 sequence gap，且 `latestSequence` 可高於最後 retained event sequence。
5. 接受並保留 drop count 飽和至 `Long.MAX_VALUE`、`lastDroppedTick == Long.MAX_VALUE`；不將 sentinel 當成錯誤或改寫。
6. 不使用 `PublicMarketActivityFrame`，不讀 account／取得 account exclusive，不保留 live journal、lock 或 mutable alias。
7. 不修改 journal mutation、事件 writer、retention、容量或壓縮，不開放一般 Career query/UI。
8. 256 筆是既有 bounded cache，不宣稱 30 日或完整長期歷史。
9. Career save/load/restore/publish 仍 fail closed，沒有新增 Career persistence capability。

## Acceptance Results

- AC1–AC7：`PASS`（source）；permit/lifecycle/鎖序、stamp、精確 journal copy、immutable DTO 與 scope 均經獨立 source review。
- AC8–AC9：`PASS`（scope）；bounded cache 與 Career persistence 邊界符合設計。
- Reviewer：無 P0–P3 findings。新增 permit-to-DTO stamp equality 經窄複審確認。

## Test Strategy

本 Phase 原始結案時依使用者「不要過度驗證」要求，未新增或執行動態測試、compile、Maven 或 UI；後續 shared compile recovery 的 production compile 通過，`PublicMarketActivityJournalTest` 9/9。已完成 scoped source review 與 `git diff --check`；新增 permit bridge 的動態 replay／thread／lock 行為及 Legacy/Sandbox runtime parity 未驗證，列為 residual risk。

## Expected Evidence

- DTO 欄位與 journal authoritative state 的 source crosswalk。
- `root → model → orderBookLock → engineLock` 與 one-use permit 證據。
- Source crosswalk 顯示 `lastRecordedTick`、FIFO、gap、drop metadata 由 journal 狀態原值複製；Scoped diff 與獨立 source review。
- 文件明確說明 256-event limit，不宣稱 all-owner frame、30 日 activity history 或 Career persistence 完成。

## Risks

- 重用 `PublicMarketActivityFrame` 會遺失 `lastRecordedTick`，續存後 journal 可能改變 tick rollback/drop 行為。
- 從 bounded tail 推導 latest sequence、drop count、sequence continuity 或 completeness 會改寫 owner state。
- 把 activity 與 active OrderBook、root L1/L2、G-06 或 actor age 合併會擴大 owner/lock 範圍。
- DTO 若流向一般 Career query/UI，會越過資訊邊界。
- 動態 permit 重用／thread 拒絕、鎖競態與 Legacy/Sandbox runtime parity 尚未驗證；Career persistence 仍 unsupported。

## Rollback

只移除此 Phase 新增的 DTO、permit、capture route 與文件；保留 journal writer、commit/drop/retention 與 256 容量。Career storage 保持 `UNSUPPORTED`。

## Open Questions

沒有待決產品值或架構契約。未來 root L1/L2/depth owner、G-06、actor age、長期歷史及 all-owner capture 分別留後續 Phase；要新增 writer、改 retention/壓縮或鎖序時重開 ADR。

## Implementer Boundary

只實作 public market activity owner DTO、固定 capture permit/route 與本 Phase 文件；不得修改 journal writer/retention、OrderBook active state、root intelligence/depth、G-06、NPC age 或其他 owner。若另建 Worker 或 Reviewer，使用 `gpt-6.1-terra`、`max`。未解 P0/P1 不得宣告 Phase Done。
