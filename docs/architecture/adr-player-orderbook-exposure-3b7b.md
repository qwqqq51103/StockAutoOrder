# ADR：Phase 3B.7B 玩家五檔掛單曝露

## 狀態

已採用，作為 Phase 3B.7B 的架構邊界。

## Context 與 Current State Evidence

- GDD 第五章將玩家掛單占五檔比例列為可參考的市場影響力量測之一；這是原始量測，不等同注意力或已實現價格影響。
- GDD 第九章將 NPC 注意力窗口與衰減列為待定數值；Gap G-06 仍記錄 NPC 對玩家觀察及 PLAYER belief 尚未實作。
- `FormalTradingQueryFacade.capture()` 已在 runtime session boundary 內讀取玩家、買賣委託簿及玩家 working orders。`OrderBook.getBuyOrders()`／`getSellOrders()` 各自取得 engine-lock 下的 detached order copies。
- `ActorObservation`／`ActorObservationAdapter` 只提供匿名市場聚合資料及觀察者本身資料，並沒有已批准的玩家身分辨識來源。
- Phase 3B.7A ADR 禁止將玩家私人成交回顧提升為 public transition 或 NPC 可見資料；啟用 NPC 注意力須另開架構決策。

## Constraints

- 此數據是玩家本人可查的即時掛單曝露，不能稱為 public attribution、NPC attention、market influence score 或價格影響。
- 玩家掛單只依目前場次的 `PersonalAI` object identity 判定；不得用顯示名稱、角色類型或字串推定。
- 買賣兩側分別由 OrderBook 的 engine lock 取得快照。runtime/model lifecycle boundary 保護場次生命週期，但本 ADR 不宣稱 OrderBook 提供跨側原子快照。
- 不讀取帳戶、成交 attribution sidecar、玩家研究冊或 NPC 私有狀態；不保存歷史或新增遊戲狀態。
- 不修改 OrderBook、撮合、帳務、價格、RNG、tick、Persistence V1、Swing UI 或 NPC 行為。

## Decision

1. 在正式交易 application query 中新增 generation-bound、唯讀的玩家五檔掛單曝露 projection。
2. 查詢於 `GameSessionRuntime.withCurrentSession(expectedGeneration, ...)` 內取得目前 model、tick、OrderBook 與 `PersonalAI`，不把 live model 引用帶出 callback。
3. 買盤依價格降序、賣盤依價格升序，各自按精確價格值合併並取前五個不同價位。只處理目前委託簿中的有效 working limit orders；成交、撤銷、五檔以外委託及尚未送出的計畫均不計入。
4. 每檔分別計算全市場與目前 `PersonalAI` 的 remaining volume；部分成交只計剩餘量。本人歸屬僅使用 `order.getTrader() == currentPersonalAI`。
5. volume 使用 `long` 並以 `Math.addExact` 累加。來源側別、價格、狀態、型別、持有人或剩餘量無法驗證，或累加溢位時，整次查詢 fail closed，不回傳部分結果。
6. DTO 只包含 generation、tick、價位與 scalar 數量／比例；清單以 immutable copy 回傳，不保留 Order、Trader、Account 或 MarketModel。
7. 空側回傳空價位清單，表示該側目前沒有可計量的五檔，不表示 0% 曝露。

## Alternatives 與 Trade-offs

- 由 3B.7A 私人成交或 `TransactionAttributionIndex` 計算玩家可見性：不採用，沒有已批准的 NPC/public 辨識語義。
- 將現有 `FormalTradingViewSnapshot.OrderLevel` 的 `int` 總量作為分母：不採用，既有投影使用 `int` 累加，不能在此用它宣稱沒有靜默溢位。
- 新增歷史窗口、注意力衰減或影響力分數：不採用，需新的數值與生命週期決策。
- 直接讀取 detached OrderBook copies 可以準確比較當前本人剩餘量，代價是買賣兩側在 API 層分別取得；本階段不提供跨側瞬時一致性保證。

## Migration 與 Compatibility

- 只新增 application/formal DTO、純 projection 與 runtime-backed query method；沿用既有 `GameSessionRuntime` lifecycle/generation boundary。
- 既有 preview-only facade 沒有 live OrderBook；本查詢只支援 runtime-backed facade，preview 呼叫明確拒絕，不以 UI mock 簿量代替正式資料。
- 不改既有 `FormalTradingViewSnapshot`、`FormalTradingWorkspaceView`、交易 command、交易模型或存檔格式。
- 新增查詢要求 expected generation；Load publish 後舊世代請求按既有 stale-generation contract 拒絕，新世代查詢讀取新 model 當下委託簿。

## Rollback

移除新增 query、DTO、projection、定向測試與本階段文件即可；沒有新增持久資料或需轉換的存檔。

## Reopen Trigger

若要向 NPC 提供此數據、由 NPC 辨識玩家委託、加入注意力／影響力計分、累積取消或成交歷史、增加跨側原子快照要求、保存此資料，或改變 OrderBook／帳務／撮合契約，必須另開 Architecture Decision。

## 後續 Phase 限制

本 ADR 不完成 Gap G-06。後續 NPC 觀察階段須先定義玩家痕跡的可辨識來源、不確定性、觀察者差異、注意力窗口與衰減；不得直接重用此玩家私有 projection 作為 NPC input。

## E3A.7 Career-safe query migration update (2026-11-11)

- The 3B.7B data semantics remain unchanged. Career model code now computes `PlayerOrderBookExposureFacts` from the model-owned current player and detached order copies; callers cannot supply an arbitrary `Trader`.
- `GameSessionRuntime.readPlayerOrderBookExposure(expectedGeneration)` checks the session generation and attaches it to the application snapshot. `FormalTradingQueryFacade.playerOrderBookExposure()` now uses this typed root query instead of reading `getUserInvestor()` or `getOrderBook()` through a general model callback.
- Model capture follows model lifecycle → model OrderBook boundary → individual OrderBook engine-lock reads. The original per-side snapshots remain separate; this does not promise cross-side atomicity.
- This migrates the player-exposure consumer only. Other Career raw getters and query consumers remain subject to E3A.7.
