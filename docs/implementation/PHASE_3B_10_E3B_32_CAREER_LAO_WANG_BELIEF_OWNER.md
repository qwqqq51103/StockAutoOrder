# Phase 3B.10 E3B.32: Career Lao Wang Belief owner

## Status

`DONE_WITH_RESIDUAL_RISK`

## Goal

Capture Lao Wang's exact Career Belief owner state as a detached revision-1 value, without changing gameplay or enabling Career persistence.

## In Scope

- Fixed owner `actor.lao_wang` / `RETAIL_INVESTOR:3`.
- Root → model → wrapper → Belief runtime one-use capture permits at the existing lifecycle cut.
- Raw model, wrapper, Belief runtime, and engine fields listed by the E3B ADR addendum.
- Owner inventory, Career parent specification, ADR, and Gap status.

## Out of Scope

- Mode activation, gameplay behavior, G-06, Goal/Risk/support continuation, all-owner frame, restore, save/load/publish, E3C, E4 changes, UI, Legacy/Sandbox behavior, V1/V2 schema changes, and test additions.

## Architecture Decision Reference

- [E3B exact-continuation ADR: E3B.32 addendum](../architecture/adr-career-exact-continuation-e3b.md)
- [Career owner inventory](../architecture/career-continuation-owner-inventory.md)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)

## Dependencies

- Trusted Career root and lifecycle cut from E3A/E3B.
- E3B.20 fixed Lao Wang `NamedAgentRuntime` identity and Career getter denial.
- Architect-approved E3B.32 owner manifest and default-mode boundary.

## Affected Files and Contracts

- `CareerLaoWangBeliefOwnerSnapshot` immutable detached DTO.
- `LaoWangBeliefRuntime` and `LaoWangRuntime` exact copy seams.
- `StockMarketModel` model/child permits and fixed-roster capture.
- `GameSessionRuntime` trusted-root permit and internal capture route.
- This Phase, E3B ADR, owner inventory, E1–E4 parent specification, and `gaps.md`.

## Acceptance Criteria

1. The capture is restricted to a trusted fresh Career root and the exact Lao Wang actor/runtime binding.
2. It preserves raw model/wrapper/runtime latches and modes, configured diagnostic capacity, actual view/evidence, ordered queues/trace, counters, and exact signed engine continuation.
3. Data is immutable and detached; invalid mode, origin, identity, stamp, capacity, or bounds fail closed.
4. Capture holds root → model lifecycle → wrapper → Belief runtime → engine lock order and performs no gameplay mutation, callback, RNG draw, I/O, account access, or OrderBook lock.
5. `CareerStorageCapability` remains `UNSUPPORTED`; no all-owner completeness or restore claim is made.

## Verification and Expected Evidence

- Run production `mvn -q -DskipTests compile` only. Do not add or run tests per the user's request.
- Independent review checks the phase contract, immutable copy, lock/permit chain, raw field crosswalk, and scope. Record dynamic permit replay, wrong-thread, lock-interleaving, non-empty-state, and mode-parity evidence as residuals.

## Closeout

- Acceptance criteria 1–5: `PASS` for the source-backed trusted-root gate, fixed actor/runtime binding, detached raw owner copy, capture lock order, and unchanged unsupported Career storage boundary.
- Production `mvn -q -DskipTests compile`: `PASS` on 2026-11-17. Tests were not run, per user direction.
- Independent review: `PASS_WITH_RESIDUAL`; no unresolved P0/P1. Dynamic permit replay/wrong-thread cases, lock interleavings, non-empty runtime state, and Legacy/Sandbox parity remain unverified.
- Residual: diagnostic shadow has no production reader in the source crosswalk; reopen if that changes. Full dirty-tree attribution is limited by pre-existing dirty/untracked files.
- Career storage remains `UNSUPPORTED`; all-owner frame, restore, E3C durability/publish, E4 multi-day dynamic play, and UI remain out of scope and incomplete.

## Risks, Rollback, and Residuals

- The legacy depth-pressure shadow is diagnostics-only and excluded; reopen if a production decision reads it.
- Queue/trace/evidence copies above 4096 fail closed; the capture cap does not modify live queue capacity.
- Rollback removes only this DTO, permits, capture seam, and documentation. It does not modify runtime state or storage capability.
- Full Career continuation, all-owner frame, E3C durability/restore/publish, and E4 multi-day gameplay remain incomplete.

## Implementer Boundary

Only implement the files listed above. Career remains `LEGACY`／`BELIEF_OFF`; no default normalization, gameplay writer, Career query, persistence, or UI changes.
