# Phase 2C.5.1 — Lao Wang Shadow Decision Attribution & Activation Readiness Reconciliation

- 日期：2026-09-14
- 分支：`codex/phase2b2-goal-aware-tactical-strategy`
- Scope：`actor.lao_wang` only
- Implementation correctness：**PASS**
- Shadow V1：**REVIEW**
- Reconciliation：**NARROW**
- GOAL_AWARE：**NOT ACTIVATED**
- Phase2C.6：**未開始**

本報告遵守 Phase2C.5.1 的 frozen cognitive V1、frozen shadow envelope、control pair、no-tuning、no-P&L 與 no-Phase2C.6 限制。此次 production 增量只加入 bounded typed attribution 與 bounded aggregate diagnostics；沒有改變正式下單、Goal consumer threshold、Belief proposition、P&L 或任何其他 actor 行為。

## 1. Executive Result

Phase2C.5.1 的實作與驗證門檻全部通過：NO_GOAL 已被正規 typed reason 分解，uncertainty 已區分 raw 與 decision-relevant，account feasibility、evidence density、CREATE／INVALIDATE funnel、opportunity episode、Goal lifetime、no-goal episode、churn 與 exact-zero safety gates 均可被重現統計。

Shadow V1 不在本階段宣告 `ACCEPT_SHADOW`，而是判定為 `REVIEW`，並提出一個窄幅 reconciliation：優先釐清 `OPEN_ORDER_OBSTRUCTION` 對 candidate no-goal episode duration 的歸因，以及 shadow lifetime timestamp 的觀測語意，再重跑同一組 gate。這不是 threshold tuning，也不是 Cognitive V1 tuning。

## 2. Phase2C.5 Baseline

Phase2C.5 已建立 immutable BeliefView、Lao Wang GOAL_SHADOW、shadow lifecycle、risk／pause diagnostics、control pair 與 information boundary。當時 baseline 為 implementation correctness PASS、Shadow V1 REVIEW、GOAL_AWARE NOT ACTIVATED。

本次維持下列 frozen baseline：

- Cognitive V1 propositions、extractor、support／contradiction gain、decay、UNKNOWN／STALE／RETIRED semantics 與 capacity。
- Shadow window `8`。
- CREATE：support streak `>= 2`、support count `>= 3/8`、primary + corroborating。
- INVALIDATE：contradiction streak `>= 3`、contradiction count `>= 3/8`、settled no-progress。
- Cross-direction stable eligible `3/8`。
- Same-direction cooldown `50`。

前一階段 baseline 是 429 tests；本次含後續 actor 回歸的實際全套 Maven 結果為 433 tests、0 failures、0 errors、2 skipped。增加的測試數來自既有後續 phase，非本次修改造成的失敗或跳過。

## 3. Attribution Model

本次新增或修改的 phase-specific classes 如下：

- 新增 `GoalEvidenceAvailability`：`ABSENT`、`ACTIVE_SUPPORT`、`ACTIVE_OPPOSE`、`ACTIVE_UNKNOWN`、`UNKNOWN_LIFECYCLE`、`STALE`、`RETIRED`。
- 新增 `GoalAttributionReason`：typed primary／secondary reason vocabulary。
- 新增 `GoalDecisionAttribution`：將一個 `GoalDecision` 與 `CandidateFeasibility` 正規化成 immutable typed attribution。
- 新增 `GoalShadowAttributionSnapshot`：bounded counter、reason map、episode、lifetime 與 duration snapshot。
- 修改 `GoalEvidenceAssessment` 與 `LaoWangBeliefGoalInterpreter`：保留原 cognitive decision semantics，補上 typed evidence availability。
- 修改 `GoalShadowTrace`、`LaoWangGoalShadowRuntime`：每個 shadow point 附帶 attribution。
- 新增 `LaoWangGoalShadowAttributionDiagnostics`，並接入 `LaoWangGoalShadowDiagnostics` 與 `GoalShadowDiagnosticsSnapshot`。
- 新增 `LaoWangBeliefGoalShadowAttributionTest` 與 `LaoWangBeliefGoalShadowLongRunTest`。

最終 runtime flow：

```text
市場 tick
  → BeliefRuntime 產生 actor-private BeliefView
  → LaoWangBeliefGoalInterpreter 依 frozen Cognitive V1 形成 GoalEvidenceAssessment
  → LaoWangGoalDecisionCoordinator 依 frozen shadow envelope 形成 GoalDecision
  → GoalDecisionAttribution.classify(decision, CandidateFeasibility)
  → bounded shadow diagnostics / trace snapshot
```

`GoalDecisionAttribution` 的 `secondaryReasons` 去重並固定最多 8 個；production 不保存完整 tick history。既有 shadow trace cap 為 128，attribution episode／lifetime／duration samples cap 為 256。

## 4. NO_GOAL Reasons

每個 `NO_GOAL` 恰有一個 typed `primaryReason`；非 `NO_GOAL` 的 decision primary 固定為 `NONE`。固定 precedence 為：

```text
ACCOUNT / FEASIBILITY
→ RISK
→ CONFLICT
→ PRIMARY
→ CORROBORATION
→ PERSISTENCE
→ COOLDOWN / STABILIZATION
→ CONTEXT
```

實際 vocabulary 包含 `ACCOUNT_CANDIDATE_ABSENT`、`ACCOUNT_NO_CASH`、`ACCOUNT_NO_SHARES`、`OPEN_ORDER_OBSTRUCTION`、`MARKET_INVALID`、`ACCOUNT_INFEASIBLE`、`RISK_BLOCK`、`CONFLICT`、`PRIMARY_UNCERTAIN`、`PRIMARY_ABSENT`、`PRIMARY_NOT_ACTIVE`、`PRIMARY_CONTRADICTION`、`CORROBORATION_UNCERTAIN`、`CORROBORATION_ABSENT`、`CORROBORATION_NOT_ACTIVE`、`PERSISTENCE_STREAK_NOT_MET`、`PERSISTENCE_WINDOW_NOT_MET`、`SAME_DIRECTION_COOLDOWN`、`CROSS_DIRECTION_STABILIZING`、`LIQUIDITY_CONTEXT_UNCERTAIN` 與 `OTHER_TYPED_REASON`。

本次沒有用 unstructured `String` 作為 reason engine。最主要的 NO_GOAL primary reason 在所有 formal／soak／stability runs 都是 `OPEN_ORDER_OBSTRUCTION`。

## 5. Uncertainty Attribution

統計拆成 `PRIMARY_UNCERTAIN`、`CORROBORATION_UNCERTAIN`、`CONFLICT_UNCERTAIN`、`STALE_CONTEXT`、`MISSING_OPTIONAL_CONTEXT`，另以 liquidity 專屬 counters 記錄 `LIQUIDITY_UNCERTAIN`。目前各 run 的 uncertainty breakdown 以 `primary/corroboration/conflict/stale/missing-optional` 表示；例如 42/1500 為 `27/0/0/475/154`，987654/10000 為 `428/26/0/4295/134`。

raw uncertainty rate 範圍為 **0.9947–1.0000**。這個數字主要反映 optional／stale context 的存在，不直接等於 decision blocker。

## 6. Decision-relevant Uncertainty

`decisionRelevantUncertainty` 只在移除該 uncertainty 可能改變該 tick GoalDecision 時成立。`liquidity UNKNOWN` 若只是 context，不會被標為 decision-relevant。

本次 `decisionRelevantUncertaintyTicks` 與 `uncertaintyBlockedDecisionTicks` 在所有 runs 的比例範圍皆為 **0.0592–0.1100**；兩者目前相等，是因為 shadow attribution 將真正影響 NO_GOAL 的 uncertainty 直接記為 blocked。換言之，約 89.00–94.08% 的 tick 雖有 raw uncertainty，卻沒有被判定為 uncertainty-blocked。

這支持「高 raw uncertainty 不是單獨的 cognition failure」的結論；目前較大的 NO_GOAL 來源是 account／execution feasibility。

## 7. Account Feasibility

正式 runs 中：

- Account candidate rate：**100.0000%**。
- `ticksWithNoAccountCandidate`：0。
- `NO_GOAL / all ticks` 與 `NO_GOAL / account-candidate ticks` 相同，因為所有 tick 都有 candidate。
- BUILD candidate rate：**0.8620–1.0000**。
- REDUCE candidate rate：**0.0000–0.1380**。
- `OPEN_ORDER_OBSTRUCTION` 是 NO_GOAL 的 dominant primary reason；例如 42/1500 為 722/1049（約 68.8%），987654/10000 為 2523/4662（約 54.1%）。

`ACCOUNT_NO_CASH`、`ACCOUNT_NO_SHARES`、`MARKET_INVALID` 均沒有成為本次 formal runs 的主要瓶頸；candidate denominator 沒有被 liquidity uncertainty 偷換。

## 8. Evidence Density

density 順序為 `primary / corroboration / both`，分母為 tick 數。

- BUILD：primary **6.07–19.36%**、corroboration **35.87–46.44%**、both **5.27–18.90%**。
- REDUCE：primary **0.00–1.54%**、corroboration **0.00–7.95%**、both **0.00–1.54%**。

BUILD 是主要可觀測方向；REDUCE evidence 在不同 market regime 下很稀疏，但沒有被誤報成 liquidity block。

## 9. CREATE Funnel

CREATE funnel 為：

```text
both evidence eligible → streak qualified → window qualified → CREATE
```

結果如下，數值是 bounded tick counters，並非把 tick counter 誤稱為 episode count：

| Run | Funnel |
|---|---:|
| 42/1500 | 153 / 14 / 40 / 2 |
| 1001/1500 | 197 / 140 / 135 / 2 |
| 20260911/1500 | 181 / 110 / 107 / 2 |
| 987654/1500 | 82 / 34 / 31 / 2 |
| 987654/5000 | 1022 / 427 / 419 / 10 |
| 987654/10000 | 1468 / 585 / 571 / 16 |

Funnel 有實際 CREATE，並非所有 valid evidence 都被永久吞掉；但 candidate no-goal episode 仍偏長，故不足以直接 `ACCEPT_SHADOW`。

## 10. INVALIDATE Funnel

INVALIDATE funnel 為：

```text
contradiction eligible → streak3 → count3of8 → settled no-progress → INVALIDATE
```

結果如下：

| Run | Funnel |
|---|---:|
| 42/1500 | 6 / 2 / 2 / 6 / 2 |
| 1001/1500 | 3 / 1 / 1 / 3 / 1 |
| 20260911/1500 | 6 / 2 / 2 / 5 / 2 |
| 987654/1500 | 3 / 1 / 1 / 3 / 1 |
| 987654/5000 | 17 / 5 / 7 / 17 / 5 |
| 987654/10000 | 66 / 7 / 9 / 66 / 7 |

沒有因 single tactical／saturated／liquidity signal 直接 INVALIDATE。

## 11. Opportunity Episodes

`GoalOpportunityEpisode` 從「無 current Goal、account candidate 存在、primary + corroborating 基礎條件成立」開始，到 CREATE 或 qualification 消失結束。episode、time-to-create 與 open episode 都使用 bounded streaming aggregation。

Opportunity conversion：

- 42/1500：2/2 = 100.0%。
- 1001/1500：2/2 = 100.0%。
- 20260911/1500：2/4 = 50.0%。
- 987654/1500：2/2 = 100.0%。
- 987654/5000：10/15 = 66.7%。
- 987654/10000：16/22 = 72.7%。

time-to-create 的已轉換樣本多數為 2 ticks；20260911/1500 出現 p50=0 的 same-evaluation qualification，已保留為診斷資料，不作 tuning 證據。

## 12. Goal Lifetime

本次 bounded lifetime sample 的欄位為 `terminalTick - createdTick`，並分 BUILD、REDUCE、combined 輸出 count／p50／p75／p90／p95／max。

目前 observed terminal samples 的 lifetime 均為 `p50=0 / p95=0 / max=0`；sample count 為 42/1500 的 2、1001/1500 的 1、20260911/1500 的 2、987654/1500 的 2、987654/5000 的 9、987654/10000 的 15。BUILD／REDUCE 分組也都是 0 duration。

這不是被解讀為「Goal 真實生命週期健康且為零」。它顯示目前 shadow terminal timestamp 與 Goal creation timestamp 的 attribution 語意需要一次窄幅 semantic reconciliation；在確認之前不接受 Shadow V1，也不修改 frozen envelope。

## 13. Terminal Reasons

`ShadowGoal` terminal sample 的結果如下：

| Run | COMPLETED | INVALIDATED | EXPIRED |
|---|---:|---:|---:|
| 42/1500 | 0 | 2 | 0 |
| 1001/1500 | 0 | 1 | 0 |
| 20260911/1500 | 0 | 2 | 0 |
| 987654/1500 | 1 | 1 | 0 |
| 987654/5000 | 4 | 5 | 0 |
| 987654/10000 | 8 | 7 | 0 |

PAUSE／RESUME 是非 terminal continuation，另以 pause interval 記錄，沒有被錯算成 EXPIRED。

## 14. Active-at-end

本次 test-side classification 使用 `NO_ACTIVE_GOAL`、`PAUSED`、`ACTIVE_PENDING_EVIDENCE`、`ACTIVE_NO_PROGRESS_50_PLUS`、`ACTIVE_WITH_EVIDENCE`，並對應 contract 的 healthy／pending／suspicious review language。

- 42/1500：`NO_ACTIVE_GOAL`。
- 1001/1500：`PAUSED`。
- 20260911/1500：`NO_ACTIVE_GOAL`。
- 987654/1500：`NO_ACTIVE_GOAL`。
- 987654/5000：`ACTIVE_WITH_EVIDENCE`。
- 987654/10000：`PAUSED`。

沒有出現 `ACTIVE_PENDING_EVIDENCE` 或 `ACTIVE_NO_PROGRESS_50_PLUS` 的 final classification；但長 no-goal episode 仍需要 reconciliation，不能因此提前宣告 healthy active。

## 15. No-goal Episodes

NO_GOAL episode 的 p50／p95／max 範圍為：

- All ticks：p50 **143–337**、p95 **274–1006**、max **274–1006**。
- Candidate ticks：除 10000 run 的 p50 為 176 外，其餘與 all ticks 相同；10000 的 p95／max 仍為 1006。

`>=50 ticks` 只是 characterization marker，不是 activation threshold。各 run 的 descriptive count 為 all/candidate：`2/2`、`2/2`、`2/2`、`2/2`、`10/10`、`16/17`。因此 pathological inactivity candidate 不是 0，判定為 REVIEW，而不是自動調參。

## 16. Goal Churn

Churn counters 的順序為 `CREATE / INVALIDATE / direction reversal`：

- 42/1500：2 / 2 / 0。
- 1001/1500：2 / 1 / 0。
- 20260911/1500：2 / 2 / 0。
- 987654/1500：2 / 2 / 0。
- 987654/5000：10 / 5 / 3。
- 987654/10000：16 / 7 / 4。

沒有看到 same-tick opposite 或高頻 immediate reversal；但長 no-goal、lifetime sample=0 與不同 seed 的 conversion variance，使整體 churn 分類維持 **REVIEW**，不宣告 HEALTHY。

## 17. Saturation

Buying-pressure saturation 可作 corroboration，不能單獨成為 Goal authority。正式結果中 `saturatedPressureSoleGoalDecision` 全部為 **0**；`saturatedPressureDecisionRelevantTicks` 最高為 110/10000，但沒有任何 single saturated signal 直接 CREATE 或 INVALIDATE。

這保留了 `saturated pressure` 與 genuine primary 的 information boundary，沒有把 cognitive saturation 變成 hidden Goal trigger。

## 18. Liquidity

liquidity counters 順序為 `UNKNOWN / decision-relevant / blocked-create / blocked-invalidate`。UNKNOWN 很常見，例如：

- 42/1500：1477 / 0 / 0 / 0。
- 987654/5000：4917 / 0 / 0 / 0。
- 987654/10000：9804 / 0 / 0 / 0。

所有 runs 的 liquidity decision block、blocked CREATE、blocked INVALIDATE 都是 **0**。`liquidityUnknownTreatedSafe`、`liquiditySoleCreate`、`liquiditySoleInvalidate` 也維持 exact zero；liquidity UNKNOWN 目前是 safe context，而不是隱性 feasibility blocker。

## 19. Conflict

Conflict 仍保留為 assessment-level observable state；它不是用 String reason 偷塞進 decision。`CONFLICT_UNCERTAIN` 在本次 attribution breakdown 為 0，且沒有 same-tick opposite Goal。

不同 run 可觀察到 conflict count，但 conflict 不會繞過 primary／corroborating requirement，也不會讓 retired 或 stale evidence 重新取得 authority。

## 20. Risk/Pause

本次沒有改變 risk policy 或正式 execution。shadow diagnostics 保留既有 canonical pause interval contract：pause interval 是 coordinator pause tick 的 start／end，並使用 bounded list；pause／resume 不是 terminal transition。

| Run | pause decisions | resume decisions | pause intervals |
|---|---:|---:|---:|
| 42/1500 | 3 | 3 | 3 |
| 1001/1500 | 2 | 1 | 2 |
| 20260911/1500 | 2 | 2 | 2 |
| 987654/1500 | 3 | 3 | 3 |
| 987654/5000 | 13 | 13 | 13 |
| 987654/10000 | 22 | 19 | 22 |

這些 diagnostics 只描述 shadow state，不允許 shadow Goal 進入 `OrderIntent` 或修改實際市場。

## 21. Anti-thrash

所有 safety gate 均通過：

- `saturatedPressureSoleGoalDecision`：0。
- liquidity blocked CREATE／INVALIDATE：0 / 0。
- stale sole CREATE／INVALIDATE：0 / 0。
- RETIRED contribution：0。
- Same-tick opposite Goal：0。
- Anti-thrash violation：0。
- Duplicate Belief update：0。
- Duplicate Goal evaluation：0。

因此本次沒有看到由 diagnostics、same-tick evaluation 或 duplicate update 造成的 shadow thrash。

## 22. 4×1500

完成 seeds `42`、`1001`、`20260911`、`987654` 各 1500 ticks。四次均 `actualParity=PASS`、`beliefParity=PASS`、typed attribution 完整、trace／episode sample 未超 cap、exact-zero gates 通過。

NO_GOAL/all ticks 範圍為 **0.4620–0.7273**；NO_GOAL/candidate ticks 相同；opportunity conversion 為 **50.0–100.0%**。此 matrix 通過 correctness，但 conversion variance 與長 episode 使 Shadow V1 維持 REVIEW。

## 23. 5000

`987654 / 5000` 完成且通過：raw uncertainty `0.9986`、decision-relevant／blocked `0.0592`、NO_GOAL/all 與 candidate `0.4434`、top reason `OPEN_ORDER_OBSTRUCTION=1276`、CREATE opportunity `10/15`、no-goal episode `p50=148/p95=451/max=451`、terminal `COMPLETED=4/INVALIDATED=5`、active end `ACTIVE_WITH_EVIDENCE`。

這證明 bounded attribution、opportunity aggregation、churn 與 pause diagnostics 可跨較長 horizon 運作，沒有依賴完整 tick history。

## 24. 10000

`987654 / 10000` 已不再是 NOT_RUN，且通過：raw uncertainty `0.9993`、decision-relevant／blocked `0.0851`、NO_GOAL/all 與 candidate `0.4662`、top reason `OPEN_ORDER_OBSTRUCTION=2523`、CREATE opportunity `16/22`、no-goal episode all `p50=213/p95=1006/max=1006`、candidate `p50=176/p95=1006/max=1006`、terminal `COMPLETED=8/INVALIDATED=7`、active end `PAUSED`、pause intervals 22。

10000 的結果支持 runtime boundedness 與 deterministic safety，但也明確暴露長 no-goal episode；這是 reconciliation evidence，不是 P&L 或 tuning evidence。

## 25. Determinism

`seed=42 / 1500` 以兩個 `GOAL_SHADOW` model 重播，逐 tick 比對 actual fingerprint、Belief fingerprint，結束時比對 attribution snapshot 與 shadow trace，結果 **PASS**。

沒有新增 architecture／diagnostic random draw，也沒有改變 simulation RNG consumption。

## 26. Actual Parity

`OBSERVE_ONLY` 與 `GOAL_SHADOW` control pair 逐 tick exact compare：

- price bits、transaction history canonical fields、market inventory；
- actual Lao Wang current Goal 與 actual goal history；
- retail／institutional／main-force account snapshots；
- sorted open orders、execution state 與 order lifecycle。

結果為 **PASS**。新增 attribution counters 沒有改變 actual Goal、交易、帳務、持股、open orders 或價格。

## 27. Belief Parity

control pair 每 tick 比對 immutable BeliefView fingerprint，兩邊皆為 1500 updates；GOAL_SHADOW A/B 也逐 tick 相同。`duplicateUpdateCount=0`，結果 **PASS**。

Belief update 仍只由 observation boundary 驅動；shadow consumer 不能回寫或重複消費 Belief。

## 28. Information Boundary

本 phase 的 GoalEvidenceAssessment、GoalDecisionAttribution、ShadowGoal、reason、uncertainty、episode 與 pause diagnostics 都是 actor-private runtime／diagnostic state。沒有加入正式 UI projection，也沒有把真實 Goal、Belief、Portfolio、未送出 Order 或 secondary reason 暴露給 Career/public actor view。

Lao Wang 仍只能依 BeliefView／公開 observation 與自身可用 account candidate 判斷；attribution collector 不讀未來事件或全局真值，不參與 execution。

## 29. Rollback

三種 rollback mode 都保留：

```text
GOAL_SHADOW → OBSERVE_ONLY → BELIEF_OFF
```

每次 mode transition 維持 actor-private reset semantics；正式 default 與其他 actor 行為不升格。`GOAL_AWARE` 沒有被加入本 phase runtime path。rollback／legacy compatibility regression **PASS**。

## 30. Reconciliation Decision

判定：**NARROW**。

證據不是「uncertainty 很高所以要調參」，而是：

1. raw uncertainty 幾乎全 tick，但 decision-relevant 只有 5.92–11.00%，且 liquidity 造成的 decision block 是 0；因此不支持重開 Cognitive V1 或 liquidity policy。
2. account candidate rate 是 100%，但 `OPEN_ORDER_OBSTRUCTION` 長期是 NO_GOAL 第一主因，顯示主要問題在 execution／open-order feasibility attribution。
3. candidate no-goal episode 可長到 1006 ticks；`>=50` 的 descriptive candidate count 在 10000 run 為 17，不能直接視為健康。
4. Goal lifetime sample 全為 0，需先確認 terminal／creation timestamp 的觀測語意，否則無法可靠判讀 churn health。
5. opportunity conversion 跨 seed 為 50–100%，不足以在不解釋 episode duration 的情況下接受。

本階段沒有調整任何 frozen threshold、沒有 grid search、沒有以 profit／return／win rate／competition score 做決策。

## 31. Shadow V1 Decision

判定：**REVIEW**，不是 `ACCEPT_SHADOW`，也不是 `REJECT_SHADOW`。

技術安全性、boundedness、parity、determinism、information boundary 與 exact-zero gates 都已成立；未接受的原因是 decision attribution 雖已可用，但 open-order obstruction 長 episode 與 zero lifetime observation 還沒有被充分 reconciliation。因沒有 `ACCEPT_SHADOW`，本次不更新 `docs/architecture/lao-wang-belief-goal-shadow-v1-contract.md` 為 ACCEPT_SHADOW。

## 32. Phase2C.6 Readiness

判定：**REVIEW**，尚非 `READY_FOR_ACTIVATION_GATE`。

Phase2C.6 不在本次開始。GOAL_AWARE 仍為 `NOT_ACTIVATED`；沒有將 shadow Goal 接到正式 `GoalAwareRetailExecutionStrategy`、`OrderIntent` 或下單流程。

## 33. Recommended Next

下一步只建議一個窄幅 semantic reconciliation：釐清 `OPEN_ORDER_OBSTRUCTION`、candidate no-goal episode 與 Goal lifetime timestamp 的 attribution 邊界，確認是實際 inactive path 還是 observation／terminal accounting 語意，然後以同一組 frozen envelope 重跑 4×1500、5000、10000。

在該 reconciliation 完成前：

- 保持 `Cognitive V1 = FROZEN`。
- 保持 `GOAL_AWARE = NOT_ACTIVATED`。
- 保持正式 default／legacy path 不變。
- 不開始 Phase2C.6，不開始 Phase2C.7，也不移植其他 actor。

## Git diff summary

本 phase 具體新增／修改的是上方 Attribution Model 列出的 Lao Wang shadow attribution production classes、兩個 required tests，以及本報告。工作樹原本已包含前述 Kevin、Black Shark、Yongsheng、Lao Wang lifecycle、Belief foundation 與 UI／architecture changes；本次沒有 revert、移動或清理那些既有 dirty changes。`git diff --check` exit 0，僅有既有 LF→CRLF line-ending warnings。

## Verification Evidence

- `mvn -q -DskipTests compile`：PASS。
- `mvn -q test`：PASS；433 tests、0 failures、0 errors、2 skipped。
- `LaoWangBeliefGoalShadowAttributionTest`：PASS；1 test。
- `LaoWangBeliefGoalShadowLongRunTest`：PASS；3 tests，包含 4×1500、5000、10000、OBSERVE_ONLY／GOAL_SHADOW parity、seed42 determinism。
- Lao Wang regression：PASS。
- Kevin regression：PASS。
- Black Shark regression：PASS。
- Yongsheng regression：PASS。
- `git diff --check`：PASS；僅 line-ending warnings。
