# ADR：Career OrderBook owner 建場驗證 bootstrap permit

## 狀態

已形成工程決策，可由獨立 Phase 實作。此決策細化已採納的 [E3A.7 raw-information boundary ADR](adr-career-information-boundary-e3a7.md) owner-only 建構驗證原則；不新增產品規則，也不開啟 Career persistence、publish 或 Gate B。

## Context

Career 建場必須在 alias guard 生效前驗證所有 OrderBook fill owners，並由 `OrderBook` 持有最後的 Trader identity map。現有驗證透過 `StockMarketModel` 公開 getter 取得重要 actor registry、named actors 與 identity resolver。封閉這些 raw aliases 前，必須提供只在建構期可用的可信驗證入口。

## Current State Evidence

- `StockMarketModel` 建構進入 `bootstrapState.IN_PROGRESS`，建立 OrderBook、玩家與 NPC，再執行 `initializeImportantActors()`；成功後標記 `COMPLETE`，例外時標記 `FAILED` 並清理未完成的 OrderBook。
- `initializeImportantActors()` 建立 binder、resolver、named adapters 與角色 runtime，接著呼叫 `OrderBook.validateCareerFillOwners(inventory)`，最後綁定 named-adapter alias guards。
- `OrderBook` 的驗證目前讀取 `model.getImportantActorRegistry()`、`model.getNamedActors()` 與 `model.getActorIdentityResolver()`，建出以 Trader 物件 identity 為鍵的 owner map。
- `ImportantActorBinder` 與 `ActorIdentityResolver` 已檢查 descriptor 綁定、identity 唯一性與 resolver 對應；這些檢查不可移除。
- `StockMarketModel.withSessionLifecycle(Supplier)` 是另一個公開 closure 入口，且 runtime 與 detached restore 都使用；本 ADR 不處理該 API。

## Constraints

- 不改撮合、成交後角色更新、帳務、RNG、角色身份或建場順序。
- 保留所有 owner 的精確 runtime class、物件 identity、跨群組唯一性、descriptor identity、legacy ID/type、預期 owner kind 與 resolver delegate 覆核。
- Legacy／Sandbox 及 V1/V2 capture／restore 行為不變。
- 不將 registry、resolver、inventory、permit 或 named adapters 暴露給一般 Career 呼叫者。
- Career persistence、publish 與 Gate B 維持關閉。

## Decision

1. `StockMarketModel` 在 `initializeImportantActors()` 私下建立一次性 bootstrap permit。permit 的建立與簽發不可公開；它綁定實際 model、實際 OrderBook、建構執行緒及 `bootstrapState.IN_PROGRESS`。
2. Permit 僅供 OrderBook 固定用途的建場驗證方法消費，並攜帶由 model 自行取得的 owner inventory、registry、named adapters 與 resolver。呼叫端不能傳入替代 actor、resolver 或 callback。
3. OrderBook 以自己的 final model 參照及 `this` 驗證 permit，核對執行緒、bootstrap 狀態及未使用狀態後原子消費。成功、檢查失敗或建場例外均不可重用；model 在 `finally` 撤銷 permit。
4. OrderBook 先在區域變數完成所有驗證，再一次發布不可修改的 identity map。失敗時不發布部分 map。Permit 與臨時 inventory 不留在 runtime；成交派送所需的既有 identity map 仍由 OrderBook 持有。
5. 保持現有初始化順序：binder／resolver 與角色 runtime 初始化 → owner 驗證 → adapter alias guard。不可提前綁 guard，否則建構期 delegate 驗證會失敗。
6. 新入口使用不同方法名（例如 `bindCareerFillOwnersFromBootstrap`），避免與 `validateCareerFillOwners(CareerOrderBookOwnerInventory)` 新增物件型 overload，使既有 `validateCareerFillOwners(null)` 呼叫產生編譯歧義。保留原無參數驗證方法；既有 inventory 方法在 Legacy／Sandbox 維持 no-op，在 Career 無 permit 時拒絕。

## Alternatives

- **繼續使用公開 getter：**封閉 Career alias 後會中斷建場驗證。
- **只檢查初始化旗標：**不能證明首次綁定來自正確 model、OrderBook 與建構執行緒。
- **將驗證放進一般公開 callback：**會重新提供任意程式接觸 owner/resolver 的出口。
- **另外建立第二份 actor map：**可能與實際 Trader identity 或 resolver 不一致。

## Trade-offs

一次性 permit 增加少量跨 package 契約與建場程式碼，換得明確 owner 來源、不可重綁及失敗時不發布部分結果。此契約保護一般應用程式呼叫邊界，不宣稱抵抗 JVM reflection 或程序內任意程式碼。

## Migration

1. 在 model 建構期建立 permit 與可信輸入，改由新的 OrderBook 方法消費。
2. 保留全部既有驗證及 alias guard 順序，移除 OrderBook 對三個公開 model getter 的建場依賴。
3. 以獨立 Phase 記錄實作結果及未驗證項；建場驗證完成不代表 E3A.7 Gate A 完成。
4. 後續仍須處理 `getNamedActor()` 等其他 model alias，並核對 Legacy capture／restore 呼叫者。

## Compatibility

Legacy／Sandbox 保持原方法與 owner 綁定語義；V1/V2 wire、撮合結果與角色資料不變。Career 未持 bootstrap permit 的舊 inventory 入口拒絕初始化，已建立的 owner map 不可重綁。

## Rollback

若驗證失敗，停止 Career 建場並沿用既有失敗清理；保留 Legacy／Sandbox。不得重新公開 Career actor getter、允許未授權 inventory 或放寬 owner 類型檢查。

## Reopen Trigger

新增 owner 類別或綁定型別、允許建場後重綁、跨執行緒建構、改變 model／OrderBook 所有權、Career restore 需重建 owner map，或 permit／驗證資料需要離開建場範圍時，重新審查此決策。

## 後續 Phase 限制

- `StockMarketModel.withSessionLifecycle(Supplier)` 是獨立的 Gate A escape route；其授權與鎖序須另立 Phase，不可在本決策下直接加 guard。
- 本 ADR 不處理 `currentModel()`、公開 session callback、Gate B 或 Career 啟動。
- 本決策依目前 source 靜態分析；實作後仍須相稱驗收，未驗證行為不可標 PASS。
