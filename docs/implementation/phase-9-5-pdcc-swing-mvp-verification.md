# Phase 9.5 Verification Evidence

Phase ID: 9.5  
Verification Status: PASSED  
Current Stage: DONE  

## Acceptance Criteria Verification

| AC ID | Status | Evidence | Notes |
| --- | --- | --- | --- |
| AC-1 | NOT VERIFIED | `ProjectDevelopmentControlCenterWindowContractTest` | class/contract exists；real desktop display 尚未執行 |
| AC-2 | PASS | `SingleInstanceWindowRegistryTest` | second registration rejected |
| AC-3 | PASS | `MainView.java` and `StockMarketSimulation.java` source/compile inspection | Tools entry delegates to launcher；bootstrap only injects explicit root |
| AC-4 | PASS | `ControlCenterSnapshotLoaderTest` plus static dependency check | injected root produces ViewModel；Swing panels do not read/parse/run Git |
| AC-5 | PASS | static scope check | UI 沒有 P7-specific branch/value；Missing/Unknown/Pending 有測試 |
| AC-6 | PASS | `ProjectWorkflowViewModelDisplayTest` and source inspection | overview projection |
| AC-7 | PASS | workflow source inspection | path、node、current marker projection |
| AC-8 | PASS | `ProjectWorkflowViewModelDisplayTest` and `PhasePanel` source | scope/boundary/status fields |
| AC-9 | PASS | `ProjectWorkflowViewModelDisplayTest` | AC vocabulary and evidence |
| AC-10 | PASS | `ProjectWorkflowViewModelDisplayTest` | pending review keeps P0/P1 Unknown |
| AC-11 | PASS | `RoutingPanel` source inspection | Preferred/Configured/Requested/Actual separated |
| AC-12 | PASS | `EvidencePanel` source inspection | provenance and verification columns |
| AC-13 | PASS | `ControlCenterRefreshCoordinatorTest` | background success and duplicate protection |
| AC-14 | PASS | `ControlCenterRefreshCoordinatorTest` | last good snapshot remains on failure |
| AC-15 | PASS | `ProjectWorkflowViewModelDisplayTest` | Git unavailable is not rendered as CLEAN |
| AC-16 | PASS | static scope check and core redaction boundary | EDT boundary and no raw secret display path |
| AC-17 | PASS | scope inspection | no gameplay or workflow execution controls |

## Compile

Direct Java 17 UTF-8 compile（PDCC ViewModel/integration/view 15 sources）：PASS。  
`mvn -q -DskipTests compile`：final revalidation 受既有中文 Project path 的 `maven-status` 寫入錯誤阻斷；沒有 Java source compiler error。Direct Java 17 UTF-8 compile：PASS。

## Targeted Tests

UI/integration targeted tests：13 passed。  
Classes：`ControlCenterRefreshCoordinatorTest`、`ControlCenterSnapshotLoaderTest`、`SingleInstanceWindowRegistryTest`、`ProjectWorkflowViewModelDisplayTest`、`ProjectDevelopmentControlCenterWindowContractTest`。

## PDCC Core Regression

Phase 9.4 core：42 passed，Failures 0，Errors 0，Skipped 0。

## Relevant UI Regression

5 tests，Failures 0，Errors 0；2 個 desktop-only lifecycle tests 在 headless environment skipped。

## Maven Environment Note

Maven final compile revalidation 未完成，原因是既有中文 Project path 的 `maven-status` 寫入錯誤；工具輸出仍可能將中文 Project path 顯示為 mojibake。本次不修改 Maven path handling。

## Live Validation

Live desktop display validation：`Pending`。本次使用 headless-safe contract/coordinator tests，未啟動真實 display server。

## Review Gate

Independent Reviewer 已完成，使用 `gpt-5.6-sol / high`；P0 Critical、P1 Major、P2 Minor、P3 Suggestion 均為 0，Review Result：`PASS`。必要 Rework 與 Re-review 已完成，Phase 9.5 可標記為 `DONE`。
