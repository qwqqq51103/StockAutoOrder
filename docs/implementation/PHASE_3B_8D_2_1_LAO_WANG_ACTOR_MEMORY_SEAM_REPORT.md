# Phase 3B.8D.2.1 — Lao Wang Actor Memory Seam Report

## Result

**Done; targeted engineering evidence PASS; independent Reviewer Gate PASS with no findings.** This phase adds an in-memory, versioned actor continuation seam and a loaded-V1 origin guard. It does not add schema 2, disk persistence, V2 save/load, publish logic, or UI work. The V2 sticky no-save gate remains closed.

## Implemented

- `StockMarketModel` now captures/restores one Lao Wang continuation bundle under `simulationLifecycleLock`, with a quiescent-boundary and tick match check. The actor seam also rejects calls made without the shared lifecycle lock.
- The immutable actor DTO stores the model latch and actor latch independently, actor mode, active/requested belief mode, tick, exact D1 belief engine state, own-execution queues in order, compatibility Goal state, Goal-aware state/cache, raw shared lifecycle clocks/cooldowns/cache, risk state, support state, and handoff flag.
- Detached restore validates owner, tick, latch/mode pairing, queue and history bounds, Goal sequence/progress against the detached account, clock bounds, and the inactive/empty GOAL_SHADOW condition before installing child state.
- V1 restore now records a transient loaded-origin flag after actor reconstruction. Both `StockMarketModel.setLaoWangBeliefRuntimeMode` and direct `LaoWangRuntime.requestBeliefMode` reject V2 at tick zero for that session. The flag is not added to schema 1 or its fingerprint.
- Detached actor restore now rejects a model that has not entered the detached-session state. The snapshot restore pipeline marks its reconstructed model detached before restoring actor continuation state.
- The V2→OFF handoff test restores the exact off-state bundle into a separate detached model and compares the recaptured bundle. Wrong-tick atomicity is checked after the detached guard has passed.
- `BeliefView` now has value-based equality and hashing so immutable actor continuation DTOs can be compared after detached restore.

## Acceptance Criteria

| AC | Result | Evidence |
|---|---|---|
| 1. Full V2/V2→OFF actor state and independent latches | PASS | `LaoWangActorContinuationTest` covers model-setter latches, direct-actor actor-only latch, active V2 restore, and V2→OFF compatibility handoff. |
| 2. Immutable bounded DTOs and preserved ordering | PASS | DTOs copy nested lists/maps; queue ordering assertions cover current and next queues; unmodifiable queue assertion passes. |
| 3. Common lifecycle cut | PASS | Model capture/restore holds `simulationLifecycleLock`; actor methods require that lock; capture rejects a non-quiescent boundary. Restore requires a detached session. |
| 4. Detached validation before install | PASS | Attached restore is rejected without mutation; detached V2→OFF restore recaptures exactly; wrong-tick restore is rejected after the detached guard and leaves the target unchanged. Goal progress is checked against detached settled holdings. |
| 5. Loaded-V1 origin guard at tick zero | PASS | `GameSessionSnapshotV1OriginTest` verifies both entry points reject V2, requested mode remains OFF, and the V1 semantic fingerprint remains unchanged. |
| 6. V2 save gate and wire compatibility | PASS | Actor tests confirm `isSnapshotCaptureSupported()` remains false after V2 capture/restore; no schema, codec, or V1 payload code changed. |

## Verification

Command, from `StockMainAction/`:

```text
mvn -q -Dmaven.compiler.useIncrementalCompilation=false -Dtest=LaoWangActorContinuationTest,LaoWangLifecycleContinuationTest,GameSessionSnapshotV1OriginTest,LaoWangBeliefRuntimeTest,ActorBeliefEngineContinuationTest,LaoWangGoalDecisionCoordinatorContinuationTest test
```

Result: **16 tests, 0 failures, 0 errors, 0 skipped**. This is a forced recompile plus six targeted test classes. After strengthening the wrong-tick fixture to pass the detached guard first, `LaoWangActorContinuationTest` was rerun: **3 tests, 0 failures/errors/skips**. The full Maven suite was not run.

## Reviewer Gate

The independent review and focused re-review passed with **no P0, P1, P2, or P3 findings**. The review specifically checked detached-only restore, V2→OFF detached round trip, wrong-tick no-partial-mutation evidence, loaded-V1 guards, lock boundary, inactive shadow validation, and the unchanged save gate.

## Scope and Remaining Work

- Persistence V1 read/write and semantic fingerprint remain unchanged. V1 loaded-origin is transient session metadata.
- V2 disk save/load, schema 2 codec/fingerprint, duplicated-projection checks, generation-checked publish, and final V2 save-gate release remain Pending for D.2.2/D.2.3.
- Existing persistence-facing raw child accessors remain for legacy V1 projection/restore. The new exact continuation route is actor-owned and lifecycle-bound; D.2.2 must migrate exact persistence to this route rather than assemble exact state from child getters.
- Full Maven suite, long-run continuation, V2 disk round trip, Swing/UI, and native UI acceptance were not run.
- Rollback: remove the D.2.1 actor bundle, restore-origin marker, exact child continuation additions, and targeted tests; retain the D.1 exact Belief/Goal APIs and the existing V2 sticky no-save gate.
