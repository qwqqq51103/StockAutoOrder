# Phase 3B.10E3A.7 — Career player trade error boundary

## Status

`DONE_WITH_RESIDUAL_RISK`. The user adopted the policy to retain safely classifiable business rejections and map exceptions/internal failures to fixed safe messages (2026-11-12). Focused acceptance covers business rejections, internal failures, partial-fill facts, exact exception-message collision, Coordinator classification, cancellation failure after partial batch progress, post-settlement freeze/retry, and Legacy/News Sandbox compatibility: 15/15 targeted tests pass. The General/Sandbox callback-order difference remains an unattributed P2 follow-up. This Phase does not open Career startup or persistence.

## Phase ID and Goal

- **Phase ID:** 3B.10E3A.7-TRADE-ERRORS
- **Goal:** Keep Career player market/limit trade outcomes and public failure state free of internal exception details while preserving known business rejection explanations, actual partial-fill facts, and E0 committed/frozen semantics.

## In Scope

- Career-only result mapping for explicit OrderBook and standard AccountRiskPolicy business result reasons; internal/invariant/unknown failures receive fixed safe text. FOK remains without a formal Career player command entry point.
- Career player MARKET/LIMIT and single/batch cancellation methods on `StockMarketModel`, including direct model calls before a root runtime exists.
- `GameSessionRuntime` route identification without exposing its model, `FormalTradingCommandGateway.message/value/status`, and `PersonalTradeCoordinator` outcomes.
- Career trading-day `freezeReason`, committed-failure output, lock-free frozen snapshot publication, and frozen-retry rejection. Preserve the E0 frozen/no-blind-retry state and expose no raw message, cause, or suppressed exception.
- GENERAL/Legacy/Sandbox paths retain existing result reasons, exception messages, and status mappings.

## Out of Scope

- Adding a Career FOK player command; it must use this boundary when introduced.
- Changing matching/accounting, order commit/rollback, E0 freeze/retry rules, save schema, Career persistence/startup, or gameplay/UI layout.
- Reworking internal NPC diagnostics or exposing a diagnostic query.

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md), subdecision “Career player trade errors and committed-failure output”.
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md), E0 committed-publication-failure contract.
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md).

## Dependencies

- E1/E2 trading admission, close/cancel behavior, and committed-publication freeze contract.
- User decision: keep safely classifiable business rejections; map exceptions and internal failures to fixed safe messages.
- Career E3A.7 remains in progress; this child Phase does not authorize Gate B, Career save/load, or app startup.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/CareerTradeFailureMessages.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerCancellationResultUnknownException.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/CommittedTradePublicationException.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
- `StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingCommandGateway.java`
- `StockMainAction/src/main/java/StockMainAction/controller/trading/PersonalTradeCoordinator.java`
- `StockMainAction/src/main/java/StockMainAction/controller/trading/TradeOutcome.java` and `TradeOutcomeStatus.java`

## Acceptance Criteria

1. Career LIMIT/MARKET results retain only fixed business reasons emitted by explicit OrderBook or standard AccountRiskPolicy branches. A caught arbitrary exception is never reclassified by comparing its text with a business reason.
2. Career internal/invariant result text is the fixed message `交易處理發生異常，請先核對成交與委託狀態。`; Career exceptions exposed by model/formal/coordinator routes carry no original message, cause, or suppressed exception.
3. Formal and coordinator outcomes classify safely mapped business declines as rejected and the fixed internal-failure result as failed. A cancellation `false` is neutral because it can mean either no matching order or an invariant failure; it does not claim a specific cause.
4. Successful and partial fill quantities, average price, total value, order ID, and actual fill status remain unchanged. An internal reason after a partial fill is safe text but does not erase the committed fill quantities.
5. Any failure after settlement that freezes the Career session uses a fixed message confirming that a fill was committed, follow-up processing could not be confirmed, and trading is paused. The shared publication path can include authoritative recording or observer dispatch, so the message does not guess which stage failed. A new command rejected because the session was already frozen says that this command was not executed and asks the player to verify the earlier fill. Public rethrows carry no original cause/suppressed details.
6. Public `CareerTradingDaySnapshot.freezeReason()` contains only the fixed committed-failure or generic internal-failure message. Batch cancellation remains non-atomic; failures ask the caller to inspect current orders and do not imply all-or-none completion.
7. GENERAL/Legacy/Sandbox execution keeps its previous result and message behavior. No UI code or layout is changed.

## Test Strategy

The initial implementation increment used compile/source checks only, in line with the user's “不要過度驗證” instruction. The focused acceptance pass runs only `CareerTradeFailureBoundaryTest` and `StockMarketModelCareerLifecycleTest`; it does not run the full Maven suite or UI. Runtime coverage includes fixed AccountRiskPolicy business reasons, an internal overflow failure, partial-fill result facts, a thrown exception whose text matches a known business reason, Coordinator business/internal status mapping, cancellation `false`, cancellation exception after one batch item was committed, committed post-settlement failure/freeze/retry, and Legacy/News Sandbox result behavior.

## Expected Evidence

- Production compile success.
- Scoped source scans showing exception messages do not flow into Career result values, formal messages, coordinator outcomes, `freezeReason`, or public rethrows.
- Source evidence for each business-reason branch and preservation of fill quantities/prices/amounts.
- Independent Terra Max review of the transaction/error boundary.
- Runtime evidence listed in Test Strategy before this Phase can become `DONE`.

## Risks

- A business reason added to OrderBook without an explicit mapping will become generic until deliberately classified.
- `TradeOutcome` and `FormalCommandResult` must not label a generic internal failure as a confirmed business rejection.
- A committed fill is not rolled back when publication fails; callers must inspect state and must not blindly resubmit.
- New commands after a committed freeze must not be described as if that new command committed; message provenance comes from the distinct frozen-retry route, not message text.
- Batch cancellation may have completed earlier items before a failure; no batch atomicity is claimed.
- The acceptance fixture now reads committed transactions through test-only `CareerModelTestAccess` because the production Career raw-history getter is intentionally closed; it does not reopen that getter.
- The cancellation exception fixture uses a test-only OrderBook proxy to throw after one delegated cancellation; it verifies the fixed error boundary and that the batch stops with one order still working. It does not claim batch atomicity.
- Static Terra review saw an existing dirty `OrderBook.updateVolumeChart` ordering difference that may affect General/Sandbox publication after callback failure. Its origin cannot be attributed to this Phase; dynamic parity remains unverified and needs separate follow-up.
- The broader worktree has extensive pre-existing dirty changes, so current Git diff cannot by itself assign every hunk to this Phase.

## Rollback

Revert only this Phase's mappings and wrapper/status changes together. If rollback restores raw Career error messages, keep Career commands and startup disabled until the boundary is restored. Do not change E0 committed-fill freeze behavior or reverse committed accounting.

## Open Questions

- None for the approved message policy. The General/Sandbox `updateVolumeChart()` callback-order difference remains a separately tracked, unattributed compatibility follow-up.
- A future Career FOK player command must add an explicit command route and use this result boundary before it is enabled.

## Implementer Boundary

The production implementation slice changed only the listed non-UI files and linked documentation. This later acceptance pass may update test-only Career fixtures and add isolated boundary tests, plus fix a defect demonstrated by those tests. It must not alter accounting/matching semantics, V1/V2, Legacy/Sandbox behavior, or UI. Do not declare E3A.7, E3, E4, or the game playable from this child Phase.

## Implementation Evidence (2026-11-12)

- The first runtime acceptance exposed that Career-safe committed exceptions still received the internal `CommittedTradePublicationException` prefix. Career model boundaries now use a cause-free factory that emits the exact approved fixed message; the ordinary constructor and its Legacy/Sandbox prefix behavior remain unchanged.
- `mvn -q -Dtest=CareerTradeFailureBoundaryTest test`: **3/3 PASS**. Covers fixed Career business reasons, internal failure mapping and cause suppression, partial-fill facts, neutral cancellation-false output, and Legacy/News Sandbox compatibility.
- `mvn -q -Dtest=StockMarketModelCareerLifecycleTest test`: **9/9 PASS**. Covers committed fill publication failure, frozen retry, lifecycle, and related Career behavior. Two stale test-only raw history reads were moved to `CareerModelTestAccess`; no production raw-history access was restored.
- Follow-up `mvn -q -Dtest=CareerTradeFailureBoundaryTest,StockMarketModelCareerLifecycleTest test`: **15/15 PASS**. Added test-only fixtures prove exception-text collision stays internal, Coordinator distinguishes known business rejection from internal results, and a batch cancel exception reports a fixed message after one order was canceled while another remains working.
- Full Maven suite and UI were not run. Independent review found no P0/P1/P2 in this acceptance slice. The separate dirty General `updateVolumeChart()` callback-order difference remains unattributed and outside this Phase.
