# Phase2C.5.2 — Open Order Semantics & Shadow Lifetime Reconciliation 實作報告

日期：2026-09-14  
Phase：Phase2C.5.2  
Actor：`actor.lao_wang` only  
Branch：`codex/phase2b2-goal-aware-tactical-strategy`  
結論：**Phase2C.5.2 PASS；Shadow V1 ACCEPT_SHADOW；GOAL_AWARE NOT ACTIVATED**

## 1. 執行範圍與決策

本階段只處理兩個已簽核的 reconciliation 問題：

1. 釐清 `OPEN_ORDER_OBSTRUCTION` 是 account candidate、實際 execution gate，還是 shadow
   Goal cognition 的阻塞原因。
2. 釐清 shadow Goal 的 proposal、activation、terminal 與 lifetime timestamp 語意。

本階段沒有調整 Cognitive V1 proposition、Belief extractor、support/contradiction threshold、
cooldown、activation threshold、tactical policy 或任何其他 actor。`GOAL_AWARE` 沒有被啟用，
也沒有開始 Phase2C.6 的正式 activation gate。

最終採用的 semantic decision 是：

- open order 是 execution pressure / diagnostic boundary，不是新的 shadow Goal candidate
  obstruction；
- actual Retail execution 保留既有 `snapshot.openOrderCount() >= 3` gate；
- working order 僅指 `NEW`、`OPEN`、`PARTIALLY_FILLED` 且 remaining quantity > 0；
- `FILLED`、`CANCELLED`、`REJECTED` 或 remaining quantity = 0 不計入 obstruction；
- shadow Goal proposal 不建立 Goal-to-order ownership link，不以 BUY/SELL side 推論 Goal
  歸屬；
- proposal tick `T` 形成 decision，`createdTick`／`activationTick` 為 `T+1`，active
  lifetime 使用 terminal tick exclusive 的差值；
- Shadow V1 的 canonical metrics 可接受為 observe-only characterization evidence，但不具備
  `GOAL_AWARE` activation authority。

## 2. 目前實際 source audit

本次核對的 runtime source of truth 如下：

| 領域 | 實際責任 | Phase2C.5.2 結果 |
|---|---|---|
| Matching | `OrderBook` | 沒有修改；仍是唯一 matching engine |
| Account | `UserAccount`／`AccountLedger` | 沒有修改；仍是唯一 writable accounting truth |
| Owner open orders | `StockMarketModel.laoWangOpenOrders` | 以同一個 `investor` instance identity 從 `OrderBook` buy/sell snapshots 過濾 |
| Shadow detail projection | `OwnerOpenOrderDiagnostic` | 僅傳入 Lao Wang 自己的 immutable diagnostic rows；保留 order status/side/type/price/remaining |
| Open-order semantic | `OpenOrderExecutionAssessment` | 分離 shadow candidate eligibility、legacy obstruction diagnostic 與 actual Retail gate |
| Actual Retail pre-decision | `RetailInvestorAI.prepareBotExecution` | 保留既有 `openOrderCount >= 3`、refresh/cancel、return false 行為 |
| Shadow Goal lifecycle | `LaoWangGoalDecisionCoordinator` | 仍是唯一 lifecycle mutation owner；open order 不再被新 shadow path 當作 candidate gate |
| Career/public UI | 無 | private Goal、Belief、order detail 與 shadow trace 沒有接入正式 UI |

`OrderBook.getBuyOrders()`／`getSellOrders()` 提供的是觀測用 snapshot；本階段沒有新增第二個
order book、沒有直接改 price、沒有自行撮合，也沒有讓 shadow runtime 送單或撤單。

## 3. 實際新增／修改 classes

### 3.1 Open-order reconciliation domain

- 新增 `OwnerOpenOrderDiagnostic`：以 actor identity 過濾的 order diagnostic projection；
  非 owner row 不可進入 owner metrics。
- 新增 `OpenOrderExecutionAssessment`：保存 active own order count、BUY/SELL count、pending
  shares、legacy candidate obstruction flag、actual Retail gate flag 與 terminal/zero/foreign
  observation counters。
- 新增 `OpenOrderEpisodeEndReason`：`FILLED`、`CANCELLED`、`REJECTED`、
  `REMOVED_FROM_ACTIVE_BOOK_UNOBSERVED`、`OPEN_AT_SNAPSHOT`、`UNKNOWN`。
- 新增 `OpenOrderObstructionEpisode`：保存 episode interval、candidate/Belief attribution
  snapshot、representative order execution state、partial-fill progression 與 end reason。
  它是 episode-start 的 shadow snapshot 與代表性 working order，不是第二份 order history，
  也不是 Goal-to-order ownership link。
- 新增 `NoGoalObstructionOverlap`：只記錄 NO_GOAL episode 與 open-order obstruction 的時間
  overlap，不宣稱因果。
- 新增／演進 `OpenOrderReconciliationSnapshot`：提供 bounded samples、exact obstruction tick
  count、episode count、exact global longest episode、NO_GOAL overlap、terminal filtering 與
  summary fallback diagnostics。
- 新增 package-private `LaoWangGoalShadowOpenOrderDiagnostics`：bounded streaming collector，
  不讀取或修改 `OrderBook`，只消費 runtime 提供的 immutable owner detail。
- `ObservedOrderStatus` 新增 `working()`／`terminal()`；`ObservedOrderSide` 增加
  `UNKNOWN`，使缺乏 detail 的 legacy compatibility snapshot 不會偽造 side attribution。

### 3.2 Shadow runtime／lifetime integration

- `GoalShadowTrace` 增加 `OpenOrderExecutionAssessment`；保留舊 constructor 供 compatibility
  callers 使用。
- `GoalShadowDiagnosticsSnapshot` 增加 `OpenOrderReconciliationSnapshot`；保留舊 constructor。
- `LaoWangGoalShadowDiagnostics` 擁有 open-order collector/reset，並把新 detail projection
  傳入 collector。
- `LaoWangGoalShadowAttributionDiagnostics` 改為把 open order obstruction 當 execution
  pressure attribution，而不是新 path 的 candidate failure。
- `LaoWangGoalShadowRuntime`、`LaoWangRuntime` 與 `StockMarketModel` 增加 owner detail handoff；
  舊 overload 使用 `null` 表示 summary-only compatibility，非空 collection 則是 authoritative
  detail projection。
- `ShadowGoal` 與 `GoalShadowAttributionSnapshot.GoalLifetimeSample` 明確提供
  `proposalTick()`、`activationTick()`、`activeLifetimeTicks()` 與 same-tick terminal diagnostic。
- 修正 `ShadowGoal.advanceSettledProgress` 不應以目前 tick 重寫原始 `createdTick` 的 lifetime
  bug；`createdTick` 現在在 Goal lifetime 內保持不變。

### 3.3 Tests

- 新增 `LaoWangBeliefGoalShadowOpenOrderSemanticsTest`：working status、owner filter、actual
  three-order gate、side/type semantics、terminal filter、partial-fill 與 episode close。
- 新增 `LaoWangBeliefGoalShadowLifetimeTest`：proposal/activation/lifetime 與 invalidation
  timing。
- 演進 `LaoWangBeliefGoalShadowLongRunTest`：formal seeds、5000/10000 ticks、bounded samples、
  exact global longest episode、NO_GOAL overlap、lifetime invariants、parity、determinism 與
  zero safety gates。

## 4. 最終 runtime flow

正式 shadow path 的資料流為：

```text
OrderBook read-only buy/sell snapshots
        │
        ├─ exact actor identity filter
        ▼
OwnerOpenOrderDiagnostic[]  ───────────────┐
        │                                   │
        ├─ ActorObservation / immutable     │
        │  BeliefView                        │
        ▼                                   │
LaoWangBeliefRuntime                        │
        │                                   │
        ▼                                   │
BotDecision legacy adapter → TacticalAssessment
        │                                   │
        ▼                                   │
account/exposure candidate feasibility     │
        │                                   │
        └──── OpenOrderExecutionAssessment ◄┘
              (execution pressure only)
        │
        ▼
LaoWangGoalShadowRuntime
        │
        ▼
LaoWangGoalDecisionCoordinator
  CREATE / KEEP / PAUSE / RESUME / INVALIDATE / NO_GOAL
        │
        ├─ private GoalShadowTrace
        ├─ GoalShadowAttributionSnapshot
        └─ OpenOrderReconciliationSnapshot

Actual production execution remains on the existing Retail execution pipeline:
RetailInvestorAI.prepareBotExecution → existing intent/order path → OrderBook.
```

這條 shadow path 的 open-order assessment 不回寫 Goal、不產生 order、不撤單，也不繞過
`OrderBook`／`AccountLedger`。`GoalDirectionCompatibility` 可以留在 legacy compatibility
path，但不再是本 reconciliation 的新 shadow normal-decision engine。

## 5. Open order semantics

### 5.1 Status／quantity matrix

| Row 狀態 | remaining quantity | 是否 working | 是否 obstruction | 說明 |
|---|---:|---:|---:|---|
| `NEW` | > 0 | 是 | 是 execution pressure | 仍在 book 中等待執行 |
| `OPEN` | > 0 | 是 | 是 execution pressure | 可執行 working order |
| `PARTIALLY_FILLED` | > 0 | 是 | 是 execution pressure | 保留未成交部分並記錄 partial-fill progression |
| `FILLED` | 0 或 terminal projection | 否 | 否 | terminal row 只作 filter/close evidence |
| `CANCELLED` | 0 或 terminal projection | 否 | 否 | 不延長 obstruction episode |
| `REJECTED` | 0 或 terminal projection | 否 | 否 | 不延長 obstruction episode |
| 任一狀態 | 0 | 否 | 否 | zero remaining 永不計 active |
| 任一狀態／foreign owner | 任意 | 不進 owner set | 否 | `foreignRowsIgnored`，不可污染 Lao Wang metrics |

當 production `OrderBook` 在 terminal 後移除 row，只能觀測到
`REMOVED_FROM_ACTIVE_BOOK_UNOBSERVED`；這不被解讀成「已成交」。若 terminal row 可在測試或
future diagnostic projection 中保留，collector 會使用 `FILLED`／`CANCELLED`／`REJECTED`
明確 close reason。這是 observation boundary 的誠實表示。

### 5.2 Summary/detail compatibility

- `suppliedRows != null`：detail projection authoritative；空 collection 代表本 tick 沒有
  owner working rows，不能回退到舊 summary 重新製造 obstruction。
- `suppliedRows == null`：舊 compatibility caller 沒有 detail，使用 `AgentRuntimeContext`
  owner-scoped summary；episode representative side/type 會保持 `UNKNOWN`，並獨立記錄
  `summaryFallbackObstructionTicks`／`summaryFallbackEpisodeCount`。
- production Lao Wang Belief-active flow 傳入同一份 identity-filtered detail，因此本次正式
  long-run 的 summary fallback 為 0。

### 5.3 Goal × order-side matrix

| Shadow candidate | 自有 BUY | 自有 SELL | Shadow candidate 結果 | Actual execution pressure |
|---|---|---|---|---|
| `BUILD_POSITION` | 不視為 candidate obstruction | 不視為 candidate obstruction | 仍由 account/exposure + Belief evidence 決定 | active own order 總數達 3 才觸發既有 Retail gate |
| `REDUCE_POSITION` | 不視為 candidate obstruction | 不視為 candidate obstruction | 仍由 account/exposure + Belief evidence 決定 | active own order 總數達 3 才觸發既有 Retail gate |

Side、type、price 與 Goal direction 只作 execution/diagnostic context；本階段不建立
`Goal → Order` attribution。因此不能從「BUILD + BUY」或「BUILD + SELL」反推某一張 order
是由該 Goal 產生，也不能把相反 side 自動判成 thesis invalidation。

### 5.4 Semantic classification

本階段的正確分類是 **GOAL_EXECUTION_LAYER_MISMATCH**：歷史 `OPEN_ORDER_OBSTRUCTION`
曾被放在 candidate／NO_GOAL reason，實際上它同時混合了兩種不同語意：

- actual execution layer：有 working order 會影響 Retail 是否允許下一次 execution，且既有
  threshold 是三張 active order；
- shadow cognition layer：Goal evidence、account candidate 與 lifecycle 應可繼續被觀測，
  即使 execution layer 暫時有 pressure。

修正後 `legacyCandidateWouldObstruct` 仍保留作 diagnostics/compatibility evidence，但新
shadow path 不再以它作為 Goal candidate 的核心決策。

## 6. Shadow Goal lifetime contract

一個 shadow Goal episode 的 canonical timeline 是：

```text
proposal decision at T  ──► created/activation at T+1 ──► terminal at E
                             active lifetime = E - (T+1)
```

具體規則：

- `proposalTick = T`：coordinator 在此 tick 形成 `CREATE` 或其他 Goal decision。
- `createdTick = activationTick = T+1`：最早下一 tick 才進入 active shadow Goal。
- `terminalTick = E`：`COMPLETED` 或 `INVALIDATED` 觀測到 terminal 的 tick。
- `activeLifetimeTicks = terminalTick - activationTick`：terminal tick exclusive；第一次
  activation 後立即 terminal 的有效 lifetime 是 0，不是 timestamp anomaly。
- `createdTick` 不因 settled progress、KEEP 或後續 lifecycle evaluation 被重設。
- `terminalizedOnProposalTick` 只作獨立 diagnostics；本次 formal runs 為 0。

此語意讓 lifetime 不再因「把 created tick 重寫成 terminal tick」而全部退化成 0，也不把
proposal 尚未 active 的 tick 誤算成 active duration。

## 7. Goal-aware shadow decision matrix

`OpenOrderExecutionAssessment` 不改變以下 frozen Goal decision matrix：

| Candidate／evidence／risk | Shadow result | Open order 的作用 |
|---|---|---|
| 沒有 account candidate | `NO_GOAL` | 只作 pressure diagnostic |
| candidate 存在但 primary/corroborating evidence 不足 | `NO_GOAL` | 不再新增 `OPEN_ORDER_OBSTRUCTION` primary reason |
| candidate + frozen create evidence qualified | `CREATE` 或 `KEEP` | 不因一張 working order 取消 shadow cognition |
| current Goal 遇 frozen contradiction，且 completion-first 不成立 | `INVALIDATE` | 不用 order side 代替 thesis contradiction |
| risk pause | `PAUSE`／`KEEP(PAUSED)` | open order 可列入 defensive context，但不自動 resume/change Goal |
| risk resolved + hysteresis/stable ticks 通過 | `RESUME` | actual order gate 仍由正式 execution pipeline 處理 |
| max-pause fallback | `PAUSED + defensive maintenance diagnostic` | 不自動 resume、不把 BUILD 改 REDUCE、不建 EXIT Goal |

這仍是 observe-only shadow；不存在 `GoalAwareRetailExecutionStrategy → ExecutionProposal →
OrderIntent` 的正式 Lao Wang activation path。Phase2B.2 的 `ExecutionUrgency`／
`ExecutionStyle` 語意與既有 Kevin path 維持原狀，本階段沒有把它們擴張成 diagnostics-only
裝飾。

## 8. Long-run evidence

### 8.1 Open-order obstruction episodes

以下 obstruction ticks、episode count、global max 是 collector 的 exact counters；duration
sample 為 bounded 最近 256 筆，global longest episode 不受 bounded sample tail 影響。

| seed / ticks | obstruction ticks | episodes | global max | NO_GOAL overlap ticks / episodes | overlap duration p50 / p95 / max | overlap ratio p50 / p95 / max |
|---|---:|---:|---:|---:|---:|---:|
| 42 / 1500 | 985 | 88 | 69 | 712 / 3 | 352 / 360 / 360 | 0.6960 / 0.7692 / 0.7692 |
| 1001 / 1500 | 700 | 77 | 82 | 450 / 2 | 246 / 442 / 442 | 0.5995 / 0.7520 / 0.7520 |
| 20260911 / 1500 | 741 | 80 | 29 | 558 / 3 | 261 / 674 / 674 | 0.4644 / 0.7203 / 0.7203 |
| 987654 / 1500 | 787 | 93 | 48 | 594 / 3 | 369 / 414 / 414 | 0.5138 / 0.6329 / 0.6329 |
| 987654 / 5000 | 2400 | 225 | 121 | 1230 / 10 | 149 / 440 / 440 | 0.5659 / 0.7850 / 0.7850 |
| 987654 / 10000 | 4634 | 403 | 121 | 2368 / 17 | 200 / 996 / 996 | 0.5659 / 1.0000 / 1.0000 |

所有 production detail runs 的 `terminalRowsCountedAsObstruction`、
`zeroRemainingRowsCountedAsObstruction`、`foreignRowsIgnored` 與 summary fallback 均為 0。
測試 fixture 另外證明 terminal rows 會被觀測但不會延長 obstruction；partial fill 會保留
initial/final remaining quantity 與 fill event count。

### 8.2 Global longest obstruction episode canonical trace

下表的 row 是每個 run 的 exact global longest episode，不是 bounded duration sample 的最後
一段。`REMOVED_FROM_ACTIVE_BOOK_UNOBSERVED` 表示它離開 active book 時沒有留存 terminal
status，並不表示推定成交。

| seed / ticks | interval / duration | candidate / feasibility | primary / corroborating | shadow decision / reason / state | representative order |
|---|---|---|---|---|---|
| 42 / 1500 | 703–771 / 69 | BUILD / ELIGIBLE | RETIRED / RETIRED | NO_GOAL / RETIRED_EVIDENCE / null | BUY LIMIT @43.15, 117→117 |
| 1001 / 1500 | 1293–1374 / 82 | BUILD / ELIGIBLE | UNKNOWN_LIFECYCLE / ACTIVE_SUPPORT | KEEP / RISK_PAUSE / PAUSED | SELL LIMIT @18.35, 1733→1733 |
| 20260911 / 1500 | 91–119 / 29 | BUILD / ELIGIBLE | ABSENT / ACTIVE_SUPPORT | NO_GOAL / UNCERTAIN_EVIDENCE / null | SELL LIMIT @11.35, 620→620 |
| 987654 / 1500 | 569–616 / 48 | BUILD / ELIGIBLE | RETIRED / ACTIVE_SUPPORT | KEEP / KEEP_ACTIVE / ACTIVE | SELL LIMIT @28.40, 429→429 |
| 987654 / 5000 | 1764–1884 / 121 | BUILD / ELIGIBLE | RETIRED / ACTIVE_SUPPORT | KEEP / RISK_PAUSE / PAUSED | SELL LIMIT @22.20, 477→477 |
| 987654 / 10000 | 1764–1884 / 121 | BUILD / ELIGIBLE | RETIRED / ACTIVE_SUPPORT | KEEP / RISK_PAUSE / PAUSED | SELL LIMIT @22.20, 477→477 |

這些 trace 顯示長 obstruction 可以與 `RETIRED`、`UNKNOWN_LIFECYCLE`、`ABSENT` 或 risk pause
同時出現；它是 execution pressure 與 shadow evidence 的時間重疊，不是 Goal candidate 被
open order 自動否決的證據。

### 8.3 Goal lifetime distribution

格式為 `n / p50 / p95 / max`，lifetime 使用第 6 節的 exclusive terminal semantics。

| seed / ticks | ALL | BUILD_POSITION | REDUCE_POSITION |
|---|---|---|---|
| 42 / 1500 | 2 / 215 / 244 / 244 | 2 / 215 / 244 / 244 | 0 / 0 / 0 / 0 |
| 1001 / 1500 | 1 / 562 / 562 / 562 | 1 / 562 / 562 / 562 | 0 / 0 / 0 / 0 |
| 20260911 / 1500 | 2 / 52 / 373 / 373 | 2 / 52 / 373 / 373 | 0 / 0 / 0 / 0 |
| 987654 / 1500 | 2 / 1 / 422 / 422 | 2 / 1 / 422 / 422 | 0 / 0 / 0 / 0 |
| 987654 / 5000 | 9 / 238 / 1212 / 1212 | 8 / 238 / 1212 / 1212 | 1 / 14 / 14 / 14 |
| 987654 / 10000 | 16 / 203 / 1212 / 1212 | 13 / 252 / 1212 / 1212 | 3 / 14 / 110 / 110 |

四組 1500-tick 的 NO_GOAL/all rate 為 `0.4587–0.7153`；5000-tick 為 `0.4322`；10000-tick
為 `0.4495`。Opportunity conversion 為：

- 42 / 1500：`2/2`；1001 / 1500：`2/2`；20260911 / 1500：`2/2`；
- 987654 / 1500：`2/3`；987654 / 5000：`10/12`；987654 / 10000：`17/19`。

因為 eligible opportunity 不再被 working order 假設性消音，這些 denominator/conversion
與 Phase2C.5.1 baseline 不同；這是 intentional semantic difference，不是 threshold tuning。

### 8.4 NO_GOAL episode interpretation

NO_GOAL episode 的 all-run `p50/p95/max` 如下：

| seed / ticks | episodes | p50 / p95 / max | pathological ≥50 ticks | interpretation |
|---|---:|---:|---:|---|
| 42 / 1500 | 2 | 325 / 352 / 352 | 2 | `PRIMARY_NOT_ACTIVE`，不是 open-order primary block |
| 1001 / 1500 | 2 | 246 / 442 / 442 | 2 | frozen evidence availability／lifecycle result |
| 20260911 / 1500 | 2 | 136 / 261 / 261 | 2 | `PRIMARY_NOT_ACTIVE`／uncertainty typed |
| 987654 / 1500 | 2 | 290 / 414 / 414 | 2 | frozen cognitive contract result |
| 987654 / 5000 | 10 | 149 / 440 / 440 | 10 | typed `PRIMARY_NOT_ACTIVE`，不進行 tuning |
| 987654 / 10000 | 17 | 200 / 996 / 996 | 16 | same；屬 characterization residual |

open-order overlap 在這些 run 中可為高比例甚至完整 overlap，但 overlap metric 只回答「兩個
episode 是否同時發生」，不回答「open order 造成 NO_GOAL」。修正後 formal trace 的
NO_GOAL primary reason 不再是 `OPEN_ORDER_OBSTRUCTION`，主要是 `PRIMARY_NOT_ACTIVE`。
因此 long NO_GOAL 已被完整 typed，但仍是下一階段 activation review 的 residual risk，
不是本階段可自行修改 Cognitive V1 的理由。

## 9. Required invariants and information boundary

本階段確認下列不變量沒有被破壞：

- `OrderBook` 是唯一 matching engine；沒有新增 shadow matching 或直接 price mutation。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth；Goal progress 仍只看
  settled holdings。
- price 只能因實際成交改變；shadow diagnostics 不產生成交。
- `actor.kevin` stable identity 未變；沒有新增第二個 Trader、Account 或 Portfolio。
- Lao Wang detail 只接受 identity-filtered own rows；foreign rows 不進 active/episode metrics。
- Belief interpreter／shadow Goal 不接收 `StockMarketModel`、raw truth comparator、其他 actor
  account、future event 或全局未公開真值。
- private Goal、Belief、Risk、open-order detail 與 canonical trace 沒有接入正式 Career UI；
  Debug／test seam 仍與 public projection 分離。
- 本階段沒有新增 architecture/diagnostics random draw。
- Kevin、Black Shark、Yongsheng、其他 legacy Retail 行為沒有因 Lao Wang shadow detail 而改變。

## 10. Rollback modes

三層 rollback 仍可用，且本 reconciliation 沒有刪除 legacy／compatibility path：

| Mode | Belief | Shadow Goal | Actual execution |
|---|---|---|---|
| `BELIEF_OFF` | 關閉 | 關閉 | 原 legacy |
| `OBSERVE_ONLY` | 開啟 | 關閉 | 原 legacy |
| `GOAL_SHADOW` | 開啟 | 開啟、actor-private、observe-only | 原 legacy／既有 execution path |
| `GOAL_AWARE` | setter reject | 不可達 | 不啟用 |

mode transition 仍只 reset actor-private Belief／shadow／diagnostics state，不 reset actual
account、market、OrderBook 或 RNG。這與 Phase2B 的 Legacy／compatibility／goal-aware rollback
原則相容；本報告不把 `GOAL_SHADOW` 變成 `GOAL_AWARE`。

## 11. Intentional behavior differences from Phase2C.5.1

以下差異是本階段預期且有測試支持：

1. 新 shadow path 不再把 working open order 當作 `OPEN_ORDER_OBSTRUCTION` 的核心
   `CandidateFeasibility`；`CandidateFeasibility.OPEN_ORDER_OBSTRUCTION` 與對應 reason 仍
   保留給 legacy compatibility。
2. `NO_GOAL` 的 primary reason distribution 從 open-order dominated 改為 evidence/cognitive
   typed distribution；long-run 中主因為 `PRIMARY_NOT_ACTIVE`。
3. opportunity denominator 不再因 working order 被不當消音，因此 conversion 會變成
   `2/3`、`10/12`、`17/19` 等與 baseline 不同的數值。
4. Goal lifetime 從大量 0 修正為可解釋的非零 duration；這是 timestamp bug/contract repair，
   不是 Goal threshold 或 cognitive tuning。
5. Actual Retail order execution 的三張 gate 沒有改變；改變的是 shadow attribution boundary。

## 12. Tests and acceptance evidence

已執行：

- targeted open-order/lifetime/domain tests：**12 tests，0 failures，0 errors，0 skipped**；
- `LaoWangBeliefGoalShadowLongRunTest`：**3 tests，0 failures，0 errors，0 skipped**，包含
  4×1500 formal seeds、987654/5000、987654/10000、observe-only/goal-shadow actual and
  Belief parity、seed42 determinism；
- `mvn -q -DskipTests compile`：**PASS**；
- `mvn -q test`：**439 tests，0 failures，0 errors，2 skipped**；
- `git diff --check`：最後收尾時執行，結果記於本報告第 15 節與 final response。

Long-run assertions 明確驗證：

- detail projection bounded at 256 samples；
- exact obstruction ticks 等於 attribution counter；
- primary `OPEN_ORDER_OBSTRUCTION` count 為 0；
- terminal／zero rows 不會被 counted as obstruction；
- episode duration 為 `end - start + 1`；
- global longest episode duration 等於 exact max；
- NO_GOAL overlap duration/ratio 與 inclusive interval 一致；
- lifetime list 與 attribution sample 一致；
- `createdTick = activationTick`、`proposalTick = createdTick - 1`、
  `activeLifetime = terminal - activation`；
- same-tick proposal terminal、saturated-sole、liquidity-unknown blocked、stale-sole、
  retired contribution、same-tick opposite、anti-thrash violation、duplicate Belief update、
  duplicate Goal evaluation 與 liquidity-unknown treated-safe 均為 0。

## 13. Git diff summary

本次 worktree 原本已包含 Phase2B～Phase2C.5 以及其他 actor 的既有未提交變更；本階段沒有
revert、reset、clean 或移動那些檔案。Phase2C.5.2 的實質 diff 可分成：

- 5 個 open-order/lifetime immutable domain types + 1 個 end-reason enum；
- 1 個 bounded open-order collector 與 1 個 reconciliation snapshot evolution；
- 既有 Lao Wang shadow trace、diagnostics、runtime、model wiring、observed status/side 與
  Shadow Goal timestamp 的窄幅整合；
- 2 個 focused unit test class 與 1 個 long-run characterization test strengthening；
- 本報告與 `docs/architecture/lao-wang-belief-goal-shadow-v1-contract.md` 的 contract update；
- 沒有修改 `OrderBook` matching、`AccountLedger` accounting、price mutation、Career UI 或
  任何其他 actor 的 execution ownership。

最後 `git diff --check`：**PASS**。Git 僅提示既有 tracked files 在平台 checkout 時的
`LF → CRLF` line-ending warning，沒有回報 whitespace error；既有其他 phase 的未提交檔案
保持原狀。

## 14. Remaining risks

- Production OrderBook 會移除 terminal row；若沒有額外 terminal event projection，某些 episode
  只能誠實標成 `REMOVED_FROM_ACTIVE_BOOK_UNOBSERVED`，不能區分 fill/cancel。
- `OpenOrderObstructionEpisode` 的 detail samples 受 256 筆 bounded memory 限制；exact global
  max 另存，但完整歷史不是本 collector 的責任。
- 尚未建立 Goal-to-order correlation；因此本階段只能證明 temporal overlap 與 execution
  pressure，不能證明某張 order 由某個 Goal 產生。
- long NO_GOAL episode 仍存在，雖然已由 `PRIMARY_NOT_ACTIVE` 等 typed reason 解釋；不得在
  Phase2C.5.2 內自行改 Cognitive V1。
- `GOAL_AWARE` 尚未接正式 Lao Wang execution；本報告的 `ACCEPT_SHADOW` 不等同產品 activation。

## 15. Phase2C.6 readiness

**READY_FOR_ACTIVATION_GATE（具條件）**。

Phase2C.6 可以以本報告的 canonical open-order/lifetime semantics 作為 gate input，重新審查
Goal-aware activation、rollback、information boundary 與長 NO_GOAL residual。這不是已通過
activation，也不是本階段自動開始 Phase2C.6；本次實作在此停止。

### Final status

- Phase2C.5.2 Implementation：**PASS**
- Shadow V1：**ACCEPT_SHADOW**
- GOAL_AWARE：**NOT ACTIVATED**
- Cognitive V1：**FROZEN**
- Phase2C.6：**NOT STARTED**
- Phase2C：**尚未整體結束；Phase2C.5.2 收尾完成**
