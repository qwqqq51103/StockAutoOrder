# Phase 3B.10 E3A.7 — Institutional strategy-profile API boundary

## 狀態

`DONE_WITH_RESIDUAL_RISK`（E3A.12 disposition）。Production compile、bounded source/callsite inspection 與獨立 review 已完成；public-call exceptions、Legacy/Sandbox external compatibility 與 decision parity 尚無動態驗收，列為 P2 residual。本 Phase 僅處理無 session 的 canonical Institutional strategy-profile API；不改玩法參數或決策公式，也不開啟 Career capture、save/load、startup 或 UI。

## Phase ID 與目標

- **Phase ID：** `PHASE_3B_10_E3A_7_INSTITUTIONAL_PROFILE_API_BOUNDARY`
- **目標：** 封閉可由一般 Java API 直接讀取的 Institutional 固定策略參數入口，同時保留 model 內部使用的同一組設定與玩法行為。

## In Scope

- `InstitutionalTraderAI.Type` 八個數值 getter、`InstitutionalProfile.from(Type)`、以及 Type 建構的 `InstitutionalDecisionSource.profile()` canonical readback。
- 以保留原 public descriptor 的 fail-closed 方法處理無 session API；model package 內部使用受限 accessor/factory。
- 保留由呼叫端自行提供 `InstitutionalProfile` 的 constructor/profile readback 行為。
- 更新 E3A.7 ADR、owner inventory、Gap 與本 Phase evidence。

## Out of Scope

- Institutional 權重、倉位上限、現金比例、冷卻、隨機數或決策公式的數值與行為調整。
- Career／Legacy/Sandbox actor roster、Career public projection、Career 啟動、save/load/restore/publish、E3B/E3C、E4 或任何 UI。
- 任意 Java code、反射、反編譯或同 JVM sandbox 安全；本 Phase 只定義一般應用程式 API 邊界。

## Architecture Decision Reference

- [E3A.7 Career raw-information boundary](../architecture/adr-career-information-boundary-e3a7.md) — Gate A addendum「Institutional strategy-profile no-session API」。
- [Career continuation owner／mutation inventory](../architecture/career-continuation-owner-inventory.md)。

## Dependencies

- 使用者已採納的 E3A.7 Career Strategy 保密決策及 `ImportantActorRegistry.defaults()` 無 session tombstone precedent。
- `InstitutionalTraderAI` model-owned actor、`InstitutionalDecisionSource` 和 `InstitutionalProfile` 現有 package 內合作方式。
- Career snapshot/persistence 既有 fail-closed gate。

## 受影響模組／檔案／契約

- `StockMainAction/src/main/java/StockMainAction/model/InstitutionalTraderAI.java`：保留八個 public descriptor 為 tombstone，新增 package-scoped canonical parameter accessors。
- `StockMainAction/src/main/java/StockMainAction/model/InstitutionalProfile.java`：`from(Type)` 保留 descriptor 並 fail closed；新增 package-scoped internal factory。
- `StockMainAction/src/main/java/StockMainAction/model/InstitutionalDecisionSource.java`：Type constructor 使用 internal factory；只有 caller-supplied profile source 可由 public `profile()` 讀回。
- `docs/architecture/adr-career-information-boundary-e3a7.md`、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、本 Phase 文件。

## Acceptance Criteria

1. 原八個 public `Type` getter descriptor 和 `InstitutionalProfile.from(Type)` descriptor 保留，但每個 no-session call 都 fail closed，不回傳 canonical policy values。
2. `InstitutionalDecisionSource(Type, Random)` 仍以原 canonical constants 正常作決策；對該 source 呼叫 public `profile()` 會 fail closed。不能透過這三條路徑的組合讀回 canonical profile。
3. 使用 caller-supplied `InstitutionalProfile` 建立的 source，原有 `profile()` readback 保持等值與可用。
4. 決策、冷卻、下單、隨機數消耗、Legacy/Sandbox model roster 與 Career capture gate 的 production routes 均未被改寫；不宣稱外部直接呼叫 no-session API 的 runtime 相容。
5. 對應來源/API callsite inventory、production compile 與獨立 Reviewer 檢查完成；未解 P0/P1 不得標記完成。

## Test Strategy

- 本切片不新增或執行測試。
- 以 source/callsite inspection 核對所有 canonical read paths、caller-supplied profile 路徑、同一組內部常數與 Career persistence gate。
- 執行 `mvn -q -DskipTests compile` 作 production compile；執行 whitespace/source diff checks 與獨立 Reviewer。
- 未由動態測試證明各 tombstone 呼叫的例外、Legacy/Sandbox model 行為與 seed/決策 parity；列為殘餘風險。

## Expected Evidence

- AC1–3：public tombstone 與 package-scoped internal factory/guard source；無 session getter 使用點清單。
- AC4：InstitutionalDecisionSource 計算與 actor production caller 未變，Career formal capture 仍拒絕。
- AC5：production compile 結果、精準 whitespace/source checks 與獨立 Reviewer 結果。

## Risks

- 外部 Legacy/Sandbox caller 未知；原 descriptor 保留連結能力，但直接執行會收到 `IllegalStateException`。
- 內部 Java package、反射、反編譯不受此邊界保護。
- 未動態驗證 Legacy/Sandbox profile compatibility 與相同 seed 的決策／RNG parity。
- 本 Phase 不代表 Career live actor strategy、整體 owner DTO、E3A Gate A/B 或存檔完成。

## Rollback

若 internal factory 不能建出與原 canonical values 相同的 profile，停止開放相關 Career public query；回復 public direct value semantics 時，必須同步重新標記 E3A.7 此 API boundary 為 open，並保持 Career startup/persistence fail closed。

## Open Questions

- Bounded repository scan 沒有找到 production caller；未知 repository 外 caller 不在本 app 的已知支援介面範圍。若未來發現 caller 依賴舊 no-session 直接讀取語義，依 Reopen Trigger 重開 ADR/Phase。
- 動態相容性、外部呼叫端與任意同 JVM code 威脅不在本 Phase 證據範圍，保留為 P2 residual。

## Implementer Boundary

只修改上述三個 model source 與列明的 E3A.7 documents；不得變更策略數值、決策行為、Career startup/persistence、其他 actor owner 或 UI。若 caller-supplied `InstitutionalProfile` 行為不能與 canonical Type route 分離，停止並重新開啟 ADR。

## Completion Evidence

- `mvn -q -DskipTests compile` 通過。Source scan 確認 canonical profile 的內部建置只經 `InstitutionalProfile.forDecisionEngine(Type)`；Type public numeric getters、`InstitutionalProfile.from(Type)` 與 Type-created `InstitutionalDecisionSource.profile()` 都 fail closed；caller-supplied profile constructor/readback 保留。
- No tests were added or run. Career dynamic denial、Legacy/Sandbox external-call failure 與 same-seed behavior parity 未作 runtime 驗收。
- 獨立 Reviewer PASS，無未解 P0–P3。E3A.12 接受已採納的 no-session tombstone 行為，並將未知 repo 外 caller／動態相容性列為 P2 residual；未發現需保留舊語義的 repo caller。Career persistence 仍由 E3A parent gate fail closed。
