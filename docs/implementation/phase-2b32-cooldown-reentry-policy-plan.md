# Phase 2B.3.2 — Kevin Cooldown & Goal-aware Re-entry Policy Plan

> 文件性質：Gameplay Policy Design / Controlled Tuning Plan
>
> 本文件只完成現況稽核、語意判定、政策設計與下一階段實作 gate；本階段不修改 production behavior、不修改 cooldown ticks、confidence/event thresholds、WAIT semantics、Goal timeout auto-execution、預設模式，也不啟動 Phase2C。
>
> 稽核日期：2026-09-11
>
> 稽核分支：`codex/phase2b2-goal-aware-tactical-strategy`

## 1. Executive Result

本階段判定為 **Planning PASS**。Phase2B.3.1 已證明 Kevin 在 goal-aware path 中有明確的 tactical actionability 與 re-entry tail，主要症狀不是撮合、帳務或價格真值錯誤，而是兩套 cadence 語意在不同 domain layer 交疊：legacy source strategy 把「產生 directional source decision」當成 cooldown 消耗點；Goal-aware strategy 隨後才依 Goal 將該 decision 轉成 `WAIT`，造成下一個 cycle 先被 source cooldown 轉成 `HOLD/COOLDOWN`。

本文件的政策結論如下：

- 建議採用 **Option C — Split Re-evaluation / Trade Cooldown**。
- 將「交易節流」與「Goal-aware tactical re-evaluation 節流」拆成兩種狀態。
- `WAIT` 不應消耗 normal full trade cooldown；它只建立 bounded tactical re-check cadence。
- full trade cooldown 的候選消耗點應是 **可執行 OrderIntent 已被接受/提交**，而不是 source decision、proposal 建立或 `WAIT`。
- risk episode 的 recovery cadence 仍由 `RiskRecoveryPolicy` 擁有，不混入 normal Goal re-entry cooldown。
- 新 cadence policy 應由 Kevin agent/coordinator 邊界擁有，建議名稱為 `KevinCadencePolicy`；`AdaptiveBotStrategy` 只保留 market view 與 source-level legacy 行為，並提供 Kevin-only 的受控 commit seam。
- 本階段不指定新的數值 threshold。下一階段可實作 candidate seam，但正式啟用前仍須通過 deterministic replay、A/B、overtrading guardrail、OrderBook/Account invariant 與 Kevin-only isolation。

Q1–Q10 直接回答：

| 問題 | 結論 |
|---|---|
| Q1 冷卻由誰擁有 | `AdaptiveBotStrategy` 的 `cooldownUntilTick`；Kevin 實際經 `RegimeAwareBotStrategy` delegate 使用。 |
| Q2 何時 trigger | source `AdaptiveBotStrategy` 在 `SmartOrderPlanner.build(...)` 產生非 `HOLD` 的 `BotDecision` 後，於 source layer 寫入 absolute deadline。 |
| Q3 為何 WAIT 後變 COOLDOWN | cycle N 的 directional source decision 先消耗 legacy cooldown，Goal-aware layer 才把它轉為 `WAIT`；cycle N+1 source 在 deadline 前回傳 `HOLD/COOLDOWN`。 |
| Q4 root cause | **LEGACY_SEMANTIC_MISMATCH**；不是 account/order correctness bug。 |
| Q5 目前角色 | **MIXED**，主要是 `DECISION_THROTTLE + TRADE_THROTTLE`；不是 `SIGNAL_THROTTLE`，也不是 fill-only cooldown。 |
| Q6 建議選項 | **Option C**。 |
| Q7 policy owner | Kevin-only 的 `KevinCadencePolicy`，由 `KevinGoalCoordinator` 在 agent/orchestration boundary 呼叫。 |
| Q8 anti-spam/re-evaluation | 每 tick 最多一次 source evaluation、minimum re-check interval、同一 tactical fingerprint suppression、accepted order full trade cooldown、open-order guard；不得由 `WAIT` 強迫下單。 |
| Q9 是否像 opportunity budget 被消耗 | 目前沒有名為 `opportunityConsumed` 的欄位；但 source non-HOLD 即寫入 cooldown，效果上等同「在尚未形成 executable intent 前消耗了一次 cadence budget」。這是 semantic ownership 問題。 |
| Q10 是否可進入下一階段 | **YES，但只代表可進入受控的 Phase2B.3.2B implementation gate**；不是本階段直接修改或正式 activation。 |

Phase2B.3.1 的證據也應保留在後續驗證的 baseline：soak 中 `COOLDOWN` 佔 actionability HOLD 的 2306/2978（77.4345%），formal run 為 1935/2937（65.8836%）；WAIT 成功 re-entry 的 latency average 13.589286、p50 12、p95 33、max 39。這些數據是政策設計基線，不是本階段要直接調成的 KPI 或 threshold。

## 2. Scope / Non-goals

### Scope

- 稽核所有可能被稱為 cooldown、recovery、open-order、event suppression 或 re-evaluation gate 的 production state。
- 明確區分 source signal、tactical assessment、Goal-aware proposal、OrderIntent、order acceptance、fill 與 risk recovery 的 ownership。
- 設計 `WAIT`、`HOLD`、normal trade cooldown、tactical re-check、risk recovery 的可驗證語意。
- 評估 Option A/B/C/D，提出可供企劃與工程 sign-off 的推薦方案。
- 定義 Kevin-only controlled A/B experiment、metrics、guardrails、rollback 與下一個 implementation phase 的 Definition of Done。
- 規劃 Phase2B.3 所需的 canonical pause interval 與 cadence trace 增補方向，但不執行正式 4×1500 + 5000 activation validation。

### Non-goals

- 不修改目前任何 cooldown tick、`minTradeWaitTicks`、`maxCooldownTicks`、`recoveryTicks`、confidence threshold、event threshold 或 activity 設定。
- 不重新定義既有 Phase2B.2 `WAIT` / `HOLD` semantics。
- 不讓 Goal timeout 自動 execute、auto resume、BUILD→REDUCE，亦不新增 `EXIT`、`FORCED_EXIT`、`PANIC_SELL` 等 GoalType。
- 不新增因單一 tactical signal 建立的 Goal。
- 不改變 legacy retail 或 Phase2B compatibility 的 production behavior。
- 不開始林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading、Phase2C、Belief、Memory、Relationship。
- 不把 cadence state 提升成正式 UI state，也不把它變成新的公開 gameplay entity。

## 3. Existing Cooldown Ownership Audit

以下是目前 production path 的完整 ownership audit。`Order required` 與 `Fill required` 特別列出，是因為目前 source cooldown 的核心問題正是兩者都不需要。

| Mechanism | Owner / state | Trigger | Duration / release | Blocks | Order required | Fill required | WAIT / HOLD 可否觸發 | Risk action 可否觸發 |
|---|---|---|---|---|---:|---:|---|---|
| Source decision cooldown | `AdaptiveBotStrategy.cooldownUntilTick` | `SmartOrderPlanner.build(...)` 後只要 source `BotDecision.action()!=HOLD`，即寫入 absolute tick deadline。 | 預設由 `minTradeWaitTicks`、波動 base、drawdown-derived loss units、`maxCooldownTicks` 算出；event active 時再依 event activity 調整；tick 到 deadline release，沒有 decrement loop。 | source final risk/opportunity/planner stage；也被 `canTakeOpportunity(...)` 讀取。 | 否 | 否 | `WAIT` 本身不寫入；但 WAIT 之前的 directional source decision 可間接觸發。source `HOLD` 不新增 cooldown。 | source 產生非 HOLD 的 risk/defensive decision 時可以；`RiskRecoveryPolicy.defensiveDecision(...)` 本身不改這個欄位。 |
| Risk pause / recovery gate | `AdaptiveBotStrategy.riskPauseStarted` + `RetailActivityConfig.recoveryTicks` | drawdown ≥ 0.12 開始 risk pause。 | 當 exposure 為 0 且 open orders 為 0，等待 recovery ticks；完成後 reset，並將 `cooldownUntilTick` 設為 current tick，代表不再增加 future source cooldown。 | source strategy。 | 否，但 release 條件看 open orders | 否 | `WAIT` / `HOLD` 不新增；風控狀態與 exposure 觸發。 | 是，risk episode 可維持或開始。 |
| Opportunity eligibility gate | `AdaptiveBotStrategy.canTakeOpportunity(...)` | 每 tick 的 `StockMarketModel.selectAggressiveOpportunityBots(...)` 讀取 eligibility；包含 source cooldown、event、spread、depth、open order、position ratio、drawdown 等。 | 無獨立 persistent cooldown；由 eligibility 條件變化 release。 | 是否被選入 aggressive opportunity batch。 | 否 | 否 | 不由 WAIT/HOLD 寫入或消耗；會讀到 source cooldown。 | risk/open-order/market conditions 可使其 false。 |
| Own order maintenance | `RetailInvestorAI.botOrderTicks`、`maintainBotOrders(...)` | `StockMarketModel.runSimulationTick()` 每 tick 呼叫。 | 依 `orderLifetimeTicks` / order age cancel outdated orders；目前 default lifetime 30 ticks。 | stale own limit order 是否繼續存在。 | 是，必須有 tracked order | 否 | WAIT/HOLD 不觸發；只是持續維護 existing orders。 | 不直接觸發。 |
| Execution open-order gate | `RetailInvestorAI.prepareBotExecution(...)` | Kevin 準備執行時檢查；open orders 達門檻時 refresh/cancel 並拒絕本輪準備。 | 隨 order state 改變；無獨立 cooldown deadline。 | 是否能把 prepared intent 送進 execution pipeline。 | 是，門檻依 open order count | 否 | WAIT/HOLD 發生在這個 gate 之後；不觸發。 | 不直接觸發。 |
| Legacy direct-path cooldown | `RetailInvestorAI.cooldownSteps`、`lastTradeStep`、`consecutiveLosses` | legacy `makeDecision(...)` 的 `tickCooldown()` 與 realized PnL/loss path。 | decrement / minimum trade wait / loss cooldown；但目前 `StockMarketModel` 主 tick 不呼叫此 direct method。 | legacy direct BotDecision。 | 通常不一定 | loss path 依 realized PnL，故通常需要交易結果 | 現行 Kevin goal-aware path 不觸發；legacy direct path 也沒有 Goal WAIT 語意。 | realized loss 可以觸發。 |
| Signal history | `BotSignalEngine` 的 price deque、EMA、ATR、imbalance、previous close | 每次 source `decide(...)` 的 `signals.update(...)`。 | 隨新 snapshot 更新；不是 cooldown。 | 影響後續 score/regime，不直接 block。 | 否 | 否 | WAIT/HOLD 之前若 source 被呼叫，仍可能更新；不能當作 re-entry dedup。 | risk action 不直接改。 |
| Risk planning gates | `BotRiskManager` 的 position/open-order/drawdown/stop/resource checks | 每次 source decision 的 risk planning。 | 隨 exposure、price、risk state 改變；無 persistent cooldownUntil。 | source BUY/SELL/hold decision。 | 否 | 否 | source HOLD 可能是 risk gate 結果，但不新增 source cooldown。 | 是，可能回傳 risk disposition。 |
| Order execution semantics | `SmartOrderPlanner` 的 urgency/style 與 order type mapping | source decision 建立時依 confidence、flow、spread、volatility、liquidity、opportunity 決定。 | 單次 proposal；沒有 cadence state。 | MARKET/FOK/LIMIT、offset、aggressive/passive execution。 | 否 | 否 | WAIT 不應由 planner 產生 executable intent；HOLD 為 no-op。 | risk disposition 可以影響 defensive execution。 |
| Goal risk episode | `RiskRecoveryPolicy` + `KevinGoalCoordinator` 的 pause/recovery state | risk override 或 goal pause 後評估 stop breach、exposure、open orders、stable ticks。 | default stable ticks 3；max pause ticks 240；fallback 只產生 diagnostics/defensive maintenance，不 auto resume。 | Goal 是否保持 PAUSED、是否可恢復；不是 normal trade cooldown。 | defensive action 視 proposal 而定 | 否，recovery 以 exposure/order state/hysteresis/stable ticks 判斷 | WAIT/HOLD 不應改變 pause lifecycle。 | 是，risk override 會啟動/維持。 |

### Ownership verdict

目前存在三種不同類型的節流：

1. `AdaptiveBotStrategy.cooldownUntilTick`：source-level、decision-level、部分 trade-level 的混合狀態。
2. `RetailInvestorAI.cooldownSteps`：舊 direct path 的 trade/loss cooldown，並非目前 Kevin 主 tick 的觀測來源。
3. `RiskRecoveryPolicy`：Goal risk episode 的 pause/recovery state。

沒有一個專責的 Kevin Goal-aware re-entry policy，也沒有一個明確記錄「WAIT 只需要 tactical re-evaluation，而非 trade cooldown」的 state owner。這正是 Phase2B.3.2 要補上的 policy gap。

## 4. Trigger / Consume / Reset Lifecycle

### Current lifecycle

```text
StockMarketModel tick N
  -> Kevin source RegimeAwareBotStrategy
     -> AdaptiveBotStrategy.decide(snapshot, aggressiveOpportunity)
        -> update signal history / choose arm / update reference
        -> risk / event / opportunity planning
        -> SmartOrderPlanner.build(...)
        -> source decision = BUY or SELL
        -> cooldownUntilTick = N + computedWait   [此處已消耗]
  -> GoalAwareRetailExecutionStrategy
     -> TacticalAssessment = directional source decision
     -> Goal direction incompatible
     -> proposal disposition = WAIT
     -> no OrderIntent / no submit / no accepted order / no fill

StockMarketModel tick N+1
  -> source decide again
     -> signal history may update first
     -> tick < cooldownUntilTick
     -> source BotDecision = HOLD("風控冷卻，剩餘 ... ticks")
  -> GoalAware adapter
     -> tactical actionable = false
     -> proposal disposition = HOLD / NO_ACTIONABLE_TACTICAL
```

### Trigger / consume / reset table

| Lifecycle point | Current behavior | 是否等同交易已發生 |
|---|---|---:|
| Source BUY/SELL decision built | 寫入 `cooldownUntilTick`。 | 否 |
| Goal-aware maps opposite direction to WAIT | 沒有新增 cooldown mutation；也沒有 order intent。 | 否 |
| `OrderIntent` created | 只在 compatible actionable path 產生；source cooldown 已可能早就存在。 | 否 |
| `RetailInvestorAI.executePreparedIntent(...)` accepted | 追蹤 limit order，但不改 `AdaptiveBotStrategy.cooldownUntilTick`。 | 是 execution-side state change，但不是 current source cooldown trigger。 |
| OrderBook match / fill | 由 `OrderBook.processOrders(...)` 發生，更新 AccountLedger/settled state；current source cooldown 不以 fill 為必要條件。 | 是 |
| Tick reaches deadline | `tick < deadline` gate 不再成立；沒有 decrement/reset callback。 | 不代表交易發生 |
| New source non-HOLD after release | 重新計算並覆寫新的 absolute deadline。 | 否，仍可能只是後續 source decision |
| Risk recovery completes | `riskPauseStarted` reset，並將 cooldown deadline 設為 current tick。 | 不代表新交易發生 |

目前的 cooldown 是 **absolute deadline**，不是倒數 state；每次 source call 仍會先更新 signal/arm/reference 等 state，再檢查 deadline。因此它不是完整的 signal freeze，也不是 fill-confirmed trade throttle。

## 5. WAIT → COOLDOWN Root Cause

### One-sentence root cause

`AdaptiveBotStrategy` 在 Goal-aware layer 尚未判定 Goal compatibility 前，就把 source directional decision 計入 legacy cooldown；該 decision 隨後被 `GoalAwareRetailExecutionStrategy` 正確轉成 `WAIT`，但下一個 cycle 的 source 仍看到未到期 deadline 而回傳 `HOLD/COOLDOWN`。

### Root-cause chain

1. Kevin 使用 `RegimeAwareBotStrategy`，其 source decision delegate 最終進入 `AdaptiveBotStrategy.decide(...)`。
2. `AdaptiveBotStrategy` 在 `SmartOrderPlanner.build(...)` 回傳非 `HOLD` 後立即寫入 `cooldownUntilTick`。
3. 這個 trigger 不知道該 directional decision 最終會被 Goal-aware layer 判成 `ALLOWED`、`WAIT`、`RISK_OVERRIDE` 或其他 disposition。
4. `GoalAwareRetailExecutionStrategy` 取得 source decision 後轉為 `TacticalAssessment`，在 `BUILD_POSITION + normal BEARISH` 或 `REDUCE_POSITION + normal BULLISH` 時回傳 `WAIT`。
5. `WAIT` 本身不下單、不建立 `OrderIntent`、不改 account、不改 Goal progress，也不另寫 cooldown。
6. 下一輪仍由 source 先執行；source cooldown gate 早於新的 Goal-aware compatibility 判定，故 source 直接產生 `HOLD("風控冷卻...")`。
7. Phase2B.3.1 的 actionability trace 因而看到大量 `HOLD` root reason 為 `COOLDOWN`，且 WAIT→re-entry tail 延長。

### What is not the cause

- 不是 `GoalDirectionCompatibility` 把文字 `BLOCKED_BY_GOAL` 改成 `WAIT`；Phase2B.2 新 path 沒有把它當核心 engine。
- 不是 `OrderBook` 造成等待；沒有 order 被送入 matching engine。
- 不是 AccountLedger 少記錄 fill；這個 cycle 沒有 fill。
- 不是 `RiskRecoveryPolicy` 在 WAIT 後自動 pause；normal opposite-direction WAIT 不等同 risk override。
- 不是 WAIT 本身 recursive 地重設 cooldown。

## 6. Current Semantic Model

目前 runtime 可拆成以下五層：

| Layer | 輸入 | 輸出 | 目前與 cadence 的關係 |
|---|---|---|---|
| Market / source observation | `BotMarketFrame`、price、depth、spread、event、account snapshot | signal history、regime、source score | source 每次 evaluate 可能改變 state；目前 cooldown 不凍結 signal update。 |
| Tactical source strategy | `AdaptiveBotStrategy` / `RegimeAwareBotStrategy` | `BotDecision` | non-HOLD source decision 即消耗 `cooldownUntilTick`。 |
| Goal-aware policy | `GoalAwareRetailExecutionStrategy` | `ExecutionProposal` | 將 source adapter 成 `TacticalAssessment`，再組合 Goal/Tactical/Risk；normal opposite 產生 WAIT。 |
| Execution preparation | `KevinGoalCoordinator` + `RetailInvestorAI` | `OrderIntent`、execution attempt | 受 open-order、resource、quantity、price、risk gate 影響；current source cooldown 不由此擁有。 |
| Market settlement | `OrderBook` + `AccountLedger` | accepted order、fill、settled holding/progress | 是唯一 matching/accounting truth；不應被 cadence policy 取代。 |

### WAIT and HOLD as product semantics

- `WAIT`：Goal 仍有效，tactical assessment 有意義，方向目前與 Goal 不適合；這是「保持 Goal、等待市場條件改變」的 strategic disposition。
- `HOLD`：沒有可執行 tactical proposal、低信心、source cooldown、event suppression、risk/no-op 或其他不可執行情況；這是「本 cycle 沒有可執行動作」的 non-action disposition。
- `WAIT` 不應被視為已產生 trade，也不應自動啟動 normal full trade cooldown。
- `HOLD` 不應一律被解讀成相同原因；`COOLDOWN`、`EVENT_SUPPRESSED`、`LOW_CONFIDENCE`、`OPEN_ORDER`、`NO_ACTIONABLE_TACTICAL` 必須可分辨。
- 在下一階段若 cadence gate 在 source evaluation 前阻止本輪 re-check，不能偽裝成新的 tactical `WAIT`；應記錄為 cadence HOLD，例如 `TACTICAL_RECHECK_DELAY`，因為本輪沒有新的 meaningful tactical assessment。

## 7. Correctness Bug vs Semantic Mismatch Verdict

### Verdict

**Primary verdict：`LEGACY_SEMANTIC_MISMATCH`**。

legacy cooldown 原本可被解讀為 intentional anti-spam / trading discipline：source 做出 BUY/SELL 後短時間不再重複下單。但在 Phase2B.2 引入 Goal-aware layer 後，source decision 與 executable OrderIntent 已不再是一對一關係；同一個 source BUY/SELL 可能在 Goal layer 變成 `WAIT`，所以原有 trigger ownership 不再符合新 domain flow。

它不是 `CORRECTNESS_BUG` 的理由：

- 沒有虛構成交。
- 沒有繞過 `OrderBook`。
- 沒有直接變更 price。
- 沒有直接寫入 AccountLedger 的錯誤資金/持股。
- Goal progress 仍只在 settlement 後使用 settled holdings。

但它也不應被永久視為「完全符合設計的 discipline」，因為 Phase2B.3.1 已顯示 `COOLDOWN` 成為 HOLD 主因，並讓正常 opposite-direction `WAIT` 延後 re-evaluation。故本階段需要修正 ownership，而不是任意下修現有 tick 數。

## 8. Option A — Preserve Legacy

### Policy

保留 `AdaptiveBotStrategy.cooldownUntilTick` 的現行觸發：任何 source non-HOLD 都可消耗 full cooldown；Goal-aware 的 `WAIT` 仍不另外建立 re-check state。

### 優點

- 變更風險最低。
- 對目前 LEGACY 與 Phase2B compatibility 行為完全相容。
- 不增加 state、adapter seam、A/B wiring。
- 既有 deterministic baseline 最容易重現。

### 缺點

- WAIT 與 actual trade cadence 仍混在一起。
- 保留 WAIT→COOLDOWN 的 semantic mismatch。
- 可能讓 Kevin 在正常 Goal mismatch 時長時間沒有新的 tactical assessment。
- stalled Goal diagnosis 會繼續被 source cooldown 混淆。

### 適用判斷

Option A 必須保留為 rollback baseline，但不適合作為 Goal-aware re-entry 的長期政策。若 implementation seam 無法做到 Kevin-only isolation，應回退到 A，而不是修改 shared retail behavior。

## 9. Option B — Executable-only Cooldown

### Policy

只有 executable proposal / OrderIntent 或被接受的 order 才啟動 cooldown；source directional decision 若最終為 WAIT，不消耗 trade cooldown。

### 優點

- 直接修正「尚未形成 executable intent 卻消耗 trade cadence」的問題。
- 概念簡單，與 `Goal → Tactical → Proposal → Intent` flow 直觀對齊。
- 對正常 WAIT 的 re-entry latency 有改善機會。

### 風險

- 如果只把 trigger 從 source decision 移到 proposal，仍可能在未 accepted、未送出、甚至 no-op proposal 時消耗 cooldown。
- 完全移除 source-level delay 後，Kevin 的 stateful source 可能每 tick 被重評估。
- `BotSignalEngine` history、`previousAction`、reference price 與 `activityRandom` 的消耗頻率會改變。
- `selectAggressiveOpportunityBots` 對 Kevin 的 eligibility 改變，可能改變 model shared RNG draw count，進而影響其他 retail 後續 sequence。
- 沒有同時處理同一 tactical signal 重複出現時的 anti-spam。

### 適用判斷

B 是必要原則，但單獨採用仍不完整。它處理 trade cooldown trigger，卻沒有提供 Goal-aware re-evaluation cadence。

## 10. Option C — Split Re-evaluation / Trade Cooldown

### Policy

拆成兩個明確、不同 owner 的節流：

1. **Trade cooldown**：只有 executable OrderIntent 已被 execution layer 接受/提交後才啟動；建議不以 fill 為必要條件，因為 accepted pending order 已是實際 order state，且可由 open-order guard 保護。
2. **Tactical re-check cadence**：`WAIT` 只建立 bounded、短期、可再評估的 `recheckNotBeforeTick`；它不是 full trade cooldown，也不代表交易發生。

### 行為

- `WAIT`：不啟動 normal trade cooldown；記錄 WAIT reason/fingerprint，設定下一次 tactical re-check 時點。
- re-check 尚未到期：本輪不重新呼叫 stateful source，輸出帶有 cadence reason 的 HOLD，不把它偽裝成新的 WAIT。
- re-check 到期：使用當前 snapshot 重新做一次 source → tactical → risk → proposal flow。
- re-check 時 source 仍是 opposite：產生新的 meaningful WAIT，重新排定 bounded re-check；不強迫 order。
- source HOLD：保留 source-specific semantics；不可把所有 source HOLD 都歸成 WAIT，也不可把所有 HOLD 都重設成同一種 cooldown。
- accepted executable intent：啟動 full trade cooldown；若是 rejected/no-op，不消耗相同的 full trade cooldown，只採 bounded retry/backoff。
- risk override：由 `RiskRecoveryPolicy` 的 pause/recovery cadence 管理；defensive maintenance 不與 normal Goal trade cooldown 混淆。

### 優點

- 最能表達 WAIT 與 HOLD 的產品語意。
- 修正 ownership mismatch，同時保留 anti-spam。
- 不要求每 tick 重複呼叫 stateful source。
- 可在 Kevin-only boundary 實作，維持其他 retail legacy。

### 風險

- 需要在 source 與 coordinator 之間提供安全 seam。
- 需要定義 source evaluation skip 時的 trace semantics。
- 需要 A/B 驗證 stateful/RNG drift 與 overtrading。
- re-check interval、fingerprint 與 material-change predicate 需要後續 product sign-off，不宜本階段自行硬編數值。

## 11. Option D — Outcome-aware Cooldown

### Policy

依每一次完整 execution outcome 分流：source assessment、WAIT、HOLD、proposal、intent、accepted、rejected、cancelled、partial fill、full fill、risk override 各有不同 cadence 與 cooldown。

### 優點

- 語意最精確。
- 可對 accepted-but-unfilled、rejected、cancelled、partial fill、loss recovery 做差異化處理。
- 長期可支援更細緻的 Kevin execution personality。

### 風險

- state machine 與 trace schema 明顯增大。
- 需要更多 execution outcome contract，可能牽涉 `RetailInvestorAI`、OrderBook event 與 diagnostics boundary。
- 容易把 execution result、risk episode、Goal progress 與 cadence 混成另一個大型 domain model。
- 本階段若直接採用，會超過「policy design → controlled implementation」的最小安全範圍。

### 適用判斷

D 可作為後續演化方向；本次只吸收其「accepted/rejected/fill outcome 要分辨」的 observability 原則，不直接把完整 D state machine 落地。

## 12. Recommended Option

### Recommendation：Option C，搭配 D-informed observability

推薦 **Option C — Split Re-evaluation / Trade Cooldown**。

核心 policy contract：

| Input / outcome | Candidate cadence semantics |
|---|---|
| source directional assessment，尚未形成 compatible executable intent | 不消耗 full trade cooldown；由 Goal-aware layer 決定 WAIT/HOLD。 |
| normal opposite direction → `WAIT` | 保持 Goal；設定 bounded tactical re-check；不建立 OrderIntent、不 submit、不 fill。 |
| cadence 尚未到期 | 不呼叫第二次 stateful source；輸出 cadence HOLD，reason 明確標示 re-check 尚未到期。 |
| re-check 到期 | 使用最新 snapshot 做一次完整 source → TacticalAssessment → Risk → GoalAware strategy evaluation。 |
| compatible `ALLOWED` + executable OrderIntent | 只有在 execution layer 回報 accepted/submitted 後，才啟動 normal full trade cooldown。 |
| `ALLOWED` 但 quantity/no-op/invalid，未形成 executable intent | 不啟動 full trade cooldown；採 source/validation reason 的 bounded re-check。 |
| rejected intent | 不視為成功交易；使用 bounded rejection backoff，full trade cooldown 不消耗。 |
| risk override / paused Goal | 由 `RiskRecoveryPolicy` 管理 risk episode；可有 defensive action cadence，但不自動 resume、不改 Goal type。 |
| source HOLD | 保留 source reason class；不把所有 HOLD 重新解讀成 tactical WAIT。 |

### 不在本階段決定的數值

- tactical re-check minimum interval。
- same-signal fingerprint 的 confidence bucket 切法。
- material market change 的數值 predicate。
- rejection backoff 的上限。
- re-entry target 的正式 acceptance threshold。

這些數值應在 Phase2B.3.2B 實作後，以同 seed baseline/candidate 的受控 A/B 結果與遊戲企劃 acceptance band 決定，不得因 Phase2B.3.1 的 77% `COOLDOWN` 比例就直接把既有 cooldown 改小。

### ExecutionUrgency / ExecutionStyle 結論

既有 Phase2B.2 的 `ExecutionUrgency` 與 `ExecutionStyle` 已有實際 execution semantics：

- urgency 會受 confidence、flow、remaining gap、aggressive opportunity 影響，並參與 execution plan。
- style 會依 spread/volatility/liquidity 選擇 PASSIVE、NORMAL、AGGRESSIVE，影響 LIMIT offset、MARKET/FOK 等 planner mapping。

因此本政策不新增或保留只供 UI/diagnostics 顯示的 urgency/style enum。cadence policy 可以讀取已存在的 execution result 或 style context 作為觀測欄位，但除非它實際改變 re-check 或 order submission semantics，否則不應把它當成新的節流裝飾。

## 13. Recommended Policy Owner

### Owner

新增 Kevin-only 的 `KevinCadencePolicy`，位於 agent/coordinator orchestration boundary，建議 package 為 `StockMainAction.model.agent`；由 `KevinGoalCoordinator` 呼叫。

### Responsibility

- 保存 current Kevin Goal scope 下的 re-check not-before、accepted-order trade cooldown、same-signal fingerprint 與 bounded rejection/backoff state。
- 在 source evaluation 前回答「本 tick 是否允許一次 tactical re-check」。
- 在 GoalAware proposal 後、實際 execution outcome 回來後更新 cadence。
- 提供 cadence reason 給 diagnostics，但不把 private state 傳到正式 UI。
- 對 risk pause 只作協調與 trace，不取代 `RiskRecoveryPolicy` 的 recovery truth。

### Explicit non-owners

- `AdaptiveBotStrategy`：擁有 source market view 與 legacy source cadence；不應擁有 Goal compatibility。
- `GoalDirectionCompatibility`：只保留 Phase2B compatibility mode，不是新 path 的 cadence 或 normal-decision engine。
- `GoalAwareRetailExecutionStrategy`：負責 Goal/Tactical/Risk 組合與 proposal；不應保存 execution outcome cooldown。
- `RetailInvestorAI`：負責 order preparation/execution與 own-order tracking；不應判定 Goal WAIT。
- `OrderBook`：唯一 matching engine，不加入策略 cadence。
- `AccountLedger`：唯一 writable accounting truth，不加入策略 cadence。

## 14. Anti-spam Design

候選政策必須同時具備以下 guard，不得用「移除 source cooldown」作為唯一修正：

1. **Per-tick evaluation cap**：Kevin 每個 simulation tick 最多一次 stateful source evaluation；不得在 coordinator、opportunity selection、diagnostics 各自 shadow call 一次。
2. **Minimum tactical re-check**：WAIT 後在 re-check deadline 前不重跑完整 source；輸出 cadence HOLD，避免同一 signal 每 tick 重複產生 WAIT。
3. **Same-signal suppression**：在 current Goal episode 內保存 bounded tactical fingerprint，例如 Goal type、bias/action、normalized reason class、confidence bucket、必要的 event/regime bucket；同一 fingerprint 在 deadline 前不重跑。這不是 Belief/Memory，只是短壽命 execution-assessment dedup state。
4. **Material-change early re-check**：只有在產品批准的 material market change predicate 成立時，才允許早於 minimum interval re-check；predicate 尚未定稿前不得自行加新數值。
5. **Accepted-order full trade cooldown**：OrderIntent 已被接受/提交後，才開始 full trade cooldown；pending order 仍由 open-order state 及 order maintenance 管理。
6. **No WAIT intent**：WAIT 永遠不產生 order intent，不可因 re-entry delay 而轉成強迫 BUY/SELL。
7. **Source HOLD reason separation**：`COOLDOWN`、`EVENT_SUPPRESSED`、`LOW_CONFIDENCE`、`OPEN_ORDER`、`CADENCE_RECHECK_DELAY` 必須可分辨，避免將 anti-spam 統計誤算成 tactical failure。
8. **Bounded state**：只保留 current Kevin Goal/episode 所需的有限 cadence state；Goal complete、cancel、mode rollback 或 coordinator reset 時清理，不能演變成長期 Memory。
9. **No extra randomness**：fingerprint、re-check eligibility、diagnostics 都不得新增 Random draw。

## 15. Stateful Strategy / RNG Impact

### Risk rating：MEDIUM

不是 LOW，原因是 `AdaptiveBotStrategy` 即使 Kevin 使用 `learningEnabled=false`，仍有會影響未來 decision 的 state：

- `BotSignalEngine` price deque、EMA、ATR、imbalance、previous close。
- `AdaptiveBotStrategy` 的 `previousArm`、`previousRegime`、`previousAction`、equity/stock snapshots、reference price、peak equity。
- opportunity/event decision 會使用 `activityRandom`。
- `StockMarketModel.selectAggressiveOpportunityBots(...)` 使用 model random 做 event count 與 eligible selection。

若 candidate 讓 source evaluation 次數變少或變多，可能造成：

1. signal history 長度與更新點不同。
2. reference price、previous action、risk learning bookkeeping 的時間序列不同。
3. opportunity/event random draw 的發生時點不同。
4. Kevin eligibility 改變，進而改變 model shared `random.nextInt(...)` 次數，後續其他 retail 的 random sequence 可能漂移。

### Mitigation

- 不建立第二個 Kevin strategy，也不每 tick shadow evaluate 再丟棄。
- candidate 必須有明確的 source call count trace。
- A/B 使用相同 root seed、tick order、config、Goal seed 與 simulation length。
- 將 shared RNG drift 視為正式 guardrail，不把「Kevin 結果更好」當成足以接受其他 retail sequence 改變的理由。
- 不新增 architecture/diagnostics Random；所有 fingerprint 與 trace 必須 deterministic。
- 若為了 candidate 而直接改 shared `AdaptiveBotStrategy`，造成其他 retail 行為或 RNG stream 改變，風險升級為 HIGH，candidate 應 NO-GO。

## 16. Same-signal Repetition Analysis

### Existing code evidence

目前沒有明確的 same-assessment dedup：

- `BotSignalEngine` 的 history 是產生後續 signal feature 的歷史，不是「同一 tactical assessment 已處理」的 fingerprint。
- `AdaptiveBotStrategy.previousAction` 主要用於 outcome/learning bookkeeping；Kevin `learningEnabled=false` 時更不是 anti-spam gate。
- `cooldownUntilTick` 只用 absolute tick block，不保存 source signal identity、Goal identity 或 normalized reason。
- `KevinActionabilityTrace` 目前可記錄 source/proposal/execution 結果，但尚未直接記錄 same-signal fingerprint 或 cadence state。

因此，若只採 Option B 而移除 source cooldown，production code **具備** BUY→WAIT→下一 tick 再次產生相同 directional assessment 的風險；但目前 trace 沒有 signal fingerprint，不能聲稱已直接觀測到 exact same-signal repetition count。Phase2B.3.1 觀測到的是 `COOLDOWN` HOLD 主導與 re-entry tail，不是已完成的 same-signal metric。

### Candidate fingerprint boundary

fingerprint 只應是 bounded、短期、current Goal scoped 的 dedup key：

```text
Goal identity + Goal type
  + tactical bias/action
  + normalized source reason class
  + confidence bucket
  + optional event/regime bucket
```

不應把完整 market snapshot、belief、memory、relationship 或私人 reasoning 存成新的長期模型。fingerprint 只回答「是否需要重新評估」，不取代當次最新 snapshot 的 TacticalAssessment，也不直接創造 order。

## 17. Re-evaluation Strategy

### Candidates

| Method | 好處 | 風險 | 判斷 |
|---|---|---|---|
| 每次允許時跑完整 legacy strategy | 最簡單，取得最新 source view。 | 若沒有 cadence guard，可能每 tick 重複同一 BUY/SELL→WAIT，增加 state/random drift。 | 不能單獨採用。 |
| Short TTL / cached TacticalAssessment | 可降低重複 source call，assessment 穩定。 | 可能 stale；容易演變成 pseudo-Memory；舊 assessment 不應當作最新 execution truth。 | 只可作 bounded dedup 輔助，不作決策真值。 |
| Material market change trigger | 市場有明顯變化時反應快。 | predicate 需要數值定義；安靜市場可能 indefinitely starve。 | 可作 early re-check 條件，但不能單獨依賴。 |
| Hybrid：minimum interval + fingerprint + material change | 同時控制 spam 與反應速度；在可評估時仍採最新 snapshot。 | 需要明確 state lifecycle 與 A/B。 | **推薦**。 |

### Recommended hybrid rule

- minimum re-check deadline 未到：不呼叫 stateful source，輸出 `HOLD/CADENCE_RECHECK_DELAY`。
- deadline 到：使用最新 snapshot，完整執行一次 source → adapter → GoalAware path。
- same fingerprint：在 deadline 內抑制；deadline 到仍可評估最新 snapshot，不把 cache 當結果。
- material change：只有通過已 sign-off predicate 才提前評估。
- source decision 仍必須只呼叫一次；不得用 cached old assessment 直接下單。

這個 hybrid policy 不改目前 WAIT definition；它只規範「下一次何時產生新的 meaningful assessment」。

## 18. Kevin Personality / Product Intent

Kevin 的 GDD 定位是高波動、追價、容易受新聞影響、從眾程度高的 aggressive retail，`BotPersonality.BREAKOUT_SCOUT` 與 `StrategyArm.BREAKOUT` 應保留。這代表 re-entry policy 應是：

- **Fast when confirmed**：市場出現新的、兼容 Goal 的 breakout evidence 時，Kevin 不應因一次舊的 WAIT 長時間失去反應。
- **Not twitchy**：沒有新 evidence 時，不應每 tick 對同一 opposite signal 重複嘗試。
- **Goal persistence**：錯過一次 breakout 不應自動反轉 Goal，也不應從 BUILD 強制改成 REDUCE。
- **Emotion with bounded discipline**：可保留 aggressive style、event response 與追價性格，但 cadence 必須限制重複下單與 pending-order 堆積。
- **Loss-aware but not frozen**：loss/risk recovery 仍由既有 risk policy 控制；re-entry policy 不可假裝自己是新的 loss model。

對企劃而言，這不是把 Kevin 調成保守投資人，而是把「追逐新機會」與「重播同一個不適合 Goal 的 signal」分開。

## 19. Re-entry Target Ranges

Phase2B.3.1 的觀測基線：

- WAIT→re-entry within 1/3/5/10/20 cycles：`0% / 7.8818% / 9.3596% / 27.0936% / 41.8719%`。
- successful re-entry latency：average `13.589286`、p50 `12`、p95 `33`、max `39`。

建議把它們先轉成企劃可討論的 range，而不是立即改常數：

| Range | 目前基線解讀 | Candidate product intent |
|---|---|---|
| Immediate 1–3 cycles | within 1 為 0%；1–3 的快速 re-entry 很少。 | 只在 fresh/materially changed 且 Goal-compatible evidence 下允許，不保證每個 WAIT 都要在此區間重入。 |
| Short 4–10 cycles | within 10 約 27.09%。 | 作為部分 breakout re-entry 的探索區間；需同時觀察 same-signal 與 pending order guard。 |
| Normal 11–20 cycles | p50 約 12；within 20 約 41.87%。 | 可作正常 re-evaluation 的候選區間；不等於所有 Goal 必須完成交易。 |
| Long tail >20 cycles | p95 33、max 39；存在明顯 tail。 | 作為診斷警示與 stalled Goal review，不應自動下單、auto resume 或變更 Goal type。 |

本階段不指定「應達到幾 %」或「re-check 必須幾 ticks」；正式 acceptance band 應在 Phase2B.3.2B A/B 之前由企劃與工程共同 sign-off。

## 20. Event Suppression Boundary

event semantics 必須維持現狀：

- `AdaptiveBotStrategy.applyEventRisk(...)` 仍負責 activity/volume suppression、event BUY/SELL 與 bearish suppression。
- activity/volume 不足而產生的 `EVENT_SUPPRESSED` 應是 source HOLD reason，不可轉成 tactical WAIT。
- event active 時 source non-HOLD 的 wait adjustment 是既有 source behavior；本次不改 event threshold、activity factor 或 event random policy。
- candidate cadence trace 可記錄 event active、event suppression、event-generated source decision，以便分辨「沒有機會」與「same-signal re-entry 被抑制」。
- event 產生 directional source decision 並不自動代表 Goal-compatible，也不應因 event signal 單獨建立新 Goal。

因此 event suppression 是 source information/risk boundary，不是 KevinCadencePolicy 重新定義 WAIT/HOLD 的理由。

## 21. Open-order Boundary

open-order state 必須繼續由 execution/order layer 擁有：

- `RetailInvestorAI.maintainBotOrders(...)` 每 tick 維護自己已追蹤的 order age/lifetime。
- `RetailInvestorAI.prepareBotExecution(...)` 在 open order count 達門檻時 refresh/cancel 或拒絕準備。
- `BotRiskManager` 有自己的 open-order checks。
- `AdaptiveBotStrategy.canTakeOpportunity(...)` 與 model opportunity selection 也會排除 open-order 不適合的情況。

候選 full trade cooldown 在 accepted order 後建立，是 cadence discipline 的附加層，不取代 open-order guard。尤其 LIMIT order 可能 accepted 但尚未 fill；此時：

- OrderBook 仍是唯一 matching truth。
- pending order 仍由 order state / maintenance / cancellation 管理。
- cadence policy 不得直接 cancel、fill、改 price 或改 holdings。
- 不可把 open-order count 直接當成 WAIT，也不可因 WAIT 自動 cancel pending order。

## 22. Stalled Goal Interaction

Phase2B.3.1 已顯示 stalled Goal 案例中 HOLD/source cooldown、WAIT、RISK、ALLOWED 與 no-fill 可能同時存在；因此 stalled Goal 不能只以「沒有 order」判定，也不能用 auto-execution 解決。

候選 policy 對 stalled Goal 的處理：

- 觀測 `maxNoProgress`、active WAIT duration、re-check latency、source HOLD reason、accepted order、fill/no-fill 與 risk pause interval。
- 把 `COOLDOWN` 主導的 idle 與「市場沒有 Goal-compatible evidence」分開。
- 若達 max-pause，維持 `Goal PAUSED + bounded defensive maintenance + explicit fallback diagnostics/state`。
- 不自動 resume 原 Goal。
- 不自動 BUILD→REDUCE。
- 不新增 EXIT/FORCED_EXIT/PANIC_SELL。
- 不因單一 tactical signal 建立新 Goal。

`RiskPauseInterval` 仍是 risk episode 的 canonical trace；它不應被改成 cadence interval。後續若新增 cadence trace，應以獨立 bounded record 表示 `recheckStart/recheckDue/recheckCompleted`，不能把 normal WAIT re-check 偽裝成 risk pause。

## 23. Candidate A/B Validation Plan

### Baseline and candidate

| Arm | Runtime |
|---|---|
| Baseline | Kevin 現有 `PHASE2B2_GOAL_AWARE` path，保留 legacy source cooldown semantics。 |
| Candidate | 同一 `PHASE2B2_GOAL_AWARE` path + Kevin-only Option C cadence policy profile；不改全域 retail、不改 default。 |

candidate profile 可以用明確 feature/config seam 掛在 Kevin 上；若工程上需要新增 runtime mode，必須是 additive experiment profile，且不得刪除或改寫 `LEGACY`、`PHASE2B_COMPATIBILITY`、`PHASE2B2_GOAL_AWARE` 三種 rollback mode。正式 activation 前預設仍是 `LEGACY`。

### Runs

- seeds：`42`、`1001`、`20260911`、`987654`。
- 每個 seed：`1500 ticks`。
- seed `987654`：另做 `5000 ticks` long-run support run。
- baseline/candidate 使用完全相同的 root seed、tick order、market config、Goal creation seed、actor identity、starting holdings/cash 與 output normalization。
- 本階段只定義 run plan；**不執行正式 4×1500 + 5000 activation gate**。

### Primary metrics

- actionability HOLD rate 與 HOLD root reason，特別是 `COOLDOWN`、`CADENCE_RECHECK_DELAY`、`EVENT_SUPPRESSED`、`LOW_CONFIDENCE`、`OPEN_ORDER`。
- WAIT count、WAIT ratio、WAIT 的 directional/opposite reason distribution。
- WAIT→re-entry within 1/3/5/10/20 cycles。
- successful re-entry latency：average、p50、p95、max。
- ALLOWED → OrderIntent → submitted → accepted → rejected → cancelled → partial fill/full fill/no-fill funnel。
- Goal completed、Goal churn、stalled Goal、max no-progress、PAUSED/resume/fallback。
- risk cause、risk pause interval、stable recovery ticks、defensive maintenance。

### Anti-spam / market impact metrics

- orders per 100 decision cycles。
- accepted orders per 100 cycles。
- fills per 100 cycles。
- same-direction consecutive decisions。
- same-signal repeated attempts。
- rolling 10-cycle maximum orders。
- open-order count distribution與accepted-but-pending duration。
- Kevin fills/volume 與全市場 transaction/volume/price range。
- 其他 retail 的 decision count、accepted order、fill、random fingerprint 是否產生非預期差異。

### Correctness gates

- deterministic replay：相同 seed、相同 mode 的 canonical fingerprint/state sequence 必須可重現。
- OrderBook 仍是唯一 matching engine。
- AccountLedger / UserAccount 仍是唯一 writable accounting truth。
- price 只因實際 fill 改變。
- actor `kevin` stable identity、單一 account/portfolio 不變。
- Goal progress 只使用 settled holdings。
- 無新增 diagnostics/architecture random draw。
- private Goal/Tactical/Risk/cadence state 不進正式 UI。

### Success interpretation

Candidate 不以「越多 order 越好」或「COOLDOWN 低於某個百分比」作為單一成功標準。成功必須同時滿足：

1. WAIT 不再消耗 normal full trade cooldown 的語意成立。
2. re-entry 向企劃 sign-off 的 target band 改善，但不以 forced order 達成。
3. same-signal / overtrading guard 未惡化。
4. risk recovery、open-order、market impact、account/order invariants 未退化。
5. deterministic replay 與 rollback 可用。

## 24. Overtrading Guardrails

Phase2B.3.2B candidate 必須將以下 guardrails 做成可報告的 pass/fail，而不是只在日誌中肉眼檢查：

| Guardrail | 用途 | 失敗處理 |
|---|---|---|
| Per-tick Kevin intent upper bound | 防止同一 tick 重複送 intent。 | candidate run fail；不自動 retry。 |
| WAIT emits zero intent | 保持 WAIT semantic boundary。 | immediate fail。 |
| Accepted-order full cooldown | 防止 pending order 未處理時連續建立更多 normal trade。 | candidate run fail / rollback profile。 |
| Same-signal attempt counter | 偵測 re-entry policy 是否把相同 evidence 重播成 orders。 | review candidate；不得只調低 threshold 掩蓋。 |
| Orders per 100 cycles | 衡量 cadence 是否過鬆。 | 與 baseline 及 product band 比對。 |
| Fills per 100 cycles | 衡量實際交易，而非僅 proposals。 | 與 accepted/pending 一起分析。 |
| Rolling 10-cycle max orders | 捕捉短窗 burst。 | 超出 guard 時 candidate NO-GO。 |
| Open-order pending duration/count | 防止 order spam 與 cancel churn。 | 保持 execution gate；不由 Goal policy繞過。 |
| Other-retail drift | 防止 Kevin candidate 改變 shared RNG/全域行為。 | 若無法隔離，candidate NO-GO。 |

經濟收益、Kevin PnL、market volume 只作 descriptive outcome，不可單獨凌駕 correctness、risk、account 或 anti-spam guard。

## 25. Architecture Invariants

下一階段任何實作都必須逐項證明以下 invariants：

| Invariant | Phase2B.3.2 policy boundary |
|---|---|
| `OrderBook` 是唯一 matching engine | cadence policy 只允許/延後 proposal，不撮合、不直接改成交。 |
| `UserAccount` / `AccountLedger` 是唯一 writable accounting truth | policy 不直接改 cash、holdings、average cost、realized PnL。 |
| Price 只能由實際成交改變 | re-entry、WAIT、HOLD、cooldown trace 不可改 market price。 |
| `actor.kevin` stable identity | 只在既有 Kevin actor 上掛 policy，不建立第二個 Trader。 |
| 不新增第二個 Account / Portfolio | policy state 不是 account/portfolio；不得複製 holdings/cash truth。 |
| Goal progress 使用 settled holdings | proposal/accepted/pending/recheck 不可推進 Goal progress；仍在 settlement 後處理。 |
| 不新增 architecture/diagnostics Random | fingerprint、trace、metrics 不抽 random。 |
| 其他 Retail 維持 legacy | source seam、cadence policy、A/B profile 僅對 Kevin candidate 生效。 |
| private state 不洩漏 UI | cadence、fingerprint、risk detail、Goal private state 只在 bounded diagnostics/internal trace。 |
| WAIT/HOLD 分離 | WAIT 必須有 meaningful tactical assessment；cadence skip 沒有 assessment 時只能是明確 cadence HOLD。 |
| Risk pause canonicality | `RiskPauseInterval` 只表達 risk pause episode；不與 normal re-entry interval 合併。 |
| Urgency/style 有實際用途 | 保留現有 planner execution mapping；不新增只供顯示的 enum。 |
| 三種 rollback mode | `LEGACY`、`PHASE2B_COMPATIBILITY`、`PHASE2B2_GOAL_AWARE` 都可獨立回切。 |

## 26. Proposed Java Changes

本節是下一階段 implementation plan，不是本階段的 source modification。

### New classes / state

1. `StockMainAction.model.agent.KevinCadencePolicy`
   - Kevin-only policy owner。
   - 管理 tactical re-check deadline、accepted-order trade cooldown、bounded fingerprint、rejection/backoff 與 reset lifecycle。
   - 回傳 immutable cadence evaluation/result，讓 coordinator 可以決定本輪是否呼叫 source。
2. 如現有 coordinator state 不足，新增小型 `KevinCadenceState` 或等價 immutable snapshot；不得升格成新的 public domain model，也不得儲存完整 private reasoning。

### Existing classes to modify minimally

| File / class | Proposed change | 不應做的事 |
|---|---|---|
| `AdaptiveBotStrategy.java` | 抽出現有 cooldown commit 的受控 seam/policy hook；default 與 compatibility 仍走現行 source cooldown；Kevin candidate 才能不把 source-only WAIT candidate 當 full trade cooldown。 | 不改全域 default、不刪 `cooldownUntilTick`、不改 thresholds、不把 Goal logic 塞進 source strategy。 |
| `RegimeAwareBotStrategy.java` | 只把 Kevin candidate cadence profile 傳給 source delegate；其他 constructor/retail path 保持原行為。 | 不建立第二個 strategy、不為每 tick shadow call。 |
| `KevinGoalCoordinator.java` | source 前呼叫 `KevinCadencePolicy`；若本輪不可 re-check，產生 cadence HOLD trace；source 後、proposal/execution outcome 回來後更新 policy。 | 不自己執行 matching/accounting、不改 Goal timeout auto-execution。 |
| `GoalAwareRetailExecutionStrategy.java` | 保持 Option 2 的 `Goal + TacticalAssessment + Risk → ExecutionProposal → OrderIntent` flow；必要時提供 proposal outcome hook/metadata。 | 不重新引入 `GoalDirectionCompatibility` 作 normal-decision core；不把 WAIT 改成文字 HOLD。 |
| `RetailInvestorAI.java` | 優先重用現有 `executePreparedIntent` 的 accepted/submitted 結果；若 signature 不足，只增加窄介面的 execution result callback。 | 不在此新增 Goal-aware cooldown owner，不直接改 AccountLedger/OrderBook。 |
| `StockMarketModel.java` | Kevin candidate wiring 與 opportunity eligibility seam；確認 model selection 不 bypass cadence，並測試 shared RNG draw drift。 | 不改其他 retail eligibility，不新增 diagnostics random。 |
| `KevinActionabilityTrace.java` / snapshot / diagnostics | 增加 bounded cadence trigger、recheck due、evaluation skipped、fingerprint class、execution outcome 等 canonical trace 欄位。 | 不把 private Goal/Tactical/Risk/cadence state送正式 UI。 |
| `RiskRecoveryPolicy.java` | 原則上維持 semantics；若 integration 需要，只公開 immutable evaluation/result，讓 coordinator 分隔 risk cadence 與 normal cadence。 | 不讓 max-pause auto resume、不把 recovery 改成 normal re-entry。 |
| `KevinGoalStrategyMode.java` | 保留三個既有 mode；candidate 作為 Kevin-only feature/profile。若新增實驗 mode，必須 additive 且可回切。 | 不改預設 `LEGACY`，不刪舊 path。 |

### Proposed runtime flow

```text
StockMarketModel tick
  -> maintain existing Kevin orders
  -> ensure / inspect Kevin Goal
  -> RiskRecoveryPolicy evaluates paused/recovery state
  -> KevinCadencePolicy.beforeSourceEvaluation(snapshot)
       ├─ not eligible: HOLD(CADENCE_RECHECK_DELAY), no source call
       └─ eligible:
            -> source decide exactly once
            -> BotDecision adapter -> TacticalAssessment
            -> GoalAwareRetailExecutionStrategy
                 -> Goal + TacticalAssessment + Risk
                 -> ExecutionProposal
                 -> optional OrderIntent
            -> WAIT: record WAIT + schedule tactical re-check; no trade cooldown
            -> HOLD: retain normalized reason; no forced intent
            -> RISK_OVERRIDE: RiskRecoveryPolicy owns pause/recovery
            -> ALLOWED + executable intent:
                   RetailInvestorAI execution gate
                   -> accepted/submitted?
                        yes: start full trade cooldown
                        no: bounded rejection/no-op backoff
  -> OrderBook.processOrders(stock)
  -> AccountLedger settlement
  -> Goal progress after settlement only
  -> canonical RiskPauseInterval and bounded cadence trace
```

### Required source seam decision

`GoalAwareRetailExecutionStrategy` 單獨無法修正此問題，因為 source `AdaptiveBotStrategy` 在 proposal 產生之前已經提交 `cooldownUntilTick` mutation。Phase2B.3.2B 必須先證明以下 Kevin-only seam 可行：

- default/compatibility source decision cadence 完全不變。
- Kevin candidate 在 source directional assessment 最終可能變成 WAIT 時，不會提前消耗 normal full trade cooldown。
- `canTakeOpportunity(...)` 不會繞過 candidate 的外部 trade/re-check cadence。
- 不以 reflection、複製另一份 Adaptive state 或硬刪欄位方式繞過 ownership。

若無法在不改 shared retail behavior 的前提下提供此 seam，下一階段應 **NO-GO**，保留 Option A baseline。

## 27. Tests

### Unit tests

- `KevinCadencePolicy` 初始 state、per-tick cap、minimum re-check、reset、Goal complete/cancel reset。
- `WAIT` 不啟動 full trade cooldown。
- cadence 尚未到期時輸出明確 HOLD reason，且 source evaluation 次數為 0。
- re-check 到期只呼叫 source 一次。
- same fingerprint suppression 與 material-change early re-check 的邊界。
- accepted/submitted executable intent 啟動 full trade cooldown。
- proposal 建立但 no-op、invalid、rejected 不啟動相同 full trade cooldown。
- risk override / paused Goal 由 `RiskRecoveryPolicy` 管理，不污染 normal re-entry state。
- source HOLD 的 `COOLDOWN`、`EVENT_SUPPRESSED`、`LOW_CONFIDENCE`、`OPEN_ORDER` 分類不互相誤轉。
- `ExecutionUrgency` / `ExecutionStyle` 仍會經 `SmartOrderPlanner` 影響 actual order semantics。

### Integration tests

- `KevinGoalCoordinator` 的 `BUILD_POSITION + normal BEARISH → WAIT` 與 `REDUCE_POSITION + normal BULLISH → WAIT`。
- WAIT cycle 不產生 OrderIntent、submit、accepted order 或 progress。
- accepted LIMIT pending order 與 cadence cooldown 同時存在時，Open-order boundary 不被繞過。
- `StockMarketModel` candidate 只影響 Kevin；其他 retail 的 source call/order/fill path 保持 legacy。
- event suppression 仍是 source HOLD，不變成 WAIT。
- risk pause、bounded defensive maintenance、stable ticks、max-pause fallback 保持 Phase2B.2 semantics。
- canonical `RiskPauseInterval` 與新 cadence trace 不混淆。

### Determinism / long-run support

- seeds `42`、`1001`、`20260911`、`987654` 的 baseline/candidate replay。
- 每個 seed 1500 ticks；`987654` 增加 5000 ticks support run。
- compare source call count、random draw audit、fingerprint/state sequence、actionability funnel、re-entry latency、same-signal attempts。
- 正式 activation gate 的 4×1500 + 5000 不屬於本階段；下一階段完成 implementation correctness 後才可執行。

### Invariant regression

- OrderBook sole matching。
- AccountLedger/UserAccount sole writable accounting。
- price only on fill。
- stable `actor.kevin` identity and single account/portfolio。
- settled-only Goal progress。
- no diagnostics random。
- private state not in formal UI。

## 28. Rollback

rollback 必須能在不改資料、不重建 account、不回放交易的情況下完成：

1. **Legacy**：切回 `KevinGoalStrategyMode.LEGACY`，停用 candidate profile；使用既有 `AdaptiveBotStrategy`/legacy execution path。
2. **Phase2B compatibility**：切回 `PHASE2B_COMPATIBILITY`，保留 Phase2B adapter/compatibility semantics；`GoalDirectionCompatibility` 只在此 mode 發揮作用。
3. **Phase2B.2 goal-aware**：停用 candidate cadence profile，保留現行 `PHASE2B2_GOAL_AWARE` path 與 legacy source cooldown，確保 baseline 可重現。

不允許以 rollback 名義：

- 自動 resume paused Goal。
- 自動 BUILD→REDUCE。
- 自動 cancel 所有 pending orders。
- 直接修正 AccountLedger 或 holdings。
- 刪除 legacy/compatibility path。

candidate cadence state 應是 in-memory/bounded；rollback 時丟棄 candidate cadence state，不需要 schema migration，也不應改寫歷史成交。

## 29. Risks

| Risk | 影響 | Mitigation / gate |
|---|---|---|
| 移除 source cooldown 後 overtrading | order/intent burst、market impact、pending order 堆積。 | Option C、per-tick cap、accepted-order cooldown、rolling guardrails。 |
| source state drift | signal history、reference、activityRandom 時序改變。 | 一次 source call、source call trace、same-seed replay。 |
| shared RNG drift | Kevin eligibility 改變其他 retail 的後續隨機序列。 | model-level draw audit；若無法隔離則 candidate NO-GO。 |
| stale cached assessment | 以舊市場資料作新 order。 | cache 只作 dedup；允許 re-check 時一律讀最新 snapshot。 |
| fingerprint 過度 suppression | Kevin miss fresh breakout。 | bounded TTL/re-check、material-change early re-check、企劃 acceptance band。 |
| fingerprint 不足 | 相同 signal 未被辨識，仍重複嘗試。 | trace normalized reason/confidence/regime，A/B same-signal metric。 |
| open-order 與 trade cooldown 混淆 | pending order 被忽略或過度 cancel。 | 保留 execution/order owner，不由 cadence policy 直接操作 order。 |
| stalled Goal 被錯誤強制解決 | Goal semantics、風控與玩法被破壞。 | 維持 PAUSED + bounded defensive maintenance + explicit fallback。 |
| diagnostics 洩漏 private state | 違反 information boundary。 | bounded internal trace，UI 只讀公開 outcome。 |
| 新 urgency/style 變成顯示 enum | domain complexity 增加但無 execution effect。 | 保留既有 planner mapping；不新增裝飾欄位。 |
| shared Adaptive seam 不乾淨 | 其他 retail 行為回歸。 | Kevin-only constructor/profile；default parity tests。 |
| 用數值調整掩蓋 ownership 問題 | 77% COOLDOWN 下降但 WAIT semantics 仍錯。 | 本階段 threshold NOT YET；先完成 Option C seam 與 A/B。 |

## 30. Implementation GO / NO-GO

### 本階段判定

**Implementation GO = YES（指下一階段可在 sign-off/implementation gate 下進入；本階段未實作）**。

理由：owner、trigger、WAIT→COOLDOWN root cause、Option C contract、anti-spam、stateful/RNG risk、Kevin-only isolation、A/B metrics、rollback 與 invariants 已足夠具體，能形成可驗證的 Phase2B.3.2B implementation。

### Phase2B.3.2B entry conditions

- 只實作 Kevin candidate；不改其他 Retail。
- 不改 default，default 仍 `LEGACY`。
- Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三 mode 均可回切。
- 先完成 source cooldown commit seam，再做 coordinator cadence integration；不可只在 `GoalDirectionCompatibility` 改字串。
- WAIT/HOLD semantics、RiskRecoveryPolicy、max-pause fallback 不變。
- 不新增新 GoalType、auto resume、forced execution、new Goal from signal。
- 完成 unit/integration/invariant/determinism tests 後，才可進入受控 A/B。
- **Threshold Change = NOT YET**；re-check interval、fingerprint bucket、material-change predicate 等數值等 A/B 與企劃 sign-off。

### No-go conditions

若出現以下任一情況，implementation 應先停止並回到 baseline，不應以 tuning workaround 繼續：

- 只能透過修改 shared retail 行為才能讓 Kevin candidate 生效。
- `GoalAwareRetailExecutionStrategy` 仍依賴 `GoalDirectionCompatibility` 作 normal-decision core。
- WAIT 仍會產生 intent，或 cadence skip 被偽裝成 meaningful WAIT。
- candidate 引入額外 Random draw 或無法解釋 shared RNG drift。
- accepted/open-order/account/price/invariant 測試失敗。
- rollback 不能無副作用切回三種既有 mode。

## 31. Phase2C（NOT STARTED）

**Phase2C：NOT STARTED。**

本文件只處理 Kevin 的 cooldown、tactical re-evaluation、Goal-aware re-entry policy design 與下一階段 implementation gate。未開始其他 actor、Belief、Memory、Relationship 或 Phase2C migration；也未執行正式 Phase2B.3 activation gate。

