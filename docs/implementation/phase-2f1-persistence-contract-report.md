# Phase 2F.1 Persistence / GameSession Snapshot Contract Report

## 1. Executive Result

| 項目 | 結果 |
| --- | --- |
| Phase | 2F.1 |
| Decision | PASS_DESIGN |
| Persistence contract | READY_FOR_IMPLEMENTATION |
| CORE_FOUNDATION_V1 | FROZEN |
| P0 / P1 | 0 / 0 |
| Full Save/Load | NOT IMPLEMENTED |
| Production default | BELIEF_OFF |
| Phase2F.2 | 未開始 |

本 phase 完成的是 design、continuation state inventory、capture/restore contract 與 targeted seam proof。沒有宣稱 JSON Save/Load、save slot、autosave、Career persistence 或 atomic restore production implementation 已完成。

## 2. Baseline

Phase2F.0-R 的 authoritative baseline 為：

- PASS / FREEZE_FOUNDATION。
- P0=0、P1=0、P2=10。
- CORE_FOUNDATION_V1 = FROZEN。
- full Maven regression：527 tests, 0 failures, 0 errors, 2 skipped。
- compile 與 git diff --check 通過。
- formal foundation continuation evidence 已涵蓋 42×1500、1001×1500、20260911×1500、987654×1500、987654×5000、987654×10000。
- production default 維持 BELIEF_OFF。

本 phase 沿用上述 baseline，不重新開啟 frozen core。

## 3. Activation Scope / Phase Boundary

### In scope

- 盤點 StockMarketModel、Stock、MarketAnalyzer、CandlePatternTracker、OrderBook、OrderSequenceAllocator、UserAccount、AccountLedger、TransactionJournal、RNG registry、event engine、actor runtime、Goal/Belief/Risk 與 T+1 observation 的 continuation state。
- 定義 GameSessionSnapshot root 與 schemaVersion=1。
- 定義 POST_SETTLEMENT / QUIESCENT_TICK_BOUNDARY。
- 定義 capture purity、canonical ordering、lock strategy。
- 定義 detached reconstruction、cross-domain validation、atomic publish。
- 定義 codec/repository、new game/load、seed replay boundary。
- 建立 corruption matrix、future fixture matrix 與 Phase2F.1 architecture report。

### Out of scope

- production snapshot DTO/codec、JSON serializer、repository、save slot。
- autosave、Career save/load UI、database/cloud persistence。
- live partial restore、Memory、Relationship、Attention、Career progression。
- 新 actor、其他 actor migration、Goal/Belief tuning。
- 修改 OrderBook、AccountLedger、RNG、OrderSequence、tick ordering 等 frozen core。

## 4. 實際新增/修改檔案與 audited classes

### 本 phase 新增文件

1. docs/architecture/game-session-persistence-v1-contract.md
2. docs/architecture/game-session-snapshot-state-inventory.md
3. docs/architecture/game-session-atomic-restore-contract.md
4. docs/implementation/phase-2f1-persistence-contract-report.md

### 本 phase 修改文件

1. docs/architecture/gaps.md：只新增 Phase2F.1 狀態登記。

### 本 phase 未修改 production Java

沒有新增或修改 production Java、test Java、Maven dependency、JSON library、UI 或 runtime wiring。盤點的主要實際 owner 包含：

- StockMarketModel、Stock、MarketAnalyzer、CandlePatternTracker。
- OrderBook、Order、OrderSequenceAllocator。
- UserAccount、AccountLedger、TransactionJournal、TransactionAttributionIndex。
- DeterministicRandomRegistry、ScenarioEventEngine。
- ImportantActorRegistry、ActorIdentityResolver、NamedAgentRuntime。
- RetailInvestorAI、PersonalAI、MarketBehavior、MainForceStrategyWithOrderBook、NoiseTraderAI、InstitutionalTraderAI、AdaptiveBotStrategy、EliteBotCoordinator。
- AgentGoal、GoalEvidenceState、LaoWangBeliefRuntime、BlackSharkBeliefRuntime、LaoWangGoalAwareRuntime、RiskRecoveryPolicy。

## 5. Snapshot Root

概念 root 為 immutable detached GameSessionSnapshot：

~~~text
schemaVersion: 1
session
world
market
orderBook
accounts
transactionJournal
rng
events
identities
actorRuntimes
goalBeliefRisk
pendingObservations
diagnostics (optional, non-authoritative)
~~~

DTO 不能保留 live object reference、lock、executor、future、Swing component 或 listener。所有 list 必須 defensive copy，並使用明確 canonical order。

## 6. Final Runtime / Capture Flow

### Capture

~~~text
POST_SETTLEMENT
  → simulationLifecycleLock / quiesce
  → detached owner snapshots
  → canonical root assembly
  → cross-domain validation
  → release gameplay locks
  → codec/repository later
~~~

Capture 不 advance tick、不 draw RNG、不 allocate sequence、不 mutate Goal/Belief、不 settle、不 emit event、不把 UI publication 當成 correctness boundary。

### Restore

~~~text
read/decode outside gameplay locks
  → schema/metadata validation
  → cross-domain validation
  → detached reconstruction
  → detached invariant validation
  → quiesce current session
  → atomic publish of all owners
  → next tick = snapshot tick + 1
~~~

任何失敗都保留 original live state；禁止 live partial restore。

## 7. State Classification Summary

| Domain | AUTHORITATIVE_PERSIST | DERIVED_RECOMPUTE | Reset/drop/reference |
| --- | --- | --- | --- |
| session | tick、mode、session metadata | display/runtime status | executor/future reset |
| market | stock state、analyzer windows、candle boundary | technical caches、attribution index | UI dataset reset |
| OrderBook | working orders、queues、status、sequence | optional indexes | locks/listeners reset |
| account | available/frozen resources、audit continuity | UI totals | object identity replaced |
| journal | bounded semantic window used by actors | old attribution views | live Order refs drop |
| RNG | stream identities/state | diagnostics | no seed replay |
| events | active/request/cancel/sequence/automation | debug history | executor reset |
| actors | cooldown/cadence/adaptive decision state | debug traces | pending external future reset |
| Goal | lifecycle、progress anchor、evidence windows | projections | UI truth hidden |
| Belief | scores/evidence/update/next queue | display projection | private UI projection reset |
| Risk | pause/recovery/fallback continuation | descriptive metrics | no Belief pause authority |

完整欄位 owner 與分類見 game-session-snapshot-state-inventory.md。

## 8. OrderBook / Account / Frozen Resource

### OrderBook

- OrderBook 是唯一 matcher；snapshot 只描述其 queue/working order continuation。
- 每筆 working order 必須保存 stable order ID、owner/account ID、side、price、quantity、remaining、status、placement tick/age、sequence、reservation reference。
- 同價 queue 按 ascending sequence 恢復 FIFO；terminal orders 不進 active queue。
- restore-only factory 不得呼叫一般 create/submit/freeze/fill API。

### Account

- UserAccount / AccountLedger 是唯一 writable accounting truth。
- available/frozen cash/shares 直接恢復並檢查守恆；不透過 deposit/freeze/settle replay。
- working order reservation 與 frozen resource 做 cross-domain validation，防止 double-freeze。
- account identity 以 stable ID/binding 保存，不以 object identity 或 process counter 保存。

## 9. RNG / OrderSequence / Event

- RNG 重用 rng-continuation-v1-contract.md；保存 stream identity/state，不以 seed replay 當 Load，不新增 Random/UUID draw。
- Order sequence 重用 order-sequence-continuation-v1-contract.md；保存 high-water、active sequence continuity、FIFO，不重新 allocate。
- Scenario event 保存 active/request/cancel/sequence/last-start/automation state 與 event RNG；restore 不呼叫 advance()，不重新抽 event。

## 10. Goal / Belief / Risk / T+1

保存 actor-private：

- AgentGoal lifecycle 與 stable goal ID。
- GoalEvidenceState support/contradiction/stabilization/cooldown/last decision。
- belief key/score/evidence tick/update continuity。
- LaoWangGoalAwareRuntime、Black Shark runtime、common named runtime 的 cadence。
- RiskRecoveryPolicy tracked goal/stable ticks/max pause/fallback state。
- pending own-execution observations 與 delivery tick。

規則不變：Goal progress settled-only、fill at T → observation at T+1、Risk 是 pause/recovery authority、Belief 不可直接產生 OrderIntent、private state 不進正式 UI。

## 11. Lock / Atomic Restore Decision

規劃的 lock order：

~~~text
simulationLifecycleLock
  → orderBookLock
  → OrderBook.engineLock
  → account locks (deterministic account ID order)
  → analyzer/candle
  → actor/runtime
  → event/journal/rng snapshot gates
~~~

磁碟 I/O 必須在上述 gameplay locks 之外完成。restore 先 detached build/validate，最後才在 quiescent boundary 一次 publish，拒絕任何 partial live mutation。

## 12. Codec / Repository / New Game vs Load

- Snapshot adapter：只與 domain owner 互動。
- Codec：只做 versioned bytes/schema。
- Repository：只做 slot/path/checksum/temp-write/atomic-rename。
- Session facade：負責 quiesce、capture、detached restore、publish。
- New game：建立初始 owner 與新的 deterministic streams。
- Load：恢復完整 snapshot continuation。
- Seed replay：只供測試/分析，不是一般 load，因無法重建 order/fill/frozen/Goal/Belief/event。

## 13. Targeted Proof-of-Seam Evidence

本 phase 使用既有 evidence 證明可以沿用 frozen seam：

- Phase2F.0.1 RNG continuation contract、registry stream state 與 deterministic replay 測試。
- Phase2F.0.2 order sequence high-water、active sequence uniqueness/monotonicity、FIFO continuation evidence。
- 既有 OrderBook matching/accounting/partial fill/FOK/settlement 測試。
- 既有 Goal/Belief/Risk、T+1、GOAL_SHADOW/GOAL_AWARE boundary 測試。
- 既有 event、journal、actor identity 與 regression suite。

本 phase 未新增 production restore adapter，因此尚未宣稱 working order、AccountLedger 或 full GameSession restore 已通過 implementation-level integration proof；這些是 READY_FOR_IMPLEMENTATION 後續 phase 的 bounded work packages。

## 14. Future Fixture / Corruption Matrix

### Valid fixtures

需建立 no orders、working BUY/SELL、partial fill、frozen resource、active/paused Goal、wrong Belief、pending T+1 observation、active event、cooldown、nonzero sequence、advanced RNG 等 fixture。

### Must reject

missing account、duplicate actor、duplicate order ID/sequence、sequence > high-water、invalid/missing/extra RNG stream、negative shares、frozen > total、unknown Goal/Belief actor、unsupported schema、queue/FIFO mismatch、journal/account/order mismatch、delivery tick < fill+1。

## 15. 測試／建置／靜態檢查

實際驗證結果：

- `mvn -q test`：PASS；`Tests run: 527, Failures: 0, Errors: 0, Skipped: 2`。
- `mvn -q -DskipTests compile`：PASS，exit code 0。
- `git diff --check`：PASS，exit code 0；Git 僅回報既有工作樹的 LF/CRLF warning，沒有 whitespace error。

此外確認：

- 沒有新增 Random、ThreadLocalRandom、Math.random、UUID.randomUUID。
- 沒有改動 production Java。
- gaps.md 只新增本 phase status。
- 沒有 golden rewrite、destructive git operation 或 unrelated cleanup。

## 16. Risks / Remaining P2 Work

目前沒有 P0/P1 blocker；以下是 bounded P2 implementation work，不是本 phase failure：

1. 完整 GameSessionSnapshot DTO 與 immutable adapter 尚未落地。
2. OrderBook queue restore-only factory 尚未落地。
3. AccountLedger frozen-state restore 與 reservation validation 尚未落地。
4. TransactionJournal detached semantic DTO 尚未落地。
5. actor clock-based order age/cooldown 的 logical anchor 尚未落地。
6. full Goal/Belief/Risk/T+1 adapter 尚未落地。
7. ScenarioEventEngine snapshot adapter 尚未落地。
8. codec/schema migration/repository atomic file write 尚未落地。
9. Career/Sandbox/Debug persistence projection 與 privacy test 尚未落地。
10. production atomic publish 與 restart integration test 尚未落地。

其中 clock-based cooldown 與 UI/logging lifecycle 是需要後續實作時特別關注的 P2；目前沒有證據顯示它們構成 foundation P1 blocker。

## 17. Review Gate

依 Project workflow 完成獨立 contract review。Review input 包含本 phase 的 scope、三份
architecture contract、gaps status、git diff、Maven evidence 與 foundation baseline。

- P0 Critical：無。
- P1 Major：無。
- P2 Minor：無新增阻擋項；clock-based order age/cooldown、restore-only factories、
  detached DTO 與 repository 仍列為明確後續 P2 work package。
- P3 Suggestion：無需在本 phase 追加。
- Review conclusion：`PASS_DESIGN`；可進入另立的 bounded persistence implementation
  phase，但不應在本 phase 宣稱 full Save/Load 已完成。

## 18. Final Decision

Phase2F.1 判定：

~~~text
PASS_DESIGN
READY_FOR_IMPLEMENTATION
~~~

接下來只能另立 bounded persistence implementation phase；不得因本 report 自動開始 Phase2F.2、Career save/load UI、Memory、Relationship、Attention 或新 actor migration。
