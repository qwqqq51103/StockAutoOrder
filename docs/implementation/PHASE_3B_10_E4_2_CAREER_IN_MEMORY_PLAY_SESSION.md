# Phase 3B.10 E4.2：Career in-memory play session

**狀態：** `DONE_WITH_RESIDUAL_RISK`。

## Goal

提供可由非 UI 呼叫的 Career session host，把可信 root、formal query 與玩法命令放入一個明確生命週期；先讓日內交易／研究／日循環能以記憶體場次執行。

## In Scope

- `CareerPlaySession.start(seed, clock)` 建立並擁有可信 `GameSessionRuntime.createCareer()` root。
- 提供 detached query facade、正式 command gateway 與 session generation。
- In-memory gateway 在 repository 存在之前拒絕 Career save/load；關閉 host 關閉 root。

## Out of Scope

- UI、Career storage、save/load/restore/publish、News/event 接線、NPC 推測調校、任何新市場規則。

## Architecture Decision Reference

- [E4 in-memory host ADR](../architecture/adr-career-play-session-host-e4.md)
- [E0 Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [E3A no-I/O capability gate](../architecture/adr-career-persistence-e3a.md)

## Acceptance Criteria

1. 建立 host 僅使用 trusted Career root factory，且不把 model/runtime/repository 暴露給呼叫端。
2. 呼叫端取得正式 generation、detached query 與既有 trading/research/day commands。
3. Save/load 在 persistence service 或 repository 之前回固定 unsupported 結果，不觸碰檔案系統。
4. 關閉 host 會關閉其唯一 root；沒有第二個 scheduler。
5. Legacy/Sandbox factory、gateway、持久化路徑及 UI 不變。

## Test Strategy / Expected Evidence

Production compile 與窄幅 source review。依使用者指示不新增或執行測試；host create/use/close 動態驗收記為 residual。

## Risks / Rollback

Host 關閉會丟棄所有 in-memory Career 進度，這是目前 `UNSUPPORTED` persistence 的明確邊界。Rollback 移除新增 application host 與 gateway mode，不回寫任何 Career save。

## Open Questions

無產品值待決；News/event 與存檔續玩仍由後續 E4/E3 phases 處理。

## Implementer Boundary

只修改 application host、formal command gateway 的 in-memory Career mode 與本 Phase追蹤；不改 model/runtime ownership 或 Legacy/Sandbox 行為。

## Current Result

- 已新增 `CareerPlaySession` trusted-root host，提供 generation、formal query 與 commands，關閉時關閉 root。
- `FormalTradingCommandGateway.inMemoryCareer()` 不持有 persistence service；save/load 在檔案／repository 前回固定不支援結果。
- `mvn -q -DskipTests compile` 通過。
- 獨立窄幅 review：`PASS_WITH_RESIDUAL`，無未解 P0–P2。啟動清理的 fatal error 優先序 P2 已修正並複審關閉。
- 本 Phase 當時依使用者要求未新增或執行測試；E4.7 後續以 host scheduler smoke 動態確認 start／tick／close，並修正 fresh Career host 未啟動 root scheduler 的缺陷。多日 command flow 證據見 [E4.7 Phase](PHASE_3B_10_E4_7_CAREER_TWO_DAY_PLAY_LOOP.md)。
