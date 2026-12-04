# Phase 3B.10 E3B.11 — Career Identity / Trading-Day Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_11_CAREER_IDENTITY_DAY_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

新增 revision 1 trusted Career owner-only DTO，保存 identity、交易日、logical clock、close result 與 root pacing 的原始權威狀態。只提供 quiescent copy，不接 all-owner frame 或存檔。

## Architecture Decision References

- `docs/architecture/adr-career-day-lifecycle-e0.md`：已採納 phase、1,200 logical ticks、root pacing 與 E2 close/next-day contract。
- `docs/architecture/adr-career-exact-continuation-e3b.md`：owner manifest、root/model capture boundary，以及 E3B 不包含 E3C close checkpoint。
- 沿用既有決策，不新增或修改 ADR。Career storage 維持 `UNSUPPORTED`。

## Dependencies

- E0/E2 採納的交易日、1,200 tick phase map 與收盤規則。
- E3B.1 trusted Career identity/origin、E3B.9/E3B.10 root/model owner capture precedent，以及本 Phase 使用的 root/model lifecycle boundary。
- E3B.11 只複製本 owner；其他 owner、all-owner consistency、save/load/restore 仍未完成。

## Affected Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/CareerIdentityDayOwnerSnapshot.java`：新增 immutable revision 1 owner DTO。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：typed clock copy、quiescent gate 與 model-side one-use permit。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：root-side permit 與 internal capture route。
- `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`：同步 owner 狀態與殘留。
- 不改 E0/E2 runtime contract、Career query、Legacy/Sandbox 行為、all-owner frame 或 persistence capability。

## In Scope

- Owner kind `CAREER_IDENTITY_DAY`、stable instance `PRIMARY`、revision 1；metadata 固定 `PRESENT`、production continuity `UNKNOWN_UNPROVEN`、history coverage `INCOMPLETE`。
- Capture identity/stamp：CareerId、generation、trusted-factory origin、day、phase、completed trading ticks、phase epoch、simulation tick。
- Model owner values：`CareerLogicalClock` epoch 與 zone ID、每日 had-trade/last-trade-price、previous-close reference、admission receipt high-water、simulation speed，以及明確表示 `NO_CLOSE_RESULT` 或原樣保存的 completed close result/summary。
- Root pacing values：`running` 與 `resumeAfterCareerPause`；不保存 scheduler、future 或 thread handles。
- Root/model one-use, thread/model/generation/stamp-bound capture permits；使用 typed logical-clock copy seam。

## Out of Scope

- `CLOSE_PENDING_START`、逐筆撤單 checkpoint、close 中途恢復與任何 `CLOSE_PENDING`/`IN_DOUBT` capture；這些屬 E3C。
- Career save/load/restore/publish、all-owner frame、UI、PlayerResearch、NPC actor state、其他 owner DTO。
- 改動 E0/E2 day transitions、close rules、tick schedule、speed semantics、Legacy/Sandbox behavior 或既有查詢契約。
- 把 scheduler/future/thread 等執行期 handle 當成 continuation state。

## Source Boundary

- `CareerTradingDaySnapshot` 只供目前查詢，不是 exact owner DTO。
- `CareerLogicalClock` 的 epoch 是基準時間；`instant()` 回傳 epoch 加 logical tick，不能用來反推 epoch。只能由 typed internal state copy 讀取 epoch 與 zone ID。
- 捕捉沿 root lifecycle lock → model lifecycle lock → model-owned scalar/clock state；不取得 OrderBook、account 或 actor lock，不呼叫 callback，也不推進 tick/phase。
- Trusted capture 必須經 `GameSessionRuntime.withRootOwnedSession` 及既有 model quiescent/failure gate。非 trusted/active Career、未完成 bootstrap、restore/detached/retired/closed、in-flight admission/publication、freeze/未解決 failure、close progress/doubt 均拒絕。若前次 close retry 留下 failure reason、但目前 close result 已成功完成，共用 gate 視為已解決的歷史訊號，不阻擋目前 completed-close capture。
- `CLOSE_PENDING` 一律拒絕；close result 僅允許明確無結果，或與本日 `AFTER_MARKET`／前一交易日相符的 `COMPLETED` summary。`RETRY_REQUIRED`、`RECONCILIATION_FAILED`、`IN_DOUBT` 與 result/phase 不一致均拒絕；不序列化 Throwable。

## Acceptance Criteria

1. DTO 保存上述 identity/stamp 與 owner values，metadata 固定且 history coverage 明示 `INCOMPLETE`。
2. Clock epoch/zone 來自 `CareerLogicalClock` typed copy；不得由當前 instant、wall clock 或 tick 推算。
3. Root/model permits 綁定 active trusted Career、exact model、generation、thread 與完整 day/tick stamp，單次消耗並在 `finally` revoke。
4. Capture 在一個 root→model lifecycle cut 複製原值，不執行 tick、phase transition、close sweep、restore、callback 或 I/O。
5. Phase/tick 驗證符合 E0/E2：PRE_MARKET=0；OPEN=0–179；INTRADAY=180–959；LATE=960–1199；CLOSE_PENDING/AFTER_MARKET=1200。
6. 只接受無 close result，或 valid completed summary；CLOSE_PENDING、未完成 close status、未解決 close doubt/progress/failure、freeze、publication/settlement failure 與 in-flight 狀態皆 fail closed。先前 retry 的 failure reason 若目前 close 已完成，依共用 gate 視為歷史訊號，不阻擋 capture。
7. Receipt high-water、day outcome/previous close、speed、root running/resume intent 保留各 owner 原值，不由其他 owner 推導；scheduler handles 不保存。
8. 不改現行 day/runtime/query contract，不接 all-owner frame 或 persistence；Career storage 仍 `UNSUPPORTED`。

## Verification Boundary

依使用者指示避免過度驗證，這個 Phase 不新增或執行 tests/build/compile/Maven/UI。預期證據為 AC1–AC8 source review、獨立 Reviewer 結論與限定範圍 whitespace check；permit/lock 動態行為、phase/tick runtime parity 與 root scheduler restart semantics 記為 residual，後者由 E3C 決定，不在此猜測。

## Implementation / Review Evidence

| AC | 結果 | 證據 |
|---|---|---|
| AC1 | PASS | DTO 保存 trusted identity/stamp、owner values 與固定 metadata；history 明示 `INCOMPLETE`。 |
| AC2 | PASS | Epoch/zone 來自 `CareerLogicalClock.captureState()` typed copy，未由 `instant()` 或 tick 推算。 |
| AC3 | PASS（source-only） | Root/model one-use permits 綁定 active trusted Career、model、thread、generation 與 stamp，並在 `finally` 撤銷。 |
| AC4 | PASS（source-only） | capture 在 root→model lifecycle cut 複製欄位，未推進 tick/phase、close sweep、callback、restore 或 I/O。 |
| AC5 | PASS | DTO 與 model 均驗證 phase/tick 區間；`CLOSE_PENDING` 拒絕。 |
| AC6 | PASS | 只接受 day 1 無 close result 或日別相符的 completed close；retry 後成功留下的歷史 failure reason 不再誤擋已完成 close。 |
| AC7 | PASS | Receipt high-water、每日成交摘要、前收、speed、running/resume intent 原樣保存；不保存 scheduler handles。 |
| AC8 | PASS | 未接 all-owner frame 或 persistence；Career storage 維持 `UNSUPPORTED`。 |

Independent source Reviewer confirmed AC1–AC8 with no unresolved P0/P1/P2/P3. The initial AC6 P2 was corrected and re-reviewed. Scoped whitespace scan found no trailing whitespace in the new DTO/Phase and edited implementation ranges. No tests, build, compile, Maven, UI, or dynamic lock/permit checks were run, following the user's request to avoid over-validation.

### Residual Risk

Permit/thread/lock runtime behavior, dynamic phase/tick parity, and Legacy/Sandbox parity remain unverified. Captured root pacing intent does not define scheduler restart; E3C owns that decision. Career save/load/restore/publish and the playable multi-day continuation remain incomplete.

## Risks / Rollback

- 把 `CareerTradingDaySnapshot` 當完整 owner，或用 `instant()` 推算 logical-clock epoch，會遺失 exact state。
- 將 CLOSE_PENDING 當一般 quiescent state 會混淆 DTO copy 與 durable close checkpoint。
- Root `running`/resume intent 僅原樣保存；恢復時是否啟動 scheduler 留給 E3C。
- 回退只移除 E3B.11 DTO、clock typed-copy seam、root/model capture permits/routes 與本 Phase 文件更新；保留 E0/E2 day runtime 與 E3B.1–E3B.10，Career persistence 繼續 fail closed。

## Open Questions / Implementer Boundary

- 無待決產品值；E3C 決定 restore 後如何使用 root running/resume intent。
- 若 active Career clock 不是 `CareerLogicalClock`，或 capture boundary/lock ownership 不符既有 root→model 決策，停止該路徑並回報。
- 只實作 identity/day owner DTO、typed clock copy、trusted capture route 與此 Phase 文件/inventory/gap；不得擴大到 close checkpoint、all-owner frame、E3C 或 UI。
