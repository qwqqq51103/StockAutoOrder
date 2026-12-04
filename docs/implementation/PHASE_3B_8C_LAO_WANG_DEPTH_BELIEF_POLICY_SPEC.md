# Phase 3B.8C — 老王匿名五檔 Belief Policy V2

## Phase 狀態

- Phase ID：`3B.8C`
- 狀態：Engineering Gate PASS；compile 成功、六類定向測試 37/37 通過；Terra Max Reviewer 完成 re-review，無未解 P0/P1/P2。P3 Supplier callback residual 與未驗證範圍見 [Implementation Report](PHASE_3B_8C_LAO_WANG_DEPTH_BELIEF_POLICY_REPORT.md)。
- Architecture Decision：[ADR：Phase 3B.8C 老王匿名五檔 Belief Policy V2](../architecture/adr-lao-wang-depth-belief-policy-v2-3b8c.md)
- Implementer：Main Agent；本專案沒有 Project Worker。
- 原生 Windows UI 驗收：依使用者要求延後。

Implementation Report：[Phase 3B.8C 實作報告](PHASE_3B_8C_LAO_WANG_DEPTH_BELIEF_POLICY_REPORT.md)。

## Goal

讓老王在新 session 中明確選取 `GOAL_AWARE_DEPTH_V2` 時，以匿名五檔深度形成 versioned pressure Belief，並讓該 Belief 經既有 Lao Wang Goal、Risk、execution 與 OrderBook 路徑影響行為；保持 frozen Cognitive V1 與一般啟動預設。

## In Scope

- 新增獨立 V2 bid/ask depth-dominant propositions；不重定義 V1 propositions。
- V2 只在兩側 depth `AVAILABLE` 且都非空、總量大於零時計算 `q=(sumBid-sumAsk)/(sumBid+sumAsk)`；正負方向各送一筆相對應 evidence，strength 為 `abs(q)`；零值、空側、雙側空、unavailable 不送 pressure evidence。
- V2 模式完全取代 V1 前五筆壓力 evidence；每 tick 最多一份 pressure evidence。Trend/liquidity V1 evidence 保持原有 mapping。
- 新增 versioned V2 Goal interpreter 路徑，`market.bid_depth_dominant.v2`／`market.ask_depth_dominant.v2` 擔任原買/賣壓 corroborating role；沿用既有 Goal lifecycle、Risk 與 execution contract。
- 新增 actor-scoped `GOAL_AWARE_DEPTH_V2` opt-in；V1、`BELIEF_OFF` 與一般新局預設不變。
- V2 選擇須限於新 session／第一個 simulation tick 前，並設置 session-owned sticky no-save guard。
- 在 `StockMarketModel.captureSnapshot()` 及 `GameSessionSnapshotService.captureAtQuiescentBoundary()` 拒絕 V2 session 保存，包含已切回 `BELIEF_OFF` 的 session。
- 兩 capture 入口與 V2 request 共用既有 `simulationLifecycleLock`；保持 `lifecycle → OrderBook` 鎖序及 POST_SETTLEMENT 判準。直接 service call 改由 model 取得並驗證 quiescence；其他執行緒會等候目前 model route 完成，同執行緒 mid-tick 重入仍 fail with `NOT_QUIESCENT`。
- 更新 Gaps、V2 policy contract、Phase 規格與實作報告。

## Out of Scope

- 修改 Cognitive V1 的 proposition、threshold、evidence mapping、gain、decay、Goal mapping 或 frozen contract。
- PLAYER attribution、PLAYER Belief、NPC Attention、influence、其他 actor 消費。
- V2 snapshot/save/load、schema/codec/fingerprint/repository migration、Career/交易日狀態機。
- UI/原生視覺驗收、預設 rollout、long-run characterization、P&L/勝率/價格結果調參。
- 修改 OrderBook、AccountLedger、撮合、結算或價格形成。

## Dependencies

- Phase 3B.8A 的 `PublicMarketDepthObservation` 已提供匿名最多五價位深度。
- Phase 3B.8B 已保留 shadow comparator；其 `±0.18` 只作影子比較，不能成為 V2 門檻。
- Phase 2C.6 Lao Wang `GOAL_AWARE` actor-scoped execution path 已存在；V2 只替換 pressure cognition source。
- `GameSessionSnapshotService.captureAtQuiescentBoundary()` 與 `StockMarketModel.captureSnapshot()` 都是必須封住的保存入口。

## Affected Modules / Files / Contracts

預期修改範圍：

- `model/belief/BeliefRuntimeMode.java`：新增明確 V2 opt-in mode。
- `model/agent/LaoWangBeliefVocabulary.java`、`LaoWangBeliefExtractor.java`、`LaoWangBeliefGoalInterpreter.java`：新增 V2 propositions、depth-only pressure extraction 與版本化 Goal interpretation；保留舊路徑。
- `model/agent/LaoWangPressurePolicy.java`：明確分隔 V1 order-volume 與 V2 price-level pressure policy。
- `model/agent/LaoWangBeliefRuntime.java`、`LaoWangRuntime.java`、`LaoWangGoalAwareRuntime.java`、`LaoWangGoalDecisionCoordinator.java`：V2 選擇、tick boundary 與 Goal consumer 接線。
- `model/StockMarketModel.java`、`persistence/capture/GameSessionSnapshotService.java`：session selection 與雙入口 sticky no-save guard。
- `docs/architecture/game-session-snapshot-v1-implementation-contract.md`：記錄 direct service capture 導入 model lifecycle facade 後的呼叫、鎖序與等待契約；不改 POST_SETTLEMENT capture 定義。
- `persistence/restore/GameSessionSnapshotPreValidator.java`：拒絕任何含 V2 mode 的 snapshot，避免手工或舊 DTO 將不可保存政策帶入 restore。
- 相關 Belief、Goal-aware、snapshot capture 測試。
- 新增 V2 policy contract；更新 `docs/architecture/gaps.md`、本 Phase 文件及實作報告。

若實作需擴及 snapshot schema、codec、restore 或其他 actor，先停止並重新審視 ADR 與 Phase scope。

## Acceptance Criteria

1. **V1 Frozen：**既有 V1 extractor proposition/evidence、Goal mapping、預設 `BELIEF_OFF` 與 V1 save/restore 未改變；原 V1 定向測試通過。
2. **有效深度：**兩側均可用且非空時，按 ADR 計算 normalized imbalance；`q>0`/`q<0` 只產生對應 V2 proposition，strength 為 `abs(q)`，`q==0` 不送 evidence。
3. **無效／空深度：**unavailable、買側空、賣側空、雙側空都不送 V2 pressure evidence；V2 不退回 V1 pressure source，也不推導 neutral 或反證。
4. **Evidence 唯一：**V2 同 tick 不產生舊 V1 pressure evidence；其他 trend/liquidity evidence 與 `updateAtMostOnce` 行為維持既有語義。
5. **Goal 行為鏈：**V2 pressure proposition 只作既有 corroborating input；定向測試證明它可經既有 `LaoWangGoalAwareRuntime` 在既有 T+1 mutation boundary 建立 typed Goal。成交、價格或獲利結果不作驗收條件。
6. **模式邊界：**V2 僅能在新 session 首 tick 前選取；V1 與 `BELIEF_OFF` default 不變；rollback 走既有 tick boundary handoff。
7. **Save guard：**V2 session 在 model capture 和直接呼叫 `GameSessionSnapshotService` 兩入口均 fail closed，錯誤碼為 `UNSUPPORTED_CONTINUATION`；切回 OFF 後仍拒絕；一般 V1 session capture 不受影響。V2 request 與 capture 在同一 lifecycle lock 線性化，capture 先取得鎖時完成合法 V1 snapshot，request 先取得鎖時 capture 拒絕。
8. **Restore guard：**pre-validator 對 forged snapshot 中的 `GOAL_AWARE_DEPTH_V2` fail closed，且在 detached runtime 建立前拒絕；V1 snapshots 正常還原。
9. **資訊邊界：**新 evidence 只依 immutable 匿名深度 scalar；不讀 PLAYER owner/private exposure/order identity；Gap 明確保留 G-06 缺少。
10. **範圍：**無 OrderBook/accounting/price/UI/other actor 變更，且 V2 不宣稱可存檔、續跑、Attention 或 Career 完成。

## Test Strategy

只做風險相稱的定向驗證，不跑全專案/長跑：

- V2 extractor：正向、負向、q=0、availability/空側邊界。
- V1 extractor/runtime 原有代表性 fixture parity。
- runtime/Goal integration：確認 V2 runtime 選擇新 evidence，V1 interpreter 忽略 V2 proposition，V2 policy 可沿既有 Goal lifecycle 建立 typed Goal。
- 模式初始化與 rollback 邊界。
- save guard：model capture、直接 service capture、V2→OFF sticky 拒絕，以及普通 V1 capture 可用。
- capture/request lock serialization regression；驗證兩入口共享 lifecycle boundary，且鎖序仍為 lifecycle → OrderBook。
- restore pre-validator：含 V2 mode 的 forged snapshot 在建構 detached model 前遭拒，普通 V1 snapshot restore 不變。
- 相關 targeted Maven tests 與 `git diff --check`。

## Expected Evidence

- 每項 AC 的 source/test 對照結果。
- 定向測試結果與 V2 行為鏈 evidence。
- V1 path parity evidence。
- 兩個 V2 save capture 入口的拒絕 evidence。
- Reviewer Gate；G-06、跨場次保存、Career 與 UI 明確記為未完成。

## Risks

- 兩側 order-book depth 是分開取得的快照，V2 比例不是原子時點。
- depth pressure 是啟發式而非玩家 attribution 或未來價格預測。
- 不送新 evidence 時，既有 V2 pressure Belief 仍按原 lifecycle 衰減；舊的反向 proposition 不會被一次相反觀察自動清除。
- V2 session 禁止保存，限制實際遊玩連續性；未來解除前需完整版本化 continuation。
- `GOAL_AWARE_DEPTH_V2` 是 opt-in API，非正式 UI rollout。

## Rollback

預設不啟用。運行中可於 tick boundary 切到 `BELIEF_OFF`，沿用實際 Goal handoff；sticky no-save guard 留到 session 結束。保留 V1 saves 與 V1 restore；不可把 V2 session 轉存為 V1。回退程式碼前結束所有 V2 session。

## Open Questions

- V2 save/load 與 exact continuation state 是後續獨立 persistence phase。
- PLAYER 身分關聯、Attention window/decay、公開表現及 Career 使用時機仍待 GDD/產品決策。

## Implementer Boundary

Main Agent 僅修改上述老王 V2 policy/runtime、capture guard、定向測試與對應文件。Architecture Decision addendum 允許為 V2 no-save guard 將直接 service capture 納入既有 model lifecycle → OrderBook 鎖序，並更新其 quiescence 前置條件；不改 POST_SETTLEMENT capture 時點。不得修改 V1 Belief semantics、玩家歸因、其他 actor、UI、OrderBook/accounting 或 schema。若要改 POST_SETTLEMENT 定義、鎖序、等待／超時語義、Supplier callback 權限或支援 V2 save/restore、同 session 政策遷移，停止並重做 Architecture Decision。
