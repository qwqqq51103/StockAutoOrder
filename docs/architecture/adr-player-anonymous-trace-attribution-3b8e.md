# ADR：G-06 匿名公開市場痕跡與漸進玩家推測

## 狀態

原 ADR 已採用為 3B.8E.0 匿名活動資料來源邊界。2026-11-05 後續決策已採納完整 G-06 MVP 規則、Career＋Sandbox 新場次預設啟用與 session-latched fail-closed policy；細部決策見本文末 addendum。3B.8E.1 runtime 已實作並等待獨立 Reviewer；進度與證據見 [Phase report](../implementation/PHASE_3B_8E_1_PLAYER_ACTIVITY_ATTRIBUTION_REPORT.md)。原生 UI 與 restore-first 使用者入口仍延期。

## Context 與 Current State Evidence

- 原 ADR 建立時，GDD 第五章與第九章已選擇漸進推測：NPC 起初只看匿名公開痕跡，重複委託／成交可累積玩家假設，且允許誤認；低活動時 Attention 下降。當時尚未定義的首個切片數值與規則，已由本文 2026-11-05 addendum 採納並收斂；跨角色差異及 Career 呈現仍另行處理。
- `ParticipantActivityEngine` 的 V1 attribution 固定為 `UNKNOWN`；不得只把它改成 `PLAYER`。
- `PublicMarketDepthObservation` 是匿名價位聚合，不能區分委託新增、取消與成交。`PlayerOrderBookExposureSnapshot` 及玩家成交回顧屬於玩家私有查詢，不能提供給 NPC。
- `OrderBook` 的 engine lock 擁有委託簿與帳務結算狀態。委託接受、取消、成交可在此找到已提交的狀態轉移點；Swing 通知在狀態轉移後派送，`TradeExecuted` 則透過非同步 publication executor 發布且包含交易者類型及訂單 ID，兩者都不是新的匿名證據來源。
- 早期決策曾先採納 [G-06 可調規則文件](../design/G06_TUNING_PROPOSAL_NOT_ADOPTED.md) 的初值；2026-11-05 後續已採納完整規則、mode activation 與 persistence lifecycle，正式決策見本文末 addendum。
- `StockMarketModel.runSimulationTick()` 持有 session lifecycle lock 執行市場行為與 NPC 決策；model-owned 個人委託／撤單 command 也在該 lifecycle boundary 內序列化。OrderBook 的 legacy/direct mutation callers 仍可能不持有該 lock，因此公開事件 tick 定義為提交狀態轉移時讀取的 model logical clock snapshot，並需具跨執行緒可見性；事件先後仍只由 engine-lock sequence 決定。老王 Belief 於既有零售決策前路徑取得 actor-local observation。
- D2.2 schema 2 validation-only Gate 已 PASS，但正式 V2 save/load/publish 仍 fail closed。任何日後會影響決策的玩家候選、Attention、窗口或隨機狀態，必須在開放正式續存前納入 exact continuation，或讓啟用該狀態的場次持續禁存。

## Constraints

- Career NPC 只能看市場已公開的活動，不得取得玩家 owner、帳戶、私人成交、私有委託曝露、未送出的意圖或 Debug 真值。
- 事件順序須由 OrderBook 狀態轉移的 engine-lock 線性化點決定；不得以 EDT、executor 發布時間或牆上時鐘排序。
- 公開痕跡只能說明一項匿名市場活動，不能證明數筆活動來自同一人。後續玩家推測必須保留不確定性並允許誤認。
- 玩家及 NPC 繼續共用現有資金、持股、風控、滑價與 OrderBook 撮合規則。新認知不得直接改價格或造成交。
- 第九章第 14 節禁止實作者自行補完尚未定義的規則。首個切片的候選配對／反證／信心、同側多候選效果、啟用預設與 persistence lifecycle 已由使用者採納；實作須依本文 addendum 與 Phase 3B.8E.1，不得超出已確認規則。
- 原生 UI 驗收依使用者指示排在玩法完成之後。

## Decision

1. 由 OrderBook 在 engine lock 內記錄有限容量、immutable、owner-free 的公開市場活動事件。事件種類限於已接受且公開的限價委託、已生效的撤單及已結算的逐筆成交。拒單、失敗撤單、未送出的意圖及未成交的即時委託不產生事件。事件 commit 後讀取 `StockMarketModel` 可見的 logical tick；tick 僅作時間桶，engine sequence 才是唯一事件排序依據。
2. 每筆事件只含 logical tick、由同一 OrderBook 單調配置的公開事件順序、事件種類、買賣側、價格及數量。不得包含 Order、Trader、UserAccount、order ID、owner ID、真實 PLAYER 標記、帳戶或私有曝露資料。成交側只表示成交主動側，不表示參與者身分。
3. Journal entries 與 FOK event sequence slots 必須在帳務結算前配置完成；提交後只更新預配置容量的 ring buffer，不在已結算交易路徑配置記憶體。接受事件在 reserve 成功且限價單進入 working book 後提交；撤單事件在移除及資產解除凍結成功後提交；成交事件在帳務結算與簿狀態／價格更新成功後提交。Event logical tick 在狀態轉移成功後取樣，維持 commit-time clock 語義；多筆成交依 `commitFillLocked` 實際提交順序套用預備序號。不可在 prepare 時取樣 tick，因 legacy/direct OrderBook caller 與 model tick 可能並行。Immutable public event projection 在讀取 frame 時建立。若事件驗證或序號耗盡而無法表示，保留明確 drop metadata，不得中斷或回滾已提交的市場交易。FOK／市價單只以成功成交事件表示，不輸出未公開的即時委託意圖。Restore 重建不製造新活動。
4. Journal 使用有界保留，容量採現有 tick-owned 公共活動狀態使用的 256 筆工程上限。這是記憶體保護上限，不是 G-06 的玩家辨識窗口或玩法數值。淘汰資料時，frame 必須保留 earliest complete tick、oldest retained sequence／tick 與 drop metadata，讓後續消費者可以判斷所需窗口是否完整；資料不足時不得當成沒有活動。Detached restore 將新的暫存 journal 完整性下界設為還原 tick，且不把還原前活動重播為新事件。
5. OrderBook 提供 immutable detached frame。第一個子階段只把 frame 附加到老王既有決策前 `ActorObservation`；舊建構方式與其他角色路徑維持相容。此階段 Belief extractor 不消費 frame，Goal、Strategy、Risk、OrderIntent、帳務、RNG 及市場結果不得改變。
6. 此階段不新增玩家候選、Attention、跨 tick inference cursor 或任何續存狀態。存檔 DTO、schema、fingerprint 與 V2 gate 不變。日後任何會影響決策的 G-06 狀態仍須先定義 exact continuation／跨日政策；不能依賴「這階段未保存 frame」作為永久相容策略。
7. 3B.8E.0 只提供資料來源與 observation seam，當時不新增 cognition 或改變決策。其後 G-06 首個 cognition slice 限老王，完整數值及「匿名痕跡 → 可錯認 PLAYER 假設 → Attention → OrderIntent 效果」已由本文 addendum 與 Phase 3B.8E.1 定義。沒有公開身分錨點時，不宣稱啟發式可可靠辨識真實玩家。

## Alternatives 與 Trade-offs

- **將 `TradeExecuted` 或 OrderBook UI listener 當作公開事件來源：不採用。** 發布時間不等於狀態提交順序；成交事件另包含交易者類型和訂單 ID，UI listener 走 EDT。
- **只取匿名五檔或 L1/L2 聚合：不採用作為漸進參與者推測來源。** 聚合變化無法分辨新增、撤單與成交，也無法維持可檢查的事件順序。
- **直接把玩家私人成交／曝露轉成 NPC evidence：不採用。** 會跳過 Career 資訊邊界，且讓 NPC 擁有玩家未公開資訊。
- **直接把公開活動標成已確認 PLAYER：不採用。** G-06 只依已採納的匿名候選規則產生可錯認假設與 Attention；不得略過證據、推測和衰減流程直接寫入確定身分。
- 引擎內 journal 增加少量常駐記憶體與同步 append 成本，但能以同一狀態轉移來源保證順序、匿名及成交真實性。

## Migration 與 Compatibility

- 第一階段只增加暫存事件 DTO、bounded journal/frame、OrderBook 記錄點、老王 observation 欄位與定向測試；不改 OrderBook 撮合結果、既有 `TransactionJournal`、帳務、RNG、session tick 順序或 persistence wire format。Restore 僅設定新 journal 的記憶體 history lower bound，不恢復或持久化匿名事件歷史。
- `StockMarketModel.timeStep` 改為 volatile read/write，確保 direct OrderBook caller 取得最新 clock snapshot；不改 tick 更新順序、capture lock、存檔 wire shape 或交易語義。舊 `ActorObservation` 建構方式使用空且完整的 frame；既有 L1/L2、玩家私有交易回顧及五檔曝露 DTO 語義保持不變。
- restore 建立新 OrderBook 時，活動 journal 從空狀態開始。因第一階段 observation 不被 extractor 消費、不留 cursor、不改決策，這不改變 V1 續跑行為。
- 開放 G-06 cognition 或 Attention 對決策的影響前，重新檢查 persistence inventory。所有會影響未來行為的 evidence、候選狀態、時鐘、窗口、序號、衰減與 random/cache 必須 exact capture/restore，或在該模式啟用期間禁止 public capture/save/load/publish。

## Rollback

移除新增事件/frame/journal、OrderBook append 點、`ActorObservation` 欄位、老王 observation 接線及本階段測試即可。沒有持久資料需要轉換。不得移除既有 persistence fail-closed gate。

## Reopen Trigger

- 無法在引擎狀態轉移點取得 logical tick 和序號，或 journal overflow 無法明確呈現。
- 想用公開事件外的 player owner、私有帳戶、私人成交／曝露或 debug 真值建立 NPC 推理。
- 加入可靠真實身份歸因、共享角色記憶、觀察者能力差異或不同資訊權限。
- 讓 G-06 認知／Attention 改變下單，或將其存入 V1/V2 continuation；必須另作資訊邊界與 persistence 決策。

## 後續 Phase 限制

- `3B.8E.0` 只建立匿名活動資料來源與 observation 接線，不宣稱完成 G-06，也不得改變玩法決策。
- 下一個 PLAYER inference／Attention Phase 在實作前需定義 observation window、候選分群及提升／反駁規則、信心表示、Attention 上限與衰減、觀察者差異及 overflow 處理。
- 決策切片應至少證明：初始匿名、重複痕跡形成低信心但可錯認的候選、無活動衰減、未知／不完整 evidence 不提升信心、某個合法決策變化經現有風控與真實 OrderBook 撮合，以及 Career 不洩漏真值。
- G-06 cognition 與跨存檔／跨日 Career 為不同 continuation phase。D2.3 完成本身不自動保存新加的 G-06 狀態。

## Addendum：G-06 cognition、啟用與存檔邊界（2026-11-05）

### Context 與現況證據

- 使用者已採納 `docs/design/G06_TUNING_PROPOSAL_NOT_ADOPTED.md` 完整 MVP 規則，以及 Career／Sandbox 全新場次預設啟用、session-latched fail-closed。候選、Attention、pending effect 與序號游標會改變未來決策，故不得部分保存。
- 現有 `GameMode` 只有 BEGINNER、PRO、SANDBOX，沒有 Career。G-06 為 session-level 能力；相容策略是目前三種 production 新場次皆 default-on，不把 BEGINNER／PRO 改稱 Career，也不改它們的難度、UI 或資訊權限。未來 Career／Sandbox 權限映射屬 G-16。
- 新 `StockMarketModel` 預設老王 `LEGACY`／`BELIEF_OFF`。目前匿名活動 frame 只在 Belief runtime active 時附加；若 G-06 依賴該開關，預設場次會被 latch 卻無玩法效果。
- 應用入口目前先建一般 model/runtime，再啟動模擬；它沒有 restore-first bootstrap。對 G-06 root 的 root-bound load/publish 必須拒絕。Detached `restore(snapshot, clock)` 沒有 live-root 參數，只能建候選，不能自行判斷另一個 root 是否已 latch。
- 現有 `restoreDetached*`、`markDetachedSession()`、`activatePublishedSession()` 等 public restore seam 可被直接呼叫；必須納入不可偽造的 restore authority／origin 邊界，不能只在 persistence service 或 UI 擋。
- 現有 `belief-goal-contract.md` 限制 Belief 不得進 ExecutionProposal／OrderIntent；Lao Wang Cognitive V1 也把 Belief 限於 Goal lifecycle。G-06 Attention 是使用者另行採納、與既有 BeliefView 分離的 actor-local 執行尺寸規則，不擴張一般 Belief 權限。

### 決策

1. **完整規則。** 採納 G-06 完整 MVP：owner-free 公開事件分群、允許錯誤 PLAYER 假設、32 ticks 窗口與 1／1／2 權重、4 分／2 ticks／2 種活動門檻、信心帶、每側最多 4 候選、Attention 0–100 與完整無活動窗口衰減、同側多候選 deterministic tie-break、跨交易日記憶及不完整 frame 處理，細節以 G-06 規則文件及 Phase 3B.8E.1 為準。
2. **Session policy。** 新 production session 在對外發布、接受命令、capture 或第一 tick 前，使用可調 G-06 設定，先設 sticky latch 再啟用 cognition。設定無效時場次建立失敗。現行 BEGINNER／PRO／SANDBOX 新場次皆適用；不依賴 `GameMode` 字面判定 Career。
3. **Origin。** session 必須以明確不可變 origin 建立。RESTORED origin 從建構／還原流程開始即 G-06 永久關閉；不得由 `timeStep == 0`、detached 狀態或 mode 推導。還原時先進入 RESTORING，經 restore authority 回填，再成為 G-06-off detached candidate，保留 V1 restore／recapture 相容性。
4. **認知接線。** G-06 在老王決策前獨立讀取實際 OrderBook frame，明確標為 AVAILABLE（包括完整零事件）；舊 ActorObservation 建構式與缺失來源為 UNAVAILABLE。此路徑不依賴 BeliefRuntimeMode，預設 LEGACY／BELIEF_OFF 也運作；不得自動切 GOAL_AWARE 或 DEPTH_V2。
5. **OrderIntent 效果。** Attention 達標後，下一筆符合 side 的既有 Lao Wang intent 一律 floor(quantity / 2)，含 `RISK_OVERRIDE`；零數量略過並消耗該效果。只修改 quantity，保留 side、type、price、urgency、style、disposition、reason／reason code。正數仍走 Trader、StrategyPipeline、AccountRiskPolicy、IntentExecutor 與 OrderBook。這是對舊 Belief→Execution 邊界的窄幅、明確命名增補，不授權 BeliefView 決定方向或擴大其他角色權限。
6. **Persistence gate。** G-06 latch 與 D2.3 V2 latch 獨立。G-06 live model 的 direct/service capture、root capture、save、root-bound read/load、restore-into-root 及 publish 都在任何 DTO exposure、encode、repository I/O、hydrate 或 reference swap 前 fail closed。list／inspect metadata 可唯讀。Schema 2 validation-only capability 不可繞過 G-06 gate。Detached restore 可離線建立 G-06-off candidate，但不能 publish 到 G-06-latched root。
7. **Restore authority。** public restore-only model mutation 只允許具不可偽造 authority 的 RESTORING model 呼叫；一般 live model（含 G-06-off live model）不能用該 API 重建。`markDetachedSession` 與 `activatePublishedSession` 同樣須由受控 lifecycle authority 執行。root publish 在 root＋舊 model 鎖內、commit/reference swap 前再檢查 G-06 latch。
8. **存檔代價與 UI。** 新場次 default-on 因而自第一刻起不可存檔，也不能在該 live root 載入／發布另一存檔；停止、切 mode、清除候選都不解除。要延續 G-06 狀態需另做 exact continuation。原生 UI 與 restore-first UI 仍依使用者要求延後；現有 app 啟動流程尚無 restored-origin 使用者入口，須明記為後續 bootstrap/UI 工作。

### Alternatives 與取捨

- 不採只在 Save／Load UI 隱藏按鈕：public model capture、snapshot service、restore-only methods 與 publish 都是可直接呼叫的路徑。
- 不採把候選／Attention 寫入現有 V1/V2 schema：這些狀態尚無 exact continuation contract；D2.3 完成不會自動涵蓋 G-06。
- 不採無條件改變 Lao Wang 為 GOAL_AWARE／DEPTH_V2：這會改變既有策略、風險、RNG 與 persistence 行為，超出本 Phase。
- default-on 加 fail-closed 的直接代價是全新 production session 永久不可存檔／從該 root 載入。已採納效果也可能縮小或略過原數量為 1 的緊急防守單；這不是重新評估 actor-level RiskAssessment，而是明確選定的量化效果。正數 intent 仍通過下游帳戶與 OrderBook checks。

### Migration、相容性與 Rollback

先新增明確 session origin／restore authority 與不可逆 G-06 latch，再建 actor-local cognition、AVAILABLE frame 接線、預設 LEGACY intent adapter 與 persistence gates。V1 wire format 不變；V1 restored-origin 永久 G-06-off。V2 仍受 D2.3 gate 限制。rollback 可停止新的 cognition 與 intent adapter，但已 latch 的場次不得解鎖或存檔；只能終止場次並建立新 session。

### Reopen Trigger

若要保存 G-06 狀態、讓 restored-origin 啟用新 cognition、新增 observer／跨 actor memory、變更匿名資訊邊界、改變任何 mode 權限，或修改已採納的同側 OrderIntent 效果，重開 Architecture Gate。若需要使用者從現有啟動畫面載入舊檔，先完成 restore-first bootstrap 與 UI 工作；不得改成向已 latch root publish。
