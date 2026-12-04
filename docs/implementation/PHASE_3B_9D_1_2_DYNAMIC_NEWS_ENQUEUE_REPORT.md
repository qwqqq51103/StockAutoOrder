# Phase 3B.9D.1.2：隔離 News runtime 動態排程與 tick barrier — Implementation Report

## 結果

實作、定向驗證與獨立 Reviewer Gate 均完成：**PASS，無未解 P0／P1**。Reviewer 未提出 P0–P3 finding，未重跑測試。此切片只擴充 package-private 隔離 `StatefulNewsDeliveryRuntime`；未接入正式 `StockMarketModel` lifecycle、WorldEvent、角色反應、玩家查詢或 persistence，不代表 GDD Slice D 完成。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| AC1 保留 D.1 固定計畫行為 | PASS | 原 constructor 仍使用 `NewsDeliveryContract` 驗證排序鍵；固定計畫投遞、tick 跳步、recipient 隔離及 immutable projection 由 `StatefulNewsDeliveryRuntimeTest` 與 `StockMarketModelNewsLifecycleTest` 覆蓋。 |
| AC2 完整 plan exact retry 冪等 | PASS | Accepted-plan index 保存完整 `NewsDeliveryPlan`；相同 plan 在 enqueue 後、barrier 關閉後及 delivery 後皆不重複入列或投遞。 |
| AC3 同 ordering key 的內容衝突 fail closed | PASS | 測試覆蓋 source／claim 不同及只有 `authoredTick` 不同的衝突；拒絕後 query 與 tick 狀態不變。 |
| AC4 新鍵時間驗證且失敗不留狀態 | PASS | 覆蓋負 scheduler tick、已關閉 scheduler tick、`deliverAtTick < schedulerTick`；拒絕後以另一個合法 scheduler tick 成功入列並送達，證明失敗操作未留下 barrier。 |
| AC5 單一 open scheduler tick barrier | PASS | 同 tick 多筆可加入；不同 tick 入列、跨過 open tick 推進均拒絕；只推進至 open tick 可關閉，之後較晚 tick 可正常入列。 |
| AC6 相同 newsId 的不同 ordering key 保留 | PASS | 相同 recipient／newsId、不同 delivery tick 與 sequence 仍投遞為兩筆 transport record，沒有增加遊戲解讀。 |
| AC7 限定 fixture scope | PASS | 變更僅及隔離 runtime、定向測試與架構／進度文件；未增加 production enqueue path、產品預設或 persistence/schema 欄位。 |

## 變更範圍

- `StatefulNewsDeliveryRuntime` 新增同步 `enqueue(plan, schedulerTick)`，以 `(recipient, deliverAtTick, sequence)` 做完整 plan 冪等索引，並以單一 open-tick barrier 阻止已關閉 tick 回填。
- Pending plan 改用依 `(deliverAtTick, sequence, recipient.value)` 排序的 priority queue；原固定計畫 constructor 與既有投遞 DTO 保持不變。
- `StatefulNewsDeliveryRuntimeTest` 新增動態排程、衝突、tick barrier 與跨 key 同 newsId 覆蓋。
- ADR 增加隔離 enqueue／barrier 決策；刪除一次重複附錄。D.2 產品值、正式 runtime 與容量／保留政策仍分開待決。

## 驗證

在 `StockMainAction/` 執行：

```text
mvn -q -DskipTests compile
mvn -q "-Dtest=StatefulNewsDeliveryRuntimeTest,StockMarketModelNewsLifecycleTest" test
```

結果：compile 成功；兩個定向測試類別共 `10/10` 通過，`0` failures、`0` errors、`0` skipped。完整 Maven suite、soak 與原生 UI 驗收未執行；UI 依使用者指示留到玩法完成後。

Reviewer 獨立核對 Phase AC、ADR、狀態不變性、production 呼叫路徑、scope 與報告證據，結果 **PASS；無 P0–P3 finding**。Reviewer 未自行重跑 compile／tests；新檔的 `git diff --check` 限制以 scoped trailing-whitespace 檢查補足。

## 尚未驗證與殘餘風險

- 此 runtime 仍是無界 fixture；接正式場次前須另定 capacity、history retention、overflow 與 accepted identity 回收規則。
- 此 seam 不保證閒置期間逐 tick 執行 NPC 決策；production owner 必須提供可信 scheduler tick 並完成整個 tick 的決策 barrier。
- D.2 的事件目錄、來源先驗、延遲、範圍、角色解讀與 gameplay reaction 仍待產品採納與獨立 Phase Ready review。

## Rollback

移除動態 enqueue、accepted-plan index、open tick barrier 及其測試，恢復 D.1 固定 plans runtime；保留 3B.9D.0 contracts、D.1 latch 與原固定計畫行為。
