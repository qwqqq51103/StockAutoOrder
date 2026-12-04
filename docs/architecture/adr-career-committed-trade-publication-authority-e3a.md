# ADR：Career 成交發布權限

## 狀態

已採納，適用於 E3A 成交來源邊界。此決策不開啟 Career persistence，也不宣告 E3A AC5 完成。

## Context

Career 的成交紀錄、角色成交反應、玩家成交通知與收盤參考價必須來自 OrderBook 已結算的真實成交。E3A 同時要求相關狀態修改受 checkpoint admission 保護。

目前 `StockMarketModel.addTransaction(Transaction, int)` 會更新日內最後成交價、attribution、角色狀態、bounded journal 與玩家成交通知。成交發布期間 receipt 與 model lifecycle lock 可證明目前修改受 gate 保護，但 receipt 未綁定特定成交。Career 測試曾以測試專用 TICK admission 寫入合成交易；這證明來源無法由 receipt 單獨判定，但尚無證據證明一般玩家可觸發該測試入口。生產呼叫點目前為 `OrderBook.recordTransactionActive()`。

## Current State Evidence

- `StockMarketModel.assertCareerOrderAdmissionAllowed()` 核對 model lifecycle lock、當前執行緒 receipt、phase 與 checkpoint gate；`careerMutationAllowed()` 允許 TICK 及玩家委託 receipt 執行 `RECORD_TRANSACTION`，receipt 不綁定成交物件。
- `StockMarketModel.addTransaction(Transaction, int)` 在 admission 後更新 `careerTradingDayLastTradePrice`、attribution、actor transaction state、`TransactionJournal` 與玩家成交通知；日終以該價格作為收盤參考。
- `OrderBook.recordTransactionActive()` 是目前唯一 production caller；Career 在 `engineLock` 釋放後同步執行 committed-trade publication，因此發布時不得要求 `engineLock` 仍持有。
- `StockMarketModelCareerPlayerTradeNotificationTest` 透過測試專用 TICK fixture 將非 OrderBook 成交寫進 `addTransaction`，並確認玩家通知；此測試不是一般玩家可達性的證據。

## Constraints

- 保持 E0 的實際成交發布順序、post-commit failure 凍結語義與日結規則。
- 保持 E3A 的 lifecycle lock、receipt、checkpoint admission 與固定鎖序；publication 不要求持有 `OrderBook.engineLock`。
- 保持 E3A.7 的玩家身份比對、BUY／SELL 通知順序、payload 與 generation 邊界。
- 保持 GENERAL、Legacy、Sandbox、RESTORING 的公開方法及 virtual dispatch 行為。
- 不改 V1/V2 wire，不開啟 Career capture、save、load、restore 或 publish。

## Decision

新增 model 私有建構、只綁定 exact model／exact OrderBook 的 Career committed-trade publication capability。它只存放在對應 OrderBook 的 private field，不提供 getter，也不接受外部 callback。

`OrderBook.recordTransactionActive()` 從私有、已結算成交路徑建立 `Transaction` 後，使用 capability 建立單筆 publication scope，綁定目前執行緒、model、book、該 `Transaction` 物件身分與 settlement tick；scope 內直接呼叫現有的 `StockMarketModel.addTransaction(transaction, tick)`，並於 `finally` 關閉 scope。每筆成交（含部分成交與 FOK 各 fill）獨立建立 scope。

Career `addTransaction(Transaction, int)` 必須在任何狀態變更前核對並一次性消耗正確 scope，並保留既有 receipt／checkpoint admission。無有效 scope、錯執行緒、錯 model/book、錯交易物件或錯 tick 一律拒絕。Career 的單參數 `addTransaction(Transaction)` 在委派前拒絕，因正式 committed-fill route 不需使用該 overload。scope 結束或例外後不得遺留可重用權限。

此方案沿用 E0 與 E3A.7 已採納的 `OrderBook.recordTransactionActive()` → `StockMarketModel.addTransaction()` 路徑，不重開該兩項決策。若實作改成 capability 直接呼叫其他 model handler 並繞過 `addTransaction`，則須重開相關決策。

## Alternatives

- 只檢查 receipt：可證明 checkpoint admission，不能證明特定成交已結算。
- 只檢查 tick、價格或參與者：合法值也可被合成，不能證明成交來源。
- 以 capability 直接呼叫私有 model handler：scope 較少，但改變 E0／E3A.7 已採納的呼叫路徑。
- 要求 publication 時仍持有 `engineLock`：與目前釋鎖後同步發布的呼叫順序衝突。

## Trade-offs

每筆成交多一次受限 scope 建立與核對，但不新增等待中的鎖或 I/O。權限依靠 private capability、exact-book 身分、交易物件身分與一次性 scope；此邊界不宣稱防禦反射或同 JVM 惡意程式碼修改。

## Migration

1. 保留既有 OrderBook constructor descriptors；Career bootstrap 以新的受限 constructor 路徑注入 capability。
2. 在 OrderBook 私有已結算成交發布點建立 scope，仍呼叫現有 `addTransaction`。
3. Career 兩個公開 overload 在缺少有效來源權限時拒絕；一般模式保留原行為及 virtual dispatch。
4. 將原本依賴合成 Career 交易的測試改為真實 OrderBook 成交，或將純身份投影斷言移至不寫入 Career 權威狀態的測試 seam。
5. 逐筆驗證 partial fill／FOK 的 publication 次數、順序與失敗凍結路徑。

## Compatibility

所有既有 OrderBook constructor descriptor 必須保留；Career 缺少、跨 model 或錯 book capability 時，須在配置 publication executor 前拒絕。GENERAL、Legacy、Sandbox、RESTORING 的既有公開 `addTransaction` 路徑與 virtual dispatch 保持不變。Career 直接呼叫 `addTransaction` 改為拒絕，只有 exact OrderBook 成交路徑可發布。

## Rollback

可回退此決策的 child Phase，恢復 receipt-only Career 行為；回退時必須將成交來源缺口重新列為 E3A pending，Career persistence 持續 fail closed。

## Reopen Trigger

成交發布改為非同步或跨執行緒、scope 需要跨呼叫存活、capability 可被其他 owner 取得、Career restore/publish 引入新成交來源，或玩家通知 payload／順序改變時，重開此決策。

## 後續 Phase 限制

這是新的跨 package authority 與 Career mutation contract，須先有 child Phase、Acceptance Criteria 與定向證據再實作。完成本切片只關閉成交來源子項，不代表 E3A AC5、E3A.7、完整 Career continuation 或整體可遊玩目標完成。
