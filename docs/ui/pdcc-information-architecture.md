# Project Development Control Center

## Phase 9.2 — Information Architecture

- **Phase**：Phase 9.2
- **狀態**：Design checkpoint materialized；尚未進入 Phase 9.3
- **產品名稱**：Project Development Control Center（PDCC）
- **視窗整合**：獨立 read-only Swing JFrame
- **主要入口**：既有 MainView 的 Tools → Project Development Control Center
- **Architecture Gate**：Conditionally Accepted
- **ADR Required**：Yes；本文件只保留 draft decision，不 materialize ADR
- **PDCC Implementation**：尚未開始

本文件是 Phase 9.2 的 Information Architecture（IA）決策。它定義
PDCC 如何投影目前 Project 的 development workflow、phase、evidence 與
review 狀態，不代表已建立 Java UI、parser、adapter 或 data source。

## 1. Scope 與 Non-goals

### Scope

本 Phase 只定義：

- PDCC 的 page hierarchy、navigation 與 information priority。
- Overview、Workflow、Phase、Acceptance Criteria、Routing、Evidence 的
  read-only information model。
- P7-C1 在 UI 上的明確呈現方式。
- status、provenance、missing/error 與 dirty working tree 的語意。
- 1920×1080 與最小 1280×720 viewport 下的 responsive strategy。
- 後續 Phase 9.3 可實作的 view model / parser boundary 前置約束。

### Non-goals

PDCC 不在本 Phase 變成：

- Workflow Engine。
- Agent Manager 或 interactive Agent control panel。
- Build/Test runner、Debugger 或 log console。
- MapleStory gameplay dashboard、trading dashboard 或 runtime control panel。
- 會觸發 implementation、build、test、deploy、reset 或其他 command 的工具。

本 Phase 不修改 Java source、tests、MainView、ControlView、Tools menu、
Project config、Global files、P7-C1 domain implementation 或 working tree
中的既有變更。

## 2. Phase 9.1 Baseline

Phase 9.1 已確認：

| 項目 | 決策 |
| --- | --- |
| Integration | Same DeskApp / separate read-only Swing JFrame |
| Entry | 既有 MainView 的 Tools menu |
| Architecture Gate | Conditionally Accepted |
| ADR | Required；尚未 materialize |
| Implementation | 尚未開始 |

Phase 9.2 延續上述 boundary。PDCC 的 UI 只讀取 development artifacts，
不把 workflow 的 execution authority 帶進 Project runtime。

## 3. Product Definition

PDCC 是一個 read-only Development Workflow Visualizer / Control Plane。
它把 Project、Phase、Architecture Decision、Acceptance Criteria、routing
與 evidence 組成一個能被快速讀懂的 current-state projection。

PDCC 必須在使用者打開 Overview 後約五秒內回答：

1. 目前是哪個 Project？
2. 目前在哪個 branch / HEAD？
3. 目前採用哪條 workflow path？
4. 目前停在哪個 stage？
5. Architecture Gate 是什麼狀態？
6. Implementation 是否完成？
7. Build / Test 是否已驗證？
8. Acceptance Criteria 完成到哪裡？
9. 是否有 P0 / P1？
10. Reviewer 是誰、是否完成？
11. 下一個建議 action 是什麼？

「下一個建議 action」只提供 read-only recommendation，不直接執行 action。

## 4. Evidence Baseline

以下是目前已盤點、供 PDCC wireframe 投影的 reference dataset。它們是
UI design 的 evidence，不是本文件新增的 Project state：

| 欄位 | Reference value |
| --- | --- |
| Project | 自動掛單版本 |
| Branch | codex/phase2b2-goal-aware-tactical-strategy |
| HEAD | f4c9060 |
| Working tree | Dirty |
| Git changes | 44 entries：14 tracked/index、30 untracked |
| Current Phase | P7-C1 — Kevin Goal-aware Tactical Strategy Refinement |
| Workflow path | Architecture |
| Architecture Gate | Conditionally Accepted |
| Planner Gate | Conditionally Approved |
| Implementation | Halted — Incomplete |
| Verification | Blocked |
| Reviewer | Pending |
| P0/P1 | Unknown / Not Reviewed；不得顯示為 0 |

P7 的 source artifact、worker terminal result 與部分 ADR evidence 可能缺失。
PDCC 必須依 provenance 與 verification semantics 呈現，不能用推測值補齊。

## 5. IA Principles

### 5.1 Current state 優先

Overview 預設顯示 current state、active path、current stage、gate 與
blocker。Historical artifact 只在 evidence context 顯示，不能覆蓋 Current。

### 5.2 Workflow 是主導航，不是 command runner

Workflow page 只呈現 state transition、role、evidence 與 gate。任何 node
都不具備執行 Agent、build、test、rework 或 deploy 的 UI action。

### 5.3 Status 與 evidence 分離

Passed、Done、Verified 只能由可定位 evidence 支持。Pending、Blocked、
Incomplete、Unknown 不得被視為通過。

### 5.4 Role、Executor、Model Routing 分離

- **Role**：Architect、Planner、Implementer、Reviewer。
- **Executor**：實際執行者，例如 Main Agent 或 Built-in Worker。
- **Routing**：Preferred、Configured、Requested、Actual model/effort。

PDCC 不以 role 名稱推測 executor，也不以 configured routing 推測 actual
execution。

### 5.5 Missing 是產品狀態

缺少 ADR、Phase Specification、terminal result、test report 或 reviewer
result 時，要顯示明確的 Missing、Pending、Unknown 或 Not Available。空白
欄位不是成功。

### 5.6 Dirty 不是 Error

Working tree dirty 代表存在未提交變更，不等於 workflow failed。PDCC 顯示
Dirty、tracked/untracked 數量與 attribution uncertainty；不擅自把變更歸因
給目前 Phase。

### 5.7 P0/P1 未審查不可偽裝成零

沒有獨立 Reviewer result 時，Review status 為 NOT REVIEWED，P0/P1 為
Unknown。只有 reviewer evidence 明確記錄 zero findings 時才顯示 0。

## 6. Global Shell

PDCC 採固定 shell + 可切換 content：

~~~text
+--------------------------------------------------------------------------+
| Header：Project / branch / path / phase / current stage / dirty           |
+----------------------+---------------------------------------------------+
| Sidebar 180–220 px   | Content area                                      |
|                      |                                                   |
| P0 Overview          | page-specific read-only projection               |
| P0 Workflow          |                                                   |
| P1 Phases            |                                                   |
| P1 Acceptance        |                                                   |
| P1 Review            |                                                   |
| P1 Routing           |                                                   |
| P1 Evidence          |                                                   |
| P2 Architecture      |                                                   |
| P2 Agents            |                                                   |
| P2 Timeline          |                                                   |
| P2 Rules             |                                                   |
+----------------------+---------------------------------------------------+
| Status bar：read-only / provenance / refresh timestamp / data warnings   |
+--------------------------------------------------------------------------+
~~~

### Shell priority

- Header 固定；Project、current path、phase、status 永遠可見。
- Sidebar 建議寬度 200 px，允許範圍 180–220 px。
- P0/P1 banner 若存在，固定在 content 上方，不因 scroll 消失。
- Status bar 顯示 read-only、資料新鮮度與 warning，不顯示可執行 command。
- Content 使用 CardLayout 觀念切換 page；細節區可使用 split pane 與
  JScrollPane。

## 7. Navigation Structure

### MVP navigation

| Priority | Page | 主要問題 | 首要內容 |
| --- | --- | --- | --- |
| P0 | Overview | 現在發生什麼？ | project header、workflow、health、next action |
| P0 | Workflow | 流程走到哪裡？ | active path、stage、gate、transition |
| P1 | Phases | 這個 Phase 的 contract 是什麼？ | scope、ADR、AC、boundary、risk |
| P1 | Acceptance Criteria | 驗收完成到哪裡？ | grouped AC、evidence、verification |
| P1 | Review | 是否能 Done？ | review state、severity、re-review |
| P1 | Routing | 誰實際執行、routing 是否有效？ | role/executor/configured/actual |
| P1 | Evidence | 結論依據在哪裡？ | source、provenance、parse/verify |

### Secondary navigation

| Priority | Page | MVP 行為 |
| --- | --- | --- |
| P2 | Architecture | 顯示 ADR、boundary、constraint summary；細節可延後 |
| P2 | Agents | 顯示 role 狀態與 executor evidence，不提供 control |
| P2 | Timeline | 顯示事件與 timestamp，不重建不存在的歷史 |
| P2 | Rules | 顯示 Global/Project rule provenance，不編輯規則 |

Architecture 與 Review 在 MVP 可以先以 Overview summary card 呈現，但
navigation contract 仍保留獨立 page，避免之後把 summary 變成唯一真相。

## 8. Page Information Architecture

### 8.1 Overview

順序固定為：

1. Project header summary：Project、branch、HEAD、working tree、attribution。
2. Current workflow card：所有 stage、current marker 與 state。
3. Health / gate cards：Architecture Gate、AC、Build/Test、Review、P0/P1。
4. Next Recommended Action：只讀文字 recommendation。
5. Evidence freshness / warnings：missing、pending、historical、parse error。

P7 Overview 的 current card：

~~~text
Architect       ✓ Passed / evidence available
Planner         ✓ Conditionally Approved
Implementation  ⚠ Halted — Incomplete     ← YOU ARE HERE
Verification    ○ Blocked
Reviewer        ○ Pending
Done            ○ No
~~~

Health card 必須顯示：

~~~text
Architecture Gate  Conditionally Accepted
AC                 0 / N verified（若沒有 evidence，不得假設 N）
Build / Tests      Not Verified
Reviewer           Pending
P0 / P1            Unknown — Not Reviewed
~~~

P7 的 recommendation：

> Reconcile incomplete implementation evidence before Verification / Review.

這段文字只作為 display-only recommendation。

### 8.2 Workflow

提供三條 display-only path：

- Lightweight
- Standard
- Architecture

目前 active path 以 primary emphasis 顯示，其餘 path 以 secondary emphasis
顯示。P7-C1 使用 Architecture path：

~~~text
Requirement
  → Architecture Gate
  → Architect
  → Architecture Decision
  → Planner
  → Phase Specification
  → Implementer [YOU ARE HERE]
  → Verification
  → Reviewer
  → Done / Rework
  → Re-review
~~~

每個 node 至少包含：

- role 或 stage name。
- icon 加文字 status；不可只依賴色彩。
- executor（若有 evidence）。
- evidence count 或 evidence summary。
- timestamp（只有來源有 timestamp 時才顯示）。

允許 status：

Not Started、Ready、Running、Passed、Failed、Blocked、Pending、Skipped、
Rework、Done、Incomplete。

P7 implementation 使用 Incomplete / Halted 語意，不偽裝為 Passed。

### 8.3 Phase

Phase detail 的固定資訊區：

- Phase ID、name、path、current status。
- Goal。
- In Scope / Out of Scope。
- Architecture Decision reference。
- Dependencies。
- Affected Modules / Files / Contracts。
- Implementer Boundary。
- Acceptance Criteria。
- Test Strategy。
- Expected Evidence。
- Risks、Rollback、Open Questions。
- Reviewer / residual risk / follow-up。

P7-C1 的 header projection：

~~~text
P7-C1  Kevin Goal-aware Tactical Strategy Refinement
Path   Architecture
Status Halted — Incomplete
Architecture Gate  Conditionally Accepted
Planner Gate       Conditionally Approved
Implementation     Incomplete
Review             Pending
~~~

### 8.4 Acceptance Criteria

AC 使用 grouped compact rows/cards，不使用單一 full-width JTable 作 Overview
主體。群組：

- Functional
- Risk / Liveness
- State Consistency
- Compatibility
- Regression

status 僅允許：

PASS、FAIL、BLOCKED、NOT VERIFIED。

每列顯示 AC ID、短標題、status、evidence reference、last verification。
例如：

~~~text
AC-07  Max pause age >= 240 → Goal ABORTED
       NOT VERIFIED   Evidence: Missing   Last verification: —
~~~

### 8.5 Review

Review page 要區分：

- Reviewer role。
- Reviewer executor。
- Review attempt。
- Review status。
- findings 與 severity。
- rework / re-review chain。

沒有 reviewer result 時顯示：

~~~text
NOT REVIEWED
Independent Reviewer Required
Last Attempt: Timeout
P0: Unknown
P1: Unknown
~~~

不得顯示 P0 = 0 或 P1 = 0 來代替未審查。

### 8.6 Routing

每個 role card 顯示：

| 欄位 | 語意 |
| --- | --- |
| Role | Architect / Planner / Implementer / Reviewer |
| Preferred | 角色希望使用的 routing |
| Configured | 設定檔宣告的 routing |
| Requested | invocation 時要求的 routing |
| Actual | runtime 回報的實際 routing |
| Executor | Main Agent / Built-in Worker / Project Worker / Unknown |
| Status | config/live/timeout/fallback 等狀態 |

P7 Implementer reference card：

~~~text
Role       Implementer
Preferred  Sol Medium
Configured Sol Medium
Requested  Sol Medium
Actual     Unknown
Executor   Built-in Worker
Status     Missing Terminal Result
~~~

Status vocabulary：

Config Valid、Live Validated、Live Unverified、Runtime Failed、Timeout、
Usage Limited、Missing Terminal Result、Fallback、Unknown。

Configured 不等於 Executed；Role 不等於 Executor。

### 8.7 Evidence

Evidence page 依下列 group 顯示：

- Architecture
- Planning
- Implementation
- Build
- Tests
- Review
- Git
- Runtime

每一項至少顯示：

Type、Source、Path、Provenance、Parse Status、Verification Status、Timestamp。

Provenance vocabulary：

- Current：目前 state 可用且來源仍適用。
- Historical：過去報告或已結束 context，只作歷史 evidence。
- Pending：預期應存在但尚未 materialize 或尚未取得。
- Superseded：已被較新 evidence 取代。

P7 Worker checkpoint 應標 Pending；Phase2B3 report 應標 Historical。

## 9. Status、Provenance 與 Ownership Contract

### 9.1 三個獨立軸

PDCC 不把下列概念壓成單一 badge：

1. **Lifecycle status**：Phase/stage 是否完成、阻塞或需要 rework。
2. **Evidence verification**：證據是否可解析、已驗證或未驗證。
3. **Provenance**：證據是 Current、Historical、Pending 還是 Superseded。

例如一個 Phase 可以是 Incomplete，同時擁有 Historical report；也可以是
Pending，但不存在可宣告 Passed 的 evidence。

### 9.2 Role 與 Executor

Role 是 workflow responsibility，Executor 是一次 invocation 的執行者。
沒有 executor evidence 時顯示 Unknown，不得由 TOML 或 role 名稱自行推測。

### 9.3 Model Routing

Workflow contract 不寫死任何 model name。Routing page 可以顯示 runtime
adapter 提供的 model / reasoning data，但 unavailable 時顯示 Unknown 或
Live Validation Pending。

## 10. Empty、Missing、Error 與 Dirty State

### Missing ADR / Phase Specification

~~~text
Architecture Decision
Status: Pending Materialization
Impact: Architecture constraints cannot be fully verified
Action: Provide ADR / Phase artifact before claiming Passed
~~~

### Planner config parse error

~~~text
Routing
Status: Parse Error
Last valid state: Unavailable
Configured: Unknown
Actual: Unknown
~~~

不得把 parse error 當成「沿用上次設定」而不標示。

### Dirty working tree

~~~text
Working tree: DIRTY
Tracked changes: 14
Untracked changes: 30
Attribution: Uncertain
~~~

Dirty 不使用 Failed icon；它是需要注意的 repository state。

### Architecture summary only

若 ADR 尚未 materialize，Architecture summary 可以顯示：

- ADR Pending Materialization。
- 已知 constraints。
- Residual risks。
- Decision evidence unavailable。

不得補寫不存在的 Decision。

### No review

NOT REVIEWED、Independent Reviewer Required、P0/P1 Unknown 必須同時可見。
沒有 review evidence 時，不允許用 empty findings state。

## 11. Responsive Strategy

### Primary viewport：1920×1080

- Sidebar 約 200 px。
- Header 與 P0/P1 banner 固定。
- Overview 以三層 information hierarchy：header、workflow、health/evidence。
- Workflow node 可水平排列，保留 connector 與 status text。
- Phase / Evidence detail 可以使用左右 split pane。
- 不以大量留白掩蓋 status；保持 compact、information-dense。

### Minimum viewport：1280×720

- Sidebar 收斂到 180 px；必要時保留 icon + short label，但不能移除 P0。
- Secondary branch/head 可以壓成一行或移到 header secondary row。
- Health cards 由多欄轉為可換行 compact cards。
- Workflow node 可折行或變成垂直 compact sequence，但 current stage、gate、
  P0/P1、Review state 不能消失。
- Content 使用 scroll；不得為了「不 overflow」隱藏目前 stage 或 blocker。

### Window size decision

- Proposed default size：1600×900，與既有 MainView 的 default size 一致，
  也足以容納 PDCC 的 shell。
- Minimum size：1280×720。
- Primary design / QA viewport：1920×1080。

## 12. Visual、Accessibility 與 Runtime Boundary

- Theme 繼承現有 application Look and Feel；PDCC 不自行呼叫 FlatDarkLaf、
  FlatLightLaf 或 UIManager 重新設定 theme。
- Status 使用 icon、文字、shape 或 label 輔助，不只依賴紅綠色。
- JFrame 以 process 內 single-instance 為目標；重複從 Tools 開啟時 bring
  existing window to front。
- UI read-only；不得出現 execute、retry、apply、run、reset 等會改變 state
  的 action。
- 後續 Swing 實作優先使用 JPanel、CardLayout、JSplitPane、JScrollPane；
  只在 Evidence、Review、Routing detail、Timeline 等 repeated-field data
  使用 JTable。
- Project runtime 的 simulation scheduler、OrderBook、Account、UI EDT
  是資料一致性 boundary；PDCC 不得直接依賴 gameplay runtime truth，
  只透過後續定義的 read-only adapter / snapshot。
- 不建立 custom canvas 或複雜 BPMN editor。

## 13. ADR Draft Decision（不 materialize）

### Temporary ID

ADR-P9-PDCC

### Title

Read-only Project Development Control Center Boundary and Evidence Projection

### Context

Project 已有 MainView、ControlView 與多個 workflow / phase artifacts。需要
以獨立視窗提供跨 phase 的 current-state visualization，但不能將
development workflow control 混入 gameplay runtime 或建立第二套 market /
account truth。

### Draft Decision

PDCC 採獨立 read-only Swing JFrame，由既有 MainView Tools menu 開啟。
資訊流方向為：

~~~text
Project files / Git / runtime evidence
    → read-only Parser / Adapter
    → normalized Domain Snapshot / ViewModel
    → PDCC UI
~~~

PDCC 不直接依賴或修改 OrderBook、AccountLedger、StockMarketModel runtime
execution、RetailInvestorAI、strategy 或 simulation tick。

### Draft Constraints

- Current evidence 優先於 Historical evidence。
- Missing artifact 必須顯示 Missing/Pending/Unknown，不得猜測。
- Role、Executor、Routing、Actual execution 分離。
- NOT REVIEWED 不得顯示零 findings。
- Dirty working tree 不得顯示為 Failed。
- 所有 UI action 皆為 navigation / disclosure，不執行 workflow。

### Draft Consequences

- 需要 Phase 9.3 定義 parser / adapter / normalized snapshot contract。
- 初期 UI 可在 evidence 不完整時呈現有界的 Unknown/Missing state。
- 不會取得 gameplay runtime 的 transaction 或 lock authority。
- ADR materialize 前，Architecture detail page 的 decision status 必須是
  Pending Materialization。

## 14. Phase 9.2 Acceptance Coverage

| Acceptance item | IA decision |
| --- | --- |
| IA complete | 已定義 shell、navigation、page priority 與 information order |
| Workflow visualization | 已定義三條 path 與 Architecture active path |
| P7 unambiguous | 已固定 current stage、status、gate、P0/P1 semantics |
| Pending != Passed | status vocabulary 與 evidence contract 分離 |
| Not Reviewed != zero findings | Review empty state 強制 Unknown |
| Dirty != Failed | repository state 獨立呈現 |
| Role != Executor | Routing page 分離欄位 |
| Configured != Actual | Actual 需要 runtime evidence |
| Historical != Current | provenance badge contract |
| Missing UX | ADR/Phase/parser/reviewer/terminal result states 已定義 |
| 1920 / minimum usable | 已定義 1920×1080、1280×720 strategy |
| No gameplay dependency | ADR draft 與 runtime boundary 已列出 |
| No implementation | 本 Phase 只 materialize design docs |

## 15. Open UI Questions for Phase 9.3

下列問題不阻塞 Phase 9.2，但必須在 Phase 9.3 的 data model / adapter
contract 中決定：

1. Project artifacts 的 canonical root 與 report manifest 如何指定。
2. Git evidence 是由 command snapshot、既有 report，還是兩者 adapter 組合
   提供。
3. Current 的 freshness window 與 supersession 判斷規則。
4. P7 AC 0 / N 中的 N 如何從 Phase Specification 安全解析。
5. Runtime routing evidence 在 live validation pending 時的 schema。
6. Missing artifact 的 user-facing source path 與 parse error detail 的
   redaction boundary。
7. JFrame single-instance registry 的生命週期與 shutdown 行為。
8. Overview refresh 是手動 read-only refresh、定時 snapshot，或 startup-only。

## 16. Phase 9.3 Recommendation

建議下一階段為：

> **Phase 9.3 — PDCC Data Model + Parser / Adapter Boundary**

先定義 normalized snapshot、artifact provenance、status lattice、parse
error、Git state 與 routing evidence 的 read-only contract，再進入 Swing
component implementation。Phase 9.3 仍不應直接把 workflow execution control
帶入 Project runtime。

