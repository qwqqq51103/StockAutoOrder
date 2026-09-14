# Named Agent Runtime V1 Common Contract

狀態：**CREATED by Phase 2B.4D architecture review**
適用證據：`actor.kevin`／Retail、`actor.black_shark_capital`／Institutional FOREIGN 與
`actor.yongsheng_investment`／Institutional INVESTMENT_TRUST
契約性質：目前已被 production evidence 支持的最小 common boundary
非目標：不是所有 named actor 的完整 gameplay model，也不是 Phase2C specification

本契約只記錄兩個已驗證 family 可以共同遵守的規則。未被兩個 production actor
證明的 cadence、risk recovery、Goal taxonomy、Belief、Memory、Relationship 與
Market Maker quote semantics 不得寫入本契約。

## 1. Stable identity

每一名 named actor 必須有 immutable `AgentIdentity`，並可同時保留 legacy binding：

```text
stable identity     = actor-scoped named id
legacy identity     = existing Trader / event / display locator
```

Black Shark 的 proven example：

```text
actor.black_shark_capital
legacy FOREIGN_1 / 外資 1
```

Yongsheng 的 proven example：

```text
actor.yongsheng_investment
legacy INVESTMENT_TRUST_1 / 投信 1
```

規則：

- stable id 不因 legacy event key 或 UI display name 改變。
- `NamedAgentAdapter` 只包住既有 Trader；不得建立第二個 Trader、Account、Portfolio。
- registry／resolver 可以做 identity lookup，但不擁有 market、order 或 accounting state。
- legacy key 是 migration locator，不是第二份 domain identity。

## 2. Runtime ownership

`NamedAgentRuntime` 可以作為每名 actor 的薄 orchestration root，但其 ownership 只限：

- policy composition；
- actor-scoped Goal lifecycle coordination；
- proposal/result callbacks；
- settlement 後的 read-only progress observation。

runtime 不得擁有或直接寫入：

- `Trader`、`UserAccount`、`AccountLedger`、Portfolio；
- `OrderBook` matching state；
- Stock price；
- committed transaction／fill truth；
- 其他 actor 的 private state。

目前 `NamedAgentRuntime` 的 Retail／Institutional input split 是 accepted implementation
debt；未來 cleanup 必須讓這個 ownership boundary 更清楚，但不得以 cleanup 重建
market truth。

## 3. Runtime context

Common runtime input 必須是 immutable、owner-scoped、read-only observation，最低包含：

- `AgentIdentity`；
- public market observation／snapshot；
- own `AccountSnapshot`；
- settled holdings，且與 account snapshot 一致；
- own open-order summary 的最低限度資訊；
- public event/news effect；
- tick／simulation context。

Common context 不得包含：

- mutable `StockMarketModel`、`OrderBook`、Account 或 UI reference；
- 其他 actor 的 Goal、Strategy、Risk、Portfolio、Memory、Relationship；
- future event／future price／random seed；
- 可直接 submit 或 mutate truth 的 handle。

Family-specific data 必須留在 typed extension／policy input：

- Retail：BotPersonality、RetailBotConfig、opportunity、SmartOrderPlanner input。
- Institutional：owned detailed order snapshot、stale cancellation evidence、institutional
  profile、family cadence 與 quote capability。

不得使用固定 false、nullable strategy slot 或 fake Retail value 來假裝 family data
是 common field。

## 4. Goal boundary

`AgentGoal` 是 desired outcome value object，不是 OrderIntent、Strategy、Account 或
price command。Goal progress 只由 settled `AccountSnapshot`／既有 settlement evidence
計算。

`AgentGoalPolicy` 是可共用的 policy port，至少表達：

- propose／retain actor-scoped Goal；
- evaluate settled progress；
- 由 actor-specific policy 決定 lifecycle transition。

目前 `BUILD_POSITION`／`REDUCE_POSITION` 只是兩個 family 的 minimal compatibility
vocabulary，並非 universal directional Goal taxonomy。MainForce、Market Maker、
其他 Institutional 與未來 Belief/Memory 不得被迫套入這兩個 type。

## 5. Tactical boundary

每個 family 可以有自己的 tactical producer，但進入 common runtime 的 normalized
boundary 是 `TacticalAssessment`：

```text
family source -> compatibility adapter -> TacticalAssessment
```

規則：

- generic runtime 不直接依賴 `BotDecision` 或 `InstitutionalDecision` producer DTO。
- tactical assessment 不提交 order、不寫帳戶、不改 price。
- confidence、actionability、bias、quantity/order metadata 必須保持 bounded、可重播。
- common runtime 的 tactical boundary 使用 `TacticalAction`／`TacticalAssessment`；
  不把 `BotDecision.Action` 或 `RiskDisposition` 作為 canonical generic field。
- `BotDecision.Action`／`RiskDisposition` 仍可存在於 Retail／Kevin compatibility
  adapter、source DTO 與 actor-specific diagnostics，但不得回流成 common runtime
  contract dependency。
- `TacticalAction` 現已以最小 `BUY`／`SELL`／`HOLD` enum 落地；本契約不因此擴張
  speculative tactical vocabulary。

## 6. Risk boundary

`AgentRiskPolicy` 只回傳 immutable risk assessment／evidence：

- 不 submit／cancel order；
- 不寫 cash、shares、price、transaction；
- 不直接改 GoalType；
- bounded defensive maintenance 若存在，仍須回到同一 proposal／OrderIntent／gateway。

Risk semantics 是 actor／family-owned：

- Kevin 的 PAUSED、stable ticks、hysteresis、max-pause fallback 不是 universal rule。
- Black Shark 的 resource／quote／position feasibility 不代表所有 institutional actor
  都共享同一 risk policy。
- `RiskAssessment` schema 尚有 Kevin lifecycle fields 的 compatibility debt；不得以
  0／false 填值就宣稱 semantics 已泛化。

## 7. Execution boundary

Execution policy／strategy 必須把 Goal、Tactical、Risk 與 own execution capability
組合成 `ExecutionProposal`，再使用既有 `OrderIntent` contract。

`ExecutionProposal` common rules：

- `sourceAction` 使用 family-neutral `TacticalAction`；legacy action 只在相容 adapter
  邊界轉換。
- `HOLD`：無可執行 tactical proposal、低信心、invalid、resource blocked 或 no-op；
  必須是 zero intent。
- `WAIT`：Goal 仍有效且 tactical evidence 有意義，但方向不適合該 Goal；必須是
  zero intent。Kevin 的 semantics 已 frozen；Black Shark 的 semantics 仍是 temporary
  compatibility bridge。
- `ALLOWED`：可包含一個或多個合法 `OrderIntent`；0..N 是 capability contract，
  不是目前 actor 已證明每 tick 都會產生 N 個 intent。
- `RISK_OVERRIDE`：optional actor-specific disposition；只有具有實際 risk maintenance
  semantics 的 actor 才使用，不能要求 Black Shark 假造 Kevin recovery。
- `BLOCKED_BY_GOAL`：只保留 legacy compatibility，不作新的 normal-decision engine。

`ExecutionUrgency`／`ExecutionStyle` 只有在能改變 OrderIntent 的 order type、price、
quantity、timing、TIF 或等價 execution semantics 時才有 domain value；display-only
enum 不屬於 common contract。

## 8. OrderIntent and gateway

`OrderIntent` 是一次執行意圖，不保證成交，也不擁有 OrderBook 排序。所有 family 必須
共用既有 execution gateway、資產限制、流動性、部分成交、滑價、撤單與 rejected path。

不得由 runtime 或 strategy 直接：

- 呼叫第二個 matching engine；
- 自行計算／寫入 committed fill price；
- 自行寫入 UserAccount／AccountLedger；
- 用 accepted／open／frozen order 假造 Goal progress。

## 9. Settlement and hard invariants

所有 named actor 必須遵守：

```text
OrderIntent
  -> existing Trader / execution pipeline
  -> OrderBook (sole matcher)
  -> actual fill
  -> UserAccount / AccountLedger (sole writable accounting truth)
  -> settled AccountSnapshot
```

Hard invariants：

- Price 只能由 actual fill 改變。
- `OrderBook` 是唯一 matching engine。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- 不新增第二個 Trader、Account、Portfolio、transaction journal 或 attribution truth。
- Goal progress 只使用 settled holdings。
- partial fill、frozen resource、cancel、reject 與 slippage 共用既有 core semantics。

## 10. RNG ownership and determinism

Generic runtime 不擁有 Random，也不得因 diagnostics、observer、fingerprint 或 context
建立新增 random draw。

actor／family source 可以持有其既有 RNG，但必須：

- 保留 actor creation／child-seed order；
- 保留 conditional draw order；
- 使用 fixed seed 能重播 decision／order／settlement trace；
- validation identity 可排除 UUID／wall clock／process-global order id，但不得修改
  production identity semantics。

## 11. Information boundary

Career／正式 UI 只能收到 public actor projection、market／account public state、成交與
可見歷史。下列資料維持 private runtime／Sandbox／validation boundary：

- 真實 Goal、TacticalAssessment、RiskAssessment；
- cadence deadline、random draw detail、未送出的 OrderIntent；
- private portfolio detail、future decision、其他 actor private state。

Debug／Sandbox 若要顯示真值，必須使用明確的 debug projection，不得透過一般 UI model
的 nullable fields 洩漏。

## 12. Rollback

rollback 是 actor-scoped composition switch，不建立 global behavior-mode enum。

共同規則：

- 可以在同一個 legacy delegate 上切換 legacy／candidate path；
- 不重建 Trader、Account、Portfolio、OrderBook；
- 不 reset holdings、不補 transaction、不修 price；
- rollback 後仍須通過 identity、account、market、settlement、determinism regression。

Kevin 的三模式、Black Shark 的 LEGACY／CANDIDATE，以及 Yongsheng 的
LEGACY／CANDIDATE 都是 family／actor-specific vocabulary；
common contract 不強制所有 actor 擁有相同模式數量。

## 13. Minimal diagnostics contract

目前不要求 generic observer implementation。若未來抽取，最小 common event 只有：

1. decision evaluated；
2. proposal result；
3. intent submitted／execution result；
4. settlement observed。

Kevin pause interval、Black Shark stale cancellation、family cadence、source RNG detail
與 actor-specific risk fields 必須留在 extension diagnostics，不得成為 common required
fields，也不得進 Career UI。

## 14. Explicit non-goals

本契約不證明或不包含：

- universal `AgentCadencePolicy`；
- universal `RiskRecoveryPolicy`；
- universal BUILD／REDUCE／EXIT／PROVIDE_LIQUIDITY Goal taxonomy；
- speculative `TacticalAction` action expansion；
- generic observer implementation；
- MainForce phase machine、Market Maker bilateral quote、cancel/replace、QuotePlan；
- Belief、Memory、Relationship、Career persistence、NPC/player attention；
- global default migration；
- Phase2C。

## 15. Change-control requirements

任何後續 actor 若要依賴本契約，至少需要：

- fixed-seed decision／order／settlement evidence；
- own-only context／open-order projection evidence；
- no extra RNG draw；
- OrderBook／AccountLedger／price／settled progress invariants；
- actor-scoped rollback；
- Career private-state boundary regression；
- 明確列出哪些欄位仍是 actor／family extension；
- 不以本契約自動啟用 startup/global default。

## 16. Evidence references

- `docs/architecture/kevin-v1-behavior-contract.md`
- `docs/architecture/black-shark-v1-behavior-contract.md`
- `docs/architecture/generalized-named-agent-runtime-plan.md`
- `docs/implementation/phase-2b4b-generic-runtime-kevin-parity-report.md`
- `docs/implementation/phase-2b4c-b-black-shark-runtime-parity-report.md`
- `docs/implementation/phase-2b4c-c-black-shark-long-run-activation-report.md`
- `docs/architecture/yongsheng-institutional-reuse-matrix.md`
- `docs/architecture/yongsheng-v1-behavior-contract.md`
- `docs/implementation/phase-2b4g-yongsheng-institutional-reuse-report.md`
- `docs/architecture/phase-2b-closure-contract.md`
- `StockMainAction/src/main/java/StockMainAction/model/agent/NamedAgentRuntime.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/AgentRuntimeContext.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/ExecutionProposal.java`
- `StockMainAction/src/main/java/StockMainAction/model/strategy/OrderIntent.java`
