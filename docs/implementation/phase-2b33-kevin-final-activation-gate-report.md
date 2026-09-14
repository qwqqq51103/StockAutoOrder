# Phase 2B.3.3 — Kevin Goal-aware Final Activation Gate Report

日期：2026-09-12  
目前分支：`codex/phase2b2-goal-aware-tactical-strategy`  
適用範圍：`actor.kevin`、`PHASE2B2_GOAL_AWARE`、V2/V4 controlled cadence candidate  
預設模式：`LEGACY`  
正式啟用：未自動啟用

本報告是 Phase 2B.3.3 的 final activation gate evidence。它只驗證 Kevin 的既有 Goal-aware path 與兩個候選 cadence，不調整 cadence、不改 production default、不開始 Phase2C，也不自動進入 Phase2B.3.2E。

## 1. Executive Verdict

最終 verdict：**CONDITIONAL_PASS**。

| 項目 | 結果 |
|---|---|
| V2 gate | `CONDITIONAL_PASS` |
| V4 gate | `REVIEW` |
| preferred candidate | `V2` |
| activation readiness | `CONDITIONAL` |
| default | `LEGACY` |
| Phase2C | `NOT_STARTED` |

V2 在 5000/10000 tick 的 re-entry、source density、determinism、hard invariants、same-fingerprint classification 與 cadence-induced cancellation 均可接受；但 formal cross-seed tail 沒有全數落入產品 band，且 fresh run 仍觀察到少量 cooldown mismatch 與短 pause oscillation。因此本階段只判定「有條件準備好進入明確的 activation review / controlled rollout」，不判定可直接切換預設。

V4 的 soak/long p95 re-entry 分別為 45/44，5000 tick source density 為 52.74%，formal 最低 density 為 54.2667%，cross-seed 判定為 `REGIME_SENSITIVE_HIGH_RISK`，故保留為 fallback 參考，不作 preferred candidate。

測試收尾需區分兩個層次：本階段 final gate targeted test 為 `1/0/0/0`（tests/failures/errors/skipped）並通過；完整 `mvn -q test` 為 `305/2/0/2`，兩個失敗都來自 Phase2B.3.2 歷史 control 的固定期待值（V6 fingerprint/source count 與 5000 tick completed WAIT episode），不是 V2/V4 fresh gate 的 hard invariant 失敗。這表示歷史 control evidence 與目前工作樹存在 drift，不能在 activation review 中被忽略。

## 2. Scope / Frozen Behavior

### Scope

- 只驗證 `actor.kevin`；沒有開始林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading 或 Phase2C。
- 只驗證 `PHASE2B2_GOAL_AWARE` 下的 V2（tactical re-check 2 ticks）與 V4（4 ticks）。
- 主要 fresh matrix：每個 candidate 執行 seed `42/1001/20260911/987654 × 1500`、`987654 × 5000`、`987654 × 10000`。
- determinism replay：V2 `42×1500`、V4 `42×1500`、V2 `987654×5000` 各重跑一次。
- B0 與 V6 依本階段允許規則重用 Phase2B.3.2D 的 `987654×5000` 歷史 control，不在本次 gate 重新產生 fresh control。

### Frozen Behavior

- V2 re-check interval 固定為 2；V4 固定為 4。
- trade cooldown fallback 固定為 3 ticks；rejection backoff 固定為 3 ticks。
- source suggested cooldown、accepted-order cooldown commit、Goal target、RiskRecoveryPolicy、stable recovery ticks、max pause、event/confidence/tactical/urgency/style thresholds 均未調整。
- 不新增 cadence cap、early release、new GoalType、automatic Goal reversal 或 single-signal new Goal。
- `WAIT` 與 `HOLD` 保持正式分離；`WAIT` 不建立 intent、不執行、不消耗一般 trade cooldown。
- risk pause 過期只進入 bounded defensive maintenance / explicit fallback diagnostics；不自動 resume、不將 BUILD 改為 REDUCE。

### 本階段 classes

本階段實際新增的是 validation harness：

- `StockMainAction.model.KevinGoalAwareFinalActivationGateTest`

本階段沒有修改 production strategy、coordinator、matching engine、account ledger 或正式 UI。被 gate 直接驗證的既有 production classes 包含 `TacticalAssessment`、`LegacyBotDecisionTacticalAdapter`、`ExecutionProposal`、`GoalAwareRetailExecutionStrategy`、`RiskRecoveryPolicy`、`KevinGoalCoordinator`、`KevinCadencePolicy/Profile`、`SmartOrderPlanner` 與 `StockMarketModel`。

## 3. Candidate Matrix

| Candidate | Goal-aware path | tactical re-check | trade cooldown | rejection backoff | 1500 matrix | 5000 soak | 10000 long |
|---|---|---:|---:|---:|---|---|---|
| V2 | `PHASE2B2_GOAL_AWARE` | 2 | 3 | 3 | 4 seeds | seed 987654 | seed 987654 |
| V4 | `PHASE2B2_GOAL_AWARE` | 4 | 3 | 3 | 4 seeds | seed 987654 | seed 987654 |
| B0 | historical control | disabled | historical | historical | reused | reused | not required |
| V6 | historical control | 6 | 3 | 3 | reused | reused | not required |

V2/V4 的每次 run 都建立 fresh `StockMarketModel(seed, TickClock)`，沒有在同一個 model 內重設 seed 或反覆切換 profile。兩個 candidate 的 primary evidence 共 12 次 fresh runs，加上 3 次 determinism replay；B0/V6 只作 historical comparison。

歷史 control（來自 `phase-2b32d-controlled-cadence-tuning-report.md`）為：B0 density 97.04%、p50/p95 12/39、raw same-attempt 65.51%；V6 density 56.18%、p50/p95 30/42、raw same-attempt 76.02%。這些數字在本階段標示為 historical，不與 fresh V2/V4 混稱。

## 4. Correctness Gate

所有 V2/V4 formal、soak、long runs 的 final-gate correctness assertion 均通過；targeted gate test 最終為 1 test、0 failures、0 errors、0 skipped。完整 Maven suite 則另有兩個歷史 control guard 失敗，詳見第 29 節；它們沒有觀察到 production account/order/invariant violation，但代表 Phase2B.3.2D 的歷史 golden 需要重新核對。

| Invariant / gate | 結果 | 證據 |
|---|---|---|
| `OrderBook` 是唯一 matching engine | PASS | 每 tick 交易由現有市場撮合與 transaction listener 觀察 |
| `UserAccount / AccountLedger` 是唯一 writable accounting truth | PASS | 每 tick cash、frozen funds/stocks、available stocks 檢查 |
| Price 只能由正成交改變 | PASS | 價格變動必須伴隨 positive committed transaction |
| `actor.kevin` stable identity | PASS | adapter delegate、retail index、Trader/Account identity cardinality 每 tick 檢查 |
| 不新增 Trader / Account / Portfolio | PASS | identity shape 在 run 內保持不變 |
| Goal progress settled-only | PASS | progress arithmetic 與 Kevin settled transaction evidence 每 tick 檢查 |
| WAIT zero intent | PASS | WAIT 的 intent count/quantity 為 0，且不 execution attempt |
| 每 tick 最多一個 Kevin strategy cycle | PASS | `maxCyclesInOneTick <= 1`、decision/actionability trace 一 tick 一筆 |
| source evaluation 每 tick 最多一次 | PASS | source tick distinctness assertion |
| 新 path 不以 `BLOCKED_BY_GOAL` 作 normal engine | PASS | goal-aware actionability trace 無 `BLOCKED_BY_GOAL` |
| RiskPauseInterval canonical / 1489 guard | PASS | pause interval 結構有效，沒有 open interval 達 1000 ticks |
| 其他 Retail 維持 legacy | PASS | Kevin-only mode wiring 與其他 Retail fills 維持存在 |
| private Goal/Tactical/Risk 不洩漏正式 UI | PASS | production boundary/code audit；diagnostics 僅供 runtime validation |
| 不新增 architecture/diagnostics Random draw | PASS | harness 為 deterministic hash；沒有在 diagnostics 加入 RNG |

## 5. Determinism

三組要求的 replay 全部 PASS：

| Replay | transaction fingerprint | market/account state | Goal/cadence/risk lifecycle | ending state |
|---|---|---|---|---|
| V2 `42×1500` | PASS | PASS | PASS | PASS |
| V4 `42×1500` | PASS | PASS | PASS | PASS |
| V2 `987654×5000` | PASS | PASS | PASS | PASS |

fingerprint 比較使用 tick、交易參與者、成交價、成交量、order/market type 與 buyer initiation 等 production observable；canonical hash 排除了 random UUID order id 與 wall-clock timestamp。結果：`transaction/state/lifecycle/ending=true`。

## 6. Responsiveness

產品 target 為 re-entry p50 `12–24`、p95 `<=42`。re-entry 定義為 canonical WAIT episode 起點至第一個正常 `ACTIVE + ALLOWED` tick distance，只統計已完成的正常 episode。

### Formal 4×1500

| Candidate | seed 42 | seed 1001 | seed 20260911 | seed 987654 | p50 aggregate（min/median/max） | p95 aggregate（min/median/max） |
|---|---:|---:|---:|---:|---:|---:|
| V2 | 8/43 | 10/42 | 16/44 | 9/32 | 8/9/16 | 32/42/44 |
| V4 | 14/43 | 8/36 | 12/36 | 21/45 | 8/12/21 | 36/43/45 |

欄位為 `p50/p95`。兩個 candidate 都有 formal sample 落在 target 外；V2 的 p95 最大 44，V4 的 p95 最大 45。這是 conditional/review 的主要原因之一。

### Soak / Long

| Candidate | 5000 tick p50/p95 | 10000 tick p50/p95 | 5000 density | 10000 density |
|---|---:|---:|---:|---:|
| V2 | 17/38 | 15/39 | 60.7800% | 65.7100% |
| V4 | 17/45 | 18/44 | 52.7400% | 59.3500% |

V2 的 soak/long 都落在 response band；V4 的 p95 在兩個長度都超過 42。

## 7. Cross-seed Robustness

cross-seed classification 使用 formal 四 seed 的 p95 與 source density：

| Candidate | formal density min/max | formal p95 max | classification | 判斷 |
|---|---:|---:|---|---|
| V2 | 63.0000% / 72.0000% | 44 | `REGIME_SENSITIVE_ACCEPTABLE` | 可作 conditional preferred，但未達 ROBUST |
| V4 | 54.2667% / 67.2000% | 45 | `REGIME_SENSITIVE_HIGH_RISK` | 不作 preferred |

V2 沒有達到 `ROBUST` 的原因是 formal p50 的最低值為 8，formal p95 最大為 44；但仍在較寬的 acceptable envelope（p95 max <=60、density 55–80%）內。V4 的最低 density 低於 55% 的 acceptable 下限，因此分類為 high risk。

## 8. Same-fingerprint Classification

本階段保留 raw same-fingerprint ratio，並另行計算 `redundantRepeatedAttempts / allRepeatedFingerprintAttempts`，不把高 raw ratio 直接等同 spam。

同一 fingerprint 的 repeated pair 只使用 production observable：Goal id、price、best bid/ask、bid/ask volume、spread、volatility、event state/direction/activity/volume multiplier、intent side/type/quantity/price、accepted/fill/cancel lifecycle 等。沒有使用測試推理、private reasoning 或人為 `<10 ticks` 硬閾值。

分類定義如下：

| 類別 | 語意 |
|---|---|
| `CONTINUATION_VALID` | 前一筆已 accepted，後續為同一 Goal 的延續 |
| `REQUote_VALID` | 前一 accepted order 已取消或 intent 改變，形成合法重報價 |
| `PARTIAL_EXECUTION_CONTINUATION` | 前一筆已有 partial fill，後續是剩餘數量延續 |
| `NEW_MARKET_CONTEXT` | observable market context 已改變 |
| `REDUNDANT_REPEAT` | rapid、same intent、same context、沒有 lifecycle/context 變化 |
| `UNKNOWN` | 現有 production observable 無法安全歸類 |

fresh soak 結果：

| Candidate | repeated pairs | raw same-evaluation | raw same-attempt | redundant repeated | redundant ratio |
|---|---:|---:|---:|---:|---:|
| V2 | 697 | 89.5360% | 87.2340% | 0 | 0.0000% |
| V4 | 620 | 89.5336% | 85.3994% | 0 | 0.0000% |

## 9. Redundant Attempt Analysis

V2 soak 的 697 個 repeated pairs 中，0 個為 `REDUNDANT_REPEAT`；V4 soak 的 620 個 repeated pairs 中，也為 0 個。10000 tick long run 同樣為 V2 `0/1063`、V4 `0/870`。

raw same-attempt ratio 仍保留為 V2 87.2340%、V4 85.3994%；它表示 fingerprint 連續出現的比例，不表示已證實為無效重複。這次 classification 將合法 continuation、partial execution continuation、requote 與 new market context 分開，避免以一個任意比例門檻取代 lifecycle 判斷。

## 10. Attempt Gap Distribution

compact 格式為 `n / mean / p50 / p75 / p90 / p95 / max / min`。

### 5000 tick soak

| Candidate | all repeated gap | valid gap | redundant gap |
|---|---|---|---|
| V2 | 697 / 8.27 / 1 / 2 / 18 / 49 / 347 / 1 | 同 all repeated | 0 / 0 / 0 / 0 / 0 / 0 / 0 / 0 |
| V4 | 620 / 11.29 / 1 / 2 / 23 / 49 / 615 / 1 | 同 all repeated | 0 / 0 / 0 / 0 / 0 / 0 / 0 / 0 |

### 10000 tick long

| Candidate | all/valid gap | redundant gap |
|---|---|---|
| V2 | 1063 / 9.17 / 1 / 2 / 22 / 49 / 725 / 1 | n=0 |
| V4 | 870 / 13.00 / 1 / 3 / 48 / 49 / 632 / 1 | n=0 |

因 redundant sample 為 0，沒有虛構 redundant-only gap percentile；該欄位保留為 canonical diagnostics 的空分布。

## 11. Execution Outcome Analysis

### 整體 execution rate

| Candidate | horizon | attempts/1000 | accepted/1000 | committed fills/1000 | rolling max 10 ticks | rolling max 20 ticks |
|---|---|---:|---:|---:|---:|---:|
| V2 | 5000 | 159.800 | 156.800 | 167.200 | 10 | 20 |
| V2 | 10000 | 129.000 | 127.200 | 141.900 | 10 | 20 |
| V4 | 5000 | 145.200 | 140.200 | 143.000 | 10 | 20 |
| V4 | 10000 | 108.700 | 105.800 | 115.200 | 10 | 20 |

### Repeated-pair outcome

以下 outcome 是 repeated pair 的 current attempt observed status；`accepted = repeated pairs - rejected`，不是把各 terminal category 再相加成另一個 order count。

| Candidate | repeated | accepted pair | rejected | cancelled | filled | partial | still pending |
|---|---:|---:|---:|---:|---:|---:|---:|
| V2 soak | 697 | 684 | 13 | 378 | 202 | 46 | 58 |
| V4 soak | 620 | 599 | 21 | 342 | 169 | 31 | 57 |
| V2 long | 1063 | 1047 | 16 | 557 | 337 | 71 | 82 |
| V4 long | 870 | 846 | 24 | 447 | 291 | 45 | 63 |

`filled` / `partial` 使用 committed fill volume 與 existing accepted-order trace 判斷；沒有把 submitted intent 當成成交。

## 12. Cadence-induced Cancellation Analysis

本階段的 cadence-induced cancellation 必須同時觀察到：accepted LIMIT order 尚未正常到期且沒有先成交、新的 tactical re-evaluation，以及 cancel 後一個 tick 內同一 Goal/同一 fingerprint/等價 intent 的重新提交。

| Candidate | horizon | cadence-induced cancellation | denominator（accepted LIMIT cancel） | ratio |
|---|---:|---:|---:|---:|
| V2 | 5000 | 0 | 467 | 0.0000% |
| V2 | 10000 | 0 | 727 | 0.0000% |
| V4 | 5000 | 0 | 426 | 0.0000% |
| V4 | 10000 | 0 | 596 | 0.0000% |

一般 LIMIT cancellation 仍然存在，例如 V2 soak `467/545 = 85.69%`、V4 soak `426/508 = 83.86%`；但本次沒有證據顯示是 cadence re-evaluation 造成的合法 order 被立即撤換。

## 13. Execution Health

V2 在 5000 tick 的 attempts/accepted/fills per 1000 為 `159.8/156.8/167.2`，10000 tick 降為 `129.0/127.2/141.9`；V4 為 `145.2/140.2/143.0` 與 `108.7/105.8/115.2`。兩者 rolling 10 tick 最大為 10、rolling 20 tick 最大為 20，沒有出現失控的單 tick burst。

V2 的 accepted order count 比 V4 高，但不能單獨解讀為策略品質；它必須與 re-entry、open order、Goal progress、risk 與 market regime 一起看。V2 的整體 execution health 可接受，V4 因 response tail 與 density 不穩而保留 review。

## 14. Open-order Health

compact lifetime 格式同樣為 `n / mean / p50 / p75 / p90 / p95 / max / min`。

| Candidate | horizon | open mean/p95/max | accepted-order lifetime | LIMIT cancel ratio |
|---|---|---:|---|---:|
| V2 | 5000 | 0.637 / 2 / 3 | 543 / 6.11 / 2 / 4 / 30 / 30 / 30 / 0 | 467/545 = 85.69% |
| V2 | 10000 | 0.549 / 2 / 3 | 848 / 6.78 / 3 / 6 / 30 / 30 / 30 / 0 | 727/848 = 85.73% |
| V4 | 5000 | 0.582 / 2 / 3 | 507 / 6.00 / 2 / 5 / 30 / 30 / 30 / 0 | 426/508 = 83.86% |
| V4 | 10000 | 0.476 / 2 / 3 | 699 / 7.14 / 3 / 7 / 30 / 30 / 30 / 0 | 596/699 = 85.26% |

open order max 為 3，lifetime max 為既有 30 tick order lifetime；沒有因 candidate cadence 形成 pending order unbounded growth。

## 15. Goal Health

Goal compact duration 格式為 `n / mean / p50 / p75 / p90 / p95 / max / min`；zero-progress 是 distinct Goal id 在本次 observation 中最高 settled progress 仍為 0 的 descriptive count，不是用來改寫 Goal lifecycle 的新 truth。

| Candidate | horizon | created/completed/aborted/failed | stall/dead/zero-progress | Goal duration |
|---|---|---|---:|---|
| V2 | 5000 | 39/21/17/0 | 0/0/10 | 39 / 127.46 / 48 / 281 / 351 / 415 / 647 / 2 |
| V2 | 10000 | 111/67/43/0 | 1/0/26 | 111 / 89.34 / 29 / 100 / 288 / 311 / 838 / 0 |
| V4 | 5000 | 35/24/10/0 | 1/0/4 | 35 / 142.03 / 48 / 232 / 336 / 523 / 984 / 0 |
| V4 | 10000 | 85/64/20/0 | 1/0/12 | 85 / 116.75 / 48 / 179 / 296 / 367 / 984 / 0 |

V2 soak 的 goal health 為 `GREEN`；V2 long 因一個 stall warning 為 `REVIEW`。V4 soak/long 均有一個 stall warning，且長 duration max 為 984，故維持 `REVIEW`。沒有 failed Goal 或 dead warning，沒有 1000 tick active no-progress hard failure。

## 16. Goal Progress

Goal progress 由 `KevinGoalCoordinator.onAfterSettlement()` 在市場完成本 tick settlement 後，重新讀取 Kevin 的 `AccountSnapshot`，再由 `GoalProgressEvaluator` 以 settled holdings 計算。

- `BUILD_POSITION` 使用 `currentSettledShares - baselineSettledShares`。
- `REDUCE_POSITION` 使用 `baselineSettledShares - currentSettledShares`。
- progress 不使用 frozen/reserved order quantity，不使用 accepted-but-unfilled intent，不使用未成交價格變動。
- 本次每 tick 檢查 progress arithmetic、remaining shares、completed flag，並確認 progress 增加必須有 Kevin settled transaction evidence；全部 PASS。

因此 candidate cadence 沒有把「掛單」冒充成 Goal progress，也沒有破壞 settled-only invariant。

## 17. Risk Health

| Candidate | horizon | risk pause | open pause | open >=1000 | fallback | defensive orders/fills | pause duration p50/p95/max | short oscillation | cooldown mismatch |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| V2 | 5000 | 39 | 0 | 0 | 0 | 616/347 | 32/240/240 | 3 | 2 |
| V2 | 10000 | 65 | 0 | 0 | 0 | 929/584 | 32/240/240 | 3 | 2 |
| V4 | 5000 | 33 | 0 | 0 | 0 | 520/279 | 20/240/240 | 2 | 2 |
| V4 | 10000 | 61 | 0 | 0 | 0 | 746/485 | 33/240/240 | 2 | 2 |

V2/V4 都有 bounded defensive maintenance evidence；沒有 fallback decision、open unresolved pause 或自動復原失控。risk health 被標為 `REVIEW` 的原因是 pause oscillation 的短 latency，而非 1489 regression 或 fallback loop。

## 18. Pause Oscillation

pause oscillation 定義為同一 Goal `PAUSED → ACTIVE → PAUSED`，並觀察 resume 到再次 pause 的 tick latency。`<=2 ticks` 計為 short oscillation，供 review 使用；不把它直接升格為 hard failure。

| Candidate | horizon | oscillation n/mean/p50/p75/p90/p95/max/min | short count |
|---|---|---|---:|
| V2 | 5000 | 19 / 48.84 / 19 / 51 / 138 / 271 / 271 / 1 | 3 |
| V2 | 10000 | 24 / 64.13 / 19 / 47 / 138 / 271 / 515 / 1 | 3 |
| V4 | 5000 | 14 / 80.79 / 46 / 55 / 249 / 483 / 483 / 1 | 2 |
| V4 | 10000 | 21 / 86.76 / 46 / 67 / 249 / 423 / 483 / 1 | 2 |

這表示 recovery hysteresis 已能避免大量 immediate repause，但仍存在少量 1–2 tick 的 oscillation；若要正式啟用，應在 rollout review 中持續追蹤，而不是在本階段偷偷調整 stable ticks 或 pause threshold。

## 19. 1489 Regression Guard

1489 guard 以 canonical `RiskPauseInterval` 檢查尚未 closed 的 pause interval；只有 open interval 且 duration >=1000 才構成 hard regression。

- V2/V4 所有 formal、5000 soak、10000 long：`openLongPause = 0`。
- 本次 observed pause duration max 為 240 ticks，符合 `RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS = 240` 的 bounded semantics。
- closed interval 的 duration 不會被誤判為仍 unresolved；harness 已改成只計算 open interval。

因此 1489 unresolved-pause regression guard：**PASS**。

## 20. Market Health

以下 market metrics 是 validation description，不是產品 PnL KPI。spread/depth 取自 source actionability trace；price range 取實際成交 price。

| Candidate | horizon | transactions | volume | price min..max / ending | avg spread / p95 | avg depth / p95 | max drawdown |
|---|---|---:|---:|---|---:|---:|---:|
| V2 | 5000 | 21,174 | 4,389,938 | 7.72..34.95 / 8.90 | 0.00114845 / 0.00610501 | 9,320.76 / 24,887 | 2.4245% |
| V2 | 10000 | 43,493 | 8,467,454 | 7.72..82.30 / 27.55 | 0.00167881 / 0.01162791 | 8,404.69 / 18,216 | 2.4245% |
| V4 | 5000 | 21,233 | 4,447,533 | 7.26..37.25 / 8.46 | 0.00085814 / 0.00436681 | 10,405.87 / 34,008 | 2.7317% |
| V4 | 10000 | 44,537 | 8,702,277 | 7.26..112.50 / 42.80 | 0.00147549 / 0.00842697 | 8,446.76 / 22,411 | 2.7317% |

每個 run 的 initial price 為 10.00；price 只有在正成交後變動，沒有由 diagnostics 或 strategy metadata 直接寫入。

## 21. Other Retail Health

other-Retail positive fills（非 Kevin、非 market order）為：

| Candidate | 5000 tick | 10000 tick |
|---|---:|---:|
| V2 | 1,691 | 3,048 |
| V4 | 1,696 | 3,361 |

`StockMarketModel` 的 candidate wiring 只在 retail index 3 / Kevin 分支使用 `KevinGoalCoordinator`；其他 Retail 沒有接收 V2/V4 profile，也沒有共用 Kevin 的 private Goal/Tactical/Risk state。這支持「其他 Retail 維持 legacy」的 gate 結論。

## 22. 10000-tick Stability

每 1000 ticks 記錄 source、WAIT、ALLOWED、attempts、settled fill volume、Goal/paused count、open order p95、market transactions 與 price；risk fallback 在所有 checkpoint 均為 0。

### V2 checkpoints

| tick | source / WAIT / ALLOWED | attempts / fill volume | goals / paused | open p95 | market tx / price |
|---:|---:|---:|---:|---:|---:|
| 1000 | 644 / 48 / 83 | 282 / 36,787 | 5 / 7 | 3 | 4,571 / 21.10 |
| 2000 | 1,404 / 115 / 97 | 439 / 60,081 | 12 / 14 | 2 | 9,450 / 9.54 |
| 3000 | 1,922 / 376 / 130 | 485 / 112,085 | 29 / 22 | 2 | 13,456 / 24.95 |
| 4000 | 2,650 / 483 / 149 | 545 / 133,413 | 38 / 34 | 2 | 17,197 / 11.55 |
| 5000 | 3,039 / 511 / 175 | 799 / 178,971 | 39 / 39 | 2 | 21,174 / 8.90 |
| 6000 | 3,505 / 617 / 206 | 842 / 199,123 | 49 / 43 | 2 | 23,967 / 25.10 |
| 7000 | 4,360 / 686 / 244 | 905 / 214,626 | 61 / 46 | 2 | 29,094 / 39.25 |
| 8000 | 5,005 / 804 / 271 | 1,091 / 255,586 | 74 / 52 | 2 | 33,344 / 39.25 |
| 9000 | 5,782 / 936 / 327 | 1,170 / 272,329 | 94 / 58 | 2 | 38,106 / 73.00 |
| 10000 | 6,571 / 1,055 / 350 | 1,290 / 296,420 | 111 / 65 | 2 | 43,493 / 27.55 |

### V4 checkpoints

| tick | source / WAIT / ALLOWED | attempts / fill volume | goals / paused | open p95 | market tx / price |
|---:|---:|---:|---:|---:|---:|
| 1000 | 633 / 22 / 82 | 281 / 36,126 | 7 / 7 | 3 | 4,568 / 21.90 |
| 2000 | 1,352 / 61 / 98 | 373 / 62,557 | 14 / 9 | 2 | 9,335 / 8.39 |
| 3000 | 1,781 / 193 / 124 | 416 / 152,790 | 27 / 20 | 2 | 13,237 / 15.70 |
| 4000 | 2,282 / 252 / 170 | 554 / 181,927 | 34 / 28 | 2 | 17,015 / 9.30 |
| 5000 | 2,637 / 260 / 197 | 726 / 201,385 | 35 / 33 | 2 | 21,233 / 8.46 |
| 6000 | 3,012 / 324 / 226 | 766 / 224,180 | 42 / 40 | 2 | 24,117 / 27.95 |
| 7000 | 3,769 / 397 / 245 | 807 / 240,368 | 56 / 46 | 2 | 29,231 / 40.75 |
| 8000 | 4,456 / 447 / 290 | 945 / 267,418 | 64 / 50 | 2 | 33,481 / 45.65 |
| 9000 | 5,124 / 545 / 318 | 991 / 280,322 | 80 / 55 | 2 | 38,896 / 101.50 |
| 10000 | 5,935 / 579 / 330 | 1,087 / 295,074 | 85 / 61 | 2 | 44,537 / 42.80 |

V2/V4 都能完整跑滿 10000 ticks，沒有 open fallback loop、open 1000-tick pause 或市場 price invalid。

## 23. Bounded State / Trace Growth

10000 tick final checkpoint 的 container size 如下；上限為 goal history 512、pause intervals 512、一般長跑 diagnostics trace 10000、accepted order trace 4096。

| Container | V2 final | V4 final | 上限 | 結果 |
|---|---:|---:|---:|---|
| Goal history | 432 | 348 | 512 | PASS |
| pause intervals | 65 | 61 | 512 | PASS |
| decision trace | 10,000 | 10,000 | 10,000 | PASS（等於 horizon，不是 overflow） |
| risk trace | 6,713 | 6,045 | 10,000 | PASS |
| actionability trace | 10,000 | 10,000 | 10,000 | PASS（等於 horizon） |
| cadence trace | 9,802 | 9,842 | 10,000 | PASS |
| re-entry trace | 10,000 | 10,000 | 10,000 | PASS（等於 horizon） |
| accepted-order trace | 848 | 699 | 4,096 | PASS |

trace cap 在 10000 ticks 已被 actionability/re-entry/decision 三個 per-tick trace 使用到上限；這是 validation horizon 的預期 bounded state，不宣稱任意長時間都不需要 retention policy。更長 horizon 應另行設計 rolling/cursor diagnostics，不在本階段擴張。

## 24. Trade Cooldown Lifecycle Observation

candidate mode 開啟時，`KevinGoalCoordinator` 將 source cooldown commit mode 切至 `EXTERNAL_EXECUTION_OUTCOME`；只有 ALLOWED proposal 的 accepted/rejected outcome 才更新 candidate cadence state。WAIT/HOLD 不提交一般 trade cooldown。accepted order trace 記錄 order id、accepted/terminal tick、source suggested cooldown 與 fallback cooldown，供 validation 使用。

本次 fresh trace：

| Candidate | horizon | source cooldown > order lifetime | accepted LIMIT denominator | fallback cooldown | cooldown risk |
|---|---:|---:|---:|---:|---|
| V2 | 5000 | 2 | 545 | 0 | LOW（0.37%） |
| V2 | 10000 | 2 | 848 | 0 | LOW（0.24%） |
| V4 | 5000 | 2 | 508 | 0 | LOW（0.39%） |
| V4 | 10000 | 2 | 699 | 0 | LOW（0.29%） |

這不是零風險：mismatch 應在 activation review 追蹤，但沒有達到本 harness 的 medium/high classification，也沒有觀察到 fallback cooldown。歷史 Phase2B.3.2C 的 source/order timing concern 不被本次 fresh run 靜默覆蓋；本報告把它保留為 remaining risk。

### ExecutionUrgency / ExecutionStyle

這兩個 enum 不是 diagnostics-only decoration：

- `SmartOrderPlanner.classifyUrgency()` 依 confidence、supporting flow、Goal remaining gap 與 aggressive opportunity 產生 `DEFERRED/NORMAL/URGENT`。
- `classifyStyle()` 依 spread、relative volatility、order type、urgency 與 liquidity 產生 `PASSIVE/NORMAL/AGGRESSIVE`。
- `GoalAwareRetailExecutionStrategy.applyExecutionSemantics()` 會把 PASSIVE 轉為既有 LIMIT + 被動 offset，把 liquidity 足夠的 AGGRESSIVE 轉為既有 MARKET；risk path 使用 `EMERGENCY + DEFENSIVE`，並仍透過既有 `OrderIntent` adapter/account gateway。
- 因此 urgency/style 會實際影響 order type、price placement 與 defensive semantics，不是只供 UI 或報表顯示。

## 25. Rollback Safety

rollback test 結果：

```text
candidateToPhase2B2=PASS
phase2B2ToCompatibility=PASS
compatibilityToLegacy=PASS
defaultChange=NO
```

三種模式仍可使用：

1. `LEGACY`：既有 Retail path。
2. `PHASE2B_COMPATIBILITY`：保留 Goal compatibility / legacy adapter path。
3. `PHASE2B2_GOAL_AWARE`：`Goal + TacticalAssessment + RiskRecoveryPolicy → GoalAwareRetailExecutionStrategy → ExecutionProposal → OrderIntent`。

`GoalDirectionCompatibility` class 仍可 load，供 compatibility mode 保留；它沒有被拿來當 Phase2B.2 新 normal-decision engine。沒有刪除 legacy 或 Phase2B path，也沒有把 default 改成 candidate。

## 26. V2 Gate Result

V2：**CONDITIONAL_PASS**。

通過項目：5000/10000 tick response p50/p95 為 17/38、15/39；source density 60.78%、65.71%；deterministic transaction/state/Goal lifecycle PASS；hard invariants、WAIT/HOLD、OrderBook/account/price/identity PASS；same-fingerprint redundant 為 0/697 soak、0/1063 long；cadence-induced cancellation 為 0/467 soak、0/727 long；1489 guard、bounded state、no fallback loop PASS。

保留條件：formal p95 max 44、cross-seed 仍為 `REGIME_SENSITIVE_ACCEPTABLE`；5000/10000 fresh trace 各有 2 個 cooldown mismatch，並有 3 個 short pause oscillation。故不可在本 phase 自動升格為 default。

## 27. V4 Gate Result

V4：**REVIEW**。

hard invariants、determinism、WAIT/HOLD、same-fingerprint redundant=0、cadence-induced cancellation=0、1489 guard 與 bounded state 均 PASS；但 soak/long p95 為 45/44、soak density 52.74%、formal 最低 density 54.2667%，cross-seed 為 `REGIME_SENSITIVE_HIGH_RISK`，且 soak/long Goal health 均 REVIEW。

因此 V4 保留為 fallback evidence，不能作為本次 activation candidate。

## 28. Preferred Candidate

preferred candidate：**V2**。

選擇依據是 V2 在長跑 response、density、execution health、open-order health 與 redundant/cadence cancellation 指標整體優於 V4；V2 仍有 regime sensitivity，所以「preferred」只表示候選優先序，不表示已經成為產品 default。

## 29. Remaining Risks

- V2 formal cross-seed p50/p95 尚未完全落入 strict product band，response 對 regime 仍敏感。
- V2/V4 均有少量 1–2 tick resume→repause oscillation。
- V2/V4 fresh trace 各有 2 筆 source cooldown 長於 order lifetime 的 mismatch；目前為低比例，但需要 rollout 期間持續監控。
- zero-progress descriptive count 仍存在；V2 long/V4 long 各有一個 stall warning，沒有 dead/failed Goal，但尚不能宣稱 Goal health 完全穩健。
- raw same-fingerprint ratio 偏高，即使本次 production-observable classifier 沒有判出 redundant repeat，仍需保留 raw ratio 供後續產品審閱。
- B0/V6 是歷史 control，本次沒有重新執行 4×1500/5000 fresh control。
- 完整 `mvn -q test` 的 Phase2B.3.2 support/reproduction guard 目前未通過：V6 seed42 actionability hash 由歷史 `05cda0f20a54218c` 變為目前 `33d5f7399efb2379`；V6 seed42 source evaluation 由歷史 1053 變為目前 880；candidate 987654×5000 completed WAIT episodes 由歷史 11 變為目前 9。這是 control evidence drift，尚未在本階段改寫歷史期待值。
- 10000 tick per-tick trace 已達 cap；更長時間的 bounded retention 尚未在本階段設計。
- PnL、ending asset、market price range 只作 descriptive evidence，不可直接作 activation KPI。

## 30. Activation Decision

activation readiness：**CONDITIONAL**。

本階段不做以下動作：不改 `StockMarketModel` default `LEGACY`；不自動把 V2 寫入正式啟用設定；不自動 fallback 到 V4/V6；不自動 resume/reverse Goal；不開始 Phase2C。

可交付給產品與遊戲企劃的決策是：V2 可以進入下一個明確核准的 activation review / controlled rollout；若產品不接受 regime-sensitive conditional 結果，應先處理 remaining risks，再重新 gate。

進入該 review 前，工程 owner 必須先完成 Phase2B.3.2D historical control drift reconciliation，確認是歷史 fixture 過時、測試 harness 定義漂移，或 production path 的非預期差異；本階段不以更新 golden 值來掩蓋此風險。

## 31. Default Status

default status：**`LEGACY`**。

本次 final-gate 測試會在每個 fresh model 內明確 opt-in `PHASE2B2_GOAL_AWARE` 與 candidate profile 來驗證；每個 fresh run 的 `defaultMode` assertion 仍是 `LEGACY` 且通過。完整 Maven suite 的 control drift failure 不改變正式 default。

## 32. Recommended Next Phase

建議下一步為「Phase2B.3.2D historical control drift reconciliation，完成後再進入產品明確核准的 V2 activation review / controlled rollout」。後續沿用本報告的 canonical pause、same-fingerprint、cooldown lifecycle 與 10000-tick checkpoint diagnostics，並先確認是否接受 `REGIME_SENSITIVE_ACCEPTABLE` 與 conditional activation。

本次不是兩個 candidate 都 fail，因此不自動啟動 Phase2B.3.2E；只有在後續 activation review 將 V2 與 V4 都判定 fail 時，才建議另立 Phase2B.3.2E 進行 actionability/cooldown policy design。Phase2B.3.2E 本次未實作。

## 33. Phase2C (NOT STARTED)

**NOT STARTED**。

本階段沒有開始其他 named actor、Belief、Memory、Relationship，也沒有建立新的 Trader、Account、Portfolio 或 shared state。

## Final A–AC Checklist

| 項目 | 結果 |
|---|---|
| A. final verdict | `CONDITIONAL_PASS` |
| B. V2 gate | `CONDITIONAL_PASS` |
| C. V4 gate | `REVIEW` |
| D. preferred V2/V4/NONE | `V2` |
| E. V2 re-entry p50/p95 | soak `17/38`；long `15/39` |
| F. V4 re-entry p50/p95 | soak `17/45`；long `18/44` |
| G. V2 source density | soak `60.7800%`；long `65.7100%` |
| H. V4 source density | soak `52.7400%`；long `59.3500%` |
| I. V2 raw same-fingerprint ratio | same-eval `89.5360%`；same-attempt `87.2340%` |
| J. V2 redundant repetition ratio | `0/697 = 0.0000%` soak；long `0/1063` |
| K. V4 raw same-fingerprint ratio | same-eval `89.5336%`；same-attempt `85.3994%` |
| L. V4 redundant repetition ratio | `0/620 = 0.0000%` soak；long `0/870` |
| M. cadence-induced cancellation | V2 `0/467` soak、`0/727` long；V4 `0/426` soak、`0/596` long |
| N. Goal health | V2 soak GREEN / long REVIEW；V4 soak REVIEW / long REVIEW |
| O. Risk health | V2/V4 no open pause/fallback；both REVIEW due short oscillation |
| P. cross-seed robustness | V2 `REGIME_SENSITIVE_ACCEPTABLE`；V4 `REGIME_SENSITIVE_HIGH_RISK` |
| Q. 10000 stability | V2 PASS；V4 PASS（health classification 仍 REVIEW） |
| R. long pause regression | PASS；open >=1000 pause `0` |
| S. bounded state growth | PASS；all checkpoint caps within limits |
| T. market health | PASS；positive transactions/volume，price 只由成交改變 |
| U. cooldown lifecycle risk | LOW classification；2 mismatch per candidate remain as risk |
| V. rollback safety | PASS；candidate→Phase2B2→compatibility→legacy |
| W. determinism | PASS；transaction/state/lifecycle/ending all match |
| X. hard invariants | PASS |
| Y. Maven test | targeted gate `1/0/0/0` PASS；full `mvn -q test` `305/2/0/2` FAIL（兩個歷史 control guard） |
| Z. activation ready | `CONDITIONAL` |
| AA. default | `LEGACY` |
| AB. recommended next phase | explicit V2 activation review / controlled rollout；不自動執行 |
| AC. Phase2C | `NOT_STARTED` |

## Git Diff Summary

本階段直接新增／修改的檔案：

- `StockMainAction/src/test/java/StockMainAction/model/KevinGoalAwareFinalActivationGateTest.java`：新增 Kevin-only final activation gate、determinism matrix、same-fingerprint classifier、cadence cancellation detector、risk/Goal/open-order/market/checkpoint evidence；沒有 production behavior change。
- `docs/implementation/phase-2b33-kevin-final-activation-gate-report.md`：本報告。

本階段驗證結果另記錄：`mvn -q -DskipTests compile` PASS、targeted final gate PASS、`git diff --check` exit 0；完整 Maven suite 的兩個既有 Phase2B.3.2 control guard 沒有在本階段改寫。

分支上其他 Migration Plan 變更（Phase 1A 至 Phase 2B.3.2D）均保留，沒有在本階段 revert、清理或改寫。正式 production default、legacy path、compatibility path 與既有 matching/account truth 均未被本報告改動。
