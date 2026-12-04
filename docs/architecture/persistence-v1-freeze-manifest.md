# Persistence V1 Freeze Manifest

狀態：`PERSISTENCE_V1_FROZEN`

Phase：`2F.3 — Core Foundation & Persistence V1 Final Freeze Gate`

日期：2026-09-20

## 1. Freeze decision

Persistence V1 已完成 final audit，沒有需要在本 phase 修復的 P0 或 P1。V1 凍結的是從 live session capture 到磁碟 save、detached restore、generation-checked publish、再到 fresh-runtime continuation 的資料與 ownership 合約。

- P0：`0`
- P1：`0`
- Persistence-specific P2：`7`，全部 non-blocking，詳見第 8 節；core／UI 合併後的總 residual inventory 為 `10`。
- Production default：`BELIEF_OFF`
- Save/Load UI：尚未接線；不屬於本 freeze 的完成宣稱

## 2. Authoritative persistence chain

```text
GameSessionRuntime
  → POST_SETTLEMENT GameSessionSnapshot
  → GameSessionSaveCodec
  → GameSaveRepository
  → bytes on disk

bytes on disk
  → GameSessionSaveCodec decode / validation
  → detached restore
  → RestoredWorldValidator
  → generation-checked GameSessionRuntime.publish
  → one new authoritative session
```

`GameSessionRuntime` 是唯一 live session root。codec 與 repository 只處理 immutable bytes／DTO，不持有 `OrderBook`、`AccountLedger`、Goal 或 actor runtime ownership；detached restore 在 publish 前不會成為正式 world。

## 3. Frozen format and repository contract

| Area | V1 frozen rule |
| --- | --- |
| Envelope | magic `STOCK_GAME_SAVE`、envelope/schema version `1/1`、UTF-8 JSON |
| Integrity | canonical payload bytes 的 SHA-256；checksum 不匹配 fail closed |
| Unknown data | unknown fields `IGNORE_UNKNOWN`；required field、unknown enum、wrong version、corrupt/truncated input reject |
| Size/path | 64 MiB bounded input；`SaveId` bounded path segment；禁止 path traversal |
| Replacement | same-directory temp、`FileChannel.force(true)`、`ATOMIC_MOVE`，不支援時使用明確 fallback |
| Directory durability | best-effort directory force；Windows／平台限制回報 `PLATFORM_LIMITED` |
| Concurrency | same JVM、same slot serialisation；V1 不宣稱跨 process lock |
| Error model | typed repository／codec failure；不以 silent fallback 或 silent repair 取代錯誤 |

## 4. State ownership audit

- `OrderBook` 仍是唯一 matching engine；restore 只重建 detached OrderBook，publish 後由該 session 的唯一 OrderBook 接管。
- `UserAccount / AccountLedger` 仍是唯一 writable accounting truth；cash、shares、frozen cash、frozen shares、ledger sequence 與 settled holdings 經 restore validation。
- price 只由實際成交 commit 改變；restore／publish 不製造 trade，也不重播 prefix。
- `OrderSequenceAllocator` 屬於該 world 的 `OrderBook`；restore high-water mark 後，後續 equal-price order 維持 FIFO continuation。
- actor identity、Goal、Belief、Risk、Tactical、Execution state 由 stable actor binding 與 actor-private adapter 重建；不新增第二個 Trader、Account 或 Portfolio。
- persistence adapter 不讀取 future data，不把 debug truth 轉成 production UI truth。

## 5. Atomic restore and publish rules

1. Capture 只能在既有 POST_SETTLEMENT boundary 取得 immutable snapshot。
2. Encode、write、read、decode、detached restore 與 validation 不持有 live gameplay lock。
3. Corrupt input、checksum failure、unsupported version、invalid cross-domain invariant 或 stale generation 在 publish 前 fail closed；current session 保持不變。
4. Publish 是 current session reference 與 generation 的單批切換；post-commit cleanup failure 不回滾已提交的新 session。
5. restore／publish 不呼叫 `runSimulationTick`、submit、cancel、match、settle、freeze 或任何 gameplay replay path。
6. `RestoredWorldValidator` 僅以 detached recapture 比對 fingerprint，不修補輸入、不自行產生缺失 state。

## 6. Formal disk continuation evidence

以下矩陣均以 A runtime capture、關閉 A、建立 fresh B、從磁碟讀取並 publish、再繼續到 target horizon 驗證 canonical continuation fingerprint exact：

| Run | Result |
| --- | --- |
| `42 × 500 → 1500` | `PASS` |
| `1001 × 500 → 1500` | `PASS` |
| `20260911 × 500 → 1500` | `PASS` |
| `987654 × 500 → 1500` | `PASS` |
| `987654 × 2500 → 5000` | `PASS` |
| `987654 × 5000 → 10000` | `PASS` |
| fake-clock downtime `24h` | `PASS`；relative logical continuation unchanged |

額外 evidence：`GameSessionSaveCodecTest`、`FileGameSaveRepositoryTest`、`GameSessionPersistenceServiceTest`、snapshot capture／restore／publish tests、RNG continuation、FIFO continuation 與 full Maven regression 全部通過。

## 7. Replay／repair／identity audit

- Persistence replay：`0`。load path 不重播已完成 tick、交易、事件或 order submission。
- Silent repair：`0`。invalid snapshot 會拒絕；validator 不替 DTO 補值或改寫 truth。
- Object identity dependency：`0`。object identity、session reference、snapshot ID、UUID 與 capture wall-clock 不進 canonical continuation fingerprint。
- Gameplay Random leak：`0`。Persistence package 不建立 Random、不 draw RNG、不建立 UUID 作為 gameplay input。
- Wall-clock gameplay leak：`0`。absolute save time 只作 envelope metadata；logical tick、relative age 與 fixed Clock policy 才是 continuation authority。

## 8. Non-blocking Persistence-specific P2 residuals

1. 跨 process 同 slot lock 尚未宣稱。
2. directory fsync 在部分平台只能回報 `PLATFORM_LIMITED`。
3. `gameBuildVersion=UNKNOWN` 的 release provenance 尚待正式 policy。
4. 64 MiB 上限的長期容量策略尚待決定。
5. 尚未做 forked OS crash-injection／真正 process restart proof；目前是 fresh-runtime same-JVM proof。
6. Save/Load 尚未接入 Formal UI facade。
7. post-publish viewer/listener rebind 與 persistence UX 尚待 UI phase hardening。

這些不影響 V1 的 atomicity、integrity、deterministic continuation、OrderBook、AccountLedger、price 或 actor-private boundary，因此不阻擋 `PERSISTENCE_V1_FROZEN`。

## 9. Rollback and reopen

- load failure 或 stale generation：保留原 current session，不切換、不刪除、不 silent repair。
- publish failure before commit：detached session dispose，原 session 保持 authoritative。
- 不需要透過修改 production default 來 rollback；`BELIEF_OFF`、既有 actor modes 與 existing runtime path 維持。
- 只有發現第二個 matcher/accounting owner、restore 可改 live world、prefix replay、price 非 fill mutation、帳務不一致、future/debug truth leak 或 nondeterministic continuation，才 reopen 本 manifest。

## 10. Explicit out of scope

本 manifest 不授權 autosave、cloud save、Career persistence、save-slot UI、schema V2、Memory、Relationship、Attention、Career 或其他 actor migration。
