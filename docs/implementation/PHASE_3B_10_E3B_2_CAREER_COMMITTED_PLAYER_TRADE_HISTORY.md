# Phase 3B.10 E3B.2：Career 玩家成交歷史與結算結果邊界

## Phase ID 與狀態

`PHASE_3B_10_E3B_2_CAREER_COMMITTED_PLAYER_TRADE_HISTORY` — `DONE_WITH_RESIDUAL_RISK`

## 目標

為新建立的 trusted Career 安裝 model-private、從第一筆成交前開始覆蓋的玩家成交歷史 owner；在 ordinary 與 FOK 成交前預留歷史容量，並把結算例外分類為可證明未提交、已提交但 audit 失敗、或結果不明。結果不明時保留未決 reservation、標記 history incomplete 並凍結 Career。

Career 正式 capture、save、load、restore、publish 與 `CareerStorageCapability` 不在本 Phase 開啟。

## 範圍內

- `GameSessionRuntime.createCareer(...)` 在 model 建立前準備 one-use bootstrap authority；受限 Career model factory／constructor 消耗 authority，並在 `bootstrapOnce()` 前安裝成交歷史 owner。root claim 驗證 exact model 與 Career identity。
- 舊 `StockMarketModel.createCareerSession(...)`、一般 model constructors 及接收外部 model 的 runtime constructors 保持既有行為；其 Career origin／history coverage 維持 `UNKNOWN/INCOMPLETE`，不得回填升格。
- 新增玩家成交歷史 owner v1。Header 欄位固定為：`CareerId`、`producerKind=PLAYER_COMMITTED_TRADE`、`producerInstance=PLAYER_PRIMARY`、`revision=1`、`coverageStartTick`、`lastSequence`、`coverageStatus` 與依 sequence 遞增排列的 immutable entries。
- Entry 欄位固定為：`producerSequence`、原始 `transactionId`、市場 `symbol`、`playerBuyer`、`playerSeller`、`price`、`quantity`、`timestampMillis`、`simulationTick`。`transactionId` 僅作資料參照，不作穩定 identity；玩家同時在買賣兩側時記一筆且兩旗皆為 true。
- Entry 不得包含對手方名稱／ID、live `Order`、`Trader` 或 account alias。保留值須來自已提交 `Transaction` 與其 exact publication tick。
- ordinary fill 在 `settleTrade` 前逐筆預留；FOK 在 execution plan 完整後、initiator 凍結資產與 `settleTrades` 前，為整批玩家成交一次預留。Reservation 狀態為 `PREPARED`、`SETTLED`、`PUBLISHED`、`RELEASED`、`IN_DOUBT`；只有 settlement 可證明未提交時可釋放。
- Settlement outcome：`SUCCESS`、`NOT_COMMITTED`、`COMMITTED_WITH_AUDIT_FAILURE`、`UNKNOWN`。`NOT_COMMITTED` 可安全釋放 reservation；`COMMITTED_WITH_AUDIT_FAILURE` 照實套用 book 成交及已知 publication，標記 coverage incomplete，完成安全 committed-trade freeze；`UNKNOWN` 保留 `IN_DOUBT` reservation，不釋放資產、不回滾、不重送、不發布未知 fill，並在離開 engine lock 後完成 sticky `SETTLEMENT_OUTCOME_UNKNOWN` freeze。
- Unknown outcome uses a separate typed Career error and the existing fixed internal-error player message; it does not claim a trade has committed.
- 已確定提交的普通成交前綴仍照既有順序 publication；未知的當前 fill 不宣稱成功或失敗。
- 以既有 exact `recordTransactionActive → StockMarketModel.addTransaction()` scope 同步發布成交 entry；不以 bounded `TransactionJournal` 或非同步 root listener 作完整歷史 authority。

## 範圍外

- accepted／cancelled／rejected order lifecycle history。
- 其他 E3B owner、全體 continuation frame、Career persistence schema、正式 capture/save/load/restore/publish、E3C durable storage、E4 玩法與原生 UI。
- 擴大現有 player query DTO 或 100 筆交易查詢窗；新增單獨的成交數量上限。128 MiB encoded／256 MiB decoded 僅是全 frame 上限。
- Legacy／Sandbox settlement 或 history 行為重寫。

## 架構決策依據

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)，尤其 E3B.2 addendum。
- [E0 Career day lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md) 的 `SETTLEMENT_OUTCOME_UNKNOWN` addendum。
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)。

## 依賴與現況證據

- E3B.1 已提供 stable `CareerId`、trusted root factory／origin marker 與 generation-independent research identity；history coverage 仍 `INCOMPLETE`。
- `GameSessionRuntime.createCareer()` 現在先建立 `StockMarketModel`；Career model constructor 內會呼叫 `bootstrapOnce()`。新 owner 必須由受限 trusted factory 在 bootstrap 前安裝。
- 成交 settlement 入口是 `OrderBook.commitFillLocked()` 與 FOK batch path。`AccountLedger.settleTradesLocked()` 先計算暫存 state，再寫 account fields，最後 append audit records；因此需在帳戶欄位寫入前後精確分類結果。
- Career committed-trade publication 走 `recordTransactionActive → StockMarketModel.addTransaction()`；existing `TransactionJournal` 有界，無法回補被淘汰的舊成交。
- 現行 FOK Career catch 對任意 `RuntimeException` 會釋放 initiator reservation；本 Phase 必須依 typed outcome 分流。

## 受影響模組、檔案與契約

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：trusted Career factory 與 root claim identity。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：bootstrap owner 安裝、成交 publication、coverage 與 sticky freeze。
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`：ordinary／FOK 預留、settlement outcome 與 reservation 狀態處理。
- `StockMainAction/src/main/java/StockMainAction/model/user/UserAccount.java`、`StockMainAction/src/main/java/StockMainAction/model/account/AccountLedger.java`：typed settlement outcome seam，保留既有 Legacy／Sandbox API 行為。
- `StockMainAction/src/main/java/StockMainAction/model/`：新增 Career 私有成交歷史 owner、immutable entry/header、one-use bootstrap／OrderBook authority 與 typed outcome 所需型別。
- `docs/architecture/adr-career-exact-continuation-e3b.md`、`docs/architecture/adr-career-day-lifecycle-e0.md`、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md` 與本 Phase 文件：更新實際實作狀態及殘餘風險。

## 驗收條件

1. 新 trusted root 的成交歷史 owner 在 `bootstrapOnce()` 前安裝；建立失敗時沿用既有 constructor/root cleanup。舊 Career constructors、factory 與 runtime constructors 不安裝 owner，也不宣稱完整 coverage。
2. Owner header、revision、穩定 identity、sequence 順序及每筆 v1 欄位與本 Phase 完全相符；entry 不保留 counterparty、live domain 或 account alias。
3. Ordinary fill 與 FOK batch 都在 settlement 前預留；owner reservation 不取得 root lock、不取額外等待鎖、不呼叫外部 callback、不執行 I/O，且不改變既有 lock order。
4. Producer sequence 只在 settlement 已確認成功後消耗；exact publication scope 才可把預留 entry 轉為 `PUBLISHED`。容量／sequence 無法預留時，ordinary 拒絕該 fill 並保留既有 committed prefix，FOK 全批不成交。
5. `NOT_COMMITTED` 只用於可證明帳務欄位尚未寫入的路徑；reservation 可釋放。`COMMITTED_WITH_AUDIT_FAILURE` 不解凍或重試，照實 publication 已提交 fill、coverage 設 incomplete 並以安全邊界凍結。`UNKNOWN` 保留未決 reservation，無 release／rollback／retry／虛構成交，並 sticky freeze order、tick 與 day progression。
6. Career storage 保持 `UNSUPPORTED`；本 Phase 不新增 full frame/capture/save/load/restore/publish。Legacy／Sandbox 的既有 settlement 與 output 行為不變；V1/V2 bytes 與既有 player query contract 不變。

## 驗證策略與預期證據

- 依使用者「不要過度驗證」的要求與本次執行約束，不新增或執行測試，不跑 Maven build/compile。
- 以精準 source-order／callsite scan 核對 trusted bootstrap、所有 ordinary/FOK settlement routes、outcome 分支、freeze admission 與 exact publication scope；檢查差異只落在本 Phase 範圍。
- 由獨立 Reviewer 按本 Phase、兩份 ADR、變更差異及 source evidence 審查帳務一致性、鎖序、exception/error handling、Legacy/Sandbox compatibility 與 scope creep。
- 未經動態 fault injection 的 audit append failure、partial field-write failure、capacity／sequence exhaustion、FOK failure 與 Legacy/Sandbox parity 必須標為未驗證，不得以 source inspection 宣稱 runtime PASS。

## 風險

- 錯誤標記 settlement outcome 可能造成已變更帳務被解凍，或把未成交錯記為成交。
- 預留漏掉一條 ordinary/FOK 成交路徑會留下無法修復的 history coverage 缺口。
- bootstrap permit 未綁 exact Career/model/thread 或 cleanup 不完整會錯誤宣稱起點完整。
- engine lock 下引入 root/account lease、等待鎖、callback 或 I/O 會違反既有鎖序並造成死鎖／重入。
- source-only 驗收不能證明 JVM fault window 與 mode parity。

## 回復方式

停用 trusted factory 的新 history owner／capability，並將相關 Career coverage 維持 `INCOMPLETE`、full frame 維持拒絕；不得回填升格舊 Career、解除 unknown freeze、重寫 V1/V2 或恢復既有 bounded journal 作完整歷史來源。

## Open Questions

沒有待產品決定事項。若實作發現無法在不改變已採納 lock order、exact transaction scope 或公開錯誤契約下建立 typed outcome，停止該子路徑並重開相依 ADR；不得由 Implementer 猜測替代契約。

## Implementer Boundary

只修改本 Phase 列出的 trusted Career bootstrap、model-private player committed-trade owner、ordinary/FOK settlement reservation／outcome／freeze 路徑及其 architecture/gap/phase 文件。不得修改 indicator getter 決策、其他交易或玩家 query DTO、任何 UI、E3B 其他 owner、E3C persistence 或 Legacy/Sandbox domain behavior。

## 驗收結果與獨立審查

| AC | 結果 | 證據／限制 |
|---|---|---|
| 1. trusted bootstrap 與舊入口隔離 | PASS（source review） | 新 trusted root 在 bootstrap 前安裝 owner；舊 Career／外部 constructor 不安裝且維持 `UNKNOWN/INCOMPLETE`。未執行 runtime parity。 |
| 2. immutable owner v1 contract | PASS（source review） | Header、entry 欄位、stable sequence 與不保留對手方／mutable alias 均依本 Phase 定義。 |
| 3. settlement 前預留與鎖序 | PASS（source review） | Ordinary/FOK 受限 capability 在 settlement 前預留；Reviewer 確認沒有在 engine lock 下重取 account mutation lease。 |
| 4. sequence、publication、容量拒絕 | PASS（source review） | 確認成功後才推進 sequence，並由 exact transaction scope 發布；capacity exhaustion 未作動態 fault injection。 |
| 5. 三種失敗結果與 freeze | PASS（source review） | Reviewer 指出的例外誤分類 P1 已改為 `UNKNOWN`，只由 typed `NOT_COMMITTED` 釋放；複審確認無未解 P0/P1。partial write/audit failure 未動態注入。 |
| 6. persistence、Legacy/Sandbox 相容邊界 | PASS（source review） | Career storage 仍 `UNSUPPORTED`，未開啟 frame/save/load/restore/publish；舊路徑沿用既有 settlement API。模式動態 parity 未驗證。 |

獨立 Reviewer 對修正後的 UserAccount→AccountLedger、OrderBook ordinary/FOK 結算路徑複審通過；未發現新的 P0/P1。依本 Phase 驗證邊界，未執行 Maven build／compile／tests。剩餘風險為 partial-write、audit append failure、capacity／sequence exhaustion 的動態故障行為，以及 Legacy/Sandbox runtime parity；完整 Career continuation DTO 與 persistence 仍 fail closed。

