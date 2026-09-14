# Phase 9.4 — PDCC Core Implementation Report

## 1. Phase Scope and Status

- Phase ID：Phase 9.4
- Implementation path：Architecture → Phase Specification → Implementer → Verification → Reviewer → Rework → Re-review
- Architecture reference：ADR-0002（PDCC read-only boundary）
- Scope：只建立 immutable PDCC core 到 ViewModel 的資料管線；不包含 Swing UI、workflow mutation、Agent control 或 snapshot persistence。
- Current status：Phase 9.4 Done；最新 direct verification 與同一位獨立 Reviewer 的最後 Re-review 均通過。
- Review gate（首輪）：`BLOCKED BY P0-P1`，P0 = 0、P1 = 9、P2 = 3、P3 = 0。
- Final Review gate：`PASS`，P0 = 0、P1 = 0、P2 = 0、P3 = 0。
- Rework：已依歷次 P1/P2 findings 完成修正，並完成最後 Re-review。

## 2. Baseline and Ownership

Implementation 開始時工作樹已經 dirty。既有 gameplay、strategy、model、UI、tests 與 architecture 文件變更均視為使用者所有；本 Phase 未 reset、clean、checkout、stash、move、format 或覆蓋這些變更。

本 Phase 只新增／修改下列允許範圍：

- `StockMainAction/src/main/java/StockMainAction/devtools/workflow/**`
- `StockMainAction/src/test/java/StockMainAction/devtools/workflow/**`
- `StockMainAction/pom.xml` 中單一 TOML dependency
- 本 Phase implementation report

未修改 Global `AGENTS.md`、Global Skills、Global Agent TOML、Global `config.toml`、Global `default.rules`、P7-C1 gameplay source、Swing UI 或其他 Project guidance。

## 3. Implementer and Reviewer Routing Evidence

- Implementer：曾成功建立 1 個 Worker，requested routing 為 `gpt-5.6-sol / medium`；此 runtime 未提供可獨立確認的實際 model entitlement，因此不宣稱實際 Sol Medium。
- Reviewer：同一位獨立 Reviewer，requested routing 為 `gpt-5.6-sol / high`；首輪已完成並回報 findings，實際 model entitlement 仍未由 runtime 另行揭露。
- Re-review：使用同一位 Reviewer，不建立第二位 Reviewer；最後 targeted Re-review 已完成並 PASS。
- 沒有建立 `implementer.toml`、`model-routing.toml`、`role-model.yaml` 或其他自創 routing schema。

## 4. File and Dependency Scope

- Main source：39 個 `devtools/workflow` Java files。
- Test source：7 個 Java files，其中 `P7C1Fixture.java` 是 fixture helper；可執行測試為 6 個 `*Test` classes。
- POM：只加入 `org.tomlj:tomlj:1.1.1` 5 行 dependency block。
- 未加入 Swing、AWT、JGit、workflow mutation library 或其他非必要 dependency。

## 5. Package Structure

| Package | Responsibility |
| --- | --- |
| `domain` | Immutable snapshot、phase、workflow、architecture、Acceptance Criteria、review、routing、evidence、conflict、warning、repository、executor records 與 enums |
| `registry` | Caller-injected project/global/workflow roots、bounded search policy、artifact entry/reference |
| `reader` | Bounded、timeout-protected、strict UTF-8 artifact read；包含 lexical 與 real-path containment |
| `parser` | 集中的 Markdown parser 與 formal TOML parser；只輸出 allowlisted data |
| `adapter` | Global、Project、Phase 與 read-only Git adapter |
| `normalize` | Secret redaction、duplicate/current-conflict preservation、snapshot warnings |
| `snapshot` | 以明確 root 與 registry 組裝 immutable snapshot |
| `viewmodel` | 純 immutable UI-facing projection；不讀檔、不執行 Git、不 parse、不接觸 Swing/AWT/gameplay |

## 6. TOML Parser Decision

Phase 9.4 要求 formal TOML parser，且禁止以 regex／split 取代 TOML semantics。既有 dependency 沒有合適 parser，因此加入 `org.tomlj:tomlj:1.1.1`，並將 parser 隔離在 `TomlArtifactParser`。

Parser 只讓 model、reasoning、role、name 等 allowlisted 欄位離開 boundary；credential、token、password、API key、private key 等值不輸出，parser evidence 與 normalizer details 也會 redaction。未複製任何 secret 原文。

## 7. Domain Model and Immutability

`domain` 使用 records、不可變 List／Map 與明確 enum。Workflow status 軸彼此分離，包含 implementation、verification、review、finding severity、routing validation、repository state 與 `WorkflowStage.UNKNOWN`。

缺少 evidence 時維持 `UNKNOWN`、`MISSING` 或 `PENDING`；不可由缺少資料推論 PASS、Done 或零 findings。ViewModel 不持有 source artifact mutable state。

## 8. Artifact Registry

- 所有 project/global/workflow roots 由 caller 注入；沒有 username 或 current-working-directory fallback。
- 支援 `EXACT_PATH`、`FIRST_EXISTING`、`OPTIONAL`、`GLOB_WITH_LIMIT`、`EXPLICIT_MANIFEST`。
- 不做 recursive scan；glob 僅在指定 directory、指定 result limit 內執行。
- 排除 `.git`、`target`、`logs`、`build`、`dist`、`out`、`generated`、`node_modules` 與 binary extensions。
- lexical path 與 symlink real-path 都必須留在允許 root；unsafe path 轉成 unavailable artifact 與 blocking warning，不讓 UI 取得 unchecked traversal exception。

## 9. Reader Safety

`ArtifactReader` 以 UTF-8 decoder 的 `CodingErrorAction.REPORT` 拒絕 malformed／unmappable input，不使用 replacement character。讀取前後均受 max byte count、timeout、allowed-root 與 real-path containment 約束；bounded stream 不會在檔案變大後以 `readAllBytes()` 無上限讀取，timeout 會取消 future。

encoding 不確定或 corruption 時不做 destructive rewrite；此 Phase 沒有改寫任何既有 script。

## 10. Read-only Git Adapter

`ProcessBuilderGitCommandRunner` 只接受固定 allowlist：`git rev-parse --abbrev-ref HEAD`、`git rev-parse --short HEAD` 與 `git status --porcelain=v1 -z --untracked-files=normal` 等 read-only probes。

命令使用固定 argument list，不經 shell；有 bounded output、timeout、exit-code handling，並設定 `GIT_OPTIONAL_LOCKS=0`、`core.fsmonitor=false`，降低 read-only status 觸發 repository lock／fsmonitor side effect 的風險。Git unavailable、timeout、non-zero 會轉成 `UNAVAILABLE` 與 warning。

## 11. Markdown Parser

Markdown parsing 集中於 `MarkdownArtifactParser`。parser 追蹤 opening fence 的字元與長度，只接受相容 closing fence；不把 code fence 內的 headings、tables 或 checklist 當成 workflow evidence。Acceptance Criteria checklist 只接受位於 Acceptance Criteria section 的項目，單純 checked checkbox 不足以形成 verification PASS。

Phase parser 另處理 implementation／verification status、explicit current stage、BUILD／TEST／WORKFLOW_VALIDATION evidence、architecture gate、review lifecycle、finding table 與完整 zero-finding evidence；未有足夠 evidence 時保留 Unknown／Pending。

## 12. Formal TOML Parser

`TomlArtifactParser` 使用 tomlj AST，不以字串 regex 解析 table 或欄位。missing model／reasoning、malformed TOML、unknown role、credential-bearing input 均會保留 parse evidence／warning，但不輸出 secret value。

## 13. Global / Project / Phase / Git Adapters

- Global／Project adapter 只讀取 registry 指定 artifact。
- `AGENT_CONFIG` 會依實際 resolved／expected path 與 global root 分辨 Global／Project，不把 Project `AGENTS.md` 誤當 Global。
- Phase adapter 以 Phase ID、field、scope、semantic subject、provenance 與 SHA-256 evidence 產生 field-level records。
- Git adapter 只提供 repository observation，不提供 workflow authority 或 mutation。

## 14. Evidence Normalization and Precedence

Normalizer 不以「最新檔案」作全域勝者。每個 field 依 semantic subject、phase、field、scope、provenance、timestamp 與 ownership 判定 current／historical／pending／superseded；current 同值可合併，current 不同值保留 conflict 與 blocking warning。

duplicate evidence 不會靜默丟棄；source path、artifact id、summary、details、semantic metadata、superseded reference 等進入 normalizer 前後都經過 redaction。Current ownership、value、temporal conflict 均保留可定位 evidence。

## 15. Snapshot Builder

`ProjectWorkflowSnapshotBuilder` 要求：

- descriptor root 必須與 registry project root 完全一致；
- descriptor 必須標示 read-only；
- execution path 可為 `UNKNOWN`；此時保留 snapshot 並產生 blocking warning，不得猜測具體 path；
- phase field evidence、adapter evidence、Git observation 與 warnings 必須經 normalizer；
- 不得因 artifact 缺失、review 未完成或 Git dirty 自行宣告 workflow failure。

snapshot 只表達 observation 與 deterministic projection，不修改 phase、goal、agent、Git 或任何 source artifact。

## 16. ViewModel Projection

`ProjectWorkflowViewModel` 是純 immutable projection。Header 使用 descriptor 的 read-only value；review findings 只有在 review completed 且 findings evidence complete 時才計數，否則維持 Unknown／blocking semantics。ViewModel 不含 file I/O、Git command、parser、Swing、AWT 或 gameplay dependency。

## 17. P7-C1 Fixture

Fixed-clock `P7C1Fixture` 覆蓋：

- `ExecutionPath.ARCHITECTURE`；
- Architecture node 與 Architect executor；
- Architecture Decision evidence 為 pending，既有 conditional acceptance 不被誤當成 ADR artifact 完成；
- Planner node 為 conditionally approved evidence；
- Implementation = `INCOMPLETE`、Verification = `BLOCKED`；
- Review = `NOT_REVIEWED`，last attempt = `TIMEOUT`；
- P0/P1 finding counts 在未完成 review 時為 Unknown；
- configured/requested Sol Medium 與 actual model/reasoning Unknown 分離；
- repository dirty 且 attribution uncertain，但不映射為 workflow failure。

## 18. Verification Evidence

### Direct Java Verification

以 Java 17、UTF-8 直接編譯目前最新 source/test：

```text
CORE_JAVAC_EXIT=0
TEST_JAVAC_EXIT=0
JUnit version 4.11
OK (42 tests)
JUNIT_EXIT=0
```

執行的 6 個 `*Test` classes：ArtifactParser、ArtifactRegistryReader、EvidenceNormalizer、GitInfoAdapter、P7C1Fixture、ProjectWorkflowSnapshotBuilder。`P7C1Fixture.java` 是 helper，不是 test class；不會被測試 runner 單獨執行。最新測試涵蓋 required artifact、compound credential、fence marker、status／temporal conflict、exact phase／ADR identifier、table／checklist Acceptance Criteria、scoped AC status、duplicate conflict、Architecture／Execution Path Done gate、OPEN P1 review 與 Git unavailable projection。

### Maven Verification

較早的 Maven compile／test 結果發生在最後一輪 rework 前，不能當作目前 source 的最終證據。最新 `mvn clean compile`／compile 嘗試在 Maven 寫入 `StockMainAction/target/maven-status` 前後受 Windows 中文 working-tree path mojibake 影響而失敗；失敗位置是 Maven generated status storage，不是 Java compiler source error。Target 只屬於 generated output，未以 destructive Git command 觸及 source 或使用者變更。

因此本 report 不宣稱目前 Maven PASS；目前可信的最新驗證是上列 direct `javac`／JUnit PASS。完整 gameplay suite 也未執行，因不在 Phase scope。

### Static Scope Checks

- core/test workflow tree 無 `javax.swing`、`java.awt`、gameplay、`StockMarketModel`、`OrderBook`、`AccountLedger` 等 forbidden imports。
- core Git adapter 無 mutating Git command，ProcessBuilder 使用 fixed argument list。
- POM diff 只有 `org.tomlj:tomlj:1.1.1` dependency。
- 未建立 `implementer.toml`、routing schema、Global/Project AGENTS 或 UI integration。

## 19. Acceptance Mapping

| Requirement | Result / Evidence |
| --- | --- |
| Immutable domain model through ViewModel | Implemented；immutability 與 P7 fixture tests pass |
| Registry and bounded SearchPolicy | Implemented；injected roots、traversal、bounded glob 與 generated-directory exclusion tests pass；real symlink matrix remains residual |
| Strict UTF-8 reader | Implemented；valid／invalid／missing／unavailable paths tested；oversized／read-timeout runtime matrix remains residual |
| Read-only bounded Git adapter | Implemented；NUL／Unicode／rename、allowlist、timeout、non-zero paths tested |
| Central Markdown parser | Implemented；heading、status、table、fence marker、redaction tested；非-AC checklist 的 adapter-level matrix remains residual |
| Formal TOML parser | Implemented with tomlj；malformed、missing fields、unknown、credential redaction tested |
| Global/Project/Phase/Git adapters | Implemented；snapshot-builder and field evidence exercised |
| Evidence precedence and conflict | Implemented；historical／pending／superseded／ownership conflict preserved |
| Immutable snapshot builder | Implemented；root/read-only/UNKNOWN execution-path contracts tested |
| Pure ViewModel | Implemented；unknown review count、read-only header、dirty projection tested |
| Deterministic P7-C1 fixture | Implemented；fixed clock/snapshot ID and required states tested |

## 20. First Review Findings and Rework

第一次獨立 Reviewer 發現 9 個 P1、3 個 P2；沒有 P0。後續 re-review 依序回報 6 個 P1／6 個 P2、3 個 P1／3 個 P2、2 個 P1／1 個 P2；各輪均沒有 P0。最後 re-review 回報 P0 = 0、P1 = 0、P2 = 0、P3 = 0，Reviewer Gate = `PASS`。已完成的主要 rework：

- Git probe 加入 lock/fsmonitor safety environment 與 forced process cleanup。
- 補上 field-level semantic precedence、current/historical/pending/superseded、ownership/value/temporal conflict preservation。
- 補上 implementation／verification／review current-stage evidence，缺資料不再使用 generic optimistic fallback。
- Review findings 改為解析 evidence；沒有 explicit zero-finding evidence 時不顯示零。
- SecretRedactor 補強 quoted key、CLI `--token value`、PEM private-key、prefixed credential names 與 metadata boundary。
- Markdown parser 排除 fenced code 與非 Acceptance Criteria checklist；checked checkbox 不再單獨代表 PASS。
- Architecture status parser 先辨識 conditional acceptance，避免將 `conditionally accepted` 誤判成 `ACCEPTED`。
- Snapshot builder 驗證 descriptor root/read-only；glob 做 real-path containment。
- Glob artifact 依 resolved／expected path 與 ArtifactType 決定 TOML parser，避免 directory expectedPath 被當成 Markdown。
- Reader 使用 bounded stream 與 future cancellation；unsafe registry path 轉 unavailable/blocking warning。
- required policy 傳入 ArtifactReference，required missing 會產生 blocking warning；Git unavailable 會投影為 `UNAVAILABLE`。
- UNKNOWN execution path 會保留 snapshot 並附 blocking warning，不再以 exception 中止 read-only refresh。
- implementation report 的一般 `Status: PASSED` 不再直接視為 Verification PASS；需有明確 verification／test／build／result evidence。
- Phase ID 與 ADR ID 改採 canonical exact matching，避免相鄰或帶 suffix 的 identifier 誤配；regression 也確認錯誤 Phase／ADR 不產生 current-phase conflict。
- Acceptance Criteria 支援具名 table；verification 僅讀取 identifier／status cell，使用精確 allowlist、完整 identifier boundary，並對重複／跨 artifact conflict 做保守聚合。
- Architecture status 改採安全的 qualified-status parsing；Architecture path、UNKNOWN execution path、rejected／missing ADR 均不能繞過 DONE gate。
- 明確 DONE evidence 未通過 gate 時產生 `INVALID_DONE_EVIDENCE` blocking warning；補上合法 DONE positive path 與 Architecture／Execution Path regression tests。
- 更新 report 與測試證據，避免沿用舊的 15-test／22-test／24-test／31-test 數字。

各輪 Reviewer 結論已保留於 task review history；最後由同一 Reviewer 完成 targeted Re-review，確認最新 test assertion、report evidence 與 production fixes 無回歸。

## 21. Current Review Gate and Done Criteria

目前已滿足 Done。最後 Re-review 已重新比對：Phase Specification、ADR-0002、Git Diff、Test Evidence、Regression Risk、Edge Cases、Error Handling、State Consistency 與 Scope Creep。

只有以下全部成立，Phase 才可 Done：

- Acceptance Criteria 逐項有結果；
- direct test／必要 build evidence 完成，未驗證項目已記錄；
- Git diff 位於批准 scope；
- Reviewer 完成且沒有未解決 P0/P1；（PASS）
- 必要 Re-review 完成；（PASS）
- residual risk、rollback、follow-up 已記錄。

## 22. Residual Risk

- Maven 在此 Windows 中文 path 的 generated status storage 仍可能失敗；direct javac／JUnit 已通過，但 Maven integration 尚未取得最新 PASS。
- 未在真實外部 Git repository 執行完整版本差異矩陣；目前以 fake runner／unit tests 覆蓋 command、parsing、timeout、non-zero paths。
- Markdown parser 針對已註冊 workflow structure，不是完整 CommonMark AST；新增 source variant 需補 parser tests。
- Freshness threshold、stale snapshot UI interaction 與 live runtime routing evidence 不在本 Phase contract。
- Worker 的實際 Sol Medium entitlement、Reviewer 的實際 Sol High entitlement 未由 runtime 輸出獨立證明。
- 工作樹仍含既有未提交變更，attribution risk 持續存在；本 Phase 沒有整理或覆蓋它們。

## 23. Rollback Boundary

Rollback 只能移除本 Phase 新增的 `devtools/workflow` source/test trees、本 report，以及 POM 中單一 `tomlj` dependency block；不得 reset、clean、checkout 或刪除其他既有使用者變更。此 boundary 不包含 Phase 9.2／9.3 文件、P7-C1 gameplay、Global workflow 或 UI。

## 24. Deferred Items and Phase 9.5 Readiness

本 Phase 未實作：JFrame、OverviewPanel、WorkflowPanel、MainView／ControlView、Tools menu、Swing refresh worker、`.pdcc/artifacts.json` manifest、gameplay runtime integration、workflow mutation、agent control、snapshot persistence。

Phase 9.5（UI integration）仍不可自動開始，必須由使用者另行確認；本 Phase 雖已完成，Maven generated-status path issue 與 live routing evidence 仍應列入後續 UI Pilot residual risk。
