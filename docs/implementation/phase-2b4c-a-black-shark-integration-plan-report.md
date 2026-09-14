# Phase2B.4C-A — Black Shark Cross-family Integration Plan Report

## 報告定位

本報告記錄 Phase2B.4C-A 的 planning／architecture evidence。它不是 Black Shark implementation report：本階段沒有修改 production Java、沒有接入 Black Shark runtime、沒有改變既有 institution 行為，也沒有開始 Phase2C。

## 1. Phase Status

**PASS（planning scope）**。

已完成 Black Shark cross-family current-state analysis、integration contract、adapter boundary、rollback plan、test plan 與 implementation sequence。Phase2B.4C-A 的 PASS 只表示規劃交付物完成，不表示 Black Shark 已整合或已啟用。

## 2. Ready / Not Ready

- Phase2B.4C-B controlled implementation planning：**READY**。
- Black Shark production runtime activation：**NOT READY／NOT STARTED**。
- Formal Black Shark long-run activation gate：**NOT STARTED**。

Ready 的前提是 B 階段先通過 decision extraction、RNG parity、OrderBook／AccountLedger invariants 與 actor-scoped rollback；不得直接以目前 side-effectful `makeDecision()` 接到 generic policy。

## 3. Identity

- stable id：`actor.black_shark_capital`
- display：`Black Shark Capital`
- legacy delegate：`InstitutionalTraderAI.Type.FOREIGN` ordinal 1，即 `FOREIGN_1`
- instance policy：重用既有 `InstitutionalTraderAI` instance
- account policy：重用既有 `UserAccount`／`AccountLedger`
- portfolio policy：重用既有 settled／frozen holdings

沒有新增第二個 Trader、Account 或 Portfolio。stable id 與 legacy event key 必須同時存在；事件 parity 仍使用 `FOREIGN_1` 的 display identity。

## 4. Legacy Runtime Flow

目前 flow 是：

`StockMarketModel.runSimulationTick` → `InstitutionalTraderAI.makeDecision` → stale-order cancellation／public market and event read → local score/action chance/resource checks → `OrderIntent` → `Trader.executeIntent` → `StrategyPipeline` → `OrderBook` → `OrderBook.processOrders` → `AccountLedger` settlement。

Institutional actor 不是直接繞過 OrderBook；真正的問題是 decision、risk、sizing、cadence、maintenance 都集中在 `makeDecision()`，且 cancellation／intent side effects 發生在 tactical source 內。

## 5. Generic Runtime Fit

Generic runtime 的 identity、market/account snapshot、Goal、Tactical、Risk、ExecutionProposal 與 existing execution gateway 可承接 Black Shark，但不是直接 plug-in：

- `AgentRuntimeContext` 的基本 identity／market／account／event／tick 可重用；open-order detail 需要 extension。
- `ExecutionContext` 目前帶 `BotPersonality`、`RetailBotConfig`、`aggressiveOpportunity`，判定為 `WITH_ADAPTER`，不可填入假 retail 值。
- `NamedAgentRuntime` 可作 orchestration owner，但需 institutional input factory 與 actor-specific policies。
- `ExecutionProposal`／`OrderIntent` contract 可重用；第一版每輪最多一個 institutional intent。

## 6. Goal Fit

判定：**TEMPORARY**。

既有 `BUILD_POSITION`／`REDUCE_POSITION` 可暫時表達 Foreign 的增持／減持方向，但不能完整表達 target exposure、participation、flow budget、rebalance band 或 institutional mandate。第一版不新增 GoalType，也不因單一 tactical signal 建立新 Goal。

cap edge（bullish candidate 但已達 max position 時 legacy 轉入 sell／no-inventory branch）必須由 characterization／parity tests 固定；不能在 adapter 中靜默修正。

## 7. Tactical Fit

判定：**ADAPTER**。

目前 `TacticalAssessment` 可承接方向、confidence、order type、quantity ratio、price offset 與 reason，但 `InstitutionalTraderAI.makeDecision()` 不是 side-effect-free source。B 階段必須先建立 `InstitutionalDecision`／decision source extraction，再由 `BlackSharkTacticalPolicyAdapter` 映射。

`BotDecision` 只留給 Kevin compatibility／legacy retail adapter；不把 institutional candidate 偽裝成新的 canonical `BotDecision`。

## 8. Risk Fit

判定：**ADAPTER**。

既有 risk／feasibility 包含 max position、cash／inventory、quantity cap、price validity、event activity、quote availability 與既有 AccountRiskPolicy。Black Shark 目前沒有 Kevin 的 risk pause／stable recovery／max-pause fallback。因此 B 階段採 `BlackSharkRiskPolicyAdapter`，不直接重用 `RiskRecoveryPolicy`，也不新增 auto-resume、reverse Goal 或 emergency Goal。

## 9. Cadence Fit

判定：**NOT_YET generic**。

FOREIGN 的 legacy base cooldown 是 11；no-op、resource、activity、attempt、stale cancellation 各有既有分支，且 cancellation 有自己的 random gate。這些語意尚未被證明與 Kevin cadence 共用。B 階段先採 `InstitutionalLegacyCadenceAdapter`，維持 cooldown 11 及既有 draw order；不使用 Kevin frozen V2 的 2/3/3。

## 10. Execution Fit

判定：**REUSE existing contract + actor adapter**。

`OrderIntent` 已足以表達 institutional 的 MARKET／LIMIT、side、quantity、limit price、reason；現有 `Trader.executeIntent`、`StrategyPipeline`、`IntentExecutor` 與 OrderBook 可重用。`ExecutionUrgency`／`ExecutionStyle` 不會為了顯示而加入 Black Shark；只有測試證明其能改變實際 market／limit、price offset、timing 或 maintenance semantics 時才建立 actor mapping。

## 11. Open-order Fit

判定：**EXTENSION_REQUIRED**。

現有 generic `OpenOrderSummary` 只有 count／pending buy／pending sell，不足以重現 institutional stale cancellation 的 order id、side、type、price、remaining、age、status。B 階段需要從同一 `OrderBook` 建立 read-only owned-order snapshot；不新增 second order ledger，也不允許看到其他 actor 的 private order details。

## 12. RNG

判定：**CLEAR／WRAP**。

model 以固定 seed 建立 per-actor child `Random`，institutional actor 自己擁有並消耗 RNG，event engine 使用獨立 seed。B 階段必須保留 actor creation order、child seed consumption、score noise、ratio、market／limit、cancellation gate 的 conditional draw order，且 diagnostics 不可增加 draw。event lookup 必須繼續以 `FOREIGN_1` display identity 保持 parity。

## 13. StockMarketModel Coupling

目前 coupling：**HIGH**。

`StockMarketModel` 直接建立／持有 institutional list、逐 tick 呼叫 `makeDecision()`、刷新事件訂單並在後續執行 matching；actor 又持有 model、book、stock。這是明確的 integration risk，但不是 planning blocker。B 階段採 actor-scoped strangler route，先把 candidate wiring 限定在 Black Shark，不重寫全部 institutional loop。

## 14. Diagnostics

判定：**DEFER generic observer**。

B 階段可先提供 Black Shark／institutional-specific read-only trace：decision source、Goal、risk、cadence、intent、cancellation、submission、fill、settled progress、RNG checkpoint。它不進 Career UI、不驅動 decision、不改變 RNG。只有第二個 family 也證明欄位共用後，才評估抽 `AgentRuntimeObserver`。

## 15. Blockers

Phase2B.4C-A planning blocker：**NONE**。

進入 B implementation 前的 hard stop gates（不是本階段 blocker）：

- 無法在不新增 random draw 的前提抽出 decision source；
- candidate 無法保留 FOREIGN_1 event identity；
- candidate 需要第二個 account／portfolio／matching engine；
- open-order projection 無法保持 owned-only read-only；
- candidate／legacy rollback 無法以 actor-scoped flag 完成；
- fixed-seed decision／order／fill／settlement parity 無法建立。

## 16. Non-blocking Gaps

- 現有 `makeDecision()` 仍是 side-effectful monolith。
- `ExecutionContext` 仍帶 Retail-specific 欄位。
- temporary Goal 尚未表達 target exposure／flow budget。
- institutional risk 沒有正式 recovery／max-pause model，且第一版不應自行補上。
- generic cadence 尚未跨 family 證明。
- open-order summary 缺少 exact stale cancellation 所需的 order detail。
- `StockMarketModel` 與 institutional actor coupling 高。
- Generic diagnostics observer 暫不抽取。
- Black Shark characterization fixtures 尚未建立；本階段只定義其必要性。

## 17. Proposed Adapters

建議 B 階段的 candidate adapters：

1. `InstitutionalDecision`／`InstitutionalDecisionSource`：plan-only decision extraction seam。
2. `BlackSharkGoalPolicyAdapter`：temporary BUILD／REDUCE bridge，settled-only progress。
3. `BlackSharkTacticalPolicyAdapter`：decision → `TacticalAssessment`。
4. `BlackSharkRiskPolicyAdapter`：profile/resource/quote checks → `RiskAssessment`。
5. `InstitutionalLegacyCadenceAdapter`：FOREIGN cooldown、cancellation gate、no-op／attempt semantics。
6. `InstitutionalOpenOrderSnapshot`／`OwnedOrderObservationAdapter`：OrderBook read-only owner-scoped projection。
7. `InstitutionalExecutionStrategy` 或 `BlackSharkExecutionAdapter`：Goal/Tactical/Risk → existing OrderIntent。
8. `BlackSharkRuntimeObserver`：actor-scoped diagnostics；generic observer deferred。
9. `BlackSharkCoordinator`：只有在保留 model call shape 與 route／post-settlement coordination 必要時才建立。

不建議現在新增 `BlackSharkAgentProfile`；FOREIGN 的現有 Type profile 已是配置來源，先做 read-only projection，避免 duplicate constants。

## 18. Test Plan

B implementation 的 test contract：

- FOREIGN_1 fixed-seed characterization；
- plan-only source 無 account／OrderBook side effect；
- TacticalAssessment direction／confidence／quantity／order type mapping；
- Goal WAIT／HOLD matrix與 cap edge；
- institutional risk，不套 Kevin recovery；
- FOREIGN cooldown 11、half cooldown、activity、cancellation gate、rejection branch；
- owned-order snapshot 與 stale cancellation；
- OrderIntent → existing StrategyPipeline → OrderBook integration；
- AccountLedger、frozen resource、partial fill、transaction attribution、price invariants；
- candidate vs legacy fixed-seed parity；
- Black Shark rollback；
- Career information boundary。

本階段已做的是既有完整 Maven regression；沒有開始 Black Shark activation campaign。

## 19. Rollback

Rollback 判定：**YES**。

未來採 Black Shark actor-scoped mode：`LEGACY`（default）與 opt-in `CANDIDATE`。candidate 失敗時切回同一 `InstitutionalTraderAI` delegate 的 legacy `makeDecision()`；不重建 account、不補造 fill、不清空持股、不改寫 price。Kevin 三種既有 rollback mode 與其他 actors 不受影響。

## 20. Implementation Sequence

1. 建立 characterization 與 actor flag。
2. 抽 `InstitutionalDecisionSource`，保留 legacy method。
3. 建 public market/account/open-order input factory。
4. 建 owned-order snapshot。
5. 建 tactical／goal／risk adapters。
6. 建 institutional cadence adapter。
7. 建 execution adapter，重用 OrderIntent／gateway。
8. 僅接 Black Shark 的 StockMarketModel route。
9. 加 actor-scoped diagnostics。
10. 依 unit → contract → integration → parity → rollback 順序驗證。

在第 10 步所有 gates 通過以前，不得把 Global default 改為 candidate，也不得開始 Phase2C。

## 21. Maven

本階段執行：

```text
mvn -q test
```

結果：**PASS**；Tests run `352`，Failures `0`，Errors `0`，Skipped `2`；process exit code `0`。

這是目前既有專案 regression baseline，不是 Black Shark implementation test，因為本階段沒有 production Java change。

## 22. Global Default

**LEGACY**。

Black Shark 尚未接入；其他 Retail、institutional actors 與 Kevin 的 existing three-mode compatibility 維持原狀。Phase2B.4C-A 不改 global default。

## 23. Kevin Status

**KEVIN V1 FROZEN**。

Kevin frozen V2、既有 Legacy／Phase2B compatibility／Phase2B.2 goal-aware rollback modes、WAIT／HOLD、bounded risk semantics 不在本階段調整。Black Shark planning 不會回寫 Kevin policy。

## 24. Phase2C

**NOT STARTED**。

本階段沒有開始林國雄、老王、永盛投資、Alpha Trading，也沒有開始 Belief、Memory、Relationship 或其他 Phase2C 內容。

## 補充：本階段文件與 diff summary

- 新增：`docs/architecture/black-shark-cross-family-integration-plan.md`
- 新增：`docs/implementation/phase-2b4c-a-black-shark-integration-plan-report.md`
- 修改：`docs/architecture/migration-plan.md`，只新增 Phase2B.4C-A 的 `PLANNED` 狀態與文件連結。
- 未修改：任何 `src/main/java`、`src/test/java`、OrderBook、AccountLedger、InstitutionalTraderAI、StockMarketModel production implementation。
- 未新增：Trader、Account、Portfolio、matching engine、accounting truth、Random draw 或正式 UI private-state projection。

