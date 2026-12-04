# Phase 3B.10 E3A.7 Gate A：Career Model Lifecycle Callback Boundary

## 狀態

`DONE_WITH_RESIDUAL_RISK`。本 child Phase 的定向行為驗收與 source reconciliation 已完成，獨立複審沒有未解 P0–P3。尚未涵蓋所有 root helper 的動態矩陣、真實非同步 delivery race、實際 publish 後 permit generation mismatch、Career-origin permit 與 workspace 外呼叫者。這個狀態只表示 lifecycle callback child slice 完成，不代表 E3A.7／Gate A、Gate B 或 Career persistence 完成。

## Goal

Career 不再讓一般呼叫端提供的 `Supplier`／`Function` 在 root 或 model lifecycle lock 內執行。`GameSessionRuntime` 內部操作改走 root 私有 helper 與短效、用途受限的授權橋接，同時保留 root → model 鎖序、generation 檢查和既有原子範圍。Legacy、Sandbox、detached restore 及 V1/V2 Legacy publish 保持原有行為。

## Current Evidence

- [Lifecycle callback ADR](../architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md) 決定保留公開 `withSessionLifecycle(Supplier)` descriptor 與 `final`，Career 一般 Supplier 在取得 model lock 前拒絕。
- 非 Career 的 `StockMarketModel.withSessionLifecycle()` 路徑先 null-check，再取得 model lock、檢查 closed／retired，最後執行 Supplier；NEW_CAREER 路徑則在 null-check 後、取得 model lock 前拒絕。
- 遷移後 production 的 `withSessionLifecycle(Supplier)` 呼叫只剩五處：Runtime 兩個公開 Function overload 的 Legacy／Sandbox 執行路徑、V1/V2 Legacy publish 的舊／新 model 邊界，以及 detached restore service。Constructor claim、route install/check/detach、persistence policy 與 speed 已走專用 bridge。
- Runtime 的 tick、query/workspace、research、trade、speed、policy 與 route 操作已改由 private `withRootOwnedSession` helper 進入 model。兩個公開 `withCurrentSession(Function)` descriptor 保留，Career 會在呼叫外部 Function 前拒絕；Legacy／Sandbox 仍走原 callback。
- 2026-11-12 固定路由補強：上述兩個公開 overload 現以 `model.isCareerInformationRestricted()` 判斷是否拒絕，避免 mutable `sessionOrigin` 變更後重開外部 callback。model 內部的 Career lifecycle 操作路徑維持原有來源判斷與 permit boundary。
- `closeLocked()` 先把 root 設為 `RETIRED` 再 detach 成交路由；只有這項 detach cleanup 可使用 RETIRED 專用 permit。
- `GameSessionSnapshotRestoreService` 在 RESTORING／detached candidate 上使用 Supplier 完成整段 restore，必須保持不變。
- 本 lifecycle Phase 開始時 `StockMarketController` 有五個、`MarketInterventionService` 有一個 root Function consumer；其後 [Controller News Sandbox policy query slice](PHASE_3B_10_E3A_7_NEWS_SANDBOX_POLICY_QUERY.md) 遷移一個純查詢，透過 `StockMarketModel` final policy accessor 讀取 model-owned policy，現剩四個 Controller callback callsites。Career callback 仍會被拒絕，本 Phase 不遷移 Controller 或啟動 Career UI。
- Career 測試呼叫點包含 `CareerCapturePermitTest`、`StockMarketModelCareerLifecycleTest`、`StockMarketModelCareerCloseTest`、`GameSessionRuntimeCareerMutationAdmissionTest`、`GameSessionRuntimeCareerCallbackBoundaryTest` 與 `GameSessionRuntimeCareerShutdownTest`；Legacy／detached restore 測試則須保留原 callback 路徑。
- `mvn -q -DskipTests test-compile` 與 scoped `git diff --check` 通過；該次實作當時沒有新增或執行測試。Source search 已確認 Career Runtime 內部不再呼叫兩個公開 Function overload，detached restore 與 Legacy publish Supplier 仍保留。

## In Scope

- 保留 `StockMarketModel.withSessionLifecycle(Supplier)` public descriptor、`final` 和 null 檢查順序；以 model 私有 `NEW_CAREER` origin 判斷，Career 一般呼叫在取得 model lock 或執行 Supplier 前拒絕。
- 新增 `public final` 或等價 non-virtual root → model lifecycle bridge。bridge 的 Supplier 只可由 `GameSessionRuntime` 私有 helper 建立，不接受或轉交外部 callback。
- 分開且不可互換三種權限：既有 constructor claim permit；綁 root／model／generation／thread／用途且只能消耗一次的 ACTIVE permit；只供成交 route detach 的 RETIRED permit。
- 遷移 `GameSessionRuntime` 內所有 Career 固定用途 callers：tick、query/workspace、research、trade、speed、policy 和 route install/check/detach；維持同一 root → model lock 範圍與 generation 檢查。
- 保留兩個 public root Function overload 的 descriptor；Career 拒絕外來 Function，Legacy／Sandbox callback 行為不變。
- 必要時調整既有 Career 測試的 test-only lock fixture，使其不依賴 Career public callback；不得新增 production bypass 或公開 permit issuer。
- 更新 `docs/architecture/gaps.md`，記錄已遷移範圍及仍開放的 raw aliases。

## Out of Scope

- `currentModel()`、其他 raw getters、listeners、diagnostics 及 E3A.7 其他資訊出口。
- Gate B、Career persistence、Career publish／swap、Career startup、正式 Career controller／UI。
- 改動 `GameSessionSnapshotRestoreService` 的 detached restore、V1/V2 Legacy publish、wire format 或 persistence gate。
- 將全套 model 操作改寫為不使用任何 callback 的 typed API；不以長期 `CareerRootPermit` 取代 lifecycle permit。

## Architecture Decision Reference

- [ADR：Career model lifecycle callback boundary](../architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md)
- [ADR：E3A.7 Career raw-information boundary](../architecture/adr-career-information-boundary-e3a7.md)
- [E3A.7 parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)

## Dependencies

- 遵循 lifecycle ADR，不另作 permit 權限、鎖序或相容決策。
- 使用既有 `GameSessionRuntime` lifecycle/generation 狀態、`CareerRootClaimPermit`、`CareerRootPermit` 及成交 route contract。
- 同檔先前的 Formal Query Root Routes 與 Player Trade Notification 變更須原樣整合，不覆蓋其 fixed-use root operations。
- 專案沒有 Project Worker；由 Main Agent 實作，完成後交獨立 Reviewer 複審。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：Career public Supplier guard、final/non-virtual bridge；不以可覆寫的 `isCareerSession()` 授權。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：private helper、permit issuer/consume/revoke、內部 callers 遷移、兩個 public Function overload 的 Career rejection。
- `StockMainAction/src/main/java/StockMainAction/persistence/restore/GameSessionSnapshotRestoreService.java`：只核對相容性，不修改 detached restore Supplier。
- `StockMainAction/src/test/java/StockMainAction/model/CareerCapturePermitTest.java`、`StockMarketModelCareerLifecycleTest.java`、`StockMarketModelCareerCloseTest.java`：需要時改用 test-only reflection lock fixture；不得引入 production bypass。
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerMutationAdmissionTest.java`、`GameSessionRuntimeCareerCallbackBoundaryTest.java`、`GameSessionRuntimeCareerShutdownTest.java`、`GameSessionRuntimeCareerLifecyclePermitAcceptanceTest.java`：representative typed-operation、callback boundary、shutdown detach 與 ACTIVE permit 負向 acceptance；測試 fixture 不新增 production bypass。
- `GameSessionRuntimePublishTest.java`、`GameSessionRuntimePublishGateRaceTest.java`、`GameSessionSnapshotSchema2ValidationTest.java`、`LaoWangActorContinuationTest.java`、`FormalTradingCommandGatewayTest.java`：確認 Legacy／detached callback 與 descriptor 相容。
- `docs/architecture/gaps.md`：記錄此 slice 完成範圍和殘留缺口。

## Acceptance Criteria

1. `withSessionLifecycle(Supplier)` 保留原 descriptor、public、`final` 和 null-first 檢查；`NEW_CAREER` 傳入非 null Supplier 時，在取得 model lock、執行 Supplier 前拒絕。
2. Career 判斷使用 model 私有 origin；拒絕 callback 不會執行外部程式。非 Career 原行為不變。
3. Bridge 為 non-virtual；一般呼叫端不能建構、簽發、讀取或保留 permit。Permit 綁確切 root/model/generation/thread/use，root lock 持有後才可進 bridge；model lock 內先原子標記已消耗，再檢查綁定、root state 與 generation。這些 permit 驗證拒絕後仍不可重用；model closed／retired／root-owned 前置檢查位於 permit 驗證之後。
4. Permit 一次性：錯誤綁定、拒絕或 closure 例外後不可重用；不進 DTO、listener、外部 Function 或長期 state。現有長期 `CareerRootPermit` 不得替代它。
5. Constructor claim 維持 `CareerRootClaimPermit`、ownership claim 順序及撤銷路徑；不可用 ACTIVE／RETIRED permit 代替。
6. ACTIVE 操作要求正確 generation。僅 `closeLocked()` 的成交 route detach 可在 root `RETIRED` 使用專用用途 permit；其餘 retired 操作拒絕。
7. Runtime 內 Career tick、query/workspace、research、trade、speed、route 和 policy 操作皆經 private helper；外部 Function 不會進入 bridge。
8. 兩個 public root Function overload 在 Career 拒絕執行外部 callback；Legacy／Sandbox 保留 callback、null、active、expected-generation 語義。
9. Legacy／Sandbox、RESTORING/detached restore、V1/V2 Legacy publish 保持 Supplier 行為；D2.3 `final`／non-virtual 保護不弱化。
10. 成交 consumer 仍在 root／model lock 外執行。本 Phase 不宣稱 callback detach drain 或 Career publish/swap 安全。
11. 不修改 `currentModel()` 或其他 raw access；不宣稱 Gate A、Gate B 或 E3A.7 完成。

## Acceptance Status

- 2026-11-13 final AC reconciliation：AC 1–2、8 由 callback boundary **5/5** 與固定-origin／null-first source check 支持；AC 3–4、6 由 permit negative acceptance **5/5**、close-time RETIRED detach **7/7** 及 issuer/purpose source review 支持；AC 5 由 constructor failure／second-root claim shutdown cases（`GameSessionRuntimeCareerShutdownTest` included in **7/7**）與 claim/revoke source path 支持；AC 7 的 production scan 確認 Runtime bridge 僅由 private helper 呼叫、唯一 `PLAYER_TRADE_ROUTE_DETACH` callsite 是 close-time detach，其餘使用 `ACTIVE_OPERATION`；AC 9 由 Legacy publish **5/5**、schema-2 detached restore validation **13/13**、validation-only publish core **11/11** 支持。代表性 typed operation **1/1**。AC 10 以 source path 確認 consumer 在 root/model locks 外執行；AC 11 以本 Phase scope/diff inventory 確認沒有修改其他 raw access。據此將此 child Phase 收斂為 `DONE_WITH_RESIDUAL_RISK`；完整 helper 動態矩陣、real async race、publish 後 generation 轉換、Career-origin permit 與 workspace 外 callers 不在已取得證據內。Gate A 仍未完成。
- 前期 acceptance 狀態（final reconciliation 前）：當時僅有 callback、部分 permit、代表性 typed operation、close detach 與部分 publish/restore 的局部證據，purpose／其餘 lifecycle state 及完整 typed-operation 動態矩陣仍未完成；後續新增定向證據並完成 source reconciliation，最終判定見本節第一項。
- 2026-11-13 targeted acceptance：`CareerCapturePermitTest` passed **2/2**. It covers rejection for wrong book/thread/generation and reuse, plus permit consumption after pending-gate rejection. At that stage it did not verify the public root callback overloads, RETIRED detach, or Legacy／Sandbox／detached-restore compatibility; the Phase remained `PENDING_ACCEPTANCE`.
- 2026-11-13 public callback acceptance：`GameSessionRuntimeCareerCallbackBoundaryTest` passed **4/4**. Both public Career overloads reject without invoking user code; Career model/root and Legacy／News Sandbox root overloads retain null-first rejection; both Legacy and News Sandbox overloads still invoke non-null callbacks; Legacy stale-generation rejection remains before callback invocation. At that stage `RETIRED` detach and detached-restore／publish paths were still unverified.
- 2026-11-13 Career model Supplier denial follow-up：`GameSessionRuntimeCareerCallbackBoundaryTest` passed **5/5** after adding `careerModelSupplierIsRejectedBeforeUserCodeRuns`. The test confirms non-null Career `withSessionLifecycle(Supplier)` rejects without running the supplied code; source at `StockMarketModel.withSessionLifecycle` confirms the fixed-origin guard precedes the `synchronized` lifecycle lock. This does not dynamically observe lock acquisition and does not complete the other permit/lifecycle AC.
- 2026-11-13 RETIRED detach follow-up：`GameSessionRuntimeCareerShutdownTest` passed **7/7**. `retiredRootCanDetachCareerPlayerTradeRouteDuringClose` installs a route and sets a test-only pending-delivery counter sentinel; after close it asserts the detach-specific `mayBeIncomplete` side effect, inactive subscription, cleared root subscription and model route, and `CLOSED` root/model state. The sentinel makes the close-time detach helper observable; this is not an asynchronous delivery-race test. Source confirms the detach helper invokes the model route detach before model retirement cleanup. At this point the restore／publish compatibility tests below had not yet run; other lifecycle AC remain incomplete.
- 2026-11-13 restore／publish compatibility follow-up：`GameSessionRuntimePublishTest` passed **5/5** for Legacy model publish, generation transition, and failure/stale/concurrent publish paths. `GameSessionSnapshotSchema2ValidationTest` passed **13/13**, including exact schema-2 detached restore and public restore rejection. Together these provide focused evidence for V1 Legacy publish and schema-2 detached restore through the retained Supplier path; schema-2 root publish and the full caller/descriptor compatibility matrix remain unverified. The Phase stays `PENDING_ACCEPTANCE`.
- 2026-11-13 schema-2 publish validation follow-up：`Schema2PublishValidationTest` passed **11/11** against the validation-only V2 publish core, covering schema-2 candidate acceptance, stale generation, pre/post-commit failure, and listener paths. This complements the public Career gate that intentionally rejects schema-2 publish; it does not authorize or test Career public publish. Combined with the preceding Legacy V1 publish／schema-2 detached-restore tests, these are partial AC 9 compatibility evidence; remaining lifecycle AC keep the Phase `PENDING_ACCEPTANCE`.
- 2026-11-13 representative typed-operation acceptance：`GameSessionRuntimeCareerMutationAdmissionTest` passed **1/1** after migrating its fixture from direct Career model `openCareerMarket()` to `runtime.openCareerMarket(generation, day)`. It verifies close／advance reject a pending checkpoint without changing day state and succeed after the gate is completed. The first run exposed the stale fixture; the typed-root rerun passed. This is one representative operation, not evidence for every helper callsite, so the Phase remains `PENDING_ACCEPTANCE`.
- 2026-11-13 ACTIVE permit acceptance：`GameSessionRuntimeCareerLifecyclePermitAcceptanceTest` passed **2/2**. Reflection is test-only and obtains the existing private issuer while the root lock is held; no production seam was added. A permit issued for the live model is consumed when a different model is supplied, the operation is not invoked, and retry on its bound model is rejected. A correctly bound permit also remains consumed when its operation throws. This does not cover wrong thread/generation/purpose or all lifecycle-state transitions; the Phase remains `PENDING_ACCEPTANCE`.
- 2026-11-13 ACTIVE permit generation follow-up：`GameSessionRuntimeCareerLifecyclePermitAcceptanceTest` passed **3/3** after adding a generation-mismatch case. Test-only reflection constructs a permit with the correct root/model/thread but a non-current generation; the bridge rejects it before the operation, consumes it, and rejects retry. The fixture uses a normal GENERAL model to exercise the shared root ACTIVE-permit check; it does not verify Career-origin behavior or real generation advancement through publish. In this 3/3 run, wrong thread/purpose and all lifecycle states remained uncovered; the Phase stayed `PENDING_ACCEPTANCE`.
- 2026-11-13 ACTIVE permit thread follow-up：the same targeted test class passed **4/4**. The issuing thread creates the permit under the root lock, releases it, and a worker acquires the root lock before calling the bridge. The worker is rejected before the callback; the issuing thread's later retry is also rejected because the permit was consumed. At this 4/4 point, the test covered thread mismatch on the shared GENERAL root permit path, not asynchronous trade-delivery races, permit purpose, or RETIRED-root ACTIVE-permit rejection; the Phase remained `PENDING_ACCEPTANCE`.
- 2026-11-13 RETIRED-root ACTIVE-permit follow-up：the same targeted class passed **5/5**. With the root lock held, the test issues a valid ACTIVE permit and uses test-only reflection to set the root state to `RETIRED` while asserting the model remains open and unretired. The bridge rejects before callback and consumes the permit; retry is rejected. This is synthetic root-state injection, not the actual shutdown transition or a route-detach race. At this 5/5 point, purpose and other lifecycle states had not yet been reconciled; the final child status is recorded above.
- 2026-11-13 fixture follow-up：root-owned Career close/lifecycle cases now open days through `root.openCareerMarket(expectedGeneration, expectedDay)`; model-only tests retain direct model calls. `StockMarketModelCareerCloseTest` and `StockMarketModelCareerLifecycleTest` passed **20/20** (9/9 and 11/11). At that stage the RETIRED detach follow-up had not yet been run; remaining lifecycle AC are still unverified, so the Phase remains `PENDING_ACCEPTANCE`.
- Root public callback route follow-up：兩個 overload 的 Career guard 使用固定 information route；上述 4/4 定向測試已覆蓋 Career reject-before-callback/null-first 與 Legacy／News Sandbox 非 null callback/null-first 行為。V1 Legacy publish 與 schema-2 detached restore 後續已有 targeted 測試；schema-2 root publish 與完整 caller/descriptor 相容矩陣仍待驗收。RETIRED detach 有限證據由 close-path 測項補上。
- 獨立 Reviewer 複審 follow-up，確認 guard 在外部 Function／model lifecycle callback 前拒絕，且 null、root lock、generation stale-check 與 finally unlock 順序不變；無 P0/P1。`GameSessionRuntime.java` 在工作樹為 untracked，無法依 Git diff 獨立重建完整修改前來源，因此維持 `PENDING_ACCEPTANCE`。
- AC 10：source path 顯示成交 consumer 仍在 root／model 鎖外執行；沒有執行競態測試，僅視為靜態檢查。
- AC 11：改動範圍未涉及 `currentModel()` 等 raw access；不代表 Gate A／B 或 E3A.7 通過。
- 程式碼與文件的獨立靜態複審均未發現未解 P0／P1／P2／P3；Terra Max 指出的 Gaps／parent Phase 歷史狀態矛盾已修正並複審通過。`GameSessionRuntime.java` 原為 untracked，`StockMarketModel.java` 相對 HEAD 也混有大量既存修改，因此無法只憑 Git HEAD 重建完整的修改前後 parity／scope；本 Phase 依賴 pre-edit source inventory 與審查範圍定位。

## Test Strategy

只做風險相稱的定向驗收，不做廣泛測試。已驗收項目包含 Career model Supplier null／拒絕／callback 未執行、permit 錯誤 model/generation/thread、reuse、closure failure、RETIRED ACTIVE denial、close-time detach、兩個 root callback overload、代表性 typed operation，以及 Legacy／Sandbox／restore/publish 相容。Method descriptor、root/model 鎖序與其餘固定用途 caller 以 source reconciliation 複核。未執行完整套件、所有 helper 動態矩陣或真實 delivery race。

遵循使用者「不要過度驗證」要求，只執行直接對應的窄測試類；`GameSessionRuntimeCareerLifecyclePermitAcceptanceTest` 以 test-only reflection 呼叫既有 private issuer，另以 private constructor 合成錯誤 generation permit，並合成 RETIRED root state；驗證 model／generation／thread mismatch、RETIRED root denial 與 closure 例外後一次性消耗，沒有 production seam。未跑完整套件或 UI。既有 Career 測試已改用 test-only lock fixture 或固定用途查詢，移除對公開 callback 的依賴；沒有相稱行為證據的 AC 保持未驗證。

## Expected Evidence

- 修改前後 11 個 production caller 清單與 root → model 鎖序定位。
- `mvn -q -DskipTests compile`、受影響既有 test source 的 compile-only 檢查及 `git diff --check`。
- 2026-11-13 continuation: `mvn -q -Dtest=CareerCapturePermitTest test` passed **2/2**; no other test class was run in this continuation.
- 2026-11-13 callback boundary: `mvn -q -Dtest=GameSessionRuntimeCareerCallbackBoundaryTest test` passed **4/4** for Career denial before callback, Career null-first checks, Legacy callback/expected-generation behavior, and News Sandbox callback behavior.
- 2026-11-13 model Supplier denial follow-up: `mvn -q -Dtest=GameSessionRuntimeCareerCallbackBoundaryTest test` passed **5/5**. The added case checks non-null Career model Supplier denial before user code; source inspection confirms the fixed-origin guard is before the model lock.
- 2026-11-13 RETIRED detach follow-up: `mvn -q -Dtest=GameSessionRuntimeCareerShutdownTest test` passed **7/7**. The new case uses a test-only pending-delivery counter sentinel to observe the close-time detach helper's incomplete-status side effect; it does not exercise an actual async delivery race.
- 2026-11-13 restore／publish compatibility: `mvn -q -Dtest=GameSessionRuntimePublishTest,GameSessionSnapshotSchema2ValidationTest test` passed **18/18**. This covers existing Legacy publish and schema-2 detached restore cases; schema-2 root publish was not exercised.
- 2026-11-13 schema-2 publish validation: `mvn -q -Dtest=Schema2PublishValidationTest test` passed **11/11** against the validation-only publish core. Public Career schema-2 publish remains rejected by design; this test does not open it.
- 2026-11-13 representative typed operation: `mvn -q -Dtest=GameSessionRuntimeCareerMutationAdmissionTest test` passed **1/1** after the test fixture switched to the typed root market-open command; it covers checkpoint-gated close／advance only.
- 2026-11-13 ACTIVE permit negative acceptance: `mvn -q -Dtest=GameSessionRuntimeCareerLifecyclePermitAcceptanceTest test` passed **2/2**. It verifies wrong-model binding consumes the permit before rejection and prevents callback execution, retry rejection on the bound model, and non-reuse after a correctly bound operation throws. Reflection accesses the existing private issuer under the root lock; production source/API was not changed.
- 2026-11-13 ACTIVE permit generation follow-up: the same targeted Maven command passed **3/3** after adding a synthetic permit with the correct root/model/thread but `currentGeneration().next()`. The generation mismatch rejects before user code and consumes the permit; retry is rejected. The test directly invokes the existing private permit constructor only from test code; production source/API is unchanged.
- 2026-11-13 ACTIVE permit thread follow-up: the same targeted Maven command passed **4/4**. A worker thread acquires the root lock and uses a permit issued on the test thread; the bridge rejects before the callback, and retry on the issuing thread is rejected as consumed. This is a permit thread-binding acceptance case, not an async delivery race. Production source/API is unchanged.
- 2026-11-13 RETIRED-root ACTIVE-permit follow-up: the same targeted Maven command passed **5/5**. Test-only reflection changes root lifecycle state to `RETIRED` while the model remains open; a valid ACTIVE permit rejects before the callback and remains consumed. The test does not exercise actual shutdown transition or route detach. Production source/API is unchanged.
- 2026-11-13 source reconciliation: `GameSessionRuntime` has one private `withRootModelLifecycleLocked` bridge helper; all production `model.withRootOwnedLifecycle` routing flows through it. The only `PLAYER_TRADE_ROUTE_DETACH` use is close-time detach; other root/model operations request `ACTIVE_OPERATION`. Constructor claim/revoke and failure cleanup paths were checked against the two constructor/second-claim shutdown tests; the route consumer is invoked after releasing the root lock. Public callbacks remain Career-denied and Legacy/Sandbox-compatible. This is source evidence, not a full dynamic callsite or concurrency matrix.
- Scoped source search 證明 Career Runtime 不再經公開 root Function／一般 model Supplier 執行內部操作；restore／Legacy publish 保留舊路徑。
- 獨立 Reviewer 審查 ADR、Phase、diff、permit 邊界、鎖序、失敗路徑與相容性。
- 未執行／未通過的行為 AC 逐項列出；compile 或靜態複審不可替代行為證據。

## Risks

- 遺漏 Runtime callback 會使 Career tick／查詢／命令在 guard 後失效。
- Permit 若跨 thread/generation、可重用或可由呼叫端取得，會重新打開 raw callback；本 slice 有 focused negative tests，但沒有動態測所有 helper/use combination。
- 遺漏 RETIRED detach permit 會讓 close cleanup 失敗；放寬其他 retired operation 會擴大權限。
- 改 root → model 鎖序或拆開 generation capture 會造成死鎖或混代。
- Controller／MarketInterventionService Career callback 會被拒絕；它們不是本 Phase 的正式 Career 入口，之後仍需固定用途整合。
- Permit 不保證呼叫 root 前未持有其他 child lock；本 Phase 不宣稱已排除全系統死鎖。

## Rollback

若 bridge、permit 或原子範圍不符 ADR，停用未完成的 Career route 並維持 Career startup/publish gated；保留 Legacy／Sandbox、restore、V1/V2 Legacy publish。不可為恢復 Career 功能而重新允許一般 Supplier／Function，或移除 `final`／放寬 persistence gate。

## Open Questions

- Career callback denial 沿用 `IllegalStateException`；不承諾固定訊息。
- 如既有 Career 測試無法以 typed route 或 test-only reflection lock fixture 保留目的，停止並回到 Architect；不得新增 production callback bypass。
- Workspace 外部直接呼叫者尚未查證；此 Phase 只涵蓋 repository 內 caller。

## Implementer Boundary

- 僅修改 model lifecycle bridge、Runtime private helper／內部 callers、必要既有 test fixture 與 gaps 記錄。
- 不改 Controller／介入服務、`currentModel()`、raw getters/listeners、restore、publish/persistence、Career startup、Gate B 或 UI。
- 保留 root → model 鎖序、generation 邊界、錯誤處理與相容路徑；不得把外部 Function 轉交私人 bridge。
- 若需改 model/root ownership、鎖序、generation、存檔契約或擴大 Career 對外 API，停止並回到 Architect／Planner。
