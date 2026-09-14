# Phase 2B.3.3A — Historical Control Drift Reconciliation Report

日期：2026-09-12  
目前分支：`codex/phase2b2-goal-aware-tactical-strategy`  
範圍：Kevin（`actor.kevin`）歷史 control、Phase2B.3.2D V6 與 candidate WAIT regression evidence  
產品 default：`LEGACY`  
Phase2B.3.3 正式 activation：未自動啟用  
Phase2C：`NOT_STARTED`

本階段唯一目的，是釐清 Phase2B.3.2D historical control 與目前 worktree 的差異，恢復可相信的 regression baseline。沒有進行 cadence tuning、golden 改寫、V2 rollout 或 Phase2C 工作。

## 1. Executive Verdict

**Phase2B.3.3A：PASS。**

根因分類為 **D — UNEXPECTED_PRODUCTION_BEHAVIOR_DRIFT**。失敗不是 stale fixture、harness 定義漂移或 RNG draw-order 漂移，而是後續未納入 Phase2B.3.3A scope 的 production lifecycle / risk fallback 變更污染了歷史 control。

已回復該段非本階段變更後，V6 seed `42 × 1500` 的 historical actionability hash、state hash、source evaluation count，以及 candidate `987654 × 5000` 的 completed WAIT episode count 全部回到原始 control 值。沒有更新 golden。

## 2. Original Failures

在修正前，完整 `mvn -q test` 為：

```text
Tests run: 305, Failures: 2, Errors: 0, Skipped: 2
```

兩個 failure 都是 Phase2B.3.2 historical guards：

| Guard | Historical expectation | Drifted worktree observation |
|---|---:|---:|
| V6 seed `42 × 1500` actionability trace | `05cda0f20a54218c` | `33d5f7399efb2379` |
| V6 seed `42 × 1500` source evaluations | `1053` | `880` |
| Candidate `987654 × 5000` completed WAIT episodes | `11` | `9` |

同一 candidate drifted run 另外觀察到 total WAIT episodes `42`、source evaluations `2631`、cadence skip `956`、trade skip `1299`。這些數值不是只差一個顯示欄位，而是完整 lifecycle trace 已改變。

## 3. Reproduction

兩個 failing test 各自以獨立 Maven/JVM process 重跑三次：

- `KevinCadencePolicySupportRunTest#cadenceCandidatePassesSupportRunsWithoutBreakingHardInvariants`：3/3 重現 `completedWaitEpisodes=9`。
- `KevinControlledCadenceTuningTest#controlledCadenceVariantsPassCorrectnessAndProduceDecisionEvidence`：3/3 重現 V6 hash `33d5f7399efb2379` 與 source `880`。

每次均為單一 test、`Failures=1`、`Errors=0`。因此 failure 是 deterministic production state drift，不是偶發 test ordering 或單次 process 狀態污染。

修正後 targeted rerun 的 historical evidence 回復：

```text
V6 seed=42 ticks=1500 trace=05cda0f20a54218c state=277d5c34fca33bdb source=1053
Candidate seed=987654 ticks=5000 completedWaitEpisodes=11 totalWaitEpisodes=37
```

## 4. Test Isolation

failure 在獨立 process 與完整 suite 都可重現，且三次獨立重跑結果完全相同；沒有證據支持 stale static state、parallel test race 或 test order 造成 failure。

修正後兩個 targeted test 都 PASS，接著完整 suite 也 PASS。full suite 最終為 `304/0/0/2`；少一個 test 是因為移除了後續 worker 新增、並非 Phase2B.3.2 historical baseline 的 fallback test，詳見第 15 節。

## 5. Git / Diff Audit

本工作樹在本階段開始前已包含 Phase1、Phase2、Phase2B.2、Phase2B.3 的大量未提交 migration 內容。本階段沒有 reset、revert 或清理前序變更。

以 session evidence 與檔案時間追蹤到一個後續 worker 在 Phase2B.3.2D report 之後修改下列 production classes：

- `StockMainAction/src/main/java/StockMainAction/model/agent/RiskRecoveryPolicy.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/GoalAwareRetailExecutionStrategy.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java`

該 worker 的變更內容包括：max-pause 時取消 defensive decision、coordinator 自動 abort paused Goal、re-pause 計數 abort、mode switch lifecycle reset，以及 transient state reset。這些變更超出本階段 frozen historical control contract。

本次只回復上述 drift，並同步移除其新增且與 frozen contract 相衝突的測試 expectation；沒有修改 cadence profile、source cooldown、WAIT 定義或 golden 值。

## 6. RNG Audit

沒有發現 RNG draw-order drift：

- `StockMarketModel` 的既有 shared `Random` 初始化流程未在本次 reconciliation 變更。
- `ScenarioEventEngine(random.nextLong())` 與 child trader `new Random(random.nextLong())` 的 production draw 位置未移動。
- diagnostics、canonical hash、WAIT episode parser 沒有新增 random draw。
- 同一 seed 在移除 lifecycle drift 後，V6 trace 與 state hash 精確回到 historical 值。

因此根因不是 E — `RNG_DRAW_ORDER_DRIFT`。

## 7. Source Evaluation Drift

V6 `seed=42, ticks=1500` 的 source evaluations 從 historical `1053` 變成 `880`。這是 production Goal / risk lifecycle 分支提前改變後，Kevin 能進入 source evaluation 的 tick 集合被改寫；不是 6/3/3 cadence 參數被調整，也不是 source count assertion 變更。

回復 fallback 與 Goal lifecycle 後，source count 精確回到 `1053`。因此 source drift 是 production semantic drift 的結果，不是 fixture drift。

## 8. First Divergence

目前沒有在 drift 發生當下保存完整的 pre-fix per-tick diff artifact，因此不能誠實地宣稱一個未被記錄的 exact tick number。

但 source diff、session audit 與最小回復已把最早可歸因的 semantic branch 定位為：**第一個 `fallbackActive` 的 max-pause risk episode**。drift path 是：

1. Risk recovery 進入 max-pause fallback。
2. 被加入的 fallback guard 抑制 bounded defensive maintenance。
3. coordinator 的新增 abort / re-pause lifecycle 改變 paused Goal 的存續、resume 與 source eligibility。
4. 後續 actionability trace、source evaluation count 與 WAIT completion timeline 全部偏移。

回復後 canonical trace 與 historical hash 一致，沒有殘留的 first divergence。

## 9. Actionability Hash Drift

V6 canonical actionability hash 使用 production-observable trace 欄位，包括 tick、Goal id、source evaluation、proposal disposition、reason code、intent count、execution accepted 與 committed fill volume；hash 排除 random UUID order id 與 wall-clock timestamp。

| State | V6 canonical trace | V6 state |
|---|---|---|
| Historical / reconciled | `05cda0f20a54218c` | `277d5c34fca33bdb` |
| Drifted worktree | `33d5f7399efb2379` | 非 historical state |

hash 不是因為 canonical input 定義被改寫；精確回復 hash 是 production lifecycle 已被回復的 differential evidence。

## 10. WAIT Episode Drift

WAIT 定義沿用 Phase2B.3.2C：從 active Goal、source evaluated、proposal=`WAIT` 的起點開始，至第一次 normal `ALLOWED`、terminal 或 `PAUSED` boundary 結束；cadence re-check 本身不是 risk pause interval。

| Run | Total WAIT episodes | Completed normal WAIT re-entry |
|---|---:|---:|
| Historical candidate `987654 × 5000` | `37` | `11` |
| Drifted worktree | `42` | `9` |
| Reconciled worktree | `37` | `11` |

因此 `11 → 9` 是 Goal pause/abort/fallback lifecycle 改變造成的 episode segmentation 與 completion drift，不是 WAIT parser 或 golden 文字定義漂移。

## 11. Production vs Harness Attribution

證據支持 production attribution：

- failing test 的 canonical parser、hash 欄位與 WAIT episode 定義在修正前後沒有變更。
- failure 可在獨立 JVM 三次重現。
- 只移除被 session audit 識別的 production lifecycle drift 後，原 golden 無需修改即恢復。
- 若是 harness definition drift，單純回復 production branch 不應同時恢復 hash、source count 與 WAIT completion 三組 independent evidence。

因此不是 B — `HARNESS_DEFINITION_DRIFT`。

## 12. Other Retail Isolation

本次沒有修改其他 Retail 策略，也沒有把 Kevin cadence/risk state 注入其他 actor。Phase2B.3 activation comparison 的 actor-level hard invariant 仍為 `true`、`violations=[]`。

同一 shared market 下的觀察值如下；它們不是要求跨模式完全相同的 benchmark：

| Mode | Market transactions | Other Retail fills | Final price | Hard invariant |
|---|---:|---:|---:|---|
| `LEGACY` | 6728 | 3104 | 21.15 | PASS |
| `PHASE2B_COMPATIBILITY` | 6872 | 3129 | 16.35 | PASS |
| `PHASE2B2_GOAL_AWARE` | 6833 | 2471 | 9.94 | PASS |

差異可由 shared-market feedback 解釋；沒有發現 second Trader、second Account、second Portfolio 或其他 Retail cadence contamination。

## 13. Legacy Parity

三模式仍保留：

- `LEGACY`
- `PHASE2B_COMPATIBILITY`
- `PHASE2B2_GOAL_AWARE`

現有 rollback assertions `candidate → Phase2B.2 → compatibility → Legacy` 全部 PASS，且 `defaultChange=NO`。產品 default 仍為 `LEGACY`，其他 Retail 維持 legacy path；本次 reconciliation 沒有刪除或升格任何 canonical mode。

## 14. Root Cause Classification

主要分類：**D — UNEXPECTED_PRODUCTION_BEHAVIOR_DRIFT**。

| Enum | 判定 | 理由 |
|---|---|---|
| A `STALE_FIXTURE` | NO | 原 golden 在回復 production branch 後精確通過。 |
| B `HARNESS_DEFINITION_DRIFT` | NO | canonical hash 與 WAIT 定義未漂移。 |
| C `EXPECTED_PRODUCTION_SEMANTIC_CHANGE` | NO | 這些 lifecycle 變更不是本階段 sign-off 的 expected scope。 |
| D `UNEXPECTED_PRODUCTION_BEHAVIOR_DRIFT` | YES | 後續 worker 未核准變更改寫 fallback / Goal lifecycle。 |
| E `RNG_DRAW_ORDER_DRIFT` | NO | seed hash 精確恢復，沒有新增 diagnostics draw。 |
| F `TEST_ENVIRONMENT_DRIFT` | NO | fresh process deterministic，完整 suite 修正後通過。 |
| G `MIXED_CAUSE` | NO | 沒有第二個獨立根因需要共同解釋 failures。 |
| H `UNKNOWN` | NO | 已有可重現、可定位、可反向驗證的根因。 |

## 15. Fix / Reconciliation

本次採用最小、可回滾的 reconciliation：

- `RiskRecoveryPolicy`：恢復 max-pause 期間 bounded defensive maintenance；不因 `fallbackActive` 直接 suppress defensive decision，也不錯誤清空 tracked Goal identity。
- `GoalAwareRetailExecutionStrategy`：恢復 fallback 仍產生 risk-owned defensive proposal / explicit fallback diagnostic 的 frozen semantics；移除 worker 新增的 transient reset contract。
- `KevinGoalCoordinator`：移除 worker 新增的自動 max-pause abort、re-pause count abort、mode-switch abort/reset 與 lifecycle transient reset；保留原 Goal `PAUSED`、bounded maintenance、risk resolved 後 resume 的契約。
- `RiskRecoveryPolicyTest`：恢復 bounded defensive maintenance assertion，確認 max pause 仍為 fallback active、unresolved、state `FALLBACK` 且有 non-null SELL MARKET risk override。
- `GoalAwareRetailExecutionStrategyTest`：移除後續 worker 新增、期待「fallback 不建立 order」的衝突測試；該 expectation 與 Phase2B.2 sign-off 的 bounded defensive maintenance 語意相反。

以上是本階段真正的修正；沒有調整 cadence 6/3/3、2/4 candidate、confidence threshold、Risk threshold、Goal target 或市場撮合/帳務程式。

### Intentional behavior differences

相對於被污染的 worktree，修正後會保留原本明確 sign-off 的差異：max-pause 時 Goal 維持 `PAUSED`，仍可執行 bounded defensive maintenance；不自動 resume、不把 `BUILD_POSITION` 改成 `REDUCE_POSITION`，也不建立新 GoalType。這是恢復契約，不是新增 tuning 行為。

## 16. Golden Update Justification

**Golden：NOT UPDATED。**

若更新為 drifted 值，會把未核准 production regression 正規化，並掩蓋：

- V6 hash `05cda0f20a54218c → 33d5f7399efb2379`；
- source `1053 → 880`；
- completed WAIT `11 → 9`。

回復後三組值自動回到 historical control，故沒有任何更新 golden 的正當性。

## 17. V2 Impact

本次 reconciliation 沒有改動 V2 cadence、Goal-aware strategy、SmartOrderPlanner、OrderBook 或 AccountLedger。相對於已核准的 Phase2B.3.2D / final-gate baseline，**V2 behavior changed：NO**。

相對於被 worker 污染的當時 worktree，某些 shared-market metrics 會隨 lifecycle state 回復而變動；這是移除 unintended drift 的預期結果，不是 V2 tuning。

現有 final-gate evidence 仍維持：V2 `CONDITIONAL_PASS`、V4 `REVIEW`、preferred=`V2`、activation readiness=`CONDITIONAL`。本階段沒有因 historical controls 恢復而自動把 V2 變成 production default。

## 18. Determinism

**PASS。**

- 三次獨立 pre-fix reproduction 每次得到相同 drift，證明 drift 可 deterministic 重現。
- 修正後 V6 `42 × 1500` trace/state/source 精確回復。
- `KevinControlledCadenceTuningTest` 的 B0/V6/V4/V3/V2 deterministic replay 全部 PASS。
- targeted support run 的 replay fingerprint/state/lifecycle 全部 PASS。
- 完整 Maven suite 無 deterministic failure。

## 19. Hard Invariants

**PASS。** 目前 reconciliation 沒有觸碰 matching/accounting truth；full suite 與 goal-aware activation comparisons 的 hard checks 均通過：

- `OrderBook` 仍是唯一 matching engine。
- `UserAccount / AccountLedger` 仍是唯一 writable accounting truth。
- Price 只由實際正成交改變。
- `actor.kevin` stable identity 不變。
- 沒有第二個 Trader、Account 或 Portfolio。
- Goal progress 只使用 settled holdings / settled transaction evidence。
- 沒有新增 architecture/diagnostics Random draw。
- WAIT zero-intent、非 execution、非一般 trade cooldown 已保持。
- private Goal / Tactical / Risk state 沒有進入正式 UI。

## 20. Maven Full Suite

最後執行結果：

```text
mvn -q -DskipTests compile  -> PASS
mvn -q test                 -> PASS
Tests run: 304, Failures: 0, Errors: 0, Skipped: 2
git diff --check             -> PASS
```

兩個 skipped 是既有 headless/UI lifecycle 條件，沒有 failure 或 error。Targeted reconciliation controls 亦已通過：support run 與 controlled tuning run 均為 `1/0/0/0`。

304 而不是修正前 305，是因為移除了後續 worker 新增、非 historical baseline 且與 frozen bounded maintenance contract 衝突的單一測試；不是修改 golden 來讓 suite 通過。

## 21. Remaining Risks

- V2 仍是 conditional，不是 production activation approval；formal cross-seed tail 與少量 pause oscillation / cooldown mismatch 仍需產品 review。
- 本階段沒有保存 drift 發生前的完整 per-tick artifact，故 first divergence 已定位到 fallback branch，但沒有虛構 exact tick。
- Other Retail 的 shared-market fill 差異仍需以 actor-level benchmark 持續觀察，不能要求不同 Kevin mode 的 market end state 完全相同。
- `git diff --check` 顯示既有 Windows LF/CRLF normalization warning，但沒有 whitespace error；這不是本次行為根因。
- 尚未進行新的正式 4×1500 + 5000 activation rollout，也沒有把任何 candidate 設為 default。

## 22. Activation Readiness

**Ready for explicit V2 activation review：YES。**

這個 YES 只表示 historical baseline 已恢復、V2 evidence 可被信任並可交由產品／企劃進行明確 review；不表示自動 activation。V2 gate 本身仍為 `CONDITIONAL_PASS`，整體 activation readiness 仍為 `CONDITIONAL`。

## 23. Default (LEGACY)

```text
Default = LEGACY
```

Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三種 rollback mode 都保留。沒有改 production default，也沒有自動啟動 V2。

## 24. Phase2C

```text
Phase2C = NOT_STARTED
```

本階段沒有開始林國雄、老王、Black Shark Capital、永盛投資、Alpha Trading、Belief、Memory、Relationship 或任何 Phase2C implementation / activation work。

## Git diff summary

本次 reconciliation 直接涉及：

- `StockMainAction/src/main/java/StockMainAction/model/agent/RiskRecoveryPolicy.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/GoalAwareRetailExecutionStrategy.java`
- `StockMainAction/src/test/java/StockMainAction/model/agent/RiskRecoveryPolicyTest.java`
- `StockMainAction/src/test/java/StockMainAction/model/strategy/GoalAwareRetailExecutionStrategyTest.java`
- `docs/implementation/phase-2b33a-historical-control-drift-reconciliation-report.md`

工作樹仍保留前序 migration 的 tracked 與 untracked 變更；`git diff --stat` 的 tracked 部分為 14 files、555 insertions、34 deletions，不能將其全部歸因於本階段。Golden、cadence profile、OrderBook、AccountLedger 與正式 UI 未因本次 reconciliation 被改寫。
