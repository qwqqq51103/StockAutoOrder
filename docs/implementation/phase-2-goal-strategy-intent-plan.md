# Phase 2A — Goal／Strategy／OrderIntent 分離規劃

> 狀態：Phase 2A 規劃文件；本文件不代表已開始 Phase 2B。
>
> 本階段只完成現況盤點、概念邊界、第一個垂直切片與實作／驗收計畫。未修改任何 `src/main/java` 生產程式、`OrderBook`、`UserAccount`、`AccountLedger`、正式 UI 或 AI 行為。

## 0. 閱讀範圍、證據等級與文件對齊

本文件是提供給專業遊戲企劃、程式設計與 QA 共同審查的 Phase 2A 方案。所有結論都先區分來源：

- **[P] 生產程式事實**：目前 Java 程式已經存在、可由呼叫點或測試驗證的行為。
- **[D] 設計文件事實**：GDD、架構文件、ADR 或 Migration Plan 已明確指定的目標。
- **[I] 分析／建議**：根據 [P] 與 [D] 提出的邊界、取捨或未來做法，尚未是既有程式事實。

### 已讀取的主要來源

- `doc/遊戲企劃書｜第一章：核心定位.md` ～ `doc/遊戲企劃書｜第八章：桌面 UI／UX 與資訊架構設計.md`。
- `docs/gdd/01-core-positioning.md` ～ `docs/gdd/08-desktop-ui-ux-information-architecture.md`。
- `docs/gdd/09-next-phase-gameplay-plan.md`。
- `docs/architecture/current-state.md`、`target-architecture.md`、`domain-model.md`、`migration-plan.md`、`gaps.md`。
- `docs/architecture/decisions/ADR-0001-market-and-information-truth.md`。
- `docs/implementation/phase-1-named-actors-plan.md`、`phase-1b-implementation-report.md`。
- 目前生產程式中的 `StockMarketModel`、`MainForceStrategyWithOrderBook`、`InstitutionalTraderAI`、`MarketBehavior`、`NoiseTraderAI`、`RetailInvestorAI`、`OrderIntent`、`IntentExecutor`、`StrategyPipeline`、`OrderBook`、帳務與投影相關類別，以及既有測試。

`doc/` 的第一至第八章與 `docs/gdd/01-08` 已以 SHA-256 交叉確認為相同內容；本文件以 `docs/gdd/` 與 `docs/architecture/` 的版本作為可追蹤的專案內引用，同時保留使用者指定的 `doc/` 來源語意。

### 本階段工作樹狀態

- **[P] 目前分支**：`codex/phase1-gameplay-spec`。
- **[P] 工作樹已有 Phase 1 未提交變更**：包含命名角色、歸屬與投影相關 Java、測試及 Phase 1 文件；這些變更屬於使用者既有工作，本階段不回復、不清理、不移動。
- **[I] 本文件預期唯一新增的本階段產物**：`docs/implementation/phase-2-goal-strategy-intent-plan.md`。

---

## 1. Objective

### 1.1 本階段要回答的問題

Phase 2A 必須把下列概念從目前混在一起的 AI 程式中拆出可實作、可測試的契約：

1. **Goal**：角色想達成的結果，例如「在合理風險下增加持股」；不是動作、不是價格保證、不是事件名稱。
2. **Strategy**：角色用什麼政策、節奏與執行姿態逼近 Goal；可以輸出零至多個執行意圖。
3. **OrderIntent**：本次決策週期想送出的一筆新委託描述；不是已接受的委託、不是成交、也不等於完整的取消／改單命令。
4. **Order**：已進入 `OrderBook` 的撮合生命週期物件。
5. **Trade**：實際撮合並結算後的結果。

### 1.2 Phase 2A 的輸出

本文件提供：

- 目前所有主要 AI 決策入口與實際呼叫鏈。
- 現有 `OrderIntent` 的 `KEEP／ADAPT／REPLACE` 判定。
- `MainForceStrategyWithOrderBook.Phase` 的語意拆解與未來去向。
- 第一個垂直切片候選比較，以及只選一名角色進入 Phase 2B 的建議。
- Goal、Strategy、Intent、Risk、Account、資訊邊界、投影與事件相容方案。
- Phase 2B 可直接交給工程團隊執行的類別、方法責任、測試、回滾與 Definition of Done。

### 1.3 明確不做的事

- 不建立 Goal Engine、Belief、Memory、Relationship。
- 不把舊 `Phase` enum 改名成 Goal。
- 不一次重寫六名重要角色。
- 不更換唯一的 `OrderBook`、`UserAccount` 或 `AccountLedger` 真相來源。
- 不在 Career 正式投影揭露角色的真實 Goal、Strategy、風控狀態、私有帳戶或未公開委託。
- 不在本文件完成 Phase 2B，不提前修改 Java。

---

## 2. Phase1 Baseline

### 2.1 Phase 1 已建立的可用基礎

**[P]** Phase 1 的實作目標是「Persistent Named Actors／穩定命名角色與歸屬」，不是 Goal／Strategy／Intent 分離。`phase-1b-implementation-report.md` 明確記錄：Phase 1 沒有實作 Goal、Belief、Memory、Relationship 或 Goal Engine。

目前六名重要角色的穩定綁定如下：

| 顯示名稱 | 穩定 `agentId` | 目前生產角色來源 | 目前既有決策路徑 | Phase 2A 解讀 |
|---|---|---|---|---|
| 林國雄 | `actor.lin_guo_xiong` | `MainForceStrategyWithOrderBook` | MainForce 自有 Phase／行為方法 | 高遊戲價值、高遷移風險 |
| Black Shark Capital | `actor.black_shark_capital` | `InstitutionalTraderAI(Type.FOREIGN)` | Institutional 單次方向決策 | 適合簡單相容器，但不如 Kevin 能證明既有 Strategy 邊界 |
| 永盛投資信託 | `actor.yongsheng_investment` | `InstitutionalTraderAI(Type.INVESTMENT_TRUST)` | Institutional 單次方向決策 | 目前不選第一切片 |
| Alpha Trading | `actor.alpha_trading` | 第一個 `MarketBehavior` | 雙邊報價／撤單／市場干預 | 多意圖價值高，但邊界與風險較複雜 |
| Kevin | `actor.kevin` | 第 4 個 `RetailInvestorAI` | `RegimeAwareBotStrategy` → Adaptive pipeline | **推薦第一個技術垂直切片** |
| 老王 | `actor.lao_wang` | 第 3 個 `RetailInvestorAI` | `RegimeAwareBotStrategy`，`CONTRARIAN` | 與 Kevin 共用結構，Phase 2B 不同時處理 |

**[P]** Kevin 與老王保留既有 `RegimeAwareBotStrategy`，分別使用原本的 `BREAKOUT_SCOUT` 與 `CONTRARIAN` 個性；Phase 1 沒有新增第二個 AI 或第二個帳戶。

### 2.2 必須保持不變的市場與帳務基線

下列項目是 Phase 2B 的不可破壞條件：

- **[P] 唯一撮合真相**：`OrderBook` 負責限價、市價、FOK、價格／時間優先、部分成交、取消、保留與解凍。
- **[P] 唯一帳務真相**：`UserAccount` 對外提供帳戶入口，底層 `AccountLedger` 維護可用／凍結資金與持股；不得新增第二份可寫的 Portfolio 或資產帳戶。
- **[P] 價格真相**：`OrderBook.commitFillLocked` 在實際成交後更新股票價格；Goal、Strategy、OrderIntent 都不得直接改價格。
- **[P] 交易真相**：成交由 `OrderBook` 結算、建立交易紀錄，並由 `StockMarketModel.addTransaction` 進行模型側歸檔與 Phase 1 歸屬索引。
- **[P] 隔離真相**：單一 `StockMarketModel`／單一 `OrderBook` 下，所有 AI 共享市場狀態，但各角色只能取得自身可合法取得的帳戶資料與市場觀察。
- **[P] 可重現性**：初始化使用 root seed 與 `childRandom()` 分配；Phase 2B 不得額外消耗隨機數而讓其他角色的既有行為漂移。

### 2.3 Phase 1 的測試基線

`phase-1b-implementation-report.md` 記錄的基線為：

- `mvn -q -DskipTests compile` 通過。
- `mvn -q test`：248 tests、0 failures、0 errors、2 skipped。
- 已涵蓋命名角色註冊、帳戶綁定、同 seed 綁定穩定性、交易歸屬、競賽穩定 key、MainView 命名投影。

**[I] Phase 2B 的驗收比較點**：先以這個基線與 Phase 1 新增測試集合作為回歸門檻；若測試數因新增 Phase 2B 測試上升，應報告完整數字與差異，不得只報 compile 通過。

### 2.4 Phase 1 已知邊界缺口

- **[P]** `TraderSnapshot.extra` 目前仍承載 MainForce phase、Institutional status、Retail bot status；`CompetitionTracker` 會以 `extra` 作為部分 intelligence 描述，`MainView` 也直接顯示 `extra`。
- **[D]** Career 不應暴露真實 Goal／Strategy／Belief／Memory／Portfolio/private order；Sandbox／Debug 才可顯示完整內部狀態。
- **[I]** 因此 Phase 2B 不應把真實 `AgentGoal` 直接塞入 `TraderSnapshot.extra`。Phase 2A 只記錄此缺口與未來 projection 方案，不在本階段修正式 UI。

---

## 3. Current AI Decision Architecture

### 3.1 一個 tick 的實際總流程

**[P]** `StockMarketModel.runSimulationTick()`（約 `StockMarketModel.java:939-1031`）目前的順序是：

```text
更新時間／K 線／事件框架
        ↓
MarketBehavior（市場造市與背景流動性）
        ↓
NoiseTraderAI
        ↓
InstitutionalTraderAI（FOREIGN／INVESTMENT_TRUST／DEALER）
        ↓
executeRetailInvestorDecisions()
        ↓
MainForceStrategyWithOrderBook.makeDecision()
        ↓
OrderBook.processOrders(stock)
        ↓
通知、交易紀錄、分析器、庫存／資產驗證
```

這表示目前並不是單一統一的「Observation → Belief → Goal → Strategy → Intent」管線，而是多種 legacy actor pipeline 依序把命令送進同一個撮合器。

### 3.2 `StockMarketModel` 的協調責任

**[P]** `StockMarketModel` 同時做了以下幾類工作：

- 初始化市場、帳戶、AI、隨機數與 Phase 1 named actor binder（約 `StockMarketModel.java:753-801`）。
- 在事件 frame 改變時呼叫 `refreshEventOrders()`，依 actor 身分取消受影響的舊單（約 `351-374`）。
- 建立 `TraderSnapshot`、注入 `agentId`、`publicDisplayName`、`role` 與 legacy `extra`（約 `520-685`）。
- 建立共用 `BotMarketFrame`（約 `1382-1399`），再為每個零售角色建立只含自身資產欄位的 `MarketSnapshot`（約 `1401-1409`）。
- 在同一 tick 內呼叫各 actor；目前部分 actor 直接持有 `OrderBook` 與 `Stock`。

**[I]** 這個類別可以暫時保留作為 tick orchestrator，但 Phase 2B 必須把「建立 context／觸發 coordinator／提交 intent／事後計算 progress」與「帳務、撮合、價格」明確分離，不能再讓 Goal 直接進入 `OrderBook`。

### 3.3 MainForce：`林國雄` 的實際呼叫鏈

```text
StockMarketModel.runSimulationTick()
  → mainForce.makeDecision()
     → 管理舊單／過期單
     → reactToMarketEvent()（可能直接產生買賣行為）
     → 讀取價格、SMA、RSI、波動、趨勢、tape、牆與撮合模式
     → 自動轉換 Phase，或尊重 manualLock
     → Phase 行為（吸籌／拉抬／出貨／洗盤／待機）
     → legacy momentum／mean reversion／value／risk／target/FOK 行為
     → submitTrackedLimitOrder()
        → executeIntent(OrderIntent)
           → StrategyPipeline.standard()
              → AccountRiskPolicy
              → IntentExecutor
                 → OrderBook
```

**[P]** `MainForceStrategyWithOrderBook.java:26-145` 的物件同時持有 `OrderBook`、`Stock`、`UserAccount`、target／cost、random、phase、風控與掛單年齡設定。`makeDecision()` 約在 `480-879`，Phase 行為約在 `596-759`，操作 helper 約在 `884-1309`。

**[P]** 這條鏈雖然部分新委託已經通過 `OrderIntent` 與 `IntentExecutor`，但 MainForce 的決策物件仍直接擁有市場、帳戶與撮合器，因此 `OrderIntent` 在此只是底層橋接，不代表已完成 Domain Separation。

### 3.4 Institutional：Black Shark、永盛與 Dealer 的實際呼叫鏈

```text
StockMarketModel.runSimulationTick()
  → InstitutionalTraderAI.makeDecision()
     → cooldown／stale order cancellation
     → getEventEffect(type.eventRole, displayName)
     → 趨勢、均值、K 線、事件、隨機分數
     → 依 position／cash ratio 限制數量
     → 市價或限價選擇
     → executeIntent(OrderIntent.market/limit())
        → StrategyPipeline → AccountRiskPolicy → IntentExecutor → OrderBook
```

**[P]** `InstitutionalTraderAI.java:16-35` 的 `Type` 是 `FOREIGN`、`INVESTMENT_TRUST`、`DEALER`；`makeDecision()` 約 `60-121` 是一個每次最多做一個方向選擇的 legacy pipeline。每個 institutional actor 在建構時都有自己的 `UserAccount`，但沒有明確 `AgentGoal` 或 `ExecutionStrategy` 物件。

**[I]** 它比 MainForce 容易包裝，但若第一個切片只包裝一個「分數 → 單筆委託」的 actor，會較難證明 Strategy 與既有 Bot policy 的分界；它可作為第二個低風險遷移對照。

### 3.5 `MarketBehavior`：Alpha Trading 的實際呼叫鏈

```text
StockMarketModel.runSimulationTick()
  → MarketBehavior.marketFluctuation()
     → drift／shock／mean reversion／time／event
     → order imbalance／技術指標／momentum／volume sentiment
     → 建立 bid／ask 報價
     → 可能送出雙邊 limit OrderIntent
     → 依距離與中價取消自身舊單
     → 更新內部 trend／mean（不直接設定 Stock price）
```

**[P]** `MarketBehavior.java:125-471` 是報價／流動性引擎，`369-385` 可同時送買賣限價單，`394-431` 會取消偏離中價的舊單。它也有約 `482-816` 的買賣、市價與 FOK helper。

**[I]** Alpha 是很好的未來多意圖垂直切片，但它的目標可能同時是提供流動性、調整庫存與回應市場，不適合在尚未定義取消／改價／多層掛單命令以前作為第一個 Goal slice。

### 3.6 Noise：背景交易者的實際呼叫鏈

```text
StockMarketModel.runSimulationTick()
  → NoiseTraderAI.makeDecision()
     → event pause／cooldown／top bid-ask
     → hit-rate／trend bias／frequency／volume／chase／market probability
     → 可能取消自身遠單
     → 買／賣 market 或 limit OrderIntent
        → IntentExecutor → OrderBook
```

**[P]** `NoiseTraderAI.java:110-258` 以增加成交量與價格波動為目的，是背景角色，不是 Phase 2B named actor 的目標。

### 3.7 Retail／Kevin 的主要呼叫鏈

目前要特別區分兩條容易混淆的 Retail 路徑。

#### A. `StockMarketModel` 實際使用的 Bot 路徑

```text
StockMarketModel.executeRetailInvestorDecisions()
  → maintainRetailOrders()
  → 建立一次共用 BotMarketFrame
  → selectAggressiveOpportunityBots()
  → 每個 RetailInvestorAI 建立自己的 MarketSnapshot
  → RegimeAwareBotStrategy.decide()
     → AdaptiveBotStrategy.decide()
        → 更新上一輪學習／features／scores
        → BotRiskManager.plan()
        → SmartOrderPlanner.plan()
           → BotDecision(BUY／SELL／HOLD, type, ratio, offset, confidence, reason)
  → RetailInvestorAI.executeBotDecision()
     → context bind／取消過期單
     → openOrderCount >= 3 或 HOLD／低 confidence 時不送單
     → 數量 hard limit／account guard
     → BotDecision → OrderIntent.market／fok／limit
     → executeIntent()
        → StrategyPipeline → AccountRiskPolicy → IntentExecutor → OrderBook
```

**[P]** 協調入口約 `StockMarketModel.java:1267-1298`；共用 market frame 約 `1382-1399`；每名角色的 snapshot 約 `1401-1409`。`RetailInvestorAI.executeBotDecision()` 約 `1244-1303`，是 Kevin 目前實際進入 OrderIntent 的主要入口。

#### B. `RetailInvestorAI.makeDecision(stock, orderBook, model)` 的 legacy 路徑

**[P]** `RetailInvestorAI.makeDecision()` 仍存在，會讀取價格、SMA、RSI、波動、MACD、KDJ、配置、停損／止盈與 `StrategyProfile`。但目前 `StockMarketModel` 的主 tick 使用的是上面的 Bot 路徑，而不是直接呼叫這個 legacy 方法。

**[I]** Phase 2B 的 adapter 必須明確標示「包裝哪一條路徑」。本方案只包裝 Kevin 實際使用的 `RegimeAwareBotStrategy → AdaptiveBotStrategy → BotDecision` 路徑；不把兩條 Retail 決策路徑合併，不讓同一 tick 同時執行兩次。

### 3.8 事件在目前決策架構中的位置

```text
ScenarioEventEngine.advance()
  → 產生／更新 active EventFrame
  → frame.effect(role, identity)
  → StockMarketModel.refreshEventOrders()
  → 各 AI 在自己的 makeDecision/decide 中讀取 Effect
  → 影響分數、方向、活性、數量、攻擊性、spread 或 cooldown
  → 仍由 OrderBook 實際撮合與結算
```

**[P]** `ScenarioEventEngine.java:51-108` 的 `Effect` 是依角色／身分範圍產生的輸入，不是直接改價格或帳戶的腳本。`MarketEventDefinition` 也明確把 event bias 限定為影響決策，不直接改市場價格。

**[I]** Phase 2B 將 Effect 視為 Strategy context 的外部輸入，不把新聞標題、event effect 或故事標籤轉成 Goal；事件只能改變「做法與時機」，不得直接宣告 Goal 完成。

---

## 4. Current Concept Mixing Matrix

| 概念 | 正確責任 | 目前落點 | 目前混用 | Phase 2 處置 |
|---|---|---|---|---|
| Goal | 想達成的結果 | MainForce Phase、BotRiskManager target position、各 AI 隱含的 position／cash ratio | 目標、行為姿態、故事語意與超時條件混在一起 | 新增最小 `AgentGoal`，先只服務一名 actor |
| Strategy | 達成結果的方法 | `AdaptiveBotStrategy`、`RegimeAwareBotStrategy`、MainForce `makeDecision()`、Institutional score、MarketBehavior quote engine | 策略同時讀帳戶、持有 OrderBook、執行委託、管理撤單 | 以 `ExecutionStrategy` 契約包住既有政策；不重寫所有 policy |
| Risk shaping | 是否適合、數量與防守限制 | `BotRiskManager`、MainForce 風控、Retail hard limit | 有些風控在策略內，有些在 actor，有些在 AccountRiskPolicy | 保留分層；最終經濟閘門不能繞過 |
| OrderIntent | 此輪要送出的新委託描述 | `OrderIntent` record、`BotDecision` 轉換、各 AI helper | 有時被當成完整 command；缺乏取消／改單／批次語意 | `ADAPT`；保留單筆 NEW ORDER，補 context／adapter |
| Order | 已進 OrderBook 的委託及生命週期 | `OrderBook`、open order map、reserved funds/stocks | actor 直接管理與 Intent 混在同一方法 | 由 OrderBook 保持唯一生命週期真相 |
| Trade | 實際成交與結算 | `OrderBook.commitFillLocked`、`Transaction`、journal | 某些 status/log 可能把 accepted 當成 executed | Goal progress 只讀實際 fill／settlement |
| Portfolio | 角色目前資產狀態 | 沒有獨立 Portfolio；`UserAccount`／`AccountLedger` | 若新增 Goal portfolio 容易形成第二真相 | 不新增；以 snapshot/read model 讀既有帳戶 |
| MainForce Phase | legacy state machine／行為標籤 | `Phase` enum、manual lock、transition | 同時像 Goal、Strategy、tactic、story label | 不改名；保留 compatibility label，逐步拆出 |
| Event | 外部市場情境與角色影響 | `ScenarioEventEngine`／`Effect` | 可能被誤當作角色的意圖或保證劇情 | 只作輸入；故事結果由市場實際結果產生 |
| Public projection | 玩家能看到的有限證據 | `TraderSnapshot`、`extra`、Competition、MainView | `extra` 仍可能暴露內部 phase/status | Phase 2B 不新增 private Goal 到 public projection |
| Debug projection | 開發者／Sandbox 可看的真實狀態 | 目前沒有完整獨立 projection | debug 與 Career 邊界尚不完整 | 規劃獨立 read model，非 Phase 2B 必做 |

### 4.1 最重要的分離規則

```text
Goal ≠ Strategy ≠ OrderIntent ≠ Order ≠ Trade
Portfolio／Account = 已結算且可查驗的資產真相
Event ≠ Goal
Phase ≠ Goal
accepted order ≠ filled trade
```

---

## 5. Existing OrderIntent Audit

### 5.1 目前結構與真實責任

**[P]** `StockMainAction.model.strategy.OrderIntent` 目前是 31 行左右的 record：

```java
OrderIntent(OrderSide side, OrderType type, int quantity, double price, String reason)
```

它目前具備：

- `side`、`type` 不可為 null。
- 數量必須為正數。
- 非 market order 的 price 必須為正且有限；market price 使用 0。
- `market`、`limit`、`fok` 靜態 factory。
- 本身不碰帳戶、不碰價格、不碰 OrderBook。

**[P]** `IntentExecutor.java:10-30` 才把 Intent 轉成 `OrderBook.marketBuy／marketSell／submitFok／submitLimitOrder`；`StrategyPipeline.java:7-29` 先通過標準 `AccountRiskPolicy`。

### 5.2 Verdict：`ADAPT`

| 判定 | 結論 | 理由 |
|---|---|---|
| `KEEP` | 不足 | 原 record 可作低層單筆新委託，但不能直接承擔 Phase 2 的生命周期、來源追蹤、多意圖與取消／改單語意。 |
| **`ADAPT`** | **採用** | 保留目前 record 與 executor 相容性，把它固定為「一筆 NEW ORDER 的低層 intent」，用 adapter／envelope 承接 Goal、Strategy 與 trace metadata。 |
| `REPLACE` | 不建議 | 會破壞既有 MainForce、Institutional、MarketBehavior、Noise、Retail 與測試的既有入口；也會把 migration 風險集中到撮合與帳務邊界。 |

### 5.3 Phase 2B 中保留的語意

Phase 2B 的 `OrderIntent` 只代表：

> 由某個 Strategy 在本決策週期產生、尚未代表接受或成交的單筆新委託請求。

它不代表：

- Goal 已達成。
- OrderBook 已接受。
- 帳戶已扣款或持股已增加。
- 一定會成交。
- 可以取消、改價、替換或掃單。

### 5.4 缺口與處理方式

目前 record 缺少：

- 穩定 intent id、decision cycle、created tick。
- owner actor id、goal id、strategy id、source。
- time-in-force、有效期限、最大滑價、重報價策略。
- `CANCEL`、`REPLACE`、`CANCEL_ALL`、`WAIT`、`HOLD`、批次或多層 order plan。
- accepted／rejected／partial／filled／cancelled／expired 的生命周期。

**[I] Phase 2B 建議**：不立即擴大 record，以免改變既有所有 caller 的資料契約。採用外部 `IntentEnvelope`／`DecisionTrace`（名稱可在 Phase 2B 實作時確認）承載 `agentId`、`goalId`、`strategyId`、tick 與 debug trace；底層 `OrderIntent` 保持單筆 NEW ORDER。未來真正需要取消／改單的 actor 出現時，再設計獨立的 `ExecutionIntent` 或 `OrderCommand`，不要把所有 command 硬塞進此 record。

### 5.5 與 `BotDecision` 的關係

**[P]** `BotDecision` 包含 `BUY／SELL／HOLD`、`OrderType`、quantity ratio、price offset、confidence、reason；它比 `OrderIntent` 更接近「策略決策輸出」，但仍把策略信心與執行參數混在一起。

建議關係：

```text
BotStrategy / AdaptiveBotStrategy
        → BotDecision（legacy decision，暫不改名）
        → BotDecisionToOrderIntentAdapter
        → 0 或 1 個 OrderIntent
```

- `HOLD`、低 confidence、風控拒絕前的 no-action：輸出空清單。
- `BUY／SELL`：依現有 type／price offset／數量規則建立一筆 Intent。
- adapter 不呼叫 OrderBook，不扣帳，不修改 Stock。
- accepted、partial、fill、cancel 等結果仍回到既有 gateway／OrderBook。

---

## 6. Legacy MainForce Phase Audit

### 6.1 目前 enum 與狀態

**[P]** `MainForceStrategyWithOrderBook.java:59` 的私有 enum 為：

```text
待機（IDLE）／吸籌（ACCUMULATION）／拉抬（PUMP／MARKUP）
出貨（DISTRIBUTION）／洗盤（SHAKEOUT／WASH）
```

`getPhaseName()` 約 `95-102` 會在 event active 時優先回傳事件 label，否則回傳 phase name；`setManualPhase()` 約 `267-318` 支援中英文 phase 名稱與 manual lock。

### 6.2 Phase 語意拆解

| 舊 Phase | 目前實際做的事 | 主要混用 | Phase 2 目標語意 | 建議未來去向 |
|---|---|---|---|---|
| 待機／IDLE | 偶爾以小量偵測性買入；也可能執行 legacy 機率策略 | 無目標、hold posture、低頻 tactic、UI label | 沒有 active Goal，或 Goal 暫停等待資訊／風控 | 不作 Goal enum；可映射為 coordinator 的 no-active／PAUSED projection |
| 吸籌／ACCUM | 三層低於現價的限價買單、撤遠單、受庫存與風險限制 | 增持結果、被動層疊策略、撤單政策 | 若目標是增加持股，可是 `BUILD_POSITION` Goal；三層掛單是 Strategy | Goal `BUILD_POSITION` + layered/passive execution strategy |
| 拉抬／MARKUP | 市價或近價買入、撤近距離賣單、依強流量提高攻擊性 | 故事語意、價格影響期待、aggressive execution posture | 不能當成「保證把價格拉高」的 Goal | 初期保留 legacy behavior label；未來拆為 aggressive demand tactic 或由實際市場結果產生故事標籤 |
| 出貨／DISTRIBUTE | 三層高於現價的賣單、撤遠單、 inventory 減少後回待機 | 減持結果、分批策略、退出條件 | 可映射為 `REDUCE_POSITION` Goal | Goal `REDUCE_POSITION` + passive distribution strategy |
| 洗盤／WASH | FOK 或限價賣出，依趨勢、內外盤與 timeout 轉回吸籌 | tactic、故事 label、價格壓力、相位轉移 | 不是「一定產生洗盤故事」的 Goal | 保留 legacy tactic／debug label；Pump／Shakeout／BullTrap 由市場結果與玩家觀察推導 |

### 6.3 目前轉換條件不是 Goal 完成條件

**[P]** `makeDecision()` 約 `527-594` 使用價格與 SMA 偏離、trend、外盤不平衡、庫存、tick age、timeout 等條件轉換 phase；例如：

- IDLE 在低於 SMA 或高於 SMA 且有庫存時進入不同 phase。
- ACCUM 達到最小 tick、庫存與趨勢條件後進 MARKUP；timeout 可回 IDLE。
- MARKUP 達到最小 tick 且價格接近 target 或 timeout 後進 DISTRIBUTE／IDLE。
- DISTRIBUTE 庫存降低後回 IDLE，也可能因下跌與 imbalance 進 WASH。
- WASH 依價格與 timeout 回 ACCUM 或 IDLE。

這些是內部有限狀態機的 transition，不是「實際持股目標已由成交完成」的證明。

### 6.4 不得採用的錯誤遷移

禁止以下做法：

1. 把 `Phase` enum 直接重新命名為 `GoalType`。
2. 看到 `MARKUP` 就宣告「價格上漲 Goal 完成」。
3. 看到 `WASH` 就在劇情系統寫入「洗盤事件已發生」。
4. 以送出三層掛單的數量當成 Goal progress。
5. 以一次無成交、拒單或撤單當成 Goal failed。

### 6.5 正確的未來相容映射

```text
legacy Phase／profile／風控結果
        ↓ compatibility projection
AgentGoal（只描述 desired outcome）
        ↓ legacy execution adapter
Strategy（被動／積極／洗盤等做法）
        ↓
OrderIntent（一筆或多筆 NEW ORDER）
```

`Phase` 可以在 Sandbox／Debug 或 legacy public behavior label 中暫時存在，但不可以成為新的 Goal 唯一真相。

---

## 7. Proposed Domain Boundary

### 7.1 目標架構

```text
外部市場觀察／事件 Effect／角色自身帳戶 snapshot
                         │
                         ▼
                 AgentGoalCoordinator
                 （管理一名 actor 的目標）
                         │ AgentGoal + progress
                         ▼
                  ExecutionStrategy
              （只決定如何執行，可 0..N）
                         │
                         ▼
                 OrderIntent / IntentEnvelope
              （只描述 NEW ORDER，尚未成交）
                         │
                         ▼
               AccountRiskPolicy／Risk Gateway
                         │
                         ▼
                    IntentExecutor
                         │
                         ▼
                      OrderBook
                         │
              accepted／rejected／partial／filled
                         │
                         ▼
          UserAccount／AccountLedger／Transaction
                         │
                         ▼
                GoalProgressEvaluator
```

### 7.2 各層硬邊界

#### Goal 層

- 描述 desired outcome，不描述一個具體 order。
- 可以知道自己的 owner、標的、目標量、期限／風控約束與狀態。
- 不持有 `OrderBook`、`UserAccount`、`Stock`、隨機數或可寫 Portfolio。
- 不直接讀其他 actor 的私有資料。

#### Strategy 層

- 輸入一個受約束的 `ExecutionContext`。
- 根據 Goal、觀察、個性、風控預算與事件 Effect 產生零至多個 `OrderIntent`。
- 不進行撮合、不結算、不直接更新價格、不直接取消 OrderBook 委託。
- 可以做 HOLD／等待；HOLD 表示輸出空集合，而不是送一個假單。

#### Intent／Gateway 層

- Intent 是 declarative request。
- Gateway 做最後的帳戶／風控／數量／可用資源檢查。
- `IntentExecutor` 是唯一把 Intent 轉為既有 `OrderBook` 呼叫的轉接點。
- OrderBook 絕不接受 Goal 或 Strategy private state。

#### Settlement／Progress 層

- 只以實際成交與帳務結算更新資產與 Goal progress。
- accepted order、reserved cash、open order 不算已完成持股。
- 部分成交只推進對應數量，剩餘未成交仍是 execution state。

### 7.3 為什麼不在 Phase 2A 建立完整 Goal Engine

**[I]** 目前只有一個 named actor 會進入第一個 Goal slice，且尚無 persistence／load-save／跨 actor goal dependency；先建立一個可驗證的 coordinator 與 progress evaluator，比建立泛用全域 Goal Engine 更能降低 migration risk。待第二、第三名角色證明不同 lifecycle、multi-intent 與 persistence 需求後再抽象成全域 engine。

---

## 8. Goal Ownership

### 8.1 誰擁有 Goal

**[I] 建議**：每一個 named actor 有一個 `AgentGoalCoordinator`，負責：

1. 以穩定 `agentId` 代表 owner。
2. 建立或切換該 actor 的 active Goal。
3. 將 progress evaluator 的結果套回 Goal state。
4. 在 Goal 已完成、被中止、被風控暫停時，決定下一個 execution context 是否可以產生 intent。

`AgentGoal` 自身只負責資料不變性與合法狀態轉移；coordinator 才是依 tick／事件／legacy policy 協調的 application boundary。

### 8.2 最小 Goal vocabulary

Phase 2B 建議只使用兩種有實際經濟意義的目標：

- `BUILD_POSITION`：在既定風控約束內，讓該 actor 的結算持股相對 baseline 增加。
- `REDUCE_POSITION`：在既定風控約束內，讓該 actor 的結算持股相對 baseline 減少。

`OBSERVE` 不建議作為永久 Goal；沒有 active Goal 或 Goal `PAUSED` 已足夠表示觀望。`EXIT` 可由 `REDUCE_POSITION` 的 target 0 表達，避免第一版多一個幾乎相同的 enum。

### 8.3 Goal 的最小欄位

建議模型（名稱可在 Phase 2B 實作前再定稿）：

| 欄位 | 必要性 | 語意 | 不應承載 |
|---|---|---|---|
| `goalId` | 必要 | 單一 Goal 的穩定識別 | Order id |
| `ownerAgentId` | 必要 | Phase 1 的 named actor id | 顯示名稱替代品 |
| `symbol` | 必要 | 目前單一股票標的 | 市場全域狀態 |
| `GoalType` | 必要 | `BUILD_POSITION`／`REDUCE_POSITION` | `ACCUM`／`WASH` 等 tactic |
| `targetDeltaShares` | 必要 | 相對 activation baseline 的目標股數 | 保證成交價、未來價格 |
| `baselineSettledShares` | 必要 | 啟用 Goal 時的已結算持股基準 | pending order |
| `priority` | 可選 | 同一 actor 未來多 Goal 時的優先序；Phase2B 固定單一 active | global ranking |
| `constraints` | 可選 | 時限、最大價格偏離、單次數量上限等 | 帳戶餘額的第二份副本 |
| `state` | 必要 | lifecycle 狀態 | MainForce phase |
| `created／activated／updatedTick` | 必要 | 可追蹤 lifecycle | wall-clock 當作市場真相 |
| `reasonCategory` | 可選 | debug／trace 的非私密分類 | 真實心理敘事 |

### 8.4 Goal lifecycle

```text
CREATED → ACTIVE ⇄ PAUSED
              │       │
              ├→ COMPLETED
              ├→ ABORTED
              └→ FAILED（只限明確的終止條件）
```

規則：

- `CREATED → ACTIVE`：目標已被 coordinator 正式納入本 actor 決策。
- `ACTIVE ↔ PAUSED`：風控、事件、冷卻、資訊不足或策略暫不執行；不代表失敗。
- `ACTIVE → COMPLETED`：只有實際結算的 progress 達到 target 才能完成。
- `ACTIVE／PAUSED → ABORTED`：角色策略明確放棄目標或新一輪生涯狀態取消它。
- `ACTIVE／PAUSED → FAILED`：只給明確且不可繼續的 domain 終止條件，例如 target invalidated 或 expiry policy；單次拒單、無成交、撤單、部分成交不得直接使用此狀態。
- terminal state 不可回到 ACTIVE；要重新追求必須建立新 `goalId`。

### 8.5 Progress 來源

**[I]** Progress evaluator 應以 `Transaction`／實際 fill attribution 與 settlement 後的 account snapshot 計算：

- `BUILD_POSITION`：只累積該 actor、該 symbol 的實際買入成交量，或用結算持股相對 baseline 的正向增量核對。
- `REDUCE_POSITION`：只累積該 actor、該 symbol 的實際賣出成交量，或用結算持股相對 baseline 的減量核對。
- rejected／unfilled／cancelled order：progress = 0。
- partial fill：只增加已成交量。
- pending／frozen cash／frozen stock：不是完成 progress。
- 若有同一 actor 的外部手動交易或其他策略，必須先在產品規格決定是否計入；Phase 2B 建議只允許 coordinator 管理的這一條 execution stream 計入，避免歸因含糊。

---

## 9. Portfolio／Account Boundary

### 9.1 唯一資產真相

**[D][P]** `UserAccount`／`AccountLedger` 是唯一資金與持股真相；架構文件也要求禁止新增第二份可寫的 Portfolio。Phase 2B 不得建立 `AgentPortfolio`、`GoalPortfolio` 或「為了計算 progress 而複製一份持股」。

### 9.2 建議的讀取方向

```text
UserAccount／AccountLedger
       ├─ available cash／frozen cash
       ├─ available stocks／frozen stocks
       ├─ settled holdings／average cost 等既有資訊
       └─ AccountSnapshot（唯讀）
                ↓
      GoalProgressEvaluator
```

Goal 只保存 activation 時必要的 baseline 與 target；目前資產由 evaluator 即時讀取。如此可以避免：

- Goal 狀態與帳戶狀態各自遞增而不一致。
- intent accepted 就錯誤增加「虛擬持股」。
- 取消、部分成交、解凍後兩份狀態分歧。

### 9.3 帳戶與 execution 的邊界

- Strategy 可以讀取 owner 自身的 `AccountSnapshot`，用來判斷是否能提出合理 intent。
- Risk gateway 仍須重新以即時帳戶檢查，不信任 Strategy 傳入的可用金額。
- `OrderBook` 仍負責 reserve／unreserve 與 settlement；Goal 不得先行扣資產。
- Goal progress 的 `actualFilledDelta` 應可由交易紀錄與帳戶 snapshot 互相核對。

---

## 10. Strategy Ownership

### 10.1 `ExecutionStrategy` 契約

**[D]** Target architecture 已定義 Strategy 可產生一至多個 `OrderIntent`；**[I]** Phase 2B 建議落成最小契約：

```java
interface ExecutionStrategy {
    List<OrderIntent> decide(ExecutionContext context);
}
```

契約語意：

- `List.of()` = HOLD／等待／風控暫停／沒有符合條件的 order。
- 一筆 = Kevin Phase 2B 的相容輸出。
- 多筆 = 未來 MainForce layered accumulation、Alpha 雙邊 quote、分批／掃單方案。
- list 內每一筆仍是獨立 NEW ORDER Intent；多筆不代表任何一筆已成交。
- strategy 不接受 `OrderBook` 寫入權，不接觸結算 API。

### 10.2 `ExecutionContext` 建議內容

`ExecutionContext` 應是一個唯讀、已完成資訊分層的 context，建議包含：

- `ownerAgentId`。
- owner 自己的 `MarketSnapshot`／合法 market frame。
- owner 自己的 `AccountSnapshot`。
- active `AgentGoal` 的 public-to-owner view。
- `BotPersonality` 或穩定 personality config。
- current `MarketEventDefinition.Effect`（若有）。
- tick、seed stream／decision cycle metadata。
- 既有 strategy config、risk budget 或 execution preference。

不包含：

- 其他 actor 的帳戶、目標、策略內部 bandit state、open orders 或未公開訊息。
- 可直接呼叫的 `OrderBook`、`UserAccount` mutation、`Stock.setPrice`。
- 一個「全知市場快照」把所有私人欄位塞在同一物件。

### 10.3 既有類別的責任重新命名

| 目前類別／方法 | Phase 2A 建議理解 | 不應誤稱為 |
|---|---|---|
| `AdaptiveBotStrategy` | legacy policy／decision policy，含 contextual learning | Goal |
| `RegimeAwareBotStrategy` | 對 Adaptive 的 legacy profile wrapper | Goal Engine |
| `BotPersonality` | 穩定偏好／風格輸入 | Goal |
| `BotRiskManager` | strategy 內的風控 shaping／target gap planner | AccountLedger |
| `SmartOrderPlanner` | 將 risk plan 轉成執行參數的 legacy planner | OrderBook |
| `BotDecision` | policy 的 intermediate decision | canonical OrderIntent |
| `RetailInvestorAI.executeBotDecision` | legacy execution bridge／account-bound adapter | Goal owner |
| `IntentExecutor` | canonical OrderIntent → OrderBook gateway | Strategy |

### 10.4 Strategy 可以輸出幾筆

**Phase 2B（Kevin）**：0 或 1 筆，保留目前 `BotDecision` 的行為。

**Target contract（不等於 Phase 2B 已實作）**：0 至多筆。介面先支援多筆，是為了避免未來每個 actor 都重新改契約；但不能藉此在第一切片同時引入多層委託、批次取消或新的撮合語意。

---

## 11. Intent Ownership

### 11.1 誰可以建立 Intent

- Strategy 或明確的 Strategy adapter 建立 `OrderIntent`。
- `BotDecisionToOrderIntentAdapter` 只做欄位轉換與合法性保護。
- `IntentExecutor` 可以消費 Intent，但不應反向產生策略意義。
- OrderBook 只接收經風控核准的低層 order command，不理解 Goal／Strategy。

### 11.2 Phase 2B 的 action scope

| 行為 | Phase 2B Kevin | 理由 |
|---|---:|---|
| `BUY`／`SELL` limit | 支援 | 現有 `BotDecision` 與 OrderIntent 已支援 |
| market buy／sell | 支援 | 現有 executor／OrderBook 已有語意 |
| FOK | 支援 | 現有 Bot path 已有選擇與 OrderBook FOK |
| HOLD／WAIT | 支援，輸出空 list | 不製造假委託 |
| cancel one | **不新增 Intent** | 目前由 Retail order maintenance／OrderBook 直接處理 |
| cancel all | **不新增** | 需獨立 command 與權限／生命週期語意 |
| replace／requote | **不新增** | 需定義 parent order、保留資源與 race semantics |
| layered multiple orders | **不在 Kevin 實作** | 介面保留 0..N，但 legacy BotDecision 只輸出 0..1 |
| sweep／分批執行計畫 | **不新增** | 尚無 ExecutionPlan／批次生命週期 |

### 11.3 未來的 `ExecutionIntent`／`OrderCommand`

當 MainForce 或 Alpha 需要在同一決策週期表達「保留現有單、撤其中幾筆、再掛多層、某層成交後重報」時，單一 `OrderIntent` 不夠。屆時再引入下列其中一種明確模型：

- `ExecutionIntent`：包含 `SUBMIT`、`CANCEL`、`REPLACE`、`WAIT` 等動作與子 intent。
- `OrderCommand`／`ExecutionPlan`：把 order lifecycle command 與新單 payload 分離。

這是後續設計，不是 Phase 2B 的 production change。

---

## 12. Risk Boundary

### 12.1 三層風控現況

目前至少有三個不同層次：

1. **策略風控 shaping**：`BotRiskManager.plan()` 依 equity、position、drawdown、stop loss、cooldown、regime、target gap 決定 risk plan。
2. **角色／策略 hard guard**：`RetailInvestorAI.maxBotBuyQuantityWithinHardLimit()` 與各 actor 自己的 cash／stock／quantity 上限。
3. **最後經濟閘門**：`AccountRiskPolicy` 與 `OrderBook` 的 available cash／stock、reserve、slippage、FOK／market liquidity 與 settlement。

### 12.2 建議邊界

```text
Goal：只描述 desired outcome
Strategy／BotRiskManager：建議是否行動、方向、大小與姿態
AccountRiskPolicy：最後可用資產與基本合法性
OrderBook：保留、撮合、成交、取消、解凍、結算
```

- Goal 可以因風控進入 `PAUSED`，但風控不得把未成交 intent 當 progress。
- Strategy 可以輸出 HOLD 或少量 intent，但不能繞過 final gateway。
- `AccountRiskPolicy` 不應知道角色的真實心理、Goal 故事或 event title。
- `OrderBook` 不應被傳入 Goal／Strategy private state。

### 12.3 Phase 2B 對既有雙重 hard guard 的處理

**[I]** Phase 2B 不要順便重構 `RetailInvestorAI` hard limit 與 `AccountRiskPolicy` 的重疊。先保留現有 guard，將它們納入測試契約：

- adapter 不能因轉換而放大數量。
- Strategy output 仍要經 `AccountRiskPolicy`。
- OrderBook reserve／settlement 是最終防線。
- 後續若要統一 guard，另開風控 migration task，避免 Goal/Strategy migration 與帳務邏輯同時變動。

---

## 13. Information Boundary

### 13.1 Phase 2B 的資訊分類

| 資料 | Kevin 可讀 | 其他 actor 可讀 | Career 玩家可見 | Sandbox／Debug 可見 |
|---|---:|---:|---:|---:|
| 當前成交價、K 線、技術指標 | 是 | 依既有 frame | 可顯示公開市場資料 | 是 |
| OrderBook 公開 bid／ask／深度 | 是 | 是 | 依市場 UI 設計 | 是 |
| Kevin 自己的 cash／stock／frozen／equity | 是 | 否 | 只在允許的玩家／角色 UI projection | 是 |
| Kevin 自己的 active Goal | 是（供自身 strategy） | 否 | 不顯示真實值；只可顯示有限推測證據 | 是 |
| Kevin 的真實 Strategy／Bot bandit arm／cooldown | 是（自身 engine） | 否 | 否 | 是 |
| 其他 actor 的帳戶與 open orders | 否 | 否，除非既有公開 order book 派生資訊 | 不應直接顯示 | Debug 依權限 |
| 其他 actor 的 Goal／Strategy／Belief／Memory | 否 | 否 | 否 | 是 |
| Event Effect | 只讀被分派給 Kevin 的 effect | 各自只讀自己的 effect | 可顯示公開事件內容，不等於角色內部 effect | 是 |
| `TraderSnapshot.extra` | 不是 Goal storage | legacy projection | 目前可能顯示 phase/status | 不應作唯一 debug source |

### 13.2 `MarketSnapshot` 的邊界

**[P]** 目前 `MarketSnapshot` 包含市場資訊與 owner 自身可用資金、持股、equity、平均成本、open order count 等衍生欄位。這是「受約束觀察」，不是所有世界狀態。

**[I]** Phase 2B 需維持以下規則：

- 共用 `BotMarketFrame` 只提供共同市場輸入。
- 每名 actor 的 `MarketSnapshot` 由自身帳戶資料組裝。
- 不為 Goal convenience 把全體 actor snapshot 注入 Kevin context。
- 不把 debug-only `AgentGoal` 或 strategy memory 放回公共 market frame。

### 13.3 不全知的驗收要求

測試應建立一個「Kevin 的 decision context 不含其他五名 actor 私有資料」的檢查，並確認：

- Goal coordinator 只能用 `actor.kevin` owner。
- adapter 輸出的 trace 不會把其他 actor 的帳戶或 strategy state 寫進 intent reason／public snapshot。
- 同一市場中其他角色的真實 Goal 不會被 Kevin 的 `MarketSnapshot` 取得。

---

## 14. Public／Private／Debug Projection

### 14.1 現行投影鏈

```text
StockMarketModel.getTraderSnapshots()
  → TraderSnapshot(agentId, publicDisplayName, role, financial fields, extra)
  → StockMarketController / MainView
  → CompetitionTracker intelligence／ranking
```

**[P]** `StockMarketModel.java:466-518` 定義 `TraderSnapshot`；`520-685` 填入 Phase 1 identity 與 legacy `extra`。`MainView.updateTraderInfoTable()` 約 `3160-3189` 顯示 participant name、財務資料與 `extra`。`CompetitionTracker` 以 `agentId` 優先作穩定 key，但仍會從 snapshot 讀 legacy 行為欄位。

### 14.2 Phase 2B 的投影政策

Phase 2B 不修改正式 UI，且不得把以下欄位新增到 `TraderSnapshot.extra`：

- 真實 Goal type、target delta、progress、goalId。
- Strategy class、選中的 bandit arm、risk plan、cooldown、private reason。
- 私有 open order details 或未公開的預測。

建議未來分成三種 read model：

1. `ActorPublicProjection`：Career 玩家可見的有限公開事實與可觀察行為摘要。
2. `ActorPrivateProjection`：該 actor 自身 engine 可用的 private state，不送 UI。
3. `ActorDebugProjection`：Sandbox／開發者可查的 Goal、Strategy、risk、memory 等真實資料。

這三者要從同一 domain state 派生，不各自保存另一份可寫真相。

### 14.3 Logging boundary

**[P]** 目前 `DecisionFactorLogger` 會輸出 actor、phase、action、order type、volume、price、tape 等 CSV；`LogicAudit` 與 `MarketLogger` 另有 audit／異步 log 通道。

**[I]** Phase 2B 應採 layer-separated logging：

- **Career／一般 log**：tick、actor public id/name、公開 action／OrderBook outcome、成交與可觀察行為。
- **Private strategy log**：Goal transition、risk plan、strategy reason、confidence、bandit state；只進 Debug／開發 log，不進 public snapshot。
- **Audit log**：intent accepted/rejected、risk decision、OrderBook order id、fill attribution；可供 QA 還原，但不自動顯示為玩家情報。

若將來擴充 `DecisionFactorLogger`，應加入穩定 `agentId` 與 `goalId` 的 debug 欄位；不應把 private 欄位硬塞到玩家 UI 使用的 `extra`。

---

## 15. First Vertical Slice Candidate Comparison

### 15.1 候選比較

評分採「低風險／高可行性」方向，`高` 表示該項較複雜或較有風險；不是遊戲價值排名。

| 候選 | 決策複雜度 | 狀態機／隱含目標 | 直接耦合 OrderBook | 既有測試基礎 | 遷移回歸風險 | adapter 可行性 | 遊戲價值 | 評估 |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| **林國雄** | 高 | 高，五段 Phase + manual lock + legacy branches | 高，物件直接持有 OrderBook／帳戶 | 中，已有 target／整合相關測試但非完整 goal contract | 高 | 中低 | **最高** | 適合第二階段的內容展示與 Phase 拆解 |
| **Kevin** | 中 | 中，Adaptive state、RiskPlan、BotDecision | 中，主要 execution bridge 已集中在 `executeBotDecision` | **高**，有 Adaptive、pipeline、retail soak／concurrency 類測試 | 低至中 | **高** | 高 | **最適合第一個技術垂直切片** |
| **Black Shark Capital** | 低至中 | 低，Institutional 主要是 score + cooldown | 中，直接持有 OrderBook 並送單 | 中，Institutional integration 主要驗證多 actor 與資產不變式 | 低 | 高 | 中 | 可作簡單 adapter，但 Strategy 邊界展示較薄 |
| **Alpha Trading** | 高 | 中，沒有顯式 Phase，但有雙邊報價／撤單循環 | **高**，多個 helper 與撤單策略 | 中低，尚缺多意圖／requote 的完整測試 | 高 | 低至中 | 高 | 應等 `ExecutionIntent`／multi-action 契約成熟後處理 |

### 15.2 選擇 Kevin 的原因

**[I] 推薦第一個技術垂直切片為 Kevin（`actor.kevin`），理由如下：**

1. 主 tick 已存在清楚的 `MarketSnapshot → RegimeAwareBotStrategy → AdaptiveBotStrategy → BotRiskManager → SmartOrderPlanner → BotDecision → RetailInvestorAI.executeBotDecision → OrderIntent → StrategyPipeline → OrderBook` 呼叫鏈。
2. 既有 `BotDecision` 已自然形成「policy output」與「canonical OrderIntent」之間的 adapter seam。
3. `HOLD`、confidence、數量 hard limit、現有風控與 open-order gate 都能在不改變市場模型的前提下保留。
4. 既有單元測試與 Retail soak／concurrency 測試能快速驗證「只換邊界、不換行為」。
5. Kevin 是 named actor，能同時驗證 owner、Goal progress、transaction attribution、public/private boundary。
6. 他的 `BREAKOUT_SCOUT` 個性具有可觀察的行為差異，但不需要先設計六名角色的完整敘事系統。

### 15.3 為什麼不是林國雄

林國雄是 GDD 第一個玩家推理體驗的核心角色，遊戲價值最高；但他同時把 Phase、目標、策略姿態、撤單政策、事件反應與 legacy strategy 混在一個直接持有 OrderBook 的 class。若以他開始，第一個失敗很難判斷是概念邊界、撮合回歸、Phase 行為或 UI projection 的問題。

**[I]** 建議把林國雄列為 Phase 2C／第二個 gameplay-facing slice。若產品決定「第一個可玩展示必須就是林國雄」，那是需要明確批准的產品取捨，工程範圍應改為先做 MainForce compatibility shell，而不是沿用本文件的 Kevin 低風險方案。

---

## 16. Recommended Phase2B Scope

### 16.1 範圍總覽

Phase 2B 只處理一名角色：**Kevin（`actor.kevin`）**，以「保持目前行為輸出、建立 Goal／Strategy／OrderIntent 邊界」為目的。

### 16.2 必做項目

1. 建立最小 immutable `AgentGoal` 與 Goal lifecycle。
2. 建立 owner-scoped `KevinGoalCoordinator`；不建立全域六角色 Goal Engine。
3. 建立唯讀的 Goal progress evaluator，進度只取實際成交／結算。
4. 建立 `ExecutionStrategy` 介面，契約允許 0..N intents。
5. 建立 `LegacyRetailExecutionStrategy`，只包裝 Kevin 目前使用的 `RegimeAwareBotStrategy`。
6. 建立 `BotDecisionToOrderIntentAdapter`，把一個 legacy `BotDecision` 轉成 0 或 1 個既有 `OrderIntent`。
7. 將 Kevin 的一次決策接到既有 `StrategyPipeline → IntentExecutor → OrderBook`，確保同一 tick 只有一條 execution path。
8. 保留 `UserAccount`／`AccountLedger`／`OrderBook`／`Transaction` 為唯一真相。
9. 以 feature flag 或 actor-scoped migration switch 控制新路徑，預設先關閉，完成 baseline／recorded decision 驗證後才可開啟。
10. 完成本文件第 19 節的測試與回歸門檻。

### 16.3 建議的 Goal 啟用方式

為了不重寫 Kevin 的 Adaptive policy，Phase 2B 採「薄 Goal wrapper」：

1. `KevinGoalCoordinator` 在 actor 啟動／目標完成／明確 direction 改變時建立或更新一個 `BUILD_POSITION` 或 `REDUCE_POSITION` Goal。
2. Goal 的 target 由目前既有的 target-position／risk policy 轉成「相對 activation baseline 的 share delta」；不把價格 target 當成完成條件。
3. `LegacyRetailExecutionStrategy` 仍只呼叫既有 `RegimeAwareBotStrategy` 一次，保留原有 scores、learning、personality、event effect 與 BotDecision 形狀。
4. Goal 在 Phase 2B 主要負責 owner、lifecycle、activation gate 與 progress；不把 Adaptive 的所有 policy 重新搬進 Goal。
5. Goal 已 `COMPLETED`、`ABORTED` 或不可執行時，coordinator 輸出空 intents；Goal active 時才允許 legacy strategy 提出 intent。
6. 當需要讓 Goal 真正影響 policy 時，下一階段再把 `GoalView` 明確加入 SmartOrderPlanner／RiskPlan 的 input；不可在 adapter 裡偷偷重寫原本的策略分數。

這是有意識的遷移策略：Phase 2B 先證明結構邊界與實際 fill progress，再把決策 ownership 從 legacy policy 逐步移入 Goal-aware Strategy。

### 16.4 Kevin 的行為基線

Phase 2B 不承諾新增「更聰明」的 Kevin。啟用新路徑後，下列行為預期維持：

- 同一 seed、同一初始化順序、同一市場 frame 下，`BotDecision` 的方向、數量比例、order type、offset、confidence 與 reason 分布不應無故改變。
- `HOLD` 仍不送單。
- `openOrderCount >= 3`、cooldown、stop loss、drawdown、hard position limit 仍有效。
- market／limit／FOK 仍由既有 OrderBook 語意執行。
- actual fill 才改變帳戶、價格、成交量與 Goal progress。

### 16.5 明確不在 Phase2B

- 林國雄 MainForce Phase 拆解。
- Black Shark、永盛、Dealer、老王、Alpha 的 Goal migration。
- Belief、Memory、Relationship、Attention、Deception、Herding 的新資料模型。
- 新聞／事件引擎重寫。
- 多股票、融券、裸空、跨市場、持久化 save／load。
- UI 新面板、正式 Career projection 重新設計、Swing layout 變更。
- `OrderIntent` 全面替換或擴成所有 action command。
- 多層委託、cancel/replace/requote/sweep 的新統一語法。
- 任何會繞過 `OrderBook` 或 `AccountLedger` 的「快速完成 Goal」機制。

---

## 17. Proposed New Classes

以下是 Phase 2B 的建議類別；本階段只規劃，不建立 Java 檔案。

| 建議類別 | 建議 package | 主要責任 | 可以讀 | 不可擁有／不可做 |
|---|---|---|---|---|
| `AgentGoal` | `StockMainAction.model.agent` | immutable owner、target、state、transition | goal value、tick | `OrderBook`、帳戶 mutation、隨機數 |
| `GoalType` | `StockMainAction.model.agent` | `BUILD_POSITION`／`REDUCE_POSITION` | enum value | `ACCUM`／`WASH` 等舊 phase |
| `GoalState` | `StockMainAction.model.agent` | lifecycle enum | state | 直接判斷成交 |
| `GoalTarget` | `StockMainAction.model.agent` | target delta／baseline／constraints value object | immutable target | 未來價格保證、第二份持股 |
| `GoalProgress` | `StockMainAction.model.agent` | derived progress read model | actual fill／account snapshot | 自己遞增虛擬持股 |
| `GoalProgressEvaluator` | `StockMainAction.model.agent` 或 `model.account` | 以交易／結算結果計算 progress | `Transaction`、`AccountSnapshot`、owner id | 呼叫下單、改 Goal 以外的帳務 |
| `KevinGoalCoordinator` | `StockMainAction.model.agent` | 單一 Kevin 的 Goal ownership／activation／progress orchestration | Kevin context、legacy risk target、actual fills | 管理其他 actor、直接送 OrderBook |
| `ExecutionStrategy` | `StockMainAction.model.strategy` | 0..N `OrderIntent` contract | `ExecutionContext` | 直接呼叫 OrderBook |
| `ExecutionContext` | `StockMainAction.model.strategy` | 唯讀 market／self account／goal／event／personality context | owner 合法資料 | 全體 actor private data、可寫帳戶 |
| `LegacyRetailExecutionStrategy` | `StockMainAction.model.strategy` | 包裝既有 `BotStrategy`，保持 BotDecision 行為 | `MarketSnapshot`、event、opportunity | 自己重新實作 Adaptive policy |
| `BotDecisionToOrderIntentAdapter` | `StockMainAction.model.strategy` 或 `model.strategy.bot` | BotDecision → 0/1 OrderIntent | decision、validated execution context | Risk bypass、OrderBook call |
| `IntentEnvelope`（可選） | `StockMainAction.model.strategy` | 外部 trace metadata：agent／goal／strategy／tick | intent metadata | 改變 OrderBook 語意 |

### 17.1 建議最小 API 形狀

```text
AgentGoal.activate(tick)
AgentGoal.pause(reason, tick)
AgentGoal.resume(tick)
AgentGoal.complete(progress, tick)
AgentGoal.abort(reason, tick)

GoalProgressEvaluator.evaluate(ownerAgentId, symbol, baseline, transactions, accountSnapshot)

ExecutionStrategy.decide(ExecutionContext) → List<OrderIntent>

BotDecisionToOrderIntentAdapter.convert(BotDecision, ExecutionContext)
    → Optional<OrderIntent>
```

實際 Java method signature、例外型別與 package 應在 Phase 2B 開始前由工程師依既有 style 定稿；本文件不把 pseudo API 當成已存在的生產介面。

### 17.2 不建議現在建立的類別

- `GoalEngine`：只有一個 actor，會過早引入全域排程與 persistence 問題。
- `Portfolio`：會與 `UserAccount`／`AccountLedger` 重複。
- `BeliefSystem`、`MemorySystem`、`RelationshipGraph`：不屬於 Phase 2B。
- `ExecutionIntent`／`OrderCommand`：在 Kevin 單筆 NEW ORDER 尚未證明前延後。
- `PublicActorProjection`：應在正式 projection migration 有明確 UI／Career acceptance 後另開 task；Phase2B 只能避免加重現有 leakage。

---

## 18. Proposed Existing Class Changes

下表是 Phase 2B 可能修改的最小範圍。再次強調：這些是下一階段的 plan，本次沒有執行。

| 現有類別 | Phase 2B 最小變更 | 明確保留 |
|---|---|---|
| `StockMarketModel` | 初始化後建立 Kevin coordinator；在 `executeRetailInvestorDecisions()` 對 Kevin 走一次 coordinator／strategy seam；在 `OrderBook.processOrders` 後更新 progress | tick 順序、其他 actor、單一 OrderBook、Phase 1 binder、random child order |
| `RetailInvestorAI` | 增加可接收 canonical `OrderIntent` 或 envelope 的相容執行 seam；保留 order age／status／hard limit；讓 `executeBotDecision` 與新 seam 不會雙重送單 | `UserAccount`、既有 `executeBotDecision` 測試、legacy `makeDecision`、取消與追蹤行為 |
| `RegimeAwareBotStrategy` | 只作 adapter 的既有 policy source；必要時補 context bridge | delegation、learning disabled 設定、既有行為 |
| `AdaptiveBotStrategy` | 只在需要把 goal view 以唯讀 input 傳入時加 seam；不重寫學習與 scoring | bandit、risk、cooldown、event adjustment、personality 行為 |
| `BotDecision` | 不改名；必要時只增加純轉接 helper | record 欄位與 clamp semantics |
| `BotRiskManager` | 作為 legacy risk shaping source；不變成 Goal owner | stop/drawdown/target/position guard |
| `SmartOrderPlanner` | 不直接依賴 `OrderBook`；必要時由 adapter 消費其 BotDecision 結果 | market／FOK／limit 選擇與 price offset |
| `OrderIntent` | Phase2B 先不破壞 record；若需要 trace 使用外部 envelope | factory、validation、`IntentExecutor` 相容性 |
| `StrategyPipeline`／`AccountRiskPolicy` | 保持標準 final risk gateway；測試 adapter 仍走此處 | side／資金／持股檢查與 rejected 不 mutation |
| `IntentExecutor` | 不改撮合語意；可增加 envelope trace hook，但不把 private state送進 OrderBook | market／FOK／limit mapping |
| `OrderBook` | **不應修改** | reserve、priority、partial fill、cancel、settlement、price from fill |
| `UserAccount`／`AccountLedger` | **不應修改** | 唯一資產真相與帳務 mutation |
| `Transaction`／`StockMarketModel.addTransaction` | 只在 progress 需要時讀取既有 attribution；不改結算規則 | Phase 1 transaction attribution |
| `TraderSnapshot`／`MainView`／`CompetitionTracker` | Phase2B **不增加真實 Goal 欄位**；正式 projection 另案 | named public display、stable agent key、現有 UI contract |
| `MainForceStrategyWithOrderBook` | Phase2B **不修改**；僅保留為候選下一切片 | legacy Phase 與現有行為 |
| `ScenarioEventEngine`／event classes | Phase2B **不修改**；只把 Effect 傳入 context | event 不直接改價格／帳戶的規則 |

### 18.1 防止雙重執行的必要設計

`StockMarketModel.executeRetailInvestorDecisions()` 不能同一 tick 做下列錯誤流程：

```text
先呼叫 legacy BotStrategy 並送出一筆
再呼叫新 ExecutionStrategy 並送出一筆
```

Phase2B 必須採其中一條：

- **新路徑開關關閉**：完全走目前 legacy path。
- **新路徑開關開啟**：只呼叫一次 legacy policy，由 adapter 產生一次 canonical intents，再由既有 executor 提交。

若要做 shadow comparison，必須使用錄製的 `BotDecision`／snapshot 或純 adapter 結果；不得在 live tick 重新跑一次有狀態／會消耗 random 或 learning state 的 Adaptive policy。

---

## 19. Test Plan

### 19.1 Goal model unit tests

| 測試 | 驗收 |
|---|---|
| 建立 Goal | owner、symbol、type、target、baseline、state 合法；負數／零 target 依規格拒絕 |
| lifecycle | 合法 transition 成功；terminal state 不可復活；非法 transition 明確失敗 |
| pause／resume | `PAUSED` 不變成 completed；resume 不重設 baseline 或 progress |
| completion | 只有 actual progress 達 target 才可完成 |
| no-fill | order accepted 但沒有 fill，Goal 仍 ACTIVE／PAUSED，不可 completed |
| partial fill | 只增加實際成交量；未成交部分不計 |
| cancel／expire／reject | 不增加 progress；是否維持 active 由 coordinator policy 決定 |

### 19.2 Strategy／adapter unit tests

- `ExecutionStrategy` 可以回傳空 list、多筆 list；Kevin adapter 實際最多回傳一筆。
- `HOLD` → empty list。
- BUY／SELL + LIMIT／MARKET／FOK → 正確 `OrderIntent`。
- quantity ratio、price offset、price finite／positive、market price 0 的轉換符合現有 clamp。
- adapter 不呼叫 `OrderBook`、不修改 `UserAccount`、不修改 `Stock`。
- malformed／untrusted `BotDecision` 不能產生非法 intent。
- reason 不可偷偷攜帶其他 actor private data。

### 19.3 Kevin integration tests

建立固定 seed、固定 snapshot、可預測 order book 的測試：

1. 新舊 path 在相同 input 下產生相同 `BotDecision` 或明確記錄可接受差異。
2. 新 path 只執行一次，沒有兩筆重複委託。
3. approved limit 走 `StrategyPipeline → IntentExecutor → OrderBook` 並正確 reserve。
4. risk rejected 不改 cash／stock／frozen 資產。
5. market／FOK／limit 的既有成交與不成交語意不變。
6. actual fill 後 Goal progress 前進；只掛單不前進。
7. partial fill、cancel、expired、no liquidity 都有明確結果。
8. Kevin 的 `agentId`、account identity、transaction attribution 保持 Phase 1 綁定。

### 19.4 Market/account regression tests

必須重跑並保留既有測試：

- `StrategyPipelineTest`：風控拒絕不 mutation、核准限價單能 reserve。
- `AdaptiveBotStrategyTest`：decision bounded、untrusted values clamp。
- `InstitutionalTraderIntegrationTest`：雖然本次不改 Institutional，仍驗證 1000 ticks 資產／庫存不變式。
- `MainForceTargetPriceTest`：本次不改 MainForce，確保 baseline 未被 wiring 影響。
- `RetailMarketSoakTest`、`StockMarketModelConcurrencyTest` 或同等 Retail／模型壓力測試。
- Phase 1 的 `NamedActorBindingIntegrationTest`、`CompetitionTrackerTest`、`TransactionAttributionIndexTest`、`MainViewNamedActorProjectionTest`。

### 19.5 Information／projection tests

- Kevin context 不含另外五名 named actor 的 private account／Goal／strategy state。
- `TraderSnapshot` 不新增真實 Goal／target／progress 欄位。
- Career／MainView 不會因 Phase2B 新類別而顯示 private Goal。
- Sandbox／Debug projection 若尚未實作，至少以 architecture test／API review 確保沒有把 private state 放入 public DTO。

### 19.6 Determinism／performance／threading tests

- 相同 root seed 與同一 feature flag，Kevin 的 decision trace 可重現。
- 開關關閉時，所有既有 actor 的 random sequence 不變。
- 不在 Swing EDT 執行 Goal evaluator 的重型工作、Adaptive learning 或 OrderBook mutation。
- 不增加每 tick 對全體 actor 做 O(n²) 的 private data掃描。
- 以既有模型 tick／concurrency 測試確認 lock、callback、異步 transaction publication 沒有新死結或 double publish。

### 19.7 Phase2B 建議驗收順序

```text
純 Goal／adapter unit
  → StrategyPipeline／OrderBook integration
  → Kevin fixed-seed comparison
  → single-model tick integration
  → existing full Maven test
  → 長 tick soak／concurrency
  → manual UI smoke（若實作碰到正式 UI 才需要）
```

本 Phase 2A 不執行上述 Phase2B 測試變更；僅定義驗收方法。

---

## 20. Compatibility Strategy

### 20.1 Feature flag 與 rollout

**[I]** 建議設計 actor-scoped migration switch，例如概念上的 `phase2.goalStrategy.kevin`：

- 預設 `OFF`：完全保持目前 Kevin legacy execution path。
- `ON`：只讓 Kevin 走 Goal coordinator → legacy strategy adapter → canonical Intent → existing gateway。
- 其他五名 named actor 與背景 actor 不受此 flag 影響。
- flag 不應由 Career 玩家 UI 操作；它是開發／測試 rollout 控制。

### 20.2 Shadow comparison 的安全做法

不可同時讓兩條有副作用的 pipeline 重新計算。安全方案是：

- 用既有測試 fixture 錄下 `MarketSnapshot`、event effect、BotDecision、account snapshot。
- 對同一筆已錄 decision 執行 adapter，驗證 canonical Intent。
- 或在 legacy policy 已產生 `BotDecision` 後，純函數式轉換一次；不要再跑第二次 Adaptive `decide()`。

### 20.3 相容性原則

- 不改 `OrderIntent` factory 的現有價格／type semantics。
- 不改 `OrderBook` reserve／settlement／partial fill semantics。
- 不改 `UserAccount`／`AccountLedger` 真相。
- 不改 tick actor order、root seed、child random 分配與 event frame 生成順序。
- 不將 Goal metadata 當作 OrderBook 的撮合條件。
- 不改現有 `TraderSnapshot` public shape 以承載 private Goal。
- 既有直接呼叫 `RetailInvestorAI.executeBotDecision` 的測試與 caller 必須仍可執行。

### 20.4 舊／新映射

```text
legacy RegimeAwareBotStrategy
  → BotDecision
  → BotDecisionToOrderIntentAdapter
  → existing OrderIntent
  → existing StrategyPipeline
  → existing IntentExecutor
  → existing OrderBook
```

這讓 migration 先改「責任邊界與觀測點」，不把風險集中在最敏感的撮合與帳務模組。

---

## 21. Rollback Strategy

### 21.1 最快回滾

1. 將 Kevin migration flag 設為 `OFF`。
2. 確認 `StockMarketModel` 回到原本 `executeRetailInvestorDecisions()` legacy path。
3. 保留 Phase 1 named actor binder、identity、transaction attribution 與既有 UI projection。
4. 重新執行 compile、full test 與固定 seed smoke／soak。

### 21.2 為何可回滾

- Phase2B 不做資料庫 schema、不做 career save／load、不做外部檔案格式 migration。
- Goal 是記憶體內的 domain state；關閉新路徑即可丟棄該狀態，不會污染帳務。
- OrderBook／AccountLedger 不換真相，不需要回復交易資料。
- `OrderIntent` record 不做 breaking replacement。

### 21.3 回滾後要核對的項目

- 交易量、成交價、庫存、cash、frozen 資源無負值或遺失。
- Kevin 的 `agentId`、帳戶 identity 與交易歸屬仍存在。
- Competition ranking 不出現 key collision。
- MainView 不因缺少新 Goal state 而崩潰；legacy `extra` 仍可顯示。
- 同 seed 的 background actor 結果沒有因 Phase2B 測試 wiring 改變。

---

## 22. Risks

| 風險 | 可能結果 | 防護／偵測 |
|---|---|---|
| 把 Goal 當 Phase rename | 目標、tactic、story label 再次混合 | 保留 `Phase`；用明確 GoalType 與 mapping test |
| 新舊路徑雙重送單 | Kevin 每 tick 數量翻倍、cash／order count 異常 | actor-scoped flag、single execution assertion |
| Goal 以 accepted order 計 progress | 沒成交卻宣告完成 | 只讀 `Transaction`／settlement，no-fill test |
| partial fill 被當全量完成 | 角色資產與 Goal 不一致 | partial fill progress test |
| adapter 改變 quantity／price semantics | 行為與回歸測試漂移 | fixed-seed decision comparison、factory reuse |
| 新 context 讀到 private actor data | 玩家／AI 全知、推理系統失去意義 | context allowlist、information-boundary test |
| event title 被當 Goal | 劇情變成 guaranteed script、無法產生 emergent story | Effect 只作 input，事件不完成 Goal |
| extra／log 泄漏 Goal | Career UI 直接顯示真實答案 | 不加 private field；separate debug log/projection |
| random stream 改變 | 其他 actor 行為與 Phase1 baseline 漂移 | 不新增 random draw、固定 seed test |
| `RetailInvestorAI.makeDecision` 與 Bot path 混淆 | 修改錯入口或重複執行 | 文件與 code review 明確指定 actual path |
| 風控責任重複搬移 | 風控變弱或拒單不一致 | Phase2B 保留 existing guards，另案重構 |
| Alpha／MainForce 需求提前滲入 | 第一切片範圍膨脹、引入 multi-action race | 明確 out of scope，後續另案 |
| 流程完成但沒有產品可感知證據 | 技術完成不代表玩家能推理角色 | Phase2C／GDD 驗收另定 public traces |
| 無 persistence | 重啟後 Goal 遺失 | Phase2B 明確 out of scope；先決定 Career save schema |
| UI／EDT 回歸 | Swing 卡頓或 thread violation | Phase2B 不改正式 UI；若後續改 UI 加 EDT smoke |

---

## 23. Out of Scope

本 Phase 2A 與建議 Phase 2B 都不包含：

1. 直接修改 MainForce 的 Phase machine。
2. 將 Pump、Dump、Shakeout、BullTrap 變成腳本化保證結果。
3. 建立 Belief／Memory／Relationship／Attention／Deception 模型。
4. 用 private Goal 取代玩家透過公開市場痕跡推理角色。
5. 建立第二個 Account、Portfolio 或價格真相。
6. 修改 `OrderBook` 撮合優先序、結算、保留與價格更新。
7. 將所有 legacy direct OrderBook call 一次改成新框架。
8. 多角色同時 migration；Phase2B 僅 Kevin。
9. 完整取消／改單／requote／cancel-all／sweep／批次 execution command。
10. 新增股票、融資融券、裸空、跨市場或多帳戶玩法。
11. 新聞與事件系統的架構重寫。
12. 正式 Career UI、MainView layout、Swing 元件或 EDT 互動變更。
13. Career save／load、跨 session Goal persistence、replay format。
14. AI 模型、LLM、外部服務或網路連線。
15. 為了「看起來完成」而把 phase/status/Goal 塞進 `TraderSnapshot.extra`。

---

## 24. Definition of Done

### 24.1 Phase 2A（本文件）的 DoD

- [x] 已讀取指定的 Phase 2A prompt、doc1～8、GDD 09、架構與 Phase 1 文件。
- [x] 已追蹤 MainForce、Institutional 三種類型、Retail／Kevin、MarketBehavior／Alpha、Noise 的實際生產呼叫鏈。
- [x] 已清楚區分 Goal、Strategy、OrderIntent、Order、Trade、Account 與 Event。
- [x] 已完成 `OrderIntent` 的 `ADAPT` verdict。
- [x] 已完成 MainForce Phase 的語意 audit，並明確禁止直接 rename 為 Goal。
- [x] 已比較四個第一切片候選並只推薦一名角色進 Phase2B。
- [x] 已定義 Goal 欄位、lifecycle、owner、progress source、Strategy 0..N contract、risk／information／projection boundary。
- [x] 已定義 Phase2B exact scope、classes、existing class changes、tests、compatibility、rollback、risks 與 out of scope。
- [x] 未修改 `src/main/java`，未啟動 Phase2B。

### 24.2 Phase 2B 開始前的 entry gate

Phase 2B 不應只因文件完成就自動開始；開始前需要：

1. 產品確認第一個技術 slice 是否接受 Kevin；若要求第一個內容展示必須是林國雄，需重新批准範圍。
2. 產品確認 Goal target 是「相對 baseline 的 share delta」還是其他玩法語意。
3. 工程確認 feature flag、recorded decision fixture 與 no-double-execution 設計。
4. QA 確認 Phase 1 baseline、測試資料與固定 seed 比較方式。
5. 完成 Phase 2B 實作 prompt 後，另一次變更才可修改 Java。

### 24.3 Phase 2B 完成的核心條件

- Kevin 有一個 owner-stable、可驗證 lifecycle 的 active Goal。
- Strategy adapter 能輸出 0 或 1 個既有 `OrderIntent`，且介面已支持未來 0..N。
- Goal progress 只來自 actual fills／settlement。
- 新路徑沒有雙重送單，且現有 risk／OrderBook／AccountLedger invariant 全部通過。
- Career／public projection 沒有暴露真實 private Goal／Strategy。
- Phase 1 baseline 與完整 Maven 測試通過。
- 任一時刻關閉 feature flag 都能回到 legacy path。

---

# Phase 2A 完成回報（A–J）

## A. Current Architecture Finding

目前架構是「多種 legacy AI 決策器依序共用單一 OrderBook」，而非統一的 Goal-aware pipeline：

- Retail／Kevin 已有最清楚的 `MarketSnapshot → BotStrategy → BotDecision → OrderIntent → StrategyPipeline → OrderBook` 路徑。
- MainForce 仍把 Phase、風控、帳戶、OrderBook、撤單與多個 legacy tactic 集中在一個 class。
- Institutional 是簡單 score-to-order pipeline。
- Alpha／MarketBehavior 是雙邊報價與撤單引擎。
- OrderBook、AccountLedger、交易歸屬與實際 fill 已是相對可靠的核心真相，不應被 migration 取代。

## B. Existing OrderIntent Verdict

**`ADAPT`。** 保留現有 record 與 executor，把它固定為低層單筆 NEW ORDER；Goal、Strategy、owner、cycle 與 debug trace 以外部 envelope／context 傳遞。Phase 2B 不直接替換它，也不在其中加入完整 cancel／replace lifecycle。

## C. MainForce Phase Verdict

舊 Phase 是混合物：部分像 Goal（吸籌／出貨的結果）、部分像 Strategy（層疊／積極 execution）、部分像 tactic／story label（拉抬／洗盤）、部分像 state machine 與 UI status。**不得把 Phase enum 直接改名成 Goal。** 初期保留 legacy compatibility label；真正 Goal 以 desired inventory outcome 表達，Pump／Shakeout／BullTrap 由市場實際結果與玩家推理產生。

## D. Proposed Domain Boundary

`AgentGoalCoordinator` 擁有一名 actor 的 Goal；`ExecutionStrategy` 只根據受約束 context 產生 0..N `OrderIntent`；risk gateway 做最後檢查；`IntentExecutor` 是進入 `OrderBook` 的橋；`OrderBook`／`AccountLedger` 負責 order、fill、reserve、settlement；`GoalProgressEvaluator` 只讀實際交易結果。沒有第二份 Portfolio 或價格真相。

## E. First Vertical Slice

推薦 **Kevin（`actor.kevin`）** 作為第一個技術垂直切片。原因是其現有決策鏈最完整、`BotDecision` 與 `OrderIntent` 之間已有自然 adapter seam、既有測試多、可用低風險方式證明 Goal／Strategy／Intent 分離。林國雄保留給下一個 gameplay-facing slice；他是產品價值最高但技術耦合最高的候選。

## F. Phase 2B Exact Scope

只處理 Kevin：最小 `AgentGoal`、Goal lifecycle、Goal progress evaluator、`KevinGoalCoordinator`、`ExecutionStrategy`、`LegacyRetailExecutionStrategy`、`BotDecisionToOrderIntentAdapter`、actor-scoped flag 與測試。維持現有 Adaptive／Risk／Personality／Event／OrderBook／Account 行為；Kevin 僅輸出 0 或 1 筆既有 NEW ORDER Intent。無新 UI、無六角色 migration、無 Belief、無 persistence、無完整 cancel／replace command。

## G. Proposed Classes

`AgentGoal`、`GoalType`、`GoalState`、`GoalTarget`、`GoalProgress`、`GoalProgressEvaluator`、`KevinGoalCoordinator`、`ExecutionStrategy`、`ExecutionContext`、`LegacyRetailExecutionStrategy`、`BotDecisionToOrderIntentAdapter`，以及必要時的 `IntentEnvelope`。`ExecutionIntent`／`OrderCommand` 是後續 deferred class，不列入 Phase2B production scope。

## H. Test Strategy

先測純 Goal lifecycle 與 adapter，再測 risk／OrderBook integration，接著用固定 seed 比較 Kevin 新舊 decision，再跑 single-model tick、Phase 1 existing tests、Retail soak、concurrency、資產／庫存／成交／歸屬 invariant，以及 Career/private information boundary。特別驗證 no-fill、reject、cancel、partial fill 不會錯誤完成 Goal，且沒有 double execution。

## I. Open Product Decisions

只保留真正需要產品選擇的兩項：

1. 第一個「技術驗證」是否採 Kevin，或產品堅持第一個「內容展示」就是林國雄。工程建議 Kevin；若選林國雄，需接受更高風險與更大 Phase2B 範圍。
2. 第一版 Goal target 是否採「啟用時已結算持股 baseline 的相對 share delta」。工程建議採此方案，因為不需把價格目標或虛擬 Portfolio 加進 Goal；最終仍需產品確認部分達標與過量成交的體驗語意。

## J. Recommendation

**YES：Phase 2A 規劃完成，建議批准此方向。**

**NO：現在不要自動開始 Phase 2B。** 應先由產品、工程與 QA 審閱本文件，確認第一個角色與 target semantics，再以獨立 prompt／變更開始 Phase 2B。

---

# Success Criteria 1–18 對照

1. **所有主要 AI 呼叫鏈**：已盤點 MainForce、Institutional 三型、Retail／Kevin、MarketBehavior／Alpha、Noise 與 tick ordering。
2. **Goal 定義**：desired outcome，與 action、order、price、event 分離。
3. **Strategy 定義**：如何逼近 Goal 的 policy／execution posture，不能直接擁有 OrderBook mutation。
4. **OrderIntent 定義**：本輪單筆 NEW ORDER request，尚未 accepted／filled。
5. **Order／Trade 分離**：OrderBook lifecycle 與實際 fill／settlement 才是後兩者真相。
6. **OrderIntent verdict**：`ADAPT`，保留 record、以 adapter／envelope 漸進擴充。
7. **MainForce phase audit**：已拆解五個舊 phase，明確禁止 rename to Goal。
8. **Emergent story rule**：Pump／Shakeout／BullTrap 不由 Goal 或 event 直接保證，從市場結果與玩家可觀察證據產生。
9. **第一垂直切片角色**：只推薦 Kevin；林國雄、Black Shark、Alpha 已比較但不並行實作。
10. **Goal schema**：已定義 owner、symbol、type、baseline、target delta、constraints、state、tick 與 progress。
11. **Goal lifecycle**：已定義 CREATED、ACTIVE、PAUSED、COMPLETED、ABORTED、FAILED 及合法轉移。
12. **Goal ownership**：由 actor-scoped `KevinGoalCoordinator` 管理，AgentGoal 不擁有帳戶／OrderBook。
13. **Strategy output cardinality**：介面 0..N；Kevin Phase2B 0..1。
14. **Action scope**：Phase2B 僅 limit／market／FOK NEW ORDER 與 empty HOLD；cancel／replace／requote／multi-layer deferred。
15. **Risk boundary**：BotRiskManager 做 shaping，AccountRiskPolicy／OrderBook 做最後資產與撮合保護。
16. **Information boundary**：只給 owner 合法的 market／self account／event Effect，不提供其他 actor private state。
17. **Projection／logging**：Career、private、debug／audit 分層；不把真實 Goal 塞入 `TraderSnapshot.extra`。
18. **驗收／回滾**：已定義 unit、integration、invariant、determinism、soak、concurrency、feature flag rollback 與 Phase2B entry gate。

## 最終狀態

本文件完成 Phase 2A 的規劃輸出；本次沒有開始 Phase 2B，也沒有修改任何 Java 生產程式。
