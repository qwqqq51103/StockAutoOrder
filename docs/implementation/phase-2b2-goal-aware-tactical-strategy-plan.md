# Phase 2B.2 — Goal-aware Tactical Strategy Refinement Planning

文件狀態：Planning only
文件日期：2026-09-11
適用角色：Kevin（actor.kevin；既有 RetailInvestorAI / retail bot index 3）
本階段結論：規劃可進入實作，但本文件不包含 Phase2B.2 生產程式實作，也不啟動 Phase2C。

## 1. Executive Summary

### 1.1 一句話結論

Phase2B.1 已證明 Kevin 的 Goal → Strategy → OrderIntent 垂直切片在帳務、撮合、確定性與長跑穩定性上成立，但目前把「Goal 與本 tick 戰術方向不相容」直接表示成 BLOCKED，導致一般情境下的阻擋率偏高；Phase2B.2 應將一般反向訊號改為有語義的 WAIT，並以獨立的 TacticalAssessment、ExecutionUrgency、ExecutionStyle 與風險恢復政策重新組合決策。

### 1.2 Phase2B.1 已成立的部分

- Goal 已位於舊 BotDecision 之前，並由 KevinGoalCoordinator 持有。
- Goal 目前只使用 BUILD_POSITION 與 REDUCE_POSITION，符合「先完成 Kevin 最小垂直切片」的範圍。
- Strategy 仍透過既有 BotStrategy 計算，沒有重寫指標、重建帳戶或繞過 OrderBook。
- OrderIntent 仍是既有五欄位 NEW ORDER 請求；成交後才以 settled account progress 更新 Goal。
- 所有長跑中都維持庫存守恆、現金守恆、無負資金/負持股、無雙重 strategy cycle、無同 tick 跨 Goal 完成與建立等不變量。
- default feature flag 仍為 OFF，其他五名重要角色未被誤遷移。

### 1.3 Phase2B.1 暴露的玩法問題

Phase2B.1 的主要問題不是技術錯誤，而是語義分層不足：

1. Goal 是跨 tick 的結果導向狀態。
2. 舊 BotDecision 同時攜帶戰術方向、信心、風險來源與部分下單參數。
3. GoalDirectionCompatibility 看到 BUILD + SELL 或 REDUCE + BUY 時，會把一般反向訊號判為 BLOCKED_BY_GOAL。
4. 這使「現在不適合執行」看起來像「Goal 阻止了 Strategy」，而非「Goal 仍成立，但本 tick 選擇等待」。
5. 風險防守又會透過 RISK_OVERRIDE 暫停 Goal；若未滿足固定的價格恢復條件，Goal 可能維持 PAUSED 很久，形成行為上的 deadlock。

### 1.4 本階段推薦

推薦採用 Option 2：Extract Tactical Assessment，並保留相容層：

- 不重寫 BotSignalEngine、AdaptiveBotStrategy 或現有風控數值。
- 以純轉換器把既有 BotDecision 映射成 TacticalAssessment。
- 由 Goal-aware strategy 以 Goal × Tactical × Risk 產生 ExecutionProposal。
- ExecutionProposal 正式加入 WAIT、ExecutionUrgency 與 ExecutionStyle 的語義。
- BLOCKED_BY_GOAL 保留供舊相容模式與遷移診斷使用，但 Phase2B.2 新路徑不再用它表示一般反向訊號。
- 風險仍可優先於 Goal，但風險恢復改以「可觀測、可分段、可限時」的 RiskRecoveryPolicy 管理，不再只等待價格回到成本線附近。
- OrderBook、UserAccount、AccountLedger、OrderIntent、價格形成規則與既有 UI 公開資訊邊界不變。

### 1.5 重要決策摘要

| 議題 | Phase2B.2 決策 |
|---|---|
| TacticalAssessment | 新增純 domain boundary；既有訊號 REUSE，BotDecision 以 ADAPT 方式接入 |
| BotDecision | ADAPT；暫時保留為 legacy compatibility DTO，不升格為最終 domain model |
| 一般反向訊號 | WAIT；不建立 OrderIntent，不改 Goal 狀態 |
| 無訊號/低信心/不可執行 | HOLD；與 WAIT 分開統計 |
| 風險高於 Goal | RISK_OVERRIDE / DEFENSIVE，風險暫時優先；不依單一戰術訊號反轉 Goal |
| Risk pause | 建立可恢復的 defensive episode，使用 bounded recovery 與 hysteresis |
| OrderBook / Account | 預期 NONE；沿用既有命令與帳務閘道 |
| Phase2B.2 實作 | 規劃 Go；本回合尚未實作 |
| Phase2C | NOT STARTED |

## 2. Phase2B.1 Evidence

### 2.1 來源與證據標記

本文件使用以下標記：

- [事實]：可由目前版本的程式、測試或既有報告直接核對。
- [推論]：由多個事實推導出的玩法或架構判斷。
- [待確認]：需要 Phase2B.3 長跑、企劃數值決策或後續人工驗收才能定案。

主要證據來源：

- docs/implementation/phase-2b1-kevin-goal-hardening-report.md
- docs/implementation/phase-2b-kevin-goal-strategy-intent-report.md
- docs/architecture/current-state.md
- docs/architecture/target-architecture.md
- docs/architecture/domain-model.md
- docs/architecture/migration-plan.md
- docs/architecture/gaps.md
- docs/architecture/adr/ADR-0001-orderbook-account-truth.md
- docs/gdd/03-npc-market-roles.md
- docs/gdd/04-player-information-and-inference.md
- docs/gdd/05-player-trading-assets-and-influence.md
- docs/gdd/07-career-long-term-world.md
- docs/gdd/09-next-phase-gameplay-plan.md
- 實際 production classes 與現有測試。

### 2.2 固定 seed 結果

以下數字是 Phase2B.1 報告的正式 aggregate baseline。百分比的 denominator 是一般方向相容性判斷中的 normal BUY/SELL decision，不包含 risk override。

| Seed / tick | Goal 結果 | Strategy 呼叫 | BUY / SELL / HOLD | Normal blocked rate | Risk pause / resume | 最長 pause | 結束時 paused |
|---|---:|---:|---:|---:|---:|---:|---:|
| 42 / 1500 | completed 11、aborted 2、failed 0 | 1110 | 149 / 127 / 1224 | 62.75% | 21 / 21 | 94 | false |
| 1001 / 1500 | completed 9、aborted 6、failed 0 | 349 | 56 / 42 / 1402 | 39.36% | 4 / 2 | 757 | true；334 ticks |
| 20260911 / 1500 | completed 13、aborted 2、failed 0 | 957 | 107 / 99 / 1294 | 71.79% | 11 / 11 | 361 | false |
| 987654 / 1500 | completed 21、aborted 3、failed 0 | 1048 | 177 / 108 / 1215 | 57.78% | 15 / 13 | 117 | true；30 ticks |
| 987654 / 5000 | completed 29、aborted 6、failed 0 | 1410 | 212 / 142 / 4646 | 59.28% | 20 / 18 | 1489 | true；1582 ticks |

解讀：

- [事實] 4 組 1500 tick 中有 3 組 normal blocked rate 高於 50%，5000 tick 長跑仍為 59.28%，不是短樣本偶然值。
- [事實] seed 1001 雖低於 50%，仍有 39.36%，且最後 paused 334 ticks，不能視為已解決。
- [事實] strategy cycle 數量沒有因 block rate 高而產生重複執行；問題是語義與行為結果，不是一次 tick 被呼叫多次。
- [事實] 風險 condition 一旦被判定 resolved，報告記錄的 resolved → resume 最大 lag 為 0。
- [推論] 高 block rate 的主因是一般方向衝突被當成硬拒絕，而非 risk recovery 的等待延遲。
- [推論] 長 pause 的主因是 risk predicate 長期不成立，不是 scheduler、EDT 或 OrderBook 卡死。

### 2.3 長跑不變量

Phase2B.1 5000 tick 與各 1500 tick 驗證持續檢查：

- 每 tick 的 inventory conservation。
- 每 tick 的 total cash 在容許誤差 $0.01 內。
- 不得出現負現金、負持股、非有限價格或非正數量的 open order。
- 沒有雙重 strategy cycle。
- 沒有同一 tick 完成一個 Goal 又建立另一個 Goal。
- Goal history bounded 在 512 以內。
- OrderBook 仍是唯一撮合來源，帳務仍由既有帳戶/ledger 維護。

這些 invariant 是 Phase2B.2 的硬性不可回歸條件。

### 2.4 Diagnostics correction 與 observability gap

- [事實] Phase2B.1 初版把 paused calendar time 混入 active stall/dead 判斷，曾出現 max 1646、dead 1、stalled 2。
- [事實] 修正 active window 後，seed987654 5000 的 active maxNoProgress 為 152，dead/stalled 均為 0。
- [事實] 目前 KevinGoalDiagnostics 主要暴露 aggregate，例如 longestPausedTicks；現有 long-run test 沒有把 1489 ticks 的 pause 逐 tick 列出 pauseStartTick、pauseEndTick、Goal ID、風險原因與持倉變化。
- [探索性追蹤] 以 reflection 與自訂 clock 追蹤時，可以觀察到結束時仍在 paused 的一段長 interval；但該追蹤環境與正式 JUnit aggregate 的 tick 邊界有一 tick 差異，因此不把探索性起訖或 Goal ID 當成官方驗收基線。

Phase2B.3 必須補上 canonical RiskPauseInterval trace，否則「最長 pause 1489」只能回答長度，不能回答哪一個風險條件、哪一個 Goal、何時實際進入與離開。

## 3. Current Kevin Decision Path Audit

### 3.1 啟動與角色綁定

目前可核對的呼叫鏈：

1. StockMarketSimulation.main 建立 Swing 應用。
2. StockMarketModel 建立 OrderBook、Stock、market makers、RetailInvestorAI、其他 actor 與 player。
3. StockMarketModel.initializeKevinGoalCoordinator() 在 retailInvestors.get(3) 上綁定 actor.kevin。
4. initializeRetailInvestors() 對每名 retail bot 建立獨立的 RegimeAwareBotStrategy(BotPersonality.forIndex(i), i)。
5. Kevin 的 identity adapter 不持有第二個帳戶，也不取代 RetailInvestorAI 的帳戶。

相關位置：

- StockMarketModel.java：KEVIN_RETAIL_INDEX、coordinator field、initializeKevinGoalCoordinator()、initializeRetailInvestors()。
- phase-1-named-actors-plan.md：Kevin 與既有 RetailInvestor4 / bot index 3 的穩定 mapping。

### 3.2 每 tick 的市場與交易順序

StockMarketModel.runSimulationTick() 的核心順序為：

1. 增加 timeStep。
2. 更新事件狀態。
3. 執行 market maker。
4. 執行 NoiseTraderAI。
5. 執行 institutions。
6. 執行 retail investor decisions。
7. 執行 MainForce。
8. 在 lock 下呼叫 orderBook.processOrders(stock)。
9. 更新 analyzer、indicator、listeners、inventory validation。
10. 若 Kevin migration flag 開啟，執行 KevinGoalCoordinator.onAfterSettlement()，以 settled account 更新 Goal progress。

因此：

- Strategy 產生意圖時看到的是本 tick settlement 前的 read-only snapshot。
- Goal completion 使用 settlement 後的實際持股，而不是 accepted order、frozen shares 或 open order quantity。
- Phase2B.2 不得把 tactical decision 直接提前寫入持股或現金。

### 3.3 Kevin ON path

在 executeRetailInvestorDecisions() 中，Kevin 開啟 migration 時目前是：

1. ensureGoalBeforeStrategy() 先確保有 active Goal。
2. RetailInvestorAI.prepareBotExecution(snapshot) 綁定既有 shared OrderBook，執行 cancel maintenance 與 open-order guard。
3. KevinGoalCoordinator.prepare(...) 建立 ExecutionContext。
4. LegacyRetailExecutionStrategy.propose(context) 讓 legacy strategy 只計算一次 BotDecision。
5. GoalDirectionCompatibility 比較 Goal type 與 BotDecision action。
6. BotDecisionToOrderIntentAdapter 將允許的決策轉為 0 或 1 個既有 OrderIntent。
7. RetailInvestorAI.executePreparedIntent() 透過既有 executeIntent → Trader → StrategyPipeline → AccountRiskPolicy → IntentExecutor → OrderBook。
8. tick settlement 後 onAfterSettlement() 以 settled shares 計算 progress。

### 3.4 Kevin OFF path 與非 Kevin path

- Kevin migration OFF 時走既有 strategy.decide(snapshot, aggressive) → investor.executeBotDecision(...)。
- 其他 retail actor 仍走原有 local path。
- Elite / MainForce / institution / NoiseTraderAI 不應因 Phase2B.2 被重新接入 Goal-aware tactical boundary。
- 舊 RetailInvestorAI.makeDecision(stock, orderBook, model) 存在較早的直接技術判斷路徑，但目前 StockMarketModel 主 tick 並不使用它；Phase2B.2 不應把它與 Kevin 的現行垂直切片混合。

### 3.5 事實、推論與未知

| 類型 | 結論 |
|---|---|
| [事實] | OrderBook 是唯一 matching authority；AccountLedger / UserAccount 是帳務真相 |
| [事實] | Kevin coordinator 是 Goal 與 progress owner |
| [事實] | Legacy strategy 仍是 tactical signal、風控與部分 execution hint 的來源 |
| [推論] | 新 boundary 應放在 legacy BotDecision 之後、OrderIntent 之前 |
| [待確認] | ExecutionStyle 的具體 spread、liquidity、urgency threshold 要由企劃與 Phase2B.3 數據共同定案 |

## 4. BUY / SELL / HOLD Semantic Audit

### 4.1 現有語義層

| 層 | 現在的型別/欄位 | 實際語義 | 主要問題 |
|---|---|---|---|
| Tactical action | BotDecision.Action.BUY/SELL/HOLD | legacy policy 的本 tick 方向與是否有動作 | BUY/SELL 同時被當成訊號與 executable action |
| Market signal | TradingSignal.BUY/SELL/HOLD | 送入舊 StrategyPipeline 的交易方向 | 與 BotDecision action 需要轉換，語義未明確分離 |
| Goal compatibility | GoalDirectionCompatibility.Verdict | Goal 是否接受本 tick 方向 | 一般反向被直接判為 BLOCKED |
| Proposal disposition | ExecutionProposal.Disposition | strategy output 的結果 | HOLD、blocked、risk override 混在同一層呈現 |
| Order command | OrderIntent.side | 真正送往執行閘道的 NEW ORDER side | 是執行命令，不應反推 Goal |
| Matching | Order / Trade side | OrderBook 實際撮合與成交 | 是市場事實，不是 strategy 意圖 |

### 4.2 BUY / SELL 的問題

目前 BUY / SELL 至少包含三種概念：

1. 對市場短期方向的 tactical bias。
2. 對既有持倉的交易動作。
3. 最終要不要產生一張可送出的 order command。

例如：

- BUILD + BUY：通常是 Goal 相容且可執行。
- BUILD + SELL：可能只是本 tick 的 bearish tactical signal，不一定代表玩家或 NPC 真要減倉。
- BUILD + SELL 且 drawdown / stop risk 過高：才是有正當理由的 defensive opposite action。
- REDUCE + BUY：一般情況應等待，不應被解讀為 Goal 被推翻。

目前 GoalDirectionCompatibility 把第二種與第三種區分出來，但沒有正式表達第一種「只是 tactical bias」的層級，因此 normal opposite 只能落入 BLOCKED。

### 4.3 HOLD 的問題

現有 HOLD 可能由以下完全不同的原因產生：

- 沒有可靠 tactical signal。
- 信心低於門檻。
- cooldown。
- open orders 已達上限。
- 沒有資金、沒有持股或 snapshot 無效。
- event risk 抑制。
- Goal 與 action 不相容。
- 風險條件需要停止一般策略。

這些原因在玩法上不應都叫 HOLD。至少應分成：

- HOLD：沒有可用的方向性執行提案，或目前無法安全產生策略輸出。
- WAIT：Goal 仍有效且策略仍在運作，但有意識地把本 tick 的執行延後。
- RISK_OVERRIDE：風險防守優先於正常 Goal strategy。
- BLOCKED_BY_GOAL：只保留給相容模式或真正需要硬性禁止的舊行為，不作為 Phase2B.2 normal opposite 的新語義。

### 4.4 正確的責任邊界

- Goal 決定「要達成什麼結果」。
- TacticalAssessment 決定「本 tick 市場偏向哪裡、信心多高」。
- RiskRecoveryPolicy 決定「是否需要先保護資產、何時可恢復」。
- ExecutionUrgency 決定「等待的成本有多高」。
- ExecutionStyle 決定「若執行，要採取多積極的下單方式」。
- OrderIntent 只表達具體 NEW ORDER，不承載 Goal lifecycle。

## 5. Goal vs Tactical Time-scale Analysis

### 5.1 時間尺度

| 對象 | 時間尺度 | 目前來源 | Phase2B.2 應有的責任 |
|---|---|---|---|
| Goal | 多 tick；直到完成、abort、fail 或風險暫停 | LegacyKevinGoalPolicy + KevinGoalCoordinator | 維持結果方向與 lifecycle |
| Goal progress | settlement 後累積 | GoalProgressEvaluator | 只接受 settled shares |
| TacticalAssessment | 單 tick，必要時參考近 3/8/20/32 tick history | BotSignalEngine、legacy BotStrategy | 描述當下市場偏向與可信度 |
| Risk episode | 多 tick，直到 exposure / loss condition 恢復 | BotRiskManager、Adaptive private state、coordinator pause | 管理防守優先與恢復 |
| ExecutionUrgency | 每 tick 可變 | Goal remaining、risk、market liquidity、signal strength | 決定是否可延遲 |
| ExecutionStyle | 每個可執行提案 | spread、liquidity、volatility、risk | 決定 LIMIT/MARKET/FOK 等既有 intent 形式 |

### 5.2 Goal 不應因一個訊號反轉

Phase2B.2 明確採取以下規則：

- 一個 tick 的 bearish tactical signal 不會將 BUILD_POSITION 變成 REDUCE_POSITION。
- 一個 tick 的 bullish tactical signal 不會將 REDUCE_POSITION 變成 BUILD_POSITION。
- 只有 Goal policy 在跨 tick 的 target gap、風控狀態、完成條件或明確外部設計事件下，才可建立新 Goal 或終止舊 Goal。
- risk override 可以暫停原 Goal，但不代表原 Goal 的目標被改寫。
- 若要使用 tactical reversal 作為 Goal transition，必須有連續 tick、信心門檻、hysteresis 與企劃定義的最短持有/等待窗口；此項不在本階段預設開啟。

### 5.3 Goal policy 的穩定性需求

LegacyKevinGoalPolicy 目前依據 target ratio 與 settled position gap 產生 BUILD / REDUCE。它可以繼續作為 Phase2B.2 的 horizon policy，但 coordinator 需要遵守：

1. 同一 Goal type 只要仍有非零 target gap，就不因單一 tactical opposite 而 abort。
2. Goal 完成只在 settlement 後以實際持股判定。
3. Goal 在 risk pause 中不得被 tactical signal 直接替換。
4. 同一 tick 不得先因 tactical signal 改 Goal，再執行另一個 Goal。
5. 若 target ratio 自然因 equity/price 變化而變動，仍應使用 hysteresis 或 transition guard，避免每 tick goal churn。

## 6. Current Blocking Root Cause

### 6.1 直接 root cause

目前呼叫鏈可以簡化為：

~~~text
BotDecision BUY/SELL
        ↓
GoalDirectionCompatibility
        ↓
一般同向 → ALLOWED
一般反向 → BLOCKED_BY_GOAL
風險反向 → RISK_OVERRIDE
        ↓
BLOCKED 不產生 OrderIntent
~~~

在 GoalDirectionCompatibility：

- null、HOLD、低信心先落入 HOLD。
- BUILD + BUY 或 REDUCE + SELL 落入 ALLOWED。
- BUILD + SELL 或 REDUCE + BUY 若不是 RISK_OVERRIDE，落入 BLOCKED_BY_GOAL。

因此 normal blocked rate 不是「沒有 market signal」，而是「有 signal 但被 Goal compatibility filter 擋掉」。

### 6.2 為何阻擋率會高

由 Phase2B.1 的 evidence 可推導：

- Kevin 的 tactical policy 受短期 momentum、breakout、mean reversion、event、position、spread、volatility 與 bandit state 影響。
- Goal policy 只用較慢的 target exposure gap 決定 BUILD 或 REDUCE。
- 兩者時間尺度與方向來源不同，交叉期間出現相反方向是預期現象。
- 目前系統把這個交叉期間全部標為 BLOCKED，而非把它視為 WAIT opportunity。

所以高阻擋率本身不是資料損壞；它是 compatibility layer 將 tactical disagreement 過度硬化的結果。

### 6.3 非 root cause 的項目

以下不是目前高 normal block rate 的主要 root cause：

- OrderBook 撮合失敗：阻擋發生在產生 OrderIntent 之前。
- AccountLedger 帳務不一致：Phase2B.1 invariant 通過。
- strategy double-call：測試已驗證每次 prepare 只呼叫一次。
- price 沒有成交就被直接寫入：現有價格規則仍由成交驅動。
- UI 或 Swing EDT：此問題在 domain decision layer 發生。
- Goal progress 判斷錯用 open order：目前 progress evaluator 已使用 settled shares。

### 6.4 玩法上的 root cause 描述

從玩家/企劃角度，問題可描述為：

> Kevin 有一個仍然有效的中期目標，但市場短線暫時與該目標不合；系統卻把「先等一下」實作成「目標阻擋策略」，使 telemetry 顯示大量 blocked，玩家也無法區分 NPC 是沒有判斷、在等待，還是被風控鎖住。

## 7. Tactical Signal Reuse Audit

### 7.1 可重用來源

| 現有元件 | 已有訊號/責任 | Phase2B.2 判定 | 理由 |
|---|---|---|---|
| BotSignalEngine | momentum、EMA、ATR、MACD、stochastic、VWAP、order-book imbalance、volume、regime、pattern | REUSE | 已有可解釋的 backward-looking signals；不應在本階段新增第二套指標 |
| AdaptiveBotStrategy | signal score、bandit arm、cooldown、event effect、account outcome learning | REUSE as legacy source | Kevin 的個性與學習狀態來源；只調整輸出邊界 |
| RegimeAwareBotStrategy | 依 bot index 建立 deterministic wrapper | REUSE | 保留角色 identity 與 deterministic seed |
| BotRiskManager | drawdown、stop distance、position cap、bootstrap、defensive SELL | ADAPT at boundary | 風險不是 tactical；須從 tactical output 中分離，不重寫既有規則 |
| SmartOrderPlanner | MARKET/LIMIT/FOK、spread/liquidity、urgent、price offset | ADAPT at boundary | 可沿用既有 order style heuristic，但輸出應被 ExecutionStyle 統一命名 |
| MarketSnapshot | 市場與自己帳戶的 read-only input | REUSE | 符合 information boundary |
| RetailInvestorAI.makeDecision(...) | 舊的另一條直接判斷路徑 | NOT REUSE in Kevin path | 目前主 tick 不呼叫，混入會造成兩套策略真相 |

### 7.2 不新增第二套 market intelligence

Phase2B.2 不應新增：

- 第二套 momentum/EMA/ATR 計算。
- 直接讀取其他 NPC private state 的 feature。
- 根據未發生的未來 event 先知做出的 tactical signal。
- 只為了降低 blocked rate 而任意降低 confidence threshold。

### 7.3 TacticalAssessment 的重用原則

TacticalAssessment 不是重新預測市場的模型，而是把已有 output 正規化：

- 方向：BUY → BULLISH、SELL → BEARISH、HOLD → NEUTRAL / NO_ACTION。
- 信心：沿用 BotDecision confidence，但不把 confidence 當成成功機率。
- 可行動性：分開表示是否有 actionable signal，不把 WAIT 與無訊號混為一談。
- 來源：保留 legacy policy / signal reason 供 diagnostics，不暴露不必要的 NPC private state。
- 風險：保留 risk disposition 作為 source metadata，但最終是否 override 由 risk boundary 決定。
- order type、quantity ratio、price offset：視為 legacy execution hints，不是 TacticalAssessment 的核心語義。

## 8. BotDecision Semantic Decision

### 8.1 四種候選角色

| 角色 | 定義 | 優點 | 風險 |
|---|---|---|---|
| A. Raw tactical signal | 只表達方向與信心 | 最乾淨 | 需另建 execution/risk model |
| B. Execution recommendation | 直接決定 MARKET/LIMIT、數量與價格 | 容易接現有執行 | 會跳過 Goal 與 risk boundary |
| C. Risk override command | 只在危險時表達防守 | 清楚 | 無法承載一般 tactical |
| D. Mixed current role | 同時有方向、信心、order type、quantity、offset、risk disposition | 相容性最高 | 目前實際狀態，語義混雜 |

### 8.2 決策：ADAPT

Phase2B.2 對 BotDecision 採 ADAPT：

1. 不把它直接 REUSE 為最終 domain contract，因為它仍混合 A、B、C、D。
2. 不在本階段 REPLACE，因為 AdaptiveBotStrategy、SmartOrderPlanner、RetailInvestorAI、測試與其他 legacy caller 仍依賴現有 record。
3. 新增純 LegacyBotDecisionTacticalAdapter，將 BotDecision 的核心方向/信心映射到 TacticalAssessment。
4. 原有 order type、quantity ratio、price offset 保留為 compatibility execution hint，直到後續 actor 或全域 strategy migration 才拆除。
5. 新 Goal-aware layer 不應只看 BotDecision.Action，還要同時接收 structured risk state 與可執行性結果。

### 8.3 Phase2B.2 後的定位

BotDecision 在遷移期間的定位是：

- legacy producer 與相容 DTO；
- 可被轉換，但不是 Goal、不是 Portfolio、不是 OrderIntent；
- 不持有 OrderBook、UserAccount、AccountLedger 或其他 actor private data；
- 不負責 Goal lifecycle；
- 不直接決定 normal opposite 是否等於 Goal reverse。

## 9. Candidate Domain Model

### 9.1 TacticalBias

建議新增 TacticalBias：

- BULLISH
- NEUTRAL
- BEARISH

HOLD 不直接成為 bias。HOLD 是 execution disposition 或 no-action result；若把 HOLD 當成 bias，會把「沒有訊號」誤解成「中性方向」。

### 9.2 TacticalAssessment

建議新增 TacticalAssessment immutable record，概念欄位如下：

| 欄位 | 語義 | 邊界 |
|---|---|---|
| bias | 本 tick 的方向偏向 | 只由 legacy tactical output 正規化 |
| confidence | 輸出信心 | 保留 0..1，不能宣稱為預測準確率 |
| actionable | 是否有可執行方向 | 與 neutral/no signal 分離 |
| sourceAction / sourceReason | legacy source trace | 僅供 diagnostics 與相容 |
| riskDisposition | 是否來自防守風險 | 由風險層確認，不由 bias 單獨決定 |
| observedTick | input snapshot tick | 用於 deterministic trace |

不應放入：

- Goal mutation method。
- OrderBook reference。
- Account write handle。
- 其他 actor 的 portfolio、order 或 true Goal。
- 未來事件或 NPC 不應知道的私有資訊。

### 9.3 ExecutionUrgency

建議新增 ExecutionUrgency enum：

- DEFERRED：可等待，若市場不合不應強行送單。
- NORMAL：有相容方向，採一般 style。
- URGENT：Goal remaining、風險暴露或 opportunity cost 使等待代價升高。
- EMERGENCY：僅限防守風險，不代表正常 Goal 趕快完成。

Urgency 應每 tick 推導，不應寫入 Goal 作為永久真相。

### 9.4 ExecutionStyle

建議新增 ExecutionStyle enum：

- PASSIVE：偏被動 LIMIT，等待較佳價格或流動性。
- NORMAL：沿用一般 LIMIT / 合理的既有 style。
- AGGRESSIVE：可在現有風控與 liquidity 條件下採較積極的既有 order type。
- DEFENSIVE：由 risk override 使用，優先降低風險，不追求 Goal 進度。

ExecutionStyle 是 strategy output 的語義，不直接繞過 OrderIntent。具體 MARKET/LIMIT/FOK 與 price offset 仍透過現有 planner / adapter 轉換。

### 9.5 RiskRecoveryPolicy

建議新增 RiskRecoveryPolicy，職責是純判斷與狀態規則：

- 接受 read-only MarketSnapshot、AccountSnapshot、risk episode state 與 pause age。
- 回傳 RiskRecoveryDecision 或等價 immutable result。
- 明確記錄 cause、exposure、open-order condition、hysteresis、pause age。
- 不直接下單、不改帳戶、不操作 OrderBook。
- 讓 coordinator 在 paused 時仍可執行 defensive maintenance，而不是完全停止所有策略計算。

若實作團隊希望控制新檔案數量，RiskRecoveryPolicy 可先以 coordinator 內部 policy class 實作；但 contract 與測試應保持可抽換，避免再把 pause 邏輯埋回 coordinator。

### 9.6 ExecutionProposal 演進

ExecutionProposal 建議保留既有欄位與 factory 相容性，新增：

- Disposition.WAIT。
- ExecutionUrgency urgency。
- ExecutionStyle style。
- 結構化 reasonCode 或 pause/wait reason，取代只靠自由文字做 metrics。

不變的 invariant：

- HOLD / WAIT / BLOCKED_BY_GOAL 不得攜帶 intents。
- RISK_OVERRIDE 的 intent 必須符合 defensive policy。
- ALLOWED 才可攜帶一般 OrderIntent。
- 仍允許 0..N intents 的 interface contract，但 Kevin Phase2B.2 預設維持 0..1。

## 10. Goal-aware Decision Matrix

### 10.1 主矩陣

| Active Goal | TacticalAssessment | Risk state | Proposal | Goal state | 執行語義 |
|---|---|---|---|---|---|
| BUILD_POSITION | BULLISH / actionable | NORMAL | ALLOWED | ACTIVE | 依 urgency/style 產生 BUY；不得超過既有 hard position limit |
| BUILD_POSITION | NEUTRAL / not actionable | NORMAL | HOLD | ACTIVE | 沒有足夠方向，不建立意圖 |
| BUILD_POSITION | BEARISH / actionable | NORMAL | WAIT | ACTIVE | 本 tick 延後，不建立 SELL；Goal 不反轉 |
| BUILD_POSITION | BULLISH 或 NEUTRAL | RISK_DEFENSE | RISK_OVERRIDE | PAUSED 或 defensive episode | 先處理風險；若有防守 intent，其 style=DEFENSIVE |
| BUILD_POSITION | BEARISH | RISK_DEFENSE | RISK_OVERRIDE | PAUSED 或 defensive episode | 風險優先，可 SELL；不是 normal Goal reverse |
| REDUCE_POSITION | BEARISH / actionable | NORMAL | ALLOWED | ACTIVE | 依 urgency/style 產生 SELL |
| REDUCE_POSITION | NEUTRAL / not actionable | NORMAL | HOLD | ACTIVE | 沒有足夠方向，不建立意圖 |
| REDUCE_POSITION | BULLISH / actionable | NORMAL | WAIT | ACTIVE | 暫緩 SELL，不建立 BUY；Goal 不反轉 |
| REDUCE_POSITION | 任意 | RISK_DEFENSE | RISK_OVERRIDE | PAUSED 或 defensive episode | 先控制損失/暴露，style=DEFENSIVE |
| 無 active Goal | 任意 | NORMAL | HOLD | 無 | 不讓 tactical signal 自己創建 Goal |
| Goal terminal / same-tick completed | 任意 | NORMAL | HOLD | terminal | 等 settlement / 下一合法 lifecycle，不跨 Goal 執行 |

### 10.2 矩陣的玩法意義

- Goal 是「Kevin 想把持倉往哪裡調整」。
- Tactical 是「現在市場是否支持這個調整」。
- WAIT 是「目標沒有取消，但目前先保留彈性」。
- Risk 是「資產安全先於目標進度」。
- style/urgency 是「既然要做，要多積極地做」，不是新的 Goal。

### 10.3 Goal remaining 的使用

Goal remaining 可影響 urgency 與 quantity cap，但不能改變方向語義：

- remaining 很大、tactical 相容、流動性充足：可由 DEFERRED/NORMAL 升到 NORMAL/URGENT。
- remaining 很小：減少 quantity，避免 overshoot；不因此把 bearish signal 當作 reverse。
- remaining 很大但 tactical 反向：仍可 WAIT；不因 backlog 大就強行反向下單。
- risk exposure 超過安全值：risk override 仍高於 Goal remaining。

## 11. WAIT / HOLD Semantics

### 11.1 HOLD 定義

HOLD 是「本 tick 沒有可供 Goal-aware layer 採取的方向性 execution proposal」，可能原因包括：

- BotDecision 本身是 HOLD。
- confidence 太低。
- snapshot、price、equity 不合法。
- open order / cash / stock 等基礎條件不允許建立 order。
- event 或 cooldown 使 tactical output 不可行。
- 沒有 active Goal。

HOLD 不代表策略正在等待一個明確的 market window；它是 no-op 或不可行。

### 11.2 WAIT 定義

WAIT 是「Goal 仍 ACTIVE，tactical layer 已被呼叫且明確判斷本 tick 不應執行，但未構成硬性禁止或風險防守」：

- BUILD + normal BEARISH → WAIT。
- REDUCE + normal BULLISH → WAIT。
- Goal 與市場的方向暫時不合，但 Goal policy 仍有效。
- 執行 urgency 為 DEFERRED，且等待成本低於積極成交的成本。

WAIT 的要求：

- 不產生 OrderIntent。
- 不更新 settled progress。
- 不把 Goal 改成 PAUSED、ABORTED 或另一方向。
- 不計入 normal blocked。
- 必須有結構化 wait reason，例如 TACTICAL_OPPOSITE、LOW_URGENCY、LIQUIDITY_NOT_FAVORABLE。
- 可記錄 WAIT age，以便 Phase2B.3 分析是否變成新的無限等待。

### 11.3 不是把 BLOCKED 改名

若只是把字串 BLOCKED 改成 WAIT，而仍：

- 直接在 compatibility filter return blocked。
- 不記錄 Goal active / tactical opposite。
- 不提供 urgency/style。
- 不允許 paused branch 做 defensive recovery。
- 不分別統計 WAIT 與 HOLD。

那只是 telemetry rename，不是本階段要求的玩法修正。真正的變更是把 normal opposite 從「硬拒絕」改為「Goal 保持、策略延後、等待可觀測」，並把風險防守留在獨立優先級。

### 11.4 WAIT 的上限

WAIT 不應變成另一種永久 lock：

- 每個 active Goal 應記錄 consecutiveWaitTicks 與 totalWaitTicks。
- 超過企劃設定的觀察窗口時，Phase2B.3 先報告，不在 Phase2B.2 自動反轉 Goal。
- 可提升 urgency、縮小 passive price offset 或觸發專門的 liquidity probing；是否採用要另行核准。
- 若風險升高，立即走 risk path，而不是把 WAIT 當成 risk recovery。

## 12. Execution Urgency / Style

### 12.1 Urgency 的推導順序

建議每 tick 依下列優先序推導：

1. Risk state：若是 EMERGENCY，直接 style=DEFENSIVE。
2. Goal remaining / target gap：判定正常等待是否會造成過長延誤。
3. Tactical confidence / strength：判定是否有足夠信號支持執行。
4. Spread / liquidity / volatility：判定是否應 PASSIVE、NORMAL 或 AGGRESSIVE。
5. open-order、cash、stock 與既有 hard limit：最後確認可執行性。

不要讓單一 BotDecision.orderType 直接跳過此順序。

### 12.2 Urgency 與 Style 不是同一件事

- Urgency = 等待的代價。
- Style = 下單時的積極程度。

例如：

- Goal remaining 大但 spread 很寬：URGENT 可能仍採 NORMAL，而非盲目 MARKET。
- Goal remaining 小且 spread 窄：NORMAL + PASSIVE 可能足夠。
- risk stop 已觸發：EMERGENCY + DEFENSIVE，即使原 Goal 是 BUILD。
- tactical bearish 與 BUILD 冲突：DEFERRED + PASSIVE/無 intent；不能靠 AGGRESSIVE SELL 假裝完成 BUILD。

### 12.3 對既有 order type 的映射

| Style | 既有工具可採用的方向 | 限制 |
|---|---|---|
| PASSIVE | LIMIT、較不侵略的合法 price offset | 仍受 tick size、price rule、cash/stock、open-order guard |
| NORMAL | SmartOrderPlanner 現有 LIMIT 或條件化 MARKET | 不新增直接 market price write |
| AGGRESSIVE | 既有可行 MARKET / FOK / 貼近市場 LIMIT | 仍須 AccountRiskPolicy 與 OrderBook 接受 |
| DEFENSIVE | 既有 risk plan 的 SELL / MARKET 或風控核准的 LIMIT | 只由 risk path 觸發，不計入一般 Goal progress |

Phase2B.2 不要求新增 order type，也不要求改變撮合優先序。

### 12.4 企劃需要決定的數值

以下先作為可驗證參數，不在本規劃中擅自定案：

- consecutiveWaitTicks 的觀察窗口。
- remaining ratio 對 urgency 的分段。
- spread / liquidity / volatility 對 style 的切點。
- defensive pause max age。
- recovery hysteresis 與最短 stable ticks。
- WAIT → passive probe 是否屬 Kevin 個性。

這些值應以 Phase2B.3 多 seed 數據與遊戲企劃體驗測試共同決定。

## 13. Risk Pause Root Cause

### 13.1 已知的風險來源

目前至少有兩層 risk pause / suppression：

1. BotRiskManager.plan()：
   - unrealizedReturn 低於 stop distance 時產生 defensive SELL；
   - drawdown 達到 12% 時產生 defensive SELL 或在無庫存時等待清理；
   - position cap、open order、spread、資金與庫存也會縮減或阻止一般 action。
2. AdaptiveBotStrategy private risk episode：
   - drawdown 達 12% 時設定 riskPauseStarted；
   - 清倉、無 open order 且經過 recoveryTicks 後才清除；
   - cooldown / riskPause 會讓 canTakeOpportunity 與一般策略不再放行。

Phase2B coordinator 另外有：

3. KevinGoalCoordinator：
   - RISK_OVERRIDE 時把 active Goal 設為 PAUSED；
   - 只有 LegacyKevinGoalPolicy.riskPauseResolved() 通過，才以同類 Goal resume。

這三層不是同一個 state machine，卻會疊加成一個玩家看見的「Kevin 停住了」。

### 13.2 riskPauseResolved() 的精確語義

目前 LegacyKevinGoalPolicy.riskPauseResolved() 的判斷：

1. price 無效 → false。
2. totalStocks <= 0 → true。
3. relativeVolatility = max(0, volatility / price)。
4. stopDistance = clamp(0.018 + relativeVolatility × 1.8, 0.018, 0.065)。
5. 只有在 openOrderCount == 0 且 unrealizedReturn >= -stopDistance 時 resolve。

也就是說，只要 Kevin 還有持股，且價格相對成本持續低於 stop distance，或自己的 open order 持續存在，Goal 就保持 paused。

### 13.3 seed987654 5000 的 1489 ticks

正式 Phase2B.1 aggregate 顯示：

- longest pause = 1489 ticks。
- total risk pause = 20。
- resumed = 18。
- 結束時 paused = 1582 ticks。
- resolved condition 到 resume 的最大 lag = 0。
- 修正 active pause 計算後 dead/stalled = 0。

因此目前最可靠的解釋是：

- [事實] 這段不是「條件已解除但 coordinator 沒有恢復」；一旦 resolver 成立，resume 是同 tick。
- [推論] 這段是 unresolved risk predicate 維持很久，且 paused Goal 沒有一個獨立、可持續執行的 defensive recovery loop。
- [事實] 現有 aggregate 沒有正式保存該段的 pauseStartTick、pauseEndTick、Goal ID 與每 tick cause；精確區間不是現有測試可直接重現的驗收輸出。
- [待確認] 1489 ticks 中各 tick 的持股、unrealizedReturn、stopDistance、open order 與 defensive fill 分布，需要 Phase2B.3 interval trace 才能區分「價格長期弱勢」與「防守單一直掛未成交」的比例。

### 13.4 行為 deadlock，而非技術 deadlock

這不是 Java thread deadlock，也不是 OrderBook lock deadlock：

- simulation tick 仍持續推進。
- market transaction 仍持續產生。
- account invariant 通過。
- active no-progress 修正後沒有 dead/stalled。

它是 behavior deadlock：

1. Goal 被暫停。
2. 恢復門檻要求市場/持倉先恢復。
3. market 不必然因 Kevin 恢復而反彈。
4. paused branch 沒有完整的 bounded defensive management。
5. 因此 Goal 可以長時間沒有正常進度，也沒有清晰的替代策略語義。

## 14. Risk Recovery Policy Options

### 14.1 Option A：Hard Pause（現行行為）

規則：

- risk override → Goal PAUSED。
- paused 期間只檢查既有 riskPauseResolved()。
- 未 resolve 前不執行一般 strategy。

優點：

- 最容易維持現有行為。
- 不會在高風險狀態意外回到 BUILD/REDUCE 一般策略。

缺點：

- 1489 tick 類長 pause 仍會發生。
- 把「防守」與「停止思考」混在一起。
- 只要價格 recovery 不成立，就可能無限等待。
- 玩家與企劃無法分辨 risk exposure、open-order obstruction 或市場弱勢。

評價：保守但不適合作為 Phase2B.2 目標行為。

### 14.2 Option B：Bounded Defensive Maintenance（推薦）

規則：

- 原 Goal 仍保存為 PAUSED。
- 另有短生命週期 risk episode / defensive policy。
- paused 每 tick 可做有限的防守維護：檢查 exposure、取消 stale own orders、允許合法的部分減倉/防守 SELL、重新計算 recovery evidence。
- recovery 不要求價格先完整回到成本，只要求風險暴露降到安全帶、open order 狀態可控，並通過 hysteresis / stable ticks。
- 超過 pause max age 時，仍不依單一 tactical signal 反轉原 Goal；改走明確的 defensive fallback，例如持續 REDUCE/EXIT policy 或轉為安全失敗狀態。

優點：

- 風險優先仍被保留。
- 不要求市場先反彈才有行為。
- 可以處理 partial fill、cancel、no fill 與 stale order。
- 1489 tick 類 pause 可被拆成可解釋的 defensive episode。

缺點：

- 需要新 policy 與更多 metrics。
- 必須防止 pause/resume flapping。
- defensive fallback 的企劃數值需要確認。

評價：最符合「風險優先但 Goal 不被永久凍結」的目標。

### 14.3 Option C：Abort and Replace with REDUCE/EXIT Goal

規則：

- risk override 時 abort 原 Goal。
- 建立新的 REDUCE_POSITION 或 EXIT 型 Goal。
- 風險清除後由 policy 再建原方向 Goal。

優點：

- lifecycle 對「現在改做什麼」非常明確。
- 適合未來需要完整 risk goal / career history 的架構。

缺點：

- Phase2B.2 目前只有 BUILD/REDUCE；若建立 EXIT，需擴充 GoalType。
- risk event 可能造成 Goal churn，歷史難以解釋。
- 若 recovery 只是一 tick 短暫波動，可能頻繁 abort/create。
- 會讓 Phase2C 之前的 lifecycle 變更過大。

評價：是後續完整 goal engine 的候選，但不是本階段最小安全方案。

### 14.4 推薦

選 Option B，並以以下原則落地：

- 原 Goal identity 與 progress 不丟失。
- Risk episode 與 Goal lifecycle 分離。
- paused 期間執行 defensive-only policy，不執行 normal tactical reverse。
- recovery 使用 exposure / order state / stable ticks 的 hysteresis。
- pause max age 只觸發明確的 fallback policy，不自動把單一 tactical signal 當成新 Goal。
- 所有 pause interval 都可追蹤。

## 15. Defensive Execution Semantics

### 15.1 風險優先級

最終決策順序固定為：

~~~text
Risk emergency
    > Goal-compatible tactical execution
    > Goal-incompatible tactical WAIT
    > no-action HOLD
~~~

這代表：

- RISK_OVERRIDE 可以產生與 Goal 方向相反的 defensive intent。
- 這個 intent 的目的不是完成 Goal，而是降低 exposure / loss。
- defensive fill 不應直接當成原 Goal 的正常 progress。
- Goal 只在 settlement 後依原 evaluator 更新；risk episode 另有自己的安全判定。

### 15.2 Defensive intent 的限制

- 仍透過 OrderIntent、Trader、StrategyPipeline、AccountRiskPolicy 與 IntentExecutor。
- 不直接呼叫 OrderBook 內部 matching。
- 不直接改 UserAccount、AccountLedger、Stock price。
- 不建立第二個「風險帳戶」或 shadow portfolio。
- 遵守既有 partial fill、cancel、open-order cap 與 hard position limit。
- 每 tick 仍最多一個 Kevin intent，除非後續企劃明確允許 batch。

### 15.3 防止風險與 Goal 互相覆寫

建議保存：

- goalPauseReason = RISK_DEFENSE。
- riskCause：STOP_DISTANCE、DRAWDOWN、POSITION_EXPOSURE、OPEN_ORDER_OBSTRUCTION 等。
- pauseStartTick、lastEvaluationTick。
- defensiveActions 與 partial fill 統計。
- recoveryStableTicks、pauseAge。

不要用一個 Boolean 同時表示：

- Goal 是否暫停。
- legacy strategy 是否 risk pause。
- 本 tick 是否產生 defensive intent。
- recovery 是否已通過。

### 15.4 恢復後的回到一般策略

只有下列條件同時成立才 resume 原 Goal：

- risk episode 的安全 exposure 條件成立。
- open order 條件已清楚，或 stale order 已取消/被明確保留。
- recovery hysteresis 的 stable ticks 達標。
- 沒有新的 emergency risk。
- 原 Goal 的 target gap 仍存在，且沒有同 tick cross-goal transition。

resume 後下一個正常 strategy tick 仍須重新計算 TacticalAssessment，不可沿用 pause 前的 stale BotDecision。

## 16. Architecture Options

### 16.1 Option 1：Compatibility Filter Plus

做法：

- 修改 GoalDirectionCompatibility。
- 把 normal opposite 的 verdict 從 BLOCKED 改成 WAIT。
- 在 ExecutionProposal 增加少量 wait reason。
- 盡量不新增 TacticalAssessment。

優點：

- 檔案少、風險低。
- 可以快速降低 normal blocked rate。
- 對既有 Kevin path 影響小。

缺點：

- BotDecision 的 mixed semantics 仍存在。
- Goal-aware layer 仍直接依賴 legacy action。
- ExecutionUrgency / ExecutionStyle 會繼續散落在 SmartOrderPlanner。
- 後續其他重要 NPC 仍需重做同一個 filter。
- Risk pause root cause 不能只靠 filter 解決。

適合：只需要熱修 blocked telemetry，且不打算建立下一層 domain boundary 的情況。不是本專案長期推薦。

### 16.2 Option 2：Extract Tactical Assessment

做法：

- 保留 existing BotStrategy 與 BotDecision producer。
- 新增 TacticalAssessment 與 legacy adapter。
- 新 Goal-aware strategy 使用 Goal × TacticalAssessment × RiskRecoveryDecision。
- ExecutionProposal 正式表達 WAIT、urgency、style。
- coordinator 管理 Goal lifecycle，risk policy 管理 risk episode。

優點：

- 直接解決 Goal、tactical、risk、execution 四種語義混合。
- 可重用現有 signals，不需要第二套 indicators。
- 可在不改 OrderBook / account truth 的前提下測試。
- 讓 Phase2B.3 能分別量測 HOLD、WAIT、BLOCKED、RISK_OVERRIDE。
- 為後續 named actors 提供 adapter boundary。

缺點：

- 需要新增幾個小型 immutable domain classes。
- 需維持 Phase2B compatibility adapter。
- 需要完整測試 reason、style、pause recovery。

適合：目前 Phase2B.2。這是推薦方案。

### 16.3 Option 3：Refactor BotDecision Semantics

做法：

- 將 BotDecision 拆成 TacticalSignal、RiskDecision、ExecutionRecommendation。
- 遷移 AdaptiveBotStrategy、SmartOrderPlanner、RetailInvestorAI、Elite path、所有 callers 與 tests。
- 移除 mixed record 的相容責任。

優點：

- 最終 domain 語義最乾淨。
- 可從根本上移除 legacy mixed object。

缺點：

- 影響面大，容易改變既有 bot 行為。
- 需要遷移多個 actor、測試與 UI/diagnostic assumptions。
- 超出 Kevin-only Phase2B.2 vertical slice。
- 回滾與比對成本高。

適合：Phase2 全面完成後的架構整理，不適合現在。

### 16.4 選擇矩陣

| 評估面 | Option 1 | Option 2 | Option 3 |
|---|---:|---:|---:|
| 降低 normal blocked 語義問題 | 中 | 高 | 高 |
| 解決 BotDecision 混合責任 | 低 | 中高 | 高 |
| 解決長 risk pause | 低 | 高 | 中 |
| 保留既有 OrderBook/account contract | 高 | 高 | 中 |
| Kevin vertical slice 風險 | 高 | 中高 | 低 |
| 可測試性 | 中 | 高 | 高 |
| 未來 named actor 重用 | 低 | 高 | 高 |
| 變更規模 | 低 | 中 | 高 |
| 回滾難度 | 低 | 中低 | 高 |

## 17. Recommended Architecture

### 17.1 推薦架構圖

~~~text
MarketSnapshot + own AccountSnapshot + event effect
                  │
                  ▼
      Legacy BotStrategy.decide() once
                  │
                  ▼
LegacyBotDecisionTacticalAdapter
                  │
                  ▼
       TacticalAssessment
                  │
     ┌────────────┼────────────┐
     ▼            ▼            ▼
 Active Goal   RiskRecovery   Goal progress
     │            │            │
     └────────────┼────────────┘
                  ▼
 GoalAwareRetailExecutionStrategy
                  │
        ExecutionProposal
        (WAIT / HOLD / ALLOWED /
         RISK_OVERRIDE + urgency/style)
                  │
                  ▼
      BotDecisionToOrderIntentAdapter
                  │
                  ▼
      Existing OrderIntent → Trader → Pipeline
                  │
                  ▼
      Existing OrderBook → AccountLedger
                  │
                  ▼
 settlement → GoalProgressEvaluator / diagnostics
~~~

### 17.2 核心原則

1. Goal 不直接讀取 OrderBook private internals。
2. TacticalAssessment 不持有帳戶寫入權。
3. RiskRecoveryPolicy 不建立第二個帳戶，也不直接下單。
4. GoalAware strategy 是純 decision composition layer。
5. 只有既有 execution gateway 產生 OrderIntent 並改變市場/帳務。
6. OrderBook 是唯一撮合真相。
7. Goal progress 只看 settled account。
8. public Career / UI projection 不顯示未授權的真實 Goal、私有 confidence 或其他 actor state。
9. legacy OFF 與 Phase2B compatibility path 仍可運作。

### 17.3 為何不推薦直接修改 BotDecision

直接將 BotDecision 改成新的 Goal-aware object，會迫使下列責任同時變動：

- AdaptiveBotStrategy 的 signals 與 learning。
- SmartOrderPlanner 的 MARKET/LIMIT/FOK 選擇。
- RetailInvestorAI 的 quantity / hard limit。
- Elite / 其他 caller。
- legacy tests 與 long-run baseline。

Option 2 先建立 boundary，再逐步讓 producer 輸出更純的 model，能使本階段有可控的 vertical slice 與回滾點。

## 18. Proposed Runtime Flow

### 18.1 Normal active Goal

1. 以本 tick MarketSnapshot 與 own AccountSnapshot 讀取資料。
2. coordinator 確認 active Goal；不得由 tactical signal 任意新建方向相反的 Goal。
3. legacy BotStrategy 執行一次。
4. adapter 產生 TacticalAssessment。
5. RiskRecoveryPolicy 先判斷是否存在 emergency / defensive condition。
6. 若 risk normal：
   - Goal direction 相容且 actionable → ALLOWED。
   - Goal direction 不相容但只是 normal tactical disagreement → WAIT。
   - 無 actionable output → HOLD。
7. 若 ALLOWED，依 urgency/style 將既有 execution hint 轉為 0..1 OrderIntent。
8. RetailInvestorAI.executePreparedIntent 走既有 pipeline。
9. settlement 後更新 progress；只有 settled target reached 才 complete。

### 18.2 Risk episode

1. RiskRecoveryPolicy 讀取 own exposure、drawdown、unrealizedReturn、stopDistance、open orders、pause age。
2. 若 emergency：
   - active Goal 標記 PAUSED，reason=RISK_DEFENSE。
   - 產生 defensive-only proposal，style=DEFENSIVE，urgency=EMERGENCY。
   - 執行仍走既有 OrderIntent gateway。
3. 若仍 paused：
   - 不執行 normal Goal-compatible BUY/SELL。
   - 可執行 bounded defensive maintenance。
   - 每 tick 記錄 cause、exposure、order state、pause age。
4. 若 recovery safety band + hysteresis 達標：
   - risk episode resolved。
   - 原 Goal resume。
   - 下個 tick 重新計算 TacticalAssessment。
5. 若超過 max pause age：
   - 進入企劃核准的 defensive fallback。
   - 不依單一 tactical signal 反轉原 Goal。

### 18.3 同 tick 時序規則

- 一個 tick 只能有一個 Kevin strategy cycle。
- 一個 tick 不得同時完成舊 Goal、建立新 Goal、再執行新 Goal。
- onAfterSettlement() 仍在 OrderBook process 後執行。
- WAIT/HOLD/blocked 都不得讓 OrderBook 看見虛構 order。
- Risk override 的 defensive fill 不可在尚未 settlement 前算入 Goal progress。

## 19. Domain Ownership

| 責任 | Owner | 不應負責 |
|---|---|---|
| Kevin identity / actor mapping | StockMarketModel + identity adapter | 持有第二帳戶 |
| Goal 建立、active state、history | KevinGoalCoordinator + Goal policy | 直接下單、改價格 |
| Goal progress | GoalProgressEvaluator | 使用 accepted/open/frozen quantity 取代 settled shares |
| Tactical signal source | AdaptiveBotStrategy / BotSignalEngine | 直接修改 Goal lifecycle |
| Tactical normalization | LegacyBotDecisionTacticalAdapter | 讀其他 actor private state |
| Risk episode / recovery | RiskRecoveryPolicy | 直接寫 Account / OrderBook |
| Goal × Tactical × Risk 組合 | GoalAwareRetailExecutionStrategy | 直接 matching 或帳務 mutation |
| Execution hint / style translation | SmartOrderPlanner 或 compatibility mapper | 改 Goal |
| Intent construction | BotDecisionToOrderIntentAdapter / existing factory | 寫帳戶或價格 |
| Risk account gate | AccountRiskPolicy | 反向推導 Goal |
| Execution gateway | Trader / StrategyPipeline / IntentExecutor | 產生未經授權的 tactical signal |
| Matching | OrderBook | 讀 NPC true Goal |
| Account truth | UserAccount / AccountLedger | 成為第二套 portfolio |
| Post-settlement diagnostics | KevinGoalDiagnostics | 影響 runtime decision |

## 20. Information Boundary

### 20.1 Kevin 可以使用的資料

- 目前公開市場價格、歷史價格與技術摘要。
- best bid / ask、公開 order-book volumes、spread、imbalance。
- 已發生事件對 Kevin 的公開 effect。
- Kevin 自己的 AccountSnapshot：cash、settled shares、cost basis、open orders 的自己可見摘要。
- Kevin 自己的 personality、strategy state、goal progress。
- deterministic tick / seed context。

### 20.2 Kevin 不可使用的資料

- 其他 NPC 的真實 Goal、Strategy、confidence、portfolio、order intent。
- 尚未發生的 future event、future price 或未公開新聞。
- OrderBook 中其他 actor 的 private owner metadata。
- 未授權的玩家未公開資訊。
- 直接控制市場價格或填單結果的 API。

### 20.3 公開 UI 與 Sandbox

- Career/public projection 仍只顯示玩家可推理的市場 facts、成交、K 線與公開 trace。
- Sandbox / Debug 可以顯示完整 Goal、WAIT reason、risk cause，但應透過既有 debug projection，不把 private fields 混進 public UI。
- Phase2B.2 不新增 UI panel；先把 diagnostics data contract 定好。

## 21. File-by-file Change Plan

本節是未來實作計畫；本回合只新增本規劃文件。

### 21.1 NEW

| 檔案 | 目的 | 所屬 owner | 最小測試 |
|---|---|---|---|
| src/main/java/StockMainAction/model/strategy/TacticalBias.java | BULLISH / NEUTRAL / BEARISH | strategy domain | enum mapping |
| src/main/java/StockMainAction/model/strategy/TacticalAssessment.java | per-tick 純 tactical read model | strategy boundary | validation、immutable、HOLD/no-action mapping |
| src/main/java/StockMainAction/model/strategy/LegacyBotDecisionTacticalAdapter.java | BotDecision → TacticalAssessment | compatibility adapter | BUY/SELL/HOLD、confidence、risk metadata |
| src/main/java/StockMainAction/model/strategy/ExecutionUrgency.java | DEFERRED/NORMAL/URGENT/EMERGENCY | execution semantics | default 與 matrix |
| src/main/java/StockMainAction/model/strategy/ExecutionStyle.java | PASSIVE/NORMAL/AGGRESSIVE/DEFENSIVE | execution semantics | style constraints |
| src/main/java/StockMainAction/model/strategy/GoalAwareRetailExecutionStrategy.java | Goal × Tactical × Risk 組合 | Kevin strategy boundary | exactly-once、matrix、no mutation |
| src/main/java/StockMainAction/model/agent/RiskRecoveryPolicy.java | bounded pause / defensive episode decision | Goal/risk domain | stop/drawdown/open-order/recovery |
| src/test/java/StockMainAction/model/strategy/TacticalAssessmentTest.java | assessment mapping and invariants | test | unit |
| src/test/java/StockMainAction/model/strategy/GoalAwareRetailExecutionStrategyTest.java | decision matrix | test | unit |
| src/test/java/StockMainAction/model/agent/RiskRecoveryPolicyTest.java | pause/recovery edge cases | test | unit |
| src/test/java/StockMainAction/model/agent/RiskPauseIntervalTraceTest.java | canonical pause intervals | test | deterministic integration |

類別名稱可在實作前由工程審查微調，但責任不可重新混回單一 BotDecision。

### 21.2 MODIFY

| 檔案 | 預計變更 | 不可變更的 contract |
|---|---|---|
| src/main/java/StockMainAction/model/strategy/ExecutionProposal.java | 增加 WAIT、urgency、style、結構化 reason；保留相容 constructor/factory | no intent for HOLD/WAIT/BLOCKED；Kevin 仍預設 0..1 |
| src/main/java/StockMainAction/model/agent/GoalDirectionCompatibility.java | 新路徑不再把 normal opposite 判為 hard blocked；舊 verdict 保留 | 不可讓 risk override 消失；不得自行建 Goal |
| src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java | 注入 Goal-aware strategy / recovery policy；paused branch 執行 bounded defensive maintenance；保存 interval trace | Goal owner、settled progress、history bound、same-tick lifecycle |
| src/main/java/StockMainAction/model/StockMarketModel.java | 只在新的明確 Phase2B.2 mode/profile 下 wiring；保留現有 flag default 與 OFF path | OrderBook/account initialization、其他 actor、default OFF |
| src/main/java/StockMainAction/model/agent/KevinGoalDiagnostics.java | 增加 WAIT、urgency/style、pause cause、start/end/Goal ID metrics | diagnostics 不得改變 runtime decision |
| src/main/java/StockMainAction/model/strategy/LegacyRetailExecutionStrategy.java | 保留 Phase2B compatibility implementation；必要時抽取共用 legacy decision call | existing caller 的 exactly-once 與 legacy semantics |
| src/main/java/StockMainAction/model/bot/SmartOrderPlanner.java | 將既有 planner hints 對映到 ExecutionStyle/urgency；不重寫風控數值 | existing order type legality、price normalizer |

### 21.3 原則上不修改

下列 production class 先維持不變，除非實作時發現編譯介面需要極小的 overload：

- BotDecision.java：維持 legacy compatibility DTO。
- AdaptiveBotStrategy.java：維持既有 signal、bandit、learning、risk source。
- RegimeAwareBotStrategy.java：維持 identity/seed wrapper。
- BotSignalEngine.java：不新增第二套 indicators。
- BotRiskManager.java：Phase2B.2 先重用既有 risk source；恢復 policy 在新 boundary 處理。
- BotDecisionToOrderIntentAdapter.java：繼續做純 intent conversion。
- RetailInvestorAI.java：繼續做 account-bound bridge；不承接 Goal lifecycle。
- Trader.java、StrategyPipeline.java、AccountRiskPolicy.java、IntentExecutor.java：沿用既有執行閘道。
- OrderIntent.java：五欄位 record 不變。
- OrderBook.java：matching、partial fill、cancel、price formation 不變。
- UserAccount.java、AccountLedger.java、TransactionJournal.java：帳務真相不變。
- StockMarketModel 內非 Kevin actors 的 strategy path。
- event/news、Career、Sandbox、public UI：本階段不擴張功能。

### 21.4 不應隨本階段修改的測試基線

- 既有 Phase2B compatibility tests 必須保留，並明確標示 mode。
- legacy OFF baseline 不應被更新成「新玩法已通過」。
- 新 WAIT / risk recovery tests 應新增，不應用大幅修改既有 assertion 來掩蓋行為變化。

## 22. Compatibility / Rollback

### 22.1 三種 runtime mode

| Mode | 用途 | Strategy path | 預期語義 |
|---|---|---|---|
| Legacy | 全部 migration off | decide → executeBotDecision | 原有 BUY/SELL/HOLD |
| Phase2B compatibility | 目前已完成的 Kevin slice | KevinGoalCoordinator + LegacyRetailExecutionStrategy | Goal gate、BLOCKED/RISK_OVERRIDE 舊語義 |
| Phase2B.2 goal-aware | 新玩法驗證 | coordinator + GoalAware strategy + assessment/recovery | WAIT、urgency/style、bounded defensive episode |

### 22.2 Rollback 方式

- 以明確的 mode/profile 選擇回到 Legacy 或 Phase2B compatibility。
- 保留同一個 OrderIntent / execution gateway，不需要回滾成交。
- in-memory Goal history 可在重新啟動時自然重建；不新增 persistence schema，不需要 data migration。
- 若新 mode 發現帳務或撮合 invariant 破壞，立即關閉新 mode，保留交易紀錄與 log 作為調查資料。
- rollback 不得用 git reset --hard 或清除使用者既有變更；工程流程需只切換 mode / revert 本階段明確 commit。

### 22.3 不可回滾的外部事實

- 已發生的 Trade、現金與持股變化不能由 feature flag 逆轉。
- rollback 只改未來 decision path，不回寫過去 market history。
- Phase2B.3 的 baseline 必須保存 mode、seed、tick count、commit 與 config，避免把不同模式的市場結果混在一起。

## 23. Test Plan

### 23.1 Unit tests

#### TacticalAssessment

- BUY、SELL、HOLD 的 bias mapping。
- confidence clamp 與低信心 no-action。
- RISK_OVERRIDE source metadata 不會被誤轉成 normal opposite。
- null / invalid decision 的安全輸出。
- assessment immutable，沒有 OrderBook 或 Account write handle。

#### Goal-aware strategy matrix

- BUILD + bullish + normal → ALLOWED BUY。
- BUILD + bearish + normal → WAIT，無 intent，Goal unchanged。
- REDUCE + bearish + normal → ALLOWED SELL。
- REDUCE + bullish + normal → WAIT，無 intent，Goal unchanged。
- HOLD 與 WAIT 的 disposition / reason 分離。
- risk override 可產生 defensive opposite，但 style=DEFENSIVE。
- 一次 propose 只呼叫 legacy strategy 一次。
- proposal invariant：WAIT/HOLD/BLOCKED 不帶 intent。
- 不因單一 tactical opposite 產生新 Goal 或 abort active Goal。

#### Urgency / style

- emergency 永遠不能被 normal tactical style 覆蓋。
- DEFERRED 不應自動產生 MARKET。
- PASSIVE 只產生合法 LIMIT/合法 offset。
- existing tick size、price normalizer、cash/share hard limit 仍有效。

#### RiskRecoveryPolicy

- unrealizedReturn 剛好等於、略低於 stop distance 的 boundary。
- volatility 低於 0、超過 clamp 上限。
- 有 open order、無 open order。
- totalStocks=0 的 recovery。
- partial defensive fill 後 exposure 下降但 price 未回成本。
- stale order cancel 後 recovery。
- hysteresis：單 tick 恢復不應造成 flapping。
- pause max age 的 fallback。

### 23.2 Integration tests

- StockMarketModel Kevin mode wiring 只影響 index 3。
- Legacy mode、Phase2B compatibility、Phase2B.2 mode 都可啟動。
- 每 tick 仍只有一個 Kevin strategy cycle。
- settlement 後才更新 Goal progress。
- WAIT 不會出現在 OrderBook、Trade 或 AccountLedger。
- defensive intent 仍經過 AccountRiskPolicy 與 IntentExecutor。
- partial fill / cancel / rejected intent 不會被誤記為 Goal completion。
- 同 tick 不發生 cross-goal complete/create。
- public projection 不曝光未授權的 Goal / private risk fields。

### 23.3 長跑測試

保留 Phase2B.1 baseline 並新增：

- seed 42 / 1500。
- seed 1001 / 1500。
- seed 20260911 / 1500。
- seed 987654 / 1500。
- seed 987654 / 5000。
- 每個 mode 至少跑一組對照；新 mode 先與 compatibility mode 比較 invariants，再比較玩法 metrics。

### 23.4 不依賴 compile 的驗收

即使 Maven compile/test 通過，也不能單獨判定玩法正確。還需要：

- decision reason 分布檢查。
- WAIT/HOLD/BLOCKED/RISK_OVERRIDE 語義抽樣。
- risk pause interval trace。
- account/order invariant。
- public/private information boundary review。
- career/sandbox projection regression review。
- 固定 seed 的 deterministic diff。

## 24. Phase2B.3 Validation Plan

### 24.1 必備 metrics

#### Decision semantics

- total strategy calls。
- BUY、SELL、HOLD、WAIT 次數。
- normal ALLOWED、normal WAIT、normal BLOCKED、RISK_OVERRIDE 次數。
- normal blocked rate；新 mode 需與 compatibility mode 分開呈現。
- WAIT reason distribution。
- WAIT consecutive age、total age、WAIT → ALLOWED 的 N-tick conversion。

#### Goal behavior

- Goal created / activated / completed / paused / resumed / aborted / failed。
- Goal duration、active ticks、wait ticks、risk paused ticks。
- target gap、settled progress、overshoot。
- Goal reversal count。
- same-type goal churn、cross-goal same tick violation。

#### Execution behavior

- intent attempts、submitted、rejected、cancelled。
- MARKET/LIMIT/FOK 分布。
- PASSIVE/NORMAL/AGGRESSIVE/DEFENSIVE style 分布。
- DEFERRED/NORMAL/URGENT/EMERGENCY urgency 分布。
- fill、partial fill、no-fill、time-to-fill。
- 防守 intent 的 exposure reduction 與 residual position。

#### Risk behavior

- risk cause distribution。
- pause interval：Goal ID、start/end、duration。
- maximum pause、p95 pause、paused-at-end。
- resolved condition 與 resume lag。
- pause 中每 tick 是否仍有合法 defensive evaluation。
- max pause fallback 次數。

#### Market/account invariants

- inventory conservation。
- cash conservation。
- no negative account state。
- no non-finite price / quantity。
- OrderBook open-order consistency。
- price only changes through real fills。
- other actor fills、market transaction volume、price range 的 mode comparison。

### 24.2 候選驗收門檻

以下是供企劃/工程 review 的 candidate gate，不是本文件單方面替產品定案：

1. 新 mode 的 normal opposite 應主要落在 WAIT，不應繼續被計作 BLOCKED。
2. HOLD 與 WAIT 必須能以結構化 reason 分離。
3. 風險解除後 resume lag 維持 0 或可解釋的 bounded value。
4. 不得出現未有 defensive reason 的 Goal-opposite OrderIntent。
5. 不得出現新的 active dead/stalled window；paused calendar time 不得污染 active stall。
6. paused-at-end 與 max pause 必須有明確產品上限或 fallback 解釋。
7. Goal churn 不得因單一 tactical signal 增加。
8. 所有帳務、撮合、價格與資訊邊界 invariant 必須 100% 通過。

具體的 blocked rate、WAIT conversion、pause p95 與 style distribution 數值應在 Phase2B.3 看到多 seed 結果後再核准。

### 24.3 1489 ticks pause 的專項 trace

Phase2B.3 必須對 seed987654 / 5000 產出至少一段一段的紀錄：

| 欄位 | 用途 |
|---|---|
| seed / mode / tick | 重現條件 |
| Goal ID / Goal type | 確認是哪一個 Goal |
| pauseStartTick / pauseEndTick | 精確區間 |
| pause duration | 對照 aggregate 1489 |
| riskCause | stop distance、drawdown、position、open order 等 |
| price / cost basis / volatility | 重建 stop distance |
| unrealizedReturn / drawdown | 確認風險 predicate |
| settled shares / open order count | 區分 exposure 與 order obstruction |
| defensive intent / submit / fill / cancel | 確認 paused 期間是否有行為 |
| recovery condition / stable ticks | 確認為何 resume 或未 resume |

## 25. Risks

| 風險 | 影響 | 預防/緩解 |
|---|---|---|
| WAIT 變成新的永久停滯 | Kevin 長期不交易 | 記錄 wait age、conversion、max observation window；Phase2B.3 先驗證 |
| 為降低 block rate 而放寬錯誤方向 | Goal 語義被破壞 | normal opposite 只能 WAIT；defensive opposite 需結構化 risk cause |
| RiskRecovery 過度積極 | 逆勢賣出或不必要 churn | bounded defensive action、existing account risk gate、fixed seed comparison |
| RiskRecovery 過度保守 | 再現 1489 tick pause | exposure-based recovery、hysteresis、max pause fallback |
| Goal churn 增加 | history 噪聲、玩法不穩 | one-signal no-reverse、same-tick guard、transition metrics |
| BotDecision compatibility 破壞 legacy actor | 其他 actor 行為回歸 | adapter only、mode isolation、legacy baseline |
| 新 style 直接繞過 OrderBook | 價格/帳務錯誤 | 只輸出既有 OrderIntent，所有執行經既有 gateway |
| private NPC info 洩漏 UI | 違反 GDD-04 | public/debug projection 分離 |
| pause diagnostics 仍只留 aggregate | 無法解釋長跑 | canonical interval trace test |
| 數值 threshold 未經玩法驗證 | balance 不可控 | 將門檻列為企劃 sign-off 與 Phase2B.3 candidate gate |
| 以 compile/test 代替玩法驗證 | 隱藏語義回歸 | 固定 seed、metrics、trace、review 一起驗收 |

## 26. Out of Scope

Phase2B.2 不包含：

- 不修改本回合的 Java production code。
- 不修改本回合的 Java tests。
- 不啟用或改變現有 feature flag default。
- 不啟動 Phase2C Belief implementation。
- 不新增 Belief、Memory、Relationship、Social network 或 advanced Market Intelligence。
- 不遷移 Kevin 以外的五名重要 actor。
- 不新增 GoalType EXIT、DISTRIBUTE、FOLLOW_TREND、OBSERVE 等完整 lifecycle；本階段仍以 BUILD/REDUCE 為主。
- 不新增 TradingDay、deadline、Career persistence 或 long-term world save。
- 不新增第二套帳戶、portfolio、order book 或 shadow matching engine。
- 不更改 OrderBook price formation、matching priority、partial fill、cancel/replace semantics。
- 不將 private Goal、private confidence、private portfolio 放進 public UI。
- 不為了降低 blocked rate 而任意改寫既有指標、風控常數或 market behavior。
- 不進行與 Kevin tactical boundary 無關的大型重構。

## 27. Phase2B.2 Implementation Scope

### 27.1 實作順序

1. 建立 TacticalBias、TacticalAssessment 與 legacy adapter。
2. 建立 ExecutionUrgency、ExecutionStyle，擴充 ExecutionProposal 的相容欄位。
3. 建立 GoalAwareRetailExecutionStrategy，先以純函式/immutable input 測試 decision matrix。
4. 建立 RiskRecoveryPolicy，將 risk pause cause、recovery、hysteresis 與 max age 從 coordinator 的隱性流程抽出。
5. 修改 KevinGoalCoordinator：
   - active Goal 使用新 strategy；
   - normal opposite → WAIT；
   - paused branch 可做 bounded defensive maintenance；
   - preserve Goal lifecycle 與 settled progress；
   - 增加 canonical pause interval trace。
6. 將 SmartOrderPlanner 的現有 order hints 對應到 style/urgency，不改 OrderIntent schema。
7. 在 StockMarketModel 增加明確 mode wiring，但維持 Legacy / Phase2B compatibility 與 default OFF。
8. 新增 unit/integration/long-run tests。
9. 先跑 invariant gate，再跑 semantics metrics，再做企劃玩法 review。

### 27.2 Definition of Done

只有同時符合下列條件，Phase2B.2 implementation 才可宣稱完成：

- code path 可切換 Legacy、Phase2B compatibility、Phase2B.2 goal-aware。
- BUILD + normal BEARISH 與 REDUCE + normal BULLISH 皆呈現 WAIT，而不是 normal BLOCKED。
- HOLD、WAIT、RISK_OVERRIDE 可由結構化 reason 分離。
- risk pause 能記錄完整 interval，且 paused branch 有 bounded defensive policy。
- 1489 ticks 類長 pause 有可解釋的 recovery/fallback 結果。
- Goal 不會因單一 tactical signal 反轉。
- OrderBook、Account、Price、OrderIntent、UI information boundary 無回歸。
- 固定 seed 長跑 invariant 100% 通過。
- Phase2B.3 validation report 具備足夠 metrics，並由企劃確認 candidate thresholds。

### 27.3 實作前必須取得的 sign-off

- 企劃確認 WAIT 與 HOLD 的玩法差異。
- 企劃確認 risk max pause / fallback 是偏安全、偏退出或偏持續防守。
- 工程確認 ExecutionProposal 相容 constructor 不會破壞既有 caller。
- 工程確認 RiskRecoveryPolicy 不會直接取得 OrderBook/account write handle。
- QA 確認固定 seed 與 long-run trace 的輸出格式。

## 28. Go / No-Go

### 28.1 Phase2B.2 planning gate

**GO：YES。**

理由：

- Phase2B.1 已有可工作的 Goal/Strategy/OrderIntent vertical slice。
- root cause 已被定位在 semantic composition 與 risk recovery policy，而不是需要重建市場核心。
- Option 2 能以中等範圍新增 boundary，保留 OrderBook/account truth 與 rollback mode。
- 測試、metrics、pause trace 與 fallback 需求已可具體化。

### 28.2 Phase2B.2 implementation gate

**尚未執行。**

本文件只提供 implementation plan；本回合不修改 production Java、test、feature flag/default，也不執行 Phase2C。

### 28.3 Phase2C gate

**NO：Phase2C NOT STARTED。**

在 Phase2B.2 實作、固定 seed 驗證、風險 pause 專項 trace、企劃 sign-off 與 rollback review 完成前，不得進入 Belief layer。尤其不能用 Belief 新增來掩蓋目前尚未解決的 WAIT/HOLD/RISK_PAUSE 語義問題。

## 附錄 A：GDD / Gap 對照

| 來源 | 對 Phase2B.2 的約束 |
|---|---|
| GDD-03 NPC roles | Kevin 是 aggressive retail / breakout chasing / news-sensitive；仍使用既有 identity 與 personality |
| GDD-04 information and inference | 只能使用有限、公開或自己可見資料；不能讀其他 actor private state |
| GDD-05 player trading/assets/influence | shared OrderBook、shared account truth、價格只能由真實交易形成 |
| GDD-07 career/long-term world | Career/persistence 尚未是本階段實作；不可偽造 TradingDay/deadline |
| GDD-09 next-phase gameplay plan | 先完成可驗證 vertical slice，再逐步加入 Belief 等後續層 |
| G-03 | Goal/Strategy/OrderIntent 只完成 Kevin partial slice |
| G-04 | Belief 仍未完成；TacticalAssessment 不等於 Belief |
| G-09 | Event/News 風險與公開資訊邊界需保持分離 |
| G-10 | 價格由真實成交更新 |
| G-15 | NPC 與 player 共用 market/account truth |
| G-16 | Career/Sandbox projection 仍有限 |
| G-20 | 先重用既有 data-driven / deterministic source，再建立新 boundary |

## 附錄 B：本階段的「不變量」清單

- 同一 Kevin actor ID：actor.kevin。
- 同一 Kevin account；不建立第二帳戶。
- 同一 OrderBook；不建立第二撮合器。
- 同一 OrderIntent 五欄位 contract；不在本階段新增 cancel/replace envelope。
- 同一 price formation：只有成交可改價。
- 同一 settlement timing：OrderBook process 後才更新 Goal progress。
- 同一 deterministic seed 與 tick order。
- 同一其他 actor path。
- 同一 public/private information boundary。
- 同一 Legacy OFF default。

## 附錄 C：給遊戲企劃的核心玩法描述

Kevin 的行為不應被描述成「Goal 說買就買、說賣就賣」。較準確的企劃語言是：

1. Kevin 先根據自己的持倉缺口形成一個較慢的目標：建立部位或降低部位。
2. 每個 tick，他再觀察公開市場訊號與自己的風險狀態。
3. 若短線訊號支持 Goal，他依目前緊急程度與市場流動性選擇被動、正常或積極的執行方式。
4. 若短線訊號與 Goal 相反，但風險尚未失控，他不會立刻反向改變人生目標，而是 WAIT，保留後續執行機會。
5. 若風險高於 Goal，防守優先；他可能暫時減倉或取消/調整既有委託，但這是風險事件，不是 Goal 已完成。
6. 風險下降後，他回到原 Goal，再重新評估最新市場，而不是沿用 pause 前的舊訊號。
7. 玩家看到的是價格、成交、委託、K 線與公開事件；玩家要從這些痕跡推理 Kevin，而不是直接看到 Kevin 的真實 Goal。

這套描述同時保留 Kevin 的 aggressive retail 個性、Goal 的持續性、戰術等待的合理性與風險防守的優先級。
