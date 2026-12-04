# Phase 3B.9D.1：隔離的 Stateful News Delivery Runtime — Implementation Report

## 結果

Phase implementation 與獨立 Reviewer Gate 已完成（PASS，無未解 P0／P1）。此 Phase 只驗證隔離測試場次內由 `StockMarketModel` 擁有的 logical-tick News delivery runtime 與獨立新聞 persistence latch；不輸入或持有 `WorldEvent` 真值，沒有啟用產品事件、正式查詢或 NPC reaction，不代表 GDD Slice D 已完成。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| AC1 Logical tick 推進 | PASS | `StatefulNewsDeliveryRuntime.advanceTo` 只接受不倒退的 logical tick；factory 在回傳隔離 model 前投遞 tick 0 到期消息，相同 tick 重複推進不會再消費 pending plan。`StatefulNewsDeliveryRuntimeTest`、`StockMarketModelNewsLifecycleTest`。 |
| AC2 投遞與 recipient 隔離 | PASS | query 只回傳該 recipient 已送達的 `DeliveredNews`；不同收件者與到期前查詢有定向測試。 |
| AC3 穩定排序與 sequence | PASS | 依 `(deliverAtTick, sequence, recipient)` 穩定處理；測試涵蓋同 tick 順序及較晚 tick sequence 值較小仍正常送達。 |
| AC4 Immutable projection | PASS | `List.copyOf` 投影拒絕呼叫端修改，消息本身為 immutable record。 |
| AC5 單一 model owner | PASS | package-private factory 在 model 回傳前安裝 runtime 並處理 tick 0；後續只由 `runSimulationTick()` 推進。對照同 seed legacy model 的 RNG snapshot 與 legacy event state 相等。 |
| AC6 Latch 在先且不可解除 | PASS | fixture runtime 與 sticky latch 由建立 factory 在 model 對呼叫端可見前一同建立；沒有可延後安裝的 setter，也沒有 disable/reset API。 |
| AC7 Capture fail closed | PASS | public snapshot、validation-only 與 detached recapture capture path 均以新聞 gate 拒絕。 |
| AC8 Root persistence fail closed | PASS | save、read、load 在 repository I/O 前失敗，計數均為 0；直接 publish 失敗後 current model、generation 與 ACTIVE lifecycle 均不變。 |
| AC9 G-06 獨立 | PASS | Gate test 使用 G-06-off direct model，新聞 latch 仍阻擋 capture／root persistence。 |
| AC10 Legacy／restored 相容 | PASS | production、restored-origin、root-owned model 無法安裝測試 fixture；隔離／未隔離同 seed tick 的 RNG 與 legacy event state 相同。 |
| AC11 無產品行為擴張 | PASS | runtime 未接入 production factory、actor、OrderBook、公開 query、UI 或產品事件目錄；fixture seam 限 package-private direct model。 |

## 變更範圍

- 新增 package-private `model/StatefulNewsDeliveryRuntime.java`，以 tick 推進 pending News delivery，只輸出 recipient 限定的 immutable projection；`WorldEvent` 仍為 DTO，尚未加入此 runtime。
- `StockMarketModel` 新增隔離 fixture runtime owner、tick 推進與 sticky news persistence latch；capture／validation capture／root persistence permission 都檢查該 latch。
- `GameSessionRuntime.publish` 在發佈替換 session 前套用 current model 的 root persistence gate。
- 新增 `StatefulNewsDeliveryRuntimeTest` 與 `StockMarketModelNewsLifecycleTest`。
- 新增 3B.9D.1 Phase Spec；`docs/architecture/gaps.md` §2.42 已記錄 D.1 Reviewer PASS，G-09 仍待正式新聞玩法完成後再評估。

## 驗證

在 `StockMainAction/` 執行：

```text
mvn -q -DskipTests compile
mvn -q "-Dtest=StatefulNewsDeliveryRuntimeTest,StockMarketModelNewsLifecycleTest" test
```

結果：本次修正後 `mvn -q -DskipTests compile` 成功；`mvn -q "-Dtest=StatefulNewsDeliveryRuntimeTest,StockMarketModelNewsLifecycleTest" test` 共 `6/6` 通過。`git diff --check` exit code `0`；Git 對工作樹中多個檔案顯示 LF／CRLF 轉換警告，無 whitespace error。另對 6 個 D.1 新增 runtime／test／文件檔執行尾端空白檢查，未發現問題；Reviewer 未重跑 compile／測試。

## 尚未驗證與殘餘風險

- 尚未執行完整 Maven suite、soak、原生 UI 或市場長時間遊玩；按使用者指示，UI 驗收留待玩法完成。
- Runtime 目前只接受隔離測試 fixture，沒有產品事件原型、可信度／延遲初值、玩家或 NPC 正式查詢、角色解讀、market reaction 或 continuation。
- `NewsRecipientId` 不是身份授權；後續正式 query 必須由可信 actor/player identity 在 facade 綁定 recipient。
- 新聞 latch 場次仍禁止 save／read／load／publish；精確跨日與跨程序 continuation 尚未實作。

## Rollback

移除 D.1 runtime、fixture seam、news latch、root publish gate 與兩個新增測試即可；保留 3B.9D.0 DTO／contract 與 legacy `ScenarioEventEngine`／Effect 行為。不新增或降寫存檔 schema。
