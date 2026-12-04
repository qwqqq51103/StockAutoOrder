# Phase 3B.10 E3A.7：Career OrderBook 分析器成交發布能力

## 狀態

`PENDING_ACCEPTANCE`。Architecture Gate 已完成。Model 建構時建立 private-constructor capability，僅注入其 Career OrderBook；Career OrderBook 無有效 capability 時於建立階段、配置 executor 前拒絕。Production compile、窄 source checks 與 whitespace check 通過。Terra Max review 未發現 P0/P1，記錄一項 P2：General `updateVolumeChart()` callback 的例外順序與 Git HEAD 有差異，但大量既存 dirty worktree 使其無法歸屬本 Phase。Runtime receipt/failure 與 Legacy/Sandbox parity 未驗收，故維持此狀態。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_MARKET_ANALYZER_PUBLISH_CAPABILITY`

## Goal

Career OrderBook 在成交已提交後，沿用既有 publication thread、model lifecycle lock 與允許 `RECORD_TRANSACTION` mutation 的 admission receipt，更新 model-owned MarketAnalyzer，不透過一般 `getMarketAnalyzer()` getter。

## In Scope

- `StockMarketModel` 建立一個 final、constructor-bound 的 Career analyzer fill recorder capability；建構子私有，沒有 model getter/setter。
- capability 僅注入 model 自建的 OrderBook；呼叫時核對 fixed Career information route、OrderBook identity 與目前執行緒已持 model lifecycle lock。
- 保留既有 public OrderBook constructor signatures；固定 Career route model 若未帶有效且同 model 的 capability，於配置 executor 前拒絕建立。
- GENERAL／Legacy／Sandbox 的 constructor 語義不變；固定 Career direct OrderBook construction 現必須由 owner model 的 private bootstrap capability 授權。Repository source scan 未找到 `new OrderBook(careerModel)` caller。
- `OrderBook.recordTransactionActive()` 在現有 `model.addTransaction()` 與 retirement/detach checks 後、原 analyzer update 位置呼叫 capability。
- capability 依序呼叫同一 analyzer 的 `addTransaction(price, volume)`、`addPrice(price)`；兩者既有 gameplay mutation guard 繼續驗證有效 admission receipt。
- Career 建立階段缺 capability 時拒絕建立，執行階段缺 capability 時也 fail closed；analyzer 為 null 時保持原本跳過更新的結果。
- GENERAL／Legacy／Sandbox 維持既有 analyzer getter 選擇、null-check 呼叫次序與 executor route；不以此宣稱完整 publication callback/exception 順序相容。
- 更新 E3A.7 ADR 子決策、owner inventory、parent Phase、`gaps.md` 與本 Phase。

## Out of Scope

- 封鎖或改變 `StockMarketModel.getMarketAnalyzer()`；需待所有 Career consumers 盤點和遷移。
- 新增 public model write method、一般 callback setter、重試、吞錯、executor 移動或 lifecycle／engine lock 重新取得。
- 改動 `MarketAnalyzer`、OrderBook 撮合／帳務／settlement、transaction、RNG、tick、callback order、snapshot／restore、Career persistence／publish、Controller／View、UI 或產品數值。
- 新增或執行測試。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：trusted internal analyzer route 與 raw alias boundary。
- `docs/architecture/adr-career-day-lifecycle-e0.md`：committed-fill authority、publication order、model lifecycle／receipt 與 lock contract。

## Dependencies

- 上一 child Phase `PHASE_3B_10_E3A_7_CAREER_NPC_MARKET_ANALYZER_READ_BOUNDARY` 已將三類 NPC actor reads 改走 primitive model methods；public getter 仍開放。
- Career analyzer `addTransaction/addPrice` 已綁定 model mutation guard；它們各自確認 lifecycle lock 與允許 `RECORD_TRANSACTION` mutation 的有效 admission receipt。
- Career OrderBook 成交發布在 engine lock 外、原 thread inline 執行；GENERAL／Legacy／Sandbox 使用既有 publication executor。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- 本 Phase 文件

## Acceptance Criteria

1. Career 成交在原位置、原 thread、允許 `RECORD_TRANSACTION` mutation 的有效 admission receipt 下，仍先更新 transaction history 再更新 price history。
2. Career 分支不呼叫 `model.getMarketAnalyzer()`；缺少/錯誤 owner capability 會 fail closed，不回退一般 getter。
3. capability 無 public model getter/setter 或一般取得路徑；只能由 StockMarketModel private construction 注入該模型所擁有的 OrderBook，呼叫時驗證 book identity 與 fixed Career route。
4. 既有 public OrderBook constructors 在 fixed Career model 無有效 capability 時，配置 executor 前拒絕；GENERAL constructors 保持可用。
5. capability 不取得 lifecycle／engine lock；不擴大 receipt purpose，也不重複執行 receipt guard。底層兩個 analyzer mutators 各自維持原 guard。
6. analyzer null 時原路徑的 no-op 保留；Legacy／Sandbox 保留原 getter 選擇、覆寫語義、null-check 呼叫次序及 executor route。完整 callback exception order 未驗證，依 Compatibility/Risks 的 P2 follow-up 處理。
7. Career 權威 transaction/analyzer recording 的 RuntimeException／Error 仍交給原外層 failure/freeze boundary；不重試、不吞掉。Career volume-chart observer 的 RuntimeException 仍由既有局部 handler 記錄並繼續；本 Phase 不移動 observer callback。此 AC 不宣稱所有 observer 失敗都會凍結交易。
8. 本 Phase 不封 `getMarketAnalyzer()`、不宣告 Gate A/B、Career persistence／startup 或 E4 完成。

## Compatibility

- 所有既有 public constructor signatures 保留；新增的 capability-bearing overload 只供 owner model bootstrap 使用。
- 既有非 Career constructor、getter/null check 與 executor route 由 source scan 確認保留；本 Phase 沒有動態驗證其完整 callback exception order。呼叫端以 Career model 建立獨立 OrderBook 的既有 constructor 現會於 executor 建立前拒絕；目前 repository 未找到此類呼叫。若外部整合確有此用法，必須改走 model-owned Career OrderBook，不能複製 capability。
- Terra Max Reviewer 發現目前 dirty `OrderBook` 中，General `updateVolumeChart()` 位於 recording catch 外；與 Git HEAD 相比，該 callback 拋 `RuntimeException` 時可能跳過當筆 listener 與同批後續 fill publication，recording 失敗時目前仍可能執行 chart callback。來源差異無法歸屬本 Phase；這是獨立 General/Sandbox compatibility follow-up，本 Phase 不改 callback order。

## Test Strategy

- 依使用者「不要過度驗證」與 Phase 限制，不新增或執行測試。
- 執行 production compile、限定兩個 source 的窄 callsite/capability scan、scoped whitespace check 與獨立 review。
- 不做成交 runtime、lock/race、failure injection 或 Legacy／Sandbox dynamic parity；Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- Career branch 只由私有保存的 capability 更新 analyzer；唯一呼叫點為既有 `recordTransactionActive()`。
- 新 capability owner／book identity 與 lock checks 可定位；既有兩個 analyzer mutation guards 保持啟用。
- GENERAL／Legacy／Sandbox 的 getter/null check/executor route 保持 source-level 路徑；callback exception order 的歸屬與動態 parity 另列 residual risk。
- production compile、窄 source scans、review 結果與未驗證事項列入 Acceptance Evidence。

## Risks

- capability 若被取得、轉傳或注入錯誤 OrderBook，會建立額外的 analyzer mutation authority；因此不提供一般 getter/setter，且每次驗證目前 book identity。
- 線性化、鎖序或異常傳播若改變，可能在交易已提交後造成分析器不同步；不得改動原外層 freeze boundary。
- P2（Terra Max review）：目前 dirty General `updateVolumeChart()` 路徑相對 Git HEAD 的 callback exception ordering 差異無法歸屬本 Phase；後續需獨立確認並處理 Legacy/Sandbox parity。
- 靜態編譯不證明交易 receipt 與 publication race runtime 正確。

## Rollback

回復 OrderBook Career capability branch、OrderBook constructor injection、StockMarketModel capability creation 與本 Phase 文件；保留原 getter 寫入路徑作相容回退。若回退，`getMarketAnalyzer()` 必須仍標記為 open，Career launch/persistence gate 不變。

## Open Questions

- 無新產品選擇。若要拒絕 public getter，仍須先遷移 Controller／snapshot 與所有其他 Career consumers，並另立 Phase 驗收完整 raw alias closure。

## Implementer Boundary

只修改上列兩個 production source 與列出的 Phase／架構文件。不得修改 `MarketAnalyzer`、撮合／帳務、Controller／View、snapshot／restore、測試來源或 UI。

## Acceptance Evidence（2026-11-12）

- **AC 1 — Source PASS：**Career branch 在 `model.addTransaction()` 及 retirement check 後依序呼叫 recorder；recorder 依序更新 transaction history 與 price history。
- **AC 2 — Source PASS：**Career writer branch 不呼叫 public getter；缺 capability 不回退該 getter。
- **AC 3 — Source PASS：**capability 私有建構、沒有 public 取得器，只由 owner bootstrap 注入，且呼叫時核對 fixed route 與 book identity。
- **AC 4 — Source PASS：**固定 Career model 使用舊 constructors 且無有效 capability 時，在 publication executor 初始化前拒絕。
- **AC 5 — Source PASS：**capability 不取得 lifecycle／engine lock，不增加 receipt guard；兩個 analyzer mutators 保留各自原本的 mutation guard。
- **AC 6 — Source PASS：**analyzer null 時 no-op；GENERAL／Legacy／Sandbox 的 getter、null check 與 executor route 保留。動態 callback exception order 未驗證，且 General route 的差異列為獨立 P2 follow-up。
- **AC 7 — Source PASS（限權威 recording）：**Career transaction/analyzer recording 的 RuntimeException／Error 仍經原外層 catch/freeze boundary；Career chart observer RuntimeException 由既有局部 handler 處理並繼續。本 Phase 未搬動 callback。
- **AC 8 — PASS（scope）：**public getter、Gate A/B、Career persistence/startup 與 E4 均未宣告完成。
- **Verification：**`mvn -q -DskipTests compile` 通過；限定 source scan 確認 constructor injection、pre-executor reject 及 Career/General 分支；`git diff --check` exit 0，只有 LF→CRLF 工作樹警告。
- **Review：**Terra Max 獨立複審未發現 P0/P1，記錄一項無法歸屬本 Phase 的 General callback-order P2，已於 Compatibility/Risks 限縮 source-level claim。未執行測試、test-source compilation、receipt/lifecycle runtime、failure injection 或 Legacy/Sandbox executor parity；Phase 維持 `PENDING_ACCEPTANCE`。
