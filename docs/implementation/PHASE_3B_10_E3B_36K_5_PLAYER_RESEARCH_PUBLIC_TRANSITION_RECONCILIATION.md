# E3B.36K.5 — PlayerResearch Public Transition Source Reconciliation

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Architecture is authorized by the E3B exact-continuation ADR addendum “36K.5 PlayerResearch public transition source reconciliation”. Production compile passed and an independent Terra Max source review found no P0/P1 blocker. No tests were added or run.

## Goal

Classify each attached PlayerResearch public-evidence snapshot as exactly sourced from the same trusted Career's confirmed transition archive, or retain it as `UNKNOWN` when any lineage, prefix, sequence, or projection check fails.

## In Scope

- Reconcile each attached public evidence item in the existing private 36K raw candidate.
- Use the same-cut PlayerResearch owner and 36E transition archive; create no caller-supplied coverage claim.
- Require trusted fresh-root lineage, unchanged same-root notebook/journal/generation, the closed writer crosswalk, a complete confirmed archive prefix, a unique source sequence, and exact equality with the canonical `snapshotSource` projection.
- Report `NO_REFERENCES` for zero public attachments; it does not imply overall completeness.
- Update ADR, Phase, E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Changing PlayerResearch attachments, notebook behavior, public APIs, evidence schema, or write routes.
- Trade-evidence attachment reconciliation, actor decisions, quote/depth consumption, or cross-generation rebind.
- Using ticks, times, summaries, or similar values to infer sources.
- All-owner completeness, Career storage/restore/publish, summaries, gameplay changes, or UI.

## Architecture Decision Reference

- E3B exact-continuation ADR addendum “36K.5 PlayerResearch public transition source reconciliation”.
- Existing E3B.12 PlayerResearch owner, E3B.36E transition archive, E3B.36F same-root cut, and E3B.36K private candidate.

## Dependencies

- Trusted fresh Career factory lineage and tick-zero bootstrap witness.
- Closed Career PlayerResearch writer crosswalk: both current public-evidence writers resolve from the same current journal and use `PlayerResearchNotebook.snapshotSource`.
- Complete confirmed 36E transition archive prefix in the same private candidate.

## Affected Modules / Files / Contracts

- `persistence/session/GameSessionRuntime.java`: private raw candidate, archive lookup, canonical projection comparison, and per-reference coverage.
- `application/research/PlayerResearchNotebook.java` and `CareerPlayerResearchOwnerSnapshot.java`: existing source projection and detached evidence snapshots, read-only use.
- `application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`: same-cut archive entries and metadata.
- E3B ADR, this Phase, `docs/architecture/gaps.md`, owner inventory, and E1–E4 progress.

## Acceptance Criteria

1. Only a trusted fresh Career capture with same root/notebook/journal/generation and the verified closed writer crosswalk may receive an exact-source classification.
2. The 36E archive must be a complete confirmed prefix; the attachment sequence must resolve uniquely to the same Career, `CAREER_ROOT_PUBLIC_INTELLIGENCE/PRIMARY`, and generation.
3. Use the existing canonical `PlayerResearchNotebook.snapshotSource(record, symbol)` method and compare the full resulting record to the attached snapshot, including symbol, layer, type, transition kind, observed tick, direction, strength, summary truncation, and `summaryComplete`.
4. A private candidate result is produced for every public evidence attachment. Only full matches are `EXACT`; all other cases retain the attachment and are `UNKNOWN`.
5. Empty public-evidence lists report `NO_REFERENCES` with a zero count and do not raise any completeness claim.
6. Multiple hypotheses may reference the same transition; archive uniqueness is checked per source sequence, not by rejecting repeated attachments.
7. Trade evidence and all other source families remain unclassified by this Phase. No all-owner completeness, storage, restore, or publish claim is made.

## Verification Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` in `StockMainAction/`.
- Obtain independent narrow Terra Max source review of the writer crosswalk, same-cut archive identity/completeness, sequence uniqueness, canonical projection comparison, `UNKNOWN` retention, and unchanged storage denial.
- Do not add or run tests, launch services, run a broad Maven suite, or inspect UI.

## Risks / Residuals

- Existing evidence stores generation/sequence rather than a permanent stable producer key; exact linkage is valid only within the proven same-root generation and complete archive prefix.
- A new writer, notebook/journal replacement, restore/rebind, projection change, or sequence reuse invalidates the route-independent proof and requires a new ADR or attach-time receipt.
- This Phase does not prove trade evidence sources, depth consumption, all-owner continuation, or save durability.

## Rollback

Remove only the private candidate classification/join and report all attachment links as `UNKNOWN`. Preserve existing evidence and archive; do not alter Career storage gates.

## Open Questions / Stop Conditions

Stop exact classification if notebook/journal lineage, writer closure, archive prefix integrity, source uniqueness, or canonical projection cannot be proven in the same capture. Do not infer an exact link from partial field equality.

## Implementer Boundary

Only modify the private 36K candidate's PlayerResearch public-evidence reconciliation and listed documentation. Do not change PlayerResearch mutation/DTOs, trade evidence, other source families, all-owner completion, storage, summaries, or UI.

## Acceptance Criteria Results

1. **PASS.** Candidate captures the active notebook and public journal under the existing root lifecycle admission, checks that neither binding changed during capture, and matches both detached owner stamps to the trusted Career stamp and generation.
2. **PASS.** Only a complete confirmed archive prefix with matching Career/producer/instance/generation/sequence is indexed; duplicate or malformed sequences fail closed to `UNKNOWN`.
3. **PASS.** Each attachment is compared against the full existing `PlayerResearchNotebook.snapshotSource(record, symbol)` result.
4. **PASS.** Every public attachment receives a private `EXACT` or `UNKNOWN` link result; unmatched attachments and their original immutable snapshots remain present.
5. **PASS.** An empty public-evidence set reports `NO_REFERENCES`; it does not assert completeness.
6. **PASS.** Reuse of one archive transition across different hypotheses is allowed; uniqueness is enforced for archive source sequences.
7. **PASS.** Trade evidence remains outside this classification. Overall continuation remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`, and Career storage remains unsupported.

## Verification and Residuals

- `mvn -q -DskipTests compile` passed after the final implementation edits.
- Independent Terra Max review found no P0/P1 blocker and confirmed the private same-cut join, archive checks, canonical projection comparison, fail-closed link states, and unchanged storage gate.
- No tests or runtime failure/concurrency checks were run. The dirty worktree contains untracked implementation files, so clean HEAD diff attribution is unavailable.
