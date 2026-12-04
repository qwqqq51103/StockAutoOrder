# Phase 3B.10 E3B.36L-R.AC4-AC6.DIAGNOSTIC-ROUNDTRIP-1

## 狀態

`DONE_WITH_RESIDUAL_RISK`。`GameSessionRuntime.runCareerContinuationDiagnostic()` 已加入，沿用 source-bound capture → detached restore/seal → immediate discard；production compile 通過，獨立窄審 `PASS_WITH_RESIDUAL`、無未解 P0–P3。未執行測試或動態 round-trip；Career 存檔、載入、發布與可玩續接仍未開啟。

## Goal

讓現有 trusted Career source capture、typed envelope round-trip、source-bound detached restore、AC4/AC6 checks、terminal readback、diagnostic seal 與立即丟棄可以透過一個明確的 in-process 入口協調執行。

## In Scope

- 在 `GameSessionRuntime` 新增一個 public parameterless `void runCareerContinuationDiagnostic()`。
- 以每個 runtime 一個 non-blocking single-flight guard 避免同時重建多份 37-owner candidate。
- 只從該 runtime 當前 trusted ACTIVE Career root 取得 generation、capture source；只用同一 source bootstrap seed 與 identity/day logical clock，checked target generation 為 N+1。
- 在 capture 完成、source root lock 釋放後，同執行緒呼叫既有 `createCareerRestoreTarget()`。
- sealed target 在同執行緒 try-with-resources 立即 close/discard；所有正常路徑與失敗路徑都釋放 single-flight guard。
- 一般錯誤映射為固定安全例外，不含原始 cause/suppressed；`Error` 不捕獲。

## Out of Scope

- 新增第二個入口、caller、UI、Controller、Formal command、排程、tick、交易、一般查詢、storage、save/load 或 publication。
- 回傳 source/envelope/bytes/model/owner/candidate 或細節診斷輸出。
- 改變 capture/restore owner、AC4/AC6 classification、terminal semantics、public gameplay、snapshot/schema/codec 或 `CareerStorageCapability`。
- 宣稱 parent AC4/AC6 已完成、exact-next-step 已成立或 Career 已可續玩。

## Architecture Decision Reference

- [E3B exact-continuation ADR：in-process detached continuation diagnostic entry](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-in-process-detached-continuation-diagnostic-entry)，`ADOPTED_WITH_GATES`。
- 沿用 [E3B.36L-R](PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md) 與 [diagnostic seal Phase](PHASE_3B_10_E3B_36L_R_DIAGNOSTIC_SEAL.md)。

## Dependencies

- Current root 必須是可信 ACTIVE Career；source capture 本身核驗 generation、Career lineage、phase/cut、owners 與已知完整性。
- Source capture 完成後釋放 root lock；target generation 使用 checked `Math.addExact(N, 1)`。
- 既有 `createCareerRestoreTarget()` 必須保留 envelope exact readback、所有 owner restore/readback、AC4/AC6 required-link gate、terminal restore 與 seal 順序。
- 新入口不得等待 single-flight gate、不可持 root lock 等待，也不得在失敗後以新 generation 重試。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：唯一 runtime 變更。
- 本 Phase、E3B exact-continuation ADR、diagnostic-seal Phase、E1–E4 進度索引與 `docs/architecture/gaps.md`：完成後記錄契約及證據。
- 不變更 model API、owner DTO/codec、save wire、repository、controller 或 UI。

## Acceptance Criteria

1. API 無參數、回傳 `void`，只能使用此 runtime 的目前 root/generation；不能注入任意 root、seed、clock、model 或 bytes。
2. 非 Career、非 trusted/ACTIVE root、stale capture、非 `AFTER_MARKET`、`CLOSE_PENDING`、缺失 required source 或 generation overflow 都 fail closed；不重試、不回傳 owner 資訊。
3. Single-flight guard 以 CAS 拒絕重疊呼叫，不等待；無論成功或失敗都在 `finally` 釋放。
4. Source capture 先完整返回並釋放 source root lock；之後才從同一 source 取 bootstrap seed、identity/day clock，並建構 N+1 detached target。
5. Restore 只呼叫既有 source-bound coordinator；envelope round-trip、全部 owner readbacks、AC4/AC6 gate、terminal readback 及 diagnostic seal 均不可繞過或降級。
6. Sealed target 在 issuing thread 立即 close/discard；不得發布、啟動 scheduler、執行 tick/交易/callback、或回傳 target graph。
7. 一般 `RuntimeException` 對外只呈現固定安全訊息，無 cause 或 suppressed details；`Error` 傳播，不可被偽裝為成功。若 cleanup 將 fatal `Error` 附加在 RuntimeException 的 suppressed list，入口仍須重新拋出該 `Error`。Target cleanup 保留既有 try-with-resources failure semantics。
8. Source review 可由既有 model/OrderBook constructors、restore seams 與 close path 確認此診斷不執行 filesystem/network I/O、不提交 executor task、不啟動 scheduler；若無法確認則停止，不宣稱符合。
9. 不改 Career storage capability；本 Phase 的正常返回只代表本次診斷及 dispose 正常，不代表 parent AC4/AC6、save/load、publish 或 playability 完成。

## Test Strategy / Expected Evidence

- 依使用者要求不新增、不執行測試或 native UI。
- 在 `StockMainAction/` 執行一次 `mvn -q -DskipTests compile`。
- 獨立 Reviewer 進行一次窄幅 source review：檢查 capture/lock 時序、N→N+1、single-flight、既有 gates、safe failure、immediate close、無 I/O/task/scheduler/gameplay wiring。
- 未實際執行本入口，故不得宣稱 round-trip 動態成功；此 compile-only 殘餘必須保留。

## Risks

- 37-owner rebuild 具 CPU/heap 成本；single-flight 只限制同一 runtime 的重疊，不限制不同 runtime。
- 普通失敗被固定訊息遮蔽，無法由 API 呼叫端診斷 owner-level 原因；不得透過 cause、suppressed、logger 或回傳值補出細節。
- 本 Phase 不對 active Career 做任何修復；任何 source mismatch 都只關閉本次候選。

## Rollback

移除此 public method、single-flight guard 與本 Phase/ADR addendum 證據。既有 capture、restore seams、terminal gates、AC4/AC6 checks 與 diagnostic seal 不回退。

## Open Questions

無新增玩法數值問題。未知跨執行緒實際行為、動態非空 round-trip 與 native/runtime environment 不在本 Phase 驗收內；明列為 residual。

## Implementer Boundary

只修改 `GameSessionRuntime.java` 加入本 ADR 核准的單一入口與 guard；禁止新增第二個 caller、測試、UI、controller wiring、storage 或 gameplay path。完成後只更新本 Phase 及列名文件。

## Implementation Closeout

`mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. The review confirmed the fixed safe RuntimeException boundary, propagation of a fatal `Error` found directly in the cleanup failure's suppressed list, source-lock release before N→N+1 detached restore, existing AC4/AC6/terminal/seal gates, immediate target close, and no filesystem/network I/O, executor task submission, or scheduler start on the statically traced constructor/restore/close path. No tests were added or run; this public method was not dynamically invoked, so actual round-trip and cleanup behavior remain unverified. Source files remain untracked, limiting baseline diff attribution.
