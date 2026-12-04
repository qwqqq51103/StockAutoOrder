# E3B.36K.13 — Career L1 EventFacts / Disabled-Policy Consistency

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-24), authorized by [E3B exact-continuation ADR §36K.13](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k13-career-l1-eventfacts--disabled-policy-consistency). Career storage remains `UNSUPPORTED`.

## Goal

Classify whether confirmed Career L1 `PublicEventFacts` are consistent with the same-cut fixed Event/News disabled policy, using only the private 36K detached candidate.

## In Scope

- Prove the trusted factory → exact base `StockMarketModel` → unchanged root/model/journal binding → journal private final provider → `captureForCareer` → sole 36I fact-recording route.
- Reconcile one same-cut R2 revision-1 policy owner and its existing identity/state fields against the trusted capture stamp.
- Reconcile the full confirmed 36I EventFacts prefix against `PublicEventFacts.unavailable()` field-for-field; when the existing provider cache is present and linked to the final fact, reconcile it too.
- Add only private 36K `L1EventPolicyConsistency` classification/copy/accessor state and direct progress documentation.

## Out of Scope

- Event/News producer receipts or history, proving no News was missed, or enabling Career Event/News gameplay.
- Public frame/API or R2/36I schema/revision/constructor changes, provider/model writers, new locks/callbacks/I/O, player queries, EventFacts rereads, or gameplay reruns.
- Claims about recent prices/trades/candles, actor consumers, complete all-owner continuation, save/restore/publish, storage eligibility, capacity proof, tests, or UI.

## Architecture Decision Reference

- [E3B exact-continuation ADR §36K.13](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k13-career-l1-eventfacts--disabled-policy-consistency), `ADOPTED_WITH_GATES`.
- Existing 36I confirmed-prefix/failure authority, 36K.2 R2 owner capture, and 36K.3 trusted factory pre-tick baseline.

## Dependencies

- Same active, un-restored, unrebound trusted Career root and existing root/model lifecycle admission.
- Exact trusted base-model factory path and stable model/journal/root binding from tick zero.
- 36K.3 `TRUSTED_FACTORY_PRE_TICK_BASELINE`; 36I trusted-factory complete confirmed fact prefix; same-cut R2 revision 1 `CAREER_EVENT_ISOLATION/1`, Event/News `DISABLED`.

## Affected Modules / Files / Contracts

- `persistence/session/GameSessionRuntime.java`: private 36K candidate source closure, policy/fact reconciliation, result copy/accessor.
- `application/intelligence/PublicMarketFactProvider.java`, `SimulationOwnedPublicIntelligenceJournal.java`, `model/StockMarketModel.java`, and R2 owner snapshot: read-only source crosswalk only; do not change their behavior or contracts.
- This Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. The 36K result is `L1_EVENT_DISABLED_POLICY_CONSISTENT` only when the trusted factory, exact `model.getClass() == StockMarketModel.class`, active Career root/model/journal/generation/CareerId bindings, tick-zero origin, private final journal provider, and sole fact-recording route remain closed and match the current slot. If any route is replaceable, overridden, rebound, or cannot be proven, remain `UNKNOWN` or stop and reopen the ADR.
2. Require exactly one same-cut R2 owner with producer identity and revision 1, policy key/revision `CAREER_EVENT_ISOLATION/1`, Event/News both `DISABLED`, and Career/generation/day/phase/logical-tick fields matching where those fields exist. Do not claim R2 contains symbol, epoch, or tradingTicks fields.
3. Require the 36K.3 trusted-factory pre-tick baseline and the complete confirmed 36I prefix with trusted-factory identity, correct fact producer/instance, zero baseline, count/high-water, no pending/in-doubt state, and contiguous EventKey/pass/source-consumer-tick alignment for the same Career/generation. Empty prefix or missing evidence is `UNKNOWN`.
4. Every immutable input must satisfy `frame.events().equals(PublicEventFacts.unavailable())`, covering availability, ID/title/description/history, active, event tick, and phase. Any mismatch is `UNKNOWN`. If the provider cached frame exists and the existing cache contract links it to the final fact, require full frame/event equality; cache absence alone does not upgrade or invalidate the classification.
5. The result means only that this process's confirmed Career EventFacts prefix matches its fixed disabled route. Preserve raw facts and R2 owner; replay/copy constructors preserve the classification without upgrading `UNKNOWN`. No event history, no-missed-news, other L1 source, actor-consumer, or all-owner completeness claim is added.
6. The candidate performs read-only reconciliation over detached scalars/immutable frames, adds no lock, callback, model getter, I/O, or live-pass mutation, and leaves existing admission failures authoritative. Any unknown input stays `UNKNOWN` without altering the live session.

## Test Strategy / Expected Evidence

- One production `mvn -q -DskipTests compile` and one independent narrow source review. Do not add/run tests or start the app/UI.
- Evidence: factory/model source closure; same root/model/journal and R2 cut; exact EventFacts equality across the confirmed 36I prefix; optional latest-cache linkage; UNKNOWN/fail-closed handling; copy preservation; no public contract or lock changes.

## Risks / Residuals

- This proves only in-process consistency for confirmed Career EventFacts and the fixed disabled route; it does not prove event/news history or absence of undelivered News.
- Dynamic override/rebind injection, runtime lock interleavings, failure injection, long-prefix scan cost, 30-day capacity/save-budget, and E3 storage/restore remain unverified.
- Career storage remains `UNSUPPORTED`; target continuation sources are untracked in this worktree, limiting full phase-only Git diff attribution.

## Rollback

Remove the private consistency classification/reconciliation and its copy state. Retain all existing 36I/R2 snapshots and admission gates. Do not mutate active roots or clear any latch; classification remains `UNKNOWN`; Career storage stays unsupported.

## Open Questions / Stop Conditions

No product value is pending. Stop if the trusted model type/factory, journal/provider binding, 36I writer/prefix, R2 policy owner, or Career event route is replaceable or changes; if an exact source/capture binding cannot be shown; or if the implementation would require a new receipt, public contract, lock, or producer. Reopen the ADR before widening scope.

## Implementer Boundary

Modify only the private 36K candidate classification/source checks/copy state and the listed documentation. Do not change provider, model, R2/36I producer contracts, EventFacts values, Legacy/Sandbox behavior, storage, UI, or gameplay.

## Outcome

- **AC1 — PASS:** trusted origin, exact base model, active slot/root binding, model/journal/CareerId/generation binding, and the journal's fixed provider route are source-closed. Existing Career guard checks remain at the capture entry; the helper adds no duplicate model getters.
- **AC2 — PASS:** the same-cut R2 revision-1 owner and its existing Career/generation/day/phase/logical-tick fields match the fixed disabled policy.
- **AC3 — PASS:** the 36K.3 baseline and 36I confirmed prefix identity, stream metadata, sequence/pass/tick alignment are checked; empty or incomplete evidence stays `UNKNOWN`.
- **AC4 — PASS:** every confirmed fact compares the full `PublicEventFacts` record to `unavailable()`.
- **AC5 — PASS:** a present linked provider cache must match the latest fact; absence does not upgrade the result.
- **AC6 — PASS:** the private classification is read-only, copied without upgrading `UNKNOWN`, and preserves existing admission/failure gates.
- **Evidence:** production `mvn -q -DskipTests compile` passed before and after the review fix. Independent review found one P2 for duplicate model getters; the getters were removed and re-review closed the finding. No unresolved P0/P1/P2; no P3 was reported. No tests were added or run.
- **Residual risk:** dynamic override/rebind injection, lock interleavings, failure injection, long-prefix scan cost, 30-day capacity/save-budget, and E3 storage/restore remain unverified. This classification proves only in-process consistency for confirmed EventFacts, not Event/News history or missed delivery. Career storage remains `UNSUPPORTED`.
