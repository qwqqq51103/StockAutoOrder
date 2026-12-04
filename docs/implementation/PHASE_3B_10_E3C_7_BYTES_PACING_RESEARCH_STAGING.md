# Phase 3B.10 E3C.7：bytes pacing／PlayerResearch staging

## Phase ID 與狀態

`E3C.7-BYTES-PACING-RESEARCH-STAGING` — `DONE_WITH_RESIDUAL_RISK`。

## Goal

在 E3C.6 同一份 sealed bytes、source cut、receipt 與 `VALIDATING` candidate 內，補齊 slot 16 root pacing 原值對照，以及 slot 2 CareerLineage／stable identity sequence／quarantined notebook 的 detached staging 證據。成功後仍只保留 `SAME_BYTES_REQUIRED_LINKS_RECONCILED_BUT_INCOMPLETE`。

## In Scope

- 使用 `runCareerContinuationDiagnostic()` 當次 capture、canonical bytes、receipt 與 bytes candidate；在該 candidate 關閉前完成比對。
- Slot 16：比對 root capture permit 保存的 `running`、`resumeAfterCareerPause` 與 detached pacing intent。
- Slot 2：由 raw source cut 的 capture-time immutable `CareerPlayerResearchOwnerSnapshot` 比對 decoded slot 2、quarantine sequence 與 notebook staging 值。
- 缺值、錯配、陳舊或 generation overflow 一律 fail closed，沿用 candidate revoke／close／清理路徑。
- 更新本 Phase、`docs/architecture/gaps.md` 與 E1–E4 進度索引；沿用 E3C.6 ADR，不新增架構決策。

## Out of Scope

- 不完成 full AC4／AC6，不建立或宣稱可信 target lineage／完整 aggregate，不呼叫 `rootOwners.isComplete()`。
- 不將 quarantine 安裝進 aggregate 或釋出 quarantine。
- 不改 capture permit、鎖序、capture coverage、storage、publish、scheduler、producer、tick／RNG、News、UI 或 public API。
- 不改 Career capability；coverage 維持 `UNKNOWN_UNPROVEN`、seal 維持 `ORIGIN_BOUND_BUT_INCOMPLETE`、storage 維持 `UNSUPPORTED`。
- 不宣稱 durable save、跨程序續玩或可玩 restart。

## Architecture Decision Reference

沿用 [E3C.6 same-bytes ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c6-same-bytes-required-link-reconciliation)。Architect 已確認現有 capture-time immutable evidence 足以支援本階段，不需新增來源欄位或修改 permit。若工作擴張到安裝 lineage／aggregate、改變信任或 coverage、解除 quarantine，須先重開 ADR。

## Dependencies

- E3C.4 bytes candidate、E3C.5 exact-byte seal、E3C.6 same-bytes reconciliation。
- 同一 `CareerRawContinuationCandidateFrame`、`CareerBytesDecodedRestoreCut`、`CareerOriginBoundByteSealReceipt` 與 bytes candidate。
- Source N／target N+1、CareerId、capture cut、receipt 與 issuing thread 符合既有驗證。

## Affected Modules／Files／Contracts

- Runtime：`StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`，限 private bytes candidate staging／readback、既有 validator 與受控 diagnostic 接線。
- 文件：本 Phase、`docs/architecture/gaps.md`、`docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`。
- Research source contract：root permit 綁定 capture-time sequence object；notebook 將同步讀取的 CareerId／nextSequence 放入 immutable `StableIdentitySequence`，並在回傳 snapshot 前再驗 permit。snapshot 留在 raw frame，sealed envelope 從相同 raw cut 編碼。
- **來源限制：** 研究比對直接使用 `source.eightOwnerCut.existingOwners().existingOwners().playerResearch()`。不得在 receipt current 檢查後讀取 mutable active sequence；不得用 decoded `expectedPlayerResearch(source)` 充作獨立 raw source，也不得重編碼 raw source 來比較。

## Acceptance Criteria

1. 所有新檢查都在 E3C.6 同一 exact bytes candidate、source cut、receipt 與 `VALIDATING` lifecycle 中完成；不得重 capture、重 encode source 或使用第二個 target。
2. Slot 16 比對同一 capture 原始 `running`、`resumeAfterCareerPause` 與 detached intent，並保留 CareerId、N／N+1、cut、receipt、thread 綁定；只記錄 intent，不操作 scheduler。
3. Slot 2 以 raw source cut snapshot 比較 capture identity、CareerId／generation／day／phase／ticks／epoch／simulation tick、stable sequence CareerId／nextSequence、notebook revision 與 allocator 值；並核對 quarantine sequence identity、N+1 notebook generation、revision 及既有 readback。
4. 不讀取 receipt 後的 mutable active `CareerLineage.researchIdentitySequence()`，不以 decoded snapshot 自證，不為比較重編碼 raw source。
5. Quarantined sequence 仍來自 decoded cut；不建立或安裝 trusted target lineage／aggregate，不解除 quarantine。
6. 任一必要值缺失或 mismatch 時，沿現有失敗路徑 revoke／close candidate 並清 quarantine。成功仍只產生 `SAME_BYTES_REQUIRED_LINKS_RECONCILED_BUT_INCOMPLETE`；不得提升 coverage、seal、candidate trust 或 storage capability。
7. Existing source-bound coordinator、permits、AC4／AC6 gates、鎖序與相容行為不變。

## Test Strategy／Expected Evidence

- 依目前 E3C 指示，不新增或執行測試，也不執行 diagnostic。
- 只在 `StockMainAction/` 執行一次 `mvn -q -DskipTests compile`，再做一次獨立窄幅 review。
- 逐項列出 AC 證據、compile 結果、review 結果；compile 不代表動態 restore 成功。

## Risks

- 讀取 mutable active sequence 會混淆 capture 後的研究變更與 capture-time 狀態。
- 把 staging 誤標為 trusted lineage／full AC4，或解除 quarantine，會越過既有信任邊界。
- Detached pacing intent 是資料證據，不得被當成啟動 scheduler 的指令。
- 不執行 diagnostic，正向路徑、失敗清理與競態仍無動態證據。

## Rollback

移除本 Phase 新增的 private slot 16／slot 2 比較與 diagnostic 接線；保留 E3C.6 reconciliation、source-bound gates 與既有 bytes restore。移除本 Phase 文件 closeout，無資料遷移。

## Open Questions／Stop Conditions

目前沒有待使用者決定的實作參數。若比較必須讀取 receipt 後的 active sequence、重編碼 raw source、新增 capture 欄位、修改 permit／鎖序，或安裝 lineage／解除 quarantine，停止並交 Architect 裁定。

## Implementer Boundary

只改 private `GameSessionRuntime` staging／readback 路徑與上述文件。不得改 source permit、raw capture schema、typed envelope、public API、aggregate、storage 或其他玩法系統。無法用 capture-time immutable snapshot 證明的 AC 不得以 mutable runtime state 補猜。

## Implementation Closeout（2026-12-02）

- **AC1–AC2：** staging 在 E3C.6 同一 `VALIDATING` candidate 內執行。Slot 16 直接取原始 identity/day owner snapshot 的兩個 pacing 值，建成 detached intent，與 sealed bytes 解碼的 identity/day owner、source N／target N+1、same cut、receipt、owner readback 與 issuing thread 對照；未操作 scheduler。
- **AC3–AC5：** slot 2 來源直接取 raw `eightOwnerCut` 的 immutable PlayerResearch snapshot；對照 decoded slot 的 capture identity、stable sequence、notebook generation／revision／allocators，以及 quarantine sequence state 與 notebook identity／N+1 generation／revision。未讀取 mutable active sequence，未安裝 lineage／aggregate，quarantine 仍封存。
- **AC6–AC7：** required-link 證據強制兩項 staging 成功；失敗沿既有 diagnostic cleanup revoke／close candidate 並清除 quarantine/staging。既有 source-bound coordinator／permits 與 AC4／AC6 gates 未變，成功結果仍為 `SAME_BYTES_REQUIRED_LINKS_RECONCILED_BUT_INCOMPLETE`。
- **驗證：** `mvn -q -DskipTests compile` exit 0。獨立窄幅複審 `PASS_WITH_RESIDUAL`，無 P0–P3。依階段未新增或執行測試、未執行 diagnostic。
- **Residual：** 動態正反向 restore、失敗清理、鎖交錯與效能未驗；candidate 仍 `DECODED_UNTRUSTED`、coverage `UNKNOWN_UNPROVEN`、seal `ORIGIN_BOUND_BUT_INCOMPLETE`。`GameSessionRuntime.java` 是未追蹤檔，無 pre-change Git diff。Career storage、trusted lineage／aggregate、完整 AC4／AC6、publish、正式存讀與可玩重啟仍未完成。
