# Phase 2B.4F.4 — Lao Wang V1 Activation Gate & Behavior Freeze Report

## 1. Executive Decision

**Phase2B.4F.4：PASS。**

Lao Wang V1 通過本階段 activation gate，正式決策為 **ACCEPT_V1**。這個決策只接受
`actor.lao_wang` 的 actor-scoped runtime profile；不切換 startup default、不把 policy
數值泛化到其他 Retail，也不開始 Phase2C。

本次 gate 的判定是確認候選行為是否穩定、相干、有界、可重演、可回滾並足以 freeze，
不是確認它已經是全域最佳策略。

## 2. Candidate Baseline

候選綁定：

- stable identity：`actor.lao_wang`
- legacy trader：`RetailInvestor3`
- personality：`CONTRARIAN`
- owner：既有 `RetailInvestorAI` instance
- account：既有 owner account／`AccountLedger`
- mode：明確由 test 啟用 Lao Wang candidate；production startup default 沒有改變

Phase2B.4F.3 已先完成 Goal lifecycle／thesis invalidation implementation；本 phase 只做
activation evidence、decision 與 freeze，沒有修改 lifecycle threshold、risk、cadence 或
strategy tuning。

## 3. Frozen Contract

| Contract | Frozen value |
|---|---:|
| Opposite evidence count | 300 |
| Weighted opposite pressure | 180.0 |
| No-progress threshold | 500 ticks |
| Opposite evidence age | 500 ticks |
| Max active Goal age | 3000 ticks |
| Same-direction recreation cooldown | 50 ticks |
| Meaningful settled progress | `ceil(targetDelta * 1%)`, min 1 |
| Compatible pressure decay | 0.5 |
| Progress pressure decay | 0.75 |

四項 primary thesis gate 必須同時成立：

`count >= 300`、`pressure >= 180`、`no-progress >= 500`、`opposite age >= 500`。

另外凍結：completion-first、settled-only GoalProgress、terminal structured reason、
invalidation tick zero intent、same-direction cooldown 及 terminal non-revival。

完整 contract 已寫入 `docs/architecture/lao-wang-v1-behavior-contract.md`。

## 4. Formal Seed Matrix

正式執行 matrix：

| Seed | Horizon | Goals | Completed | Thesis invalidated | Expired | Replaced | Active end | WAIT | HOLD | ALLOWED | Source |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 | 1500 | 2 | 0 | 1 | 0 | 0 | 1 | 453 | 974 | 24 | 1500 |
| 1001 | 1500 | 17 | 11 | 0 | 0 | 5 | 1 | 346 | 1067 | 86 | 1500 |
| 20260911 | 1500 | 9 | 4 | 0 | 0 | 4 | 1 | 408 | 1076 | 16 | 1500 |
| 987654 | 1500 | 2 | 0 | 1 | 0 | 0 | 1 | 455 | 982 | 14 | 1500 |
| 987654 | 5000 | 6 | 0 | 5 | 0 | 0 | 1 | 1531 | 3210 | 14 | 5000 |

每個 run 都有 WAIT、HOLD、ALLOWED；source evaluation count 等於 horizon，duplicate
source evaluation 為 0。

## 5. 10000 Stability Run

新增並通過 `987654 / 10000` stability-only run：

- goals：11
- thesis invalidated：10
- expired：0
- active at end：1
- WAIT：3091
- HOLD：6405
- ALLOWED：14
- source evaluations：10000
- duplicate source evaluations：0
- suspicious active-end：0
- same-direction cooldown violation：0
- same-tick replacement：0
- auto reverse：0
- invalidation-tick intents：0
- initial／final market inventory：一致

此 10000 run 是 candidate stability evidence，不宣稱 legacy parity，也沒有以它改動任何
production threshold。

## 6. Lifecycle Distribution

五個正式／soak runs 合計：47 個 Goal history entries，其中 15 個 `COMPLETED`、17 個
thesis invalidated、9 個 compatibility `REPLACED`，以及 6 個 horizon active-end Goal。

所有 terminal Goal 都有 structured termination reason。完成使用 `TARGET_REACHED`；
thesis 使用 `THESIS_INVALIDATED_OPPOSITE_EVIDENCE`；compatibility replacement 使用
`REPLACED`。本次 matrix 沒有自然產生 `GOAL_EXPIRED`。

## 7. Invalidation Evidence

activation test 對每個 thesis termination 交叉核對 lifecycle snapshot、Goal history、
updated tick 與 progress：

- count、pressure、no-progress、opposite age 四項 primary gate 均達 frozen threshold。
- completion-first 維持：thesis evidence 不得對已完成 Goal 產生錯誤 terminal reason。
- termination snapshot 的 evaluation tick 不晚於 Goal updated tick。
- thesis transition 不把 termination reason 退化成一般 `REPLACED`。

因此 thesis invalidation 判定為 **PASS**。

## 8. Expiry

正式 1500／5000／10000 runs 都沒有自然觸發 `GOAL_EXPIRED`，所以本項 run evidence 為
**NOT_TRIGGERED**，不是把未觀察事件誤報為通過長跑。

expiry 的 active-age、completion-first、reason separation 由既有 Lao Wang lifecycle
pure policy／implementation tests 覆蓋；contract 已固定 active logical age 3000 ticks。

## 9. WAIT / HOLD / ALLOWED

本次驗證正式保留三種 execution semantics：

| Disposition | 驗證語意 |
|---|---|
| WAIT | Goal ACTIVE、tactical assessment actionable，但方向與 Goal 相反；zero intent |
| HOLD | neutral／低信心／不可執行／no-op／terminal 或 gate closed；zero intent |
| ALLOWED | tactical 與 Goal 相容、risk／execution 可執行，保留 intent |

具體 hard checks：

- `BUILD_POSITION + normal BEARISH → WAIT`。
- `REDUCE_POSITION + normal BULLISH → WAIT` 的 matrix logic 保留在 strategy contract。
- WAIT 必須保留 ACTIVE Goal，不能只是 compatibility `BLOCKED_BY_GOAL` 改名。
- HOLD 不得帶 intent。
- ALLOWED 必須帶 intent，且 active Goal 下 directional action 必須相容。

WAIT／HOLD 正式分離：**PASS**。

## 10. Temporary Opposite Persistence

每個正式 run 都觀察到 temporary opposite evidence 造成 WAIT 並保留 Goal ACTIVE；單一或
短期相反 observation 不會立即 abort。1001／Goal1 另有 256 次 opposite evidence 但未
達 300 primary count gate，且保留 18 次 compatible ALLOWED／settled progress evidence，
因此 recoverable behavior 未被提前殺死。

## 11. Pathological Reference

`987654 / 5000 / actor.lao_wang.goal.1` 是 hard reference：

- Goal1 在 horizon 前終止。
- state：`ABORTED`。
- reason：`THESIS_INVALIDATED_OPPOSITE_EVIDENCE`。
- lifecycle evidence 通過 300／180／500／500 primary envelope。
- 沒有 same-tick replacement、auto reverse 或 invalidation-tick intent。

pathological lock-in：**RESOLVED**。

## 12. Recoverable Reference

`1001 / 1500 / actor.lao_wang.goal.1`：

- 未以 thesis invalidation 終止。
- opposite count 為 256，低於 frozen 300 primary gate。
- compatible settled progress 從 1787 增至 10504 的 evidence 被保留。
- 沒有把暫時反向訊號誤判成不可恢復。

recoverable Goal preservation：**PASS**。

## 13. Active-end Classification

啟動測試提供以下 classification：

- `HEALTHY_ACTIVE`
- `PENDING_PROGRESS`
- `NEAR_INVALIDATION`
- `NEAR_EXPIRY`
- `SUSPICIOUS_LOCKIN`

本次所有 6 個 active-end Goal 都分類為 `PENDING_PROGRESS`；`SUSPICIOUS_LOCKIN` 計數為
**0**。剩餘 Goal 的 evidence 尚未同時達四項 primary gate，也沒有超過 active-age backstop，
因此不把「仍 ACTIVE」直接當成 bug。

## 14. No-progress Handling

zero-progress 不是單獨的 thesis failure。activation checks 重新確認：

- 1001／Goal17 不被強制套用 thesis reason。
- 20260911／Goal9 不被強制套用 thesis reason。
- no-progress 只有在與 count、pressure、opposite age 同時滿足時才形成 thesis invalidation。
- 若未來只達 active-age backstop，合法結果仍是 `GOAL_EXPIRED`。

## 15. Anti-thrash

所有 formal、soak、10000 runs 的 hard guard 均為 0：

- same-direction recreation within 50 ticks：0。
- same-tick replacement after invalidation：0。
- automatic reverse BUILD↔REDUCE：0。
- invalidation-tick order intent：0。

terminal transition 只終止原 Goal，下一個 normal evaluation 才可能建立後續 Goal，並受
cooldown eligibility 約束。

## 16. Termination Integrity

驗證項目：

- terminal Goal ID、state、structured reason、updated tick 一致。
- `COMPLETED` 只能使用 `TARGET_REACHED`。
- `ABORTED` 不得使用 `TARGET_REACHED`。
- thesis invalidation 與 expiry reason 不混淆。
- history 中同一 Goal terminal 後不再回到非 terminal state。

結果：**PASS**。

## 17. Terminal Non-revival

Goal history replay 對所有 run 執行 terminal non-revival assertion。後續 order maintenance
與 settlement 不會把 terminal Goal 改回 ACTIVE；open order 仍由既有 maintenance path
處理，沒有新增 Goal-owned order attribution。

結果：**PASS**。

## 18. Canonical Pause Interval Trace

Lao Wang V1 的 production risk adapter 仍是最小 normal／invalid-market adapter；本次
activation run 的 `riskOverrideTicks=0`、`pausedEnd=0`，因此 Lao Wang canonical pause
interval trace 為 **0 intervals**。這是符合 scope 的 empty trace，不是漏記：本 phase 不把
Kevin 式 bounded risk recovery 偷渡給 Lao Wang。

既有 Kevin canonical pause interval diagnostics、bounded defensive maintenance 與 risk
recovery tests 仍由 Kevin test suite 覆蓋，沒有因本 phase 改動。

## 19. Source Exactly Once

每個 run 的 source evaluation count 等於 horizon：

- 4 × 1500：各 1500。
- 987654 × 5000：5000。
- 987654 × 10000：10000。

`duplicateSourceEvaluationCount` 全部為 0。`lastDecision` 是 cached observation；測試只
對新 decision tick 計數，並以 source counter 驗證每個 model tick 的 source exactly once，
避免把 stale diagnostic trace 重複計為新決策。

## 20. Determinism

42／1500 candidate route replay 以以下資料組成 SHA-256 fingerprint：

- Goal history 與 lifecycle snapshot。
- TacticalAssessment、ExecutionProposal、OrderIntent。
- account snapshot、open orders、transactions。
- market price、inventory、transaction count。

第一次與 replay fingerprint 一致；source count 也一致。結果：**PASS**。

## 21. RNG Preservation

本 phase 沒有新增 production random draw。Lao lifecycle policy 不建立自己的 Random，
activation harness 只使用固定 seed 與 fixed Clock；diagnostics／fingerprint／test assertion
不會改變 market RNG consumption。

結果：**PASS**。

## 22. Account / Settlement

activation run 與既有回歸共同驗證：

- Lao Wang 仍使用既有 RetailInvestor3 owner／account identity。
- cash、frozen cash、shares、frozen shares 不為負。
- Goal progress 只從 settlement 後 settled holdings 評估。
- submit、freeze、pending、cancel、reject 不直接完成 Goal。
- lifecycle policy 不寫帳務、持股或 frozen state。

Account／Settlement integrity：**PASS**。

## 23. OrderBook / Market

- 所有 candidate intent 仍進入既有 Retail execution gateway 與同一 `OrderBook`。
- lifecycle transition 不直接 set price、不直接 match、不旁路 settlement。
- open orders 經 well-formed assertion。
- price 保持 finite、positive；既有 core tests 驗證成交後才改價。
- market inventory run 前後守恆。

OrderBook／Market integrity：**PASS**。

## 24. Inventory

每個 activation run 都比較 initial／final `model.calculateMarketInventory()`，結果一致；
10000 stability run 也沒有 inventory drift。結果：**PASS**。

## 25. Rollback

Lao Wang rollback regression 通過：

- candidate → Legacy 可回退。
- fallback 不建立第二個 account、trader 或 portfolio。
- Phase2B compatibility 與 Phase2B.2 goal-aware path 都仍存在。
- global／startup default 沒有被改成 candidate。

三模式 rollback：**PASS**。

## 26. Kevin Regression

完整 Maven suite 中 Kevin 的 cadence、goal-aware activation、final activation gate、long-run、
tactical actionability、rollback 與 default LEGACY tests 全部通過。Kevin V1 維持
**FROZEN**，沒有更新 Kevin golden，也沒有把 Lao Wang threshold 或 lifecycle state
注入 Kevin。

## 27. Black Shark Regression

完整 suite 中 Black Shark parity、long-run、risk、tactical、rollback 與 institutional
integration tests 全部通過。Black Shark V1 維持 **ACCEPTED**；不使用 Lao Wang 的
300／180／500／500、3000 age 或 50 cooldown。

## 28. Other Actor Isolation

本 phase 沒有修改其他 Retail、林國雄、老王以外角色、Yongsheng、Alpha Trading 或
Phase2C。Lao Wang policy 仍由 actor-specific adapter／policy 擁有，沒有改寫 generic
default lifecycle，也沒有新增 generic risk recovery。

結果：**PASS**。

## 29. Information Boundary

Goal、TacticalAssessment、RiskAssessment、termination evidence、active age、cooldown、
source diagnostics 與 fingerprint 都是 actor-private／validation data：

- 不加入正式 Career UI。
- 不透過 MainView actor projection 洩漏真值。
- 不暴露未送出 order、Goal target、private inventory、risk state 或 termination reason。
- debug／test output 只存在受控測試與 report。

既有 `MainViewNamedActorProjectionTest` 與 full suite 通過。結果：**PASS**。

## 30. Actual Added / Modified Classes

本 phase 沒有修改 production Java class；新增的 activation evidence test class 為：

- `StockMainAction.model.LaoWangV1ActivationTest`

測試涵蓋 formal matrix、5000 soak、10000 stability、deterministic replay、lifecycle
classification、WAIT／HOLD／ALLOWED、termination、anti-thrash、account、orders、market
與 fingerprint。

測試 harness 只修正了 `lastDecision` cached trace 的觀察邊界，不改變 production runtime。

## 31. Maven / Compile / Diff

本次已執行：

- `mvn -q -DskipTests compile`：**PASS**。
- `mvn -q test`：**PASS**，`Tests run: 399, Failures: 0, Errors: 0, Skipped: 2`。
- `mvn -q -Dtest=LaoWangV1ActivationTest test`：**PASS**，1 test、0 failure、0 error。
- `git diff --check`：在本報告建立後執行並記錄為 **PASS**。

## 32. Risks / Remaining Risks

1. Expiry 在本次 10000 tick candidate stability run 沒有自然觸發；其正確性目前依 pure
   policy／implementation tests，未宣稱長跑 observed。
2. Lao Wang risk adapter 維持最小 normal／invalid behavior；本 phase 沒有 Kevin 式
   `PAUSED + bounded defensive maintenance` production route。這是 scope boundary，不是
   未記錄的行為差異。
3. Candidate 在固定 seed 下以 SELL／WAIT／HOLD 為主，ALLOWED 數量相對少；這是
   CONTRARIAN profile 的現況 evidence，後續若要調 tactical actionability 必須另開 phase，
   不得回寫本 frozen contract。
4. 10000 run 是 stability evidence，沒有 legacy parity control；日後若要做 parity，需
   另立 validation scope。
5. acceptance 仍是 actor-scoped，不代表 cross-day persistence、Belief、Memory、
   Relationship 或全角色 migration 已完成。

## 33. Decision

最終決策：

- Lao Wang V1：**ACCEPT_V1**。
- Runtime candidate：**ACCEPTED**。
- Startup default：**LEGACY**。
- Kevin V1：**FROZEN**。
- Black Shark V1：**ACCEPTED**。
- Phase2C：**NOT_STARTED**。

## 34. Phase2C Timing

建議：**AFTER_YONGSHENG**。

理由：目前已有兩個 Retail personality（Kevin、Lao Wang）與一個 institutional family
（Black Shark）通過受控 runtime evidence；下一步先以 Yongsheng 驗證另一個 institutional
reuse／family boundary，再決定是否把 Belief／Memory／Relationship 放到共用 runtime
之前。這能保留 actor-scoped rollback，避免在第三個 family evidence 尚未完成時擴大
domain semantics。

## 35. Recommended Next

建議下一 phase 為：

**Phase 2B.4G — Yongsheng Institutional Reuse**

只做 planning／implementation／activation gate 所需的受控 institutional slice；不在本次
自動開始，不開始 Phase2C，也不修改 startup default。

## 36. Git Diff Summary

F.4 scope 變更：

- 新增 `StockMainAction/src/test/java/StockMainAction/model/LaoWangV1ActivationTest.java`。
- 新增 `docs/architecture/lao-wang-v1-behavior-contract.md`。
- 新增本報告。
- 更新 `docs/architecture/migration-plan.md` 的 F.4 acceptance status。
- 更新 `docs/architecture/gaps.md` 的 activation evidence 與 remaining gaps。
- 更新 `docs/architecture/domain-model.md` 的兩個 Retail personality + institutional
  runtime evidence。
- 沒有刪除 Legacy、Phase2B compatibility 或 Phase2B.2 goal-aware path。
- 沒有修改 OrderBook、UserAccount／AccountLedger、價格形成、settled progress owner 或
  startup default。

## 37. Phase2B.3 / Phase2C Boundary

本 phase 只使用既有 activation／stability evidence infrastructure；沒有啟動 Kevin 的
正式 Phase2B.3 campaign，也沒有開始 Phase2C。後續工作必須以本 report 與 frozen contract
為 baseline，另行建立 phase specification、acceptance criteria、rollback 與 reviewer
evidence。
