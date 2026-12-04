# Phase 3B.10 E3A.7 Gate A：Career OrderBook getter fail-closed

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Career `getOrderBook()` 已依固定資訊路徑拒絕 raw book 存取；既有 Career 測試 fixture 已改走 test-only owner accessor。Career Controller、存檔與 restore 仍維持關閉。

## Phase ID 與目標

- **Phase ID：** `PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_GETTER_FAIL_CLOSED`
- **Goal：** 阻止一般 Career 呼叫端透過 `StockMarketModel.getOrderBook()` 取得 live OrderBook 及其訂單持有人參照，同時保留 Legacy／Sandbox 的既有 getter 語義。

## 範圍

### In Scope

- `StockMarketModel.getOrderBook()` 依 `isCareerInformationRestricted()` 在回傳物件前 fail closed。
- 只在測試程式中透過既有 `CareerModelTestAccess` 反射取得 Career fixture 的 OrderBook，保留原有 fixture assertions 與委託簿操作。
- 更新 E3A.7 ADR、owner inventory、gaps 與本 Phase 狀態。

### Out of Scope

- 不遷移所有剩餘 production consumers；OrderViewer、滑價設定、matching-engine setup 等 Career-ineligible paths 繼續阻止 Career 啟動。
- 不新增 public／package runtime raw-book escape hatch，不改撮合、帳務、訂單、存檔、restore、UI 或 session publication。
- 不增加測試案例、不執行測試套件、不做 runtime／原生 UI 驗收。

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)：Career 使用固定資訊路由拒絕 raw owner alias；不以新的通用 raw accessor 取代。
- [E3A.7 raw information boundary parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)

## Dependencies

- 依賴已完成的 `getTraderSnapshots()` Career denial 與 Controller `onOrderBookChanged()` consumer isolation。
- Career `GameSessionSnapshotService`、restore/publish、Controller startup 仍由各自 Gate 保持不可用；本 Phase 不解除它們。
- G-06、News、Event、Career trade command 的 OrderBook owner injection 使用 constructor-owned reference，不能改由公開 getter 回讀。

## Affected Modules／Files／Contracts

- Production：`StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- Test fixture helper：`StockMainAction/src/test/java/StockMainAction/model/testing/CareerModelTestAccess.java`
- Existing Career fixtures：`StockMarketModelCareerCloseTest`、`StockMarketModelCareerLifecycleTest`、`StockMarketModelCareerMutationAdmissionTest`、`CareerCapturePermitTest`、`GameSessionRuntimeCareerCaptureTest`、`PlayerOrderBookExposureQueryTest`、`GameSessionRuntimePlayerResearchTest`
- Contracts：Career raw getter throws `IllegalStateException`; Legacy／Sandbox receive the same model-owned OrderBook instance. Test-only reflection helper is not a production capability.
- Design/status：E3A.7 ADR、`career-continuation-owner-inventory.md`、`gaps.md`、raw-boundary parent Phase。

## Acceptance Criteria

1. Career fixed information route is checked before `getOrderBook()` returns a raw reference.
2. General route behavior and object identity remain unchanged; the method is not made final.
3. No new production raw-book escape API is introduced; the test fixture helper exists only in `src/test`.
4. Existing Career fixture source no longer depends on the public getter. The DIRECT/GENERAL EventPolicy fixture and the Legacy Lifecycle getter remain unchanged.
5. Career Controller, save/load/restore and Gate A/B are not represented as enabled or complete.
6. All seven adopted information rules remain in force; no Career public facts or transaction behavior change in this slice.

## Test Strategy 與 Expected Evidence

- `mvn -q -DskipTests test-compile`：只編譯 production 與既有 test sources，不執行測試。
- Scoped source check：確認 Career test fixtures no longer call the public raw getter；確認 Lifecycle 唯一未替換 getter 是 Legacy path；確認 EventPolicy DIRECT/GENERAL fixture untouched。
- `git diff --check`：檢查本次差異的空白錯誤。
- 不執行 JUnit、runtime callback 或 UI 驗收，遵循本任務避免過度驗證的要求。

## Risks／Rollback

- 未遷移的 Career-ineligible production consumers 現在會收到明確 `IllegalStateException`；Career Controller、OrderViewer、slippage UI、snapshot/restore 不得因此啟用。
- 若回退 getter denial，必須同步保留 Career application gate；不得讓 Career 透過公開 getter 恢復 raw owner 存取。
- Legacy／Sandbox 的 runtime parity 未由本 Phase 動態驗收。

## Open Questions

- 本 getter 沒有未決產品語義。剩餘 Controller/View consumers 與 generation-bound Career launch 需各自 Phase，不得由本 Phase 預設行為。

## Implementer Boundary

只修改本 Phase 列出的 model getter、test-only reflection helper、七個既有 Career test fixtures 及其文件。若必須修改其他 production consumer、公開 DTO、存檔能力、交易或 UI 才能通過編譯，停止並另立 Phase。

## 實作結果

- `getOrderBook()` 在 fixed Career route 拋出 `IllegalStateException`；Legacy／Sandbox 仍回傳原 OrderBook。
- 七個 Career test fixture 類別改由 `CareerModelTestAccess.orderBook()` 取得 fixture owner；沒有新增測試案例。EventPolicy DIRECT/GENERAL fixture 未改，Lifecycle 的 Legacy getter 保留。
- `mvn -q -DskipTests test-compile` 成功（exit code 0），只編譯既有 test sources，未執行測試。來源盤點確認七個 Career fixture 類別不再呼叫 public getter；Lifecycle 僅保留 Legacy getter，EventPolicy DIRECT/GENERAL fixture 未變。剩餘 production raw getter consumers 已記錄於 gaps §2.59，Career 啟動仍封閉。
- Scoped `git diff --check` exit code 0；有 `gaps.md` 換行格式提示，沒有 whitespace error。Independent Reviewer 已完成審查，未發現 P0–P3。Career exception 與 Legacy／Sandbox 行為未動態執行，列為 residual risk；本 source/build Phase 完成，整體 E3A.7 Gate A 仍未完成。
