# E3B.36J.3B.2 — L1 Prior-Depth Sample Source Receipts

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Production compile passed. Independent Terra Max review found no P0/P1 blockers. Architecture is authorized by ADR addendum “E3B.36J.3B.2 L1 prior-depth sample source receipts”.

## Goal

Preserve the exact 36J.2 source identity for each trusted Career L1 fact input's prior-depth sample, retaining `UNKNOWN` wherever the source cannot be proven.

## In Scope

- Pair each provider-owned `DepthSample` with immutable source identity/status through append, cache, 64-entry eviction, reset, and detached capture.
- Record receipts in sample order, bound to the exact 36I fact `EventKey` and pass stamp.
- Reconcile each receipt against the same-cut 36J.2 raw quote/depth history in the private 36K candidate.
- Update the ADR, Phase, E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Model PRE_TICK / player POST_PASS provenance, other actor decisions, G-06, or PlayerResearch.
- Changes to public `PublicMarketFactFrame` fields, Legacy/Sandbox behavior, gameplay, UI, summary/eviction policy, capacity claims, Career storage, restore, or publish.

## Architecture Decision Reference

- E3B exact-continuation ADR addendum “E3B.36J.3B.2 L1 prior-depth sample source receipts”.
- Existing E3B.36J.3B.1 source identity, 36I failure latch, and 36J.2 append-only quote/depth owner.

## Dependencies

- E3B.36I, E3B.36J.2, E3B.36K.1–36K.4, and E3B.36J.3B.1.

## Affected Modules / Files / Contracts

- `application/intelligence/PublicMarketFactProvider.java`: paired sample/source history and cache.
- `application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`: provider state and revision.
- `persistence/session/CareerPublicIntelligenceTickInputHistoryOwner.java` and `CareerPublicIntelligenceTickInputHistorySnapshot.java`: ordered, fact-bound prior receipts and revision.
- `persistence/session/GameSessionRuntime.java`: exact prior-depth/source reconciliation and `UNKNOWN` coverage.
- E3B exact-continuation ADR, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. Each provider depth sample and its immutable source identity/status occupy one paired entry through append, eviction, reset, cache, and detached owner capture.
2. Each 36I fact input contains receipts ordered one-to-one with its `recentDepthSamples`, bound to that fact key and pass stamp.
3. Each exact receipt identifies Career, generation, producer/book, and owner sequence; sequence reuse across samples is allowed.
4. Same-tick cache hits reuse the original frame and receipts without rereading or inferring sources.
5. Unknown/missing source remains `UNKNOWN`; no tick/value matching or backfill is allowed.
6. The 36K candidate checks receipt identity, consumer key/pass, sample index, sequence range, and bid/ask availability and visible depth against the exact 36J.2 row. Any mismatch keeps raw records and marks prior-depth coverage `UNKNOWN`.
7. If fact or receipt publication is committed or uncertain but its result is unknown, the existing 36I failure latch freezes further admission.
8. No summary, eviction policy change, Career storage, restore, or publish is enabled; overall continuation remains `UNKNOWN_UNPROVEN`.
9. Legacy/Sandbox behavior and the public fact-frame contract are unchanged.

## Verification Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` in `StockMainAction/`.
- Obtain independent narrow Terra Max source review of pair alignment, cache/eviction/reset, snapshot revision, failure-latch order, and 36K joins.
- Do not add or run tests, launch services, run a broad Maven suite, or inspect UI.

## Risks / Residuals

- Equal depth values do not prove source identity; missing or uncertain links remain `UNKNOWN`.
- The provider's 64-entry bound does not prove 30-day retention or save-budget capacity.
- Other actor/research provenance, full continuation completeness, and persistence remain open.

## Rollback

Stop creating prior-depth receipts for new trusted Career roots after active roots end. Keep existing 36I and 36J.2 raw history; if the receipt/join is removed, coverage stays `UNKNOWN` and Career storage stays disabled.

## Open Questions / Stop Conditions

No product decision is pending. Stop the affected linkage if sample and source cannot be paired at the same capture, receipt cannot share the fact reservation, or cache/eviction/reset cannot keep pairs aligned. Do not reconstruct a missing source.

## Implementer Boundary

Only modify the paired provider history/cache, 36I receipt snapshot, 36K exact join, and listed documentation. Do not expand to inference streams, other actors, PlayerResearch, summary/eviction, storage, or UI.

## Implementation Outcome

- Provider depth samples now retain their exact source pair through cache, 64-entry eviction, reset, and detached capture.
- Each confirmed 36I L1 fact carries index-ordered prior-depth receipts bound to the same fact key/pass; provider and history snapshot revisions were advanced.
- The private 36K candidate checks each receipt against the same-cut 36J.2 owner record and keeps unknown/mismatched links as `UNKNOWN`.
- Source and detached-target checks require nondecreasing sequence only within one fact input's sample window; they reset at the next input because provider history is a rolling window with cross-tick overlap. This prevents valid windows from being marked `UNKNOWN` without inferring any missing source.
- Production `mvn -q -DskipTests compile` passed. Independent narrow Terra Max source review found no P0/P1 blockers. No tests were added or run.
- Residuals: full Git-diff attribution is unavailable because the source and Phase/ADR files are untracked in the existing worktree; dynamic lock interleavings and failure injection were not exercised. Other consumer provenance, 30-day capacity/save budget, full continuation, and Career storage remain open.
