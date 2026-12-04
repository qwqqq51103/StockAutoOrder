# Phase 3B.10 E3A.7：Career NPC 模式與信念狀態查詢封閉

## 狀態

`PENDING_ACCEPTANCE`。列出的 public mode/belief/candidate/profile getters 已在固定 Career route 拒絕，observe-only 內部計算保留相同 model-owned 資料來源。Production compile、窄 source/callsite scan 與 scoped whitespace check 已通過；首次獨立 review 未發現 P0–P2，指出的文件狀態 P3 已修正，窄 re-review 確認無剩餘 P0–P3。動態 Career denial／Legacy-Sandbox 相容驗收仍待完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_NPC_MODE_AND_BELIEF_QUERY_DENIAL`

## Goal

一般呼叫端不能從 Career model 讀出 Black Shark、Yongsheng、Lao Wang、Kevin 的 NPC 策略模式、信念模式／候選狀態或 Kevin cadence 設定。

## In Scope

- 對 `getBlackSharkRuntimeMode()`、`isBlackSharkCandidateEnabled()`、`getBlackSharkBeliefRuntimeMode()`、`getBlackSharkBeliefRequestedMode()`、`isBlackSharkObserveOnlyEnabled()`、`getYongshengRuntimeMode()`、`isYongshengCandidateEnabled()`、`getLaoWangRuntimeMode()`、`isLaoWangCandidateEnabled()`、`getLaoWangBeliefRuntimeMode()`、`getLaoWangBeliefRequestedMode()`、`hasLaoWangDepthV2EverBeenEnabled()`、`isLaoWangObserveOnlyEnabled()`、`isKevinGoalStrategyMigrationEnabled()`、`getKevinGoalStrategyMode()`、`getKevinCadenceProfile()` 及 `isKevinCadenceCandidateEnabled()`，在讀取 model/actor 欄位前拒絕固定 Career route。
- `isBlackSharkObserveOnlyEnabled()` 與 `isLaoWangObserveOnlyEnabled()` 使用 model 私有計算路徑，避免內部判斷呼叫已封閉的 public getter。
- 既有 Career mutation-admission fixture 改用 test-only reflection helper 讀取 Black Shark mode；不新增測試案例。
- 更新 ADR、owner inventory、E3A.7 parent Phase、gaps 與本 Phase acceptance evidence。

## Out of Scope

- `getBlackSharkRuntimeForVerification()`、`getYongshengRuntimeForVerification()`、`getLaoWangRuntime()`、`getKevinGoalCoordinator()` 等已 guarded runtime/owner aliases。
- Snapshot DTO、capture/restore、Career exact continuation、publish、Career UI/query contract、NPC mode 設定命令與其數值。
- `GameSessionRuntime` 的 publish/validation 演算法；`hasLaoWangDepthV2EverBeenEnabled()` 的 Legacy／restored-model callsite 保持不變，Career publish/capture 仍由既有 persistence gate 拒絕。
- 其他 actor config/getter、事件、News、diagnostics、Gate A/B 完成或 Career launch。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career 不公開 NPC Strategy／Belief；使用固定資訊路徑與可信內部／玩家查詢分界。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`：Gate A 先保留可信消費者，再封鎖 Career raw read；Gate B 尚未授權。

## Dependencies

- `isCareerInformationRestricted()` 是 constructor-fixed Career route。
- Career capture、restore、publish 的既有 service gate 必須保持在 snapshot mode getters 之前；Legacy snapshot consumers 保持可讀。
- 本 Phase 不改 setter、tick、RNG、事件引擎或 actor runtime decision input。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/test/java/StockMainAction/model/testing/CareerModelTestAccess.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerMutationAdmissionTest.java`
- E3A.7 ADR、parent Phase、owner inventory、`gaps.md` 與本 Phase 文件。

## Acceptance Criteria

1. In-scope public getters 在讀取 NPC mode/belief/profile/latch 欄位前拒絕固定 Career route，不回傳空值或預設狀態。
2. observe-only actor-internal helper 不經 public guarded getter；不改 actor runtime state、tick、RNG、策略或下單順序。
3. GENERAL／Legacy／Sandbox 仍由同一個 public API 取得原 mode/status/profile；Legacy capture/publish consumers 不改。
4. Career setter-admission fixture 使用 test-only helper 讀取初始與 setter 後狀態；production API 不新增 trusted public bypass。
5. 本 Phase 只封閉列出的 getter family；其他 raw aliases、Career continuation、Gate A/B、正式 Career 啟動與 UI 均不宣告完成。

## Test Strategy

- 遵循使用者不要過度驗證與本回合不執行測試的限制：不新增或執行測試。
- 執行 production compile、窄 source/callsite scan、scoped whitespace check 及獨立 review；動態 Career denial、mode parity 與 publication behavior 不作本回合證明。

## Expected Evidence

- 每個 getter 的 Career guard 均在欄位／actor runtime 讀取前。
- observe-only public helper 改用同一 private model-owned mode calculation。
- Public snapshot consumers 仍走原 getter；Career capture/publish gate 在其前拒絕。
- Production compile、窄 caller scan、independent review 與明確未驗證清單。

## Risks

- 未來若 Career 要顯示任一 NPC 模式，必須先定義玩家可見 projection/query，不能解除 raw getter guard。
- `GameSessionRuntime` 的 Lao Wang V2 publication guard 仍使用該 getter；其有效 Career route 在既有 root persistence gate 前已拒絕。此 Phase 不開啟 Career publication。
- 未跑測試，故不證明 Legacy／Sandbox 動態相容或候選設定效果相同。

## Rollback

移除 guard 會重新暴露 NPC 策略／信念狀態，須同步重開 E3A.7 owner inventory；不可把正式 Career UI 的顯示需求當作公開模型 getter 解鎖依據。

## Open Questions

- 無待決產品語義；Career 玩家可見的研究／活動推論仍使用採納的公開痕跡規則，不透過真實 NPC mode。

## Implementer Boundary

只修改上列 model/test fixture 與文件；不得改 actor runtime、setter、Controller/View、snapshot schema、存檔或公開玩法數值。

## Acceptance Evidence（2026-11-12）

| AC | 結果 | 證據／限制 |
|---|---|---|
| 1 | Source PASS | 全部 scope 內 getter 在 mode／belief／profile／latch 欄位或 runtime 讀取前拒絕 Career。動態拒絕未測。 |
| 2 | Static PASS | Black Shark／Lao Wang observe-only predicates 使用 private current-mode helper；production compile 通過。Actor decision replay 未跑。 |
| 3 | Source PASS | `GameSessionSnapshotService` 與 `GameSessionRuntime` 原呼叫點保留；現有 Career capture/publish gate 未變。Legacy/Sandbox 動態相容未測。 |
| 4 | Source PASS | 唯一既有 Career mode assertion 改用 test-only reflection helper；沒有新增測試案例。未編譯測試來源。 |
| 5 | PASS | 本 Phase 沒有宣告其他 aliases、continuation、Gate A/B、Career launch 或 UI 完成。 |

## Verification and Review

- `mvn -q -DskipTests compile`：通過。
- Mode/belief getter 與 production caller scan：通過；其餘 snapshot/publish callers 保留在 GENERAL/restored Legacy gate 後。
- Scoped `git diff --check`：通過。
- 獨立 Reviewer 初審未發現 P0–P2；文件狀態 P3 修正後，窄 re-review 未發現 P0–P3。
- 未執行測試、test-source compilation、Career 動態拒絕、同 seed NPC behavior 或 Legacy／Sandbox runtime parity。
