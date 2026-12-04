# ADR：Phase 3B.8A 老王匿名公開五檔觀察

## 狀態

已採用，作為 Phase 3B.8A 的實作邊界。

## Context 與 Current State Evidence

- GDD 第九章 Slice C 要求 NPC 只看到聚合玩家痕跡；注意力窗口、衰減與玩家可觀察表現仍是待定問題，見 [`09-next-phase-gameplay-plan.md`](../gdd/09-next-phase-gameplay-plan.md) 的 Slice C 與第 14 節。
- GDD 第五章將玩家大型掛單、主動成交、撤單等列為可能提高市場注意度的來源，但沒有提供可直接採用的計算窗口或衰減參數。
- Phase 3B.6 將公共活動歸因固定為 `UNKNOWN`；升級歸因需要新的公開證據契約及 Architecture Decision，見 [`gaps.md`](gaps.md) §2.28。
- Phase 3B.7A 的玩家成交回顧及 3B.7B 的五檔玩家曝露均為玩家私有資料。3B.7A ADR 禁止把私人 fill 提升為 public transition；3B.7B ADR 明定不得將玩家曝露直接作為 NPC input。
- `StockMarketModel.executeRetailInvestorDecisions()` 只在老王 Belief runtime 啟用時呼叫 `ActorObservationAdapter.fromRetailSnapshot()`；該 adapter 目前把 `MarketSnapshot` 的最佳買／賣價及成交量轉成既有公開委託簿觀察。該成交量來自 `createBotMarketFrame()` 的前五筆委託總量，並非逐個價位聚合。
- `OrderBook.getBuyOrders()`／`getSellOrders()` 回傳各自 engine-lock 內建立的 detached order copies；兩側呼叫分開，不提供跨側原子快照。
- `GameSessionRuntime.runSimulationTick()` 在完整 model tick 後才產生 public intelligence，而 NPC pre-decision observation 發生在 model tick 內。成功 Load 會重建空的 public journal；將 journal 歷史直接接到會被保存的 Belief 會引入續跑狀態差異。

## Constraints

- 本 Phase 只提供真實委託簿的匿名聚合深度；玩家掛單只會作為全市場深度的一部分，不得輸出玩家身分、owner、order ID、玩家曝露比例、研究或私人成交欄位。
- 不重用 `PlayerOrderBookExposureSnapshot`，也不讀 `TransactionAttributionIndex` 或 3B.7A 成交回顧。
- 不將新增觀察送入 Belief extractor、Goal evaluator、OrderIntent 或下單決策；不改變預設 `BELIEF_OFF`。
- 不改 public L1/L2 journal、`UNKNOWN` attribution、OrderBook 撮合、帳務、價格、RNG、tick 順序、Persistence V1、Career UI 或 Swing。
- 買賣側分別取 OrderBook snapshot；不得宣稱跨側原子一致。
- 不引入注意力分數、玩家辨識、角色門檻、歷史窗口或衰減參數；這些仍須由後續設計決定。

## Decision

1. 新增 immutable `PublicMarketDepthObservation`，只含 observation tick、買／賣側 availability 與最多五個不同價位的 `(side, price, remainingVolume)` scalar levels。DTO 不得保留 `Order`、`Trader`、`Account` 或 `StockMarketModel` 參考。
2. 新增純投影器，從目前 OrderBook 的 detached buy/sell copies 分別建立價位深度。只接受有效 working limit orders；按精確價格合併剩餘量，買盤價格降序、賣盤價格升序，各保留五個不同價位。數量用 `long` 與 `Math.addExact` 累加。
3. 對空簿回傳 `AVAILABLE` 且 levels 為空；對無效來源或溢位回傳該側 `UNAVAILABLE` 且不輸出部分 levels。兩種狀態不得混淆。
4. 將新 DTO 作為可選、短暫的公開深度欄位附加到 `ActorObservation`，舊 constructor 預設為 unavailable；`withOwnExecutions()` 必須保留該欄位。只在老王既有 pre-decision observation 路徑帶入資料，其他 actor 路徑維持原樣。
5. 本 Phase 的 observable 是整本市場委託簿的聚合結果，不標註某檔委託屬於玩家或 NPC。新欄位只擴充 actor-local observation input；現有 `LaoWangBeliefExtractor` 不消費此欄位，因此不新增 Belief evidence 或改變行動。
6. 新欄位不保存、不送入 public journal，成功 Load 後由新 model 當下 OrderBook 重新取樣。單側 OrderBook snapshot 各自鎖定，不新增全簿跨側鎖或撮合契約。

## Alternatives 與 Trade-offs

- **直接將 3B.7A／3B.7B 私有 DTO 交給 NPC：不採用。** 會直接揭露玩家擁有的成交或委託資訊，跳過 GDD 要求的聚合與不確定性。
- **將上一 tick public L2 journal 送入持久 Belief：不採用。** journal 在 model tick 後才產生且成功 Load 後重建為空；若影響 Belief／決策，可能造成保存續跑分歧。
- **立即新增 PLAYER belief 或 NPC Attention：不採用於本 Phase。** 玩家辨識來源、觀察者差異、計算窗口與衰減尚未定義。
- 此決策讓既有 NPC observation path 得到完整、匿名、可重建的價位深度，代價是本 Phase 不會讓 NPC 識別玩家或改變行為。

## Migration 與 Compatibility

- 只新增 model observation DTO／projector、擴充 `ActorObservation` 可選欄位、在老王既有呼叫點提供 projection，以及定向測試與本 Phase 文件。
- 保留舊 `ActorObservation` constructor 與既有 `publicOrderBook`／`derivedMarket` 語義；舊呼叫點使用 unavailable 深度，不改變既有 extractor 輸出。
- 不修改任何 save snapshot、codec、fingerprint、Persistence V1 欄位或 session generation contract；直接呼叫 `StockMarketModel.runSimulationTick()` 的既有路徑仍可運作。

## Rollback

移除新增 DTO／projector、`ActorObservation` 欄位與保留邏輯、老王呼叫點、對應定向測試及本 Phase 文件即可；沒有持久資料需遷移或修復。

## Reopen Trigger

- 要讓新深度觀察產生 Belief evidence、Goal 變更或交易行為。
- 要辨識 PLAYER、使用私人成交或玩家曝露比例、調整 public attribution，或讓 NPC 比其他市場參與者取得更多公開資訊。
- 要新增 Attention／Influence 計分、角色專屬門檻、歷史窗口、衰減、跨日保存或 Career UI 入口。
- 要改變 OrderBook lock/snapshot consistency、撮合／帳務、Persistence V1 或 session lifecycle。

## 後續 Phase 限制

Phase 3B.8A 不完成 G-06；NPC 只取得匿名公開五檔，不能由此聲稱已辨識玩家、形成 PLAYER belief 或開始注意玩家。後續 Attention Phase 必須先決定可辨識的公開證據來源、身分不確定性、不同觀察者能力、計算窗口／衰減，以及 Belief save/load continuation contract；未決前保持 Pending。
