# ADR：Phase 3B.7A 玩家本人成交回顧

## 狀態

已採用，作為 Phase 3B.7A「玩家本人成交回顧」的架構邊界。

## Context 與 Current State Evidence

- GDD 要求玩家用自身研究與市場結果形成、修正判斷；研究的真假仍由玩家決定，見 [GDD 第四章](../gdd/04-player-information-and-inference.md)及[第九章核心循環](../gdd/09-next-phase-gameplay-plan.md)。
- 現有研究冊由 `PlayerResearchNotebook` 擁有 generation-scoped 假設；證據目前只接受 `PlayerPublicTransitionLayer` 的公開轉折快照，附加來源不會自動評分假設。
- 正式交易投影已有玩家自己的成交 ID、方向、價格、數量、時間、tick 及對手方顯示標籤，限最近 100 筆玩家成交，見 [`FormalTradingQueryFacade`](../../StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingQueryFacade.java)。
- model 的 bounded `Transaction` history 是成交後的記錄來源，不是保證涵蓋每筆結算 fill 的完整帳本；post-trade recording failure 可能造成已結算 fill 漏記。`TransactionAttributionIndex` 是 runtime-only 內部 sidecar，不是玩家可見情報來源。
- Phase 3B.6 已凍結 public L1/L2 V1：participant activity attribution 固定為 `UNKNOWN`。一般 market tape 沒有已批准的 named-actor activity policy。

## Constraints

- 使用者要求 UI 最後處理；本決策只授權 query／command／model 切片。完成後不得宣稱新回顧已可由畫面操作。
- 私人 fill 不得偽裝成 public transition、不進 public journal／NPC projection，也不改 public signal V1 或 L2 `UNKNOWN`。
- 不讀 `TransactionAttributionIndex`，不把對手方顯示字串映射為 `AgentIdentity`，不推定角色意圖。
- 不改 OrderBook、AccountLedger、價格、委託、Persistence V1、NPC 行為、RNG 或 tick 順序。
- 研究與成交的關聯只表示玩家選擇拿該 fill 回顧假設，不表示假設造成該交易或交易驗證了假設。

## Decision

1. 在同一 `PlayerResearchNotebook` 中新增獨立 typed 的「玩家私人成交回顧」，與公開情報證據分開建模；兩種來源合計沿用每個假設最多 32 筆的上限。
2. 提供 generation-bound query 列出可選成交，並經既有 `FormalTradingCommandGateway` 明確附加、移除回顧；寫入仍由 `GameSessionRuntime` lifecycle boundary 序列化。
3. 可選來源只限目前 generation 的 live model 中，落在玩家最近 100 筆可見成交範圍內、且可確認對應已結算 fill 的已記錄 `Transaction`。重新查核時必須恰好一側為目前 `PersonalAI`、tick 非負、價格與數量有效，且該 ID 在可見範圍唯一。排除 restored transaction、非本人、雙邊皆本人、超出窗口、缺失或重複 ID。選項只反映 bounded journal 已記錄的成交，不保證列出所有已結算 fills。
4. 每筆 fill（包含部分成交）是獨立來源。附加時複製 generation、transaction ID、標的、玩家方向、價格、數量、tick 及 bounded 對手方顯示標籤；原標籤不作身份依據，並保留 unknown／unverified／truncated 狀態。空值、`未記錄身分` 及 `未記錄身分（舊資料）` 都標記為 unknown。不得保留 `Transaction`、`Order`、`Trader` 或 account live reference。
5. transaction UUID 只作本 generation 的 locator，不要求跨 seed／跨執行重現，也不輸入任何模擬決策。Determinism 比對使用 fill 的交易欄位與玩家操作結果，不比較 UUID。
6. 同一假設不得重複附加相同 `(generation, transactionId)`；不同假設可由玩家分別引用。附加快照即使來源之後離開最近 100 筆窗口仍保留，並回報來源目前不可取得。研究變更遞增原 revision，沿用 generation、revision 與 Load discard-token 保護。
7. successful Load 透過既有 publish 替換 generation 並清空研究與本人成交回顧；failed Load 保留目前資料。新建 `GameSessionRuntime` 目前以 generation 1 和空研究冊初始化。現有程式沒有 in-process New Game route；本 ADR／Phase 不新增或宣稱該路徑。既有 Phase 3B.4 ADR 的 New Game reset 是未來 session replacement 的設計要求，不是目前實作證據；若新增該 route，須另訂其原子替換與研究重置邊界。仍不保存研究或 fill association 至 Persistence V1。
8. 查詢與附加使用 `GameSessionRuntime.withCurrentSession(expectedGeneration, ...)`，在 runtime lifecycle lock 與 model lifecycle boundary 內讀取、重驗及修改研究；不得在鎖外保留 model reference。

## Alternatives 與 Trade-offs

- **直接把 L2 升成具名 actor activity：不採用。** 沒有已批准的市場範圍身份來源；對手方標籤也可能是類別或 fallback 文案。
- **暴露 `TransactionAttributionIndex`：不採用。** 它是內部 attribution sidecar，違反已凍結的 Career/public boundary。
- **新增自由文字 actor ID：不採用為此切片。** 玩家已能在假設的 target 欄位手動描述研究對象；新欄位不會補上成交後的回顧證據。
- **把研究與 fill 關聯持久化：暫不採用。** 需要 Persistence V2、版本遷移及 restore／atomic-publish 決策，超出本切片。
- 採用方案可讓玩家把實際執行結果帶回研究，又不聲稱市場成交的身份或因果；代價是回顧只在目前場次有效，且 UI 尚待後續階段。

## Migration 與 Compatibility

- 新增獨立 private-fill DTO 與 query／command surface；既有 public evidence DTO 與 journal contract 維持原語義。修改既有 hypothesis projection 時需更新專案內部 call sites，不引入存檔格式遷移。
- 只以 live current-generation transaction 作來源；不嘗試兼容或推斷 restored transaction 的玩家身份。
- 交易 ID 即使來自 UUID，也只存在 ephemeral session research state；成功 Load 後不會延續。

## Rollback

- 可移除 3B.7A 的 private-fill query、commands、typed snapshot 與 notebook entries；若移除共享成交窗口 helper，須同時將 `FormalTradingQueryFacade` 還原為原本最近 100 筆 projection 邏輯；不需要轉換或修復存檔。
- 既有 public evidence、交易、OrderBook 與 AccountLedger 不受回滾影響。未保存研究依原 generation/session 規則清除。

## Reopen Trigger

- 要把 restored／跨 generation fill 作為研究來源。
- 要將研究跨 Save/Load 保存，或建立 research-to-order/trade 因果歸屬。
- 要啟用 `PARTIAL`／`IDENTIFIED`、NPC 注意力／行為變化，或依對手方文字辨識 named actor。
- 要調整 OrderBook、AccountLedger、價格、Persistence V1 或市場 tick／成交語義。
- 可見窗口內出現單筆重複交易 ID 時，將該 ID 的候選全部 fail closed；若確認交易 ID 唯一性 contract 本身失效，重新開啟此決策。若無法確認候選記錄對應已結算 fill，或無法在 lifecycle boundary 將候選唯一綁定到一筆 live transaction，應停止該來源實作並重新開啟此決策。

## Dependency Risk 與後續 Phase 限制

**Source-tracing inference，尚未重現：** snapshot capture 使用 `actor.personal`，restore 後 `Transaction` 保留該 ID，但 `PlayerTradeHistoryProjector` 的 restored fallback 比對字串為 `PERSONAL`；載入後玩家歷史成交可能漏出。見 [`GameSessionSnapshotService`](../../StockMainAction/src/main/java/StockMainAction/persistence/capture/GameSessionSnapshotService.java)、[`Transaction`](../../StockMainAction/src/main/java/StockMainAction/model/core/Transaction.java) 與 [`PlayerTradeHistoryProjector`](../../StockMainAction/src/main/java/StockMainAction/model/PlayerTradeHistoryProjector.java)。這是 source tracing inference，不是已重現的 runtime defect；Phase 3B.7A 排除 restored fill，不依賴或修復此路徑。

後續 UI 必須將來源標成「本人成交回報」，把對手方標籤標作未驗證顯示文字，且不得暗示系統確認角色身份、假設真偽或交易因果。UI 實作另開 phase，並排在後續最後驗收。

既有 `PlayerResearchDecisionReferencePanel` 與 `OrderEntryPanel` 只讀 public `evidence()`；因此 UI phase 完成前，既有畫面不會顯示新增的 private trade evidence，也可能低估證據數。此階段不得宣稱舊畫面呈現全部研究來源。

**Journal completeness risk：** OrderBook 在結算後建立交易記錄；post-trade recording failure 可能使已結算 fill 不在 bounded journal。本 ADR 只把可重驗、已記錄的成交當作私人回顧來源，不把 transaction journal 稱為完整帳本。若候選記錄無法確認來自結算成功的 fill，必須拒絕；若可見窗口出現單筆重複 ID，該 ID 全部 fail closed，只有確認 ID uniqueness contract 本身失效時才重新開啟 ADR。
