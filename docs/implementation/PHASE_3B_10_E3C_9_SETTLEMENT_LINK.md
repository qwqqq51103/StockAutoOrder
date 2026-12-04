# Phase E3C.9-SETTLEMENT-LINK

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-12-03）。Settlement link、鎖內 quote/depth 投影及驗證完成；Terra Max 獨立複審無未解 P0/P1。此 Phase 記錄 Career settlement audit row 與已預留 transaction journal fill 的精確關聯，不宣稱 slot 4/5/36 同一 capture cut，也不啟用 Career 存讀檔。

## Goal

為每筆已提交 Career fill 的買方及賣方 `AccountLedger` audit row 保留可信的 `transactionJournalSequence` 和 side，使後續 source crosswalk 可精確核對，不依賴內容推測。

## In Scope

- 每 fill journal reservation 由既有 Career settlement plan／one-use proof 傳遞至兩側 settlement；驗證 root/model、book、thread、participant、BUY/SELL pair、PREPARED 狀態與單次消耗。
- Career-only per-ledger sidecar：`auditSequence → (transactionJournalSequence, side)`；非交易 audit 不產生 sidecar row。
- Account ledger 先預留 audit/archive 和 sidecar 容量；成功 settlement 在相同 ledger synchronization 下寫入 audit row 與 link；不確定或部分提交使用既有 incomplete/freeze 路徑。
- 普通成交、FOK 每筆 fill、self-trade、NPC-to-NPC、archive/tail、snapshot、codec、detached restore/readback 都保留 link。
- Slot-5 snapshot/schema/typed codec revision 2→3；舊 slot-5 bytes fail closed。公開六欄 `AccountMutationResult`、slot-4/36 wire、Legacy/Sandbox 行為保持不變。
- 更新 ADR、Gap 與本 Phase 記錄。

## Out of Scope

- slot 4/5/36 shared capture cut、跨 owner completeness 或 `EXACT_CHECKPOINT`；這些屬後續 `E3C.9-COMMON-CUT-CROSSWALK`。
- Career save/load、durability、repository I/O、atomic publication、30-day capacity proof、UI、交易規則與公開 audit API 變更。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md` → `Reopen Addendum: E3C.9 Career settlement-to-account audit link`。
- 遵守 E3C.9 source all-owner consistent-cut Phase 的 fail-closed 與 Career storage disabled 邊界。

## Dependencies

- E3C.9 Career slot-5 audit archive (revision/schema/codec 2) 與 slot-36 journal sequence reservation.
- Career settlement plan/proof and `UserAccount.TradeSettlement` routes.
- AccountLedger existing audit lock, archive/tail accounting, and Career incomplete/freeze behavior.

## Affected Modules / Files / Contracts

- `model/core/OrderBook.java`: per-fill reservation-bound settlement authority.
- `model/StockMarketModel.java`: Career batch settlement plan and reservation pairing.
- `model/user/UserAccount.java`: carry the one-use transaction identity to both ledger sides.
- `model/account/AccountLedger.java`: Career sidecar, preflight, archive/tail, capture/restore.
- `model/CareerParticipantAccountOwnerSnapshot.java` and `model/CareerParticipantAccountOwnerBinaryCodec.java`.
- `persistence/career/CareerTypedOwnerCodecRegistry.java` and `CareerTypedEnvelope.java`: slot-5 codec revision.
- `model/PublicMarketOrderBookProjector.java`: project the quote-history owner's locked, owner-free price/volume snapshot without re-entering receipt-checked consumer queries.
- `model/StockMarketModel.java`: Career tick owner-lock boundary and quote/depth reader capability.
- Focused account/settlement and persistence tests as needed.
- ADR, this Phase, `docs/architecture/gaps.md`.

## Acceptance Criteria

1. Every committed Career fill creates exactly one BUY-side and one SELL-side account link using the same pre-reserved `transactionJournalSequence`; each link retains its distinct ledger `auditSequence`.
2. Each FOK fill uses its own reserved sequence. A self-trade creates both sides under the same sequence while preserving the existing ledger delta and row ordering. NPC-to-NPC fills receive the same treatment.
3. Non-trade audit rows and confirmed `NOT_COMMITTED` outcomes create no transaction link. Unknown/partial outcomes never appear complete.
4. Duplicate, missing, wrong-side, wrong-participant, expired, foreign-root/book/thread, or reused settlement authority is rejected; post-commit sidecar failure follows Career incomplete/freeze behavior.
5. Archive and active-tail movement, snapshot capture, codec decode, detached restore and exact readback preserve all links and their audit sequence associations.
6. Slot-5 snapshot/schema/typed codec advance from revision 2 to 3. Legacy/Sandbox and public `AccountMutationResult` API remain unchanged; old slot-5 bytes are rejected.
7. No same-cut, global source-complete, durability, 30-day capacity or Career storage claim is made. `CareerStorageCapability` remains `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Focused checks only for single fill, FOK multiple fills, self-trade, NPC-to-NPC, non-trade audit, archive/tail link retention, old slot-5 revision rejection, and uncertain settlement fail-closed behavior; do not run the full Maven suite.
- `mvn -q -DskipTests compile` plus independent Terra Max review of the one-use reservation, two-sided link pairing, failure freeze, slot-5 wire/readback and Legacy/Sandbox boundary.
- If a branch cannot be verified with focused evidence, document it as unverified and do not claim global source coverage or playable persistence.

## Implementation Progress

- Every Career fill now goes through the one-use settlement plan and receives a per-fill Journal reservation even when player-specific committed-trade history is absent. Player-history publication remains optional; the settlement identity does not.
- Career admission holds the model's OrderBook owner lock before the OrderBook engine lock, allowing the immutable transaction value to bind the fixed participant roster before Journal publication.
- Account audit rows and sidecar links are written in the same ledger settlement. Slot-5 snapshot/schema/typed codec are revision 3; detached account restore/readback compares the link list as part of exact state equality.
- `mvn -q -DskipTests compile` passed before the final focused run. The final focused Maven run `mvn -q "-Dtest=AccountLedgerTest,GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest" test` passed 14/14 tests.
- The earlier 22-test focused run covered single/partial settlement, FOK behavior, self-trade ledger semantics, NPC/player facts, archive/tail, and slot-5 codec revision rejection. The final 14-test run specifically rechecked ledger link validation and the real Career tick/account capture path; FOK multi-fill link pairing remains unverified.
- A real root Career tick now passes through NPC immediate market settlement; the Noise Trader SELL produces exactly one BUY and one SELL audit link to the same transaction-journal sequence.
- Quote/depth history now uses a lock-held snapshot containing only price and volume. This prevents internal history projection from re-entering the receipt-checked `getBuyOrders`/`getSellOrders` query path while the quote append is still pending. Actual NPC consumer queries retain their existing receipt checks.
- Terra Max independent review/re-review passed with no unresolved P0/P1. The review confirmed the tick lock order, quote-history projection boundary, self-trade sequence validation, and failure/sequence link validation.
- Full Maven suite and a live UI session were not run. FOK multi-fill link pairing, injected post-commit failure, broad lock interleavings, Legacy/Sandbox dynamic parity, and a full runtime detached restore/readback were not dynamically exercised. Career storage remains `UNSUPPORTED`.

## Risks

- FOK reservation index may be paired with the wrong fill; self-trade may collapse distinct sides; link and audit sequences may diverge at archive/tail boundaries.
- Account state may commit before a sidecar failure; existing fail-stop behavior must prevent later capture/publication from treating that source complete.
- This Phase does not close the separate shared-cut race among slot 4, 5 and 36, nor the broader E3C.9 source-coverage/capacity gates.

## Rollback

Disable the slot-5 revision-3 Career capture/restore path and keep Career storage `UNSUPPORTED`. Do not down-convert, infer, or synthesize missing links; do not alter Legacy/Sandbox or public audit values.

## Open Questions / Stop Conditions

No product values are pending. Stop if any Career fill bypasses the prepared reservation route, if the one-use authority cannot be validated before mutation, if sidecar capacity cannot be preflighted, or if uncertain/post-commit failure cannot reach the existing freeze path. Do not invent a fallback join.

## Implementer Boundary

Only the listed Career settlement authority, AccountLedger sidecar/capture, slot-5 owner/codec/restore, focused tests and documentation may change. Keep slot 4/36 wire and current capture timing unchanged; do not claim same-cut completeness or enable Career persistence.
