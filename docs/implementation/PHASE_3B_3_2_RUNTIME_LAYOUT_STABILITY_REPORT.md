# Phase 3B.3.2 — Runtime Layout Stability & SplitPane Root-Cause Repair Report

## 1. Executive Result

本 Phase 已完成 Swing Trading Desktop 的工程層版面穩定性修正。根因已定位為 presentation lifecycle：外層 responsive policy 在一般 layout/content refresh 期間被重複套用，Market Intelligence 動態內容的 preferred-size/revalidate 又會把內容尺寸推回外層 `JSplitPane`，同時 divider property listener 無法可靠區分程式配置與使用者拖曳。

修正後，初始化、實際 realized viewport、resize、mode transition、session rebind、palette rebind 與明確使用者 divider 操作各有清楚邊界；tick、price、order-book、participant/activity、recent changes 等 presentation refresh 不再重新設定外層 divider。新增的 deterministic runtime stability test 覆蓋三個桌面尺寸、0/1/3 activities、recent history 變化、100 次 refresh、user divider override、resize clamp 與 tab switching。

工程測試結果為 PASS；Windows native desktop 的人工重測與截圖仍是必要的最後驗收，因此本 Phase 整體決策為 `REVIEW`，不是 native visual PASS。

## 2. Baseline

- Phase 3B.3.1 baseline：655 tests、0 failures、0 errors、2 skipped。
- 本次 full Maven regression：656 tests、0 failures、0 errors、2 skipped。
- Core Foundation：FROZEN。
- Persistence V1：FROZEN。
- 本次沒有修改 matching、accounting、RNG、order sequence、snapshot、restore、codec、repository 或 domain tick semantics。

## 3. Native Findings

本 Phase 的兩個 native P1 由產品／人工測試觀察提供，並視為 authoritative reproduction evidence：

- P1-A：最大化後仍需要人工拖曳 divider，才能看到 lower detail / Market Intelligence。
- P1-B：activity 出現或消失時，整個 Trading Desktop 的外層垂直幾何跳動，divider 變得難以操作。

本執行環境本次沒有可用的 native Swing window screenshot evidence；因此沒有偽造 after screenshot，也不宣稱 native visual acceptance 已完成。

## 4. Scope

In scope：

- `TradingDesktopPanel` 的 layout lifecycle、divider ownership、realized viewport 初始化與 user override。
- `TradingDetailPanel` 的 responsive mode 變更邊界。
- `MarketIntelligencePanel` 動態內容的 scroll containment。
- 三種 layout mode 的安全高度配置。
- package-private diagnostics/test seam 與 runtime geometry regression test。

Out of scope：

- 任何交易、撮合、帳務、價格、Goal、Belief、Risk、Persistence 或 actor 行為改動。
- 新增 polling、Timer、layout watchdog 或第二套 responsive layout engine。
- Phase 3B.4 或其他後續玩法／功能。

## 5. Evidence Method

採用兩層證據：

1. Source/call-chain audit：確認 `doLayout()`、component lifecycle、workspace refresh、tab selection、palette/session rebind 與 divider listener 的實際觸發關係。
2. Deterministic Swing fixture：在 EDT 建立 production-like `TradingDesktopPanel`，使用 immutable public workspace fixture 反覆替換 0/1/3 activities 與 0/8 recent changes，讀取 layout diagnostics 並逐次比對 bounds、divider、listener count 與 refresh counter。

此方式不依賴 domain random draw，也不改寫 authoritative market/candle/account state。

## 6. Existing Layout Ownership

修正前的責任混合在以下位置：

- `TradingDesktopPanel` 組合 `mainSplit`、`bodySplit`、chart、order entry、detail tabs，並負責 presentation refresh。
- `TradingDesktopLayoutPolicy` 決定 FULL / COMPACT / MINIMUM 的高度與 divider plan。
- `TradingDetailPanel` 與 `MarketIntelligencePanel` 依內容更新 Swing component tree。
- `doLayout()`、divider property change、content `revalidate()` 與 refresh callback 互相間接觸發。

修正後唯一的 outer responsive layout owner 是 `TradingDesktopPanel.applyResponsiveLayoutNow(...)`；policy 仍由 `TradingDesktopLayoutPolicy` 純函式產生，dynamic content 只存在 detail scroll viewport 內。

## 7. Root Cause P1-A — Initial Realization

根因不是缺少 layout policy，而是 policy 套用時機依賴尚未 realized 的 preferred-size / monitor-sized container。首次畫面實際可用的 body viewport 尚未成為唯一基準，導致 initial divider 不一定能在第一次顯示時落到可玩位置。

修正：

- `addNotify()`、`componentShown` 與首次 realized component resize 只透過 coalesced `INITIAL_REALIZATION` / `VIEWPORT_RESIZE` request 進入 layout owner。
- `applyResponsiveLayoutNow` 只在 `getWidth() > 0` 且 body split 已有實際高度時執行。
- divider 以 realized body height、divider size 與明確 trading/detail minimum allocation clamp。
- `details` 的 outer preferred height 不再由動態 intelligence content 推導。

工程 fixture 證明首次 layout 不需要先人工拖 divider；native visual 仍待 Windows 人工重測。

## 8. Root Cause P1-B — Tick/Activity Geometry Jump

根因是舊 `doLayout()` 每次 Swing re-layout 都重新套用 responsive policy，而 Market Intelligence refresh 會 `removeAll()`、重建 content、`revalidate()`。當 activity 數量改變時，dynamic preferred height 進入 outer split 的 layout negotiation，造成 divider 與 trading/detail bounds 改變。

修正：

- `TradingDesktopPanel.doLayout()` 現在只呼叫 `super.doLayout()`，不再把 content re-layout 當成 responsive policy trigger。
- `applyWorkspace()` 只更新 header/chart/order book/detail presentation，不呼叫 responsive policy。
- activity/recent history 變化由 detail scroll viewport 吸收，不得改寫 outer split。
- responsive policy 只有 viewport、priority、mode、initial realization、session rebind、palette rebind 或 explicit user action 才會執行。

## 9. Root Cause — Divider Drag

舊 property-change listener 以 divider location 變化推測 user override，無法區分程式套用與使用者拖曳；因此程式自己的 re-layout 可能污染 `userDividerRatio`，或下一次 refresh 反過來覆寫使用者位置。

修正：

- 移除舊的 generic `DIVIDER_LOCATION_PROPERTY` user inference。
- 由 `BasicSplitPaneDivider` 的 mouse pressed/released 追蹤明確 drag lifecycle。
- drag 期間禁止 automatic responsive application；release 後才記錄 `USER_OVERRIDE` 與 ratio。
- `applyResponsiveLayoutNow` 在 `USER_OVERRIDE` 下保留使用者比例，只有 resize 時重新 clamp 到 realized viewport 的可用範圍。
- `applyPalette()` 重新綁定 listener 前先移除舊 listener，`close()` 也會移除。

## 10. Root Cause Summary

三個問題共用同一個 lifecycle defect：outer geometry 沒有明確的 owner 與 trigger boundary。新實作將「內容刷新」與「外層幾何重算」分離，並把 realized viewport、mode/priority 與 explicit user intent 變成可驗證的輸入。

## 11. Fix Summary

實際修改：

- `TradingDesktopPanel`：唯一 responsive owner、coalesced lifecycle trigger、realized viewport clamp、divider drag tracking、diagnostics seam、session/palette rebind boundary。
- `TradingDetailPanel`：same-mode 不再重複觸發 responsive/revalidate；提供 tab/bounds/intelligence preferred-height 的 package-private test seam。
- `MarketIntelligencePanel`：content、scroll viewport 與 dynamic child tree 的 minimum/preferred/max size 明確交由 scroll viewport containment。
- `TradingDesktopLayoutPolicy`：COMPACT detail minimum 由 250 調整為 230；MINIMUM detail minimum 由 205 調整為 100，讓 1366×768 仍優先保留五檔/order entry 的交易工作區，detail 內容以 scroll 存活。
- 新增 `TradingDesktopRuntimeLayoutStabilityTest`。

以上均為 UI presentation／test scope，沒有新增 domain truth。

## 12. Realized Viewport

`applyResponsiveLayoutNow` 使用 `TradingDesktopPanel` 與 `bodySplit` 的 realized width/height；不使用螢幕尺寸或單純 preferred size 當 runtime divider truth。`safeDividerLocation` 以 body height 減 divider size 計算可用空間，再同時套用 trading/detail minimum allocation。

## 13. Single SplitPane Owner

結果：`SPLITPANE_SINGLE_OWNER = PASS`。

- outer vertical split 的 divider assignment 只在 `applyResponsiveLayoutNow` 發生。
- `doLayout()` 不再 assign divider。
- content refresh 不再 assign divider。
- generic divider property listener 不再作為第二 owner。
- user drag 只記錄 user state，不負責另建 responsive policy。

## 14. Layout Trigger Matrix

| Trigger | 允許 geometry policy | 說明 |
|---|---:|---|
| Initial realization | 是 | 需有 realized viewport |
| Viewport resize | 是 | 重新 plan 並 clamp |
| Mode transition / detail priority change | 是 | 由唯一 owner 執行 |
| Session UI rebind | 是 | session replacement 後重新對齊 presentation |
| Palette rebind | 是 | UI tree 重綁後恢復 geometry |
| Explicit user divider drag | 僅記錄／clamp | 不由 refresh 覆寫 |
| Tick / price / order-book refresh | 否 | 只更新 presentation data |
| Activity / recent changes refresh | 否 | 只更新 scroll content |
| Tab refresh | 否；除非 priority 真的改變 | 不因普通內容變化重置 divider |

## 15. Geometry Invariants

測試固定觀察：

- body split bounds 與 divider location。
- trading workspace bounds。
- detail workspace bounds。
- chart outer bounds。
- order-entry outer bounds。
- detail tab strip bounds。
- minimum/preferred dimensions、detail viewport height 與 intelligence preferred height。

在相同 realized viewport 下，0→1→3→0 activities、0→8 recent changes 與 100 次 workspace refresh 均不得改變 outer geometry；測試以 exact `Rectangle` equality 驗證。

## 16. Activity / Recent Stability

`TradingDesktopRuntimeLayoutStabilityTest` 建立 0、1、3 activity states 及 0、8 recent history states，並在每個 1920×1080、1600×900、1366×768 fixture 中反覆套用。結果：activity geometry、recent changes geometry 與 divider assignment counter 穩定，presentation refresh counter 可以增加但 responsive application/divider assignment 不因內容 refresh 增加。

## 17. Dynamic Content Containment

Market Intelligence 仍可動態重建內容，但 dynamic content 的高度被 `JScrollPane` viewport containment 吸收：

- content/scroll minimum size 設為可收縮。
- scroll preferred size 不再把 intelligence preferred height推成 detail outer size。
- scroll 最大尺寸允許填滿 detail workspace。
- 外層 detail split 由固定 minimum allocation 與 realized clamp 管理。

因此沒有建立第二份 Market Intelligence truth，也沒有把動態內容資料寫回 domain。

## 18. Divider Override

工程測試使用 `setUserDividerLocationForTest` 代表明確 user drag，驗證：

- refresh 前後 divider location 不變。
- activity/recent changes 不重置 user divider。
- tab switching 不重置 user divider。
- resize 後位置會被 clamp 到新的安全範圍，而不是產生負高度或不可見區域。
- listener install/remove 次數不造成 listener 累積。

實際 Windows mouse drag 仍需 native manual retest。

## 19. Resize Behavior

測試尺寸：1920×1080、1600×900、1366×768。FULL、COMPACT、MINIMUM 三種 mode 均能建立 production-like screen，並維持交易側優先 allocation；最小尺寸下 detail 仍保留 tab strip 與 scrollable content。

本次因 production layout gate 暴露最低尺寸配置不足，將 COMPACT detail minimum 收斂為 230、MINIMUM detail minimum 收斂為 100；這是 UI geometry 修正，不是交易規則變更。

## 20. First Realization

`addNotify`／`componentShown`／realized component resize 會 coalesce 成單一 pending request；layout 只在實際尺寸大於 0 時執行。沒有使用 monitor size 作為 divider truth，沒有新增 polling timer。

## 21. Tab Switching

測試覆蓋 holdings → intelligence → orders → intelligence 的 tab switching，並確認在沒有 priority/mode 真正變動時不改寫 user divider 與 outer bounds。`TradingDetailPanel.setResponsiveMode` 對同一 mode 直接 no-op，避免無意義的 revalidate。

## 22. Long Content

測試 fixture 包含長中文標題、3 activities、8 recent changes，並在 1600×900 與 1366×768 觀察 outer bounds。內容保持在 scroll viewport，沒有造成 chart/order entry/五檔外框被內容 preferred size 推走。

## 23. Modes

- `FULL_MODE = PASS_ENGINEERING`
- `COMPACT_MODE = PASS_ENGINEERING`
- `MINIMUM_MODE = PASS_ENGINEERING`

測試以三個 viewport 尺寸與 production layout gate 驗證。native visual 的字體、實際可讀性與使用者主觀操作仍待人工確認。

## 24. Diagnostics / Test Seam

新增 package-private `TradingDesktopPanel.LayoutDiagnostics`，只提供 test-side immutable geometry evidence，不輸出 production verbose log。欄位包含 realized viewport、trigger、mode、各 outer bounds、divider、min/preferred dimensions、tab index、user override 與 counters。

新增 `TradingDetailPanel` 的 selected tab/bounds/intelligence preferred height seam 與 `applyWorkspaceForTest`，用於不碰 domain 的 deterministic fixture。

## 25. Tests

本 Phase 新增：

- `StockMainAction/src/test/java/StockMainAction/view/trading/TradingDesktopRuntimeLayoutStabilityTest.java`

Targeted result：5 tests、0 failures、0 errors、0 skipped（包含既有 production layout/policy tests 與新 stability test）。

新 stability test 覆蓋：

- 1920×1080、1600×900、1366×768。
- 0/1/3 activity。
- 0/8 recent changes。
- 100 次 refresh。
- user divider override。
- resize clamp。
- tab switching。
- listener/component-height stability。

## 26. Regression

完整指令：

```text
mvn -q test
```

結果：

```text
Tests run: 656
Failures: 0
Errors: 0
Skipped: 2
```

既有 formal UI、market intelligence、persistence、RNG continuation、order sequence、Kevin、Black Shark、Yongsheng 與 Lao Wang regression 均通過。

## 27. Information Boundary

本次新增 diagnostics 只在 package-private test seam 使用；沒有將 Belief、Goal、GoalThesis、Risk、private actor state 或 future OrderIntent 加入正式 UI projection。Market Intelligence 仍只使用既有 public projection。

結論：information boundary leak = 0（以 source scope 與 full test regression 證據判定）。

## 28. Domain / Persistence Boundary

- `OrderBook` 仍是唯一 matching authority。
- `UserAccount` / `AccountLedger` 仍是唯一 accounting truth。
- 價格仍只由實際成交改變。
- `GameSessionRuntime`、snapshot、restore、atomic publish、codec、repository 未修改。
- 沒有 persistence schema/data contract 變更。

結果：`PERSISTENCE_SCHEMA_CHANGE = NONE`、`FOUNDATION_REOPEN = NONE`。

## 29. P0 / P1 / P2

- P0：0。
- P1：0（本次兩個 layout P1 已由工程修正與 headless deterministic evidence 證明不再由內容 refresh 觸發）。
- P2：0 個新增未解決 defect。

Native visual manual retest 是驗收狀態，不是已宣稱解決的 P2；在 native evidence 完成前，整體決策維持 REVIEW。

## 30. Native Visual Status

```text
NATIVE_VISUAL_ACCEPTANCE = MANUAL_REQUIRED
VISUAL_EVIDENCE = UNAVAILABLE_IN_THIS_EXECUTION
```

本次沒有可用的 native Swing screenshot，未建立 `phase-3b3-2` after evidence。應在 Windows native application 中重測首次開啟、最大化、三個尺寸、activity 出現/消失、recent history 變化與實際 divider mouse drag。

## 31. Acceptance Matrix

| Area | Result | Evidence |
|---|---|---|
| Runtime layout engineering | PASS | targeted + full Maven |
| Root cause identified | PASS | lifecycle/source audit |
| Single SplitPane owner | PASS | source audit + diagnostics |
| Initial automatic layout | PASS_ENGINEERING | realized viewport fixture |
| Tick geometry invariant | PASS | exact bounds fixture |
| Activity geometry stability | PASS | 0/1/3 + refresh loop |
| Recent changes stability | PASS | 0/8 fixture |
| Divider drag state stability | PASS_ENGINEERING | deterministic user override seam |
| Resize clamp | PASS_ENGINEERING | 1920/1600/1366 fixture |
| FULL / COMPACT / MINIMUM | PASS_ENGINEERING | production layout regression |
| Dynamic content containment | PASS | scroll viewport assertions |
| Information boundary | PASS | source scope + regression |
| Persistence contract | PASS / unchanged | full persistence tests |
| Native desktop visual | MANUAL_REQUIRED | no native screenshot |

## 32. Before / After

| Issue | Before | Change | After |
|---|---|---|---|
| P1-A initial lower detail hidden | initial layout可能依賴未 realized preferred size，需手動拖 divider | realized viewport initial trigger + safe clamp | engineering fixture 首次 layout 可見，不需 refresh 後拖曳 |
| P1-B activity 造成整體跳動 | `doLayout()` 重套 policy；dynamic content preferred size 影響 outer split | `doLayout()` 不再套 policy；scroll containment | activity/recent refresh 不改 outer bounds |
| Divider 被 refresh 覆寫 | generic property listener 推測 user override | BasicSplitPaneDivider press/release tracking | user override 持續，resize only clamp |
| 最小 viewport trading side 過度壓縮 | detail minimum allocation 阻塞 order book/order entry | minimum mode detail allocation 100px，保留交易側 | 1366×768 production layout test 通過 |

## 33. Remaining Risks

- 尚未取得 Windows native screenshot，因此實際字體、DPI、window decoration、真實 mouse drag 手感仍未被本次自動測試覆蓋。
- 不同 Look-and-Feel 或 OS DPI 可能使 realized minimum/preferred size 與 headless fixture 略有差異；native retest 需確認仍可讀且無 overlap。
- `MarketIntelligencePanel` 仍會重建 dynamic content component tree；目前已隔離 outer geometry，但若未來增加更多 dynamic tabs，應沿用 scroll containment，不得重新把 content preferred size提升為外層 truth。
- P2/P3 級的視覺細節不在本 Phase 重新設計範圍。

## 34. Rollback

若 native retest 發現 layout regression，可回滾本 Phase 的 UI-only變更：

- `TradingDesktopPanel` 恢復至 Phase 3B.3.1 presentation 版本。
- `TradingDetailPanel`、`MarketIntelligencePanel` 與 `TradingDesktopLayoutPolicy` 的本 Phase UI sizing/containment 變更可獨立回退。
- 新增 stability test 與 diagnostics seam 可移除，不影響 domain/persistence。

不得以 rollback 方式修改或回退使用者其他未提交的 domain/persistence 變更；目前 worktree 原本已有大量跨 phase dirty changes，本報告只列本 Phase scope。

## 35. Decision

```text
PHASE_3B_3_2 = REVIEW
ENGINEERING_LAYOUT_REPAIR = PASS
ROOT_CAUSE_IDENTIFIED = YES
SPLITPANE_SINGLE_OWNER = PASS
INITIAL_AUTO_LAYOUT = PASS_ENGINEERING
MANUAL_DIVIDER_REQUIRED = NO_ENGINEERING
TICK_GEOMETRY_INVARIANT = PASS
ACTIVITY_GEOMETRY_STABILITY = PASS
RECENT_CHANGES_GEOMETRY_STABILITY = PASS
DIVIDER_DRAG_STABILITY = PASS_ENGINEERING
FULL_MODE = PASS_ENGINEERING
COMPACT_MODE = PASS_ENGINEERING
MINIMUM_MODE = PASS_ENGINEERING
INFORMATION_BOUNDARY_LEAKS = 0
PERSISTENCE_SCHEMA_CHANGE = NONE
FOUNDATION_REOPEN = NONE
PHASE_3B_1_REOPEN = NONE
PHASE_3B_2_REOPEN = NONE
NATIVE_VISUAL = MANUAL_REQUIRED
READY_FOR_NATIVE_RETEST = YES
```

## 36. Stop / Next

本 Phase 的工程修正、targeted tests、full Maven regression、compile 與 diff check 完成後停止。下一個必要動作是人工 Windows native retest，不是開始 Phase 3B.4。

在 native retest 前：

1. 啟動正式 `StockMarketSimulation` / MainView。
2. 確認第一次開啟與最大化時 lower detail / Market Intelligence 可見。
3. 在 1920×1080、1600×900、1366×768 檢查 chart、order book、order entry、detail tabs。
4. 讓 activity 從 0→1→3→0、recent changes 增減，確認外層 divider 不跳動。
5. 實際拖曳 divider，重刷數個 tick，再 resize，確認 user position 保留且安全 clamp。
6. 若可用，將 before/after screenshots 存至 `docs/ui/evidence/phase-3b3-2-before/` 與 `docs/ui/evidence/phase-3b3-2-after/`。

不得在本 Phase 自動開始 Phase 3B.4 或其他後續 gameplay／cognition／persistence 工作。

