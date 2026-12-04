# Career E0 產品決策（已採納；架構決策已完成；Phase Specifications 待定稿）

## 狀態

**PRODUCT_DECISIONS_ACCEPTED / ARCHITECTURE_ACCEPTED（2026-11-06）；E0 ACCEPTANCE PARTIAL。** 使用者已回覆「採納提案全文」；E0-1～E0-9 全部採納。正式架構決策見 [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)，E1–E4 phase files 已建立。全量 continuation owner inventory 與 E1 成交發布 gate 尚未閉合，因此 E0 尚不宣告 Done，Career runtime 也未獲 E1 授權。G-11 內部 policy foundation 已另行實作與審查；不因此開啟 Career 場次或存檔。

## 目的與依據

把 GDD 09 Slice E 與 §13 的 Career 跨日玩法轉成可實作決策。目標原型要支援至少 20–30 個交易日，並完成觀察、研究、手動下單、實際撮合、市場反應、收盤回顧與下一日延續。

主要依據：GDD 02 §2／§5／§6／§9／§10、GDD 05 §23、GDD 07 §2／§26／§39、GDD 09 §4／§8.1／§10／§12–14，以及 [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)。已採納的值以本文件決策表為準，與前置提案不同時以 ADR 及採納紀錄為準。

## 已採納且本提案不變更的規則

- G-06 維持已採納的匿名痕跡、漸進辨識、錯誤歸因、Attention 衰減與 pending effect 規則。休市期間沒有 logical ticks 時不額外推進 tick 年齡或衰減；不得以 wall-clock 時間補跑。
- 3B.9D.2／D.3 新聞玩法維持目前 Sandbox 範圍及獨立 News latch。Career 未完成自己的 exact continuation 前，不得啟用 Career News，也不得解除或借用 Sandbox latch。
- D.3 Black Shark 規則維持：只使用已送達 News 作 Goal 輔助證據、每則一次、沿用既有 Evidence 時效、不加 75% OrderIntent 數量上限。
- Career 永遠不顯示 NPC 私有 Goal、Belief、Portfolio、Memory、未送出 Order 或未公開 WorldEvent truth；所有玩家/NPC 委託仍走同一 OrderBook 與帳務限制。
- 原生 UI acceptance 留在玩法完成後；本 E0 不修改 runtime、snapshot schema 或存檔 gate。

## 已採納決策組合

| ID | 待決事項 | 建議採納值 | 依據與邊界 |
|---|---|---|---|
| E0-1 | 每日長度、階段 tick 比例、速度 | 以 **1,200 個交易 tick** 為完整市場日；目前 1x 每 tick 1 秒，約 20 分鐘。只把開盤、盤中、尾盤計入交易 tick：開盤 15%（180）、盤中 65%（780）、尾盤 20%（240）。盤前與盤後不推進市場 logical tick、不做一般交易，由玩家命令開始下一階段；收盤是停止交易後的日界命令。Career 支援暫停／1x／2x／4x；Sandbox 保留較高速測試。 | 20 分鐘落在 GDD 建議 15–30 分鐘內。階段比例是可調初值，不是平衡定案。現行有 0.5x／1x／2x／5x，4x 尚不存在；採納後 4x 是 Career 新速度，不代表現有模式已支援。速度只改 tick wall-clock 間隔，不改每 tick 的市場結果或 RNG 消耗。盤前／盤後等待及休市不依 wall-clock 補進時間，也不讓 G-06 自動衰減或 News 自動到期。 |
| E0-2 | 隔夜未成交委託 | 所有一般委託第一版均為 DAY；進入收盤時逐筆取消尚未完成委託，持倉保留到隔日。首個 Career prototype 不允許 overnight/GTC 委託。 | 依 GDD 02 §5、GDD 09 §8.1／§12。GDD 09 §4.2 提到隔夜委託，與上述明確 DAY 規則有衝突；建議將 §4.2 解讀為隔夜持倉及隔日市場反應，不保留前日掛單。 |
| E0-3 | 收盤價、成本、公司行動、隔夜風險 | 收盤價取當日最後一筆實際成交價；當日無成交則沿用前一收盤價；Career Day 1 若從未成交，使用 session 初始化 Stock 價作 Day 0 參考並標記「無成交」，不造收盤成交或指定價格。沿用現有帳務成本與已實現損益語義；持股、現金、未實現損益跨日。首個 20–30 日 prototype 不加入股息、拆併股、融資、融券或隔夜利息。隔夜價格變化只能由次日真實 OrderBook 成交形成。 | 符合撮合價格不變量與現貨限定；避免日結另造第二套帳本。若使用者希望 prototype 包含公司行動、手續費新制或隔夜資金成本，需另列明規則後才可實作。 |
| E0-4 | Career 長度、崩潰／重開、存檔身份 | 20–30 日是首個原型的驗收里程碑，不是第 30 日強制結束；可繼續同一 Career。新 Career 初始資金依 GDD 09 §8.1 的 10,000,000、零持股。暫以淨資產低於 100,000 作 Career Collapse 可調初值；崩潰後保留結算／研究資料，允許結束並另建獨立 Career，不繼承金錢或永久加成。每個 Career 有穩定 ID 與獨立存檔；同一 Career restore 延續同一時間線，prototype 不支援複製分支。 | 20–30 日與 100,000 門檻沿用 GDD 建議／示例，門檻明確是可調初值。此決策不表示現有模式已有 Career。 |
| E0-5 | Career 資訊權限、News 及事件來源 | Career 歷史可查玩家自己的研究／帳務、公開市場事實、已送達且有權查看的 News、公開角色活動推測；不得查未送達 News 或角色真值。**Career 最終 prototype 納入 D2/D3 類型的公開 News 反應，但必須等 Career 專屬 exact continuation 完成後另立 Phase 接線；本提案不把現有 Sandbox runtime 升級，也不解除其 latch。** 盤前可讀前一日已送達資料。隔夜新聞／事件若要在盤前發布，須新增明確 PRE_MARKET publication contract；actor 只在開盤決策 tick 行動。D2/D3 的 Sandbox typed command 不是 Career 事件來源；Career event source、生成方式與頻率須另立 E4 前置產品／架構決策，未決前不加自動事件頻率。 | GDD 02 §2/§3 與 GDD 09 §10 要求盤前新聞及 20–30 日事件／新聞歷史；Career News 仍須有獨立權限與 persistence gate。現有 D2/D3 tick delivery 僅限 Sandbox，不因本提案改變。 |
| E0-6 | 歷史查詢粒度與保存容量 | 在首個 30 日 prototype 範圍內保留全部玩家委託／成交、研究假設與證據連結、已送達 News、事件狀態、每日市場摘要及重要公開角色痕跡。每筆研究引用綁定穩定 fact ID；只可壓縮未被研究引用、未供角色決策、可由摘要重建的重複報價／深度展示資料。30 日後保留全生涯每日摘要、全部玩家委託／成交／研究與重要語義事件；低價值高頻觀察採可追溯的日內摘要。容量達產品保留界線時先執行確定性壓縮；若仍無法保存完整 snapshot，原子拒絕新 save、保留上一份有效 Career save 並明確回報，不得靜默刪除引用中的證據。 | 先完整滿足 20–30 日學習／回顧驗收，再限制無用的逐 tick 歷史增長。確切位元組預算屬 E3 sizing；不得壓縮交易、G-06、News 或角色決策 continuation state，也不得讓研究 fact reference 變成懸空。 |
| E0-7 | 日結失敗／程式中止 | 採可恢復 `CLOSE_PENDING`：停止新下單及新 tick 決策；以穩定委託身份逐筆取消 DAY orders、釋放 reservation 並記錄結果。E2 先支援同場次安全重試；Career crash/load recovery 僅在 E3 完成後承諾。E3 在第一筆撤單前原子寫入 `CLOSE_PENDING_START` checkpoint；每筆 OrderBook／AccountLedger／journal 變更後，再以完整一致 DTO 寫入原子 close checkpoint。若 close checkpoint 寫入失敗（含磁碟空間不足），立刻停止後續撤單與日界推進，維持 `CLOSE_PENDING`；儲存恢復後先重試提交 checkpoint，再處理下一單。若程序中止，載回最後一份 durable checkpoint；其中仍有效的委託可重新處理，已取消委託只有在 reservation／持倉凍結狀態核對完成後才算完成。任何取消或資產釋放未完成時停留在 `CLOSE_PENDING`，禁止進下一日。 | E3 需定義新的 close checkpoint/quiescent boundary 與原子檔案替換語義；現有 POST_SETTLEMENT snapshot boundary 不會自動代表日結可恢復。E2 尚未完成 E3 前不開 Career save，也不宣稱可跨程序恢復。 |
| E0-8 | 林國雄公開歸因及錯誤判斷者 | 第一個 Career named-actor inference 切片指定林國雄為可推測對象、Kevin 為第一位可能誤判者。玩家與 Kevin 只讀反覆出現的公開委託／成交／深度跡象；輸出「可能是林國雄」及可反駁信心，不將真實 actor ID 當市場事實。Kevin 可把分層承接誤讀成突破追價並沿自身 Goal/Risk/OrderIntent/OrderBook 路徑採取不同動作。 | 對應 GDD 09 §13 前兩項。名稱辨識、活動歸因與誤判是獨立於 G-06（NPC 推測玩家）的新資訊契約；第一版不可透過真實 actor truth 對玩家或 Kevin 揭露答案。所有門檻需可調，不能以固定成功判斷或價格作驗收。 |
| E0-9 | 收盤自動撤單與 G-06 公開痕跡 | 保留 OrderBook 產生的成功撤單匿名活動痕跡，納入既有 G-06 權重與 incomplete-window 語義；不將收盤撤單從匿名 journal 靜默過濾。Career exact continuation 完成後，只由新版 Career capability 使用其正式 continuation authority；既有已 latch 的場次永久維持既有狀態，不因此解除或向舊 root publish。 | 現有自動撤單會寫入匿名 `LIMIT_ORDER_CANCELLED`，而 G-06 已採成功撤單權重 1。密集日結撤單可能超出匿名 journal 視窗；後續 Phase 必須使用既有 AVAILABLE/incomplete 表示，不能把資料不足解讀為無活動。 |

## 架構方向（已由 Career lifecycle ADR 定案）

1. 以 session root 作唯一 Career continuation transaction owner；各 domain 保留目前 owner，輸出不可變、版本明確的 continuation DTO，不建立第二份帳本、OrderBook、market price 或 actor portfolio。
2. 交易日 phase 與命令 gate 必須由 `StockMarketModel`／正式 model command 擁有。只改 UI 或 formal gateway 不足以阻擋 `OrderBook` direct submit、NPC tick、News delivery 或收盤期間撮合。
3. 收盤流程是逐單狀態機，不宣稱批次原子性。E2 先處理同場次重試；E3 需建立日結開始與逐單完成後的 durable Career checkpoint boundary，才可讓 `CLOSE_PENDING` 跨程序 exact-save/restore。所有撤單與資產釋放沿用 OrderBook／AccountLedger；既有匿名 activity journal 與 G-06 規則保持一致。
4. Career News、G-06、G-11 event policy、actor interpretation、PlayerResearch、public journal、RNG、交易日、OrderBook 與帳務均納入 Career exact continuation；未覆蓋的能力維持 fail closed。G-11 internal policy foundation 已由 Phase 3B.10G11 實作並通過定向驗證與 review；這不建立 Career session、事件玩法或持久化。
5. restore 只驗證與原子 publish，不重播 tick、撮合、撤單、結算、Wall-clock 時間或 RNG。

## §13 驗收現況與 Phase owner

| GDD 09 §13 | 現況 | 後續 owner |
|---|---|---|
| 玩家從公開痕跡推測林國雄可能吸籌 | 未完成；現有 G-06 是 NPC 推測玩家，不能反向挪用 | 獨立公開角色歸因架構 gate → E4 |
| 另一角色誤判林國雄並造成不同訂單／結果 | 未完成 | Kevin actor-local observation/belief slice → E4 |
| 玩家大單形成實際深度／滑價／注意力變化 | 個別能力部分存在，尚未跨日整合 | E4；保留現有 OrderBook 驗收 |
| 不同角色依 News 送達時點作出不同策略 | Sandbox Kevin／Black Shark 已有切片；Career 尚未啟用 | E3 exact continuation → Career News phase → E4 |
| 假設可失效、系統不裁決正解 | 同場次部分存在；跨日研究未完成 | E3 保存研究 → E4 |
| 收盤回顧並保留到下一日 | 未完成 | E1/E2/E3/E4 |
| Career 隱藏 Debug truth；Sandbox seed 可重現 | Career 模式不存在；Sandbox 有既有邊界 | E0 權限 ADR → E3/E4 |
| 撮合／資金／持股／部分成交／撤單／滑價／無裸空回歸 | 有既有測試；本提案不重跑 | E1/E2/E4 最小相關回歸 |

## Phase 3B.10E0 規格

- **Goal：** 將 GDD Slice E 與 §13 轉成已採納、可實作的 Career 規則與正式 Architecture Decision，並凍結 E1–E4 依賴。
- **In Scope：** 本決策表；§13 traceability；session root／domain owner／continuation inventory；Career/Sandbox/Debug 資訊權限；命名角色公開證據新契約；E1–E4 phase dependency 與每 Phase 的 AC、測試、rollback。
- **Out of Scope：** Java runtime、存檔格式／schema、開啟既有 latch、調整 G-06／D2/D3 行為、Career UI/native UI acceptance。
- **Architecture Decision Reference：** [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md) 已定案 state ownership、續存、交易日、durable close boundary、compatibility、rollback 與 reopen trigger；[E1–E4 Phase Specifications](../implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md) 已建立，但 E1–E4 依檔內 Gate 保持 Pending。E1 direct OrderBook gate／成交發布完整 owner 清單仍是 Phase READY 前置條件。[G-11 event policy ADR](../architecture/adr-career-event-policy-g11.md) 已採納，僅授權 internal policy foundation。
- **Dependencies：** E0-1～E0-9 使用者決策及 Career lifecycle ADR 已完成；仍依賴 GDD／Gaps 同步與 E1–E4 Phase Specifications 定稿。另依賴 GDD 02/05/06/07/09；Gaps G-02/G-03/G-04/G-06/G-08/G-09/G-11/G-12/G-13/G-16；3B.9D.0–D.3 contracts/reports；現有 V1/V2、G-06 與 News fail-closed gates。
- **Affected Modules／Contracts：** 只盤點 `GameMode`、`StockMarketModel`、simulation tick／speed、session root／snapshot、OrderBook／AccountLedger、ResearchNotebook、public journal、G-06、News、actor runtime；本 Phase 不修改 runtime。
- **Acceptance Criteria：** 產品決策逐項被採納或明確維持 Pending；§13 八項都有證據、缺口與後續 Phase；Career News／G-06／G-11／研究等狀態都有 exact-continuation owner；close failure、durable checkpoint boundary、phase mutation gate、新聞／玩家資訊權限及收盤匿名活動語義寫入正式 ADR；E1–E4 分別有完整 Phase Specification；E3 只為新版 Career 建立獨立 restore/publish authority；既有已 latch 的 G-06／News 場次不因 E3 而解鎖，也不向舊 root publish。
- **Test Strategy：** 不跑 runtime 測試；文件與 source 做目標式交叉核對，避免重跑 D.3 或無關完整套件。後續 E1–E4 依受影響撮合／帳務／persistence 範圍再跑定向回歸。
- **Expected Evidence：** 使用者採納紀錄、Architect 正式 ADR、§13 traceability、state owner/continuation inventory、E1–E4 specs、未解除 gate 清單。
- **Risks：** 把 Sandbox News 誤當 Career continuation；把 G-06 玩家歸因誤當 NPC 名稱歸因；以 UI 隱藏取代 model phase gate；忽略 G-11 legacy event policy 邊界或自動撤單的公開匿名痕跡；將逐筆取消誤寫為原子批次。
- **Rollback：** E0 不動 runtime；若產品方向改變，只撤銷尚未採納提案並修訂 ADR／phase specs。已建立的 Career save 不可降版覆寫；所有 runtime gate 依其獨立 exact-continuation 結果處理。
- **Open Questions：** Career event source、生成方式與頻率；PRE_MARKET News publication contract；E3 sizing 的確切位元組預算；超過 30 日後的高頻歷史保留細節。這些屬後續產品／架構 Phase，E0-1～E0-9 採納不授權工程自行補定。
- **Implementer Boundary：** E0 僅文件與 Architecture Decision；使用者決策完成後由 Architect 更新 ADR，Planner 另立 E1–E4 Phase；任何涉及 phase lifecycle、OrderBook、帳務、snapshot、G-06 或 News 的 runtime 工作不得越過其 Phase gate。

## 採納紀錄

2026-11-06：使用者回覆「採納提案全文（建議）」。因此 E0-1～E0-9 採納值已凍結為產品規則。Career lifecycle ADR 亦已完成；Career runtime、正式 Career save/load 與既有 G-06／News latch 尚未因此開啟，需遵守 E1–E4 Phase Gate。
