# Phase 3B.9D.0：WorldEvent／News／delivery 結構接縫 — Implementation Report

## 結果

Phase 3B.9D.0 AC1–6 全數 PASS。已建立獨立 Event／News／delivery contracts 與 deterministic test fixture；本 Phase 不接入實際遊戲，也不宣稱 GDD Slice D 已完成。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| AC1 新聞可無真實事件 | PASS | `NewsItem` 不帶 `WorldEvent` 關聯；測試建立無真事件連結的來源 claim 並成功送達。 |
| AC2 公開聲明不等於系統真值 | PASS | `CONFIRMATION`／`CLARIFICATION` 是 `statementType`；`DeliveredNews` 沒有真值連結或 `WorldEvent` 欄位。 |
| AC3 tick 與收件者隔離 | PASS | `deliveredTo(recipient, tick)` 僅回傳指定收件者且 `deliverAtTick <= tick` 的消息；測試覆蓋到期前與其他收件者。 |
| AC4 不回傳 pending plan | PASS | 公開查詢只回傳 `List<DeliveredNews>`，沒有 pending plan getter；未到送達 tick 的 plan 不會出現在結果。 |
| AC5 同 tick 穩定排序 | PASS | `(deliveredAtTick, sequence)` 排序；同收件者／tick 的重複排序鍵會被拒絕；測試以反向輸入順序確認穩定輸出。 |
| AC6 與 legacy Effect 隔離 | PASS | news package 沒有 legacy `Effect` 欄位或遊戲路徑引用；測試檢查各 contract 的直接欄位型別。 |

## 修改範圍

- 新增 `model/game/news/`：`WorldEvent`、`NewsItem`、`NewsRecipientId`、`NewsDeliveryPlan`、`DeliveredNews`、`NewsDeliveryContract`。
- 新增 `NewsDeliveryFixture` 與 `NewsDeliveryContractTest`。
- 新增 Event／News 分離 ADR 與本 Phase spec/report，更新 `gaps.md` 的 G-09 現況與 §2.39。
- 未修改 `StockMarketModel`、`ScenarioEventEngine`、`ActorObservation`、角色、OrderBook、UI 或 persistence。

## 驗證

執行於 `StockMainAction/`：

```text
mvn -q "-Dtest=NewsDeliveryContractTest,PublicMarketActivityJournalTest,ObservationBoundaryTest,OrderBookAccountingTest,OrderBookInOutTest" test
```

結果：`29/29` tests passed，0 failures、0 errors、0 skipped。`git diff --check` 通過。

Terra Max Reviewer Gate：**PASS，無未解 P0／P1／P2**。Reviewer 未重跑測試，依本報告所列 evidence 審查。

## Residual Risk 與未驗證事項

- Recipient ID 由呼叫者提供；本 contract 本身不是身份授權邊界。正式接入時必須由 runtime 綁定 actor/player 身份及可查閱的 recipient ID。
- 本 Phase 沒有實際事件產生、News 傳播、可信度、事件數值、NPC 解讀、persistence 或 UI；G-09 仍為風險，GDD Slice D 尚未完成。
- 未執行完整 Maven suite、long-run、native UI 或正式存檔流程；這些皆不屬於本 Phase。

## Rollback

移除新增 `model/game/news` DTO、delivery contract、測試 fixture 與本 Phase 文件即可；保留 legacy ScenarioEventEngine／Effect 與所有既有資料。
