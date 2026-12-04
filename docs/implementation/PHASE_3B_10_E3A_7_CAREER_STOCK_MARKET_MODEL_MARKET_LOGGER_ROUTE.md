# Phase 3B.10 E3A.7 Gate A：Career StockMarketModel MarketLogger route

## 狀態

`PENDING_ACCEPTANCE`。41 個 `StockMarketModel` model-owned MarketLogger producers 已遷移到 instance facade；另外 5 個 `recordMainForceMarketLog` GENERAL delegate 維持直接 singleton 路徑。Production compile 與來源盤點通過，未執行測試；動態相容、buffer overflow 與 append failure 行為仍未驗收。其他 MarketBehavior/actor logger、ModelListener、raw aliases、Gate A／B 與 Career launch 仍未完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_STOCK_MARKET_MODEL_MARKET_LOGGER_ROUTE`

## Goal

Career `StockMarketModel` 的一般診斷訊息只進該 model 的 bounded private sink，不進全域 MarketLogger/file/console/listener；Legacy/Sandbox 維持原 singleton API 與輸出參數。

## In Scope

- `StockMarketModel` 41 個 model-owned MarketLogger producers，涵蓋初始化、tick/actor error、simulation lifecycle、indicator/update、模式設定、`validateMarketInventory()` mismatch 與通知 callback error；不含 `recordMainForceMarketLog` 中的 5 個 GENERAL delegate。
- 將 model logger field 改成 instance-bound routing facade；GENERAL singleton 僅在 GENERAL 分支延遲取得，Career 的 model route 不初始化這個 logger。
- Career-only private text sink，最多 256 筆；category 最長 64 字，message 最長 512 字。滿載／超限拒收、標 incomplete/drop，不截字、不 fallback。
- `MarketLogger.error(Throwable, category)` 一般場次仍傳入原 Throwable；Career 只存 bounded exception class/message 摘要並標示未保存 stack trace，不保存 Throwable reference。
- 非致命 append failure 標 incomplete/drop；`VirtualMachineError`／`ThreadDeath` 照常傳遞。
- 更新 E3A.7 ADR、owner inventory、Gaps、母 Phase 與本 Phase evidence。

## Out of Scope

- MainForce 已遷移 producer與其 private sinks、`MarketBehavior` 92 個 logger producers、其他 actor logs、`LogicAudit`、OrderBook async logger、logger class 本身、ModelListener、UI／Controller、交易玩法、Career launch／save／restore／publish。

## Architecture Decision Reference

- 沿用已採納 `docs/architecture/adr-career-information-boundary-e3a7.md` 的 constructor-fixed diagnostic route、private bounded sinks、Legacy/Sandbox compatibility 與 fail-closed migration 原則；不新增產品決策或 session boundary。

## Dependencies

- 初始 `SessionOrigin` 決定的 final `MainForceDiagnosticRoute` 已於 private constructor 在任何 actor/log producer 執行前建立。
- MainForce diagnostic child Phases與 model/MarketBehavior LogicAudit child Phase均為 `PENDING_ACCEPTANCE`；本 Phase 不替它們宣稱動態相容驗收完成。
- Source audit 顯示 41 個 model producers 均在 instance context；static factory/helper methods 沒有直接 MarketLogger producer。若 implementation source changes show a static producer, stop and rescope rather than use a global session lookup.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：41 個 producer 透過 instance facade、GENERAL singleton delegate 與 Career private buffer。
- E3A.7 ADR、`career-continuation-owner-inventory.md`、`gaps.md`、母 Phase與本 Phase。

## Acceptance Criteria

1. 41 個 model-owned MarketLogger producers 全由該 model instance facade route；Career producer 不呼叫一般 logger、不把診斷訊息送入 file/console/listener；另 5 個 MainForce GENERAL delegate 不會遞迴或錯入 Career writer。其他 actor 類別原有的 static `MarketLogger.getInstance()` 初始化不在此 Phase 內，並列為後續 actor logger 工作。
2. Route 使用 constructor-fixed 初始 origin；不讀 mutable `sessionOrigin`、全域 current model、thread-local 或 UI mode。
3. GENERAL/Legacy/Sandbox 保留原 MarketLogger overload、level、message/category/cause、call order 與 throttle arguments；`error(Throwable)` 傳原物件。
4. Career buffer 僅保存 bounded text/scalar，容量 256；Throwable 只存 class/message、明示 stack 未保留。overflow/invalid/non-fatal append failure 標 incomplete/drop，不 fallback，也不改玩法；fatal error 照常傳遞。
5. 不修改 `MarketLogger` class、其他 producer、交易狀態、UI 或 Career persistence/launch。
6. 文件明示 `validateMarketInventory()` 的 MarketLogger error 已包含於本次 41 個 producers；其他 MarketBehavior/actor logs、listener/raw aliases 仍開放，Gate A/B 未完成。

## Test Strategy

- 不新增或執行測試；依使用者避免過度驗證與全域規範，只跑 production compile、41-vs-5 route/source checks、Throwable overload checks 與 scoped `git diff --check`。
- 無動態 logger parity、Career overflow/error handling 驗收時，Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- 全部 41 個 instance producer 的 route evidence；5 個 MainForce delegate 保留 GENERAL singleton 路徑。
- Static method audit、Throwable compact handling、Career no-fallback bounded sink evidence。
- compile、scoped diff-check、Reviewer 結果及未執行 dynamic checks。

## Risks

- Logging producers 分布在建構、tick 與 Swing callback；private route 必須綁定該 model，不得依呼叫執行緒猜 session。
- 多個錯誤訊息或 exception summary 可能超過文字上限；拒收並記 incomplete，禁止截斷。Career error Throwable 不保留 stack，internal evidence 只能作摘要。
- `StockMarketModel.java` 有大量既存 dirty changes，Git HEAD 無法還原完整切片前基線。

## Rollback

一起回退 model facade、Career buffer/writer 與文件；重新將 Career StockMarketModel MarketLogger outlet 標為開放，Career launch/persistence 維持 gated。

## Open Questions

- 無新增產品選擇。對 Career `error(Throwable)` 保存 class/message、不保存 stack trace 是本 Phase 的 bounded diagnostic 實作邊界；若需可查完整 stack 或持久化，須重開 ADR。

## Implementer Boundary

- 僅修改 `StockMarketModel.java` 與列明架構／進度文件；保留其他 dirty changes。
- 不修改 logger class、MainForce/MarketBehavior 或其他 producers、UI／Controller、交易玩法、Career launch/persistence。

## Implementation Evidence (2026-11-12)

- `StockMarketModel` 的 41 個 `logger.*` producer callsites 都指向該 model 的 instance facade；5 個 MainForce GENERAL delegate callsites 使用 model-owned lazy singleton accessor，未經 facade 遞迴。原始 producer level、message/category 參數與同步呼叫順序未改；`error(Throwable, category)` 一般場次仍傳原物件。
- The singleton is now resolved lazily only inside GENERAL route branches, so the model's own static initialization does not initialize MarketLogger for Career.
- Career 只 append 至 model-private `CareerModelMarketLogBuffer`：容量 256、category 64 字、message 512 字，滿載／超限拒收並標 incomplete/drop；不截斷或 fallback。Throwable 摘要不保存引用或 stack trace；fatal `VirtualMachineError`／`ThreadDeath` 繼續傳遞。
- `validateMarketInventory()` mismatch 的 `MarketLogger.error` 已由同一路由隔離；其 inventory `LogicAudit` producer 由前一 child Phase 隔離。
- `mvn -q -DskipTests compile` 通過；source count 為 41 model facade producers + 5 direct MainForce GENERAL delegate sites。靜態方法盤點未發現 model-owned producer。沒有新增或執行測試；行為 parity、Career buffer overflow 和 append failure 未動態驗證。
- Initial review found P2 for eager singleton initialization; this was corrected by moving `getInstance()` to GENERAL-only lazy routing. Independent Reviewer re-review found no P0–P3. This Phase remains `PENDING_ACCEPTANCE` because dynamic Legacy/Sandbox parity, Career overflow and append-failure behavior were not exercised; it does not represent E3A.7 Gate A/B or Career launch completion.
