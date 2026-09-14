# Phase 1A — Persistent Named Important Actors 實作規劃

> 文件狀態：Phase 1A 規劃文件，尚未進入 Java 實作。
> 工作分支：codex/phase1-gameplay-spec
> 產出日期：2026-09-11
> 本文件目的：把既有 GDD 的六位重要 NPC 轉成可供 Phase 1B 實作的穩定身份與相容綁定方案。

本文件只處理「重要 NPC 的身份、既有 AI 宿主、既有帳戶綁定、歷史歸屬與最小 UI 投影」這一層。它不是完整的 Goal、Belief、Memory、Career 或情報系統設計，也不會在本階段修改生產 Java 程式。

## 1. Phase 1A 目標與交付範圍

Phase 1A 要回答的不是「如何重新寫六個 AI」，而是以下六個問題：

1. 六位重要 NPC 如何在每次 tick、每筆成交與未來多日世界中保有同一個身份。
2. 每位 NPC 如何綁定到目前已存在的 AI 物件與 UserAccount。
3. 如何讓既有 OrderBook、AccountLedger、Trader、Swing UI、CompetitionTracker 與交易紀錄繼續工作。
4. 如何避免因新增名字而複製帳戶、複製 Portfolio 或產生第二條資金真相。
5. 如何讓玩家看到可辨識的公開身份，同時不提前洩漏 NPC 的私有 Goal、Memory、Portfolio 或下一步行動。
6. 如何在 Phase 1B 出現回歸時只移除身份層，恢復原本的 AI、撮合與帳務流程。

本階段的交付物是：

- 六位重要 NPC 的穩定身份規格。
- 既有 AI 宿主與既有帳戶的明確 Mapping Table。
- AgentIdentity、Registry、Binding、Adapter、Resolver 等預計類別與責任邊界。
- 既有類別的預計修改點、風險與不應修改的類別。
- 歷史、Competition、UI、Sandbox/Debug、設定、持久化與測試方案。
- Phase 1B 是否可開始 Coding 的判斷。

本階段明確不做：

- 不建立新的 UserAccount 或 AccountLedger。
- 不建立第二套 Portfolio。
- 不重寫任何 AI 決策邏輯。
- 不改變 OrderBook 撮合、價格形成、結算與委託生命週期。
- 不修改任何 Java production code。

## 2. 讀取來源、檔名對照與證據等級

使用者貼上的 Phase 1A prompt 是本文件的任務規格；其中的操作限制與「不要開始 Coding」優先於一般實作慣例。企劃內容與技術結論則以專案內文件及實際 Java 呼叫鏈為證據。

| 來源 | 用途 | 備註 |
|---|---|---|
| 使用者提供的 Codex 第一階段初始化 Prompt.md 與 Phase 1A 貼文 | 定義本階段目標、六位角色、禁止事項、A–H 報告格式 | 視為需求規格，不視為可直接執行的 Java 指令 |
| doc/遊戲企劃書｜第一章～第八章.md | 使用者指定的 GDD 來源 | 已逐章閱讀 |
| docs/gdd/01-core-positioning.md ～ 08-desktop-ui-ux-information-architecture.md | 英文檔名版本的 GDD | 與 doc 第一至第八章內容 SHA-256 一致 |
| docs/gdd/09-next-phase-gameplay-plan.md | 後續 Phase 方向與範圍邊界 | 作為遷移順序的補充，不取代使用者指定的八章 |
| docs/architecture/current-state.md | 現況啟動、tick、帳戶、OrderBook、UI 與測試 | 現況證據 |
| docs/architecture/target-architecture.md、domain-model.md、migration-plan.md、gaps.md | 目標邊界與遷移順序 | 用來避免 Phase 1A 提前做 Phase 2 以後的系統 |
| docs/architecture/decisions/ADR-0001-market-and-information-truth.md | OrderBook、帳務與資訊真相的不可破壞原則 | 本規劃的核心約束 |
| StockMainAction/src/main/java/... | 實際類別、建構順序、方法與資料欄位 | 最終 Mapping 以程式證據為準 |

本文件使用三種證據標記：

- 現況事實：由現有檔案、類別、方法或測試直接證實。
- Phase 1B 建議：尚未寫入程式，是下一階段應採用的設計。
- 未決產品決策：需要企劃或產品負責人確認，不能靠讀程式代替。

檔名對照特別說明：使用者指定的 doc 目錄是本次 GDD 閱讀主來源；專案內 docs/gdd 是同內容的英文檔名副本，不是另一套規則。

## 3. 現況啟動、AI 與成交呼叫鏈

### 3.1 初始化順序

StockMarketModel 的建構流程目前會在建構期間呼叫 initializeSimulation()，實際順序如下：

1. 建立 OrderBook，並設定 TWSE strict 模式。
2. 建立單一 Stock，目前原型為台積電。
3. 建立五個 MarketBehavior 做市商。
4. 建立單一 MainForceStrategyWithOrderBook。
5. 建立十五個 RetailInvestorAI，同時為每個散戶建立對應的 RegimeAwareBotStrategy。
6. 建立機構投資者：外資 2、投信 2、自營商 3。
7. 建立玩家 PersonalAI 與 PersonalTradeService。
8. 建立八個 NoiseTraderAI。

初始數值目前由 StockMarketModel 內的既有常數提供：

- 主力：8,000,000 現金、MainForceStrategyWithOrderBook 的 initStock = 0。
- 每位散戶：5,000,000 現金、0 股。
- 每位做市商：6,500,000 現金、50,000 股。
- 每位外資：20,000,000 現金、40,000 股。
- 每位投信：12,000,000 現金、25,000 股。
- 每位自營商：8,000,000 現金、10,000 股。
- 噪音交易者：3,000,000 現金、30,000 股。

以上數值是「現有帳戶建構值」，不是 Phase 1A 要新增的角色平衡設定。

### 3.2 每個市場 tick 的決策順序

StockMarketModel.runSimulationTick() 目前大致依序執行：

1. 增加 timeStep、更新 K 線與市場事件狀態。
2. 各 MarketBehavior.marketFluctuation(...) 提供雙邊流動性。
3. 各 NoiseTraderAI.makeDecision() 下小額隨機單。
4. 各 InstitutionalTraderAI.makeDecision() 依類型與市場訊號決策。
5. executeRetailInvestorDecisions() 建立公開 BotMarketFrame，再讓散戶策略產生 BotDecision。
6. MainForceStrategyWithOrderBook.makeDecision() 依階段、技術指標、盤口與事件下單。
7. OrderBook.processOrders(stock) 在撮合鎖內成交、結算並由成交形成價格。
8. 驗證庫存、通知模型 listener、更新 Swing EDT 上的畫面與 Competition。

一個重要現況是：主模型 tick 的散戶路徑是 executeRetailInvestorDecisions()，不是單純呼叫 RetailInvestorAI.makeDecision()。因此 Kevin 與老王的行為 Mapping 必須以實際的 RegimeAwareBotStrategy、BotPersonality 與 executeBotDecision() 為準，不能只看 RetailInvestorAI.Profile。

### 3.3 成交、歷史、Competition 與 UI 路徑

成交路徑是：

Trader → OrderBook.submit/process/market order → commitFillLocked → publishCommittedTrades → Transaction / TransactionJournal / StockMarketModel.addTransaction → listener、TransactionHistoryViewer、Competition 與 Swing 投影。

目前：

- Order 持有實際 Trader 與該 Trader 的 UserAccount。
- OrderBook 透過 UserAccount 預凍結資金或持股，再透過 AccountLedger 結算。
- 價格在成交後更新，沒有必要也不應由 NPC 身份層直接改價。
- Transaction 主要保存 traderType、buyerName、sellerName 與 Order 參照，尚無穩定 agentId。
- TraderSnapshot 尚無穩定 agentId 欄位。
- CompetitionTracker 目前主要以 TraderSnapshot.traderType 作為統計 key；十五位散戶全部是 RETAIL_INVESTOR，存在碰撞風險。
- MainView.updateTraderInfoTable() 目前第一欄使用 traderType，而 TransactionHistoryViewer 主要顯示既有名稱或型別。

## 4. 現有角色與行為宿主分析

| 現有類別 | 實際責任 | 身份現況 | Phase 1A 判斷 |
|---|---|---|---|
| MainForceStrategyWithOrderBook | 主力的吸籌、拉抬、出貨、洗盤與階段切換 | getTraderType() 為 MAIN_FORCE，預設顯示「主力」 | 最適合承接林國雄的既有行為宿主；只加身份綁定，不把 phase 當成公開 Goal |
| InstitutionalTraderAI | 外資、投信、自營商的不同參數與決策 | 型別由 Type 決定，名稱為「外資 1」等 | Black Shark Capital 與永盛投資各綁一個明確的既有 institution slot |
| MarketBehavior | 雙邊報價、深度與流動性供給 | getTraderType() 為 MarketBehavior，名稱由 MarketMaker1 等列表位置產生 | Alpha Trading 綁定第一個做市商；不使用噪音交易者代替做市商 |
| RetailInvestorAI | 散戶帳戶、委託追蹤、BotDecision 執行 | getTraderType() 對所有散戶皆為 RETAIL_INVESTOR，legacy ID 是 RetailInvestorN | Kevin、老王各綁一個既有散戶 slot；不得把所有散戶都升格為重要 NPC |
| NoiseTraderAI | 小額、隨機、短期噪音委託 | getTraderType() 使用 NoiseTraderN | 保留為背景市場參與者，不指定重要 NPC |
| Trader | AI/玩家交易者的最小交易介面 | 沒有穩定的 owner/agent identity 欄位 | Adapter 應以 delegate 方式補身份，不破壞交易介面 |
| UserAccount / AccountLedger | 資金、凍結資金、持股、凍結持股與帳務流水 | 每個 Trader 目前直接擁有一個 UserAccount，其內部有一個 ledger | 命名 NPC 只能引用既有帳戶；身份物件不得擁有餘額或持倉 |

### 4.1 林國雄的行為證據

MainForceStrategyWithOrderBook 已有明確的資金型主力流程、三層限價吸籌、拉抬、分層出貨與洗盤操作，也會依 SMA、RSI、波動、近期趨勢與 OrderBook 牆位決策。因此它是六位角色中最接近「大型本地資金、可被玩家從盤面推理」的既有宿主。

但目前 class 的 MAIN_FORCE 與「林國雄」並非同一個穩定身份；目前只有一個主力物件，且既有 phase 會被 UI 直接顯示。Phase 1B 必須把它定義為「林國雄的 legacy behavior host」，不能宣稱原 class 已經具備完整的林國雄人格。

### 4.2 Black Shark Capital 與永盛投資的行為證據

InstitutionalTraderAI.Type.FOREIGN 有較高的趨勢權重、較大的持倉上限與外資標籤，適合先承接 Black Shark Capital。建議明確綁定 FOREIGN_1，而不是只依照畫面上的「外資 1」文字搜尋。

Type.INVESTMENT_TRUST 有較偏均值、配置與較長 cooldown 的機構設定，適合先承接永盛投資，明確綁定 INVESTMENT_TRUST_1。現有兩個同型外資與兩個同型投信的差異主要來自 slot 與隨機流，而不是完整獨立人格；因此 Phase 1 的名字是穩定角色標籤，不代表 Phase 1 已完成獨立 Goal 或 Memory。

### 4.3 Alpha Trading、Kevin 與老王的行為證據

MarketBehavior.marketFluctuation(...) 會以公開市場狀態、事件、趨勢與均值回歸方式持續提供雙邊報價，並透過 OrderBook 形成深度與流動性，與 Alpha Trading 的短線交易/流動性角色最吻合。NoiseTraderAI 是隨機小額主動單，不能拿來代替做市商。

BotPersonality.forIndex(i) 目前以索引循環配置人格。由於零基底的 bot index 3 是 BREAKOUT_SCOUT，建議 Kevin 綁定 RetailInvestor4；零基底的 bot index 2 是 CONTRARIAN，建議老王綁定 RetailInvestor3。兩者在實際 tick 都要保留 RegimeAwareBotStrategy → AdaptiveBotStrategy → executeBotDecision() 的既有路徑。

## 5. 不可破壞的核心不變量

Phase 1B 的任何實作都必須符合以下不變量：

1. **OrderBook 是唯一撮合核心。** 重要 NPC 的身份層不能繞過 OrderBook 直接互換資產或改變價格。
2. **UserAccount / AccountLedger 是唯一可寫入的現金與持股真相。** Adapter 只能取得 delegate 的帳戶參照。
3. **不得新增第二個 Portfolio 真相。** AgentIdentity 只保存身份與公開描述，不保存現金、持股、平均成本或風險數值。
4. **不得複製帳戶。** 六位命名 NPC 必須各自對應一個現有 Trader；Adapter 不得呼叫 new UserAccount(...)。
5. **身份與既有交易帳戶要穩定綁定。** 顯示名、列表順序或 UI label 改變時，stable agent ID 不得改變。
6. **價格只能由真實成交形成。** Identity、Event、News 與 Career projection 都不能直接寫入股票價格。
7. **公開資訊不得變成全知 AI。** Career、玩家觀察資料與一般 UI 不得顯示 NPC 真實 Goal、Strategy、Portfolio、Memory 或下一步 action；Sandbox/Debug 也要與正常公開投影分離。
8. **固定 seed 的可重現性要維持。** 綁定身份不能重排 childRandom() 的呼叫順序，也不能額外消耗影響既有 AI 的隨機流。
9. **背景參與者仍然存在。** 其餘散戶、做市商、機構與噪音交易者不得因六個名字而被刪除、合併或停止下單。
10. **身份層可以獨立回滾。** 回滾時應只移除 Registry、Adapter、Resolver 與 projection，不需要回復 OrderBook、帳務或 AI 內部狀態。

## 6. 「Persistent」在本階段的正確解釋

目前 GameSettings 只保存 seed、模式、速度、AI API 開關與 elite bot 數量，沒有 Career、世界日期、帳戶快照或 NPC 存檔。因此 Phase 1 的 Persistent 不應被誤解成完整的 save/load。

| 層級 | Phase 1A/1B 是否承諾 | 說明 |
|---|---|---|
| Tick 內穩定 | 是 | 同一個 Trader 在所有 tick 以同一個 agentId 被辨識 |
| 單次執行期間 | 是 | 六位角色與既有 account 的 binding 不因 UI refresh 或 snapshot 重建而改變 |
| 交易歷史 | 是，先做歸屬準備 | 成交可解析到穩定 agent ID；背景角色可維持 null 或 legacy key |
| 同 seed 重建 | 是 | registry、legacy binding 與初始帳戶投影一致 |
| 跨程式重啟保存帳戶/持倉 | 否 | 屬於 Career persistence / save schema，預計在後續 Phase |
| 跨多日完整 NPC 世界 | 否 | TradingDayState、Memory、Relationship、Career 屬於後續 Phase |

建議在 Registry 或未來 schema metadata 中保留 registryVersion 與 binding schema version，但不要在 Phase 1A 增加存檔格式，也不要把 runtime account state 複製到身份物件。

## 7. Phase 1 推薦架構

### 7.1 架構決定

Phase 1 不建造完整的 MarketAgent。推薦使用以下四層：

~~~text
ImportantActorRegistry
        │
        ├── AgentIdentity（不可變身份與公開描述）
        ├── LegacyActorBinding（既有 Trader 的相容定位）
        └── ImportantActorBinder
                │
                ▼
        NamedAgentAdapter ── delegate ── 既有 Trader / 既有 AI
                │                              │
                │                              └── delegate.getAccount()
                │                                      │
                │                                      ▼
                │                              UserAccount / AccountLedger
                │
                └── ActorIdentityResolver
                        ├── TraderSnapshot / public projection
                        ├── Transaction attribution
                        ├── Competition key
                        └── log context

既有 Trader ── Order / OrderBook ── fill / settlement / price
~~~

核心決定如下：

- AgentIdentity 是 metadata，不是交易者、不持有帳戶。
- NamedAgentAdapter 初版是身份 facade/resolver，不建議在 Phase 1 直接實作第二個可送單的 Trader。
- OrderBook 繼續接收實際既有 Trader 與其 Order；Adapter 不應被當成另一名交易者送入 OrderBook。
- ImportantActorRegistry 只保存六位角色的 identity、公開描述與明確 legacy binding，不保存私有 AI state。
- ActorIdentityResolver 讓歷史、snapshot、Competition 與 log 需要身份時可以解析，但不改撮合語意。

### 7.2 為何現在不使用完整 MarketAgent

完整 MarketAgent 若在本階段加入，通常會迫使系統同時處理 Goal、Belief、Memory、Portfolio、Relationship、決策生命週期與 persistence，並容易形成第二個交易者或第二個帳戶。現有 AI 已經持有決策狀態與交易帳戶，現在建立空殼 MarketAgent 只會增加轉接成本而沒有遊戲功能收益。

因此：

- Phase 1：NamedActor + AgentIdentity + legacy adapter/binder。
- 後續 Goal/Belief/Memory 穩定後：再評估 MarketAgent 是否成為 domain aggregate。
- 若將來 MarketAgent 實作 Trader，必須以委派方式保證 getAccount() 與既有 account 是同一個 object，且不能讓同一筆 Order 同時擁有兩個 participant identity。

## 8. AgentIdentity、Stable ID 與 Registry 設計

### 8.1 AgentIdentity 最小欄位

Phase 1 的 AgentIdentity 建議為 immutable value object，只包含：

| 欄位 | 用途 | 是否允許私有推理資訊 |
|---|---|---|
| agentId | 跨 tick、歷史、log、未來 persistence 的穩定 key | 否 |
| displayName | 玩家可見的公開名稱 | 否 |
| category | 公開類別，例如 local capital、institution、market maker、retail | 否 |
| legacyTraderId | 對應現有物件的相容 key，例如 FOREIGN_1、RetailInvestor4 | 否 |
| legacyTraderType | 保留現有 MAIN_FORCE、FOREIGN、MarketBehavior 等型別 | 否 |
| importantActor | 標記是否為六位重要角色 | 否 |
| publicDescription | 玩家可以看到的非機密角色描述 | 否 |

不放入 AgentIdentity 的欄位包括：Goal、Goal phase、Belief、Memory、Relationship、Portfolio、現金、持股、平均成本、預測價格、下一個 action、私有 random state、AI prompt、真實 Strategy 與任何「真相標籤」。

### 8.2 Stable ID 格式

六個 stable ID 建議固定為：

- actor.lin_guo_xiong
- actor.black_shark_capital
- actor.yongsheng_investment
- actor.alpha_trading
- actor.kevin
- actor.lao_wang

規則：

1. 使用小寫 ASCII、固定前綴 actor. 與語意化 slug。
2. 不使用顯示名稱、列表索引、隨機 UUID、時間戳或 hash。
3. 改 UI 名稱、翻譯或 legacy label 時，stable ID 不變。
4. 只增加新角色時才增加新 ID；不因每次模擬重建而產生新 ID。
5. ID 只代表身份，不代表帳戶餘額、持倉或行為狀態。

legacyTraderId 是相容定位，不是長期身份真相。例如 RetailInvestor4 可以在未來改成別的內部生成名稱，但 actor.kevin 不應因此改變；Phase 1B 仍應先把 binding 固定並加入測試，避免依賴 list.get(3)。

### 8.3 Registry 責任邊界

ImportantActorRegistry 應該：

- 提供六個 immutable actor descriptor。
- 驗證 stable ID 唯一、displayName 不重複、legacy binding 不重複。
- 保存類別、公開描述、legacy type 與 binding schema version。
- 提供由 stable ID 查 descriptor 的查詢。
- 在啟動時把 descriptor 綁定到既有 Trader 參照。

ImportantActorRegistry 不應該：

- 建立 UserAccount、AccountLedger、Order 或 Stock。
- 儲存 balance、shares、goal、memory、prediction 或下一個 action。
- 直接呼叫 OrderBook 送單。
- 讓玩家 UI 讀取私有 AI state。
- 取代 StockMarketModel 的交易者生命週期。

## 9. 六位重要角色 Mapping Table

| Named Actor | Stable Agent ID | Existing AI Host | Existing Account Source | Legacy Trader Type | Initial Role | Phase 1 Adapter Strategy |
|---|---|---|---|---|---|---|
| 林國雄 | actor.lin_guo_xiong | MainForceStrategyWithOrderBook，目前唯一 model.mainForce | 原有 mainForce.getAccount()；8,000,000 現金、0 股 | MAIN_FORCE；目前公開名稱預設為「主力」 | 本地大型資金、具階段性操作的主力 | 以明確 MAIN_FORCE 綁定原物件；Adapter 只補身份，保留吸籌/拉抬/出貨/洗盤與原有下單流程；不把 phase 直接當成玩家可見 Goal |
| Black Shark Capital | actor.black_shark_capital | InstitutionalTraderAI，Type.FOREIGN 的 FOREIGN_1 slot | 原有 institutionalInvestors 中的外資 1；20,000,000 現金、40,000 股 | FOREIGN；目前名稱「外資 1」 | 外部大型資金、趨勢與持倉影響 | 以 explicit FOREIGN_1 binding 綁原 object；保留 Type.FOREIGN 決策與帳戶；不因命名重建機構 AI 或帳戶 |
| 永盛投資 | actor.yongsheng_investment | InstitutionalTraderAI，Type.INVESTMENT_TRUST 的 INVESTMENT_TRUST_1 slot | 原有 institutionalInvestors 中的投信 1；12,000,000 現金、25,000 股 | INVESTMENT_TRUST；目前名稱「投信 1」 | 中期機構配置、偏均值與資產配置 | 以 explicit INVESTMENT_TRUST_1 binding 綁原 object；Phase 1 保留既有型別參數；更慢的中期節奏留到後續行為 tuning |
| Alpha Trading | actor.alpha_trading | MarketBehavior 的 MARKET_MAKER_1，目前物件顯示為 MarketMaker1 /「做市商 1」 | 原有 marketMakers 第一個 object；6,500,000 現金、50,000 股 | MarketBehavior | 短線交易、雙邊報價與流動性供給 | Adapter 綁定第一個既有做市商；保留 marketFluctuation、quote refresh 與 OrderBook 深度；不得以 NoiseTraderAI 代替 |
| Kevin | actor.kevin | RetailInvestorAI 的 RetailInvestor4；主 tick 實際搭配 RegimeAwareBotStrategy 的 BotPersonality.BREAKOUT_SCOUT，bot index 3 | 原有 retailInvestors 的 RetailInvestor4 account；5,000,000 現金、0 股 | RETAIL_INVESTOR；目前名稱「散戶（RetailInvestor4）」 | 積極追價、突破型散戶 | 綁定明確 retail slot 與 bot slot descriptor；保留 executeRetailInvestorDecisions() → executeBotDecision()；不只依賴 legacy profile，也不新增 AI/account |
| 老王 | actor.lao_wang | RetailInvestorAI 的 RetailInvestor3；主 tick 實際搭配 RegimeAwareBotStrategy 的 BotPersonality.CONTRARIAN，bot index 2 | 原有 retailInvestors 的 RetailInvestor3 account；5,000,000 現金、0 股 | RETAIL_INVESTOR；目前名稱「散戶（RetailInvestor3）」 | 逆勢低接、反向判斷型散戶 | 綁定明確 retail slot 與 bot slot descriptor；保留現有 bot risk/order planner；不把 RETAIL_INVESTOR 改成六個不同 legacy type |

### 9.1 Mapping 的可信度與限制

這張表是「最小相容 Mapping」，不是宣稱現有程式已經完成六個獨立人格：

- 林國雄的宿主最接近主力，但 MAIN_FORCE 仍是舊型別。
- Black Shark Capital 與永盛投資各自選定一個 institution slot；同型的其他 slot 仍是背景機構。
- Alpha Trading 的名字建立在做市商行為吻合，不表示目前五個做市商已有五種人格。
- Kevin 與老王的選擇依實際 bot index 的人格配置，不能只依 RetailInvestorAI.Profile 推論。
- 其他 13 位散戶、其餘做市商與機構、8 位噪音交易者仍是背景參與者。

若產品未來要求角色在行為上有更強差異，應在 Goal/Belief/Memory 或後續 behavior profile Phase 設計，不能在身份 Phase 偷塞未定義的私有欄位。

## 10. Adapter、Binding 與單一帳戶模型

### 10.1 建議的綁定流程

Phase 1B 建議採以下順序，避免建構第二個 Trader：

1. 保留 StockMarketModel.initializeSimulation() 現有建立順序與現有物件。
2. 以 ImportantActorRegistry 建立六個 descriptor。
3. 在既有物件建立完成後，由 ImportantActorBinder 取得實際 object 參照。
4. 使用明確相容 binding：MAIN_FORCE、MARKET_MAKER_1、FOREIGN_1、INVESTMENT_TRUST_1、RetailInvestor4、RetailInvestor3。
5. 建立 NamedAgentAdapter(identity, delegateTrader)，其中 delegateTrader 必須是上述原物件，不是新建物件。
6. 把 object identity 登記到 ActorIdentityResolver，供 snapshot、history、Competition 與 log 查詢。

Binder 不應只寫成 marketMakers.get(0)、retailInvestors.get(3) 這種無說明的索引耦合。若目前只能用列表索引取得 object，應將索引封裝在帶有角色類型與 legacy key 的 LegacyActorBinding 中，並以測試保證初始化順序；未來改成建構時顯式註冊時，不必改 stable ID。

### 10.2 NamedAgentAdapter 的責任

Adapter 可以：

- 回傳 AgentIdentity。
- 回傳 delegate 的 Trader、legacy type 與 legacy ID。
- 透過 delegate 取得同一個 UserAccount。
- 提供「此交易者是否為重要 NPC」的 metadata。
- 協助建立公開 snapshot 與歷史 attribution。
- 提供 log context 的 agentId 與 public display name。

Adapter 不可以：

- 建立自己的 UserAccount、AccountLedger 或 Portfolio。
- 另存 cash、shares、average cost、frozen funds 或 risk。
- 取代 delegate 的 makeDecision() 或 executeBotDecision()。
- 直接呼叫 Stock 的改價 API。
- 讓同一個 underlying Trader 同時註冊為兩位重要 NPC。
- 把 MainForce phase、institution status 或 bot internal state 自動轉成公開 Goal。

### 10.3 帳戶唯一性不變量

每一位 named actor 必須滿足：

namedActorAdapter.getDelegate().getAccount() == namedActorAdapter.getAccount()

且六位 adapter 的 account reference 必須彼此不同。這裡的 identity equality 不是只比較餘額或名稱，而是確認確實指向原有帳戶物件。這可以直接防止「名字看起來綁上了，但實際下單用的是另一個帳戶」的錯誤。

## 11. 行為、OrderBook 與帳務相容策略

### 11.1 行為 owner 不變

| 命名 NPC | 行為 owner | Phase 1B 行為處理 |
|---|---|---|
| 林國雄 | MainForceStrategyWithOrderBook | 不改 phase、SMA/RSI、掛單層數與原有風控 |
| Black Shark Capital | InstitutionalTraderAI(Type.FOREIGN) | 不改外資決策函式與 cooldown |
| 永盛投資 | InstitutionalTraderAI(Type.INVESTMENT_TRUST) | 不在身份 Phase 新增中期 Goal；後續再調整節奏 |
| Alpha Trading | MarketBehavior | 不改 quote、spread、depth 與市場波動流程 |
| Kevin | RegimeAwareBotStrategy(BREAKOUT_SCOUT) + RetailInvestorAI.executeBotDecision() | 不改 BotRiskManager、SmartOrderPlanner 與委託追蹤 |
| 老王 | RegimeAwareBotStrategy(CONTRARIAN) + RetailInvestorAI.executeBotDecision() | 不改 BotRiskManager、SmartOrderPlanner 與委託追蹤 |

### 11.2 OrderBook 介面

推薦 OrderBook 繼續接收底層的既有 Trader。Identity resolver 在 OrderBook 外或 model publication 層解析身份；不要讓 Adapter 另造一份 Order participant。

這樣可以維持：

- Order 仍然持有實際 Trader 與其 account。
- 限價單資金/持股凍結仍由既有流程完成。
- 市價單、FOK、部分成交、取消與滑價檢查不變。
- commitFillLocked 仍是唯一結算點。
- 股票價格仍只在成交後更新。

若未來因 API 需求不得不讓 Adapter 實作 Trader，必須以明確測試證明 Adapter 與 delegate 回傳同一個 account，並確保送進 OrderBook 的 participant 只有一個；這不是 Phase 1 的首選方案。

### 11.3 帳務與庫存

Phase 1B 不修改 UserAccount、AccountLedger 的責任。完成六個 binding 後，應重新驗證 StockMarketModel.validateMarketInventory() 與所有既有帳戶的總現金/總持股守恆。身份 layer 不得在初始化時額外分配資產，也不得因顯示名而重新分配機構或噪音交易者持股。

## 12. 歷史歸屬、交易紀錄、Competition 與 Log

### 12.1 現況問題

OrderBook.publishCommittedTrades() 目前建立 TradeExecuted 與 Transaction 時主要使用 getTraderType()、getDisplayName() 與 Order 參照。這對 legacy UI 足夠，但不足以保證：

- 「外資 1」未來改名後仍能找到 Black Shark Capital。
- 十五位 RETAIL_INVESTOR 不會在 Competition 統計中全部碰撞。
- 交易紀錄能以穩定 agent ID 跨 tick 聚合。

### 12.2 Phase 1B 推薦方案

新增 ActorIdentityResolver，並在 model 層維護一個可回溯的 NamedActorAttributionIndex 或等價的 TransactionAttribution sidecar：

1. Registry 綁定實際 Trader object identity。
2. 成交事件或 StockMarketModel.addTransaction() 收到 Transaction 後，從買方/賣方底層 Trader 解析 agent ID。
3. 六位 named actor 寫入對應的 agentId；未命名背景 actor 保留 null，但仍保留原 traderType/displayName。
4. 歷史查詢與 Competition 優先使用 stable agent ID；沒有 agent ID 的 legacy 記錄再 fallback 到原型別或 legacy name。
5. 既有 Transaction、TradeExecuted 的舊欄位不刪除、不重命名、不把 traderType 改成 agent ID。

推薦先使用 sidecar 或 public projection，原因是它不必改變 OrderBook 的 matching record，也不必讓舊有交易記錄的建構器全部重寫。若後續真的需要將交易記錄序列化到 save/export，才在 Transaction 加入 nullable 的 buyerAgentId、sellerAgentId，並保留所有舊建構器與 legacy 欄位。

### 12.3 CompetitionTracker 相容策略

CompetitionTracker.update() 目前以 TraderSnapshot.traderType 追蹤 peak 與 drawdown。Phase 1B 應：

- 擴充 snapshot 的 optional agentId/publicDisplayName，或另建 named actor snapshot。
- named actor 有 stable ID 時，以 stable ID 作為 Competition 統計 key。
- 沒有 stable ID 的背景角色維持既有 legacy key。
- 保留 traderType 作為 UI/舊 consumer 的相容欄位。
- 對既有散戶碰撞加入回歸測試，不可把所有散戶意外合併成一位命名角色。

這是為了修正身份統計 key 的碰撞，不是移除 Competition，也不是重新設計排名規則。

### 12.4 Log Context

目前 MarketLogger、AsyncMarketLogger、LogicAudit 以 category/message、trader ID、display name 或 trader type 記錄。Phase 1B 可以在 named actor 的 log context 增加 agentId 與 legacy key，但不必改寫整套 logger：

- public log 可以記錄 stable ID、公開名稱與成交/委託結果。
- 不可把 private Goal、Memory、完整 Portfolio 或真實策略輸出到一般遊戲 log。
- legacy log 欄位維持，讓舊 log viewer 不失效。

## 13. UI、Career 與 Sandbox/Debug 邊界

### 13.1 必要與延後項目

| 項目 | Phase 1B 建議 | 原因 |
|---|---|---|
| Model public projection 能提供 stable ID 與 public display name | 必要 | 沒有 projection，UI/Competition 只能繼續依賴碰撞的 legacy type |
| 既有 participant table 顯示六位公開名稱 | 建議納入，限縮為欄位/資料投影變更 | 玩家需要辨識誰在市場中行動；不需要新 layout |
| 新增 Actor research panel | 延後 | 屬於情報與 UI 後續 Phase |
| 玩家推理、Hypothesis、Belief 顯示 | 延後 | 不屬於身份 Phase |
| 顯示真實 Goal、完整持倉、Memory、下一個 action | 禁止 | 會破壞玩家資訊不對稱 |
| 完整 Career UI 與世界總覽 | 延後 | GDD 第七、八章的長期系統 |
| MainView 全面重排 | 延後 | 避免在身份遷移引入 Swing 回歸 |
| ControlView 新增命名 NPC 操作 | 不做 | 既有 debug 控制不應成為正式玩法 |

最低風險的 UI 做法是：保留現有 table columns 與 legacy traderType，只有六個 named actor row 使用 public displayName；若現有欄位無法兼容，才增加 optional projection 欄位，不重寫整個 MainView。

### 13.2 已知的既有 Debug 表面

目前 ControlView.setSandboxToolsVisible(...) 會依 GameMode.SANDBOX 顯示或隱藏撮合引擎與主力控制工具；主力 phase 與部分狀態也已有舊 UI 顯示。Phase 1B 不應新增更多真實狀態洩漏，也不應藉命名 NPC 過早把 phase、institution status 或 bot internal state 當成玩家資訊。

建議：

- 一般模式只提供 stable ID 對應的公開名稱、類別與可觀察市場行為。
- Sandbox 可以額外顯示 agentId、legacy binding 與 delegate type 供 QA 驗證，但仍不需要顯示完整私有 state。
- 既有 MainForce phase 顯示的隔離問題列為既有技術債；除非驗收證明 Phase 1B 新 projection 造成洩漏，否則不在本階段擴大修正。

## 14. 設定、建構與 Deterministic Seed

### 14.1 設定位置

Phase 1B 建議使用 version-controlled 的 immutable Registry descriptors 或 Java 常數，內容限於：

- stable ID。
- public display name。
- public category/description。
- legacy binding key。
- 可選的 legacy behavior profile key。

不建議 Phase 1 立刻把這些資料放進 GameSettings、JSON 或新的平衡系統，因為目前 GameSettings 的責任只是 seed、模式、速度、API 開關與 elite bot 數量。把角色資料寫進存檔會讓「穩定身份」與「完整世界 persistence」不必要地耦合。

初始現金、初始持股仍由既有 AI 建構流程提供；Registry 不覆寫帳戶數值。若企劃真的要調整初始資源，應另開平衡/經濟 Phase，並同步檢查庫存守恆與勝負條件。

### 14.2 Seed 不變性

StockMarketModel.childRandom() 以父層 seed 分出子 random。Phase 1B 必須：

- 不改 initializeSimulation() 的既有 AI 建立順序。
- 不為建立 identity 額外呼叫會影響 AI 的 random。
- 不以 random 產生 stable ID。
- 優先在既有 object 建立後綁定，而不是插入新的 AI 建構。
- 以同 seed 兩次啟動比較六個 binding、帳戶快照、首批成交與既有測試結果。

如果未來改成建構時顯式註冊，必須將 random stream 的變更列為明確 migration change，不能把它當作無關重構。

## 15. Phase 1B 預計新增的 Java 類別

以下是設計中的類別，不代表本次已建立檔案：

| 預計類別 | 預計 package | 責任 | 明確不負責 |
|---|---|---|---|
| AgentIdentity | StockMainAction.model.agent | immutable stable ID、公開名稱、類別、legacy metadata | 帳戶、持倉、Goal、Memory、決策 |
| LegacyActorBinding | StockMainAction.model.agent | 描述 MAIN_FORCE、FOREIGN_1、RetailInvestor4 等相容定位 | 取代 stable ID、建立 Trader |
| ImportantActorRegistry | StockMainAction.model.agent | 保存六個 descriptor、驗證唯一性、提供查詢 | 建立 account、改價格、下單 |
| ImportantActorBinder 或 NamedActorFactory | StockMainAction.model.agent | 將 descriptor 綁到 StockMarketModel 已建立的實際 Trader | 建立第二個 AI、重排 random stream |
| NamedAgentAdapter 或 LegacyTraderAdapter | StockMainAction.model.agent | 以 delegate 方式暴露 identity、legacy type 與原 account 參照 | 擁有新 account、改變交易流程 |
| ActorIdentityResolver | StockMainAction.model.agent | 由 Trader object/legacy binding 解析 stable identity，供 snapshot、history、log 使用 | 製造新交易者或新的資料真相 |
| NamedActorSnapshot，或相容擴充現有 TraderSnapshot | StockMainAction.model.agent 或現有 model projection | 對 UI/Competition 提供 stable ID、公開名稱與現有資產投影 | 暴露 private Goal、Memory、Portfolio truth |
| TransactionAttribution / NamedActorTransactionIndex | StockMainAction.model.agent 或 model.core | 將交易 ID 與 named actor stable ID 做可選歸屬 | 改變成交、結算、價格或 journal 容量 |

實作時應先選定 NamedAgentAdapter 與 LegacyActorAdapter 其中一個正式命名，避免同時維護兩個語意相同的 facade。NamedActorSnapshot 與 transaction sidecar 只有在 consumer 真的需要時才建立，避免為了架構完整而新增空殼類別。

## 16. Phase 1B 預計修改的既有類別

| 既有類別/檔案 | 預計原因 | 風險 | Phase 1B 建議 |
|---|---|---:|---|
| StockMarketModel | 初始化後建立 Registry/Binder、公開 named projection、持有 resolver | 中 | 保留現有 lists、建立順序與 tick loop；只接身份 layer |
| StockMarketModel.TraderSnapshot | 提供 optional stable ID/public display name，或改用獨立 projection | 中 | 保留 traderType、role、extra；不得用 agent ID 覆蓋 legacy type |
| CompetitionTracker | 避免以 RETAIL_INVESTOR 統計 key 造成 named/background 碰撞 | 中高 | 有 stable ID 才使用 stable key，否則 legacy fallback；新增 collision 回歸測試 |
| StockMarketController | 將 resolver/projection 傳給既有 participant table、Competition 與 history listener | 中 | 維持既有 EDT 與更新頻率，不重寫 controller |
| MainView | 顯示六位 named actor 的 public display name | 低中 | 僅做既有欄位資料投影；不新增完整 Actor/Research panel |
| Transaction | 若 export/持久化消費者確實需要直接 agent ID | 中 | 首選 sidecar；只有必要時加 nullable buyerAgentId/sellerAgentId 並保留舊建構器 |
| TransactionJournal | 若未來需要依 agent ID 查詢歷史 | 低中 | Phase 1 優先維持 bounded journal，將 index 放在 attribution layer |
| OrderBook | 目前不需要改撮合語意 | 高 | 原則上不修改；身份解析放在成交發布或 model projection 層 |
| MainForceStrategyWithOrderBook、InstitutionalTraderAI、RetailInvestorAI、MarketBehavior、NoiseTraderAI | 這些是既有行為 owner | 高 | 原則上不修改；只有無法安全取得既有 object 參照時，才加最小註冊 hook |
| UserAccount、AccountLedger | 維持資產與帳務單一真相 | 高 | 不修改，不加入 named actor 自有餘額欄位 |
| ControlView、GameMode | 既有 Sandbox/Debug 可見性 | 中 | 不新增正式玩法控制；保留既有可見性規則 |
| GameSettings | 目前不是 Career persistence | 中 | Phase 1 不加入完整 NPC 存檔設定 |

若 Phase 1B 發現必須修改高風險類別 OrderBook、UserAccount、AccountLedger 或 AI 核心，應先停下來重新做影響分析，不應把身份需求直接擴大成核心重構。

## 17. 測試計畫與驗收案例

Phase 1A 不執行 Java 實作測試；以下是 Phase 1B 的必要測試設計。

| 測試類別 | 驗收條件 | 主要測試位置/對象 |
|---|---|---|
| Identity stability | 同一 seed 重建兩次，六個 stable ID、public name、legacy binding 一致；改 display name 不改 ID | ImportantActorRegistry、StockMarketModel |
| Registry uniqueness | 六個 ID 唯一、公開名稱唯一、binding 不重複、未知 binding 會失敗 | Registry/Binder unit test |
| Unique account binding | 六個 adapter 各自 delegate 到原 Trader；getAccount() 是同一 object；彼此無重複 account | UserAccount identity assertions、Binder test |
| No duplicate actor | named actor 數量為 6，背景 13 散戶、其餘做市商/機構、8 噪音仍存在 | StockMarketModel initialization test |
| OrderBook compatibility | named delegate 的限價、市價、部分成交、FOK、取消與滑價流程仍由 OrderBook 完成 | 既有 OrderBookAccountingTest、OrderBookStressTest 擴充案例 |
| Accounting compatibility | 成交後 available/frozen cash、available/frozen stocks、ledger audit 與平均成本正確，無負數 | AccountLedgerTest、OrderBook accounting tests |
| Inventory conservation | 新增身份層前後，總帳戶持股與市場庫存守恆 | StockMarketModel inventory validation |
| History attribution | 六位成交可解析到穩定 agent ID；背景為 null/legacy；legacy type/name 仍存在 | TransactionIdentityTest、TransactionJournalTest、attribution tests |
| Competition identity | named actor 以 stable key 聚合，同型背景散戶不被誤合併 | CompetitionTrackerTest |
| Background AI | 其餘 AI 仍初始化、仍可下單、仍能成交；六個名字不會吞掉背景 population | integration test、model tick test |
| Deterministic seed | 固定 seed 下既有首批行為與帳戶快照沒有非預期變化；身份綁定不額外消耗 random | StockMarketModelConcurrencyTest 或新增 deterministic test |
| Public/private projection | 一般 projection 只含公開名稱、類別與可觀察資料；不含 Goal、Memory、真實 Portfolio/Strategy | snapshot/projection test |
| Sandbox boundary | Sandbox 可查看 identity/binding 供 QA；Beginner/Pro 不出現新增私有狀態欄位 | GameMode/view state tests |
| UI compatibility | 若修改 table，Swing state、欄位數、EDT 更新、歷史 viewer 顯示與 Competition header 不回歸 | MainViewStateTest、panel/layout tests |
| Existing regression suite | 撮合、取消、凍結/解凍、滑價、institution、retail、noise、主力、事件、journal、併發等既有測試全數通過 | Maven Surefire 全套 |

Phase 1B 完成時至少應執行：

- mvn -q -DskipTests compile
- mvn -q test
- git diff --check
- 若有 Swing projection 變更，補做 headless 測試與一次手動啟動 UI 檢查。

本次只新增 Markdown 規劃文件，因此不以「沒有執行 Maven」作為實作缺陷；本次驗證重點是文件完整性、沒有 Java 變更與規劃是否覆蓋上述測試。

## 18. 風險、回滾、Scope Boundary 與 Definition of Done

### 18.1 主要風險

1. **Double account**：Adapter 建立新帳戶，導致畫面數值與實際下單帳戶不一致。
2. **Duplicate actor**：為了命名另建一個 AI，原本背景 AI 仍存在，造成雙倍資金與交易量。
3. **Unstable ID**：用 list index、display name 或 random 生成 ID，導致歷史跨執行斷裂。
4. **RNG regression**：Registry/Binder 插入建構流程，改變 childRandom() stream 或既有 AI 行為。
5. **History mismatch**：交易紀錄仍只有 legacy type/name，導致 named actor 聚合不穩定。
6. **Competition collision**：把六位散戶或所有背景散戶都用 RETAIL_INVESTOR 當成唯一 key。
7. **UI leakage**：把 MainForce phase、institution status 或 bot internal state 當作玩家可見身份真相。
8. **Mapping overclaim**：把現有「外資 1」或 RetailInvestor4 誤宣稱為已完成獨立人格。
9. **Scope creep**：身份工作順便加入 Goal、Memory、News、Career、完整 UI 或經濟重平衡。
10. **回歸擴散**：不必要修改 OrderBook、AccountLedger 或大型 Swing layout，讓可回滾範圍變大。

### 18.2 回滾策略

Phase 1B 應將身份 layer 做成可獨立停用的可選元件：

1. 保留原本的 AI 建構與 tick 流程。
2. 若 Registry/Binder 初始化失敗，記錄明確錯誤並停用 named projection；不可建立替代帳戶。
3. OrderBook、Transaction legacy 欄位與 AccountLedger 不因身份失敗而改走另一條路徑。
4. 回滾時移除 Registry、Adapter、Resolver、attribution sidecar 與 optional snapshot 欄位即可。
5. 以既有撮合、帳務、庫存、模型 concurrency 與 UI state 測試確認 legacy 行為恢復。

### 18.3 明確 Out of Scope

以下項目全部不屬於 Phase 1A，也不應偷偷併入 Phase 1B identity implementation：

- 完整 Goal Engine 與 Goal lifecycle。
- Belief engine 與 NPC 全知/非全知校正。
- Memory、Relationship。
- MarketAttention。
- 完整 MarketInfluence。
- PlayerHypothesis。
- Market Intelligence redesign。
- Event/News split。
- TradingDayState。
- Career persistence、跨日世界存檔與完整 multi-day simulation。
- 新 Career UI 與完整桌面 UI redesign。
- 移除或重寫 Competition。
- 移除 MainForceStrategyWithOrderBook。
- Pump、Shakeout、BullTrap 的行為重寫。
- Margin、short selling、multi-stock、FundamentalState。
- 第二套 Portfolio、第二套撮合器或第二套價格真相。
- 本 Phase 1A 的任何 Java production code 修改。

### 18.4 Phase 1A Definition of Done

本規劃視為完成，必須同時滿足：

- 六位 named actor 各有明確 stable ID。
- Mapping Table 明確指出 AI host、account source、legacy type、role 與 adapter strategy。
- 已解釋 StockMarketModel.initializeSimulation()、tick、OrderBook、Account、Competition、UI、history、log 的影響。
- 已明確禁止 double account、duplicate actor、Portfolio second truth 與 direct price mutation。
- 已決定 Phase 1 不建完整 MarketAgent。
- 已定義 adapter、registry、binding、resolver 的責任邊界。
- 已提出 history attribution 與 legacy ID coexist 方案。
- 已提出 UI、Career、Sandbox/Debug、configuration、persistence 的必要/延後邊界。
- 已提出 Phase 1B 新類別、既有類別修改點、風險、測試與 rollback。
- 已列出明確 Out of Scope。
- 本次 Git diff 只新增本規劃文件，沒有 Java production code 變更。

## A–H 交付結論

### A. Phase 1 recommended architecture

採用「AgentIdentity + ImportantActorRegistry + LegacyActorBinding + NamedAgentAdapter + ActorIdentityResolver」的薄型身份層。Adapter 只包住既有 Trader 參照，帳戶仍由原 Trader 的 UserAccount/AccountLedger 擁有；OrderBook、AI 決策、成交、結算與價格形成維持原路徑。

Phase 1 不建完整 MarketAgent，因為目前缺少 Goal、Belief、Memory 與 persistence 的成熟邊界，先建立空殼 aggregate 會增加第二真相風險。

### B. Six-role mapping table

六位角色的正式建議如下：

- 林國雄 → actor.lin_guo_xiong → MAIN_FORCE / MainForceStrategyWithOrderBook
- Black Shark Capital → actor.black_shark_capital → FOREIGN_1 / InstitutionalTraderAI(Type.FOREIGN)
- 永盛投資 → actor.yongsheng_investment → INVESTMENT_TRUST_1 / InstitutionalTraderAI(Type.INVESTMENT_TRUST)
- Alpha Trading → actor.alpha_trading → MARKET_MAKER_1 / MarketBehavior
- Kevin → actor.kevin → RetailInvestor4 + BREAKOUT_SCOUT
- 老王 → actor.lao_wang → RetailInvestor3 + CONTRARIAN

這是 explicit legacy binding，不是依顯示文字猜測，也不是新增六個 AI。

### C. Planned new Java classes

預計新增：

- AgentIdentity
- LegacyActorBinding
- ImportantActorRegistry
- ImportantActorBinder 或 NamedActorFactory
- NamedAgentAdapter
- ActorIdentityResolver
- 必要時的 NamedActorSnapshot
- 必要時的 TransactionAttribution / NamedActorTransactionIndex

這些類別目前只完成設計，尚未建立。

### D. Planned modifications to existing classes

最小修改集中在 StockMarketModel 初始化後綁定、TraderSnapshot public projection、CompetitionTracker stable key、StockMarketController/MainView 的既有資料投影，以及必要時的 transaction attribution。OrderBook、UserAccount、AccountLedger 與所有 AI 行為核心原則上不修改。

### E. Test plan

以 identity stability、registry uniqueness、exact account reference、no duplicate actor、OrderBook compatibility、帳務與庫存守恆、history attribution、Competition collision、背景 AI、deterministic seed、public/private projection、Sandbox boundary、Swing UI regression 與既有 Maven regression suite 為必要驗收面。

### F. Scope boundary

本階段只做 stable identity、既有 Trader binding、account/history projection 與最小可見名稱；不做 Goal、Belief、Memory、Relationship、Attention、Influence、Hypothesis、Event/News、Career persistence、跨日世界、完整 UI、AI 行為重寫、金融規則擴充或任何本階段 Java production code。

### G. Open decisions

目前真正需要產品/企劃確認的決定只有：

1. Phase 1B 是否要求在現有 participant table 直接顯示六位公開名稱。技術上可以只先提供 projection，但若要讓玩家辨識重要 NPC，建議預設「顯示」。
2. Phase 1B 的歷史驗收是否要求 export/save 直接帶 agentId。若只是 runtime/history viewer，建議先用 resolver/sidecar；若要做正式存檔或匯出，再在 Transaction 加 nullable 欄位。

其餘像 OrderBook 是否為唯一撮合核心、帳戶是否不可複製、六個 legacy slot 如何對應，已有程式與架構文件證據，不應再以模糊問題阻塞實作。

### H. Implementation recommendation

**YES（有條件）**：Phase 1A 的架構與 Mapping 已足夠開始 Phase 1B，但 Phase 1B 必須限縮為 identity-only migration：

- 先完成 Registry/Binder/Adapter/Resolver 與測試。
- 維持原有 AI、OrderBook、AccountLedger、seed 與 tick 順序。
- 不建立新帳戶、不建立新 Trader、不改價格與撮合。
- 先決定或採用預設的既有 participant table 名稱投影。
- 只有在測試證明必要時才改 Transaction 或 OrderBook；優先使用 model-side attribution。

本文件完成的是「可以安全開始實作」的規劃，不表示 Phase 1A 已經完成 Java Coding。
