# Phase 3B.9D.3：Black Shark 第二位新聞反應者

## 狀態

**DONE — IMPLEMENTATION AND TERRAMAX REVIEW PASS（2026-11-06）。** 使用者已採納四項產品決策：新 News Sandbox 從首 tick 啟用 Goal-aware；News 只作 Goal corroboration；每則已送達 News 只形成一次 Evidence 並沿用 Black Shark 既有時效；不為 Black Shark 加 75% 數量上限。初次 Terra Max Review 的 2 項 P1 與 1 項 P2 已按 D.3 Architecture Addendum 修正；8 個定向測試類別 37/37 通過；Terra Max 對整個 rework 範圍複審 **PASS，無 findings**。

## Phase ID

`3B.9D.3_BLACK_SHARK_NEWS_REACTION`

## Goal

在明確選用 News policy 的全新 Sandbox 場次，從第一個 tick 起讓 Black Shark 只根據綁定自身、已送達的 typed News 形成 actor-local Belief，並讓 News 只作既有非 News primary evidence 的 Goal corroboration，經既有 Goal／Risk／OrderIntent／OrderBook 路徑影響行動。不得讀取 pending News、其他收件者消息、自由文字 claim 或 WorldEvent 真值；不得硬編固定成交、價格或獲利結果。

## Architecture Decision Reference

- [Event／News 分離 ADR](../architecture/adr-event-news-separation.md)，包含 D.2 正式接線邊界、D.1.2 tick barrier 與 D.3 News Belief 時效 addendum。
- [Phase 3B.9D.2 Spec](PHASE_3B_9D_2_EVENT_NEWS_GAMEPLAY_SPEC.md)：News policy、四原型、source prior、recipient schedule、獨立 persistence latch。
- 現有 Black Shark Belief／Goal 路徑：`BlackSharkRuntime`、`BlackSharkBeliefRuntime`、`BlackSharkBeliefExtractor`、`BlackSharkBeliefGoalInterpreter`。

本 Phase 使用 Black Shark 專屬、由 model 建立的 delivered-News observation／adapter；只有 D.3 News Sandbox 有 News observation 時才選用 `ActorBeliefEngine.updateAtMostOnceWithNewsTiming`，沒有 News observation 的既有路徑仍走舊 `updateAtMostOnce`。News-aware entry point 只修正 `PUBLIC_NEWS` 的逐 logical tick score retention，絕對 Evidence 年齡仍控制 stale／retire。session-local processed-news identity 受 D.2 512 則容量上限約束；News latch 繼續封鎖存讀存檔，因此不新增 continuation 欄位。混合到 `LIQUIDITY_ACCEPTANCE` 的多類來源仍共用一個 aggregate，依最後 Evidence 類別衰減，不承諾逐則 News 獨立到期。不得改 actor state ownership、News contract、OrderBook／帳務或 persistence schema。

## Dependencies

- 3B.9D.2 Engineering Gate：PASS。
- D.3 News Belief timing Architecture Addendum：ACCEPTED；只允許 D.3 News Sandbox Black Shark opt-in 新入口，保留舊入口。
- D.1.2 scheduler barrier 與 D.2 production News runtime、recipient projection、News latch。
- Black Shark 現有 Belief／Goal-aware runtime 與 Risk／OrderIntent／OrderBook 路徑。

## Entry／Ready Gate

- 四項產品決策已記入本規格，且 Planner Ready review 通過。
- News-aware Belief update entry point、NEWS-only retention 與延遲消息時效已由 D.3 Architecture Addendum 核准，依本規格實作；若要求改共用 ActorObservation／News contract、非 News legacy 衰減、逐則 News retention、persistence schema 或跨 actor ownership，先重開 Architecture Gate。

## Planner Ready Review

2026-11-05：初始產品 scope Planner Ready **PASS**。Terra Max Review 後依 D.3 Architecture Addendum 補足 News lifetime contract；Planner re-review **PASS，可進入 rework implementation**。共用 Engine 僅新增 opt-in News-aware 入口；D.3 News Sandbox 才選用新入口，無 News observation 的既有路徑仍走舊入口。舊 API、非 News category、共用 ActorObservation／News contract 與 persistence contract 維持原界線。無待裁定問題；越界修改依 ADR 重開 Architecture Gate。

## 已確認的現況與限制

- `ProductionNewsRuntime` 已將 `actor.black_shark_capital` 列為 recipient。`REPORT` 在 Kevin 發布後 offset 0、Black Shark offset 4、林國雄 offset 8、玩家 offset 12、其他公開參與者 offset 16 送達；`CONFIRMATION`／`CLARIFICATION` 在發布 tick 即時送達。
- 新 News Sandbox 的 model tick 先推進 News runtime，再進入 actor 決策；News latch 在 exact continuation 完成前封鎖 capture／save／read-load／restore／publish。
- Black Shark 的一般 Belief 預設為 `BELIEF_OFF`；只有 `GOAL_AWARE` 會讓 Belief 接入實際 Goal／Risk／OrderIntent 決策。現有五個命題為 institutional trend persistence、accumulation acceptance、distribution risk、liquidity acceptance、market impact tolerance；目前 extractor 不消費 News，Goal interpreter 也沒有 News corroboration 命題。
- 本 Phase 採用的 D.2 source prior 為官方公告 0.98、可信媒體／研究 0.80、市場傳聞 0.50、個人推測 0.30；Black Shark PUBLIC_NEWS retention 為 0.975、stale=16、retire=64。

## In Scope（產品決策與 Planner Ready 後）

1. 僅 `SANDBOX_EVENT_NEWS` 新場次啟用本 Phase；從首 tick 使用 Black Shark `GOAL_AWARE`。一般新場、legacy、restored-origin 與 Career 場次保持原 mode。
2. 在 Black Shark 當 tick 決策前，由 model 建立綁定 `actor.black_shark_capital` 的 immutable delivered-News observation；不得偽造收件者或包含未送達消息。
3. 用同一 source-prior helper 將合法 typed News tuple 轉成 Black Shark actor-local Evidence；明列忽略 tuple，不解析自由文字 claim，也不讀取 WorldEvent truth。
4. 每 tick 先合併 Black Shark 一般 extractor Evidence 與尚未處理的 News Evidence，再只呼叫一次 `ActorBeliefEngine.updateAtMostOnceWithNewsTiming`。只有該更新成功後才提交該批 `newsId`；忽略及過期 tuple 也標記為已處理。每個 `newsId` 在單一 session 最多形成一次 Evidence；processed ID 集合不超過 D.2 512 則 News 容量，且不進 persistence continuation。舊 `updateAtMostOnce` 與非 News category 行為不變。
5. News-aware entry point 中，最後 Evidence 類別為 `PUBLIC_NEWS` 的 score 按 `tick - previousUpdateTick` 套用 `0.975` retention；其他 category 沿用 legacy 衰減。stale=16、retire=64 依 `tick - lastEvidenceTick` 絕對年齡判定，retire 時歸零；duplicate tick 不重複衰減。
6. 初次處理 News 的 age `<16` 時，先按既有 gain／weight／delta cap 計算 contribution，再乘 `0.975^age`；Evidence 對外 strength／freshness 與原始 delivery tick 不變，Belief first/last/contradiction/contributor 時間保留 delivery tick，舊 News 不得覆寫較新的 Evidence 類別／時間。age `>=16` 時不進入 score 或 Goal；只在該 tick Belief update 成功後提交 ID。
7. 同鍵 News 與非 News Evidence 仍依現有 aggregate/hysteresis 合併。此 Phase 不保存逐則 News score／到期時間；混合 `LIQUIDITY_ACCEPTANCE` 依最後 Evidence category 衰減。
8. 新增 actor-local News directional proposition，且只供既有 Goal interpreter 作 corroborating evidence。Goal primary evidence、建立／切換／失效仍由既有非 News Belief 決定；News 本身不能建立、切換或失效 Goal。
9. 透過既有 Black Shark Goal／Risk／OrderIntent／OrderBook 路徑反應；不新增 75% hard cap，保留帳戶資金、持股、風險、撮合與滑價規則。
10. 保留 D.2 Kevin 行為、News schedule／latch 與 G-06 隔離。

## Out of Scope

- 林國雄或其他 NPC 的 News reaction、Career、跨日、exact continuation、存檔格式／schema、原生 UI/native acceptance。
- 修改共用 recipient schedule、WorldEvent／News delivery contract、legacy `Effect`、OrderBook／AccountLedger contract。
- G-06 Attention／PLAYER belief 整合或完整 Slice D／Slice E 驗收。
- Black Shark News-specific 75% quantity ceiling；Kevin D.2 的 75% liquidity limit 維持原樣。

## Affected Modules／Files／Contracts

- `model/ProductionNewsRuntime.java`：Black Shark 已送達消息的受限 observation factory。
- `model/BlackSharkNewsObservation.java`：actor-bound immutable News observation。
- `model/StockMarketModel.java`：tick barrier 後、Black Shark 決策前建立 observation；News Sandbox actor mode 邊界。
- `model/BlackSharkRuntime.java`、`model/agent/BlackSharkBeliefRuntime.java`：消費 actor-bound News evidence 並維持既有 Belief owner／tick 順序。
- `model/agent/BlackSharkBeliefVocabulary.java`、`BlackSharkBeliefGoalInterpreter.java`：新增 News directional corroboration proposition；保留非 News primary／lifecycle gate。
- `model/belief/ActorBeliefEngine.java`：新增 D.3 明確選用的 News-aware update entry point；legacy entry point 維持既有語義。
- `model/agent/policy/BlackSharkNewsEvidencePolicy.java`：typed mapping 與 Evidence 建立。
- `model/agent/policy/NewsSourcePrior.java`、`KevinNewsInterpretation.java`：共享既有 D.2 source-prior 數值，不改 Kevin 解讀行為。
- 定向測試：`ActorBeliefEngineNewsTimingTest`、`ActorBeliefEngineContinuationTest`、`ProductionNewsRuntimeTest`、`StockMarketModelNewsLifecycleTest`、`BlackSharkBeliefRuntimeTest`、`BlackSharkBeliefNewsGoalTest`、`KevinNewsInterpretationTest`，以及 `BlackSharkNewsEvidencePolicyTest`。不執行 `BlackSharkBeliefCharacterizationTest` 與 `BlackSharkGoalAwareActivationGateTest`，因其包含長跑案例。

## Acceptance Criteria

1. `SANDBOX_EVENT_NEWS` 新場第一 tick 起 Black Shark 為 `GOAL_AWARE`；一般新場、legacy、restored-origin、Career 與預設 mode 不變。
2. Black Shark 只接收綁定 `actor.black_shark_capital` 的 immutable delivered projection；外部 recipient、future delivery 與 pending message 被拒絕或排除。`REPORT` 不得早於 publish+4 影響 Belief；`CONFIRMATION`／`CLARIFICATION` 沿用 D.2 發布 tick delivery。
3. Typed tuple mapping 明列如下（source class 另以 D.2 prior 作 reliability）：

   | Archetype | StatementType | Polarity | Evidence 結果 |
   |---|---|---|---|
   | `CONFIRMED_POSITIVE_FUNDAMENTAL` | `CONFIRMATION` | `BULLISH` | `NEWS_DIRECTIONAL_OUTLOOK / SUPPORT` |
   | `CONFIRMED_NEGATIVE_FUNDAMENTAL` | `CONFIRMATION` | `BEARISH` | `NEWS_DIRECTIONAL_OUTLOOK / CONTRADICT` |
   | `MARKET_RUMOR` | `REPORT` | `BULLISH` | `NEWS_DIRECTIONAL_OUTLOOK / SUPPORT` |
   | `MARKET_RUMOR` | `REPORT` | `BEARISH` | `NEWS_DIRECTIONAL_OUTLOOK / CONTRADICT` |
   | `MARKET_RUMOR` | `REPORT` | `NEUTRAL` | ignored；標記 `newsId` 已處理 |
   | `LIQUIDITY_SQUEEZE` | 任一合法類型 | `NEUTRAL` | `LIQUIDITY_ACCEPTANCE / CONTRADICT` |
   | 其他 tuple 或 `UNSPECIFIED` | 任意 | 任意 | ignored；標記 `newsId` 已處理 |

   無效 tuple 不得被猜測或依自由文字補救。Production command 已拒絕不合法的基本面／流動性 tuple；policy 對無法映射的 delivered tuple fail closed。
4. 每則有效 News 只產生一次 Evidence：`observedTick=delivery tick`、`strength=1`、`reliability=D.2 source prior`、`freshness=1`、`category/source=PUBLIC_NEWS`、`provenance=newsId`。processed ID 集合 session-local、有界至 512，包含 ignored／過期 tuple。D.3 News-aware entry point 的 `PUBLIC_NEWS` score 每 logical tick retention 為 `0.975`；stale=16、retire=64 依絕對 Evidence 年齡判定。延遲 News age `<16` 的 contribution 乘 `0.975^age`；age `>=16` 不進入 score／Goal，且不刷新 Belief 時間戳。first/last/contradiction/contributor tick 均保留 delivery tick；若 Belief update 失敗，不得提交該批 processed IDs。
5. News propositions 只作 Goal corroboration；Goal primary、建立／切換／失效仍須既有非 News evidence。單一 News 或僅 News 不能建立、切換或失效 Goal；已有符合條件的非 News primary 時，News 可以補強／反駁其方向。
6. 至少一個固定輸入案例證明已送達 News 可改變 Belief、Goal trace 與 order proposal／intent，並進入既有 OrderBook 路徑；treatment/control 的 Black Shark 非 News observation 相同，唯一差異是 Black Shark 是否收到 News。Risk stage 仍須執行並記錄在 trace，若相同 Risk inputs 不變則不強制 RiskAssessment 數值不同。不以成交、價格或獲利作條件。REPORT 送達前以相同 Black Shark 可見輸入做同 seed 對照，決策 trace 必須相同。
7. 不可從其他 recipient、pending delivery 或 WorldEvent truth 取得資訊；保持 News claim 不變而只改 hidden truth 時，Black Shark 的 evidence、Belief 與決策相同。
8. News 不直接改價、帳務、取消既有單或繞過 OrderBook；不新增 Black Shark 75% 上限；Kevin D.2 policy、G-06 boundary 與 News persistence latch 維持有效。
9. 固定 seed 與相同輸入可逐 tick 重現 News delivery、evidence、Belief、Goal／Risk、proposal／intent trace；重複讀取 cumulative delivery history 不重複消費同一 `newsId`。hidden-truth 不變性依 AC7 驗收。

## Test Strategy 與 Expected Evidence

- 只跑 `ActorBeliefEngineNewsTimingTest`、`ActorBeliefEngineContinuationTest` 與既有 News runtime、Black Shark News policy／Belief／Goal lifecycle、model News lifecycle、Kevin D.2 regression 定向測試，再做 `git diff --check`。Maven 定向測試本身負責編譯受影響 production/test source。
- News timing 覆蓋初始 `.24` 經七個 logical tick 約 `.201022`、逐 tick／跳 tick 等價、duplicate tick 不衰減、age 16 stale、age 64 retire、延遲 age `<16` contribution 折減及原 delivery timestamp、age `>=16` 不套用但 update success 後去重，以及同鍵新鮮一般流動性 belief 不被過期 News 刷新。
- 混合 `LIQUIDITY_ACCEPTANCE` 一般 Evidence 與 News 時，覆蓋其 aggregate 依最後 Evidence category 衰減；此語義不表示 News contribution 可逐則到期或歷史可重播等價。
- 使用同 seed／同固定 Black Shark 可見輸入 baseline 對照 REPORT 的 pre-delivery (publish+0…+3)、delivery tick (+4)、post-delivery 行為；逐步記錄 delivered observation → typed evidence → Belief → Goal/Risk → proposal/intent → OrderBook。另以兩個同 seed News run 比較完整逐 tick trace。
- 驗證 tuple mapping、source prior、一次性 Evidence、收件者隔離、hidden-truth 不變性、News latch、G-06、Kevin regression 與 legacy/default/restored mode；確認 legacy `updateAtMostOnce` 與 NEWS-aware entry point 下非 News category 的既有衰減行為不變。
- 不跑完整 suite、long-run、UI/native acceptance；需證據時不啟動正式服務或擴大測試範圍。

## Implementation Evidence

- rework 定向 Maven 回歸：`ActorBeliefEngineNewsTimingTest`、`ActorBeliefEngineContinuationTest`、`BlackSharkNewsEvidencePolicyTest`、`BlackSharkBeliefNewsGoalTest`、`BlackSharkBeliefRuntimeTest`、`ProductionNewsRuntimeTest`、`StockMarketModelNewsLifecycleTest`、`KevinNewsInterpretationTest`，共 37 項通過，0 failures/errors/skips。
- 新增 timing 測試證明 `.24 × .975^7 ≈ .201022`、逐 tick／跳 tick 等價、duplicate tick、stale=16、retire=64、延遲 contribution 折減、保留原 delivery timestamp、過期 mixed-liquidity News 不刷新及非 News legacy 行為不變。Model lifecycle 對照使用同 seed baseline、News treatment 與重跑 treatment，逐 tick 比較完整 trace，斷言 REPORT 送達前等價、送達後 proposal／intent 差異、Goal／Risk 路徑及 OrderBook 到達；另覆蓋過期 delayed News 去重與 hidden-truth 不變性。
- `git diff --check` 通過；Git 對既有多個工作檔提示 LF 將轉為 CRLF，未因本 Phase 批次改寫行尾。
- 未跑完整測試套件、長跑或原生 UI 驗收。一次過寬的測試選擇曾進入 1,500／5,000／10,000 tick characterization；舊的命題數固定值 5 與新增 News 命題不符，已改為比對正式 vocabulary 大小；依本 Phase 範圍未重跑該長跑類別。原生 UI 仍依使用者指示延後。

## Risks

- 將 News Sandbox 的 Black Shark 從 BELIEF_OFF 改為 GOAL_AWARE 會同時改變其非 News 決策基線；此為使用者已採納的產品行為。
- 不合語意的命題 mapping 會讓消息錯誤地表示為趨勢、吸籌或派發事實。
- 多則不同 News 可在既有 Belief 容量與 retention 規則下累積；單筆重播由 processed-ID gate 阻擋。
- News continuation 尚未存在；此 session 仍須由 D.2 latch fail closed，不得把 processed IDs 或 News belief 存入 V1/V2。
- 混合 Evidence 聚合只能依最後類別衰減，News contribution 不會逐則獨立到期；若要改此行為須另開 Architecture Gate。
- 若引入共用 ActorObservation 欄位、跨角色 state owner、非 News legacy 衰減、News exact continuation 或 persistence schema，現有架構決策不足，須重開 Architecture Gate。

## Rollback

僅對未來新建 News Sandbox 停用 Black Shark observation adapter／News policy；已開啟的記憶體內 News Sandbox 需結束並重建才套用 rollback。保留 D.2 Kevin News 行為、delivery runtime 與 latch；不做存檔遷移。

## Open Questions

- 目前沒有未決產品或架構問題；依本 Phase 已採納決策與 D.3 Architecture Addendum 執行。
- 若要改非 News legacy 衰減、逐則 News 獨立保存／到期、歷史 replay、processed ID persistence、snapshot schema、actor ownership 或共享 observation／News contract，必須停止並重開 Architecture Gate。

## 採納產品決策

- **反應深度：** 新 News Sandbox 自首 tick 啟用 Black Shark `GOAL_AWARE`，News 可透過既有 Goal／Risk／OrderIntent 影響訂單；承擔其非 News 決策基線同時切換的效果。
- **News mapping：** 新增 actor-specific directional proposition；typed 正／負基本面與有方向傳聞只作 corroborating evidence，不能單獨建立、切換或失效 Goal。流動性收縮反對 `LIQUIDITY_ACCEPTANCE`。
- **Evidence／時效：** 每則新 delivered News 僅形成一次 Evidence，strength/freshness 為 1，reliability 使用 D.2 source prior，category/source 為 `PUBLIC_NEWS`，provenance 為 `newsId`；其後沿用 Black Shark `0.975 / stale 16 / retire 64`。
- **流動性數量限制：** 不將 Kevin 的 75% ceiling 套用至 Black Shark，也不新增其他數量上限；既有 Black Shark Risk 與 OrderBook 規則照常執行。
- 本 Phase 無待使用者裁定的產品問題。若實作需要擴大 shared contract、persistence 或 actor ownership，按 Architecture Gate 停止重開。

## Implementer Boundary

本 Phase 產品決策與 Planner Ready review 已完成；D.3 Architecture Addendum 已核准明確 NEWS-aware entry point 與相容性限制。本 Phase 涉及 NPC 交易／訂單路徑；實作完成後須由獨立 `gpt-6.1-terra`、`reasoning_effort=max` Reviewer 對整個 Phase re-review，未解 P0/P1 前不得 Done。若使用 Worker，Worker 與 Reviewer 都須明確指定同一 Terra Max 模型設定。
