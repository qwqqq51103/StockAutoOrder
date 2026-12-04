# Phase 3B.8E.1：匿名玩家活動推測與注意力

## 狀態

**IMPLEMENTED / INDEPENDENT REVIEW PASS**。使用者已採納 `G06_TUNING_PROPOSAL_NOT_ADOPTED.md` 完整 MVP 規則、Career／Sandbox 新場次預設啟用與 session-latched fail-closed persistence policy。Runtime、session lifecycle、persistence gate 與定向證據已完成；獨立 Reviewer 已依 AC 檢查並 PASS，無未解 P0／P1。進度與驗證見 [Phase report](PHASE_3B_8E_1_PLAYER_ACTIVITY_ATTRIBUTION_REPORT.md)。原生 UI 與 restore-first 使用者入口仍延期。

## Phase ID

`3B.8E.1_PLAYER_ACTIVITY_ATTRIBUTION`

## Goal

以第一個 NPC 觀察者老王實作完整匿名推測切片：讀取公開市場活動、形成可能屬於玩家的假設、累積／衰減 Attention，並以一個已定義效果影響老王既有 OrderIntent。推測必須容許誤認，不能藉由真實交易者或 owner 欄位確認身分。

## Architecture Decision Reference

- [匿名公開活動與玩家推測 ADR](../architecture/adr-player-anonymous-trace-attribution-3b8e.md)：原 3B.8E.0 資料來源決策及 2026-11-05 G-06 addendum 已記錄 owner-free 事件、首位老王觀察者、完整 MVP 規則、session origin、restore authority、root-bound persistence gate 與既有 LEGACY 路徑接線。
- 既有 [Phase 3B.8E.0](PHASE_3B_8E_0_ANONYMOUS_PUBLIC_MARKET_TRACE_SPEC.md)：已建立 owner-free `PublicMarketActivityEvent`／bounded frame，並接入老王決策前 observation；目前沒有 PLAYER 推測或 Attention。
- **本次已採納**：使用者於 2026-11-05 採納完整細則、Career＋Sandbox 新場次預設啟用及啟用期間禁存讀；ADR addendum 已完成上述相容與接線決策，Phase Ready review 已通過。

## Dependencies

- Phase 3B.8E.0 公開活動 journal 與老王 pre-decision observation seam。
- [G-06 認知可調初值與玩法規則](../design/G06_TUNING_PROPOSAL_NOT_ADOPTED.md)完整 MVP 規則已採納，數值仍需可調。
- 不依賴 D2.3 V2 latch 作為 G-06 gate；D2.3 沒有 G-06 continuation 狀態。

## In Scope（已採納且通過 Planner Ready review 的 Phase 邊界）

- G-06 是 session-level 能力。Career 與 Sandbox 新場次預設啟用；因目前 production `GameMode` 只有 BEGINNER／PRO／SANDBOX，這三種全新 production 場次都套用相同預設，不改變其難度或資訊權限語義。舊存檔建立的 restored-origin 場次永久停用 G-06。
- 在模型被公開、接收命令、capture 或開始第一個 tick 前建立有效的可調設定、設 sticky latch，再啟用 G-06；設定無效則新場次建立失敗。`timeStep == 0` 或 `isDetachedSession()` 不得用來猜 origin。
- G-06 cognition 在老王決策前獨立執行，不依賴 `BeliefRuntimeMode`；預設 LEGACY／BELIEF_OFF 也必須收到真實 OrderBook frame 並能影響該路徑產生的既有 OrderIntent。不得為此自動切換 GOAL_AWARE 或 DEPTH_V2。
- 實際從 OrderBook 取得的 frame 明確標為 `AVAILABLE`，包括完整零活動 frame；舊 `ActorObservation` 建構式與缺失資料預設 `UNAVAILABLE`。資料不可用、窗口不完整或 journal drop 影響窗口時不加證據，也不以缺資料作無活動衰減。
- Cognition 依完整採納規則處理 32-tick 窗口、權重、相似度分群、每側候選上限、信心分帶、sequence 去重、Attention 累積／衰減、跨日記憶、pending effect 及同側多候選 deterministic tie-break。玩家身分始終是假設，可誤認。
- 下一筆符合 side 的既有 OrderIntent 一律使用 `floor(quantity / 2)`，包括 `RISK_OVERRIDE`；若結果為零，略過 intent 並消耗該 pending effect。只替換 quantity，保留 side、type、price、urgency、style、disposition、reason 與 reason code；所有正數意圖仍經既有 Trader、StrategyPipeline、AccountRiskPolicy、IntentExecutor、OrderBook。這是對舊 Belief→Execution 邊界的具名 G-06 增補，不擴大一般 Belief 權限。
- Career 與 Sandbox 使用同一匿名公開輸入；production 不新增 diagnostics UI 或 truth/debug hook。只有測試 fixture 可在 cognition 外另存真實來源標籤，以驗證允許誤認。
- G-06 latch 獨立於 D2.3 V2 latch。啟用後 live model capture、GameSessionSnapshotService capture、所有 root capture/save、root-bound read/load、restore-into-live-root 與 publish 正式入口都 fail closed；在任何 codec encode、repository write、reference swap 或 live-state mutation 前拒絕。metadata list／inspect 可唯讀。
- Detached restore API 沒有 live-root 參數，可離線產生 G-06 永久關閉的 restored-origin candidate；它不能發布到已 latch root。正式 restore-only model methods 必須要求不可偽造的 restore authority，且 live G-06 model 不可被直接重新 hydrate。validation-only schema 2 capability 不能繞過 G-06 gate。

## Out of Scope

- 原生 UI 驗收與一般玩家可見的 NPC 真值／推測面板；UI 依使用者指示留至玩法完成後。
- 第二位以上觀察者、公開或確認玩家真實身分、以玩家私有訂單／帳戶資料做排除。
- G-06 exact continuation schema、跨 process 存檔還原或 persistence schema migration。
- 新聞內容、可信度、送達延遲與市場事件 runtime；由 3B.9D 後續階段處理。
- 強制成交、直接改價、直接改市場深度，或保證任何市場結果。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/PublicMarketActivityEvent.java`
- `StockMainAction/src/main/java/StockMainAction/model/core/PublicMarketActivityFrame.java`
- `StockMainAction/src/main/java/StockMainAction/model/belief/ActorObservation.java`
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMarketModel.runSimulationTick()` 中取得 OrderBook frame 並送入老王 pre-decision observation 的實際呼叫鏈；生產 frame 必須明確標記 `AVAILABLE`。
- `StockMainAction/src/main/java/StockMainAction/model/agent/LaoWangBeliefExtractor.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/LaoWangBeliefRuntime.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/LaoWangRuntime.java`
- 新增 G-06 actor-local candidate／attention runtime 與可調設定；session origin／restore authority 的明確模型契約。
- `StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java` 的 legacy `BotDecision` → `OrderIntent` seam，以及 Lao Wang candidate／GOAL_AWARE 的現有 intent 路徑。
- 老王既有 OrderIntent／執行路徑。
- `StockMarketModel` session origin、G-06 sticky latch、capture callbacks、restore-only methods；`GameSessionSnapshotService`、`GameSessionRuntime`、`GameSessionPersistenceService`、`GameSessionSnapshotRestoreService` 及 publish gateway 的正式入口。測試用 validation-only seam 不得繞過正式入口宣稱可存檔。
- 對應 observation boundary、belief/runtime、seeded model、snapshot gate 測試。

## Acceptance Criteria

1. **匿名邊界**：production cognition 的輸入與狀態不含真實交易者、Order、Trader、帳戶或 PLAYER owner 錨點；多個來源的相似活動可形成錯誤玩家推測。
2. **輸入可用性**：StockMarketModel 真實 pre-decision 路徑明確把實際 OrderBook frame 標為 AVAILABLE；AVAILABLE 完整零事件可作為安靜市場。舊建構式空 frame 與其他來源預設 UNAVAILABLE；UNAVAILABLE、缺漏或不完整窗口不加信心、不衰減 Attention。
3. **重複與完整性**：重疊 frame 不會重複計分；frame 自身依 constructor invariants 保證 sequence 遞增與 high-water 合法；窗口完整性唯一依 `isCompleteFromTick(windowStart)` 及 drop metadata 判斷。窗口外淘汰活動造成的 sequence 跳號不視為窗口缺漏；只對涵蓋最近 32 ticks 的完整資料更新。
4. **候選與信心**：按已採納的 side／價格／數量相似度分群；每側最多 4 個，淘汰規則 deterministic。最近 32 ticks 分數達 4、跨至少 2 ticks 且至少 2 種活動才形成假設；信心帶為無／低／中／高疑度。序號僅去重，不是身分。每候選每 tick 計分權重上限 4；多候選符合單筆 OrderIntent 時按 Attention、窗口分數、建立 sequence tie-break，單筆最多縮量一次並清除同側已達門檻的 pending effects。
5. **Attention**：每候選 0–100；達假設門檻後按當 tick 相符事件權重增加、每 tick 最多 +4。連續 12 個完整無活動 ticks 後，每再滿 12 個完整無活動 ticks 減 1；首次下降為連續 24 個完整無活動 ticks。資料 unavailable／窗口不完整不算無活動。Attention 歸零且窗口無證據時移除候選；同場次跨交易日保留，休市無 logical ticks 不額外衰減。
6. **行為效果**：Attention 由低於 40 跨至至少 40 時建立一個 pending effect；只要候選失去假設門檻、Attention 低於 40 或候選移除即取消。下一筆同側 intent（包含 RISK_OVERRIDE）採 `floor(quantity / 2)`；零數量跳過並消耗效果。僅替換 quantity，保留 intent 與 proposal 其他欄位；正數仍走既有 Trader、StrategyPipeline、AccountRiskPolicy、IntentExecutor 與 OrderBook，市場價格只由實際成交改變。
7. **Session lifecycle**：正式 production factory 建立 BEGINNER／PRO／SANDBOX 全新 session 時皆 default-on，且 G-06 latch 在 model publish、command acceptance、capture 或第一 tick 前生效；無效設定使建場失敗，不能暴露半啟用 root。V1／V2 restored-origin 永久 G-06-off，之後任何 setter、mode switch 或重新初始化都不能啟用。V2 正式還原仍依 D2.3 gate。
8. **Persistence**：已採納 session-latched fail-closed。啟用場次 capture/save/root-bound read/load/restore-into-root/publish 與 direct restore-only API 在 DTO exposure、寫入／swap／hydrate 前拒絕，live state、generation、repository write count 不變。Detached restore 只可產生 G-06-off candidate，不可發布到已 latch root。G-06 無 exact continuation。
9. **Seeded 行為證據**：可重現 fixture 證明匿名痕跡可形成玩家假設且至少一種誤認來源；行為效果經正常 OrderIntent／OrderBook 路徑形成，測試不硬編成功成交或固定價格。

## Test Strategy / Expected Evidence

- 只執行受影響的 observation、candidate/attention runtime、seeded model/order-intent 與 G-06 persistence gate 定向測試；不要求全 Maven suite，避免過度驗證。
- 整合測試沿真實 `StockMarketModel` pre-decision route 驗證 OrderBook frame 被標為 AVAILABLE，並分別覆蓋已確認空 frame、unavailable 與缺漏窗口。測試 fixture 可另持真實來源標籤，但 production cognition 不可讀該真值；不新增 Sandbox UI 或 production truth/debug hook。
- 以精簡 session lifecycle 測試驗證三種 production GameMode 全新 session 都 default-on、無效 G-06 設定在 publish／命令／tick 前拒絕建場，以及 V1／V2 restored-origin 永久無法啟用；不需要啟動應用 UI。
- 提供每項 AC 對應的定向測試結果、Maven compile 結果、變更檔案與 `git diff`。不啟動原生 UI；UI 驗收仍延期。

## Risks

- 匿名同 side 相似活動可能混合多名 NPC 與老王自身行為，會產生錯誤玩家假設；這是本玩法核心不確定性，不可由真實 owner 修正。
- 所有現行 production 新場次 default-on，故從建立起不能 capture/save/root-bound load/publish；舊檔建立的 restored-origin 場次永久 G-06-off。這是已採納政策的直接代價。現有 app 尚無 restore-first bootstrap，原生／restore-first UI 仍屬後續工作。
- 對 RISK_OVERRIDE intent 縮量可能弱化或略過緊急防守單；這是已採納規則的殘餘風險，G-06 不重跑 actor-level RiskAssessment。
- 現行序號只在 OrderBook journal 內提供排序／去重，不可延伸為跨存檔玩家 ID。
- 日交易 tick 比例尚未有 GDD 校準依據；32／12 ticks 等採納值可能需要後續產品平衡調整。

## Rollback

- 新 production 場次的 G-06 政策由 session origin／factory 明確建立；rollback 停用新 cognition 與 intent adapter 後，既有已 latch 場次仍不可解鎖 persistence。
- 若 G-06 已在某場次影響過決策，該場次 persistence latch 保持關閉至場次結束；不得清除狀態後重新開啟存檔。
- 不修改 OrderBook 價格／撮合核心；回復只停用新候選、Attention 與 OrderIntent adapter。

## Open Questions / Deferred Work

**無阻擋性 Open Questions。**下列事項是已決定的實作約束與明確延期項目，不是由 Implementer 自行補完的玩法選擇。

- 現行 restore-only public 方法（包括 `restoreDetached*`、`markDetachedSession`、`activatePublishedSession`）的 restore authority 收束方式需在實作中逐一覆蓋，且保留 V1 restore／recapture 相容性。
- 本 Phase 不新增 restore UI。現有啟動流程先建新場次再啟動模擬，因此 default-on G-06 場次將無法透過該 live root 載入舊檔；保留使用者可達的舊檔載入需後續 restore-first bootstrap／UI Phase 從建立來源選擇 restored origin。
- `GameMode` 尚無 Career；本 Phase 以 session-level default-on 覆蓋目前所有 production 新場次。未來真正 Career／Sandbox 權限映射仍依 G-16 另行定義。

## Implementer Boundary

本 Phase 的產品規則、Architecture Decision addendum 與 Planner Ready review 已完成。Main Agent 已依此規格完成 runtime、lifecycle 與 persistence gate；獨立 `gpt-6.1-terra`／`max` Reviewer 已完成檢查並 PASS，沒有未解 P0／P1。專案沒有 Project Worker。原生 UI 與 restore-first 使用者入口不屬本 Phase。
