# E3B.36K.1 — Career Raw Continuation Candidate Slice

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23)

Production compile passed. Independent review `PASS_WITH_RESIDUAL`; the initial P1 on candidate construction was fixed by making the DTO a private `GameSessionRuntime` nested type with a private constructor, then re-reviewed and closed. No tests were added or run.

## Goal

Join the existing eight-owner Career input/trade/research cut to the 36J.1 activity history, 36J.2 quote/depth history, and revision-2 G-06 state in one trusted root/model admission.

This is an internal immutable raw candidate slice only. It does not enable Career save/load/restore/publish or claim exact continuation is complete. The other inventoried owners were added by [36K.2](PHASE_3B_10_E3B_36K_2_CAREER_RAW_OWNER_COMPLETION.md); bootstrap and source reconciliation remain open.

## In Scope

- One `withRootOwnedSession` admission and one model lifecycle boundary.
- Existing eight-owner cut (36I, player inference/research, public-intelligence journal, committed trade, participant accounts, OrderBook, player LIMIT history).
- 36J.1 raw public activity history, 36J.2 raw quote/depth history, and revision-2 G-06 state.
- Cross-check the common Career/generation/day/phase/tick/symbol and activity/quote high-waters; exact G-06 source event references are `EXACT` only when every event resolves, otherwise `UNKNOWN` while raw state is retained.
- Keep bootstrap and overall owner coverage `UNKNOWN_UNPROVEN`; preserve every raw quote/depth record.

## Out of Scope

- Capturing the remaining RNG/day/close/event-news/NPC/strategy owners; this is the follow-up 36K slice.
- Quote/depth aggregation/eviction, Career persistence codec, save/load/restore/publish, E3C durability, actor behavior changes, and UI.
- 36J.3B all-actor quote/depth observation provenance. Unproven rows remain raw.
- Declaring a full frame or continuation complete before bootstrap and all source/reference gates pass.

## Architecture Decision Reference

Reuse [the adopted E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md) and the existing 36J.1, 36J.2, and 36J.3A addenda. Same-root/model helper extraction alone does not reopen those decisions. Moving owner installation earlier or introducing new cross-source authority is out of scope and requires an ADR reopen.

## Dependencies

- E3B.36A–36I trusted owner/cut work.
- E3B.36J.1, 36J.2, and 36J.3A.
- Current authoritative owner inventory in `career-continuation-owner-inventory.md`.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: root-owned candidate capture; reuse/extract private `FromActiveRoot` helpers without recursively entering public root capture routes.
- `StockMarketModel.java`: one model lifecycle admission with existing book/account permit order.
- New private immutable nested candidate DTO in `GameSessionRuntime.java`; only the root capture route can construct it.
- Owner inventory, gaps, and E3B progress records.
- No save/load wire schema changes.

## Acceptance Criteria

1. The candidate contains the existing eight-owner cut, 36J.1 activity history, 36J.2 quote/depth history, and revision-2 G-06 exactly once.
2. All included snapshots share the outer root/model admission stamp; they are not combined from separate timestamp-only captures.
3. Quote/depth activity high-water matches the activity source high-water; stale or mismatched stamps/high-waters reject the candidate.
4. G-06 consumed event references are matched by exact source sequence and value. Missing retained source rows remain in the raw G-06 payload and yield `UNKNOWN` link coverage.
5. Quote/depth rows are never summarized or discarded; `CLOSE_PENDING`, pending/failure state, or an uncapturable included owner rejects the candidate.
6. Candidate coverage stays `UNKNOWN_UNPROVEN` / `INCOMPLETE`, with persistence authorization false. Bootstrap and remaining owner families are still open.
7. Existing owner capture routes, player/NPC decisions, Legacy, Sandbox, and storage capability remain unchanged; Career storage stays `UNSUPPORTED`.

## Verification Strategy

- One production compile and independent narrow source review of the common admission/lock order, raw capture, identity/high-water reconciliation, and fail-closed boundaries.
- No tests are added or run in this slice, per the user's instruction to keep validation narrow.

## Risks

- Nested owner monitors and book/account locks make capture order significant.
- Model bootstrap precedes trusted root owner installation; tick 0 or empty post-install histories alone do not prove no-gap bootstrap coverage.
- 36J.3B observation provenance, 30-day memory, and 128/256 MiB encoded/decoded capacity remain unproven.
- This slice did not itself capture the remaining RNG/day/close/event-news/NPC/strategy owners; 36K.2 adds those captures, while full 36K remains blocked on bootstrap and source reconciliation.

## Rollback

Disable the new candidate-capture entry point after active captures finish. Preserve existing owner capture APIs and all market/account state.

## Stop Conditions

Stop the affected candidate if a reachable writer is not covered by the shared admission, any current inventory owner cannot be detached, a mandatory owner has `IN_DOUBT`/pending/frozen state, or proving a link would require tick/value inference. Bootstrap uncertainty may be preserved as incomplete; it must never be promoted to complete.

## Implementer Boundary

Only the raw-only candidate DTO, its same-admission capture/reconciliation, and the listed progress documents. Do not add persistence, compaction, new actor behavior, or UI.
