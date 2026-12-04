# Phase 3B.10 E3A.7 Gate A：Important Actor Registry Factory Boundary

## 狀態

`PENDING_ACCEPTANCE`。已依 Architect 決策實作並完成 production/test source compile、source checks 與獨立複審；複審無未解 P0／P1／P2／P3。沒有執行 JUnit，行為驗收仍未完成。本切片不代表 Gate A／B、E3A 或 Career playable 完成。

## Phase ID

`PHASE_3B_10_E3A_7_IMPORTANT_ACTOR_REGISTRY_FACTORY_BOUNDARY`

## Goal

保留舊 `ImportantActorRegistry.defaults()` public static method descriptor，將它改成立即 fail-closed tombstone。正式 model 建場改用綁定確切 model、建構 thread 與 pre-bootstrap 狀態的一次性 capability factory，避免無 session 呼叫端直接取得完整六名身份 registry。

## In Scope

- 保留 `defaults()` 的方法 descriptor；每次直接呼叫均立即拒絕，不建立或回傳 registry、descriptor、identity 或 binding。
- 新增 model-build-only static factory；要求一般呼叫端無法建構、簽發、取得或重用的 capability。Capability 綁定確切 model、constructor thread 與 pre-bootstrap state，只能消耗一次，成功和每一種失敗路徑均撤銷。
- 將 `StockMarketModel.importantActorRegistry` 從 field initializer 改為 blank `final` field。
- 在私有 constructor 完成 `sessionOrigin`／`sessionGamePolicy` 初始化後、`bootstrapOnce()` 前取得並消耗 capability，指派 registry；factory 失敗走既有 constructor failure cleanup，不退回舊 factory。
- 保持六個 descriptor 的內容、順序、legacy binding、registry validation、`ImportantActorBinder`／owner validation 與 failed-bootstrap cleanup 順序。
- 將 repository 內三個 `ImportantActorRegistryTest` fixture 呼叫由舊 static factory 改成透過 Legacy `StockMarketModel` 取得 canonical registry；不新增測試或測試捷徑。
- Career `capturePublicParticipantFacts()` 繼續只提供已核准的三名中性名冊。
- 更新 E3A.7 ADR、named-identity child Phase、parent Phase、owner inventory 與 Gaps。

## Out of Scope

- 改變六名角色資料、binding、owner validation、交易、RNG 或 AI 行為。
- 將內部六名 registry 當作 Career 公開名冊；不改 Career 三人 projection。
- 修改 `ActorIdentityResolver`、`ImportantActorBinder`、`NamedAgentAdapter`、snapshot wire／restore contract。
- 廣泛封鎖 `ImportantActorRegistry` public constructor；本切片只封閉 canonical no-session factory route。
- Career startup、存讀、Gate B、E3B/C、E4、Controller／UI。

## Architecture Decision Reference

- [E3A.7 Career raw-information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)，特別是 `ImportantActorRegistry.defaults()` addendum。
- [Career owner-bootstrap validation ADR](../architecture/adr-career-owner-bootstrap-validation-e3a7.md)。
- [E3A.7 parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)。

## Dependencies

- 使用者已採納 E3A.7 七項公開資訊規則；沒有新的產品數值待決。
- capability issuer、model/thread/pre-bootstrap 綁定、單次消耗與 success/failure revoke 須依 Architect 決策；不得重新引入 public no-argument factory 或可重用 token。
- E3A.7 owner getter guards 與 Career 三人 roster projection 已存在；本切片不可改其語義。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/agent/ImportantActorRegistry.java`：保留 `defaults()` descriptor 作 fail-closed tombstone；新增要求 model-bootstrap capability 的 factory。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：blank final registry 欄位、private constructor bootstrap capability 與建場指派。
- `StockMainAction/src/test/java/StockMainAction/model/agent/ImportantActorRegistryTest.java`：遷移三個 direct factory fixtures，保留既有 assertions。
- E3A.7 ADR、named-identity child Phase、本 parent Phase、`career-continuation-owner-inventory.md`、`gaps.md`。

## Acceptance Criteria

1. `ImportantActorRegistry.defaults()` 保留原 descriptor 但每次無條件 fail closed，不建立或回傳六名角色資料。
2. 新 factory 要求一般呼叫端無法偽造、取得或重用的 model-build capability。
3. Capability 綁定確切 model、建構 thread、pre-bootstrap state；只消耗一次，所有正常、例外與失敗路徑均撤銷。
4. `StockMarketModel` 在 origin/policy 初始化後、`bootstrapOnce()` 前建立並指派 registry；factory 失敗走既有 cleanup，沒有舊 factory fallback。
5. 六名 descriptor、順序、binding 與 size/uniqueness validation 和現行完全相同。
6. Actor binding、owner validation、Career alias guard 安裝與 bootstrap failure cleanup 順序不變。
7. Career 三名中性 roster projection 不讀取完整 registry，也不提供 description 或 legacy mapping。
8. Repository 唯一 production 舊 factory callsite 已遷移；三個測試 fixture 改由 Legacy model getter 取 registry。
9. Workspace 外直接呼叫者未盤點：descriptor 保留只維持 source/binary linkage，不保證舊 runtime 行為相容。

## Test Strategy

依目前指示不新增或執行測試。只做有限 source review、compile／test-compile（若可行且不觸發測試執行）與 `git diff --check`。檢查舊 factory 沒有建立或回傳物件、model constructor/factory 順序、三個 repo test callsites 遷移、Career roster 獨立，以及 Legacy／Sandbox／RESTORING 仍由一般 model constructor 建立完整 registry。沒有行為測試時維持 `PENDING_ACCEPTANCE`。

## Implementation Evidence

- `defaults()` 保留 descriptor 並立即丟出 `IllegalStateException`；canonical 六筆資料只由要求 nested capability 的 model-bootstrap factory 建立。
- `StockMarketModel` blank `final` registry 在 origin/session policy 初始化後、`bootstrapOnce()` 前指派；capability 私有建構、綁定 exact model/thread、在 pre-bootstrap state 驗證，並由 constructor `finally` revoke。
- 三個 `ImportantActorRegistryTest` 靜態 factory fixtures 改為從暫用 Legacy model getter 取得 registry；既有 assertions 保留。
- production 和 test source callsite search 未再發現 `ImportantActorRegistry.defaults()` 的 direct invocation；Career roster 仍使用獨立 projection。
- `mvn -q -DskipTests test-compile` 通過；`git diff --check` 通過。Git 對 registry/test 檔顯示原有 CRLF 會保留的行尾提示。
- Terra Max 獨立複審確認 capability owner/thread/pre-bootstrap/single-use/revoke 邊界、blank-final 指派與 cleanup 順序、六筆 registry 內容及三個既有 assertions；無未解 P0／P1／P2／P3。Reviewer 未重跑 build 或測試。
- 未執行行為測試，故行為 acceptance 仍未完成，Phase 維持 `PENDING_ACCEPTANCE`。
- Evidence limit: `StockMarketModel.java` already contains extensive unrelated dirty changes, while the E3A.7 ADR/inventory/Phase documents are workspace-owned untracked files. Git HEAD cannot reconstruct the complete pre-slice working tree; scope evidence relies on the inspected current source, callsite inventory, and the scoped changes recorded here.

## Expected Evidence

- capability 的 owner、thread、pre-bootstrap、single-use、revoke source evidence。
- constructor 欄位指派順序及既有 bootstrap/cleanup 呼叫順序。
- 六筆 descriptor 與 binding 內容未變。
- 舊 static method 三個 test callsites 遷移，且 Legacy model getter路徑保留完整 registry。
- Career 三人 roster source evidence。
- 外部 caller 行為不相容限制、未跑行為驗證及 pending acceptance 記錄。

## Risks

- capability issuer 若可由一般 caller 觸及，或 token 可重用，仍可經 sessionless factory 取得 canonical registry。
- registry 指派若早於 origin/policy initialization，會讓建場權限邊界失效。
- descriptor/binder 順序變更可能改變 identity／owner binding。
- 舊 static factory 的外部直接呼叫者會在 runtime 收到拒絕，雖保留 method descriptor；外部 caller 未知。
- 不跑測試代表 constructor cleanup、能力失效路徑與 Legacy/Sandbox 行為尚未有動態驗收證據。
- 本 boundary 不提供同 JVM 任意程式的秘密保護；Legacy model 建構與非 Career model getter 仍保留完整名冊。

## Rollback

不可以在 Career capability 開啟時恢復 `defaults()` 對外回傳六筆 registry。若新 factory 無法安全初始化，model constructor fail closed，Career 入口維持 gated；不得以舊 public factory fallback。整體回退需同時關閉 Career 入口並明確重開 Gate A 缺口。

## Open Questions

- Workspace 外是否有 Legacy caller 依賴 `defaults()` runtime 回傳值：未知。
- Capability 與 constructor cleanup 行為未經測試；在被允許行為驗收前保持 `PENDING_ACCEPTANCE`。

## Implementer Boundary

- 只修改 registry tombstone/factory、`StockMarketModel` registry field/private constructor、三個舊 test fixtures，以及必要架構與進度文件。
- 不改 descriptor、AI、撮合、帳務、Career roster、snapshot wire、restore、UI 或其他 aliases。
- 不新增或執行測試，不宣稱行為 acceptance 通過。
- 若無法在不公開 issuer、不重用 token、保留建場順序下實作，停止並回報，不得退回 public `defaults()`。
