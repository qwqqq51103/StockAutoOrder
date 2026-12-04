# Phase 3B.8C — 老王匿名五檔 Belief Policy V2 實作報告

## 結果

- Engineering Gate：**PASS**。
- 新增明確 opt-in `GOAL_AWARE_DEPTH_V2`。有效雙側五檔深度依正規化失衡產生單一 V2 direction proposition；空側、不可用或均衡時不產生壓力 evidence。V2 不重複使用 V1 前五筆 pressure evidence。
- V2 proposition 經版本化 Goal interpreter 作既有買／賣壓 corroborating input；既有 Goal、Risk、execution 與 OrderBook 路徑保留。V1 與一般新局 `BELIEF_OFF` 預設不變。
- V2 session 一旦啟用即 sticky 禁止 snapshot/save；model 與直接 service capture 共用 lifecycle → OrderBook 鎖序，保留 POST_SETTLEMENT capture boundary。Restore pre-validator 拒絕 V2 nested mode 與 composite actor/Goal mode。
- 未加入 V2 persistence、玩家身份辨識、PLAYER Belief、Attention、UI 或價格／交易結果調參。

## 變更檔案

- Runtime／policy：`StockMarketModel.java`、`BeliefRuntimeMode.java`、`LaoWangPressurePolicy.java`、`LaoWangBeliefExtractor.java`、`LaoWangBeliefVocabulary.java`、`LaoWangBeliefRuntime.java`、`LaoWangBeliefGoalInterpreter.java`、`LaoWangGoalDecisionCoordinator.java`、`LaoWangGoalAwareRuntime.java`、`LaoWangRuntime.java`。
- Persistence boundary：`GameSessionSnapshotService.java`、`GameSessionSnapshotPreValidator.java`。
- Tests：`LaoWangDepthBeliefPolicyV2Test.java`、`GameSessionSnapshotCaptureTest.java`、`GameSessionSnapshotInvalidRestoreTest.java`。
- Contracts／status：本 Phase ADR、V2 policy contract、`game-session-snapshot-v1-implementation-contract.md`、本 Phase spec、`docs/architecture/gaps.md`。

## Acceptance Criteria

| AC | 結果與證據 |
|---|---|
| AC1 V1 frozen | PASS：`LaoWangBeliefRuntimeTest`、`LaoWangDepthBeliefPolicyV2Test` 與 V1 snapshot restore coverage 通過；V1 semantics/default 未改。 |
| AC2 有效深度 | PASS：`LaoWangDepthBeliefPolicyV2Test` 覆蓋正、負方向與 `q == 0`。 |
| AC3 空／不可用深度 | PASS：同測試覆蓋 unavailable 與任一空側；不回退 V1 pressure evidence。 |
| AC4 pressure evidence 唯一 | PASS：V2 runtime 只送相對應 V2 pressure proposition，trend/liquidity 維持原路徑。 |
| AC5 Goal 行為鏈 | PASS：`v2EvidenceReachesActualGoalMutationAtTheExistingBoundary` 證明 V2 corroboration 可在既有 T+1 boundary 建立 typed Goal；不以成交或獲利作條件。 |
| AC6 模式與 rollback | PASS：V2 只可於 session 首 tick 前選取；OFF request 到下一 tick 才 active，no-save latch 保留。無 session tick authority 的四參數 compatibility runtime fail closed。 |
| AC7 save guard | PASS：model/direct service 兩入口與 V2→OFF 均拒絕；併發 regression 證明 V2 request 與 direct capture 在同一 lifecycle lock 線性化。 |
| AC8 restore guard | PASS：forged nested/composite V2 modes 在 detached restore 前拒絕；V1 restore coverage 通過。 |
| AC9 資訊邊界 | PASS：輸入僅使用匿名 aggregate depth scalar；不讀玩家 owner、private exposure 或 order identity。Reviewer 完成 source/call-path review。 |
| AC10 範圍 | PASS：未改 snapshot schema、OrderBook、accounting、price、其他 actor、UI 或撮合；ADR、Phase spec 與既有 capture contract 已記錄有限 direct-service wait 契約變更。 |

## 驗證與 Review

- `mvn -q -DskipTests compile`：成功。
- 定向 Maven 測試六類：`37/37` 通過，0 failures、0 errors、0 skipped。包含 `LaoWangDepthBeliefPolicyV2Test`、`GameSessionSnapshotCaptureTest`、`GameSessionSnapshotInvalidRestoreTest`、`LaoWangBeliefRuntimeTest`、`LaoWangBeliefGoalShadowDomainTest`、`GameSessionSnapshotRestoreCoverageTest`。
- `git diff --check`（本階段 tracked touched files）：成功；新增檔案 trailing-whitespace scan 無結果。
- Terra Max 獨立 Reviewer re-review：**PASS**，無未解 P0/P1/P2。

## Residual 與未驗證

- P3：model 暴露的 Supplier capture bridge 只能由文件與 Reviewer 限制為純讀取／DTO 組裝；Java 型別本身無法強制 callback 不做 I/O、不改狀態或不重入外部 session route。目前唯一 production caller 為 `GameSessionSnapshotService` 的純讀取組裝 callback。若新增呼叫端或擴大權限，需重開 ADR。
- 雙側五檔是分開取得的快照，沒有跨側原子一致性保證；失衡是啟發式，不是玩家意圖、機率或價格預測。
- 全專案 Maven suite、long-run characterization、V2 save/load 與 UI 未驗證；原生 Windows UI 驗收依使用者指示延後。
- G-06 的玩家身份訊號、Attention 窗口／衰減及研究結果帶回交易決策仍未完成；本 Phase 只使匿名市場深度可影響老王 Belief/Goal。
