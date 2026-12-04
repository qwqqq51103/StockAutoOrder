# Phase 3B.7B — 玩家五檔掛單曝露查詢

## Phase 狀態

- Phase ID：`3B.7B`
- 狀態：後端實作與定向驗證完成；獨立 Reviewer 通過。
- Architecture Decision：[ADR：玩家五檔掛單曝露](../architecture/adr-player-orderbook-exposure-3b7b.md)
- 前置階段：Phase 3B.7A 玩家本人成交回顧已完成。

## Goal

玩家可以查詢目前自己的 working orders 占買／賣各前五個價格檔剩餘量的比例。結果只供玩家本人，不改交易，也不推定市場或 NPC 已辨識玩家。

## Dependencies

- GDD 第五章第 7 節列出玩家掛單占五檔比例作為可參考的市場影響力量測；本 Phase 只交付曝露原始資料，不產生影響力分數。
- GDD 第九章第 12 節將注意力窗口與衰減列為待定；本 Phase 不依賴這些數值，不啟動 NPC Attention 或 PLAYER Belief。
- `FormalTradingQueryFacade`、`GameSessionRuntime.withCurrentSession(expectedGeneration, ...)` 及 `OrderBook.getBuyOrders()`／`getSellOrders()`。

## In Scope

1. 在 `application/formal` 新增 detached immutable 曝露 DTO 與純 projection。
2. 在 `FormalTradingQueryFacade` 新增 expected-generation-bound 查詢入口，於 `GameSessionRuntime.withCurrentSession(expectedGeneration, ...)` 內讀取目前 model。
3. 買盤價格降序、賣盤價格升序；兩側分別按精確價格值合併，最多各回傳五個不同價位。
4. 每檔計算所有有效 working limit orders 的 remaining volume，以及 `order.getTrader() == current PersonalAI` 的玩家 remaining volume；部分成交只計剩餘量。
5. 使用 `long`／`Math.addExact` 累加。任一來源的側別、有效狀態、型別、價格、remaining volume 或 owner 無法驗證時，整次查詢拒絕，不回傳部分結果。
6. DTO 含 generation、tick、買賣檔位、價格、全市場剩餘量、玩家剩餘量與玩家量占比；不含任何 live model、order、trader、account 引用。

## Out of Scope

- NPC Attention、PLAYER Belief、NPC cognition、策略或任何交易行為改變。
- 將私人曝露資料提供給 public L1/L2、玩家研究冊或 NPC。
- Market Influence Score、attention 窗口／衰減、歷史快照、撤單／成交軌跡或跨場次保存。
- Swing component、layout、timer、UI 驗收或原生視窗驗收。
- 修改 `FormalTradingViewSnapshot`、OrderBook、撮合、帳務、價格、RNG、tick、Persistence V1 或存檔 schema。
- preview-only facade 沒有 live OrderBook；本查詢僅支援 runtime-backed facade，preview 呼叫會明確拒絕。
- 宣稱買賣兩側讀取是跨側原子快照。

## Affected Modules／Files／Contracts

- 新增 `application/formal/PlayerOrderBookExposureSnapshot.java`。
- 新增 `application/formal/PlayerOrderBookExposureProjector.java`。
- 修改 `application/formal/FormalTradingQueryFacade.java`，增加 generation-bound read query。
- 新增 `application/formal/PlayerOrderBookExposureProjectorTest.java` 與 `PlayerOrderBookExposureQueryTest.java`，分別覆蓋純投影及 facade generation／無副作用。
- 讀取來源為 `OrderBook` 各側回傳的 detached order copies；持有人 reference 只在 runtime callback 內比較，不得逃逸到 DTO。

## Acceptance Criteria

1. 查詢明確要求 expected generation；舊 generation 被既有 stale-session contract 拒絕。
2. 每側最多五個不同價格檔；買盤降序、賣盤升序，同價委託合併。
3. 分子與分母皆使用目前 working order 的 remaining volume；partial fill 只計剩餘量。
4. 玩家量只計目前 `PersonalAI` object identity 相符的訂單；其他 Trader 即使同名或同類型也不計入。
5. 五檔以外不回傳；空側回傳空清單，不偽裝成 0% 曝露。
6. 無效 order fields、側別錯誤、無法判斷持有人或加總溢位時，整次查詢 fail closed，無部分結果。
7. DTO 及清單不可變且不持有 live reference。
8. 查詢前後 tick、訂單簿、玩家帳戶與成交數不變。
9. 買賣兩側分別取得 order-book snapshot；文件不得宣稱跨側原子一致性，也不得把曝露稱為 public attribution、NPC attention 或市場影響力分數。
10. 本 Phase 不修改任何 Swing UI 或 Persistence V1。

## Test Strategy／Expected Evidence

只執行直接受影響的定向測試，不執行全專案 suite、長跑、UI 或原生驗收。

- Projection：同價合併、排序、前五價位截取、玩家／其他 Trader 身分區分、partial remaining 與空側。
- Query：expected-generation 成功／過期拒絕、DTO detached、查詢無市場／帳務副作用。
- 只記錄本 Phase 新增與直接受影響的測試結果；不宣稱全專案 regression pass。

## Risks

- 買賣兩側各自取得 OrderBook engine-lock snapshot；若有繞過 model lifecycle 的直接 OrderBook 呼叫，兩側不保證完全同一瞬間。
- 此階段只有後端 query，正式畫面尚不可操作；UI 仍依使用者要求留到最後。
- 玩家量占目前可見深度比例只表示當下 resting-order exposure，不代表訂單會成交、造成價格衝擊或被 NPC 辨識。

## Rollback

移除新增 DTO、projection、查詢入口、定向測試及本 Phase 文件；不需存檔轉換或資料清理。

## Open Questions

- 空側在未來 UI 的呈現留給 UI Phase。
- 若未來要把玩家痕跡交給 NPC，需另開 ADR 決定辨識來源、不確定性、觀察者差異、時間窗口／衰減及 persistence。

## Implementer Boundary

只新增即時、玩家私有的曝露查詢與 detached projection。不得修改正式交易 snapshot、Swing、OrderBook、交易或帳務流程；資料無效或無法確認本人 owner 時，拒絕整次查詢，不得以顯示名稱或 trader 類型 fallback。
