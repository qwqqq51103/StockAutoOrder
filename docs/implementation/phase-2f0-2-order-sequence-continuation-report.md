# Phase 2F.0.2 — Order Sequence Ownership / FIFO Continuation 實作報告

## 1. Executive Result

本 phase 已完成 `P1-ORDER-SEQUENCE-CONTINUATION` 的最小垂直切片，結果為：

```text
ACCEPT_ORDER_SEQUENCE_CONTINUATION
ORDER_SEQUENCE_CONTINUATION_READY
```

目前只代表訂單 acceptance/time-priority sequence 已具備 world-owned continuation seam，
不代表完整 Save/Load，也不代表 `SAVE_LOAD_READY`。正式全域預設與既有交易流程沒有因本
phase 改變。

## 2. Baseline

修改前先執行既有完整 Maven 測試：

```text
Tests run: 513, Failures: 0, Errors: 0, Skipped: 2
```

Baseline 之後保留前面 Phase 2F.0／2F.0.1 及更早 phase 的 dirty worktree 變更，沒有使用
`git reset`、`git clean`、`git checkout` 或 `git restore` 清理工作樹。

## 3. Activation Scope

本次只處理：

- 移除 `Order.NEXT_SEQUENCE` 的 process-global allocation。
- 讓每個 live `OrderBook` 擁有自己的 `OrderSequenceAllocator`。
- 讓 production limit-order gateway 透過目前 world 的 `OrderBook` 取得序號。
- 讓 sequence-only reconstruction seam 能驗證 high-water mark、working orders 與 active
  duplicate。
- 確認現有 price priority、same-price FIFO、partial fill 與 matching/settlement 邊界未變。

本次明確沒有處理：

- `GameSession`、`GameStateSnapshot`、`SaveGameRepository` 或完整 Save/Load。
- 完整 `OrderBook` queue reconstruction / persistence。
- Account、Portfolio、Goal、Event、Transaction 或 UI sequence。
- 任何 Phase 2F.1、UI、Career 或玩法 migration。

## 4. 實際新增／修改 classes

### 新增

- `StockMainAction.model.core.OrderSequenceState`
  - immutable `record`，保存單一 world 的 `lastAllocatedSequence`。
- `StockMainAction.model.core.OrderSequenceAllocator`
  - plain `long` high-water mark；沒有 static counter、`AtomicLong`、UUID 或 wall-clock
    ordering。
- `StockMainAction.model.OrderSequenceFormalRunTest`
  - 固定 seed sequence continuity formal harness。
- `StockMainAction.model.core.OrderSequenceContinuationTest`
  - allocator、restore、FIFO、partial fill、world isolation 與 boundary fixtures。

### 修改

- `StockMainAction.model.core.Order`
  - 移除 static `NEXT_SEQUENCE`。
  - 新建 order 時 sequence 為 `0`（pending）；進入 working order 前由 `OrderBook` 一次綁定
    正整數，綁定後不可改寫。
  - 保留既有 factory API；增加 package-private reconstruction seam，供 sequence-only
    restore fixture 使用。
- `StockMainAction.model.core.OrderBook`
  - 持有單一 `OrderSequenceAllocator`。
  - 新增 `createLimitOrder`、sequence capture/current/restore API。
  - working order 登錄時檢查正序號、active order id 與 active sequence uniqueness。
  - 既有 matching、price level、queue、settlement code path 未重寫。
- `StockMainAction.model.strategy.IntentExecutor`
  - LIMIT intent 改由 `OrderBook.createLimitOrder` 建立，再交回同一個 `OrderBook` submit。
- `StockMainAction.service.MarketInterventionService`
  - 分層限價單改由 current `OrderBook` allocator 建立。
- `StockMainAction.model.MarketBehavior`、`StockMainAction.model.NoiseTraderAI`
  - 移除只建立但沒有送出的暫存限價 `Order`，避免繞過 current world gateway 的隱性
    process-global allocation。
- `docs/architecture/gaps.md`
  - 登錄 P1 sequence continuation 已解決，以及 full restore 仍是後續 boundary。

前述 `MarketBehavior`、`NoiseTraderAI` 另含前階段 RNG continuation 的既有 dirty 變更；本
phase 只保留並在相同檔案移除未送出的暫存 order 建立，不重新整理或回復前階段內容。

## 5. Owner 與 allocator contract

```text
one live world
    -> one OrderBook
        -> one OrderSequenceAllocator
            -> one monotonically increasing acceptance sequence
```

規則如下：

- fresh world 的 `lastAllocatedSequence = 0`，第一個有效 sequence 為 `1`。
- sequence 的語意只有 order acceptance/time priority，不取代 transaction、Goal、event、
  UUID 或 timestamp。
- `nextSequence()` 只遞增；`Long.MAX_VALUE` 時 fail closed，不 wrap。
- `captureState()` 回傳 immutable `OrderSequenceState`。
- `restoreState()` 不以 live order 最大值取代 persisted state；persisted high-water mark 是
  authoritative。
- restore 不得 rewind 已使用中的 allocator。
- restore 後每個 working order 必須有正 sequence，且 sequence 不得高於 persisted state。
- 同一 active `OrderBook` 不允許重複 active sequence 或 active order id。
- cancellation、fill、rejection 不回收已使用 sequence；必要時允許因先 allocation 後 rejection
  而出現 gap。

`OrderSequenceAllocator` 本身沒有 lock；`OrderBook.engineLock` 是目前 world 對 allocation、
working-order mutation 與 matching 的 serialization owner。直接持有 allocator 的 caller 必須
自行提供 synchronization，這是刻意保留的 domain ownership 邊界。

## 6. Final runtime flow

一般限價單的實際路徑為：

```text
OrderIntent
  -> IntentExecutor
  -> current OrderBook.createLimitOrder
  -> OrderSequenceAllocator.nextSequence (under engine lock)
  -> OrderBook.submitBuy/SellOrderResult
  -> existing account reservation
  -> active-order validation / price level insertion
  -> existing price-time-priority matching and settlement
```

`createLimitOrder` 會在 submit 前取得序號；若後續資金／持股或其他 submission validation
拒絕，序號不回收，符合 acceptance sequence 可有 gap 的 contract。保留相容的直接 factory
submit 路徑時，pending order 仍以 sequence `0` 建立，`OrderBook` 在成功 reservation 後才綁定
序號；已綁定且已進入 terminal state 的 order 不可重新 submit 以重用舊序號。

FOK／market immediate synthetic orders 仍由既有 immediate execution path 建立，因為不進入
working queue，所以不取得 working-order acceptance sequence；這沒有改變其撮合與 settlement
語意。

## 7. FIFO / matching audit

本 phase 確認：

- buy price levels 仍以 descending price priority 排序。
- sell price levels 仍以 ascending price priority 排序。
- 同價 queue 仍依 sequence ascending 排列。
- `firstOrder`／既有 market sweep 仍先選 price level，再選 queue head。
- partial fill 只減少 remaining volume，保留同一 order id、sequence 與 queue priority。
- 較優價格仍勝過較早／較小的 sequence。
- FOK、market sweep、slippage、reservation、settlement 與成交後 price update 沒有被
  sequence seam 取代。

因此 sequence 只是既有 time-priority key 的 world-owned 來源，不是第二個 matcher。

## 8. Restore seam 與 validation

目前提供兩個 `OrderBook.restoreOrderSequenceState` 入口：

1. 對目前已登錄的 working orders 做 high-water coverage validation。
2. 對 future queue reconstruction 提供的 `Iterable<Order>` 做 sequence-only validation；
   orders 會被檢查但不會自動插入 queue。

檢查包括：

- state 不得為負數。
- working order 必須有 remaining volume，且 status 只能是 `NEW`、`OPEN` 或
  `PARTIALLY_FILLED`。
- sequence 必須大於等於 `1`，且不得高於 persisted `lastAllocatedSequence`。
- active sequence 與 active order id 不得重複。
- persisted state 落後 working order 或造成 allocator rewind 時拒絕。
- 驗證失敗時不應以 live maximum 偷改 persisted high-water mark。

未來完整 restore 的預定協議是：先驗證 allocator state，再驗證所有 order，確認每個 order
sequence 都受 persisted state 覆蓋，按 canonical price/sequence 順序重建 queues，最後在同一
world lock 下 restore allocator 並開放新 submit。本 phase 刻意只提供該協議所需的 sequence
boundary，沒有宣稱 queue 或整個 world 已可存檔還原。

## 9. Production creation audit

靜態搜尋結果：

- `NEXT_SEQUENCE`：`0` hits。
- production 中的 limit-order gateway 不再直接呼叫 `Order.createLimitBuyOrder`／
  `createLimitSellOrder` 後繞過 current `OrderBook` allocator。
- production `new Order` 只剩 `Order` 自身 factory/reconstruction/copy、
  `OrderBook.createLimitOrder`，以及不進 working queue 的 FOK／market immediate orders。
- `AtomicLong` 剩餘用途只包括 `AccountLedger.LEDGER_SEQUENCE` 與 logging dropped-count，
  沒有任何 order allocation 用途。
- 沒有新增 `Random`、`ThreadLocalRandom`、`Math.random` 或 `UUID.randomUUID` 作為 order
  ordering source；既有 UUID identity semantics 保持不變。

snapshot、read projection、`toString`、validation read 與 sequence capture 不會配置新
sequence。

## 10. Formal fixtures A–L

| Fixture | 驗證內容 | 結果 |
| --- | --- | --- |
| A | fresh allocator 取得 `1, 2, 3` | PASS |
| B | 配置至 `137`、capture/restore 後 next=`138` | PASS |
| C | persisted=`137`、live=`12,44,100`，新 order=`138` | PASS |
| D | persisted=`90` 覆蓋不了 live=`100` | PASS（拒絕） |
| E | active `50,50` duplicate sequence | PASS（拒絕） |
| F | restored A/B=`100/101`、新 C=`138`，equal-price fill 順序 A→B→C | PASS |
| G | partial fill 保留原 sequence、remaining 與 priority | PASS |
| H | retained order 後加入同價新 order，new sequence 在後 | PASS |
| I | price priority 勝過 sequence priority | PASS |
| J | 同 JVM 兩個 world 各自從 `1` 開始 | PASS |
| K | close 後 new world 不繼承舊 high-water mark | PASS |
| L | capture、snapshot、read projection、`toString` 不配置新 sequence | PASS |

另補充 active sequence map、terminal order sequence reuse、負 state、terminal restored order
與 Long.MAX overflow boundary tests，全部通過。

## 11. Formal run evidence

`OrderSequenceFormalRunTest` 以固定 seed 執行指定 horizon；每 tick 檢查 allocator
high-water monotonic、active order sequence 為正、sequence 不超過 allocator state、active
sequence 不重複：

```text
ORDER_SEQUENCE_FORMAL seed=42       horizon=1500 last=6900  active=45
ORDER_SEQUENCE_FORMAL seed=1001     horizon=1500 last=5688  active=23
ORDER_SEQUENCE_FORMAL seed=20260911 horizon=1500 last=5989  active=46
ORDER_SEQUENCE_FORMAL seed=987654   horizon=1500 last=6592  active=37
ORDER_SEQUENCE_FORMAL seed=987654   horizon=5000 last=14345 active=34
```

五個 run 均無 sequence violation、duplicate active sequence、負 sequence 或越界 sequence。
本 phase 沒有將 10000 tick sequence harness 偽裝成已完成；後續 foundation re-audit 可再決定
是否把 sequence-specific 10000 tick stability 納入共同長跑矩陣。

## 12. Invariants

### OrderBook / matching

- `OrderBook` 仍是唯一 matching engine。
- 沒有新增第二個 queue、matcher 或 price priority source。
- 同價 FIFO 仍由 queue + sequence 維持。

### Account / settlement

- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- 未修改 reservation、freeze/unfreeze、settlement 或交易紀錄流程。
- 不會由 sequence allocator 產生 cash、shares、capacity 或 short position。

### Price / tick / RNG

- Price 仍只能由實際成交更新。
- tick ordering、partial fill、FOK 與 market sweep unchanged。
- Phase 2F.0.1 RNG continuation seam 未由本 phase 重寫；沒有新增 RNG draw。

### Identity / isolation

- UUID 仍只作 identity，不作 ordering。
- 沒有新增第二個 Trader、Account 或 Portfolio。
- `actor.kevin` stable identity 與各 actor 私有狀態未受 sequence owner 影響。
- 每個 `OrderBook` 的 allocator isolate world；close/new world 回到 fresh state。

## 13. Compatibility、rollback 與 intentional behavior differences

相容性策略是保留既有 `Order` factory 與 public submit API，由 `OrderBook` 在 acceptance boundary
替 pending order 綁定序號；新 production gateways 則明確使用 world-owned factory。既有
matching、account 與 UI projection 不需要知道 allocator 內部狀態。

可回滾點：

- 新 world 使用兩參數 `OrderBook` constructor 時自動取得 fresh allocator。
- direct legacy factory submit 仍可被 `OrderBook` 接受並在 acceptance 時綁定序號。
- sequence-only restore validation 失敗會拒絕，不會部分寫入 queue 或偷改 high-water mark。
- close/new world 不共享 allocator，因此可以在 world boundary 放棄未完成的 continuation。

刻意差異：

- 不再有 process-global sequence；同 JVM 兩個 world 都可從 `1` 開始。
- 沒有 persisted state 時，重建 world 不會假裝延續舊 world 的 sequence。
- cancellation/fill 不回收 sequence；先 allocation 後 rejection 可留下 gap。
- immediate synthetic order 不進 working queue，故不參與 working-order sequence。

上述差異是本 phase 的目的，不是撮合或帳務行為回歸。

## 14. Test / build / static evidence

新增 sequence targeted tests：

```text
OrderSequenceContinuationTest + OrderSequenceFormalRunTest
Tests run: 14, Failures: 0, Errors: 0, Skipped: 0
```

修改後完整回歸：

```text
mvn -q test
Tests run: 527, Failures: 0, Errors: 0, Skipped: 2
```

其他 required checks：

```text
mvn -q -DskipTests compile   PASS
git diff --check              PASS
```

`git diff --check` 額外列出既有修改檔案的 LF→CRLF warning，但沒有 whitespace error，exit
code 為 `0`。

## 15. Git diff summary

本次 phase 的變更集中在：

- core order model：`Order`、`OrderBook`、`OrderSequenceState`、`OrderSequenceAllocator`。
- order creation gateways：`IntentExecutor`、`MarketInterventionService`。
- 未送出暫存 order 清理：`MarketBehavior`、`NoiseTraderAI`。
- sequence unit/formal tests。
- `docs/architecture/order-sequence-continuation-v1-contract.md` 與本報告，以及
  `docs/architecture/gaps.md` 的 status entry。

工作樹仍包含前面 Phase 2B、2C、2D、2F.0、2F.0.1 的已存在修改與新增檔案；本 phase 沒有
回復、移動或清理那些檔案，也不把它們誤列為本次 sequence-only diff。`git diff --check` 已
對整個 tracked diff 完成檢查。

截至本報告完成時，tracked worktree 的 `git diff --stat` 顯示 `18 files changed, 1058
insertions(+), 73 deletions(-)`；此數字包含前階段既有 dirty 變更，且 Git 的 `diff --stat`
不會列出尚未追蹤的新檔案，因此不能當作本 phase-only 的統計。上面的檔案分組才是本 phase
實際觸及範圍。

## 16. Remaining risks / out of scope

- 完整 Save/Load 尚未存在：目前沒有 world snapshot、account snapshot、order identity/queue
  persistence 或 repository transaction。
- `restoreOrderSequenceState(state, restoredWorkingOrders)` 只做 sequence validation，不會
  自動重建 OrderBook queues；full restore 必須在後續 phase 按架構文件完成。
- persisted state、working orders、account freeze 與 queue 的跨物件 atomic restore 尚未實作。
- public injected allocator constructor 主要供 reconstruction/test；未來 full persistence 應由
  明確的 session/world restore boundary 管理，而非讓一般 UI 任意注入。
- `git diff --check` 的 LF/CRLF warning 仍存在於既有 dirty Java/docs 檔案；沒有 functional
  whitespace error，但若日後要整理 line ending，需另立受控 cleanup scope。

## 17. Foundation gate decision

```text
P1-ORDER-SEQUENCE-CONTINUATION = RESOLVED
Acceptance = ACCEPT_ORDER_SEQUENCE_CONTINUATION
Readiness = ORDER_SEQUENCE_CONTINUATION_READY
Full Save/Load = NOT READY / NOT CLAIMED
Phase 2F.1 = NOT STARTED
```

下一步不是自動進入 implementation，而是等待 Core Foundation Re-audit。Memory、UI、Career、
其他 actor migration 與完整 Save/Load 均維持 STOP。
