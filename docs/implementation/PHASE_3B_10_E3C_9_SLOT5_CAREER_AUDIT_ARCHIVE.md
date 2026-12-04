# Phase E3C.9-SLOT5-CAREER-AUDIT-ARCHIVE

## 狀態

`DONE_WITH_RESIDUAL` (2026-12-02)。本 Phase 僅完成 slot-5 Career account audit archive 切片；E3C.9 整體仍有未完成 owner gate，Career storage 仍為 `UNSUPPORTED`，此 Phase 不啟用存檔或讀檔。

## Completion Evidence

- `mvn -q -DskipTests compile`：通過。
- Terra Max 獨立複審：`PASS_WITH_RESIDUAL`，無未解決 P0–P3。
- 依目前指示，未新增或執行測試，也未呼叫 continuation diagnostic。
- 本 Phase 指定檔案的 diff check 通過；較廣範圍檢查仍遇到 `StockMarketModel.java:4726` 的既有 dirty 行尾空白。本 Phase 未修改該無關內容。
- Self-trade 的 archive/tail 邊界、Legacy/Sandbox 批次稽核語義及舊 slot-5 decoder 相容性已由 reviewer 靜態複核。

## Goal

Career 的 37 個 participant ledger 在 1,000 筆尾端淘汰舊列時，仍能保存及證明從序號 1 到目前 high-water 的完整帳務稽核來源。

## In Scope

- 對 Career ledger 封存被 1,000 筆 audit tail 淘汰的原始 `AccountMutationResult`。
- Career settlement rows use the Career continuous per-fill state chain; Legacy/Sandbox keep the established batch-start/final-state audit values and bounded retention.
- 單筆與多帳戶 mutation 在資產變更前保留所需 archive 容量及 audit sequence；reservation 失敗不得改變資產。
- 更新 slot-5 snapshot、binary codec、source capture gate、detached restore/readback，保留 archive 與 tail 的分界。
- Career account source 的 complete／incomplete 判定須驗證 participant identity、完整連續序號、tail high-water 及最終帳戶狀態。
- 更新本 Phase、E3C.9 進度及 `docs/architecture/gaps.md`。

## Out of Scope

- Slot 36 transaction／attribution archive、slot 4 trade crosswalk、Windows durability、repository I/O、atomic publication、UI、存檔啟用及 30 日容量宣稱。
- 改動 Legacy／Sandbox audit retention、1,000-row tail、whole-envelope 128 MiB encoded／256 MiB decoded limits。
- 摘要、刪除或依日期裁剪 archive。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md` → `Reopen Addendum: E3C.9 Career account audit eviction archive`。
- E3C.9 all-owner source cut remains `ADOPTED_WITH_GATES`.

## Dependencies

- Existing Career account mutation gate, ledger capture key, account/book settlement lock order, slot-5 trusted source capture, exact codec round-trip and source-bound detached restore.
- Career storage is disabled; old/truncated source without trusted archive remains incomplete.

## Affected Modules / Files / Contracts

- `model/account/AccountLedger.java`
- `model/user/UserAccount.java`
- `model/CareerParticipantAccountOwnerSnapshot.java`
- `model/CareerParticipantAccountOwnerBinaryCodec.java`
- `model/StockMarketModel.java`
- `persistence/session/GameSessionRuntime.java` where slot-5 source evidence binds the exact revised bytes
- E3C.9 Phase, this Phase, ADR, and `docs/architecture/gaps.md`

## Acceptance Criteria

1. A trusted new Career ledger begins with empty archive and empty tail at sequence zero.
2. Each Career audit write that evicts a tail row preserves that exact immutable `AccountMutationResult` in archive order; Legacy/Sandbox retention and settlement audit values are unchanged.
3. All 37 account owners validate archive + tail as one sequence-1 prefix with no gap, duplicate, identity mismatch, high-water mismatch, or discontinuous account state. Existing self-trades keep their two raw rows and are pair-validated over the combined start/final state, including at the archive/tail boundary.
4. Reservation failure occurs before account balances change. Multi-account settlement reserves capacity for every affected ledger before the first balance write. Uncertain post-write failures fail closed and cannot be represented as complete.
5. Slot-5 encode/decode/round-trip and detached restore preserve archive values, retained tail values, account state, and high-water; restore readback matches the exact owner bytes.
6. Existing 1,000-row live tail and whole-envelope limits remain unchanged; oversized encoded payload is rejected. No new save/load route is exposed.
7. Production compile succeeds and independent narrow review reports no unresolved P0/P1. Per current user instruction, do not add or run tests or invoke the continuation diagnostic.

## Test Strategy / Expected Evidence

- Run only `mvn -q -DskipTests compile` after implementation.
- Request an independent narrow review of account writer preflight, multi-ledger locking, archive/tail validation, codec limits, restore readback, and scope.
- No tests, diagnostic round-trip, save/load, or UI work in this Phase. Record all dynamic gates as not run.

## Risks

- Multi-account settlement can partially write balances if an unexpected failure occurs after the first write; reservation and existing fail-closed handling must cover this boundary.
- Archive grows for the lifetime of Career and may exceed the existing 128 MiB envelope limit; this Phase must reject oversized candidates and cannot claim 30-day capacity.
- Existing source that already lost rows cannot be reconstructed and must remain incomplete.
- The new slot-5 schema is not backward-readable by the current decoder; Career storage is unsupported, so there are no supported durable saves requiring migration.

## Rollback

Disable this Career capture/restore extension while preserving running session archive values and any valid files. Do not discard archive values or overwrite a newer archive-bearing format with an older slot-5 payload. Keep Career storage disabled.

## Open Questions

None. The account archive row is the existing immutable `AccountMutationResult`; participant identity is supplied by the established 37-slot roster at capture. Transaction archive and crosswalk decisions are separate follow-on work.

## Implementer Boundary

Only slot-5 Career ledger/archive capture, codec, restore/readback, and required documentation may change. Do not modify slot 36, player trade history, UI, Legacy/Sandbox semantics, or persistence enablement.
