# Phase 3B.10 E3A.7 Gate A：Career MainForce MarketLogger route

## 狀態

`PENDING_ACCEPTANCE`。66 個 MainForce `MarketLogger` 呼叫已接至 actor-instance facade；Career 走 model 私有 text sink，Legacy／Sandbox 保留 singleton API。Production compile 與 source/diff checks 通過；未新增或執行測試，因此 runtime logger parity 與 Career overflow behavior 尚未驗收。此 Phase 不驗收前一子 Phase，也不代表 E3A.7 Gate A／B 或 Career launch 完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_MARKET_LOGGER_ROUTE`

## Goal

Career MainForce 的 66 個 `MarketLogger` 呼叫依 model 私有 route 寫入 Career bounded internal diagnostics，不得進一般 logger／listener／console／檔案。Legacy／Sandbox 保持既有 MarketLogger API、參數與輸出行為。

## In Scope

- `MainForceStrategyWithOrderBook` 全部 66 個 `MarketLogger` 呼叫；保留現有呼叫點與訊息運算，藉 instance-bound routing facade 集中分流。
- 新增 model-owned、Career-only、不可 query 的 MainForce text diagnostic sink，與既有 decision-factor sink 分開且各自最多 256 筆；category/message 必須符合固定長度上限，超限拒收並記錄 incomplete/drop，不截字、不 fallback。
- 使用同一 `StockMarketModel` 的 constructor-fixed `MainForceDiagnosticRoute`；producer identity 必須是該 model 的 `mainForce`。
- Legacy／Sandbox／無 model 的舊建構路徑沿用原 `MarketLogger` singleton 方法；唯一 `debugThrottled` 的 category、key、interval 及一般場次呼叫方法保持不變。
- 更新 E3A.7 ADR、owner inventory、Gaps 與此 Phase 的 implementation evidence。

## Out of Scope

- `LogicAudit`、DecisionFactorLogger 前一 Phase 的 runtime acceptance、其他 actor/model/OrderBook log、ModelListener、logger class 本身、UI／Controller、策略與交易行為、Career launch／save／restore／publish。
- Career buffer 的對外 query、檔案或序列化出口。

## Architecture Decision Reference

- 已採納 `docs/architecture/adr-career-information-boundary-e3a7.md` 的 diagnostics、compatibility、migration 決策。
- 沿用 constructor-fixed `MainForceDiagnosticRoute`；不新增產品或持久化決策。

## Dependencies

- 前置：model constructor 已固定 Career/general route；MainForce 由 model 注入同一個 model。
- 前一 MainForce decision-factor Phase 目前仍為 `PENDING_ACCEPTANCE`。此 Phase 可沿用其 source contract 接續，但不得替前一 Phase 或 E3A.7 宣告驗收。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java`：66 個 MarketLogger 呼叫與 instance-bound facade。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：typed writer、分流及 Career private bounded text sink。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件。

## Acceptance Criteria

1. MainForce 不再直接呼叫一般 `MarketLogger`；只有 model-null legacy compatibility route 可使用原 singleton，且 Career production constructor 會注入其 exact model。
2. Career 66 個呼叫只寫入 model 私有 sink；不呼叫 `MarketLogger`、全域 throttle map、listener、console 或一般檔案，沒有 fallback。
3. route 只依 private constructor 固定的初始 `SessionOrigin` 分流；producer identity 為 model 的 MainForce，不讀 mutable `sessionOrigin`、全域目前場次或 UI mode。
4. Legacy／Sandbox 維持原 logger method overload、level、category、rendered message、呼叫位置與順序；`debugThrottled` 保留 `STRATEGY_FALLBACK`／`main-force`／60,000 ms。
5. Career sink 只儲存 detached category/message/tick/sequence scalar 與 bounded text，容量 256；滿載、超限或非致命 append failure 標 incomplete/drop，不截字、不 fallback、不影響玩法。`VirtualMachineError` 與 `ThreadDeath` 照常傳遞，不保證 fatal error 後 tick 繼續。
6. 不改交易、撮合、帳務、RNG、Strategy、Controller、ModelListener、其他 logger source 或 UI。
7. 其餘診斷出口、Gate A／B 與 Career launch/persistence 仍明確標示未完成。

## Test Strategy

- 不新增或執行測試；依使用者避免過度驗證與全域規範，只執行 `mvn -q -DskipTests compile`、呼叫數/API parity/source checks 與 `git diff --check`。
- 確認所有 66 個 callsites 都由 instance facade 接住，Career 不使用一般 MarketLogger/throttle，非 Career 完整保留原 overload 與唯一 throttle 參數。
- 無動態 logger 行為證據時，Phase 維持 `PENDING_ACCEPTANCE`；compile 不取代 Legacy/Sandbox runtime parity 或 Career sink overflow 驗收。

## Expected Evidence

- 建構路徑確認 Career MainForce 一律帶入同一 model；constructor-fixed route 與 producer identity guard 定位。
- 前後 method/count 對照，證明 66 個呼叫皆經 facade、非 Career 參數與節流設定未改。
- Career private text sink bounds、overflow/failure route 與無一般輸出 fallback source evidence。
- compile、scoped diff check 與獨立 Reviewer 結果；未執行的 dynamic checks 明列。

## Implementation Evidence

- 66 個既有 MainForce `logger.*` 呼叫點與訊息運算保留，現在由 instance-bound `MainForceMarketLogger` facade 接收；該 facade 使用 MainForce 建構時注入的 model，不查詢全域目前場次。
- model 使用 constructor-fixed route；GENERAL 仍呼叫既有 singleton 的相同 API。唯一 `debugThrottled` 保留 category `STRATEGY_FALLBACK`、key `main-force`、interval 60,000 ms。Career 不呼叫一般 MarketLogger 或 global throttle，而寫入獨立 model-owned text sink。
- Career text sink 每 model 最多 256 筆，category 上限 64 字、message 上限 512 字；超限／滿載拒收並標 incomplete。非致命 append failure 收斂成 incomplete，`VirtualMachineError`／`ThreadDeath` 仍傳遞。Career text sink 與 decision-factor sink 分開，合計上限 512 診斷記錄。
- `mvn -q -DskipTests compile` 通過；source check 確認 66 個 facade callsites、唯一節流參數及 Career writer 不呼叫一般 sink；`git diff --check` 通過（若顯示 CRLF 提示，保留來源檔原換行）。
- 未新增或執行測試。Legacy／Sandbox 實際 method parity、Career buffer append／overflow 與非致命錯誤注入未做動態驗證；不以 compile 代替行為證據。
- `StockMarketModel.java` 與 `MainForceStrategyWithOrderBook.java` 均有大量既有 dirty changes；Git HEAD 無法還原完整 pre-slice 基線，本記錄僅涵蓋目前來源中的這 66 個 facade callsites 與新增 route。

## Follow-up correction — lazy singleton resolution (2026-11-12)

A later source audit found MainForceStrategyWithOrderBook still eagerly initialized MarketLogger through a static field even though producer output used the model route. The field is now a lazy accessor used only by the no-model GENERAL compatibility helper; Career/model-owned routes do not initialize the singleton from class loading. After correction, the Maven compile command returned BUILD SUCCESS; a subsequent verbose invocation reported “Nothing to compile,” so the exact current source was also compiled directly with `javac -encoding UTF-8 -proc:none -classpath target/classes` into a temporary directory. Source checks confirmed 66 facade callsites and singleton access only through the no-model GENERAL helper. Independent Reviewer re-review found no P0–P3 and cleared the prior compile-structure finding. Runtime parity remains unverified, so the Phase stays PENDING_ACCEPTANCE.

## Risks

- `decisionLog.toString()`、exception message／stack text、委託 ID、價格及數量可能超過上限；必須拒收並標 incomplete，禁止截斷後誤認完整。
- Career 不可呼叫全域 `MarketLogger` throttle，避免跨 session/global wall-clock side effect；內部 sink 可逐次記錄直到有界容量，接受 overflow/incomplete。
- 既有 `StockMarketModel.java` 與 `MainForceStrategyWithOrderBook.java` 包含大量使用者 dirty changes；Git HEAD 無法還原完整切片前基線。

## Rollback

一起回退 MainForce facade、model writer/sink 與本 Phase 文件更新；將 MainForce MarketLogger outlet 重新標為未封閉，Career launch/persistence 維持 gated，不可恢復一般 logger 後宣稱已隔離。

## Open Questions

- 無新增產品選擇。source audit 已確認 Career MainForce 由 model 注入且無 setter；若實作發現生產 Career 存在 null-model MainForce，停止該路徑並回報，不以 global lookup 猜場次。

## Implementer Boundary

- 僅修改上述兩個 production 類別及列明架構／進度文件；保留其他 dirty changes。
- 不改 `MarketLogger`／`LogicAudit` 本體、其他 producer、UI、交易玩法、Career 啟動與存讀。
- 非致命 sink failure 必須收斂為 incomplete/drop；fatal error 照常傳遞。若必須變更 approved boundary 或交易語義，停止並重新走 Architecture Gate。
