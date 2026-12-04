# Phase 3B.10E3A.8：Career 成交來源 admission

## 狀態

`DONE_WITH_RESIDUAL_RISK`。實作已完成並經獨立 Reviewer／re-review；首輪發現的非 Career virtual dispatch P1 已修正，AC3 partial/FOK tick 逐筆斷言已補齊。仍有來源檢查與專項 runtime/binary 驗證邊界，詳見下文。

## Goal

Career 只有在 OrderBook 完成實際結算後，才能更新成交歷史、角色成交狀態、玩家成交通知與收盤參考價。

## In Scope

- 建立 model 私有建構、綁定 exact model／exact OrderBook 的 Career committed-trade publication capability；只注入對應 OrderBook，不提供 getter，不接受 callback。
- `OrderBook.recordTransactionActive()` 為每筆 committed fill 建立一次性 scope，綁定目前執行緒、model、book、`Transaction` 物件身分及 settlement tick；scope 內仍直接呼叫現有 `StockMarketModel.addTransaction(transaction, tick)`，並於 `finally` 關閉。
- Career 的單參數與雙參數 `addTransaction` 公開入口，在任何成交量、收盤參考價、attribution、journal、角色狀態或玩家通知變更前，拒絕沒有有效 scope 的呼叫。
- 保留所有既有 `OrderBook` constructor descriptors；Career 缺少、跨 model 或錯 book capability 時，在配置 publication executor 前拒絕。
- 將測試中寫入合成 Career 成交的案例改成驗證拒絕，或將純身份投影改到不寫入 Career 權威狀態的測試 seam。
- 更新 E3A owner inventory、E3A gate 文件與 `docs/architecture/gaps.md`，只記錄本切片的來源 gate 與未完成項目。

## Out of Scope

- E3A AC5 完整 owner／mutation inventory closure。
- E3B exact DTO、完整歷史、Career 存檔、讀檔、restore 或 publish。
- V1/V2 wire 或一般模式的成交、帳務、virtual dispatch 語義。
- 成交與帳務的原有執行順序、OrderBook matching 規則、玩家通知 payload、原生 UI。

## Architecture Decision Reference

- [Career 成交發布權限 ADR](../architecture/adr-career-committed-trade-publication-authority-e3a.md)
- [Career E3A persistence／capture ADR](../architecture/adr-career-persistence-e3a.md)
- [Career day lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)
- [GDD §05：玩家交易、資產與影響力](../gdd/05-player-trading-assets-and-influence.md)

## Dependencies

- E0 OrderBook committed-fill publication 與 post-commit failure freeze。
- E3A lifecycle lock、receipt／checkpoint mutation admission 與 OrderBook capability bootstrap。
- E3A.7 player identity、generation-bound fill notification、BUY／SELL 順序與 payload。
- Career persistence 保持 fail closed；此 Phase 不產生可存檔 continuation frame。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：capability、publication scope、兩個 `addTransaction` overload 的 Career preflight。
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`：受限 constructor 路徑、capability binding、`recordTransactionActive()` 每筆 fill scope。
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerPlayerTradeNotificationTest.java`：移除權威 Career journal 的合成交易寫入，保留真實成交通知與身份測試。
- 視測試需要新增同 package focused test；不得新增 production 測試開關或任意 callback。
- `docs/architecture/career-continuation-owner-inventory.md`、`docs/implementation/PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md`、`docs/architecture/gaps.md`：記錄此 bounded closure 及尚餘 gates。

## Acceptance Criteria

1. Career 兩個公開 `addTransaction` overload 在任何權威狀態變更前，拒絕未持有有效 committed-fill scope 的呼叫；在有效 TICK receipt 下也不能寫入合成交易。
2. Scope 精確綁定執行緒、model、OrderBook、交易物件身分與 settlement tick，且一次性；錯 thread/model/book/transaction/tick、巢狀 scope、已消耗 scope 重用均拒絕且不改變交易或 Career 狀態。
3. 每筆真實撮合 fill 各發布一次；部分成交與 FOK 多 fill 保持原成交數量、順序、tick、玩家側通知與收盤參考價。
4. committed publication 失敗仍沿用既有 Career freeze／no-blind-retry 路徑，沒有新增 engine-lock 持有或帳務結算重排。
5. GENERAL、Legacy、Sandbox 與現有非 Career RESTORING 的公開 `addTransaction` 行為及 virtual dispatch 相容；所有既有 OrderBook constructor descriptors 保留。
6. 既有合成 Career 成交測試不再污染權威 journal、收盤參考價、actor state 或玩家通知；一般模式的對應測試不改變。
7. Career persistence 仍在 repository／filesystem 之前 fail closed；本 Phase 不宣稱 E3A AC5 或 E3A.7 完成。

## Test Strategy

- 只跑受影響的定向 JUnit 類別：`StockMarketModelCareerPlayerTradeNotificationTest`、相關 `StockMarketModelCareerMutationAdmissionTest`、`StockMarketModelCareerCloseTest` 與必要的新 focused class。
- 以現有真實 OrderBook 路徑覆蓋一般成交、部分成交及可用的 FOK 多 fill 情境；若既有 API／固定 Career actor roster 使其中一類不可安全構造，記錄原因與對應既有測試，不增 production seam。
- 覆蓋有效 TICK receipt 下雙 overload 的合成來源拒絕與狀態不變；scope mismatch／消耗／巢狀及例外關閉依可達範圍做小型聚焦測試。
- 執行 `mvn -q -DskipTests compile`，不執行完整 Maven suite 或 UI；比較 Legacy／Sandbox 相容測試。

## Expected Evidence

- 來源定位證明 capability 私有建構、只交給 exact OrderBook、無 getter／callback；publication scope 在 unlock 後仍有效但不跨執行緒。
- 測試證明有效 TICK admission 不能把合成交易寫入 Career owner，且 journal、收盤價格／成交狀態與 player fill queue 不變。
- 真實撮合測試證明 partial/FOK fill 數量與順序、玩家通知及 fail-closed publication error 未變。
- Maven compile 與定向測試結果；diff 無 UI、wire、Career 存讀或不相關 owner 改動。

## Risks

- Scope 綁定或關閉順序錯誤可能拒絕真實成交，或在例外後殘留發布權限。
- 若要求持有 `engineLock` 才允許 scope，會與既有解鎖後同步 publication 衝突。
- 替換合成 fixture 時可能移除純身份投影測試目的；必須保留其有效斷言但不得再寫入 Career 權威狀態。
- 未知的外部 binary caller 可能依賴 Career 直接 `addTransaction`；此入口改為拒絕是明確的 Career-only contract 收緊，Legacy 行為須保留。

## Rollback

回退本 Phase 的 capability、scope 與測試變更，恢復 receipt-only Career 行為；同時重新標示成交來源為 E3A pending，Career persistence 維持關閉。

## Open Questions

- 無產品規則待確認。若實作發現現有 RESTORING route 是 Career policy 而非 Legacy／一般 route，須停下並回到 Architect／Planner；不得自行放寬或收緊 restore compatibility。
- 若部分/FOK 特定路徑不存在可用且不新增 production seam 的 deterministic fixture，需以實際呼叫鏈與現有測試證據說明缺口，不得以合成 Career 成交替代。

## Implementer Boundary

- 只修改上述 source、focused tests 與指定文件。
- 不得繞過 `addTransaction`、改變一般模式 virtual dispatch、撮合／帳務順序、listener payload、存檔 wire 或 UI。
- 不得宣告 E3A AC5、E3A.7、Career persistence 或整體可遊玩目標完成。
- 本切片涉及交易與玩家資產；若委派實作或獨立審查，Agent 必須明確使用 `gpt-6.1-terra/max`。

## Implementation Evidence (2026-11-14)

- AC1／AC6：`StockMarketModelCareerPlayerTradeNotificationTest` 以有效 TICK receipt 驗證兩個公開 overload 都拒絕合成交易；成交量、bounded journal、日內最後成交價與 `careerTradingDayHadTrade` 保持不變。
- AC2：同一 focused class 驗證錯 book、錯 Transaction identity、錯 tick、巢狀 scope、錯執行緒、scope 消耗後重用及 close 後呼叫均拒絕，且沒有 journal／成交狀態變更。
- AC3：真實 OrderBook partial fill 與一個 FOK 多 fill 產生三筆按序玩家 fill；既有完整 buyer/seller 與 NPC fill case 仍通過。
- AC4：`StockMarketModelCareerLifecycleTest` 11/11 通過，既有 post-commit failure freeze 與不重送證據保留。
- AC5：`StockMarketModelCareerListenerBoundaryTest` 2/2 通過 Legacy/Sandbox raw、typed、info callback 順序與 `addTransaction` dispatch；既有 OrderBook constructors 由 source 保留。非 Career `RESTORING` 與 binary-linkage 未另作 runtime／binary 專項測試，列為 residual。
- AC7：本 Phase 未改 persistence service、repository、wire 或 latch；E3A parent 既有 repository-preflight 證據仍適用，Career persistence 維持 fail closed。
- 驗證：`mvn -q -DskipTests compile` exit 0；`mvn -q '-Dtest=StockMarketModelCareerPlayerTradeNotificationTest,StockMarketModelCareerMutationAdmissionTest,StockMarketModelCareerCloseTest,StockMarketModelCareerLifecycleTest,StockMarketModelCareerListenerBoundaryTest' test`，39 tests、0 failures/errors/skips。

## Residual Risk

- Scope mismatch 測試透過 reflection 對 private consume boundary 做測試，沒有新增 production test switch。E3A 其他 active owners、Career exact history DTO/revision、Career persistence／restore 與完整遊玩循環仍不屬本 Phase。
- Legacy／Sandbox callback 與非 Career 單參數 `addTransaction(Transaction)` virtual dispatch 已由定向測試覆蓋；非 Career RESTORING compatibility 與 OrderBook constructor binary descriptor linkage 由 source inspection 支持，未另跑專項 runtime／binary 驗證。

## Independent Review and Rework Evidence (2026-11-14)

- 首輪 Reviewer 發現 **P1**：非 Career OrderBook 成交發布改用雙參數 overload，會略過只覆寫 `addTransaction(Transaction)` 的子類 hook。已恢復非 Career 單參數呼叫；Career 仍使用帶 tick 的 scope 路徑。
- 新增真實 tick 與 OrderBook fill 回歸測試：只覆寫單參數方法的 `StockMarketModel` 子類，逐筆驗證每筆 journal fill 都 dispatch 到 override。`mvn -q '-Dtest=StockMarketModelCareerListenerBoundaryTest' test` 通過 **3/3**。
- AC3 的 partial/FOK 測試現在逐筆驗證三筆成交的 `simulationTick` 均為 0。`mvn -q '-Dtest=StockMarketModelCareerPlayerTradeNotificationTest' test` 通過 **10/10**。
- 獨立 re-review 確認 P1 已關閉、AC3 tick 與 AC5 virtual dispatch 證據完整，無未解 P0／P1；Phase 可標為 `DONE_WITH_RESIDUAL_RISK`。Reviewer 未重跑測試。
