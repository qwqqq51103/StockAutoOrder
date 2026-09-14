# Phase 2B.3.2B — Kevin Cadence Policy Implementation Report

日期：2026-09-11

## 1. 執行結論

Phase2B.3.2B 的 implementation correctness 已完成，結果為 PASS。這次落地的是產品 sign-off 的 Option C：把「重新評估 cadence」與「接受可執行意圖後的交易 cooldown」拆成兩條不同的控制路徑。

Candidate 只在 actor.kevin、PHASE2B2_GOAL_AWARE 且明確啟用 KevinCadenceProfile 時生效。LEGACY、PHASE2B_COMPATIBILITY、其他 Retail 與既有 Risk / event / open-order 語意均保留。

工程 correctness 已通過 compile、完整 Maven test、diff 格式檢查與 support A/B run；產品行為尚未達到最終 activation gate。987654/5000 soak 中 candidate 的 re-entry p50/p95 為 30/42 ticks，baseline 為 12/33 ticks，WAIT 後 20 ticks 內重新進入 source evaluation 的樣本為 4/11，baseline 為 85/112。因此本階段的行為結論是 REVIEW，不能宣告 candidate 已可正式啟用。

正式 Phase2B.3 activation gate 與 Phase2C 均未在本階段啟動。

## 2. 本階段 implementation scope

本次實作包含：

- source cooldown commit seam；
- Kevin-only cadence profile、bounded state、gate 與 trace；
- tactical re-check delay；
- accepted executable intent 的外部 full trade cooldown；
- rejected/no-op 的 bounded backoff；
- WAIT 不消耗 full trade cooldown；
- same-signal fingerprint 的 bounded diagnostics；
- Kevin coordinator 與 StockMarketModel wiring；
- unit、integration、long-run support tests；
- canonical RiskPauseInterval trace 的輸出與 cadence trace 的區隔。

本次刻意沒有做：

- Phase2B.3 正式 activation gate；
- threshold tuning；
- 自動 resume 原 Goal；
- BUILD_POSITION 自動轉 REDUCE_POSITION；
- EXIT、FORCED_EXIT、PANIC_SELL 等新 GoalType；
- 因單一 tactical signal 建立新 Goal；
- Phase2C；
- 林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading；
- Belief、Memory、Relationship；
- 其他 Retail 策略改造。

## 3. 實際新增與修改的 classes

### 3.1 本階段新增

- StockMainAction.model.bot.CooldownCommitMode
  - 定義 LEGACY_SOURCE_DECISION 與 EXTERNAL_EXECUTION_OUTCOME 兩種 cooldown ownership。
- StockMainAction.model.agent.KevinCadenceProfile
  - 定義 candidate 是否啟用、tactical re-check interval、trade cooldown fallback 與 rejection backoff。
- StockMainAction.model.agent.KevinCadencePolicy
  - 管理 Kevin-only 的 bounded cadence state、pre-source gate、proposal outcome 與 fingerprint。
- StockMainAction.model.agent.KevinCadenceTrace
  - 提供 bounded、可序列化的 cadence trace。

### 3.2 本階段修改

- BotStrategy
  - 增加 default cooldown commit mode 與 suggested trade cooldown seam，避免破壞既有 strategy implementation。
- AdaptiveBotStrategy
  - legacy mode 維持 source-owned cooldown；external mode 只保留 source suggestion，不在 source decision 階段 commit full cooldown。
- RegimeAwareBotStrategy
  - delegate 新 seam 到底層 Adaptive strategy。
- KevinHoldReason
  - 增加 CADENCE_RECHECK_DELAY 與 TRADE_COOLDOWN，並保留既有 COOLDOWN。
- KevinGoalDiagnostics、KevinGoalDiagnosticsSnapshot
  - 增加 bounded cadence trace 與 source evaluation / skip counters。
- KevinGoalCoordinator
  - 加入 cadence policy、pre-source gate、proposal outcome commit、mode/profile lifecycle 與 read-only opportunity gate。
- StockMarketModel
  - 增加 Kevin cadence profile wiring，並在 shared opportunity selection 前使用不改變 state 的 Kevin gate。

前置 Phase1～Phase2B.3.1 的工作樹修改仍然存在；本報告只將上述 classes 的 cadence implementation 視為本階段 scope，沒有回復、清理或覆蓋其他使用者變更。

## 4. Source cooldown seam

source strategy 原本在 AdaptiveBotStrategy.decide 內直接將 SmartOrderPlanner 算出的 cooldown 寫入 cooldownUntilTick。這會讓 GoalAware path 在尚未知道最後是 ALLOWED、WAIT、HOLD 或 risk override 前，先消耗 full cooldown。

本階段改為：

1. LEGACY_SOURCE_DECISION
   - 維持原有 source-owned cooldown；
   - AdaptiveBotStrategy 在 source decision 階段照舊 commit；
   - LEGACY 與 PHASE2B_COMPATIBILITY 使用此模式。
2. EXTERNAL_EXECUTION_OUTCOME
   - source 仍計算並暴露 suggestedTradeCooldownTicks()；
   - source decision 不寫入 full cooldown；
   - coordinator 在 candidate path 收到 StrategyExecutionResult.accepted() 後才由 KevinCadencePolicy.recordAccepted(...) commit；
   - accepted pending LIMIT 即可 commit，無須等待 fill。

external mode 只由 KevinGoalCoordinator.applySourceCadenceMode() 在「PHASE2B2 + cadence profile enabled」時開啟。profile 關閉或切回其他 mode 時，source 重新使用 legacy mode，cadence state 也 reset。

## 5. KevinCadencePolicy 的 state 與 lifecycle

Policy 只保存 bounded、Kevin-scoped cadence state：

- current Goal id；
- recheckNotBeforeTick；
- tradeCooldownUntilTick；
- rejectionBackoffUntilTick；
- last fingerprint class/hash；
- last cadence reason；
- last source evaluation tick；
- source evaluations；
- source skipped by cadence；
- source skipped by trade cooldown；
- last gate evaluation。

主要 gate：

- ALLOW_SOURCE_EVALUATION；
- TACTICAL_RECHECK_DELAY；
- TRADE_COOLDOWN；
- RISK_OWNED。

Lifecycle：

- 新 Goal id：清除前一 Goal 的 cadence state；
- cadence profile 變更：清除 candidate state；
- strategy mode 離開 candidate：回復 source legacy mode 並 reset cadence；
- 明確 reset()：清除 state 與 counters；
- 同一 tick 的第二次 source evaluation：被 bounded same-tick guard 擋下，不會再次呼叫 stateful source。

Policy 不呼叫 strategy、不建立 OrderIntent、不送出 Order、不改 Account、不改 OrderBook、不推進 Goal progress，也不取用新的 Random。

## 6. 最終 candidate runtime flow

candidate 的實際流程為：

StockMarketModel tick
→ shared market state / event / existing opportunity selection
→ Kevin read-only opportunity gate
→ KevinGoalCoordinator.prepare
→ KevinCadencePolicy.beforeSourceEvaluation
→ allowed 時只呼叫一次 AdaptiveBotStrategy / RegimeAwareBotStrategy
→ BotDecision
→ LegacyBotDecisionTacticalAdapter
→ TacticalAssessment
→ GoalAwareRetailExecutionStrategy
→ ExecutionProposal
→ BotDecisionToOrderIntentAdapter
→ RetailInvestorAI prepare / execute
→ accepted outcome 時 commit external trade cooldown
→ OrderBook.processOrders
→ settled transaction / accounting / Goal progress。

若 pre-source gate 不允許：

KevinCadencePolicy
→ coordinator 建立 zero-intent HOLD
→ 記錄 CADENCE_RECHECK_DELAY 或 TRADE_COOLDOWN
→ 不呼叫 source strategy
→ 不建立 OrderIntent
→ 不改變 account、OrderBook 或 price。

## 7. TacticalAssessment mapping

BotDecision 是既有 source compatibility contract，不被升格為新的 canonical domain model。LegacyBotDecisionTacticalAdapter 將其正規化為 TacticalAssessment，至少保留：

- source action；
- TacticalBias；
- actionable；
- tactical confidence；
- source reason；
- event active；
- tick。

mapping 的原則：

- BUY 對應 bullish tactical tendency；
- SELL 對應 bearish tactical tendency；
- HOLD、低信心、無可執行數量或 invalid input 對應 non-actionable；
- 既有 risk disposition 透過 risk adapter / RiskRecoveryPolicy 另外處理，不把 risk decision 偽裝成普通 tactical bias。

因此新 path 真正形成：

Goal + TacticalAssessment + Risk
→ GoalAwareRetailExecutionStrategy
→ ExecutionProposal
→ OrderIntent。

新 path 的普通 compatibility 判定不再呼叫 GoalDirectionCompatibility；該 class 僅保留給 Phase2B compatibility mode。

## 8. WAIT / HOLD semantics

兩者已正式分離：

| 結果 | 語意 | 是否呼叫 source | 是否建立 intent | 是否啟動 full trade cooldown |
|---|---|---:|---:|---:|
| WAIT | Goal 仍有效、tactical assessment 有意義，但方向不適合目前 Goal | 是 | 否 | 否 |
| HOLD | 無 actionable tactical proposal、低信心、不可執行、no-op 或 cadence gate 未放行 | 視原因而定 | 否 | 否 |

具體決策：

- BUILD_POSITION + normal BEARISH → WAIT；
- REDUCE_POSITION + normal BULLISH → WAIT；
- WAIT 會設定 bounded recheckNotBeforeTick；
- WAIT 不會建立 full trade cooldown；
- cadence 未到期時會產生明確 HOLD(CADENCE_RECHECK_DELAY)；
- full trade cooldown 期間會產生明確 HOLD(TRADE_COOLDOWN)；
- 沒有 tactical proposal、低信心、不可執行或 no-op 仍是 HOLD；
- WAIT path 不會呼叫 recordAccepted。

## 9. GoalAware strategy matrix

| Goal | Tactical assessment | Risk 狀態 | ExecutionProposal | cadence consequence |
|---|---|---|---|---|
| BUILD_POSITION | BULLISH、actionable、資源足夠 | normal | ALLOWED buy intent | accepted 後 full trade cooldown |
| BUILD_POSITION | normal BEARISH、assessment 有意義 | normal | WAIT、zero intent | bounded tactical re-check |
| BUILD_POSITION | HOLD、低信心、數量為零 | normal | HOLD | bounded no-op/rejection backoff；不啟動 full cooldown |
| REDUCE_POSITION | BEARISH、actionable、持股與流動性足夠 | normal | ALLOWED sell intent | accepted 後 full trade cooldown |
| REDUCE_POSITION | normal BULLISH、assessment 有意義 | normal | WAIT、zero intent | bounded tactical re-check |
| 任一有效 Goal | tactical / market invalid | invalid | HOLD | 不建立 intent |
| 任一 Goal | risk defensive required | risk-owned | RISK_OVERRIDE 或 zero-intent risk proposal | 由 RiskRecoveryPolicy 管理，不消耗 normal trade cadence |
| PAUSED | recovery 尚未完成 | risk-owned | bounded defensive maintenance 或 zero-intent fallback | Goal 維持 PAUSED |

ExecutionProposal 是 proposal layer，不是第二個 matching engine。只有既有 execution pipeline 接受 intent 後，才進入原本的 pending order / OrderBook 流程。

## 10. Tactical re-check policy

candidate profile 的 engineering candidate default 為：

- tactical re-check interval：6 ticks；
- trade cooldown fallback：3 ticks；
- rejection/no-op backoff：3 ticks。

這些值是 bounded support run 用的 implementation candidate，不是產品最終 tuning，也沒有在本階段修改 thresholds。

WAIT、no-op 或 rejected outcome 會設定下一個 not-before tick。pre-source gate 在到期前直接回傳 HOLD，避免每 tick 重複進入 source、tactical adapter 與 GoalAware strategy。

目前 fingerprint 主要用於 bounded trace、same-signal analysis 與 replay evidence；第一版沒有增加一個獨立的「同 fingerprint 永久 suppress」規則，也沒有在未經 sign-off 下加入 material-change early recheck threshold。這樣可避免 cadence diagnostics 反過來成為另一個未定義的策略引擎。

## 11. Full trade cooldown policy

full trade cooldown 的唯一 candidate trigger 是：

GoalAware proposal = ALLOWED
且
RetailInvestorAI.executePreparedIntent(...) 回報 accepted。

accepted 可以代表 LIMIT intent 已被既有執行管線接受並進入 pending order；不要求該 tick 已 fill。cooldown duration 優先使用 source suggestedTradeCooldownTicks()，source 沒有 suggestion 時才使用 profile fallback。

以下結果不會啟動 full trade cooldown：

- WAIT；
- cadence HOLD；
- low-confidence HOLD；
- no executable quantity；
- no-op；
- rejected intent；
- risk override。

因此 WAIT 不會把 tactical mismatch 錯誤地記成已交易。

## 12. Rejection / no-op backoff

ALLOWED proposal 若沒有 intent，或 intent 未被 execution pipeline 接受，只設定 rejectionBackoffUntilTick，並與既有 re-check deadline 取最大值。

bounded backoff 的目的：

- 避免同一個不可執行狀態每 tick spin；
- 不把 rejected/no-op 偽裝成成功交易；
- 不阻塞 risk-owned maintenance；
- 不產生第二個 source cooldown；
- 保持下一次 re-evaluation 可追蹤。

## 13. Same-signal fingerprint

fingerprint 是 bounded evidence，不是新的 execution truth。它由下列資料組成：

- current Goal id；
- source action；
- tactical bias；
- reason code；
- 0～10 的 confidence bucket；
- event active / no event。

hash 使用 deterministic Java String hash，不使用 Random。class 與 hash 都有長度上限，trace list 也有上限。每次 source proposal 都更新目前 fingerprint，因此可在 support run 中觀察同訊號重複與 cadence skip，而不洩漏到正式 UI。

## 14. RiskRecoveryPolicy integration

Risk cadence 仍由 RiskRecoveryPolicy 負責；KevinCadencePolicy 不重寫 risk recovery。

- Goal PAUSED 時，pre-source gate 將 cycle 標示為 risk-owned；
- risk-owned cycle 可 bypass normal trade cooldown，確保 defensive maintenance 不被一般交易節奏凍結；
- same-tick duplicate source guard 仍存在，避免同一 tick 重複 evaluation；
- risk resolved 前，原 Goal 不 resume；
- risk resolved 後，才由既有 recovery lifecycle resume 原 Goal；
- risk outcome 不會消耗 normal Goal trade cooldown。

## 15. Max-pause fallback

max-pause fallback 保持第一版 sign-off 的 bounded defensive maintenance 語意：

- Goal 保持 PAUSED；
- 允許 bounded defensive maintenance；
- 使用 exposure、open-order state、hysteresis、stable ticks 與既有 RiskRecoveryPolicy 判斷；
- risk resolve 前不自動 resume；
- 不自動將 BUILD 改成 REDUCE；
- 不新增 EXIT、FORCED_EXIT、PANIC_SELL；
- 不因單一 tactical signal 建立新 Goal；
- 使用 RISK_PAUSE_FALLBACK 等明確 state / diagnostics。

本階段只增加 cadence trace，沒有改變上述 fallback policy。

## 16. Event 與 open-order boundary

event suppression、market event effect、pending order、open-order obstruction 與 order age 仍沿用既有 pipeline：

- cadence gate 不取代 event policy；
- cadence gate 不取消 open order；
- cadence gate 不改寫 OrderBook priority / matching；
- event active 的 fingerprint 只供 trace 分類；
- open-order obstruction 仍由既有 strategy / risk / execution layer 處理；
- cadence skip 不會產生一張隱藏 order。

## 17. ExecutionUrgency / ExecutionStyle 是否實際影響 execution

結論：YES，既有語意保留且實際生效，不是顯示用裝飾 enum。

GoalAware strategy 仍呼叫既有 SmartOrderPlanner：

- ExecutionUrgency 會參與 urgency classification；
- ExecutionStyle.PASSIVE 會調整 LIMIT price offset；
- ExecutionStyle.AGGRESSIVE 在 liquidity 足夠時可將 execution 改為 MARKET；
- ExecutionStyle.DEFENSIVE 由 risk override path 使用；
- ExecutionUrgency.EMERGENCY 對應 bounded defensive execution；
- final intent 仍由既有 adapter 與 RetailInvestorAI pipeline 送出。

cadence policy 不自行創造另一套 urgency/style，也沒有將它們只寫進 diagnostics。

## 18. 三種 rollback mode

三種 mode 均保留：

1. LEGACY
   - existing source strategy 與 source-owned cooldown；
   - 預設模式；
   - cadence profile 關閉。
2. PHASE2B_COMPATIBILITY
   - 保留 Phase2B compatibility execution path；
   - 可使用 GoalDirectionCompatibility 的相容語意；
   - source cooldown 仍為 legacy ownership。
3. PHASE2B2_GOAL_AWARE
   - 使用 GoalAwareRetailExecutionStrategy；
   - 只有再加上 cadence profile enabled 才進入 Phase2B.3.2B candidate；
   - cadence external ownership 只在這個 opt-in candidate 開啟。

切換 mode 或關閉 profile 時，不會刪除 legacy / compatibility implementation，也不會留下外部 cooldown 造成跨 mode 污染。

## 19. Kevin-only isolation

candidate activation condition 是：

actor.kevin
且
PHASE2B2_GOAL_AWARE
且
KevinCadenceProfile.enabled() == true。

StockMarketModel 只對 Kevin coordinator 設定此 profile。其他 Retail 不取得 KevinCadencePolicy，不切換 external cooldown mode，也不使用 cadence gate。shared opportunity selection 中的 Kevin gate 是 read-only，沒有為其他 actor 改變策略、state 或 random stream。

stable identity actor.kevin 沒有改變；沒有建立第二個 Trader、Account 或 Portfolio。

## 20. Information boundary

Goal、TacticalAssessment、RiskRecovery、cadence deadlines、fingerprint 與 pause state 均維持 model / diagnostics / test boundary：

- 不新增正式 UI 欄位；
- 不把 private Goal / Tactical / Risk state 投影成正式 user-facing actor data；
- cadence trace 只作 bounded diagnostics 與 validation evidence；
- existing UI actor projection 不被擴張；
- Account、OrderBook、transaction truth 仍走原本 canonical path。

## 21. RNG、stateful source 與 determinism

本階段沒有新增 architecture / diagnostics Random draw。pre-source gate、read-only opportunity gate、fingerprint hash 與 trace replacement 都是 deterministic。

candidate 仍只會在 gate allow 時呼叫一次 stateful source strategy。因為 candidate 改變 Kevin 的 eligibility，市場後續結果可能改變；這是預期的 market feedback，不是額外 random draw。

support replay：

PHASE2B32_DETERMINISM|seed=42|ticks=1500|candidate=true|result=PASS|trace=05cda0f20a54218c|state=277d5c34fca33bdb

## 22. Diagnostics 與 canonical pause interval trace

KevinGoalDiagnostics 增加 bounded cadence trace collection，並提供：

- source evaluations；
- source skipped by cadence；
- source skipped by trade cooldown；
- gate；
- source attempted / not attempted；
- recheck deadline；
- trade cooldown deadline；
- rejection backoff deadline；
- fingerprint class/hash；
- proposal disposition；
- execution outcome。

同一 tick + Goal 的 trace 會更新 execution outcome，不會重複計數。

Risk trace 與 cadence trace 明確分開。canonical risk pause interval 仍使用既有 RiskPauseInterval。987654/5000 candidate sample 中可觀察到：

- goal 8：1127–1432，305 ticks，LEGACY_RISK_OVERRIDE；
- goal 30：3313–3497，184 ticks，OPEN_ORDER_OBSTRUCTION；
- goal 24：3055–3206，151 ticks，LEGACY_RISK_OVERRIDE；
- goal 34：4558–4694，136 ticks，LEGACY_RISK_OVERRIDE；
- goal 14：2355–2490，135 ticks，OPEN_ORDER_OBSTRUCTION。

這些 pause interval 不被誤計為 trade cooldown，也不代表 Goal 已被自動 resume。

## 23. Unit tests

新增與執行的直接 correctness tests：

- KevinCadencePolicyTest
  - WAIT schedule 且不啟動 trade cooldown；
  - accepted 使用 source suggestion；
  - rejected/no-op 只產生 backoff；
  - risk-owned bypass normal trade cooldown；
  - reset 清除 state 與 counters。
- KevinGoalCoordinatorCadenceTest
  - source skip cadence；
  - read-only opportunity gate；
  - accepted proposal 開始 external full cooldown，下一 tick source 不再被呼叫。
- AdaptiveBotCooldownCommitModeTest
  - external mode 不 commit legacy source cooldown；
  - 切回 legacy 後 source cooldown 恢復。

選定測試結果：10 tests，0 failures，0 errors，0 skipped。

## 24. Integration tests

完整測試也涵蓋：

- StockMarketModel Kevin Goal integration；
- Kevin Goal mode；
- GoalAwareRetailExecutionStrategy；
- TacticalAssessment；
- BotDecision adapter；
- RiskRecoveryPolicy；
- RiskPauseInterval；
- Account / OrderBook / transaction flow；
- existing competition、market、chart、Swing 與 concurrency tests。

support run 本身是 KevinCadencePolicySupportRunTest，明確標示為非 activation gate 的 correctness / evidence run。

## 25. Support run 設計

support harness 使用相同 market configuration 比較：

- baseline：PHASE2B2_GOAL_AWARE + cadence OFF；
- candidate：PHASE2B2_GOAL_AWARE + KevinCadenceProfile.experimentalCandidate()；
- formal support：4 seeds × 1500 ticks：42、1001、20260911、987654；
- soak support：seed 987654 × 5000 ticks；
- candidate replay：seed 42 × 1500 ticks。

每 tick 驗證：

- cash / inventory conservation；
- account non-negative；
- open order valid；
- 一 tick 一 Kevin cycle；
- actor.kevin stable identity；
- coordinator identity；
- bounded Goal / pause / cadence traces；
- WAIT 沒有 active full cooldown；
- cadence counter 與 trace consistency；
- market price / transaction finite；
- determinism。

## 26. Formal 4×1500 A/B 結果

下表的 re-entry 定義是 WAIT episode 後到下一次真正 source evaluation 的 tick distance；orders/100 以 source evaluation 為分母。

| seed | source eval baseline/candidate | candidate cadence skip | candidate trade skip | re-entry p50/p95 baseline | re-entry p50/p95 candidate | ≤20 baseline/candidate |
|---:|---:|---:|---:|---:|---:|---:|
| 42 | 1459 / 1053 | 217 | 186 | 12 / 32 | 6 / 35 | 27/33 / 5/6 |
| 1001 | 1461 / 833 | 327 | 291 | 9 / 22 | 12 / 42 | 46/51 / 9/12 |
| 20260911 | 1468 / 843 | 310 | 313 | 9 / 27 | 36 / 42 | 30/34 / 1/3 |
| 987654 | 1431 / 924 | 209 | 293 | 10 / 36 | 9 / 36 | 57/77 / 1/2 |

formal run 的共同結果：

- 所有 hard invariants PASS；
- candidate source evaluations 均下降，cadence / trade cooldown skip 均有實際 trace；
- WAIT 沒有消耗 full trade cooldown；
- candidate re-entry improvement 並不穩定，不能視為產品改善；
- candidate 仍需要下一階段產品 tuning / activation decision。

## 27. 987654/5000 soak 結果

| metric | baseline | candidate | observation |
|---|---:|---:|---|
| source evaluations | 4852 | 2809 | candidate source calls 明顯降低 |
| source skipped by cadence | 0 | 878 | bounded re-check 有生效 |
| source skipped by trade cooldown | 0 | 1168 | accepted outcome cooldown 有生效 |
| re-entry p50 / p95 | 12 / 33 | 30 / 42 | candidate tail 變差 |
| WAIT re-entry ≤20 | 85/112 | 4/11 | candidate 未達 activation 期待 |
| HOLD root | COOLDOWN:2306 | TRADE_COOLDOWN:1168 | legacy root 轉為 explicit candidate root |
| orders / 100 source eval | 18.4666 | 29.6903 | source sample 減少但每次 accepted density 上升 |
| rolling-10 max | 10 | 10 | 沒有新增 burst |
| same-signal repeat | 3349/4852 | 1914/2809 | 絕對量下降，比例約 69.02% → 68.14% |
| max no-progress stall | 368 | 314 | stall max 改善 |
| stall warnings | 1 | 2 | warning count 變差，整體判定混合 |
| risk pause intervals | 89 | 33 | risk trace 與 invariants PASS |
| market transactions | 22248 | 21648 | 市場仍有充分交易 |
| other Retail limit fills | 1363 | 1557 | 預期的 shared-market feedback，需持續監測 |
| end price | 7.9200 | 8.9400 | deterministic market feedback |

support gate output：

PHASE2B32_SUPPORT_GATE|result=PASS|runs=AB-4x1500+AB-987654x5000|activationGate=DEFERRED|phase2c=NOT_STARTED|thresholdTuning=NONE

## 28. Re-entry analysis

本 implementation 已證明 WAIT 與 trade cooldown 的 state ownership 正確，但不代表 candidate 已改善行為：

- baseline soak p50/p95：12 / 33；
- candidate soak p50/p95：30 / 42；
- baseline WAIT ≤20：85/112；
- candidate WAIT ≤20：4/11。

candidate 的 bounded cadence 確實降低 source evaluation，但目前 profile 的 6 tick re-check 加上 source 建議 cooldown，會在部分 market path 形成較長的再進入尾端。這是目前最大產品風險，也是 Ready for Final Activation Gate = NO 的主要原因。

## 29. Anti-spam、orders 與 Goal health

Anti-spam correctness：

- candidate source calls 下降；
- candidate same-signal repeat 絕對數下降；
- same-signal ratio 略降；
- rolling-10 max 與 baseline 相同，未出現新增 burst；
- WAIT 不產生 intent，也不觸發 full cooldown。

Goal health：

- soak max no-progress stall 由 368 降至 314；
- 但 stall warning 由 1 增至 2；
- 因此不能宣告 Goal health cleanly improved，暫列 SAME / mixed。

## 30. Risk、market health 與其他 Retail drift

Risk：

- RiskRecoveryPolicy 語意未被 cadence policy 取代；
- candidate risk-owned maintenance 可 bypass normal trade cooldown；
- canonical pause interval 可追蹤；
- no auto resume、no BUILD→REDUCE、no new emergency GoalType；
- hard risk/account/order invariants 全數通過。

Market health：

- 所有 formal / soak runs 都有正交易量；
- price、transaction、account values 均 finite；
- no negative cash / inventory；
- no invalid open order；
- OrderBook 仍是唯一 matching engine。

Other Retail drift：

- candidate 只改變 Kevin eligibility，沒有為其他 Retail 增加 random draw 或 cadence state；
- other Retail fills 在 soak 為 1363 → 1557，屬 shared-market feedback；
- 目前沒有專用的其他 Retail source-call audit，因此不能把 drift 宣告為完全無風險；
- 本報告將其標示為 EXPECTED_MARKET_FEEDBACK_ONLY，列入下一階段監測。

## 31. Hard invariants 與 determinism

已驗證的 hard invariants：

- OrderBook 是唯一 matching engine；
- UserAccount / AccountLedger 是唯一 writable accounting truth；
- price 只由實際成交改變；
- settled holdings 才推進 Goal progress；
- actor.kevin stable identity 不變；
- 沒有第二個 Trader / Account / Portfolio；
- source skip 不建立 hidden intent；
- WAIT 不啟動 full trade cooldown；
- risk pause 不被 cadence 直接 resume；
- no new architecture / diagnostics Random draw；
- other Retail 保持 legacy；
- private Goal / Tactical / Risk state 不進正式 UI。

determinism：

- candidate replay hash 與 state hash 一致；
- full support run PASS；
- git diff --check PASS。輸出中的 LF/CRLF warning 是既有 Windows line-ending normalization warning，沒有 whitespace error。

## 32. Implementation acceptance A～X

| 項目 | 結果 |
|---|---|
| A. Phase2B.3.2B Implementation | PASS |
| B. Source Cooldown Seam | PASS |
| C. Kevin-only Isolation | PASS |
| D. WAIT Full-cooldown Consumption | NO |
| E. Full Trade Cooldown Trigger | ALLOWED 且 executable intent 被 RetailInvestorAI 接受後立即 commit，fill 不要求 |
| F. Tactical Re-check Policy | WAIT / no-op / rejection 設定 bounded not-before tick，未到期以 HOLD skip，risk-owned 不消耗 normal cadence |
| G. Baseline Re-entry p50/p95 | 12 / 33 ticks（987654/5000 soak） |
| H. Candidate Re-entry p50/p95 | 30 / 42 ticks（987654/5000 soak） |
| I. Baseline→Candidate Re-entry ≤20 | NO；4/11 低於 baseline 85/112 |
| J. HOLD root shift | 預期的 COOLDOWN → explicit TRADE_COOLDOWN / CADENCE_RECHECK_DELAY，formal seed 亦可能受 event root 影響 |
| K. Orders/100 | 18.4666 → 29.6903（soak，source evaluation denominator） |
| L. Rolling 10 max | SAME：10 → 10 |
| M. Same-signal Spam | PASS（絕對量下降、比例略降、無新增 burst） |
| N. Goal Stall | SAME / mixed（max stall 改善，但 warning 1 → 2） |
| O. Risk Regression | PASS |
| P. Market Health | PASS |
| Q. Other Retail Drift | EXPECTED_MARKET_FEEDBACK_ONLY，需後續 audit |
| R. Determinism | PASS |
| S. Hard Invariants | PASS |
| T. Maven | 302 tests、0 failures、0 errors、2 skipped |
| U. Behavioral Verdict | REVIEW |
| V. Ready for Final Activation Gate | NO |
| W. Default Mode | LEGACY |
| X. Phase2C | NOT STARTED |

## 33. 驗證命令與結果

已執行：

- mvn -q -DskipTests compile：PASS；
- mvn clean test-compile：PASS；
- mvn -q test：PASS，302 tests、0 failures、0 errors、2 skipped；
- git diff --check：PASS，只有既有 LF/CRLF warning；
- KevinCadencePolicySupportRunTest：PASS，4×1500 + 987654×5000 support，activation gate deferred；
- candidate deterministic replay：PASS。

2 個 skipped 是既有 headless / Swing lifecycle 條件，不是 Phase2B.3.2B failure。

## 34. Remaining risks

1. Candidate re-entry tail 目前比 baseline 長，尤其 987654/5000 的 p50/p95 與 ≤20 指標均惡化。
2. source suggested cooldown 在 accepted path 可能大於 profile fallback，與 6 tick tactical re-check 疊加後造成長 cooldown。
3. Goal stall warning count 在 soak 上升，雖然 max stall 下降，仍需產品層定義「改善」門檻。
4. Other Retail drift 目前只有 shared-market feedback evidence，沒有完整的 actor-level source-call attribution。
5. Same-signal fingerprint 已可追蹤，但 material-change early recheck 尚未定義；若下一階段要加入，必須先有明確產品 threshold 與 regression test。
6. Risk / open-order / event interaction 在更長樣本與不同 market regime 仍需 final activation gate 驗證。
7. 目前 support run 是 correctness evidence，不是正式產品 balance 或 activation sign-off。

## 35. Phase2B.3 readiness

Implementation correctness：YES。

Ready for final activation gate：NO。

下一階段可使用本階段留下的 cadence counters、fingerprint、execution outcome、RiskPauseInterval 與 support harness 進行正式 activation validation；在取得新 sign-off 前，不應改變 candidate threshold，也不應把 candidate 設成預設模式。

## 36. Default 與 Phase2C 狀態

- Default LEGACY：保留，未改成 candidate。
- PHASE2B_COMPATIBILITY：保留，未刪除。
- PHASE2B2_GOAL_AWARE：保留，可明確 opt-in cadence profile。
- Phase2C：NOT STARTED。

## 37. Git diff summary

本工作樹包含前置 migration phases 的既有修改；git diff --stat 對目前 tracked changes 的摘要為：

- 14 個 tracked files；
- 538 insertions；
- 34 deletions。

本階段另新增尚未納入 tracked diff stat 的 bounded implementation、tests 與本報告。主要檔案為：

- StockMainAction/src/main/java/StockMainAction/model/bot/CooldownCommitMode.java
- StockMainAction/src/main/java/StockMainAction/model/agent/KevinCadenceProfile.java
- StockMainAction/src/main/java/StockMainAction/model/agent/KevinCadencePolicy.java
- StockMainAction/src/main/java/StockMainAction/model/agent/KevinCadenceTrace.java
- StockMainAction/src/test/java/StockMainAction/model/agent/KevinCadencePolicyTest.java
- StockMainAction/src/test/java/StockMainAction/model/agent/KevinGoalCoordinatorCadenceTest.java
- StockMainAction/src/test/java/StockMainAction/model/bot/AdaptiveBotCooldownCommitModeTest.java
- StockMainAction/src/test/java/StockMainAction/model/KevinCadencePolicySupportRunTest.java
- docs/implementation/phase-2b32-kevin-cadence-policy-implementation-report.md

## 38. 最終判定

Phase2B.3.2B implementation 已完成且可回滾、可測試、可追蹤，Option C 已真正落地；WAIT / HOLD 已正式分離，GoalDirectionCompatibility 已退出新 GoalAware normal-decision path，Risk recovery 仍是 bounded defensive maintenance。

但 candidate 的長跑行為尚未通過產品 activation gate。現階段應維持：

Implementation = PASS

Behavioral activation = REVIEW

Default = LEGACY

Phase2C = NOT STARTED
