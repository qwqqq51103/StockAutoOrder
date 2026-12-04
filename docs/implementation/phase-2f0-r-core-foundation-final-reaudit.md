# Phase 2F.0-R — Core Foundation Final Re-audit & Freeze Gate

日期：2026-09-15

## 1. Executive Result

結論：`PASS`，foundation decision：`FREEZE_FOUNDATION`。

本 phase 是 final re-audit，不是 production feature implementation。除 test-only formal harness evidence 外，本 phase 沒有修改 production Java。審查以目前 source、呼叫鏈、既有 Phase 2F.0.1／2F.0.2 continuation seams、固定 seed regression 與 full Maven 結果為依據。

- P0：0
- P1：0
- P2：10
- P3：本 phase 未新增 blocker
- `CORE_FOUNDATION_V1`：`FROZEN`
- Production default：`BELIEF_OFF`，未改變
- Full Save/Load：尚未實作，明確留在 Phase2F.1

## 2. Baseline and scope

本次 audit 的 scope 是 core foundation ownership 與 invariant，包括 matching、accounting、order sequence、RNG、actor identity、Belief/Goal/Tactical/Risk/Execution boundary、tick ordering、continuation readiness、UI/private truth boundary 與 fixed-seed regression。

本次明確 out of scope：Memory、Relationship、Attention、Career save、formal NPC UI、new actor migration、P&L optimization、parameter tuning 與 golden rewrite。

既有 dirty worktree 內容均保留；沒有執行 `git reset`、`git clean`、`git checkout` 或 `git restore`。

## 3. Ownership re-audit

### Matching and settlement

`OrderBook` 擁有唯一 `engineLock`、price-level queues、`ordersById`、active sequence index 與 `OrderSequenceAllocator`。成交 commit 在 `OrderBook` 內先經 `UserAccount.settleTrade(...)`，再以 execution price 更新 `Stock`；callback 在 unlock 後處理。未發現第二個 matching engine 或繞過 OrderBook 的 production fill path。

### Accounting

`UserAccount` 是 facade，mutable cash、shares、frozen resource 與 settlement audit 由其 `AccountLedger` instance 持有。`AccountLedger.settleTrades` 以 deterministic ledger ordering 取得 lock，先 simulate 再 commit，避免半套 settlement。`LEDGER_SEQUENCE` 只是 per-process lock-order identity，不是 gameplay/world continuation owner，也不是第二個帳務真相。

### Order sequence

`Order.NEXT_SEQUENCE` 已不存在。每個 `OrderBook` 只建立一個 instance-owned `OrderSequenceAllocator`；取消不回收序號，partial fill 保留序號，同價 queue 依 ascending sequence FIFO。allocator restore 不可 rewind，且以 max live sequence 做 strict validation。active order 具正序號、id/sequence uniqueness，並不得超過 allocator high-water。

### Gameplay RNG

`StatefulRandom` 支援 algorithm/version/state/drawCount 與 Gaussian cache；`DeterministicRandomRegistry` 以 stable stream ID、TreeMap ordering 與 two-phase validation capture/restore。`StockMarketModel` 在 live default runtime 使用 deterministic seeded streams，並以 stable IDs 註冊 event、market actor、retail、institutional 與 dynamic actor streams。restore 不在 validation 期間 draw。

plain `Random` injected constructor 仍是 compatibility path；continuation API 對非 `StatefulRandom` fail-closed。這是 P2 compatibility adapter，不構成本次 default live path 的 P1。

### Identity and actor binding

`ImportantActorRegistry`／`ActorIdentityResolver` 維持 stable named binding；`actor.kevin` 與 `actor.lao_wang` 重用既有 retail identity，Black Shark 與 Yongsheng 也沿用既有 institutional binding。未找到第二個 Trader、Account 或 Portfolio。Goal ID 使用既有 deterministic/accepted semantics，沒有為本 phase 引入 global random UUID。

## 4. Domain information boundary

正式 chain 維持：

`Observable Market → Observation → Evidence → Belief → Goal → TacticalAssessment → RiskAssessment → ExecutionProposal → OrderIntent → OrderBook → Settlement`

具體 re-audit 結果：

- Belief 是 actor-private；不能直接建立 Order、Trade、Risk 或 ExecutionProposal。
- Goal 是 persistent intention，不等於 BUY/SELL；Goal owner 與 Strategy/Execution owner 分離。
- `GoalAwareRetailExecutionStrategy` 只接收 actual Goal、TacticalAssessment、RiskAssessment 與 execution context，不 import `BeliefView`、`BeliefSnapshot` 或 `BeliefKey`。
- Risk pause/recovery 仍由 `RiskAssessment / RiskRecoveryPolicy` 唯一負責。
- `GoalProgressEvaluator` 使用 settled holdings；open order 只是 execution pressure，不是 Goal cognition obstruction。
- private Belief、GoalThesis、GoalDecision 沒有被接到正式 trader snapshot/UI projection。

## 5. Tick and lifecycle ordering

`StockMarketModel.runSimulationTick` 保持 tick boundary mode application、actor decision、OrderBook processing、settlement、post-settlement progress/observation 的順序。own fill 在下一 tick 才能被 actor observation 看見；沒有同 tick `Goal → Order → Fill → Belief → Goal` recursion。

已驗證的 lifecycle rules：

- new Goal proposal at T 的 execution eligibility 最早為 T+1。
- completion-first 不被 contradiction 或 tactical conflict 覆蓋。
- PAUSE／RESUME 不建立新 Goal ID，也不重寫 activation tick。
- same-tick opposite Goal、anti-thrash 與 actor duplicate counters 在 relevant long-run evidence 中為 0。
- `GOAL_AWARE` 是 actor-scoped explicit mode；default 仍為 `BELIEF_OFF`，其他 actor 未被本次 phase 改變。

## 6. Static/global and hidden-state audit

### Static global world state

結果：`0` 個 gameplay world owner。

找到的 static mutable fields 屬於 UI/logging singleton 或 `AccountLedger.LEDGER_SEQUENCE` lock-order identity，不是 market、account、portfolio、Goal、Belief、RNG 或 sequence truth。它們列為 P2 lifecycle/persistence isolation inventory。

### Hidden continuation counters

結果：`0` 個 blocker。

`ScenarioEventEngine.sequence`、Goal local sequence、risk/order cancel counters、main-force counters 與 `StockMarketModel.timeStep` 都是 instance／actor／tick-local owner，可明確定位；尚缺 snapshot policy，但沒有 hidden process-global world owner。這些列為 P2 persistence adapter work。

### UUID and wall-clock dependency

- Gameplay UUID dependency：`0`。production UUID 只用於 Order／Trade identity，不參與 decision、FIFO、matching、accounting 或 price。
- Gameplay wall-clock dependency：`0`。時間 API 出現在 UI/logging/config/metadata；formal gameplay tests 使用 fixed Clock，tick behavior 不依賴 wall clock。

## 7. Persistence / atomic restore audit

核心 architecture 判定 `READY`，不等於 feature complete。

- RNG：`READY_ADAPTER`；capture/restore 已實作並有 strict validation。
- Order sequence：`READY_ADAPTER`；allocator capture/restore 已實作，尚非完整 OrderBook restore。
- OrderBook：`READY_ADAPTER`；working queue reconstruction 留待 Phase2F.1。
- Account：`READY_ADAPTER`；ledger restore、reservations、journal policy 留待 Phase2F.1。
- Goal：`READY_ADAPTER`；actor-private metadata/state adapter 留待 Phase2F.1。
- Belief：`READY_ADAPTER`；private store snapshot/re-entry policy 留待 Phase2F.1。
- Event：`READY_ADAPTER`；event sequence/lifecycle snapshot 留待 Phase2F.1。
- Atomic restore：`READY`；現有 lifecycle/engine lock、validation-before-mutation 與 fail-closed seams 足以承接下一階段，但本 phase 未建立 GameSession codec。

因此沒有把「尚未有 Save/Load」誤報成 P1 ownership failure，也沒有把 adapter readiness 誤報成已完成 persistence。

## 8. UI and information boundary

- Query/projection architecture：`READY`。formal snapshot tests 與 named-actor projection tests 通過，private NPC truth 沒有進入 Career-facing projection。
- Command architecture：`READY_ADAPTER`。`OrderViewer` 與 `MarketEventSettingsPanel` 仍有少數直接 command owner 呼叫，屬 facade hardening P2，不改變 OrderBook/Event owner。
- Career compatibility：`PASS`。本 phase 未擴大正式 UI 權限，Belief/Goal private truth 仍不可見。
- Memory/Relationship compatibility：`PASS`。兩者仍 deferred，沒有被此次 foundation freeze 偷渡進 production boundary。

## 9. Formal run matrix

以下 fixed-seed formal evidence 全部 PASS；不是 P&L、ROI 或 performance gate：

| Run | Result | Evidence |
| --- | --- | --- |
| `42 × 1500` | PASS | actor／sequence formal run；monotonic high-water、active uniqueness。 |
| `1001 × 1500` | PASS | 同上。 |
| `20260911 × 1500` | PASS | 同上。 |
| `987654 × 1500` | PASS | 同上。 |
| `987654 × 5000` | PASS | continuation／actor stability evidence。 |
| `987654 × 10000` | PASS | stability、determinism、active sequence invariant。 |

Lao Wang GOAL_AWARE formal output 顯示 1500／5000／10000 tick 的 same-tick opposite、anti-thrash、duplicate counters 為 0；Black Shark GOAL_AWARE／shadow 與 Yongsheng stability regression 亦通過。行為差異只作 descriptive evidence，不作優劣判斷。

## 10. RNG continuation regression

`StockMarketModelRngContinuationTest` 與 random registry/state tests PASS。固定 seed `987654` 在 5000 tick capture 後 restore 並繼續至 10000 tick 的 continuation path PASS；stream inventory、algorithm/version、Gaussian cache、missing/extra/duplicate stream 與 no-draw restore validation 均有測試。

本 re-audit 不新增 RNG source，也未新增 `Random`、`ThreadLocalRandom`、`UUID.randomUUID` 或 `Math.random` 至 gameplay decision path。

## 11. Order sequence regression

本 phase 的 test-only formal harness 覆蓋 6 組 matrix run，並逐 tick 檢查：

- high-water monotonic、不 rewind；
- active order sequence 已分配且為正；
- active sequence 不超過 allocator high-water；
- active sequence uniqueness；
- fixed-price FIFO／partial fill 的既有測試仍通過。

`OrderSequenceFormalRunTest` 的 `987654 × 10000` 是本 re-audit 補足的 evidence；沒有修改 production sequence owner。

## 12. Hard invariant results

以下結果來自 full test、OrderBook/accounting stress、formal sequence run、actor long-run diagnostics 與 source audit：

- Negative shares：0
- Double settlement：0
- Duplicate active sequence：0
- Direct price mutation in live gameplay outside OrderBook：0
- Duplicate actual Goal owner：0
- Direct Belief → Order/Risk：0
- Duplicate Belief/Tactical/Risk/Goal evaluation：0 in covered actor paths
- Duplicate lifecycle mutation：0 in covered Goal-aware paths
- Price changed without fill：0 in covered production path

## 13. Regression results

- Lao Wang：PASS
- Kevin：PASS
- Black Shark：PASS
- Yongsheng：PASS
- GOAL_SHADOW：PASS
- OBSERVE_ONLY：PASS
- BELIEF_OFF：PASS
- OrderBook/accounting：PASS
- UI/projection regression：PASS

## 14. P2 residual risks

本次列出 10 個 P2 residual items：

1. GameSession snapshot/codec/repository/atomic transaction。
2. OrderBook working queue reconstruction。
3. AccountLedger/UserAccount restore，包括 frozen reservation 與 audit。
4. Goal、Belief、Event、Actor binding adapters。
5. UUID opaque persistence policy。
6. UI command facade 與 immutable projections hardening。
7. reset/restart 與 event/actor local counters policy。
8. plain Random compatibility continuation adapter。
9. UI/logging static singleton lifecycle isolation。
10. TransactionJournal/交易歷史 restore consistency policy。

它們不會在本 phase 被自行修正，也不會阻擋 core foundation freeze；Phase2F.1 必須逐一建立 evidence，且不得改變本報告第 4 節的 ownership。

## 15. Git diff summary

- Production Java：本 phase `0`。
- Test-only evidence：`StockMainAction/src/test/java/StockMainAction/model/OrderSequenceFormalRunTest.java` 包含 `987654 × 10000` formal case；沒有改動 production runtime。
- Documentation：新增本 report、新增 `core-foundation-v1-freeze-manifest.md`，並在 `docs/architecture/gaps.md` 登記 Phase2F.0-R 結論。
- 既有前序 phase 的 dirty／untracked changes 全部保留，未做 destructive cleanup。

## 16. Definition of Done mapping

- P0/P1 audit：PASS，均為 0。
- Required tests/build/static check：PASS。
- Formal run matrix：PASS。
- RNG continuation：PASS。
- Order sequence continuation：PASS。
- Ownership/information boundary：PASS。
- Persistence architecture readiness：READY；feature implementation explicitly deferred。
- Freeze manifest：已建立。
- Rollback/default：維持既有 modes 與 `BELIEF_OFF`。
- Reviewer conclusion：未發現 P0/P1；P2 已列明。

## 17. Final gate

`Phase 2F.0-R = COMPLETE / FREEZE_FOUNDATION`。

下一步只建議 `PHASE_2F1_PERSISTENCE`。本 phase 不自動開始 Phase2F.1、UI、Career、Memory、Relationship、Attention、Career persistence 或其他 actor migration。
