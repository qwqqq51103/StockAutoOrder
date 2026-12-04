# ADR: Career E0-8 Named-Actor Inference Boundary

## Status

`ADOPTED` (2026-11-17). The user adopted the Balanced tuning bundle and latest-confirmed-frame delivery boundary. Runtime implementation is tracked in E4.6; this decision does not enable Career persistence, News, or UI.

## Context

Career E0-8 calls for a player to form a rebuttable hypothesis that Lin may be accumulating from repeated public traces, while Kevin may independently misread similar evidence as breakout chasing. Neither inference may use the real actor identity as market evidence. E4 already has Career-safe market queries and public research, but it does not provide either inference.

## Current-State Evidence

- `ParticipantActivitySignal` and `ParticipantActivityView` are detached player-safe projections whose attribution level is fixed to `UNKNOWN`.
- `PublicMarketFactFrame` contains anonymous price, aggregate depth, and trade-flow facts; it is not an actor-attributed order tape.
- `GameSessionRuntime` produces and confirms public intelligence after the model tick. Kevin cannot safely query the root journal from inside his model decision callback.
- A neutral actor roster label does not prove that the named actor participated in a current market activity.
- Career has no named-actor inference query, Kevin-specific evidence delivery contract, or complete stable identity for every underlying order/trade observation. E3B.29 stable references cover confirmed archived transitions only.
- Career Kevin currently uses the default Legacy path; Goal-aware execution cannot be assumed active or globally enabled for this feature.

## Constraints

- Limit the feature to trusted `NEW_CAREER` and the adopted E0-8 player/Kevin roles.
- Do not read actual actor participation, hidden order ownership, G-06 player attribution, another participant's private state, or raw `PublicMarketActivityEvent` records.
- Do not expose evidence as a confirmed identity, calibrated probability, or exhaustive order/trade history.
- Preserve Career source coverage, availability, truncation, stale, and failure status. Missing evidence must not become a negative conclusion.
- Do not change Career News, persistence, OrderBook matching, Legacy, Sandbox, or UI behavior under this decision.

## Decision

1. Use only detached Career-safe anonymous L1/L2 public facts and confirmed public transition references. Keep `ParticipantActivitySignal.attributionLevel == UNKNOWN`. The static roster may provide a neutral hypothesis label, not evidence.
2. Carry evidence in an immutable internal envelope bound to Career generation, model, symbol, source tick, availability/coverage, and stable public references where proven. Include source truncation and incompleteness explicitly. Do not add actor/order aliases or a general raw-event route.
3. Let the player view a generation-bound detached, rebuttable candidate projection. Keep it separate from player-authored `PlayerResearchNotebook` state; never overwrite the player's hypothesis or turn a candidate into a correctness verdict.
4. Keep Kevin's observation, belief, cursor, memory, and execution state actor-local and independent of player research. Both may consume the same confirmed public source but do not share their inference results or mutable owners.
5. At each eligible tick, root captures only the latest completed and confirmed public frame before model admission, releases the journal monitor, then sends a short-lived typed authority/envelope one way to the model. Kevin may consume that prior confirmed frame during his next decision. Do not promise same-tick delivery. A source not yet confirmed is unavailable.
6. On incomplete, stale, truncated, or mismatched input, do not update inference and do not trigger an action from that input. Preserve the existing Career history failure/freeze contract after a failure that occurs inside tick/publication. Do not imply market mutations were rolled back.
7. Use the user-adopted Balanced values in [the E0-8 product decision](../design/CAREER_E0_8_NAMED_ACTOR_INFERENCE_PROPOSAL_NOT_ADOPTED.md): 120 tick rolling window; Lin score 6, three distinct ticks and two activity types; medium/strong bands 9/13; 60 tick no-support delay then one point per 30 ticks; Kevin score 5, a 24 tick rising-price confirmation window and two distinct ticks. Keep the reaction behind a Kevin-only per-decision capability. Do not turn on Goal-aware execution for every Career actor or set the global migration flag. E4.6 routes an eligible Kevin decision cycle through the existing Goal/Risk/OrderIntent/OrderBook path.
8. Any new decision-relevant Kevin state remains outside Career persistence until included in exact all-owner continuation. `CareerStorageCapability` stays `UNSUPPORTED`.

## Alternatives

- Use Trader/actor-registry truth to group or score activity: rejected because it reveals the answer and eliminates the intended inference.
- Let Kevin query the root journal during actor/model callbacks: rejected because publication follows model tick and this creates reverse-lock/timing hazards.
- Feed raw per-order activity because it has no owner field: rejected; the granularity and public query are not currently authorized.
- Treat absent data as no activity: rejected because incomplete coverage would create false negatives.
- Share the player's inference with Kevin: rejected because it removes actor-local misjudgment and leaks private research.

## Trade-offs

Anonymous evidence preserves the possibility of incorrect attribution and the Career information boundary, but cannot prove that multiple traces came from one participant. Kevin may see a prior completed frame rather than the just-finished tick. Some snapshots lack stable references, so duplicate/overlap handling must not count an unidentifiable frame as independent evidence. This can delay or suppress inference when coverage is incomplete.

## Migration

1. User adoption of the Balanced values and previous-confirmed-frame delivery is complete.
2. E4.6 uses only current, anonymous L1/L2 projections and keys one ongoing L2 observation by `(generation, activity type, firstObservedTick)`. A refreshed snapshot may update that one score point but cannot count it again as a distinct tick.
3. E4.6 adds the typed immutable envelope and one-way root-to-model delivery before the next eligible tick.
4. E4.6 adds the detached player candidate query and independent Kevin actor-local inference state.
5. E4.6 wires only eligible Kevin decision cycles through the existing Goal/Risk/OrderIntent path. News and persistence remain gated.

## Compatibility

General, Legacy, Sandbox, restored-origin, Career News, G-06, existing player-authored research, and order-matching behavior remain unchanged. Career uses its existing detached query boundary. No raw public event/query API is added.

## Rollback

Disable the new Career inference capability and remove its query/envelope/actor-local owners. Do not rewrite player research or public history. If the feature has already affected Kevin's decisions, do not silently clear or downgrade its state in the same Career; keep the session marked non-resumable under the existing unsupported persistence policy.

## Reopen Triggers

Reopen for additional public fields, raw per-order events, same-tick delivery, new cross-side snapshot consistency, actor identity/attribution, a general actor alias, Kevin's global mode, Career News, exact persistence/restore, or changes to source coverage, lock order, grouping, or retention.
