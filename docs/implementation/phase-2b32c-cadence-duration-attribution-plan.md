# Phase 2B.3.2C — Kevin Cadence Duration Attribution & Tuning Plan

日期：2026-09-11
目前分支：`codex/phase2b2-goal-aware-tactical-strategy`
適用範圍：`actor.kevin`、`PHASE2B2_GOAL_AWARE`、Phase2B.3.2B cadence candidate
文件性質：Behavioral Attribution / Parameter Diagnosis / Tuning Plan

> 本文件是 Phase2B.3.2C 的唯一診斷與調參規劃報告。它記錄 production-supported trace 的歸因結果，並提出下一階段可供 sign-off 的調參選項；本階段沒有改變 6/3/3、source suggested cooldown、default mode，也沒有啟動 Phase2B.3 activation gate 或 Phase2C。

## 1. Executive Result

Phase2B.3.2C attribution evidence 已完成，結果為 **PASS**。這個 PASS 代表「可重現、可解釋、足以供下一階段調參決策使用」，不是 candidate 已經通過正式 activation gate。

在 `seed=987654 / 5000 ticks` 的 baseline-vs-candidate soak 中：

- candidate 觀察到 37 個 WAIT episode，其中 11 個在正常 Goal ACTIVE 狀態下重入 `ALLOWED`；
- candidate 正常 WAIT 重入 latency：p50/p95 = **30/42 ticks**；baseline = **12/39 ticks**；
- candidate 第一個 source evaluation：p50/p95 = **6/6 ticks**；
- candidate 第一個 compatible tactical assessment：p50/p95 = **36/49 ticks**（20 個有此證據的 episode）；
- candidate 第一個 accepted normal order：p50/p95 = **30/42 ticks**；
- 正常 WAIT re-entry interval 共 1,143 ticks，primary attribution 為：
  - `TACTICAL_RECHECK_DELAY`：850 ticks，**74.365704%**；
  - `NO_COMPATIBLE_SIGNAL_DELAY`：171 ticks，**14.960630%**；
  - `EVENT_SUPPRESSION_DELAY`：72 ticks，6.299213%；
  - `SOURCE_HOLD_DELAY`：29 ticks，2.537183%；
  - `RISK_DELAY`：21 ticks，1.837270%；
  - `TRADE_COOLDOWN_DELAY`、`REJECTION_BACKOFF_DELAY`、`OPEN_ORDER_DELAY`：在這 11 個完成的 normal WAIT re-entry interval 中均為 0。
- re-check 的 37 個 due episode 中，36 個在 due tick 評估、0 個 late、1 個在 episode boundary 前未再 evaluation；`extraAfterDue` p50/p95/max = **0/0/0**。
- 因此本階段的 primary root cause verdict 是 **`TACTICAL_RECHECK_TOO_LONG`**。這是「重入窗口之間的 cadence interval 太長」，不是 coordinator 或 execution 發生額外排程延遲。

全 Goal episode 仍顯示另一個需要後續處理的結構性訊號：candidate 正常 accepted trade cooldown 為 p50/p75/p95/max = **3/3/23/86 ticks**；214 個已關閉的 normal accepted LIMIT 中，77 個的 cooldown 長於該 pending order lifetime，比例為 **35.98%**。這個訊號歸入 `LEGACY_SUGGESTED_COOLDOWN_MISMATCH` 的 secondary structural risk，但沒有被誤算成上述 11 個 WAIT re-entry 的 primary cause。

本階段的建議 tuning lever 是 **`RECHECK`**；實際 threshold 變更留給 Phase2B.3.2D。

## 2. Scope / Non-goals

### Scope

- 僅分析 Kevin；不改造林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading。
- 僅在 existing runtime trace 上加入 Kevin-only、bounded、passive attribution evidence。
- 正式 support evidence 為 baseline 與 candidate 的：
  - `42 / 1001 / 20260911 / 987654 × 1500 ticks`；
  - `987654 × 5000 ticks` soak；
  - `42 × 1500` candidate replay twice determinism。
- 使用 production-supported 的 cadence、goal、tactical、risk、event、open-order、execution、settlement 與 LIMIT lifecycle trace。

### Non-goals

- 不把 tactical re-check `6` 改成其他數值。
- 不把 trade cooldown fallback `3` 改成其他數值。
- 不把 rejection backoff `3` 改成其他數值。
- 不修改 source suggested cooldown 的生成或 default。
- 不新增 parameter variant run；本階段只跑 baseline/candidate attribution。
- 不自動 Resume `PAUSED` Goal，不把 BUILD 改成 REDUCE，不新增 EXIT / FORCED_EXIT / PANIC_SELL。
- 不因單一 tactical signal 建立新 Goal。
- 不開始 Phase2B.3 formal activation gate，不開始 Phase2C。
- 不將 private Goal / Tactical / Risk state 暴露到正式 UI。

## 3. Current Candidate Runtime

### 3.1 Candidate profile

Phase2B.3.2B 的 candidate profile 仍為：

| 參數 | candidate 值 | 本階段是否變更 |
|---|---:|---|
| tactical re-check interval | 6 ticks | 否 |
| trade cooldown fallback | 3 ticks | 否 |
| rejection backoff | 3 ticks | 否 |
| source suggested cooldown | 由既有 source / planner 決定 | 否 |
| product default | `LEGACY` | 否 |

candidate 只有在 Kevin 的 `PHASE2B2_GOAL_AWARE` path 且明確啟用 cadence profile 時生效。`LEGACY` 與 `PHASE2B_COMPATIBILITY` 仍可回滾；其他 Retail 不進入這條 path。

### 3.2 Runtime flow

```text
StockMarketModel tick
  → shared market/event/open-order context
  → Kevin read-only opportunity gate
  → KevinGoalCoordinator.prepare
  → KevinCadencePolicy.beforeSourceEvaluation
  → allowed 時至多一次 source evaluation
  → BotDecision
  → LegacyBotDecisionTacticalAdapter
  → TacticalAssessment
  → GoalAwareRetailExecutionStrategy
  → ExecutionProposal
  → BotDecisionToOrderIntentAdapter
  → existing RetailInvestorAI execution pipeline
  → OrderBook.processOrders
  → settled transaction / AccountLedger / Goal progress
  → coordinator diagnostics callback
```

當 cadence gate 不允許 source evaluation 時，coordinator 只建立 bounded zero-intent HOLD trace，不呼叫 stateful source、不建立 `OrderIntent`、不送出 `Order`。當 source evaluation 發生時，source 仍只被呼叫一次，`BotDecision` 由 adapter 正規化成 `TacticalAssessment`，而不是被提升為新的 canonical domain model。

### 3.3 Domain ownership

- `KevinCadencePolicy`：只管理 Kevin 的 re-check、execution-owned trade cooldown、rejection backoff 與 source gate。
- `KevinGoalCoordinator`：協調 Goal、cadence、strategy、execution callback 與 diagnostics lifecycle。
- `GoalAwareRetailExecutionStrategy`：組合 Goal、TacticalAssessment 與 Risk，產生 `ExecutionProposal`。
- `SmartOrderPlanner`：將 urgency/style 映射至既有 MARKET/LIMIT/FOK execution semantics。
- `RiskRecoveryPolicy`：管理 `PAUSED`、bounded defensive maintenance、hysteresis、stable ticks 與 max-pause fallback。
- `OrderBook`：唯一 matching engine。
- `UserAccount` / `AccountLedger`：唯一 writable accounting truth。
- `KevinGoalDiagnostics`：只保存 bounded observation，不改變 market、account、order 或 Goal truth。

## 4. Re-entry Timeline Definition

### 4.1 Canonical episode start

一個 canonical WAIT episode 從以下條件同時成立的 tick 開始：

1. Goal 為 `ACTIVE`；
2. source 已被實際 evaluation；
3. proposal disposition 為 `WAIT`；
4. TacticalAssessment 有意義，但方向與 Goal 不相容；
5. WAIT 保持 zero intent，沒有 execution attempt。

這個定義不把單純 `HOLD`、cadence gate skip、trade cooldown gate skip 或 risk defensive override 誤算成 WAIT episode。

### 4.2 Episode end

episode 的 timeline 依 tick 逐筆保存，直到第一個下列 boundary：

- 第一個 normal `ALLOWED` proposal；
- Goal terminal tick；
- Goal 進入 `PAUSED` 的 risk boundary；
- run horizon 結束。

如果 Goal 在 WAIT 期間進入 `PAUSED`，episode 在該 tick 截止；後續 risk recovery 由 canonical `RiskPauseInterval` 分開計算，不能把整個 PAUSED interval 反算為 tactical cadence delay。

### 4.3 Timestamp definitions

每個 episode 以同一個 tick clock 保存：

| 欄位 | 定義 |
|---|---|
| `firstSourceEligible` | 第一次通過 shared opportunity / cadence eligibility 的 tick |
| `firstSourceEvaluation` | 第一次真正呼叫 source 的 tick |
| `firstCompatibleTactical` | 第一次 source evaluation 同時滿足 Goal 方向與 actionable 的 tick |
| `firstAllowed` | 第一次 normal `ExecutionProposal.ALLOWED` 的 tick |
| `firstIntent` | 第一次產生正數 quantity intent 的 tick |
| `firstAccepted` | 第一次被既有 execution pipeline 接受的 tick |
| `firstFill` | market/FOK 使用同 tick fill；LIMIT 使用 accepted-order lifecycle 的 first fill |
| `goalTerminal` | 既有 Goal state machine 寫入 terminal 的 tick |
| `riskPauseBoundary` | Goal 第一次進入 PAUSED 的 tick |

`firstFill` 不會使用其他 order 的成交事件；LIMIT 必須以同一個 accepted order id 的 lifecycle callback 回填。

## 5. Delay Attribution Taxonomy

以下分類只使用 production trace 已經存在或本階段新增的 passive fields：

| Cause | 定義 | 典型 evidence |
|---|---|---|
| `TACTICAL_RECHECK_DELAY` | normal state 下，re-check deadline 尚未到，source 未被呼叫 | `sourceEvaluated=false`、`recheckNotBeforeTick > tick` |
| `TRADE_COOLDOWN_DELAY` | accepted normal proposal commit 的 execution-owned trade cooldown 尚未到 | `tradeCooldownUntilTick > tick`、source 未 evaluation |
| `REJECTION_BACKOFF_DELAY` | execution rejection/failure 後的 bounded backoff 尚未到 | `rejectionBackoffUntilTick > tick` |
| `RISK_DELAY` | risk active、defensive maintenance、invalid market 或 RiskRecoveryPolicy owned interval | risk state/cause、defensive flag、RiskPauseInterval |
| `EVENT_SUPPRESSION_DELAY` | event gate 暫停或抑制普通 directional execution | `eventActive=true`、event suppression trace |
| `OPEN_ORDER_DELAY` | pending/open order obstruction 使新的 normal execution 不適合進行 | open order count / open-order obstruction |
| `SOURCE_HOLD_DELAY` | source 已 evaluation，但無 actionable proposal、低信心、zero quantity 或 no-op | `sourceEvaluated=true`、HOLD / non-actionable |
| `NO_COMPATIBLE_SIGNAL_DELAY` | source tactical assessment 有意義，但與 Goal 方向不相容 | BUILD+normal BEARISH 或 REDUCE+normal BULLISH |
| `LEGACY_SOURCE_COOLDOWN_DELAY` | baseline legacy source-owned cooldown 阻擋 source evaluation | legacy committed source cooldown |
| `NONE` | 沒有 delay；通常是正常 ALLOWED 或 episode boundary | proposal/execution evidence |

`WAIT` 與 `HOLD` 的分類不混用：WAIT 是 Goal-aware strategy 的正式 proposal disposition；上述 `SOURCE_HOLD_DELAY` 與 cadence/trade gate 則是 HOLD/skip evidence。

## 6. Attribution Precedence

每個 tick 只寫入一個 `primaryDelayCause`，採以下 deterministic precedence：

1. Risk / defensive / invalid-market evidence → `RISK_DELAY`；
2. source 未 evaluation 且 trade deadline active → `TRADE_COOLDOWN_DELAY`；
3. source 未 evaluation 且 re-check 或 rejection deadline active → `REJECTION_BACKOFF_DELAY` 或 `TACTICAL_RECHECK_DELAY`；
4. open-order obstruction → `OPEN_ORDER_DELAY`；
5. event suppression → `EVENT_SUPPRESSION_DELAY`；
6. legacy source-owned cooldown → `LEGACY_SOURCE_COOLDOWN_DELAY`；
7. active Goal WAIT 且 tactical 尚無相容方向 → `NO_COMPATIBLE_SIGNAL_DELAY`；
8. source HOLD / low confidence / zero quantity / non-actionable → `SOURCE_HOLD_DELAY`；
9. normal `ALLOWED` → `NONE`；
10. 其他不明狀態 → diagnostic unknown，不能猜成某一個已知 cause。

這個順序是為了讓 Risk、execution-owned cooldown 與 tactical cadence 不互相重複計數。報告中的 secondary cause 是同一個 run 的 aggregate Pareto 第二名，不是同一 tick 的第二個 label，因此沒有 double attribution。

## 7. Baseline vs Candidate Evaluation Density

### 7.1 Formal 4×1500

| Seed | Baseline source eval / tick | Candidate source eval / tick | Candidate cadence skip | Candidate trade skip |
|---:|---:|---:|---:|---:|
| 42 | 1459 / 1500 = 97.2667% | 1053 / 1500 = 70.2000% | 217 | 186 |
| 1001 | 1461 / 1500 = 97.4000% | 833 / 1500 = 55.5333% | 327 | 291 |
| 20260911 | 1468 / 1500 = 97.8667% | 843 / 1500 = 56.2000% | 310 | 313 |
| 987654 | 1431 / 1500 = 95.4000% | 924 / 1500 = 61.6000% | 209 | 293 |
| **Aggregate** | **5819 / 6000 = 96.9833%** | **3653 / 6000 = 60.8833%** | **1063** | **1083** |

在每一個 run 中，`sourceEvaluations / sourceEligibleTicks = 1.000000`；因此 candidate 的下降主要是 pre-source cadence/trade gating 造成的 under-evaluation，而不是 eligibility 通過後漏掉 source call。4×1500 的 WAIT/source-evaluation 比例約為 baseline 5.93%、candidate 5.61%，沒有證據顯示 WAIT semantics 被刪除；絕對 WAIT observation 下降主要跟 source evaluation 次數下降有關。

### 7.2 Soak 987654×5000

| Metric | Baseline | Candidate |
|---|---:|---:|
| source eligible ticks | 4852 | 2809 |
| source evaluations | 4852 | 2809 |
| evaluation density over all ticks | 97.0400% | 56.1800% |
| source evaluation / eligible | 100.0000% | 100.0000% |
| WAIT decisions | 203 | 171 |
| ALLOWED proposals | 200 | 244 |
| cadence skip | 0 | 878 |
| trade cooldown skip | 0 | 1168 |

這個結果把兩個問題分開：candidate 的 source evaluation density 變低；但在真正被允許 evaluation 的 tick 上沒有額外漏 call。這是後續 under-evaluation 與 re-entry latency tuning 的主要決策依據。

## 8. Tactical Re-check Delay Distribution

candidate soak 的 re-check attribution：

| Metric | Result |
|---|---:|
| re-check due episodes | 37 |
| scheduled delay p50/p95/max | 6 / 6 / 6 ticks |
| first evaluation exactly at due | 36 / 37 |
| first evaluation late | 0 / 37 |
| boundary 前未再 evaluation | 1 / 37 |
| extra-after-due p50/p95/max | 0 / 0 / 0 ticks |
| primary `TACTICAL_RECHECK_DELAY` | 850 / 1143 = 74.365704% |

因此「排程到期後還被額外延遲」不是主要問題。實際問題是：每次 source evaluation 都準時發生，但若 tactical 仍與 Goal 不相容，下一次 evaluation 仍需再等一個 6-tick cadence；在 11 個完整 episode 中反覆累積後，first compatible p50/p95 變成 36/49，first allowed p50/p95 變成 30/42。

## 9. Trade Cooldown Suggested Duration Distribution

### 9.1 All source evaluations

candidate soak 中 source evaluation 回傳正數 suggested cooldown 的樣本為 1,786：

```text
mean=11.1114 | p50=3 | p75=17 | p90=22 | p95=23 | max=86 ticks
```

baseline corresponding samples 為 662：

```text
mean=6.4003 | p50=3 | p75=3 | p90=17 | p95=17 | max=66 ticks
```

candidate 的 source suggestion tail 較長，但 source suggestion 本身不是立即等同於 accepted normal order 的 actual trade cooldown；下節以 accepted execution evidence 為準。

### 9.2 Accepted normal execution

candidate soak 的 accepted normal directional execution 為 230 orders：

```text
suggestedPositive=230 | fallbackUsed=0
suggested / actual duration: p50=3 | p75=3 | p90=22 | p95=23 | max=86 ticks
```

`actualDuration` 與 `suggested` 相同，代表這批資料沒有使用 fallback 取代 source suggestion；external execution-owned commit 的時間點與 trace 可對齊。

## 10. Actual Trade Cooldown Occupancy

candidate soak：

- `activeCooldownTicks = 1448 / 5000 = 28.96%`；
- `tradeSkip = 1168 / 5000 = 23.36%`；
- `maxCooldownRemaining = 86 ticks`；
- 11 個完成的 normal WAIT re-entry interval 內，`TRADE_COOLDOWN_DELAY = 0`。

baseline 的 legacy/source-owned active cooldown 為 3,711/5,000 = 74.22%，但 baseline 與 candidate 的 ownership 不同，不能直接將兩者視為同一種 product policy。candidate trade cooldown 對完整 Goal episode 確實有影響；例如 candidate `goal.34` 有 508 個 trade cooldown blocked ticks，但它不是 11 個正常 WAIT episode 的 primary re-entry cause。

## 11. Rejection Backoff Usage

candidate soak 全部 Goal trace 累計 `REJECTION_BACKOFF_DELAY = 42 ticks`，正式 seed 中以 seed 1001 的 48 ticks 最高；candidate 42/20260911/987654（1500）分別為 3/3/6 ticks。

在 11 個完成的 candidate normal WAIT re-entry interval 中，rejection backoff 沒有被 primary attribution 命中。Goal-level evidence 顯示 rejection backoff 主要出現在一般 execution rejection 的 Goal，例如 `goal.31` 6 ticks、`goal.34` 4 ticks；它不是本次 WAIT re-entry latency 的第一調整槓桿。

## 12. Risk Delay

candidate soak 正常 WAIT re-entry interval 的 `RISK_DELAY` 為 21/1143 = 1.837270%。其中一個 completed episode 的 timeline 出現單一 `RISK_DELAY` tick，因此 wall-clock 25.4545 平均值在扣除 risk-owned tick 後成為 eligible-clock 25.3636；p50/p95 仍為 30/42。

canonical `RiskPauseInterval` evidence：

```text
count=33 | totalDuration=1830 ticks | fallbackCount=1
definition=RiskPauseInterval only; cadence re-check is not a risk interval
```

最長的八個 interval：

| Goal | Start | End | Duration | Cause | Fallback |
|---|---:|---:|---:|---|---|
| `goal.8` | 1127 | 1432 | 305 | `LEGACY_RISK_OVERRIDE` | yes |
| `goal.30` | 3313 | 3497 | 184 | `OPEN_ORDER_OBSTRUCTION` | no |
| `goal.24` | 3055 | 3206 | 151 | `LEGACY_RISK_OVERRIDE` | no |
| `goal.34` | 4558 | 4694 | 136 | `LEGACY_RISK_OVERRIDE` | no |
| `goal.14` | 2355 | 2490 | 135 | `OPEN_ORDER_OBSTRUCTION` | no |
| `goal.4` | 577 | 702 | 125 | `LEGACY_RISK_OVERRIDE` | no |
| `goal.34` | 3993 | 4115 | 122 | `LEGACY_RISK_OVERRIDE` | no |
| `goal.12` | 2144 | 2242 | 98 | `LEGACY_RISK_OVERRIDE` | no |

RiskRecoveryPolicy 仍採 Bounded Defensive Maintenance：原 Goal 保持 `PAUSED`；paused 期間可做受限 defensive maintenance；max-pause 不會自動 Resume、不會轉換 GoalType；只有 risk resolved 且 exposure、open order、hysteresis、stable ticks 條件成立後才可能 resume 原 Goal。

## 13. Event Delay

candidate soak normal WAIT re-entry interval 的 `EVENT_SUPPRESSION_DELAY` 為 72/1143 = 6.299213%。它是可觀測的 market/event-owned delay，不應被自動歸入 tactical re-check。

在 clock 分析中，event ticks 會獨立報告，但 eligible-clock 只扣除 primary `RISK_DELAY`；這是刻意保守的定義，避免把 event 的 product policy 隱藏在一個「消除延遲」後的數字中。candidate 4×1500 及 soak 的 event contribution 差異由 shared market path 決定，並非本階段新增第二次 source evaluation。

## 14. Open-order Delay

11 個 completed normal WAIT re-entry interval 中，`OPEN_ORDER_DELAY = 0`。但 open order 不是全系統不存在：

- canonical pause interval 有 `OPEN_ORDER_OBSTRUCTION`；
- Goal.30 的 open-order hold observation 為 4 ticks；
- ongoing Goal.34 的 open-order hold observation 為 35 ticks；
- candidate source suggestion 的 open-order group：EMPTY 1,171 samples、OPEN 615 samples。

這代表 open order 是完整 Goal duration 的 interaction factor，但不是本次完成 WAIT re-entry samples 的 primary Pareto cause。

## 15. Source HOLD Delay

candidate soak normal WAIT re-entry interval 的 `SOURCE_HOLD_DELAY` 為 29/1143 = 2.537183%。完整 Goal summary 中，HOLD 會出現在 source 已 evaluation 但低信心、不可執行或 zero quantity 的情況；它不建立 normal intent，也不啟動 full trade cooldown。

三種語意保持分離：

- `WAIT`：有意義 tactical assessment，但與 Goal 方向不相容；
- `HOLD`：無可執行 tactical proposal、低信心、不可執行、no-op 或 gate 未放行；
- `RISK_OVERRIDE` / `PAUSED`：RiskRecoveryPolicy 擁有的 bounded defensive path。

## 16. No-compatible-signal Delay

candidate soak normal WAIT re-entry interval 的 `NO_COMPATIBLE_SIGNAL_DELAY` 為 171/1143 = 14.960630%，是第二高的 primary cause。

這個 cause 直接對應產品 sign-off：

- `BUILD_POSITION + normal BEARISH → WAIT`；
- `REDUCE_POSITION + normal BULLISH → WAIT`。

它不是 HOLD、不是 source failure，也不是 `GoalDirectionCompatibility` 被改名後的假 WAIT。新的 Goal-aware path 是由 `GoalAwareRetailExecutionStrategy` 直接組合 Goal、TacticalAssessment、Risk 後產生 `ExecutionProposal.WAIT`。

## 17. WAIT Episode Canonical Traces

### 17.1 Trace shape

每 tick 的 `KevinReentryAttributionTrace` 保存：Goal id/type/state、source eligible/evaluated/action/order type、TacticalBias/actionable/confidence、source reason/suggested/committed cooldown、re-check/trade/rejection deadlines、cadence gate/reason、risk state/cause、defensive/resolved/fallback、event/open-order/aggressive/execution context、proposal disposition/urgency/style/reason code、intent quantity、execution attempted/accepted/failure、submitted order id、immediate/committed fill、cancelled 與 Goal terminal evidence。

trace list 是 bounded：decision/re-entry/actionability/cadence/risk list 皆有上限；accepted-order lifecycle 另有 bounded list。它只保存既有 decision／execution／settlement 結果，不再次呼叫 strategy，不增加 source evaluation，不取用 diagnostics Random。

### 17.2 Episode count

candidate `987654/5000` 的 canonical output header：

```text
WAIT episodes observed=37 | completed normal ALLOWED=11
definition=WAIT source decision through first normal ALLOWED, terminal, or PAUSED boundary
```

### 17.3 All 11 completed candidate WAIT episodes

以下為 canonical output 的完整 11 筆；timeline 使用 run-length encoding。`-1` 代表截至 run horizon 尚未發生，`NONE` 代表該 tick 已進入正常 ALLOWED。

1. `goal.2 / REDUCE_POSITION`：WAIT 473；eval 479；compatible 509；allowed/accepted/fill 509；terminal 512。`473:NO_COMPATIBLE_SIGNAL_DELAY; 474-478:TACTICAL_RECHECK_DELAY; 479:NO_COMPATIBLE_SIGNAL_DELAY; 480-484:TACTICAL_RECHECK_DELAY; 485:NO_COMPATIBLE_SIGNAL_DELAY; 486-490:TACTICAL_RECHECK_DELAY; 491:NO_COMPATIBLE_SIGNAL_DELAY; 492-496:TACTICAL_RECHECK_DELAY; 497:NO_COMPATIBLE_SIGNAL_DELAY; 498-502:TACTICAL_RECHECK_DELAY; 503:NO_COMPATIBLE_SIGNAL_DELAY; 504-508:TACTICAL_RECHECK_DELAY; 509:NONE`。
2. `goal.3 / REDUCE_POSITION`：WAIT 513；eval 519；compatible 522；allowed/accepted/fill 522；terminal 528。`513:NO_COMPATIBLE_SIGNAL_DELAY; 514-518:TACTICAL_RECHECK_DELAY; 519-521:SOURCE_HOLD_DELAY; 522:NONE`。
3. `goal.13 / REDUCE_POSITION`：WAIT 2249；eval 2255；compatible 2281；allowed/accepted/fill 2281；terminal 2306。`2249:NO_COMPATIBLE_SIGNAL_DELAY; 2250-2254:TACTICAL_RECHECK_DELAY; 2255:NO_COMPATIBLE_SIGNAL_DELAY; 2256-2260:TACTICAL_RECHECK_DELAY; 2261:NO_COMPATIBLE_SIGNAL_DELAY; 2262-2266:TACTICAL_RECHECK_DELAY; 2267:NO_COMPATIBLE_SIGNAL_DELAY; 2268-2272:TACTICAL_RECHECK_DELAY; 2273:NO_COMPATIBLE_SIGNAL_DELAY; 2274-2278:TACTICAL_RECHECK_DELAY; 2279-2280:SOURCE_HOLD_DELAY; 2281:NONE`。
4. `goal.14 / BUILD_POSITION`：WAIT 2511；eval 2517；compatible 2524；allowed/accepted/fill 2524；terminal 2524。`2511:NO_COMPATIBLE_SIGNAL_DELAY; 2512-2516:TACTICAL_RECHECK_DELAY; 2517-2523:SOURCE_HOLD_DELAY; 2524:NONE`。
5. `goal.22 / REDUCE_POSITION`：WAIT 2845；eval 2851；compatible 2875；allowed/accepted/fill 2875；terminal 2926。`2845:NO_COMPATIBLE_SIGNAL_DELAY; 2846-2850:TACTICAL_RECHECK_DELAY; 2851:NO_COMPATIBLE_SIGNAL_DELAY; 2852-2856:TACTICAL_RECHECK_DELAY; 2857:NO_COMPATIBLE_SIGNAL_DELAY; 2858-2862:TACTICAL_RECHECK_DELAY; 2863:NO_COMPATIBLE_SIGNAL_DELAY; 2864-2868:TACTICAL_RECHECK_DELAY; 2869:NO_COMPATIBLE_SIGNAL_DELAY; 2870-2874:TACTICAL_RECHECK_DELAY; 2875:NONE`。
6. `goal.22 / REDUCE_POSITION`：WAIT 2887；eval 2893；compatible 2923；allowed/accepted/fill 2923；terminal 2926。`2887:NO_COMPATIBLE_SIGNAL_DELAY; 2888-2892:TACTICAL_RECHECK_DELAY; 2893:NO_COMPATIBLE_SIGNAL_DELAY; 2894-2898:TACTICAL_RECHECK_DELAY; 2899:NO_COMPATIBLE_SIGNAL_DELAY; 2900-2904:TACTICAL_RECHECK_DELAY; 2905:NO_COMPATIBLE_SIGNAL_DELAY; 2906-2910:TACTICAL_RECHECK_DELAY; 2911:NO_COMPATIBLE_SIGNAL_DELAY; 2912-2916:TACTICAL_RECHECK_DELAY; 2917:NO_COMPATIBLE_SIGNAL_DELAY; 2918-2922:TACTICAL_RECHECK_DELAY; 2923:NONE`。
7. `goal.23 / REDUCE_POSITION`：WAIT 2927；eval 2933；compatible 2957；allowed/accepted/fill 2957；terminal 3006。`2927:NO_COMPATIBLE_SIGNAL_DELAY; 2928-2932:TACTICAL_RECHECK_DELAY; 2933:NO_COMPATIBLE_SIGNAL_DELAY; 2934-2938:TACTICAL_RECHECK_DELAY; 2939:NO_COMPATIBLE_SIGNAL_DELAY; 2940-2944:TACTICAL_RECHECK_DELAY; 2945:NO_COMPATIBLE_SIGNAL_DELAY; 2946-2950:TACTICAL_RECHECK_DELAY; 2951:NO_COMPATIBLE_SIGNAL_DELAY; 2952-2956:TACTICAL_RECHECK_DELAY; 2957:NONE`。
8. `goal.23 / REDUCE_POSITION`：WAIT 2960；eval 2966；compatible 2972；allowed/accepted/fill 2972；terminal 3006。`2960:NO_COMPATIBLE_SIGNAL_DELAY; 2961-2965:TACTICAL_RECHECK_DELAY; 2966:NO_COMPATIBLE_SIGNAL_DELAY; 2967-2971:TACTICAL_RECHECK_DELAY; 2972:NONE`。
9. `goal.23 / REDUCE_POSITION`：WAIT 2975；eval 2981；compatible 3002；allowed/accepted 3002；fill -1；terminal 3006。`2975:NO_COMPATIBLE_SIGNAL_DELAY; 2976-2980:TACTICAL_RECHECK_DELAY; 2981:NO_COMPATIBLE_SIGNAL_DELAY; 2982-2986:TACTICAL_RECHECK_DELAY; 2987:NO_COMPATIBLE_SIGNAL_DELAY; 2988-2992:TACTICAL_RECHECK_DELAY; 2993:NO_COMPATIBLE_SIGNAL_DELAY; 2994-2998:TACTICAL_RECHECK_DELAY; 2999-3001:SOURCE_HOLD_DELAY; 3002:NONE`。
10. `goal.24 / REDUCE_POSITION`：WAIT 3007；eval 3013；compatible 3049；allowed/accepted 3049；fill -1；terminal 3206。`3007:NO_COMPATIBLE_SIGNAL_DELAY; 3008-3012:TACTICAL_RECHECK_DELAY; 3013:NO_COMPATIBLE_SIGNAL_DELAY; 3014-3018:TACTICAL_RECHECK_DELAY; 3019:NO_COMPATIBLE_SIGNAL_DELAY; 3020-3024:TACTICAL_RECHECK_DELAY; 3025:NO_COMPATIBLE_SIGNAL_DELAY; 3026-3030:TACTICAL_RECHECK_DELAY; 3031:NO_COMPATIBLE_SIGNAL_DELAY; 3032-3036:TACTICAL_RECHECK_DELAY; 3037:NO_COMPATIBLE_SIGNAL_DELAY; 3038-3042:TACTICAL_RECHECK_DELAY; 3043:NO_COMPATIBLE_SIGNAL_DELAY; 3044-3048:TACTICAL_RECHECK_DELAY; 3049:NONE`。
11. `goal.27 / REDUCE_POSITION`：WAIT 3264；eval 3270；compatible 3277；allowed/accepted 3277；fill -1；terminal 3305。`3264:NO_COMPATIBLE_SIGNAL_DELAY; 3265-3269:TACTICAL_RECHECK_DELAY; 3270:NO_COMPATIBLE_SIGNAL_DELAY; 3271-3275:TACTICAL_RECHECK_DELAY; 3276:RISK_DELAY; 3277:NONE`。

## 18. Candidate 11 WAIT Episode Review

上述 11 筆的共同結構是「source evaluation 準時，但 compatible tactical 出現得晚」：

- 10/11 episode 在第一次 re-check due tick 就重新 evaluation；
- 多數 interval 交替出現 1 tick `NO_COMPATIBLE_SIGNAL_DELAY` 與 5 ticks `TACTICAL_RECHECK_DELAY`；
- 只有 episode 2、3、4、9 在最後 compatible 前出現 source HOLD；
- 只有 episode 11 出現單一 risk tick；沒有 episode 在 normal WAIT interval 內被 trade cooldown、rejection backoff 或 open order primary block；
- 8/11 有 first fill evidence；3/11 在 5000 tick horizon 前尚無同一 accepted order 的 fill。

這支持「優先檢查 tactical re-check cadence」而不是先改 trade cooldown 或 fill lifecycle。

## 19. Wall-clock vs Eligible-clock Latency

candidate soak 的 completed WAIT episodes：

| Clock | Samples | Mean | p50 | p75 | p90 | p95 | Max |
|---|---:|---:|---:|---:|---:|---:|---:|
| wall-clock | 11 | 25.4545 | 30 | 36 | 36 | 42 | 42 |
| eligible-clock | 11 | 25.3636 | 30 | 36 | 36 | 42 | 42 |

eligible-clock 只扣除 1 個 primary `RISK_DELAY` tick；event 沒有被靜默扣除，因為 event 是可獨立決策的 product delay。兩者 p50/p95 不變，表示 candidate re-entry tail 不是由 risk pause interval 膨脹出來。

對照 baseline soak：wall-clock p50/p95 = 12/39，eligible-clock p50/p95 = 12/39；baseline 的 eligible mean 為 17.1905，candidate 為 25.3636。這個差異與 candidate 6-tick repeated re-check interval 一致。

## 20. Goal Episode Attribution

candidate soak 共觀察 34 個 Kevin Goal episode；Goal id 仍由既有 Goal coordinator 建立，沒有新增第二個 Goal、沒有建立 tactical signal Goal。Goal summary 的 `fills` 是 fill-bearing trace observations，不是去重後的 transaction count；settled progress 使用 actionability/settlement-side trace 的 settled holdings observation，不使用 unrealized holdings。

代表性的 Goal-level attribution：

| Goal | Type | Duration | Source eval | Cadence | Trade cooldown | Rejection | Risk | Event | Open order | Settled progress |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `goal.1` | BUILD | 471 | 283 | 20 | 150 | 0 | 172 | 6 | 18 | 10612 |
| `goal.8` | BUILD | 828 | 689 | 85 | 35 | 4 | 362 | 290 | 16 | 0 |
| `goal.14` | BUILD | 217 | 163 | 55 | 0 | 0 | 140 | 4 | 0 | 0 |
| `goal.24` | REDUCE | 199 | 160 | 35 | 4 | 0 | 151 | 0 | 1 | 1354 |
| `goal.30` | BUILD | 433 | 335 | 45 | 50 | 0 | 230 | 75 | 4 | 0 |
| `goal.34` | BUILD | 1038+ | 456 | 35 | 508 | 4 | 302 | 117 | 35 | 0 |

`goal.34` 尚未在 5000 tick horizon terminal，因此 duration 標示為 `1038+`。它顯示 full Goal duration 可以是 mixed attribution：trade cooldown、risk、event、open order 都可能主導；這不能反向改寫 11 個已完成 WAIT re-entry interval 的 primary root cause。

## 21. Accepted LIMIT Lifecycle

candidate soak 的 accepted normal LIMIT lifecycle：

- accepted normal LIMIT：215；
- closed：214；
- run end 仍 open：1；
- fallback cooldown：0；
- lifecycle fields：order id、accepted tick、Goal/type、side/order type、quantity/price、urgency/style、proposal disposition、source suggested cooldown、committed deadline、first fill tick、committed fill volume、terminal tick/state。

LIMIT 的 first fill 只由同一 order id 的既有 OrderBook settlement/cancellation callback 回填；沒有用別的 order 的成交作 fallback。這使 episode 9～11 的 `firstFill=-1` 可以被保留為「截至 horizon 尚未成交」，而非錯誤地標記為已成交。

## 22. Trade Cooldown vs Pending-order Lifetime

candidate normal accepted LIMIT 的 cooldown 與 pending lifetime 比較：

| | Count |
|---|---:|
| closed normal accepted LIMIT | 214 |
| cooldown duration > pending lifetime | 77 |
| ratio | **35.9813%** |

baseline corresponding result 為 50/171 = 29.24%。candidate 的 77/214 是重要的 lifecycle mismatch signal：如果產品希望 pending order 被 fill/cancel 後立即重新評估，下一階段應考慮 cap/clamp 或 early release。但本階段不能因這個全 Goal signal 就宣稱它造成 WAIT episode latency，因為 11 個 completed WAIT interval 的 `TRADE_COOLDOWN_DELAY` primary count 是 0。

## 23. Source Suggested Cooldown × Goal

以 candidate soak accepted normal directional orders 為主要 tuning evidence：

| Goal | Samples | Mean | p50 | p75 | p95 | Max |
|---|---:|---:|---:|---:|---:|---:|
| BUILD_POSITION | 181 | 7.9890 | 3 | 3 | 23 | 86 |
| REDUCE_POSITION | 49 | 4.1837 | 3 | 3 | 16 | 30 |

BUILD 的 tail 明顯長於 REDUCE；但兩者 median 都是 3。這表示若 Phase2B.3.2D 要處理 cooldown mismatch，應按 Goal type 分層觀測，不能用單一平均值覆蓋兩種不同的 position intent。

## 24. Source Suggested Cooldown × Style / Order Type

### 24.1 Accepted normal orders

| Dimension | Samples | Mean | p50 | p75 | p95 | Max |
|---|---:|---:|---:|---:|---:|---:|
| `AGGRESSIVE` | 15 | 8.8667 | 3 | 20 | 30 | 30 |
| `NORMAL` | 213 | 7.0986 | 3 | 3 | 22 | 86 |
| `PASSIVE` | 2 | 3.0000 | 3 | 3 | 3 | 3 |
| `LIMIT` | 215 | 7.0605 | 3 | 3 | 22 | 86 |
| `MARKET` | 15 | 8.8667 | 3 | 20 | 30 | 30 |
| `FOK` | 0 accepted normal orders | — | — | — | — | — |

`ExecutionStyle` 並非只供 diagnostics 顯示：既有 SmartOrderPlanner 將 style/urgency 映射到 LIMIT/MARKET/FOK execution semantics。這個 run 沒有 accepted normal FOK，但 source evaluation group 有 25 個 FOK suggestion：p50/p75/p95/max = 16/19/23/23；因此 FOK evidence 可在後續 run 觀測，不能用 zero accepted sample 假設 FOK 行為。

### 24.2 Source-evaluation context

candidate soak 中正數 source suggestion 1,786 的 context 分布：

- Goal：BUILD 1,281（p50/p95/max = 15/22/86）、REDUCE 505（3/23/30）；
- Style：AGGRESSIVE 15、NORMAL 227、PASSIVE 173、DEFENSIVE 1,371；
- Order type：FOK 25、LIMIT 1,411、MARKET 350；
- Event：ACTIVE 1,680、INACTIVE 106；
- Risk：ACTIVE 567、FALLBACK 7、NORMAL 1,119、RECOVERING 49、RESOLVED 44；
- Open order：EMPTY 1,171、OPEN 615。

`DEFENSIVE` 是 risk-owned context，不應和 normal accepted `NORMAL/PASSIVE/AGGRESSIVE` style 混為同一個 trade cooldown product target。

## 25. Attribution Pareto

candidate soak normal WAIT re-entry interval 的 deterministic Pareto：

| Rank | Cause | Ticks | Share |
|---:|---|---:|---:|
| 1 | `TACTICAL_RECHECK_DELAY` | 850 | 74.365704% |
| 2 | `NO_COMPATIBLE_SIGNAL_DELAY` | 171 | 14.960630% |
| 3 | `EVENT_SUPPRESSION_DELAY` | 72 | 6.299213% |
| 4 | `SOURCE_HOLD_DELAY` | 29 | 2.537183% |
| 5 | `RISK_DELAY` | 21 | 1.837270% |
| 6 | `TRADE_COOLDOWN_DELAY` | 0 | 0% |
| 7 | `REJECTION_BACKOFF_DELAY` | 0 | 0% |
| 8 | `OPEN_ORDER_DELAY` | 0 | 0% |

baseline corresponding normal WAIT interval 的最大 cause 是 `LEGACY_SOURCE_COOLDOWN_DELAY` 699/970 = 72.061856%；candidate 已經把 source cooldown ownership 與 cadence 分離，所以不能把 baseline label 直接拿來替代 candidate attribution。

## 26. 4×1500 Results

以下使用本階段 canonical WAIT episode definition；舊的 Phase2B.3.2B A/B metric 仍保留作 compatibility evidence，但不覆蓋本報告的 canonical attribution。

| Seed | Mode | Source density | WAIT episodes / completed | Re-entry p50/p95 | Cadence skip | Trade skip |
|---:|---|---:|---:|---:|---:|---:|
| 42 | Baseline | 97.2667% | 9 / 7 | 15 / 35 | 0 | 0 |
| 42 | Candidate | 70.2000% | 10 / 5 | 6 / 35 | 217 | 186 |
| 1001 | Baseline | 97.4000% | 21 / 15 | 9 / 24 | 0 | 0 |
| 1001 | Candidate | 55.5333% | 15 / 11 | 12 / 42 | 327 | 291 |
| 20260911 | Baseline | 97.8667% | 11 / 8 | 7 / 30 | 0 | 0 |
| 20260911 | Candidate | 56.2000% | 11 / 3 | 36 / 42 | 310 | 313 |
| 987654 | Baseline | 95.4000% | 17 / 14 | 12 / 39 | 0 | 0 |
| 987654 | Candidate | 61.6000% | 10 / 2 | 9 / 36 | 209 | 293 |

結果跨 seed 不穩定：candidate 有些 seed 的 p50 變好，但 p95 與 completed episode 數量仍受 source density 與 market/event path 影響。因此不能以單一 seed 宣告 tuning 成功，下一階段必須保留同一組 4×1500 + soak gate。

## 27. 5000 Soak Results

`seed=987654 / 5000 ticks`：

| Metric | Baseline | Candidate |
|---|---:|---:|
| WAIT episodes | 39 | 37 |
| completed normal WAIT re-entry | 21 | 11 |
| source evaluations | 4852 | 2809 |
| source density | 97.0400% | 56.1800% |
| WAIT decisions | 203 | 171 |
| ALLOWED proposals | 200 | 244 |
| accepted orders | 880 | 809 |
| rejected orders | 16 | 25 |
| active cooldown ticks | 3711 | 1448 |
| cadence skip | 0 | 878 |
| trade skip | 0 | 1168 |
| rejection backoff ticks | 0 | 42 |
| re-entry p50/p95 | 12 / 39 | 30 / 42 |
| normal LIMIT closed/open | 171 / 1 | 214 / 1 |
| cooldown > pending lifetime | 50 / 171 | 77 / 214 |

shared market audit：baseline market transactions 22,248、other Retail fills 1,363、end price 7.92；candidate market transactions 21,648、other Retail fills 1,557、end price 8.94。這些是 shared market path 的觀察，不是本階段 activation pass criterion；其他 Retail 不應被要求與 candidate 產生相同輸出。

## 28. Other Retail Audit

candidate cadence gate 只掛在 Kevin coordinator；其他 Retail 仍使用既有 legacy strategy / execution path。4×1500 與 soak 中 other Retail fills 會因 Kevin order flow 改變 shared OrderBook liquidity 而自然不同，這是預期的 coupled market effect，不是其他 Retail 被改寫。

本階段未對其他 Retail 建立 shadow strategy call、未增加其他 source evaluation，也未改變其 goal/strategy/relationship/belief/memory model。檢查結果仍滿足：其他 Retail 不進入 Kevin private Goal/Tactical/Risk diagnostics，且所有成交仍由同一個 OrderBook settlement path 完成。

## 29. Determinism

candidate `seed=42 / 1500 ticks` 執行兩次：

```text
result=PASS
trace hash=05cda0f20a54218c
state hash=277d5c34fca33bdb
```

比較項目：

- Kevin state sequence 完全相同；
- canonical actionability trace 完全相同；
- re-entry attribution 是既有 trace 的 deterministic projection；
- diagnostics 沒有新增 Random draw；
- 沒有 shadow strategy call 或額外 source evaluation。

## 30. Hard Invariants

本階段 support harness 與 full Maven test 均保留下列 invariants：

- `OrderBook` 是唯一 matching engine；attribution 不撮合、不建立第二個 book。
- `UserAccount` / `AccountLedger` 是唯一 writable accounting truth；attribution 只讀取結果。
- Price 只能由實際成交改變；本階段沒有新增 price write path。
- Account cash/stocks 不得為負；market inventory、total cash conservation 檢查通過。
- `actor.kevin` stable identity 不變，仍使用既有 RetailInvestorAI；沒有新增第二個 Trader、Account 或 Portfolio。
- Goal progress 只使用 settled holdings observation，不使用 pending order 或 unrealized fill 推進 Goal。
- 每 tick 一次 coordinator decision observation；沒有同一 tick 第二次 Kevin strategy cycle。
- 每個 source-eligible tick 至多一次 source evaluation；candidate `sourceEvaluations == strategyCycles`，且 `sourceEvalOverEligible=1.000000`。
- WAIT 必須 zero intent、無 execution attempt、無 accepted order、無 full trade cooldown commit。
- Risk pause 只使用 canonical `RiskPauseInterval`；cadence re-check 不被偽裝成 risk interval。
- Risk max-pause fallback 保持 `Goal PAUSED + bounded defensive maintenance + explicit diagnostics`，不自動 Resume、不轉 GoalType。
- 其他 Retail 維持 legacy；不共享 Kevin private Goal/Tactical/Risk state。
- private Goal / Tactical / Risk / cadence trace 不寫入正式 UI projection。
- 三種 rollback mode 仍存在：`LEGACY`、`PHASE2B_COMPATIBILITY`、`PHASE2B2_GOAL_AWARE`。

## 31. Root Cause Verdict

### Primary

**`TACTICAL_RECHECK_TOO_LONG`**。

證據鏈：

1. re-check due p50/p95 = 6/6；
2. due 後 extra p50/p95/max = 0/0/0；
3. 36/37 episode 在 due tick evaluation；
4. repeated 6-tick re-check 產生 850/1143 = 74.37% primary delay；
5. first compatible tactical p50/p95 = 36/49，而 first source evaluation p50/p95 = 6/6。

### Secondary structural risk

完整 Goal episode 的 secondary risk 是 **`LEGACY_SUGGESTED_COOLDOWN_MISMATCH`**：accepted normal LIMIT 有 35.98% 的 committed cooldown 長於 pending lifetime，應在後續 separately gated tuning 中驗證 cap/clamp 或 early release；但在本次 11 個 completed WAIT re-entry samples 中不是 primary delay。

### Not selected

- `TRADE_COOLDOWN_TOO_LONG`：不能作為 normal WAIT re-entry primary，因 interval count 為 0；但 full Goal occupancy 仍需後續處理。
- `OPEN_ORDER_INTERACTION`：存在於 full Goal/risk trace，completed WAIT interval count 為 0。
- `RISK_DOMINATED`：canonical risk total 有 1,830 ticks，但 completed WAIT re-entry 的 risk share 僅 1.84%。
- `EVENT_DOMINATED`：6.30%，不是第一 cause。
- `SOURCE_SIGNAL_SCARCITY`：no-compatible signal 是 14.96% secondary，但 source evaluation at due 並未缺失。
- `MIXED`：只適合描述 full Goal duration，不適合覆蓋本節的 canonical WAIT re-entry root cause。
- `NO_TUNING_REQUIRED`：candidate p50 從 12 增至 30，且 source density 下降，不符合 no-action 結論。

## 32. Candidate Tuning Options

本節只提出下一階段可測試的選項，**本階段沒有實作任何一項**。

### Option 1 — Tactical re-check interval

針對 primary `TACTICAL_RECHECK_TOO_LONG`，以受控 variants 驗證較短 interval 是否改善 first-compatible、first-allowed p50/p95，同時監控 source load、same-signal repeat、fill density、market coupling 與 invariants。這是本報告的第一推薦。

### Option 2 — Source cooldown duration

不直接改 source strategy 的 suggestion；若產品 sign-off 要測試，必須在 external commit boundary 以明確 policy variant 驗證，且保留 source suggestion 與 committed duration 的雙欄位。因本次 normal WAIT interval 的 trade cooldown count 為 0，這不是第一調整槓桿。

### Option 3 — Cap / clamp

針對 max 86 與 77/214 pending-lifetime mismatch，評估 bounded cap 或按 order lifecycle 的 clamp。必須先定義 cap owner、accepted LIMIT 是否仍可正常等待、以及 cap 是否破壞 execution safety；不可把 cap 偷渡成 diagnostics-only enum。

### Option 4 — Early release

在 fill/cancel/terminal lifecycle 明確完成後釋放 execution-owned cooldown。此選項需要和 OrderBook、open-order state、rejection backoff、hysteresis 一起測試，不能只由 tactical signal 單獨觸發。

### Option 5 — Mixed minimal

先只調整 re-check，保留 trade cooldown 3 與 source suggestion；若 lifecycle evidence 仍超過 product target，再以獨立 cap 或 early-release variant 驗證。此選項的好處是把 primary cadence effect 與 secondary cooldown effect 分開。

**推薦順序：Option 1 → Option 5 的 lifecycle follow-up；Option 3/4 需另行 sign-off。Option 2 不得在沒有 attribution evidence 的情況下先改 source。**

## 33. Product Target Bands

以下全部標記為 **`PROPOSED FOR SIGN-OFF`**，不是本階段正式 threshold，也沒有寫入 default：

| Product metric | Proposed band | Current candidate evidence | Status |
|---|---|---:|---|
| first source evaluation after due | due tick，extra-after-due p95 = 0 | 36/37 at due，extra p95=0 | `PROPOSED FOR SIGN-OFF` |
| normal WAIT re-entry p50 | 12–24 ticks | 30 | `PROPOSED FOR SIGN-OFF` |
| normal WAIT re-entry p95 | ≤42 ticks | 42 | `PROPOSED FOR SIGN-OFF` |
| source evaluation density | 60–75% over all ticks，並維持 eligible=100% | 56.18% soak；4× range 55.53–70.20% | `PROPOSED FOR SIGN-OFF` |
| accepted normal cooldown p50 | 3–6 ticks | 3 | `PROPOSED FOR SIGN-OFF` |
| accepted normal cooldown p95 | ≤23 ticks，max 需另定 policy | 23，max 86 | `PROPOSED FOR SIGN-OFF` |
| cooldown > pending lifetime | ≤10% | 35.98% | `PROPOSED FOR SIGN-OFF` |
| WAIT zero-intent rate | 100% | 100% in support assertion | `PROPOSED FOR SIGN-OFF` |
| source evaluation per eligible tick | exactly one | 100% | `PROPOSED FOR SIGN-OFF` |

這些 band 必須由產品企劃與技術 owner sign-off 後才可成為 Phase2B.3.2D 的 acceptance threshold。尤其 source density band 與 p50 band 目前同時顯示 candidate 仍需調整，不能將 current evidence 當成已批准目標。

## 34. Recommended Phase2B.3.2D

下一階段建議為 **Controlled Cadence Tuning & Re-validation**：

1. 先只做 tactical re-check interval 的明確 variants；
2. 保持 trade cooldown fallback `3`、rejection backoff `3`、source suggested cooldown、default `LEGACY` 不變；
3. 每個 variant 重跑同一組 4×1500 + 987654×5000；
4. 重跑 seed 42 determinism twice；
5. 使用本報告的 canonical episode definition、attribution precedence、LIMIT lifecycle 與 RiskPauseInterval trace；
6. 通過 product sign-off band 後，才 separately test Option 3/4；
7. 若 cadence variant 讓 source density 或市場 coupling 失控，立即回到 candidate profile，不修改 legacy/compatibility path。

Phase2B.3.2D 不應直接把任何 candidate variant 設為 product default，也不應跳過 baseline comparison。

## 35. Default LEGACY

產品 default 維持 **`LEGACY`**。`PHASE2B_COMPATIBILITY` 與 `PHASE2B2_GOAL_AWARE` 均仍可由 mode wiring 選擇；candidate cadence 是 Kevin-only、explicit opt-in，不會因本報告自動變成 default。

## 36. Phase2C NOT STARTED

**Phase2C：NOT STARTED。**

本階段沒有開始 Belief、Memory、Relationship，也沒有新增其他 named actor 的 strategy migration。

### Validation execution note

由於專案工作樹中已存在上一階段的 validation test classes，必要的 `mvn -q test` 會將它們作為既有 regression suite 一併執行；那些 test output 不代表本階段重新啟動 Phase2B.3 formal activation gate。本階段沒有新增 activation gate orchestration、沒有執行 parameter variants，最後 activation decision 仍保留給後續階段。

## Git diff summary

### Phase2B.3.2C attribution 增量

新增／修改的實際 classes 與 artifact：

- 新增 `StockMainAction.model.agent.KevinReentryDelayCause`：primary delay taxonomy。
- 新增 `StockMainAction.model.agent.KevinAcceptedOrderTrace`：accepted LIMIT order bounded lifecycle。
- 新增 `StockMainAction.model.agent.KevinReentryAttributionTrace`：per-tick deterministic attribution projection。
- 修改 `KevinGoalDiagnostics` / `KevinGoalDiagnosticsSnapshot`：bounded re-entry、accepted-order、lifecycle 與 pause evidence。
- 修改 `KevinGoalCoordinator`：在既有 goal-aware decision / execution / settlement callback 後記錄 attribution，不增加 strategy call。
- 修改 `KevinCadencePolicySupportRunTest`：加入 4×1500、5000 soak、re-check due/extra、wall/eligible clock、accepted lifecycle、goal attribution、Pareto 與 canonical WAIT review assertions/output。
- 新增本報告：`docs/implementation/phase-2b32c-cadence-duration-attribution-plan.md`。

### 明確未變更

- 6/3/3 candidate threshold 未變更；
- source suggested cooldown 未變更；
- product default 未變更；
- Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三種 rollback mode 未刪除；
- 沒有開始 Phase2B.3 activation gate 或 Phase2C。

工作樹中 Phase1～Phase2B.3.2B 的既有 migration changes 仍保留；本階段沒有 reset、revert、清理或覆蓋使用者既有變更。`git diff --check` 僅有既存的 line-ending warning，沒有 whitespace error。
