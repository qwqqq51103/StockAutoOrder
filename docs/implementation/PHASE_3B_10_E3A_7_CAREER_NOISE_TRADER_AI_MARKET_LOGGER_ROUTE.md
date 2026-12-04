# Phase 3B.10 E3A.7 Gate A：Career NoiseTraderAI MarketLogger route

## 狀態

`PENDING_ACCEPTANCE`。一個 NoiseTraderAI `debugThrottled` producer 已接入 model-private Career sink；source/compile checks 已完成，獨立 Reviewer 未發現 P0–P3。動態相容／overflow 驗收尚未完成。Gate A／B 與 Career 啟動仍未完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_NOISE_TRADER_AI_MARKET_LOGGER_ROUTE`

## Goal

NoiseTraderAI 的選配策略降級診斷依 model 建構時固定的 session origin 分流。Career 只將 bounded diagnostics 寫入 model-private sink；Legacy／Sandbox 維持原 `MarketLogger.debugThrottled` 呼叫與節流參數。

## In Scope

- `NoiseTraderAI` 唯一 `MarketLogger` producer：`logOptionalFailure(Exception)` 的一個 `debugThrottled` 呼叫及三個既有 instance callsites。
- 將 static eager logger 改為 instance-bound facade；no-model 相容路徑使用 lazy GENERAL singleton accessor。
- 在 `StockMarketModel` 新增 NoiseTraderAI 專屬、Career-only、不可 query、最多 256 筆的 bounded text sink。
- 更新 E3A.7 ADR、owner inventory、gaps 與此 Phase 的實作證據。

## Out of Scope

- NoiseTraderAI 的決策、隨機數、冷卻、撤單、資金、持股、委託或撮合行為。
- 其他 actor、OrderBook asynchronous logger、LogicAudit、ModelListener、一般 logger 本體、UI、Career 啟動／存檔／讀檔。
- 將 diagnostics 對外 query、寫檔或序列化。

## Architecture Decision Reference

- 已採納 `docs/architecture/adr-career-information-boundary-e3a7.md` 的 diagnostics 隔離、GENERAL 相容及 bounded private sink 決策。
- 沿用 `StockMarketModel` constructor-fixed `mainForceDiagnosticRoute`；不新增產品、存檔或公開資料契約。

## Dependencies

- `StockMarketModel` 已在 private constructor 依初始 `SessionOrigin` 固定 GENERAL／CAREER_INTERNAL route。
- NoiseTraderAI 由 owning model 建構並持有 final model reference；Career actor writer 以 producer/model identity 驗證。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/NoiseTraderAI.java`：一個 producer、instance facade 與 helper。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：typed writer 及 Career private bounded sink。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件。

## Acceptance Criteria

1. 三個既有 `logOptionalFailure` 呼叫點保留；helper 改為 instance method，NoiseTraderAI 不再 eager 初始化 static `MarketLogger`。
2. GENERAL 與 null-model legacy constructor 路徑仍呼叫原 `debugThrottled(message, category, key, interval)`，保留訊息、`STRATEGY_FALLBACK`、`noise`、60,000 ms 及呼叫位置／順序。
3. Career 路徑只依 model private constructor-fixed route 分流，producer 必須綁定 receiving model；不讀全域目前場次、可變 session 欄位或 UI mode。
4. Career sink 為 model-private、source-specific、無 read route、最多 256 筆；只保存 detached tick／sequence 與 bounded category/message/key/interval scalars。容量、欄位驗證或 non-fatal append failure 必須標記 incomplete/drop，不 fallback 至一般 logger。`VirtualMachineError` 與 `ThreadDeath` 照常傳遞。
5. 不改交易決策、RNG、冷卻、撤單、訂單、資金、持股或撮合行為。
6. 本 Phase 完成不宣告其餘診斷出口、E3A.7 Gate A／B 或 Career 啟動完成。

## Test Strategy

- 遵循使用者避免過度驗證的要求，不新增或執行測試。
- 執行 production compile；若 Maven 增量建置未重編當前修改來源，直接以 UTF-8 `javac` 編譯受影響來源至 temporary output。
- 以 source checks 核對 producer／callsite 數、GENERAL 參數、Career sink bounds、owner guard、無 eager singleton／fallback，並執行 scoped `git diff --check`。
- 沒有 runtime logger parity、Career privacy、overflow 或 append-failure 動態證據時，Phase 保持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- `NoiseTraderAI` 的 3 個既有 callsites 均經 instance facade，且其策略程式其餘部分未變。
- GENERAL 路徑的 singleton API、category、key、interval 及格式化訊息維持原值；Career 路徑只寫入 model-private sink。
- Model route 是 constructor-fixed，writer 驗證 producer 的 exact model identity；buffer bounded 且無對外 query/fallback。
- compile、source/diff checks、獨立 Reviewer 結果及未執行的動態驗證項目。

## Implementation Evidence

- NoiseTraderAI 的 eager static `MarketLogger` 欄位已移除；`logOptionalFailure` 改為 instance helper，三個既有 callsites 保留，唯一 producer 仍使用 `STRATEGY_FALLBACK`、`noise`、60,000 ms。
- GENERAL／null-model 路徑只在 helper 被呼叫時 lazy resolve singleton；有 model 時轉至 `recordNoiseTraderAIMarketLog`。Career writer 檢查 exact producer/model identity，並路由至 source-specific 256-entry private sink，固定驗證 category/key/interval、文字 bounds 與完整性狀態。
- `mvn -q -DskipTests compile` 回傳成功；後續 verbose compile 回報 `Nothing to compile`，且 NoiseTraderAI／StockMarketModel class outputs 的時間晚於這次來源修改。Source checks 確認一個 producer、三個 callsites、沒有 eager logger；scoped `git diff --check` 沒有 whitespace error（只有既有 LF/CRLF 提示）。
- 未新增或執行測試。獨立 Reviewer 未發現 P0–P3。Legacy／Sandbox runtime parity、Career privacy、overflow 與 append-failure behavior 未做動態驗證，因此維持 `PENDING_ACCEPTANCE`。
- `StockMarketModel.java` 含其他既有 dirty changes；本記錄只涵蓋新增 NoiseTraderAI diagnostics route，不宣稱全檔差異屬於此 Phase。

## Risks

- `Exception.getMessage()` 可能含超出長度上限的文字；Career sink 必須拒收並記錄 incomplete，不可截斷後宣稱完整。
- Legacy／Sandbox 實際 logger 呼叫順序與節流效果未做動態比較；只保留 source-level API／參數證據。
- 其他 actor static logger 仍可能初始化一般 logger；本 Phase 只封閉 NoiseTraderAI 自身 producer。

## Rollback

一併回退 NoiseTraderAI facade、StockMarketModel Noise sink/writer 及本 Phase 文件更新，並把 NoiseTraderAI logger outlet 恢復標記為未封閉。不得移除其他 session route 或宣稱 E3A.7 已完成。

## Open Questions

- 無新增產品決策。若 Career NoiseTraderAI 不是由 owning model 建構或出現 null owner，停止該路徑並記錄，不以全域場次推測 route。

## Implementer Boundary

- 僅修改上述兩個 production 類別及列明的架構／進度文件；保留其他 dirty changes。
- 不改 `MarketLogger` 本體、其他 producer、交易玩法、UI、Career launch 或 persistence。
- 若需要變更 approved information boundary、一般 logger compatibility 或玩法語義，停止該部分並重新走 Architecture Gate。
