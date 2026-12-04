# Phase 3B.10 E3A.7：Career NPC 分析器指標讀取邊界

## 狀態

`PENDING_ACCEPTANCE`。已依 Architect 子決策建立逐項 primitive read path，並遷移 Main Force、RetailInvestorAI、MarketBehavior 的 analyzer 讀取。Production compile、窄呼叫點檢查、whitespace check 及獨立 review 通過；動態同 seed 行為及 Legacy／Sandbox 相容性尚未驗收。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_NPC_MARKET_ANALYZER_READ_BOUNDARY`

## Goal

Career NPC 決策仍讀取同一個 model-owned `MarketAnalyzer` 與相同指標方法，但不再透過一般公開 `getMarketAnalyzer()` live owner getter 取得它。

## In Scope

- 在 `StockMarketModel` 建立 package-private、用途固定、只回傳 primitive 或 availability 的 actor read methods。
- Career actor route 直接選用該 model 私有 analyzer；GENERAL／Legacy／Sandbox 仍透過原公開 getter，保留既有覆寫呼叫語義。
- 逐點遷移 `MainForceStrategyWithOrderBook`、`RetailInvestorAI`、`MarketBehavior` 中的 analyzer reads。
- 保留 `calculateVolatility()` 與 `getVolatility()` 的分別；前者更新 analyzer cache，後者只讀 cache。
- 更新 E3A.7 ADR 子決策、owner inventory、parent Phase 與 `gaps.md`。

## Out of Scope

- 封鎖或改變 public `getMarketAnalyzer()`。
- OrderBook 成交發布、`MarketAnalyzer.addTransaction/addPrice` 寫入、交易 receipt、撮合／帳務、callback、tick 或 RNG。
- StockMarketController／View、MarketInterventionService、snapshot capture／restore、Career 存檔、UI 或產品數值。
- 新增或執行測試。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career public/player-private/trusted-internal 分界及本 Phase 的 NPC analyzer read 子決策。
- `docs/architecture/adr-career-day-lifecycle-e0.md`：committed trade publication、analyzer update 順序與 Career lock/receipt 邊界。

## Dependencies

- Career route 由 model 建構時固定，actor selector 不依賴可變 `sessionOrigin`、UI mode 或 thread-local。
- Career 成交 publication 仍由原 OrderBook committed-trade path 更新 analyzer；Career snapshot capture 仍在一般 snapshot assembler 前 fail closed。
- NPC actor decision 仍透過原 `MarketAnalyzer` 方法執行，不預先捕捉聚合指標 DTO。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java`
- `StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java`
- `StockMainAction/src/main/java/StockMainAction/model/MarketBehavior.java`
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- 本 Phase 文件

## Acceptance Criteria

1. 三類 actor production source 不再呼叫 public `getMarketAnalyzer()`。
2. 每個替代方法逐一對應原 analyzer method；呼叫次數、前後次序、null check 與 try/catch 邊界保持一致。
3. `calculateVolatility()` 仍在原決策點更新快取；`getVolatility()` 仍只讀快取，兩者不可合併或預算計算。
4. Career actor route 只選用該 model 的 private analyzer；GENERAL／Legacy／Sandbox 通過原 public getter。新增方法不公開、不返回 analyzer、history、continuation DTO 或可寫入能力。
5. OrderBook analyzer writes、snapshot／restore、controller、撮合、帳務、tick、RNG 與 product behavior 不變。
6. 本 Phase 只遷移三類 trusted actor reads；`getMarketAnalyzer()`、OrderBook write consumer、Gate A/B、Career persistence／startup 與 E4 均不宣告完成。

## Test Strategy

- 依使用者「不要過度驗證」及本 Phase 限制，不新增或執行測試。
- 執行 production compile、三個 actor source 的窄 getter-callsite scan、scoped whitespace check 與獨立 review。
- 未做同 seed NPC replay 或 Legacy／Sandbox 動態相容性驗證時，Phase 維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- 新 helper 與原 `MarketAnalyzer` methods 一對一，無聚合提早計算。
- 三個 actor source 的 `getMarketAnalyzer()` callsite 數為零；其他 controller、OrderBook、snapshot callsites明確保留於範圍外。
- production compile、狹義 source checks、Git diff 與 Reviewer 結果記錄於 Acceptance Evidence。

## Risks

- 指標求值順序會影響 volatility cache 與後續 actor decision；聚合 DTO、預取或 helper 合併可能改變玩法結果。
- package-private seam 是可信同 JVM 程式碼邊界，不構成 Java module sandbox。
- dynamic Career 與 Legacy／Sandbox 行為相容性未由 compile/source evidence 證明。

## Rollback

同時回復三類 actor callsites 與 model helpers；不可只移除 helper 而留下不等價的替代計算。回退後將 analyzer actor consumers 標回 open，Career persistence／startup gate 維持關閉。

## Open Questions

- 無新的產品語義待決。若要封鎖 public getter 或改成交更新入口，須先定義不可偽造的 OrderBook-owned callback、鎖序及 receipt 能力。

## Implementer Boundary

只修改上列四個 production source 與列出的 Phase／架構文件。不得修改 OrderBook、MarketAnalyzer、Controller/View、snapshot／restore、交易規則、UI 或新增測試。

## Acceptance Evidence（2026-11-12）

- **AC 1 — Source PASS：**三個 actor source 均無 `getMarketAnalyzer()` callsite；新呼叫改走 `StockMarketModel` package-private actor methods。
- **AC 2 — Source PASS：**每個舊指標呼叫逐點替換，原方法與排列、null checks 和 try/catch 邊界保留；未合併或預先捕捉指標。
- **AC 3 — Source PASS：**`calculateMarketVolatilityForActor` 仍呼叫 `MarketAnalyzer.calculateVolatility()`；快取讀取 helper 仍呼叫 `getVolatility()`。
- **AC 4 — Source PASS：**Career selector 使用 model-owned private analyzer；GENERAL／Legacy／Sandbox 透過原 virtual getter。helpers 為 package-private final primitive methods，沒有公開 owner。
- **AC 5 — PASS（scope）：**未修改 OrderBook、MarketAnalyzer、Controller/View、snapshot／restore 或交易邏輯。
- **AC 6 — PASS（scope）：**文件明確保留 raw getter、寫入路徑、Gate A/B、Career persistence/startup 與 E4 的未完成狀態。
- **Verification：**`mvn -q -DskipTests compile` 通過；三個 actor 的 `getMarketAnalyzer()` 窄 scan 無結果；`git diff --check` 通過，輸出只有工作樹既有 LF→CRLF 提示。
- **Review：**獨立 Reviewer 未發現 P0–P3，確認 selector、逐項呼叫語義、null／例外範圍與本 Phase scope 符合規格。未執行測試、test-source compilation、同 seed replay 或 Legacy／Sandbox runtime parity；依本 Phase Test Strategy 維持 `PENDING_ACCEPTANCE`。
