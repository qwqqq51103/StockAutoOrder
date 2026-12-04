# Core Foundation V1 Freeze Manifest

狀態：`FINAL FREEZE STATUS`

Phase：`2F.3 — Core Foundation & Persistence V1 Final Freeze Gate`

日期：2026-09-20

## 1. Freeze decision

本 manifest 最終凍結核心 ownership、交易不變量、執行邊界、deterministic continuation seam，以及 Persistence V1 的 capture／restore／publish／codec／repository／disk continuation 合約。它不宣稱已完成 Formal Trading UI、autosave、Career persistence、cloud persistence 或未授權的後續 actor migration。

- P0：0
- P1：0
- P2：10，全部為已界定且不阻擋 freeze 的 residual risk，列於本文件第 7 節
- `CORE_FOUNDATION_V1`：`FROZEN`
- `PERSISTENCE_V1`：`FROZEN`
- Formal UI foundation：`READY_FOR_FORMAL_UI_WITH_ADAPTERS`
- Production default：維持 `BELIEF_OFF`
- 本 phase 後的建議工作：`FORMAL_TRADING_UI_V1` 規劃，必須維持 adapter boundary；本 phase 不自動開始。

## 2. Frozen ownership map

| Domain | Frozen owner / boundary |
| --- | --- |
| Matching | `OrderBook` 是唯一 matching engine，並由其 engine lock 保護 order-book mutation 與 settlement commit。 |
| Accounting | `UserAccount / AccountLedger` 是唯一 writable accounting truth；ledger instance 持有 cash、shares、frozen resources。 |
| Order sequence | 每個 world 的 `OrderBook` 擁有單一 `OrderSequenceAllocator`；sequence 不由 static/global counter 提供。 |
| Gameplay RNG | `StatefulRandom` 與 `DeterministicRandomRegistry`；`StockMarketModel` 以 stable stream ID 註冊 gameplay streams。 |
| Actor identity | `ActorIdentity`／`ImportantActorRegistry`／binding infrastructure；`actor.kevin`、`actor.lao_wang`、Black Shark、Yongsheng 維持既有 identity binding。 |
| Belief | actor-private；只由對應 actor runtime 讀取，不得穿透到 execution 或 risk。 |
| Goal | actual Goal 由對應 actor 的 accepted coordinator／lifecycle owner 維護；不得出現 dual owner。 |
| Tactical | `TacticalAssessment` 是 Goal 與 execution 間的 tactical boundary；tactical 不直接擁有 Goal。 |
| Risk | `RiskAssessment / RiskRecoveryPolicy` 是 pause、recovery 與 risk override 的唯一 authority。 |
| Execution | `GoalAwareRetailExecutionStrategy` 組合 Goal、Tactical、Risk，產出 `ExecutionProposal`／`OrderIntent`。 |
| Price | production price mutation 只在 `OrderBook` 實際成交 commit 後發生。 |
| Tick | `StockMarketModel.runSimulationTick` 維持 observation → decision → order processing → settlement → post-settlement observation 的順序。 |

## 3. Frozen invariants

下列 invariants 在本 phase 重新以 source audit、targeted tests、full Maven regression 與 fixed-seed long run 驗證，列為不可在後續 phase 無聲改變的核心契約：

1. `OrderBook` 是唯一撮合器。
2. `UserAccount / AccountLedger` 是唯一可寫入帳務真相。
3. 成交價只能由實際 fill commit 改變。
4. active order sequence 必須為正、唯一，且不高於 allocator high-water mark。
5. settled holdings 才能推進 Goal progress。
6. Belief 不得直接產生 `RiskAssessment`、`ExecutionProposal`、`OrderIntent`、`Order` 或 `Trade`。
7. 新 Goal 的 proposal 在 T 產生，activation／execution eligibility 最早為 T+1。
8. completion-first、risk pause/recovery、cross-direction stabilization 與 same-direction cooldown 不得被 adapter 繞過。
9. 不新增 static/global gameplay world state、global sequence owner 或未註冊的 gameplay RNG。
10. Career 正式 UI 不顯示 NPC private Belief、GoalThesis、GoalDecision 或其他 truth-only state。

## 4. Final evidence accepted by the gate

- Full Maven：`570 tests, 0 failures, 0 errors, 2 skipped`。
- Compile：`mvn -q -DskipTests compile`：PASS。
- Static whitespace check：`git diff --check`：PASS。
- Order sequence formal run：`42×1500`、`1001×1500`、`20260911×1500`、`987654×1500`、`987654×5000`、`987654×10000` 全部 PASS。
- RNG continuation：固定 seed `987654` 的 capture at 5000 → restore/continue to 10000 PASS；strict validation 與 no-draw restore tests PASS。
- Persistence V1 disk continuation：`42`、`1001`、`20260911`、`987654` 的 `500→1500`，以及 `987654` 的 `2500→5000`、`5000→10000` 全部 fingerprint exact；fake-clock `24h` downtime PASS。
- Snapshot capture、detached restore、atomic publish、versioned codec、repository replacement、corrupt／stale load fail-closed tests PASS。
- OrderBook/accounting stress、fill-only price、settlement、active sequence uniqueness 與 existing actor regression 全部 PASS。
- Lao Wang、Black Shark 的 Goal-aware／shadow 長跑維持 same-tick opposite、anti-thrash、duplicate counters 為 0；Yongsheng、Kevin 與既有 Phase2B regression PASS。
- deterministic replay：固定 seed／固定 clock 的同模式 replay PASS；市場與 control mode 的行為差異不被誤判為 exact parity requirement。
- Static boundary audit：gameplay Random leak `0`、static mutable gameplay owner `0`、wall-clock gameplay leak `0`、object-identity persistence dependency `0`、persistence replay `0`、silent repair `0`。
- Information boundary audit：Formal UI／controller 未 import 或展示 `BeliefView`、`BeliefSnapshot`、`BeliefKey`、`GoalThesis`、`GoalDecision` 或 `RiskRecoveryPolicy` private truth。

## 5. Final Persistence V1 classification

`FROZEN` 表示 V1 的 state ownership、capture／restore、detached validation、atomic publish、codec、repository、disk continuation 與 rollback contract 已有 source、test 與 long-run evidence。它不表示 Formal UI 已經接上 Save／Load command，也不表示跨 process lock 或 absolute power-loss durability 已被宣稱。

| Area | Status | Freeze interpretation |
| --- | --- | --- |
| Persistence architecture | `FROZEN` | `GameSessionRuntime` 是唯一 session root；save/load 不另造 world owner。 |
| Atomic restore architecture | `FROZEN` | lifecycle lock、detached validation、generation check 與 fail-closed publish 已驗證。 |
| RNG restore | `FROZEN` | `StatefulRandom`／registry 的 algorithm、state、draw count 與 Gaussian cache 可 capture/restore。 |
| Order sequence restore | `FROZEN` | `OrderBook`-owned allocator high-water mark 可延續，沒有 process-global sequence owner。 |
| OrderBook restore | `FROZEN` | working order／FIFO／matching mode／open-order state 由 detached restore reconstruction 驗證。 |
| Account restore | `FROZEN` | cash、shares、frozen resources、ledger 與 settled state 由 `UserAccount / AccountLedger` 重建並驗證。 |
| Goal／Belief／Risk restore | `FROZEN` | actor-private state、Goal lifecycle、risk pause/recovery 與 T+1 boundary 維持原 owner。 |
| Event／actor binding restore | `FROZEN` | event cursor/config 與 stable actor identity 以明確 snapshot adapter 延續。 |
| Versioned codec／repository | `FROZEN` | UTF-8 JSON、magic、schema、SHA-256、bounded slot、atomic replace 與 fail-closed policy 已固定。 |
| Disk continuation | `FROZEN` | six-run matrix 與 24h downtime evidence 已通過；V1 限定 same-JVM fresh-runtime proof。 |

## 6. Rollback and reopen rules

- 本 manifest 不改變既有 `BELIEF_OFF` default，也不自動 rollout GOAL_AWARE。
- `LEGACY`、`Phase2B compatibility`、`GOAL_SHADOW`、`GOAL_AWARE` 等既有 actor-scoped rollback boundary 必須保留。
- 若後續發現 P0/P1、直接 Belief→Order/Risk、第二個 matching/accounting owner、static/global gameplay state、price 非 fill mutation、sequence/RNG hidden owner、restore 非 atomic，必須 reopen 對應 frozen subsystem；不得以 P2 adapter 名義掩蓋。
- 若 Phase2F.1 只在既有 owner 之上建立 snapshot/codec/restore adapter，無需重開本 manifest。
- 本 phase 不授權開始 UI rollout、Career save、Memory、Relationship、Attention、Career persistence 或新 actor migration。

## 7. Deferred P2 inventory (10, non-blocking)

1. 跨 process 的同 slot lock／競爭 writer policy；V1 僅保證同 JVM serialisation。
2. Windows／特定檔案系統的 directory fsync 能力；V1 以 `PLATFORM_LIMITED` 回報，不假裝 absolute power-loss durability。
3. `gameBuildVersion=UNKNOWN` 的正式 release provenance policy。
4. 64 MiB save budget 的未來容量／壓縮／分片策略。
5. forked OS process、crash injection 與真正 process restart 的額外 proof；目前已完成 fresh-runtime same-JVM proof。
6. legacy plain `Random` injected constructor 的 continuation compatibility guard；非 default stateful path 必須維持 fail-closed。
7. Order／Trade UUID 的 opaque identity persistence／schema policy；不得成為 gameplay decision input。
8. Formal UI 的 immutable query／command facade 接線；目前已有 session root／command seam，但尚未建造完整 UI facade。
9. UI listener／viewer 的 post-publish rebind ergonomics 與 persistence command UX hardening。
10. logging／UI singleton static lifecycle isolation；不屬於 gameplay authority，但仍需 future lifecycle hardening。

上述項目均未被判定為本 phase P0/P1；它們不能反向改變已凍結的 matching、accounting、sequence、RNG、identity、Goal、risk、execution、price 或 persistence ownership。

## 8. Post-freeze constraint

後續若要開始工作，僅可在本 manifest frozen ownership 之上規劃 `FORMAL_TRADING_UI_V1` adapter，或針對第 7 節單一 P2 residual 做窄幅處理。除非出現第 6 節 reopen trigger，不得重新設計核心 domain ownership；本 phase 不自動開始 UI rollout、autosave、cloud、Career、Memory、Relationship、Attention 或其他 actor migration。
