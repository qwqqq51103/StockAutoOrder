# ADR-0002：Read-only Project Development Control Center Boundary and Evidence Projection

## 狀態

已採用，附帶 Implementation Constraints。

本 ADR 於 Phase 9.3 materialize。它只決定 PDCC 的 read-only data boundary
與 evidence projection，不代表 PDCC UI、Parser 或 Adapter 已實作。

## Context

Project 已有 MainView、ControlView、既有 architecture / phase / review
文件，以及 P7-C1 的 development evidence。Phase 9.2 已決定建立
Project Development Control Center（PDCC），以獨立 Swing JFrame 顯示
Project development workflow。

PDCC 的用途是讓使用者快速了解目前 Project、Phase、Architecture Gate、
Acceptance Criteria、Review、Routing 與 Evidence 狀態。它不是 Workflow
Engine、Agent Manager、Build/Test runner、Debugger、trading dashboard 或
gameplay runtime control panel。

如果 UI 直接讀 Markdown/TOML、直接執行 Git command、或直接讀
StockMarketModel，就會把 parsing、source precedence、runtime truth 與 UI
責任混在一起，並可能建立第二套 workflow、market 或 account truth。

本 ADR 的編號是在檢查 Project 的
docs/architecture/decisions 後決定：目前只有 ADR-0001，ADR-0002 尚未被
檔案或其他現有規範預留。

## Decision

PDCC 採獨立、read-only 的 Swing JFrame，由既有 MainView 的 Tools menu
開啟。PDCC 只投影 development artifacts 與 read-only repository evidence，
不擁有 workflow truth，也不執行 workflow。

正式資料流為：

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

Snapshot 是 observed state projection，不是 authoritative workflow state。
PDCC 不得藉由 UI state、cache 或推測資料改寫 Project workflow。

## Integration Boundary

PDCC 的 integration boundary：

- Window 是獨立 JFrame，不改變 MainView 的 primary tab architecture。
- Entry 是既有 MainView 的 Tools menu。
- UI 只依賴 normalized snapshot / ViewModel。
- Parser、Reader、Adapter 與 Normalizer 不依賴 Swing。
- Project root 必須由 launcher 傳入；不得由 current working directory 猜測。
- Global Codex root 由 runtime / environment configuration 提供；預設可使用
  environment-resolved 的 %USERPROFILE%\.codex，但不得 hardcode username。
- Optional artifact manifest 可以指定 source，但本 Phase 不建立 manifest。

## Data Flow

Artifact Registry 先建立有界的 source entry，定義 artifact type、logical
name、search policy、expected path 與 required policy。Reader 只讀取 registry
授權的檔案或 read-only Git command output。

Source-specific Parser 只解析已知 artifact structure。GlobalArtifactAdapter、
ProjectArtifactAdapter、PhaseAdapter 與 GitInfoAdapter 將結果轉成 normalized
domain records。EvidenceNormalizer 再處理 provenance、duplicate、
supersession、missing 與 conflict，最後建立 immutable
ProjectWorkflowSnapshot。

UI 不得：

- 直接讀檔。
- 直接執行 Git command。
- 直接 regex Markdown。
- 直接 parse TOML。
- 直接推導 workflow state。
- 直接讀取 gameplay runtime 來補 workflow evidence。

## Read-only Rule

PDCC 允許的 operation 只有：

- 讀取已註冊的 Project / Global artifacts。
- 讀取 bounded Git repository state。
- 解析、normalize、顯示與重新建立 memory snapshot。
- 將 snapshot 以 immutable reference 交給 ViewModel。

PDCC 不得提供或呼叫：

- reset、checkout、stash、commit、clean。
- Build、Test、Deploy、Retry、Apply、Rework execution。
- Agent spawn、Agent control 或 model routing mutation。
- Project source、workflow artifact、market state 或 account state mutation。

## Evidence Precedence

Evidence provenance 為：

CURRENT、HISTORICAL、PENDING、SUPERSEDED、UNKNOWN。

一般 precedence 是：

~~~text
CURRENT > HISTORICAL
~~~

但只有在兩筆 evidence 的 semantic subject、scope、phase 與 field 相同時，
才可以判斷 supersession。Current 不會自動覆蓋不相干的 Historical
evidence；Pending 也不是成功狀態。

Parse error 不得把 cache 直接當成 Current truth。若只能使用舊 snapshot，
舊資料必須標為 Historical 或 stale projection，並保留本次 refresh warning。

Conflict 不得被自動選成 PASS。無法解析的 ownership、value、status 或
temporal conflict 必須保留為 EvidenceConflict 與 SnapshotWarning。

## Parser / Adapter Boundary

Parser 只負責將 bounded text 轉成 source-level parse result：

- MarkdownArtifactParser：已知 headings、metadata、tables、status lines、
  checklist sections。
- TomlArtifactParser：PDCC 需要的 model、reasoning、relevant agent config
  與 relevant global defaults。

Parser 不負責判斷 workflow truth，也不直接建立 UI state。

Adapter 負責將 source parse result 加上 artifact identity、provenance、
verification 與 source evidence，轉成 normalized records：

- GlobalArtifactAdapter。
- ProjectArtifactAdapter。
- PhaseAdapter。
- GitInfoAdapter。

EvidenceNormalizer 負責跨來源的 conflict、duplicate、supersession、missing
與 warning；不負責執行 source command。

## Snapshot Model

Snapshot schema version 初始為 1。核心 snapshot 至少包含：

- schemaVersion。
- snapshotId。
- generatedAt。
- project。
- repository。
- activeExecutionPath。
- currentPhase。
- workflow。
- architecture。
- acceptanceCriteria。
- review。
- routing。
- evidence。
- warnings。
- nextRecommendation。

所有 normalized record 應 immutable，使用 record / final fields 與 defensive
collections 的語意。MVP 只需 memory snapshot，不使用 Java serialized
object 作 persistence contract。

## Refresh Model

MVP refresh lifecycle：

~~~text
Open PDCC
  → build read-only snapshot
  → display immutable ViewModel

User requests Refresh
  → background snapshot rebuild
  → validate / normalize
  → atomic snapshot replacement
  → SwingUtilities.invokeLater
  → replace ViewModel
~~~

Phase 9.3 決定初期只支援 startup load 與 manual Refresh，不做 auto polling。
Refresh 是 read-only observation，不是 workflow command。

如果 refresh 失敗，UI 可以保留上一個 immutable snapshot 供參考，但必須標示
其為 stale / Historical projection，不能假裝是本次 Current evidence。

## EDT Rule

File read、Git CLI、parsing、normalization 與 snapshot build 不得在 EDT 執行。

唯一允許在 EDT 執行的是：

- 接收已完成的 immutable snapshot。
- 原子替換 UI ViewModel reference。
- 更新 Swing components。

流程是 background worker → immutable snapshot → SwingUtilities.invokeLater
→ ViewModel replace。

## Forbidden Gameplay Dependencies

PDCC domain、reader、parser、adapter、normalize、snapshot 與 viewmodel 不得
import 或直接依賴：

- StockMarketModel。
- OrderBook。
- AccountLedger。
- UserAccount。
- RetailInvestorAI。
- trading strategy。
- simulation controller。
- simulation tick。

此限制不會修改 ADR-0001。OrderBook 仍是撮合與成交價格真相，
UserAccount / AccountLedger 仍是資金與持股真相。若未來真的需要 runtime
observation，必須另建 read-only port，不能把 gameplay object 直接注入 PDCC。

## Consequences

### Positive

- UI 不承擔 Markdown/TOML/Git parsing responsibility。
- Current、Historical、Pending、Superseded 與 Unknown 可以被清楚區分。
- Missing artifact、Review timeout、Dirty tree 與 routing actual unknown
  不會被誤顯示為 Passed。
- 可在沒有 gameplay runtime 的情況下顯示 Project workflow。
- Snapshot immutable，降低 UI component 修改 domain state 的風險。
- 初期不需要 JGit 或其他大型 dependency。

### Costs and Risks

- 需要維護 ArtifactRegistry、parser boundary 與 source precedence。
- Git CLI 依賴本機 Git 安裝、process timeout 與輸出格式穩定性。
- 目前 Project 沒有既有 TOML / Markdown parser dependency；Phase 9.4
  仍需另外決定可靠的 parser implementation。
- Evidence 不完整時，PDCC 必須大量呈現 Unknown / Pending / Not Verified。
- Artifact path、manifest 與 freshness policy 尚有 implementation detail
  需要在後續 Phase 決定。

## Compatibility

- 不修改既有 MainView primary tabs。
- 不改變 P7-C1、MapleStory gameplay、OrderBook、AccountLedger 或
  simulation semantics。
- 不覆蓋既有 Project working-tree change。
- 不把 PDCC 的 current snapshot 當作 domain save/config。
- 不把 Global model routing 寫入 Project workflow contract。

## Reopen Triggers

本 ADR 必須重新開啟或建立後續 ADR 的情況：

- PDCC 開始修改 workflow state。
- PDCC 開始啟動 Agent。
- PDCC 開始執行 Build/Test。
- PDCC 直接讀 gameplay runtime。
- PDCC 需要 DB persistence。
- PDCC 變成跨 Project standalone app。
- PDCC 需要 live event streaming。
- Artifact model 發生 incompatible schema change。
- UI 需要使用新的 source truth，且超出本 ADR 的 read-only boundary。

## Verification Requirements

後續 implementation 至少必須驗證：

- UI 不直接讀檔、parse TOML/Markdown 或跑 Git。
- Missing artifact 能維持 Missing / Pending / Not Verified。
- Review timeout 不會顯示 zero findings。
- Configured / Requested / Actual routing 不會互相替代。
- Dirty repository state 不會變成 Failed。
- parser / adapter exception 會落入安全的 Parse Error boundary。
- background refresh 不在 EDT 做 I/O。
- PDCC 不會取得或修改 market/account truth。

