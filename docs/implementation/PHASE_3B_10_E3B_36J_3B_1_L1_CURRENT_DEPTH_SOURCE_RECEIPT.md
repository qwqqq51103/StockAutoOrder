# E3B.36J.3B.1 — Career L1 Current-Depth Source Receipt

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Production compile passed. Independent Terra Max review found no P0/P1 blockers. Architecture is authorized by the [E3B exact-continuation ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j3b1-career-l1-current-depth-to-quote-depth-source-receipt).

## Goal

Record and reconcile the exact 36J.2 source identity for the current depth projection consumed by each trusted Career 36I public-market fact input.

## In Scope

- Capture the current anonymous depth projection and its 36J.2 owner sequence together under one OrderBook engine-lock cut.
- Bind the source receipt to the exact 36I fact input EventKey and pass stamp.
- Preserve and reuse the original receipt with the provider's per-tick cached frame.
- Add the receipt to the 36I tick-input owner/snapshot contract and validate its revision/prefix.
- Reconcile the exact source against the same-cut 36J.2 raw history in the private 36K candidate.
- Record implementation, compile, and independent review evidence in progress/gap/inventory docs.

## Out of Scope

- Provenance for prior-depth samples, the complete L1 fact frame, model pre-tick inputs, player post-pass inputs, NPC decisions, G-06, or PlayerResearch.
- Changes to the player-visible `PublicMarketFactFrame`, UI, gameplay, Legacy, or Sandbox behavior.
- Quote/depth summary, eviction, capacity claims, Career persistence, restore, or publish.

## Architecture Decision Reference

- Adopted E3B exact-continuation ADR, addendum “E3B.36J.3B.1 Career L1 current-depth to quote/depth source receipt”.
- Existing E3B.36I trusted tick-input owner and E3B.36J.2 append-only quote/depth owner.

## Dependencies

- E3B.36I, E3B.36J.2, E3B.36K.1–36K.4.
- Same-lock capture must be established from the actual trusted Career writer/admission path. If exact source capture is unavailable, preserve the original frame and record `UNKNOWN`; do not infer a reference.

## Affected Modules / Files / Contracts

- `model/core/OrderBook.java` and `CareerOrderBookQuoteDepthHistoryOwner.java`: internal same-lock quote/depth source DTO.
- `model/StockMarketModel.java`: existing Career lifecycle/capability bridge.
- `application/intelligence/PublicMarketFactProvider.java`, `CareerPublicIntelligenceOwnerSnapshot.java`, and `SimulationOwnedPublicIntelligenceJournal.java`: source receipt/frame cache and pass binding.
- `persistence/session/CareerPublicIntelligenceTickInputHistoryOwner.java`, `CareerPublicIntelligenceTickInputHistorySnapshot.java`, and `GameSessionRuntime.java`: 36I receipt ownership and snapshot revision.
- `GameSessionRuntime.java`: exact 36K join to 36J.2 in the private raw candidate.
- ADR, this Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.
- No public `PublicMarketFactFrame` fields or save/load wire contracts change.

## Acceptance Criteria

1. Each confirmed Career `PublicMarketFactInput` has one receipt with Career/generation, source producer/book, owner sequence, its own fact EventKey, pass stamp, and source status.
2. Current depth facts and their owner sequence come from one engine-lock cut. Same tick, price, quantity, or a later high-water lookup is never used to infer a source.
3. Baseline source sequence zero is valid; same-tick mutations remain distinct by actual owner sequence.
4. A provider cache hit reuses the original frame receipt and does not reread a source sequence.
5. The 36I snapshot validates receipt identity and prefix against the fact event/pass. Missing or mismatched receipts remain represented as `UNKNOWN`; original fact frames remain intact.
6. If publication is committed or uncertain and its receipt result is unknown, the existing Career 36I failure latch freezes further admission before return.
7. 36K joins only exact Career/generation/producer/book/sequence identity to the same-cut 36J.2 snapshot; missing, out-of-range, or mismatched sources set separate quote/fact reference coverage to `UNKNOWN` while retaining raw rows.
8. No prior-depth sample or other consumer is claimed as linked. No summary or eviction is enabled; overall continuation remains `UNKNOWN_UNPROVEN` and Career storage remains disabled.
9. Legacy/Sandbox behavior and player-visible fact-frame/API fields remain unchanged.

## Verification Strategy / Expected Evidence

- One production compile in `StockMainAction/`.
- Independent narrow Terra Max source review of same-lock source capture, cache/reuse behavior, 36I pass reservation/confirmation/failure ordering, 36K join, raw retention, and unchanged persistence denial.
- Do not add or run tests, launch services, run a broad Maven suite, or inspect UI.

## Risks

- Only current depth is linked; prior-depth history and all other consumers remain unknown.
- If the trusted Career writer is not excluded across the source pair by the required lifecycle/engine-lock boundary, the receipt must remain `UNKNOWN`.
- A receipt publication failure after a committed fact input can create a split prefix; it must freeze through the existing 36I failure authority.
- No capacity, 30-day retention, summary eligibility, or save-budget claim is established.

## Rollback

Stop creating receipts for new Career roots after active roots end. Keep committed 36I facts and 36J.2 raw history; do not discard source facts. Career storage remains disabled.

## Completion Evidence and Residuals

- `mvn -q -DskipTests compile` passed in `StockMainAction/`.
- Independent Terra Max source review found no P0/P1 blocker. Review scope was the source identity, call path, and Phase/ADR contract; full Git-diff attribution was unavailable because relevant source files are untracked in the existing worktree.
- No tests were added or run, per the requested minimal verification. Dynamic lock interleavings and failure injection were not exercised.
- Prior-depth samples, other actor/research consumers, 30-day capacity, and save-budget evidence remain open. Career storage remains disabled.

Prior-depth and remaining actor/research sources stay assigned to later 36J.3B slices.

## Implementer Boundary

Implement only this L1 current-depth source receipt and private raw 36K reconciliation. Do not instrument other actors/research, change gameplay or public facts, summarize/evict, or enable persistence/UI.
