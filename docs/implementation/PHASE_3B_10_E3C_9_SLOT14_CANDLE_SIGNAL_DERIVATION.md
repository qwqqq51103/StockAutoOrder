# Phase 3B.10 E3C.9-Slot 14 Candle Signal Derivation

## Phase ID 與狀態

`E3C.9-SLOT14-CANDLE-SIGNAL-DERIVATION` — `DONE_WITH_RESIDUAL_RISK`。

## Implementation Progress

- 2026-12-04：raw source gate 已從捕獲的 closed-candle prefix 純函式重算 pattern、score、confidence，逐位元比對 owner 保存的 signal；缺失或不一致維持 `UNKNOWN`。`mvn -q -DskipTests compile` 通過；獨立複審 `PASS`，無未解 P0–P3。未新增或執行測試，也未跑長時間 continuation diagnostic。

## Goal

在 E3C.9 raw source gate 中確認 slot 14 保存的 K 棒訊號確實由同一份已收盤 K 棒前綴推導，避免內部不一致的分析快照進入後續 same-bytes 候選。

## In Scope

- 以捕獲的 immutable `CandlePatternTracker.State` 和現有純函式 `CandlePatternAnalyzer.analyze(...)` 重算訊號。
- 以 pattern enum 與 score/confidence 原始 double bits 比對；不一致、缺值時讓 market-core source coverage 保持 `UNKNOWN`。
- 僅把此結果接入既有 slot 14 market-core source gate。

## Out of Scope

- 改動 K 棒更新時機、分析演算法、策略或市場結果。
- 推斷 K 棒和目前 quote 的因果關係、補足 K 棒完整歷史或更改 slot 14 的 `INCOMPLETE` coverage。
- DTO、codec、schema、retention、capacity、save/load、durability、storage enablement、UI 或其他 owner。

## Architecture Decision Reference

- 沿用 [E3C.9 all-owner consistent-cut ADR](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-source-all-owner-consistent-cut)。
- 此切片只加強既有 raw-candidate 驗收，不改變 ownership、資料契約、lock order 或 persistence boundary；不需重開 ADR。

## Dependencies

- E3C.9 all-owner source gate。
- Slot 14 Career market-analytics owner capture；K 棒 `signal` 由 `CandlePatternTracker.update()` 在閉合 K 棒時依 `closedCandles` 計算。
- `CandlePatternAnalyzer.analyze(...)` 為純函式，不改變輸入或 tracker state。

## Affected Modules／Files／Contracts

- `GameSessionRuntime.java`：既有 `reconcileMarketCoreSourceCoverage()` 與純值 comparison helper。
- 本 Phase、E3C.9 parent progress、architecture gap 與 GDD progress note。
- 不變更任何 DTO、codec、public API 或 gameplay contract。

## Acceptance Criteria

1. Exact source coverage requires the captured signal's pattern, score bits, and confidence bits to equal `analyze(capturedClosedCandles)`.
2. Missing or mismatched candle state fails closed to `UNKNOWN`; the live tracker and captured state are never mutated.
3. Career, Legacy, Sandbox, matching, prices, account state, and UI behavior remain unchanged.
4. Production compile succeeds and independent review reports no unresolved P0/P1.
5. No test or long continuation diagnostic is added or run for this narrow pure-derivation gate; dynamic coverage remains a parent E3C.9 gate.

## Test Strategy／Expected Evidence

- Run `mvn -q -DskipTests compile` from `StockMainAction/`.
- Independent narrow review of the source derivation, fail-closed behavior, Phase scope, and diff.
- Do not run the full continuation diagnostic or Maven test suite for this slice.

## Review／Residual Risk

- Reviewer：`PASS`，無未解 P0–P3。
- 此檢查只驗證 signal 與捕獲的 closed-candle 清單內部一致；不證明 K 棒輸入來源、完整歷史、整體 owner continuation 或容量。

## Risks

- A future change to the tracker algorithm must update the source gate and its Phase crosswalk together; otherwise capture correctly remains `UNKNOWN`.
- This field-level check does not prove candle input provenance, history completeness, capacity, or whole-owner continuation.

## Rollback

Remove the additional source-gate predicate/helper and this child Phase's progress notes. Preserve all existing source gates and keep Career storage `UNSUPPORTED`.

## Open Questions

None. No product value, retention rule, or contract change is required.

## Implementer Boundary

Only the listed raw-source gate and progress documentation may change. Do not modify candle generation, actor strategy, owner schema, Career storage, or UI.
