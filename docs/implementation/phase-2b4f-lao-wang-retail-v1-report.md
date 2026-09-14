# Phase 2B.4F — Lao Wang Retail V1 Migration & Kevin-independence Proof

## 1. Executive Result

本階段已完成 `actor.lao_wang` 的 common Retail runtime implementation，結果為：

```text
Implementation: PASS
Candidate readiness: REVIEW
Startup default: LEGACY
Phase2C: NOT_STARTED
```

Implementation correctness 通過；candidate 與 legacy 在 source/RNG/order/account core
truth 上可 deterministic replay，但 Goal-aware path 會刻意把部分 legacy opposite-direction
SELL 表達為 `WAIT`，因此沒有把 formal exact world parity 誤標為 accepted V1。

## 2. Scope

### In scope

- `actor.lao_wang` / `RetailInvestor3` / Retail slot 2。
- Legacy characterization、common Retail seam reuse、Goal/Tactical/Risk composition。
- Actor-scoped `LEGACY/CANDIDATE` route、settlement observation、rollback。
- Fixed-seed deterministic replay、source exactly-once、account/order/matching invariant
  regression。

### Out of scope

- Kevin tuning、Kevin contract change、Black Shark tuning。
- 林國雄、老王以外的其他 actor、Market Maker、MainForce。
- Generic cadence、generic observer、Belief/Memory/Relationship、Phase2C。
- Startup candidate activation、正式 V1 behavior contract、long gameplay tuning。

## 3. Identity

| Field | Result |
|---|---|
| Stable ID | `actor.lao_wang` |
| Legacy ID | `RetailInvestor3` |
| Bound object | existing `retailInvestors.get(2)` |
| Personality | `CONTRARIAN` |
| Mode | `LEGACY` by default; actor-scoped candidate opt-in |

`LaoWangRuntime` constructor validates the stable identity, legacy ID and Retail trader type;
it does not create a new Trader or account.

## 4. Legacy Runtime Characterization

`LaoWangLegacyCharacterizationTest` fixes clock and seed, verifies identity binding, samples
32 direct `RegimeAwareBotStrategy(CONTRARIAN, 2)` decisions, and runs 160 legacy ticks. It
records decision action, confidence, quantity ratio, order type, price offset, reason, account
cash/holdings, open orders, transaction participation and market price. The characterization
also verifies non-negative available/frozen cash and holdings.

## 5. Kevin vs Lao Wang Retail Comparison

| Behavior | Kevin | Lao Wang V1 | Decision |
|---|---|---|---|
| Legacy source | `RegimeAwareBotStrategy(BREAKOUT_SCOUT, 3)` | `RegimeAwareBotStrategy(CONTRARIAN, 2)` | keep actor source |
| Stable binding | `RetailInvestor4` / slot 3 | `RetailInvestor3` / slot 2 | distinct existing delegate |
| Tactical adapter | Kevin adapter | `LegacyRetailTacticalPolicyAdapter` | common shape, no Kevin type |
| Personality | `BREAKOUT_SCOUT` | `CONTRARIAN` | preserved |
| Opportunity gate | read-only source gate plus Kevin cadence when enabled | existing Retail source gate | reuse Retail behavior |
| Source cooldown | legacy or Kevin external candidate profile | legacy source cooldown | Kevin profile rejected |
| Risk lifecycle | Kevin bounded recovery in Kevin path | source risk remains legacy-only | no fake pause/recovery |
| Open-order guard | existing Retail preparation | same `prepareBotExecution` | reuse |
| Sizing | source plus existing hard position guard | same source plus adapter conversion | preserve |
| Market/limit/FOK | source `SmartOrderPlanner` | same source semantics | no second planner pass |
| Event suppression | source event effect | same configured source event effect | preserve |

## 6. Goal Audit

Result: **REUSE_WITH_LAOWANG_POLICY**.

BUILD/REDUCE and `GoalProgressEvaluator` are reusable, but Kevin-named policy is not. The Lao
adapter derives bounded target exposure using `CONTRARIAN` risk multiplier and settled account
state. It creates no Goal from a post-source tactical decision.

## 7. Tactical Source

The production candidate path is:

```text
BotStrategy
  -> LegacyRetailTacticalPolicyAdapter
  -> LegacyBotDecisionTacticalAdapter
  -> TacticalAssessment
```

Canonical action is `TacticalAction.BUY/SELL/HOLD`; generic model does not receive
`BotDecision.Action`.

## 8. Personality Preservation

The source remains `RegimeAwareBotStrategy(BotPersonality.CONTRARIAN, 2)`. No BREAKOUT_SCOUT
substitution, contrarian threshold tuning, or new belief state was introduced.

## 9. Risk Audit

Existing Retail source already owns stop-loss, drawdown, soft/hard position constraints,
inventory/cash feasibility and source cooldown decisions. Kevin's `RiskRecoveryPolicy` is not
used by Lao. The source risk disposition is retained at the legacy boundary instead of being
promoted to generic pause state.

## 10. Cadence Audit

No generic cadence class was added. The source is evaluated once per Lao tick before the existing
`prepareBotExecution` gate, then the same-tick tactical result is cached. This preserves the
legacy source state/RNG cadence even when open-order preparation closes execution.

## 11. RetailRuntimeExtension

`NamedAgentRuntime` creates and passes the existing `RetailRuntimeExtension` containing
`aggressiveOpportunity`. It is not placed into common `AgentRuntimeContext`; institutional
runtime remains isolated.

## 12. ExecutionContext

Lao candidate uses the existing Retail-only `ExecutionContext` with the same snapshot, account
snapshot, pending own buy shares, slippage, tick-size provider and price normalizer. No
Institutional context is involved.

## 13. Execution Strategy

Result: **ADAPTED common strategy**.

`GoalAwareRetailExecutionStrategy.forLegacyRetailSource` consumes canonical Goal/Tactical/Risk
inputs and produces `ExecutionProposal`/`OrderIntent`. It keeps source-selected order type,
quantity ratio and price offset intact, avoiding a second SmartOrderPlanner semantics pass.
The common strategy no longer constructs Kevin-specific actionability diagnostics; Kevin support
continues to own those diagnostics through `NamedAgentRuntime.Support`.

## 14. Runtime Composition

```text
LaoWangRuntime
  -> NamedAgentRuntime
     -> LaoWangGoalPolicyAdapter
     -> LegacyRetailTacticalPolicyAdapter
     -> LaoWangRiskPolicyAdapter
     -> RetailRuntimeExtension
     -> GoalAwareRetailExecutionStrategy
     -> ExecutionProposal
     -> OrderIntent
     -> RetailInvestorAI.executePreparedIntent
     -> existing OrderBook / AccountLedger path
```

No `LaoWangGoalCoordinator` was needed; the facade only supplies actor identity, owner snapshot,
mode and evidence/settlement wiring.

## 15. StockMarketModel Wiring

Only `retailInvestors[2]` is routed when `LaoWangRuntimeMode.CANDIDATE`. The route is checked
before the existing elite/local branches for that actor, while all other retail indexes retain
their existing branch. Institutional loop, MainForce slot and matching timing are unchanged.

## 16. Settlement Observation

After the existing `OrderBook.processOrders(stock)` commits settlement, Lao candidate calls
`NamedAgentSettlementObserver` with the same owner account snapshot, settled price and owned open
order IDs. The observer is read-only and does not create transaction/account/price truth.

## 17. RNG Preservation

New runtime, adapters, support, Goal evaluator and diagnostics have no `Random` or random draw.
Candidate source evaluation is done exactly once per model tick; the tactical adapter returns the
same-tick cache to `NamedAgentRuntime`. Required seed replay uses the same actor construction
order and source object.

## 18. Decision Parity

Source/RNG parity: **PASS** within candidate A/B replay. Four required seeds ran 500 ticks per
candidate pair; source adapter evaluation count matched 500 and duplicate source evaluation count
was zero.

Legacy/candidate world decision parity: **REVIEW**. The first controlled seed divergence is an
intentional Goal-direction case, not a source/RNG drift: an active BUILD Goal receives a
meaningful bearish SELL assessment and candidate returns WAIT.

## 19. Goal / WAIT / HOLD Parity

Candidate evidence recorded all three normal dispositions in the 150-tick controlled slice:

- `HOLD` for no actionable/no-op tactical results;
- `WAIT` for active Goal plus meaningful opposite tactical direction;
- `ALLOWED` for compatible tactical execution.

Lao V1 did not create `RISK_OVERRIDE`; risk override remains legacy-only.

## 20. OrderIntent Parity

For compatible source decisions, candidate `OrderIntent` preserves source side, order type,
quantity resolution, price offset, tick normalization and existing hard position guard. The
intent is submitted only through `RetailInvestorAI.executePreparedIntent`.

## 21. Account/Settlement Parity

Candidate and deterministic replay use the same `UserAccount`/`AccountLedger` object owned by
`RetailInvestor3`. No direct account writes were added. 160-tick characterization and 500-tick
candidate replay kept available/frozen cash and stock counts non-negative.

## 22. Market Parity

The candidate does not write price and continues to use `OrderBook.processOrders` as the only
matching path. Exact legacy market parity is not claimed after the intentional `WAIT` divergence;
candidate A/B market replay is deterministic and preserves matching/account invariants.

## 23. Determinism

`LaoWangRuntimeParityTest` compares candidate A/B fingerprints per tick for seeds 42, 1001,
20260911 and 987654 over 500 ticks. Fingerprints include price, transaction count, market
inventory, account snapshots, and normalized open-order side/type/price/volume (not UUID/order
sequence identity). Result: **PASS**.

## 24. Rollback

`LaoWangRollbackTest` verifies default LEGACY, candidate opt-in, candidate execution, rollback to
LEGACY, and continued reuse of the same Trader/account/OrderBook. Result: **PASS**.

## 25. Kevin Regression

Lao changes do not alter Kevin coordinator, Kevin modes, Kevin cadence profile, Kevin risk policy
or Kevin diagnostics ownership. Full Maven regression is the acceptance evidence for the final
result.

## 26. Black Shark Regression

Lao changes do not alter Black Shark runtime or its actor-scoped switch. Existing Black Shark
parity/rollback tests remain in the full Maven suite.

## 27. Other Retail Isolation

The only candidate index check is `LAO_WANG_RETAIL_INDEX = 2`. Other local Retail strategies,
elite bots, institutional actors and MainForce retain their existing routes. Kevin remains
controlled by his own migration flag.

## 28. Information Boundary

Private Goal/Tactical/Risk/proposal state remains runtime/model evidence. Lao diagnostics are
package-local and no Swing view, Career projection or public information panel was modified.

## 29. Hard Invariants

- One `OrderBook` remains the matching engine.
- `UserAccount`/`AccountLedger` remains the writable accounting truth.
- Price changes only through committed fills.
- `actor.lao_wang` remains bound to `RetailInvestor3`.
- Goal progress reads settled holdings only.
- No second Trader/account/portfolio/transaction truth.
- No new architecture/diagnostic random draw.

## 30. Maven

Targeted Lao suite: **4 tests, 0 failures, 0 errors**.

Full `mvn -q test`: **382 tests, 0 failures, 0 errors, 2 skipped**. PASS.

## 31. Compile

`mvn -q -DskipTests compile` passed after production wiring and after the source-cache correction.

## 32. git diff --check

`git diff --check`: **PASS**. Exit code 0; Git only emitted LF/CRLF
normalization warnings and reported no whitespace errors.

## 33. Remaining Risks

1. Exact legacy world parity is not a valid acceptance claim while Goal-aware WAIT is enabled;
   the difference must be product-approved before any future activation.
2. Lao V1 uses account target exposure as its Goal policy; it is a compatibility bridge, not a
   full contrarian mandate model.
3. Lao risk is intentionally legacy-only. A future bounded defensive lifecycle requires a new
   actor-specific specification and evidence, not Kevin policy reuse.
4. The candidate was not made startup default and no formal multi-thousand-tick activation gate
   was started in this phase.

## 34. Acceptance Decision

**REVIEW** for formal Lao V1 activation; **PASS** for Phase2B.4F implementation correctness.

Reason: common Retail runtime reuse, source exactly-once, deterministic candidate replay and
rollback are implemented and tested. Formal acceptance remains open because candidate Goal-aware
WAIT intentionally changes Lao's legacy order decisions and therefore exact legacy world parity
is not claimed.

## 35. Recommended Next

Product/architecture review should decide whether the intentional Lao Goal-direction behavior is
the accepted V1 contract. If accepted, create a separate Lao V1 behavior contract and activation
gate. If exact legacy parity is required, revise the Lao Goal execution policy in a new signed-off
phase. Do not change startup default, do not start Phase2C, and do not migrate another actor in
this phase.

## 36. Git Diff Summary

本階段相關變更如下；工作樹中其他 Phase2B／Black Shark／Kevin 既有變更與使用者變更均保留，
沒有在本階段執行 reset、revert、clean 或移除。

### Production

- 修改 `StockMarketModel.java`：Lao Wang actor-scoped mode、candidate route、settlement
  observer、transaction attribution 與 rollback API。
- 修改 `GoalAwareRetailExecutionStrategy.java`：加入不持有 Kevin diagnostics／risk 的
  canonical-only Legacy Retail 建構路徑，保留既有 Kevin compatibility path。
- 新增 `LaoWangRuntime.java`、`LaoWangRuntimeMode.java`、`LaoWangRuntimeSupport.java`。
- 新增 `LegacyRetailTacticalPolicyAdapter.java`、`LaoWangGoalPolicyAdapter.java`、
  `LaoWangRiskPolicyAdapter.java`。

### Tests

- 新增 `LaoWangLegacyCharacterizationTest.java`。
- 新增 `LaoWangRuntimeParityTest.java`。
- 新增 `LaoWangRollbackTest.java`。

### Documentation

- 新增 `docs/architecture/lao-wang-retail-v1-plan.md`。
- 新增本報告。

本階段沒有修改 `OrderBook`、`UserAccount`／`AccountLedger`、Swing public UI 或新增第二
個 Trader／Account／Portfolio。

### Verification appendix

- Targeted tests: `LaoWangLegacyCharacterizationTest`, `LaoWangRuntimeParityTest`,
  `LaoWangRollbackTest` — PASS, 4/4.
- Compile: `mvn -q -DskipTests compile` — PASS.
- Full Maven: `mvn -q test` — PASS, 382 tests, 0 failures, 0 errors, 2 skipped.
- `git diff --check` — PASS, exit code 0; only line-ending normalization warnings.
