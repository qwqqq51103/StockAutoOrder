# Yongsheng Institutional V1 Behavior Contract

狀態：**ACCEPT_V1 profile；startup default 仍為 LEGACY**

適用 actor：`actor.yongsheng_investment`，legacy binding `INVESTMENT_TRUST_1`／`投信 1`。
本契約是 Phase 2B.4G 的 frozen actor contract，不是 Phase2C、Belief、Memory、Relationship
或全法人 migration 的規格。

## 1. Identity and ownership

- stable identity 固定為 `actor.yongsheng_investment`。
- legacy delegate 必須是第一個 `InstitutionalTraderAI.Type.INVESTMENT_TRUST`。
- display name 目前為 `投信 1`；display name 不是 canonical identity。
- runtime 不擁有帳戶、Portfolio、OrderBook、價格或成交真相。
- 不新增第二個 Trader、Account、Portfolio、transaction journal 或 matching engine。

## 2. Runtime flow

```text
StockMarketModel
  -> actor.yongsheng_investment route
  -> InstitutionalRuntime
  -> InstitutionalTacticalPolicyAdapter
  -> InstitutionalGoalPolicyAdapter
  -> InstitutionalRiskPolicyAdapter
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing InstitutionalTraderAI gateway
  -> OrderBook
  -> AccountLedger / UserAccount settlement
```

`InstitutionalDecisionSource` 是 side-effect-free source；`InstitutionalLegacyCadenceAdapter`
負責既有 cooldown／stale maintenance；`InstitutionalRuntimeSupport` 只記錄 validation
evidence。source、strategy、runtime 都不能直接改 price、cash、shares 或 committed fill。

## 3. Goal and tactical contract

- BUY 只能映射到 `BUILD_POSITION`。
- SELL 只能映射到 `REDUCE_POSITION`，target 不超過 settled total stocks。
- HOLD 不建立 Goal。
- Goal progress 只讀取 settlement 後 `AccountSnapshot.totalStocks()`。
- 不新增 EXIT、FORCED_EXIT、PANIC_SELL 或其他 GoalType。
- 不因單一 tactical signal 取代既有 active Goal。

Tactical source 透過 `InstitutionalDecision → TacticalAssessment` adapter 正規化：

| Institutional source | TacticalAssessment |
|---|---|
| BUY + actionable | BULLISH + BUY |
| SELL + actionable | BEARISH + SELL |
| HOLD / non-actionable | NEUTRAL + HOLD |
| source confidence | bounded confidence |
| source order type／quantity ratio／offset | tactical execution metadata |

## 4. WAIT / HOLD / ALLOWED

| Disposition | Yongsheng semantics | Intent |
|---|---|---|
| `HOLD` | no actionable tactical proposal、低信心、invalid market、resource infeasible、zero quantity 或 no-op | 0 |
| `WAIT` | Goal 仍有效，tactical assessment 有意義，但方向與 Goal 不相容 | 0 |
| `ALLOWED` | tactical、Goal、risk 與 institutional quote/account feasibility 相容 | 1 個合法 `OrderIntent` |

因此 BUILD_POSITION + normal BEARISH 會 `WAIT`；REDUCE_POSITION + normal BULLISH 會
`WAIT`。這不是把 `GoalDirectionCompatibility` 的字串改名，而是由
`InstitutionalExecutionStrategy` 組合 Goal、TacticalAssessment 與 RiskAssessment 後產生。

## 5. Execution semantics

- market／limit order type、quantity、normalized price 與 ±tick offset 由既有
  `InstitutionalDecision` 和 institutional strategy 直接影響 `OrderIntent`。
- `ExecutionUrgency`／`ExecutionStyle` 沒有新增成只供顯示的 Yongsheng enum；既有
  `ExecutionProposal` metadata 仍遵守 family-neutral compatibility contract，但本 actor
  的真正 execution semantics 是 order type、price、quantity、timing gate 與 existing
  gateway 的資源／流動性結果。
- source 每 model tick 至多評估一次；cadence gate、stale cancellation 與 source draw
  order 必須與 legacy parity。

## 6. Risk semantics and fallback

Yongsheng 採 Institutional resource／quote feasibility risk，不採 Kevin 的
`RiskRecoveryPolicy`、PAUSED hysteresis、stable ticks 或 max-pause fallback：

- invalid market、資金不足、可用持股不足或 invalid order price → `HOLD`；
- 不自動 resume、反轉 BUILD 成 REDUCE、建立 EXIT 或新增 Goal；
- bounded defensive maintenance 僅限既有 stale-order cancellation，且必須透過 OrderBook；
- 沒有 Institutional canonical pause interval；risk evidence 保留在 package-local runtime
  diagnostics，不進正式 UI。

## 7. Determinism, rollback and visibility

- actor-owned RNG、child seed order、conditional draw order 與 legacy route 保持不變。
- mode：`LEGACY`／`CANDIDATE`；startup 與 global default 都是 `LEGACY`。
- rollback 只切回同一 `InstitutionalTraderAI.makeDecision()`，不重建 actor/account/orderbook，
  不 reset holdings、不補交易、不修 price。
- Career／正式 UI 不可取得 Goal、TacticalAssessment、RiskAssessment、未送出 OrderIntent、
  cadence deadline、random draw detail 或其他 actor private state。

## 8. Evidence and freeze boundary

- formal 4×1500、5000 parity、10000 stability、seed42 replay、characterization、rollback、
  information boundary 與 shared regression 全部 PASS。
- contract 不涵蓋 dealer、林國雄、Alpha Trading、其他投信 actor 的 activation。
- 不啟動 Phase2C；Belief、Memory、Relationship、Career persistence 仍是後續 scope。
