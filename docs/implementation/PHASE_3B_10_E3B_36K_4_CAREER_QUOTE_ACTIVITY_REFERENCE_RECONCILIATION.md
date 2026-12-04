# E3B.36K.4 — Career Quote/Depth to Activity Reference Reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Production compile passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. No tests were added or run.

## Goal

At one raw continuation capture, verify that every retained quote/depth mutation references the exact retained public activity sequence range that produced it.

## In Scope

- Reconcile the 36J.2 baseline activity sequence with the 36J.1 baseline source sequence.
- For each non-baseline quote/depth record, resolve its exact activity sequence range and check event kind order and lifecycle stamp equality.
- Preserve all raw snapshots and report unresolved links as `UNKNOWN` reference coverage.
- Keep aggregate continuation coverage and Career persistence authorization unchanged.

## Out of Scope

- 36J.3B actor/research observation provenance, quote/depth summarization or eviction.
- PlayerResearch transition links, G-06 links, other owner source joins, capacity, save/load/restore/publish, E3C, and UI.

## Architecture Decision Reference

- Reuse the adopted [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md) and [36J.2 quote/depth owner Phase](PHASE_3B_10_E3B_36J_2_CAREER_ORDERBOOK_QUOTE_DEPTH_HISTORY_OWNER.md), which already define exact activity sequence ranges and immutable lifecycle stamps.
- No event, persistence, or public API contract changes; no ADR reopen is required.

## Dependencies

- E3B.36J.1, 36J.2, 36K.1, 36K.2, and completed 36K.3 bootstrap baseline evidence.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: exact 36J.2 record to 36J.1 event join in the private candidate.
- This Phase record, E1–E4 progress specification, owner inventory, and `gaps.md`.
- No changes to OrderBook producers, snapshot schemas, or save/load wire format.

## Acceptance Criteria

1. The quote/depth baseline activity sequence equals the activity history baseline source sequence.
2. Every non-baseline quote/depth row resolves each sequence in its declared range to one retained activity record in order; each event kind and lifecycle stamp matches the quote/depth row.
3. Missing, duplicate, overflowed, out-of-range, or mismatched links retain the raw rows and set quote/activity reference coverage to `UNKNOWN`; they are never reconstructed from tick, price, quantity, or row order.
4. G-06 consumed-activity coverage remains independent and unchanged; no quote/depth record is summarized or evicted.
5. Overall continuation coverage remains `UNKNOWN_UNPROVEN`, and Career persistence remains unauthorized.
6. Career gameplay, Legacy/Sandbox behavior, UI, and source owner writers remain unchanged.

## Verification Strategy / Expected Evidence

- Production compile in `StockMainAction/`.
- Independent narrow Terra Max source review of exact sequence joins, link classification, raw retention, and unchanged persistence denial.
- No tests, runtime launch, native UI, or broad Maven suite in this slice.

## Risks

- The join proves only that quote/depth records match their 36J.1 source activity entries. It does not prove which NPC, player-research item, or G-06 observation consumed a quote/depth projection.
- A source mismatch is retained as unknown and therefore cannot support a future complete continuation claim.
- The core Java file and several related project files are untracked, so a HEAD diff cannot establish whole-file change attribution; review covered the specified symbols and source contracts.

## Rollback

Remove the quote/activity join and its coverage field. Preserve both history owners and keep Career persistence disabled.

## Open Questions

- None for the exact source join. Actor/research observation provenance remains a separate 36J.3B gate.

## Implementer Boundary

Only the private candidate join and listed progress documents. Do not change history producers, gameplay decisions, storage capability, restore/publish, or UI.
