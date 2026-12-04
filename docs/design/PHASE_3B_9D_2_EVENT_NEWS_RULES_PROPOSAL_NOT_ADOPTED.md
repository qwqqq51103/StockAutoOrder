# Phase 3B.9D.2 事件與新聞規則提案

## 狀態

**2026-11-05：提案全文已採納為 3B.9D.2 首片產品規則。** 使用者採納四種事件原型、來源先驗、75% 流動性委託上限與平衡節奏，並選擇 Sandbox 限定、啟用期間獨立禁存讀及 Kevin 為首位解讀者。此文件名稱保留以維持既有連結；正式實作範圍與目前 Gate 見 [Phase Spec](../implementation/PHASE_3B_9D_2_EVENT_NEWS_GAMEPLAY_SPEC.md)；Planner Ready、原始 Engineering Gate 與 P2 evidence-closure re-review 均 PASS，23/23 定向測試通過，無未解 P0／P1／P2／P3。

## 建議目標

先以一個市場、四種事件原型及三名主要 NPC 建立可重現的事件循環：事件真值／來源 claim → 依收件者分批送達 → NPC 依個性與持倉解讀 → 走既有 Goal／Strategy／Risk／OrderIntent／OrderBook → 由實際委託與成交形成市場結果。玩家與 NPC 看到的內容可以不同；任何事件都不能指定股價結果。

## 建議 MVP 規則

### 四種事件原型

| 原型 | 世界狀態 | 消息與行動邊界 |
|---|---|---|
| 正面正式消息 | 公司／市場已確認的正面基本面事件 | 正式來源發布確認消息；不等於必漲。 |
| 負面正式消息 | 公司／市場已確認的負面基本面事件 | 正式來源發布確認消息；不等於必跌。 |
| 市場傳聞 | 真實事件、錯誤傳聞或尚無法驗證的 claim 彼此分離 | 傳聞可信度不決定世界真值；未驗證不能自動改標成錯誤。 |
| 流動性收縮 | 市場風險狀態，不是基本面方向訊號 | 新聞到達後，首位反應者 Kevin 的後續新 OrderIntent 數量最多降為原意圖的 75%；不直接改價，也不強制取消舊單。自主撤單仍走既有委託流程。 |

### 來源可信度

以 0–1 的內部 source-prior 作為 NPC 解讀輸入，採納初值如下。數值不顯示給玩家；玩家只看來源、文字 claim 與「正式／可信來源／傳聞／推測」類別。這些值代表 NPC 對來源的先驗權重，並不等於事件真實機率。

| 來源類別 | 建議初值 | 對應 GDD 範圍 |
|---|---:|---:|
| 公司正式公告 | 0.98 | Confirmed：0.95–1.00 |
| 可信媒體／研究機構 | 0.80 | Credible：0.70–0.90 |
| 市場傳聞 | 0.50 | Rumor：0.30–0.70 |
| 個人推測 | 0.30 | Speculative：0.10–0.50 |

正式澄清／更正是新發布的公開聲明；不得由隱藏事件真值自動替玩家或 NPC 填入「正確答案」。

### 傳播節奏選擇

正式確認消息在事件發布 tick 送達所有有權收件者。市場傳聞採平衡節奏分批傳播；表中時間均為 logical ticks，順序為 Kevin、Black Shark、林國雄、玩家公開消息、其他公開參與者。角色可因來源信任與市場證據忽略或延後採取行動。

| 節奏 | 傳聞送達 ticks | 事件有效時間 | 解讀強度衰減 |
|---|---|---:|---|
| 快節奏 | 0 / 2 / 4 / 6 / 8 | 24 ticks | 前 12 ticks 維持，後 12 ticks 線性降至 0 |
| **平衡（已採納）** | **0 / 4 / 8 / 12 / 16** | **48 ticks** | **前 24 ticks 維持，後 24 ticks 線性降至 0** |
| 慢節奏 | 0 / 8 / 16 / 24 / 32 | 96 ticks | 前 48 ticks 維持，後 48 ticks 線性降至 0 |

流動性收縮只影響新決策，採平衡節奏的 24 ticks；期限到後風險限制解除。數量為整數時不得超過原意圖的 75%，實作規格需明訂取整與結果為零的處理。未被確認或否定的傳聞到期後標示「未獲驗證」並停止影響即時解讀，不得直接視為假消息。48 ticks 到期只停止該事件對即時解讀的影響，不代表 Sandbox 中的事件真值從歷史消失。真實事件與角色 memory 是否跨日延續留在 Slice E continuation 決策，不由本提案推定。

### 場次與權限邊界

- 第一個可玩事件原型限 Sandbox 情境；不得因 G-06 已預設啟用，就推定正式事件／新聞也要在 BEGINNER、PRO 或未來 Career 預設啟用。
- Career 接入須先確認玩家公開消息 projection 與 Sandbox 真值檢視完全分離；普通玩家查詢不能讀取 `WorldEvent`、pending delivery 或 NPC 私有狀態。
- 新聞會影響未來決策，故使用獨立 sticky news latch。精確 continuation 未實作前，啟用新聞的場次拒絕 capture、save、root-bound read／load／restore 與 publish；不可借用 G-06 latch 代替新聞 gate。
- 原生 UI 仍排在玩法完成後；本切片可先以 domain projection、actor 行為與可重現測試驗收。

## 不變量與驗收方向

- 正式市場價格只由既有 OrderBook 撮合結果改變；事件只提供資訊、風險與決策輸入。
- 同一 seed 與同一 logical tick 下，事件產生與收件者傳播可重現。
- 角色只能解讀自己已送達的消息；沒有消息的安靜市場不得和資訊不可用混為一談。
- 同一事件對不同角色可以產生不同、甚至錯誤的解讀；不以固定買賣方向或固定盈虧當測試預期。
- 傳聞到期不自動變成假消息；確認／澄清須是各收件者實際收到的公開消息。
- 流動性事件不造價、不移除帳務資產，也不繞過資金、持股、風控與 OrderBook。

## 目前程式接線證據

以下是目前 source fact，不代表正式事件／新聞玩法已經實作：

- `StockMarketController.maybeTriggerScenarioEvent()` 提交手動事件；`StockMarketModel.runSimulationTick()` 先呼叫 `advanceMarketEventState()` 再執行角色決策。
- `StockMarketModel.getEventEffect()` 供 `InstitutionalTraderAI`、`NoiseTraderAI`、`MarketBehavior`、`MainForceStrategyWithOrderBook` 及模型內其他策略讀取；`refreshEventOrders()` 會因 raw Effect 狀態變動取消角色掛單。
- 舊事件歷史、設定及 market-query projection 仍可直接接觸 legacy frame／Effect；只接入 D1 delivery 而不切斷這些呼叫，不符合「消息送達後由角色解讀」的玩法邊界。
- D1 的 `StatefulNewsDeliveryRuntime` 僅處理隔離 fixture 的 `NewsDeliveryPlan`，沒有 production `WorldEvent` owner、正式 recipient identity 或 actor query。

正式實作不能只新增消息投影：需先按新場次／能力邊界停止 raw Effect 對新玩法 actor 的直通，再讓至少一名 actor 只消費自己的已送達消息，經既有 Belief／Goal／Strategy／Risk／OrderIntent／OrderBook 決策鏈行動。舊場次維持相容；新路徑不得因隱藏事件轉場直接撤單。此切換涉及 domain ownership 與資訊 contract，須在產品採納後由 Architect／Planner 完成正式 ADR 與 Phase Spec。

## 已採納的產品決策與正式實作契約

1. 已採納：四類原型、來源先驗初值、流動性 75% 新委託上限、平衡傳播與 48／24-tick 效力節奏。
2. 已採納：先限 Sandbox；啟用場次在 exact continuation 完成前使用獨立 fail-closed News latch；首位解讀者為 Kevin。
3. 本提案未定義事件自動發生頻率。D2 採明確 Sandbox typed event command，於下一個尚未關閉的 simulation tick 套用；不新增自動週期／機率，也不從 legacy engine／RNG 取樣。每個 command 必須明確選 StatementType：`CONFIRMATION`／`CLARIFICATION` 同 tick 送給全部授權 recipient；`REPORT` 使用已採納的 0／4／8／12／16 balanced schedule，Kevin 在 offset 0 收到。
4. Production runtime 使用每場最多 512 個 command、NewsItem、WorldEvent，64 個 recipient、32,768 個 delivery plan／accepted ordering identity、每 recipient 512 筆 history 的 hard limits。每個 command 可建立 0 或 1 個 WorldEvent；claim-only rumor 不需真事件。容量先檢查，超限整筆 command 拒絕；history 與 identity 保留到 session close，不沿用 D1 fixture 的無界 collection。
5. News claim polarity 與來源類別型別化。Kevin 只依自己的已送達 claim 形成 actor-local interpretation，不可讀取 WorldEvent truth。News confidence 為 source prior × freshness；age 0–23 維持 1，24–47 線性降至 0，48 到期。活躍消息按 delivery tick／sequence 調整既有 tactical confidence；同向合成、反向抑制、原策略 HOLD 不會被改成 BUY／SELL。流動性 24-tick effect 從 Kevin 實際收到 News 起算，重疊警示只套用一次 75% ceiling。

首批產品選擇及上述實作契約已記錄到 GDD／ADR／Phase。Phase 已於 2026-11-05 通過獨立 Planner Ready 與原始 gpt-6.1-terra/max Engineering Reviewer Gate；定向測試 18/18、compile 通過，無未解 P0／P1。其後 P2 垂直 trace、合法類型／傳播矩陣、來源先驗與 liquidity runtime 證據補齊，四個定向測試類別共 23/23 通過，Terra Max evidence-closure re-review PASS，無未解 P0–P3；這不代表完整 Slice D 或 G-09 已完成。
