# Phase 3B.10 E3C.2：隔離 Windows Career Byte Backend Candidate

**狀態：** `DONE_WITH_RESIDUAL_RISK`。明確啟動的 harness 已採逐元件 handle-relative 路徑檢查，並以 `NtCreateFile` 在本次 scratch directory 內 `CREATE_NEW`、寫入及 flush 短 payload；rename 路徑仍關閉，結果固定為 `NOT_REPLACED`。本 Phase 完成隔離 candidate，不代表 Career 存檔或 strict durability 已啟用。

## Goal

建立只供明確啟動的 Windows byte-backend candidate，確認 invocation path 可定位至本 workspace，逐元件持有並檢查目錄 handles，然後在私有 scratch directory 以 handle-relative `CREATE_NEW` 短暫寫入 payload。Candidate 在 rename 前停止，保持結果 `NOT_REPLACED`。此 Phase 不授權 Career persistence、不接正式 repository／slot、不產生 `COMMITTED`，也不宣稱 strict durability 已證明。

## In Scope

- 依 ADR 加入 JNA `jna-platform` 5.19.1，只有 explicit harness invocation 才載入 Kernel32／NtDll。
- 從 invocation directory 向上尋找本 workspace 的 project marker；找不到時拒絕，不建立 scratch directory。
- 從 local volume root 開始，逐元件以 `NtCreateFile.RootDirectory` 相對於已持有的 parent handle 開啟目錄，使用 `FILE_OPEN_REPARSE_POINT` 並回讀 attributes；拒絕非 Windows、UNC／remote、不同 volume、reparse 與無法讀取 identity 的路徑。
- 檢查 encoded input 不超過 128 MiB；用單一 basename 與 `FILE_CREATE` 建立本次 scratch directory/source，寫入並 flush 後以 handle-based disposition 清理；不使用 pathname source fallback。
- Candidate result enum 限定 `NOT_REPLACED`／`COMMIT_UNKNOWN`；目前實作只回 `NOT_REPLACED`，不產生 rename 呼叫。

## Out of Scope

- Career save/read/list/load/delete、正式 slot/service/repository、restore/publish、durable close checkpoint。
- 修改 V1/V2、`FileGameSaveRepository`、`GameSaveRepository`、`GameSessionPersistenceService`、`CareerStorageCapability`、E3C.1 preflight 或 Legacy/Sandbox 行為。
- `MoveFileExW`、pathname fallback、copy/delete、跨 volume、重試 unknown、Career/UI/News/遊戲玩法。
- `COMMITTED`、strict durability、crash-safe 或斷電後可恢復宣稱。

## Architecture Decision Reference

- [E3A/E3C.2 persistence ADR](../architecture/adr-career-persistence-e3a.md)：隔離 candidate、handle identity、unknown outcome 與 Career storage 關閉邊界。
- [E3C.1 no-I/O preflight Phase](PHASE_3B_10_E3C_1_CAREER_NO_IO_CAPABILITY_PREFLIGHT.md)：Career capability callback 前 fail closed。
- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：完整 continuation 與 restore/publish gate 通過前不得啟用 Career persistence。

## Dependencies

- E3C.1 已完成；E3C.2 ADR addendum 已採納。
- 本 Phase 不依賴或解除 all-owner frame、restore/publish 或其他 continuation gate。

## Affected Modules / Contracts

- `StockMainAction/pom.xml`：隔離 native bridge dependency。
- `StockMainAction/src/main/java/StockMainAction/persistence/candidate/windows/`：candidate、延遲載入 bridge、handle-relative scratch create/write 與 typed result。
- 本 Phase、E3 parent specification 與 `docs/architecture/gaps.md`：記錄狀態及 residual。
- 不修改正式 persistence API、Career runtime、repository、slot 或 capability contract。

## Acceptance Criteria

1. Career 啟動、repository 建構與 E3C.1 preflight 不載入 native library、不建目錄、不 probe target、不做檔案 I/O。
2. Harness 只在 invocation path 能定位到含 project markers 的 workspace 時執行 scratch-only I/O；markers 不代表可信 workspace 授權，不把 `user.dir` 本身當授權，也不呼叫 `toRealPath()` 先解析 reparse。
3. Workspace path component 以 held parent handle 逐個相對開啟；各 component 使用 `FILE_OPEN_REPARSE_POINT`，並由該 handle 檢查 reparse、volume 與 file ID。file ID 不跨啟動保存或作永久 identity。
4. encoded input 上限檢查為 128 MiB；只寫入本次 scratch payload 並 flush，這不構成 crash/power-loss durability claim。
5. Volume-root handle 由 `NtCreateFile` 的 fully-qualified NT path 建立；後續 `RootDirectory` 均來自先前 `NtCreateFile`。使用單一安全 basename／`FILE_CREATE` 建立 scratch directory/source；disposition 前透過同一 live handle 重讀並比對 file ID、volume、type 與 reparse state，吻合才清理，證據不足時保留 scratch。Candidate 在 rename 前回 `NOT_REPLACED`，不以 pathname `CreateFile` 代替相對 source 建立。
6. 結果 enum 只有 `NOT_REPLACED`／`COMMIT_UNKNOWN`；當前沒有 rename API 呼叫路徑，亦不得有 `COMMITTED` 路徑。未來若進入 rename API，無論回傳或例外均只能回 `COMMIT_UNKNOWN`。
7. 當前不會產生 `COMMIT_UNKNOWN`，因為未呼叫 rename；未來若開啟該路徑，unknown 不得重試、覆寫或依猜測清理。
8. Candidate 不連正式 service/repository/slot；E3C.1、V1/V2 與 Legacy/Sandbox 行為不變，`CareerStorageCapability` 維持 `UNSUPPORTED`。
9. 文件不把 compile、API 回傳成功、mock 或 candidate 完成描述為 strict durability proof；平台 crash/power-loss durability 明列未證明。

## Test Strategy / Expected Evidence

- 依使用者要求，不新增或執行測試，不執行 native harness。
- 最低驗證：`mvn -q -DskipTests compile` 與獨立窄幅 source review。
- Review 對 AC1–AC9 檢查 lazy loading、workspace marker/path、handle identity、source gate、outcome classification 與無 Career wiring。
- Windows native API 動態行為、scratch write/rename、syscall trace、crash/power-loss 與 filesystem durability 不在本 Phase 驗證範圍。

## Risks

- Project markers 只用於定位明確啟動的 scratch harness，不是可信授權。逐元件相對 handle walk 降低 pathname race；本 Phase 不宣稱跨 Windows 版本、filesystem 或 filter driver 的完整安全與耐久性保證。
- eager class initialization 可能破壞 E3C.1 no-I/O；native dependency 只可由 explicit harness 執行路徑載入。
- 未執行 native harness 代表只有 compile 與 source-level evidence；Windows scratch write/cleanup、rename、crash recovery 與 durability 未驗證。

## Rollback

移除 candidate/preflight 與 JNA dependency；不讀寫或遷移既有 slot，不切換至 V1 fallback，不提升 Career capability。Scratch 只由 explicit harness 寫入，source 與 directory 只透過 held handles 清理；candidate 不呼叫 rename。

## Open Questions

- Source gate（2026-11-17 官方文件複核）：Microsoft 的 user-mode [`NtCreateFile`](https://learn.microsoft.com/windows/win32/api/winternl/nf-winternl-ntcreatefile) 明載非空 `RootDirectory` 會令名稱相對於該目錄 handle，`FILE_CREATE` 會在名稱已存在時失敗；同頁將 `Attributes` 描述為 0 或 `OBJ_CASE_INSENSITIVE`，沒有明列 `OBJ_DONT_REPARSE`。通用 [`OBJECT_ATTRIBUTES`](https://learn.microsoft.com/windows/win32/api/ntdef/ns-ntdef-_object_attributes) 則定義 `OBJ_DONT_REPARSE` 會在名稱解析遇到 reparse 時拒絕，但未明確說明它與 user-mode `NtCreateFile`／relative `RootDirectory` 的組合；該結構文件也未界定已持有的 root handle 後續成為 reparse 時的行為。Microsoft Q&A 回報的 Windows 11 測試屬相容性觀察，不是跨版本 API 保證。依 fail-closed 邊界，source `CREATE_NEW` gate 已由逐元件 relative-root 實作接線；volume root 本身也由 fully-qualified `\??\C:\` NT path 透過 `NtCreateFile` 開啟，後續 root handles 皆由先前 `NtCreateFile` 呼叫取得。Rename gate 仍關閉、候選只回 `NOT_REPLACED`。實作不使用 `OBJ_DONT_REPARSE`；逐元件 relative open 與 handle attribute check 是依 Microsoft API 文件及 moderator guidance 組合的實作推論，不宣稱跨版本保證。
- Windows volume identity 與 crash/power-loss durability 留待後續 E3C gate；本 Phase 不回答或關閉該 gate。

## Implementer Boundary

- 只新增隔離 candidate、延遲載入 bridge、handle-relative scratch I/O、JNA dependency 與相應文件。
- 不修改正式 repository/service、E3C.1、V1/V2、Career runtime/capability、slot 或 UI。
- 不猜測 API、struct layout 或 ABI；任何 source gate 不通過即回 `NOT_REPLACED`。禁止 pathname fallback、`MoveFileExW`、copy/delete、跨 volume、rename retry 與 `COMMITTED`。

## 結果與 Residual Risk

`CareerWindowsNativeByteBridge` 的 `Kernel32.WriteFile` 輸出參數改用 JNA `IntByReference`，並直接比對 primitive `int`；此修正只對齊編譯期 API 型別，不改 scratch-only 流程或結果分類。`mvn -q -DskipTests compile` 通過。獨立 Terra Max review `PASS_WITH_RESIDUAL`，無未解 P0–P3；未新增或執行測試、未執行 native harness。Source create 採逐元件 relative-root handle walk，volume root 由 fully-qualified `\??\C:\` NT path 建立；disposition 前以同一 live handle 重讀並比對 source/directory 的 file ID、volume、type 與 reparse state，證據不足即保留。Candidate 不呼叫 rename，結果只有 `NOT_REPLACED`。Residual：NtCreateFile/JNA ABI、NT root path、relative-root 與 reparse/namespace 競態及 Windows scratch runtime/cleanup 尚未以 native harness 驗證；rename、crash recovery、volume durability、斷電／重啟與完整 Career restore/publish 仍未證明；Career storage 維持 `UNSUPPORTED`.
