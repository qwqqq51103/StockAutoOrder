# Phase 3B.10 E4.9：Career 二十日記憶體玩法循環

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-17）

## Goal

用固定 seed 經正式 Career query／command 和 root tick 完成 20 個交易日，確認玩家研究、引用證據、本人交易歷史及每日收盤回顧在同一記憶體 Career 中持續可用。

## In Scope

- trusted Career root、固定 clock/seed、正式 query facade 與 command gateway。
- 20 日 × 每日 1,200 logical ticks，正式 close 與 next-day advance。
- Day 1 真實公開研究來源、玩家假設、OrderBook 撮合的本人 LIMIT 成交及交易證據。
- Day 20 核對 Day 1 假設與其 detached evidence snapshot、Day 1 LIMIT 接受／成交歷史及 20 份依序收盤摘要仍可查詢。
- Day 20 also captures the existing package-private E3B.36A committed-trade owner and confirms that this one Day 1 transaction remains in the internal owner snapshot; the generic player trade query is explicitly a bounded recent view.
- 只新增整合測試與本 Phase 文件；若既有 contract 出現具體缺陷，再作最小修正。

## Out of Scope

- Career storage/save/load/restore/publish、跨程序續玩、原生 UI、News、自動事件來源／頻率、新 retention 值或容量 sizing。
- 不要求最近公開來源仍在短期市場 feed 中；已附加至研究冊的 immutable evidence snapshot 本身必須保持可讀。
- 不注入價格、撮合、研究證據、固定勝負或 NPC 真值。

## Architecture Decision Reference

- [採納的 Career E0 product decisions](../design/CAREER_E0_PRODUCT_DECISIONS_ADOPTED.md)：E0-4 的 20 日里程碑、E0-6 的研究與交易留存。
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)。
- [Career in-memory host ADR](../architecture/adr-career-play-session-host-e4.md)。
- 沿用 E4.1–E4.8 既有 query、command、研究、交易日、收盤與推測契約。

## Dependencies

- E1/E2 日循環；E4.1–E4.8 trusted in-memory Career root、正式玩家研究／交易 query 與命令、收盤摘要。
- `CareerStorageCapability` 仍 `UNSUPPORTED`；本 Phase 只驗同一程序／同一 root 的 20 日延續。

## Affected Modules / Files / Contracts

- Add `GameSessionRuntimeCareerTwentyDayMemoryLoopTest` in the persistence-session test package.
- Add this Phase specification; update E4 master progress and current-state gaps after results.
- No production API, storage, ownership or retention policy change is authorized by this Phase.

## Acceptance Criteria

1. 固定 seed／clock 的單一 trusted root 經正式命令完成 20 個交易日；每天恰好 1,200 個 logical ticks，依序 close／advance/open，generation 不變。
2. 玩家可由正式 workspace 取得真實匿名公開來源、建立自己的假設並附加來源；Day 1 LIMIT 委託由實際 OrderBook 撮合，且以正式玩家成交 query 確認。
3. Day 20 正式 research query 仍可讀取同一 hypothesis、其原始 evidence snapshot 與玩家成交 evidence；比較來源 payload、角色與註記，不要求短期 live source index 保持在最新 feed。
4. Day 20 可查到 Day 1 的玩家 LIMIT ACCEPTED／FILL；內部 E3B.36A owner snapshot 仍含這一筆 Day 1 transaction ID／價格／數量；每日收盤查詢回傳 Day 1–20 完整有序摘要。
5. Career save/load/restore/publish 不可用；不得把這項記憶體測試描述成跨程序續玩或完整 30 日 durable retention。

## Test Strategy / Expected Evidence

- 單一固定 seed `9361`、clock `2026-11-17T00:00:00Z`，停止 root scheduler，以既有 root tick 手動推進。
- 只跑 `mvn -q -Dtest=GameSessionRuntimeCareerTwentyDayMemoryLoopTest test`。
- 20 日皆使用正式 root tick、query 與 command；測試若無真實證據、撮合、close 或完整研究延續即失敗。

## Execution Result

- `mvn -q -Dtest=GameSessionRuntimeCareerTwentyDayMemoryLoopTest test`: **1/1 passed**; Surefire test time 46.095 seconds.
- A single trusted Career root completed 20 days × 1,200 logical ticks using the formal close/advance/open commands. The final query returned 20 ordered close summaries.
- Day 1 public evidence was attached when first observed; the same hypothesis, immutable public evidence snapshot and player trade evidence remained identical at Day 20.
- Day 1 LIMIT ACCEPTED/FILL remained queryable. The E3B.36A exact committed-trade owner retained the same transaction ID, execution price and quantity at Day 20.
- The generic `playerTradeHistory()` intentionally returns a bounded recent view. This test checked the one Day 1 fill in the internal exact owner plus day-scoped order history; it did not verify lifetime retention. No production source or query contract changed.
- Independent Reviewer final text review: **PASS**; all prior P2 findings were closed, with no unresolved P0–P3.

## Risks / Rollback

- 20 日連續 tick 比兩日測試耗時；只跑此一個必要 milestone，不做額外 30 日或 stress 長跑。
- 短期公開 feed 預期會淘汰舊來源；播放器研究保留的是已附加的 immutable evidence snapshot。若 snapshot payload 本身遺失，停止並記錄契約差距，不以複製即時 feed 規則掩蓋問題。
- `playerTradeHistory()` is explicitly bounded to recent fills. This test proves only that the one Day 1 fill remained in the internal committed-trade owner for 20 days; a player-facing lifetime trade query, aggregate owner capacity/sizing, full-volume retention, and longer retention are not verified.
- This proves same-process memory continuity only. Career save/load/restore/publish and durable 30-day capacity remain gated by E3; native UI remains deferred.
- Rollback 移除此測試與 Phase 紀錄；不修改或刪除任何玩家資料。

## Open Questions

無新增產品值。E3 exact continuation／durable save、30 日後高頻資料壓縮與原生 UI 仍待後續階段。

## Implementer Boundary

只驗 20 日的正式 in-memory gameplay continuity 與這一筆已記錄成交的 owner 留存。不要接 Career persistence、News、UI 或新資料保留政策。
