# Phase 3B.4 Specification：玩家研究冊

狀態：可開始實作  
日期：2026-10-29

## Phase ID 與目標

**Phase ID：** `3B.4`  
**Goal：** 玩家能從正式交易桌面建立自己的假設、記錄觀察、引用仍可取得的公開市場情報，並自行修改信心與判斷狀態。系統保存玩家的判斷，不替玩家判定對錯，也不影響交易或 NPC 行為。

玩家研究循環的交易決策整合屬 Phase 3B.5，不在此階段實作。

## 架構決策參照

依 [玩家研究 ADR](../architecture/adr-player-research-3b4.md)：

- `GameSessionRuntime` 按 session generation 擁有研究冊，與 NPC Belief 分離。
- 寫入經 `FormalTradingCommandGateway`；查詢回傳 immutable detached projection。
- 附加證據時，在同一 generation 驗證公開來源並保存有界摘要。
- 研究屬 `EPHEMERAL_RESET`；Persistence V1 不變。
- 不更改下單 ticket、委託 payload 或成交持久化。

相關產品依據：[GDD 玩家資訊與推理](../gdd/04-player-information-and-inference.md)、[下一階段玩法計畫](../gdd/09-next-phase-gameplay-plan.md)、[原 3B 設計與階段界線](../design/PHASE_3B_PLAYER_MARKET_INTELLIGENCE.md)。

## 範圍

### In Scope

1. 新增玩家研究冊與 detached DTO。每個假設具有 generation-scoped ID、玩家填寫的對象與推測內容、筆記、手動信心、手動狀態、建立／更新 simulation tick、可選失效原因及證據清單。
2. 提供新增、編輯、刪除假設，以及附加／移除公開證據的命令。信心與狀態只由玩家操作改變；`CONFIRMED`、`REFUTED`、`MISLEADING` 等均明確標示為玩家自己的判斷。
3. 正式 `MainView` 的 production `TradingDesktopPanel` 加入「我的假設」頁籤；沿用既有 workspace 查詢、單一 refresh timer（250 ms）、命令背景執行及 EDT 更新，不新增第二個 timer。
4. 顯示目前可供引用的公開轉折來源；附加時 runtime 重新驗證來源身份並複製玩家可見摘要。
5. 清楚顯示「存檔不包含研究；載入或關閉會遺失」。Load 與使用者關閉程式前可確認或取消；確認後若研究 revision 改變，必須中止原操作並要求重新確認。
6. 保留不自動判斷、不觸碰交易、不暴露 NPC 私有資料等不變量。

### Out of Scope

- Phase 3B.5 的交易決策區整合、研究與委託／成交關聯。
- 跨 Load、New Game 或跨存檔保留研究；Persistence V2、sidecar、V1 schema 修改。
- 自動評分、買賣建議、推導角色真實意圖、具名角色歸因、NPC Belief 或市場行為變更。
- 重做 Swing shell、原生 UI 視覺驗收、跨日長期研究保存。

## Dependencies

- 採用中的 3B.4 ADR。
- `GameSessionRuntime` lifecycle／generation 邊界、public intelligence journal、formal query／command gateway、production Trading Desktop。
- Persistence V1 既有 capture、decode、detached restore、atomic publish 語意。
- Phase 3B.5 依賴本階段提供穩定的 generation-scoped 假設 ID 與 detached 研究投影。
- 原生 UI 點擊與視覺驗收由使用者指示暫緩，屬 Deferred，不代表工程或 Phase 3B.3.4-R 驗收通過。

## 受影響模組、檔案與契約

- `persistence/session/GameSessionRuntime.java`：研究冊 owner、generation/revision 檢查、證據來源查驗與 publish 原子重置。
- `application/formal/FormalTradingCommandGateway.java`：研究命令、條件式 Load／close guard；驗證失敗明確拒絕，舊 generation 回傳 stale。
- `application/formal/FormalTradingQueryFacade.java`、`FormalTradingWorkspaceView.java`：同 generation 研究與可引用來源投影；保留既有三／四參數測試 fixture 的相容建構方式。
- `application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`：提供最多 20 筆仍保留公開轉折選項，以及 generation＋sequence 查驗。
- `view/trading/TradingDesktopPanel.java`、`TradingDetailPanel.java`：正式獨立研究頁籤，沿用既有刷新、命令背景執行與 EDT 更新。
- `view/trading/SaveGameManagerDialog.java`、`persistence/service/GameSessionPersistenceService.java`：Load 警告、取消與確認版本傳遞，不改檔案格式。
- `controller/StockMarketController.java` 與 `view/trading/ModernTradingWindow.java`：正式及 demo 關閉前可取消提示。
- 新增最小必要的研究 domain、projection、UI 類別與測試；更新現況／gap／phase evidence 文件。

正式入口為 `StockMarketSimulation → MainView → productionTradingDesktopPanel`。不可只實作於 standalone demo。

## Acceptance Criteria

1. **建立與編輯：** 玩家建立假設並輸入對象、內容、筆記；可以編輯或刪除。切換頁籤與刷新後，同 generation 內容仍存在。建立／更新時間以 simulation tick 顯示。
2. **主觀判斷：** 玩家手動設定 0–100 信心、狀態及可選失效原因。錯誤、反證或誤導的假設保留至玩家編輯或刪除；系統不校正。
3. **附加證據：** 顯示最多 20 筆 journal 仍保留的公開轉折。玩家選擇支持／反證／背景後，runtime 在鎖內依 generation＋sequence 重新查驗，複製公開摘要、symbol、tick、來源完整性及身份。玩家可移除證據。
4. **過期來源：** 已淘汰、身份不屬目前 generation 或查無來源時拒絕附加並說明原因，不補造。已附加不可變摘要即使原 journal 淘汰仍可閱讀，並標示來源已不在目前保留範圍。
5. **公開資料邊界：** projection／證據不得包含 NPC 真實 Goal、Belief、Strategy、Portfolio、Memory 或未送出委託。玩家輸入的對象需清楚標示為其推測。
6. **容量與輸入：** 每場最多 64 假設；對象 1–100、假設內容 1–200、筆記最多 4,000、證據註記最多 500 Unicode code points；每假設最多 32 證據。同一假設不能重複附加同一來源。超限拒絕並提示，不靜默截斷或淘汰。公開來源摘要若被截斷，須標示不完整。
7. **同場次與存檔：** Save 不保存研究且不清除記憶體中的研究。Persistence V1 schema、既有存檔讀寫與 checksum 語意不變。
8. **Publish：** 成功 Load／New Game publish 與新 generation 一起建立空研究冊。讀取、驗證、restore、commit 前 publish 失敗或 stale generation 時保留原世界與研究。若引用交換已 commit 而舊 session cleanup 失敗，新 generation 及空研究冊仍已生效，UI 不得誤報原研究保留。
9. **防止確認後丟資料：** 確認 Load／close 前取得 generation＋研究 revision；commit／close 時在 lifecycle lock 內再核對。期間研究更新則中止並要求重新確認；取消不清空研究。所有 Load 入口都受保護。
10. **Refresh 與交易隔離：** 同 generation refresh 不覆寫尚未提交的編輯表單；generation 改變時停用舊操作並捨棄過期回覆。研究操作不建立委託、不改價格、帳戶或 NPC 行為；交易沿用原入口與規則。
11. **可用性：** 正式入口可操作完整切片；無證據及容量上限有清楚提示。Swing 修改均在 EDT，不新增 timer。

## Test Strategy 與預期證據

- Domain／command：限制與 Unicode 計數、CRUD、信心與手動狀態、重複／過期／偽造來源、不可變 projection、generation 隔離。
- Runtime／persistence：Save 不清空；Load 成功清空；decode／restore／commit 前失敗保留；commit 後 cleanup 失敗仍呈現新 generation；舊命令拒絕；確認後研究更新與 Load／close 的競態。
- Integration／headless Swing：正式面板建立 → 記錄 → 附加公開證據 → 調整信心／狀態 → refresh；確認、取消、來源過期、舊 callback、編輯時 refresh 不丟輸入。
- Regression：既有 public intelligence、formal query／command、session publish、V1 save codec、交易與帳務測試；比較研究操作前後委託、帳戶、市場狀態。
- 執行適用 Maven compile／tests 並記錄實際結果。原生 Windows 點擊／視覺驗收 Deferred，需明列未驗證。
- 提供各 Acceptance Criterion 對應結果、build/test 結果、關鍵 publish／競態測試、Git diff／檔案清單及 V1／交易核心未變的證據。

## Risks、Rollback 與 Open Questions

- 工作樹有大量使用者修改及未追蹤檔；不可整檔覆蓋或清理，變更須受限於本 Phase。
- 背景 Load 在 decode 後才 publish；單次對話框警告不足以防止確認後新增筆記被清除。
- 公開情報 journal 最多保留 512 筆／600 ticks；只能引用仍可驗證來源。
- 本階段為 session-only；跨日及跨場次研究需另立 Persistence V2 phase。
- Rollback 僅移除本 Phase 新增 domain、projection、command 與 UI 接點；保留既有工作與 V1 存檔，不做無差別 reset。未保存研究會隨回滾或 session close 丟棄，需事前提示。
- 開放但非阻擋：跨存檔保存、跨 slot 分享、更多公開資料類型。屬 V2／後續擴展，實作者不得自行擴大本 Phase。

## Implementer Boundary 與執行順序

1. 記錄受影響檔案現況及既有變更；先加受限研究物件和測試。
2. 在 runtime lifecycle boundary 接入研究 owner、證據查驗、generation／revision 原子保護與 publish 重置。
3. 擴充 facade／gateway 及相容建構方式；確保 preview 不碰正式 session。
4. 在正式 Trading Desktop 接入研究頁籤，再處理 Load 與正式／demo 關閉確認。
5. 執行適用測試與回歸、更新現況和 gap，提交獨立 Reviewer 檢查後再判定工程驗收。原生驗收維持 Deferred。

若需求涉及 V1 schema、NPC cognition、撮合／帳務、研究自動影響交易或跨 session 持久化，停止該部分並重新走架構決策。

## 執行證據與目前 Gate

- 實作完成的工程範圍：玩家假設／研究冊、手動狀態與信心、公開轉折證據快照、generation/revision 防護、正式 Trading Desktop「我的假設」頁籤，以及 Load／關閉前對已儲存研究與未提交表單草稿的丟棄確認。
- Publish commit 後即使舊 session cleanup 失敗，runtime 仍通知 session listeners 一次，讓正式桌面重綁到已提交 generation；交錯命令以全域 pending count 維持 busy 狀態。研究成功提示會說明「尚未送出委託」。
- 公開 transition query 在讀取前檢查輸入 cursor generation；跨 generation 時從新 generation 起點取資料，避免 EDT 重綁競態漏掉新 journal 已保留的轉折。
- 研究 CRUD／容量／來源驗證、generation／revision 防護、Save／publish 語意、EDT refresh 及研究不送單等核心行為已有 targeted 自動化覆蓋。舊 refresh callback 的 generation guard 已作 source 審查，但沒有明確測試「舊 callback 已排隊、publish 後才返回」的交錯時序；列為 P2 測試缺口。資訊邊界及 V1／交易核心則以 source 審查確認。revision token 與 runtime 行為有測試，但 Load／關閉對話框的使用者確認／取消點擊流程未測。headless 測試涵蓋 standalone Trading Desktop；正式 `MainView → productionTradingDesktopPanel` 呼叫鏈由 source 審查確認，未在本次測試啟動正式應用。原生 Windows 視覺與點擊驗收依使用者指示 **Deferred，未驗證**。
- 強制重新編譯後執行 research/formal/Swing targeted Maven tests：`42 tests / 0 failures / 0 errors / 0 skipped`。測試類別包含 `PlayerResearchNotebookTest`、`GameSessionRuntimePlayerResearchTest`、`PlayerResearchPanelTest`、`FormalTradingCommandGatewayTest`、`FormalTradingWorkspaceQueryTest`、`FormalTradingQueryFacadeTest`、`PublicMarketIntelligenceRuntimeTest`、`TradingDesktopPanelTest`、`TradingDetailPanelTest`。另跑 V1／交易核心回歸 `50 tests / 0 failures / 0 errors / 0 skipped`，涵蓋 save codec、session publish、snapshot capture/restore、persistence service、OrderBook、AccountLedger 與 TransactionJournal；兩批合計 92 個不同 targeted tests 全通過。`mvn -q -DskipTests test-compile` 成功。
- 全專案 `mvn test` 曾在 Phase 2 long-run characterization 期間中止；它起始於最後一批修正前，因此不列為本階段最後狀態的驗收證據。未宣稱全專案完整回歸通過。
- 工作樹在本 Phase 開始前已有大量 dirty 與 untracked 檔案，`application/`、`persistence/`、`view/trading/` 的既有變更無法只靠目前 Git diff 與本 Phase 完全分離。Reviewer 已直接檢查 Persistence V1 snapshot／codec 及撮合／帳務類別未含 Research／Hypothesis 接點；此項是目前 source 靜態查證，不等同於可乾淨重建的基線 diff。
- Persistence V1、`GameSessionSnapshot`、codec、OrderRequest、OrderBook、AccountLedger、成交記錄及 NPC 行為均未加入研究欄位或研究驅動行為。研究冊仍是場次內記憶體資料：Save 不保存研究；成功 Load／New Game 會以新 generation 清空。
- Architect 與 Planner 已完成 ADR／Phase 規格；獨立 Reviewer 已複審程式、AC 矩陣與 92 項 targeted tests，Phase 3B.4 Engineering Gate **PASS**，沒有未解決 P0／P1。Residual P2 為 queued stale refresh callback 交錯時序缺明確測試；Load／close confirm/cancel click-through、正式應用入口 runtime 與 Windows native UI 仍未驗證，並已明列於本報告。

### Acceptance Criteria 狀態矩陣

| AC | 結果 | 證據／限制 |
|---|---|---|
| 1. 建立、編輯、刪除與同場次保留 | PASS | Notebook、runtime、panel 與正式 desktop targeted tests。 |
| 2. 玩家手動維護信心與狀態，不由系統判對錯 | PASS | Notebook／command tests；更新只由玩家命令觸發。 |
| 3. 附加、移除公開證據並保存可讀快照 | PASS | Notebook、gateway、runtime tests；證據以 generation＋sequence 驗證。 |
| 4. 過期來源拒絕、已附加快照可讀 | PASS | source expiry／generation 驗證 tests 與 detached projection。 |
| 5. Career projection 不含 NPC 私有認知 | PASS | Query projection tests 與 source boundary review；無新增真值讀取。 |
| 6. 容量、字數與 Unicode 上限 | PASS | `PlayerResearchNotebookTest` 覆蓋拒絕超限與 code point 限制。 |
| 7. Save 不清研究、Persistence V1 不變 | PASS | runtime player research、save codec、persistence service tests；source audit 無 V1 研究欄位。 |
| 8. 成功 publish reset、失敗保留、post-commit listeners 通知 | PASS | player research runtime、session publish 與 persistence tests。 |
| 9. Load／close 確認後 revision 競態保護 | PARTIAL | runtime revision token／條件 publish 有測試；Load／關閉對話框的確認、取消 click-through 未測。 |
| 10. refresh 草稿保留與交易隔離 | PARTIAL | 同世代草稿、研究不送單及交易 gateway 有測試；舊 refresh callback 已排隊並在 publish 後返回的競態只有 source review，缺 deterministic regression test（P2）。 |
| 11. 正式入口、EDT 與提示 | PARTIAL | standalone desktop／EDT／refresh headless tests 通過；正式入口只做 `MainView → productionTradingDesktopPanel` source 呼叫鏈審查，未啟動正式應用；native Windows layout、visual 與 click-through 依使用者指示 Deferred。 |

- 最後獨立 Reviewer 複審結果：未發現未解決 P0／P1。Residual P2 為舊 refresh callback 交錯時序缺少明確測試；對話框 confirm/cancel click-through 與 native UI acceptance 仍未驗證。這些限制須保留在後續追蹤，不能宣稱原生 UI 已驗收。
