# Phase Report：3B.8E.1 — 匿名玩家活動推測與注意力

## 狀態

- **IMPLEMENTED / INDEPENDENT REVIEW PASS**；無未解決 P0／P1。
- 原生 UI 與 restore-first 使用者入口依使用者要求延期；沒有啟動應用或進行 UI 驗收。
- 完整 G-06 初值與匿名推測規則依已採納提案實作；目前未經實際遊玩平衡校準。

## 已完成

1. 新增可調的 `AnonymousPlayerActivityConfig` 與 bounded `AnonymousPlayerActivityRuntime`。Runtime 僅讀取 owner-free 公開活動 frame，依 side／價格／數量相似度分群，計算窗口分數、信心、Attention、 inactivity 衰減與單次 pending quantity effect。
2. 明確區分 `AVAILABLE` 與 `UNAVAILABLE`。既有 `ActorObservation` 建構式保持 unavailable；實際 OrderBook pre-decision frame 在老王路徑明確標為 available。G-06 cognition 獨立於預設 `LEGACY`／`BELIEF_OFF`。
3. 新 production session 在初始化前設 G-06 sticky latch；目前 `BEGINNER`、`PRO`、`SANDBOX` 三種新場次皆啟用。Restore factory 建立永久 G-06-off 的 restoring candidate，完成 detached restore 後仍不得發布到已 latch root。
4. G-06 場次的 capture、save、root-bound read/load、restore-into-root 與 publish 在 DTO、codec、repository 或 root reference mutation 前拒絕。V1/V2 restored-origin 仍 G-06-off；model 與公開子元件的 restore-only mutation（含 RNG topology prepare）限於 restoring lifecycle。
5. Attention effect 只縮減 Lao Wang 已有 intent 數量；包括 `RISK_OVERRIDE`。零數量會略過並消耗 effect；正數使用既有 RetailInvestor／Strategy／OrderBook execution pipeline。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| AC1 匿名邊界 | PASS | `PublicMarketActivityJournalTest` 驗證事件只含匿名純量／enum 欄位；runtime 只接受 `PublicMarketActivityFrame`，測試 fixture 把多個外部來源標籤留在 runtime 外，仍可形成同一 side 假設。 |
| AC2 可用性 | PASS | `ObservationBoundaryTest` 驗證舊建構式為 unavailable、明確 frame 為 available；`StockMarketModelG06LifecycleTest` 驗證預設 Legacy／Belief-off 的真實 tick 消費 OrderBook frame。 |
| AC3 去重與完整性 | PASS | `AnonymousPlayerActivityRuntimeTest` 覆蓋重疊 frame、sequence high-water、unavailable 與不完整窗口不更新；runtime 使用完整窗口與 drop metadata gate。 |
| AC4 候選與信心 | PASS | 定向測試覆蓋門檻、low／medium／high 分帶、price 相似度 tie-break、每側候選上限淘汰，以及晚到事件仍依其 logical tick 決定最近活動淘汰順序。 |
| AC5 Attention | PASS | 定向測試覆蓋加權增量、40 門檻 pending effect、首個衰減發生於 24 個完整 idle ticks，以及不完整／unavailable 不推進 inactivity。 |
| AC6 OrderIntent 效果 | PASS | `StockMarketModelG06LifecycleTest.modelOwnedObservationAttentionAdjustsLaoWangIntentThroughRealOrderBook` 以模型持有的 G-06 runtime 達成 Attention 門檻，再經 Lao Wang 的既有 intent adapter 和真實 OrderBook 路徑確認數量減半；runtime 測試另覆蓋 side／type／price／reason 保留、`RISK_OVERRIDE` 與零數量略過。 |
| AC7 Session lifecycle | PASS | lifecycle 測試覆蓋三個現行 production mode default-on、無效設定拒絕、不可由 mode 切換解除，以及 G-06-off detached restore candidate。 |
| AC8 Persistence | PASS | repository spy 驗證 save/read/load 在 repository I/O 前拒絕且 generation 不變；模型 capture、root publish、正式模型子元件及 `prepareDetachedRngTopology` 的 restore-only mutation guard 有定向測試。 |
| AC9 可重現玩法證據 | PASS | 固定、無 owner 的公開活動序列送入同一個 production model 持有的 runtime；注意度達標後經 Lao Wang intent adapter 與真實 OrderBook 下單路徑。未硬編成交或價格結果。 |

## 驗證

- `mvn -q -DskipTests compile`：通過。
- 定向 Maven 測試：`AnonymousPlayerActivityRuntimeTest`、`ObservationBoundaryTest`、`StockMarketModelG06LifecycleTest`、`GameSessionPersistenceServiceG06GateTest`、`PublicMarketActivityJournalTest`、`LaoWangActorContinuationTest`、`GameSessionSnapshotRestoreTest`：最終 P2 修正前 37/37 通過，含同模型 runtime 到實際 OrderBook 的整合案例及正式子元件 restore guard；修正後另跑 `AnonymousPlayerActivityRuntimeTest#lateEventKeepsItsLogicalTickForCandidateEvictionRecency`，1/1 通過。
- `GameSessionSnapshotSchema2ValidationTest#schemaTwoUsesPublicCodecWhileLiveCaptureRemainsGated`：1/1 通過；確認 validation-only schema 2 codec 仍可用，而 G-06 live capture 維持拒絕。
- 最終修正後定向回歸：`StockMarketModelG06LifecycleTest#liveG06ModelCannotRebuildEliteTopologyFromDetachedRngSnapshot` 1/1、`GameSessionSnapshotRestoreTest` 6/6、`AnonymousPlayerActivityRuntimeTest#lateEventKeepsItsLogicalTickForCandidateEvictionRecency` 1/1 通過。
- `GameSessionSnapshotSchema2ValidationTest` class-level run 中，`terminalAndClearedGoalProgressRetainsItsPreFillSampleAcrossRestore` 仍因測試 bridge 在 restore 完成後呼叫 restore-only API 而 error；正式 gate 正確拒絕非 RESTORING model mutation。這是未修 fixture 的測試限制，尚未由本 Phase 修正。
- `git diff --check`：範圍內通過；Windows 工作樹既有 LF 檔案顯示換行轉換提示，沒有執行全域換行正規化。
- 沒有執行完整 Maven suite、長時間 soak、實際遊玩平衡測試或原生 UI 驗收。

## 剩餘風險與延期

- G-06 在新 production 場次一開始就 latch，所以該場次不能存檔，也不能從該 live root 載入／發布另一場次。跨存檔延續須另做 exact continuation；目前 app 缺少 restore-first bootstrap。
- 32／12 ticks 等初值未由實際遊玩校準；匿名活動可能混合多名角色並錯認玩家，這是採納規則的預期風險。
- `RISK_OVERRIDE` 的 intent 也可能被縮量或縮到零；這是已採納的行為規則。
- 獨立 Terra Max Reviewer 已完成全 Phase 複審並 PASS，無未解 P0／P1。Schema 2 class-level 測試 fixture 的已嘗試失敗如上記錄；不應為通過該舊 fixture 而放寬 restore authority。

## Rollback

停用 G-06 cognition 與 intent adapter 需另開明確修訂；已 latch 的 session 不得解除 persistence gate。安全回退為結束該場次並建立新 session。此 Phase 未改 OrderBook 撮合價格規則。
