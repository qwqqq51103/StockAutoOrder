# Phase 3B.10 E3A.7 Gate A：Career 本人成交通知

## 狀態

`PENDING_ACCEPTANCE`。程式切片已實作並通過編譯；下方記錄後續定向測試的部分並行／行為證據，本回合新增 AC6 證據已完成獨立 re-review，未留 P0–P3。其他 AC 仍有未動態驗證項目。這不代表 Gate A、E3A.7、Career publish／swap 或 UI 完成。

## Goal

Career 個人成交統計只收到玩家本人的成交方向、成交價與成交量。由 model 依實際成交參與者 identity 投影，經綁定 session generation 的用途固定訂閱交付。Career controller 不再接收 raw `TradeExecuted`。

## In Scope

- 沿用 `OrderBook.recordTransactionActive()` → `StockMarketModel.addTransaction()` 的既有成交與 journal 路徑。
- Model 比對 `Transaction.getBuyer()`／`getSeller()` 與其 `userInvestor` 的物件 identity；每個符合的玩家側產生 immutable fill。
- Fill 只含 `OrderSide`、成交價與成交量；self-trade 若存在，保留 BUY 再 SELL 順序。
- 在 `GameSessionRuntime` 提供綁定 expected `SessionGeneration`、可 detach 的 Career 本人成交通知訂閱。
- 使用 `CareerRootPermit` 安裝固定用途的 model-to-root typed sink。Sink 只接收已投影 fill 並非阻塞入列；不得取得 root lock、等待或呼叫 consumer。
- 在 model lifecycle 邊界序列化 fill projection、訂閱安裝與 detach；事件入列時綁定 route token／generation，避免新訂閱收到先前事件。
- Runtime worker 依 root → model 鎖序確認 source model、generation 與 route token 後 claim；釋放兩種鎖後才呼叫 consumer。這也涵蓋不經 runtime command wrapper 的 root-owned direct model trade API。
- Career controller 改用該訂閱更新個人統計；不呼叫仍會讀取 NPC 競賽資料的 `updateCompetition()`。
- Legacy／Sandbox 繼續使用既有 raw OrderBook listener 與統計行為。
- callback 必須在 engine、model、root lock 外執行；observer failure 不得回滾已提交成交或進入成交提交失敗處理。

## Out of Scope

- E3A.7 Gate B raw-access denial、其他 Gate A consumer、整體 E3A／E3B／E3C 完成。
- Career save/load、publish／swap、strict continuation、完整統計續存或 Career 正式應用啟動。
- Career 競賽榜／participant table、統計面板視覺、原生 UI 驗收。
- 改變撮合、帳務、成交價、訂單生命週期、Tape、`TradeExecuted`、persistence schema 或 V1/V2 wire。
- 封閉全域 Career OrderBook listener API；其餘可信 consumers 尚未遷移。

## Architecture Decision Reference

- [ADR：E3A.7 Career raw-information boundary closure](../architecture/adr-career-information-boundary-e3a7.md)，§「Gate A subdecision — Career player-trade notification」。
- [Phase 3B.10 E3A.7 parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)，Gate A／Gate B 順序與 pending consumers。
- 已核准 payload 與身份決策：model-owned `userInvestor` object identity；僅 side／price／quantity；self-trade 為 BUY 再 SELL。
- 已核准交付限制：鎖內驗證 generation 並原子標記 claimed；callback 在鎖外。detach 後不再認領新事件，已認領 callback 可晚完成。異常／關閉／程序中斷不保證必達或 durable；Career publish／swap 仍關閉。

## Dependencies

- `recordTransactionActive()` 已捕捉已提交成交的真實買賣參與者，再進入 model `addTransaction()`。
- Career controller 現在於初始化、session rebind 與 close 直接掛接 raw `OrderBook.TradeExecutedListener`；統計 handler 只使用方向、價量，但 raw event 還含兩邊 order ID 與 trader type。
- `GameSessionRuntime.withCurrentSession(...)` 會在 root lifecycle lock 中執行 callback，不可當成新的通知 API。
- Career `PersonalStatisticsManager` 已用 detached `PlayerAccountFacts` provider；本 Phase 不得重新引入 live account／actor reference。
- Parent E3A.7 保持 `PENDING`；此切片不能授權 Gate B。

## Affected Modules／Files／Contracts

- `StockMarketModel.java`：從已提交 `Transaction` 投影玩家側 facts；持有受 `CareerRootPermit` 限制的固定用途 typed sink／route；不向外傳 `Transaction`／`Order`／`Trader`。
- `GameSessionRuntime.java`：固定用途 generation-bound 訂閱、sink 入列、序列交付、root→model claim barrier 與 detach；不新增任意 model callback。
- `StockMarketController.java`：Career 與 Legacy／Sandbox listener 分流；Career handler 僅更新玩家個人統計。
- `PersonalStatisticsManager.java`：保留 Legacy 公開 void 行為，另讓 Career controller 能辨認統計寫入失敗並回報通知訂閱不完整。
- 需要時新增只含 `OrderSide`、price、quantity 的 immutable 玩家成交 fact 型別。
- `OrderBook.java`、`Transaction.java`：維持既有成交與 participant-capture contract；若橋接需要新增可由一般呼叫端使用的 raw listener／executor，停止並交 Architect 重審。

## Acceptance Criteria

1. Model 只以真實買賣參與者對 `userInvestor` 的 object identity 判斷玩家側；不使用 `PERSONAL` 字串或 `TradeExecuted` trader-type 標籤。
2. 買方／賣方通知分別使用已提交 fill 的實際 side、price、quantity；純 NPC 成交不通知。
3. 玩家只在一側時只產生該側通知；若同一玩家同時在兩側，依 BUY 再 SELL 順序投影。
4. Payload 不含 actor、account、order、transaction、order ID、counterparty、trader type、tick 或 timestamp；呼叫端不能指定任意 Trader。
5. 訂閱要求 expected generation；事件在成交投影時綁定 route token／generation，舊／錯 generation 不能認領目前 generation 的事件；direct model command 也使用同一 sink。Career controller 不註冊 raw OrderBook listener；Legacy／Sandbox 行為維持不變。
6. 有界佇列中的事件在單一有效 generation 內依序至多呼叫一次。佇列滿時拒絕新通知並標記該統計訂閱可能不完整；統計 consumer 可透過 `PersonalStatisticsManager.hasIncompleteTradeStatistics()` 讀取保守狀態。detach 後不認領新事件；detach 前已認領 callback 可晚完成。失敗不保證必達，但不能回滾成交或把 observer failure 當成成交提交失敗。
7. 外部 callback 執行時 engine、model、root lock 均已釋放；generation/subscription 的檢查與 claim 狀態更新必須在 root lock 下原子完成。
8. 不以本 Phase 宣稱 Career controller UI、Career publish／swap、持久續存或 Gate A／E3A.7 完成。

## Test Strategy

- 專案驗收需涵蓋 player-as-buyer／seller、純 NPC、同 trader type 不同 identity、self-trade 投影順序及 payload detached。
- Runtime 驗收需涵蓋 root command 與 direct model command、正確／錯誤 generation、訂閱前事件不補送、序列與至多一次、detach 後不認領、已認領 callback 可晚完成、root→model claim barrier、鎖外呼叫及 callback failure 隔離。
- Controller 驗收需證明 Career 不註冊 raw listener、Legacy／Sandbox 原統計行為保留。
- 交易失敗邊界需確認 observer failure 不改變已提交的帳務／委託／journal 結果。
- Career 統計 consumer 必須將統計管理器初始化失敗或寫入失敗回報給 runtime，不能吞掉錯誤後讓訂閱看似完整。
- 有界 executor 的拒絕路徑需固定消費者、填滿實際佇列後提交一筆額外通知，確認拒收會標記不完整且已接受通知仍各交付一次；`PersonalStatisticsManager` 的保守狀態需覆蓋綁定 supplier 與本地失敗標記。
- 不新增 UI 呈現；統計管理器需提供保守的「可能不完整」讀取契約，Career controller 在後續統計更新時記錄安全警示。
- 原始程式實作時未新增或執行測試；後續獲授權的定向驗收及其限制另列於下方。

## Expected Evidence

- Source inventory 定位 model identity projection、root generation claim、callback lock 邊界、controller 初始化／rebind／close 分支。
- 編譯與 `git diff --check` 結果。
- 對本 Phase AC 的可定位證據；未執行的測試／runtime／UI 項目列為未驗證。
- Terra Max 獨立 Reviewer 審核 ADR、Phase、diff、鎖序、callback exception 與舊事件競態；有未解 P0／P1 時不得宣告此 Phase Done。

## Risks

- 以 trader type 代替 object identity 會錯誤歸因玩家身份。
- callback 若在 root／model／engine lock 內執行，可能重入交易或死鎖。
- executor／callback failure 可能造成統計不完整；本 Phase 不承諾 durable 或必達。
- 通知佇列有界（初值 1,024 個待派送項目）；高於消費速率的成交會觸發明確拒絕及不完整標記，不能以無界佇列換取表面上的必達。
- 個人統計的 SELL 損益沿用既有 callback 時點讀取玩家帳戶平均成本；同一 tick 的後續成交可能改變讀值。本 Phase payload 只含 side／price／quantity，尚不能證明逐筆 realized P&L 成本基礎精確；需另行處理，不把本切片當成帳務統計正確性驗收。
- `PersonalStatistics` 內部仍有 fallback／吞錯路徑；本次新增的 manager 結果只偵測外層寫入失敗，不能證明每個統計欄位都成功更新。
- 已認領 callback 可能在 detach 後完成；此切片不支持 Career publish／swap，未來啟用前需為統計與畫面 side effect 增加 generation 隔離及適用的 drain/quiesce 契約。
- 原 handler 呼叫 `updateCompetition()`；Career 路徑重用該呼叫會越過尚未完成的參與者資料邊界。

## Rollback

若 Career typed bridge 或鎖外／generation claim 證據不足，停用該 Career 個人成交通知入口，維持 Career persistence／publish fail-closed；不得重新註冊 Career raw `TradeExecutedListener` 回退。Legacy／Sandbox 與 V1/V2 wire 不變。

## Open Questions

- 沒有待核准的產品值。唯一允許的橋接是 ADR 指定的 `CareerRootPermit` 固定用途 sink；不得增加一般 model listener／executor 出口或改變鎖序。

## Implementer Boundary

- 只修改本 Phase 列明的 model projection、runtime subscription 與 controller 分流。
- 不加 getter/callback guard、不做 Gate B、不改 Career publish／save/load、不移動帳務或成交 ownership、不做 UI。
- 只在 `CareerRootPermit` 下安裝固定用途 typed sink；sink 只非阻塞 enqueue，不能等待或呼叫 consumer。
- 不把整個 `Transaction`、model 或 owner 交給消費端；不要在任意 callback 下持有 engine／model／root lock。
- 不假設 detach 排空已認領 callback；不宣稱 Career publish/swap 安全或通知可續存。
- 原始程式實作時沒有新增或執行測試；後續定向驗收未涵蓋的 AC 仍須標示未驗證，Phase 保持 `PENDING_ACCEPTANCE`。

## 後續定向驗收證據

- 指令：於 `StockMainAction/` 執行 `mvn -q '-Dtest=StockMarketModelCareerPlayerTradeNotificationTest,StockMarketModelCareerLifecycleTest,PersonalStatisticsManagerTradeFeedStatusTest' test`；共 **19 tests、0 failures、0 errors、0 skipped**，包含通知測試 7 項、manager 狀態測試 1 項及既有 lifecycle 測試 11 項。測試中的 consumer failure 警告是刻意拋出的測試例外。
- 新增測試：`src/test/java/StockMainAction/model/StockMarketModelCareerPlayerTradeNotificationTest.java`、`src/test/java/StockMainAction/controller/PersonalStatisticsManagerTradeFeedStatusTest.java`。佇列測試反射取得實際 executor 與 route token，以 latch 固定消費者後填滿 1,024 項佇列；各 fill 有唯一 quantity，確認滿載本身尚未標記 incomplete、下一筆 overflow sentinel 令訂閱不完整，並在 executor FIFO barrier 後確認所有 1,025 筆已接受 callback 依序各執行一次且 sentinel 未送達。既有測試依 lifecycle fixture 反射取得 TICK admission 建立可控 NPC 掛單；同類型身份與 self-trade 使用 model `addTransaction` 的合成交易，不聲稱已由 OrderBook 實際撮合。
- 獨立審查紀錄：首輪指出 P2（同 payload／只核對總筆數不足以證明拒收的是 overflow）；已改為唯一 payload、滿載狀態檢查、overflow sentinel 與 FIFO barrier。Terra Max AC6 re-review 確認原 finding 已解除，本次沒有新 P0–P3。

| AC | 證據與限制 |
| --- | --- |
| 1 | **部分動態 PASS。** `committedBuyerSellerAndNpcFillsProduceOnlyOrderedPlayerFacts` 比對真實成交 journal 的玩家及 NPC 物件；`projectionUsesIdentityAndSelfSideOrderWithDetachedPayload` 證實不同 `PersonalAI` 物件即使同為 `PERSONAL` 也不會通知，後者使用合成交易。 |
| 2 | **動態 PASS（定向案例）。** 真實 OrderBook／journal 經 root 買入、direct model 賣出及 NPC 對 NPC 撮合，驗證 side／price／quantity、順序和 NPC 無通知。 |
| 3 | **部分動態 PASS。** 真實單側買賣各得到一側；同一玩家兩側的 BUY → SELL 僅經合成 `Transaction` 投影驗證，未證明真實自交易可執行或結算。 |
| 4 | **部分動態 PASS／來源檢查。** 測試反射 record components，確認 payload 恰為 `side`、`price`、`quantity`；固定用途訂閱無任意 Trader 參數見 `GameSessionRuntime.subscribeCareerPlayerTradeStatistics`。未涵蓋所有可能呼叫者或同 JVM 反射攻擊。 |
| 5 | **部分動態 PASS／來源檢查。** 測試錯誤 expected generation、訂閱前不補送、合成錯 token／generation 的拒絕、detach 後重綁 token，及 root／direct model 成交通知。Career publish／swap 尚關閉，未測跨已發布 generation；controller 初始化／rebind／close 的 Career typed 與 Legacy／Sandbox raw listener 分支僅有 `StockMarketController` 來源證據，未啟動 controller UI。 |
| 6 | **部分動態 PASS。** 測試有序單次投遞、detach 丟棄已排隊未認領舊事件、已認領 callback 在 detach 後完成、consumer exception 標示 incomplete，以及實際 1,024 項佇列滿載後拒收下一筆、將訂閱標為 incomplete；manager 測試確認其狀態會讀取綁定 supplier，並保留本地統計失敗標記。真實成交後的 player 股票／資金、已成交委託、journal 與後續下單仍保留。executor 關閉／程序中斷、所有失敗類型與 controller 的端到端 wiring 未動態測試；controller 綁定與讀取只由來源檢查確認。 |
| 7 | **部分動態 PASS／來源檢查。** direct model 成交測試持有 model lock，等候 worker 到達 root→model claim barrier，確認 callback 不會提早執行；callback 內檢查其執行緒未持有 root、model 或 engine lock。claim 原子狀態及所有可能競態仍需獨立審查，不視為完整併發證明。 |
| 8 | **已保持範圍。** 不宣稱 Career controller UI、publish／swap、續存、整體 Gate A 或 E3A.7 完成。 |

本驗收不涵蓋原生 UI、完整 Maven suite、壓力測試、真實跨 generation publication 或 production runtime。佇列滿載拒收與 manager 狀態 supplier 已有定向動態證據；Career controller 初始化／rebind／close 對 Legacy／Sandbox 的分流仍只有來源檢查，executor 關閉與程序中斷也未驗證。SELL 損益成本基礎、已認領 callback 的跨 publish 隔離及統計內部吞錯等既有風險仍適用。回退本驗收證據時，移除本次新增的測試檔及本節，並還原本次對狀態、Test Strategy 和 Implementer Boundary 的驗收敘述；保留使用者既有未提交內容與 production 變更。
