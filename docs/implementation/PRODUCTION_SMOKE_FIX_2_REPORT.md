# PRODUCTION-SMOKE-FIX-2 報告

## Reproduction

正式入口為：

```text
StockMarketSimulation
→ StockMarketController
→ MainView
→ 遊戲選單
```

修正前，`MainView` 的「儲存遊戲…」與「載入遊戲…」都呼叫同一個 boolean helper：

```text
儲存遊戲 → promptSessionCommand(true)
載入遊戲 → promptSessionCommand(false)
```

helper 對兩種模式都使用同一個 `JOptionPane.showInputDialog`，提示文字固定為「存檔名稱」。因此玩家點選「載入遊戲」時，會看到具有儲存語意的 UI。Source trace 另確認原本的 `false` 分支確實最後呼叫 `loadSession`，問題位於 command/dialog routing seam，而非 persistence restore route。

Standalone `ModernTradingWindow` 也使用相同的 boolean + 共用「存檔名稱」輸入框模式，因此一併修正同類 production/demo routing defect。

## Root Cause

根因是以 `boolean save` 表示兩個不同的 player action，並讓 Save／Load 共用同一個 save-style dialog 語意：

1. action 型別不足以表達 `SAVE` 與 `LOAD` 的產品語意。
2. Load dialog 的 title/prompt 沒有區分「載入」與「儲存」。
3. boolean copy/paste seam 使未來很容易把 Load 誤接到 Save route。

本修正沒有發現或修改 `GameSessionPersistenceService`、snapshot、codec、repository、RNG、detached restore 或 atomic publish 的 routing defect。

## Production Menu Wiring Before

| Action | 修正前 UI listener | Dialog | 最終 route |
|---|---|---|---|
| 儲存遊戲 | `promptSessionCommand(true)` | 共用「存檔名稱」 | `saveSession` → `gateway.save` |
| 載入遊戲 | `promptSessionCommand(false)` | 共用「存檔名稱」 | `loadSession` → `gateway.load` |
| 新遊戲 | production `MainView` 沒有此 menu item | N/A | 未發現同類錯誤 wiring |
| Exit | production `MainView` 沒有此 menu item；使用視窗 close | N/A | `StockMarketController.windowClosing` → `close` → dispose/exit |

## Production Menu Wiring After

新增 typed `SessionMenuCommand` routing seam：

```text
儲存遊戲… → SessionMenuCommand.SAVE
載入遊戲… → SessionMenuCommand.LOAD
```

兩個 production 與 standalone listener 都不再傳遞 boolean，而是傳遞明確 enum。dialog 也改為 mode-specific：

```text
SAVE title  = 儲存遊戲
SAVE prompt = 請輸入要儲存的存檔名稱
LOAD title  = 載入遊戲
LOAD prompt = 請輸入要載入的存檔名稱
```

`SessionMenuCommand.dispatch(...)` 只做 typed dispatch，不重新判斷 domain business logic。

## Save Route

**SAVE_ROUTE = PASS**

```text
SAVE menu
→ SessionMenuCommand.SAVE
→ TradingDesktopPanel.saveSession(slot)
→ FormalTradingCommandGateway.save(generation, slot)
→ GameSessionPersistenceService.save(...)
```

既有 generation guard、帳務、撮合與 persistence boundary 保持不變。

## Load Route

**LOAD_ROUTE = PASS**

```text
LOAD menu
→ SessionMenuCommand.LOAD
→ TradingDesktopPanel.loadSession(slot)
→ FormalTradingCommandGateway.load(generation, slot)
→ GameSessionPersistenceService.loadAndPublish(...)
→ 既有 detached restore / validation / atomic publish / UI rebind
```

Load 不再使用 save-style dialog 語意，也沒有呼叫 save route。

## Persistence Boundary Audit

本次只修改 UI/application routing seam：

- 未修改 `GameSessionSnapshot`、snapshot capture/restore。
- 未修改 versioned codec、save repository 或 `GameSessionPersistenceService` semantics。
- 未修改 dynamic elite RNG topology restore、strict RNG validation 或 deterministic continuation。
- 未修改 `OrderBook`、`AccountLedger`、`UserAccount`、交易撮合、價格或 settlement。
- 未新增第二個 persistence truth，也未繞過 `FormalTradingCommandGateway`。

## Tests

新增 `SessionMenuCommandTest`，以 headless-safe 最小 seam 驗證：

1. `SAVE` dispatch 只到 `saveSession`。
2. `LOAD` dispatch 只到 `loadSession`。
3. SAVE 與 LOAD 使用不同 enum 與不同 dialog title/prompt。

Targeted test：

```text
mvn -q -Dtest=SessionMenuCommandTest test
Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
```

正式選單 audit 也涵蓋：

- Save：已接到 `SessionMenuCommand.SAVE`。
- Load：已接到 `SessionMenuCommand.LOAD`。
- New Game：正式 `MainView` 沒有該 menu action，本次未新增功能。
- Exit：維持既有 window-closing lifecycle，本次未改動。

## Regression

```text
mvn -q test
Tests run: 603, Failures: 0, Errors: 0, Skipped: 2

mvn -q -DskipTests compile
PASS

git diff --check
PASS
```

`git diff --check` 輸出只有既有 dirty worktree 的 LF/CRLF conversion warnings，沒有 whitespace error；本次沒有清理或回復其他使用者變更。

## P0/P1/P2

### P0

```text
P0 = 0
```

沒有發現 UI bypass accounting/matching、混合 authoritative session 或 persistence corruption。

### P1

```text
P1 found before fix = 1
P1 remaining after fix = 0
```

已修正 Load 顯示 Save UI 語意以及 boolean routing seam。

### P2

```text
P2 new = 0
```

## Review Result

Focused code review 結果：**No findings**。

變更範圍限定於：

- `MainView` production menu listener/dialog routing。
- `ModernTradingWindow` standalone 同類 menu listener/dialog routing。
- `TradingDesktopPanel` 對 typed target contract 的既有 route adapter。
- `SessionMenuCommand` typed routing seam。
- 對應 headless regression test。

未進行 native desktop click-through re-run；本報告的 route correctness 由 production source trace、typed seam test、完整 Maven regression 與 compile 證明。若要重新取得人工原生視窗 evidence，仍可另行執行 production smoke，但不構成本次 persistence/foundation reopen。

## Final Decision

```text
PRODUCTION_SMOKE_FIX_2 = PASS
SAVE_ROUTE = PASS
LOAD_ROUTE = PASS
FOUNDATION_REOPEN_NONE
PERSISTENCE_REOPEN_NONE
```

