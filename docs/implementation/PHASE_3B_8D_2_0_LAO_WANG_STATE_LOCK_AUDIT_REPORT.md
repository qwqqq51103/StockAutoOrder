# Phase 3B.8D.2.0 — Lao Wang 狀態與鎖序盤點報告

## 結果

**Gate：PASS，允許進入 D.2.1 actor seam。** 目前 production mutation/capture 路徑遵循 model lifecycle 邊界；D.2.1 必須新增單次 actor-owned immutable capture seam，並把 loaded-V1 source guard 接入兩個 V2 request 入口。V2 save/capture gate 維持 fail closed。

## Owner／狀態／mutation／capture matrix

| 狀態 | 唯一 owner 與目前 seam | 主要 mutation／lock | D.2.1 處理 |
|---|---|---|---|
| Session V2 latch | `StockMarketModel.laoWangDepthV2EverEnabled` 與 `LaoWangBeliefRuntime.depthV2EverRequested` 是兩個獨立 latch；model capture 以 OR 判斷。 | `StockMarketModel.setLaoWangBeliefRuntimeMode` 在 `simulationLifecycleLock` 下設定 model latch；`LaoWangRuntime.requestBeliefMode` 也持同一 lock，actor direct request 可只設 actor latch。 | 精確保存兩值，不互相推定；V2 schema 至少一個為 true。 |
| Belief engine／mode／queues | `LaoWangBeliefRuntime` 擁有 active/requested mode、last observation tick、D1 engine state、current/next own-execution queues 與 bounded trace。現有 `captureState()` 只含 V1 view，不含 D1 raw score exact state。 | runtime/engine 方法 synchronized；tick 由 model lifecycle 驅動。mode request 共用 model lifecycle lock。 | 綁入 D1 `ActorBeliefEngine.ContinuationState`；queue 元素與順序完整保存。lastEvidence/latest depth comparator output 須證明純衍生後才排除。 |
| GOAL_SHADOW | 獨立 `LaoWangGoalShadowRuntime`／coordinator/risk owner；`applyBeliefModeAtTick` 僅在 `GOAL_SHADOW` 啟用時切換，mode transition 會 reset。 | 模式於 Lao Wang runtime tick boundary 套用，受 model lifecycle lock 保護。V2 latch 後只允許回退 `BELIEF_OFF`，不能再切到 `GOAL_SHADOW`。 | Fresh V2 與 V2→OFF 可達狀態應為 inactive；capture 驗證 inactive。若發現其他可達 route，停止並 reopen ADR。 |
| Goal-aware runtime | `LaoWangGoalAwareRuntime` 擁有 active/current/terminal Goal、progress、ordered history、pending CREATE、sequence、evaluation/record/risk ticks/cache、RiskRecovery state 及 D1 coordinator state。既有 V1 restore 以 projection 重建 coordinator，會丟失精確窗口/cache。 | runtime methods synchronized；production calls 在 `StockMarketModel.runSimulationTick` 的 lifecycle lock 範圍內。 | 新 DTO 同時保留 Goal runtime state、RiskRecovery snapshot 與 D1 exact coordinator state；先驗證再整批 restore。 |
| Compatibility Goal runtime／handoff | `NamedAgentRuntime` 擁有 current Goal/progress/history/sequence/lastTerminalTick/decision count/goalAwarePath；`LaoWangRuntime.compatibilityGoalHandoffActive` 是獨立旗標。 | runtime methods synchronized；切換與 handoff 由 `LaoWangRuntime` tick-boundary wrapper 執行。V1 projection 將 `lastTerminalTick=-1` 正規為 0。 | 保存原始值與 handoff flag；不得由 mode 推測 handoff，也不得用 V1 正規化值當 exact source。 |
| Goal lifecycle policy | `LaoWangGoalPolicyAdapter` 持有一個被 compatibility 與 Goal-aware 路徑共用的 `LaoWangGoalLifecyclePolicy`。Snapshot 僅保存相對 age/彙總欄位，沒有原始 opposite clocks 與同 tick evaluation cache。 | synchronized policy methods；production evaluation 由同一 Lao Wang tick path 呼叫。 | 保存唯一 shared policy 的 raw clocks、evidence、cooldowns 與必要 cache，不複製成兩份 owner。 |
| Risk recovery | `RiskRecoveryPolicy` 由 Goal-aware runtime 持有，已有 `captureState()`／`restoreState()` 的 `StateSnapshot`（policy config、tracked goal、stable ticks、last tick/evaluation）。GOAL_SHADOW 的另一份 RiskRecovery 在 fresh V2 路徑 inactive。 | synchronized；由 Goal-aware runtime evaluation 包覆。 | 確認 Goal-aware risk snapshot 與 actor DTO 關聯；inactive shadow risk state 驗證初始狀態。 |
| Runtime support／診斷 | `LaoWangRuntimeSupport` 保存 counters、last decision/execution/account/open-order/goal-progress diagnostics；V1 diagnostics projection 已涵蓋這些欄位。 | synchronized；production updates 來自 model tick/交易 route。 | V1 projection 保持原 authority；只在證明非 decision state 且不影響 recapture 後，才排除 extension。 |
| Loaded-session origin | 目前只有 `timeStep == 0` 檢核；V1 restore 不留下「此 session 已載入」來源旗標。 | model setter 與 actor direct request 都能在 tick 0 通過，現況無 V1 origin guard。 | 新增非存檔欄位的 session-origin guard，兩個 request 入口共用；V1 loaded session tick 0 也拒絕 V2。 |

## 一致切面與鎖序

- `GameSessionRuntime.withCurrentSession` 先持 session root lock，再呼叫 `StockMarketModel.withSessionLifecycle`；模型 tick 與 mode request 共用 `simulationLifecycleLock`。
- Model snapshot capture 持 `simulationLifecycleLock`、檢查 quiescent/sticky gate，再依既有順序取得 `orderBookLock`；actor owner 的 synchronized state capture 位於該 model boundary 內。
- `LaoWangRuntime` 建構時收到同一個 `StockMarketModel.simulationLifecycleLock`；其 `requestBeliefMode` 先取得 lifecycle lock，再進 actor/belief monitor。已檢查的 production mutation routes 沒有 actor/owner → lifecycle 的反向鎖序。
- `GameSessionSnapshotService` 現在透過多次子 owner getter 組裝 V1 projection。D.2.1 必須改為一次 `LaoWangRuntime` immutable actor bundle；不能讓多次散讀成為 schema 2 exact authority。
- `StockMarketModel.getLaoWangRuntime()`、`LaoWangRuntime.runtime()`、`beliefRuntime()`、`goalAwareRuntimeForVerification()`、`goalPolicy()` 等 public persistence-facing accessors 會暴露 child owner。已檢查的 in-repo callers 只在 model tick、capture projection 與 detached restore 使用；D.2.1 新 code 必須經 lifecycle-bound actor bundle，若發現 lifecycle lock 外的可達 mutation，停止並重開架構決策。

## V1 projection 與相容性

- `GameSessionSnapshot`／`GameSessionSnapshotValidator`／pre-validator／codec 僅支援 schema 1；pre-validator 明確拒絕 V2 active/requested mode。
- Snapshot V1 會保存 actor Goal/Belief/Risk projection 與 root pending observations；root pending 會排序。這些資料只用既有 V1 canonical semantics 做 cross-check，不能反推 exact Belief score、ordered queues/window、raw policy clocks 或 cached evaluations。
- model setter 與 actor direct request 現在只看 tick 0；需新增 V1 loaded-origin guard，且 direct request 使用相同 model lifecycle lock。

## AC 結果

| AC | 結果 | Evidence |
|---|---|---|
| 1. Owner/state matrix | PASS | 上表涵蓋 latch、Belief、queues、Goal、risk、handoff、policy、support 與 shadow runtime。 |
| 2. Mutation/lock matrix | PASS WITH D.2.1 CONTROL | 已確認 production 路徑 lock 順序；public child accessor 已明列，D.2.1 新 seam 必須在共同 lifecycle cut 下捕捉，並拒絕 lock 外新增 mutation route。 |
| 3. GOAL_SHADOW 可達性 | PASS | V2 可選 tick=0；mode 套用發生在 tick boundary；V2-ever 後只允許 OFF，故不能由 V2→OFF 路徑進入 GOAL_SHADOW。 |
| 4. V1 source guard | GAP CONFIRMED | V1 loaded-origin 目前未記錄；兩個 V2 入口僅以 tick 0 判斷。D.2.1 必須補 guard。 |
| 5. Stop conditions | PASS FOR D.2.1 ENTRY | 未發現 production lock reverse route 或其他 actor；D.2.1 需按本報告限制建立單次 exact bundle。若發現未列 owner、lock-out mutation 或非空 shadow runtime，立即停止並 reopen ADR。 |

## 驗證界線

本 Phase 為唯讀 source/call-site/lock audit，未修改 production code，未執行 Maven、全套測試或 UI。D1 的 6 個定向測試與 Reviewer PASS 以其 Phase report 為準。D.2.1 仍需獨立驗證 actor bundle 的完整性與 atomic restore；schema 2 與 V2 save gate 仍 Pending。
