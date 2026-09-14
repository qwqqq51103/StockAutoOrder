# Phase 2B.3.4 — Kevin V1 Activation Decision & Freeze Report

日期：2026-09-12  
分支：codex/phase2b2-goal-aware-tactical-strategy  
範圍：actor.kevin only  
Phase2C：NOT STARTED

## 1. Executive decision

本階段結論：

- Phase2B.3.4 Implementation：**PASS**
- Kevin V1 Decision：**ACCEPT_V1**
- Accepted V1 Profile：**V2**
- Tactical re-check：**2 ticks**
- Global default：**LEGACY**
- Phase2B status：**COMPLETE**
- Phase2C：**NOT STARTED**

V2 被接受為 Kevin 的 approved V1 behavior profile，但不是 Global product default。這個決定是基於已完成的 historical control reconciliation、既有 final-gate evidence、clean rebuild 後的完整 Maven suite，以及 hard invariant／rollback／determinism evidence。剩餘事項均已分類為 V1 accepted risk、future hardening 或 diagnostic-only，沒有 BLOCKER。

本階段沒有新增 Phase2B.3 activation campaign、沒有改寫 golden、沒有開始 Phase2C，也沒有改動其他 actor。

## 2. Decision basis

本次只採用以下三份前序文件作為主要 evidence：

1. docs/implementation/phase-2b32d-controlled-cadence-tuning-report.md
2. docs/implementation/phase-2b33-kevin-final-activation-gate-report.md
3. docs/implementation/phase-2b33a-historical-control-drift-reconciliation-report.md

Phase2B.3.2D 已將 V2 定為 preferred candidate，cadence 為 2 / 3 / 3；V4 僅為 fallback evidence。Phase2B.3.3 的 V2 gate 為 CONDITIONAL_PASS、V4 為 REVIEW，並已通過 determinism、hard invariants、WAIT/HOLD、bounded pause 與 rollback guards。Phase2B.3.3A 將造成歷史 control drift 的 root cause 分類為 UNEXPECTED_PRODUCTION_BEHAVIOR_DRIFT，回復 max-pause bounded defensive maintenance 與 Goal lifecycle 後，沒有更新 golden 即恢復：

- V6 seed 42 × 1500：actionability trace 05cda0f20a54218c、state 277d5c34fca33bdb、source evaluations 1053。
- V2 candidate seed 987654 × 5000：total WAIT episodes 37、completed normal WAIT re-entry 11。
- reconciliation 後 V2 behavior 相對於已核准 baseline：NO CHANGE。

因此，3.3 的 conditional activation readiness 在 3.3A 之後已具備可信的 control baseline；本階段把它提升為 Kevin-only V1 acceptance，而不是把它誤寫成 Global default activation。

## 3. Pre-freeze worktree audit

Freeze 前已檢查 worktree。當時 branch 為 codex/phase2b2-goal-aware-tactical-strategy，沒有 staged change。工作樹原本已包含前序 migration 與其他 user-owned／PDCC 變更，本階段沒有對 source 或使用者既有檔案做 revert、move、clean 或覆寫。為排除 Maven stale bytecode，僅清理 `StockMainAction/target` 建置產物並重新 clean rebuild。

### Tracked modified files observed before this report

- StockMainAction/pom.xml
- StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java
- StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java
- StockMainAction/src/main/java/StockMainAction/model/bot/AdaptiveBotStrategy.java
- StockMainAction/src/main/java/StockMainAction/model/bot/BotDecision.java
- StockMainAction/src/main/java/StockMainAction/model/bot/BotRiskManager.java
- StockMainAction/src/main/java/StockMainAction/model/bot/BotStrategy.java
- StockMainAction/src/main/java/StockMainAction/model/bot/RegimeAwareBotStrategy.java
- StockMainAction/src/main/java/StockMainAction/model/bot/SmartOrderPlanner.java
- StockMainAction/src/main/java/StockMainAction/model/game/CompetitionTracker.java
- StockMainAction/src/main/java/StockMainAction/view/MainView.java
- StockMainAction/src/test/java/StockMainAction/model/game/CompetitionTrackerTest.java
- docs/architecture/domain-model.md
- docs/architecture/gaps.md
- docs/architecture/migration-plan.md

### Untracked files observed before this report

- StockMainAction/src/main/java/StockMainAction/devtools/
- StockMainAction/src/main/java/StockMainAction/model/agent/
- StockMainAction/src/main/java/StockMainAction/model/bot/CooldownCommitMode.java
- StockMainAction/src/main/java/StockMainAction/model/strategy/ 下的 Phase 2B strategy／adapter files
- StockMainAction/src/test/java/StockMainAction/devtools/
- StockMainAction/src/test/java/StockMainAction/model/ 下的 Kevin long-run／cadence／activation tests
- StockMainAction/src/test/java/StockMainAction/model/agent/、model/bot/、model/strategy/ 測試
- StockMainAction/src/test/java/StockMainAction/view/MainViewNamedActorProjectionTest.java
- docs/architecture/decisions/ADR-0002-pdcc-read-only-boundary.md
- docs/implementation/ 下的前序 migration reports
- docs/ui/pdcc-information-architecture.md
- docs/ui/pdcc-wireframes.md

本階段新增或修改的文件只有：

- 新增 docs/architecture/kevin-v1-behavior-contract.md
- 新增 docs/implementation/phase-2b34-kevin-v1-activation-freeze-report.md
- 更新 docs/architecture/migration-plan.md
- 更新 docs/architecture/domain-model.md
- 更新 docs/architecture/gaps.md

沒有新增 production Java code；先前 Phase 2B code 與 tests 都保留在原 worktree。

## 4. Accepted V1 profile

V2 frozen profile：

| 參數 | V1 值 | ownership |
|---|---:|---|
| tactical re-check interval | 2 ticks | KevinCadencePolicy |
| trade cooldown fallback | 3 ticks | accepted-order cadence |
| rejection backoff | 3 ticks | rejection cadence |
| Goal recovery stable ticks | 3 | RiskRecoveryPolicy |
| max pause | 240 ticks | RiskRecoveryPolicy |

source suggested cooldown、Goal target、risk threshold、urgency/style threshold、OrderBook priority 與 AccountLedger settlement 沒有在本階段調整。

## 5. Final runtime flow

Kevin V1 的正式 flow 為：

Goal → legacy BotDecision → LegacyBotDecisionTacticalAdapter → TacticalAssessment → RiskRecoveryPolicy → GoalAwareRetailExecutionStrategy → ExecutionProposal → BotDecisionToOrderIntentAdapter → OrderIntent → Trader／StrategyPipeline／IntentExecutor → OrderBook → AccountLedger／UserAccount → settled GoalProgress。

GoalAwareRetailExecutionStrategy 是新 path 的 normal-decision owner；GoalDirectionCompatibility 不在新 path 的核心，只保留 compatibility mode。RiskRecoveryPolicy 只評估與產生 bounded defensive recommendation，不直接寫帳或送單；真正提交仍走既有 pipeline。

## 6. TacticalAssessment mapping

| source decision | normalized bias | actionable |
|---|---|---|
| BUY、quantity > 0、confidence >= 0.20 | BULLISH | yes |
| SELL、quantity > 0、confidence >= 0.20 | BEARISH | yes |
| HOLD、null、低信心、zero quantity | NEUTRAL | no |

BotDecision 採 ADAPT：保留 legacy compatibility，先由 adapter 形成 TacticalAssessment，再由 Goal-aware strategy 組合 Goal／Tactical／Risk。沒有把 BotDecision 直接升格成 canonical domain model。

## 7. WAIT / HOLD semantics

WAIT 與 HOLD 已正式分離：

- WAIT：Goal 有效、tactical assessment actionable 且有意義，但方向與 Goal 不相容；zero intent、非 execution、非 accepted trade、不消耗一般 trade cooldown。
- HOLD：沒有 actionable tactical proposal、低信心、不可執行、invalid market 或 no-op；不代表有一個有效但相反的市場方向。
- BUILD_POSITION + normal BEARISH：WAIT。
- REDUCE_POSITION + normal BULLISH：WAIT。
- 新 path 不把 BLOCKED_BY_GOAL 改名成 WAIT；BLOCKED_BY_GOAL 只留在 compatibility semantics。

## 8. Goal-aware strategy matrix

| Goal | normal tactical | result |
|---|---|---|
| BUILD_POSITION | BULLISH | ALLOWED，建立可執行 intent |
| BUILD_POSITION | BEARISH | WAIT |
| BUILD_POSITION | neutral／non-actionable | HOLD |
| REDUCE_POSITION | BEARISH | ALLOWED，建立可執行 intent |
| REDUCE_POSITION | BULLISH | WAIT |
| REDUCE_POSITION | neutral／non-actionable | HOLD |
| any Goal | defensive Risk | RISK_OVERRIDE，bounded defensive maintenance |
| any Goal | invalid market | HOLD |

Risk precedence 高於 normal tactical matrix。PAUSED Goal 不接受 normal Goal execution，只能依 RiskRecoveryPolicy 產生 defensive proposal 或 explicit fallback state。

## 9. ExecutionUrgency / ExecutionStyle

結論：**YES，實際影響 execution semantics**。

- urgency 由 SmartOrderPlanner 讀取 confidence、supporting flow、remaining Goal gap 與 aggressive opportunity。
- URGENT 且流動性足夠時，style 可成為 AGGRESSIVE。
- PASSIVE 會實際轉成較保守的 LIMIT offset。
- AGGRESSIVE 且 opposite-side liquidity 足夠時，會實際轉成 MARKET；流動性不足時不強制。
- RISK_OVERRIDE 固定走 EMERGENCY + DEFENSIVE，並透過 bounded defensive SELL。
- WAIT/HOLD 不產生 intent，因此 DEFERRED 不會被誤送為 order urgency。

因此這兩個 enum 不是只供 UI 或 diagnostics 顯示。

## 10. RiskRecoveryPolicy and max-pause fallback

RiskRecoveryPolicy 以 exposure、open order、stop distance、legacy risk override、market validity、pause age 與 stable ticks 判斷。

- 原 Goal 保持 PAUSED。
- paused 期間可做 bounded defensive maintenance。
- recovery 必須在 exposure safe、無 open-order obstruction、無 legacy risk override 且連續 stable 3 ticks 後才 resume。
- max-pause 240 ticks 只進入 FALLBACK 與 defensive maintenance／explicit diagnostics。
- 不自動 resume 原 Goal。
- 不將 BUILD_POSITION 改成 REDUCE_POSITION。
- 不新增 EXIT、FORCED_EXIT、PANIC_SELL GoalType。
- 不因單一 tactical signal 建立新 Goal。

## 11. Canonical pause interval trace

Canonical pause interval 的定義為：

~~~text
goalId, startTick, endTick, duration=endTick-startTick,
riskCause, closed, fallbackActive,
defensiveProposals, defensiveIntentTicks, defensiveFills,
positionStart, positionEnd, exposureDelta, resolved
~~~

其中 defensiveFills 是 Kevin 已 committed 的 settled defensive fills；它不等於 proposal 數、intent tick 或 submitted order。Phase2B.3.3/3.3A evidence 顯示 V2 沒有 unresolved long pause，且 10000 tick checkpoint 的 pause／risk／goal traces 在 bounded caps 內。trace 是 runtime validation evidence，不是 public UI state。

## 12. Acceptance matrix

| Gate | Result | Evidence |
|---|---|---|
| historical reconciliation | PASS | V6 hash/state/source 與 V2 WAIT control 恢復，未改 golden |
| full Maven suite | PASS | 319 tests，0 failures，0 errors，2 skipped |
| compile | PASS | mvn -q -DskipTests compile |
| determinism | PASS | transaction/state/lifecycle/ending fingerprints match |
| hard invariants | PASS | matching、accounting、price、identity、settled progress |
| WAIT/HOLD contract | PASS | final activation／actionability tests |
| redundant repeat | PASS | production-observable redundant ratio 0 |
| cadence-induced cancellation | PASS | 0 |
| unresolved long pause | PASS | no open pause at long-run gate；1489 guard pass |
| rollback | PASS | candidate → Phase2B.2 → compatibility → Legacy |
| Global default | PASS | remains LEGACY |

完整 suite 中的 final-gate／long-run classes 是既有 regression tests；本階段沒有另外開新的 Phase2B.3 activation campaign，也沒有把測試結果當成自動切換 default 的授權。

## 13. Risk classification

### BLOCKER

None. 沒有 compile failure、full-suite failure、determinism failure、hard invariant failure、lifecycle corruption、unknown drift 或 rollback failure。

### V1_ACCEPTED_RISK

- V2 formal cross-seed tail 仍是 REGIME_SENSITIVE_ACCEPTABLE，response 對市場 regime 敏感。
- Goal health 的 descriptive review flag 仍可能出現，但沒有 dead／failed Goal 或 unresolved long pause。

### FUTURE_HARDENING

- 少量 1–2 tick resume→repause oscillation。
- 少量 source cooldown 長於 order lifetime 的 mismatch。
- 10000 tick 以上 trace retention 與更長期 bounded storage。
- 以 actor-level benchmark 持續分辨 Kevin mode 對 shared-market fills 的影響。

### DIAGNOSTIC_ONLY

- raw same-fingerprint ratio；目前 production-observable redundant repetition 為 0，raw ratio 只保留供分析。
- PnL、ending assets、market range；這些是 descriptive evidence，不是 V1 activation KPI。
- zero-progress descriptive counts；目前不改 Goal lifecycle，也不當成 blocker。

## 14. Intentional behavior differences

相對於 Legacy／Phase2B compatibility，Kevin V1 有意識地：

1. 將相反但有意義的 tactical direction 表達為 WAIT，而非只回傳 BLOCKED_BY_GOAL。
2. 將 non-actionable、低信心與 no-op 保留為 HOLD。
3. 在 PAUSED risk episode 中保留原 Goal，允許 bounded defensive maintenance。
4. 用 V2 的 2/3/3 Kevin-only cadence 控制 source re-check、trade fallback 與 rejection backoff。
5. 讓 urgency/style 影響 LIMIT／MARKET／offset semantics。

這些差異只在 Kevin 的明確 goal-aware mode 生效；Legacy 與 compatibility rollback path 不被刪除。

## 15. Information boundary

Goal、TacticalAssessment、RiskRecovery、cadence state、pause interval 與 validation diagnostics 不會進入正式 UI，也不會成為其他 actor 可讀的 shared truth。正式 UI 只可透過既有 public actor projection 看到允許的結果；private state 留在 model／coordinator／test boundary。

## 16. Git diff summary

本階段實際寫入：

- 新增 docs/architecture/kevin-v1-behavior-contract.md。
- 新增 docs/implementation/phase-2b34-kevin-v1-activation-freeze-report.md。
- 更新 docs/architecture/migration-plan.md、domain-model.md、gaps.md，標記 Kevin Phase2B V1 COMPLETE、Global default LEGACY、Phase2C NOT_STARTED。

本階段沒有修改 production Java、OrderBook、AccountLedger、Goal/Tactical/Risk runtime code，也沒有清理既有 untracked files。整體 worktree 的其他 code、tests、PDCC 文件與 pom.xml 變更屬前序或 user-owned scope，不歸因於本 freeze。

## 17. Required A–W result

| 項目 | 結果 |
|---|---|
| A. Phase2B.3.4 Implementation | PASS |
| B. Kevin V1 Decision | ACCEPT_V1 |
| C. Accepted Profile | V2 |
| D. Tactical Re-check | 2 ticks |
| E. Full suite | 319 tests / 0 failures / 0 errors / 2 skipped |
| F. Compile | PASS |
| G. git diff --check | PASS，exit 0；只有 LF/CRLF normalization warning |
| H. Determinism | PASS |
| I. Hard invariants | PASS |
| J. WAIT Contract | PASS |
| K. HOLD Contract | PASS |
| L. Goal Lifecycle | PASS |
| M. Risk Contract | PASS |
| N. Matching/Accounting Contract | PASS |
| O. Kevin Identity | PASS |
| P. Rollback | PASS |
| Q. Remaining Blockers | NONE |
| R. Accepted Risks | regime-sensitive tail、少量 pause oscillation、低比例 cooldown mismatch、bounded trace retention |
| S. Global Default | LEGACY |
| T. Kevin V1 | V2 / ACCEPTED |
| U. Phase2B Kevin Status | COMPLETE |
| V. Recommended next phase | Phase2B.4（僅建議，不在本階段實作） |
| W. Phase2C | NOT_STARTED |

## 18. Phase2B.3.4 completion statement

Kevin V2 已成為可交付給遊戲企劃與產品 review 的 frozen V1 behavior profile。它可以被明確 opt-in 使用，但不會自動成為 Global default。任何後續 tuning、其他 actor、Global rollout 或 Phase2C 都必須另立 scope 與 sign-off。
