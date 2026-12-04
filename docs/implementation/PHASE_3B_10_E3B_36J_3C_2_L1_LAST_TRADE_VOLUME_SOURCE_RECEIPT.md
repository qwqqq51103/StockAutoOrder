# E3B.36J.3C.2 — L1 Last-Trade-Volume Source Receipt

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-24). Authorized by the adopted E3B exact-continuation ADR addendum “E3B.36J.3C.2 L1 last-trade-volume getter source receipt”.

## Goal

For every confirmed trusted Career L1 fact input, preserve and reconcile the exact single `getLastTradeVolume()` return value used to produce `VolumeFacts.lastTradeVolume`.

## In Scope

- Capture the getter's signed raw `int` exactly once at its existing frame-construction evaluation point; retain the existing `Math.max(0, raw)` mapping and virtual dispatch.
- Pair the raw value with the same provider frame through same-tick cache, reset, detached owner state, and 36I pass publication.
- Add a fixed-source 36I receipt bound to the fact EventKey/Career/generation/tick/pass and a private 36K all-prefix/latest-cache reconciliation.
- Preserve pre-slice and 3C.1 public Java constructor/method signatures with compatibility overloads; callers without raw source create `UNKNOWN` receipts.
- Update E1–E4 progress, owner inventory, and architecture gap.

## Out of Scope

- Linking the scalar to a transaction, transaction ID/sequence, or OrderBook fill.
- `recentPrices`, `recentVolumes`, trade flow, candles, `StockSnapshot.volume`, other consumers, or other L1 fact fields.
- Changes to player-facing `PublicMarketFactFrame`, formal trading APIs, gameplay, matching, Legacy/Sandbox behavior, storage wire/schema, restore, publish, or UI.
- Tests, dynamic lock/failure injection, capacity proof, or broad validation.

## Architecture Decision Reference

- E3B exact-continuation ADR addendum “E3B.36J.3C.2 L1 last-trade-volume getter source receipt”, `ADOPTED_WITH_GATES`.
- Existing 36I pass reservation/failure authority and E3B.36J.3C.1 quote-source receipt.

## Dependencies

- Trusted Career root tick and active 36I permit through fact/pass confirmation.
- Existing `PublicMarketFactProvider` capture/cache, 36I history, and same-cut private 36K candidate.
- Existing first-acquisition lock order: root lifecycle → model lifecycle → synchronized journal → synchronized fact provider. Getter adds no lock; the model lifecycle is already held.

## Affected Modules / Files / Contracts

- `application/intelligence/PublicMarketFactProvider.java`: raw getter result paired with capture/cache.
- `application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`: detached cache scalar and revision.
- `application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`: getter result handoff to fact receipt.
- `persistence/session/GameSessionRuntime.java`: compatibility permit overloads and private 36K classification.
- `persistence/session/CareerPublicIntelligenceTickInputHistoryOwner.java` and `CareerPublicIntelligenceTickInputHistorySnapshot.java`: receipt, revision 9, and compatibility constructors.
- This Phase, E1–E4 progress, owner inventory, and `docs/architecture/gaps.md`.

## Acceptance Criteria

1. The provider reads `getLastTradeVolume()` exactly once at the old Java argument-evaluation point: after the tick/name/price facts are evaluated and before book/flow/candle/event arguments; preserve virtual dispatch and surrounding exception order.
2. The signed raw value is stored with the same frame and returned on same-tick cache hits; reset/failure cannot pair it with another frame.
3. The 36I revision is 9. Exact receipts are bound to the same fact EventKey/CareerId/generation/producer sequence/source tick/pass and fixed `MODEL_GET_LAST_TRADE_VOLUME/PRIMARY` source. Legacy/pre-3C.2 constructors and permit calls without raw input remain callable and create `UNKNOWN` receipts.
4. 36K marks this field exact only when every receipt is exact, identity-aligned, and `frame.volume().lastTradeVolume() == Math.max(0, rawValue)`; the latest receipt must also match the latest frame and cached raw value. Empty history and any missing/old/mismatched receipt remain `UNKNOWN`; raw zero is valid.
5. The receipt describes the getter return only. It does not establish a transaction identity, transaction-history join, recent trade window, `recentVolumes`, or candles.
6. Recording remains within the existing 36I pass permit/failure authority; uncertain post-mutation outcome stays fail-closed. Player-facing facts, formal APIs, gameplay, Legacy/Sandbox behavior, storage, and UI remain unchanged.

## Test Strategy / Expected Evidence

- One production `mvn -q -DskipTests compile` in `StockMainAction/`.
- Independent narrow source review of exact getter call position/count, same-frame cache pairing, 36I identity/compatibility overloads, 36K all-prefix/latest-cache checks, and failure authority.
- Do not add/run tests, launch the app, inspect UI, or run broad validation.

## Risks / Residuals

- One signed scalar and receipt are added per trusted tick; 30-day capacity/save-budget fit remains unverified.
- Runtime lock interleavings and failure injection remain unverified.
- This slice proves only one getter-to-frame mapping, not the source transaction, transaction history, other L1 fields, all-owner continuation, or Career storage eligibility.
- Target sources are untracked in the current worktree, limiting complete phase-only diff attribution.

## Rollback

Stop creating the receipt for new trusted roots and keep classification `UNKNOWN`; preserve existing 36I history and do not clear in-doubt state. Career storage remains unsupported.

## Open Questions / Stop Conditions

No product decision is pending. Stop if preserving the getter's exact evaluation position/one-call virtual dispatch is not possible, if frame/raw cache pairing can drift, or if the active 36I authority does not span receipt recording through confirmation. Keep uncertain results `UNKNOWN`; never infer from equal tick or volume.

## Implementer Boundary

Modify only the listed private capture/cache, internal Career continuation receipt/revisions, 36K classification/copy state, compatibility overloads, and listed documentation. Do not widen to trade-history linkage or any player-facing API.

## Outcome

- **AC1 — PASS:** `getLastTradeVolume()` is called once at the existing frame-construction point, with virtual dispatch and `Math.max(0, raw)` preserved.
- **AC2 — PASS:** the raw scalar is cached with its frame, returned on same-tick hits, and reset with the provider cache.
- **AC3 — PASS:** 36I revision 9 receipts bind the fact identity and pass; legacy constructors and permit/owner overloads remain available and produce `UNKNOWN` when raw input is absent.
- **AC4 — PASS:** 36K reconciles the full receipt prefix and latest provider cache; missing, empty, or mismatched input stays `UNKNOWN`, while zero is valid.
- **AC5 — PASS:** the receipt only describes the getter-to-frame mapping and makes no transaction/history claim.
- **AC6 — PASS:** recording remains under the existing 36I permit and failure authority.
- **Evidence:** `mvn -q -DskipTests compile` exited 0. Independent narrow review found no P0–P3. No tests were added or run, as specified.
- **Residual risk:** 30-day capacity/save-budget fit, runtime lock interleavings and failure injection remain unverified. Target source files are untracked in the current worktree, so complete phase-only Git diff attribution is unavailable. Career storage remains `UNSUPPORTED`.
