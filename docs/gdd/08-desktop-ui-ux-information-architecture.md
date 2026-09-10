# 八、桌面 UI／UX 與資訊架構設計

## 1. 本章設計目標

本作是 Desktop App，而不是手機遊戲或 Web Dashboard。

因此 UI 不應追求：

- 大量卡片
- 巨大按鈕
- 過度留白
- 每個功能拆成獨立頁面

而應追求：

- 高資訊密度
- 市場資訊同時可見
- 關鍵資訊具有清楚層級
- 下單操作快速
- 不需要頻繁切頁
- 重要角色狀態容易追蹤
- 市場異常容易被發現
- 詳細資訊可以按需展開

整體體驗應接近：

「專業交易終端 + 策略遊戲介面」

而不是：

「股票網站」。

---

# 2. 目前 UI 功能盤點

依目前遊戲功能，可以確認主要畫面至少包含以下資訊與操作。

## 市場價格區

目前具有：

- 即時股價
- K 線
- 成交量
- MA
- RSI
- MACD
- Bollinger
- KDJ
- VWAP
- 多種 K 線時間週期

K 線是目前主要市場視覺中心。

---

## Order Book 區

目前具有：

- 五檔買盤
- 五檔賣盤
- 價格
- 數量
- 大單／買賣牆資訊

Order Book 是即時市場的重要核心資訊。

---

## Tape 區

目前具有：

- 最近成交
- 成交價
- 成交量
- 主動買／主動賣判定
- 內外盤
- Delta
- 成交速度
- 平均滑價
- 連續成交訊號

---

## 玩家交易控制區

目前具有：

- 限價買進
- 限價賣出
- 市價買進
- 市價賣出
- 數量
- 最大滑價
- 快捷交易
- F1 / F2 / F3 / F4
- Ctrl+B / Ctrl+S
- Smart Buy / Sell

以及：

- 停損
- 停利
- Trailing Stop
- OCO
- Alert

---

## 玩家資產資訊

目前至少具有：

- 現金
- 持股
- 總資產
- 報酬率
- 風險資訊

---

## NPC／參與者資訊

目前具有：

- 玩家
- 主力
- 法人
- 做市商
- 散戶 AI
- Noise Trader

並可查看一定程度的：

- 現金
- 持股
- 資產
- 報酬

---

## Competition 區

目前具有：

- 排名
- Return
- MDD
- Competition Score
- Participant Rank

此區在舊玩法中具有較高重要性。

新版本將大幅降級。

---

## Event 區

目前具有：

- 市場事件
- 事件階段
- 事件狀態
- 手動事件控制
- Sandbox Event 操作

---

## Sandbox 控制區

目前具有：

- 主力 Phase
- Event
- Noise
- Matching
- AI
- 模擬速度
- Seed
- Elite AI

等開發與研究型控制。

---

# 3. 目前 UI 最大結構問題

問題並不是「功能不夠」。

恰恰相反：

目前功能很多。

真正的問題是：

**資訊層級仍然服務舊的股票模擬／競技玩法。**

目前主要資訊中心大致是：

價格  
＋ 技術指標  
＋ 五檔  
＋ Tape  
＋ 排行

但新遊戲真正重要的問題是：

「誰在做什麼？」

因此 UI 必須從：

Market Data Dashboard

轉型成：

Market Intelligence Terminal。

---

# 4. 新版 UI 的三個視覺核心

正式遊戲主畫面只能有三個真正的一級核心。

## 第一核心：市場

回答：

「現在市場發生什麼？」

包含：

- K 線
- 價格
- Volume
- Order Book
- Tape

---

## 第二核心：角色與資金

回答：

「誰可能正在做什麼？」

包含：

- Important Participants
- Large Money Activity
- Watchlist
- Suspected Actor Activity
- Attention
- Character Signals

---

## 第三核心：玩家

回答：

「我要怎麼做？」

包含：

- Position
- Cash
- P/L
- Order Entry
- Risk
- Working Orders

三者的重要性應接近：

Market  
≈ Actors  
≈ Player

而不能再是：

Chart 70%

其他功能塞剩下 30%。

---

# 5. Desktop 主畫面建議

以常見 1920 × 1080 桌面為主要設計基準。

主畫面採：

Top Bar  
＋ Left Main Market Area  
＋ Center/Right Intelligence Area  
＋ Far Right Trading Area  
＋ Bottom Information Dock

概念如下：

┌─────────────────────────────────────────────────────────────────────┐
│ Day 38  10:42 │ 股價 10.82 +1.31% │ 市場狀態 │  ▶ 1x 2x 4x  │
├───────────────────────────────────────┬─────────────────┬───────────┤
│                                       │                 │           │
│                                       │   五檔委託      │ 我的資產  │
│              K 線                    │                 │           │
│                                       ├─────────────────┤ 現金      │
│                                       │                 │ 持股      │
│                                       │   逐筆成交      │ 損益      │
│                                       │                 │           │
├──────────────────────────────┬────────┴─────────────────┤ 下單      │
│                              │                          │           │
│      市場情報 / 異常          │    重要市場角色          │ 買 / 賣   │
│                              │                          │           │
│ ● 大型買方活動增加           │ 林國雄      ●            │ 數量      │
│ ● 10.8 大單被吸收            │ Black Shark ▼            │ 價格      │
│ ● 賣牆快速撤除               │ 永盛投資    ─             │           │
│                              │ Alpha       ▲            │           │
├──────────────────────────────┴──────────────────────────┴───────────┤
│ [市場] [角色] [新聞] [我的假設] [持倉] [訂單] [歷史] [研究]       │
└─────────────────────────────────────────────────────────────────────┘

這會成為新版正式模式的主要框架。

---

# 6. Top Bar｜全域市場列

Top Bar 必須永遠可見。

不要塞太多操作。

建議只保留：

### 左側

DAY 38

交易階段：

盤前 / 開盤 / 盤中 / 尾盤 / 收盤

遊戲時間：

10:42

---

### 中央

目前價格：

10.82

漲跌：

+0.14 / +1.31%

成交量：

284K

簡潔顯示即可。

---

### 右側

市場速度：

Pause

1x

2x

4x

以及：

設定

Sandbox 模式才出現 Debug。

---

# 7. 左上：Market Chart

K 線仍然是最大單一 Panel。

約占主畫面：

40～45% 寬度

45～55% 高度。

K 線上方保留：

- 時間週期
- Indicator 選擇
- Zoom
- Auto Follow

但不應把：

MA / RSI / MACD / KDJ / BB

全部預設打開。

預設只顯示：

K 線  
＋ Volume  
＋ VWAP

其他指標由玩家自行開啟。

原因：

新版本不希望把玩家注意力重新引導回「看指標猜價格」。

---

# 8. 中上：Order Book

五檔必須與 K 線同時可見。

Order Book 顯示：

賣五  
賣四  
賣三  
賣二  
賣一  

──── Current ────

買一  
買二  
買三  
買四  
買五

每列至少：

Price

Size

Relative Depth

大額委託可以視覺強調。

但不要直接標：

「假單」

只能標：

「Large」

或顯示異常符號。

---

# 9. Order Book 行為提示

當委託發生值得注意的行為：

例如：

80K 賣單突然撤掉。

可以在該價格短暫留下：

↘ Withdrawn 80K

或者：

⚠ Large Order Removed

但幾秒後淡出。

這樣玩家會：

「看到市場行為。」

而不是等系統文字告訴他。

---

# 10. 中上第二區：Tape

Tape 與 Order Book 垂直排列。

Tape 保持快速資訊：

Time

Price

Size

Aggressor

例如：

10:42:18  10.82  3,200  BUY

10:42:17  10.81  800    BUY

10:42:16  10.80  9,500  SELL

大單可以使用：

●

等符號標示。

---

# 11. Tape Summary

Tape 上方或下方加入很小的 Summary：

Buy Aggressive 62%

Sell Aggressive 38%

Delta +32K

Trade Speed 18/s

不要再做成巨大 Dashboard。

數字是輔助。

---

# 12. 右側：Player Trading Panel

這是玩家固定操作區。

永遠可見。

由上到下：

## Portfolio

Cash

Position

Average Cost

Unrealized P/L

Liquidation Value

---

## Order

BUY / SELL

Limit / Market

Price

Quantity

% Position

Submit

---

## Working Orders

顯示目前玩家未成交單。

點擊可：

Cancel

Modify

---

## Risk

Stop Loss

Take Profit

Trailing

詳細設定可展開。

---

# 13. 快捷交易重新設計

現有：

F1

F2

F3

F4

Ctrl+B

Ctrl+S

可以保留。

但不要在主介面放一大排：

F1 F2 F3 F4 Ctrl+B Ctrl+S...

主介面只顯示主要：

BUY

SELL

快捷鍵顯示於 Tooltip 或 Settings。

避免視覺噪音。

---

# 14. 左下：Market Intelligence

這是新版新增的核心區。

它的重要性應該高於 RSI／MACD。

顯示：

## MARKET ACTIVITY

● Large Buyer Activity ↑

● 10.80 Absorption High

● Sell-side liquidity ↓

● Large Ask 42K removed

● Aggressive Buy Volume increasing

每一項都描述：

「市場事實。」

不描述：

「股票會漲。」

---

# 15. Intelligence 分級

訊息可分為：

Normal

Notable

Important

例如：

普通：

「成交速度提高。」

值得注意：

「大型買方活動提高。」

重要：

「10.80 連續吸收 82K 主動賣單但價格未跌破。」

玩家一眼就知道：

哪件事情值得看。

---

# 16. 中下：Market Actors

這是新版最重要的新增 Panel。

標題：

MARKET PARTICIPANTS

預設只顯示 Important Actor。

例如：

林國雄

Black Shark

永盛投資

Alpha Trading

Kevin

老王

每個角色顯示非常有限資訊。

例如：

林國雄

本土大型資金

近期活動：●●●●○

推測方向：偏買方

辨識信心：64%

---

# 17. 不顯示 NPC 真相

正式模式 Actor Panel 禁止：

林國雄

Cash：283,211,592

Shares：182,483

Goal：ACCUMULATE

Progress：72%

Strategy：Passive

這些全部只能存在 Sandbox。

正式模式最多顯示：

林國雄

近期市場活動：高

疑似方向：買方

近期辨識信心：中

最後活動：2 分鐘前

---

# 18. 點擊 NPC

點擊：

林國雄

開啟 Side Detail 或獨立 Dock。

不要直接跳離交易畫面。

內容：

### Profile

市場類型：

本土大型資金

玩家研究程度：

Medium

---

### Known Behavior

- 通常不喜歡追價
- 下跌時較容易增加活動
- 偏好分批交易

---

### Recent Suspected Activity

Day 36：

疑似大量承接

Day 37：

活動降低

Day 38：

大型買方行為增加

---

### My Notes

玩家自行輸入。

---

# 19. Actor Watchlist

玩家可以 ★ 某角色。

例如：

★ 林國雄

★ Black Shark

Watchlist 角色的異常資訊會優先出現在：

Market Intelligence。

例如：

「★ 疑似林國雄相關資金活動增加。」

這會讓玩家自己決定：

我要研究誰。

---

# 20. Bottom Dock

底部使用 Tab。

但不要把所有東西都塞在主畫面。

建議：

市場

角色

新聞

我的假設

持倉

訂單

歷史

研究

其中主畫面始終保持：

Chart + Book + Tape + Actors + Trading

其他詳細資料使用 Bottom Dock。

---

# 21. 我的假設

新增：

HYPOTHESES

例如：

林國雄正在吸籌

Confidence：

██████░░░░ 60%

Evidence：

+ 下跌持續承接

+ 10.8 有大量吸收

- 今日活動下降

玩家可以：

Add Evidence

Remove Evidence

調整自己的 Confidence。

系統不判斷：

對／錯。

---

# 22. 新聞

新聞 Panel 顯示：

Time

Source

Headline

Status

例如：

10:22

MarketWire

「傳公司可能取得大型 AI 訂單」

[RUMOR]

之後：

11:35

Company

「公司公告取得新訂單」

[CONFIRMED]

玩家可以直接看到：

資訊是怎麼演化的。

---

# 23. 排行榜降級

目前 Competition Ranking 不再佔據正式主畫面。

改為：

Career → Market Statistics

玩家有需要才看。

因為：

「我現在第 3 名。」

已經不是遊戲主要問題。

重要的是：

「誰正在市場裡做什麼？」

---

# 24. Master Phase 移除

正式 UI 不再顯示：

主力階段：

吸籌

拉抬

出貨

洗盤

這等於直接破壞新玩法。

如果某個角色真的在吸籌：

玩家必須自己推理。

Sandbox 才可以顯示：

林國雄

Goal = ACCUMULATE

Progress = 74%

---

# 25. Sandbox UI 完全分離

這點非常重要。

不要把：

正式玩家資訊

和：

Developer Debug Controls

混在一個 Dashboard。

建議頂部：

MODE：

CAREER

SANDBOX

進 Sandbox 後才增加：

- True Goal
- True Holdings
- Belief
- Memory
- AI State
- Event Trigger
- Master/Agent Controls
- Seed
- Noise
- Matching Params

正式 Career 完全看不到。

---

# 26. 盤前 UI

盤前不需要五檔高速更新。

主畫面可以變成：

┌────────────────────────────────────────────────────┐
│ DAY 38 │ PRE-MARKET                                │
├─────────────────────┬──────────────────────────────┤
│ 我的資產             │ Overnight / News             │
│ Cash                │                              │
│ Position            │ 公司公告                     │
│ P/L                 │ 市場傳聞                     │
├─────────────────────┼──────────────────────────────┤
│ Watchlist           │ 昨日市場回顧                 │
│ 林國雄               │ Large Buyer Activity         │
│ Black Shark         │ Liquidity                     │
├─────────────────────┴──────────────────────────────┤
│                   開始交易日                       │
└────────────────────────────────────────────────────┘

盤前是：

「建立今天假設。」

---

# 27. 盤中 UI

盤中就是完整 Trading Terminal。

優先順序：

1. Price
2. OrderBook
3. Tape
4. Important Actor
5. Intelligence
6. Player Order
7. News
8. Indicators

注意：

Indicators 已經掉到第八。

這是有意的。

---

# 28. 收盤／盤後 UI

收盤後不要只顯示：

今天 +5%。

應顯示：

## TODAY

Open

High

Low

Close

Volume

---

## MY DAY

P/L

Trades

Position Change

Market Impact

---

## IMPORTANT MARKET ACTIVITY

10:22 Large Buyer appeared

10:47 Major sell wall removed

11:04 Heavy absorption

12:15 Large seller activity

---

## ACTORS

林國雄：

Activity ↑

Black Shark：

Activity ↓

Kevin：

High Activity

注意：

仍不公開 Goal。

---

# 29. UI 要讓玩家「看故事」

例如：

10:31

MARKET INTELLIGENCE

「大量主動賣單正在 10.80 被吸收。」

旁邊：

MARKET ACTORS

★ 林國雄

Activity ↑

然後：

10:36

10.80 沒跌破。

10:45

價格變成 10.95。

玩家自然產生：

「剛剛是不是林國雄在吃？」

這就是 UI 的成功。

不是系統彈：

「林國雄吸籌成功！」

---

# 30. UI 不要一直 Popup

即時交易介面最忌諱：

Popup 疲勞。

普通情報：

放 Intelligence Feed。

重大 News：

Top Banner 短暫提示。

真正需要玩家確認的行為：

才 Modal。

例如：

市價買進 500,000 股

預估將吃掉大量市場深度。

這種才需要確認。

---

# 31. 色彩語言

整套 UI 應建立一致 Semantic Color。

例如：

上漲／買方

一種固定顏色。

下跌／賣方

另一種固定顏色。

Information

中性色。

Warning

警示色。

Rumor

特殊資訊色。

不要讓：

紅色有時代表漲，

有時又代表危險，

有時又代表 NPC。

同一顏色只能有穩定語意。

---

# 32. 字體與密度

Desktop Trading App 應使用較緊湊資訊密度。

建議：

主要價格：

24～30 px

Panel Title：

13～15 px

一般資料：

12～14 px

次要資料：

11～12 px

避免大量：

20～24 px 巨大 Dashboard 字體。

資訊必須能在 1920×1080 同時看到。

---

# 33. Panel Resize

因為是 Desktop App，

主區域應支援 SplitPane Resize。

例如玩家可以：

拉大 K 線。

或者：

拉大 Market Actor。

Preferences 保存玩家布局。

這比設計死尺寸更適合交易終端。

---

# 34. 預設 Layout 與自訂 Layout

正式提供：

Default Layout

但未來可以允許：

Save Workspace

例如：

Trading

Actor Research

Market Analysis

玩家可以保存不同工作區。

第一版 Prototype 只需要 Default Layout。

---

# 35. 最重要的 UX 原則：Progressive Disclosure

不能把全部資訊一次顯示。

例如 NPC：

主畫面只看到：

林國雄

● High Activity

Suspected Buy

點擊才看到：

Recent Activity

再點 Detailed Research 才看到：

30-day Behavior History

這叫：

Progressive Disclosure。

桌面高資訊密度不等於：

所有資料一起塞出來。

---

# 36. 主畫面資訊優先權

P0｜永遠可見

- Price
- Chart
- OrderBook
- Tape
- Position
- Buy / Sell
- Important Actors
- Market Intelligence

P1｜一次點擊

- News
- Actor Detail
- Working Orders
- Risk
- Hypothesis
- Recent Events

P2｜詳細頁

- Historical Research
- Career Statistics
- Full Participant Analysis
- Long-term Market History

P3｜Sandbox Only

- True Goal
- True Portfolio
- True Belief
- True Memory
- AI Debug
- Event Controls

---

# 37. 第一版 Desktop Prototype 建議尺寸

以：

1920 × 1080

為主要基準。

概念比例：

左側 Market Chart：

約 48%

中央 Market Microstructure：

約 20%

右側 Player Trading：

約 18%

剩餘區域／間隔：

約 14%

下半部分由：

Intelligence + Actors

共同使用。

如果解析度不足，

優先保留：

Chart  
Book  
Trading

Actors / Intelligence 可轉 Dock。

---

# 38. 新舊 UI 最大差異

舊版的視覺問題：

「我現在要看哪一個股票數字？」

新版的視覺問題應該變成：

「市場現在發生什麼？」

↓

「誰可能正在做？」

↓

「我要怎麼處理？」

因此主要資訊流程應為：

MARKET  
→ INTELLIGENCE  
→ ACTOR  
→ DECISION  
→ ORDER

而不是：

INDICATOR  
→ BUY / SELL。

---

# 39. Codex 實作時的 UI 原則

因 Codex 無法可靠理解實際 Runtime 畫面時，不應只給：

「把 UI 做漂亮。」

而必須給：

### Layout Region

在哪個區域。

### Size / Weight

佔多少比例。

### Component Hierarchy

裡面有哪些元件。

### Priority

是否必須永遠可見。

### State

盤前、盤中、盤後顯示什麼。

### Interaction

Click、Double Click、Hover 發生什麼。

### Forbidden Information

正式模式不得顯示什麼。

如此 Codex 才能根據規格實作，而不是自行猜 UI。

---

# 40. 第八章核心原則

1. Desktop 優先，不採 Mobile UI 思維。
2. 高資訊密度，但必須有資訊層級。
3. K 線仍是重要核心，但不再獨占畫面。
4. 五檔與 Tape 必須盤中持續可見。
5. Important Actors 升為一級資訊。
6. Market Intelligence 升為一級資訊。
7. 技術指標降為輔助工具。
8. 排行榜降為歷史／統計資訊。
9. 主力 Phase 從正式模式完全移除。
10. NPC 真實 Goal／持股／Memory 僅 Sandbox 可見。
11. 玩家交易區必須固定可見。
12. 玩家不應為了下單頻繁切換頁面。
13. 詳細角色研究使用 Progressive Disclosure。
14. 普通事件禁止大量 Popup。
15. Career 與 Sandbox UI 必須明確區隔。
16. 市場資訊描述「發生什麼」，不能直接說「應該買／賣」。
17. UI 最終必須服務「觀察人、猜意圖、做決策」這個核心玩法。
18. Layout 應支援 Desktop Split / Resize，而非全部固定像素。