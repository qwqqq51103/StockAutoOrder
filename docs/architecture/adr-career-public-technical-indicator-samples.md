# ADR — Career public MACD/K indicator samples

## Status

Reopened and amended on 2026-11-13. The generation-bound current-tick sample remains adopted; the user-approved getter amendment supersedes only the prior direct Career scalar-getter compatibility wording. A separate implementation amendment follows the calculator's exact three-element output contract for malformed Career results. Valid three-element results retain the existing NPC cache values, cadence, and decisions; malformed Career shapes now fail independently per indicator, so that exceptional path can continue where it previously threw or accepted the wrong shape. Neither amendment adds a trading-intelligence signal or expands the UI.

## Context

Career's public market information includes technical indicators, and the desktop information design lists MACD and KDJ as player-selectable indicators. The current formal typed projection contains SMA, weighted average price, volatility, RSI, and recent trend, but omits MACD histogram and the model's K value. The model already computes these two values for NPC decision snapshots.

The existing `lastMacdHist` and `lastK` caches are last-known values. `notifyListenersOfUpdates()` updates each cache only when that calculation returns a non-null result, so a later failed calculation can leave an older value in the cache. `TechnicalIndicatorsCalculator.updatePriceData()` also returns without accepting an invalid price. Exposing the cache as a fresh current value would therefore present stale data as current.

## Current-state evidence

- GDD §7 lists technical indicators among Career-visible public market facts: `docs/gdd/09-next-phase-gameplay-plan.md:125-130`.
- GDD §8 lists MACD and KDJ among optional player-selected indicators: `docs/gdd/08-desktop-ui-ux-information-architecture.md:400-419`.
- Phase 3B.1 excludes adding more RSI/MACD/KDJ *intelligence signals* to its first batch; it does not prohibit displaying the market-derived indicator values: `docs/design/PHASE_3B_PLAYER_MARKET_INTELLIGENCE.md:275-288`.
- The model computes and retains the last values in its admitted tick update: `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java:4096-4134`.
- Invalid prices are ignored by the indicator calculator: `StockMainAction/src/main/java/StockMainAction/controller/TechnicalIndicatorsCalculator.java:150-152`.
- The current detached `PublicMarketIndicatorsFacts` and formal market-summary records do not contain MACD/K values: `StockMainAction/src/main/java/StockMainAction/model/intelligence/PublicMarketIndicatorsFacts.java:4-9` and `StockMainAction/src/main/java/StockMainAction/persistence/session/FormalTradingSnapshotProjector.java:59-68`.
- Career NPC snapshot producers already consume these values. Main Force also uses them in sizing decisions. Preserve their existing cache/update behavior for valid three-element calculator outputs; Career malformed result shapes follow the narrow corrective amendment below.

## Constraints

- Public values must be detached immutable facts with explicit availability and source logical tick. Each indicator is available independently.
- `AVAILABLE` requires a finite result, a finite positive stock-price sample accepted during the current admitted indicator calculation tick, successful calculation with the calculator's exact declared three-element result shape, and a `sourceTick` equal to the captured current logical tick. MACD is `[line, signal, histogram]`; KDJ is `[K, D, J]`. A malformed result shape makes only its corresponding Career sample `UNAVAILABLE`, preserves that NPC last-known cache, and must not prevent the other indicator from being published independently. A three-element result with a non-finite target is also unavailable; this shape amendment does not change the existing NPC cache handling for such a result. The source tick identifies when the indicator used the stock price and recent high/low inputs; it is not a trade tick and does not assert that a trade occurred.
- `UNAVAILABLE` carries no usable old value or source tick. Do not substitute a prior cache value.
- The new Career query must validate the expected generation and capture generation, current logical tick, status, value, and source tick atomically under the existing root-to-model lifecycle lock order. It returns no live model, analyzer, calculator, owner, or continuation state.
- Preserve last-known cache values and NPC decision inputs for valid three-element results. For malformed Career result shapes, use the independent fail-closed handling recorded below. The Career direct public-getter response is governed by the approved addendum below; the generation-bound public query reads only freshness metadata. Legacy/Sandbox getter behavior remains unchanged.
- `K` is the existing simplified K/RSV value. Do not describe this pair as a complete MACD or KDJ chart contract.
- Keep `PublicMarketIndicatorsFacts`, `FormalTradingViewSnapshot.MarketSummary`, V1/V2 save wire, and Legacy/Sandbox behavior unchanged.
- Career save/load remains fail closed until E3A/E3B/E3C completion. E3A must inventory the new sample metadata and its admitted-tick mutation path now; E3B defines its exact continuation DTO. A future trusted Career restore must preserve captured sample value, availability, and source tick or fail closed if provenance is missing. Do not silently clear a valid restored sample. Legacy data without trustworthy sample provenance is unavailable.

## Decision

1. Add a dedicated immutable Career indicator-sample query for MACD histogram and K. Each indicator carries an independent status; an available sample carries a finite value and source logical tick, while an unavailable sample carries neither. The enclosing result carries the active Career generation and current logical tick.
2. Track sample metadata at the existing admitted tick calculation site. Immediately after a Career tick advances its logical tick, reset both public samples to `UNAVAILABLE` before any work that could abort before indicator calculation. The price sample must be finite and positive before it can be accepted by `updatePriceData`; the corresponding calculation must succeed, return the exact declared three-element shape, and provide a finite target value. A failed, skipped, malformed, or invalid-price calculation publishes `UNAVAILABLE` for only that indicator at capture, without substituting its prior NPC cache value or preventing the other indicator from publishing. Capture also fails closed to `UNAVAILABLE` if a stored source tick does not match the captured current tick.
3. Expose the typed query through `GameSessionRuntime` with expected-generation validation. Capture generation, current logical tick, status, value, and source tick inside the same root-to-model lifecycle critical section. Do not add it to the general model getter surface, `PublicMarketIndicatorsFacts`, or the formal market-summary record in this slice.
4. Preserve NPC last-known values and decision inputs for valid three-element results. Malformed Career shapes follow the independent fail-closed amendment below. General/Legacy/Sandbox keep the scalar getters; direct Career getter calls follow the approved denial addendum. The new player query reads only the public sample metadata and never invokes indicator calculation.
5. Register the new sample metadata and its admitted-tick mutation path in the E3A owner inventory in this slice. E3B must add its exact continuation DTO before Career persistence is enabled; trusted restore preserves valid metadata or fails closed when provenance is missing.

## Alternatives

- **Expose the existing cache directly:** rejected because it can contain a prior tick's value after a skipped or failed calculation and has no source tick.
- **Expand the existing public/formal records:** deferred. It would change record shape, constructor compatibility, equality, and existing query semantics. A separate query provides explicit freshness and generation.
- **Recalculate when the query is called:** rejected because the query must be read-only and publish provenance from the existing admitted calculation tick; an on-demand sample would not be that tick's recorded sample. Calling `updatePriceData()` from a query would also add history outside the admitted tick path.
- **Hide the values from Career:** rejected because the GDD already includes public technical indicators and specifically allows optional MACD/KDJ display.

## Trade-offs

The separate query avoids changing Legacy/Sandbox record shapes and lets the caller distinguish unavailable from an old value. It captures its own generation/tick atomically. If a consumer separately reads a formal snapshot, matching generation and tick does not prove that both values represent the same market cut: transactions can occur during a logical tick after the indicator calculation. `sourceTick` means calculation tick, not trade tick, and `AVAILABLE` does not claim to include later same-tick trades. A coherent combined snapshot needs a separate versioned/atomic contract. Only the MACD histogram and the existing K value are covered; this is not a full chart series or complete indicator panel.

## Migration and compatibility

- Add per-indicator sample metadata updated only from the existing admitted tick path; inventory this mutation owner under E3A. Keep NPC-facing cache values and updates unchanged for valid three-element outputs; Career malformed shapes follow the independent handling amendment below.
- Add an immutable typed DTO and generation-checked root query. Preserve current record constructors and V1/V2 serialization.
- On Legacy/Sandbox routes, keep current scalar getters, snapshot values, and callback behavior.
- Add the exact sample continuation DTO to E3B before enabling Career persistence. A future trusted Career restore preserves available value/status/source tick; an artifact with missing or untrusted provenance remains unavailable/fail closed.

## Rollback

To roll back this sample Phase, remove its Career query and sample metadata together with the Career-only malformed-shape guard introduced by the corrective rework; this restores the earlier malformed-array handling while leaving valid-result calculation and NPC cache behavior unchanged. Keep the separate public-getter denial/helper migration governed by its addendum. Do not substitute the stale cache as a fallback for the removed public query.

## Reopen triggers

- Product requests to display a previous value, assigns a stale-value lifetime, or permits cross-tick sample reuse.
- Expanding from two scalar values to full MACD lines, historical series, or K/D/J values.
- Changing indicator calculation cadence, validity rules, or the Career tick owner.
- Adding the new sample to a save schema or enabling Career restore before its E3B continuation contract is complete.

## Phase boundary

The implementation Phase covers E3A inventory/admission of current-tick MACD histogram/K sample metadata and the fixed-purpose Career query. Valid three-element results retain the existing NPC cache values, cadence, and decisions. The corrective amendment changes only malformed Career array-shape handling: it preserves the affected last-known cache, publishes that sample as unavailable, and allows the other indicator to proceed. It does not enable UI, complete E3A.7, open persistence, or complete the playable multi-day Career loop. The sample source tick is the tick of indicator calculation from current price/recent high-low, not a trade tick; later same-tick trades may occur after the sample. A future exact Career restore must preserve trustworthy sample provenance.

## Addendum — deny stale last-known getters on the Career direct route (2026-11-13)

### Context and current-state evidence

The new generation-bound query exposes only a current-tick sample with explicit availability and source tick. Before this amendment, `getLastMacdHist()` and `getLastK()` returned volatile last-known cache values without generation, availability, or provenance. Because `StockMarketModel.createCareerSession()` returns the model, a caller could retain it before the root runtime was created and bypass the generation-bound query through either scalar getter. The repository's production consumers were model-owned NPC snapshots, Main Force decisions/diagnostics, RetailInvestorAI legacy decision methods, and the Legacy snapshot assembler. Career snapshot capture rejects before the Legacy assembler reaches these scalar reads.

### Constraints

- Career NPCs must continue reading the exact same underlying last-known cache; do not switch them to the fresh player sample. For valid three-element outputs, decision timing, values, and cache updates remain unchanged. The sample Phase's malformed-shape amendment is the sole exception: an invalid Career array shape preserves the previous cache and lets the other indicator proceed, so later NPC input can differ from the old throw/wrong-shape path.
- Direct Career calls to the public getters must reject before reading the cached scalar.
- General/Legacy/Sandbox and detached `RESTORING` public getter behavior, signatures, return values, and virtual dispatch must remain unchanged.
- The package-scoped helper is an internal code boundary, not a same-JVM security sandbox.
- Career exact continuation remains an E3B concern; the Legacy snapshot assembler is not a trusted Career restore route.

### Decision

1. Add the constructor-fixed Career information check to `getLastMacdHist()` and `getLastK()` before returning their caches. Direct Career calls throw the existing safe `IllegalStateException` denial before reading or returning the cached value.
2. Migrate the model-owned NPC snapshot producers, Main Force consumers, and RetailInvestorAI consumers to package-scoped model helpers. For Career, helpers read the same `lastMacdHist` / `lastK` cache directly. For non-Career, helpers call the original public virtual getter, preserving subclass dispatch and General/Legacy/Sandbox/detached-RESTORING behavior.
3. For valid three-element outputs, keep cache calculation, update cadence, volatility, values, and NPC decision flow unchanged. The sample Phase's malformed-shape amendment preserves the previous cache only for a Career result whose array length is not exactly three; it does not change NPC cache handling for a three-element result with a non-finite target. Never use this helper as a player query or freshness fallback.
4. Leave the Legacy snapshot assembler unchanged. Career `captureTechnicalIndicatorsState()` rejects before the assembler reaches the scalar getter calls.

### Alternatives and trade-offs

- **Keep Career getters callable and ask callers to understand `last`:** preserves direct compatibility but leaves a Career route that bypasses generation/current-tick provenance.
- **Return NaN or a current-sample scalar from the Career getter:** rejected because it hides denial/unavailability and would change NPC inputs or lose the typed status/source contract.
- **Change Career factory to return only the runtime:** broader ownership/API migration and cannot revoke a model reference already retained by a caller.

The denial changes behavior for unknown direct Career callers; no supported player query in the repository uses these getters. Internal helpers retain the established NPC last-known semantics for valid results; the separate sample-phase amendment defines malformed Career shape handling. Non-Career virtual dispatch remains intact.

### Migration, compatibility, and rollback

Migrate all known NPC/model consumers to the internal helper in the same change as the public getter guards. Preserve method signatures and behavior for General, Legacy, Sandbox, and detached `RESTORING` models, including existing virtual getter dispatch. If the change is rolled back, revert the Career guards and helper call-site migration together; keep the fresh sample query and Career persistence gate unchanged.

### Reopen trigger and follow-on Phase restrictions

Reopen if gameplay needs player-visible stale values with a defined lifetime, if the indicator set or calculation cadence changes, or if Career model construction/ownership changes. The follow-on getter Phase may modify only the two getter guards, package-scoped helpers, known model/NPC call sites, narrowly targeted tests for Career denial/NPC same-cache values/non-Career virtual dispatch/detached RESTORING behavior, and linked owner/phase documentation. It may not alter indicator algorithms, valid-result NPC decisions/cache updates, legacy snapshot wire, UI, Career save/load, or E3B continuation. Career malformed-shape handling remains governed only by the sample Phase corrective amendment; this getter addendum changes direct Career public-getter access.

### Implementation tracking

Implementation is tracked in [`PHASE_3B_10_E3A_7_CAREER_LAST_KNOWN_INDICATOR_GETTER_DENIAL.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_LAST_KNOWN_INDICATOR_GETTER_DENIAL.md). Production compile passed; focused dynamic acceptance passed 5/5 and the Legacy snapshot-capture path passed 1/1. Independent review found no unresolved P0/P1, and the child Phase is `DONE_WITH_RESIDUAL_RISK`. The package-scoped helper remains a code boundary rather than a same-JVM security sandbox. This addendum does not close E3A.7 Gate A/B or open Career persistence.
