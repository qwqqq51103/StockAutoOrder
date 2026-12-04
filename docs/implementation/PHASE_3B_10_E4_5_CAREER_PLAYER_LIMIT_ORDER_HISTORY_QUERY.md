# Phase 3B.10 E4.5：Career 玩家限價委託歷史查詢

**狀態：** `DONE_WITH_RESIDUAL_RISK`。

## Goal

提供玩家回顧已收盤日的本人 LIMIT 委託接受、成交、撤銷與拒絕事件，補足盤後研究循環。

## In Scope

- 指定已確認收盤日的 generation-bound Career formal query。
- 經現有 trusted E3B.3 owner capture，投影成 detached、按 owner append 順序排列的玩家資料。
- 只揭露 Architect 採納的玩家自有欄位與固定拒單文案。

## Out of Scope

- MARKET/FOK/NPC 委託歷史、交易價格跨 owner join、raw owner metadata、開盤中部分日回顧、UI、存檔、restore/publish。
- 修改 E3B.3 owner、撮合、事件寫入、freeze 或 Legacy/Sandbox 行為。

## Architecture Decision Reference

- [E3B exact-continuation ADR — E4.5 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e45-career-player-limit-lifecycle-history-query)
- [E0 Career lifecycle ADR — E4.5 addendum](../architecture/adr-career-day-lifecycle-e0.md)
- [E3B.3 Career player LIMIT history owner](PHASE_3B_10_E3B_3_CAREER_PLAYER_LIMIT_ORDER_HISTORY.md)
- [GDD 09 post-market review](../gdd/09-next-phase-gameplay-plan.md)

## Dependencies / Affected Contracts

- 依賴 E3B.3 trusted player LIMIT owner/capture 與現有 root → model lifecycle → OrderBook → engine lock order。
- 新增 application event DTO、`GameSessionRuntime` day-filtered player projection 與 `FormalTradingQueryFacade` query；facade 不接觸 owner snapshot。

## Acceptance Criteria

1. 查詢只接受 trusted `NEW_CAREER`、有效 generation 與有效日期；只查已確認收盤日。較早日可查；當日只有 `AFTER_MARKET` 且 close `COMPLETED` 可查；未收盤／未來／無效日拒絕。
2. `CLOSE_PENDING`（即使查舊日）、stale/closed/untrusted、non-Career/preview、missing/incomplete owner、prepared reservation、in-flight/freeze/IN_DOUBT 與 owner/book mismatch 均 fail closed；既有 mismatch freeze 副作用不變。零事件清單只可代表合法完整已收盤日中沒有 E3B.3 所涵蓋事件。
3. Projection 保留事件 append 順序，並對同一 query 內的 player intent 使用 response-local group ordinal；不得對外露 event/intent sequence。
4. 公開資料限：kind、side、本人 UUID order ID、submitted price、original quantity、day/logical tick、accepted limit price、fill quantity、fill 後 remaining quantity、cancelled quantity 與 adopted cancellation source。拒單原因統一固定文案，不輸出 rejection category 或自由文字。
5. REJECTED 的零值 sentinel 映射為缺值；CANCELLED 的 source `remainingQuantity` 呈現為 `cancelledQuantity`；adjusted limit price 不得標成 actual fill price。自成交造成的兩筆 player order fill 不得合稱兩筆市場成交。
6. DTO/list immutable and detached；不得暴露 CareerId、owner/producer identity/revision/high-water、book/trade sequences、NPC/counterparty data；不改 E3B.3 owner、交易、Legacy/Sandbox 或 Career storage `UNSUPPORTED`。

## Test Strategy / Expected Evidence

Production compile 與獨立窄幅 source review。依使用者要求不新增或執行測試；closed-day empty/success、不同 event kind mapping、self-cross、stale/untrusted/failure 拒絕仍列動態 residual。

## Risks / Rollback

- 把取消前餘量誤呈現成仍在簿數量，或把 adjusted limit price 誤呈現成成交價。
- 把 `ORDER_BOOK_REJECTED` 兜底原因當成安全業務拒絕，或把兩筆 order fill 當兩筆成交。
- 全 owner snapshot 複製成本隨 Career lifetime history 線性增長；本 slice 不截斷事件。
- Rollback 移除新 query/projection/DTO；保留 E3B.3 owner、既有資料、交易與 freeze 語義。

## Open Questions

無新增產品值。MARKET/FOK/NPC history、實際 fill price join、分頁或跨程序 continuation 需另開 ADR。

## Implementer Boundary

只修改 formal DTO/query、runtime projection 與本 Phase/ADR/Gaps/master progress；不得改 owner writer、OrderBook、AccountLedger 或 UI。若 source 不符既有 E3B.3 owner contract，停止相關實作並回報。

## Current Result

- generation-bound facade/runtime 查詢、封閉日閘門與 detached player-safe 投影已實作；`mvn -q -DskipTests compile` 通過。
- 獨立窄幅 source review `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2；Phase Goal 的 P3 文字誤植已更正。
- 依使用者要求未新增或執行測試；日期拒絕矩陣、各 event mapping 與 self-cross 動態情境仍未執行。累積 dirty/untracked workspace 限制完整 Phase diff 歸屬。
