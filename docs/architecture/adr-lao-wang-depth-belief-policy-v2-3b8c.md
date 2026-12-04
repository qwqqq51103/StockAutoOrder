# ADR：Phase 3B.8C 老王匿名五檔 Belief Policy V2

## 狀態

採用供 Phase 3B.8C 實作。V2 是明確 opt-in 的 actor 認知政策；啟用過 V2 的場次不可保存或續跑。本決策不完成 PLAYER Belief 或 Attention。

## Context

Phase 3B.8A 已把匿名公開五檔觀察送入老王的 `ActorObservation`；3B.8B 只比較新舊失衡訊號，沒有改變 Belief 或行為。下一步要讓五檔觀察能經既有 Belief、Goal、OrderIntent、OrderBook 與帳務路徑影響老王行動。

老王 Cognitive V1 已凍結。五檔是不同於既有前五筆委託量的新樣本，因此不能直接沿用 V1 壓力 evidence mapping，也不能把五檔訊號同時追加到 V1 pressure proposition。現有 continuation state 也未保存 V2 所需的完整 Belief／Goal 決策狀態；在此 Phase 不宣稱 V2 可精確續跑。

## Current State Evidence

- `StockMarketModel` 在老王決策前建立匿名公開深度 observation；既有 `GOAL_AWARE` 預設仍為 `BELIEF_OFF`。
- `LaoWangBeliefExtractor` 的 V1 買賣壓 evidence 使用舊 `derivedMarket.orderBookImbalance()`，並以 `±0.18` 分類。
- `LaoWangBeliefGoalInterpreter` 查詢 V1 pressure propositions，將買／賣壓作為 Goal corroborating evidence。
- `LaoWangBeliefRuntime` 在一次 observation tick 僅呼叫一次 `ActorBeliefEngine.updateAtMostOnce`。
- `GameSessionSnapshotService.captureAtQuiescentBoundary()` 是公開 snapshot 入口；`StockMarketModel.captureSnapshot()` 是另一入口。只封住其中一個不能阻止呼叫者繞過。
- Persistence V1 的正式 capture 需由 model lifecycle facade 取得 `simulationLifecycleLock → orderBookLock`；在原契約中，直接呼叫 snapshot service 的 caller 必須自行提供 quiescence。V2 sticky no-save 必須與 mode request 共用線性化邊界，否則直接 service capture 與 V2 request 可能交錯。
- `GameSessionSnapshot` 目前使用 `CORE_FOUNDATION_V1`。Belief `UNKNOWN` 的非零內部分數、Goal evidence window 的先後順序、cooldown 與部分 `ShadowGoal` 狀態沒有完整保存在 continuation DTO 中。

## Constraints

- 老王只能使用 immutable `PublicMarketDepthObservation` 的匿名、聚合 scalar；不讀玩家帳戶、私有成交回顧、玩家掛單曝露、owner/order ID、`TransactionAttributionIndex` 或其他角色私有資料。
- 買賣側快照分開取得，不宣稱跨側原子一致。
- 掛單量不等於成交需求、玩家意圖、角色真實目標或未來價格方向。
- 不改 V1 extractor、V1 proposition 語義、V1 Belief/Goal/lifecycle 行為、其他 actor、OrderBook、AccountLedger、玩家研究或 UI。
- 交易、撮合、結算與價格形成仍由既有正式路徑負責。

## Decision

1. **版本與啟用。**新增明確 actor-local `GOAL_AWARE_DEPTH_V2` 選項，其語義為匿名深度 pressure policy V2 加上既有 Lao Wang `GOAL_AWARE` 執行路徑。V1 `GOAL_AWARE`、`BELIEF_OFF` 與一般新局預設保持不變。V2 只可在新 session 開始、第一個 simulation tick 前由有 session tick guard 的入口選擇；session model 與其擁有的 Lao Wang runtime 都拒絕晚到的 V2 request。V2 啟用後不可於同一 session 切換回 V1 policy，rollback 只能回到 `BELIEF_OFF`；mode 轉換仍在既有 tick boundary 生效。
2. **深度訊號。**只有兩側均 `AVAILABLE`、兩側均非空且總量大於零時，累加兩側最多五個價位的剩餘量並計算：

   ```text
   q = (sumBid - sumAsk) / (sumBid + sumAsk)
   ```

   `q > 0` 產生 V2 bid-depth-dominant proposition；`q < 0` 產生 V2 ask-depth-dominant proposition；`q == 0` 不送 pressure evidence。每 tick 最多產生一筆 V2 pressure evidence，strength 為 `abs(q)`。此比例是匿名掛單結構的啟發式，不是機率、已校準強度或價格預測。
3. **空側與不可用。**任一側 `UNAVAILABLE`、任一側為空、雙側皆空或 `q == 0` 都不送 V2 pressure evidence；不回退至 V1 pressure evidence，也不解讀為中性、反證、買賣成交需求或確定意圖。已形成的 Belief 仍依既有生命周期自然衰減；對側舊 Belief 不因一次反向觀察自動清除。
4. **Evidence contract。**V2 使用獨立、穩定的 proposition `market.bid_depth_dominant.v2` 與 `market.ask_depth_dominant.v2`，以 `MARKET` subject、`ORDER_BOOK` evidence category、`PUBLIC_ORDER_BOOK` source 及 V2 專屬 provenance（`order_book.depth5.bid_dominant.v2`／`order_book.depth5.ask_dominant.v2`）表示。V2 模式下停用舊前五筆 V1 pressure extractor；其他 V1 trend／liquidity evidence mapping 不變。不得讓同一 tick 的舊／新壓力訊號雙重計權。
5. **Goal integration。**V2 Goal interpreter 把 V2 bid/ask proposition 對應到既有買／賣壓 corroborating role，沿用 frozen Goal support、conflict、risk、lifecycle 與 execution envelope。壓力 evidence 不直接產生 Goal、Tactical、Risk、OrderIntent、Order 或價格結果。
6. **禁止保存與 capture 序列化。**在 session 建立時選 V2 後，設置不可重置的 session-owned `depthV2EverEnabled`（或等價）旗標。從此直到該 session 結束，一律拒絕 snapshot/save，即使 mode 回到 `BELIEF_OFF`。`StockMarketModel.captureSnapshot()` 與公開的 `GameSessionSnapshotService.captureAtQuiescentBoundary()` 都進入同一 model lifecycle capture bridge；bridge 在 `simulationLifecycleLock` 內先檢查 sticky eligibility、model lifecycle 與 `snapshotCaptureBoundary`，再依 `simulationLifecycleLock → orderBookLock` 執行原有 read/validate assembly。V2 request 與 capture 因而線性化：request 先取得 lifecycle lock，capture 回 `UNSUPPORTED_CONTINUATION`；capture 先取得 lock，可先完成合法的 V1 snapshot，request 隨後才生效。另一執行緒遇到進行中的 tick／model route 會等待其退出；同一執行緒在 mid-tick 重入時仍回 `NOT_QUIESCENT`。維持 POST_SETTLEMENT capture 定義，不藉由回報非 quiescent 來阻擋 V2 save，因 `isSnapshotCaptureBoundary()` 另供 session publish 使用。

   公開 service 入口改由 model 提供 quiescence；這是有限的 direct-call／等待契約變更，不改 snapshot schema 或內容。Supplier bridge 僅供 service 的純讀取與 DTO 組裝 callback；callback 不得做 I/O、變更 gameplay/session state、保留 callback 或重入外部 session route。此限制由文件與 Reviewer 檢查，Java 型別目前無法自行強制。
7. **Persistence 相容。**本 Phase 不修改 snapshot schema、codec、fingerprint、repository 或 V1 ruleset；不產生 V2 save。舊 V1 存檔依原 V1 mode/政策載入，不自動升級。若未來支援 V2 保存，必須另立版本化 continuation contract，保存精確 Belief score、Goal window 順序、冷卻、候選方向、pause/progress 與其他必要狀態；單改 ruleset 字串不足。

## Alternatives

- **沿用 `±0.18` 深度門檻：不採用。**它在 3B.8B 只作不同樣本的影子比較參考，並未校準為五檔 policy。
- **同 tick 同送 V1 與 V2 pressure：不採用。**proposition/provenance 不同可能讓引擎分別計權，形成重複支持。
- **任一側空時照公式輸出 `±1`：不採用。**只因另一側有少量掛單就可能形成最大 strength；保守地視為無 evidence，並與 3B.8B 的可比較條件一致。
- **在本 Phase 支援 V2 存檔續跑：不採用。**當前 snapshot 缺少完整認知及 Goal continuation 順序；本 Phase 明確禁存，後續另立 schema/state migration Phase。
- **以 `isSnapshotCaptureBoundary() == false` 阻止保存：不採用。**這會混淆 session publish 的 quiescence 語義。
- **在 lifecycle 鎖外使用獨立 eligibility lock：不採用。**直接 capture 會再取得 model lifecycle lock，而 V2 setter 先持有 model lifecycle lock；反向鎖序會形成 AB/BA deadlock，且無法對齊 session root 既有鎖序。
- **只在 capture 開始時讀取 volatile sticky flag：不採用。**V2 request 可能在 guard check 後、capture 組裝完成前發生，無法保證 snapshot 與政策啟用的先後順序。

## Trade-offs

V2 以比例強度避免新增未校準的 imbalance 門檻，也能讓匿名市場深度實際影響老王行為。兩側非原子快照、少量深度可能產生較大比例，以及既有 Belief 更新/UNKNOWN/saturation 語義仍適用，都是本版限制。啟用 V2 的場次不能保存，這是明確產品限制；不得稱為可續跑或完整 Career。公開 direct service capture 現會自行等候 model lifecycle lock 並驗證下一個 quiescent boundary；capture assembly 持鎖期間 tick／command 可能等待。若未來限制 Supplier bridge，須維持相同線性化順序與 root → model lifecycle → OrderBook 鎖序。

## Migration

不遷移資料、不改 schema。V1 session 與 V1 save 保持原 policy。V2 只用於明確選取的全新 session；使用者不得把 V1 save 載入後轉成 V2。任何 V2 選擇都會黏著禁存旗標，直到 session 結束。

## Compatibility

現有 V1 extractor、propositions、mode/default、save format、snapshot schema 與 V1 restore 路徑不變。正式 model capture 的 POST_SETTLEMENT boundary 與鎖序不變；direct service caller 的 quiescence 前置條件改由 model facade 負責，外部呼叫者若依賴「mid-tick 立即失敗」行為需重新確認。V2 不可保存，因此沒有 V2 存檔可在舊版被靜默丟棄。正式 UI 和原生 UI 驗收不在本 Phase；V2 只能由受支援的 session 建立/API 路徑明確啟用。

## Rollback

V2 不作預設啟動。V2 session 可在 tick boundary 回到 `BELIEF_OFF`；既有 actual Goal 依 `LaoWangGoalAwareRuntime.handoffState()` 交接，pending CREATE 按既有 contract 取消，已送出委託與成交不回溯。session 的禁存旗標保留到結束。要保存進度需結束 V2 session，另開 V1 session 或載入 V1 save；不得把 V2 continuation 偽裝成 V1。

若回退本 Phase，必須一併撤回 V2 mode/no-save 與 direct-service lifecycle serialization；不得在保留 V2 guard 時單獨移除兩入口共享的 capture lock。

## Reopen Trigger

欲支援 V2 save/restore、同場切換認知政策或清除禁存旗標；變更 POST_SETTLEMENT capture 定義、`simulationLifecycleLock → orderBookLock` 鎖序、等待／超時行為、Supplier callback 權限或重入限制、直接 service 可見性、單側空/unavailable 規則、strength、provenance、Goal envelope、取樣一致性、其他 actor 消費、PLAYER attribution/Attention、UI，或撮合/帳務邊界時，重新進行 Architecture Decision。

## 後續限制與 Residual

本 Phase 只讓匿名市場深度可能改變老王 MARKET Belief、Goal 與實際執行。它不識別 PLAYER、不完成 G-06 Attention、不完成 G-08 跨場次研究或 G-14 Influence，也沒有交易日/Career 保存。V2 不可續跑；需先有精確 continuation state 及版本化存檔策略。原生 UI 驗收仍延後。
