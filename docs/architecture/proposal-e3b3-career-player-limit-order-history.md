# Proposal：E3B.3 Career 玩家限價委託歷史

## 決策狀態

`ADOPTED`（2026-11-14；使用者採納提案全文）。本文件核准 E3B.3 Career 玩家限價委託歷史範圍與 E0 接受／撤銷 failure contract。E3B／E0 ADR addenda 與正式 Phase 已完成；runtime Phase 為 `DONE_WITH_RESIDUAL_RISK`，Career persistence 仍 `UNSUPPORTED`。

## Context 與現況證據

- E3B.2 只記錄玩家參與的已提交成交，明確排除 accepted／cancelled／rejected order lifecycle；E3B ADR 將新增 mutable history owner 列為 reopen trigger。
- `StockMarketModel.executeLimitBuyResult/executeLimitSellResult` 在成功取得 `PLAYER_LIMIT_*` admission 後進入 `PersonalTradeService`。`StrategyPipeline`／風險政策可能在建立 `Order` 前拒絕；`OrderBook.submitLimitOrder()` 也會在風險資產凍結與入簿後遇到失敗。
- `OrderBook.cancelOrder()` 先移除委託並釋放資產，再標記取消；玩家撤單、cancel-all 與 Career 收盤逐單撤單共用權威路徑。
- E3B.2 成交 entry 不含 order identity。部分成交或同筆成交的雙玩家掛單，不能靠價格、tick 或 raw transaction ID 推測委託關聯。
- 市價與 FOK 路徑會按 fill 建立 synthetic `Order`；目前 source scan 未發現 Career 玩家 FOK command。Career market order 整筆意圖與拒絕結果尚無穩定 identity。

## Constraints

- 只對新 trusted Career 建立覆蓋；舊 Career／一般 model constructor 不回填歷史，coverage 維持 `UNKNOWN/INCOMPLETE`。
- 維持 root → model lifecycle → OrderBook engine → account／ledger 鎖序；不得由 UI callback、bounded public activity journal 或非同步 observer 補記權威歷史。
- 既有 exact transaction scope、成交發布／通知順序、Legacy/Sandbox、舊 V1/V2 與玩家 query contract 不變。
- 此 Phase 不開啟 Career full frame、一般查詢或 persistence；Career storage 維持 `UNSUPPORTED`。

## Decision Proposal

1. 新增 model-private `PLAYER_LIMIT_ORDER` history owner。僅新 trusted Career 在 `bootstrapOnce()` 前由受限 bootstrap authority 安裝並綁定 CareerId／exact model。
2. 一筆成功通過 Career `PLAYER_LIMIT_BUY/SELL` admission 的有效限價意圖，先取得穩定內部 intent ID，再進入風險檢查。若風險政策給出已知業務拒絕，仍以該 ID 記錄 `REJECTED`；stale generation、輸入解析錯誤、preview、尚未成功進 Career admission 的呼叫不視為市場委託，不建立紀錄。
3. 接受後以 OrderBook world sequence 綁定該 intent。記錄 ACCEPTED、每次 fill 對 remaining quantity 的變化，以及取消結果。保留手動 `PLAYER_CANCEL`、`cancelAll` 和 `CAREER_CLOSE_CANCEL` 的逐筆事件；批次只承諾已完成前綴，不宣稱原子。
4. 玩家掛簿限價單被 NPC 或玩家成交消耗時，逐筆記錄該玩家委託的 fill。每個 order fill event 引用 E3B.2 trade producer sequence；雙方若各有玩家掛單，可連結同一成交至兩個 order event，但 E3B.2 成交 entry 仍只記一筆。
5. 每筆有玩家參與的 ordinary fill 與 FOK batch，在 settlement 前聯合預留 E3B.2 成交 owner 與所有受影響玩家 resting LIMIT order owner 的事件空間；任一預留不足則不得開始該 fill／batch。NPC↔NPC fill 不建立 E3B.2 或 E3B.3 玩家事件。玩家 MARKET synthetic 參與成交仍保留 E3B.2 成交 entry；若同筆 fill 消耗玩家 resting LIMIT，另預留該委託的 E3B.3 event。接受及撤銷事件也必須在資產／book mutation 前預留。
6. owner 使用 immutable internal DTO，至少包含 CareerId、producer kind／instance、revision、coverage start、event／intent sequence high-water、coverage state，以及 intent identity、事件 kind、side、submitted/adjusted price、original/fill/remaining quantity、lifecycle state、logical day/tick、可用的 OrderBook sequence、取消來源與 trade producer reference。拒絕原因使用固定安全分類；不得保留對手方私人資料、live Order／Trader／account alias 或自由格式 exception message。
7. DTO 僅在核准 model lifecycle 邊界、沒有相關 in-flight admission／mutation 且 session 未 frozen 時形成不可變副本。本 Phase 不將 owner 接入 E3B full frame。

## E0 failure contract proposal

- **接受委託：**區分可證明尚未提交、已確認接受但歷史發布失敗、以及帳資／簿結果未知。後兩者須將 owner coverage 設 incomplete、sticky freeze 並停止相關 Career admission；不可沿用無條件 rollback 後宣稱 rejected。
- **撤銷委託：**先預留事件，再移簿／解凍。容量不足且可證明尚未 mutation 時可返回拒絕；Career close 維持 `RETRY_REQUIRED`。已部分撤銷或結果未知維持 `IN_DOUBT`，不得盲目重試。一般玩家撤單若結果不明，使用獨立 fail-closed 分類並 freeze。
- 已確認成交／撤銷前綴按原順序保留，不因後續 failure 宣稱整批 rollback。

## Alternatives 與 Trade-offs

- 延用 bounded `PublicMarketActivityJournal`：會遺失舊紀錄、缺乏玩家私有 intent identity 與可靠成交關聯，不能宣稱 full Career coverage。
- 由 root、UI 或非同步 listener 補記：會錯過權威 mutation 邊界並增加反向鎖序／重入風險。
- 只記最終 working-order snapshot：不足以保留 accepted、partial fill、cancel 與 rejected intent 的事件歷史。
- 獨立 owner 加上聯合 reservation 增加狀態與失敗處理複雜度，但不必改寫既有成交 entry 或 public query。

## Migration、Compatibility 與 Rollback

- 提案全文已核准；E3B／E0 ADR addenda、正式 E3B.3 Phase 與限價委託 lifecycle owner 已完成，Phase 狀態為 `DONE_WITH_RESIDUAL_RISK`。Career persistence、all-owner frame 與 UI 不在本 Phase 內。
- Player MARKET whole-intent、player FOK command、NPC order history、Career UI、Career query、full frame、save/load/restore/publish 均在後續階段。
- Legacy/Sandbox、舊 Career entry、V1/V2 bytes/fingerprint 與既有 query output 保持原行為。
- 回退時停用新 owner；受影響 Career 維持 `INCOMPLETE` 並拒絕完整 frame，不回填、不升格、不改寫既有存檔。

## Reopen Trigger

改變 lock ordering、authority mutation point、exact trade publication scope、跨 thread producer、批次 partial-commit semantics，或把未知接受／取消結果改成可重試時，重開 E3B／E0 ADR。

## Approved product decision

使用者已採納上述範圍與 failure contract 全文。只記錄成功通過 Career admission 的有效限價意圖（包括 admission 後的已知業務拒絕），不將 admission 前的無效輸入／stale generation／preview 當成市場委託事件；未知接受或撤單結果則 fail closed 並 freeze。此核准不表示 ADR addendum、runtime Phase、full frame 或 persistence 已完成。
