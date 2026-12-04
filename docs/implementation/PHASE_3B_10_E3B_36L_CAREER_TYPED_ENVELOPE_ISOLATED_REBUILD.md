# Phase 3B.10 E3B.36L — Career Typed Envelope and Isolated Rebuild

## Status

`IN_PROGRESS_WITH_GATES`. The prerequisite [E3B.36L-R detached restore seam Phase](PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md) constructs the private detached owner graph and has its diagnostic-seal child. The owner-codec set and exact 37-owner manifest are complete. The outer Career envelope is revision 2; all 37 slots dispatch through typed codecs with canonical byte readback, slot 36 carries revision-2 transaction identity evidence, and decoded values are installed as detached restore input. The private capture and target-builder methods still have no production caller, so the combined capture→envelope→rebuild route has not executed and Career save/load is unavailable. Prior per-owner codec/restore slices and the source-free bootstrap metadata slice passed independent narrow review; the latter returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. Transaction identity groups are now installed from decoded evidence after same-cut exact value comparison; Lao Wang Belief preserves the actual view keys and full engine continuation. MarketAnalytics capacity/value, aggregate, target-preflight, candle/signal checks and Kevin cadence/support profile, deadline, proposal, and tactical-cache preflight remain independently reviewed with no P0-P3. The 17-slot actor order-age, Black Shark Belief, Lao Wang Belief, Black Shark/Yongsheng tactical-cache, RetailStrategyConfig, PersonalAI, Retail Core, Retail BotStrategy, Kevin named-actor misread, Public Market Activity, Public Activity History, quote/depth and nested Query History, public-intelligence tick-input history, root public-intelligence owner, Institutional core, player LIMIT continuation, TransactionHistory, four-slot NamedAgent runtime, Lao Wang support, player named-actor inference, PlayerResearch revision-3, and G-06 anonymous activity codecs passed narrow review with no P0-P3 findings. NoiseTrader, Kevin strategy-mode, cadence/support, and RiskRecovery decoded-value restores also passed review. No save/load or playable continuation is available.

## Goal

Convert one trusted Career 36K same-cut raw candidate into a fixed-revision typed envelope, round-trip it through a bounded in-memory codec, and reconstruct an isolated AFTER_MARKET candidate without changing the active root.

## In Scope

- Fixed Career envelope schema and exact owner manifest derived from one 36K capture cut.
- Pure in-memory codec with strict owner/revision/size validation.
- Same-cut validation for PlayerResearch evidence references, including revision 3 and E4.13 OrderEvidence.
- Private detached restore authority for confirmed AFTER_MARKET only.
- Exact field/order/RNG/allocator comparison across encode/decode/rebuild, allowing only explicit rebinding of generation-bound identities.
- Targeted integration evidence using a Career trade and research evidence attachment.

## Out of Scope

- Filesystem, repository, slot, formal save/load, capability changes, or publish authority.
- Starting the scheduler, executing a tick/order/transaction, or claiming next-tick equivalence/playable restore.
- CLOSE_PENDING or in-flight close recovery, retention summarization, News/Event activation, UI, V1/V2 changes, or Legacy/Sandbox changes.

## Architecture Decision Reference

- [E3B exact-continuation ADR, Addendum E3B.36L](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-career-typed-envelope-and-isolated-rebuild).
- [E3A Career capture and durability gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md).
- [E3C.2 Windows candidate](PHASE_3B_10_E3C_2_WINDOWS_BYTE_BACKEND_CANDIDATE.md).
- [Career owner inventory](../architecture/career-continuation-owner-inventory.md).

## Dependencies

- E3A no-I/O/fail-closed capture boundary.
- E3B.36K.1–.13 same-cut candidate and E4.13 PlayerResearch owner revision 3.
- Career root at confirmed AFTER_MARKET, with no pending/frozen/IN_DOUBT state.

## Affected Modules / Files / Contracts

- GameSessionRuntime.java: private 36K capture seam and detached candidate construction authority.
- New Career envelope, codec, validator, and isolated builder types under persistence/career/.
- Targeted persistence tests for round-trip identity and active-root isolation.
- This Phase, E3B ADR, E1–E4 index, owner inventory, and gaps.md.

## Acceptance Criteria

1. The envelope is created only from one trusted same-cut 36K candidate at AFTER_MARKET. Required owners match a fixed allowlisted manifest exactly; missing, duplicate, unsupported revision, pending, frozen, IN_DOUBT, incomplete required reference, or unknown required evidence rejects.
2. Every included owner has an explicit type and revision. Captured values, nullability, collection order, raw RNG streams, order/account state, close state, stable identities, and all PlayerResearch lanes are preserved.
3. The codec rejects unknown envelope versions, missing/duplicate required owners, malformed payloads, invalid lengths, encoded content above 128 MiB, and decoded content above 256 MiB. No V1/V2 projection may stand in for the Career envelope.
4. Public/trade evidence links retain their lane-specific E3B.36K classifications. Non-empty order-evidence attachments must resolve one-to-one against the same-cut E3B.3 cancelled LIMIT event by receipt, event sequence, day, and full projection; no attachment is dropped to make reconstruction pass.
5. The private builder creates a detached, non-published AFTER_MARKET candidate. CareerId and stable research/fact/source identities remain unchanged; only enumerated generation-bound handles are rebound to a new generation. Research revision 3, all three evidence lanes, nextHypothesisId, nextOrderEvidenceAttachmentId, and stable allocators remain exact.
6. The round-trip comparison reports exact raw-owner/reference equality under the explicit old-to-new generation mapping. It does not execute a tick, transaction, or callback and does not claim next-tick equivalence.
7. Any validation/build failure leaves the active root, accounts, OrderBook, research, RNG, and generation unchanged. The detached candidate remains inaccessible and has no scheduler, I/O, callback, or publish authority.
8. CareerStorageCapability remains UNSUPPORTED; E3C.2, close checkpoints, 30-day capacity evidence, and strict durability remain open.

## Test Strategy / Expected Evidence

- One focused integration case: create real Career trade and research evidence, capture at confirmed AFTER_MARKET, encode/decode, rebuild detached candidate, compare all required fields and references, and confirm active-root identity/state was not changed.
- Production compile and narrow independent source review; no broad suite or UI launch.
- Evidence records owner/revision manifest, size limits, explicit generation mapping, order-evidence source resolution, round-trip comparison, and fail-closed boundary.

## Risks

- A new owner field or allocator omitted from the fixed envelope can make a reconstructed candidate diverge. Unknown required data must reject.
- Generation rebinding can invalidate evidence operations if stable identity and ephemeral command identity are conflated.
- A detached object graph must not alias mutable state from the active root.
- Passing this Phase does not prove production persistence, disk durability, or playable continuation after a tick.

## Rollback

Remove the new private envelope, codec, validator, and builder. Discard isolated candidates. Preserve all active state, owner writers, existing saves, and CareerStorageCapability.UNSUPPORTED.

## E3B.36L.CODEC-ID-1 — Identity/day owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK` as an internal owner-codec slice; production compile passed and independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3; parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 binary schema for Career identity/day state: owner identity/revision, Career ID and generation, phase/tick stamp, logical clock and zone, trading state, admission receipt allocator, simulation speed, completed-close summary, and pacing intent.
- The decoder bounds encoded size and string lengths, rejects unknown schema/enums, malformed UTF-8, truncated/trailing bytes, and delegates semantic validation to the existing snapshot constructors.
- The existing permit-guarded `StockMarketModel` restore bridge now round-trips the same-cut identity/day snapshot through this package-private codec before owner mutation; the source object, permit identity, and target readback contract remain unchanged.
- This only codes one required owner. No generic object serialization, filesystem I/O, public restore API, or Career capability change is introduced. The remaining owners and full envelope stay unavailable until they have explicit codecs and the fixed manifest is complete.
- **Verification:** production compile and independent source re-review passed. No tests added or run per the user's instruction to keep verification narrow. Exact malformed-input and runtime restore cases remain dynamically unverified.

## E3B.36L.CODEC-NEWS-1 — Disabled Event/News policy owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile passed and independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a package-private revision-1 codec for the fixed disabled Event/News policy owner, including Career identity/generation/day/phase/tick stamp, producer identity, policy key/revision, and both disabled capability states.
- The decoder bounds payload/text lengths, rejects unknown schemas/enums, malformed UTF-8, truncated/trailing bytes, and rejects any owner metadata that differs from the fixed disabled policy.
- The existing permit-guarded `StockMarketModel.restoreCareerEventNewsPolicy` bridge round-trips and compares the exact owner before consuming its one-use restore permit. It adds no public API or enabled Event/News behavior.
- **Verification:** production compile and independent source re-review passed. No tests or native harness run; malformed-input runtime paths remain unverified.

## E3B.36L.CODEC-CLOSE-1 — Daily close-summary history binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile passed and independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, with no new concrete P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit bounded revision-1 schema for owner identity, Career identity, coverage-start stamp, coverage, sequence high-waters, and ordered close entries including before/after stamps and summary values. A bounded output buffer rejects each write before it would cross 32 MiB.
- The decoder limits payload and entry count from remaining bytes, rejects invalid enum/UTF-8/boolean values, truncated/trailing data, and relies on existing stamp/entry/summary constructors plus restore validation for domain consistency.
- Detached restore round-trips and compares the captured source history before rebasing the decoded copy from source generation N to target N+1. The original snapshot remains bound to the root-issued restore permit.
- **Verification:** production compile and independent source re-review passed after adding the write-time cap. No tests run; malformed-input, capacity-boundary, and non-empty runtime restore remain dynamically unverified. The 32 MiB limit bounds encoded bytes; `toByteArray()` still copies the capped buffer, so it is not a total heap bound.

## E3B.36L.CODEC-RNG-1 — Fixed Career RNG registry binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile passed and independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, with no new concrete P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 codec for the fixed 69-stream registry, preserving stream order, stream and algorithm IDs/versions, raw 48-bit LCG state, Gaussian cache/value, draw counts, and the Career/generation/day/phase/tick capture stamp.
- The decoder requires exactly the revision-1 stream count, applies each `RngStreamState` constructor and `CareerRngOwnerSnapshot.validateCareerV1`, and rejects unsupported schema, malformed text/enum/boolean, invalid row data, truncation, or trailing bytes.
- The existing permit-guarded `StockMarketModel.restoreCareerRngOwner` bridge round-trips and compares the source before consuming the one-use permit, then restores/readbacks only the decoded copy.
- **Verification:** production compile and independent source re-review passed. No tests run; RNG runtime/failure paths remain dynamically unverified.

## E3B.36L.CODEC-ACCOUNTS-1 — Fixed Career participant account owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent Terra Max review passed, with the initial P2 audit-semantic finding closed and no unresolved P0/P1. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 schema for the fixed 37-account roster, stable participant/account identities, balances, retained audit rows, sequence high-water, retained start/count, and truncation state.
- The bounded codec preserves the ordered audit chain and only admits source failure reasons; it rejects unsupported identity/schema, malformed UTF-8/enums/booleans, invalid lengths, truncation/trailing bytes, excess roster/audit/payload size, success/failure metadata conflicts, operation/reason mismatches, impossible successful balance/holding deltas, and failed mutations that alter account state.
- The existing permit-guarded `StockMarketModel.restoreCareerParticipantAccounts` bridge round-trips and compares the owner before consuming its one-use permit, then restores the decoded account copies while the original snapshot remains permit-bound.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed after the audit-semantic fixes. No tests were added or run. Malformed-input and non-empty detached restore behavior remain dynamically unverified.

## E3B.36L.CODEC-ORDERBOOK-1 — Active Career OrderBook owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent Terra Max re-review passed. The initial P2 for inconsistent active status/remaining quantity was closed; no unresolved P0–P3 remain. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 binary schema for the source capture stamp, matching mode, slippage setting, order sequence high-water, ordered buy/sell price levels, and FIFO working-order values including stable participant ID, status, quantity, timestamps, logical placement tick, and simulation flag.
- The codec enforces the adopted 128 MiB encoded and 256 MiB decoded-content gates, rejects malformed UTF-8/enums/booleans/counts, truncation/trailing bytes and unsupported owner identity, and reconstructs through the existing snapshot validation for level ordering, order IDs/sequences, active LIMIT state, and tick bounds.
- The existing permit-guarded `StockMarketModel.restoreCareerOrderBookOwner` bridge round-trips and compares the owner and verifies reservations against the same-cut account snapshot before consuming the root permit. The root permit remains bound to the original snapshots; restored Orders and the internal book permit use the decoded copy.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` and independent narrow re-review passed after the P2 fix. No tests were added or run. Non-empty detached book restore and malformed-input paths remain dynamically unverified.

## E3B.36L.CODEC-PLAYER-TRADES-1 — Committed player-trade history binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile passed and independent narrow review found no P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 schema for trusted owner identity/coverage, Career capture stamp, ordered player-trade entries, producer sequence high-water, transaction ID, symbol, player side flags, price/quantity, wall-clock timestamp, and simulation tick.
- The decoder enforces the adopted 128 MiB encoded and 256 MiB decoded-content gates, strict UTF-8/enums/booleans/counts, exact sequence continuity, same-symbol/tick bounds, and rejects truncation/trailing bytes or unsupported owner metadata.
- The existing permit-guarded `StockMarketModel.restoreCareerCommittedPlayerTradeHistoryOwner` bridge round-trips and compares the source before consuming the root-issued permit; the permit remains bound to the original snapshot, while the detached history owner restores from the decoded copy.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. No tests were added or run. Non-empty detached history restore and malformed-input paths remain dynamically unverified.

## E3B.36L.CODEC-TRANSACTION-HISTORY-1 — Retained journal and attribution decoded restore

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 schema for owner metadata, capture stamp, journal/attribution capacities, FIFO transaction rows, full scalar transaction values, detached buy/sell order projections and stable participant references, ordered fills, and ordered optional attribution IDs.
- The decoder applies the adopted 128 MiB encoded and 256 MiB decoded-content limits, 16 KiB strict UTF-8 text fields, bounded row/fill counts, raw IEEE-754 bits, strict booleans/enums/nullability, and rejects malformed, truncated, trailing, or unsupported payloads.
- The restore bridge byte-compares source and decoded values before binding the captured immutable identity-group proof to the decoded snapshot. The root permit stays bound to the original source snapshot; the target journal, Orders, fills, and attribution are rebuilt from decoded values and read back.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`. No tests were added or run; non-empty restore and malformed-input behavior remain dynamically unverified.

## E3B.36L.CODEC-MAIN-FORCE-1 — Main Force decision owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile passed and independent narrow review found no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for Career capture/participant identity and every `DecisionState` / `DecisionParameters` field, including phase timing, order-management limits, risk weights, limit-pricing values, counters, locks, and raw double bits.
- The bounded decoder uses the adopted 128 MiB encoded and 256 MiB decoded-content caps, strict UTF-8/enums/booleans, and existing immutable owner constructors. The permit remains bound to the original snapshot, but the target actor is restored from the byte-decoded decision state after exact source/decoded encoding equality.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. No tests were added or run; dynamic malformed-input and detached restore behavior remain unverified.

## E3B.36L.CODEC-STOCK-QUOTE-1 — Current stock quote owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile passed and independent narrow review found no actionable P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for owner/capture metadata, stable symbol, current/previous price, market volume, and last-trade volume. The decoder applies the strict UTF-8, enum, size, owner metadata, finite price, positive-price, and nonnegative-volume checks already defined by the owner snapshot.
- The quote/analytics restore permit still consumes the original paired snapshots. After exact round-trip encoding equality, the isolated target restores and reads back the decoded quote snapshot and volume.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. No tests were added or run; malformed-input and detached restore behavior remain dynamically unverified.

## E3B.36L.CODEC-MARKET-ANALYTICS-1 — Market analyzer and indicator owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent re-review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for all MarketAnalyzer histories/accumulators, TechnicalIndicatorsCalculator histories/EMA/MACD/KDJ settings and raw values, current-tick indicator availability/value/source ticks, last-known indicators, and CandlePatternTracker current bucket, signal, and closed candles.
- The decoder uses the adopted 128 MiB encoded and 256 MiB decoded-content limits, strict UTF-8/enums/booleans, bounded history/candle counts, and raw double bits. Analyzer restore now checks configured history capacities and nonnegative volumes; candle restore checks closed-candle bounds/values and signal ranges before readback.
- The joint quote/analytics permit remains bound to the original source snapshots. After exact round-trip byte equality, the target restores and reads back the decoded analytics values alongside the decoded quote.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. Independent re-review confirmed the owner-value checks and paired target preflight close the reported P2s, with no unresolved P0-P3. No tests were added or run; malformed-input and detached restore behavior remain dynamically unverified.

## E3B.36L.CODEC-MARKET-MAKER-1 — Fixed Market Maker decision owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile passed and independent narrow review found no P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for Career identity and exactly five ordered participant/account slots. Each slot preserves time step, trend/mean values, placement state, last-order time, all pricing/weight/threshold parameters, and order cooldown using raw double bits.
- The decoder rejects unsupported owner metadata, invalid slot count/order/role/account IDs, malformed UTF-8/enums/booleans, size overflow, truncation, and trailing data. Existing `MarketBehavior` restore validation checks actor bindings and decision parameter compatibility.
- The Market Maker permit consumes the original source snapshot; after exact round-trip encoding equality, all five detached actors restore and read back the decoded decision states.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. No tests were added or run; malformed-input, populated restore, and lock behavior remain dynamically unverified. Independent review found no P0-P3.

## E3B.36L.CODEC-NOISE-TRADER-1 — Fixed NoiseTrader decision owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for model configuration and all eight ordered NoiseTrader participant/account slots, preserving optional signal-quality/adaptive/trading config presence and every actor decision cache field.
- Restore consumes the original permit snapshots while writing/readback-checking decoded model and actor states.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. No tests were added or run; malformed-input and detached restore behavior remain dynamically unverified.

## E3B.36L.CODEC-KEVIN-STRATEGY-MODE-1 — Single-actor strategy-mode binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for Kevin's Career/capture stamp, actor/participant identity, model/coordinator strategy modes, and migration flag, using strict UTF-8/enums/booleans and bounded payloads.
- Restore consumes the original root permit while applying and reading back the decoded mode values.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. No tests were added or run; malformed-input and detached restore behavior remain dynamically unverified.

## E3B.36L.CODEC-KEVIN-CADENCE-SUPPORT-1 — Kevin cadence and tactical support owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for model cadence profile, source-evaluation counters and gates, optional proposal/intent history, optional tactical decision, and the Career capture stamp.
- Root permit consumption remains bound to the original snapshot. Before that permit is consumed, validation checks model/policy profile parity, capture-relative deadlines, evaluation and proposal timestamps, constructor-valid order intents and proposal semantics, and canonical tactical values. The coordinator restore path uses the decoded owner state.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed. Independent narrow review found no unresolved P0-P3. No tests were added or run; malformed-input and detached restore behavior remain dynamically unverified.

## E3B.36L.CODEC-KEVIN-RISK-RECOVERY-1 — Kevin RiskRecovery owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded explicit revision-1 schema for Kevin's single shared RiskRecoveryPolicy owner. The model restore bridge round-trips and compares the detached state, checks the fixed Career policy configuration before consuming the original root permit, and applies the decoded policy state through the existing coordinator restore permit.
- No tests were added or run. This owner codec does not close the all-owner manifest, cross-owner reconciliation, envelope, persistence, or playable continuation gates.

## E3B.36L.CODEC-ACTOR-ORDER-AGE-1 — Fixed 17-slot actor order-age owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit bounded revision-1 schema for the fixed Main Force, Player, and fifteen RetailInvestor order-age maps. Actor-slot order and identity are fixed; order IDs are encoded in canonical sorted order with duplicate rejection and aggregate entry/byte budgets.
- The model restore bridge round-trips and compares before consuming the original root permit. It computes all seventeen clock-relative age maps from decoded timestamps before permit consumption, then writes and reads back the decoded values.
- **Verification:** Forced production compile passed; independent narrow review found no unresolved P0-P3. No tests were added or run. The owner codec does not close the all-owner manifest, cross-owner reconciliation, envelope, persistence, or playable continuation gates.

## E3B.36L.CODEC-NAMED-INSTITUTIONAL-TACTICAL-1 — Black Shark/Yongsheng tactical cache binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded explicit revision-1 schema for the fixed Black Shark and Yongsheng tactical caches, preserving every `InstitutionalDecision` field and raw double bits. The decoder rejects invalid booleans, enums, lengths, trailing data, noncanonical decision values, and cache/tick mismatches.
- The restore bridge round-trips and compares before consuming the original root permit, then writes the decoded cache states through the existing named tactical adapters.
- **Verification:** Forced production compile passed; independent narrow review found no unresolved P0-P3. No tests were added or run. The owner codec does not close the all-owner manifest, cross-owner reconciliation, envelope, persistence, or playable continuation gates.

## E3B.36L.CODEC-RETAIL-STRATEGY-CONFIG-1 — Model RetailStrategyConfig binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for the complete model-level retail strategy configuration and activity settings using strict UTF-8/enums, raw double bits, owner metadata, and the Career capture stamp.
- Restore round-trips and compares before target validation, performs canonical config/activity checks before consuming the original root permit, then writes and reads back the decoded configuration.
- **Verification:** Forced production compile passed; independent narrow review found no unresolved P0-P3. No tests were added or run. The owner codec does not close the all-owner manifest, cross-owner reconciliation, envelope, persistence, or playable continuation gates.

## E3B.36L.CODEC-KEVIN-MISREAD-1 — Kevin named-actor misread binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for the trusted Kevin owner stamp, lazy-uninitialized state, and complete initialized accumulator, including ordered evidence points, watermarks, source/decay ticks, availability, and latest evaluation.
- The decoder enforces fixed owner metadata, AFTER_MARKET/1200 capture, list and byte caps, strict UTF-8/enums/booleans, and rejects malformed/trailing input. The detached restore bridge round-trips and byte-compares before permit use, rebuilds and installs from the decoded copy, and keeps the root permit bound to the original snapshot.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review found no P0-P3. No tests were added or run per user direction; dynamic malformed-input and non-empty restore cases remain unverified. This owner does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-PUBLIC-ACTIVITY-1 — Bounded Public Market Activity journal binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 codec for the 256-event Career activity journal, including source stamp, owner metadata, ordered scalar events, raw price bits, sequence/drop watermarks, and tick coverage metadata.
- The model restore bridge round-trips and compares before root permit consumption; it keeps the permit bound to the original snapshot and passes the decoded copy to the OrderBook child restore permit and journal.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review found no P0-P3. No tests were added or run per user direction; malformed-input and non-empty detached journal restore paths remain unverified. This owner does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-INSTITUTIONAL-CORE-1 — Seven-actor Institutional core binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a fixed revision-1 schema for the seven Institutional participant slots, preserving account/participant/type bindings, cooldown, status, cadence-transfer flag, and ordered first-seen order ages. The aggregate order-age limit reuses the adopted 200,000-entry bound.
- Restore round-trips and compares before preflight, validates all seven decoded slots against the target actor/account roster, consumes the root permit using the original snapshot, then installs and reads back the decoded actor states.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review found no P0-P3. No tests were added or run per user direction; malformed-input, populated restore, and failure-after-permit paths remain unverified. The owner does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-RETAIL-CORE-1 — Fifteen-actor Retail decision-core binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for all 26 `ActorState` fields across the fixed 15 RetailInvestor slots, including nullable stop/take prices, raw double bits, full bot-order tick maps, actor/account identity, and the Career capture stamp. Map keys are canonically sorted; strict UTF-8, duplicate-key rejection, a 200,000 aggregate map-entry cap, 16 MiB encoded and 32 MiB decoded budgets, and malformed/trailing payload rejection are enforced.
- Restore round-trips and byte-compares before consuming the root permit. The original snapshot remains root-permit-bound; target roster preflight and decoded-state install/readback use the decoded copy.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review found no P0-P3. No tests were added or run per user direction. Malformed-input and populated detached restore remain dynamically unverified. The owner does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-RETAIL-BOT-STRATEGY-1 — Fifteen-slot Retail strategy continuation binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review returned `PASS_WITH_RESIDUAL`, with the initial P2 for unknown enum values closed. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for each paired strategy's personality, config and activity values, 32-sample signal window, 20 ordered regime/arm bandit cells, previous choice, equity/inventory observations, cooldown and risk-pause state. Nullable arm/regime values and all raw double bits, including NaN payloads, are preserved; enum names are validated during codec round-trip.
- Restore validates the decoded 15-slot roster and prepares every target strategy state before consuming the root permit. The root permit remains bound to the original snapshot; the coordinator child permit and strategy readbacks use the decoded snapshot/state.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed after the enum-validation fix; independent review found no remaining P0-P3. No tests were added or run per user direction. Malformed-input and populated detached restore remain dynamically unverified. This owner does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-PERSONAL-AI-1 — PLAYER:1 PersonalAI owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 Career PersonalAI schema for player average cost, nullable take-profit price, fixed PLAYER:1/ACCOUNT:PLAYER:1 identity, and the complete inherited RetailInvestor actor state. The nested actor state uses its explicit CRC1 revision-1 schema rather than a second field mapping; raw double bits and nullability are preserved.
- Restore round-trips and byte-compares before consuming the root permit. The external permit remains bound to the original snapshot; the decoded snapshot and nested Retail state are used for target preflight, install, and actor readback.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review found no P0-P3. No tests were added or run per user direction. Malformed-input and populated detached restore remain dynamically unverified. This owner does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-PLAYER-LIMIT-1 — Player LIMIT continuation binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 schema for the existing revision-2 LIMIT continuation snapshot, preserving capture identity, lifecycle events in source order, legal sequence holes, high-waters, rejection/cancellation attribution, raw price bits, and active-order metadata. It uses the adopted 128 MiB encoded and 256 MiB decoded budgets without adding an event-count retention cap.
- Restore round-trips and byte-compares before target mutation, keeps the root permit bound to the original snapshot, and uses the decoded copy for active-book reconciliation, owner installation, and readback.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. No tests were added or run per user direction; malformed-input, non-empty restore, and failure paths remain dynamically unverified. This codec does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-NAMED-AGENT-RUNTIME-1 — Four-slot NamedAgent Goal runtime binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit schema for the existing revision-2 owner and all four fixed actor slots. It preserves current Goal, progress, ordered history, sequence/high-water fields, decision-cycle count, goal-aware path, and exact capture stamp. Existing Goal history capacity is retained; no additional history cap is introduced.
- Restore round-trips and byte-compares the decoded snapshot before permit consumption, keeps the root restore permit bound to the original owner plus account snapshot, then installs and reads back the decoded states.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. No tests were added or run per user direction; populated detached restore remains dynamically unverified. This codec does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-LAOWANG-SUPPORT-1 — Lao Wang support continuation binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit schema for the existing revision-1 support owner, including all counters, source-evaluation watermark, and nullable decision, execution, account, open-order, and Goal-progress observations. Nested Goal, Tactical/Risk assessments, proposal/intent, execution results, and account snapshot values are encoded as typed fields; no live writer or runtime behavior changes.
- Restore round-trips and byte-compares before permit consumption, keeps the root permit bound to the original snapshot, and installs the decoded continuation values.
- **Verification:** `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=false" compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P3. No tests were added or run per user direction; populated restore and malformed-input paths remain dynamically unverified. This codec does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-BLACK-SHARK-BELIEF-1 — Black Shark Belief continuation binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0-P2. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit revision-1 schema for the fixed disabled Belief owner. It preserves the capture identity and owner metadata, runtime modes/bounds/ticks, ordered last Evidence and execution queues, sorted processed-News IDs, BeliefView map keys and each snapshot key independently, and the full ActorBeliefEngine continuation including policies, beliefs, contributor order, and raw double bits. Encoding uses strict UTF-8, enum and boolean validation, rejects trailing data, and enforces the adopted 128 MiB encoded / 256 MiB decoded budgets.
- Restore round-trips and byte-compares before consuming authority. The root and runtime permits remain bound to the original source snapshot and RuntimeState; the decoded RuntimeState is installed and read back by the runtime. `lastView`, engine continuation, and their tick fields remain separate owner values; validation does not reconstruct or equate them.
- **Verification:** `mvn -q -DskipTests compile` passed after the final codec change. No tests were added or run per user direction. Populated restore and malformed-input paths remain dynamically unverified. Diagnostics continuation remains explicitly excluded by E3B.26; this codec does not close the envelope, storage, or playable-continuation gates.

## E3B.36L.CODEC-LAO-WANG-BELIEF-1 — Lao Wang Belief continuation binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a revision-1 schema for Lao Wang's fixed disabled Belief owner. It preserves model/wrapper modes and latches, diagnostic capacity, ticks/counters, actual BeliefView map keys and snapshot keys, ordered execution queues/trace/last Evidence, and complete ActorBeliefEngine policies and continuation values. Encoding uses strict UTF-8, enum/boolean validation, raw double bits, trailing-data rejection, and 128 MiB encoded / 256 MiB decoded budgets.
- Restore round-trips and byte-compares before root permit consumption, keeps the permit bound to the original snapshot, and passes decoded state into the existing runtime validator/install/readback path.
- **Verification:** `mvn -q -DskipTests compile` passed. No tests were added or run per user direction. Populated restore and malformed-input paths remain dynamically unverified; owner coverage remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`.

## Open Questions / Stop Conditions

- The 36K raw candidate remains private to GameSessionRuntime and its `RawOwnerSnapshot` payloads remain in-process objects. Only typed owner codecs may cross the future envelope boundary; the raw candidate is not exported.
- The detached restore seam and publication prohibition are already defined and implemented under 36L-R. The remaining blocker is an explicit bounded schema/decoder for every required owner plus envelope-level manifest and shared-reference validation.
- Stop if any required 36K owner cannot be mapped to an explicit typed schema, if an order-evidence receipt cannot resolve exactly, or if the only restore seam mutates/publishes the active root.
- Stop before adding a tick, scheduler, persistence API, publish authority, or close checkpoint; each requires a separate Architecture Decision and Phase.

## Implementer Boundary

Implement only the private typed envelope, pure codec, required same-cut cross-reference validator, and AFTER_MARKET detached rebuild. Do not change live owner writers, active runtime semantics, public APIs, Career capability, V1/V2, other modes, News, Collapse, or UI.

## E3B.36L.CODEC-PLAYER-NAMED-ACTOR-INFERENCE-1 — Player E0-8 inference owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for the trusted player inference capture stamp and raw accumulator continuation: ordered point key/value entries, duplicate-count watermarks, source/support/rising ticks, availability, latest evaluation, and ordered evidence. The 256 KiB encoded cap, 1 MiB decoded budget, 720 raw-point limit (120-tick window × six activity types), 64 public-evidence limit, strict UTF-8/enums/booleans, and trailing-byte rejection are enforced. The separate bounds fix the initial review finding where a valid raw accumulator above 64 entries was rejected; the live writer reaches at most 360 entries, and the codec retains headroom.
- Restore round-trips before permit use; the one-use permit stays bound to the original source snapshot and accepts a decoded snapshot only after exact encoded-value comparison. Target install and readback use decoded values and rebind only the accumulator generation.
- **Verification:** production compile and independent narrow review passed; no P0–P3 remain. No tests were added or run; malformed payload and populated restore remain dynamically unverified. This codec does not close the typed envelope, complete owner manifest/reconciliation, storage, or playable-continuation gates.

## E3B.36L.CODEC-PLAYER-RESEARCH-1 — Revision-3 PlayerResearch owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds an explicit bounded revision-1 schema for PlayerResearch revision 3: hypothesis order and allocator state, stable Career hypothesis IDs, public evidence, committed-trade evidence including optional source receipts, and cancelled-LIMIT order evidence including receipt and notebook-issued evidence IDs. Raw finite double bits and list ordering are preserved; decode validates constructor and notebook bounds.
- Detached restore round-trips before owner mutation, keeps the root permit bound to the original snapshot, and permits one decoded snapshot binding only after exact encoded-value equality. The target rebuild and readback use decoded state while rebinding generation-scoped hypothesis/evidence handles; the stable Career identity sequence remains source-stable.
- **Verification:** production compile and independent narrow review passed with no concrete P0–P3. No tests were added or run. Non-empty restore, malformed payload, evidence-link mismatch, permit misuse, and lock interleavings remain dynamically unverified; the in-scope Java files are untracked, so baseline Git diff attribution is unavailable. This does not close the typed envelope, shared-reference reconciliation, storage, or playable-continuation gates.

## E3B.36L.CODEC-G06-ANONYMOUS-ACTIVITY-1 — Career G-06 owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; forced production compile and independent narrow review passed with no unresolved P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for the complete revision-2 G-06 owner: capture stamp, config, clocks/high-waters, ordered side/candidate/evidence state, raw event price bits, attention-weight map iteration order, and every accepted consumed-frame observation. The 128 MiB encoded/256 MiB decoded budget supports multi-day Career history; the observation-row bound derives from decoded allocation budget rather than a one-day tick count.
- Restore keeps root/model permits bound to the original snapshot. After exact encoded-value equality, both permit layers bind the decoded snapshot once; the existing runtime installs and reads back decoded values without observing, recalculating, or consuming effects.
- **Verification:** forced production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with the observation-cap and decoded-permit binding P1 findings fixed and re-reviewed. No tests were added or run. Populated restore, malformed payload, permit misuse, thread/lock behavior, and source-link mismatch remain dynamically unverified. This codec does not close the typed envelope, shared-reference reconciliation, Career storage, or playable-continuation gates.

## E3B.36L.CODEC-36J1-ACTIVITY-HISTORY-1 — Public activity history owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0–P2. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for the complete 36J.1 activity-history snapshot, preserving ordered events, lifecycle stamps, raw event price bits, source/capture metadata, and legal empty prefixes. Encoder-side admission uses the decoder's decoded-budget accounting for fixed text and every record's enum text, with a 1 KiB margin; output remains bounded at 128 MiB and decoded state at 256 MiB.
- Restore round-trips and compares exact encoded values before using the original snapshot permit; the quarantined target owner is created from the decoded snapshot and read back before attachment. Empty-history lifecycle stamps cannot precede their install baseline.
- **Verification:** production compile passed. Independent narrow re-review confirmed encoder/decoder capacity symmetry and found no P0–P2. No tests were added or run. Populated restore, malformed input, permit misuse, runtime lock interleavings, and source-link mismatch remain dynamically unverified. This does not close the typed envelope, cross-owner reconciliation, Career storage, or playable-continuation gates.

## E3B.36L.CODEC-36J2-QUOTE-DEPTH-QUERY-1 — Quote/depth owner and nested query binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0–P2. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds explicit revision-1 schemas for the revision-2 quote/depth history and its nested revision-4 query history. It preserves ordered passes, consumers, query results and returned order inputs; quote facts, top-five depth, activity links, lifecycle stamps, raw floating-point bits and the nested query boundary are retained.
- The encoder enforces one 128 MiB encoded / 256 MiB decoded budget across the quote/depth owner and nested query. Restore verifies exact encoded values while permits stay bound to original snapshots, constructs both quarantined owners from the decoded pair, performs both readbacks, then attaches them together under the existing engine lock.
- **Verification:** production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL` with no concrete P0–P2. No tests were added or run. Malformed payload, populated runtime restore, permit misuse, failure injection, and lock interleavings remain dynamically unverified. This does not complete the typed envelope, cross-owner reconciliation, Career storage, or playable continuation.

## E3B.36L.CODEC-36I-TICK-INPUT-1 — Public-intelligence tick-input history binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; production compile and independent narrow review passed with no unresolved P0–P3. Parent Phase remains `IN_PROGRESS_WITH_GATES`.
- Adds a bounded revision-1 schema for the revision-9 tick-input owner: all three ordered input streams, stream metadata/prevented-pass stamps, public market fact and anonymous inference frames, source receipts, Kevin/Retail depth deliveries, and per-pass Retail opportunity call rosters. Nested public fact/candle/depth/trade/event data and inference activity values are encoded explicitly; doubles retain raw bits. Strict UTF-8, enum/boolean, trailing-data, row/text, 128 MiB encoded, and 256 MiB decoded-budget checks fail closed.
- Restore round-trips and compares exact encoded values while the one-use permit remains bound to the original source snapshot. It copies decoded rows into the detached N+1 projection, performs the complete projection-row readback before consuming the permit or installing the root aggregate, and retains the later shared-cut readback as a second gate. No observation, producer, consumer, or simulation tick is replayed.
- **Verification:** final `mvn -q -DskipTests compile` passed; independent review's pre-install readback P2 was fixed and re-reviewed closed. No tests were added or run. Malformed payload, populated restore, permit misuse, failure injection, and concurrency interleavings remain dynamically unverified. Combined typed payload dispatch/restore-input is recorded in the latest 36L phase entry; the production caller, shared-reference reconciliation, Career storage, and playable continuation remain open.

## E3B.36L.CODEC-PUBLIC-INTEL-ROOT-1 — Root public-intelligence owner binary round-trip

- **Status:** `DONE_WITH_RESIDUAL_RISK`; implementation follows the adopted [E3B.36L-R detached restore ADR](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-career-detached-restore) and does not reopen its overall decision.
- **Goal/In scope:** Add a revision-1 bounded codec for `CareerPublicIntelligenceOwnerSnapshot` revision 7. Pure decode produces fixed typed values/reference IDs without source authority. A model.core restore-only bridge, gated by a one-use child permit, materializes source-owned immutable handles from the same-cut generation-N 36J.2 source rows and validated receipts.
- **Out of scope:** Public `CareerCurrentQuoteDepthSource.exact()` factory, tick replay, arbitrary callbacks, source generation rebinding to N+1, quarantine release, active-root sharing, filesystem storage, or playable continuation claims.
- **Dependencies/affected contracts:** Existing Career detached root and journal restore permits; generation-N `CareerOrderBookQuoteDepthHistorySnapshot`; `CareerCurrentQuoteDepthSource`; `PublicMarketFactProvider` alias graph; `SimulationOwnedPublicIntelligenceJournal` restore/readback.
- **Acceptance:** Preserve all revision-7 owner fields/order/raw bits. Encode source identity through a local identity-based reference table that distinguishes shared instances, distinct instances, `UNKNOWN`, and `null`; reject invalid IDs. For every `EXACT`, prove Career/generation/producer/sequence and complete facts/retail depth against the same-cut 36J.2 source row, and reconcile existing receipts without manufacturing missing receipts. Keep source handles at generation N. The typed bridge must bind source envelope, target model/journal, CareerId, N→N+1, AFTER_MARKET/RESTORING state, and issuing thread. Complete decoded-value readback before consuming permits or installing the aggregate; failure discards the detached candidate.
- **Verification/evidence:** One `mvn -q -DskipTests compile` and independent narrow review; no tests under current user direction. Record malformed payload, populated restore, permit misuse, failure injection, and concurrency behavior as unverified unless later requested.
- **Outcome/evidence:** Revision-1 codec now round-trips every revision-7 field, including root journal, L1/L2, provider, transition archive, receipts, raw double bits, and identity-based source references. The source-free decode is materialized only through the one-use runtime child permit and model.core bridge; EXACT is checked against same-cut generation-N 36J.2 rows with existing receipts, while UNKNOWN/null and alias identity are retained. Full encoded-value readback completes before permit consumption and detached journal restore. Production `mvn -q -DskipTests compile` passed; independent `gpt-6.1-terra` max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3.
- **Risk/rollback/open question:** Required unresolved sources keep the parent gate closed; existing UNKNOWN remains UNKNOWN. Rollback removes only this codec/bridge/permit slice and discards the detached candidate; active root and existing save formats remain unchanged. Malformed payload, populated restore, permit misuse, failure injection, lock interleavings, Legacy/Sandbox parity, and source/receipt mismatch cases remain dynamically unverified. Parent envelope/manifest reconciliation, Career storage, and playable continuation remain open.
- **Implementer boundary:** persistence/application-intelligence codec owns value encoding; model.core bridge owns EXACT materialization from the trusted source-N quote/depth owner. Only GameSessionRuntime issues authority. Neither component may mint publication or execution authority.

## E3B.36L.ENVELOPE-FRAME-1 — Fixed manifest and bounded envelope framing

- **Status:** `DONE_WITH_RESIDUAL_RISK`; the parent Phase remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** Added a fixed revision-2 envelope frame with the exact 37-owner manifest from the 8-owner cut, 3 activity/history owners, and 26 additional owners. The raw candidate validates that manifest before continuing construction. All slots use revision 1 except transaction-history slot 36, which uses revision 2 to carry order identity evidence; the frame binds an AFTER_MARKET capture stamp and source-unverified bootstrap metadata, and grants no restore authority.
- **Codec bounds:** Strict UTF-8, exact owner order/count, positive payload sizes, unsupported revision rejection, trailing-data rejection, 128 MiB encoded cap, and 256 MiB decoded budget.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no P0/P1; the stale inventory wording was corrected and re-reviewed closed. No tests were added or run. All 37 payloads dispatch to typed codecs and install decoded restore inputs, including transaction-order identity evidence. The raw-capture method and detached-target builder still have no production caller, and source-free bootstrap evidence, complete cross-owner reconciliation, Career storage, and playable continuation remain open.

## E3B.36L-R.TXN-IDENTITY-EVIDENCE-1 — Versioned transaction-order identity payload

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** Preserves the outer revision-1 envelope and exact 37-owner manifest. Slot 36 uses codec revision 2 to carry the revision-1 transaction owner bytes, transaction FIFO buy/sell identity groups, group count, and sorted active OrderBook group IDs. Decode rejects malformed/non-dense/non-canonical groups and slot-36 revision 1.
- **Restore input:** After canonical payload and exact source-sidecar value comparison, the raw candidate installs the decoded transaction snapshot and constructs a fresh private sidecar from decoded evidence. Existing source-bound transaction restore permits and target OrderBook reconciliation remain unchanged.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0/P1. No tests were added or run. Malformed/non-empty runtime payloads, permit misuse, failure injection, and lock/thread interleavings remain dynamically unverified; maximum-payload heap peak is unmeasured. No capture/target caller, storage, execution, publication, or playable route was enabled.

## E3B.36L-R.BYTES-BOOTSTRAP-METADATA-1 — Bytes-decoded bootstrap metadata

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** Outer envelope revision 2 retains the 37-slot manifest and per-slot revisions, and adds the actual signed random seed, tick-zero bootstrap stamp, and EventFacts route capture state. Trusted Career creation records the input seed through the private origin capability. Same-root installation compares the decoded metadata to the original trusted capture before installing owner DTOs.
- **Trust boundary:** Decoded metadata is value-only and does not prove historical `TRUSTED_FACTORY` origin. The Career raw-frame trusted constructor, live-origin checks, and source-bound permits are unchanged. No bytes-only restore authority, candidate caller, storage, or publish route exists.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed. Independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. No tests were added or run. Metadata mismatch, malformed metadata, permit misuse, and source-free restore behavior remain dynamically unverified.

## E3B.36L-R.BYTES-TWO-OWNER-RESTORE-1 — Bytes-decoded identity/day and RNG restore

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Scope:** A private bytes-only path decodes/canonicalizes all 37 owners, then creates an isolated target solely to restore identity/day and RNG and immediately destroys it. No other owner, caller, seal, execution, storage, or publish route is authorized.
- **Hard gate:** E4.12 Collapse outcome and model/account ended latches are not in the 37-owner envelope. Missing fields are unknown. Before future Career publication, require trusted proof of a non-terminal source or complete terminal-state persistence and restore.
- **Evidence/residual:** Production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. No tests were added or run. Dynamic malformed/non-empty restore, failure cleanup, permit misuse and thread/lock interleavings remain unverified; Career persistence and playable continuation remain unavailable.

## E3B.36L-R.TERMINAL-SECTION-1 — Root-owned terminal section

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** Outer envelope revision 3 adds a versioned root-owned `OPEN` / `COLLAPSED` terminal section. The exact 37-owner manifest and order, all owner revisions, and slot-36 revision 2 remain unchanged. Revision 2 is rejected and is never inferred to mean `OPEN`.
- **Capture boundary:** Same-cut capture checks the root's committed Collapse outcome against the model and account gameplay-ended latches under the established root → model → account lock order. Any mismatch fails closed; a collapsed outcome must match the Career identity, source generation, day, and simulation tick.
- **Evidence/residual:** Production compile passed. Independent Terra Max review returned `PASS_WITH_P2`; the sole P2 was stale status documentation and has been synchronized. No tests were added or run. Dynamic OPEN/COLLAPSED round-trip and contradictory-state behavior remain unverified. No other owners, storage, candidate publication, or playable restart are enabled.

## E3B.36L-R.BYTES-QUOTE-ANALYTICS-RESTORE-1 — Bytes quote and analytics pair

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** The bytes-decoded cut now validates slot 14 model analytics and slot 15 stock quote against each other and the envelope stamp. A private one-use paired scope reuses the existing public quote/analytics permit and model restore contract.
- **Order and boundary:** Restore order is identity/day → quote/analytics pair → RNG. RNG issuance requires the paired model state readback. Source-bound active-root/source-snapshot checks, owner schemas, and public method signatures remain unchanged; terminal bytes are not installed.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0/P1; the P2 stale Phase status was corrected and closed by docs-only re-review. No tests were added or run. Dynamic payload, wrong-thread/target, failure cleanup, and lock interleavings remain unverified. No other owner, storage, candidate return, publish, or playable restart is enabled.

## E3B.36L-R.BYTES-ACCOUNTS-ORDERBOOK-RESTORE-1 — Accounts and OrderBook

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** The source-free revision-3 cut now validates zero-based slots 5 (37 participant accounts/ledgers) and 6 (OrderBook) against the shared `AFTER_MARKET` stamp before target creation. It rejects any frozen cash/shares or working orders. The private authority restores accounts after RNG, requires account readback before OrderBook, and uses the existing joint account/book reservation validation and model restore methods.
- **Boundary:** Public signatures, source-bound ACTIVE-root checks, lock order, wire, and owner revisions are unchanged. The candidate remains private and is always discarded; terminal bytes/latches are not installed.
- **Evidence/residual:** Production compile passed. Independent narrow source review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. No tests were added or run. The files are untracked, so baseline diff attribution was unavailable. Malformed/non-empty DTO execution, wrong-thread/target, partial-account failure, cleanup failure, and lock interleavings remain dynamically unverified. Other 31 owners, complete cross-owner reconciliation, trust proof, storage, publication, and playable restart remain open.

## E3B.36L-R.BYTES-BOUNDED-36J1-RESTORE-1 — Bounded activity and public activity history

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** The canonical bytes cut now restores slot 13 bounded activity after OrderBook readback, establishes and reads back the slot-8 source-N/target-N+1 projection, and then restores/reads back the quarantined mutable slot-8 owner. Slot 9 remains cross-check-only.
- **Preserved boundary:** Existing same-cut high-water, baseline, prefix, and complete event-value checks remain required. Source-bound `ACTIVE` checks and public contracts are unchanged; the bytes route creates no trusted raw frame or source-bound permit. The candidate remains `RESTORING` and is destroyed on every outcome.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Permit/thread misuse, mismatched payloads, quarantine bypass, cleanup failures, and lock interleavings remain dynamically unverified. `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable.
- **Remaining:** Slot 9 mutable quote/depth/query, other owner restoration, terminal latch restore, complete cross-owner/receipt reconciliation, source trust, strict Career storage, publication, and playable restart remain open.

## E3B.36L-R.BYTES-36J2-RESTORE-1 — Quote/depth and nested query

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** Slot 9 now has a private N→N+1 projection and paired mutable quote/depth plus nested-query restore. The exact nested DTO object is retained, and the pair is read back before joint attach under the existing lifecycle → order-book → engine lock sequence.
- **Boundary:** Byte-sourced quote/activity coverage stays `UNKNOWN`; no query/event replay, trusted raw frame, public API, wire, or lock-order change. Slot 8/9 mutable owners remain quarantined; the candidate is always discarded.
- **Evidence/residual:** Production compile passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Baseline-only/empty-query cases, nested mismatch, permit misuse, lock interleavings, and cleanup failure remain unverified. The runtime source is untracked, so baseline diff attribution is unavailable.
- **Remaining:** Other 37-owner restores, full 36I/pass/receipt reconciliation, terminal latch installation, trusted source proof, strict Career storage, publication, and playable restart remain open.

## E3B.36L-R.BYTES-COMMITTED-PLAYER-TRADE-RESTORE-1 — Slot 4 committed player trades

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** The canonical bytes cut now decodes slot 4 `PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY` and restores it after the complete slot-9 paired quote/depth/query readback. A one-use private child binds the exact decoded DTO, thread, target, and N→N+1 generation. Existing model/owner checks and ordered full-value/sequence readback are reused; no trade replay or slot-7/36 identity inference occurs.
- **Boundary:** Existing source-bound ACTIVE-root and exact-snapshot checks, public signatures, revision-3 envelope/37-slot manifest, quarantine, `UNKNOWN` quote/activity coverage, and lock order remain in place. The candidate is destroyed and cannot execute or publish; Career storage remains `UNSUPPORTED`.
- **Evidence/residual:** Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3. No tests were added or run. Empty-history runtime, malformed/cut mismatch, overflow, permit/thread misuse, partial restore, cleanup failure, and lock interleavings remain dynamically unverified. The runtime source is untracked, preventing baseline diff attribution.
- **Remaining:** Slot 7/36 reconciliation, other owners and root histories, full shared-cut/36I receipts, historical source trust, terminal-state continuation, durable Career storage, publication, and playable restart remain open.

## E3B.36L-R.BYTES-PLAYER-LIMIT-RESTORE-1 — Slot 7 player LIMIT history

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** The bytes route decodes slot 7 from the same canonical cut, restores it after required slot 4 readback, and cross-checks each LIMIT FILL against the referenced committed trade by sequence, symbol, quantity, and player side. Existing model/OrderBook/owner restore performs full target readback; legal event-sequence holes and self-trade BUY/SELL rows remain supported.
- **Boundary:** Source-bound ACTIVE-root and exact-snapshot conditions remain present; public permit/model signatures, schema, lock order, quarantine, and slot-9 `UNKNOWN` remain. The untracked runtime file prevents baseline diff attribution. No slot-36 restoration, replay, storage, or publication was added.
- **Evidence/residual:** Production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Malformed/cut mismatch, empty/non-empty event prefixes, FILL mismatch, permit misuse, partial restore, cleanup failure, and lock interleavings remain dynamically unverified.
- **Remaining:** Bytes slot-36 restore is now complete, but byte alias assertions do not prove original source-object identity. Other owners, full shared-cut/36I reconciliation, trusted source proof, terminal continuation, durable storage, publication, and playable restart remain open.

## E3B.36L-R.BYTES-TRANSACTION-HISTORY-RESTORE-1 — Slot 36 transaction history

- **Status:** `DONE_WITH_RESIDUAL_RISK`; parent 36L remains `IN_PROGRESS_WITH_GATES`.
- **Implementation:** Slot 36 revision-2 payload now restores after slot 7 readback. Repeated vector group IDs remain legal target alias assertions; active-book groups must be empty for the AFTER_MARKET cut. Transactions rebind to target roster/clock, and journal FIFO plus attribution insertion order are read back independently. Existing slot-4 trade reconciliation remains in the model path.
- **Boundary:** Bytes alias assertions do not establish source Java object identity or trusted provenance. The candidate stays private, quarantined, and destroyed. Source-bound permit APIs/checks and wire revisions remain unchanged.
- **Evidence/residual:** Production compile passed before and after the performance fix. Independent narrow review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3; a P2 caused by repeated full-owner encoding during group lookup was fixed and re-reviewed. No tests were added or run. Large-payload performance, malformed payloads, permit misuse, partial restore, cleanup failure, and lock interleavings remain dynamically unverified. The runtime file is untracked, so full baseline diff attribution is unavailable.
- **Remaining:** Other owners, complete shared-cut/source trust, terminal latches, E3C durability, formal storage, publication, and playable restart remain open.
