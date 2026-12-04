# E3B.36J.3B.3 — Career Kevin prepare depth provenance

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-24). The architecture decision is adopted with gates. The uncertainty route is covered by the active root tick failure authority.

## Goal

Link the depth fields in the trusted Career shared retail quote frame delivered to Kevin's `prepare` call to an exact same-cut OrderBook source.

## In Scope

- Capture ordered first-five buy/sell order prices and remaining volumes, best prices, and Java `int` aggregate volumes alongside each existing 36J.2 quote/depth record.
- In trusted Career only, build the shared retail quote frame from one exact 36J.2 source and carry its private source receipt to the Kevin `prepare` seam.
- Add one pass-aligned Kevin delivery entry to the existing 36I pass. Reserve before `prepare`, record not-reached/delivered, and fail closed on uncertainty.
- Reconcile delivered receipts against the same-cut 36J.2 history in the private 36K candidate.
- Update the E1–E4 progress, continuation owner inventory, and architecture gap.

## Out of Scope

- Other Kevin consumers, other retail actors, institutional first-order quantity, Lao Wang's extra depth, PlayerResearch source causality, or generic actor provenance.
- Save/load/restore/publish, storage, UI, or persisted format/schema changes.
- Changing matching, order priority, Kevin strategy, `MarketSnapshot` public/shared fields, Legacy/Sandbox behavior, or 36J.2 five-price-level projections.
- Claiming all-owner continuation or save eligibility.

## Architecture Decision Reference

- [E3B.36J.3B.3 Career Kevin prepare quote/depth provenance](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j3b3-career-kevin-prepare-quotedepth-provenance), `ADOPTED_WITH_GATES`.
- Existing E3B.36J.2 quote/depth history owner, E3B.36I tick-input history owner, and E3B.36K same-cut candidate.

## Dependencies

- Trusted Career OrderBook has a complete 36J.2 owner and the active 36I pass has its root tick-input failure permit.
- The trusted Career Kevin `prepare` route is active on the shared retail frame.
- Current Retail exception catches can be made to propagate the marked failure before later actor side effects.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`: same-engine-lock capture of top-five order inputs and source sequence.
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQuoteDepthHistoryOwner.java`, `CareerOrderBookQuoteDepthHistorySnapshot.java`, and `CareerCurrentQuoteDepthSource.java`: immutable in-memory source projection.
- `StockMainAction/src/main/java/StockMainAction/persistence/session/CareerPublicIntelligenceTickInputHistoryOwner.java` and `CareerPublicIntelligenceTickInputHistorySnapshot.java`: staged pass-aligned Kevin delivery record.
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: existing pass lifecycle and private 36K reconciliation.
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`: trusted Career frame source, one-use receipt delivery, and pass failure propagation through retail catches.
- This Phase, E3B ADR, E1–E4 progress, continuation owner inventory, and `docs/architecture/gaps.md`.
- `MarketSnapshot.java`'s common fields remain unchanged.

## Acceptance Criteria

1. Only trusted Career can produce and consume the new receipt. Existing/older and non-Career paths do not claim exact provenance.
2. Top-five bid/ask order prices and remaining volumes plus 36J.2 source sequence come from one engine-lock cut. The 36J.2 five-price-level projection remains unchanged.
3. Best bid/ask and aggregate volumes equal the source projection; volume uses the existing Java `int` sum behavior, including its overflow semantics.
4. Receipt validates CareerId, generation, producer kind/instance, owner sequence, and all four delivered quote/depth values against the immutable source.
5. Exactly one Kevin `prepare` call can consume the receipt per pass; reuse, duplicate completion, or mismatch is rejected.
6. The delivery entry and required capacity are reserved before Kevin `prepare`'s first side effect. A completed pass records `NOT_REACHED` or `DELIVERED`; an incomplete result never appears as confirmed.
7. Any uncertain prepare/delivery result marks the 36I pass in doubt and propagates through both Retail exception layers to the still-active root failure permit before subsequent actor or settlement side effects.
8. The private 36K candidate reconciles every delivered receipt to the exact same-cut 36J.2 record. Missing, mismatched, old-revision, or uncertain inputs remain `UNKNOWN`; raw histories are retained.
9. `MarketSnapshot`, strategy results, matching, accounting, Legacy/Sandbox behavior, save format, storage capability, and UI are unchanged.

## Test Strategy / Expected Evidence

- Run only `mvn -q -DskipTests compile` from `StockMainAction/`.
- Do not add or run tests, launch UI, or run broad validation.
- Obtain independent narrow Terra Max source review for same-lock capture, exact `int` sum, reservation-before-side-effect, single-use receipt, exception propagation to root, candidate same-cut reconciliation, and unchanged shared/non-Career paths.

## Risks / Residuals

- A second per-order projection may allocate on each Career quote/depth mutation; no capacity or performance claim is made here.
- If failure propagation is incomplete, a Kevin state change could outlive an uncertain receipt. That is a hard blocker, not a residual risk.
- The chain covers one Kevin `prepare` call only; other shared-frame consumers and all-owner continuation remain open. Career storage remains `UNSUPPORTED`.

## Rollback

Disable the new trusted Career source/receipt route for new sessions and retain existing 36J.2/36I raw history. Never clear a pass failure latch or resume a session after uncertain delivery. Remove only this slice's additional projection, staged receipt, candidate reconciliation, and documentation if rollback is required.

## Open Questions / Stop Conditions

- Stop before implementation if a same-lock detached top-five source cannot reproduce the current getters exactly.
- Mark `BLOCKED` if uncertain delivery cannot propagate through the retail catches into root while the tick-input failure permit remains active.
- Do not infer source sequence from latest/high-water or compare equal values across different lock cuts.

## Implementer Boundary

Only the listed source-owner, tick-input owner, model seam, private candidate, and documentation changes are in scope. No tests or UI changes.

## Implementation Evidence

- 36J.2 revision 2 stores ordered top-five order prices/remaining volumes and derives the same best prices and Java `int` sums from each same-lock source row; the existing price-level projection is unchanged.
- The trusted Career `BotMarketFrame` reads those exact values from its 36J.2 current source. Legacy and Sandbox continue through the original `getTop*Orders(5)` route.
- 36I revision 4 preallocates a Kevin delivery entry per pass. It is staged before coordinator configuration and `prepareBotExecution`, then completed once after `prepare`; uncertain failures set the active trusted tick's fail-closed marker and escape the retail catch to the root's existing failure permit. The private candidate reconciles delivered entries to the same-cut 36J.2 row.
- Production compile after the ordering fix: `mvn -q -DskipTests compile` — PASS. Independent narrow review and re-review: PASS, no unresolved P0/P1. No tests were added or run.
- Overall E3B.36 coverage remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
