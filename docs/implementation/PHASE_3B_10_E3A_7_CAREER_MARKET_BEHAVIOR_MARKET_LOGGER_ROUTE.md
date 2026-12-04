# Phase 3B.10 E3A.7 Gate A：Career MarketBehavior MarketLogger route

## 狀態

`PENDING_ACCEPTANCE`。92 個 `MarketBehavior` 一般 `MarketLogger` 呼叫已改走 actor-instance facade；Career constructor 初始帳戶訊息在 roster 登錄前依 final injected-model owner 路由至 private sink。Production compile 與來源盤點通過，未執行測試；動態相容、buffer overflow 與 append failure 行為尚未驗收。其他 actor 靜態 logger、OrderBook async logger、ModelListener、raw aliases、Gate A／B 與 Career launch 仍未完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MARKET_BEHAVIOR_MARKET_LOGGER_ROUTE`

## Goal

將 `MarketBehavior` 的一般診斷依 constructor 注入的 model owner 路由：Career 僅寫入該 model 的 private bounded sink；Legacy／Sandbox 保留原 MarketLogger singleton overload 與呼叫參數。

## In Scope

- `MarketBehavior.java` 92 個 model-owned `logger.*` producers，涵蓋 debug 44、info 15、warn 9、error 24。
- 移除 eager static `MarketLogger.getInstance()` 欄位，改為 actor-instance facade；GENERAL singleton 只在一般場次輸出時懶載入。
- 在 `StockMarketModel.java` 增加 MarketBehavior writer 與獨立 Career private bounded sink。
- constructor 初始帳戶訊息在 actor 加入 `marketMakers` roster 前送出；此 Phase 以 `MarketBehavior` 的 final constructor-injected model identity 驗證 owner，因此不必先註冊 roster。Career 私有 sink 不提供讀取 API；此診斷路徑不是 actor registration 或公開資訊授權。
- 更新 E3A.7 ADR、owner inventory、Gaps、母 Phase 與本 Phase evidence。

## Out of Scope

- MainForce、其他 actor、OrderBook asynchronous logger、`MarketLogger` class、`ModelListener`、raw aliases、UI／Controller、交易玩法、Career launch／save／restore／publish。
- 不變更既有 MarketBehavior LogicAudit 的 roster identity guard；不宣稱其他 actor 的 eager static logger 已移除。

## Architecture Decision Reference

- 沿用已核准 `docs/architecture/adr-career-information-boundary-e3a7.md` 的 constructor-fixed diagnostic route、model-owned private bounded sinks、無 general fallback 與 Legacy／Sandbox 相容原則。
- 本 Phase 不增加玩家可見資訊、產品規則或 session boundary。

## Dependencies

- `StockMarketModel` 已有由初始 `SessionOrigin` 決定的 final diagnostic route 與 private Career buffers。
- `MarketBehavior` LogicAudit 子 Phase 已有 model writer 及 roster identity check；一般 MarketLogger constructor 日誌發生在 roster 登錄前，不能直接共用該 roster-only 接受條件。
- 正式 production construction 位於 `StockMarketModel.initializeMarketMakers()`；`MarketBehavior` 的 public constructors 仍可被獨立呼叫，model 為 null 時須保留既有 GENERAL logger fallback。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/MarketBehavior.java`：92 producers、final owner reference、instance facade。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：owner-checked writer、Career private buffer。
- `docs/architecture/adr-career-information-boundary-e3a7.md`、`career-continuation-owner-inventory.md`、`gaps.md`、母 Phase 與本 Phase。
- General logger level、overload、message/category、call order 維持原意；Career diagnostics 不成為一般 query、listener、file、console 或 UI 輸出。

## Acceptance Criteria

1. 92 個 producer 全由 actor-instance facade route；Career producer 不送一般 logger、file、console、listener 或 UI。
2. 非 null model route 綁定該 actor 建構時注入的同一 model identity；不讀 global current model、thread-local、mutable UI mode。Constructor 初始訊息在 roster 註冊前仍能進該 model 的 Career sink，且不放寬或修改 LogicAudit roster guard。
3. GENERAL／Legacy／Sandbox 保留 44 debug、15 info、9 warn、24 error 的 MarketLogger overload、訊息／category 與同步呼叫順序。Career route 不調用一般 singleton，也不對一般 logger fallback。
4. Career sink 是獨立、private、model-lifetime、無讀取 API，容量 256；category 最長 64 字、message 最長 512 字。滿載／超限拒收並標 incomplete/drop，不截斷；non-fatal append failure 標 incomplete/drop；`VirtualMachineError`／`ThreadDeath` 照常傳遞。
5. MarketBehavior 不再因 eager static singleton 欄位初始化全域 logger。其他 actor 現有 static logger 仍可能初始化全域基礎設施，必須列為後續 actor logger 工作。
6. 不修改交易、帳戶、撮合、MarketBehavior LogicAudit、其他 actors、OrderBook async logger、ModelListener、UI、Career persistence／launch；文件明示 Gate A／B 未完成。

## Test Strategy

- 不新增或執行測試，依使用者避免過度驗證的要求，只做 production compile、92 producer／route source count、constructor-before-roster owner check、eager singleton source check 與 scoped `git diff --check`。
- 未做動態 Legacy／Sandbox parity、Career overflow、append failure 與 runtime privacy 驗證時，Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- 92 個 callsites 對應 instance facade，方法數量與 level 分布保持一致。
- General singleton 只存在於 GENERAL/null-model 分支；Career 以 final injected owner identity 路由。
- Private buffer 上限、輸入拒收、fatal propagation、compile、scoped diff check 與 Reviewer 結果。

## Risks

- Constructor 會在 roster 登錄前記錄初始現金／持股；writer 以 actor 注入的 model identity 驗證 owner，而不是 roster membership。因 sink 私有且有界，未註冊 actor 無法讀取或改變市場狀態，但仍可能消耗該 model 的 diagnostics 容量。
- `StringWriter` stack trace 轉成的 message 可能超過 512 字，Career 會拒收並標 incomplete；Legacy／Sandbox 維持原 logger 行為。
- `MarketBehavior` logs 在 tick 熱路徑可能很頻繁，Career buffer 可滿載；overflow 不改變交易結果，但本 Phase 不驗證動態保留量。
- 其他 actor 的 eager static logger 仍可能使 Career 初始化全域 log writer；本 Phase 只移除 MarketBehavior 自身的 eager singleton 欄位。
- `StockMarketModel.java` 與 `MarketBehavior.java` 均含大量既存 dirty changes；Git HEAD 無法單獨重建完整切片前基線。

## Rollback

一併回退 MarketBehavior facade、model writer／buffer 與本 Phase 文件更新；Career launch／persistence 繼續維持 gated。

## Open Questions

- 無新增產品選擇。若未來要讓一般 consumer 讀取或持久化 MarketBehavior diagnostics，必須另開資料授權、保留期限與 continuation 決策；private sink 目前沒有 read route。

## Implementer Boundary

- 僅修改 `MarketBehavior.java`、`StockMarketModel.java` 與列出的 E3A.7 文件；保留其他 dirty changes。
- 不修改 logger class、MainForce／其他 actor、OrderBook、UI／Controller、交易玩法或 Career launch／persistence。

## Implementation Evidence (2026-11-12)

- 92 個 `MarketBehavior.logger.*` producers 經 instance facade；來源分布為 debug 44、info 15、warn 9、error 24。一般場次由 model GENERAL 分支使用同一 `MarketLogger` singleton overload；null-model actor 保留既有 logger fallback。
- `MarketBehavior.model` 固定為 constructor-injected owner。Career model writer 檢查 `producer.isBoundToModel(this)`，不依賴 `marketMakers` roster，故 constructor 的初始帳戶訊息可於 `marketMakers.add(mm)` 前寫入該 model private sink。此規則不改變既有 `recordMarketBehaviorLogicAudit` roster identity guard。
- Career sink 獨立、private、無 read API，容量 256、category 64 字、message 512 字；超限／滿載拒收並標記 incomplete/drop，不截斷或 fallback。Fatal `VirtualMachineError`／`ThreadDeath` 照常傳遞。
- `MarketBehavior` 不再有 eager static `MarketLogger.getInstance()` 欄位。仍有其他 actor static fields 可能初始化全域 logger，此處未擴大修改。
- `mvn -q -DskipTests compile` 通過；source scan 顯示 92 個 facade callsites 與預期 level 分布；constructor source order 已核對；未新增或執行測試。動態 General parity、Career constructor route、overflow、append failure 與 runtime privacy 未驗證。
- Independent Reviewer 完成 full-phase review，No findings、無未解 P0–P3。本 Phase 維持 `PENDING_ACCEPTANCE`，因未做動態相容／overflow／append failure 驗收；不代表 E3A.7 Gate A/B 或 Career launch 完成。
