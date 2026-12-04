# Phase 3B.3.3 — Native Runtime Layout Trace & Final Stability Repair Report

> **Latest authoritative checkpoint:** Section 37 的 native acceptance 已由後續人工 Production Native Smoke 判定 FAIL。Section 37 所定位的 `ActivitySlot` transition 是真實的 presentation/layout contributor，但不是完整 root cause；本報告最新工程修復與驗證結果見 Section 38。未取得新的 native Swing surface 前，不宣稱完整 Phase PASS。

```text
PHASE_3B_3_3 = REVIEW
SECTION_37_NATIVE_ACCEPTANCE = FAIL
VIEWPORT_OWNERSHIP_REPAIR = ENGINEERING_IN_PROGRESS
P1 = 1 pending native acceptance
```

## 1. Executive Summary

本階段完成 Stage A 的 bounded、opt-in、observational native runtime layout trace，並完成自動化驗證。Trace 已接入正式 Formal Trading Desktop 的既有刷新、Market Intelligence render、viewport、tab、responsive mode 與 divider interaction lifecycle。

本環境曾以 `-Dstockgame.ui.layoutTrace=true` 啟動 `TradingDesktopDemo`，Java Swing process 可正常啟動且 process 顯示 responding；但 Computer Use surface 在啟動前後都沒有暴露 native Swing application（`apps=[]`），因此無法取得實際 Windows Swing tree、screenshot 或人工匯出的 native trace。依 phase contract，不猜測根因，也沒有開始 Stage B repair。

結論：

```text
PHASE_3B_3_3=REVIEW
STAGE_A_TRACE_IMPLEMENTATION=PASS
NATIVE_TRACE_READY=YES
AWAITING_NATIVE_TRACE=YES
TRACE_BOUNDED=PASS
TRACE_OBSERVATIONAL=PASS
ROOT_CAUSE_NATIVE_JUMP=PENDING_NATIVE_TRACE
STAGE_B_REPAIR=NOT_STARTED
READY_FOR_NATIVE_TRACE_RUN=YES
P0=0
P1=1 carried native runtime jump
```

本階段未啟動 Phase 3B.4，也未修改 Frozen Core、Persistence、交易撮合、帳務、tick ordering 或 cognition semantics。

## 2. Native Failure Carried Forward

從 Phase 3B.3.2 延續的 native P1 問題是：在連續 tick 下，畫面仍可能出現垂直跳動，特別是 Market Intelligence「值得注意的活動」出現或消失時。使用者 divider override 已可維持，初始下半部 workspace 也可見；未解的是 native runtime 中某個實際元件的 bounds、preferred size、viewport、divider 或 focus/scroll 狀態是否被動態內容刷新牽動。

目前沒有足夠 native evidence 指出：

```text
是哪一個 property 先改變
是哪一個 listener / layout writer 寫入
哪一個 content mutation 觸發
是否為 viewport viewPosition、preferred height、nested split 或 focus/scroll-to-visible
```

因此 P1 保持 carried forward，並沒有被誤標成已修復。

## 3. Why 3B.3.2 Tests Missed It

Phase 3B.3.2 的 tests 驗證了 layout policy、headless runtime geometry、initial responsive layout、dynamic activity/recent changes fixture、explicit divider override 與 repeated refresh 的 engineering invariant，但沒有取得真正 Windows native window 在 continuous tick 下的 rendered evidence。

headless / deterministic fixture 可以證明：

- responsive owner 沒有在每次 `applyWorkspace` 中重新分配 divider；
- user divider override 可維持；
- dynamic content 被放在 Market Intelligence scroll viewport 內；
- fixed viewport fixture 下 outer geometry 不應因 activity count 改變。

但它不能證明 Windows native layout manager 在實際 repaint、scrollbar、focus、viewport extent 或 nested layout settle 過程中的 transient state。這正是本階段 Stage A trace 要觀察的 boundary。

## 4. Stage A Trace Architecture

新增：

```text
StockMainAction/src/main/java/StockMainAction/view/trading/TradingDesktopLayoutTrace.java
```

Trace 由 `TradingDesktopPanel` 建立並持有，`TradingDetailPanel` 與 `MarketIntelligencePanel` 只透過 package-private observation seam 提供資料。Trace 不持有 domain truth，不改寫任何 Swing state，也不參與 layout policy。

主要接入點：

- `TradingDesktopPanel.applyWorkspace`：tick refresh before / after；
- `TradingDesktopPanel.applyResponsiveLayoutNow`：initial / responsive mode layout before / after；
- `TradingDesktopPanel` component resize、shown、addNotify：realization / resize；
- `TradingDesktopPanel` divider mouse handler：press / drag / release；
- `TradingDetailPanel`：selected tab、selected content、Market Intelligence bounds / preferred size；
- `MarketIntelligencePanel.render`：render before / after；
- `MarketIntelligencePanel` 的既有 `JViewport`：viewport / view position change observation；
- `ModernTradingWindow`：explicit developer menu export。

沒有新增第二個 refresh loop，也沒有把 trace 變成 layout owner。

## 5. Trace Enablement

預設關閉：

```text
stockgame.ui.layoutTrace=false
```

developer path：

```text
java -Dstockgame.ui.layoutTrace=true ... StockMainAction.view.trading.TradingDesktopDemo --seed=42
```

啟用後，`ModernTradingWindow` 才會加入：

```text
開發工具 → 匯出版面追蹤…
```

匯出是明確 user action，使用 UTF-8 plain text；未啟用時不增加玩家-facing menu。沒有 continuous disk output。

## 6. Trace Event Model

目前 event types：

```text
INITIAL_REALIZATION
INITIAL_RESPONSIVE_LAYOUT
WINDOW_RESIZE
RESPONSIVE_MODE_CHANGE
USER_DIVIDER_PRESS
USER_DIVIDER_DRAG
USER_DIVIDER_RELEASE
TAB_SWITCH
TICK_REFRESH_BEFORE
TICK_REFRESH_AFTER
MARKET_INTELLIGENCE_RENDER_BEFORE
MARKET_INTELLIGENCE_RENDER_AFTER
ACTIVITY_COUNT_CHANGED
RECENT_CHANGES_COUNT_CHANGED
VIEWPORT_CHANGED
VIEW_POSITION_CHANGED
COMPONENT_RESIZED
```

每筆 entry 包含 sequence、event、phase、tick、EDT flag、selected detail tab、responsive mode、viewport dimensions、geometry sample 與 change delta。`BEFORE` / `AFTER` 是既有 lifecycle marker，不會在 trace 中插入額外 settle sleep。

## 7. Geometry Snapshot Model

`GeometrySnapshot` 觀察：

- root `TradingDesktopPanel`；
- body / main trading-detail split；
- main divider；
- top trading workspace；
- detail workspace；
- detail tab strip；
- selected content viewport；
- `MarketIntelligencePanel`；
- intelligence `JScrollPane`；
- `JViewport` bounds、view position、extent size、view size；
- chart；
- order book；
- order entry；
- minimum / preferred size；
- nested divider locations。

目前 volume 沒有獨立 Swing component；它是 `MarketChartPanel` 內的 JFreeChart plot，因此 `volumeBounds` 留空並在 trace/report 明確標示，沒有建立第二份 candle 或 volume truth。

## 8. Viewport / Scroll Trace

`MarketIntelligencePanel` 在 constructor 安裝單一 `JViewport` ChangeListener，並保存 bounds、view position、extent、view size baseline。只有觀察到差異時才加入：

```text
VIEWPORT_CHANGED
VIEW_POSITION_CHANGED
```

viewport marker 可透過 sample supplier fresh-capture 當下 geometry，但不更新 layout trace 的 delta baseline；這讓 transient marker 不會吞掉下一筆真正的 before/after geometry delta。

Trace 不會呼叫：

```text
setViewPosition
scrollRectToVisible
setBounds
setDividerLocation
doLayout
revalidate
```

## 9. Content Correlation

只記錄 public Market Intelligence projection：

- source tick；
- active L1 / recent L1 count；
- active L2 / recent L2 count；
- visible primary / recent activity count；
- warming-up；
- public conflict flag；
- selected tab 與 responsive mode。

沒有記錄或導出：

```text
Belief
Goal
GoalThesis
RiskAssessment
Strategy
private actor state
private portfolio
owner/private cognition
```

## 10. Bounded Buffer

`TradingDesktopLayoutTrace` 預設容量為 512，entries 使用 bounded deque；超過容量時只保留最新 entries。建構子保留 package-private capacity seam 供測試驗證。

Trace 預設關閉時 zero entries、zero export side effect；開啟時只在 meaningful delta 或 typed marker 發生時記錄，不是每個 repaint 都寫入。

## 11. Export Workflow

1. 啟動正式 `TradingDesktopDemo`，加入 `-Dstockgame.ui.layoutTrace=true`。
2. 開啟「市場情報」分頁。
3. 讓 continuous ticks 執行 20–30 秒，記下畫面跳動的大約 tick。
4. 執行「開發工具 → 匯出版面追蹤…」。
5. 儲存 UTF-8 trace，並保存同一時段 screenshot。
6. 拖曳 main divider，繼續 ticks，再匯出第二份 trace。
7. 比對 jump tick 前後第一個 geometry / viewport property 變更。

## 12. Listener Audit

本階段新增的 viewport listener 是 construction-time 單一 listener；沒有在每次 `render` 或 load/rebind 重複安裝。divider tracking 仍沿用既有 install/remove lifecycle，trace 只在同一 handler 中記 marker。

`TradingDesktopPanel` 仍維持既有單一 refresh Timer 與 `refreshQueued` coalescing；本階段沒有新增 timer、worker 或 polling loop。

## 13. Rebuild Audit

Market Intelligence 的既有內容更新仍是 `render()` 中的 `removeAll/add/revalidate/repaint`。本階段只在 mutation 前後加 observational marker；沒有改變內容組成、activity semantics、ACTIVE/RECENT 分離或 panel 的 ownership。

Stage B 尚未做，因此尚未宣稱 rebuild root cause 已修復。

## 14. Scroll Audit

目前僅觀察 scroll pane / viewport state，沒有新增 scroll-to-visible、focus request、selection mutation 或 view position restore。這是刻意保留，避免在沒有 native evidence 前以錯誤假設修復 scroll 行為。

## 15. Upper Workspace Audit

Trace 同時 capture chart、order book、order entry、top trading workspace、body split 與 nested divider，避免只追蹤 intelligence content 而漏掉上半部高度或 right-side order layout 的連動。

## 16. Instrumentation Purity

靜態檢查結果：

- `TradingDesktopLayoutTrace` 沒有 Swing mutation API；
- 沒有 `Timer`、`Random`、`UUID.randomUUID` 或新 polling loop；
- 不寫檔，除非明確呼叫 export；
- 不讀 private cognition；
- 不改 OrderBook、AccountLedger、price、matching、RNG、persistence 或 tick ordering；
- `TradingDesktopPanel` 的既有 layout owner、refresh Timer、divider assignment 與 content revalidation 均未被 trace 取代。

## 17. Stage A Tests

新增：

```text
TradingDesktopLayoutTraceTest
TradingDesktopLayoutTraceIntegrationTest
```

涵蓋：

- property disabled 時無 entries；
- explicit property enablement；
- bounded buffer；
- change-based delta；
- viewport marker fresh geometry 不推進 baseline；
- mutable AWT `Rectangle` / `Point` / `Dimension` 會被 immutable copy；
- real Trading Desktop runtime 會產生 tick before 與 Market Intelligence render before/after；
- trace text 不包含 Belief / Goal / Risk。

本階段 targeted UI suite：

```text
9 tests / 0 failures / 0 errors
```

## 18. Native Reproduction Procedure

原生驗證 procedure 已準備，但本環境無法完成 manual evidence：

```text
1. 用 stockgame.ui.layoutTrace=true 啟動 TradingDesktopDemo。
2. 確認 window size 與 Formal Trading screen。
3. 開啟 市場情報。
4. 等待 activity 出現 / 消失，記錄跳動 tick。
5. 匯出 layout trace。
6. 截取 whole window、chart/order book、lower detail workspace。
7. 拖曳 main divider。
8. 讓 ticks 繼續，第二次匯出 trace。
9. 比對 jump tick 前後的 first writer/property。
```

## 19. Native Trace Evidence

```text
PENDING_NATIVE_TRACE
VISUAL_EVIDENCE_UNAVAILABLE
```

本次曾成功啟動 Java Swing process（PID 16200，responding），但 Computer Use 在啟動前後均只回報瀏覽器 surface，`apps=[]`，沒有 native Swing app 可供 tree inspection 或 screenshot。該驗證 process 已關閉。

沒有 native screenshot、沒有 native exported trace、沒有 fabricated jump interval。

## 20. Root Cause — Native Jump

```text
PENDING_NATIVE_TRACE
ROOT_CAUSE_NATIVE_JUMP=PENDING_NATIVE_TRACE
```

目前不能合理指定是 `viewPosition`、`extent`、`preferred height`、`dividerLocation`、focus 或其他 property。Stage B 不得在缺少上述 evidence 時猜測。

## 21. Stage B Repair

```text
PENDING_NATIVE_TRACE
STAGE_B_REPAIR=NOT_STARTED
```

沒有進行 activity hysteresis、preferred-size magic constant、viewport force reset、divider reallocation 或 broad layout refactor。3B.2 的 ACTIVE != RECENT semantics 保持不變。

## 22. Layout Ownership After Repair

```text
PENDING_NATIVE_TRACE
```

目前 ownership 事實仍為：`TradingDesktopPanel.applyResponsiveLayoutNow` 是 outer responsive layout owner；Market Intelligence 只管理自身內容 panel 與 scroll viewport；trace 不具 layout ownership。

## 23. Viewport Ownership After Repair

```text
PENDING_NATIVE_TRACE
```

目前 viewport 仍由 `JScrollPane/JViewport` 與 Market Intelligence panel 的既有 Swing containment 管理；本階段尚未改變 viewport ownership。

## 24. Dynamic Content Stability

Engineering fixture regression PASS，但 native runtime stability 尚未被證明：

```text
ENGINEERING_DYNAMIC_CONTENT_STABILITY=PASS
NATIVE_DYNAMIC_CONTENT_STABILITY=PENDING_NATIVE_TRACE
```

## 25. User Divider Regression

已有 engineering seam 驗證 user divider override 在 refresh 後維持；native retest 仍待 trace：

```text
ENGINEERING_USER_DIVIDER_REGRESSION=PASS
NATIVE_USER_DIVIDER_REGRESSION=PENDING_NATIVE_TRACE
```

## 26. Initial Layout Regression

既有 engineering / runtime fixture PASS；本環境未取得 native screenshot：

```text
ENGINEERING_INITIAL_LAYOUT=PASS
NATIVE_INITIAL_LAYOUT=PENDING_NATIVE_TRACE
```

## 27. Responsive Matrix

headless / engineering matrix 已由前一階段覆蓋 1280x720、1440x900、1920x1080 等尺寸與 responsive mode；本 phase 沒有重新宣稱 native visual PASS：

```text
ENGINEERING_RESPONSIVE_MATRIX=PASS
NATIVE_RESPONSIVE_MATRIX=PENDING_NATIVE_TRACE
```

## 28. Performance

Trace 關閉時不產生 entries。開啟時只保存 bounded object snapshots，沒有 second Timer、continuous disk I/O 或 repaint polling。`MarketIntelligencePanel` 只安裝一個 construction-time viewport listener。完整 regression 沒有出現 timeout、failure 或 error。

## 29. Information Boundary

Trace 僅記錄 public UI projection、geometry、viewport、responsive mode、selected public tab 與 public activity/recent counts。private Belief / Goal / Risk / Strategy / actor state 未加入 production UI 或 trace export。

## 30. Regression

本階段最後完整回歸：

```text
Tests run: 662
Failures: 0
Errors: 0
Skipped: 2
```

另外：

```text
Stage A targeted UI suite: 9 / 9 PASS
```

完整回歸包含既有 core、persistence、actor、strategy、market intelligence、formal UI 與新增 trace tests。

## 31. P0 / P1 / P2

```text
P0 = 0
P1 = 1 carried native runtime vertical jump
P2 = 0 newly introduced blocker
```

P1 尚未增加新 defect；它是 phase 3B.3.2 已知且本階段因缺少 native trace 尚不能完成根因修復的問題。

## 32. Native Retest Checklist

待可取得 native Swing surface 後執行：

- [ ] fresh startup screenshot；
- [ ] 1280x720 screenshot；
- [ ] 1440x900 screenshot；
- [ ] 1920x1080 screenshot；
- [ ] 市場情報 tab active；
- [ ] continuous ticks 期間 capture activity appear/disappear；
- [ ] 匯出 bounded trace；
- [ ] record first geometry/viewport writer around jump；
- [ ] drag divider and continue ticks；
- [ ] verify user divider override；
- [ ] verify chart/order book/order entry do not jump with content; 
- [ ] verify lower detail tab remains reachable；
- [ ] only then decide smallest Stage B repair；
- [ ] rerun full regression and native retest。

## 33. Final Decision

```text
PHASE_3B_3_3=REVIEW
STAGE_A_TRACE_IMPLEMENTATION=PASS
NATIVE_TRACE_READY=YES
AWAITING_NATIVE_TRACE=YES
TRACE_BOUNDED=PASS
TRACE_OBSERVATIONAL=PASS
ROOT_CAUSE_NATIVE_JUMP=PENDING_NATIVE_TRACE
STAGE_B_REPAIR=NOT_STARTED
READY_FOR_NATIVE_TRACE_RUN=YES
```

本階段停止於 Stage A。不得開始 Phase 3B.4、玩法擴充、activity hysteresis tuning 或其他後續 phase。下一個必要動作是由具備 native Swing app surface 的 Windows session 按照第 18 節執行一次 trace + screenshot capture；取得具體 property / writer / trigger evidence 後，才可進入受控 Stage B 最小修正。

## 34. Native Trace Enablement Repair（Phase 3B.3.3A）

本次只修復「正式 NetBeans F6 啟動路徑如何取得 trace 與匯出入口」；沒有開始 Stage B，也沒有修改任何 layout threshold、divider policy、Market Intelligence content 或 domain/frozen core 行為。

### Actual production path audit

```text
NetBeans Run Project
  → nbactions.xml exec.vmArgs
  → -Dstockgame.ui.layoutTrace=true
  → StockMainAction.StockMarketSimulation.main
  → StockMainAction.view.MainView
  → StockMarketController
  → MainView.installProductionTradingDesktop
  → TradingDesktopPanel
  → TradingDesktopPanel.layoutTrace
```

`ModernTradingWindow` 是 standalone `TradingDesktopDemo` 的視窗，不是 F6 正式 production window。原本匯出選單只掛在 standalone window，因此 F6 的 `MainView` 雖然已建立 active tracer，卻沒有可見的 `開發工具 → 匯出版面追蹤…` 入口。

### Required enablement fields

```text
ACTUAL_F6_MAIN_CLASS = StockMainAction.StockMarketSimulation
ACTUAL_PRODUCTION_WINDOW = StockMainAction.view.MainView
PROPERTY_RAW_VALUE = true when NetBeans VM option is supplied; absent/false otherwise
TRACE_ENABLED = PASS (TradingDesktopPanel constructs TradingDesktopLayoutTrace from the same property)
TRACE_INSTANCE_OWNER = MainView.productionTradingDesktopPanel -> TradingDesktopPanel.layoutTrace
EXPORT_MENU_OWNER = MainView existing 工具 JMenu -> exportLayoutTraceItem -> current productionTradingDesktopPanel
ROOT_CAUSE_EXPORT_MENU_MISSING = export menu was wired only in standalone ModernTradingWindow; production MainView 工具 menu was not wired
FIX = property helper + production 工具 menu item + action-time active-panel export + one-shot startup diagnostic + F6 main-class registration
```

啟用 property 時，正式 `MainView` 會把匯出項目加入既有 `工具` menu，並透過 action-time 的 `productionTradingDesktopPanel` 呼叫匯出；因此不會誤用 detached demo/test tracer。診斷輸出只在 property enabled 時印一次，內容包含 raw property、trace enabled、main class、window class、menu bar class 與 export menu installed。property 未啟用時，不新增 menu、不印 startup 診斷。

### Phase 3B.3.3A decision

```text
TRACE_ENABLEMENT_REPAIR = PASS
ACTUAL_RUN_PATH_IDENTIFIED = YES
PROPERTY_REACHES_RUNTIME = PASS
ACTIVE_TRACER_WIRING = PASS
EXPORT_ACTION_WIRING = PASS
LAYOUT_BEHAVIOR_CHANGED = NO
STAGE_B_REPAIR = NOT_STARTED
READY_FOR_NATIVE_TRACE_RUN = YES
```

### Implementation verification

新增 `MainViewLayoutTraceEnablementTest`，覆蓋 property absent / false / true、正式 production `工具` menu wiring（native desktop profile）及同一 active panel export seam。Maven headless profile 下 native-only cases 會依法 skip；本機 Computer Use 仍未提供 native Swing surface，因此沒有宣稱 native screenshot 或 native jump root cause 已驗證。

本次 targeted suite：

```text
Tests run: 11
Failures: 0
Errors: 0
Skipped: 2 (native desktop-only cases under headless profile)
```

本 phase 完成後仍停止於 trace enablement repair；不得開始 Stage B layout repair 或 Phase 3B.4。

### Final regression evidence

```text
Initial full regression after the enablement patch:
Tests run: 667
Failures: 1
Errors: 0
Skipped: 4
```

初次完整回歸唯一失敗的是 `TradingDesktopLayoutTraceIntegrationTest`。失敗原因是測試在 `latestWorkspace` 已發布後、`MarketIntelligencePanel` 尚未完成 AFTER trace marker 前即讀取 trace；這是測試觀察時序競態，不是 production layout、domain 或 frozen core 缺陷。修正方式僅在該整合測試等待 `MARKET_INTELLIGENCE_RENDER_AFTER` marker，沒有改動 production layout 或市場語意。

```text
Targeted rerun after test hardening:
Tests run: 1
Failures: 0
Errors: 0
Skipped: 0

Final full regression:
Tests run: 667
Failures: 0
Errors: 0
Skipped: 4

mvn -q -DskipTests compile: PASS
git diff --check: PASS (exit code 0; existing LF/CRLF warnings only)
```

Native Swing screenshot / native export remains unverified because the current Computer Use session exposed no native Swing application surface. Therefore this repair proves the F6 property-to-production-menu enablement path through source tracing and automated tests, and is ready for a native trace run; it does not claim that the underlying runtime layout jump has been diagnosed or repaired.

## 35. Stage B — Native Viewport Stability Repair

Stage B 依照 native trace evidence，只處理 `MarketIntelligencePanel` 的 viewport/view-size churn；沒有修改 outer SplitPane policy、divider ownership、domain state 或 frozen foundation。

### Native Trace Findings

既有 native trace 顯示 outer layout 沒有先發生漂移：body divider、main/detail bounds 與 viewport extent 保持穩定；變動集中在 Market Intelligence 的 scroll view：

```text
primaryActivities: 1 -> 0
outer body divider/main/detail: stable
viewport extent: stable
intelligence.viewSize: 1558x794 -> 1558x693
later viewport.viewPosition.y: 521 -> 496
```

因此 `OUTER_DIVIDER_TICK_RESET = NOT_PRIMARY_CAUSE`。`viewPosition` 的變動符合 view 高度縮小後 Swing `JViewport` 的數學 clamp，而不是 production code 每 tick 主動把 scroll position 設回某個座標。

### Exact Writer Chain

Stage B 前的 writer chain 是：

```text
MarketIntelligencePanel.render(model)
  -> content.removeAll()
  -> rebuild overview/status/activity/recent component tree
  -> dynamic content preferred height changes
  -> JScrollPane/JViewport recalculates view size
  -> JViewport clamps viewPosition when the view shrinks
  -> native trace observes VIEW_SIZE_CHANGED / VIEW_POSITION_CHANGED
```

補充 audit 結果：

```text
A. JViewport view = MarketIntelligencePanel's dynamic content JPanel
B. prior preferred-height source = content's dynamic BoxLayout/section hierarchy
C. section hierarchy = overview + status + activity cards + recent changes
D. activity/recent counts changed the realized tree height
E. render previously rebuilt the complete tree every refresh
F. position change was produced by Swing viewport clamping after shrink
G. no production setViewPosition(...) or scrollRectToVisible(...) writer was found
```

Stage B 後，`render` 不再使用 `removeAll()`；它只更新既有 slot 的文字、語意色彩、可見性與 CardLayout 狀態。

### Confirmed Root Cause

```text
ROOT_CAUSE = Dynamic Market Intelligence tree rebuild changed JViewport view preferred size; Swing then clamped viewPosition.
```

這是 presentation tree lifecycle 問題，不是 `TradingDesktopPanel` 的 outer divider 每 tick 重設，也不是 OrderBook、AccountLedger、market signal 或 persistence 問題。

### Stable Component Tree Repair

`MarketIntelligencePanel` 現在於建構期建立一次固定的 presentation tree：

```text
IntelligenceContentPanel (Scrollable, tracks viewport width)
  -> overview section/body
  -> status section/body with 8 fixed status slots
  -> activity section/body with 3 fixed activity slots
  -> recent section/body with 8 fixed recent-change slots
```

每次 render 只對 slot 做 in-place update。Activity slot 只保留一個固定的 `card` 子樹；不再在 refresh 時切換 `CardLayout`、新增／移除 activity card，或切換 evidence child 的可見性。Evidence chips、summary、footer 與 recent rows 也都限制在已配置的 bounded slots 內。

`TradingDesktopPanel` 的既有單一 `Timer refreshTimer` 保持不變；本次沒有新增第二個 refresh loop、timer、watchdog 或 layout loop。

### Activity Empty-State Policy

活動區永遠保留固定數量的 bounded slots。沒有活動時：

```text
第一個 slot = compact empty/loading message
其餘 slots = empty bounded slots
```

有活動時只更新前 `PRIMARY_ACTIVITY_LIMIT` 個 slot，超出的資料仍由既有 presentation model limit 處理。這讓 `primaryActivities 1 -> 0 -> 1 -> 2 -> 0` 不會再改變 activity section 的外部 preferred height。

最近變化區同樣保留 `RECENT_CHANGE_LIMIT` 個 bounded slots；沒有資料時第一個 slot 顯示正常 empty state，其餘 slots 保持空白但占用固定 bounded height。

### Viewport Position Policy

本次沒有加入 per-tick `setViewPosition`、`scrollRectToVisible` 或其他強制回捲邏輯。政策是：

```text
ordinary content refresh -> preserve user's logical viewPosition
mathematical viewport clamp -> allow Swing to clamp only when required
tab transition / explicit resize -> existing layout policy may legitimately re-layout
```

因此使用者手動捲動位置不會被每次市場資訊更新搶回頂端；也沒有用測試或 production hack 偽造固定 scroll y。

### Preferred Size Contract

`IntelligenceContentPanel` 實作 `Scrollable`：

```text
getScrollableTracksViewportWidth() = true
getScrollableTracksViewportHeight() = false
```

section/body/slot 高度採 bounded fixed-height contract；內容寬度跟隨 viewport，內容高度保留正常垂直捲動所需的 bounded view。這維持 2560x1440、1920x1080、1600x900 與 1366x768 production-like layout test 的可用性，同時避免 activity/recent 行數造成外部 SplitPane 重新分配。

### Scrolled User Test

新增 `TradingDesktopRuntimeLayoutStabilityTest.activityChurnPreservesScrolledViewportAndStablePresentationTree`：

```text
host = 1920x1080 production-like host
initial activities = 1
initial recent changes = 8
user viewPosition.y = min(300, maxScrollableY)
churn = 0 -> 1 -> 2 -> 0 -> 1 -> 0 activities
long run = 500 refresh cycles with changing activity/recent counts
```

測試逐次確認：

```text
outer body/main/detail geometry = unchanged
viewport extent = unchanged
viewport view size = unchanged
user viewPosition = unchanged
direct content child count = unchanged
descendant component count = unchanged
viewport change-listener count = unchanged
```

### Continuous Tick Test

同一測試的 500 refresh cycles 模擬連續 tick presentation refresh。它確認 refresh 不會重新套用 responsive policy、不會重新指定 divider，並且沒有 component tree 或 viewport listener 累積。既有 `TradingDesktopRuntimeLayoutStabilityTest` 的 outer geometry、user divider override、resize 與 tab transition assertions 也全部保留並通過。

### Component / Listener Boundedness

本次不以「清空後重新建立同樣數量」作為 boundedness；production code 直接保留固定 component tree。工程測試以 direct/descendant component count 與 `JViewport` change listener count 作硬性 evidence，500 cycles 後均與 baseline 相同。

```text
COMPONENT_COUNT_BOUNDED = PASS
LISTENER_COUNT_BOUNDED = PASS
SECOND_REFRESH_LOOP = NONE
```

### User Divider Preservation

本次沒有修改 `TradingDesktopPanel` divider writer 或 responsive layout policy。既有 user divider override test 在 activity/recent refresh、resize 與 tab transition 後仍保持原位置；因此 user divider contract 未被 stable presentation tree repair 破壞。

### Engineering Tests and Regression

Stage B targeted clean suite：

```text
mvn -q "-Dtest=StockMainAction.view.trading.MarketIntelligencePanelTest,StockMainAction.view.trading.MarketIntelligenceResponsivePanelTest,StockMainAction.view.trading.TradingDesktopRuntimeLayoutStabilityTest,StockMainAction.view.trading.TradingDesktopProductionLayoutTest,StockMainAction.view.trading.TradingDesktopLayoutTraceIntegrationTest,StockMainAction.view.trading.TradingDesktopLayoutTraceTest" clean test
Tests run: 10
Failures: 0
Errors: 0
Skipped: 0
```

新增 runtime stability test 單獨執行：

```text
Tests run: 2
Failures: 0
Errors: 0
Skipped: 0
```

完整回歸與建置：

```text
mvn -q test
Tests run: 668
Failures: 0
Errors: 0
Skipped: 4

mvn -q -DskipTests compile: PASS
git diff --check: PASS (exit code 0; existing LF/CRLF warnings only)
```

本次 production code 只有 `MarketIntelligencePanel` 的 presentation tree lifecycle / viewport contract 變更；test code 新增 scrolled viewport、geometry、component-count 與 listener-count regression coverage。沒有修改 frozen core、persistence、matching、accounting、RNG、signal semantics 或 actor cognition。

### Native Retest Procedure

Stage B 工程測試已通過，但整體 Phase 3B.3.3 仍不可在此宣告 PASS。下一次具備 native Windows Swing surface 的 retest 應：

1. 以 F6 production entry 啟動 `StockMarketSimulation -> MainView`，並以 `-Dstockgame.ui.layoutTrace=true` 啟用 trace。
2. 進入 `市場情報` tab，保留 Stage A export menu 與 screenshot evidence。
3. 觀察 activity count 在 `1 -> 0 -> 1/2 -> 0` 變化時，outer body/divider/main/detail 是否保持穩定。
4. 確認不再出現由普通 activity refresh 造成的 recurring `VIEW_POSITION_CHANGED` 或大幅 view-size oscillation；若 viewport 已在數學邊界，僅接受必要 clamp。
5. 手動捲動到非零位置、拖動 user divider，再連續觀察 ticks；確認 scroll position 與 divider ownership 仍由使用者保留。
6. 保存 whole window、Market Intelligence、chart/order book、order entry 與 resized viewport screenshots 至 native evidence 目錄。

### Stage B Decision

```text
STAGE_B_REPAIR = PASS
ROOT_CAUSE = Dynamic Market Intelligence tree rebuild changed JViewport view preferred size; Swing clamped viewPosition.
FULL_TREE_REBUILD_PER_TICK = REMOVED
ACTIVITY_HEIGHT_CHURN = FIXED
VIEWPORT_POSITION_STABILITY = PASS
OUTER_GEOMETRY_STABILITY = PASS
USER_DIVIDER_PRESERVED = PASS
COMPONENT_COUNT_BOUNDED = PASS
LISTENER_COUNT_BOUNDED = PASS
SECOND_REFRESH_LOOP = NONE
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
READY_FOR_NATIVE_RETEST = YES
P0 = 0
P1 = 0
```

Stage B 的 engineering gate 為 PASS；native Windows retest、實際 rendered screenshot 與整體 Phase 3B.3.3 的最終 PASS gate 仍待人工/native environment 驗證。不得因此開始 Phase 3B.4。

## 36. Top Scroll Anchor Trace Extension

本節是 Stage B 後的 diagnostic-only extension。它不修正 top auto-scroll，也不重新解釋尚未捕獲的 native transition；目的只有把下一次 native retest 所需的 scrollbar model、focus 與事件時間序列保留下來。

### Top Scroll Anchor Native Failure

Stage B 後的 native retest 仍觀察到一個 P1：使用者把 Market Intelligence 垂直 scrollbar 放在視覺上的 TOP，稍後 scrollbar 可能自動下移。現有 retained trace 沒有保存真正的 top -> downward transition，因為 trace 開始時 viewport 已經是：

```text
NATIVE_POST_STAGE_B_VIEW_POSITION = 154
ACTIVITY_CHURN_DURING_CAPTURE = YES
VIEW_POSITION_CHANGED_DURING_CAPTURE = NO
VIEW_SIZE_CHANGED_DURING_CAPTURE = NO
OUTER_GEOMETRY_CHANGED_DURING_CAPTURE = NO
```

同一段 capture 中 `primaryActivities` 仍發生 `0 -> 2 -> 0 -> 1` 等變化，但 `viewPosition.y=154`、`viewSize=1896x966`、viewport extent 與 outer body divider 都穩定。因此 Stage B stable component-tree repair 仍有效，這段證據不能把剩餘 P1 再歸因於 activity height churn。

### Why Previous Trace Was Insufficient

既有 trace 只記錄 `JViewport.viewPosition`、extent、view size 與 activity/content count。它缺少：

```text
JScrollBar value/minimum/maximum/extent/valueIsAdjusting
scrollbar model replacement
adjusting start/end
the exact moment value reached minimum
KeyboardFocusManager focusOwner/permanentFocusOwner changes
```

因此 `viewPosition.y=154` 可能是以下任一類型，既有 trace 無法區分：

```text
A. scrollbar value 已由 0 變成 154
B. scrollbar value 仍是 0，但 viewport 獨立移動
C. scrollbar minimum 不是 0
D. JScrollBar model 被替換或重設
E. focus/scroll-to-visible 行為在 retained trace 之前發生
```

本 extension 不加入 `setViewPosition(0, 0)` 或其他 speculative fix。

### Scrollbar Model Trace

`MarketIntelligencePanel` 在 `TradingDesktopLayoutTrace.enabled()` 時才 lazy install：

```text
vertical JScrollBar AdjustmentListener
vertical JScrollBar "model" PropertyChangeListener
```

新增 bounded observational events：

```text
SCROLLBAR_VALUE_CHANGED
SCROLLBAR_MODEL_CHANGED
SCROLLBAR_ADJUSTING_STARTED
SCROLLBAR_ADJUSTING_ENDED
SCROLLBAR_REACHED_TOP
```

每個 scrollbar value/adjusting event 的 detail 包含：

```text
oldValue
newValue
minimum
maximum
extent
adjusting
viewPositionBefore (last observed)
viewPositionAfter (current observed)
sourceTick
selectedTab
primaryActivities
```

`SCROLLBAR_MODEL_CHANGED` 另外記錄 old/new/current bounded range model 的 class、value、minimum、maximum、extent 與 adjusting state，可辨識 model replacement/reset，而不輸出 private UI text 或 domain truth。

### Reached Top Semantics

`SCROLLBAR_REACHED_TOP` 只在 observer 看見：

```text
scrollbar.value == scrollbar.minimum
```

且前一個已觀察狀態不是 top 時產生。它不使用像素外觀、不讀 screenshot、不猜測使用者意圖，也不修改 scrollbar value 或 viewport position。

### Focus Trace

trace enabled 時，使用 `KeyboardFocusManager` 的既有 property listener 觀察：

```text
focusOwner
permanentFocusOwner
```

事件型別：

```text
FOCUS_OWNER_CHANGED
```

輸出只包含 component class/name/path；不包含 label text、market data、private cognition 或其他玩家不可見資訊。trace disabled 時不註冊這些 global listeners；`TradingDesktopPanel.close()` 會移除 scrollbar 與 focus listeners，避免 panel replacement 造成 listener leak。

### Scroll Writer Audit

本次重新搜尋 production source 的結果：

```text
MarketIntelligencePanel:
  no setViewPosition
  no scrollRectToVisible
  no ensureIndexIsVisible
  no requestFocus/requestFocusInWindow/grabFocus
  custom Scrollable only reports viewport-width/height policy

TradingDesktopRuntimeLayoutStabilityTest:
  setViewPosition exists only as an explicit test fixture to place user scroll

Other production matches:
  LogViewerWindow.scrollRectToVisible -> log table only
  MainView/LogViewerWindow/ControlCenterLauncher focus calls -> other windows/controls
  StockMarketController.requestFocusInWindow -> main application window
  settings panels setValue -> settings controls, not Market Intelligence scrollbar
  TradingDetailPanel.events.setCaretPosition(0) -> public events text area, not intelligence viewport
```

本次仍沒有發現 production code 直接呼叫 `setViewPosition`、`scrollRectToVisible` 或等價 scrollbar writer；但進一步對照 native evidence 與 refresh call chain 後，確認 refresh-time `ActivitySlot` 的 `CardLayout.show`／evidence child `setVisible` 是造成 Swing validation/layout 的直接 presentation trigger。該 trigger 已在最終修復中移除；沒有加入強制回捲或 per-tick anchor writer。

### Bounded Buffer and Clear Action

保持 trace 預設關閉；trace enabled 時 bounded capacity 由 `512` 提升為 `2048`，仍為記憶體 bounded deque，不會連續寫 disk，也沒有 timer 或 polling。新增既有 developer `工具` menu 下的：

```text
清除版面追蹤
```

clear 會清除 entries、sequence 與 delta baseline；之後下一個 snapshot 重新成為 initial baseline。匯出仍是明確 developer action `匯出版面追蹤…`。兩個 action 都只存在於 `stockgame.ui.layoutTrace=true` 的 production developer surface。

### Trace Purity

本 extension 的 listener callback 只讀取 Swing model、viewport 與 focus metadata，然後寫入 bounded trace。它不會：

```text
set scrollbar value
set viewport position
request focus
change component visibility
revalidate / doLayout
change divider
change simulation state
```

既有 Stage B render 的 `revalidate/repaint` 仍屬原本 presentation update path；本 extension 沒有新增任何 layout mutation。

### Tests

新增 `MarketIntelligenceScrollTraceTest`，覆蓋：

```text
scrollbar model replacement is traced
scrollbar value old/new/min/max/extent is traced
adjusting started/ended are traced
value == minimum produces SCROLLBAR_REACHED_TOP
sourceTick/selectedTab/primaryActivities context is retained
trace disabled does not install focus listeners
trace enabled installs one focus listener per focus property
dispose removes focus listeners
clear resets bounded entries and delta baseline
```

`TradingDesktopLayoutTraceTest` 另驗證 enabled capacity=`2048` 與 clear semantics；`MainViewLayoutTraceEnablementTest` 驗證 production developer menu 同時提供 export 與 clear action。targeted clean suite 結果：

```text
mvn -q "-Dtest=StockMainAction.view.trading.TradingDesktopLayoutTraceTest,StockMainAction.view.trading.MarketIntelligenceScrollTraceTest,StockMainAction.view.MainViewLayoutTraceEnablementTest" clean test
Tests run: 14
Failures: 0
Errors: 0
Skipped: 2 (native desktop-only cases under headless profile)
```

### Native Reproduction Procedure

下一次 native Windows retest：

1. 以 F6 production entry 啟動 `StockMarketSimulation -> MainView`，加入 `-Dstockgame.ui.layoutTrace=true`。
2. 進入 `市場情報` tab，先確認 vertical scrollbar 的實際位置，再把它拖到視覺上的 TOP。
3. 使用 `工具 -> 清除版面追蹤`，清掉前置事件與 delta baseline。
4. 不主動操作 viewport，等待 auto-movement；若發生下移，立即使用 `工具 -> 匯出版面追蹤…`。
5. 匯出的 trace 需要檢查 `SCROLLBAR_REACHED_TOP` 後第一個 `SCROLLBAR_VALUE_CHANGED`、`SCROLLBAR_MODEL_CHANGED`、`SCROLLBAR_ADJUSTING_*`、`FOCUS_OWNER_CHANGED` 與 `VIEW_POSITION_CHANGED` 的序列。
6. 比較 scrollbar `value` 與 `JViewport.viewPosition.y`：確認是 scrollbar model/value writer、focus/scroll-to-visible，或 viewport 獨立移動。
7. 同時保留 whole-window screenshot，但不得以 screenshot 外觀替代 `SCROLLBAR_REACHED_TOP` event。

### Trace Extension Checkpoint

本 extension 的最終工程驗證結果：

```text
mvn -q test
Tests run: 677
Failures: 0
Errors: 0
Skipped: 4

mvn -q -DskipTests compile = PASS
git diff --check = PASS
```

`git diff --check` 僅輸出既有工作樹的 LF/CRLF 轉換警告，沒有 whitespace error。此處是 trace extension checkpoint；最終 scroll trigger repair 與工程回歸結果記錄於下一節。仍未執行 native desktop retest，因此不把 native 視覺 acceptance 宣告為完成。

### Trace Extension Decision

```text
TOP_SCROLL_TRACE_EXTENSION = PASS
SCROLLBAR_MODEL_OBSERVABLE = YES
REACHED_TOP_OBSERVABLE = YES
FOCUS_OBSERVABLE = YES
SCROLL_WRITER_AUDIT = PASS
TRACE_BOUNDED = PASS
TRACE_OBSERVATIONAL = PASS
ROOT_CAUSE_TOP_AUTO_SCROLL = PENDING_FINAL_NATIVE_RETEST_AT_CHECKPOINT
STAGE_B_ADDITIONAL_REPAIR = RECORDED_IN_SECTION_37
P0 = 0
P1 = 1
READY_FOR_TOP_SCROLL_NATIVE_TRACE = YES
```

本 extension checkpoint 後進入 Section 37 的最終工程修復；不得開始 Phase 3B.4，也不得把工程測試結果當作 native visual acceptance。
## 37. Final Native Scroll Anchor Repair

本節是前一個 engineering checkpoint，現在已被後續人工 Production Native Smoke supersede。後續 smoke 證明：移除 `ActivitySlot` 的 refresh-time `CardLayout.show`／child visibility transition 雖然修正了一個真實 presentation/layout contributor，但 native top-to-down relocation 仍可發生，因此本節不得再宣稱 native acceptance 或完整 root cause 已通過。

```text
SECTION_37_NATIVE_ACCEPTANCE = FAIL
ACTIVITY_SLOT_TRIGGER = REAL_CONTRIBUTOR_NOT_COMPLETE_ROOT_CAUSE
STAGE_B_ENGINEERING_FIX = PASS
NATIVE_FINAL_ACCEPTANCE = PENDING_REPAIR
```

### Authoritative Native Evidence Used

```text
responsive mode = MINIMUM
viewport height ≈ 197
view/content height ≈ 966
user top position: scrollbar value = minimum = 0, viewport y = 0
SCROLLBAR_REACHED_TOP observed
ordinary refresh: primaryActivities 0 -> positive
native viewport y: 0 -> approximately 261
scrollbar value: 0 -> approximately 261
valueIsAdjusting = false
user drag = false
large viewport = no equivalent movement
```

這個 evidence 指向 ordinary activity refresh 造成的 presentation/layout transition，而不是 user scroll、risk、persistence、matching 或 accounting 行為；但後續 native smoke 顯示，單一 `ActivitySlot` transition 不能解釋全部現象。

### Exact Scroll Trigger

正式 production refresh chain：

```text
TradingDesktopPanel.applyWorkspace
  -> TradingDetailPanel.apply
  -> MarketIntelligencePanel.apply
  -> MarketIntelligencePanel.render
  -> updateStablePresentation
  -> ActivitySlot.update
```

修復前，`ActivitySlot.update` 在 `primaryActivities 0 -> positive` 或反向變化時會：

```text
CardLayout.show(empty/card)
evidence child setVisible(true/false)
```

這些是 refresh-time child-tree／visibility mutation；它們會要求 Swing 重新 validation/layout，讓 `JScrollPane/JViewport` 重新計算 view geometry，最後在小 viewport 中產生 view position relocation。這是已確認的直接 contributor，不是足以涵蓋後續 native symptom 的完整 root cause。

### Exact Swing Mechanism

```text
ActivitySlot child visibility/card transition
  -> Swing revalidate / validation and layout pass
  -> intelligence content preferred/layout geometry is recalculated
  -> JViewport applies the resulting view position/model update
  -> scrollbar value follows the viewport position
```

本次 source audit 沒有找到 Market Intelligence path 中直接寫入 `JViewport.viewPosition`、scrollbar value 或 `scrollRectToVisible` 的 production writer。`adjusting=false` 且非 user drag 的 native evidence 與上述 validation/layout mechanism 一致。由於沒有可用的 native stack capture，這裡不虛構 Swing 內部 call stack；mechanism 是以 production mutation chain + native event ordering 定位。

### Repair

Priority 1 repair 已完成：

```text
ActivitySlot = one stable card child for its whole lifetime
no refresh-time CardLayout.show
no refresh-time evidence child setVisible
labels/text/borders/semantic properties update in place
no setViewPosition workaround
no scrollRectToVisible workaround
no timer/polling/second refresh loop
```

因此本節原先的 `SCROLL_ANCHOR_PRESERVATION = NOT_NEEDED` 結論已失效。移除 contributor 後仍需要明確、受限的 ordinary-refresh viewport ownership；該修復記錄於 Section 38。

### Reading Position Contract

```text
top position remains y=0 during ordinary activity refresh
non-zero user position remains unchanged when still legal
content shrink clamps only to the new legal maximum
content growth does not restore an old position or jump downward
explicit user scrollbar movement has priority over the next refresh
large viewport does not acquire a refresh-induced jump
```

### Engineering Evidence

新增 `MarketIntelligenceReadingPositionTest`，覆蓋：

```text
small viewport at top: 0 -> positive activity keeps y=0
mid-position activity churn + 1000 refreshes keeps exact y
content shrink clamps to legal maximum without restoring old position
large viewport remains stable
explicit user scrollbar movement wins over next refresh
component count and viewport listener count remain bounded
```

focused clean suite：

```text
mvn -q "-Dtest=StockMainAction.view.trading.MarketIntelligenceReadingPositionTest,StockMainAction.view.trading.MarketIntelligenceResponsivePanelTest,StockMainAction.view.trading.TradingDesktopRuntimeLayoutStabilityTest" clean test
Tests run: 8
Failures: 0
Errors: 0
Skipped: 0
```

final engineering regression：

```text
mvn -q test
Tests run: 677
Failures: 0
Errors: 0
Skipped: 4

mvn -q -DskipTests compile = PASS
git diff --check = PASS (exit code 0; existing LF/CRLF warnings only)
```

### Final Engineering Decision

```text
STAGE_B_FINAL_SCROLL_REPAIR = SUPERSEDED
SECTION_37_NATIVE_ACCEPTANCE = FAIL
ACTIVITY_SLOT_TRIGGER = REAL_CONTRIBUTOR_NOT_COMPLETE_ROOT_CAUSE
EXACT_SWING_MECHANISM = INCOMPLETE_PENDING_FINAL_VIEWPORT_OWNERSHIP_REPAIR
DIRECT_TRIGGER_REMOVED = YES
SCROLL_ANCHOR_PRESERVATION = REQUIRED
TOP_POSITION_STABILITY = PASS
MID_POSITION_STABILITY = PASS
CONTENT_SHRINK_CLAMP = PASS
USER_SCROLL_PRIORITY = PASS
SMALL_VIEWPORT = PASS
LARGE_VIEWPORT = PASS
OUTER_GEOMETRY = PASS
SECOND_REFRESH_LOOP = NONE
FOUNDATION_REOPEN = NONE
PERSISTENCE_REOPEN = NONE
P0 = 0
P1 = 1
READY_FOR_NATIVE_FINAL_RETEST = YES
```

Section 37 的 headless／engineering fixture 通過，但 native acceptance 失敗；需以 Section 38 的 viewport ownership repair 在可取得 native Windows Swing surface 的環境執行 final retest／screenshot。完成本節後停止，不開始 Phase 3B.4。

## 38. Final Viewport Ownership Repair — Ordinary Refresh Anchor Preservation

### 38.1 Repair Decision

Section 37 的 native failure 證明「移除單一 presentation trigger」不足以保證 viewport 不被 Swing native layout settle relocation。這次採用 scoped ownership contract：

```text
ordinary data refresh = no navigation authority
user navigation = authoritative
semantic/navigation boundary = cancels ordinary-refresh ownership
```

修復只位於 `MarketIntelligencePanel` presentation boundary，沒有修改 outer split-pane policy、market semantics、OrderBook、AccountLedger、RNG、persistence 或 actor cognition。

### 38.2 Runtime Flow

正式 ordinary refresh flow：

```text
MarketIntelligencePanel.apply
  -> beginOrdinaryRefresh()
       capture current logical viewport Y
       capture userNavigationGeneration
       increment refreshGeneration
       replace latest public projection
       update stable presentation tree
  -> finishOrdinaryRefresh()
       coalesce one EDT continuation
  -> completeOrdinaryRefreshAnchor()
       validate final content/view extent
       reject stale refresh generation
       reject changed user navigation generation
       clamp captured Y to current legal max Y
       restore only the logical Y anchor
```

The continuation is a single queued `SwingUtilities.invokeLater` per logically current refresh burst. There is no timer, polling loop, recursive delayed correction, watchdog, or per-tick force-top path.

### 38.3 Ownership and Coalescing

`MarketIntelligencePanel` now owns bounded refresh state:

```text
refreshGeneration
userNavigationGeneration
pendingRefreshAnchor
anchorContinuationQueued
anchorContinuationSchedules
```

If a newer refresh arrives before the continuation runs, the latest refresh owns the pending record while carrying forward the original captured anchor when the user generation is unchanged. A stale continuation cannot restore a previous anchor. A semantic boundary increments the refresh generation and clears the pending record.

Exclusions wired to production lifecycle boundaries:

```text
responsive mode change
palette/session clear and rebind
detail-tab switch
outer window resize
initial realization
panel disposal
```

`TradingDesktopPanel` retains its existing single 250 ms refresh Timer; this repair adds no second Timer.

### 38.4 User Navigation Priority

Construction-time listeners increment `userNavigationGeneration` for:

```text
mouse-wheel navigation
scrollbar mouse press / drag initiation
keyboard scroll keys
explicit navigation test/application seam
```

When the generation changes after capture, the ordinary refresh restore is skipped. The current user position remains authoritative, subject only to the normal legal viewport clamp caused by actual content shrink.

### 38.5 Canonical Trace Events

`TradingDesktopLayoutTrace.EventType` now includes:

```text
REFRESH_SCROLL_ANCHOR_CAPTURED
REFRESH_SCROLL_ANCHOR_RESTORE_REQUESTED
REFRESH_SCROLL_ANCHOR_RESTORED
REFRESH_SCROLL_ANCHOR_SKIPPED_USER_NAVIGATION
REFRESH_SCROLL_ANCHOR_CLAMPED
REFRESH_SCROLL_ANCHOR_STALE_SKIPPED
```

Each marker records bounded public UI metadata:

```text
refreshGeneration
capturedY
currentY
targetY
maxY
userGenerationBefore
userGenerationAfter
reason
```

No private cognition, domain truth, future data or account/order internals are added to the trace.

### 38.6 Contract Matrix

| Case | Result |
|---|---|
| top anchor `0`, native relocation to `261` | restore to `0` |
| mid anchor `300`, native relocation to `450` | restore to `300` |
| user moves after capture | user position wins; restore skipped |
| content shrinks, captured Y exceeds legal max | clamp to new legal max only |
| content grows | no downward navigation |
| refresh burst | one current continuation; stale restore rejected |
| resize/tab/rebind/dispose boundary | old refresh ownership cancelled |

### 38.7 Tests

新增：

```text
StockMainAction.view.trading.MarketIntelligenceViewportOwnershipTest
```

覆蓋 7 個 tests：

```text
actual EDT continuation and synthetic native relocation
top anchor 0 -> 261 -> 0
mid anchor 300 -> 450 -> 300
user navigation wins over pending restore
content shrink clamp
1000 rapid refreshes coalesce to one continuation
resize/rebind cancellation and stale guard
typed ownership trace markers
```

本次 targeted UI／trace suite：

```text
Tests run: 17
Failures: 0
Errors: 0
Skipped: 0
```

完整 Maven regression：

```text
Tests run: 684
Failures: 0
Errors: 0
Skipped: 4
```

### 38.8 Boundary and Safety Audit

```text
ordinary refresh navigation authority = NONE
user navigation authority = PASS
second Timer = NONE
polling = NONE
global scroll override = NONE
per-tick force-top = NONE
domain/foundation changes = NONE
persistence changes = NONE
private cognition leak = NONE
```

The only production viewport writer added by this repair is the scoped restore inside the validated continuation; it preserves the captured logical anchor, keeps the current X, clamps to the current legal Y range, and is rejected after user or semantic generation changes.

### 38.9 Native Status

Computer Use 在目前 session 沒有暴露 native Swing surface（`apps=[]`），因此本次不能取得新的 Windows screenshot、native trace export 或人工 final retest。依 contract，本節只宣稱 engineering repair PASS，不宣稱 visual/native acceptance PASS。

```text
VIEWPORT_OWNERSHIP_REPAIR = PASS_ENGINEERING
READY_FOR_NATIVE_FINAL_RETEST = YES
SECTION_37_NATIVE_ACCEPTANCE = FAIL
P1 = 1 pending native acceptance
```

本節完成後停止；不得開始 Phase 3B.3.4 或 Phase 3B.4。
