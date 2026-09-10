# 六、事件、新聞與市場故事系統

## 1. 系統定位

事件與新聞不是用來直接控制價格。

它們的主要功能是：

- 改變角色對市場的判斷
- 觸發 Goal 重新評估
- 造成不同角色之間的立場分歧
- 製造資金衝突
- 讓市場產生故事

事件本身只提供：

「資訊與環境變化。」

真正的價格變化仍必須透過：

NPC Decision  
→ Order  
→ OrderBook  
→ Match  
→ Trade

產生。

因此禁止設計：

「利多事件直接讓股價 +5%。」

正確流程應為：

利多事件  
→ 不同角色各自解讀  
→ 有人買、有人賣、有人觀望  
→ 市場供需改變  
→ 價格形成

---

# 2. Event 與 News 分開

建議將現有系統拆成：

## Event

代表遊戲世界中真正發生的事情。

例如：

- 財報公布
- 工廠事故
- 大型訂單
- 客戶取消訂單
- 升息
- 降息
- 流動性急縮

Event 是「真實世界狀態」。

## News

代表市場參與者接收到的資訊。

例如：

Event：

公司取得大型訂單。

News A：

「公司取得海外大型 AI 訂單。」

News B：

「市場傳聞新訂單毛利率偏低。」

News C：

「法人認為利多已提前反映。」

同一個 Event 可以產生多個 News。

這樣玩家面對的不是：

「事件答案。」

而是：

「不同資訊如何影響市場。」

---

# 3. 事件具有真實狀態

每個 Event 建議包含：

- Event Type
- Severity
- Start Time
- Duration
- Fundamental Impact
- Liquidity Impact
- Uncertainty
- Public Visibility
- Reliability
- Related Actors

其中：

Fundamental Impact

代表事件對公司或市場的內部真實影響。

這個數值不一定直接公開。

例如：

大型訂單

真實基本面影響：

正向 30

但市場初期只看到：

「取得重大訂單。」

玩家不知道實際價值到底多大。

---

# 4. 事件不等於方向

同一個正面事件可能造成下跌。

例如：

公司公布財報：

營收成長 20%。

表面：

利多。

但是 Black Shark 原本預期：

+35%。

所以：

SELL。

Kevin：

看到 +20%：

BUY。

林國雄：

早在三天前完成建倉。

現在：

DISTRIBUTE。

結果：

利多公布後下跌。

玩家如果只用：

「利多 = 漲」

就會被市場教育。

這種情況應成為本作常見而合理的現象。

---

# 5. NPC Event Interpretation

每個重要 NPC 接收到事件後，不直接套固定方向。

而是執行：

Event  
→ Interpretation  
→ Belief Update  
→ Goal Evaluation

Interpretation 應考慮：

- Personality
- Current Goal
- Current Position
- Average Cost
- Risk
- Expectations
- Market Price
- Memory
- Existing Belief

例如：

相同的「大型訂單」：

Kevin：

「利多，快買。」

永盛：

「要先評估估值。」

Black Shark：

「價格已提前漲太多，利多出盡。」

林國雄：

「我已經買完，現在市場有接盤者。」

完全不同。

---

# 6. 預期差系統

事件真正影響市場的關鍵，不只是好或壞。

而是：

Actual Result − Expected Result

例如：

市場原本預期：

EPS = 10

實際：

EPS = 12

→ 正向 Surprise

但如果市場預期：

EPS = 15

實際：

EPS = 12

→ 負向 Surprise

因此未來事件應逐漸加入：

Expected Value

Actual Value

Surprise

這會讓市場更接近真正的博弈。

---

# 7. 市場預期不是單一值

不同角色可以有不同 Expectation。

例如：

財報公布前：

Kevin 預期：

EPS 11

永盛：

EPS 13

Black Shark：

EPS 15

林國雄：

EPS 12

實際：

EPS 13

那麼：

Kevin 很滿意。

永盛覺得符合預期。

Black Shark 失望。

林國雄略偏正向。

自然形成買賣雙方。

---

# 8. News Reliability｜消息可信度

新聞與傳聞應具有可信度。

例如：

### Confirmed

公司正式公告。

Reliability：

95～100%

### Credible

可信媒體或研究機構。

Reliability：

70～90%

### Rumor

市場傳聞。

Reliability：

30～70%

### Speculative

個人推測。

Reliability：

10～50%

### False

後續確認錯誤。

但玩家看到的不是固定正確率答案。

而是來源與描述。

---

# 9. NPC 對消息來源有不同信任

不同 NPC 可以對不同資訊來源有不同 Trust。

例如：

Kevin：

容易相信社群傳聞。

永盛：

偏好正式財報。

Black Shark：

重視資金流與預期差。

林國雄：

更相信價格與市場供需，而不是新聞標題。

因此同一則 Rumor：

Kevin：

迅速反應。

永盛：

IGNORE。

這會強化角色人格。

---

# 10. 消息傳播速度

資訊不一定所有人同時知道。

可以分成：

- Public Immediate
- Delayed Public
- Limited Circulation
- Rumor Spread

例如市場傳聞：

第一階段：

少數高敏感角色收到。

第二階段：

更多交易者開始反應。

第三階段：

正式新聞出現。

這樣價格可能在新聞公開前就先動。

玩家因此可能看到：

「為什麼突然有大額買單？」

過幾分鐘才看到：

「傳出大型訂單消息。」

這會增加市場真實感。

---

# 11. 玩家不應得到內線作弊

資訊差可以存在。

但不能讓玩家靠固定系統直接取得：

「未公開真實事件。」

除非遊戲未來專門設計合法情報來源。

第一版應保持：

玩家與 NPC 都只能根據各自可取得資訊做判斷。

---

# 12. Event Phase｜事件階段

重大事件可以具有生命週期。

例如：

### Phase 1：Rumor

市場開始流傳。

### Phase 2：Anticipation

角色開始提前布局。

### Phase 3：Confirmation

正式資訊公布。

### Phase 4：Reaction

大量資金重新定價。

### Phase 5：Digest

市場逐漸消化。

### Phase 6：Aftermath

事件影響降低，但持倉與記憶仍存在。

不同 NPC 可以在不同階段採取不同 Goal。

---

# 13. 事件可能改變 Goal

例如林國雄：

原 Goal：

ACCUMULATE

突然出現：

工廠重大事故。

他可能：

ACCUMULATE  
→ PAUSED

重新評估。

如果認為問題短期：

恢復 ACCUMULATE。

如果認為基本面永久惡化：

ABORTED  
→ EXIT

因此 Goal 不是不受外部世界影響。

---

# 14. 事件可以造成角色衝突

例如：

Event：

股價急跌＋恐慌新聞。

林國雄：

認為超跌。

Goal：

ACCUMULATE

Black Shark：

趨勢跌破。

Goal：

EXIT

Kevin：

恐慌。

Goal：

EXIT

老王：

喜歡接跌。

Goal：

BUILD_POSITION

這時市場自然形成：

賣方：

Black Shark + Kevin

買方：

林國雄 + 老王

玩家：

自己判斷。

這就是事件真正的功能。

---

# 15. 流動性事件

不只有新聞事件。

市場結構本身也可以形成 Event。

例如：

### Liquidity Contraction

做市商縮小報價量。

Spread 擴大。

市場深度下降。

結果：

同樣 50,000 股市價單的價格衝擊變大。

### Liquidity Recovery

深度逐漸恢復。

這類事件會改變：

「交易本身有多危險。」

---

# 16. 籌碼事件

也可以有純粹由市場角色行為產生的事件。

例如：

「某大型角色完成建倉。」

這不是新聞。

也不直接公開。

但會造成：

買方需求突然下降。

玩家只會看到：

「之前一直存在的承接突然消失。」

這本身就是故事。

---

# 17. Emergent Event｜湧現事件

部分事件不應由 Event Catalog 直接觸發。

而應由市場狀態自然辨識。

例如：

### Whale Battle

兩個大型角色在同一價格區域大量買賣。

### Liquidity Vacuum

短時間市場深度大量下降。

### Accumulation Cluster

多個大型角色同時建立部位。

### Panic Cascade

多名角色風控連續觸發。

### Short-Term Mania

追價型角色大量集中進場。

這些事件是：

「市場結果的標籤。」

而不是事先設定的劇本。

---

# 18. 市場故事系統

遊戲應將重要市場行為轉換成：

Market Story

例如：

Day 41：

Black Shark 開始大量降低部位。

Day 42：

林國雄在下跌過程持續承接。

Day 43：

股價跌破重要價格，但迅速被買回。

Day 44：

新聞公布利空。

散戶大量賣出。

林國雄完成吸籌。

Day 46：

賣壓消失，價格快速反彈。

系統不需要寫：

「林國雄成功設局。」

因為那是玩家自己的解讀。

只需保存事實。

---

# 19. Story Tag

為了盤後整理，可以將市場歷史自動標記：

- Heavy Accumulation
- Large Distribution
- Panic Selling
- Liquidity Shock
- Large Buyer Activity
- Large Seller Activity
- Failed Breakout
- Strong Absorption
- Institutional Conflict

這些 Tag 用於：

- 歷史搜尋
- 盤後分析
- 玩家研究

不是交易提示。

---

# 20. 現有 24 個 Event 的保留策略

目前事件大部分可以保留。

但需要重新分類。

## Fundamental

- 財報優於預期
- 財報低於預期
- 上調展望
- 下調展望
- 大型訂單
- 客戶取消
- 工廠停工
- 供應鏈恢復
- 股利政策

## Macro

- 意外升息
- 意外降息

## Flow

- 外資連續買超
- 外資連續賣超
- 指數納入
- 指數剔除

## Information

- 利多傳聞
- 利空傳聞
- 澄清公告

## Liquidity

- 流動性收縮
- 流動性恢復

但像：

- Pump and Dump
- Shakeout
- Bull Trap
- Panic Bargain Buying

不應繼續作為外部 Event。

因為這些其實是：

「市場角色互動結果。」

應移入：

Emergent Market Pattern。

---

# 21. Pump and Dump 的改寫

舊設計：

事件開始  
→ 主力先拉  
→ 散戶追  
→ 主力倒貨

這太像劇本。

新設計：

某大型 NPC：

持有大量低成本部位。

Goal：

DISTRIBUTE

市場突然出現正面消息。

散戶與趨勢角色開始大量買入。

大型 NPC 發現：

市場流動性與買盤變好。

Strategy：

提高賣出速度。

最後自然形成：

「看起來像 Pump and Dump。」

但並不是系統強迫價格先漲再跌。

如果市場沒有追價者：

他可能根本出不了貨。

---

# 22. Shakeout 的改寫

舊設計：

事件指定震倉。

新設計：

林國雄想 Accumulate。

但市場賣方不足。

他可能暫停承接。

價格因此自然回落。

短線角色因跌破價格而賣出。

林國雄重新開始買入。

玩家可能解讀成：

「洗盤。」

但這只是角色行為與市場反應的自然結果。

---

# 23. Bull Trap 的改寫

不是 Event：

「今天發生多頭陷阱。」

而是：

突破出現。

Kevin 與 Trend Traders：

追價。

Black Shark：

沒有跟進。

林國雄：

開始減碼。

流動性不足。

突破失敗。

系統事後可以標記：

Failed Breakout。

玩家可能稱它：

Bull Trap。

---

# 24. 事件不應保證故事結果

例如：

工廠停工事件。

有可能：

價格大跌。

也可能：

市場早就預期。

甚至：

公布後反而上漲。

這取決於：

- 預期
- 持倉
- 流動性
- NPC Goal
- 市場情緒
- 玩家行為

因此 Event 必須提供：

條件。

不能提供：

結果。

---

# 25. 玩家對事件的行動

玩家看到事件後可以：

- 立即交易
- 等待市場反應
- 查看五檔
- 觀察大戶
- 觀察成交
- 查看角色情報
- 建立假設
- 完全忽略

系統永遠不要求：

「請在事件發生後 30 秒內做出選擇。」

玩家保有完整交易自由。

---

# 26. 盤後事件分析

盤後可以呈現：

事件時間：

10:22

消息：

公司取得大型訂單。

之後 5 分鐘：

價格 +1.8%

主動買入：

+120,000 股

之後 30 分鐘：

價格 -0.7%

大型賣方活動：

增加

但不要顯示：

「正確答案：利多出貨。」

玩家自行解讀。

---

# 27. 事件與 Memory

重大 Event 應成為 NPC Memory 的來源。

例如：

Kevin：

「上次傳聞事件追價造成重大虧損。」

未來遇到類似 Rumor：

追價權重降低。

但因 Personality 仍偏高 Herding，

他可能還是會追。

只是沒有以前那麼激進。

---

# 28. 事件與 Relationship

角色可能記得：

「某次恐慌時，PLAYER 在我大量賣出期間持續承接。」

這可能讓 NPC 認為：

PLAYER = SMART_MONEY

或：

COMPETITOR

因此 Event 不只是市場事件。

也是角色關係形成的重要場景。

---

# 29. 長期事件

未來可以加入跨多日 Theme。

例如：

### AI 產業熱潮

持續 20～60 日。

不是每天：

「AI +5%。」

而是：

- 更多新聞
- 更多散戶注意
- 法人估值改變
- 成交量增加
- 不同角色更頻繁交易

形成市場大環境。

---

# 30. 市場 Regime

除了事件，世界應存在：

Market Regime。

例如：

- Bullish
- Bearish
- Sideways
- High Volatility
- Low Volatility
- High Liquidity
- Low Liquidity

Regime 不是直接決定價格。

它改變：

- 事件頻率
- NPC Goal 機率
- 風險偏好
- 做市深度
- 策略有效性

---

# 31. Regime 可以自然轉換

例如：

連續上漲  
→ 趨勢型資金增加  
→ 波動放大  
→ 大型角色開始出貨  
→ 趨勢失敗  
→ 市場轉入高波動整理

不是：

Day 20：

setRegime(BEAR);

而是盡量根據市場條件與外部事件形成轉換。

第一版可部分規則化。

---

# 32. 第一版 Prototype

第一版不需要一次重做全部 24 Event。

建議只實作四種：

### 1. 正面正式消息

測試不同角色如何解讀。

### 2. 負面正式消息

測試恐慌與承接。

### 3. 市場傳聞

測試 Reliability。

### 4. 流動性收縮

測試市場結構變化。

搭配三個主要 NPC：

- 林國雄
- Black Shark
- Kevin

就已經可以形成非常多不同結果。

---

# 33. Prototype 情境例子

Day 12。

林國雄：

已偷偷建立 180,000 股。

Goal：

ACCUMULATE。

Black Shark：

持有 120,000 股。

Goal：

FOLLOW_TREND。

Kevin：

目前空手。

突然：

市場傳聞：

「公司即將取得重大 AI 訂單。」

Kevin：

大量買入。

Black Shark：

趨勢突破，因此跟進。

林國雄：

看到市場買盤快速增加。

他的 Goal 可能：

ACCUMULATE  
→ COMPLETED

接著：

HOLD

或：

DISTRIBUTE

玩家看到：

價格上漲。

散戶大量買進。

但大額賣單也開始增加。

玩家要自己判斷：

「林國雄是不是開始倒貨？」

這就是完整的遊戲情境。

---

# 34. 本章核心原則

事件與市場故事系統必須遵守：

1. Event 不直接改變價格。
2. Event 只改變世界狀態與角色判斷。
3. 同一事件不同 NPC 可以有不同解讀。
4. 好消息不保證上漲。
5. 壞消息不保證下跌。
6. 預期差比單純利多利空更重要。
7. News 與 Event 必須分開。
8. 消息具有可信度與傳播速度。
9. NPC 對不同來源具有不同信任程度。
10. 重大事件可以跨日。
11. Event 可以改變 NPC Goal。
12. Pump、Shakeout、Bull Trap 等應盡量由市場自然形成，而不是腳本直接指定。
13. 市場故事主要由 NPC、玩家、事件與 OrderBook 的互動自然產生。
14. 玩家只能取得市場事實與有限情報。
15. 系統不替玩家解釋「真正答案」。