# UI-PROMOTION-1 — Trading Desktop Production Promotion & Functional Acceptance Report

## 1. Executive Decision

~~~text
UI_PROMOTION_1 = REVIEW
PRODUCTION_TRADING_DESKTOP = READY_FOR_NATIVE_REVIEW
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
~~~

已將 UI-DEMO-2.2 已接受的 TradingDesktopPanel 接入正式 StockMarketSimulation → MainView 生產入口，並完成 automated functional acceptance、runtime lifecycle、generation/rebind、command boundary 與完整回歸驗證。

本環境的 Computer Use inventory 沒有 native Windows application surface（apps: []，且目前 runtime 沒有可用的 listWindows），所以無法對正式 production MainView 實際渲染出的 Swing 視窗進行截圖、點擊與尺寸驗收。這是環境能力限制，不是已證實的 UI 功能失敗；因此不能宣稱 DESKTOP_VISUAL_ACCEPTED，保留 READY_FOR_NATIVE_REVIEW。

本 phase 未刪除 legacy UI、未開始 Phase 3B、未新增玩法，也未重新開啟 Core Foundation V1 或 Persistence V1。

## 2. Baseline

| 項目 | 結果 |
| --- | --- |
| Core Foundation V1 | FROZEN |
| Persistence V1 | FROZEN |
| Production default | BELIEF_OFF，未改變 |
| UI Demo 2.2 | Engineering PASS；既有 desktop visual baseline 保留 |
| Full Maven regression | 595 tests / 0 failures / 0 errors / 2 skipped |
| Compile | PASS |
| git diff --check | PASS |
| Native production visual evidence | UNAVAILABLE |

## 3. Production Entry — Before / After

### Before

~~~text
StockMarketSimulation.main
→ MainView / ControlView
→ StockMarketController
→ legacy FormalTradingScreenPanel
→ ControlView docked in the main workspace
~~~

正式入口雖然已有 Phase 3A facade，但 player-facing tab 仍由較舊的 FormalTradingScreenPanel 擔任；ControlView 也會佔用正式交易工作區的 responsive width。

### After

~~~text
StockMarketSimulation.main
→ GameSessionRuntime
→ StockMarketController
→ FormalTradingQueryFacade
→ FormalTradingCommandGateway
→ MainView.installProductionTradingDesktop(...)
→ TradingDesktopPanel
~~~

StockMarketSimulation 現在以 GameSessionRuntime 作為正式 session root，controller 將既有的 query、command 與 persistence boundary 注入 TradingDesktopPanel。ControlView 仍被保留為 debug／rollback surface，但不再 dock 到正式 player-facing trading workspace。

## 4. Promoted Component Reuse

正式 production tab 重用 UI-DEMO-2.2 已接受的組件與視覺基線：

- TradingDesktopPanel
- TradingHeaderPanel
- MarketChartPanel
- OrderBookPanel
- OrderEntryPanel
- PortfolioSummaryPanel
- TradingDetailPanel
- TradingStatusBar
- ModernTradingWindow 與 TradingDesktopDemo 仍保留為 standalone demo／native visual review 入口

本 phase 沒有另建第二套 chart、order book、account projection 或交易 command route。

## 5. Legacy UI Classification

| Surface | 分類 | 本 phase 處置 |
| --- | --- | --- |
| TradingDesktopPanel | KEEP_PRODUCTION / MIGRATED | 成為正式 player-facing trading tab |
| FormalTradingScreenPanel | KEEP_ROLLBACK / compatibility | 保留原 Phase 3A formal screen 作 fallback 與 rollback，不再是預設 owner |
| ControlView | KEEP_DEBUG / KEEP_ROLLBACK | 保留 class 與 controller wiring，但不再 dock 進正式 trading workspace |
| MainView legacy tabs | KEEP_ROLLBACK / compatibility | 不刪除；避免破壞既有開發與回滾工作流 |
| TradingDesktopDemo | KEEP_DEBUG / KEEP_ROLLBACK | 保留 standalone composition 與視覺驗收入口 |
| 舊 chart、Tape、transaction surface | KEEP_ROLLBACK / MIGRATED | 未盲刪；正式桌面以 detached projection 的新組件呈現 |
| 未使用的舊正式入口 | DEPRECATED / REMOVE_LATER | 本 phase 不刪除，留待獨立清理 phase |

## 6. Runtime Binding and Information Flow

正式 runtime flow：

~~~text
GameSessionRuntime
→ FormalTradingQueryFacade.snapshot()
→ immutable / detached FormalTradingViewSnapshot
→ TradingDesktopPanel
~~~

交易、取消、儲存與載入：

~~~text
TradingDesktopPanel
→ FormalTradingCommandGateway
→ GameSessionRuntime / GameSessionPersistenceService
~~~

正式 panel 沒有直接呼叫 OrderBook matching API、UserAccount 或 AccountLedger writable API、GameSessionSaveCodec、FileGameSaveRepository、actor runtime、Belief、Goal、Risk 或 private portfolio。

TradingDesktopDemo 仍是 composition root，可以建立 StockMarketModel、session runtime 與 persistence service；這不代表 production Swing panel 取得 domain write access。

## 7. Generation Guard and Rebind

- TradingDesktopPanel 註冊為 GameSessionRuntime.SessionListener。
- session publish／load 時，panel 的 bindingEpoch 先遞增、清空舊 projection，然後在 EDT 顯示載入狀態並重新 query。
- 背景 query 捕捉 request epoch；回到 EDT 時若 epoch 已過期，結果會被丟棄，不得寫入新 session。
- production panel 自己處理 session publish，因此 MainView.rebindFormalTradingScreen() 不會再對它做第二次 rebind，避免 epoch double increment。
- legacy FormalTradingScreenPanel 仍由 controller／MainView 的 compatibility rebind route 維持。
- FormalTradingCommandGateway 以 snapshot generation 驗證 stale command；command 不會送入新 session。

## 8. EDT and Listener Lifecycle

- query 使用單一 daemon worker；Swing component mutation 一律回到 EDT。
- refresh 使用單一 coalesced javax.swing.Timer 與 AtomicBoolean refreshQueued，沒有新增第二個高頻 timer。
- snapshot 套用前檢查 generation 與 tick 單調性。
- close() 會停止 timer、移除 session listener、停止 worker；MainView.dispose() 同時關閉 production 與 legacy formal panel。
- StockMarketController.close() 會移除 controller session listener 並關閉 session runtime。
- StockMarketControllerUiLifecycleTest、TradingDesktopPanelTest 與 full regression 通過；headless native startup test 依既有測試條件略過 2 項。

## 9. OrderBook P2 / 5+5 Presentation

production 重用 OrderBookPanel 的最後 accepted presentation：

- 賣盤 5 檔
- 買盤 5 檔
- 價格與數量欄位
- Best Ask / Best Bid 的上下區分
- 不建立第二份 matching 或 depth truth
- 以 bounded projection 顯示，不把整個 live OrderBook 暴露給 Swing

OrderBookPanelTest 已包含在 full regression 並通過。native rendered height、字體與實際 DPI 可讀性仍需人工 native review。

## 10. Functional Acceptance Matrix

AUTOMATED PASS 代表 facade／gateway／panel／domain regression 已證明；NATIVE UNAVAILABLE 代表本環境沒有可操作的 production Swing window，不能等同於 rendered visual PASS。

| Area | Automated evidence | Native production window |
| --- | --- | --- |
| Production process startup | PASS；非 headless classpath smoke 啟動後市場 tick 持續前進 | UNAVAILABLE |
| Market tick / refresh | PASS；panel refresh、snapshot monotonicity、model regression | UNAVAILABLE |
| Market buy | PASS；FormalTradingCommandGatewayTest 與交易回歸 | UNAVAILABLE |
| Market sell | PASS；gateway／帳務回歸 | UNAVAILABLE |
| Limit buy | PASS；gateway／立即與非立即路徑回歸 | UNAVAILABLE |
| Limit sell | PASS；gateway／帳務回歸 | UNAVAILABLE |
| Cancel | PASS；gateway、order lifecycle 與 order book 回歸 | UNAVAILABLE |
| Partial fill | PASS；deterministic market／persistence regression | UNAVAILABLE |
| Holdings / account summary | PASS；detached projection、portfolio panel 與 account tests | UNAVAILABLE |
| Save | PASS；既有 persistence service／codec／repository tests 與 panel route | UNAVAILABLE |
| Continue after save | PASS；session continuation matrix | UNAVAILABLE |
| Load | PASS；generation-checked command／detached restore／publish tests | UNAVAILABLE |
| Post-load trading | PASS；publish/rebind、stale command 與 command regression | UNAVAILABLE |
| Theme switching | PASS；UiThemeManagerTest、palette application route | UNAVAILABLE |
| 1280×720 | UI minimum size 與 layout construction 有 automated coverage | UNAVAILABLE |
| 1440×900 | layout construction 有 automated coverage | UNAVAILABLE |
| 1600×900 | layout construction 有 automated coverage | UNAVAILABLE |
| 1920×1080 | layout construction 有 automated coverage | UNAVAILABLE |
| Long run | PASS；full suite 的 deterministic／soak／persistence 長跑 | 不適用於 pixel acceptance |

## 11. Defect Inventory and Classification

### Fixed in this phase

1. B — UI integration defect：正式入口仍安裝舊 FormalTradingScreenPanel。已改為安裝 accepted TradingDesktopPanel，並保留 legacy fallback。
2. B — UI integration defect：ControlView docked 會壓縮正式 trading workspace。已停止 dock；class 與 rollback wiring 保留。
3. C — application adapter integration：正式入口沒有把 GameSessionRuntime、formal query、command 與 persistence boundary 組合到 accepted desktop。已在 controller／MainView 接通。

### Remaining

1. P2 / native review：Computer Use 無法取得 native Swing window，尚未驗證實際 production MainView 的 rendered screenshot、點擊流程、DPI 與四種尺寸。
2. P2 / legacy cleanup backlog：legacy surfaces 仍保留，這是刻意的 rollback／debug 相容策略，不在本 phase 盲刪。

未發現 E — FOUNDATION_REOPEN_REQUIRED、F — PERSISTENCE_REOPEN_REQUIRED、gameplay semantic change、second matching/accounting/candle truth 或 private cognition exposure。

## 12. Boundary and Safety Audits

| Audit | Result | Evidence |
| --- | --- | --- |
| UI second truth | 0 found | production panel consumes immutable snapshot；5+5 order book 仍由 projection 提供 |
| Private cognition leak | 0 found | trading view package 未讀取 Belief／Goal／Risk／Memory／Relationship／OrderIntent |
| Direct domain mutation | 0 in promoted panel | commands 只走 FormalTradingCommandGateway；TradingDesktopDemo 僅為 composition root |
| EDT discipline | PASS | worker→EDT apply、palette／component mutation、existing UI lifecycle tests |
| Listener lifecycle | PASS | add/remove listener、close、refresh coalescing、controller UI lifecycle test |
| Save/load/rebind | PASS automated | generation guard、detached restore、atomic publish、post-load refresh regression |
| Trading command regression | PASS | market／limit／cancel gateway tests 與 full suite |
| Theme switching regression | PASS automated | UiThemeManagerTest 與 shared palette route |
| Legacy UI classification | PASS | 本報告第 5 節；未刪除 rollback surface |
| Core ownership | PASS / unchanged | OrderBook sole matcher、UserAccount / AccountLedger sole writable truth、fill-only price |
| Persistence ownership | PASS / unchanged | GameSessionPersistenceService 與 GameSessionRuntime boundary 維持 |

## 13. Test Evidence

### Targeted

- StockMainAction.controller.StockMarketControllerUiLifecycleTest：2 tests，0 failures，0 errors，2 skipped；headless 條件下略過 native startup cases。
- StockMainAction.view.trading.TradingDesktopPanelTest + StockMainAction.application.formal.FormalTradingCommandGatewayTest：4 tests，0 failures，0 errors，0 skipped。
- OrderBookPanelTest、MarketChartPanelTest、UiThemeManagerTest 與 persistence／session publish／generation tests 均包含於 full suite 並通過。

### Full regression

~~~text
mvn -q test
Tests run: 595, Failures: 0, Errors: 0, Skipped: 2
~~~

### Build and diff

~~~text
mvn -q -DskipTests compile   PASS
git diff --check              PASS
~~~

## 14. Native Computer Use Evidence

已使用 Computer Use 檢查目前環境：

- native app inventory：apps: []
- 可見 surface：Chrome／Codex in-app browser tabs
- cua.listWindows()：目前 runtime 不提供此 API
- 曾以既有 classpath 啟動 StockMarketSimulation，simulation log 顯示 tick 與 inventory check 正常前進；但沒有可綁定的 native window，因此沒有產生或宣稱 before／after screenshot。

所以本 phase 的 native acceptance 狀態是：

~~~text
PRODUCTION_NATIVE_VISUAL_REVIEW = REQUIRED
DESKTOP_VISUAL_ACCEPTED = NOT CLAIMED
~~~

## 15. P0 / P1 / P2

~~~text
P0 = 0
P1 = 0
P2 = 2
~~~

P2 僅為 native rendered acceptance 與 legacy cleanup backlog；不涉及 domain correctness、persistence correctness 或 production command safety。

## 16. Final Status and Next

~~~text
UI_PROMOTION_1 = REVIEW
PRODUCTION_TRADING_DESKTOP = READY_FOR_NATIVE_REVIEW
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
~~~

建議下一步只有：

~~~text
PRODUCTION_NATIVE_VISUAL_REVIEW
~~~

在可取得 native Swing window 的 Windows desktop 環境，依序驗證啟動、四種尺寸、market／limit buy／sell、cancel、save／load／post-load trading、theme 與 order book 5+5。完成前不要把本 phase 改判為 visual PASS。

本報告完成後停止；不自動開始 Phase 3B、不刪除 legacy UI、不新增玩法、不重開 Core Foundation／Persistence，也不開始新的 actor 或 cognition work。
