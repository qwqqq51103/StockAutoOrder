# Phase 3B.8D.1 — Belief／Goal 精確記憶體續跑實作報告

## 結果

Phase 3B.8D.1 為兩個認知元件新增 immutable、版本化的 continuation state。Restore 會先驗證 owner、policy、數值、時間、容量、唯一性、window streak 與 cache 一致性，完成全部檢查後才替換 owner 狀態。

此 Phase 只提供記憶體 API：沒有接入 `LaoWangRuntime` actor restore 或 Persistence；`GOAL_AWARE_DEPTH_V2` 的 sticky 禁存與 fail-closed restore 規則維持不變。沒有改玩法、交易、帳務或 UI。

Architecture Decision：[3B.8D V2 continuation ADR](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)。Phase Specification：[3B.8D.1 spec](PHASE_3B_8D_1_BELIEF_GOAL_MEMORY_CONTINUATION_SPEC.md)。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| 1. Belief exact capture／restore | PASS | 測試保留 UNKNOWN 非零有號分數、最後 evidence category、policy、contributors 與後續 decay 結果。 |
| 2. Goal exact capture／restore | PASS | 測試保留有序 window、兩方向 cooldown、candidate、streak、時間、sequence 與計數器。 |
| 3. same-tick cache | PASS | 還原後重複 evaluate 回傳原 cached evaluation，並只增加 duplicate counter。 |
| 4. invalid restore atomicity | PASS | 定向測試確認重複 Belief key、矛盾 Belief 時間、錯誤 Goal owner、Goal 時鐘超出 T+1、進度／暫停時鐘晚於 `updatedTick`，及 cache 的 candidate type 與 assessment 不一致均會拒絕；拒絕後 capture 不變。政策、數值與容量 guard 已在 restore 前置驗證中，未逐項新增測試。 |
| 5. V2 save gate／V1 contract | PASS | 本 Phase 未改 persistence、snapshot、codec 或 V2 fail-closed gate。 |

## 驗證

- 指令：`mvn --% -q -Dmaven.compiler.useIncrementalCompilation=false -Dtest=ActorBeliefEngineContinuationTest,LaoWangGoalDecisionCoordinatorContinuationTest test`。
- 結果：`6 tests / 0 failures / 0 errors / 0 skipped`；Maven test compile 強制重編譯成功。
- 未執行：全專案 Maven suite、long-run、V2 save/load、Swing UI 與原生 Windows 驗收。
- Reviewer Gate：**PASS**；獨立 Reviewer 確認無未解 P0／P1／P2。政策、數值與容量 guard 尚未逐項新增測試，記為 P3 residual validation。

## 修改檔案

- `StockMainAction/src/main/java/StockMainAction/model/belief/ActorBeliefEngine.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/LaoWangGoalDecisionCoordinator.java`
- `StockMainAction/src/test/java/StockMainAction/model/belief/ActorBeliefEngineContinuationTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/agent/LaoWangGoalDecisionCoordinatorContinuationTest.java`
- `docs/architecture/adr-lao-wang-depth-v2-continuation-3b8d.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_8D_1_BELIEF_GOAL_MEMORY_CONTINUATION_SPEC.md`
- 本報告

## 風險與後續

- 元件層狀態 API 不等同完整 actor/session continuation；3B.8D.2 前仍不可把 V2 存檔／載入解禁。
- 同 tick cached evaluation 目前保存在記憶體 DTO；如何映射為持久化 wire data 留待 D.2。
- D.2 仍需盤點 sticky mode、execution queues、Goal owner/history/pending progress、risk/cache、compatibility handoff 與 lifecycle policy clocks/cooldowns，並另定 schema 2 與 V1 相容策略。
- G-06 玩家身份、注意力窗口及衰減規則仍需產品決策；本 Phase 未觸及。原生 UI 驗收仍延後。
- Reviewer P3 residual：政策、數值與容量拒絕分支已由 restore 前置驗證程式碼確認，但沒有逐項獨立測試；不阻擋本 Phase Engineering Gate。
- Rollback：移除 D.1 DTO／capture／restore 方法及其測試和文件；保留 V2 禁存 fail-closed 規則，不需資料遷移。
