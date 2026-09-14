# Phase2B.4C-B — Black Shark Runtime Parity Implementation Report

## 1. Executive Result

Phase2B.4C-B implementation correctness：PASS（以本報告所列的 compile、full Maven test、targeted tests、controlled parity 與 invariant checks 為準）。

本階段已把既有 FOREIGN_1 institutional actor 接入 actor-scoped Black Shark candidate runtime，但未改變預設行為：

- stable id 是 actor.black_shark_capital。
- legacy delegate 仍是既有 InstitutionalTraderAI.Type.FOREIGN ordinal 1，也就是 FOREIGN_1。
- Black Shark default 是 LEGACY。
- Global default 是 LEGACY。
- Kevin V1 維持 FROZEN。
- Black Shark activation gate 尚未開始。
- Phase2C 維持 NOT_STARTED。

Option 2 的 institutional 版本已真正落地為：

Goal + TacticalAssessment + RiskAssessment
→ InstitutionalExecutionStrategy
→ ExecutionProposal
→ OrderIntent
→ 既有 Trader／StrategyPipeline／OrderBook／AccountLedger path。

本階段沒有新增第二個 Trader、Account、Portfolio、matching engine 或 accounting truth，也沒有開始 Phase2B.3 或 Phase2C 的新 validation／gameplay work。

## 2. Scope

### In scope

- 抽出 side-effect-free institutional decision source 與 immutable InstitutionalDecision。
- 以 BlackSharkTacticalPolicyAdapter 將 institutional decision 正規化為 TacticalAssessment。
- 以 BlackSharkGoalPolicyAdapter 建立 temporary BUILD_POSITION／REDUCE_POSITION mapping。
- 以 BlackSharkRiskPolicyAdapter 表達 institutional resource、position、quantity、quote validity。
- 以 InstitutionalLegacyCadenceAdapter 保留 FOREIGN legacy cooldown、stale cancellation gate 與 no-op semantics。
- 以 InstitutionalOpenOrderSnapshot 建立 owned-only 的 OrderBook read projection。
- 以 InstitutionalExecutionStrategy 組合 Goal、Tactical、Risk 並只產既有 OrderIntent。
- 以 BlackSharkRuntime 與 NamedAgentRuntime institutional overload 完成 candidate route。
- 以 StockMarketModel 對 actor.black_shark_capital 建立 actor-scoped LEGACY／CANDIDATE switch。
- 建立 actor-scoped diagnostics 與 canonical decision／execution／settlement observation。
- 建立 unit、integration、fixed-seed characterization、parity、rollback 與 invariant regression。

### Out of scope

- Black Shark 正式 activation、4×1500、5000、10000 long-run campaign。
- Kevin V1 tuning、Phase2B.3 新 gate、Phase2C。
- 林國雄、老王、永盛投資、Alpha Trading、其他 named actor。
- Belief、Memory、Relationship、new GoalType、EXIT／FORCED_EXIT／PANIC_SELL。
- Global AgentCadencePolicy、generic observer 的抽象化。
- OrderBook、AccountLedger、UserAccount 的重寫。
- 正式 Career UI 顯示 Goal、Tactical、Risk、未送出 intent 或 runtime diagnostics。

## 3. Pre-change Baseline

Implementation 開始前先記錄 dirty worktree，既有變更沒有被 revert、reset、清理或覆蓋。

- Phase plan 所列歷史 baseline 是 352 tests、0 failures、0 errors、2 skipped。
- 本次實際在 implementation 前捕獲的專案 baseline 是 363 tests、0 failures、0 errors、2 skipped；差異來自工作樹中先前已存在的 Phase2B／Phase2B.4B tests，並非本階段重新定義 baseline。
- Implementation 前的 git diff --check 通過；Git 僅對既有 LF／CRLF 變更發出 line-ending warning，沒有 whitespace error。
- Implementation 前已完成 InstitutionalTraderCharacterizationTest：fixed seed 20260912L、fixed UTC clock、160 ticks，驗證 public account/order/transaction fingerprint 與 deterministic rerun。

本報告的 git diff summary 需以目前工作樹為準解讀：工作樹同時包含先前 Phase2B／Phase2B.4B／PDCC 等未提交變更；本階段保留它們，新增與追加 Black Shark 實作和本報告，不把整個 dirty diff 誤稱為單一 phase 的新改動。

## 4. Legacy Institutional Runtime

既有 FOREIGN runtime 的責任順序是：

1. cooldown decrement／gate。
2. stale own orders 的 random gate 與 price-distance cancellation。
3. event effect 讀取。
4. price、SMA、trend、candle、event bias 與 actor Random score。
5. action chance／no-op gate。
6. position cap、available inventory、cash ratio、quantity cap。
7. best bid／ask、market／limit random choice、tick normalization。
8. OrderIntent 建立。
9. Trader.executeIntent、StrategyPipeline 與 OrderBook submission。
10. OrderBook.processOrders 後由 AccountLedger 完成 settlement。
11. status 與 cooldown commit。

原有 InstitutionalTraderAI.makeDecision() 保留為 legacy entry point。Decision extraction 只把第 3 至第 8 步的 plan calculation 拆出；legacy method 仍使用同一 actor、同一 OrderBook、同一 UserAccount 與同一 Trader gateway。

## 5. Decision Extraction

新增 InstitutionalDecisionSource.assess(Input)。

它是 domain-side-effect-free 的 plan-only source：不呼叫 submit、cancel、processOrders、settle，不寫 account、OrderBook、price、status 或 Goal。它仍然使用原 actor-owned Random，因為保留 Random draw 是 parity 必要條件；這個受控的 RNG consumption 不等同於新增 domain side effect。

保留的 decision sequence 包含：

- invalid market／asset guard。
- active event activity／volume suppression。
- trend、mean reversion、candle、event bias 與 noise score。
- action chance 與 low-score no-op。
- max position、available stock、cash ratio、quantity 與 max quantity cap。
- market／limit choice、best quote、tick offset、price normalization。
- event activity 對 cooldown 的既有調整。

InstitutionalDecision 額外記錄 randomDrawCount、cooldownTicks、cooldownCommit、eventSuppressed、reason 與 status，供 parity trace 使用；這些欄位沒有新增 random draw。

## 6. InstitutionalDecision

InstitutionalDecision 是 immutable record，不擁有帳戶、訂單、成交或價格真相。主要欄位為：

- scoredDirection、action、actionable。
- score、actionChance、confidence。
- cashRatio、eventActivity、eventVolumeMultiplier、eventAggression。
- quantity、quantityRatio、OrderType、price、priceOffsetTicks。
- reason、status。
- cooldownTicks、cooldownCommit、eventSuppressed、randomDrawCount。

BUY／SELL／HOLD 是 plan snapshot 的 action；只有 actionable 且 quantity 大於零時才可建立 OrderIntent。MARKET 不攜帶 limit price，LIMIT 必須攜帶正價格。HOLD 不會被轉成 fake BUY／SELL。

## 7. BlackSharkGoalPolicyAdapter

Goal adapter 只接受同一輪 tactical assessment 產生的 actionable institutional decision：

- BUY → temporary BUILD_POSITION。
- SELL 且有 settled stocks → temporary REDUCE_POSITION。
- SELL 但沒有可用 settled stocks → 沒有 Goal proposal。
- HOLD、no-op、低信心、不可執行 → 沒有 Goal proposal。

它不新增 EXIT、FORCED_EXIT、PANIC_SELL 或其他 GoalType，也不因單一 tactical signal 建立第二個 Goal。target delta 只沿用當輪 decision quantity 的 temporary mapping；它不是正式 institutional mandate。

Goal progress 使用既有 GoalProgressEvaluator 與 AccountSnapshot 的 settled total stocks。pending／frozen order 不被當成已完成 progress。

## 8. BlackSharkTacticalPolicyAdapter

BlackSharkTacticalPolicyAdapter 只做 InstitutionalDecision → TacticalAssessment 的 normalization：

- action BUY → TacticalBias.BULLISH。
- action SELL → TacticalBias.BEARISH。
- HOLD／no-op → NEUTRAL。
- confidence 使用 source 的 normalized confidence；actionability 與 reason／reason code 保留。
- quantity ratio、suggested cooldown 等欄位從 institutional decision 轉成 assessment metadata。

現有 TacticalAssessment 需要 BotDecision.Action enum 作為 compatibility type，因此 adapter 只使用該 enum 的 BUY／SELL／HOLD 值；它不建立 BotDecision，不呼叫 retail BotStrategy，也不把 retail personality/config 填入 institutional context。

## 9. BlackSharkRiskPolicyAdapter

Risk adapter 負責 institutional-only feasibility：

- invalid／non-finite／non-positive price 或 quote → INVALID_MARKET／INVALID_ORDER_PRICE。
- SELL 的 available stocks 不足 → POSITION_EXPOSURE／INSUFFICIENT_AVAILABLE_STOCKS。
- BUY 的 available cash 不足 → POSITION_EXPOSURE／INSUFFICIENT_AVAILABLE_FUNDS。
- 其他合法 source decision → INSTITUTIONAL_RESOURCE_OK。

它沒有重用 Kevin RiskRecoveryPolicy，沒有 3 stable ticks、240 max pause、automatic resume、BUILD→REDUCE fallback 或 panic Goal。Risk adapter 不提交、不取消、不撮合、不入帳；它只產 RiskAssessment 給 execution strategy。

## 10. Institutional Cadence

InstitutionalLegacyCadenceAdapter 保留 FOREIGN 的 legacy cadence：

- base cooldown 是 11。
- decision 入口先執行 cooldown decrement；cooldown block 時不進 source。
- stale cancellation 使用 actor-owned Random 的約 0.30 gate。
- no-op／action gate rejected 維持 half cooldown 語意。
- inventory、quantity、position limit branch 維持 base cooldown 語意。
- active event 的 activity 對 successful action cooldown 仍使用既有 adjustment。
- 沒有新增 rejected-specific backoff，也沒有套用 Kevin 2／3／3 cadence。

Cadence 不升格成 global AgentCadencePolicy。這是刻意的 family-specific compatibility boundary。

## 11. Open-order Snapshot

InstitutionalOpenOrderSnapshot 是從既有 OrderBook buy／sell lists 建立的 immutable owned-only projection。每個 OwnedOrder 保存 order id、side、type、price、original volume、remaining volume、timestamp／sequence 與 status 等執行所需資料。

Snapshot 只篩選 order.getTrader() == owner，不提供其他角色 orders，不建立第二個 open-order ledger，不改變 OrderBook status，不改變 frozen resources。

## 12. Stale Cancellation

Candidate 的 stale cancellation 仍由 InstitutionalLegacyCadenceAdapter 執行，而不是 generic runtime 自行操作 orders：

1. 先消耗與 legacy 相同的 random gate。
2. 以 actor-owned orders 為範圍。
3. 以目前 stock price 計算絕對相對距離。
4. 超過 1.2% 才呼叫既有 OrderBook.cancelOrder。
5. cancellation 後由 supplier 建立新的 market／account／open-order snapshot，再評估 source quote。

因此 candidate 的 quote selection 不會使用 stale cancellation 前的舊 top-of-book；同時 cancellation 仍透過唯一 OrderBook owner。

## 13. Execution Adapter

InstitutionalExecutionStrategy 只組合：

Goal type、TacticalAssessment、RiskAssessment、InstitutionalDecision
→ ExecutionProposal
→ existing OrderIntent。

語意為：

- compatible Goal + actionable tactical + normal risk → ALLOWED。
- BUILD_POSITION + bearish／normal → WAIT。
- REDUCE_POSITION + bullish／normal → WAIT。
- no tactical proposal、HOLD、low confidence、invalid market、resource blocked → HOLD。

ExecutionProposal 的 reason-code overload 只補足 institutional diagnostics，不把 WAIT／HOLD 退化為 GoalDirectionCompatibility 的字串替換。

ExecutionUrgency 與 ExecutionStyle 對 Black Shark 不作裝飾性 runtime control。Black Shark 不依賴它們選擇 market／limit、改 price offset、改 submission timing 或 cancellation；實際 order semantics 仍由 InstitutionalDecision 與既有 OrderIntent 決定。Kevin 既有 path 的 urgency/style contract 保留，但不跨 family 移植。

## 14. NamedAgentRuntime Wiring

NamedAgentRuntime 新增 institutional constructor／prepareInstitutional overload：

- 接受 InstitutionalRuntimeInput 或 supplier。
- 先以第一份 input 執行 actor-scoped cadence gate。
- cadence allowed 後重新取得 input，確保 stale cancellation 後的 quote 與 open-order snapshot 是新的。
- 只評估一次 TacticalAssessment。
- 由同一 assessment 建立 temporary Goal。
- 執行 institutional risk 與 InstitutionalExecutionStrategy。
- 回傳 DecisionCycle／ExecutionProposal；不在 runtime 內 submit 或 match。

BlackSharkRuntime 在 composition root 將 proposal intents 交給同一個 actor.executeIntent。執行結果只回報到 support；帳務 mutation 留在下游既有 pipeline。

## 15. StockMarketModel Wiring

StockMarketModel 的 institution tick loop 保留原來的 actor 順序與 settlement slot。只有當：

- BlackSharkRuntimeMode 是 CANDIDATE；
- runtime 綁定的 actor instance 是 institutionalInvestors 的第一個 FOREIGN；
- stable identity 是 actor.black_shark_capital；

才走 candidate route。所有其他 InstitutionalTraderAI 仍呼叫 makeDecision。

Candidate route 使用 createBlackSharkRuntimeInput 建立 public market snapshot、同一帳戶 snapshot、Role.FOREIGN event effect、owned open-order snapshot、tick provider 與 price normalizer。OrderBook.processOrders 仍只執行一次，並在結算後呼叫 BlackSharkRuntime.onAfterSettlement 做 read-only observation。

## 16. Event Identity

stable runtime id 與 legacy event identity 分離：

- runtime identity：actor.black_shark_capital。
- delegate：既有 FOREIGN_1。
- event role：MarketEventDefinition.Role.FOREIGN。
- event display key：既有 外資 1。

Candidate 沒有把 stable id 傳給 legacy event lookup，也沒有重建 event effect。這避免 event selection、event suppression、aggression 與 RNG sequence 因 identity migration 而漂移。

## 17. State Ownership

| State | 唯一 authoritative owner | Candidate 使用方式 |
|---|---|---|
| price | Stock + actual OrderBook fill | read-only MarketSnapshot |
| cash／available／frozen cash | UserAccount／AccountLedger | AccountSnapshot |
| settled／available／frozen stocks | UserAccount／AccountLedger | AccountSnapshot |
| open order status／remaining | OrderBook／Order | owned-only snapshot |
| matching | OrderBook | existing processOrders |
| transaction journal | StockMarketModel／TransactionJournal | existing addTransaction path |
| Goal lifecycle | NamedAgentRuntime | private runtime state |
| tactical／risk diagnostics | actor-scoped support | test/support only |

Candidate runtime 沒有寫入 ledger，沒有建立 mirror portfolio，也沒有把 progress 或 diagnostics 當成 market truth。

## 18. RNG Preservation

InstitutionalTraderAI 仍持有原 actor-owned Random。Decision source 保留原有 draw order：score noise、action gate、quantity ratio、market／limit gate；stale cancellation gate 仍在 source evaluation 前由 cadence adapter 消耗。

Diagnostics、Goal progress、AccountSnapshot、OpenOrderSnapshot、event trace 都不新增 Random draw。Market snapshot 的 institutional volatility 使用既有 cached analyzer value，避免 diagnostics／observation 為了顯示而額外改變 analyzer state。

BlackSharkRuntimeSupport 提供 actor-scoped canonical gate／decision／execution／account／owned-order／Goal-progress trace。Black Shark 本階段沒有 Kevin RiskRecoveryPolicy 的 risk pause interval，因此不製造假的 pause interval；若 future institutional risk maintenance 需要 interval，必須另立 institutional contract 並先做 parity review。

## 19. Goal Parity

Controlled fixed-seed parity test 建立兩個相同 seed／相同 fixed UTC clock 的 StockMarketModel：

- legacy model：Black Shark route 維持 LEGACY。
- candidate model：只切換 Black Shark actor-scoped CANDIDATE。
- 執行 120 ticks。

每一 tick 比較 stock price、transaction history size 與 FOREIGN_1 account snapshot；結尾比較 market inventory。結果全部一致，candidate diagnostics 的 sourceEvaluations 大於零。

這是 implementation correctness 的 controlled slice，不是正式 activation campaign，也不代表已完成 Phase2B.4C-C 的 long-run gate。

## 20. Tactical Parity

InstitutionalTraderCharacterizationTest 先固定 legacy source 的 action、quantity、OrderType、price／price offset、status、cooldown 與 public state fingerprint。BlackSharkTacticalPolicyAdapterTest 再驗證：

- BUY／SELL／HOLD mapping。
- no-op／event suppression mapping。
- confidence 與 actionability 保持語意。
- adapter 不建立 BotDecision。

Controlled parity 沒有觀察到 tactical source 造成 price、transaction count 或 account divergence。

## 21. Risk Parity

Risk adapter 只把既有 source 的 resource／quote bounds 正規化成 RiskAssessment。正常 source quantity 是由 legacy cash／inventory／position cap 算出的，candidate 不另加 Kevin recovery、stable tick 或 max-pause。資源不足與 invalid quote 會產 HOLD，而不會直接修改 account 或創建 fallback Goal。

風險殘留是：若未來 institutional source quantity 或 OrderBook slippage contract 改變，resource rejection 的 side effect parity 仍需在 Phase2B.4C-C 加入更完整的 rejection／partial-fill matrix。

## 22. Cadence Parity

InstitutionalLegacyCadenceAdapterTest 驗證：

- FOREIGN base cooldown 11。
- cooldown block 不進 source。
- stale cancellation gate 使用 legacy threshold。
- half cooldown 與 full cooldown commit。
- 不引入 Kevin cadence。

160-tick characterization 與 120-tick candidate parity 均未顯示 actor cadence 造成 divergence。

## 23. Cancellation Parity

InstitutionalOpenOrderSnapshotTest 驗證 owned-only filtering、remaining volume 與 immutable projection。InstitutionalLegacyCadenceAdapter 仍以 30% gate 與 1.2% distance rule 呼叫既有 cancelOrder；其他 actor orders 不會被 candidate 選入。

完整多種 partial-fill／stale／cancel timing 的長跑 matrix 尚未作為本階段 activation gate；正式 validation 留給 Phase2B.4C-C。

## 24. OrderIntent Parity

Candidate 只由 InstitutionalDecision 建立既有：

- OrderIntent.market(OrderSide, quantity, reason)。
- OrderIntent.limit(OrderSide, quantity, normalizedPrice, reason)。

Order type、side、quantity、limit price、reason 的來源仍是 legacy source。InstitutionalExecutionStrategy 不自行生成第二種 order contract，不直接碰 OrderBook。

## 25. Transaction Parity

Candidate order submission 仍經 actor 的 Trader.executeIntent、StrategyPipeline 與 IntentExecutor。Transaction 只有在既有 OrderBook fill path 產生；candidate 不手動建立成交、不修改 price、不繞過 journal。

Controlled parity 比較 transaction history size；InstitutionalTraderCharacterizationTest 比較 public transaction fingerprint。完整跨多種 partial fill 與 rejection attribution 的 activation matrix 仍是後續風險。

## 26. Account/Settlement Parity

Account/Settlement invariants：

- same InstitutionalTraderAI instance。
- same UserAccount。
- same OrderBook。
- same AccountLedger writable path。
- cash／stocks／frozen resources 只由既有 execution／settlement 修改。
- Goal progress 只在 OrderBook.processOrders 後讀 settled AccountSnapshot。
- onAfterSettlement 不重新 processOrders、不入帳、不創造 transaction。

BlackSharkRuntimeSupport 只記錄 account observation、open-order count、Goal progress 與 execution result，不是 accounting truth。

## 27. Market Parity

Candidate route 的 actor slot、market snapshot source、event key、OrderBook submission、OrderBook.processOrders 次序均維持 legacy shape。Price 只能由 actual matching fill 改變；candidate source、Goal、Risk、diagnostics 都不直接寫 Stock price。

Controlled parity 120 ticks 的 price、transaction count、account snapshot、market inventory 均一致，且沒有改動 OrderBook implementation。

## 28. Determinism

已驗證：

- InstitutionalTraderCharacterizationTest：同 seed、同 fixed clock 的 legacy public fingerprint 可重現。
- BlackSharkRuntimeParityTest：同 seed、同 fixed clock 的 legacy／candidate controlled slice 結果一致。
- Decision／diagnostic code 沒有新增 architecture／diagnostics Random draw。

尚未驗證的是 activation scope 的 4×1500、5000、10000 long-run deterministic matrix；本階段刻意不執行。

## 29. Rollback

Rollback 保留兩層：

1. Black Shark actor-scoped：
   - LEGACY → InstitutionalTraderAI.makeDecision。
   - CANDIDATE → BlackSharkRuntime。
2. Kevin existing three modes：
   - Legacy。
   - Phase2B compatibility。
   - Phase2B.2 goal-aware。

BlackSharkRollbackTest 驗證 default LEGACY、explicit switch、same delegate identity、same Account／OrderBook ownership，以及 candidate route 不要求重建帳戶。切回 legacy 不補交易、不回復價格、不重設 holdings。

## 30. Kevin Isolation

本階段沒有修改 Kevin 的 frozen V2 decision semantics、goal-aware strategy matrix、RiskRecoveryPolicy 或 activation gate。Black Shark 只新增自己的 runtime、support、goal/tactical/risk/cadence adapters。

NamedAgentRuntime 的 institutional overload 不填入 Kevin 的 RetailBotConfig、BotPersonality、aggressiveOpportunity 或 Kevin recovery state。Kevin 的既有三模式 rollback 保留，Black Shark mode 不會切換 Kevin。

## 31. Other Actor Isolation

StockMarketModel 只有 actor instance 等於 actor.black_shark_capital 綁定的第一個 FOREIGN 時才進 candidate route。其他 FOREIGN、INVESTMENT_TRUST、DEALER 與 Retail／Market Maker／Noise／MainForce 仍使用原 runtime。

本階段沒有建立第二個 named institutional actor，也沒有接入林國雄、老王、永盛投資、Alpha Trading 或 Phase2C systems。

## 32. Hard Invariants

- OrderBook 是唯一 matching engine：PASS。
- UserAccount／AccountLedger 是唯一 writable accounting truth：PASS。
- Price 只能由實際成交改變：PASS。
- actor.kevin stable identity 不變：PASS。
- actor.black_shark_capital 綁定既有 FOREIGN_1：PASS。
- 沒有第二個 Trader、Account、Portfolio：PASS。
- Goal progress 只使用 settled holdings：PASS。
- 沒有新增 architecture／diagnostics Random draw：PASS。
- 其他 Retail 與其他 institutional actor 維持 legacy：PASS。
- private Goal／Tactical／Risk state 沒有接入正式 UI：PASS。
- no new GoalType、no auto resume、no BUILD→REDUCE fallback、no panic Goal：PASS。

## 33. Maven

最終驗證命令：

    mvn -q -DskipTests compile
    mvn -q test

結果：

- Compile：PASS。
- Full Maven test：PASS。
- Tests run：374。
- Failures：0。
- Errors：0。
- Skipped：2。

另外的本階段 targeted suite：

- InstitutionalDecisionSourceTest。
- BlackSharkTacticalPolicyAdapterTest。
- BlackSharkRiskPolicyAdapterTest。
- InstitutionalLegacyCadenceAdapterTest。
- InstitutionalOpenOrderSnapshotTest。
- InstitutionalExecutionStrategyTest。
- BlackSharkRollbackTest。
- BlackSharkRuntimeParityTest。

Targeted suite 結果為 8 tests、0 failures、0 errors、0 skipped。

## 34. git diff --check

命令：

    git diff --check

結果：PASS。既有工作樹可能顯示 LF／CRLF warning，但沒有 whitespace error。

### Git diff summary

目前 tracked diff 的統計為 17 files changed、920 insertions、102 deletions；其中包含本階段開始前已存在的 dirty worktree，不能全部視為本 phase 新增。

本階段 Black Shark implementation 的新增 production class 為：

- BlackSharkGoalPolicyAdapter、BlackSharkRiskPolicyAdapter、BlackSharkRuntime、BlackSharkRuntimeMode、BlackSharkRuntimeSupport、BlackSharkTacticalPolicyAdapter。
- InstitutionalDecision、InstitutionalDecisionSource、InstitutionalExecutionContext、InstitutionalExecutionStrategy、InstitutionalLegacyCadenceAdapter、InstitutionalOpenOrderSnapshot、InstitutionalProfile、InstitutionalRuntimeInput。

本階段追加或接線的既有 production owner 為 InstitutionalTraderAI、StockMarketModel、NamedAgentRuntime；既有 generalized runtime、ExecutionProposal 與 Kevin files 仍保留 compatibility semantics。

本階段新增／使用的 Black Shark tests 為 InstitutionalDecisionSourceTest、BlackSharkTacticalPolicyAdapterTest、BlackSharkRiskPolicyAdapterTest、InstitutionalLegacyCadenceAdapterTest、InstitutionalOpenOrderSnapshotTest、InstitutionalExecutionStrategyTest、BlackSharkRollbackTest、BlackSharkRuntimeParityTest，以及 InstitutionalTraderCharacterizationTest。

本階段文件為：

- docs/implementation/phase-2b4c-b-black-shark-runtime-parity-report.md。
- docs/architecture/black-shark-cross-family-integration-plan.md 的 Phase2B.4C-B implementation result。
- docs/architecture/migration-plan.md 的 Phase2B.4C-B COMPLETE status。

上述新增檔案目前仍屬未提交工作樹內容；沒有進行 commit、push、merge 或 destructive cleanup。

## 35. Remaining Risks

1. 本階段只有 160-tick legacy characterization 與 120-tick controlled candidate parity；尚未有 Black Shark activation 所需的正式 multi-seed long-run evidence。
2. Temporary Goal target delta 仍是單輪 institutional quantity 的 adapter mapping，尚未代表正式 mandate、target exposure 或 participation schedule。
3. Institutional cadence 與 diagnostics 尚未抽成 generic cross-family contract；第二個 family 接入前仍需重新證明 abstraction boundary。
4. Resource rejection、partial fill、stale cancellation timing 與 transaction attribution 的完整組合矩陣留待 Phase2B.4C-C。
5. 本階段未做新的正式 UI campaign；private runtime state 目前只存在 runtime/support/test boundary，仍需在 activation review 再確認 Career projection。
6. 工作樹原本含有多個未提交 phase 變更，因此本報告的 diff summary 必須與既有 dirty baseline 一起解讀，不能直接作為可獨立 cherry-pick 的 commit boundary。

## 36. Phase2B.4C-C Readiness

狀態：READY（ready to start next validation phase，不代表已 activation）。

Phase2B.4C-B implementation correctness、controlled parity、rollback 與 invariants 已具備進入 Phase2B.4C-C 的條件。下一階段可以建立 Black Shark 專屬 multi-seed／long-run activation validation，但必須維持：

- Black Shark default LEGACY，直到 activation gate 明確通過。
- Global default LEGACY。
- Kevin V1 FROZEN。
- Phase2C NOT_STARTED。
- 不把 activation validation 誤寫成 gameplay tuning。
- 若 parity drift 出現，優先切回 actor-scoped LEGACY 並保留 diagnostics。

建議下一階段：Phase2B.4C-C Black Shark parity long-run validation & activation gate。
