# ADR：世界事件與新聞傳播分離

## 狀態

已採用作為 GDD Slice D 的架構邊界。此決策只允許先建立獨立資料契約與測試接縫，不代表新聞已接入遊戲或角色已依消息做決策。

## Context 與現況證據

- `ScenarioEventEngine` 已有 seeded 自動／手動事件、兩階段 `Frame`、角色分類 `Effect`、有限事件歷史及 capture／restore。
- `StockMarketModel.advanceMarketEventState()` 在角色決策前推進事件；角色可直接依 raw `Effect` 變化行動，並會因 Effect 改變撤銷既有掛單。這不是新聞送達後由角色解讀。
- `ActorObservationAdapter` 與 `BlackSharkObservationAdapter` 產生的 `PublicEventObservation.delivered` 由 `Effect.active()` 推得；目前未找到生產程式消費該 observation 的呼叫。
- `FormalTradingQueryFacade`、`PublicMarketFactProvider` 與 legacy dashboard 會投影 active frame 或事件歷史。既有事件設定頁可讀取、編輯與觸發事件；若未公開事件沿用這些出口，會繞過消息可見性。
- `GameMode` 目前只有 BEGINNER、PRO、SANDBOX，尚無 Career 權限模式。單純隱藏設定頁不足以形成資訊邊界。
- `MarketEventCatalog` 含 24 個 scenario，部分名稱及效果帶有固定反轉故事；這些不等於符合 GDD 的新事件／新聞玩法。
- 正式價格仍由 OrderBook 的實際成交更新。事件不得直接指定價格或強制成交。
- GDD 第九章 §14 將事件預期、新聞延遲、可見範圍、可信度、持續時間與消化條件列為待決產品內容。

## Constraints

- 世界事件的真值只由 Event domain 持有；一般玩家與 actor 只能取得各自已送達消息的 immutable projection。
- News 是獨立訊息。一個事件可產生多則消息；傳聞可沒有對應的真實事件。公開的「確認／澄清」代表已向收件者發布的聲明，不可由隱藏世界真值自動判定。
- 傳播依收件者與 logical tick 決定，同 tick 順序須穩定且可重現。投影不可帶出真實事件、其他收件者、未送達內容或未公開狀態。
- Actor 只解讀已送達消息；任何行動仍經 Goal、Strategy、Risk、OrderIntent 與既有 OrderBook／帳務規則。
- 新玩法模式不得由 raw legacy `Effect` 直接驅動 actor，也不得因隱藏 Frame 改變直接撤銷訂單。
- G-06 玩家辨識與 Attention 維持獨立；新聞系統不得讀取玩家私有曝露、私人成交或真實玩家歸因。
- 新聞送達、玩家可見資訊或角色解讀一旦影響後續決策，新增狀態須納入完整同切面 continuation，或對該場次持續 fail closed。D2.3 不會自動保存新新聞狀態。
- 不為 GDD §14 未定的玩法內容補入硬編數值。

## Decision

1. 以 `WorldEvent` 表示世界中的事件真值；此型別不得直接進入一般公開或 actor observation。
2. 以獨立 `NewsItem` 表示來源提出的公開 claim、來源標籤及公開狀態。News 可由事件產生，也可為沒有真實事件對應的傳聞。
3. 以收件者及 logical tick 管理 delivery。Event domain 對收件者輸出已送達的 immutable message projection，不輸出 pending delivery 或隱藏真值；順序必須可重現。
4. Actor 只消費自己的已送達消息，並由 actor-owned interpretation 導入既有決策鏈。世界事件不直接決定角色方向、委託或市場價格。
5. 新架構先以獨立 domain DTO、delivery contract 及測試 fixture 建立結構接縫。第一個 phase 不註冊遊戲模式、不接實際 market tick、不改 actor decision、OrderBook、persistence 或 UI，也不取代 legacy `Frame`／`Effect`。
6. 真正啟用新消息玩法前，必須切斷 actor 對 raw legacy `Effect` 的直接讀取；公共情報 facade、market fact provider、legacy dashboard 及事件設定／真值入口均須依 capability 與已公開內容投影。只隱藏 UI 元件不算完成隔離。
7. 與 3B.8E.0 共用檔案時，保留匿名公開市場活動 frame、`ActorObservation` 舊 constructors 及 copy semantics；兩條資料契約不互相取代。

## Alternatives 與 Trade-offs

- **把現有 Frame／Effect 直接稱為新聞：不採用。** 它會讓 actor 同步取得按真實事件預設的 Effect，無法表達延遲、錯誤資訊、沒有真事件的傳聞或個別解讀。
- **一次重寫 24 個 scenario 與所有角色：不採用。** 變更面過大，且需要工程代填尚未決定的產品內容。
- **先建立獨立契約，再逐步遷移：採用。** 可保留 legacy 行為並先鎖定消息資訊邊界；代價是第一個 phase 不會改變可玩行為。

## Migration 與 Compatibility

- 既有 24 個 `MarketEventCatalog` 定義保留為 legacy scenario／測試資料，不宣稱其名稱或 Effect 是新消息系統。
- 第一個 phase 只新增獨立契約與定向測試 fixture；fixture 可提供明確的示意 tick、News 與收件者，但不得註冊成產品預設或進入真實市場。
- 後續接入時以 adapter 漸進遷移。新玩法 actor 必須改讀已送達消息，不可同時讀取 raw Effect 作為隱藏捷徑。
- 目前存檔 active frame 未保存原始 Impact maps，而 restore 會依當前 definitions 重建 active frame。事件進行中修改 definition 後，續存可能改變原 active Effect；這是尚未重現的 source-level 風險，正式遷移前需定向裁定，不可假設 active definition 已被完整保存。
- 若 pending delivery、已送達消息或 actor interpretation 影響未來狀態，須新增版本化 continuation／相容性 gate，或維持該場次禁存；不可降寫至缺少新狀態的 schema。

## Rollback

第一個結構 phase 回滾時，移除新增 DTO／delivery contract／測試 fixture，保留既有 legacy 事件及 V1 persistence。若後續已有新版存檔，必須保留原資料並由不支援版本明確拒讀，不得降寫遺失消息狀態。

## Reopen Trigger

- 一般玩家或 actor 可從任一查詢、觀察或設定路徑取得未送達消息或世界事件真值。
- 同 tick 傳播排序無法以 seed 與 logical tick 重現。
- 新聞確認／澄清由隱藏真值自動標定，而不是公開聲明。
- 新模式仍使用 raw legacy Effect 直接改變角色行為或撤單。
- 任何影響決策的新狀態不能完整續存，也沒有可靠的 fail-closed gate。
- 需要在未定產品參數下啟用事件內容、延遲、可信度、範圍、持續時間或消化規則。

## 後續 Phase 限制

- 第一個結構 phase 不得宣稱已完成功能性新聞玩法或 GDD Slice D。
- 實際傳播與 actor reaction phase 需另訂產品值及 Phase Spec，並包含權限投影、raw Effect 隔離、續存策略及 OrderBook 行為驗收。
- G-06 玩家 Attention、Career 跨日及原生 UI 驗收仍是獨立後續工作；原生 UI 依使用者指示留到玩法完成之後。

## 2026-11-05 Architecture Decision Addendum：隔離的 Stateful News Delivery Runtime

### Context 與 Current State Evidence

- `NewsDeliveryContract` 只對固定 delivery plan 做查詢，沒有由單一模擬 owner 推進的 pending／delivered lifecycle；排序鍵為 `(recipient, deliverAtTick, sequence)`，delivery order 為 `(deliveredAtTick, sequence)`，sequence 未保證跨 tick 單調。
- `NewsItem` 只有來源標籤、文字 claim、聲明類型與 authored tick，沒有結構化事件解讀或可信度欄位。
- `StockMarketModel.runSimulationTick()` 在 `advanceMarketEventState()` 後才依序執行市場參與者與角色決策；legacy event frame 會提供 raw `Effect`，並由 `refreshEventOrders()` 因效果變動撤銷相關掛單。
- 角色 observe／決策路徑與模型 tick 共用 lifecycle lock；`GameSessionRuntime` 的研究冊與市場模型分屬 session root 及 model owner。現有 persistence 不涵蓋新新聞狀態或完整跨日 Career。
- G-06 latch 只管玩家匿名痕跡狀態，不能代替新聞狀態自己的 save／load／publish gate。

### Constraints

- 新 runtime 由單一 model owner 持有，僅於 model tick／lifecycle lock 下推進 logical tick；同一 tick 的收件者與投遞順序須確定且可重現。
- Actor／玩家只能讀到各自已送達的 immutable projection；pending delivery 與 world truth 不得由 recipient query 取得。
- 新聞影響決策前，必須切斷新玩法場次對 legacy raw `Effect`、Effect-driven order cancellation、frame/history 真值查詢與 event configuration controls 的捷徑。
- 任何持有事件、投遞或解讀狀態的場次，在完整 continuation 實作前不得 capture、save、root-bound load／restore 或 publish。
- G-06 latch 與新聞 runtime latch 分開保存、分開檢查；一者不得解除另一者。

### Decision

1. 新增 Phase 3B.9D.1「Stateful News Delivery Runtime 隔離接線」：由 `StockMarketModel` 作為唯一 owner，在 model tick lifecycle 中推進新聞 delivery runtime；recipient query 只回傳該 recipient 的已送達消息。
2. D.1 只接受隔離測試 fixture 的 `NewsDeliveryPlan`，不輸入或持有 `WorldEvent` 真值；`WorldEvent` 在本 Phase 仍只是 3B.9D.0 DTO。不得註冊產品預設、連接真實 NPC 決策或宣稱已啟用可玩新聞功能。
3. 隔離場次建立時即 latch 新聞 persistence gate，阻擋 capture、save、root-bound read／load、restore 與 publish；本 Phase 不增加存檔格式，也不修改既有 legacy/restored 場次行為。
4. D.1 只驗證 stateful news delivery、recipient isolation、重複 tick 不重送、穩定排序、fail-closed persistence 及 legacy regression。隔離 fixture 在 scene 建立時先處理 tick 0 到期消息；後續只隨 model tick 推進。先不設定產品可信度、延遲、事件頻率、可見範圍、持續時間或角色 reaction 數值。
5. 後續先由產品採納新聞規則，再分階段接入單一 actor 的 actor-local interpretation → belief／goal → OrderIntent；擴至四種事件與多角色前，須完成 legacy effect／真值出口隔離與正式資訊權限投影。
6. 跨日 Career 和精確續存另立 Phase：其單一快照邊界須同時涵蓋 session root 研究／公開情報、model 事件與 pending／delivered news、actor 狀態、G-06、RNG、日界及帳本；不可將 D.1 latch 或現有日內 snapshot 當成 Career continuation。

### Alternatives 與 Trade-offs

- 直接將 News 接進 production NPC：不採用，因產品可信度／延遲／可見範圍尚未決定，且 legacy Effect 仍會提供隱藏捷徑。
- 先做完整新聞存檔及跨日 Career 再做 runtime：不採用，因會把持久化大範圍與未成形玩法耦合；D.1 先以隔離場次與明確禁存門檻驗證 owner／delivery contract。
- D.1 只留純 DTO：不採用，因 3B.9D.0 已完成此接縫；下一步應驗證模擬生命週期的唯一 owner 與 fail-closed 邊界。
- Trade-off：D.1 仍不是產品可玩功能，但可阻止後續把無狀態查詢接成非確定性、可透視真值或可錯誤存檔的 runtime。

### Migration、Compatibility 與 Rollback

- `NewsDeliveryContract`、現有 DTO 與 legacy `ScenarioEventEngine` 保持相容；隔離 stateful news runtime 只接收 delivery plans，不建立 WorldEvent owner，不改 legacy event definitions 或既有抽 RNG 順序。
- 僅隔離場次啟用新聞 latch；既有 production legacy 場次及 restored-origin 場次維持原狀。沒有新版 continuation 時，禁止解除 latch 或降寫成舊 schema。
- 可回滾 D.1 新增 owner、query seam 與 latch 接線；保留 3B.9D.0 immutable contracts 及既有 V1 persistence。若存在未來新版存檔，須明確拒絕舊版降寫。

### Reopen Trigger

- 同 tick delivery 的穩定排序需要跨 tick monotonic sequence；此時須先擴充 ordering contract／存檔鍵，不能只記最大 sequence cursor。
- actor interpretation 需要 `NewsItem` 結構化主張或可信度，須先定公開 claim schema 及玩家／NPC 可見資料界線。
- 新聞啟用場次仍可透過 legacy Effect、事件設定、frame/history 或公共查詢取得未送達消息／真值。
- 新 runtime 狀態被納入任何 save／load／publish，但 continuation schema 未涵蓋全部同切面狀態。
- 在產品未採納數值時，提案 fixture 被接成正式預設或被拿來宣稱已完成新聞玩法。

## 2026-11-05 Architecture Addendum：正式事件／新聞玩法接線邊界（D.2）

### 狀態

本 addendum 決定 D.2 正式接線的技術邊界。使用者已於 2026-11-05 採納四種事件原型、來源先驗、平衡傳播、Sandbox 限定、獨立 News latch 及首位 actor Kevin。Phase 仍須補齊 production runtime 有界策略、事件輸入入口與 Kevin belief 映射，通過 Planner Ready 後才能實作。

### Context 與 Current State Evidence

- D.1 的 `StatefulNewsDeliveryRuntime` 只接受隔離 fixture 的固定 `NewsDeliveryPlan`；沒有正式 `WorldEvent` owner、產品 recipient binding 或 NPC reaction。
- `StockMarketModel.runSimulationTick()` 仍推進 legacy `ScenarioEventEngine`；多個 actor 直接消費 raw `Effect`，且 `refreshEventOrders()` 會因 Effect 變化撤銷受影響角色掛單。
- `ActorObservationAdapter` 與 `BlackSharkObservationAdapter` 的 delivered 標記來自 legacy Effect，不能代表 News 已送達。
- `FormalTradingQueryFacade`、`PublicMarketFactProvider`、legacy dashboard、事件設定頁與 `setEventParams` 仍有 legacy frame／Effect／設定路徑；隱藏 UI 不足以建立新的資訊邊界。
- `GameMode` 只有 BEGINNER、PRO、SANDBOX，沒有 Career 權限模式；不得從 mode 名稱推定新事件玩法的啟用範圍。
- G-06 的 session latch 與新聞 latch 分離；新聞狀態與 actor interpretation 尚未進入 exact continuation。

### Constraints

- 舊場次與 restored-origin 場次須保留 legacy event 行為及相容性。
- 新事件玩法不得從任何角色或查詢路徑讀取未送達 News、其他收件者內容或 WorldEvent 真值。
- 新政策場次不得讓未遷移 actor 透過 raw Effect 得知隱藏事件狀態，也不得因隱藏 Effect 變化撤單。
- actor 行動只能沿既有 Belief → Goal → Strategy → Risk → OrderIntent → OrderBook 路徑；事件與新聞不能直接決定方向、委託或價格。
- 新聞狀態影響決策後，在 exact continuation 完成前，該場次必須持續 fail closed。
- 除本文件 2026-11-05 產品決策補充外，不替 GDD §14 其他尚未決定的長期事件／Career 產品值補值。

### Decision

1. 場次建立時固定選擇 legacy 或新 Event/News policy；policy 在該場次不可切換。既有與 restored-origin 場次沿用 legacy policy。新 policy 只可在產品規則獲採納且其 Phase 規格 Ready 後，由明確的新場次入口選用。
2. 新 policy 場次全面停止 legacy `ScenarioEventEngine` 對市場的推進、所有 actor 對 raw Effect 的讀取，以及 Effect 驅動的自動撤單。未遷移 actor 仍可依原有非事件訊號決策；不得只為首位遷移 actor 隱藏 Effect。
3. `StockMarketModel` 是正式事件與新聞 runtime 的唯一 owner。事件排程、動態 News enqueue、到期投遞與 recipient observation freeze 必須在 model lifecycle lock 的決策前 barrier 內完成；barrier 關閉後不得靜默補送至已完成的 tick。跨 tick 投遞排序與去重必須保留 tick 及 sequence，不可只用單一最大 sequence cursor。
4. actor／player query 以可信的內部 identity 綁定 recipient，只回傳該 recipient 已送達的 immutable projection。正式查詢、研究資料來源、dashboard、事件歷史與設定入口都必須遵守同一 policy/capability 邊界；舊 `setEventParams` 是 legacy 人工策略設定，不視為已送達 News 或新事件來源。
5. 首個 migrated actor 為 Kevin，只能解讀自己的 delivered News 與其可取得的市場觀察，再沿既有決策鏈行動。G-06 繼續獨立運作；Kevin 不與老王 G-06 共用 OrderIntent 效果。任何將來新聞與 G-06 對同一決策的組合規則都需在 Phase 規格明列。
6. 新 policy 場次在對外可見、接收命令或開始 tick 前建立獨立 sticky news latch。exact continuation 完成前，capture、save、root-bound load／restore 與 publish 全部 fail closed；不得由 G-06 latch 代替。回滾只適用後續新場次，不能解除既有新聞場次的 latch 或降寫舊 schema。

### Alternatives 與 Trade-offs

- 只切斷已遷移 actor 的 raw Effect：不採用，因其他角色仍會把隱藏事件變化轉成可見掛單與成交，破壞新政策場次的資訊邊界。
- 將 legacy Frame／Effect 包成 delivered News：不採用，因它沒有逐收件者傳播，亦無法表達延遲、無對應真事件的傳聞或可信的 recipient query。
- 一次遷移所有 actor、事件原型及 Career continuation：不採用，因範圍過大且會迫使實作者補定未採納的產品值。
- 場次 policy 隔離並先接一名 actor：採用。可維持既有場次相容並建立完整的 actor-local 玩法鏈；代價是未完成所有 actor 前，新 policy 場次的事件行為會比 legacy 場次少。

### Migration、Compatibility 與 Rollback

- legacy policy 保留既有 `ScenarioEventEngine`、Effect、歷史、查詢與設定行為；本 addendum 不遷移或重寫 legacy 定義。
- 新 policy 只套用於新建場次；建立或載入既有／restored 場次不得推導成新 policy。需改變 session root 或 persistence contract 時，先重開 Architecture Decision。
- 新 policy 的新聞 latch 從場次建立起持續有效。回滾時只讓後續新場次回到 legacy policy；已建立的新 policy 場次不得中途切換、解除 latch 或 publish 到舊 root。

### Reopen Trigger

- 任一 raw Effect、hidden frame/history、未送達 News 或任意 recipient 仍可從新 policy 場次的 actor、query、dashboard 或設定入口觀察。
- News 可在決策 barrier 關閉後回填，或排序／去重無法由 seed、tick、sequence 決定。
- 為接入第一位 actor 必須改變交易、撮合、帳務或事件直接設價邊界。
- 任何新狀態被允許 capture/save/load/publish，但未包含在 exact continuation 的一致性邊界內。
- 產品值、場次啟用預設或新聞與 G-06 的決策效果組合需改變。

### 後續 Phase 限制

- Planner 先把上述邊界轉成 Phase Specification；產品規則未採納前，Phase 狀態為 Pending，Implementer 不得啟用正式事件玩法。
- 原生 UI 驗收仍依使用者指示留到玩法實作完成後。

## 2026-11-05 Architecture Addendum：D.2 產品規則採納與剩餘實作契約

### 狀態

使用者已採納 D.2 首片產品選擇：正面正式消息、負面正式消息、市場傳聞、流動性收縮四原型；來源先驗為公司正式公告 0.98、可信媒體／研究機構 0.80、市場傳聞 0.50、個人推測 0.30；平衡節奏為正式確認即時送達、傳聞依序 Kevin／Black Shark／林國雄／玩家／其他公開參與者在 0／4／8／12／16 ticks 送達；效力 48 ticks、前 24 維持、後 24 線性衰減；流動性收縮持續 24 ticks 且最多把新 OrderIntent 數量降至 75%。News 先限 Sandbox，啟用場次採獨立 sticky latch，首位解讀者為 Kevin。數值先驗不得向一般玩家 projection 洩漏。

### 首片實作約束

- 只有全新 Sandbox-origin session 可明確選用 News policy；現有及 restored-origin 場次維持 legacy，mode／tick／restore 不得轉換 policy。News policy 不能在 session 中切換；一般新場次預設仍為 legacy，必須由可信 factory／session creator 明確選用。
- 本產品選擇沒有定義自動事件頻率。首片透過明確 Sandbox typed event command／API 發起事件，不從 legacy `ScenarioEventEngine` 取得 trigger、truth、Effect 或 RNG；自動排程如日後需要，須另定頻率與 distribution。
- production runtime hard limits 固定為每場最多 512 個 event command、512 個 NewsItem、512 個 WorldEvent、64 個授權 recipient、32,768 個 delivery plan／accepted ordering identity、每 recipient 最多 512 筆 delivered history。每個 command 建立一個 NewsItem、零或一個 WorldEvent，對每個 recipient 至多一筆 delivery。所有容量檢查須先完成；容量不足時整筆 event command 原子拒絕，不可留下部分 event／plan／history／去重 identity。已接受 identity 與已送達 history 保留至 session close，不做淘汰；拒絕不會保留 command/news/event identity、不消耗 capacity 或 sequence。
- 新 policy 的事件只由明確 Sandbox typed command 建立，於下一個尚未關閉的 simulation tick barrier 套用；不新增自動頻率／機率，也不從 legacy engine／RNG 取樣。Rumor／independent claim 可以不建立 WorldEvent。Command 必須明確設定 `NewsItem.StatementType`，沒有 archetype-dependent default：`CONFIRMATION`／`CLARIFICATION` 於發布 tick 送達全部授權 recipient；`REPORT` 依採納的 Kevin／Black Shark／林國雄／玩家／其他公開參與者 0／4／8／12／16 tick schedule。Kevin 在兩種 schedule 均於發布 tick 收到；流動性效果仍以其實際 delivered tick 起算。重送同一 session `commandId` 且 canonical payload 相同時回傳既有 acceptance；同 identity 不同 payload 時拒絕。`commandId`、`newsId` 在 session 內唯一；存在的 `eventId` 亦唯一。delivery ordering identity 沿用 `(recipient, deliverAtTick, sequence)`，sequence 由 model owner 單調配置。
- `NewsItem`／event command 必須以 typed source class 和 typed claim polarity 表達解讀材料。WorldEvent truth 不得投影給 Kevin 或一般 player query；rumor 可沒有 WorldEvent，且未驗證的 claim 到期只標示未驗證。
- Kevin 的 actor-local belief 只能從 Kevin 已送達消息建立。News age 以各筆 Kevin delivered tick 計：age 0–23 的 freshness 為 1；age 24–47 為 `(48-age)/24`；age≥48 為 0。`newsConfidence=sourcePrior×freshness`。每 tick 依 `(deliveredAtTick, sequence)` 順序將活躍消息套用至 Kevin 原本的 tactical confidence：同向 `c'=1-(1-c)*(1-newsConfidence)`；反向 `c'=c*(1-newsConfidence)`；neutral 不調整。原 tactical action 為 HOLD 時仍維持 HOLD。方向只取 typed claim polarity，絕不讀取 WorldEvent truth；Goal／Strategy／Risk 仍可忽略或拒絕 action，不能由 News 硬編 BUY／SELL。
- 整數 quantity ceiling 以 `floor(originalQuantity × 3/4)` 表示，不得超過已採納的 75%；若結果為零，略過該 intent 並保留既有 execution/risk boundaries。Kevin 在收到流動性消息的 tick 起進入 24-tick window；重疊或重複警示形成單一 75% ceiling，不疊乘。News 只修改 Kevin 首片中的下一筆合格 intent，既有價格、方向與帳務結果不由新聞直接決定。

### Planner Ready Gate

Phase 規格已列出 production 容量／保留／overflow／idempotency lifecycle、明確 Sandbox command 的 tick barrier、可信 recipient binding、Kevin belief 映射，以及所有 legacy raw Effect／mutable event/query/settings 出口隔離；2026-11-05 通過獨立 Planner Ready review 與 gpt-6.1-terra/max 整 Phase Reviewer Gate（PASS，無未解 P0／P1）。coordinator／recipient P1 已修正。其後 AC3／5／8／11 的 P2 證據已補：Kevin → Goal／Risk → OrderBook trace、confirmation 即時 delivery、report 對全部 recipient 的精確 tick 與前一 tick 未送達、合法 archetype／StatementType matrix、source prior、runtime liquidity 到新 intent 的追蹤，以及 Kevin 既有單未被 News 取消，四個測試類別 23/23 通過；Terra Max evidence-closure re-review PASS，無未解 P0／P1／P2／P3。此結果不代表整體 Slice D 已完成。上述容量是單場技術 hard cap，目的是讓保存至 session close 的冪等與研究歷史保持有界；若要提高或更改淘汰策略，需重新開 ADR／Phase。原生 UI 視覺改版及驗收仍延期。

## 2026-11-05 Architecture Addendum：隔離動態 News 排程與 tick barrier

### 狀態

已決定作為 Phase `3B.9D.1.2` 的 fixture-only 工程契約。此決定不建立 WorldEvent owner，不採納重播／補正等產品語義，也不允許 production enqueue。

### Context 與 Current State Evidence

- `StatefulNewsDeliveryRuntime` 目前只接受 constructor 固定 plans，再依 logical tick 推進；沒有執行中 enqueue seam。
- `NewsDeliveryContract` 的 canonical ordering key 是 `(recipient, deliverAtTick, sequence)`，只拒絕重複 ordering key，未宣告 `newsId` 在收件者或 tick 間唯一。
- `NewsDeliveryPlan` 是 immutable record；其 DTO 契約要求 `deliverAtTick >= authoredTick`。`DeliveredNews` 不保留 `authoredTick`，不能單靠 delivered projection 判斷整筆原始 plan 是否相同。
- D.1 runtime 允許單調 tick 跳步；預先排程消息的 `deliveredAtTick` 表示 plan 到期 tick，不等於跳過的每個 tick 都曾執行 actor observation。

### Constraints

- 保留 D.1 固定 plan、tick 0 bootstrap、跨 tick 單調跳步、delivery ordering 及 immutable recipient projection。
- exact retry 不可重新投遞；衝突、時間倒退或跨 barrier 操作失敗時不得改變 queue、history、barrier 或 tick 狀態。
- 新 plan 必須依可信的 scheduler logical tick 排定，不能將已過時間倒灌成更早 delivery。
- 仍只供 package-private 隔離 fixture 使用；不增加 production、actor 或玩家入口。
- 不為此 fixture 決定 production 容量、retention、overflow 或相同新聞跨 key 的遊戲含義。

### Decision

1. 增加 package-private `enqueue(plan, schedulerTick)`；同一 runtime lock 內完成驗證與狀態變更。先要求 plan 非 null、scheduler tick 非負，再依 `(recipient, deliverAtTick, sequence)` 查詢 accepted-plan 索引。
2. 已知 ordering key 且完整 `NewsDeliveryPlan` record 相等時，回報已存在且不改變任何狀態，包括 barrier 關閉或已送達後的 retry。已知 ordering key 但任何欄位不同（包含 `NewsItem.authoredTick`）時拒絕且不改變狀態。
3. 新 ordering key 必須滿足 `schedulerTick > lastAdvancedTick` 與 `deliverAtTick >= schedulerTick`；既有 `deliverAtTick >= authoredTick` DTO 檢查保留。本 transport 不增加 `authoredTick <= schedulerTick` 限制，因 fixture 可預排未來 authored tick。
4. 第一筆成功的新鍵 enqueue 開啟 `openSchedulerTick`。直到該 barrier 關閉，其他新鍵只能使用相同 scheduler tick；只能以 `advanceTo(openSchedulerTick)` 關閉，不得越過 open tick。重複 `advanceTo(lastAdvancedTick)` 仍為既有 no-op。沒有動態 barrier 時，`advanceTo(T)` 保留 D.1 的任意單調跳步語義。
5. 每個已接受 ordering key 保留完整 plan 供冪等比較；pending plans 依 `(deliverAtTick, sequence, recipient.value)` 投遞，recipient 字串使用固定 `String.compareTo` 排序。不能只保留最大 sequence，也不能在宣稱支援全場次 retry 時先刪除 accepted-plan identity。
6. 同一 recipient／`newsId` 但不同 ordering key，沿用現有 contract 視為不同傳輸紀錄；是否是重播、改期、補正或新的認知證據留待產品與 actor interpretation Phase 決定。
7. 此 Phase 不設定容量或保留規則。正式接線前，production runtime 必須另定容量、retention、overflow 失敗行為及冪等索引生命週期；不得沿用本 fixture 的無界索引作產品方案。

### Alternatives 與 Trade-offs

- 只以 `newsId` 去重：不採用，因現行 contract 允許同一消息以不同 recipient／tick／sequence 傳輸；這會擅自決定重播語義。
- 只以 delivered DTO 比對 retry：不採用，因 DTO 遺失 `authoredTick` 等原始 plan 欄位，可能把衝突誤認成 exact retry。
- 新鍵只檢查 `deliverAtTick > lastAdvancedTick`：不採用；scheduler tick 可能已比 last advanced 更晚，仍會收下過期排程。採用 `schedulerTick` 加單一 open-tick barrier，明確拒絕回填。
- 限制所有 `advanceTo` 不可跳 tick：不採用；會改變 D.1 已驗證的 fixture 語義。本決策只在有動態 enqueue barrier 時要求精確關閉該 scheduler tick。
- Trade-off：完整 plan 索引在 fixture 中隨輸入成長；production 容量與 retention 留待有實際產品資料需求時定義。

### Migration、Compatibility 與 Rollback

- 原 constructor 繼續透過 `NewsDeliveryContract` 驗證整批 plans；constructor 固定 plan 不建立 dynamic barrier，model fixture 仍可於回傳前投遞 tick 0。
- D.1 的固定 plans、跨 tick sequence 回退排序、recipient 隔離、單調跳步和 persistence latch 不變；此 Phase 不修改 `StockMarketModel` wiring 或任何 persistence/schema。
- 回滾只移除 enqueue、accepted-plan index 與 open barrier，回到 D.1 固定 plans runtime；保留 3B.9D.0 contracts 與原 D.1 behavior。

### Reopen Trigger

- 要以 `recipient + newsId` 去重、允許對 closed tick 回填、重寫 D.1 跳步／delivery timestamp 語義，或改變不同 ordering key 的相同消息含義。
- production 接線需要有界 capacity、history retention、overflow 行為或 accepted identity 壓縮。
- enqueue state 進入 actor decision、player projection 或 persistence／continuation。

### 後續 Phase 限制

- `3B.9D.1.2` 只實作隔離 runtime 和定向測試；正式 model owner 仍須在可信 lifecycle tick 提供 schedulerTick，且逐 tick 關閉完整 actor decision barrier。
- D.2 產品選擇、Phase Ready review 與 Engineering Reviewer Gate 已完成；AC3／5／8／11 證據閉合 re-review PASS，四個定向測試類別 23/23 通過，無未解 P0／P1／P2／P3。此結果不解除 G-09 整體 Gap，也不開放 News exact continuation 或 Career。

## 2026-11-05 Architecture Addendum：D.3 Black Shark News Belief 時效

### 狀態

`ACCEPTED_FOR_PHASE_3B_9D_3`。本決策處理 Terra Max Review 發現的 News retention 與延遲 Evidence 缺陷；Phase 仍須完成定向測試與 Terra Max re-review 才能 Done。

### Context 與 Current State Evidence

- `ActorBeliefEngine` 由 Black Shark 與 Lao Wang 共用，並保存 `lastUpdateTick`。舊 `updateAtMostOnce` 每 tick 以 `tick - lastEvidenceTick` 對已衰減的 score 再次套用完整 retention 年齡；Black Shark 的一次性 `PUBLIC_NEWS` score 因此在 stale=16 前可能跌破 `unknownFloor`。
- Black Shark News observation 讀取 cumulative delivered history。`Evidence.observedTick` 保留 delivery tick，但舊 `apply` 將 `lastEvidenceTick`、contradiction time 與 contributor time 設為處理 tick；延遲的舊消息可能被刷新成新 Evidence。
- `LIQUIDITY_ACCEPTANCE` 由 News 與一般市場觀察共用。目前引擎只保存一個聚合 score 及最後 Evidence 類別，沒有逐則 News 的獨立 score／到期狀態。
- News Sandbox 的 persistence latch 仍封鎖 capture／save／load／restore／publish；既有 continuation 已含 `lastUpdateTick`，本決策不增加持久化狀態。

### Constraints

- 保留共用 engine 舊公開方法對既有 caller、Lao Wang、Black Shark legacy mode 及同版本 continuation 的行為。
- 修正只供 D.3 新 News Sandbox 的 Black Shark actor-local observation path 選用；不改 OrderBook、帳務、News delivery、actor state ownership、鎖序或 persistence contract。
- 對外 Evidence 的 delivery timestamp、strength、freshness、source prior、provenance 與既定 News tuple mapping 保持不變。

### Decision

1. 保留 `updateAtMostOnce(tick, evidence)` 舊路徑語義，新增名稱明確的 News-aware update entry point；D.3 Black Shark runtime 每 tick 合併一般與 News Evidence 後只呼叫一次該入口。News-aware 選擇不寫入 engine continuation 狀態。
2. 在 News-aware entry point 中，若 belief 的最後 Evidence 類別為 `PUBLIC_NEWS`，score 的 retention 指數使用 `tick - previousUpdateTick`；其他類別沿用舊衰減計算。`stale` 與 `retire` 始終以 `tick - lastEvidenceTick` 絕對年齡判定，retire 時 score 歸零。相同 tick 的重複呼叫不再衰減。
3. 年齡小於 stale 門檻 16 的延遲 News，仍使用既有 gain、category weight、delta cap 與 score cap；先算出既有 delta，再乘 `0.975^age`。Evidence 的 `observedTick`、first/last evidence、contradiction 與 contributor 時間都保留消息 delivery tick；較舊 News 不得覆寫較新的 Evidence 時間或類別。
4. 首次處理年齡達 16 的 News 不進入 Belief score 或 Goal。News ID 在該 tick 的 News-aware engine update 成功後提交為已處理；忽略／過期消息也不會被 cumulative history 重複消費。若 update 失敗，不提交 ID。
5. 保留既有 aggregate 與 hysteresis。若 News 與一般 Evidence 混合到 `LIQUIDITY_ACCEPTANCE`，整個 aggregate 仍依最後 Evidence 類別衰減；本 Phase 不承諾逐則 News 獨立到期或歷史回放等價。

### Alternatives 與 Trade-offs

- 全面改正所有 Evidence category 的衰減：拒絕，會改變 Lao Wang、舊場次與可能的 continuation 行為。
- 所有延遲 News 一律丟棄：拒絕，會不必要地丟棄仍未 stale 的消息。
- 為每則 News 保存獨立 contribution／到期時間：拒絕，這需要新的 state model、continuation 與另一個 Architecture Gate。
- 選定方案同時保留 legacy 與 News-aware 時效入口；舊非 News 三角年齡衰減列為既有 follow-up。

### Migration、Compatibility、Rollback 與 Reopen Trigger

- 不遷移 V1／V2，不改 schema／continuation version；News latch 與 G-06 latch 維持原狀。此決策不宣稱跨 binary 歷史重播等價。
- Rollback 僅從未來 News Sandbox 移除 Black Shark News adapter／News-aware 接線；既有 News session 結束並重建，保留 D.2 delivery、Kevin 行為與 persistence latch。
- 若要改變非 News legacy 衰減、逐則 News retention、混合 Evidence 獨立到期、歷史 replay、processed ID persistence、snapshot schema，或需要改變 actor ownership／contract，必須重開 Architecture Gate。

### D.3 實作與驗收限制

- 最小測試比較 News initial score `.24` 經七個 logical tick 後約為 `.201022`；覆蓋 duplicate tick、跳 tick、age 16 stale、age 64 retire、延遲 News age `<16` 的 delta discount、age `>=16` 的 fail-closed 與同鍵流動性 aggregate。
- 以同 seed、同一固定 Black Shark 可見輸入，比較 REPORT publish+4 前、送達 tick 與之後的 Belief、Goal trace、Risk evaluation、proposal／intent、OrderBook 路徑及重複 run trace。Kevin 可以先依自身已送達 News 產生公開市場影響；不得把完整世界在送達前完全相同當驗收條件。
- Risk assessment 必須在既有 Goal-aware path 繼續執行並納入 trace；除非既有 Risk input 因 Goal／proposal 改變，不要求其每個數值都不同。News-induced 的決策差異由 Belief／Goal 與 proposal／intent 比較證明。
