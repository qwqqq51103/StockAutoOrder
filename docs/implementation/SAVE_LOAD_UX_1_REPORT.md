# SAVE-LOAD-UX-1 實作報告

## 1. Executive Result

本階段已完成 production Save Manager / Load Manager 的工程實作與回歸驗證。

```text
SAVE_LOAD_UX_1 = REVIEW
SAVE_MANAGER = PASS
LOAD_MANAGER = PASS
FOUNDATION_REOPEN_NONE
PERSISTENCE_REOPEN_NONE
ENGINEERING_ACCEPTANCE = PASS
MANUAL_VISUAL_ACCEPTANCE_REQUIRED
```

`REVIEW` 的唯一原因是目前 Computer Use 執行環境沒有暴露可操作的 native Swing
window，因此無法取得正式桌面視窗的 screenshot 來完成最後人工視覺 gate；不是因為
Save/Load routing、persistence、restore 或測試失敗。

本階段停止於 Save/Load UX；沒有開始 Phase 3B、DepthBar、Chart Enhancement、Career、
Memory、Relationship 或其他玩法／角色工作。

## 2. Baseline 與範圍

本次沿用既有 production route：

```text
MainView / ModernTradingWindow
    → TradingDesktopPanel
    → FormalTradingCommandGateway
    → GameSessionPersistenceService
    → GameSessionSaveCodec + FileGameSaveRepository
```

保留：

- Core Foundation V1 frozen；
- Persistence V1 restore、validation、RNG topology、semantic fingerprint 與 atomic
  publish semantics；
- `GameSessionRuntime` generation guard；
- legacy `saveSession(String)` / `loadSession(String)` compatibility API；
- legacy Phase 3A formal screen 作為 rollback／compatibility surface。

production default 沒有改變，仍為 `BELIEF_OFF`。

## 3. 實際新增／修改類別

### Application / projection

- `FormalTradingSaveFacade`：Save Manager 的 application boundary，只暴露 inventory
  projection 與指定 slot deletion。
- `SaveGameSummary`：player-facing immutable save inventory projection；保留 `SaveId`
  只供 command routing，視圖不顯示內部 identifier。
- `SaveNameSupport`：驗證 display name，並以 bounded、deterministic SHA-256 token 將
  無法直接表示的中文／特殊名稱映射為安全 SaveId；未加入 Random、UUID 或其他新 RNG。

### Persistence

- `GameSaveRepository`：加入 bounded `listSaveIds()` 與指定 slot `delete()` capability，
  default method 保留既有 compatibility repository 的 source compatibility。
- `FileGameSaveRepository`：列出 regular、非 symlink、符合 SaveId vocabulary 的 slot，
  並以既有 per-slot lock 執行 delete。
- `GameSessionPersistenceService`：加入 metadata-only inventory list、corrupted／
  unsupported 分類與 delete boundary。
- `GameSessionSaveCodec`：envelope optional `displayName` metadata 與 `inspect()`；不改
  canonical payload、digest、decode、restore 或 publish。

### UI / command seam

- `SaveManagerCommandTarget`：Save Manager 對 production desktop command 的 async seam。
- `SaveGameManagerDialog`：共用 Save／Load modal manager，包含清單、空狀態、覆蓋確認、
  刪除確認、invalid／unsupported disabled state、refresh 與 busy state。
- `TradingDesktopPanel`：接入 manager 與 async save/load callback。
- `MainView`、`ModernTradingWindow`、`TradingDesktopDemo`、`StockMarketController`：
  production wiring 改為傳遞 `FormalTradingSaveFacade`，並由 menu action 開啟 manager。

## 4. Save Manager 行為

### Save

```text
儲存遊戲
→ 顯示 SaveGameManagerDialog(SAVE)
→ 背景讀取 inventory
→ 輸入 player-facing display name 或選取既有可用存檔
→ 若是既有 slot，顯示覆蓋確認
→ SaveManagerCommandTarget.saveSession(saveId, displayName, callback)
→ FormalTradingCommandGateway.save(generation, saveId, displayName)
→ GameSessionPersistenceService.save(...)
```

SaveId 不再要求玩家手動輸入；ASCII-safe 名稱可直接成為 bounded slot token，中文或
特殊名稱使用 deterministic hash token。display name 只寫入 envelope metadata。

### Load

```text
載入遊戲
→ 顯示 SaveGameManagerDialog(LOAD)
→ 背景讀取 newest-first inventory
→ 玩家選取可載入 entry
→ 顯示替換目前進度的確認
→ FormalTradingCommandGateway.load(generation, selectedSaveId)
→ decode
→ detached restore
→ validation
→ generation-checked atomic publish
→ TradingDesktopPanel rebind / refresh
```

Load 沒有另造 restore route，也沒有在清單階段 restore 每個完整 session。

### Delete

```text
選取可用存檔
→ 刪除確認
→ background FormalTradingSaveFacade.deleteSave(saveId)
→ refresh inventory
```

刪除只影響指定 durable slot，不會捕捉、publish 或修改 live session。

## 5. Inventory / metadata semantics

清單路徑為：

```text
FileGameSaveRepository.listSaveIds()
→ repository.load(id)
→ GameSessionSaveCodec.inspect(bytes)
→ SaveInventoryEntry
→ SaveGameSummary
```

`inspect()` 只驗證 bounded envelope、payload size、digest、tick 與有限的 symbol／
active mode／player asset projection，不建立 `GameSessionSnapshot`、不執行 detached
restore、不執行 atomic publish。

清單狀態：

- `AVAILABLE`：可選取與 Load；
- `UNREADABLE`：檔案損壞或內容無法解析，顯示但 disabled；
- `UNSUPPORTED`：envelope／snapshot version 不支援，顯示但 disabled。

排序使用 `savedAt` newest-first，時間相同時以 bounded SaveId 穩定排序。

## 6. UI lifecycle / boundary

- inventory list、delete、save／load command 的 disk／restore 工作都不在 EDT 執行；
- 清單 refresh 使用單一 background worker 與 refresh generation，舊結果不得覆蓋新結果；
- save、load、delete、refresh 期間按鈕與 list selection 會 disabled；
- Load 成功後由既有 `TradingDesktopPanel` generation／session listener 重新取得 detached
  projection；
- Save Manager 不持有 `StockMarketModel`、`OrderBook`、`UserAccount` 或 mutable
  accounting reference；
- Save Manager 不讀取 Belief、Goal、GoalThesis、Risk、Memory 或其他 NPC private state；
- UI 只顯示 display name、tick、時間、symbol 與 player asset projection，不顯示 raw
  SaveId。

## 7. Overwrite / failure / compatibility

- 同一 display name 或明確選取既有 entry 會進入覆蓋確認；
- 空 inventory 顯示「目前沒有存檔」狀態，不顯示 null 或內部 exception；
- malformed／unsupported entry 不會阻塞其他正常 entry，也不能被 Load；
- Save／Load command 仍使用既有 typed `FormalCommandResult` 與 generation guard；
- Save／Load persistence semantics、`RestoreValidationClock`、RNG continuation、
  fingerprint、detached restore 與 atomic publish 沒有改寫；
- 舊的 gateway overload 與 legacy formal compatibility screen 保留，供 rollback 與既有
  測試使用；production `StockMarketSimulation → MainView` 的正式 trading desktop menu
  已接到 Save Manager。

## 8. 測試證據

### Targeted

```text
FormalTradingCommandGatewayTest
FormalTradingSaveFacadeTest
GameSessionSaveCodecTest
FileGameSaveRepositoryTest
SaveNameSupportTest（同批次已包含）

結果：15 tests，0 failures，0 errors，0 skipped
```

Coverage 包含：

- Save gateway route 與 display name metadata；
- Load gateway route 與 generation advance；
- newest-first ordering、tick／symbol／asset metadata；
- UTF-8／中文 display name 與 deterministic slot mapping；
- malformed entry 顯示為 `UNREADABLE`；
- future envelope version 顯示為 `UNSUPPORTED`；
- delete 不觸碰 live runtime；
- repository bounded listing、指定 slot deletion 與 existing persistence codec regression。

### Full regression

```text
mvn -q test
614 tests，0 failures，0 errors，2 skipped
```

既有 actor、OrderBook、AccountLedger、RNG、order sequence、snapshot／restore、atomic
publish、formal UI、generation guard 與 production smoke regression 均通過。

## 9. Static / boundary audit

結果：

- UI second truth audit：PASS；Save Manager 只有 inventory projection，沒有第二份
  snapshot／restore authority；
- private cognition leak audit：PASS；新增 Save Manager projection／UI 沒有 Belief、Goal、
  Risk、Memory 或 NPC private truth 欄位；
- direct domain mutation audit：PASS；新增 application／UI 類別不直接修改 matching、
  account、settlement、price 或 runtime model；
- EDT audit：PASS；Swing mutation 仍在 EDT，inventory／command／disk work 使用 worker；
- generation／stale result audit：PASS；Save/Load 維持既有 generation boundary；
- persistence boundary audit：PASS；Save Manager 不繞過 codec、repository、detached
  restore 或 atomic publish；
- RNG source audit：PASS；本階段未加入 Random、ThreadLocalRandom、Math.random 或
  UUID.randomUUID；
- formal production menu audit：Save 與 Load 已分別 routing 到 manager 的 SAVE／LOAD
  mode；New Game／Exit 本階段僅完成 routing inspection，未發現同類 Save/Load wiring
  defect。

## 10. Native visual evidence

已嘗試啟動實際 `StockMarketSimulation`。Java process 確實建立正式 Swing window，
但目前 Computer Use surface 回傳 `apps=[]`，沒有可選取的 native window，因此無法取得
以下 screenshot：

```text
before whole screen
after whole screen
Save Manager
Load Manager
empty state
overwrite confirmation
resized desktop window
```

因此本報告不宣稱 native visual PASS，並保留：

```text
MANUAL_VISUAL_ACCEPTANCE_REQUIRED
```

人工驗收時應確認：Save／Load dialog 標題、清單 newest-first、invalid disabled、覆蓋／
刪除確認、busy disable、空狀態、視窗縮放與 Load 後整個 Trading Desktop rebind。

## 11. P0 / P1 / P2

```text
P0 = 0
P1 = 0
P2 = 1
```

唯一 P2 為 native screenshot／人工視覺驗收尚未在目前環境完成。它不代表程式 routing
或 persistence defect；完成 native visual inspection 後即可關閉。

## 12. Intentional behavior differences

- 玩家看到的是 display name，不再需要理解 bounded SaveId；
- Load 以清單 selection 取代手動輸入 slot token；
- Save 可建立新名稱，也可選取既有 slot 覆蓋；
- corrupted／unsupported save 會留在 inventory 供玩家理解，但不可載入；
- inventory list 以 metadata inspection 取得，不會因列出 slot 而替換 live session；
- legacy compatibility route 保留，不改 frozen persistence contract。

## 13. Remaining risks

1. 本機 Computer Use 未暴露 native Swing window，尚缺最後人工 visual acceptance。
2. 跨 process 的同 slot lock 仍是 Persistence V1 明確的 `NOT_SUPPORTED_V1`，本階段未改變。
3. legacy Phase 3A compatibility screen 仍保留舊 slot field；它不是 production
   `StockMarketSimulation` 正式 trading desktop route，保留以支援 rollback／相容測試。
4. Save Manager dialog 的 native accessibility／字體／不同 DPI 呈現仍需人工確認。

## 14. Git diff summary（本階段 scope）

本階段相關 diff 集中於：

- production save facade、save inventory projection、deterministic display-name mapping；
- repository inventory／delete capability 與 metadata-only codec inspection；
- `SaveGameManagerDialog`、command target、Trading Desktop／MainView／demo wiring；
- targeted persistence、gateway、facade、repository、name mapping tests；
- repository／codec architecture contract 與本報告。

既有 worktree 仍包含前序 Phase 的 dirty changes；本階段沒有 reset、clean、restore 或
移除非本階段檔案。

## 15. Final decision

```text
SAVE_LOAD_UX_1 = REVIEW
SAVE_MANAGER = PASS
LOAD_MANAGER = PASS
FOUNDATION_REOPEN_NONE
PERSISTENCE_REOPEN_NONE
```

下一步只需要人工 native visual acceptance；本階段完成後停止，不自動開始任何後續 phase。
