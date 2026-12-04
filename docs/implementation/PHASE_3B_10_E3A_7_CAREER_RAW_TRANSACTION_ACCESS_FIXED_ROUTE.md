# Phase 3B.10 E3A.7：Career raw transaction access 固定路由

## 狀態

`DONE_WITH_RESIDUAL_RISK`。後續 acceptance Phase 對 Career 五個 raw entry points 與 GENERAL/News Sandbox 相容性執行 22/22 定向測試並經獨立複審。Residual：固定 route 對反射式 `sessionOrigin` 變更尚未動態驗證；相關測試檔 untracked，Git 無法重建修改前基線。見 `PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE.md`。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_FIXED_ROUTE`

## Goal

使 Career raw transaction／attribution 存取拒絕不依賴 mutable `sessionOrigin`，並保留一般場次既有存取。

## In Scope

- 僅修改 `StockMarketModel.assertRawTransactionAccessAvailable()` 的 Career route 判斷。
- 此 helper 被 `addTransactionListener()`、`getTransactionHistory()`、`getRecentTransactions()`、`getTransactionAttribution()`、`getTransactionAttributions()` 五個入口共用。
- 保留原拒絕例外類型／訊息及所有呼叫端的既有方法簽章。
- 更新 E3A.7 ADR status、gaps、owner inventory 與本 Phase 證據。

## Out of Scope

- Career-safe 替代 DTO、PlayerResearch、公開成交 tape 或交易摘要。
- OrderBook、Controller/UI、其他 NPC getter、ModelListener callbacks、listener generation/lifecycle。
- Career capture/save/load/restore/publish、存檔格式及 persistence backend。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career 一般呼叫端不得取得 raw Transaction 或 attribution；information route 在 model 建構時固定。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`：raw transaction/history/attribution 屬 Gate B 拒絕範圍，須與已遷移可信 consumers 分開處理。

## Dependencies

- `isCareerInformationRestricted()` 是 final-backed route；Career raw listener dispatch 已另以該 route 隔離。
- Career persistence 尚未啟用，現有 snapshot capture 保持 fail closed。

## Affected Modules / Files / Contracts

- Production target hunk: `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`, `assertRawTransactionAccessAvailable()`。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/gaps.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- 本 Phase 文件。既有 dirty hunks 不歸因於本 Phase。

## Acceptance Criteria

1. 上列五個入口仍在新增 listener 或讀取 journal/index 前呼叫共用 guard；Career 固定 route 呼叫時拋出既有 `IllegalStateException`。
2. 判斷不依賴 mutable `isCareerSession()`／`sessionOrigin`。
3. GENERAL／Legacy／Sandbox 保留原有 raw listener registration、history/recent history 與 attribution access 行為。
4. 不建立未核准的 Career 替代值，不擴及 listener generation、UI 或 persistence。

## Test Strategy

- 依使用者要求，不新增或執行測試。
- 執行 production compile、caller/source check 與 scoped diff check；不啟動 UI、模擬或完整測試套件。
- Runtime denial 與 Legacy/Sandbox 動態 parity 尚未驗證。

## Expected Evidence

- Source check 顯示 guard 使用 immutable route，且仍位於各 raw accessor 的資料讀取／listener add 前。
- Compile 成功，目標 hunk 和文件更新符合 scope。
- 獨立 Reviewer 無未解 P0/P1。

## Implementation Evidence and Review

- `mvn -q -DskipTests compile` 成功；source check 確認五個入口仍共用 guard，predicate 使用 immutable route，並先於 listener add、journal 或 attribution index 存取；scoped `git diff --check` 通過。
- 獨立 Reviewer 確認無 P0/P1；記錄一項 P2 residual：兩個 Career 測試類別直接讀取目前已受限制的 `getTransactionHistory()`，尚無 test-only owner access，且本 Phase 未執行測試。此為現有測試 access 契約問題，不是 predicate 變更新增的 production defect。
- 未驗證 Career runtime denial 或 Legacy/Sandbox 動態 parity；依使用者要求不執行測試，所以本 Phase 維持 `PENDING_ACCEPTANCE`。

## Risks

- 原始 listener registration 與 accessors 仍是對一般場次公開的 raw API；本 Phase 只確保 Career route 無法透過 mutable origin 變動而開啟這些 API。
- Career public trade/history UX 尚未實作；不得將此 denial 誤作玩家交易紀錄功能完成。
- `StockMarketModelCareerCloseTest` 與 `StockMarketModelCareerLifecycleTest` 目前有 Career fixture 直接呼叫 `getTransactionHistory()`；本 Phase 的 route predicate 不改變新 Career 目前既有拒絕結果，但這些測試讀取方式尚未以 test-only owner access 調整或執行驗證。不得為讓測試使用公開 getter 而放寬 production Career boundary。

## Rollback

回退到 mutable `isCareerSession()` 會使 Career raw transaction／attribution boundary 隨 session-origin 變動而失效；Career startup/persistence gate 必須保持關閉。

## Open Questions

- Career-safe 玩家成交歷史由獨立 public/player DTO 提供，其容量與研究關聯依 PlayerResearch／E4 規格處理。
- 其他 raw model aliases 與 ModelListener payload 仍依 E3A.7 parent Phase 逐一封閉。

## Implementer Boundary

只修改共用 raw transaction access guard 及列明文件；不得改方法簽章、journal ownership、DTO、交易流程或一般 listener 行為。保留所有既有 dirty work。
