# 分階段遷移計畫

## 1. 遷移原則

這是一個仍可執行的 Java Swing 專案，不能以大爆炸重寫取代現有市場。遷移要保持可啟動、可撮合、可測試，每一階段都以一個完整但小的垂直切片結束。

共同規則：

- OrderBook 是唯一正式撮合核心。
- UserAccount/AccountLedger 是資金與持股的單一可寫來源。
- Stock 價格由成交形成，事件和 NPC 不可旁路 setPrice。
- 新 domain object 先透過 adapter、facade、snapshot 或 projection 接入。
- Career 與 Sandbox 的資料權限在第一個可見功能出現前就要定義。
- 先保留舊 AI 和舊 UI 的啟動路徑，逐步把輸出改成新的模型。
- 每階段都要有固定 seed、測試與明確 Definition of Done。

## 2. 路線總覽

| 階段 | 主題 | 主要產出 | 依賴 |
|---|---|---|---|
| 0 | 基線與文件 | 現況、目標、領域、UI、Gap、測試基線 | 已完成本階段文件初始化 |
| 1 | 持續命名角色 | 六名重要角色 Identity 與穩定歷史 | 0 |
| 2 | Goal／Strategy 分離 | Goal、GoalState、OrderIntent 邊界 | 1 |
| 3 | Belief | 角色有限信念與信心更新 | 2 |
| 4 | Memory／Relationship | 角色跨互動記憶與關係權重 | 3 |
| 5 | 玩家觀察與注意力 | 玩家痕跡、NPC 對玩家的 Belief、Attention | 3、4 |
| 6 | Market Intelligence | 事實型市場情報與角色研究 | 1、5 |
| 7 | Event／News 重詮釋 | 世界事件、新聞傳播與角色解讀 | 3、6 |
| 8 | Career 與跨日世界 | 存檔、生涯、交易日、世界演化 | 4、7 |
| 9 | UI 資訊架構 | Market／Actors／Player 主流程與 projections | 5、6、8 |
| 10 | 移除舊競賽中心 | 競賽降為統計，淘汰舊 Master phase 依賴 | 8、9 |

## 3. Phase 0：基線、測試與架構捕捉

### 目標

把「目前能做什麼」與「GDD 想做什麼」分開，讓後續工程不會把 Gap 誤當 bug 直接修改。

### 目前類別／檔案

- StockMarketSimulation、StockMarketModel、StockMarketController。
- OrderBook、Order、Stock、UserAccount、AccountLedger、TransactionJournal。
- MainForceStrategyWithOrderBook、MarketBehavior、RetailInvestorAI、NoiseTraderAI、InstitutionalTraderAI。
- ScenarioEventEngine、CompetitionTracker、GameSettings、GameMode。
- MainView、ControlView、GameDashboardPanel、OrderBookView。

### 新概念

- current-state、target-architecture、domain-model、migration-plan、UI-SPEC、gaps。
- 四個執行 Skills 與本 AGENTS.md 規範。

### 遷移方式

- 匯入 doc/ 八章到 docs/gdd/，原始文件保留。
- 使用固定 seed 及現有測試建立行為基線。
- 不修改 Java production code。

### 相容性

- 程式啟動、既有 UI、舊 AI、撮合與測試不變。

### 測試／驗收

- 文件路徑齊全。
- git diff --check 通過。
- 若執行 mvn -q test，記錄結果；若本階段不執行，需在回報標示。

### Definition of Done

- 任何後續任務都能指出適用 GDD、現況 class、Gap 和回歸檢查。

## 4. Phase 1：持續命名的重要角色

### 目標

讓林國雄、Black Shark Capital、永盛投資、Alpha Trading、Kevin、老王在多個 tick 與多個交易日中維持可辨識的身份與歷史。

### 目前類別／檔案

- Trader、StockMarketModel 的角色清單與初始化。
- MainForceStrategyWithOrderBook、InstitutionalTraderAI、RetailInvestorAI、MarketBehavior、NoiseTraderAI。
- StockMarketModel.getTraderSnapshots。

### 新概念

- MarketAgent、AgentIdentity、角色目錄、重要／背景角色分類。

### 遷移方式

- 建立 NamedAgentAdapter 或等價 facade，把既有 Trader 包成具名角色。
- 舊 traderType 保留作 legacy type；所有歷史新寫入 stable agent id。
- 先只對六名重要角色提供完整 Identity；背景 AI 使用 generated/background id。

### 相容性

- 舊 AI 仍實作 Trader。
- OrderBook 仍只處理 Trader/Order，不依賴新角色描述。
- 舊 UI 可繼續顯示角色類型；新研究 UI 顯示公開 Identity。

### 測試／驗收

- 同一 seed 建立兩次，六名角色 ID、名稱與初始化順序一致。
- 跨 tick 和成交後角色 history 能以同一 ID 聚合。
- 背景角色升格時不會複製成兩個帳戶或移失持倉。

### Definition of Done

- 玩家可以在歷史裡分辨「哪一名具名角色」留下痕跡，但看不到其私有真值。

## 5. Phase 2：Goal、Strategy、OrderIntent 分離

### 目標

把目前主力 Phase、散戶 profile、法人 score 與實際下單路徑分成「結果目標、執行策略、一次委託意圖」。

### 目前類別／檔案

- MainForceStrategyWithOrderBook.makeDecision 與 Phase。
- RetailInvestorAI.makeDecision、model/bot/AdaptiveBotStrategy。
- model/strategy/OrderIntent、IntentExecutor、StrategyPipeline、OrderAgeTracker。

### 新概念

- AgentGoal、GoalState、ExecutionStrategy、OrderIntent。

### 遷移方式

- 先將既有 Phase/profile 映射成 legacy goal／strategy，不立即刪除。
- 執行策略只產生 OrderIntent；Risk gateway 將其轉成既有 Order。
- 既有直接下單方法先包在 LegacyExecutionStrategy。

### 相容性

- OrderBook、帳務與 UI 下單結果不變。
- MainForce 手動 Phase 只在 Sandbox/Debug 作為測試控制，不成為 Career 玩家情報。

### 測試／驗收

- 相同輸入下，Intent 產生、風控拒絕、Order submit、成交結果可分別測試。
- Goal 狀態不會因單一未成交 Order 直接錯誤標記完成。
- 取消、部分成交、過期後 Strategy 能處理剩餘意圖。

### Definition of Done

- 日誌能分辨 Goal、Strategy、Intent、Order 四層，且任何一層都不能直接改價或繞過帳務。

### Phase 2B 實際狀態：Kevin vertical slice

- 已完成 `actor.kevin` 的 `AgentGoal`／`GoalState`／結算後 `GoalProgress`、`ExecutionStrategy` 與既有 `OrderIntent` adapter。
- Goal 在 Kevin 的既有 strategy eligibility probe 與 decision 前建立；正常反向方向被阻擋，結構化風險覆寫會先進入 `PAUSED`。
- Kevin 仍使用原本 `RetailInvestorAI`、`UserAccount`、`AccountLedger`、`OrderBook` 與 RNG；沒有新增第二個投資組合或第二條撮合路徑。
- 功能開關預設關閉，其他五名重要角色與既有 MainForce／法人／噪音／事件／UI 流程未納入本切片；Phase 2C 不在本次變更內。

### Phase 2B V1 freeze status：Kevin

- Kevin 的 Goal-aware V1 已完成 activation decision：**Accepted V1 Profile = V2**。
- V2 的 frozen cadence profile 為 tactical re-check 2 ticks、trade cooldown fallback 3 ticks、rejection backoff 3 ticks；只適用於 Kevin 的明確 opt-in。
- V1 runtime flow 已固定為 Goal + TacticalAssessment + RiskRecoveryPolicy → GoalAwareRetailExecutionStrategy → ExecutionProposal → OrderIntent；GoalDirectionCompatibility 僅保留給 Phase2B compatibility path。
- WAIT 與 HOLD 是正式不同的 disposition：WAIT 表示 Goal 有效且 tactical evidence 有意義但方向不適合；HOLD 表示沒有可執行 proposal、低信心、不可執行或 no-op。
- 原 Goal 在 risk episode 中保持 PAUSED；max-pause 只允許 bounded defensive maintenance 與 explicit fallback diagnostics，不自動 resume、reverse Goal 或建立新 Goal。
- **Global default = LEGACY**；不會因 Kevin V1 freeze 使其他 Retail 改走 Goal-aware path。
- **Phase2B = COMPLETE；Phase2C = NOT_STARTED**。其他 named actor、Belief、Memory、Relationship 不在本次 freeze。
- 詳細契約見 docs/architecture/kevin-v1-behavior-contract.md，activation decision 見 docs/implementation/phase-2b34-kevin-v1-activation-freeze-report.md。

## 5.1 Phase 2B.4A：Generalized Named-Agent Runtime（PLANNED）

### 狀態

- **PLANNED ARCHITECTURE ONLY**：本節是 Phase2B.4A 的架構規劃，不代表 generalized runtime 已實作或已啟用。
- Phase2B.4B implementation 已完成並通過 Kevin parity；Phase2B.4C-A 已完成 planning-only contract，Phase2B.4C-B implementation 尚未開始；Phase2C 仍為 **NOT_STARTED**。
- Global default 維持 **LEGACY**；Kevin V1 仍維持 frozen V2，其他 actors 不切換。

### 目的

在不改變 Kevin V1 行為、不新增第二個 Trader／Account／Portfolio、不改寫 OrderBook 或 AccountLedger 的前提下，規劃一個可逐步泛化的 named-agent runtime：

- 薄的 NamedAgentRuntime 負責 actor-scoped orchestration。
- AgentRuntimeContext 提供 immutable、權限裁切的 input。
- AgentGoalPolicy、AgentTacticalPolicy、AgentRiskPolicy 定義 policy boundaries。
- 現有 ExecutionStrategy／ExecutionProposal／OrderIntent 作為 execution contract。
- Kevin-specific cadence、risk、retail sizing 與 legacy BotDecision 以 adapter 保留。

### 目前決策

- Recommended runtime owner：NamedAgentRuntime。
- Recommended second actor for a later proof：actor.black_shark_capital / Black Shark Capital；不是本階段接入。
- AgentContext：YES，名稱為 AgentRuntimeContext。
- Goal：AgentGoalPolicy。
- Tactical：AgentTacticalPolicy → TacticalAssessment；BotDecision 只留在 legacy adapter。
- Risk：AgentRiskPolicy → RiskAssessment；RiskRecoveryPolicy 先保留 Kevin implementation。
- Cadence：AgentCadencePolicy 是後續 boundary；KevinCadencePolicy 的 2/3/3 不變成 global default。
- Execution：沿用 ExecutionStrategy／ExecutionProposal；只有能改變實際 OrderIntent semantics 的 ExecutionUrgency／ExecutionStyle 才保留。

### Phase2B.4B 預定邊界

Phase2B.4B 只做 Kevin parity extraction：

1. 建立 AgentRuntimeContext wrapper／factory。
2. 以 adapter 建立 Goal／Tactical／Risk policy ports。
3. 抽出薄 NamedAgentRuntime，保留 KevinGoalCoordinator facade。
4. 僅在 Kevin 的 Phase2B.2 goal-aware mode 內部接入。
5. 驗證 fixed-seed、Goal lifecycle、WAIT／HOLD、risk pause、cadence、OrderBook、AccountLedger 與 rollback parity。

Phase2B.4A／4B 不實作老王、Black Shark、永盛、林國雄、Alpha Trading，不開始 Belief／Memory／Relationship，也不執行新的正式 4×1500 + 5000 activation gate。

詳細規劃見：

- docs/architecture/generalized-named-agent-runtime-plan.md
- docs/implementation/phase-2b4a-generalized-named-agent-runtime-plan-report.md

### Phase 2B.4B 實際狀態：Generic Named-Agent Runtime Extraction & Kevin Parity

- **Phase2B.4B = COMPLETE。** `NamedAgentRuntime` 已接入 Kevin 的 Phase2B.2 goal-aware composition，`KevinGoalCoordinator` 保留為三模式 compatibility facade。
- `AgentRuntimeContext`、`AgentGoalPolicy`、`AgentTacticalPolicy`、`AgentRiskPolicy` 與 `RiskAssessment` 已建立；Kevin-specific cadence／diagnostics 留在 `KevinRuntimeSupport`，沒有提前建立 global `AgentCadencePolicy`。
- Kevin frozen V2、WAIT／HOLD、bounded RiskPause、settled-only progress、OrderIntent／OrderBook／AccountLedger 路徑與 fixed-seed controls 維持 parity；沒有更新 golden。
- Global default 仍為 **LEGACY**；其他 Retail 與其他 named actor 沒有切換。
- 本階段沒有新增 Phase2B.3 activation campaign；既有 regression tests 的 activation gate 仍維持 deferred／未啟動語意。
- Phase2B.4C-A 已另行完成 planning-only integration contract；本階段仍不接入 Black Shark，Phase2B.4C-B implementation 尚未開始。Phase2C 仍為 **NOT_STARTED**。

實作報告：

- docs/implementation/phase-2b4b-generic-runtime-kevin-parity-report.md

## 5.2 Phase 2B.4C-A：Black Shark Cross-family Integration（PLANNED）

### 狀態

- **PLANNED ARCHITECTURE／INTEGRATION CONTRACT ONLY**：本節只完成 Black Shark cross-family integration planning，不代表 Black Shark 已實作、已接入或已啟用。
- 本階段沒有修改 production Java，沒有修改 `InstitutionalTraderAI`、`StockMarketModel`、`OrderBook`、`AccountLedger` 或正式 UI。
- Global default 維持 **LEGACY**；Kevin V1 維持 frozen V2；Phase2C 維持 **NOT_STARTED**。

### 已確認的 integration boundary

- `actor.black_shark_capital` 必須綁定既有 `InstitutionalTraderAI.Type.FOREIGN` ordinal 1，即 legacy delegate `FOREIGN_1`；不得新增第二個 Trader／Account／Portfolio。
- Black Shark candidate path 未來應採 `Goal + TacticalAssessment + Risk → ExecutionProposal → OrderIntent`，但必須先抽出 side-effect-free institutional decision source；不得直接包裝 side-effectful `makeDecision()`。
- Goal 第一版只允許 temporary `BUILD_POSITION`／`REDUCE_POSITION` mapping，不新增 GoalType；institutional risk、FOREIGN cadence 與 owned-order observation 以 actor-specific adapter 先承接。
- `OrderBook` 仍是唯一 matching engine，`UserAccount`／`AccountLedger` 仍是唯一 writable accounting truth，settled holdings 仍是 Goal progress 唯一來源。
- Generic cadence、generic diagnostics observer 與正式 Black Shark activation gate 均未在本節宣告完成。

### 交付文件

- `docs/architecture/black-shark-cross-family-integration-plan.md`
- `docs/implementation/phase-2b4c-a-black-shark-integration-plan-report.md`

Phase2B.4C-B 才能在本 integration contract 上進行受控 implementation；在 B 的 parity／rollback／invariant gates 通過前，不得切換 Global default 或開始 Phase2C。

## 5.3 Phase 2B.4C-B：Black Shark Runtime Parity Implementation（COMPLETE）

### 狀態

- **IMPLEMENTATION PARITY COMPLETE**：Black Shark candidate runtime 已完成受控 implementation、rollback wiring 與 controlled fixed-seed parity slice。
- actor.black_shark_capital 綁定既有第一個 FOREIGN delegate FOREIGN_1；沒有新增 Trader、Account、Portfolio、OrderBook 或 AccountLedger。
- 已完成 side-effect-free institutional decision extraction、tactical／temporary Goal／institutional risk／legacy cadence／owned-order snapshot／execution adapter。
- Global default 維持 **LEGACY**；Black Shark default 維持 **LEGACY**；Kevin V1 維持 frozen V2；其他 institutional actors 維持 legacy。
- Black Shark 正式 activation 與 long-run gate 尚未開始，仍由 Phase2B.4C-C 負責；Phase2C 維持 **NOT_STARTED**。

### 驗收摘要

- Legacy FOREIGN characterization：fixed seed／fixed clock／160 ticks PASS。
- Legacy vs candidate controlled parity：fixed seed／fixed clock／120 ticks PASS；價格、成交筆數、account snapshot、market inventory 一致。
- Unit／integration／rollback tests PASS；OrderBook／AccountLedger settlement path 未被繞過。
- mvn -q -DskipTests compile PASS。
- mvn -q test PASS。
- git diff --check PASS。

### 交付文件

- docs/implementation/phase-2b4c-b-black-shark-runtime-parity-report.md
- docs/architecture/black-shark-cross-family-integration-plan.md 的 Phase2B.4C-B implementation result。

本狀態只表示 B 的 implementation correctness 與 parity slice 完成，不表示 Black Shark 已經 activation；不得以本節啟動 Phase2C。

## 5.4 Phase 2B.4C-C：Black Shark Long-run Parity Validation & Activation Gate（COMPLETE）

### 狀態

- **COMPLETE — ACCEPT_V1**：Black Shark candidate 已通過正式 4×1500 seed matrix、987654／5000 tick pair soak、candidate deterministic replay 與 10000 tick stability checkpoint。
- Decision、RNG draw count、cadence、stale cancellation、OrderIntent、transaction attribution、account／settlement、market、other institutional actor isolation、rollback 與 hard invariants 全部 PASS。
- Black Shark startup default 仍為 **LEGACY**；Global default 仍為 **LEGACY**。接受的是 candidate profile 與 behavior contract，不是自動啟用切換。
- Kevin V1 維持 frozen V2；其他 institutional actors 與 Retail 維持 legacy；Phase2C 維持 **NOT_STARTED**。

### 驗收摘要

- Formal seeds：`42`、`1001`、`20260911`、`987654`，各 1500 ticks，無 first divergence。
- Long-run soak：`987654`，5000 ticks，legacy／candidate full fingerprint parity PASS。
- Deterministic replay：seed `42` candidate A／B exact hash PASS。
- Stability checkpoint：`987654` candidate 10000 ticks，price／cash／assets／inventory／frozen state／open order／transaction consistency PASS。
- Generic `AgentCadencePolicy`：`NOT_YET`；沒有因 Black Shark gate 提前泛化。

### 交付文件

- `docs/implementation/phase-2b4c-c-black-shark-long-run-activation-report.md`
- `docs/architecture/black-shark-v1-behavior-contract.md`
- `docs/architecture/black-shark-cross-family-integration-plan.md` 的 Phase2B.4C-C activation result。

本節不啟動 Phase2B.4D、其他 named actor 或 Phase2C；推薦下一階段為 **Phase2B.4D — Multi-Agent Runtime Architecture Review**。

## 5.5 Phase 2B.4D：Multi-Agent Runtime Architecture Review（COMPLETE）

### 狀態

- **COMPLETE — REVIEW PASS with targeted follow-up**：本階段只完成 Kevin／Retail 與 Black Shark／Institutional 的 post-validation architecture review，沒有修改 production Java、沒有接入第三名 actor，也沒有開始 Phase2C。
- 目前正式建立的 common contract 是最小 cross-family boundary，不代表所有 actor 已共用同一份 policy implementation。
- `NamedAgentRuntime` 的 concept 保留，但 implementation 判定為 **PARTIAL／REFINE**；目前仍含 Retail prepare path、Institutional overload 與 family-specific support callbacks。

### 已證明的 common boundary

- stable `AgentIdentity` 與 legacy identity／event key 可並存；Black Shark 的 `actor.black_shark_capital` 與 `FOREIGN_1` 已提供 production evidence。
- immutable、owner-scoped runtime observation、Goal／Tactical／Risk policy ports、settled-only Goal progress、`ExecutionProposal`、`OrderIntent` 與既有 execution gateway 可作為 common responsibility boundary。
- `OrderBook` 是唯一 matching engine；`UserAccount`／`AccountLedger` 是唯一 writable accounting truth；price 只由 actual fill 改變；不新增第二個 Trader／Account／Portfolio。
- generic runtime 不擁有 Random；actor／family source 保留既有 RNG ownership 與 deterministic draw order。
- rollback 是 actor-scoped composition switch，不建立全域 behavior-mode enum；private Goal／Tactical／Risk 不進正式 UI。

### 尚未宣稱 generic 的 boundary

- `AgentRuntimeContext` 目前仍與 Retail-shaped `ExecutionContext`、Institutional input extension 並存；推薦 future Option B：common context + typed family extensions。
- `TacticalAssessment` 仍有 `BotDecision.Action`／`RiskDisposition` compatibility debt；generic `TacticalAction` 只列為 cleanup recommendation。
- `RiskAssessment` 同時含 Kevin recovery fields 與 institutional feasibility fields；`RiskRecoveryPolicy` 不得泛化為 universal risk lifecycle。
- Kevin 2/3/3 與 Black Shark FOREIGN cooldown／stale cancellation 尚不足以證明 generic `AgentCadencePolicy`；狀態仍為 **NOT_YET**。
- `ExecutionStrategy` responsibility 可共用，但目前 Kevin interface 與 Institutional overload 尚未形成完整 cross-family contract。
- generic `AgentRuntimeObserver` 延後；目前只確認四個最小 common event，actor-specific pause／cancellation diagnostics 不納入 common required schema。

### Architecture recommendation

- StockMarketModel coupling 重新評估仍為 **HIGH**。
- 第三名 actor 前建議 **TARGETED_ONLY** 的 Phase2B.4E Common Runtime Cleanup；不得因 class 很大而做 broad refactor，不得改 tick order、Random construction、OrderBook processing slot 或 settlement timing。
- Cleanup 後推薦下一名 actor 為 **老王／actor.lao_wang（RETAIL）**，用來驗證 Kevin-specific retail leakage；本節不啟動老王。
- Phase2C 建議 **DEFER_UNTIL_MORE_ACTORS**；維持 **NOT_STARTED**。

### 交付文件

- `docs/architecture/multi-agent-runtime-v1-review.md`
- `docs/architecture/named-agent-runtime-v1-common-contract.md`
- `docs/implementation/phase-2b4d-multi-agent-runtime-review-report.md`

本節只記錄 2B.4D review result；不改寫 5.1～5.4 的歷史 phase statements，不切換 Global／Black Shark startup default，且 Kevin V1 仍為 frozen。

## 5.6 Phase 2B.4E：Common Runtime Targeted Cleanup（COMPLETE）

### 狀態

- **COMPLETE — PASS**：依 `multi-agent-runtime-v1-review.md` 的 `TARGETED_ONLY`
  recommendation 完成 common runtime cleanup。
- 本階段是 behavior-preserving cleanup；沒有新增 actor、沒有改變 startup default，
  也沒有啟動 Phase2C。

### 已完成

- 建立最小 family-neutral `TacticalAction`，並將 `TacticalAssessment`／
  `ExecutionProposal` 的 generic action 欄位移出 `BotDecision.Action` dependency。
- 以 legacy／Retail adapter 保留 `BotDecision` 相容性；Institutional tactical adapter
  直接映射到 generic `TacticalAction`。
- 將 `AgentRuntimeContext` 收斂為 owner-scoped read-only common observation；Retail
  opportunity 透過 `RetailRuntimeExtension` 傳入，不再放在 common context。
- 將 Retail-shaped `ExecutionContext` 明確留在 Retail execution boundary，保留既有
  Institutional context／input；沒有做大規模 rename。
- 以 `NamedAgentSettlementObserver` 完成最小 settlement observation wiring cleanup，
  保留原本 tick order、OrderBook processing、settlement timing 與帳務 ownership。
- 保留 Kevin／Black Shark actor-scoped rollback；沒有把 cadence、observer 或
  `RiskAssessment` lifecycle semantics 泛化。

### 驗收摘要

- `mvn -q -DskipTests compile`：PASS。
- `mvn -q test`：`Tests run: 378, Failures: 0, Errors: 0, Skipped: 2`。
- `git diff --check`：PASS。
- 既有 Kevin／Black Shark parity、determinism、rollback、OrderBook／AccountLedger
  regression 通過；本階段沒有另行啟動新的 Phase2B.3 activation campaign。
- Kevin V1：`FROZEN`；Black Shark V1：`ACCEPTED`；startup default：`LEGACY`；
  Phase2C：`NOT_STARTED`。

### 下一步

建議下一個 actor readiness proof 為 `actor.lao_wang`（Lao Wang 仍為 `NOT_STARTED`），
或先處理 `RiskAssessment` 的 typed family hardening。不得因本節完成而自動啟動第三名
actor、Phase2B.4F、Phase2C 或 global default migration。

## 5.7 Phase 2B.4F.3：Lao Wang Goal Lifecycle / Thesis Invalidation Implementation（COMPLETE）

### 狀態

- **COMPLETE — PASS**：完成 Lao Wang actor-private Goal lifecycle、thesis invalidation、
  structured termination reason 與 fixed-seed implementation validation。
- 本完成狀態不等於 activation acceptance；Lao Wang V1 仍為 **CANDIDATE**，startup default
  仍為 **LEGACY**。

### 已完成

- 使用既有 ABORTED state，並保存 TARGET_REACHED、
  THESIS_INVALIDATED_OPPOSITE_EVIDENCE、GOAL_EXPIRED、REPLACED reason。
- 實作 300 / 180 / 500 / 500 primary thesis envelope、3000 active-age expiry、
  1% meaningful settled progress、0.5 compatible pressure decay、0.75 progress decay
  與 50 tick same-direction cooldown。
- 將 lifecycle continuation 接入 named-agent goal-aware route；HOLD、WAIT 與 ALLOWED
  保留不同 execution semantics，invalidation tick 不建立新 Goal、不送新 intent、不自動
  reverse。
- 完成 42、1001、20260911、987654 各 1500 ticks，以及 987654 5000 ticks 的 implementation
  evidence；pathological Goal1 終止，recoverable Goal1 保留。
- 保留 Legacy、Phase2B compatibility、Phase2B.2 goal-aware rollback；沒有導入 Kevin
  RiskRecovery、Belief、Memory、Relationship 或其他 actor。

### 驗收摘要

- mvn -q -DskipTests compile：PASS。
- mvn -q test：Tests run: 398, Failures: 0, Errors: 0, Skipped: 2。
- git diff --check：PASS。
- OrderBook、AccountLedger、settled-only Goal progress、stable identity、source exactly
  once 與 information boundary regression 通過。
- Kevin V1：FROZEN；Black Shark V1：ACCEPTED；Global default：LEGACY；
  Phase2C：NOT_STARTED。

### 下一步

下一個獨立 gate 才能處理 Lao Wang V1 activation decision；本節完成不會自動切換
startup default，也不會開始 Phase2C。詳細證據見
docs/implementation/phase-2b4f3-lao-wang-goal-lifecycle-implementation-report.md。

## 5.8 Phase 2B.4F.4：Lao Wang V1 Activation Gate & Behavior Freeze（COMPLETE）

### 狀態

- **COMPLETE — PASS**：Lao Wang V1 通過正式 activation gate，決策為
  **ACCEPT_V1**。
- Runtime profile 為 **ACCEPTED**，但 Global／startup default 仍維持
  **LEGACY**；本次 acceptance 不等於自動 migration。
- `docs/architecture/lao-wang-v1-behavior-contract.md` 是後續 phase 可依賴的 frozen
  behavior contract。

### 已完成

- 完成 42、1001、20260911、987654 各 1500 ticks、987654 5000 ticks，以及
  987654 10000 ticks stability run。
- pathological `987654 / 5000 / Goal1` 在 horizon 前以
  `THESIS_INVALIDATED_OPPOSITE_EVIDENCE` 終止。
- recoverable `1001 / 1500 / Goal1` 未被過早 thesis invalidation，並保留 compatible
  settled progress evidence。
- WAIT／HOLD／ALLOWED 正式分離；contrarian source 的 BUY／SELL／HOLD mapping、
  lifecycle、terminal reason、anti-thrash、terminal non-revival 與 determinism 通過。
- source evaluation exactly once、OrderBook／AccountLedger／settled progress／market
  inventory invariants、rollback 與 information boundary regression 通過。
- 其他 Retail 維持 legacy；Kevin V1 維持 frozen；Black Shark V1 維持 accepted；沒有
  啟動 Phase2C。

### 驗收摘要

- `mvn -q -DskipTests compile`：PASS。
- `mvn -q test`：`Tests run: 399, Failures: 0, Errors: 0, Skipped: 2`。
- `git diff --check`：PASS（僅有既有 LF／CRLF normalization warnings，exit code 0）。
- 10000 tick stability：PASS；same-direction cooldown violation、same-tick replacement、
  auto reverse、invalidation-tick intent 與 suspicious active-end lock-in 均為 0。
- expiry 本次長跑未自然觸發，標記為 `NOT_TRIGGERED`，由既有 lifecycle contract tests
  覆蓋，不把未觀察事件誤報為 run evidence。

### 下一步與限制

- 建議下一個受控 phase 為 `Phase2B.4G — Yongsheng Institutional Reuse`，先驗證
  institutional family 是否能沿用 common runtime boundary。
- Phase2C timing 建議為 **AFTER_YONGSHENG**；Belief／Memory／Relationship 尚未開始。
- 不切換 startup default、不自動套用 Lao Wang thresholds 到其他 actor，不開始 Phase2C
  或其他未簽核角色 migration。
- 詳細 activation evidence 見
  `docs/implementation/phase-2b4f4-lao-wang-v1-activation-report.md`。

## 5.9 Phase 2B.4G：Yongsheng Institutional Reuse & Phase 2B Closure Gate（COMPLETE）

### 狀態

- **COMPLETE — ACCEPT_V1；Phase 2B = CLOSED**：`actor.yongsheng_investment` 已完成
  `INVESTMENT_TRUST_1` legacy characterization、Institutional common-boundary reuse、
  rollback、fixed-seed parity 與 long-run stability gate。
- Yongsheng startup／global default 仍是 **LEGACY**；`CANDIDATE` 只由 actor-scoped mode
  明確開啟。沒有修改其他 institutional actor 的 route，也沒有開始 Phase2C。
- 已建立 frozen contract：`docs/architecture/yongsheng-v1-behavior-contract.md`；
  reuse matrix：`docs/architecture/yongsheng-institutional-reuse-matrix.md`；closure
  contract：`docs/architecture/phase-2b-closure-contract.md`。

### 已完成

- `InstitutionalTacticalPolicyAdapter`、`InstitutionalGoalPolicyAdapter`、
  `InstitutionalRiskPolicyAdapter`、`InstitutionalRuntime` 與
  `InstitutionalRuntimeSupport` 成為 Institutional family 共用 boundary；Black Shark
  保留 compatibility wrapper，不移除既有 legacy／candidate API。
- Yongsheng 使用既有 `InstitutionalTraderAI`、`UserAccount`、`AccountLedger`、
  `OrderBook`、event role、actor-owned RNG 與 execution gateway；沒有第二套 matching、
  settlement 或 accounting state。
- `InstitutionalDecision → TacticalAssessment`、Goal BUILD／REDUCE bridge、
  `InstitutionalExecutionStrategy` 與 existing `OrderIntent` path 已接入 StockMarketModel；
  `WAIT`／`HOLD`／`ALLOWED` 維持正式分離。
- 4 seeds 各 1500 ticks、987654／5000 ticks、42 candidate replay 與 987654／10000
  candidate stability 通過；source evaluation、account、market、transaction、inventory、
  open-order、cancellation 與 other-actor isolation 均有 evidence。

### 驗收與限制

- 完整 implementation evidence 見 `docs/implementation/phase-2b4g-yongsheng-institutional-reuse-report.md`。
- Yongsheng 不採 Kevin `PAUSED`／hysteresis／max-pause recovery；resource／quote risk
  只產生 bounded HOLD，stale maintenance 仍回到 OrderBook。
- 沒有新增 `EXIT`／`FORCED_EXIT`／`PANIC_SELL` GoalType，沒有因單一 tactical signal
  建立新 Goal，也沒有改寫 `GoalDirectionCompatibility` 成 normal engine。
- 林國雄、Alpha Trading、其他 institutional actor、Belief、Memory、Relationship、
  Career persistence 與 Phase2C 均 **DEFERRED / NOT_STARTED**。

## 5.10 Phase 2C.1：Belief Foundation Contract & Architecture（COMPLETE）

### 狀態

- **COMPLETE — DESIGN READY；production behavior unchanged**。
- 本 phase 完成 Belief contract、domain model、information boundary、runtime flow、gap
  audit、state ownership ADR 與 Phase2C roadmap；production Java delta 為 0。
- Phase2B closure 不重開；Kevin、Lao Wang、Black Shark、Yongsheng 的既有 frozen／accepted
  runtime 不接入 Belief。

### 設計決策

- Belief 是 actor-private、bounded、deterministic current inference；Truth、Observation、
  Evidence、Belief、Goal、Memory、Relationship 不混用。
- future chain 是 ActorObservation → Evidence → ActorBeliefState → BeliefView；Goal
  只能取得 immutable read-only view，不取得 mutable state 或 truth comparator。
- mode 採 BELIEF_OFF、OBSERVE_ONLY、GOAL_AWARE；預設 OFF。OBSERVE_ONLY 只記錄
  private belief，不影響 Goal、OrderIntent、OrderBook、帳務、價格或 RNG。
- OrderBook 仍是唯一 matching engine；UserAccount／AccountLedger 仍是唯一 writable
  accounting truth；Goal progress 仍只使用 settled holdings。
- MarketSnapshot、OrderBook public projection 與 event/news delivery 被列為 Phase2C.2
  P1 adapter prerequisites；本 phase 不偷偷把 raw snapshot／Effect 視為 public truth。

### 交付與下一步

- 詳細文件：belief-foundation-contract.md、belief-domain-model.md、
  belief-information-boundary.md、belief-runtime-flow.md、
  phase-2c1-belief-gap-audit.md、adr-belief-state-ownership.md、
  phase-2c-roadmap.md。
- Phase2C.2 建議先做一名 actor 的 OBSERVE_ONLY pure domain／observation slice，完成
  false belief、contradiction、unknown、decay、same-observation-different-actor、
  no-RNG-drift、no-account-mutation 與 Career/Sandbox boundary gate 後，才評估 GOAL_AWARE。
- Memory、Relationship、Attention、PlayerHypothesis、Career persistence、其他 actor 與
  Phase2C.4 之後的正式 behavior activation 均維持 deferred。

## 5.11 Phase 2C.2：Observation Boundary & Belief Observe-only Implementation（IMPLEMENTED）

### 狀態

- **PASS — ACCEPT_OBSERVE_ONLY**；production default 仍為 `BELIEF_OFF`，`GOAL_AWARE` 未啟用。
- 唯一接入 actor 為 `actor.lao_wang`，legacy identity／Trader／Account／OrderBook 不變。
- Phase2C.1 的歷史設計文件仍保留原始「未實作」描述；本節與 Phase2C.2 implementation report 是目前 verified reality。

### 實作邊界

- 建立 bounded、deterministic、immutable Belief domain 與 typed `ActorObservation` projections。
- 以 adapter 將 `MarketSnapshot` 拆成 public market、aggregate public order book、own account、own order、own execution、public event 與 derived market。
- 只在 tick boundary 啟用 Lao Wang `OBSERVE_ONLY`；pre-decision 每 tick 一次 update，settled own events 延後到下一 tick。
- Belief view 在既有 Lao Wang legacy／Phase2B path 前被丟棄，不進 Goal、Tactical、Risk、Execution、UI 或 Career save。
- 保留 Phase2B 的 Legacy／compatibility／goal-aware rollback，以及 Phase2C 的 `BELIEF_OFF`／`OBSERVE_ONLY`；其他 actor 維持原路徑。

### 驗收證據

- baseline：406 tests，0 failure，0 error，2 skipped。
- Phase2C.2 targeted：pure domain、boundary、runtime timing、control-pair parity 全數通過。
- fixed seed support：`42/1001/20260911/987654 × 1500` 與 `987654 × 5000` control-pair 通過；庫存、帳務、價格、訂單 fingerprint 維持一致。
- compile、full Maven test、`git diff --check` 的最終結果記錄於 `docs/implementation/phase-2c2-belief-observe-only-report.md`。

### 下一步限制

本節不啟動 Belief→Goal activation，不開始 Kevin、Black Shark、Yongsheng、Memory、Relationship、Attention、PlayerHypothesis、Career persistence 或任何 GOAL_AWARE behavior。

## 5.12 Phase 2C.3：Lao Wang Belief Characterization & Cognitive Contract Freeze（COMPLETE）

### 狀態

- **PASS — ACCEPT_COGNITIVE_V1**；`OBSERVE_ONLY` 保持 opt-in，`GOAL_AWARE` 仍未啟用。
- 本 phase 只完成 `actor.lao_wang` 的 evidence／belief characterization、bounded diagnostics
  與 cognitive contract freeze；沒有把 Belief 接入 Goal、Tactical、Risk、Execution 或 UI。
- whole engine 分類為 `COHERENT_WITH_MINOR_LIMITATIONS`。pressure saturation、liquidity
  sparsity 與 production contradiction coverage 是 residual risk，不以 P&L 或 hindsight
  自動調參。

### 驗收證據

- formal control pairs：`42/1001/20260911/987654 × 1500`、`987654 × 5000`、
  `987654 × 10000` 全數 parity PASS；每 tick update 一次、duplicate=0、bounded state PASS。
- seed 42 × 1500 Belief／evidence digest replay PASS；wrong belief formal OBSERVED；synthetic
  contradiction/revision/decay fixture PASS。
- cross-proposition effective evidence dominant source 約 `0.724049–0.820755`，沒有 >95%
  single-source collapse；breakout competing beliefs 的 co-active interval 低且無 opposite stance；
  suspicious lock-in 與 short-window oscillation 均為 0。
- 五個 frozen propositions、extractor mapping、update／decay／UNKNOWN／STALE／RETIRED／capacity
  規則記錄於 `docs/architecture/lao-wang-belief-cognitive-v1-contract.md`；完整量測記錄於
  `docs/implementation/phase-2c3-lao-wang-belief-characterization-report.md`。

### 下一步限制

Phase2C.4 只能先做 Controlled Belief→Goal Contract Design；不得由本節自動啟用 GOAL_AWARE，
不得開始 Memory、Relationship、Attention、Career persistence 或其他 actor Belief migration。

## 5.13 Phase 2C.4：Controlled Belief → Goal Contract Design（COMPLETE）

### 狀態

- **PASS_DESIGN — production behavior unchanged；GOAL_AWARE NOT ACTIVATED**。
- 本 phase 只完成 `actor.lao_wang` 的 Belief→Goal contract、GoalThesis／
  GoalEvidenceAssessment／GoalDecision 邊界、runtime flow、gap audit、rollback 與
  Phase2C.5 test/metrics plan；沒有 production Java implementation。
- Cognitive V1 五個 proposition、support/contradiction update、UNKNOWN／STALE／RETIRED、
  saturation 與 sparse-liquidity limitation 仍維持 Phase2C.3 frozen semantics；本 phase
  不調參、不重開 cognitive gate。

### 已選定的架構

- Belief consumer 是老王 actor-specific interpreter，只接 immutable `BeliefView`；
- 採 Option B：Belief 與既有 Tactical continuation signal 進 single composite Goal
  evidence ledger，最後由單一 coordinator 產生一次 `GoalDecision`；
- `GoalDirectionCompatibility` 只保留 Legacy／Phase2B compatibility，不是新 path core；
- Goal persistence 採 consecutive + bounded accumulated window + settled no-progress；
- existing same-direction recreation cooldown 50 ticks 保留，cross-direction 另用 3 stable
  eligible ticks / 8 window；
- `GOAL_SHADOW` 選定為 Phase2C.5 implementation target，但本 phase 沒有新增 mode wiring。

### 邊界與不變量

- Belief 不進 Tactical、Risk、Execution、OrderIntent、OrderBook 或帳務；
- `OrderBook` 仍是唯一 matching engine；`UserAccount`／`AccountLedger` 仍是唯一 writable
  accounting truth；price 只能由實際成交改變；
- Goal progress 仍只使用 settled holdings；不新增 Trader／Account／Portfolio；
- risk pause 仍是 RiskRecoveryPolicy semantics；Belief uncertainty 不得轉成 pause；
- max-pause 只維持 `PAUSED + bounded defensive maintenance + explicit fallback diagnostics`，
  不自動 resume、reverse 或建立 EXIT／forced Goal；
- private Belief／Goal／Thesis／Tactical／Risk state 不進正式 UI／Career save；
- Kevin、Black Shark、Yongsheng、其他 Retail 與其他未核准 actor 不受影響。

### 交付與下一步

交付文件：

- `docs/architecture/belief-goal-contract.md`；
- `docs/architecture/lao-wang-belief-goal-v1-design.md`；
- `docs/architecture/belief-goal-runtime-flow.md`；
- `docs/architecture/phase-2c4-belief-goal-gap-audit.md`；
- `docs/implementation/phase-2c4-belief-goal-design-report.md`。

下一階段只可進入 **Phase2C.5 — Belief→Goal Shadow Implementation & Characterization**：
先做 pure policy、isolated shadow、control-pair parity、wrong-belief、conflict、anti-thrash、
rollback 與 bounded diagnostics；正式 4×1500 + 5000 activation gate 另行處理，不由本節
自動開始。

## 6. Phase 3：Belief 與有限信念

### 目標

讓重要角色依自己的觀察、新聞、記憶和個性形成可能錯誤的信念，而不是讀取全局答案。

### 目前類別／檔案

- MarketSnapshot、BotSignalEngine、AdaptiveBotStrategy。
- ScenarioEventEngine.getEventEffect。
- MarketAnalyzer、OrderBook snapshot、TradeExecuted。

### 新概念

- Belief、BeliefConfidence、ActorObservation、EvidenceRef。

### 遷移方式

- 先把現有分數與 event bias 轉成一種可解釋的 belief evidence，不宣稱為真值。
- 為每名重要角色生成權限裁切的 MarketObservation。
- 以規則式更新器先驗證信心增減，再考慮更複雜模型。

### 相容性

- 舊策略仍可使用原本的數值訊號；新 Belief 先作旁路記錄與可選輸入。
- 不把 Belief 內容送到 Career UI 的角色摘要。

### 測試／驗收

- 角色看不到另一角色未送出的 Order、Portfolio 或未公開 Event。
- 同一公開資訊對不同 Personality 能產生不同 confidence/action。
- 反證出現時 confidence 下降；沒有新證據時可衰減或過期。

### Definition of Done

- 至少一個重要角色會因證據改變判斷，也能保留錯誤判斷結果。

## 7. Phase 4：Memory 與 Relationship

### 目標

使角色記得過去互動與失敗，並以行為權重表達模仿、防備、競爭或信任。

### 目前類別／檔案

- RetailInvestorAI 的成本、連敗冷卻與 peak 欄位。
- AdaptiveBotStrategy 的 arm history、cooldown、peak equity。
- TransactionJournal、MarketLogger。

### 新概念

- Memory、MemoryRetention、Relationship、RelationshipUpdate。

### 遷移方式

- 將局部 cooldown／peak 等欄位保留為策略內部狀態，同時把可研究的結果寫入 Memory。
- 只對可觀察互動建立 Relationship event，不讓角色存取對方全局內心。
- Memory 依 salience、重複證據與時間衰減。

### 相容性

- 不改變帳務和撮合。
- 舊交易歷史仍可讀；新 Memory 使用 transaction id／event id 引用而非複製結算真相。

### 測試／驗收

- 角色能因過去被某種行為誤導而改變日後反應。
- 記憶過期不會刪除已發生的歷史。
- Relationship 不直接強制對方下單或決定價格。

### Definition of Done

- 角色研究時間線能顯示可觀察互動和後果，不會把內心解釋冒充成公開事實。

## 8. Phase 5：玩家觀察、痕跡與注意力

### 目標

讓玩家成為市場的一部分：可透過執行方式管理自己的痕跡，也會被 NPC 逐步觀察和推測。

### 目前類別／檔案

- PersonalAI、PersonalTradeService、PersonalTradeCoordinator。
- OrderBook 的玩家 Order、TradeExecuted。
- StockMarketController 的玩家交易與 UI 更新。

### 新概念

- MarketInfluence、MarketAttention、PlayerHypothesis、PlayerObservation。

### 遷移方式

- 從實際玩家 Order/Trade 建立聚合痕跡，不讀玩家 UI 私有輸入。
- 先加入玩家手動 Hypothesis repository；系統只保存與反饋證據，不自動判對。
- 由每個 NPC 以自己的 observation 建立 PLAYER_* belief。

### 相容性

- 玩家原本限價／市價／快捷交易流程不變。
- 影響力先作旁路統計，不直接改變價格或給玩家能力。

### 測試／驗收

- 玩家大單確實影響 depth consumed、slippage 或 attention 指標。
- 拆單、被動掛單和市價單留下不同可觀察痕跡。
- NPC 只取得聚合市場痕跡，不能讀取玩家未提交計畫。

### Definition of Done

- 玩家可寫「某角色可能在吸籌」並以成交／深度／歷史作證據；另一 NPC 可建立不同解釋。

## 9. Phase 6：Market Intelligence

### 目標

將散落在指標、Tape、OrderBook 查詢和 MainView 的線索整理為事實型市場情報。

### 目前類別／檔案

- MarketAnalyzer、TechnicalIndicatorsCalculator。
- OrderBookSnapshot、OrderBookView、TradeTapeMetrics、InOutTradeWindow。
- MainView 的大單、失衡、訊號與噪音統計。

### 新概念

- MarketIntelligenceSignal、EvidenceBundle、ActorActivitySummary、severity。

### 遷移方式

- 先用 immutable signal 封裝已有計算結果。
- 將每個 signal 綁定時間窗與 evidence id。
- 建立 Career projection 與 Sandbox projection 兩條輸出。

### 相容性

- 既有指標畫面保留。
- 新 Intelligence 不顯示買賣建議或真實角色意圖。

### 測試／驗收

- signal 能由公開資料重建。
- signal 過期、降級、來源不足時能標記不確定，而非補出答案。
- 角色 identification 從未知到疑似再到高信心有可追溯證據。

### Definition of Done

- 玩家能以情報面板開始研究角色，不必先進 Debug。

## 10. Phase 7：Event／News 重詮釋

### 目標

把現有事件效果轉為世界事件、新聞傳播與角色個別解讀，消除固定結果依賴。

### 目前類別／檔案

- ScenarioEventEngine、MarketEventCatalog、MarketEventDefinition。
- StockMarketModel.advanceMarketEventState、getEventEffect。
- Controller 的 maybeTriggerScenarioEvent 與市場事件設定面板。

### 新概念

- MarketEvent、NewsItem、EventLifecycle、SourceReliability、ActorInterpretation。

### 遷移方式

- EventCompatibilityAdapter 先把 Frame/Effect 映射成世界事件與暫時角色效果。
- 新增新聞來源、送達時間、公開範圍、可信度與狀態。
- 將拉高出貨、洗盤吸籌、突破失敗等從 event outcome 改為可由市場互動標記的 StoryTag。

### 相容性

- 保留現有 24 個定義作測試資料或 legacy scenario。
- 不改變 OrderBook 價格形成流程。
- Sandbox 可以手動觸發事件；Career 只能按世界規則觸發或收到新聞。

### 測試／驗收

- Event 不直接呼叫 Stock.setPrice。
- 同一 Event 對不同角色可因 Personality、Portfolio、Expectation 和 News arrival 不同而產生不同意圖。
- News 可以延遲、失真、被忽略或被證偽。

### Definition of Done

- 事件測試驗證的是條件、傳播與反應差異，不是固定漲跌。

## 11. Phase 8：Career 與持續世界

### 目標

將 tick 模擬提升為可保存 20～30 日的交易日與生涯。

### 目前類別／檔案

- StockMarketModel.timeStep、SimulationSpeed。
- GameSettings.save/load。
- TransactionJournal、MarketLogger、CompetitionTracker。

### 新概念

- CareerState、TradingDayState、SaveMetadata、CareerRepository、WorldHistory。

### 遷移方式

- 先定義版本化 domain snapshot，不直接序列化 Swing 或 AI 類別。
- 以收盤邊界保存玩家、六名 NPC、市場、事件、新聞、研究、影響力與關係。
- 第一版 DAY 委託收盤取消，持倉跨日保留。

### 相容性

- GameSettings 繼續保存啟動參數；Career save 使用新的獨立檔案格式。
- 舊的單日啟動仍可從 seed 建立新世界。

### 測試／驗收

- save/load 後資金、持股、成本、歷史、角色 ID、event state 和研究完全一致。
- 相同 seed 與相同輸入可重現相同結果。
- 異常中斷不會產生半份可被讀取的存檔。

### Definition of Done

- Day 1 與 Day 20 的角色、歷史、籌碼和研究狀態能被玩家感受到不同。

## 12. Phase 9：UI 資訊架構

### 目標

讓桌面 UI 的第一視線從「指標／排行」移到「市場／角色／玩家／情報／假設」。

### 目前類別／檔案

- MainView、ControlView、MainViewLayoutBuilder、MainViewPanelFactory。
- MainView 的市場圖表、OrderBook、Tape、參與者表、事件與設定分頁。
- StockMarketController 與 ModelListener callback。

### 新概念

- MarketViewModel、ActorResearchViewModel、NewsViewModel、HypothesisViewModel、PlayerViewModel。

### 遷移方式

- 先加 view model／projection，讓原本元件仍消費現有 callback。
- 分階段把角色摘要、情報與假設加入主 workspace。
- 將真值面板與手動干預移至 Sandbox/Debug workspace。

### 相容性

- 保留圖表、五檔、Tape、下單與風控。
- 保留最小尺寸、EDT、節流、SplitPane 和密集資訊特色。

### 測試／驗收

- 1920×1080 與最小支援尺寸不遮蔽 P0。
- Career 沒有真值欄位；Sandbox 才有 inspector。
- UI 更新不因高頻 tick 阻塞撮合或 EDT。

### Definition of Done

- 玩家主流程可由 Market → Intelligence → Actor → Hypothesis → Order 完成，不需依賴舊競賽頁。

## 13. Phase 10：競賽與舊 Master phase 降級

### 目標

完成 GDD 產品轉向，把 Competition 變成 Career 統計，把舊主力 Master Phase 從正式真相降為相容／Sandbox 工具。

### 目前類別／檔案

- CompetitionTracker、CompetitionStanding、GameDashboardPanel。
- MainForceStrategyWithOrderBook 的 Phase 與 MainForceLimitsPanel。
- ControlView 主力狀態分頁。

### 新概念

- Career milestone、market influence history、actor story history、Sandbox scenario control。

### 遷移方式

- CompetitionTracker 改名或包成 CareerStatisticsService，保留歷史資料轉換。
- MainForce Phase 只作 legacy execution profile；正式 Career 使用 Goal／Strategy。
- 將手動切 Phase、事件指定、完整角色真值明確標記為 Sandbox。

### 相容性

- 舊存檔若存在只含排行／Phase 的資料，提供一次性讀取轉換，不把它偽裝成完整 Career。
- 舊 UI 入口可暫留，但不能讓 Career 流程依賴其真值。

### 測試／驗收

- Career 排行不存在時，玩家仍能以研究、資產、歷史和影響力完成生涯。
- Sandbox 手動干預不會污染正式 Career save。
- 舊競賽統計的回撤計算仍可作 Career 報表，但不控制 NPC。

### Definition of Done

- 新手能理解遊戲目標是研究與市場生存；排行只是結果資料，不再是唯一勝負條件。

## 14. 每階段共同回歸閘門

在任何階段合併前，至少檢查：

- 限價、市價、FOK、部分成交、價格時間優先與取消。
- 凍結現金、凍結持股、成交後資產與不可裸空。
- 事件沒有直接改 Stock 價格。
- NPC 沒有讀取全局真值或未來事件。
- 玩家和 NPC 使用同一 OrderBook 與結算。
- Career 與 Sandbox 沒有資料／UI／存檔洩漏。
- 固定 seed 的重演結果與新舊 adapter 行為可解釋。
- Swing EDT、節流、最小尺寸與長時間 history 上限。
