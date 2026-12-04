# E3B.36K.3 — Trusted Career Bootstrap Baseline

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Production compile passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. No tests were added or run.

## Goal

Prove that a fresh Career's first continuation baseline is installed before logical tick zero, so owner history added after model construction does not omit any gameplay tick or root command.

This closes only the trusted bootstrap boundary. The raw all-owner candidate remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; it does not enable Career persistence.

## In Scope

- Record the model-ready Career day/symbol and require tick zero with the model scheduler stopped on the private trusted factory path.
- After the exact trusted root claims the still-unstarted model, create a one-use bootstrap evidence record before installing activity, tick-input, and close-summary owners.
- Store that evidence on the root and include it in the private raw continuation candidate.
- Require the 36I tick-input streams and 36J.1/36J.2 history owners to report the exact tick-zero install baseline captured by the trusted witness.
- Keep aggregate continuation coverage and persistence authorization unchanged.

## Out of Scope

- 36J.3B actor/research-to-quote observation provenance or quote/depth summarization.
- Full cross-owner source/reference reconciliation, 30-day capacity, encoded/decoded budget, save/load/restore/publish, E3C durability, News, or UI.
- Changes to Career, Legacy, or Sandbox gameplay behavior.

## Architecture Decision Reference

- Reuse the adopted [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md), which assigns bootstrap no-gap proof to E3B.36K.
- Reuse the trusted factory and same-admission raw-candidate boundaries from [36K.1](PHASE_3B_10_E3B_36K_1_CAREER_RAW_CONTINUATION_CANDIDATE.md) and [36K.2](PHASE_3B_10_E3B_36K_2_CAREER_RAW_OWNER_COMPLETION.md).
- No owner, persistence, restore, or public API contract changes; no ADR reopen is required.

## Dependencies

- E3B.36I, 36J.1, 36J.2, 36K.1, and 36K.2.
- `GameSessionRuntime.createCareer` remains the sole trusted origin for this witness; the newly bootstrapped model stays local until the root constructor claims it.

## Affected Modules / Files / Contracts

- `GameSessionRuntime.java`: trusted model-ready stamp, one-use root bootstrap evidence, and raw-candidate install-baseline reconciliation.
- This Phase record, E1–E4 progress specification, owner inventory, and `gaps.md`.
- No save/load wire schema or `CareerStorageCapability` changes.

## Acceptance Criteria

1. The trusted origin binds only a fresh Career model at tick zero while its model scheduler is stopped; the ready day/symbol are retained for exact comparison at root claim.
2. The root witness can be created once only after the exact trusted root/model claim and before post-install history owners are installed; it rejects tick advancement, scheduler start, stale generation, wrong model, wrong thread, or changed ready day/symbol.
3. `markRootClaimCompleted` requires the witness, and failed witness creation prevents root publication and follows the existing failed-root cleanup path.
4. The private raw candidate validates the witness against the 36I stream install day/tick and the 36J.1/36J.2 day, phase, trading-tick, phase-epoch, and tick baselines.
5. The candidate records `TRUSTED_FACTORY_PRE_TICK_BASELINE`, while overall coverage remains `UNKNOWN_UNPROVEN` and `careerPersistenceAllowed()` remains false.
6. No gameplay decisions, owner writers, Legacy/Sandbox behavior, storage APIs, or UI are changed.

## Verification Strategy / Expected Evidence

- `mvn -q -DskipTests compile` in `StockMainAction/`.
- Independent narrow source review of origin secrecy, one-use witness lifecycle, constructor ordering, install baseline joins, and unchanged persistence denial.
- No tests, runtime launch, native UI, or broad Maven suite in this slice, consistent with the request to keep validation narrow.

## Risks

- The no-gap proof relies on the private factory keeping the fresh model unexposed between constructor completion and root claim; source review must confirm no callback or scheduler starts during that interval.
- This witness proves only the first root/history baseline. It does not reconcile every retained owner reference or prove history capacity.
- Dynamic scheduler and concurrent lifecycle interleavings are not exercised.
- `GameSessionRuntime.java` and several related files are untracked in the current Git worktree, so a HEAD diff cannot establish whole-file change attribution; review covered the scoped symbols and call path.

## Rollback

Remove the private witness and candidate baseline gate. Keep Career persistence disabled and preserve all existing owner capture and fail-closed behavior.

## Open Questions

- None for this bounded source-proof slice. Full 36K, 36J.3B, capacity, and E3C gates remain open.

## Implementer Boundary

Only the trusted bootstrap witness, same-candidate baseline checks, and the listed progress documents. Do not change gameplay, persistence authorization, restore/publish, News, or UI.
