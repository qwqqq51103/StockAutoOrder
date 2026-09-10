# NPC Agent Refactor Skill

## 用途

當需求涉及具名 NPC、AI 決策、個性、目標、信念、記憶、關係、玩家觀察、角色研究或執行策略時使用。

## 必讀資料

1. docs/gdd/03-npc-market-roles.md。
2. docs/gdd/04-player-information-and-inference.md。
3. docs/gdd/05-player-trading-assets-and-influence.md。
4. docs/architecture/current-state.md、domain-model.md、gaps.md。
5. MainForceStrategyWithOrderBook、RetailInvestorAI、InstitutionalTraderAI、NoiseTraderAI、MarketBehavior、model/bot 與 model/strategy 的實際呼叫鏈。

## 角色決策管線

每名重要角色都應逐步走過：

MarketObservation
→ Belief／BeliefConfidence
→ AgentGoal／GoalState
→ Personality 與 Portfolio/Risk 評估
→ ExecutionStrategy
→ OrderIntent
→ Risk gateway
→ OrderBook
→ 成交或未成交回饋
→ Memory／Relationship 更新

不能把 indicator、event bias 或一個 score 直接當成角色的完整內心。

## 重構規則

- 身分：重要角色使用穩定 AgentIdentity；不要把顯示名稱或 list index 當唯一持久 ID。
- 個性：個性影響耐心、侵略性、風險、跟隨、欺騙、信心與反應延遲，但不能直接保證價格或盈利。
- 資源：所有下單受現金、凍結資金、持股、凍結持股、持倉上限、流動性、滑價和風險限制。
- 有限資訊：角色只能讀到自己的 Portfolio 和授權的 MarketObservation/News/Memory；不能讀全局 true state。
- 可犯錯：Belief 可以錯，事件可以被誤讀，策略可以失敗，角色可以虧損、退場或改變地位。
- Goal／Strategy：Goal 說明想完成什麼，Strategy 說明如何做，OrderIntent 說明這一次怎麼下單。
- 玩家：NPC 只能從玩家實際委託、成交、深度與市場反應推測玩家，不能讀未送出的計畫。
- 背景角色：沒有必要的完整 domain state 時維持 background agent；升格成重要角色時再補 Identity、歷史和可測試投影。
- 事件：不讓 NPC 取得未來事件真值；新聞的送達時間與可信度要由角色各自處理。
- 相容：既有 Trader、UserAccount、OrderBook 與 AI 先由 adapter 包裝，不建立第二個交易／帳務核心。

## 測試最低要求

- 同一公開資訊對不同角色可產生不同 Belief 或 OrderIntent。
- 角色看不到另一角色私有 Goal、Portfolio、Memory 和未送出 Order。
- 資金／持股不足、滑價超限、部分成交與取消能正確回饋 Strategy。
- 反證會降低 confidence；沒有新證據時記憶或信心可衰減。
- 固定 seed 下角色 ID、決策順序和可觀察結果可重現。
- 角色行為差異能在市場痕跡中出現，而不是只存在 Debug log。

## 交付格式

回報需說明：

- 新舊角色模型的 mapping。
- 角色可見資料與隱藏資料。
- Goal、Belief、Strategy、OrderIntent 的責任邊界。
- 失敗、部分成交、退出與恢復路徑。
- Career projection、Sandbox true-state projection 與測試結果。
