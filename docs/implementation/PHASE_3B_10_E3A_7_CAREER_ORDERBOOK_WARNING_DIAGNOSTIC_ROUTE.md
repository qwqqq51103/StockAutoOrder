# Phase 3B.10 E3A.7：Career OrderBook 警告診斷路由

## 狀態

`PENDING_ACCEPTANCE`。14 個 OrderBook warning producers 已改走固定 instance route，Career 使用私有 bounded sink，GENERAL 使用原共用非同步 logger 的 lazy holder。Production compile、source check 與 Terra Max 獨立 review 已完成，沒有 P0/P1，並記錄一項 P2 初始化時機風險；未執行測試，執行期相容、競爭、溢位與 append-failure 行為仍待驗收。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_WARNING_DIAGNOSTIC_ROUTE`

## Goal

Career `OrderBook` 的內部警告不得進入全域 `MarketLogger`、console、一般檔案或 listener；Legacy/Sandbox/null-model 保留原本共用非同步警告路徑。

## In Scope

- `OrderBook` 的 13 個 `safeLog` callsites 與 1 個直接 `LOGGER.warn`。
- 使用 final model 的 constructor-fixed `isCareerInformationRestricted()` 決定診斷路由；null model 保持 GENERAL。
- Career 私有 256-entry warning sink，只保存 sequence/category/message，允許四個既有 ORDER category，欄位上限 category 64、message 512 字元。
- `tryLock` 無等待寫入；競爭、滿載、欄位無效、sequence exhaustion 或可恢復寫入失敗時標 incomplete 並 drop，不截斷、不 fallback。
- GENERAL 共用 `AsyncMarketLogger(1024)` 搬至 lazy holder，保留警告 level、category、message 及 queue 行為。
- 更新 E3A.7 ADR、Career owner inventory、gaps 與本 Phase 證據。

## Out of Scope

- 改變撮合、委託、撤單、結算、帳務、成交價格、失敗結果或 callback/EDT 順序。
- 其他 actor/model logger、ModelListener、raw aliases、Career Controller 啟動、存檔/讀檔/恢復、E3B/E3C、E4、UI。
- 提供 warning query、檔案輸出、序列化或一般 listener。
- `OrderSubmissionResult.failureReason` 的獨立 safe-error 資料流；該路徑只由靜態呼叫鏈發現，尚未證明可於 Career 觸發敏感洩漏。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：已採納第七項玩家可見日誌規則與本 Phase 的 OrderBook 私有診斷決策。Career 使用 book-private sink，model 透過其持有的 OrderBook 間接擁有診斷；不新增跨 package writer/token/API。
- `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`：E3A.7 只是 E3 Gate A 的一個子切片，不代表 Career persistence 或 playable loop 完成。

## Dependencies

- `OrderBook` 已保存 final `StockMarketModel model`。
- `StockMarketModel.isCareerInformationRestricted()` 依建構時固定的 route 判斷，且為 final。
- Career E3A.7 第七項已核准：玩家日誌只可顯示核准的公開事實、玩家本人委託/成交與安全錯誤結果；敏感診斷留在可信內部路徑。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`：private warning route, bounded sink, lazy GENERAL async logger holder。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件。

## Acceptance Criteria

1. 14 個 warnings 全部經由單一 private instance writer；Career route 使用 model 固定資訊 route，null model 保持 GENERAL。
2. Career 不初始化或觸及 `AsyncMarketLogger`／`MarketLogger`，不使用 listener、console 或一般檔案；sink 不提供讀取 API，不保存 Throwable、model、order、actor 或 callback reference。
3. Career sink 僅接受四個既有 ORDER categories、64/512 字元欄位限制及 256 筆容量。競爭、無效欄位、容量/sequence exhaustion 或可恢復 append failure 只標 incomplete/drop；`VirtualMachineError`、`ThreadDeath` 傳播。
4. GENERAL/null-model 路徑仍共用同一 `AsyncMarketLogger(1024)`，保留原 warn category/message/非同步行為；logger 初始化延至首次 GENERAL/null-model warning。
5. 不改變委託、資金、持股、撮合、成交、價格、錯誤結果、callback 順序或 EDT 排程；不宣稱 `failureReason` safe-error 路徑已封閉。
6. 本 Phase 不宣告 E3A.7 Gate A/B、Career 存讀/恢復或 E4 playable loop 完成。

## Test Strategy

- 依使用者要求，不新增或執行測試。
- 執行 Maven production compile 與範圍內 source/diff check；不啟動 UI、模擬或全套測試。
- Runtime logger parity、Career 隱私、`tryLock` contention、buffer full、append failure 尚無動態證據，必須保留為未驗證事項。

## Expected Evidence

- 編譯成功。
- Source check 顯示 13 個 `safeLog` callsites 加 1 個直接 warning 均已路由，無 eager static `AsyncMarketLogger`；Career 分支不取用 General logger holder。
- General/null-model 仍指向單一容量 1024 的 async logger，訊息和 category 逐處保留。
- Diff 不包含撮合、結算與帳務行為修改；獨立 Reviewer 未發現未解 P0/P1。

## Implementation Evidence

- `mvn -q -DskipTests compile` exit 0。
- Source check: 15 個 `safeLog(` references（14 producers 加 method declaration）、0 個直接 `LOGGER.warn`、1 個 `AsyncMarketLogger(1024)` instantiation，且該 instantiation 只位於 lazy holder。Scoped `git diff --check` exit 0；Git 對既有 LF/CRLF profile 發出提示，沒有 whitespace error。
- Terra Max 獨立 Reviewer 未發現 P0/P1，另記錄一項 P2 初始化時機風險。Review 限制：`OrderBook.java` 相對 Git HEAD 有大量較早 dirty changes（review 當時約 1004 additions/57 deletions）；HEAD 中有 11 個 warning callsites，另 3 個是在本次開始前已 dirty 的工作樹來源。Reviewer 只比對目前內容、Phase scope 與 HEAD，未能獨立重建這 3 個 callsites 的完整 pre-slice 原文。本次開始前 Git status 已顯示該檔有既有修改；不把全檔差異歸因本 Phase。
- Reviewer 補充一項 P2：若 GENERAL 的第一個 warning 在持有 `engineLock` 時發生，而且 AsyncMarketLogger holder 與 `MarketLogger` singleton 都未初始化，呼叫會同步嘗試建立日誌檔案；慢速檔案系統可能延長撮合鎖持有時間。若 singleton 已存在，仍會同步建立 logger worker，但不會再碰檔案。只記錄為已知相容性/效能殘餘；未改初始化決策，也未測量阻塞時間。
- 非致命 logger-holder 初始化失敗沒有 fault injection 證據；若在 post-commit callback 第一次觸發，可能中斷後續 callback。未發現專案啟用阻止 thread start 的政策，此條件與交易非干擾仍未驗證。
- 未新增或執行測試。Career privacy/parity、tryLock contention、buffer capacity、append failure 與交易非干擾未經動態驗證，因此保留 `PENDING_ACCEPTANCE`。

## Risks

- General logger worker 的啟動時機由 class initialization 移至首次 GENERAL/null-model warning；呼叫之前觀察全域 logger 初始化的舊程式可能感受到差異。
- 若首次 GENERAL warning 發生在 `engineLock` 內，且 async holder 與 `MarketLogger` singleton 都尚未初始化，logger 會同步嘗試檔案初始化，可能延長該鎖持有時間；此 P2 未經 runtime 量測。若只有 holder 未初始化，建立 worker 仍同步發生。logger thread 建立失敗的 post-commit callback 影響亦未驗證。改為建構期或預熱初始化需要另開 ADR。
- Career buffer 使用 tryLock；競爭時會丟棄診斷並標 incomplete。記錄不耐久且不可由玩法查詢。
- `OrderSubmissionResult.failureReason` 可能直接帶出 `RuntimeException.getMessage()`；其向 formal command 的文字路由不在本 Phase 範圍。

## Rollback

一併回退 OrderBook private warning route、Career sink、General lazy holder 與本 Phase 文件更新。回退後將 OrderBook Career diagnostics 標回未封閉，Career 啟動/persistence 繼續 fail closed；不得退回全域輸出卻宣稱 Rule 7 已完成。

## Open Questions

- 無新增產品數值或 gameplay 決策。
- `failureReason` exception-text route 是後續獨立 safe-error review，尚無 runtime 證據證明 Career 可觸發資訊外洩。

## Implementer Boundary

- 只處理 OrderBook 14 個警告的路由與必要文件；不改 warning 之外的交易控制流程。
- 保留工作樹中所有既有修改；`OrderBook.java`、`gaps.md`、ADR 和 owner inventory 在本 Phase 前已有修改，不把整份差異歸因於本 Phase。
