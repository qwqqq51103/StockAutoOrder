# Phase 3B.8A — 老王匿名公開五檔觀察

## 狀態

- Phase ID：`3B.8A`
- 狀態：實作、定向驗證及 Terra Max re-review 完成。
- Architecture Decision：[`ADR：老王匿名公開五檔觀察`](../architecture/adr-anonymous-market-depth-observation-3b8a.md)
- Implementer：Main Agent。
- 原生 Windows UI 驗收：不在本 Phase 範圍；依使用者要求留到玩法後段。

## Goal

讓老王既有 pre-decision `ActorObservation` 收到由正式 OrderBook 形成、匿名且按價位聚合的最多五檔深度資料。不得因此新增 Belief、改變 Goal／下單決策或暴露玩家身分。

## In Scope

- 新增 immutable `PublicMarketDepthObservation` DTO，含 observation tick、各側可用狀態及價位／剩餘量 scalar levels。
- 新增純投影器：依精確價格合併 working limit orders；買盤降序、賣盤升序，各保留五個不同價位；以 `long` 和 `Math.addExact` 累加。
- 將 DTO 作為可選欄位接入 `ActorObservation`；舊建構路徑預設為 unavailable，`withOwnExecutions()` 保留該欄位。
- 只在老王既有 pre-decision observation 呼叫點提供 projection。
- 新增精簡定向測試，並更新 `docs/architecture/gaps.md`；G-06 維持「缺少」。

## Out of Scope

- 玩家或 NPC 訂單歸屬、交易 attribution、玩家成交回顧、玩家 Attention／PLAYER Belief。
- Belief／Goal／交易行為變化、public journal、Persistence、Swing／Career UI。
- OrderBook 撮合契約、OrderBook lock 語義、帳務、價格、RNG、simulation tick 順序。
- 原生 Windows UI 驗收、全專案 Maven suite、long-run 或 replay。

## Dependencies

- Phase 3B.8A ADR 已採用。
- `OrderBook.getBuyOrders()`／`getSellOrders()` 分別回傳 engine-lock 下的 detached copies，兩側不是原子快照：[`OrderBook.java`](../../StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java:669)。
- 老王已由既有 `ActorObservationAdapter.fromRetailSnapshot()` 接入 observation 路徑：[`StockMarketModel.java`](../../StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java:1762)。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/belief/ActorObservation.java`：新增可選公開深度欄位並保留舊 API 行為。
- 新增 `model/belief/PublicMarketDepthObservation.java` 與純 projector；package 依現有慣例決定。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：只在老王 observation 路徑取得兩側委託簿快照並傳入 projector。
- 新增 projector 定向測試；更新 `StockMainAction/src/test/java/StockMainAction/model/belief/ObservationBoundaryTest.java`。
- `docs/architecture/gaps.md`：記錄 3B.8A 範圍與 G-06 未完成狀態。
- `docs/implementation/PHASE_3B_8A_ANONYMOUS_MARKET_DEPTH_REPORT.md`：記錄 AC 結果、定向驗證與剩餘限制。

## Acceptance Criteria

1. 每側最多五個不同價位；同價合併，買賣排序正確，使用剩餘委託量。
2. 空簿表示 `AVAILABLE` 且 levels 為空；無效來源或溢位表示 `UNAVAILABLE` 且不回傳部分 levels。
3. DTO 僅含 tick、availability、價格與數量等 scalar／enum／immutable list；沒有 `Order`、`Trader`、owner、order ID、帳戶或 model 參考。
4. 舊 `ActorObservation` 建構路徑預設 unavailable；補入 own executions 後仍保留公開深度 observation。
5. 老王收到新欄位；其他 actor 路徑不變。`LaoWangBeliefExtractor` 不讀新欄位，Belief／Goal／訂單行為不因本 Phase 改變。
6. public journal、存檔 schema、交易與預設 `BELIEF_OFF` 不變。

## Test Strategy

只跑 projector 與 observation boundary 定向測試，並執行 `git diff --check`。測試涵蓋同價聚合、排序、五檔上限、空簿／不可用區別、DTO 不含 owner reference，以及 `withOwnExecutions()` 保留欄位。若正常 `Order` 無法建構溢位案例，使用純輸入 helper 測試；若仍無法合理構造，記錄 source review 證據，不加入大型 fixture。

## Expected Evidence

- 定向測試輸出與 `git diff --check` 結果。
- 每項 Acceptance Criteria 的結果及必要 source review 證據。
- 限定在本 Phase 邊界內的 Git diff。

## Risks

- 買賣兩側 snapshot 分開取得，不保證跨側一致。
- 這是匿名市場深度，不具有玩家專屬語義；不可描述為 PLAYER belief 或 Attention。
- DTO 只新增至 actor-local observation；若 extractor 或 goal runtime 在實作中開始消費它，須停止並回到 Architecture Gate。

## Rollback

移除 DTO、projector、`ActorObservation` 欄位及轉接點、定向測試與文件紀錄；不需遷移存檔。

## Open Questions

- PLAYER 可辨識公開來源與身分不確定性。
- 不同 NPC 的觀察能力差異。
- Attention 計算窗口、衰減及可觀察表現。
- 將來若觀察會影響 Belief／Goal 時，Belief 的 save/load continuation 語義。

以上不影響 3B.8A，保留為後續 Phase 的 Pending 問題，不由 Implementer 猜定。

## Implementer Boundary

只修改本規格列出的 DTO、projector、`ActorObservation`、老王既有呼叫點、定向測試及 Gap 文件。不得修改 `LaoWangBeliefExtractor`、Goal／策略、玩家私有 DTO、Persistence、public intelligence journal、OrderBook 或 UI。若要讓此觀察改變 Belief／行為，停止相關修改並回到 Architecture Gate。
