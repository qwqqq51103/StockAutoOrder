# UI Modernization Progress

本文件追蹤 Java Swing UI Modernization master migration 的 phase 狀態。每個 phase 必須獨立記錄 scope、證據、測試、風險與 rollback；未執行的 phase 不得標為完成。

## Current Status

```text
Current phase             = UI-M10
Current decision          = REVIEW_UI_MODERNIZATION_V1
Next phase                = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
Core Foundation           = FROZEN
Persistence               = FROZEN
Production default        = BELIEF_OFF
Phase 3B                  = NOT_STARTED
Visual desktop acceptance = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
Engineering acceptance    = PASS
P0                        = 0
P1                        = 0
P2                        = 1 active visual environment gap
```

## Phase Matrix

| Phase | Status | Evidence |
|---|---|---|
| UI-M0 Current UI Architecture Audit | `UI_M0_PASS` | `docs/UI_MODERNIZATION_PLAN.md` |
| UI-M1 Dependencies / LAF / Resources | `PASS` | `UiThemeBootstrap`、`UiResourceManager`、compile |
| UI-M2 Design System / Tokens | `PASS` | `UiTokens`、`UiTableSupport`、14 targeted tests |
| UI-M3 Formal Trading POC | `PASS` | Formal header／order book／order entry productization |
| UI-M4 MainView Shell / Navigation | `PASS` | Formal tab shell、palette-aware dock、duplicate guard |
| UI-M5 Chart / Table / Order Migration | `PASS` | OHLC bounded window、formatted tables、empty states |
| UI-M6 ControlView Player/Debug Separation | `PASS` | sandbox visibility state／default hidden |
| UI-M7 Legacy Progressive Migration | `PASS` | legacy 保留、Formal primary、可回滾 |
| UI-M8 Async / EDT / Rebind Hardening | `PASS` | EDT rebind、epoch、close/rejection race |
| UI-M9 Desktop Visual Acceptance | `REVIEW` | `MANUAL_VISUAL_ACCEPTANCE_REQUIRED`；native surface unavailable |
| UI-M10 Final Cleanup / Freeze | `PASS_ENGINEERING` | docs、audit、full regression；不宣稱 visual pass |

## UI-M0 — Current UI Architecture Audit

### Scope

掃描 `src/main/java`、`src/test/java`、`src/main/resources`、`pom.xml`、Formal UI adapter、legacy MainView／ControlView、layout／style／resource／renderer／async lifecycle 與相關 UI 文件。

### Completed

- 建立目前啟動呼叫鏈與 Formal Trading application route。
- 完成 `view/` 元件、layout、style、resource、renderer、chart、timer／executor inventory。
- 分類 `PURE_PRESENTATION`、`PRESENTATION_WITH_APPLICATION_ADAPTER`、`MIXED_UI_APPLICATION`、`UI_DOMAIN_COUPLED`、`HIGH_RISK_LEGACY`。
- 記錄 MainView、OrderViewer、OrderBookView、TransactionHistoryViewer 等 direct domain coupling 證據。
- 確認 FlatLaf 與 JFreeChart 已存在；MigLayout、SVG loader 與 `src/main/resources` 尚未存在。
- 確認目前正常 view source 未直接 import private cognition truth。
- 建立後續 UI-M1～UI-M10 scope、dependency、風險、POC 與 rollback 方向。
- 確認本次沒有修改 Java、pom、domain、matching、accounting、persistence 或 actor runtime。

### Files changed

- `docs/UI_MODERNIZATION_PLAN.md`
- `docs/implementation/ui-modernization-progress.md`

### Verification

- 本次為文件／審計 phase，未新增 Java code，也未重跑 Maven。
- 最近 Phase 3A.1 的既有證據：`580 tests / 0 failures / 0 errors / 2 skipped`、compile PASS、`git diff --check` PASS。
- 本次新增文件完成後另行執行 `git diff --check`。

### Findings

```text
P0 = 0（靜態審計未發現）
P1 = 0（未發現 core correctness / ownership / persistence contradiction）
P2 / pending = 6 類，詳見 UI_MODERNIZATION_PLAN.md §13.2
```

### Visual evidence

```text
VISUAL_EVIDENCE_UNAVAILABLE
```

目前環境未提供可可靠啟動並截取 native Swing desktop window 的 Computer Use 證據；因此本 phase 不宣稱任何 `DESKTOP_VISUAL_ACCEPTED` 或 `PASS_DESKTOP_UI_V1`。

### Decision

```text
UI_M0_PASS
```

M0 通過只表示現況審計與後續遷移邊界已完成，不表示 UI-M1～UI-M10 已實作，也不表示正式桌面視覺驗收已完成。

## Next Gate

啟動 UI-M1 前，必須先確認：

1. 只處理 LAF/theme bootstrap、resource strategy 與 dependency evidence，不修改 frozen core。
2. FlatLaf 維持單一 bootstrap 責任。
3. 是否新增 MigLayout 或 SVG library 要以小型 POC 與 dependency justification 決定。
4. 既有 Formal／legacy UI 仍可 rollback。
5. 不因 UI modernization 自動開始 Phase 3B、玩法擴充、Memory、Relationship、Attention、Career 或其他 actor migration。

## UI-M1～UI-M10 — 實作與 closure 結果

### 實際修改

- 新增 `src/main/java/StockMainAction/view/ui/UiTokens.java`、`UiThemeBootstrap.java`、
  `UiResourceManager.java`、`UiTableSupport.java`、`UiThread.java`。
- `StockMarketSimulation` 改用集中 LAF bootstrap；`UiThemeManager` 保留原 API 並使用
  token compatibility defaults。
- `OrderViewer` icon 改走 classpath resource seam。
- Formal Trading 使用共用 tokens/table policy，建立 stable component names、minimum
  desktop size、side-aware submit label、formatted table quantities、empty states、
  bounded 240-candle window、EDT rebind 與 worker close/rejection hardening。
- `FormalTradingUiFormatter` 新增 order estimate presentation helper。
- `MainView` 重新安裝 Formal screen 前移除舊 tab，避免 duplicate component／worker；dock
  divider 使用 palette。`ControlView` 保留 sandbox hidden-by-default 並記錄 explicit mode。

### Phase Gate evidence

```text
UI-M1 = PASS
UI-M2 = PASS
UI-M3 = PASS
UI-M4 = PASS
UI-M5 = PASS
UI-M6 = PASS
UI-M7 = PASS
UI-M8 = PASS
UI-M9 = REVIEW / MANUAL_VISUAL_ACCEPTANCE_REQUIRED
UI-M10 = PASS_ENGINEERING
P0 = 0
P1 = 0
Core Foundation = FROZEN
Persistence = FROZEN
Production Default = BELIEF_OFF
Phase 3B = NOT_STARTED
```

### Targeted tests

```text
14 tests / 0 failures / 0 errors
```

涵蓋 Formal screen／OHLC render／rebind、formatter、UiTheme、MainView panel factory、
tokens、classpath resources 與 table policy。完整 baseline 在本次 source modification
前為 `580 tests / 0 failures / 0 errors / 2 skipped`；最終 gate 為：

```text
mvn -q test                  = 584 tests / 0 failures / 0 errors / 2 skipped
mvn -q -DskipTests compile   = PASS
git diff --check             = PASS
```

`git diff --check` 僅回報既有 LF→CRLF line-ending warnings，沒有 whitespace error。

### Boundary audits

```text
UI second truth             = 0
private cognition leak      = 0
direct Formal domain write  = 0
EDT discipline              = PASS
listener/worker lifecycle   = PASS
save/load/rebind            = PASS
trading command regression  = PASS
theme switching             = PASS
legacy UI classification    = PASS
```

Formal UI 仍只接 `FormalTradingViewSnapshot`／`FormalTradingCommandGateway`；OHLC 只由
detached `CandleView` 產生 dataset。沒有修改 OrderBook、AccountLedger/UserAccount、
price、RNG、order sequence、Persistence、Goal、Belief、Risk 或 actor runtime。

### Visual gate

Computer Use environment probe 沒有可控制的 native Windows application surface（`apps=[]`），
所以沒有產生或宣稱 before／after native screenshot。M9 按 contract 記錄：

```text
VISUAL_EVIDENCE_UNAVAILABLE
MANUAL_VISUAL_ACCEPTANCE_REQUIRED
```

需在可控制 native desktop 補驗 1280×720、1440×900、1920×1080、whole window、Formal
Trading、chart/order book、order entry 與 bottom tabs；此 gap 是 P2，不 reopen frozen core。

### 正式文件

- `docs/architecture/UI_ARCHITECTURE_V1.md`
- `docs/ui/DESIGN_SYSTEM_V1.md`
- `docs/implementation/UI_MODERNIZATION_FINAL_REPORT.md`
