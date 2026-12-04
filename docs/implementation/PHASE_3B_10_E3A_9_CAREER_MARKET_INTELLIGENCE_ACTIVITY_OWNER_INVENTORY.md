# Phase 3B.10E3A.9：Career 市場情報／活動日誌 Owner 盤點

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-14）。本 Phase 是 source-only inventory；不修改 runtime、不開放 Career persistence。

## Goal

完成 E3A AC5 中市場情報與公開活動的 bounded owner、mutation、consumer、root admission 與 restore 來源盤點，確認目前活動 Career 路徑是否存在可達的寫入繞道。只關閉此 owner 家族的 source inventory 子項；不宣稱 Career continuation DTO 或完整 owner inventory 已完成。

## In Scope

- 追蹤 `GameSessionRuntime.runSimulationTick()` → `StockMarketModel.runSimulationTickFromRoot()` → root-owned intelligence `produce(model)` 的唯一生產路徑。
- 盤點 `SimulationOwnedPublicIntelligenceJournal`、其私有 `PublicMarketFactProvider`，包括產生、查詢、bounded transition/depth cache、root journal 建立與 replacement。
- 盤點 `OrderBook` 私有 `PublicMarketActivityJournal` 的 prepare/commit、frame snapshot、engine lock、Career order admission 和 detached restore 起始 tick。
- 追蹤 G-06／Lao Wang 對 activity frame 的 production consumer 與 TICK admission。
- 更新 E3 owner inventory、E3A gate、architecture Gap，記錄本子項的證據和剩餘邊界。

## Out of Scope

- 修改任何 production Java、測試或 UI。
- 建立或採納 Career DTO、revision、容量、長期 retention 或跨 owner schema。
- 開放 Career save/load、restore、publish，或改變 G-06／Lao Wang 的遊戲行為。
- E3B/E3C implementation、E3A 其他 owner、E3A.7 public-information Gate A/B、完整玩法／多日循環驗收。
- 執行測試或建置；本 Phase 的預期證據是可定位的 source/caller inventory。

## Architecture Decision Reference

- `docs/architecture/adr-career-persistence-e3a.md`：Career checkpoint/capture 與 persistence fail-closed boundary。
- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career public information and owner-access boundary。
- `docs/implementation/PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md`：E3A boundary；Career persistence 必須維持 fail closed。
- `docs/architecture/career-continuation-owner-inventory.md`：owner 與 mutation source of truth。
- Existing E3A.4 OrderBook mutation admission、E3A.6 capture seam、G-06 TICK admission、E3A.8 committed-trade source boundary。此 Phase 不改變既有 architecture/contract，無新 ADR。

## Dependencies

- E3A.4 OrderBook mutation admission、E3A.6 root capture seam、G-06 activity TICK admission 和 E3A.8 committed-trade publication source 已完成。
- Career persistence capability 仍是 `UNSUPPORTED`；Career snapshot/publish route 不可由本 Phase 開啟。
- Career raw `getOrderBook()` route 已拒絕；model-owned consumers 使用 detached public facts/activity frame。

## Affected Modules / Files / Contracts

- Read-only source evidence:
  - `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
  - `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`
  - `StockMainAction/src/main/java/StockMainAction/application/intelligence/PublicMarketFactProvider.java`
  - `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`
  - `StockMainAction/src/main/java/StockMainAction/model/core/PublicMarketActivityJournal.java`
  - `StockMainAction/src/main/java/StockMainAction/model/core/PublicMarketActivityFrame.java`
  - `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- Documentation:
  - `docs/architecture/career-continuation-owner-inventory.md`
  - `docs/architecture/gaps.md`
  - `docs/implementation/PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md`
- Contracts reviewed: root-owned post-tick intelligence production; model `TICK` mutation admission; OrderBook `engineLock` and committed activity events; detached `RESTORING` activity-history start; immutable public activity frame.

## Acceptance Criteria

1. **Root intelligence owner is accounted for.** Identify authoritative active root field, construction/rebind paths, all production `produce()` callsites, mutation/query boundaries, provider cache and bounded history. State whether any reachable active Career writer alias was found.
2. **OrderBook activity owner is accounted for.** Enumerate every production prepare/commit path, its success condition, held lock, bounded event/completeness state, snapshot caller, and restore initializer.
3. **Career consumers/admission are accounted for.** Verify G-06/Lao Wang consumes the detached frame through the model tick and that Career raw OrderBook access is denied; identify the receipt guard on actor-state mutation.
4. **Restore and replacement boundaries are explicit.** Show that journal rebind uses the root publish boundary and that activity journal restore uses detached `RESTORING` admission. Do not imply either boundary implements Career continuation.
5. **Close only this bounded inventory subitem if source/caller reconciliation finds no reachable bypass.** If a bypass is found, stop without runtime edits and raise a separate Architect/Planner phase. Full E3A AC5 remains open until every owner and cross-owner relationship is reconciled.

## Test Strategy / Expected Evidence

- Source-only: targeted callsite searches for journal construction, `produce`, provider `capture/reset`, activity journal prepare/commit/frame/restore, root publication, Career raw OrderBook denial and G-06 tick admission.
- Cross-check source findings against E3A.4/E3A.6/G-06/E3A.8 phase records and the current owner inventory.
- No tests/build are required or run because this Phase changes documentation only. Existing runtime/test evidence is not reasserted as newly run evidence.
- Independent reviewer checks the source-backed findings, scope boundary, affected docs and absence of unsupported “Career continuation complete” claims.

## Source Findings

- `GameSessionRuntime` holds the active `SimulationOwnedPublicIntelligenceJournal` in a private field. Normal root tick handling calls the model, returns early for a non-advancing Career tick, and then invokes `produce(model)` once after the model tick. Root query APIs return detached immutable projections/history/cursors/metrics.
- The journal's synchronized `produce()` rejects backwards ticks and skips duplicate ticks. It mutates L1/L2 engines/states, transition sequence/history/drop metrics and current views. Its private `PublicMarketFactProvider` keeps a bounded predecessor depth cache and one cached frame per tick. Root publication can replace the journal only after the existing root persistence, quiescence, detached-candidate and publishability gates; Career remains denied by the current fail-closed route.
- `OrderBook` privately owns the package-private activity journal. With `engineLock` held, `prepare` stages a candidate before reservation/removal/settlement; `commit` occurs only on the successful business path. Limit acceptance commits after reservation and book insertion; cancellation commits after reservation release and cancellation; `processOrders()`, `marketBuy()`, and `marketSell()` use the regular `commitFillLocked()` path, while FOK uses a batched path, and those fill events commit after settlement succeeds. The journal retains at most 256 events and reports sequence/drop/incomplete-history state. `publicMarketActivityFrame()` snapshots under `engineLock` into a detached frame.
- The model denies Career `getOrderBook()`. The production activity-frame consumer is inside the Lao Wang retail slot during the model tick; G-06 calls its receipt guard before observation mutates state. The only production restore initializer is `restoreDetachedCoreState()` through `RESTORING` checks; pre-restore activity history is absent and must not be represented as complete.
- The bounded source/caller scan found no reachable active Career writer alias or bypass. This does not establish concurrency behavior, exact serialization, full-history retention, or runtime Legacy/Sandbox parity.

## Risks / Residual Risk

- Static callsite/source review cannot prove all runtime interleavings, reflective access behavior, or dynamic non-Career parity.
- The journals are bounded current-state owners. Their loss/completeness metadata and the provider's predecessor cache need an approved Career DTO/revision and cross-owner consistency contract before exact restore.
- `restoreDetachedCoreState()` is a candidate restore seam, not authorization for Career restore. Career persistence and publish stay fail closed.

## Rollback

- This Phase changes documentation only. If review finds a factual mismatch, correct or remove this Phase's inventory entries; do not revert unrelated worktree changes or alter runtime behavior under this Phase.

## Open Questions

- E3B must define exact Career DTO/revision and determine the history horizon required by the next decision; this Phase adopts no capacity or retention values.
- The remaining E3A AC5 owner families and cross-owner reconciliation are still open; an inventory row alone does not authorize capture.

## Implementer Boundary

- Main Agent may edit only the three scoped documentation files listed above and this Phase document.
- Do not modify production code, tests, save schema, Career gates, UI, or any unrelated dirty files.

## Review / Completion Record

- Initial status: `IN_REVIEW`.
- Independent Reviewer initially found one P2 wording issue: prepare and commit timings were conflated. The owner inventory, E3A parent gate, Gap 2.99 and this Phase were corrected to state that prepare stages before the business action and commit follows only its successful path.
- Independent re-review confirmed the timing correction and found no other P0-P3. No unresolved P0/P1; final status: `DONE_WITH_RESIDUAL_RISK`.
- Residual: this was source/caller inventory only; runtime concurrency and persistence were not verified. Career exact DTO/revision, complete history and full E3A AC5 reconciliation remain open. Career persistence remains fail closed.
