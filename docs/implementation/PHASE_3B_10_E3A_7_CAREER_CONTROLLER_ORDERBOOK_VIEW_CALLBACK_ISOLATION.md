# Phase 3B.10 E3A.7 Gate A：Career OrderBook View callback isolation

## 狀態

`PENDING_ACCEPTANCE`。Career callback 保留正式交易畫面刷新，並在 raw `OrderBook` getter 前返回；production compile/source checks 完成。未執行測試、runtime callback 或 UI 驗收。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_CONTROLLER_ORDERBOOK_VIEW_CALLBACK_ISOLATION`

## Goal

Career 收到委託簿變更通知時，保留 typed formal trading screen 更新，不把 live `OrderBook` 傳給舊委託簿 View；Legacy／Sandbox 保留原有更新順序。

## In Scope

- 僅調整 `StockMarketController.onOrderBookChanged()`。
- 以同一個局部 `StockMarketModel` reference 判斷 immutable information route。
- Career 在 `getOrderBook()` 前返回；Legacy／Sandbox 繼續刷新舊 OrderBook View。
- 更新 ADR、Phase、gaps、owner inventory 與 raw-boundary 證據。

## Out of Scope

- 不改 ModelListener 派送、`onPriceChanged()`、風控、撮合或其他 callbacks。
- 不修改 MainView／OrderBookView／OrderViewer、滑價設定、Controller 建構或其他 getter consumers。
- 不封鎖 `getOrderBook()`，不啟用 Career Controller，不做原生 UI 視覺驗收。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：公開深度與玩家本人委託使用各自 typed projections；Career 不公開 live OrderBook。
- Architect 決策：Career callback 保留 `refreshFormalTradingScreen()`，跳過 raw book View；Legacy／Sandbox 保持原序。
- `StockMarketModel.isCareerInformationRestricted()` 是既有 constructor-fixed route query。

## Dependencies

- Career participant snapshot consumers 已先隔離，`getTraderSnapshots()` 也已 fixed-route fail closed。
- Career formal trading screen 已透過 generation-bound typed queries 刷新。
- `getOrderBook()` 其他 production consumers 尚未完成盤點／遷移；本 Phase 只關閉此 callback consumer。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/controller/StockMarketController.java`：只修改 `onOrderBookChanged()`。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- 本 Phase 文件。
- ModelListener callback signature 與一般場次 View refresh contract 不變。

## Acceptance Criteria

1. Callback 先呼叫 `refreshFormalTradingScreen()`，再檢查 route。
2. Career 分支不呼叫 `getOrderBook()` 或 `updateOrderBookDisplay(...)`。
3. Legacy／Sandbox 仍在 formal screen 刷新後呼叫一次 `updateOrderBookDisplay(getOrderBook())`。
4. Route 判斷使用 fixed `isCareerInformationRestricted()`，不使用 mutable `isCareerSession()` 或 `sessionGamePolicy`。
5. 不改價格 callback、風控順序、listener dispatch、EDT 排程或交易路徑。
6. 不宣稱其他 `getOrderBook()` consumers 已遷移、raw getter 可整體封鎖、Career Controller 可啟動或 Gate A 完成。

## Test Strategy

- 遵循使用者避免過度驗證的要求，不新增或執行測試。
- 執行 production compile、method-level source check 與 scoped `git diff --check`。
- 不啟動 UI；動態 callback／視覺行為留待 Career Controller 可啟動後驗收。

## Expected Evidence

- Diff 僅修改 `onOrderBookChanged()` 的 callback 消費路徑與文件。
- Source check 證明 Career guard 在 raw getter 前、Legacy／Sandbox 呼叫序保留。
- Production compile 成功。
- 明確記錄其他 raw Book consumers 及 UI 驗收未完成。

## Risks

- Career 暫時不更新舊 OrderBook View；formal typed trading screen 仍更新。
- `ModelListener` callback 不帶來源 generation；同一 callback 捕獲 model reference 不能證明延遲 callback 的跨 generation 安全。Career publish 仍關閉。
- Controller constructor、OrderViewer、matching panel、MainView slippage settings、Service、NPC 綁定及 persistence 仍有其他 raw getter paths。

## Rollback

回退前維持 Career 啟動受限；若回退，Career callback 會重新把 live book 傳給舊 View。不得在 Career 啟動後單獨移除此隔離。

## Open Questions / Follow-up

- 後續 `getOrderBook()` Career deny 前仍須逐 consumer 遷移／封鎖，並盤點真正的 Career test fixtures；不得提供一般呼叫端可用的 raw-book escape hatch。
- 新增匿名五檔 UI route、OrderViewer 或 matching panel 行為屬後續產品／UI Phase。

## Implementer Boundary

只改 `StockMarketController.onOrderBookChanged()` 與列明文件。若需要改 View、其他 controller callbacks、getter、交易或 Career launch，停止並另立 Phase。

## Implementation Evidence

- `onOrderBookChanged()` 捕獲單一 model reference；正式交易畫面先刷新，Career 隨後返回，不讀 raw `OrderBook`；一般 route 仍呼叫舊 View 更新。
- `mvn -q -DskipTests compile` 成功；method-level source check 確認正式交易畫面刷新先執行、Career guard 在 raw getter 前、General View 更新保留。scoped `git diff --check` 未報 whitespace error（僅有既有換行格式提示）。未新增或執行測試；未開 UI。
- 獨立 Reviewer 未發現 P0–P3。跨 generation callback 與動態 UI 行為仍未驗收，因此維持 `PENDING_ACCEPTANCE`。
