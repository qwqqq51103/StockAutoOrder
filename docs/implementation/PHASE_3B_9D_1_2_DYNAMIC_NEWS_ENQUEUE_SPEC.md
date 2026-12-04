# Phase 3B.9D.1.2：隔離 News runtime 動態排程與 tick barrier

## 狀態

**READY FOR IMPLEMENTATION。** 此 Phase 只擴充 package-private 隔離 News runtime，不啟用正式事件 policy、NPC、玩家 query 或產品數值，無須等待 D.2 產品規則採納。

## Phase ID

`3B.9D.1.2_DYNAMIC_NEWS_ENQUEUE_BARRIER`

## Goal

讓隔離 `StatefulNewsDeliveryRuntime` 可安全接受執行中建立的 `NewsDeliveryPlan`，以 canonical ordering key 支援冪等重試，並用 scheduler logical tick barrier 阻止新計畫回填至已關閉或已經過的 tick；保留 D.1 固定計畫行為。

## Architecture Decision Reference

- `docs/architecture/adr-event-news-separation.md`：原 Event／News ADR、D.1 fixture runtime addendum、D.2 production integration addendum。
- 同文件新增的「隔離動態 News 排程」addendum：ordering-key idempotency、single-open-scheduler-tick barrier 及 fixture-only 限制。
- `PHASE_3B_9D_1_STATEFUL_NEWS_RUNTIME_SPEC.md`／report：已完成 D.1 固定計畫與 tick lifecycle。

## Dependencies

- 3B.9D.0 `NewsDeliveryPlan`／`NewsDeliveryContract`：已完成；ordering key 為 `(recipient, deliverAtTick, sequence)`。
- 3B.9D.1 `StatefulNewsDeliveryRuntime` 與 model-owned fixture lifecycle：已完成並通過 Reviewer。
- D.2 production policy、WorldEvent、NPC reaction 與 recipient query 仍為獨立 Pending，不是本 Phase prerequisite。

## In Scope

- 僅修改 package-private `StatefulNewsDeliveryRuntime` 及其定向測試。
- 新增接受 `plan` 與可信 `schedulerTick` 的動態 enqueue seam；同一 runtime lock 內完成驗證、索引及 queue 更新。
- 以 `(recipient, deliverAtTick, sequence)` 索引完整 `NewsDeliveryPlan`；鍵相同且完整 record 相等是 no-op 重試，鍵相同但內容不同則拒絕且不改狀態。
- 新 ordering key 必須滿足 `schedulerTick > lastAdvancedTick`、`deliverAtTick >= schedulerTick`；既有 DTO 的 `deliverAtTick >= authoredTick` 驗證維持。此 fixture transport 不增加 `authoredTick <= schedulerTick` 規則。
- 第一筆成功 enqueue 開啟該 `schedulerTick` 的 barrier；barrier 關閉前新增計畫須使用相同 scheduler tick。只有 `advanceTo(openSchedulerTick)` 能關閉 barrier；不得越過仍開啟的 scheduler tick。
- 精確重試即使 barrier 關閉後或該計畫已送達，仍為無副作用成功回應。衝突重試及所有無效操作不得改動 accepted plans、pending queue、barrier、已送達 projection 或 `lastAdvancedTick`。
- 更新 D.1.2 Phase report 與 architecture／gap 進度。

## Out of Scope

- 不連接 production `StockMarketModel` factory、正式事件 policy、`WorldEvent` 來源、NPC／player query 或 UI。
- 不改變 D.1 constructor 固定計畫、跨 tick 單調跳步、`DeliveredNews.deliveredAtTick` 或 tick 0 bootstrap 語義。
- 相同 recipient／newsId 但不同 ordering key 保留為不同傳輸紀錄；本 Phase 不判定它是重播、改期、補正或新證據。
- 不定義 production 容量、retention、overflow 或冪等索引壽命；正式接線前須另作決策。
- 不變更存檔 schema、persistence latch、OrderBook、帳務或交易行為。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StatefulNewsDeliveryRuntime.java`
- `StockMainAction/src/test/java/StockMainAction/model/StatefulNewsDeliveryRuntimeTest.java`
- `docs/architecture/adr-event-news-separation.md`
- `docs/architecture/gaps.md`
- 本 Phase implementation report

## Acceptance Criteria

1. Constructor 仍透過 `NewsDeliveryContract` 拒絕批次內重複 ordering key；D.1 固定計畫順序、tick 0、單調跳步及 immutable projection 測試保持通過。
2. 新 enqueue 以完整 ordering key 尋找已接受 plan；完整 plan 相等重試回報既有且不重送，即使已跨過 barrier 或已 delivery。
3. ordering key 相同但任一 plan 欄位不同（包含 `NewsItem.authoredTick`）時拒絕，且後續 query／時間推進結果與失敗前相同。
4. 新鍵只接受非負 scheduler tick、`schedulerTick > lastAdvancedTick`、`deliverAtTick >= schedulerTick`；無效時間不開啟 barrier、不改 queue。既有 `NewsDeliveryPlan` author/delivery contract 繼續生效。
5. 首個新鍵 enqueue 開啟單一 scheduler tick barrier；不同 scheduler tick 的新鍵及跨過 open tick 的 `advanceTo` 被拒絕且不改狀態。`advanceTo(openSchedulerTick)` 投遞到期消息後關閉 barrier；之後只能排入較晚 tick。
6. 相同 recipient／newsId 但 ordering key 不同的 plan 仍是不同傳輸紀錄；不賦予 actor/player gameplay 語義。
7. 不新增任何 production enqueue path、產品預設或未採納 D.2 數值。

## Test Strategy 與 Expected Evidence

- 擴充 `StatefulNewsDeliveryRuntimeTest` 覆蓋：tick 0 enqueue、同 tick 多筆、exact retry（送達前後）、ordering-key conflict（含 authoredTick 差異）、過期排程拒絕、single-open-tick barrier、越 tick 關閉拒絕、關閉後下一 tick enqueue、same newsId／different key、固定計畫與跳步回歸、recipient 排序。
- 重跑 `StockMarketModelNewsLifecycleTest` 確認 model-owned fixture 的 tick 0 bootstrap 與既有 D.1 latch 行為未變。
- 執行非增量 compile、上述兩個定向測試及 `git diff --check`；不跑完整 Maven suite、soak 或 UI/native 驗收。
- Expected evidence：新增 runtime methods 的精確語義、失敗前後狀態一致測試、D.1 regression 與只影響隔離 seam 的 diff。

## Risks

- accepted-plan idempotency index 與 delivered history 會隨輸入成長；僅 fixture 使用，接入 production 前必須定 capacity、retention、overflow 與冪等記錄回收規則。
- 若未來 model owner 未逐 tick 開關 barrier，D.1 既有跳步只表示 plan 的 scheduled tick 到期，不表示跳過 tick 曾執行 actor observation。
- `NewsDeliveryPlan` 可帶未來 authored tick；fixture transport 不驗證未來世界資訊權限，production source 必須另行控制。

## Rollback

移除動態 enqueue、accepted-plan index 與 open barrier，恢復 D.1 固定計畫 runtime；保留 3B.9D.0 contracts、D.1 tests／latch，且不改 legacy event 或 persistence。

## Open Questions

- 同一新聞跨多個 ordering key 的重播／修正語義與 production history retention 留待 D.2 產品與 continuation Phase；不阻擋本 fixture-only Phase。
- production capacity／overflow 需在 D.2 接線前形成新的 Phase／ADR，不得沿用本 fixture 的無界索引。

## Implementer Boundary

只修改上述 runtime、`StatefulNewsDeliveryRuntimeTest` 及必要進度文件。若需要更改 `NewsDeliveryPlan`／`NewsDeliveryContract`、新增公開或 production enqueue API、改變 tick delivery 語義或引入容量／淘汰產品行為，停止並交回 Architect／Planner。
