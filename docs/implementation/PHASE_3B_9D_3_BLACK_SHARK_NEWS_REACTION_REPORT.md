# Phase 3B.9D.3：Black Shark 新聞反應實作報告

## 狀態

`DONE — TERRA MAX REVIEW PASS`（2026-11-06）。產品決策、Planner Ready 與 D.3 Architecture Addendum 均已完成；原 Terra Max Review 的 2 項 P1 與 1 項 P2 已完成修正及定向驗證，整個 Phase re-review PASS。

## 實作摘要

- 新 News Sandbox 場次從第一個 tick 啟用 Black Shark `GOAL_AWARE`；一般場次仍走既有 mode。
- 在 Black Shark 決策前建立 actor-bound、immutable 的已送達 News projection；不包含 pending News、其他收件者或 WorldEvent truth。
- typed News tuple 依 D.2 source prior 轉成一次性 `PUBLIC_NEWS` Evidence；同 tick 合併一般 Evidence 後只更新 Belief 一次，更新成功才提交 processed IDs，最多 512 筆。
- 新聞方向只為非 News primary Goal evidence 提供 corroboration；不單獨建立、切換或失效 Goal。
- 經既有 Goal-aware、Risk、OrderIntent 與 OrderBook 路徑執行；沒有加入 Black Shark 的 75% 數量限制，也沒有改價或帳務捷徑。
- 新增明確 opt-in 的 News-aware Belief 更新入口：NEWS 使用 logical elapsed ticks retention，stale／retire 仍依 delivery age；延遲舊 News 保留原始時間戳，age ≥16 不進 Belief，成功更新後才提交 processed ID。

## Acceptance Criteria 結果

| AC | 結果 | 證據 |
|---|---|---|
| 1. News Sandbox 首 tick Goal-aware | PASS | `StockMarketModelNewsLifecycleTest.blackSharkStartsGoalAwareAndConsumesEachDeliveredNewsOnce`；mode 僅在 News Sandbox session policy 初始化分支指定。 |
| 2. actor-bound delivered projection 與送達時點 | PASS | `ProductionNewsRuntimeTest` 的 recipient／future tick 邊界案例；model lifecycle 測試確認 REPORT 在 publish+4 前不進入 Belief。 |
| 3. typed tuple mapping 與 source prior | PASS | `BlackSharkNewsEvidencePolicyTest` 覆蓋正負基本面、傳聞、流動性及 fail-closed tuple；`KevinNewsInterpretationTest` 確認共享 prior 未改變 Kevin 行為。 |
| 4. Evidence 欄位、exact-once 與時效 | PASS | `ActorBeliefEngineNewsTimingTest` 覆蓋 `.24 × .975^7 ≈ .201022`、逐 tick／跳 tick 等價、duplicate tick、stale=16、retire=64、延遲 age<16 contribution discount 與原 delivery timestamp、age≥16 不生效及 mixed liquidity 邊界；lifecycle test 覆蓋過期消息 ID 成功提交且不重播。 |
| 5. News 僅作 Goal corroboration | PASS | `BlackSharkBeliefNewsGoalTest` 覆蓋 News-only 不建立／失效 Goal，並驗證既有非 News primary 可由 News corroborate。 |
| 6. News 進入既有決策路徑 | PASS | `newsOnlyCorroboratesPrimaryBeforeTheExistingGoalRiskAndOrderBookPath` 比較同 seed baseline、News treatment、重複 treatment；逐 tick 完整 trace 可重現、REPORT publish+4 前 Black Shark trace 相同、送達後 proposal／intent 有差異，並證明 Goal／Risk 路徑與 intent 到達 OrderBook。 |
| 7. 不讀取 WorldEvent truth | PASS | `StockMarketModelNewsLifecycleTest.blackSharkNewsReactionDoesNotReadWorldEventTruth`：只改 hidden truth，Black Shark evidence、Belief fingerprint 與 Goal trace 相同。 |
| 8. 不繞過撮合／帳務、不新增 Black Shark cap | PASS | 呼叫鏈沿既有 `BlackSharkRuntime` execution strategy／OrderBook；定向 Kevin 回歸與 News latch 測試通過；本 Phase 未修改帳務、價格或 persistence schema。 |
| 9. 可重現且不重複累積 News | PASS | lifecycle test 對同 seed News run 逐 tick 比較 delivery、Evidence、Belief、Goal/Risk、proposal/intent 與 OrderBook trace；另以 stale delayed News 重讀證明 ID 去重。 |

## 驗證

執行：

```text
mvn -q "-Dtest=ActorBeliefEngineNewsTimingTest,ActorBeliefEngineContinuationTest,BlackSharkNewsEvidencePolicyTest,BlackSharkBeliefNewsGoalTest,BlackSharkBeliefRuntimeTest,ProductionNewsRuntimeTest,StockMarketModelNewsLifecycleTest,KevinNewsInterpretationTest" test
```

結果：8 個類別、37 tests、0 failures、0 errors、0 skipped。`git diff --check` exit code 0；Git 對工作目錄既有檔案列出 LF→CRLF 提示。

沒有跑完整測試套件、長跑或 UI/native acceptance；定向 Maven 測試已編譯本 Phase main/test source。一次過寬的測試選擇曾進入 1,500／5,000／10,000 tick characterization；其舊命題數固定值 5 因 News 新命題而過時，已改為比對正式 vocabulary 大小，但依本 Phase 範圍未重跑該長跑類別。

## 架構與殘餘風險

- 沿用既有 Event／News ADR 並新增 D.3 timing addendum；仍使用 Black Shark actor-local adapter，未改 shared ActorObservation／News delivery contract、persistence schema、帳務或 OrderBook ownership。
- News session 仍由 D.2 persistence latch 禁止存讀；Black Shark processed IDs 不進 continuation。exact continuation 仍是後續工作。
- News Sandbox 改為 Goal-aware 也會使 Black Shark 的非 News 決策基線改變，屬已採納決策。
- 原生 UI 驗收與完整 Career／Sandbox 玩法循環仍依既有指示延後。

## Review History 與 Rework Gate

2026-11-05 初次 Terra Max Reviewer Gate：**REWORK**，未發現其他 P0/P1。

- **P1 — 共用 Belief retention 重複衰減：**`ActorBeliefEngine.decay()` 每 tick 對一次性 evidence 重複套用完整距離最後 evidence tick 的 retention。D.3 官方 News 初始 score .24，在 tick 8 約為 .118125，低於 unknownFloor .12；依每 tick 0.975 應約為 .201022。須按每個 logical tick 正確衰減，並補 retention／stale 16／retire 64 測試。
- **P1 — 舊 News 延遲首次處理被重新當新消息：**Black Shark Belief 暫停後重新啟用時，runtime 會從 cumulative history 消費舊 News；engine 的 apply 將 lastEvidenceTick 設為目前 tick，可能讓已超過 retire 年齡的 News 重建 ACTIVE Belief。須 fail closed 避免舊消息刷新。
- **P2 — AC6／AC9 對照不足：**目前沒有 baseline proposal/intent 差異、REPORT 送達前同 seed 等價、完整 trace 重現證據。

Architecture Gate 已於既有 ADR 新增 D.3 News Belief timing addendum，狀態 `ACCEPTED_FOR_PHASE_3B_9D_3`；Planner re-review **PASS，可進入 rework implementation**。本次新增 News-aware engine entry point，保留 legacy entry point 與非 News 行為；Black Shark runtime 僅在有 News observation 時採用新入口。定向測試與 AC6／AC9 trace 對照已補齊。2026-11-06 Terra Max 對整個 rework 範圍複審：**PASS，無未解 P0／P1／P2／P3**；依本 Phase Definition of Done 標記完成。
