# ADR: Root-owned Career NPC configuration boundary

## Status

Accepted and implemented in two bounded slices (2026-11-13 and 2026-11-14). A focused acceptance test now confirms the eight added setters reject after root claim without changing the observed configuration/RNG state, and confirms one pre-root setter remains admitted. Legacy/Sandbox/detached-restore runtime parity remains unverified.

## Context and current-state evidence

- `StockMarketModel.setLaoWangRuntimeMode`, `setLaoWangBeliefRuntimeMode`, `setKevinCadenceProfile`, and `setKevinGoalStrategyMode` previously used `withCareerMutationAdmission()`.
- That shared helper takes the model lifecycle lock and validates the checkpoint mutation lease for a `NEW_CAREER` origin. It does not prove caller identity, generation, or root ownership.
- `claimSessionRootOwnership()` records `sessionRootOwned` under `simulationLifecycleLock`. A caller retaining the model reference can therefore call the four setters after the live root has claimed the model.
- Their boolean wrappers delegate to these setters. Production caller scan found restore-service calls for Lao Wang runtime mode and Kevin strategy mode, and no ordinary Career UI/service configuration route.
- Career defaults are initialized by model construction; the accepted E0 root commands do not include live NPC configuration.

## Constraints

- The Career information route must use constructor-fixed `isCareerInformationRestricted()`, not mutable `sessionOrigin`, for this authority check.
- The `sessionRootOwned` decision must be made under `simulationLifecycleLock`.
- Existing checkpoint admission remains in force for permitted pre-root Career mutations.
- General, Legacy, Sandbox, and detached `RESTORING` behavior must remain unchanged.
- Do not add a public Career configuration command or a player-facing setting in this decision.

## Decision

1. While the fixed Career model route is not root-owned, preserve the existing four setter paths, including the shared checkpoint mutation admission for a `NEW_CAREER` model.
2. Once `sessionRootOwned` is true, reject direct calls to the four public setters before any configuration field or runtime is changed. Make the decision under the model lifecycle lock and throw `IllegalStateException` with a fixed message.
3. Keep the four boolean wrappers delegating to their corresponding guarded setter; they must not create an alternate mutation path.
4. Keep the existing E3A shared mutation lease for allowed pre-root Career mutation. Do not add a root-permit override or a new live configuration command.
5. Preserve existing routes for models outside the fixed Career information boundary, including detached restore candidates.

## Alternatives and trade-offs

- **Keep the setters available after root claim:** rejected because any holder of a model reference can change Career NPC strategy/configuration outside a root-owned command.
- **Add a root-owned live configuration command now:** deferred because no Career player setting is approved and this would add a command contract and gameplay control surface.
- **Reject setters for every Career model, including detached setup:** rejected because construction/restore setup paths need their existing behavior and no live root owns those models yet.

The root-owned Career model becomes immutable through these direct configuration setters. Unknown external Career callers may now receive `IllegalStateException`. Configuration remains possible before root claim; this is an explicit residual boundary, not a guarantee that arbitrary pre-root callers are root-authorized.

## Migration and compatibility

- Preserve method signatures and boolean wrapper mappings.
- Preserve the current shared checkpoint admission for pre-root `NEW_CAREER` callers.
- Preserve Legacy, Sandbox, and detached restore semantics.
- Future live Career configuration requires a separate root-private command bound to the active generation and an approved gameplay permission. It must not reopen these direct setters.

## Rollback

Revert the root-owned admission wrapper and its four setter call-site changes. Keep the existing `withCareerMutationAdmission()` behavior and do not alter the E0 lifecycle commands or Career persistence gate.

## Reopen triggers

- A Career design approves changing any of these NPC settings during a live session.
- Career restore begins using a root-owned model before its restore configuration is applied.
- A setter or wrapper is added, removed, or moved to another mutation owner.

## Follow-on Phase

`PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION` implements this bounded API boundary. It does not complete E3A AC5 or enable Career save/load.

## Addendum — close remaining model-owned NPC configuration paths (2026-11-14)

### Context and current-state evidence

The first implementation covered Lao Wang and Kevin's four setters. A follow-up source audit found additional public `StockMarketModel` mutators that still used only `withCareerMutationAdmission()`. A caller can retain the model returned by `createCareerSession()`, let `GameSessionRuntime` claim it, then call those setters while the checkpoint gate is open. The shared lease serializes checkpoint admission but does not establish root authority.

The affected methods are `setNoiseTradingConfig`, `setNoiseAdaptiveConfig`, `setNoiseSignalQuality`, `setRetailStrategyConfig`, `configureEliteBots`, `setBlackSharkRuntimeMode`, `setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode)`, and `setYongshengRuntimeMode`. Boolean wrappers and the shared `BeliefRuntimeMode` overload delegate to these methods. Production source has no ordinary Career settings consumer. `configureEliteBots` already rejects enabling an API provider or a positive bot count for Career. The only production `setNoiseSignalQuality` producer found is the legacy `MainView` timer; Career currently has no model-owned adaptive-quality producer, and its initial quality has zero samples and is disabled.

### Decision

1. Route the eight bottom-level mutators above through the existing `withCareerActorConfigurationAdmission()` helper. For the constructor-fixed Career route, it checks `sessionRootOwned` under `simulationLifecycleLock` and rejects before any setting, runtime, RNG registry, or provider mutation. Pre-root Career calls retain the existing shared checkpoint admission.
2. Keep boolean wrappers and the `BeliefRuntimeMode` compatibility overload as delegates; do not add alternate write paths or a root-owned settings command.
3. Preserve existing early no-op for null Noise/Retail configuration, the belief-overload's invalid-value rejection, and `configureEliteBots`' existing Career prohibition on enabling the API provider or positive bot counts.
4. Preserve Legacy, Sandbox, and detached `RESTORING` behavior. Existing restore calls for Black Shark/Yongsheng remain on the detached route.
5. Keep Career noise adaptive quality disabled unless a later decision defines a model-owned logical-tick producer and its continuation state. A View timer is not promoted to Career gameplay truth by this change.

This extends the existing root-owned direct-write boundary; it does not claim the remaining pre-root callers are root-authorized, close other E3A AC5 owners, enable Career persistence, or complete the noise-adaptive gameplay feature.

### Rollback and reopen trigger

Rollback only the eight new helper call-site changes and this addendum; retain the original E3A checkpoint admission and the first four root-owned guards. Reopen this decision if Career gameplay needs a live configuration command, trusted restore begins mutating a root-owned model, or a new decision-state producer/setting is added.

### Root-owned configuration acceptance evidence (2026-11-14)

- `StockMarketModelCareerRootOwnedNpcConfigurationAcceptanceTest` passed **2/2**. With the live root claimed, all eight bottom-level setters and their boolean/shared-enum delegates rejected with the fixed root-owned message; config references, noise-quality object, Elite count/list/provider, RNG snapshot, and Black Shark Belief active/requested modes remained unchanged. Independent Reviewer PASS; no actionable finding or unresolved P0/P1.
- Before root claim, `setBlackSharkRuntimeMode(CANDIDATE)` remained admitted and changed the configured mode.
- This evidence covers only the fixed Career root-owned boundary. Legacy/Sandbox/detached `RESTORING` dynamic parity remains source-only; the E3A owner inventory and Career persistence gate remain open. See [acceptance Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP_ACCEPTANCE.md).
