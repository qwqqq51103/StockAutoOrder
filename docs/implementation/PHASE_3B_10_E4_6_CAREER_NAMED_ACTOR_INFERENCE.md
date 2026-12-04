# Phase 3B.10 E4.6: Career named-actor inference

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-17). The Balanced E0-8 decision is implemented; production compile passed and independent review returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1. Dynamic Career actions were not exercised.

## Goal

Let the player form a rebuttable hypothesis that public anonymous activity may match Lin Guo-Xiong's known behavior signature, while Kevin independently may misread similar evidence as breakout chasing and respond through his own Career decision path.

## In Scope

- Existing detached Career-safe L1/L2 anonymous public activity and market facts only.
- A generation-bound immutable evidence envelope with explicit availability, coverage, source tick, and proven stable references.
- A player-safe derived candidate that remains separate from player-authored `PlayerResearchNotebook` hypotheses.
- Kevin-only actor-local observation and inference; no sharing of player research or derived candidate state.
- A controlled Kevin-only Career capability using his existing Goal/Risk/OrderIntent/OrderBook path.
- Initial values and confirmed-frame timing from the adopted [E0-8 decision](../design/CAREER_E0_8_NAMED_ACTOR_INFERENCE_PROPOSAL_NOT_ADOPTED.md).
- Stable anonymous activity references use the L2 `firstObservedTick`; an ongoing signal can update its one evidence point, but cannot add support again on every overlapping snapshot.

## Out of Scope

- Raw `PublicMarketActivityEvent`, OrderBook, Order, Transaction, actor attribution, G-06 PLAYER state, News, persistence/restore, unrelated Career actors, UI, and guaranteed inference/order/fill outcomes.

## Architecture Decision Reference

- [Career E0-8 named-actor inference ADR](../architecture/adr-career-e0-8-named-actor-inference.md), `ADOPTED`.
- [E0-8 tuning decision](../design/CAREER_E0_8_NAMED_ACTOR_INFERENCE_PROPOSAL_NOT_ADOPTED.md), `ADOPTED_BALANCED`.
- [Career information boundary](../architecture/adr-career-information-boundary-e3a7.md).

## Dependencies

- E1/E2 day lifecycle and E4.1–E4.5 formal Career commands/queries.
- The Career-safe anonymous L1/L2 source and E3B.29 confirmed public transition archive.
- User adoption of the Balanced inference parameter bundle and latest-confirmed-frame delivery timing.
- Source proof for Kevin's exact Career decision path and Kevin-only activation; do not toggle the global migration flag.

## Affected Modules / Contracts

Implemented boundaries include `GameSessionRuntime`, `SimulationOwnedPublicIntelligenceJournal`, `StockMarketModel`, `FormalTradingQueryFacade`, the immutable candidate/frame/evaluator types, and Kevin's actor-local runtime. `FormalTradingCommandGateway` and player-authored research state are not modified. No actor-owned mutable alias leaves the model.

## Source Crosswalk

- L2 allowlist: `activityType`, `bias`, `strength`, `evidenceQuality`, `freshness`, and `firstObservedTick`; only `CURRENT` signals qualify and `attributionLevel` must remain `UNKNOWN`. L2 deferred types or mismatched/future ticks fail closed.
- L1 allowlist: current `PRICE_TREND` with `UP` bias, non-`LOW` quality, and `CURRENT` freshness for Kevin's separate rising-price condition. L1 deferred signals or mismatched/future ticks fail closed.
- Positive candidate weights: `ABSORPTION_ACTIVITY/BUY_SIDE` and `LIQUIDITY_PROVISION_ACTIVITY/TWO_SIDED`. Rebuttal weights: `ABSORPTION_ACTIVITY/SELL_SIDE` and `CONCENTRATED_SELLING_ACTIVITY/SELL_SIDE`. Other activity combinations are ignored; `LOW` evidence scores zero.
- One evidence point is keyed by the Career generation, activity type, and L2 `firstObservedTick`. A refreshed view of that same point may update its score but cannot create another supporting tick. Points and exposed evidence remain bounded.
- The root delivers a frame captured before model admission. Player inference is accepted only after the current tick's public-intelligence pass has completed; Kevin has no root-journal query and consumes that prior frame during his next admitted decision tick.
- Kevin's Goal-aware mode is enabled privately for the eligible Career decision tick and restored immediately after that root tick. The model migration flag and stored strategy mode are not changed.

## Acceptance Criteria

1. **PASS (source review).** Scoring and player output use only anonymous L1/L2 projections and the L2 lifecycle reference. No actor/order ID or raw event enters the candidate.
2. **PASS (source review); dynamic tick unverified.** The root captures before admission and requires a completed confirmed source pass. Stale, deferred, incomplete, or mismatched input is unavailable and clears active evidence.
3. **PASS (source review).** `firstObservedTick` keeps one ongoing anonymous signal from adding repeated evidence across overlapping snapshots.
4. **PASS (source review).** Player candidate has its own root accumulator; Kevin has an independent model-owned accumulator with no player query.
5. **PASS (source review); actual order unverified.** Only an eligible Kevin Career tick enters the existing Goal/Risk/OrderIntent route; the temporary mode restores after the tick and OrderBook remains the matcher.
6. **PASS.** Balanced values are constants; candidate statuses describe possible public patterns and never confirm Lin or represent calibrated probability.
7. **PASS.** No News, save/restore, or UI capability was added; `CareerStorageCapability` remains `UNSUPPORTED`.

## Test Strategy / Expected Evidence

Keep validation narrow per the user's direction. `mvn -q -DskipTests compile` passed. No tests were added or run. Independent source review returned `PASS_WITH_RESIDUAL`; the initial P2 doc mismatch was corrected and re-reviewed. No dynamic Career tick, emitted order, or matching result was verified.

## Risks / Rollback

Anonymous activity may be insufficient to support a named hypothesis. The candidate is currently available through the formal query facade, but no UI displays it. Kevin's decision-relevant accumulator is not persisted, consistent with `CareerStorageCapability.UNSUPPORTED`; this state must not be claimed exactly resumable. No live order or fill is guaranteed.

## Open Questions

- No product tuning values remain open. Dynamic Career behavior and actual order response remain unverified. Any additional behavior signature requires reopening the decision.

## Implementer Boundary

Implement only the adopted E0-8 behavior. Keep Career storage, News, and UI disabled; do not alter Legacy/Sandbox or other Career actors.
