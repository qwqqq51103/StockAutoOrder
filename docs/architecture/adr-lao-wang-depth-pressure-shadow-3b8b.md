# ADR：Phase 3B.8B 老王五檔深度影子比較

## 狀態

採用 shadow-only 範圍；正式讓五檔深度影響 Belief 為 Pending。

## Context

Phase 3B.8A 已將匿名公開五檔深度送入老王既有 pre-decision `ActorObservation`。下一步需先確認新五檔樣本與既有市場壓力判斷何時不同，再決定是否修改 frozen Belief contract。這個 Phase 只建立 bounded shadow comparison，不改角色判斷或行為。

## Current State Evidence

- [老王 Belief Cognitive V1 Contract](lao-wang-belief-cognitive-v1-contract.md) 凍結既有 imbalance `> 0.18`／`< -0.18` 的壓力 evidence mapping，並把買壓飽和列為 V1 limitation（§5、§13）。
- `StockMarketModel.createBotMarketFrame()` 的舊 imbalance 取自買賣各側前五筆委託量；Phase 3B.8A 新資料則是各側前五個不同價位的聚合深度。兩種樣本不同，沿用相同門檻會改變 evidence 觸發分布。
- `LaoWangBeliefExtractor` 依舊 `derivedMarket.orderBookImbalance()` 產生買賣壓 evidence；老王 pre-decision path 在 OBSERVE_ONLY、GOAL_SHADOW、GOAL_AWARE mode 會更新 Belief，GOAL_AWARE 再把 BeliefView 傳入 Goal 判斷。
- `ActorBeliefEngine.evidenceSignature()` 包含 proposition、category、source、direction 與 provenance；同一 tick 若同時送入不同 provenance 的舊／新 evidence，可能分別計權。
- GameSession snapshot 已保存／還原老王 Belief state，但沒有五檔 signal policy version。shadow 不可加入 `LaoWangBeliefRuntime.RuntimeState`，避免改存檔 contract。
- Phase 3B.8A 的匿名深度 DTO 只含 scalar／enum／immutable levels，買賣兩側獨立 snapshot，無跨側原子一致性保證。

## Constraints

- 只使用老王 actor-local 的匿名 `PublicMarketDepthObservation`；不辨識 PLAYER、不新增 Attention、不讓其他角色消費。
- 不修改 `LaoWangBeliefExtractor` 現有 evidence mapping、Belief engine、Goal、交易、撮合、帳務、價格、RNG、public intelligence journal、Persistence schema 或 UI。
- 新舊觀察樣本分別形成；即使在同一 observation tick，也不宣稱是同一原子時點。
- 明確區分資料 unavailable、雙側空與單側空；不可把 unavailable／空簿解讀成市場平衡，也不可將掛單量解讀為成交需求、角色意圖或價格方向真值。
- 舊 `±0.18` 只作探索性對照參考，未校準為新五檔政策。

## Decision

1. 新增純計算 `LaoWangDepthPressureShadowComparator`，在老王既有 pre-decision observation 過程同 tick 比較舊 `derivedMarket.orderBookImbalance()` 和新五檔深度。
2. 只有兩側均 `AVAILABLE` 且兩側都有價位時，逐項以 `double` 累加最多五檔剩餘量，計算 `(買量 - 賣量) / (買量 + 賣量)`；此為浮點近似。狀態欄位分別表示可比較、unavailable、雙側空或單側空。不可比較時不輸出深度方向。
3. 舊訊號與新深度候選方向依舊 threshold `> 0.18`、`< -0.18` 分類，等於門檻時為 NEUTRAL。結果明確標為 shadow／探索性，不表示新政策已校準。
4. 影子結果僅保留於 `LaoWangBeliefRuntime` 的 package-local bounded state，最多一筆；不建立或送入 `Evidence`，不呼叫 Belief engine，不進入 Goal、訂單或持久化 continuation state。
5. `BELIEF_OFF` 不計算。切換 mode／reset 與 restore continuation 時清除影子結果；有效 observation 下一次再重算。
6. 此 Phase 不改既有 `lastEvidence`、BeliefView、update count、Goal 或交易結果。已保存舊 Belief 維持原語義。

## Alternatives

- **直接用五檔取代舊 evidence：不採用。** 它改變 frozen V1 cognitive contract 的輸入分布，且可能影響已 opt-in 的 GOAL_AWARE 狀態。
- **同時送入舊／新 evidence：不採用。** provenance 進入去重 key，不同來源可能成為兩筆支持而雙重計權。
- **直接讀玩家私有曝露或成交回顧：不採用。** 違反匿名公開資訊與私有 DTO 邊界。

## Trade-offs

Shadow comparison 可具體呈現不同樣本何時給出不同方向，又不改變 NPC 判斷；代價是本 Phase 還不讓五檔深度形成新的 Belief。比較本身也不是 threshold calibration；仍受兩側分別 snapshot、舊前五筆量的既有 int 累加語義與單次 observation 限制。

## Migration

不遷移存檔、不新增 schema 欄位。暫存診斷不進 `RuntimeState`；成功 restore 後清除，之後由新 observation 重算。

## Compatibility

舊 `ActorObservation` constructor、既有 evidence、Belief 更新次數、Goal、交易及 Persistence V1 維持原行為。新增的舊／新比較欄位不構成新 Belief proposition 或資訊公開契約。

## Rollback

移除比較器、`LaoWangBeliefRuntime` 的單筆暫存與呼叫、對應測試與本 Phase 文件即可；無持久資料需回復。未來若正式消費五檔 evidence，rollback 必須另定已保存混合來源 Belief 的相容策略。

## Reopen Trigger

- 五檔深度開始形成正式 Evidence、Belief、Goal 或交易行為。
- 新增玩家辨識、Attention、其他 actor 消費、公開 UI 或持久化歷史。
- 改變單側／空簿處理、取樣一致性、OrderBook locking 或存檔政策。

## 後續 Phase 限制與 Pending

正式 Belief consumption 必須先明確決定五檔來源的 threshold／saturation characterization、空側與 unavailable 語意、同 tick 壓力 evidence 去重／選擇、provenance，以及舊存檔續跑與 rollback 相容性。玩家辨識、Attention window／decay 與觀察者差異仍須另外決策；不得宣稱 G-06 或玩家注意力完成。
