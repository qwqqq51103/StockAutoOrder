# UI Modernization Final Report

日期：2026-09-21  
範圍：`UI-M1 → UI-M10`  
Baseline checkpoint：`UI-M0 = UI_M0_PASS`

## 1. Executive result

```text
Engineering acceptance = PASS
UI modernization decision = REVIEW_UI_MODERNIZATION_V1
Visual decision = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
P0 = 0
P1 = 0
Core Foundation = FROZEN
Persistence = FROZEN
Production Default = BELIEF_OFF
Phase 3B = NOT_STARTED
```

本次已完成 UI-M1～UI-M8 的工程實作與 UI-M10 closure。UI-M9 無法取得真正 native
Swing window／screenshot，因此不能宣稱 desktop visual acceptance；這是環境限制與待人工
驗收的 P2，不是 implementation failure。

## 2. Phase gate result

| Phase | Result | Change |
|---|---|---|
| UI-M1 | `PASS` | LAF bootstrap、classpath resource、theme seam |
| UI-M2 | `PASS` | tokens、palette、table policy、formatter extension |
| UI-M3 | `PASS` | Formal market/player header、order entry、feedback |
| UI-M4 | `PASS` | MainView shell palette、formal tab contract |
| UI-M5 | `PASS` | OHLC／volume bounded projection、formatted tables、empty state |
| UI-M6 | `PASS` | ControlView sandbox visibility state |
| UI-M7 | `PASS` | formal primary surface + legacy rollback coexistence |
| UI-M8 | `PASS` | EDT rebind、epoch、worker close/rejection hardening |
| UI-M9 | `REVIEW` | native visual evidence unavailable |
| UI-M10 | `PASS_ENGINEERING` | docs、audit、full regression；visual remains manual gate |

每個 phase 均維持 `P0=0`、`P1=0`，沒有觸發 Foundation/Persistence reopen 或停止 gate。

## 3. Production Java changes

新增：

- `StockMainAction.view.ui.UiTokens`：spacing、surface、typography、Taiwan market semantic
  color、theme compatibility defaults、Formal minimum dimensions。
- `StockMainAction.view.ui.UiThemeBootstrap`：FlatDarkLaf → system LAF fallback 的單一
  startup policy。
- `StockMainAction.view.ui.UiResourceManager`：classpath-only optional icon/resource lookup。
- `StockMainAction.view.ui.UiTableSupport`：table row/header/sorting/numeric alignment 共用
  policy。
- `StockMainAction.view.ui.UiThread`：EDT lifecycle entry helper。

修改：

- `StockMarketSimulation` 改用 `UiThemeBootstrap`，不改 production default。
- `UiThemeManager` 改由 `UiTokens.darkDefaults()` 提供既有 dark compatibility map，保留
  light restore 行為。
- `OrderViewer` 的 icon 改由 `UiResourceManager` 讀 classpath，缺少 asset 時 graceful。
- `FormalTradingScreenPanel` 接入 tokens/table policy、stable component names、minimum
  desktop size、side-aware submit label、formatted quantities、empty states、bounded
  240-candle visible window、EDT rebind 與 worker rejection hardening。
- `FormalTradingUiFormatter` 新增 `orderEstimate`，集中估算顯示語意。
- `MainViewPanelFactory` 使用共用 tokens；`MainView` formal tab 重裝前移除舊 tab，避免
  duplicate component／worker；dock divider 改用 palette。
- `ControlView` 記錄 explicit sandbox visibility state，保留既有 hidden-by-default gate。

沒有修改 OrderBook、AccountLedger/UserAccount、StockMarketModel matching／settlement、
price、RNG、order sequence、Persistence service/codec/repository、Goal、Belief、Risk 或
actor runtime。

## 4. Final runtime flow

```text
StockMarketSimulation
  → UiThemeBootstrap
  → StockMarketModel + GameSessionRuntime
  → MainView + ControlView
  → StockMarketController
  → FormalTradingQueryFacade / FormalTradingCommandGateway
  → FormalTradingScreenPanel
  → immutable snapshot on EDT / scalar command on worker
```

Query、command、save/load 與 rebind 仍由既有 application boundaries 負責。UI 沒有第二個
matching engine、account、portfolio、price 或 candle truth。

## 5. Audits

| Audit | Result | Evidence |
|---|---|---|
| UI second truth | `0` | chart dataset 由 `CandleView` 建立；無 UI candle reconstruction |
| private cognition leak | `0` | view source 未直接 import Belief/Goal/Risk/OrderIntent truth |
| direct Formal domain mutation | `0` | Formal panel 只持有 facade/gateway |
| EDT discipline | `PASS` | existing tests + `UiThread` rebind + single worker |
| listener lifecycle | `PASS` | close shutdown、duplicate formal tab removal、rebind regression |
| save/load/rebind | `PASS` | existing generation guard/persistence tests + Formal rebind test |
| trading command regression | `PASS` | gateway tests + existing command regression |
| theme switching | `PASS` | UiThemeManager compatibility test |
| legacy classification | `PASS` | Formal primary；legacy retained；sandbox tabs gated |

## 6. Visual evidence

Computer Use environment probe 回傳沒有可控制的 native application surface（`apps=[]`），
因此本次沒有實際 rendered screenshot。沒有建立假的 before/after 圖片，也沒有把 headless
BufferedImage chart test 當成 desktop visual acceptance。

```text
Before screenshots = UNAVAILABLE
After screenshots  = UNAVAILABLE
Visual status      = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
```

需要人工在可控制 Windows desktop 執行並記錄：whole window、Formal screen、chart/order
book、order entry、bottom tabs，以及 1280×720、1440×900、1920×1080 resize 結果。

## 7. Test evidence

M0 後 baseline：

```text
mvn -q test
580 tests / 0 failures / 0 errors / 2 skipped
```

本次 targeted UI regression：

```text
14 tests / 0 failures / 0 errors
```

新增／強化 evidence：

- `UiTokensTest`
- `UiResourceManagerTest`
- `UiTableSupportTest`
- `FormalTradingUiFormatterTest` order estimate assertion
- `FormalTradingScreenPanelTest` minimum size assertion
- existing Formal OHLC chart render、rebind、UiTheme、MainView factory tests

Final gate commands：

```text
mvn -q test
mvn -q -DskipTests compile
git diff --check
```

最終實際結果：

```text
mvn -q test                  = 584 tests / 0 failures / 0 errors / 2 skipped
mvn -q -DskipTests compile   = PASS
git diff --check             = PASS
```

`git diff --check` 的輸出只有工作樹既有的 LF→CRLF line-ending warnings，沒有 whitespace
error；這些 warnings 不影響 check exit code 0。

## 8. Risk classification

```text
P0 = 0
P1 = 0
P2 = 1 active residual
```

唯一 active P2 是 native visual evidence／manual resize acceptance unavailable。另有既有
legacy coupling、asset inventory、DPI、MigLayout/SVG 是否引入等 non-blocking follow-up；
它們未被誤標成已完成，也沒有要求重開 frozen core。

## 9. Rollback

- `UiThemeBootstrap` 可回到 system LAF fallback；`UiThemeManager` compatibility API 保留。
- Formal tab 可移除／重裝，legacy MainView／ControlView tabs 保留。
- `UiTableSupport`／tokens 只影響 presentation；可逐 panel 回退至原 styling。
- Formal command/query/persistence route 未變；任何 UI regression 不需改 domain 來繞過 gate。

## 10. Final recommendation

```text
REVIEW_UI_MODERNIZATION_V1
MANUAL_VISUAL_ACCEPTANCE_REQUIRED
```

在完成 native desktop visual acceptance 前，不宣稱 `PASS_DESKTOP_UI_V1`，也不開始
Phase 3B。下一個動作只應是人工視覺驗收／必要的單一 UI reconciliation；不得藉此擴大到
玩法、Core Foundation、Persistence、Memory、Relationship、Attention、Career 或新 actor。

## 11. Final gate classification

```text
Decision                 = REVIEW_UI_MODERNIZATION_V1
Engineering acceptance   = PASS
Visual acceptance        = MANUAL_VISUAL_ACCEPTANCE_REQUIRED
Foundation reopen        = NONE
Persistence reopen       = NONE
Blocking P0/P1           = NONE
Phase 3B                 = NOT_STARTED
```

## 12. Independent implementation review

依 Phase scope、UI application boundary、EDT／worker lifecycle、resource lookup、private
cognition boundary、second-truth audit、regression evidence 與 scope creep 重新檢查後：

```text
P0 findings = 0
P1 findings = 0
P2 findings = 1（native desktop visual acceptance 尚未具備執行環境）
Review      = engineering changes acceptable；visual gate remains REVIEW
```

未發現 UI 直接寫入 matching／accounting、Formal UI 直接持有 domain truth、private
cognition leak、第二套 OHLC truth、未受 generation 保護的 stale command，或新增 RNG／
玩法語意的 scope creep。
