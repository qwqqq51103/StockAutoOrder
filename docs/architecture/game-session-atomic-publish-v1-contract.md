# GameSession Atomic Publish V1 Contract

狀態：`PHASE_2F.2C_IMPLEMENTED`

本文件定義 Phase 2F.2C 的 in-memory GameSession publish 邊界。它只處理
`GameSessionSnapshot → DetachedRestoredGameSession → Atomic Publish → Continue`，
不代表 JSON、repository、磁碟 save/load 或 UI persistence 已完成。

## 1. 目的與不變量

Phase 2F.2C 必須讓一個已通過 Phase 2F.2B restore validation 的 detached world，
在 POST_SETTLEMENT、quiescent tick boundary 取代目前 live world，且不能出現：

- 同時有兩個 production-live simulation session。
- A 已部分切換、B 尚未完整接管的 hybrid state。
- 舊 A 在 publish 後仍透過 scheduler、command 或 late callback 修改 production。
- publish 自己推進 tick、撮合、結算、RNG、sequence、event、Goal、Belief 或 Risk。
- publish 失敗造成 A/B 都不可用，或把錯誤回滾成另一個 gameplay 結果。

既有核心 ownership 保持不變：

- `OrderBook` 是唯一 matching engine。
- `UserAccount / AccountLedger` 是唯一 writable accounting truth。
- 價格只能由實際成交改變。
- Goal progress 只使用 settled holdings。
- Belief 不得直接產生 OrderIntent；Risk 仍是唯一 risk pause/recovery authority。
- `BELIEF_OFF` 仍是 production default；GOAL_AWARE 仍只能 actor-scoped、explicit opt-in。

## 2. Session ownership root

`StockMainAction.persistence.session.GameSessionRuntime` 是應用層唯一的
authoritative session root。它擁有：

- `AtomicReference<SessionSlot>`：目前唯一可被 production route 使用的 model。
- `SessionGeneration`：每次成功 publish 遞增的 application lifecycle generation。
- root lifecycle lock、scheduler、running state 與 session listener handoff。
- publish、tick、capture、player command、cancel、matching-mode command 的 routing。

`StockMarketModel` 仍擁有市場、OrderBook、帳戶、actor、event、analyzer、candle、
Goal／Belief／Risk 與所有 gameplay state。`GameSessionRuntime` 不複製或重新定義這些
domain owner，只負責 current-session ownership 與生命周期。

禁止新增 static global current model。每個 `GameSessionRuntime` 都是可實例化的 root，
但一個 production application root 只能 expose 一個 active current session。

## 3. 生命周期

Root lifecycle：

```text
ACTIVE → QUIESCING → PUBLISHING → ACTIVE
   └────────────────────────────→ RETIRED → CLOSED
```

Detached model lifecycle：

```text
DETACHED → PUBLISHED
       └→ DISPOSED
```

`DetachedRestoredGameSession` 是一次性 publish token。`markPublished()` 以 atomic
compare-and-set 消費 token；同一 token 不得第二次 publish。失敗的 detached graph 由
`disposeDetached()` 關閉，不能成為 current session。

## 4. Quiescent boundary

可 publish 的 boundary 是：

- logical tick 已完整結束。
- POST_SETTLEMENT 已完成。
- `StockMarketModel.isSnapshotCaptureBoundary()` 為 true。
- 沒有正在持有 model lifecycle lock 的 tick、capture 或 command。
- current model 不是 retired、closed 或 detached。

mid-tick publish 不會做 incremental swap；root 會先取得 lifecycle lock，讓正在進行的
route 完成，再於 boundary 驗證。若 current session 不是 quiescent，publish 以 typed
`NOT_QUIESCENT` 失敗。

## 5. Lock ordering

所有 production route 使用同一順序：

```text
GameSessionRuntime.lifecycleLock
    → StockMarketModel.simulationLifecycleLock
        → StockMarketModel.orderBookLock
            → OrderBook domain lock（由既有 OrderBook API 管理）
```

capture 與 tick 仍沿用 model 既有 lifecycle → orderBook 順序。publish 不直接取得
OrderBook lock 來做 gameplay 操作；它只在 model lifecycle boundary 驗證並切換 owner。
OrderBook 的成交 publication callback 不反向取得 model lifecycle lock，僅使用
retired flag 作為 non-blocking stale-callback gate，避免 tick 持鎖等待 callback 而形成
lock inversion。

Listener/UI handoff 在 reference commit 之後執行，listener 例外不能回滾 B。不得在
listener 中把 A 重新設回 current。

## 6. Atomic publish flow

`GameSessionRuntime.publish(detached, expectedGeneration)` 的 canonical flow：

1. 在 root lock 下確認 runtime 未 closed。
2. 比對 `expectedGeneration` 與 current generation；不相等回報
   `STALE_SESSION_GENERATION`。
3. 確認 detached token 仍為 `DETACHED`，且 B 不 alias current A。
4. 將 root 設為 `QUIESCING`。
5. 在 A 的 model lifecycle boundary 驗證 A 仍為 post-settlement quiescent。
6. 在 B 的 model lifecycle boundary 驗證 B 是 detached、quiescent、未 retired。
7. 執行 B activation preparation；不得 tick、撮合、結算、抽 RNG 或分配 sequence。
8. `markPublished()` 消費 detached token。
9. 計算下一個 generation，將 current reference 一次性改為 B，並標記 commit 已發生。
10. 將 root 設為 `PUBLISHING`，retire A，停止 A 的 legacy scheduler 與 stale routes。
11. 清理 A；完成後 root 回到 `ACTIVE`。
12. 通知 session listeners 做 UI／觀察者 rebind；通知失敗只記錄 post-commit error，
    不會把 B 改回 A。

commit point 是第 9 步的 `current.set(new SessionSlot(B, nextGeneration))` 與同批
generation update；在此之前沒有 production reference swap，在此之後不可 rollback
到 A。

## 7. Failure contract

Typed code 由 `SessionPublishException` 提供：

| 時點 | 結果 |
|---|---|
| boundary / generation / token validation | A 保持 current；不執行 swap |
| pre-commit activation / test failure | A 保持可用；B 被拒絕並 dispose；generation 不變 |
| commit 前 unexpected failure | 視為 `PRE_COMMIT_FAILED`；A 仍是唯一 current |
| reference swap 後 cleanup failure | B 保持 authoritative；A 已 retired；回報 `POST_COMMIT_CLEANUP_FAILED` |
| listener/UI handoff failure | B 保持 authoritative；不回滾；記錄 post-commit diagnostic |
| stale expected generation | publish request rejected；candidate 不因他人的成功 publish 被誤用 |
| same detached token twice | 第二次 rejected；不重複 mutation |
| runtime closed | rejected；不重新啟動 session |

測試 failure point 僅存在於 package-private test seam：
`BEFORE_COMMIT` 與 `AFTER_REFERENCE_SWAP_BEFORE_OLD_CLEANUP`。production 沒有 random
failure source，也不把 failure injection 寫入 gameplay state。

## 8. Production route handoff

目前 app entry 由 `StockMarketSimulation` 建立 `GameSessionRuntime`，再交給
`StockMarketController`。以下 route 必須經 root：

- root scheduler tick、start、stop、period change。
- `captureSnapshot()`。
- personal market/limit orders、cancel all orders、matching mode command。
- `MarketInterventionService` 的 seed liquidity / wall / market order sequence。
- controller 的主力設定、AI 設定、event parameter 與 retail strategy config mutation。

controller 在 publish listener 中解除 A 的 model、transaction、trade listeners，並把
相同 listener 綁到 B；`model` field 與 MainView model 一併更新。舊 A 的 late callback
不再觸發 production mutation；若只剩 UI callback，該 callback 也只能做 bounded UI
更新，不能取得 A 重新執行 gameplay。

既有直接建立 `StockMarketModel` 的測試與相容 API 保留；它們不是 application
current-session owner。production root 才是 publish authority。

## 9. Publish purity audit

publish 本身不得：

- increment logical tick 或 advance event。
- 呼叫 `OrderBook.processOrders`、submit、cancel、match 或 settlement。
- 改變 price、cash、shares、frozen resource、journal 或 market inventory。
- 讀取 future data 或 other actor private truth 來作決策。
- draw RNG、allocate order sequence、建立 gameplay UUID。
- evaluate Goal、Belief、Tactical、Risk 或建立 OrderIntent。

publish 可以做 application metadata 的 generation 遞增、session lifecycle transition、
detached token consumption 與 old listener/scheduler retirement。

## 10. Rollback boundary

Phase2F.2C 的 rollback 是 publish failure/ownership rollback，不是 gameplay undo：

- pre-commit：A remains live，B disposed。
- post-commit：B remains live，A 不可復活。

因此沒有「A/B 同時 live」或「post-commit 把 B 回換 A」的中間狀態。

## 11. Out of scope

本 contract 不包含：JSON codec、repository、save/load file、disk I/O、restart、UI
save/load、Career persistence、cloud/database、new actors、Memory、Relationship、
Attention、Phase2F.2D。這些工作必須另立 phase，不得由 publish seam 默默延伸。
