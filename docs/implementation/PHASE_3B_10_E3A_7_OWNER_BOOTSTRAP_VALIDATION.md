# Phase 3B.10 E3A.7 Gate A：Career OrderBook Owner Bootstrap Validation

## 狀態

`DONE_WITH_RESIDUAL_RISK`。本子 Phase 的 bootstrap、permit 負向、原子 map 發布、相容入口及成交 owner dispatch 已有 focused acceptance；Terra Max 獨立複審未發現未解 P0／P1／P2／P3。真實 constructor failure cleanup、完整 owner-invalid 矩陣與自然 tick 流動性仍未動態驗收，且 dirty/untracked baseline 限制了舊檢查的獨立差異比對；詳見下方 AC Results。本 Phase 不代表 Gate A、Gate B 或 E3A.7 完成。

## Goal

只遷移 `StockMarketModel.initializeImportantActors()` 對 Career `OrderBook` fill-owner 的建場驗證：使用一次性 bootstrap permit，使 OrderBook 依 model 私下提供的可信資料驗證並建立 owner identity map。保留既有驗證內容與執行順序，不改成交、帳務、角色身份或撮合行為。

## In Scope

- 在 Career bootstrap 期間由 model 私下簽發 permit，綁定實際 model、實際 OrderBook、建構執行緒及 `bootstrapState.IN_PROGRESS`。
- Permit 攜帶 model 自行取得的 owner inventory、registry、named adapters 與 resolver；呼叫端不能另供替代值或 callback。
- OrderBook 驗證 permit 綁定、執行緒、bootstrap 狀態與一次性消費後，使用區域變數完成全部 owner checks，再一次發布不可修改的 map；失败不得留下部分 map。
- Permit 在成功、驗證失敗或 bootstrap 結束後均不可重用；model 以 `finally` 撤銷。Permit 與臨時 inventory 不保留於 runtime。
- 維持 binder／resolver 與角色 runtime → owner 驗證 → named-adapter alias guard 順序。
- 保留 `validateCareerFillOwners()` 無參數方法及原 inventory 方法；新增固定用途入口用不同方法名。Career 舊 inventory 入口拒絕初始化；Legacy／Sandbox 保持 no-op。

## Out of Scope

- `withSessionLifecycle`、`currentModel()`、公開 session callback 或其他 model raw alias 的 guard／遷移。
- Gate B、Career persistence、capture／restore、publish、正式 Career startup。
- 改撮合、成交後角色更新、帳務、RNG、owner 類別、建場順序、V1/V2 wire 或 Legacy／Sandbox owner 綁定行為。
- 新增公開 permit issuer、通用 callback、或測試專用 public authority。

## Architecture Decision Reference

- [ADR：Career OrderBook owner 建場驗證 bootstrap permit](../architecture/adr-career-owner-bootstrap-validation-e3a7.md)
- [ADR：E3A.7 Career raw-information boundary closure](../architecture/adr-career-information-boundary-e3a7.md)
- 此 Phase 執行已定工程決策，不新增產品規則或替代架構。

## Dependencies

- `bootstrapOnce()` 管理 model 的 `IN_PROGRESS`、`COMPLETE`、`FAILED` 狀態；建構失敗沿用既有 OrderBook 清理流程。
- `initializeImportantActors()` 已在 owner validation 後才綁定 named-adapter alias guards。
- `ImportantActorBinder` 與 `ActorIdentityResolver` 已處理 descriptor 綁定、identity 唯一性與 resolver 對應；本 Phase 必須保留其驗證。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：簽發、傳遞及撤銷建場 permit；不改其他 bootstrap 狀態或順序。
- `StockMainAction/src/main/java/StockMainAction/model/CareerOwnerBootstrapPermit.java`（或等價 model-private issuer capability）：單次、建構期、綁定 model／OrderBook／thread 的資料承載與驗證契約；constructor 不公開。
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`：新增不同名稱的固定用途綁定入口；不得再由 Career owner validation 經 model getter 取 registry、named actors、resolver。
- `ImportantActorBinder`、`ActorIdentityResolver`：只作既有驗證契約來源，原則上不修改。

## Acceptance Criteria

1. Production 的 active permit 僅由 Career `initializeImportantActors()` 建構路徑建立並安裝；一般呼叫端不能取得 model 持有的 active permit 或替換該 authority。
2. Permit 僅能由同一 model、同一 OrderBook、同一建構執行緒在 `IN_PROGRESS` 階段消費；錯誤綁定、錯誤階段或重複使用皆拒絕。第一次消費嘗試失敗後也不可重用。
3. Permit 輸入由 model 自行取得；新 OrderBook 入口不接收替代 actor、resolver、inventory 或 callback。
4. Career owner validation 不再呼叫 `getImportantActorRegistry()`、`getNamedActors()`、`getActorIdentityResolver()`。
5. 精確 runtime class、Trader identity 跨群組唯一性、descriptor identity、legacy ID/type、expected owner kind 與 resolver delegate 對應檢查皆保留。
6. `careerFillOwners` 僅在所有檢查成功後以不可修改 map 一次發布；失敗不發布部分 map，既有建構失敗清理仍生效。
7. Alias guards 維持在 owner 驗證後綁定；成功與失敗時 permit 均撤銷且不進入 runtime state。
8. 舊無參數及 inventory 方法的相容語義維持；Career 無 permit 的舊 inventory 路徑拒絕，Legacy／Sandbox no-op 行為不變；新方法名不造成 `validateCareerFillOwners(null)` 歧義。
9. 本 Phase 不新增 `withSessionLifecycle` guard，不改 Legacy／Sandbox、V1/V2 或宣稱 Gate B／E3A.7 完成。

## Test Strategy

風險相稱的後續驗收應涵蓋：正常 Career 建場與成交 owner dispatch；錯誤 model／OrderBook／thread／bootstrap state、重用與失敗時不發布部分 map；既有 owner checks；constructor failure cleanup；Career 舊入口拒絕及 Legacy／Sandbox 相容。

遵循使用者「不要過度驗證」要求，只執行針對此 bootstrap 邊界的 focused acceptance，不啟動遊戲、不跑全套測試，也不修改 production。涵蓋建場與成交 owner dispatch、錯誤 model／book/thread/state、permit 重用、失敗原子性、Career 舊入口拒絕及 Legacy／Sandbox no-op。constructor failure cleanup 與一般 tick 自然產生的流動性仍未動態驗收。

## Expected Evidence

- Source 定位 permit 建立、consume、revoke、owner-map 發布及 alias-guard 順序。
- `mvn -q -DskipTests compile`、`git diff --check` 及針對三個 model getter 的 scoped source search。
- 獨立 Reviewer 審查 permit 權限邊界、失敗路徑、既有 owner checks 及 scope。
- 未執行的建場、失敗清理與 Legacy／Sandbox 行為逐項記錄為未驗證；不可用 compile 或靜態複審取代測試結果。

## Current Execution Evidence

- Production source 中，`CareerOwnerBootstrapPermit` 唯一的 constructor call 位於 model bootstrap；它綁定 model、OrderBook、簽發執行緒與 `IN_PROGRESS`，並以 `finally` 撤銷。constructor 為 package-private，故同 package 測試可合成 permit；但 model 持有的 active permit 欄位為 private，OrderBook 消費時仍要求 model identity 與 bootstrap state 相符。錯誤 model／book／thread／state 或重複綁定的嘗試都先消耗 permit。
- `OrderBook` Career owner validation 不再呼叫 registry、named actor 或 resolver 的 model getter；所有原 owner class／identity／descriptor／legacy ID-type／owner-kind／resolver 檢查保留，成功後才一次發布不可修改 map，alias guard 順序未變。
- `mvn -q -DskipTests compile` 通過。`git diff --check` 通過；Git 對 `OrderBook.java` 顯示既有 LF／CRLF 正規化提示。
- 先前 production/source review 未發現未解 P0–P3；舊 owner 驗證條件由實作者依修改前 source 逐項比對，因目前 dirty Git baseline 無法獨立重建該比較。
- 初次實作階段未新增或執行測試，也未啟動遊戲；當時 permit 負向情境、bootstrap failure cleanup、Legacy／Sandbox 相容與執行時成交派送均未驗證。後續定向補測結果如下。
- 2026-11-13 positive bootstrap smoke：`mvn -q -Dtest=StockMarketModelCareerAliasGuardTest#careerOrderBookReadsCurrentPriceThroughItsModelCapability test` passed **1/1** after the stale test fixture switched from direct model market-open to `runtime.openCareerMarket(runtime.currentGeneration(), 1)`. The Career model constructed successfully (running owner bootstrap validation), runtime opened its market, OrderBook current-price capability read returned, and market-buy result was non-null. By itself this smoke does not prove a fill or cover the negative and compatibility cases below.
- 2026-11-13 owner-bootstrap acceptance：`mvn -q -Dtest=CareerOwnerBootstrapValidationAcceptanceTest test` passed **5/5**. It verifies the published map is immutable and no partial map remains after the exercised failure; source review confirms a single volatile publication after validation. It also verifies the model permit field is cleared after successful construction; permit `revoke()` is verified by source inspection of the constructor `finally`, not by directly observing the permit's active flag. The tests cover wrong model／OrderBook／thread／bootstrap stage rejection and one-use consumption; Career legacy inventory entry rejects while Legacy／News Sandbox compatibility entrypoints remain no-op. The failure fixture synthesizes `IN_PROGRESS` with reflection and restores state in `finally`; it is not a full failed-constructor cleanup test.
- 2026-11-13 fill-owner dispatch acceptance：`mvn -q -Dtest=StockMarketModelCareerPlayerTradeNotificationTest test` passed **7/7** after correcting its stale setup to open the market through `GameSessionRuntime`. The suite includes a successfully matched NoiseTrader-versus-NoiseTrader OrderBook fill and exercises the Career fill-owner dispatch. The orders are admitted by test-only TICK setup; organically generated simulation liquidity and every owner kind are not covered by this scenario.
- Final independent Terra Max Reviewer re-review found no unresolved P0/P1/P2/P3. The Reviewer checked existing test reports and did not rerun tests. Only the targeted classes above were run; the full Maven suite and UI were not run.

## AC Results (2026-11-13)

1. **PASS — production source and constructor evidence.** The sole production constructor call is in Career `initializeImportantActors()`, where that permit is installed into the private model field; ordinary callers cannot retrieve or replace the active model-held authority. The constructor is package-private, so same-package code/tests can construct a candidate permit, but it cannot pass the model identity/state gate without being installed by the model. No public issuer was added.
2. **PASS — focused dynamic matrix.** The 5/5 acceptance class isolates wrong model, wrong OrderBook, wrong thread, non-`IN_PROGRESS` state, and retry after each failed consumption.
3. **PASS — source review.** The fixed-purpose OrderBook entry receives only the permit; model-owned inventory, registry, actors and resolver are captured when the permit is created.
4. **PASS — scoped source search.** Career owner validation no longer calls the three public model getters named in this criterion.
5. **PASS WITH RESIDUAL.** Source reconciliation confirms the runtime-class, identity, descriptor, legacy ID/type, owner-kind and resolver checks remain. The incomplete-inventory case is dynamically rejected, but the individual malformed-owner variants were not each executed; the dirty/untracked baseline prevents an independent Git reconstruction of every pre-change check.
6. **PASS WITH RESIDUAL.** Tests verify immutable successful publication and no partial map after failed inventory validation. The full model-constructor failure cleanup path was not dynamically injected.
7. **PASS WITH RESIDUAL.** Successful construction leaves the model permit field empty, and all tested failed consume attempts are one-use. Source review confirms the model calls `permit.revoke()` from `finally`; the permit's active flag after success and cleanup after a real constructor failure were not dynamically observed. Alias-guard ordering is source-reviewed.
8. **PASS — focused compatibility cases.** Career's legacy inventory entry rejects; Legacy and News Sandbox no-argument/null inventory entries remain no-op.
9. **PASS — scope review.** No lifecycle callback, Gate B, persistence, publish, startup, wire-format, Legacy/Sandbox behavior or UI scope was changed.

Residual: the NPC fill test uses test-only TICK admission and proves a matched NoiseTrader pair reaches Career owner dispatch; it does not establish organically generated tick liquidity or exercise every owner kind. No full-suite, UI, or live gameplay run was performed.

## Risks

- 若 permit 可由一般呼叫端簽發、替換或重用，錯誤 owner inventory 可能綁到實際 OrderBook。
- 若 map 在完整檢查前發布，bootstrap 失敗可能留下部分 routing。
- 提前綁 alias guards 會使建構期 resolver/delegate 檢查失敗。
- 移除 resolver／descriptor 檢查會使 owner map 與 identity registry 不一致。
- 本切片僅移除 OrderBook 建場驗證對公開 getter 的依賴；其他 Career alias 與 lifecycle callback 仍開放。

## Rollback

Permit 驗證或建構證據不符時，停止 Career 建場並沿用既有 constructor failure cleanup；不得退回 caller-supplied inventory、公開 getter 依賴或放寬 owner 檢查。Legacy／Sandbox 保持既有行為。

## Open Questions

- 無待決產品或架構決策。
- 不得為 permit 負向測試新增公開 issuer；若測試需要改變 permit 可見性，先回到 Architect 重審測試 seam。

## Implementer Boundary

- 僅修改 `initializeImportantActors()` 到 OrderBook 的 Career owner build-time validation、一次性 permit 及其最小文件／驗收記錄。
- 不改 `withSessionLifecycle`、session callbacks、`currentModel()`、Gate B、Career persistence／publish／startup。
- 不改 owner 類別、初始化順序、成交行為或既有驗證條件。
- 若必須跨建構執行緒、建構後重用 permit，或改變 owner 權責才能完成，停止並回到 Architect。
