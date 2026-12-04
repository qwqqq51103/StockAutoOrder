# Phase 3B.3.4A.1 — Simulation-Owned Player-Public Intelligence Journal

日期：2026-09-26  
範圍：Simulation-owned L1/L2 player-public intelligence runtime、bounded transition journal、cursor read contract、query read-only migration。  
狀態：`PASS`

## 1. Executive Result

本階段已將玩家可見的公共市場情報從 query-time evaluation 遷移為 simulation-owned derived runtime state。每個完成的 authoritative simulation tick 在 settlement 完成、public facts 穩定後，由 `GameSessionRuntime` 只產生一次 L1/L2 intelligence snapshot 與 transition records；`FormalTradingQueryFacade` 及相容 adapter 只讀取既有 runtime state，不再執行 evaluator、建立 provider 或累積 history。

正式 runtime flow：

```text
authoritative simulation tick
  → OrderBook / settlement complete
  → GameSessionRuntime.runSimulationTick()
  → SimulationOwnedPublicIntelligenceJournal.produce(model)
  → public fact provider capture
  → L1 public-market evaluation/state transition
  → L1 transition append
  → L2 participant-activity evaluation/state transition
  → L2 transition append
  → immutable query projection
  → next tick
```

本階段未修改 matching、accounting、price、RNG、persistence V1 或任何 NPC private cognition。Phase 3B.3.4 的 presentation/resume 與 Phase 3B.4 均未開始。

## 2. Baseline and Scope

本階段遵循：

- `OrderBook` 是唯一 matching authority。
- `UserAccount / AccountLedger` 是唯一 writable accounting truth。
- `GameSessionRuntime` 是 authoritative live session root。
- public intelligence 是 derived、可重建、非 persistence V1 truth。
- Career/private cognition boundary 不因公共情報 journal 而擴大。

本次實作只涵蓋：

1. simulation-owned L1/L2 runtime ownership。
2. immutable bounded transition journal。
3. cursor、generation、sequence、completeness metadata。
4. fast-forward 後仍可讀取完整保留窗口內的 transition history。
5. query read-only adapter migration。
6. session publish/load 時的新 generation isolation。
7. characterization、cadence independence、boundary 與回歸測試。

## 3. 實際新增與修改類別

### 3.1 新增 production classes

- `PlayerPublicTransitionLayer`
  - 表示 `L1_PUBLIC_MARKET` 與 `L2_PARTICIPANT_ACTIVITY`。
- `PlayerPublicTransitionKind`
  - `ACTIVATED`、`CHANGED`、`EXPIRED`、`REACTIVATED`。
- `PlayerPublicDirection`
  - 公共方向 projection 的 bounded enum。
- `PlayerPublicAttribution`
  - transition 的公共 attribution，不攜帶 private actor truth。
- `PlayerPublicTransitionRecord`
  - immutable typed transition record。
- `PlayerPublicTransitionCursor`
  - `(generation, lastSeenSequence)` read cursor。
- `PlayerPublicTransitionHistoryView`
  - immutable history response，包含 records、head、completeness、droppedCount、sourceTick。
- `SimulationPublicIntelligenceRetentionPolicy`
  - named bounded retention policy；預設上限為 512 records、600 ticks。
- `PublicIntelligenceJournalMetrics`
  - evaluation、candidate、transition、retention、drop、kind-count diagnostics。
- `SimulationOwnedPublicIntelligenceJournal`
  - 唯一 simulation-owned L1/L2 evaluator/state/history owner。

### 3.2 修改 production classes

- `GameSessionRuntime`
  - 在 authoritative tick 完成後呼叫 journal 一次。
  - 暴露 read-only L1/L2/history/cursor/metrics facade。
  - session publish 時建立 next-generation journal；failed load 不替換目前 generation。
- `FormalTradingQueryFacade`
  - 移除 query-local engine/state/history；改為只讀取 `GameSessionRuntime`。
- `PublicMarketIntelligenceRuntime`
  - 保留 deprecated compatibility read adapter；不再擁有 evaluator/provider/state。
- `ParticipantActivityRuntime`
  - 保留 deprecated compatibility read adapter；不再擁有 evaluator/provider/state/history。

### 3.3 修改與新增測試

- `PublicMarketIntelligenceCharacterizationTest`
- `ParticipantActivityCharacterizationTest`
- `ParticipantActivityRuntimeTest`
- `ParticipantActivityDeterminismTest`
- `PublicIntelligenceCadenceImpactCharacterizationTest`
- `PublicMarketIntelligenceRuntimeTest`
- `SimulationOwnedPublicIntelligenceBoundaryTest`

測試將舊 query-time 行為改為 runtime-owned read contract，並新增 ownership、cursor、retention、cadence、fast-forward、generation isolation 及 private-boundary 證據。

## 4. Domain Ownership

`SimulationOwnedPublicIntelligenceJournal` 是唯一正式公共情報 producer/owner。其責任是：

- 於 simulation tick boundary capture public facts。
- 對 L1 與 L2 各執行一次 evaluator。
- 將 immutable public projections 與 transitions 寫入 bounded journal。
- 維護 generation、monotonic sequence、source tick、retention metadata。

`FormalTradingQueryFacade`、`PublicMarketIntelligenceRuntime`、`ParticipantActivityRuntime` 都不再擁有 evaluator、provider、engine state 或 history。它們只做 read adapter 或 compatibility read。

因此：

```text
PUBLIC_INTELLIGENCE_OWNER_COUNT = 1
SECOND_PUBLIC_INTELLIGENCE_OWNER = NONE
```

## 5. Information Boundary

transition record 只保存玩家可見、bounded、immutable 的資訊：

- generation / sequence / source tick
- layer / transition kind
- public direction / strength
- bounded public attribution
- bounded public evidence
- start/end public projection

不得進入 record、query response 或正式 UI 的內容包括：

- private Belief、confidence、Goal、GoalThesis、Memory
- private Strategy、RiskAssessment、OrderIntent
- NPC private portfolio、account truth 或尚未送出的 order
- mutable engine object reference
- future data、debug truth、wall-clock identity 或 random UUID

production code 沒有新增任何 private cognition leak、market/account/order mutation 或 RNG source。

## 6. Transition Journal Contract

### 6.1 Transition semantics

每個 L1/L2 state diff 只產生一筆 typed transition：

- absent → present：`ACTIVATED`
- present → absent：`EXPIRED`
- present 且公共語義改變：`CHANGED`
- expired 後再次出現：`REACTIVATED`
- stable：不產生「still active」紀錄

每 tick 的 append order 固定為 L1 再 L2，並在 layer 內使用穩定的 semantic key ordering。sequence 由 journal 單調配置，不使用 UUID、wall clock 或 RNG。

### 6.2 Exactly-once and re-entry

- `GameSessionRuntime.runSimulationTick()` 在 model authoritative tick 返回後只呼叫 `produce` 一次。
- 同一 tick 的 journal re-entry 不會重複 evaluate 或 append。
- tick regression 以 fail-closed 方式拒絕。
- L1 evaluator、L2 evaluator 與 transition append 都在同一個 simulation-owned seam 完成。
- 未新增 timer、polling、第二 simulation loop 或 query-triggered engine evaluation。

## 7. Cursor、History Completeness 與 Retention

`PlayerPublicTransitionCursor` 的語意是：

```text
(generation, lastSeenSequence)
```

讀取時只返回同 generation 且 `sequence > lastSeenSequence` 的 immutable records。重複使用同 cursor 是 idempotent；generation 不一致時不洩漏舊 session records。

history response 明確提供：

- `records`
- `headCursor`
- `complete`
- `droppedCount`
- `sourceTick`

當 cursor 早於 retention window 時，`complete=false` 並提供 dropped count；呼叫端不會把 bounded truncation 誤認為沒有事件。

Retention 使用 named policy，預設：

| 項目 | 值 |
| --- | ---: |
| max retained records | 512 |
| max retained tick age | 600 ticks |
| identity | generation + monotonic sequence |
| storage | bounded in-memory deque |

Retention 是 derived runtime policy，不是 persistence schema，也不會改變 authoritative market state。

## 8. Fast-forward Observability

fast-forward 不再依賴 query cadence 產生 history。即使期間沒有任何 UI/query read，completed simulation ticks 仍由 journal 產生 transitions；後續 read 會取得 retention window 內的 transitions 與 completeness metadata。

因此本階段原先的 fast-forward observability gap 已解決：

```text
FAST_FORWARD_OBSERVABILITY_GAP = RESOLVED
```

若超出 bounded retention，系統會以 `complete=false` 與 `droppedCount` 明確表達，不聲稱擁有不可得的完整歷史。

## 9. Query Frequency Independence

cadence characterization 使用相同 seed、相同 horizon，分別測試：

- 不讀取 query
- 每 tick 讀取
- 每 10 ticks 讀取
- irregular read cadence

四種方式的 authoritative simulation fingerprint 與 journal fingerprint 相同；query 不會改變 market、account、order、RNG、transition sequence 或 retained records。未讀取不會阻止 journal 產生事件。

## 10. Session Generation / Load 行為

成功 publish 新 session 時：

1. 先建立 detached model 與 next-generation journal。
2. 新 journal 從新 session 的 current tick/symbol 開始。
3. publish boundary 同時替換 current model、generation 與 journal。
4. 舊 generation cursor 不會讀到新 session history。

若 restore、validation 或 detached reconstruction 失敗，現有 live session 與現有 journal 維持不變。public intelligence 為可重建 derived state，不需修改 persistence V1 snapshot、codec、repository 或 atomic restore semantics。

## 11. Invariant Audit

本階段驗證並維持：

- `OrderBook` 仍是唯一 matching engine。
- `UserAccount / AccountLedger` 仍是唯一 writable accounting truth。
- price 仍只能由實際成交改變。
- journal 不會提交 order、trade、settlement、cash 或 shares。
- 不新增第二個 simulation loop 或 Swing timer。
- 不新增 Random、ThreadLocalRandom、Math.random 或 UUID.randomUUID。
- 不新增第二個 public intelligence owner。
- query 不會在 EDT 評估 engine；正式 query 只讀取 immutable runtime projection。
- generation publish 具 session isolation；failed load 不會破壞現有 session。
- private cognition 不會進入 player-public journal。

## 12. Long-run Characterization Evidence

測試執行 seeds/horizons：

```text
42 × 1500
1001 × 1500
20260911 × 1500
987654 × 1500
987654 × 5000
987654 × 10000
```

結果摘要：

| Seed / horizon | L1 eval | L2 eval | retained | dropped | mean tick time |
| --- | ---: | ---: | ---: | ---: | ---: |
| 42 / 1500 | 1500 | 1500 | 512 | 1456 | 1078.9 µs |
| 1001 / 1500 | 1500 | 1500 | 512 | 1394 | 1012.6 µs |
| 20260911 / 1500 | 1500 | 1500 | 512 | 1430 | 1023.3 µs |
| 987654 / 1500 | 1500 | 1500 | 512 | 1328 | 1061.5 µs |
| 987654 / 5000 | 5000 | 5000 | 512 | 5147 | 951.2 µs |
| 987654 / 10000 | 10000 | 10000 | 512 | 12351 | 1003.9 µs |

所有 long-run 都符合：

- L1 evaluations = horizon。
- L2 evaluations = horizon。
- retained records 不超過 512。
- history state bounded；未出現 unbounded retention。
- sequence/generation identity deterministic。

上述數據是 characterization，不是 profit、ROI、performance 或 gameplay balance gate。

## 13. Test Evidence

### 13.1 Targeted suites

完成的 intelligence/ownership targeted suite：

```text
18 tests / 0 failures / 0 errors / 0 skipped
```

涵蓋：

- runtime-owned read behavior
- deterministic L1/L2 characterization
- query boundary audit
- cadence independence
- fast-forward retention
- cursor idempotence/completeness
- generation isolation
- no second owner / no evaluator in query path

另完成 Swing production layout targeted suite：

```text
5 tests / 0 failures / 0 errors
```

該 suite 是為了排除 clean compile 後既有 UI bytecode 測試環境問題，未修改 UI domain semantics。

### 13.2 Full Maven regression

```text
mvn -q test
Tests run: 691, Failures: 0, Errors: 0, Skipped: 4
```

## 14. Intentional Behavior Differences

下列差異是本階段刻意導入且符合 scope：

- public transition history 不再因 query 頻率而不同。
- fast-forward 後仍可讀取 bounded public transitions。
- query 不再觸發 L1/L2 evaluation。
- history 會在超過 retention window 時回報 incomplete/dropped metadata。
- successful load 會開始新的 journal generation，不延續舊 session 的 public transition identity。

這些都是 ownership/observability contract 差異，不是 market gameplay semantics 改變。

## 15. Remaining Risks

- 本階段尚未把 presentation/UI rendering 接到 transition journal；該工作留在既定的 Phase 3B.3.4 resume 範圍。
- 512 records / 600 ticks 是 named、可調 retention policy，不是永久 balance 決策；後續若要調整需以容量與玩家閱讀窗口證據為依據。
- bounded history 超窗後只能提供 completeness metadata，不能回復已丟棄的 records。
- compatibility adapters 仍保留 deprecated surface，後續清理需另立 scope，不在本階段刪除。

以上均為後續可控工作或既定邊界，沒有未解決 P0/P1 implementation defect。

## 16. Definition of Done 對照

| Gate | 結果 |
| --- | --- |
| simulation-owned L1 | PASS |
| simulation-owned L2 | PASS |
| query read-only | PASS |
| exactly-once tick production | PASS |
| deterministic identity | PASS |
| bounded retention | PASS |
| cursor/idempotence/completeness | PASS |
| fast-forward observability | PASS |
| load generation isolation | PASS |
| private cognition boundary | PASS |
| no market/account/RNG side effect | PASS |
| Maven regression | PASS |

## 17. Final Decision Fields

```text
PHASE_3B_3_4A_1 = PASS
SIMULATION_OWNED_L1 = YES
SIMULATION_OWNED_L2 = YES
QUERY_OWNED_L1_EVALUATION = NONE
QUERY_OWNED_L2_EVALUATION = NONE
PUBLIC_INTELLIGENCE_OWNER_COUNT = 1
SECOND_PUBLIC_INTELLIGENCE_OWNER = NONE
QUERY_FREQUENCY_INDEPENDENCE = PASS
FAST_FORWARD_OBSERVABILITY_GAP = RESOLVED
JOURNAL = PASS
CURSOR_CONTRACT = PASS
HISTORY_COMPLETENESS_METADATA = PASS
DETERMINISTIC_IDENTITY = PASS
BOUNDED_RETENTION = PASS
PRIVATE_COGNITION_LEAK = 0
AUTHORITATIVE_MARKET_SIDE_EFFECT = NONE
RNG_SIDE_EFFECT = NONE
SECOND_SIMULATION_LOOP = NONE
SECOND_TIMER = NONE
PERSISTENCE_CLASSIFICATION = DERIVED_REBUILDABLE
PERSISTENCE_REOPEN_REQUIRED = NO
FOUNDATION_REOPEN_REQUIRED = NO
P0 = 0
P1 = 0
P2 = 0
READY_TO_RESUME_PHASE_3B_3_4 = YES
READY_FOR_PHASE_3B_4 = NO
```

## 18. Stop Boundary

Phase 3B.3.4A.1 已完成 implementation correctness、ownership migration、journal contract、tests 與 report。依指示本次停止於 infrastructure/report boundary；不自動 resume Phase 3B.3.4 presentation、不開始 Phase 3B.4，也不新增其他玩法、NPC cognition、Memory、Relationship 或 UI 功能。
