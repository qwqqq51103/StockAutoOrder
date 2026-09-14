# Phase 2B.4D — Multi-Agent Runtime V1 Architecture Review

日期：2026-09-12
Review status：**PASS with targeted follow-up**
範圍：Kevin／Retail 與 Black Shark／Institutional 的 production evidence review
Production Java：**未修改**
Phase2C：**NOT_STARTED**

本文件是 Phase2B.4D 的 post-validation architecture review。它只根據
`actor.kevin` 與 `actor.black_shark_capital` 的實際 implementation、測試與
long-run parity evidence 判斷 generic boundary；不把尚未驗證的 MainForce、Market
Maker、永盛或老王寫成既有事實。

## 1. Executive Recommendation

### 結論

Phase2B.4D：**PASS**。

目前可以正式保留一個 Named Agent Runtime V1 common contract，但這個 contract
不是「所有 actor 都共用同一份 policy implementation」，也不是「所有 Goal、Risk、
Cadence、Diagnostics schema 已完成泛化」。最可靠的結論是：

1. `AgentIdentity`／legacy binding、immutable own-state observation、settled-only
   progress、policy boundary、`ExecutionProposal`、`OrderIntent`、既有 execution
   gateway、`OrderBook`／`AccountLedger` ownership、private-state boundary 與
   actor-scoped rollback 已有兩個 family 的 production evidence。
2. `NamedAgentRuntime` 已證明是有價值的 orchestration seam，但目前 class 同時含有
   Retail prepare path、Institutional overload 與 family-specific `Support` events，
   因此整體分類為 **PARTIAL／REFINE**，不是無條件 `PROVEN_GENERIC`。
3. `AgentRuntimeContext` 的 immutable common subset 可保留，但
   `aggressiveOpportunity`、retail-shaped `ExecutionContext` 與 institutional
   detailed open-order observation 尚未形成乾淨的共同 context contract。
4. `TacticalAssessment` 已是 cross-family normalization boundary，但仍以
   `BotDecision.Action`／`BotDecision.RiskDisposition` 作 compatibility fields；這是
   可接受的 V1 compatibility debt，不是新的 canonical actor model。
5. Kevin 的 `RiskRecoveryPolicy`、2/3/3 cadence、Black Shark 的 FOREIGN cooldown／
   stale cancellation、temporary Goal bridge 與各自 diagnostics 都必須維持
   actor／family-specific。`AgentCadencePolicy` 仍為 **NOT_PROVEN**。
6. 下一步不應直接開始第三名 actor。建議先做 **Phase2B.4E — Common Runtime
   Cleanup（TARGETED_ONLY）**，只處理會讓下一名 actor 複製 leakage 的幾個結構問題。
7. Cleanup 後的下一名 actor 建議為 **老王／actor.lao_wang（RETAIL）**，用最低的
   domain risk 驗證 Kevin-specific leakage 是否已被隔離；本階段不實作老王。

### Review gate

- 未發現未解決 P0 Critical 或 P1 Major finding。
- 已記錄的 P2 findings：TacticalAssessment compatibility enum、family-specific
  context、StockMarketModel route wiring、diagnostics observer 尚未抽取。
- P2 findings 不阻擋本 review PASS，但在第三名 actor 前需完成 targeted cleanup
  或取得明確 architecture sign-off。

## 2. Proven Production Evidence

### Kevin／Retail evidence

- `docs/architecture/kevin-v1-behavior-contract.md` 定義 Kevin V1 frozen V2、
  Goal → TacticalAssessment → RiskRecoveryPolicy → ExecutionProposal → OrderIntent、
  WAIT／HOLD、bounded risk pause、settled-only progress 與三種 rollback mode。
- `NamedAgentRuntime.prepare(...)` 以 `AgentRuntimeContext` 建立 Goal、呼叫
  `AgentTacticalPolicy`／`AgentRiskPolicy`，再交給既有
  `GoalAwareRetailExecutionStrategy`；見
  `StockMainAction/src/main/java/StockMainAction/model/agent/NamedAgentRuntime.java:112-208`。
- `StockMarketModel.executeRetailInvestorDecisions()` 保留 Kevin facade、
  RetailBotConfig、BotStrategy 與既有 Retail execution gateway；見
  `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java:1394-1448`。
- Phase2B.4B report 已記錄 Kevin parity、rollback、RNG、Goal lifecycle、
  OrderBook／AccountLedger invariants 與完整 Maven regression。

### Black Shark／Institutional evidence

- `docs/architecture/black-shark-v1-behavior-contract.md` 定義 stable identity
  `actor.black_shark_capital`、legacy `FOREIGN_1`、startup default `LEGACY`、
  actor-scoped candidate rollback 與 temporary Goal bridge。
- `BlackSharkRuntime` 以 `NamedAgentRuntime.prepareInstitutional(...)` 接入同一個
  lifecycle seam；見
  `StockMainAction/src/main/java/StockMainAction/model/BlackSharkRuntime.java:25-68`。
- Institutional path 使用 `InstitutionalDecisionSource`、
  `BlackSharkTacticalPolicyAdapter`、`BlackSharkGoalPolicyAdapter`、
  `BlackSharkRiskPolicyAdapter`、`InstitutionalExecutionStrategy`，最後仍交給既有
  Trader／StrategyPipeline／OrderBook／AccountLedger。
- `StockMainModel` 的 Black Shark route 只在 actor identity／delegate 條件符合且
  mode 為 candidate 時啟用；見
  `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java:1035-1047`
  與 `1122-1155`。
- Phase2B.4C-C report 已記錄四組 1500-tick pair、987654／5000-tick pair、
  deterministic replay、10000-tick candidate stability、RNG／cadence／cancellation／
  order／transaction／account／market parity 皆 PASS。

### Hard-truth evidence

- `OrderBook` 仍是唯一 matching engine。
- `UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth。
- Price mutation 仍只發生在 actual fill path。
- `GoalProgressEvaluator` 僅使用 `AccountSnapshot.totalStocks()`；見
  `StockMainAction/src/main/java/StockMainAction/model/agent/GoalProgressEvaluator.java:13-28`。
- `NamedAgentAdapter`／`ActorIdentityResolver` 不建立第二個 Trader 或 Account；見
  `StockMainAction/src/main/java/StockMainAction/model/agent/NamedAgentAdapter.java:7-41`
  與 `ActorIdentityResolver.java:27-58`。

## 3. Retail Runtime Summary

Kevin 的 production path 是一個已 frozen 的 Retail vertical slice：

```text
StockMarketModel
  -> KevinGoalCoordinator compatibility facade
  -> NamedAgentRuntime.prepare
  -> AgentGoalPolicy / KevinGoalPolicyAdapter
  -> AgentTacticalPolicy / KevinTacticalPolicyAdapter
  -> AgentRiskPolicy / KevinRiskPolicyAdapter
  -> GoalAwareRetailExecutionStrategy
  -> ExecutionProposal
  -> existing RetailInvestorAI prepared-intent path
  -> Trader / StrategyPipeline / OrderBook
  -> AccountLedger / UserAccount settlement
```

其 family-specific 部分包括：

- `BotPersonality`、`RetailBotConfig`、`BotRiskManager`、`SmartOrderPlanner`。
- Kevin V2 cadence：tactical re-check 2、trade cooldown 3、rejection backoff 3。
- `RiskRecoveryPolicy` 的 PAUSED、stable ticks、hysteresis、defensive maintenance
  與 max-pause fallback。
- `KevinRuntimeSupport`、`KevinGoalDiagnostics`、`KevinCadenceTrace`、
  `RiskPauseInterval`。

這些差異並不否定 common runtime seam；它們表示 common contract 應描述責任邊界，
而不是把 Retail 數值與 lifecycle 寫進所有 actor 的 runtime core。

## 4. Institutional Runtime Summary

Black Shark 的 production path 是：

```text
StockMarketModel institutional slot
  -> BlackSharkRuntime
  -> NamedAgentRuntime.prepareInstitutional
  -> InstitutionalLegacyCadenceAdapter
  -> InstitutionalDecisionSource
  -> BlackSharkTacticalPolicyAdapter
  -> BlackSharkGoalPolicyAdapter (temporary BUILD / REDUCE)
  -> BlackSharkRiskPolicyAdapter
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing Trader / StrategyPipeline / OrderBook
  -> AccountLedger / UserAccount settlement
```

其 family-specific 部分包括：

- `FOREIGN` profile、base cooldown 11、half cooldown、event-adjusted cooldown。
- actor-owned `Random`、stale cancellation gate、price-distance rule。
- `InstitutionalOpenOrderSnapshot` 的 owned order id／sequence／age／remaining volume。
- resource／quote／position feasibility；不使用 Kevin 的 PAUSED recovery。
- `BlackSharkRuntimeSupport`、cancellation evidence 與 institutional decision trace。

這條 path 證明 NamedAgentRuntime 可以承接另一個 family 的 Goal/Tactical/Risk/
Execution 組合，但也直接暴露了 runtime 目前仍有兩套 input 與 execution context。

## 5. Common Runtime Comparison

分類詞彙：

- `PROVEN_GENERIC`：兩個 production family 都使用，且共同規則可由 evidence 支持。
- `GENERIC_PORT_ACTOR_SPECIFIC_IMPL`：port／value boundary 可共用，但實作與資料
  仍由 actor／family 決定。
- `FAMILY_SPECIFIC`：兩邊的責任或 lifecycle 語意不同，不能合併成單一規則。
- `ACTOR_SPECIFIC`：只由單一 actor 的 frozen contract 證明。
- `NOT_PROVEN`：目前沒有足夠 evidence 宣稱 generic。
- `DEFER`：保留為未來決策，不在本 review 強行抽象。

| Capability | Kevin / Retail | Black Shark / Institutional | Generic status | Review conclusion |
|---|---|---|---|---|
| Identity | `actor.kevin` + RetailInvestor4 | `actor.black_shark_capital` + FOREIGN_1 | `PROVEN_GENERIC` | stable identity、legacy binding、adapter/resolver 可共用；registry 的六名固定 cardinality 仍是 composition constraint |
| Runtime context | `AgentRuntimeContext` + retail `ExecutionContext` | `AgentRuntimeContext` + `InstitutionalRuntimeInput`／`InstitutionalExecutionContext` | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | immutable common subset proven；family extension 尚未乾淨隔離 |
| Goal value | `AgentGoal`、persistent lifecycle | `AgentGoal`、temporary BUILD/REDUCE bridge | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | value shape 可共用；Goal meaning 與 lifecycle 仍 family-specific |
| Goal lifecycle | ACTIVE／PAUSED／resume／complete | source-driven temporary Goal、無 Kevin pause recovery | `FAMILY_SPECIFIC` | 不宣稱 universal Goal lifecycle |
| Tactical source | BotStrategy → BotDecision → adapter | InstitutionalDecisionSource → adapter | `FAMILY_SPECIFIC` | producer 不共用；normalized boundary 共用 |
| TacticalAssessment | 共用 `TacticalAssessment` | 共用 `TacticalAssessment` | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | cross-family boundary proven，但仍有 BotDecision enum debt |
| Risk policy | RiskRecoveryPolicy、bounded maintenance | resource／quote／position feasibility | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | `AgentRiskPolicy` port 可共用；risk semantics 不可合併 |
| RiskAssessment | pause／recovery／fallback counters | 多數 recovery 欄位為 0/false | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | schema 仍含 family-shaped 欄位，需 future cleanup |
| Cadence | 2／3／3 Kevin profile | base 11、stale cancellation、event adjustment | `NOT_PROVEN` | 保留 actor/family-specific；`AgentCadencePolicy` 仍 NOT_YET |
| Execution strategy | `GoalAwareRetailExecutionStrategy` implements current port | `InstitutionalExecutionStrategy` uses institutional overload | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | execution responsibility common，current Java interface 尚未真正 cross-family |
| Execution proposal | HOLD／WAIT／ALLOWED／RISK_OVERRIDE；Kevin 可產生 0..N contract | HOLD／WAIT／ALLOWED；沒有使用 RISK_OVERRIDE | `PROVEN_GENERIC` | proposal value 與 zero-intent rules 可共用；各 disposition semantics 仍由 policy 提供 |
| OrderIntent | existing adapter/gateway | existing adapter/gateway | `PROVEN_GENERIC` | side、type、quantity、price 皆進同一 execution path |
| Open-order observation | summary／own IDs，Retail path較粗 | owned detailed snapshot，支援 stale cancellation | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | `OpenOrderSummary` 是 common minimum；詳細 snapshot 不 genericize |
| Settlement | OrderBook → AccountLedger/UserAccount | same | `PROVEN_GENERIC` | hard invariant，不建立第二 truth |
| Diagnostics | Kevin support／pause/cadence trace | Black Shark support／cancellation trace | `FAMILY_SPECIFIC` | common event shape可觀察，但 sink/schema仍各自維護 |
| RNG ownership | retail strategy／existing market RNG | actor-owned institutional child Random | `PROVEN_GENERIC` | runtime 不擁有 Random；policy/source 保持 actor ownership |
| Information boundary | own snapshot + public market/event | own snapshot + public market/event + owned orders | `PROVEN_GENERIC` | private Goal/Tactical/Risk 不進 Career UI |
| Rollback | Legacy／Phase2B compatibility／Phase2B.2 goal-aware | LEGACY／CANDIDATE | `GENERIC_PORT_ACTOR_SPECIFIC_IMPL` | actor-scoped rollout concept proven；mode vocabulary 不全域化 |

## 6. NamedAgentRuntime

### Decision：**PARTIAL — REFINE**

`NamedAgentRuntime` 已被 Kevin 與 Black Shark 實際使用，且沒有持有 Trader、Account、
Portfolio、OrderBook 或直接執行 matching；這證明「每名 named actor 一個薄
orchestration root」是有價值的 architecture concept。

但目前 runtime core 仍有以下 family leakage：

- class 直接 import／接收 `RetailBotConfig`、`ExecutionContext`、
  `InstitutionalRuntimeInput`、`InstitutionalExecutionContext` 與
  `InstitutionalExecutionStrategy`；見
  `StockMainAction/src/main/java/StockMainAction/model/agent/NamedAgentRuntime.java:3-22`。
- `prepare(...)` 是 Retail-shaped signature；`prepareInstitutional(...)` 是另一路
  overload，而不是同一個 family-neutral cycle contract；見同檔 `112-296`。
- `Support` 同時包含 Kevin／Retail execution evidence 與 institutional evidence；
  見同檔 `538-708`。
- runtime 仍持有 `compatibilityExecutionStrategy`、`goalAwareExecutionStrategy` 與
  institutional strategy 三種 composition slot，表示 orchestration 與 family
  execution adapter 尚未完全分離。

### KEEP / REFINE / SPLIT

- `KEEP` 整個概念：兩個 family 的 evidence 已足夠證明它不是只適用 Kevin 的空想。
- `REFINE` 目前 implementation：下一個 cleanup 應把 common lifecycle／cycle result
  與 family-specific input／execution adapter 分開。
- `SPLIT` 暫不直接做：立即拆成多個 runtime class 可能改變 tick order、settlement
  callback 與 rollback；需先建立 contract tests 與 targeted composition seam。

建議未來形狀（本階段不實作）：

```text
NamedAgentRuntime (common lifecycle/orchestration kernel)
  + AgentRuntimeContext (common immutable observation)
  + family runtime extension / driver
      RetailRuntimeExtension
      InstitutionalRuntimeExtension
  + AgentGoalPolicy / AgentTacticalPolicy / AgentRiskPolicy
  + family execution adapter -> ExecutionProposal
  + actor-scoped observer/cadence support
```

runtime core 不應再直接需要 RetailBotConfig、BotPersonality、FOREIGN profile 或
Kevin cadence numbers。

## 7. AgentRuntimeContext

### Common fields already supported

- `AgentIdentity`／stable agent id。
- public `MarketSnapshot`／future `MarketObservation`。
- own `AccountSnapshot`。
- settled holdings，且與 account snapshot 一致。
- own open-order summary 的最低限度 count／pending buy／pending sell。
- public event effect。
- tick。

`AgentRuntimeContext` 是 immutable record，constructor 會檢查 tick、settled holdings
與 summary 非負；見
`StockMainAction/src/main/java/StockMainAction/model/agent/AgentRuntimeContext.java:16-83`。

### Retail-only fields／dependencies

- `aggressiveOpportunity`：由 Retail market-wide opportunity selection 產生；Black
  Shark 目前固定傳 `false`。
- `RetailBotConfig`、`BotPersonality`、`BotRiskManager`、SmartOrderPlanner inputs。
- Kevin 的 pending buy projection、retail slippage 與 prepared-intent execution。
- Kevin cadence eligibility 與 opportunity probe。

### Institutional-only fields／dependencies

- `InstitutionalRuntimeInput` 的 owned detailed open orders。
- order id、sequence、age、remaining volume、stale price distance 與 cancellation result。
- institutional profile、FOREIGN cooldown、actor-owned Random 與 decision metadata。
- institutional execution context 的 tick-size／price-normalizer 與 order snapshot。

### Audit result

- fake generic field：`aggressiveOpportunity` 對 Institutional 是固定 false，暫屬
  compatibility field，不應升格成 universal agent property。
- nullable compatibility field：`NamedAgentRuntime` institutional constructor 以
  retail strategy slots 為 null；這是 route compatibility，顯示應改用 typed family
  composition，而不是繼續擴大 nullable fields。
- family leakage：`ExecutionContext` 直接含 `BotPersonality` 與 `RetailBotConfig`；見
  `StockMainAction/src/main/java/StockMainAction/model/strategy/ExecutionContext.java:18-63`。

### Context decision

推薦 **Option B**：

```text
AgentRuntimeContext (common immutable observation)
  + RetailRuntimeExtension
  + InstitutionalRuntimeExtension
```

Option A（把所有欄位塞進一個 context）會延續 false／nullable／family leakage；
Option B 能保留 common observation，又能讓 institutional stale-order detail 與
retail opportunity／planner input 由各自 policy composition 擁有。Option C 不需要
另創第三套 global context。

## 8. Goal Architecture

### AgentGoal value object

`AgentGoal` 的 value shape 可視為 **PROVEN_GENERIC**：它表達 owner、symbol、
baseline settled shares、target delta 與 lifecycle state，不直接持有帳戶、訂單簿或
策略；Goal progress 由既有 settled account snapshot 推導。

### AgentGoalPolicy

`AgentGoalPolicy` 是 **PROVEN_GENERIC port / actor-specific implementation**：Kevin
與 Black Shark 都透過同一 port propose／evaluate progress，但 Kevin 的 persistent
risk lifecycle 與 Black Shark 的 temporary directional bridge 不能被合成同一份
implementation。

### BUILD_POSITION／REDUCE_POSITION

目前只證明它們能作為兩個 family 的最小 compatibility vocabulary，不代表所有 actor
都使用 directional goals：

- Kevin：persistent Goal 與 settled progress。
- Black Shark：同一輪 actionable institutional decision 的 temporary mapping。
- MainForce、Market Maker、永盛、老王尚未用 production evidence 證明各自 Goal semantics。

因此不得新增「所有 named actor 都是 BUILD／REDUCE」的規則，也不在本 review 新增
`EXIT`、`FORCED_EXIT`、`PANIC_SELL`、`PROVIDE_LIQUIDITY` 等 GoalType。

## 9. Tactical Architecture

### Cross-family boundary

兩個 family 的 producer 不同，但都形成：

```text
family tactical source
  -> adapter
  -> TacticalAssessment
  -> family Goal/Risk/Execution composition
```

因此 `AgentTacticalPolicy` port 與 `TacticalAssessment` boundary 已有 cross-family
證據；但 `TacticalAssessment` 尚不是完全乾淨的 generic schema。

### Leakage audit

| Field／dependency | Finding | Classification | Decision |
|---|---|---|---|
| `TacticalAssessment.sourceAction: BotDecision.Action` | Black Shark 也使用 retail enum 作相容 type | `GENERIC_DEBT` | `ACCEPTABLE_COMPATIBILITY` for V1；下一 cleanup **RECOMMENDED** generic `TacticalAction` |
| `TacticalAssessment.riskDisposition: BotDecision.RiskDisposition` | normalized assessment 仍帶 legacy retail risk enum | `GENERIC_DEBT` | 只作 adapter compatibility，不得讓 runtime 依賴 BotDecision |
| `TacticalAssessment.sourceReason` | reason 可保存 producer context | `ACCEPTABLE_COMPATIBILITY` | reason 不得被當成 universal semantics 或 UI truth |
| Kevin BotDecision／BotStrategy | 只在 Kevin adapter／legacy path | `ACCEPTABLE_COMPATIBILITY` | 保持 adapter boundary |
| InstitutionalDecision | Black Shark adapter-only producer | `ACCEPTABLE_COMPATIBILITY` | 不升格為 generic decision DTO |

### TacticalAction recommendation

未來建立 generic `TacticalAction`（BUY／SELL／HOLD）是 **RECOMMENDED**，但不是
Phase2B.4D implementation。應在 Phase2B.4E 先補相容 mapping／parity tests，再考慮
移除 `BotDecision.Action` 對 generic value 的依賴；不能直接改 enum 造成 Kevin 或
Black Shark fingerprint drift。

## 10. Risk Architecture

### Proven boundary

`AgentRiskPolicy` 已由 Kevin 與 Black Shark 使用，且兩邊都只回傳 risk evidence，
不直接 submit、cancel、寫帳戶或改價格。因此 `AgentRiskPolicy` port 是
**PROVEN_GENERIC**。

### Family-specific semantics

- Kevin `RiskRecoveryPolicy`：PAUSED、stable ticks、exposure、open-order obstruction、
  bounded defensive maintenance、max-pause fallback、resume original Goal。
- Black Shark `BlackSharkRiskPolicyAdapter`：invalid market／quote、available cash／
  stocks、position feasibility；不提供 Kevin recovery lifecycle。

### RiskAssessment schema finding

`RiskAssessment` 同時包含 `stableTicks`、`pauseAgeTicks`、`resolved`、
`fallbackActive`、`defensiveAssessment` 等 Kevin lifecycle 欄位；Black Shark 正常
assessment 以 0／false／null 填入。這不是 correctness blocker，因為 policy owner
仍正確隔離，但屬 **GENERIC_DEBT／P2**。後續應考慮 common risk summary + typed
family extension，不可把 240-tick max-pause 或 stable recovery 宣稱為 universal。

## 11. Cadence Architecture

### Evidence

| Family | Proven cadence |
|---|---|
| Kevin | tactical re-check 2、trade cooldown 3、rejection backoff 3 |
| Black Shark | FOREIGN base cooldown 11、half cooldown、event adjustment、stale cancellation random gate／distance rule |

兩者都存在 gate／cooldown，但 state machine、trigger、random ownership、order
maintenance 與 rejection semantics 不同。不能從「都有 cooldown」推導 universal
`AgentCadencePolicy`。

### Decision

- Generic cadence：**NOT_PROVEN / NOT_YET**。
- Architecture direction：若未來第三個 actor 顯示有穩定共用的 gate vocabulary，才
  考慮 generic policy port + actor-specific implementation；目前不是 implementation
  requirement。
- Kevin／Black Shark cadence 保持各自 adapter／support；不互換數值、不合併 stale
  cancellation into Kevin cadence。

## 12. Execution Architecture

### ExecutionStrategy

Execution responsibility 已跨兩個 family 出現，但 Java contract 還不完整：Kevin 的
`GoalAwareRetailExecutionStrategy` implements `ExecutionStrategy`，Black Shark 的
`InstitutionalExecutionStrategy` 則接受 `InstitutionalExecutionContext` 的 family-
specific overload，並由 `NamedAgentRuntime` 另存一個 field。

因此 final status 是 **PARTIAL**：execution strategy concept 可共用，現有 interface
不是完整 cross-family proof。下一 cleanup 只需先固定 proposal boundary 與 execution
adapter ownership，不應立刻 rename／big-bang split。

### ExecutionProposal

`ExecutionProposal` 是 **PROVEN_GENERIC value boundary**：兩個 family 都實際產生
`HOLD`／`WAIT`／`ALLOWED` proposal，並把可執行內容表達成既有 `OrderIntent`。其
`0..N` cardinality 是 contract capability；目前兩個 production actor 的實際單輪
結果仍以 0 或 1 為主，不能把 Market Maker 的 0..N 需求寫成已驗證。

`RISK_OVERRIDE` 由 Kevin risk recovery 使用；Black Shark 沒有使用它，因此它是
optional disposition，不是所有 actor 都必須實作的 common behavior。

### WAIT／HOLD

- `HOLD`：兩個 family 都表示沒有可執行 tactical proposal、低信心、invalid／resource
  blocked 或 no-op；zero intent，這部分可視為 generic。
- `WAIT`：proposal contract 的語意是 Goal 有效、tactical evidence 有意義但方向不
  適合；Kevin 是正式 Goal-aware matrix，Black Shark 則來自 temporary directional
  bridge。因此 WAIT 的 value semantics **PARTIAL／compatibility-proven**，不能宣稱
  institutional Goal lifecycle 已與 Kevin 相同。
- `BLOCKED_BY_GOAL`：保留給 legacy compatibility，不是新 normal-decision engine。

## 13. Open-order Observation

common minimum 是 `AgentRuntimeContext.OpenOrderSummary`：count、pending buy、
pending sell。它足以讓 policy 知道 own exposure 的粗粒度狀態，但不足以做 institutional
stale cancellation。

Black Shark 的 `InstitutionalOpenOrderSnapshot` 是 actor-specific detailed observation：
order id、side、type、status、price、original／remaining volume、timestamp、sequence。
它由既有 OrderBook 產生 immutable owned-only projection；不是第二份 order ledger。

結論：保留 `OpenOrderSummary` 作 common level；不要把 institutional detailed
snapshot 直接升格為 generic context。若未來第三 actor需要細節，應以 typed extension
或 capability 進入，不把其他 actor 的 order details 放進 common context。

## 14. Settlement / Accounting

這是目前最強的 generic invariant：

```text
OrderIntent
  -> existing Trader / StrategyPipeline
  -> OrderBook
  -> actual fill
  -> UserAccount / AccountLedger
  -> settled AccountSnapshot
  -> GoalProgress
```

兩個 family 都沒有建立第二個 matching、account、portfolio 或 transaction truth。
Price 只由 actual fill 改變；Goal progress 只用 settled holdings。這些規則應正式
進入 Common Contract，且任何新 actor 必須以 invariant tests 證明。

## 15. Diagnostics

### Current evidence

Kevin 與 Black Shark 都已有以下可觀察事件：

- decision evaluated／source evaluated；
- proposal result；
- intent submitted／execution result；
- settlement／account observation；
- open-order observation。

但現有 `NamedAgentRuntime.Support` 同時放入 `DecisionEvidence`、
`InstitutionalDecisionEvidence`、`ExecutionEvidence`、`InstitutionalExecutionEvidence`、
Kevin pause callbacks 與 institutional gate callbacks；見
`NamedAgentRuntime.java:538-708`。因此目前不宜宣稱 generic observer 已完成。

### Decision

`AgentRuntimeObserver`：**LATER**。

未來若抽取，只保留兩邊真正共有的最小事件：

1. decision evaluated；
2. proposal result；
3. intent submitted／execution result；
4. settlement observed。

Kevin risk pause、Black Shark stale cancellation、actor-specific cadence evidence
仍應留在 extension diagnostics，不得變成 common required fields，也不得進 Career UI。

## 16. RNG Ownership

Generic runtime **不得擁有 Random**。目前 evidence 支持：

- Kevin 保留既有 retail strategy／market RNG ownership。
- Black Shark 由 institutional actor／decision source 持有 child Random，保留建立順序
  與 conditional draw order。
- cadence／diagnostics／fingerprint／account observation 不新增 random draw。

Runtime 只協調 policy 與 callback，不得為了 trace、observer、Goal 或 architecture
diagnostics 呼叫 Random。

## 17. Identity / Legacy Identity

### Proven generic identity concepts

- `AgentIdentity` 是 immutable stable identity metadata。
- `ImportantActorRegistry` 是 identity descriptor source；`NamedAgentAdapter` 綁定
  已存在的 legacy Trader。
- `ActorIdentityResolver` 以 stable id、legacy id 與 Trader identity lookup，並拒絕
  duplicate binding。

### Migration principle

Black Shark 證明 stable named identity 與 legacy event/display identity 可以同時存在：

```text
stable runtime identity = actor.black_shark_capital
legacy event identity = FOREIGN_1 / 外資 1
```

這應正式成為 migration principle：stable identity 不因 legacy lookup／UI display
而改名；legacy key 只作 compatibility locator，不能被當成第二份 domain identity。

目前 registry 固定六名重要角色是 Phase 1 composition rule，不宣稱 registry cardinality
已完成無限泛化。

## 18. Rollback

actor-scoped rollback 是 **PROVEN_GENERIC concept**，但 mode vocabulary 是
family-specific：

- Kevin：`LEGACY`、`PHASE2B_COMPATIBILITY`、`PHASE2B2_GOAL_AWARE`。
- Black Shark：`LEGACY`、`CANDIDATE`。

不可建立全域 enum 來統一所有 actor 的 behavior mode。共同要求是：

- rollback 只切換 actor route／composition；
- 不重建 Trader、Account、Portfolio、OrderBook；
- 不 reset holdings、不補造 transaction、不回寫 price；
- rollback 後仍通過固定 seed／account／market invariant。

## 19. StockMarketModel Coupling

### Decision：**HIGH**

Phase2B.4A 原判定 HIGH 在兩個 actor 接入後仍成立，原因是：

- `StockMarketModel` 仍直接建立 identity bindings、Black Shark runtime、Kevin coordinator。
- tick loop 仍以 `if (isBlackSharkCandidate(...))` 分流 institutional actor，其他 actor
  直接呼叫 `makeDecision()`；見 `StockMarketModel.java:1035-1047`。
- Retail loop 仍直接管理 Kevin configuration、opportunity selection、strategy route、
  intent execution；見 `StockMarketModel.java:1394-1448`。
- settlement 後分別維護 Black Shark 與 Kevin 的 progress／account／open-order
  diagnostics；見 `StockMarketModel.java:1074-1102`。

### Refactor decision

不要因 class 很大就做大重構。第三 actor 前只建議 **TARGETED_ONLY**：

1. 抽 actor runtime composition／input factory 的最小 seam。
2. 把 per-family route selection 與 settlement observation 的重複 orchestration
   收斂到不改 tick order 的 application-level helper。
3. 保留 legacy direct routes 與 actor-scoped feature flags。

若 targeted extraction 會改變 tick order、Random child construction、OrderBook
processing slot 或 settlement callback timing，應延期並重新做 architecture gate。

## 20. Technical Debt Register

分類：`FIX_BEFORE_NEXT_ACTOR`、`FIX_WHEN_THIRD_FAMILY`、`FUTURE_HARDENING`、
`ACCEPTED_COMPATIBILITY`。

| Debt | Category | Impact / action |
|---|---|---|
| `TacticalAssessment` 依賴 `BotDecision.Action`／`RiskDisposition` | `FIX_BEFORE_NEXT_ACTOR` | 保留 V1 adapter，但在 cleanup 建立 `TacticalAction` mapping／parity seam，避免第三 actor繼續依賴 retail enum |
| Black Shark temporary BUILD／REDUCE Goal mapping | `ACCEPTED_COMPATIBILITY` | 不代表 institutional mandate；只有正式 exposure／participation semantics 出現時才重做 Goal contract |
| Retail-shaped `ExecutionContext` | `FIX_BEFORE_NEXT_ACTOR` | common runtime 不應要求 `BotPersonality`／`RetailBotConfig`；以 typed extension／execution adapter 隔離 |
| Kevin-specific cadence／pause diagnostics | `ACCEPTED_COMPATIBILITY` | 不升格為 generic required fields；保留 Kevin V1 frozen contract |
| Black-Shark-specific stale cancellation diagnostics | `ACCEPTED_COMPATIBILITY` | 保留 actor-owned evidence；不塞入 generic observer required schema |
| `StockMarketModel` actor route branches | `FIX_BEFORE_NEXT_ACTOR` | targeted composition／settlement helper；不得改 tick order |
| stable／legacy identity and event key coexistence | `ACCEPTED_COMPATIBILITY` | 已被 Black Shark 證明為正式 migration principle |
| family-specific cadence | `FIX_WHEN_THIRD_FAMILY` | 目前不是 defect；只有第三 family 提供新 cadence evidence 才重新設計 |
| `RiskAssessment` Kevin lifecycle fields on institutional normal path | `FUTURE_HARDENING` | common risk summary + typed extension；不得填假語意或宣稱 universal recovery |
| common diagnostics observer | `FUTURE_HARDENING` | 先累積第三 actor evidence，再抽最小五事件 observer |

## 21. Duplication Audit

| Area | Finding | Assessment |
|---|---|---|
| runtime lifecycle orchestration | `NamedAgentRuntime` 共用 Goal／progress orchestration，但 retail／institutional decision entry point 分成兩套 | 真實 partial duplication；不需立即 split，需 targeted refine |
| context creation | `AgentRuntimeContext.observation` 在兩條 route 重複組裝；institutional 又有 detailed input | 真實 duplication，且暴露 family leakage |
| execution submission | Kevin 與 Black Shark 都交既有 Trader／gateway；route wrapper 不同 | orchestration duplication，沒有第二 execution truth |
| settlement observation | `StockMarketModel` 在 OrderBook 後分別呼叫 Black Shark／Kevin callback | 真實 composition-root duplication；第三 actor前 targeted extraction |
| diagnostics hooks | `Support` 同時維護 Kevin／institutional records | 真實 schema duplication，但資料語意不同；observer deferred |
| mode routing | Kevin feature flags + Black Shark candidate flag 由 StockMarketModel 管理 | 真實 route branching；不得以 global enum 取代 actor-scoped modes |
| matching／accounting | 兩邊最後都使用同一 OrderBook／AccountLedger | **沒有 duplication of truth**，禁止重構成第二 gateway |

## 22. Proven Generic Contract

正式 common contract 另見：

`docs/architecture/named-agent-runtime-v1-common-contract.md`

目前只納入：

- stable `AgentIdentity` 與 legacy binding coexistence；
- immutable、read-only、own-scoped runtime observation；
- `AgentGoalPolicy`／`AgentTacticalPolicy`／`AgentRiskPolicy` 的責任 boundary；
- `TacticalAssessment` 作為 normalization boundary（但記錄 BotDecision enum debt）；
- `AgentGoal` value object 與 settled-only progress；
- `ExecutionProposal` zero-intent／proposal boundary；
- existing `OrderIntent` 與 execution gateway；
- `OrderBook` sole matching、`AccountLedger`／`UserAccount` sole accounting；
- actual-fill-only price mutation；
- actor-scoped rollback；
- RNG 不由 generic runtime 擁有；
- private Goal／Tactical／Risk 不進 Career UI。

common contract 明確不納入 universal cadence、Kevin risk recovery、institutional stale
cancellation、universal directional Goal、Belief、Memory、Relationship 或任何 speculative
actor feature。

## 23. Next Actor Analysis

| Candidate | Architecture learning value | Implementation risk | Reuse proof value | Time cost | New abstraction pressure |
|---|---|---:|---:|---:|---|
| 老王／actor.lao_wang | 高：檢查 Kevin-specific retail leakage與第二種 Retail policy | 低～中 | 高：驗證 common retail runtime 與 Goal/Tactical boundary | 中 | 會迫使 context、TacticalAction、retail execution extension 清楚分界 |
| 永盛投資／actor.yongsheng_investment | 中～高：驗證 institutional adapter family reuse | 中 | 高：能暴露 Black Shark-specific policy／Goal bridge | 中～高 | 可能需要第二套 institutional Goal／cadence semantics |
| 林國雄／actor.lin_guo_xiong | 很高，但涵蓋 phase machine、story、manual control、market influence | 高 | 中 | 高 | 可能需要新的 influence／phase command boundary |
| Alpha Trading／actor.alpha_trading | 最高：bilateral quoting、inventory、spread、cancel/replace、0..N | 很高 | 低（新 family） | 很高 | 需要 QuotePlan／market-making execution contract |

### Recommendation

推薦 **老王** 作為 cleanup 後的下一名 actor，但只推薦方向，不在 Phase2B.4D
implementation。理由是：Black Shark 已完成第一次跨 family proof；現在最需要驗證的是
Kevin／Retail-specific assumptions 是否真的被隔離，而不是立即把 MainForce 或 Market
Maker 的新 execution paradigm 帶進來。老王能以較低風險暴露這些 leakage，並保留
OrderBook／AccountLedger／identity invariants 的同一驗證方法。

這不是宣稱老王已開始，也不是宣稱永盛不重要；永盛應在 retail second proof 或
targeted cleanup 後，作為下一個 institutional reuse decision 再評估。

## 24. Phase2C Timing

建議：**DEFER_UNTIL_MORE_ACTORS**。

理由：

- Goal/Tactical/Risk boundary 目前只有兩個 named actors，且 TacticalAssessment 與
  RiskAssessment 仍有 compatibility schema debt。
- GDD 的 Belief／Memory／Relationship 會引入新的 private state、observation、
  persistence 與 information projection boundary；不應在 runtime common contract 尚
  未完成 targeted cleanup 前開始。
- Phase2C 不是本 review 的 hidden implementation scope；維持 `NOT_STARTED`。

## 25. GDD Alignment

本 review 與 GDD 的關係如下：

- GDD 01／03 要求角色身份、資產、Goal、Strategy、風險與可解讀但可錯誤的市場行為；
  common contract 支持 identity／Goal／tactical／risk separation，但沒有假稱 Belief
  或 Memory 已存在。
- GDD 04／06 要求 Career 不揭露 NPC 真實 Goal／Strategy／Risk，並把事件與角色解讀
  分開；目前 private state 仍留在 runtime／support/test boundary，未進正式 UI。
- GDD 05／07 要求真實資金、成交、持股、影響力與長期世界；本 review 保留
  OrderBook／AccountLedger sole truth、actual-fill price 與 settled-only progress，
  但不把 Career persistence／NPC Belief 宣稱完成。
- `BUILD_POSITION`／`REDUCE_POSITION` 只作目前兩個 actor 的 minimal compatibility
  vocabulary；不能代替 GDD 中更豐富的 ACCUMULATE、DISTRIBUTE、PROVIDE_LIQUIDITY、
  TEST_LIQUIDITY 或 EXIT semantics。
- Pump、Dump、Shakeout、Bull Trap 等仍應是多角色互動後結果／標籤，不由 runtime common
  contract 保證。

## 26. Cleanup Recommendation

### Decision：**TARGETED_ONLY**

Phase2B.4E 若批准，應只處理以下 blockers／follow-ups：

1. 把 common runtime cycle 與 Retail／Institutional input extension 分界；避免以 null
   strategy slots 或固定 false 欄位表達 family 差異。
2. 建立 `TacticalAction` compatibility mapping 的最小 seam，讓 generic
   `TacticalAssessment` 不再增加對 `BotDecision.Action` 的依賴；保留 adapter 與 parity
   regression。
3. 將 Retail-shaped `ExecutionContext` 與 institutional execution context 從
   common runtime orchestration 退到 typed family execution adapter。
4. 抽 StockMarketModel 的 actor composition／settlement observation 最小 helper，
   嚴格保持 tick order、Random construction、OrderBook processing 與 settlement timing。
5. 重新檢查 `RiskAssessment` 的 family extension 方案；不重做 Kevin V1，不把 institutional
   fields 填成假語意。

不建議在 2B.4E 做：package big-bang rename、global cadence、generic observer full
implementation、GoalType expansion、OrderBook／AccountLedger rewrite 或 UI private-state
projection。

## 27. Recommended Next Phase

主要建議只有一個：

**Phase2B.4E — Common Runtime Cleanup（TARGETED_ONLY）**。

Phase2B.4D 不開始 2B.4E；本文件只完成 review、common contract 與 migration
recommendation。2B.4E 若獲准，仍須另有 phase specification、scope、rollback 與 tests。

## 28. Review / Test / Scope Gate

- Production Java：未修改。
- 新 actor：未接入。
- Kevin V1：FROZEN。
- Black Shark V1：ACCEPTED，startup default 仍 LEGACY。
- Generic cadence：NOT_YET。
- Phase2C：NOT_STARTED。
- 本 review 未重新執行 long-run activation campaign。

後續 implementation phase 必須重新驗證 fixed seed、identity、OrderBook、AccountLedger、
settled-only progress、rollback、information boundary 與沒有額外 RNG draw。

## 29. Phase2B.4E Cleanup Outcome

Phase2B.4E 已依本 review 的 `TARGETED_ONLY` decision 完成，結果為：
**PASS；intended behavior difference = NONE**。

### Common runtime cleanup

- `TacticalAction` 已建立為最小 family-neutral `BUY`／`SELL`／`HOLD` enum。
- `TacticalAssessment` 與 `ExecutionProposal` 已移除對 `BotDecision.Action`／
  `BotDecision.RiskDisposition` 的 generic type dependency。Legacy `BotDecision` 仍只
  留在 Retail／Kevin compatibility adapter、risk policy 與 actor-specific diagnostics。
- `AgentRuntimeContext` 現在只保留 identity、market、account、settled holdings、open
  order summary、public event 與 tick；Retail opportunity 透過 typed
  `RetailRuntimeExtension` 傳入 Retail policy／support，不再以 common `false` 欄位表達。
- `ExecutionContext` 明確視為 Retail-only；Institutional 維持自己的
  `InstitutionalExecutionContext`／`InstitutionalRuntimeInput`，沒有進行 package 或
  class big-bang rename。

### Routing and settlement cleanup

- `NamedAgentSettlementObserver` 只抽取 actor-scoped、read-only settlement observation
  wiring；沒有取得 OrderBook、帳務寫入或價格寫入責任。
- `StockMarketModel` 的 tick order、Random construction、`OrderBook.processOrders()`、
  settlement timing 與既有 actor routing 保持不變。
- 沒有實作 universal cadence、generic observer、RiskAssessment family split、第三名
  actor 或 Phase2C。`RiskAssessment` 的 Kevin lifecycle compatibility schema debt
  留作 `FUTURE_HARDENING`；沒有新增或擴大以 institutional `0`／`false`／`null`
  假值填補 universal semantics。

### Gate result

- Kevin V1 regression 與 Black Shark V1 parity／rollback regression 通過；原有
  `Legacy`／`Phase2B compatibility`／`Phase2B.2 goal-aware` rollback seam 保留。
- 完整 Maven suite：`Tests run: 378, Failures: 0, Errors: 0, Skipped: 2`。
- startup default 仍為 `LEGACY`；Kevin 仍 `FROZEN`；Black Shark 仍 `ACCEPTED`。
- 建議下一個 readiness proof 為 `actor.lao_wang`，但 Lao Wang 尚未實作或接入。
- Phase2C 仍為 `NOT_STARTED`。
