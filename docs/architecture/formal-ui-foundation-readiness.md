# Formal UI Foundation Readiness

狀態：`PHASE3A_FORMAL_UI_V1_IMPLEMENTED`

Phase：`2F.3 — Core Foundation & Persistence V1 Final Freeze Gate`

日期：2026-09-20

本文件是 readiness audit，不是 Formal Trading UI 實作規格，也沒有在 Phase2F.3 建立新的 Swing facade、Save/Load button、autosave 或 Career UI。

Phase 3A follow-up：`FormalTradingQueryFacade`、`FormalTradingCommandGateway` 與
`FormalTradingScreenPanel` 已依本 readiness audit 建立；下列 Phase2F.3 文字保留為
freeze 時點的歷史紀錄，現況完成證據以
`docs/implementation/phase-3a-formal-trading-ui-v1-report.md` 為準。
下列 readiness matrix 是 Phase2F.3 freeze 時點的 audit snapshot；Phase3A 完成後的
current evidence 請以本文件第 6 節與 Phase3A report 為準。

## 1. Readiness conclusion

核心 runtime 已具備讓 Formal UI 建立 adapter 的基礎：`GameSessionRuntime` 提供唯一 current session、generation、tick boundary、publish listener 與玩家 command route；`StockMarketController` 已在 publish 後重新綁定 model／transaction／order listeners。正式 UI 仍應透過 immutable query projection 與 command adapter 讀寫，不應直接把 model graph 當成公開契約。

結論（Phase2F.3 freeze 時點）：`READY_FOR_FORMAL_UI_WITH_ADAPTERS`；目前實作狀態見
第 6 節，為 `PHASE3A_FORMAL_UI_V1_IMPLEMENTED`。

## 2. Boundary matrix

| UI concern | Current evidence | Readiness |
| --- | --- | --- |
| session root / current generation | `GameSessionRuntime.currentModel()`、`currentGeneration()`、session listener | `READY` |
| public market query | existing `StockMarketModel`／view snapshots；尚需 immutable query facade | `READY_ADAPTER` |
| player account query | `UserAccount`／`AccountLedger` existing owner；尚需 read projection | `READY_ADAPTER` |
| player order query | `OrderBook`／order viewer existing snapshots；尚需 session-scoped query adapter | `READY_ADAPTER` |
| player trade history | transaction listener／journal existing path；尚需 formal projection | `READY_ADAPTER` |
| participant public identity | named-actor public projection existing；private state 不應外露 | `READY_ADAPTER` |
| market intelligence projection | existing public market data／analysis path；不得輸出 truth-only fields | `READY_ADAPTER` |
| BUY／SELL／limit command | `GameSessionRuntime.executeMarket*Result`、`executeLimit*Result` | `READY_ADAPTER` |
| cancel command | `GameSessionRuntime.cancelAllOrders()` | `READY_ADAPTER` |
| matching mode command | `GameSessionRuntime.changeMatchingMode()` | `READY_ADAPTER` |
| save command | `GameSessionPersistenceService.save(...)` 已存在，尚未由 UI facade 接線 | `READY_ADAPTER` |
| load command | `GameSessionPersistenceService.loadAndPublish(...)` 已存在，尚未由 UI facade 接線 | `READY_ADAPTER` |
| post-publish rebind | `StockMarketController.onSessionPublished(...)` 重新綁 listener／view model | `READY_ADAPTER` |

## 3. Private cognition boundary

以下資料仍為 NPC private truth，不得出現在 Career／Formal UI 的一般 projection、tooltip、command result 或 market intelligence panel：

- `BeliefView`、`BeliefSnapshot`、`BeliefKey`、confidence、evidence freshness；
- `GoalThesis`、`GoalEvidenceState`、private `GoalDecision`、goal coordinator diagnostics；
- `RiskRecoveryPolicy` 的 private assessment／pause reason；
- actor private Strategy state、Memory、Relationship、Portfolio truth 與尚未送出的 Order。

本 audit 對 `view/` 與 `controller/` 搜尋上述 private cognition type，未發現正式 UI 直接引用；debug／test diagnostics 仍可在受控邊界使用。

## 4. Required adapter shape for the next UI work

下一個 UI phase 應先建立：

1. `GameSessionRuntime` 對外的 immutable public-market／player-account／orders／transactions query facade。
2. 以 generation 或 session token 綁定的 command adapter；stale command 必須 fail closed。
3. 將 `GameSessionPersistenceService` 以明確 save／load result 與 error projection 接入 UI，而非讓 Swing 直接操作 codec／repository。
4. publish 後一次性替換 projection source，避免舊 session listener 將資料寫回新畫面。
5. Career／Sandbox capability gate；debug truth 只能透過 debug surface 顯示。

## 5. Explicit non-claims（Phase2F.3 freeze 時點）

- 本節只記錄 Phase2F.3 freeze 時點，不取代 Phase3A implementation report；Phase3A
  完成狀態以第 6 節及 `docs/implementation/phase-3a-formal-trading-ui-v1-report.md`
  為準。
- 本 phase 不新增第二個 market／account／portfolio，也不改變 OrderBook、AccountLedger、price、Goal 或 Risk authority。
- 本 phase 不啟用 Production default、autosave、cloud persistence、Career persistence 或任何 private NPC UI。

## 6. Phase 3A completion update

- 正式 UI 現在透過 `GameSessionRuntime` 的單一 generation boundary 取得
  `FormalTradingViewSnapshot`，並透過 `FormalTradingCommandGateway` 執行交易、取消、
  儲存與載入；Swing 不直接操作 `OrderBook`、`UserAccount` 或 codec/repository。
- Phase 3A 保留本文件的所有 non-claims：沒有啟用 Belief/Goal 私有資料、沒有改變
  production actor mode、沒有新增第二個 market/account/portfolio，也沒有取代既有
  legacy `MainView` tabs。
- `save/load` 已成為正式畫面可用的 adapter command；Career rollout、Sandbox 真值
  surface、autosave、跨程序 lock 與正式 UI 的完整視覺驗收仍不是本 phase 目標。
