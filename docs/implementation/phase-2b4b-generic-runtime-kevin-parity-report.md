# Phase 2B.4B — Generic Named-Agent Runtime Extraction & Kevin Parity Report

日期：2026-09-12  
分支：`codex/phase2b2-goal-aware-tactical-strategy`  
範圍：`actor.kevin` only  
Phase2C：`NOT_STARTED`

## 1. Executive Result

- Phase2B.4B：**PASS**。
- `NamedAgentRuntime`：已實作並接入 Kevin goal-aware path。
- Kevin parity：通過既有 fixed-seed、determinism、rollback、long-run regression 與完整 Maven suite。
- Intended behavior difference：**NONE**。
- Observed behavior difference：**NONE**；未修改 historical golden。
- Global default：`LEGACY`。
- Phase2B.4C：**READY for later planning only**，本階段沒有接入第二名 actor。

本階段是 production architecture extraction，不是 tuning、global rollout、Black Shark migration 或 Phase2C。

## 2. Scope

本階段只抽取 Kevin 已驗證的 Goal-aware orchestration：

```text
StockMarketModel
  -> KevinGoalCoordinator facade
       -> NamedAgentRuntime
            -> AgentGoalPolicy
            -> AgentTacticalPolicy -> TacticalAssessment
            -> AgentRiskPolicy -> RiskAssessment
            -> GoalAwareRetailExecutionStrategy
            -> ExecutionProposal -> existing OrderIntent / execution path
```

不包含老王、Black Shark Capital、永盛投資、林國雄、Alpha Trading、Belief、Memory、Relationship、Phase2C 或新的 activation campaign。

## 3. Pre-change Baseline

依 Phase2B.4A／既有 freeze records，歷史控制基線為：

- Kevin V1 accepted profile：V2。
- tactical re-check：2 ticks。
- trade cooldown fallback：3 ticks。
- rejection backoff：3 ticks。
- RiskRecovery stable ticks：3。
- max pause：240 ticks。
- Global default：`LEGACY`。
- historical freeze suite：319 tests、0 failures、0 errors、2 skipped。
- Phase2B.4A worktree reference：328 tests、0 failures、0 errors、2 skipped。

本次 post-change full suite 為 349 tests；新增 generic contract coverage 與既有 worktree 測試均納入，要求仍是 failures/errors 為零，而非固定 test count。

## 4. Architecture Implemented

新增／接入的最小 boundary：

- `NamedAgentRuntime`：薄 orchestration owner。
- `AgentRuntimeContext`：immutable、actor-scoped observation boundary。
- `AgentGoalPolicy`：Goal proposal／progress port。
- `AgentTacticalPolicy`：canonical `TacticalAssessment` port。
- `AgentRiskPolicy`：canonical `RiskAssessment` port。
- `RiskAssessment`：immutable risk result。
- `KevinRuntimeSupport`：Kevin-only cadence、diagnostics、trace callback boundary。

Kevin-specific adapter：

- `KevinGoalPolicyAdapter`
- `KevinTacticalPolicyAdapter`
- `KevinRiskPolicyAdapter`

既有 `ExecutionContext` 沒有 rename；既有 `ExecutionStrategy`、`ExecutionProposal`、`OrderIntent` 與 execution pipeline 保留。

## 5. NamedAgentRuntime Responsibility

`NamedAgentRuntime` 只負責：

- 建立一次 actor-scoped runtime context。
- 呼叫 Goal policy、tactical policy、risk policy。
- 組合 Goal lifecycle 與 `ExecutionProposal`。
- 協調 settlement callback 與 settled progress。
- 透過 `Support` 發出 actor-specific diagnostics／cadence hooks。

它不擁有 Trader、Account、Portfolio、OrderBook、price 或 matching operation，也不直接寫入帳務或成交結果。

## 6. AgentRuntimeContext

`AgentRuntimeContext` 是 immutable record，包含：

- `AgentIdentity`。
- public `MarketSnapshot`。
- own `AccountSnapshot`。
- settled holdings，且強制等於 `AccountSnapshot.totalStocks()`。
- own open-order summary。
- public event effect。
- tick 與 aggressive opportunity flag。

constructor 會驗證 snapshot tick、settled holdings 與非負的 open-order summary。它不攜帶 `StockMarketModel`、`OrderBook`、`AccountLedger`、可寫 `UserAccount`、UI component 或其他 actor private state。

目前 Kevin 的舊呼叫鏈只提供 pending buy shares，因此 Kevin adapter 將 pending sell shares 以 0 傳入；context contract 已支援雙向 summary，這是後續 execution observation 擴充的明確 residual risk，不改變本階段 parity。

## 7. AgentGoalPolicy

`AgentGoalPolicy` 提供：

- `propose(AgentRuntimeContext)`。
- `evaluateProgress(AgentGoal, AccountSnapshot)`。
- compatibility-only `riskPauseResolved` hook。

Kevin adapter 將 `LegacyKevinGoalPolicy` 的 proposal 正規化成 generic `GoalProposal`，並保留 personality-sensitive proposal semantics。Goal progress 仍由 `GoalProgressEvaluator` 使用 settled account snapshot 計算，沒有使用 submitted、accepted、pending 或 frozen quantity 假造 progress。

## 8. AgentTacticalPolicy

canonical output 是 `TacticalAssessment`。Kevin path 維持：

```text
BotStrategy -> BotDecision -> LegacyBotDecisionTacticalAdapter -> TacticalAssessment
```

`KevinTacticalPolicyAdapter` 每個 eligible tick 只呼叫一次 legacy source；`NamedAgentRuntime` 只消費 `TacticalAssessment`，不直接 import 或依賴 `BotDecision`。`BotDecision` 仍是 legacy retail tactical DTO，不被升格為 generic domain model。

## 9. AgentRiskPolicy

canonical output 是 immutable `RiskAssessment`，可表達：

- NORMAL、DEFENSIVE、RECOVERING、RESOLVED、FALLBACK。
- risk cause、stable ticks、pause age、stop distance、fallback state。
- bounded defensive `TacticalAssessment`。

`KevinRiskPolicyAdapter` 包裝現有 `RiskRecoveryPolicy`；risk policy 只評估與要求 bounded defensive maintenance，不提交委託、不寫 cash／shares、不反轉 Goal、不因 max pause 自動 resume、不建立 emergency Goal。

## 10. Cadence Ownership

本階段沒有建立 global `AgentCadencePolicy`。Kevin 的 cadence 仍由：

- `KevinCadencePolicy`
- `KevinCadenceProfile`
- `KevinCadenceTrace`
- `KevinRuntimeSupport`

共同負責。V2 的 2／3／3 profile 未改變，也沒有成為 global default。`NamedAgentRuntime` 只透過 generic `Support` 呼叫 cadence gate，不把 cadence state 寫進 generic runtime。

## 11. Execution Boundary

Goal-aware path 的 canonical flow 是：

```text
AgentRuntimeContext
  -> Goal / TacticalAssessment / RiskAssessment
  -> GoalAwareRetailExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent (0..N contract)
  -> existing prepared-intent / Trader / StrategyPipeline
  -> OrderBook
  -> settlement
  -> AccountLedger / UserAccount
```

`NamedAgentRuntime` 不 match、不計算 fill price、不直接提交 order。`ExecutionProposal` 保留 0..N intent cardinality；Kevin 目前通常產生 0..1。

## 12. KevinGoalCoordinator Facade

`KevinGoalCoordinator` 保留 public compatibility API，現在負責：

- 持有 Kevin owner snapshot boundary。
- 組合 Kevin policies、execution strategies 與 `KevinRuntimeSupport`。
- 委派 decision、settlement、cadence、diagnostics callback 至 `NamedAgentRuntime`。
- 保留 `LEGACY`、`PHASE2B_COMPATIBILITY`、`PHASE2B2_GOAL_AWARE`。

它沒有被刪除，也沒有新增第四個 external behavior mode。

## 13. State Ownership

| State | Owner |
|---|---|
| Goal lifecycle | `NamedAgentRuntime` + `AgentGoalPolicy` |
| Tactical source | Kevin `BotStrategy` behind adapter |
| Risk pause / recovery | `RiskRecoveryPolicy` behind `KevinRiskPolicyAdapter` |
| Cadence | `KevinCadencePolicy` / `KevinRuntimeSupport` |
| Execution proposal | `GoalAwareRetailExecutionStrategy` |
| Submitted / accepted / fill | existing execution pipeline |
| Cash / holdings | `AccountLedger` / `UserAccount` |
| Matching / price | `OrderBook` and actual trades |
| Diagnostics | `KevinGoalDiagnostics` behind support boundary |

沒有新增 `runtimeCash`、`runtimeShares`、`runtimePortfolio`、`runtimePrice` 或第二份 open-order truth。

## 14. Information Boundary

Generic runtime 只讀 own snapshot 加 public market／event information。private Goal、Tactical、Risk state 仍只存在 runtime／diagnostics；沒有新增正式 UI projection，沒有把 Kevin private state 暴露到 Career UI。

`KevinRuntimeSupport` 可以讀 runtime evidence 供 diagnostics，但 diagnostics 不反向驅動 Goal、Risk、Random、order 或 price。

## 15. RNG Preservation

本階段沒有新增 `Random`、`ThreadLocalRandom`、`Math.random()` 或 diagnostics RNG。policy construction order、source evaluation order 與 existing market RNG path 未改寫。

既有 V6 seed 42 reproduction 仍為：

```text
trace=05cda0f20a54218c
state=277d5c34fca33bdb
source=1053
```

未因 architecture extraction 修改任何 expected golden。

## 16. WAIT/HOLD Parity

canonical strategy 保持正式分離：

| Situation | Result | Intent |
|---|---|---:|
| BUILD_POSITION + BULLISH | ALLOWED | 0..1 |
| BUILD_POSITION + BEARISH | WAIT | 0 |
| REDUCE_POSITION + BEARISH | ALLOWED | 0..1 |
| REDUCE_POSITION + BULLISH | WAIT | 0 |
| neutral／low confidence／no-op／zero quantity | HOLD | 0 |

WAIT 表示 Goal 有效且 tactical evidence 有意義但方向不適合；HOLD 表示不可執行、低信心、無 proposal 或 no-op。WAIT 不啟動 normal trade cooldown；HOLD 也不產生 intent。

## 17. Goal Lifecycle Parity

Goal 建立、activate、retain、abort、complete 與 history append 仍由 runtime lifecycle coordination 管理。Goal progress 只在 account settlement snapshot 上評估；proposal、accepted order 或 pending quantity 不會直接完成 Goal。

既有 long-run controls 的 Goal history、completed／aborted／paused／resumed、stall／dead 指標均通過，未出現因 extraction 造成的 lifecycle drift。

## 18. RiskPause Parity

Risk precedence 高於 normal Goal direction matrix。Risk episode 行為維持：

- 原 Goal 保持 `PAUSED`。
- paused 期間允許 bounded defensive maintenance。
- stable recovery ticks = 3。
- max pause = 240 ticks；fallback 只留下 `FALLBACK` diagnostics/state。
- 不自動 resume、不 BUILD→REDUCE、不建立 EXIT／FORCED_EXIT／PANIC_SELL Goal。
- risk resolved 且 recovery safe 後才 resume 原 Goal。

既有 canonical pause interval trace 仍只作 diagnostics/test evidence，不是第二份 Goal、Risk 或 accounting truth。

## 19. Cadence Parity

維持：

```text
WAIT
  -> zero intent
  -> no full trade cooldown
  -> bounded tactical re-check
```

以及：

```text
ALLOWED + executable intent + accepted
  -> full trade cooldown
```

existing cadence tests 的 `CADENCE_RECHECK_DELAY`、`TRADE_COOLDOWN`、source evaluation count 與 no duplicate source evaluation controls 均通過。

## 20. OrderIntent Parity

`GoalAwareRetailExecutionStrategy` 的 canonical overload 接收已正規化的 `TacticalAssessment` 與 `RiskAssessment`，不再重新呼叫 stateful tactical source。`ExecutionUrgency`／`ExecutionStyle` 會實際影響 OrderIntent semantics：

- `PASSIVE`：轉成更被動的 LIMIT price offset。
- `AGGRESSIVE`：在流動性足夠時轉成 MARKET。
- `DEFENSIVE`：風險 maintenance 的 defensive intent。
- `DEFERRED`／`URGENT`／`EMERGENCY` 會參與 style／proposal precedence。

因此這些 enum 不是只供 UI 或 diagnostics 顯示。

## 21. Transaction Parity

Named runtime 沒有 transaction writer。accepted、partial、rejected、cancelled 與 committed transaction 仍經既有 Trader／StrategyPipeline／OrderBook 路徑；`KevinRuntimeSupport` 只記錄 attribution evidence。

既有 controls 顯示 transaction fingerprint、market transaction count 與 committed fill sequence 維持 deterministic；沒有第二條 matching path。

## 22. Settlement/Account Parity

`AccountLedger`／`UserAccount` 仍是唯一 writable accounting truth。Named runtime 只讀 `AccountSnapshot`，settlement callback 之後重新取 snapshot 評估 progress。沒有新增 cash／holdings write、portfolio copy 或 fill-price mutation。

full suite 與 fixed-seed controls 的 ending cash、assets、shares、market volume／price invariant 均通過。

## 23. Fingerprint Comparison

本階段重用既有 historical controls，不更新 golden：

| Control | Result |
|---|---|
| Phase2B.3.2D V6 reproduction, seed 42 × 1500 | PASS；trace `05cda0f20a54218c`、state `277d5c34fca33bdb`、source `1053` |
| Phase2B.3.2D determinism, V6 seed 42 | PASS；diagnostics `99da01d35fff4ffd`、transactions `38794192fcd055cf` |
| Phase2B.3.3 determinism, seed 42 goal-aware | PASS；existing fingerprint `e75b038b0220e4d19d158785ef16cdf928e8dff8f04402ab3b93d5bbe84537bd` |
| Phase2B.3.3 state／transaction／lifecycle replay controls | PASS |
| Historical golden updates | NONE |

這些 controls 是 extraction 前後共同的 parity oracle；結果未顯示 orchestration、RNG、Goal、Risk、cadence、execution 或 settlement drift。

## 24. Determinism

既有 deterministic controls 通過：

- V2 seed 42 × 1500：PASS。
- V4 seed 42 × 1500：PASS。
- V2 seed 987654 × 5000：PASS。
- transaction／state／lifecycle／ending replay：PASS。
- V6 historical reproduction：PASS。

本階段沒有另開 tuning campaign；完整 Maven suite 執行的是 repository 既有 regression classes。

## 25. Rollback

三種 external rollback mode 均保留並通過既有 rollback controls：

1. `LEGACY`：global default，其他 Retail 維持舊路徑。
2. `PHASE2B_COMPATIBILITY`：保留 Goal compatibility path。
3. `PHASE2B2_GOAL_AWARE`：Kevin 使用 `NamedAgentRuntime` canonical path。

既有 gate evidence：`candidateToPhase2B2=PASS`、`phase2B2ToCompatibility=PASS`、`compatibilityToLegacy=PASS`、`defaultChange=NO`。

## 26. Hard Invariants

- `OrderBook` 是唯一 matching engine；本階段未新增 bypass。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- Price 只由 actual fills 改變。
- `actor.kevin` stable identity 未改變。
- 沒有新增第二個 Trader、Account 或 Portfolio。
- Goal progress 仍只使用 settled holdings。
- 沒有新增 architecture／diagnostics Random draw。
- 其他 Retail 維持 legacy。
- private Goal／Tactical／Risk state 沒有進正式 UI。
- GoalType 沒有新增；沒有 EXIT／FORCED_EXIT／PANIC_SELL fallback。

## 27. Maven

已執行：

```text
mvn -q -DskipTests compile  -> PASS
mvn -q test                 -> PASS
```

完整 suite 結果：

```text
Tests run: 349, Failures: 0, Errors: 0, Skipped: 2
```

既有 Phase2B.3 support／activation／long-run tests 雖被完整 suite 執行，但本階段沒有新增或啟動正式 4×1500 + 5000 activation campaign；既有 activation gate 輸出仍是 deferred／未啟動語意。

## 28. git diff --check

`git diff --check`：**PASS**。Git 僅輸出既有 LF→CRLF line-ending warnings，沒有 whitespace error。

## 29. Scope Audit

本階段 production implementation 主要新增／修改：

- `model/agent/NamedAgentRuntime.java`
- `model/agent/AgentRuntimeContext.java`
- `model/agent/KevinRuntimeSupport.java`
- `model/agent/KevinGoalCoordinator.java`
- `model/agent/KevinActionabilityTrace.java`
- `model/agent/KevinGoalDiagnostics.java`
- `model/agent/policy/AgentGoalPolicy.java`
- `model/agent/policy/AgentTacticalPolicy.java`
- `model/agent/policy/AgentRiskPolicy.java`
- `model/agent/policy/RiskAssessment.java`
- `model/agent/policy/KevinGoalPolicyAdapter.java`
- `model/agent/policy/KevinTacticalPolicyAdapter.java`
- `model/agent/policy/KevinRiskPolicyAdapter.java`
- `model/strategy/TacticalAssessment.java`
- `model/strategy/ExecutionStrategy.java`
- `model/strategy/ExecutionProposal.java`
- `model/strategy/GoalAwareRetailExecutionStrategy.java`

本階段新增 generic contract tests：

- `model/agent/AgentRuntimeContextTest.java`
- `model/agent/NamedAgentRuntimeContractTest.java`

文件：

- `docs/architecture/generalized-named-agent-runtime-plan.md`：加入 2B.4B implementation result。
- `docs/architecture/migration-plan.md`：標記 Phase2B.4B COMPLETE 並連結本報告。
- `docs/architecture/gaps.md`：同步 Kevin Goal ownership 與 2B.4B current-state gap。
- 本報告。

worktree 在本階段開始前已包含前序 Phase2B／PDCC／UI 與 migration 變更；沒有 revert、clean、reset 或覆寫 unrelated user-owned changes。`StockMarketModel` 的既有 Kevin facade wiring 保留，沒有為本次 extraction 新增第二名 actor 或新 UI private-state projection。

## 30. Remaining Risks

1. `ExecutionContext` 仍是 retail-shaped execution input；這是刻意保留的 compatibility boundary，尚未證明可跨 MainForce、Institutional 或 Market Maker。
2. Kevin context 的 pending sell summary 尚未由舊呼叫鏈提供；目前以 0 傳入，後續若需要雙向 open-order observation 應先補 snapshot contract 與 parity tests。
3. `NamedAgentRuntime` 的 generic seam 尚未由第二名 actor 驗證；不能把 Kevin adapter assumptions 當成所有 named actor 的 domain truth。
4. 既有 long-run metrics 仍可能呈現 regime-sensitive、goal-health REVIEW 或 cooldown-heavy funnel；這些是前序 V1 accepted residual risks，不是本次 extraction 重新 tuning 的理由。
5. diagnostics callback surface 仍偏 Kevin-shaped；Phase2B.4C 前應先確認哪些 evidence 能真正跨 actor，再決定是否抽 generic diagnostic port。

Review Gate 結果：沒有未解決 P0 或 P1 finding；上述項目均為已記錄的 P2／follow-up risk，不阻擋本階段完成。

## 31. Phase2B.4C Readiness

**READY for controlled planning only；NOT STARTED。**

本階段已滿足 compile、full suite、determinism、fingerprint controls、Goal lifecycle、RiskPause、cadence、OrderIntent、transaction、account invariant、rollback 與 hard invariant evidence。下一階段若開始，推薦：

```text
Phase2B.4C — actor.black_shark_capital cross-family proof
```

但本報告不實作 Black Shark，不開始任何其他 actor migration，也不開始 Phase2C。

## Git diff summary

本 worktree 同時包含前序 phases 的 user-owned dirty changes；本階段 diff 的可辨識範圍是上述 runtime／policy／adapter／contract test／architecture report files。最終 `git diff --stat`（只含 tracked diff）為 **15 files changed, 656 insertions(+), 34 deletions(-)**；untracked runtime／test／docs inventory 由 `git status --short` 另行列出。沒有將前序檔案誤宣稱為本階段新行為變更。
