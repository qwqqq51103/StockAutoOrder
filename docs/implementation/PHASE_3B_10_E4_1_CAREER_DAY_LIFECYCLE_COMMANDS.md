# Phase 3B.10 E4.1：Career 日循環命令閘道

**狀態：** `DONE_WITH_RESIDUAL_RISK`。

## Goal

將既有 Career 日狀態、開市、收盤與隔日推進接到 generation-bound formal application boundary，提供原生 UI 後續可呼叫的完整日循環入口。

## In Scope

- `FormalTradingQueryFacade` 提供 Career day snapshot。
- `FormalTradingCommandGateway` 提供開市、收盤、隔日推進命令。
- 使用既有 `GameSessionRuntime`、E0 typed close、E1/E2 phase/day gate；不重建 scheduler。

## Out of Scope

- 原生 UI、Career storage／save/load／restore/publish、News/event、NPC 真值與自動事件來源。
- 修改 E0 日數、tick、速度、隔夜、DAY 撤單或 close outcome 規則。

## Architecture Decision Reference

- [Career 日生命週期 ADR](../architecture/adr-career-day-lifecycle-e0.md#addendum-e41-career-day-lifecycle-application-commands-2026-11-17)
- [E1–E4 parent specification](PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md)

## Dependencies / Affected Contract

- 依賴已接線的 E1/E2 runtime lifecycle 與 E3B.30 typed close result。
- 只新增 formal query/command facade 入口；model/runtime 仍為狀態所有者。

## Acceptance Criteria

1. 查詢回傳 generation-bound immutable Career day state，不暴露 model。
2. 只有有效 generation 與 expected day 可開市、收盤或隔日推進；既有 typed close 的 retry／in-doubt 結果不被折疊成成功。
3. 正式命令只委派到 root runtime；preview、Legacy/Sandbox 不會意外執行 Career day command。
4. 此 slice 不寫 Career storage、不啟動第二個 scheduler、不改 tick/trade semantics；原生 UI 仍 deferred。

## Test Strategy / Expected Evidence

- 風險相稱地以 production compile 和獨立窄幅 source review 確認 facade 委派、generation/day gate 與 preview rejection。
- 本次不新增或執行測試；既有 runtime E1/E2/close focused coverage 為下層證據。完整日循環從 formal facade 動態走通仍記 residual。

## Risks / Rollback

- 若 UI 以錯誤 day 重送，root 預期會拒絕；命令結果必須保留 typed state 供呼叫端刷新。
- 回退僅移除 formal facade methods，不改 runtime day state 或既有 close/history。

## Open Questions

- 無產品值待決；Career News、事件與 strict continuation 維持各自 Phase gate。

## Implementer Boundary

僅修改 formal facade/command gateway 與本 Phase/ADR/Gaps 追蹤；不得改變 runtime ownership、撮合、帳務或 UI。

## Current Result

- 查詢／開市／收盤／隔日推進已接到 formal application facade，且交易日狀態、收盤 typed outcome 與 safe player-facing message 保留。
- `mvn -q -DskipTests compile` 通過。
- 獨立 source review：`PASS_WITH_RESIDUAL`，無未解 P0/P1。Reviewer 發現並確認修正一項共用 Boolean 文案回歸；撤單原有回饋已恢復。
- 依使用者要求，未新增或執行測試；從 formal facade 完整走通多日循環仍未驗證，記錄為 residual。
