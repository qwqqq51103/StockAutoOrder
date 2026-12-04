# Phase 3A Formal Trading UI V1 Implementation Report

日期：2026-09-20  
Phase：`3A — Formal Trading UI V1 Foundation & Main Trading Screen`  
範圍：正式 UI adapter、主交易畫面 V1、generation-bound commands、save/load rebind

## 1. Executive result

Phase 3A implementation correctness：`PASS`。

正式 UI 已形成：

```text
detached query projection
  + generation-bound command gateway
  + existing MainView integration
  + runtime/persistence publish rebind
```

Core Foundation V1、Persistence V1、OrderBook、AccountLedger、price fill-only rule 與
既有 actor modes 沒有被重新定義。正式 default 仍為既有 legacy／`BELIEF_OFF`；本 phase
不是 Career rollout。

## 2. 實際新增／修改 classes

### Application facade

- `FormalTradingViewSnapshot`：immutable detached aggregate 與 nested projections。
- `FormalTradingQueryFacade`：在單一 runtime boundary 捕捉 market/account/order/trade/
  candle/public-event/public-participant projection。
- `FormalTradingCommandGateway`：交易、取消、save、load mutation boundary。
- `FormalCommandResult`、`FormalCommandStatus`：typed UI result，包含 `STALE_SESSION`。

### Runtime／persistence seam

- `GameSessionRuntime`：generation-bound capture、market/limit command、personal cancel、
  session-scoped callback。
- `StockMarketModel`：`cancelPersonalOrder`，仍由 model/orderbook owning path 執行。
- `GameSessionPersistenceService`：generation-bound save/load overload。

### Swing UI／controller

- `FormalTradingScreenPanel`：正式交易 panel；背景 query/command worker、EDT apply、
  coalesced refresh、binding epoch、rebind/close lifecycle。
- `MainView`：新增正式交易 tab、refresh/rebind/close hook；既有 tabs 未刪除。
- `StockMarketController`：建立 facade/gateway、接 session publish 與 market/account/order/
  transaction callbacks，觸發正式畫面 refresh。

### Tests／documents

- `FormalTradingQueryFacadeTest`
- `FormalTradingCommandGatewayTest`
- `FormalTradingScreenPanelTest`
- `docs/architecture/formal-trading-ui-v1-contract.md`
- `docs/ui/main-trading-screen-v1.md`
- 本 report，以及 `docs/architecture/gaps.md`、readiness update。

## 3. 最終 runtime flow

### Query

```text
model update / session publish
  -> controller coalesced refresh request
  -> FormalTradingQueryFacade.snapshot()
  -> GameSessionRuntime.withCurrentSession(capture)
  -> one StockMarketModel lifecycle boundary
  -> immutable FormalTradingViewSnapshot
  -> EDT apply to Swing-only table/chart models
```

### Command

```text
Swing input + snapshot generation
  -> FormalTradingCommandGateway
  -> stale pre-check
  -> GameSessionRuntime generation-bound route
  -> StockMarketModel existing player command
  -> OrderBook matching / AccountLedger settlement
  -> typed detached result
```

### Persistence

```text
save/load button
  -> gateway
  -> GameSessionPersistenceService generation-bound operation
  -> capture / codec / repository / detached validation / atomic publish
  -> controller session-publish listener
  -> panel rebind + new-generation query
```

## 4. Projection 與資訊邊界

`FormalTradingViewSnapshot` 實際包含：

- session generation/tick/clock/symbol；
- price、change、volume、best bid/ask、SMA、WAP、volatility、RSI、trend；
- player cash/share available/frozen/total、估值與平均成本；
- 五檔 bid/ask 聚合 level；
- 只屬於 player 且 remaining > 0 的 working orders；
- 只屬於 player 的成交紀錄；
- detached candle close projection；
- active/history public events；
- public participant identity/category/description。

沒有把 `StockMarketModel`、`UserAccount`、`Order`、`Trader`、Belief、Goal、Risk 或
其他 NPC private graph 放進正式 projection。UI table model 與 chart series 只是 Swing
渲染暫存，不是第二份 domain truth。

## 5. Command semantics 與 generation guard

| UI action | 結果 |
| --- | --- |
| market buy/sell | 既有 execution result；filled/partial/rejected 由 core 回報 |
| limit buy/sell | 既有 order submission；accepted/rejected 由 core 回報 |
| cancel | 僅玩家本人 order，透過 model -> OrderBook |
| save | `SAVED`，由 persistence service capture |
| load | `LOADED`，publish 新 generation 後 rebind |
| 任一 stale generation | `STALE_SESSION`，不 mutation |

generation check 在 gateway 與 runtime 各做一次；runtime check 在 lifecycle lock 內完成，
避免 load/publish 與舊畫面 command 之間的 check-then-mutate window。

## 6. UI discipline

- worker 是單一 daemon executor，不新增 simulation loop；
- EDT 負責 panel 建構、label/table/chart 更新；
- `AtomicBoolean refreshQueued` 合併高頻 callback；
- `bindingEpoch` 丟棄 publish 前的 query result；
- load／session publish 會清除舊 working/trade rows 後重新 query；
- `close()` shutdown worker。

## 7. Core ownership / invariant evidence

- `OrderBook` 仍是唯一 matching engine；UI 不直接 match 或改 price。
- `UserAccount / AccountLedger` 仍是唯一 writable accounting truth；UI 不直接寫 cash/
  shares。
- price 仍只由 actual committed fill 改變。
- player progress、NPC Goal/Belief/Risk、actor identity 與 persistence ownership 未改寫。
- 其他 actor 的 private state 不被 formal query 讀取；公共市場變化造成的間接影響仍是
  合法既有行為。

## 8. 測試與驗證

Phase 3A targeted tests：

- Query facade：3 tests，0 failures/errors。
- Command gateway：3 tests，0 failures/errors。
- Screen panel：1 headless construction/rebind/close test。
- 最後的 UI 容器整理後，`FormalTradingScreenPanelTest` targeted run：1 test，0 failures，
  0 errors，0 skipped。

完整回歸：

- `mvn -q test`：577 tests，0 failures，0 errors，2 skipped。
- `mvn -q -DskipTests compile`：PASS（exit code 0）。
- `git diff --check`：PASS（exit code 0；僅有既有 CRLF/LF normalization warning，無 whitespace error）。

完整 suite 包含 Phase 2B、2C、2D、2F 長跑、determinism、persistence restore、UI helper、
OrderBook 與 accounting regression；沒有 rewrite golden 或清理既有 dirty worktree。

## 9. Intentional behavior differences

- MainView 啟動後多一個「正式交易」tab；既有 legacy tabs 與 ControlView 保持可用。
- Formal V1 使用 detached candle close line；不是把既有完整 OHLC chart 移植成第二套。
- formal player cancel 是單筆且 generation-bound；不沿用 UI 直接操作的全量取消 shortcut。
- load 後 generation 變更，舊畫面 command 會被拒絕並要求重新 projection；這是刻意的
  stale-session safety behavior。

## 10. P0／P1／P2

- P0：0。
- P1：0。
- P2：
  1. 實際桌面視覺密度、縮放與非 headless Swing 啟動尚未在本次自動化環境人工確認；
  2. legacy MainView/ControlView 與 formal tab 暫時並存，資訊 IA 尚未全面收斂；
  3. chart／Tape／完整 OHLC 仍分布於 legacy tabs；
  4. Persistence V1 的跨程序 lock、directory fsync 與 64 MiB policy 限制沿用；
  5. save slot path 目前由 controller 以 `user.home/.stock-main-action/saves` 提供，
     尚未做 Career profile／slot management UI。

## 11. Foundation freeze、rollback 與後續

Core Foundation V1 與 Persistence V1 維持 frozen，不需 reopen。Formal UI 可藉由移除／停用
正式 tab 或不註冊 facade/gateway 回到既有 MainView/ControlView；runtime core 不需另建
第二套 state。Load 的 session publish 仍沿用已驗證的 atomic publish 與 listener rebind。

Phase 3A 不開始 Phase 3B、Career rollout、Belief/Memory/Relationship/Attention/Career
persistence 或其他 actor migration。下一步若要繼續，應先做一次非 headless desktop visual
acceptance，再由產品決定是否進入正式 Career information architecture；不應把 P2 UI polish
誤當成 core freeze reopen。

## 12. Definition of Done mapping

| Acceptance item | Result |
| --- | --- |
| formal immutable query facade | PASS |
| generation-bound command gateway | PASS |
| market buy/sell + limit buy/sell + cancel | PASS |
| save/load through persistence service | PASS |
| no private cognition in formal projection | PASS |
| no direct OrderBook/Account mutation from UI | PASS |
| EDT/coalesced refresh/rebind | PASS |
| existing core/persistence invariants | PASS by full regression |
| documentation and gap update | PASS |
| compile and diff check | PASS |
