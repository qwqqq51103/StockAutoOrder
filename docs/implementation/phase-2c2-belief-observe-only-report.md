# Phase 2C.2 — Belief Observe-only Implementation Report

日期：2026-09-13  
範圍：`actor.lao_wang`；Phase2C.2 implementation correctness  
決策：**ACCEPT_OBSERVE_ONLY；GOAL_AWARE NOT ACTIVATED；Phase2C.3 NOT STARTED**

## 1. Scope and sign-off

本次依 Phase2C.2 implementation plan 實作 Observation Boundary、bounded Belief domain、Lao Wang observe-only runtime、tick queue、rollback 與 regression evidence。沒有開始 Kevin、Black Shark、Yongsheng、Memory、Relationship、Attention、PlayerHypothesis、Career persistence 或 GOAL_AWARE。

## 2. Baseline

修改前執行 `mvn -q test`：406 tests，0 failures，0 errors，2 skipped。既有 dirty worktree 變更均保留，未 reset、clean 或改寫 golden evidence。

## 3. 新增 production classes

`StockMainAction.model.belief`：

- `BeliefSubjectKind`、`BeliefSubject`、`BeliefProposition`、`BeliefKey`；
- `BeliefStance`、`BeliefLifecycle`、`BeliefRuntimeMode`；
- `EvidenceCategory`、`EvidenceSource`、`EvidenceDirection`、`Evidence`、`EvidenceContributionSummary`；
- `BeliefSnapshot`、`BeliefRead`、`BeliefView`；
- `BeliefUpdatePolicy`、`BeliefDecayPolicy`、`BeliefCapacityPolicy`、`BeliefUpdateResult`；
- `ActorBeliefState`、`ActorBeliefEngine`；
- `ObservationPhase`、`ActorObservation` 與 public/own typed projections：`PublicMarketObservation`、`PublicOrderBookObservation`、`PublicTradeFlowObservation`、`DerivedMarketObservation`、`OwnAccountObservation`、`OwnOrderObservation`、`OwnExecutionObservation`、`PublicEventObservation`、`ObservedOrder*`、`OwnExecutionKind`；
- `BeliefDiagnosticEntry`、`BeliefDiagnosticSnapshot`。

## 4. 新增 actor/runtime classes

- `LaoWangBeliefVocabulary`：五個 V1 versioned market propositions。
- `LaoWangBeliefExtractor`：以 Lao Wang actor policy 將有限 observation 轉成 bounded evidence。
- `ActorObservationAdapter`：唯一 legacy execution snapshot → typed observation bridge。
- `LaoWangBeliefRuntime`：mode boundary、engine ownership、post-settlement queue、bounded diagnostics。

## 5. 修改既有 classes

- `LaoWangRuntime`：持有 actor-local Belief facade；提供 mode、observation、own fill/submission projection 與 diagnostics delegate；不把 BeliefView 傳入 `NamedAgentRuntime`。
- `StockMarketModel`：新增 Lao Wang Belief mode API；tick start 套用 mode；decision 前建立 observation；settlement 後 queue own events；`addTransaction` 僅在 observe-only active 時記錄 primitive own-fill projection。

## 6. Final runtime flow

~~~text
StockMarketModel.runSimulationTick
  -> timeStep++ / LaoWangBeliefRuntime.applyModeAtTick
  -> existing market/institutional behavior
  -> createBotMarketFrame + existing MarketSnapshot
  -> Lao Wang ActorObservationAdapter
  -> prior-tick own execution delivery
  -> LaoWangBeliefExtractor
  -> ActorBeliefEngine.updateAtMostOnce
  -> discard immutable BeliefView
  -> existing Lao Wang LEGACY or Phase2B CANDIDATE execution
  -> existing Trader gateway
  -> OrderBook.processOrders(stock)
  -> UserAccount/AccountLedger settlement and price mutation
  -> own committed fills queue for next tick
~~~

## 7. TacticalAssessment mapping

Phase2C.2 沒有把 Belief 映射成 `TacticalAssessment`，也沒有將 Belief 接入 `GoalAwareRetailExecutionStrategy`。既有 Lao Wang legacy／Phase2B candidate path 仍由既有 tactical／goal／risk／execution ownership 處理；observe-only 的 view 在進入該 path 前即丟棄。

## 8. WAIT / HOLD semantics

本 phase 不產生也不改寫 `WAIT`／`HOLD`。既有 Phase2B.2 的正式分離保持不變；Belief 不得把 UNKNOWN、STALE、反證或 confidence 直接轉成 WAIT、HOLD、REDUCE、EXIT 或任何 OrderIntent。

## 9. Goal-aware strategy matrix

Phase2C.2 matrix 為 **未接入**：`Goal + TacticalAssessment + Risk → GoalAwareRetailExecutionStrategy` 仍是 Phase2B frozen execution path，Belief 沒有輸入 edge。後續若啟用，必須另立 Phase2C.4 contract；本 report 不宣稱已完成。

## 10. ExecutionUrgency / ExecutionStyle

本 phase 沒有新增或保留只供 Belief 顯示的 `ExecutionUrgency`／`ExecutionStyle` semantics。既有 Phase2B implementation 的 urgency/style 仍只由其 execution path 使用；Belief observe-only 不影響 execution。

## 11. RiskRecoveryPolicy

本 phase 不新增、不修改 RiskRecoveryPolicy。既有 Phase2B bounded defensive maintenance、PAUSED、hysteresis、stable ticks 與 fallback semantics 保持原狀；Belief 不可觸發 risk recovery。

## 12. max-pause fallback

本 phase 不新增 max-pause fallback 行為。既有 fallback 維持 `Goal PAUSED + defensive maintenance + explicit diagnostics/state`，不自動 resume、不將 BUILD 改成 REDUCE、不新增 EXIT/FORCED_EXIT/PANIC_SELL、不因單一 signal 建立 Goal。

## 13. Belief mode and rollback

`BELIEF_OFF` 是 production default；`OBSERVE_ONLY` 為明確 opt-in，mode 在下一 tick 套用並 reset private state；`GOAL_AWARE` enum 保留但 setter 拒絕啟用。Phase2B 的 Legacy、Phase2B compatibility、Phase2B.2 goal-aware 三種既有 mode 沒有刪除或改名。

## 14. Actor identity

只綁定既有 `actor.lao_wang` → `RetailInvestor3` → retail index 2 → `CONTRARIAN` delegate。沒有新增 Trader、Account、Portfolio，也沒有變更 Kevin 或 institutional identity。

## 15. Stable proposition identity

Belief subject equality 只使用 kind + stable key；display label 不參與 identity。Proposition 使用 namespace、propositionId、category、version；BeliefKey 使用 subject + proposition。沒有使用 list index、object identity、UUID 或 transaction/order ID。

## 16. Tactical evidence mapping

| Observation | Evidence category/source | Proposition effect |
|---|---|---|
| positive trend | PRICE_ACTION / PUBLIC_MARKET | breakout genuine support |
| high trend + RSI/volatility | PRICE_ACTION / DERIVED_PUBLIC | breakout exhausted support |
| negative reversal | PRICE_ACTION / PUBLIC_MARKET | breakout exhausted support |
| positive/negative aggregate imbalance | ORDER_BOOK / PUBLIC_ORDER_BOOK | buying/selling pressure support |
| wide spread or shallow depth | LIQUIDITY / DERIVED_PUBLIC | liquidity tightening support |

這些是 evidence，不是 market truth、profit objective 或 order instruction。

## 17. WAIT/HOLD and UNKNOWN boundary

UNKNOWN／STALE／RETIRED 只屬 Belief read semantics。它們不會進 `ExecutionProposal`，不會以字面轉換成 WAIT/HOLD，也不會改變既有 Goal lifecycle。

## 18. Belief update

更新為 deterministic bounded weighted signed support；support/contradiction 使用不同 gain 與 delta cap，strong contradiction 可較大但仍 bounded。普通單 tick sign conflict 先進 UNKNOWN hysteresis floor；反證不刪除 key。

## 19. Decay and lifecycle

Decay 使用 tick，不使用 wall clock。category retention、active floor、STALE/RETIRED threshold 均由 policy 固定；missing proposition 由 `BeliefView.read` 回傳 explicit UNKNOWN。

## 20. Capacity

active/private map 上限為 50 entries；每 key 最多 3 個 contribution summaries；diagnostic trace 上限為 64；不保存 raw observation history。

## 21. Observation boundary

`ActorObservation` 是 immutable aggregate；只包含 typed value/projection。`MarketSnapshot` 的 own 欄位沒有 broadcast 成 public data；own order 由 owner filter separately 建立。`OrderBook.snapshot()` 沒有進 Belief route。

## 22. Event boundary

`MarketEventDefinition.Effect` 只由 adapter讀取 public label/active，輸出 `PublicEventObservation`；raw `Impact`、coverage、direction、activity、target、future/undelivered event 不進 Belief state。

## 23. Own execution timing

accepted/rejected prepared-intent facts 與 committed own fills 先進 current tick queue；settlement callback 只將其移到 next-tick queue；下一次 pre-decision 才放入 observation，沒有同 tick re-decision。

## 24. Information boundary

其他 actor private account/order/Goal/Strategy/Risk/Belief/Memory、未提交 order、global truth comparator、future event 均不在 observation。diagnostics accessor 為 package-local validation seam，不是正式 UI model。

## 25. Goal isolation

Belief runtime 沒有 Goal coordinator、Goal policy、TacticalAssessment、RiskAssessment 或 OrderIntent input；`BeliefView` 不傳給 `NamedAgentRuntime`。Goal progress 仍只讀 settled holdings。

## 26. Account and market invariants

本次未修改 OrderBook matching、UserAccount/AccountLedger settlement 或 Stock price mutation。所有交易仍走既有 Trader gateway → OrderBook → settlement；Belief 只讀 projection/queue。

## 27. RNG and determinism

新增 domain、adapter、extractor、decay、diagnostics、fingerprint、mode switch 沒有 `Random`。Evidence 與 snapshot 以 deterministic sort，fixed seed control-pair fingerprint 相同。

## 28. Diagnostics

`BeliefDiagnosticSnapshot` 保存 mode、tick、bounded counters、current immutable view、當 tick 最多 16 筆的 immutable `lastEvidence` projection 與 bounded fingerprint trace。它不保存 raw order/account references，不進 UI/Career save，也不依賴 truth comparator。

## 29. Pure domain tests

`BeliefDomainTest` 覆蓋 stable identity/version、wrong belief、same evidence/different policy、contradiction、hysteresis、decay、bounded capacity/provenance、immutable view、duplicate tick update。

## 30. Boundary/runtime tests

`ObservationBoundaryTest` 覆蓋 owner filter、public/own split、event redaction、primitive account projection；`LaoWangBeliefRuntimeTest` 覆蓋 OFF、GOAL_AWARE rejection、one update/tick、post-settlement next-tick delivery、duplicate update counter。

## 31. Exact parity tests

`LaoWangBeliefObserveOnlyParityTest` 使用相同 seed/Clock control pair，逐 tick 比較 price、transaction count、inventory、accounts、open-order structural fingerprint；預設 OFF 也證明沒有 Belief update。

## 32. Long-run support tests

`LaoWangBeliefObserveOnlyLongRunTest` 執行 `42/1001/20260911/987654 × 1500` 及 `987654 × 5000`；檢查 control/observe parity、inventory invariant、finite accounts、update count、duplicate count、50-entry cap，結果 `1/1 PASS`。Phase2C.3 正式 activation gate 未在本階段執行。

## 33. Test result

Targeted domain/boundary/runtime/parity `12/12 PASS`；long-run support `1/1 PASS`；完整 Maven 回歸 `419 tests, 0 failures, 0 errors, 2 skipped`。`mvn -q -DskipTests compile` PASS；`git diff --check` PASS（僅有既有 LF/CRLF normalization warnings，沒有 whitespace error）。

## 34. Intentional behavior differences

唯一 intentional difference 是 `OBSERVE_ONLY` actor-private Belief state、bounded diagnostics 與 next-tick own execution queue；正式市場可觀察結果、帳務、訂單、價格、Goal、execution 與 RNG 不得不同。`BELIEF_OFF` 不產生上述 private trace。

## 35. Remaining risks

- Public event/news 仍是 label/delivery seam，不是完整 News domain。
- Belief 尚未 persistence、cross-day restore、Memory/Relationship/Attention integration。
- Lao Wang extractor vocabulary 與 policy weight 已在後續 Phase2C.3 characterization 中被量測；本歷史報告不把該量測結果回寫成 Phase2C.2 activation。
- 本階段未執行 Belief 專屬 optional `10000` control-pair；這不阻擋 observe-only correctness，但若未來擴大 Belief observation vocabulary，仍應納入 characterization 長跑。
- 正式 GOAL_AWARE activation 必須另行設 gate。

## 36. Phase2C.3 readiness and git evidence

Phase2C.3 implementation readiness：**REVIEW / READY TO PLAN**。推薦下一階段只做 `First Actor Belief Characterization / reconciliation`，先分析 Lao Wang 的 proposition actionability、錯誤 belief、contradiction/decay 與 observation usefulness，再決定是否提出 Goal-aware contract；不自動啟動。

## 37. Git diff summary

- 目前分支：`codex/phase2b2-goal-aware-tactical-strategy`。
- Phase2C.2 production domain：新增 `model.belief` 37 個 bounded value／policy／projection／engine／diagnostic classes。
- Actor integration：新增 `ActorObservationAdapter`、`LaoWangBeliefExtractor`、`LaoWangBeliefRuntime`、`LaoWangBeliefVocabulary`；修改 `LaoWangRuntime` 與 `StockMarketModel` 的 tick-boundary、observation、settlement queue 與 mode seam。
- Tests：新增 5 個 Phase2C.2 test classes，涵蓋 domain、boundary、runtime timing、control-pair parity 與 required long-run support。
- Documentation：新增 `lao-wang-belief-observe-only-v1-contract.md` 與本報告；同步更新 Phase2C.1 foundation／domain／boundary／runtime／gap audit、Phase2C roadmap 與 migration plan 的 verified reality。
- Working tree 原本已包含 Phase2B／Phase2C.1 及其他 named-agent migration 的未提交變更；本次未 reset、clean、revert 或重新歸屬那些變更。因而 `git diff --stat` 的 aggregate 不能被誤讀成純 Phase2C.2 delta；本節只列 Phase2C.2 scoped files。

## Final status A–AS

| 項目 | 結果 |
|---|---|
| A. Phase2C.2 Implementation | PASS |
| B. Production Behavior Changed | NO |
| C. Lao Wang Belief Mode | OFF default / OBSERVE_ONLY opt-in |
| D. GOAL_AWARE | NOT_ACTIVATED |
| E. P1-OBS-01 | RESOLVED_FOR_V1 |
| F. P1-OBS-02 | RESOLVED_FOR_V1 |
| G. P1-INFO-01 | RESOLVED_FOR_V1 |
| H. P1-EVENT-01 | RESOLVED_WITH_LIMITED_SEAM |
| I. P1-STATE-01 | RESOLVED_FOR_V1 |
| J. P1-TICK-01 | RESOLVED_FOR_V1 |
| K. P1-GOAL-01 | DEFERRED_WITH_SAFE_SEAM |
| L. P1-TEST-01 | RESOLVED_FOR_2C2 / CHARACTERIZATION_DEFERRED |
| M. Belief Domain | PASS |
| N. Wrong Belief | PASS |
| O. Same Observation Different Belief | PASS |
| P. Contradiction | PASS |
| Q. Decay | PASS |
| R. UNKNOWN | PASS |
| S. Bounded State | PASS |
| T. BeliefView | PASS |
| U. Observation Boundary | PASS |
| V. Information Boundary | PASS |
| W. Post-settlement Next-tick | PASS |
| X. Duplicate Belief Update | 0 in integration; unit guard PASS |
| Y. Observe-only Behavior Parity | PASS |
| Z. Goal Isolation | PASS |
| AA. Determinism | PASS |
| AB. RNG | PASS |
| AC. Account/Settlement | PASS |
| AD. OrderBook/Market | PASS |
| AE. Inventory | PASS |
| AF. Lao Wang Regression | PASS |
| AG. Kevin Regression | PASS |
| AH. Black Shark Regression | PASS |
| AI. Yongsheng Regression | PASS |
| AJ. Other Actor Isolation | PASS |
| AK. 4x1500 | PASS |
| AL. 5000 | PASS |
| AM. 10000 | NOT_RUN |
| AN. Maven tests/failures/errors/skipped | PASS — 419 / 0 / 0 / 2 |
| AO. Compile | PASS — `mvn -q -DskipTests compile` |
| AP. git diff --check | PASS — warnings only; no whitespace error |
| AQ. Phase2C.2 Activation Decision | ACCEPT_OBSERVE_ONLY |
| AR. Phase2C.3 Readiness | REVIEW / READY_TO_PLAN |
| AS. Recommended Next Phase2C.3 | First Actor Belief Characterization / reconciliation phase |

Phase2C：本次僅完成明確限定的 Phase2C.2 observe-only slice；Phase2C.3、Phase2C.4 均 **NOT STARTED**，不自動開始後續階段。
