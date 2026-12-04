# E3B.36K.6 — E4.11 committed-trade evidence source receipt

## Status

`DONE_WITH_RESIDUAL_RISK` (2026-11-23). Authorized by [ADR E3B.36K.6](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k6-e411-committed-trade-evidence-source-receipt). This Phase captures an exact receipt for newly attached trusted-Career E4.11 trade evidence and reconciles it in the private 36K candidate.

## Goal

Preserve the exact E3B.36A committed-trade producer sequence for each new trusted-Career E4.11 research attachment, then verify the attachment against the same-cut complete trade owner.

## In Scope

- Create the immutable source receipt from the verified E3B.36A owner entry inside the E4.11 opaque-row route.
- Store the receipt with its snapshot in the same immutable `TradeEvidence` list item.
- Copy the receipt into `CareerPlayerResearchOwnerSnapshot.TradeEvidenceState` and bump that owner snapshot revision.
- Reconcile receipt-bearing attachments against the same-cut E3B.36A owner in the private 36K candidate.
- Update this Phase, the E4.11 Phase cross-reference, E1–E4 progress, owner inventory, and architecture gaps.

## Out of Scope

- Receipts or exact linkage for generic, legacy, old, or Sandbox trade attachments.
- Changes to `PlayerResearchTradeEvidenceSnapshot`, `PlayerResearchTradeEvidenceView`, workspace/query DTOs, or generic attachment commands.
- UI, persistence, restore/rebind, storage enablement, or all-owner completeness.
- Inferring old attachment identity from transaction ID, tick, price, or quantity.

## Architecture Decision Reference

- [E3B exact-continuation ADR, E3B.36K.6 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36k6-e411-committed-trade-evidence-source-receipt), `ADOPTED_WITH_GATES`.
- Existing [E4.11 Career historical trade research attachment Phase](PHASE_3B_10_E4_11_CAREER_HISTORICAL_TRADE_RESEARCH_ATTACHMENT.md).

## Dependencies

- Trusted fresh-Career E4.11 row-identity attachment route.
- E3B.36A complete committed-player-trade owner capture.
- E3B.36K.2 same-cut candidate and E3B.36K.5 PlayerResearch reconciliation.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: E4.11 receipt issuance and private 36K candidate reconciliation.
- `StockMainAction/src/main/java/StockMainAction/application/research/PlayerResearchNotebook.java`: receipt-bearing single immutable trade-evidence entry; generic attachment remains receipt-free.
- `StockMainAction/src/main/java/StockMainAction/application/research/CareerPlayerResearchOwnerSnapshot.java`: receipt in `TradeEvidenceState`, owner snapshot revision, and receipt/source consistency validation.
- A shared immutable internal receipt value type; it must not flow into player-facing views or query DTOs.
- E3B.36K.6 ADR, this Phase, E4.11 Phase cross-reference, E1–E4 progress, `docs/architecture/gaps.md`, and `docs/architecture/career-continuation-owner-inventory.md`.

## Acceptance Criteria

1. Only the trusted Career E4.11 opaque-row route can issue a receipt, derived from the route-validated E3B.36A entry; caller-provided identity/projection is never authoritative.
2. The receipt contains `(CareerId, PLAYER_COMMITTED_TRADE, PLAYER_PRIMARY, producerSequence)` and same-cut generation provenance. Generation is not treated as a cross-session identity.
3. Receipt and evidence are validated and allocated before one insertion of one immutable `TradeEvidence` item. No sidecar or second owner write is introduced.
4. Existing root → model lock order is preserved. E3B.36A engine/book locks are released in `finally` before acquiring the research mutation lease.
5. Every gate, validation, and allocation occurs before insertion; after insertion only the existing scalar tick/revision assignments remain. No callback, new allocation, or fallible publication is added after insertion.
6. Generic, old, and non-Career attachments carry no receipt. Existing generation+transactionId deduplication and removal behavior is unchanged.
7. The detached Career PlayerResearch owner snapshot revision is advanced and captures the receipt with the same evidence item. Removing the item or hypothesis removes both together.
8. The private candidate verifies only receipt-bearing evidence against the same trusted Career/generation and a complete confirmed E3B.36A prefix; source sequence/producer identity must resolve uniquely and the canonical trade projection must match fully.
9. Missing receipts, old/generic attachments, absent/duplicate/foreign sequences, owner/prefix mismatch, or projection mismatch preserve the evidence and classify its private link `UNKNOWN`. Zero trade attachments report `NO_REFERENCES`, not completeness.
10. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; `CareerStorageCapability` remains `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` in `StockMainAction/`.
- Obtain an independent narrow Terra Max source review of E4.11 owner-entry → receipt → single insertion, lock release/order, same-item copy/removal, 36A sequence reconciliation, canonical projection, old/generic `UNKNOWN`, and unchanged storage denial.
- Do not add or run tests, launch the application, or inspect UI.

## Risks / Residuals

- The receipt applies only to new E4.11 attachments in trusted fresh Career; legacy/generic/old evidence remains `UNKNOWN`.
- Dynamic lock interleavings, failure injection, restore/rebind, and process durability are not verified.
- This Phase does not prove all-owner continuation, 30-day capacity, or durable Career persistence.

## Rollback

Stop issuing receipts for new trusted Career E4.11 attachments and remove the owner snapshot receipt field plus private 36K link. Preserve all existing evidence and current deduplication/removal behavior; do not change the storage gate.

## Open Questions / Stop Conditions

Stop and reopen architecture if a new trade attachment writer appears, root/model admission or lock order changes, receipt/evidence cannot remain one immutable insertion and copy unit, owner revision cannot distinguish receipt-bearing state, or any new fallible publication is needed after insertion. Cross-generation restore/rebind requires a separate ADR.

## Implementer Boundary

Implement only E4.11 receipt issuance, same-item storage, Career PlayerResearch owner snapshot revision, private 36K reconciliation, and the listed documentation. Do not change generic attachment APIs, public DTOs, other evidence families, UI, persistence, or restore.

## Implementation Evidence and Closeout

- **AC1–AC8：PASS（source review）** — trusted E4.11 route derives the receipt from its validated 36A owner entry; receipt and evidence use one immutable list item; owner capture locks are released in `finally` before the research mutation admission; revision-2 detached owner copies the receipt with that evidence; the private 36K candidate checks the same-cut complete 36A sequence and canonical trade projection.
- **AC9：PASS（source review）** — old/generic/missing/mismatched references remain attached and classify as `UNKNOWN`; no references report `NO_REFERENCES`.
- **AC10：PASS（scope evidence）** — aggregate continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
- **Verification:** `mvn -q -DskipTests compile` passed after the implementation. Independent narrow Terra Max review found no P0/P1 blocker. No tests were added or run, per the Phase strategy.

### Residual Risk

Dynamic lock interleavings, failure injection, restore/rebind, process durability, complete all-owner provenance, 30-day capacity/save-budget fit, and full dirty-tree diff attribution remain unverified. Generic and historical attachments do not gain receipts. This Phase does not enable Career save/load/restore or UI.
