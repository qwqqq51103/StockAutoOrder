# Phase 3A.1 — Formal Trading UI Desktop Visual Acceptance & Productization Report

## 1. Executive Result

本 phase 的 UI productization implementation 已完成，automated acceptance 通過；
但目前執行環境無法擷取原生 Swing desktop window，因此不能宣告 rendered visual
acceptance PASS。

```text
Phase                 = 3A.1
Decision              = REVIEW_DESKTOP_UI_V1
Visual                = DESKTOP_VISUAL_ENVIRONMENT_UNAVAILABLE
Core Foundation       = FROZEN
Persistence           = FROZEN
Production default    = BELIEF_OFF
Foundation reopen     = NONE
Phase 3B              = NOT STARTED
```

## 2. Baseline 與最終驗證

本 phase 開始前的 Phase 3A baseline 為 `577 tests / 0 failures / 0 errors / 2 skipped`。
本 phase 先新增兩個 formatter tests，後續在 Computer Use 啟動驗證中發現並修正一個
JFreeChart OHLC renderer 相容性 P1，另新增一個實際繪製 detached OHLC dataset 的
renderer regression test；因此最終測試數為 580。
完整 Maven 回歸結果為：

```text
580 tests / 0 failures / 0 errors / 2 skipped
```

新增 renderer regression targeted test 為 `2 tests / 0 failures / 0 errors / 0 skipped`。
最後重新執行：

- `mvn -q -DskipTests compile`：PASS
- `mvn -q test`：PASS
- `git diff --check`：PASS（既有混合換行的 warning 不構成非零 exit）

## 3. 實際新增／修改 classes

本 phase 的 production presentation/application adapter 變更：

| Class | 變更 |
| --- | --- |
| `FormalTradingScreenPanel` | 以 split-pane 建立正式 desktop layout、OHLC／volume chart、產品化 header、order book、order entry、tabs、rebind 清理與 command loading state。 |
| `FormalTradingUiFormatter` | 新增集中式價格、金額、持股、百分比、方向、類型、狀態與 command feedback formatter。 |

本 phase 使用但不改寫 ownership 的 projection：

- `FormalTradingQueryFacade`
- `FormalTradingViewSnapshot`
- `FormalTradingCommandGateway`
- `GameSessionRuntime` generation boundary
- `GameSessionPersistenceService`

上述 projection／gateway 仍是既有 Phase 3A adapter boundary；本 phase 沒有在 UI
新增 live `StockMarketModel`、`OrderBook`、`UserAccount` 或 `AccountLedger` reference。

## 4. 實際 desktop launch audit

已用 Computer Use 協助啟動並重新掃描非 headless Java
`StockMainAction.StockMarketSimulation`。Java process 成功存活並持續輸出 market tick
log；兩次啟動都取得非零 `MainWindowHandle` 與標題
`股票市場模擬 (MVC版)`（第一次 `4591636`、第二次 `18090466`）。

第一次啟動的 stderr 暴露一個真實 UI P1：
`CandlestickRenderer` 在 `WIDTHMETHOD_INTERVALDATA` 路徑把
`DefaultOHLCDataset` 強制轉成 `IntervalXYDataset`，造成 Swing EDT 反覆
`ClassCastException`，因此當時不能判定 OHLC chart 可用。根因只在 JFreeChart renderer
與既有 detached projection 的介面相容性，沒有涉及市場核心或 candle ownership。

已將 Formal UI 的 candle width mode 改為既有 JFreeChart 相容的
`WIDTHMETHOD_AVERAGE`，並加入 offscreen 實際繪製 regression test。第二次啟動的
`UI_RENDER_EXCEPTIONS=0`，且不再出現 `ClassCastException`。

但是目前 CUA session 的 native app inventory 仍為空，無法把該原生 Swing window
交給 Computer Use 做操作或截圖。因此這次 Computer Use 證明了「可啟動、可觀察 window
metadata、可從 log 發現 renderer defect」，但不是 rendered desktop visual acceptance；
所有實際畫面尺寸仍保留 `UNAVAILABLE`。

## 5. Before／after issue audit

| Issue | Before | Change | After（自動化／程式 evidence） |
| --- | --- | --- | --- |
| 圖表 | Formal V1 主要為 close-line projection；首次 desktop launch 暴露 renderer `ClassCastException` | 使用 immutable `CandleView` 建立 JFreeChart OHLC dataset 與 volume subplot，並將 renderer width mode 改為與 `DefaultOHLCDataset` 相容的 `WIDTHMETHOD_AVERAGE` | offscreen 實際繪製 regression 通過、`UI_RENDER_EXCEPTIONS=0`；pixel readability 待人工視覺驗收 |
| 主區配置 | 正式畫面資訊層級較弱 | chart 主區＋右側 order book／order entry＋下方 tabs | 結構已建立，resize 結果待實機確認 |
| Header | 市場與玩家資料容易混在一起 | 分成「市場」與「玩家」區塊 | 獨立顯示股票、價格、漲跌、成交量、資產、現金、持股 |
| 數字 | panel 個別輸出 | `FormalTradingUiFormatter` 集中格式化 | 千分位、NT$、正負號、股數與百分比一致 |
| 訂單回饋 | 可能直接呈現 raw result／internal reason | typed result 對應玩家文字並抑制 exception detail | 可顯示接受、成交、部分成交、取消、儲存、載入與可理解失敗原因 |
| Orders | 欄位有限 | 增加原始、已成交、剩餘、狀態、Tick | 具備玩家取消所需資訊 |
| Trades | 資訊較少 | 增加 tick、方向、成交金額、對手方 | 可追蹤玩家成交 |
| Market／Participants | 容易混成單一資訊區 | 分成市場資訊與市場參與者 tabs | 公開市場指標／公開身份分離 |
| Order estimate | 缺少明確估算 | 限價使用 price×quantity，市價使用 best opposite price 並標註非保證 | 可降低誤下單風險，實際成交仍由 domain 決定 |

## 6. 最終 runtime flow

```text
GameSessionRuntime
  → FormalTradingQueryFacade.snapshot()
  → immutable FormalTradingViewSnapshot
  → one background UI worker
  → Swing EDT applySnapshot()
  → FormalTradingScreenPanel

player input
  → FormalTradingCommandGateway + SessionGeneration
  → existing runtime / persistence service
  → typed FormalCommandResult
  → EDT player-facing feedback
```

load／publish 後，controller 呼叫 `rebindAfterSessionPublish()`；panel 增加
`bindingEpoch`、清空舊 rows／chart datasets 並重新 query。舊 epoch 結果會被捨棄。

## 7. Product layout 與 hierarchy

- Header：市場與玩家兩個 titled sections，加上 generation／tick secondary status。
- 中央：chart 使用主要彈性空間；右側維持 order book 與交易命令。
- 下方：帳戶／持倉、我的委託、我的成交、市場資訊、市場參與者。
- 市場資訊 tab 內含公開事件；不直接把 internal log 塞到玩家主畫面。
- 表格 row height、數字右對齊、header 不可任意 reorder，空資料保持可讀空表。

MainView 維持既有 `1600×900` preferred／`1100×700` minimum contract；Formal
sidebar 設有 `300` minimum width。這些是 layout contract，並不替代實際 rendered
screen acceptance。

## 8. OHLC、volume 與 second truth audit

chart data path 為：

```text
CandlePatternTracker.State
  → detached CandleView(open/high/low/close/volume/bucket)
  → DefaultOHLCDataset + XYBarDataset
  → JFreeChart
```

畫面使用 `CandleView.bucket` 作為 x 軸，不在 Swing 端重新計算 OHLC。因為
`DefaultOHLCDataset` 是 `OHLCDataset` 而非 `IntervalXYDataset`，renderer 使用
`WIDTHMETHOD_AVERAGE`，避免 `WIDTHMETHOD_INTERVALDATA` 的型別轉換例外；這只改變
繪製相容性，不新增 candle truth。closed candle source 本身是 bounded（現行 tracker
保留最多 20 根），因此沒有無限累積 chart model。沒有改變價格、沒有由 UI 產生成交。

## 9. Header、formatting 與 Taiwan convention

- 上漲：紅色＋正號。
- 下跌：綠色＋負號。
- 中性：深灰色。
- 價格與金額使用兩位小數；金額使用 `NT$` 與千分位；股數附「股」。
- 顏色不是唯一語意，文字仍包含正負號與中文描述。

## 10. Order book、order entry 與 command semantics

Order book 顯示五檔買賣盤、價格、數量、筆數，best bid／ask／spread 另在 market
summary 顯示。UI 只讀 projection，不成為 matching engine。

Order entry 具備買進／賣出、市價／限價切換；市價停用價格輸入，限價啟用價格輸入。
數量必須是正整數；沒有加入 domain 未定義的整張限制。送出、取消、儲存、載入在
background worker 執行，期間停用互相衝突控制。

Gateway generation guard 仍是 stale command 的最後防線，沒有因 UI polish 旁路
`OrderBook`、`AccountLedger` 或 persistence service。

## 11. Holdings、orders、trades、market info、participants、events

- Holdings／account：可用／凍結現金、總現金、可用／凍結／總持股、平均成本、市值、估算未實現損益。
- Orders：方向、類型、委託價、原始量、已成交、剩餘、狀態、placement tick、取消。
- Trades：tick、方向、成交價、數量、成交金額、對手方。
- Market info：成交量、SMA、WAP、RSI、波動率、近期趨勢、價差。
- Participants：公開識別、名稱、類別、公開描述；沒有 private activity 時不捏造。
- Events：公開 active／history event；不顯示 internal debug log。

## 12. Information boundary

`FormalTradingViewSnapshot` 只含 detached session／market／player／public projection。
測試與靜態檢查確認未攜帶 `StockMarketModel`、`UserAccount`、`Order`、`Trader` 或
Belief／Goal／Risk 等 private cognition。Formal UI 沒有讀取 NPC private Goal、Belief、
Strategy、Memory、Relationship、private portfolio 或尚未送出的 OrderIntent。

## 13. EDT、refresh、rebind 與 stale handling

- query、command、file I/O 不在 EDT 執行。
- Swing component／table／chart mutation 在 EDT。
- 單一 daemon worker 與 `AtomicBoolean refreshQueued` 保持 refresh coalescing。
- `bindingEpoch` 使 session publish／load 後的舊 query result 不會 render。
- repeated `rebindAfterSessionPublish()` 會清除 rows、events、OHLC／volume datasets，
  並重新取得 projection。
- load 失敗時由既有 service 保持目前 session；畫面回到可操作 feedback，而不是卡在
  loading message。

## 14. Acceptance matrix

`PASS（自動化）` 表示 projection、command、lifecycle 或 code-level evidence；並不
表示已完成 rendered visual acceptance。所有尺寸與視覺可讀性仍受環境 gate 限制。

| Area | Result |
| --- | --- |
| Desktop launch | UNAVAILABLE（process 啟動成功，但 native window 不可擷取） |
| Formal tab default usability | PASS（selected component／結構；視覺待驗） |
| 1280×720 | UNAVAILABLE |
| 1440×900 | UNAVAILABLE |
| 1920×1080 | UNAVAILABLE |
| Header | PASS（結構／資料綁定） |
| Account summary | PASS（projection／formatter） |
| OHLC Candlestick | PASS（detached dataset + offscreen renderer regression；視覺待驗） |
| Volume | PASS（dataset + offscreen chart render regression；視覺待驗） |
| Order Book | PASS（五檔 projection／table binding） |
| Order Entry | PASS（market／limit controls／gateway） |
| Market Buy | PASS（existing gateway regression） |
| Market Sell | PASS（existing gateway regression） |
| Limit Buy | PASS（existing gateway regression） |
| Limit Sell | PASS（existing gateway regression） |
| Cancel | PASS（existing gateway regression） |
| Holdings | PASS（account projection／binding） |
| Orders | PASS（working order projection／binding） |
| Trades | PASS（player trade projection／binding） |
| Market Info | PASS（market projection／binding） |
| Participants | PASS（public-only projection／boundary test） |
| Public Events | PASS（public event projection／binding） |
| Save | PASS（existing persistence command regression） |
| Load | PASS（existing persistence command regression） |
| Rebind | PASS（headless screen test） |
| Repeated Rebind | PASS（四次重複 rebind test） |
| EDT discipline | PASS（headless construction／existing Swing tests） |
| Private cognition leak | 0 |
| UI second truth | 0 |
| Formal/debug separation | PASS（projection boundary／MainView coexistence audit） |

## 15. Before／after visual evidence matrix

| Evidence | Result |
| --- | --- |
| Before whole screen | UNAVAILABLE — `docs/ui/evidence/phase-3a1-before/README.md` |
| Before 1280×720 | UNAVAILABLE |
| Before 1920×1080 | UNAVAILABLE |
| After whole screen | UNAVAILABLE — `docs/ui/evidence/phase-3a1-after/README.md` |
| After 1280×720 | UNAVAILABLE |
| After 1920×1080 | UNAVAILABLE |
| Order entry | UNAVAILABLE |
| Chart／order book | UNAVAILABLE |

沒有 screenshot 檔案被虛構或以程式碼 render 結果冒充實機畫面。

## 16. Test changes

本 phase 的 test scope 為 3 個檔案：

1. 新增 `FormalTradingUiFormatterTest`：數字格式、台灣紅綠語意對應的文字、typed
   reason 與 exception detail suppression。
2. 擴充 `FormalTradingQueryFacadeTest`：OHLC high／low／open／close 合法性、volume
   非負、projection detached 與 private cognition exclusion。
3. 擴充 `FormalTradingScreenPanelTest`：headless EDT construction、連續四次
   `rebindAfterSessionPublish()`，以及將 detached OHLC dataset 實際繪製到
   `BufferedImage` 的 renderer regression，防止 JFreeChart renderer 型別轉換回歸。

既有 `FormalTradingCommandGatewayTest`、persistence generation guard、Swing lifecycle
與 full regression tests 全部保留並通過。

## 17. Core invariants

本 phase 未修改 frozen foundation。確認維持：

- `OrderBook` 是唯一 matching engine。
- `UserAccount / AccountLedger` 是唯一 writable accounting truth。
- 價格仍只由實際成交改變。
- UI 只使用 detached immutable projection。
- save/load 仍由 existing persistence service 與 atomic publish route 處理。
- stale generation command fail closed。
- 不新增 Random、UUID、時間或其他 gameplay truth source。
- private cognition 不進正式 UI。

## 18. P0／P1／P2

```text
P0 = 0
P1 = 0
P2 = 5
```

Phase 3A.1 的五項 non-blocking P2：

1. 目前工作階段無法擷取 native Swing window，實際 screenshot gate 尚未完成。
2. 1280×720、1440×900、1920×1080 的實機 resize 結果尚未證明。
3. 完整 legacy／formal information architecture convergence 尚未完成；本 phase
   保留 legacy tabs，沒有盲目刪除。
4. JFreeChart candle body 寬度、axis label 密度與互動細節尚未完成 pixel-level 人工驗收。
5. Participant observable activity projection 未捏造，留待後續玩法／情報 phase；V1 只顯示
   公開身份與公開描述。

這些 P2 不涉及 foundation correctness，也不構成 P0/P1 reopen。

## 19. Rollback

UI rollback 可移除／停用 Formal Trading tab，或回退本 phase 的
`FormalTradingScreenPanel`／`FormalTradingUiFormatter` presentation changes；既有
Phase 3A query／command facade 可繼續使用。此 rollback 不需要、也不應該 reset
Core Foundation、Persistence、OrderBook、AccountLedger 或 actor state。

## 20. Remaining risks

- 需要能擷取原生桌面的環境完成人工 screenshots 與 3 種尺寸驗收。
- JFreeChart 在不同 LookAndFeel、DPI、字型與螢幕縮放下的 readability 尚未經實機確認。
- Formal／legacy tabs 暫時並存，玩家 navigation 的最終產品收斂仍未完成。
- UI formatter 目前集中於 Formal screen，legacy UI 的全面術語統一不在本 phase。
- Computer Use 目前可以協助啟動 Java、讀取 process/window metadata 與驗證啟動 log，
  但 native Swing window 仍不在 CUA 可操作 app inventory，不能替代人工 screenshot gate。

## 21. Decision 與下一步

```text
Decision = REVIEW_DESKTOP_UI_V1
Visual   = DESKTOP_VISUAL_ENVIRONMENT_UNAVAILABLE
```

唯一 blocking gap 是 rendered desktop visual evidence 不可用，不是 Java implementation
或 foundation correctness failure；原先 chart renderer P1 已修正且有 targeted/full test
證據。建議下一步是 `MANUAL_VISUAL_ACCEPTANCE`：在可擷取 Swing 視窗的桌面環境完成
before／after screenshots、1280×720、1440×900、1920×1080 實際檢查，通過後再重新
評估 `PASS_DESKTOP_UI_V1`。本 phase 到此停止，不開始 Phase 3B。
