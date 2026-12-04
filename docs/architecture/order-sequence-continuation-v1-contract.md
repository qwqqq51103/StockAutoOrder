# Order Sequence Continuation V1 Contract

日期：2026-09-15  
Phase：`2F.0.2`  
狀態：`ACCEPT_ORDER_SEQUENCE_CONTINUATION`（以本 phase 驗證結果為準）

## 1. Context

`OrderBook` 以價格優先、同價位時間優先撮合。原本 `Order` 以 process-global
`Order.NEXT_SEQUENCE` 配發時間序號，因此同一 JVM 內不同 live world 會共享高水位，
而跨 process continuation 沒有能保存與還原的 owner。這是 persistence-ready foundation
的 P1 blocker，但不是要求本 phase 實作完整 Save/Load。

本合約只處理 order acceptance/time-priority sequence 的 ownership、capture、restore
validation 與 FIFO continuation seam。它不改變撮合、部分成交、FOK、market sweep、
滑價、取消、結算、價格更新或任何 Goal／Strategy／Tactical／Risk 行為。

## 2. Current-state evidence

- `OrderBook` 是唯一 matching engine，持有價格層與每個價格層的 `Deque<Order>`。
- `OrderBook` 的 buy level 仍依價格降冪、sell level 仍依價格升冪；同價位 queue 仍依
  `Order.sequence` 升冪。
- `UserAccount`／`AccountLedger` 仍是唯一可寫帳務真相；成交後才會改變持股、資金與價格。
- `StockMarketModel.initializeSimulation()` 每個 live world 建立自己的 `OrderBook`。
- 既有 `Order` factories 與 legacy submission API 仍被保留作相容入口。

## 3. Decision

### 3.1 Owner

每個 live `OrderBook` 擁有且只擁有一個 `OrderSequenceAllocator`。因此 allocator
是 world／OrderBook scope，不是 process、class、static、actor、account 或 UI scope。
新的 `OrderBook`（包含 close 後重新建立的世界）從 `0` 開始，第一個有效 sequence 為
`1`。兩個同 JVM world 不共享高水位。

`OrderSequenceAllocator` 只有 plain `long lastAllocatedSequence`，不含 `AtomicLong`、
static counter、lock、UUID 或 wall-clock。`OrderBook` 的既有 engine lock 串行化 allocator
操作；allocator 若被獨立使用，呼叫端必須自行提供同步。

### 3.2 Order binding

`Order` 保存 immutable-after-binding 的 sequence：

- `0` 表示尚未進入 world 的 pending order，只能存在於相容／建立階段。
- 正值表示已綁定該 world 的 acceptance/time-priority sequence。
- `assignSequence` 只能成功一次；不能改寫既有 sequence。

正常 production 限價委託由 `OrderBook.createLimitOrder(...)` 建立並向該 book allocator
取得 sequence，再交回同一個 book submit。既有直接 submit 的 legacy factory 仍產生
pending order；`OrderBook` 在 accepted submission 的 engine lock 內以同一 allocator
綁定它。若委託之後因帳務、價格或其他既有 validation 被拒絕，已消耗序號不回收；不要求
sequence 無 gap。

market／FOK 的 immediate synthetic order 不進工作 queue，因此不需要 queue time-priority
sequence；它們不會被誤當作 active working order。

### 3.3 Allocator state

`OrderSequenceState` 是 immutable pure data，只保存 `lastAllocatedSequence`：

```text
fresh state = 0
next after state N = N + 1
```

`captureState()` 不建立 Order、不呼叫 allocator、不推進序號。`restoreState()` 的 persisted
state 是 authoritative，不由 live order 最大值推導或覆蓋。restore 會拒絕：

- null、負值或不合法的 state；
- state 小於任何 restored working order sequence；
- active working orders 的 duplicate sequence 或 duplicate id；
- 對已使用中的 allocator 進行 rewind；
- `Long.MAX_VALUE` 後的 wrap-around。

`Long.MAX_VALUE` 是 fail-closed terminal high-water mark；下一次 allocation 直接失敗。

### 3.4 Restore boundary

本 phase 提供 sequence-only restore validation API。它能驗證現有或待重建 working orders
的 positive sequence、state coverage、duplicate sequence/id 與 persisted high-water mark，
並在通過後還原 allocator。它不插入 supplied orders，也不宣稱完成完整 `OrderBook` queue
restore。

未來 full restore 應依以下順序實作：

```text
validate persisted allocator state
→ validate every working order and owner/account binding
→ validate unique active sequence/id and queue ordering
→ reconstruct price levels / queues
→ restore allocator
→ allow new submission
```

saved queue order 與 sequence order 衝突時必須拒絕；取消只移除 active order，不回收
allocator high-water mark。

## 4. Alternatives considered

1. **保留 static `AtomicLong`**：拒絕。它跨 world、跨 reinitialization 且無法安全表示
   persistence continuation。
2. **以 timestamp、UUID 或 hash 取代 sequence**：拒絕。這會改變既有 domain meaning，
   且不能提供 deterministic acceptance order。
3. **每個 Order 自己維護 fallback counter**：拒絕。這會重新引入隱藏的 process/global
   ownership，並使 restore 的 owner 不可驗證。
4. **立即重寫完整 OrderBook persistence**：延期。超出 Phase 2F.0.2，且會同時擴大
   account、working-order、queue 與 transaction restore 風險。

## 5. Compatibility and migration

- `OrderBook` matching path、price priority、time priority、partial fill、market sweep、
  FOK、slippage、settlement 與 listener contract 保持不變。
- `Order` public factories 與 `submitBuyOrder`／`submitSellOrder` 保留；它們不再自行
  配發 process-global sequence。
- `IntentExecutor` 與 `MarketInterventionService` 已改用 current `OrderBook` 的
  `createLimitOrder`，避免 production gateway 在 book 外建立已綁定序號的限價單。
- `MarketBehavior` 與 `NoiseTraderAI` 不再先建立未送出的暫存 limit `Order`。
- `Order` UUID identity 沿用既有語意，未用作排序或 continuation state。
- fresh run 的每個 world 由 sequence 1 開始；既有單一 world 的撮合語意只保留所需的
  sequence order，不依賴先前 JVM 其他世界的 global counter。

## 6. Rollback

若後續 integration 發現 restore boundary 尚不足，仍可停用 sequence restore API，維持
fresh world／既有 legacy submit compatibility；不可恢復 static `NEXT_SEQUENCE`，也不可
以另一個 hidden counter 取代。完整 Save/Load 必須在本合約之上新增 versioned world
snapshot 與 validator，不得把本 phase 的 sequence-only API 誤標成 `SAVE_LOAD_READY`。

## 7. Invariants and information boundary

- `OrderBook` 仍是唯一 matcher。
- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- Price 只能由實際 fill 改變。
- active working order sequence 必須為正且在同一 book 內唯一。
- sequence capture／restore 不改帳務、持股、價格、成交、Goal 或 RNG。
- sequence state 是 runtime／restore／test boundary，不進正式 Career UI。
- 不新增第二個 Trader、Account、Portfolio、OrderBook 或 Random source。

## 8. Reopen triggers

以下任一事項應重新開 architecture／persistence decision，而不是在本 seam 內默默擴大：

- full `GameSession`／`GameStateSnapshot`／SaveGame load；
- working orders、account reservations 或 queue 的實際跨 process reconstruction；
- sequence 需要和 transaction、Goal、event 或其他 domain sequence 共用；
- 需要改變 price-time priority、UUID identity 或 tick ordering。
