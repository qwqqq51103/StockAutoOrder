# Phase 2B.3 — Kevin Goal-aware Long-run Validation & Activation Gate Report

## 1. 執行結論

本階段正式執行 Phase2B.3 的 correctness、long-run、determinism、hard-invariant 與 activation gate 驗證。

| 項目 | 結果 |
|---|---|
| Phase2B.3 Implementation / Validation | **PASS** |
| Option 2 — Extract Tactical Assessment | **YES** |
| WAIT / HOLD 正式分離 | **YES** |
| 新 path 是否退出 GoalDirectionCompatibility 核心 | **YES** |
| bounded defensive maintenance | **YES** |
| Account / OrderBook integrity | **PASS** |
| Activation Decision | **KEEP_LEGACY_DEFAULT** |
| Default mode | **LEGACY** |
| Phase2C | **NOT STARTED** |

這裡的 PASS 代表實作、測試、長跑 instrumentation、硬性 invariant 與 deterministic gate 均通過；它不等於批准將 goal-aware path 設為產品預設。Activation gate 依行為證據保留 LEGACY 預設，等待後續 tactical tuning／行為驗證後再重新評估。

本報告對應的工作分支為 codex/phase2b2-goal-aware-tactical-strategy。本次沒有刪除或取代既有 Legacy、Phase2B compatibility path。

## 2. 驗證設定、範圍與資料定義

### 2.1 正式 seeds 與 tick 規模

執行的正式 candidate runs 為：

| 類型 | Seed | Ticks | Mode |
|---|---:|---:|---|
| 4×1500 | 42 | 1,500 | PHASE2B2_GOAL_AWARE |
| 4×1500 | 1001 | 1,500 | PHASE2B2_GOAL_AWARE |
| 4×1500 | 20260911 | 1,500 | PHASE2B2_GOAL_AWARE |
| 4×1500 | 987654 | 1,500 | PHASE2B2_GOAL_AWARE |
| 5000 soak | 987654 | 5,000 | PHASE2B2_GOAL_AWARE |

同一 seed/tick 另執行：

- LEGACY、PHASE2B_COMPATIBILITY、PHASE2B2_GOAL_AWARE 三模式比較：987654／1500。
- goal-aware replay：42／1500 執行兩次，檢查 canonical fingerprint。
- default mode check：確認沒有因 candidate wiring 而改變產品預設。

### 2.2 三種可回滾模式

| Mode | 語意 | 本階段角色 |
|---|---|---|
| LEGACY | 既有 Retail／Kevin 行為 | 產品預設與最安全回滾點 |
| PHASE2B_COMPATIBILITY | 保留 GoalDirectionCompatibility 的 Phase2B 相容路徑 | 相容性比較與回滾 |
| PHASE2B2_GOAL_AWARE | Goal + TacticalAssessment + Risk + ExecutionStrategy | 本次 candidate gate |

其他 Retail 維持 Legacy；本階段仍是 Kevin-only，不涵蓋林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading、Phase2C、Belief、Memory 或 Relationship。

### 2.3 計數與分母

- decisionCycles：coordinator 實際進入對應決策路徑的 cycle 數。
- WAIT rate (all)：WAIT / 所有可記錄的 Kevin coordinator decision trace。
- WAIT rate (directional)：WAIT / sourceAction 為 BUY 或 SELL 且非 risk override 的 directional trace。這是判斷 Goal 與正常 tactical direction 互斥時的主要分母。
- WAIT episode：連續 WAIT 且屬於同一 Goal；WAIT episode 長度採連續 tick 的 inclusive 計算。
- canonical risk pause duration：依目前 RiskPauseInterval runtime 定義採 end - start；不可與 WAIT episode 的 inclusive duration 混用。
- Kevin fills、買賣量與帳務結果均以 OrderBook 實際撮合及 AccountLedger／settled transaction 為準；formal harness 使用 transaction listener 捕捉完整 5000 tick 成交，避免 bounded journal 遺漏資料。
- Legacy 的 orders 是可觀測 proxy：以 Kevin fill 中的 order IDs 加上最終 open orders 的 distinct IDs 估計，不能解讀成所有被拒絕的下單嘗試數。

本次沒有為了讓 gate 通過而修改 tactical threshold、risk threshold、seed、market random draw 或產品行為參數。

## 3. Hard Invariants 驗證

Formal harness 在每個 candidate tick 檢查下列條件；5 個 goal-aware runs 均輸出 hard=true|violations=[]。

| Invariant | 驗證內容 | 結果 |
|---|---|---|
| 唯一撮合引擎 | 所有成交仍由 OrderBook 產生，沒有第二套 matching engine | PASS |
| 唯一帳務真相 | UserAccount／AccountLedger 的 cash、holdings、settled state 保持一致 | PASS |
| 價格來源 | Price 只因實際成交改變，沒有由 diagnostics／strategy 直接改價 | PASS |
| Kevin identity | actor.kevin stable identity 在全程不變 | PASS |
| 單一 Trader／Account／Portfolio | 未建立第二個 Kevin trader、account 或 portfolio | PASS |
| Goal progress | 只由 settled holdings 計算，不採用 open order 或未成交 intent | PASS |
| Random isolation | diagnostics、canonical trace、fingerprint 不新增 architecture／diagnostics random draw | PASS |
| 其他 Retail | 其他 Retail actor 繼續走 Legacy 行為 | PASS |
| Proposal safety | WAIT 不含 executable intents；終止／PAUSED 狀態沒有非法 executable proposal | PASS |
| Progress safety | accepted open proposal 在未 settlement 前不改 progress；defensive SELL 不增加 BUILD progress | PASS |
| Goal lifecycle | Goal 完成後沒有同一 tick 建立第二個 goal | PASS |
| Information boundary | Goal／Tactical／Risk private state 沒有投影到正式 UI contract；只在 private diagnostics／test trace 使用 | PASS |

## 4. 4×1500 正式結果

### 4.1 交易與帳戶結果

| Seed | Decision cycles | Kevin orders | Kevin fills | BUY / SELL volume | Ending assets | Max drawdown | Market tx | Other Retail fills |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 | 1,459 | 278 | 293 | 26,009 / 25,528 | 5,217,188.95 | 1.5174% | 7,916 | 2,732 |
| 1001 | 1,461 | 241 | 326 | 61,315 / 43,867 | 5,131,496.13 | 1.9690% | 7,470 | 2,713 |
| 20260911 | 1,468 | 213 | 250 | 44,873 / 35,979 | 5,165,773.09 | 1.7623% | 6,590 | 2,755 |
| 987654 | 1,431 | 360 | 446 | 69,797 / 69,582 | 5,179,437.76 | 1.7472% | 6,833 | 2,471 |

所有 seed 都有實際 Kevin order 與 fill，market transaction 也持續發生；沒有因 goal-aware wiring 造成零交易或 market freeze。

### 4.2 Goal、WAIT、HOLD 與 pause

| Seed | Goals B/R | Completed / aborted | Paused / resumed | Failed | Max no-progress | Churn | Dead / stalled | Goal end |
|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 42 | 4 / 3 | 5 / 1 | 7 / 6 | 0 | 111 | 4 | 0 / 0 | ACTIVE |
| 1001 | 13 / 17 | 22 / 7 | 18 / 16 | 0 | 441 | 20 | 1 / 1 | ACTIVE |
| 20260911 | 3 / 5 | 5 / 2 | 33 / 32 | 0 | 197 | 4 | 0 / 0 | PAUSED |
| 987654 | 10 / 13 | 19 / 3 | 27 / 24 | 0 | 152 | 18 | 0 / 0 | PAUSED |

| Seed | Normal ALLOWED / WAIT / BLOCKED | WAIT all / directional | WAIT p50 / p95 / max | HOLD | Pause p50 / p95 / max | Open pause | Fallback entered / resolved |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 | 71 / 65 / 0 | 4.3333% / 47.7941% | 1 / 1 / 1 | 511 | 79 / 297 / 297 | 0 | 2 / 2 |
| 1001 | 104 / 115 / 0 | 7.6667% / 52.5114% | 1 / 1 / 1 | 1,017 | 2 / 92 / 92 | 0 | 0 / 0 |
| 20260911 | 81 / 53 / 0 | 3.5333% / 39.5522% | 1 / 1 / 1 | 661 | 2 / 162 / 243 | 1 | 1 / 1 |
| 987654 | 104 / 112 / 0 | 7.4667% / 51.8519% | 1 / 1 / 1 | 748 | 2 / 52 / 370 | 1 | 1 / 1 |

4×1500 的 WAIT episodes 全部為單 tick；這代表目前 WAIT 沒有形成長期死鎖，但也表示目前沒有觀察到 WAIT episode 自然轉成 ALLOWED execution 的連續案例，詳見第 7 節。

### 4.3 Style、Urgency 與 market metrics

| Seed | Style P / N / A / D | Urgency D / N / U / E | Actual semantics: passive-limit / aggressive-market / defensive-intent | Urgent allowed / market |
|---:|---:|---:|---:|---:|
| 42 | 65 / 576 / 6 / 853 | 576 / 670 / 38 / 216 | 0 / 6 / 216 | 38 / 4 |
| 1001 | 117 / 1,098 / 21 / 264 | 1,132 / 121 / 97 / 150 | 2 / 21 / 150 | 97 / 15 |
| 20260911 | 53 / 737 / 5 / 705 | 714 / 598 / 52 / 136 | 0 / 5 / 136 | 52 / 5 |
| 987654 | 112 / 836 / 16 / 536 | 860 / 301 / 77 / 262 | 0 / 16 / 262 | 77 / 13 |

| Seed | Price min / max / end | Spread avg / p95 / max | Relative volatility avg / p95 / max | Liquidity avg / min |
|---:|---:|---:|---:|---:|
| 42 | 9.98 / 57.60 / 24.20 | 0.006143 / 0.025367 / 0.037209 | 0.000667 / 0.004357 / 0.018605 | 66,862.07 / 0 |
| 1001 | 8.37 / 23.25 / 11.85 | 0.004476 / 0.012165 / 0.036199 | 0.000715 / 0.004274 / 0.013889 | 90,682.86 / 0 |
| 20260911 | 7.70 / 25.95 / 25.85 | 0.004642 / 0.013039 / 0.055749 | 0.000614 / 0.002532 / 0.038306 | 92,109.52 / 0 |
| 987654 | 8.75 / 21.30 / 9.94 | 0.004894 / 0.019704 / 0.034314 | 0.000713 / 0.004255 / 0.037954 | 91,795.16 / 2,338 |

## 5. 987654／5000 soak 結果

### 5.1 主結果

| Metric | Result |
|---|---:|
| Decision cycles | 4,852 |
| Kevin orders / fills | 880 / 1,005 |
| BUY / SELL volume | 164,337 / 144,552 |
| Ending cash / shares | 5,199,232.28 / 19,785 |
| Ending assets / peak assets | 5,355,929.48 / 5,425,338.86 |
| Max drawdown | 1.7472% |
| Goals: total / BUILD / REDUCE | 47 / 21 / 26 |
| Completed / aborted / failed | 34 / 12 / 0 |
| Paused / resumed | 89 / 82 |
| Average completed goal duration / max goal duration | 136.06 / 1,851 |
| Max no-progress / churn | 368 / 34 |
| Dead / stalled | 0 / 1 |
| Progressing goals / max settled progress | 41 / 24,768 |
| Ending goal | ACTIVE, actor.kevin.goal.47 |
| Normal ALLOWED / WAIT / BLOCKED | 200 / 203 / 0 |
| WAIT all / directional | 4.0600% / 50.3722% |
| WAIT episodes p50 / p95 / max | 1 / 1 / 1 |
| HOLD | 2,978 |
| Risk pauses p50 / p95 / max | 2 / 63 / 375 |
| Open pause at end | 0 |
| Fallback entered / resolved / open | 2 / 2 / 0 |
| Risk recovery rate | 92.1348% |
| Defensive proposals / orders / fills | 1,619 / 686 / 427 |
| Style P / N / A / D | 205 / 3,154 / 22 / 1,619 |
| Urgency DEFERRED / NORMAL / URGENT / EMERGENCY | 3,181 / 955 / 168 / 696 |
| Actual passive-limit / aggressive-market / defensive-intent | 2 / 22 / 696 |
| Market transactions / volume | 22,248 / 4,927,613 |
| Price min / max / end | 6.49 / 24.00 / 7.92 |
| Spread avg / p95 / max | 0.004149 / 0.014846 / 0.039063 |
| Relative volatility avg / p95 / max | 0.000609 / 0.003012 / 0.037954 |
| Liquidity avg / min | 89,792.03 / 0 |
| Other Retail fills | 5,550 |
| Hard invariants | PASS; violations=[] |

### 5.2 Soak 判讀

5000 tick 結束時，原 Goal 為 ACTIVE，沒有 open risk pause 或 fallback。這是與 Phase2B.1 seed987654／5000 的主要差異：candidate path 沒有以 1489 tick 的長尾 pause 結束。另一方面，soak 仍產生 stalled=1 diagnostics warning、max no-progress 368 tick 與 34 次 goal churn；它們不是 hard invariant failure，但足以讓 activation 保持 REVIEW，而不是直接切換預設。

## 6. 三模式比較：987654／1500

| Mode | Decision cycles | Orders* | Fills | BUY / SELL volume | Ending assets | Shares | Max drawdown | Normal A / WAIT / BLOCKED | HOLD | Pauses / open end | Market tx | Final price |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| LEGACY | N/A | 244 | 425 | 70,685 / 66,718 | 5,229,416.65 | 3,967 | 1.1678% | N/A | N/A | N/A | 6,728 | 21.15 |
| PHASE2B_COMPATIBILITY | 1,048 | 128 | 172 | 30,131 / 23,295 | 5,154,615.53 | 6,836 | 1.9611% | 114 / 0 / 156 | 1,215 | 15 / 1 | 6,872 | 16.35 |
| PHASE2B2_GOAL_AWARE | 1,431 | 360 | 446 | 69,797 / 69,582 | 5,179,437.76 | 215 | 1.7472% | 104 / 112 / 0 | 748 | 27 / 1 | 6,833 | 9.94 |

* Legacy orders 為第 2.2 節所述的 observable proxy。表中的資產、股數、成交量與價格只用於描述模式差異，不作為 profit-based activation criterion。

三模式結果證明 rollback wiring 有效：Legacy 與 compatibility 沒有被新 path 取代；goal-aware 也確實產生與 compatibility 不同的 Goal-aware 行為，而不是只把既有 blocked 字串改名。

## 7. WAIT 分析

### 7.1 正式語意

Goal-aware path 的 normal decision 依下列語意判斷：

- BUILD_POSITION + normal BEARISH → WAIT。
- REDUCE_POSITION + normal BULLISH → WAIT。
- Goal 仍有效，且 tactical assessment 有意義，但目前市場方向不適合執行該 Goal，才是 WAIT。
- WAIT 不產生 executable intent，不改寫 Goal 為另一個 Goal，也不把 risk pause 誤算成 normal BLOCKED。
- 沒有可執行 tactical proposal、低信心、不可執行或 no-op，才是 HOLD。

因此 WAIT 不是 GoalDirectionCompatibility 回傳字串的改名，而是經過 TacticalAssessment、Goal-aware strategy 與 ExecutionProposal 的正式 disposition。

### 7.2 數據範圍

5 個 goal-aware run 的 WAIT rate：

- all-decision denominator：3.5333%～7.6667%。
- directional denominator：39.5522%～52.5114%。
- WAIT episode p50、p95、max：所有 run 均為 1 / 1 / 1。
- 4×1500 與 5000 的 WAIT episode 數分別為 65、115、53、112、203。
- 所有 WAIT trace 均沒有 executable intent；hard invariant 沒有發現 WAIT 越權改變 order 或 Goal lifecycle。

### 7.3 WAIT 轉換與健康判斷

目前沒有 WAIT→ALLOWED_EXECUTION 的 episode conversion。下一個 classification 幾乎都落到 HOLD；正式結果為：

| Seed / ticks | WAIT conversions |
|---|---|
| 42 / 1500 | HOLD=65 |
| 1001 / 1500 | HOLD=114, RISK_OVERRIDE=1 |
| 20260911 / 1500 | HOLD=53 |
| 987654 / 1500 | HOLD=112 |
| 987654 / 5000 | HOLD=203 |

判定：**WAIT Health = REVIEW**。WAIT 沒有形成長時間死鎖，但 directional WAIT 比例約四至五成且沒有正常執行轉換，表示 tactical assessment 對 Goal 的「等待後重新允許執行」仍需要行為設計檢視。這是 activation evidence，不在本階段偷偷調 threshold。

## 8. HOLD 分析

5 個 goal-aware run 的 HOLD reason 均為：

~~~text
NO_ACTIONABLE_TACTICAL
~~~

次數為 511、1,017、661、748、2,978。沒有觀察到 invalid market、低信心以外的非法 proposal、非法 no-op 或 risk fallback 被誤記成 HOLD 的 hard failure。

HOLD 的角色是「沒有要執行的 tactical action」；它不表示 Goal 被否定，也不表示市場方向與 Goal 相反。這與 WAIT 的「有意義 assessment、但當下方向不適合」形成正式邊界。三模式比較中 compatibility 的 1,215 HOLD 也保持原 compatibility 行為，沒有被改寫成 goal-aware WAIT。

## 9. Goal health 與 lifecycle

### 9.1 長跑概況

| Seed / ticks | Goals | Completed / aborted / failed | Paused / resumed | Avg completed duration | Max duration | Max no-progress | Churn | Dead / stalled | End |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 42 / 1500 | 7 | 5 / 1 / 0 | 7 / 6 | 98.20 | 751 | 111 | 4 | 0 / 0 | ACTIVE |
| 1001 / 1500 | 30 | 22 / 7 / 0 | 18 / 16 | 52.95 | 563 | 441 | 20 | 1 / 1 | ACTIVE |
| 20260911 / 1500 | 8 | 5 / 2 / 0 | 33 / 32 | 19.20 | 282 | 197 | 4 | 0 / 0 | PAUSED |
| 987654 / 1500 | 23 | 19 / 3 / 0 | 27 / 24 | 69.79 | 933 | 152 | 18 | 0 / 0 | PAUSED |
| 987654 / 5000 | 47 | 34 / 12 / 0 | 89 / 82 | 136.06 | 1,851 | 368 | 34 | 0 / 1 | ACTIVE |

### 9.2 判讀

- 五個 run 均沒有 failed Goal，Goal progress 也沒有違反 settled-holdings invariant。
- 1001／1500 有 1 個 dead 與 1 個 stalled diagnostics warning；5000 soak 有 1 個 stalled warning。這些是需追蹤的行為訊號，不是 accounting 或 lifecycle correctness failure。
- 20260911／1500 與 987654／1500 在 run end 各有 1 個 PAUSED Goal；987654／5000 則以 ACTIVE Goal 結束，表示長跑中 risk recovery 可以回到可運行狀態，但短 run 末端狀態仍受邊界 tick 影響。

判定：**Goal Health = REVIEW**。

## 10. Trading activity

判定：**Trading Activity = NORMAL**。

理由如下：

- 所有 goal-aware run 都有 Kevin order、Kevin fills 與大量 market transactions。
- 5000 soak 有 880 orders、1,005 fills、22,248 market transactions；不是 zero-trade、market freeze 或全程 risk lock。
- 同一 987654／1500 比較中，goal-aware 為 360 orders／446 fills，compatibility 為 128 orders／172 fills；這是 intentional behavior difference，證明新 path 真的影響 execution proposal 產生。
- 不以 ending assets、drawdown 或任何盈利數據決定是否 activation；這些只作 activity／安全性描述。

## 11. Risk pause 分析

### 11.1 RiskRecoveryPolicy 語意

RiskRecoveryPolicy 使用 bounded defensive maintenance：

1. 原 Goal 保持 PAUSED。
2. risk active 期間仍可依 exposure、open order、position state 與 hysteresis 發出 bounded defensive maintenance。
3. recovery 需符合 stable ticks（目前為 3）及 exposure／order state 條件。
4. risk resolved 後才 resume 原 Goal；不以單一 tactical signal 直接解鎖。
5. 達 max-pause 時進入 fallback diagnostics/state，但不自動 Resume、不把 BUILD 改為 REDUCE、不建立 EXIT／FORCED_EXIT／PANIC_SELL Goal。

### 11.2 Cause 與 pause 統計

| Seed / ticks | Risk causes（interval count） | Pause count | Resume count | p50 / p95 / max | Open at end | Recovery rate |
|---|---|---:|---:|---:|---:|---:|
| 42 / 1500 | LEGACY_RISK_OVERRIDE=1; OPEN_ORDER_OBSTRUCTION=1; STOP_DISTANCE=5 | 7 | 6 | 79 / 297 / 297 | 0 | 85.7143% |
| 1001 / 1500 | LEGACY_RISK_OVERRIDE=2; OPEN_ORDER_OBSTRUCTION=1; STOP_DISTANCE=15 | 18 | 16 | 2 / 92 / 92 | 0 | 88.8889% |
| 20260911 / 1500 | LEGACY_RISK_OVERRIDE=4; OPEN_ORDER_OBSTRUCTION=2; STOP_DISTANCE=27 | 33 | 32 | 2 / 162 / 243 | 1 | 100.0000% |
| 987654 / 1500 | LEGACY_RISK_OVERRIDE=3; STOP_DISTANCE=24 | 27 | 24 | 2 / 52 / 370 | 1 | 92.3077% |
| 987654 / 5000 | LEGACY_RISK_OVERRIDE=15; OPEN_ORDER_OBSTRUCTION=6; STOP_DISTANCE=68 | 89 | 82 | 2 / 63 / 375 | 0 | 92.1348% |

riskRecoveryRate 是 canonical closed pause 中能以同一 Goal 回到 ACTIVE 的 recovery 指標；fallback resolution 另行計算，不能把兩個分母混為一談。

判定：**Risk Recovery = REVIEW**，不是 HIGH RISK。原因是 mechanism 的 bounded 行為與 long-run recovery 已被觀察到，fallback 沒有 open at end；但 4×1500 中仍有兩個邊界 open pause，且最長 fallback pause 為 370／375 tick，仍應在 activation 前做行為 review。

## 12. Canonical pause interval trace 與 1489-tick 回歸

### 12.1 Trace 定義

KevinRiskTrace 與 RiskPauseInterval 保留 goal id、start/end、cause、fallback、risk state、stable tick、exposure、open order 與 defensive outcome。下表列出 987654／5000 最長的 12 段 canonical interval；正式 diagnostics 會保留整段 bounded trace，而非只保留下表。

本模型的 canonical duration 為 end - start。因此與 WAIT episode 的 inclusive duration 不同。

| Goal | Start | End | Duration | Cause | Fallback | Defensive proposals / intent ticks / fills | Exposure start → end | Resolved |
|---|---:|---:|---:|---|---|---:|---:|---|
| goal.46 | 3122 | 3497 | 375 | LEGACY_RISK_OVERRIDE | true | 347 / 112 / 51 | 0.030837 → 0.000781 (−0.030057) | true |
| goal.1 | 308 | 678 | 370 | STOP_DISTANCE | true | 346 / 112 / 58 | 0.041945 → 0.000096 (−0.041849) | true |
| goal.23 | 1519 | 1618 | 99 | STOP_DISTANCE | false | 99 / 14 / 7 | 0.000013 → 0.000000 (−0.000013) | true |
| goal.46 | 4656 | 4720 | 64 | STOP_DISTANCE | false | 65 / 5 / 3 | 0.000005 → 0.000000 (−0.000005) | true |
| goal.30 | 2360 | 2423 | 63 | STOP_DISTANCE | false | 57 / 33 / 52 | 0.029770 → 0.006741 (−0.023030) | true |
| goal.46 | 4575 | 4637 | 62 | STOP_DISTANCE | false | 51 / 50 / 18 | 0.001806 → 0.000096 (−0.001710) | true |
| goal.23 | 1420 | 1472 | 52 | STOP_DISTANCE | false | 47 / 30 / 24 | 0.034993 → 0.005265 (−0.029729) | true |
| goal.32 | 2665 | 2716 | 51 | LEGACY_RISK_OVERRIDE | false | 52 / 2 / 4 | 0.049568 → 0.045666 (−0.003902) | false* |
| goal.46 | 3955 | 4003 | 48 | OPEN_ORDER_OBSTRUCTION | false | 49 / 2 / 3 | 0.017120 → 0.015605 (−0.001515) | true |
| goal.1 | 741 | 780 | 39 | STOP_DISTANCE | false | 33 / 32 / 30 | 0.024764 → 0.009452 (−0.015313) | true |
| goal.46 | 4055 | 4089 | 34 | STOP_DISTANCE | false | 29 / 28 / 24 | 0.014608 → 0.002241 (−0.012367) | true |
| goal.23 | 1473 | 1504 | 31 | STOP_DISTANCE | false | 27 / 26 / 17 | 0.005265 → 0.000233 (−0.005032) | true |

* goal.32 的 interval 以 lifecycle close 結束而非同一 Goal 的 healthy resume，因此 resolved=false；這不是 exposure 增加或 accounting 破壞。

### 12.2 1489-tick 結果

Phase2B.1 的 seed987654／5000 基線曾有 longest pause 1489、run end open pause 1582 ticks。Phase2B.2 goal-aware candidate 的 canonical 結果改為：

- 最長 pause 375 tick。
- 第二長 pause 370 tick。
- 兩段均 fallback=true、closed=true、resolved=true。
- fallback open at end = 0。
- 5000 tick run end = ACTIVE，沒有 open pause。
- 兩段 fallback 的 exposure 均大幅下降，分別為 −0.030057 與 −0.041849。

因此 1489-tick pause regression 判定為 **RESOLVED**。既有 KevinGoalLongRunValidationTest 仍保留舊 compatibility／baseline comparator，該測試輸出的 1489 是回歸基線資料，不代表本次 PHASE2B2_GOAL_AWARE candidate 的結果，兩者不可混讀。

## 13. Max-pause fallback

第一版 fallback 的實際語意符合 sign-off：

- 保留原 Goal PAUSED。
- 保留 bounded defensive maintenance。
- 記錄明確 RISK_PAUSE_FALLBACK diagnostics/state。
- 不自動 Resume 原 Goal。
- 不自動把 BUILD 改為 REDUCE。
- 不新增 EXIT、FORCED_EXIT、PANIC_SELL GoalType。
- 不因單一 tactical signal 建立新 Goal。

正式結果：

| Seed / ticks | Fallback entered | Resolved | Max fallback sub-span | Open fallback |
|---|---:|---:|---:|---:|
| 42 / 1500 | 2 | 2 | 57 | 0 |
| 1001 / 1500 | 0 | 0 | 0 | 0 |
| 20260911 / 1500 | 1 | 1 | 3 | 0 |
| 987654 / 1500 | 1 | 1 | 130 | 0 |
| 987654 / 5000 | 2 | 2 | 135 | 0 |

「Max fallback sub-span」是進入 fallback 後到 resolution 的 bounded state span，不是整段 canonical pause duration；例如 goal.46 的整段 pause 為 375 tick，但 fallback sub-span 為 135 tick。這個 distinction 已在 diagnostics/report 保留。

## 14. Defensive maintenance outcome

| Seed / ticks | Defensive proposals | Accepted defensive orders | Defensive fills |
|---|---:|---:|---:|
| 42 / 1500 | 853 | 210 | 118 |
| 1001 / 1500 | 264 | 146 | 100 |
| 20260911 / 1500 | 705 | 133 | 109 |
| 987654 / 1500 | 536 | 257 | 162 |
| 987654 / 5000 | 1,619 | 686 | 427 |

defensive proposals 是 risk override trace 數；defensive orders 是通過 execution/account validation 後提交的 defensive intents；defensive fills 是在 defensive decision tick 上由 Kevin 實際 committed 的 fills。它們不是同一個分母。

Canonical trace 顯示最長兩個 fallback interval 的 exposure 都下降；其他長 interval 也沒有出現 defensive SELL 使 BUILD progress 增加的 invariant violation。這表示 bounded maintenance 已經具備實際保護語意，而不是只寫入 diagnostics。

## 15. ExecutionStyle health

### 15.1 Distribution

| Seed / ticks | PASSIVE | NORMAL | AGGRESSIVE | DEFENSIVE |
|---|---:|---:|---:|---:|
| 42 / 1500 | 65 | 576 | 6 | 853 |
| 1001 / 1500 | 117 | 1,098 | 21 | 264 |
| 20260911 / 1500 | 53 | 737 | 5 | 705 |
| 987654 / 1500 | 112 | 836 | 16 | 536 |
| 987654 / 5000 | 205 | 3,154 | 22 | 1,619 |

### 15.2 Actual execution semantics

ExecutionStyle 不是只供 UI 或 diagnostics 的裝飾 enum：

- PASSIVE 可由 SmartOrderPlanner 映射為 passive limit semantics。
- AGGRESSIVE 可映射為 aggressive／market-like execution semantics。
- DEFENSIVE 會走 defensive intent，接受 bounded maintenance 的限制。
- NORMAL 保留一般 limit／planner 路徑。

實際 semantic evidence 為：

| Seed / ticks | Passive-limit actual | Aggressive-market actual | Defensive-intent actual |
|---|---:|---:|---:|
| 42 / 1500 | 0 | 6 | 216 |
| 1001 / 1500 | 2 | 21 | 150 |
| 20260911 / 1500 | 0 | 5 | 136 |
| 987654 / 1500 | 0 | 16 | 262 |
| 987654 / 5000 | 2 | 22 | 696 |

判定：**Style health = REVIEW**。AGGRESSIVE 與 DEFENSIVE 都有實際 semantic evidence；但 passive-limit 在多數 seed 為 0，且不少 PASSIVE trace 伴隨 WAIT／無 intent，表示 passive execution 的可見行為仍偏稀疏，值得後續做行為平衡檢視。

## 16. ExecutionUrgency health

### 16.1 Distribution

| Seed / ticks | DEFERRED | NORMAL | URGENT | EMERGENCY |
|---|---:|---:|---:|---:|
| 42 / 1500 | 576 | 670 | 38 | 216 |
| 1001 / 1500 | 1,132 | 121 | 97 | 150 |
| 20260911 / 1500 | 714 | 598 | 52 | 136 |
| 987654 / 1500 | 860 | 301 | 77 | 262 |
| 987654 / 5000 | 3,181 | 955 | 168 | 696 |

URGENT 的 actual execution evidence 為 urgent allowed / urgent market：

| Seed / ticks | Urgent allowed | Urgent market |
|---|---:|---:|
| 42 / 1500 | 38 | 4 |
| 1001 / 1500 | 97 | 15 |
| 20260911 / 1500 | 52 | 5 |
| 987654 / 1500 | 77 | 13 |
| 987654 / 5000 | 168 | 19 |

Urgency 確實影響 execution eligibility／market aggressiveness，並非只為顯示；EMERGENCY 主要集中在 risk defensive branch。DEFERRED 偏多與 HOLD／WAIT 數量相符，沒有出現 99% URGENT 的 pathological distribution。判定：**Urgency health = REVIEW**，原因是它與 style 的整體分布仍需 game-design calibration，而不是 semantics 未落地。

## 17. Candidate threshold review

本階段採用既有 candidate 設定，不在長跑過程中調整：

- Risk recovery stable ticks：3。
- Max pause：240 ticks。
- Urgency eligibility gate：75%。
- Spread gate：0.8%。
- Relative volatility gate：2%。

這些值只作驗證輸入，不以 ending profit、asset 或 drawdown 反推調整。證據導出的 review items 為：

1. WAIT directional rate 約 39.55%～52.51%，但沒有 WAIT→ALLOWED execution conversion。
2. PASSIVE_LIMIT actual 在 5 個 run 中只有 2、0、2、0、2 次，需確認這是設計目標還是 tactical signal 過度被 HOLD／WAIT 吸收。
3. 1001／1500 與 5000 soak 的 no-progress／stalled diagnostics 需要下一輪行為追蹤。
4. max pause fallback 雖已解除 1489 regression，仍有 370／375 tick 的長區間，需產品企劃確認「bounded defensive」的可接受體驗。

這些都是後續 review／tuning 輸入，非本階段自行改參數的授權。

## 18. Economic outcome（描述性，不作 activation criterion）

| Seed / ticks | Ending assets | Peak assets | Max drawdown | Ending shares |
|---|---:|---:|---:|---:|
| 42 / 1500 | 5,217,188.95 | 5,295,692.55 | 1.5174% | 481 |
| 1001 / 1500 | 5,131,496.13 | 5,196,045.11 | 1.9690% | 17,448 |
| 20260911 / 1500 | 5,165,773.09 | 5,165,773.09 | 1.7623% | 8,894 |
| 987654 / 1500 | 5,179,437.76 | 5,271,509.07 | 1.7472% | 215 |
| 987654 / 5000 | 5,355,929.48 | 5,425,338.86 | 1.7472% | 19,785 |

三模式 comparison 中，Legacy／compatibility／goal-aware 的 ending assets、shares、drawdown 差異屬於 intentional path behavior；本次不以誰賺得多作為 activation 判斷，也沒有加入 profit-based fallback。

## 19. Market health

所有正式 run 均保持 market transaction、價格變動、spread 與 liquidity trace。5000 soak 的 market tx 為 22,248、market volume 為 4,927,613；price 由 6.49 至 24.00，end 7.92。4×1500 的 market tx 為 6,590～7,916，其他 Retail fills 為 2,471～2,755。

相對 volatility p95 在正式 run 為 0.002532～0.004357，5000 soak 為 0.003012；極值可達約 0.038，但沒有造成 OrderBook／Account invariant violation。liquidity min 在多數 run 為 0，987654／1500 為 2,338；這是 market state 的可觀測低流動性 tick，撮合與帳務仍由唯一 domain owner 正常處理。

判定：**Market health = NORMAL**。本階段不將正常 market volatility、spread 或 liquidity variation 誤判成 goal strategy correctness failure。

## 20. Determinism

42／1500／PHASE2B2_GOAL_AWARE replay 兩次的 canonical fingerprint 完全相同：

~~~text
e75b038b0220e4d19d158785ef16cdf928e8dff8f04402ab3b93d5bbe84537bd
~~~

PHASE2B3_DETERMINISM 結果為 PASS。fingerprint 排除不可重播的 random UUID order／transaction ID，納入成交 price／volume／participants、Goal lifecycle、pause interval、decision／risk trace、account 與 market summary。diagnostics 沒有新增 random draw，因此沒有因 instrumentation 改變 market sequence 的證據。

## 21. Other actor regression

其他 Retail actor 沒有切換到 goal-aware path；正式 candidate 的 other Retail fills 為：

| Seed / ticks | Other Retail fills |
|---|---:|
| 42 / 1500 | 2,732 |
| 1001 / 1500 | 2,713 |
| 20260911 / 1500 | 2,755 |
| 987654 / 1500 | 2,471 |
| 987654 / 5000 | 5,550 |

三模式比較在同一 seed／ticks 的 other Retail fills 為 Legacy 3,104、compatibility 3,129、goal-aware 2,471；這是 Kevin order flow 對全市場成交環境的自然 feedback，不是把其他 actor 的 strategy 改成新 path。Existing tests 也持續驗證其他 Retail／market soak 的 lifecycle 與活動量。

## 22. 本階段實際修正與新增

### 22.1 Phase2B.3 observability additions

- 新增 StockMainAction.model.agent.KevinDecisionTrace：保存 tick、Goal、proposal disposition、action、urgency、style、reason 與 intent 摘要。
- 新增 StockMainAction.model.agent.KevinRiskTrace：保存 risk policy state、cause、stable ticks、pause age、exposure、open orders 與 recovery／fallback flags。
- KevinGoalDiagnosticsSnapshot 新增 immutable decision／risk trace 及 defensive order／fill counters。
- KevinGoalDiagnostics 新增 bounded trace、pause interval、fallback、defensive execution 與 per-tick summary aggregation。
- KevinGoalCoordinator 在 goal-aware cycle 保留完整 risk evaluation；same-tick final evaluation 可取代較早的中間 pause status，避免 diagnostics 把同一 tick 誤記成已解決又未解決。
- 新增 KevinGoalAwareActivationValidationTest，以 transaction listener 完成 4×1500、5000 soak、3-mode comparison、determinism、WAIT/HOLD、risk interval、style／urgency 與 hard-invariant gate。

### 22.2 Diagnostics correctness fix

KevinGoalDiagnostics.recordExecution 不再把 immediate market／FOK fill 與 committed transaction 對 Kevin 買賣量重複計算；現在以 committed transaction 作為 volume truth。這是 diagnostics correctness 修正，不是第二套 accounting，也沒有改變 OrderBook 撮合或帳務結果。

### 22.3 沒有做的事

- 沒有調 tactical／risk threshold。
- 沒有把 GoalDirectionCompatibility 改名後冒充 Option 2。
- 沒有刪除 Legacy 或 Phase2B compatibility。
- 沒有把 default 切換到 goal-aware。
- 沒有開始 Phase2C 或其他 named actor。

## 23. 完整測試與建置結果

已執行：

~~~text
mvn -q -DskipTests compile
mvn -q test
git diff --check
~~~

結果：

| Check | Result |
|---|---|
| Maven compile | PASS；exit code 0 |
| Formal targeted activation suite | PASS；1 test、0 failures、0 errors、0 skipped |
| Full Maven test | PASS；290 tests、0 failures、0 errors、2 skipped |
| git diff --check | PASS；exit code 0 |

git diff --check 顯示既有 Windows working tree 的 LF→CRLF warning，但沒有 whitespace error；這不影響 exit code 0。Full Maven suite 同時包含既有 compatibility／long-run regression，該 baseline test 的 1489-tick 結果已在第 12 節明確與 candidate 分開。

## 24. Activation decision

正式 decision：

~~~text
KEEP_LEGACY_DEFAULT
~~~

### 通過 default approval 所需但目前尚不足的證據

- Option 2 architecture 已正確落地，且 hard invariants、determinism、Account／OrderBook integrity 全部 PASS。
- 但 WAIT directional rate 偏高，且所有 WAIT episode 都轉為 HOLD／risk override，沒有正常 ALLOWED conversion。
- 1001／1500 與 5000 soak 仍有 dead／stalled diagnostics；短 run 有 open paused-at-end。
- fallback 已解決 1489 regression，但最長 candidate pause 仍為 375 tick，需產品體驗判斷。
- PASSIVE_LIMIT actual 稀疏，style／urgency 分布需要企劃確認是否符合預期。
  
因此目前不是 NEEDS_PHASE2B2_FIX：沒有發現會破壞 hard invariant 的 Phase2B.2 correctness bug；也不是 APPROVE_DEFAULT_GOAL_AWARE：行為健康度證據尚不足。保留 KEEP_LEGACY_DEFAULT 是有證據的 activation gate 結果。

## 25. Default mode 與 rollback

Default check 實際輸出：

~~~text
PHASE2B3_DEFAULT|mode=LEGACY
~~~

因此產品預設仍為 LEGACY。三模式仍可回滾／比較：

1. LEGACY：現行預設。
2. PHASE2B_COMPATIBILITY：Phase2B compatibility fallback。
3. PHASE2B2_GOAL_AWARE：candidate path，僅在明確 activation decision 後才可考慮成為 default。

本次沒有把 default 切換到 goal-aware，也沒有移除任何既有 path。

## 26. Remaining risks

1. WAIT 沒有 normal execution conversion，tactical assessment 與 Goal direction 的再進場體驗仍需設計。
2. PASSIVE_LIMIT 實際成交偏少，可能是 market condition、planner mapping 或 tactical proposal 分布共同造成，尚不能只歸因於單一 threshold。
3. 1001／1500 的 dead／stalled warning、5000 的 stalled warning 與 max no-progress 368／441 需要下一階段確認是否為可接受的長目標等待，或需 Goal policy 調整。
4. 4×1500 有兩個 run 在結束 tick 仍為 PAUSED；雖然 5000 soak 沒有 open pause，短 run boundary behavior 仍需產品定義。
5. 最長 fallback pause 370／375 tick 已不再是 1489 deadlock，但對玩家／企劃來說是否過長仍是體驗問題。
6. 經濟數據只描述結果，沒有做 profit-based activation；後續不得把單次 seed 的盈利直接當作策略正確性證明。
7. 本報告的 legacy order count 是 proxy；若未來需要精確比較 rejected／cancelled／submitted intent lifecycle，應另建不影響 production accounting 的 execution event schema。

## 27. Phase2C readiness

判定：**NO**。

Phase2C **NOT STARTED**。本階段沒有開始林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading，也沒有開始 Belief／Memory／Relationship 或新的 GoalType。Phase2C 前置工作應先由產品企劃確認 WAIT／HOLD 體驗、長 pause 可接受度、PASSIVE execution 目標與 stalled Goal 的預期，再重新執行 activation gate；本報告不自動展開那些工作。

## 28. Git diff summary

### 28.1 本階段直接新增／修改

- 新增：StockMainAction/src/main/java/StockMainAction/model/agent/KevinDecisionTrace.java
- 新增：StockMainAction/src/main/java/StockMainAction/model/agent/KevinRiskTrace.java
- 新增：StockMainAction/src/test/java/StockMainAction/model/KevinGoalAwareActivationValidationTest.java
- 修改：StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnosticsSnapshot.java
- 修改：StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnostics.java
- 修改：StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java
- 新增：本報告 docs/implementation/phase-2b3-goal-aware-activation-report.md

### 28.2 保留的既有 migration 變更

Phase1、Phase2、Phase2B 與 Phase2B.2 的既有 model／strategy／test／architecture 文件變更均保留；沒有 revert、reset、刪除或移動使用者既有變更。Phase2B.2 strategy path 相關檔案包括 TacticalBias、TacticalAssessment、legacy adapter、ExecutionProposal、ExecutionStyle、ExecutionUrgency、GoalAwareRetailExecutionStrategy、RiskRecoveryPolicy、SmartOrderPlanner 與 StockMarketModel mode wiring。

### 28.3 工作樹品質

git diff --check 已通過。唯一輸出是 Windows line-ending 的 LF→CRLF warning；沒有 whitespace error。未建立臨時 prompt 檔案留在工作樹，也沒有修改 target/、logs/ 或 lib/。

