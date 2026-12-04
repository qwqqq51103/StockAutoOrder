# Phase 3B.7A — 玩家本人成交回顧實作紀錄

## Phase 狀態

- Phase ID：`3B.7A`
- 狀態：後端實作完成，定向驗證通過；Reviewer 全 Phase re-review 通過，無未解 P0／P1。
- 架構依據：[ADR：玩家本人成交回顧](../architecture/adr-player-trade-research-evidence-3b7a.md)。
- UI：未修改 Swing 畫面；新來源尚無正式畫面入口，原生 UI 驗收留到最後。

## 實作範圍

- 新增獨立的 `PlayerResearchTradeEvidenceOption`、`PlayerResearchTradeEvidenceSnapshot`、`PlayerResearchTradeEvidenceView` 與對手方標籤狀態。快照只保存 generation、交易 ID、標的、玩家方向、成交價量、tick、bounded 顯示標籤及其未知／未驗證／截斷狀態。
- 研究工作區列出目前可用的本人成交回報；已附加快照與公開轉折證據分開投影，並合計受每假設 32 筆上限約束。
- 新增共用的最近 100 筆玩家成交窗口，供既有成交投影與回顧來源使用。回顧來源只保留唯一 ID、live `PersonalAI` 單邊歸屬、有效價量與非負 tick 的紀錄；restored、非本人、雙邊本人、無效或不唯一來源 fail closed。
- `GameSessionRuntime` 的新 query／attach／remove 使用 `withCurrentSession(expectedGeneration, ...)`。附加前重新查詢目前窗口；研究命令經既有 `FormalTradingCommandGateway`，新增與移除均遞增 research revision。
- 成交 journal 仍為 bounded、事後記錄來源，不保證涵蓋每一筆已結算 fill；新功能不讀 attribution sidecar、不推論對手方身份、不改模擬或交易狀態，也不增加 Persistence V1 欄位。

## Acceptance Criteria 與證據

| AC | 結果 | 證據 |
|---|---|---|
| 1. 目前 generation、可見窗口、live 本人側、有效欄位及唯一 ID | PARTIAL | 共用 `PlayerTradeHistoryWindow` 確保同最近 100 筆窗口；定向測試覆蓋實際窗口淘汰、重複 ID、NPC 對 NPC 成交及玩家自成交。Load 後觀察到沒有新場次 option，但 saved ID 的 `actor.personal`／window fallback `PERSONAL` 差異可能令記錄先被窗口過濾，故 restored exclusion 分支未直接測到。負值 tick／無效價量的 live `Transaction` 無法由正常 OrderBook 路徑產生，本 Phase 未注入偽造 journal record；filter 條件經 source review 確認。 |
| 2. Query／attach 在 lifecycle 邊界重驗 generation 與來源 | PASS | query、附加、移除皆由 `withCurrentSession(expectedGeneration, ...)` 包住；attach 使用當前可見窗口重新尋找候選。測試覆蓋 stale source generation、超出實際 100 筆窗口及重複 ID，拒絕後 revision 不變。 |
| 3. 附加值為 detached immutable snapshot | PASS | private trade DTO 僅有 scalar／enum 欄位；不保留 `Transaction`、`Order`、`Trader`、帳戶或 attribution reference。 |
| 4. 手動角色、註記、去重與共用容量 | PASS | notebook 測試覆蓋 `SUPPORTS`／`CONTRADICTS`／`CONTEXT` 所用型別、去重、公開與私人合計 32 筆上限及移除。 |
| 5. Revision 與淘汰後快照 | PASS | notebook 測試確認新增／移除各遞增 revision；選項離開窗口後快照保留並標記 `sourceCurrentlyRetained=false`。 |
| 6. Load 邊界及無存檔欄位 | PASS | runtime 測試確認 successful publish 清空私人回顧、pre-commit Load failure 保留私人回顧；新 runtime generation 1 初始研究為空。本 Phase 不新增或宣稱存在 in-process New Game route；既有 3B.4 ADR 的 reset 是未來 route 的設計限制。本 Phase 未修改 snapshot／codec。 |
| 7. 不改交易及市場狀態 | PASS | gateway integration 前後比較玩家與做市商帳戶快照、價格、simulation tick、買賣委託 ID 與成交筆數；附加／移除後皆相同。其他 NPC cognition internals 以 source review 確認未被觸及，未另取 snapshot。 |
| 8. 私人來源與未驗證標籤界線 | PASS | DTO 與 runtime 路徑未建立 public transition 或 actor mapping；notebook 測試覆蓋兩種未知 fallback、Unicode code point 截斷與未驗證狀態。 |
| 9. 無 UI 修改與可操作性宣稱 | PASS | 本 Phase 沒有 Swing component／layout／timer 變更；報告明示正式畫面尚無入口。 |

AC 範圍證據以本報告「實作範圍」列出的本次檔案為準。本次沒有編輯 `view/` 下的檔案；工作區另含既有 untracked 檔案，`git diff --check` 不會涵蓋它們，因此不以該命令宣稱完整 diff 或全部 UI scope audit。

## 驗證

只執行直接相關的三個測試類別：

```text
mvn -q "-Dtest=PlayerResearchNotebookTest,GameSessionRuntimePlayerResearchTest,FormalTradingCommandGatewayTest" test
Tests run: 28, Failures: 0, Errors: 0, Skipped: 0
```

另執行同三個 class 中的兩個新負向測試時，舊版 Surefire 對多 method selector 發生自身 `StringIndexOutOfBoundsException`；改跑整個 `FormalTradingCommandGatewayTest` 後該 class 的 `11/11` 通過，最終三個 class 合併結果為 `28/28` 通過。

未跑全專案 Maven suite、replay 比對、長跑矩陣、原生 UI 或手動畫面驗收。Replay 預期只比較交易經濟欄位與命令結果；本次以 source review 確認 UUID locator 未輸入模擬決策，未執行獨立 replay test。實作依據、差距與剩餘限制見 [architecture gaps §2.29](../architecture/gaps.md)。

## 剩餘風險、Rollback 與 Review Gate

- Bounded transaction journal 可能因結算後記錄失敗而漏掉 fill；回顧只呈現可重新核驗的已記錄來源，不是完整帳本。
- AC1 的負值 tick／無效價量與 restored exclusion 分支未直接 fixture 測試；Load 後沒有可選 restored record 是 end-to-end 結果，但不證明候選曾進入 restored filter。`actor.personal`／`PERSONAL` 差異仍是未重現的 source-tracing inference。
- NPC cognition internals 未做完整快照；副作用測試比較做市商帳戶、玩家狀態、價格、tick、委託 ID 和成交數，再以唯讀 source review 確認研究路徑不呼叫 NPC logic。
- Replay 未執行；UUID 未輸入模擬決策由 source review 確認。
- 既有畫面仍只呈現 public evidence，可能低估研究來源數；UI phase 必須分開標示本人成交回報與公開情報。
- Rollback：移除 private DTO、query／command 及研究冊擴充；若移除 `PlayerTradeHistoryWindow`，同時把 `FormalTradingQueryFacade` 還原為原本最近 100 筆投影邏輯。再移除相關測試及本報告／gaps 記錄；無存檔遷移。
- Review Gate：獨立 Reviewer 已完成 ADR／Phase scope、實作、AC、錯誤處理、生命週期及測試證據的全 Phase re-review；無未解 P0／P1，Engineering Gate PASS。上述未直接測試項目保留為 P2 證據限制。
