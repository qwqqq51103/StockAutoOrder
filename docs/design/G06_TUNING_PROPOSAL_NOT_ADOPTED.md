# G-06 認知可調初值與玩法規則

## 狀態

使用者已於 2026-11-05 採納本文件**完整 MVP 規則**，包含參數表、匿名候選配對、信心／反證、多候選效果、Career 與 Sandbox 新場次預設啟用，以及 session-latched fail-closed persistence policy。表列可調初值由 `AnonymousPlayerActivityConfig` 承載。候選相似度、信心分帶與 `floor(quantity / 2)` 是已採納的 MVP 規則公式，不屬可調參數；修改它們須先修訂規則與 Phase／ADR。Phase 3B.8E.1 已完成實作及定向驗證，獨立 Reviewer 已 PASS、無未解 P0／P1；證據見 [Phase report](../implementation/PHASE_3B_8E_1_PLAYER_ACTIVITY_ATTRIBUTION_REPORT.md)。

此檔名沿用早期「未採納提案」名稱以維持既有文件連結；目前內容是已採納的 G-06 規則。

## 已確認方向

- NPC 起初只看匿名公開痕跡；不能直接知道委託或成交屬於玩家。
- 重複公開活動可逐步形成可能的 PLAYER 歸因，並允許誤認。
- 長時間不活躍時 Attention 下降。
- 第一個認知切片先限老王一名觀察者；玩家辨識與注意力不得讀取私有成交或真實 owner。

## MVP 可調初值（已採納）

| 項目 | 起始值 | 用途 |
|---|---:|---|
| 觀察窗口 | 最近 32 個 logical ticks | 限制推測使用的近期匿名活動；OrderBook 256 筆只作工程保留上限。 |
| 歸因證據權重 | 接受限價委託 1、成功撤單 1、已結算成交 2 | 成交是較強的市場活動證據，但仍不能指出參與者身分。 |
| 初步候選門檻 | 4 分，跨至少 2 個 ticks 且含至少 2 種活動 | 只形成「可能是玩家」的低信心假設，不標記為確定 PLAYER。 |
| Attention 尺度 | 0–100，上限 100 | 表示角色近期對重複匿名活動的注意程度。 |
| Attention 增量 | 同上表權重，單一 tick 最多加 4 | 避免單一 FOK 多筆成交瞬間填滿 Attention。 |
| 不活躍衰減 | 連續 12 ticks 沒有相符活動後，每 12 ticks 減 1 | Attention 逐步下降；零值時不保留候選信心。 |
| 觀察者 | 先限 Lao Wang | 先驗證一條 observation → belief → decision 路徑，不替其他 NPC 編造能力差異。 |
| 初期行為效果 | Attention 達 40 後，下一個既有方向的 OrderIntent 固定採 `floor(原數量 / 2)`，仍走既有風控與 OrderBook | Attention 門檻由設定承載；縮量比例與整數取整是固定 MVP 規則。效果只改執行尺寸，不提供方向、不造價、不保證成交。 |

本表中的窗口、權重、假設門檻、候選數量、Attention 門檻／上限／增量與衰減值都由 `AnonymousPlayerActivityConfig` 驗證並提供初值。候選價格相差至多一個較大市場 tick、數量在中位數的 1/2 至 2 倍、信心分帶界線及半量整數取整是固定的 MVP 規則，不是 runtime tuning 欄位；更改需重開規則與 ADR 審查。

## 不完整資料規則

- `PublicMarketActivityFrame` 判定所需窗口不完整時，不增加歸因分數，也不把缺失活動當成無活動。
- 一筆成交可同時由多筆匿名痕跡形成；推測允許混合來源與誤認，不將事件序號解讀為永久參與者識別碼。
- 候選與 Attention 會影響未來決策。第一個 MVP 不擴充 persistence schema，採 session-latched fail-closed：G-06 只可在新場次啟用，啟用前設 latch；之後該場次所有 capture/save/root-bound load/publish 入口都拒絕，切回其他 mode 也不解除。從舊存檔還原的場次不得啟用 G-06；要保留跨存檔延續，另開 exact-continuation Phase。

## 已採納後續範圍與限制

- 12 logical ticks 對目前遊戲時長的平衡效果尚未實際遊玩校準；採納初值不代表永久不可調。
- 觀察者差異超出首個只限老王的 cognition 切片。
- 原生 UI 與任何一般玩家可見的 G-06 面板依使用者指示留到玩法實作完成之後。
- 本專案目前 `GameMode` 只有 BEGINNER／PRO／SANDBOX，沒有 Career 模式。G-06 是 session-level 能力，現行所有全新 production 場次均預設啟用；這不把 BEGINNER／PRO 改稱 Career，也不變更它們的難度或資訊權限。
- 從舊存檔建立的 restored-origin 場次永久停用 G-06。啟用 G-06 的場次在 capture、save、root-bound load 與 publish 上 fail closed；靜態 detached restore 只能產生 G-06 關閉的 restored-origin candidate，且不能發布到已 latch 的 live root。
- 已採納的同方向 OrderIntent 效果適用於一般及 `RISK_OVERRIDE` 意圖，只改數量，保留 side、type、price、urgency、style、disposition 與 reason。縮量可能弱化甚至略過緊急防守單；這是已採納規則的殘餘風險。

## 產品決策（已採納）

完整規則已採納：候選如何配對、多候選如何共享單筆 OrderIntent 效果、Career／Sandbox 新場次預設、以及 session-latched fail-closed 都已確定。G-06 Phase 必須完成觀察、假設、Attention、OrderIntent 尺寸效果與 persistence gate 的垂直切片；只做觀察或候選不算完成。

## 完整 MVP 規則（已採納）

以下分群、重複 frame、反證、整數取整、跨日與續存規則均已採納，作為 G-06 第一個可實作切片的正式玩法規則。

### 匿名痕跡與候選分群

- 「候選」是可能屬於玩家的一組相似匿名活動，不是參與者紀錄或穩定身分。Production cognition 不讀 owner、Order、Trader、帳戶或真實玩家交易資料；`sequence` 只用來去重。
- 買、賣活動分開分群。候選的 side 必須相同；活動種類可以不同，才能觀察同一方向的掛單、撤單與成交組合。
- 一筆新活動可加入候選，需同時符合：價格與候選近 32 ticks 活動的中位價格相差不超過兩者較大的市場價格 tick；數量落在候選近 32 ticks 活動數量中位數的 1/2 至 2 倍（含端點）。中位數樣本數為偶數時取較低中位數。
- 若同側有多個候選符合，選價格差最小者；再同分時選數量差最小者；仍同分時選建立 sequence 較早者。活動事件不能與既有候選配對時，建立新候選。這些是匿名相似度規則，不代表追蹤到同一參與者；不同 NPC、老王自身或多名參與者仍可能被混成玩家候選。
- 同側最多保留 4 個候選。建立新候選而已滿時，淘汰 Attention 最低者；同分淘汰最近活動較早者，再同分淘汰建立 sequence 較早者。此限制避免觀察者狀態隨事件無界增長。
- 候選分數只計最近 32 ticks 的事件；事件逐筆依 sequence 去重。每候選每 tick 的可計分權重上限為 4。限價委託接受與成功撤單各 1 分，成交 2 分。

### 推測、信心與反證

- 候選達 4 分、跨至少 2 個 logical ticks 且包含至少 2 種活動種類時，形成「可能是玩家」推測。信心分帶為：未達門檻／無、4–7 低、8–15 中、16 以上高疑度；分帶是遊戲內啟發式程度，不是校準過的真實機率，也永不表示已確認身分。
- 不同 side 的活動不作為反證，因為匿名痕跡無法證明參與者不能反向交易。不符合分群條件的同側事件建立另一候選，不降低既有候選信心。唯一自然衰退是證據離開 32-tick 窗口、候選不再達門檻，以及 Attention 依下節衰減到零。
- 同一 frame 可能重疊送達；每位 observer 保存已消費的 sequence high-water，只處理更大的 sequence。frame completeness 只依 `isCompleteFromTick(windowStart)` 及 journal drop metadata 判斷；已完整涵蓋 window 的 frame 允許出現更早、window 外已淘汰活動造成的 sequence 跳號，不得把它誤判為窗口內缺漏。frame 自身違反 sequence 遞增／high-water invariants 或完整性 metadata 矛盾時，該次觀察不更新信心、Attention 或 inactivity 計時。

### 資料可用性與注意力

- cognition 輸入必須區分 `AVAILABLE`（含完整但零事件的已確認安靜市場）與 `UNAVAILABLE`。舊 `ActorObservation` 建構式的空 frame 視為 `UNAVAILABLE`，不得由 `events.isEmpty()` 或 `isCompleteFromTick(0)` 猜為安靜市場。
- 觀察窗口為 `[max(0, currentTick - 31), currentTick]`。所需範圍不完整、journal overflow 影響窗口、輸入 unavailable 或序號資料無法解釋時，該次不加證據，也不當作無活動衰減。完整且零事件的窗口才是有效無活動觀察。
- Attention 為每候選 0–100。候選已達推測門檻後，依該候選當 tick 的事件權重增加，單 tick 最多 +4。候選連續 12 個完整 logical ticks 沒有相符活動後，每再滿 12 個完整無活動 ticks 減 1；任一相符活動會重新開始計時。Attention 到 0 且候選不再有窗口內證據時刪除候選。
- 跨交易日但同一場次時，候選與 Attention 留在記憶體並依 logical ticks 繼續；休市時沒有 logical ticks 就不額外衰減。新開場次從空狀態開始；若從存檔續玩，則須由 exact continuation 還原相同狀態。這項提議不允許以部分或近似狀態恢復。

### 單一決策效果與續存邊界

- 只有候選仍達推測門檻、Attention 至少 40，且老王既有 OrderIntent 的 side 與候選 side 相同時，才將該 intent 數量改為 `floor(原數量 / 2)`。結果為 0 時略過該次 intent；正數仍通過既有風控、帳務預留與 OrderBook。每次 Attention 從低於 40 跨到至少 40，只觸發一個待處理效果；效果套用於下一筆符合 side 的 intent，或在候選失去門檻／Attention 低於 40／候選移除時取消。價格與方向不由 G-06 改寫。
- 同側多個候選同時有待處理效果時，一筆 OrderIntent 最多縮量一次；選 Attention 最高者，再以近窗分數最高、建立 sequence 最早作 tie-break。套用後清除該 side 所有當時已達 Attention 門檻的 pending effects，避免多個匿名候選把同一 intent 連續縮量。
- Career 與 Sandbox 的 production cognition 都只讀公開痕跡，不新增 diagnostics UI 或可把推測轉成真值的 hook。只有測試 fixture 可在 cognition 外另持真實來源標籤，斷言允許誤認。
- 候選、Attention 與待處理效果都會改變未來決策。只允許全新場次啟用 G-06，啟用前先設 sticky latch；該場次 V1／V2 capture、save、root-bound load、restore-into-root 與 publish 正式入口都拒絕。舊 V1／V2 restore 場次永久不得開啟 G-06；切 mode、清除畫面或候選過期都不解除 latch。此政策獨立於 D2.3 V2 latch，不支援跨存檔延續。若需在 G-06 場次存讀檔，另做 exact continuation，保存候選證據、sequence high-water、Attention 與 pending effects。

### 啟用契約（已採納）

- 以明確 session-level `anonymousPlayerTrace` 設定啟用，不把既有 Lao Wang belief mode 名稱推定成產品選擇；Career 與 Sandbox 全新場次預設啟用，不新增 UI 開關。現行 BEGINNER／PRO／SANDBOX production 新場次一律使用此預設；restored-origin 場次永久停用。
- 認知算法在 Career／Sandbox 使用相同匿名輸入和規則；不把測試 fixture 的真實來源送進 runtime。
- G-06 必須在新場次對外發布、可接受命令、capture 或開始第一個 tick 前完成啟用與 latch。還原場次不可由 tick=0、舊 GameMode 或重新初始化推導成新場次。

### 已採納決策與實作門檻

本規則組合已採納；ADR addendum 與 Planner Ready review 已完成，Phase 3B.8E.1 的 runtime、session origin／restore authority、LEGACY／BELIEF_OFF 接線、OrderIntent 效果與 capture/save/load/publish gate 已實作，獨立 Reviewer PASS 且無未解 P0／P1。平衡初值尚未由實際遊玩校準。若要改分群門檻、候選上限、Attention 效果、跨日或續存其中任何一項，先修訂本規則與相應 Phase／ADR，再修改 runtime。
