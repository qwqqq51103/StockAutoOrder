# GameSession Atomic Restore Contract

## 1. 狀態與適用範圍

本文件定義 Phase 2F.1 的 capture/restore transaction boundary。狀態為：

- `RESTORE_DESIGN = READY_FOR_IMPLEMENTATION`
- `LIVE_PARTIAL_RESTORE = FORBIDDEN`
- `CORE_FOUNDATION_V1 = FROZEN`
- 本 phase 不新增 production restore implementation、JSON codec、repository 或 UI。

核心要求是：任何 corrupted/unsupported snapshot 都不能讓 live session 進入半載入
狀態；restore 失敗時，既有市場、帳務、委託、actor runtime 與 RNG 必須維持原狀。

## 2. State machine

未來 session facade 應以明確狀態機工作：

```text
RUNNING
  → QUIESCING
  → CAPTURING
  → RUNNING

RUNNING
  → LOAD_REQUESTED
  → STOPPED / QUIESCENT
  → DECODED
  → VALIDATED
  → DETACHED_RECONSTRUCTED
  → CROSS_DOMAIN_VALIDATED
  → ATOMIC_PUBLISH
  → RUNNING
```

任何 decode、schema validation、domain validation、detached reconstruction 或
cross-domain validation 失敗都只能走：

```text
LOAD_REQUESTED → RESTORE_REJECTED → original live state unchanged
```

不允許：

- 一邊清除 live order，一邊讀取下一個 order；
- 先 restore Account 再發現 RNG 不合法；
- 先 publish actor Goal 再發現 frozen cash 不匹配；
- 在 simulation tick 中途替換部分 owner；
- 把 repository I/O failure 轉成空白新遊戲。

## 3. Capture atomicity

### 3.1 Boundary

capture 只能在 `POST_SETTLEMENT / QUIESCENT_TICK_BOUNDARY` 發生。此時本 tick 的
participant decisions、matching、settlement、price mutation、event、journal、
Goal/Belief/Risk post-settlement transition 與 T+1 queue transition 已完成，下一個
tick 尚未開始。

### 3.2 Lock matrix

下表是 future implementation 的 lock/ownership order。實際 implementation 若需要
更細 lock，必須保持同一個 global order，避免 lock inversion：

| 順序 | 保護範圍 | Capture/restore 意義 |
| --- | --- | --- |
| 1 | `simulationLifecycleLock` | 阻止 tick advance、start/stop 與 publish 競爭 |
| 2 | `orderBookLock` | 阻止 model 對 OrderBook 的 process/restore 競爭 |
| 3 | `OrderBook.engineLock` | 固定 queues、ordersById、active sequence snapshot |
| 4 | account locks（deterministic order） | 固定 available/frozen 與 settlement audit state |
| 5 | analyzer/candle locks | 固定 market window 與 candle boundary |
| 6 | actor/runtime locks 或 quiescent state | 固定 cadence、Goal/Belief/Risk、T+1 queue |
| 7 | event/journal/RNG snapshot gates | 固定 event sequence、journal window、stream state |

說明：

- 不應在同一個 call stack 內反向取得上述 lock。
- account locks 必須以 stable account ID 的 deterministic order 取得，不依賴 Java
  object identity；目前 `ledgerSequence` 是 runtime lock-order 輔助，不是 persisted ID。
- 若 actor runtime 使用 actor-local lock，必須先進入 model quiescent protocol，不能
  讓一個 actor 在 capture 中途被另一個 tick callback 修改。
- `OrderBook` lock 不得被拿去包住 disk I/O。

### 3.3 Capture protocol

未來 capture 的概念步驟：

1. 取得 `simulationLifecycleLock`，確認沒有正在執行的 tick transition。
2. 進入 quiescent state，禁止新的 order submission 與 event mutation。
3. 依 lock matrix 讀取 world、market、OrderBook、accounts、journal、event、RNG、
   actor runtime。
4. 每個 owner 產生 detached immutable snapshot；不得把 live collection reference
   放進 root。
5. 以 canonical ordering 組裝 root，做一次 cross-domain validation。
6. 釋放 gameplay locks。
7. 若要落盤，由 repository 在 locks 外做 codec/I/O。

capture 本身不得：

- draw RNG；
- allocate order sequence；
- advance `timeStep`；
- call `settleTrade`、freeze/unfreeze、create Goal、update Belief；
- emit event、transaction、UI callback；
- 讀取 future event 或下一 tick 的 market truth。

## 4. Restore validation layers

validation 必須由便宜且不觸碰 live owner 的檢查開始，最後才做 cross-domain。

### 4.1 Format and metadata

- bytes 可完整 decode；
- `schemaVersion` 是支援版本（V1）；
- required root section 存在且未重複；
- session ID、symbol、tick、config reference 格式合法；
- 不接受未知 required field 造成 silent data loss；extension field 必須有明確 policy。

### 4.2 World and market

- symbol 唯一且與 session config 相容；
- current price、last trade、volume、history window 非 NaN/Infinity/負值（依既有
  domain 合法範圍）；
- candle current bucket 與 tick boundary 一致；
- analyzer window、WAP、volatility/RSI state 可與 market history 對上；
- 不允許 snapshot 寫入一個未由 valid fill/journal 支持的價格結果。

### 4.3 Identity and accounts

- actor ID unique；important actor binding unique；
- account ID unique，所有 working order owner 可解析；
- 每個 required actor 有且只有一個 account/portfolio binding；
- 不允許 missing account、duplicate actor、duplicate binding；
- shares/cash 不得為負；frozen 不得大於 total；available+frozen 必須守恆；
- audit sequence / journal sequence 不得倒退或重複。

### 4.4 Working orders and FIFO

- order ID unique；sequence unique、positive、不得高於 high-water；
- remaining quantity 必須大於 0 且不超過 original；
- working status 只能是現有合法 active status；
- terminal order 不可進 active queue；
- limit price、side、symbol、owner 與 queue price-level 一致；
- 同 price level 依 ascending sequence canonical FIFO；
- reservation coverage 與 account frozen resource 完整對應；
- no duplicate order ID/sequence、no impossible remaining quantity。

### 4.5 RNG and sequence

- expected RNG stream identity set exact match；
- missing、unknown、duplicate stream reject；
- stream state/version 可被 frozen registry restore seam 接受；
- order allocator high-water 不低於所有 active sequence；
- restored next sequence 不會與既有 active/order IDs 衝突；
- validation 不能靠 draw RNG 完成。

### 4.6 Goal/Belief/T+1/Risk

- Goal owner actor 存在且 symbol 相容；
- Goal state、terminal reason、activation/updated tick 合法；
- Goal progress 與 settled holdings 可重算一致；
- Belief actor/key 存在，window/tick 不超出 session tick；
- unknown Goal/Belief actor reject；
- pending own-execution observation 的 source fill 已在 journal，delivery tick >= fill tick + 1；
- Risk tracked goal 若存在必須指向同一 actor 的 active/paused Goal；
- paused Goal、stable ticks、max pause 互相一致；
- 不允許 snapshot 將 Belief 直接轉成 OrderIntent。

### 4.7 Event and journal

- event ID/definition reference 可解析；
- active/request/cancel state 組合合法；
- event sequence、last start tick 不倒退；
- journal bounded window 的 transaction IDs、ticks、price、quantity、participants
  可與 account/order/stock 對應；
- journal 缺少必要 semantic record 時 reject，不以 current UI log 補洞。

## 5. Detached reconstruction order

restore 應先建立一個不對外可見的 detached runtime graph，順序如下：

1. 讀取 schema/config/identity registry；
2. 建立 detached stock/world/market analyzer/candle state；
3. 建立 detached account ledgers（直接載入 available/frozen，不走 freeze API）；
4. 建立 detached journal 與 transaction attribution sidecar；
5. 建立 RNG registry，執行 two-phase validation/restore；
6. 建立 detached OrderBook、allocator、ordersById、side queues，重建 FIFO；
7. 建立 ScenarioEventEngine state，不呼叫 automatic `advance()`；
8. 建立 actor instances/identity bindings 與 cadence/adaptive state；
9. 建立 Goal/Belief/Risk runtime 與 T+1 observation queues；
10. 重算 derived caches，執行 cross-domain validation；
11. 標記 detached graph 為 publish-ready。

每一步都不能改 live session。若任一步失敗，直接丟棄 detached graph；live state 不
需要 rollback，因為尚未 publish。

## 6. Atomic publish

### 6.1 Publish preconditions

- session 已停止或處於同一個 quiescent boundary；
- detached graph 已通過全部 validation；
- repository handle 已關閉且 bytes/checksum 已驗證；
- 所有 required actor/account/order/RNG stream 都已解析；
- publish operation 取得 `simulationLifecycleLock`，並按同一 lock matrix 替換 owner。

### 6.2 Publish semantics

publish 是一次完整的 owner handoff：

```text
old owner graph  ──(single boundary)──> detached restored graph
```

不可讓其他 tick 看到「新 Account + 舊 OrderBook」或「新 Belief + 舊 Goal」的中間
狀態。publish 後：

- `timeStep` 從 snapshot tick 繼續；
- first next tick 使用 restored RNG/sequence high-water；
- working order 仍由 OrderBook 唯一撮合；
- account frozen coverage 與 queue 一致；
- price 只有後續實際 fill 才改變；
- UI/listener 只在 publish 完成後重新投影。

### 6.3 Publish failure

未來 implementation 應在 publish 前先完成所有可能失敗的建構與 validation。若 publish
本身仍可能失敗，必須採可回滾的 owner swap 或保留 old graph until commit；不得靠逐個
owner 還原的 best effort 掩蓋 atomicity 缺口。若無法提供安全 rollback，該 restore path
必須被標為 `RECONCILE_PERSISTENCE_DESIGN`，不可進 production。

## 7. Disk I/O 與 repository contract

磁碟 I/O 不得在 `simulationLifecycleLock`、`orderBookLock`、engine lock 或 account
locks 內執行。建議未來流程：

```text
quiesce → capture immutable snapshot → release gameplay locks
        → encode/checksum → temp file write → flush/close
        → validate written bytes → atomic rename
```

Load 則是：

```text
read bytes outside gameplay locks
→ decode/validate detached
→ request quiesce
→ atomic publish
```

Repository 不得知道 `OrderBook`、`UserAccount` 或 actor runtime；它只處理 versioned
payload、slot/path、checksum、temporary file 與 rename。Codec 不得自行建立 domain
owner。

## 8. Future test matrix

### 8.1 Valid fixture matrix

至少要有：

| Fixture | 驗證重點 |
| --- | --- |
| no orders | 空 queue、high-water 與 account 狀態可載入 |
| working BUY | buy price-level/FIFO/reservation |
| working SELL | sell queue、available/frozen shares |
| partial fill | remaining quantity、journal、price、frozen resource |
| frozen cash/shares | no-double-freeze、守恆式 |
| active Goal | Goal ID、progress、T+1 boundary |
| paused Goal | Risk state、stable ticks、無新 Goal ID |
| wrong Belief | 保存錯誤 belief，不以 hindsight correction |
| pending T+1 observation | delivery tick 不早於 fill+1 |
| active event | event sequence/RNG/request/cancel |
| cooldown | actor cadence 不因 disk time 任意跳過 |
| nonzero order sequence | high-water/FIFO continuation |
| advanced RNG | same next draw after restore |

### 8.2 Corruption/rejection matrix

以下必須在 detached stage 被 reject，且 live state fingerprint 不變：

- missing account；
- duplicate actor/binding；
- duplicate order ID 或 sequence；
- active sequence 高於 high-water；
- missing/unknown/extra RNG stream；
- negative shares/cash；
- frozen resource 大於 total；
- unknown Goal/Belief actor；
- unsupported schema；
- impossible remaining quantity；
- queue order 與 sequence 不一致；
- journal/account/order/price cross-domain mismatch；
- pending observation 早於 fill+1；
- Risk tracked goal 不存在或已不合法。

### 8.3 Purity/invariant tests

capture/validation 測試必須確認：

- RNG draw count 不變；
- order sequence high-water 不變；
- tick 不 advance；
- Goal/Belief 不 mutation；
- 沒有 settlement/event emission；
- OrderBook sole matcher/account sole writable truth 不變；
- restore 失敗後 live graph exact fingerprint 不變；
- valid restore 後 next tick 可重現同一 continuation 語意。

## 9. Phase boundary

本 contract 允許下一個 implementation phase 建立 bounded adapters 與 test fixtures，
但不允許在 Phase2F.1 直接加入：

- JSON serializer 或版本 migration；
- save slot/Career UI/autosave；
- live partial restore；
- Memory、Relationship、Attention、Career progression；
- 新 actor 或 frozen foundation refactor。

若後續實作發現需要修改 OrderBook matching、AccountLedger settlement、RNG stream
語意或 sequence ownership，必須先停止並重新開啟 architecture/foundation review，
不得在 persistence branch 內默默改動。
