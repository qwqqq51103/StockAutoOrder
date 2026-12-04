# Phase 3B.10 E3C.3：隔離 Windows handle-bound replacement candidate

**Phase ID:** `E3C.3-HANDLE-REPLACEMENT-1`  
**Status:** `DONE_WITH_RESIDUAL_RISK`  

## Goal

在既有 E3C.2 scratch-only Windows candidate 內，使用仍持有的 source handle 與 scratch-directory handle 呼叫 `SetFileInformationByHandle(FileRenameInfo)`，取代同一 scratch directory 中的固定 target basename。此 Phase 不建立正式 Career 儲存能力。

## In Scope

- 延伸 `CareerWindowsNativeByteBridge`：建立本次 scratch target/source、驗證 handle identity 與 volume，並執行 handle-relative replacement。
- 延伸明確 opt-in `CareerWindowsByteBackendCandidate --run-scratch-probe` 顯示結果。
- Rename 呼叫前可證明未碰目標且未進入呼叫時回 `NOT_REPLACED`；呼叫一旦開始，無論 native boolean 或一般例外均回 `COMMIT_UNKNOWN`。
- `COMMIT_UNKNOWN` 後只關閉 process handles；不對 scratch source、target 或 directory 執行 disposition、刪除、重試或覆寫。

## Out of Scope

- 正式 repository、service、Career slot、restore、publish、Career `save/load/list/delete`、`CareerStorageCapability` 升級、`COMMITTED` 結果或 strict durability 宣稱。
- UI、V1/V2、Legacy/Sandbox、一般 `FileGameSaveRepository` fallback、跨 volume/UNC/remote/reparse 支援、pathname fallback、`MoveFileExW` 或 copy/delete。
- Native harness、Windows runtime、power-loss/restart、ABI 相容性或實際 volume durability 驗證；依使用者要求不新增或執行測試。

## Architecture Decision Reference

- 沿用 [E3A/E3C persistence ADR 的 E3C.2 隔離 byte-backend candidate 決策](../architecture/adr-career-persistence-e3a.md#addendum-e3c2-隔離-windows-career-byte-backend-candidate)：該決策已限定 handle-relative rename、結果只能為 `NOT_REPLACED`/`COMMIT_UNKNOWN`，且 scratch candidate 不接正式 storage。此 Phase 不改變該架構邊界，無需新增 ADR。
- [E3C.2 Phase](PHASE_3B_10_E3C_2_WINDOWS_BYTE_BACKEND_CANDIDATE.md) 提供現有 workspace-root handle walk、scratch create/write/flush/disposition 與 lazy JNA bridge。
- `SetFileInformationByHandle` 與 `FILE_RENAME_INFO` 以 Microsoft 文件為結構契約：[SetFileInformationByHandle](https://learn.microsoft.com/en-us/windows/win32/api/fileapi/nf-fileapi-setfileinformationbyhandle)、[FILE_RENAME_INFO](https://learn.microsoft.com/en-us/windows/win32/api/winbase/ns-winbase-file_rename_info)。

## Dependencies

- E3C.1 no-I/O capability preflight 已完成；任何正常 Career 路徑仍在外部 repository I/O 前 fail closed。
- E3C.2 scratch candidate、JNA dependency、lazy native loading 與 held directory identity checks 已存在。
- 使用者已採納的 128 MiB encoded／256 MiB decoded、30 個交易日詳細歷史、每 60 logical ticks 摘要與 Windows 本機磁碟首發範圍直接沿用；此 Phase 只執行 byte backend 的 encoded 上限，不更改 history capture。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/candidate/windows/CareerWindowsNativeByteBridge.java`：scratch target/source、JNA rename structure、handle-bound 呼叫、result classification 與 cleanup boundary。
- `StockMainAction/src/main/java/StockMainAction/persistence/candidate/windows/CareerWindowsByteBackendCandidate.java`：明確 scratch harness outcome label。
- 本 Phase、`docs/architecture/gaps.md`、`docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`。
- 不修改 repository/service/runtime/capability、pom dependency、save wire、formal slot 或 V1/V2 contract。

## Acceptance Criteria

1. 一般 Career 啟動、repository 建構與 E3C.1 preflight 仍不載入 JNA/native library、不 probe/create target、不做檔案 I/O；僅明確 harness 執行 scratch I/O。
2. Scratch target/source 使用本次隨機目錄中的固定單一 basename，以持有的 directory handle 作 `RootDirectory`；directory handle 要求 `FILE_TRAVERSE | FILE_READ_ATTRIBUTES` 並允許內部相對開啟所需的 share access，source handle 要求 `DELETE` access。目標不得含路徑分隔符、絕對路徑、UNC 或 stream suffix。Directory、workspace、target 與 source 的 identity/type/reparse/volume gate 未通過即不呼叫 rename。
3. `FILE_RENAME_INFO` 使用 `FileRenameInfo` class、`ReplaceIfExists = TRUE`、directory handle、單一 UTF-16 basename 與以 bytes 計算的 `FileNameLength`；buffer/layout 不確定即在 native 呼叫前 fail closed。官方結構允許相對檔名配合 `RootDirectory`，並定義既存 target 替換語義。
4. Rename attempt flag 必須在進 native call 前設置。未進入 call 且可證明 target 未被替換才回 `NOT_REPLACED`；進入 call 後 true、false、RuntimeException 或 linkage/native exception 全回 `COMMIT_UNKNOWN`。不得把 native true 解讀為 durable commit。
5. `COMMIT_UNKNOWN` 後不執行 source/target disposition 或 scratch directory cleanup；只關閉仍持有的 handles。若失敗在 rename 前，沿用目前按 live identity 核對的 cleanup；無法證明身份即保留物件。
6. 對外 enum 不新增 `COMMITTED`；正式 `CareerStorageCapability` 繼續 `UNSUPPORTED`。任何正式 service/repository/slot/restore/publish wiring 都不在本 Phase。
7. 不因 compile 或 source review 宣稱 Windows native replacement、ABI、strict durability、斷電恢復或可玩續接已通過。

## Test Strategy / Expected Evidence

- 依使用者要求不新增或執行測試，不執行 scratch/native harness。
- 在 `StockMainAction/` 執行 `mvn -q -DskipTests compile`。
- 獨立窄幅 source review 檢查 lazy loading、`FILE_RENAME_INFO` layout/size、source/target/root identity、rename attempt classification、unknown no-cleanup 與無正式 Career wiring。
- 動態 Windows API 行為、JNA ABI/layout、actual replacement、power-loss/restart 與 volume durability 均明列未驗證。

## Risks

- Microsoft 文件定義相對 rename、replace flag 與必要 source access，但不保證本機 JNA ABI、特定 Windows build/filesystem/filter driver 或斷電耐久。
- Native 呼叫後無法可靠知道 target 是否已替換；`COMMIT_UNKNOWN` 可能留下 scratch source/target/directory，後續不得猜測清理。
- Scratch harness 的 workspace marker 僅定位工作目錄，並非授權或 production path identity。

## Rollback

只移除新增的 scratch replacement call、structure 與 harness label；保留 E3C.2 scratch create/write/flush/disposition 和 Career `UNSUPPORTED`。不得清理任何未知結果留下的 scratch 物件，不回退 V1/V2。

## Open Questions

- 無新增 gameplay 數值問題。JNA native structure 若無法以 compile-time/source evidence 證明大小及欄位 offset，停止在 rename 前並回 `NOT_REPLACED`；不得以執行 native harness補證，因本 Phase 不執行 harness。

## Stop Conditions

若需要 pathname fallback、跨 volume、未持有 directory/source handle、身份/reparse 不明、`FILE_RENAME_INFO` buffer/layout 未能由型別與 source 確認、rename 後清理未知物件、正式 storage wiring，立即停止並保留 `UNSUPPORTED`。Compile 失敗或 Reviewer 留有未解 P0/P1 不得標 Done。

## Implementer Boundary

只修改上述兩個 Windows candidate 類別及本 Phase 列明的 progress docs；不修改正式 persistence API、Career runtime、model lifecycle、repository、slot、capability 或 UI。

## Outcome / Evidence

AC1–AC6 通過 production source review：candidate 保持 lazy native loading 與 scratch-only；replacement 以持有的 source/root handles 綁定；進入 rename 呼叫後一律 `COMMIT_UNKNOWN`，不做未知結果清理；正式 Career storage capability 維持 `UNSUPPORTED`。初審發現 scratch root handle 的 traverse/share 權限不足，已補 `FILE_TRAVERSE` 及 read/write/delete sharing，並經獨立複審關閉，無未解 P0–P3。`mvn -q -DskipTests compile` exit 0。依使用者要求未新增或執行測試及 native harness。Windows 實際替換、JNA ABI/layout、重啟／斷電與 volume durability 仍未驗證；本切片不提供正式 Career 存讀或可玩續接。
