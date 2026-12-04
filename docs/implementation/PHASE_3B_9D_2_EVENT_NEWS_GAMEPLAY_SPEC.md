# Phase 3B.9D.2：正式事件／新聞單一角色可玩切片

## 狀態

**IMPLEMENTED_REVIEWED_PASS（2026-11-05）。** 原 Terra Max Engineering Gate 通過後，AC3／5／8／11 的 P2 證據已補齊；四個定向測試類別共 23/23 通過，Terra Max 證據閉合 re-review PASS，無未解 P0／P1／P2／P3。這不代表整個 Slice D／G-09 完成；Career、其他 NPC、exact continuation 仍未完成，原生 UI 依使用者指示 Deferred。

## Phase ID

`3B.9D.2_EVENT_NEWS_SINGLE_ACTOR_SLICE`

## Goal

在明確選用新政策的新場次中，走通「事件真值或獨立 claim → logical-tick News 排程與投遞 → 綁定收件者取得已送達消息 → 一名 NPC 解讀 → 既有 Belief／Goal／Strategy／Risk／OrderIntent → OrderBook 實際委託、成交或未成交 → 玩家只查到自己已送達的公開消息」。不得硬編固定方向、成交或獲利結果。本 Phase 不宣稱完成整個 Slice D 或 Slice E。

## Architecture Decision Reference

- `docs/architecture/adr-event-news-separation.md` 原 ADR 與 2026-11-05 D.1 addendum。
- 同文件「2026-11-05 Architecture Addendum：正式事件／新聞玩法接線邊界（D.2）」：場次 policy 固定、全體 legacy Effect 隔離、model 唯一 owner、可信 recipient projection、獨立 news latch。
- `docs/implementation/PHASE_3B_9D_0_EVENT_NEWS_DELIVERY_CONTRACT_SPEC.md` 與 `PHASE_3B_9D_1_STATEFUL_NEWS_RUNTIME_SPEC.md`。
- GDD 09 §9、§12 Slice D、§13、§14；Gap G-09、G-10、G-16。

## Dependencies

- 3B.9D.0 immutable WorldEvent／News delivery contract：已完成。
- 3B.9D.1 隔離 Stateful News runtime 及獨立 persistence latch：已完成並通過 Reviewer；僅 fixture，沒有正式事件、查詢或 NPC reaction。
- 3B.9D.1.2 動態 enqueue／tick barrier：已完成並通過 Reviewer；僅 fixture，production 必須共用其 barrier 不變量。
- G-06 3B.8E.1：已接入老王匿名痕跡／OrderIntent 與獨立存檔閘門；D.2 不得借用或解除 G-06 latch。
- 2026-11-05 D2 產品規則：已採納並記錄於 GDD 09 與 D.2 ADR addendum。

## 已採納產品規則

- 四原型：正面正式基本面消息、負面正式基本面消息、市場傳聞、流動性收縮。
- 正／負正式基本面 command 分別要求 BULLISH／BEARISH claim polarity、`CONFIRMATION` 與一個 WorldEvent；流動性收縮要求 NEUTRAL polarity 與一個 WorldEvent；市場傳聞使用 `REPORT`，可關聯一個 WorldEvent，也可作無真事件的獨立 claim。
- 合法 archetype／StatementType tuple 固定為：正面基本面＋`CONFIRMATION`、負面基本面＋`CONFIRMATION`、市場傳聞＋`REPORT`、流動性收縮＋`CONFIRMATION`／`CLARIFICATION`／`REPORT`。其餘 tuple 在接受命令前拒絕且不保留 identity；不因本 Phase 測試擴大規則。
- 來源先驗：公司正式公告 0.98、可信媒體／研究機構 0.80、市場傳聞 0.50、個人推測 0.30。此數值是 NPC 內部輸入，不能出現在一般玩家 projection。
- 正式確認消息在發布 tick 即時送達全部授權 recipient。傳聞依發布後 0／4／8／12／16 ticks 依序送達 Kevin／Black Shark／林國雄／玩家／其他公開參與者。
- 每個 typed command 必須明確帶入 `NewsItem.StatementType`，不推定預設：`CONFIRMATION`／`CLARIFICATION` 在發布 tick 送達全部授權 recipient；`REPORT` 使用上列平衡傳聞時序。delivery timing 隨 statement type 決定，不因四原型名稱另猜。
- News interpretation 有效 48 ticks，前 24 ticks 保持全強度，後 24 ticks 線性降至零。每名收件者從自己的 delivered tick 開始計時；到期只停止即時 interpretation，不刪除 WorldEvent 或 News history。
- 流動性收縮持續 24 ticks，第一切片只作用於 Kevin 後續新 intent 的 quantity 上限，不取消舊委託、不設定價格、不保證成交；24 ticks 從 Kevin 實際收到該 News 的 delivered tick 起算。此規則不新增傳播模式：confirmed／clarification 仍於發布 tick 送達全體，report／rumor 仍走平衡時序，且 Kevin 均在 offset 0 收到。重疊／重複流動性警示只形成一個 75% ceiling，不可重複相乘。
- News 先限 Sandbox；新場次明確選用 News policy 才啟用，legacy 是所有場次預設。exact continuation 完成前，News session 使用獨立 latch 禁止 capture/save/read/load/restore/publish。首位反應 actor 為 Kevin。

## In Scope（Planner Ready 後）

1. 建場時固定選擇 legacy 或新 Event/News policy；只允許全新場次使用新 policy。既有與 restored-origin 場次不得由 mode、tick 或重新初始化推導為新 policy。
2. `StockMarketModel` 唯一持有正式 WorldEvent／News runtime；在 lifecycle lock 的決策前 barrier 完成事件排程、News enqueue／去重、到期投遞與收件者 observation freeze。Barrier 關閉後不得回填至已結束 tick。
3. 新 policy 全面隔離所有 actor 對 legacy raw `Effect` 的讀取、Effect 驅動撤單，以及 legacy frame／history／query／dashboard／設定入口的隱藏真值。未遷移 actor 可走非事件決策。舊 `setEventParams` 是 legacy 人工策略設定，不得當成已送達 News。
4. 以可信內部 actor／player identity 綁定 recipient；query 僅回傳該收件者已送達的 immutable projection。Sandbox 真值檢視與一般公開 projection 必須分型隔離。
5. 首位 actor 固定為 Kevin。以四種已採納原型、typed source class／claim polarity 建立 News；Kevin 只由自己已送達的 claim 形成 actor-local interpretation，方向不能取自 WorldEvent truth，並沿既有 Goal／Strategy／Risk／OrderIntent／OrderBook 路徑決策。
6. 新 policy 場次在公開、接 command 或開始 tick 前建立獨立 sticky news latch；如採 exact continuation，須先重開 Phase 並將完整一致性快照納入範圍。新聞狀態不可由 G-06 latch 代表。
7. 新政策只能由明確的全新 Sandbox session factory 選用；一般新場次預設 legacy。policy 固定綁在場次；新政策場次在場期間維持 Sandbox，mode-switch command 改為非 Sandbox 時拒絕。新政策場次不自動排程事件，typed Sandbox command 於下一個開啟中的 simulation tick 原子受理／拒絕；已關閉 barrier 不可回填。每個 command 必須明確帶入 StatementType：`CONFIRMATION`／`CLARIFICATION` 對全部授權 recipient 使用發布 tick，`REPORT` 使用採納的 0／4／8／12／16 balanced schedule；不按 archetype 自動推定。
8. Runtime hard limits：每場最多 512 個 event command、512 個 NewsItem、512 個 WorldEvent、64 個授權 recipient、32,768 個 delivery plan／accepted ordering identity、每 recipient 最多 512 筆 delivered history。超限時整筆 command 在寫入 event、plan、history 或去重索引前拒絕；不淘汰已接受 identity 或已送達歷史。場次內一個 command 建立一個 NewsItem、至多一個 WorldEvent（只有市場傳聞可為零），對同 recipient 至多一筆 delivery。`commandId`、`newsId` 必須在 session 內唯一；存在的 `eventId` 亦唯一。
9. Kevin source prior 依已採納表值；News age 以 Kevin 的 delivered tick 計，0–23 ticks freshness=1、24–47 ticks freshness=(48-age)/24、age≥48 為 0；confidence=source prior×freshness。解讀方向只取 typed claim polarity。活躍消息按 delivery tick／sequence 依序調整 Kevin 既有 directional tactic 的 confidence：同向依 `1-(1-baseConfidence)*(1-newsConfidence)` 合成，反向依 `baseConfidence*(1-newsConfidence)` 抑制，neutral 不調整；原 tactic 為 HOLD 時仍是 HOLD。Goal／Risk 可照常拒絕執行，不因 News 直接指定 BUY／SELL。
10. 流動性收縮的 24-tick window 從 Kevin 實際收到對應 News 的 tick 起算，只調整後續新 OrderIntent quantity 為 `floor(originalQuantity×3/4)`；結果為 0 時略過該 intent。重疊／重複警示只形成單一 ceiling、不疊乘。既有委託不因此取消。News effect 到期只停止即時解讀，不刪除 WorldEvent 或已送達 history。

## Out of Scope

- 原生 UI 實作及驗收；依使用者指示留到玩法完成後。
- Black Shark、林國雄或其他 NPC 的 News reaction；Career、跨日或 exact continuation。
- 存檔 schema 降寫或未經重新 Architecture Decision 的 persistence contract 變更。
- 把 G-06 Attention 與新聞解讀合併，或新增玩家自動下單。
- 自動事件頻率／機率、新聞 exact continuation、未採納的長期 Career／Slice E 產品規則。

## Affected Modules／Files／Contracts

- `model/StockMarketModel.java`：tick/lifecycle、legacy engine、getEventEffect、refreshEventOrders 與 session policy。
- Legacy raw Effect consumers：`InstitutionalTraderAI`、`NoiseTraderAI`、`MarketBehavior`、`MainForceStrategyWithOrderBook` 及 `StockMarketModel` 內部呼叫點。
- `controller/StockMarketController.java`、`view/MainView.java`、舊事件設定入口及 `StockMarketModel.setEventParams`。
- `application/formal/FormalTradingQueryFacade.java`、`application/intelligence/PublicMarketFactProvider.java`、legacy dashboard 與既有 event-history projections。
- `model/agent/ActorObservationAdapter.java`、`BlackSharkObservationAdapter.java`：現有 delivered 標記來自 Effect，不可冒充 News delivery。
- `model/game/news/` 下的 `WorldEvent`、`NewsItem`、`NewsDeliveryPlan`、`DeliveredNews`、`NewsDeliveryContract`、`NewsRecipientId`；`model/StatefulNewsDeliveryRuntime.java` 的 production enqueue／barrier 邊界。
- `persistence/capture/GameSessionSnapshotService`、`persistence/service/GameSessionPersistenceService`、`persistence/restore/GameSessionSnapshotRestoreService`、`persistence/session/GameSessionRuntime`：獨立 news latch 接線。
- 既有 `OrderBook`、`AccountLedger`、交易命令與撮合契約維持不變。

## Acceptance Criteria

1. 新 policy 建場選擇不可在場次中途切換；舊／restored 場次保留 legacy event 與 RNG 行為。
2. 新 policy 下沒有 actor 讀到 raw legacy Effect、沒有 Effect 變化直接撤單，legacy 查詢／設定亦不能洩漏世界真值、pending 或未送達 News。
3. 事件→enqueue→delivery→recipient snapshot→actor decision 依 logical tick／sequence 可重現；重複 enqueue 不重送，closed barrier 不補送。
4. recipient 綁定由可信 identity 建立；玩家與 NPC 只能讀自己的已送達 projection，且不可用任意 recipient 參數越權查詢。
5. Kevin 只能由自己已送達的 typed claim 形成有界 interpretation；source prior／freshness 的 confidence 映射、反向 evidence 抑制、HOLD 保持 HOLD 均可由定向測試證明，WorldEvent truth 不參與方向生成。
6. 新聞場次的 capture、save、root-bound read／load／restore、publish 在 repository I/O 或 root mutation 前被獨立 latch 拒絕；G-06 狀態或 mode 切換不能解除。若選 exact continuation，則以完整狀態證據取代此 gate。
7. 新 policy 不直接設定 Stock 價格、強迫成交、改帳務或替 actor 下單；價格只由既有 OrderBook 成交更新。
8. 四種原型與 `CONFIRMATION`／`CLARIFICATION`／`REPORT` 三種 StatementType delivery timing 均可在 deterministic test 中建立；命令只可從明確 News Sandbox session 受理，legacy／restored session 及 Career／BEGINNER／PRO 均拒絕；News session 的 mode-switch 不能將場次改成 BEGINNER／PRO。
9. 先檢查 commandId：重送相同 ID 且 canonical payload 相同時回傳原 acceptance、不消耗容量；相同 ID 不同 payload 時拒絕。新 ID 的 command 預先計算全部 optional WorldEvent、News、delivery、recipient／history／ordering identity 成本再一次提交；任何 hard limit 或唯一性檢查失敗時沒有部分 state／identity mutation，且不消耗 delivery sequence。只有市場傳聞可沒有 WorldEvent；所有接受的 identity 保留至 session close。
10. News latch 場次不能透過現有或新增的 legacy Effect、mutable `ScenarioEventEngine`、event history、settings、dashboard 或 general query 觀察 WorldEvent truth／未送達消息；玩家 projection 僅顯示自己已送達的內容且不暴露 numeric source prior。
11. 流動性限制從 Kevin 的實際 delivered tick 起套用 24 ticks，只影響後續新 intent 並符合 floor/zero 規則；confirmed 與採納的 balanced rumor schedule 中 Kevin 都於 offset 0 收到；多個有效警示只套用一次 75% ceiling；不取消既有單、不改價格或帳務。

## Test Strategy 與 Expected Evidence

- 固定 seed 的 model-level vertical test 以同 tick 對照追蹤 Kevin 的 News claim confidence、Goal／Risk proposal 與 OrderBook 接受委託；四原型／StatementType 矩陣及所有 recipient 的精確傳播 tick 由 production runtime 定向測試覆蓋。結果不硬編成交。
- 定向驗證 legacy policy 的事件／RNG／actor 相容，並覆蓋新 policy 所有 raw Effect 消費點及 Effect-driven cancel。
- 查詢與設定邊界定向測試：`FormalTradingQueryFacade`、`PublicMarketFactProvider`、dashboard／event settings capability projection。
- 使用 repository spy／session generation assertions 證明 save／read／load／publish gate 在 I/O 與 root state 變更前拒絕，且與 G-06 latch 分離。
- 重用／補充 `StatefulNewsDeliveryRuntimeTest`、`StockMarketModelNewsLifecycleTest`、`NewsDeliveryContractTest`、`MarketEventEngineTest`、`FormalTradingQueryFacadeTest`、`MarketEventSettingsPanelTest`。
- 只跑受影響定向 Maven 測試、`mvn -q -DskipTests compile` 與 `git diff --check`；不跑完整 suite、長時間 soak 或 UI/native 驗收。完成後需獨立 Reviewer Gate。
- Expected evidence：逐條 AC 結果、actor observation／intent trace、persistence I/O spy 結果、legacy regression 證據及精確 diff 範圍。

## Risks

- raw Effect 消費分散；漏一處仍可能讓未遷移 actor 從隱藏事件獲得行為訊號。
- `NewsRecipientId` 只是識別資料，不是授權；可信 identity binding 必須留在內部 boundary。
- `MainView` 目前可取得可變 `ScenarioEventEngine`；只隱藏 UI 不構成隔離。
- enqueue 若可在 barrier 後回填，recipient／actor 會看到不同 tick 快照；command 必須在 model lifecycle boundary 序列化並於下一開啟 tick 原子套用。
- Kevin Goal-aware 路徑目前可由 migration flag 關閉；News policy 必須固定啟用此 actor path 並完全隔離 legacy raw Effect。Kevin 不使用老王 G-06 OrderIntent effect，故本 Phase 沒有 News／G-06 合併步驟。
- 新 policy 禁存期間無法從同一 root 載入其他場次；這是 latch 的可用性代價。若使用者不接受，須將 exact continuation 立為先決 Phase。
- 舊存檔可能依目前 event definition 重建 active Effect；新 policy 不得沿用該隱含續存語義。

## Rollback

回滾只對未來新場次停用新 policy。已建立的新 policy 場次不得切回 legacy、解除 news latch 或 publish 到舊 root。移除新 Event/News production owner、query、actor hooks 與 policy 接線，保留 3B.9D.0 contract 及 D.1 fixtures／tests；不改寫既有 legacy 定義或存檔。

## Ready Review Stop Gates

- Planner 發現上述信念合成公式、固定 capacity 或 session command lifecycle 與既有 D.1.2 barrier、GDD 或 call path 衝突時，維持 Pending 並指出所需 ADR／產品決策；Implementer 不自行換值。
- source prior 只作內部 confidence input；不要將其數值加入 `DeliveredNews`、玩家 projection、公開 query 或 log。
- D.1 fixture 的 unbounded collections 不可直接升格 production；有限容量下的批次原子 enqueue 必須先於 runtime 對外發布。
- 本 Phase 產品問題已採納；目前沒有待問使用者的產品選項。

## Planner Ready Review

- 2026-11-05：獨立 Planner review **PASS／READY**。已確認 optional WorldEvent、command capacity／idempotency、三種 StatementType delivery timing、Kevin belief/confidence path、non-stacking 75% liquidity ceiling 與 D1.2 scheduler barrier 一致；沒有未解 architecture／product blocker。

## Implementation Evidence（2026-11-05；Engineering Gate PASS）

- 新增明確的 `createNewsSandboxSession`；僅 Sandbox 可選用，ordinary production 與 restore factory 維持 legacy policy。News session 不建立 `ScenarioEventEngine`／event RNG，`getEventEffect` 回傳 none，event advance 不撤單，legacy event settings 不生效。
- `ProductionNewsRuntime` 以固定授權 recipients 建立 typed command；驗證四原型欄位、command／news／event identity、容量、sequence 與完整 delivery batch 後才提交。保留 accepted identity 與 delivered history；重送相同 command payload 回傳原 acceptance。
- News runtime 在 model tick 決策前 barrier 推進；`CONFIRMATION`／`CLARIFICATION` 全員即時，`REPORT` 按採納的 0／4／8／12／16 ticks 傳播。玩家 query 固定為 player recipient，Sandbox truth 另由明確 Sandbox-only API 提供。
- Kevin 的 News observation 由 model 依 actor.kevin 已送達 history 建立不可偽造的 `KevinNewsObservation`；一般呼叫端無法透過 News session coordinator accessor 取得可變 coordinator。既有 directional confidence 套用來源先驗／freshness 與同向、反向公式；HOLD 不變；liquidity warning 只對後續新 intent 套一次 `floor(quantity×3/4)`。
- News sticky latch 仍獨立於 G-06，封鎖 snapshot／save／root persistence read-load／restore／publish；沒有新增 save schema 或 exact continuation。
- 原證據：定向測試 18/18、compile 成功；原 Terra Max Reviewer Gate **PASS，無未解 P0／P1**，前次 mutable Kevin coordinator／任意 observation 注入 P1 已以 News observation capability 及 News session coordinator 隔離修正。
- P2 closure 驗證：`ProductionNewsRuntimeTest`、`KevinNewsInterpretationTest`、`StockMarketModelNewsLifecycleTest`、`StatefulNewsDeliveryRuntimeTest` **23/23** 通過，涵蓋固定 seed Kevin rumor claim confidence 對照 → Goal／Risk → 被接受 OrderBook order；同一 trace 帶入 liquidity warning 並確認新委託數量 ceiling；Kevin 的既有委託保持掛單或由正常撮合成交，未被新聞取消。合法 archetype／StatementType 矩陣、confirmation／clarification 發布 tick 即時送達、report 對 Kevin／Black Shark／林國雄／玩家／其他參與者精確於發布後 0／4／8／12／16 ticks 送達、各預定 tick 前尚未送達、非法 tuple 拒絕且不保留 identity、四種來源先驗均有定向測試。
- Terra Max re-review：**PASS，無未解 P0／P1／P2／P3**。本輪未跑完整 Maven suite、長跑或 native UI；`git diff --check` 與相關未追蹤檔案空白檢查通過。

### AC 結果

| AC | 結果 | 證據／限制 |
|---|---|---|
| AC1 | PASS | News policy 固定於新 Sandbox factory；舊與 restored 場次保留 legacy 路徑。 |
| AC2 | PASS（源碼審查） | News policy 不建立 legacy event engine；Effect、撤單、查詢與設定出口已隔離。 |
| AC3 | PASS | 固定 seed model-level trace 對照同 tick baseline，確認 Kevin 的 source confidence 因 News claim 提升，並追蹤至 Goal／Risk proposal 與實際 OrderBook 接受委託；不硬編成交。News delivery tick 由 AC8 的 runtime matrix 驗證。 |
| AC4 | PASS | 玩家 query 綁定 player recipient；Kevin observation 由 model package 建立並檢查 actor／送達 tick。 |
| AC5 | PASS | 同向、反向、HOLD、freshness 到期與四種採納 source prior 有測試；model-level trace 追蹤消息進入 Goal／Risk 路徑。 |
| AC6 | PASS | News sticky latch 在 capture／root persistence 路徑拒絕；獨立於 G-06。 |
| AC7 | PASS（源碼審查） | News 不直接改價、造成交或改帳務；委託仍走既有路徑。 |
| AC8 | PASS | deterministic test 覆蓋全部合法 archetype／StatementType tuples、非法 tuple 拒絕、confirmation／clarification 發布 tick 即時送達、report 對各固定收件者的精確 delivery tick 及之前不送達，以及 Sandbox-only command 邊界。 |
| AC9 | PASS | 同 ID 冪等與衝突、身份／容量預檢及拒絕不消耗序號有定向證據。 |
| AC10 | PASS（源碼審查） | 一般 query／projection 不提供 WorldEvent truth 或未送達 News；Sandbox truth 為獨立入口。 |
| AC11 | PASS | 真實 runtime delivery 進入 Kevin 當 tick 的新 intent，檢查 24-tick／floor／zero／non-stacking；OrderBook 確認新單尺寸，Kevin 的既有單保持 open 或正常成交且未被新聞取消。 |

### P2 Closure Evidence（Terra Max re-review PASS）

1. Kevin vertical trace、合法 archetype／StatementType matrix 與來源先驗測試已實作並通過 23/23 定向測試；Terra Max 對證據閉合的獨立 re-review PASS，無 findings。
2. G-09 仍保持部分完成，因其他角色、Career 與 exact continuation 屬後續玩法範圍；原生 UI 仍排在玩法完成之後。

## Implementer Boundary

在本 Phase 通過 Planner Ready review 前，**不得修改 production policy、legacy Effect 接線、NPC 行為、query、設定入口或 persistence gate**。Ready 後只能實作上述 Sandbox 單一 actor／四原型 slice；若必須新增原生 UI、跨多角色遷移、改 schema、實作 exact continuation、改 OrderBook／AccountLedger contract 或擴成完整 Slice D/E，先交回 Architect／Planner 重開決策，不得擴大 scope。
