# E3B.36K.12 — L1 fact depth-source reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Production compile passed; the independent narrow source review found no P0/P1 blocker. This is a private continuation-candidate classification only. It does not enable Career storage.

## Goal

Classify whether every current and prior depth sample consumed by the captured 36I public-market facts links to the same-cut 36J.2 quote/depth history, whose activity ranges in turn link to 36J.1 source events.

## In Scope

- Derive one private `L1_FACT_DEPTH_SOURCES_EXACT` / `UNKNOWN` result from the candidate's existing current-depth, prior-depth, and quote-to-activity reference checks.
- Preserve this result when the detached candidate is copied through K7–K11 replay classifications.
- Update the E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Replaying or changing any live writer, 36I fact, 36J.1/36J.2 history, actor decision, or PlayerResearch route.
- Price/trade/candle provenance, other consumers, summary/eviction, capacity claims, all-owner completeness, persistence, restore, publish, or UI.
- Changing K8's L1 replay result or treating this depth-only link as proof that the complete market fact is sourced.

## Architecture Decision Reference

- E3B exact-continuation ADR and its E3B.36K.4, E3B.36J.3B.1, and E3B.36J.3B.2 addenda.
- [Current-depth receipt](PHASE_3B_10_E3B_36J_3B_1_L1_CURRENT_DEPTH_SOURCE_RECEIPT.md), [prior-depth receipts](PHASE_3B_10_E3B_36J_3B_2_L1_PRIOR_DEPTH_SOURCE_RECEIPTS.md), and [quote/depth-to-activity reconciliation](PHASE_3B_10_E3B_36K_4_CAREER_QUOTE_ACTIVITY_REFERENCE_RECONCILIATION.md).

## Dependencies

- Same-cut trusted Career candidate with its 36I fact history, 36J.1 activity history, and 36J.2 quote/depth history.
- Existing current-depth, prior-depth, and quote-to-activity coverage checks.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: retain the derived private coverage in the raw candidate and its copy constructor.
- This Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.
- No public contract, persisted format, live behavior, or storage capability changes.

## Acceptance Criteria

1. `L1_FACT_DEPTH_SOURCES_EXACT` is recorded only when all three existing coverage results are exact: current 36I depth receipts to 36J.2 rows, ordered prior-depth receipts to 36J.2 rows, and 36J.2 activity ranges to 36J.1 events.
2. Any missing, unknown, mismatched, or out-of-range link produces `UNKNOWN`; all raw owners and inputs remain unchanged.
3. The result survives every immutable candidate-copy step.
4. The result is explicitly depth-only: it does not prove price/trade/candle provenance, other consumers, overall continuation, or save eligibility.
5. K8/K9/K10/K11 classifications, live producers, public APIs, gameplay, Career storage, restore, and UI remain unchanged.

## Test Strategy / Expected Evidence

- Run one production `mvn -q -DskipTests compile` in `StockMainAction/`.
- Do not add or run tests, launch the app, inspect UI, or run broad validation.
- Review the exact three prerequisite coverages, candidate copy preservation, scope isolation, and unchanged `CareerStorageCapability.UNSUPPORTED`.

## Risks / Residuals

- Existing source coverage is limited to the depth components and their quote/activity links. Other public-market fact fields and consumers remain unproven.
- Runtime interleavings, capacity, complete continuation, and durability remain unresolved.

## Rollback

Remove only the private derived classification and its candidate-copy field. Existing source receipts and raw histories remain intact; no persistence behavior changes.

## Implementer Boundary

Only add this private derived coverage and update the listed progress documents. Do not change any source receipt producer, other reconciliation result, gameplay, persistence, restore, or UI.

## Implementation Evidence

- `L1FactDepthSourceCoverage` is exact only when the existing current-depth, prior-depth, and quote-to-activity coverages are all exact; any other combination is `UNKNOWN`.
- The immutable candidate copy constructor preserves the classification.
- Production compile: `mvn -q -DskipTests compile` — PASS. No tests were added or run.
- Independent narrow Terra Max review: no unresolved P0/P1; the review's documentation P2 was corrected in the architecture gap before closeout.
- Residuals: source proof remains limited to L1 depth lineage. Other fact fields, consumers, all-owner completeness, storage, durability, and runtime interleavings remain unresolved.

### Prior-Depth Sliding-Window Correction (2026-11-24)

The prior-depth source coverage check now enforces nondecreasing receipt sequence within each 36I fact input's sample list, then resets for the next input. The provider deliberately carries an overlapping rolling window across ticks; comparing one tick's last sequence with the next tick's first sequence incorrectly classified valid history as `UNKNOWN`. This correction changes no receipt, owner row, or coverage source; true within-window mismatches remain `UNKNOWN`.

The detached 36L-R target-row reconciliation applies the same per-input ordering and compares each receipt to both its same-cut source row and target projection row. Production compile passed; Terra Max review found and closed the cross-window P1, with re-review `PASS_WITH_RESIDUAL` and no unresolved P0–P3. No tests were added or run. Sliding-window runtime data and mismatch/failure cases remain unverified.
