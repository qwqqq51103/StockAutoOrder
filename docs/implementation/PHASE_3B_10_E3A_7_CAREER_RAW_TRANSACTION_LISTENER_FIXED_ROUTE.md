# Phase 3B.10 E3A.7：Career raw Transaction listener 固定路由

## 狀態

`DONE_WITH_RESIDUAL_RISK`。後續 acceptance Phase 以 Career raw-listener sentinel 驗證成交不派送，並確認 GENERAL/News Sandbox 維持 typed → raw → summary 的通知順序；三類 targeted tests 共 22/22，獨立複審無未解 P0–P3。Residual：固定 route 對反射式 `sessionOrigin` 變更尚未動態驗證，且測試檔 untracked，Git 無法重建修改前基線。見 `PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE.md`。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_LISTENER_FIXED_ROUTE`

## Goal

確保 Career 不會將 live `Transaction` 傳給 raw `TransactionListener`，且不受 mutable `sessionOrigin` 影響。

## In Scope

- 只在 `StockMarketModel.notifyTransactionAdded()` 使用既有 `isCareerInformationRestricted()` 控制 raw `transactionListeners` 派送。
- 保留 GENERAL／Legacy／Sandbox 的原派送順序與行為。
- 更新 E3A.7 ADR status、gaps、owner inventory 與本 Phase 證據。

## Out of Scope

- `addTransactionListener()` 註冊 guard、raw history／attribution getters 或其他 getter。
- Typed `PublicMarketTradeListener`、direct `ModelListener.onInfoMessage` 成交摘要、其他 callbacks 或 listener lifecycle/generation。
- UI、撮合、帳務、Career launch、存讀與 persistence。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career 的可信內部分界禁止 raw `Transaction` 成為一般 listener payload；既有 immutable route 是本次唯一 route 判斷。
- `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`：E3A.7 的子切片不代表 Career launch、persistence 或 playable loop 完成。

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` 已固定於 model 建構時。
- raw history／attribution 及 Career listener registration 已有獨立 fail-closed 路徑。
- arbitrary `sendInfoMessage` 與 retail aggregate getter 切片已分別處理；其他 Career listener 路徑仍開放。

## Affected Modules / Files / Contracts

- Production target hunk: `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`，`notifyTransactionAdded()`。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/gaps.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- 本 Phase 文件。既有 dirty hunks 不歸因於本 Phase。

## Acceptance Criteria

1. Raw Transaction listener dispatch 由 immutable Career information route 控制，不依賴 mutable `isCareerSession()`。
2. Career route 不會呼叫 `TransactionListener.onTransactionAdded(transaction)`；typed public projection 路徑不變。
3. GENERAL／Legacy／Sandbox listener 順序與原本派送行為不變。
4. Direct trade-summary callback 與其他 listener paths 不變；不宣稱 ModelListener boundary 或 Gate A 已完成。

## Test Strategy

- 依使用者要求，不新增或執行測試。
- 執行 production compile、source check 與 scoped diff check；不啟動 UI、模擬或完整測試套件。
- Runtime EDT scheduling、listener callback 與 Legacy/Sandbox 動態相容未驗證。

## Expected Evidence

- Source check 顯示 raw listener 唯一 dispatch condition 使用 immutable route；Career route 不呼叫 raw listener，typed projection 和摘要路徑原樣保留。
- Production compile 成功，目標 hunk 與文件更新符合本 Phase scope。
- 獨立 Reviewer 無未解 P0/P1。

## Implementation Evidence and Review

- `mvn -q -DskipTests compile` 成功；source check 確認 raw listener dispatch 使用 immutable Career route，typed public trade projection 與 direct 成交摘要位於原路徑；scoped `git diff --check` 通過。
- 獨立 Reviewer 核對規格、目標 hunk、文件與成交通知呼叫鏈，無 P0/P1，亦無可行動的 P2/P3。
- 未執行測試或 runtime callback 驗證；Legacy/Sandbox 動態相容與 EDT 執行仍未驗收，所以本 Phase 維持 `PENDING_ACCEPTANCE`。

## Risks

- `addTransactionListener()` 註冊 guard 仍透過 `assertRawTransactionAccessAvailable()` 使用 mutable route；本 Phase 的固定 dispatch guard 可確保即使 route 之後變動也不派送 raw transaction，但不改註冊語義。
- Direct public trade-summary `onInfoMessage` 的顯示世代／lifecycle 尚未定義，不在本 Phase 內。

## Rollback

回退 immutable route 條件會重新開放 mutable origin 變動後的 raw Transaction 派送；Career 仍須保持 launch gate，不得宣稱 listener 邊界已完成。

## Open Questions

- Direct 成交摘要的場次世代／lifecycle 語義留待獨立 Phase。
- `OrderSubmissionResult.failureReason` 的安全映射仍未有核准契約，不得由本 Phase 猜定。

## Implementer Boundary

只修改 `notifyTransactionAdded()` 的 raw listener dispatch route 及列明文件；不得重寫 listener API、成交摘要、typed projection、撮合或 transaction control flow。保留所有既有 dirty work。
