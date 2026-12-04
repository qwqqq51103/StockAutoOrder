# Project Codex 工作規範

本檔只補充「自動掛單版本」目前唯一專案 `StockMainAction` 的專案知識；通用流程沿用 Global `AGENTS.md`、Global Agents 與 Global Skills。

## 專案定位

- 目前專案主體只剩 `StockMainAction/`。
- 這是 Java Swing 股市模擬與自動掛單專案，採用 MVC-ish 分層：model 保存市場/帳戶/撮合狀態，controller 協調模擬與 UI，view 提供 Swing 畫面。
- 主要風險集中在撮合邏輯、帳戶資金/持股一致性、委託生命週期、交易紀錄、K 線/圖表資料、Swing EDT 更新與日誌輸出。
- 修改交易、撮合、帳戶、策略、K 線、Swing UI 更新或日誌前，先使用 Project Skill：`stock-main-action-domain`。

## 技術棧

- 語言：Java 17。
- Build/Test：Maven。
- UI：Java Swing、FlatLaf。
- 圖表：JFreeChart。
- 測試：JUnit 4、Surefire。
- 外部服務：目前沒有 Spring Boot、Vue、WebSocket、JWT、MySQL 或前後端分離流程。

## 主要目錄

- `StockMainAction/pom.xml`：Maven 專案設定。
- `StockMainAction/src/main/java/StockMainAction/StockMarketSimulation.java`：Swing 應用入口。
- `StockMainAction/src/main/java/StockMainAction/model/core/`：委託、撮合、成交、股票、交易紀錄與核心資料結構。
- `StockMainAction/src/main/java/StockMainAction/model/account/`：帳戶流水、資金/持股快照與帳務異動。
- `StockMainAction/src/main/java/StockMainAction/model/strategy/`：策略訊號、風控、意圖執行與掛單年齡追蹤。
- `StockMainAction/src/main/java/StockMainAction/model/`：市場模型、AI 交易者、市場行為與分析器。
- `StockMainAction/src/main/java/StockMainAction/controller/`：市場控制器、快速交易、價格提醒、技術指標與交易協調。
- `StockMainAction/src/main/java/StockMainAction/service/`：個人交易服務與市場干預服務。
- `StockMainAction/src/main/java/StockMainAction/view/`：Swing 主畫面、委託簿、委託/成交視圖、控制視圖與元件。
- `StockMainAction/src/main/java/StockMainAction/util/logging/`：市場日誌、審計、非同步日誌與 Log Viewer。
- `StockMainAction/src/test/java/StockMainAction/`：單元測試與壓力/併發/圖表/UI 輔助測試。
- `說明/`：既有設計說明、K 線/圖表/流程圖與修復紀錄。

## 建置與測試

- 編譯：在 `StockMainAction/` 執行 `mvn -q -DskipTests compile`。
- 測試：在 `StockMainAction/` 執行 `mvn -q test`。
- 測試會透過 Surefire 設定 `java.awt.headless=true`，並把 `user.home` 指到 `StockMainAction/target/test-home`。
- 若修改 Swing 視覺或互動流程，單元測試只能涵蓋工具類與部分行為，仍需要啟動應用做手動 UI 檢查。

## 修改原則

- 不讀取或修改 `target/`、`logs/`、`lib/`，除非任務明確要求或需要檢查既有測試報告。
- 不回復 Git 中已刪除的 `StockGameServer` 舊模組，除非使用者明確要求恢復。
- 修改撮合或帳戶邏輯時，同步檢查 `OrderBook`、`AccountLedger`、`TransactionJournal`、`StockMarketModel` 與相關測試。
- 修改策略或 AI 行為時，同步檢查 `model/strategy/`、`RetailInvestorAI`、`MainForceStrategyWithOrderBook`、`NoiseTraderAI` 與市場模型呼叫點。
- 修改 Swing UI 時，注意 Event Dispatch Thread、更新節流、視窗尺寸與大型 `MainView` 的既有結構，避免未要求的大型重構。
- 修改圖表或 K 線時，同步檢查 `view/chart/`、`TechnicalIndicatorsCalculator`、`TransactionHistoryViewer` 與 `說明/` 中相關文件。
- 專案目前可能存在使用者未提交變更；不得 revert、移動或清理非本次任務產生的檔案。

## Project Agents

- 本專案目前不新增 Project Agent。
- 搜尋、規劃、除錯與審查沿用 Global Agents：`explorer`、`planner`、`debugger`、`reviewer`、`architect`。
- 只有當未來出現多次重複的 `StockMainAction` 專屬工作流程，且 Global Agents 無法清楚承載時，才考慮新增 Project Agent。

## Project Skills

- `stock-main-action-domain`：`StockMainAction` 專案架構、撮合/帳務一致性、策略流程、Swing UI 與 Maven 驗證流程。
- `java-swing-ui`：StockMainAction 專案化 Swing UI 建立、排版、EDT、生命週期、資訊邊界與視覺檢查流程。
## GDD 與長期玩法開發規範

### Project Vision

本專案以「持續市場中的市場參與者博弈」為核心。玩家透過觀察市場痕跡、推測其他角色意圖、管理資產與風險，逐步成為其他市場角色也必須研究的重要資金。

這不是單純的技術指標猜漲跌遊戲，也不是只看最終資產排名的競賽。每一個系統都應優先回答：

- 玩家能否從可見痕跡推理出其他角色正在做什麼？
- 角色是否有足夠的個性、限制、記憶與失敗可能，讓市場產生可解讀但不固定的故事？
- 玩家資金變大後，是否同時增加影響力、被觀察程度、滑價與執行難度？

### Source of Truth

- docs/gdd/：玩法與產品設計的正式來源。第一至第八章是由本階段從 doc/ 匯入的 GDD 章節，第九章是下一階段玩法實作企劃。
- docs/architecture/：技術架構、領域邊界、遷移策略與已知差距。
- StockMainAction/src/main/：目前已實作行為的事實來源。
- StockMainAction/src/test/：目前可由測試證明的行為與不變量。
- doc/：使用者提供的原始企劃輸入與保留副本，不直接取代 docs/gdd/ 的正式來源。
- 當 GDD、架構文件與現有程式互相矛盾時，不可默默選一邊；必須在 docs/architecture/gaps.md 記錄差距、影響、暫行相容策略與預計遷移階段。

### Core Gameplay Invariants

- 正式市場中的成交價只能由 OrderBook 的實際撮合結果改變；事件、NPC、UI 或測試工具不得直接造出價格結果。
- Career 模式不得讓玩家看見 NPC 的真實 Goal、Strategy、Belief、Memory、Portfolio 或尚未送出的 Order；Sandbox/Debug 才能顯示真值。
- 玩家與 NPC 必須共用基本撮合、資金、持股、流動性、部分成交與滑價規則。
- Goal 表示角色想達成的結果，Strategy 表示達成方式，OrderIntent 表示這一次要如何執行；三者不可在 UI 或模型中混成一個 BUY/SELL 開關。
- NPC 只能依其可取得的市場觀察、公開新聞、角色記憶與有限情報行動，不得讀取全局真值或未來事件。
- NPC 必須受現金、可用持股、凍結資產、風險、流動性與執行成本限制；NPC 可以判斷錯誤、虧損、退場或被其他角色影響。
- Pump、Dump、Shakeout、Bull Trap、Panic 等應是多角色互動後的可觀察結果或故事標籤，不是保證發生的腳本價格結果。
- 玩家成長來自資產、持倉、研究、歷史理解、交易風格與市場影響力，不以永久 RPG 屬性加成取代真實資金與市場反應。
- Career 與 Sandbox 的資料、權限、UI 和驗證必須明確分離；Debug 真值不可透過一般資訊面板漏進 Career。

### Development Rules

- 讀取相關 GDD 章節、現況架構與 gaps 後，才可規劃跨模組玩法變更。
- 先找出真正的呼叫鏈與狀態所有權，再決定修改點；不可只因為企劃描述與現況不同就直接改程式。
- 優先用小型垂直切片驗證一個完整循環：觀察、形成假設、下單、撮合、觀察反應、修正判斷。
- 保留現有 OrderBook、AccountLedger/UserAccount、TransactionJournal 的正確性；新領域物件應先用 Adapter 或快照接入，不進行一次性大重寫。
- 重要市場、帳務、NPC、事件、跨日與 Career 行為要有可重現 seed、單元測試與整合測試；測試不得硬編成功價格或固定勝負。
- 新增 Swing UI 時先讀 docs/gdd/08 與 docs/ui/UI-SPEC.md，確認 EDT、節流、分割窗格、最小尺寸與資訊優先級。
- 任何新增或修改架構責任邊界，都要同步更新 docs/architecture/ 及對應 Gap，不把尚未完成的設計寫成既有功能。

### Working Method

較大的玩法或系統需求依序完成：

1. 找出適用的 GDD 章節與不可違反的不變量。
2. 閱讀目前實作、呼叫鏈、相關測試與設定。
3. 列出受影響的 class、package、狀態所有權與可能回歸。
4. 把目前事實、目標設計、Gap 與最小垂直切片分開書寫。
5. 以最小可驗證增量實作，維持現有行為的相容性。
6. 執行與風險相稱的測試、建置或靜態檢查。
7. 若架構或玩法邊界發生變化，更新 current-state、target-architecture、migration-plan、domain-model 或 UI-SPEC。
