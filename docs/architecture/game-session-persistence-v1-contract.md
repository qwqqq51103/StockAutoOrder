# GameSession Persistence V1 Contract

## 1. 文件定位與狀態

本文件是 Phase 2F.1 的 persistence architecture contract。它定義未來
`GameSession` snapshot、驗證、detached reconstruction 與 atomic restore 的責任邊界，
不代表本 phase 已完成可供玩家使用的 Save/Load 功能。

本 phase 的決定：

- Phase：`2F.1`
- 設計結果：`PASS_DESIGN`
- Persistence contract：`READY_FOR_IMPLEMENTATION`
- `CORE_FOUNDATION_V1`：`FROZEN`
- Production default：`BELIEF_OFF`
- P0：`0`
- P1：`0`
- 完整 JSON codec、repository、save slot、autosave、Career save/load UI：尚未實作。

Phase2F.1 只允許在既有 domain owner 之上建立 snapshot adapter 與 restore contract。
不得透過 persistence 工作重新定義撮合、帳務、Goal、Belief、Risk、RNG 或 tick
ownership。

## 2. 不可變的 foundation boundary

GameSession persistence 是既有 runtime owner 的外部化，不是第二套 runtime：

```text
Existing Domain Owner
        ↓ Snapshot Adapter
Immutable GameSessionSnapshot
        ↓ Codec / Repository（後續 phase）
Persisted bytes / file
```

載入方向為：

```text
Persisted bytes
        ↓ Decode + schema validation
Detached snapshot
        ↓ Cross-domain validation
Detached reconstructed runtime
        ↓ Atomic publish at a tick boundary
Existing Domain Owners
```

下列 ownership 在 snapshot 前後不變：

| 領域 | 唯一正式 owner | Persistence 約束 |
| --- | --- | --- |
| 撮合 | `OrderBook` | snapshot 保存 queue/order 狀態；不得建立第二個 matcher |
| 帳務 | `UserAccount` / `AccountLedger` | 保存 available/frozen 資源與 audit continuity；restore 不走一般交易 gateway |
| 價格 | 實際 fill 後的 `Stock` | 不保存成可任意覆寫的外部結果；restore 必須恢復已驗證的 world state |
| 委託序號 | `OrderSequenceAllocator` | 重用 Phase2F.0.2 two-phase continuation contract |
| gameplay RNG | `DeterministicRandomRegistry` | 重用 Phase2F.0.1 stream state，不以 seed replay 取代 restore |
| Goal | 現有 Goal runtime/coordinator | 保存 lifecycle continuation，不讓 snapshot 直接產生 OrderIntent |
| Belief | 現有 belief runtime | 保存可延續 cognition state，不讓 Belief 越過 Goal 邊界 |
| Risk | 現有 Risk / `RiskRecoveryPolicy` | 恢復 pause/recovery continuity；Risk 仍是 pause/recovery authority |

## 3. Snapshot root（概念模型）

未來的 `GameSessionSnapshot` 是 immutable、detached、schema-versioned 的根物件。以下
是 contract representation，不是本 phase 要新增的 Java record：

```text
GameSessionSnapshot {
  schemaVersion: 1
  session: SessionSnapshot
  world: WorldSnapshot
  market: MarketSnapshot
  orderBook: OrderBookSnapshot
  accounts: List<AccountSnapshot>
  transactionJournal: TransactionJournalSnapshot
  rng: RngRegistrySnapshot
  events: ScenarioEventSnapshot
  identities: IdentityRegistrySnapshot
  actorRuntimes: List<ActorRuntimeSnapshot>
  goalBeliefRisk: GoalBeliefRiskSnapshot
  pendingObservations: PendingObservationSnapshot
  diagnostics: ContinuationDiagnosticsSnapshot?
}
```

`schemaVersion=1` 的語意如下：

1. snapshot 描述單一 simulation session 在明確 tick boundary 的完整 continuation
   state，而不是只有 seed、price 或帳戶餘額。
2. 所有可恢復的集合都有明確 canonical ordering；不可依賴 `HashMap` iteration 順序。
3. DTO 不保留 Java object reference、future、executor、listener、Swing component、
   live lock 或 thread identity。
4. 可選 diagnostics 只能用於驗證或 debug，不得被正常 production decision 讀取。
5. 未來 schema migration 必須由 codec/repository layer 明確處理；runtime owner 不
   直接解析版本化 bytes。

## 4. 欄位分類與 continuation 原則

每個候選欄位先標記下列分類，未標記不得進入正式 snapshot：

- `AUTHORITATIVE_PERSIST`：載入後會改變下一 tick 的正式結果，必須保存。
- `DERIVED_RECOMPUTE`：可由保存的 authoritative state 以無副作用方式重建。
- `EPHEMERAL_RESET`：executor、future、listener、UI callback 等，載入時清空。
- `DEBUG_ONLY_DROP`：只為觀測或診斷服務，不能成為 gameplay truth。
- `CONFIG_REFERENCE`：以版本化設定/definition reference 保存，不複製 runtime config。
- `IDENTITY_REFERENCE`：以穩定 actor/account/order identity 保存，不依賴 object identity。

Phase2F.1 的完整盤點見
`docs/architecture/game-session-snapshot-state-inventory.md`；atomic restore 與
lock、validation 順序見
`docs/architecture/game-session-atomic-restore-contract.md`。

## 5. Capture boundary

唯一建議的 V1 capture boundary 是：

```text
POST_SETTLEMENT / QUIESCENT_TICK_BOUNDARY
```

意義是當前 tick 的：

1. market participant decision 已完成；
2. `OrderBook.processOrders` 已完成；
3. fill、settlement、price mutation 已完成；
4. post-settlement Goal/Belief/Risk、T+1 own-execution queue transition 已完成；
5. journal、market analyzer、candle tracker 與 event state 已完成本 tick 更新；
6. 尚未開始下一 tick 的 observation / decision。

這個 boundary 不包含非同步 Swing EDT callback 的完成時間。UI/logging publication
不是 simulation correctness boundary。

Capture 必須：

- 在 simulation lifecycle lock 保護下完成一致性 quiescence；
- 不 advance tick、不呼叫 settlement、不建立 Goal、不更新 Belief；
- 不抽取任何 RNG、不配置 order sequence；
- 先以 domain owner 的 snapshot API 讀取，再組成 detached root；
- 對所有 mutable collection 做 defensive copy；
- 以 canonical 順序輸出 order、account、actor、journal、event、RNG stream。

不允許在 decision 中途捕捉「半個 tick」的 snapshot，也不允許把 next-tick queue
與 current-tick queue 混成一個未標示的集合。

## 6. Restore contract

Restore 是一次性 transaction-like operation，採以下階段：

```text
decode
  → schema / metadata validation
  → cross-domain validation
  → detached reconstruction
  → detached invariant validation
  → atomic publish
```

規則：

1. 所有 validation 必須在 publish 前完成。
2. 不得先清空 live `OrderBook`、Account 或 actor runtime，再逐一嘗試載入。
3. detached reconstruction 失敗時，live session 保持原狀。
4. publish 只能在 simulation 停止或明確 quiescent tick boundary 進行。
5. publish 必須以既有 owner 的 restore-only API 接回，不得呼叫一般下單、凍結、
   入金、出金或 settlement gateway。
6. restore 後第一個 tick 從 snapshot 的 `timeStep + 1` 開始；不重播 snapshot 之前
   的 seed event 或 order。

## 7. No-double-freeze 與帳務恢復

`AccountLedger` 的 frozen cash/shares 是正式 continuation state。載入時必須同時
驗證：

```text
0 <= frozenCash <= totalCash
0 <= frozenShares <= totalShares
available + frozen = total
```

working order 的 reservation coverage 必須與 account frozen resource 一致。未來
restore-only reconstruction 應以 detached ledger state 直接建立一致狀態，並以
detached order queue 驗證 reservation coverage；不得以：

```text
create order → freezeCash/freezeShares
```

重播既有工作委託，否則會造成 double-freeze。一般交易 API 與 restore API 必須是兩個
清楚不同的責任入口。

## 8. OrderBook 與價格邊界

snapshot 必須保存每個 working order 的：

- stable `orderId`、stable owner/account identity、symbol、side、quantity、remaining；
- limit/market/FOK 等 execution semantics；
- status、creation/placement tick 或等價 logical age；
- allocator sequence；
- queue 所屬 side/price level 與 FIFO 順序；
- reservation coverage reference。

restore 後：

- `OrderBook` 仍是唯一 matching engine；
- active order sequence 必須 positive、unique、且不高於 high-water；
- 同價委託依 ascending sequence 恢復 FIFO；
- terminal order 不得被恢復成 active obstruction；
- 不因 restore 建立 fill、交易紀錄或價格變化；
- `Stock` 的 last trade/price history 必須與 journal、market analyzer、candle state
  通過跨域驗證。

本 phase 不把現有 `OrderBook.snapshot()` 宣稱為完整 persistence DTO；它缺少部分
account/session/restore 語意，未來應由 adapter 組出 versioned detached representation。

## 9. RNG 與 OrderSequence

RNG 直接重用
`docs/architecture/rng-continuation-v1-contract.md`：保存 registry master/stream
state、stream identity 與 draw continuity；restore 不可只保存原始 seed，也不可在
載入時重新註冊造成 stream drift。

Order sequence 直接重用
`docs/architecture/order-sequence-continuation-v1-contract.md`：保存 allocator
high-water 與 active order sequence continuity，先 validate 再 publish。Restore 不得
因 DTO 排序而重新配置 sequence。

這兩項 contract 是 continuation 的必要基礎，但不會為了 persistence 重開
`CORE_FOUNDATION_V1`。

## 10. Goal、Belief、Risk 與 T+1

Goal/Belief/Risk 都屬 private actor continuation state，可保存但不可顯示到正式 UI：

- active/paused/completed/invalidated Goal 與其 lifecycle metadata；
- actor-private `GoalEvidenceState`、belief scores、evidence windows、cooldown、
  stabilization、last decision tick；
- `RiskRecoveryPolicy` 的 tracked goal、stable ticks、max pause 與 recovery state；
- Lao Wang/Black Shark runtime 的 current/next own-execution observation queue；
- `Belief` 的 T+1 queue 在 POST_SETTLEMENT 時必須處於可明確重建的狀態。

restore 後仍必須維持：

```text
Belief → Goal → TacticalAssessment → RiskAssessment → ExecutionProposal → OrderIntent
```

不能把 Goal 或 Belief snapshot 直接轉成 OrderIntent。Risk 的 pause/recovery authority
不變；Goal progress 仍只使用 settled holdings；completion-first、T+1 observation
與 no same-tick cognition loop 不變。

## 11. Event、journal 與 history

`ScenarioEventEngine` 保存 active event、request/cancel state、sequence、last start
tick、automation state 與 event RNG；definition 本身是 versioned configuration
reference。bounded transaction journal 保存下一 tick 會被 actor 讀取的 semantic window，
不是 live `Transaction` object graph。可以由 journal 重建 attribution sidecar；不把
bounded debug trace 偽裝成 authoritative gameplay state。

Price history、`MarketAnalyzer`、`CandlePatternTracker` 的 bounded continuation
state 必須與目前市場價格及 journal 一致。可重建的 technical cache（例如 last MACD/K）
標為 `DERIVED_RECOMPUTE`；不能以重算破壞下一 tick 的窗口語意。

## 12. Codec、repository 與新遊戲/載入

未來責任分離：

- Snapshot adapter：只從 domain owner 取得/重建 detached DTO。
- Codec：只負責 versioned bytes（第一候選為 JSON）與 schema validation。
- Repository：只負責 slot/path、temporary file、atomic rename、checksum/metadata 與
  I/O error；不得持有 domain owner。
- Session facade：負責停止/quiesce、capture、decode、detached restore、atomic publish。

新遊戲與載入不是同一條路：

- New game：依 config/reference 建立初始 owner，初始化新的 deterministic streams。
- Load：只接受完整且通過 validation 的 snapshot，恢復完整 continuation state。
- Seed replay：可作測試工具，但不得當作一般 Load，因為它無法代表已發生的 order、
  partial fill、frozen resource、Goal/Belief queue、event state 與 external mutation。

檔案寫入未來應先寫同目錄 temporary file，完成 flush/close/驗證後再 atomic rename；
不得在 gameplay lock 內進行磁碟 I/O。

## 13. 隱私與未來擴充

可保存的 private NPC truth 不等於可供 Career UI 讀取。Career、Sandbox、Debug 必須
分離 DTO projection 與權限；正式 UI 不得顯示 raw Belief、confidence、GoalThesis、
private GoalDecision、未送出 Order 或完整 NPC Portfolio。

未來 Memory、Relationship、Attention 等系統只能在各自建立 bounded snapshot contract
後加入 extension namespace；不得把未存在的 state 先寫成正式欄位，也不得讓 extension
改變 core matching/accounting owner。

## 14. Out of scope 與 reopen trigger

本 phase 明確不做：

- JSON serializer/codec、Save UI、slot management、autosave、Career load flow；
- database/cloud save、跨版本 migration implementation；
- memory/relationship/attention/career persistence implementation；
- 新 actor 或既有 actor 行為調參；
- frozen foundation 的 production refactor。

只有下列情況才可 reopen `CORE_FOUNDATION_V1`：

- 無法在不改 matching/accounting/price/RNG/sequence invariant 下完成 detached restore；
- 發現 Phase2F.0-R 的 P0/P1 conclusion 有可重現反例；
- 既有 owner 沒有任何可提供原子 restore 的責任入口，且 adapter 無法安全包裝；
- live partial restore 是唯一可行方案，與本 contract 衝突。

## 15. Acceptance criteria

Phase2F.1 只有在以下條件均成立時可標記 `PASS_DESIGN`：

1. 所有 continuation-relevant state 有 owner、分類與保存/重算理由。
2. `POST_SETTLEMENT` boundary、capture purity 與 canonical ordering 已明確。
3. restore 是 validation-before-mutation、detached reconstruction、atomic publish。
4. OrderBook、AccountLedger、RNG、OrderSequence 的 frozen contract 被直接引用。
5. working order、frozen resource、Goal/Belief/Risk、T+1、event、journal 都有恢復語意。
6. new game、load、seed replay 的差異已明確。
7. 未來 codec/repository 不會把 I/O 或序列化責任滲入 domain owner。
8. 沒有新增 production Save/Load 或修改 frozen core。

完整驗證與 Phase2F.1 report 見
`docs/implementation/phase-2f1-persistence-contract-report.md`。
