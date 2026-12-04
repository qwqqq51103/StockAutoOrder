# Phase 3B.10 E3A.7：Career currentModel fail-closed

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Source-only acceptance review 對 AC 1–6 全數 PASS，且 Terra Max 獨立複審沒有未解 P0–P3。`GameSessionRuntime.currentModel()` 依 immutable Career information route 拒絕回傳 live model；legacy Controller 的 model-taking constructors 在建立 root 前拒絕 Career。動態 denial、非 Career 相容性與 root／scheduler 副作用仍未驗證；此 child 不代表 E3A.7 Gate A/B 完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_CURRENT_MODEL_FAIL_CLOSED`

## Goal

封閉 Career 一般呼叫端透過 `GameSessionRuntime.currentModel()` 取得 live model 的入口，同時避免不支援的 legacy Controller 注入在拒絕前留下 root ownership 或 scheduler side effect。

## In Scope

- 在 `GameSessionRuntime.currentModel()` 原有 `lifecycleLock` 與 `ensureUsable()` 之內擷取目前 model 一次；使用其 constructor-fixed `isCareerInformationRestricted()` route 拒絕 Career，GENERAL 原樣回傳。
- `StockMarketController` 的兩個 model-taking constructors 在建立 `GameSessionRuntime` 前 fail closed；existing-runtime constructor 不關閉／修改外部擁有的 runtime。
- 更新既有 `CareerCapturePermitTest` 中依賴 Career `currentModel()` 成功回傳的 assertion，改為驗證拒絕，不新增 production alias。
- 更新 E3A.7 ADR、gaps、owner inventory 與本 Phase 證據。

## Out of Scope

- Career Controller model injection、UI／View 遷移或正式 Career launch。
- 新增 `isCurrentModel` identity oracle、caller callback、token-to-model escape 或 expected-generation intelligence query。
- Session publication listener、`ModelListener`、其他 raw getters／diagnostics、persistence、restore/publish。
- 移除或改寫 deprecated `PublicMarketIntelligenceRuntime` 的 GENERAL 行為。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md` 的 Career raw-information boundary；其 addendum 說明 live model denial、consumer 相容與 constructor side-effect 邊界。
- `docs/architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md`：root lifecycle lock 與 fixed-purpose query boundary。
- `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`：E3A.7 完成不等於 Career launch、persistence 或 playable loop 完成。

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` 是 final-backed constructor-fixed route。
- `GameSessionRuntime.readPublicMarketIntelligence()` 是正式 detached query；deprecated `PublicMarketIntelligenceRuntime` 在 repository 沒有建構／讀取 callsite。
- Career persistence／restore／publish 仍 fail closed；Career Controller 仍不支援，現有 Controller constructor 更早 fail closed。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：`currentModel()`。
- `StockMainAction/src/main/java/StockMainAction/controller/StockMarketController.java`：兩個 model-taking constructors 的 root 建立前檢查。
- `StockMainAction/src/test/java/StockMainAction/model/CareerCapturePermitTest.java`：既有 Career alias assertion 改為拒絕契約。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件。工作樹有大量既存 dirty/untracked files；本 Phase 僅認領列明目標 hunks。

## Acceptance Criteria

1. `currentModel()` 仍先取得 root lock 並執行 `ensureUsable()`；在同一鎖內讀取一次 current model，再以 immutable Career route 判斷。
2. Career 呼叫不回傳 live model，拋出 `IllegalStateException`；GENERAL／Legacy／Sandbox 保留原有回傳物件與錯誤順序。
3. Deprecated intelligence adapter 保持 GENERAL identity validation；Career 使用該舊 API 會 fail closed；不新增 model identity oracle 或 callback。
4. 兩個 `StockMarketController(StockMarketModel, ...)` constructors 在 new root 前拒絕 Career；不 claim model、不啟動/接管 scheduler。Constructor 收既有 runtime 時，只讓 `currentModel()` 拒絕，不 close 或修改該 runtime。
5. `CareerCapturePermitTest` 不再要求 Career public `currentModel()` 成功；其他測試既有 GENERAL／Legacy／RESTORING 使用不變。
6. 不宣稱 Career Controller、E3A.7、Gate A/B、Career persistence 或 E4 playable loop 已完成。

## Test Strategy

- 依使用者「不要過度驗證」要求，不新增或執行測試；只更新一個既有 Career assertion 以符合新 raw-access 契約。
- 執行 production compile、targeted source/caller checks 與 scoped `git diff --check`；不啟動 UI、模擬或完整測試套件。
- 測試 assertion 的執行結果、root claim/scheduler 動態副作用及 GENERAL／Legacy 行為仍未驗證。

## Expected Evidence

- Source check 確認 current model guard 位於 lock 與 `ensureUsable()` 之後、回傳之前；Career route 不回傳 model。
- Source check 確認兩個 model-taking Controller constructors 在 new root 前共用 Career preflight；existing-runtime constructor 不 close runtime。
- Compile 成功；獨立 Reviewer 無未解 P0/P1。

## Implementation Evidence and Review

- `mvn -q -DskipTests compile` 與 `mvn -q -DskipTests test-compile` 成功；targeted source check 確認 Career guard 位於 model return 前，兩個 Controller model constructors 經 preflight 後才建立 root，existing-runtime constructor 不關閉 runtime；scoped `git diff --check` 通過。
- 獨立 Reviewer 未發現可行動 P0/P1；確認 GENERAL／Legacy 回傳順序、root lock 和 deprecated adapter 的 GENERAL identity path 保留。`currentModel()` 與 adapter 均不提供 expected-generation check，亦不在本 Phase 增加該契約。
- 當時測試未執行，runtime denial 與 root/scheduler side-effect 尚未動態驗收；因此該次 compile/source review 將 Phase 留在 `PENDING_ACCEPTANCE`。`GameSessionRuntime.java` 是工作樹 untracked，無法只靠 Git diff 重建完整 before/after。

## Source-only Acceptance Review (2026-11-13)

依本 Phase 明定的「不新增或執行測試」範圍，完成 AC 1–6 的 source/callsite reconciliation，沒有改 production：

1. **PASS — source.** `GameSessionRuntime.currentModel()` acquires `lifecycleLock`, calls `ensureUsable()`, reads `current` once, then checks the model's final-backed `isCareerInformationRestricted()` route before returning.
2. **PASS — source; runtime residual.** Career throws the documented `IllegalStateException` before returning the reference; non-Career returns the same captured model. The historical lock/usable ordering is preserved. General/Legacy/Sandbox runtime identity behavior was not executed.
3. **PASS — source/callsite.** The deprecated `PublicMarketIntelligenceRuntime` retains its GENERAL identity comparison and calls `currentModel()`; Career use therefore rejects before comparison. No production construction/callsite of this deprecated adapter was found. No new Career identity oracle or callback was added.
4. **PASS — source.** Both model-taking Controller constructors delegate to `createControllerRuntime()`, whose null check and fixed Career-route rejection precede `new GameSessionRuntime(candidate)`. The existing-runtime constructor stores the supplied reference, then calls `currentModel()` before listener registration or later setup; a Career rejection does not close the externally owned runtime. Root-claim and scheduler side effects were source-inspected, not dynamically observed.
5. **PASS — test-source/scope.** `CareerCapturePermitTest` now expects `runtime.currentModel()` to throw within its Career fixture; other repository GENERAL/Legacy/RESTORING uses remain unchanged by this slice. The assertion was not executed, as required by this Phase's test strategy.
6. **PASS — scope.** No Controller Career launch, publish, persistence, Gate B, or E4 playable-loop claim was added.

Residuals: runtime Career denial and non-Career compatibility, Controller constructor no-claim/no-scheduler side effects, and deprecated adapter behavior were not dynamically tested. Neither `currentModel()` nor the deprecated adapter provides an expected-generation check; the typed intelligence query has no expected-generation parameter and this Phase does not claim one. The production source file is untracked in the current worktree, so Git HEAD cannot reconstruct the exact pre-Phase implementation baseline. No test, full Maven suite, or UI was run for this source-only review. Terra Max independent review found no unresolved P0–P3 and accepts this `DONE_WITH_RESIDUAL_RISK` source-only child result; overall E3A.7 Gate A/B remain incomplete.

## Risks

- `GameSessionRuntime.java` 為工作樹 untracked，無法單靠 Git HEAD 重建完整修改前來源；Reviewer 必須限於 current source、targeted callsite 清單及 Phase scope。
- `StockMarketController` 仍不支援 Career；此 Phase 只避免錯誤注入造成 root ownership/scheduler side effect，不提供 Career UI 或 gameplay entrypoint。
- Deprecated adapter 的 Career source-level 行為變為拒絕；repository 無實際呼叫者，workspace 外呼叫者未知。
- Career runtime denial 與 pre-root no-side-effect 尚未有執行證據；測試未跑。

## Rollback

回退 `currentModel()` guard 會重開 Career live-model alias，必須同步將 E3A.7 標回未完成並維持 Career gate。不得以 public identity checker、model callback 或 permit 重新提供 live model。

## Open Questions

- Career Controller 未來若需啟動，必須另遷移 model injection、listeners、statistics 與 raw consumers；不可恢復對 `currentModel()` 的直接使用。
- 若情報查詢需要 expected-generation 保證，需另定 fixed-purpose root query；現有 public-intelligence read 不宣稱 expected-generation check。

## Implementer Boundary

只改上述兩個 production API 邊界、既有 Career test assertion 及列明文件；不改視圖、listener contract、publish、persistence 或市場玩法。保留所有既存 dirty work。
