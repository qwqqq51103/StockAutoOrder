# Phase Specification：3B.8D.1 — Belief／Goal 精確記憶體續跑狀態

## Phase Status

- Phase ID：`3B.8D.1`
- 狀態：Engineering Gate PASS
- Architecture Decision：[老王匿名深度 Belief V2 續跑狀態 ADR](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)
- 前置 Phase：3B.8C Engineering Gate PASS

## Goal

為 Lao Wang 的 Belief engine 與 Goal decision coordinator 新增可精確捕捉、驗證與還原的 immutable 記憶體狀態介面。此 Phase 不接入存檔；`GOAL_AWARE_DEPTH_V2` 仍維持禁止存檔／續跑。

## In Scope

- `ActorBeliefEngine` continuation state：owner、政策、更新時間與計數器；每個 Belief 的原始有號分數、時間戳、最後 evidence category，以及依原順序保存的 contributors。
- `LaoWangGoalDecisionCoordinator` continuation state：owner/symbol、目前與 terminal Goal、原順序 evidence window、各 GoalType 的 cooldown、候選方向、streak、時間戳、sequence、計數器及可用時的同 tick cached evaluation。
- Restore 前完整驗證 owner、政策、數值、時間範圍、容量、唯一性與 cache consistency；驗證失敗不修改既有狀態。
- 保留現有 continuation／restore 方法與 3B.8C 行為。

## Out of Scope

- Persistence、snapshot／codec／fingerprint、V2 save/load 解禁。
- `LaoWangRuntime` actor-level 完整 continuation、V2 sticky latch、execution queues、compatibility handoff、lifecycle policy continuation。
- UI、Attention／G-06、玩家歸因，以及任何 Belief／Goal policy 或行為調整。

## Dependencies

- Phase 3B.8C anonymous depth Belief policy V2。
- [3B.8D Architecture Decision](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)。
- 現有 Belief／Goal runtime state owner 與 deterministic continuation 不變量。

## Affected Modules／Files／Contracts

- `model/belief/ActorBeliefEngine.java` 及其新 immutable exact continuation state DTO。
- `model/agent/LaoWangGoalDecisionCoordinator.java` 及其新 immutable exact continuation state DTO。
- 兩個元件的定向 continuation 測試。
- 本 Phase spec、Architecture Decision 與 `docs/architecture/gaps.md`。
- 不修改 `persistence/`、snapshot／codec、V1 contract、OrderBook、AccountLedger、OrderRequest 或 UI。

## Acceptance Criteria

1. Belief capture／restore 保留 UNKNOWN 的非零有號分數、最後 evidence category、contributors 順序、政策設定與計數器；restore 後後續 update／decay 結果一致。
2. Goal capture／restore 保留最多八筆 window 樣本原順序、兩方向 cooldown、candidate、streak、時間、sequence、重複計數及 cached evaluation。
3. 同 tick 重複 evaluate 在還原後使用原 cached evaluation，不重跑判斷或重複增加 evidence window。
4. 錯誤 owner／政策、超界數值、無效時間、重複 Belief key、超容量或不一致 cache 會在修改狀態前拒絕；拒絕後重新 capture 與原狀態相同。
5. 本 Phase 不解除 V2 禁存，不改 3B.8C behavior、V1 restore 或 save schema。

## Test Strategy 與 Expected Evidence

- 執行兩個精簡定向 JUnit 類別：`ActorBeliefEngineContinuationTest`、`LaoWangGoalDecisionCoordinatorContinuationTest`。
- 強制重編譯並執行上述測試類別；以 scope diff 與 `git diff --check` 核對範圍。
- 不執行全專案 Maven suite、long-run、UI 或原生驗收。

## Risks、Rollback 與 Residuals

- 漏存可影響後續 update／decay／Goal 決策的欄位會使續跑不精確。
- DTO 若暴露可變集合或 restore 先改後驗證，會破壞狀態完整性。
- 回滾只移除 D.1 新增 DTO／方法／測試與本 Phase 文件，不改資料格式；V2 禁存 fail-closed 必須保留。
- 3B.8D.1 完成後，actor-level state、Persistence V2、G-06、UI 與原生驗收仍未完成。

## Open Questions 與 Implementer Boundary

- D.1 可安全限定在 Belief engine 與 Goal coordinator 的記憶體狀態。
- 同 tick cached `Evaluation` 目前為記憶體中的不可變物件；其持久化 wire DTO 留給 D.2，不得在本 Phase 序列化。
- Implementer 僅可修改本規格列出的元件、新 DTO、定向測試、Phase evidence 與 gap 記錄；不得接入 Persistence、改 actor/session ownership、解禁 V2 存檔或改玩法規則。
