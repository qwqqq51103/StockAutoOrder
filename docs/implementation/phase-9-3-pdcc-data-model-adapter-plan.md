# Phase 9.3 — PDCC Data Model + Parser / Adapter Boundary Plan

## 文件狀態

- **Phase**：Phase 9.3
- **狀態**：Data Contract / Adapter Architecture materialized
- **ADR**：ADR-0002，已採用，附帶 Implementation Constraints
- **Implementation**：尚未開始
- **UI**：尚未實作
- **Build / Test**：本 Phase 不執行
- **Agent / Reviewer**：本 Phase 不啟動
- **下一階段**：Phase 9.4 implementation，等待確認

本文件是 PDCC 的 normalized data contract 與 Parser / Adapter boundary。
它不是 Java implementation plan 的授權，也不建立 .pdcc/artifacts.json、
Java class、parser、adapter、JFrame 或新的 Agent TOML。

## 1. Objective

Phase 9.3 要讓未來的 PDCC UI 不需要知道資料來自 Markdown、TOML、Git
或哪一個 Project report。所有 UI 所需的資料先經過 registry、reader、
source-specific parser、adapter 與 EvidenceNormalizer，最後以 immutable
ProjectWorkflowSnapshot 和 ViewModel 提供。

本 Phase 必須回答：

1. PDCC 讀取哪些資料。
2. 資料來源如何註冊。
3. Current / Historical / Pending / Superseded 如何表示。
4. Missing / Parse Error / Unverified 如何表示。
5. Workflow / Phase / AC / Review / Routing 如何 normalized。
6. UI 如何避免直接解析 Markdown/TOML。
7. 不同來源如何避免錯誤覆蓋。
8. Snapshot 如何 version、identify、refresh。
9. Git evidence 如何以 read-only 方式接入。
10. 未來 UI 依賴哪一個 ViewModel。

## 2. Architecture Boundary

正式資料流：

~~~text
Artifact Sources
    ↓
Artifact Registry
    ↓
Artifact Reader
    ↓
Source-specific Parser
    ↓
Adapter / Normalizer
    ↓
Normalized PDCC Snapshot
    ↓
ViewModel
    ↓
Swing UI
~~~

### Boundary rules

- UI 不直接讀檔。
- UI 不直接跑 Git command。
- UI 不直接 regex Markdown。
- UI 不直接 parse TOML。
- UI 不直接推導 workflow state。
- Parser 不依賴 Swing。
- Adapter 不修改 source artifact。
- Normalizer 不把 conflict 自動轉成 PASS。
- Snapshot 是 observed state，不是 authoritative workflow state。
- 所有 UI action 只允許 navigation、disclosure 與 read-only Refresh。

### Project / Global root

| Root | Contract |
| --- | --- |
| Project root | 必須由 launcher 傳入；不得由 current working directory 猜 |
| Global Codex root | 由 runtime / environment configuration 提供 |
| Default Global root | 可使用 environment-resolved %USERPROFILE%\\.codex；不得 hardcode username |
| Workflow output root | Optional；由 registry / launcher 提供，無值時不猜測 |
| Manifest | Optional .pdcc/artifacts.json；本 Phase 不建立 |

Project root 的實例可以是目前已確認的 Project，但 normalized model 不應
把特定 username 或 Project domain 寫死。

## 3. Domain Model

Domain model 位於建議 package
StockMainAction.devtools.workflow.domain，必須是 pure data contract，不依賴
Swing、AWT 或 gameplay model。

### 3.1 ProjectWorkflowSnapshot

代表一次完整的 read-only snapshot：

| Field | 語意 |
| --- | --- |
| schemaVersion | snapshot contract version；初始為 1 |
| snapshotId | 此次 observed snapshot 的唯一識別 |
| generatedAt | snapshot builder 完成時間 |
| project | ProjectDescriptor |
| repository | RepositoryState |
| activeExecutionPath | 明確 evidence 提供的 ExecutionPath |
| currentPhase | PhaseRecord；artifact 缺失時為 bounded incomplete record |
| workflow | WorkflowNode collection |
| architecture | ArchitectureDecisionRecord |
| acceptanceCriteria | AcceptanceCriterion collection |
| review | ReviewRecord |
| routing | RoutingRecord collection |
| evidence | EvidenceRecord collection |
| warnings | SnapshotWarning collection |
| nextRecommendation | display-only recommendation；不得是 command |

Snapshot 不保存或控制 gameplay state、account state、market state 或
workflow mutation command。

### 3.2 ProjectDescriptor

~~~text
ProjectDescriptor
- name
- root
- displayName
- projectType
- readOnly
~~~

root 是 launcher 已確認的 Path representation。projectType 是 Project
metadata，不放入股票遊戲的 domain object。

### 3.3 RepositoryState

~~~text
RepositoryState
- branch
- head
- dirty
- trackedChangeCount
- untrackedChangeCount
- attributionStatus
- observedAt
- source
- status
~~~

AttributionStatus：

~~~text
KNOWN
PARTIAL
UNCERTAIN
UNKNOWN
~~~

Repository availability status：

~~~text
AVAILABLE
UNAVAILABLE
UNKNOWN
~~~

Git unavailable 時，保留 Project snapshot，但
RepositoryState.status = UNAVAILABLE，並產生 SnapshotWarning。

### 3.4 ExecutionPath

~~~text
LIGHTWEIGHT
STANDARD
ARCHITECTURE
UNKNOWN
~~~

ExecutionPath 只能來自明確 evidence、registered manifest 或已批准的
normalized rule。不得從 Phase title、檔名或資料夾名稱猜測。

### 3.5 WorkflowStage

主流程 stage：

~~~text
REQUIREMENT
ARCHITECTURE_GATE
ARCHITECT
ARCHITECTURE_DECISION
PLANNER
PHASE_SPECIFICATION
IMPLEMENTATION
VERIFICATION
REVIEW
REWORK
RE_REVIEW
DONE
~~~

旁支 stage：

~~~text
EXPLORER
DEBUGGER
~~~

Explorer / Debugger 不是固定主流程 stage。它們只有在 evidence 明確註冊
時，才以 side branch node 顯示。

### 3.6 LifecycleStatus

~~~text
NOT_STARTED
READY
RUNNING
PASSED
FAILED
BLOCKED
PENDING
SKIPPED
REWORK
DONE
INCOMPLETE
UNKNOWN
~~~

INCOMPLETE 必須保留。P7 Worker evidence 的 Implementation 是
INCOMPLETE，不得轉成 PASSED。

### 3.7 WorkflowNode

~~~text
WorkflowNode
- stage
- label
- lifecycleStatus
- executor
- routing
- evidenceRefs
- startedAt
- completedAt
- isCurrent
- details
~~~

規則：

- primary workflow 只能有一個 isCurrent = true。
- side branch 不可覆蓋 primary current stage。
- Missing evidence 不等於 FAILED。
- Pending 不等於 PASSED。
- timestamp 沒有來源時保持 absent，不補造時間。

### 3.8 PhaseRecord

~~~text
PhaseRecord
- id
- title
- goal
- executionPath
- lifecycleStatus
- artifactStatus
- architectureDecisionRef
- inScope
- outOfScope
- dependencies
- affectedFiles
- affectedModules
- affectedContracts
- implementerBoundary
- acceptanceCriteriaRefs
- testStrategy
- risks
- rollback
- openQuestions
- residualRisks
- reviewStatus
- evidenceRefs
~~~

Phase artifact Missing 時，不建立虛構完整 PhaseRecord。允許建立 bounded
record：

~~~text
status = INCOMPLETE
artifactStatus = MISSING
~~~

缺少的 scope、AC、test strategy 與 boundary 保持 unknown / missing。

### 3.9 ArchitectureDecisionRecord

~~~text
ArchitectureDecisionRecord
- id
- title
- status
- decision
- constraints
- consequences
- reopenTriggers
- provenance
- artifactRef
~~~

Architecture status：

~~~text
NOT_REQUIRED
PENDING
CONDITIONALLY_ACCEPTED
ACCEPTED
REJECTED
MISSING
SUPERSEDED
UNKNOWN
~~~

Architecture Gate 的 checkpoint evidence 與 ADR file evidence 是不同
semantic subject。Gate 可以是 CONDITIONALLY_ACCEPTED，同時 ADR artifact
是 missing。

### 3.10 AcceptanceCriterion

~~~text
AcceptanceCriterion
- id
- category
- description
- verificationStatus
- evidenceRefs
- lastVerifiedAt
- verificationReason
~~~

AC VerificationStatus 只能是：

~~~text
PASS
FAIL
BLOCKED
NOT_VERIFIED
~~~

禁止使用 SUCCESS、DONE、MAYBE 或 ASSUMED 作為 AC verification status。

### 3.11 ReviewRecord

~~~text
ReviewRecord
- required
- reviewerRole
- executor
- status
- lastAttempt
- findings
- reReviewRequired
- evidenceRefs
~~~

ReviewStatus：

~~~text
NOT_REQUIRED
NOT_REVIEWED
PENDING
RUNNING
COMPLETED
TIMEOUT
FAILED
BLOCKED
UNKNOWN
~~~

沒有 Review result 時必須是 NOT_REVIEWED，不可轉成 COMPLETED with
zero findings。

### 3.12 ReviewFinding

~~~text
ReviewFinding
- id
- severity
- title
- description
- file
- symbol
- status
- evidenceRefs
~~~

Severity：

~~~text
P0
P1
P2
P3
~~~

Finding status：

~~~text
OPEN
RESOLVED
ACCEPTED_RISK
SUPERSEDED
UNKNOWN
~~~

description、file 與 symbol 必須經過 safe detail / redaction boundary。

### 3.13 AgentRole

~~~text
ARCHITECT
PLANNER
IMPLEMENTER
REVIEWER
DEBUGGER
EXPLORER
MAIN
UNKNOWN
~~~

### 3.14 ExecutorRecord

Role 與 Executor 分離：

~~~text
ExecutorRecord
- executorType
- executorId
- displayName
- role
- source
~~~

ExecutorType：

~~~text
MAIN_AGENT
GLOBAL_AGENT
PROJECT_AGENT
BUILT_IN_WORKER
UNKNOWN
~~~

沒有 evidence 時，executorType 與 displayName 都必須能表示 UNKNOWN。

### 3.15 RoutingRecord

~~~text
RoutingRecord
- role
- preferredModel
- preferredReasoning
- configuredModel
- configuredReasoning
- requestedModel
- requestedReasoning
- actualModel
- actualReasoning
- executor
- status
- evidenceRefs
~~~

RoutingStatus：

~~~text
CONFIG_VALID
LIVE_VALIDATED
LIVE_UNVERIFIED
RUNTIME_FAILED
TIMEOUT
USAGE_LIMITED
MISSING_TERMINAL_RESULT
FALLBACK
UNKNOWN
~~~

以下欄位永遠不可互相冒充：

~~~text
Configured != Actual
Requested != Actual
Preferred != Requested
Role != Executor
~~~

Model names 是 evidence data，不是 workflow contract 的 hard-coded role rule。

### 3.16 EvidenceRecord

~~~text
EvidenceRecord
- id
- type
- sourceKind
- sourcePath
- artifactId
- provenance
- parseStatus
- verificationStatus
- observedAt
- effectiveAt
- supersededBy
- summary
- details
~~~

### 3.17 EvidenceProvenance

~~~text
CURRENT
HISTORICAL
PENDING
SUPERSEDED
UNKNOWN
~~~

CURRENT 只在同一 semantic subject、scope、phase 與 field 下能優先於
HISTORICAL。不同 subject 不互相覆蓋。

### 3.18 ParseStatus

~~~text
PARSED
PARTIAL
MISSING
UNAVAILABLE
PARSE_ERROR
UNSUPPORTED
UNKNOWN
~~~

Parse failure 不得沿用 cache 當 Current truth；cache 只能明確標為
Historical / stale projection。

### 3.19 Evidence-level VerificationStatus

Evidence verification 與 AC verification 是不同 enum：

~~~text
VERIFIED
NOT_VERIFIED
BLOCKED
INVALID
UNKNOWN
~~~

不得將 Evidence-level VERIFIED 直接當成所有 AC 都 PASS。

## 4. Status Model

### 4.1 Status axes

PDCC 至少維持三個互不取代的 axes：

1. LifecycleStatus：stage / phase 是否完成、阻塞、incomplete 或 rework。
2. ParseStatus：source 是否存在且能被解析。
3. VerificationStatus：evidence 或 AC 是否已驗證。

另有：

- ArchitectureStatus。
- ReviewStatus。
- RoutingStatus。
- EvidenceProvenance。
- Reviewer Severity / Finding status。

### 4.2 Status derivation rules

- Missing artifact → ParseStatus.MISSING，不自動變成 FAILED。
- Parse error → ParseStatus.PARSE_ERROR，不保留為 Current truth。
- 未有 verification evidence → NOT_VERIFIED 或 UNKNOWN。
- 未有 reviewer result → ReviewStatus.NOT_REVIEWED。
- 未有 reviewer result → P0/P1 UNKNOWN，不是 0。
- Dirty repository → RepositoryState.dirty = true，不是 workflow FAILED。
- Current stage 只由 evidence / normalized rule 提供，不從 label 猜。
- INCOMPLETE 是可見且可被 workflow gate 使用的正式狀態。

## 5. Artifact Registry

### 5.1 Purpose

ArtifactRegistry 防止各 Parser 自行在 repo 中找檔案。它是 source discovery
的唯一入口，負責保存已授權的 root、entry、search policy 與 required policy。

~~~text
ArtifactRegistry
- projectRoot
- globalCodexRoot
- workflowOutputRoot
- artifactEntries
~~~

每筆 entry：

~~~text
ArtifactRegistryEntry
- artifactType
- logicalName
- searchPolicy
- expectedPaths
- required
- provenancePolicy
~~~

### 5.2 ArtifactType

~~~text
GLOBAL_AGENTS
PROJECT_AGENTS
GLOBAL_CONFIG
PROJECT_CONFIG
AGENT_CONFIG
ADR
PHASE_SPEC
IMPLEMENTATION_REPORT
REVIEW_REPORT
BUILD_REPORT
TEST_REPORT
WORKFLOW_VALIDATION
SKILL
GIT_STATE
RUNTIME_ROUTING
OTHER
~~~

### 5.3 Registry entries

| Artifact | Root / source | Default policy | Required |
| --- | --- | --- | --- |
| Global AGENTS | configured Global root | EXACT_PATH / FIRST_EXISTING only in approved roots | optional |
| Project AGENTS | launcher Project root | EXACT_PATH | optional |
| Global config | configured Global root | EXACT_PATH | optional |
| Project config | launcher Project root | EXACT_PATH | optional |
| Agent TOML | registered agent config roots | EXPLICIT_MANIFEST / bounded FIRST_EXISTING | optional |
| ADR | Project architecture decisions directory | GLOB_WITH_LIMIT within exact directory | optional/phase-dependent |
| Phase spec | explicit manifest or known Project docs roots | EXPLICIT_MANIFEST / FIRST_EXISTING | current phase expected |
| Implementation report | explicit report path / known report directory | EXPLICIT_MANIFEST / GLOB_WITH_LIMIT | optional |
| Review report | explicit report path / known report directory | EXPLICIT_MANIFEST / GLOB_WITH_LIMIT | optional |
| Build/Test report | registered workflow output root | EXPLICIT_MANIFEST / OPTIONAL | optional |
| Workflow validation | registered workflow output root | EXPLICIT_MANIFEST | optional |
| Skill | configured Global/Project skill roots | EXACT_PATH / bounded registry | optional |
| Git state | validated Project root | adapter source, no file scan | optional |
| Runtime routing | explicit checkpoint / invocation evidence | EXPLICIT_MANIFEST | optional |

### 5.4 SearchPolicy

至少支援：

~~~text
EXACT_PATH
FIRST_EXISTING
OPTIONAL
GLOB_WITH_LIMIT
EXPLICIT_MANIFEST
~~~

Hard restrictions：

- 禁止 scan entire repo recursively and guess。
- 禁止掃 target/、logs/、binaries/、.git objects/ 或 large source trees。
- 所有 glob 必須有 exact allowed root 與 result limit。
- FIRST_EXISTING 只能用在預先列出的候選 path。
- manifest path 必須先通過 allowed-root containment check。

## 6. Artifact Reference

ArtifactReference：

~~~text
ArtifactReference
- id
- artifactType
- logicalName
- resolvedPath
- expectedPath
- exists
- provenance
- parseStatus
~~~

Rules：

- resolvedPath 只能是 registry 允許的 path。
- expectedPath 可以存在但尚未 resolved。
- exists = false 時不建立虛構內容。
- artifactType 與 sourceKind 不可由 UI 自行推斷。
- path 顯示須保留必要定位能力，但 config detail 必須套用 redaction。

## 7. Reader Contract

建議 Reader boundary：

~~~text
ArtifactReader
  read(ArtifactReference) -> AdapterResult<RawArtifact>
~~~

Reader responsibilities：

- 驗證 path 位於 allowed root。
- 防止 path traversal 與不預期 symlink escape。
- 使用 java.nio.file.Path。
- 以 UTF-8 strict decoding 讀取 text artifact。
- 保留 source path、observedAt、byte size 與 safe metadata。
- 設定 bounded file size、bounded output size 與 timeout。
- 不使用 default platform encoding。
- 不把完整 Global config 或 secret value 送進 UI。

Reader 不負責：

- 判斷 workflow state。
- 將 Missing 改成 Failed。
- 解析 Markdown/TOML semantics。
- 修改任何 source。

### Raw artifact failure

| Situation | Result |
| --- | --- |
| file absent | parseStatus = MISSING |
| root unavailable | parseStatus = UNAVAILABLE |
| UTF-8 decode failure | parseStatus = PARSE_ERROR |
| file too large | parseStatus = UNSUPPORTED or PARSE_ERROR + warning |
| permission denied | parseStatus = UNAVAILABLE + warning |
| path outside root | rejected + BLOCKING warning |

## 8. Markdown Parser

### Boundary

MarkdownArtifactParser 只解析已知 workflow artifact structure，不建立 full
Markdown AST framework，除非後續 evidence 顯示必要。

Input：

- RawArtifact text。
- ArtifactType。
- registered logicalName。

Output：

- parsed headings。
- known metadata fields。
- known tables。
- known status lines。
- known checklist sections。
- source spans / safe evidence references。
- ParseStatus。

### Known structures

- phase ID、title、goal。
- In Scope / Out of Scope。
- Architecture Decision reference。
- Dependencies、Affected Files / Modules / Contracts。
- Acceptance Criteria table / checklist。
- Test Strategy、Expected Evidence、Risks、Rollback。
- review severity、status、re-review。
- explicit workflow path / current stage line。

Parser 不可：

- 從 Phase title 猜 ExecutionPath。
- 從缺少 checklist 猜 PASS。
- 從 report 檔名猜 Current。
- 在 UI panel 中重複 regex。
- 把 Historical report 直接變成 Current。

Unknown headings 保留為 safe details 或 warning，不阻塞整個 snapshot。

## 9. TOML Parser

### Boundary

TomlArtifactParser 只解析 PDCC 必需欄位：

- model。
- reasoning。
- relevant agent config。
- relevant global defaults。

不得將完整 Codex config schema 複製進 PDCC domain。

### Strictness

- 使用明確 parser boundary，不使用 ad hoc split 代替 TOML semantics。
- 解析失敗回傳 PARSE_ERROR。
- 不以 last cache 偽裝 Current。
- 只回傳 allowlisted fields。
- credential、token、password、API key 欄位永遠不進 normalized details。

目前 StockMainAction/pom.xml 只有 Jackson、JFreeChart、FlatLaf 與 JUnit，
沒有 TOML dependency。Phase 9.3 不新增 dependency；Phase 9.4 必須另行
決定使用已存在的 runtime capability、引入 vetted TOML library，或將
unsupported / parse error 明確暴露，不能由自製不完整 parser 猜測。

## 10. Git Adapter

建立 boundary：

~~~text
GitInfoAdapter
  readRepositoryState(validatedProjectRoot) -> AdapterResult<RepositoryState>
~~~

MVP responsibilities：

- branch。
- HEAD。
- dirty。
- tracked change count。
- untracked change count。
- observedAt。
- source。

Git unavailable：

~~~text
RepositoryState.status = UNAVAILABLE
~~~

UI 仍可開啟，其他 artifact snapshot 不必消失。

## 11. Git Strategy

### Recommendation

Phase 9.3 推薦受控的 read-only Git CLI，而不是新增 JGit dependency。

理由：

- 目前 POM 沒有 JGit。
- 現有環境已確認可用 Git CLI。
- MVP 只需要少量 repository metadata。
- 不引入額外 heavy dependency。
- 可以將 command execution 隔離在 GitInfoAdapter。

### Future implementation contract

後續 implementation 應使用 ProcessBuilder argument list，不經 shell string
concat，並使用 validated Project root：

~~~text
git -C <validated-root> rev-parse --abbrev-ref HEAD
git -C <validated-root> rev-parse --short HEAD
git -C <validated-root> status --porcelain=v1 -z --untracked-files=normal
~~~

實際 command 可以調整，但必須維持：

- read-only。
- bounded timeout。
- bounded stdout / stderr。
- exit code 檢查。
- -z 或等價方式支援中文、空白與特殊 path。
- tracked / untracked count 的 parsing rule 明確。
- stderr 僅保留 safe developer detail。

禁止 reset、checkout、stash、commit、clean、branch mutation 或任何
destructive Git operation。

### Trade-off

Git CLI 的 residual risk 是 Git 安裝、版本與 process management；若 command
不可用，應輸出 UNAVAILABLE，而不是讓 UI crash 或假造 repository state。
JGit 可降低外部 process 依賴，但會增加 dependency、版本與 binary footprint，
目前不值得在 Phase 9.3 引入。

## 12. GlobalArtifactAdapter

Responsibilities：

讀取 registry 已註冊的：

- Global AGENTS。
- Global config。
- Agent TOML。
- Global workflow contracts。
- Phase 8 validation report。
- Global Skills metadata（只讀取必要 metadata）。

輸出 normalized：

- role contracts。
- workflow policy evidence。
- preferred / configured routing。
- Global rule provenance。
- parse / missing warnings。

GlobalArtifactAdapter 不輸出 credential 原文，不把 Global 文件全文直接
塞入 snapshot details，也不把 model routing 變成 workflow role contract。

## 13. ProjectArtifactAdapter

Responsibilities：

讀取 registry 已註冊的：

- Project AGENTS。
- Project .codex。
- Project Skills metadata。
- ADR。
- Phase Specification。
- implementation / review / build / test reports。
- selected evidence。

ProjectArtifactAdapter 不讀：

- gameplay runtime object。
- simulation tick state。
- OrderBook / AccountLedger live state。
- 未註冊的 entire repo recursive scan。
- logs / binaries / target 作為未註冊 workflow truth。

Project-specific rule 必須保留 source path 與 provenance，不可被 Global rule
無聲覆蓋。

## 14. PhaseAdapter

Input：

- Phase Specification。
- Implementation Report。
- Review Report。
- 明確註冊的 checkpoint evidence。

Output：

PhaseRecord、AcceptanceCriterion、ReviewRecord、WorkflowNode 與 associated
EvidenceRecord。

### Per-field precedence

概念 precedence：

~~~text
Current Phase Specification
    >
Current Implementation Report
    >
Current Review Report
    >
Explicit Pending checkpoint
    >
Historical report
~~~

這不是整份文件一票否決另一份文件。不同 semantic field 可以來自不同
evidence；例如：

- Phase scope 來自 Current Phase Specification。
- Implementation status 來自 Current Implementation Report。
- Review findings 來自 Current Review Report。
- 缺失的 terminal result 保留 Pending / Missing。
- Historical report 只作歷史 context。

同一 semantic field 出現矛盾時，交給 EvidenceNormalizer 建立 conflict，
不得在 PhaseAdapter 中靜默選一個值。

## 15. Evidence Normalizer

建立 boundary：

~~~text
EvidenceNormalizer
- provenance resolution
- duplicate detection
- supersession
- missing detection
- conflict detection
- timestamp normalization
- warning generation
~~~

### Normalization rules

- 先判定 semantic subject、scope、phase、field。
- 再判定 provenance；Current 不自動覆蓋不相干 Historical。
- Historical 不能取代 Current。
- Superseded 不得進入 current value，但可作 history link。
- Pending / Missing 不得生成成功值。
- Parse error 不得把 cache 變成 Current。
- Conflict 永遠保留並產生 warning。
- Unknown 不得被補成 Current。
- duplicate evidence 可以合併 references，但不可丟失 provenance。
- timestamp 缺失時保持 absent。

## 16. Conflict Model

建立：

~~~text
EvidenceConflict
- subject
- evidenceA
- evidenceB
- conflictType
- resolutionStatus
~~~

ConflictType：

~~~text
STATUS_CONFLICT
VALUE_CONFLICT
PROVENANCE_CONFLICT
TEMPORAL_CONFLICT
OWNERSHIP_CONFLICT
UNKNOWN
~~~

resolutionStatus 建議使用：

~~~text
UNRESOLVED
RESOLVED_BY_CURRENT_EVIDENCE
RESOLVED_BY_EXPLICIT_RULE
ACCEPTED_RISK
UNKNOWN
~~~

### Conflict behavior

| Conflict | Normalized behavior |
| --- | --- |
| same field, two Current values | 保留兩筆 evidence，建立 UNRESOLVED conflict |
| Current vs unrelated Historical | 不視為 supersession |
| Current vs same-subject Historical | Current 可 supersede Historical，保留 history |
| ownership differs | OWNERSHIP_CONFLICT，不自動選 owner |
| timestamp contradicts effectiveAt | TEMPORAL_CONFLICT + warning |
| parse error vs old cache | old cache 只能 Historical/stale |

## 17. Snapshot Schema

### 17.1 Version

~~~text
schemaVersion = 1
~~~

後續新增欄位必須 backward-compatible；breaking change 必須提升
schemaVersion，並建立 migration / compatibility decision。

Snapshot identity：

~~~text
snapshotId
generatedAt
project.root
~~~

Snapshot identity 表示一次 observed state，不是 workflow state ID，也不是
domain save identity。

### 17.2 Logical schema

~~~text
ProjectWorkflowSnapshot
  schemaVersion: integer
  snapshotId: string
  generatedAt: instant
  project: ProjectDescriptor
  repository: RepositoryState
  activeExecutionPath: ExecutionPath
  currentPhase: PhaseRecord
  workflow: list<WorkflowNode>
  architecture: ArchitectureDecisionRecord
  acceptanceCriteria: list<AcceptanceCriterion>
  review: ReviewRecord
  routing: list<RoutingRecord>
  evidence: list<EvidenceRecord>
  warnings: list<SnapshotWarning>
  nextRecommendation: string?
~~~

### 17.3 Snapshot warning

~~~text
SnapshotWarning
- severity
- code
- message
- evidenceRefs
~~~

Warning severity：

~~~text
INFO
WARNING
BLOCKING
~~~

Snapshot warning severity 不得與 Reviewer P0/P1 混用。P0/P1 是 review
finding severity；BLOCKING 是 snapshot data quality / availability warning。

### 17.4 ViewModel contract

未來 UI 只依賴由 snapshot 轉出的 immutable ViewModel：

~~~text
ProjectWorkflowViewModel
- header
- overview
- workflow
- phase
- acceptanceCriteria
- review
- routing
- evidence
- warnings
- freshness
~~~

ViewModel 可以為 UI 重新分組資料，但不得新增 domain truth、補猜測 status
或直接保存 mutable gameplay reference。

## 18. Snapshot Versioning

- schemaVersion 初始為 1。
- domain record 新增 optional 欄位時保持 backward-compatible。
- enum 新增值時，reader / UI 必須以 UNKNOWN 或 safe fallback 處理。
- 不使用 Java serialization 作 contract。
- MVP 以 memory snapshot 為主。
- 若未來需要檔案 persistence，另開 persistence decision，不把 snapshot
  當成 workflow authority。

## 19. Freshness

Phase 9.3 決定 MVP freshness policy：

- Open PDCC 時 startup load。
- User 可使用 read-only manual Refresh。
- 初期不做 auto polling。
- Snapshot 顯示 generatedAt。
- Evidence 保留 observedAt 與 effectiveAt（來源有值才填）。
- 沒有時間資料時顯示 Unknown，而不是製造 timestamp。

Freshness threshold、stale duration 與跨 session retention 留給後續
implementation decision；沒有 threshold 時不能把資料自動標成 fresh。

## 20. Refresh Lifecycle

~~~text
Open PDCC
  → resolve registered artifacts
  → read in background
  → parse in background
  → adapt / normalize in background
  → build immutable snapshot
  → atomically replace snapshot reference
  → SwingUtilities.invokeLater
  → replace immutable ViewModel
~~~

Refresh 失敗：

- 保留上一份 snapshot 只作 stale / Historical display（若存在）。
- 產生 SnapshotWarning。
- 本次 failure 不被轉成 Current success。
- UI 不接收 exception 直接 crash。

## 21. EDT Boundary

禁止在 EDT：

- Files.readAllBytes / readAllLines。
- Git CLI。
- Markdown / TOML parsing。
- normalization。
- large artifact scanning。

允許在 EDT：

- 接收 immutable snapshot。
- 原子替換 ViewModel。
- 更新 Swing component。

Future implementation 可使用 background worker / executor；具體 Swing
component 與 lifecycle 不在 Phase 9.3 實作。

## 22. Redaction

任何 Error message、Evidence details、config summary 或 UI source detail
不得輸出：

- credential。
- token。
- API key。
- password。
- private key。

安全規則：

- TOML 只輸出 allowlisted model / reasoning / role 欄位。
- Global config 不全文 dump。
- stderr 與 parser detail 先 redaction 再進 warning。
- sourcePath 只顯示必要定位資訊；不把環境秘密拼入 message。
- credential-related evidence 只能顯示存在、位置類型與處理狀態，不顯示原文。

## 23. Error Handling

所有 adapter 對上層回傳：

~~~text
AdapterResult<T>
- value
- evidence
- warnings
- parseStatus
~~~

建議行為：

| Error | Adapter result |
| --- | --- |
| expected file missing | value absent / bounded incomplete record + MISSING |
| malformed Markdown | partial value + PARSE_ERROR or PARTIAL |
| malformed TOML | no guessed routing + PARSE_ERROR |
| Git unavailable | RepositoryState.UNAVAILABLE |
| path escape | reject source + BLOCKING warning |
| unexpected exception | safe PARSE_ERROR / UNAVAILABLE + developer-safe detail |
| conflict | value unresolved + EvidenceConflict + warning |

Fatal exception 不應直接 throw 到 UI。底層 implementation 可以記錄受控
developer detail，但不得繞過 redaction boundary。

## 24. P7-C1 Example Snapshot

以下是依 Phase 7 / Phase 8 / Phase 9.2 已核准 evidence 定義的 expected
normalized snapshot example。這是 fixture / contract example，不讀
gameplay runtime，也不宣稱目前已完成實作。

~~~yaml
schemaVersion: 1
project:
  name: 自動掛單版本
  displayName: 自動掛單版本
  projectType: Java Swing Project
  readOnly: true
repository:
  branch: codex/phase2b2-goal-aware-tactical-strategy
  head: f4c9060
  dirty: true
  trackedChangeCount: 14
  untrackedChangeCount: 30
  attributionStatus: UNCERTAIN
  status: AVAILABLE
activeExecutionPath: ARCHITECTURE
currentPhase:
  id: P7-C1
  title: Kevin Goal-aware Tactical Strategy Refinement
  lifecycleStatus: INCOMPLETE
  artifactStatus: MISSING_OR_PENDING
workflow:
  currentStage: IMPLEMENTATION
  implementation: INCOMPLETE
  verification: BLOCKED
  review: PENDING
architecture:
  status: CONDITIONALLY_ACCEPTED
  adrArtifact:
    exists: false
    parseStatus: MISSING
    provenance: PENDING
  decisionEvidence: NOT_VERIFIED
review:
  required: true
  status: NOT_REVIEWED
  lastAttempt: TIMEOUT
  p0: UNKNOWN
  p1: UNKNOWN
routing:
  - role: IMPLEMENTER
    preferredModel: Sol
    preferredReasoning: Medium
    configuredModel: Sol
    configuredReasoning: Medium
    requestedModel: Sol
    requestedReasoning: Medium
    actualModel: Unknown
    actualReasoning: Unknown
    executor: BUILT_IN_WORKER
    status: MISSING_TERMINAL_RESULT
~~~

Model mapping in this example is evidence projection only；不得變成
Global Workflow hard rule。

如果 current Phase Specification 能被安全解析，PhaseRecord 會補上
scope、AC、test strategy 等欄位；否則保持 Missing / Unknown，不建立虛構
完整 record。AC 的 total N 在沒有 artifact 時保持 unknown。

## 25. Missing Artifact Example

Architecture Gate checkpoint evidence 與 ADR file 是不同 semantic subject，
因此以下狀態可以同時成立：

~~~text
ADR expected
artifact.exists = false
parseStatus = MISSING
provenance = PENDING
architectureStatus = CONDITIONALLY_ACCEPTED
decisionEvidence = NOT_VERIFIED
~~~

UI 必須顯示 ADR Pending Materialization / Missing，不能因 checkpoint
Conditionally Accepted 而顯示 ADR Passed。

Phase artifact 缺失時：

~~~text
PhaseRecord.lifecycleStatus = INCOMPLETE
PhaseRecord.artifactStatus = MISSING
scope = UNKNOWN
acceptanceCriteria = NOT_VERIFIED or UNKNOWN
~~~

## 26. Routing Example

~~~text
role = IMPLEMENTER

preferred:
Sol Medium

configured:
Sol Medium

requested:
Sol Medium

actual:
Unknown

executor:
Built-in Worker

status:
MISSING_TERMINAL_RESULT
~~~

這個 example 明確表示 Configured / Requested 不能推導 Actual。

## 27. Review Timeout Example

~~~text
review.required = true
review.status = NOT_REVIEWED
lastAttempt.status = TIMEOUT
P0 = UNKNOWN
P1 = UNKNOWN
~~~

不得 normalize 成：

~~~text
review.status = COMPLETED
P0 = 0
P1 = 0
~~~

只有獨立 Reviewer evidence 明確記錄 zero findings，才可顯示 0。

## 28. Package Boundary

建議 package root：

~~~text
StockMainAction.devtools.workflow
├── domain
├── registry
├── reader
├── parser
├── adapter
├── normalize
├── snapshot
└── viewmodel
~~~

### Package responsibilities

| Package | Responsibility | Forbidden dependency |
| --- | --- | --- |
| domain | pure records / enums / contracts | Swing、AWT、gameplay |
| registry | roots、entries、search policy | UI、recursive guessing |
| reader | bounded file / command read ports | workflow decision |
| parser | Markdown / TOML source parsing | Swing、UI status derivation |
| adapter | Global / Project / Phase / Git source mapping | gameplay runtime |
| normalize | precedence、conflict、provenance、warnings | UI rendering |
| snapshot | identity、builder、immutable snapshot assembly | Swing / gameplay |
| viewmodel | UI-facing immutable projection | direct file/Git/parser |

不要建立 service 大雜燴 package。若未來需要 orchestration，應放在
snapshot builder / adapter coordinator 的明確 boundary，不建立沒有責任
界線的 service。

### No UI dependency

Domain / parser / adapter / normalize / snapshot / viewmodel 不得 import：

~~~text
javax.swing.*
java.awt.*
~~~

UI 只能依賴 domain / snapshot / viewmodel contract。

### No gameplay dependency

不得 import：

- StockMarketModel。
- OrderBook。
- AccountLedger。
- RetailInvestorAI。
- trading strategy。
- simulation controller。

若未來需要 runtime observation，另建 read-only port；不在 Phase 9.3。

## 29. Implementation Sequence

Phase 9.4 建議依下列順序，仍需各階段的 implementation / verification gate：

~~~text
1. Domain enums / records
2. Artifact Registry
3. Artifact Reader
4. GitInfoAdapter
5. TOML Parser
6. Markdown Parser
7. Global Adapter
8. Project Adapter
9. Phase Adapter
10. Evidence Normalizer
11. Snapshot Builder
12. ViewModel
13. P7-C1 fixture / tests
14. UI integration later
~~~

### Phase 9.4 constraints

- 先用 fixture 驗證 normalized contract，再接真實 source。
- 不因 UI 需要而把 parser 放入 Swing panel。
- 不因 Git unavailable 而加入 gameplay fallback。
- TOML parser dependency 若要新增，先做獨立 dependency decision。
- Git CLI command 若失敗，只輸出 UNAVAILABLE / warning。
- .pdcc/artifacts.json 若要建立，先 materialize manifest schema。

## 30. Acceptance Criteria

Phase 9.3 data contract 完成的判定：

- [x] PDCC snapshot schema 已定義，包含 schemaVersion 與 snapshot identity。
- [x] Artifact 如何註冊、root 如何提供、search policy 如何限制已定義。
- [x] Missing artifact 有明確 normalized state。
- [x] Current / Historical / Pending / Superseded / Unknown 已分離。
- [x] Workflow / Phase / AC / Review / Routing model 已定義。
- [x] Review timeout 不會被表示為 Completed with zero findings。
- [x] Routing Actual Unknown 不會被 Configured / Requested 取代。
- [x] Dirty tree 有 RepositoryState，且不等於 Failed。
- [x] Parser error、Git unavailable、unsupported source 有 error boundary。
- [x] UI 依賴 ViewModel，不直接讀 Markdown/TOML/Git。
- [x] Refresh lifecycle 與 no-auto-polling MVP policy 已定義。
- [x] EDT 只接收 immutable snapshot，不做 I/O / parsing。
- [x] Redaction boundary 禁止 credential / token / API key / password 原文。
- [x] Package boundary 不依賴 Swing、AWT 或 gameplay runtime。
- [x] P7-C1 expected normalized snapshot 已建立。
- [x] ADR-0002 已 materialize。
- [x] 本 Phase 沒有建立 Java source、parser、adapter、JFrame 或 manifest。

## 31. Open Questions

以下不否定本 Phase 的 data contract，但需在 Phase 9.4 或獨立 decision
解決：

1. TOML parser 的 vetted dependency 或 runtime capability；目前 POM 沒有
   TOML parser。
2. Markdown source span / line mapping 的最小實作方式。
3. .pdcc/artifacts.json 的正式 schema、owner 與是否值得建立。
4. Evidence freshness 的數值 threshold 與 stale UI 呈現。
5. Workflow output root 的 launcher configuration 與 lifecycle。
6. Git CLI unavailable 時是否需要未來的 JGit fallback；目前不新增。
7. Runtime routing evidence 的正式 source format；live validation 未在
   本 Phase 偽造。
8. ViewModel refresh error 與 stale snapshot 的 UI interaction detail。
9. Project rule / Global rule precedence 在 EvidenceConflict 中的完整 field
   ownership mapping。

## 32. Phase 9.4 Recommendation

建議 Phase 9.4 先實作 domain enums / records、registry、reader port 與
P7-C1 fixture，再逐步接 Git、TOML、Markdown、Global、Project、Phase
adapter 與 EvidenceNormalizer。

Phase 9.4 開始前應先確認：

- ADR-0002 的 boundary 沒有被新的需求改寫。
- parser dependency decision。
- artifact registry / manifest owner。
- P7-C1 fixture 與 source evidence 的 ownership。

本文件完成後停止，不開始 Phase 9.4。

