# Phase 3B.10 E3A.7 Gate A：Career model/MarketBehavior LogicAudit route

## 狀態

`PENDING_ACCEPTANCE`。`StockMarketModel` 自身三個與 `MarketBehavior` 三個 `LogicAudit` producer 已接至 model-owned bounded sink；production compile 與 source checks 通過。未新增或執行測試，因此 audit runtime parity、Career overflow/error isolation 尚未動態驗收。其他 MarketLogger/LogicAudit 來源、ModelListener、raw aliases、Gate A／B 與 Career launch 仍未完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MODEL_MARKET_BEHAVIOR_LOGIC_AUDIT_ROUTE`

## Goal

Career 中庫存檢查／拆解與 MarketBehavior 起始／撤單 audit 留在 Career model 的 bounded private sink，不呼叫全域 `LogicAudit`、桌面 `audit.log` 或 console fallback；Legacy／Sandbox 保留原 `LogicAudit.info/warn` 同步路徑。

## In Scope

- `StockMarketModel` 的 3 個 audit producer：inventory mismatch `warn`、inventory success `info`、inventory breakdown `info`。
- `MarketBehavior` 的 3 個 `LogicAudit.info` producer：fluctuation start 與 maker buy/sell cancel。
- 共用一個 model-owned private typed audit buffer，最多 256 筆，source／level／tick／sequence 為 scalar/enum，tag 上限 64 字、message 上限 512 字；超限／滿載拒收並標 incomplete/drop，不截字、不回退。
- Model 自身 producer 只由該 model 呼叫；MarketBehavior Career producer 必須是此 model `marketMakers` roster 中的 exact object identity。一般場次仍走原 `LogicAudit` API；MarketBehavior 沒有 model 時保留 legacy fallback。
- 非致命 append failure 標 incomplete/drop，`VirtualMachineError`／`ThreadDeath` 照常傳遞；不改庫存、撮合、帳務或交易結果。
- 更新 E3A.7 ADR、owner inventory、Gaps、母 Phase 與本 Phase implementation evidence。

## Out of Scope

- `MarketBehavior` 的 MarketLogger／constructor logs、`StockMarketModel` 的 MarketLogger error path、MainForce 的既有 sinks、其他 actor/OrderBook logs、`ModelListener`、logger class、UI／Controller、策略、交易玩法、Career launch／persistence／publish。

## Architecture Decision Reference

- 沿用 `docs/architecture/adr-career-information-boundary-e3a7.md` diagnostics／migration 決策與 constructor-fixed `MainForceDiagnosticRoute`；不新增產品選擇或 session boundary。

## Dependencies

- Model route 在 private constructor 依初始 `SessionOrigin` 固定，且 Career buffers 在 actor/bootstrap 建構前建立。
- MainForce diagnostic child Phases 已接入相同 route，但仍 `PENDING_ACCEPTANCE`；本 Phase 不替它們宣告動態驗收完成。
- Source inventory 顯示唯一 production `MarketBehavior` construction 在 `StockMarketModel.initializeMarketMakers()`；audit 呼叫於 constructor 返回並加入 roster 後才執行。若後續 source 發現 Career producer 不在該 owner path，停止並重新審視 identity boundary。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：自身 inventory audit route、Career buffer 與 MarketBehavior roster identity writer。
- `StockMainAction/src/main/java/StockMainAction/model/MarketBehavior.java`：三個 audit callsites 轉固定用途 helper。
- E3A.7 ADR、`career-continuation-owner-inventory.md`、`gaps.md`、母 Phase 與本 Phase。

## Acceptance Criteria

1. Career 的三個 model-owned audit calls 只寫私有 buffer；三個 MarketBehavior audit calls 只在該 exact object 屬於 model marketMakers roster 時寫入同一 buffer，否則標 incomplete/drop。
2. Career 呼叫不觸發 `LogicAudit.init()`、全域 `java.util.logging`、桌面檔案或 parent console handler；不使用全域 model/session lookup。
3. Legacy／Sandbox 在相同呼叫位置、tag、message 與順序呼叫原 `LogicAudit.warn/info` API；MarketBehavior null-model compatibility path 維持原 API。
4. Buffer 最多 256 筆，保存脫離 live owners 的 bounded text；overflow/invalid/non-fatal append failure 標 incomplete/drop，不 fallback，不改變遊戲結果；fatal error 保持傳遞且不保證後續 tick。
5. 不修改其他 producer、MarketLogger outlets、listener/aliases、交易語義、UI 或 Career launch/persistence。
6. 文件明確列出仍開放的 MarketBehavior／StockMarketModel MarketLogger、其他 actor logs、ModelListener、raw aliases；不宣稱 E3A.7 Gate A／B 完成。

## Test Strategy

- 不新增或執行測試；依使用者避免過度驗證與全域規範，只執行 production compile、6-callsite/source/identity checks 及 scoped `git diff --check`。
- 未有動態 audit output parity、Career sink overflow/error isolation 證據時，本 Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- 唯一 Career MarketBehavior production constructor、model binding、加入 roster 後才呼叫三個 audit source 的 source evidence。
- 6 個 producer 的 Career/general 分流、identity guard、sink capacity/text bounds/fatal handling evidence。
- compile、scoped diff-check、獨立 Reviewer 結果；明列未執行的動態驗收。

## Implementation Evidence

- `StockMarketModel` 的 3 個 inventory check/breakdown producer 改走 model 自身 route，分別保留 Legacy／Sandbox 的 `LogicAudit.warn/info` 一般輸出；Career 使用同一 model-owned audit sink。
- `MarketBehavior` 的 3 個 producer（1 start、2 cancel）改走 instance helper。唯一 production 建構在 `initializeMarketMakers`；model 完成建構並將 actor 加進 roster 後，tick 才呼叫 `marketFluctuation`。Career writer 以 `==` identity 檢查該 roster，沒有 global/current-model lookup。
- Career sink 容量 256，source／level／tick／sequence 為 enum/scalar，tag 最長 64 字、message 最長 512 字；滿載／超限／非致命 append failure 標 incomplete/drop，不觸發 `LogicAudit.init()`，不 fallback；fatal VM error／ThreadDeath 仍傳遞。
- `mvn -q -DskipTests compile` 通過；source check 確認六個 producer 已路由，剩餘 direct `LogicAudit` 呼叫只在 GENERAL 或 null-model compatibility writer。`git diff --check` 結果記於本 Phase 更新後。
- 未新增或執行測試。Legacy／Sandbox audit 輸出相容性、Career sink overflow、append failure 與 market-maker identity 拒收情境未做動態驗證，因此 Phase 維持 `PENDING_ACCEPTANCE`。
- `StockMarketModel.java` 與 `MarketBehavior.java` 含既有 dirty changes；Git HEAD 無法還原完整切片前基線。

## Risks

- `calculateMarketInventory()` 訊息包含主力、散戶、玩家、做市商與法人持股明細；Career 必須完全避開 global audit file/console。
- MarketBehavior 的 `marketFluctuation` audit 在遊戲 tick 與撤單流程內執行；非致命診斷故障不可逸出改變 tick，identity guard 不可把其他 MarketBehavior 寫入此 model sink。
- `StockMarketModel.java`／`MarketBehavior.java` 有既存 dirty changes，Git HEAD 無法完整重建切片前基線。

## Rollback

一起回退 6 個 producer 接線、model audit buffer/writer 與本 Phase 文件更新；重新將 Career model/MarketBehavior LogicAudit outlet 標成開放，Career launch/persistence 維持 gated。

## Open Questions

- 無新增產品選擇。256 capacity／文字限制為內部診斷界限；若需 durable、cross-session 或 queryable，須重開 ADR。

## Implementer Boundary

- 只改上述兩個 production 類別與列明架構／進度文件；不得清理或回復工作樹的其他 dirty changes。
- 不修改 `LogicAudit`／MarketLogger class、其他 producer、UI／Controller、交易玩法或 Career launch/persistence。
