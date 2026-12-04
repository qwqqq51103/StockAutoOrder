# Phase 3B.10 E3A.7 — Root-owned NPC configuration follow-up

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

Close remaining public `StockMarketModel` NPC configuration and decision-state write routes after a live Career root claims the model, while preserving detached setup, restore, and non-Career behavior.

## In Scope

- Route `setNoiseTradingConfig`, `setNoiseAdaptiveConfig`, `setNoiseSignalQuality`, and `setRetailStrategyConfig` through the existing root-owned Career actor-configuration admission helper.
- Route `configureEliteBots`, `setBlackSharkRuntimeMode`, `setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode)`, and `setYongshengRuntimeMode` through the same helper.
- Preserve wrapper delegation, existing Career Elite-AI prohibitions, null-configuration no-ops, and enum validation behavior.
- Update the existing configuration ADR, Career owner inventory, Gap 2.95, and this Phase.

## Out of Scope

- Adding any Career live NPC-configuration command or changing accepted strategy values.
- Enabling Career noise adaptive quality. Its only production producer is the legacy `MainView` timer; a Career producer needs a separate logical-tick and continuation decision.
- Changing the four Lao Wang/Kevin setters already covered by the parent Phase, restore wire, persistence, Career startup, E3B/E3C, E4, or UI.

## Architecture Decision Reference

- [Root-owned Career NPC configuration ADR](../architecture/adr-career-root-owned-npc-configuration.md), including the 2026-11-14 addendum.
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md).
- [Career capture and mutation gate Phase](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md).

## Dependencies

- The model's constructor-fixed Career information route remains authoritative.
- `sessionRootOwned` is read while holding `simulationLifecycleLock`.
- Pre-root Career configuration retains the existing checkpoint shared lease; restore remains on a detached non-Career model.
- No product value or new gameplay command is introduced.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `docs/architecture/adr-career-root-owned-npc-configuration.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- This Phase document.

The public methods keep their signatures. After a live Career root claim, valid direct writes reject before changing model-owned actor configuration or related decision state. The existing method behavior is retained for Legacy, Sandbox, and detached restore.

## Acceptance Criteria

1. Each of the eight in-scope bottom-level mutators uses `withCareerActorConfigurationAdmission()` before writing a setting, actor runtime, RNG topology, or provider state.
2. Root ownership is checked under `simulationLifecycleLock`; pre-root Career calls continue through the shared checkpoint admission.
3. Boolean wrappers and the `BeliefRuntimeMode` overload still delegate and introduce no bypass.
4. `configureEliteBots` retains the existing Career rejection for API-enabled or positive-count requests; valid root-owned direct calls reject before its rebuild path.
5. Legacy, Sandbox, and detached restore callsites retain the existing route by source inspection.
6. No Career noise-quality producer, settings command, UI, or persistence path is added. Its initial zero-sample state remains disabled.
7. Production compile, narrow callsite/source scan, scoped whitespace check, and independent review pass. Dynamic rejection and runtime compatibility remain explicitly unverified; this child does not close E3A AC5.

## Test Strategy

Follow the user's instruction to avoid excessive validation. Do not add or run tests in this slice. Run the production compile, inspect only the affected setter/wrapper/restore callsites, and review the scoped diff. Record dynamic root-owned rejection, state non-mutation, pre-root lease behavior, and Legacy/Sandbox/RESTORING parity as residual risks.

## Expected Evidence

- Source evidence for all eight guarded methods and their wrapper delegates.
- Production callers show the legacy View path remains unchanged and restore continues to target detached models.
- Compile/source/diff evidence and an independent review.
- Explicitly recorded absence of a Career noise adaptive producer and the remaining E3A/E3B/E3C/E4 gates.

## Risks

- Unknown external code that configures a live Career by retaining its model reference will now receive `IllegalStateException`.
- Pre-root direct Career writes remain possible by design and are not claimed to be root-authorized.
- Without a model-owned Career noise-quality producer, enabling adaptive noise quality remains unsupported; do not infer that the MainView timer is part of Career.

## Rollback

Revert only the eight helper call-site changes and this addendum/Phase tracking. Preserve the original checkpoint admission and the existing Lao Wang/Kevin root-owned guards. If authority is unclear, keep the direct Career configuration path closed.

## Open Questions

No new gameplay decision is pending. A future Career noise-quality producer or live settings command requires a separate Phase with logical-tick authority and continuation ownership.

## Implementer Boundary

Only change the eight listed mutators and linked architecture/implementation records. Do not change configuration values, actor algorithms, Controller/View behavior, restore formats, save/load, startup, or UI.

## Implementation and Acceptance Evidence

- AC 1–4: **PASS (source)** — all eight bottom-level mutators enter `withCareerActorConfigurationAdmission()` before valid mutation. The fixed Career route checks `sessionRootOwned` under `simulationLifecycleLock`, then keeps the pre-root shared checkpoint lease. Boolean wrappers and the shared-belief overload still delegate; null config remains a no-op; the Career Elite-AI prohibition remains in place.
- AC 5: **PASS (source)** — Legacy View/Controller setters are unchanged. Black Shark and Yongsheng restore setters remain called by the detached restore service. No new Career configuration caller or command was added.
- AC 6: **PASS** — no Career noise-quality producer, UI, or persistence route was added. Career's initial zero-sample quality remains disabled.
- AC 7: **PASS** — `mvn -q -DskipTests compile` passed; scoped source/caller scan and `git diff --check` found no source or whitespace issue; independent Reviewer passed with no unresolved P0/P1.

At completion of the original implementation slice, no tests were added or run; root-owned rejection/state invariance and pre-root admission were therefore still unverified. The reviewer relied on the reported compile and did not rerun it. The separate behavior acceptance below now covers those two items; Legacy/Sandbox/detached-restore dynamic behavior remains unverified.

### Separate behavior acceptance (2026-11-14)

- The dedicated [acceptance Phase](PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP_ACCEPTANCE.md) passed **2/2**. All eight direct mutators and their boolean/shared-enum wrappers rejected after Career root claim with unchanged config references, Elite topology/provider, RNG state, and Black Shark Belief active/requested state. A pre-root Black Shark mode setter remained admitted.
- Independent Reviewer PASS for the acceptance Phase, with no actionable finding or unresolved P0/P1.
- This follow-up does not change the original implementation slice's scope or its recorded no-test decision. Legacy/Sandbox/detached-restore dynamic compatibility remains unverified, and E3A AC5 remains open.

## Residual Risks

- Direct configuration before root claim remains possible by design; it is not proof of caller authority.
- A caller retaining a Career model may now receive `IllegalStateException` from these eight mutators after root claim. Workspace-external callers are unknown.
- Career noise adaptive quality remains disabled until a model-owned logical-tick producer and continuation contract are defined.
- This child closes only the listed root-owned writes. E3A AC5 and Gate A/B, E3B exact continuation, E3C strict durability/restore, E4 multi-day loop, and native UI remain incomplete.
