# Phase 2B.4G — Yongsheng Institutional Reuse & Phase 2B Closure Gate

日期：2026-09-13
結論：**Phase 2B.4G PASS；Yongsheng V1 = ACCEPT_V1；Phase 2B = CLOSED**

本報告是本 phase 的 implementation、validation 與 closure evidence。它只接受
`actor.yongsheng_investment` 的 institutional candidate boundary；startup default 仍是
`LEGACY`。Phase2C 尚未開始。

## 1. Executive Decision

- Stable identity：`actor.yongsheng_investment`。
- Legacy binding：`INVESTMENT_TRUST_1`／既有 `InstitutionalTraderAI.Type.INVESTMENT_TRUST`。
- Display identity：`永盛投資`／目前 UI 顯示 `投信 1`。
- Candidate：actor-scoped `LEGACY`／`CANDIDATE` composition switch。
- Acceptance：`ACCEPT_V1`，但不代表 startup 或 global default migration。
- Institutional family reuse：`YES`，在 runtime boundary、execution gateway、context、settlement observation 與 deterministic evidence 上成立；policy、profile、event role、cadence 數值仍由 institutional type／actor-owned adapter 決定。
- Phase2B closure：`CLOSE`。Kevin、Lao Wang、Black Shark、Yongsheng 的既有 gate 與本次 regression 均通過。
- Phase2C：`READY` for a separately scoped Belief Foundation planning／implementation phase；**NOT_STARTED**。
- Lin Guo Xiong、Alpha Trading：`DEFERRED`。

本次沒有新增 Trader、Account、Portfolio、OrderBook、matching engine、accounting truth，
也沒有改變正式 UI、startup default 或 Phase2C behavior。

## 2. Scope and Architecture Gate

本 phase 先 audit `FOREIGN_1` 與 `INVESTMENT_TRUST_1` 的 repository truth，再抽出真正
可重用的 institutional boundary。沒有把 Black Shark 固定常數複製到 Yongsheng，也沒有把
Lao Wang lifecycle 或 Kevin risk recovery 套入 Institutional family。

依據的 architecture contracts：

- `docs/architecture/named-agent-runtime-v1-common-contract.md`
- `docs/architecture/yongsheng-institutional-reuse-matrix.md`
- `docs/architecture/yongsheng-v1-behavior-contract.md`
- `docs/architecture/phase-2b-closure-contract.md`

Common runtime 的最小變更理由是：Black Shark 只證明一個 `FOREIGN` actor 可以使用該
boundary，尚不足以證明 Institutional family 可重用；Yongsheng 的第二個 type profile、
event role、cooldown、sizing 與 account constraints 提供了必要的第二個證據點。

## 3. Actual Implementation Surface

### 3.1 Common institutional boundary

本次接入／重用的主要 class：

| Layer | Class | 責任 |
|---|---|---|
| Identity / context | `AgentIdentity`、`InstitutionalRuntimeInput`、`InstitutionalExecutionContext` | 傳遞 stable identity、公開 market、own account、public event、tick、own open orders；不持有 truth。 |
| Decision source | `InstitutionalProfile`、`InstitutionalDecision`、`InstitutionalDecisionSource` | 以既有 type profile 與 actor-owned RNG 產生 legacy-compatible institutional decision；不直接改帳務、價格或 OrderBook。 |
| Tactical | `InstitutionalTacticalPolicyAdapter` | 把 `InstitutionalDecision` 正規化成 `TacticalAssessment`。 |
| Goal | `InstitutionalGoalPolicyAdapter` | 只建立 temporary `BUILD_POSITION`／`REDUCE_POSITION` bridge；progress 由 settled holdings 評估。 |
| Risk | `InstitutionalRiskPolicyAdapter` | 檢查 invalid market、available cash、available stocks、quote／quantity feasibility。 |
| Cadence / orders | `InstitutionalLegacyCadenceAdapter`、`InstitutionalOpenOrderSnapshot` | 保留 actor-scoped cooldown、stale cancellation gate 與 owned read-only order snapshot。 |
| Execution | `InstitutionalExecutionStrategy` | 真正組合 Goal、TacticalAssessment、RiskAssessment，產生 `ExecutionProposal` 與既有 `OrderIntent`。 |
| Runtime | `InstitutionalRuntime`、`InstitutionalRuntimeSupport` | 組合 NamedAgentRuntime、執行現有 Trader gateway、結算後觀察與 package-local trace。 |

### 3.2 Actor composition and compatibility

- `YongshengRuntime`：以 `INVESTMENT_TRUST` actor 建立上述 common composition。
- `YongshengRuntimeMode`：`LEGACY`／`CANDIDATE`；預設 `LEGACY`。
- `StockMarketModel`：解析 `actor.yongsheng_investment`，確認 delegate 是同一個
  `InstitutionalTraderAI` 與 `INVESTMENT_TRUST`，在 actor tick route 選擇 legacy 或 candidate，
  並在 OrderBook settlement 後通知 candidate observer。
- `BlackSharkRuntime`、`BlackSharkTacticalPolicyAdapter`、`BlackSharkGoalPolicyAdapter`、
  `BlackSharkRiskPolicyAdapter`、`BlackSharkRuntimeSupport`：保留原 public compatibility API，
  改由 common Institutional boundary 組合，沒有移除 Black Shark rollback path。
- `InstitutionalExecutionStrategy`：使用 family-neutral institutional context，不把 Retail
  `ExecutionContext` 當作 Institutional execution boundary。

## 4. Final Runtime Flow

```text
StockMarketModel
  -> actor.yongsheng_investment route
  -> existing InstitutionalTraderAI identity / account / RNG
  -> InstitutionalRuntime
  -> NamedAgentRuntime.prepareInstitutional
  -> InstitutionalLegacyCadenceAdapter
  -> InstitutionalDecisionSource
  -> InstitutionalDecision
  -> InstitutionalTacticalPolicyAdapter
  -> TacticalAssessment
  -> InstitutionalGoalPolicyAdapter
  -> temporary BUILD_POSITION / REDUCE_POSITION Goal
  -> InstitutionalRiskPolicyAdapter
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing InstitutionalTraderAI execution gateway
  -> OrderBook matching / cancellation / partial fill
  -> UserAccount / AccountLedger settlement
  -> InstitutionalRuntime.onAfterSettlement
```

source evaluation 每 model tick 最多一次；legacy cooldown 會保留 source evaluation 的實際
頻率。candidate 不自行寫 price、cash、shares 或 committed fill。

## 5. Legacy Characterization

implementation 前先以 fixed clock、seed `42`、controlled horizon `160` 執行 Yongsheng
legacy route。characterization trace 涵蓋 source decision、action、confidence、quantity、
order type、price offset、cooldown、stale cancellation、account、owned open orders、
transactions 與 market fingerprint。

代表性結果：

```text
YONGSHENG_CHARACTERIZATION
seed=42 ticks=160 sourceEvaluations=28 intentAttempts=12
cancellationGates=11 endingInventory=650000
```

這個 baseline 證明 Yongsheng 並非假設上與 `FOREIGN_1` 相同；其 source cadence、profile
與 initial account 由 `INVESTMENT_TRUST` type 保留，只有可證明相同的 runtime／gateway boundary
才被抽出。

## 6. Black Shark vs Yongsheng Audit Matrix

| Dimension | 判定 | implementation consequence |
|---|---|---|
| Decision source | `PARAMETERIZED` | 共用 `InstitutionalDecisionSource`；權重、上限與 code 由 type profile 決定。 |
| Cooldown | `PARAMETERIZED` | decrement／commit 順序相同；base cooldown 依 type 不同（FOREIGN 11、INVESTMENT_TRUST 8）。 |
| Event interpretation | `PARAMETERIZED` | 使用各自 `FOREIGN`／`INVESTMENT_TRUST` public event role。 |
| Sizing / exposure | `PARAMETERIZED` | cash ratio、max position、max quantity、initial inventory 由 profile／account 決定。 |
| Stale cancellation | `SAME` | 共用 actor-owned `.30` gate、`.012` price distance、owner filter 與 OrderBook cancellation。 |
| Order type / price offset | `PARAMETERIZED`／`SAME` | 共同 order/price boundary；actual order type 受 score、event 與 profile 結果影響，tick normalization 不變。 |
| Risk feasibility | `PARAMETERIZED` | 同一 risk boundary，輸入為各自 account／decision；不共用 Kevin recovery。 |
| Account / holdings | `PARAMETERIZED` | 同一 UserAccount／ledger truth，initial cash／shares 與 profile 不同。 |
| RNG ownership / draw order | `SAME` | 使用既有 actor-owned child Random 與 legacy draw order；diagnostics 不 draw。 |
| Source cadence | `PARAMETERIZED` | 同一 cadence state machine，base cooldown 依 type profile。 |
| Goal bridge / execution | `SAME` | BUY→BUILD、SELL→REDUCE；共用 institutional Goal/Tactical/Risk→Execution path。 |
| Settlement / matching | `SAME` | 同一 Trader gateway、OrderBook、AccountLedger、partial fill 與 settlement observer。 |
| Kevin pause recovery | `DIFFERENT` | Institutional actor 不採 Kevin PAUSED/hysteresis/max-pause recovery。 |
| Future mandate / dealer semantics | `UNKNOWN` | 不在本 phase 宣稱泛化，也不建立 mandate universe。 |

完整矩陣見 [yongsheng-institutional-reuse-matrix.md](../architecture/yongsheng-institutional-reuse-matrix.md)。

## 7. Goal and Tactical Mapping

Institutional source 不偽造 `BotDecision`；使用 `InstitutionalDecision → TacticalAssessment`
adapter：

| Institutional source | TacticalAssessment | Temporary Goal |
|---|---|---|
| actionable BUY | `BULLISH` + `BUY`、保留 confidence／quantity ratio／order type／price offset | `BUILD_POSITION` |
| actionable SELL | `BEARISH` + `SELL`、保留同一 execution metadata | `REDUCE_POSITION`，target 不超過 settled total stocks |
| HOLD / non-actionable | `NEUTRAL` + `HOLD` | 不建立 Goal |
| invalid／無法形成合法 proposal | non-actionable／risk defensive | 不建立新 Goal |

Goal progress 只讀 settlement 後 `AccountSnapshot.totalStocks()`；沒有 pending fill completion、
synthetic progress 或新的 GoalType。

### Goal-aware strategy matrix

`InstitutionalExecutionStrategy` 真正執行 Option 2：

```text
Goal + TacticalAssessment + RiskAssessment
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent（只有 ALLOWED 才產生）
```

| Goal / tactical / risk condition | Proposal | Intent |
|---|---|---:|
| invalid market | `HOLD` | 0 |
| tactical null、non-actionable、低信心、no-op | `HOLD` | 0 |
| risk defensive：資金不足、持股不足、invalid quote／quantity | `HOLD` | 0 |
| `BUILD_POSITION` + normal `BEARISH` | `WAIT`，`TACTICAL_OPPOSITE` | 0 |
| `REDUCE_POSITION` + normal `BULLISH` | `WAIT`，`TACTICAL_OPPOSITE` | 0 |
| tactical compatible 但 cached decision／quantity 不可執行 | `HOLD`，`NO_EXECUTABLE_QUANTITY` | 0 |
| Goal、tactical、risk、account feasibility 相容 | `ALLOWED` | 1 個合法 intent |

`WAIT` 表示 Goal 仍有效且 tactical assessment 有意義，但目前方向不適合執行；`HOLD`
表示沒有可執行 proposal、低信心、不可執行或 no-op。這不是把
`GoalDirectionCompatibility.BLOCKED_BY_GOAL` 改名，而是由新的 institutional strategy
組合三個 domain input 後產生 proposal。

## 8. ExecutionUrgency / ExecutionStyle

本 phase 沒有為 Yongsheng 新增只供顯示的 `ExecutionUrgency`／`ExecutionStyle` enum。
既有 `ExecutionProposal` metadata 保留 family contract 的語意：

- `ALLOWED` 使用 `NORMAL`，實際 execution 由 order type、quantity、normalized price、
  quote feasibility、cadence gate 與 existing gateway 決定。
- `WAIT` 使用 `DEFERRED`／`PASSIVE`，並且明確不帶 intent。
- `HOLD` 使用 deferred/no-intent semantics，不能送單。
- risk override／emergency semantics 不在 Yongsheng V1 形成可送出的自動 forced order。

因此 urgency/style 沒有被當作額外展示欄位或第二套 execution engine；真正改變市場結果的
仍是現有 `OrderIntent → OrderBook` semantics。Yongsheng 沒有建立與 SmartOrderPlanner
重複的 institutional planner。

## 9. Risk, Recovery and Canonical Pause Trace

Yongsheng 採 institutional resource／quote feasibility risk：

- invalid market／invalid order price → `HOLD`；
- insufficient available funds → `HOLD`；
- insufficient available stocks → `HOLD`；
- zero quantity／no-op → `HOLD`；
- 既有 stale-order maintenance 仍透過 `OrderBook.cancelOrder()` 執行，且只操作 owner-owned orders。

本 actor **不使用 Kevin 的 `RiskRecoveryPolicy`、PAUSED hysteresis、stable ticks 或 max-pause
fallback**。因此 canonical pause interval trace 是：

```text
Yongsheng canonical risk pause intervals = NONE / NOT_APPLICABLE
```

這不是漏記，而是 actor contract 的刻意差異；cadence blocked gate 是 source cadence evidence，
不是 risk pause。`InstitutionalRuntimeSupport` 仍保留 package-local、read-only 的
`GateTrace`、`DecisionTrace`、`ExecutionTrace`、account/open-order observation 與 Goal progress
trace，供 validation 使用，不能進正式 UI。

max-pause fallback 語意因此是「不適用」：不自動 resume、不把 BUILD 改成 REDUCE、不建立
EXIT／FORCED_EXIT／PANIC_SELL，也不因單一 signal 建立新 Goal。

## 10. RNG Ownership and Information Boundary

- decision source 與 legacy cadence 使用既有 actor-owned `Random`；沒有新增 production Random。
- instrumentation、hash、account snapshot、open-order snapshot、diagnostic trace 不 draw。
- candidate 只收到 public market observation、own account／holdings、own open orders、public event effect、tick。
- candidate 不讀 other actor Goal、private holdings、future event、debug truth、完整 OrderBook ownership 或 player hidden Goal。
- private Goal、TacticalAssessment、RiskAssessment、未送出 OrderIntent、cadence deadline 與 random detail 不進正式 UI。

## 11. Matching, Account and Settlement Invariants

| Invariant | Evidence / result |
|---|---|
| `OrderBook` 是唯一 matching engine | candidate intent 只經 existing Trader gateway→OrderBook；PASS |
| `UserAccount`／`AccountLedger` 是唯一 writable accounting truth | 沒有第二帳戶或 synthetic fill；PASS |
| Price 只能由 actual committed fill 改變 | runtime／strategy 不寫 Stock price；PASS |
| Stable identity 不變 | `actor.yongsheng_investment` 綁定同一 `INVESTMENT_TRUST_1`；PASS |
| 不新增 Trader／Account／Portfolio | rollback 與 information tests 驗證同一 object/identity；PASS |
| Goal progress settled-only | settlement observer 在 OrderBook settlement 後更新，且使用 totalStocks；PASS |
| Partial fill / rejection | shared OrderBook/account tests 覆蓋；formal run 自然出現 partial，rejection 為 0 不代表未覆蓋 |
| Inventory／market state | formal parity 比較 ending shares、inventory、price、transactions、normalized open orders；PASS |

## 12. Parity and Long-run Evidence

### Formal 4×1500 legacy/candidate parity

| Seed | Source evaluations | Execution attempts | Accepted | Cancel attempts / cancelled | Partial / full | Result |
|---:|---:|---:|---:|---:|---:|---|
| 42 | 250 | 168 | 168 | 128 / 128 | 4 / 1 | PASS |
| 1001 | 252 | 145 | 145 | 86 / 86 | 7 / 1 | PASS |
| 20260911 | 254 | 136 | 136 | 79 / 79 | 10 / 0 | PASS |
| 987654 | 251 | 151 | 151 | 89 / 89 | 9 / 2 | PASS |

每組 legacy／candidate 的 decision、cadence、order、cancellation、transaction、account、
market hash 逐 tick 相等；canonical fingerprint 排除 UUID、wall-clock 與 process-global
order id，沒有修改 production identity。

### Long-run and stability

| Run | Result | Key evidence |
|---|---|---|
| seed 987654 × 5000 legacy/candidate | PASS | source 837、decisions 837、execution 507、accepted 507、cancelled 323、partial 23、full 2；全部 fingerprint 相等。 |
| seed 987654 × 10000 candidate | PASS | source／decision 1673、execution 994、accepted 994、cancelled 626、partial 38、full 6；candidate checkpoint stable。 |
| seed 42 candidate A/B × 1500 | PASS | decision、cadence、order、cancellation、transaction、account、market hash 完全相等。 |

### Representative deterministic fingerprints

seed 42 × 1500 candidate replay：

```text
decision      7d109ad8771bf825e5910ad0458dc97e311f434fe5bf4ea75b0881e3b8612fc0
cadence       25259856d115a96501968faa26301665eb8c03a9830c239126b1e691eb9a9b32
order         de9765234953f3622a2da5fb100db47f9287491d6b974706bb93ceaeb1675049
cancellation  d3bef4ab61877b105985081549440da50112841b03b6e7a4fdc231c1cfb08a1d
transaction   775a58092dc7171ba446e649a226fbf113a81abddd5e46846553c29c1fee26ba
account       0ffadfe6dd6ad1f5540b8d174b6a4e5f8e43c88b6c3be5afa9034aaa038842b7
market        70f2c0f5e0d55dbfa17aaeff85f6238388f6de84445a8b75ee73e798370aed6f
```

## 13. Rollback and Three Compatibility Modes

Yongsheng 的實際 actor switch：

```text
LEGACY <-> CANDIDATE
```

切回 `LEGACY` 時仍使用同一個 `InstitutionalTraderAI`、`UserAccount`、holdings、
OrderBook 與 transaction truth；不重建帳戶、不 reset holdings、不補交易、不修 price。

整體 named-agent foundation 仍保留三種可回滾模式：

1. `Legacy`：原 actor `makeDecision()` route。
2. `Phase2B compatibility`：保留既有 compatibility adapters／legacy path，供尚未啟用 actor。
3. `Phase2B.2 goal-aware`：Goal + Tactical + Risk → ExecutionProposal → OrderIntent path，
   以 actor-scoped mode opt-in；不刪除 legacy 或 compatibility path。

Black Shark 的既有 `LEGACY`／`CANDIDATE` switch 與 Kevin 的多模式 rollback 仍保留；本 phase
沒有把 Yongsheng candidate 變成 global default。

## 14. Test Plan and Results

### Baseline before implementation

```text
mvn -q test
Tests run: 399, Failures: 0, Errors: 0, Skipped: 2
```

### Targeted Yongsheng tests

- `YongshengInstitutionalCharacterizationTest`：PASS。
- `YongshengRollbackTest`：PASS；startup `LEGACY`，切換後可回到 `LEGACY`。
- `YongshengInformationBoundaryTest`：PASS。
- `YongshengLongRunParityTest#formalFourSeedMatrixHasFullActorAndWorldParity`：PASS。
- `YongshengLongRunParityTest#fiveThousandTickYongshengSoakHasFullParity`：PASS。
- `YongshengLongRunParityTest#tenThousandTickCandidateCheckpointRemainsStable`：PASS。
- `YongshengLongRunParityTest#candidateReplayIsDeterministicAcrossFreshRuns`：PASS。

### Regression and required gates

```text
mvn -q -DskipTests compile
PASS

mvn -q test
Tests run: 406, Failures: 0, Errors: 0, Skipped: 2, exit code 0

git diff --check
PASS
```

完整 suite 包含 Kevin、Lao Wang、Black Shark、core OrderBook／account、UI／chart 與本次
Yongsheng tests；沒有因 regression failure 改寫任何既有 golden。

## 15. Intentional Behavior Differences

以下不是 parity defect，而是明確保留的 actor-specific contract：

1. `INVESTMENT_TRUST` 的 profile、cooldown、event role、sizing、max quantity 與 initial account
   不等於 `FOREIGN`。
2. Yongsheng 不採 Kevin 的 `PAUSED`／risk recovery／max-pause fallback。
3. Yongsheng 仍採 temporary `BUILD_POSITION`／`REDUCE_POSITION` bridge，不宣稱已完成完整
   institutional mandate、exposure budget 或 participation policy。
4. startup default 仍為 `LEGACY`；`ACCEPT_V1` 只准許 candidate composition 被明確 opt-in。
5. 10000 tick 是 candidate stability checkpoint，不取代 5000 legacy/candidate parity gate。

## 16. Remaining Risks and Out of Scope

- generic cadence、universal risk、universal lifecycle 尚未完成，不應在沒有 Phase2C 實際需求
  時繼續抽象化。
- Belief、Memory、Relationship、Attention、Career persistence 尚未開始。
- Lin Guo Xiong 的 MainForce family 與 Alpha Trading 的 MarketMaker family 尚未接入；兩者
  應各自具備 actor-specific architecture gate。
- formal long-run 中 rejection 自然為 0；resource rejection semantics 由 shared gateway／unit
  tests 證明，沒有為製造拒單而改 market。
- worktree 包含前置 Phase1～Phase2B migration 的既有 dirty changes；本報告只歸因本 phase
  的 Yongsheng/common Institutional reuse surface，沒有清理或 revert 既有變更。

## 17. Phase2B Closure and Phase2C Readiness

對問題「是否已足夠穩定，可以在開始 Belief 前不再回頭擴張 Phase2B？」的回答是：**YES**。

理由是四個 accepted actor profile 已有 actor-scoped runtime、Goal/Tactical/Risk/Execution
boundary、settlement observation、information boundary、determinism、RNG ownership、
rollback 與 single market/account truth evidence。Closure 不要求所有 36 NPC 相同實作，
也不要求 MainForce 或 MarketMaker 被硬塞進 generic runtime。

下一步固定為 **Phase2C — Belief Foundation**。Phase2C 必須 opt-in、actor-scoped、
rollback-safe，且不得自動改變 Kevin、Lao Wang、Black Shark 或 Yongsheng 的 frozen／accepted
behavior。

## 18. Final A–AH Gate

| Item | Result |
|---|---|
| A. Phase2B.4G | **PASS** |
| B. Yongsheng V1 | **ACCEPT_V1** |
| C. Legacy Binding | `INVESTMENT_TRUST_1`／`InstitutionalTraderAI.Type.INVESTMENT_TRUST` |
| D. Institutional Reuse | **YES** |
| E. Black Shark Shared Boundary | **PASS** |
| F. Goal | **PASS** |
| G. Tactical | **PASS** |
| H. Risk | **PASS** |
| I. Cadence | **PASS** |
| J. Execution | **PASS** |
| K. Legacy/Candidate Parity | **PASS** |
| L. 4x1500 | **PASS** |
| M. 5000 Long-run | **PASS** |
| N. 10000 Stability | **PASS** |
| O. Determinism | **PASS** |
| P. RNG | **PASS** |
| Q. Account/Settlement | **PASS** |
| R. OrderBook/Market | **PASS** |
| S. Inventory | **PASS** |
| T. Rollback | **PASS** |
| U. Kevin Regression | **PASS** |
| V. Lao Wang Regression | **PASS** |
| W. Black Shark Regression | **PASS** |
| X. Other Actor Isolation | **PASS** |
| Y. Information Boundary | **PASS** |
| Z. Maven | `406 tests / 0 failures / 0 errors / 2 skipped` |
| AA. Compile | **PASS** |
| AB. git diff --check | **PASS** |
| AC. Startup | **LEGACY** |
| AD. Phase2B Closure | **CLOSE** |
| AE. Phase2C | **READY**（尚未開始） |
| AF. Lin Guo Xiong | **DEFERRED** |
| AG. Alpha Trading | **DEFERRED** |
| AH. Recommended Next | **Phase2C Belief Foundation** |

## 19. Git Diff Summary

本 phase 的 implementation／validation surface：

- 新增 Yongsheng common composition：`YongshengRuntime`、`YongshengRuntimeMode`。
- 抽出並接上 Institutional family boundary：tactical／goal／risk adapters、runtime、support；
  `InstitutionalExecutionStrategy` 保留真正 Goal-aware composition。
- Black Shark compatibility wrappers 改為共用 Institutional runtime boundary，保留舊 API 與 rollback。
- `StockMarketModel` 增加 Yongsheng identity resolution、LEGACY/CANDIDATE actor route、settlement
  observation、candidate diagnostics 與 rollback controls。
- 新增 characterization、rollback、information-boundary、formal parity、long-run、stability、
  deterministic replay tests。
- 新增／更新 Yongsheng reuse matrix、V1 contract、Phase2B closure contract 與 architecture truth；
  本 implementation report 與 closure report 亦納入本 phase。

Git worktree 仍保留使用者既有 Phase1～Phase2B changes；沒有使用 reset、revert、checkout 或
刪除方式清理它們。

## 20. Reviewer Gate

本次依 `code-review` skill 審核呼叫鏈、Scope、Architecture compliance、contract、rollback、
state consistency、information boundary、RNG、OrderBook/account invariants、test coverage 與
scope creep。結果：**No unresolved P0/P1 findings；建議合併本 Phase 的 implementation 與
closure evidence**。P2/P3 residual risk 僅為未來 Belief／特殊 actor family 的明確 deferred scope。
