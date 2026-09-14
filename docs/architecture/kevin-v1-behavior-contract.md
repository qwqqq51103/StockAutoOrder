# Kevin Goal-aware V1 Behavior Contract

狀態：**ACCEPTED V1**  
Accepted V1 Profile：**V2**  
適用角色：**actor.kevin only**  
Freeze date：2026-09-12

本文件是 Phase 2B.3.4 的 frozen behavior contract。它核准 Kevin 的 Goal-aware V1 profile，但不把 V2 變成 Global product default，也不代表 Phase2C 已開始。

## 1. Activation boundary

V2 只有在 Kevin 明確 opt-in 時才啟用：

- strategy mode：PHASE2B2_GOAL_AWARE
- tactical re-check interval：2 ticks
- trade cooldown fallback：3 ticks
- rejection backoff：3 ticks

Global default 仍為 LEGACY。Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三種 mode 必須同時保留，且可由 StockMarketModel 的 Kevin-only mode wiring 回滾。

其他 Retail、MainForce、法人、噪音交易者與事件流程不會因本契約自動切換。Phase2C、其他 named actor、Belief、Memory、Relationship 均未開始。

## 2. Canonical runtime flow

Kevin 的 V1 runtime flow 固定如下：

1. KevinGoalCoordinator 以 Kevin 自身的 AccountSnapshot、MarketSnapshot 與 settled holdings 建立或協調 AgentGoal。
2. legacy BotStrategy 每個 eligible tick 產生一筆 BotDecision；它仍是 tactical producer，不是新的 canonical Goal model。
3. LegacyBotDecisionTacticalAdapter 將 BotDecision 正規化為 TacticalAssessment。
4. RiskRecoveryPolicy 以 Goal、Kevin 自身 snapshot、open-order state、exposure、stop distance、legacy risk disposition 與 pause age 評估 Risk。
5. GoalAwareRetailExecutionStrategy 組合 Goal、TacticalAssessment 與 Risk，產生 ExecutionProposal。
6. 只有 ALLOWED 或 RISK_OVERRIDE 且有可執行內容時，BotDecisionToOrderIntentAdapter 才產生既有 OrderIntent。
7. OrderIntent 經既有 Trader、StrategyPipeline、IntentExecutor 與帳戶風控後，交給唯一的 OrderBook matching engine。
8. OrderBook 完成撮合後，由 UserAccount／AccountLedger 寫入唯一 accounting truth；GoalProgress 只用 settled holdings 評估。

GoalDirectionCompatibility 仍可被 compatibility mode 使用，但不能成為本新 path 的 normal-decision engine。

## 3. TacticalAssessment mapping

| Legacy BotDecision | TacticalBias | Actionable 條件 | V1 意義 |
|---|---|---|---|
| BUY | BULLISH | quantity ratio > 0 且 confidence >= 0.20 | 可供 BUILD_POSITION 評估 |
| SELL | BEARISH | quantity ratio > 0 且 confidence >= 0.20 | 可供 REDUCE_POSITION 評估 |
| HOLD | NEUTRAL | false | 沒有可執行 tactical proposal |
| null／無效資料 | NEUTRAL | false | 轉為安全 HOLD |

TacticalAssessment 保留 confidence、source action、legacy risk disposition、source reason 與 observed tick。confidence 會被限制在 0 到 1；低於 0.20 或 quantity 不正值時不算 actionable。

## 4. Goal-aware decision matrix

Risk precedence 高於 normal Goal/Tactical matrix。

| Goal | Tactical assessment | Risk | ExecutionProposal | OrderIntent |
|---|---|---|---|---|
| BUILD_POSITION | actionable BULLISH | normal | ALLOWED | 產生可執行 intent |
| BUILD_POSITION | actionable BEARISH | normal | WAIT | 不產生 intent |
| BUILD_POSITION | NEUTRAL、低信心、no-op 或不可執行 | normal | HOLD | 不產生 intent |
| REDUCE_POSITION | actionable BEARISH | normal | ALLOWED | 產生可執行 intent |
| REDUCE_POSITION | actionable BULLISH | normal | WAIT | 不產生 intent |
| REDUCE_POSITION | NEUTRAL、低信心、no-op 或不可執行 | normal | HOLD | 不產生 intent |
| 任一有效 Goal | 任一 | defensive risk | RISK_OVERRIDE | 僅 bounded defensive intent；沒有數量時為 null |
| 任一 Goal | 任一 | invalid market／snapshot | HOLD | 不產生 intent |
| PAUSED Goal | 任一 | risk 未 resolved | RISK_OVERRIDE | 只允許 defensive maintenance 或 explicit fallback state |

WAIT 與 HOLD 的 frozen semantics：

- WAIT：Goal 仍有效、tactical assessment 有意義，但本 tick 的市場方向不適合執行該 Goal。WAIT zero intent、不是 accepted trade、不消耗一般 trade cooldown。
- HOLD：沒有 actionable tactical proposal、低信心、不可執行數量、invalid market 或 no-op。HOLD 不是等待方向改善的 tactical state。
- BUILD_POSITION + normal BEARISH 必須是 WAIT。
- REDUCE_POSITION + normal BULLISH 必須是 WAIT。
- 新 path 不以 BLOCKED_BY_GOAL 代替 WAIT；BLOCKED_BY_GOAL 只保留 legacy／compatibility semantics。

## 5. ExecutionUrgency and ExecutionStyle

兩個欄位不是 display-only diagnostics，而是會影響既有 OrderIntent semantics：

- SmartOrderPlanner 依 confidence、supporting order-book flow、剩餘 Goal gap 與 aggressive opportunity 分類 urgency。
- URGENT 在流動性足夠時允許 AGGRESSIVE style；NORMAL 維持一般 execution。
- PASSIVE style 強制既有 LIMIT，買單至少使用較保守的負 offset，賣單至少使用較保守的正 offset。
- AGGRESSIVE style 只有在 opposite-side liquidity 足夠時才轉為既有 MARKET；不足時保留原 decision。
- RISK_OVERRIDE 固定為 EMERGENCY + DEFENSIVE，並使用 bounded defensive SELL path。
- WAIT／HOLD 固定為 zero intent；其 DEFERRED urgency 不會被當成 order urgency 送入 matching。

所有 style、urgency、offset、order type 最終仍受既有 OrderIntent adapter、Trader risk gateway、AccountLedger 與 OrderBook 約束。

## 6. Risk recovery contract

RiskRecoveryPolicy 的 V1 defaults：

- required stable recovery ticks：3
- max pause ticks：240

Risk episode 中，原 Goal 保持 PAUSED。recovery 必須同時觀察有效 market／equity、無 open order obstruction、無 legacy risk override，且 exposure 已降至安全邊界；連續達到 stable ticks 後才允許 coordinator resume 原 Goal。

PAUSED 期間可以做 bounded defensive maintenance，但它必須：

- 只處理 Kevin 現有 exposure；
- 使用既有 OrderIntent 與正常資源限制；
- 不消耗 normal Goal trade cooldown；
- 不改寫 GoalType；
- 不建立 EXIT、FORCED_EXIT、PANIC_SELL 等新 GoalType；
- 不因單一 tactical signal 建立新 Goal。

max-pause fallback 的 frozen 語意是：Goal 保持 PAUSED，Risk state 進入 FALLBACK，仍可產生 bounded defensive maintenance，並留下 explicit fallback diagnostics；不得自動 resume 原 Goal，不得自動把 BUILD_POSITION 改成 REDUCE_POSITION。

## 7. Canonical pause interval trace

Canonical pause interval 是 Risk pause 的 runtime evidence，不是 WAIT episode，也不是 cadence interval。欄位固定為：

| 欄位 | 定義 |
|---|---|
| goalId | 被 pause 的原 Goal |
| startTick | coordinator 進入 PAUSED 的 tick |
| endTick | interval 關閉的 tick；未關閉時為 open state |
| duration | endTick - startTick |
| riskCause | pause 的主要 Risk cause |
| closed | interval 是否已關閉 |
| fallbackActive | 是否曾進入 max-pause fallback |
| defensiveProposals | interval 內的 defensive proposal 次數 |
| defensiveIntentTicks | 有 defensive intent 的 tick 數 |
| defensiveFills | Kevin committed settled defensive fills |
| positionStart / positionEnd | interval 邊界的 exposure snapshot |
| exposureDelta | positionEnd - positionStart |
| resolved | 是否符合 recovery contract 並可 resume |

Phase2B.3.3/3.3A 的 canonical trace 顯示 V2 沒有 unresolved long pause；10000 tick checkpoints 的 trace retention 仍以 bounded cap 為限，較長期 retention 是 future hardening。

## 8. Information boundary and invariants

Goal、TacticalAssessment、Risk、cadence deadline、fingerprint 與 pause interval 只存在於 model／coordinator／validation boundary。它們不得洩漏到正式 UI、public actor projection 或其他角色的 private state。

以下 invariants 是 V1 contract，不可被後續 tuning 破壞：

- OrderBook 是唯一 matching engine。
- UserAccount／AccountLedger 是唯一 writable accounting truth。
- Price 只能由實際成交改變。
- actor.kevin stable identity 不變。
- 不新增第二個 Trader、Account 或 Portfolio。
- Goal progress 只使用 settled holdings／settled transaction evidence。
- 不新增 architecture／diagnostics Random draw。
- 其他 Retail 維持 legacy。
- private Goal／Tactical／Risk state 不進正式 UI。

## 9. Rollback and change control

任何後續 Kevin 行為修改都必須以固定 seed、determinism、WAIT/HOLD、RiskPauseInterval、OrderBook、AccountLedger 與 rollback regression 重新驗證。V2 freeze 不授權自動 tuning，也不授權 Phase2C。

回滾順序必須保持可用：

1. Legacy：既有 retail path。
2. Phase2B compatibility：Goal boundary + legacy compatibility semantics。
3. Phase2B.2 goal-aware：V2 accepted profile 的 Goal/Tactical/Risk path。

任何要改 Global default、其他 Retail、GoalType、Risk fallback 或 private-state visibility 的需求，都不是本 V1 contract 的小幅調整，必須另立 sign-off。

