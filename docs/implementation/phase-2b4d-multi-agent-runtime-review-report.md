# Phase 2B.4D — Multi-Agent Runtime Architecture Review Report

日期：2026-09-12
分支：`codex/phase2b2-goal-aware-tactical-strategy`
Phase：**2B.4D — Multi-Agent Runtime Architecture Review**
結果：**PASS with targeted follow-up**
Production Java：**未修改**

## 1. Executive Result

Phase2B.4D 已完成。這是一個 post-validation architecture review，不是新 actor
implementation、tuning、generic cadence implementation、refactor campaign 或
Phase2C。

最終判斷：

- Kevin／Retail 與 Black Shark／Institutional 已足以證明一組最小 Named Agent Runtime
  common contract。
- `NamedAgentRuntime` 的概念保留，但目前 implementation 為 **PARTIAL / REFINE**；
  它仍含有 Retail prepare path、Institutional overload 與 family-specific support。
- Goal／Tactical／Risk ports 是可重用 boundary，但各自 implementation 與部分 schema
  仍是 actor／family-specific。
- `ExecutionProposal` 與 `OrderIntent` 的責任邊界、OrderBook／AccountLedger truth
  ownership、settled-only progress、stable／legacy identity coexistence、actor-scoped
  rollback 已有 cross-family evidence。
- Generic cadence 與 generic diagnostics observer 均沒有足夠 evidence 完成泛化。
- 建議下一主要方向為 **Phase2B.4E — Common Runtime Cleanup（TARGETED_ONLY）**。
- Cleanup 後推薦老王作為下一名 actor；本階段沒有開始老王、永盛、林國雄或 Alpha Trading。

## 2. Scope and Non-goals

### In scope

- 閱讀 Phase2B.4A／4B／4C-A／4C-B／4C-C architecture、contract、implementation 與
  activation evidence。
- 交叉檢查 production source、呼叫鏈、測試與 migration status。
- 比較 Retail／Institutional runtime 的 common 與 family-specific boundary。
- 建立 V1 common contract、technical debt register、third actor recommendation 與
  migration recommendation。
- 執行既有 Maven regression test；不啟動新的 long-run activation campaign。

### Out of scope

- 修改任何 `src/main/java` production Java。
- 新增或接入第三名 actor。
- Kevin 或 Black Shark tuning。
- generic `AgentCadencePolicy`、generic observer implementation。
- Phase2C、Belief、Memory、Relationship。
- OrderBook／AccountLedger／UserAccount rewrite、GoalType expansion、UI projection。

## 3. Evidence Read and Review Method

已讀取：

- `C:/Users/chiat/.codex/AGENTS.md`。
- `C:/Users/chiat/Desktop/自動掛單版本/AGENTS.md`。
- `stock-main-action-domain`、`codebase-analysis`、`code-review` skills。
- `kevin-v1-behavior-contract.md`、`black-shark-v1-behavior-contract.md`。
- `generalized-named-agent-runtime-plan.md`。
- Phase2B.4A report、Phase2B.4B report、Phase2B.4C-A/B/C reports。
- `domain-model.md`、`current-state.md`、`target-architecture.md`、`gaps.md`、
  `migration-plan.md`。
- GDD 01、03、04、05、06、07 的 identity、Goal、information boundary、execution、
  event、career 與 long-term world sections。
- production source：`NamedAgentRuntime`、`AgentRuntimeContext`、policy ports、
  `TacticalAssessment`、`ExecutionProposal`、`ExecutionContext`、Black Shark adapters、
  `InstitutionalOpenOrderSnapshot`、`StockMarketModel`、identity／Goal／settlement classes。

Review method：

1. 以 production source 作 behavior truth。
2. 以 fixed-seed／parity reports 作 validated behavior evidence。
3. 以 tests／contracts 交叉核對 state ownership、rollback、account、matching、RNG 與
   information boundary。
4. 將「port proven」與「implementation/schema proven」分開判斷。

## 4. Production Baseline

### Kevin

- stable id：`actor.kevin`。
- family：Retail。
- V1：Accepted／Frozen V2。
- rollback：Legacy、Phase2B compatibility、Phase2B.2 goal-aware。
- Global default：LEGACY。

### Black Shark

- stable id：`actor.black_shark_capital`。
- family：Institutional／FOREIGN。
- legacy：`FOREIGN_1`／外資 1。
- V1：ACCEPTED candidate profile，startup default 仍 LEGACY。
- rollback：actor-scoped LEGACY／CANDIDATE。

### Shared truth

- `OrderBook`：sole matching engine。
- `UserAccount`／`AccountLedger`：sole writable accounting truth。
- Price：actual fill only。
- Goal progress：settled holdings only。
- no second Trader／Account／Portfolio。
- no architecture／diagnostics RNG draw。
- private Goal／Tactical／Risk 不進正式 UI。

## 5. Architecture Scorecard

| Component | Kevin | Black Shark | Verdict |
|---|---|---|---|
| NamedAgentRuntime | used by Kevin facade | used by BlackSharkRuntime | **PARTIAL / REFINE** |
| AgentRuntimeContext | used，含 retail-shaped caller data | used，另有 institutional input extension | **PARTIAL** |
| AgentGoalPolicy | Kevin adapter／persistent lifecycle | Black Shark adapter／temporary bridge | **PROVEN_GENERIC port; impl-specific** |
| AgentTacticalPolicy | BotDecision adapter | InstitutionalDecision adapter | **PROVEN_GENERIC port** |
| TacticalAssessment | shared，仍帶 BotDecision enum | shared，仍帶 BotDecision enum | **PARTIAL / compatibility debt** |
| AgentRiskPolicy | Kevin recovery adapter | institutional feasibility adapter | **PROVEN_GENERIC port; semantics-specific** |
| RiskAssessment | pause／recovery fields active | recovery fields mostly 0／false | **PARTIAL** |
| ExecutionStrategy | `GoalAwareRetailExecutionStrategy` | institutional strategy overload | **PARTIAL** |
| ExecutionProposal | HOLD／WAIT／ALLOWED／RISK_OVERRIDE | HOLD／WAIT／ALLOWED | **PROVEN_GENERIC value; optional dispositions** |
| OrderIntent | existing gateway | existing gateway | **PROVEN_GENERIC** |
| Cadence | Kevin 2/3/3 | FOREIGN 11 + stale cancellation | **NOT_PROVEN / NOT_YET** |
| Diagnostics | Kevin-specific | Black-Shark-specific | **LATER for common observer** |

## 6. NamedAgentRuntime Review

### Evidence

`NamedAgentRuntime` 具備共用的 identity、policy injection、Goal history、settlement
progress callback 與 proposal return；它不持有 account、portfolio、OrderBook 或 price。
這一點在 Kevin 與 Black Shark 兩條 production route 都成立。

### Finding

目前 class 仍直接依賴：

- Retail `RetailBotConfig`／`ExecutionContext`；
- Institutional `InstitutionalRuntimeInput`／`InstitutionalExecutionContext`／
  `InstitutionalExecutionStrategy`；
- `Support` 中分開的 Retail／Institutional evidence callbacks。

因此它是「已證明有價值的 common orchestration seam」，但不是已完成的 family-neutral
runtime core。

### Decision

**KEEP concept、REFINE implementation、暫不 SPLIT。**

下一 cleanup 應將 common lifecycle kernel、family runtime extension、family execution
adapter 分清楚；不應在本 review 直接搬 package、改 public API 或改 tick orchestration。

## 7. AgentRuntimeContext Review

### Common fields

`AgentIdentity`、public market snapshot、own account snapshot、settled holdings、own
open-order summary、public event effect 與 tick 已由兩個 actor 使用。

### Family-only fields

- Retail：`aggressiveOpportunity`、`RetailBotConfig`、`BotPersonality`、pending buy、
  SmartOrderPlanner／retail slippage input。
- Institutional：owned detailed orders、sequence／age／remaining、stale cancellation、
  institutional profile、FOREIGN cadence 與 exact quote input。

### Finding

`aggressiveOpportunity` 對 institutional route 固定為 false；institutional constructor
的 retail strategy slots 以 null 表達；`ExecutionContext` 直接包含 RetailBotConfig 與
BotPersonality。這些是 compatibility／family leakage，不是 common domain fields。

### Decision

推薦 Option B：

```text
AgentRuntimeContext
  + RetailRuntimeExtension
  + InstitutionalRuntimeExtension
```

本 phase 不修改 class。

## 8. Goal Review

- `AgentGoal` value object：**PROVEN_GENERIC shape**。
- `AgentGoalPolicy`：**PROVEN_GENERIC port / actor-specific implementation**。
- settled-only `GoalProgressEvaluator`：**PROVEN_GENERIC invariant**。
- `BUILD_POSITION`／`REDUCE_POSITION`：只具 minimal cross-family compatibility，
  **不是 universal Goal taxonomy**。
- Black Shark temporary bridge：接受為 V1 compatibility，不代表正式 institutional
  mandate、target exposure、participation budget 或 rebalancing Goal。

MainForce、Market Maker、永盛、老王尚未提供 Goal production evidence；不能因兩名
actor共用兩個 enum 就宣稱所有 actor 都是 directional Goal。

## 9. Tactical Review

兩個 family 都遵守：

```text
family source -> adapter -> TacticalAssessment -> Goal/Risk/Execution composition
```

這證明 `AgentTacticalPolicy` boundary 的價值，但 `TacticalAssessment` 仍包含：

- `BotDecision.Action sourceAction`。
- `BotDecision.RiskDisposition riskDisposition`。

判定：

- `TacticalAssessment` cross-family boundary：**PROVEN**。
- schema purity：**PARTIAL**。
- leakage classification：**GENERIC_DEBT + ACCEPTABLE_COMPATIBILITY for V1**。
- generic `TacticalAction`：**RECOMMENDED for cleanup，DEFER implementation**。

Black Shark 使用 BotDecision enum 只是 compatibility type；它沒有建立 BotDecision、
沒有呼叫 Retail BotStrategy，也沒有讓 NamedAgentRuntime 直接依賴 BotDecision。

## 10. Risk Review

`AgentRiskPolicy` 是兩個 actor 都使用的 output boundary，因此是 **PROVEN_GENERIC port**。

但 RiskAssessment schema 仍同時表達：

- Kevin lifecycle：stable ticks、pause age、resolved、fallback、defensive assessment。
- Institutional feasibility：invalid market、insufficient funds／stocks、quote/resource。

Black Shark normal risk 以 0／false／null 填入 Kevin-shaped fields，故 schema 判定為
**PARTIAL**。`RiskRecoveryPolicy` 不是 generic rule；Black Shark 不使用 PAUSED recovery、
stable-tick resume 或 max-pause fallback。

## 11. Cadence Review

Kevin 的 2／3／3 與 Black Shark 的 11／half cooldown／event adjustment／stale-cancel
gate 在 trigger、state、RNG ownership 與 order maintenance 上均不同。

結論：

- Generic cadence：**NOT_YET**。
- 不把 `AgentCadencePolicy` 具體化。
- 不把 Kevin numbers 或 Black Shark rules 提升為 global defaults。

## 12. Execution Review

### Strategy

兩個 family 都有「Goal + Tactical + Risk → proposal」責任，但目前只有 Kevin strategy
直接實作既有 `ExecutionStrategy`；Black Shark 使用 institutional overload。故
`ExecutionStrategy` 是 **PARTIAL**，需要 future targeted refine，不需要現在另造
`AgentExecutionStrategy` 同義 interface。

### Proposal

`ExecutionProposal` 在兩邊都能表達 HOLD／WAIT／ALLOWED，且與既有 OrderIntent 接合，
因此 value boundary 為 **PROVEN_GENERIC**。`0..N` 是 capability contract；目前
Kevin／Black Shark production evidence 仍以 0／1 為主，不能當成 Market Maker proof。

`RISK_OVERRIDE` 只有 Kevin 需要，應維持 optional disposition，不要求 Black Shark 填
假 risk lifecycle。

### Urgency／Style

Kevin path 中 `ExecutionUrgency`／`ExecutionStyle` 能影響實際 order semantics；Black
Shark 不使用它們。結論不是把兩邊硬合併，而是：只在 actor execution adapter 中保留
能改變 OrderIntent 的欄位。

## 13. WAIT / HOLD Review

- HOLD 的 zero-intent、no actionable／low confidence／invalid／resource blocked 語意
  在兩邊可共用。
- WAIT 的 formal meaning 在 Kevin 已 frozen；Black Shark 的 WAIT 來自 temporary
  directional Goal bridge，仍是 compatibility behavior。
- `BLOCKED_BY_GOAL` 不回到新 path core；它只保留 legacy compatibility。

因此 common contract 納入 HOLD，對 WAIT 記錄 cross-family compatibility caveat，
不把 Kevin pause／Black Shark temporary bridge 混成一種 Goal lifecycle。

## 14. Open-order Observation Review

`OpenOrderSummary` 是 common minimum；Black Shark detailed owned snapshot 是 family
extension。它包含 order id、side、type、status、price、remaining、timestamp、sequence，
由既有 OrderBook read-only projection 產生。

結論：不要將 `InstitutionalOpenOrderSnapshot` 直接泛化成所有 actor 的 context。

## 15. Settlement / Accounting Review

兩個 actor 都通過：

```text
OrderBook -> AccountLedger/UserAccount -> settled snapshot -> GoalProgress
```

這是 hard generic invariant。沒有第二條 matcher、account writer、portfolio mirror、
synthetic fill 或 price writer。

## 16. Diagnostics Review

可抽取的最小 common observation event：

1. decision evaluated；
2. proposal result；
3. intent submitted／execution result；
4. settlement observed。

但現有 Support interface 仍同時包含 Kevin pause、Kevin cadence、Black Shark stale
cancellation 與 institutional decision records。結論：`AgentRuntimeObserver = LATER`。

## 17. RNG Ownership Review

runtime 不擁有 Random；source／actor 擁有並保留既有 draw order。validation diagnostics
不新增 draw。這是 **PROVEN_GENERIC ownership rule**。

## 18. Identity / Legacy Identity Review

`AgentIdentity`、`ImportantActorRegistry`、`NamedAgentAdapter`、`ActorIdentityResolver`
已實作 stable identity 與 legacy binding。Black Shark 進一步證明 stable runtime id 與
legacy event/display key 可並存，正式成為 migration principle。

## 19. Rollback Review

Kevin 三模式與 Black Shark LEGACY／CANDIDATE 都是 actor-scoped，且不重建 core state。
common rule 是 actor-scoped switch + invariant regression，不是 global enum。

## 20. StockMarketModel Coupling Review

Coupling 仍為 **HIGH**：

- initialization 直接建立兩個 named runtime／facade；
- institutional loop 直接分流 Black Shark candidate 或 `makeDecision()`；
- retail loop 直接管理 Kevin config、opportunity、strategy、prepared intent；
- settlement 後分別呼叫 Black Shark／Kevin observation callbacks。

只建議第三 actor前做 targeted extraction，不做 broad orchestration rewrite，以免改 tick
order、Random construction、OrderBook slot 或 settlement timing。

## 21. Technical Debt / Duplication Findings

### Technical debt

- `TacticalAssessment` 的 BotDecision enum dependency：FIX_BEFORE_NEXT_ACTOR。
- Retail-shaped `ExecutionContext`：FIX_BEFORE_NEXT_ACTOR。
- StockMarketModel route／settlement branches：FIX_BEFORE_NEXT_ACTOR。
- Black Shark temporary Goal：ACCEPTED_COMPATIBILITY。
- Kevin／Black Shark diagnostics：ACCEPTED_COMPATIBILITY。
- RiskAssessment family-shaped optional fields：FUTURE_HARDENING。
- family-specific cadence：FIX_WHEN_THIRD_FAMILY（目前非 defect）。

### Duplication

真正 duplication 在 context creation、route selection、settlement observation 與
diagnostics hook；不存在 OrderBook 或 accounting truth duplication。

## 22. Common Contract Deliverable

已建立：

`docs/architecture/named-agent-runtime-v1-common-contract.md`

契約納入 stable identity、read-only context、Goal/Tactical/Risk boundaries、
ExecutionProposal、OrderIntent、existing gateway、OrderBook／AccountLedger truth、
settled-only progress、RNG ownership、actor-scoped rollback、information boundary。

契約排除 universal cadence、universal risk recovery、universal directional Goal、
Belief／Memory／Relationship、MainForce／Market Maker semantics、global default migration。

## 23. Next Actor Analysis

候選比較：

- 老王：低～中 implementation risk；最能測試 Kevin-specific retail leakage；推薦。
- 永盛：可驗證 institutional reuse，但會延伸 Black Shark-specific Goal／cadence bridge；
  放在後續 institutional reuse decision。
- 林國雄：phase machine、manual control、direct market influence；risk HIGH，過早。
- Alpha Trading：bilateral quote／inventory／spread／cancel-replace／0..N；risk 最高，過早。

推薦：**老王（RETAIL）**，但只有在 targeted cleanup 完成並另有 phase sign-off 後才可開始。

## 24. Phase2C Timing

建議：**DEFER_UNTIL_MORE_ACTORS**。

Phase2C 的 Belief／Memory／Relationship 會引入新的 private state、persistence、
observation 與 Career/Sandbox projection contract；目前 common runtime 仍有 schema/
context debt，應先完成更多 actor evidence 與 targeted cleanup。

## 25. Cleanup Recommendation

**TARGETED_ONLY**。

Phase2B.4E 的可能範圍僅為：

1. common context + typed family extensions；
2. TacticalAction compatibility seam；
3. family execution context isolation；
4. StockMarketModel composition／settlement helper；
5. RiskAssessment optional family extension review。

不包含 generic cadence、generic observer full implementation、GoalType expansion、
OrderBook／AccountLedger rewrite、UI private-state projection 或 actor migration。

## 26. Definition of Done Evidence

- Review sections 1–27 已完成於 architecture review 文件。
- Common Contract 已建立。
- Migration Plan 已追加 Phase2B.4D result。
- Production Java 無修改。
- 未開始下一名 actor、Phase2C 或新的 long-run activation campaign；Maven suite 僅包含既有測試。
- P0／P1 findings：無。
- P2 follow-ups：已記錄。

## 27. Maven

本 review 執行：

```text
mvn -q test
```

結果：PASS；Tests run: 378, Failures: 0, Errors: 0, Skipped: 2；exit code 0。

## 28. Git Diff Summary

本 Phase2B.4D 只新增／修改文件：

- `docs/architecture/multi-agent-runtime-v1-review.md`（新增）。
- `docs/architecture/named-agent-runtime-v1-common-contract.md`（新增）。
- `docs/implementation/phase-2b4d-multi-agent-runtime-review-report.md`（新增）。
- `docs/architecture/migration-plan.md`（追加 Phase2B.4D review result）。

沒有修改 `StockMainAction/src/main/java`、`StockMainAction/src/test/java`、OrderBook、
AccountLedger、StockMarketModel production behavior、Kevin 或 Black Shark runtime。
