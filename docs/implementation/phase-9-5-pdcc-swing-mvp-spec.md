# Phase 9.5 — PDCC Swing MVP

Phase ID: 9.5  
Goal: 建立可由 MainView Tools menu 開啟的 read-only Project Development Control Center Swing MVP。  
Execution Path: STANDARD  
Architecture Decision: ADR-0002  
Phase Status: APPROVED FOR IMPLEMENTATION  

## In Scope

- 建立 `ProjectDevelopmentControlCenterWindow` Swing `JFrame`。
- 建立 Overview、Workflow、Phases、Acceptance Criteria、Review、Routing、Evidence 七個 read-only page。
- 將 Phase 9.4 Snapshot/ViewModel pipeline 接到 background refresh coordinator。
- 由 `ControlCenterLauncher` 管理同一 process 的 single-instance window。
- 在 MainView Tools menu 增加 PDCC entry，並由 bootstrap 明確注入 Project root。
- 新增 targeted unit/integration tests 與 verification evidence。

## Out of Scope

- Gameplay、StockMarketModel、OrderBook、AccountLedger、Kevin/P7-C1 行為。
- Workflow execution、Build/Test runner、Agent control、Retry、Git mutation。
- Global AGENTS、Global Skills、Agent TOML、Global config、default.rules。
- `implementer.toml`、custom model routing schema、auto polling、web/React/Electron UI。
- Phase 9.6 UX/runtime validation。

## Dependencies

- Phase 9.4 PDCC core 已完成。
- ADR-0002 — PDCC Read-only Boundary。
- Java 17、Swing、既有 Project build/test tooling。

## Affected Files

- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/view/`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/integration/`
- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/viewmodel/ProjectWorkflowViewModel.java`
- `StockMainAction/src/main/java/StockMainAction/view/MainView.java`
- `StockMainAction/src/main/java/StockMainAction/StockMarketSimulation.java`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/`

## Affected Modules

- PDCC workflow devtools ViewModel projection。
- PDCC workflow devtools integration。
- Swing devtool window entry point。

## Affected Contracts

- `ProjectWorkflowViewModel.Header` 增加 project/repository observation metadata。
- `ProjectWorkflowViewModel.Review` 增加 reviewer/executor/re-review display metadata。
- MainView 以 caller-injected Project root 呼叫 PDCC launcher。

## Implementer Boundary

Implementer 只能修改本 Phase 的 PDCC integration、PDCC view、必要 ViewModel display projection、MainView/bootstrap 的最小入口與 targeted tests/doc evidence。不得修改 gameplay 或既有 market/account truth，不得以 current working directory 猜測 Project root，不得把 Implementation Report 當作 Phase Specification，不得建立新的 routing schema。

## Acceptance Criteria

- [ ] AC-1 PDCC 以獨立 JFrame 開啟，default size 1600×900，minimum size 1280×720。
- [ ] AC-2 同一 process 內重複開啟 PDCC 不建立第二個 window，會 focus 現有 instance。
- [ ] AC-3 MainView Tools menu 只有必要 PDCC entry，且 gameplay 行為不變。
- [ ] AC-4 UI 只依賴 normalized Snapshot/ViewModel，不直接讀檔、parse 或執行 Git。
- [ ] AC-5 UI 不包含特定 P7/Project hardcode，Missing/Unknown/Pending 誠實顯示。
- [ ] AC-6 Overview 顯示 Project、branch、HEAD、path、Phase、stage/status、Dirty、Architecture、Implementation、Verification、Review、AC 與 recommendation。
- [ ] AC-7 Workflow 支援 Lightweight、Standard、Architecture path projection，並顯示 active path 與 current marker。
- [ ] AC-8 Phase page 顯示 scope、out of scope、Architecture Decision、Boundary、status、risk 與 rollback；缺少 spec 不 crash。
- [ ] AC-9 Acceptance Criteria 顯示 PASS、FAIL、BLOCKED、NOT VERIFIED 與 evidence；未知 total 不造假。
- [ ] AC-10 Review 未完成時 P0/P1 為 Unknown，不顯示零 findings。
- [ ] AC-11 Routing 分離 Preferred、Configured、Requested、Actual、Executor；無 live evidence 時 Actual 為 Unknown。
- [ ] AC-12 Evidence 顯示 provenance、parse status、verification status、timestamp 與安全 detail。
- [ ] AC-13 Refresh 只做 background read/parse/normalize/snapshot；重複 refresh 受阻擋。
- [ ] AC-14 Refresh 失敗保留 last good snapshot，並顯示 STALE。
- [ ] AC-15 Git unavailable 不得被渲染為 CLEAN；Dirty 狀態不是 Failed。
- [ ] AC-16 Swing component update 回到 EDT/UI executor；UI 不顯示 secret 或 raw credential。
- [ ] AC-17 不提供 workflow execution、Build/Test、Agent control 或 Git mutation。

## Test Strategy

- 先執行 Java 17 UTF-8 compile，再執行 PDCC UI/integration targeted tests。
- 保持 Phase 9.4 PDCC core 42 tests regression。
- 執行與 MainView entry 相關的 UI regression tests。
- Headless environment 使用 coordinator、registry、ViewModel 與 layout contract tests；真實 desktop display 留給後續 runtime validation。

## Risks

- Project root 若未由 bootstrap 明確注入，PDCC 必須維持 unavailable，不能猜測啟動目錄。
- 既有 working tree 可能 dirty 且 attribution uncertain。
- Live routing entitlement 與真實 desktop viewport 可能無法在 headless verification 中證實。

## Rollback

可只移除 MainView 的 PDCC menu entry、bootstrap injection、PDCC integration/view files 與本 Phase tests/docs；不得 reset、clean、checkout 或覆蓋其他 working-tree changes。Phase 9.4 core、P7-C1 與 gameplay 不在 rollback scope。

## Open Questions

None for implementation boundary. 真實 desktop resize/readability 與 live routing evidence 留作 residual verification risk，不改變本 Phase contract。

## Residual Risks

- Real desktop display、1920×1080 viewport 與 focus/restore 尚未在 headless test 驗證。
- Implementer Worker 若無 terminal result，依規範由 Main Agent fallback；不得把 fallback 誤報為 Worker execution。
