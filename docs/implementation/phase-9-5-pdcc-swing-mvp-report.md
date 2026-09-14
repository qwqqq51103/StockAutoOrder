# Phase 9.5 — PDCC Swing MVP

Phase ID: 9.5  
Current Stage: DONE  
Implementation Status: PASSED  
Execution Path: STANDARD  
Architecture Decision Reference: ADR-0002  
Review Status: COMPLETED  

## Scope

本 Phase 將 Phase 9.4 的 immutable PDCC core 接到可開啟的 Swing `Project Development Control Center`。UI 只接收 `ProjectWorkflowViewModel`，不取得 gameplay runtime authority，也不執行 workflow mutation。

## Files Added

- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/integration/ControlCenterSnapshotLoader.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/integration/ControlCenterRefreshCoordinator.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/integration/ControlCenterLauncher.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/integration/SingleInstanceWindowRegistry.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/ProjectDevelopmentControlCenterWindow.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/ViewPanelSupport.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/StatusBadge.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/OverviewPanel.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/WorkflowPanel.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/PhasePanel.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/AcceptanceCriteriaPanel.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/ReviewPanel.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/RoutingPanel.java`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/EvidencePanel.java`
- `docs/implementation/phase-9-5-pdcc-swing-mvp-spec.md`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/integration/ControlCenterRefreshCoordinatorTest.java`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/integration/ControlCenterSnapshotLoaderTest.java`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/integration/SingleInstanceWindowRegistryTest.java`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/view/PdccTestFixtures.java`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/view/ProjectWorkflowViewModelDisplayTest.java`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/view/ProjectDevelopmentControlCenterWindowContractTest.java`
- `StockMainAction/src/test/java/StockMainAction/StockMarketSimulationProjectRootTest.java`
- `docs/implementation/phase-9-5-pdcc-swing-mvp-report.md`
- `docs/implementation/phase-9-5-pdcc-swing-mvp-verification.md`
- `docs/implementation/phase-9-5-pdcc-swing-mvp-build.md`
- `docs/implementation/phase-9-5-pdcc-swing-mvp-review.md`

## Files Modified

- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/viewmodel/ProjectWorkflowViewModel.java`
  - 擴充 header 的 project path、branch、HEAD、dirty counts、attribution 與 snapshot time。
  - 擴充 Review projection 的 role、executor 與 re-review state；保留既有短建構子相容性。
- `StockMainAction/src/main/java/StockMainAction/view/MainView.java`
  - 保留原有 menu 行為，新增一個 `Project Development Control Center` Tools entry。
  - 由 caller 注入 PDCC Project root；未注入時只顯示明確 warning。
- `StockMainAction/src/main/java/StockMainAction/StockMarketSimulation.java`
  - 將 application bootstrap 的 project root 傳入 `MainView`。
  - 只接受 `pdcc.project.root` 明確設定且指向既有 directory；未設定或無效時維持 unavailable，不猜測 launch directory。

## Window Architecture

`ProjectDevelopmentControlCenterWindow` 是獨立 `JFrame`，default size 為 `1600 × 900`，minimum size 為 `1280 × 720`。它繼承呼叫端當下的 LookAndFeel，不呼叫 `FlatDarkLaf.setup()`、`FlatLightLaf.setup()` 或 `UIManager.setLookAndFeel(...)`。

Window shell 包含 Header、固定約 200 px 的 Sidebar、CardLayout content 與 Status Bar。必要頁面為 Overview、Workflow、Phases、Acceptance Criteria、Review、Routing、Evidence；沒有 fake Architecture／Agents／Rules page。

## MainView Integration

MainView 只保留 `Tools → Project Development Control Center → ControlCenterLauncher.open(...)` 入口。PDCC window 的建立、single-instance registry、snapshot loader 與 refresh lifecycle 均位於 devtools integration，不塞入 MainView menu system。

## Navigation

Sidebar 使用文字按鈕與 CardLayout。每個 page 都是既有 ViewModel 的 read-only projection；沒有 Build、Test、Retry Agent、workflow execution 或 Git mutation controls。

## Overview

Overview 顯示 Project、完整 path、branch、HEAD、DIRTY/CLEAN、tracked/untracked count、attribution、Execution Path、Phase、current stage/status、Architecture Gate、Implementation、Verification、Review、P0/P1、Acceptance summary、warning 與 next recommendation。Dirty repository 不會被渲染為 Failed。

## Workflow

WorkflowPanel 顯示 snapshot 的 workflow nodes、stage、lifecycle status、executor、evidence count、routing summary 與 `YOU ARE HERE`。active Execution Path 由 ViewModel 提供；沒有針對特定 P7 或特定 Project 寫分支。

## Phase

PhasePanel 顯示 Phase ID、title、goal、execution path、artifact/status、Architecture Decision reference、scope、out of scope、affected files/modules/contracts、Implementer Boundary、dependencies、Acceptance Criteria、Test Strategy、risks、rollback、residual risks、open questions 與 reviewer status。Phase artifact missing 時顯示 `Scope cannot be fully verified.`，不會 crash。

## Acceptance Criteria

AcceptanceCriteriaPanel 逐項顯示 AC ID、description、PASS/FAIL/BLOCKED/NOT VERIFIED、evidence、last verification 與 reason。沒有 total 時顯示 `Total: Unknown`，不建立虛構 denominator。

## Review

ReviewPanel 顯示 required、reviewer role、executor、status、last attempt、re-review state 與 P0–P3。Review 尚未完成時 P0/P1 會保持 `Unknown`，並顯示 `Blocking findings unknown`；不把沒有 evidence 的結果渲染成零。

## Routing

RoutingPanel 保留 Preferred、Configured、Requested、Actual、Executor、Status 的分離。沒有 live evidence 時 Actual 為 `Unknown`。本 Phase 不建立 `implementer.toml` 或 custom routing schema。

Implementer execution record：曾嘗試一次 `Sol Medium Worker`，但 Worker 沒有 terminal result，因此依規範由 Main Agent fallback；fallback 的實際 Main Agent configuration 為 `gpt-5.6-luna / max`。本文件不把 fallback 重新宣稱為 Sol Medium，並將它視為已知 operational exception。

## Evidence

EvidencePanel 使用 JTable 顯示 Type、Source、Path、Provenance、Parse Status、Verification、Timestamp，並提供 read-only detail pane。只顯示 normalized/redacted evidence，不 dump raw config 或 secret。

## Refresh Lifecycle

`ControlCenterRefreshCoordinator` 使用 daemon single-thread background executor。Refresh 會執行一次 read、parse、normalize、snapshot build 與 ViewModel projection；同一時間的 duplicate refresh 會被拒絕。結果透過 UI executor 發布，window 只在 UI callback 更新 Swing component。

## Stale Snapshot Behavior

若最新 refresh 失敗，last good ViewModel 保留在畫面，同時顯示 `STALE — Refresh failed`。若尚未有任何成功 snapshot，顯示無 snapshot 的 error/loading state；不把錯誤 stack trace 當主要畫面。

## Threading / EDT

Git process、file reading、Markdown/TOML parsing、Evidence normalization 與 Snapshot build 均由 loader 在 background refresh 執行。Swing panel 與 header update 經由 UI executor；production launcher 使用 `SwingUtilities.invokeLater`。

## Single-instance

`ControlCenterLauncher` 以 process-level `SingleInstanceWindowRegistry` 管理 window。再次開啟會 restore minimized window、toFront、requestFocus，不建立第二個 JFrame。registry state 另有 headless unit test。

## Security

PDCC 不讀取未註冊檔案，不提供 mutation command，不顯示 API key、password、token、credential 或 private key。核心 reader/parser/normalizer 的 secret-safe 行為在 UI detail pane 之外仍保持不變。

## Compile

- `javac --release 17 -encoding UTF-8`（PDCC ViewModel/integration/view 15 sources）：PASS。
- `mvn -q -DskipTests compile`：final revalidation 受既有中文 Project path 的 `maven-status` 寫入錯誤阻斷；沒有出現 Java source compiler error。本次未修改 Maven 或 Project path。
- Maven output 仍可能以 mojibake 顯示中文路徑；本次沒有修改 Maven 或處理該既有 environment limitation。

## Tests

- PDCC UI/integration targeted：13 tests，Failures 0，Errors 0，Skipped 0；以 Java 17 direct JUnit harness 執行，包含更新後的 loader test。
- Phase 9.4 PDCC core regression：42 tests，Failures 0，Errors 0，Skipped 0。
- Relevant UI regression：5 tests，Failures 0，Errors 0；2 個 desktop-only lifecycle tests 在 headless test environment 依既有 Assume 規則 skipped。
- Static scope check：Swing panels 未引用 parser/adapter/reader；未發現 P7 hardcode、LAF reset 或 mutation runner。

## Maven

Final Maven compile revalidation 未完成，原因是既有中文 Project path 的 `maven-status` 寫入錯誤；direct Java 17 compile 與 direct targeted tests 均通過。既有中文 path 顯示問題仍存在於工具輸出，本次沒有修改 Maven、Project path 或進行 workaround。

## Reviewer

Independent Reviewer：已完成。Global reviewer 以 `gpt-5.6-sol / high` 執行，Review Result 為 `PASS`；P0/P1/P2/P3 均為 0，且已完成必要 Rework 與 Re-review。

## Findings

初次 Review 的 F-01、F-02、F-03 與後續 P95-RR-001、evidence mapping 問題均已修正；最後 Review 結果為 P0/P1/P2/P3 全部 0。

## Definition of Done

- Acceptance Criteria 已逐項記錄結果；AC-1 的 real desktop display 仍明確標示為未驗證。
- 必要 compile、targeted test、PDCC core regression 與 relevant UI regression 已完成，未驗證事項與原因已記錄。
- Git Diff attribution 受既有 dirty working tree 限制，但本 Phase 未進行 destructive Git 操作或覆蓋既有變更。
- Reviewer 已完成，Review Gate 為 `PASS`，沒有未解決 P0/P1。
- 必要 Re-review 已完成。
- Residual Risk、Rollback 與 Follow-up 已記錄。

## Residual Risks

- 真實 desktop display、1920 × 1080 viewport、resize/readability 尚未在本次 headless verification 中手動確認。
- `pdcc.project.root` 未設定或無效時 PDCC 不會自動開啟有效 Project；application bootstrap 必須明確設定 property。
- Worker 沒有 terminal result，故 Implementer routing 仍是 Main Agent fallback exception。
- global runtime live entitlement/routing 未由本次 UI compile/test 驗證；Routing page 會保持 Unknown，直到有 live evidence。
- Project working tree 原有大量未提交變更；本 Phase 未整理、覆蓋或重置它們。

## Phase 9.6 Recommendation

本 Phase 完成後停止，不自動進入 Phase 9.6。後續 Phase 9.6 才進行真實畫面、resize、readability、refresh/error state 與 actual Project data 的 UX/runtime validation。
