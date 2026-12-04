# ADR：Career 交易日生命週期與跨日續存

## 狀態

**ACCEPTED — 架構方向（2026-11-06；E2 close contract 補充於 2026-11-11；E3B.3 accepted/cancel outcome 補充於 2026-11-14）。** Career runtime 與正式存檔尚未全面開啟。產品規則依使用者已採納的 [E0-1～E0-9](../design/CAREER_E0_PRODUCT_DECISIONS_ADOPTED.md)。E1 admission、drain、鎖序、fill owner inventory 與 committed-publication-failure 邊界已完成定向驗收；E2 收盤／跨日 runtime 已實作，29 項定向測試通過，獨立複審沒有未解 P0／P1。E3 exact continuation gate 仍關閉。

## Context

Career 需要讓同一市場、玩家資產、研究、角色狀態與公開歷史跨交易日延續。現有市場主要依 logical tick 連續運行，session snapshot／generation 不足以保存完整 Career。日結涉及多筆委託、資金與持股凍結、匿名活動記錄和日界推進，不能視為單一既有原子交易。設計必須保持撮合不變量、資訊權限及舊存檔相容性。

## Current State Evidence

- [Career lifecycle 前置提案](CAREER_DAY_LIFECYCLE_ARCHITECTURE_PROPOSAL.md) 盤點 GDD、phase、續存與 latch 差距；自本 ADR 建立後不再是正式決策來源。
- `GameSessionSnapshot` Schema 1／2 不是完整 Career envelope，未包含完整交易日、穩定研究身份、G-06、News 與 Career 歷史續接。
- `PlayerResearchNotebook` 的假設與來源綁定 session generation，容量有限；`GameSessionRuntime.publish` 會建立新 notebook，不能直接宣稱研究跨日續存。
- `OrderBook.cancelOrder` 逐筆撤單、釋放 reservation 並產生匿名活動；多筆撤單不是批次原子操作。
- 歷史 E2 contract 把 `cancelOrder == false` 視為可證明未完成該筆撤單；後續 source review 發現 `releaseStocks()` 可把部分資產狀態寫入後的 `IllegalStateException` 轉為 `false`。E3B.3 addendum 重開此分類；Career 必須用 typed outcome 正面證明未提交，現有 boolean 不足以開啟新 owner。
- `TransactionJournal` 是有界記錄；同一日開市後、第一個交易 tick 前可以成交，因此只依 transaction tick 比較或掃描有界 journal 無法可靠判斷本日成交。
- `FileGameSaveRepository` 不支援 `ATOMIC_MOVE` 時會退回一般替換，目錄同步亦屬 best effort；現有語義不足以直接承諾 Career durable checkpoint。
- G-06、News 各有獨立 sticky latch；G-11 ADR 只授權內部 policy foundation，並未接 Career session 或公開事件。

## Constraints

1. 正式價格只由 OrderBook 實際撮合改變。玩家與 NPC 共用資金、持股、部分成交、流動性及滑價約束。
2. Career 玩家及 NPC 只取得各自有權取得的資訊；NPC 私有 Goal、Belief、Memory、Portfolio、未送出委託、未送達 News 與 WorldEvent truth 不得進入玩家查詢。
3. 既有 V1／V2 snapshot、fingerprint、舊場次與既有 G-06／News latch 語義不因 Career 改變。
4. Restore 不重播 tick、撮合、撤單或 RNG；盤前、盤後等待與停機不依 wall-clock 補跑 logical time。
5. 原生 UI acceptance 排在玩法完成後。本 ADR 不授權以 UI 隱藏代替資料或 command/query 邊界。

## Decision

### 交易日與產品規則

- 狀態生命週期為 `PRE_MARKET → OPEN → INTRADAY → LATE → CLOSE_PENDING → AFTER_MARKET → next-day PRE_MARKET`。階段由受控 model command 在一致邊界推進；E1 必須明確定義每個命令的冪等／拒絕語義。
- 每日 1,200 個交易 logical ticks：OPEN 180、INTRADAY 780、LATE 240。盤前與盤後不推進 logical tick、不執行一般交易。
- Career 支援暫停、1x、2x、4x；速度只改 wall-clock 間隔，不改市場結果或 RNG 消耗。比例是可調初值。
- 一般委託均為 DAY；收盤逐筆取消未完成委託，持倉跨日保留，不支援 overnight／GTC。
- 收盤價取當日最後實際成交價；無成交沿用前收。Day 1 尚無成交時用初始化 Stock 價作 Day 0 參考並標記無成交，不造成交。
- 新 Career 初始資金 10,000,000、零持股。淨資產低於 100,000 為可調 Collapse 初值。20–30 日是 prototype 驗收里程碑，不是強制終點；Career 有穩定 ID 與獨立存檔，首版不支援分支複製。

### Owner、資料與權限

- Session root 是跨 domain continuation transaction owner；OrderBook、帳戶、交易 journal、actor、研究及公開資訊仍由既有 domain owner 管理，不新增可寫第二份帳本、持倉、市價或 actor portfolio。
- 新 Career envelope 必須版本化並包含**實際啟用**能力的完整 continuation：市場／OrderBook／帳戶／RNG、日界及 close state、actor 決策、研究與事實 ID、G-06，以及啟用後的事件與 News 狀態。
- Career 穩定 research／fact identity 與短命 session generation 分離。Restore 建立新 generation 使舊非同步 request／command 失效，但歷史 research／fact reference 仍指向同一 Career 事實。
- 首個 30 日保留玩家委託／成交、研究及證據、已送達 News、事件狀態、每日摘要與重要公開痕跡。被引用或影響 actor 決策的事實，須在短期 journal 淘汰前由適當 owner 保存。只可壓縮 E0-6 允許的重複展示資料；不可產生懸空 evidence reference。
- 容量不足時先作已核准的確定性壓縮；仍無法保存則原子拒絕新 save、保留上一份有效存檔並回報。確切 bytes 預算及 30 日後高頻保留細節由 E3 定案。

### 收盤與 durable checkpoint

`CLOSE_PENDING` 是可恢復的逐單流程，不宣稱全批原子：

1. 停止新訂單與 tick decision，等待在途撮合／結算完成，建立一致日結起點。
2. E2 依穩定 close operation 與目前有效委託身份逐筆使用既有撤單路徑，核對 reservation／持股釋放；失敗停留在 `CLOSE_PENDING`，僅承諾同場次安全重試。
3. E3 在首筆撤單前保存完整 `CLOSE_PENDING_START`；每筆撤單及帳務／journal 變更完成後保存下一個完整一致 checkpoint，成功後才處理下一筆。寫入失敗即停止後續撤單與日界推進；儲存恢復後先重試 checkpoint。
4. 程序中止後從最後 durable checkpoint 恢復。未包含在該 checkpoint 的記憶體撤單視為未提交，可依恢復後有效委託重做；不可把未 durable 的步驟承諾為永久完成或產生不可逆外部副作用。
5. Checkpoint 必須具平台可證明的 crash-safe atomic replacement 能力；不具備時 fail closed。既有 repository fallback 不視為符合契約，也不改變舊存檔行為。
6. 成功收盤撤單保留既有匿名活動及 G-06 權重。Journal 視窗不完整時必須表達 incomplete，不可解讀為無活動。

### E1 OrderBook admission 與成交發布 gate

- 新 Career 必須在 session 對外可見前安裝獨立 admission capability。玩家與 NPC 只經 model-owned command／tick 取得固定用途、短命且綁定 session、thread 與 phase epoch 的權限；不提供 public factory、任意 callback 或 caller boolean 旁路。Career Book 在 `engineLock` 內、任何 world sequence、reservation、book、fill、price 或 journal mutation 前核驗權限。無有效權限的 direct `getOrderBook()` mutation 即使在交易時段也拒絕。既有非 Career session API／行為不變。
- Admission 覆蓋 `createLimitOrder`、LIMIT、MARKET、FOK、`processOrders` 與一般取消；`processOrders(Stock)` 只能作用於 Career 正式股票及已授權 tick。Career capability／phase admission 必須在 `createLimitOrder()` 配置 world sequence 前核驗；未授權、休市或 stale-phase 請求不得推進 sequence。通過 admission 後因資金、持股或一般訂單驗證而拒絕，沿用既有 OrderBook 業務拒絕語義，不將其混作 capability rejection。既有非 Career session 的序號與拒絕語義不變。`CLOSE_PENDING` 撤單只可經 E2 專用 close authority。
- 盤前、盤後及日結的 scheduler 與 direct `runSimulationTick()` 必須在增加 logical tick 或消耗 RNG 前停止。收盤在 model lifecycle 與 `engineLock` 的受控邊界關閉 admission、標記 DRAINING；已接納操作完成權威發布後才從 in-flight 集合移除。只有 drain 完成且無未解 authoritative publication failure，才可進入 E2 日結邊界。
- 鎖序為 **session root → model lifecycle → model `orderBookLock`（需要時）→ OrderBook `engineLock` → account／actor internal lock**。不得由 engine lock、actor 或 callback 反向取得 model／root。禁止在持有 root、model lifecycle、model `orderBookLock` 或 engine lock 時等待可能反取這些鎖的 callback／future。等待一般 listener、Swing、logger 或 observer queue 清空不是權威 drain 條件。例外僅限 E3A persistence ADR 窄增補核定的 E3B.30A exact `CAREER_CLOSE_CANCEL` 同執行緒固定 authority 重入；此例外不改 capture 的 `engineLock → account exclusive` 次序。
- 成交須分離固定權威 domain handler 與一般 observer。權威 handler 保存每筆已 commit fill 的順序、fill 時 logical tick、sequence、帳務、actor 核心狀態、transaction／attribution／journal 及必要 analyzer 更新；一般 observer 在相關鎖外執行，不能決定已 commit 交易是否成功。若撮合已 commit 而權威發布失敗，回報 `committed-but-publication-failed`、凍結後續交易／tick／日界；不得重送 fill 或宣稱 rollback。引擎在已捕獲 fill 後遇到部分狀態更新錯誤時，先嘗試發布已 settlement 的 fill，再凍結；若 AccountLedger 在 settlement 返回前因資源耗盡而中斷，尚不能保證恢復。恢復策略另立決策，E1 不承諾 crash recovery。FOK 必須保留現行「先完成所有 settlements，再逐筆 publication」順序。不得由延遲 callback 讀取變動中的 `model.timeStep` 代替 fill tick。

已定位的權威成交狀態及發布順序：

1. `OrderBook` 在 `engineLock` 內核准／遞增委託 sequence、保留資產、執行 `UserAccount.settleTrade(s)`、更新委託／Stock 成交價，並寫 `PublicMarketActivityJournal` 的 ACCEPTED／TRADE_SETTLED／CANCELLED 事件。這些是交易、續接與 G-06 的權威狀態。
2. Engine settlement 完成並釋放 `engineLock` 後，現行 publication executor 逐成交先呼叫買方與賣方 Trader hook（MARKET 使用 `updateAverageCostPrice`；LIMIT／FOK 使用 `updateAfterTransaction`），再建立 `TradeExecuted`、呼叫 `StockMarketModel.addTransaction`、更新 `MarketAnalyzer`／volume chart，最後通知 `TradeExecutedListener`。
3. `StockMarketModel.addTransaction` 綁 `timeStep`，更新 transaction attribution、已啟用的 Black Shark／Kevin／Lao Wang transaction Belief／Goal state、寫 `TransactionJournal`，最後將 transaction／info listener 通知排到 EDT。Career handler 使用 fill 時保存的 tick/sequence，不可依 callback 時的 mutable `timeStep`。
4. FOK 先完成全部 settlement，再依成交順序逐筆 publication；Career 路徑保留此順序，不可改成交錯的 settlement／actor callback。

| Owner | 已知狀態變更與耦合 |
|---|---|
| `UserAccount`／`Stock`／`OrderBook` | Settlement 更新 cash、inventory、reservation、order state 與實際成交價；public activity journal 寫入 accepted／settled／cancelled 事實及匿名 G-06 輸入。 |
| `PersonalAI` | 兩個 Trader hook 更新 personal average cost、take-profit 及清倉重設，混有 UI/log；它覆寫 Retail hook，不能對同一 fill 再套 Retail handler。 |
| `RetailInvestorAI` | 更新 average cost、peak、realized PnL、stop-loss／take-profit、last-trade tick、連虧與 cooldown。 |
| `MainForceStrategyWithOrderBook` | 更新 average cost、依 Stock／analyzer 計算 target price、清倉重設；混有 UI/log。 |
| `MarketBehavior`／`NoiseTraderAI`／`InstitutionalTraderAI` | production overrides 搜尋所得的完整其餘 Trader 類別：目前分別以 log、無 actor state 分支及空實作為主。 |
| `StockMarketModel.addTransaction` | 綁 fill tick、attribution、Black Shark／Kevin／Lao Wang 已啟用的 transaction Belief／Goal state、transaction journal；transaction/info listeners 排至 EDT。 |
| `MarketAnalyzer`／volume chart | 每筆 publication 後更新 analyzer 成交／價格序列與圖表成交量；analyzer 是 actor decision input，需納入權威更新；chart 是 observer。 |
| `StockMarketController`／Swing listeners | Production `TradeExecutedListener` 只有 Controller personal stats／competition/UI 更新；model transaction listeners 為 Controller tape 與 `TransactionHistoryViewer`；order book/model view listeners 為 observer，不作 authoritative drain 條件。 |

現有 `ImportantActorRegistry` 的六個 named actor 由 `ImportantActorBinder` 重用既有 Trader，不新增帳戶：林國雄 → `MainForceStrategyWithOrderBook`；Black Shark → FOREIGN `InstitutionalTraderAI` #1；永盛 → INVESTMENT_TRUST `InstitutionalTraderAI` #1；Alpha Trading → `MarketBehavior` #1；Kevin → `RetailInvestorAI` #4；老王 → `RetailInvestorAI` #3。玩家由 `PersonalAI` 擁有；其餘做市商、散戶、法人與 NoiseTrader 是背景流動性。Career fill handler dispatch 應使用 registry identity 與 delegate class/type 的已驗證綁定，不依顯示名稱判斷。

Production Trader overrides 與外部 listeners 已按全 production source 搜尋，named-actor registry mapping 已核對；owner／順序列於上表。E1 runtime 與 AC1–AC8 定向驗收已完成：model lifecycle command/tick 以 session/thread/phase-bound、固定用途 receipt 登記在途 admission；OrderBook 在 engine lock 內核驗 receipt；Career fill 在 engine lock 外完成權威 handler，Swing 與一般交易簿／模型監聽器排入非同步 observer queue；交易 tick 再次進入 frozen 狀態會重拋失敗，root 不會對未完成或 no-op Career tick 產生研究情報。Career model root ownership 使用單一 permit，接管時停止既有 model scheduler，root-owned 模型拒絕直接 tick 與 model-only 速度變更；root 有 Career speed command 並 retime 自己的 scheduler，舊的一般 period setter 在 Career 下會先拒絕。Career synthetic participant 使用 logical clock。Career fill owner inventory 在 model 初始化時依具體 Trader 類型及 registry identity/delegate 綁定驗證，成交時走封閉的 typed dispatch；未知 owner 使權威發布失敗並凍結 Career。定向 lifecycle／OrderBook 測試共 20 項通過，close/fill race、settlement 後可識別引擎失敗、root speed/no-op、同 seed tick parity 與 legacy session regression 均有證據；獨立複審沒有未解 P0/P1。權威失敗不重送，亦不宣稱已回復。

### E2 收盤命令、close summary 與下一交易日

**Context／Current State：** E1 已提供 `CLOSE_PENDING`、model lifecycle lock、phase/thread-bound admission 與 root permit；E2 runtime 增加 generation-bound 收盤／跨日命令、逐單撤單與收盤摘要。`OrderBook.cancelOrder` 可在 false reservation release 時安全復原，但非預期例外可能落在撤單的部分變更之後。Career admitted cancellation 會把 `PersonalAI.onOrderCancelled` 這類一般 observer 排到非同步 queue，close failure 診斷也延後記錄，不在 root/model lock 下同步等待公開日誌 listener；逐單 authority 另防止同步內部 callback 重入。第一個 tick 前可成交，且 TransactionJournal 有容量上限。`UserAccount` 仍公開帳戶凍結／釋放方法；目前 production 路徑由 OrderBook 發起，E2 不提供 OrderBook 外直接寫帳與 close reconciliation 的併發序列化保證。

**Constraints：** 逐單撤單不宣稱批次原子；不得重複釋放資產或重複記成功匿名活動；不可把未知提交結果當作未提交重送；不可用合成 transaction 設定收盤價；舊模式、既有 OrderBook owner／帳本、E1 admission 與鎖序不變；E2 狀態只保證同場次，E3 前禁止 Career save/load 與跨程序恢復。

**Decision：**

1. `GameSessionRuntime` 提供 generation-bound 的 E2 close／next-day commands，並要求 `expectedDay`；`StockMarketModel` 的 root-owned 場次方法驗證既有不可偽造 `CareerRootPermit`。Root generation 與 expected day 雙重檢查，避免舊日延遲 command 作用於下一日。
2. close authority 與 admission receipt 留在 model 內部，每次只授權一張單，短命綁定 session、thread、phase epoch、當日、委託 ID 與委託人 identity；只允許在 `CLOSE_PENDING` 執行該張單的 `CANCEL_ORDER`。既有一般撤單與 `RECORD_TRANSACTION` 權限不得被放寬。
3. 收盤合併有效買賣委託後依 `Order.sequence` 遞增逐筆撤單。每次只呼叫既有 OrderBook／AccountLedger reservation release 與匿名 activity 路徑；`cancelOrder == false` 代表可證明未完成該筆撤單，停止後續工作並回報 `RETRY_REQUIRED`。重試重新查有效委託，不重複處理已成功單。
4. 非預期 RuntimeException 或 Error 若可能發生於委託移除、reservation release 或匿名 activity commit 之後，設定同場次 `IN_DOUBT` latch，保持 `CLOSE_PENDING` 並拒絕自動重試；Error latch 後仍向上傳播。每張單的 receipt 第一次通過 engine admission 後即消耗，禁止同單再次或跨單 mutation；close 重入會 latch `IN_DOUBT`，外層 sweep 在轉換 `AFTER_MARKET` 前再次檢查 latch。Career cancellation observer 與 close failure 日誌不在持有 root/model lifecycle lock 時同步執行。不宣稱能修復未知結果。資產 reconciliation 失敗回報 `RECONCILIATION_FAILED` 並停留在 `CLOSE_PENDING`。
5. 只有有效委託清空、所有正式 Career participant account 的 frozen cash/stocks 核對為零，且權威 publication 未 frozen 時，才轉入 `AFTER_MARKET`。對外 immutable close result 最小包含 `day`、狀態（`COMPLETED`、`RETRY_REQUIRED`、`RECONCILIATION_FAILED`、`IN_DOUBT`）與成功後的公開 close summary；玩家可見結果不含 NPC owner、帳戶或內部 order ID。
6. 同日 `AFTER_MARKET` 的重複 close 回傳既有完成結果，不再撤單。下一日 command 僅在 `AFTER_MARKET`、`expectedDay` 相符時遞增 day、清零每日 tick 與成交摘要，進入新日 `PRE_MARKET`；全域 logical tick、現金、持股、成本與損益保持不變。`GameSessionRuntime` 以 generation-bound、expected-day command 從新日 `PRE_MARKET` 開市；root-owned model 不接受外部直接呼叫開市。
7. Model 在權威成交發布時同步更新本日 `hadTrade` 與最後實際成交價；close summary 只公開 day、reference price、hadTrade 等事實。當日有成交時使用最後實際成交價；無成交時沿用前收，Day 1 使用初始化參考價並標記無成交。這是只讀成交事實摘要，不取得 Stock 價格寫入權。
8. 成功撤單仍寫入既有匿名 activity；有界 journal 淘汰／缺漏沿用 G-06 `incomplete` 語義。該成交摘要、close latch 與日界狀態在 E3 exact continuation 完成前不持久化。

**E2 Runtime／Acceptance（2026-11-11）：** close／next-day commands、逐單 one-use receipt、同步 observer 排程及失敗 latch 已實作。`StockMarketModelCareerCloseTest`、`StockMarketModelCareerLifecycleTest` 與 `OrderBookAccountingTest` 定向測試共 29 項通過；獨立複審無未解 P0／P1。非阻擋 P2：慢速公開 `MarketLogger.LogListener` 可能降低 EDT 回應性；OrderBook 外直接並行寫帳仍不在 E2 一致性保證內。

**Alternatives／Trade-offs：** 依交易 tick 或掃描 bounded TransactionJournal 判斷本日成交會漏掉第一 tick 前成交或已淘汰交易，不採用；批次清空 OrderBook 會略過逐筆資產與匿名 activity，不採用；明知 exception 可能部分提交仍自動重試會造成重複釋放，不採用。少量 model-owned close state 換取可驗證的同場次重試邊界。

**Migration／Compatibility／Rollback：** E2 只作用於新 Career in-memory session；舊模式撤單與存檔語義不變。E3 必須納入成交摘要、day、close result/latch 與 participant state 後才可開 exact continuation。回退時停用 Career close／next-day command；已提交撤單與帳務／journal 不回滾，不能安全完成者保持 `CLOSE_PENDING`。

**Reopen Trigger：** 新增 GTC／其他凍結資產來源、要求支援 OrderBook 外並行寫帳與 close reconciliation 的一致性保證、變更 lifecycle lock／owner／fill publication、要求自動修復 `IN_DOUBT`、引入 durable checkpoint，或改變 close summary 對外資訊時，重開本決策。

### Capability、G-06、News 與角色推測

- 新 Career 使用獨立且建場時固定的 origin/capability。在 exact continuation 完成前拒絕 capture、save、root-bound read/load、restore/publish。E3 不解除既有 latch，也不向舊 root publish。
- Career 新場次使用已核定的 G-06；E3 保存候選、Attention、窗口完整性及 pending effect 等實際決策狀態。
- E0-5 已採納最終 Career prototype 納入 D2/D3 類型、按收件權限送達的 News 反應。Career 專屬 exact continuation 後另立接線 Phase；現有 Sandbox News runtime、typed command 及 latch 不擴張、不解除。隔夜盤前發布需獨立 `PRE_MARKET` publication contract。
- E0-8 已指定林國雄為首個公開活動推測對象、Kevin 為第一位可能誤判者。玩家及 Kevin 只使用公開證據與可反駁信心；不得把真實 actor ID 當公開事實。推測門檻與內容仍需對應 Phase 的產品初值提案。
- G-11 已採納的事件政策隔離仍有效。Career event source、生成方式、頻率、可用內容及故事標籤規則尚未全部決定；不得由 E0 推出未拍板數值。

## Alternatives 與 Trade-offs

- 只在 V1／V2 增加 day 欄位：不採用；無法涵蓋研究、G-06、News 或 close 中間態。
- 一次清空 OrderBook：不採用；會繞過逐單撤單、reservation 與 journal。
- 各 subsystem 分別存檔：不採用；不能保證同一 root、generation 與交易切面。
- 先做無存檔的隔離 lifecycle slice：採用為早期工程階段；可驗證日內狀態與日結，但不能宣稱跨程序恢復完成。
- 完整 checkpoint 與歷史保存增加 I/O 及容量壓力；這是保持恢復與研究引用一致性的代價。

## Migration 與 Compatibility

- 不將缺少必要狀態的 V1／V2 靜默轉成 Career；未知或不支援版本明確拒絕並保留原檔。
- Restore 使用獨立可信 Career origin／authority，先 detached 驗證，再按既定鎖序、generation 與完整 graph 檢查原子 publish；repository I/O 不在 gameplay locks 內執行。
- G-06／News sticky latch 的既有場次行為不變；Career capability 僅可授權新 Career。
- rollback 時關閉 Career 建場／接線，保留既有存檔與版本資訊，不降寫 V1／V2。不能安全完成日結時停留在 `CLOSE_PENDING`，不得推進下一日。

## Reopen Trigger

變更 domain owner、鎖序、snapshot／checkpoint boundary、資訊權限、Career origin、舊 latch 或 V1／V2 語義；新增 GTC／公司行動；或無法保證 close checkpoint／evidence reference 一致時，重開本 ADR。

## Addendum: E4.1 Career day lifecycle application commands (2026-11-17)

### Status

`ADOPTED` for a narrow application-boundary slice over the existing E0/E1/E2 runtime lifecycle. The command gateway does not own day state or scheduler state.

### Decision

- The formal application boundary exposes a generation-bound detached Career day snapshot and commands to open the current PRE_MARKET day, close the expected day, and advance only a successfully closed day to the next PRE_MARKET.
- The commands delegate to the existing `GameSessionRuntime` lifecycle methods. The root scheduler remains the sole tick owner; this slice does not start a second timer or change tick pacing.
- Close returns the existing typed `CareerCloseResult`, preserving retry and in-doubt outcomes. Open and advance return the existing immutable day state/transition result; stale generation and expected-day checks remain enforced by the runtime.
- Preview-only gateways reject Career day lifecycle commands. Legacy/Sandbox trading paths, storage, News, event generation, restore/publish, and UI are outside this slice.

### Compatibility and Reopen Trigger

No domain lifecycle semantics or close rules change. Reopen this addendum if the application boundary starts owning scheduler lifecycle, changes the close/advance contract, or exposes persistent Career continuation.

## 後續 Phase 限制

- **E1：**交易日狀態機與 command gate；依本 ADR 實作 direct OrderBook admission、sequence 前 capability 核驗、撮合 drain、鎖序、authoritative fill owner/callback 分流及 committed-publication-failure frozen contract。未有獨立 fail-closed Career capability 前限隔離 session，不開存檔。
- **E2：**依本 ADR 的專用 close admission、逐單取消、reconciliation、typed close result、成交摘要與 generation/expected-day-bound next-day command；可重試範圍只包含可證明未提交的拒絕，遇未知提交結果 latch `IN_DOUBT`。不承諾跨程序 crash recovery。
- **E3：**Career envelope、穩定研究／事實 ID、G-06 exact continuation、durable close checkpoint、可信 restore／publish；只有所有啟用狀態完整時才能開相應存檔 capability。
- **E4：**依核定 News／事件契約接線、公開角色推測及可重現多日循環。事件來源／頻率及 `PRE_MARKET` contract 未定前不新增自動事件。原生 UI 最後處理。

## Residual Risks

- OrderBook admission／fill publication 架構原則與目前 production owner／順序 inventory 已記錄於本 ADR；E1 runtime 與定向驗收已完成，包含 receipt、Career admission gate、同步權威發布、typed owner inventory 驗證、非同步 Swing observer、root speed command、no-op tick 邊界及 frozen failure contract。權威 actor handler 若中途失敗，當筆與後續已 settlement fill 可能尚未寫入 TransactionJournal；E1 採凍結、不重送，沒有修復或 durable recovery。AccountLedger 在成功 settlement 返回前若因資源耗盡中斷，也可能令 OrderBook 缺少可發布 fill 記錄，尚無法保證處理。
- E2 `cancelOrder` 的非預期部分提交 exception／Error 只可在本場次 latch `IN_DOUBT`，不會自動修復；E2 close／day／成交摘要在 E3 前沒有跨程序 continuation。`UserAccount` 的直接 freeze／unfreeze API 未受 model lifecycle lock 約束；E2 假設資產變更經 model-owned OrderBook 路徑，外部並行直接寫帳不在保證範圍。Career cancellation／close failure log observer 會排到 EDT；任意公開 `MarketLogger.LogListener` 若執行慢 I/O 或長時間等待，可能降低 Swing 回應性並延遲後續 UI 事件。已執行中的 close 不會在持有 root/model lock 時同步等待 listener；目前 `LogViewerWindow` listener 自身只排入 UI 更新。
- E3 的精確 bytes budget、30 日後高頻歷史細節、Career event source／frequency 與 PRE_MARKET publication contract 仍未定。
- Repository 的現有替換 fallback 未證明 crash-safe durability；E3 需平台 capability check 或選擇可證明的實作。

## E3A.7 Public Message Note

The E0 `committed-but-publication-failed` marker describes internal committed/frozen classification, not the player-facing string contract. E3A.7 keeps the freeze and no-retry behavior and projects Career player-facing failures to a fixed safe summary; later rejected commands state that the current command was not executed. Do not assert lifecycle correctness by matching the public exception prefix.

## Addendum：Career settlement outcome unknown（2026-11-14）

### 狀態與 Context

`ADOPTED`。此分類用於 Career 的 `settleTrade(s)` 在回傳前拋出、且呼叫端不能證明帳務尚未提交的情況；它不同於已確認成交後的 `committed-but-publication-failed`。Source inspection 發現 `AccountLedger` 先寫帳戶數值再建立 audit record，故 audit 建立失敗可能留下未知結果；此異常窗口尚未動態重現。

### Decision

- Career 對無法證明「未提交」的 settlement 例外記錄 sticky `SETTLEMENT_OUTCOME_UNKNOWN` failure。此狀態獨立於 committed publication failure，也不以空 `CommittedTrade` 清單推定未成交。
- 尚未解決的預留標為 `IN_DOUBT`，Career 成交 producer/lineage coverage 標 `INCOMPLETE`；不產生虛構成交記錄、不釋放保留資產、不回滾，也不重送該 fill。
- 停止後續 Career order/trade admission、simulation tick 與交易日推進。failure latch 必須在不違反既有 root→model→engine→account 鎖序的情況下生效；不可在持有 engine lock 時取得 root lock。若需要延後處理，必須先以無等待方式建立 sticky signal，並在離開 engine lock 後完成 freeze。
- FOK 的 Career settlement 例外不得沿用「任何 `RuntimeException` 都釋放 initiator reservation」的舊路徑；只有能證明 settlement 未開始或未提交時才能釋放。Legacy/Sandbox 保留既有行為。
- 已確定提交的前綴仍按既有順序發布；未知的當前 fill 不宣稱成功或失敗。E3B committed-trade history owner 以此狀態拒絕完整 frame；不提供自動修復或跨程序 recovery。

### Alternatives、Compatibility 與 Rollback

- 將例外視為普通拒絕並釋放資產，可能與已變更帳務狀態衝突；拒絕。
- 把未知結果偽裝為 `committed-but-publication-failed` 會錯誤宣稱成交已提交；拒絕。
- 保留 Legacy/Sandbox 行為，僅對新 trusted Career 啟用此分類。rollback 關閉相依 Career history capability，維持 session frozen/incomplete；不得透過重試或自動 unfreeze 推定修復。

### Reopen Trigger 與後續 Phase 限制

若 settlement API 提供可證明的原子 outcome，或新增受支持的 reconciliation/recovery，須重開此決策。E3B.2 必須核對每個 order settlement catch 與 FOK batch 路徑，將「可證明未提交」與 `SETTLEMENT_OUTCOME_UNKNOWN` 分開；未完成前不得釋放預留或宣稱完整 history。Career persistence 仍依 E3 gate 保持 `UNSUPPORTED`。

### E3B.2 source implementation status (2026-11-14)

- The trusted Career path now classifies ledger outcomes as `NOT_COMMITTED`, `SUCCESS`, `COMMITTED_WITH_AUDIT_FAILURE`, or `UNKNOWN`. Unknown outcomes keep history reservations in doubt and do not unfreeze FOK initiator assets; a pending model latch blocks further order/tick/day/capture mutation and is finalized after the engine lock is released and any confirmed prefix is published.
- The unknown status has a separate `CareerSettlementOutcomeUnknownException` and maps to the approved fixed internal-error message rather than a player message or exception type that asserts a confirmed commit.
- Independent source review passed after ordinary/FOK unexpected settlement exceptions were changed to `UNKNOWN`; only typed `NOT_COMMITTED` releases reservations. No unresolved P0/P1 remain. This status is supported by source inspection only. No build, compile, tests or fault injection were run under the Phase gate; partial-write and audit-append failure behavior remains unverified dynamically.

## Addendum：E3B.3 Career 接受、撤銷與 initiator reservation 結果分類（2026-11-14）

### 狀態與 Context

`ADOPTED`，依使用者採納 E3B.3 proposal 全文重開 E0 failure boundary。此 addendum 擴展既有 E1/E2 已提交／未知分類至 Career limit-order acceptance、account reserve/release 與撤單；不改變 Legacy/Sandbox 原 boolean contract。

Current source evidence：`AccountLedger.reserve/release` 可能在 audit 建立前先改 available/frozen 欄位；`OrderBook.submitLimitOrder()` 會先凍結資產、再入簿並嘗試 rollback；`cancelOrder()` 會先移除 order，再釋放資產；`releaseStocks()` 對部分 `IllegalStateException` 回傳一般 `false`。FOK initiator reservation 也可能在 account 欄位改動後拋出。這些結果不能僅由 boolean、exception class 或「尚未 settlement」推斷未變更。

### Decision

1. **Typed result contract：**新 trusted Career 的權威 account/book mutation seam 回報四種互斥結果：`SUCCESS`、`NOT_COMMITTED`、`COMMITTED_WITH_AUDIT_FAILURE`、`UNKNOWN`。判定順序為 domain mutation 與必要 audit/history publication 均確認完成→`SUCCESS`；account balances/frozen values 與 OrderBook state 被正面證明未提交，且必要 audit/history 結果可完整判定→`NOT_COMMITTED`；domain mutation 已確認而必要 audit/history publication 失敗→`COMMITTED_WITH_AUDIT_FAILURE`；domain outcome 或必要 audit/history 完整性無法證明→`UNKNOWN`。`NOT_COMMITTED` 容許 audit tail 未變，或業務拒絕已完整追加失敗 audit 並保留正確 sequence/high-water；不要求回滾該 audit。歷史容量預留不足若可證明尚未 receipt/account/book mutation，屬零 mutation 拒絕。已確認 domain commit 的 audit/history failure 優先屬 `COMMITTED_WITH_AUDIT_FAILURE`；只有 domain outcome 或必要 audit/history 完整性不明時才屬 `UNKNOWN`。不得將現有 `false`/exception 直接映射成安全結果。
2. **Admission 與容量拒絕：**只有 generation/preview/權威 limit-input validity 通過、owner event/sequence space 成功預留且正式 PLAYER_LIMIT intent context 由 command authority 簽發後，才能進入玩家 risk/order mutation。歷史容量不足若能證明尚未 receipt/account/book mutation，可安全拒絕；close 在相同可證明條件下回 `RETRY_REQUIRED` 並留在 `CLOSE_PENDING`。
3. **已提交但 history/audit 失敗：**accepted/cancelled/book 或 account mutation 已確認後，若 E3B.3 owner event/audit 發布失敗，保留已提交狀態與已確認前綴，設 owner `INCOMPLETE` 及 sticky Career failure；不得以補償式 rollback、重送或 safe rejection 掩蓋。
4. **未知結果：**`UNKNOWN` 時保留必要 account/order/history reservations，標 owner/producer coverage `INCOMPLETE`、未決 mutation `IN_DOUBT`，立即建立無等待 sticky pending latch，離開 engine lock 後停止 Career order/trade admission、tick、close completion 與 day advance。不得 unfreeze、重試、推定成交/拒絕或自動修復。close 仍為 `CLOSE_PENDING/IN_DOUBT`；只有 typed `NOT_COMMITTED` 可支援安全重試。
5. **FOK／prefix：**FOK initiator freeze exception 若非 typed `NOT_COMMITTED` 不得沿用無條件 release；ordinary/FOK fill 的 E3B.2/E3B.3 joint reservation 必須先於 settlement。已確認提交的 fill/cancel prefix 保持原順序；當筆未知 operation 不虛構事件，未知不能使已確認前綴回滾。
6. **Lock/observer boundary：**沿用 root → model lifecycle → model `orderBookLock` → engine → account/ledger 順序。engine 內只能無等待設定 pending failure signal；不得反向取得 root/model lock。一般 observer、UI、logger 與 I/O 不得決定 commit outcome。

### Alternatives 與 Trade-offs

- 把一般 `false` 視作 not committed：`releaseStocks()` 可吞掉已改帳後的例外，拒絕。
- exception 後總是 rollback/unfreeze：可能對已部分寫入帳務再次釋放，拒絕。
- 把未知提交結果偽裝為 `committed-but-publication-failed`：會宣稱未證實成交，拒絕。
- Career 專用 typed outcome 增加 account/book API 分支與驗收成本，但保留舊模式語義並提供可判定的 no-retry boundary；採用。

### Migration、Compatibility 與 Rollback

- E3B.3 Phase 已接入 Career-only typed account outcome、intent capability、E3B.2/E3B.3 joint reservation 與 close/cancel source authority，並完成獨立 source review。Phase 為 `DONE_WITH_RESIDUAL_RISK`；動態 fault injection 未執行，partial mutation 與 Legacy/Sandbox parity 保留 residual。
- Legacy、Sandbox、舊 Career entry 與現有 query/error 文案不變；Career player-facing failure 經 E3A.7 safe projection，不暴露 exception 或 NPC 資料。
- rollback 停用新 Career history/mutation capability；已確認變更不回滾，任何 `UNKNOWN`/audit failure 場次維持 frozen/incomplete，不盲目重試或升格為完整。

### Reopen Trigger 與後續 Phase 限制

若帳務／OrderBook contract 能證明新的原子 outcome、鎖序變更、增加 close auto-recovery、把 `UNKNOWN` 變為可重試，或新增跨 thread producer，重開本 addendum 及 E3B.3 ADR。此 addendum 不開 Career full frame、存檔、還原、公開 history query、Career UI、player MARKET whole-intent、player FOK command、NPC 全委託歷史或 E4；Career persistence 保持 `UNSUPPORTED`。

## Addendum：E3B.30A Career 收盤撤單 typed proof 與原始 Error 傳播（2026-11-17）

### 狀態與 Context

`ADOPTED`，窄幅重開 E3B.3「舊 Career entry 不變」限制，範圍僅 `SessionOrigin.NEW_CAREER` 的 exact `CAREER_CLOSE_CANCEL`。原 E2 將 `cancelOrder == false` 視為可安全重試；E3B.3 已重開此分類，明定一般 boolean／exception 不能代替 typed mutation proof。現有 trusted `cancelTrustedCareerOrder()` 雖檢查 account typed outcome，對 close caller 仍只回傳 boolean；其 `catch (RuntimeException | Error)` 在 mutation 已開始時會 latch 後改拋 `CareerCancellationResultUnknownException`，可能吞掉原始 `Error`，與 E0 第 4 項不符。`createCareerSession()` 等沒有 E3B.3 owner 的 raw Career 仍為 `UNKNOWN/INCOMPLETE`，本 addendum 不升格其 origin 或歷史 coverage，也不開存檔。

### Decision

1. **Close-only typed route：**所有 `SessionOrigin.NEW_CAREER` 收盤撤單都使用固定用途 route，包括無 E3B.3 history owner 的 raw Career；由 `OrderBook` 在 `engineLock` 下依 exact `CAREER_CLOSE_CANCEL` admission receipt、order ID、order owner、model、thread、day、phase 與 phase epoch 驗證並產生 typed outcome。跨 package bridge 使用 private-constructor、一次性且綁定上述身分的 authority；不可由 caller 傳入任意 outcome，也不可在一般 boolean 呼叫返回後推測 outcome。此窄幅重開不改變其他舊 Career entry、Legacy、Sandbox、manual cancel 或 cancel-all 路徑。
2. **結果與 commit scope：**close route 回報 `SUCCESS`、`NOT_COMMITTED`、`COMMITTED_WITH_AUDIT_FAILURE` 或 `UNKNOWN`，並保留 account release、OrderBook mutation、public activity 與必要 player-limit history 各自已確認／未確認的 commit scope。account 已釋放不代表整筆取消成功。驗證 order 建立時快取的 `Order.traderAccount`、`order.getTrader().getAccount()` 與 model 綁定的 Career account gate 必須是同一物件；不符時在 mutation 前拒絕，不能釋放另一帳戶。
3. **安全重試：**`NOT_COMMITTED` 必須由 ledger typed proof，或正面證明 account、book、activity、player-history 均未 mutation 且所有相關 reservation 已安全解決。只有此結果可以讓 close 將該單視為安全未提交並回 `RETRY_REQUIRED`。不得將一般 `false`、exception 類型、order absent 或 catch path 自動映射成 `NOT_COMMITTED`；若某個 no-op path 無法證明完整零 mutation，回 `UNKNOWN` 並 fail closed。
4. **成功與部分提交：**只有 account release、OrderBook removal／cancelled state、必要 public activity 與 player-limit cancellation history 均確認後才回 `SUCCESS`。已確認部分 mutation 但必要 audit／history 失敗時回 `COMMITTED_WITH_AUDIT_FAILURE`；提交範圍無法判定時回 `UNKNOWN`。兩者都保留已確認前綴、設 sticky failure，禁止補償回滾或重送。
5. **原始 Error：**若 mutation 路徑捕捉到 `Error`，先完成可安全執行的 reservation cleanup，或在結果可能部分提交時設 `IN_DOUBT`／sticky latch，再原樣重拋同一個 `Error`。cleanup 的次要 failure 只能以 suppressed exception 附加，不得取代原始 `Error`；receipt finalization 不得吞掉或改包原始 `Error`。動態故障注入仍須在 Phase 驗證。
6. **History-owner optionality：**若 E3B.3 player-limit history owner 存在，玩家限價單仍須在 account mutation 前預留並發布 cancellation event；不存在時此 producer 明確為 not installed，player-history scope 不得冒稱成功或完整，raw Career coverage 保持 `UNKNOWN/INCOMPLETE`，但 Career close 仍須使用 typed result。必要 public activity 仍須核實。
7. **Owner-independent account bridge 與 failure latch：**所有 Career account release 仍須經模型綁定的 `CareerAccountMutationGate`。close-only bridge 另以一次性 authority 驗證 exact order 的快取帳戶、目前 actor account 與該 gate 所屬帳戶 reference-identical；不得全域移除一般交易對 history owner 的檢查。`UNKNOWN` 或部分提交必須能在有／無 E3B.3 owner 的場次設定 `careerCloseInDoubt`／`careerOrderAdmissionFrozen` sticky failure；若 owner 存在才另標記其 history failure，不得把 owner-required `failCareerOrderMutation` 無條件套在 owner 缺席場次。此 latch 不觸發 Public Intelligence failure cell、journal `IN_DOUBT` 或 account-alias drain，也不宣稱 direct `UserAccount` alias 已被排空。
8. **Shared-lease close exception：**僅 E3A persistence ADR 窄增補所列、已核准 E3B.30A exact receipt/thread/model/book/order/account/day/phase/epoch authority 可在同一執行緒重入已持有的 model lifecycle；不准重取 root/model、執行任意 callback/future、跨 thread 寫入或把 shared lease 升級成 exclusive capture lease。新 close-finalization latch 在 lease 下只寫固定狀態；root scheduler detach/cleanup 於 close stack 與 account shared lease 釋放後處理。E3B.30 以固定內部 failure reason 替代 Career close/observer dispatch 例外訊息讀取，保留原 Throwable 與 Error identity。
8. **Compatibility：**既有 `cancelOrder(String): boolean` 對非 close caller、Legacy 與 Sandbox 行為維持不變。只有 `NEW_CAREER` exact `CAREER_CLOSE_CANCEL` 切到 typed route；不得改變其他模式的 dispatch、資金／持股 release、撮合或 UI 契約。

### Alternatives、Migration 與 Rollback

只把現行 boolean false 以來源分支解讀為安全拒絕，仍違反 E3B.3「不得以 boolean 代替 typed proof」；在 boolean adapter 外包一層 typed enum 也不能恢復權威 mutation 分支已丟失的 commit scope，因此不採用。E3B.30A 先提供 close-only typed proof；E3B.30 每日摘要 owner 依賴 E3B.30A 通過後才可開始。此決策不開 Career save/load/restore/publish，`CareerStorageCapability` 維持 `UNSUPPORTED`。

回退時停用新 Career close typed route，既有 public boolean 及 Legacy／Sandbox 分支保留。已確認帳務、book、activity 或 history 前綴不回滾；`UNKNOWN`／部分提交場次保持凍結並退役，不可退回舊 boolean 邏輯繼續收盤。

### Reopen Trigger

若 outcome enum、commit-scope 欄位、reservation ownership、OrderBook/account lock order、Error propagation、close receipt authority 或 Legacy／Sandbox compatibility 有變更，重開本 addendum 與 E3B close contract。此決策不宣稱在途直接 `UserAccount` alias 被封鎖或排空；該邊界留待 E3A／E3C 完整擷取與存讀決策。

## Addendum：E3B.30 Career close-finalization 與每日摘要 history（2026-11-17）

### 狀態與 Context

`ADOPTED`，依 E0-6 已採納的全生涯每日摘要保留與 E3B.30A typed close prerequisite。現有 `StockMarketModel.careerCloseResult` 只保存最近一筆結果；`closeCareerTradingDayFromRoot()` 透過 root→model lifecycle cut 呼叫 model，但 close 會在 `Math.incrementExact(phaseEpoch)` 前先改寫 previous-close/result/phase。`advanceCareerDayAdmitted()` 也在計算新 epoch 前先改寫 day/reset/phase。`CareerIdentityDayOwnerSnapshot` 僅擷取當前或前一日 close result，並不包含每日歷史。E3B.30 因此需要一個 root-owned history owner 與 close-specific finalization failure boundary；不得從 bounded journal 或既有單筆 result 回補歷史。

### Decision

1. **Owner 與來源：**可信 `GameSessionRuntime.createCareer()` 在 root 對外可用、root claim 完成與任何 scheduler startup 前安裝一個 root-owned、綁定 CareerId 與固定 producer identity 的每日摘要 history owner；在同一 root→model cut 實讀並保存 origin coverage-start stamp `(CareerId, generation, day=1, phase=PRE_MARKET, tradingTicksCompleted=0, phaseEpoch, simulationTick)`。不得只由 `simulationTick==0` 推導可信 origin，也不表示所有 Career 全域歷史完整。Owner kind 為 `CAREER_DAILY_CLOSE_SUMMARY`、instance `PRIMARY`、revision 1，能力為 `PRESENT`；summary producer kind 為 `DAILY_CLOSE_SUMMARY`、instance `PRIMARY`。producer sequence 的 last-assigned 與 confirmed high-water 初值皆為 0；每次 reservation 以 `Math.incrementExact(lastAssigned)` 指派，第一筆為 1。安全釋放的 reservation 不回收序號，重試可有 sequence gap；daily summary 仍須按交易日從第 1 日逐日連續且恰好一筆。coverage 只可為 `COMPLETE` 或 `INCOMPLETE`：只有可信新場次在 root 對外可用前安裝時為 COMPLETE；未知來源、不確定發布或來源不一致會 sticky 降為 INCOMPLETE，不能自行升回。raw `createCareerSession()` 不補建 owner、不回推摘要，也不升格其 `UNKNOWN/INCOMPLETE` lineage；全域 `CareerLineage.historyCoverage` 維持 `INCOMPLETE`。Snapshot header 保存 owner/producer identity、CareerId、coverage-start stamp、owner coverage、lastAssignedSequence、confirmedHighWater 與不可變 entries；entries 依 producerSequence 嚴格遞增且 day 從 1 連續。空歷史 high-water 為 0，否則為末筆已確認 sequence，允許小於 lastAssigned。Entry 保存 producerSequence、before/after source stamp 與 model 原始 `CareerCloseSummary(day, referencePrice, hadTrade)`。active PREPARED 或 IN_DOUBT 不可擷取；單次 capture 失敗若 prefix 未受影響，不自動污染 coverage。摘要保留整個 Career；這三欄不代表 GDD 所有盤後回顧內容。
2. **先預留、後撤單：**市場最後一個 logical tick 依現行流程自動把 phase 推進至 `CLOSE_PENDING`，tick 本身不預留或追加摘要。之後 root 僅在本次有效 close command 已驗證 generation、day、phase 與 sticky failure，並持有同一 root→model lifecycle cut 時，先透過綁定 root permit／expected day 的 model-only read-only preflight 取得 `(CareerId, generation, day, phase, tradingTicksCompleted, phaseEpoch, simulationTick)`；只有 `CLOSE_PENDING` 且 1,200 ticks 才可繼續。root 在 model close admission/sweep 與第一筆撤單前 reservation slot 和 checked sequence；不得倒回或改寫 phase transition。reservation 確認後才開始既有 E3B.30A typed close。model 仍是單筆 close result 的唯一權威；成功後同一 lifecycle cut 再取相同來源欄位的 after stamp，要求 CareerId／generation／day／tick 數／simulationTick 不變、phase 為 `CLOSE_PENDING → AFTER_MARKET`，after phaseEpoch 等於 checked `before.phaseEpoch + 1`，且 close summary.day 相同，root 才確認唯一摘要並推進 high-water。每日 entry 保存 before/after stamp、producer sequence 與 model 原始 summary。若 preflight 或 reservation 失敗，可記 `RETRY_REQUIRED` 的條件是本次 model close/sweep、book/account/activity mutation 與 close-finalization 均尚未開始，且 reservation 已確認未建立或已安全釋放；此前安全重試留下的已撤單前綴允許保留。透過綁定同一 preflight/day/epoch/authority 的 model-only seam 寫／回 `RETRY_REQUIRED`，root 不另造權威 close result。無法證明 reservation 清理或資產狀態時設 `IN_DOUBT`。已確認撤單前綴不代表整批零 mutation。
3. **重複 close 與不確定結果：**sticky failure 必須先於 `AFTER_MARKET`／重複 close fast path 檢查。已完成的同日重複 close 只對帳 model result 與已存在摘要並回傳既有結果，不可重複 append。`AFTER_MARKET` 缺摘要、不一致、append 結果未知或 model 已完成但摘要未確認時，設 sticky `IN_DOUBT`、禁止 day advance/capture/scheduler restart，不補錄、不回滾、不重送。
4. **專屬失敗 authority：**close-finalization failure 使用獨立於 `CareerHistoryFailureCell` 的 private-constructor、one-use authority，綁定 root/model/CareerId/generation/day/attempt/thread。root 與 model 先無等待設 sticky latch；root 鎖內只做邏輯停止並 detach exact scheduler handles，離開 root/model 鎖後再盡力 cancel/shutdown，不等待、不做無關 account-alias drain。原始 `Error` 原樣傳播；不承諾重複 VM fatal error 下仍可完成所有清理。
5. **一致發布與擷取：**close 與 next-day transition 都必須先 checked 計算 next phase epoch/day、建立不可失敗的 candidate values，再發布 result/reference/phase/day，避免 overflow 後留下部分狀態。新增 summary owner snapshot 必須在同一 root→model cut 與 `CareerIdentityDayOwnerSnapshot` 的最近 close result 雙向核對：Day 1 未收盤可無結果；`AFTER_MARKET` 對應當日 completed summary；其他允許 capture 的 Day > 1 phase 對應前一日 completed summary；並驗證末筆、high-water 及連續日數。現有 DTO 不改寫成含有它實際未保存的歷史；分開 DTO 仍不等於 all-owner frame。
6. **模式邊界：**Legacy、Sandbox、一般委託、E3B.30A typed cancellation contract 與 UI dispatch 不變。記憶體 owner 不提供 durable checkpoint、save/load、restore、publish 或玩家查詢；Career storage 保持 `UNSUPPORTED`。E3C 與 E4 各自負責 durable continuation 與 gameplay integration。

### Alternatives、Trade-offs 與 Rollback

- 從 bounded journal、最新 `careerCloseResult` 或 UI listener 事後重建每日摘要，無法證明沒有漏日，拒絕。
- 重用 `CareerHistoryFailureCell` 會混入 public-intelligence journal 語義並排空無關 account aliases，拒絕。
- 在 model close 完成後才第一次配置摘要 slot，可能在已撤單與已切換 phase 後無法保存唯一結果；採用 model close admission/sweep 與第一筆撤單前 reservation，但增加一次 root/model 協調與對帳成本。市場最後一個 logical tick 自動進入 `CLOSE_PENDING` 的時序維持不變，並先於 root 接受 close command；安全重試保留已完成撤單前綴，下一次 reservation 使用新序號。
- Rollback 停用新摘要 owner/finalization route；結果不明的場次保持 frozen/incomplete 或退役，不降回可漏記歷史的 close 路徑。已確認帳務、order、activity 與摘要 prefix 不回滾。

### Reopen Trigger 與 Source Gates

若變更摘要來源/欄位、producer identity、coverage、全生涯保留、close result classification、root/model/engine/account lock order、scheduler-stop 保證、跨 generation、或將 memory owner 用於 E3C/E4，重開本決策。Phase 必須先關閉：trusted bootstrap/所有 close 與 day writer 安裝時序；model admission/config/close/advance/capture 與 root start/resume/speed/scheduled callback 對新 latch 的覆蓋；root→model→engine→account 及 scheduler cleanup 無反向等待/外部 callback 證據；E3B.30A 四態與 residual compatibility；新 history owner snapshot 與 identity/day snapshot 的同 cut 雙向對帳。未關閉前 E3B.30 為 `PENDING_SOURCE_GATE`，不得實作或把 E3B.30A 的 P2 residual 宣稱已解決。

## Addendum：E4.4 Career 每日摘要玩家查詢（2026-11-17）

`ADOPTED`，配對 [E3B exact-continuation ADR 的 E4.4 addendum](adr-career-exact-continuation-e3b.md#addendum-e44-career-daily-close-summary-player-query)。此項窄幅重開 E3B.30 原先排除的 Career player query：僅 trusted `NEW_CAREER` 可經 generation-bound formal facade 讀取已確認、完整的每日 `CareerCloseSummary`。查詢只回 `day`、`referencePrice`、`hadTrade` 與 generation；沿用 E3B.30 owner／identity-day same-cut 對帳。收盤中、retry、IN_DOUBT、INCOMPLETE、raw/non-Career、stale 與 preview 不可用；不回空清單或部分 prefix。此投影不擴充摘要來源、不聲稱全 Career continuation 完整或 durable，也不改 E3B.30 owner、交易日流程及 Career storage `UNSUPPORTED` 邊界。

## Addendum：E4.5 Career 玩家限價委託盤後查詢（2026-11-17）

`ADOPTED`，配對 [E3B exact-continuation ADR 的 E4.5 addendum](adr-career-exact-continuation-e3b.md#addendum-e45-career-player-limit-lifecycle-history-query)。僅允許 trusted `NEW_CAREER` 查詢指定已確認收盤日的本人 LIMIT 生命週期事件；回傳不含 owner/raw sequence 的 detached player-safe projection。收盤中、未收盤／未來日、stale、freeze、IN_DOUBT、INCOMPLETE、raw/non-Career 與 preview 均 fail closed。拒單原因使用固定中性文案；LIMIT adjusted price 不代表成交價。此查詢不含 MARKET/FOK/NPC 歷史，不改 E3B.3 owner 或交易行為，也不啟用存檔續玩。

## Addendum：E4.12 Career 收盤後自願 Collapse（2026-11-24）

### 狀態與 Context

`ADOPTED`，依使用者選定 E0-4 選項 A。Career 原型已採納淨資產嚴格低於 NT$100,000 作為 Collapse 門檻；原有 root lifecycle 只有技術上的 `ACTIVE/RETIRED/CLOSED`，無法表示已結束玩法、但仍保留舊 Career 唯讀查詢的狀態。Career save/load 仍為 `UNSUPPORTED`。

### Current State Evidence 與 Constraints

- E2 收盤路徑在 `AFTER_MARKET` 前處理 DAY 委託撤單、資產釋放與 close summary；Collapse 不得自行重跑撤單。
- E4.4 close-summary owner 已可核對收盤結果、交易日、working orders 及未核對 reservation。
- `withRootOwnedSession` 同時服務查詢和變更，不能用一個全域 active guard 封鎖 Collapse 後的唯讀查詢。
- `PlayerAccountSnapshot.toView(price)` 已將可用／凍結現金及持股各計入一次；帳戶與價格須在同一 root→model lifecycle lock 下讀取。
- 不可使用技術 `retire()` 或 `CareerAccountMutationGate` retirement lease 作為 gameplay latch，因其會破壞舊 root 的唯讀查詢。

### Decision

1. 僅在玩家明確呼叫結束命令時檢查門檻。命令只接受可信 Career 的同一 generation、指定當日已完成收盤、phase 為 `AFTER_MARKET`、close summary 已確認且無 working order／未核對 reservation 的狀態。低於門檻後若玩家不呼叫命令，仍可繼續原 Career。
2. 在同一 root-owned command admission 與 root→model lock 範圍內讀取 `capturePlayerAccountFacts()` 及正式 `captureStockSnapshot().price()`，依 `PlayerAccountSnapshot.toView(price)` 計算淨資產。只接受有限、非負淨資產及正且有限的價格；`netAssets < 100000.0` 才符合，等於門檻不符合。缺少來源、估值無效或 close 未確認時，在 latch 前拒絕。
3. `GameSessionRuntime` 保存不可逆、不可變的 terminal gameplay result（CareerId、generation、day、tick、淨資產）；它與 root 技術 lifecycle 分離。相同 Career/day 的重複命令回傳已提交結果，stale generation 拒絕。
4. 結果建立後在同一 admission 原子發布 Collapse latch；停 scheduler、清除 resume 意圖並摘除 handles，再於 root lock 外清理 scheduler。清理錯誤不得把已提交結果回報成未執行。
5. Collapse 後拒絕新 tick、下單、成交、委託撤銷、速度變更、開始 scheduler 與進入下一日；只讀交易、收盤、歷史與研究查詢仍可使用。model／OrderBook mutation admission 必須檢查同一 terminal gameplay state，不能只靠 formal gateway。
6. 新 Career 仍走 `GameSessionRuntime.createCareer(...)`，建立獨立 CareerId/root、NT$10,000,000 初始資金與零持股，不複製舊資產、研究或歷史。此決策不開啟 storage 或原生 UI。

### Alternatives、Trade-offs、Migration 與 Compatibility

- 收盤後自動結束會在玩家尚未選擇前終止 Career，否決。
- 盤中自動觸發會改變 E2 DAY 委託與 close 收尾順序，否決。
- Collapse 是同一場次內不可逆的玩法終止，但不是 root `retire()`／`close()`；唯讀查詢及其他 runtime root 不受影響。舊 Career 資料仍只在目前程序記憶體內，`CareerStorageCapability` 保持 `UNSUPPORTED`。

### Rollback 與 Reopen Trigger

Rollback 可停用 E4.12 結束命令與新 model/root gameplay latch；已提交 Collapse 的 root 不得重新開放或與新 Career 合併。若要改為自動或盤中觸發、改變估值語義、引入隔夜 GTC、改 close/DAY-order 流程、改 root/model lock order 或啟用 durable continuation，必須重開本 addendum。
