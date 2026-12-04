# Phase 3B.10 E3A.7 Gate A：Career RetailInvestorAI MarketLogger route

## 狀態

PENDING_ACCEPTANCE。Producer route 已實作並完成 production compile/source checks；動態 parity 與失敗行為未驗收。

## Phase ID

PHASE_3B_10_E3A_7_CAREER_RETAIL_INVESTOR_AI_MARKET_LOGGER_ROUTE

## Goal

將 RetailInvestorAI 自身 118 個 MarketLogger producers 依 constructor 捕獲的初始 model owner 路由：Career 使用獨立 model-owned private bounded sink；Legacy／Sandbox 保留既有 singleton overload、參數與呼叫順序。封閉其 eager static MarketLogger initialization，包括 PersonalAI 呼叫 superclass constructor 時產生的 initial-cash log。

## In Scope

- RetailInvestorAI.java 自身 118 個 MarketLogger callsites：debug 57、debugThrottled 1、info 35、warn 23、error 2。
- 移除 RetailInvestorAI eager static MarketLogger.getInstance() 欄位，改為 actor-instance facade；只有 GENERAL 路徑才解析 singleton。
- 將 static helper logOptionalFailure(Exception) 改為 instance helper；目前 17 個呼叫點皆為 instance methods。GENERAL 路徑保留 debugThrottled 的原始 message/category/key/scope/interval（含 STRATEGY_FALLBACK、retail、60,000 ms）。
- 在 StockMarketModel 增加與 PersonalAI 自有 sink 分離的 RetailInvestorAI private bounded Career sink 及 owner-bound writer。
- 用 constructor 捕獲的 final diagnostic model owner 綁定 route；不得依賴可變 operational model、global current model、thread-local、UI mode 或 roster membership。Retail route 使用獨立的 source-specific identity method，避免與 PersonalAI 現有同簽名 owner method 發生意外 virtual dispatch。
- RetailInvestorAI constructor 在建立 account 後立即記錄 initial-cash info；model 直到 constructor 返回後才 bind trading context/guard 並加入 retailInvestors。PersonalAI 呼叫 superclass constructor 時也要走此 base sink；PersonalAI 自身 7 筆日誌仍使用其獨立 facade/sink。
- 更新 ADR、owner inventory、Gaps、E3A.7 母 Phase 與本 child Phase evidence。

## Out of Scope

- PersonalAI 自身 7 個 producers 與其獨立 sink。
- NoiseTraderAI、InstitutionalTraderAI、MarketBehavior、MainForce、其他 actor、OrderBook asynchronous logger、DecisionFactorLogger、LogicAudit、ModelListener、raw aliases。
- 改變 strategy decision、OrderBook、交易、帳務、RNG、statistics、Career launch/persistence 或 UI。
- 不宣稱其他 actor 的 static logger 已不再初始化全域 writer；其他來源另由其 owner Phase 處理。

## Architecture Decision Reference

沿用已核准 docs/architecture/adr-career-information-boundary-e3a7.md 的 initial-origin fixed diagnostic route、Career private bounded sink、no general fallback、Legacy／Sandbox 相容原則，以及 PersonalAI addendum 明確記錄的 superclass initial-cash open outlet。本 Phase 不新增產品規則或 architecture boundary。

## Dependencies

- StockMarketModel 已有 constructor-fixed diagnostic route、GENERAL-only lazy MarketLogger accessor、bounded Career diagnostics pattern 與 fatal failure propagation。
- PersonalAI 自有 7 筆 logger route 已獨立；base constructor 必須能在 subclass 自有欄位初始化之前寫至 RetailInvestorAI route。
- RetailInvestorAI model 欄位可在後續 method 更新，diagnostic owner 必須另外保存 final constructor model identity。
- RetailInvestorAI 的 production construction 在 StockMarketModel.initializeRetailInvestors()；PersonalAI 是唯一 subclass，且在其 super(...) 返回前先執行本 Phase base constructor route。
- logOptionalFailure 的 static helper 有 17 個 instance callsites；移除 static context 必須涵蓋全部 callsites，不更動錯誤處理語義。

## Affected Modules／Files／Contracts

- StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java：118 producer calls、instance facade、final diagnostic owner、logOptionalFailure helper。
- StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java：獨立 Career bounded sink、typed-level writer 與 owner identity guard。
- E3A.7 ADR、career-continuation-owner-inventory.md、gaps.md、母 Phase、本 child Phase。
- Logger output level、overload、category、message formatting、debug throttle key/scope/duration、呼叫順序保持原意；不改交易/帳務/callback payload。

## Acceptance Criteria

1. 全部 118 個 RetailInvestorAI 自有 producers 經 instance facade；Career 不將其訊息送入 MarketLogger global listener、console 或 general file。
2. Route 綁 constructor 捕獲的 final initial model identity，與可變 operational model 分離；Career writer 用 producer identity 確認 model owner，不要求 constructor 尚未完成時已登錄 roster。
3. GENERAL／Legacy／Sandbox 精確保留 logger levels、overloads、categories、message args 與順序；debugThrottled 維持原有 key、scope 與 60,000 ms interval。
4. Career RetailInvestorAI sink 是獨立 private model-lifetime sink，無 Career read API；容量 256、category/message 上限 64／512。滿載／超限／non-fatal append failure 標記 incomplete/drop，不截斷、不 fallback；VirtualMachineError／ThreadDeath 重新傳遞。
5. RetailInvestorAI base constructor initial-cash message（含 PersonalAI superclass construction）在 roster 加入前仍走初始 Career model private route；不得觸發 eager global MarketLogger initialization。
6. 不改 PersonalAI 自有 route/sink、其他 actor、交易/帳務/OrderBook contract、UI、Career launch/persistence；文件明列其他 eager logger、OrderBook async、ModelListener、raw aliases 與 Gate A/B 仍開放。

## Test Strategy

- 依使用者避免過度驗證的指示，不新增或執行測試。
- 執行 production compile、118 producer level/count source check、logOptionalFailure 的 17 caller/static-helper check、constructor-before-roster 時序/fixed owner 檢查、GENERAL-only singleton check，以及 scoped git diff --check。
- 未做動態 Legacy／Sandbox parity、Career privacy、overflow/append failure、callback non-interference 時，維持 PENDING_ACCEPTANCE。

## Expected Evidence

- 118 producer distribution：debug 57、debugThrottled 1、info 35、warn 23、error 2；error 皆為 message/category，無 Throwable overload。
- 全部 17 個 logOptionalFailure 呼叫點位於 instance method，GENERAL debugThrottled 保留 exact args。
- constructor-captured final owner 路由與 model owner identity check；constructor initial-cash output 在 retailInvestors.add 前可路由 Career。
- 移除 RetailInvestorAI eager static logger；Career buffer bounds/no-fallback/failure behavior；production compile、scoped source/diff checks、independent Reviewer finding 與剩餘風險紀錄。

## Implementation Evidence and Acceptance Results

| AC | 結果 | 證據與限制 |
|---|---|---|
| 1 | PASS（source-level） | 118 個 producer 呼叫均保留為 logger facade 呼叫；分類為 debug 57、debugThrottled 1、info 35、warn 23、error 2。Career global sink/listener 隔離尚未動態驗證。 |
| 2 | PASS（source-level） | diagnosticOwnerModel 為 final constructor capture；writer 使用獨立 isBoundToRetailInvestorDiagnosticOwner，不讀可變 model、不要求 roster。 |
| 3 | PASS（source-level） | GENERAL route 透過原 logger level/overload；debugThrottled 保留 STRATEGY_FALLBACK、key retail、interval 60,000 ms。Legacy/Sandbox 動態 parity 未跑。 |
| 4 | PASS（source-level only） | Career 專用 sink 容量 256、category/message 上限 64/512，記錄 throttle metadata；滿載/超限與 non-fatal append failure 設 incomplete/drop，沒有 general fallback；fatal error 重傳。未做動態 failure injection。 |
| 5 | PASS（source-level） | constructor 初始資金 log 經 RetailInvestorAI base facade，在 model bindTradingContext 與 retailInvestors.add 之前以 owner identity 路由；PersonalAI base message 與其七筆自有訊息進不同 sinks。 |
| 6 | PASS（scope/source review） | 未改 PersonalAI 自有 route、交易/帳務、OrderBook、其他 actor、UI 或 persistence/launch。其他 actor logger、OrderBook async、ModelListener、raw aliases、Gate A/B 仍開放。 |

mvn -q -DskipTests compile 通過。Source checks：118 個 producer（debug 57／debugThrottled 1／info 35／warn 23／error 2）、logOptionalFailure 共 17 個呼叫點加 1 個 method declaration，無 static helper、無 eager static MarketLogger 欄位；MarketLogger.getInstance 只剩 General helper 的 lazy call。Null-model constructor callers 仍走同一 GENERAL singleton overload。沒有新增或執行測試。

Scoped git diff --check 未回報 whitespace error；Git 對既有 dirty source 顯示 LF／CRLF 轉換提示。獨立 Reviewer 完成 full-phase source review，No findings，無 P0／P1／P2／P3。

Phase 維持 PENDING_ACCEPTANCE：未動態驗證 Legacy／Sandbox output parity、Career listener/file/console privacy、sink overflow／append failure、fatal propagation，以及成交／帳務 callback non-interference。

## Risks

- RetailInvestorAI constructor 會在 StockMarketModel 完成該 actor 的 context binding、roster insertion 前 emit initial-cash log；任何 membership check 都會錯誤拒絕此合法 constructor diagnostic。
- PersonalAI 的 superclass constructor 在 PersonalAI 自有 final diagnostic owner/facade 初始化前執行；base route 必須使用 RetailInvestorAI 自己保存的初始 model，而不能呼叫 PersonalAI 自有 logger。
- RetailInvestorAI 有 118 個呼叫點散落於 decision、order submit、trade callbacks 等路徑；facade failure 必須不能改變交易或帳務流程。
- 即使本 Phase 移除 RetailInvestorAI eager static field，其他 actor 的 static logger 仍可能初始化 general writer。
- StockMarketModel.java、RetailInvestorAI.java 與 PersonalAI.java 都有既存 dirty changes；需保留並只審查本 Phase intended hunks。

## Rollback

一起回退 RetailInvestorAI facade、model writer/buffer 與列明文件更新；Career launch/persistence 維持 gated。若回退，重新標記 RetailInvestorAI 所有 Career 日誌出口為 open。

## Open Questions

- Public constructors 仍接受 null model；盤點 repository callers 並保留無 session owner 的既有 General compatibility route。若發現 Career 可在無 owner 下建構 RetailInvestorAI，或存在額外 subclass/construction path，停止該部分並更新 Phase scope，不得 fallback 到 global logger。無新增產品決策。

## Implementer Boundary

只修改 RetailInvestorAI.java、StockMarketModel.java 與列明 E3A.7 文件；保留所有其他工作樹變更。不得修改 PersonalAI 自有 7 筆 route、其他 actor、OrderBook、UI、交易/帳務玩法或 Career launch/persistence。