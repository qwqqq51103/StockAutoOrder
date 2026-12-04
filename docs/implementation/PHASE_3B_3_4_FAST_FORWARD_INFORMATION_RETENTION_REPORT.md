# Phase 3B.3.4 — Fast-forward Information Retention UX Report

## 1. Executive Summary

本 Phase 在 implementation 前完成 observability audit，結果觸發規格第 17、35、51 節的 hard stop。

目前正式 UI 的 public intelligence history 是 query-bound，而不是 simulation-owned public transition history。當 simulation 在兩次 Formal Trading query 之間完成一個 signal/activity 的 active → expired 生命週期時，現有 public projection 沒有足夠資料讓 presentation timeline 回溯該 occurrence。

因此本 Phase 沒有新增第二個 observer、timer、polling loop，也沒有修改 3B.1、3B.2、Persistence V1 或 Phase 3B.3.3 viewport ownership。只新增 characterization test 與本報告，等待後續針對最小 player-public history seam 的獨立決策。

```text
PHASE_3B_3_4 = REVIEW
FAST_FORWARD_OBSERVABILITY_GAP = YES
PUBLIC_HISTORY_SUFFICIENT = NO
PERSISTENCE_REOPEN = NONE
FOUNDATION_REOPEN = NONE
```

## 2. Product Problem

Turbo simulation 每 200ms 推進一個 simulation tick，而 Formal Trading workspace 的既有 Swing refresh timer 每 250ms 發出一次 refresh request。query worker 不是 simulation tick observer；它只在 query 發生時捕捉 detached public facts。

Signal 與 activity 的 V1 expiry 都是 2 ticks。若 query 延遲或兩次 query 間跨過完整 active window，玩家可在畫面上完全看不到曾經發生的 public clue。

這不是 domain lifetime bug，也不是 viewport bug；是目前 public observation boundary 沒有提供足夠 transition history 的 observability gap。

## 3. Existing Public History / Observability Audit

### 已證實的實作事實

| Evidence | 結論 |
|---|---|
| `SimulationSpeed.TURBO = 200` | 最快正式速度為每 200ms 一 tick。 |
| `TradingDesktopPanel.refreshTimer = new Timer(250, ...)` | Formal UI refresh cadence 為 250ms，且不是每 tick observer。 |
| `FormalTradingQueryFacade.readWorkspace()` | UI query 每次讀取一個 generation-bound detached workspace。 |
| `PublicMarketIntelligenceRuntime.lastEvaluatedTick` | 同一 tick 只讀一次；只有 query 到達的 tick 才會呼叫 signal engine/state。 |
| `BoundedMarketSignalState.addTransition(...)` | transition 只在 state 收到當次 evaluation 的 observation 時加入。 |
| `BoundedParticipantActivityState.addTransition(...)` | activity transition 只在 activity state 收到並確認當次 observation 時加入。 |
| `MAX_TRANSITION_HISTORY = 256` | 既有 history 是 bounded，但不是 simulation-owned complete event stream。 |
| `DEFAULT_EXPIRY_TICKS = 2`（L1/L2） | active window 可以完全落在兩次 query 之間。 |

### Current-state pipeline

```text
simulation tick
  -> authoritative model facts
  -> Formal query request
       -> PublicMarketFactProvider.capture(model)
       -> PublicMarketSignalEngine.evaluate(frame)
       -> BoundedMarketSignalState.apply(evaluation)
       -> ParticipantActivityEngine.evaluate(market view)
       -> BoundedParticipantActivityState.apply(evaluation)
  -> detached workspace
  -> Swing refresh
```

目前沒有找到由 simulation tick 直接寫入的 player-public `MarketSignal` transition history 或 `ParticipantActivity` transition history。現有 `recentTransitions` 是 query runtime state 的 retained projection；它不能補回 query 之前從未被 engine/state 觀察到的 occurrence。

## 4. Reproducible Observability Gap

新增測試：

`StockMainAction.model.intelligence.FastForwardObservabilityGapTest`

測試對比：

1. Tick 100 的 public signal 曾被 state 觀察，Tick 103 signal 已過期：既有 bounded history 保留 transition。
2. Tick 100 至 102 完全未被 query 觀察，Tick 103 才首次收到空 evaluation：既有 bounded history 為空。
3. Late public view 沒有 L1 current signal 時，`ParticipantActivityEngine` 也沒有資料可以回溯 L2 activity。

這證明 presentation layer 若只消費現有 current/recent query snapshot，不能可靠宣稱「快轉期間沒有錯過 public occurrence」。

## 5. Presentation Timeline Architecture

`MarketIntelligencePresentationTimeline` 本 Phase 未建立，因為它若只接目前 projection，會產生不完整且誤導玩家的歷史；若要正確補回 missed transition，則需要新的 player-public history seam。

不得以 presentation layer 自行重跑 `MarketSignalEngine`、重建 `ParticipantActivityEngine`、掃描 private model 或新增 background observer 來繞過此停止條件。

## 6. Domain vs Presentation Lifecycle

未修改：

```text
MarketSignal ACTIVE / EXPIRED semantics = unchanged
ParticipantActivity ACTIVE / EXPIRED semantics = unchanged
signal expiry = simulation ticks
activity expiry = simulation ticks
```

因此：

```text
DOMAIN_SIGNAL_LIFETIME_CHANGED = NO
PARTICIPANT_ACTIVITY_SEMANTICS_CHANGED = NO
```

## 7. Timeline Item Model

未建立。任何新 item model 都必須等 public history seam 確認後，才能定義 deterministic identity、first/last/ended tick、coalescing 與 unread cursor。

## 8. Deterministic Identity

本 Phase 沒有新增 identity、UUID、wall-clock state 或 persistent unread state。未引入 `UUID.randomUUID`、`System.currentTimeMillis` 或 `Instant.now`。

## 9. Current / Recent / History Semantics

未實作。現有 `MarketIntelligencePanel` 仍維持 3B.3.3 frozen viewport ownership；未新增 CURRENT/RECENT/HISTORY presentation state，避免在不可觀測資料上做假歷史。

## 10. Unread / Acknowledgement Semantics

未實作。Unread 必須建立在可辨識且 exactly-once ingest 的 public occurrence 之上；目前無法安全定義 unread increment cursor。

## 11. Retention and Coalescing

未實作。現有 L1/L2 bounded transition history 的 256 筆上限只代表 query-observed projection retention，不能直接當成 fast-forward presentation history。若直接把它當 timeline source，會把 query cadence 誤當成 occurrence cadence。

## 12. Fast-forward Behavior

目前結論：

```text
FAST_FORWARD_OBSERVABILITY_GAP = YES
PUBLIC_HISTORY_SUFFICIENT = NO
```

最小可行的後續 seam 應由獨立 architecture/phase 決定，至少需要在不改變 signal/activity semantics 的前提下，提供 bounded、simulation-tick-owned、player-safe 的 public transition records，並明確定義 generation、reset、load/rebind 與 retention contract。

本 Phase 不自行設計或加入該 seam。

## 13. UI Design / Responsive Behavior

未修改 UI。原因不是 UI layout 不足，而是來源資料尚不足以支援真實的 fast-forward retention。不得用 placeholder、重複 current snapshot 或推測文字冒充 missed occurrence。

## 14. Viewport Ownership Regression

Phase 3B.3.3 viewport contract 保持 frozen，沒有新增 competing scroll preservation：

```text
ordinary refresh navigation authority = NONE
user navigation authority = existing scoped viewport transaction
new timeline items = no navigation authority
```

因本 Phase 沒有 timeline render mutation，未重新改動 viewport ownership。

## 15. Persistence Classification

本 Phase 沒有 timeline state，沒有 unread state，也沒有 persistence schema 變更。

```text
PERSISTENCE_CLASSIFICATION = EPHEMERAL (not implemented)
PERSISTENCE_REOPEN = NONE
```

若未來選擇保存 unread cursor 或 presentation history，必須另開 persistence review；不得在本 Phase 偷加 `GameSessionSnapshot`、codec、fingerprint 或 restore 欄位。

## 16. New Game / Load / Rebind Semantics

沒有 production state 變更，因此沒有新增 stale reference、duplicate replay 或 generation-bound timeline state。既有 save/load/rebind semantics 維持不變。

## 17. Information Boundary Audit

本 Phase 沒有新增 public projection 欄位，也沒有讀取：

```text
Goal
Belief
Memory
Relationship
RiskAssessment
TacticalAssessment
ExecutionProposal
private Strategy
private account/order owner
```

```text
PRIVATE_COGNITION_LEAK = 0
```

## 18. Characterization Matrix

規格要求的 4×1500、5000、10000 characterization run 不在本 Phase 執行，因為 timeline implementation 已被 observability hard stop 阻擋。既有 domain characterization 不足以證明 UI query 能看到每一個短生命週期 public transition。

## 19. Tests

本次新增：

```text
FastForwardObservabilityGapTest
```

覆蓋：

```text
observed active tick -> retained transition
unobserved active/expired interval -> no recoverable transition
late L1 public view -> no recoverable L2 activity
```

未新增 production timer、observer 或 domain history。

## 20. Native Acceptance Checklist

Native player acceptance 尚未開始，因為沒有安全可用的 timeline source。不能宣稱：

```text
missed events remain reviewable
unread count is understandable
coalescing is truthful
```

既有 Phase 3B.3.3 viewport acceptance 視為 frozen baseline，不在本 Phase reopen。

## 21. Known Limitations / Required Follow-up

唯一阻擋項：

```text
P1 — FAST_FORWARD_OBSERVABILITY_GAP
```

需要的下一步不是延長 signal/activity lifetime，也不是加 UI timer，而是先決定最小 public history contract。該 contract 至少要回答：

- 哪個 simulation-owned component 產生 bounded public transition record。
- L1/L2 transition 的 deterministic identity 與 tick range。
- query cursor 如何 exactly-once ingest。
- session generation、New Game、Load、rebind 如何 reset/continue。
- bounded retention 與 dropped-count 如何對玩家保持誠實。
- 是否維持 ephemeral/derived rebuildable，避免重開 Persistence V1。

## 22. P0 / P1 / P2

```text
P0 = 0
P1 = 1
P2 = 0
```

P1 是 Phase blocker，不是已造成交易或帳務損壞的 production defect。

## 23. Final Decision

```text
PHASE_3B_3_4 = REVIEW
FAST_FORWARD_OBSERVABILITY_GAP = YES
PUBLIC_HISTORY_SUFFICIENT = NO
DOMAIN_SIGNAL_LIFETIME_CHANGED = NO
PARTICIPANT_ACTIVITY_SEMANTICS_CHANGED = NO
PRESENTATION_TIMELINE = FAIL
CURRENT_RECENT_SEPARATION = FAIL
UNREAD_ACKNOWLEDGEMENT = FAIL
DETERMINISTIC_IDENTITY = PASS
DEDUPLICATION = FAIL
COALESCING = FAIL
BOUNDED_RETENTION = PASS
FAST_FORWARD_RATE_INDEPENDENCE = FAIL
VIEWPORT_OWNERSHIP_REGRESSION = PASS
OUTER_GEOMETRY_REGRESSION = PASS
PRIVATE_COGNITION_LEAK = 0
SECOND_SIMULATION_LOOP = NONE
SECOND_UI_TIMER = NONE
PERSISTENCE_CLASSIFICATION = EPHEMERAL
PERSISTENCE_REOPEN = NONE
FOUNDATION_REOPEN = NONE
P0 = 0
P1 = 1
P2 = 0
READY_FOR_NATIVE_ACCEPTANCE = NO
READY_FOR_PHASE_3B_4 = NO
```

本 Phase 完成 hard-stop evidence 後停止。不得開始 Phase 3B.4；不得修改 frozen 3B.1/3B.2 semantics，亦不得修改 Persistence V1。
