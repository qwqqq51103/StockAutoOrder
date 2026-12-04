# 第九章：下一階段玩法實作企劃

## 0. 文件定位

本章是把第一至第八章 GDD 轉成「專業遊戲企劃可以接續拆解、工程可以逐步驗證」的下一階段玩法藍圖。它是目標設計與切片規格，不代表目前 Java 專案已經完成。

第一階段不追求一次做完完整生涯、所有事件或所有 NPC。第一個可玩版本要先證明一件事：

> 玩家能不能只靠市場上留下的痕跡，推測一名有名字、有資產限制、有個性且可能犯錯的角色正在做什麼，並在錯誤成本可控的情況下用真實委託驗證自己的推理。

## 1. 一句話產品定義

這是一款以真實訂單簿撮合為底層、以觀察市場參與者和推理其意圖為核心的長期股市策略模擬遊戲。玩家不是在找一個永遠正確的買賣按鈕，而是在不完整資訊、資金限制、角色互相誤判與市場反作用下，建立自己的交易風格與市場影響力。

## 2. 玩家體驗目標

### 玩家應該感受到

- 市場上的異常不是答案，而是值得調查的線索。
- 同樣的事件，對不同角色可能代表不同的風險、機會與持倉處置。
- 角色會留下可重複辨認但不完全固定的痕跡；玩家的任務是形成較好的模型，不是背腳本。
- 玩家越有錢，越難安靜地進出市場，也越容易成為別人的研究對象。
- 一次判斷錯誤不會直接結束生涯，但會改變資產、聲譽、研究紀錄與之後的選擇。

### 不應該變成

- 技術指標亮起就必然買入或賣出的自動答題器。
- 事件彈出後直接告訴玩家正確方向的新聞遊戲。
- NPC 只是不同顏色、不同資金量、固定順序執行同一套路。
- 以永久技能、等級或劇情贈送資金取代實際成交與風險管理。
- Career 內打開一個面板就看見 NPC 的真實目標、庫存與下一步。

## 3. 核心遊戲循環

| 步驟 | 玩家行為 | 系統反應 | 玩家要承擔的風險 |
|---|---|---|---|
| 觀察 | 看 K 線、成交明細、五檔、量能、流動性、新聞與角色活動 | 持續產生市場痕跡；不直接給答案 | 資訊可能過時、片段或互相矛盾 |
| 發現異常 | 注意大單、撤單、吸收、價量背離、角色活動改變 | 將異常標成事實或重要程度 | 異常可能是偶然、噪音或錯誤歸因 |
| 形成假設 | 記錄某角色可能在吸籌、減碼、測試流動性等，填寫信心與證據 | 保存玩家假設，不替玩家判定真偽 | 信心過高會放大錯誤 |
| 執行交易 | 使用限價、市價、分批、被動掛單或延後執行 | 委託進入同一個 OrderBook，受現金、庫存、流動性與滑價約束 | 未成交、部分成交、價格衝擊與被其他角色發現 |
| 觀察反應 | 看成交後價格、深度、角色注意力與後續下單 | 角色更新信念、目標、策略與關係 | 原本的推理可能被市場反駁 |
| 修正模型 | 減少、反向、等待或承認假設失效 | 歷史與記憶累積成日後研究資料 | 錯誤處置會造成回撤與聲譽變化 |
| 結算 | 交易日結束後檢視資產、已實現/未實現損益、回撤與線索 | 保存跨日世界、事件、新聞、角色狀態與市場歷史 | 隔夜風險與隔日新聞跳空 |

這個循環的關鍵不是「觀察後馬上交易」，而是允許玩家選擇等待、試單、分批、放棄或反向驗證。

Career 每日階段、DAY 委託、收盤、持倉隔夜與續存邊界依 2026-11-06 已採納的 E0-1～E0-9 決策執行；E1/E2 runtime 已完成。E4.9 已證明正式 Career facade 可在同一記憶體場次完成 20 日研究、真實交易與收盤延續；E4.10 新增可信 Career 本人成交的全 owner 分頁查詢；E4.11 已可將歷史成交列附加至 PlayerResearch 假設，沿用同場次 generation + transactionId 語義。E3B.36G 已把玩家 E0-8 candidate owner 接入 PlayerResearch、公開情報 transition archive、成交／帳戶／委託簿／LIMIT 七-owner 同切面；附件來源 lifetime join 與 all-owner continuation 仍未證明，Career storage 仍 `UNSUPPORTED`。跨程序續存與正式應用入口仍未完成。本節描述完整目標循環，不代表目前已有 UI 可開始 Career 或能跨程序續玩。

## 4. 第一個可驗證的交易日

### 4.1 盤前

玩家可以看到：

- 前一日收盤參考、持倉、現金、平均成本、損益與回撤。
- 前一日已送達且玩家有權查看的公開 News，以及公開事件狀態；不得讀取未送達 News 或 WorldEvent 真值。
- 關注清單、上一日歷史、角色研究紀錄與自己未完成的假設。
- 今日交易階段、剩餘時間與可用風險預算。

盤前不推進市場 logical tick，也不執行一般交易；玩家明確開始開盤階段後才進入交易日。Career 隔夜 News／事件的 PRE_MARKET publication contract 尚待獨立規格。

玩家不能在正式模式看到：

- NPC 的真實目標、真實庫存、未送出委託、預定進場時間或事件未公開真值。

### 4.2 開盤

隔夜持倉、已送達 News 與流動性變化造成開盤差異。前一日未成交的一般委託均為 DAY，收盤時逐筆取消；Career prototype 不保留 overnight／GTC 委託。系統讓玩家驗證昨日假設，但不保證開盤朝預期方向走。角色只能在開盤決策 tick 行動；價格變動仍只能由 OrderBook 實際成交產生。

### 4.3 盤中

盤中是主要決策時間。NPC 可以建立部位、減碼、測試深度、追價、撤單、等待、回補或改變執行方式。每個動作必須通過正常訂單與帳務流程。

### 4.4 收盤與盤後

收盤先停止新下單與新 tick 決策，再以穩定委託身份逐筆取消尚未完成的 DAY 委託、釋放凍結資產並記錄結果。此流程可停留在 `CLOSE_PENDING` 並安全重試；任一撤單或資產釋放尚未完成時不得進入下一日。持倉跨日保留。Career crash/load recovery 與 durable close checkpoint 要到 E3 exact continuation 完成後才承諾；E2 的同場次重試不代表可以跨程序恢復。

收盤價取當日最後一筆實際成交價；當日無成交則沿用前一收盤價。Career Day 1 若此前沒有成交，以 session 初始化 Stock 價作 Day 0 參考並標示無成交，不建立合成成交或直接指定價格。沿用現有帳務成本與損益語義；首個 20–30 日 prototype 不加入股息、拆併股、融資、融券或隔夜利息。收盤後可檢視：

- 玩家和 NPC 的現金、持倉、平均成本、已實現與未實現損益。
- 市場成交、價格、深度、籌碼集中度與角色活動歷史。
- 當日事件、新聞傳播、玩家假設是否仍有效，以及角色對玩家的注意力。

盤後不是只顯示分數的結算畫面，而是玩家整理證據、修正研究模型、安排隔日觀察重點的研究時間。

## 5. 第一個垂直切片的角色陣容

第一個 Career 原型只需要六名完整角色；其他背景流動性由既有 AI 暫時承擔。六名角色應以「可辨識的行為簽名」區分，而不是用 UI 直接標上正確答案。

| 角色 | 初始定位 | 可觀察行為簽名 | 主要限制／可能失誤 |
|---|---|---|---|
| 林國雄 | 本地大型資金、耐心、重視成本 | 分層被動買單、吸收賣壓、較少追價；在流動性變差時改變節奏 | 可能過度相信成本區，庫存集中後無法快速退出 |
| Black Shark Capital | 外部大型資金、進出果斷 | 大額主動成交、深度快速改變、撤單與再報價速度快 | 滑價與市場注意力高，方向錯時回撤大 |
| 永盛投資 | 中期配置型資金 | 反應慢但持倉週期長，事件後逐步調整 | 不能快速應對短線反轉，可能錯過流動性窗口 |
| Alpha Trading | 短線交易／做市型角色 | 重視價差、深度與短期失衡，常在流動性變化時調整 | 遇到單邊行情可能被動累積錯誤庫存 |
| Kevin | 高波動偏好的積極散戶 | 追突破、較常使用市價或較激進價格、容易受近期勝負影響 | 資金和風險承受力有限，連敗後可能停手或追損 |
| 老王 | 逆向與價值觀察者 | 反市場情緒、等待極端失衡、低頻試單 | 可能太早逆勢，等待期間也可能承擔持倉成本 |

角色的真正持倉、目標與信念只在 Sandbox/Debug 可見。Career 只顯示「活動、疑似方向、證據強度、最近痕跡與玩家研究結果」。

## 6. NPC 決策鏈

每名完整 NPC 的決策應沿著以下順序：

市場觀察 → 形成或修正 Belief → 評估 Goal → 選擇 Strategy → 檢查 Portfolio/Risk → 產生 OrderIntent → 送入 OrderBook → 取得成交與市場反應 → 寫入 Memory/Relationship

### 6.1 Goal

Goal 是「想完成什麼」，例如建立部位、減少集中風險、提供流動性、退出、測試深度或跟隨趨勢。Goal 必須有建立、啟用、暫停、完成、失敗與中止狀態。

### 6.2 Strategy

Strategy 是「準備怎麼做」，例如分層掛單、被動等待、參與率執行、突破追價、事件後延遲確認或反向試單。

### 6.3 Belief

Belief 是角色對市場、事件、其他角色或玩家的解釋，不是全局真相。每個 belief 必須有來源、信心、更新時間、可被反駁的證據與可能過期時間。

對玩家的辨識採漸進歸因：NPC 起初只能觀察匿名公開痕跡；重複的公開委託與成交可增加歸因證據，但 NPC 仍可能把痕跡誤認成玩家。低活動期間會讓注意度下降。首個 G-06 切片只限老王；其數值、同場次記憶與 session-latched 存檔邊界已由 2026-11-05 決策及 Phase 3B.8E.1 明確定義。跨角色差異與跨存檔 continuation 另行處理。

### 6.4 OrderIntent

OrderIntent 只描述一次可執行的意圖：方向、數量範圍、價格／市價方式、有效時間、最大可接受滑價、原因標籤與風險檢查結果。OrderBook 不需要知道 NPC 為什麼這樣想。

## 7. 資訊與推理規則

| 層級 | Career 可見內容 | 不可直接顯示 |
|---|---|---|
| 公開市場 | 價格、K 線、成交、量能、五檔、流動性、VWAP、技術指標 | 無 |
| 市場結構 | 大單統計、撤單率、買賣失衡、價格衝擊、籌碼集中度 | 不可把統計結果命名成正確角色意圖 |
| 角色情報 | 疑似角色、可能方向、信心區間、行為歷史、研究筆記 | 真實庫存、真實 Goal、未送出 Order、未公開 Memory |
| Sandbox/Debug | 完整 Goal、Strategy、Belief、Memory、Relationship、Portfolio 與事件真值 | 不得流入 Career 或正式回放 |

系統可以提示「大額買方活動上升」或「疑似林國雄在現價下方分層掛單」，但不能提示「林國雄正在吸籌，建議買入」。

玩家假設要有：

- 對象：市場、事件或特定角色。
- 推測內容：例如可能吸籌、減碼、測試流動性。
- 信心：分析強度，不是保證機率。
- 證據：玩家選取的成交、撤單、深度、新聞或歷史行為。
- 建立時間、最近更新時間與失效原因。

## 8. 交易、資產與影響力

### 8.1 第一版限制

- 先使用單一股票。
- 只允許現金與現貨持股，不做融資、融券或裸空。
- 一般限價單第一版採 DAY，有效至收盤；持倉跨日保存。
- 玩家初始建議為現金 10,000,000、零持股、低注意力與低市場影響力。

### 8.2 影響力不是按鈕

玩家影響力由實際交易留下的市場結果累積：

- 相對流通股本與五檔深度的持倉／委託占比。
- 近期成交量占比與主動成交占比。
- 消耗深度、造成的價格衝擊與滑價。
- 對事件、流動性或其他角色行為的實際影響。

資金變大不是純粹變強。玩家會獲得更多可操作資本，但同時面臨更高的執行成本、被注意、難以隱藏意圖、集中風險與退出困難。

### 8.3 玩家痕跡

玩家可以用分批、被動掛單、延後成交、拆單、改變參與率等方式管理痕跡。這些是執行工具，不是自動獲利能力；每種方式都有未成交、錯過行情或被推測的代價。

## 9. 事件、新聞與市場故事

事件是世界中真正發生的事；新聞是某個角色收到的訊息。事件可以產生多則不同時間、來源、可信度與內容範圍不同的新聞。

事件流程：

事件發生 → 預期形成 → 新聞傳播 → 各角色依個性與持倉解讀 → Belief 更新 → Goal 重新評估 → 委託互動 → 市場結果 → 消化與後續

第一個切片只需要四類事件：

1. 已確認的正面基本面事件。
2. 已確認的負面基本面事件。
3. 可信度不一的傳聞。
4. 流動性收縮事件。

#### 3B.9D.2 首個事件／新聞切片（2026-11-05 產品決策）

使用者已採納四種原型與來源先驗初值：公司正式公告 0.98、可信媒體／研究機構 0.80、市場傳聞 0.50、個人推測 0.30。數值是 NPC 內部解讀先驗，不是事件真實機率，也不出現在一般玩家 projection。

採用平衡傳播：正式確認／澄清消息在發布 tick 送達全部有權收件者；傳聞依序在 Kevin、Black Shark、林國雄、玩家、其他公開參與者的發布後 0／4／8／12／16 ticks 送達。News command 必須明確提供 StatementType，不依事件原型猜測傳播模式。Kevin 在上述兩種傳播規則均於發布 tick 收到。事件解讀效力 48 ticks，前 24 ticks 維持，後 24 ticks 線性降至 0；流動性收縮從 Kevin 收到消息起影響 24 ticks，後續新 OrderIntent 數量最多為原數量的 75%，重疊警示不疊乘，不取消既有委託、不造價或強迫成交。

此首片先限明確 opt-in 的全新 Sandbox 場次，一般新場次仍使用 legacy policy，且不新增自動事件頻率；採獨立 session-latched News persistence gate，沒有 exact continuation 前禁 capture、save、root-bound load／restore 與 publish。首位實際解讀者是 Kevin；Career、跨日與其他 NPC 的反應另行處理。原生 UI 仍留在玩法完成後。

typed command 必須明確指定 StatementType。合法 archetype／StatementType 組合為：正面基本面＋`CONFIRMATION`、負面基本面＋`CONFIRMATION`、市場傳聞＋`REPORT`、流動性收縮＋`CONFIRMATION`／`CLARIFICATION`／`REPORT`；其他組合在受理前拒絕，不保留 command identity。這是首片的工程契約，不因測試矩陣而擴大產品規則。

事件只能改變可取得資訊、預期、風險與角色決策參數，不可直接把 Stock 的價格改成指定結果。Pump-and-dump、Shakeout、Bull Trap 等只在交易互動後被辨識為故事標籤。

## 10. 生涯與世界演化

首個 Career prototype 以至少 20～30 個交易日作驗收里程碑，不在第 30 日強制結束；玩家可繼續同一 Career。新 Career 初始資金為 10,000,000、零持股；淨資產低於 100,000 暫作可調的 Career Collapse 初值。Collapse 後保留結算與研究資料，玩家可另建獨立 Career，不繼承資金或永久加成。每個 Career 有穩定 ID 與獨立存檔，同一 Career restore 延續同一時間線，prototype 不支援分支。完整 state ownership、close recovery、compatibility 與 rollback 決策見 [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)；E1–E4 Phase Gate 尚未全部完成。

一個市場日共 1,200 個交易 logical ticks：開盤 180、盤中 780、尾盤 240；目前 1x 每 tick 約 1 秒，約 20 分鐘。Career 的速度為暫停／1x／2x／4x；速度只改 tick 的 wall-clock 間隔，不改市場結果或 RNG 消耗。盤前與盤後不推進 logical tick，也不以 wall-clock 補跑 G-06 衰減或 News 到期。交易日時間比例與 Collapse 門檻是可調初值，不是平衡定案。Sandbox 的高速測試速度獨立保留。

首個長期原型要保留 20～30 個交易日所需資料：

- 玩家日期、現金、持倉、成本、損益、最大回撤、影響力與注意力歷史。
- 六名重要 NPC 的資產、持倉、Goal、Belief、Memory、Relationship 與對玩家的研究。
- 市場價格、成交、流動性、籌碼集中、事件、新聞與歷史研究資料。

長期版本再加入：

- 角色成長、衰退、退場、回歸與背景角色晉升。
- 每 30～100 日逐步加入新角色或新市場結構。
- 市場時代，例如高集中、高流動性、散戶繁榮、機構主導與大型資金對決。
- 公司基本面演化與不同角色的合理價差異。

玩家可以遭遇生涯崩潰，但不以一次失敗直接刪除所有進度；重點是讓錯誤改變下一段生涯，而不是發放永久力量加成。

Career 可查詢的內容限玩家自己的研究與帳務、公開市場事實、已送達且有權查看的 News，以及公開角色活動推測。玩家研究引用使用穩定 fact ID。Career 最終 prototype 預計納入 D2/D3 類型 News 反應，但須等 Career 專屬 exact continuation 後再接線；Sandbox News command 不作 Career 事件來源。Career event source、生成方式與頻率尚未決定，未決前不新增自動事件頻率。30 日後保留全生涯每日摘要、玩家委託／成交／研究與重要語義事件；低價值高頻觀察可作可追溯的日內摘要。若確定性壓縮後仍不能完整保存 snapshot，應拒絕新存檔並保留上一份有效存檔，不可刪除被研究引用的證據。

## 11. 桌面 UI 的第一版資訊優先級

正式盤中畫面由三個視覺核心組成：

1. Market：價格／K 線、成交量、五檔、逐筆成交、流動性與市場階段。
2. Actors：重要角色活動、疑似方向、證據強度、行為歷史與研究入口。
3. Player：現金、持倉、成本、風險、委託、成交與自己的市場痕跡。

主流程應是：

市場 → 情報 → 角色 → 玩家假設 → 交易決策 → 委託 → 成交後反應

而不是：

指標亮起 → 買入／賣出

P0 必須常駐：價格／K 線、五檔、Tape、玩家持倉與下單、重要角色摘要、事實型市場情報。

P1 一次點擊可得：新聞、角色研究、工作中委託、風險、玩家假設與事件狀態。

P2 可深入查詢：歷史回放、盤後研究、生涯統計、關係與角色行為時間線。

P3 只限 Sandbox：真實 Goal、Strategy、Belief、Memory、Portfolio 與事件真值。

## 12. 本分支後續實作順序

### Slice A：持續命名的角色

- 建立六名重要角色的穩定 Identity 與顯示名稱。
- 保留既有背景 AI 作為流動性來源。
- 用 Adapter 讓角色仍透過現有 Trader、UserAccount 與 OrderBook 下單。
- 驗證跨 tick 身分、資產與活動紀錄不會漂移。

### Slice B：Goal、Strategy、OrderIntent 分離

- 先把主力 Phase 與散戶 profile 的既有行為包進相容層。
- 將一次行動轉成可記錄的 OrderIntent。
- 讓 UI 和日誌顯示「觀察／目標／執行狀態」，不顯示內部真值。

### Slice C：玩家假設與角色注意力

- 新增玩家手動假設、證據、信心與失效紀錄。
- NPC 初始只看見匿名公開痕跡；重複公開委託／成交可能逐步形成玩家歸因，並允許錯誤歸因。
- 注意力由公開痕跡累積，玩家不活躍時逐漸衰減。
- NPC 只讀取符合觀察邊界的公開證據，不能直接取得玩家私有欄位；首個老王切片的能力與可調數值已由 G-06 規則文件和 Phase 3B.8E.1 定義，其他觀察者仍待後續規格。

### Slice D：事件／新聞分離

- 將 ScenarioEventEngine 的世界事件、角色影響與 UI 顯示拆開。
- 增加新聞來源、傳播延遲、可信度與狀態。
- 用四種原型事件取代第一版對固定結果的依賴。

### Slice E：跨日 Career

- **E0（產品決策及架構 ADR 已完成；以下為 E3A.6 當時進度紀錄，現況以次行更新狀態為準）：** E0-1～E0-9 已採納，Career lifecycle ADR 已定案。E1／E2 runtime 與定向複審已完成；E3A.1–.6 已分片完成帳務 mutation gate、Career persistence 前置拒絕及內部 OrderBook/account mechanism probe，E3A.6 獨立複審 PASS。最新 alias sweep 已替 Career Stock、MarketAnalyzer 寫入口加 admission guard，封住 `NamedAgentAdapter` 的 raw Trader/account 別名，並將 Main Force 決策／下單／設定／RNG 寫入口接到 receipt admission；Career 對 Main Force、四個 actor roster 與四個 NPC runtime getter也已拒絕直接取用。原九類定向回歸矩陣 56/56；依複審修正後，persistence gate 4/4、alias guard 3/3 另行通過，獨立複審 PASS、無未解 P0/P1/P2/P3。新增定向驗收確認 repository spy 在 `UNSUPPORTED` capability preflight 停止，既有 save directory entries 與 slot bytes 維持不變；這不是 OS-level syscall trace 或 strict durability 證明。Career raw read boundary 仍未閉合：OrderBook/history/listeners、全體資產快照、model callbacks/listeners、玩家 mutable strategy fields、部分續存／RNG API 與主力日誌均有未隔離入口；須先接安全 immutable projections/events，再關閉 raw Career access。新增的 `CareerStorageCapability` 預設 `UNSUPPORTED`，save/read/load/list/delete 已接入前置檢查。E3B／E3C 與 E4 尚未完成；Career 尚未加入正式應用啟動路徑，因此目前仍不能從桌面應用開始 Career 或完成跨日續玩。
- **截至 2026-11-14 的綜合基線（後續狀態見各階段條目）：**E1/E2 已完成；E3A 與 E3B.1–E3B.22（含 E3B.3 玩家限價委託歷史）owner-only slices 為 `DONE_WITH_RESIDUAL_RISK`；E3B.23 paired Retail BotStrategy 與 E3B.24 Career PersonalAI owner 均已接線、production compile 通過，獨立 Reviewer `PASS_WITH_RESIDUAL` 無未解 P0/P1。E3B.24 仍為 owner-only capture，未接 all-owner frame。E3B.25A root 公開情報 transition history source/failure 契約已整理，獨立文件 Reviewer PASS 無 P0–P3，未接 runtime writer；E3B.25B 接線維持 PENDING。E3B.17 已通過 Terra Max 獨立 source review；E3B.18 compile 與定向測試 2/2 通過，Terra Max review AC1–AC10 無未解 P0/P1。E3B.19 revision 1 已完成並由 E3B.20 revision 2 四槽 owner 擴充取代。E3B.20 production compile 通過，兩個定向測試類 5/5 通過；首輪 Terra Max review 無 P0/P1，Career diagnostics accessor P2 已修正，Terra Max re-review PASS，無未解 P0/P1。E3B.21 RetailInvestorAI 15-slot decision-core owner 已接線並通過 production compile，獨立 source review `PASS_WITH_RESIDUAL` 無未解 P0/P1；focused tests 未執行；model-level RetailStrategyConfig owner 已由 E3B.22 完成 owner-only snapshot，完整 Phase diff attribution 保留為 residual。permit replay、併發、detach、舊模式相容性仍屬 residual。非空 Goal/history、錯誤 permit/replay、併發、Legacy/Sandbox parity 與跨家庭唯一性尚未動態驗證；工作樹累積變更限制完整 Phase diff 歸屬，保留為非阻擋 residual。E3 shared owner compile recovery production compile 通過，五個定向測試類別 22/22，AC9 獨立 Reviewer 複審 PASS、無未解 P0/P1；Phase 為 `DONE_WITH_RESIDUAL_RISK`。E3B owner-only DTO 尚未整合成 all-owner frame；四名 named actors 的 Belief/support/mode、其他 NPC owners 仍缺；E3C 尚未開始，Career storage 仍 `UNSUPPORTED`，因此 Career 尚不能跨程序存讀續玩。E4 多日玩法循環仍待 E3 完成；原生 UI 最後處理。
- **E1：** 建立交易日階段狀態機與 model-owned command gate，保留既有連續市場相容，不開 Career save。
- **E2：** 建立可重試 `CLOSE_PENDING`、逐筆 DAY 撤單、資產釋放與日結紀錄；不得宣稱批次原子或跨程序恢復。
- **E3A：** 封閉 owner／mutation inventory、帳務共用 admission 與 capture lock order；strict storage 尚無證據時必須在任何 filesystem touch 前 fail closed。
- **E3B：** 建立 Career 專屬版本化 envelope、穩定 Career／research／fact identity、完整 decision-state continuation 與全生涯歷史 owner；已完成 identity/origin、玩家 committed-trade owner、玩家 limit-order lifecycle owner、RNG owner-only DTO、Event/News disabled-policy DTO、NoiseTrader decision owner、InstitutionalTraderAI 核心/cadence 與 NamedAgentRuntime Goal compatibility owner。E3B.18 的 test 涵蓋固定七槽、不可變清單、重複 capture、序號 0 拒絕與 persistence latch；malformed roster/permit、非空 stale map、負 raw cooldown、RNG 不變、detached mutation、Legacy/Sandbox parity 與跨 37 帳戶唯一性仍未動態驗證。E3B.19 revision 1 只保存兩個 named runtime，現由 E3B.20 revision 2 四槽取代；E3B.20 的兩個定向測試類共 5/5 通過，涵蓋四固定 slots、初始 ContinuationState、不可變清單、重複 capture、stale generation、Career diagnostics 拒絕與 persistence latch；非空 Goal/history、permit replay/錯綁、併發、Legacy/Sandbox parity 與跨家庭唯一性尚未動態驗證。E3B.21 新增 15-slot RetailInvestorAI decision-core owner，production compile 通過、獨立 Review `PASS_WITH_RESIDUAL` 無未解 P0/P1；focused tests 未執行；model-level RetailStrategyConfig owner 已由 E3B.22 完成 owner-only snapshot，完整 Phase diff attribution 留作 residual；不含 BotStrategy、玩家 PersonalAI base state、all-owner frame 或 restore。此 owner 不含四角色 Belief/GoalShadow/GoalAware/G-06/support/mode。所有 owner-only DTO 尚未整合進 all-owner frame；其他 actor owner/history、full frame 與 E3C 仍待完成。
- **E3B.22 最新進度：**Career model-owned `RetailStrategyConfig` revision 1 已形成 detached owner snapshot，包含 `randomTradeProb` 原值與 activity 七欄；production compile 通過，獨立 Review `PASS_WITH_RESIDUAL` 無未解 P0/P1。Focused tests、runtime permit replay/lock 與 Legacy/Sandbox parity 未執行，完整 Phase diff attribution 仍受累積 dirty/untracked 工作限制。owner 尚未接入 all-owner frame，不改 Career storage `UNSUPPORTED`。
- **E3B.23 最新進度：**paired Retail `BotStrategy` revision 1 的 15-slot raw owner snapshot 已接線，source crosswalk／Architect review、production compile 通過，獨立 Reviewer `PASS_WITH_RESIDUAL` 無未解 P0/P1。未新增或執行測試；permit replay、併發、舊模式 parity 與 RNG 跨 owner binding 未動態驗證。Career storage 仍 `UNSUPPORTED`，owner 尚未加入 all-owner frame。
- **E3B.24 最新進度：**Career `PersonalAI` revision 1 owner snapshot 保存 `PLAYER:1`／`ACCOUNT:PLAYER:1` 的 raw personal average cost、nullable take-profit 與 detached parent 26-field decision state；production compile 通過，獨立 Reviewer `PASS_WITH_RESIDUAL` 無未解 P0/P1。未新增或執行測試；repo 外 alias、動態 lock/interleaving、Legacy/Sandbox parity 與跨 owner atomicity 未驗證。owner metadata 保持 `UNKNOWN_UNPROVEN`／`INCOMPLETE`，Career storage 仍 `UNSUPPORTED`，尚未接 all-owner frame。
- **E3C：** 完成 trusted restore/publish 與 durable close checkpoint；只有所有 owner 和 strict storage gate 都通過後才啟用 Career 存讀。
- **E3B.25B 最新進度（2026-11-16）：**E3B.25B-A–F 與 parent AC1–AC12 均已完成，狀態為 DONE_WITH_RESIDUAL_RISK。F production compile 通過，failure-gate focused class 15/15；獨立 Reviewer 對 F AC1–AC9、B AC2/3/4/8/9、D AC8–12 及 parent 受影響 AC 為 PASS_WITH_RESIDUAL，無未解 P0–P3。E coverage-start snapshot revision 3 另通過 production compile、focused tests 10/10 與獨立 review。Dynamic lock interleavings、reader 長時間不釋放、executor 實體 shutdown、VM/process failure、active-scheduler overflow/restart、Legacy/Sandbox long-run parity 與完整 dirty-tree diff attribution 仍未驗證；沒有執行 full Maven suite、UI 或 stress。Career storage 仍 UNSUPPORTED，all-owner frame、E3C 存讀續玩與 E4 多日循環未完成。原生 UI 最後。詳見 E3B.25B owner Phase、F Phase 與 E Phase。
- **E3B.26 最新進度（2026-11-15）：**[Career Black Shark Belief owner Phase](../implementation/PHASE_3B_10_E3B_26_CAREER_BLACK_SHARK_BELIEF_OWNER.md) 與 ADR addendum 已通過 Architect source-gate 複審。revision 1 owner-only snapshot、root/model permits 與 Belief runtime exact-copy seam 已接線，production compile 通過；一般及 Terra Max 獨立 source review `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2，Phase 為 `DONE_WITH_RESIDUAL_RISK`。未執行測試；動態 alias、permit replay、錯執行緒、lock interleaving、非空狀態、failure injection、diagnostics continuation、跨 owner 一致性與 Legacy/Sandbox parity 仍未驗證。Career Belief/News 行為不變，沒有接 all-owner frame、restore 或 storage；Career storage 仍 `UNSUPPORTED`。
- **E3B.27 最新進度（2026-11-16）：**[Kevin cadence/support/tactical owner Phase](../implementation/PHASE_3B_10_E3B_27_CAREER_KEVIN_CADENCE_SUPPORT_OWNER.md) 已標記 `DONE_WITH_RESIDUAL_RISK`；AC-SOURCE-0 與 implementation review 均為 `PASS_WITH_RESIDUAL`，AC1 PASS、AC2–AC6 PASS_WITH_RESIDUAL，無未解 P0/P1/P3。revision 1 detached capture 與 root→model→coordinator→tactical permit chain 已接線；production compile 通過，focused test 4/4。child-monitor P1 與 public-surface P2 已修正，current source locators 已同步；Architect 裁定拒絕 `CLOSE_PENDING`，測試覆蓋有序雙 intent 與 identity phase stamp。動態鎖交錯、完整 permit 錯誤組合、完整 live phase 流程與 Legacy/Sandbox parity 尚未驗證。Career storage 仍 `UNSUPPORTED`，此 owner 不代表 Kevin 全續存或 all-owner frame，E3C/E4 仍未完成。
- **E3B.28 最新進度（2026-11-16）：**[Kevin RiskRecoveryPolicy owner Phase](../implementation/PHASE_3B_10_E3B_28_CAREER_KEVIN_RISK_RECOVERY_OWNER.md) 的 revision 1 exact detached raw capture 已實作，production compile 通過、focused test 3/3，獨立 implementation review `PASS_WITH_RESIDUAL` 無未解 P0/P1；DTO path P2 經 docs-only re-review PASS 關閉。因通用 `StateSnapshot` 會 normalize／拒絕部分 raw state，改用 monitor 內部 exact copy seam；不改 Kevin 現行 `LEGACY` mode。E3B.28 仍只是 continuation owner，不接 all-owner frame、restore、Career storage 或玩家玩法。E3C 與 E4 的存讀續玩、公開研究、多日交易循環仍未完成；原生 UI 留最後。
- **E3B.29 最新進度（2026-11-17）：**[Career 公開情報研究歷史橋接 Phase](../implementation/PHASE_3B_10_E3B_29_CAREER_PUBLIC_INTELLIGENCE_RESEARCH_BRIDGE.md) 已完成，狀態 `DONE_WITH_RESIDUAL_RISK`；production compile 通過、focused tests 12/12，獨立 review `PASS_WITH_RESIDUAL` 無未解 P0/P1。已接上可信 Career archive 分頁與 evidence attach，journal 讀取使用 root-issued one-use permit，cursor 為 opaque immutable token。fail-closed matrix 與 archive attach 重複／證據上限尚未直接測試；完整 dirty/untracked diff 歸屬有限。此切片不改 bounded query/expiry，不接 raw OrderBook events、角色歸因、UI、all-owner frame 或 Career storage；E3C 與 E4 多日循環仍待完成。
- **E3B.30 完成（2026-11-17）：**[Career close-summary history Phase](../implementation/PHASE_3B_10_E3B_30_CAREER_CLOSE_SUMMARY_HISTORY.md) 已為 `DONE_WITH_RESIDUAL_RISK`；G3 source gate 與 post-implementation review 均 `PASS_WITH_RESIDUAL`，無未解 P0/P1，close/owner focused tests 19/19 通過。動態鎖交錯與部分 latch 後唯讀路由影響留 residual。Career storage 仍 `UNSUPPORTED`，E3C 與 E4 尚未完成。
- **E3B.33 最新進度（2026-11-17）：**[named Institutional tactical cache owner](../implementation/PHASE_3B_10_E3B_33_CAREER_NAMED_INSTITUTIONAL_TACTICAL_OWNER.md) 已完成 owner-only capture，固定保存黑鯊與永盛兩個 adapter 的原始決策快取；production compile 通過，獨立 review `PASS_WITH_RESIDUAL`，首輪 account-monitor P1 已修正並通過複審。未執行測試。此切片仍未接 all-owner frame、restore 或 storage。
- **E0-8 已採納、E4.6／E4.8 完成（仍有市場結果 residual）：**Balanced 推測初值與 Kevin 使用上一個已確認公開 frame 已採納。E4.6 接上 anonymous L1/L2 root-to-model delivery、Lin 模式候選查詢、跨 tick 穩定參照去重，以及 Kevin 當 tick 專屬 Goal/Risk/OrderIntent route。E4.8 固定 seed 整合測試 1/1 通過：Day 1 實際觸發 Kevin 誤判並走 Goal-aware tactical decision，同 tick 證明 prior-frame 時序與採納門檻，之後 coordinator 回復 `LEGACY`、global migration 關閉；測試觀察到至少一筆匿名公開活動，player candidate 維持 detached。獨立 review／複審 `PASS`，P2 已關閉；實際接受委託、成交及市場結果仍未驗證；無新增 production API、存檔能力或 UI。
- **E3B.34 完成（保留 residual）：**Kevin E0-8 misread owner-only revision-1 capture 已接線，保留實際 lazy-null 與 ordered raw evidence、去重水位及 latest evaluation。Production compile 通過；Terra Max 獨立 source review `PASS_WITH_RESIDUAL`，無未解 P0/P1；未執行測試。錯執行緒／permit replay、動態鎖、非空 parity 與 Legacy/Sandbox parity 未驗。此切片不開 save/load；玩家候選累積器、all-owner frame 與 E3C Windows source gate 仍待處理，Career storage 維持 `UNSUPPORTED`。
- **E3B.35 完成（保留 residual）：**玩家 E0-8 candidate revision-1 owner-only capture 已完成，保存完整 raw points、去重水位、decay/source tick 與 latest evaluation。Production compile 通過；Terra Max 全 Phase re-review `PASS_WITH_RESIDUAL`，初審發現的重入／history-pass P1 已修正；未執行測試。E3B.35 不由不完整 archive 重建，也不開 save/load；all-owner frame、trusted restore 與 E3C Windows backend gate 仍未完成，Career storage 為 `UNSUPPORTED`。
- **E3B.36／36A–36J 進度：**36A–G owner/cut 切片已完成，36H trusted Career 37-account writer fence 已完成。36I 現為 `DONE_WITH_RESIDUAL_RISK`：三條實際交付 L1、model PRE_TICK、player POST_PASS 的逐 tick input stream 已保存並接入 36G，同時對帳 36E archive；production compile 通過，Terra Max review/re-review 關閉三個初始 P1 與後續 inactive-permit P2，無未解 P0/P1/P2；未新增或執行測試。36J.1 與 36J.2 owner 均已 `DONE_WITH_RESIDUAL_RISK`。36J.3A 已接通老王 G-06 實際消費的匿名活動序號與 observation high-water，研究引用保持穩定 transition ID；production compile 通過，獨立 review `PASS_WITH_RESIDUAL`，無未解 P0/P1，初始啟用範圍 P2 已修正關閉。無法正面證明非決策／非研究來源的 quote/depth 不摘要，raw 保留。36J.3B 尚須補完整 actor/research-to-quote provenance 與合資格 60-tick summary，36K 尚須完成 bootstrap/source/reference/owner 同切面對帳。all-owner frame 仍 `BLOCKED`、Career storage 為 `UNSUPPORTED`；Career restore、E3C durability、跨程序續玩與原生 UI 仍未完成，UI 最後處理。
- **E4：** 接通盤前／盤後公開查詢、下一日啟動與可重現的多日玩法循環。E4.1–E4.11 已提供正式 Career command/query、玩家研究／交易、具名角色推測，以及 E4.10 歷史成交回接 PlayerResearch 假設附件；E4.7 通過兩個交易日，E4.8 通過 Kevin prior-frame 決策測試（1/1，獨立複審 PASS），E4.9 以固定 seed 完成 20 × 1,200 ticks、研究／證據延續、內部 owner 保留一筆本人成交與 20 份日結（focused test 1/1，獨立 Reviewer 最終文字複審 PASS，無未解 P0–P3）；E4.10 已完成 Career 本人成交的 owner-backed 20 筆 newest-first 分頁查詢，E4.11 以 producer sequence 回查可信 owner 並沿用既有附件格式。E4.11 production compile 與獨立窄幅 review/re-review 通過，無未解 P0–P3；未新增或執行 tests，O(n) 完整 owner capture/掃描、後續 transaction ID 重用及 bounded retained 顯示歧義留作 residual。這仍是同一 root 的記憶體續玩：Career save/load/restore/publish 尚未開放，storage `UNSUPPORTED`，E3C Windows strict source gate 阻塞跨程序續玩；E0-6 的完整 durable 30 日留存與後續容量壓縮仍未驗。Kevin 實際委託／成交、Career event source／頻率亦未完成；原生 UI 最後處理。
- **截至 2026-12-04 的補充狀態：**E4.12 Career Collapse in-memory lifecycle 已完成；Career 淨資產低於 NT$100,000 時，玩家可於收盤後自願結束，也可繼續；舊場次結算／交易／研究唯讀保留，並可另建獨立新 Career。此階段不含存讀與 UI。E3C.9 slot-7 safe-release/high-water 子 Phase 已完成。Slot-9 quote/depth compact 子 Phase 已加入明確 long sequence、固定 enum codes、分離 fact/retail primitive vectors、canonical tables、compact restore/projection 與 per-array/scratch 預算；focused malformed/round-trip 與 scratch-boundary tests 通過，seed `9361` 兩日 continuation diagnostic 通過，該 quote/depth compact 診斷當時的 logical decoded budget 為 81,776,590 bytes；後續 query 容量 probe 報告 slot-9 logical budget 83,113,126 bytes（診斷 boundary 不同），query-only screen 估算 7,728,942 bytes，乘 15 只作風險估算。獨立 re-review 未發現 P0/P1/P2，子 Phase 為 `DONE_WITH_RESIDUAL_RISK`。E3C.9 slot-9 live compact Phase 現為 `IN_PROGRESS_WITH_GATES`：seed `9361` 兩日 full frame 104,093,969 bytes；五個最大非 Query 區域與 Query 已拆成六個 QCH1 screen components，兩日 frame 尺寸候選 11,702,856 bytes，乘 15 的風險估算 175,542,840 bytes，均非 codec 或 30 日通過證據。獨立 QCH1 bounded-transport codec 已完成，focused tests 6/6 通過、獨立窄幅 review `PASS`。QCH1 streaming Stage 0 現已完成，focused tests 13/13 通過、獨立 review `PASS_WITH_RESIDUAL`（兩項 P2 證據缺口）；Query event owner 初版及 focused tests 已存在；fresh OrderBook 現由 Query 與 Quote/Depth 共用初始帳本，但 candidate/restore 與 Query/Quote-Depth snapshot allocations 尚未納入同一 source-bound ledger，且 snapshot 仍經過 SoA/SourcePlan，故 Stage 1 尚未驗收。最新 live writer 已移除暫時完整 OrderInput projection list 並連接 OrderBook.close() owner cleanup；production compile 通過。已重開 slot-9 shared-runtime-budget ADR 與 Phase 範圍，下一步接入 source-bound typed decode context 與 snapshot 預算／rollback，再做窄幅預算測試及整個 Stage 1 複審。Parent 的其他 owner coverage、durability 與跨程序 restart gates 仍未完成，`CareerStorageCapability` 維持 `UNSUPPORTED`，跨程序續玩尚未開放。
- **E3C.9 最新窄切片：**slot-14 raw source gate 現以同一 captured closed-candle prefix 重算 K 棒訊號，要求 pattern 與 score/confidence 原始 bits 完全相同；缺失或不一致 fail closed。Production compile 通過，獨立複審 `PASS` 無未解 P0–P3；未跑測試或長時間診斷。此檢查不證明 K 棒輸入來源、30 日容量或跨程序存檔，E3C.9 仍未完成。
- **E3C.9 slot-14 指標輸入來源切片：**raw source gate 現要求 calculator 最新 price/high/low 與同切面的 quote 現價、MarketAnalyzer 最近 20 筆成交價極值相符；無成交價歷史時核對 quote 現價回退值。這只封閉最新輸入三元組來源，Calculator 保留歷史、全域 owner continuation、same-bytes restore、30 日容量與存檔仍未完成。Production compile 通過，獨立窄幅 review `PASS`（無未解 P0–P3）；未跑測試或長診斷。
- **E3C.9 slot-14 分析器成交尾窗：**raw source gate 已按 producer sequence 核對 analyzer 20 筆成交價／量及最多 100 筆 bounded fill-price history，對照同切面 slot-36 交易歷史尾端。市價單採單筆 FillValue，避免加權均價重算差異。擴充切片 compile 與獨立 review `PASS`；P3 crosswalk 遺漏已補並複審關閉。未跑測試或長診斷，也不代表完整分析器歷史或全域存檔。
- **E3C.9 slot-14 analyzer state validation：**raw source gate 以 detached validator 檢查結構，並重播 slot-36 完整交易歷史，精確核對 MarketAnalyzer 的 bounded rings、Wilder RSI 狀態、累計值、previousClose 與 volatility。Production compile 與獨立窄幅 review `PASS`（無未解 P0–P3）；未跑測試或長診斷。此 replay 為 O(n) 且只在 raw candidate capture 執行；其他 owner joins、same-bytes continuation、30 日容量與 Career 存檔仍未完成。
- **E3C.9 slot-14 unavailable indicator state validation：**MACD/K 皆 UNAVAILABLE 時，raw source gate 仍會把 captured calculator state 放入 detached calculator 執行 restore validation；僅 AVAILABLE 樣本重算比對，維持既有 last-known 語義。Production compile 與獨立窄幅 review 通過；未跑測試或長診斷。全歷史重建、all-owner continuation 與 Career 存檔仍未完成。
- **E3C.9 slot-15 no-trade 基線切片：**序號 0 且交易／歸因來源皆空時，報價必須與同切面的前收參考一致，成交量為 0、當日無交易、Stock 前價等於現價，slot 14 analyzer 也必須完全 pristine；有交易時仍要求最新 transaction 與 analyzer fill-tail 核對。Production compile 通過，獨立複審關閉一項 P2、無未解 P0/P1；未跑測試或長診斷。E3C.9 parent、30 日容量、strict durability 與 Career save/load 仍未完成。
- **E3C.9 slot-16 日成交標記來源對帳：**發現並修正「前一日同價成交可冒充本日成交」與「本日成交可被錯標無成交」的來源檢查缺口；現在依 `simulationTick - tradingTicksCompleted` 判定當日 tick 窗口，並以 slot-36 最新序號／成交價交叉核對。Production compile 與獨立複審通過，無未解 P0/P1；未重跑測試，兩個錯日分支仍未動態驗證。E3C.9 all-owner、30 日容量、strict durability 與 Career save/load 仍未完成。

原生 UI 與驗收仍排在玩法完成後。各階段完整範圍、驗收、依賴與停工條件見 [E1–E4 Phase Specifications](../implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md)。E0 決策與階段順序不代表上述 runtime 已開始或已完成。

### 2026-12-04 成交均價逐筆狀態

- E3B.24-FILL-POSITION-RECEIPT 已完成：帳務 settlement 依 request index 產生逐筆總持倉收據，OrderBook 逐筆傳給玩家 PersonalAI、RetailInvestorAI 與 MainForce，修正多對手批次成交錯用批次末持倉的均價／損益問題。FOK 仍整批原子結算，BUY→SELL→交易紀錄→listener 次序不變。
- 同帳戶成交維持公開成交與兩次 callback；三個內建角色不因此改均價、realized PnL 或損益驅動風險狀態。Retail 仍更新每筆交易步數；自訂 Trader 保留舊 hooks。
- Production compile 通過；Terra Max 獨立複審與修正複審均 PASS、無未解 P0–P3。依使用者「不要過度驗證」要求，未新增或執行測試；批次、FOK、自成交及混合成交的 runtime 路徑仍未動態驗證。

## 13. 驗收條件

第一個垂直切片至少要能通過以下驗收：

- 玩家可在沒有真實 NPC 面板的情況下，從林國雄的多次行為建立「可能吸籌」假設。
- 另一名角色可以在同一段期間誤判林國雄，並因錯誤判斷造成不同訂單與結果。
- 玩家大額下單會由實際 OrderBook 造成可量測的深度消耗、滑價或注意力變化。
- 事件發生時，不同角色可以因預期、個性、持倉與新聞取得時間不同而採取不同策略。
- 玩家假設可能失效；系統不替玩家直接標記正確答案。
- 收盤後能回顧事實、委託、成交、角色痕跡與假設變化，並在下一日仍保留。
- Career 看不到 Debug 真值；Sandbox 能以可重現 seed 檢查同一事件與角色決策。
- 現有撮合、資金、持股、部分成交、取消委託、滑價與無裸空測試仍通過。

## 14. 給下一位遊戲企劃的拆解問題

接續正式企劃時，優先把仍未決的問題定成數值或內容表，而不是直接交給工程猜測：

- 六名角色的資產區間、風險容忍、最大持倉、下單頻率與行為簽名。
- 注意力與影響力的跨角色差異與玩家可觀察表現；G-06 首個切片的完整 MVP 規則已採納、可調初值見下文，但跨角色擴充與實際平衡校準仍待後續。
- 情報信心、新聞可信度與研究等級的 UI 呈現方式。
- Career event source、生成方式與頻率；PRE_MARKET News publication contract。
- E3 的 30 日 Career workload 容量證據與 strict Windows 本機磁碟 durability proof；採納初值為 encoded 128 MiB、decoded 256 MiB，最近 30 個交易日保留詳細資料，此前合資格低價值 quote/depth 每 60 logical ticks 摘要。
- 哪些內容屬於 Career、哪些內容只服務 Sandbox 與 QA。

Career 的每日 tick 比例、速度、DAY 委託、收盤價與隔夜規則、20～30 日里程碑、Collapse 初值及 Career 身份已由 E0-1～E0-9 於 2026-11-06 採納；細節見 [E0 決策紀錄](../design/CAREER_E0_PRODUCT_DECISIONS_ADOPTED.md)。

這些問題若沒有定義，應先記為設計待決，不應透過硬編碼補上「看起來合理」的答案。

2026-11-05 已採納 3B.9D.2 首片的四類原型、來源先驗、平衡傳播、Sandbox 限定、獨立禁存讀與 Kevin 首位解讀者。實作契約已在 D.2 ADR／Phase Spec 定義：明確 Sandbox command、不新增自動頻率；production runtime 有界並原子拒絕超限；Kevin 只依自己的已送達 typed claim 形成 confidence，不能讀取 WorldEvent truth。Phase 原 Planner Ready 與 gpt-6.1-terra/max 整 Phase Reviewer Gate PASS，無未解 P0／P1；P2 垂直 trace、合法類型／傳播矩陣與來源先驗證據已補齊，四個定向測試類別 23/23 通過，Terra Max evidence-closure re-review PASS，無未解 P0–P3。G-09 仍未整體解除，原生 UI 仍留在玩法完成後。

2026-11-06 Phase 3B.9D.3 Black Shark 第二位新聞反應者完成：News Sandbox 首 tick 啟用 Goal-aware，typed News 只能佐證既有非 News primary evidence，再經 Goal／Risk／OrderIntent／OrderBook；Belief 時效、延遲消息及同 seed 決策對照通過 37/37 定向測試，Terra Max 整 Phase re-review PASS。此完成不解除 G-09：林國雄及其他角色的反應、News exact continuation、Career 與跨日流程仍待後續 Phase。GDD §13 的另一角色可能誤判林國雄、收盤回顧並跨日保留、Career/Debug 權限隔離等驗收項也尚未全部閉合；原生 UI 驗收仍排最後。

#### G-06 首個匿名玩家痕跡切片（2026-11-05 規則決策）

首位觀察者限老王；採用可調初值：觀察窗口 32 logical ticks；限價委託接受／成功撤單／已結算成交的證據權重為 1／1／2；候選初步門檻為 4 分、至少跨 2 ticks 並涵蓋 2 種活動；Attention 尺度 0–100、每 tick 增量上限 4；連續 12 個完整無活動 ticks 後，每再滿 12 ticks 衰減 1；Attention 達 40 時，下一筆同方向既有 OrderIntent 採用 `floor(原數量 / 2)`，零數量則略過。這些是可調初值，不是平衡定案。

完整採納匿名相似度配對、每側候選上限、信心分帶、反證限制、重疊 frame 去重、不完整資料、Attention 更新、多候選效果 tie-break、跨日記憶與 pending effect lifecycle，詳見 G-06 規則文件。Career 與 Sandbox 新場次預設啟用；現行 BEGINNER／PRO／SANDBOX production 新場次皆沿用 session-level default-on，但不改變模式名稱、難度或資訊權限。由舊存檔建立的 restored-origin 場次永久停用 G-06。

G-06 狀態影響未來決策，採 session-latched fail-closed：場次啟用時先 latch；其後該場次的 capture、save、root-bound load／restore 與 publish 全部拒絕，且不能藉切換 mode 或清除候選解除。這代表全新場次從開始即不能存檔，也不能在該 live root 載入其他存檔；跨存檔延續須另做 exact continuation。原生 UI 與 restore-first 使用者入口仍依「玩法完成後再做 UI」的順序處理。

OrderIntent 效果只改數量，保留 side、type、price 與既有 execution/risk metadata，正數仍通過帳戶風控與 OrderBook；已採納規則也包含 `RISK_OVERRIDE`。因此效果可能縮小或略過原數量為 1 的緊急防守單，作為此切片的殘餘風險記錄。

這是正式產品規則決策。Phase 3B.8E.1 runtime、老王決策效果與 session persistence gate 已實作，定向驗證通過，獨立 Reviewer PASS、無未解 P0／P1；原生 UI 與 restore-first 使用者入口仍留待玩法階段後處理。進度與證據見 [Phase report](../implementation/PHASE_3B_8E_1_PLAYER_ACTIVITY_ATTRIBUTION_REPORT.md)。

2026-12-04 E3C.9 slot-13：raw source gate 現在由 slot-8 完整活動前綴重建 slot-13 有界 journal 的精確 256 筆尾段，核對淘汰筆數與相關 tick metadata。Production compile 通過；獨立複審 `PASS_WITH_RESIDUAL`，無未解 P0–P2；未跑測試或 continuation diagnostic。P3 為容量 256 duplicated constant。E3C.9 all-owner source closure 與 Career save/load 仍未完成。

2026-12-04 E3C.9 slot-8：G-06、raw candidate 與 detached restore projection 的活動來源查找改用經溢位及範圍檢查的連續序號索引，移除三個完整歷史 `HashMap`，保留消費序號去重及 fail-closed 行為。Production compile 通過；三路獨立複審 `PASS`，無未解 P0–P3；未跑測試或 continuation diagnostic。這減少擷取與隔離恢復時的索引配置，尚未證明 30 日容量或開啟 Career 存讀。

2026-12-04 E3C.9 slot-30：Career Kevin RiskRecovery source gate 與 binary codec 新增內部評估狀態一致性檢查，拒絕部分變更後的 counter／evaluation 組合；wire/schema 不變。Production compile 通過，未跑測試；窄幅複審涵蓋來源閘門與解碼驗證。此項只補 local state coherence，不解除 owner history、all-owner、30 日容量或 Career 存讀閘門。

2026-12-04 E3C.9 slot-10：G-06 codec 的 `encode`／`hasSameEncoding` 共用 canonical writer，same-bytes 比較由雙份完整 payload 改為保留一份並串流比對；schema、欄位順序及完整 receipt prefix 不變。Production compile 通過，未跑測試；獨立窄幅複審 PASS（P0–P3=0）。此項只降低暫存配置，不證明 30 日容量或解除 Career 存讀閘門。

2026-12-04 E3C.9 slot-36：交易歷史 codec 的 `encode`／`hasSameEncoding` 共用 canonical writer，same-bytes 比較保留一份 payload 並串流比對，涵蓋交易、封存、runtime 與歸因序列；schema 3 與順序不變。Production compile 通過，未跑測試；獨立窄幅複審 PASS（P0–P3=0）。此項只降低暫存配置，不證明 30 日容量或解除 Career 存讀閘門。

2026-12-04 E3C.9 slot-26：Lao Wang support source gate 與 binary decoder 現核對 execution attempts / accepted / rejected、execution trace presence、counted decision trace presence 及 source-evaluation count / last tick 的 writer 一致性；不改 DTO、schema、wire 或玩法。Production compile 通過，未跑測試；獨立窄幅複審 PASS（P0–P3=0）。此項只拒絕部分變更狀態，不解除全 owner、容量或 Career 存讀閘門。

2026-12-04 E3C.9 envelope canonical 比對改由同一 writer 串流至 128 MiB bounded comparator；bytes-decoded restore 保留穩定輸入副本，省去第二份完整 canonical envelope 陣列，wire revision／欄位順序不變。Production compile 通過；獨立窄幅複審 PASS（無 P0–P2 發現），未跑測試。僅降低暫存記憶體，不證明 30 日容量、owner 完整度或 Career 存讀。

2026-12-04 E3C.9 slot-18：Career Retail per-tick owner maintenance 現依 live order IDs 修剪 `OrderAgeTracker`，清除已不存在且前次取消回傳 false 的委託追蹤；Legacy/Sandbox 行為不變。Production compile 通過；獨立窄幅複審 PASS（P0–P3=0），未跑測試。此項只處理 next-maintenance cleanup，不解除歷史連續性、全 owner 或容量閘門。
