# Phase 3B.10 E3A.7 Gate A: Career candle continuation query boundary

## Status

`DONE_WITH_RESIDUAL_RISK`. Career public intelligence and formal trading snapshots consume a fixed immutable OHLC/volume projection, while direct capture of raw candle continuation rejects the fixed Career route. Focused dynamic acceptance passed 2/2 and the scoped source scan confirms the remaining raw callsites are the non-Career formal branch and the legacy snapshot assembler behind the Career capture gate. The V1/V2 snapshot round-trip tests were not rerun in this acceptance slice; no persistence implementation changed.

## Phase ID and Goal

- **Phase ID:** `PHASE_3B_10_E3A_7_CAREER_CANDLE_CONTINUATION_QUERY_BOUNDARY`
- **Goal:** Keep Career public candle history available without exposing `CandlePatternTracker.State`, which also contains strategy signal and continuation configuration/state.

## In Scope

- Add a model-owned, lifecycle-locked projection containing only the existing public candle bucket, OHLC, volume, and closed flag.
- Migrate `PublicMarketFactProvider` to that fixed projection.
- Migrate the Career branch of `FormalTradingSnapshotProjector` to the same projection; preserve the existing raw-state branch for Legacy/Sandbox.
- Deny `captureCandlePatternState()` on the fixed Career information route before reading the tracker.
- Record the boundary in the E3A.7 ADR, parent Phase, owner inventory, and `docs/architecture/gaps.md`.

## Out of Scope

- Changing candle aggregation, bucket numbering, prices, volume accumulation, or strategy signal analysis.
- Creating an exact Career candle continuation DTO or enabling Career save/load/restore/publish.
- Changing V1/V2 snapshot wire formats or detached Legacy restore.
- Enabling Career Controller/application startup, changing other raw aliases, adding UI, or completing E3A.7 Gate A/B, E3B/E3C, or E4.

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md): public market facts are immutable and purpose-specific; continuation remains trusted-internal.
- [E3A capture and strict-storage gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md): Career continuation and persistence remain fail closed.
- [Career continuation owner/mutation inventory](../architecture/career-continuation-owner-inventory.md).

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` is the constructor-fixed Career information route.
- `PublicMarketFactFrame.CandleFacts` is the existing immutable public OHLC/volume contract.
- `PublicMarketFactProvider` is used by the Career public-intelligence route; `FormalTradingSnapshotProjector` runs inside the session-owned formal snapshot route.
- Career legacy snapshot capture rejects before `GameSessionSnapshotService` invokes its raw candle assembler; detached restore remains non-Career.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/PublicMarketFactProvider.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/session/FormalTradingSnapshotProjector.java`
- `PublicMarketFactFrame.CandleFacts` and `FormalTradingViewSnapshot.CandleView` projection contracts
- E3A.7 parent Phase, E3A.7 ADR, Career owner inventory, and `docs/architecture/gaps.md`

## Acceptance Criteria

1. The public candle projection returns only bucket, OHLC, volume, and closed status; it returns detached immutable values and does not expose `CandlePatternTracker.State`, its signal, or tracker configuration.
2. Career public intelligence and formal trading projection no longer call `captureCandlePatternState()`.
3. A direct Career call to `captureCandlePatternState()` rejects before calling the tracker; Legacy/Sandbox retain the existing raw capture behavior.
4. Existing public candle facts retain their bucket and volume mapping for live Career candles; no candle aggregation or strategy behavior changes.
5. Legacy V1/V2 snapshot assembly and detached restore remain unchanged, and Career persistence remains fail closed.
6. Production compilation, scoped source/callsite review, focused behavior acceptance, and independent review pass. The existing Career persistence gate remains in force; V1/V2 snapshot assembly and detached restore source paths are unchanged.

## Test Strategy

- Run the focused acceptance class covering the Career public projection, reject-before-tracker guard, and Legacy/News Sandbox formal mapping.
- Search production source for every `captureCandlePatternState()` call and verify the remaining snapshot service is behind the existing Career capture rejection and Legacy restore boundary.
- Inspect guard ordering, public projection fields/immutability, and Career-versus-non-Career formal projection branches.
- Do not run the full Maven suite or UI. V1/V2 snapshot round-trip tests are outside this focused acceptance pass; no snapshot assembler or restore code is modified.

## Expected Evidence

- Caller inventory for raw capture and the two migrated consumers.
- Compile output and scoped `git diff --check` result.
- Independent Reviewer findings against this phase, diff, compatibility path, and information-leak boundary.
- Focused test result and a source callsite inventory; record unrerun V1/V2 round-trip coverage as a residual verification limit.

## Risks

- A future Career consumer may bypass the fixed projection and depend on internal signal/configuration fields.
- The legacy snapshot service remains coded against raw state; its Career safety depends on the pre-existing capture gate staying before assembly.
- Public typed facts validate OHLC values; malformed tracker state may fail projection rather than becoming an invented placeholder.

## Rollback

Revert the two consumer migrations and the Career guard together only if the adopted public candle DTO cannot preserve current market facts. Keep Career capture/persistence closed during rollback; do not reopen raw Career state as a fallback.

## Open Questions

- None for this boundary. Exact candle continuation ownership and serialization remain E3B/E3C work.

## Implementer Boundary

- Only change the model candle query boundary, the two identified trusted consumers, and their linked progress records.
- Do not alter candle generation, technical signals, snapshot formats, Career startup/persistence, other owner aliases, or UI.

## Implementation Evidence

- `mvn -q -DskipTests compile` passed.
- Production source scan found the remaining raw getter consumers in the Legacy V1/V2 snapshot assembler (behind Career capture rejection) and the non-Career branch of `FormalTradingSnapshotProjector`; `PublicMarketFactProvider` and the Career formal branch use the typed projection.
- Scoped `git diff --check` reported no whitespace errors; Git emitted only its normal LF-to-CRLF notice for `docs/architecture/gaps.md`.
- `mvn -q '-Dtest=StockMarketModelCareerCandleContinuationAcceptanceTest' test` passed 2/2. The Career case exercised 11 live ticks, compared public/provider/formal candle bucket and volume mapping, checked immutable detached facts and DTO field shape, and used a null-tracker sentinel to prove raw continuation rejects before tracker access. The Legacy and News Sandbox cases retained raw state capture and matched the prior formal mapper.
- Scoped `captureCandlePatternState()` source scan found only the non-Career `FormalTradingSnapshotProjector` branch, the V1/V2 assembler, and the guarded model method. `captureSnapshot()` still invokes the existing Career support gate before assembly. V1/V2 round-trip tests were not rerun; no persistence code changed in this child.
- Independent Reviewer found no unresolved P0/P1. The child is `DONE_WITH_RESIDUAL_RISK`; exact Career candle continuation DTO/serialization remains E3B/E3C work, and Career save/load/startup remain closed.
