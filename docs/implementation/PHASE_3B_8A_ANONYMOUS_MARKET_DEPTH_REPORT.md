# Phase 3B.8A — 老王匿名公開五檔觀察實作紀錄

## Phase 狀態

- Phase ID：`3B.8A`
- 實作：完成。
- 定向驗證：通過，`5/5`。
- Reviewer：Terra Max 首輪及修正後 re-review Gate 均 PASS，無未解 P0／P1。
- Architecture Decision：[ADR：老王匿名公開五檔觀察](../architecture/adr-anonymous-market-depth-observation-3b8a.md)。
- Phase Specification：[Phase 3B.8A 規格](PHASE_3B_8A_ANONYMOUS_MARKET_DEPTH_SPEC.md)。
- UI：沒有修改 Swing；原生 UI 驗收留到後續 UI 階段。

## 實作結果

- 新增 immutable `PublicMarketDepthObservation`，以 `AVAILABLE`／`UNAVAILABLE` 區分空委託簿與不可用來源；DTO 只含 tick、側別、價位、剩餘量及 immutable levels。
- 新增 `PublicMarketDepthProjector`，重用 `createBotMarketFrame()` 已取得的買賣 OrderBook detached snapshots，依精確價格聚合 working limit orders，買盤降序、賣盤升序，各最多五個不同價位；使用 `long` 與 `Math.addExact`。任一側來源無效或溢位時該側 fail closed，不回傳部分 levels。
- 老王的既有 `ActorObservation` 收到匿名公開深度。其他 actor 仍走舊建構路徑，預設為 unavailable；`withOwnExecutions()` 保留深度欄位。
- 深度 projector 重用 `createBotMarketFrame()` 已取得、原本用來統計散戶委託的兩側 detached snapshots，沒有增加每 tick 的全簿複製次數。
- 新深度欄位沒有接入 `LaoWangBeliefExtractor`、Goal、交易決策、public journal 或 Persistence V1。它只表示全市場掛單簿深度，無玩家歸屬。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| 1. 同價合併、兩側排序及最多五檔 | PASS | `PublicMarketDepthProjectorTest` 驗證精確價位聚合、買賣排序及六個價位只保留前五檔。 |
| 2. 空簿與無效來源區分 | PASS | 同一測試驗證空側為 `AVAILABLE` 空清單，缺少來源為 `UNAVAILABLE` 空清單；overflow fail-closed 由 `Math.addExact` source review 確認，未建立不可合理配置的溢位 fixture。 |
| 3. DTO 不攜帶個別訂單或 owner | PASS | DTO record components 僅為 tick、enum、value record 與 immutable list；未保留 `Order`、`Trader`、owner、ID、account 或 model reference。 |
| 4. 相容舊 ActorObservation 與 own executions projection | PASS | `ObservationBoundaryTest` 驗證舊 adapter 預設 unavailable，並確認 `withOwnExecutions()` 保留新深度欄位。 |
| 5. 僅老王收到新觀察且不改 Belief／Goal／下單 | PASS | `StockMarketModel.executeRetailInvestorDecisions()` 僅在老王既有 Belief observation 路徑附加資料；`LaoWangBeliefExtractor` 未修改且不讀取新欄位。 |
| 6. public journal、Persistence、交易及預設 BELIEF_OFF 不變 | PASS（source review） | diff 未修改 journal、persistence、交易或 mode 預設；新 DTO 不進存檔。 |

## 驗證

- `mvn -q '-Dtest=PublicMarketDepthProjectorTest,ObservationBoundaryTest' test`：`5 tests / 0 failures / 0 errors / 0 skipped`。
- `git diff --check`：Phase 修改之 tracked files exit `0`；僅有 Git LF-to-CRLF informational warnings。新增檔案另以 `rg -n '[\t ]+$'` 檢查，無 trailing whitespace。
- 全專案 `mvn test`、long-run、replay 與原生 UI 未執行；本 Phase 不要求這些驗證。

## Review 與修正

- Terra Max 首輪 Review Gate：PASS，無 P0／P1；提出 P2 為每 tick 重複複製全簿及 P3 為 diff-check 記錄未同步。
- P2 已修正：projector 改用既有 detached snapshots，與散戶 open-order 統計共用同一批買賣來源；舊最佳五筆 view 來源與語義維持不變。
- P3 已修正：本報告記載 targeted diff check、Exit 0、line-ending warnings 及新增檔案的獨立 whitespace scan。
- Terra Max re-review 確認共用快照消除重複全簿複製，原 P2 已解除；無新增 P0／P1。

## 限制與剩餘風險

- 買賣側分別讀取 OrderBook snapshot，沒有跨側原子一致性保證。
- DTO 是匿名全市場深度，不表示 NPC 能辨識 PLAYER、其訂單或其成交，也未實作 Attention／PLAYER Belief。
- Attention 數值、窗口／衰減、觀察者差異及 Belief save/load continuation 留待後續 Architecture Decision。

## Rollback

依 ADR 移除新 DTO、projector、`ActorObservation` 欄位與老王轉接點、定向測試及本 Phase 文件；無存檔遷移。
