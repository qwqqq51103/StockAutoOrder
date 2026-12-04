---
name: java-swing-ui
description: 建立、修改或審查 StockMainAction Java Swing UI，並自動 discovery、離屏探索、解析度矩陣渲染、layout inspection、視覺檢查與最多三輪修正。
---

# Java Swing UI

這個 skill 用於 `StockMainAction` 的 `JFrame`、`JDialog`、`JPanel`、表格、圖表、表單、分割窗格、tab、theme 與 EDT 更新流程。

它的預設行為是 Autonomous Swing QA。使用者不需要指定要測哪個視窗、頁面、面板、流程或解析度；agent 必須從 source、Git diff、component tree 與 runtime reachability 自動找出範圍，再自行產生證據。

## Autonomous QA contract

任何 Swing UI 實作或 review，在完成前都必須嘗試執行：

```text
powershell -ExecutionPolicy Bypass -File skills/java-swing-ui/scripts/run_autonomous_swing_qa.ps1
```

這個入口不接受 JFrame、解析度或測試流程參數。它會自動：

1. 執行 `SwingUiDiscovery`，掃描 `JFrame`、`JDialog`、`JPanel`、`Window`、`Dialog`、`JTabbedPane`、`JSplitPane`、`CardLayout`、`main`、`invokeLater`、`setContentPane`、menu、toolbar、dialog 與 navigation 線索，產生 registry。
2. 執行 diff／untracked source impact analysis，依 parent／reference reachability 推導 `LOCAL`、`SHARED` 或 `GLOBAL` scope。UI token、theme、shared presentation helper 會擴大候選範圍。
3. 以 `SwingUiLauncher` 自動尋找 preview root。優先使用無參數、可安全建立的 top-level `JPanel`；正式 `JFrame`、`JDialog`、`MainView`、`ControlView`、交易命令面板與會啟動市場 runtime 的入口預設跳過，除非提供 `SwingUiPreviewProvider`。
4. 設定 `ui.preview=true`，只在 EDT 建立 component。不得呼叫 `StockMarketSimulation.main`、啟動模擬、連線、登入、持久化或真實交易流程。
5. 由 `SwingUiExplorer` 遞迴 component tree，切換所有可見 tab，遍歷 `CardLayout` card，將 `JSplitPane` 測在 20／50／80，檢查 table 的正常資料、空資料、選取與 scroll 狀態，辨識 input、button、menu、dialog trigger 與 dangerous action。`Delete`、`Save`、`Trade`、`Buy`、`Sell`、`Submit`、`Confirm` 及中文等價文字一律 `NEVER_CLICK`；未被明確標記為 preview-safe 的 dialog trigger 不會被觸發。
6. 由 `SwingScreenshotRenderer` 使用 `BufferedImage`、`Graphics2D` 與 `Component#printAll` 產生離屏 PNG。固定檢查 `1280x720`、`1366x768`、`1440x900`、`1920x1080`，並加入 component 的 minimum／preferred dimension；不得要求人類先輸入解析度。
7. 由 `SwingLayoutInspector` 檢查 zero／negative bounds、clipping、outside-parent、sibling overlap、可疑 geometry、table／viewport／splitter 結構與 stable component identity。`JLayeredPane`、popup、cell renderer、glass pane、viewport、overlay 與 LAF implementation 必須避免誤判。
8. 產生 `ui-manifest.json`、`ui-report.json`、`report.json` 與 `before`／`after` artifacts。第一次執行以 same-run initial pass 作 baseline，下一次執行自動使用上一輪 `after` 作 before，不 checkout 或破壞使用者工作樹。

Agent 必須真的使用圖片檢視工具讀取代表性 PNG，再判斷 layout、文字、留白、截斷、overflow、狀態與可讀性；不能只因檔案存在就宣稱 Visual QA 通過。

若發現可安全、明確且位於本次 scope 的問題，agent 可以修改程式並重新執行 runner，最多三輪。每輪都要重新 compile／test、重新渲染、重新讀圖，並保留 before／after 證據。跨 domain、跨 persistence、跨 contract 或無法確定 ownership 的問題只記錄 finding，不可自行擴大修正範圍。

詳細輸出契約見 [autonomous-qa.md](references/autonomous-qa.md)。

## Project baseline

修改正式 player-facing trading surface 前，先讀取：

- `UiTokens`：spacing、dimension、typography、semantic color 與 palette。
- `UiPresentationSupport`、`UiTableSupport`：共同 presentation policy。
- `UiThemeBootstrap`、`UiThemeManager`：FlatLaf／system-LAF lifecycle。
- `UiThread`、`UiUpdateCoordinator` 與既有 worker／generation guard：EDT 與生命週期。
- immutable query projection 與 command gateway：UI 不得成為第二個 domain owner。

相關規則：

- [autonomous-qa.md](references/autonomous-qa.md)：自動 discovery、launcher、artifact、修正迴圈與 safety policy。
- [design-system.md](references/design-system.md)：project token 與 visual hierarchy。
- [layout-rules.md](references/layout-rules.md)：layout、resize 與 legacy compatibility。
- [component-rules.md](references/component-rules.md)：form、button、table、tab、chart 與 state。
- [swing-best-practices.md](references/swing-best-practices.md)：EDT、worker、refresh 與 lifecycle。
- [flatlaf-guidelines.md](references/flatlaf-guidelines.md)：theme 與 UIManager。
- [visual-review.md](references/visual-review.md)：離屏與 native visual acceptance。
- [anti-patterns.md](references/anti-patterns.md)：severity 與 safe repair policy。

涉及 `MainView`、`ControlView`、formal trading、actor intelligence 或 Career/Sandbox 時，也要讀：

- `docs/gdd/08-desktop-ui-ux-information-architecture.md`
- `docs/ui/UI-SPEC.md`
- `docs/ui/DESIGN_SYSTEM_V1.md`

現況同時存在 modern formal surface 與大型 legacy surface。modern surface 是新實作的預設模式；legacy code 是 compatibility evidence，不代表要在本次任務全面重寫。

## StockMainAction formal preview adapter

這是本專案的 preview-only runtime boundary，供 Autonomous QA 進入 formal
trading surface；它不是另一套交易模型，也不取代 production composition：

- provider 位於 `StockMainAction/src/main/java/StockMainAction/devtools/uiqa/TradingSwingUiPreviewProvider.java`，並由 `META-INF/services/StockMainAction.devtools.uiqa.SwingUiPreviewProvider` 註冊。
- provider 以未啟動 scheduler 的 `GameSessionRuntime` 作為 generation／listener lifecycle anchor；不得呼叫 `startAutoPriceFluctuation()`，不得建立 `FileGameSaveRepository` 或 user-home save path。
- `FormalTradingQueryFacade.preview(...)` 只提供 immutable `FormalTradingWorkspaceView` fixture；`FormalTradingCommandGateway.preview(...)` 只寫入 `PreviewAction` recorder，BUY、SELL、CANCEL、SAVE、LOAD 不得進入撮合、帳務或持久化。
- fixture 是 deterministic、player-safe 的 formal projection，涵蓋市場摘要、五檔、持倉與未實現損益、委託 terminal state、成交、K 線、公開事件與匿名 participant activity；不提供 NPC private truth。現有正式 projection 沒有獨立 realized P/L 欄位，preview 不自行擴充 domain contract。
- `TradingDesktopPanel` 在 provider 中啟用 `enableSynchronousPreviewLayout()`；因 generic renderer 以 `setSize` 後遞迴 `doLayout()`，preview 只在 viewport transition 後有限次 reassert `JSplitPane` divider，正常 runtime 仍使用原本的 event-driven responsive layout。這是 offscreen renderer 的 project-specific lifecycle seam，不是通用 Swing 排版規則。
- provider root 為 `AutoCloseable`，必須在 close 時停止 `TradingDesktopPanel` timer／worker、移除 session listener，再關閉 runtime；新增 listener、timer 或 executor 時要同步補 close path。
- preview regression artifact 固定寫入 `StockMainAction/artifacts/ui-qa/run-NNN/`，重點檔案為 `ui-manifest.json`、`ui-report.json`、`report.json`、`before/` 與 `after/`；需要讀取實際 PNG，不得只以 PNG 存在判定通過。
- 每次 formal trading UI 變更仍從 `skills/java-swing-ui/scripts/run_autonomous_swing_qa.ps1` 進入，並保留 minimum／preferred 與 `1280x720`、`1366x768`、`1440x900`、`1920x1080` 矩陣。

## Create mode

1. 先讓 Autonomous QA 自動建立 baseline，並閱讀 discovery／affected scope。
2. 找最近的既有 screen/component，確認 owner、query projection、listener、worker/timer 與 layout hierarchy。
3. 先定義資訊優先級與 Career/Sandbox 邊界，再選 Swing component。
4. 新 layout 優先使用 `BorderLayout`、`GridBagLayout`、`BoxLayout`、`CardLayout`、`GridLayout` 與 adjustable `JSplitPane`；新程式不得使用 `null` layout 或 absolute coordinate。
5. 使用 project token 與 shared helper。固定尺寸只有在它代表 semantic minimum、field height、table row、sidebar floor 或明確的 preview constraint 時才保留。
6. query／command work 留在 EDT 外；component、model、chart dataset mutation 留在 EDT；refresh 必須有節流、generation guard 與 close path。
7. 執行 static checker、focused tests、compile 與 Autonomous QA；完成前讀 PNG 與 `report.json`。

## Review mode

審查時按以下順序：

1. 先看 `report.json` 的 scope、affected UI、safe roots、render count、inspector warnings、regression baseline 與 safety result。
2. 讀 `ui-manifest.json`，確認 stable name 是否足以定位主要區塊，且 Career 不會暴露 Sandbox/debug truth。
3. 讀至少一張 default resolution、一次 minimum/preferred、一次 state PNG；必要時比較 `before`／`after`。
4. 以 P0 Critical、P1 Major、P2 Minor、P3 Suggestion 分類 findings。
5. 只修本次 scope 內可證明的問題。每次修正後重新跑受影響測試與 Autonomous QA；最多三輪。
6. 若 native window 無法安全啟動或沒有原生控制能力，標記 `Native: NOT EXECUTED`，不能把離屏證據冒充 native acceptance。

## Non-negotiable boundaries

- Career UI 不得顯示 NPC Goal、Strategy、Belief、Memory、Relationship、private Portfolio 或 unsent Order。
- UI command 必須經既有 application/controller boundary；不得以 UI shortcut 直接操作 `OrderBook`、`AccountLedger`、`UserAccount` 或 NPC private state。
- 不可因為視覺檢查方便而啟動 production simulation、network、login、file persistence 或真實交易。
- Swing mutation、table model mutation 與 chart dataset mutation 必須在 EDT。
- `setLayout(null)`、新 code 的 `setBounds`、無限 refresh、無 close path 的 timer／listener 都是需要 review 的 anti-pattern。
- 不得把 colour 當成唯一語意；方向、狀態、嚴重度與 stale state 必須有文字、符號或 accessible description。
- 不得為了修一個面板而默默改變市場、帳務、撮合、策略或 persistence ownership。

## Static audit

Autonomous QA 之外，仍執行保守的 source checker：

```text
python skills/java-swing-ui/scripts/check_swing_ui.py StockMainAction/src/main/java/StockMainAction/view/trading/OrderEntryPanel.java
```

它提供 `setLayout(null)`、`setBounds`、fixed sizing、literal color/font、`sleep`、`invokeAndWait`、`setSize` 與 oversized class signals。signal 只是 evidence，不等於 defect；須以 runtime layout、component owner 與實際 call path 判斷。

## Completion report

完成回報必須只列實際執行過的項目：

```text
Swing UI Review
Changed: ...
Affected UI: ...
Discovery: candidates=... safeRoots=...
Rendered: ... PNGs across automatic resolution matrix
Layout Inspector: PASS / WARNING / FAIL (...)
Visual Review: PASS / WARNING / NOT EXECUTED
Regression: AVAILABLE / INITIAL BASELINE / NOT AVAILABLE
Native: EXECUTED / NOT EXECUTED
Compile: PASS / FAIL / NOT RUN
Tests: PASS / FAIL / NOT RUN
Repair loops: 0-3
Remaining issues: ...
```

不能證明的項目必須明確寫 `NOT EXECUTED` 或 `NOT AVAILABLE`，不能用「看起來應該可以」填補證據缺口。
