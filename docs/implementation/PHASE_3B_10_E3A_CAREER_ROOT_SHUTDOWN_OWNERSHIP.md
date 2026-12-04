# Phase 3B.10 E3A — Career root shutdown ownership

## 狀態

`DONE_WITH_RESIDUAL_RISK`。本 Phase 的 root-owned Career lifecycle shutdown 實作與定向驗收完成；Career persistence、正式入口與 UI 維持關閉，E3A 與可玩循環仍未完成。

## Phase ID 與目標

- **Phase ID：** `PHASE_3B_10_E3A_CAREER_ROOT_SHUTDOWN_ADMISSION`
- **目標：** 關閉 root 已接管的 Career model 仍可被外部 alias 直接退休或關閉的生命週期漏洞，並確保 root 關閉及 constructor claim 失敗不留下無主、半初始化的可變 model。

## In Scope

- 為 `GameSessionRuntime` Career shutdown 建立獨立、一次性、綁定 root/model/generation/thread/use 的 permit 與 final bridge；一般 ACTIVE lifecycle operation 不取得 shutdown 權限，既有 RETIRED permit 維持成交 route detach 專用。
- 使用 constructor-fixed `StockMarketModel.isCareerInformationRestricted()` 取得專用 exclusive retirement lease；它等待既有帳務 writes 完成，並於 root/model retirement marker 後單向關閉後續 mutation admission。Gate 拒絕時 root、model、scheduler、subscription 都不改變。
- 維持 root → model 鎖序；在 shared mutation lease 釋放、model lifecycle lock 釋放後，再關閉 OrderBook 與其他 model resources；root lock 在 shutdown 流程完成或失敗處理前保持。
- 封鎖已由 root claim 的 Career model 對外 `retireSession()`／`close()`；未 claim Career model、Legacy、Sandbox、detached restore 及 Legacy publish 維持原有行為。
- 追蹤 model cleanup completion/failure；只在 cleanup 完整成功時將 root 設為 `CLOSED`。失敗後保持 `RETIRED` 並重報，不自動重試部分 cleanup。
- 讓 constructor 從 claim 到 scheduler 啟動成功或 claim failure cleanup 全程持有 root lock；只允許原 claim 身分回收該 constructor 自己成功取得的 Career model claim。
- 加入窄幅 lifecycle 測試與必要文件更新。

## Out of Scope

- Career save/load、publish/restore、新 Career 啟動、controller/UI、Gate B、E3B/E3C/E4。
- Legacy/Sandbox close/retire、V1/V2 Legacy publish 或 detached restore 的行為重構。
- 其他 E3A owner/alias inventory、交易結果/錯誤分類、撮合、帳務、存檔 wire 或玩法數值。
- 對已在鎖外執行的 trade consumer 做 drain 保證。

## Architecture Decision Reference

- [Career root-owned shutdown ADR](../architecture/adr-career-root-owned-shutdown.md)
- [Career model lifecycle callback ADR](../architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md)
- [E3A capture/durability gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md)

## Dependencies

- `GameSessionRuntime` 現有 lifecycle lock、generation 與 constructor claim permit。
- `StockMarketModel` 現有 model lifecycle lock、fixed Career information route、Career root permit 與 `CareerAccountMutationGate`。
- `OrderBook.close()` 必須在 shared gate lease 與 model lifecycle lock 釋放後執行；不得反轉 engine lock 順序。
- E3A persistence capability 仍為 fail-closed/unsupported；本 Phase 不依賴或開啟存檔。

## 受影響模組／檔案／契約

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：shutdown bridge/permit 驗證、fixed-route admission、外部 lifecycle guard、constructor claim identity、cleanup outcome。
- `StockMainAction/src/main/java/StockMainAction/model/user/CareerAccountMutationGate.java`：shutdown-only exclusive lease 與不可逆 `RETIRED` admission state。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：shutdown permit issuer、Career close flow、constructor lock/claim failure cleanup。
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerShutdownTest.java`（新增）：direct-call denial、正常 shutdown、checkpoint denial、claim collision 與必要 permit 負向案例。
- `docs/architecture/adr-career-root-owned-shutdown.md`：本 Phase Architecture Decision。
- `docs/architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md`、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`：交叉引用與目前差距。
- 本 Phase 文件：逐項記錄 acceptance evidence 與未驗證限制。

## Acceptance Criteria

1. 保留原 model reference 的呼叫端在 root-owned Career model cleanup 成功前直接呼叫 `retireSession()` 或 `close()`，會在任何 lifecycle/state/resource mutation 前被拒絕；cleanup 成功後重複 `retireSession()`／`close()` 為 no-op。未 claim Career model仍可直接關閉。Legacy/Sandbox、detached restore 與 Legacy publish 相容。
2. Shutdown permit 僅由 ACTIVE root 在持有 root lock 時簽發，綁定確切 root/model/generation/thread/use，且只能消耗一次。錯誤 model、generation、thread、用途及重用均拒絕；一般 ACTIVE operation 不取得 shutdown 權限，既有 RETIRED detach 權限不擴張。
3. Root shutdown 在 root → model lock 下使用 fixed Career route 取得 exclusive retirement lease；lease waits out current shared account mutations, remains held through root/model retirement markers, then closes the gate to future writes. Gate pending/commit unknown 時拒絕，且 lifecycle state、model retired/closed flags、scheduler 與 trade route 均保持不變。
4. Admission 成功後按 ADR 退休 root/model、停止 scheduler、detach 既有 trade route；OrderBook/resource cleanup 不持有 shared lease 或 model lifecycle lock。各可安全嘗試的 cleanup 都會執行並保留主要及 suppressed errors。所有必要 cleanup 成功後 root 為 `CLOSED`，重複 root/model close 安全 no-op；若 cleanup 失敗則保留錯誤、root 維持 `RETIRED`，後續 root close 明確重報且不恢復玩法。
5. Constructor 在 Career claim 後初始化或 scheduler 啟動失敗時，會在釋放 root lock 前停止已啟動 scheduler 並清理自己以 claim identity 標記的 model。對已由其他 root 擁有而 claim 失敗的 model 不做 retire/close，也不干擾其 Runtime。
6. `GameSessionRuntime` 成功關閉後，既有 `try (model; runtime)` 的資源關閉次序仍安全；Legacy publish、detached restore 與非 Career root close 保持既有行為。

## Implementation Evidence (2026-11-13)

- Production code now uses a shutdown-only permit, a terminal exclusive Career mutation-gate lease, root-owned cleanup state, and exact claim cleanup during constructor failure. Direct `StockMarketModel.retireSession()`／`close()` calls reject before mutation while a Career root owns the model; after successful root cleanup both are no-op.
- Clean build and focused test evidence: `mvn -q "-Dtest=GameSessionRuntimeCareerShutdownTest,CareerAccountMutationGateTest,GameSessionRuntimePublishTest" test` passed **22/22** (shutdown 6/6, mutation gate 11/11, Legacy publish 5/5); `mvn -q -DskipTests compile` passed. Cases cover alias denial, permanent post-close account-mutation denial, pending-checkpoint refusal and retry, second-root collision, post-scheduler constructor failure cleanup, cleanup failure/re-report without retry, retirement-gate admission, Legacy close retry compatibility, and Legacy publish behavior.
- 2026-11-13 fixture follow-up: all root-owned market-open cases in `StockMarketModelCareerCloseTest` and `StockMarketModelCareerLifecycleTest` now use `GameSessionRuntime.openCareerMarket(expectedGeneration, expectedDay)`; model-only cases retain the model API. The focused command `mvn -q "-Dtest=StockMarketModelCareerCloseTest,StockMarketModelCareerLifecycleTest" test` passed **20/20** (Close 9/9, Lifecycle 11/11), superseding the earlier precondition-only failure.
- Terra Max independent review: **PASS**, no unresolved P0/P1/P2. The initial P2 finding (Legacy cleanup retry regression) was fixed by limiting no-retry to fixed Career roots; its fail-once regression case and the 22-test targeted rerun passed.
- Adversarial wrong-thread/model/generation permit reuse was not invoked dynamically because permit construction is private; issuer, binding checks, and one-use consumption were reviewed at source. Detached-restore replay was also not run.
- Full Maven suite, UI acceptance, Career persistence/startup, and live gameplay were not run or enabled. The focused close/lifecycle result does not certify persistence, application launch, or overall playability.

## Test Strategy

只新增或執行針對本 Phase 的驗收，不跑完整 Maven suite 或 UI：

- `GameSessionRuntimeCareerShutdownTest` 驗證持有 alias 的 direct close/retire 被拒絕且 model/root 仍可操作、正常 root shutdown、gate pending 拒絕且狀態不變、重複 close，以及第二個 Runtime claim 同一 Career model 失敗時第一個 Runtime/model 不受影響。
- `CareerAccountMutationGateTest` 驗證 exclusive retirement waits for current mutation holders, rejects pending/unknown checkpoints without changing gate state, and rejects all later shared/exclusive admissions after retirement.
- permit 的 generation/thread/use/重用拒絕以最小定向測試或可定位 source evidence 證明；不得新增 production permit issuer/bypass 只為測試。
- 以單一 package-private/test-only seam 注入 constructor scheduler-start failure 與一個 cleanup failure，確認只清理精確 claim、best-effort cleanup、錯誤保留、`RETIRED`/重報結果；不得新增 public hook 或通用 failure-injection framework。
- 執行 Java production/test compile 與本 Phase 定向測試，再做 scoped `git diff --check` 和 source search。
- 獨立 Reviewer 核對 ADR、Phase、變更範圍、鎖序、失敗路徑、Legacy/restore/publish 相容性及 rollback；完整 Maven suite/UI 不屬本 Phase。

## Expected Evidence

- Focused test 結果逐項對應 AC 1、3、4、5、6；無法安全動態注入的 permit/error 分支明確列出。
- `mvn -q -DskipTests compile` 及對應目標的 `test-compile`/定向測試結果。
- Source check 證明 shutdown-only issuer/bridge 為 private/final boundary、fixed-route gate 檢查存在、OrderBook cleanup 位於 gate/model lock 外、外部 lifecycle calls 受 guard、constructor failure cleanup 綁定精確 claim。
- Scoped diff 與獨立 Reviewer 結果；不以 compile 代替 lifecycle 行為驗收。

## Risks

- Permit scope 或 claim identity 驗證錯誤可能讓一般 model operation 取得 shutdown 權限，或錯誤清理其他 root 的 model。
- Gate write lease、model lifecycle、OrderBook engine lock 的順序錯誤可能造成 close/capture deadlock；gate lease 必須在 engine lock 前釋放。
- Shutdown 中非致命 cleanup 失敗會留下 `RETIRED` model；本 Phase 不自動重試不確定是否 idempotent 的 cleanup。
- Worktree 已含大量既存修改與 untracked source；Git HEAD 無法單獨重建所有檔案的修改前基線，需以本次 scoped diff 與 pre-edit source evidence 限定歸因。

## Rollback

若 shutdown permit、gate admission 或鎖序不符 ADR，停用 Career root shutdown 呼叫路徑並維持 Career startup/persistence 關閉。不得重新開放已 claimed Career model 的外部 direct close/retire；Legacy、Sandbox、restore 與 Legacy publish 保持原有路徑。

## Open Questions

- 架構與行為政策已由 ADR 定案；無待使用者決定的玩法數值。
- Failure injection 僅可用本 Phase 單一 package-private/test-only seam；不得加 public hook 或通用注入框架。

## Implementer Boundary

- 只修改本 Phase 列出的 model/runtime lifecycle、必要 test、ADR/gap/inventory/phase 文件。
- 不重做已完成的 Career trade error boundary；不改撮合、帳務、save wire、Career persistence/startup、Legacy publish、restore、controller 或 UI。
- 先維持 root → model 鎖序；在 OrderBook/resource cleanup 前釋放 gate lease 和 model lifecycle lock。
- 若需要新增 RETIRED generic authority、放寬 externally supplied callback、改變 Legacy/Sandbox/restore/publish contract，停止並回到 Architect/Planner。
