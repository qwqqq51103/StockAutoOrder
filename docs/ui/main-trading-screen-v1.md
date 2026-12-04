# Main Trading Screen V1

Phase：`3A — Formal Trading UI V1 Foundation & Main Trading Screen`  
狀態：`IMPLEMENTED`  
日期：2026-09-20

## 1. 產品定位

V1 是接到既有 Swing `MainView` 的正式交易 workspace。它先提供一個可操作、可追蹤
session generation、且不暴露 NPC 私有認知的市場畫面；既有 legacy tabs 仍保留，方便
回溯與漸進替換。畫面資料只來自一個 detached `FormalTradingViewSnapshot`。

## 2. 畫面配置

```text
┌──────────────────────────────────────────────────────────────┐
│ 股票／價格／漲跌／市場摘要                 generation／tick │
├───────────────────────────────┬──────────────────────────────┤
│ 公開價格走勢                   │ 五檔買盤／五檔賣盤           │
│ detached candle close line     ├──────────────────────────────┤
│                               │ 交易命令、儲存、載入          │
├───────────────────────────────┴──────────────────────────────┤
│ 帳戶／持倉｜我的委託｜我的成交｜市場資訊                      │
└──────────────────────────────────────────────────────────────┘
```

### Header

顯示 symbol、最新成交價、價格變化、成交量、best bid/ask、SMA、RSI、session generation
與 simulation tick。generation/tick 是 stale command 與 post-load rebind 的可追蹤識別，
不是另一份遊戲狀態。

### Market workspace

價格圖使用 real detached candle close data；五檔以 price level 聚合後顯示價格、數量與
筆數。V1 不重做既有完整 OHLC／成交量圖，legacy chart tab 仍保留原本功能。

### Player workspace

帳戶 tab 顯示可用／凍結／總現金、可用／凍結／總持股、持倉估值與平均成本；我的委託
tab 只顯示玩家仍有 remaining 的 working orders；我的成交 tab 顯示玩家成交歷史。
取消操作只能對選取的玩家 working order 發送。

### Public information

市場資訊 tab 顯示公開 participant identity/category/description 與 active/history public
events。它不顯示任何 NPC private Goal、Belief、Strategy、Risk、portfolio 或未送出 order。

## 3. 下單與 session 操作

交易命令提供：

- 市價買入、賣出；
- 限價買入、賣出；
- 取消選取的玩家委託；
- 以 slot id 儲存目前 session；
- 以 slot id 載入 session。

送出時使用畫面最新 snapshot 的 generation。命令執行、撮合、帳務與 settlement 仍走
既有 runtime/core；若 generation 已過期，畫面收到 `STALE_SESSION`，不會嘗試套用舊畫面
的 mutation。

## 4. 更新與執行緒

- query 與 command 在單一背景 worker 執行，避免 file I/O 或 model capture 阻塞 EDT；
- Swing 元件只由 EDT 更新；
- model callback 觸發 coalesced refresh，不自行啟動新的 simulation timer；
- 一次 refresh 只提交一個背景工作，連續事件合併；
- session publish/load 會增加 binding epoch、清除舊 player rows，再抓取新 generation；
- panel close 會 shutdown worker，舊結果即使抵達也不再寫 UI。

## 5. 資料上限與空值

- OrderBook：bid/ask 各五個 price levels；
- player trades：最近 100 筆；
- public event history：最近 12 筆，加上目前 active event；
- candles：沿用 tracker snapshot 的 closed/current 範圍，不重新讀取 live chart series；
- 缺乏 best bid/ask 時顯示空深度，不把不存在的價格當成成交價；
- NaN 型技術指標顯示 `--`；
- 空 working orders／trades／events 以空表或空區域呈現，不讀取其他 actor 的資料補值。

## 6. Career／Sandbox 邊界

此 tab 的正式 projection 只允許公開市場、玩家資料與公開 participant/event 資料。任何
debug inspector、Goal／Belief 真值、actor private portfolio 或未送出 order 都不屬於本畫面。
Sandbox 真值工具若未來接入，必須另設 capability gate，不能由此 panel 偷渡。

## 7. V1 已知限制

- 目前與 legacy MainView/ControlView 並存，並非一次性重做全部 desktop IA；
- 正式 V1 圖表是 close line；完整 OHLC、成交量、Tape 與技術圖表仍在既有 legacy tabs；
- Save repository 沿用 Persistence V1 的本機 slot 與跨程序 lock/fsync 限制；
- headless test 可驗證建構、rebind 與關閉生命週期，但實際桌面視覺密度與縮放仍需在
  非 headless Swing 環境進行人工驗收。
