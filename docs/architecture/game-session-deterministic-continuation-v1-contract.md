# GameSession Deterministic Continuation V1 Contract

狀態：`PHASE_2F.2C_IMPLEMENTED`

本文件定義 Phase 2F.2C 的 gameplay continuation proof。目標不是把 restore 當成
seed replay，而是證明同一個已完成 tick 的 gameplay state，在 detached restore 並
atomic publish 後，直接從 checkpoint 的下一 tick 繼續，與 uninterrupted branch
保持相同的 gameplay 結果。

## 1. Branch 定義

每個 case 建立相同 seed、clock、configuration 的 uninterrupted branch U 與
restore/publish branch R：

```text
U: run prefix to checkpoint → continue checkpoint+1...
R: run prefix to checkpoint → capture → detached restore → publish → continue checkpoint+1...
```

R 不重播 prefix，也不使用 restore 後重新建構 world 再跑 prefix 的方式掩蓋缺失狀態。
publish 前後只比較 continuation state；publish 不應造成 gameplay delta。

clock 使用 fixed `Clock`，不使用 `Thread.sleep` 或 wall-clock duration 作為 gameplay
輸入。capture／restore／publish 的 wall-clock metadata 不屬於 fingerprint。

## 2. Canonical fingerprint

`GameplayContinuationFingerprint` 是 Phase2F.2C 的 gameplay-only projection，
由 `GameSessionSnapshotFingerprint.continuationFingerprint` 產生。它包括：

- logical tick、stock price、last trade volume、market inventory。
- UserAccount / AccountLedger cash、holdings、frozen cash、frozen shares 與 ledger
  continuity。
- OrderBook working orders、side、price、remaining、FIFO sequence/high-water、
  reservation 狀態與 matching mode。
- settled transaction journal 的 gameplay fields、trade price/volume/participants、
  fill attribution 與 analyzer/candle derived state。
- 所有 registered gameplay RNG stream state 與 deterministic order-sequence state。
- market event active frame、remaining ticks、event definitions 的 iteration order、
  title/description、event order-reconciliation cursor。
- actor continuation：stable actor identity、account、last-order／decision state、
  runtime mode、goal/evidence/belief/risk、cooldown、pending T+1 queue 與 relevant
  decision memory。
- Retail `AdaptiveBotStrategy` 的 signal engine history、bandit arm state、previous
  signal fields、cooldown/risk/inventory/reference state。
- `TechnicalIndicatorsCalculator` 的 bounded price/high/low history、EMA/MACD/KDJ/
  Bollinger accumulators、last MACD histogram 與 last K output。

## 3. 明確排除項目

下列欄位不是 gameplay continuation identity：

- snapshot ID、capture/restore wall-clock time、session object identity。
- application `SessionGeneration`。
- UI listener identity、Swing component identity、log timestamps。
- capture-relative order age；continuation 使用 logical age/state，而不是兩個 branch
  不同的 capture wall-clock。
- transaction 的 transient UUID 與 order UUID map key；working order 的 persisted
  sequence、side、price、remaining、owner identity 仍必須保留。sequence 是 FIFO/
  future allocation authority。

若未來證明某個 UUID 參與 gameplay ordering，必須把它移回 fingerprint 並重新開啟
本 contract；不得只為讓測試通過而忽略 gameplay-relevant identity。

## 4. Restore-only continuation seam

Phase2F.2B 的 detached restore 已先 validation-before-mutation，接著 Phase2F.2C
補足以下實際讀取的 continuation state：

1. `BotStrategyContinuationState`：capture/restore `AdaptiveBotStrategy` 與
   `BotSignalEngine` 的 bounded history、bandit 與上一 tick fields。
2. `TechnicalIndicatorsSnapshot`：capture/restore technical calculator 的 internal
   buffers、EMA/MACD/KDJ/Bollinger state 與 last outputs；restore 不消耗一個新 sample。
3. Scenario event definition 的原始 iteration order、title、description；event
   engine 的 weighted selection 依 list order，因此不能在 capture 時排序。
4. `restoreDetachedEventOrderState()`：由已還原的 event frame 重建 derived
   event/order reconciliation cursor；不觸發 event、cancel order 或額外 RNG draw。

這些是 restore-only adapters，不是新的 gameplay owner，也不改變現有演算法、抽樣
機率、OrderBook matching 或 AccountLedger settlement 語意。

## 5. Required equality

對於每一個 checkpoint，要求：

- publish 後 R 的 continuation fingerprint 等於 capture source snapshot 的
  continuation fingerprint。
- 從 checkpoint+1 開始，U 與 R 在每個 short-run tick 相等。
- formal long-run 至少在每 100 tick 與最後 tick 比較；first divergence 必須能被
  定位到 seed、logical tick 與 authority。
- semantic、RNG、sequence/FIFO、accounting、market、event、actor runtime、Goal、
  Belief、Risk、T+1、analyzer/candle continuation 都不得 diverge。

這不是 `GOAL_SHADOW == GOAL_AWARE` 的 market parity gate。GOAL_AWARE 若真的改變
orders/fills，之後的市場與觀察可以自然分叉；本 contract 要求的是同一個 mode、同一個
seed 的 U/R continuation，以及 GOAL_AWARE A/B replay 在相同輸入下可重現。

## 6. Formal matrix

Phase2F.2C 的實際 test fixture：

| Seed | Checkpoint | Continue to | 判定 |
|---:|---:|---:|---|
| 42 | 500 | 1500 | exact |
| 1001 | 500 | 1500 | exact |
| 20260911 | 500 | 1500 | exact |
| 987654 | 500 | 1500 | exact |
| 987654 | 2500 | 5000 | exact |
| 987654 | 5000 | 10000 | exact |

另外保留 short fixture `42@10→60`，逐 tick 比較，並由既有 actor-scoped
GOAL_AWARE activation test 覆蓋 seed 42／same-seed deterministic replay。

## 7. Actor and mode coverage

continuation fingerprint 不繞過 actor domain boundary。它可以觀察已被 Phase2F.2A/B
允許 capture 的 bounded private continuation state，僅供 test/restore proof；不把
private Belief、Goal、Risk 投影到正式 Career UI。

既有 actor families（Retail、Institutional、MainForce、MarketMaker）仍使用其原本
runtime。Lao Wang、Black Shark 的 GOAL_AWARE 是 actor-scoped opt-in；startup/global
default 仍 `BELIEF_OFF`。Yongsheng、Kevin、其他 Retail 與 legacy route 不因本 phase
改變 owner。

## 8. Exactly-once / no replay rules

restore/publish 不得：

- re-run prefix ticks。
- 呼叫 `runSimulationTick`、normal order submit、matching、settlement。
- advance event、evaluate Goal／Belief／Risk、建立新 Goal 或 consume pending T+1。
- draw gameplay RNG 或 allocate Order sequence。

publish 後第一個 normal tick 必須是 checkpoint+1；pending T+1 仍以原本 tick semantics
執行一次。`OrderBook` 仍是唯一 matcher，`AccountLedger` 仍是唯一 writable
accounting truth，price 仍只由 actual fill 改變。

## 9. Market capacity

`marketCapacity` 仍標記為 `DERIVED`，其來源是現有 inventory-derived snapshot
adapter；本 phase 沒有新增第二個 capacity owner，也沒有把它提升成獨立可寫 gameplay
state。

## 10. Determinism and diagnostics

不得新增 `Random`、`ThreadLocalRandom`、`Math.random`、`UUID.randomUUID` 或 publish-
specific sequence allocation。若未來發生 divergence，diagnostics 至少保存：

- seed、checkpoint、logical tick。
- fingerprint section（market/account/order/rng/sequence/event/actor/goal/belief/risk）。
- first authority that differs。
- publish generation 與 application metadata（只供診斷，不納入 gameplay identity）。

## 11. Out of scope

本 contract 不實作 JSON、repository、disk I/O、save/load button、restart recovery、
Career persistence、multi-process/cloud persistence、new actor migration、Memory、
Relationship、Attention 或 Phase2F.2D。Phase2F.2C 只證明 in-memory detached restore
與 atomic publish 後的 deterministic gameplay continuation。
