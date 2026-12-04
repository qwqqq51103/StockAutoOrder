# Phase 3B.10 E3A.7 Gate A：Career MainForce LogicAudit route

## 狀態

`PENDING_ACCEPTANCE`。MainForce 的 15 個 `LogicAudit.info` producer 已改接 model 路由；production compile 與 source checks 通過。未新增或執行測試，因此 runtime `audit.log` parity、Career append/overflow 與 error isolation 尚未動態驗收；其他 `LogicAudit` source、listener、raw-owner alias、Gate A／B 與 Career launch 仍未完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_LOGIC_AUDIT_ROUTE`

## Goal

Career MainForce 的階段、委託與撤單 audit 訊息留在該 model 的 bounded private diagnostic sink，不寫入全域 `java.util.logging`、桌面 `audit.log` 或 fallback console；Legacy／Sandbox 保留原同步 `LogicAudit.info(tag,message)` 路徑。

## In Scope

- `MainForceStrategyWithOrderBook` 全部 15 個 `LogicAudit.info` 呼叫點，保留訊息建構及呼叫順序，透過 MainForce instance 的 fixed-purpose helper 分流。
- `StockMarketModel` 依既有 constructor-fixed `MainForceDiagnosticRoute` 及 `producer == mainForce` identity gate 路由；Career 使用 model-owned private audit sink，最多 256 筆，tag 最長 64 字、message 最長 512 字。
- 超長／無效輸入、滿載及非致命 append failure 標 incomplete/drop；不截字、不回退一般輸出；`VirtualMachineError`／`ThreadDeath` 照常傳遞。
- 更新 E3A.7 ADR、owner inventory、Gaps、母 Phase 及本 Phase 的 implementation evidence。

## Out of Scope

- `StockMarketModel` 與 `MarketBehavior` 的 `LogicAudit` 呼叫，其他 actor／OrderBook logs、MarketLogger、DecisionFactorLogger runtime parity、ModelListener、logger class、UI／Controller、交易玩法、Career launch／save／restore／publish。

## Architecture Decision Reference

- 沿用已採納的 `docs/architecture/adr-career-information-boundary-e3a7.md` diagnostics／migration 決策；不改變 route ownership、logger contract 或產品規則。

## Dependencies

- 依賴既有 model constructor 固定 route，以及 MainForce 的 MarketLogger instance facade；相關兩個 child Phase 仍各自 `PENDING_ACCEPTANCE`（無動態相容測試）。本 Phase 不把它們改標驗收完成。
- Career MainForce 由 model 注入 exact model，`model` 無 setter；若發現 Career production actor 可用 null model，停止該路徑，不以全域場次推測。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java`：15 個 audit callsites 與 fixed-purpose helper。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：Career audit record/buffer 與 route writer。
- E3A.7 ADR、`career-continuation-owner-inventory.md`、`gaps.md`、母 Phase 與本 Phase。

## Acceptance Criteria

1. MainForce 的 15 個 direct `LogicAudit.info` callsites 全改走 instance helper；Career 只寫 private sink，不觸及 `LogicAudit.init`、全域 logger、檔案或 console fallback。
2. route 依初始 constructor origin 固定；writer 使用 actor 注入的 exact model，並拒收非該 model `mainForce` 的 producer；沒有 global current-model lookup。
3. Legacy／Sandbox 仍以原 tag、message、同步呼叫位置與順序呼叫 `LogicAudit.info`。
4. Career audit records 只保存 bounded text、level/tag、tick、sequence，不保留 live object；capacity 256；overflow/invalid/non-fatal writer failure 標 incomplete/drop，不 fallback，也不改變交易結果。Fatal error 繼續傳遞，不保證 fatal 後 tick 繼續。
5. 不更動策略、RNG、order、matching、accounting、MarketLogger routing、其他 LogicAudit producers、UI 或 Career persistence/launch。
6. 文件明確記錄 `StockMarketModel`／`MarketBehavior` LogicAudit 和其他資訊出口仍開放，不宣稱 E3A.7 Gate A／B 完成。

## Test Strategy

- 不新增或執行測試；依使用者避免過度驗證與全域規範，只執行 production compile、15-callsite/static-route checks、scoped `git diff --check`。
- 無動態 `audit.log` parity、Career overflow 或錯誤注入驗收時，Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- Career construction／MainForce model binding／immutable route 與 producer identity evidence。
- 15 個 producer 由 helper 分流；Legacy／Sandbox 的同步 API/tag/message 保持；Career writer 不呼叫 `LogicAudit`。
- bounded private sink 與 fatal/non-fatal failure boundary source evidence；compile、diff-check、Reviewer 結果。

## Implementation Evidence

- MainForce 的 15 個既有 `LogicAudit.info` producer（10 phase、2 order、3 cancel）改走 instance `auditInfo` helper；只有 model-null compatibility fallback 保留直接 `LogicAudit.info`。
- helper 使用 actor 建構時注入的 model；GENERAL route 仍呼叫 `LogicAudit.info(tag,message)`，Career route 使用 constructor-fixed private route 和 exact `producer == mainForce` guard，不執行 `LogicAudit.init()`，不寫 Desktop `audit.log` 或 parent console。
- Career audit sink 每 model 最多 256 筆，tag 上限 64 字、message 上限 512 字；記錄只含 sequence/tick/bounded text。滿載／超限／非致命 append failure 標記 incomplete/drop，不 fallback；fatal VM error／ThreadDeath 繼續傳遞。
- `mvn -q -DskipTests compile` 通過；source check 確認 15 個 producer 皆使用 helper、唯一 direct call 是 null-model fallback，`StockMarketModel` 的 GENERAL route 保留原 LogicAudit API。Scoped `git diff --check` 結果記於此 Phase 更新後。
- 未新增或執行測試。Legacy／Sandbox 實際 `audit.log` parity、Career sink overflow 與非致命 append failure 未做動態驗證，因此本 Phase 維持 `PENDING_ACCEPTANCE`。
- `StockMarketModel.java` 與 `MainForceStrategyWithOrderBook.java` 含大量既有 dirty changes；Git HEAD 無法完整還原切片前基線。

## Risks

- 部分 audit 訊息在 phase transition、下單或撤單後送出；Career 診斷失敗不可逸出並改變後續 tick。超長格式字串需拒收並標不完整，不可截斷。
- `LogicAudit.info` 的一般路徑在檔案建立失敗時會用 parent console handler；Legacy／Sandbox 必須原樣保留，Career 不可觸發該初始化或 fallback。
- `StockMarketModel.java`、`MainForceStrategyWithOrderBook.java` 有大量既存 dirty changes，Git HEAD 無法還原完整 pre-slice 基線。

## Rollback

同步回退 15 個 producer 接線、model-owned audit sink/writer 及本 Phase 文件；重新將 Career MainForce LogicAudit outlet 標成開放，Career launch/persistence 維持 gated。

## Open Questions

- 無新增產品決策；bounded capacity/length 是內部診斷限制。若要保存跨 model/session 診斷或公開 query，須重開 ADR。

## Implementer Boundary

- 只改上述兩個 production 類別及列明架構／進度文件；不觸碰其他 dirty changes。
- 不修改 `LogicAudit`、MarketLogger、其他 producer、UI／Controller、交易玩法或 Career launch/persistence。
