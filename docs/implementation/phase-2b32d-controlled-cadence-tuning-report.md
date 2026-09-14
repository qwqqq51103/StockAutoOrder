# Phase 2B.3.2D — Kevin Controlled Cadence Tuning & Re-validation Implementation Report

日期：2026-09-11  
目前分支：`codex/phase2b2-goal-aware-tactical-strategy`  
適用範圍：`actor.kevin`、`PHASE2B2_GOAL_AWARE`、controlled cadence tuning  
文件性質：Phase2B.3.2D implementation correctness / controlled re-validation  
預設模式：`LEGACY`

本報告只記錄 Phase2B.3.2D 的 controlled cadence tuning 與 re-validation。它不是 Final Activation Gate，也沒有開始 Phase2C。五個變體都使用 fresh `StockMarketModel`，共用同一個 `KevinCadencePolicy` 實作；本階段唯一可調行為參數是 tactical re-check interval。

## 1. Executive Result

Phase2B.3.2D implementation correctness 結果為 **PASS**。

- V6 與 Phase2B.3.2C 的 current candidate reproduction：**PASS**。
- B0、V6、V4、V3、V2 的 4×1500 formal runs、987654×5000 soak、seed42 double replay：**PASS**。
- WAIT/HOLD、per-tick source cap、OrderBook、account/cash/inventory、price、settled Goal progress、RiskPauseInterval 與 1489 unresolved-pause guard：**PASS**。
- Product recommendation：**V2 為下一階段正式 activation validation 的 preferred candidate；V4 為 fallback candidate**。
- 目前不宣告任何 candidate 已通過 Final Activation Gate；不改預設，維持 `LEGACY`。

987654×5000 的核心結果如下：

| 變體 | re-entry p50/p95/max | first compatible p50/p95/max | source density | same fingerprint / attempt | orders / accepted / fills per 1000 |
|---|---:|---:|---:|---:|---:|
| B0 | 12 / 39 / 39 | 16 / 46 / 47 | 97.04% | 65.51% | 179.2 / 176.0 / 201.0 |
| V6 | 30 / 42 / 42 | 36 / 49 / 50 | 56.18% | 76.02% | 166.8 / 161.8 / 184.6 |
| V4 | 16 / 40 / 40 | 36 / 48 / 51 | 55.02% | 80.77% | 183.0 / 178.0 / 199.0 |
| V3 | 9 / 42 / 46 | 21 / 50 / 51 | 56.90% | 77.49% | 176.8 / 172.0 / 194.8 |
| V2 | 12 / 40 / 45 | 16 / 48 / 49 | 63.08% | 80.02% | 191.2 / 186.0 / 197.4 |

主要判斷是：V2 同時落在提議的 re-entry 與 source-density product bands，但 same-signal attempt repetition 仍為 `REVIEW`，且 formal cross-seed tail 不穩定。因此 V2 只適合帶入下一階段 activation validation，不適合在本階段直接升格為預設或宣告正式啟用。

本階段直接新增／修改的 class：

- `KevinCadenceProfile`：新增受控 interval factory；`experimentalCandidate()` 仍固定產生 6/3/3，`experimentalCandidate(int)` 只改 tactical re-check interval，trade cooldown 與 rejection backoff 固定為 3/3。
- `KevinControlledCadenceTuningTest`：新增五變體 fresh-model harness、V6 reproduction guard、35 次 support execution、metrics、deterministic fingerprint、hard invariant guard；並修正 canonical WAIT Pareto 必須包含未完成 episode，以及 same-direction continuity 不應單獨被判成 spam 的評級口徑。

本階段未複製或重寫 `KevinCadencePolicy`、`GoalAwareRetailExecutionStrategy`、`RiskRecoveryPolicy` 或 `SmartOrderPlanner`。這些既有 production path 由 harness 直接驗證。

## 2. Scope / Frozen Parameters

### Scope

- 只處理 Kevin：`actor.kevin`。
- 只處理 `PHASE2B2_GOAL_AWARE` 且由 cadence profile 明確 opt-in 的 path。
- 比較 B0、V6、V4、V3、V2。
- 每一個 seed×variant 使用新的 model，不在同一 model 上重設或循環變更 profile。
- 保留 Phase2B.3.2C 的 canonical WAIT episode 與 timestamp definitions。
- 建立 Phase2B.3.2E 可用的 diagnostics trace，但不實作 material-change-aware re-check。

### Frozen

- trade cooldown fallback：3 ticks。
- rejection backoff：3 ticks。
- source suggested cooldown 的生成與 ownership。
- accepted-order cooldown commit semantics。
- `RiskRecoveryPolicy`、stable recovery ticks、max pause。
- confidence、event、tactical threshold 與 factors。
- Goal target exposure、Goal lifecycle、open-order limit/lifetime。
- urgency/style/spread/volatility/liquidity thresholds。
- 不測試 1 tick。
- 不建立 cooldown cap、early release、固定 fallback=3 的 source rewrite。

以下項目均未在本階段修改：source suggested cooldown、Goal target、Risk policy、其他 Retail、正式 UI 與三種 rollback mode。

### Information boundary

Goal、TacticalAssessment、RiskRecovery、cadence deadline、fingerprint 與 canonical pause state 只存在於 model/coordinator/diagnostics/test boundary。它們沒有新增正式 UI 欄位，也沒有被投影到正式 actor data；本報告使用的 trace 是 validation evidence，不是新的 user-facing domain truth。

## 3. Variant Definitions

所有 candidate variant 都呼叫同一個 `KevinCadenceProfile.experimentalCandidate(interval)`，因此 trade cooldown/rejection backoff 都是 3/3；B0 使用 `KevinCadenceProfile.disabled()`。

| Variant | cadence | tactical re-check | trade cooldown fallback | rejection backoff | 適用範圍 |
|---|---|---:|---:|---:|---|
| B0 | OFF baseline | source/legacy cadence | legacy/off | legacy/off | `PHASE2B2_GOAL_AWARE` cadence OFF |
| V6 | current candidate control | 6 ticks | 3 | 3 | Kevin goal-aware candidate |
| V4 | controlled candidate | 4 ticks | 3 | 3 | Kevin goal-aware candidate |
| V3 | controlled candidate | 3 ticks | 3 | 3 | Kevin goal-aware candidate |
| V2 | controlled candidate | 2 ticks | 3 | 3 | Kevin goal-aware candidate |

沒有新增 `KevinCadenceMode2/3/4`，也沒有複製 policy。interval 是同一 policy 的 profile input，而不是四套 cadence implementation。

## 4. V6 Reproduction

V6 先以 seed42×1500 作 hard reproduction guard。結果：

```text
result=PASS
trace=05cda0f20a54218c
state=277d5c34fca33bdb
sourceEvaluations=1053
```

這三個值與 Phase2B.3.2C current candidate 完全一致。V6 不只重現 interval 數字，也重現 actionability trace、market/account state sequence 與 source evaluation count；因此後續 V4/V3/V2 比較是在同一個 V6 control 上進行。

seed42 deterministic fingerprints：

| Variant | actionability trace | market/account state | cadence/risk diagnostics | transaction fingerprint |
|---|---|---|---|---|
| B0 | `594f109fb54e552f` | `16a44e2892f6de2f` | `e2032856dcf31651` | `1b82e5ef3472ca2e` |
| V6 | `05cda0f20a54218c` | `277d5c34fca33bdb` | `99da01d35fff4ffd` | `38794192fcd055cf` |
| V4 | `36734fb15834597d` | `61dc8b9391d37f66` | `1c139127e971e4c1` | `a6500f311c11e588` |
| V3 | `12c27ecfdc2b285e` | `ac28b10ed9fd1323` | `2b3dc3ffdd402cb5` | `a6d0733f6145e0cc` |
| V2 | `10e006dfd1ba0ee0` | `d7299fd7dc134c8f` | `c35faf089888e4ff` | `3b181ec52b7d6791` |

## 5. Experiment Matrix

### Primary matrix

每一個 variant 執行：

- seed `42`、`1001`、`20260911`、`987654` × 1500 ticks。
- seed `987654` × 5000 ticks soak。

因此 primary evidence 是 `5 × (4×1500 + 1×5000)`，即 25 個 fresh-model runs。每一個 variant 的 seed42 再執行兩次 replay，另外得到 10 個 determinism runs；本次 harness 總計 35 次 support execution。

### Formal 4×1500 summary

下表的 p50/p95 是四個 seed 各自的 per-run re-entry distribution；density 是該 run 的 source evaluation / all ticks。

| Variant | seed42 p50/p95, density | seed1001 p50/p95, density | seed20260911 p50/p95, density | seed987654 p50/p95, density |
|---|---:|---:|---:|---:|
| B0 | 15 / 35, 97.2667% | 9 / 24, 97.4000% | 7 / 30, 97.8667% | 12 / 39, 95.4000% |
| V6 | 6 / 35, 70.2000% | 12 / 42, 55.5333% | 36 / 42, 56.2000% | 9 / 36, 61.6000% |
| V4 | 4 / 8, 74.6000% | 8 / 36, 57.2000% | 5 / 36, 54.7333% | 37 / 40, 67.0000% |
| V3 | 7 / 28, 71.3333% | 6 / 46, 55.5333% | 10 / 36, 62.7333% | 9 / 46, 64.1333% |
| V2 | 10 / 25, 74.2000% | 10 / 42, 63.0000% | 16 / 39, 65.6667% | 10 / 40, 72.6667% |

## 6. Determinism

每個 variant 的 seed42×1500 都執行兩次，並比較：

- transaction fingerprint：tick、buyer/seller、成交價、量、market/order type、buyer initiation。
- market/account state sequence。
- Goal/actionability trace。
- cadence、risk、re-entry attribution、pause trace。
- ending state。

五個 variant 全部 deterministic replay **PASS**。V6 也額外通過 2B.3.2C reproduction guard。測試未新增 architecture 或 diagnostics Random draw；fingerprint 使用 deterministic hash，沒有把 UUID、order id 或 wall-clock timestamp 放入比較鍵。

## 7. Hard Invariants

support harness 每 tick 與 run boundary 驗證以下 invariants，結果全部 **PASS**：

- `OrderBook` 是唯一 matching engine。
- `UserAccount` / `AccountLedger` 是唯一 writable accounting truth。
- Price 只有在實際成交後才改變。
- `actor.kevin` stable identity 不變。
- 沒有第二個 Trader、Account 或 Portfolio。
- Goal progress 只使用 settled holdings / settled transaction evidence。
- WAIT proposal 必須是 zero intent，不建立 hidden order，不消耗 full trade cooldown。
- 每 tick Kevin 最多一個 strategy/actionability cycle。
- source evaluation 每 tick 最多一次。
- Risk pause 使用 canonical `RiskPauseInterval`，不可由 cadence 偽造或提前 resume。
- 1489 regression guard：沒有任何約 1489 ticks 的 unresolved pause。
- 其他 Retail 維持 legacy；沒有因 Kevin cadence 新增 shared random draw。
- private Goal / Tactical / Risk / cadence state 沒有投影到正式 UI。

## 8. Re-entry p50/p95

### 987654×5000 soak

`re-entry` 定義為 canonical WAIT episode 起點後，第一個正常 Goal ACTIVE 且 `ExecutionProposal.ALLOWED` 的 tick distance。只統計已完成正常 re-entry 的 episode；未完成 episode 仍會納入 canonical WAIT timeline 的 Pareto。

| Variant | n | mean | p50 | p75 | p90 | p95 | max | min |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| B0 | 21 | 17.52 | 12 | 24 | 33 | 39 | 39 | 5 |
| V6 | 11 | 25.45 | 30 | 36 | 36 | 42 | 42 | 9 |
| V4 | 15 | 20.07 | 16 | 37 | 40 | 40 | 40 | 4 |
| V3 | 20 | 14.40 | 9 | 21 | 34 | 42 | 46 | 3 |
| V2 | 26 | 17.04 | 12 | 29 | 35 | 40 | 45 | 2 |

V6 的 p50/p95 為 30/42，與 2B.3.2C 一致。V4 將 p50 拉回 16；V2 進一步達到 12/40；V3 的 p50 最快但只有 9，落在 product p50 band 以下，代表可能過於頻繁重入或 sample path 偏 twitchy，不能只因較快就選它。

## 9. First Source Evaluation

WAIT episode 起點後第一次實際 source evaluation 的 soak 分布：

| Variant | n | mean | p50 | p75 | p90 | p95 | max | min |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| B0 | 38 | 1.00 | 1 | 1 | 1 | 1 | 1 | 1 |
| V6 | 36 | 6.00 | 6 | 6 | 6 | 6 | 6 | 6 |
| V4 | 40 | 4.00 | 4 | 4 | 4 | 4 | 4 | 4 |
| V3 | 51 | 3.00 | 3 | 3 | 3 | 3 | 3 | 3 |
| V2 | 47 | 2.00 | 2 | 2 | 2 | 2 | 2 | 2 |

這證明 interval 調整確實改變 source re-check latency，不是只把無效 source call 改寫成另一種 diagnostics。source evaluation 在 due tick 發生，沒有 extra-after-due delay；但 first compatible 並不與 first source 同步改善，見下一節。

## 10. First Compatible Tactical

第一次同時滿足「source 已 evaluation、tactical actionable、方向符合 Goal」的 soak 分布：

| Variant | n | mean | p50 | p75 | p90 | p95 | max | min |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| B0 | 27 | 21.85 | 16 | 33 | 40 | 46 | 47 | 5 |
| V6 | 20 | 35.55 | 36 | 48 | 49 | 49 | 50 | 9 |
| V4 | 22 | 28.36 | 36 | 44 | 48 | 48 | 51 | 4 |
| V3 | 32 | 27.25 | 21 | 48 | 49 | 50 | 51 | 3 |
| V2 | 34 | 23.91 | 16 | 40 | 48 | 48 | 49 | 2 |

結論不是「interval 越短就一定 first-compatible 越快」：V4 的 first-compatible p50 仍是 36，V3 p50 21，V2 p50 16。source cadence 只移除等待 source evaluation 的一部分；`NO_COMPATIBLE_SIGNAL_DELAY`、event suppression、risk boundary 與 source hold 仍然是獨立因素。

## 11. Re-entry Horizon 1/3/5/10/20

987654×5000 完成正常 WAIT episode 的 horizon 結果：

| Variant | completed / total WAIT | ≤1 | ≤3 | ≤5 | ≤10 | ≤20 |
|---|---:|---:|---:|---:|---:|---:|
| B0 | 21 / 39 | 0/21 | 0/21 | 1/21 | 5/21 | 15/21 = 71.43% |
| V6 | 11 / 37 | 0/11 | 0/11 | 0/11 | 1/11 | 4/11 = 36.36% |
| V4 | 15 / 40 | 0/15 | 0/15 | 3/15 | 7/15 | 8/15 = 53.33% |
| V3 | 20 / 51 | 0/20 | 5/20 | 5/20 | 11/20 | 14/20 = 70.00% |
| V2 | 26 / 48 | 0/26 | 2/26 | 2/26 | 11/26 | 17/26 = 65.38% |

V2 比 V6 明顯改善，但仍略低於 B0 的 ≤20 ratio。V3 的 ≤20 ratio 接近 B0，卻同時有 p50=9 的過快樣本與 same-signal REVIEW，因此不能直接視為較佳產品體驗。

## 12. Source Evaluation Density

每個 run 的 `sourceEvaluations / sourceEligibleTicks` 都是 100%，表示通過 eligibility 後沒有漏呼叫 source；差異來自 pre-source cadence gate。

### 987654×5000

| Variant | source evaluations | eligible ticks | density over all ticks | density over eligible | evaluations / 1000 |
|---|---:|---:|---:|---:|---:|
| B0 | 4852 | 4852 | 97.0400% | 100.0000% | 970.4 |
| V6 | 2809 | 2809 | 56.1800% | 100.0000% | 561.8 |
| V4 | 2751 | 2751 | 55.0200% | 100.0000% | 550.2 |
| V3 | 2845 | 2845 | 56.9000% | 100.0000% | 569.0 |
| V2 | 3154 | 3154 | 63.0800% | 100.0000% | 630.8 |

產品提議 band 為 60–75%：V2 在 band 內；V6/V4/V3 低於 band。額外 review flags 為 density >90% 或 <55%：B0 因 >90% 需 review；V4 soak 55.02% 尚未低於 55%，但 formal seed20260911 為 54.7333%，因此 formal stability 仍需 review。

## 13. Attribution Pareto

Pareto 使用完整 canonical WAIT timeline：包含已完成 re-entry，也包含在 run boundary 前尚未 re-enter 的 episode；完成 episode 在第一個正常 ALLOWED tick 截止。這修正了第一輪 harness 只統計 completed episode 的口徑缺口。

| Variant | total timeline ticks | primary cause Pareto |
|---|---:|---|
| B0 | 975 | `LEGACY_SOURCE_COOLDOWN_DELAY` 699（71.69%）；`NO_COMPATIBLE_SIGNAL_DELAY` 203（20.82%）；`EVENT_SUPPRESSION_DELAY` 30（3.08%）；`RISK_DELAY` 25（2.56%）；`SOURCE_HOLD_DELAY` 18（1.85%） |
| V6 | 1148 | `TACTICAL_RECHECK_DELAY` 850（74.13%）；`NO_COMPATIBLE_SIGNAL_DELAY` 171（14.89%）；`EVENT_SUPPRESSION_DELAY` 72（6.27%）；`SOURCE_HOLD_DELAY` 29（2.53%）；`RISK_DELAY` 26（2.27%） |
| V4 | 1175 | `TACTICAL_RECHECK_DELAY` 747（63.57%）；`NO_COMPATIBLE_SIGNAL_DELAY` 249（21.19%）；`EVENT_SUPPRESSION_DELAY` 116（9.87%）；`RISK_DELAY` 32（2.72%）；`SOURCE_HOLD_DELAY` 31（2.64%） |
| V3 | 1408 | `TACTICAL_RECHECK_DELAY` 808（57.39%）；`NO_COMPATIBLE_SIGNAL_DELAY` 404（28.69%）；`EVENT_SUPPRESSION_DELAY` 139（9.87%）；`RISK_DELAY` 44（3.13%）；`SOURCE_HOLD_DELAY` 13（0.92%） |
| V2 | 1323 | `NO_COMPATIBLE_SIGNAL_DELAY` 547（41.35%）；`TACTICAL_RECHECK_DELAY` 546（41.27%）；`EVENT_SUPPRESSION_DELAY` 130（9.83%）；`SOURCE_HOLD_DELAY` 69（5.22%）；`RISK_DELAY` 31（2.34%） |

縮短 interval 確實降低 `TACTICAL_RECHECK_DELAY` 的單次等待，但 V2 顯示另一個邊界：當 re-check 足夠密集後，`NO_COMPATIBLE_SIGNAL_DELAY` 成為同等主因。這表示再縮短 interval 不會自動解決 Goal-aware re-entry 的全部 latency。

## 14. Same-signal Metrics

same-signal fingerprint 是 bounded diagnostics，不是 execution truth。soak metrics：

| Variant | same fingerprint evaluations | source evaluations | eval ratio | same fingerprint repeated attempts | attempts | attempt ratio | same direction repeated attempts | direction ratio | rating |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| B0 | 3349 | 4852 | 69.02% | 587 | 896 | 65.51% | 849 | 896 | GREEN |
| V6 | 1914 | 2809 | 68.14% | 634 | 834 | 76.02% | 799 | 834 | REVIEW |
| V4 | 1808 | 2751 | 65.72% | 739 | 915 | 80.77% | 876 | 915 | REVIEW |
| V3 | 1900 | 2845 | 66.78% | 685 | 884 | 77.49% | 845 | 884 | REVIEW |
| V2 | 1999 | 3154 | 63.38% | 765 | 956 | 80.02% | 917 | 956 | REVIEW |

評級只使用 repeated tactical fingerprint among actual intent attempts：≤70% GREEN、>70% REVIEW、>85% HIGH_RISK。`sameDirectionRepeatedAttempts` 約 0.93–0.96 是 Kevin directional strategy 的預期方向連續性，不單獨視為 spam。

## 15. Source Evaluation Load

| Variant | source evaluations / 1000 | max consecutive source-evaluation ticks | minimum gap after WAIT |
|---|---:|---:|---:|
| B0 | 970.4 | 766 | 1 |
| V6 | 561.8 | 245 | 6 |
| V4 | 550.2 | 246 | 4 |
| V3 | 569.0 | 247 | 3 |
| V2 | 630.8 | 245 | 2 |

V6/V4/V3/V2 的 max consecutive source evaluation 已由 production cadence trace 直接觀察；沒有一個 tick 內重複 source evaluation。B0 的長 consecutive segment 是 cadence OFF baseline 的預期行為，不是 candidate regression。

## 16. Orders / Accepted / Fills per 1000 ticks

`attempts` 代表 submitted execution attempts；`accepted` 代表既有 execution pipeline 接受；`fills` 代表實際成交。soak 結果：

| Variant | attempts | accepted | fills | attempts/1000 | accepted/1000 | fills/1000 |
|---|---:|---:|---:|---:|---:|---:|
| B0 | 896 | 880 | 1005 | 179.2 | 176.0 | 201.0 |
| V6 | 834 | 809 | 923 | 166.8 | 161.8 | 184.6 |
| V4 | 915 | 890 | 995 | 183.0 | 178.0 | 199.0 |
| V3 | 884 | 860 | 974 | 176.8 | 172.0 | 194.8 |
| V2 | 956 | 930 | 987 | 191.2 | 186.0 | 197.4 |

V2 的 order activity 最高，但相較 B0 的 accepted/1000 只增加約 5.68%，re-entry p50 相同而 p95 略高（40 vs 39）；因此「更多 order」不能直接解讀為 responsiveness 改善。

## 17. Rolling Burst

| Variant | rolling-10 max attempts | rolling-10 max accepted | rolling-20 max attempts | rolling-20 max accepted |
|---|---:|---:|---:|---:|
| B0 | 10 | 10 | 18 | 18 |
| V6 | 10 | 10 | 20 | 20 |
| V4 | 10 | 10 | 20 | 20 |
| V3 | 10 | 10 | 20 | 20 |
| V2 | 10 | 10 | 20 | 20 |

所有變體 rolling-10 都未超過 10，沒有觀察到新的 10-tick order burst。candidate 的 rolling-20 上限為 20，較 B0 的 18 高兩筆，列為負載觀察而非 hard failure。

## 18. Open-order Health

| Variant | average open orders | p95 | max | open-order limit | max pending lifetime |
|---|---:|---:|---:|---:|---:|
| B0 | 0.6418 | 2 | 3 | 1 | 30 |
| V6 | 0.5664 | 2 | 3 | 1 | 30 |
| V4 | 0.6458 | 2 | 3 | 1 | 30 |
| V3 | 0.6114 | 2 | 3 | 2 | 30 |
| V2 | 0.6060 | 2 | 3 | 2 | 30 |

各 variant 都保持 bounded open-order count；沒有 invalid order 或超出 policy lifetime 的未受控 pending order。

## 19. Cancellation Churn

| Variant | accepted LIMIT | cancelled | cancel ratio | pending lifetime mean/p50/p75/p90/p95/max | max open LIMIT |
|---|---:|---:|---:|---:|---:|
| B0 | 606 | 549 | 90.59% | 5.50 / 2 / 4 / 21 / 30 / 30 | 1 |
| V6 | 572 | 516 | 90.21% | 5.13 / 2 / 4 / 10 / 30 / 30 | 1 |
| V4 | 625 | 536 | 85.76% | 5.39 / 2 / 4 / 18 / 30 / 30 | 1 |
| V3 | 542 | 471 | 86.90% | 5.84 / 2 / 5 / 28 / 30 / 30 | 2 |
| V2 | 667 | 585 | 87.71% | 4.71 / 2 / 4 / 10 / 30 / 30 | 2 |

V2 的 cancellation ratio 低於 B0/V6，但因 accepted LIMIT 數量較高，absolute cancellation 為 585；V3 的 pending p90=28 較高。此處沒有把正常 order lifecycle cancellation 誤認成 tactical spam，但會列為 activation gate 的 execution-cost observation。

## 20. Goal Health

| Variant | created / completed / aborted / failed | paused / resumed | duration p50/p75/p90/p95/max | max no-progress | stall | churn | B→R / R→B | zero-progress |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| B0 | 47 / 34 / 12 / 0 | 89 / 82 | 24 / 46 / 103 / 817 / 1851 | 368 | 1 | 12 | 17 / 17 | 6 |
| V6 | 34 / 25 / 8 / 0 | 33 / 23 | 49 / 112 / 433 / 471 / 828 | 314 | 2 | 8 | 10 / 10 | 4 |
| V4 | 35 / 24 / 10 / 0 | 33 / 26 | 38 / 60 / 407 / 660 / 805 | 330 | 1 | 10 | 11 / 11 | 5 |
| V3 | 39 / 36 / 2 / 0 | 42 / 29 | 48 / 52 / 364 / 478 / 649 | 286 | 0 | 2 | 9 / 9 | 0 |
| V2 | 43 / 34 / 8 / 0 | 32 / 23 | 30 / 49 / 336 / 576 / 710 | 349 | 1 | 8 | 12 / 12 | 5 |

本 harness 的 qualitative Goal health 使用：soak stall warnings=0 為 GREEN，否則 REVIEW。故 B0/V6/V4/V2 為 REVIEW，V3 為 GREEN。這不是只看完成數：V3 雖然 stall=0、zero-progress=0，但其 re-entry p50=9 仍須與 twitch risk 一起評估。

## 21. Goal Progress

Goal progress 由 `GoalProgressObservation` 以 settled holdings / settled transaction 更新後的 delta 追蹤，沒有使用 open order、intent quantity 或未成交預估。每一個 variant 的 harness 都保留 per-Goal progress trace，並以 `zeroProgressGoals` 做 aggregate guard：

| Variant | per-Goal progress evidence | zero-progress Goals |
|---|---|---:|
| B0 | settled-only progress trace captured for every Goal episode | 6 |
| V6 | settled-only progress trace captured for every Goal episode | 4 |
| V4 | settled-only progress trace captured for every Goal episode | 5 |
| V3 | settled-only progress trace captured for every Goal episode | 0 |
| V2 | settled-only progress trace captured for every Goal episode | 5 |

`zeroProgressGoals` 不等於 accounting failure；它表示 run 結束或 Goal lifecycle 結束前沒有 settled progress。任何 open order 或 defensive intent 都沒有被計入 Goal progress，符合 settled-only invariant。

## 22. Risk Health

| Variant | risk pauses / resumes | pause duration p50/p75/p90/p95/max | open pause | fallback | defensive orders / fills | unresolved ≥1489 |
|---|---:|---:|---:|---:|---:|---:|
| B0 | 89 / 82 | 2 / 9 / 48 / 63 / 375 | 0 | 211 | 686 / 427 | 0 |
| V6 | 33 / 23 | 32 / 91 / 136 / 184 / 305 | 0 | 53 | 579 / 380 | 0 |
| V4 | 33 / 26 | 6 / 90 / 167 / 291 / 317 | 0 | 107 | 675 / 408 | 0 |
| V3 | 42 / 29 | 4 / 63 / 130 / 151 / 289 | 0 | 40 | 679 / 490 | 0 |
| V2 | 32 / 23 | 14 / 72 / 160 / 290 / 400 | 0 | 172 | 707 / 405 | 0 |

所有變體 Risk health 為 **GREEN**：RiskRecoveryPolicy 沒有被 cadence 取代，pause interval 能以 canonical trace 關閉，沒有 unresolved long pause。Risk-owned cycle 可以做 bounded defensive maintenance，但不會消耗 normal Goal trade cooldown。

## 23. 1489 Regression Guard

1489 regression guard 的語意是：若任何 variant 出現接近整段 1500-tick horizon 的 unresolved pause，尤其約 1489 ticks，該 variant 立即 FAIL。

本次結果：

- B0/V6/V4/V3/V2 的 `longPauseRegression=0`。
- 所有 run 的 `openPause=0`。
- 987654×5000 的 maximum observed canonical pause duration 分別為 375、305、317、289、400，沒有接近 1489 的 unresolved interval。
- max-pause fallback 只留下 explicit fallback/defensive state，不會自動 resume 原 Goal。

因此五個 variant 都通過本 guard。

## 24. Market Health

| Variant | market transactions | volume | min/max/end price | spread avg / p95 | depth avg / p95 / min | other Retail fills |
|---|---:|---:|---:|---:|---:|---:|
| B0 | 22248 | 4927613 | 6.49 / 24.00 / 7.92 | 0.00107919 / 0.00510856 | 12251.87 / 35380 / 0 | 1363 |
| V6 | 21648 | 4835126 | 7.36 / 28.95 / 8.94 | 0.00117391 / 0.00661376 | 9764.85 / 27672 / 0 | 1557 |
| V4 | 21183 | 4488155 | 7.37 / 37.90 / 8.53 | 0.00104955 / 0.00542496 | 9308.12 / 26548 / 0 | 1693 |
| V3 | 21558 | 4731169 | 6.54 / 25.35 / 7.81 | 0.00107124 / 0.00476191 | 10136.50 / 28670 / 0 | 1288 |
| V2 | 21569 | 4528020 | 7.31 / 38.10 / 8.78 | 0.00113074 / 0.00662252 | 9714.72 / 27848 / 0 | 1636 |

所有 run 都有正交易量、finite price、finite market/account state；沒有 negative cash/inventory 或 invalid order。不同 variant 的 market end state 不要求相同，因為 Kevin 的 order timing 本來就會造成 shared-market feedback。

## 25. Kevin Economics

Kevin economics 只作 descriptive observation，不作本階段單一選擇目標：

| Variant | ending cash | ending assets | ending shares | max drawdown |
|---|---:|---:|---:|---:|
| B0 | 5,199,232.28 | 5,355,929.48 | 19,785 | 1.7472% |
| V6 | 5,347,183.01 | 5,397,559.91 | 5,635 | 3.3058% |
| V4 | 5,262,920.72 | 5,288,135.40 | 2,956 | 2.6764% |
| V3 | 5,272,609.49 | 5,286,675.30 | 1,801 | 2.5091% |
| V2 | 5,331,228.23 | 5,376,682.29 | 5,177 | 1.8707% |

這些數字受 market feedback、settlement timing、Risk defensive maintenance 共同影響；沒有用它們覆蓋 Goal health、same-signal 或 hard invariant 判斷，也沒有宣稱收益較高就是策略較好。

## 26. Other Retail Health

其他 Retail 不進入 Kevin cadence policy，也不要求與 B0 完全相同的 order/fill sequence。987654×5000 的 other Retail fills：

| Variant | other Retail fills |
|---|---:|
| B0 | 1363 |
| V6 | 1557 |
| V4 | 1693 |
| V3 | 1288 |
| V2 | 1636 |

這些是 shared market feedback 的 descriptive counts，不是 strict benchmark。harness 只確認 Kevin path 沒有替其他 actor 注入 cadence state、second account 或額外 Random draw；完整 actor-level source-call benchmark 不屬於本階段 activation gate。

## 27. Trade Cooldown Lifecycle Observation

Phase2B.3.2D 沒有改變 trade cooldown policy，只觀察既有 lifecycle：

1. `WAIT`：Goal 有效且 tactical 有意義但方向不適合；proposal zero intent，寫入 bounded re-check，不啟動 full trade cooldown。
2. `HOLD`：沒有 actionable proposal、低信心、不可執行或 no-op；同樣不應被當成 accepted trade。
3. `ALLOWED` 且有 executable intent：既有 Retail execution pipeline 接受後，由 accepted-order path commit full cooldown。
4. source 有 suggested cooldown 時沿用 source suggestion；profile 的 3 ticks 只作 source 沒有 suggestion 時的 candidate fallback。
5. rejection/no-op 只寫 bounded rejection backoff，不偽裝成 successful accepted order。
6. `RISK_OVERRIDE` 由 `RiskRecoveryPolicy` 管理，Risk-owned maintenance 不消耗 normal Goal cooldown。

因此 V6 的 6/3/3 reproduction 同時證明：本次 tuning 只改 tactical re-check interval；沒有把 source suggestion 改成固定 3，也沒有讓 WAIT 消耗 full cooldown。

### ExecutionUrgency / ExecutionStyle 是否實際影響 execution

結論：**YES**。這兩個 enum 不是只供顯示的 diagnostics metadata：

- `ExecutionUrgency` 由 `SmartOrderPlanner` 依 confidence、supporting flow、Goal remaining gap 與 aggressive opportunity 分類；它保留 normal／urgent／emergency 的 execution responsibility。
- `ExecutionStyle.PASSIVE` 會把相容的 directional decision 轉為較保守的 LIMIT offset。
- `ExecutionStyle.AGGRESSIVE` 在 liquidity 足夠時可將既有 decision 轉為 MARKET。
- `ExecutionStyle.DEFENSIVE` 只由 RiskRecoveryPolicy 的 defensive path 使用，通過既有 intent/account/order pipeline。
- `WAIT` 固定為 `DEFERRED + PASSIVE` 且 zero intent；`RISK_OVERRIDE` 固定為 `EMERGENCY + DEFENSIVE`。

Phase2B.3.2D 將 urgency/style thresholds 完全凍結，只觀察它們如何作用於 execution semantics；沒有另建 cadence 專用的 urgency/style policy。`GoalAwareRetailExecutionStrategyTest`、`SmartOrderPlanner` 相關測試與完整 suite 均通過。

## 28. Cross-seed Stability

formal 四 seed 的 per-run p50/p95 與 density 如下。表內的「跨 seed 中位數」是對四個 per-run statistic 再做 nearest-rank percentile；它不是把四個 run 串成一個新的 transaction sample。

| Variant | p50 per seed → 跨 seed 中位數 | p95 per seed → 跨 seed 中位數 | density range |
|---|---|---|---:|
| B0 | 15 / 9 / 7 / 12 → 9 | 35 / 24 / 30 / 39 → 30 | 95.4000%–97.8667% |
| V6 | 6 / 12 / 36 / 9 → 9 | 35 / 42 / 42 / 36 → 36 | 55.5333%–70.2000% |
| V4 | 4 / 8 / 5 / 37 → 5 | 8 / 36 / 36 / 40 → 36 | 54.7333%–74.6000% |
| V3 | 7 / 6 / 10 / 9 → 7 | 28 / 46 / 36 / 46 → 36 | 55.5333%–71.3333% |
| V2 | 10 / 10 / 16 / 10 → 10 | 25 / 42 / 39 / 40 → 39 | 63.0000%–74.2000% |

這裡的 cross-seed matrix guard 使用 formal p95 distinct value ≤2 才 GREEN；五個 variant 都有超過兩種 p95，因此均為 `REVIEW`。這是產品 robustness review，不是 correctness failure；它表示 1500 ticks 的四個 seed 仍有 regime sensitivity，正式 activation 必須保留 cross-seed evidence。

## 29. Product Band Comparison

Phase2B.3.2C 提供本階段使用的 proposed product bands：

- re-entry p50：12–24 ticks。
- re-entry p95：≤42 ticks。
- source density：60–75%。

| Variant | re-entry p50 band | re-entry p95 band | source density band | additional density flag |
|---|---|---|---|---|
| B0 | GREEN | GREEN | REVIEW（97.04% > 90%） | high density |
| V6 | REVIEW（30） | GREEN（42） | REVIEW（56.18%，低於 60%） | none |
| V4 | GREEN（16） | GREEN（40） | REVIEW（55.02%，低於 60%） | formal seed 20260911 <55% |
| V3 | REVIEW（9） | GREEN（42） | REVIEW（56.90%，低於 60%） | none |
| V2 | GREEN（12） | GREEN（40） | GREEN（63.08%） | none |

V2 是唯一在 5000 soak 同時符合三個 proposed bands 的 candidate variant。這只是 tuning evidence，不等於 final activation approval。

## 30. Variant Decision Matrix

qualitative dimensions 使用 `GREEN / REVIEW / HIGH_RISK`：responsiveness、first compatible、source density、same-signal、order burst、Goal health、Risk health、market health、cross-seed stability、architecture safety。

| Variant | Responsiveness | First compatible | Source density | Same-signal | Order burst | Goal health | Risk health | Market health | Cross-seed | Architecture |
|---|---|---|---|---|---|---|---|---|---|---|
| B0 | GREEN | REVIEW | REVIEW | GREEN | GREEN | REVIEW | GREEN | GREEN | REVIEW | GREEN |
| V6 | REVIEW | REVIEW | GREEN | REVIEW | GREEN | REVIEW | GREEN | GREEN | REVIEW | GREEN |
| V4 | GREEN | REVIEW | GREEN | REVIEW | GREEN | REVIEW | GREEN | GREEN | REVIEW | GREEN |
| V3 | REVIEW | REVIEW | GREEN | REVIEW | GREEN | GREEN | GREEN | GREEN | REVIEW | GREEN |
| V2 | GREEN | REVIEW | GREEN | REVIEW | GREEN | REVIEW | GREEN | GREEN | REVIEW | GREEN |

### Intentional behavior differences

- B0 保留 cadence OFF baseline，source evaluation 高密度，沒有 candidate re-check delay。
- V6/V4/V3/V2 只改 Kevin tactical re-check interval；source evaluation 次數、WAIT episode 結構、accepted cooldown、Risk recovery 與 market feedback 會因此自然改變。
- V2 的 source density 與 p50/p95 最符合 proposed product bands，但 repeated fingerprint attempt ratio 仍需 review。
- 任何 variant 都沒有改 GoalDirectionCompatibility 成為新 path engine；新 path 仍由 Goal + TacticalAssessment + Risk 組合。

## 31. Preferred Variant

**Preferred：V2（2 ticks）**，僅建議作下一階段 Final Activation Gate 的 candidate，不改 default。

選擇理由：

1. soak re-entry p50/p95 = **12/40**，同時落在 12–24 與 ≤42 band。
2. source density = **63.08%**，落在 60–75 band。
3. first source evaluation p50/p95 = **2/2**，確實改善 tactical re-check responsiveness。
4. rolling-10 max 維持 10，沒有新增短窗 burst；Risk/market/hard invariant 全部 PASS。
5. 相較 V6，re-entry p50 由 30 降至 12、p95 由 42 降至 40，且 source density 回到 product band。

保留條件：same-signal repeated-attempt ratio=80.02% 為 REVIEW；formal seed p95 仍為 25/42/39/40 四種值，cross-seed stability 為 REVIEW；因此 V2 不是本階段 activation approved。

## 32. Fallback Variant

**Fallback：V4（4 ticks）**，是偏向降低 twitch/order pressure 時的替代 candidate，不改 default。

理由：soak re-entry p50/p95 = **16/40**，比 V6 明顯改善且符合 re-entry bands；accepted/1000=178，低於 V2 的 186；rolling-10 仍為 10；Risk/market/hard invariant PASS。

限制：source density=55.02% 低於 60–75 proposed band，formal seed20260911 更降至 54.7333% 並觸發 <55% review；same-signal attempt ratio=80.77% 高於 V2。因此 V4 是 conservative fallback，不是比 V2 更好的整體答案。

## 33. Remaining Structural Risks

1. V2 雖然符合 soak product bands，same-signal repeated fingerprint attempt ratio 仍為 REVIEW；需要 final gate 觀察是否為可接受的 directional continuity 或 material-change 缺口。
2. formal 四 seed 的 re-entry p95 對所有 variant 都呈 regime-sensitive，尚未達 cross-seed GREEN。
3. V2 的 order activity 高於其他 candidate，不能用 activity 增加直接宣稱 responsiveness；需同時看 cancellation cost、fill quality 與 Goal progress。
4. first-compatible latency 仍受 `NO_COMPATIBLE_SIGNAL_DELAY`、event、source hold 與 risk boundary 影響；單純縮短 cadence 不是完整解法。
5. V3 p50=9，雖然 soak Goal stall=0、zero-progress=0，仍需排除過快重入／twitch behavior。
6. Other Retail fill drift 是 shared-market feedback evidence，尚無完整 actor-level source-call benchmark。
7. canonical pause trace 已存在，但 material-change-aware early re-check 尚未實作；Phase2B.3.2E 才能處理此 structural risk。
8. 本報告的 5000-tick soak 是 tuning evidence，不是完整產品 balance、economics 或 final activation sign-off。

## 34. Next Step

建議下一步是把 **V2、V4** 帶入後續正式 activation validation 設計，由產品／遊戲企劃先確認 same-signal review 與 cross-seed variability 的接受門檻，再執行 Phase2B.3 final activation gate。若 V2/V4 在該 gate 均失敗，下一個 implementation 應另立 sign-off 的 material-change-aware re-check plan；本階段不實作。

本階段沒有做：

- Final Activation Gate 的正式 4×1500 + 5000 activation decision。
- cooldown cap、early release、source cooldown rewrite。
- confidence/event/Goal/Risk threshold 調整。
- `EXIT`、`FORCED_EXIT`、`PANIC_SELL` 或新 GoalType。
- 林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading、Phase2C、Belief/Memory/Relationship。

### Verification result

已執行並通過：

- `mvn -q -DskipTests compile`：PASS。
- `mvn -q test`：PASS，303 tests、0 failures、0 errors、2 skipped。
- `mvn -q -Dtest=KevinControlledCadenceTuningTest -DfailIfNoTests=false test`：PASS，1 test、0 failures、0 errors、0 skipped；support matrix `5×4×1500 + 5×987654×5000`，另含五組 seed42 double replay。
- `git diff --check`：PASS；只出現既有 Windows LF/CRLF normalization warning，沒有 whitespace error。

2 個 skipped 是既有 headless/UI lifecycle 條件，非本階段 failure。正式 Final Activation Gate 與 Phase2C 沒有被上述驗證命令啟動。

### Git diff summary

工作樹在本階段開始前已有 Migration Phase 2B.2/2B.3 相關修改；本階段直接變更為：

- `StockMainAction/src/main/java/StockMainAction/model/agent/KevinCadenceProfile.java`
  - 新增 `experimentalCandidate(int tacticalRecheckIntervalTicks)`。
  - `experimentalCandidate()` 保持 6/3/3，未改 current candidate default semantics。
- `StockMainAction/src/test/java/StockMainAction/model/KevinControlledCadenceTuningTest.java`
  - 五變體 fresh-model harness。
  - canonical WAIT complete-timeline Pareto。
  - same-signal rating 分離 fingerprint repetition 與 direction continuity。
  - p50/p75/p90/p95 statistic output、V6 fingerprint guard、hard invariant/1489 guard。
- `docs/implementation/phase-2b32d-controlled-cadence-tuning-report.md`
  - 本報告。

目前 tracked diff summary（包含本分支既有 migration 變更）為 **14 個 tracked files、555 insertions、34 deletions**；本階段的上述 Java test/profile 與 implementation docs 為工作樹中的新增／修改項，需以 `git status --short` 合併檢視，不能把既有 migration 變更誤算成本階段重新設計。

## 35. Default LEGACY

正式產品 default 維持：

```text
Default = LEGACY
```

`PHASE2B_COMPATIBILITY` 與 `PHASE2B2_GOAL_AWARE` 仍保留，可作 rollback／comparison；本階段沒有把 V2、V4、V3、V6 任一 variant 設成 default，也沒有刪除 legacy path。

## 36. Final Activation Gate NOT STARTED

```text
Final Activation Gate = NOT STARTED
Ready for final activation = NO
```

本階段只完成 controlled cadence tuning correctness、re-validation 與 candidate recommendation。正式 activation gate 的長跑與 activation decision 必須留到下一階段，不能以本次 support PASS 取代。

## 37. Phase2C NOT STARTED

```text
Phase2C = NOT STARTED
```

本階段沒有開始其他 actor、Belief、Memory、Relationship 或 Phase2C。
