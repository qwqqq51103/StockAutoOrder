# Phase 3B.10 E3A.7 Gate A：Career Player Strategy Owner Alias

## 狀態

`DONE_WITH_RESIDUAL_RISK` (2026-11-13)。原 implementation slice 未新增行為測試；linked acceptance child 已以窄範圍測試驗收 getter 與 typed account route。這只關閉 `getUserInvestor()` 子邊界，不代表 E3A.7 Gate A、Gate B 或 E3A 完成。

## Phase ID

`PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_BOUNDARY`

## Goal

Career 一般呼叫端不能透過 `StockMarketModel.getUserInvestor()` 取得 live `PersonalAI`，避免繞過 Career 的 typed account query 與交易 command，直接存取或修改玩家策略欄位。Legacy／Sandbox 保留現有 actor access。

## Current State Evidence

- `StockMarketModel.getUserInvestor()` 原先直接回傳 live `PersonalAI`，可連到其帳戶與 mutable strategy/configuration API。
- E3A.7 已核准 Career 使用 model-owned immutable player facts 與固定用途 query/command；`GameSessionRuntime` 已提供玩家帳戶、工作委託、交易歷史、研究及交易路徑。
- `StockMarketController` 的 Career 個人統計分支使用 typed player account facts；讀取 live investor account 的分支只在非 Career 路徑執行。
- `MarketInterventionService` 在讀取 player/main-force actor 前拒絕 Career。Career snapshot capture／persistence 仍 fail closed；detached V1/V2 restore 保留 Legacy actor path。
- Repository production source search 未發現已核准 Career 路徑依賴 `getUserInvestor()`；workspace 外呼叫端未知。

## In Scope

- `StockMarketModel.getUserInvestor()` 在 Career 回傳 live `PersonalAI` 前拒絕；保留既有 public method descriptor。
- 使用明確的 Career player-strategy owner boundary；不改 Legacy／Sandbox 的回傳物件或查詢語義。
- 將既有 Career 回歸案例對 player fixture 的存取改用 test-only `CareerModelTestAccess`；保留原測試案例與斷言，不新增測試案例。
- 更新 owner inventory、E3A.7 parent Phase 與 `docs/architecture/gaps.md`，記錄此 getter 狀態及仍開放的 `getOrderBook()`、`getTraderSnapshots()` 等 aliases。

## Out of Scope

- `getOrderBook()`、`getTraderSnapshots()`、NPC actor/runtime getters、current model/session/listener/diagnostic aliases。
- 改玩家 strategy 欄位、交易、撮合、帳務、研究 DTO／command 或 snapshot owner contract。
- Controller/UI、Career startup、Career save/load/restore/publish、Gate B 或其他產品模式決策。
- 原 implementation slice 不新增或執行測試，只調整既有 fixture 存取、不改原斷言；行為驗收由獨立的 [acceptance child](PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_ACCEPTANCE.md) 完成。

## Architecture Decision Reference

- [ADR：E3A.7 Career raw-information boundary](../architecture/adr-career-information-boundary-e3a7.md)：先遷移可信 consumer，再拒絕 Career raw alias；Career 玩家交易與帳務走 typed query／command。
- [Phase 3B.10 E3A.7 parent spec](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)：Gate A consumer migration 必須先於 Gate B。
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)：記錄 player actor alias、mutation admission 與 continuation ownership gap。

## Dependencies

- E3A.7 七項公開資訊規則已由使用者採納。
- 既有 Career player account/trade/query routes 不依賴 live `PersonalAI` getter。
- Career persistence 與 formal Career launch 持續 fail closed；本 slice 不改其 gate。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：Career getter denial，非 Career descriptor／回傳語義保留。
- `StockMainAction/src/test/java/StockMainAction/model/testing/CareerModelTestAccess.java` 與既有 Career close/lifecycle/mutation/capture 測試：以 test-only reflection 取得玩家 fixture，避免回歸案例依賴 Career public raw alias；不新增測試案例。
- `docs/architecture/career-continuation-owner-inventory.md`：更新 player actor alias 狀態。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`、本 Phase 與 `docs/architecture/gaps.md`：記錄局部進度及驗收限制。
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerAliasGuardTest.java`：既有定向行為測試可作後續 Career denial、Legacy／Sandbox identity compatibility 驗收；本次未修改或執行。

## Acceptance Criteria

1. Career 呼叫 `getUserInvestor()` 時，在回傳 `PersonalAI` 前以 `IllegalStateException` fail closed。
2. Legacy 與 News Sandbox 仍回傳原有 player actor；public method descriptor 不變。
3. 現有 Career account facts、research、player order/trade 路徑不需 live `PersonalAI`，scope 內沒有 production callsite 依賴被拒絕的 Career getter。
4. 不影響 Legacy／Sandbox snapshot capture／restore 路徑。
5. 本 slice 不宣稱其他 raw aliases、Gate A／B 或 E3A 完成。

## Acceptance Status

- AC 1–2：**PASS** — acceptance child 的 2 項定向測試證明 Career getter 拒絕、typed player account query 保持可用，Legacy 與 News Sandbox getter 回傳原 actor identity。
- AC 3–4：**PASS（source／existing coverage）** — production caller search 顯示 Controller 與市場介入路徑分別使用 typed Career account facts 或先拒絕 Career；V1/V2 restore 保留 Legacy owner path。既有 Career close/lifecycle/mutation/capture 測試對 player fixture 使用 test-only helper，原斷言未改；其中 raw transaction-history alias 的完整回歸不在本子 Phase 範圍。
- AC 5：進度文件保留其他 raw alias 與 Gate 狀態；不代表其他 Gate 通過。
- 獨立 Terra Max 靜態複審完成，無未解 P0／P1／P2／P3；acceptance child 的獨立 Reviewer 亦無未解 P0／P1。
- Evidence limit：`StockMarketModel.java` 有大量既存 dirty changes；本 slice 改動的 Career 測試與 `CareerModelTestAccess` 在目前工作樹為 untracked，無法只依 Git HEAD 重建精確 pre-slice diff 或獨立證明原斷言未改。新增 acceptance test 與 source scan 驗證了限定行為；完整 close/lifecycle regression、workspace 外 caller 與 V1/V2 全矩陣未在本 child 執行。

## Test Strategy

原 implementation slice 只保留 source/compile 檢查；行為驗收已由 [acceptance child](PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_ACCEPTANCE.md) 執行 2/2 定向測試。整體 close/lifecycle/mutation/capture regression 與既有 raw transaction-history alias 仍需在各自 Phase 驗收；不跑完整 Maven suite 或 UI。

## Expected Evidence

- getter guard source 與保留舊 descriptor 的 compile evidence。
- 現有 Career 回歸測試改用 test-only helper 的 test-compile evidence；沒有行為執行結果。
- production caller source search，確認 Career 路徑使用 typed APIs 或先拒絕。
- 定向行為測試與獨立 Reviewer 見 acceptance child；本 alias 為 `DONE_WITH_RESIDUAL_RISK`。
- `git diff --check`；不得以此代替行為 evidence。

## Risks

- workspace 外呼叫端可能直接依賴 Career `getUserInvestor()`；此行為變更是有意封閉 mutable owner alias，外部相容性未知。
- 若日後 Career 功能需要玩家策略狀態，必須新增限定欄位的 query/command，不能重新交出 live `PersonalAI`。
- `getOrderBook()` 與其他 aliases 仍可形成獨立路徑；本 slice 不解除 E3A capture/persistence fail-closed。

## Rollback

若發現已核准 Career production consumer 依賴此 getter，先讓該 Career 流程維持 gated，並以 typed contract 遷移；不得為回復功能重新公開 live `PersonalAI`。Legacy／Sandbox 行為維持既有語義。

## Open Questions

- 無待決產品語義。workspace 外直接 caller 與 binary compatibility 未查證。

## Implementer Boundary

- 只修改 `getUserInvestor()` Career guard、既有測試的 test-only player fixture access 與本 Phase 列出的進度文件。
- 不改 actor 策略、交易／帳務、Career startup、存讀續玩、UI、其他 getter 或 Gate B。
- 若需要改玩家策略 owner、跨模組 API 或 Career persistence contract，停止並重新進行 Architect／Planner review。
