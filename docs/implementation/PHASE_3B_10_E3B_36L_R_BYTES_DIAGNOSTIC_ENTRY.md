# Phase 3B.10 E3B.36L-R bytes-only owner diagnostic entry

**Phase ID:** `E3B.36L-R.BYTES-OWNER-DIAGNOSTIC-ENTRY-1`  
**Status:** `DONE_WITH_RESIDUAL_RISK`

## Goal

Connect the existing private source-free bytes-decoded owner restore to the already-authorized in-process Career continuation diagnostic. This makes the accepted bytes-only reconstruction route explicitly reachable without adding another caller, input API, storage path, or candidate publication route.

## In Scope

- In `GameSessionRuntime.runCareerContinuationDiagnostic()`, encode the exact trusted capture frame as the existing canonical typed envelope and invoke the existing private bytes-decoded owner restore.
- Require bytes-decoded owner readback to complete and the isolated candidate to be closed before continuing into the existing source-bound detached restore and seal.
- Clear the temporary encoded byte array after the bytes-only candidate has been disposed, on success or failure.
- Record that this bytes-only child restores only its existing owner set; the source-bound path remains responsible for AC4/AC6, terminal readback, and diagnostic seal.

## Out of Scope

- A second caller or public API, externally supplied bytes, save/load, repository/service/slot wiring, UI, target return/publication, scheduler/tick/transaction execution, or `CareerStorageCapability` changes.
- Changes to owner DTOs/codecs, envelope revision, restore permits, locks, AC4/AC6 classification, terminal semantics, or the source-bound path.
- Claiming source authenticity, complete exact continuation, formal persistence, or playable restart from a discarded diagnostic candidate.
- Tests or runtime invocation, per the user's current direction.

## Architecture Decision Reference

- [E3B exact-continuation ADR: source-free bytes owner restore addenda](../architecture/adr-career-exact-continuation-e3b.md).
- [E3B.36L-R in-process diagnostic entry](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-in-process-detached-continuation-diagnostic-entry), which remains the only public in-process entry and immediately discards every candidate.
- [Source-bound diagnostic Phase](PHASE_3B_10_E3B_36L_R_AC4_AC6_DIAGNOSTIC_ROUNDTRIP.md).

## Dependencies

- Trusted active Career capture remains `AFTER_MARKET` and releases its root lock before restore.
- Existing canonical revision-3 envelope encode/decode and the complete current `restoreCareerBytesDecodedOwnersForDiagnostics` sequence.
- Existing source-bound restore, AC4/AC6, terminal, seal, and cleanup gates remain unchanged and mandatory.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: existing diagnostic orchestration only.
- This Phase, `docs/architecture/gaps.md`, and `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`.
- No public method signature, model API, repository contract, save wire, or authority contract changes.

## Acceptance Criteria

1. The sole public diagnostic entry encodes only its exact just-captured trusted frame; no caller can supply arbitrary bytes, source, seed, clock, or model.
2. Bytes-only restoration uses the existing private bytes authority, canonical decoded cut, one-use owner permits, ordered model readbacks, and unconditional target disposal.
3. The bytes-only child must fully dispose before source-bound target construction begins; both candidates remain isolated and are discarded on all outcomes.
4. Temporary encoded bytes are cleared in `finally`, including when bytes decode, owner restoration, or cleanup fails.
5. Source-bound AC4/AC6, terminal-state readback, and diagnostic sealing remain required; the bytes-only child does not replace or bypass them.
6. No storage, filesystem/network I/O, UI, gameplay execution, scheduler, callback, target publication, or capability enablement is introduced.
7. Production compile and independent narrow review pass. No tests or diagnostic invocation are run; runtime behavior remains unverified.

## Test Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` once from `StockMainAction/`.
- Independently review byte provenance, call ordering, candidate cleanup, temporary-byte clearing, and preservation of all existing source-bound gates.
- Do not add/run tests or invoke the diagnostic entry.

## Risks

- The entry now performs an additional full-envelope decode and isolated bytes-owner reconstruction before the source-bound reconstruction, increasing CPU and peak allocation. Single-flight remains per runtime; heap headroom is not measured.
- The bytes-only candidate proves only its existing owner readbacks. It does not restore terminal state or prove source trust; those remain in the source-bound path and future load/publish gates.
- No dynamic restore, cleanup, wrong-thread, permit, or lock-interleaving behavior is demonstrated by compilation.

## Rollback

Remove only the bytes encode/call/wipe sequence from `runCareerContinuationDiagnostic()` and this Phase evidence. Preserve the private bytes owner restore implementation and existing source-bound diagnostic entry.

## Open Questions

No gameplay values are introduced. Formal source-free restoration, terminal-state integration into a loaded candidate, Career storage durability, checkpoint recovery, and publication authority remain open.

## Implementer Boundary

Modify only the existing private bytes diagnostic helper annotation/comment and the existing `runCareerContinuationDiagnostic()` orchestration, plus this Phase and listed progress documents. Do not alter owner restore bodies, model APIs, storage, publication, or UI.

## Implementation Closeout

`mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. The review confirmed bytes originate only from the just-captured trusted frame, the private bytes candidate completes readback and disposal before source-bound candidate construction, temporary encoded bytes are cleared on both success and failure, and existing source-bound AC4/AC6, terminal, and seal gates remain in sequence. No tests were added or run and the diagnostic entry was not invoked. Dynamic bytes restoration, cleanup, and actual heap usage remain unverified; Career storage remains `UNSUPPORTED` and playable restart is not enabled.
