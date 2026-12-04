# Phase 3B.10 E4.13：Career 本人撤單研究證據

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-24）。架構依據為 [E4.13 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e413-career-player-limit-cancellation-research-evidence)，`ADOPTED_WITH_GATES`。

## Goal

讓玩家能將一筆已確認收盤日的本人 LIMIT 撤單加入既有研究假設，並在研究 projection 中閱讀或移除，補上「下單、撤單、回顧研究」的非 UI 玩法路徑。

## In Scope

- Career-only source query，從 E4.5 已確認日的完整可信 LIMIT owner 產生僅供 `CANCELLED` event 使用的 opaque row identity。
- Generation-bound formal command，使用 identity 從同一 Career 的完整 owner 回查唯一事件；僅從可信 owner 產生 immutable order evidence snapshot。
- `PlayerResearchNotebook` 新增本人委託事件 `OrderEvidence` lane；假設 projection 提供附件與 opaque remove identity。
- 每假設最多 32 筆 evidence 沿用舊規則，將 public evidence、trade evidence、order evidence 合併計數；相同來源在同一假設內去重，不同假設仍可引用。
- `CareerPlayerResearchOwnerSnapshot` 升 revision 3，保存順序、來源資料、private source receipt、role 與 note。
- 更新 ADR/Phase、E1–E4 index、owner inventory 與 `gaps.md`。

## Out of Scope

- `REJECTED`、`ACCEPTED`、`FILL`、盤中／未確認日、非 LIMIT 委託或別人的委託證據。
- 修改 E4.5 既有 `CareerPlayerLimitOrderHistoryView.Event` constructors/equality，修改 OrderBook/history writer，新增 history retention/eviction 或分頁。
- 修改交易規則、資產、成交、研究信心或假設真偽；附件只表示玩家回顧該撤單事實。
- Career News、Career Collapse、save/load、restore、storage enablement、Legacy/Sandbox 行為與任何 UI。

## Architecture Decision Reference

- [E3B exact-continuation ADR — E4.13](../architecture/adr-career-exact-continuation-e3b.md#addendum-e413-career-player-limit-cancellation-research-evidence)，`ADOPTED_WITH_GATES`。
- [E4.5 Career LIMIT history](PHASE_3B_10_E4_5_CAREER_PLAYER_LIMIT_ORDER_HISTORY_QUERY.md)。
- [E4.11 Career trade research attachment](PHASE_3B_10_E4_11_CAREER_HISTORICAL_TRADE_RESEARCH_ATTACHMENT.md)。
- [E0-6 adopted retention and stable fact identity](../design/CAREER_E0_PRODUCT_DECISIONS_ADOPTED.md)。

## Dependencies

- E1/E2 Career root admission and confirmed close lifecycle.
- E3B.3 trusted `CAREER_PLAYER_LIMIT_ORDER` complete owner and E4.5 confirmed-day query gates.
- E4.11 existing `PlayerResearchNotebook` mutation, role/note validation, deduplication, and research owner snapshot.
- Existing Career storage remains `UNSUPPORTED`; this Phase must not be represented as completing exact continuation.

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java` — confirmed-day source page, private row token, owner re-resolution, attach/remove routes and safe rejection mapping.
- `StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingCommandGateway.java` — source query and generation-bound attach/remove commands.
- `StockMainAction/src/main/java/StockMainAction/application/research/PlayerResearchNotebook.java` — new order evidence lane, shared capacity/dedup/remove, detached projection and owner capture.
- `StockMainAction/src/main/java/StockMainAction/application/research/PlayerResearchHypothesisView.java` — add detached order-evidence view, retaining old constructor signatures. The separate Career cancellation query is exposed through the formal query facade; `PlayerResearchWorkspaceView` remains unchanged.
- `StockMainAction/src/main/java/StockMainAction/application/research/CareerPlayerResearchOwnerSnapshot.java` — revision 3 OrderEvidence DTO and validation.
- New immutable snapshot/view/source-receipt types in `application/research/`.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, `docs/architecture/career-continuation-owner-inventory.md`, `docs/architecture/gaps.md`, E1–E4 index and this Phase.

## Acceptance Criteria

1. **Confirmed source query.** Query accepts only trusted NEW_CAREER, current generation and an already completed closed day; it preserves E4.5 rejection behavior for active history, `CLOSE_PENDING`, frozen/incomplete owner or missing close summary. It returns only `CANCELLED` events with private row identities and leaves existing Event record/equality intact.
2. **Exact source resolution.** Attach command accepts only hypothesis ID, source token, role, and note. Under one root admission it validates token CareerId/generation/producer/day against the active root and scans the complete owner event prefix. Exactly one event must match; it must be `CANCELLED` and belong to the confirmed token day. Event sequence is not used as a list index. Caller-supplied orderId, event projection, ordinal, price and quantity are never trusted.
3. **Owner-derived evidence.** Snapshot contains player order identity, side, submitted/accepted limit values, cancelled quantity, day/tick, and cancellation source copied from the resolved owner event. Symbol comes from the trusted limit-owner capture identity in the same root admission because the event itself has no symbol field. Cancelled quantity comes from owner `remainingQuantity`; price is labelled as limit price, not execution price. No transaction/fill/counterparty is invented.
4. **Research behavior.** The new OrderEvidence lane is visible on the selected hypothesis. All three evidence lanes share the 32-item capacity. Same source cannot be attached twice to one hypothesis, may be attached to another hypothesis, and can be removed by its opaque attached-evidence identity without recapturing the source. Role, note length, hypothesis status and revision/updatedTick semantics follow existing PlayerResearch rules.
5. **One mutation.** Capture permits are revoked in `finally`; OrderBook/engine locks are released before research mutation admission. Validation/copy preparation precedes one notebook insertion. Stale, foreign, duplicate, missing, wrong-kind, capacity, or mutation-admission failures leave the notebook unchanged and return Career-safe messages.
6. **Owner revision.** Revision 3 captures all three evidence lanes in order, including immutable OrderEvidence snapshot, source receipt, role and note; it enforces generation/Career identity, source uniqueness and combined capacity. Existing public and trade lanes remain readable. E3B.36K.5/.6 remain lane-specific; new order-source reconciliation is `UNKNOWN` and does not authorize storage.
7. **Compatibility.** Existing public evidence and E4.11 trade attachment/remove behavior remain unchanged. Legacy and Sandbox behavior is unchanged. Career storage remains `UNSUPPORTED`; no UI behavior is added.
8. **Verification.** Production compile passes and independent narrow code review reports no unresolved P0/P1. Per user instruction, do not add or run tests; dynamic root/order-book interleavings and persistence are recorded as unverified.

## Outcome

- AC1–AC8：PASS。The existing E4.5 confirmed-day owner gate is shared by history and cancellation queries. Attach re-captures the trusted complete owner, validates the opaque Career/generation/producer/event/day identity, and scans for one exact `CANCELLED` event without indexing by sequence.
- Source values are copied from the resolved owner event; symbol comes from the same capture identity. `remainingQuantity` is stored as cancelled quantity, and accepted price remains explicitly a limit price.
- The public, trade, and order lanes share the 32-item limit. Order source dedup is per hypothesis, order attachments have notebook-issued opaque removal identities, and Career owner snapshot revision 3 captures the lane.
- Production `mvn -q -DskipTests compile` passed. Independent narrow review returned no P0–P3 and no unresolved P0/P1. No tests were added or run.

## Test Strategy / Expected Evidence

- Run only `mvn -q -DskipTests compile`.
- Independent narrow review traces E4.5 gate reuse, opaque token issuance/resolution, exact event scan with sequence holes, owner-derived snapshot semantics, one-insert mutation, combined evidence capacity/dedup/remove, owner revision 3 and unchanged mode behavior.
- Do not add/run tests, start UI, or make dynamic/persistence claims.

## Risks / Residuals

- Each source query/attach may capture and scan the complete LIMIT owner; runtime cost grows with retained order history.
- Actual concurrent lock interleavings, owner failure injection, 20–30 day memory cost and E3 save/restore reconciliation are not verified here.
- Owner snapshot revision 3 is not sufficient by itself for Career exact continuation; the new OrderEvidence source lane remains unreconciled by 36K and storage remains disabled.
- No UI displays or invokes the new formal source page/commands.

## Rollback

If attachments exist, stop new attachment commands but preserve projection, removal, and owner capture. Only remove the lane and downgrade owner revision 3 if the session is known to contain no attached order evidence. Never mutate or delete existing accounts, orders, close summaries, public/trade evidence, or other modes.

## Open Questions / Stop Conditions

No product values are open. Stop if implementation would require an unconfirmed day, another event kind, new history writer/retention, changed owner locks, source receipt guessed from display fields, a changed 32-item limit, or Career storage/restore.

## Implementer Boundary

Implement only confirmed Career player LIMIT cancellation evidence selection, attachment, read/remove projection, owner revision 3, and direct documentation updates. Do not modify existing order lifecycle behavior, public/trade evidence semantics, UI, News, Collapse, or storage.
