# Phase 9.6 — PDCC Runtime / UX Validation

Phase ID: 9.6  
Execution Path: Lightweight / Validation Path  
Baseline: Phase 9.5 = `DONE`；Review Gate = `PASS`；P0/P1/P2/P3 = `0/0/0/0`  
Architecture: ADR-0002  
Current Stage: VALIDATION BLOCKED — VISUAL EVIDENCE PENDING  
Product Code Change: NONE  

## 1. Runtime Environment

- OS：Windows。
- Java：17.0.12 LTS。
- UI：Java Swing，DeskApp entry 為 `StockMainAction.StockMarketSimulation`。
- Project root：`C:\Users\chiat\Desktop\自動掛單版本`。
- Project root 透過 `-Dpdcc.project.root` 明確傳入，未使用 `user.dir` fallback。
- `start-game.cmd` 會先執行 Maven；因既有中文 Project path／`maven-status` 寫入限制，本次未修改 Maven，改以既有 compiled classes 與 runtime libraries 啟動，符合 Phase 9.6 的 environment limitation 要求。

## 2. Project Evidence

本次唯讀 Git evidence：

| 項目 | 結果 |
| --- | --- |
| Branch | `codex/phase2b2-goal-aware-tactical-strategy` |
| HEAD | `f4c906083f5d63e7a952abf9c59eb404ea7e5bd6` |
| Git available | `true` |
| Working tree | `DIRTY` |
| Changed entries | `80` |
| Tracked changed entries | `17` |
| Untracked entries | `63` |
| Tracked files | `315` |

Phase 9.5 report 提供的真實 Project evidence contract 為 Project、path、branch、HEAD、dirty counts、Phase 9.5、Execution Path、Review 與 Routing projection；本 Phase 未取得 PDCC 畫面，故不能宣稱這些欄位已在 production UI 正確呈現。

## 2.1 Project Root

`C:\Users\chiat\Desktop\自動掛單版本`

此 root 由 runtime 啟動參數明確提供；未使用 `user.dir` fallback，也未修改 Phase 9.5 的安全規則。

## 3. Launch Result

使用明確 Project root 啟動 DeskApp 後，Java process 可啟動並進入 simulation loop；process metadata 顯示 responding 與 native window handle。之後為避免留下 simulation process，已停止本次啟動。

停止 foreground launch 後，環境仍顯示兩個沒有 GUI handle 的 Java process；目前權限無法取得其 command line／parent attribution（CIM／tasklist 回報 Access Denied），因此沒有擅自終止未知 process。它們不構成 PDCC window 或 Visual Evidence。

`Tools → Project Development Control Center` 的實際點擊與 PDCC window screenshot 無法完成，原因是本環境的 Computer Use runtime 回報 `apps: []`，且實際可用 API 沒有 native app/window selection 或 screenshot capability。

結論：

- DeskApp process launch：`PARTIAL — process-level evidence`。
- PDCC launch：`NOT VERIFIED`。
- 沒有 startup exception 的可見畫面 evidence。

## 4. AC-1 Result — Real Desktop Display

`NOT VERIFIED — Visual Evidence Pending / Manual`

Phase 9.5 的 contract test 已確認 JFrame、title、size 與 minimum size；本 Phase 未取得真實 desktop screenshot，因此不關閉 AC-1 為 PASS 或 FAIL。

## 5. Window Result

| Check | Result |
| --- | --- |
| JFrame visible | Not Verified |
| Blank content | Not Verified |
| Window title | Not Verified |
| Default geometry | Not Verified visually；contract baseline 1600×900 |
| Minimum geometry | Not Verified visually；contract baseline 1280×720 |
| Application LAF inheritance | Not Verified visually |

## 6. Viewport Validation

以下項目均需要人工 screenshot／畫面操作，本環境無法取得可靠 Visual Evidence：

| Viewport | Result |
| --- | --- |
| 1600×900 | `Visual Evidence Pending / Manual` |
| 1920×1080 | `Visual Evidence Pending / Manual` |
| 1280×720 | `Visual Evidence Pending / Manual` |
| 1366×768 | `Visual Evidence Pending / Manual` |
| 2560×1440 | Not required；未執行 |

未能驗證 Header、Sidebar、Overview density、Workflow hierarchy、table readability、line wrapping、detail pane 或 status bar 在上述 viewport 的實際表現。

### 1600×900

`Visual Evidence Pending / Manual`。未能人工確認 default geometry、Overview summary、Architecture Gate、Review、P0/P1、Next Action 與 status bar 的實際可讀性。

### 1920×1080

`Visual Evidence Pending / Manual`。未能人工確認 information density、excessive whitespace、card widths、tables、line wrapping、evidence detail area 與 workflow hierarchy。

### 1280×720

`Visual Evidence Pending / Manual`。未能人工確認 current stage、Architecture Gate、Review、P0/P1、Sidebar、scroll、buttons、labels 與 JTable 是否仍可操作。

## 7. Resize

`Visual Evidence Pending / Manual`。

未能確認 clipped current stage、invisible navigation、overlap、collapsed panel、JTable 可用性、horizontal overflow 或 status bar 位置。

## 8. Overview Five-second Test

`Not Performed — no targetable PDCC window`。

無法在五秒內以人工畫面確認 Project、branch、Current Phase、Execution Path、Current Stage、Architecture Gate、Implementation、Verification、Review、P0/P1 與 Next Action 是否可理解。

## 9. Page UX

下列頁面均已有 Phase 9.5 contract／targeted test coverage，但本次實際畫面檢查為 `Visual Evidence Pending / Manual`：

- Overview
- Workflow
- Phases
- Acceptance Criteria
- Review
- Routing
- Evidence

未發現可由 source／test 證據直接判定的 UX-BLOCKER 或 UX-MAJOR；這不等同於真實畫面 PASS。

### Workflow UX

`Visual Evidence Pending / Manual`。未能確認 `YOU ARE HERE`、Architecture path 與 current node 的視覺權重。

### Phase UX

`Visual Evidence Pending / Manual`。未能確認 In Scope、Out of Scope、Dependencies、Risks、Rollback、Open Questions 是否避免形成文字牆。

### Acceptance Criteria UX

`Visual Evidence Pending / Manual`。未能確認 PASS、FAIL、BLOCKED、NOT VERIFIED 是否不只依靠顏色且能清楚區分。

## 10. Real Project Data / Dirty Repository UX

CLI evidence 確認 working tree 為 `DIRTY`，且存在 tracked／untracked counts。Phase 9.5 implementation 已定義 dirty repository 不得渲染為 `FAILED`，並修正 Git unavailable 不渲染為 `CLEAN`。

PDCC 實際畫面中的 `DIRTY`、`Tracked`、`Untracked`、`Attribution` 是否清楚，仍為 `Not Verified`。

## 11. Review UX

Phase 9.5 Review artifact 顯示：

- Review Status：`COMPLETED`
- Review Result：`PASS`
- P0/P1/P2/P3：`0/0/0/0`

本次未能實際確認 Review page 的 completed severity summary，以及沒有 review evidence 時的 `NOT REVIEWED`／`Unknown` 狀態視覺辨識。

## 12. Routing UX

Phase 9.5 已保留 Preferred、Configured、Requested、Actual、Executor、Status 的分離。Implementer 的實際紀錄仍為：Sol Medium Worker 無 terminal result，Main Agent fallback；不能把 fallback 誤顯示為 Sol Medium succeeded。

本次未能檢查 Routing table 在 1280×720 的 column overflow、Actual、Executor 與 Status 可見性。

## 13. Evidence UX

Phase 9.5 已建立 provenance、parse status、verification status、timestamp 與 redacted detail projection。

本次未能人工檢查 row density、selection、detail pane、long path、Current／Historical／Pending／Superseded 辨識，亦未取得 screenshot。沒有進行 raw TOML、stack trace 或 credential 顯示操作。

## 14. Refresh / Duplicate Refresh

`Not Performed — no targetable PDCC window`。

Phase 9.5 targeted tests 已驗證 background refresh、duplicate protection 與 last-good preservation；本 Phase 未能以實際按鈕驗證 UI responsiveness、timestamp update 或 duplicate click 行為。

### Refresh

`Visual Evidence Pending / Manual`。

### Duplicate Refresh

`Visual Evidence Pending / Manual`。

## 15. Refresh Failure / STALE

`Not Performed — no targetable PDCC window`。

Phase 9.5 contract 為 refresh failure 保留 last-good snapshot 並顯示 `STALE — Refresh failed`。本 Phase 未以 invalid artifact、unavailable root 或 controlled loader failure 觸發真實 UI，故不能宣稱 STALE banner 或 initial-load error state 已通過視覺驗證。

### STALE

`Visual Evidence Pending / Manual`。

### Initial-load Failure

`Visual Evidence Pending / Manual`；未能確認 `No workflow snapshot available.` 與 retryable Refresh 的實際顯示。

## 16. Single-instance / Window Lifecycle

以下項目均為 `Visual Evidence Pending / Manual`：

- Tools → PDCC → Tools → PDCC
- Open → minimize → Tools → PDCC → restore
- Open → close → Tools → PDCC → reopen
- focus／toFront
- 不永久搶占 MainView focus
- 關閉 PDCC 不關閉 MainView

Phase 9.5 的 process-level registry unit test 已通過，但本次未完成 native window 操作。

### Single-instance

`Visual Evidence Pending / Manual`。

### Minimize / Restore

`Visual Evidence Pending / Manual`。

### Close / Reopen

`Visual Evidence Pending / Manual`。

## 17. Unicode / Long Path / LAF

| Check | Result |
| --- | --- |
| Project path `自動掛單版本` 可被 process 使用 | Process-level evidence；UI 未驗證 |
| PDCC path 無 mojibake | Not Verified |
| Long path 不撐爆 layout | Not Verified |
| PDCC 繼承 DeskApp LAF | Not Verified visually；source contract exists |
| 不重設整體 LAF | Phase 9.5 static/source evidence PASS |

Maven／console output 的既有 mojibake 不在本 Phase 修正範圍內，也不能用它推論 PDCC UI 的實際 Unicode rendering。

### Unicode / Long Path

`Visual Evidence Pending / Manual`。未能確認 `自動掛單版本`、中文 doc path、tooltip 與 long path 的實際 layout 行為。

### LAF

`Visual Evidence Pending / Manual`。Phase 9.5 source evidence 顯示 PDCC 不重設 LAF；本次未能以真實視窗確認 theme flash 或 MainView theme change。

## 18. UX Findings

目前沒有足夠 Visual Evidence 可分類 `UX-BLOCKER`、`UX-MAJOR`、`UX-MINOR` 或 `POLISH`。

Environment finding：

- `VALIDATION-BLOCKER`：本環境的 Computer Use native app/window/screenshot capability 不可用；`cua.getState()` 只回報 browser，apps 為空，且 `getApp/listApps` 在實際 runtime 不存在。

這是 validation environment limitation，不是已證實的 PDCC product UX defect。

## 19. Fixes Applied

本 Phase 沒有 code change，原因是未取得足夠證據判定 UX defect，且避免以猜測進行 UI redesign。

沒有修改：

- PDCC core、Parser、Artifact Registry
- workflow semantics 或 ADR-0002
- gameplay、P7-C1、OrderBook、AccountLedger、StockMarketModel behavior
- Global AGENTS、Skills、Agent TOML、default.rules
- `implementer.toml` 或 custom routing schema

## 20. Compile / Tests

因本 Phase 沒有 code change，不重新執行完整 Phase 9.5 tests。沿用 Phase 9.5 baseline：

- Direct Java 17 compile：PASS
- Phase 9.5 targeted：13 tests，Failures 0，Errors 0
- Phase 9.4 PDCC core regression：42 tests，全部通過
- Relevant UI regression：5 tests，Failures/Errors 0；2 個 desktop-only tests skipped

本 Phase 的新增 runtime evidence 僅為 process-level launch；未將 Maven 中文 path limitation 誤記為 source failure。

## 21. Reviewer

未啟動 Reviewer。依 Phase 9.6 規格，本次沒有 code change、threading fix、truth rendering fix 或 UX-BLOCKER／UX-MAJOR fix，不強制 spawn Reviewer。

## 22. Residual Risks

- AC-1 real desktop display 尚未關閉為 PASS／FAIL。
- 1600×900、1920×1080、1280×720 與 resize matrix 尚無 screenshot evidence。
- Overview five-second test 尚未執行。
- 七個頁面的真實 readability、scroll、table、path 與 status hierarchy 尚未確認。
- Refresh、duplicate refresh、STALE、initial-load failure 尚未在 UI 操作中驗證。
- Single-instance、minimize／restore、close／reopen、focus／toFront 尚未實測。
- Unicode／中文 long path 的 PDCC rendering 尚未確認。
- Live model entitlement／routing 仍維持 Unknown／Pending 語意。
- Project working tree 原有 80 個 dirty entries，attribution 仍有限。
- Environment 仍有無法辨識 owner 的 background Java process；未進行未授權終止。
- Maven 中文 Project path environment limitation 仍存在；本 Phase 未處理。

## 23. Final Recommendation

`PDCC MVP READY WITH MINOR FOLLOW-UP`

理由：Phase 9.5 core、contract、targeted tests 與 independent Review 均已通過，本 Phase 未發現可證實的 product UX defect，也沒有 code rework；但在正式宣稱 real desktop UX 完成前，仍必須由具備 native Windows screenshot／window automation 的環境人工完成上述 Visual Evidence checklist。

## 24. Stop Condition

Phase 9.6 已停止於 validation checkpoint，不自動開始 Phase 9.7 或任何新功能。沒有修改 Global、gameplay、P7-C1 或 Phase 9.5 baseline。
