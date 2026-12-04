# Phase 3B.10 E3B.36L-R — Career Detached Restore Seam

## Status

IN_PROGRESS_WITH_GATES. This is the implementation prerequisite for E3B.36L. It may create only a detached AFTER_MARKET in-memory candidate; it does not enable Career save/load, publication, scheduler start, or exact-next-step play.

The [E3B.36L-R.SEAL-DIAGNOSTIC](PHASE_3B_10_E3B_36L_R_DIAGNOSTIC_SEAL.md) child is complete with residual risk: a private diagnostic seal requires the target shared-cut gate, fixed restore scopes, and all per-owner target readbacks. The explicit engineering entry [AC4-AC6 diagnostic round-trip](PHASE_3B_10_E3B_36L_R_AC4_AC6_DIAGNOSTIC_ROUNDTRIP.md) now calls the existing source-bound coordinator, but has not been dynamically invoked and does not bypass parent gates. The latest scheduler-period follow-up (`SPEED-1`) passed production compile and independent re-review. The fixed 37-slot envelope is connected to typed decode validation and the detached restore input consumes those decoded owner values; required cross-owner links may still fail closed. No quarantine, storage, or playability boundary changed.

Latest root-owner slice: the full root public-intelligence journal restores its L1/L2 state, fact-provider cache, bounded records, counters, and transition archive into the detached target. Stable producer sequences and transition payloads remain; generation-bearing transition records bind to the target generation while the capture stamp remains source provenance. Production compile passed; independent review returned `PASS_WITH_RESIDUAL`, with no P0/P1 or concrete source defect. P2 restore-focused tests remain deferred per user direction; scoped Java sources are untracked, so baseline diff attribution is unavailable.

Current 36I restore slice: `CareerRestoreTarget` retains the immutable revision-9 source snapshot unchanged beside a target-generation-only normalized owner projection. Projection rows keep IDs, order, values, baselines, high-waters, pass outcomes, and UNKNOWN/NOT_REACHED sentinels; only ADR-listed generation bindings advance. The projection cannot execute a pass or be exported as original producer history. E3B.36L-R.34S.1 now compares all projection rows and metadata with the immutable source; production compile passed and independent review returned `PASS_WITH_RESIDUAL`, with no P0–P3 source findings. Restore-focused tests remain deferred per user direction. The explicit capture → envelope → detached restore entry exists but remains dynamically uninvoked; parent AC4/AC6 cross-owner gates remain mandatory and may fail closed.

Current 36J.1 restore coverage includes the read-only [36J.1-R projection](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j1-r-detached-public-activity-projection) and the separate [36J.1-M mutable owner restore](#e3b36l-r36j1-m-subslice--detached-mutable-activity-owner-restore). The exact generation-N source snapshot/projection remains unchanged while a target N+1 append owner is attached under quarantine; the bounded journal restore is a separate owner. Production compile and independent narrow reviews passed; tests remain unrun per user direction. This does not release quarantine or close parent AC4/AC6, sealing, or playability.

Current 36J.2 restore coverage includes the read-only [36J.2-R projection](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j2-r-detached-quote-depth-and-query-projection) and paired [36J.2-M mutable owner restore](#e3b36l-r36j2-m-subslice--detached-quote-depth-and-query-owner-restore). The source revision-2 quote/depth and revision-4 nested query snapshots remain generation N; mutable target owners bind to N+1 and attach only after complete readback under quarantine. Baseline-only quote and empty query prefixes remain supported; source link classifications are unchanged. Forced fresh production compile passed; independent Terra Max final re-review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run. This does not release quarantine, complete parent AC4/AC6, seal, or enable playability.

Current restore bridges cover the 69-stream RNG, 37 account/ledger states, active OrderBook and reservations, disabled Event/News policy, Career identity/day and logical clock, stock quote and bounded analytics, 17 actor-local order-age trackers, Main Force decision state, all five Market Maker decision states, the model plus eight Noise Trader decision states, all seven Institutional core/cadence states, the model-level retail strategy configuration, the PLAYER:1 PersonalAI personal and inherited state, all 15 RetailInvestorAI decision-core slots, the complete 15-slot retail BotStrategy state, four named-agent Goal runtimes, Black Shark's disabled Belief runtime, Lao Wang's disabled Belief runtime and separate support owner, and Kevin's execution-mode, cadence/support/tactical cache, and RiskRecovery owners. PlayerResearch revision 3 and its stable Career identity sequence, daily close-summary history, the public-intelligence journal, and player named-actor inference now restore into the detached root aggregate after accounts, OrderBook, and committed player trades. PersonalAI restores after model config and before the fixed retail roster; retail actor core restores before actor-specific callback owners. Black Shark Belief restores after NamedAgentRuntime; Lao Wang Belief then restores followed by Support, before Kevin's execution-mode owner. The Career Belief/News policies remain disabled. Kevin cadence/support then restores its reset caches, RiskRecovery restores after the mode callback, and the paired BotStrategy owner restores after those callbacks. Retail config, PersonalAI, retail core, Black Shark Belief, RiskRecovery, retail BotStrategy, and Lao Wang Belief/Support restore passed production compile and independent narrow review `PASS_WITH_RESIDUAL`, with no P0/P1. Residual P2s are missing restore-focused/integration test evidence for cadence/support, Lao Wang Belief/Support, and the 36L-R candidate; no tests were added or run per user direction. Remaining owner restores, cross-owner reconciliation, candidate sealing, and E3C durability are still open.

Latest slice: detached restore now also reinstates Lao Wang's fixed `BELIEF_OFF` Belief runtime and separate support continuation after Black Shark Belief and before Kevin's execution-mode owner. `mvn -q -DskipTests compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL` with no P0/P1. P2: no focused or integration restore test evidence, per user direction. This remains a detached in-memory candidate only; Career save/load and playable continuation are still unavailable.

## E3B.36L — Typed owner payload decode and detached restore input

**Status:** `IN_PROGRESS_WITH_GATES`; the codec/restore-input child is implemented, while the parent candidate gate remains open.

`CareerTypedOwnerCodecRegistry` now dispatches all 37 fixed slots to their owner codecs. Envelope decode rejects malformed owner payloads unless each typed payload decodes and canonical re-encoding matches its original bytes. The decoder retains each validated DTO once and transfers those same values into the private candidate frame after exact envelope stamp/byte readback; restore helpers and source-bound permits then consume the envelope-derived snapshots. The root public-intelligence owner continues to use its adopted value-only decode and one-use same-cut source bridge before EXACT source handles are restored. Transaction order identity is rebound only after exact encoded-value equality. The 256 MiB gate bounds decoded payload bytes plus manifest overhead; it does not estimate JVM object-graph heap, and peak memory with source/target snapshots coexisting remains unmeasured.

`mvn -q -DskipTests compile` passed. Independent Terra Max review is pending. No tests were added or run per user direction. The raw capture builder and detached target builder still have no production caller, so this does not provide a callable Career save/load or resume flow. Parent cross-owner shared-cut evidence, full candidate closure, persistence, and playable continuation remain open.

Follow-on slice: detached restore now rebuilds the two fixed named Institutional tactical caches from their captured decisions and tick stamps, after Lao Wang Support and before Kevin's execution-mode owner. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL` with no P0/P1. P2 test coverage remains deferred per user direction, including nullable decision/tick sentinels, slot order, and discard on restore failure.

Latest slice: E3B.34-R now restores Kevin's detached misread owner. The source capture identity and source generation remain unchanged; `NOT_YET_INITIALIZED` remains `null`; an initialized target accumulator binds only to `sourceGeneration + 1` and retains points/order, watermarks, raw ticks, availability, and latest Evaluation. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0/P1. P2 restore-focused/integration evidence remains absent per user direction. Public-journal/36I/next-frame shared-cut reconciliation remains a required candidate-sealing gate and is not implemented by this owner bridge.

Follow-on slice: the exact committed player-trade owner is now restored after participant accounts and OrderBook. It preserves source transaction IDs, producer sequence, row order, and raw fill fields; the source capture stamp remains provenance and the target owner keeps its target-root origin. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0/P1. P2 restore-focused/integration evidence remains absent per user direction. Transaction-journal cross-links and the session-root owner aggregate are still open; this model-owner bridge does not seal the candidate.

Aggregate slice: `CareerRestoreTarget` owns a private typed session-root owner carrier bound to CareerId, source/target generation, same-cut stamp, and issuing thread. Its close path clears all detached root-owner references before closing the model. The initial five slots were PlayerResearch, trusted Career lineage, daily close-summary history, public-intelligence journal, and player named-actor inference. The current 36I slice adds the sixth root slot as a preserved source snapshot plus target-only projection. An explicit diagnostic caller now enters the completeness/seal gate; even with all six owner slots populated, unresolved cross-owner links still prevent sealing.

PlayerResearch slice: revision-3 hypotheses and all three evidence lanes now rebuild after accounts, OrderBook, and committed player trades. Local hypothesis/evidence handles and source-generation receipts rebind to the target generation; Career hypothesis IDs, evidence sequences, producer sequences, row order, and allocator high-waters remain stable. The same restore permit binds the restored identity sequence and installs the notebook with trusted Career lineage as one aggregate step. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0/P1. P2: restore-focused/integration test evidence is absent per user direction. The notebook is detached only; public-journal/36I and source-receipt cross-links still block candidate sealing.

Daily close-summary slice: confirmed summary history now rebuilds after Career identity/day restoration. It preserves close-result data, producer sequences/high-waters, and row order while rebinding only stamps to the target generation; the root-issued permit installs it into the same aggregate. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0/P1. P2: restore-focused/integration test evidence is absent per user direction. Close-source identity is checked against the same captured identity/day owner. Public journal and 36I input-history slots and candidate sealing remain open.

Player named-actor inference slice: the same-cut source accumulator now rebuilds into a fresh target-generation runtime after PlayerResearch, close-summary, and public-journal restoration. Ordered points, watermarks, source/support/rising ticks, availability, and latest evaluation remain unchanged; only the runtime accumulator generation advances. The root-issued one-use permit binds the exact snapshot, runtime, Career source stamp, target generation, and thread. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0/P1. P2 test and Git baseline-diff residuals are recorded above. 36I input replay reconciliation and candidate sealing remain open.

Public-journal slice: the source snapshot's L1/L2 state, provider cache, transition history, producer counters, and complete append-only archive now rebuild into a fresh target-generation journal. Historical transition payloads and producer sequences are retained while generation-bearing records rebind to the target; provider source receipts keep their original provenance. The root permit binds the exact same-cut snapshot and journal object, and the detached owner installs only after reconstruction. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0/P1 or concrete source defect. P2 restore-focused tests were not added or run per user direction; scoped Java sources are untracked, so baseline diff attribution is unavailable. The 36I input-history slot and shared-cut reconciliation were the next gates.

## Goal

Provide a private Career restore coordinator and typed, owner-controlled restore bridges so one same-cut 36K capture can be assembled into an isolated mutable Career candidate without changing or aliasing the active root.

## Detached Candidate Aggregate Boundary

`CareerRestoreTarget` is the single private aggregate for the detached model and every restored session-root owner. A new live `GameSessionRuntime` must not be constructed because its normal constructor claims a model, seeds new owners, and can start runtime callbacks. Root-owned journal, research, close-history, and input-history state must be rebuilt as typed detached owner instances in the same aggregate, bound to the same CareerId, target generation, source cut, and issuing thread. Keeping only the detached model plus source snapshots or scattered owner payloads does not satisfy AC4/AC6. Any missing owner keeps the candidate unavailable; aggregate close must discard its detached owners and model together, with no alias to the active root.

## In Scope

- Private root coordinator in GameSessionRuntime and a typed fixed owner/revision manifest.
- Career-only RESTORING target model lifecycle and one-use root/owner restore permits.
- Typed cross-package technical restore bridges guarded by the unforgeable permit.
- Owner restore factories and cross-owner validation for every required 36K owner group.
- Same-cut stable-identity retention and explicit generation-handle mapping.
- All-or-discard detached candidate construction and one focused integration test.

## Out of Scope

- Filesystem, repository/slot, Career capability, formal save/load, or root publication.
- Scheduler start, tick, order, transaction, callback, or exact-next-step/playable claims.
- CLOSE_PENDING recovery/checkpoint, retention summarization, News/Event activation, UI, V1/V2 changes, or Legacy/Sandbox changes.

## Architecture Decision Reference

- [E3B exact-continuation ADR, Addendum E3B.36L-R](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-career-detached-restore-seam).
- [E3B exact-continuation ADR, Addendum E3B.36L](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-career-typed-envelope-and-isolated-rebuild).
- [E3B exact-continuation ADR, Addendum E3B.34-R](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b34-r-kevin-misread-detached-rebind).
- [E3A Career capture and durability gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md).
- [Career owner inventory](../architecture/career-continuation-owner-inventory.md).

## Dependencies

- E1/E2 Career lifecycle and close gates.
- E3A fail-closed capture / no-I/O boundary.
- E3B.36K.1-.13 same-cut candidate and trusted bootstrap baseline.
- E3B.34-R trusted Kevin owner rebind; the restored public-journal/36I target-frame cut remains a sealing gate in this Phase.
- E4.13 PlayerResearch owner revision 3 and current LIMIT cancellation evidence lane.
- Confirmed AFTER_MARKET with no pending close, frozen admission, or IN_DOUBT owner.

## Affected Modules / Files / Contracts

- GameSessionRuntime.java: private candidate coordinator, same-cut typed manifest, restore authority lifecycle, generation mapping, and detached candidate.
- StockMarketModel.java: Career-specific RESTORING lifecycle and narrowly typed public technical restore bridge.
- Owner restore seams: AccountLedger/UserAccount, OrderBook, RNG, stock/analytics/quote, history/journals, public intelligence/G-06, PlayerResearch, NPC/strategy/runtime, and disabled Event/News policy.
- Focused persistence/session integration test.
- This Phase, E3B ADR, E1-E4 index, owner inventory, and gaps.md.

## Fixed 36K Owner Manifest

The closed manifest comprises the eight-owner cut, the 26 additional snapshots below, and the three separate activity, quote/depth, and anonymous-activity roots described after the table. Implementation must reject a missing, duplicate, or unsupported entry before mutating the candidate.

| Owner snapshot | Revision | Restored state family |
|---|---:|---|
| `CareerPublicIntelligenceTickInputHistorySnapshot` | 9 | ordered player/L1/model tick-input history |
| `CareerPlayerNamedActorInferenceOwnerSnapshot` | 1 | player named-actor inference |
| `CareerPlayerResearchOwnerSnapshot` | 3 | research notebook, evidence lanes, receipts, allocators |
| `CareerPublicIntelligenceOwnerSnapshot` | 7 | Career public-intelligence journal/archive |
| `CareerCommittedPlayerTradeHistoryOwnerSnapshot` | 1 | confirmed player trade history |
| `CareerParticipantAccountOwnerSnapshot` | 1 | 37 account/ledger states and retained audit tails |
| `CareerOrderBookOwnerSnapshot` | 1 | working orders, reservations, sequence allocator, and book state |
| `CareerPlayerLimitOrderOwnerSnapshot` | 1 | player LIMIT lifecycle history |
| `CareerRngOwnerSnapshot` | 1 | fixed 69-stream RNG registry |
| `CareerEventNewsPolicyOwnerSnapshot` | 1 | disabled Career Event/News policy |
| `CareerPublicMarketActivityOwnerSnapshot` | 1 | bounded activity-runtime state |
| `CareerMarketAnalyticsOwnerSnapshot` | 1 | market analyzer and analytics accumulators |
| `CareerStockQuoteOwnerSnapshot` | 1 | stock quote, candle, and indicator state |
| `CareerIdentityDayOwnerSnapshot` | 1 | Career identity and trading-day lifecycle |
| `CareerDailyCloseSummaryHistoryOwner.Snapshot` | 1 | retained close-summary history |
| `CareerActorOrderAgeOwnerSnapshot` | 1 | actor order-age trackers |
| `CareerMainForceDecisionOwnerSnapshot` | 1 | Main Force decision state |
| `CareerMarketMakerDecisionOwnerSnapshot` | 1 | Market Maker decision states |
| `CareerNoiseTraderDecisionOwnerSnapshot` | 1 | Noise Trader decision states |
| `CareerInstitutionalCoreOwnerSnapshot` | 1 | institutional actor cores and cadence |
| `CareerNamedAgentRuntimeOwnerSnapshot` | 2 | named-agent goals, progress, histories, and counters |
| `CareerBlackSharkBeliefOwnerSnapshot` | 1 | Black Shark belief runtime |
| `CareerLaoWangBeliefOwnerSnapshot` | 1 | Lao Wang belief runtime |
| `CareerLaoWangSupportOwnerSnapshot` | 1 | Lao Wang support and lifecycle policy |
| `CareerNamedInstitutionalTacticalOwnerSnapshot` | 1 | named institutional tactical caches |
| `CareerKevinCadenceSupportOwnerSnapshot` | 1 | Kevin cadence/support state |
| `CareerKevinStrategyModeOwnerSnapshot` | 1 | Kevin strategy mode and migration state |
| `CareerKevinRiskRecoveryOwnerSnapshot` | 1 | Kevin risk-recovery state |
| `CareerKevinNamedActorMisreadOwnerSnapshot` | 1 | Kevin named-actor misread evidence |
| `CareerRetailCoreOwnerSnapshot` | 1 | retail actor cores |
| `CareerPersonalAIOwnerSnapshot` | 1 | personal-AI state |
| `CareerRetailStrategyConfigOwnerSnapshot` | 1 | retail strategy configuration |
| `CareerRetailBotStrategyOwnerSnapshot` | 1 | paired retail bot strategy state |
| `CareerTransactionHistoryOwnerSnapshot` | 1 | transaction journal and history allocators |

The same-cut eight-owner cut also contains the seven 36I/36G/36F component families named above; the separate raw roots included in every candidate are the OrderBook activity history revision 1, quote/depth history revision 2, and anonymous player activity revision 2. They are validated against the 36K shared capture stamp and remain required owners. Stable root/day identity is bound by the capture stamp and identity/day snapshot rather than by a replaceable owner ID.

## Acceptance Criteria

1. One capture yields exactly one fixed, typed owner manifest with CareerId, source generation, target generation, day/phase/tick stamp, symbol, owner identities, and revisions. No missing/duplicate owner, unsupported revision, identity/stamp mismatch, or known missing required value proceeds to owner mutation.
2. A root-issued one-use CareerDetachedRestorePermit is bound to source envelope, CareerId, source/target generations, detached target model, issuing thread, and AFTER_MARKET/RESTORING state. It is unforgeable, non-replayable, target-bound, and revoked on every exit. Owner child permits have fixed scope and are also revoked in finally.
3. The only cross-package bridge is typed and permit-guarded. It accepts no Object payloads, caller callback, arbitrary target model, publication token, or player query. The permit is required before any owner restore mutation.
4. Restore all required owners: Career/root identity and day/close state; accounts/ledger; OrderBook, order allocator, working orders and reservations; transaction/trade/limit-order/order-age history; RNG streams; stock/analytics/quote; public intelligence and journals; 36I/36J histories; G-06; PlayerResearch revision 3 with all evidence lanes, receipts and allocators; all actor/strategy/runtime owners; and disabled Event/News policy.
5. Restore factories preserve CareerId, stable fact/research/source IDs, producer/event sequence, raw RNG state, values, order, reservations, and allocators. Only explicitly enumerated generation-bound handles are rebound. For `CareerKevinNamedActorMisreadOwnerSnapshot`, source capture identity stays at source generation; `NOT_YET_INITIALIZED` stays `null`; an initialized target accumulator binds only its generation to target generation and preserves all remaining raw state, order, watermarks, and Evaluation. No mutable owner is aliased with the active root.
6. Required live cross-references reconcile exactly before candidate sealing: account/order reservation consistency, transaction/trade links, research evidence receipts, quote/activity/depth links, actor/RNG/day stamps, stable owner roster, and Kevin misread's public-journal/36I shared cut. The target's next Kevin frame must be produced from the restored public journal under target generation; the last source-generation `MODEL_PRE_TICK` row is not substituted. Preserve unavailable/incomplete coverage as captured; missing or unresolved required links reject sealing.
7. Aggregate UNKNOWN_UNPROVEN / INCOMPLETE classifications remain unchanged and are copied into the detached candidate. They do not by themselves reject a diagnostic rebuild; however, any owner contract where INCOMPLETE means a required mutation/history row is known lost must reject. No classification is upgraded to EXACT or COMPLETE.
8. Construction is all-or-discard. On any failure, dispose the detached graph and prove the active root/model, accounts, book, research, RNG, scheduler, and generation remain unchanged.
9. The sealed candidate has no I/O, publication, scheduler-start, tick, transaction, callback, or external-query route. CareerStorageCapability remains UNSUPPORTED.
10. Legacy/Sandbox, V1/V2, live owner writers, and existing capture APIs keep their semantics.
11. The Kevin detached owner bridge does not itself prove next-tick equivalence. Do not seal or publish until its restored-journal next-frame generation, source watermark/pass state, and 36I history reconcile at the same cut; do not execute a tick to infer the relationship.
12. The private `CareerRestoreTarget` owns the detached model and typed restored root-owner instances as one all-or-discard aggregate. Source snapshots alone are not restored owners; no incomplete aggregate may be sealed or exposed.

## Test Strategy / Expected Evidence

- One focused integration case with non-empty account/order/reservation state, an actual completed trade, PlayerResearch revision-3 evidence, G-06 state, raw RNG, and actor state; construct the detached candidate and compare all owner groups plus required links.
- A small rejection matrix for unknown/missing owner, bad stamp, unresolved reference, wrong-thread/wrong-target/replayed permit, and failure before candidate sealing. Confirm the original root is unchanged.
- Production compile and independent narrow source review. Do not run the full suite or launch UI.
- Review the permit issue/consume/revoke path, typed bridge callsites, owner inventory mapping, lock release before detached construction, no aliasing, and no storage/publish/scheduler route.

## Risks

- Owner-specific adapters may omit decision fields, reservations, source identities, or allocator values.
- Public technical bridge methods may become general mutation APIs if permit types or DTOs are caller-constructible.
- Generation remapping may change stable history IDs or preserve stale operation tokens.
- Reusing existing G-06-off or V1/V2 restore guards may silently omit active Career state.

## Rollback

Remove the private coordinator, Career restore permits, technical bridge methods, owner factories, and detached candidate route. Discard any detached targets. Preserve active roots, live state, existing saves, V1/V2 behavior, and CareerStorageCapability.UNSUPPORTED.

## Open Questions / Stop Conditions

- Stop if an owner cannot produce an exact detached restoration path, if exact cross-owner links cannot be checked, if target lifecycle checks require weakening live/V1 guards, or if an adapter must share mutable objects.
- Do not claim next-tick equivalence; that requires a separate decision for controlled isolated execution.

## Implementer Boundary

Implement one all-owner detached restore vertical slice. A public technical bridge may accept only fixed typed Career DTOs and a valid unforgeable one-use permit; it may not expose source candidate/NPC state or general callbacks. Do not implement a partial account-only/research-only completion. Do not change storage, publish, scheduler, close checkpoint, UI, V1/V2, or other modes.

## E3B.36I-R Subslice — Detached Tick-Input Rehydrate

**Status:** `IN_PROGRESS_WITH_GATES`. Architecture: [E3B.36I-R ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36i-r-detached-tick-input-rehydrate), `ADOPTED_WITH_GATES`.

### Goal and Scope

Fill the sixth `CareerRestoreTarget` root-owner slot without rewriting the source-generation 36I history. The aggregate retains the complete immutable revision-9 source snapshot at generation N and a separately typed, target-only normalized owner projection at generation N+1. The projection is not source evidence and cannot be used to claim that the projected inputs were actually delivered in generation N. No change to the revision-9 snapshot DTO, live constructor/writer, producer, Legacy/Sandbox, V1/V2, Career storage, or target execution is permitted.

### Dependencies and Affected Surface

- Dependencies: the same-cut trusted revision-9 snapshot; restored target model and public-intelligence journal at the same Career/symbol and generation N+1; existing 36L-R target aggregate and root-issued permit coordinator.
- Affected modules: `GameSessionRuntime.CareerRestoreTarget` / root owner aggregate and restore permit flow; `CareerPublicIntelligenceTickInputHistoryOwner` gets only a private restore-only factory/helper. Do not edit its live constructor, producer, append, reserve, confirm, failure, or capture behavior. `CareerPublicIntelligenceTickInputHistorySnapshot` revision 9 remains unchanged.

### Acceptance Criteria

1. Keep the exact source snapshot object and all nested raw rows, receipts, deliveries, identity, origin, order, baseline/high-water, pass outcomes, and unknown/incomplete states unchanged in the detached aggregate. It must not alias any mutable active-root state.
2. Build a one-to-one ordered target projection using only the E3B.36I-R ADR mapping. Generation-bearing values not listed there are preserved; any unknown field, invalid source generation, bad identity, incomplete required prefix, or missing value fails closed.
3. Bind the child permit to the exact source snapshot, 36K source cut, CareerId, source/target generations, target aggregate/model/journal/symbol, AFTER_MARKET/RESTORING state, and issuing thread. Validate the entire projection before installing the owner; use one-use consumption and revoke in `finally`.
4. Do not call producer/consumer, reserve/record/confirm, replay, tick, scheduler, order, or callback paths to fill the target owner. Preserve original install-baseline day/tick and all confirmed counters/sequences; target model time remains at the captured source simulation tick.
5. On any projection, permit, or install error, close/discard the entire detached target aggregate. The active source root, its snapshot, and generation remain unchanged.
6. This slice does not implement the seal caller. Source-side 36K and 36J links, restored journal links, and E3B.34-R target next-frame relationship remain required before sealing; a successfully constructed owner is not a playable/executable candidate.

### Explicit Projection Map

| Data | Projection to N+1 | Preserved as-is |
| --- | --- | --- |
| Capture identity | target generation and journal generation | source CareerId; day, phase, ticks, epoch, simulation tick, symbol; original N identity remains separately retained |
| Three input rows | each row generation | EventKey/CareerId/sequence, order, day/phase/epoch, source and consumer ticks, pass, status, coverage, values |
| Public fact frame | none; frame has no generation | full frame value |
| Inference frames | generation only when frame is non-null | null/unavailable/incomplete status, activities, rising bit, source tick |
| L1 quote and last-volume receipts | receipt generation, including UNKNOWN (positive generation contract) | status, source kind/instance/name, raw bits/value, EventKey, source tick, pass |
| Current/prior depth receipts | `sourceGeneration` only for EXACT | UNKNOWN null/zero/empty/`-1` sentinels; all producer/source IDs, sequences, sample index, EventKey, pass, values |
| Kevin prepare and Goal-preflight deliveries | `sourceGeneration` only for DELIVERED | NOT_REACHED null/zero/empty/`-1` and zero-value sentinels; identity, sequence, price/volume, tick/pass |
| Retail actor/opportunity deliveries | recorded source generation | source identity/sequence, actor, invocation, kind, tick/pass, prices/volumes |
| Retail opportunity passes and stream metadata | none | expected calls, PREVENTED stamps, counts, baseline/high-water, ordering and terminal pass status |

Every EXACT/DELIVERED source must originate at N and match the same Career and source cut. UNKNOWN and NOT_REACHED sentinels stay unchanged; they are never filled from nearby values.

### Verification, Risks, Rollback, and Stop Conditions

- Evidence: production compile and independent narrow review. No tests are added or run per user direction; record that as residual. Do not claim dynamic execution, multi-generation append, 36K/36J/34-R reconciliation, candidate sealing, exact-next-step equivalence, playability, persistence, or publication.
- Risk: a projection could be mistaken for source history or erase provenance. Keep source snapshot and projection in separate typed fields/objects and make the target projection inaccessible as producer evidence.
- Rollback: remove only the unpublished 36I restore permit/factory/projection slot and discard the detached target; preserve the live source root, source snapshot, and existing owner writer.
- Stop on any generation field not in the ADR map, unresolved source link, mutable source alias, failed identity/prefix check, or need to execute target behavior to construct state.

## E3B.34-S Subslice — Detached Kevin PRE_TICK Shared-Cut Gate

**Status:** `DONE_WITH_RESIDUAL_RISK` for the detached shared-cut gate. The parent 36L-R candidate remains unsealed. Architecture: [E3B.34-S ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b34-s-detached-kevin-pre_tick-shared-cut-gate), `ADOPTED_WITH_GATES`.

### Goal and Scope

Preserve the source journal's committed-state presence in the detached target and add a private, read-only preview that can compare the source-cut Kevin inference frame with the restored target journal at generation N+1. This closes no seal by itself. Any required source or target 36I/36J link that cannot be proven keeps the candidate unavailable.

### Dependencies and Affected Surface

- Dependencies: this 36L-R detached restore aggregate; E3B.36E complete producer-transition prefix; E3B.36K same-cut classifications; E3B.36I source history and 36I-R target projection; the 36J source receipts; the E3B.34-R Kevin accumulator.
- Affected files: `GameSessionRuntime.java` restore coordinator/permit/target gate; `SimulationOwnedPublicIntelligenceJournal.java` target-only presence restore and pure-read comparison; existing typed owner snapshots and receipts only as read inputs. Keep public-journal snapshot revision 7, 36I revision 9, live writers, and source snapshots unchanged.

### Acceptance Criteria

1. Derive `sourceCommittedPresent = archiveHighWater > 0` only after the exact fresh trusted-factory, tick-zero single-writer, same-cut complete-prefix conditions in E3B.34-S ADR are all proven. Missing or contradictory source evidence is `UNKNOWN` and rejects this restore path; it is never defaulted to false.
2. Bind the derived presence to an unforgeable, one-use root-issued journal restore permit scoped to the exact snapshot, source cut, Career/model, source and target generations, target journal/aggregate, tick/symbol, AFTER_MARKET/RESTORING state, and issuing thread. Restore either a separate committed-source state or the preserved null/fallback state; revoke in `finally`.
3. Add a target-only fixed-purpose pure-read preview under the journal monitor. It reads but does not mutate journal, provider, cursor, or owner state and invokes no producer, consumer, engine evaluation, tick, callback, or scheduler.
4. Use the same pure frame mapper on the source snapshot and restored target journal. Compare tick, symbol, status, ordered activity rows and all row fields, and rising-price flag. Only generation N to N+1 may differ. Preserve valid UNAVAILABLE/INCOMPLETE outcomes; an unknown scope, exception, or target mismatch stays `UNKNOWN`.
5. Reconcile the original-generation 36I source segment, its target projection mapping/pass metadata, and every required 36J source receipt/link. Missing or unknown required source/target references keep this gate open. Do not synthesize a receipt, interpret an N+1 projection as source provenance, or add a candidate seal caller.
6. On any failed check, close and discard the detached candidate without modifying the active source root, journal, generation, or snapshot.

### Out of Scope and Stop Conditions

No candidate seal, target tick/execution, consumer/callback, storage, serialization, repository, publication, scheduler, UI, snapshot revision change, or public API change. Stop and keep the candidate `UNKNOWN`/unsealed if the trusted archive prefix or single-writer boundary cannot be proven; a required 36I/36J link is missing or mismatched; the preview needs mutation or target execution; or an unapproved frame difference would be required.

### Verification and Rollback

`mvn -q -DskipTests compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0/P1 or concrete P2/P3 source defect. Do not add or run tests per user direction; zero-transition, PREVENTED, frame-status, mismatch, and invalid-permit runtime cases remain unverified. The 36I/36J receipt classification stays fail-closed; an UNKNOWN required source link keeps the local gate closed. There is still no candidate seal caller. Rollback removes only the detached target presence/preview and permit changes, discards the unpublished candidate, and leaves live sources untouched.

## E3B.36L-R.34S.1 Subslice — 36I Target Projection Readback

**Status:** `DONE_WITH_RESIDUAL_RISK`. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; this subslice does not complete AC4/AC6 or seal the candidate. Architecture is covered by the existing [36I-R decision](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36i-r-detached-tick-input-rehydrate) and [34-S decision](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b34-s-detached-kevin-pre_tick-shared-cut-gate); no new ADR or product decision was required.

### Goal, Dependencies, and Boundary

In the existing shared-cut reconciliation, compare the immutable source-generation revision-9 36I segment with the actual restored target-generation projection row by row. Dependencies are the 36I-R source-plus-projection owner, the 34-S source/target frame preview, and same-cut source receipt classifications. Modify only the private restore coordinator and the package-private detached projection owner comparator; do not change snapshot revision, DTOs, live writers, or projection construction.

### Acceptance Criteria

1. Compare all three input streams, delivery streams, retail opportunity plans, and stream metadata in source order with equal cardinality. Missing, extra, duplicate, reordered, or mismatched rows fail closed.
2. Preserve every source identity, EventKey, sequence, ordering, stamp, value, coverage/status, counter, high-water, pass outcome, and sentinel. Allow only generation N to N+1 fields explicitly listed by 36I-R. Preserve UNKNOWN, null/NO_INPUT, NOT_REACHED, and source-tick sentinels; do not upgrade classifications.
3. The coordinator verifies the private restore scope before and after the pure-read comparison. The comparator returns only a Boolean, exports no owner or mutable collection, and invokes no producer, replay, consumer, tick, callback, scheduler, or source capture.
4. A mismatch or unknown comparator scope rejects and discards the detached target through the existing all-or-discard catch. A matching projection only closes this local mapping check; required source receipt classifications remain unchanged and the candidate stays unsealed.
5. No 36J target-owner restore, seal caller, storage, publication, scheduler/tick execution, playable-continuation claim, or UI work is included.

### Verification, Risks, and Rollback

`mvn -q -DskipTests compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. Restore-focused tests were not added or run per user direction, and untracked Java sources prevent baseline Git diff attribution. Dynamic row-mismatch and permit-scope cases remain unverified. Rollback removes the private readback comparator and its local gate bit, then discards the detached target without changing the active root or source snapshot.

### Implementer Boundary

Only implement the one-to-one 36I source-to-target readback and record its result in the existing shared-cut gate. Do not claim 36J target reconciliation, full AC6, candidate seal, exact-next-step equivalence, or playability.

## E3B.36L-R.36J.1 Subslice — Public Activity Read-Only Projection

**Status:** `DONE_WITH_RESIDUAL_RISK` for this read-only projection. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; this does not restore a mutable 36J owner or complete AC4/AC6. Architecture: [E3B.36J.1-R ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j1-r-detached-public-activity-projection), `ADOPTED_WITH_GATES`.

### Goal, Dependencies, and Boundary

Retain the exact revision-1 36J.1 source snapshot at generation N and create a private read-only projection bound to the detached target at generation N+1. Dependencies are the same-cut `CareerRawContinuationCandidateFrame.activityHistory`, the restored AFTER_MARKET identity/day and OrderBook, and the existing root-issued detached restore permit. Keep the projection in the private `CareerDetachedSessionOwnerAggregate`; do not install it as an OrderBook producer owner or rebuild the bounded `PublicMarketActivityJournal`.

Affected code is limited to `GameSessionRuntime.java`'s private restore target, owner aggregate, and one-use restore permit. The source snapshot DTO, live owner writer, OrderBook append path, V1/V2 persistence, and public API remain unchanged.

### Acceptance Criteria

1. Preserve the exact source snapshot object, revision, CareerId, producer identity, source generation, source cut, install baseline, coverage, failure state, source/owner high-waters, pending count, and ordered immutable activity rows. A valid empty post-install prefix is allowed when both high-waters equal the baseline and the row list is empty.
2. Build a separate typed projection with a target-generation N+1 wrapper bound to the exact snapshot, source cut, target model, AFTER_MARKET/RESTORING candidate, and issuing thread. Event values, lifecycle stamps, row order, repeated events, and source sequence remain unchanged; no generation is rewritten inside source records.
3. Compare projection metadata and every row against the preserved source snapshot before the root aggregate accepts the slot. Any absent, mismatched, reordered, duplicated, or incomplete required data fails closed through all-or-discard target construction.
4. The projection is read-only evidence only. It exposes no append, producer capture, bounded-journal reconstruction, tick, callback, publication, storage, or execution operation. Do not connect it to `OrderBook.careerPublicActivityHistoryOwner`.
5. Do not count this projection as a mutable 36J owner, AC4/AC6 completion, a seal gate, exact-next-step continuation, playable restoration, or persistence. Remaining 36J.2 state and source/target links stay open.

### Verification, Risks, Rollback, and Stop Conditions

`mvn -q -DskipTests compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 code findings. No tests were added or run per user direction. Empty-prefix and invalid-permit runtime cases were not exercised. The bounded journal begins at the restored tick and omits earlier events; its continuity, 36J.2 restore, full receipt joins, target execution, and runtime behavior remain unverified and out of scope. Rollback removes only this private projection/permit slot and discards the detached candidate; the active root and source snapshot are unchanged. Stop if implementation needs an append owner, bounded-journal backfill, altered producer sequence, or any source-record generation rewrite.

### Implementer Boundary

Implement only the immutable source plus read-only N+1 projection, exact row readback, and fixed root-permit binding. Do not claim mutable 36J owner restoration, complete AC6, candidate sealing, storage, or playability.

## E3B.36L-R.36J.2-R Subslice — Quote/Depth and Nested Query Projection

**Status:** `DONE_WITH_RESIDUAL_RISK` for this read-only projection after reopening to remove an implementation restriction not present in the adopted ADR. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; this does not complete mutable 36J restore or AC4/AC6. Architecture: [E3B.36J.2-R ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j2-r-detached-quote-depth-and-query-projection), `ADOPTED_WITH_GATES`.

### Goal, Dependencies, and Boundary

Keep the exact same-cut quote/depth revision-2 and nested query revision-4 source snapshots at generation N, with a separate private read-only projection wrapper bound to the detached target at generation N+1. Dependencies are `CareerRawContinuationCandidateFrame.quoteDepthHistory`, the preserved same-cut 36J.1 activity snapshot and its existing producer-sequence classification, the restored AFTER_MARKET identity/day and OrderBook, and the existing root-issued restore permit. Store only in `CareerDetachedSessionOwnerAggregate`; do not install `careerQuoteDepthHistoryOwner` or `careerOrderBookQueryHistoryOwner` and do not rebuild the bounded activity journal.

Only `GameSessionRuntime.java`'s private target, aggregate, and one-use permit flow change. Both source snapshot DTOs, live writers/query capture, OrderBook, V1/V2, and public APIs remain unchanged.

### Acceptance Criteria

1. Preserve both exact source snapshot objects and all source metadata at generation N. Bind a separate wrapper to the exact quote snapshot, its exact nested query snapshot, same source cut, target model, N+1, AFTER_MARKET/RESTORING, and issuing thread. Only immutable list containers are copied; rows retain their original object references.
2. Verify quote/depth identity, revision 2, producer, install baseline, same-cut stamp against 36J.1, activity/owner high-waters, coverage, failure state, pending state, record count/order, and each exact row reference. Preserve all rows, including a legal one-row sequence-0 BASELINE prefix with empty activity kinds and `ownerHighWater == 0`.
3. Verify nested query identity, revision 4, source generation N, same-cut stamp, quote-depth source high-water, coverage/failure/pending state, pass/consumer/query high-waters, and every record count/order/reference. Preserve non-empty query history; a legal empty history has all three high-waters `-1`.
4. Preserve all nested row values and sentinels, including raw quote/fact/query doubles, predicate/tolerance values, returned order fields, `NOT_REACHED`-style sequence sentinels, source activity/depth sequences, and private trader labels. Do not recalculate, normalize, deduplicate, or synthesize data.
5. Cross-check 36J.1 activity ranges/kinds only through the existing producer sequence evidence. Preserve the source candidate's `EXACT` or `UNKNOWN` classification; an UNKNOWN link stays UNKNOWN and keeps AC6 open.
6. Do not install or call live quote/depth/query owners, rebuild the bounded journal, or execute target queries/ticks/callbacks/I/O/publication. Any missing, unsupported, mismatched, reordered, or changed row rejects and discards the entire candidate.
7. This read-only projection is not mutable 36J owner restoration and does not complete AC4/AC6, sealing, exact-next-step continuation, persistence, or playability.

### Verification, Risks, Rollback, and Stop Conditions

`mvn -q -DskipTests compile` passed; independent narrow review/re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. No tests were added or run per user direction. Baseline-only/empty-query edge cases, non-empty raw floating-point/query values, invalid/replayed/foreign-thread permits, 36K link behavior, target execution, and bounded-journal continuity remain unverified or out of scope. P2: `GameSessionRuntime.java` and the new Phase/ADR/index files are untracked, while `gaps.md` is already modified in the worktree; baseline diff attribution is unavailable. Rollback removes only this private projection/permit slot and discards the detached candidate; source snapshots and the active root remain unchanged. Stop if implementation needs to rewrite row values, restore mutable OrderBook owners, alter 36K classification, or execute the target.

### Implementer Boundary

Implement only immutable source retention, target N+1 wrapper, row-reference readback, exact same-cut root permit, and fail-closed installation into the private aggregate. Do not claim mutable 36J owner restoration, complete AC6, seal, storage, or playability.

## E3B.36L-R.8-R Subslice — Detached G-06 Owner Restore

**Status:** `DONE_WITH_RESIDUAL_RISK`. Architecture: [E3B.8-R ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b8-r-detached-g-06-owner-restore), `ADOPTED_WITH_GATES`. This follow-on is required because original E3B.8 explicitly requires separate restore decision/Phase; the source G-06 snapshot is revision 2.

### Goal, Dependencies, and Boundary

Restore the exact source-generation-N revision-2 Career G-06 raw owner snapshot into the detached target's existing final `StockMarketModel.laoWangAnonymousPlayerActivity` runtime, without replacing or executing it. Dependencies are target Career identity/day/logical clock and `RESTORING` lifecycle; exact source 36J.1 activity and 36J.2 quote/query projections; the complete 15-slot retail core with Lao Wang at retail index 2; and the shared-cut gate. Installation occurs after 36J.1/36J.2 and retail core, before later actor-owner restoration and the final shared-cut reconciliation.

Only the private restore coordinator/permits, model restore bridge, and G-06 runtime's fixed-purpose raw restore seam change. `CareerAnonymousPlayerActivityOwnerSnapshot` revision 2 is read-only input. Preserve its source generation, identity, coverage, events, and all Legacy/Sandbox behavior.

**Affected files/contracts:** `GameSessionRuntime.java`, `StockMarketModel.java`, and `AnonymousPlayerActivityRuntime.java`; the revision-2 snapshot and its `CAREER_PUBLIC_MARKET_ACTIVITY` / `ORDER_BOOK:PRIMARY` source identity remain unchanged.

### In Scope

- Add root → model → runtime one-use restore permits bound to source snapshot N, target model/owner, CareerId, target N+1, source cut, RESTORING state, and issuing thread; revoke in `finally`.
- Validate source/target fixed G-06 setup and exact config equality; keep the existing final runtime object and require it to be fresh/empty.
- Restore every raw candidate/evidence/clock/attention/pending field and all accepted consumed-frame observations, preserving list order and attention-map iteration order.
- Reconstruct the omitted accepted-observation sequence cursor only from a proven contiguous prefix beginning at one; empty prefix maps to zero.
- Cross-link consumed observation events and retained candidate evidence to exact 36J.1 producer sequence and full event content. Preserve existing 36J.2 link classification without claiming G-06 quote/depth consumption.
- Stage `enabled` as private target policy only; the target session latch remains false.

### Out of Scope and Stop Conditions

- No observe/recalculate/effect consumption, actor callback, gameplay RNG, scheduler, tick, OrderIntent change, target execution, activation/latch enable, bounded-journal rebuild, publish, storage, UI, schema/revision change, or source writer change.
- Stop if the Career factory cannot prove `captureConsumedFrames=true`, config equality, fresh target owner, or a complete accepted-observation sequence prefix. Do not invent a cursor or silently drop a raw field.
- Stop if source consumed events or candidate evidence cannot be linked to the exact same-cut 36J.1 records. 36J.2 UNKNOWN remains UNKNOWN and prevents seal; do not infer G-06 read quote/depth.

### Acceptance Criteria

1. Preserve the exact revision-2 source snapshot at generation N. The root → model → runtime one-use permit chain binds exact source, Career/model/owner, target N+1, AFTER_MARKET source stamp, RESTORING target, and issuing thread; any failure discards the detached candidate.
2. Restore in place into the existing private final G-06 runtime; target owner is fresh, empty, has `captureConsumedFrames=true`, and config equals the snapshot. Do not replace the runtime or mutate the source root.
3. Copy config, high-waters, observation clocks, side/candidate/evidence order, all candidate raw fields, accepted observations including empty-event observations, and every attention-weight entry in source iteration order. No observe, recalculation, pending-effect consumption, RNG, or callback occurs.
4. Derive the omitted observation cursor only from an exact contiguous accepted-observation prefix starting at sequence 1; use zero only for an empty prefix. Unknown or inconsistent source guarantees reject restore.
5. Cross-link every consumed event and retained candidate-evidence event by source producer identity, sequence, and full event content against the same-cut 36J.1 snapshot. 36J.2 may validate only its recorded sequence ranges/kinds under its current EXACT/UNKNOWN classification and does not establish G-06 consumption.
6. Preserve source capability/history classifications. Source `enabled=true` is staged privately; `anonymousPlayerTraceLatched` remains false throughout `RESTORING`. No seal, execution, activation, storage, or playability claim is made.
7. Restore only after the activity/quote projections and retail roster are ready and before remaining actor owners/shared-cut gate. Retain root→model→runtime lock order; no callback or lock inversion.

### Test Strategy, Evidence, and Residual Risk

Per user direction, do not add or run tests. `mvn -q -DskipTests compile` passed. Independent narrow source review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings; it covered field preservation/order, event links, permits, restore ordering, latch false, all-or-discard cleanup, and lock order. Runtime permit misuse/thread cases, non-empty candidate/observation state, map iteration behavior, source-link mismatch, and eventual target execution remain unverified.

**Risks:** Any missing/mismatched raw source event rejects the detached candidate. The snapshot retains `UNKNOWN_UNPROVEN` continuity and `UNKNOWN` history coverage, and later owner restoration or shared-cut reconciliation can still reject the candidate.

**Open Questions:** None for this restore seam. Activation, execution, and any Career persistence boundary remain separate gated work.

### Rollback and Implementer Boundary

Rollback removes only the private G-06 restore permits/bridge and staged aggregate slot, then discards the detached candidate. Do not alter the active source runtime, snapshot revision/writer, Legacy/Sandbox, or other dirty work. Implement only the raw in-place restore and its exact private bindings; do not activate G-06 or claim shared-cut seal, AC6 completion, storage, or playability.

## E3B.36L-R.6-R Subslice — Detached Bounded Public-Activity Journal Restore

**Status:** `DONE_WITH_RESIDUAL_RISK`. Architecture: [E3B.36L-R.6-R ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r6-r-detached-bounded-public-activity-journal-restore), `ADOPTED_WITH_GATES`. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; this restores only the bounded journal and does not complete mutable 36J owners, AC4/AC6, sealing, Career storage, or playability.

### Goal, Dependencies, and Boundary

Restore the exact E3B.6 revision-1 `CareerPublicMarketActivityOwnerSnapshot` from the same 36K candidate into the detached target's fresh `PublicMarketActivityJournal`. Dependencies are the AFTER_MARKET source cut, restored Career identity/day/clock, participant accounts and OrderBook core, plus the same-cut 36J.1 and 36J.2 snapshots. Restore after OrderBook core and before the 36J read-only projections.

Career factory evidence: a new target `OrderBook` owns the constructor-fresh journal (empty events, latest 0, drops 0, last-dropped -1, last-recorded -1, earliest-complete 0). `restoreCareerIdentityDayOwner()` sets time/day fields directly; this Career coordinator does not run the generic V1/V2 `beginAtTick()` path. The three 36J runtime owners remain uninstalled at this point.

**Affected files/contracts:** `PublicMarketActivityJournal.java`, `OrderBook.java`, `StockMarketModel.java`, `GameSessionRuntime.java`, this Phase, the E3B exact-continuation ADR, `gaps.md`, the Career owner inventory, and the Phase index. The revision-1 source DTO, capture manifest, producer writer, capacity, and retention remain unchanged.

### In Scope

- Find exactly one `CAREER_PUBLIC_MARKET_ACTIVITY/ORDER_BOOK:PRIMARY#BOUNDED_STATE` raw owner snapshot and validate revision 1/PRESENT, producer identity, and all same-cut source fields against the 36K stamp.
- Add a root → model → OrderBook one-use restore permit chain bound to the exact immutable snapshot, target model/book, CareerId, source generation N, target N+1, AFTER_MARKET/RESTORING state, and issuing thread. Release active-root locks before detached target restore.
- Hydrate at most 256 new target-owned committed event entries and the five metadata values directly into the constructor-fresh journal. Do not call prepare/commit replay or share source mutable handles.
- Reconcile bounded latest with 36J.1 source/owner high-waters and 36J.2 activity high-water. Compare every retained post-baseline event to the full 36J.1 source event by sequence and immutable value; preserve pre-baseline bounded rows without synthesizing source links.
- Read back exact FIFO/events/metadata before accepting the detached target. Preserve 36J.2 `EXACT`/`UNKNOWN` unchanged.

### Out of Scope and Stop Conditions

- Do not install mutable 36J.1, 36J.2 quote/depth, or query owners. Do not modify E3B.6 DTO/revision, capture/writer path, retention, capacity, generic V1/V2 restore, Legacy/Sandbox, Career storage, public APIs, tick/query/callback/scheduler/I/O/publish, seal, or UI.
- Restore lock order is target model lifecycle → target model `orderBookLock` → target `OrderBook.engineLock`; never hold active-root lifecycle lock while restoring the detached target.
- Fail closed if the manifest key is missing/duplicated, source high-waters disagree, a required post-baseline event is absent/changed, the target journal is not constructor-fresh, any 36J runtime owner has already been installed, or a permit is stale/replayed/foreign-thread/foreign-target. The coordinator must discard the whole detached target.
- Preserve legal empty journal, sequence gaps, retained tail below latest, saturated `Long.MAX_VALUE` metadata, and `lastRecordedTick == -1` when represented by the source snapshot. Do not infer omitted metadata from retained events.

### Acceptance Criteria

1. The exact source revision-1 DTO and its generation N remain unchanged. Exactly one fixed-manifest owner is consumed; the source Career/day/phase/ticks/epoch/simulation-tick identity matches the 36K, 36J.1, and 36J.2 same cut.
2. Root/model/OrderBook permits are one-use and bind the exact source DTO, candidate/model/book, CareerId, N→N+1 generation, issuing thread, and RESTORING target. No active-root lifecycle lock is held during restore.
3. The target is the Career factory's fresh constructor-state journal, with all three 36J runtime owners absent. Restore is ordered after Career OrderBook core and before the 36J read-only projections.
4. Bounded latest equals 36J.1 `sourceHighWater` and `ownerHighWater`, and 36J.2 `activityHighWater`. Every retained event above the 36J.1 install baseline matches the exact prefix event by sequence and full immutable content; baseline-or-earlier events are preserved without invented source evidence.
5. New target-owned entries preserve source FIFO order, event fields, and all five metadata values exactly. Readback is exact. No prepare/commit replay, metadata recalculation, source mutation, or mutable alias is introduced.
6. Any missing/duplicate/mismatched/invalid/replayed permit or target state fails closed and causes complete detached-target discard. Existing 36J.2 `EXACT`/`UNKNOWN` remains unchanged.
7. No live 36J owner installation, tick/query/callback, scheduler, storage, publish, seal, or target execution is added. Parent AC4/AC6 and playable continuation remain open.

### Test Strategy, Evidence, and Residual Risk

Per user direction, no tests were added or run. `mvn -q -DskipTests compile` passed; independent narrow source review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. Review covered permit binding, lock order, full event/metadata readback, source joins, failure discard, and generic V1/V2/Legacy/Sandbox scope. Dynamic bounded eviction/overflow, hydration failure, permit replay/foreign thread, lock interleavings, and eventual target execution remain unverified (P2 residual).

### Rollback and Implementer Boundary

Rollback removes only the private restore permit/bridge and journal hydration seam, then discards the unpublished target. Preserve active source state and every captured/committed event. Implement only this bounded journal restore. Do not attach mutable 36J owners, seal, activate, publish, store, or claim playability.

## E3B.36L-R.36J.1-M Subslice — Detached Mutable Activity-Owner Restore

**Status:** `DONE_WITH_RESIDUAL_RISK`. Architecture: [E3B.36L-R.36J.1-M ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r36j1-m-detached-activity-owner-restore-quarantine), `ADOPTED_WITH_GATES`. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; this target owner stays in restore-only quarantine and does not complete mutable 36J, AC4/AC6, sealing, Career storage, or playability.

### Goal, Dependencies, and Boundary

Restore the exact same-cut revision-1 36J.1 `CareerOrderBookPublicActivityHistorySnapshot` as the detached target's actual mutable append-owner object, rebound to target N+1 while leaving the source DTO/projection and every source row at generation N. Dependencies: E3B.36L-R.6-R bounded journal restore, existing 36J.1 source projection, restored target Career identity/day/OrderBook core, and released active-root locks. Run after bounded restore and 36J.1 projection and before the 36J.2 read-only projection.

The successful source snapshot gate proves there were no pending appends, `IN_DOUBT`, or failure state. Revision 1 does not record these flags, so restore uses only this capture guarantee. It also lacks a per-row generation segment, so the target owner is quarantined until a later cross-generation capture/provenance decision.

**Affected files/contracts:** `CareerOrderBookPublicActivityHistoryOwner.java`, `OrderBook.java`, `StockMarketModel.java`, `GameSessionRuntime.java`, this Phase, the E3B ADR, `gaps.md`, and the Career owner inventory. No central phase index was found under `docs/implementation`; this Phase and `gaps.md` record the status. The revision-1 source DTO and its source projection remain unchanged.

### In Scope

- Issue a root → model → OrderBook one-use permit bound to the exact source and bounded snapshots, target model/book, CareerId, source N, target N+1, source cut, RESTORING lifecycle, and issuing thread.
- Rebuild install state from the exact `CareerPublicActivityLifecycleStamp` fields captured in the source snapshot. Do not synthesize frozen/reason fields.
- Copy all activity rows into a fresh target-owned mutable list; preserve immutable row/event/stamp values, FIFO order, baseline, high-waters, and runtime generation N+1.
- Set the last logical tick/day/epoch from the last row stamp when non-empty, or from the install stamp for a valid empty prefix. Set pending to zero and failure state absent based only on the trusted successful source snapshot gate.
- Read back every mutable owner field/row under the one-use restore permit before attaching the owner to the target OrderBook.
- Quarantine restored owner: reject prepare/batch, normal owner snapshot, `publicMarketActivityFrame()`, and live Career activity stamp scope. Keep model `careerPublicActivityHistoryInstalled` false.

### Out of Scope and Stop Conditions

- Do not restore or install quote/depth/query owner, release quarantine, permit append/capture, alter source DTO/writer/retention, change normal fresh-Career owner installation semantics, set the model installed flag, or change Legacy/Sandbox behavior.
- Do not enable target tick, callback, scheduler, publication, I/O, storage, seal, or UI. Parent AC4/AC6 and playable continuation remain open.
- Stop if the target bounded journal does not exactly match the same E3B.6 source; the 36J.1 snapshot/projection differs; target owner slots are already occupied; the source snapshot fails its revision-1 complete/zero-pending gate; or any permit/readback fails. Discard the entire detached target.
- Do not use capture-cut day/epoch/tick as the last activity stamp. Do not fabricate `tradingFrozen` or `freezeReason` values.

### Acceptance Criteria

1. The root permit is one-use, source/target/thread bound, issued after the active-root lifecycle lock is released, and requires the bounded journal restore plus the exact 36J.1 read-only projection already consumed.
2. Source revision-1 DTO, generation N, ordered immutable rows, event values, lifecycle stamps, install baseline and high-waters remain unchanged. Only the new runtime owner's generation is N+1.
3. The target owner contains a new mutable activity collection with the exact complete source prefix; it is not limited to the 256-event bounded journal. Installation stamp reproduces only the five fields represented by the source DTO.
4. For a non-empty prefix, runtime last tick/day/epoch match the final row stamp. For an empty prefix they match the original install stamp. Pending is zero, `inDoubt` false and `failure` null only under the successful capture guarantee.
5. A dedicated one-use readback verifies owner identity/generation/install stamp/baseline/high-water/last stamps/pending/failure/quarantine and every row before OrderBook attachment. Bounded journal and source high-waters remain equal.
6. Restore quarantine rejects owner prepare/prepareBatch, normal activity-owner snapshot, bounded activity frame access, and live Career stamp scope. `careerPublicActivityHistoryInstalled` remains false; capture admission stays closed.
7. Any missing/mismatched/replayed/foreign-thread permit, wrong target/source, occupied owner slot, failed readback, or source mismatch discards the detached target. 36J.2 `EXACT`/`UNKNOWN` is unchanged.
8. No 36J.2/query restore, quarantine removal, target execution, seal, Career storage, or playability claim is made.

### Test Strategy, Evidence, and Residual Risk

Per user direction, no tests are added or run. Use one `mvn -q -DskipTests compile` and an independent narrow source review of target generation/readback, exact lifecycle stamps, source capture guarantees, quarantine entry points, lock order, model installed flag, and fresh Career compatibility. Dynamic empty/non-empty prefix, quarantine bypass, permit misuse/thread, readback failure, lock interleavings, and future cross-generation capture remain unverified.

**Result:** The corrected production compile exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`; the two owner-source findings and the stale progress wording in gaps §2.190/§2.191 were corrected and re-reviewed. No P0–P3 findings remain. No tests were added or run.

### Rollback and Implementer Boundary

Rollback removes only the detached restore bridge and owner attachment/quarantine path, then discards the unpublished target. Preserve source history and fresh Career installation. Implement only this 36J.1 owner restore; do not restore 36J.2/query, remove quarantine, activate, publish, store, seal, or claim playability.

## E3B.36L-R.36J.2-M Subslice — Detached Quote/Depth and Query Owner Restore

**Status:** `DONE_WITH_RESIDUAL_RISK`. Architecture: [E3B.36J.2-M ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r36j2-m-detached-quotequery-owner-restore-quarantine), `ADOPTED_WITH_GATES`. Both target owners are attached under restore-only quarantine. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; the detached candidate remains unavailable.

### Goal and Dependencies

Restore the exact same-cut quote/depth revision-2 snapshot and nested query revision-4 snapshot as target-owned mutable owners at generation N+1. Keep source DTOs, generation N, rows, values, and source projections unchanged. Dependencies: restored OrderBook core and bounded journal, 36J.1 source projection plus quarantined mutable owner, and the existing 36J.2 read-only projection. Run after 36J.2 projection and before remaining continuation owners.

### In Scope

- Add a root-issued, one-use restore permit bound to the exact quote/depth and nested query snapshots, CareerId, source/target generations, target model/book, capture cut, RESTORING state, and issuing thread. Release active-root locks before target restore.
- Build fresh target-owned quote/depth and query collections. Preserve the source install stamp fields, baseline and ordered quote rows/activity links, completed query passes/consumers/results, raw values, sentinels, and high-waters. Reconstruct each consumer's allowed query roster only through the existing deterministic `allowedQueryKinds(consumerKind)` mapping; unsupported kinds fail closed.
- Verify target model/book identity, bounded/activity/quote/query high-waters, existing 36I pass/consumer/query-to-quote joins, source/target cut identity, and empty target quote/query slots. Fully read back both owners under `engineLock` before attaching either owner; attach both atomically or discard the whole detached target.
- Keep both owners in restore-only quarantine: quote `currentSource()` returns `UNKNOWN`; quote append/capture, query pass/consumer/query/complete, ordinary OrderBook query execution, and normal owner capture are denied. Only the exact permit readback path is allowed.

### Out of Scope and Stop Conditions

- Do not change source DTO revision, source generation/rows, source projection, retention, public APIs, normal fresh-Career installation, Legacy/Sandbox behavior, or any existing `EXACT`/`UNKNOWN` classification.
- Do not release 36J.1/G-06/quote/query quarantine, change `careerPublicActivityHistoryInstalled`, run target ticks/scheduler/callbacks, publish, seal, store, or claim playable continuation.
- Fail closed on missing/duplicate/wrong source, unsupported consumer kind, mismatched query/quote cut or high-water, invalid field/value, overflow, non-empty target slots, stale/replayed/foreign-thread permit, failed readback, or partial attachment; the whole detached target is discarded.
- Preserve legal baseline-only quote and empty query/pass prefixes. Do not rerun consumers, recreate queries, infer frozen/reason fields, or promote `UNKNOWN` to `EXACT`.

### Acceptance Criteria

1. Root → model → book permits bind the exact source snapshots and target N+1, are one-use/thread-bound, and are consumed with no active-root lifecycle lock. Lock order is target model lifecycle → model `orderBookLock` → `OrderBook.engineLock`.
2. Quote/depth install fields use only the five recorded lifecycle fields. Quote owner preserves ordered baseline/rows, quote high-water, activity high-water, and last row stamp. Query owner preserves every ordered pass/consumer/query field, marks captured consumers complete, restores `lastPassStamp` from the last completed query pass (or zero when empty), and uses the source quote install tick only from the same cut.
3. All required same-cut joins reconcile: bounded latest = activity source/owner high-water = quote activity high-water; nested query quote-source high-water = quote owner high-water; existing 36I/query source joins are retained without upgrading `UNKNOWN`.
4. Both owners are fully read back, including every row and metadata field, before being attached together. Any failure leaves neither owner published and discards the candidate.
5. While quarantined, target quote source is `UNKNOWN`; quote append/capture and all general query/pass/consumer/complete/capture routes reject. 36J.1/G-06 quarantine stays active and model `careerPublicActivityHistoryInstalled` stays false.
6. No target execution, parent seal, storage enablement, or playable continuation claim is made. Cross-generation provenance remains `UNKNOWN` pending a later explicit activation decision.

### Affected Files and Contracts

`CareerOrderBookQuoteDepthHistoryOwner.java`, `CareerOrderBookQueryHistoryOwner.java`, `CareerOrderBookQuoteDepthHistorySnapshot.java` (package-private constructor only if needed; no field/revision changes), `OrderBook.java`, `StockMarketModel.java`, `GameSessionRuntime.java`, `SimulationOwnedPublicIntelligenceJournal.java`, `CareerPublicIntelligenceTickInputHistoryOwner.java`, this Phase, the E3B ADR, `gaps.md`, the Career owner inventory, and `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md` progress index.

### Verification, Risks, and Rollback

Per user direction, no tests were added or run. A forced fresh production compile using `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=true" compile` exited 0. Independent Terra Max final re-review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings, covering owner construction/readback, source joins, quarantine entry points, permit binding, lock order, and atomic attachment. Dynamic baseline-only/empty-prefix behavior, permit misuse/thread cases, attachment failure, quarantine bypass, lock interleavings, and target execution remain unverified. Rollback removes only this detached restore bridge/permit and quarantined attachment, then discards the unpublished target; preserve the live source and its snapshots.

**Result:** AC1–AC5 are implemented and passed the source review; AC6 is satisfied only as a boundary (no execution, seal, or storage). This slice does not close parent AC4/AC6, candidate sealing, Career storage, or playable continuation.

### Open Questions and Implementer Boundary

No gameplay value is pending. Cross-generation versioned provenance and quarantine release remain a later Architecture Gate. Implement only the paired quote/depth and query owner restore; do not activate or seal the candidate.

## E3B.36L-R.AC2-C Subslice — Root Restore Authority Closure

**Status:** `DONE_WITH_RESIDUAL_RISK`. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; candidate sealing, Career storage, and playable continuation remain unavailable. This closes only the successful-construction root-authority lifetime gap.

### Goal, Dependencies, and Boundary

After the existing fixed owner restore sequence and same-cut preview, close the root restore authority and bootstrap-origin capability before returning the private detached target. Reuse the existing E3B.36L-R manifest and shared-cut preview; do not add a caller for the private factory or change source/target generation semantics.

### In Scope

- Keep successful closure inside `CareerDetachedRestorePermit`, guarded by the exact target, issuing thread, active root, and released source lifecycle lock.
- Require all fixed restore scopes to be issued and consumed, including the anonymous-activity owner binding; require the complete root owner aggregate and an evaluated shared-cut preview.
- Revoke and clear the root restore permit and revoke the bootstrap-origin capability after reconciliation succeeds. Construction failure continues through the existing all-or-discard cleanup.
- Preserve source receipt classifications: `UNKNOWN` remains `UNKNOWN` and cannot pass the shared-cut seal gate.

### Out of Scope and Stop Conditions

- No source receipt synthesis or additional cross-owner reconciliation; no upgrade from `UNKNOWN` to `EXACT`.
- No target execution, quarantine release, publication, seal, storage, scheduler, next-step replay, or UI; no new factory call site.
- Stop if closure needs a new owner field/revision, an active-root lock, an undocumented generation mapping, or an exact-receipt assumption not supported by the current snapshot.

### Acceptance Criteria

1. The private factory invokes root closure only after every fixed restore bridge and shared-cut preview has completed.
2. Closure rejects a foreign thread, wrong/stale target, active source lifecycle lock, incomplete root aggregate, unconsumed manifest scope, or unevaluated preview.
3. Successful closure deactivates the root permit, clears it from the target, and revokes bootstrap origin before the target is returned.
4. Any earlier failure still revokes authority and discards the detached target without mutating the active root. Receipt `UNKNOWN` is retained and does not become a seal/playability signal.
5. No seal, save/load, publication, execution, quarantine release, or playable-continuation claim is added.

### Verification, Risks, and Rollback

Forced fresh production compile `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=true" compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings; all 75 root permit issued/consumed/bound states were checked for closure coverage. No tests were added or run per user direction. The explicit entry has not been dynamically invoked, so actual construction, invalid-permit, failure-injection, and lock-interleaving behavior remain dynamically unverified. Rollback removes this closure gate and its success-path invocation; existing detached restore data and active source owners remain untouched.

### Implementer Boundary

Implement only root/bootstrap authority closure for the existing private detached construction path. Keep source receipt reconciliation, candidate sealing, E3C durability, and playable continuation open.

## E3B.36L-R.36J.2-M.2 Subslice — 36I Current-Depth Receipt to Target Rows

**Status:** `DONE_WITH_RESIDUAL_RISK`. This closes one 36I→36J.2 receipt join only. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; other cross-owner links, full AC6, candidate sealing, Career storage, and playable continuation remain open.

### Goal, Dependencies, and Boundary

After the detached 36J.2 mutable owner has completed its existing readback and attachment path, reconcile each 36I `PublicMarketFactInput.currentDepthReceipt` against its generation-N source quote/depth row and the exact corresponding row retained by the target N+1 projection. Dependencies are the same-cut 36I revision-9 input history, 36J.2 revision-2 source snapshot, 36J.2-M quarantined target owner, and the existing detached restore permit.

### In Scope

- Validate each receipt's `EXACT` status, CareerId/source generation, producer identity, source owner sequence, fact `EventKey`, and pass stamp.
- Match each receipt sequence to the same-index source and target quote/depth rows, preserving order and full row value; verify the receipt's current order-book facts against both rows.
- Keep the target-side `QuoteFactReferenceCoverage` at `UNKNOWN` when source coverage is unknown, a receipt is unknown, or any row/fact check fails. Only an already-EXACT source classification with all checks passing yields target `EXACT`.
- Feed this typed result into the existing private shared-cut gate. Do not expose a query or export owner state.

### Out of Scope and Stop Conditions

- No rewriting of receipts, generations, rows, source coverage, DTOs, owner revisions, or public APIs.
- No upgrade of `UNKNOWN`, use of quarantined `currentSource()` as provenance, quarantine release, candidate seal, storage, publication, execution, or UI.
- Stop if the target mutable owner no longer completes full readback before this comparer runs, or if a target row would need to be inferred from a target query.

### Acceptance Criteria

1. The comparer runs only after `restoreCareerQuoteDepthQueryOwners()` returns successfully; its existing OrderBook path reads both restored owners back and attaches them before returning. Any construction/readback failure follows all-or-discard cleanup.
2. Every exact 36I current-depth receipt resolves to the exact source sequence and target N+1 projection row. Identity, generation, producer, EventKey, pass stamp, ordering, lifecycle tick, complete row value, and current facts must agree.
3. Missing/unknown receipts or any mismatch remain `UNKNOWN` and keep `journalSharedCutGatePassed()` closed. Do not alter the captured source coverage or reject diagnostic construction solely to upgrade/downgrade a source classification.
4. No live query, tick, producer callback, target execution, quarantine release, seal, storage, publication, or user-visible route is added.

### Verification, Risks, and Rollback

Forced fresh production compile `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=true" compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run per user direction. The permit's query-owner consumed flag is set before model readback, so this result also relies on the current sole factory sequence calling the comparer only after the model restore call returns; failures before return discard the target. Non-empty receipt runtime values, mismatch injection, failure cleanup, and lock interleavings remain dynamically unverified. Rollback removes this comparer and its shared-cut classification input; source/target owner data remains untouched.

### Implementer Boundary

Implement only current-depth receipt reconciliation against existing same-cut source and detached target rows. Other 36I/36J receipt families and the final AC6/seal gate remain separate work.

## E3B.36L-R.36J.2-M.3 Subslice — 36I Prior-Depth Samples to Target Rows

**Status:** `DONE_WITH_RESIDUAL_RISK`. This closes the prior-depth counterpart of the 36I→36J.2 target-row join. Parent 36L-R remains `IN_PROGRESS_WITH_GATES`; other AC6 links, candidate seal, Career storage, and playable continuation remain open.

### Goal, Dependencies, and Boundary

After the existing detached 36J.2 mutable owner readback and attachment, reconcile every indexed 36I prior-depth sample receipt against its source-N quote/depth row and exact corresponding row in the target N+1 projection. Enforce nondecreasing source sequences inside each fact input's sample window. The provider keeps a rolling window, so do not compare the final sequence of one tick's window with the first sequence of the next tick's overlapping window.

### In Scope

- Validate each sample index, exact receipt identity/source generation/producer/sequence, fact `EventKey`, and pass stamp.
- Match source and target rows at the same owner sequence and compare the complete immutable row; verify each sample's bid/ask availability and visible depth against both rows' facts.
- Preserve source `UNKNOWN`; any unknown receipt, missing sample, sequence/order mismatch, row mismatch, or fact mismatch leaves target prior-depth coverage `UNKNOWN` and the shared-cut gate closed.
- Correct the source raw-candidate comparator and detached target comparator to enforce ordering within each sample window only.

### Out of Scope and Stop Conditions

- No receipt reconstruction, source-status upgrade, cross-tick window identity inference, DTO/revision change, live provider change, or public API change.
- No use of quarantined `currentSource()`, owner activation, target execution, seal, persistence, publication, or UI.
- Stop if the receipt cannot be resolved to the recorded same-cut row or if any implementation needs a value/time-based fallback.

### Acceptance Criteria

1. Each exact receipt resolves by sample index and owner sequence to its exact source row and target N+1 projection row; full row equality and all receipt fields remain consistent.
2. The current and prior-depth fact fields match the resolved source and target row facts; prior lifecycle tick is strictly before the consuming tick.
3. Sequence ordering is nondecreasing within each input's sample list and resets for the next input. Cross-tick overlapping windows are not compared to each other.
4. `UNKNOWN` stays `UNKNOWN` and fails the private shared-cut gate. No class or factory path gains seal, execution, or quarantine-release authority.

### Verification, Risks, and Rollback

Forced fresh production compile `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=true" compile` exited 0. Independent Terra Max review initially found a P1: the old source comparator and new target comparator compared across overlapping tick windows. Both now reset the prior sequence per input; independent re-review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run per user direction. Sliding-window runtime values, mismatch/failure injection, and lock interleavings remain dynamically unverified. Rollback removes the prior-depth target comparator and restores no cross-tick ordering assumption; preserve the corrected source behavior because windows overlap by design.

### Implementer Boundary

Implement only per-input prior-depth receipt-to-row reconciliation and the minimal source ordering correction. Other source families and full AC6 remain separate.

## E3B.36L-R.AC6-O1 — E4.13 LIMIT OrderEvidence receipt reconciliation

**Status:** `DONE_WITH_RESIDUAL_RISK` (2026-11-24). This closes one source-owner reconciliation required by parent AC6; it does not close the restore candidate or enable storage.

### Goal and Boundary

Reconcile every attached Career `OrderEvidence` receipt in PlayerResearch revision 3 against the same-cut complete `CareerPlayerLimitOrderOwnerSnapshot`. E4.13 introduced this lane after the earlier 36K trade-evidence reconciliation; the receipt was retained but unresolved at E4.13 delivery.

### In Scope

- Classify no attachments as `NO_REFERENCES`; classify referenced rows as `EXACT` only when the complete trusted LIMIT owner contains one exact `CANCELLED` event matching the receipt and every copied evidence field.
- Preserve `UNKNOWN` on missing, duplicate, stale, wrong-kind, wrong-day, or value-mismatched evidence.
- Make the detached journal shared-cut receipt gate require resolved public, trade, and order evidence references, while preserving the source `UNKNOWN` classifications.
- Update this Phase, the E1–E4 index, architecture gap, and owner inventory.

### Out of Scope

- No E4.13 UI, order lifecycle changes, snapshot revision change, receipt rewrite, owner writer change, target activation, candidate seal, Career storage, or test creation/execution.
- No upgrade from `UNKNOWN` based on display values, list position, order ID alone, or a reconstructed event.

### Acceptance Criteria

1. Each revision-3 order-evidence attachment is paired with its receipt and resolved by producer event sequence in the exact same-cut LIMIT owner; event sequence is never treated as a list index.
2. The source owner must have trusted Career identity, matching Career/generation/symbol, and `COMPLETE` coverage. Every retained event sequence must be positive, unique, and no greater than the owner high-water; sequence holes are valid because released reservations consume a sequence without publishing an event. Otherwise all referenced order evidence remains `UNKNOWN`.
3. Exactness compares cancellation kind, day/tick, order ID, side, submitted and accepted limit prices, cancelled remaining quantity, cancellation source, receipt producer identity, and receipt sequence.
4. `NO_REFERENCES` and `EXACT` are resolved; `UNKNOWN` keeps the shared-cut gate closed. Existing public/trade evidence reconciliation remains required by the same gate.
5. Production compile passes; no tests are added or run per user direction. Existing E3B.36L-R quarantine, no-seal, and no-storage boundaries remain unchanged.

### Risks and Rollback

False exactness could preserve a research attachment detached from its real cancellation event. Keep mismatches fail-closed. Rollback removes only the order-evidence reconciliation and its gate input; preserve all captured owners and research rows.

### Implementer Boundary

Modify only `GameSessionRuntime.java` and the four progress/gap inventory documents named above. Use the existing E3B.36L-R AC6 boundary and E4.13 receipt contract; do not alter public APIs or owner revisions.

### Outcome

AC1–AC4 passed static review. Event sequence lookup is map-based; owner identity and `COMPLETE` coverage are required; retained event sequences must be positive, unique, and within the owner high-water, while released-reservation holes remain valid. Every E4.13 copied field is compared against a single `CANCELLED` event. `NO_REFERENCES` and `EXACT` resolve; `UNKNOWN` blocks the shared-cut gate. AC5 passed: Maven recompiled 693 Java source files and returned `BUILD SUCCESS`; independent Terra Max review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. No tests were added or run. Sparse-history behavior, mismatch/failure injection, and lock interleavings remain unverified; parent AC6, seal, storage, and playable continuation remain open.

## E3B.36L-R.AC6-E1 — Disabled Event/News policy to L1 EventFacts consistency

**Status:** `DONE_WITH_RESIDUAL_RISK` (2026-11-24).

### Goal and Boundary

Make the already-computed `L1EventPolicyConsistency` classification a required input to the detached same-cut shared-cut gate. AC4 restores the Career Event/News policy as disabled; the source classification also proves the same-cut trusted L1 fact history carries only unavailable EventFacts under that policy. This remains detached source reconciliation and does not enable Event/News.

### In Scope

- Require `L1_EVENT_DISABLED_POLICY_CONSISTENT` before `hasResolvedCareerContinuationSourceLinks` can pass.
- Preserve `UNKNOWN` when policy, input history, stamps, or EventFacts fail reconciliation.
- Record this child slice in the E1–E4 index, architecture gap, and owner inventory.

### Out of Scope

- No policy or owner writer changes, Event/News activation, public API changes, snapshot revision changes, target execution, seal, storage, UI, or tests.

### Acceptance Criteria

1. The shared-cut source-link gate fails closed unless `l1EventPolicyConsistency()` is `L1_EVENT_DISABLED_POLICY_CONSISTENT`.
2. Existing classifier behavior and disabled Event/News policy remain unchanged; `UNKNOWN` is not upgraded.
3. Production compile passes; no tests are added or run per user direction. Independent narrow review checks the gate and scope.

### Implementer Boundary

Modify only `GameSessionRuntime.java`, this Phase, the E1–E4 index, `gaps.md`, and `career-continuation-owner-inventory.md`.

### Outcome

AC1–AC2 passed static review. The shared-cut gate now requires the exact disabled-policy consistency classification, while `UNKNOWN` remains closed. Production compile recompiled 693 Java source files and returned `BUILD SUCCESS`; independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run. Dynamic EventFacts values, mismatch injection, and lock interleavings remain unverified. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-T1 — Committed player trades to bounded transaction history

**Status:** `DONE_WITH_RESIDUAL_RISK` (2026-11-24).

### Goal and Boundary

Reconcile the unbounded same-cut committed-player-trade owner with the bounded transaction-history owner, so a detached candidate cannot pass the shared-cut gate with conflicting records for the same actual trade. Keep the existing TransactionJournal capacity and eviction behavior.

### In Scope

- Require exact trusted Career/same-cut transaction and committed-trade owner identities and complete committed-trade sequence coverage.
- Join by transaction ID and compare price, quantity, timestamp, logical tick, and player buyer/seller roles.
- Treat an absent old trade as expected bounded eviction only when the transaction journal is at capacity and the trade tick is strictly older than its oldest retained transaction; otherwise classify `UNKNOWN`.
- Require every retained transaction involving the player to resolve to one committed-trade record.

### Out of Scope

- No transaction journal capacity or retention change, owner writer/public API/revision change, receipt rewrite, storage, target execution, seal, UI, or tests.

### Acceptance Criteria

1. Duplicate owner keys, wrong owner type/revision/stamp, incomplete committed-trade coverage, duplicate transaction IDs, or malformed ordering remain `UNKNOWN`; retained PLAYER transaction rows preserve strictly increasing committed-trade producer sequence.
2. Shared transaction IDs match all copied trade values and the transaction's buyer/seller `PLAYER` roles. Missing retained links and unaccounted player transactions remain `UNKNOWN`.
3. Bounded eviction is accepted only under the explicit full-capacity/strictly-older rule; it does not rewrite or upgrade history coverage.
4. `UNKNOWN` closes the existing shared-cut gate; exact reconciliation preserves current source values.
5. Production compile and independent narrow review pass; no tests are added or run per user direction.

### Implementer Boundary

Modify only `GameSessionRuntime.java`, this Phase, the E1–E4 index, `gaps.md`, and `career-continuation-owner-inventory.md`.

### Outcome

AC1–AC4 passed static review. Same-cut trusted stamps, complete trade sequence, bidirectional ID/field reconciliation, retained PLAYER relative order, and bounded-eviction checks are enforced; `UNKNOWN` blocks the existing shared-cut gate. Review found and closed one P1 on reversed retained PLAYER order. Production compile recompiled 693 Java source files and returned `BUILD SUCCESS`; final independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3 findings. No tests were added or run. Non-empty/eviction/order-mismatch runtime cases, same-tick eviction, and lock interleavings remain unverified. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC4-LIMIT-R1 — Detached Player LIMIT History Restore

**Status:** `DONE_WITH_RESIDUAL_RISK` (2026-11-24). This child restores only the revision-2 player LIMIT continuation owner into the unpublished target. Parent AC4/AC6, sealing, storage, and playable continuation remain open.

### Goal

Restore source LIMIT events and active metadata into the target's existing pristine owner, preserving its target-owned origin capability, then reconcile target active player LIMIT orders and read back the complete restored state.

### Architecture Decision Reference

[E3B.36L-R AC4 history restore addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-rac4-detached-transaction-and-player-limit-history-restore).

### Dependencies

- The detached target has restored identity/day, participant accounts, OrderBook, and committed player-trade owner.
- The target LIMIT owner is constructor-created, pristine, and has no prepared reservations.
- The source revision-2 continuation came from the existing same-cut four-owner capture; its active-order/trade links were already checked at capture.

### In Scope

- Add a one-use root/child permit bound to the exact source continuation, target model, target OrderBook, and issuing thread. Issue it only after required account, OrderBook, and committed-trade restores.
- Validate trusted Career identity, source generation N to target N+1, `AFTER_MARKET`/1,200-tick stamp, symbol/day/tick, and compatible coverage start.
- Under target lifecycle → `orderBookLock` → OrderBook engine lock, compare the complete active player LIMIT key set plus side, adjusted price, original quantity, LIMIT type, and target player object identity.
- Hydrate the existing target owner with event order, legal sequence holes, both high-waters, active mapping, and coverage. Keep the target origin capability and do not replay or invoke business callbacks.
- Require exact owner and active-order readback. Any mismatch fails closed and the existing factory discards the entire unpublished target.
- Keep source `UNKNOWN`/`INCOMPLETE` classifications unchanged.

### Out of Scope

Transaction Journal/attribution restore and identity sidecar; DTO/revision/schema/public API changes; Career storage, sealing, publication, execution, UI, Legacy, or Sandbox changes; source capture/live writer changes.

### Affected Files

- Implementation: `GameSessionRuntime.java`, `StockMarketModel.java`, `OrderBook.java`, `CareerPlayerLimitOrderHistoryOwner.java`.
- Read-only source contracts: `CareerPlayerLimitOrderContinuationOwnerSnapshot.java`, `CareerPlayerLimitOrderOwnerSnapshot.java`, and `CareerLimitHistoryFourOwnerCaptureCut.java`.
- Progress: this Phase and `docs/architecture/gaps.md`.

### Acceptance Criteria

1. The source/target/thread-bound permit is one-use; a non-pristine target owner or invalid stamp/generation/identity is rejected.
2. Source active LIMIT rows and actual target player LIMIT orders match one-to-one by order ID plus sequence, side, adjusted price, original quantity, LIMIT type, and target player identity.
3. Events, event order, legal sequence holes, intent/event high-waters, active mapping, coverage, and target origin capability are preserved and pass exact readback.
4. Restore emits no order, replay, match, callback, or new sequence. A failure discards the unpublished candidate and leaves the active source untouched; source `UNKNOWN`/`INCOMPLETE` is not upgraded.
5. One production compile and one independent narrow review pass. No tests are added or run under the user's current direction.

### Test Strategy, Risks, and Rollback

Use one production compile and independent narrow review only. Non-empty restore behavior, mismatch/failure injection, permit misuse, and lock interleavings remain dynamically unverified. Remaining quantity must not be confused with original quantity; sequence holes are valid. Rollback removes this detached restore bridge/permit and discards the unpublished target, preserving all source state.

### Open Questions and Implementer Boundary

No gameplay values are pending. If current Order/roster state cannot prove an acceptance criterion, stop without changing the contract. Implement only LIMIT history restore and target order reconciliation; transaction history, seal, activation, storage, and UI remain out of scope.

### Outcome

AC1–AC4 passed source review. The one-use root/child permit now binds the source snapshot, target model, target model's OrderBook, and issuing thread; it is consumed only after the locked target book matches. Career's restricted public getters remain unchanged. The target's constructor-owned origin capability is retained, and exact readback covers events, legal sequence holes, both high-waters, active metadata, and coverage. Production Maven compile forcibly recompiled 693 Java sources and exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no remaining P0–P3 findings; three P1 findings from initial review were fixed and re-reviewed. No tests were added or run. Non-empty restore behavior, permit misuse, mismatch/failure injection, and lock interleavings remain dynamically unverified. Transaction Journal/attribution restore and the parent AC4/AC6 gates remain open.

## E3B.36L-R.AC4-TXN-R1 — Detached Transaction History Restore

**Status:** `DONE_WITH_RESIDUAL_RISK`. This second AC4 child follows LIMIT-R1 and restores only transaction history plus attribution into the unpublished target. It does not complete parent AC4/AC6 or playability.

### Goal and Architecture Decision

Restore the revision-1 transaction snapshot while preserving source `Order` object identity relationships through a private same-cut sidecar. Use the adopted [E3B.36L-R AC4 history restore addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-rac4-detached-transaction-and-player-limit-history-restore), Slice 2.

### Dependencies

- E3B.36L-R.AC4-LIMIT-R1 is complete.
- Target Career identity/day/logical clock, participant accounts, OrderBook, and committed player trades are restored.
- Transaction snapshot and identity sidecar are captured in the same trusted source cut and OrderBook engine-lock admission.

### In Scope

- In transaction-journal FIFO order, group buy/sell `Order` objects with `IdentityHashMap` and retain only immutable group IDs plus proof of `==` linkage to an active source-book object. No source object may escape capture.
- Use source-frame, target, generation, thread, and one-use-bound root/child restore permits.
- Build one target `Order` per source identity group. Reuse the restored target active-book `Order` only when the sidecar proves source identity with an active source-book order. Keep distinct groups separate even when their key and scalar values match.
- Rebind all participant/trader/account references to the target Career fixed roster.
- Add a restore-only `Transaction` factory preserving every captured transaction/order/fill field and timestamp while binding its final clock to the target logical clock. Do not use `Transaction.restoreDetached`.
- Restore TransactionJournal FIFO and attribution insertion order independently, each within its existing 1,000-entry capacity; do not infer a pairing or fabricate attribution.
- Preserve source `UNKNOWN_UNPROVEN`/`INCOMPLETE`; missing required references fail closed and discard the complete unpublished candidate.

### Out of Scope

No LIMIT-R1 redo, public DTO/revision/schema or query changes, Career storage, seal, publication, target execution, UI, Legacy, Sandbox, or playability claim.

### Affected Files and Contracts

Implementation boundary: `GameSessionRuntime.java`, `CareerTransactionHistoryCapturePermit.java`, `StockMarketModel.java`, `OrderBook.java`, `Transaction.java`, `TransactionJournal.java`, `TransactionAttributionIndex.java`, and the required restore-only `Order` seam. Read-only snapshot contract: `CareerTransactionHistoryOwnerSnapshot.java`; retain revision 1. Update this Phase, `gaps.md`, the E1–E4 index, and Career owner inventory.

### Acceptance Criteria

1. Sidecar is from the exact transaction snapshot capture and engine-lock cut; FIFO positions and identity groups are preserved, and active-book aliasing is based only on `==` evidence.
2. Each group creates one target `Order`; only a proven active-book alias reuses a target book `Order`. Distinct source groups remain distinct; all model/account references point to the target roster.
3. The dedicated Transaction factory preserves all captured values and timestamps, uses the target logical clock, and does not call general `restoreDetached`.
4. Journal and attribution are restored in their separate source order and within their own 1,000-entry capacities; no records are inferred or fabricated.
5. Full readback covers transaction/fill/order values, identity groups and active aliases, journal FIFO, attribution order, stamp, and roster. Missing/contradictory references, sidecar, or capacities fail closed and discard the candidate.
6. `UNKNOWN_UNPROVEN`/`INCOMPLETE` remains unchanged. This child does not claim AC4/AC6 or playable continuation complete.

### Test Strategy, Risks, Rollback, and Open Questions

Do not add or run tests; perform one production compile and independent narrow review. Key risks are false alias merges from key/value equality, losing embedded-order aliasing, altering time semantics, or inferring one bounded history from the other. Rollback removes only this sidecar/bridge/permits/factory and discards the candidate. No gameplay values are pending; if same-cut identity proof or target roster rebinding cannot be established, stop without guessing.

### Implementer Boundary

Implement only transaction history, its private identity sidecar, and attribution restore. Do not redo LIMIT-R1 or add seal/storage/execution/UI. After implementation, the candidate remains detached and unavailable until later parent gates pass.

### Outcome

AC1–AC6 passed source review. The private same-cut sidecar retains only identity-group IDs and active-source alias proof; restored transaction orders are rebound to the target roster, and both historical and active order paths receive full readback. Transaction values, fill values/timestamps, target logical clock, journal FIFO, and attribution insertion order are checked independently. Source `UNKNOWN_UNPROVEN`/`INCOMPLETE` classifications remain unchanged. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no unresolved P0–P3 findings; the synthetic MARKET/FOK order rejection (P1) and historical-order readback gap (P2) were fixed and re-reviewed. No tests were added or run. Non-empty MARKET/FOK restore, active aliases versus distinct equal-valued groups, permit misuse, failure injection, lock interleavings, and target-clock follow-on behavior remain dynamically unverified. Parent AC4/AC6, candidate seal, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-PR1 — PlayerResearch Public Evidence to Target Archive Reconciliation

**Status:** `DONE_WITH_RESIDUAL_RISK` (2026-11-25). This child reconciles only public-transition evidence attached to PlayerResearch in the detached target. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

### Goal

Prove that each source-generation public evidence attachment remains attached to the same stable Career hypothesis and attachment position in target generation N+1, and that it resolves to the exact transition actually restored in the target public-intelligence archive.

### Architecture Decision Reference

Use the existing E3B.36L detached restore and same-cut shared-cut requirements, together with the E3B.36I-R rule that preserves source-generation provenance while rebinding only enumerated generation-bearing target state. No new architecture decision is required: this child adds private restore-preview evidence only and changes no storage, ownership boundary, public gameplay query, snapshot revision, or candidate publication rule.

### Dependencies

- E3B.36L-R restores PlayerResearch revision 3 and the complete public-intelligence archive into one unpublished target at generation N+1.
- The source same-cut PlayerResearch public-evidence reconciliation already supplies exact stable Career hypothesis IDs, attachment indexes, and archive identities; `UNKNOWN` remains unresolved.
- The target journal's existing one-use, target-bound detached preview runs after both owners are restored.

### In Scope

- Carry the source hypothesis local ID alongside each private source evidence link so the target workspace view can be joined back to the stable Career hypothesis ID without exposing that ID in a product-facing view.
- Read the target notebook through its existing immutable workspace snapshot and verify generation, revision, tick, hypothesis set, attachment counts/order, and each attachment's N→N+1 generation rebind with all other evidence fields unchanged.
- Extend the target-only journal preview to return only requested confirmed archive transitions, keyed by their stable producer sequence; canonicalize each returned target record through `PlayerResearchNotebook.snapshotSource` and compare it with the actual target attachment.
- Require exact source and target reconciliation before the existing private shared-cut receipt-link gate can pass. Preserve valid `NO_REFERENCES`; preserve `UNKNOWN` and mismatches as gate failures.
- Record the slice in this Phase, the E1–E4 index, `gaps.md`, and the Career continuation owner inventory.

### Out of Scope

- No notebook/journal writer changes, live archive query route, evidence attachment mutation, owner snapshot revision/schema change, Career save/load, target activation, quarantine release, candidate seal, publication, execution, native UI, Legacy, Sandbox, or tests.
- No upgrade of source `UNKNOWN` to `EXACT`, value/time-based identity fallback, or reconstruction of a missing target transition.

### Affected Modules, Files, and Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`
- This Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.
- Internal contract: the existing one-use detached journal preview carries requested target archive rows for private reconciliation; public gameplay APIs and persisted owner contracts remain unchanged.

### Acceptance Criteria

1. Source links join by stable Career hypothesis ID, local target hypothesis ID mapping, attachment index, and stable archive identity/sequence. Duplicate uses of one transition by separate hypotheses are allowed; duplicate hypothesis/attachment keys, missing links, invalid sequences, or unexpected extra target attachments remain unresolved.
2. Target notebook generation is N+1 and its restored revision, tick, hypothesis membership, attachment order, and evidence counts match the source owner. Each target evidence value equals the source evidence with only `sourceGeneration` rebound to N+1.
3. Each target attachment resolves by the source link's stable archive sequence to an actual target-generation archive record. The target notebook's canonical `snapshotSource(record, symbol)` exactly equals that attachment; absent or mismatched records remain unresolved.
4. `NO_REFERENCES` passes only when both source and target contain no public-transition evidence attachments. Any source `UNKNOWN`, target readback mismatch, missing archive record, or extra/missing attachment keeps the shared-cut gate closed.
5. Reconciliation is read-only and target-bound. It adds no live query, mutation, owner writer, snapshot schema, publication, seal, storage, or gameplay path.
6. One production compile and one independent narrow review pass. No tests are added or run per the user's direction.

### Test Strategy and Expected Evidence

Use the production Maven compile and independent narrow review only. Review the exact source-to-target join and `UNKNOWN`/`NO_REFERENCES` behavior, confirm no owner state is mutated, and inspect the scoped Git diff. Runtime populated evidence, missing-row/mismatch injection, permit misuse, and lock interleavings remain explicitly unverified.

### Risks and Rollback

Risks include silently reordering evidence, accidentally joining by local hypothesis ID without retaining its stable Career mapping, or accepting a transition whose sequence exists but payload changed. The implementation must compare the complete canonical evidence snapshot and archive sequence identity. Rollback removes only the target preview readback and the new gate input; it leaves source and target owner state unchanged and detached.

### Open Questions

None. If an exact target attachment or archive record cannot be read from the existing detached owners, keep the result unresolved and do not add a fallback identity rule.

### Implementer Boundary

Implement only this PlayerResearch public-evidence target reconciliation and the listed progress records. Do not alter other AC6 owner links, candidate sealing, storage, execution, or UI.

### Outcome

AC1–AC5 passed source and scope review. The target workspace retains the expected hypothesis-local IDs and evidence ordering; the stable Career ID mapping is anchored by the detached restore constructor, and each public attachment is checked against the requested target-generation archive record through `snapshotSource`. `UNKNOWN`, missing/extra links, and payload mismatches keep the existing shared-cut receipt gate closed; `NO_REFERENCES` passes only for empty source and target lanes. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3 findings. No tests were added or run. Residuals: stable Career IDs are not exposed by the target workspace for an independent direct readback; evidence is static from the restore constructor. Populated evidence, mismatch/failure injection, permit misuse, lock interleavings, and full baseline diff attribution remain unverified. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-T2 — Restored target committed trades to TransactionJournal reconciliation

**Status:** `DONE_WITH_RESIDUAL_RISK`.

### Goal

Reconcile the restored target's committed-player-trade owner with its restored TransactionJournal before detached target construction can continue, using the same bounded-eviction and exact-field rules as AC6-T1.

### Architecture Decision Reference

Use the existing [E3B.36L-R detached restore and AC6 same-cut requirements](../architecture/adr-career-exact-continuation-e3b.md) and AC4 transaction-history restore addendum. This child adds only a target readback gate within the existing restore lock scope; no new architecture decision or owner contract is required.

### Dependencies

- AC6-T1 has already reconciled the source committed-trade and transaction-history owners.
- AC4-TXN-R1 restores TransactionJournal and attribution after the target committed-trade owner has been restored.
- The target remains unpublished and the transaction restore callback holds model lifecycle, model order-book, and OrderBook engine locks.

### In Scope

- Read back the actual target committed-trade owner and restored TransactionJournal after both are installed.
- Require exact owner metadata, complete contiguous committed-trade sequence, unique transaction IDs, and exact shared values: symbol, price, quantity, timestamp, logical tick, and player buyer/seller roles.
- Require every retained PLAYER transaction to resolve to a committed-trade row and preserve strictly increasing producer sequence.
- Accept a missing old committed-trade row only when the journal is full and its trade tick is strictly earlier than the oldest retained journal tick, matching AC6-T1.
- Fail detached restore on any unknown, malformed, duplicate, or mismatched target state.

### Out of Scope

No source capture changes, writer changes, capacity/retention changes, snapshot revision/schema, public API, persistence, activation, seal, execution, UI, or tests.

### Affected Files and Contracts

- Implementation: `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`.
- Progress: this Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.
- Internal contract: target restore succeeds only when the actual restored target owner values reconcile; failure is handled by the existing unpublished-candidate discard path.

### Acceptance Criteria

1. Target owner metadata, sequence, uniqueness, Career identity, symbol, and tick bounds are complete and exact; incomplete or malformed state fails closed.
2. Shared trade IDs match price, quantity, timestamp, simulation tick, and target PLAYER roster identity on both sides.
3. Every retained PLAYER transaction has one matching trade and retained PLAYER rows follow strictly increasing producer sequence.
4. Bounded eviction is accepted only for a full journal and a trade tick strictly before the minimum retained journal tick. Capacity, rows, or classifications are not rewritten.
5. Validation is read-only and runs after exact TransactionJournal/attribution readback under the existing locks. A failure discards the unpublished target and leaves the active source untouched.
6. One production compile and independent narrow review pass. No tests are added or run per the user's direction.

### Test Strategy, Risks, Rollback, and Open Questions

Do not add or run tests. Use one production compile and narrow independent source review. Populated-target mismatch injection, bounded-eviction boundary cases, permit misuse, and lock interleavings remain unverified. Rollback removes only the target reconciliation gate; the existing detached restore sequence and owner contracts remain unchanged. No gameplay values or contract questions are pending.

### Implementer Boundary

Modify only the target restore reconciliation in `StockMarketModel.java` and the four listed progress documents. Do not alter source-side AC6-T1, other restore owners, permits, schemas, candidate publication, storage, or UI.

### Outcome

AC1–AC5 passed static review. After TransactionJournal and attribution readback, the existing restore lock scope reads the actual target committed-trade owner and reconciles owner metadata, full producer sequence, unique transaction IDs, symbol, price, quantity, timestamp, simulation tick, target PLAYER identity, and retained PLAYER order. A missing trade is accepted only when the journal is full and the trade tick is strictly older than the minimum retained tick; any mismatch fails the unpublished restore candidate. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3 findings. No tests were added or run. Residuals: populated mismatch, eviction boundaries, permit misuse, and lock interleavings remain dynamically unverified; the broadly dirty/untracked worktree limits full baseline diff attribution. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-KD1 — Kevin depth-delivery receipts to target quote rows

**Status:** `DONE_WITH_RESIDUAL_RISK`.

### Goal

Reconcile Kevin's delivered `prepare` and Goal-preflight depth receipts from the source-generation 36I tick-input segment against the exact quote/depth rows restored into target generation N+1 before the existing shared-cut receipt gate can pass.

### Architecture Decision Reference

Use the existing E3B.36L-R AC6 same-cut boundary, the E3B.36I-R detached rehydrate mapping, and the adopted E3B.36J.3B.3 / complete consumer-provenance decisions in `docs/architecture/adr-career-exact-continuation-e3b.md`. This slice adds only a private restore-time reconciliation using already restored, quarantined owners; no new architecture decision or data contract is required.

### Dependencies

- The 36I source segment has been restored and compared row-for-row against its target projection.
- The 36J.2 quote/depth and nested query owners have been restored, read back exactly, and remain quarantined.
- The existing source Kevin receipt classifier must be `EXACT` or `NO_DELIVERIES`; `UNKNOWN` remains unresolved.

### In Scope

- Pair each Kevin `prepare` and Goal-preflight receipt to its pass-aligned 36I fact input and verify consumer tick/pass stamp identity.
- For each `DELIVERED` receipt, join by source owner sequence to the target-generation quote/depth projection row proven by the existing owner restore readback.
- Compare source Career/generation/producer identity, sequence, lifecycle tick, best bid/ask, and bid/ask volume against the exact target row.
- Preserve aligned `NOT_REACHED` and `NO_DELIVERIES`; any target mismatch makes the existing private shared-cut receipt gate fail closed without upgrading the source classification.
- Record this child in the Phase, E1–E4 index, architecture gaps, and owner inventory.

### Out of Scope

RetailActor and retail-opportunity delivery receipts; current/prior depth receipt changes; 36J.2 owner/writer changes; public APIs, DTO revisions, persistence, seal, activation, execution, UI, and tests.

### Affected Files and Contracts

- Implementation: `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`.
- Progress: this Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.
- Internal contract: only exact delivered receipt links or a complete aligned no-delivery lane contribute to the existing shared-cut receipt gate; uncertain target correspondence remains false.

### Acceptance Criteria

1. Both delivery families align by input order, consumer tick, and pass stamp; missing, extra, repeated, or malformed rows remain unresolved.
2. Each delivered receipt's source identity and sequence resolve to the exact target N+1 quote row; all delivered bid/ask values and volumes, lifecycle sequence, and tick bound match.
3. Legitimate `NOT_REACHED` rows and source `NO_DELIVERIES` are preserved; `UNKNOWN` is never upgraded.
4. Any missing or mismatched target row keeps the existing receipt gate false. The check reads only restored immutable rows and does not mutate owners or release quarantine.
5. One production compile and independent narrow review pass. No tests are added or run per the user's direction.

### Test Strategy, Risks, Rollback, and Open Questions

Do not add or run tests. Use one production compile and narrow independent source review. Populated receipt mismatch, no-delivery boundary, permit misuse, and lock interleavings remain unverified. If a receipt cannot be joined by its documented source sequence and pass identity, leave the gate false; do not add value- or time-based fallback identity. Rollback removes only this private target-link check and its gate input.

### Implementer Boundary

Modify only Kevin delivery target reconciliation in `GameSessionRuntime.java` and the four listed progress documents. Do not change source receipt writers/classifiers, RetailActor deliveries, 36J.2 owners, or other continuation gates.

### Outcome

AC1–AC4 passed static review. Both Kevin delivery families are paired by tick-input position, consumer tick, and pass stamp; delivered rows resolve by source owner sequence to the immutable target N+1 projection, backed by the preceding exact 36J.2 owner restore readback. Career/source generation/producer identity, row sequence and lifecycle tick, bid/ask values, and both volumes are compared. `NOT_REACHED` and complete `NO_DELIVERIES` remain valid; `UNKNOWN` or mismatch keeps the existing shared-cut receipt gate false. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3 findings. No tests were added or run. Residuals: populated/missing/mismatched receipts, `NO_DELIVERIES`, permit misuse, and lock interleavings remain dynamically unverified; the broadly dirty/untracked worktree limits full baseline diff attribution. Other target-side links and parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-RD1 — Retail depth deliveries to target quote rows

**Status:** `DONE_WITH_RESIDUAL_RISK`.

### Goal

Reconcile RetailActor and RetailOpportunity depth deliveries in the source 36I tick-input segment with their exact sequence-linked rows in the restored target N+1 36J.2 quote/depth projection.

### Architecture Decision Reference

Use the E3B.36L-R AC6 shared-cut boundary, 36I-R source-to-target projection, and adopted E3B.36J.3B consumer-provenance decisions in `docs/architecture/adr-career-exact-continuation-e3b.md`. This adds only a private read-only target-row check after existing owner readback; no new architecture decision or owner contract is required.

### Dependencies

- The 36I source segment and RetailActor/RetailOpportunity delivery rosters have passed their existing exact snapshot validation.
- The 36I N+1 projection has matched its source rows.
- The target 36J.2 quote/depth and query owners have been restored and read back exactly under quarantine.
- Source `RetailActorDepthSourceCoverage` is `EXACT` or `NO_DELIVERIES`; `UNKNOWN` remains unresolved.

### In Scope

- Align every RetailActor delivery to its exact fact-input pass and expected actor roster; compare its actor index.
- Require restored query passes and confirmed fact inputs to map one-to-one by pass stamp and consumer tick; every Actor delivery must belong to that restored query-pass roster.
- Align every RetailOpportunity delivery to its exact pass roster by invocation ordinal, actor index, and consumer kind.
- Resolve each delivery by producer owner sequence to the target N+1 quote row after exact 36J.2 restore readback.
- Compare source Career/generation/producer identity, sequence, lifecycle tick, best bid/ask bit values, and bid/ask volumes.
- Preserve complete `NO_DELIVERIES`; any unknown or mismatched link leaves the existing shared-cut receipt gate false.

### Out of Scope

Kevin `prepare`/Goal-preflight (completed in KD1); source delivery writers/classifiers; 36J.2 owner or query changes; public APIs, snapshot revisions, storage, seal, activation, execution, UI, and tests.

### Affected Files and Contracts

- Implementation: `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`.
- Progress: this Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.
- Internal contract: all source-validated delivery calls must resolve to the same target row sequence and facts; missing, duplicated, unexpected, or unknown links cannot pass the shared-cut gate.

### Acceptance Criteria

1. Every RetailActor delivery matches its pass/input tick and stamp and the already validated actor roster without duplicate `(passStamp, actorIndex)` keys.
2. Every RetailOpportunity delivery matches its pass/input, invocation ordinal, actor index, and consumer kind; each expected call appears exactly once.
3. Every delivery's Career/source generation/producer identity and owner sequence resolve to a target N+1 row with matching lifecycle tick, raw bid/ask bits, and both volume values.
4. Empty delivery lists pass only with the existing `NO_DELIVERIES` classification, no fact/query passes, and no expected delivered calls. `UNKNOWN`, missing, extra, duplicate, or mismatched rows remain unresolved.
5. The target check is read-only, runs after target owner readback, and does not release quarantine or modify source/target state.
6. One production compile and independent narrow review pass. Roster reconciliation uses pass-stamp indexes and linear traversal rather than rescanning all deliveries for each pass. No tests are added or run per the user's direction.

### Test Strategy, Risks, Rollback, and Open Questions

Do not add or run tests. Use one production compile and narrow independent source review. Populated receipt mismatch, missing/duplicate call, `NO_DELIVERIES`, permit misuse, and lock interleavings remain unverified. The existing source-capture roster validator still rescans full receipt lists per pass and may be quadratic for long Careers; that pre-existing path is outside this Phase. Do not infer a call or sequence by matching values or time. Rollback removes only this retail target-link check and its existing shared-cut gate input.

### Implementer Boundary

Modify only RetailActor/RetailOpportunity target reconciliation in `GameSessionRuntime.java` and the four listed progress documents. Do not change Kevin KD1, source writers/classifiers, 36J.2 owners, or other continuation gates.

### Outcome

AC1–AC5 passed independent static review. Fact inputs and restored query passes are required to match one-to-one by pass stamp and consumer tick; each actor delivery must belong to that pass and match its actor roster. Kevin receipts and RetailActor indexes are grouped by pass stamp once, avoiding new repeated full-list scans. RetailOpportunity calls match their expected invocation, actor, and consumer kind. Every delivery resolves by source owner sequence to the exact target N+1 quote row, including raw bid/ask bits and both volumes. `NO_DELIVERIES` is accepted only with no fact/query passes and no expected calls; unknown or mismatched links keep the shared-cut gate false. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`; the two identified P1 findings were fixed and no concrete P0–P3 findings remain. No tests were added or run. Residuals: non-empty mismatch/no-delivery paths, permit misuse, and lock interleavings remain dynamically unverified; the existing source-capture validator still has quadratic roster scans. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-O2 — PlayerResearch OrderEvidence to restored LIMIT owner

**Status:** `DONE_WITH_RESIDUAL_RISK`.

### Goal

Prove every attached Career PlayerResearch OrderEvidence row survives target restore at the same stable hypothesis and attachment position, with its immutable cancellation facts preserved after generation rebinding, and remains linked to the exact LIMIT cancellation event already validated by O1 and restored into the quarantined target.

### Architecture Decision Reference

Use the E3B.36L-R shared-cut boundary and adopted E4.13 OrderEvidence receipt contract in `docs/architecture/adr-career-exact-continuation-e3b.md`. O1 provides exact source receipt-to-LIMIT-event lineage; AC4 LIMIT-R1 restores that owner and performs exact detached-owner readback; PR1 establishes the target hypothesis/local-ID mapping. O2 adds a private read-only target notebook comparison and does not require an architecture decision or owner/API change.

### Dependencies

- O1 source `PlayerOrderEvidenceReferenceStatus` is `EXACT` or `NO_REFERENCES`; `UNKNOWN` remains unresolved.
- PlayerResearch revision 3 is restored into target generation N+1, and the existing immutable workspace snapshot is available.
- The synchronous target LIMIT restore runs before O2. It consumes the permit, restores the owner, and then asserts exact owner readback; O2 runs only after that restore call returns successfully, otherwise the unpublished candidate is discarded. Target remains detached and quarantined.
- PR1 already verifies target hypotheses and public-evidence attachment shape. Existing public/trade/order source links remain required by the shared-cut gate.

### In Scope

- Join source and target hypotheses through the source stable Career hypothesis ID and preserved local hypothesis value; compare OrderEvidence attachment count and index.
- Compare each target order-evidence source snapshot to the source snapshot with only `sourceGeneration` rebased to N+1; compare role and note unchanged and require target evidence identity generation N+1.
- Require the O1 source link at the same stable hypothesis and attachment index to be `EXACT`, resolving the source receipt sequence to its exact `CANCELLED` event; rely on existing LIMIT restore readback to establish the corresponding target event state.
- Preserve valid `NO_REFERENCES` only when source links and every target order-evidence lane are empty. Keep `UNKNOWN` or any missing, extra, duplicated, reordered, or mismatched row unresolved.
- Add the target OrderEvidence result to the existing private shared-cut receipt gate.

### Out of Scope

- Source O1 reconciliation, LIMIT/PlayerResearch owner writers or restore behavior, public APIs, owner/snapshot revisions, receipt schema, public/trade evidence reconciliation, target activation, quarantine release, candidate seal, storage, execution, UI, or tests.
- Exposing the opaque order-evidence ID sequence or adding a new API to read target receipts. The existing detached restore constructor already reissues target IDs with the source sequence; the workspace view exposes target generation and attachment ordering only.

### Affected Files and Contracts

- Implementation: `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`.
- Progress: this Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.
- Internal contract: target order evidence must correspond positionally and by full immutable source facts to an O1-exact cancellation link; the target LIMIT owner must already have passed its existing exact restore readback.

### Acceptance Criteria

1. Before comparison, target PlayerResearch restore has completed and the synchronous LIMIT restore call has returned successfully after its exact owner readback. The consumed flag alone is not treated as proof of readback; comparison is read-only and does not release quarantine.
2. Target hypotheses are unique at generation N+1 and join through the source stable Career identity plus preserved local hypothesis value. Each source hypothesis and target view has the same OrderEvidence count and order.
3. Every source attachment joins exactly once to an O1 `EXACT` link by stable hypothesis ID and attachment index. The target source snapshot equals the source snapshot with only generation N→N+1; role and note remain equal, and target opaque ID generation is N+1. The existing restore constructor preserves its sequence; do not expose that sequence through a new API.
4. `NO_REFERENCES` passes only when source O1 links and all target order-evidence rows are empty. `UNKNOWN`, duplicate/missing/extra links, reorder, wrong generation, or any payload mismatch keeps the shared-cut gate false.
5. Production compile and independent narrow review pass. No tests are added or run per user direction.

### Test Strategy, Risks, Rollback, and Open Questions

Do not add or run tests. Use one production compile and independent narrow source review. Non-empty evidence, missing/extra rows, `NO_REFERENCES`, restore-permit misuse, and lock interleavings remain dynamically unverified. The workspace deliberately hides the opaque evidence ID sequence and target receipt; the existing restore constructor's sequence-preserving reissue is static evidence. Rollback removes only the target comparison and shared-cut gate input.

### Implementer Boundary

Modify only `GameSessionRuntime.java` and the four progress documents listed above. Do not change O1, source/target owner restore contracts, public/trade lanes, quarantine, seal, storage, or UI.

### Outcome

AC1–AC4 passed independent narrow review. Target hypotheses are paired through the source stable Career identity and preserved local ID value; order-evidence attachments match by index/count, O1 exact source link, all cancellation fields after N→N+1 rebinding, role, note, and target ID generation. The synchronous LIMIT restore call consumes its permit, restores the target owner, then performs exact readback; O2 runs only after that call succeeds. `UNKNOWN` and mismatches keep the shared-cut gate false; `NO_REFERENCES` requires empty source links and target lanes. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`; the P2 documentation timing issue was corrected and re-reviewed, leaving no concrete P0–P3 findings. No tests were added or run. Residuals: non-empty evidence, mismatch/empty-reference behavior, permit misuse, and lock interleavings remain dynamically unverified. The target workspace hides the opaque evidence ID sequence and receipt; sequence and stable-ID preservation rely on the existing detached restore construction. The broadly dirty/untracked workspace limits baseline diff attribution. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-TE1 — PlayerResearch TradeEvidence to restored committed-trade owner

**Status:** `DONE_WITH_RESIDUAL_RISK`.

### Goal

Reconcile every source Career PlayerResearch TradeEvidence attachment with its target N+1 notebook row and exact committed-trade lineage before the detached shared-cut receipt gate can pass.

### Architecture Decision Reference

Use the E3B.36L-R AC6 shared-cut boundary and adopted E4.11 trade-evidence source-receipt contract in `docs/architecture/adr-career-exact-continuation-e3b.md`. Existing AC6-T1 proves the source committed-trade owner against its bounded TransactionJournal; AC6-T2 checks the restored target committed-trade owner against the restored TransactionJournal under the existing restore locks. TE1 adds only a private read-only target notebook comparison and requires no owner/API change.

### Dependencies

- Source PlayerResearch TradeEvidence is classified `EXACT` or `NO_REFERENCES`; `UNKNOWN` remains unresolved.
- Source AC6-T1 and target AC6-T2 trade-to-journal reconciliation succeed.
- PlayerResearch has been restored into target generation N+1 and the target workspace snapshot is available.
- The synchronous target TransactionJournal restore call has returned. Its final T2 readback compares the actual restored committed-trade owner with the journal; the consumed permit flag alone is not treated as readback evidence.

### In Scope

- Join target hypotheses by their preserved local hypothesis ID, and use the source stable Career hypothesis ID to key exact source links; compare TradeEvidence count and attachment index.
- Compare each target evidence snapshot to source with only `sourceGeneration` rebased from N to N+1; preserve role and note. Establish retained trade lineage from the exact source link, existing restore-constructor copy/rebind behavior, and AC6-T2's actual target owner readback together. Do not use the workspace view's `sourceCurrentlyRetained` field: this projection supplies no retained-trade rows, and the field represents the bounded player-visible trade window.
- Require every attachment to map exactly once to the source AC6 trade-evidence link at the same stable hypothesis and attachment index. Check source receipt identity and producer sequence against the exact source link established by AC6-T1.
- Preserve `NO_REFERENCES` only when source links and every target TradeEvidence lane are empty. Keep `UNKNOWN` or any missing, extra, duplicate, reordered, or mismatched row unresolved.
- Add target TradeEvidence result to the existing private shared-cut receipt gate.

### Out of Scope

Source receipt writers/classifiers; target committed-trade or TransactionJournal owners and restore behavior; public APIs, DTO/snapshot revisions, evidence receipt accessors, target activation, quarantine release, candidate seal, Career storage, execution, UI, and tests.

### Affected Files and Contracts

- Implementation: `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`.
- Progress: this Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.
- Internal contract: each target TradeEvidence row must match one exact source evidence link and the already restored committed-trade lineage; uncertain correspondence remains false.

### Acceptance Criteria

1. Target workspace generation, notebook revision, source tick, hypothesis cardinality, and unique local hypothesis mapping match the source cut. Source stable Career IDs key the link roster; the target workspace does not expose those IDs for direct readback, so their preservation remains supported by the existing detached restore construction.
2. Every source attachment matches one exact source link by stable hypothesis and attachment index; source receipt Career/generation/producer/sequence matches the linked source identity.
3. Target evidence equals the complete source payload after N→N+1 generation rebinding; role/note remain unchanged. The exact source link and existing restore constructors provide source-row copy and receipt generation/sequence rebinding evidence; AC6-T2 reads back the actual target committed-trade owner and checks it against TransactionJournal. T2 alone is not treated as source-row equality proof because bounded journal eviction is allowed. The workspace does not expose the target receipt for independent readback.
4. `NO_REFERENCES` passes only when source links and all target TradeEvidence lanes are empty. `UNKNOWN`, duplicate/missing/extra links, reorder, wrong generation, or payload mismatch keeps the shared-cut gate false.
5. The target comparison is read-only and runs only after the synchronous TransactionJournal restore returns from its exact T2 owner readback; it does not release quarantine.
6. One production compile and independent narrow review pass. No tests are added or run per the user's direction.

### Test Strategy, Risks, Rollback, and Open Questions

Do not add or run tests. Use one production compile and narrow independent source review. Populated evidence mismatch, empty-reference behavior, permit misuse, and lock interleavings remain dynamically unverified. The workspace snapshot intentionally receives no retained trade rows, so its `sourceCurrentlyRetained` flag cannot prove target retention; that field also reflects only the bounded player-visible trade window. The target stable Career hypothesis ID and trade-evidence receipt are not exposed; stable/local identity and receipt generation/sequence rebinding rely on existing restore construction. For the trade row itself, exact source lineage, constructor copy behavior, and T2 target owner readback are combined evidence; T2's journal comparison permits expected bounded eviction and does not alone prove source-row equality. Rollback removes only this private target comparison and its shared-cut gate input.

### Implementer Boundary

Modify only the target TradeEvidence reconciliation and the four listed progress documents. Do not change O1/T1/T2, source receipt writers, owner contracts, restore permits, public APIs, storage, seal, activation, or UI.

### Outcome

AC1–AC5 passed independent narrow review. Target attachments join through unique source local hypothesis identity and stable-ID-keyed exact links; all evidence fields match after only N→N+1 generation rebinding, with role/note preserved. The workspace's bounded-window `sourceCurrentlyRetained` flag is not used. Target trade-row evidence combines exact source lineage, existing detached restore copy/rebind behavior, and T2 actual target owner readback; T2's bounded TransactionJournal comparison is not treated as standalone source-row equality proof. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`; the P1 retained-window gate defect and P2 documentation overstatement were corrected and re-reviewed, leaving no concrete P0–P3 findings. No tests were added or run. Residuals: populated/mismatched evidence, `NO_REFERENCES`, permit misuse, and lock interleavings remain dynamically unverified; target stable Career ID and evidence receipt are not directly exposed by the workspace. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.AC6-L1C1 — L1 quote and last-volume receipts to target fact-provider cache

**Status:** `DONE_WITH_RESIDUAL_RISK`.

### Goal

Join the latest exact 36I L1 quote and last-trade-volume receipts to the restored target public-intelligence fact-provider cache before the detached shared-cut gate can pass.

### Architecture Decision Reference

Use the adopted E3B.36L-R / E3B.34-S private target-preview boundary and 36I-R source/projection mapping in `docs/architecture/adr-career-exact-continuation-e3b.md`. Extend only the existing permit-bound read-only `DetachedCareerInferencePreview`; no general query/capture route or new owner contract is authorized.

### Dependencies

- Source 36I `L1FactQuoteSourceCoverage` and `L1FactLastTradeVolumeSourceCoverage` are both exact.
- The immutable source-generation 36I input segment and N+1 target projection have passed existing row-for-row projection readback.
- The public-intelligence journal has been restored to target N+1 and the synchronous target-only preview under its one-use permit is available.

### In Scope

- Copy the restored target fact-provider's terminal cached tick/frame, quote source name and raw current/previous price bits, and raw last-trade-volume value into the existing detached preview without mutable aliases.
- Compare those cache values against only the latest source 36I fact input and its exact L1 quote/volume receipts: consumer tick, full frame, quote source, raw price bits, raw volume, and frame last-trade volume.
- Require the result in the existing private shared-cut receipt gate; any missing or mismatched value remains false.
- Record this child in the Phase, E1–E4 index, architecture gaps, and owner inventory.

### Out of Scope

Per-history-row target stock-state reconstruction; source receipt writers/classifiers; live provider capture; source or target owner schemas/revisions; general public capture/query APIs; target execution, publication, storage, seal, UI, and tests.

### Affected Files and Contracts

- Implementation: `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java` and `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`.
- Progress: this Phase, `PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.
- Internal contract: the preview exposes only an immutable copy of terminal cache values through the existing restore permit boundary; historical receipts remain source/projection evidence and are not claimed to match target state individually.

### Acceptance Criteria

1. The source fact-input list is nonempty, and its terminal input/receipts remain `EXACT`, same-Career/source-generation, same consumer tick, pass stamp, and producer identity under the existing source classifier.
2. Target cached tick and complete immutable frame equal the terminal source input; quote source name and raw price bits equal the latest quote receipt; cached raw last-trade-volume and frame last-trade-volume equal the latest volume receipt's raw/normalized facts.
3. Comparisons use exact string/value and raw-bit equality; no floating-point tolerance, inferred receipt, or adjacent-tick fallback is used. A missing cache or any mismatch keeps the shared-cut gate false.
4. The preview copy is immutable and produced only inside the existing one-use target-bound preview. Do not expose a general owner snapshot, invoke live capture/replay/tick, mutate the provider, or release quarantine. Earlier history receipts remain covered only by existing 36I source validation and 36I-R projection readback.
5. One production compile and independent narrow review pass. No tests are added or run per the user's direction.

### Test Strategy, Risks, Rollback, and Open Questions

Do not add or run tests. Use one production compile and narrow independent source review. Nonempty cache mismatch, missing cache, permit misuse, and lock interleavings remain dynamically unverified. The cache readback proves only terminal target state; it does not establish a target Stock state for every historical source receipt. Keep the existing preview permit-purpose and quarantine boundary. Rollback removes only the copied cache fields, target comparison, and shared-cut gate input.

### Implementer Boundary

Modify only the target-bound public-intelligence preview copy, its private shared-cut comparer/gate, and the four listed progress documents. Do not change source capture/classification, live provider behavior, general APIs, owner schemas, storage, seal, target execution, or UI.

### Outcome

AC1–AC4 passed independent narrow review. The target-only preview now returns an immutable copy of provider cache tick/frame, quote source snapshot, and raw last-trade-volume. After exact 36I projection readback, L1C1 compares the terminal source input and exact receipts with target generation, tick, complete frame, quote name/raw price bits, raw volume, and normalized frame volume; mismatches remain false in the shared-cut gate. Historical receipts remain covered by source classification and projection readback only. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`; its readback-order P2 was closed by moving the comparison after projection validation, leaving no concrete P0–P3 findings. No tests were added or run. Residuals: missing/mismatched cache, permit misuse, and lock interleavings remain dynamically unverified; this does not establish per-history-row target Stock state. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## E3B.36L-R.SPEED-1 — Detached Career scheduler period restoration

**Status:** `DONE_WITH_RESIDUAL_RISK`.

Career `simulationSpeed` already carries the adopted wall-clock pacing choice. For `NORMAL`, `FAST`, and `TURBO`, the detached restore now applies that enum's exact `periodMillis` to the target model and includes it in the owner readback. No snapshot revision or schema change is needed. For `PAUSED`, the target retains its constructor period because it cannot tick while paused; the next non-paused speed command writes that selected enum's period before scheduling. This preserves the adopted speed behavior without capturing an inactive prior period.

The restore remains under the existing model lifecycle lock and one-use permit. It does not start a scheduler, publish the target, release quarantine, or alter the active source. `mvn -q -DskipTests compile` passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no concrete P0–P3. No tests were added or run per user direction; runtime period readback, publish, and resume remain unverified and unavailable in this Phase.
