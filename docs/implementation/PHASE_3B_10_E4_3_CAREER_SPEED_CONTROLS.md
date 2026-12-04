# Phase 3B.10 E4.3：Career 速度控制

**狀態：** `DONE_WITH_RESIDUAL_RISK`。

## Goal

讓 E4 的 Career in-memory host 能查詢並控制既有 root-owned scheduler 的暫停、1x、2x、4x 速度。

## In Scope

- Formal query 提供 generation-bound Career speed。
- Formal command 提供 generation-bound speed 設定，沿用 E0 已採納速度值與唯一 root scheduler。
- Legacy、Sandbox 與 preview 不執行 Career speed command。

## Out of Scope

- 新增 scheduler、改 tick/RNG/交易規則、Career save/load/restore、News/events、UI 與平衡調整。

## Architecture Decision Reference

- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)：E0-1 已採納速度與 root scheduler ownership。
- [E4.2 Career host](PHASE_3B_10_E4_2_CAREER_IN_MEMORY_PLAY_SESSION.md)。

## Dependencies / Affected Contracts

- 依賴 `CareerSimulationSpeed`、`GameSessionRuntime` root-owned scheduler、`FormalTradingQueryFacade` 與 `FormalTradingCommandGateway`。
- 僅新增 formal application query/command；model 仍是速度狀態 owner。

## Acceptance Criteria

1. 有效 Career generation 可讀取目前速度，並以 `PAUSED/NORMAL/FAST/TURBO` 設定 root-owned scheduler。
2. 過期 generation 回 stale；Legacy/Sandbox/preview 不會執行 Career speed command。
3. 不建立第二個 scheduler，不改變 logical tick、撮合或 RNG 語義；UI 保持 deferred。

## Test Strategy / Expected Evidence

Production compile 與獨立窄幅 source review。本 slice 不新增或執行測試；speed facade 動態使用留作 residual。

## Risks / Rollback

速度控制僅改 wall-clock 間隔。回退只移除 formal facade methods 與 generation overload，不改 model enum、root scheduler 或既有無 generation API。

## Open Questions

無新產品值待決；只使用 E0 已採納數值。

## Implementer Boundary

僅修改 generation-bound runtime overload、formal query/command facade、本 Phase 與進度追蹤；不得改交易、撮合、持久化或 UI。

## Current Result

- `mvn -q -DskipTests compile` 通過。
- 獨立窄幅 source review：`PASS_WITH_RESIDUAL`，無未解 P0–P3。
- 未新增或執行測試；formal facade 動態速度操作未驗證，記為 residual。
