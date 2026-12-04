# Phase 3B.10 E3C.9-Slot 14 Technical Indicator Derivation

## Phase ID 與狀態

`E3C.9-SLOT14-INDICATOR-DERIVATION` — `DONE_WITH_RESIDUAL_RISK`。

## Implementation Progress

- 2026-12-04：若 MACD histogram 或 K sample 為 AVAILABLE，raw source gate 以捕獲的 immutable calculator state 還原至 detached scratch calculator，呼叫現有計算路徑並逐位元核對輸出；UNAVAILABLE 沿用既有 last-known 語義。Production `mvn -q -DskipTests compile` 通過；獨立複審 `PASS`，無未解 P0–P3。未跑測試或長時間診斷。

## Goal

確認 Career slot-14 可用 MACD/K sample 是由同一擷取的技術指標狀態計算而來，讓不一致的 market-analytics owner 不能進入 E3C.9 exact-source candidate。

## In Scope

- 只在 sample 為 `AVAILABLE` 時，以 `TechnicalIndicatorsCalculator` 的 detached state 還原至 scratch instance 並重算對應輸出。
- 將 MACD histogram（index 2）與 K（index 0）同 sample value 的 raw double bits 比對。
- 缺失、state 不可還原、輸出缺失或不一致時 fail closed；`UNAVAILABLE` sample 保留既有語義。
- 僅把結果接入既有 slot-14 market-core source gate。

## Out of Scope

- 修改技術指標演算法、價格輸入、sample 發布、last-known 行為或 UI 顯示。
- 把 UNAVAILABLE 強行與 calculator 當前輸出比較，或更改 `UNKNOWN_UNPROVEN`／`INCOMPLETE` coverage。
- DTO、codec、schema、retention、capacity、save/load、durability、storage enablement、UI 或其他 owner。

## Architecture Decision Reference

- 沿用 [E3C.9 all-owner consistent-cut ADR](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-source-all-owner-consistent-cut)。
- 本切片只加強既有 raw-candidate 檢查，不改 ownership、資料契約、lock order 或 persistence boundary；不需重開 ADR。

## Dependencies

- E3C.9 all-owner source gate 與 slot-14 root-owned capture。
- `TechnicalIndicatorsCalculator.State` 是 immutable capture；`restoreState` 僅作用於 detached scratch calculator；`calculateMACD`／`calculateKDJ` 從該 state 計算輸出。
- E0-8 sample/lifecycle contract：AVAILABLE 必須與目前 capture tick 對應；UNAVAILABLE 保留 last-known value。

## Affected Modules／Files／Contracts

- `GameSessionRuntime.java`：既有 `reconcileMarketCoreSourceCoverage()` 與純值 comparison helpers。
- 本 Phase、E3C.9 parent progress、architecture gap 與 GDD progress note。
- 不變更 DTO、codec、public API 或 gameplay contract。

## Acceptance Criteria

1. AVAILABLE MACD/K samples 必須逐位元等於同一 captured calculator state 的 MACD histogram/K 輸出。
2. UNAVAILABLE samples不因保留的 last-known 值而失敗；sample/state/output 缺漏或無效時 coverage 保持 `UNKNOWN`。
3. 計算只使用 detached scratch instance，不修改 live calculator 或來源 snapshot。
4. Career、Legacy、Sandbox、撮合、價格、帳務、UI 與 owner schema 行為不變。
5. Production compile 與獨立複審通過；不跑全套測試或長時間 continuation diagnostic。

## Test Strategy／Expected Evidence

- Run `mvn -q -DskipTests compile` from `StockMainAction/`.
- Independent narrow review of derivation, unavailable semantics, scratch isolation, fail-closed behavior, and scope.
- Do not run the full Maven test suite or long continuation diagnostic for this pure owner-derivation gate.

## Review／Residual Risk

- Reviewer：`PASS`，無未解 P0–P3。
- 此檢查只把 AVAILABLE sample 綁定到 captured calculator state；不證明價格輸入來源、全歷史延續、all-owner continuation 或 30 日容量。

## Risks

- Future calculator configuration or derivation changes must remain mirrored by the captured-state restore path; mismatch intentionally rejects source coverage.
- This verifies only captured indicator state to published sample relation. It does not prove price-input provenance, all history, all-owner continuation, or capacity.

## Rollback

Remove the new derived-sample predicate/helpers and this child Phase's progress notes. Preserve prior sample-to-last-known checks and keep Career storage `UNSUPPORTED`.

## Open Questions

None. No product value, retention rule, or contract change is required.

## Implementer Boundary

Only the listed raw-source gate and progress documentation may change. Do not modify calculator behavior, player information boundaries, owner schema, Career storage, or UI.
