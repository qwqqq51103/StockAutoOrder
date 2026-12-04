# Phase 3B.10 E3A.7 Gate A：Career PersonalAI MarketLogger route

## 狀態

`PENDING_ACCEPTANCE`。`PersonalAI` 自身有 7 個一般 MarketLogger producers：info 6、warn 1，均為 `(String, category)` overload。它繼承自 `RetailInvestorAI`；RetailInvestorAI superclass 的 initial-cash producer 已由獨立 RetailInvestorAI Phase source-routed；該父類 route 的 dynamic acceptance 仍 pending，本 Phase 不宣稱整個繼承鏈已驗收。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_PERSONAL_AI_MARKET_LOGGER_ROUTE`

## Goal

只將 `PersonalAI` 自身 7 個 MarketLogger producers 依 constructor 初始注入的 model owner 路由：Career 使用該 model 的 private bounded sink；Legacy／Sandbox 保留原 singleton overload 與呼叫參數。

## In Scope

- `PersonalAI.java` 自身 7 個 `logger.*` producers：info 6、warn 1，全部使用字串 overload，category 為 `PERSONAL_AI`。
- 移除 `PersonalAI` 自身 eager static `MarketLogger` 欄位，改為 actor-instance facade；GENERAL route 才懶載入 singleton。
- 在 `StockMarketModel.java` 增加 PersonalAI model writer 與獨立 Career private bounded sink。
- 用 `PersonalAI` constructor 捕獲的 final diagnostic owner 綁定 route；不得以 `makeDecision` 更新的 mutable `model` 欄位選 session。
- constructor 的初始化訊息在 `StockMarketModel.userInvestor` 指派前產生；route 以初始注入的 model identity 驗證，不依賴 roster／`userInvestor` 已設定。
- 更新 E3A.7 ADR、owner inventory、Gaps、母 Phase 與本 Phase evidence。

## Out of Scope

- `RetailInvestorAI` logger／constructor、`PersonalStatistics`、其他 `RetailInvestorAI` producers、`NoiseTraderAI`、MarketBehavior／MainForce、OrderBook、ModelListener、UI／Controller、交易行為、Career launch／save／restore／publish。
- 不宣稱 superclass logger 已完成 runtime acceptance；其 initial-cash producer 與 base producers 由獨立 RetailInvestorAI Phase source-route，dynamic acceptance 仍 pending。其他 actor 的 global logger 初始化仍是獨立工作。

## Architecture Decision Reference

- 沿用已核准 `docs/architecture/adr-career-information-boundary-e3a7.md` 的 constructor-fixed route、private bounded diagnostics、無 Career general fallback 與 Legacy／Sandbox 相容原則；不增加產品規則。

## Dependencies

- `StockMarketModel` 已有 final `MainForceDiagnosticRoute` 與 actor-specific private bounded Career sinks。
- Career 建構時 `PersonalAI` 尚未指定給 `userInvestor`；writer 必須用 constructor-captured model identity，而不是 `producer == userInvestor`。
- `PersonalAI.makeDecision(...)` 可更新其 operational `model` 欄位；diagnostic owner 必須與該 mutable 欄位分離。
- `PersonalAI` 繼承 `RetailInvestorAI`，父類 constructor 會先輸出初始資金日誌；此 producer 由獨立 RetailInvestorAI route 處理，dynamic acceptance 不納入本 Phase。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/PersonalAI.java`：7 個 producer、instance facade、final diagnostic owner。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：Career private sink 與 owner-bound writer。
- E3A.7 ADR、owner inventory、Gaps、母 Phase、本 Phase。
- Logger level、category、message 生成時機及同步呼叫順序維持原意；不改交易、帳務、撤單或 callback payload。

## Acceptance Criteria

1. 7 個 `PersonalAI` 自身 producers 全由 instance facade route；Career 不將這 7 筆 diagnostics 送至 global logger/file/console/listener。
2. Route 綁定 constructor 捕獲的初始 model identity；不依賴 mutable operational `model`、global current model、thread-local 或 UI mode。
3. General／Legacy／Sandbox 保留原 info/warn overload、`PERSONAL_AI` category、message 生成與呼叫順序；null-model 相容路徑保留同一 singleton API。
4. Career sink 獨立、private、model-lifetime、無 read API，容量 256；category 最長 64 字、message 最長 512 字。滿載／超限標 incomplete/drop，不截斷、不 fallback；non-fatal append failure 不改變成交、帳務或撤單結果；`VirtualMachineError`／`ThreadDeath` 照常傳遞。
5. Constructor 初始化診斷在 `userInvestor` 指派前仍進入初始 Career model 的 private sink；不得誤判成 GENERAL。
6. 不修改 `RetailInvestorAI`、`PersonalStatistics`、OrderBook hook、交易／帳務契約、UI、Career persistence／launch；文件明列 superclass logger 由獨立 Phase source-route 且 acceptance pending，其他 Career logger 出口仍開放，Gate A／B 未完成。

## Test Strategy

- 不新增或執行測試，依使用者避免過度驗證的要求，只做 production compile、7 producer／route source count、constructor 與 `userInvestor` assignment 時序檢查、mutable model route isolation、eager singleton source check 及 scoped `git diff --check`。
- 未做動態 Legacy／Sandbox parity、Career sink overflow、append failure、OrderBook callback 或 runtime privacy 驗證時，Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- 7 個 `PersonalAI` producers 全經 instance facade，level 分布 info 6／warn 1。
- Constructor-fixed diagnostic owner 與 operational mutable model 欄位分離，初始化訊息在 `userInvestor` 指派前仍走 Career route。
- General singleton 僅於 GENERAL/null-model 路徑解析；Career buffer 上限、拒收、fatal propagation、compile、source checks 與 Reviewer 結果。

## Implementation Evidence and Acceptance Results

| AC | 結果 | 證據與限制 |
|---|---|---|
| 1 | PASS（source-level） | PersonalAI 的 7 個 logger.info/warn 呼叫全由 instance facade 轉入 StockMarketModel.recordPersonalAIMarketLog；Career sink 不提供讀取 API。沒有動態驗證一般 logger/listener 未收到訊息。 |
| 2 | PASS（source-level） | diagnosticOwnerModel 為 constructor 捕獲的 final 欄位；route 不讀 makeDecision 會更新的 operational model。 |
| 3 | PASS（source-level） | GENERAL 分支使用原 info/warn(message, category) singleton overload；level、category 與訊息呼叫位置不變。未跑動態 Legacy／Sandbox parity。 |
| 4 | PASS（source-level only） | Career sink 容量 256、category/message 上限 64/512；overflow／超限與 non-fatal append failure 標示 incomplete/drop，沒有 general fallback，fatal error 重新傳遞。未注入錯誤或動態驗證成交／撤單 callback。 |
| 5 | PASS（source-level） | 建構次序為 new PersonalAI(...) 後才賦值 userInvestor；初始訊息依 constructor model identity 路由。 |
| 6 | PASS（scope/source review） | 本 slice 僅新增 PersonalAI 自身 route 與 model writer；未將 RetailInvestorAI superclass outlet、UI、交易契約、persistence 或 launch 宣稱已封閉。superclass source route 由獨立 child Phase 處理，runtime acceptance 仍 pending。 |

mvn -q -DskipTests compile 通過。Source check：7 個 producer（info 6／warn 1）、1 個 lazy singleton access、無 eager static MarketLogger 欄位；model writer 使用 isBoundToDiagnosticOwner 核對物件 identity。Scoped git diff --check 未回報 whitespace error；Git 顯示多個既有 dirty files 的 LF／CRLF 轉換提示。沒有新增或執行測試。

獨立 Reviewer 完成全 Phase 靜態複審，No findings，未發現 P0／P1／P2／P3。Phase 仍為 PENDING_ACCEPTANCE：Legacy／Sandbox 輸出 parity、Career 隱私與 sink overflow／append failure、fatal propagation、OrderBook callback 交易／撤單不受影響均未動態驗證。

## Risks

- Superclass `RetailInvestorAI` initial-cash message 現在 source-route 至分離的 base sink；其 runtime privacy／parity acceptance 仍 pending。本 Phase 只隔離 PersonalAI 自身 7 個 producers。
- OrderBook cancellation callback 可在 Swing EDT 執行，交易更新 callback 位於交易 hook；append failure 必須被 route 吸收，不能改變已提交成交或撤單結果。
- Career messages 超過 512 字會整筆拒收並標 incomplete；Legacy／Sandbox 仍保留原 logger output。
- `StockMarketModel.java` 與 `PersonalAI.java` 含既存 dirty changes；Git HEAD 不能單獨重建完整切片前基線。

## Rollback

一起回退 PersonalAI facade、model writer／buffer 與列明文件更新；Career launch／persistence 維持 gated。

## Open Questions

- 無新增產品選擇。RetailInvestorAI logger Phase 已另行實作 118 個 source producers 的 route，但尚待動態 acceptance；不得在本 Phase 擴大範圍。

## Implementer Boundary

- 僅修改 `PersonalAI.java`、`StockMarketModel.java` 與列明 E3A.7 文件；保留其他 dirty changes。
- 不修改 `RetailInvestorAI`、`PersonalStatistics`、OrderBook、其他 actors、UI／Controller、交易玩法或 Career launch／persistence。
