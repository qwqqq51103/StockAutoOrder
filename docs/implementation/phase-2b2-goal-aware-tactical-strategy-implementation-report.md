# Phase 2B.2 — Goal-aware Tactical Strategy Implementation Report

文件日期：2026-09-11  
範圍：Kevin（`actor.kevin`、既有 `RetailInvestorAI` index 3）  
結果：Phase2B.2 implementation correctness PASS；Phase2B.3 與 Phase2C 未啟動。

## 1. 實作結論

本階段已將 Kevin 的新路徑落實為：

```text
MarketSnapshot + own AccountSnapshot
        ↓
Legacy BotStrategy.decide()（每 cycle 一次）
        ↓
LegacyBotDecisionTacticalAdapter
        ↓
TacticalAssessment
        ↓
Goal + TacticalAssessment + RiskRecoveryPolicy
        ↓
GoalAwareRetailExecutionStrategy
        ↓
ExecutionProposal（HOLD / WAIT / ALLOWED / RISK_OVERRIDE）
        ↓
BotDecisionToOrderIntentAdapter
        ↓
RetailInvestorAI.executePreparedIntent()
        ↓
既有 Trader / StrategyPipeline / AccountRiskPolicy / IntentExecutor / OrderBook
        ↓
settlement 後以 settled holdings 更新 Goal progress
```

這是真正的 Option 2 Extract Tactical Assessment，不是將
`GoalDirectionCompatibility.BLOCKED_BY_GOAL` 重新命名。`GoalDirectionCompatibility`
只留在 Phase2B compatibility strategy；Goal-aware strategy 的 normal decision 不依賴它。

## 2. 實際新增與修改的 classes

### 2.1 新增 production classes

- `StockMainAction/model/strategy/TacticalBias.java`
- `StockMainAction/model/strategy/TacticalAssessment.java`
- `StockMainAction/model/strategy/LegacyBotDecisionTacticalAdapter.java`
- `StockMainAction/model/strategy/ExecutionUrgency.java`
- `StockMainAction/model/strategy/ExecutionStyle.java`
- `StockMainAction/model/strategy/GoalAwareRetailExecutionStrategy.java`
- `StockMainAction/model/agent/KevinGoalStrategyMode.java`
- `StockMainAction/model/agent/RiskPauseInterval.java`
- `StockMainAction/model/agent/RiskRecoveryPolicy.java`

### 2.2 修改 production classes

- `StockMainAction/model/strategy/ExecutionProposal.java`：加入 `WAIT`、
  `urgency`、`style`、`reasonCode`，保留 3/4 欄位相容 constructor/factory。
- `StockMainAction/model/strategy/ExecutionContext.java`：允許 paused Goal 進入
  defensive-only evaluation，仍限制為既有 owner/account snapshot。
- `StockMainAction/model/strategy/BotDecisionToOrderIntentAdapter.java`：維持為純
  approved-decision → `OrderIntent` converter；Goal compatibility 不再在此 adapter
  作為新路徑核心判斷。
- `StockMainAction/model/bot/SmartOrderPlanner.java`：新增 urgency/style mapping，
  並讓 mapping 實際影響 MARKET/LIMIT 與 price offset。
- `StockMainAction/model/agent/KevinGoalCoordinator.java`：注入唯一共享的
  `RiskRecoveryPolicy`、切換新 strategy、paused defensive loop、stable recovery、
  Goal resume 與 canonical diagnostics。
- `StockMainAction/model/agent/KevinGoalDiagnostics.java`：增加 WAIT、style、
  urgency、fallback 與 pause interval aggregation。
- `StockMainAction/model/agent/KevinGoalDiagnosticsSnapshot.java`：增加 immutable
  runtime-only diagnostics 欄位與 `List<RiskPauseInterval>`。
- `StockMainAction/model/StockMarketModel.java`：增加 Kevin 三模式 wiring，維持
  default Legacy/OFF 與其他 Retail legacy path。

`GoalDirectionCompatibility.java`、`OrderBook`、`UserAccount`、`AccountLedger`、
`OrderIntent` schema 與價格形成邏輯沒有被改成新核心；compatibility class 保留供舊路徑回滾。

## 3. TacticalAssessment mapping

| Legacy BotDecision | TacticalBias | actionable | 新路徑語意 |
|---|---|---:|---|
| `BUY`、confidence ≥ 0.20、quantity > 0 | `BULLISH` | 是 | 可交給 Goal-aware matrix |
| `SELL`、confidence ≥ 0.20、quantity > 0 | `BEARISH` | 是 | 可交給 Goal-aware matrix |
| `HOLD` | `NEUTRAL` | 否 | `HOLD` no-op；不是 neutral execution signal |
| `BUY/SELL`、低信心或 quantity = 0 | 對應方向 | 否 | `HOLD` |
| `riskDisposition=RISK_OVERRIDE` | 對應方向 | 依上列規則 | 風險 metadata 保留，最終由 RiskRecoveryPolicy 決定 |

`TacticalAssessment` 不持有 OrderBook、Account write handle、其他 actor private
portfolio、Goal lifecycle 或 randomness。

## 4. WAIT / HOLD semantics

- `HOLD`：沒有可執行 tactical proposal，包括 HOLD source、低信心、zero quantity、
  invalid market、或 adapter/resource 限制導致無法建立 intent。
- `WAIT`：Goal 仍為 `ACTIVE`，tactical assessment 有意義且 actionable，但方向與
  Goal 暫時不合；不建立 intent、不更新 progress、不暫停或反轉 Goal。
- `RISK_OVERRIDE`：風險優先，可有 defensive SELL intent；若由 active Goal 觸發，
  coordinator 將原 Goal 設為 `PAUSED`。
- `BLOCKED_BY_GOAL`：只由 Phase2B compatibility path 使用；新 Goal-aware normal
  opposite 不再計為 blocked。

明確矩陣：

| Goal | Tactical | Risk | Proposal | Goal lifecycle |
|---|---|---|---|---|
| BUILD | BULLISH/actionable | normal | `ALLOWED` BUY | ACTIVE |
| BUILD | BEARISH/actionable | normal | `WAIT` | ACTIVE、不反轉 |
| BUILD | NEUTRAL/not actionable | normal | `HOLD` | ACTIVE |
| REDUCE | BEARISH/actionable | normal | `ALLOWED` SELL | ACTIVE |
| REDUCE | BULLISH/actionable | normal | `WAIT` | ACTIVE、不反轉 |
| 任一 | 任意 | defensive/emergency | `RISK_OVERRIDE`，必要時 SELL | 原 Goal PAUSED |

## 5. ExecutionUrgency / ExecutionStyle

兩個 enum 不是 diagnostics 裝飾：

- `DEFERRED`：WAIT/HOLD 使用，不產生 MARKET。
- `NORMAL`：一般相容方向，保留既有 order hint。
- `URGENT`：aggressive opportunity、supporting order-book flow 且高信心，或
  Goal remaining 大於 75% target gap。
- `EMERGENCY`：只給 risk defensive path。
- `PASSIVE`：spread > 0.8% 或 relative volatility > 2% 時，將可執行方向轉成
  合法 LIMIT，並使用較不侵略的 tick offset。
- `AGGRESSIVE`：URGENT 且 opposing liquidity 足夠，將既有 LIMIT hint 轉成合法
  MARKET；仍通過原有 hard position/account risk gate。
- `NORMAL`：不改變既有 decision hint。
- `DEFENSIVE`：只由 risk path 產生 bounded SELL，優先降低 exposure。

因此測試已驗證：同一個 BUY tactical decision 在寬 spread 下輸出 LIMIT，在窄 spread
且足量 liquidity、URGENT 下輸出 MARKET。所有價格仍由 adapter 的 tick size、normalizer
與既有 OrderBook 執行流程處理。

以上數值是 implementation candidate threshold，尚未視為 Phase2B.3 的產品 balance
最終門檻。

## 6. RiskRecoveryPolicy

`RiskRecoveryPolicy` 是 Kevin scope 內唯一共享的 risk episode policy；Coordinator
持有它並注入 Goal-aware strategy。它只讀取 `MarketSnapshot` 與 legacy risk metadata，
不寫 Account、不操作 OrderBook、不建立新 Trader/Portfolio。

- defensive cause：legacy risk override、invalid market、stop distance、position
  exposure、open-order obstruction。
- stop distance：`clamp(0.018 + volatility/price × 1.8, 0.018, 0.065)`。
- active risk：legacy risk override、stop breach 或 position ratio 超過既有
  `SOFT_POSITION_LIMIT_RATIO`。
- recovery safe：market/equity 有效、沒有 own open order、沒有新的 legacy risk
  override，且 exposure 已回到既有 `MIN_TARGET_POSITION_RATIO` 安全帶。
- recovery 不要求價格完整回到成本；這是為避免重現 Phase2B.1 長 pause 的 exposure-based
  containment。
- recovery hysteresis：預設連續 3 個不同 tick safe evaluation 才 `RESOLVED`。
- max pause：預設 240 ticks；超過仍未 resolved 則進入 `FALLBACK`。

## 7. max-pause fallback 實際語意

第一版 fallback 嚴格維持：

```text
原 Goal = PAUSED
Risk state = FALLBACK
paused branch = defensive maintenance / explicit no-intent fallback diagnostics
```

它不會自動 resume 原 Goal、不會 BUILD → REDUCE、不會新增 EXIT/FORCED_EXIT/
PANIC_SELL GoalType，也不會因一個 tactical signal 建立新 Goal。若仍有可執行持股，
fallback 仍可透過既有 adapter 產生 bounded defensive SELL；若不可執行，會留下
`RISK_PAUSE_FALLBACK` proposal/diagnostics，而不是假裝已完成。

## 8. Canonical pause interval trace

新增 immutable `RiskPauseInterval`：

```text
goalId, startTick, endTick, riskCause, closed, fallbackActive
```

`KevinGoalDiagnosticsSnapshot.pauseIntervals()` 會保存已結束 interval，並對目前尚未
結束的 paused episode 提供 `closed=false` 的 transient trace。interval list 有 512 筆
上限；aggregate 仍保留 longest pause、pause checks、resolved-to-resume 等既有指標。

新測試已驗證：

- pause tick 2、resume tick 5 → duration 3、Goal ID 與 `STOP_DISTANCE` cause 正確。
- fallback pause 在 end-state snapshot 仍可辨識為 open interval、fallback active。

## 9. 三模式 rollback

`StockMarketModel` / `KevinGoalCoordinator` 現在可選：

| Mode | path | 用途 |
|---|---|---|
| `LEGACY` | 原有 `decide → executeBotDecision` | 完整回到既有行為；default |
| `PHASE2B_COMPATIBILITY` | Coordinator + `LegacyRetailExecutionStrategy` | 保留 Goal gate、BLOCKED/RISK_OVERRIDE |
| `PHASE2B2_GOAL_AWARE` | Coordinator + assessment + recovery + Goal-aware strategy | 新玩法 correctness 驗證 |

舊 boolean `setKevinGoalStrategyMigrationEnabled(true/false)` 仍相容地映射到
Phase2B compatibility/Legacy；新 mode setter 不影響其他 Retail actor。Rollback 只影響
未來 decision path，不逆轉已發生的 Trade、帳務或市場價格。

## 10. Invariants 與 information boundary

- `OrderBook` 仍是唯一 matching engine；新 code 只產生既有 `OrderIntent`。
- `UserAccount` / `AccountLedger` 仍是唯一 writable accounting truth。
- Price 只由實際成交更新；style 不直接寫 price。
- `actor.kevin` 仍綁定既有 `retailInvestors.get(3)`；沒有第二個 Trader、Account 或 Portfolio。
- Goal progress 仍只在 settlement 後由 settled holdings 計算；accepted/open/frozen order
  不會直接 complete Goal。
- new policy、assessment、style、diagnostics 沒有 architecture/diagnostics Random draw。
- 其他 Retail、MainForce、market maker、Noise、institution path 未接入新 Goal-aware layer。
- Goal/Tactical/Risk private state 只存在 runtime/domain diagnostics contract，沒有新增
  正式 public UI projection；既有玩家資訊邊界維持價格、成交、委託、K 線與公開事件。

## 11. Tests

新增/執行的 Phase2B.2 correctness tests：

- `TacticalAssessmentTest`：BUY/SELL/HOLD、低信心、zero quantity mapping。
- `GoalAwareRetailExecutionStrategyTest`：BUILD/REDUCE matrix、WAIT/HOLD、
  PASSIVE/AGGRESSIVE 實際 OrderIntent、risk defensive、paused no normal intent。
- `RiskRecoveryPolicyTest`：stable ticks、open-order obstruction、exposure-based recovery、
  max-pause fallback。
- `RiskPauseIntervalTraceTest`：closed/open canonical interval。
- `StockMarketModelKevinGoalModeTest`：三模式切換、Kevin identity、goal-aware 200 tick
  short soak 的 inventory/account/open-order boundary。

驗證結果：

- targeted Phase2B.2 tests：16 tests passed。
- 最後完整 Maven suite：289 tests passed、2 skipped、0 failures/errors。
- 完整 Maven suite：包含既有 Phase2B compatibility long-run regression；正式
  Phase2B.3 goal-aware activation gate 沒有新增或啟動。

## 12. Intentional behavior differences

1. Goal-aware normal opposite 由 `BLOCKED_BY_GOAL` 改為 `WAIT`，但 compatibility mode
   仍保留原 BLOCKED 行為。
2. Goal-compatible execution 會依 spread、volatility、liquidity 與 urgency 改變現有
   MARKET/LIMIT semantics；沒有新增 order type 或繞過撮合。
3. risk pause 不再是只等待價格回成本；會有 bounded defensive evaluation、stable ticks
   與 fallback diagnostics。
4. 原 Goal 不因 tactical opposite 被 abort、反轉或替換；resume 後重新計算新的
   TacticalAssessment，不重用 paused 前 decision。

## 13. Remaining risks

- 尚未對新 `PHASE2B2_GOAL_AWARE` 執行正式 Phase2B.3 的 4×1500 + 5000 activation
  validation，因此 WAIT rate、WAIT conversion、pause p95、style 分布與 1489 類 pause
  的正式 gate 尚未核准。
- urgency/style/recovery 的數值仍是工程候選值，需要 Phase2B.3 固定 seed 與企劃體驗調整。
- recovery 以既有 `MarketSnapshot` 與 legacy risk metadata 作為本階段可抽換 boundary；
  更完整的 drawdown episode source 與 stale-order reason distribution 留待後續驗證。
- diagnostics 已有 WAIT aggregate 與 pause interval，但尚未提供完整 WAIT consecutive-age /
  conversion histogram；這是 Phase2B.3 observability work。

## 14. Phase2B.3 readiness

**NO（尚未進入 activation gate）。**

Phase2B.3 所需的 pause interval trace、mode metadata 與 correctness tests 已具備；但依
使用者指示，正式 `4×1500 + 5000` goal-aware activation validation、candidate threshold
核准與玩法 review 留到下一階段。

## 15. Git diff summary

- 本階段新增 9 個 production domain classes、5 組 Phase2B.2 tests/short-soak coverage，
  以及本報告。
- 本階段修改 execution proposal/context、intent adapter、SmartOrderPlanner、Kevin
  coordinator/diagnostics 與 StockMarketModel mode wiring。
- `GoalDirectionCompatibility`、OrderBook、account truth、price formation、其他 actor
  path 與正式 UI projection 沒有被移除或改成新核心。
- Worktree 原本已有 Phase1/Phase2B 使用者變更；本階段沒有 reset、revert、清理或覆寫那些
  無關變更。`git diff --check`：PASS（僅有既有 LF/CRLF normalization warnings）。
