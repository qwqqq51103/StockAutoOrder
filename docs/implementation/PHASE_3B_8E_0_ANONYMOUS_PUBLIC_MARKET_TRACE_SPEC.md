# Phase 3B.8E.0：匿名公開市場痕跡接縫

## 狀態

已完成架構決策，可開始實作。本階段只增加不影響決策的觀察來源；G-06 PLAYER 推測與 Attention 仍待產品數值，不屬於本階段。

## Phase ID

`3B.8E.0`

## Goal

由 OrderBook 已提交的市場狀態轉移，建立具 logical tick 與單調順序、匿名且有界的公開活動 frame，並接入老王既有 actor-local 決策前 observation。本階段不改變任何行為或交易結果。

## In Scope

- 記錄成功接受且公開的限價委託、成功撤單及已結算逐筆成交。
- 不可變且不含擁有者資訊的 event/frame、engine-lock 單調事件序號、有界 journal 與明確 overflow metadata。
- 保留既有 `ActorObservation` constructors，並在老王現有決策前 observation 接入 detached frame。
- 定向驗證事件正確性、資訊邊界、順序、overflow 與既有交易語義。

## Out of Scope

- PLAYER 候選／歸因信心、Attention、window、門檻、衰減或角色差異。
- Belief／Goal／Strategy／Risk／OrderIntent 變化、玩家行為回饋、UI 或原生 UI 驗收。
- 玩家私有成交、OrderBook exposure、owner/account 參考、真實 PLAYER 標記或 Debug truth。
- save/load schema、fingerprint、D2.3、跨 tick cognition state、跨日 Career、事件／新聞系統。Restore 可設定暫存 journal 的 history lower bound，但不持久化 frame 或 journal。
- 撮合、帳務、價格、RNG、交易 journal、交易順序及玩家委託 command contract 變更。

## Architecture Decision Reference

- `docs/architecture/adr-player-anonymous-trace-attribution-3b8e.md`
- 舊資訊邊界與來源限制：`docs/architecture/adr-anonymous-market-depth-observation-3b8a.md`、`docs/architecture/adr-player-trade-research-3b7a.md`、`docs/architecture/adr-player-orderbook-exposure-3b7b.md`

## Dependencies

- OrderBook engine lock 擁有 working book 與已提交帳務結算。
- Model lifecycle lock 序列化正式 tick 與 model-owned 玩家委託指令；production tick 由同一 model-owned 路徑執行老王 observation。legacy/direct OrderBook caller 的事件 tick 以提交時 volatile clock snapshot 定義，順序仍由 engine lock sequence 決定。
- 既有市場活動歷史採用 256 筆有界 transition history 作為技術保留模式。此限制不是未來 G-06 的認知窗口。
- 不得修改 persistence wire format、DTO、codec 或 fingerprint；restore 初始化只可設定暫存 journal 的記憶體完整性下界。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
  - 只在限價單成功進入 working book、撤單與解除資產凍結成功，或 `commitFillLocked` 完成帳務結算並更新簿／價格後提交事件。
  - Journal entry／sequence slots 及 bounded storage 必須在帳務／簿狀態 commit 前準備；commit 後 append 不配置記憶體。logical tick 在狀態轉移成功後取樣，以維持 commit-time tick 語義；immutable event projection 在讀取 frame 時建立。
  - 成功 FOK／市價委託只產生成交事件；失敗或零成交不產生事件。Restore 重建不輸出活動。
  - 依 engine sequence 順序提供 detached frame snapshot。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - Detached restore 將新 OrderBook journal 的 `earliestCompleteTick` 設為還原 tick，避免將續存前未保留的活動誤報為完整；不擴充 persistence DTO、schema 或 fingerprint。
- 新增 `model/core` 公開市場活動 event/frame/journal types。
  - 欄位僅含 scalar／enum：logical tick、事件序號、種類、買賣側、價格與數量，以及 frame 完整性下界／淘汰中繼資料。
  - 不含 Order、Trader、帳戶、擁有者、識別碼或 PLAYER 真實標記／參考。
- `StockMainAction/src/main/java/StockMainAction/model/belief/ActorObservation.java`
  - 新增可選 frame，保留既有 constructors 與 copy methods 語義；舊呼叫取得空且完整的 frame。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - 讓 `timeStep` 支援跨執行緒 logical clock snapshot 讀取，供 legacy/direct OrderBook caller 使用。
  - 在老王既有決策前 observation 接入最新 detached frame；不傳給其他角色，也不讓 extractor 消費。
- 在 `StockMainAction/src/test/java/StockMainAction/model/core/` 與 `model/belief/` 新增定向測試。
- Persistence、account、strategy、UI 與 save codec 檔案不在本 Phase 範圍。

## Acceptance Criteria

1. 僅成功公開的限價委託接受、撤單及已提交成交會產生事件；拒單、撤單失敗、未送出的意圖、失敗 FOK 與零成交市價委託不產生事件。
2. 每筆事件都有非負 logical tick，並在 engine lock 內配置嚴格遞增的 OrderBook-local 序號。多筆成交依 commit 順序保留；不使用 EDT／executor 送達時間。
3. Event/frame 可到達的物件圖不含 `Order`、`Trader`、`UserAccount`、order ID、owner ID、account ID 或 PLAYER 真實標記。
4. Journal 以 ADR 的 256 筆工程容量為上限。sequence slot 在交易 commit 前準備，logical tick 在狀態轉移成功後取得，避免 clock 在 prepare／commit 間前進時錯標 tick。淘汰時增加 drop metadata 並記錄最後淘汰 tick／最早保留序號；restore tick 之前的查詢回報 incomplete。消費端能區分完整歷史與資料缺漏。算術／序號耗盡時，後續完整性 fail closed，且不回滾已提交成交。
5. 只有老王既有 actor-local 決策前 observation 收到 frame。既有 constructors 保持 source-compatible；其他角色沒有新輸入。Belief extractor 與 Goal／strategy execution 不消費此欄位。
6. 既有 OrderBook／帳務交易行為、tick 順序、V1 persistence shape 及所有 public V2 fail-closed 檢查維持不變。

## Test Strategy

只執行定向 Maven 測試：

- 新增 OrderBook public activity journal tests：接受／拒絕委託、撤單成功／失敗、限價撮合、部分／多筆成交、FOK／市價成功與失敗、事件順序、overflow、prepared batch commit-time tick 及 restore history lower bound。
- Actor observation 相容性／邊界測試：舊 constructor 預設、copy methods 保留 frame、不含 owner 欄位。
- 相鄰既有測試：`OrderBookAccountingTest`、`OrderBookInOutTest`、`ObservationBoundaryTest`；若有直接相關的 model concurrency test 再擇一執行。
- 定向編譯或上述測試類別即可；不跑完整 suite 或原生 UI 驗收。

## Expected Evidence

- 定向 Maven 測試結果與數量。
- 各 event append 點及 public frame boundary 的 source evidence。
- Diff review 證明未改價格、帳務結算、決策輸出、persistence DTO/schema/fingerprint 或 V2 gate。
- OrderBook 與 concurrency 在本 Phase 範圍內，須通過獨立 Reviewer Gate。

## Risks

- OrderBook 是交易／帳務邊界；journal 配置只能在帳務 commit 前發生；commit 後使用預備好的 event 與有界 ring storage，不能拋錯或改變交易行為。
- Event tick 取自狀態轉移成功後的 model logical clock；排序依據為 engine-lock sequence。不可在 prepare 時鎖定 tick，避免 direct OrderBook callers 與 model tick 並行時錯標。
- Overflow 不能讓後續 G-06 消費者誤以為參與者沒有活動。
- 目前 worktree 有大量 dirty／untracked work。已修改的 `OrderBook.java`、`StockMarketModel.java` 及 `ActorObservation.java` 含有本 Phase 以外的既有修改；必須保留原 hunks，只追加局部變更。
- Frame 暫存且不持久化。因本 Phase 不讓 Belief 消費或改變決策，不會改變 V1 continuation。日後會改變決策的 G-06 狀態須另作 persistence／gate review。

## Rollback

只移除本 Phase 的 public event/frame/journal、append points、observation copy／wiring 與新測試。保留既有 order sequencing、session persistence、actor continuation 及所有範圍外 dirty work。

## Open Questions

- 沒有未決事項阻擋本事件來源階段。
- 後續認知階段必須先定義 GDD §14 列出的產品數值；這些數值不影響本階段 event source 的實作。
- 啟用會影響決策的 Belief 前，必須決定將 G-06 狀態納入 exact continuation，或讓該場次所有 capture/save/load/publish 路徑 fail closed。

## Implementer Boundary

只實作上述 event source、有界 detached frame、ActorObservation 相容性與老王 observation wiring。不得加入 player attribution、Attention、strategy effect、persistence 欄位或 UI 工作。若 commit／lock boundary 或 persistence contract 與 ADR 衝突，停止並重開架構決策。
