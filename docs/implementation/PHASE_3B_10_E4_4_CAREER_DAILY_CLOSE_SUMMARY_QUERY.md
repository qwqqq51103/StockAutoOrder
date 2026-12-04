# Phase 3B.10 E4.4：Career 每日收盤摘要查詢

**狀態：** `DONE_WITH_RESIDUAL_RISK`。

## Goal

讓玩家在收盤後及後續交易日查詢完整、已確認的每日收盤公開事實，支援盤後回顧。

## In Scope

- `FormalTradingQueryFacade` 新增 generation-bound daily close summary query。
- Runtime 沿用 E3B.30 owner snapshot 與 identity/day same-cut 對帳，投影 detached immutable view。
- 每筆只公開 `CareerCloseSummary(day, referencePrice, hadTrade)`；維持日序，保留跨日已確認摘要。

## Out of Scope

- 讀取 `CLOSE_PENDING`、retry／in-doubt／incomplete prefix；raw Career；新增每日摘要欄位、分頁、UI、storage、restore/publish 或其他 owner。
- 調整 E3B.30 owner、close lifecycle、Legacy/Sandbox 或市場規則。

## Architecture Decision Reference

- [E3B exact continuation ADR — E4.4 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e44-career-daily-close-summary-player-query)
- [E0 Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [E3B.30 close-summary owner Phase](PHASE_3B_10_E3B_30_CAREER_CLOSE_SUMMARY_HISTORY.md)

## Dependencies / Affected Contracts

- 依賴 trusted `createCareer()` owner、generation-bound root lifecycle、E3B.30 summary/identity cross-check 與既有 `CareerCloseSummary` public fields。
- 新增 `CareerDailyCloseSummaryHistoryView` application DTO、runtime projection 與 formal query；facade 不接觸 owner snapshot。

## Acceptance Criteria

1. 只有 trusted `NEW_CAREER`、完整 owner coverage 與既有 capture boundary 全部通過時才回傳。
2. Day 1 未收盤回真正空清單；成功收盤後只回已確認摘要，日序從 1 連續遞增；無成交日保留 reference price 與 `hadTrade=false`。
3. Stale generation 使用既有 stale 拒絕；preview、non-Career、raw Career、缺 owner、`CLOSE_PENDING`（含 retry）、`PREPARED`、`IN_DOUBT`、`INCOMPLETE` 均 unavailable，不回空清單或部分 prefix。
4. DTO 與 summary list immutable/detached；只含 generation 和三個已核准公開摘要欄位，不含 CareerId、stamp、sequence、owner metadata 或 NPC 私有資料。
5. 不修改 E3B.30 owner、既有 close／day 行為、Legacy/Sandbox、存檔 capability；Career storage 仍 `UNSUPPORTED`。

## Test Strategy / Expected Evidence

Production compile 與獨立窄幅 source review。依使用者要求不新增或執行測試；Day1／success／stale／raw／failure variants 的動態行為留作 residual。

## Risks / Rollback

全清單投影為 O(已完成日數)，E0-6 要求完整保留且未核准截斷。Rollback 移除 query/view 即可，不改摘要資料、close 或交易狀態。

## Open Questions

無新增產品值；分頁、失敗期間讀取 prefix、跨 generation 或 restore 後續接需重開 ADR。

## Implementer Boundary

只修改 application DTO、root runtime 投影、formal query facade 與本 Phase/ADR/Gaps 追蹤；不修改 history owner、交易、close lifecycle 或 UI。

## Current Result

- generation-bound detached daily summary query 已接線。
- `mvn -q -DskipTests compile` 通過。
- 獨立 source review `PASS_WITH_RESIDUAL`，無未解 P0/P1。
- 未新增或執行測試；Day 1、成功收盤、stale、raw 與 failure variants 的動態行為留作 residual。累積 dirty/untracked workspace 使完整 diff attribution 受限；review 範圍限 E4.4 呼叫路徑。

## Acceptance Results

| AC | 結果 | Evidence / residual |
|---|---|---|
| 1 | PASS | Runtime 使用 trusted root、有效 generation 與既有 owner/identity capture boundary。 |
| 2 | PASS | 同 cut 對帳驗證完整日序、high-water、phase 與最近 close result；no-trade `referencePrice` 與 `hadTrade=false` 原樣保留。 |
| 3 | PASS_WITH_RESIDUAL | Source gate fail closed 涵蓋 stale、preview、raw/non-Career、close-pending/retry、missing/incomplete/in-doubt；新 query 動態拒絕矩陣未跑。 |
| 4 | PASS | Detached immutable view 僅含 generation 和 `CareerCloseSummary` 三個核准公開欄位。 |
| 5 | PASS | 只接唯讀投影，沒有改 owner、交易、Legacy/Sandbox 或 Career storage capability。 |
