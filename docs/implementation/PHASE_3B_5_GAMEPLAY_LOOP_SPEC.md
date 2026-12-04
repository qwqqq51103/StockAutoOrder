# Phase 3B.5 — 玩家研究與交易決策整合

## Phase 狀態

- Phase ID：`3B.5`
- 狀態：實作及定向驗證完成；Engineering Gate PASS，無未解 P0／P1。定向測試 `101/101` 通過，強制重編譯成功。
- 原生 Windows UI 驗收：使用者已要求暫緩，維持 Deferred。
- 架構決策：沿用 `docs/architecture/adr-player-research-3b4.md`；本 Phase 不改資料／交易合約，若要把研究長期連結委託或成交，必須另開 Architecture Gate。

## Goal

讓玩家在同一場次完成可操作的「觀察公開情報 → 建立假設與整理證據 → 主動選取已保存研究 → 自行決定是否及如何下單 → 觀察委託、成交與後續公開情報 → 回研究冊手動修正判斷」循環。

系統提供決策參考，但不替玩家決定、送出、評分或歸因交易。此 Phase 不記錄哪一份研究造成哪一筆委託／成交；跨日研究、長期成交關聯與完整 Career progression 仍屬後續工作。

## Architecture Decision Reference 與現況

- 依 [ADR：場次內玩家研究](../architecture/adr-player-research-3b4.md)，研究由 session generation 擁有；V1 save 不包含研究。
- 依 [Phase 3B 設計](../design/PHASE_3B_PLAYER_MARKET_INTELLIGENCE.md) 3B.5，public intelligence 不得繞過玩家 command，不得直接改價格、帳務或 NPC 行為。
- [PlayerResearchWorkspaceView](../../StockMainAction/src/main/java/StockMainAction/application/research/PlayerResearchWorkspaceView.java) 已提供 generation-bound、immutable 的研究與證據投影。
- [OrderEntryPanel](../../StockMainAction/src/main/java/StockMainAction/view/trading/OrderEntryPanel.java) 的 `OrderRequest` 只有方向、類型、數量與價格；[TradingDesktopPanel](../../StockMainAction/src/main/java/StockMainAction/view/trading/TradingDesktopPanel.java) 透過既有 `FormalTradingCommandGateway` 送單。
- 正式 `MainView → productionTradingDesktopPanel` 呼叫鏈已有 source review；本 Phase 不只修改 standalone demo。
- 沿用既有單一 250ms workspace refresh、session generation／binding epoch 及 Swing EDT 邊界。

## In Scope

1. 在「我的假設」頁面新增「帶入交易決策」操作；只可選取已保存且屬於目前 generation 的假設。正在建立或編輯的草稿不能被當成已保存內容帶入。
2. 在下單區顯示已選研究的一行摘要，包括玩家假設、玩家判斷狀態／信心及支持／反證／背景證據數量，並提供查看與清除操作。
3. 提供可捲動的唯讀決策參考頁，展示完整假設、筆記、失效原因，以及每筆證據的角色、公開摘要、來源 tick、玩家註記、摘要不完整與來源已淘汰標記。
4. 參考內容只從同一 `FormalTradingWorkspaceView.playerResearch()` 的 detached projection 解析；只以 generation-scoped `PlayerHypothesisId` 保留選擇，不持有可變 notebook 或 live model。
5. 同 generation refresh 保留選擇並更新已保存內容；所選假設刪除、新 generation publish 或玩家清除選擇時清空參考。Load 取消／失敗不清原選擇。
6. 研究命令成功後，到更新的 workspace projection 到達前明示「研究資料更新中」；命令失敗則保留上一份已保存參考。
7. 查看、選取、清除參考不改動研究編輯器、證據註記草稿、方向、價格、數量、帳戶、市場價格、委託、成交或 NPC 行為。
8. 玩家可透過現有「委託」、「成交」與公開情報頁面觀察結果，再回研究頁面手動修正假設。
9. 更新 Gaps、Phase evidence 與實作報告，記錄 AC 結果、tests、Reviewer 與殘餘限制。

## Out of Scope

- 修改 `OrderRequest`、Order、Transaction、成交／研究持久化、Persistence V1 或 session snapshot schema。
- 建立任何研究與特定委託／成交的持久、可回放或自動生成關聯。
- 自動交易、買賣建議、自動評分／信心更新、自動修正假設或自動影響 NPC。
- 顯示 NPC Goal、Strategy、Belief、Memory、Portfolio、未送出 Order 或其他 debug truth。
- 新增 refresh timer、background inference、交易 gateway 命令或第二份 mutable research owner。
- 原生 Windows 點擊與視覺驗收；維持 Deferred。

## Dependencies

- Phase 3B.4 的 generation-scoped 研究冊、證據快照及 immutable projection；其 Engineering Gate 已 PASS，Residual P2 為 queued stale refresh callback 缺測。
- 既有 `FormalTradingWorkspaceView`、`FormalTradingCommandGateway`、`GameSessionRuntime` session publish 與 `TradingDesktopPanel` refresh。
- 3B.4 ADR 的 session-only、玩家主觀判斷、公開資訊邊界及 Persistence V1 不變限制。

若實作發現必須新增交易 metadata、研究／成交 persistence 或 session ownership 才能達成目標，停止該部分並重開 Architecture Decision；不可將其塞入本 Phase。

## Affected Modules／Files／Contracts

- `view/trading/PlayerResearchPanel`：已保存假設的帶入入口、草稿防護與命令完成時狀態。
- `view/trading/OrderEntryPanel`：精簡選取摘要、查看／清除操作；保留現有 `OrderRequest` 型別及下單行為。
- `view/trading/TradingDetailPanel`：新增唯讀決策參考視圖，不覆蓋研究編輯器草稿，保留既有 tab 與 viewport 行為。
- `view/trading/TradingDesktopPanel`：以 workspace + ID 解析選擇，協調 refresh、pending research update、刪除、generation publish、舊 callback 及 EDT 更新。
- 正式入口 `view/MainView` 的 production desktop call chain；另覆蓋 standalone fixture 但不以 fixture 取代正式路由證據。
- 對應 headless Swing、query／gateway 邊界及正式 composition tests。
- `docs/architecture/gaps.md`、本 Phase spec 與 Phase 實作 evidence。

任何 model、command、persistence、OrderBook、AccountLedger 或 Transaction contract 變更都超出本 Implementer Boundary。

## Acceptance Criteria

1. 玩家可建立假設、附加公開證據、選取已保存假設帶入交易區；沒有選取研究時仍能正常等待或交易。
2. 交易參考清楚區分支持、反證、背景及玩家筆記；狀態／信心明示為玩家判斷，`CONFIRMED` 不代表系統認證。
3. 摘要及參考只讀已提交研究投影；未保存假設或證據註記不得默認帶入。切換頁面或刷新不丟棄研究編輯器草稿。
4. 同 generation refresh 保留所選 ID 並刷新內容；選中假設刪除、generation 改變或明確清除時舊內容消失。取消／失敗 Load 保留原選擇。
5. 選取、查看與清除研究本身不建立委託、不改交易方向／類型／數量／價格，不改帳戶、價格、OrderBook、成交或 NPC 行為。
6. 玩家送單仍走既有 gateway；輸入的方向、類型、數量與價格原樣成為既有 command 參數，研究不是送單必要條件。
7. 玩家可查看現有委託／成交及後續 public intelligence，再回研究冊手動更新；畫面不暗示系統追蹤研究與特定交易之因果關係。
8. 沿用單一 refresh 與 EDT；舊 generation callback 不得重現舊研究。長內容與證據可捲動，受限尺寸下 OrderBook 五檔與送單操作仍可用。
9. 玩家文字以 Swing 純文字呈現；若使用 HTML renderer，完整 escape 所有玩家輸入及證據文字。
10. Persistence V1、公開資訊邊界及私人 NPC 資料邊界維持不變。

## Test Strategy／Expected Evidence

- `OrderEntryPanel`／decision reference：無選擇、選取／清除、支持／反證／背景數量、玩家主觀標示、長文字、摘要截斷與來源過期。
- `TradingDesktopPanel` integration：建立並保存 → 帶入 → 選擇不送單 → 手動輸入並送單 → 查看既有委託／成交與後續情報 → 返回研究更新；比對 command 參數及前後帳戶／價格／委託狀態。
- Lifecycle：同 generation update、delete、成功／取消／失敗 Load、舊 generation callback、publish、研究命令成功／失敗與 projection refresh 交錯、草稿保持。
- HTML escaping／資訊邊界：玩家文字不能被解析為 HTML；projection 不含私有 cognition；選取研究不查 NPC truth。
- Layout：`TradingDesktopProductionLayoutTest`、`TradingDesktopRuntimeLayoutStabilityTest` 與適用的 headless layout checks；明確標記 standalone 與正式 MainView 路由證據來源。幾何測試不是原生 UI 驗收。
- Maven compile、Phase 3B.4 targeted regression 與交易 gateway／帳務邊界回歸；最後由 Reviewer 按 AC matrix、source diff、test evidence、dirty baseline 限制及 P0–P3 完成獨立審查。
- Native UI visual/click-through：Deferred，未驗證。

## Risks、Rollback 與 Residuals

- 右側 order form 高度有限；摘要必須短，細節需可捲動且不能壓縮五檔或送單按鈕。
- refresh 與命令完成的先後可能短暫呈現舊內容；需明示更新中，使用 generation／epoch 防止舊 callback 覆蓋新世代。
- 目前研究只存在本場次記憶體；rollback 不改 V1 save，但 session close／Load 仍依原 3B.4 規則處理研究丟棄。
- 工作樹已有大量 dirty／untracked 檔；回滾僅移除本 Phase 選取及呈現接點，不重置共用檔案或清理整個工作樹。
- Residual：3B.4 queued stale callback 交錯 P2 仍需另補測試；除非本 Phase 必須調整同一 callback 邊界，否則不藉此擴大範圍。

## Open Questions／Implementer Boundary

- 非阻擋：跨存檔研究、研究與成交歷史關聯、角色注意力及 Career 長期成長皆另立 Phase／Architecture Decision。
- 實作只依賴 detached DTO 與已建立 UI composition；不得自行增添 order payload、Persistence V2、background timer、自動推理或交易建議。
- 順序：先加入 selection model／唯讀呈現與 tests，再接 formal Desktop event flow，接著驗證下單參數和 UI 草稿，再更新文件、執行回歸、Reviewer。

## Implementation and Verification Evidence

- 正式 Trading Desktop 現在可由「我的假設」把目前 generation 中已保存的假設帶入下單區。選取只保存 generation-scoped `PlayerHypothesisId`，內容持續從同一個 detached `playerResearch()` projection 解析；刪除假設、切換 generation 或手動清除會移除參考。
- 下單區標題列顯示精簡研究摘要，完整內容放在可捲動的唯讀「決策參考」頁，包含假設、玩家狀態／信心、筆記、支持／反證／背景證據、來源 tick、玩家註記與不完整／淘汰標記。玩家文字以純文字顯示，且明示研究不代表系統認證、不會自動送單。
- 單行摘要在窄版面同時截短標的與假設主旨，並顯示玩家判斷／信心與支持、反證、背景計數；tooltip、accessible description 與唯讀查看頁保留完整標的、假設及筆記。摘要顯示標的與假設主旨的短前綴；若前綴相同，需打開完整參考辨別。HTML-looking 輸入不會被 Swing 當成 markup。
- 帶入、查看、清除研究不呼叫交易命令。玩家仍自行設定方向、類型、數量與價格，並透過原 `FormalTradingCommandGateway` 手動送單；未修改 `OrderRequest`、gateway、OrderBook、AccountLedger、成交、Persistence V1 或研究／交易持久關聯。
- 完整 integration test 以公開 simulation ticks 建立假設並附加支持證據，帶入參考後手動送出限價買單，之後查看委託／成交與 public intelligence，再回研究頁更新筆記；另覆蓋清除、刪除、舊 save 載入後換世代清除參考。
- 為保留 production layout 的五檔委託簿與送單控制，研究摘要位於既有下單標題列；細節採獨立可捲動 tab。正式 layout、runtime stability 與 layout policy headless 測試均納入定向套件。

### Acceptance Criteria Results

| AC | 結果 | 證據／限制 |
|---|---|---|
| 1 | PASS | 整合測試建立假設、附加公開證據、帶入決策參考並完成手動送單。 |
| 2 | PASS | 覆蓋支持／反證／背景角色、玩家狀態／信心及 `CONFIRMED` 不等於系統認證。 |
| 3 | PASS | 帶入入口拒絕未保存假設與未提交證據註記草稿；文字以純文字呈現，tab 切換不覆蓋研究草稿。 |
| 4 | PARTIAL | 覆蓋同 generation 更新、刪除及成功載入／generation 更換後清除；Load 取消／失敗保留目前選取尚無直接 UI integration test。 |
| 5 | PASS | 選取／查看／清除不送單；整合測試檢查無研究動作造成的交易副作用，程式路徑不查詢 NPC truth。 |
| 6 | PASS | 手動限價買單經原 gateway 送出，整合測試核對既有委託的方向、類型、數量與價格。 |
| 7 | PASS | 測試在委託、成交及 public intelligence 頁籤間往返，並手動更新研究筆記後看到新參考內容。 |
| 8 | PARTIAL | 單一 refresh、EDT、projection revision gate、清除後阻止重帶舊研究及 production/runtime layout 測試通過；快速連續兩次成功研究命令的 callback 交錯尚無完整 UI integration test，且 3B.4 queued stale refresh callback 與 generation publish 交錯仍缺明確 regression test（P2）。 |
| 9 | PASS | 純文字元件測試確認 HTML-looking 玩家輸入不會被當作 markup 解析。 |
| 10 | PASS | 本 Phase 未改 persistence、公開資訊或 NPC 私有資料合約；原 gateway、workspace、snapshot／restore、帳務與 OrderBook 回歸測試納入定向套件。 |

### Verification Gate

- 定向 Maven 套件涵蓋 24 個測試類別：`101 tests / 0 failures / 0 errors / 0 skipped`，包含 Phase 3B.4 研究／交易邊界與正式 Trading Desktop 版面回歸。
- `mvn -q -Dmaven.compiler.useIncrementalCompilation=false -DskipTests test-compile` 成功。第一次定向執行曾載入兩個 NetBeans 遺留的 `Uncompilable code` 測試 class；只移除對應的 `OrderEntryPanelTest.class` 與 `TradingDesktopPanelTest.class` 後強制重編譯，定向套件全數通過。
- `git -c core.safecrlf=false diff --check` 通過；另對本 Phase 來源、測試及文件逐行檢查，未發現尾端空白。
- 未執行全專案 `mvn test`，因此不宣稱 full regression pass。
- 原生 Windows UI click-through／視覺驗收依使用者指示維持 Deferred；headless Swing 與 geometry 測試不構成原生驗收。
- Reviewer：最終 re-review 未發現未解 P0／P1，Engineering Gate PASS。Residual P2：快速連續研究命令 callback 交錯、3B.4 queued refresh callback 交錯與 Load 取消／失敗保留選取仍缺直接 UI integration test；Residual P3：摘要只顯示短前綴，詳見 Risks、Rollback 與 Residuals。
