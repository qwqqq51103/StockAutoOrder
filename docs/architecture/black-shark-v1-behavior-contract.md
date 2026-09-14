# Black Shark Capital V1 Behavior Contract

狀態：**ACCEPT_V1（candidate profile accepted，startup default 仍為 LEGACY）**

本契約記錄 Phase 2B.4C-C 通過正式 parity gate 後，`actor.black_shark_capital` 的 V1 candidate 行為邊界。它不是把 candidate 設為全域預設，也不是新增另一套市場、帳務或撮合真相。

## 1. Actor 與 legacy identity

- stable named identity：`actor.black_shark_capital`。
- display identity：`外資 1`。
- legacy event lookup：`FOREIGN_1`／`MarketEventDefinition.Role.FOREIGN`。
- runtime delegate：既有 `InstitutionalTraderAI.Type.FOREIGN` 第一個 actor。
- Trader、`UserAccount`、`AccountLedger`、`OrderBook` 與 portfolio 均為既有 instance；candidate 不建立第二個 delegate、帳戶、持倉或委託簿。

## 2. Runtime flow

```text
StockMarketModel institutional tick
  -> actor.black_shark_capital route
  -> BlackSharkRuntime
  -> NamedAgentRuntime.prepareInstitutional
  -> InstitutionalLegacyCadenceAdapter
  -> InstitutionalDecisionSource
  -> BlackSharkTacticalPolicyAdapter
  -> BlackSharkGoalPolicyAdapter (temporary BUILD/REDUCE)
  -> BlackSharkRiskPolicyAdapter
  -> InstitutionalExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing Trader gateway / StrategyPipeline
  -> OrderBook
  -> existing AccountLedger settlement
```

`StockMarketModel` 仍在同一 tick 交由 `OrderBook.processOrders` 撮合；candidate 不直接撮合、不直接寫入帳戶、不直接改變價格。

## 3. Goal、tactical 與 risk mapping

- `InstitutionalDecisionSource` 是 side-effect-free 的 legacy decision extraction，沿用 actor-owned `Random` 與原 draw order。
- `BlackSharkTacticalPolicyAdapter` 將實際 institutional decision 正規化為 `TacticalAssessment`。
- `BUY` 暫時映射為 `BUILD_POSITION`；`SELL` 暫時映射為 `REDUCE_POSITION`；`HOLD` 不建立可執行 Goal。
- 目前不新增 `EXIT`、`FORCED_EXIT`、`PANIC_SELL` 或其他 GoalType。
- `BlackSharkRiskPolicyAdapter` 只承接 invalid quote、cash／stock／resource feasibility；它不套用 Kevin 的 `RiskRecoveryPolicy`、PAUSED recovery、stable-tick resume 或 max-pause fallback。
- Goal progress 只由 settlement 後的既有 account settled holdings 評估。

這個 Goal bridge 是 V1 compatibility boundary，不代表正式 institutional mandate、target exposure、participation budget 或 future belief/memory model。

## 4. Cadence 與 stale cancellation

Black Shark V1 保留 actor-scoped legacy cadence：

- FOREIGN base cooldown：11 ticks。
- no-op／action gate rejection cooldown：原有 half-cooldown semantics。
- event activity 會依既有 source 規則調整 cooldown。
- stale cancellation random gate 與 price-distance threshold 維持 legacy 行為。
- candidate 與 legacy 的 cadence gate、cooldown sequence、撤單 eligibility／result 在 Phase 2B.4C-C 正式 seed matrix 與 5000-tick soak 完全一致。

V1 不宣告 generic `AgentCadencePolicy` 已完成；其他 institutional actor 仍維持 legacy route。

## 5. Execution 與 settlement ownership

- `ExecutionProposal` 只負責表達候選 proposal；實際交易仍須轉成既有 `OrderIntent`。
- `StrategyPipeline`、`OrderBook` 與 `AccountLedger` 是唯一 execution／matching／accounting path。
- accepted、rejected、partial fill、full fill、remaining open order、cancel 與 frozen resource 都由既有 gateway／OrderBook／ledger 決定。
- 價格只能由實際成交結果改變。
- transaction journal 與 named transaction attribution 使用既有成交紀錄，不由 candidate 另建交易真相。

## 6. RNG 與 deterministic replay

- actor creation order、child seed order、stale-cancel gate、score noise、action gate、quantity ratio 與 market／limit draw order 不變。
- validation diagnostics 是 read-only，不消耗 random draw，也不回饋 runtime decision。
- UUID、wall-clock timestamp 與 process-global order id 不屬於 deterministic behavior fingerprint；validation 使用 stable canonical order key。

## 7. Information boundary

Career／正式 UI 不顯示 private Goal、TacticalAssessment、RiskAssessment、未送出 OrderIntent、random draw detail 或 future decision。Phase 2B.4C-C 的 actor trace 是 package-local validation evidence，不能成為正式 UI projection。

## 8. Rollback 與啟用策略

- Black Shark mode：`LEGACY` 或 `CANDIDATE`，actor-scoped。
- startup default：`LEGACY`。
- Global default：`LEGACY`。
- rollback 只切回既有 `InstitutionalTraderAI.makeDecision()`；不重建 actor、account、portfolio、OrderBook，不 reset holdings，不補造 transaction，不修寫 price。
- Kevin 的 Legacy／Phase2B compatibility／Phase2B.2 goal-aware 三模式不受 Black Shark switch 影響。

## 9. Acceptance evidence

- Formal seeds `42`、`1001`、`20260911`、`987654` 各 1500 ticks：legacy／candidate decision、cadence、RNG、cancellation、OrderIntent、transaction、account、market parity PASS。
- Seed `987654` 5000 ticks：full parity PASS。
- Seed `42` candidate A／B：deterministic replay PASS。
- Seed `987654` candidate 10000 ticks：stability checkpoint PASS；這不是 10000-tick pair activation requirement。
- 詳細 fingerprint、metrics、test evidence 與 residual risks 見 `docs/implementation/phase-2b4c-c-black-shark-long-run-activation-report.md`。

## 10. Explicit non-goals

本契約不啟動 Phase2B.4D、Phase2C、其他 named actor、Belief、Memory、Relationship、generic cadence implementation、institutional gameplay tuning 或 startup default migration。
