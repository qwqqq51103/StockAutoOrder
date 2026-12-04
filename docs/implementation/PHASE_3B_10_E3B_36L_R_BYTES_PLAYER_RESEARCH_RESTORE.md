# Phase 3B.10 E3B.36L-R bytes PlayerResearch owner restore

**Phase ID:** `E3B.36L-R.BYTES-PLAYER-RESEARCH-RESTORE-1`  
**Status:** `DONE_WITH_RESIDUAL_RISK`

## Goal

Restore slot 2 PlayerResearch from the canonical bytes cut into private quarantine on the isolated bytes target, preserving complete notebook and stable identity-sequence state and the existing source-bound behavior.

## In Scope

- Modify only the `GameSessionRuntime.java` bytes cut, target, authority, private permit issuer, and coordinator.
- After slot 2 readback, continue the existing slot 34 restore order.
- Add this Phase and update the E3B ADR closeout, `gaps.md`, and E1–E4 progress index.

## Out of Scope

Do not create `CareerLineage`, call `installPlayerResearchOwner`, install the notebook or sequence into the model/shared aggregate, or expose quarantine access to slot 3. Slot 3 needs a separate ADR. Do not change public API, source-bound permit semantics, owner schema/codec, Legacy/Sandbox, AC6/all-owner, storage, publication, scheduler, UI, or gameplay. Do not add or run tests.

## Architecture Decision Reference

- [E3B ADR Slot 2 PlayerResearch addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-playerresearch-owner-restore-slot-2), `ADOPTED_WITH_GATES`.

## Dependencies

- Slot 2 comes from the same canonical bytes-decoded cut.
- Existing bytes readbacks: Identity/Day, participant accounts, OrderBook, committed player trades, player LIMIT history, transaction history, and slot 17 daily close-summary history.
- Reuse existing stable-sequence construction, notebook detached restore seam, and full readback.
- On success, continue the existing slot 34 restore order.

## Affected Modules / Files / Contracts

- Runtime: `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`, limited to the private slot-2 bytes path.
- Documentation: this Phase, `docs/architecture/adr-career-exact-continuation-e3b.md`, `docs/architecture/gaps.md`, and `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`.
- Keep the existing source-bound `CareerPlayerResearchOwnerRestorePermit` constructor, binding, installation, and consumption behavior unchanged. Do not modify the owner, codec, or public model API.

## Acceptance Criteria

1. Restore slot 2 only after all listed prerequisite readbacks succeed; continue to slot 34 only after slot-2 readback. Any failure aborts and discards the candidate.
2. Validate the source DTO capture identity against CareerId, generation, day, phase, trading ticks, phase epoch, simulation tick, and symbol. Do not treat encoded `TRUSTED_FACTORY` origin as source trust.
3. Bind a private one-use child to the canonical cut, source DTO, candidate target, notebook, stable sequence, issuing thread, CareerId, and source generation N / target generation N+1.
4. Reuse the existing restore seam and preserve hypotheses, evidence order and values, receipts, revisions, stable IDs, allocator state, and source-generation semantics; rebind generation-scoped state only as the existing seam defines.
5. Full readback confirms the rebased notebook state and stable-sequence state. On success, store the notebook and sequence only in `CareerBytesDecodedRestoreTarget` private quarantine fields.
6. Do not create lineage, install to the shared aggregate/model, let the bytes diagnostic satisfy `isComplete()`, or authorize slot-3 access.
7. On validation, permit, restore, readback, or cleanup failure, revoke authority, clear quarantine references, and discard the whole candidate. Do not claim rollback of a partially mutated owner.
8. Keep the source-bound permit path and restore behavior unchanged.

## Test Strategy / Expected Evidence

- Run only `mvn -q -DskipTests compile` once from `StockMainAction/`.
- Complete one independent narrow review; no tests or diagnostic invocation.
- Map the acceptance criteria to code and report residual dynamic risks.

## Risks

- Treating encoded `TRUSTED_FACTORY` as a source credential would cross the trust boundary.
- Installing quarantine data in the shared aggregate could change the existing lineage/completeness contract.
- Omitting notebook fields or rebinding generations incorrectly could break exact continuation.

## Rollback

Remove only slot-2 bytes decode, private permit branch, quarantine fields, readback gate, coordinator wiring, and this Phase's progress entries. Preserve the source-bound permit, owner, codec, and envelope. No migration is needed.

## Open Questions / Stop Conditions

No architecture questions remain. Stop and request a new ADR if implementation requires slot-3 access, aggregate installation, trust changes, or source-bound permit changes.

## Implementer Boundary

Implement only this Phase's private bytes runtime and listed documentation scope. Do not touch slot 3, other missing slots, AC6/all-owner, terminal, storage, publication, or UI.

## Outcome / Evidence

- Slot 2 is decoded from the canonical revision-3 cut after transaction history and slot-17 daily close-summary readback. The existing notebook restore seam preserves and reads back hypotheses, evidence, receipts, stable IDs, revisions, and allocator state.
- The private bytes permit binds the source DTO, bytes target, stable identity sequence, CareerId, issuing thread, and N→N+1 generation. The restored notebook and sequence are kept only in target quarantine fields, which are cleared when the candidate closes. Slot 34 is gated on successful slot-2 readback.
- The existing source-bound restore branch and `TRUSTED_FACTORY` aggregate installation remain separate and unchanged by this private path. No slot-3 accessor or caller was added.
- `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings.
- No tests or diagnostic invocation were run. Malformed input, permit misuse, partial mutation, and cleanup remain dynamically unverified. `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable.
- This completes only slot-2 bytes diagnostic restoration; source trust, slot 3, AC6/all-owner, Career storage, publication, and playable continuation remain open.
