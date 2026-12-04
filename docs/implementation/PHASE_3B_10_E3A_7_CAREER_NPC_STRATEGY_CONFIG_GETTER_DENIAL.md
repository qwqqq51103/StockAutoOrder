# Phase 3B.10 E3A.7：Career NPC 策略設定查詢封閉

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Source-only acceptance 對 AC 1–5 全數 PASS；既有 production compile、窄 source/callsite checks 與獨立 review 無未解 P0–P3。Phase 明定不跑測試；Career denial、Retail AI 同 seed 行為與 Legacy／Sandbox 動態相容性保留為 residual。舊 MainView 設定 consumer 仍是未支援 Career UI 的路徑，Career UI 與啟動不在本 child 範圍。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_NPC_STRATEGY_CONFIG_GETTER_DENIAL`

## Goal

Career 一般呼叫端不能直接讀取 NPC 噪音交易設定、策略調參或命中率狀態，同時維持現有 RetailInvestorAI 每 tick 讀取其 model-owned 策略設定的行為。

## In Scope

- Career 固定資訊路徑在讀取欄位前拒絕 `getNoiseTradingConfig()`、`getNoiseAdaptiveConfig()`、`getNoiseSignalQuality()` 及 `getRetailStrategyConfig()`。
- `RetailInvestorAI` 改由 `StockMarketModel` package-private actor decision route 讀取同一個 `RetailStrategyConfig` 欄位；不得回傳預設值掩蓋拒絕或改變 Career 策略。
- GENERAL／Legacy／Sandbox 的 public getter 回傳行為與設定值保持不變。
- Career mutation admission 測試改用既有 test-only reflection helper 取得 setter 前後的內部 fixture 值，不經已封閉的 public query；不新增測試案例。
- 更新 E3A.7 parent、ADR、owner inventory、gaps 與本 Phase evidence。

## Out of Scope

- Noise／Retail UI 設定面板、Career UI 或正式 Career Controller 啟動。
- 其他 actor runtime mode／belief getters、事件、News、stats、owner continuation 與其他 raw aliases。
- Career NPC 設定變更 command 的產品規則、策略數值、隨機數、交易與撮合行為。
- E3A.7 Gate A/B 整體完成、E3B／E3C、E4、存讀及 UI 驗收。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career 不公開 NPC Strategy／Belief；一般 query、可信內部 actor 路徑與 public/player-private projection 分離。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`：Gate A 先維持可信 actor consumer，再封鎖 Career public raw read。

## Dependencies

- `isCareerInformationRestricted()` 是 constructor-fixed Career route。
- Retail AI 與 StockMarketModel 同屬 `StockMainAction.model` package；其唯一 production public-getter consumer 可遷移為 package-private actor route。
- Noise getter production consumers 僅為未支援 Career 的 MainView；現有 Legacy／Sandbox 路徑需保持。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java`
- `StockMainAction/src/test/java/StockMainAction/model/testing/CareerModelTestAccess.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerMutationAdmissionTest.java`
- E3A.7 ADR、parent Phase、owner inventory、`gaps.md` 與本 Phase 文件。

## Acceptance Criteria

1. 四個 public getters 在 Career route 先拒絕，不回傳 NPC 策略設定／績效資料；不得用空值或預設設定假裝可讀。
2. Retail AI 內部 route 仍讀取同一個 model-owned config，不改策略參數、tick、RNG 或下單行為。
3. GENERAL／Legacy／Sandbox 仍由 public getters 取得原設定物件；MainView 舊模式讀取路徑不改。
4. Test-only fixture 使用反射讀取 Career 設定，以便保留既有 setter-admission 測試意圖；不新增測試案例。
5. 本切片只關閉四個設定 getter；其他 actor mode／belief、listener、raw alias、Gate A/B、Career launch、E3B/E3C、E4 與 UI 均不宣告完成。

## Test Strategy

- 遵循使用者不要過度驗證與本回合限制：不新增或執行測試。
- 執行 production compile、窄 source/callsite check 與 diff whitespace check；動態 Career denial、NPC 行為 replay 與舊模式 parity 保持未驗證。

## Expected Evidence

- public Career guard 位於每個 getter 欄位讀取之前。
- RetailInvestorAI 唯一 production consumer 使用 package-private route，General/Sandbox MainView 仍使用 public getter。
- Production compile、窄 source check、獨立 review 與明確未驗證事項。

## Risks

- 不支援的 Career MainView 若直接讀取這些設定會收到明確拒絕；Career UI 與設定面板仍須於 UI 階段改接受控用途的 query/command。
- 未跑行為測試，故不證明 Retail AI 策略同 seed 完全一致或 Legacy/Sandbox 動態 parity。
- Package-private actor route 是 package 內的可信程式碼邊界，不是 Java module 強制的安全沙箱。

## Rollback

移除 Career public getter guard 會重新暴露 NPC Strategy／績效資訊；若需回復，須重開 E3A.7 資訊邊界並同步更新 owner inventory，不可用 Career UI hidden state 作為 API 保護。

## Open Questions

- 無待決產品語義；尚無 Career 設定面板 query contract。

## Implementer Boundary

只修改列出的四個程式檔與文件；不得改策略值、career mutation policy、事件／新聞、Controller/View 或 persistence。

## Acceptance Evidence（2026-11-12）

| AC | 結果 | 證據／限制 |
|---|---|---|
| 1 | Source PASS | 四個 getter 都先呼叫固定-route guard，再讀取／回傳欄位。Career 動態例外行為未跑。 |
| 2 | Static PASS | RetailInvestorAI 使用 package-private route 讀取同一 model-owned config；production compile 通過。未做同 seed 行為 replay。 |
| 3 | Source PASS | `MainView` 舊呼叫保留，Noise 無其他 production getter consumer；未跑 Legacy／Sandbox 動態 parity。 |
| 4 | Source PASS | 既有 mutation-admission fixture 使用 test-only reflection helpers；未新增案例。未執行 test compile 或測試。 |
| 5 | PASS | 文件只記錄四 getter，本 Phase 明確不宣告 Gate A/B、Career launch、存讀、E4 或 UI 完成。 |

## Verification and Review

- `mvn -q -DskipTests compile`：通過。
- Getter／actor-route／production caller scan：通過；MainView 呼叫仍留在不支援 Career 的舊 UI 路徑。
- Scoped `git diff --check`：通過；Git 僅提示既有檔案會轉換成原本工作樹 CRLF，無 whitespace error。
- 獨立 Reviewer：修正文書 P3 後無未解決 P0–P3。
- 未執行測試、測試來源編譯或 runtime/UI 檢查；Career 拒絕、NPC 同 seed 行為、Legacy／Sandbox 動態 parity 仍未驗證。

## Source-only Acceptance Review (2026-11-13)

依本 Phase 明定的不新增或執行測試範圍，核對目前 production source 與 callsites，沒有修改 production：

1. **PASS — source.** `getNoiseTradingConfig()`, `getNoiseAdaptiveConfig()`, `getNoiseSignalQuality()`, and `getRetailStrategyConfig()` call the fixed Career owner-alias guard before returning their fields.
2. **PASS — source.** `RetailInvestorAI` reads the same `retailStrategyConfig` field through package-private `retailStrategyConfigForActorDecision()`; no default fallback is used for a valid model-owned config. No strategy value, tick, RNG, or order path changed in this child.
3. **PASS — source; runtime residual.** MainView's existing public-getter calls remain unchanged on the unsupported legacy settings path. Dynamic Legacy/Sandbox getter compatibility was not executed; Career UI must use a purpose-limited query/command when that phase begins.
4. **PASS — source/scope.** The existing mutation-admission fixture uses the test-only reflection helpers for original config values; no test case or production test seam was added.
5. **PASS — scope.** Only the four config/performance getters are covered. Other actor mode/belief aliases, Career startup, persistence, Gate A/B, E3B/E3C, E4 and UI remain open.

Residuals: Career denial, same-seed Retail AI replay, and Legacy/Sandbox dynamic parity were not tested, as required by the Phase. MainView still calls the public getters on its unsupported Career path; this child deliberately does not migrate UI or enable Career settings. The existing independent Reviewer found no unresolved P0–P3; the child is `DONE_WITH_RESIDUAL_RISK`.
