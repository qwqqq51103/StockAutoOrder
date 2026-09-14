# Project Development Control Center

## Phase 9.2 — UI Wireframes

- **狀態**：Design checkpoint materialized
- **產品**：Project Development Control Center（PDCC）
- **模式**：read-only Development Workflow Visualizer / Control Plane
- **Window**：獨立 Swing JFrame
- **Primary viewport**：1920×1080
- **Minimum viewport**：1280×720
- **Proposed default size**：1600×900
- **Implementation**：尚未開始

本文件描述 text / ASCII wireframe 與 UI state，不代表已實作 Swing class。
所有 wireframe 都假設資料來自 read-only evidence projection；沒有資料時
必須呈現明確的 Missing、Pending、Unknown 或 Not Verified。

## 1. Notation 與 Shared Contract

~~~text
✓  Passed / evidence-supported
⚠  Incomplete / attention required
○  Pending / not started / blocked
→  workflow direction
!  warning；仍以文字說明，不只依顏色
~~~

Status、provenance 與 execution 是不同欄位：

| Axis | Allowed examples |
| --- | --- |
| Lifecycle | Not Started、Ready、Running、Passed、Failed、Blocked、Pending、Skipped、Rework、Done、Incomplete |
| AC | PASS、FAIL、BLOCKED、NOT VERIFIED |
| Provenance | Current、Historical、Pending、Superseded |
| Routing | Config Valid、Live Validated、Live Unverified、Runtime Failed、Timeout、Usage Limited、Missing Terminal Result、Fallback、Unknown |

## 2. Shared Shell Geometry

以下是 proposed geometry，不是既有 source 的實作承諾：

| Shell element | 1920×1080 | 1280×720 |
| --- | ---: | ---: |
| Sidebar | 200 px（允許 180–220） | 180 px |
| Header | 64 px | 64 px |
| P0/P1 banner | 36–48 px，存在才顯示 | 36–48 px，存在才顯示 |
| Status bar | 28 px | 28 px |
| Content | 剩餘區域 | 剩餘區域，必要時 scroll |

Header fixed fields：

~~~text
Project | active path | current Phase | current stage/status | DIRTY / read-only
secondary: branch | HEAD | last snapshot / warning
~~~

Sidebar navigation：

~~~text
P0  Overview
P0  Workflow
P1  Phases
P1  Acceptance Criteria
P1  Review
P1  Routing
P1  Evidence
P2  Architecture
P2  Agents
P2  Timeline
P2  Rules
~~~

## 3. Wireframe A — Overview（1920×1080）

~~~text
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ 自動掛單版本  | Architecture | P7-C1 | Halted — Incomplete | DIRTY | read-only              │
│ branch: codex/phase2b2-goal-aware-tactical-strategy | HEAD: f4c9060 | snapshot: current     │
├───────────────────────┬──────────────────────────────────────────────────────────────────────┤
│ P0  Overview           │ CURRENT WORKFLOW                                                     │
│ P0  Workflow           │ Requirement → Architecture Gate → Architect → ADR → Planner          │
│                       │ → Phase Spec → Implementer [YOU ARE HERE] → Verification → Reviewer │
│ P1  Phases             │ → Done / Rework → Re-review                                          │
│ P1  Acceptance        ├──────────────────────────┬──────────────────────────┬────────────────┤
│ P1  Review             │ ARCHITECTURE GATE       │ DELIVERY HEALTH          │ REVIEW         │
│ P1  Routing            │ Conditionally Accepted  │ AC: 0 / N verified       │ Pending        │
│ P1  Evidence           │ ADR: Pending Material.  │ Build/Test: Not Verified │ P0: Unknown    │
│                       │                          │ Impl: Incomplete         │ P1: Unknown    │
│ P2  Architecture       ├──────────────────────────┴──────────────────────────┴────────────────┤
│ P2  Agents             │ PHASE SUMMARY                                                        │
│ P2  Timeline           │ P7-C1 Kevin Goal-aware Tactical Strategy Refinement                  │
│ P2  Rules              │ Path: Architecture   Planner: Conditionally Approved                │
│                       │ Scope / Boundary: see Phase detail   Evidence: incomplete / pending  │
│                       ├──────────────────────────────────────────────────────────────────────┤
│                       │ NEXT RECOMMENDED ACTION                                               │
│                       │ Reconcile incomplete implementation evidence before Verification/Review│
│                       │ Display-only recommendation; no Execute / Retry / Apply action       │
│                       ├──────────────────────────────────────────────────────────────────────┤
│                       │ EVIDENCE WARNINGS                                                     │
│                       │ ! Worker terminal result: Missing    ! ADR: Pending Materialization   │
│                       │ ! Attribution: uncertain (14 tracked / 30 untracked)                  │
├───────────────────────┴──────────────────────────────────────────────────────────────────────┤
│ READ-ONLY | Current evidence first | Dirty is repository state, not Failed | refresh: unknown │
└──────────────────────────────────────────────────────────────────────────────────────────────┘
~~~

Overview hard rules：

- current stage、Architecture Gate、Review state、P0/P1 與 recommendation 位於
  first viewport。
- 沒有 Reviewer 時只顯示 P0/P1 Unknown，不得顯示 0。
- AC 0 / N 的 N 若無 Phase artifact，必須顯示 N unknown，不可猜測。
- ADR Pending Materialization 不等同 ADR Passed。

## 4. Wireframe B — Overview（minimum 1280×720）

~~~text
┌──────────────────────────────────────────────────────────────────────────────┐
│ 自動掛單版本 | P7-C1 | Architecture | Halted — Incomplete | DIRTY           │
│ branch: codex/... | HEAD: f4c9060 | READ-ONLY                              │
├──────────────────┬───────────────────────────────────────────────────────────┤
│ Overview         │ CURRENT: Implementer [YOU ARE HERE]                      │
│ Workflow         │ Architecture Gate: Conditionally Accepted                │
│ Phases           │ Planner: Conditionally Approved | Review: Pending         │
│ AC               │ P0/P1: Unknown — Not Reviewed                            │
│ Review           ├───────────────────────────────────────────────────────────┤
│ Routing          │ WORKFLOW                                                  │
│ Evidence         │ Req → Gate → Architect → ADR → Planner → Phase Spec       │
│                  │ → Implementer [HERE] → Verification → Reviewer            │
│ Architecture     ├───────────────────────────────────────────────────────────┤
│ Agents            │ HEALTH / NEXT                                             │
│ Timeline          │ Impl: Incomplete | Build/Test: Not Verified              │
│ Rules             │ Reconcile incomplete implementation before Verification  │
│                  │ Dirty: 14 tracked / 30 untracked / attribution uncertain  │
│                  │ [content continues vertically; current stage stays visible]│
├──────────────────┴───────────────────────────────────────────────────────────┤
│ READ-ONLY | Pending is not Passed | Not Reviewed is not zero findings        │
└──────────────────────────────────────────────────────────────────────────────┘
~~~

Minimum viewport 行為：

- Sidebar 可縮到 180 px，但 P0 navigation 不隱藏。
- Health cards 可由三欄改為垂直 compact rows。
- secondary metadata 可折行；current stage、gate、review、P0/P1 不可折疊
  到看不到的位置。
- 允許 content scroll；不以裁切或隱藏解決 overflow。

## 5. Wireframe C — Workflow

~~~text
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ WORKFLOW | Active path: ARCHITECTURE | read-only                                [Current]   │
├───────────────┬──────────────────────────────────────────────────────────────────────────────┤
│ Path selector  │ Requirement                                                                  │
│ ● Architecture │   Passed · source: requirement spec                                          │
│ ○ Standard     │        → Architecture Gate                                                   │
│ ○ Lightweight  │          Conditionally Accepted · ADR: Pending Materialization                 │
│               │              → Architect                                                       │
│ Legend         │                Passed · executor: Architect · routing: Live Pending            │
│ ● current      │                  → Architecture Decision                                      │
│ ○ pending      │                    Pending Materialization                                    │
│ ⚠ incomplete   │                      → Planner                                               │
│               │                        Conditionally Approved · evidence: current              │
│               │                          → Phase Specification                                  │
│               │                            Current / Pending details                            │
│               │                              → Implementer [YOU ARE HERE]                       │
│               │                                Incomplete · Built-in Worker · terminal missing │
│               │                                  → Verification                                │
│               │                                    Blocked · no test/build evidence             │
│               │                                      → Reviewer                                 │
│               │                                        Pending · P0/P1 Unknown                  │
│               │                                          → Done / Rework → Re-review             │
├───────────────┴──────────────────────────────────────────────────────────────────────────────┤
│ Node details: role/stage | lifecycle status | executor | evidence | timestamp when available  │
└──────────────────────────────────────────────────────────────────────────────────────────────┘
~~~

Workflow page 不提供 node click 後的 execute、retry 或 approve command。Node
click 只可開啟 read-only detail。

## 6. Wireframe D — Phase Detail

~~~text
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ PHASE  P7-C1 — Kevin Goal-aware Tactical Strategy Refinement                                  │
│ Architecture | Halted — Incomplete | Gate: Conditionally Accepted | Planner: Cond. Approved  │
├────────────────────────────────────┬─────────────────────────────────────────────────────────┤
│ CONTRACT SUMMARY                   │ DELIVERY STATUS                                         │
│ Goal                               │ Implementation: Incomplete                              │
│ In Scope                           │ Verification: Blocked                                   │
│ Out of Scope                       │ Reviewer: Pending                                       │
│ ADR ref: P7 ADR (if available)     │ P0/P1: Unknown — Not Reviewed                           │
│ Dependencies                       │ Residual risk: evidence incomplete                      │
│ Affected modules/files/contracts   │                                                         │
├────────────────────────────────────┴─────────────────────────────────────────────────────────┤
│ IMPLEMENTER BOUNDARY                                                                         │
│ Execute only approved Phase scope; stop on Architecture / Contract / Scope conflict.         │
│ Boundary evidence: Pending / source path shown only when available.                          │
├──────────────────────────────────────────────────────────────────────────────────────────────┤
│ ACCEPTANCE CRITERIA                                                                           │
│ [NOT VERIFIED] AC-07 Max pause age >= 240 → Goal ABORTED       Evidence: Missing              │
│ [BLOCKED]      AC-?? ...                                      Evidence: Build/Test blocked   │
│ (grouped rows; open a row for source, provenance, verification detail)                         │
├──────────────────────────────────────────────────────────────────────────────────────────────┤
│ TEST STRATEGY / EXPECTED EVIDENCE | RISKS | ROLLBACK | OPEN QUESTIONS | FOLLOW-UP             │
│ Read-only sections; no Run Test / Apply / Rework controls.                                    │
└──────────────────────────────────────────────────────────────────────────────────────────────┘
~~~

注意：此 wireframe 的 ADR ref 只是欄位位置示意。P7 的實際 ADR evidence 若
尚未 materialize，顯示 Pending，不得使用 PDCC 的 temporary ADR ID 冒充 P7
architecture decision。

## 7. Wireframe E — Acceptance Criteria

~~~text
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ ACCEPTANCE CRITERIA | P7-C1 | Overall: NOT VERIFIED                                            │
├──────────────────────────────┬─────────────┬──────────────────────┬───────────────────────────┤
│ FUNCTIONAL                   │ Status      │ Evidence             │ Verification             │
│ Goal-aware decision path     │ NOT VERIFIED│ Pending              │ —                         │
├──────────────────────────────┼─────────────┼──────────────────────┼───────────────────────────┤
│ RISK / LIVENESS              │             │                      │                           │
│ Max pause >= 240 → ABORTED   │ NOT VERIFIED│ Missing              │ —                         │
│ Stable recovery >= 3 ticks   │ NOT VERIFIED│ Pending              │ —                         │
│ rePauseCount >= 3 → ABORTED │ NOT VERIFIED│ Pending              │ —                         │
├──────────────────────────────┼─────────────┼──────────────────────┼───────────────────────────┤
│ STATE CONSISTENCY             │             │                      │                           │
│ Single recovery authority     │ BLOCKED     │ Phase evidence       │ runtime pending           │
├──────────────────────────────┼─────────────┼──────────────────────┼───────────────────────────┤
│ COMPATIBILITY / REGRESSION   │             │                      │                           │
│ Legacy behavior isolated      │ NOT VERIFIED│ Test evidence missing │ —                         │
└──────────────────────────────┴─────────────┴──────────────────────┴───────────────────────────┘
~~~

AC page 使用 grouped compact rows/cards；full-width table 只用於必要的
Evidence detail，不作 Overview 主體。Allowed status 僅為 PASS、FAIL、
BLOCKED、NOT VERIFIED。

## 8. Wireframe F — Routing

~~~text
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ MODEL ROUTING | Config vs live execution                                                        │
├──────────────┬─────────────┬─────────────┬─────────────┬─────────────┬─────────────┬──────────┤
│ Role         │ Preferred   │ Configured  │ Requested   │ Actual      │ Executor    │ Status   │
├──────────────┼─────────────┼─────────────┼─────────────┼─────────────┼─────────────┼──────────┤
│ Architect    │ Astra Low   │ Astra Low   │ Astra Low   │ Pending     │ Architect   │ Live     │
│ Planner      │ Luna Max    │ Luna Max    │ Luna Max    │ Pending     │ Planner     │ Pending  │
│ Implementer  │ Sol Medium  │ Sol Medium  │ Sol Medium  │ Unknown     │ Built-in    │ Missing  │
│ Reviewer     │ Sol High    │ Sol High    │ Sol High    │ Pending     │ Reviewer    │ Timeout  │
└──────────────┴─────────────┴─────────────┴─────────────┴─────────────┴─────────────┴──────────┘
Legend: Configured != Actual | Role != Executor | Live Pending != Live Validated
~~~

Model names in this wireframe are reference data from the P7 routing checkpoint,
not hard-coded workflow rules. If runtime evidence is unavailable, Actual 必須
為 Unknown / Pending，不可由 Configured 欄位填入。

## 9. Wireframe G — Evidence

~~~text
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ EVIDENCE | Current first | read-only                                                            │
├───────────────┬────────────────────────────────────────────────────────────────────────────────┤
│ Group         │ Type | Source | Path | Provenance | Parse | Verify | Timestamp                  │
├───────────────┼────────────────────────────────────────────────────────────────────────────────┤
│ Architecture  │ ADR  | Project | ... | Pending    | Missing | Not verified | —                │
│ Planning      │ Phase| Project | ... | Current    | Parsed  | Current      | available        │
│ Implementation│ Worker checkpoint | ... | Pending | Missing | Not verified | —                │
│ Build         │ Build report | ... | Pending     | Missing | Not verified | —                │
│ Tests         │ Test report  | ... | Pending     | Missing | Not verified | —                │
│ Review        │ Review result| ... | Pending     | Timeout | Not verified | —                │
│ Git           │ status/diff  | Git  | ... | Current  | Parsed  | Observed     | available        │
│ Runtime       │ routing      | ...  | Historical/Pending | Partial | Unknown | —          │
├───────────────┴────────────────────────────────────────────────────────────────────────────────┤
│ Detail pane: source path / parser message / verification reason / superseded-by, if available  │
└──────────────────────────────────────────────────────────────────────────────────────────────┘
~~~

Provenance badge 必須用文字；Current、Historical、Pending、Superseded 不得
只用色彩或 opacity 區分。

## 10. Wireframe H — Missing Artifact

~~~text
┌──────────────────────────────────────────────────────────────────────────────┐
│ ARCHITECTURE DECISION                                                         │
├──────────────────────────────────────────────────────────────────────────────┤
│ ! Pending Materialization                                                     │
│                                                                              │
│ Expected artifact: Architecture Decision                                     │
│ Source: Project artifact registry (path unavailable)                         │
│ Parse status: Missing                                                        │
│ Verification: Not Verified                                                   │
│                                                                              │
│ Known constraints                                                            │
│ - Decision evidence unavailable                                               │
│ - Do not infer Architecture approval from implementation status               │
│                                                                              │
│ Residual risk: Architecture boundary cannot be fully verified                │
└──────────────────────────────────────────────────────────────────────────────┘
~~~

同樣模式適用於缺少 Phase Specification、worker terminal result、build/test
report。Missing state 不提供「自動建立」或「重試」按鈕。

## 11. Wireframe I — Reviewer Pending / Timeout

~~~text
┌──────────────────────────────────────────────────────────────────────────────┐
│ REVIEW                                                                       │
├──────────────────────────────────────────────────────────────────────────────┤
│ NOT REVIEWED                                                                 │
│ Independent Reviewer Required                                               │
│ Last Attempt: Timeout                                                        │
│                                                                              │
│ Findings                                                                     │
│ P0: Unknown                                                                  │
│ P1: Unknown                                                                  │
│ P2: Unknown                                                                  │
│ P3: Unknown                                                                  │
│                                                                              │
│ Gate: Phase cannot be Done until review evidence exists and P0/P1 are clear. │
└──────────────────────────────────────────────────────────────────────────────┘
~~~

若未有 review result，P0/P1 不得顯示 0。P2/P3 也可維持 Unknown；不能用
空白欄位造成「看起來沒有 finding」的誤解。

## 12. Wireframe J — Dirty Working Tree

~~~text
┌──────────────────────────────────────────────────────────────────────────────┐
│ REPOSITORY STATE                                                             │
├──────────────────────────────────────────────────────────────────────────────┤
│ Working tree: DIRTY                                                          │
│ Branch: codex/phase2b2-goal-aware-tactical-strategy                          │
│ HEAD: f4c9060                                                                │
│ Tracked changes: 14                                                          │
│ Untracked changes: 30                                                        │
│ Attribution: Uncertain                                                       │
│                                                                              │
│ Interpretation                                                               │
│ Dirty is repository state, not workflow Failed.                              │
│ PDCC does not claim which change belongs to P7-C1 without evidence.          │
│                                                                              │
│ Current Phase: P7-C1                                                         │
│ Implementation: Halted — Incomplete                                          │
└──────────────────────────────────────────────────────────────────────────────┘
~~~

Dirty banner 應在 Header 與 Evidence page 都可見；它不是 P0/P1 finding，也
不能以 Failed status 取代。

## 13. Empty / Error State Rules

| Situation | Display | Forbidden interpretation |
| --- | --- | --- |
| ADR missing | Pending Materialization + known constraints | ADR Passed |
| Phase spec missing | Missing / Cannot verify scope | Phase Done |
| Planner config parse error | Parse Error + last valid unavailable | silently use old value |
| Worker terminal missing | Missing Terminal Result | Actual model confirmed |
| Review timeout | NOT REVIEWED + P0/P1 Unknown | zero findings |
| Build/Test absent | Not Verified | Passed |
| Dirty tree | Dirty + attribution uncertain | Failed |
| Historical report | Historical badge | Current truth |
| Current source unavailable | Unknown / Pending | inferred success |

## 14. UX Decision Table

| Decision | Approved design |
| --- | --- |
| Main window | Separate JFrame |
| Entry | Existing MainView Tools menu |
| Navigation | Fixed 200 px sidebar + switchable content |
| Overview | Header + workflow + health/gate + next recommendation |
| Workflow | Compact node panels/connectors；不使用 BPMN editor |
| Phase detail | Two-column summary + expandable read-only sections |
| AC | Grouped compact list/cards；非 Overview full-width JTable |
| Routing | Role cards/detail table；Configured 與 Actual 分離 |
| Evidence | Grouped evidence table + lazy/read-only detail |
| Minimum window | 1280×720 |
| Sidebar | 200 px target；180–220 px allowed |
| Single instance | 重複開啟時 focus / bring existing to front |
| Theme | Inherit existing application LAF；不自行設定 FlatLaf/UIManager |
| Actions | Navigation / disclosure only；不執行 workflow |
| Refresh | 由後續 data model / adapter contract 定義；本 Phase 不決定 |

## 15. ADR Draft Decision（不 materialize）

### Temporary ID

ADR-P9-PDCC

### Draft

PDCC 是 Project development evidence 的 read-only projection，採獨立
JFrame，由 MainView Tools menu 開啟。後續 data flow 應為：

~~~text
Files / Git / runtime evidence
    → Parser / Adapter
    → normalized snapshot / ViewModel
    → read-only Swing UI
~~~

PDCC 不直接管理 workflow，不控制 Agent，不執行 Build/Test，不依賴
OrderBook、AccountLedger、StockMarketModel execution、strategy、
RetailInvestorAI 或 simulation tick。

後續實作必須保留：

- Current > Historical。
- Missing/Pending/Unknown 不得顯示為 Passed。
- Not Reviewed 不得顯示 zero findings。
- Dirty 不得顯示 Failed。
- Role、Executor、Configured、Requested、Actual 分離。

### Materialization state

本 Phase 不建立 ADR 檔。正式 ADR materialize 應在後續 Architecture /
Phase 9.3 gate 中完成，並以實際 Project artifact path 為準。

## 16. Architecture Boundary Check

本 wireframe 遵守：

- 不改變 MainView primary tabs；PDCC 是獨立 window。
- 不新增 gameplay / trading domain responsibility。
- 不把 P7 implementation evidence 當作 PDCC runtime truth。
- 不把 StockMarketModel 當成 PDCC data source 的必要 runtime owner。
- 不建立第二套 market/account truth。
- 不假設不存在的 parser、adapter、JFrame 或 model routing schema。
- 不把 UI status 變成 workflow execution authority。

## 17. Phase 9.2 Acceptance Checklist

- [x] IA hierarchy、MVP priority 與 secondary pages 已定義。
- [x] Overview 1920×1080 wireframe 已定義。
- [x] Overview 1280×720 minimum strategy 已定義。
- [x] Workflow active Architecture path 與 current marker 已定義。
- [x] P7-C1 phase、gate、implementation、review semantics 已定義。
- [x] AC grouped status 與 evidence 欄位已定義。
- [x] Routing 的 Configured / Requested / Actual semantics 已定義。
- [x] Evidence provenance 與 missing/error state 已定義。
- [x] Reviewer pending 不顯示 P0/P1 zero 已定義。
- [x] Dirty working tree 不視為 Failed 已定義。
- [x] Theme、single-instance、minimum window 已定義。
- [x] 沒有 Java、test、build、Agent 或 Global file change。

## 18. Open Questions for Phase 9.3

1. Normalized PDCC snapshot 的 schema 與 versioning。
2. Artifact registry、Project root 與 canonical path。
3. Parser error 的 message、redaction 與 source provenance。
4. Evidence freshness / supersession policy。
5. Routing live validation result 的來源與 fallback。
6. Swing single-instance window registry 與 refresh lifecycle。

## 19. Next Recommendation

Phase 9.3 建議執行：

> **Phase 9.3 — PDCC Data Model + Parser / Adapter Boundary**

先確認 evidence schema 與 read-only adapter contract，再評估 Java component
實作。Phase 9.3 不應與 P7 gameplay implementation 或 Global Workflow
configuration change 綁定。

