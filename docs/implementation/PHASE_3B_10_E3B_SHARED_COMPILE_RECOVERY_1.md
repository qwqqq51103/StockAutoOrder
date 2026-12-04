# Phase：E3B Shared Owner Compile Recovery 1

## 狀態

`DONE_WITH_RESIDUAL_RISK` — 實作、定向驗證與 AC9 文件複審已完成；獨立 Reviewer 無未解 P0/P1。本 Phase 獨立於 E3B owner 編號，不占用下一個 owner slot。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3B_SHARED_COMPILE_RECOVERY_1`
- **Goal：**修復目前阻擋 E3B owner source 編譯的既知型別、helper 與受限 permit visibility 問題，同時保留撮合、owner DTO、capture lock／authority、enum collection 與 Career fail-closed 語義。

## In Scope

1. E3B.5 `CareerOrderBookOwnerSnapshot` 改用既有 top-level `model.core.MatchingMode`。
2. E3B.13 `StockMarketModel` 修正 `Map` 型別引用。
3. E3B.7 `SimulationOwnedPublicIntelligenceJournal.CareerOwnerState` 加入 private static enum map/set defensive-copy helper，保留 enum 順序、sparse/empty collections 及既有 nullable map value semantics。
4. E3B.6 permit 提供受限的 public `captureUnderEngineLock` bridge，保留 constructor/issuance 私有邊界與所有既有 validation。
5. E3B.14 不公開 `revoke()`；刪除 OrderBook 內跨 package 的 revoke 呼叫，沿用 StockMarketModel 既有 revoke/unlock finally。
6. 更新本 Phase、相關 E3B.5/.6/.7/.13/.14 Phase 紀錄、owner inventory、gaps 與 E3 master compile evidence。

## Out of Scope

- 新增 NPC owner、DTO、restore、all-owner frame、Career save/load/publish、E3C 或 E4。
- 撮合、交易結果、owner 欄位、sequence、retention、event/news 或 Legacy/Sandbox 行為變更。
- 解決本 Phase 未列出的 compile error；發現新 blocker 時記錄並停止，不擴大 Scope。
- 原生 UI、完整 Maven suite、runtime soak、fault injection 或無關程式碼整理；只跑下方列明的定向測試。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)
- [E3B owner capture compile bridge ADR](../architecture/adr-e3b-owner-capture-compile-bridge.md)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)

本 Phase 沿用 E3B trusted owner／capture boundary，不改 owner schema。受限 public bridge 的範圍、替代方案、回退與 reopen triggers 以新 ADR 為準。

## Dependencies

- E3B.5、E3B.6、E3B.7、E3B.13 與 E3B.14 目前 source 已存在工作樹。
- 現有 root/model/book permits、Career quiescent gate、`orderBookLock` 與 `engineLock` ownership。
- 不需新增產品決策；E3B.18 owner slice 不在本 Phase。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/CareerOrderBookOwnerSnapshot.java`
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/CareerPublicMarketActivityCapturePermit.java`
- `StockMainAction/src/main/java/StockMainAction/model/CareerTransactionHistoryCapturePermit.java`（僅確認 revoke 保持非 public）
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerCaptureTest.java`：三個 setup 改由 `GameSessionRuntime.openCareerMarket(generation, day)` 使用正式 Career root API。
- E3B.5/.6/.7/.13/.14 Phase records, `docs/architecture/adr-e3b-owner-capture-compile-bridge.md`, `docs/architecture/gaps.md`, `docs/architecture/career-continuation-owner-inventory.md`, E3 master spec。

## Acceptance Criteria

1. `CareerOrderBookOwnerSnapshot` 對 MatchingMode 的所有引用解析到 `model.core.MatchingMode`；不新增 enum、不改撮合分支或 DTO 欄位。
2. StockMarketModel Map 引用可編譯；collection/owner semantics 不變。
3. CareerOwnerState 之 enum maps/sets 使用 defensive immutable copy；來源 mutation 不影響 state，呼叫端不能 mutate state collections。
4. Enum map/set 保留 enum natural iteration order、sparse keys、empty set/map；map null values 不被不必要地拒絕；不使用 `Map.copyOf`。
5. E3B.6 public capture bridge 只接受有效 permit，保留 exact book、issuing thread、engine lock、model lifecycle、`orderBookLock`、root identity、stamp、active/one-use 驗證及 owner finally revoke。
6. E3B.14 不新增 public revoke；root/model permits 仍由既有 owner finally 清理，即使 capture 失敗亦如此。
7. `StockMainAction/` 的 `mvn -q -DskipTests compile` 通過。若仍有未列 blocker，記錄完整錯誤與 owner，停止且不擴大修復。
8. `CareerStorageCapability` 保持 `UNSUPPORTED`；不新增 save/load/restore/publish 或通用 Career query。
9. ADR、Phase、E3 owner inventory、gaps、master progress 對應當前實際 compile/test 結果；Reviewer 無未解 P0/P1。

## Test Strategy

- 本 Phase 不新增 JUnit test、不跑完整 suite、UI 或 runtime soak；只修正既有 capture test fixture 的三個過時 direct model lifecycle 呼叫，改走 session root。
- 執行一次 `mvn -q -DskipTests compile`，作為修復目標的必要 gate。
- Compile 通過後，執行最多五個既有定向 test classes：root capture/lifecycle、journal boundary、OrderBook activity journal、NoiseTrader capture 與 AccountLedger key guard。若 compile 仍失敗，停止，test 不執行。
- 執行 scoped `git diff --check`，並由獨立 Reviewer 檢查 permit/public visibility、enum collection copy、failures 的 revoke/unlock 路徑與 scope。
- 未執行的 runtime lock/replay 與 Legacy/Sandbox parity 明確保留為 residual，不標 PASS。

## Expected Evidence

- Maven compile 的成功結果；若失敗，列出修復後 compiler 實際剩餘 blockers。
- 五個受影響測試類別的結果（若 compile 通過）。本次實際為 5 類別、22/22 通過。
- 對 AC1–9 的 source/diff 對照、enum map/set order/null/copy evidence、permit cleanup evidence；AC9 文件同步完成後由 Reviewer 確認。
- 獨立 Reviewer 結論、scoped whitespace 結果、rollback 與 residual。

## Implementation Evidence（2026-11-14）

- `mvn -q -DskipTests compile`：PASS。
- 定向測試：`GameSessionRuntimeCareerCaptureTest` 8/8、`SimulationOwnedPublicIntelligenceBoundaryTest` 3/3、`PublicMarketActivityJournalTest` 9/9、`GameSessionRuntimeCareerNoiseTraderDecisionOwnerTest` 1/1、`AccountLedgerCareerOrderMutationAuthorizationTest` 1/1；合計 22/22。Capture test 的三個 market-open setup 已改用正式 `GameSessionRuntime.openCareerMarket(generation, day)` root API，沒有變更 production lifecycle behavior。
- Source scope：使用 top-level `MatchingMode` 與 qualified `Map`；`CareerOwnerState` 以 EnumMap/EnumSet + unmodifiable wrappers defensive-copy，保留 enum 順序與 map null-value 能力。E3B.6 public capture bridge 保留有效 permit/identity/lock/stamp/one-use checks；E3B.14 revoke 仍非 public，由 `StockMarketModel` owner finally 執行。
- `git diff --check` 在 `StockMarketModel.java:2585` 報告一行既有、與本 Phase 無關的尾端空白；沒有為此修改該行。限定新 ADR/Phase 的 trailing-whitespace scan 無命中；整體 dirty worktree 無法由 Git HEAD 完整歸屬。
- Runtime permit replay/lock/failure variants、E3B.6/E3B.14 capture route 動態驗證、enum helper 的直接 null/order/mutation test、Legacy/Sandbox parity、完整 Maven suite 與 UI 均未執行。Terra Max 獨立 Reviewer 於 AC9 文件複審確認各 Phase、master、inventory、gaps 與 GDD 狀態同步，無未解 P0/P1；Phase 為 `DONE_WITH_RESIDUAL_RISK`。

## Risks

- Public permit bridge 若漏掉任何 exact lock/thread/root/stamp/one-use validation，會擴大 trusted capture boundary。
- Enum collections 若轉 HashMap/`Map.copyOf`，可能改變 null/value 或 iteration order。
- 刪除 OrderBook revoke 若 model owner finally 未覆蓋所有 exit paths，會留下 permit lifecycle gap；需以 source/control-flow review 確認。
- 共用 dirty/untracked worktree 令完整 Git baseline attribution 不可靠；compile 通過不等於 Career continuation 或 playability 完成。

## Rollback

僅回退本 Phase 明列的 type resolution、enum helper、permit bridge/revoke call 與進度文件變更；保留其餘未提交/untracked work。不得回退已發生交易或變更 Career latch/storage capability。

## Open Questions

無待使用者決定。若 source 追蹤發現 permit 另有 owner/finally 路徑，或 enum null/order contract 與 ADR 不符，停止並重開 Architect／Planner。

## Implementer Boundary

只修改本 Phase 明列的 symbols/files 與相應 docs。不得新增 E3B.18 actor owner、runtime behavior、persistence 或 UI。新 public Java bridge 必須完全依 ADR，不得增加其他 public permit operation。
