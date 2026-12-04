# Phase 3B.10 E3A.7：Career session listener 註冊拒絕

## 狀態

`DONE_WITH_RESIDUAL_RISK`。AC 1–5 通過 source-only reconciliation；Terra Max 獨立複審未發現 P0/P1，並記錄一項 out-of-scope P2 UI 注入風險。依 Phase Test Strategy 未執行測試；runtime denial、Legacy callback parity、非原子註冊語義與 UI 注入行為均保留為 residual。本 child 不代表 E3A.7 Gate A/B 或 Career publish 完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_SESSION_LISTENER_REGISTRATION_DENIAL`

## Goal

Career caller 無法在 session root 註冊可於 publish 時取得 old/new live `StockMarketModel` 的 callback。

## In Scope

- 在 `GameSessionRuntime.addSessionListener` 保留 listener null check 順序，並以 current model 的 final-backed Career information route 判斷。
- Career route 在 `listeners.addIfAbsent` 前拋出 `IllegalStateException`；不新增 Career typed notification。
- 記錄 E3A.7 parent Phase、兩份 lifecycle／information ADR、owner inventory 與 gaps 的實作狀態。

## Out of Scope

- 改 `SessionListener` descriptor 或 `notifyPublished` 對 Legacy／Sandbox 的行為。
- Career publish、restore、存讀或可信 publication；這些仍由 E3C gate 關閉。
- 建立 typed generation-bound UI/event notification、listener drain 或 close/publish quiescence protocol。
- Controller／View 遷移、原生 UI、Gate B 或 E4 gameplay loop。

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)：Career `SessionListener` 不得把 old/new live model 傳給一般 caller；可信 Career publish 必須改用不暴露 model 的通知契約。
- [Career lifecycle callback boundary ADR](../architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md)：Legacy V1/V2 publish 維持原路徑；未來 Career publish／generation notification 需獨立定義。
- [Career E3 capture/durability ADR](../architecture/adr-career-persistence-e3a.md)：Career restore/publish 在完整 continuation 與 strict backend proof 前維持關閉。

## Dependencies

- `GameSessionRuntime.current` 已建立於 runtime constructor 完成前；Career route 由模型的 constructor-fixed final accessor 回報。
- Career `publish` 與 persistence 仍 fail closed；Career Controller／UI 尚未作為正式入口。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：public listener registration boundary。
- `docs/architecture/adr-career-information-boundary-e3a7.md`、`docs/architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md`、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E3A.7 parent Phase 與本 Phase 文件。
- Public method descriptor 不變；Career registration 行為改為拒絕；Legacy／Sandbox／restored Legacy 相容路徑保留。

## Acceptance Criteria

1. `Objects.requireNonNull(listener, "listener")` 仍先於 Career route check，Career call 在任何 list mutation 前拒絕。
2. GENERAL／Legacy／Sandbox 仍將 listener 加入既有 CopyOnWrite list，保留 current publish callback contract。
3. Career caller 不再透過 public registration 在後續 publish callback 接收 live models；此 Phase 不宣稱 Career publish 已支援。
4. 未新增 caller callback、model identity oracle、typed publish authority 或 UI path。
5. E3A.7、E3、E4 仍依各自 gate 驗收，不由本 Phase 宣告完成。

## Test Strategy

- 依使用者「不要過度驗證」要求，不新增或執行測試。
- 執行 production compile、來源檢查 listener validation／Career guard／list mutation 順序，以及 scoped diff/whitespace check；不啟動 UI 或 publish 流程。
- Runtime Career rejection 與 GENERAL publish callback 動態相容性未驗證。

## Expected Evidence

- Source check 確認 null check → fixed Career route denial → list insertion 的順序。
- Callsite inventory 確認目前 production listeners 僅屬 legacy Controller／TradingDesktopPanel；Career UI／publish 尚未啟用。
- Production compile 成功；獨立 Reviewer 無未解 P0／P1。

## Risks

- 未來若建立 Career publish，舊 listener 仍不適用；必須新增不暴露 live model 且 generation-bound 的 typed notification，並遷移正式 Career consumers。
- listener registration 與 Legacy publish 既有併發語義不變，但未做動態併發或 callback 測試。
- `GameSessionRuntime.java` 有既存 dirty hunks，無法由 Git HEAD 單獨重建本 Phase 的乾淨 baseline。

## Rollback

不得單獨回退 Career guard 並保持 Career publish 關閉之外的任何聲明；若要回退，仍須維持 Career publish fail closed，避免 raw callback 成為可用出口。

## Open Questions

- 無新增產品規則。E3C／Career application integration 須決定 typed publication notice、generation ownership 與必要 drain/quiescence contract。

## Implementer Boundary

僅限 listener registration guard 與追蹤文件。不得改 `notifyPublished`、publish transaction、Legacy listener 或 Career persistence gate。

## Implementation Evidence

- Production compile 成功；source check 確認 null validation 先執行，Career fixed route 在 list insertion 前拒絕。
- 當時未新增或執行測試；runtime denial、Legacy callback parity、publish 競態尚未驗證，因此該次實作證據將 Phase 留在 `PENDING_ACCEPTANCE`。後續 source-only review 見下方。

## Source-only Acceptance Review (2026-11-13)

依本 Phase 明定的不新增或執行測試範圍，完成 AC 1–5 的 source/callsite reconciliation，沒有修改 production：

1. **PASS — source.** `addSessionListener()` preserves `Objects.requireNonNull` first, checks the current model's fixed Career information route second, and calls `listeners.addIfAbsent()` only after the denial branch.
2. **PASS WITH RESIDUAL — source.** GENERAL／Legacy／Sandbox retain the existing listener-list insertion and `SessionListener` callback signature carrying old/new models plus generation. Runtime parity and complete pre-Phase source comparison were not exercised; `GameSessionRuntime.java` is untracked in the broader worktree.
3. **PASS WITH RESIDUAL — source.** A Career runtime cannot register through this API. This does not establish a future Career publish contract: registration check and insertion do not hold the root lifecycle lock, while current Career publish/restore-origin transitions remain gated.
4. **PASS WITH BASELINE LIMIT — source.** The guard adds no callback or model identity argument and no typed publication authority. Existing public UI injection remains out of scope and is recorded below as a P2 follow-up.
5. **PASS — scope.** Career publish stays disabled; no Gate A/B, E3, E4, persistence, or UI completion claim is made.

**Independent Terra Max review:** P0=0, P1=0, P2=1, P3=0. The P2 is an out-of-scope public Career UI injection path: `MainView.installProductionTradingDesktop()` removes/closes the existing formal panel before constructing `TradingDesktopPanel`; a direct Career runtime injection can then throw from `addSessionListener()` after `buildUi()` and before the refresh timer starts. No UI/runtime test was run. Record this for the deferred UI integration work; do not change the UI in this child.

Residuals: runtime Career rejection and Legacy/Sandbox callback parity were not executed; the registration check/list insertion is not atomic with publication and must be redesigned with generation/synchronization rules before Career publish can open. `TradingDesktopPanel`/MainView direct Career injection behavior is source-only and remains a P2 follow-up. No tests, full Maven suite, publish flow, or UI were run.
