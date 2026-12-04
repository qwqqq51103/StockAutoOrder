# E3B.36J.3A — Career G-06 Consumed Activity Links

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23)

Production compile passed after the trusted-bootstrap activation correction. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1; one initial P2 was fixed and re-reviewed closed. No tests were added or run.

## Goal

Record which anonymous public activity events Lao Wang's G-06 observer actually processed in trusted fresh Career, with exact source identity. Preserve accepted no-new-event observations because they can advance cognitive decay.

## In Scope

- Capture accepted G-06 observer windows, prior/current source high-water, and exact newly processed activity events.
- Carry the immutable receipts through the existing detached Career G-06 owner snapshot.
- Preserve existing PlayerResearch stable hypothesis and public-transition references without deriving quote/depth links from ticks.
- Keep quote/depth raw when summary eligibility is not positively proven.

## Out of Scope

- 36J.2 quote/depth eviction or physical compaction.
- A complete quote/depth consumer map for every NPC/player decision path.
- A new PlayerResearch-to-quote/depth source lineage, 36K bootstrap reconciliation, persistence, restore, or UI.

## Architecture Decision Reference

[E3B exact-continuation ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j3a-career-g-06-consumed-activity-links)

## Dependencies

- E3B.36J.1 trusted Career public activity source history.
- E3B.36J.2 quote/depth history owner.
- Adopted G-06 behavior and E0-6/E3 retention rules.

## Affected Modules / Files / Contracts

- `AnonymousPlayerActivityRuntime`: accepted-observation receipt preparation and append.
- `CareerAnonymousPlayerActivityOwnerSnapshot` revision 2: detached immutable receipt DTO.
- `StockMarketModel`: enable receipt retention only for restricted Career.
- Career research reference identity remains `(CareerId, generation, stable hypothesis ID, public transition sequence)`.

## Acceptance Criteria

1. **PASS:** An accepted observation records its tick/window, prior and current activity sequence high-water, and exact new source events processed. Rejected/incomplete/future-containing observations are not marked consumed.
2. **PASS:** Accepted observations with an empty new-event delta are retained, preserving evidence that cognitive decay/clock advancement occurred.
3. **PASS:** Detached snapshots validate contiguous observation IDs, monotone ticks, exact prior source high-water chaining, and final source high-water.
4. **PASS:** Each event remains addressable by Career/generation, `CAREER_PUBLIC_MARKET_ACTIVITY`, `ORDER_BOOK:PRIMARY`, and source sequence; original event values remain available when a 36J.1 join is unresolved.
5. **PASS:** Career research references remain attached to their exact stable public-intelligence transition identities; no same-tick/value-based quote/depth join is created.
6. **PASS_WITH_RETENTION:** No quote/depth row is summarized or evicted without positive proof that it is unreferenced, unused by every actor decision path, and semantically redundant. Existing raw records remain intact; full summary/compaction is a follow-up once provenance coverage exists.
7. **PASS:** Non-restricted production, Sandbox, Legacy, player orders, and actor decision outcomes are unchanged by this owner-only receipt capture.

## Test Strategy / Expected Evidence

- Production compile.
- Independent narrow source review of observation acceptance predicate, source-sequence selection, preallocation before cognition mutation, detached snapshot validation, and Career-only activation.
- No new tests or broad suite for this source-history slice.

## Verification Results

- **Production build:** `mvn -q -DskipTests compile` — PASS (exit 0).
- **Independent source review:** `PASS_WITH_RESIDUAL`; AC1–AC5 and AC7 PASS, AC6 PASS_WITH_RETENTION; 0 unresolved P0/P1. The initial P2 for ordinary Career receipt activation was fixed by requiring the trusted bootstrap owner and closed on re-review.
- **Tests:** none added or run, per the approved narrow verification boundary.

## Risks

- Receipt history grows with accepted Career observations; long-run 30-day capacity and total save-budget fit are not measured here.
- Exact quote/depth-to-research and all-actor decision provenance is not yet available, so no 36J.2 record is presently eligible for lossy summary.
- Runtime failure injection, lock interleavings, and persistence/restore behavior remain unverified and out of scope.

## Rollback

Disable receipt capture for newly created Career roots after active roots end. Do not alter G-06 decisions or remove previously captured source activity/research data.

## Open Questions

- Which additional actor decision inputs must publish exact quote/depth source references before summary eligibility can become non-empty?
- What bounded summary/canonical-reference representation should 36J.3B use while preserving post-restore fact identity?

## Implementer Boundary

Only the files listed in the approved scope and the associated E3B progress documents. Do not add persistence, restore, eviction, player-facing UI, or unrelated actor behavior.
