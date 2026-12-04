# ADR：Career root-owned model shutdown

## 狀態

已採納工程決策；實作由獨立 E3A Phase 追蹤。本決策不開啟 Career persistence、publish、正式啟動或 UI。

## Context 與現況證據

- `GameSessionRuntime` claim Career model 後，保留原 model 參考的呼叫端仍可直接呼叫公開 `retireSession()` 或 `close()`，令 ACTIVE root 指向已退休 model，或清除 model 持有的 actor/runtime 狀態。
- `GameSessionRuntime.closeLocked()` 目前先停止 root scheduler、將 root 設為 `RETIRED`，再 detach 成交 route、retire 並 close model。
- 既有 [Career model lifecycle callback ADR](adr-career-model-lifecycle-callback-boundary-e3a7.md) 僅允許 `RETIRED` 用途的 lifecycle permit 執行既有成交 route detach；不得藉此擴大一般退休操作權限。
- `StockMarketModel.close()` 在資源清理開始前設定 `closed=true`，因此此旗標不能單獨證明 cleanup 已完成。
- `UserAccount.mutate()`／`settleTrades()` 只取得 `CareerAccountMutationGate` shared lease，不取得 model lifecycle lock；shared lease 彼此可並行，不能當作退休屏障。關閉 `OrderBook` 時不可持有 gate lease，也不可持有 model lifecycle lock。
- Root constructor 在 claim 成功後仍可能配置初始狀態或啟動 scheduler 失敗；若只新增 direct close guard，可能留下沒有可用 Runtime、又拒絕外部清理的半初始化 model。

## Constraints

- Career 路由判斷使用 constructor-fixed、non-virtual `isCareerInformationRestricted()`；不得依賴可覆寫且讀取 mutable origin 的 `isCareerSession()`。
- 維持 root lifecycle lock → model lifecycle lock 順序。Checkpoint admission 失敗時，不得改變 scheduler、subscription、root 或 model state。
- Legacy、Sandbox、detached restore 與 V1/V2 Legacy publish 的現有行為保持相容。
- 不變更交易撮合、帳務、存檔 wire、Career persistence、Career publish、正式 Career 啟動或 UI。

## Decision

1. **專用 shutdown authority。** Runtime 僅在持有 lifecycle lock 且 root 為 `ACTIVE` 時簽發一次性 shutdown permit。Permit 綁定確切 root、model、generation、呼叫執行緒與 shutdown 用途。Model 以 `final` 專用 bridge 驗證及消耗此 permit；一般 `ACTIVE_OPERATION` 權限不得取得 shutdown 能力。既有 `RETIRED` permit 仍只允許成交 route detach。

2. **Exclusive retirement admission。** 在 root → model lock 範圍內，按固定 Career 路由取得專用 exclusive retirement lease。此操作禁止從 shared lease 升級；write lock 會等待既有帳務寫入結束。只有 gate 為 `OPEN` 且沒有 active capture 才准入；`CHECKPOINT_PENDING`／`COMMIT_UNKNOWN` 拒絕且不改 root、model、scheduler、route 或 gate 狀態。准入後持有 exclusive lease 到 root/model retirement marker 完成，並將 gate 單向轉為 `RETIRED`；之後所有 shared mutation admission 都拒絕。釋放 exclusive lease 與 model lifecycle lock 後，才可取得 OrderBook engine lock 做 cleanup。

3. **退休與 cleanup 順序。** Exclusive admission 成功後，root 進入 `RETIRED`，停止 root scheduler，趁 model 尚未 retired 時 detach 現有玩家成交 route，並在 `finally` 將 model 與 gate 標為 retired。Route detach 或停止工作發生失敗時，仍盡力完成其餘安全清理並保留主要及 suppressed errors。釋放 exclusive lease 與 model lock 後，再於 root lock 仍持有時執行 `OrderBook.close()` 及其他 model resource cleanup。`UserAccount` 目前在取 gate 前已釋放 account monitor，ledger mutation 未回呼 root/model；Career OrderBook admission 在未持 model lock 時先拒絕，這些是鎖序成立的前提。已在鎖外開始執行的 consumer 不保證 drain 完成。

4. **Public model lifecycle guard。** 已由 root claim 且固定為 Career 路由的 model，在 root cleanup 成功前拒絕外部直接 `retireSession()`／`close()`。未 claim 的 Career model 保留既有直接關閉能力；Legacy／Sandbox、restore 與 Legacy publish 不受影響。Root 成功完成 shutdown 後，額外 `model.retireSession()`／`model.close()` 可無作用返回，以相容既有 idempotency 與 try-with-resources 順序。判斷必須依專屬 cleanup-complete 狀態，並在變更欄位前 return；不得只看 `closed` 或 `sessionRetired`。

5. **Constructor claim failure。** Constructor 自 claim 開始到 root scheduler 成功啟動，或失敗清理完成，連續持有 root lock；claim permit 在 catch/cleanup 後才撤銷。Model 記錄成功 claim 的確切 permit identity；只有該 constructor 在持有正確 root/model locks 時，能單向退休並清理自己尚未成功建構的 claim。若 claim 因 model 已由其他 root 擁有而失敗，不得影響既有 owner。Scheduler 啟動失敗時，先取消已建立的 root scheduler，再於釋放 root lock 前處理本次 claim。

6. **Cleanup completion 與 failure。** Model 明確追蹤 cleanup completion/failure；`closed` 不代表清理成功。只有所有必要 cleanup 成功，Runtime 才能進入 `CLOSED`，且後續 `model.close()` 才是安全 no-op。Cleanup 失敗時，Runtime 保持 `RETIRED`、不得恢復玩法或假報 `CLOSED`；後續 `Runtime.close()` 明確重報先前失敗。除非另有可證明各元件 idempotency 的決策，本 Phase 不自動重試部分 cleanup。

## Alternatives

- 將所有 ACTIVE lifecycle bridge 暫時賦予 shutdown 能力：會使一般可重入操作取得過大權限，不採用。
- 擴大 RETIRED generic permit，允許任意 retirement/close：違反既有 detach-only 限制，不採用。
- 只修正 Runtime close、不拒絕原 model reference 的 direct calls：仍留有繞過 root owner 的入口，不採用。
- 在持有 model lifecycle lock 或 shared lease 下呼叫 `OrderBook.close()`：會反轉既定鎖序，不採用。

## Trade-offs

專用 permit、cleanup 狀態與 constructor 失敗處理增加生命週期程式碼，但可明確區分 admission 拒絕、已退休但清理失敗，以及完整關閉。失敗後保留 RETIRED 可避免不完整 model 被重新使用；該狀態不代表資源 cleanup 成功。

## Migration

1. 增加 shutdown-only permit/bridge、constructor claim cleanup authority 與 gate exclusive retirement lease/terminal state。
2. 將 Career Runtime shutdown 遷移至專用 bridge；保持 Legacy/Sandbox close 與 Legacy publish 路徑。
3. 增加 model direct `retireSession()`／`close()` guard 及 cleanup completion/failure state。
4. 以定向測試驗收拒絕、正常關閉、gate pending、claim collision、constructor failure cleanup 與 Legacy/restore/publish 相容性。

## Compatibility

- 未 claim 的 Career model 仍可直接 close/retire。
- Root 成功關閉後，既有 `try (model; runtime)` 的反向 close 次序保持安全。
- Legacy、Sandbox、detached restore 以及 V1/V2 Legacy publish 不改既有 lifecycle 行為。
- Cleanup failure 不會回復到 ACTIVE，也不會被 `closed=true` 誤判為成功。

## Rollback

若 permit、lock order、constructor cleanup 或 close state 不符合本決策，保持 Career root 路徑 fail-closed，且不重新開放已 claimed Career model 的外部 direct close/retire。Legacy、Sandbox、restore 與 V1/V2 Legacy publish 保持可用；Career persistence/startup 維持關閉。

## Reopen Trigger

若引入 Career restore/publish、root transfer、多 root ownership、跨執行緒 permit、checkpoint 可在 model lock 外開始，或要求 cleanup 自動重試，重新審議本決策。

## 後續 Phase 限制

本 ADR 只封閉 root-owned Career model 的 retirement/close ownership；不代表 E3A owner inventory、E3A.7 Gate A/B、Career persistence、Career 啟動或可玩循環完成。相關實作與驗收由 E3A root shutdown Phase 追蹤。
