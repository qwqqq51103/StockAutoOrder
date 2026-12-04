# Phase 3B.10 E3A.7 Gate A：Career ModelListener NPC aggregate isolation

## 狀態

`SUPERSEDED_BY_PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE`（2026-11-13）。本 Phase 原規格要求保留 Career 舊 `ModelListener.onUserAccountUpdated`，後續採納的 [E3A.7 dispatch closure decision](../architecture/adr-career-information-boundary-e3a7.md) 改為 Career 不向公開可變 listener list 派送任何舊 callback，玩家帳戶改由 typed query 取得。後續 dispatch-closure Phase 以 `StockMarketModelCareerListenerBoundaryTest` 2/2 驗收 Legacy／Sandbox 相容、Career callback 抑制與 typed trade projection，並由 `StockMarketModelCareerIndicatorSamplesAcceptanceTest` 3/3 補足指標仍更新；其狀態為 `DONE_WITH_RESIDUAL_RISK`。本 Phase 的舊 AC2／callback-preservation contract 已不再適用，不能再當成獨立 Gate A blocker。其他 listener lifecycle 與 Gate A／B 仍未完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_NPC_AGGREGATE_ISOLATION`

## Goal

Career 不讀取或派送 `onMarketStateChanged` 中的 NPC 現金、持股、目標價及成本資料；玩家自己的 `onUserAccountUpdated` 與其他現有 callback 維持不變。

## In Scope

- 僅修改 `StockMarketModel.notifyAccountState()`：依 immutable constructor-selected `mainForceDiagnosticRoute`，Career 跳過 NPC aggregate 欄位讀取與 `onMarketStateChanged` 呼叫。
- 保留其後的 `onUserAccountUpdated`，維持原資料、呼叫順序與 EDT 時序。
- 讓 `notifyListenersOfUpdates()` 及 `updateLabels()` 共用此 guard，避免路徑不一致。
- 更新 E3A.7 ADR、owner inventory、gaps 與此 Phase 的 implementation evidence。

## Out of Scope

- `onPriceChanged`、技術指標計算、`onOrderBookChanged`、`sendInfoMessage` 及其他 ModelListener callbacks。
- Controller、View、UI 預覽、Career launch、競賽資料、RiskOrder DAY／close／tick 時序。
- 停用整個 Career ModelListener、改動 Legacy／Sandbox callback 行為或 callback 執行緒。
- 其他 raw aliases、OrderBook async logger、Gate B、E3 persistence。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md` 的 E3A.7 ModelListener 邊界與本次 `Career NPC aggregate callback isolation` 子決策。
- Architect 窄決策：只略過 NPC aggregate callback；保留 player callback、price callback 及其既有副作用與時間順序。不新增產品或 Career 通知契約。

## Dependencies

- `StockMarketModel` private constructor 已以初始 session origin 建立 immutable `mainForceDiagnosticRoute`；不得用 mutable `sessionOrigin` 或 `isCareerSession()` 判斷本 callback route。
- Career player account facts／交易與 public price／WAP 已有 typed routes；本 Phase 保留既有玩家帳戶 callback。
- 目前唯一 production `ModelListener` consumer 是 `StockMarketController`；其 NPC aggregate callback 只更新市場真值標籤，Legacy／Sandbox 路徑須維持原行為。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：僅修改 `notifyAccountState()` 的 Career 分支。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- 本 Phase 文件。
- Contract：Career 不讀取、不派送 NPC aggregate callback；仍派送本人帳戶 callback。其他 listener callback 不變。

## Acceptance Criteria

1. Career route 下，在讀取任何 NPC aggregate 前略過 `onMarketStateChanged`；不得呼叫散戶平均現金／持股、MainForce 帳戶／目標／成本或做市商資金／持股 getter。
2. Career 仍呼叫 `onUserAccountUpdated`，持股、現金、平均成本與停利價語義不變。
3. Legacy／Sandbox 仍依原順序呼叫 NPC aggregate 與玩家帳戶 callbacks，資料及執行緒行為不變。
4. `notifyListenersOfUpdates()` 仍完成價格、SMA、波動、RSI、WAP、MACD、布林帶、KDJ 計算並更新 `lastMacdHist`／`lastK`；不得在方法開頭對 Career 提早 return。其他 EDT callback 順序不變。
5. `updateLabels()` 仍經 `notifyAccountState()` 更新玩家帳戶，只省略 Career NPC aggregate callback。
6. 不修改 `onPriceChanged` 或其他 callbacks，不變更撮合、帳務、風控、事件、DAY／close／tick 行為。
7. 本 Phase 不代表完整 ModelListener 隔離或 E3A.7 Gate A／B 完成。

## Test Strategy

- 遵循使用者避免過度驗證的要求，不新增或執行測試。
- 執行 production compile、source checks 與 scoped `git diff --check`；檢查 Career guard 位於 NPC aggregate getter 前，玩家 callback 仍在同法原位置。
- 確認 `notifyListenersOfUpdates()` 的 indicator 計算/cache 更新未被 guard 短路，Legacy／Sandbox 呼叫路徑保持原順序。
- 未有動態行為／相容證據時，Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- `notifyAccountState()` 的 Career branch 在求值 NPC payload 前跳過；Legacy／Sandbox 保留原 payload 與呼叫順序。
- `onUserAccountUpdated` 仍觸發，兩個呼叫方 `notifyListenersOfUpdates()`、`updateLabels()` 均使用相同 helper。
- Price callback、技術指標快取、EDT scheduling 及 controller risk／alert 呼叫鏈均未修改。
- Production compile、source/diff checks、獨立 Reviewer 結果，以及未執行的動態驗證項目。

## Risks

- 若對 `notifyListenersOfUpdates()` 整體 return，會停止供 NPC 下一輪決策使用的技術指標狀態更新。
- 若省略 `onPriceChanged`，會影響 Controller 風控、價格提醒與玩家統計的現有時序；本 Phase 禁止此改動。
- `sendInfoMessage`、`onOrderBookChanged`、公開 mutable listener list 與其他 callback 仍有各自資訊邊界風險，不能把本 Phase 當完整隔離。
- E4 若啟用 Career Controller，`updateCompetition()` 與參與者表格會讀取目前尚未 Career-guarded 的 `getTraderSnapshots()`，存在 NPC 真值外洩風險；須先遷移至核准 projection 或關閉該 Career consumer。若先加入 getter guard，`onPriceChanged()` 中 `updateCompetition()` 的例外也可能使後續風控評估跳過。
- Career RiskOrder 尚無跨日續存與最後一 tick／CLOSE_PENDING 時序決策；未定義前不得在本 Phase 移動或啟用其觸發路徑。

## Rollback

回復 `notifyAccountState()` 的 Career guard 即恢復原 callback。回復後須重新標示此 NPC aggregate 出口在 Career 尚未封閉；Career launch／persistence 仍保持 gated。

## Open Questions

- 本 Phase 無待決的 NPC aggregate 產品語義；Career 省略此 NPC 真值通知。
- E4 Career dashboard 的 `updateCompetition()`／參與者表格需改用核准 roster projection 或停用其 Career 真值消費，再啟用 Controller；目前 `getTraderSnapshots()` 未有 Career fail-closed。
- 若 Career 日後要顯示 NPC 活動或競賽資料，須使用核准的 typed projection。
- RiskOrder 在 Career 收盤是否失效、最後 tick 取樣與 CLOSE_PENDING admission 順序，需在啟用 Career 條件單前獨立決策。

## Implementer Boundary

只修改 `StockMarketModel.notifyAccountState()` 的 Career 分支及列明文件；不得更動 `onPriceChanged`、其他 callbacks、Controller／View、Legacy／Sandbox 路徑或交易語義。若實作需要改變交易或 callback 排序，停止並重新走 Architecture Gate。

## Implementation Evidence

- `notifyAccountState()` 現在依 immutable `mainForceDiagnosticRoute` 在讀取散戶、MainForce 與做市商 aggregate 前略過 Career `onMarketStateChanged()`；`onUserAccountUpdated()` 仍在原位置呼叫。`notifyListenersOfUpdates()` 的指標計算及 cache 更新、價格／indicator callbacks、`updateLabels()` 呼叫路徑均未改。
- `mvn -q -DskipTests compile` 成功；source check 確認 callback guard 位於 NPC getter 前，玩家 callback 保留，ModelListener NPC aggregate dispatch 只有此一呼叫點。`git diff --check` 未報 whitespace error（只有既有換行格式提示）。
- 未新增或執行測試。獨立 Reviewer 未發現 P0–P3。Legacy／Sandbox payload／EDT runtime parity 尚未動態驗證，因此 Phase 保持 `PENDING_ACCEPTANCE`。
- `StockMarketModel.java` 有其他既存 dirty changes；本 Phase 不把整個檔案差異歸因於此 callback slice。

## Supersession Record (2026-11-13)

本 Phase 保留為歷史設計與實作記錄。現行 Career contract 由 [Career legacy ModelListener dispatch closure](PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE.md) 及後續 ADR addendum 決定：Career 的舊 listener 清單完全不派送，玩家帳戶使用 approved typed query；不得依本 Phase 原 AC2 恢復 `onUserAccountUpdated` callback。這項 supersession 不代表 ModelListener generation/lifecycle、Career launch 或 E3A.7 Gate A／B 已完成。
