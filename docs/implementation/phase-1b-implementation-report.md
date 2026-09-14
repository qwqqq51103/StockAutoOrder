# Phase 1B — Persistent Named Important Actors Implementation Report

> 實作狀態：完成 Phase 1 Identity Migration。  
> 工作分支：codex/phase1-gameplay-spec  
> 實作範圍：穩定身份、既有 Trader binding、public snapshot、Competition key、runtime history attribution、既有 participant table 名稱投影。  
> 明確未做：Goal、Belief、Memory、Relationship、Career persistence、AI 行為重寫、OrderBook/帳務核心重構。

本報告記錄實際完成的內容，並與原本的 Phase 1A 規劃分開。Phase 1A 規劃文件仍位於：

docs/implementation/phase-1-named-actors-plan.md

## 1. Implemented

### 1.1 新增 production classes

新增 package：

StockMainAction.model.agent

新增類別：

| 類別 | 實際責任 |
|---|---|
| AgentIdentity | immutable 的 stable ID、公開名稱、類別、legacy trader metadata 與公開描述 |
| LegacyActorBinding | 集中封裝 MAIN_FORCE、FOREIGN_1、INVESTMENT_TRUST_1、MARKET_MAKER_1、RetailInvestor4、RetailInvestor3 等 legacy 定位 |
| ImportantActorRegistry | 保存六個 immutable descriptors，驗證 ID、公開名稱與 binding 唯一 |
| ImportantActorBinder | 在既有 AI 初始化完成後，將 descriptor 綁定到現有 Trader object |
| NamedAgentAdapter | identity facade；delegate 到既有 Trader，不實作新的 Trader |
| ActorIdentityResolver | 以 Trader object identity、stable ID 與 legacy ID 做解析 |
| TransactionAttribution | runtime buyer/seller stable ID attribution value |
| TransactionAttributionIndex | 有 1000 筆容量上限的 runtime sidecar，不改 Transaction schema |

### 1.2 修改 production classes

| 類別 | 實際修改 |
|---|---|
| StockMarketModel | 在所有既有 AI 建立完成後執行 identity binding；提供 named actor/resolver/attribution 查詢；為 TraderSnapshot 增加 optional agentId 與 publicDisplayName；在 addTransaction() 記錄 sidecar |
| CompetitionTracker | stable agent ID 存在時改用 stable key 追蹤 peak/drawdown；CompetitionStanding 維持原型別但以公開名稱呈現 |
| MainView | 只把既有 participant table 第一欄改為 named actor 的 public display name；背景角色維持 legacy fallback |

### 1.3 新增或更新測試

| 測試 | 實際覆蓋 |
|---|---|
| ImportantActorRegistryTest | 六人 registry、ID/name/binding uniqueness、identity 不持有帳戶欄位 |
| TransactionAttributionIndexTest | sidecar 容量上限與新舊 attribution |
| NamedActorBindingIntegrationTest | 六人實際 binding、原帳戶 reference、同 seed、成交 attribution、背景 actor empty attribution |
| CompetitionTrackerTest | named actor 與同為 RETAIL_INVESTOR 的背景 actor 不再 collision |
| MainViewNamedActorProjectionTest | 既有 participant table 對重要角色顯示公開名稱，未命名角色維持 legacy fallback |

## 2. Six Actor Mapping

| Named Actor | Stable Agent ID | 實際 delegate | 實際 legacy binding | 帳戶來源 |
|---|---|---|---|---|
| 林國雄 | actor.lin_guo_xiong | 原有 model.mainForce 的 MainForceStrategyWithOrderBook | MAIN_FORCE | 原 mainForce.getAccount()；8,000,000 現金、0 股 |
| Black Shark Capital | actor.black_shark_capital | InstitutionalTraderAI(Type.FOREIGN) | FOREIGN_1 | 原 institutionalInvestors 的外資 1；20,000,000 現金、40,000 股 |
| 永盛投資 | actor.yongsheng_investment | InstitutionalTraderAI(Type.INVESTMENT_TRUST) | INVESTMENT_TRUST_1 | 原 institutionalInvestors 的投信 1；12,000,000 現金、25,000 股 |
| Alpha Trading | actor.alpha_trading | 第一個既有 MarketBehavior | MARKET_MAKER_1 | 原 marketMakers 第一個 object；6,500,000 現金、50,000 股 |
| Kevin | actor.kevin | RetailInvestor4；既有 bot index 3 | RetailInvestor4 | 原 retailInvestors 第四個 object；5,000,000 現金、0 股 |
| 老王 | actor.lao_wang | RetailInvestor3；既有 bot index 2 | RetailInvestor3 | 原 retailInvestors 第三個 object；5,000,000 現金、0 股 |

Kevin 與老王仍沿用原本的 RegimeAwareBotStrategy 路徑，分別保留 BREAKOUT_SCOUT 與 CONTRARIAN 的既有配置。沒有因命名而新增 RetailInvestorAI。

其餘 13 位散戶、其他做市商、其他機構與 8 位 NoiseTraderAI 都維持背景參與者。

## 3. Account Integrity

本次沒有在 identity package 建立任何 UserAccount 或 AccountLedger。

NamedAgentAdapter 的 account API 直接回傳：

namedAdapter.getDelegate().getAccount()

整合測試使用 object reference equality 驗證：

- adapter.getDelegate().getAccount() 與 adapter.getAccount() 是同一個 object。
- 六位 named actor 的 account reference 彼此不同。
- 六位 adapter 的 delegate 正好是既有 mainForce、institution、market maker 與 retail object。
- named actor 數量為 6，背景 population 沒有增加六人。

資金、持股、凍結資金、凍結持股、平均成本與帳務流水仍完全由原有 UserAccount/AccountLedger 管理。

## 4. OrderBook Integrity

本次沒有修改：

- OrderBook 撮合器。
- Price-time priority。
- partial fill。
- market order。
- FOK。
- slippage。
- account reservation。
- settlement。
- inventory conservation。
- price formation。

NamedAgentAdapter 不實作 Trader，也不會被送入 OrderBook 成為第二個 participant。既有 Trader 繼續持有 Order 與帳戶，所有 named actor 委託仍由原本的 OrderBook 完成。

既有 Transaction constructor、TradeExecuted persistence 與 TransactionJournal schema 也沒有修改。

## 5. RNG Integrity

Identity layer 沒有使用 Random。

StockMarketModel 的既有初始化順序維持不變：

Market maker → main force → retail → institution → personal → noise

ImportantActorBinder 在所有既有 AI 建立完成後才執行，沒有呼叫 childRandom()，沒有插入新的 AI construction，也沒有重排既有 random stream。

NamedActorBindingIntegrationTest 以相同 seed 建立兩個 model，確認六個 stable ID、legacy binding、public name 與初始 public snapshot 一致。

## 6. History Attribution

採用 prompt 指定的：

ActorIdentityResolver + bounded runtime TransactionAttributionIndex

實際流程：

1. OrderBook 完成交易後，原本流程仍建立 Transaction 並呼叫 StockMarketModel.addTransaction()。
2. addTransaction() 以 Transaction.getBuyer() 與 getSeller() 取得原有 Trader。
3. ActorIdentityResolver 以 Trader object identity 解析 named actor。
4. TransactionAttributionIndex 保存 transaction ID、buyerAgentId 與 sellerAgentId。
5. Transaction、TradeExecuted 與 TransactionJournal 的舊欄位維持不變。
6. 背景 actor 沒有 stable identity 時，buyer/seller attribution 使用 empty Optional，但原 legacy trader type/display name 仍存在。

Sidecar 容量與既有 MAX_TRANSACTION_HISTORY 同為 1000，避免因 attribution 造成無限記憶體成長。

整合測試已驗證：

- Kevin 買入 Alpha Trading 掛出的賣單時，交易可解析為 actor.kevin 與 actor.alpha_trading。
- 背景 RetailInvestor 與第二個 MarketMaker 的交易不會被錯誤標成 named actor。

## 7. Competition

CompetitionTracker 的計分公式、drawdown 算法、排名順序與 UX 沒有改動。

修改內容只有 key compatibility：

- named actor 有 agentId 時，以 agentId 作為 peaks/maxDrawdowns 的內部 key。
- 背景 actor 沒有 agentId 時，使用原 traderType fallback。
- CompetitionStanding 的 traderId 仍是既有輸出欄位，但 named actor 使用 publicDisplayName 顯示，避免玩家看到內部 stable ID。
- 人類玩家判斷仍依 role 或 PERSONAL legacy type。

新增測試確認 Kevin 與另一個 RETAIL_INVESTOR snapshot 會形成兩個獨立統計項目，不會因 legacy type 相同而合併。

## 8. UI

只修改 MainView.updateTraderInfoTable() 的既有資料值：

- named actor row 使用 publicDisplayName。
- 背景 actor 使用原 traderType。
- table columns、Layout、Panel hierarchy、更新節流與 EDT 流程不變。

因此現有 participant table 會顯示：

- 林國雄
- Black Shark Capital
- 永盛投資
- Alpha Trading
- Kevin
- 老王

本次沒有新增 Actor Research Panel、Market Intelligence UI、Career UI 或新 Desktop Layout。

本次也沒有把 MainForce phase、Goal、Belief、Memory、Relationship、next action、target price 或 internal confidence 加入新的 public projection。既有 MainForce phase 顯示表面仍是既有技術債，沒有在本 Phase 擴大重構。

## 9. Tests

### 9.1 實際執行結果

| 指令 | 結果 |
|---|---|
| mvn -q -DskipTests compile | 通過 |
| mvn -q test | 通過；248 tests、0 failures、0 errors、2 skipped |
| targeted identity/Competition/UI tests | 通過 |

完整回歸涵蓋：

- Registry identity。
- AccountLedger。
- Named actor binding。
- Transaction attribution。
- OrderBook accounting/stress/in-out。
- Transaction identity/journal。
- Institutional、MainForce、Retail、Noise。
- Market event soak。
- model concurrency。
- Competition。
- Swing headless/view state/panel/layout。
- chart、order viewer、transaction viewer 與其他既有測試。

### 9.2 未執行或不適用

- 沒有啟動完整 Desktop App 做人工 smoke test；本次 UI 只做既有 table value projection，且 Maven headless Swing 測試已通過。
- 沒有執行 save/load round trip；Career persistence 明確不在 Phase 1。

## 10. Remaining Gaps

以下仍未實作，且刻意保留為後續 Gap：

- Goal Engine 與 Goal lifecycle。
- Belief、BeliefConfidence。
- Memory。
- Relationship。
- NPC learning。
- MarketAttention。
- full MarketInfluence。
- PlayerHypothesis。
- Market Intelligence redesign。
- Event/News separation。
- TradingDayState。
- Career save/load。
- Multi-day persistence。
- Actor Research UI。
- 完整 UI redesign。
- MainForce 行為重平衡或移除。
- Pump/Shakeout/BullTrap redesign。
- margin、short、multi-stock、FundamentalState。

另外，現有 TraderSnapshot.extra 仍可能保存主力 phase 或機構 status，Competition 仍會將既有 extra 當作 intelligence 顯示；這是 legacy projection 的既有表面，本次沒有把它擴大為新身份真相，也沒有宣稱它已完成資訊隔離。

## 11. Git Diff Summary

### Modified

- StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java
- StockMainAction/src/main/java/StockMainAction/model/game/CompetitionTracker.java
- StockMainAction/src/main/java/StockMainAction/view/MainView.java
- StockMainAction/src/test/java/StockMainAction/model/game/CompetitionTrackerTest.java

### Added production

- StockMainAction/src/main/java/StockMainAction/model/agent/AgentIdentity.java
- StockMainAction/src/main/java/StockMainAction/model/agent/LegacyActorBinding.java
- StockMainAction/src/main/java/StockMainAction/model/agent/ImportantActorRegistry.java
- StockMainAction/src/main/java/StockMainAction/model/agent/ImportantActorBinder.java
- StockMainAction/src/main/java/StockMainAction/model/agent/NamedAgentAdapter.java
- StockMainAction/src/main/java/StockMainAction/model/agent/ActorIdentityResolver.java
- StockMainAction/src/main/java/StockMainAction/model/agent/TransactionAttribution.java
- StockMainAction/src/main/java/StockMainAction/model/agent/TransactionAttributionIndex.java

### Added tests

- StockMainAction/src/test/java/StockMainAction/model/agent/ImportantActorRegistryTest.java
- StockMainAction/src/test/java/StockMainAction/model/agent/NamedActorBindingIntegrationTest.java
- StockMainAction/src/test/java/StockMainAction/model/agent/TransactionAttributionIndexTest.java
- StockMainAction/src/test/java/StockMainAction/view/MainViewNamedActorProjectionTest.java

### Added documents

- docs/implementation/phase-1-named-actors-plan.md
- docs/implementation/phase-1b-implementation-report.md

本次沒有修改 OrderBook.java、Transaction.java、TradeExecuted persistence、TransactionJournal.java、UserAccount.java、AccountLedger.java 或五個 AI 行為核心。

## 12. Phase 1 Definition of Done

| 條件 | 狀態 |
|---|---|
| 六位角色有固定 stable ID | 完成 |
| 六位角色有 explicit legacy binding | 完成 |
| 不建立新 Trader | 完成 |
| 不建立新 UserAccount/AccountLedger | 完成 |
| 六個 adapter 指向原有 account object | 完成並有測試 |
| 背景 actor population 未增加 | 完成並有測試 |
| OrderBook 撮合語意未改 | 完成 |
| Transaction schema 未改 | 完成 |
| runtime history attribution 可取得 named buyer/seller ID | 完成並有測試 |
| legacy trader type/display name 保留 | 完成 |
| Competition stable key collision 修正 | 完成並有測試 |
| Existing participant table 顯示六位公開名稱 | 完成 |
| 不洩漏新的 private NPC state | 完成 |
| deterministic identity binding | 完成並有測試 |
| Maven compile/test 通過 | 完成 |
| Phase 2 未自動開始 | 完成 |

## 13. Recommendation

### Phase 1 是否真正完成？

**YES。**

本次完成的是可驗證的 Phase 1 Identity Migration：系統可以從初始化、既有 Trader、帳戶、OrderBook 成交、交易歷史、Competition 到 participant UI 穩定辨認六位 named actor，同時沒有建立第二個交易/帳務真相。

### 是否建議進入 Phase 2A？

**YES，但需另立任務並先進行產品 review；本次不自動開始。**

Phase 2A 可以在本 Phase 的 stable identity 與 attribution 基礎上設計有限資訊的 Goal/Belief slice，但必須繼續沿用本報告的 single-account、OrderBook-only、deterministic seed、public/private projection 與可回滾原則。
