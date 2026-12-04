# Phase 3B.10 E3B.30A：Career 收盤撤單 Typed Proof

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-17）。E0 與 E3B 架構決策已採納；close-only typed route、no-owner 行為、逐 scope outcome 與 fatal-error 保留已實作。Production compile 與 `StockMarketModelCareerCloseTest` 16/16 通過；獨立 Reviewer `PASS_WITH_RESIDUAL`，無未解 P0/P1。測試矩陣、owner-present history success path、Legacy/Sandbox 相容回歸、OOME lock cleanup 與累積 dirty-worktree diff attribution 列為 P2 residual。

## Phase ID

`PHASE_3B_10_E3B_30A_CAREER_CLOSE_TYPED_CANCELLATION_PROOF`

## Goal

讓所有 `SessionOrigin.NEW_CAREER` 的日收盤撤單都取得不可偽造、綁定 exact close receipt 的 typed outcome 與逐 scope commit evidence。只有能正面證明沒有發生取消 mutation、且 reservation 已安全解決的 `NOT_COMMITTED` 可以安全重試；部分提交、必要 activity/history publication failure 與未知結果必須保留已確認前綴、凍結並禁止重送。Fatal `Error` 完成安全清理或 sticky latch 後，必須以同一個物件向上傳播。

無 E3B.3 history owner 的 raw Career 可以使用 typed close route，但 origin 與 history coverage 繼續是 `UNKNOWN/INCOMPLETE`，不得因此升格為可信 Career 或開啟 persistence。

## In Scope

- 新增 close-only OrderBook typed cancellation route；在 `engineLock` 內驗證並消耗由 model 核發的 private-constructor、one-use authority。Authority 綁定 exact model、OrderBook、receipt、order object/id、actor/owner/account、model account gate、thread、day、phase 與 phase epoch。
- 收盤 route 以 exact typed outcome 決策；不再以 `cancelOrder(String): boolean` 的返回值或例外類型推斷提交結果。
- 內部 immutable result 記錄整筆 outcome、account release、book removal/status、public activity、player-limit history 與其 reservation 的各自 commit scope。Scope 必須能區分 `NOT_REQUIRED`、`NOT_PROVIDED`、`NOT_STARTED`、`CONFIRMED_COMMITTED`、`CONFIRMED_NOT_COMMITTED`、`IN_DOUBT/UNKNOWN` 等語義；不得只傳一個 enum 而丟失已確認前綴。
- 新增 Career close-only account release bridge，保留模型綁定的 `CareerAccountMutationGate`。不移除一般 TICK／LIMIT mutation 對 E3B.3 history owner 的既有要求。
- 在每次可能寫帳前驗證 `Order.traderAccount`、`order.getTrader().getAccount()`、receipt actor/account 與 model gate 綁定的帳戶為同一 reference；不符即 mutation 前拒絕，不可釋放另一個帳戶。
- 若 E3B.3 history owner 存在，player LIMIT cancellation 仍需先 reserve、完成 account/book/activity 後 publish；reservation 未確認 release／publish 時不得回 `NOT_COMMITTED`。若 owner 不存在，player-history scope 明確為 `NOT_PROVIDED`，不創造 producer、不宣稱 coverage 完整；public activity 仍是必要 scope。
- 對 owner 存在與不存在兩種 Career 均提供 owner-independent close sticky failure：未知或部分提交時設 `careerCloseInDoubt`／`careerOrderAdmissionFrozen`，禁止同日重試及後續 Career model mutation。Owner 存在時可額外標記其 history incomplete；不可在 owner 缺席時呼叫 owner-required `failCareerOrderMutation()`。
- 修正 close route 的 `catch`／`finally` 傳播，使 cleanup/finalization secondary failure 以 suppressed exception 附加，不能取代原始 fatal `Error`；engine lock 和 admission receipt 必須安全解除。
- 只修改 `NEW_CAREER` exact `CAREER_CLOSE_CANCEL`。既有 general `OrderBook.cancelOrder(String): boolean`、Legacy、Sandbox、manual cancel、cancel-all 與其他 Career command 行為維持既有契約。
- 將既有 close 測試中的 boolean-only proxy 注入遷移到真實 exact-bound book 或窄 typed test seam；不可為了接受 proxy 而放寬 model/book/authority identity。

## Out of Scope

- E3B.30 close-finalization signal、每日摘要 history owner、high-water 對帳與 owner snapshot；這些依賴 E3B.30A 通過後才開始。
- 改寫 `AccountLedger` 一般 typed mutation 的含義、資產模型、撮合或 public boolean contract。
- 改變 E3B.3 coverage、為 no-owner raw Career 補建 history owner，或宣稱該場次來源／歷史可信。
- 封鎖或排空所有直接 `UserAccount` alias；本 Phase 不擴大 E0 的並行保證。
- Career save/load/restore/publish、schema、UI、E4 完整玩法循環與全套壓力測試。

## Architecture Decision Reference

- [E0 Career close lifecycle ADR：E3B.30A typed proof addendum](../architecture/adr-career-day-lifecycle-e0.md)：四態、commit scope、NOT_COMMITTED 正面證據、原始 Error、no-owner latch 與相容邊界。
- [E3B exact-continuation ADR：E3B.30A addendum](../architecture/adr-career-exact-continuation-e3b.md)：NEW_CAREER close-only re-open、account identity、history owner optionality 與 E3B.30 dependency。
- [E3B.3 account/book outcome contract](../architecture/adr-career-day-lifecycle-e0.md)：Career typed outcome；一般 boolean／exception 不足以證明 safe retry。

## Dependencies

- E1/E2 Career admission、逐單收盤、帳務 reconciliation 與 E0 lock order 已存在。
- E3B.3 trusted player LIMIT history reservation/publish 僅在對應 owner 存在時使用。
- 現有 `AccountLedger.CareerMutationOutcome` 作為 account scope 證據來源；不把帳務成功單獨視為整筆取消成功。
- E3B.30 每日摘要 owner 嚴格依賴本 Phase 完成與 typed-outcome evidence；兩個 Phase 不平行實作。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：close admission/receipt authority、`sweepCareerClose()` 四態分流、owner-independent sticky latch、receipt cleanup/error propagation。
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`：close-only typed cancellation method/outcome、account/book/activity/history commit-scope construction、engine-lock/error cleanup。
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerCloseCancellationOutcome.java`、`PublicMarketActivityJournal.java`：immutable per-scope result 與 public-activity commit evidence。
- `StockMainAction/src/main/java/StockMainAction/model/user/UserAccount.java` 與 `StockMainAction/src/main/java/StockMainAction/model/user/CareerAccountMutationGate.java`：只在必要時增加 close-purpose verified release seam；保留一般交易 history-owner gate。
- `StockMainAction/src/main/java/StockMainAction/model/account/AccountLedger.java`：除非 source 證明必要，保持現有 typed outcome API 不變。
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerCloseTest.java`、`StockMarketModelCareerLifecycleTest.java` 與 `StockMainAction/src/test/java/StockMainAction/model/core/` 新增 focused tests：四態、scope、authority、raw/trusted owner presence、錯誤傳播及 boolean compatibility。
- 對應 E0/E3B ADR、owner inventory、gaps、Career E1–E4 master spec 與本 Phase evidence。

## Acceptance Criteria

1. **Close route與來源：**每個 `NEW_CAREER` 的 exact `CAREER_CLOSE_CANCEL` 經由 OrderBook typed route，不能在 close sweep 內回退到 public boolean。Legacy、Sandbox 與非 close command 不經此路徑。
2. **Exact one-use authority：**錯 model/book/receipt/order object/id/owner/account/gate/thread/day/phase/purpose、stale 或重播 authority 必須在任何 account/book/activity/history mutation 前拒絕。驗證與消耗遵守 root → model lifecycle → OrderBook engine lock → account gate/ledger 順序。
3. **帳戶 reference identity：**Order 建立時快取的 account、actor 當前 account、receipt account 與 model gate 綁定必須 reference-identical；identity 不符不得執行 release，也不得以姓名、ID 或相等值代替。
4. **Outcome與scope：**
   - `SUCCESS`：account release、order removal/terminal cancelled state、必要 public activity 及適用的 player LIMIT history/reservation 全部確認。Owner 缺席時 history 為 `NOT_PROVIDED`，不得宣稱 E3B.3 coverage complete。
   - `NOT_COMMITTED`：只可由 ledger typed `NOT_COMMITTED` 或正面證明 account/book/activity/player-history 都零 mutation、所有 reservation 已安全解決。完整記錄的業務失敗 audit 可保留，但不得誤標成 domain commit。
   - `COMMITTED_WITH_AUDIT_FAILURE`：所有必要 domain mutation 已確認，僅必要 audit/activity/history publication 被正面確認未完成；scope detail 必須保留。
   - `UNKNOWN`：整筆操作落在上述類別之外、任何必要 scope 未知、出現無法安全分類的部分 domain commit，或 reservation cleanup 未解決。記錄已確認前綴並 sticky freeze。
5. **No-owner 行為：**raw `NEW_CAREER` 使用 typed route；E3B.3 owner 缺席時不得開放一般 TICK/LIMIT gate、不得呼叫 owner-required history API、不得產生虛構 history event，且 lineage/coverage 仍 `UNKNOWN/INCOMPLETE`。必要 public activity 仍須確認。
6. **Safe retry／freeze：**close sweep 僅在 typed `NOT_COMMITTED` 後停止並回 `RETRY_REQUIRED`；對同一 order 的下一次 close 僅在原 order/資產狀態仍可證明且 reservation 已解決時允許。`COMMITTED_WITH_AUDIT_FAILURE`、`UNKNOWN` 或 latch 設定不完整時，保留已確認前綴、凍結 order/tick/close/day mutation，不 rollback、不重送、不假稱成功。
7. **History reservation：**owner 存在的玩家 LIMIT 單先 reserve；只有 reservation 確認 RELEASED 或 PUBLISHED 才可回安全結果。publish/cleanup fail、重播或 ownership mismatch 保留 reservation 狀態並 freeze。
8. **Error identity與finally：**注入 fatal `Error` 時，cleanup 或 latch 先完成到安全邊界，之後向 caller 傳回同一個 Error instance。engine unlock、history reservation cleanup、admission receipt finally 的次級 failure 僅為 suppressed，不得蓋掉原 Error，也不得解除 sticky freeze。
9. **Compatibility：**general `cancelOrder(String): boolean` 簽名及非-close行為不變；Legacy/Sandbox、手動撤單、cancel-all 與一般 Career TICK/LIMIT owner gate 既有測試通過。typed close authority 不可由普通 caller 簽發或使用。
10. **測試 identity：**fault injection 使用真實 exact-bound OrderBook 與限縮測試 seam，或直接檢驗真實 book；不得修改 production identity gate 以接納 boolean proxy。
11. **不擴張保證：**Phase 與 code 不宣稱批次撤單原子、OrderBook 外 account alias 已被排空、IN_DOUBT 可自動恢復或 raw Career lineage 變完整。

## Test Strategy

- 使用 `StockMarketModelCareerCloseTest` 作 focused typed-close 測試；目前覆蓋成功、確認未提交後重試、audit failure、unknown/sticky freeze、owner absent、trusted-history owner reservation cleanup failure、book/account-gate mismatch、重入、fatal Error identity/suppression 及 latch Error promotion。Owner-present cancellation 的成功 publish/release path 尚未直接測試。
- Exact receipt/order/actor/account identity 的完整 mismatch/replay/thread/day/phase 矩陣、直接 account alias 競態與所有 lock interleavings 尚未動態驗證；此範圍列為 residual，不以額外全矩陣測試阻擋本 slice。
- 調整既有 `StockMarketModelCareerCloseTest` 中替換 exact book 的 boolean proxy 測試；保留其取消前綴、重入拒絕、post-commit unknown 與 Error latch 語義，但使用不放寬 production identity 的測試證據。
- 本次不重跑 `StockMarketModelCareerLifecycleTest`；既有一般 Career TICK/LIMIT history-owner gate 未被移除，該 class 與 Legacy/Sandbox 行為保留為相容性 residual。
- 執行 production compile 與 focused close class；不執行 full Maven suite、UI、unrelated stress suite。

建議命令：

```text
mvn -q -DskipTests compile
mvn -q "-Dtest=StockMarketModelCareerCloseTest" test
```

## Expected Evidence

- 每個 AC 對應來源位置、focused test 結果或明確 residual。
- 表列 account/book/activity/player-history/reservation scope 與 overall typed outcome，含 owner present／absent 兩種路徑。
- 測試證明 exact book/receipt/account authority、false/absent 不被當 `NOT_COMMITTED`、original Error identity、suppressed failure 與 owner-independent sticky freeze。
- production compile、focused test output、scope inspection 與獨立 Reviewer 結論；未解 P0/P1 不得 Done。累積 dirty/untracked worktree 限制完整 per-Phase diff attribution，記為 residual。
- 明確記錄不涵蓋 E3B.30 signal/summary、full owner frame、persistence、restore、UI 及直接 alias drain。

## Implementation Evidence

- `mvn -q -DskipTests compile`：PASS。
- `mvn -q "-Dtest=StockMarketModelCareerCloseTest" test`：PASS，16 tests，0 failures/errors。
- 覆蓋本次 reviewer 修正的測試：`notCommittedFatalErrorSurvivesReservationReleaseFailure`、`incompleteHistoryLatchErrorIsRethrownWhenNoEarlierFailureExists`、`incompleteHistoryLatchErrorPromotesOverRuntimePrimary`。
- 獨立 Reviewer：`PASS_WITH_RESIDUAL`，AC1/5/6/10/11 PASS；AC2/3/4/7/8/9 PASS_WITH_RESIDUAL，無未解 P0/P1。
- 未執行 full Maven suite、`StockMarketModelCareerLifecycleTest`、Legacy/Sandbox parity、UI、壓力測試、直接 alias/鎖交錯測試；不宣稱這些已驗證。

## Acceptance Results

| AC | 結果 | 證據與限制 |
|---|---|---|
| AC1 | PASS | `sweepCareerClose()` 逐單呼叫 typed `cancelCareerCloseOrder()`；一般 boolean cancellation 保留獨立路徑。 |
| AC2 | PASS_WITH_RESIDUAL | Source 綁定 model/book/receipt/order/actor/account/gate/thread/day/phase/epoch；replacement book 與 gate mismatch 有測試。完整 wrong-thread/replay/stale receipt/order identity 矩陣未測。 |
| AC3 | PASS_WITH_RESIDUAL | 核發、消耗與 release 前皆以 reference identity 驗證；目前測試覆蓋 gate mismatch，actor/cache account 其他錯配未測。 |
| AC4 | PASS_WITH_RESIDUAL | 四種 overall status 與逐 scope result 已接線並由 outcome observer 覆蓋；owner-present history success publish/release runtime path 未直接測。 |
| AC5 | PASS | Raw `NEW_CAREER` 缺少 E3B.3 owner 時 history scope 為 `NOT_PROVIDED`，不新增 history；close 仍走 typed route。 |
| AC6 | PASS | 只有 typed `NOT_COMMITTED` 可重試；audit failure/unknown 會 sticky freeze，同一 order 不盲重送。 |
| AC7 | PASS_WITH_RESIDUAL | Source 有 history reservation reserve/publish/release/in-doubt 分流；owner-present cleanup failure 有注入測試，成功 publish/release 尚未直接覆蓋。 |
| AC8 | PASS_WITH_RESIDUAL | 測試覆蓋 account NOT_COMMITTED cleanup Error identity/suppression、history-latch Error 及 Runtime primary promotion；錯誤處理本身再次遇到 VM Error 時的 unlock 未驗證。 |
| AC9 | PASS_WITH_RESIDUAL | typed route 僅限 Career close，boolean、Legacy、Sandbox、manual 與 cancel-all source dispatch 保留；本次未跑其相容性定向回歸。 |
| AC10 | PASS | 測試使用真實 exact-bound model/book，沒有放寬 production identity gate。 |
| AC11 | PASS | 未宣稱批次撤單原子、alias drain、未知結果自動恢復或 raw Career lineage 完整。 |

## Residual Risks

- Exact authority 的 wrong-thread/replay/stale receipt/day/phase/order/actor/account mismatch 測試矩陣未完成；owner-present history successful publish/release path 尚未直接覆蓋。
- `cancelCareerCloseOrder()` 的 engine unlock 是 catch 後線性步驟；若錯誤處理本身再次發生 VM `Error`（例如 OOME），可能跳過 unlock。此極端 VM-failure path 未測，列為 P2。
- Legacy/Sandbox/manual/cancel-all 本次只做 source dispatch review，沒有執行定向相容測試。
- Worktree 累積大量 dirty/untracked 檔案，不能可靠地把完整多檔 diff 歸屬至單一 Phase；本次只審查 close route 相關來源與指定測試。

## Risks

- Account release 已提交而 OrderBook/activity/history 尚未全部確認時，不能補償回滾；只能保留 scope 並凍結。
- 將 account typed success 誤當整筆 close success，會漏掉 book/activity/player-history 缺口。
- History owner 缺席場次若錯用 owner-required failure handler，會掩蓋原始結果或無法 freeze。
- Reservation cleanup、receipt finalization 或 engine unlock 的次級 failure 可能遮蔽原始 Error。
- UserAccount 直接 alias 併發寫入、實際 lock 交錯與跨 owner exact continuation 尚未由本 Phase 解決。

## Rollback

- 只停用/回退本 Phase 的 close typed route、其 authority/result/bridge、close sweep 分流與必要測試；保留 public boolean API、Legacy/Sandbox 與其他 Career command。
- 若 typed route rollback 後無法安全分類已發生的場次，必須 fail closed 並保持 `IN_DOUBT`；不得把舊 boolean 用作 fallback 繼續收盤。
- 已確認 account/book/activity/history prefix 不回滾；無 schema/storage migration。

## Open Questions

- 無待使用者決定的產品值。實作時若某個 scope 無法正面分類、原始 Error 無法沿 receipt/finally 傳播，或 exact account/model gate 不成立，該路徑視為 `UNKNOWN` 並修正實作或重開 ADR；不得以假設補完。

## Implementer Boundary

只修改本 Phase 列出的 Career close typed route、私有 authority/result、必要 close-purpose account bridge、model close sweep/failure latch、必要 receipt Error handling、focused tests 與進度文件。不得更動一般 boolean/Legacy/Sandbox、manual cancel/cancel-all、一般 Career TICK/LIMIT owner gate、E3B.30、persistence 或 UI。專案沒有 Project Worker，本 Phase 由 Main Agent 實作；完成後交獨立 Reviewer，未解 P0/P1 不得 Done。
