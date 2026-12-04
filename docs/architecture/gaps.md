# GDD 與現況差距登錄

## 1. 使用方式

本文件記錄「企劃目標」和「現有程式事實」的差異。Gap 不是立即要修的 bug；它是後續企劃與工程需要排優先級、定義相容策略和建立驗收條件的工作單位。

狀態定義：

- 已有：現況已提供可重用核心，但仍可能需要新的投影或封裝。
- 部分：已有近似欄位／流程，語意、權限或持久性不足。
- 缺少：目前沒有正式能力。
- 風險：目前已有能力與 GDD 核心原則相衝，需優先隔離或重詮釋。

## 2. 差距清單

| ID | GDD 目標 | 現況證據 | 狀態 | 影響 | 建議階段 |
|---|---|---|---|---|---|
| G-01 | 以持續市場參與者和角色博弈作為核心 | StockMarketModel 有主力、做市商、散戶、噪音、法人和玩家，但多數是類型／編號 | 部分 | 玩家容易只辨識成指標和 trader type，難形成角色研究 | 1、6、9 |
| G-02 | 六名重要角色有穩定 Identity 與跨日歷史 | Phase 1 已以 `NamedAgentAdapter` 綁定六名既有 Trader 並提供 runtime attribution；尚無跨日持久化 | 部分（Phase 1） | 六名角色可在目前執行期間被辨識；跨日保存與完整角色歷史仍未完成 | 1、8 |
| G-03 | Goal、Strategy、OrderIntent 分離 | Kevin 已有 Goal lifecycle；Lao Wang 與 Black Shark 也有 actor-scoped GOAL_AWARE 實際決策路徑，但各角色啟用狀態與 runtime 仍不一致 | 部分（actor slices） | 多角色尚未完成統一遷移，預設／legacy 路徑仍保留混合決策 | 2 |
| G-04 | NPC 有可錯誤的 Belief 與 confidence | Lao Wang 與 Black Shark 有 actor-specific Belief runtime；Lao Wang depth V2 為 opt-in；多數角色仍依 signal、MarketAnalyzer 或 legacy event bias 行動 | 部分（actor slices） | 信念能力尚未普及到所有重要角色，預設模式仍有直接依訊號決策的路徑 | 3 |
| G-05 | NPC 有 Memory 與 Relationship | AI 有 cooldown、peak、realizedPnl、arm history 等局部狀態；沒有正式記憶／關係 | 部分 | 跨日與角色互動缺少可解釋的行為演化 | 4 |
| G-06 | NPC 觀察玩家並形成 PLAYER belief | Phase 3B.8E.1 已讓老王從匿名公開痕跡形成可能誤認的玩家假設、累積 Attention，並影響其既有 OrderIntent；新場次預設啟用且 persistence fail closed | 部分（3B.8E.1） | 目前限老王與同場次；其他觀察者、exact continuation、跨日 Career 與玩家可見介面仍未完成 | 5、8 |
| G-07 | Market Intelligence 顯示事實、不給答案 | MainView 已有 K 線、指標、Tape、內外盤、大單、失衡與噪音統計 | 部分 | 資訊存在但未以角色情報和證據鏈組織，且可能被誤解為訊號即答案 | 6、9 |
| G-08 | 玩家可建立 PlayerHypothesis | Phase 3B.4／3B.5、E4.7 與 E4.9 提供玩家研究冊、正式 Career workspace/gateway、兩日與 20 日記憶體循環 | 部分（3B.4、3B.5、E4.7、E4.9） | 同一記憶體場次中可建立假設、整理公開證據、下真實委託並跨 20 日回顧；跨程序保存、durable 30 日留存、Career 正式應用入口及完整反應回饋未完成 | 8 |
| G-09 | Event 和 News 分離 | Legacy ScenarioEventEngine 保留既有語義；3B.9D.2 已接入明確 opt-in Sandbox event/news、recipient delivery、玩家 projection 與 Kevin actor-local interpretation；3B.9D.3 再接入 Black Shark goal-aware corroboration、News-aware belief 時效與既有 OrderBook 路徑，並完成 Terra Max review；Career／其他 NPC／exact continuation 尚未完成 | 部分／風險 | legacy event 對未遷移角色仍可形成共享 Effect；Career、跨角色 reaction 與 exact continuation 尚未接通 | 7 |
| G-10 | 事件只提供條件，不直接產生價格結果 | OrderBook 成交時更新 Stock；MarketEventDefinition 註解也要求不直接改價 | 已有 | 核心不變量已有支撐，但新事件／AI 旁路仍需測試 | 全階段 |
| G-11 | Pump／Dump／Shakeout／Bull Trap／Panic 為湧現結果 | MarketEventCatalog 保留 legacy `pump_distribution`、`shakeout_accumulate`、`panic_rebound`、`bull_trap` 等 reversal definitions；Career 隔離 ADR 已採納，Phase 3B.10G11 internal policy foundation 已實作、定向驗證並通過 Terra Max review | 風險 | 不可改寫 legacy/V1/V2 語義；Career public entry、事件清單、News、資訊投影及 exact continuation 尚未接通；測試 fixture 與正式 Career session／actor/query 接線前仍須重新檢查 policy 邊界，不能宣告 G-11 整體解除 | 7、10 |
| G-12 | 交易日有盤前、開盤、盤中、收盤、盤後 | E1/E2 已提供交易日狀態機、DAY 撤單及跨日命令；E4.1–E4.9 已提供 trusted in-memory Career host、公開研究／交易查詢、日結摘要與固定 seed 20 日循環 | 部分（E1/E2/E4.9 runtime） | 同一記憶體 Career root 已可完成 20 日循環，但桌面應用仍沒有正式 Career 啟動入口；durable 30 日留存及跨程序續存未完成，E3 persistence gate 仍阻塞 save/load | 8（E1–E4） |
| G-13 | 跨日保存角色、持倉、歷史、事件與研究 | GameSettings 僅保存 seed、mode、speed、AI API、elite bot count；TransactionJournal 有限且在記憶體。E0 與 E3 初值已採納；Career save/read/load/list/delete service routes 前置拒絕，Controller 的 V1 file repository 延後至首次實際操作才建立。E3A.6 只有內部 OrderBook/account probe，非完整 continuation；E3B.1/2 已有 trusted Career identity 與玩家成交歷史 owner，但尚未整合完整 frame；Career envelope/DTO、strict storage 與 exact continuation 尚未完成 | 缺少 | 仍不能保存或載入跨日 Career、保留完整角色與研究狀態；Windows strict durability proof 未具備 | 8（E3–E4） |
| G-14 | 資產成長伴隨影響力、注意力、滑價和執行難度 | OrderBook 有深度／滑價／成交；3B.7B 提供玩家五檔曝露量測；3B.8E.1 已加入老王對匿名活動的首版 Attention 與下單尺寸反應 | 部分 | 尚無跨角色影響力與注意力歷史；OrderBook 曝露、玩家影響力、跨日 Career 和原生介面仍未整合 | 5、8 |
| G-15 | 玩家和 NPC 受同一撮合、帳務、持股限制 | OrderBook 使用 UserAccount/AccountLedger 凍結與結算；有 OrderBook accounting/stress 等測試 | 已有 | 新執行策略若繞過 gateway 會破壞最重要核心 | 全階段 |
| G-16 | Career 與 Sandbox/Debug 明確分離 | GameMode 有 SANDBOX；ControlView 有 setSandboxToolsVisible；仍有主力手動干預與事件控制面板 | 部分／風險 | 真值、手動事件或 Phase 可能經由共用 View/Controller 洩漏到正式模式 | 2、7、9、10 |
| G-17 | Career UI 以 Market、Actors、Player、Intelligence、Hypotheses 為主 | MainView 目前以市場圖表、損益、指標、散戶資訊、策略、事件、參數、參與者、噪音分頁；ControlView 另有交易與競賽 | 部分 | P0 資訊分散，角色推理不是主流程 | 9 |
| G-18 | 競賽只作生涯統計，不是唯一進度 | CompetitionTracker 和 GameDashboardPanel 仍由 Controller 定期更新排名與主畫面 header | 風險 | 舊產品目標會把玩家導向排名，而非研究與市場影響力 | 10 |
| G-19 | 公司基本面與合理價可跨日演化 | 目前有虛構事件與技術指標，沒有正式 FundamentalState／多角色 fair value | 缺少 | 中長期價值分歧與市場時代難成立 | 8 之後 |
| G-20 | 內容／數值由企劃可調且能被測試 | GameSettings、事件設定、主力限制、散戶／噪音設定已可調；許多參數仍散落在類別常數 | 部分 | 平衡調整需要改碼，且難以追蹤 seed、版本與參數差異 | 1、2、7、8 |

## 2.1 Phase 2B 實際完成範圍

- 只啟用 `actor.kevin` 的 Goal → Strategy → OrderIntent vertical slice；功能開關預設關閉。
- Goal lifecycle 現在由 `KevinGoalCoordinator` compatibility facade 委派給 `NamedAgentRuntime`，使用既有 `RetailInvestorAI` 帳戶的結算後持股評估進度，不建立第二份 Portfolio。
- `LegacyRetailExecutionStrategy` 可產生 0～N 的提案介面；Kevin 的 legacy adapter 實際最多產生一筆 `OrderIntent`。
- 所有意圖仍經既有 `Trader`／`StrategyPipeline`／`IntentExecutor`／`OrderBook` 與 `AccountLedger`，本階段沒有修改撮合或帳務核心。
- Phase2B.4B 已完成 Kevin-only generic runtime extraction：`AgentRuntimeContext`、Goal/Tactical/Risk policy ports 與 Kevin adapters 已建立；其他 named actor、Belief、Memory、Relationship 仍未接入。
- `MainForceStrategyWithOrderBook`、法人、噪音、事件引擎與 UI 版面不在本切片；Phase 2C 尚未開始。

## 2.2 Phase 2B.3.4 freeze status

- actor.kevin 的 Phase2B Goal-aware V1：**COMPLETE**，Accepted V1 Profile：**V2**。
- Global product default：**LEGACY**；其餘 Retail 與其他重要角色仍是 legacy，沒有被 V2 隱式影響。
- V2 的 remaining regime sensitivity、少量 pause oscillation、cooldown／order-lifetime mismatch 與 trace retention 屬已分類的 V1 accepted risk 或 future hardening，不是未解決的 correctness blocker。
- OrderBook、AccountLedger、settled Goal progress、stable identity 與 private-state information boundary 均維持不變。
- Phase2B.4B Generic Named-Agent Runtime Extraction：**COMPLETE**，但仍是 Kevin-only parity extraction；`NamedAgentRuntime` 尚未由第二名 actor 跨 family 驗證。
- Phase2C：**NOT_STARTED**；G-04、G-05、G-06、其他 named actor 與完整多角色 migration 仍是後續 gap。

## 2.3 Phase 2B.4F.2 design status

- Lao Wang 的 active Goal 在長期相反 tactical evidence 且 settled progress 停滯時，已完成 thesis invalidation、structured termination reason、expiry、re-entry decay 與 anti-thrash 的 contract design；正式決策見 `docs/architecture/decisions/lao-wang-thesis-invalidation.md`。
- 現有 `AgentGoal` 仍只有既有 lifecycle state，尚未保存 structured termination reason；現有 `NamedAgentRuntime` 的 generic replacement semantics 也尚未實作 Lao Wang 的 one-tick invalidation separation。
- threshold replay 已以實際 fixed-seed candidate evidence 驗證 proposed `300 / 180 / 500 / 500` primary envelope；這是 implementation 前的 design evidence，不是 activation validation。
- Production Java 在本 phase 保持不變；下一個獨立 phase 才能實作 lifecycle contract。Phase2C、Belief、Memory、Relationship 與其他 actor 仍未開始。

## 2.4 Phase 2B.4F.3 implementation status

- Phase 2B.4F.3 已補上 Lao Wang actor-private lifecycle state、structured termination reason
  與 named-agent runtime continuation hook；F.2 所述的「尚未實作」是設計 phase 的 historical
  baseline，不再代表目前程式狀態。
- Fixed-seed implementation evidence 已通過 4x1500 加 1x5000 runs：pathological
  987654／Goal1 會在 horizon 前以 THESIS_INVALIDATED_OPPOSITE_EVIDENCE 終止，
  recoverable 1001／Goal1 保留，zero-progress reference 不被強制解讀為 thesis failure。
- 目前仍是 Lao Wang candidate implementation：startup default 為 LEGACY，V1 未被自動接受；
  production Lao risk adapter 沒有引入 Kevin risk-recovery runtime。PAUSED freeze 已由
  actor-local pure policy contract test 覆蓋，是否在後續 phase 建立 Lao 專屬 production pause
  path 留待 activation／後續決策。
- 完整報告：docs/implementation/phase-2b4f3-lao-wang-goal-lifecycle-implementation-report.md。

## 2.5 Phase 2B.4F.4 activation status

- Lao Wang V1 已通過正式 activation gate，狀態為 **ACCEPTED V1 profile**；完整 evidence
  見 `docs/implementation/phase-2b4f4-lao-wang-v1-activation-report.md`，frozen contract
  見 `docs/architecture/lao-wang-v1-behavior-contract.md`。
- 目前已由兩個 Retail personality（Kevin、Lao Wang）與一個 Institutional family
  （Black Shark）驗證 named-agent runtime 的受控 reuse boundary；這是 cross-family
  evidence，不宣稱所有 actor 已完成 generic migration。
- Lao Wang 的 frozen contract 包含 300／180／500／500 thesis gate、3000 active age、
  50 tick same-direction cooldown、settled-only progress、WAIT／HOLD／ALLOWED separation、
  terminal reason 與 deterministic source-once evidence。
- Global／startup default 仍為 `LEGACY`；其他 Retail 不會自動取得 Lao Wang lifecycle
  policy，Kevin V1 維持 `FROZEN`，Black Shark V1 維持 `ACCEPTED`。
- 本次 activation matrix 沒有自然觸發 `GOAL_EXPIRED`，因此 expiry 是 contract-test
  covered、run evidence `NOT_TRIGGERED`，不可把它誤寫成已在長跑觀察到。
- 尚未解決的相鄰 Gap：Belief（G-04）、Memory／Relationship（G-05）、玩家觀察與
  Attention（G-06）、跨日保存（G-13）、完整全角色 migration（G-02／G-03）。
- 下一個建議是 `Phase2B.4G — Yongsheng Institutional Reuse`；Phase2C 建議在
  Yongsheng proof 後開始，而非因 Lao Wang acceptance 自動啟動。

## 2.6 Phase 2B.4G Yongsheng Institutional Reuse / closure status

- `actor.yongsheng_investment` 已以既有 `InstitutionalTraderAI(Type.INVESTMENT_TRUST)`
  完成 common Institutional runtime candidate proof；legacy binding 固定為
  `INVESTMENT_TRUST_1`／`投信 1`，startup mode 仍為 `LEGACY`。
- Black Shark 的 actor-specific adapters 已整理為 common Institutional adapter/runtime
  的 compatibility wrapper；Yongsheng 使用同一 execution／settlement／diagnostics
  boundary，但保留 type profile、event role、account initial state 與 actor-scoped mode。
- `InstitutionalDecision` 已透過 adapter 正規化為 `TacticalAssessment`；Goal-aware path
  真正組合 Goal、Tactical、Risk、`InstitutionalExecutionStrategy`、`ExecutionProposal`
  與 `OrderIntent`。`GoalDirectionCompatibility` 未成為新 path 的 normal-decision engine。
- WAIT／HOLD／ALLOWED 已在 Institutional path 分離；Yongsheng 沒有引入 Kevin 的
  `PAUSED`／hysteresis／max-pause recovery，也沒有新增 EXIT 類 Goal。
- 固定 seed 的 4×1500、5000、10000 stability、replay、rollback、information boundary
  與 account／OrderBook／inventory regression 已由 Phase2B.4G report 證明；Phase2B
  closure contract 已建立。
- 本 phase 沒有解決 G-04 Belief、G-05 Memory／Relationship、G-06 Attention、G-13
  跨日保存，也沒有接入林國雄、Alpha Trading、其他 institutional actor；Phase2C 仍為
  **NOT_STARTED**。

## 2.7 Phase 2C.1 Belief foundation architecture status

- Phase2C.1 已完成 Belief contract、domain model、information boundary、runtime flow、
  state ownership ADR、roadmap 與 gap audit；production Java delta 為 0。
- 本 phase 只把 G-04 Belief 拆成可實作的 observation → evidence → actor-private state →
  read-only view boundary，沒有把 Belief 寫成既有功能，也沒有接入任何 named actor。
- Phase-scoped P0=0；Phase2C.2 前的 8 個 P1 implementation prerequisites 已記錄於
  docs/architecture/phase-2c1-belief-gap-audit.md，包含 MarketSnapshot 權限拆分、
  public OrderBook redaction、event/news delivery seam、private store、tick hook、
  Goal read-only seam 與 test harness。
- Belief 的候選 mode 是 BELIEF_OFF、OBSERVE_ONLY、GOAL_AWARE；預設仍為 OFF。
  OBSERVE_ONLY 不得改變市場、帳務、持股、Goal、OrderBook 或 RNG；GOAL_AWARE 尚未啟用。
- Existing G-09 Event／News、G-10/G-15 market/account invariants、G-16
  Career/Sandbox isolation 與 G-02 stable identity 的既有風險排序不因本節降低。
- 詳細 contract、boundary、flow 與 roadmap 分別見：
  - docs/architecture/belief-foundation-contract.md
  - docs/architecture/belief-information-boundary.md
  - docs/architecture/belief-runtime-flow.md
  - docs/architecture/phase-2c-roadmap.md

## 2.8 Phase 2F.0.2 Order sequence continuation status

- P1 `Order.NEXT_SEQUENCE` process-global allocator 已移除；目前由每個 `OrderBook` 擁有
  單一 `OrderSequenceAllocator`，新 world 與 close/new world 不共享 sequence high-water
  mark。第一個有效 sequence 為 1，取消不回收已使用序號。
- `OrderSequenceState`／allocator 已提供 immutable capture、嚴格 restore validation、
  overflow fail-closed、working-order coverage 與 active duplicate sequence/id rejection。
  persisted allocator state 是 authoritative；本 phase 只完成 sequence-only reconstruction
  seam，沒有宣稱完整 OrderBook 或 Save/Load restore。
- `OrderBook` 的價格優先、同價 FIFO、部分成交、FOK、market sweep、AccountLedger、
  settlement 與 fill-only price boundary 未改變。production limit gateways 已改用 current
  world `OrderBook.createLimitOrder`；立即成交 synthetic orders 不進 working queue。
- 固定 seed formal sequence harness 已覆蓋 42、1001、20260911、987654 的 1500 ticks，
  以及 987654 的 5000 ticks；每 tick 驗證 high-water monotonic、active positive sequence
  與 uniqueness。完整 regression 仍需以本 phase 修改後結果為準。
- P1-ORDER-SEQUENCE-CONTINUATION 狀態：**RESOLVED**。Core Foundation 尚待 Phase 2F.0
  re-audit；Phase 2F.1、UI、Career 與 full Save/Load 不因本節自動開始。

## 2.9 Phase 2F.0-R Core Foundation final re-audit status

- Phase2F.0-R 已完成 final re-audit；結果為 `PASS / FREEZE_FOUNDATION`，P0=0、P1=0、
  P2=10。Core Foundation V1 的 matching、accounting、world-owned order sequence、
  gameplay RNG、stable actor identity、Belief/Goal/Tactical/Risk/Execution boundary、
  tick ordering 與 fill-only price ownership 已凍結。
- Phase2F.0.1 RNG continuation 與 Phase2F.0.2 order sequence continuation 已由 full
  regression 與 formal `42×1500`、`1001×1500`、`20260911×1500`、`987654×1500`、
  `987654×5000`、`987654×10000` evidence 支持；後者逐 tick 驗證 allocator high-water
  monotonic、active sequence positive／unique／不超過 high-water。
- Full Maven regression：`527 tests, 0 failures, 0 errors, 2 skipped`；compile 與
  `git diff --check` 亦通過。既有 Kevin、Lao Wang、Black Shark、Yongsheng、
  GOAL_SHADOW、OBSERVE_ONLY、BELIEF_OFF、OrderBook/accounting 與 UI regression 均未
  發現 P0/P1。
- Persistence architecture 與 atomic restore architecture 判定 `READY`，但完整
  `GameSession` snapshot／codec／repository、OrderBook queue restore、帳務 frozen
  resource／journal restore、Goal／Belief／Event／Actor adapters、UI command facade
  與 restart policy 仍是 P2，不能寫成 Save/Load 已完成。
- static/global gameplay world state、hidden process-global continuation counter、UUID
  gameplay dependency、wall-clock gameplay dependency 均為 0 blocker；UI/logging
  singleton 與 `AccountLedger` lock-order identity 仍列為 P2 lifecycle inventory。
- Default 仍為 `BELIEF_OFF`，不自動 rollout GOAL_AWARE；Phase2F.1 只可在既有 owner
  之上建立 persistence adapters，不得無聲重開 frozen ownership。詳細 manifest 與
  report：
  - `docs/architecture/core-foundation-v1-freeze-manifest.md`
  - `docs/implementation/phase-2f0-r-core-foundation-final-reaudit.md`

## 2.10 Phase 2F.1 Persistence / GameSession Snapshot Contract status

- Phase2F.1 已完成 PASS_DESIGN / READY_FOR_IMPLEMENTATION。本 phase 只完成
  GameSessionSnapshot root、schemaVersion=1、continuation state inventory、
  POST_SETTLEMENT capture boundary、detached reconstruction、cross-domain validation、
  atomic publish、lock ordering 與 codec/repository boundary；沒有宣稱 full Save/Load 已完成。
- P0=0、P1=0；本 phase 的 persistence work 仍是 bounded P2 adapter／implementation items。
  CORE_FOUNDATION_V1 維持 FROZEN，production default 維持 BELIEF_OFF。
- OrderBook 仍是唯一 matcher，UserAccount / AccountLedger 仍是唯一 writable accounting
  truth，price 仍只能由實際 fill 改變；RNG 與 OrderSequence 直接重用 Phase2F.0.1／2F.0.2
  frozen contracts。
- Snapshot 必須保存 working order identity／FIFO／reservation coverage、frozen account state、
  actor／Goal／Belief／Risk／T+1 continuation、event state 與 bounded journal；restore 必須
  validation-before-mutation、no-double-freeze、detached build 後 atomic publish。live
  partial restore、seed replay as load、disk I/O under gameplay locks 均禁止。
- 本 phase 沒有新增 production Java、JSON codec、repository、Save UI、Career persistence、
  Memory、Relationship、Attention、Phase2F.2 或新 actor。完整 contract 與 inventory：
  - docs/architecture/game-session-persistence-v1-contract.md
  - docs/architecture/game-session-snapshot-state-inventory.md
  - docs/architecture/game-session-atomic-restore-contract.md
- docs/implementation/phase-2f1-persistence-contract-report.md

## 2.11 Phase 2F.2A GameSession Snapshot Capture status

- Phase2F.2A 已完成 `PASS_CAPTURE / CAPTURE_V1_COMPLETE`。本 phase 實作
  `schemaVersion=1` 的 immutable、detached `GameSessionSnapshot`、canonical
  fingerprint、typed capture failure、跨領域 validator 與 pure capture tests；共覆蓋
  12 個 logical owner mappings，snapshot root 與 nested DTO 共 31 個 public records。
- 正式入口是 `StockMarketModel.captureSnapshot()`：在 lifecycle lock 下取得
  `OrderBook` lock，確認 `POST_SETTLEMENT / QUIESCENT_TICK_BOUNDARY` 後由
  `GameSessionSnapshotService` 組裝並驗證 snapshot。capture 不執行 tick、RNG draw、
  sequence allocation、委託／撮合／結算、Goal／Belief／Risk evaluation 或任何 I/O。
- `OrderBook` 仍是唯一 matcher，`UserAccount / AccountLedger` 仍是唯一 writable
  accounting truth，price 仍只由實際 fill 改變；CORE_FOUNDATION_V1 維持 FROZEN，
  P0=0、P1=0，production default 維持 `BELIEF_OFF`。
- OrderAgeTracker、MarketBehavior 與 transaction timing 使用 relative age／logical
  state representation；不把 absolute wall-clock 寫成 continuation authority。真正的
  re-anchor、detached reconstruction 與 restore-only adapters 已在 Phase2F.2B 完成；
  atomic live publish、codec、repository、save/load 與 disk I/O 仍留在 Phase2F.2C 或
  後續 persistence phase。
- 目前沒有獨立的 market-capacity owner，因此 snapshot 的 capacity 欄位採 inventory-derived
  bounded placeholder；直接呼叫 service 仍依賴 caller 提供 quiescent coordination，
  canonical model facade 已提供 lock 與 boundary。兩者都是已記錄的 P2 limitation，
  不影響本 phase capture purity gate。
- 驗證結果：targeted capture tests `6 passed`；Phase2F.2A 當時 full Maven regression 為
  `533 tests, 0 failures, 0 errors, 2 skipped`，compile 與 `git diff --check` 通過。
  Phase2F.2B status 見下節；不得由本節自動推進 Phase2F.2C、codec、repository 或 UI
  persistence。

## 2.12 Phase 2F.2B Detached Restore status

- Phase2F.2B 已完成 `PASS_RESTORE / DETACHED_RESTORE_V1_COMPLETE`。新增
  `GameSessionSnapshotRestoreService`、`GameSessionSnapshotPreValidator`、
  `RestoredWorldValidator`、`DetachedRestoredGameSession` 與 typed
  `SnapshotRestoreException`，將 V1 snapshot 重建為全新的 detached `StockMarketModel`。
- restore flow 先 pre-validate，再透過 restore-only adapters 載入 world、event、
  `UserAccount / AccountLedger`、working orders／FIFO／high-water、journal、完整 RNG、
  actor continuation、Goal、Belief、Risk 與 pending T+1 queue，最後以 recapture semantic
  fingerprint 與 actor/account/order identity graph 做 cross-domain validation。
- restore service 沒有 live model 參數與 publish callback；不執行 replay、tick、matching、
  settlement、normal order submit、Goal／Belief／Risk evaluation 或 sequence／RNG draw。
  失敗只 dispose detached graph，live world 不變。`OrderBook`、`UserAccount /
  AccountLedger`、fill-only price 與 settled-only Goal progress invariants 維持不變。
- `marketCapacity` 仍依 Phase2F.2A contract 分類為 `DERIVED`，值等於 capture-time
  `marketInventory`；沒有新增第二個 capacity owner。`AccountLedger` 的同批 settlement
  audit chain continuity 修正只修復 `before → after` 連續性，不改變 accounting authority
  或 settlement semantics。
- Phase2F.2B targeted restore tests 為 `17 passed`；formal matrix
  `42 / 1001 / 20260911 / 987654 × 1500` 與 `987654 × 5000` 全部 fingerprint exact；
  full Maven regression 為 `550 tests, 0 failures, 0 errors, 2 skipped`，compile 與
  `git diff --check` 通過。
- 正式文件為 `docs/architecture/game-session-restore-v1-implementation-contract.md`
  與 `docs/implementation/phase-2f2b-detached-restore-report.md`。Phase2F.2C 的 live
  publish／swap、JSON、repository、disk I/O、UI persistence 仍未開始。

## 2.13 Phase 2F.2C Atomic Session Publish / Deterministic Continuation status

- Phase2F.2C 已完成 `PASS_PUBLISH_CONTINUATION / ATOMIC_PUBLISH_V1_COMPLETE /
  DETERMINISTIC_CONTINUATION_V1_COMPLETE`；P0=0、P1=0，CORE_FOUNDATION_V1 維持
  `FROZEN`。`GameSessionRuntime` 是 production authoritative session root，root
  只 expose 一個 current session，並以 generation、quiescent boundary 與一次性
  detached token 控制 A→B publish。
- Publish commit 是 current session reference 與 generation 的同批切換。pre-commit
  failure 保留 A 並 dispose B；post-commit cleanup failure 保留 B 並將 A 視為 retired，
  不做危險的 A/B rollback。publish、tick、capture、command 的 lock ordering 已寫入
  `docs/architecture/game-session-atomic-publish-v1-contract.md`，controller/service
  listener 與 command handoff 已接上 root。
- `GameplayContinuationFingerprint` 與 formal continuation fixture 證明 detached
  restore→publish 後不重播 prefix，42、1001、20260911、987654 的 required checkpoint
  matrix，以及 987654 的 5000／10000 continuation 都 exact。Bot strategy、technical
  indicator、event definition order/title/description 與 event-order cursor 的補齊是
  restore-only continuation state，不改變 matching、settlement、RNG algorithm 或
  accounting authority。
- `marketCapacity` 仍為 `DERIVED`；production default 仍 `BELIEF_OFF`；Lao Wang／
  Black Shark GOAL_AWARE 仍 actor-scoped opt-in。OrderBook、UserAccount／AccountLedger、
  fill-only price、settled-only Goal progress、T+1 與 information boundary 均維持。
- 本節沒有加入 JSON、repository、磁碟 I/O、save/load UI、Career persistence、
  restart、Memory、Relationship、Attention、新 actor 或 Phase2F.2D。下一個 phase 可
  另行處理 persistence codec/repository，但不得跳過本節的 single-root、generation、
  atomic publish 與 continuation gates。
- 正式文件：
  - `docs/architecture/game-session-atomic-publish-v1-contract.md`
  - `docs/architecture/game-session-deterministic-continuation-v1-contract.md`
  - `docs/implementation/phase-2f2c-atomic-publish-continuation-report.md`

## 2.14 Phase 2F.2D Versioned Persistence Codec / Repository / Disk Continuation status

- Phase2F.2D 已完成 `PASS_DURABLE_PERSISTENCE / PERSISTENCE_CODEC_V1_COMPLETE /
  SAVE_REPOSITORY_V1_COMPLETE / DISK_CONTINUATION_V1_COMPLETE`；P0=0、P1=0，
  `CORE_FOUNDATION_V1` 維持 `FROZEN`，production default 維持 `BELIEF_OFF`。
- 新增 `GameSessionSaveCodec`、`FileGameSaveRepository` 與
  `GameSessionPersistenceService`。format magic 為 `STOCK_GAME_SAVE`，envelope/schema
  分別為 `1/1`，UTF-8 JSON，payload integrity 為 SHA-256；unknown field 採
  `IGNORE_UNKNOWN`，required field、unknown enum、corrupt/truncated/wrong version、
  oversized save 與 path traversal 均 fail closed。
- repository 以 bounded `SaveId`、same-directory temp、file force、atomic replace、
  best-effort directory force、same-slot JVM lock 與 typed failure code 保護 durable
  boundary。跨 JVM lock 與 absolute power-loss durability 明確列為 V1 未宣稱能力。
- load flow 為 repository read → codec decode/validation → detached restore →
  generation-checked atomic publish；disk I/O、encode/decode、detached restore 不持有
  live gameplay lock。corrupt load 與 stale generation 均證明 current runtime 不變。
- actual fresh-runtime disk matrix：42、1001、20260911、987654 的 500→1500，987654
  的 2500→5000 與 5000→10000 全部 continuation fingerprint exact；另有 fake-clock
  24h downtime proof。此為 same-JVM fresh-runtime proof，不是 forked process crash
  recovery claim。
- `OrderBook`、`UserAccount / AccountLedger`、fill-only price、RNG、sequence、Goal、
  Belief、Risk、event 與 tick ordering 沒有被 persistence codec/repository 改寫；沒有
  Save/Load UI、autosave、Career、Memory、Relationship、Attention、schema V2 或
  Phase2F.2E。正式文件與 report：
  - `docs/architecture/game-session-persistence-codec-v1-contract.md`
  - `docs/architecture/game-save-repository-v1-contract.md`
  - `docs/architecture/game-session-disk-continuation-v1-contract.md`
  - `docs/implementation/phase-2f2d-persistence-codec-repository-report.md`

## 2.15 Phase 2F.3 Core Foundation & Persistence V1 final freeze status

- Phase2F.3 已完成 `PASS_FINAL_FREEZE`；`CORE_FOUNDATION_V1=FROZEN`、
  `PERSISTENCE_V1=FROZEN`，P0=0、P1=0。Production default 維持 `BELIEF_OFF`，
  沒有因 freeze 自動 rollout、改變 actor mode 或開始後續 phase。
- Core ownership 已 final re-audit：`OrderBook` 是唯一 matcher，
  `UserAccount / AccountLedger` 是唯一 writable accounting truth，price 只由 committed
  fill 改變，world-local order sequence、stateful RNG、stable actor identity、Goal／Risk／
  Execution boundary 與 settled-only progress 均有 source、test、continuation 或 long-run
  evidence。
- Persistence V1 已 final freeze：capture、detached restore、cross-domain validation、
  atomic publish、versioned JSON codec、SHA-256 integrity、file repository、same-JVM slot
  serialisation 與 disk continuation 均完成。正式 six-run disk matrix 與 fake-clock 24h
  downtime proof PASS；V1 明確不宣稱跨 process lock、absolute power-loss durability、
  forked crash recovery 或 UI save/load 已完成。
- Static audit 結果：gameplay Random leak=0、static mutable gameplay owner=0、wall-clock
  gameplay leak=0、object identity persistence dependency=0、persistence replay=0、silent
  repair=0。`System.nanoTime()` 僅為 Elite API 非權威 request throttle；UI/logging timestamp
  與 UUID 仍是 metadata，不得進 gameplay decision 或 continuation fingerprint。
- Formal UI readiness 為 `READY_FOR_FORMAL_UI_WITH_ADAPTERS`：session root、玩家 command
  seam、publish rebind 與 persistence service 已存在，但 immutable query／command facade
  尚未建造；本項是後續 UI phase 的 P2 readiness，不是 core/persistence freeze blocker。
- 本 phase 追蹤 10 個 non-blocking P2 residual：跨 process slot lock、directory fsync
  platform limit、build provenance、64 MiB budget、forked crash proof、legacy plain
  `Random` compatibility、UUID opaque identity policy、UI facade 接線、post-publish UI／
  persistence UX hardening、logging／UI singleton lifecycle isolation。它們不得反向改寫已
  凍結的 domain ownership。
- 正式文件：
  - `docs/architecture/core-foundation-v1-freeze-manifest.md`
  - `docs/architecture/persistence-v1-freeze-manifest.md`
  - `docs/architecture/formal-ui-foundation-readiness.md`
  - `docs/implementation/phase-2f3-core-persistence-final-freeze-report.md`

## 2.16 Phase 3A Formal Trading UI V1 status

- Phase 3A 已完成正式 UI adapter 與 Main Trading Screen V1：
  `FormalTradingQueryFacade` 以單一 `GameSessionRuntime` generation boundary 產生
  detached immutable aggregate；`FormalTradingCommandGateway` 統一交易、取消、save/load
  command，並以 generation guard 對 stale session fail closed。
- Projection 包含 session、market summary、player account、五檔 order book、player
  working orders、player trades、candle close、public events 與 public participants；不含
  Belief、Goal、Risk、Memory 或其他 NPC private state。Swing 不直接操作 `OrderBook`、
  `UserAccount`、`AccountLedger`、codec 或 repository。
- `MainView` 已保留既有 legacy tabs，新增正式交易 tab；query 使用單一背景 worker、
  EDT apply、refresh coalescing 與 binding epoch。session publish／load 後會清除舊畫面
  binding 並重新 query，避免舊 listener 寫回新 session。
- `FormalTradingQueryFacadeTest`、`FormalTradingCommandGatewayTest` 與 headless
  `FormalTradingScreenPanelTest` 已通過；full Maven regression 為 `577 tests, 0 failures,
  0 errors, 2 skipped`，compile 與 `git diff --check` 通過。
- 本 phase 沒有 reopen Core Foundation V1／Persistence V1，也沒有改變 production default、
  actor mode、OrderBook matching、accounting truth 或 price fill-only invariant。非 headless
  桌面視覺驗收、legacy/formal IA 收斂、完整 OHLC chart 整合與 Career save-slot UX 是
  後續 P2，不可在本 phase 宣稱完成。

## 2.17 Phase 3A.1 Formal UI Desktop Visual Acceptance / Productization status

- Phase 3A.1 已完成 Formal Trading presentation productization 的 automated scope：
  `FormalTradingScreenPanel` 改為 chart／order book／order entry／bottom tabs 的正式
  desktop hierarchy，新增 OHLC／volume dataset consumption，並以
  `FormalTradingUiFormatter` 統一玩家可見數字、方向、狀態與 command feedback。
- projection 仍是 detached immutable `FormalTradingViewSnapshot`；OHLC 來自既有
  candle tracker state，不在 Swing 端建立第二份 candle truth。command 仍經
  `FormalTradingCommandGateway`、generation guard 與既有 persistence route。
- automated evidence 已通過：`579 tests, 0 failures, 0 errors, 2 skipped`、compile
  PASS、`git diff --check` PASS；P0=0、P1=0。Core Foundation V1 與 Persistence V1
  沒有 reopen，production default 維持 `BELIEF_OFF`。
- 本次曾啟動非 headless `StockMarketSimulation`，但目前 CUA 工作階段沒有可擷取的
  native Swing window，故 before／after screenshot、1280×720、1440×900、1920×1080
  rendered acceptance 均為 `UNAVAILABLE`。正式狀態是
  `REVIEW_DESKTOP_UI_V1 / DESKTOP_VISUAL_ENVIRONMENT_UNAVAILABLE`，不是 visual PASS。
- 尚未完成的 non-blocking P2：實際桌面 screenshot、三種尺寸的 resize 可讀性、DPI／
  LookAndFeel 下的 chart/table 細節，以及 legacy／formal IA 的完整收斂。下一步只需
  在可擷取原生桌面的環境完成 manual visual acceptance；不得因此 reopen foundation，
  也不得自動開始 Phase 3B。

## 3. 核心風險排序

## 2.18 UI Modernization M1-M10 status

- UI-M1～UI-M8 與 UI-M10 的 engineering scope 已完成；新增 `UiTokens`、LAF bootstrap、
  classpath resource seam、table support、Formal Trading presentation hardening、EDT
  rebind／worker lifecycle 防護與相應文件。Core Foundation V1、Persistence V1、
  `OrderBook`、`UserAccount / AccountLedger`、price fill-only、RNG、order sequence、
  Goal／Belief／Risk 與 actor runtime 均未重開或改寫。
- Formal Trading 仍是唯一正式 player-facing query／command anchor：immutable snapshot
  提供市場、玩家帳務、五檔、委託、成交、OHLC、public events／participants；UI 不持有
  live domain reference，也沒有 private cognition projection。
- UI second truth、private cognition leak、direct Formal domain mutation、save/load/rebind
  stale result 與 duplicate Formal tab 的 static／targeted audit 均為 0 或 PASS。
- 唯一 active P2 gap 是本環境沒有可擷取 native Swing window 的 Computer Use surface，
  因此 UI-M9 為 `REVIEW / MANUAL_VISUAL_ACCEPTANCE_REQUIRED`；尚未宣稱 1280×720、
  1440×900、1920×1080 的 rendered acceptance，也未建立假 screenshot。這不構成
  `FOUNDATION_REOPEN_REQUIRED`。
- 正式結果與 design tokens：
  - `docs/architecture/UI_ARCHITECTURE_V1.md`
  - `docs/ui/DESIGN_SYSTEM_V1.md`
  - `docs/implementation/UI_MODERNIZATION_FINAL_REPORT.md`

本節不代表 Phase 3B、Career、Memory、Relationship、Attention 或其他 actor migration
已開始；完成 engineering closure 後等待人工 visual acceptance。

## 2.19 UI-DEMO-1 standalone desktop prototype status

- `TradingDesktopDemo`、`ModernTradingWindow` 與 reusable trading panels 已完成獨立
  Swing composition；它不加入 `MainView` tab，也不刪除或取代 legacy／Formal surface。
- Demo 僅透過 `GameSessionRuntime`、`FormalTradingQueryFacade`、immutable
  `FormalTradingViewSnapshot`、`FormalTradingCommandGateway` 與既有
  `GameSessionPersistenceService` 運作；沒有新增 matching、accounting、price、RNG、
  persistence 或 actor cognition owner。
- OHLC refresh root cause 已確認並修正：bounded closed-candle suffix 原本重新從 `0`
  編號，但 live candle 使用 absolute bucket，造成 projection 出現不連續序列（例如
  `0..19,21`）。`FormalTradingQueryFacade.captureCandles` 現在依
  `state.bucket() - closedCount` 還原 bounded suffix 的 absolute bucket；圖表則用一次
  complete dataset replacement 並在 EDT 套用。
- `FormalTradingCandleProjectionTest`、`MarketChartPanelTest` 與
  `TradingDesktopPanelTest` 已加入 regression evidence；full Maven regression 為
  `588 tests / 0 failures / 0 errors / 2 skipped`。目前 CUA inventory 沒有 native app，
  因此 desktop screenshot／實際尺寸仍是 `MANUAL_VISUAL_ACCEPTANCE_REQUIRED`，不構成
  P0／P1，也不 reopen frozen foundation。
- 本項完成後停在 `READY_FOR_VISUAL_REVIEW`；不自動 promotion、Phase 3B、Career、
  新玩法或其他 actor migration。

## 2.20 UI-PROMOTION-1 production trading desktop status

- production `StockMarketSimulation` 現在由 `StockMarketController` 將 accepted
  `TradingDesktopPanel` 安裝到 `MainView` 的正式交易 tab；query、command、save/load、
  generation guard 與 EDT／worker lifecycle 沿用既有 boundary。
- `FormalTradingScreenPanel` 保留為 compatibility／rollback surface；
  `TradingDesktopDemo` 與 `ModernTradingWindow` 保留為 standalone demo／native visual
  review 入口；`ControlView` 保留為 debug／rollback surface，但不再 dock 到 production
  trading workspace。
- production promotion 的 automated targeted tests、full regression、compile 與
  `git diff --check` 以本 phase 最終報告為準；若沒有可操作的 native Swing window，
  production visual status 必須維持 `READY_FOR_NATIVE_REVIEW`，不得宣稱 rendered PASS。
- 本項不 reopen Core Foundation V1 或 Persistence V1，不改變 `OrderBook`、帳務、價格、
  RNG、order sequence、Goal、Belief、Risk 或其他玩法語意，也不啟動 Phase 3B。

### P0：不先處理就會污染玩法方向

- G-09 Event/News 未分離。
- G-10/G-15 價格、撮合、帳務與持股不變量。
- G-16 Career/Sandbox 真值隔離。
- G-02 重要角色沒有穩定 Identity。

### P1：決定第一個可玩垂直切片是否成立

- G-03 Goal／Strategy／OrderIntent。
- G-04 Belief。
- G-06 玩家痕跡與 NPC Attention。
- G-07/G-08 Market Intelligence 與 PlayerHypothesis。
- G-12/G-13 交易日與 Career save。

### P2：長期內容與可擴充性

- G-05 Memory／Relationship。
- G-14 影響力與聲譽的完整校準。
- G-19 FundamentalState／市場時代。
- G-20 企劃數值資料化與工具化。

## 4. 每筆 Gap 的完成格式

後續開發者處理 Gap 時，變更說明至少要包含：

1. 引用的 GDD 章節與本文件 Gap ID。
2. 受影響的現有 class、呼叫鏈和狀態 owner。
3. 新增 domain object 或 adapter 的責任。
4. Career／Sandbox 可見性。
5. 對 OrderBook、帳務、部分成交、滑價、事件價格不變量的影響。
6. 測試、固定 seed、回放或 UI 驗收證據。
7. 尚未解決的相鄰 Gap，不可宣稱整個系統已完成。

## 2.21 PRODUCTION-SMOKE-FIX-3 capture / restore / recapture mismatch

- Native production smoke 曾在已有成交紀錄且使用 live `Clock.systemUTC()` 時，於
  `RestoredWorldValidator` 收到 `CROSS_DOMAIN_MISMATCH`；固定 clock 的既有測試未重現。
- Structural diff 證實 canonical 差異集中在
  `transactionJournal.records[*].ageMillisAtCapture`；同批也可觀察到
  `metadata.capturedAtEpochMillis` 與 transaction absolute timestamp 改變，但兩者不
  屬 canonical gameplay comparison。沒有發現 OrderBook、AccountLedger、RNG、event、
  Goal 或 actor identity 遺失。
- Root cause 是 restore adapters 使用 live clock 做 transaction／actor relative-age
  re-anchor，restore 過程耗時後 recapture 又取較晚 clock，validation 自己製造了 age
  difference；不是 schema omission，也不是 domain owner contradiction。
- 已採 **TYPE B / MINIMAL_PERSISTENCE_REPAIR**：detached restore／recapture validation
  使用單一 frozen `RestoreValidationClock`，validation 完成後釋放回 caller 的 live
  clock。沒有移除 age 欄位、放寬 strict fingerprint、修改 RNG／sequence／撮合／帳務
  語意，亦沒有改 production UI。
- P1 persistence smoke blocker 的 automated reproduction 已通過；native click-through
  仍屬既有 manual smoke surface，不在本 FIX-3 的 persistence repair 中。

## 2.22 Phase 3B.1 public market intelligence foundation status

- Phase 3B.1 已完成第一個 public-facts vertical slice：
  `PublicMarketFactProvider` 從 authoritative `StockMarketModel` 讀取成交、前五檔、
  candle 與 public event facts，轉成 immutable `PublicMarketFactFrame`；
  `PublicMarketSignalEngine` 以 deterministic pure evaluation 產生八種 bounded typed
  market signals，`BoundedMarketSignalState` 負責 tick freshness、expiry、coalescing 與
  256 筆 transition retention。
- 正式 query route 為 `FormalTradingQueryFacade.readMarketIntelligence()`；它透過
  `GameSessionRuntime`／`SessionGeneration`，在同一 tick canonicalize read，load／session
  replacement 時清除 derived intelligence cache。這不是第二個 market clock、matching
  engine、accounting truth、persistence schema 或 NPC policy。
- information boundary audit 結果為 private cognition leak=0、owner leak=0；signal
  不可直接進入 Goal、Strategy、Risk、Execution、OrderIntent、Order、Trade 或 Price。
  full regression 為 `627 tests / 0 failures / 0 errors / 2 skipped`，compile 與
  `git diff --check` 通過，Core Foundation V1／Persistence V1 均未 reopen。
- 本項完成狀態：`PHASE_3B_1 = PASS`、`PUBLIC_FACT_FOUNDATION = PASS`、
  `MARKET_SIGNAL_ENGINE = PASS`。剩餘一項 non-blocking P2 是現有 simulation 中
  volatility／order-book imbalance／trade-flow signal active ratio 偏高，後續若要做
  signal semantics calibration 必須另開明確 phase；本項不代表 Participant Activity、
  Player Inference、正式 UI intelligence presentation 或任何交易建議已開始。

## 2.23 Phase 3B.2 participant activity signals V1 status

- Phase 3B.2 已完成只讀的 L1→L2 public activity vertical slice：
  `ParticipantActivityEngine` 只消費 immutable `PublicMarketIntelligenceView`，以六種
  typed、anonymous activity pattern 形成 `ParticipantActivitySignal`；它不讀取 actor
  registry、交易 owner、account、Goal、Belief、Risk、Strategy、OrderIntent 或
  `TransactionAttributionIndex`。V1 attribution 固定為 `UNKNOWN`，`PARTIAL`／
  `IDENTIFIED` 只保留邊界設計，沒有啟用。
- `BoundedParticipantActivityState` 只負責每種 pattern 的 bounded confirmation、
  hysteresis、expiry、coalescing 與最多 256 筆 detached transition history；候選窗口
  最多 3 ticks、啟動需要 2 次同 bias evidence、expiry 為 2 ticks。它不是 Goal lifecycle，
  不建立 entity、actor count 或 attribution。
- 正式 query route 為 `FormalTradingQueryFacade.readParticipantActivity()`，消費同一個
  generation-bound L1 projection；session replacement 會清除 L1/L2 derived state，且
  沒有新增 persistence schema、market clock、matching、accounting 或 UI truth。
- Phase 3B.2 tests 已涵蓋六類 pattern、absorption、conflict／insufficient evidence、
  anonymity boundary、same-tick canonicalization、load generation reset、mutation purity、
  deterministic replay，以及 `42/1001/20260911/987654 × 1500`、`987654 × 5000/10000`
  characterization。完整數值與 sparse／conflict-heavy 分布記於本 phase implementation
  report；它們是後續 P2 calibration input，不是 performance 或 trading success gate。
- 本項不修改 Phase 3B.1 L1 signal threshold，因此既有 L1 P2（部分 signal active ratio
  偏高）保留；`LIQUIDITY_WITHDRAWAL` 在目前 seed matrix 為 evidence-not-ready，應在
  後續若需要的 semantics calibration phase 處理，不可在本 phase擴大成 actor attribution
  或 player inference。

## 2.24 Phase 3B.3.4A.1 simulation-owned player-public intelligence journal

- 已完成 Option C ownership migration：`GameSessionRuntime.runSimulationTick()` 在
  `StockMarketModel.runSimulationTick()` 完成撮合、結算、分析並回到 snapshot boundary
  後，唯一呼叫 `SimulationOwnedPublicIntelligenceJournal.produce(model)`。journal 依序
  使用既有 `PublicMarketFactProvider`、`PublicMarketSignalEngine`／
  `BoundedMarketSignalState`、`ParticipantActivityEngine`／
  `BoundedParticipantActivityState`，每個 completed tick 至多執行一次 L1、L2 與 journal
  pass。
- `FormalTradingQueryFacade`、`PublicMarketIntelligenceRuntime` 與
  `ParticipantActivityRuntime` 現在都是 immutable projection／cursor read adapter；它們
  不再 capture facts、呼叫 engine、推進 state、建立 expiry 或 append history。
  `PublicMarketFactProvider.depthHistory` 因此只由 simulation-owned journal 推進，UI 開關與
  Swing query cadence 不再改變 public output。
- 新增 immutable `PlayerPublicTransitionRecord`、generation-bound cursor 與
  completeness metadata。history 使用具名 `maxRecords=512`、`retentionTicks=600` 的雙重
  bounded policy；records 被淘汰時維持 deterministic `droppedCount`，不假裝 cursor history
  完整。record identity 為 `(generation, sequence)`，不使用 UUID、wall clock 或 RNG。
- New Game／successful Load 建立新 generation journal；failed Load 保留原 generation。
  journal 屬 `DERIVED_REBUILDABLE`，沒有修改 Persistence V1 snapshot／codec／fingerprint，
  也不寫入 OrderBook、AccountLedger、price、RNG、order sequence 或 actor private state。
- Fast-forward observability gap 已由 simulation-owned journal 解決；PresentationTimeline
  與 UI layout 仍未開始。完整 ownership、cursor、retention、query-frequency、generation、
  information-boundary 與 long-run evidence 記於
  `docs/implementation/PHASE_3B_3_4A_1_SIMULATION_OWNED_PUBLIC_INTELLIGENCE_JOURNAL.md`。

## 2.25 Phase 3B.3.4-R fast-forward information retention UX

- Phase 3B.3.4-R 已在既有 simulation-owned journal 之上加入 presentation-only
  `MarketIntelligencePresentationTimeline`。它只消費 immutable current projection 與
  `PlayerPublicTransitionHistoryView`，不重新評估 L1/L2、不推進 simulation state，也不
  建立第二個 timer、scheduler 或 market loop。
- Timeline 以 generation-bound cursor 做 exactly-once、idempotent ingestion，將 player-facing
  timeline 分成 `CURRENT`、bounded `RECENT` 與 bounded `HISTORY`。目前上限為
  `CURRENT=16`、`RECENT=6`、`HISTORY=20`；重複 occurrence 依 deterministic public key
  在 50 ticks 內 coalesce，`CHANGED` 會結束舊 occurrence 並建立新 occurrence。current
  projection 只補充/校正顯示，不覆寫 journal occurrence identity，因此逐 tick 與 fast-forward
  delivery 的 presentation fingerprint 一致。
- unread／acknowledgement 是 presentation-only ephemeral state。Market Intelligence tab
  未選取時，新 journal occurrence 會累積 unread；選取 tab 或開啟可見批次時 acknowledge，
  沒有 focus、hover、timeout、flashing、auto-scroll 或自動切 tab。New Game／successful
  Load 以新的 session generation reset；failed Load 不替換目前 generation。
- `TradingDesktopPanel` 重用既有單一 250ms Swing Timer；`MarketIntelligencePanel`
  保留既有 viewport anchor transaction 與 user-navigation ownership。timeline item 不會
  取得 scroll/navigation authority；在 refresh continuation 前先尊重已發生的使用者導覽，
  避免新歷史內容的 layout settle 覆寫合法玩家位置。
- Presentation timeline 屬 `EPHEMERAL / DERIVED_REBUILDABLE`，沒有加入
  `GameSessionSnapshot`、codec、repository、fingerprint 或 Persistence V1 欄位；也沒有改變
  OrderBook、AccountLedger、price、RNG、order sequence、Goal、Belief 或 actor private state。
- 本項 automated engineering gate：`698 tests / 0 failures / 0 errors / 4 skipped`，compile
  與 `git diff --check` 通過；timer、owner、private cognition boundary、query-only route
  與 persistence classification 已完成 static audit。Windows native rendered acceptance
  尚未執行，保留為下一個人工驗收步驟；本項不啟動 Phase 3B.4。

## 2.26 Phase 3B.4 player research notebook status

- 正式 Trading Desktop 已接入獨立的「我的假設」頁籤。玩家可自行建立／編輯／刪除假設，維護信心、狀態、筆記與失效原因，並附加或移除有界公開轉折證據；系統不替玩家判斷假設真假。
- 研究由 `GameSessionRuntime` 按 generation 擁有，與 NPC Belief 分離。讀取回傳 immutable projection；寫入經 `FormalTradingCommandGateway`，在 runtime lifecycle boundary 驗證 generation、revision 與公開來源身份。研究不寫入 `GameSessionSnapshot`／Persistence V1，也不改 OrderBook、AccountLedger、價格、委託、成交或 NPC 行為。
- Save 不包含研究且不清除目前場次記憶體內容；成功 Load publish 建立新 generation 並清空研究。New Game reset 是既有 ADR 的設計要求，但目前沒有 in-process route；新 runtime 以 generation 1 與空研究冊初始化，詳見 §2.29 勘誤。Load／關閉前會提示已儲存研究及尚未提交的研究表單／證據註記草稿；確認後以 revision/generation token 阻止期間更新被靜默丟棄。
- Publish commit 後舊 session cleanup 即使失敗，runtime 仍恰好通知一次 session listeners；formal workspace query 在 cursor generation 改變時從新 journal 起點讀取，避免新世代 transition 被跳過。新世代 journal 已有 transition 的 cursor 回歸與 post-commit runtime notification 有 targeted 測試。舊 refresh callback 已排隊並在 publish 後才返回的交錯情境只有 source review，缺明確 regression test；列為 P2。
- 最新 targeted Maven gate 分兩批執行：研究／formal／Swing `42 tests`，Persistence V1／snapshot／publish／OrderBook／AccountLedger／TransactionJournal `50 tests`，共 `92 distinct tests / 0 failures / 0 errors / 0 skipped`；強制重編譯後 `mvn -q -DskipTests test-compile` 成功。全專案 `mvn test` 未完成，不宣稱整體 regression pass。
- Phase 3B.4 Engineering Gate：**PASS**。Reviewer 複審未發現 P0／P1；Residual P2 為 queued stale refresh callback 缺少交錯回歸測試。Load／close 對話框確認／取消 click-through 未測；正式 `MainView` 入口由 source call-chain review 確認，未在本次啟動正式應用。原生 Windows 點擊／視覺驗收依使用者指示 Deferred，headless evidence 不視為原生驗收。完整 AC 與測試矩陣見 [`PHASE_3B_4_PLAYER_RESEARCH_SPEC.md`](../implementation/PHASE_3B_4_PLAYER_RESEARCH_SPEC.md)。
- Phase 3B.5 的玩家主動選取研究與手動送單決策參考已於 2.27 記錄；特定研究與委託／成交的持久關聯、跨場次研究與自動評分仍需另行架構決策。

## 2.27 Phase 3B.5 player research trading loop status

- Phase 3B.5 已把玩家研究冊接入正式 Trading Desktop 的手動決策流程：玩家可從「我的假設」選取目前 generation 已保存的假設，在下單區查看摘要與完整唯讀證據，再自行設定並透過既有 `FormalTradingCommandGateway` 送單。其後可查看既有委託、成交與 public intelligence，返回研究冊手動修正筆記。研究只以 generation-scoped ID 綁定 UI 決策參考，沒有建立交易因果歸屬。
- 選取內容只由同一 `FormalTradingWorkspaceView.playerResearch()` detached projection 解讀；帶入入口會阻擋尚未保存的假設或證據註記草稿。研究摘要併入下單標題列，完整參考放在可捲動 tab，以維持 production layout 的五檔委託簿和送單控制。
- 此 Phase 沒有變更 `OrderRequest`、gateway command contract、OrderBook、AccountLedger、交易／研究 persistence 或 Persistence V1；亦未增加自動交易、建議、玩家研究自動評分、NPC 行為或私有認知讀取。
- 定向驗證為 24 個測試類別、`101/101` 通過，強制重編譯成功；涵蓋正式 desktop 整合、研究投影與版本閘門、原 gateway、帳務／OrderBook、保存／載入與正式 layout 回歸。全專案 `mvn test` 未執行。AC 矩陣見 [`PHASE_3B_5_GAMEPLAY_LOOP_SPEC.md`](../implementation/PHASE_3B_5_GAMEPLAY_LOOP_SPEC.md)。
- Engineering Gate：**PASS；無未解 P0／P1**。Residual P2：快速連續兩次成功研究命令的 projection/callback 交錯尚無完整 UI integration test；舊 workspace refresh callback 已排隊、generation publish 後才返回的交錯亦尚無明確 regression test。Load 取消／失敗保留選取尚未由本 Phase UI integration test 直接覆蓋。Residual P3：下單區摘要只顯示標的與假設主旨短前綴，前綴相同時須打開完整參考辨別。原生 Windows UI click-through／視覺驗收依使用者指示維持 Deferred；headless 測試不視為原生驗收。

## 2.28 Phase 3B.6 public intelligence characterization / V1 freeze

- Phase 3B.6 已將 3B.1、3B.2 與 3B.3.4A.1 的 seeded long-run、bounded retention、deterministic replay、query cadence independence、save/load generation isolation 與 information-boundary 證據整理成 [V1 characterization report](../implementation/PHASE_3B_6_PUBLIC_INTELLIGENCE_CHARACTERIZATION_REPORT.md)。本 Phase 不重跑長跑矩陣或完整 Maven suite。
- L1 固定使用八種 public market signal；L2 固定六種 anonymous activity pattern，V1 attribution 一律為 `UNKNOWN`。`PARTIAL`／`IDENTIFIED` 尚未啟用；任何升級都需新的 public evidence contract 與 Architecture Decision。
- 到期邊界已用單一定向測試固定：`tick == expiresTick` 為 `AGING`，`tick > expiresTick` 才移除。signal freshness 與 journal history completeness 是不同狀態；retention 淘汰由 `droppedCount`／completeness 明示。
- false-positive rate 尚不可計算：目前沒有獨立 outcome oracle。候選、啟動、衝突或過期次數不是 signal accuracy，也不得宣稱 signal 等於角色真實意圖、未來價格方向或獲利保證。
- 本 Phase 不修改 production behavior、Persistence V1、交易／撮合／帳務或 UI。原生 Windows UI acceptance 仍 Deferred，依使用者要求排在玩法與底層合約工作之後。
- 已知 P2 保留：部分 L1 active ratio 偏高；L2 有 conflict-heavy、稀疏與 evidence-not-ready patterns。這些數值供後續明確的校準／命名角色資訊 phase 使用，不在 freeze 階段調參。
- 到期邊界定向測試 `1/1` 通過；完整 phase evidence、非目標項目與後續 Architecture Gate 見上述 report。Phase 3B.6 Engineering Gate：**PASS；無 production contract 變更**。

## 2.29 Phase 3B.7A player trade research evidence

- 玩家可將自己目前場次中、最近 100 筆 formal trade projection 窗口內的已記錄成交手動附到既有假設，並標示支持／反證／背景與註記。公開 transition 與私人成交分屬獨立 DTO；兩者合計沿用每假設 32 筆上限。
- Phase 3B.7A originally shared `PlayerTradeHistoryWindow` between formal trade projection and research source query. E3A.7 later moved that owner-sensitive projection into `StockMarketModel.capturePlayerTradeHistoryFacts()` and removed the raw-transaction application helper. The bounded player-visible window and attach rules remain unchanged: current live `PersonalAI` on exactly one side, matching generation, valid tick／price／quantity, unique ID in the window; restored or otherwise unverifiable sources fail closed.
- 此功能原先以 `GameSessionRuntime.withCurrentSession(expectedGeneration, ...)` 執行；lifecycle callback slice 後改由 root 私有固定用途 helper 在 expected-generation 邊界執行。附加只複製 bounded immutable scalar／enum 快照；對手方 label 保留未知／未驗證／截斷狀態，不映射成角色身份。此關聯只表示玩家選擇回顧該成交，不代表交易因研究而發生或假設已獲驗證。
- 新增／移除更新既有研究 revision。成功 Load publish 新 generation 清除回顧，失敗 Load 保留；新 runtime 從 generation 1 與空研究冊開始。現有程式沒有 in-process New Game route；Phase 3B.4 ADR 的 reset 是未來 session replacement 的設計要求，不能當成已實作行為。沒有修改 Persistence V1、OrderBook、AccountLedger、價格、成交或 NPC behavior。
- 直接測試 `PlayerResearchNotebookTest`、`GameSessionRuntimePlayerResearchTest`、`FormalTradingCommandGatewayTest` 共 `28/28` 通過；包含真正 100 筆 player-fill 窗口淘汰、NPC 對 NPC 成交與玩家自成交排除。AC1 的無效 live journal 欄位與 restored exclusion 分支未直接 fixture；Load 後沒有 option 是 end-to-end 結果，可能在 restored filter 之前即被 `actor.personal`／`PERSONAL` window 差異過濾。Replay、全專案 suite、long-run 及原生 UI 未執行。AC 與範圍見 [Phase 3B.7A implementation report](../implementation/PHASE_3B_7A_PLAYER_TRADE_RESEARCH_EVIDENCE_REPORT.md)。
- Reviewer 已完成全 Phase re-review，無未解 P0／P1，Engineering Gate：**PASS**；P2 證據限制列於 implementation report。原生 UI 依使用者要求留到最後；既有畫面尚未顯示這類 private evidence，後續 UI 必須明確區分來源種類。
- Residual risks：bounded post-trade journal 可能漏記已結算 fill；restore 後 `actor.personal`／`PERSONAL` 差異仍是尚未重現的 source-tracing inference；回顧只存在場次記憶體且未保存。具名市場 attribution、跨場次關聯或研究對交易因果必須另開 Architecture Decision。

## 2.30 Phase 3B.7B player order-book exposure

- 已新增 runtime-backed、expected-generation-bound 的玩家私有即時曝露查詢。買賣各自按精確價位聚合目前 working limit orders 的剩餘量，買盤降序、賣盤升序，各取最多五個不同價位；分子只計目前 `PersonalAI` object identity 的 remaining volume。
- 新 DTO 使用 detached immutable scalar values；查詢不讀 account、交易 attribution 或 NPC cognition，不改市場狀態、Persistence V1、Swing 或交易路徑。此數據不是 public attribution、NPC attention 或 market influence score。
- 買賣側由 OrderBook 分別取得 engine-lock snapshot；沒有跨側原子一致性保證。空側回傳空列表。注意力窗口、衰減、玩家公開辨識及 PLAYER Belief 仍未決，G-06 仍為缺少。
- 定向測試 `PlayerOrderBookExposureProjectorTest`、`PlayerOrderBookExposureQueryTest`：`6/6` 通過；未跑全專案 suite、long-run、replay 或 UI／原生驗收。完整 AC、限制與證據見 [Phase 3B.7B report](../implementation/PHASE_3B_7B_PLAYER_ORDERBOOK_EXPOSURE_REPORT.md)。
- 獨立 Reviewer 未發現 P0／P1，Engineering Gate：**PASS**。Reviewer 指出的測試檔案清單與審查狀態文件不一致已修正並完成文件範圍 re-review；未重跑測試。

## 2.31 Phase 3B.8A anonymous public market depth observation

- Phase 3B.8A 新增匿名公開深度 projection，從目前 OrderBook detached working-order snapshots 依精確價位合併剩餘量，買賣各保留最多五檔；不讀或輸出 owner、玩家曝露比例、order ID、帳戶或私人成交資料。
- 新資料只透過老王既有 pre-decision `ActorObservation` 路徑提供，作為 actor-local observation input；既有 `LaoWangBeliefExtractor` 不消費新欄位，因此本 Phase 沒有新增 Belief、Goal、下單、public journal 或 Persistence V1 行為。
- 深度是整本匿名市場委託簿，不是玩家活動辨識。PLAYER 可辨識來源、Attention 窗口／衰減及觀察者差異仍未決，G-06 維持缺少；UI 及原生驗收依使用者指示留到最後。
- 定向測試 `PublicMarketDepthProjectorTest`、`ObservationBoundaryTest` 共 `5/5` 通過；深度投影重用既有 detached snapshots。Terra Max 首輪及修正後 re-review Gate：**PASS；無未解 P0／P1**。未跑全專案 suite、long-run、replay 或原生 UI；完整 AC、限制與 Reviewer 結果見 [Phase 3B.8A report](../implementation/PHASE_3B_8A_ANONYMOUS_MARKET_DEPTH_REPORT.md)。

## 2.32 Phase 3B.8B Lao Wang depth-pressure shadow comparison

- 3B.8B 將五檔價位聚合後的深度失衡，與老王既有前五筆委託量失衡作 shadow-only 對照；舊 `±0.18` 門檻只作探索性方向參考，不視為校準後的新 Belief policy。
- 結果最多暫存一筆於老王 Belief runtime 的記憶體中；`BELIEF_OFF` 不計算，mode reset／restore continuation 清除，且不加入 `RuntimeState`。無新 Evidence，既有 Belief、Goal、訂單、Persistence 與 UI 不消費此結果。
- Comparator 與 runtime 定向測試共 `8/8` 通過；指定 tracked files 的 `git diff --check` exit `0`，新增檔案未發現 trailing whitespace。Terra Max Reviewer Gate：**PASS**；無未解 P0／P1／P2，文件 P3 已修正並 re-review。
- 五檔深度正式進入 Belief 仍為 Pending；來源去重／provenance、空側與 unavailable 的正式 policy、門檻／飽和及舊存檔相容性須另作 Architecture Decision。玩家辨識與 Attention 仍未解，G-06 維持缺少；原生 UI 驗收依使用者指示留到最後。

## 2.33 Phase 3B.8C Lao Wang anonymous depth Belief policy V2

- 3B.8C 將五檔匿名 bid／ask 深度的正規化失衡接入老王的 versioned V2 propositions。深度雙側均須 available 且非空；單側空、不可用或均衡都不產生方向 evidence。V2 不沿用 V1 前五筆委託量 pressure evidence，其他趨勢／流動性 evidence 保持既有規則。
- V2 是 opt-in，預設與 V1 保持不變；Goal interpreter 只在 V2 policy 下消費 V2 propositions。既有 Goal lifecycle、風險與 OrderBook 路徑不改。
- 由於 Persistence V1 尚未保存足以重建 V2 的完整認知 continuation，V2 request 對該場次永久禁用 snapshot/save；model capture、直接 snapshot service 與 forged restore 均 fail closed。沒有修改 schema。
- 這是匿名市場深度反應，不是玩家身份、PLAYER Belief 或 Attention。G-06 的身份訊號、注意力窗口／衰減和研究結果帶回交易決策的完整循環仍未完成。Swing 與原生 UI 驗收依使用者指示留到最後。
- Phase 3B.8C capture serialization 的 ADR addendum 確認有限 direct-service API／等待契約變更：model capture 與 direct service capture 共用 lifecycle → OrderBook 鎖序，保留 POST_SETTLEMENT 時點；V2 request 和 capture 在同一 lifecycle lock 線性化。`mvn -q -DskipTests compile` 成功，六個定向測試類別 `37/37` 通過，包含 direct service capture 與併發 V2 request 序列化、V2→OFF tick-boundary rollback，以及未綁定 session runtime 的 V2 fail-closed regression。Terra Max Reviewer Gate：**PASS**，無未解 P0/P1/P2；P3 Supplier callback 純讀取限制見 Implementation Report。全專案 suite、long-run 與原生 UI 未執行，UI 驗收依使用者指示延後。政策與限制見 [V2 contract](lao-wang-belief-depth-v2-contract.md)、[ADR](adr-lao-wang-depth-belief-policy-v2-3b8c.md)、[Phase spec](../implementation/PHASE_3B_8C_LAO_WANG_DEPTH_BELIEF_POLICY_SPEC.md) 及 [Implementation Report](../implementation/PHASE_3B_8C_LAO_WANG_DEPTH_BELIEF_POLICY_REPORT.md)。

## 2.34 Phase 3B.8D.1 Belief／Goal exact in-memory continuation

- 3B.8D 採兩階段架構：D.1 僅增加 Belief engine 與 Lao Wang Goal coordinator 的 exact immutable continuation state／validated restore API；D.2 才盤點完整 actor continuation 並設計 schema 2。D.1 不解禁 V2 存檔。
- D.1 已覆蓋 Belief 原始有號分數、evidence category、contributors、policy 與計數器，以及 Goal window 順序、雙方向 cooldown、candidate、streak、sequence、計數器與 same-tick cache；restore 先驗證完整 DTO，再套用狀態。未改 3B.8C policy、Persistence V1、OrderBook、帳務或 UI。
- 兩個定向 JUnit 類別共 `6/6` 通過，強制重新編譯成功；測試涵蓋 continuation 原值往返、無效時間／cache 拒絕後狀態不變，以及 T+1 Goal handoff 後續評估。Reviewer Gate：**PASS**，無未解 P0／P1／P2；政策、數值與容量 guard 未逐項測試列為 P3。完整 Maven suite、long-run、save/load V2、Swing UI 與原生驗收未執行。AC 對照見 [Phase 3B.8D.1 report](../implementation/PHASE_3B_8D_1_BELIEF_GOAL_MEMORY_CONTINUATION_REPORT.md)。
- G-06 玩家身份歸因／Attention 與 3B.8D.2 schema 2 persistence／atomic publish 仍 Pending；原生 UI 驗收依使用者指示留到最後。

## 2.35 Phase 3B.8D.2 schema 2 architecture 與 actor state audit

- 3B.8D.2 採條件式 schema 2 決策：新版讀 V1/V2，舊版明確拒絕 V2；loaded-V1 source guard、actor exact state 與 detached atomic publish 未完成前，V2 禁存維持有效。決策詳見 [3B.8D ADR](adr-lao-wang-depth-v2-continuation-3b8d.md)。
- D.2.0 唯讀 owner／mutation／lock audit：**PASS 可進入 D.2.1**。已確認 production tick、mode request、capture 的 model lifecycle 路徑與現有 lock 順序；另記錄 public raw child accessor 和 loaded-V1 tick-0 guard 缺口，D.2.1 必須用單次 actor exact bundle 並補兩個 request 入口的 origin guard。詳見 [D.2.0 report](../implementation/PHASE_3B_8D_2_0_LAO_WANG_STATE_LOCK_AUDIT_REPORT.md)。
- D.2.1 actor memory seam：**PASS**；D.2.2 schema 2 persistence/publish 與 D.2.3 V2 save gate 仍 Pending。任何未知 actor state、lock-out mutation 或非空 GOAL_SHADOW continuation 都須停止並重開架構決策。
- D.2.2 首次 Terra Max 獨立 Reviewer Gate：**FAIL，6 P1／2 P2**。正式 V2 save/load/publish gate 保持關閉。
- 第一次複審另發現 3 P1／2 P2，修正已補上 terminal/historical progress 共用驗證規則、constructor-normalizing raw null 拒絕與 public capture callback 後的 sticky-latch recheck；11 類別合併定向測試 `59/59` 通過。最終 Terra Max 獨立 Reviewer Gate：**PASS，無未解 P0/P1**；AC1–3、5–12 PASS，AC4 historical V1 bytes／fingerprint provenance 為 PARTIAL。任意 JVM `Error` pre-commit cleanup 保留為 P2、列入 D2.3 前 follow-up；正式 V2 save/load/publish gate 仍關閉。
- AC4 修改前 V1 payload bytes 與 semantic/continuation fingerprint provenance 均不足，標 `PARTIAL`。D2.3 已依產品決策保留 terminal Order ID 重用時的 ID-keyed tracker alias 語義，並以 validation-only fixture 驗證；此測試不辨識 tracker provenance，也不開放正式 V2 persistence。UI/native acceptance、完整 Maven suite 與 long-run 仍延後；public V2 persistence gates 保持關閉。詳細 AC 與 residual 見 [D2.2 spec](../implementation/PHASE_3B_8D_2_2_SCHEMA_2_PERSISTENCE_VALIDATION_SPEC.md) 及 [3B.8D ADR](adr-lao-wang-depth-v2-continuation-3b8d.md)。

## 2.36 Phase 3B.8D.2.1 Lao Wang actor memory seam

- D.2.1 已實作版本化 immutable actor continuation bundle；從 `StockMarketModel` 的共同 lifecycle boundary 捕捉與 detached restore，覆蓋 model／actor latch、精確 Belief 與有序 queues、compatibility／Goal-aware owner、shared lifecycle raw clocks/cache、RiskRecovery、support、handoff 與 inactive-empty GOAL_SHADOW 驗證。
- V1 detached restore 現在會記錄暫態來源標記；model mode setter 與 Lao Wang actor direct request 都會在 tick 0 拒絕 V1 載入場次切換至 GOAL_AWARE_DEPTH_V2。標記不序列化，V1 semantic fingerprint 保持不變。
- Six targeted classes passed `16/16` tests; after the final wrong-tick fixture strengthening, the actor continuation class passed `3/3` again. Coverage includes direct actor-only latch preservation, active restore, ordered queues, exact V2→OFF detached restore, wrong-tick atomicity, raw lifecycle/risk round trips, V1-origin guard, attached-target rejection and unchanged no-save gate. Independent Reviewer Gate and final re-review: **PASS, no findings**.
- D.2.2 schema 2 codec/fingerprint、exact persistence projection、detached recapture 與 validation-only generation publish 已完成，最終 Reviewer Gate PASS；AC4 歷史 V1 provenance 為 PARTIAL，P2 Error cleanup 與其他 release residual 見 §2.35。正式 V2 capture/save/load/publish 仍 fail closed，等待 D.2.3 Phase Specification 與 release evidence。Full Maven suite、long-run、V2 disk save/load、Swing UI 與原生驗收未執行。D.2.1 actor seam 證據見 [D.2.1 report](../implementation/PHASE_3B_8D_2_1_LAO_WANG_ACTOR_MEMORY_SEAM_REPORT.md)。

## 2.37 G-06 玩家觀察產品方向與規則採納（2026-11-05）

- 使用者已採納 G-06 完整 MVP：匿名相似活動可形成可錯認的 PLAYER 假設；採 32-tick 窗口、1／1／2 權重、4 分／2 ticks／2 種活動門檻、明確信心帶、每側最多 4 候選、sequence 去重、Attention 累積與完整無活動衰減、多候選 tie-break、跨日記憶與 pending effect lifecycle。表列窗口、權重、假設門檻、候選數量、Attention 與衰減初值由設定承載；相似度公式、信心分帶及半量縮單為固定 MVP 規則。平衡尚未由實際遊玩校準。
- Career 與 Sandbox 新場次預設啟用。現行 production `GameMode` 只有 BEGINNER／PRO／SANDBOX，因此目前所有新 production 場次均採 session-level default-on；不把 BEGINNER／PRO 改稱 Career，也不改其難度或資訊權限。舊存檔 restored-origin 永久 G-06-off。
- 使用者採納 session-latched fail-closed：啟用前設 latch；該場次 capture／save／root-bound load／restore-into-root／publish 拒絕，清空候選或切 mode 不解鎖。這使新場次從一開始就不能存檔或在該 live root 載入另一場次；exact continuation 與 restore-first 使用者入口另行處理。G-06 latch 獨立於 D2.3 V2 latch。
- G-06 不依賴老王 BeliefRuntimeMode；預設 LEGACY／BELIEF_OFF 路徑也觀察匿名 frame 並影響真實 OrderIntent。效果只改 quantity，包含 RISK_OVERRIDE；零數量略過並消耗效果，可能縮小／略過緊急防守單。現有 BeliefView 與一般 Belief execution boundary 不變。
- 現況：3B.8E.0 完成 owner-free 公開事件來源；3B.8E.1 已接上匿名候選、信心／Attention、老王 OrderIntent 效果及 session-latched persistence gate，獨立 Reviewer PASS、無未解 P0／P1。原生 UI 與 restore-first UI 依使用者要求留到玩法完成後；測試與風險見 [Phase report](../implementation/PHASE_3B_8E_1_PLAYER_ACTIVITY_ATTRIBUTION_REPORT.md)。

## 2.38 Phase 3B.8E.0 匿名公開市場痕跡接縫

- Phase 3B.8E.0 AC1–6 全數 PASS。定向測試 `PublicMarketActivityJournalTest`、`ObservationBoundaryTest`、`OrderBookAccountingTest`、`OrderBookInOutTest` 共 `25/25` 通過；`git diff --check` 通過。Terra Max Reviewer 與修正後複審均 PASS，無未解 P0／P1／P2。Acceptance、撤單、一般成交與 FOK 只在已提交轉移記錄；sequence slot 預先配置、logical tick 於 commit 後取樣；restore lower bound、overflow metadata、匿名欄位及 observation 邊界均有定向證據。
- 這是 G-06 的資料來源子階段，不是 PLAYER attribution 或 Attention 的完成證據。公開事件僅由 OrderBook 狀態轉移點建立，無 owner／order ID／真實 PLAYER 欄位，並在老王既有 actor-local observation 路徑提供 detached frame；本 Phase 不改 Belief、Goal、OrderIntent 或市場結果。
- bounded journal 的工程容量為 256 筆，與既有公共活動 retention 模式一致；overflow 必須明示 dropped history。該容量不等於玩家歸因窗口。
- 此處保留 3B.8E.0 完成時的歷史狀態：當時 G-06 只採納初值，完整候選規則、mode activation 與 continuation/save gate 尚未決定，G-06 runtime 也尚未實作。上述產品決策後已由 §2.37、§2.41 及 ADR 2026-11-05 addendum 完成；runtime 後續於 Phase 3B.8E.1 實作。正式 V2 save/load/publish 另受 D2.3 gate 控制。
- 未執行完整 Maven suite、長時間 soak、正式 V2 disk save/load 或 UI/native 驗收；原生 UI 驗收依使用者指示延後。詳細 AC 與 residual 見 [3B.8E.0 report](../implementation/PHASE_3B_8E_0_ANONYMOUS_PUBLIC_MARKET_TRACE_REPORT.md)。
- 本工作樹已有大量 dirty／untracked 檔案；本 Phase 僅能追加局部修改，不得將既有程式或文件工作歸入本 Phase。

## 2.39 Phase 3B.9D.0 WorldEvent／News delivery contract

- 新增獨立 `WorldEvent`、`NewsItem`、recipient、pending delivery plan、`DeliveredNews` 與 logical-tick delivery contract；新聞 claim 不需有對應真事件，confirmation／clarification 只表示來源聲明。
- Contract 僅按收件者與送達 tick 回傳 immutable `DeliveredNews`，不回傳 pending plan 或世界真值；同一 tick 以 sequence 排序並拒絕重複排序鍵。
- 定向測試 `NewsDeliveryContractTest` 與 3B.8E.0 相鄰類別共 `29/29` 通過，`git diff --check` 通過。Terra Max Reviewer Gate：**PASS，無未解 P0／P1／P2**。
- 此為 Slice D 的資料契約接縫，不是新聞玩法完成：未接入 `StockMarketModel`、`ScenarioEventEngine`、NPC、玩家查詢、UI 或 persistence；G-09 仍維持風險狀態。實際新聞來源、可信度、延遲、範圍、持續時間、角色解讀與 continuation gate 尚待後續產品／Phase 決策。詳細 AC 見 [3B.9D.0 spec](../implementation/PHASE_3B_9D_0_EVENT_NEWS_DELIVERY_CONTRACT_SPEC.md) 及 [Event/News ADR](adr-event-news-separation.md)。
- 原生 UI 驗收依使用者指示留到玩法完成之後。

## 2.40 Phase 3B.8D.2.3 Schema 2 formal persistence Gate（進度）

- D2.3 局部實作分離 V2-ever sticky latch 與 legacy capture support；Schema 2 metadata inspect/list 保留 schema version，但 list 將 Schema 2 標示為 `UNSUPPORTED`，正式 save/load/publish 仍 fail closed。
- Public codec 現可對通過完整 snapshot validator 的 Schema 1／2 DTO encode/decode；Schema 2 inspect/list metadata 與未知版本拒絕均有定向證據。V2 live capture、正式 save、restore、publish 仍各自維持 gate，metadata 或 codec 支援不等於可發布場次。
- Schema 2 capture 對 orphan／foreign-owner tracker 與 active event definition mismatch fail closed；tracker 測試比對 orphan 的 age／placement snapshot projection，foreign-owner rejection 則比對原始 age creation-time／placement-tick maps，事件 mismatch 測試比對 active frame 與 definitions。2026-11-05 `GameSessionSnapshotSchema2TrackingProjectionTest` 2/2 通過。這些是 capture-state 證據，tracker-specific repository zero-write 仍未完成。Atomic publish 已增加 recoverable `Error` 的 swap 前／後處理；clock lease release 需持有 detached token monitor，否則 publish authority guard 會拒絕清理。
- 本輪定向測試分批 31/31 通過，其中 `Schema2PublishValidationTest` 修正後重跑 11/11。獨立 Terra Max Reviewer 對 recoverable Error cleanup 子範圍 final re-review：**PASS，無 P0／P1／P2／P3**；listener Error 重複／遺漏通知、取代原發布例外及清理 helper 吞掉 fatal Error 的 findings 均已修正。完整 D2.3 AC regression matrix 尚未完成；本次不宣稱 D2.3 implementation Gate 通過。
- AC3 codec follow-up `GameSessionSaveCodecTest`＋`GameSessionSnapshotSchema2ValidationTest` **17/17 通過**；V2 encode/decode 使用 public codec API，live capture 仍保持 fail closed。此批未重跑其他 AC 矩陣。
- 2026-11-05 追加 D2.3 定向矩陣：18 個類別、90/90 通過；Reviewer 隨後發現 AC2 public Supplier capture bypass。AC2-R1 將舊 descriptor 改為不執行 callback 的 deprecated/final tombstone、正式 capture API 與 root `withSessionLifecycle(Supplier<T>)` 改為 final、Schema 由固定 capability route 選取並以鎖內 private latch 核對；首輪 24/24 後，完整 Terra Max review 再發現 root lifecycle virtual dispatch 旁路。Architect 完成 ADR 窄幅增補；再修正後 7 類別 37/37 通過、compile 成功。獨立 Terra Max re-review 確認兩項 P1 及 callback 文件 P2 已解除，無新增 P0–P3，故 **AC2-R1 PASS**；Reviewer 核對報告、未重跑測試。外部 subclass 對 final capture／lifecycle override 的 source/binary 相容性未知。AC4 public restore、AC7 tracker-specific repository zero-write、AC9 definition-mismatch save zero-write 仍未完成，AC11 歷史 V1 provenance 仍 PARTIAL；Formal Schema 2 save/load/publish gate 維持關閉。
- **Formal release Gate Pending：**使用者已選擇保留同 owner／同 terminal Order ID 重用時的現行 ID-keyed alias 語義。terminal A→B validation-only capture／codec／restore fixture 2/2 通過，窄範圍 Reviewer 無 findings；測試驗證 tracker 與後續管理行為沿 ID 延續，並記錄無法辨識 tracker provenance。這不是正式 V2 save/load/publish 證據；完整 AC 與 Phase review 尚未完成。歷史 V1 bytes／fingerprint provenance 維持 **PARTIAL**。
- G-06／Event-News continuation 未新增；原生 UI acceptance 仍依使用者要求留到玩法完成後。完整 AC 與進度見 [D2.3 spec](../implementation/PHASE_3B_8D_2_3_SCHEMA_2_FORMAL_PERSISTENCE_SPEC.md) 及 [D2.3 progress report](../implementation/PHASE_3B_8D_2_3_SCHEMA_2_FORMAL_PERSISTENCE_REPORT.md)。

## 2.41 Phase 3B.8E.1 G-06 implementation readiness

- 本次使用者決策已完成：採納 G-06 完整 MVP 規則、Career＋Sandbox 新場次 default-on、啟用期間禁存讀；緊急 RISK_OVERRIDE intent 也套用已採納的數量縮減。
- ADR addendum 已記錄 session origin／restore authority、目前所有 production mode 的 default-on 相容策略、預設 LEGACY／BELIEF_OFF 接線、AVAILABLE／UNAVAILABLE frame 契約、OrderIntent 窄幅增補，以及 G-06 和 V2 persistence latch 的分離。
- Phase 3B.8E.1 規格已於 2026-11-05 通過 Planner Ready review；runtime、匿名認知、OrderIntent 效果與 session-latched capture／save／root-bound read-load／publish gate 已實作，定向驗證通過，獨立 Reviewer PASS、無未解 P0／P1。Schema 2 validation class 中一個 restore-complete 後呼叫 restore-only API 的舊 fixture error 已記入 report；不放寬正式 authority gate。原生 UI 與 restore-first 使用者入口仍延期。現有 app 沒有 restore-first bootstrap，因此 G-06 live root 內的舊檔載入會被拒；此可達性限制不可由 UI 或 service bypass。見 [3B.8E.1 report](../implementation/PHASE_3B_8E_1_PLAYER_ACTIVITY_ATTRIBUTION_REPORT.md)。

## 2.42 Phase 3B.9D.1 Stateful News delivery runtime

- 新增 package-private `StatefulNewsDeliveryRuntime`，按 logical tick 推進隔離 fixture 的 pending News delivery；同一收件者依 delivery tick／sequence 穩定排序，sequence 不跨 tick 單調時仍不漏件，recipient query 僅投影已送達 immutable `DeliveredNews`。D.1 不輸入或持有 `WorldEvent` 真值。
- `StockMarketModel` 的 package-private fixture factory 在 model 對呼叫端可見前安裝 runtime、latch 獨立 sticky news state 並處理 tick 0 到期消息；後續只由 model tick 推進。此 runtime／factory／query 不提供 production 或 session-root 入口。
- News latch 與 G-06 分離，封鎖一般及 validation-only snapshot、root-bound save/read/load 與 direct session publish。定向測試驗證 repository I/O 次數為 0，publish 失敗後 root current model／generation 未變；隔離與 legacy 同 seed tick 的 RNG snapshot、legacy event state 相同。
- `mvn -q -DskipTests compile` 成功；`StatefulNewsDeliveryRuntimeTest` 與 `StockMarketModelNewsLifecycleTest` **6/6** 通過；`git diff --check` exit 0，僅有工作樹檔案的 LF／CRLF 轉換警告；6 個 D.1 runtime／test／文件檔另經尾端空白檢查，無問題。獨立 Reviewer Gate **PASS，無未解 P0／P1**。
- **Slice D 仍未完成**：D.2 首個 production gameplay slice 已依採納規則接上 Sandbox typed command、固定 recipient delivery、player query 與 Kevin interpretation；AC3／5／8／11 的 P2 證據已補齊，23/23 定向測試通過，Terra Max re-review PASS，無未解 P0／P1／P2／P3。G-09 尚未解除；Career、其他 NPC reaction、News exact continuation 與原生 UI 尚未完成。D.1 的隔離 runtime 契約與報告：[spec](../implementation/PHASE_3B_9D_1_STATEFUL_NEWS_RUNTIME_SPEC.md)、[report](../implementation/PHASE_3B_9D_1_STATEFUL_NEWS_RUNTIME_REPORT.md)。採納規則沿用[提案文件](../design/PHASE_3B_9D_2_EVENT_NEWS_RULES_PROPOSAL_NOT_ADOPTED.md)。

## 2.43 Phase 3B.9D.2 正式事件／新聞可玩切片（Engineering Gate PASS；G-09 仍部分）

- 使用者已採納四種事件原型、來源先驗、平衡傳播、Sandbox 限定、獨立 News latch 與首位 actor Kevin。正式規則已記錄於 GDD 09、D.2 ADR addendum 與 Phase Spec。
- Phase Spec 已於 2026-11-05 通過獨立 Planner Ready 與 gpt-6.1-terra/max 整 Phase Reviewer Gate：**PASS，無未解 P0／P1**。明確 Sandbox typed event command（不新增自動頻率）、production runtime hard limits 與原子 overflow、Kevin 的 typed claim／confidence 映射、四原型，以及 legacy raw Effect／query／settings 隔離均已接線；原定向測試 18/18 通過。前次 coordinator／recipient P1 已修正。
- 技術上只允許全新 Sandbox-origin 場次明確選用 News policy；所有既有／restored／Career／BEGINNER／PRO 場次保留 legacy。新聞場次的獨立 sticky latch 持續封鎖 capture、save、read/load/restore 與 publish，直到 exact continuation 另行完成。
- 玩法目標仍是一名 NPC 只根據自己已送達消息形成可能錯誤的解讀，經既有風控與 OrderBook 形成可觀察行動；不造價、不硬編成交。原生 UI 驗收仍排最後。
- P2 證據閉合：Kevin 已送達 rumor → source confidence → Goal／Risk → OrderBook 接受委託的固定 seed trace，並納入同 tick 已送達的流動性警示與新單 75% ceiling；另覆蓋 Kevin 既有單仍掛單或由一般撮合成交且未被 News 取消。合法 archetype／StatementType matrix、confirmation 即時送達、report 各固定 recipient 精確 tick 及前一 tick 尚未送達、非法 tuple 原子拒絕、四種 source prior 及 liquidity runtime 皆有定向測試；四個測試類別共 **23/23 PASS**。Terra Max evidence-closure re-review **PASS，無未解 P0／P1／P2／P3**。
- G-09 仍僅部分完成，Career、其他 NPC、exact continuation 與原生 UI 尚未完成；完整 AC、Rollback 與實作邊界見 [D.2 Phase Spec](../implementation/PHASE_3B_9D_2_EVENT_NEWS_GAMEPLAY_SPEC.md) 與 [D.2 Event/News ADR addendum](adr-event-news-separation.md)。

## 2.44 Phase 3B.9D.1.2 隔離 News 動態排程與 tick barrier

- Package-private `StatefulNewsDeliveryRuntime` 已支援以完整 `NewsDeliveryPlan` 做 ordering-key 冪等入列，並以單一 scheduler-tick barrier 阻止已關閉 tick 回填；D.1 固定 plan、跨 tick 跳步與 recipient projection 行為保留。
- 定向 Maven 測試 `StatefulNewsDeliveryRuntimeTest`＋`StockMarketModelNewsLifecycleTest` **10/10** 通過，`mvn -q -DskipTests compile` 與 `git diff --check` 成功；scoped whitespace check 無尾端空白。獨立 Reviewer Gate **PASS，無 P0–P3 finding**；Reviewer 未重跑測試。AC／風險／rollback 見 [3B.9D.1.2 report](../implementation/PHASE_3B_9D_1_2_DYNAMIC_NEWS_ENQUEUE_REPORT.md) 與 [spec](../implementation/PHASE_3B_9D_1_2_DYNAMIC_NEWS_ENQUEUE_SPEC.md)。
- 本切片沒有正式 enqueue owner、production capacity／retention／overflow、角色反應或 persistence continuation；後續 D.2 首個 Sandbox gameplay slice 已通過 Engineering Gate，保留 P2 follow-up；完整 Slice D 仍進行中。原生 UI 繼續排在玩法完成之後。

## 2.45 Restore guard 安全發布與 constructor bootstrap gap（2026-11-05；L1/L2 PASS）

- L1 restore-authority 與 L2 bootstrap/safe-publication subphases 現均為 **PASS**；獨立 Terra Max reviews 無未解 P0–P3。L2 修正 one-shot bootstrap、constructor failure cleanup、guard-before-publication 及 owner guard final inheritance boundary；L1 修正 lifecycle／detached hydrate／Kevin／RNG restore authority 與 fixtures。
- 原 reviewer 發現的 partial-model return、account／runtime 先發布後綁 guard、subclass guard override 與 retired RNG restore 缺口均保留為修復歷史；目前 source 已按 ADR 修正。L1/L2 定向測試結果分開記錄：L2 48/48；L1 RNG 修正後相關三類 27/27。
- `UserAccount` 只在 facade 綁定 owner restore guard；它的 `AccountLedger` 是 private，restore 透過 facade guard／lifecycle 邊界呼叫。ledger 本身沒有 model guard，standalone ledger 行為不變；現有 source 未發現 model-owned ledger 公開 alias 或 restore 直達路徑。
- D2.3 正式 Schema 2 restore／publish gate 及相關 persistence gate 仍 **Pending／fail closed**，AC11 歷史 V1 provenance 仍 **PARTIAL**；L1/L2 PASS 不會自動開啟存檔功能。若 rollback 恢復 partial model／guard 未綁 publication／可 override owner guard 的狀態，必須撤銷相應 PASS 並維持 fail closed。
- 決策、rollback 與 reopen trigger 見 [3B.8D restore guard ADR](adr-lao-wang-depth-v2-continuation-3b8d.md) 的「Model bootstrap 與 child restore guard 安全發布增補」及「Model 繼承邊界與 bootstrap cleanup 增補」。

## 2.46 Phase 3B.9D.3 Black Shark 第二位新聞反應者（2026-11-06；Engineering Gate PASS；G-09 仍部分）

- 新 News Sandbox 場次的 Black Shark 自首 tick 使用 `GOAL_AWARE`；只消費綁定自身、已送達的 typed News。News 僅佐證既有非 News primary Goal evidence，不單獨建立、切換或失效 Goal；不讀 WorldEvent truth，不新增 75% cap。
- 新聞經 actor-local Evidence 與 News-aware Belief timing entry point，走既有 Goal／Risk／OrderIntent／OrderBook。一次性 `PUBLIC_NEWS` score 依 logical elapsed ticks 使用 0.975 retention；stale=16／retire=64 依絕對 delivery age。延遲 News 保留 delivery timestamps，age≥16 不進入 Belief；混合流動性 aggregate 仍依最後 Evidence 類別衰減，沒有逐則 News 獨立到期。
- 8 個定向 Maven 測試類別 **37/37 通過**，覆蓋 retention／stale／retire、delayed News、legacy non-News 相容、recipient／tuple policy、同 seed delivery 前後 decision trace、Risk／OrderBook 與 Kevin D.2 regression；`git diff --check` exit 0。未跑 full suite、long-run 或 native UI。
- Terra Max 整 Phase re-review：**PASS，無未解 P0／P1／P2／P3**。News exact continuation、Career、其他 NPC reaction 與原生 UI 尚未完成；G-09 仍部分／有風險。完整 AC、rollback 與殘餘風險見 [D.3 Phase Spec](../implementation/PHASE_3B_9D_3_BLACK_SHARK_NEWS_REACTION_SPEC.md) 與 [D.3 implementation report](../implementation/PHASE_3B_9D_3_BLACK_SHARK_NEWS_REACTION_REPORT.md)。

## 2.47 Phase 3B.10 E3A.6 Career core mechanism probe（2026-11-11）

- `GameSessionRuntime` 現有 root/model lifecycle lock 下增加 generation-bound expectation，精確綁 Career day snapshot（day／phase／phase epoch／completed ticks／freeze state）與 simulation tick；執行時比對，過期日／階段／步數拒絕。
- `OrderBook` core probe 先取得 engine lock，再取得 account exclusive gate；拒絕 frozen／close-in-progress／IN_DOUBT／authoritative publication failure／non-empty admission receipt／non-quiescent／checkpoint-pending。close root、stale root expectation、wrong thread/book/generation、空簿 participant inventory 與非空 working-order detached state 均有定向證據；pending rejection 後以另一執行緒確認 OrderBook/account gate 可用。
- read-to-write 同執行緒 gate upgrade 會即時拒絕，不會在持 shared lease 時卡住。
- 定向 capture/account/persistence/lifecycle 矩陣 **35 tests PASS**；V2 save gate 與 News lifecycle 相容性 **12 tests PASS**；News 與 G-06 latch 未解除。獨立 Terra Max re-review **PASS，無未解 P0／P1**。
- Residual P2：exclusive lease 成功取得後的 probe 組裝中途故障尚未動態注入，釋鎖目前由 try-with-resources/finally 靜態確認。此 PASS 僅涵蓋 E3A.6 局部 probe，不代表 E3A 完成、full continuation 或 Career 存讀可用。
- **接下來仍缺：**E3A 完成 active owner/runtime alias inventory 與全部 admission。原九類定向回歸矩陣為 56/56；依複審修正後，persistence gate 4/4、alias guard 3/3 分別重跑通過，獨立複審 PASS、無未解 P0/P1/P2/P3。新增定向證據確認 repository spy 在 capability preflight 停止，既有 save directory entries 與 slot bytes 在拒絕後不變；未執行 OS-level filesystem syscall trace，也不涵蓋其餘 raw information aliases。E3B 建 Career stable IDs、exact immutable DTO／完整歷史與 owner frames；E3C 完成 Windows strict durability、trusted restore/publish 與 durable close checkpoints；E4 接 Career 啟動、盤前盤後查詢、下一日及 20–30 日循環，並先完成 Career event source／生成頻率等產品決策。現有 `GameMode` 沒有 Career，正式入口仍呼叫 `createProductionSession`，所以尚不能從應用正式啟動 Career。
- 原生 UI acceptance 依使用者要求留到玩法完成後；目前主要阻塞是 Career runtime／存續循環，不是 UI。

## 2.48 Phase 3B.10 Career direct market-state alias guard（2026-11-11；部分）

- 2026-11-12 E3A.7 Gate A quote-only slice: `StockMarketModel.captureStockSnapshot()` reuses the existing immutable `StockSnapshot` under the model lifecycle boundary; `PublicMarketFactProvider` and `FormalTradingQueryFacade` no longer read quote scalars through live `getStock()`. Maven compile passed. This does not migrate OrderBook depth, tick-size, event or participant data, does not close the raw Stock alias generally, and does not change E3A.7's `PENDING` status.
- 2026-11-12 E3A.7 Main Force stock-read slice: `manageOutdatedOrders()` migrated to the constructor-injected Stock for Career while GENERAL/Legacy/Sandbox kept the existing model getter. At that child Phase's completion, `getStock()` remained open for OrderBook, GameSessionRuntime, and other consumers; the later OrderBook and runtime slices are recorded below. Focused Career/Legacy maintenance tests plus the Main Force target-price test passed 6/6; independent review found no P0–P3. The child is `DONE_WITH_RESIDUAL_RISK`. See `../implementation/PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_STOCK_READ_BOUNDARY.md`; this does not complete Gate A.
- 2026-11-12 E3A.7 runtime symbol-read slice: a Career-only String query supplies the six active/root-claim `GameSessionRuntime` symbol reads; GENERAL keeps the old getter and detached RESTORING publish remains unchanged. Three targeted classes passed 23/23; independent review found no P0/P1/P3 and recorded a P2 residual for per-projection symbol assertions. At that child Phase's completion, OrderBook price paths and other consumers still required the raw owner alias; the following OrderBook slices migrated those price paths. See `../implementation/PHASE_3B_10_E3A_7_CAREER_RUNTIME_STOCK_SYMBOL_READ_MIGRATION.md`.
- 2026-11-12 E3A.7 OrderBook read slice: at that child Phase's completion, Career `getCurrentStockPrice()` and market-order reference reads used a model-issued exact-book scalar reader while committed price writes remained unchanged. Alias/capability tests passed 8/8; Terra Max review passed with one P2 residual because the market-order test does not assert the slippage effect of a changed reference price. The later committed-write slice is recorded below. The read-only capability does not authorize price writes or close `getStock()`. See `../implementation/PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_STOCK_PRICE_READ_CAPABILITY.md`.
- 2026-11-12 E3A.7 OrderBook committed-write slice: Career `applyBookFillLocked(...)` uses a separate exact-book writer while the quote reader remains read-only. The existing `Stock.setPrice()` receipt/lock guard, null-owner no-op, post-commit freeze route, and non-Career Stock routing are preserved; four scoped test classes passed 39/39, including an actual Career player market-buy receipt fill. Terra Max review found no P0/P1/P2; its P3 historical-wording suggestion was fixed. At that child Phase's completion the raw `getStock()` alias remained open for other consumers; the subsequent getter-closure child is recorded below. See `../implementation/PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_COMMITTED_PRICE_WRITE_CAPABILITY.md`.
- 2026-11-12 E3A.7 Career Stock owner alias closure: public `getStock()` now rejects the fixed Career route before returning the live owner. Legacy/News Sandbox identity is directly asserted; detached RESTORING getter use and Stock isolation are exercised but repeated-getter identity is not directly compared. GENERAL/NEW_PRODUCTION/null identity cases remain source-only. The 11-class focused selection passed 64/64. Terra Max review found no P0/P1 and recorded the compatibility-evidence gap. At that child Phase's validation point, `StockMarketModelCareerCloseTest` had seven fixture/raw-history errors unrelated to the new getter guard; the later E2 fixture follow-up restored 9/9. Full-suite/UI checks were not run. This closes this alias only and does not complete Gate A/B or overall playability. See `../implementation/PHASE_3B_10_E3A_7_CAREER_STOCK_GETTER_FAIL_CLOSED.md` and `../implementation/PHASE_3B_10_E2_CAREER_CLOSE_TEST_FIXTURE_COMPATIBILITY.md`.
- 2026-11-12 E3A.7 product gate: the user adopted the Architect's full seven-rule proposal in `adr-career-information-boundary-e3a7.md`. This resolves those product choices but does not close Gate A or authorize Gate B; public depth/tape availability, named activity sourcing, roster projection, event disclosure and sensitive-log routing still require implementation evidence.

- 2026-11-12 E3A.7 privacy boundary: Career `PlayerTradeHistoryFacts` strips both participant names; formal player history and attachable research evidence use `UNKNOWN`, matching the adopted rule that actual trade counterparties are not identified. Legacy／Sandbox keep their existing unverified labels. `StockMarketModelCareerTradeHistoryPrivacyTest`, `FormalTradingQueryFacadeTest`, and `GameSessionRuntimePlayerResearchTest` passed 15/15, covering Career value preservation and Legacy/Sandbox compatibility. This slice does not implement the separate rebuttable named-activity inference from public traces and does not close remaining raw transaction consumers or listener aliases.

- `StockMarketModel.getStock()` 曾公開允許直接呼叫 `Stock.setPrice/setVolume`，繞過 OrderBook 撮合；Career 現拒絕此 getter，且 model-owned Stock setters 要求 model lifecycle、OrderBook engine lock 與有效的 market-state admission receipt。
- `getMarketAnalyzer()` 曾允許直接呼叫 `addPrice/addTransaction`；Career 現要求 model lifecycle 與有效交易 receipt，既有同步 committed-trade publication 保留此 admission。
- `NamedAgentAdapter.getDelegate/getAccount` 曾讓 `getNamedActors/getNamedActor/ActorIdentityResolver` 外洩 raw Trader/account；Career model 在 OrderBook 完成 initialization inventory check 後綁定 guard，之後呼叫兩個 alias 會拒絕。公開 identity metadata 仍可讀。
- Career 對 `getMainForce()`、market-maker/noise/institutional/retail actor roster getters 已拒絕直接取用；其餘 Main Force 決策／下單／設定／RNG 入口仍要求有效 decision receipt，成交更新 hook 要求 transaction receipt。`getOrderBook()` 仍可由工作委託取得 Trader 引用，故整體 NPC owner 邊界仍未封閉。
- Career 對 `getMainForce()`、四個 actor roster getter、`getBlackSharkRuntimeForVerification()`、`getYongshengRuntimeForVerification()`、`getLaoWangRuntime()` 與 `getKevinGoalCoordinator()` 的呼叫現一律拒絕；Legacy／Sandbox 路徑保留。`StockMarketModelCareerAliasGuardTest` 直接驗證九個 Career 拒絕與 News Sandbox 相容性。
- 原九類定向回歸矩陣 56/56 通過；複審修正後 `GameSessionPersistenceCareerGateTest` 4/4、`StockMarketModelCareerAliasGuardTest` 3/3 分別重跑通過。六種服務操作的拒絕堆疊來自 capability preflight，Career getter guard 覆蓋 Legacy Kevin Optional 有值及 News Sandbox／Legacy 存取相容。獨立複審 PASS，無未解 P0/P1/P2/P3；未證明完整 filesystem touch／slot-bytes 不變。不能視為全部 raw alias、owner inventory 或 E3A 完成。
- Remaining raw-owner work as of 2026-11-12: inventory and migrate or deny the mutable player strategy fields reachable through `getOrderBook()`／`getUserInvestor()`, `getTraderSnapshots()` whole-market account projections, remaining identity/resolver and research/intelligence/history owners, and live session／`ModelListener` callbacks. Career full/recent raw transaction history getters, attribution queries, raw `TransactionListener` registration/dispatch, `currentModel()`, and caller-supplied `withCurrentSession(Function)` callbacks now fail closed; see the Gate A updates in §2.49 and the lifecycle slice below. Legacy `ModelListener` and global `MarketLogger` still expose private Main Force accounting/cost information and need an explicit Career boundary. Lao Wang exact continuation, RNG snapshots and retail aggregate account data must not become ordinary Career queries. Trusted consumers must use approved public-market, player-private and typed-event projections before remaining owner aliases are closed. Career actual trade counterparties remain `UNKNOWN`; named activity is only a rebuttable inference from public traces. Existing typed player depth/working-order queries, bounded player trade projection and `PublicMarketFactProvider` facts remain in place. `TransactionHistoryViewer` still calls the raw-history API, which Career currently rejects; migrate this consumer before enabling that Career view. Stock/MarketAnalyzer admission-receipt behavior has targeted evidence, while receipt thread/in-flight/epoch/purpose variants and remaining mutation paths are still unverified. Career persistence remains fail closed; E3A.7 is not complete.

## 2.49 E3A.7 adopted public-information contract and typed listener progress (2026-11-12; Gate A partial)

- Status reconciliation: §2.48 and the MainView/owner-alias paragraphs below that list `getUserInvestor()` as open describe the state before the player-strategy alias slice; those getter references are historical and superseded by the current-state note below. Career `getOrderBook()` denial is tracked separately in §2.59; remaining Controller/View consumers are gated and other raw aliases remain open.

- The user adopted the Architect's complete seven-rule proposal in `adr-career-information-boundary-e3a7.md`. Career player trade counterparties are `UNKNOWN`; named activity may only be inferred rebuttably from public traces. Depth sides, bounded tape, event availability, roster scope, and Career log fields now have approved product semantics.
- Current-state follow-up: `StockMarketModel.getUserInvestor()` now denies Career access to the live player `PersonalAI`; typed player account and trade routes remain the supported path. This child slice compiled and passed source-callsite review, but behavior/Legacy/Sandbox compatibility evidence is still pending. Career `getOrderBook()` is separately denied per §2.59; its remaining Career-ineligible consumers stay gated.
- Terra Max static review of the player-strategy alias slice found no unresolved P0/P1/P2/P3; no behavior tests were run, so the slice remains `PENDING_ACCEPTANCE`. Existing raw-history calls in some Career close/lifecycle fixtures remain a separate unverified compatibility issue.
- Career `StockMarketModel.getImportantActorRegistry()`, `getActorIdentityResolver()`, `getNamedActors()` and `getNamedActor(String)` now reject before returning identity-bearing objects; the Career branch of `capturePublicParticipantFacts()` still returns only the approved static roster. Compile/source checks passed; Terra Max review found no unresolved P0/P1/P2/P3 within the four-getter slice. Career denial, Legacy／Sandbox behavior and detached restore compatibility remain unverified, so the child Phase is `PENDING_ACCEPTANCE`. The separate static factory risk and compatibility decision are recorded below. Other owner aliases remain open.
- 2026-11-12 Architect decision and implementation: `ImportantActorRegistry.defaults()` is retained as an unconditional tombstone, and model construction now uses a private-constructor-issued, single-use capability factory for the same six descriptors. No current player-facing callsite leak was confirmed. Direct Legacy callers of the static method lose runtime behavior while model getters remain the supported compatible path. `mvn -q -DskipTests test-compile`, source checks and `git diff --check` passed; Terra Max review found no unresolved P0/P1/P2/P3 and did not rerun build/tests. No JUnit ran. The child Phase remains `PENDING_ACCEPTANCE` pending behavior acceptance; this is a partial Gate A endpoint only, not overall E3A.7 closure.
- Model-owned typed projections now cover quote snapshots, public depth/tick, bounded public trade facts, event facts, indicators, participant roster, formal player account, player orders, and player trade history. Public order-book and event inputs no longer require the provider to access raw `OrderBook`/event-engine owners; these projections do not close unrelated aliases.
- The controller's fill/tape listener now receives scalar `PublicMarketTradeFacts.TradeSample` values and typed public order-book facts. Career no longer dispatches raw `TransactionListener` callbacks; Legacy／Sandbox retain that behavior. The view's in/out accumulator receives direction/volume scalars on this route. Career keeps the trade row when its direction-relevant best quote is absent, marks slippage unavailable, excludes it from the average, and never substitutes trade price as quote.
- This slice's `mvn -q -DskipTests compile` passed. No tests or native UI/runtime checks were run for this listener migration.
- Independent Terra Max review accepted the increment as partial Gate A progress, with no P0/P1 and one P2 for absent targeted evidence of Career raw-listener suppression, Legacy／Sandbox compatibility, and unavailable-slippage averaging. The P2 remains open because this slice did not run tests.
- Follow-up endpoint migration (2026-11-12): the Main Force strategy now consumes its recent in/out, tape-speed and imbalance signal through model-owned scalar metrics; no raw `Transaction` leaves the model on this path. Career full/recent history getters, attribution queries and raw listener registration now fail closed, while Legacy／Sandbox preserve raw access. The history window and snapshot service remain coded against these APIs; model/session aliases and other owners remain. Gate B remains closed; E3A.7 remains `PENDING`. Compile passed; behavior and runtime checks were not run.
- `MainView.refreshMarketStats()` now reads bounded typed public trade facts and distinguishes unavailable data; it no longer queries raw transaction history directly. TPS/VPS/imbalance still come from model-owned scalar aggregators that read the journal internally but return no `Transaction` objects. Gate A remains open: `TransactionHistoryViewer` still calls raw history, which Career access currently rejects; migrate the consumer before enabling its Career view. `getTraderSnapshots()`／`getUserInvestor()` owner paths, mutable `ModelListener` dispatch, `currentModel()`／live session-listener aliases and sensitive logger/diagnostic routes still need explicit migration or Career denial. Career `getOrderBook()` denies the getter but its OrderViewer, slippage and matching-engine callers remain gated per §2.59. Career `withCurrentSession(Function)` and general `withSessionLifecycle(Supplier)` are now denied as described in the lifecycle slice below. Career save/load/restore/publish remains fail closed, and the application has no formal Career launch mode. E3A.7 remains `PENDING`; Gate B stays closed.
- 2026-11-12 lifecycle callback slice (acceptance update 2026-11-13): Career `StockMarketModel.withSessionLifecycle(Supplier)` and both public `GameSessionRuntime.withCurrentSession(Function)` overloads reject caller callbacks before execution; the two root overloads use the immutable Career information route. Root-owned tick/query/research/trade/speed/policy/route operations use a private helper and one-use root/model/generation/thread/use permit. Only the close-time player-trade route detach can use the RETIRED-purpose permit. Focused acceptance passed: Career callback boundary 5/5; shutdown/RETIRED detach and constructor-claim cases 7/7; permit wrong-model/generation/thread, closure-exception reuse, and RETIRED-root ACTIVE denial 5/5; representative typed operation 1/1; Legacy publish plus schema-2 detached restore 18/18; validation-only schema-2 publish core 11/11. Source reconciliation confirmed the one private bridge helper, sole RETIRED-purpose detach callsite, ACTIVE-purpose remaining calls, claim/revoke path, and consumer invocation outside root/model locks. Independent Terra Max reviews found no P0–P3. The child Phase is `DONE_WITH_RESIDUAL_RISK`; the helper matrix, real async delivery race, publish-driven generation mismatch, Career-origin permit behavior, and workspace-external callers remain unverified. `GameSessionRuntime.java` is untracked and `StockMarketModel.java` contains extensive pre-existing changes, so Git HEAD alone cannot reconstruct full pre-edit parity/scope. Raw aliases, listeners, diagnostics, formal Career launch and remaining Gate A work stay open; E3A.7 remains `PENDING`, Gate B closed.
- 2026-11-12 Controller policy query slice: added `GameSessionRuntime.isCurrentSessionNewsSandbox()` as a fixed-purpose boolean query through the private root-owned lifecycle helper; it reads the private final session policy through `StockMarketModel.isNewsSandboxSessionPolicy()` (a new final accessor), avoiding virtual dispatch under root/model locks while retaining the old overridable getter for existing callers. `StockMarketController` constructor and `applyGameMode()` now use the query. No Career roster, strategy, UI mode or event configuration was changed. The adopted addendum in `adr-career-model-lifecycle-callback-boundary-e3a7.md` records that external subclass overrides of the old getter no longer affect these two reads; no repository override was found, while workspace-external compatibility remains unknown. `mvn -q -DskipTests compile`, source checks and `git diff --check` passed; Terra Max static review found no unresolved P0–P3. Behavior tests were not run, so the slice remains `PENDING_ACCEPTANCE` and does not close the other four Controller callback sites, `currentModel()` or other raw aliases. Runtime was untracked and Controller/Model had extensive dirty changes, so Git HEAD alone cannot reconstruct full pre-edit parity; Controller mixed line-ending provenance is also unknown. E3A.7 remains `PENDING`; Gate B stays closed.
- 2026-11-12 Career MainForce decision-factor outlet: the model now fixes a private Career-vs-general diagnostic route from initial constructor origin. The two LIFT/SELL factor records are detached into a model-lifetime 256-entry private Career buffer; capacity/invalid-value/recoverable non-fatal append failures mark incomplete, with no general fallback. `VirtualMachineError`/`ThreadDeath` propagate and have no continuation guarantee. Legacy/Sandbox continue through the existing Desktop CSV logger. `mvn -q -DskipTests compile`, scoped source checks and `git diff --check` passed after the error-boundary correction. No tests ran; CSV compatibility, runtime append/overflow and trade-side-effect behavior remain unverified, so [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_DECISION_FACTOR_DIAGNOSTICS.md) is `PENDING_ACCEPTANCE`. MainForce MarketLogger/LogicAudit, other actor/model logs, OrderBook asynchronous logs, ModelListener, `getTraderSnapshots`, `currentModel` and the other raw aliases remain open; E3A.7 Gate A/B and Career launch remain incomplete.
- 2026-11-12 Career MainForce `MarketLogger` source route: all 66 MainForce calls now pass through an actor-instance facade bound to the injected model. Career records bounded text in a separate private 256-entry sink; Legacy/Sandbox retain the singleton API and its throttle parameters. Production compile/source/diff checks passed; no tests ran, so runtime parity and overflow behavior remain unverified and [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_MARKET_LOGGER_ROUTE.md) is `PENDING_ACCEPTANCE`. MainForce `LogicAudit`, other actor/model logs, OrderBook asynchronous logs, ModelListener, raw aliases, Gate A/B and Career launch remain incomplete.
- 2026-11-12 Career MainForce `LogicAudit` source route: all 15 MainForce `LogicAudit.info` producers now use an instance helper and Career-private bounded audit sink. Career avoids `LogicAudit.init()` and its Desktop file/console fallback; Legacy/Sandbox retain the existing synchronous API. Production compile/source checks passed; no tests ran, so dynamic parity and sink failure/overflow remain unverified and [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_LOGIC_AUDIT_ROUTE.md) is `PENDING_ACCEPTANCE`. `StockMarketModel`／`MarketBehavior` audit, other logs, ModelListener, raw aliases, Gate A/B and Career launch remain incomplete.
- 2026-11-12 Career model/MarketBehavior `LogicAudit` route: the three StockMarketModel inventory calls and three MarketBehavior start/cancel calls now use a private bounded sink; Career avoids global file/console initialization, and MarketBehavior requires exact membership in the model's maker roster. Legacy/Sandbox retain `LogicAudit.info/warn`. Compile/source checks passed; no tests ran, so runtime parity and sink/identity edge behavior remain unverified and [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_MODEL_MARKET_BEHAVIOR_LOGIC_AUDIT_ROUTE.md) is `PENDING_ACCEPTANCE`. `StockMarketModel`／`MarketBehavior` MarketLogger, other logs, ModelListener, raw aliases, Gate A/B and Career launch remain incomplete.
- 2026-11-12 Career `StockMarketModel` MarketLogger route: all 41 model-owned producers use a model-instance facade; Career routes bounded level/category/message text to a private 256-entry sink, including a class/message-only `Throwable` summary without stack retention. `MarketLogger.getInstance()` is resolved lazily only on GENERAL routes. Legacy/Sandbox retain singleton overloads, and five MainForce GENERAL delegates remain direct. Production compile and source checks passed; independent Reviewer re-review found no P0–P3 and resolved the eager singleton P2. No tests ran, so runtime parity and buffer overflow/error behavior remain unverified. The `validateMarketInventory()` MarketLogger mismatch output is among the 41 routed producers; other actor/MarketBehavior outputs, ModelListener and raw aliases remain open. Existing static logger fields in other actor classes may still initialize the general logger in Career. See [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_STOCK_MARKET_MODEL_MARKET_LOGGER_ROUTE.md); Gate A/B and Career launch are still incomplete.

### 2026-11-13 E3A.7 Gate A acceptance progress

- Career owner-bootstrap acceptance: the positive construction/OrderBook smoke passed **1/1**, the permit/map/compatibility acceptance class passed **5/5**, and the trade-notification suite passed **7/7**, including a matched NoiseTrader fill through Career owner dispatch. Independent review found no unresolved P0/P1/P2; [the owner-bootstrap child](../implementation/PHASE_3B_10_E3A_7_OWNER_BOOTSTRAP_VALIDATION.md) is `DONE_WITH_RESIDUAL_RISK`. Real constructor-failure cleanup, individual malformed-owner variants, organic tick liquidity, and independent reconstruction of all pre-change owner checks remain residuals. This does not complete Gate A, Gate B, or E3A.7.
- Lifecycle permit 的定向負向測試 `CareerCapturePermitTest` 通過 **2/2**，覆蓋錯誤 book/thread/generation、重用與 pending-gate rejection 後消耗。這不驗證 public root callback、RETIRED detach 或 Legacy／Sandbox／detached-restore 相容性；lifecycle child Phase 仍 `PENDING_ACCEPTANCE`，Gate A 仍未完成。
- `GameSessionRuntimeCareerCallbackBoundaryTest` 通過 **4/4**：Career 兩個 root callback 均在外部程式執行前拒絕；Career、Legacy／News Sandbox root overload 均保留 null-first；Legacy／News Sandbox 非 null callback 可用，Legacy stale-generation 先於 callback 拒絕。該次測試未涵蓋 RETIRED detach；detached-restore／publish 仍未驗證，lifecycle child Phase 維持 `PENDING_ACCEPTANCE`。
- 同一 callback 測試類加入 Career model `withSessionLifecycle(Supplier)` 非 null 拒絕案例後通過 **5/5**，確認 supplied code 不執行；來源檢查確認固定 Career origin guard 位於 lifecycle lock 前。沒有動態觀察 lock acquisition；其他 permit/lifecycle AC 仍 pending。
- RETIRED detach follow-up：`GameSessionRuntimeCareerShutdownTest` 通過 **7/7**。新增測項先建立 Career player-trade route，設定 test-only pending-delivery sentinel，再關閉 root；它確認 detach helper 特有的 `mayBeIncomplete` 副作用、subscription 停用／解除登記、model route 清除及 session `CLOSED`。這是 close-path 行為證據，不涵蓋真實非同步 delivery race。
- Lifecycle restore/publish 相容性定向測試：`GameSessionRuntimePublishTest` **5/5**，涵蓋 Legacy session publish 成功、失敗、過期與競態；`GameSessionSnapshotSchema2ValidationTest` **13/13**，涵蓋 schema-2 detached restore exact state 與 public restore rejection。這為 V1 Legacy publish／schema-2 detached restore 提供證據，沒有測 schema-2 root publish；lifecycle child Phase 仍 `PENDING_ACCEPTANCE`，Gate A 未完成。
- `Schema2PublishValidationTest` 再通過 **11/11**，涵蓋 schema-2 validation-only publish core 的 candidate、generation、failure 與 listener 路徑；這不代表 public Career schema-2 publish 已開啟或通過。V1 Legacy publish／schema-2 detached restore／validation-only core 有定向證據，其他 lifecycle AC 仍 pending。
- `GameSessionRuntimeCareerMutationAdmissionTest` 經 fixture 改走 `runtime.openCareerMarket(generation, day)` 後通過 **1/1**，確認 pending checkpoint 期間 close／advance 拒絕且不改日狀態，解除後命令可成功。這只驗一組 typed root command；完整 permit/helper 呼叫點仍待驗收。
- ACTIVE lifecycle permit acceptance `GameSessionRuntimeCareerLifecyclePermitAcceptanceTest` 初次通過 **2/2**。Test-only reflection 在持有 root lock 時呼叫既有 private issuer；錯誤 model 綁定會先消耗 permit、拒絕且不執行 operation，對綁定 model 重試也拒絕；正確綁定的 operation 丟出 sentinel 後 permit 同樣不可重用。沒有新增 production API/seam；當時 wrong thread/generation/purpose 與完整 lifecycle state coverage 尚未驗證，lifecycle child Phase 維持 `PENDING_ACCEPTANCE`，Gate A 未完成。
- 後續加入合成 generation mismatch permit 後，同一測試類重跑通過 **3/3**：permit 的 root/model/thread 正確，但 generation 設為非 current；bridge 在 callback 前拒絕、消耗 permit，且同一 permit 重試被拒絕。這個 malformed fixture 以 test-only reflection 呼叫既有 private constructor，沒有修改 production；使用一般 GENERAL model 測試共用 root permit boundary，不涵蓋 Career-origin 或 publish 後 generation advancement。當時 wrong thread/purpose 與完整 lifecycle state coverage 尚待驗收；lifecycle child Phase 維持 `PENDING_ACCEPTANCE`，Gate A 未完成。
- 再加入跨執行緒案例後，同一定向測試類當時通過 **4/4**：發證 thread 在 root lock 下取得 permit 後釋放鎖；worker 持有 root lock 呼叫 bridge 時被拒絕，callback 未執行；原 thread 重試也遭 consumed-permit 拒絕。這是共用 GENERAL root permit 的 thread-binding 證據，不涵蓋非同步 trade-delivery race。該時點 purpose 與其他 lifecycle state 尚未全驗；後續 5/5 加入一個合成 RETIRED-root rejection，lifecycle child Phase 仍為 `PENDING_ACCEPTANCE`，Gate A 未完成。
- 加入 RETIRED-root ACTIVE permit 負向案例後，同一測試類通過 **5/5**：test-only reflection 在持 root lock 時將 root state 設成 `RETIRED`，並確認 model 仍 open／未 retired。正確綁定的 ACTIVE permit 在 callback 前被 root state gate 拒絕，已消耗且重試失敗。這是合成 state fixture，不代表實際 shutdown transition／detach race；其他 lifecycle state 與 permit purpose 仍待驗，child Phase 為 `PENDING_ACCEPTANCE`，Gate A 未完成。
- Formal Trading root snapshot/workspace queries now have targeted Career, GENERAL, and News Sandbox evidence: the two scoped test classes passed 9/9, and independent Terra Max review found no P0–P3. The child Phase is `DONE_WITH_RESIDUAL_RISK`; one-sided unavailable and concurrency stress remain unverified. This is a fixed-query slice only and does not close Gate A.
- Career player-trade notification has targeted model/lifecycle/manager evidence: 19/19 tests passed, including bounded-queue rejection and manager incomplete-status supplier checks; AC6 Terra Max re-review found no P0–P3 after fixing a test-evidence P2. The child Phase remains `PENDING_ACCEPTANCE` because controller Career/Legacy/Sandbox branching and cross-generation publication are not dynamically verified. Synthetic identity/self-trade projection is not evidence of real OrderBook self-trading. Career publish/swap remains closed.

## Career root shutdown owner gap (2026-11-13)

- The accepted [root-owned shutdown ADR](adr-career-root-owned-shutdown.md) is implemented by [E3A Career root shutdown Phase](../implementation/PHASE_3B_10_E3A_CAREER_ROOT_SHUTDOWN_OWNERSHIP.md): root-owned Career aliases reject direct retirement/close; the root uses a dedicated one-use permit and exclusive gate admission; constructor failure cleans only its own claim; incomplete cleanup remains `RETIRED` and re-reports the failure. Focused shutdown/gate/Legacy publish tests pass 22/22; Terra Max independent review passed with no unresolved P0/P1/P2. CareerClose/CareerLifecycle fixtures now open root-owned sessions through the runtime route; their focused run passed 20/20 (9/9 and 11/11). This closes the stale setup and direct lifecycle owner gaps only; E3A, Career persistence, and playable-loop completion remain open.

## 2.50 Career MarketBehavior MarketLogger route (2026-11-12; Gate A partial)

- This supersedes the §2.49 snapshot that listed `MarketBehavior` ordinary MarketLogger output as open. Its 92 producers now use an actor-instance facade and the model's constructor-fixed diagnostic route. Career stores bounded level/category/message data in a private 256-entry model-lifetime sink; 44 debug, 15 info, 9 warn and 24 error callsites remain in the same order and use the same method arguments on General routes.
- `MarketBehavior` owner is fixed by its constructor-injected model. The model writer checks that exact model identity, not roster membership, so initial account diagnostics emitted during construction (before `marketMakers.add`) can route privately. This does not modify the separate LogicAudit roster check. The actor's eager static `MarketLogger` field is removed; null-model constructors and General sessions still use the same singleton API.
- Production `mvn -q -DskipTests compile` and source checks (92 actor callsites with the expected level counts; no static logger field in `MarketBehavior`) passed. Independent Reviewer found no P0–P3. No tests ran; general parity, constructor routing, overflow and append-failure behavior remain unverified. The child Phase stays `PENDING_ACCEPTANCE`.
- Other actor static logger fields may still initialize the global log writer during Career construction. Their producers, OrderBook asynchronous logger, ModelListener, remaining raw aliases, Gate A/B and formal Career launch remain open. See [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_MARKET_BEHAVIOR_MARKET_LOGGER_ROUTE.md).

## 2.51 Career PersonalAI MarketLogger route (2026-11-12; Gate A partial)

- PersonalAI's seven direct MarketLogger producers (info 6, warn 1; all PERSONAL_AI) now use an instance facade bound to the final model captured by its constructor. Career routes bounded text to a private 256-entry sink; Legacy/Sandbox retain the original singleton overloads. The constructor's own initialization message occurs before StockMarketModel.userInvestor assignment and is admitted by exact injected-model identity, not roster membership or the mutable operational model field.
- Production mvn -q -DskipTests compile passed; source checks confirmed 7 direct callsites, one lazy singleton access, no static MarketLogger field, and the owner writer. Independent Reviewer found no P0–P3. No tests ran; dynamic compatibility, overflow, append-failure, and callback behavior remain unverified, so the child Phase is PENDING_ACCEPTANCE.
- RetailInvestorAI's superclass constructor and 118 source producers now have a separate source route, tracked in §2.52; this does not yet prove runtime privacy or compatibility. Other actor logger outlets, OrderBook asynchronous output, ModelListener, raw aliases, Gate A/B and formal Career launch remain open. See the child Phase at ../implementation/PHASE_3B_10_E3A_7_CAREER_PERSONAL_AI_MARKET_LOGGER_ROUTE.md.

## 2.52 Career RetailInvestorAI MarketLogger route (2026-11-12; Gate A partial)

- All 118 RetailInvestorAI-owned MarketLogger callsites now pass through a constructor-owner-bound instance facade. Career stores records in a source-specific private 256-entry sink; Legacy/Sandbox use the same logger levels/overloads and arguments. The one debugThrottled call retains key retail and interval 60,000 ms. The actor's eager static MarketLogger field is removed; only GENERAL/null-owner compatibility paths resolve the singleton.
- The constructor-captured owner identity accepts the initial-cash diagnostic before trading-context binding and roster insertion. PersonalAI's base constructor output uses this RetailInvestorAI sink while PersonalAI's seven own messages remain in their separate sink. logOptionalFailure has 17 instance callers and is no longer static.
- Production compile and source checks passed; no tests ran. Independent Reviewer found no P0–P3. Dynamic Legacy/Sandbox parity, Career privacy, overflow/append failure and callback non-interference remain unverified; the child Phase remains PENDING_ACCEPTANCE.
- Other actor logger sources, OrderBook asynchronous output, ModelListener, raw aliases, Gate A/B and formal Career launch remain open. See ../implementation/PHASE_3B_10_E3A_7_CAREER_RETAIL_INVESTOR_AI_MARKET_LOGGER_ROUTE.md.

## 2.53 MainForce lazy singleton follow-up (2026-11-12; Gate A partial)

- A follow-up source audit found MainForceStrategyWithOrderBook retained an eager static MarketLogger field despite its actor-instance routing. It now uses a lazy accessor only from the no-model GENERAL compatibility helper. After correction, the Maven compile command returned BUILD SUCCESS; a subsequent verbose invocation reported “Nothing to compile,” so the exact source was also compiled with UTF-8 `javac` against `target/classes` into a temporary directory. Source checks confirmed 66 facade callsites and singleton access only through the no-model GENERAL helper. Independent Reviewer re-review found no P0–P3 and cleared the prior compile-structure finding. Tests were not run, so runtime parity remains unverified. Other actor logger outlets and the remainder of E3A.7 remain open.

## 2.54 Career NoiseTraderAI MarketLogger route (2026-11-12; Gate A partial)

- NoiseTraderAI's single strategy-fallback `debugThrottled` producer now routes by its final owning model. Career uses a private bounded 256-entry sink with exact producer identity and throttle-field checks; GENERAL/null-model preserves the original lazy singleton call and arguments. Production compile and source checks passed; independent Reviewer found no P0–P3. Dynamic compatibility/privacy/overflow evidence remains pending. Tests were not run. Other logger sources, OrderBook async output, ModelListener, raw aliases, Gate A/B and Career launch remain open. See `../implementation/PHASE_3B_10_E3A_7_CAREER_NOISE_TRADER_AI_MARKET_LOGGER_ROUTE.md`.

## 2.55 Career ModelListener NPC aggregate isolation (superseded 2026-11-13; Gate A partial)

- Historical implementation skipped Career `onMarketStateChanged` before NPC aggregate reads and preserved the player callback. The 2026-11-13 adopted dispatch-closure decision superseded that contract: Career suppresses the entire public legacy ModelListener list. The current behavior passed targeted callback acceptance **2/2** and indicator sample acceptance **3/3**; see §2.84 and the [dispatch closure child](../implementation/PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE.md).
- This historical child is `SUPERSEDED`, not a separate pending Gate A acceptance. Other listener lifecycle/generation paths, raw aliases, Gate A／B and Career launch remain open as recorded in their current child Phases.

## 2.56 Career Controller NPC-truth consumer isolation (2026-11-12; Gate A partial)

- `StockMarketModel.isCareerInformationRestricted()` exposes only the constructor-fixed information route; it does not use mutable `sessionOrigin`, `isCareerSession()`, event policy or UI mode. `capturePublicParticipantFacts()` now uses this route for the adopted Career static three-name roster.
- `StockMarketController.updateCompetition()` returns before ranking/trader snapshots/Elite status and view update for Career. `onTechnicalIndicatorsUpdated()` keeps formal trading screen and public technical indicators, then returns before retail aggregate, MainForce, retail actor, trader snapshot, or phase reads. Both methods use one captured model reference. `onPriceChanged()` still proceeds from `updateCompetition()` to `evaluateRiskOrders(price)`.
- Production compile and source checks passed; independent Reviewer found no P0–P3. No tests or dynamic callback checks ran. Legacy/Sandbox runtime parity, delayed callback generation safety and UI behavior remain unverified, so the child Phase remains `PENDING_ACCEPTANCE`.
- This does not close the `getTraderSnapshots()` Model getter or make Career Controller constructible. Its constructor still reads retail aggregate funds and the Career-restricted MainForce alias; `onOrderBookChanged()` still consumes live `OrderBook`. See `../implementation/PHASE_3B_10_E3A_7_CAREER_CONTROLLER_NPC_TRUTH_CONSUMER_ISOLATION.md`.

## 2.57 Career trader snapshot getter fail-closed (2026-11-12; Gate A partial)

- `StockMarketModel.getTraderSnapshots()` now rejects the fixed Career information route before reading the stock, actors, accounts or snapshot fields. Legacy/Sandbox continue through the existing snapshot builder.
- Career `capturePublicParticipantFacts()` returns the adopted three-name static roster before reaching the getter; the Controller competition and NPC indicator consumers return before their raw snapshot calls. Production compile/source checks and source-only acceptance for AC 1–6 passed; independent Reviewer found no P0–P3. By Phase scope, no tests ran; dynamic Career denial and Legacy/Sandbox behavior remain unverified. The child is `DONE_WITH_RESIDUAL_RISK`.
- Other raw aliases remain open and Career Controller still cannot start: its constructor reads aggregate retail funds and the guarded MainForce getter, and `onOrderBookChanged()` reads live `OrderBook`. E3A.7 Gate A/B and Career launch remain incomplete. Older dated gap entries that list this getter as open describe the state before §2.57. See `../implementation/PHASE_3B_10_E3A_7_CAREER_TRADER_SNAPSHOTS_FAIL_CLOSED.md`.

## 2.58 Career OrderBook View callback isolation (2026-11-12; Gate A partial)

- `StockMarketController.onOrderBookChanged()` still refreshes the formal trading screen for Career, then returns before reading/passing live `OrderBook` to the legacy order-book View. Legacy/Sandbox preserve the original raw View path and order.
- Production compile/source check passed; independent Reviewer found no P0–P3. No tests, dynamic callback or UI verification ran. Other raw-book consumers and the `getOrderBook()` getter remain open; Career Controller is not launchable. See `../implementation/PHASE_3B_10_E3A_7_CAREER_CONTROLLER_ORDERBOOK_VIEW_CALLBACK_ISOLATION.md`.

## 2.59 Career raw OrderBook getter fail-closed (2026-11-12; Gate A partial)

- `StockMarketModel.getOrderBook()` now rejects the constructor-fixed Career information route before returning the live book; Legacy/Sandbox still receive the same live `OrderBook`. The Controller raw View callback was isolated first, and seven existing Career fixture classes now use a test-only owner accessor. The DIRECT/GENERAL EventPolicy fixture and Legacy lifecycle getter path are unchanged.
- This closes only the model getter alias. Existing production paths for OrderViewer, slippage settings and matching-engine setup still use the raw getter; Career Controller launch and persistence/restore remain gated. No public trusted raw-book accessor was added. See `../implementation/PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_GETTER_FAIL_CLOSED.md`.
- Production and test-source compilation plus scoped source/diff checks passed. Independent Reviewer found no P0–P3. Tests and runtime callback behavior were not run; the getter child Phase is complete with residual behavior/parity risk, while E3A.7 Gate A remains incomplete.

## 2.60 Career OrderBook warning diagnostics route (2026-11-12; Gate A partial)

- All 14 `OrderBook` warning producers now use an instance route. Career writes only bounded category/message scalars to a private 256-entry OrderBook sink; contention, invalid fields, or capacity/write failure marks it incomplete and drops without touching the global logger. GENERAL/null-model books retain the shared async logger through a lazy holder.
- Production compile and source checks passed; Terra Max independent review found no P0/P1 and recorded a P2: if the first GENERAL warning occurs under `engineLock` while both the async holder and `MarketLogger` singleton are uninitialized, it synchronously attempts file initialization and may delay other book operations on a slow filesystem. Tests and runtime logger parity, contention, overflow, append-failure behavior, and timing were not run; this child Phase remains `PENDING_ACCEPTANCE`. Review also records substantial pre-existing dirty changes in `OrderBook.java`, so Git HEAD cannot reconstruct the full pre-Phase source baseline. GENERAL logger-holder initialization failure and post-commit callback interference are also unverified. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_WARNING_DIAGNOSTIC_ROUTE.md).
- This closes only the OrderBook logger outlet. Other E3A.7 raw aliases, listeners, and Career startup remain open. Separately, `OrderBook` can return exception text through `OrderSubmissionResult.failureReason` to callers of the formal command gateway; this is static data-flow evidence, not proof of a Career-triggerable information leak, and remains a follow-up safe-error boundary.

## 2.61 Career `sendInfoMessage()` isolation (2026-11-12; Gate A partial)

- `StockMarketModel.sendInfoMessage()` now returns before EDT scheduling for the immutable Career route; GENERAL keeps the original listener delivery. This blocks arbitrary actor decision/cooldown/settings text sent through that method.
- This does not suppress the separate `addTransaction()` direct `onInfoMessage` trade-summary callback, nor does it close other ModelListener callbacks or the public listener list. Compile/source checks passed and independent Reviewer found no P0–P3; no tests or runtime listener checks ran, so the child Phase remains `PENDING_ACCEPTANCE`. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_SEND_INFO_MESSAGE_ISOLATION.md).

## 2.62 Career retail aggregate getters fail-closed (2026-11-12; Gate A partial)

- `getAverageRetailCash()` and `getAverageRetailStocks()` now reject the immutable Career route before iterating NPC retail actors or reading their accounts; Legacy/Sandbox keep their original calculations. Compile/source checks passed and independent Reviewer found no P0–P3; no tests or dynamic Legacy/Sandbox calls ran, so the child Phase remains `PENDING_ACCEPTANCE`.
- Controller indicator callbacks and Career aggregate listener dispatch were isolated before this getter guard. The Career Controller constructor still calls `getAverageRetailCash()` and therefore fails closed; this Phase does not migrate the Controller or make it Career-launchable. No test-source callsites were found. Other getters and Career persistence remain open; see [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_RETAIL_AGGREGATE_GETTERS_FAIL_CLOSED.md).

## 2.63 Career raw Transaction listener fixed-route dispatch (2026-11-12; Gate A partial)

- `notifyTransactionAdded()` now gates raw `TransactionListener` delivery on the immutable Career information route, so a mutable session-origin transition cannot make Career dispatch a live `Transaction`. The typed `PublicMarketTradeListener` projection and direct public trade-summary `onInfoMessage` path are unchanged.
- This closes only the raw listener dispatch condition. Registration, listener lifecycle/generation, raw history and attribution getters, other ModelListener callbacks, and Career launch/persistence remain open. The later transaction acceptance Phase injected a test-only Career listener sentinel, preserved the GENERAL/News Sandbox typed → raw → summary order, and passed the three targeted classes 22/22; independent review found no unresolved P0–P3. Fixed-route behavior under `sessionOrigin` mutation remains source-backed, and the test source is untracked. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_LISTENER_FIXED_ROUTE.md) and [the acceptance follow-up](../implementation/PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE.md).

## 2.64 Career raw transaction access fixed route (2026-11-12; Gate A partial)

- `assertRawTransactionAccessAvailable()` now denies raw transaction listener registration, complete/recent journal reads, and transaction-attribution reads using the immutable Career information route. GENERAL/Legacy/Sandbox callers retain their prior access.
- This does not add a Career-safe substitute or close other model aliases, lifecycle callbacks, persistence, or Career launch. The acceptance follow-up confirms all five Career raw APIs reject, Career close/lifecycle fixtures use test-only history access, and GENERAL/News Sandbox preserve history/attribution/listener behavior; the three targeted classes passed 22/22 and independent review found no unresolved findings. Residual evidence limits are that `sessionOrigin` mutation was not dynamically injected and untracked test sources have no Git-reconstructable baseline. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_FIXED_ROUTE.md) and [the acceptance follow-up](../implementation/PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE.md).

## 2.65 Career `currentModel()` live alias denial (2026-11-12; Gate A partial)

- `GameSessionRuntime.currentModel()` now captures the current model under the existing lifecycle lock and rejects the immutable Career information route before returning it. GENERAL/Legacy/Sandbox retain the existing model reference behavior.
- Both legacy Controller constructors that accept a model reject Career before creating a root runtime; the existing-runtime constructor does not close or mutate a Career runtime. The deprecated public-intelligence adapter has no production callsites and its Career read now fails closed through this getter.
- Production and test-source compilation plus source checks passed. A later source-only review mapped AC 1–6 to current source/callsites; Terra Max independent review found no unresolved P0–P3, so the child is `DONE_WITH_RESIDUAL_RISK`. Tests were not run; runtime denial, non-Career compatibility, Controller root/scheduler side effects, and deprecated adapter behavior remain unverified. Career Controller launch, session publication aliases, other raw routes, E3A.7 Gate A/B and persistence remain incomplete. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_CURRENT_MODEL_FAIL_CLOSED.md).

### E3A.7 current-state correction

- Earlier dated entries in §2.49 and the MainForce/controller follow-ups that list `currentModel()` as still open predate §2.65. The getter now denies Career; this does not close session publication callbacks, controller injection, or the rest of E3A.7.

## 2.66 Career owner getter fixed-route denial (2026-11-12; Gate A partial)

- `rejectCareerNpcOwnerAlias()` now checks the constructor-fixed `isCareerInformationRestricted()` route for the registry, resolver, named-actor, actor-runtime and NPC-owner getters it protects. `getUserInvestor()` uses that same fixed route before returning the mutable player-strategy owner.
- GENERAL／Legacy／Sandbox and detached restore getter paths remain structurally unchanged. Production compile and targeted source checks passed; independent Reviewer found no P0–P3. Tests and dynamic compatibility were not run, so the child Phase is `PENDING_ACCEPTANCE`. `StockMarketModel.java` has existing dirty hunks that prevent reconstructing a clean before/after diff from Git HEAD alone.
- This supersedes earlier §2.49 and owner-inventory status text that listed these getter routes as still open. It closes only the mutable-origin bypass for these owner getters; other raw aliases, listeners, diagnostics, Gate A／B and Career launch remain incomplete. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_OWNER_ALIAS_FIXED_ROUTE.md).

## 2.67 Career retail strategy continuation alias denial (2026-11-12; Gate A partial)

- `getRetailBotStrategyForSnapshot(Trader)` now rejects the fixed Career route before inspecting a caller-supplied actor or returning its model-owned strategy. Its repository production callers remain the Legacy snapshot capture/restore seams; Career persistence remains fail closed.
- Production compile and source-callsite checks passed; independent Reviewer found no P0–P3. Tests and dynamic Legacy／Sandbox／restore behavior were not run, so the child Phase is `PENDING_ACCEPTANCE`.
- Career exact strategy continuation still needs a future trusted E3B／E3C DTO route. This closes one snapshot owner alias only; Gate A／B, Career launch and E4 remain incomplete. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_RETAIL_STRATEGY_SNAPSHOT_ALIAS.md).

## 2.68 Career raw session-listener registration denial (2026-11-12; Gate A partial)

- `GameSessionRuntime.addSessionListener()` preserves its null validation, then rejects the fixed Career route before listener insertion because the callback contract carries old/new live models. Legacy／Sandbox／restored Legacy registrations retain the existing path.
- Production compile/source checks and AC 1–5 source-only reconciliation passed. Terra Max review found no P0/P1 and recorded one out-of-scope P2: direct Career runtime injection through public MainView/TradingDesktopPanel can remove the old panel before registration rejection. The child is `DONE_WITH_RESIDUAL_RISK`; dynamic denial/Legacy parity remain unverified, and registration is not atomic with publish. Career publish stays disabled; E3C must introduce a typed non-model notification and define registration/publication synchronization before enabling it. See [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_SESSION_LISTENER_REGISTRATION_DENIAL.md).

## 2.69 Career ModelListener account/text consumer isolation (2026-11-12; Gate A partial)

- `notifyAccountState()` now exits on the fixed Career route before reading or dispatching NPC or player account fields. `notifyTransactionAdded()` suppresses the direct Career `ModelListener.onInfoMessage(String)` trade summary while retaining its detached `PublicMarketTradeListener` public projection.
- Legacy／Sandbox callback payloads and callback order pass the linked [acceptance child](../implementation/PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_PAYLOAD_ACCEPTANCE.md): `StockMarketModelCareerListenerBoundaryTest` **2/2 PASS**. After the pre-fill event queue is drained and typed sample baseline captured, the newly delivered buyer-initiated samples' summed `actualVolume` matches the Career player's partial `ExecutionResult.filledVolume()`. Independent re-review found no P0–P3. The test does not assert exact EDT scheduling, generation binding or retired-model callback suppression; both child records are `DONE_WITH_RESIDUAL_RISK`.
- This closes two already-migrated consumer payloads only. Overall Gate A remains incomplete, Gate B remains unauthorized, and other public listener callbacks, lifecycle/generation behavior, raw aliases and Career launch remain open.

## 2.70 Career event facts require delivery provenance (2026-11-12; Gate A partial)

- `capturePublicMarketEventFacts()` now returns `PublicEventFacts.unavailable()` for Career before reading `ScenarioEventEngine`; the current engine frame/history has no Career delivered/publication provenance. Legacy／Sandbox retain the existing projection.
- Production compile/source checks and independent review are recorded in [the implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_EVENT_FACTS_UNAVAILABLE.md); tests and runtime event/parity checks were not run.
- Career event facts need a separately approved typed delivered-event source before becoming available. Overall Gate A remains incomplete, Gate B remains unauthorized, and Career launch remains gated.

## 2.71 Career personal statistics diagnostics route (2026-11-12; Gate A partial)

- `PersonalStatistics` and `PersonalStatisticsManager` no longer eagerly initialize the shared logger for Career detached-player-facts use. Career warnings/errors record fixed category codes in private bounded 256-entry sinks without a general query route; exception text and account/trade values are not retained. The Career statistics summary returns a safe error result. General/Legacy/Sandbox logger call content and categories remain on the existing path with lazy singleton initialization.
- `mvn -q -DskipTests compile`, narrow source-boundary checks, scoped whitespace checks, and independent review passed; Reviewer found no P0–P3. Tests and dynamic privacy/overflow/Legacy-Sandbox parity were not run, so the child Phase remains `PENDING_ACCEPTANCE`. See [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_PERSONAL_STATISTICS_DIAGNOSTIC_BOUNDARY.md).
- This closes only these two statistics sources. `StockMarketController` diagnostics and remaining Career information aliases/consumers remain separate work; overall Gate A is incomplete, Gate B is unauthorized, and Career launch remains gated.

## 2.72 Career NPC strategy configuration getter denial (2026-11-12; Gate A partial)

- The four public Noise/Retail configuration and signal-quality getters now reject the immutable Career information route before reading NPC-owned fields. `RetailInvestorAI` retains its same per-decision model-owned config through a package-private actor path; GENERAL/Legacy/Sandbox public getter behavior is unchanged by source structure.
- The unsupported Career MainView settings consumer remains unmigrated and is a startup blocker. No Career UI query is introduced here. Other actor mode/belief aliases, listeners, raw routes, persistence and Career startup remain open.
- Production compile, bounded caller checks and scoped `git diff --check` passed; independent review found no P0–P3. A later source-only reconciliation confirmed AC 1–5; the child is `DONE_WITH_RESIDUAL_RISK`. Tests, runtime denial, NPC same-seed behavior and Legacy/Sandbox dynamic parity were not run. The unsupported Career MainView settings consumer remains for the deferred UI phase. See [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_NPC_STRATEGY_CONFIG_GETTER_DENIAL.md).

## 2.73 Career NPC mode and belief query denial (2026-11-12; Gate A partial)

- Public Black Shark/Yongsheng/Lao Wang modes, candidate flags, Black Shark/Lao Wang belief modes, observe-only flags, Kevin strategy/cadence fields, and Lao Wang V2-history status now reject the fixed Career route before reading state. The two observe-only calculations use private model-owned state and retain their prior General behavior.
- Legacy snapshot capture and detached Legacy publish validation remain on the same public mode getters. Career capture/publication continues to fail closed; no Career persistence or public projection was added.
- Production compile and targeted source/callsite checks passed; first review found no P0–P2, its P3 document-status mismatch was corrected, and narrow re-review found no P0–P3. Tests, dynamic Career rejection, same-seed NPC behavior and Legacy/Sandbox parity were not run. The child Phase is `PENDING_ACCEPTANCE`. See [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_NPC_MODE_AND_BELIEF_QUERY_DENIAL.md).

## 2.74 Career RNG continuation query denial (2026-11-12; Gate A partial)

- `getSeedReference()`, `captureAllRngStates()`, and `getRngStreamIds()` now reject the fixed Career route before reading seed or RNG registry state. The snapshot service remains unchanged; Career is rejected by the model-owned snapshot gate before it reaches these getters.
- Career lifecycle invariant fixtures now read RNG directly through the test-only registry helper. No Career production consumer uses these getters; the event-policy-only test fixture remains on its GENERAL information route.
- Source-only acceptance is `DONE_WITH_RESIDUAL_RISK`: production compile, targeted source/caller checks, whitespace check, and independent review passed with no unresolved P0–P3. Tests and dynamic Career denial/Legacy-Sandbox replay were not run and remain residual risks. This closes only these three query routes; exact continuation and persistence remain incomplete. See [the child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_RNG_CONTINUATION_QUERY_DENIAL.md).

## 2.75 Career NPC MarketAnalyzer trusted read migration (2026-11-12; Gate A partial)

- Main Force、RetailInvestorAI 與 MarketBehavior 現以 model-owned、package-private primitive methods 讀取原有 analyzer 指標。Career 直接選 model private owner；GENERAL／Legacy／Sandbox 保留 public getter dispatch，且每個指標仍在原呼叫點逐項求值。
- 此遷移保留 `calculateVolatility()` 更新快取與 `getVolatility()` 讀快取的差異，也不移動 OrderBook committed publication 的 analyzer writes。公開 `getMarketAnalyzer()` 尚未封閉；Controller、OrderBook 與 snapshot／restore consumers 仍待分別處理。
- Production compile、窄 actor getter scan、whitespace check 與獨立 review（無 P0–P3）通過；動態同 seed／跨模式相容性尚未驗證，Phase 維持 `PENDING_ACCEPTANCE`。此切片不完成 Gate A/B、Career persistence／launch 或 E4。見 [child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_NPC_MARKET_ANALYZER_READ_BOUNDARY.md)。

## 2.76 Career OrderBook analyzer committed-fill capability (2026-11-12; Gate A partial)

- Career OrderBook constructor 必須取得其 model privately issued 的 analyzer recorder capability，否則在配置 publication executor 前拒絕；model 建構時只注入自己的 Career book。運行時 capability 再核對 fixed route、model/book identity 與 lifecycle lock。
- Career 在原 committed fill publication 位置以 capability 更新 analyzer transaction history，再更新 price history；既有兩個 analyzer mutators 繼續驗證 transaction receipt。General/Legacy/Sandbox 保留原 public getter／executor。這沒有新增一般 model write API，也未關閉 public getter。
- Production compile、窄 source/capability checks 與 whitespace check 通過；Terra Max review 未發現 P0/P1，記錄一項 P2：General `updateVolumeChart()` exception ordering 相對 Git HEAD 的 dirty-worktree 差異無法歸屬此 child，已列獨立相容 follow-up。交易 receipt、commit failure 及 Legacy/Sandbox dynamic parity 未驗收。Gate A/B、Career persistence／launch、E4 仍未完成。見 [child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_MARKET_ANALYZER_PUBLISH_CAPABILITY.md)。

## 2.77 Career player trade error output (2026-11-12; Gate A partial)

- Career player MARKET/LIMIT 與 cancel 輸出採用安全結果邊界：OrderBook 與標準 AccountRiskPolicy 的明確業務拒絕保留固定說明，exception/internal/unknown result 使用固定訊息；FormalCommandResult 的 `message` 與 `value.failureReason`、Coordinator outcome、Career freeze reason/rethrow 都在範圍內。成功與部分成交事實保留。
- Career post-settlement failure 仍凍結且不可重送；公開訊息確認已有成交、後續處理狀態未能確認與交易暫停，不猜測 authoritative recording 或 observer dispatch 哪一段失敗。後續被拒交易另有「本次未執行」固定訊息。公開 exception 不攜原始 cause/suppressed。Batch cancel 仍非原子，false 撤單使用中性狀態並中止後續項目。GENERAL/Legacy/Sandbox 行為保留。
- Career 玩家 FOK 命令目前不存在；不能將此 boundary 描述為已提供 FOK 玩法入口。此子 Phase 已完成並標記 `DONE_WITH_RESIDUAL_RISK`，但不開 Career startup/save/load、不完成 Gate A/B 或 E3/E4。定向驗收 `CareerTradeFailureBoundaryTest` 6/6、`StockMarketModelCareerLifecycleTest` 9/9（合計 15/15）通過，涵蓋業務拒絕、固定內部錯誤、例外文字碰撞、Coordinator 分類、部分成交事實、撤單 false 與批次中途例外、提交後凍結／重試及 Legacy/News Sandbox 結果相容。見 [child Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_PLAYER_TRADE_ERROR_BOUNDARY.md)。
- Career-safe committed exception 現以 cause-free factory 回傳精確核准訊息；一般 constructor 的 Legacy/Sandbox 前綴保留。`CareerTradeFailureBoundaryTest` 新增市場／限價拒絕、overflow exception、撤單 false 與舊模式對照；Career lifecycle fixture 透過 test-only accessor 查交易歷史，不重開生產 raw getter。
- 已補測「例外文字恰好等於已知業務拒絕」、`PersonalTradeCoordinator` 內部／業務狀態分類，以及批次撤單在一筆已取消後遇到例外時的停止與安全訊息。測試使用 test-only OrderBook proxy，沒有更改交易／帳務 production 邏輯。Terra Max 複審沒有未解 P0/P1/P2；目前 dirty `OrderBook.updateVolumeChart` 的 General callback 錯誤順序差異仍無法歸屬本子 Phase，需獨立相容性 follow-up。完整 Maven suite、Career startup/save/load、Gate A/B、E3/E4 與 UI 均未完成。

## 2.78 Career MarketAnalyzer raw getter closure (2026-11-12; Gate A partial)

- `StockMarketModel.getMarketAnalyzer()` now throws on the constructor-fixed Career route before returning the live analyzer. Career actor reads continue through model-owned scalar methods; committed-fill writes continue through the existing private recorder capability. GENERAL/Legacy/Sandbox retain the existing getter dispatch and analyzer identity.
- Remaining production getter callers are gated for Career or operate on detached RESTORING/non-Career paths: Controller callbacks are Career-ineligible, capture rejects Career before the assembler, restore builds a detached candidate, and OrderBook's getter branch is non-Career only. Two Career mutation-admission fixtures now use test-only reflection; no production accessor was added.
- Four targeted test classes passed **32/32** after a clean rebuild. Independent review found no P0–P3 findings. The existing test/helper sources are untracked, so their earlier baseline cannot be compared from Git; this remains a residual evidence limitation. This closes one owner alias only; remaining raw aliases, E3A.7 Gate A/B, E3B/E3C, Career startup and multi-day Career play remain incomplete. See `../implementation/PHASE_3B_10_E3A_7_CAREER_MARKET_ANALYZER_GETTER_DENIAL.md`.

## 2.79 Career Elite AI status/count query denial (2026-11-12; Gate B partial)

- `StockMarketModel.getEliteAiStatus()` and `getEliteBotCount()` now reject the fixed Career route before exposing Elite AI activation, provider, or count details. The only production status consumer is behind the Controller's existing Career early return; no production caller uses the model count getter. GENERAL/Legacy/Sandbox and detached RESTORING routes keep their existing behavior.
- `StockMarketModelCareerAliasGuardTest` and `GameSessionSnapshotRestoreTest` passed **9/9**; independent review found no P0–P3 findings. The alias-guard source is untracked and has no Git baseline diff. This closes two query methods only and does not complete E3A.7 Gate A/B, Career startup/persistence, E3B/E3C, E4, or UI. See `../implementation/PHASE_3B_10_E3A_7_CAREER_ELITE_AI_STATUS_QUERY_DENIAL.md`.

## 2.80 Career technical-indicator continuation query denial (2026-11-12; Gate A partial)

- `StockMarketModel.captureTechnicalIndicatorsState()` now rejects the fixed Career information route before reading the calculator. The bounded detached state contains price/high/low histories and EMA/MACD continuation fields; the only production caller is legacy snapshot assembly, which Career capture rejects before reaching the service.
- Legacy and News Sandbox retain the existing empty state; snapshot assembly and restore remain unchanged. `StockMarketModelCareerAliasGuardTest` and `GameSessionSnapshotCaptureTest` passed **12/12**; independent review found no P0–P3. The child Phase is `DONE_WITH_RESIDUAL_RISK`; Career continuation DTO/storage, other owners, Gate A/B and Career startup remain incomplete. See `../implementation/PHASE_3B_10_E3A_7_CAREER_TECHNICAL_INDICATOR_CONTINUATION_QUERY_DENIAL.md`.

## 2.81 Career NPC initial-capital query denial (2026-11-12; Gate A partial)

- `getInitialRetailCash()` and `getInitialMainForceCash()` now reject the fixed Career route before exposing NPC funding baselines. The player's own `getInitialPersonalCash()` remains available. Legacy/News Sandbox retain the current 5,000,000 retail and 8,000,000 Main Force values.
- `StockMarketModelCareerAliasGuardTest` passed **3/3**. Independent review found no P0–P3; the child closes only two scalar queries, does not create a participant-wealth projection, and does not complete E3A.7. It is `DONE_WITH_RESIDUAL_RISK` because the dirty test source has no reconstructable Git baseline. See `../implementation/PHASE_3B_10_E3A_7_CAREER_NPC_INITIAL_CAPITAL_QUERY_DENIAL.md`.

## 2.82 Career market inventory aggregate query denial (2026-11-13; Gate A partial)

- `StockMarketModel.calculateMarketInventory()` now fails closed on the constructor-fixed Career information route before reading available/frozen account holdings across player and NPC participants. No public Career aggregate holdings projection is introduced.
- Internal Career `validateMarketInventory()` uses a private model-owned helper to retain the existing conservation audit and breakdown. Legacy/Sandbox retain the prior virtual public call path, result, and audit semantics.
- `validateMarketInventory()` is the only production callsite; no Career production consumer calls the public query. Focused acceptance passed **2/2**: Career reject-before-owner-read and internal audit, Legacy virtual public dispatch/value, and Sandbox value/audit. Independent review found no unresolved P0/P1; the child is `DONE_WITH_RESIDUAL_RISK`. Other aliases and E3A.7 Gate A/B, Career startup/persistence, E3B/E3C, and E4 remain open.

## 2.83 Career candle facts projection and continuation query denial (2026-11-13; Gate A partial)

- `StockMarketModel.capturePublicMarketCandleFacts()` now exposes immutable bucket/OHLC/volume/closed facts under the model lifecycle lock. `PublicMarketFactProvider` uses this fixed query, while `FormalTradingSnapshotProjector` uses it on Career and preserves the raw-state mapping on Legacy/Sandbox.
- `captureCandlePatternState()` now rejects the fixed Career information route before reading the tracker. Its other production caller, the V1/V2 snapshot assembler, remains behind the existing Career capture rejection; detached restore remains non-Career.
- The exact candle tracker continuation owner/DTO remains `PENDING` for E3B/E3C. Focused dynamic acceptance passed 2/2: Career public facts matched provider/formal projections, remained detached and immutable after tracker mutation, and raw continuation rejected before a null tracker could be read; Legacy/News Sandbox raw capture and formal mapping remained available. The source scan found only the non-Career formal branch and guarded V1/V2 assembler as raw callsites. V1/V2 round-trip tests were not rerun because this slice changed no persistence code; Career capture still fails closed before assembly. The child is `DONE_WITH_RESIDUAL_RISK`; exact continuation and Career startup/persistence remain incomplete. See `../implementation/PHASE_3B_10_E3A_7_CAREER_CANDLE_CONTINUATION_QUERY_BOUNDARY.md`.

## 2.84 Career legacy ModelListener dispatch closure (2026-11-13; Gate A partial)

- Career model dispatch now exits before scheduling/iterating the public legacy `listeners` collection for price/indicator, label/account, volume, order-book and free-text callbacks. `notifyListenersOfUpdates()` retains its model-owned indicator calculation/cache update before the dispatch gate.
- `PublicMarketTradeListener` and typed Career player/formal queries remain available; Legacy/Sandbox ModelListener paths retain their original order and EDT route. The legacy Controller remains Career-ineligible and no UI contract is added.
- 2026-11-14 follow-up: `StockMarketModel.addModelListener()` now returns before retaining a listener on the fixed Career route. Dispatch-side suppression remains authoritative because the public listener list can still be modified directly. The focused registration test passed 1/1; this does not add a Career UI/event route.
- `StockMarketModelCareerListenerBoundaryTest` passed 2/2 for direct-list Career suppression, typed fill delivery, and Legacy/News Sandbox callback payload/order; current-tick indicator behavior is covered by the separate indicator-sample acceptance (3/3). Scoped source scan confirms all legacy dispatch sites gate before callbacks, with indicator calculations before their gate. Independent review found no unresolved P0–P3; generation-bound and retired-session delivery remain unverified. Career launch/persistence, E3B/E3C, and E4 remain incomplete. See `../implementation/PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE.md`.

## 2.85 Career candle-pattern signal query denial (2026-11-13; Gate B partial)

- `StockMarketModel.getCandlePatternSignal()` now rejects the fixed Career information route before reading tracker state. This closes the derived-signal getter omitted by the accepted candle-facts DTO boundary; public Career candle facts remain bucket/OHLC/volume/closed only.
- Both model-owned NPC snapshot producers use a private helper, preserving their signal input. GENERAL/Legacy/Sandbox retain the public virtual getter route. No actor, public DTO, formal query, UI, or persistence contract changed.
- `StockMarketModelCareerCandlePatternSignalAcceptanceTest` passed 2/2 for Career reject-before-tracker behavior, both NPC snapshot signal inputs, Legacy virtual getter dispatch, and News Sandbox compatibility. The source scan confirms public getter use is limited to the non-Career branch of the private model-decision helper. Independent review found no unresolved P0–P3; this child is `DONE_WITH_RESIDUAL_RISK` and does not complete Gate A/B, E3A, Career startup/persistence, E3B/E3C, or E4. See `../implementation/PHASE_3B_10_E3A_7_CAREER_CANDLE_PATTERN_SIGNAL_QUERY_DENIAL.md`.

## 2.86 Career last-known indicator getter denial (2026-11-13; Gate A partial)

- `getLastMacdHist()` and `getLastK()` reject direct Career calls before returning the scalar cache. Career NPC consumers use package-scoped helpers that retain the same last-known values; non-Career virtual dispatch remains available.
- Focused dynamic acceptance passed **5/5** for getter denial, same-cache helpers, one Career actor tick, overridden getter dispatch, detached `RESTORING`, and Legacy/News Sandbox compatibility. Existing Legacy snapshot capture passed **1/1**; independent review found no unresolved P0/P1. The child is `DONE_WITH_RESIDUAL_RISK`.
- At the time this getter child was recorded, the adjacent fresh current-tick sample query was `PENDING_ACCEPTANCE`; it was subsequently accepted as `DONE_WITH_RESIDUAL_RISK` in Gap 2.88. This child does not close E3A.7 Gate A/B, E3A owner inventory, Career startup/persistence, E3B/E3C, or E4. See `../implementation/PHASE_3B_10_E3A_7_CAREER_LAST_KNOWN_INDICATOR_GETTER_DENIAL.md` and Gap 2.88.

## 2.87 Career player-strategy owner alias acceptance (2026-11-13; Gate A partial)

- `getUserInvestor()` remains denied for direct Career callers; the typed generation-bound player account query remains available. Legacy and News Sandbox callers still receive the original player actor identity.
- The focused Career denial/typed-query and Legacy/Sandbox identity tests passed **2/2**; the selected Legacy capture/restore round-trip passed **1/1**. Independent review found no unresolved P0/P1. The child Phase is `DONE_WITH_RESIDUAL_RISK`; other live owner aliases and the E3A.7 owner inventory remain open. Career persistence, E3B/E3C, and E4 are still incomplete. See `../implementation/PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_ACCEPTANCE.md`.

## 2.88 Career public current-tick technical-indicator sample acceptance (2026-11-13; Gate A partial)

- Focused dynamic acceptance passed **3/3**: current/source tick and generation agreement, stale-generation rejection, real-calculator warm-up, and independent MACD/K availability after a null MACD result without reusing its old scalar; the NPC last-known cache remained unchanged.
- 2026-11-13 corrective source change applies the calculator's exact three-element result contract on Career: malformed shape preserves that indicator's prior NPC cache and cannot block the other public sample. Valid three-element behavior is unchanged; malformed-shape downstream NPC input may differ from the prior throw/wrong-shape path. The malformed-array case was not dynamically injected.
- Source inspection confirms root-to-model capture, tick-entry reset, invalid-price/output guards, capture stale-source fail-closed, and the existing Career persistence gate. Invalid-price, calculation exception/shape/non-finite, pre-indicator tick abort, same-tick trade, and concurrent generation-race cases were not dynamically injected.
- Independent Reviewer found no unresolved P0/P1; ADR tracking status was corrected and re-reviewed. The indicator-sample child Phase is `DONE_WITH_RESIDUAL_RISK`. Career persistence remains fail closed until E3B exact continuation; E3A.7 Gate A/B, E3B/E3C, and E4 remain incomplete. See `../implementation/PHASE_3B_10_E3A_CAREER_PUBLIC_TECHNICAL_INDICATOR_SAMPLES.md`.

## 2.89 News Sandbox policy query acceptance (2026-11-13; Gate A partial)

- A focused test passed **1/1** for the fixed-purpose query: Legacy `false`, News Sandbox `true`, Career `false`. Source scan confirmed the boolean-only root query, final model policy accessor, and both Controller callsites.
- Independent Reviewer PASS, no P0–P3. The acceptance child and existing query Phase are `DONE_WITH_RESIDUAL_RISK`. This accepts only the existing policy query behavior; other Controller callbacks, E3A.7 Gate A/B, Career startup/persistence, E3B/E3C, E4, and UI remain open. Workspace-external subclass override compatibility remains unverified. See `../implementation/PHASE_3B_10_E3A_7_NEWS_SANDBOX_POLICY_QUERY_ACCEPTANCE.md`.

## 2.90 Career Lao Wang exact-continuation query denial (2026-11-13; Gate A partial)

- `StockMarketModel.captureLaoWangExactContinuationState()` now rejects the constructor-fixed Career information route before checking the snapshot boundary or reading the actor runtime. The detached return value contains belief/evidence, goals/history, risk, and execution state.
- The formal Career snapshot route remains fail closed. The validation-only assembler is a separate capability-bound path; it is not described as passing through the formal capture gate. General, Legacy, Sandbox, and detached `RESTORING` remain on their existing source routes.
- Production compile, source-order, diff, and documentation whitespace checks passed. Independent re-review passed with no unresolved P0–P3 after the initial P2 documentation-scope omission was closed by this entry. Tests were not added or run, so dynamic Career denial and non-Career restore/validation compatibility remain unverified.
- This closes one public query only. E3A AC5 owner/DTO inventory, Career continuation, persistence, startup, E3B/E3C, and E4 remain incomplete. See `../implementation/PHASE_3B_10_E3A_7_CAREER_LAO_WANG_CONTINUATION_QUERY_DENIAL.md`.

## 2.91 Institutional strategy-profile no-session API closure (2026-11-13; Gate A partial)

- The eight public numeric `InstitutionalTraderAI.Type` getters and `InstitutionalProfile.from(Type)` now retain their descriptors but fail closed. A `InstitutionalDecisionSource` built from a Type continues to use the same internal profile values, while public `profile()` readback rejects that canonical source; an explicitly caller-supplied `InstitutionalProfile` remains readable.
- This addresses a confirmed no-session Java API boundary gap. No Career UI, formal query, or session payload use was found. Direct external Legacy/Sandbox callers of the tombstoned methods now receive `IllegalStateException`; runtime compatibility for those external callers is intentionally not claimed.
- Production `mvn -q -DskipTests compile` passed. Independent Reviewer PASS, no P0–P3. No tests were added or run; public-call exceptions and Legacy/Sandbox decision parity remain dynamically unverified, so the child Phase is `PENDING_ACCEPTANCE`. E3A owner inventory, Gate A/B, Career startup/persistence, E3B/E3C, E4, and UI remain incomplete. See `../implementation/PHASE_3B_10_E3A_7_INSTITUTIONAL_PROFILE_API_BOUNDARY.md`.

## 2.92 Black Shark／Yongsheng runtime owner source inventory (2026-11-13)

- The model privately owns both runtimes, binds restore guards during initialization, and rejects Career from both runtime verification getters and the institutional roster getter. Career capture is rejected before the snapshot service. Current source scan found no production route exposing a model-owned Career runtime alias.
- Public runtime classes still expose actor/runtime adapters without local Career admission; the current boundary depends on model getter denial. Re-audit if a model alias is added. Mode setters use shared Career mutation admission; normal decisions/settlement and Black Shark fill observation remain model-tick/model-publication owned.
- Existing V1/V2 non-Career snapshots capture these actor/runtime states, but no exact Career owner DTO/revision is approved. This is a bounded source inventory only; E3A AC5, Career persistence/startup, E3B/E3C, E4 and UI remain incomplete. See `career-continuation-owner-inventory.md`.

## 2.93 Kevin／Lao Wang owner and continuation inventory (2026-11-13)

- Career model getters for Lao Wang runtime, Kevin coordinator, retail actors, and retail strategy reject owner aliases. Owner-object mutators themselves are not Career-aware; current app reachability depends on the model getter boundary.
- Kevin cadence/strategy and Lao Wang mode setters keep shared mutation admission before root claim. After root claim, all four direct setters reject under the lifecycle lock using the constructor-fixed Career route, and their boolean wrappers delegate to those setters. The bounded source scan found restore-service callsites and no ordinary Career UI/service configuration route; this closes the direct post-claim authority gap without adding a player command. Pre-root configuration remains mutable and is recorded as residual risk. A future live setting requires a separate root-private, generation-bound command. See [root-owned NPC configuration ADR](adr-career-root-owned-npc-configuration.md) and [Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION.md).
- Lao Wang has a composite exact continuation DTO, but its public model capture rejects Career. The bounded Kevin snapshot scan found no capture/restore of `KevinCadencePolicy` or `KevinRuntimeSupport`, so exact continuation with these active states is not established. Career exact DTOs, E3A AC5, persistence, E3B/E3C, E4, and UI remain incomplete. See `career-continuation-owner-inventory.md`.

## 2.94 G-06 anonymous activity mutation owner (2026-11-14)

- The Career-owned `AnonymousPlayerActivityRuntime` is private to `StockMarketModel`, uses fixed Career defaults, and has no production getter/setter alias. Its sole production observation path and pending-effect consumption now require the active Career `TICK` receipt at the model boundary; Legacy/Sandbox behavior is unchanged. Independent source review found no other production runtime alias.
- The test snapshot is lossy and cannot serve as persistence input. Exact G-06 continuation must preserve candidate evidence, clocks/decay, applied weights, pending effect, sequence cursor, config revision, and public activity journal completeness. G-06 exact DTO/revision and E3B continuation remain `PENDING`; E3A AC5, Career persistence, and the complete playable loop remain open. See [owner inventory](career-continuation-owner-inventory.md).

## 2.95 Root-owned Career NPC configuration follow-up (2026-11-14)

- The first root-owned NPC configuration slice guarded Lao Wang/Kevin setters only. Source review found eight additional public `StockMarketModel` mutators that relied on checkpoint admission without checking root ownership: Noise trading/adaptive config and quality, Retail strategy config, Elite bot topology, Black Shark mode/belief, and Yongsheng mode.
- These methods now use the existing root-owned actor-configuration admission helper. Fixed Career calls reject after root claim before mutation; pre-root, Legacy, Sandbox, and detached restore retain their existing admission paths. Boolean wrappers remain delegates. Dynamic denial and compatibility are not claimed in this slice.
- The separate [root-owned configuration acceptance Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP_ACCEPTANCE.md) passed **2/2** for all eight root-owned setter denials, wrapper delegation, config/RNG state invariance, and one admitted pre-root setter. Legacy/Sandbox/detached-restore dynamic compatibility remains residual.
- `setNoiseSignalQuality()` currently has only a legacy MainView timer producer; Career quality starts with zero samples and remains disabled. This follow-up does not add a Career producer. A future producer needs model-owned logical-tick authority and exact continuation ownership.
- Independent Reviewer PASS, with no actionable finding or unresolved P0/P1. This closes only the listed direct post-root write routes; pre-root arbitrary-caller authority, other E3A AC5 owners, exact Career DTOs, persistence, startup, E4, and UI remain open. See [root-owned configuration ADR](adr-career-root-owned-npc-configuration.md#addendum--close-remaining-model-owned-npc-configuration-paths-2026-11-14), [implementation Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP.md), [acceptance Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP_ACCEPTANCE.md), and [owner inventory](career-continuation-owner-inventory.md).

## 2.96 Career recent trade metrics query boundary (2026-11-14)

- The public Career `getRecentTPS`／`getRecentVPS`／`getRecentTickImbalance` calls now fail closed before journal or clock reads. Their primitive results cannot distinguish empty input from source failure or state the covered window; TPS/VPS also depend on transaction timestamps absent from the existing public trade DTO. This is a temporary ordinary-query boundary, not a withdrawal of approved public trade/direction statistics.
- MainForce, RetailInvestorAI, and Black Shark's pre-decision observation retain their original private calculation through package-private model helpers. The helper preserves each existing sample count and separate read timing; non-Career routes still call the original virtual getters. MainView and Career UI remain unchanged.
- Maven compile and source/caller checks passed; Independent Reviewer found no P0–P3; no tests ran. Direct Career denial behavior, NPC decision parity, and General/Legacy/Sandbox override parity are residual risks. Career typed metrics, E3A.7 Gate A/B, full E3A AC5, persistence, and E4 remain open. See [ADR decision](adr-career-information-boundary-e3a7.md#career-recent-trade-metrics-query-boundary-2026-11-14), [owner inventory](career-continuation-owner-inventory.md#career-recent-trade-metrics-query-boundary-2026-11-14), and [Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_RECENT_TRADE_METRICS_BOUNDARY.md).

## 2.97 Career RNG owner source inventory (2026-11-14; E3A AC5 partial)

- The bounded `StockMarketModel` RNG scan records the stateful master, actor child streams, profile/adaptive streams, conditional non-Career Elite fallback streams, and the separate Legacy-only event stream in the [Career owner inventory](career-continuation-owner-inventory.md#career-rng-source-inventory-2026-11-14-e3a-ac5-partial). Career master draws for Retail opportunity count/selection occur inside the TICK path. Actor streams are model-owned; Career tick and configuration mutation use the existing lifecycle/shared-gate and root-owned admission paths. Career rejects Elite activation before topology mutation.
- Career raw RNG state capture and stream-ID queries reject; RNG restore is restricted to an unpublished `RESTORING` candidate before `sessionDetached` is set. This closes only the bounded RNG source/mutation inventory entry. Exact Career stream DTO/revision, cross-owner reconciliation, E3A AC5, E3A.7 Gate A/B, E3B/E3C, and the playable multi-day loop remain open.

## 2.98 Career committed-trade source admission (2026-11-14)

- `StockMarketModel.addTransaction` updated Career close-reference price, attribution, bounded journal, actor transaction state and player-fill notifications when called under any otherwise-valid trade receipt; the receipt itself did not identify the committed fill. Career now requires an exact OrderBook-issued one-use publication scope bound to model, book, thread, `Transaction` identity and settlement tick. `OrderBook.recordTransactionActive()` still calls the existing model entry after settlement and after releasing `engineLock`.
- The initial five-class focused set passed 39/39 for synthetic Career denial, scope mismatch/reuse boundaries, partial/FOK publication order, close-reference and committed-publication failure behavior, plus Legacy/Sandbox callback order. Review found and the implementation fixed a non-Career virtual-dispatch regression; the affected listener-boundary class then passed 3/3 with a real OrderBook fill through a single-argument override. The player-trade class passed 10/10 with each partial/FOK fill's simulation tick asserted. Independent re-review found no unresolved P0/P1. This closes the Career transaction-source mutation entry only; full E3A AC5 owner reconciliation remains open, E3B exact history DTO/revision remains pending, and Career persistence is still fail closed. Non-Career RESTORING runtime and binary linkage remain source-inspected only. See [trade-publication ADR](adr-career-committed-trade-publication-authority-e3a.md), [E3A.8 Phase](../implementation/PHASE_3B_10_E3A_8_CAREER_COMMITTED_TRADE_SOURCE_ADMISSION.md), and [owner inventory](career-continuation-owner-inventory.md#career-committed-trade-source-boundary-2026-11-14-e3a8).

## 2.99 Career market intelligence/activity owner source inventory (2026-11-14; E3A.9)

- `GameSessionRuntime` is the active root owner of `SimulationOwnedPublicIntelligenceJournal`; one production call to `produce(model)` follows a completed root tick. The journal privately owns `PublicMarketFactProvider` and its bounded depth predecessor cache. Root journal replacement occurs only in the detached-session publish path, which still fails closed for the active Career route.
- `OrderBook` privately owns the bounded `PublicMarketActivityJournal`. Under `engineLock`, prepare stages candidates before reservation/removal/settlement and commit follows only successful limit acceptance, cancellation, `processOrders()`/`marketBuy()`/`marketSell()` fills or FOK settlement. Career raw OrderBook access is denied; the Lao Wang/G-06 consumer reads the immutable activity frame inside the admitted model TICK. Detached restore initializes the activity-history boundary through the guarded RESTORING path.
- The bounded source/caller inventory found no reachable active Career writer alias or bypass. Independent review and re-review passed with no unresolved P0/P1 after correcting one P2 prepare/commit timing wording issue. This is source-only evidence; no runtime/concurrency or persistence proof was run. Exact Career DTO/revision, full history, cross-owner restore, E3A AC5, E3B/E3C, and the complete playable loop remain open. Career persistence remains fail closed. See [E3A.9 Phase](../implementation/PHASE_3B_10_E3A_9_CAREER_MARKET_INTELLIGENCE_ACTIVITY_OWNER_INVENTORY.md) and [owner inventory](career-continuation-owner-inventory.md#career-market-intelligenceactivity-owner-source-inventory-2026-11-14-e3a9).

## 2.100 Career NPC owner/mutation source reconciliation (2026-11-14; E3A.10)

- Bounded source/caller reconciliation now maps Career NPC decisions, per-tick settlement callbacks, per-fill committed-trade callbacks, setter-specific Career configuration/decision admission, raw actor aliases and detached restore routes across Main Force, MarketBehavior, NoiseTraderAI, RetailInvestorAI/BotStrategy, InstitutionalTraderAI, Black Shark/Yongsheng, and Kevin/Lao Wang. Main Force interval/phase/limit setters require the active TICK decision admission; they are not root-owned commands. No currently reachable NPC mutation bypass was found.
- The crosswalk distinguishes per-fill committed-trade publication from the per-tick Black Shark/Yongsheng/Kevin/Lao Wang progress callbacks that run after a successful `OrderBook.processOrders()` return under the current TICK admission (`StockMarketModel.java:3924-3995`).
- Some actor-level public account/status/snapshot getters lack local Career guards, but the model/root does not return those owner aliases on the fixed Career route. Elite asynchronous provider callbacks are not active for Career because positive Elite activation is rejected before topology mutation; `BotStrategy` restore-guard binding is a detached restore seam.
- This closes only the NPC source-inventory subitem, based on source inspection without runtime/build/tests. Institutional profile API remains `PENDING_ACCEPTANCE`; exact owner DTO/revisions remain E3B; overall E3A AC5, E3A.7 Gate A/B, Career persistence, E3B/E3C, E4, and the playable multi-day loop remain incomplete. See [E3A.10 Phase](../implementation/PHASE_3B_10_E3A_10_CAREER_NPC_OWNER_RECONCILIATION.md) and [owner inventory](career-continuation-owner-inventory.md#career-npc-ownermutation-reconciliation-2026-11-14-e3a10).

## 2.101 Career disabled Event/News owner reconciliation (2026-11-14; E3A.11)

- The Career factory fixes `CAREER_EVENT_ISOLATION`; `ScenarioEventEngine` is created only for Legacy, and `ProductionNewsRuntime` only for a fresh News Sandbox session. Career tick delivery/event paths do not mutate Event/News owners; typed News commands and world-truth reads are Sandbox-gated; actor News reactions are Sandbox-gated. `readPlayerNews()` returning an empty projection is not an exact continuation state.
- The E3A owner inventory now records the Events/News source/mutation/caller boundary and marks its future policy/disabled-state DTO as pending. Bounded source inspection found no active Career Event/News writer or recipient interpretation path. This closes that inventory row and reconciles the source crosswalk only; it does not prove dynamic isolation, exact restore, or enable Career Event/News.
- Independent Reviewer PASS, no P0–P3. Source/docs-only; no code, tests, or build changed/run. Institutional profile API remains `PENDING_ACCEPTANCE`; E3A.3 scheduler stress and other gates remain open; E3A/E3B/E3C, E3A.7 Gate A/B, Career persistence, E4, and the playable multi-day loop are not complete. Career persistence remains fail closed. See [E3A.11 Phase](../implementation/PHASE_3B_10_E3A_11_CAREER_NON_NPC_OWNER_AC5_RECONCILIATION.md) and [owner inventory](career-continuation-owner-inventory.md#career-disabled-eventnews-owner-reconciliation-2026-11-14-e3a11).

## 2.102 Career E3B exact continuation identity and history boundary (2026-11-14)

- E3A parent closeout is now `DONE_WITH_RESIDUAL_RISK`; documented P2 evidence limits remain and Career persistence stays `UNSUPPORTED`. See [E3A.12 closeout](../implementation/PHASE_3B_10_E3A_12_PARENT_GATE_ACCEPTANCE_CLOSEOUT.md).
- The adopted E3B architecture decision separates stable `CareerId`/producer identities from session generation, requires authoritative history owners before bounded sources evict records, and requires exact revisioned immutable owner DTOs plus a newly protected all-owner capture. E3A's core capture probe cannot be reused as continuation input. See [E3B ADR](adr-career-exact-continuation-e3b.md).
- Current bounded journals do not provide full Career history; generation-bound research identities also require a stable internal mapping. Existing sessions with unprovable start-to-current coverage must be marked incomplete and rejected for a full frame; missing history cannot be reconstructed from current snapshots.
- E3B.1 stable Career identity, trusted root factory, generation-independent research hypothesis identity, and incomplete-history coverage marker are implemented. Independent Reviewer found and verified the fix for a P2 model-cleanup gap when capability construction fails; final review has no unresolved P0/P1/P2. The review was source/control-flow only. Compile, tests, build, and dynamic Legacy/Sandbox parity were not run, so E3B.1 is `DONE_WITH_RESIDUAL_RISK`.
- Exact owner field inventories, authoritative history owners, full continuation capture, and E3B owner DTOs remain pending. E3B cannot enable save/load/restore/publish; strict storage, trusted restore/publish, and close checkpoints remain E3C. Career owner history coverage is `INCOMPLETE` and Career persistence remains `UNSUPPORTED`.
- The playable multi-day loop and native UI acceptance remain incomplete.

## 2.103 E3B.2 committed-player-trade history and unknown settlement boundary (2026-11-14)

- E3B ADR addendum adopts a model-private history owner for player-participating committed trades in new trusted Career sessions. The trusted factory must install it before `bootstrapOnce`; ordinary fill and whole FOK batch reserve owner capacity before settlement, then the existing exact transaction publication path assigns monotonic producer identity and publishes the immutable record.
- Source implementation now installs the v1 immutable owner before bootstrap for `GameSessionRuntime.createCareer`, reserves one history slot before each ordinary fill and the full player-participating FOK batch before initiating asset freeze, and publishes only through the exact transaction scope. New trusted Career settlement uses a typed outcome; `NOT_COMMITTED` releases history reservations, audit failure commits and publishes the known fill before freezing, and `UNKNOWN` leaves reservations in doubt and does not publish the unknown fill. The pending latch blocks reentrant order, tick, day and capture paths while allowing the exact committed prefix to publish.
- Unknown settlement uses a distinct `CareerSettlementOutcomeUnknownException` and the approved fixed internal-error message, so the player is not told that an unconfirmed trade committed.
- E3B.2 remains limited to committed trades involving the player. Accepted/cancelled/rejected order lifecycle history and integration into a full E3B frame remain later work. Career history has no save/load/restore route and Career persistence remains `UNSUPPORTED`.
- Independent source review passed after correcting the ordinary/FOK settlement seam so unexpected post-entry failures map to `UNKNOWN`; no unresolved P0/P1 remain. Per the Phase gate, Maven compile/build/tests were not run; fault injection for partial account writes, audit append failure, capacity exhaustion and Legacy/Sandbox parity remains unverified. E3B.2 is `DONE_WITH_RESIDUAL_RISK`; its player-trade owner is not integrated into a full frame. E3B.1 remains `DONE_WITH_RESIDUAL_RISK`; E4 playable loop and native UI acceptance remain incomplete.

## 2.104 E3B.R1 Career RNG owner snapshot (2026-11-14)

- The new trusted Career root has an internal generation-bound capture path for one immutable RNG owner DTO. Capture runs under root → model lifecycle locks and requires a one-use permit bound to the exact model, CareerId, issuing thread, generation and day/phase/logical-tick stamp; it rejects non-trusted Career roots, stale stamps, frozen/in-flight boundaries and unsupported master RNG.
- Revision 1 validates the exact 69-stream Career manifest in canonical registry order and requires `JAVA_RANDOM_LCG_48` algorithm version 1. It preserves each format-1 `RngStreamState` field and does not consume draws. Public Career `captureAllRngStates()` / `getRngStreamIds()` remain denied, and restore remains restricted to an unpublished `RESTORING` candidate.
- A source inventory also found E3B.2 `CareerId` references pointed at a nonexistent `persistence.session.CareerId`; they now use the canonical `model.game.CareerId` type. This correction changes no identity semantics.
- E3B.R1 completes only the RNG owner DTO/capture slice. It does not include OrderBook sequence, other owner DTOs, full-frame consistency, restore, save/load/publish, or career persistence. Independent source re-review passed with no unresolved P0/P1 after correcting a missing type import and stale progress status. No Maven compile/build/tests or runtime parity were performed. Career storage remains `UNSUPPORTED`; E3B/E3C and the playable multi-day loop remain incomplete.

## 2.105 E3B.R2 Career Event/News disabled-policy owner (2026-11-14)

- `CareerEventNewsPolicyOwnerSnapshot` revision 1 records trusted Career identity/capture stamp, fixed policy key/revision `CAREER_EVENT_ISOLATION`, and explicit Event/News `DISABLED` capability states. It is an owner-only in-memory DTO.
- The root route is package-private and issues a one-use permit only for the active trusted Career root. The model validates root-owned Career origin, exact generation/day/phase/tick, quiescent/failure boundary, completed bootstrap, fixed policy, absent `ScenarioEventEngine`/production or isolated News runtime, clear News latch, null event frame, and empty derived event-order state before returning the DTO.
- E3B.R2 completes only the Event/News disabled-policy owner snapshot. Independent source review passed with no findings (P0/P1/P2/P3=0); scoped `git diff --check` found no whitespace errors (tracked documents emitted line-ending warnings). Compile, tests, runtime lock semantics, and Legacy/Sandbox dynamic parity were not run. This slice does not activate Event/News, expose a Career query, integrate the DTO into an all-owner frame, or enable Career capture/save/load/restore/publish. Career storage remains `UNSUPPORTED`.

## 2.106 E3B.4 Career participant account/ledger owner snapshot (2026-11-14)

- Revision 1 `CareerParticipantAccountOwnerSnapshot` records the trusted Career stamp and 37 constructor-derived role/ordinal participant accounts. The root-only route uses a separate one-use permit and preserves the adopted root → model → model `orderBookLock` → `OrderBook.engineLock` → account exclusive → ledger monitor order.
- `AccountLedger` copies current state, its authoritative private audit high-water, and up to 1,000 retained audit entries under one monitor. The owner rejects inconsistent high-water, non-contiguous entries, broken before/after chains, or a last-entry/current-state mismatch; it records retained start and truncation explicitly. The standalone E3B.4 DTO does not claim 30-day/full audit coverage; frozen balances are reconciled with active orders only by the later E3B.5 joint capture cut.
- Independent Terra Max source review passed with no P0–P3 findings. No compile/build/tests, dynamic permit/lock behavior, audit 0/1,000/1,001 boundaries, or Legacy/Sandbox runtime parity were verified. This owner DTO is not an all-owner frame and does not enable Career save/load/restore/publish; Career storage remains `UNSUPPORTED`.

## 2.107 E3B.5 Career OrderBook active-state owner (2026-11-14)

- Architect boundary review confirmed E3B.5 should capture active working orders, original queue/FIFO/index state, actual sequence allocator high-water, matching config, and exact Trader/account participant binding. `PublicMarketActivityJournal` is a separate market-intelligence/activity owner despite being physically stored in `OrderBook`; actor-local `OrderAgeTracker` remains a later NPC owner.
- Reservation reconciliation with E3B.4 is authorized by the adopted E3B ADR, but must use one engine-lock/account-exclusive cut. The existing E3B.4 capture releases its account lease before returning and cannot be composed with a later book capture. The new Phase must keep the lease through both DTO copies and cross-check, preserve source timestamps, reject queue/index/high-water inconsistencies without repair, and fail closed on reservation mismatch/overflow.
- E3B.5 added the revision 1 immutable active OrderBook DTO and same engine-lock/account-exclusive cut with the E3B.4 account snapshot. It preserves raw price-level/FIFO order, exact Trader/account slot mapping, allocator high-water, original timestamps and logical placement ticks; it validates indexes and checked per-account reservations without changing trading writes. Independent source review passed AC1–AC9 with no P0–P3 findings; a narrow re-review confirmed BUY cents arithmetic matches `AccountLedger`.
- No compile/build/tests or runtime concurrency/mode-parity checks were run, following the user's request to avoid over-validation. E3B.5 is `DONE_WITH_RESIDUAL_RISK`; Career storage remains `UNSUPPORTED`. E3B.3 order lifecycle history is `DONE_WITH_RESIDUAL_RISK` (see Gap 2.119); market activity `lastRecordedTick`, actor-local OrderAgeTracker, all-owner frame, E3C durability/restore and the playable multi-day loop remain incomplete.

## 2.108 E3B.6 Career OrderBook public activity owner (2026-11-14)

- E3B.6 added a revision 1 immutable `CareerPublicMarketActivityOwnerSnapshot` and separate root/model/book one-use permit path. Capture follows root → model → model `orderBookLock` → OrderBook `engineLock`, passes the exact permit stamp into the DTO, reads no account and retains no journal/lock alias.
- The DTO copies FIFO events and authoritative `latestSequence`, `droppedEventCount`, `lastDroppedTick`, `lastRecordedTick`, and `earliestCompleteTick` directly from the bounded `PublicMarketActivityJournal`. It does not use `PublicMarketActivityFrame`, which omits `lastRecordedTick`; event sequence gaps and latest sequence above the retained tail remain valid, and saturated drop count / `Long.MAX_VALUE` tick sentinel are preserved. Journal writers, retention and 256-event capacity were not changed.
- Independent source review passed AC1–AC9 with no P0–P3 findings, including narrow re-review of stamp equality. `git diff --check` passed for scoped tracked changes. No dynamic tests, compile, Maven or UI were run, following the user's request to avoid over-validation; permit/thread/lock runtime behavior and Legacy/Sandbox parity remain residual risks. Career storage remains `UNSUPPORTED`; root intelligence/depth, G-06, OrderAgeTracker, all-owner frame, E3C and the playable multi-day loop remain incomplete.

## 2.109 E3B.7 Career root public intelligence owner (2026-11-14)

- E3B.7 is the next owner-only slice for the root `SimulationOwnedPublicIntelligenceJournal`, its private L1/L2 bounded state, and `PublicMarketFactProvider` depth predecessor/cache. They form one root owner with immutable internal sections; E3B.6 OrderBook activity remains separate.
- The DTO must preserve current raw state and sentinels, while explicitly marking production continuity `UNKNOWN_UNPROVEN` and history coverage `INCOMPLETE`/`UNKNOWN`. Capability `PRESENT` means only that bounded state can be copied. The root producer has no sticky partial-failure marker and its sequence/counter overflow contract is unresolved; this slice will not repair or alter those mutations.
- E3B.7 now has detached raw-copy seams for Journal/L1/L2/provider and a package-private root route. The private-constructor root permit binds the active trusted Career root, model, exact current journal, thread, CareerId, generation and full stamp; a private-constructor nested model child permit is issued through a private active-permit identity slot and consumed by Journal while root/model monitors are already held. The public arbitrary-Object-key capture route was removed, so a standalone Journal cannot mint a DTO with caller-supplied key/stamp.
- Independent source-only Reviewer PASS: no P0–P3 findings; AC1–AC6 and AC8 PASS, AC7 PASS_WITH_RESIDUAL. Capture is scoped to root → model quiescent/failure gate → journal monitor → child state monitors. The model gate intentionally avoids the E3B.2 account owner/mutation gate and exact OrderBook dependency. Permit validation under Journal synchronization performs no root/model lock acquisition. Source review found no producer/evaluator/view/provider capture calls, OrderBook/account reads, or retention/writer changes. Compile, tests, Maven, UI and dynamic permit/lock behavior were not run; multiple source files are untracked and lack baseline diff. E3B.7 is `DONE_WITH_RESIDUAL_RISK`; Career persistence remains `UNSUPPORTED`, while complete history, restore/research rebind, E3C and the playable multi-day loop remain pending.

## 2.110 E3B.8 Career G-06 actor-local owner snapshot (2026-11-14)

- E3B.8 adds revision 1 `CareerAnonymousPlayerActivityOwnerSnapshot`, explicitly manifested as owner kind `G06_ANONYMOUS_PLAYER_ACTIVITY` and stable instance `actor.lao_wang`, for the private `StockMarketModel.laoWangAnonymousPlayerActivity` owner. The trusted root → model lifecycle/quiescent → runtime-monitor route uses root/model one-use permits bound to the active trusted Career, generation, thread, day/phase/tick and symbol. The model's existing Career owner readiness gate rejects frozen, closing, failed, or in-flight states; the G-06 latch must remain enabled.
- The immutable copy includes the full accepted config, sequence/tick state, per-side candidate order, raw bounded evidence, source cached score/hypothesis/attention values, idle/decay clocks, pending effect and per-tick applied weights. It does not run observation, recalculate state, consume effects, use RNG, or acquire OrderBook/account/journal locks. The G-06 test-only `CandidateSnapshot` remains unsuitable for continuation.
- `PRESENT` indicates only that current bounded owner state is copyable. Production continuity remains `UNKNOWN_UNPROVEN`, history coverage remains `UNKNOWN`, and the DTO is not connected to Career persistence or a general query. Career save/load/restore/publish remain denied; `CareerStorageCapability` stays `UNSUPPORTED`.
- Independent source-only Reviewer reported no findings or P0–P3; AC1–AC6/AC8 PASS and AC7 PASS_WITH_RESIDUAL. No runtime tests, compile, Maven or UI checks were run under the user's direction to avoid over-validation. Scoped `git diff --check` passed with a line-ending notice on this file; permit/thread behavior, immutable-copy behavior in execution and Legacy/Sandbox parity remain residual risks. E3B.8 is `DONE_WITH_RESIDUAL_RISK`; exact G-06 restore, all-owner frame, other remaining owners, E3C and playable multi-day loop remain incomplete.

## 2.111 E3B.9 Career model market analytics owner (2026-11-14)

- E3B.9 adds revision 1 `CareerMarketAnalyticsOwnerSnapshot` for model-owned `MarketAnalyzer`, `TechnicalIndicatorsCalculator`, `CandlePatternTracker`, Career fresh MACD/K samples, and NPC last-known MACD/K caches. The owner manifest is `CAREER_MODEL_MARKET_ANALYTICS` / `PRIMARY`; capability `PRESENT` means bounded state is copyable, production continuity remains `UNKNOWN_UNPROVEN`, and history coverage is `INCOMPLETE`.
- The trusted root/model route captures at an unfrozen quiescent model boundary using one-use permits bound to the active Career/model/stamp. It copies the synchronized owners without recalculation, tick advancement, callbacks, OrderBook locks, or account locks. Direct Career scalar getters remain denied; last-known caches stay separate from fresh-sample provenance.
- Stock current price/volume, E3B.7 root depth cache, and actor depth Belief remain separate owners. The snapshot is not attached to an all-owner frame and does not change Career persistence; `CareerStorageCapability` remains `UNSUPPORTED`.
- Independent source Reviewer passed AC1–AC8 with P0–P3 findings 0. `git diff --check` passed; the `gaps.md` line-ending notice had no whitespace error, and targeted trailing-whitespace scan for new DTO/Phase/inventory had no hits.
- Tests, compile, Maven, build, UI and runtime capture were not run under the user's request to avoid over-validation. Permit/thread and lock behavior, dynamic immutable-copy behavior, sample tick scenarios and Legacy/Sandbox/RESTORING parity remain residual. Career storage remains `UNSUPPORTED`; see [E3B.9 Phase](../implementation/PHASE_3B_10_E3B_9_CAREER_MODEL_MARKET_ANALYTICS_OWNER.md).

## 2.112 E3B.10 Career Stock quote owner (2026-11-14)

- The revision 1 `CareerStockQuoteOwnerSnapshot` copies detached Stock name/price/previousPrice/volume and model `lastTradeVolume` as independent raw fields. It is marked `PRESENT` only for bounded-copy availability, with production continuity `UNKNOWN_UNPROVEN` and history coverage `INCOMPLETE`.
- The internal root/model capture route uses one-use permits bound to the active trusted Career, model, generation, thread and capture stamp. Under the existing model lifecycle/quiescent gate it copies `Stock.snapshot()` and `lastTradeVolume` without OrderBook/account locks or writer changes. Career `getStock()` remains denied, and public `captureStockSnapshot()` remains an ordinary query rather than owner authority.
- Independent source review passed AC1–AC8 with P0–P3 findings 0. This owner-only slice does not include quote history, all-owner frame integration, persistence/restore, or E3C. Career storage remains `UNSUPPORTED`; permit replay/revocation, runtime lock behavior, failure branches, and Legacy/Sandbox parity were not dynamically verified, and tests/build/compile were not run per the user's instruction to avoid over-validation.

## 2.113 E3B.11 Career identity/trading-day owner (2026-11-14)

- Revision 1 `CareerIdentityDayOwnerSnapshot` now records Career identity/day stamp, exact logical-clock epoch/zone, daily trade/previous-close state, admission receipt high-water, speed, completed close result, and root pacing intent. `CareerTradingDaySnapshot` remains a partial query projection.
- The root/model one-use capture route copies at the existing lifecycle/quiescent boundary. It rejects phase/tick mismatch, `CLOSE_PENDING`, incomplete close result, unresolved freeze/failure, and in-flight mutation; clock source values come from a typed copy of `CareerLogicalClock` rather than recomputation. A completed close retry is allowed when the shared gate recognizes its retained failure reason as historical.
- Independent source review passed AC1–AC8 with no unresolved P0–P3 after closing one AC6 P2; scoped whitespace scan found no trailing whitespace in the new DTO/Phase and edited implementation ranges. No tests/build/compile/UI or dynamic permit/lock checks were run under the user's request to avoid over-validation. Close checkpoints, all-owner frame, and Career persistence remain out of scope; E3C owns scheduler restart semantics and close recovery. Career storage remains `UNSUPPORTED`.

## 2.114 E3B.12 Career PlayerResearch owner (2026-11-14)

- E3B.12 added an immutable Career owner copy for notebook generation/revision/next local ID, ordered hypotheses and attached public/trade evidence, plus the Career research identity sequence high-water. The existing workspace view is a filtered query projection and omits exact owner fields.
- Capture uses a trusted root-issued one-use permit at the root→model lifecycle cut; the notebook copy preserves attached immutable evidence snapshots without rechecking journal/trade retention. Local hypothesis IDs and stable Career IDs are validated against the notebook generation and trusted Career lineage. The model typed bridge runs the shared quiescent/failure gate under its lifecycle monitor.
- Independent source review passed AC1–AC8 with no P0–P3 findings; Architect confirmed the restricted typed bridge is covered by the existing E3B ADR and requires no new ADR. Scoped whitespace scan found no trailing whitespace in the new DTO/Phase and edited source ranges. No tests/build/compile/Maven/UI or dynamic permit/lock checks were run under the user's request to avoid over-validation. Source-history reconciliation, restore, all-owner frame and Career persistence remain out of scope; Career storage remains `UNSUPPORTED`.

## 2.115 E3B.13 Career actor order-age owner (2026-11-14)

- E3B.13 adds revision 1 `CareerActorOrderAgeOwnerSnapshot` with 17 `PRESENT` slots: `MAIN_FORCE:1`, `PLAYER:1`, and `RETAIL_INVESTOR:1..15`. The Player slot is included because `PersonalAI` inherits a real `OrderAgeTracker`; it is not marked `DISABLED` based on current manual-order behavior.
- Each slot preserves the current raw `orderId → creationTimeMillis` map, including empty maps and retained entries. The source ID-overwrite behavior remains unchanged. Main Force and Retail use the Career model clock; the inherited Player tracker uses `Clock.systemUTC()`. The DTO records this binding and does not recalculate timestamps.
- Capture uses the trusted root/model lifecycle cut and an exact actor/tracker-bound one-use child permit for the cross-package `OrderAgeTracker` raw copy. Tracker writes occur after some OrderBook calls release `engineLock`, but remain serialized by model lifecycle/receipt admission; capture therefore does not take `engineLock`, account leases, or add a lock.
- This is an owner-only copy, not complete NPC continuation or lifecycle history. It is not joined to an all-owner frame and does not enable save/load/restore/publish; Career storage remains `UNSUPPORTED`. E3C must separately define restore semantics for the Player wall-clock timestamps.
- E3B.13 Phase and source implementation are `DONE_WITH_RESIDUAL_RISK`. Independent source review passed AC1–AC8 with no P0–P3 findings. Scoped trailing-whitespace scan passed for the new DTO/Phase/inventory files and E3B.13 implementation ranges. General `git diff --check` reports one out-of-scope trailing-whitespace line at `StockMarketModel.java:2160`, preserved to avoid unrelated edits.
- Tests, build, compile, Maven, UI and dynamic permit/thread/lock, clock, and Legacy/Sandbox parity checks were not run under the user's request to avoid over-validation. Permit/thread/lock execution and E3C restore semantics remain residual. Career storage remains `UNSUPPORTED`; actor-age owner is not in an all-owner frame and does not complete NPC continuation or the playable multi-day loop.

## 2.116 E3B.14 Career transaction journal／attribution owner (2026-11-14)

- E3B.14 adds revision 1 `CareerTransactionHistoryOwnerSnapshot` for the bounded `TransactionJournal` and `TransactionAttributionIndex`. It preserves journal FIFO order/capacity, duplicate transaction IDs, attribution iteration order/capacity, all current Transaction scalars, ordered fill values, embedded order scalar values, and stable buyer/seller role/ordinal/account references. The two bounded owners are not aligned or merged; history coverage is `INCOMPLETE`, production continuity is `UNKNOWN_UNPROVEN`.
- The capture is a separate trusted root → model lifecycle/quiescent → model `orderBookLock` → `OrderBook.engineLock` route with one-use root/model/book/transaction permits. Career committed-trade publication occurs after the matching engine lock is released and is serialized by the admitted model lifecycle operation; the engine lock defines the capture cut and is not the writer lock.
- Independent source-only Reviewer passed AC1–AC8 with no unresolved P0–P3 after a narrow re-review corrected the Phase's initial writer/engine-lock description. No tests, compile, build, Maven, UI, dynamic permit/lock behavior, deep-immutability execution, or Legacy/Sandbox parity were verified under the user's instruction to avoid over-validation.
- This owner remains outside an all-owner frame and does not enable save/load/restore/publish; `CareerStorageCapability` stays `UNSUPPORTED`. E3B.3 lifecycle history is `DONE_WITH_RESIDUAL_RISK` (see Gap 2.119); NPC decision owner state, the complete all-owner frame, E3C durability/restore, and E4 playable multi-day loop remain pending.

## 2.117 E3B.15 Career Main Force decision owner (2026-11-14)

- E3B.15 adds revision 1 `CareerMainForceDecisionOwnerSnapshot` for the fixed `MAIN_FORCE:1` actor/account slot. It copies raw phase/cooldown/manual state, decision carry values and the current phase, order-management, risk and limit-pricing parameters through a trusted root → model lifecycle capture route.
- The DTO intentionally excludes RNG, account/ledger, active orders, Stock/market analytics and OrderAgeTracker because those are separate E3B owners. It is not a complete Main Force continuation, does not join an all-owner frame and does not enable save/load/restore/publish; Career storage remains `UNSUPPORTED`.
- Independent source review passed AC1–AC8 with no unresolved P0–P3; a targeted whitespace scan found no hits. Tests, compile, build, Maven, UI, dynamic permit/lock behavior, deep immutability execution and Legacy/Sandbox parity were not run under the user's instruction to avoid over-validation. Remaining actor owner slices, all-owner consistency, E3C durability/restore and the E4 playable multi-day loop remain pending.
- The new DTO, `GameSessionRuntime.java` and progress documents are untracked in the current workspace, and tracked sources contain earlier edits; Git HEAD cannot establish a complete Phase-only diff. The E3B.15 source seams were reviewed directly, with whole-phase scope attribution retained as a residual.

## 2.118 E3B.16 Career Market Maker decision owner (2026-11-14)

- Revision 1 `CareerMarketMakerDecisionOwnerSnapshot` copies the fixed five `MARKET_MAKER:1..5` decision owners, including raw time/trend/mean, `hasPlacedOrder` and `lastOrderTime`, all current offsets/weights/thresholds, and the cooldown policy. It deliberately does not substitute the older relative-age `MarketBehavior.SnapshotState` projection.
- Trusted root → model lifecycle capture binds the active Career stamp and validates five write-once bootstrap actor ordinals, exact class/model/clock, and one-use root/model/actor permits. RNG, account/ledger, active orders, Stock/market inputs, and actor OrderAge remain independent owners.
- Independent source review passed AC1–AC8 with no unresolved P0–P3; targeted whitespace scan found no hits. No tests/build/compile/Maven/UI or dynamic permit/lock/raw timestamp behavior were run under the user's instruction to avoid over-validation. Untracked source files and prior dirty changes prevent a complete Git-baseline Phase-only diff; retain this as a scope-attribution residual.
- Phase status is `DONE_WITH_RESIDUAL_RISK`; this owner remains outside all-owner frame and Career persistence.
- This owner is not in an all-owner frame and does not enable save/load/restore/publish; Career storage remains `UNSUPPORTED`.

## 2.119 E3B.3 Career player limit-order lifecycle history (2026-11-14)

- The full player limit-order history proposal is adopted. E3B and E0 ADR addenda now define the `PLAYER_LIMIT_ORDER` owner, Career-only typed mutation outcomes, player-source capability, E3B.2/E3B.3 joint reservation, cancel-source identity, safe failure classification and no-blind-retry boundary. Architect reviewed the typed outcomes and player-only reservation scope; no architecture blocker remains.
- Formal Phase [`PHASE_3B_10_E3B_3_CAREER_PLAYER_LIMIT_ORDER_HISTORY`](../implementation/PHASE_3B_10_E3B_3_CAREER_PLAYER_LIMIT_ORDER_HISTORY.md) was reopened for rework after source audit found that Career cancellation and LIMIT-fill classification still called the fail-closed `getUserInvestor()` getter. Both now use the existing model-owned `CareerOrderBookTradePublicationAuthority` identity predicate, which validates the exact book, active receipt, lifecycle and engine lock before returning a player-LIMIT boolean; it exposes no player actor alias. The source-level impact was not dynamically reproduced, and the original E3B.3 review did not cover these callsites. AC13 now passes independent source re-review with no P0–P3 findings; rework compile passed.
- E3B.3 includes a root-authorized owner-only DTO capture seam; it is not joined to the all-owner frame and does not enable save/load/restore/publish. Career storage remains `UNSUPPORTED`; Native UI remains deferred.
- No tests/build/runtime/fault-injection checks were run when E3B.3 initially closed. A later shared recovery passed production compile and five focused test classes (22/22), including the AccountLedger owner-key guard; this is not dynamic verification of player limit-order history failure paths. Review found two E3B.3-local compile issues (an unqualified nested reservation type in `OrderBook` and unqualified `HashSet` in owner key reconciliation); both were fixed and independently re-reviewed. Rework production compile and AC13 source review passed; no tests were run. The original failure effect and the successful cancellation/fill paths remain dynamically unverified. Partial account/audit failures, permit/lock/concurrency and Legacy/Sandbox parity remain unverified. Existing dirty tracked files prevent complete Git-baseline scope attribution; overall whitespace checking also reports a preserved unrelated trailing-whitespace line in `StockMarketModel.java`.

## 2.120 E3B.17 Career NoiseTrader decision owner (2026-11-14)

- Revision 1 `CareerNoiseTraderDecisionOwnerSnapshot` records model-owned signal/config values separately from the eight fixed actor slots. Actor snapshots preserve nullable config/quality, raw `traderId` and raw cooldown; they are detached scalar/value copies with stable `NOISE_TRADER:1..8` identity.
- Trusted root → model → actor one-use permits capture at the existing Career lifecycle/quiescent boundary. Capture has no tick, callback, decision, RNG draw, or mutation path. This owner-only DTO is not an all-owner frame and does not enable restore or Career persistence.
- The Phase also includes the E3B.3 AccountLedger seam: four reservation/release methods reject null/wrong owner-key identity before account or audit access; `UserAccount` keeps the exact OrderBook authority gate and existing mutation lease. Two additional E3B.3 compile symbol fixes were made after independent review.
- Terra Max independent source review passed AC1–AC8 and AC10 with no unresolved P0/P1. Its initial targeted Maven command stopped before tests on broader workspace E3B.5 `MatchingMode`, E3B.13 `Map`, E3B.6/E3B.14 capture-permit visibility and E3B.7 journal-helper compile errors. The follow-up shared recovery then passed production compile and five focused classes 22/22, including the NoiseTrader capture and AccountLedger owner-key tests. E3B shared compile recovery AC9 documentation re-review passed with no unresolved P0/P1. E3B.3-local nested-type and qualified-HashSet errors are fixed. P2 residuals include raw cooldown-vs-clamp dynamic coverage, permit replay/malformed roster, legal owner-key mutation, runtime locks and Legacy/Sandbox parity. Career storage remains `UNSUPPORTED`; E3C durability/restore and E4 playable multi-day loop remain pending.

## 2.121 E3B shared owner compile recovery 1 (2026-11-14)

- This follow-up fixes only compile blockers found across existing E3B.5/.6/.7/.13/.14 owner slices; it does not add an owner or change DTO/persistence semantics. The [formal Phase](../implementation/PHASE_3B_10_E3B_SHARED_COMPILE_RECOVERY_1.md) is `DONE_WITH_RESIDUAL_RISK`; AC9 documentation re-review passed with no unresolved P0/P1.
- The [accepted compile-bridge ADR](adr-e3b-owner-capture-compile-bridge.md) selects the existing top-level `MatchingMode`, a fully qualified `Map` type, private `EnumMap`/`EnumSet` defensive-copy helpers preserving enum order/null values, and a constrained public E3B.6 `captureUnderEngineLock` bridge with all existing permit/lock checks intact. E3B.14 `revoke()` remains non-public; the model owner finally revokes it.
- `mvn -q -DskipTests compile` passed. Five focused test classes passed 22/22: `GameSessionRuntimeCareerCaptureTest` 8/8, `SimulationOwnedPublicIntelligenceBoundaryTest` 3/3, `PublicMarketActivityJournalTest` 9/9, `GameSessionRuntimeCareerNoiseTraderDecisionOwnerTest` 1/1, and `AccountLedgerCareerOrderMutationAuthorizationTest` 1/1. Reviewer AC9 documentation re-review passed with no unresolved P0/P1. Runtime permit replay/lock/failure behavior, enum helper edge cases, Legacy/Sandbox parity, full suite and UI were not verified. Career storage stays `UNSUPPORTED`, and no owner-only DTO is connected to an all-owner frame.

## 2.122 E3B.18 Career InstitutionalTraderAI core/cadence owner (2026-11-14)

- E3B.18 adds revision 1 `CareerInstitutionalCoreOwnerSnapshot` for the seven fixed InstitutionalTraderAI slots: FOREIGN 2, INVESTMENT_TRUST 2 and DEALER 3. It preserves each actor's raw cooldown, status, cadence-transfer marker and exact `InstitutionalLegacyCadenceAdapter.firstSeenTicks` entries, including stale sequence keys; unallocated sequence 0 is rejected. Model capture confirms account-gate ownership and rejects duplicate account identity within the seven institutional slots.
- Capture follows the trusted root → model → actor/adapter one-use permit path at the existing Career lifecycle/quiescent boundary. Account ownership checks use the existing short `UserAccount.isBoundTo()` identity monitor; capture acquires no exclusive account lease or new OrderBook lock. It copies all current source-map entries but cannot prove the map had no entries lost earlier; active-order reconciliation and cross-owner consistency belong to the all-owner frame. Production compile and the focused E3B.18 test class (2 tests) passed; independent source review passed AC1–AC10 with no unresolved P0/P1. Tests verify immutable lists and repeat-capture stability; DTO detachment is source-reviewed, not tested by later source mutation. Malformed roster/permit, non-empty stale map, negative raw cooldown, RNG non-mutation, cross-family 37-account uniqueness and Legacy/Sandbox parity are not dynamically covered.
- The adapter's public `snapshot()` also routes through `snapshotAt()` and can update `firstSeenTicks`; the bounded source scan found no production caller. Current actor decision/cadence writes and named-runtime bootstrap are lifecycle-routed. A future production caller must retain the same lifecycle admission. Black Shark/Yongsheng named runtime, Goal/Belief/support/mode/pending state and all other actor state remain separate pending owners. The DTO is not joined to an all-owner frame and does not enable restore, save/load or publish. Career storage remains `UNSUPPORTED`; E3C durability/restore and E4 playable multi-day loop remain pending.

## 2.123 E3B.19 Career NamedAgentRuntime state owner (2026-11-14)

- E3B.19 adds revision 1 `CareerNamedAgentRuntimeOwnerSnapshot` for exactly two compatibility runtime slots: Black Shark `actor.black_shark_capital` → `INSTITUTIONAL:FOREIGN:1`, and Yongsheng `actor.yongsheng_investment` → `INSTITUTIONAL:INVESTMENT_TRUST:1`. Each slot copies the existing `NamedAgentRuntime.ContinuationState` version and all fields, including Goal, progress, history, next sequence, terminal tick, decision count and `goalAwarePath`.
- Trusted root → model lifecycle capture reads fixed private wrapper/runtime references after verifying they still bind to the E3B.18 institutional participant roster. It does not use Career public runtime getters. `AgentGoal` and `GoalProgress` are immutable values; the DTO reconstructs `ContinuationState` to copy the history list. Production compile and the focused test class (2/2) passed; Terra Max independent source review passed AC1–AC10 with no unresolved P0/P1. The Phase is `DONE_WITH_RESIDUAL_RISK`.
- The targeted test covers initial state, both fixed slots, immutable lists, repeated capture, stale generation rejection and the persistence latch. Non-empty Goal/history order, permit replay/wrong-root injection, runtime concurrency, Legacy/Sandbox parity and all-owner consistency are not dynamically covered. Black Shark Belief/GoalShadow/GoalAware/support/mode, Yongsheng support/mode/pending state and other actor owners remain separate pending owners. No all-owner frame, restore or Career persistence is enabled; Career storage stays `UNSUPPORTED`.

## 2.124 E3B.20 Career NamedAgentRuntime roster expansion (2026-11-14)

- Architect approved revision 2 of the same `CAREER_NAMED_AGENT_RUNTIME/PRIMARY` owner. Fixed order is Black Shark → `INSTITUTIONAL:FOREIGN:1`, Yongsheng → `INSTITUTIONAL:INVESTMENT_TRUST:1`, Kevin → `RETAIL_INVESTOR:4`, Lao Wang → `RETAIL_INVESTOR:3`. E3B.19 revision 1 is historical and superseded by the four-slot current producer; no published Career bytes or storage reader exist.
- The model validates the institutional roster plus all 15 retail role/Trader IDs, concrete actor type, Career account-gate membership and unique account identity; Kevin/Lao Wang identity metadata is resolved from the exact retail object, Lao Wang wrapper owner is compared by object identity, and the four NamedAgentRuntime instances must be distinct. Kevin's private final owner is established from retail index 3 at the closed bootstrap callsite; no Career delegate alias is read or returned.
- Capture stays under trusted root/model lifecycle admission and calls each synchronized runtime snapshot; no new writer, decision, RNG, OrderBook lock, account-exclusive lease, restore or persistence was added. The initial reviewer found a package-local Kevin diagnostics accessor that wrote support state outside lifecycle admission; it now rejects Career before runtime read. Production compile passed and the two focused test classes passed 5/5 (owner capture 2/2, Kevin mode class 3/3 including the new rejection case).
- Initial Terra Max review found no P0/P1; its P2 accessor finding was fixed and Terra Max remediation re-review passed, closing P2-1. The cumulative modified/untracked workspace limits complete per-phase diff attribution; no concrete scope creep was identified, retained as a non-blocking residual. Non-empty Goal/history, wrong/replayed permit, runtime races, Legacy/Sandbox parity and cross-family account uniqueness remain undynamically verified. Other character owners, RetailInvestorAI decision state and all-owner frame remain pending; Career storage remains `UNSUPPORTED`.

## 2.125 E3B.21 Career RetailInvestorAI decision-core owner (2026-11-14)

- E3B.21 adds revision 1 `CAREER_RETAIL_CORE/PRIMARY` for exactly 15 trusted Career `RetailInvestorAI` slots. The detached actor state preserves current thresholds/profile inputs, ignore-threshold flag, nullable stop/take levels, cost/PnL/loss/cooldown/last-trade/peak values, order-cancel counter, full raw bot-order-tick map, applied `riskPerTrade`, profile RNG transfer latch, and the two raw `retailCfgCache` inputs used after the next fill/tick. It marks production continuity `UNKNOWN_UNPROVEN` and coverage `INCOMPLETE`.
- Capture is bound to the trusted root/model/thread/Career stamp, uses one model-private child permit per exact roster slot, validates the 15 actor/account bindings under the existing model lifecycle gate, and returns a detached list/map copy. It does not modify actor writers, draw RNG, inspect active OrderBook state, or acquire an OrderBook/account-exclusive lock. Career `PersonalAI` player state and paired bot strategies remain separate owners.
- Production compile passed. Independent source review recommended `PASS_WITH_RESIDUAL`, with no P0/P1 or blockers. Focused tests, runtime permit replay/lock behavior, dynamic detached-copy behavior, Legacy/Sandbox parity and 37-account cross-family uniqueness were not run. `StockMarketModel.RetailStrategyConfig` remains a separate model owner that a future all-owner continuation must preserve or explicitly version. This slice is not an all-owner frame and does not enable save/load/restore/publish. Career storage remains `UNSUPPORTED`; E3C durability/restore and E4 playable multi-day loop remain pending. Cumulative dirty/untracked work limits full per-Phase diff attribution.

## 2.126 E3B.22 Career Retail Strategy Config owner (2026-11-14)

- E3B.22 adds revision 1 `CAREER_RETAIL_CONFIG/PRIMARY` for the current model-owned `RetailStrategyConfig`; it captures all current config scalars including stored `randomTradeProb`, plus the seven `RetailActivityConfig` fields. It uses the stable `RetailLogicModel.name()` and does not reconstruct either config or recompute derived state.
- The trusted root → model capture holds the existing lifecycle/quiescent boundary, consumes an owner-specific one-use root permit, reads the volatile config reference once, and revalidates the capture stamp. Null config/model/activity fail closed. Actor-local `retailCfgCache` and paired adaptive `RetailBotConfig` remain separate owners.
- E3B.22 implementation compile and independent Reviewer result are recorded in the [Phase](../implementation/PHASE_3B_10_E3B_22_CAREER_RETAIL_STRATEGY_CONFIG_OWNER.md). Focused tests, dynamic permit replay/lock behavior, and cross-owner atomicity were not verified; cumulative dirty/untracked work limits full Phase diff attribution. This owner-only DTO does not enable all-owner capture, restore, save/load/publish, E3C or E4. Career storage remains `UNSUPPORTED`.

## 2.127 E3B.23 Career Paired Retail BotStrategy owner (2026-11-14)

- E3B.23 adds revision 1 `CAREER_RETAIL_BOT_STRATEGY/PRIMARY` for the fixed 15 paired `RegimeAwareBotStrategy` slots. It copies each adaptive delegate's raw config, signal state, full regime/arm bandit, and prior/cooldown state; Career requires the expected personality, learning disabled, exact wrapper/delegate type, empty elite roster, and a complete none event effect.
- The bounded source crosswalk and Architect review found the Career strategy config/event writers inside admitted lifecycle/TICK paths, the model mode/profile setters lifecycle-admitted before root ownership, Career actor/runtime/strategy aliases denied, and restore writers restricted to unpublished `RESTORING` candidates. Kevin/Lao Wang shared references are validated against retail slots 4/3 and captured once.
- Capture uses the existing trusted root → model lifecycle boundary and a root-specific one-use permit, invokes synchronized detached raw copies, revalidates the stamp, and revokes in `finally`. E3B.R1 remains the RNG owner; dynamic stream pairing is not claimed here.
- Production compile passed; independent Reviewer returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1. Tests, permit replay, runtime concurrency, detached mutation, Legacy/Sandbox parity and RNG object-to-stream dynamic binding remain unverified. The owner does not join an all-owner frame or enable Career restore/save/load/publish; storage remains `UNSUPPORTED`.

## 2.128 E3B.24 Career PersonalAI owner (2026-11-14)

- E3B.24 adds revision 1 `CAREER_PERSONAL_AI/PRIMARY`, fixed to `PLAYER:1`／`ACCOUNT:PLAYER:1`. It captures raw `PersonalAI.personalAverageCost`, nullable `personalTakeProfitPrice`, and a detached copy of the inherited 26-field `RetailInvestorAI.ActorState`. Parent and subclass values are stored separately; nullable fields, cache-presence/raw values, and stale `botOrderTicks` entries are preserved.
- Capture uses a player-specific root permit and model child permit under the trusted Career lifecycle/quiescent boundary. It validates exact actor/account and account-gate membership, separate parent/subclass model/book/stock bindings, the player `SYSTEM_UTC` clock contract, and unchanged parent book/stock constructor state. It does not expand E3B.21's 15-slot roster or introduce decision, RNG, callback, I/O, restore or persistence behavior.
- Production compile and independent source review passed; AC1–AC10 have `PASS_WITH_RESIDUAL` with no unresolved P0/P1. The reviewer-identified documentation synchronization P2 was corrected by updating owner inventory, GDD progress and this Gap entry; docs-only re-review confirmed the updated status and boundaries. Tests were not added or run. Repo-external aliasing, dynamic thread/lock interleaving, detached mutation, Legacy/Sandbox parity and cross-owner atomicity remain unverified.
- The owner metadata remains `UNKNOWN_UNPROVEN`／`INCOMPLETE`; no all-owner frame is connected and Career storage remains `UNSUPPORTED`. Other NPC Belief/support/mode owners, E3C durable restore/publish and E4 playable multi-day loop remain pending; native UI remains last.

## 2.129 E3B.25A Career root Public Intelligence transition history contract (2026-11-14)

Historical source and failure-contract status from the E3B.25A design phase; current E3B.25B implementation and acceptance status is recorded in Gap 2.130 and the parent/child Phase records below.

- E3B.25A traces the trusted root producer from post-model-tick execution through L1/L2 transition append, bounded retention, views/counters and scheduler failure handling. Source evidence confirms a multi-step, non-atomic producer: L1 is updated/appended before L2, sequence increments precede append, retained history may evict older records, and the scheduler currently swallows ordinary `IllegalStateException` after the model tick.
- Existing committed-trade freeze requires an active trade receipt and cannot authorize a root post-tick history failure. The E3B.25A ADR therefore requires a separate typed post-tick authority, confirmed-prefix/in-doubt semantics, sticky freeze before lock release and scheduler stop before any E3B.25B writer is connected.
- Independent document Reviewer `PASS`, no P0–P3. This Phase changes no runtime, research lookup, Career persistence or UI. Its source/failure contract is recorded in [E3B.25A Phase](../implementation/PHASE_3B_10_E3B_25A_CAREER_PUBLIC_INTELLIGENCE_HISTORY_CONTRACT.md) and [E3B ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b25a-career-root-public-intelligence-transition-history). E3B.25B remains `PENDING` until all five source/authority/coverage/capacity gates are independently reviewed. Career storage remains `UNSUPPORTED`; this is not all-owner history or a playable multi-day loop.

## 2.130 E3B.25B Career public-intelligence history owner gates (2026-11-16)

- E3B.25B-A–F child phases 與 parent AC1–AC12 均完成，parent 狀態為 DONE_WITH_RESIDUAL_RISK。F production compile 與 failure-gate focused class 15/15 通過；獨立 targeted re-review 對 F AC1–AC9、B AC2/3/4/8/9、D AC8–12 與 parent 受影響 AC 為 PASS_WITH_RESIDUAL，無未解 P0–P3。E coverage-start revision 3 另有 compile、focused tests 10/10 及獨立 review evidence。Active-scheduler overflow/restart、after-reservation clean no-op/cancel、executor 雙失敗、動態鎖交錯、JDK read-lock 內部 OOM、repo 外 alias/callback、VM/process failure、Legacy/Sandbox parity 與 dirty-tree diff attribution 仍未驗證；Career storage 仍 UNSUPPORTED，all-owner frame、E3C 與 E4 未完成。
- Trusted fresh-root coverage begins only after journal installation; model bootstrap history is not backfilled. Career source publication now stages bounded source rows/counters by copy-on-write, appends the archive, then publishes the staged source state with one reference update. Live `runSimulationTick()` fault tests cover source candidate-copy and archive-append failures, preserving confirmed prefix and latching history unavailable. This does not claim the entire model tick is atomic or every possible VM failure is recoverable.
- D final implementation review accepted AC3 and AC8 as `PASS_WITH_RESIDUAL`: checked overflow component evidence plus a root tick-overflow test prove no tick advancement/latch for the covered preflight path; archive cancellation component evidence and same-runnable scheduler identity checks support stop ordering. Authority-finally follow-up review also passed. Active-scheduler archive overflow/restart, live after-reservation clean no-op/cancel and executor cancel+shutdown dual failure are not directly exercised. Dynamic lock interleavings, JDK 17 internal read-lock OOM, repo-external aliases/callbacks, VM/process failure and Legacy/Sandbox long-run parity remain unverified; full phase-only diff attribution is limited by the pre-existing dirty/untracked worktree. Parent AC1–AC12 now have recorded outcomes and acceptance is complete; F closed the remaining identity-mismatch issue.
- `StockMarketModel` catches some tick exceptions and can still restore its snapshot boundary/advance trading-day state before root calls the journal. The owner may claim only the journal outputs it actually captures, not that the complete model tick succeeded.
- Career storage stays `UNSUPPORTED`, so this history owner is not a disk continuation feature. E3C restore/publish and E4's player-facing multi-day research/trading loop remain incomplete; native UI acceptance remains last. Career journal replacement/rebind and broader alias closure are reopen conditions for E3C.

## 2.131 E3B.26 Career Black Shark Belief owner (2026-11-15)

- The owner is fixed to `actor.black_shark_capital` / `INSTITUTIONAL:FOREIGN:1`; it is separate from the E3B.20 named-agent Goal owner. Its raw fields are the exact `ActorBeliefEngine.ContinuationState`, actual `lastView`, runtime and model cached modes, `lastEvidence`, observation ticks, ordered current/next queues and `processedNewsIds`.
- The legacy `captureState()` / `restoreContinuationState()` round-trip is lossy for this purpose: capture exposes a projection based on `BeliefView`; restore rebuilds engine state from that projection, resets `lastSubmissionObservationTick`, clears processed News IDs and `lastEvidence`. Neither lossy round-trip path is used as the new owner snapshot source.
- Architect adopted the E3B.26 owner-capture addendum after closing six bounded source gates. `CareerBlackSharkBeliefOwnerSnapshot` revision 1, root/model one-use capture permits and the exact synchronized Belief runtime copy seam are implemented; production compile passed. General and Terra Max independent reviews returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1/P2; the field-level crosswalk P2, AC result alignment P2 and old round-trip wording P3 were corrected and re-reviewed. AC1–10 passed bounded source review, AC11 passed only for the inspected call paths, and AC12 review requirements are complete. The capture requires all model/runtime modes to be `BELIEF_OFF`, verifies the trusted Black Shark / `INSTITUTIONAL:FOREIGN:1` binding and Career News-disabled policy, and copies the actual raw fields without changing gameplay state.
- No tests, dynamic alias, permit replay/wrong-thread, lock interleaving, non-empty-state or failure-injection validation were run. Legacy/Sandbox dynamic parity, diagnostics continuation, cross-owner consistency and complete dirty-tree diff attribution remain unverified. Owner metadata remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; the snapshot is not itself an all-owner frame. E3B.36L adds a separate typed codec and decoded-value detached restore, but this does not enable Career disk save/load or publish.
- Career Belief/News 行為仍未改變；E3B.25B-E 的 coverage-start revision 3 已通過獨立 PASS_WITH_RESIDUAL，其 parent E3B.25B AC1–AC12 已完成並為 DONE_WITH_RESIDUAL_RISK。E3B.25B-F failure containment 的 focused class 15/15、compile 與 targeted re-review 均完成。CareerStorageCapability 仍為 UNSUPPORTED，E3C 與 E4 playable loop 未完成，原生 UI acceptance 繼續 deferred。

## 2.132 E3B.27 Kevin cadence/support/tactical cache owner (2026-11-16)

- Architect adopted the narrow owner manifest as an E3B ADR addendum: Kevin profile/policy raw state, support callback cache and tactical decision cache are a separate revision-1 owner bound to actor.kevin / RETAIL_INVESTOR:4. Diagnostics history, Risk/Goal/mode, restore and all-owner frame remain outside this owner. Career News observation must be null at the tactical monitor or capture fails closed.
- Phase E3B.27 AC-SOURCE-0 and runtime implementation passed independent review as `PASS_WITH_RESIDUAL`. AC1 is PASS; AC2–AC6 are PASS_WITH_RESIDUAL, with no unresolved P0/P1/P3. Revision-1 detached DTO and root→model→coordinator→support/cadence→tactical capture chain are implemented; production compile passed and focused owner-snapshot test passed 4/4. Tests cover trusted factory provenance, representative non-empty state with ordered intents, immutability/source detachment, non-null News rejection, partial-copy failure, cross-root/root-permit replay rejection, and `CLOSE_PENDING`/`AFTER_MARKET` identity phase behavior. The child-monitor/full-stamp P1 was fixed by moving full root/model stamp checks outside the coordinator monitor; public-surface P2 was closed by removing unused helpers and narrowing permit revocation visibility. Current locators are synchronized in the Phase. Architect ruled to reject `CLOSE_PENDING` and leave `AFTER_MARKET` admissible at the identity layer. Wrong-thread permit variants, every child replay/stale-stamp case, dynamic lock interleavings, complete live phase flow, Legacy/Sandbox parity, and complete dirty-tree attribution remain unverified.
- This owner will not enable Career save/load or claim complete Kevin/Career continuation. Career storage remains UNSUPPORTED; E3C, remaining NPC owners, all-owner consistency and E4 playable loop are incomplete.


## 2.133 E3B.28 Kevin RiskRecoveryPolicy exact owner capture (2026-11-16)

- `CAREER_KEVIN_RISK_RECOVERY/PRIMARY` revision 1 is fixed to `actor.kevin` / `RETAIL_INVESTOR:4`; it captures the shared `RiskRecoveryPolicy` once through the coordinator reference used by both the goal-aware strategy and risk adapter. Career's current Kevin mode remains `LEGACY`.
- The generic `StateSnapshot` constructor strips `trackedGoalId` and rejects negative `stableTicks`. The source writer increments `stableTicks` and updates `lastEvaluationTick` before the `Evaluation` constructor rejects a negative counter, so a failing evaluation can leave raw partial state. E3B.28 therefore uses a package-private synchronized owner-copy seam and preserves the raw counter and previous nullable evaluation without changing writers or strategy behavior.
- Production compile passed and the focused E3B.28 owner snapshot class passed 3/3. Independent implementation review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1; its DTO path P2 was fixed and docs-only re-review returned `PASS` with no unresolved P0–P3; long-run overflow, dynamic permit/thread/lock behavior, Legacy/Sandbox parity and complete dirty-tree attribution remain unverified.
- This owner is not an all-owner frame and does not enable Career save/load/restore/publish. `CareerStorageCapability` remains `UNSUPPORTED`; E3C and E4 playable multi-day research/trading are incomplete, and native UI remains last.

## 2.134 Career archive research bridge (E3B.29 completed 2026-11-17)

- **Delivered state:** E3B.29 added trusted Career-only pages over the confirmed post-installation L1/L2 prefix and an explicit archive-evidence attach route. Existing `PlayerResearchNotebook` bounded queries still serve their original 512-record/600-tick view and 20-option cap; players can now select older records that remain in the archive during the same trusted Career session.
- **Outcome:** The same-session browse-and-attach gap described here is closed. Production compile passed, focused tests passed 12/12, and independent review returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1.
- **Boundary:** Records remain anonymous signal/activity transitions, not raw OrderBook events or actor identity. Coverage remains `UNKNOWN`/`INCOMPLETE`; empty/unknown coverage does not mean no activity or complete history. Existing bounded APIs and expiry semantics remain unchanged. Cursor is opaque and immutable; pages are pinned to the confirmed high-water and limited to 20 records.
- **Fail-closed contract:** `IN_DOUBT`, sticky history failure, active reservation/candidate/failure authority, or source/archive mismatch makes the archive unavailable. A proven `PREVENTED` no-op may expose only the preceding confirmed prefix. Page metadata reports archive-owned pass outcome; a root preflight prevented before reservation does not mutate archive metadata or the confirmed prefix.
- **Residual:** Focused tests do not directly exercise the full fail-closed query matrix or duplicate/evidence-limit behavior through the archive attach route. The checkout has extensive cumulative dirty/untracked work, limiting full baseline diff attribution.
- **Next boundary:** Cross-generation evidence verification/rebind, all-owner continuation, Career save/load/restore, E4 multi-day playable loop, 30-day completeness, actor attribution and UI acceptance remain outside E3B.29. Career storage remains `UNSUPPORTED`; native UI stays last.

## 2.135 Career close cancellation typed proof (E3B.30A completed 2026-11-17)

- **Delivered state:** All `NEW_CAREER` close cancellations now use an exact one-use typed authority and return overall outcome plus per-scope account/book/public-activity/player-history/reservation evidence. A raw Career without the E3B.3 history owner records `NOT_PROVIDED` and retains `UNKNOWN/INCOMPLETE` lineage. Unknown or partial commit latches close and order admission; only positively confirmed `NOT_COMMITTED` can retry.
- **Evidence:** Production compile passed; `StockMarketModelCareerCloseTest` passed 16/16. Independent review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. AC1/5/6/10/11 passed; AC2/3/4/7/8/9 passed with residuals recorded in the [Phase specification](../implementation/PHASE_3B_10_E3B_30A_CAREER_CLOSE_TYPED_CANCELLATION_PROOF.md).
- **Residual:** Full exact-authority mismatch/replay/thread/day/phase matrix and owner-present successful history publication were not tested; Legacy/Sandbox/manual/cancel-all focused regression was not run; catch-path OOME could bypass the later engine unlock; accumulated dirty/untracked files limit full Phase diff attribution. These are P2 follow-ups.
- **Boundary:** This Phase does not create the E3B.30 close-finalization signal/daily summary owner and does not enable Career storage, restore, persistence or E4. E3B.30 has adopted E0/E3A/E3B ADR addenda and its [Phase specification](../implementation/PHASE_3B_10_E3B_30_CAREER_CLOSE_SUMMARY_HISTORY.md). G1/G2/G5 are source-crosswalk PASS and G4 is PASS_WITH_RESIDUAL. The close-summary latch is wired through the enumerated root/model mutation, close, advance, scheduler and capture routes; direct external account aliases are not drained or claimed blocked. G3 source and runtime reviews signed off `PASS_WITH_RESIDUAL`; see Gap 2.136. `CareerStorageCapability` remains `UNSUPPORTED`; E3C and E4 remain, with native UI deferred until gameplay completion.

## 2.136 Career close-summary history owner (E3B.30 completed 2026-11-17)

- **Delivered state:** Trusted `GameSessionRuntime.createCareer()` installs an in-memory root-owned daily close-summary history owner. Root close performs exact source preflight, reserves a monotonic producer sequence, invokes the typed E3B.30A close, reconciles order/account state and before/after stamps, then confirms one immutable summary. Retry consumes a fresh sequence; unknown or mismatched outcomes latch the session and block further gameplay mutation/capture/close/advance/scheduler routes. A trusted `IN_DOUBT` duplicate returns the model-owned result; Career trading-day status remains readable.
- **Evidence:** Production/test compilation through focused Maven run passed: `GameSessionRuntimeCareerDailyCloseSummaryHistoryTest` 3/3 and `StockMarketModelCareerCloseTest` 16/16 (19/19 total). G3 source review and post-implementation review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. AC5 and AC7 passed; other ACs passed with residuals recorded in the [Phase specification](../implementation/PHASE_3B_10_E3B_30_CAREER_CLOSE_SUMMARY_HISTORY.md).
- **Residual:** Dynamic root/model/account/order-book lock interleavings were not executed. Root-wide `assertCareerCloseSummaryAvailable()` also rejects several read-only routes after latch, beyond the enumerated mutation/capture boundary; only the Career trading-day status read was explicitly kept available. External account aliases are not drained. No full Maven/UI/storage durability suite was run.
- **Boundary:** This is an in-memory summary owner, not durable Career continuation. `CareerStorageCapability` remains `UNSUPPORTED`; all-owner frame, strict backend proof, save/load/restore/publish, durable close checkpoints, E4 multi-day research/trading and native UI remain incomplete. The next independent E3C slice is Windows strict-storage capability proof; do not enable Career persistence until the rest of E3 continuation and restore/publish gates pass.

## 2.137 Career storage capability preflight ordering (E3C.1 completed 2026-11-17)

- **Delivered state:** `GameSessionPersistenceService` now asks the root-owned runtime to reject active Career persistence before invoking the external repository capability callback. An override returning public `STRICT_DURABLE` cannot authorize Career and is not called during the Career preflight.
- **Evidence:** `GameSessionPersistenceCareerGateTest` passed 4/4. Independent narrow review returned `PASS`, no P0–P3.
- **Boundary:** Legacy/Sandbox capability behavior and closed-runtime global inventory/deletion remain covered by the focused class. No Career bytes were read or written; Career storage remains `UNSUPPORTED`.
- **Remaining:** Windows strict replacement/durability, real target identity, all-owner continuation frame, restore/publish, and E4 multi-day gameplay are still open. No full suite, UI, syscall trace, or power-loss test was run.

## 2.138 Career day lifecycle formal application commands (E4.1 completed 2026-11-17)

- **Delivered state:** Formal query now exposes the immutable generation-bound Career day snapshot. The formal command gateway delegates open, typed close, and advance-to-next-day commands to the existing root runtime.
- **Evidence:** Production compile passed. Independent source review returned `PASS_WITH_RESIDUAL`, no unresolved P0/P1; its Boolean feedback P2 was fixed and re-reviewed closed. No tests were added or run per the user's request to keep verification light.
- **Boundary:** Root remains the scheduler owner; Legacy/Sandbox and preview commands do not execute Career lifecycle operations. This adds no News/events, storage, restore/publish, or UI.
- **Residual:** Formal-facade multi-day runtime behavior was not dynamically exercised. Career storage remains `UNSUPPORTED`; the full E4 gameplay loop and native UI remain incomplete.

## 2.139 Career in-memory play session host (E4.2 completed 2026-11-17)

- **Delivered state:** `CareerPlaySession.start(seed, clock)` creates a trusted Career root and privately owns its lifecycle; callers receive generation plus detached formal query/command facades. Its in-memory gateway owns no persistence service and rejects save/load before repository access.
- **Evidence:** Production compile passed. Independent review `PASS_WITH_RESIDUAL`, no unresolved P0–P2; a fatal-cleanup error-priority P2 was fixed and re-reviewed closed. No tests were added or run per the user's request.
- **Boundary:** No model/runtime/repository references are exposed; root remains the sole scheduler. Closing the host discards the unsaved Career. No UI, event/news, restore/publish, or storage capability was added.
- **Residual:** Host create/use/close and multi-day behavior were not dynamically exercised. `CareerStorageCapability` remains `UNSUPPORTED`; the full research/trading event loop remains incomplete.

## 2.140 Career formal speed controls (E4.3 completed 2026-11-17)

- **Delivered state:** Generation-bound formal query/command now exposes the current Career speed and changes it through the existing `GameSessionRuntime` root-owned scheduler. It reuses the adopted `PAUSED/NORMAL/FAST/TURBO` values; no scheduler or gameplay rule was added.
- **Evidence:** `mvn -q -DskipTests compile` passed. Independent narrow source review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. No tests were added or run, following the user's request to keep verification light.
- **Boundary:** Legacy/Sandbox/preview do not execute the Career command. Career storage remains `UNSUPPORTED`; this does not complete E4 multi-day play or UI.
- **Residual:** Formal-facade speed changes were not dynamically exercised.

## 2.141 Career daily close summary player query (E4.4 completed 2026-11-17)

- **Delivered state:** A generation-bound formal query returns the immutable, ordered list of confirmed `CareerCloseSummary` facts for the trusted Career root. Runtime reuses the E3B.30 owner snapshot and same-cut identity/day reconciliation; the facade never receives owner internals.
- **Evidence:** Production compile passed. Independent source review returned `PASS_WITH_RESIDUAL`, no unresolved P0/P1. No tests were added or run, following the user's request to keep verification light.
- **Boundary:** Only `day`, `referencePrice`, and `hadTrade` are exposed, plus the view's session generation. `CLOSE_PENDING`, retry, missing/incomplete owner, `IN_DOUBT`, raw/non-Career, stale, and preview paths fail closed. Career storage remains `UNSUPPORTED`.
- **Residual:** Dynamic successful close/history, stale-generation, and fail-closed query cases were not run; whole-list projection cost grows linearly with completed days. Cumulative dirty/untracked workspace limits full Phase diff attribution; reviewer signoff covers the E4.4 call path.

## 2.142 Career player LIMIT lifecycle history query (E4.5 completed 2026-11-17)

- **Delivered state:** Trusted Career now has a generation-bound formal query for a specified confirmed closed day. It reuses the E3B.3 root-issued owner capture and projects only the player's LIMIT accepted, rejected, filled, and canceled events into an immutable view; open days, `CLOSE_PENDING`, frozen/failure states, stale roots, and unavailable owner state fail closed.
- **Evidence:** `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, no unresolved P0/P1/P2; no tests were added or run per the user's request.
- **Boundary:** Only player-owned lifecycle fields are exposed. MARKET/FOK/NPC history, execution-price join, UI, persistence, restore/publish, and Career storage remain out of scope; storage remains `UNSUPPORTED`.
- **Residual:** Closed-day empty/success, per-event mapping, self-cross, stale/untrusted, and failure paths were not dynamically exercised. Whole-owner capture cost grows with Career LIMIT history; cumulative dirty/untracked workspace limits full Phase diff attribution.

## 2.143 Isolated Windows Career byte-backend candidate (E3C.2 completed with residual risk 2026-11-25)

- **Delivered state:** The explicit harness uses JNA 5.19.1 and live Windows directory handles. It opens the volume root through a fully qualified `\??\C:\` NT path with `NtCreateFile`, then walks each workspace component relative to its held parent using `FILE_OPEN_REPARSE_POINT` and checks reparse state, volume, and file identity. It creates a unique scratch directory and single-basename source through relative `FILE_CREATE`, writes and flushes the bounded payload, and marks source/directory for deletion only after re-reading the same live handle and matching its file ID, volume, type, and reparse state. The scratch directory denies other opens while the source is created. It never calls rename and always returns `NOT_REPLACED`.
- **Evidence:** `mvn -q -DskipTests compile` passed. Independent Terra Max source review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. Initial P1 findings in JNA Structure reflection visibility, public NtDll exposure, cleanup authorization, and root-handle provenance were corrected and re-reviewed. No tests or native harness were run.
- **Boundary:** `CareerStorageCapability` remains `UNSUPPORTED`; E3C.1 no-I/O preflight, V1/V2 and existing slots are unchanged. This preflight is not strict durability proof. Native runtime behavior, actual volume guarantees, crash/power-loss durability, all-owner continuation, and Career restore/publish remain open.
- **Residual:** The source gate uses the relative-root, single-component `FILE_CREATE` path and does not rely on the ambiguously documented `OBJ_DONT_REPARSE` combination. Component-by-component `FILE_OPEN_REPARSE_POINT` plus handle attribute inspection is an inference composed from Microsoft API documentation and moderator guidance, not a blanket guarantee across Windows versions/filesystems. The root handle comes from `NtCreateFile`; NT-root path/JNA ABI, held-root/reparse/namespace behavior, and Windows scratch cleanup were not run in a native harness. No rename path exists, so candidate emits only `NOT_REPLACED`; any future rename path must map every post-call result to `COMMIT_UNKNOWN`. Project markers remain location hints, not trusted workspace authorization.

## 2.144 Career Kevin execution-mode owner (E3B.31 completed 2026-11-17)

- **Delivered state:** Trusted Career now has a revision-1 immutable owner snapshot for the raw model strategy mode, model migration flag, and Kevin coordinator strategy mode, bound to `actor.kevin`／`RETAIL_INVESTOR:4`. Capture checks E3B.20 `goalAwarePath` coherence under the existing root → model lifecycle → coordinator → runtime lock order and fails closed on mismatch.
- **Evidence:** Source crosswalk closed bootstrap/identity, Career coordinator alias, all writer, and setter/capture lock-order gates. Production compile passed; independent source review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. No tests were added or run per the user's request.
- **Boundary:** This is an owner-only capture. It does not enable Career mode changes, restore, all-owner frame, persistence, E4 integration, or UI; Career storage remains `UNSUPPORTED`.
- **Residual:** Permit replay/thread behavior, dynamic lock interleavings, deliberately inconsistent owner values, Legacy/Sandbox parity, and complete dirty-tree diff attribution were not dynamically verified. E3B.31 is owner-only and is not yet part of an all-owner frame.

## 2.145 Career Lao Wang Belief owner (E3B.32 implementation 2026-11-17)

- **Delivered state:** Trusted Career now has a revision-1 detached Belief-owner capture bound to `actor.lao_wang`／`RETAIL_INVESTOR:3`. The capture preserves raw model/wrapper/runtime modes and origin/V2 latches, diagnostic capacity, actual Belief view/evidence, ordered queues/trace, counters, and exact signed `ActorBeliefEngine.ContinuationState`; it accepts only Career `LEGACY`／`BELIEF_OFF` with Event/News isolated.
- **Evidence:** Owner capture production compile and independent review `PASS_WITH_RESIDUAL`, no unresolved P0/P1. E3B.36L later added a bounded codec and detached restore from decoded state; production compile passed and independent narrow review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. No tests were added or run per the user's request.
- **Boundary:** E3B.32 remains a capture-only owner phase; its separate E3B.36L child now supports detached decoded restore. No all-owner frame, Career persistence, E3C, or UI was enabled. `CareerStorageCapability` remains `UNSUPPORTED`.
- **Residual:** Permit replay/wrong-thread cases, dynamic lock interleavings, non-empty runtime state, Legacy/Sandbox parity, diagnostics shadow use, and full dirty-tree attribution are not dynamically verified. Queues/trace/evidence over 4096 fail closed; this capture bound does not cap live queues.

## 2.146 Career named Institutional tactical cache owner (E3B.33 implementation 2026-11-17)

- **Delivered state:** Revision-1 detached capture binds the two fixed named owners: Black Shark `actor.black_shark_capital`／`INSTITUTIONAL:FOREIGN:1` and Yongsheng `actor.yongsheng_investment`／`INSTITUTIONAL:INVESTMENT_TRUST:1`. It preserves each adapter's raw nullable `lastDecision`, `lastDecisionTick`, and all 21 `InstitutionalDecision` fields without reconstruction.
- **Evidence:** Production `mvn -q -DskipTests compile` passed after the capture stopped reusing the full Institutional roster validator, which would acquire account monitors. Independent source review and re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. No tests were added or run per the user's direction.
- **Boundary:** This is an owner-only capture under root → model lifecycle → one adapter monitor. It does not enable an all-owner frame, restore, save/load/publish, gameplay changes, or UI. `CareerStorageCapability` remains `UNSUPPORTED`.
- **Residual:** Permit replay/wrong-thread behavior, dynamic lock interleavings, non-empty cache values, Legacy/Sandbox parity, and full dirty-tree attribution were not dynamically verified; Career continuation remains incomplete.

## 2.147 Career E0-8 named-actor inference (DONE_WITH_RESIDUAL_RISK)

- **Current state:** The user adopted Balanced values and previous-confirmed-frame timing. E4.6 has a detached player candidate query and a separate Kevin actor-local accumulator; production compile passed and independent source review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. E4.8's fixed-seed one-day integration test confirms Kevin's prior-confirmed-frame misread and same-tick tactical decision; focused test 1/1 and independent review/re-review `PASS`, with no unresolved P0–P3.
- **Architecture boundary:** The adopted [E0-8 ADR](adr-career-e0-8-named-actor-inference.md) limits scoring to anonymous confirmed public projections, keeps player research and Kevin inference separate, and sends only the latest completed frame one way before a model tick. L2 `firstObservedTick` prevents an ongoing signal from being counted again in overlapping snapshots. Raw `PublicMarketActivityEvent`, actor/order truth, and G-06 PLAYER attribution remain excluded.
- **Execution boundary:** Kevin's own inference can temporarily route only his eligible Career decision through the existing Goal/Risk/OrderIntent/OrderBook path. E4.8 observes the same-tick tactical decision and confirms `LEGACY` restoration with the global migration flag disabled. Actual accepted order/fill and resulting public market reaction remain dynamically unverified.
- **Boundary:** Career News remains gated; `CareerStorageCapability` stays `UNSUPPORTED`, so Kevin's new decision state is not resumable; native UI remains deferred. See [E4.6 Phase](../implementation/PHASE_3B_10_E4_6_CAREER_NAMED_ACTOR_INFERENCE.md) and the [adopted tuning decision](../design/CAREER_E0_8_NAMED_ACTOR_INFERENCE_PROPOSAL_NOT_ADOPTED.md).

## 2.148 Career Kevin E0-8 misread owner (E3B.34 complete with residual risk)

- **Source gap:** E4.6's `CareerKevinNamedActorMisreadRuntime` changes Kevin's eligible decision path but has no continuation DTO/capture route. Its accumulator has raw ordered evidence points, duplicate-count watermarks, source/decay ticks, availability and a latest evaluation; the player-side candidate is a different owner.
- **Decision:** E3B ADR addendum E3B.34 authorizes one owner-only revision-1 snapshot `CAREER_KEVIN_NAMED_ACTOR_MISREAD/PRIMARY`, bound to `actor.kevin` / `RETAIL_INVESTOR:4`. The body distinguishes actual lazy null (`NOT_YET_INITIALIZED`) from initialized state; capture must not construct or normalize state.
- **Scope/boundary:** This Phase adds only the Kevin owner capture. It does not add an all-owner frame, player candidate owner, generation rebind, restore, save/load, News, or UI. `CareerStorageCapability` remains `UNSUPPORTED`.
- **Evidence:** Revision-1 owner-only capture and immutable detached DTO are implemented. Production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. Actual slot-4 coordinator binding is supported by the sole construction site and `private final owner` source evidence.
- **Residuals:** Permit replay/wrong-thread/stale-stamp matrices, dynamic lock interleavings, non-empty state parity, and Legacy/Sandbox parity remain unverified. The player-side candidate accumulator, all-owner frame, cross-generation restore, and Career persistence remain outside this slice; `CareerStorageCapability` is still `UNSUPPORTED`.

## 2.149 Career player E0-8 candidate owner (E3B.35 complete with residual risk)

- **Source gap:** E4.6's player candidate is held by a separate root-owned `CareerNamedActorInferenceRuntime`. It receives confirmed public frames, but the public transition archive stores only semantic transitions and omits unchanged frames and unavailable/incomplete inputs; history coverage is `UNKNOWN`/`INCOMPLETE`, so the candidate cannot be claimed exactly reconstructible from archive or projection.
- **Decision:** E3B ADR addendum E3B.35 adopts revision-1 owner `CAREER_PLAYER_NAMED_ACTOR_INFERENCE/PRIMARY` and exact raw detached capture. Trusted roots must have the eager runtime and matching generation; null fails closed.
- **Evidence:** Runtime and accumulator raw-state owner capture is implemented. Production compile passed; independent Terra Max full-phase re-review returned `PASS_WITH_RESIDUAL`, closed the initial AC5 re-entry P1, and found no unresolved P0/P1. No tests were added or run.
- **Boundary:** Root capture rejects lifecycle re-entry and active history passes; model boundary rejects active root tick authority/inference frame and rechecks the stamp. It adds no query, all-owner frame, restore, save/load, News, or UI. `CareerStorageCapability` remains `UNSUPPORTED`.
- **Residuals:** Unknown-revision decode is not exercised because no decoder exists. Permit replay/wrong-thread/stale-stamp variants, dynamic lock interleavings, non-empty parity, Legacy/Sandbox parity, and complete dirty-tree attribution remain unverified. Full frame/rebind/restore and Career persistence remain pending.

## 2.150 Career committed player-trade owner capture and blocked all-owner frame

- **All-owner status:** Architect E3B.36 review blocks composing the current owner-only snapshots. Separate root/model lifecycle entries do not establish a shared cut; a continuous account mutation boundary and complete public-intelligence history are not proven; Lao Wang has a separate continuation owner to reconcile. `CareerStorageCapability` remains `UNSUPPORTED`.
- **Smallest authorized slice:** E3B.36A adds a trusted detached capture for the E3B.2 `PLAYER_COMMITTED_TRADE / PLAYER_PRIMARY` owner only. The capture validates the root/model stamp and existing quiescent failure gates under root lifecycle → model lifecycle → `orderBookLock` → OrderBook engine lock.
- **Required consistency checks:** Reject nonzero `preparedReservations`, non-COMPLETE owner coverage, any entry sequence other than 1..N, or `lastSequence != entries.size()`. The equality check rejects a settlement sequence already consumed by `markSettled` whose exact publication has not appended its entry. Keep actual trade-history coverage distinct from the overall continuation `UNKNOWN_UNPROVEN` / `INCOMPLETE` status.
- **Evidence:** E3B.36A owner-only capture is implemented. Production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`; the initial permit-revocation P1 was fixed and no unresolved P0/P1 remain. No tests were added or run.
- **Boundary:** This does not compose a full frame, access account locks, backfill from the bounded TransactionJournal, admit `CLOSE_PENDING`, add persistence/restore/publish, or change matching/settlement. Dynamic lock interleavings, permit misuse, and failure injection remain unverified. See [E3B.36A Phase](../implementation/PHASE_3B_10_E3B_36A_CAREER_COMMITTED_PLAYER_TRADE_OWNER_CAPTURE.md).

## 2.151 Career Lao Wang support continuation owner (E3B.36B)

- **Source gap:** E3B.20 captures the four named `NamedAgentRuntime` slots and E3B.32 captures Lao Wang Belief, but the private `LaoWangRuntimeSupport` is a separate synchronized mutable owner with counters, decision/observation traces and a source-evaluation watermark.
- **Decision:** E3B.36B adopts revision-1 `CAREER_LAO_WANG_SUPPORT/PRIMARY`, fixed to `actor.lao_wang` / `RETAIL_INVESTOR:3`. It is captured only under the trusted Career `LEGACY`/`BELIEF_OFF`, Event/News-isolated, root → model → wrapper → support monitor boundary. Its continuation snapshot is diagnostic evidence; this capture does not add gameplay behavior.
- **Evidence:** Revision-1 owner-only capture is implemented from the existing exact synchronized `captureContinuationState()` source. It preserves raw counters, nullable evidence and sentinel ticks; unsupported, malformed, or future-tick state fails closed. Final production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. No tests were added or run.
- **Boundary:** The DTO remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; it does not capture Lao Wang tactical or Goal-aware/lifecycle owners, compose E3B.36, or enable restore, save/load, publish, E3C, or UI. The account writer cut and complete public-intelligence input history remain unresolved, so all-owner continuation stays blocked.
- **Residual:** Non-empty capture, permit misuse/wrong-thread cases, dynamic lock interleavings, Legacy/Sandbox mode parity, and complete dirty-tree attribution are not verified. The full symbol stamp reads Stock identity outside the wrapper/support monitors. See [E3B.36B Phase](../implementation/PHASE_3B_10_E3B_36B_CAREER_LAO_WANG_SUPPORT_OWNER.md).

## 2.152 Career trade/book/account common cut (E3B.36C completed 2026-11-17)

- **Delivered state:** A trusted, fixed-purpose root route captures the committed-player-trade owner first, then the 37 participant accounts/ledger and active OrderBook with reservation reconciliation while preserving one continuous root → model → `orderBookLock` → engine-lock cut and the existing account-exclusive lease.
- **Evidence:** Production compile passed. The focused `GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest` passed 1/1 with a real Career player fill and a live NPC reservation/order; stale generation rejected without preventing a later valid capture. Independent Terra Max re-review returned `PASS_WITH_RESIDUAL`; the initial permit-lifecycle P1 was fixed, with no unresolved P0/P1.
- **Boundary:** Exactly three owners are returned. Overall continuity remains `UNKNOWN_UNPROVEN`, coverage remains `INCOMPLETE`, and `CareerStorageCapability` remains `UNSUPPORTED`. This does not provide the all-owner frame, restore, save/load, publish, or playable behavior.
- **Residual:** Second root-permit issuance failure and deliberately inconsistent reservation rejection were not dynamically injected; both are supported by source review only. Full suite, stress, UI, and runtime Career persistence were not tested.

## 2.153 Career in-memory two-day gameplay loop (E4.7 completed 2026-11-17)

- **Delivered state:** `CareerPlaySession.start()` now starts the trusted root-owned scheduler. Through the existing formal query/command boundary, a fixed seed completes two 1,200-tick Career days with public evidence, a player hypothesis, a real LIMIT fill, close summaries, carried account/research, and a next-day order.
- **Evidence:** `GameSessionRuntimeCareerPlayableLoopTest` passed 2/2; independent review and re-review passed with no unresolved P0–P2. The focused path verified ACCEPTED/FILL events against the same order ID and compared carried public/trade evidence values.
- **Boundary:** This proves same-process memory continuation only. Career storage remains `UNSUPPORTED`; it does not prove the 20–30 day retention window, cross-process save/load, Career ID through a player query, or native UI/application entry.
- **Residual:** The Career ID is held by the fixed trusted root lineage but is not exposed through a formal player query. The test verifies same root and generation continuity; 20–30 day gameplay and storage remain open.

## 2.154 Career E0-8 named-actor reaction (E4.8 completed with residual risk, 2026-11-17)

- A fixed-seed Career integration test now reaches the adopted Kevin score and distinct-tick thresholds from a prior confirmed anonymous frame during Day 1. The captured source tick is strictly earlier than the active decision tick; the same tick records Kevin's Goal-aware tactical decision.
- The test confirms the coordinator returns to `LEGACY` after that tick and the global migration flag remains disabled. The player's formal candidate query stays generation-bound and detached; public activity attribution remains `UNKNOWN`.
- Focused test `GameSessionRuntimeCareerNamedActorInferenceLoopTest` passes 1/1. Independent review/re-review `PASS`; all P2 findings were closed. No production API or runtime contract changed.
- This does not prove an accepted Kevin order, fill, player-visible causal market reaction, Career persistence, 20–30 day retention, or native UI. Career storage remains `UNSUPPORTED`.

## 2.155 Career twenty-day in-memory gameplay loop (E4.9 completed with residual risk, 2026-11-17)

- A fixed-seed trusted Career root completed 20 trading days × 1,200 root ticks with formal close/advance/open commands. The detached close-summary query returned all 20 ordered days.
- The Day 1 hypothesis and immutable public/trade evidence snapshots remained unchanged through Day 20. Day 1 LIMIT ACCEPTED/FILL remained queryable, and the internal E3B.36A committed-trade owner snapshot still contained that one transaction ID, price and quantity.
- Focused test `GameSessionRuntimeCareerTwentyDayMemoryLoopTest` passed 1/1 (46.095-second Surefire runtime). The test captures the exact model-private committed-trade owner through its package-private root seam and checks one entry; aggregate owner capacity/sizing is unverified. It does not treat the bounded recent `playerTradeHistory()` projection as lifetime history.
- Independent Reviewer final text review passed; prior P2 findings are closed with no unresolved P0–P3. This proves same-root memory continuation and one fill's 20-day owner retention only; it does not provide a player-facing lifetime transaction query or prove full-volume/longer retention. Career persistence, durable 30-day sizing/compression, formal app entry and native UI remain open.

## 2.156 Career player LIMIT history four-owner capture cut (E3B.36D completed with residual risk, 2026-11-17)

- E3B.36D adds a fixed-purpose Career capture route joining the E3B.3 player LIMIT lifecycle owner to the E3B.36C committed-trade/account/book cut. The internal revision-2 envelope preserves the existing V1 event values/order and the raw active mapping `(orderId, orderBookSequence) → (intentSequence, side, submittedPrice, adjustedPrice, originalQuantity)`.
- The route keeps one continuous root → model → `orderBookLock` → engine-lock boundary; it copies trade and LIMIT history before entering the existing account-exclusive lease for 37 accounts/book reservation reconciliation. Existing E3B.36C three-owner API and E3B.3 V1 capture/query remain available.
- Detached validation matches active metadata to the same-cut player LIMIT book order and ACCEPTED event, then matches each LIMIT FILL sequence/quantity/player side to a same-cut committed trade. The existing active-key mismatch sticky failure remains unchanged; other cross-check failures reject the composite without repairing owner state.
- Production compile `mvn -q -DskipTests compile` passed. Independent targeted review closed two initial P1 findings; final AC8/status documentation re-review recorded separately. No tests were added or run.
- Residual: FOK release gaps, self-trade, synthetic MARKET/FOK, permit misuse, dynamic lock interleavings, and failure injection remain unverified. The aggregate is still `UNKNOWN_UNPROVEN` / `INCOMPLETE`; other owners, complete public-intelligence history, restore, strict Windows durability and Career save/load remain open. `CareerStorageCapability` stays `UNSUPPORTED`; native UI remains deferred. See [E3B.36D Phase](../implementation/PHASE_3B_10_E3B_36D_CAREER_LIMIT_HISTORY_FOUR_OWNER_CUT.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36d-player-limit-history-and-four-owner-cut).

## 2.157 Career post-install public-intelligence transition archive completeness cut (E3B.36E completed with residual risk, 2026-11-17)

- E3B.36E adds a trusted five-owner detached envelope joining the existing public-intelligence owner snapshot to the E3B.36D trade/account/OrderBook/player-LIMIT cut. It captures the journal first, releases its one-use permit and monitor, then issues the four-owner permits while root/model lifecycle locks remain held.
- A private-constructor validator derives `POST_INSTALL_PRODUCER_TRANSITIONS_COMPLETE` only from the root-owned install baseline, captured simulation tick, delta, L1/L2 evaluation counts, production-pass count, completed-pass tick, and the confirmed source/archive high-water prefix. It accepts zero delta only with an empty archive and zero producer counts; a terminal `PREVENTED` pass is accepted only as a mutation-free outcome with no active authority or candidate. The bounded query deque `droppedCount` does not affect this proof.
- `mvn -q -DskipTests compile` passed. Independent source review `PASS_WITH_RESIDUAL` found and closed a P1 where callers could construct the evidence record; the evidence is now immutable and privately constructed only after validation. No tests were added or run.
- Boundary: evidence proves only the trusted-install-to-capture producer transition archive prefix. General public-intelligence coverage remains `UNKNOWN`/`INCOMPLETE`; raw unchanged tick frames, 30-day quote/depth, other owners, all-owner continuation, restore and strict durability remain unproven. Aggregate continuation remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; `CareerStorageCapability` remains `UNSUPPORTED`; native UI stays deferred.
- Residual: zero-transition and `PREVENTED` runtime cases, counter/high-water mismatches, permit misuse, dynamic lock interleavings, and failure injection were not dynamically tested. See [E3B.36E Phase](../implementation/PHASE_3B_10_E3B_36E_CAREER_POST_INSTALL_TRANSITION_ARCHIVE_CUT.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36e-trusted-producer-transition-archive-completeness).

## 2.158 Career PlayerResearch six-owner common cut (E3B.36F completed with residual risk, 2026-11-17)

- E3B.36F joins the existing E3B.12 detached PlayerResearch owner to the E3B.36E five-owner cut. Under one active root/model lifecycle admission, the root first copies/revokes the research permit, then captures/revokes the E3B.36E public-intelligence journal permit, issues the existing E3B.36D four-owner permits, and runs the unchanged model route. A private-constructor envelope owned by `GameSessionRuntime` prevents callers from composing separately captured DTOs into a claimed shared cut.
- The envelope preserves the research owner snapshot's raw revision, `nextId`, hypothesis/evidence ordering, detached public/trade evidence snapshots, roles/notes, and stable identity sequence high-water. It cross-checks the research, public-intelligence, and committed-trade capture stamps. It does not infer source lifetime uniqueness or reconcile attached evidence to complete source history.
- `mvn -q -DskipTests compile` passed. Independent source review `PASS_WITH_RESIDUAL` found no unresolved P0/P1 after a cross-package construction issue and one inaccurate notebook monitor/permit description were corrected. No tests were added or run.
- Boundary: this proves only a common capture point and retains the existing E3B.36E producer-transition completeness evidence. General continuation remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; other owner state, attachment source-history joins, restore, strict durability and Career save/load remain open. `CareerStorageCapability` remains `UNSUPPORTED`; native UI is deferred.
- Residual: non-empty attachment/source parity, source eviction, permit misuse, dynamic lock interleavings, stamp mismatch, and failure injection were not dynamically tested. See [E3B.36F Phase](../implementation/PHASE_3B_10_E3B_36F_CAREER_PLAYER_RESEARCH_SIX_OWNER_CUT.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36f-player-research-and-six-owner-common-cut).

## 2.159 Career player committed-trade history pages (E4.10 completed with residual risk, 2026-11-17)

- `FormalTradingQueryFacade` now exposes a separate generation-bound Career page query. Each request first reuses the trusted E3B.36A owner capture, so stale generations, close-pending state, active history passes, incomplete coverage, unsettled reservations, and sticky failures retain the existing fail-closed behavior. The existing bounded recent query is unchanged.
- The first page anchors confirmed `lastSequence`; each immutable cursor pins Career ID, generation, producer identity, anchor high-water, and the next inclusive sequence. Pages return up to 20 trades newest-first. Producer sequence provides opaque row identity; transaction ID is not treated as career-lifetime unique. Projection preserves self-trade buyer/seller flags and stored values, and does not expose counterparty or raw owner state.
- Production compile `mvn -q -DskipTests compile` passed. Independent full-Phase source re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1/P2; first-review findings for public snapshot reprojection and string trimming were corrected. No tests were added or run.
- Boundary: this query covers only confirmed committed trades still held by one active in-memory Career owner. It does not add research attachment, all-owner continuation, 30-day durable retention, storage, restore, or UI. `CareerStorageCapability` remains `UNSUPPORTED`.
- Residual: every page copies/scans the full owner, giving O(n) allocation and capture-lock cost. Stale/foreign cursor, duplicate transaction IDs, self-trade, appends between pages, dynamic interleavings, failure injection, and allocation pressure were not dynamically tested. See [E4.10 Phase](../implementation/PHASE_3B_10_E4_10_CAREER_PLAYER_TRADE_HISTORY_PAGES.md) and [E4.10 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e410-career-player-committed-trade-history-pages).

## 2.160 Career player inference seven-owner common cut (E3B.36G completed with residual risk, 2026-11-17)

- E3B.36G adds the E3B.35 raw player E0-8 inference owner to the E3B.36F six-owner cut. One uninterrupted root/model admission captures candidate first, then PlayerResearch, public-intelligence journal/archive, and the E3B.36D trade/book/account/player-LIMIT owners. Existing E3B.35 and E3B.36F standalone routes remain available through extracted private already-admitted helpers.
- Candidate capture retains the existing one-use root/model/runtime/accumulator permits and checks the model boundary before/after the synchronized copy. Candidate Career ID/generation/day/phase/ticks/epoch/simulation tick, journal generation, runtime and accumulator generations, and applicable symbols are compared with the six-owner stamp. Account and OrderBook DTOs have no symbol field; their existing E3B.36C model-reference binding is preserved without claiming a direct symbol comparison.
- Production compile `mvn -q -DskipTests compile` passed. Independent full-Phase source review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. No tests were added or run.
- Boundary: raw candidate state, research attachments and E3B.36E post-install transition evidence keep their existing semantics. The seven-owner cut does not prove full Career input history, all-owner continuation, restore, strict Windows durability or storage. Aggregate remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; `CareerStorageCapability` stays `UNSUPPORTED`; no E4, matching or UI behavior changed.
- Residual: non-empty/unavailable/sentinel candidate states, stamp mismatch, permit reuse, dynamic lock interleavings and failure injection were not dynamically verified. Raw point copy can extend root/model lock time. See [E3B.36G Phase](../implementation/PHASE_3B_10_E3B_36G_PLAYER_INFERENCE_SEVEN_OWNER_CUT.md) and [E3B.36G ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36g-player-inference-and-seven-owner-common-cut).

## 2.161 Career history trade-to-research attachment (E4.11 completed with residual risk, 2026-11-18)

- A new Career-only formal command accepts the E4.10 opaque row token and attaches the corresponding authoritative E3B.36A complete-owner trade to one PlayerResearch hypothesis. The token keeps its existing Career/producer/sequence equality key and carries a private issued generation that must match the expected and active generation.
- Resolution uses the owner producer sequence, scans the complete owner to require the transaction ID be unique at attachment time, rejects self-trades, and sets counterparty information to UNKNOWN. Owner capture/book locks are released before the existing research mutation admission is acquired; existing generation+transactionId dedup/remove semantics remain unchanged.
- Final production compile `mvn -q -DskipTests compile` passed. Independent narrow source review/re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3; the initial safe-error P2 and generation/tick-classification P2 were fixed. No tests were added or run.
- Boundary/residual: attachment is same-generation in-memory only and the evidence snapshot still stores generation+transactionId, not producer sequence. Later ID reuse can make existing remove/dedup and `sourceCurrentlyRetained` ambiguous; that bounded-window flag may be false for a still-retained older owner row. Full owner copy/scan is O(n). All-owner continuation, E3C strict storage, restore, cross-process play, and UI remain open; `CareerStorageCapability` stays `UNSUPPORTED`.

## 2.162 Trusted Career account writer fencing (E3B.36H completed with residual risk, 2026-11-18)

- **Current implementation:** trusted `GameSessionRuntime.createCareer(...)` bootstrap accepts only the private one-use origin capability, binds all 37 actor accounts before roster publication, and seals the exact account identity set. Generic freeze/unfreeze/restore/settlement APIs reject fenced accounts before ledger mutation. FOK and ordinary/partial/market fills consume a private one-use `CareerSettlementPlanProof` bound to the actual full FOK plan or current fill, then pass exact orders, execution facts and sequences into the model settlement permit.
- **Evidence:** latest `mvn -q -DskipTests compile` passed. Independent Terra Max full crosswalk plus AC1/AC3 re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1; same-package permit forgery, co-produced fill-list omissions and preflight result classification were fixed. No tests were added or run.
- **Boundary:** E3B.36H closes the trusted account-writer blocker. Legacy, Sandbox, untrusted Career construction and detached restore retain prior behavior. The all-owner frame remains `BLOCKED` by the separate incomplete public-intelligence input history; Career storage remains `UNSUPPORTED`.
- **Residual:** escaped-alias attempts, batch/plan mismatch, dynamic lock interleavings and injected settlement failures were not dynamically exercised. No E3C, save/load/restore, cross-day persistence or UI behavior is enabled.

## 2.163 Trusted Career public-intelligence tick-input history (E3B.36I adopted with gates, 2026-11-18)

- **Architecture decision:** [E3B.36I ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36i-trusted-public-intelligence-tick-input-history) adopts one private trusted history owner and three independent streams: the exact `PublicMarketFactFrame` delivered to L1, the inference frame consumed by an advanced model tick, and the post-pass frame consumed by the player accumulator. Each stream retains its own producer sequence; source tick is metadata, not identity.
- **Hard boundary:** preserve actual frame values and availability without re-query, tick-based deduplication, or transition replay; confirm prefixes only after consumers complete; unknown post-advance outcomes retain prefix and freeze continuation. Retain at least 30 trading days in detail under the already-adopted whole-save limits; do not invent a per-owner eviction cap.
- **Status:** implementation is `DONE_WITH_RESIDUAL_RISK` under the `ADOPTED_WITH_GATES` decision. The exact L1, model PRE_TICK, and player POST_PASS inputs are retained in separate streams; the owner is included in the 36G same-admission cut and cross-checked against 36E archive evidence. Production compile passed; independent Terra Max review/re-review closed all three initial P1 findings and the follow-up inactive-permit P2, with no unresolved P0/P1/P2. No tests were added or run. This closes no all-owner blocker.
- **Residual:** 30-day capacity, allocation/append failure injection, runtime lock interleavings, and process failure remain unverified. E3B.36J tick-between event/depth history and E3B.36K bootstrap/source/reference/all-owner reconciliation remain open; Career storage is `UNSUPPORTED`.
- **Follow-up:** E3B.36J must capture tick-between OrderBook activity and quote/depth history with 30-day mapping and eligible 60-tick summaries. E3B.36K must prove bootstrap has no gaps and reconcile references and all owners at one cut. Career storage remains `UNSUPPORTED`.

## 2.164 Career OrderBook public activity history owner (E3B.36J.1 implementation, 2026-11-23)

- **Architecture decision:** [E3B.36J.1 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j1-career-orderbook-public-activity-history-owner) authorizes a trusted fresh-Career append-only owner for exact anonymous `PublicMarketActivityJournal` events from an install-after source high-water baseline. It preserves real source sequences and existing bounded-frame behavior.
- **Phase:** [E3B.36J.1](../implementation/PHASE_3B_10_E3B_36J_1_CAREER_ORDERBOOK_PUBLIC_ACTIVITY_HISTORY_OWNER.md) is `DONE_WITH_RESIDUAL_RISK`. Trusted install-after owner, exact event/source evidence, lifecycle stamps, unknown-outcome freeze, root first-side-effect gates and fail-closed detached/36I capture are implemented. Production compile passed; independent Terra Max review `PASS_WITH_RESIDUAL`, no unresolved P0/P1/P2; no tests were added or run.
- **Boundary:** no quote/depth post-mutation events, G-06 consumed links/research references, 60-tick aggregation, bootstrap completeness, all-owner frame, persistence, or UI. Those remain 36J.2, 36J.3, 36K, E3C, and final native UI.
- **Hard gate:** if source commit outcome, lifecycle stamp transfer, any root state-changing API gate, or exact owner failure latch cannot be proven, the affected route remains blocked. A failed owner must freeze subsequent model book/tick mutations and root state-changing commands before their first side effect; this does not claim scheduler drain or root failure-cell rejection.
- **Residual:** exact 30-day capacity and save-budget fit, owner allocation/commit failure injection and runtime lock interleavings remain unverified; Career storage remains `UNSUPPORTED`.

## 2.165 Career OrderBook quote/depth history owner (E3B.36J.2 implementation, 2026-11-23)

- **Architecture decision:** [E3B.36J.2 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j2-career-orderbook-quote-depth-history-owner) authorizes a fresh trusted Career install-after quote/depth owner. It records the current quote and existing anonymous two-sided five-level projection once after each confirmed outer OrderBook mutation.
- **Phase:** [E3B.36J.2](../implementation/PHASE_3B_10_E3B_36J_2_CAREER_ORDERBOOK_QUOTE_DEPTH_HISTORY_OWNER.md) is `DONE_WITH_RESIDUAL_RISK`. The outermost engine-lock hook groups FOK/multi-fill changes into one final state, links exact committed 36J.1 activity ranges, and routes uncertain/partial mutation through the shared `IN_DOUBT`/frozen gate. Production compile passed; independent Terra Max review `PASS_WITH_RESIDUAL`, no unresolved P0/P1; no tests were added or run.
- **Boundary:** the history does not prove player/NPC observation and is not inserted into the 36I aggregate cut. G-06 consumed links/research references/eligible 60-tick summary remain 36J.3; bootstrap no-gap and all-owner reconciliation remain 36K; Career storage remains `UNSUPPORTED`.
- **Residual:** allocation/failure injection, lock interleavings, long-run memory/performance, 30-day capacity/save-budget fit, and dynamic Legacy/Sandbox parity remain unverified.

## 2.166 Career G-06 consumed activity links (E3B.36J.3A implementation, 2026-11-23)

- **Architecture decision:** [E3B.36J.3A ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j3a-career-g-06-consumed-activity-links) records only accepted G-06 observations and their exact new `CAREER_PUBLIC_MARKET_ACTIVITY` source events. Career identity/generation, source sequence high-water, observation tick/window, and source event values are carried through the existing detached G-06 owner snapshot.
- **Phase:** [E3B.36J.3A](../implementation/PHASE_3B_10_E3B_36J_3A_CAREER_G06_CONSUMED_ACTIVITY_LINKS.md) is `DONE_WITH_RESIDUAL_RISK`. It implements exact G-06 consumption links in detached owner revision 2 and preserves PlayerResearch's existing stable transition references. Rejected/incomplete/future-containing frames are not marked consumed; accepted empty-delta observations remain represented because they can advance decay. Production compile passed; independent review `PASS_WITH_RESIDUAL`, 0 unresolved P0/P1; an initial activation-scope P2 was fixed and closed. No tests were added or run.
- **Boundary:** this does not establish that G-06 observed the 36J.2 quote/depth projections. No quote/depth row is summarized or evicted without positive proof that it is unreferenced, unused by every actor decision path, and semantically redundant. All-actor and research-to-quote provenance, 60-tick summary output, 36K reconciliation, persistence, and UI remain open.
- **Residual:** long-run Career receipt memory, runtime failure injection/lock interleavings, and 30-day/save-budget fit remain unverified.

## 2.167 Career raw continuation candidate slice (E3B.36K.1 implementation, 2026-11-23)

- **Phase:** [E3B.36K.1](../implementation/PHASE_3B_10_E3B_36K_1_CAREER_RAW_CONTINUATION_CANDIDATE.md) is `DONE_WITH_RESIDUAL_RISK`. Under one trusted root/model admission, the private root-constructed candidate captures the 36I eight-owner cut, 36J.1 activity history, 36J.2 raw quote/depth history, and G-06 revision 2. The private nested DTO prevents same-package callers from joining unrelated snapshots or asserting an exact source link.
- **Reconciliation:** common Career/generation/day/phase/tick/symbol stamps and the activity-to-quote high-water are checked. G-06 consumed event references resolve by exact sequence and event value; absent retained rows stay in the raw G-06 snapshot and set reference coverage to `UNKNOWN`. Raw quote/depth records are neither summarized nor evicted.
- **Boundary:** the candidate remains `UNKNOWN_UNPROVEN` / `INCOMPLETE` and cannot authorize persistence. This initial slice did not capture remaining RNG/day/close/event-news/NPC/strategy owners; those were added under 36K.2. It does not prove bootstrap no-gap. Full 36K, 36J.3B provenance, E3C storage/restore, and UI remain open.
- **Evidence:** production compile passed; independent review/re-review `PASS_WITH_RESIDUAL`, no unresolved P0/P1; no tests were added or run.
- **Residual:** 30-day capacity/save-budget, long-run memory, dynamic lock/failure cases, bootstrap completeness, and remaining-owner reconciliation are unverified.

## 2.168 Career raw continuation owner capture completion (E3B.36K.2 implementation, 2026-11-23)

- **Phase:** [E3B.36K.2](../implementation/PHASE_3B_10_E3B_36K_2_CAREER_RAW_OWNER_COMPLETION.md) is `DONE_WITH_RESIDUAL_RISK`. The private raw candidate adds RNG, Event/News policy, bounded activity state, analytics/quote, identity/day, daily close history, transaction history, and every current actor/strategy owner snapshot listed in the inventory.
- **Admission and identity:** additional captures reuse the active outer root/model admission through a private ThreadLocal scope. The scope validates root lock ownership/count, current generation, and active model, then removes itself in `finally`. Owner keys derive from formal snapshot owner/producer metadata; bounded activity and post-install history use distinct roles, and slot cardinality remains in raw snapshots.
- **Evidence:** production compile passed; independent review/re-review `PASS_WITH_RESIDUAL`. The manifest alias P1 and daily-close metadata P3 were fixed and closed. No tests were added or run.
- **Boundary:** all currently inventoried payloads are captured, but bootstrap no-gap and cross-owner source/reference reconciliation remain unproven. The candidate remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; no Career save/load/restore/publish or UI was enabled.
- **Residual:** dynamic root/model lock interleavings, runtime capture failure, bootstrap completeness, 36J.3B observation provenance, 30-day capacity/save-budget, long-run memory, and E3C strict durability remain unverified.

## 2.169 Trusted Career bootstrap baseline evidence (E3B.36K.3 implementation, 2026-11-23)

- **Phase:** [E3B.36K.3](../implementation/PHASE_3B_10_E3B_36K_3_CAREER_BOOTSTRAP_BASELINE.md) implements a one-use bootstrap witness on the private trusted Career factory path. Model-ready identity is captured at tick zero while stopped; the exact root claim must match it before installing post-install history owners.
- **Reconciliation:** the private raw candidate checks the witness against all three E3B.36I input-stream baselines and E3B.36J.1/36J.2 day, phase, trading-tick, phase-epoch, and tick baselines. It marks only the bootstrap baseline as `TRUSTED_FACTORY_PRE_TICK_BASELINE`.
- **Boundary:** overall all-owner coverage remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; Career save/load/restore/publish remain disabled. 36J.3B actor/research-to-quote provenance, complete source reconciliation, 30-day capacity/save-budget, and E3C strict durability remain open.
- **Evidence:** production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run.
- **Residual:** the no-gap argument depends on the trusted factory retaining the model locally until exact root claim and installing histories before any scheduler or external command; dynamic scheduler/lock interleavings were not exercised. The large untracked worktree provides no HEAD diff for whole-file attribution.

## 2.170 Career quote/depth activity source reconciliation (E3B.36K.4 implementation, 2026-11-23)

- **Phase:** [E3B.36K.4](../implementation/PHASE_3B_10_E3B_36K_4_CAREER_QUOTE_ACTIVITY_REFERENCE_RECONCILIATION.md) adds a private-candidate join from every non-baseline 36J.2 quote/depth record to its exact 36J.1 activity sequence range.
- **Reconciliation:** each sequence must resolve to one activity record with the recorded event kind and identical lifecycle stamp. The quote/depth baseline sequence must equal the activity-history baseline source sequence. Missing, overflowed, or mismatched references retain both raw histories and set quote/activity link coverage to `UNKNOWN`.
- **Boundary:** this does not prove that a player/NPC/research item observed the quote/depth frame. Overall continuation remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; no quote/depth rows are summarized or evicted; Career persistence remains disabled. 36J.3B and other cross-owner references remain open.
- **Evidence:** production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run.

## 2.171 Career L1 current-depth source receipt (E3B.36J.3B.1 implementation, 2026-11-23)

- **Architecture decision:** [E3B.36J.3B.1 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j3b1-career-l1-current-depth-to-quote-depth-source-receipt) authorizes an internal receipt from each trusted 36I public-market fact input to the exact current-depth 36J.2 record. Public `PublicMarketFactFrame` fields remain unchanged.
- **Implementation:** the current 36J.2 owner record and sequence are read under the OrderBook engine lock; the provider caches that pair and the confirmed 36I fact-event/pass receipt. The private 36K candidate checks Career/generation/producer/book/sequence, event/pass identity, sequence bounds, and that the frame's current depth equals the referenced record.
- **Boundary:** only the current depth projection is linked. The frame's prior-depth samples, NPC decision inputs, PlayerResearch and other consumers remain unknown. Mismatches retain raw records and set current-depth reference coverage to `UNKNOWN`; no summary, eviction, Career storage, restore, or publish is enabled.
- **Evidence:** production compile passed; independent Terra Max source review found no P0/P1 blocker. No tests were added or run. Review could not verify full Git-diff attribution because source files are untracked in the existing worktree.
- **Residual:** exact-link coverage depends on existing trusted Career mutation admission and 36J.2's post-mutation append gate. 30-day/save-budget capacity, failure injection, and dynamic runtime interleavings remain unverified.

## 2.172 Career L1 prior-depth sample source receipts (E3B.36J.3B.2 implementation, 2026-11-23)

- **Architecture decision:** [E3B.36J.3B.2 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j3b2-l1-prior-depth-sample-source-receipts) extends exact 36J.2 source receipts to each retained prior-depth sample without changing public frame fields.
- **Implementation:** provider samples and immutable source identities stay paired through cache, bounded eviction, reset, and detached capture. 36I receipts are ordered by sample index and bound to the fact key/pass. The private 36K candidate checks owner identity/sequence and sample availability/visible depth against each exact 36J.2 row.
- **Boundary:** unknown or mismatched links retain raw rows and set prior-depth coverage to `UNKNOWN`. Other actor/research inputs, summaries, eviction policy, capacity, Career storage, restore, publish, and UI remain out of scope.
- **Evidence:** production compile passed; independent Terra Max source review found no P0/P1 blocker. No tests were added or run. Full Git-diff attribution was unavailable because source/Phase/ADR files are untracked in the existing worktree.
- **Residual:** dynamic lock interleavings, failure injection, 30-day/save-budget capacity, and full continuation coverage remain unverified.

## 2.173 PlayerResearch public-transition source reconciliation (E3B.36K.5 implementation, 2026-11-23)

- **Phase:** [E3B.36K.5](../implementation/PHASE_3B_10_E3B_36K_5_PLAYER_RESEARCH_PUBLIC_TRANSITION_RECONCILIATION.md) is `DONE_WITH_RESIDUAL_RISK`. The private 36K candidate reconciles each PlayerResearch public-evidence attachment to the same trusted Career's confirmed transition archive.
- **Reconciliation:** exact links require unchanged same-root notebook/journal bindings, matching Career/generation/stamps, a complete unique confirmed archive prefix, and full canonical `snapshotSource` equality. Unresolved links retain the attached evidence and remain `UNKNOWN`; zero references report `NO_REFERENCES` without implying completeness.
- **Boundary:** trade evidence, quote/depth consumption, other consumer provenance, all-owner continuation, save/load/restore/publish, and UI are not proven or enabled. Career storage remains `UNSUPPORTED`.
- **Evidence:** final production compile passed; independent Terra Max source review found no P0/P1 blocker. No tests were added or run.
- **Residual:** dynamic lock/failure behavior and full dirty-tree diff attribution remain unverified; capacity, all-consumer reconciliation, and E3C durability remain open.

## 2.174 Career E4.11 trade-evidence source receipt (E3B.36K.6 implementation, 2026-11-23)

- **Phase:** [E3B.36K.6](../implementation/PHASE_3B_10_E3B_36K_6_E411_TRADE_EVIDENCE_SOURCE_RECEIPT.md) is `DONE_WITH_RESIDUAL_RISK`. Newly attached trusted-Career E4.11 trade evidence now stores a private receipt for its exact E3B.36A producer sequence in the same immutable `TradeEvidence` item.
- **Reconciliation:** Career PlayerResearch owner revision 2 copies the receipt with its evidence. The private 36K candidate validates trusted Career/generation, complete 36A sequence prefix, unique producer identity, and exact canonical trade projection. Missing/old/generic/mismatched links remain attached as `UNKNOWN`; zero references report `NO_REFERENCES`.
- **Boundary:** no public view/query fields, generic attachment changes, all-owner completeness claim, save/load/restore, or UI. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
- **Evidence:** production compile passed; independent narrow Terra Max review found no P0/P1 blocker. No tests were added or run.
- **Residual:** dynamic lock interleavings, failure injection, restore/rebind, process durability, 30-day capacity/save-budget fit, and full dirty-tree diff attribution remain unverified.

## 2.175 Career player E0-8 POST_PASS replay reconciliation (E3B.36K.7 implementation, 2026-11-23)

- **Architecture decision:** [E3B.36K.7 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36k7-career-player-e0-8-accumulator-reconciliation-from-36i-post_pass-inputs) authorizes a private deterministic replay of the confirmed 36I POST_PASS stream for one same-cut trusted Career player accumulator.
- **Implementation:** after root/model capture admission releases, the private 36K candidate replays inputs in producer sequence into a fresh detached accumulator and compares generation/configuration, ordered points/watermarks, source/support/rising ticks, availability, and the full latest evaluation. `NO_INPUT` skips `accept`; unavailable/incomplete frames are passed through existing `accept`. Only a full raw-state match is `PLAYER_POST_PASS_REPLAY_MATCH`; uncertainty or mismatch remains `UNKNOWN` and preserves both raw snapshots.
- **Boundary:** this proves only that the player's current E0-8 raw state matches replay of its recorded confirmed POST_PASS inputs. It does not prove quote/depth use, other actor inputs, all-owner completeness, save/load/restore, or UI. Career storage remains `UNSUPPORTED`.
- **Evidence:** production compile passed; independent narrow Terra Max review found no P0/P1 blocker. No tests were added or run.
- **Residual:** replay cost and temporary allocation grow with the full prefix and were not measured; capacity/save-budget fit, runtime interleavings, other consumer provenance, and durability remain open.

## 2.176 Career L1 fact-input replay reconciliation (E3B.36K.8 implementation, 2026-11-23)

- **Architecture decision:** [E3B.36K.8 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36k8-l1-fact-input-replay-reconciliation) authorizes detached replay of the same-cut trusted Career's confirmed 36I public-market-fact prefix into fresh L1 state.
- **Implementation:** after root/model admission releases, the private candidate verifies the trusted tick-zero baseline, contiguous fact sequence, event/frame identity, and final cut. Each frame is replayed through `evaluate → apply → view`; full raw L1 state and journal final view/current map, evaluation count, and last tick must match. Uncertainty or mismatch remains `UNKNOWN` and leaves live/raw owner state unchanged.
- **Boundary:** `l1TransitionCounts`, `seenL1Types`, and archive dual-write are excluded. A replay match does not prove upstream fact completeness, other consumer inputs, all-owner completeness, save/load/restore, or UI. Career storage remains `UNSUPPORTED`.
- **Evidence:** production compile passed; independent narrow Terra Max review found no P0/P1. No tests were added or run.
- **Residual:** existing eight-owner capture retains its independent archive-completeness gate and may reject before K8 classification. Full-prefix replay cost/capacity and dynamic runtime interleavings remain unverified.

## 2.177 Career L2 fact-prefix replay reconciliation (E3B.36K.9 implementation, 2026-11-23)

- **Architecture decision:** [E3B.36K.9 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36k9-l2-activity-replay-from-confirmed-public-market-facts) authorizes same-cut detached L2 replay from the trusted 36I fact prefix, gated by K8's exact L1 replay result.
- **Implementation:** after root/model admission releases, a fresh L1/L2 engine/state pair processes each original frame in producer order. Every reconstructed L1 view is passed through L2 `evaluate → apply → view`; full L2 raw owner state and journal final activity view/current map, evaluation count, and final tick must match. Mismatch or uncertainty remains `UNKNOWN`; live state is unchanged.
- **Boundary:** no `l2TransitionCounts`, `seenL2Types`, archive transition replay, or archive dual-write proof. This does not establish upstream fact correctness, other consumer provenance, all-owner completeness, save/load/restore, or UI. Career storage remains `UNSUPPORTED`.
- **Evidence:** production compile passed; independent narrow Terra Max review found no P0/P1. No tests were added or run.
- **Residual:** the existing archive-completeness gate can reject the candidate before K8/K9 classification. Full-prefix cost/capacity, runtime interleavings, and cross-version algorithm compatibility remain unverified.

## 2.178 Career Kevin PRE_TICK raw-state replay reconciliation (E3B.36K.10 implementation, 2026-11-23)

- **Phase:** [E3B.36K.10](../implementation/PHASE_3B_10_E3B_36K_10_CAREER_KEVIN_PRE_TICK_REPLAY_RECONCILIATION.md) is `DONE_WITH_RESIDUAL_RISK` under the adopted E3B ADR addendum. The private 36K candidate requires exact K8 L1 and K9 L2 replay matches before processing the same-cut trusted 36I MODEL PRE_TICK prefix.
- **Reconciliation:** records are replayed in producer order into a fresh detached Kevin accumulator with the recorded consumer ticks. Null `NO_INPUT` entries preserve actual lazy uninitialization; non-null `UNAVAILABLE`/`INCOMPLETE` frames use existing accumulator semantics. The candidate compares owner identity/capture stamps, initialization state, decision markers, and the complete ordered accumulator state; any mismatch or uncertainty remains `UNKNOWN`.
- **Boundary:** this proves only the captured Kevin E0-8 raw state against recorded PRE_TICK inputs. It does not prove frame upstream completeness, Kevin Goal/orders, other actor consumers, all-owner continuation, storage, restore, or UI. Aggregate coverage remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
- **Evidence / residual:** production compile passed; independent narrow Terra Max review `PASS_WITH_RESIDUAL`, no unresolved P0–P3; no tests were added or run. Replay cost/capacity, lock interleavings, cross-version algorithm compatibility, and upstream frame completeness remain unverified. The existing archive-completeness gate can reject before K8–K10 classification.

## 2.179 Career MODEL PRE_TICK frame source reconciliation (E3B.36K.11 implementation, 2026-11-23)

- **Phase:** [E3B.36K.11](../implementation/PHASE_3B_10_E3B_36K_11_MODEL_PRE_TICK_FRAME_SOURCE_RECONCILIATION.md) is `DONE_WITH_RESIDUAL_RISK` under the adopted ADR addendum. It runs only after same-cut K8 L1, K9 L2, and K10 Kevin PRE_TICK replay matches.
- **Reconciliation:** the private candidate replays each confirmed 36I market fact through L1/L2 evaluate → apply → view, retaining each tick's views. It validates the full 36E transition archive and 36I pass prefix, reconstructs each PRE_TICK input from consumerTick - 1, derives availability only from complete archive/pass evidence, and compares the full frame record. Monotonic cursors keep archive/prevention scans linear. Any absent NO_INPUT, identity/tick mismatch, gap, exception, or frame difference remains UNKNOWN.
- **Boundary:** the existing live frame mapper is shared as a pure view-to-frame helper with its journal gate and exception boundary unchanged. No live writer, 36I history, public contract, player/NPC behavior, persistence, restore, or UI is changed. A match proves only this same-cut fact-to-PRE_TICK relationship; overall continuation remains UNKNOWN_UNPROVEN / INCOMPLETE, and Career storage remains UNSUPPORTED.
- **Evidence:** production compile passed; independent narrow Terra Max review/re-review PASS, no unresolved P0–P3. The initial repeated-scan P2 was closed by monotonic cursors. No tests were added or run.
- **Residual:** upstream 36I fact provenance, runtime lock interleavings, cross-version replay compatibility, other consumers, all-owner continuation, capacity, and Career durability remain unproven. The existing archive-completeness gate may reject a candidate before K11 classification.

## 2.180 L1 fact depth-source reconciliation (E3B.36K.12 implementation, 2026-11-23)

- **Phase:** [E3B.36K.12](../implementation/PHASE_3B_10_E3B_36K_12_L1_FACT_DEPTH_SOURCE_RECONCILIATION.md) records a private `L1_FACT_DEPTH_SOURCES_EXACT` result only when current-depth receipts, ordered prior-depth receipts, and 36J.2-to-36J.1 source links are all exact.
- **Boundary:** this joins existing detached source-coverage results; it does not claim provenance for price, trade, or candle fields, any other consumer, or the full continuation. It does not change replay classifications, raw history, live producers, public APIs, Career storage, restore, or UI.
- **Evidence:** implementation retains the derived result through candidate copies. Production compile `mvn -q -DskipTests compile` passed; independent source review and docs-only re-review passed with no unresolved P0–P3. No tests were added or run.
- **Residual:** overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`. Other fact fields, consumers, capacity, durability, and runtime interleavings remain open.

## 2.181 Kevin prepare depth-source delivery (E3B.36J.3B.3 implementation, 2026-11-24)

- **Phase:** [E3B.36J.3B.3](../implementation/PHASE_3B_10_E3B_36J_3B_3_CAREER_KEVIN_PREPARE_DEPTH_PROVENANCE.md) adds an in-memory same-cut top-five-order projection to 36J.2 and a pass-aligned Kevin prepare delivery entry to 36I. The trusted Career shared retail frame uses this stored source; non-Career paths keep the existing getters.
- **Reconciliation:** the private raw candidate validates every delivered entry's Career/generation/producer/sequence identity, lifecycle tick, best prices, and Java `int` volume sums against the referenced 36J.2 record. Unknown, old, or mismatched evidence remains unproven.
- **Failure boundary:** an uncertain source/receipt marks the active tick fail-closed and propagates through retail catches to the root's held 36I failure permit. Production compile and independent narrow review/re-review passed with no unresolved P0/P1; no tests were added or run.
- **Scope/residual:** evidence covers only the selected Career Kevin `prepare` call. Other Kevin consumers, other actors, institutional first-order volume, PlayerResearch causality, 30-day capacity, dynamic lock/failure injection, all-owner continuation, and Career storage remain open. Aggregate remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.
## 2.182 Career OrderBook consumer query provenance (E3B.36J.3B.4, 2026-11-24)

- **Gap:** the 36J.2 quote/depth owner captured first-five order inputs, while the remaining Career consumers could read complete order lists and price-conditioned available volume under separate engine-lock cuts.
- **Implemented slice:** the private revision-4 query-history owner records complete returned order fields and volume predicates/results under the OrderBook lock. Trader-type-filtered query records preserve the actual filtered projection and raw predicate. Named Black Shark/Yongsheng consumer receipts preserve the selected runtime source profile and enforce its source-derived query grammar. Root-pass scopes cover market makers, NoiseTrader, institutional actors, per-retail maintenance, shared retail frame/preparation, per-retail decisions, MainForce, and Black Shark/Yongsheng/Kevin/Lao Wang post-settlement reads. Each scope reserves its callsite-derived row ceiling before execution, and the 36K candidate links recorded calls to confirmed 36I passes and 36J.2 source rows. An ordered consumer manifest is registered before each trusted tick's scoped consumers; each scope must match the next item, enabled post-settlement scopes are appended before callbacks, and root closes only a fully consumed pass. The detached snapshot preserves each closed manifest. All retail decision scopes reserve five reads for two preparation BUY→SELL scans and an optional pending-buy query; revision-4 QueryRecord entries retain source callsite labels for each decision read. Trusted Career root creation rejects non-`BELIEF_OFF` Lao Wang policy before root-origin consumption or session publication, with the model claim repeating the check.
- **Still open:** the Phase source/callsite matrix documents current conditional NPC branches and exclusions, and each scope admits only its source-rostered query kinds. The 36K candidate confirms the fixed 15-slot retail decision roster per pass and reconciles each actor to an actor-indexed delivery or Kevin's dedicated receipt. Kevin's conditional Goal preflight, selected Goal prepare, and actual retail opportunity eligibility calls now have depth receipts reconciled against the referenced 36J.2 rows. Opportunity eligibility has a per-pass expected-call roster, including empty/no-event ticks and Kevin's conditional Goal-coordinator follow-up; owner completion and the detached candidate require exact roster-to-receipt equality. Independent re-review found no P0–P3 and closed the previously reported opportunity omission finding. Runtime sequence assertions cover MarketMaker, NoiseTrader, retail maintenance and decisions, shared-frame preparation, and post-settlement consumers. Institutional TOP(1) projection guards, ordinary institutional exact 4/8/10 query forms, finite Black Shark/Yongsheng source grammars with mode-profile receipts, and MainForce event/normal source-ordered query grammars are runtime-checked; independent review found no P0–P3 for the named actor grammars or MainForce's seven-query maximum. Receipt-free list/volume queries and unsupported aggregate snapshots fail closed during an admitted Career tick. 30-day capacity and runtime interleavings remain unverified; no Career storage is enabled.
- **Evidence:** production `mvn -q -DskipTests compile` passed after adding the named actor source-profile receipt. Independent review found no P0–P2 for source-profile binding; the Retail callsite binding includes StockMarketModel Goal pending-buy reads; final narrow re-review closed the prior P1 with no new P0–P2. Earlier independent re-reviews found no P0–P3 for Institutional limits/counts, named actor grammars, or MainForce grammar. Earlier compile/reviews covered Institutional/MainForce event/TOP5 checks; the retail reservation correction; the expected opportunity call roster and 36J.2 reconciliation; the fixed guard, manifest, receipts, and Kevin preflight. Independent re-review of the opportunity omission fix returned no P0–P3; earlier reviews found no P0–P3 blocking the guard, manifest, retail receipt increments, or Kevin preflight. The stale Phase source line reference was corrected and docs-only re-review passed. AC5 is PASS_WITH_RESIDUAL after the Retail decision callsite re-review; AC9 pass-to-36I linkage and delivery-to-36J.2 links are source-reconciled. Thirty-day capacity/save-budget fit and dynamic lock interleavings remain unverified residuals; Career storage remains unsupported. No tests were added or run.

## 2.183 Career L1 fact quote-source receipt (E3B.36J.3C.1 implementation, 2026-11-24)

- **Architecture decision:** [E3B.36J.3C.1 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j3c1-l1-fact-quote-source-receipt) authorizes receipt of the exact immutable `StockSnapshot` used by the Career fact provider for L1 name/current/previous price.
- **Implementation:** the provider retains the exact snapshot paired with its cached frame; same-tick hits return both. The 36I revision-8 fact entry stores a receipt bound to fact EventKey, CareerId, generation, source/consumer tick, and pass. Detached owner state carries only name and raw current/previous price bits, not volume. The private 36K candidate requires every receipt and value conversion to match and checks the latest cached quote source; empty/missing/mismatched evidence remains `UNKNOWN`.
- **Evidence:** production `mvn -q -DskipTests compile` passed. Independent review found one initial P2 exposing the complete snapshot; the detached state was narrowed and re-review closed with no unresolved P0/P1/P2. No tests were added or run.
- **Boundary/residual:** only L1 name/current/previous price capture is covered. Trade, volume, depth, candles, upstream quote causality, other consumers, all-owner continuation, 30-day capacity/save-budget, runtime lock interleavings, Career storage/restore, and UI remain open.

## 2.184 Career L1 last-trade-volume source receipt (E3B.36J.3C.2, 2026-11-24)

- **Architecture decision:** [E3B.36J.3C.2 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j3c2-l1-last-trade-volume-getter-source-receipt) authorizes recording the exact single `getLastTradeVolume()` value used by the trusted Career fact provider.
- **Implementation:** the provider stores the raw scalar with the same frame/cache and returns it on same-tick hits. The 36I revision-9 receipt binds the fact/pass identity; the private 36K candidate reconciles every receipt and the latest provider frame/cache. Legacy overloads without the raw source remain `UNKNOWN`.
- **Evidence:** production `mvn -q -DskipTests compile` exited 0. Independent narrow review found no P0–P3. No tests were added or run.
- **Boundary/residual:** this proves only getter-to-frame mapping, not transaction identity, trade history, recent volumes, trade flow, candles, other L1 fields, complete continuation, 30-day capacity, runtime interleavings, persistence, restore, or UI. Career storage remains `UNSUPPORTED`.

## 2.185 Career L1 EventFacts / disabled-policy consistency (E3B.36K.13, 2026-11-24)

- **Architecture decision:** [E3B.36K.13 ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36k13-career-l1-eventfacts--disabled-policy-consistency) authorizes a private 36K consistency classification for confirmed Career `PublicEventFacts` against the same-cut R2 fixed disabled policy.
- **Implementation:** the private candidate requires trusted factory/exact model/root/journal source closure, the 36K.3 baseline, one aligned R2 revision-1 `CAREER_EVENT_ISOLATION/1` owner with Event/News disabled, and the complete confirmed 36I fact prefix. Each EventFacts record must equal `PublicEventFacts.unavailable()`; a present linked provider cache must match the latest fact. Missing or mismatched evidence remains `UNKNOWN`, and candidate copies preserve the classification.
- **Evidence:** production compile passed twice. Independent review's only finding was a duplicate model getter (P2); it was removed and re-review closed it. No unresolved P0/P1/P2; no tests were added or run.
- **Boundary/residual:** this proves only in-process consistency for confirmed EventFacts, not Event/News history, missed delivery, other L1 sources, full continuation, capacity, runtime interleavings, or storage eligibility. Career storage remains `UNSUPPORTED`.

## 2.186 Career Collapse gameplay lifecycle (E4.12 implemented, 2026-11-24)

- **Adopted product facts:** E0-4 sets the initial Collapse threshold to net assets strictly below NT$100,000, preserves settlement/research, and allows a new independent Career with NT$10,000,000 and zero holdings. These rules are recorded in [adopted Career product decisions](../design/CAREER_E0_PRODUCT_DECISIONS_ADOPTED.md).
- **Implementation:** trusted Career runtime now has a separate in-memory `COLLAPSED` result/latch. It preserves read-only research/settlement queries while blocking scheduler, trading, research mutations, speed/day lifecycle changes, and session replacement. Career storage remains `UNSUPPORTED`.
- **Adopted trigger:** [E0-4 Collapse trigger decision](../design/CAREER_E0_4_COLLAPSE_TRIGGER_DECISION.md) selects AFTER_MARKET voluntary end. Below-threshold Careers continue if the player does not issue the end command; the already-confirmed E2 close performs DAY cancellation.
- **Phase:** [E4.12 Career Collapse in-memory lifecycle](../implementation/PHASE_3B_10_E4_12_CAREER_COLLAPSE_LIFECYCLE.md) is `DONE_WITH_RESIDUAL_RISK`. Production compile and independent source review passed; no tests were added or run. Actual trigger and lock interleavings remain dynamically unverified. The existing Career factory creates an independent root on restart.
- **Boundary:** no native UI, no Career save/load, and no claim of post-process retention until E3 exact continuation enables Career storage.

## 2.187 Career player LIMIT cancellation research evidence (E4.13 implementation, 2026-11-24)

- **Implementation:** a separate Career query exposes only `CANCELLED` LIMIT owner events for E4.5-confirmed days. Its opaque row identity binds CareerId, generation, producer, eventSequence, and day. Attachment recaptures the complete trusted owner under the same root admission, scans for exactly one matching event (without treating eventSequence as an array index), then copies the owner event into the notebook.
- **Research state:** `PlayerResearchNotebook` now has public, player-trade, and player-order evidence lanes with a shared 32-item hypothesis capacity. Career owner snapshot revision 3 preserves the new lane and source receipt; remove uses a notebook-issued attachment identity.
- **Evidence/residual at E4.13 delivery:** production compile passed; independent narrow review found no P0–P3. Tests were not added or run. At that point order-evidence cross-owner reconciliation remained `UNKNOWN`. The follow-up source-owner reconciliation is recorded in §2.199; dynamic lock interleavings and source-history growth remain unverified. Career storage remains `UNSUPPORTED`, and the new query/commands have no UI.

## 2.188 Career typed envelope and detached rebuild (E3B.36L, 2026-11-24)

- **Gap:** E3B.36K captures raw owners but remains UNKNOWN_UNPROVEN; the private candidate preserves owner payload types through a generic typed holder, but there is no complete Career detached rebuild. Existing V1/V2 restore does not include complete Career research, G-06, actor, and history state.
- **Decision:** E3B ADR Addendum 36L authorizes a fixed-revision in-memory Career envelope and AFTER_MARKET-only isolated rebuild. The 36L-R detached target and diagnostic seal exist, while 36L remains `IN_PROGRESS_WITH_GATES` because the typed envelope, owner manifest, and complete shared-reference reconciliation are incomplete. No fake byte wrapper may stand in for owner reconstruction.
- **Boundary:** E3B.36L-R has a private RESTORING target for the 69-stream RNG owner, all 37 account/ledger states, same-cut active OrderBook and reservation reconciliation, disabled Event/News policy, identity/day and logical clock, quote/analytics, 17 actor order-age trackers, Main Force, five Market Makers, the model plus eight Noise Traders, seven Institutional actors, model-level RetailStrategyConfig, PLAYER:1 PersonalAI personal and inherited state, all 15 RetailInvestorAI decision-core slots, four named-agent Goal runtimes, Black Shark and Lao Wang disabled Belief states, Lao Wang support, TransactionHistory, Kevin execution-mode/cadence-support/RiskRecovery and misread state, committed-player-trade history, PlayerResearch revision 3 with its stable Career sequence, confirmed daily close-summary history, the complete public-intelligence journal/archive, player named-actor inference, and the complete 15-slot retail BotStrategy config/signal/bandit/cooldown state. PersonalAI restores after model config and before the fixed retail roster; retail core restores before actor-specific callback owners; Black Shark Belief restores after NamedAgentRuntime. Strategy mode restores after NamedAgentRuntime; cadence/support follows to recover mode-setter caches; RiskRecovery follows its possible mode-setter reset; the paired strategy owner restores last among these callback-sensitive owners. PlayerResearch hypotheses and three evidence lanes rebind generation-bound handles while preserving stable Career/source/producer IDs, row order, and allocators; confirmed close summaries preserve producer sequence and summary data while rebinding stamps; player inference preserves raw points, watermarks, evaluation, and source provenance while rebinding only the accumulator generation; public-journal restore retains L1/L2/provider/archive payloads and producer sequences while rebinding generation-bearing transition records to the target generation. The 36I restore keeps its immutable source-generation revision-9 segment unchanged and adds a distinct N→N+1 target-only owner projection using only the enumerated mappings and sentinels. The new 36I projection readback sub-slice compares all rows and stream metadata against that source segment. All six root-owner slots are populated. Production compile passed; independent narrow reviews returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3 findings. P2: restore-focused tests were not run per user direction, and the in-scope Java files are untracked so baseline diff attribution is unavailable. 36J target owners, the remaining required cross-owner links, full same-cut reconciliation, restore-permit closure, and candidate sealing remain incomplete, so the target remains unavailable. Career Storage remains `UNSUPPORTED`; E3C.2 Windows durability, E0-7 durable close checkpoints, 30-day retention/capacity, and trusted production publish remain independent gates.

### E3B.36L codec progress update (2026-12-01)

- All thirty-two revision-1 owner codecs pass independent narrow review with no unresolved P0–P3 and restore from decoded values. TransactionHistory restores from decoded state after exact encoded-value comparison rebinds its captured sidecar; player named-actor inference preserves separate raw-point and public-evidence bounds. PlayerResearch revision 3 preserves its ordered evidence lanes and root-bound decoded restore.
- Main Force restores its complete decoded decision owner after consuming the original snapshot permit. Stock quote restores the decoded symbol/current/previous quote/market volume/last-trade volume while consuming the original paired quote/analytics permit. Production compile passed; no tests were run.
- MarketAnalytics now serializes all analyzer histories/accumulators, indicator histories and current samples, and candle state. Decode and preflight check configured history capacities/values/aggregates, target configuration compatibility before permit consumption, closed and current candle state, and pattern-consistent signal values. The paired restore writes decoded analytics values while consuming the original permit snapshots. Production compile and independent re-review passed with no unresolved P0-P3.
- NoiseTrader's eight-slot decision owner, Kevin's single-actor strategy-mode and cadence/support owners, and the shared Kevin RiskRecovery owner now have explicit bounded binary codecs wired to decoded-value restore. The cadence codec also preflights profile parity, capture-relative deadlines, evaluation timestamps, execution-proposal constructors, and tactical-cache canonical values before permit consumption. Production compile passed; independent narrow re-review found no unresolved P0-P3.
- The codec inventory is now thirty-two revision-1 schemas across the model and session packages; all thirty-two decoded-value restore codecs passed independent narrow review with no unresolved P0–P3. TransactionHistory rebinds its source-cut identity sidecar only after exact encoded-value comparison. Player named-actor inference preserves up to 720 raw points separately from its 64 public-evidence projection; PlayerResearch revision 3 preserves ordered public/trade/order evidence and source receipts, with the decoded snapshot installed while the root permit remains tied to the original source. PersonalAI, RetailStrategyConfig, Retail Core, Retail BotStrategy, the 17-slot actor order-age owner, Black Shark/Yongsheng tactical-cache owner, Kevin misread owner, Public Market Activity owner, Institutional core owner, player LIMIT continuation owner, TransactionHistory, four-slot NamedAgent runtime owner, Black Shark Belief owner, Lao Wang Belief owner, and Lao Wang support owner passed production compile and narrow review. MarketAnalytics' bounded histories/aggregate/candle checks and target preflight also passed re-review. The typed envelope, complete owner manifest/shared-reference reconciliation, persistence, and playable continuation remain open; Career storage remains `UNSUPPORTED`.
- Black Shark Belief's revision-1 codec preserves each BeliefView map key separately from its snapshot key, preserves `lastView` and engine continuation without reconstructing or equating them, and restores decoded values while the permits stay bound to the source snapshot. Production compile and independent narrow review passed with no unresolved P0-P2. No tests were run; malformed input and populated detached restore remain dynamically unverified, and diagnostics continuation stays excluded by E3B.26.
- Kevin's misread bridge validates a strict bounded binary round-trip before the root permit is consumed, reconstructs and installs from the decoded owner while retaining original-snapshot permit identity, and rejects malformed UTF-16 during encoding. Production compile and independent narrow review passed with no P0-P3; no tests were run per user direction.
- The Public Market Activity bridge preserves the original snapshot permit binding while rebuilding the bounded OrderBook journal from decoded values; the codec retains event order/raw price bits and rejects unsupported owner metadata, malformed/trailing content, and size overflow. Production compile and independent narrow review passed with no P0-P3; no tests were run per user direction.
- The Institutional core codec preserves all seven fixed actor slots and order-age records under the adopted 200,000-entry cap. Restore validates decoded state before consuming the original-snapshot root permit, then performs decoded-value install/readback. Production compile and independent narrow review passed with no P0-P3; no tests were run per user direction.
- MarketMaker now serializes the fixed five-slot actor/account roster and complete decision parameters; detached restore validates existing actor bindings and applies/readbacks decoded state after consuming the original snapshot permit. Production compile passed and independent review found no P0-P3.
- TransactionHistory now round-trips through the explicit codec and verifies exact encoded equality before rebinding the immutable identity-group sidecar to the decoded snapshot. The root restore permit remains bound to the original source snapshot; the detached journal, orders, fills, and attribution rebuild from decoded values. Production compile and independent narrow review passed with no P0–P3; non-empty restore and malformed-input dynamic cases remain unverified. This still does not provide the typed envelope or persistent identity proof. Career storage remains `UNSUPPORTED`; all-owner manifest closure, complete shared-reference reconciliation, persistence, publish authority, and playable continuation remain open.

## 2.189 Career detached journal committed-source presence (E3B.34-S, 2026-11-24)

- **Observed gap:** The live public-intelligence journal's `careerCommittedSourceState` remains null until its first trusted committed transition, but the detached restore currently creates it unconditionally. A complete zero-transition source can therefore have different target inference-frame availability even when restored views match. Snapshot revision 7 does not directly store this presence bit.
- **Decision:** Keep revision 7 unchanged. Derive presence only from a same-cut trusted 36E/36K complete archive-prefix proof (`archiveHighWater > 0`); any missing or contradictory provenance is `UNKNOWN`, never an assumed absence. Bind the result to the one-use restore permit and compare source/target frame previews through a target-only pure-read gate. Required 36I/36J receipt links must also reconcile before any future seal can be considered.
- **Status:** E3B.34-S and E3B.36L-R.34S.1 are `DONE_WITH_RESIDUAL_RISK` under [36L-R](../implementation/PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md#e3b34-s-subslice--detached-kevin-pre_tick-shared-cut-gate): the former compares source/target journal inference frames; the latter now compares every 36I projection row and stream metadata with the immutable source. Production compile passed and independent reviews returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. Restore-focused tests remain unrun per user direction; required 36I/36J UNKNOWN links still keep the aggregate gate closed. 36J target-owner reconciliation and full AC6 remain incomplete; there is no seal caller, target execution, storage, or publication. Career Storage remains `UNSUPPORTED`.

## 2.190 Career detached 36J.1 public-activity projection (E3B.36J.1-R, 2026-11-24)

- **Decision:** [E3B.36J.1-R ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j1-r-detached-public-activity-projection) reopens only a private read-only N-to-N+1 projection over the exact immutable 36J.1 source snapshot. The source snapshot remains generation N; immutable activity/lifecycle rows, install baseline, post-install coverage, high-waters, and legal empty prefixes are preserved exactly.
- **Boundary at this slice:** The projection remained in the detached restore aggregate and was not installed into the OrderBook append owner; at that point the target bounded activity journal did not contain the earlier source prefix. Later E3B.36L-R.6-R restored the bounded journal (§2.193), and E3B.36L-R.36J.1-M attached the mutable 36J.1 owner under quarantine (§2.194). This read-only projection slice still does not complete mutable 36J, AC4/AC6, a seal, or playable continuation; 36J.2 and required source/target links remain open.
- **Phase:** [36L-R.36J.1](../implementation/PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md#e3b36l-r36j1-subslice--public-activity-read-only-projection) is `DONE_WITH_RESIDUAL_RISK` for the read-only projection. Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 code findings. Tests were not added or run; empty-prefix/invalid-permit runtime cases remain unverified. This does not complete the mutable 36J owner restore or seal gate.

## 2.191 Career detached 36J.2 quote/depth and query projection (E3B.36J.2-R, 2026-11-24)

- **Decision:** [E3B.36J.2-R ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36j2-r-detached-quote-depth-and-query-projection) keeps both exact generation-N source snapshots and adds only a private target-generation N+1 read-only wrapper. Preserve complete ordered quote/depth and nested query prefixes by immutable row identity; baseline-only quote (`ownerHighWater == 0`) and empty query tables (high-waters `-1`) are legal edge cases, not limits.
- **Reconciliation at this slice:** same-cut identity is checked against the 36J.1 source activity snapshot, including installation/cut metadata. Exact activity links retain existing `EXACT`/`UNKNOWN` classification; when classified EXACT, each linked activity kind and lifecycle stamp must match. At that point no live OrderBook append/query owner or bounded journal was restored; later 36L-R.6-R restored the bounded journal (§2.193), and 36L-R.36J.1-M attached the 36J.1 owner under quarantine (§2.194). 36J.2 quote/depth/query runtime owners remain unrestored.
- **Boundary:** this is read-only evidence only. It does not complete mutable 36J restore, AC4/AC6, sealing, exact-next-step continuation, storage, or playability; Career storage remains `UNSUPPORTED`.
- **Evidence/residual:** after Architect identified and removed an implementation restriction not present in the ADR, production `mvn -q -DskipTests compile` passed and independent narrow review/re-review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. No tests were added or run. Baseline-only/empty-query, raw-value retention, and invalid/replayed/foreign-thread permit behavior remain dynamically unverified. `GameSessionRuntime.java` and the new Phase/ADR/index files are untracked; `gaps.md` is already modified in the working tree, so a clean baseline diff cannot attribute this slice. 36K links, bounded-journal continuity, target execution, and candidate sealing remain open.

## 2.192 Career detached G-06 owner restore (E3B.36L-R.8-R, 2026-11-24)

- **Decision:** The revision-2 Career G-06 snapshot is restored in place into the detached target's existing final Lao Wang activity runtime. The target remains `RESTORING`; `anonymousPlayerTraceLatched` stays false, while the source `enabled=true` flag is staged only in the private aggregate. All candidate state, event evidence, observation receipts, clocks, and attention-weight iteration order are copied without observation, recalculation, effect consumption, RNG, or callback.
- **Source links:** Every consumed event and retained candidate-evidence event is matched by producer identity and sequence to the exact same-cut 36J.1 public-activity source, including full immutable event values. A missing or mismatched link rejects the detached candidate. Existing 36J.2 `EXACT`/`UNKNOWN` status is preserved; this restore does not infer that G-06 consumed quote/depth.
- **Status/evidence:** E3B.36L-R.8-R is `DONE_WITH_RESIDUAL_RISK`. Runtime restore and root → model → runtime permits are implemented. `mvn -q -DskipTests compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. Per user direction no tests were added or run. Permit misuse/thread cases, non-empty captured states, map-order runtime readback, source-link mismatch, later actor-owner restoration, and target execution remain unverified. G-06 continuation classifications remain `UNKNOWN_UNPROVEN` / `UNKNOWN`; no candidate seal, Career storage, or playability is claimed.

## 2.193 Career detached bounded public-activity journal restore (E3B.36L-R.6-R, 2026-11-24)

- **Decision:** The exact E3B.6 revision-1 snapshot hydrates the detached target's existing constructor-fresh 256-event journal. Career factory identity/day restore does not call generic V1/V2 `beginAtTick`; source FIFO and all five metadata fields remain authoritative. Target-owned entries are prepared from immutable values and read back exactly.
- **Source reconciliation:** Bounded latest must equal 36J.1 source/owner and 36J.2 activity high-waters. Every retained event above the 36J.1 install baseline must match the same-cut source prefix by sequence and full event value. Events at or before baseline are retained without invented producer evidence; 36J.2 `EXACT`/`UNKNOWN` is unchanged.
- **Boundary:** This restores only the bounded journal, not mutable 36J.1 append, quote/depth, or query owners. The target remains unpublished/unexecutable; parent AC4/AC6, cross-owner reconciliation, seal, Career storage, and playable continuation remain open.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed; independent narrow source review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. No tests were added or run per user direction. Bounded overflow/eviction source states, runtime failure and permit misuse/thread cases, dynamic lock behavior, and actual continuation are not exercised. Existing worktree is broadly dirty/untracked, so baseline diff attribution is limited.

## 2.194 Career detached mutable 36J.1 activity-owner restore quarantine (E3B.36L-R.36J.1-M, 2026-11-24)

- **Decision:** Rebuild the actual detached 36J.1 append owner from the same revision-1 source snapshot at runtime generation N+1 while preserving source snapshot/history generation N. Use a copied mutable list with original immutable rows and exact install/last lifecycle stamps.
- **Quarantine:** Revision 1 has no per-row generation segments and no stored pending/failure flags. Successful source capture proves zero pending/no failure at capture; it does not define a future mixed-generation continuation. Therefore the restored target owner stays quarantined: no prepare/prepareBatch, normal owner snapshot, bounded activity frame read or live stamp scope; the model installed flag remains false.
- **Boundary:** Bounded journal and 36J.1 mutable owner restoration still do not restore 36J.2 quote/depth/query, remove quarantine, satisfy AC4/AC6, seal, enable storage or make the candidate playable.
- **Evidence/residual:** After correcting the owner import and install-stamp reference, production compile exited 0 and independent Terra Max review returned `PASS_WITH_RESIDUAL` with no unresolved P0–P3; stale historical wording in §2.190/§2.191 was also corrected and re-reviewed. No tests were added or run. Empty/non-empty prefixes, quarantine bypass, permit misuse/thread, readback failure, lock interleavings and future cross-generation capture remain dynamic residuals.

## 2.195 Career detached mutable 36J.2 quote/depth and query owner restore quarantine (E3B.36L-R.36J.2-M, 2026-11-24)

- **Decision:** Restore the same-cut quote/depth revision-2 and nested query revision-4 snapshots as target-owned mutable owners at generation N+1. Preserve source DTOs, source rows, source projection, and existing `EXACT`/`UNKNOWN` classifications unchanged at generation N. Restore consumer query rosters only through the existing deterministic mapping; unsupported kinds fail closed.
- **Quarantine:** Both owners are attached atomically only after full owner readback under the OrderBook engine lock. Quote `currentSource()` reports `UNKNOWN`; quote append/capture, normal query execution, and owner capture reject while quarantined. The 36J.1/G-06 quarantine remains active and `careerPublicActivityHistoryInstalled` remains false.
- **Boundary:** This completes the paired mutable-owner restore slice only. Remaining same-cut receipt/source reconciliation, permit closure, parent AC4/AC6, candidate sealing, E3C storage, and cross-generation quarantine release remain open. The detached candidate is not executable, saveable, or playable.
- **Evidence/residual:** Forced fresh production compile `mvn -q -DskipTests "-Dmaven.compiler.useIncrementalCompilation=true" compile` exited 0. Independent Terra Max final re-review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run. Baseline-only/empty-query cases, permit misuse/thread cases, attachment failure, quarantine bypass, dynamic lock interleavings, and target execution remain unverified. The broadly dirty/untracked worktree limits full baseline diff attribution.

## 2.196 Career detached root restore authority closure (E3B.36L-R.AC2-C, 2026-11-24)

- **Implementation:** `createCareerRestoreTarget()` now closes the root restore permit and bootstrap-origin capability only after the fixed restore sequence and same-cut preview complete. Closure checks the exact target/thread, released active-root lifecycle lock, complete root owner aggregate, evaluated preview, and every root permit `Issued`/`Consumed`/`Bound` state.
- **Boundary:** Receipt classifications remain unchanged; `UNKNOWN` still fails the shared-cut seal gate. The private restore factory still has no caller, and this does not add a seal, persistence, publication, execution, quarantine release, or playable continuation.
- **Evidence/residual:** Forced fresh production compile exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings, and checked all 75 permit state fields. No tests were added or run. Construction failure, permit misuse, lock interleavings, receipt/source reconciliation, parent AC6, and candidate sealing remain open. Career storage remains `UNSUPPORTED`.

## 2.197 Career 36I current-depth receipt to restored 36J.2 rows (E3B.36L-R.36J.2-M.2, 2026-11-24)

- **Implementation:** After the detached quote/depth and query owners complete their existing readback path, each 36I current-depth receipt is checked against its generation-N quote/depth source row and the corresponding target projection row. The check covers source identity/generation/producer/sequence, fact EventKey, pass stamp, row lifecycle tick, full row equality, and the input order-book facts.
- **Classification:** `QuoteFactReferenceCoverage` stays `UNKNOWN` if source coverage or any receipt is unknown or a row/fact check fails. It becomes target `EXACT` only when the source was already `EXACT` and every comparison passes; this result is now required by the private shared-cut seal gate.
- **Evidence/residual:** Forced fresh production compile exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Dynamic non-empty receipts, mismatch/failure injection, owner readback, and lock interleavings remain unverified. This is one AC6 link only; other cross-owner reconciliation, full AC6, seal, E3C storage, and playable continuation remain open.

## 2.198 Career 36I prior-depth receipts to restored 36J.2 rows (E3B.36L-R.36J.2-M.3, 2026-11-24)

- **Implementation:** Each indexed prior-depth sample receipt is checked against its same-cut source-N row and corresponding target N+1 projection row, including identity/generation/producer/sequence, fact EventKey, pass stamp, strict prior tick, complete row value, bid/ask availability, and visible depth.
- **Sliding-window correction:** Source and target comparators now require nondecreasing sequence only inside each fact input's sample list. The provider's prior-depth history is a rolling overlapping window across ticks; comparing adjacent ticks' window edges falsely marked valid receipts `UNKNOWN`. Both source and target remain fail-closed within each window.
- **Evidence/residual:** Forced fresh production compile exited 0. Terra Max review closed the P1 and re-review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Runtime window data, mismatch/failure injection, and lock interleavings remain unverified. Other AC6 links, candidate seal, E3C storage, and playable continuation remain open.

## 2.199 Career E4.13 order-evidence receipt reconciliation (E3B.36L-R.AC6-O1, 2026-11-24)

- **Gap:** PlayerResearch revision 3 preserves `OrderEvidence` and its `CareerPlayerOrderEvidenceSourceReceipt`, but E4.13 initially left the source event link UNKNOWN; this prevented complete same-cut research evidence lineage.
- **Implementation:** The raw continuation candidate resolves each receipt by producer event sequence against the same-cut complete `CareerPlayerLimitOrderOwnerSnapshot`. It requires a trusted matching owner stamp and `COMPLETE` coverage; each retained event sequence must be positive, unique, and within the owner high-water. Sequence holes are valid because released reservations consume a sequence without publishing an event. A linked event must be `CANCELLED` and match receipt identity/day/sequence plus exact order ID, symbol, side, submitted/accepted limit prices, remaining quantity, day/tick, and cancellation source. Public, trade, and order evidence classifications are all required to be non-UNKNOWN before the detached shared-cut receipt gate can pass; `NO_REFERENCES` is valid and `UNKNOWN` stays unresolved.
- **Evidence:** `mvn -DskipTests "-Dmaven.compiler.useIncrementalCompilation=true" compile` recompiled 693 Java source files and returned `BUILD SUCCESS`. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3 findings. No tests were added or run per user direction.
- **Boundary/residual:** Source-link classification only; no receipt rewrite, owner revision change, target activation, candidate seal, storage, or playability. Non-empty runtime evidence, mismatch injection, failure paths, and lock interleavings remain unverified. Parent AC6 and other target/source links remain open.

## 2.200 Career disabled Event/News policy to L1 EventFacts gate (E3B.36L-R.AC6-E1, 2026-11-24)

- The detached source shared-cut gate now requires the existing `L1_EVENT_DISABLED_POLICY_CONSISTENT` classification. That classification ties the same-cut trusted Event/News-disabled policy owner to complete L1 fact history whose EventFacts are unavailable; missing or mismatched evidence remains `UNKNOWN` and blocks the gate.
- This only wires the existing source reconciliation into the shared-cut gate. No Event/News capability, policy writer, snapshot contract, target execution, seal, storage, or gameplay behavior changes.
- Production compile recompiled 693 Java source files and returned `BUILD SUCCESS`; independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests are added or run. Dynamic mismatch cases and lock interleavings remain unverified; parent AC6, candidate seal, Career storage, and playable continuation remain open.

## 2.201 Career committed trades to bounded transaction history (E3B.36L-R.AC6-T1, 2026-11-24)

- The raw continuation candidate now classifies the same-cut unbounded committed-player-trade owner against `CAREER_TRANSACTION_HISTORY/PRIMARY`. Each shared transaction ID must match price, quantity, timestamp, simulation tick, symbol, and PLAYER buyer/seller roles; each retained player transaction must link back to the committed-trade owner. Duplicate or conflicting records and unresolved missing links remain `UNKNOWN`.
- Retained PLAYER transaction rows must also preserve strictly increasing committed-trade producer sequence; sequence gaps and an evicted old prefix are allowed, reversed order remains `UNKNOWN`.
- A committed trade absent from the bounded TransactionJournal is treated as expected eviction only when the 1,000-entry journal is full and its tick is strictly older than the oldest retained tick. No owner contract or retention behavior changes.
- Production compile recompiled 693 Java source files and returned `BUILD SUCCESS`. Independent Terra Max final re-review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3; the retained PLAYER sequence-order P1 is closed. No tests added or run. Same-tick eviction, mismatch injection, and lock interleavings remain unverified. Parent AC6, candidate seal, Career storage, and playable continuation remain open.

## 2.202 E3B.36L-R AC4 transaction and player LIMIT history restore gap (2026-11-24)

- **Gap:** The same-cut source candidate captures `CareerTransactionHistoryOwnerSnapshot` revision 1 and player LIMIT continuation revision 2. The LIMIT lifecycle owner is now restored by E3B.36L-R.AC4-LIMIT-R1, but TransactionJournal/attribution are still not restored. AC4 therefore remains incomplete.
- **Architecture decision:** [E3B.36L-R AC4 history restore addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-rac4-detached-transaction-and-player-limit-history-restore) splits the work. Implement LIMIT history first using the existing continuation snapshot, target owner origin, one-use permits, active-order/trade reconciliation, and exact readback. Transaction restoration is a later slice requiring a private same-cut order-reference identity sidecar; keys/values alone cannot prove aliases.
- **Boundary:** Both slices remain detached-only; they do not add Career storage, candidate activation, seal, publication, UI, or playable continuation. LIMIT-R1 preserves its target origin and source `UNKNOWN`/`INCOMPLETE` classifications; transaction restore with identity sidecar remains the next slice.
- **Evidence/residual:** LIMIT-R1 production compile forcibly recompiled 693 Java sources and exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, no remaining P0–P3; three initial P1 findings were fixed and re-reviewed. No tests were added or run. Non-empty restore behavior, permit misuse, mismatch/failure injection, and lock interleavings remain unverified. Parent AC4/AC6, candidate seal, Career storage, and playable continuation remain open.

## 2.203 E3B.36L-R AC4 detached transaction history restore (E3B.36L-R.AC4-TXN-R1, 2026-11-24)

- **Implementation:** The unpublished target now restores the revision-1 transaction snapshot through a private same-cut identity sidecar. FIFO positions map to identity groups using `IdentityHashMap`; only explicit source `==` proof permits aliasing a restored active-book order. Other historical orders are reconstructed once per group and rebound to the target Career roster. Transaction/fill fields and timestamps, target logical clock, journal FIFO, and attribution insertion order receive full readback.
- **Boundary:** This closes the transaction-history child only. The candidate remains detached; no seal, publication, storage, execution, UI, or playable continuation is enabled. Parent AC4/AC6 and other seal gates remain open. Source `UNKNOWN_UNPROVEN`/`INCOMPLETE` is not upgraded.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3; the synthetic MARKET/FOK order P1 and historical-order readback P2 were fixed and re-reviewed. No tests were added or run. Non-empty MARKET/FOK restore, alias-group cases, permit misuse, failure injection, lock interleavings, and target-clock follow-on behavior remain dynamically unverified.

## 2.204 E3B.36L-R PlayerResearch public evidence target archive reconciliation (2026-11-25)

- **Gap:** The source candidate linked public PlayerResearch attachments to its same-cut archive, but detached restore had not proven those attachments still resolve against the actual target N+1 archive.
- **Implementation:** The target notebook snapshot now checks the hypothesis-to-local-ID mapping, attachment index/order, revision, tick, and evidence fields after generation rebinding. The target-bound journal preview reads back only the requested stable archive sequences; each actual target transition is canonicalized with `snapshotSource` and compared to its target attachment. The result feeds the existing private shared-cut receipt gate.
- **Boundary:** `NO_REFERENCES` is valid only when source and target have no public evidence. Source `UNKNOWN`, missing rows, mismatched attachments, or extra target evidence remain unresolved. No writer, snapshot revision, live query, publication, seal, storage, execution, or UI changed.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3 findings. No tests were added or run. Target stable Career IDs are preserved by detached restore construction but are not independently exposed by the target workspace; populated attachments, mismatch/failure injection, permit misuse, lock interleavings, and full baseline diff attribution remain unverified. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## 2.205 E3B.36L-R restored target committed trades to TransactionJournal reconciliation (2026-11-25)

- **Gap:** AC6-T1 proves that the source committed-trade and transaction-history snapshots agree, while AC4-TXN-R1 restores both into the detached target independently. The target owners had no final cross-owner reconciliation after restoration.
- **Implementation:** AC6-T2 adds a read-only check after TransactionJournal and attribution readback under the existing restore locks. It compares actual target committed-trade owner entries with journal rows, validates the target PLAYER roster identity and sequence, and reuses T1's strict full-journal bounded-eviction rule. Any malformed, missing, duplicate, or mismatched state fails detached restore.
- **Boundary:** No owner writer, public contract, capacity, schema, storage, candidate activation/seal, execution, or UI changes. The active source remains untouched if the unpublished candidate is discarded.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3 findings. No tests were added or run. Populated mismatch injection, eviction boundaries, permit misuse, and lock interleavings remain unverified; the broadly dirty/untracked worktree limits full baseline diff attribution. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## 2.206 E3B.36L-R Kevin depth delivery receipt target reconciliation (E3B.36L-R.AC6-KD1, 2026-11-25)

- **Gap:** The source 36I classifier proves Kevin `prepare` and Goal-preflight depth receipts resolve against source-generation quote/depth records. Current/prior fact receipts also have target projection checks, but Kevin's consumer deliveries were not included in target shared-cut receipt reconciliation.
- **Implementation:** KD1 adds a private gate input that pairs each pass-aligned delivery with its 36I input, then joins delivered receipts by source owner sequence to the target N+1 quote/depth projection row after exact 36J.2 restore readback. It compares Career/generation/producer identity, sequence, consumer tick/pass stamp, and all delivered retail bid/ask values and volumes. `NOT_REACHED`/`NO_DELIVERIES` remain valid; mismatch keeps the shared-cut gate false.
- **Boundary:** Kevin deliveries only. No RetailActor delivery, source writer, quote/depth owner, DTO revision, publication, seal, storage, execution, or UI change.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3 findings. No tests were added or run. Populated receipt mismatch, missing rows, no-delivery boundary, permit misuse, and lock interleavings remain unverified; the broadly dirty/untracked worktree limits full baseline diff attribution. RetailActor target links and parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## 2.207 E3B.36L-R RetailActor and RetailOpportunity delivery target reconciliation (E3B.36L-R.AC6-RD1, 2026-11-25)

- **Gap:** Source 36I validation already ties RetailActor and RetailOpportunity depth deliveries to exact source quote sequences and expected consumer rosters. Those delivered sequences had not been joined to target N+1 36J.2 quote rows in the shared-cut gate.
- **Implementation:** `DONE_WITH_RESIDUAL_RISK`. RD1 requires fact inputs and restored query passes to correspond one-to-one by pass stamp and consumer tick; every RetailActor delivery must belong to that pass and match its expected actor roster. RetailOpportunity deliveries match their expected invocation/actor/kind calls. Each owner sequence resolves to the target quote projection and matches source identity, lifecycle tick, bid/ask raw double bits, and both volume fields after target owner restore readback. Kevin receipts and actor indexes are grouped by pass stamp once.
- **Boundary:** `NO_DELIVERIES` passes only with no fact/query passes and no expected calls. Unknown/missing/duplicate/mismatched target links keep the shared-cut gate false. Kevin links remain in KD1; no source writer, owner contract, storage, seal, execution, or UI changes.
- **Evidence/residual:** Production compile passed; independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, closing both identified P1 findings with no remaining concrete P0–P3. No tests were added or run. Non-empty mismatch, no-delivery boundary, permit misuse, and lock interleavings remain dynamically unverified. The existing source-capture roster validator still rescans receipts per pass and may be quadratic for long Careers. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## 2.208 E3B.36L-R PlayerResearch OrderEvidence target LIMIT reconciliation (E3B.36L-R.AC6-O2, 2026-11-25)

- **Implementation:** `DONE_WITH_RESIDUAL_RISK`. O2 joins target order-evidence rows by source stable Career hypothesis/local ID and attachment index/count, compares each full source snapshot after only N→N+1 generation rebinding plus unchanged role/note, and requires the corresponding O1 source link to be exact. The existing synchronous LIMIT restore consumes its permit, restores, and then asserts exact owner readback; O2 is called only after that restore returns successfully.
- **Boundary:** No owner/API/receipt schema change, storage, target activation, seal, execution, UI, or tests. The opaque evidence ID sequence remains hidden by its public view; the existing detached restore reissues it with the source sequence.
- **Evidence/residual:** Production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, and the documentation timing P2 was corrected and re-reviewed, leaving no concrete P0–P3. No tests were added or run. Non-empty evidence, mismatch, `NO_REFERENCES`, permit misuse, and lock interleavings remain dynamically unverified. Target receipt/opaque sequence and stable Career ID are not independently exposed by the workspace view; existing restore construction is the evidence. Parent AC6, candidate sealing, Career storage, and playable continuation remain open.

## 2.209 E3B.36L-R PlayerResearch TradeEvidence target committed-trade reconciliation (E3B.36L-R.AC6-TE1, 2026-11-25)

- **Gap:** Source AC6 links each attached TradeEvidence row to a committed-trade producer sequence, and AC6-T2 verifies the restored target committed-trade owner against its TransactionJournal. The target PlayerResearch TradeEvidence lane had not been compared with that exact source lineage after restore.
- **Implementation:** TE1 joins target hypotheses by preserved local identity and keys source links by stable Career identity plus attachment index, compares the full evidence snapshot after only N→N+1 generation rebinding, preserves role/note, and checks the exact source receipt/link. Target row lineage combines that source link, existing restore-constructor copy/rebind behavior, and AC6-T2's actual target owner readback. T2 alone is not source-row equality proof because its journal comparison permits expected bounded eviction. The target workspace supplies no retained-trade rows and its `sourceCurrentlyRetained` field represents only the bounded player-visible trade window, so TE1 does not use it as readback evidence. Stable Career ID and evidence receipt are not exposed by the target workspace. The result is included in the detached shared-cut gate after the synchronous transaction-history restore call returns from T2 readback.
- **Boundary:** Private read-only reconciliation only. No writer, owner, receipt schema, public accessor, restore behavior, activation, seal, storage, execution, UI, or tests change.
- **Evidence/residual:** `DONE_WITH_RESIDUAL_RISK`. Production `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`; the retained-window P1 and evidence-scope P2 were fixed and re-reviewed, leaving no concrete P0–P3. No tests were added or run. The target evidence receipt and stable Career ID are not exposed by the workspace view, so their preservation relies on existing detached restore construction. Source exact lineage, constructor copy/rebind behavior, and T2 target owner readback jointly support the target trade row; T2 alone permits bounded journal eviction. Dynamic populated/mismatch cases, `NO_REFERENCES`, permit misuse, and lock interleavings remain unverified. Parent AC6, candidate seal, Career storage, and playable continuation remain open.

## 2.210 E3B.36L-R latest L1 quote and volume receipts to target fact-provider cache (E3B.36L-R.AC6-L1C1, 2026-11-25)

- **Gap:** Source validation proves each 36I L1 fact input against its quote/last-volume receipts and the latest source provider cache. Detached restore reconciles 36I projection rows and restores the target public-intelligence provider cache, but the target preview did not expose or compare its terminal cache with the latest receipt pair.
- **Implementation:** In progress. Extend only the existing target-bound preview with an immutable copy of terminal cached tick/frame, quote source/raw price bits, and raw last-trade-volume. A private comparer will join these values to the latest exact source fact input and receipts; the shared-cut gate remains fail-closed. Historical receipts remain covered by 36I source validation and projection readback, not a per-tick target Stock-state claim.
- **Boundary:** No live provider capture, source writer/classifier, owner schema, general query API, storage, seal, target execution, UI, or tests.
- **Evidence/residual:** `DONE_WITH_RESIDUAL_RISK`. Production compile exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`; the projection-readback order P2 was fixed and re-reviewed, leaving no concrete P0–P3. No tests were added or run. Missing/mismatched cache, permit misuse, and lock interleavings remain dynamically unverified. This proves only terminal target cache correspondence. Parent AC6, candidate seal, Career storage, and playable continuation remain open.

## 2.211 E3B.36L-R private diagnostic seal gate (2026-11-25)

- **Gap:** The detached target previously closed restore authority after aggregate completion and preview evaluation, without requiring the shared-cut preview to pass. This left no private lifecycle marker proving all fixed root scopes and required cross-owner links had closed together.
- **Decision/implementation:** `ADOPTED_WITH_GATES` under [E3B.36L-R Private Diagnostic Seal ADR](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-private-diagnostic-seal). The private target now requires aggregate completeness, the existing shared-cut gate, and all issued/consumed root scopes; it revokes restore/bootstrap authority before setting `SEALED_DIAGNOSTIC`. Failure still discards the candidate.
- **Boundary:** Diagnostic state only. No public factory caller, storage, publication, quarantine release, scheduler, tick, order, transaction, callback, query, UI, or playability claim. Formal AC1/persistence completeness stays open; non-required UNKNOWN/INCOMPLETE remains unchanged.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Final independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3 across all 29 owner readbacks, restore-origin/roster boundaries, PlayerResearch, order-age and public-intelligence comparisons. The full target Book queues/indexes/allocator, notebook and stable identity sequence, journal/L1/L2/fact-provider/archive/committed projection, and committed-trade entries/coverage are compared before evidence is recorded. Actor order age rejects future, arithmetic-overflow, and tracker-saturation cases rather than certifying a lossy map. Former pacing residual: the existing Career speed enum now restores and reads back the exact target period for non-PAUSED speeds; PAUSED retains an inert target period and the next selected speed reassigns it before root scheduling. This is static source evidence, not runtime publish/resume proof. No tests were added or run. No factory caller exists; non-empty candidate, failure-injection, permit/thread misuse, and lock interleavings remain dynamically unverified.


## 2.212 Career detached scheduler period restoration (E3B.36L-R.SPEED-1, 2026-11-25)

- Gap: CareerIdentityDayOwnerSnapshot captures the adopted Career speed enum, while a fresh detached model starts with a 1000 ms period. Restoring only the enum would leave a FAST/TURBO target with a different model period until the first speed command.
- Implementation: The existing owner restore applies CareerSimulationSpeed.getPeriodMillis() for non-PAUSED speeds and verifies the restored model period in its local readback. PAUSED retains the target's inert constructor period: Career pause blocks ticks, and selecting any non-paused speed assigns its configured period before the root scheduler resumes. No snapshot revision, scheduler handle, or live scheduling action is added.
- Evidence/residual: `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no concrete P0–P3. No tests were added or run. This closes the static FAST/TURBO period mismatch; detached runtime readback and future publish/resume remain unavailable and unverified. Career storage remains `UNSUPPORTED`.

## 2.213 Career G-06 anonymous activity owner codec (E3B.36L.CODEC-G06-ANONYMOUS-ACTIVITY-1, 2026-12-01)

- **Implementation:** `DONE_WITH_RESIDUAL_RISK`. Added an explicit bounded revision-1 binary schema for the complete revision-2 G-06 snapshot, including multi-day consumed observations, ordered candidate/evidence state, raw event price bits, and attention-weight iteration order. The observation bound follows the decoded allocation budget, not a single trading day's tick count.
- **Restore boundary:** the root/model/runtime chain stays bound to the original source snapshot. Both one-use permit layers accept the decoded snapshot only after exact encoded-value equality; the current Lao Wang owner installs and reads back decoded state without replaying observation or recalculating cognition. The detached G-06 latch remains false.
- **Evidence/residual:** forced production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL` with the initial one-day observation cap and root decoded-permit delegation findings fixed and re-reviewed. No tests were added or run. Populated restore, malformed payload, permit misuse, thread/lock behavior, and source-link mismatch remain dynamically unverified. Typed envelope, full owner manifest/shared-reference reconciliation, Career storage, and playable continuation remain open.

## 2.214 Career 36J.1 public activity history codec (E3B.36L.CODEC-36J1-ACTIVITY-HISTORY-1, 2026-12-01)

- **Implementation:** `DONE_WITH_RESIDUAL_RISK`. Added a revision-1 bounded binary codec for the full public activity-history snapshot, preserving ordered events, lifecycle stamps, raw event price bits, capture/install metadata, and legal empty prefixes. The encoder uses the decoder's same 256 MiB decoded-cost accounting plus a 1 KiB margin, while the writer remains capped at 128 MiB.
- **Restore boundary:** round-trip and exact encoded-value comparison happen before permit consumption. The permit remains tied to the source snapshot; the quarantined target owner is constructed from decoded state and read back before attachment. Empty histories also require terminal lifecycle stamps not to precede install stamps.
- **Evidence/residual:** production compile passed; independent narrow re-review confirmed capacity symmetry and found no P0–P2. No tests were added or run. Populated restore, malformed payload, permit misuse, source-link mismatch, and runtime lock interleavings remain dynamically unverified. Parent envelope, cross-owner reconciliation, Career storage, and playable continuation remain open.

## 2.215 Career 36J.2 quote/depth and nested query codecs (E3B.36L.CODEC-36J2-QUOTE-DEPTH-QUERY-1, 2026-12-01)

- **Implementation:** `DONE_WITH_RESIDUAL_RISK`. Added bounded revision-1 codecs for the revision-2 quote/depth history and nested revision-4 query history. Ordered passes, consumers, queries, returned orders, quote facts, top-five depth, raw floating-point bits, lifecycle stamps, and activity links are retained.
- **Budget/restore:** The 128 MiB encoded and 256 MiB decoded limits cover both the quote/depth owner and nested query. The restore seam round-trips and compares both against original source snapshots while permits remain source-bound. It installs both decoded target owners under quarantine and attaches them together only after both readbacks under the existing engine lock.
- **Evidence/residual:** production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL` with no concrete P0–P2. No tests were added or run. Malformed payload, populated restore, permit misuse, failure injection, and lock interleavings remain dynamically unverified. Parent envelope, public-intelligence codecs, cross-owner reconciliation, Career storage, and playable continuation remain open.

## 2.216 Career 36I public-intelligence tick-input history codec (E3B.36L.CODEC-36I-TICK-INPUT-1, 2026-12-01)

- **Implementation:** `DONE_WITH_RESIDUAL_RISK`. A revision-1 bounded binary schema now encodes all fields of the revision-9 tick-input history: three input streams, stream/pass metadata, typed public market and anonymous inference frames, quote/depth source receipts, Kevin/Retail deliveries, and ordered Retail opportunity call rosters. Nested lists, enums, strings, and raw floating-point bits are explicit.
- **Budget/restore:** Strict UTF-8/enum/boolean and trailing-data decoding; maximum 128 MiB encoded and 256 MiB estimated decoded state. Restore exact-round-trips the detached snapshot, retains the original source-bound permit, copies decoded rows to the N+1 projection, and verifies every projected row before consuming the permit or installing the root aggregate. The later shared-cut readback remains in place.
- **Evidence/residual:** final production compile passed. Independent review found one P2 for post-install readback; the check now runs before permit consumption and was re-reviewed closed. No tests were added or run. Malformed-input, populated runtime restore, permit misuse, failure injection, and concurrency behavior remain dynamically unverified. Root public-intelligence owner codec, envelope/manifest and cross-owner reconciliation, Career storage, and playable continuation remain open.

## 2.217 Career root public-intelligence exact-source bridge constraint (E3B.36L.CODEC-PUBLIC-INTEL-ROOT-1, 2026-12-01)

- **Decision:** Reuse adopted E3B.36L-R authority. The root owner codec's pure decoder returns fixed value DTOs and local source reference IDs only. Do not make `CareerCurrentQuoteDepthSource.exact(...)` public or let arbitrary decoded bytes mint EXACT source objects.
- **Source proof:** A one-use source bridge under GameSessionRuntime child authority may materialize an EXACT handle only after same-cut 36J.2 generation-N row identity, complete raw facts, Retail quote/depth, and any existing receipts agree. The handle remains generation N during quarantine. UNKNOWN stays UNKNOWN and missing receipts are never synthesized.
- **Alias/readback:** `PublicMarketFactProvider` reuses source object instances across depth history/current/prior caches, so reference IDs must preserve shared versus distinct instances, UNKNOWN, and null. Verify decoded provider rows and alias readback before permit consumption or aggregate installation; reject and discard the detached target on mismatch.
- **Implementation:** `DONE_WITH_RESIDUAL_RISK`. The revision-1 root snapshot codec preserves all revision-7 owner fields and raw bits. Source reference IDs are resolved through a GameSessionRuntime one-use child permit and model.core bridge, which validates EXACT handles against same-cut generation-N 36J.2 rows and existing receipts; UNKNOWN/null and provider aliasing are preserved. Decoded-value and alias readback finish before permit consumption or detached restore.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed. Independent `gpt-6.1-terra` max review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. Malformed payload, populated restore, permit misuse, failure injection, lock interleavings, and mismatch cases remain dynamically unverified. This does not complete the parent envelope/manifest reconciliation, enable Career storage, or make the game playable; those remain open. No source API or active-root semantics changed.

## 2.218 E3B.36L fixed typed-envelope framing (2026-12-01)

- **Implementation:** `DONE_WITH_RESIDUAL_RISK` for framing plus typed payload dispatch. The fixed revision-1 Career envelope declares the exact 37-owner manifest (8-owner capture cut, 3 activity/history owners, 26 additional owners), requires ordered revision-1 payload slots, and is bound to an AFTER_MARKET capture stamp. The raw 36K candidate constructor rejects a missing, reordered, duplicate, or unsupported manifest before candidate construction continues.
- **Codec/rebuild input:** Strict UTF-8, manifest count/order, payload/revision bounds, trailing-data rejection, a 128 MiB encoded cap, and a 256 MiB decoded-payload-byte budget including manifest overhead. This is not a JVM object-graph heap bound. All 37 owner payloads now decode through their fixed typed codecs and must re-encode byte-for-byte. After exact envelope readback, those decoded DTOs are installed into the private captured frame and consumed by the existing detached restore helpers; the transaction-order identity sidecar rebinds only after exact owner-byte equality. No restore authority or filesystem operation is carried by the envelope.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed; independent Terra Max review returned `PASS_WITH_RESIDUAL` with no unresolved P0–P3, and the inventory wording was re-reviewed closed. No tests were added or run. Peak heap with decoded DTOs and source/target snapshots coexisting remains unmeasured. `captureCareerRawContinuationCandidateFrame` and `createCareerRestoreTarget` still have no production caller. Same-cut cross-owner reconciliation and candidate closure remain gated; this does not enable save/load, Career storage, or playable continuation.

## 2.219 E3B.36L-R transaction order identity evidence payload (2026-12-01)

- **Decision:** Adopted the [versioned identity evidence ADR](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-transaction-order-identity-evidence-versioning). Keep the outer envelope revision 1 and fixed 37-owner manifest; slot 36 alone advances to payload codec revision 2.
- **Implementation:** The transaction payload now contains revision-1 owner bytes plus dense first-appearance buy/sell identity groups, group count, and sorted active OrderBook group IDs. Canonical decode validates the value data, and detached restore input builds its private sidecar from decoded values instead of rebinding the source sidecar.
- **Boundary/evidence:** Production compile passed; independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no P0/P1. No tests were added or run. Slot-36 revision 1 is rejected for exact restore. Maximum-payload heap remains unmeasured. This does not add a production caller, source-free bootstrap authority, disk storage, candidate execution, publication, or playable continuation; `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.220 E3B.36L-R bytes-decoded bootstrap metadata (2026-12-01)

- **Decision/implementation:** Adopted the [bytes-decoded bootstrap metadata ADR](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-decoded-bootstrap-metadata). Career envelope outer revision is now 2; the exact 37 owner slots and slot-36 revision-2 identity payload remain fixed. Metadata carries the seed passed into trusted `createCareer`, the tick-zero bootstrap stamp, and EventFacts route capture state.
- **Boundary:** The same-root round-trip compares decoded metadata with the private trusted capture before installing decoded owners. Decoding metadata alone does not prove historical trusted origin and does not issue source-free restore authority. Existing trusted raw-frame classification and live-root permits are unchanged.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed; independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. No tests were added or run. Metadata mismatch/malformed runtime behavior is unverified. This does not create a candidate caller, enable source-free continuation, disk storage, execution, publication, or playability; `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.221 E3B.36L-R bytes-decoded two-owner restore (2026-12-01)

- **Architecture:** Adopted a private bytes-only authority and immutable decoded cut limited to restoring identity/day and RNG into an isolated `RESTORING` model. The route must canonicalize all 37 owners, restore/read back these two owners, then revoke all authority and destroy the target.
- **Trust boundary:** Bytes cannot establish `TRUSTED_FACTORY`, EventFacts/research closure, or that the Career is not collapsed. No candidate is returned, sealed, executed, published, or stored.
- **Collapse continuation:** `careerCollapseOutcome` 與 model/account ended latches 不屬於 37 個 domain-owner slots；已由 revision-3 `CareerTypedEnvelope.TerminalSection` 獨立保存。E3B.36L-R 與後續 E3C bytes candidate 已接上 source-stamp 核對、隔離 target restore 和三方 latch readback（見 §2.222、§2.223）。因此不再以「缺少 terminal payload」作阻塞；durable save/load、source all-owner、容量、耐久性與 publish gate 仍須各自通過，`CareerStorageCapability` 維持 `UNSUPPORTED`。
- **Status:** Phase `E3B.36L-R.BYTES-TWO-OWNER-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`; production compile passed and independent Terra Max review returned `PASS_WITH_RESIDUAL` with no actionable P0-P3 findings. Dynamic restore/cleanup and interleavings remain unverified. Career save/load, strict durability, all-owner reconciliation, Collapse continuation, and playable restart remain open.

## 2.222 E3B.36L-R root-owned terminal section (2026-12-01)

- **Decision/contract:** Outer Career envelope revision 3 now carries a bounded revision-1 root-owned `OPEN` / `COLLAPSED` section. The fixed 37-owner order and slot-36 revision 2 are unchanged; revision 2 is explicitly rejected by this route.
- **Capture/state consistency:** A trusted root capture cross-checks the committed root outcome with model and account ended latches under the existing root → model → account order. Missing or contradictory combinations fail closed. Collapse outcome identity, source generation, day, and simulation tick must equal the capture stamp.
- **Evidence/residual:** Production compile passed; independent Terra Max review reported no P0/P1 and one P2 documentation status issue, now synchronized. No tests were added or run; dynamic OPEN/COLLAPSED round-trip, contradictory-state rejection, and cleanup/interleaving behavior remain unverified. Terminal bytes do not prove source trust or durability. The other 35 owners, terminal latch restore, strict storage, Career publish, and playable restart remain blocked.

## 2.223 E3B.36L-R bytes quote and analytics restore (2026-12-01)

- **Implementation:** Source-free bytes restore now decodes slot 14 model analytics and slot 15 stock quote from the exact canonical cut, validates their shared identity/stamp, restores them jointly after identity/day, and permits RNG only after pair readback. Existing source-bound validation and model API signatures remain unchanged.
- **Containment:** The diagnostic target stays isolated and is destroyed in cleanup; terminal bytes are not installed. No other owner, storage, or publish route is enabled.
- **Evidence/residual:** Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL` with no P0/P1. The P2 stale Phase status was corrected and closed by docs-only re-review. No tests were added or run. Populated restore, wrong-thread/target, cleanup failure, and lock interleavings remain unverified. Other 33 owner restores, full reconciliation, Career storage, and playable restart remain open.

## 2.224 E3B.36L-R bytes participant-account and OrderBook restore (2026-12-01)

- **Implementation:** The bytes diagnostic decodes slot 5 participant accounts and slot 6 OrderBook from the same canonical revision-3 cut. It prevalidates `AFTER_MARKET`, all 37 zero-frozen accounts, an empty active book, and shared identity/stamp before candidate creation. Accounts are restored/read back after RNG; OrderBook follows account readback and uses the existing joint reservation contract.
- **Boundary:** Compile passed; independent narrow review found no actionable P0–P3. No tests were added or run. Source files are untracked, preventing baseline diff attribution. Dynamic malformed input, thread/target misuse, partial account failure, cleanup, and lock interleavings remain unverified.
- **Remaining:** Target is still discarded and non-publishable. Terminal latches, other 31 owners, full cross-owner/receipt reconciliation, trusted source proof, exact continuation, strict Career storage, publication, and playable restart remain open.

## 2.225 E3B.36L-R bytes bounded-activity and 36J.1 history restore (2026-12-01)

- **Implementation:** The private revision-3 bytes diagnostic restores slot 13 bounded activity, projects slot 8 from source generation N to target generation N+1, then restores/readbacks the quarantined mutable slot-8 owner. Slot 9 is checked for same-cut/high-water consistency only and is not installed.
- **Evidence/residual:** `mvn -q -DskipTests compile` passed; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Deliberate payload mismatch, permit/thread misuse, quarantine bypass, cleanup failure, and lock interleavings remain dynamically unverified. The bytes cut does not establish historical source trust; the untracked runtime file prevents baseline diff attribution.
- **Remaining:** Candidate remains isolated and discarded. Slot 9, remaining owners, full cross-owner/receipt reconciliation, terminal-latch installation, source trust, exact continuation, strict Career storage, publication, and playable restart remain open.

## 2.226 E3B.36L-R bytes 36J.2 quote/depth and nested query restore (2026-12-01)

- **Implementation:** Slot 9 now establishes a source-N/target-N+1 immutable projection, then restores and reads back the paired quote/depth and nested-query mutable owners before attaching them together. The exact nested query object is retained; slots 13 and 8 remain prerequisites.
- **Boundary/evidence:** Bytes-sourced quote/activity coverage remains `UNKNOWN`; source-bound raw-stamp identity checks and lock order are unchanged. Compile passed, and independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Baseline-only/empty-query, malformed nested history, permit misuse, lock interleavings, and cleanup failure remain dynamically unverified; runtime source is untracked, so baseline diff attribution is unavailable.
- **Remaining:** The candidate remains quarantined and discarded. Other owner restores, full cross-owner/receipt reconciliation, terminal latch installation, historical source trust, strict Career storage, publication, and playable restart remain open.

## 2.227 E3B.36L-R bytes committed player-trade history restore (2026-12-01)

- **Implementation:** Slot 4 now has a private source-free restore after slot 9 readback. It reuses the existing model/owner restore and ordered trade-value/sequence readback, preserving all source-bound checks and existing public contracts.
- **Boundary/evidence:** This is byte-to-byte value consistency only. `TRUSTED_FACTORY`/`COMPLETE` do not establish historical source trust or full trade-history completeness. The private candidate remains `RESTORING` and is destroyed after diagnostic readback; storage and publication remain unsupported.
- **Evidence/residual:** Production compile passed and independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Malformed input, empty-history execution, permit/thread misuse, partial restore, cleanup failure, and lock interleavings remain dynamically unverified; the untracked runtime file prevents baseline diff attribution.
- **Remaining:** Slot 7 LIMIT and slot 36 transaction-identity reconciliation, remaining owners, 36I/shared-cut reconciliation, trusted source proof, terminal continuation, durable Career storage, publication, and playable restart remain open.

## 2.228 E3B.36L-R bytes player LIMIT history restore (2026-12-01)

- **Implementation:** Slot 7 now has an isolated bytes restore after its required prior readbacks. A private value check links every LIMIT FILL to slot 4 by committed-trade producer sequence, symbol, quantity, and player side; the existing model/OrderBook/owner restore handles active-map consistency and full readback.
- **Boundary/evidence:** Source-bound permit checks and public signatures remain present in the current untracked runtime source, but baseline diff attribution is unavailable. Compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Empty/non-empty histories, FILL mismatch, permit misuse, partial restore, cleanup failure, and lock interleavings remain dynamically unverified.
- **Remaining:** Byte consistency does not establish historical source trust or global completeness. The slot-36 bytes diagnostic restore is now implemented; original source-object identity remains unproven. Other owners, full 36I/shared-cut reconciliation, terminal continuation, durable storage, publication, and playable restart remain open.

## 2.229 E3B.36L-R bytes slot-36 transaction-history restore (2026-12-02)

- **Implementation:** Slot 36 revision-2 transaction history restores after slot 7 readback from the same canonical revision-3 cut. The isolated target rebuilds the payload's alias partition, restores target-roster/logical-clock references, then reads back all transaction values, journal FIFO, attribution insertion order, and the existing slot-4 trade join.
- **Boundary:** Bytes alias groups are assertions for a private candidate and do not prove original source-object identity or trusted provenance. The empty AFTER_MARKET book requires an empty active-book group set. The candidate is destroyed; storage and playable continuation remain unsupported.
- **Evidence/residual:** Production compile passed before and after a performance correction; independent narrow review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. Repeated full-owner encoding on group lookups was removed and re-reviewed. No tests were added or run. Large-payload runtime, malformed bytes, permit misuse, partial failure, cleanup, and lock interleavings remain unverified. The untracked runtime file prevents full baseline diff attribution.
- **Remaining:** Other owners, full shared-cut/source proof, terminal continuation, E3C durability, formal Career storage, publication, and playable restart remain open.

## 2.230 E3B.36L-R bytes NPC decision-owner restore (2026-12-02)

- **Implementation:** The private canonical bytes route now restores fixed manifest slots 19 → 20 → 21 after slot-36 readback: Main Force, Market Maker, then Noise Trader. Each existing model restore/readback is gated by a private one-use child; slot 21 binds the exact slot-5 participant-account DTO. Slot 12 is decoded only to check the disabled Event/News policy values and is not restored or consumed.
- **Boundary:** The candidate remains quarantined and is destroyed after success or failure. This skips unrestored factory intermediates and does not establish source trust, complete continuation, terminal execution, storage, or playable restart. Slot 18 remains unrestored; Main Force order-age is therefore incomplete.
- **Evidence/residual:** Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run. Malformed input, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified. The runtime file is untracked, so full baseline-diff attribution is unavailable.
- **Remaining:** Slot 18 and other owners, shared-cut/source proof, terminal continuation, E3C durability, formal Career storage, publication, and playable restart remain open. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_NPC_DECISIONS_RESTORE.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-npc-decision-owners-slots-19-21).

## 2.231 E3B.36L-R bytes actor order-age restore (2026-12-02)

- **Implementation:** The private canonical bytes path restores slot 18 after successful slots 19 → 20 → 21 readbacks. It reuses the existing 17-tracker model restore and exact readback; the accepted order-ID-to-timestamp mapping remains unchanged. Main Force and 15 Retail trackers use the candidate model clock; Player uses `SYSTEM_UTC`.
- **Boundary:** The slot-18 `TRUSTED_FACTORY` value remains a DTO assertion; production continuity and history coverage remain `UNKNOWN_UNPROVEN` / `INCOMPLETE`. The private candidate is destroyed on every outcome. No offline-time or cross-process clock continuity is claimed.
- **Evidence/residual:** Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Order-ID reuse, malformed bytes, permit/thread misuse, cleanup, and lock interleavings remain dynamically unverified. Runtime is untracked, so full baseline-diff attribution is unavailable.
- **Remaining:** Other owners, shared-cut/source proof, terminal continuation, E3C durability, formal Career storage, publication, and playable restart remain open. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_ACTOR_ORDER_AGE_RESTORE.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-actor-order-age-owner-slot-18).

## 2.232 E3B.36L-R bytes Institutional Core and NamedAgent restore (2026-12-02)

- **Implementation:** The private bytes diagnostic restores manifest slots 22 → 23 after slot 18 and NPC decision slots 19 → 21. Slot 22 reads back all seven Institutional actors; slot 23 reads back Black Shark, Yongsheng, Kevin, and Lao Wang. Both bind the exact restored slot-5 participant-account DTO and reuse the existing model restore/readback seams.
- **Evidence/residual:** Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Slot 23 cadence refresh can reset Kevin cadence or tactical ownership; later callback-sensitive owners and slot 25 Goal-handoff compatibility remain open. Malformed inputs, permit/thread misuse, cleanup failures, and lock interleavings remain dynamically unverified; runtime source is untracked, so full baseline-diff attribution is unavailable.
- **Remaining:** The candidate is still discarded and cannot be published. Other owners, shared-cut/source proof, terminal continuation, E3C durability, formal storage, and playable restart remain open. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_INSTITUTIONAL_NAMED_AGENT_RESTORE.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-institutional-core-and-named-agent-runtime-owners-slots-22-23).

## 2.233 E3B.36L-R bytes Belief and Support restore (2026-12-02)

- **Implementation:** The private bytes diagnostic restores slots 24 → 25 → 26 after slots 22 → 23. Black Shark BELIEF_OFF preserves the decoded raw owner DTO through the existing model route. Lao Wang Belief fails closed before mutation unless its compatibility handoff matches slot 23 `goalAwarePath` and both are false. Lao Wang Support retains the existing RetailInvestor3/wrapper/legacy-strategy bindings.
- **Evidence/residual:** Production compile passed after a package-name correction; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests were added or run. Slot 25 can refresh cadence/tactical cooldown state before slot 35 and other later owners restore. Malformed input, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified; runtime source is untracked, so full baseline-diff attribution is unavailable.
- **Remaining:** The candidate is destroyed and not playable. Later owners, full shared-cut/source proof, terminal continuation, formal storage, publication, and playable restart remain open. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_BELIEF_SUPPORT_RESTORE.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-belief-and-support-owners-slots-24-26).

## 2.234 E3B.36L-R bytes Institutional Tactical and Kevin runtime restore (2026-12-02)

- **Implementation:** The private bytes diagnostic restores slots 27 → 29 → 28 → 30 from one canonical cut. Kevin strategy-mode callbacks run before cadence/support and RiskRecovery restore; each later owner restores its own captured state and exact readback. RiskRecovery retains the same shared policy instance.
- **Evidence/residual:** Production compile exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Static review found source-bound gates preserved, one-use children/readbacks ordered, candidate cleanup retained, and slot 31 excluded. Malformed input, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified; the runtime source is untracked, so full baseline-diff attribution is unavailable.
- **Remaining:** Slot 31 lifecycle P1, slot 35 and later owners, full shared-cut/source proof, formal storage, publication, and playable continuation remain open. The candidate is still private and destroyed. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_TACTICAL_KEVIN_RESTORE.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-institutional-tactical-and-kevin-runtime-owners-slots-27-29-28-30).

## 2.235 E3B.36L-R slot-31 lifecycle admission (2026-12-02)

- **Implementation:** The lifecycle conflict is resolved by retaining the active-root capture admission and extracting only shared owner/domain checks; detached restore now requires `RESTORING`, restore mutation admission, Career information restriction, and `isRestoreCandidate()`. The private canonical bytes candidate also restores/readbacks slot 31 after its required preceding owners.
- **Evidence/residual:** Production compile exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Dynamic lifecycle, malformed/mismatch, overflow, wrong-thread, cleanup failure, and lock interleavings remain unverified; the runtime/model files have pre-existing or untracked changes, so full baseline attribution is unavailable.
- **Boundary:** Source-bound permits, capture stamps, codec, envelope revision, manifest, locks, lazy-null/raw-state behavior, and candidate isolation are preserved by static review. Slot 35 and all-owner/source proof remain open; Career storage, publication, and playable continuation are not enabled.

## 2.236 E3B.36L-R slot-35 Retail BotStrategy bytes restore (2026-12-02)

- **Implementation:** The private bytes diagnostic now restores/readbacks slot 35 after `25 → 26 → 27 → 29 → 28 → 30 → 31`. Before candidate mutation it validates all fifteen paired strategy slots and rejects any config/activity raw value that the existing constructors would clamp, fallback, or otherwise normalize. Each delegate uses the existing raw-state coordinator readback.
- **Evidence/residual:** Final production compile exited 0. Independent review first found a P1 normalization path and P2 wording issue; both were fixed and re-review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Malformed bytes, wrong-thread, partial mutation, cleanup failure, lock interleavings, and RNG cross-binding remain dynamically unverified.
- **Boundary:** Source-bound permits, model signature, DTO/codec, envelope and gameplay remain unchanged. The envelope retains its existing validation of all fixed slots, but this diagnostic issues no restore authority or installation for slots 32–34. The candidate is private and destroyed; shared-cut/source proof, E3C durability, formal storage, publication, and playable continuation remain open. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_RETAIL_BOT_STRATEGY_RESTORE.md) and [ADR](adr-career-exact-continuation-e3b.md).

## 2.237 E3B.36L-R slots 34→33→32 retail configuration and player core bytes restore (2026-12-02)

- **Implementation:** The private canonical-bytes diagnostic now restores slots 34 RetailStrategyConfig → 33 PersonalAI → 32 RetailCore after TransactionHistory readback. Each owner has its own one-use child authority; exact model readback is required before issuing the next child or proceeding to MainForce/NPC. Existing source-bound permit paths and public model signatures are unchanged.
- **Evidence/residual:** `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Malformed payloads, wrong-thread/permit misuse, partial mutation, cleanup failure, lock interleavings, and RNG cross-owner binding remain unverified. Runtime and Phase files are untracked, limiting baseline diff attribution.
- **Boundary:** The diagnostic candidate is quarantined and destroyed. This closes only these three private owner restore slices. Same-cut/source proof, all-owner reconciliation and sealing, strict E3C durability, formal save/load, publication, and playable continuation remain open; Career storage stays `UNSUPPORTED`. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_RETAIL_PLAYER_CORE_RESTORE.md) and the [E3B ADR](adr-career-exact-continuation-e3b.md).

## 2.238 E3B.36L-R terminal capture ReentrantLock admission correction (2026-12-02)

- **Defect/fix:** `captureCareerTerminalSectionFromActiveRoot` checked `Thread.holdsLock(lifecycleLock)` even though `lifecycleLock` is a `ReentrantLock`; the trusted raw capture path therefore failed its terminal admission before evaluating OPEN or COLLAPSED. It now uses `lifecycleLock.isHeldByCurrentThread()` and retains `getHoldCount() == 1` plus the existing identity, model, generation, and latch checks.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent narrow review confirmed the actual `withRootOwnedSession` call path and returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Actual OPEN/COLLAPSED source round-trips, contradiction cases, cleanup failure, and lock/thread interleavings remain unverified.
- **Boundary:** This restores only the existing same-cut source capture admission; it does not install terminal latches into a detached target or enable Career save/load/publication. The target-generation outcome restore, AC4/AC6 closure, strict durability, and playable restart remain open.

## 2.239 E3B.36L-R detached terminal-state restore (2026-12-02)

- **Implementation:** The source-bound detached restore now installs the revision-3 OPEN/COLLAPSED terminal section after existing owner readbacks and `journalSharedCutGatePassed()`, before diagnostic sealing. A private one-use child binds the trusted Career lineage, exact source section/cut, isolated model/target, issuing thread, and source N→target N+1. OPEN records explicit false-latch readback. COLLAPSED checks the restored close summary, working orders/reservations, and pacing intent; it sets the account latch, model latch, then a target-generation outcome preserving all source fields and raw portfolio-value bits. The seal separately requires terminal readback.
- **Evidence/residual:** Final production `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. No tests were added or run. Actual OPEN/COLLAPSED round-trips, fault injection, wrong-thread/permit replay, and lock interleavings remain unverified.
- **Boundary:** This closes only the private/disposable terminal diagnostic restore slice. Existing AC4/AC6 gates remain mandatory and may fail closed. Career storage remains `UNSUPPORTED`; no save/load, candidate return, publication, scheduler, or playable continuation is enabled. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_TERMINAL_RESTORE.md) and [E3B ADR](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-detached-terminal-state-restore).

## 2.240 E3B.36L-R in-process diagnostic entry (2026-12-02)

- **Implementation:** `GameSessionRuntime.runCareerContinuationDiagnostic()` explicitly runs trusted Career capture → typed envelope round-trip → source-bound detached N→N+1 restore → existing owner/shared-cut/AC4/AC6/terminal/seal gates, then immediately closes the private candidate. Per-runtime CAS rejects overlap. Ordinary runtime failures map to a fixed safe exception; a fatal `Error` directly suppressed during cleanup is rethrown.
- **Evidence/residual:** `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. Static source review found no filesystem/network I/O, executor task submission, or scheduler start on the traced constructor/restore/close path. No tests were added or run, and the entry was not dynamically invoked; actual round-trip, failure cleanup, and concurrency remain unverified. Runtime and Phase source files are untracked, limiting baseline diff attribution.
- **Boundary:** This is an explicit engineering diagnostic only. It does not return or publish the target, alter active Career state, enable Career save/load, raise `CareerStorageCapability` from `UNSUPPORTED`, or complete parent source/shared-cut reconciliation. The target is discarded; playable continuation remains unavailable. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_AC4_AC6_DIAGNOSTIC_ROUNDTRIP.md) and [E3B ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-in-process-detached-continuation-diagnostic-entry).

## 2.241 E3C.3 isolated handle-bound replacement candidate (2026-12-02)

- **Implementation:** The scratch-only Windows byte candidate now attempts `SetFileInformationByHandle(FileRenameInfo)` while holding source and scratch-root handles. The root handle grants `FILE_TRAVERSE | FILE_READ_ATTRIBUTES` and shares read/write/delete. Every entered rename call is `COMMIT_UNKNOWN`; the candidate closes handles but never retries or disposes scratch objects after that boundary.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent review found and then closed a root-handle traverse/share P1; final review has no unresolved P0–P3. No tests or native harness were run. Actual Windows replacement, JNA ABI/layout, restart/power-loss behavior, and strict volume durability remain unverified.
- **Boundary:** This is an isolated scratch candidate only. It does not connect to the formal repository, service, slot, restore, or publication; no `COMMITTED` result is exposed and `CareerStorageCapability` remains `UNSUPPORTED`. Playable Career save/load/restart remains unavailable. See [Phase](../implementation/PHASE_3B_10_E3C_3_HANDLE_BOUND_REPLACEMENT_CANDIDATE.md).

## 2.242 E3B.36L-R bytes-only owner diagnostic entry (2026-12-02)

- **Implementation:** The sole in-process Career diagnostic now encodes only its just-captured trusted source frame and invokes the existing private bytes-decoded owner restore. Its isolated candidate must finish owner readback and close before the existing source-bound candidate is created. The temporary encoded array is cleared in `finally`.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run and the diagnostic was not invoked. Dynamic bytes restore/cleanup and actual heap usage remain unverified.
- **Boundary:** This does not add an entry accepting external bytes, expose a candidate, restore terminal state through the bytes-only child, or change the existing AC4/AC6, terminal, and seal gates. No formal save/load, publish, gameplay wiring, or capability upgrade; `CareerStorageCapability` remains `UNSUPPORTED`. Playable restart remains unavailable. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_DIAGNOSTIC_ENTRY.md).

## 2.243 E3B.36L-R bytes slot-17 daily close-summary restore (2026-12-02)

- **Implementation:** The private bytes diagnostic now decodes slot 17 from the same canonical cut after slot-36 transaction-history readback and before Retail Strategy Config. It reuses the identity/coverage validator, binary round-trip equality, N→N+1 rebase helper, and detached owner seam. The one-use bytes permit binds the source/target snapshots, candidate target, new owner, thread, Career identity, and generations; readback checks the owner's full snapshot and that the same owner instance is installed in the isolated aggregate.
- **Evidence/residual:** `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests or diagnostic invocation were run. Malformed bytes, permit misuse, partial mutation, and cleanup remain dynamically unverified; the untracked runtime file prevents baseline diff attribution.
- **Boundary:** The source-bound permit branch remains separate. This completes only one private bytes diagnostic owner; it does not prove source authenticity, all-owner completion, AC6, terminal bytes restore, storage, publication, or playable continuation. `CareerStorageCapability` remains `UNSUPPORTED`. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_DAILY_CLOSE_SUMMARY_RESTORE.md) and [E3B ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-diagnostic-daily-close-summary-owner-slot-17).

## 2.244 E3B.36L-R bytes slot-2 PlayerResearch restore (2026-12-02)

- **Implementation:** Slot 2 is restored after slot-17 readback through the existing detached notebook seam. The private bytes permit binds the decoded source DTO, candidate target, stable research sequence, CareerId, thread, and N→N+1 generation. Complete hypotheses/evidence/receipt/allocator state is read back; the notebook and sequence remain only in bytes-target quarantine, which is cleared on close. Slot 34 now requires successful slot-2 readback.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3 findings. No tests or diagnostic invocation were run. Malformed input, permit misuse, partial mutation, and cleanup remain dynamically unverified; the untracked runtime file prevents baseline diff attribution.
- **Boundary:** No lineage is created, no aggregate/model installation occurs, slot 3 has no access, and encoded `TRUSTED_FACTORY` is not treated as provenance. This does not complete source trust, AC6/all-owner, Career storage, publication, or playable continuation. `CareerStorageCapability` remains `UNSUPPORTED`. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_PLAYER_RESEARCH_RESTORE.md) and [E3B ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-bytes-playerresearch-owner-restore-slot-2).

## 2.245 E3B.36L-R bytes slot-3 public-intelligence restore (2026-12-02)

- **Implementation:** Slot 3 owner revision 8／codec schema 2 now captures raw `careerCommittedSourceState != null` at the synchronized snapshot cut. The source-bound path retains E3B.34-S trusted bootstrap/36I/archive derivation and requires it to match the captured bit. The bytes diagnostic rejects revision 7/schema 1 before candidate creation, then restores slot 3 only after slot-17 and slot-2 quarantine readback and slot-9 quote/depth projection/query readback. A separate one-use bytes bridge resolves same-cut source references and stores the journal only in private quarantine; full journal/subowner/presence/alias readback precedes success.
- **Evidence/residual:** `mvn -q -DskipTests compile` exited 0 before the final revision-constant and cleanup-order micro-edits. Independent narrow review inspected final source and returned `PASS_WITH_RESIDUAL`, no unresolved P0/P1 or actionable P2/P3. No tests or diagnostic invocation were run. Dynamic round-trip, malformed input, foreign-thread/permit misuse, partial mutation, and cleanup exception behavior remain unverified. Source is untracked, so baseline diff attribution is unavailable.
- **Boundary:** The encoded bit is an untrusted assertion and the journal is never installed into the aggregate/model or used for tick, commit, scheduler, publication, or continuation. Old revision-7/schema-1 bytes are not migrated. Career storage remains `UNSUPPORTED`; this does not prove source authenticity, AC6/all-owner, storage, publication, or playable continuation. See [Phase](../implementation/PHASE_3B_10_E3B_36L_R_BYTES_PUBLIC_INTELLIGENCE_RESTORE.md) and [ADR reopen addendum](adr-career-exact-continuation-e3b.md#reopen-addendum-e3b34-s-slot-3-presence-assertion-for-private-bytes-restore).

## 2.246 E3C.4 source-free Career candidate rehydrator (2026-12-02)

- **Implementation:** The bytes diagnostic coordinator now returns a private `DECODED_UNTRUSTED` candidate. Its structural ledger covers the fixed 37 owners and terminal section; slots 2/3 remain in private quarantine, slot 0 remains a detached projection, and slots 1/10/12 use their existing restore seams and readbacks. COLLAPSED terminal restore validates close-summary agreement and rejects source pacing with `running` or `resumeAfterCareerPause` set. The existing diagnostic immediately closes the completed candidate before continuing the separate source-bound path.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0 after the pacing guard correction. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. No tests or diagnostic invocation were run. Malformed bytes, cross-thread permit misuse, partial mutation, and cleanup exceptions remain dynamically unverified.
- **Boundary:** This is structural completeness only. It does not establish trusted provenance, source-bound AC4/AC6, Career storage, publication, active producer continuation, or playability. `CareerStorageCapability` remains `UNSUPPORTED`. See [Phase](../implementation/PHASE_3B_10_E3C_4_SOURCE_FREE_REHYDRATOR.md) and [E3C.4 ADR](adr-career-exact-continuation-e3b.md#addendum-e3c4-source-free-career-candidate-rehydrator).

## 2.247 E3C.5 trusted capture-to-byte seal (2026-12-02)

- **Implementation:** The trusted diagnostic now captures a single active-root cut, creates its canonical 37-slot envelope, and encodes that source once. A private one-use seal owns the exact bytes and binds them to the source root, Career generation, capture stamps, manifest/schema revisions, terminal revision, issuing thread and nonce. The bytes-only and following source-bound round-trip use the same sealed content; consume/close revokes the seal and clears the owned bytes.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. No tests or diagnostic invocation were run; round-trip, concurrent access and failure cleanup remain dynamically unverified.
- **Boundary:** Coverage is still `UNKNOWN_UNPROVEN`, so the seal is only `ORIGIN_BOUND_BUT_INCOMPLETE`. It does not establish all-owner completeness, same-bytes AC4/AC6, durable commit/recovery, publication or playable continuation. `CareerStorageCapability` remains `UNSUPPORTED`. See [Phase](../implementation/PHASE_3B_10_E3C_5_TRUSTED_CAPTURE_BYTE_SEAL.md) and [E3C.5 ADR](adr-career-exact-continuation-e3b.md#addendum-e3c5-trusted-capture-and-byte-seal).

## 2.248 E3C.6 same-bytes required-link reconciliation (2026-12-02)

- **Implementation:** The private diagnostic now binds the E3C.5 receipt, trusted capture and decoded candidate to one byte cut. It reconciles the bytes-side owner readback markers plus comparable PlayerResearch, LIMIT/trade, quarantined journal preview, 36I/36J.1/36J.2, L1, Kevin and Retail links before issuing the one-use result `SAME_BYTES_REQUIRED_LINKS_RECONCILED_BUT_INCOMPLETE`. Slot-3 committed-source presence is derived from trusted source evidence and matched to both encoded state and journal preview. Root ACTIVE state and the captured day/phase/tick are checked outside the journal monitor callback.
- **Evidence/residual:** Production compile exited 0; independent narrow re-review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. No tests or diagnostic were run. The 29 values are bytes-side raw owner readback markers, not complete source-bound AC4: root pacing, trusted lineage and aggregate-dependent PlayerResearch checks remain pending. Dynamic success, concurrency interleavings, failure cleanup and performance remain unverified. `GameSessionRuntime.java` is untracked in the worktree, so no pre-change Git diff is available.
- **Boundary:** Candidate remains `DECODED_UNTRUSTED`, coverage `UNKNOWN_UNPROVEN`, seal `ORIGIN_BOUND_BUT_INCOMPLETE`, and Career storage `UNSUPPORTED`. No I/O, publish, producer admission, tick/RNG, News or UI. Career save/load and playable restart remain disabled. See [Phase](../implementation/PHASE_3B_10_E3C_6_BYTES_REQUIRED_LINK_RECONCILIATION.md) and [E3C.6 ADR](adr-career-exact-continuation-e3b.md#addendum-e3c6-same-bytes-required-link-reconciliation).

## 2.249 E3C.7 bytes pacing／PlayerResearch staging (2026-12-02)

- **Status:** `DONE_WITH_RESIDUAL_RISK`.
- **Implementation:** In the same E3C.6 sealed-byte `VALIDATING` candidate, slot 16 now stages the source capture's `running` and `resumeAfterCareerPause` values against the decoded candidate cut. Slot 2 compares the immutable PlayerResearch snapshot retained by the original raw capture cut against the decoded slot's capture identity, stable sequence, notebook revision and allocator values, then checks the quarantined sequence/notebook generation and revision.
- **Evidence/residual:** `mvn -q -DskipTests compile` exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests or diagnostic were run. Dynamic positive/negative path, failure cleanup, lock interleavings and performance remain unverified; `GameSessionRuntime.java` is untracked, so baseline diff attribution is unavailable.
- **Boundary:** The source sequence is never re-read from mutable active lineage after receipt validation. The candidate remains `DECODED_UNTRUSTED`; lineage/aggregate are not installed and quarantine is not released. Coverage remains `UNKNOWN_UNPROVEN`, seal `ORIGIN_BOUND_BUT_INCOMPLETE`, and `CareerStorageCapability=UNSUPPORTED`. No save/load, publish, scheduler, producer, tick/RNG, News, UI or playable restart is enabled. See [Phase](../implementation/PHASE_3B_10_E3C_7_BYTES_PACING_RESEARCH_STAGING.md) and the reused [E3C.6 ADR](adr-career-exact-continuation-e3b.md#addendum-e3c6-same-bytes-required-link-reconciliation).

## 2.250 E3C.8 single-target same-bytes source-bound candidate (2026-12-02)

- **Status:** `DONE_WITH_RESIDUAL_RISK`.
- **Implementation:** The controlled diagnostic now uses one `CareerRestoreTarget` for the E3C.5 sealed bytes. Its one-use receipt binds the original source/cut, exact bytes, detached candidate and issuing thread before restore permit issuance. Raw slot 2 PlayerResearch, slot 16 pacing, slot 3 public-intelligence values and derived committed-source presence, archive/link data, activity history and quote/depth/query inputs are captured before decoded installation and compared as values. The same target retains the existing restore scopes, actual owner readbacks, aggregate, AC6 shared-cut, terminal/latch and diagnostic seal. The public failure boundary now emits fixed safe exceptions; the narrow E3B fatal rule was reopened so fatal categories are preserved without exposing original Throwable details.
- **Evidence/residual:** Final production `mvn -q -DskipTests compile` exited 0. Independent narrow re-review returned `PASS_WITH_RESIDUAL`, no unresolved P0/P1. No tests or diagnostic invocation were run. Dynamic positive path, malformed bytes, permit misuse/replay, partial cleanup, lock interleavings and safe-wrapper allocation failure remain unverified. `GameSessionRuntime.java` is untracked in this worktree, so baseline diff attribution is unavailable.
- **Boundary:** Static implementation and review do not prove the diagnostic ran successfully. Global source coverage remains `UNKNOWN_UNPROVEN`, seal `ORIGIN_BOUND_BUT_INCOMPLETE`, and `CareerStorageCapability=UNSUPPORTED`. No Career save/load, publication, producer admission or playable restart. See [Phase](../implementation/PHASE_3B_10_E3C_8_SINGLE_TARGET_SAME_BYTES_SOURCE_BOUND_CANDIDATE.md), [E3C.8 ADR](adr-career-exact-continuation-e3b.md#reopen-addendum-e3c8-single-target-same-bytes-source-bound-candidate) and [diagnostic failure-boundary addendum](adr-career-exact-continuation-e3b.md#reopen-addendum-career-diagnostic-public-failure-boundary).

## 2.251 E3C.9 bootstrap public-activity baseline guard (2026-12-02)

- **Implementation:** Trusted Career public-activity owner installation now requires bootstrap completion, a stopped scheduler, tick zero, a pristine OrderBook journal, an empty working book/price-level set, and an initial order-sequence high-water. The journal baseline sequence is retained in private bootstrap evidence and compared against the captured activity and quote/depth owners; a recorded/dropped journal prefix or existing book/sequence state rejects installation. Source tracing also confirms that OrderBook/account mutation APIs require the model lifecycle/admission boundary and typed engine→account capture, while Career live model/actor aliases are blocked and root research owners remain private.
- **Evidence/residual:** Production `mvn -q -DskipTests compile` exited 0. No tests, continuation diagnostic, or independent review were performed. This does not close the remaining per-owner actor/root writer inventory, every failure/drop/retention path, or the dynamic same-bytes success/failure gates; no claim is made that every relevant bootstrap mutation uses the activity journal.
- **Boundary:** E3C.9 remains `IN_PROGRESS_WITH_GATES`; source coverage stays `UNKNOWN_UNPROVEN`, the seal stays `ORIGIN_BOUND_BUT_INCOMPLETE`, and `CareerStorageCapability` stays `UNSUPPORTED`. No save/load, publication, producer admission or playable restart is enabled. See [E3C.9 Phase](../implementation/PHASE_3B_10_E3C_9_SOURCE_ALL_OWNER_CONSISTENT_CUT.md) and [ADR addendum](adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-source-all-owner-consistent-cut).

## 2.252 E3C.9 activity and quote/depth continuation retention (2026-12-02)

- **Gap:** The bounded 256-entry `PublicMarketActivityJournal` is not the continuation source. Slot 8 `CareerOrderBookPublicActivityHistoryOwner` appends the complete post-install raw prefix to an unbounded `ArrayList` without eviction; capacity to retain the adopted 30 trading days has not been measured or proven. Slot 8 activity events are not eligible for the quote/depth summary rule. Slot 9 `CareerOrderBookQuoteDepthHistoryOwner` likewise retains its raw baseline and appended quote/depth records without a live-owner capacity bound. The new [E3B.36J.2R slot-9 retention phase](../implementation/PHASE_3B_10_E3B_36J_2R_CAREER_QUOTE_DEPTH_RETENTION.md) implements a detached raw/summary representation and stable-sequence lookups; production compile and independent review/re-review passed with no P0–P3. Review found and the implementation fixed four receipt-coverage lookups that still treated source sequences as list indices. Dynamic same-bytes/capacity evidence remains pending. Summary link metadata still grows O(n), and the active owner remains unbounded.
- **Constraint:** Do not evict or summarize rows merely to satisfy the 128 MiB whole-save limit. The adopted ADR allows summary only for rows positively proven unreferenced, unused by every actor decision path, and semantically redundant; missing provenance keeps raw rows. No per-owner eviction budget is authorized.
- **Impact/status:** Long-lived Career history can grow without a source-owner bound and may exceed the whole-save limit once storage is enabled. Slot 8's source crosswalk now covers its OrderBook reservation/commit/failure/capture path and joins to the bounded journal, G-06 evidence, and slot-9 activity links. Capacity for the adopted 30-day window remains unproven; complete retention reconciliation, remaining all-owner writers, independent review, and dynamic same-bytes validation still gate source coverage. Slot 9 compaction is capture-time only and does not bound the live heap. `CareerStorageCapability` remains `UNSUPPORTED`; runtime history is not silently truncated.

## 2.253 E3C.9 actor order-age tracking after failed cancellation (2026-12-02)

- **Gap/fix:** MainForce and Retail order cleanup previously removed the tracked creation time even when `OrderBook.cancelOrder` returned `false`. For Career only, age state is now removed/logged only after confirmed cancellation. A false result can also mean the order is already gone; the next tracker reconciliation removes that stale entry. Legacy/Sandbox retain their prior cleanup and logging behavior.
- **Evidence:** `OrderAgeTracker.track` is called only by accepted tracked-limit-order routes in MainForce and Retail. `maintainBotOrders` already removes age only after successful cancellation, and periodic maintenance retains IDs still present in the book. The Career slot-18 snapshot copies its fixed 17-actor roster under the model lifecycle boundary.
- **Residual/status:** The source fix preserves order/book outcomes and limits the age-tracker behavior change to Career. `mvn -q -DskipTests compile` passed. Slot 18 and the full 37-slot source coverage remain `UNKNOWN_UNPROVEN` until every capture route, failure path and owner boundary is crosswalked. No tests were run.

## 2.254 E3C.9 transaction-history producer high-water (2026-12-02)

- **Gap closed in this slice:** Slot 36 previously captured only the last 1,000 transaction and attribution rows, with no evidence that older entries had not been evicted. `TransactionJournal` and `TransactionAttributionIndex` now capture append/record counts, eviction counts, and fresh-baseline provenance atomically with their retained rows. The private transaction-order sidecar binds that evidence to the same model/OrderBook cut and marks the source complete only when both owners still contain every post-bootstrap entry and transaction IDs align exactly. A restored owner, eviction, duplicate/blank ID, or count mismatch fails closed.
- **Scope:** No owner DTO, binary schema, repository API, or Legacy/Sandbox gameplay behavior changed. The new proof is private diagnostic source evidence and does not authorize save/load or publication.
- **Evidence:** `mvn -q -DskipTests compile` passed. Independent Terra Max narrow review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. No tests or continuation diagnostic were run.
- **Residual/status:** The fixed 1,000-entry limit means source capture fails closed after any eviction, even when evicted rows might predate the adopted 30-day detail window; capacity for dense 30-day trading remains unproven. Source completeness remains `UNKNOWN_UNPROVEN` globally until remaining owners/writers, same-bytes success/failure gates, and shared-cut acceptance pass. Career storage remains `UNSUPPORTED`.

## 2.255 E3C.9 all-owner writer crosswalk update (2026-12-02)

- **Source evidence:** The E3C.9 Phase now records the active writer/capture families for OrderBook slots 4–7/13/18, model slots 10–16, and actor snapshots 19–35. Confirmed content joins include participant-account frozen assets ↔ active orders, player LIMIT fill ↔ committed-trade producer sequence, G-06 consumed events ↔ public-activity source events, and Kevin misread ↔ the prior inference frame. This closes source inventory work only; the DTOs and global source coverage are not marked complete.
- **Open constraints:** G-06 retains every consumed-frame receipt from observation sequence 1 in an append-only list, including empty observations. ADR E3B §8-R requires this complete raw prefix because empty observations advance attention decay and slot 8 cannot reconstruct them; the 30-day quote/depth rule does not authorize pruning G-06. The codec rejects over 1,048,576 receipts under its decoded-size budget, but the runtime list has no rolling bound; this is not proof of runtime or 30-day capacity. Any receipt bound requires a formal retention/exact-continuation ADR reopen. Slot 4/7 and other raw owner histories also lack lifetime capacity evidence. `AccountMutationResult` remains unchanged; Career trade-to-account linkage is supplied by the slot-5 sidecar (`auditSequence → transactionJournalSequence + side`) and is now checked against slot 36 in [Gap 2.270](#2270-e3c9-slot-4-5-36-settlement-crosswalk-2026-12-03). Actor DTOs still report `UNKNOWN_UNPROVEN` / `INCOMPLETE`; per-field failure/retention and global same-cut/source-completeness reconciliation remain open.
- **Evidence/residual:** This was a source crosswalk only. No runtime/schema code changed; no tests, build, or dynamic same-bytes diagnostic were run. No safe minimal runtime repair was identified without changing a data contract or adopted retention semantics.
- **Boundary:** E3C.9 remains `IN_PROGRESS_WITH_GATES`; source coverage remains `UNKNOWN_UNPROVEN`, the candidate seal remains `ORIGIN_BOUND_BUT_INCOMPLETE`, and `CareerStorageCapability` remains `UNSUPPORTED`. No Career save/load or playable restart is enabled.

## 2.256 E3C.9 participant-account audit prefix evidence (2026-12-02)

- **Implementation:** The private origin-bound diagnostic sidecar now checks all 37 accounts from the existing shared account/book/trade cut. Each ledger must retain its complete audit prefix from sequence 1, or the valid empty sequence-0 baseline, with retained-row count equal to the actual high-water. Truncated or inconsistent history cannot satisfy the final same-bytes source gate; decoded slot-5 account values must match the captured values exactly.
- **Scope/evidence:** No owner DTO, binary schema, repository API, or live gameplay behavior changed. `mvn -q -DskipTests compile` passed; a narrow independent review found no P0–P3 findings. No tests or continuation diagnostic were run.
- **Residual/status:** The bounded 1,000-row audit still fails closed after eviction and does not establish 30-day capacity. No trade-sequence key was added to `AccountMutationResult`; no trade↔audit row join is inferred. This closes only the participant-account audit-prefix check. E3C.9 global source coverage remains `UNKNOWN_UNPROVEN`, its same-bytes positive/negative gates remain open, and `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.257 E3C.9 committed player-trade same-bytes source binding (2026-12-02)

- **Implementation:** Private origin-bound evidence now requires the slot-4 committed player-trade owner to have trusted origin, complete owner coverage, the candidate capture stamp, and a contiguous producer prefix; decoded slot-4 values are compared with the captured owner before final same-bytes evidence can pass.
- **Scope/evidence:** No owner DTO, binary schema, account audit contract, or live gameplay behavior changed. `mvn -q -DskipTests compile` passed; combined slot-4/5 independent review found no P0–P3 findings. No tests or continuation diagnostic were run.
- **Residual/status:** This does not establish committed-trade capacity for 30 days or the encoded-size ceiling, nor does it create a trade↔account-audit association. E3C.9 all-owner coverage and dynamic success/failure gates remain open; Career storage remains `UNSUPPORTED`.

## 2.258 E3C.9 four-owner decoded-value binding (2026-12-02)

- **Implementation:** The private source evidence now compares decoded slot-6 active OrderBook values and slot-7 player LIMIT events/active mappings with the same trusted four-owner cut. It includes FIFO queues, allocator high-water, capture stamps, existing cancellation/fill event ordering, and active LIMIT metadata. Existing frozen-reservation and LIMIT-fill→committed-trade validations continue to supply the cross-owner checks.
- **Scope/evidence:** Value binding only; it does not infer that the slot-7 event history has full lifetime retention. Valid event-sequence gaps remain allowed. No DTO/schema or gameplay behavior changed. `mvn -q -DskipTests compile` passed; combined slot-4–7 review found no P0–P3 findings. No tests or continuation diagnostic were run.
- **Residual/status:** Slot-4 capacity and slot-7 retention/failure high-water remain open. This does not close the all-owner cut or global same-bytes success/failure gates; Career storage remains `UNSUPPORTED`.

## 2.259 E3C.9 bounded activity and actor order-age decoded-value binding (2026-12-02)

- **Implementation:** The private origin-bound sidecar captures slot 13 from the trusted raw owner cut, validates its existing capture-stamp and slot-8/9/quote relationships, then requires the decoded slot-13 codec encoding to equal the captured encoding. It also binds slot 18's trusted capture identity, fixed 17-slot roster, clock bindings, and timestamp maps to decoded values.
- **Scope/evidence:** The bounded 256-event journal, eviction markers, actor order-age behavior, owner DTOs, and codecs are unchanged. These are exact same-cut decoded-value bindings only; slot 13 lifetime event coverage and slot 18 event-history coverage are not claimed. Production `mvn -q -DskipTests compile` passed; independent narrow review found no P0–P3. No tests or continuation diagnostic were run.
- **Residual/status:** Slot 13 remains bounded and is not a substitute for slot-8 continuation history. Slot 18 still reports `UNKNOWN_UNPROVEN` / `INCOMPLETE` for history continuity. E3C.9 global source coverage and dynamic same-bytes success/failure gates remain open; `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.260 E3C.9 G-06 decoded-value source binding (2026-12-02)

- **Implementation:** The origin-bound source sidecar now retains the trusted slot-10 G-06 snapshot before decoded-owner installation. Capture requires the same Career cut and validates the snapshot's exact slot-8 activity links; the final same-bytes gate compares the original and decoded snapshots through the canonical G-06 codec encoding.
- **Scope/evidence:** This binds existing evidence only. The full consumed-observation prefix, empty-observation receipts, retention semantics, `UNKNOWN` history label, owner DTO, and gameplay behavior are unchanged. Production `mvn -q -DskipTests compile` passed; independent Terra Max review found no P0–P3. No tests or continuation diagnostic were run.
- **Residual/status:** G-06 receipts remain append-only with no lifetime capacity bound; no pruning is authorized by this change. E3C.9 all-owner completeness and dynamic same-bytes gates remain open; `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.261 E3C.9 additional owner slots 11–35 decoded-value source binding (2026-12-02)

- **Implementation:** The pre-decode origin-bound source sidecar now retains all typed additional-owner snapshots for slots 11–35 and compares each canonical encoding with its matching decoded slot at the final same-bytes gate. Slot 17 is also checked against the captured identity/day owner; slots 13 and 18 retain their specialized source-link/roster checks.
- **Scope/evidence:** This binds existing values only; DTOs, codecs, lifecycle, retention, coverage labels, and gameplay behavior are unchanged. Production `mvn -q -DskipTests compile` passed for the expanded 11–35 range; independent re-review is in progress. No tests or continuation diagnostic were run.
- **Residual/status:** This does not close per-owner writer/failure/retention coverage, analytics/quote/trade joins, lifecycle transition completeness, or the other all-owner gates. E3C.9 remains `IN_PROGRESS_WITH_GATES`; Career storage remains `UNSUPPORTED`.

## 2.262 E3C.9 player inference decoded-value source binding (2026-12-02)

- **Implementation:** The pre-decode origin-bound sidecar now retains the trusted slot-1 player-inference snapshot from the root's seven-owner capture cut, checks its Career/generation/day/phase/tick/symbol identity against the candidate stamp, then compares its exact codec values with decoded slot 1 at the final same-bytes gate.
- **Scope/evidence:** This binds an existing snapshot only. The inference replay proof, rolling retention semantics, `UNKNOWN_UNPROVEN`／`INCOMPLETE` labels, DTO/schema, and gameplay behavior are unchanged. Production `mvn -q -DskipTests compile` passed; combined independent re-review of slots 1 and 11–35 returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests or continuation diagnostic were run.
- **Residual/status:** Slot 1's post-pass replay algorithm is already implemented; its broader source closure and capacity boundary, slot 0 capacity, slot 2 exceptional failure paths beyond the new validation/checked-overflow ordering, remaining owner gates, and global dynamic same-bytes acceptance remain open. E3C.9 stays `IN_PROGRESS_WITH_GATES`; Career storage remains `UNSUPPORTED`.

## 2.263 E3C.9 player research mutation ordering (2026-12-02)

- **Implementation:** PlayerResearchNotebook now checks revision and order-evidence identity high-water increments before mutating state. Evidence removal locates the target before revision checks and removes one row. Career hypothesis stable-ID advancement is committed only after the bounded notebook map insertion succeeds; the map reserves capacity above the 64-hypothesis limit to avoid a resize after insertion.
- **Scope/evidence:** This narrows slot-2 mutation-failure uncertainty for validation and checked-overflow paths. No DTO/schema, source receipt, coverage label, lifecycle, or gameplay behavior changed. Production `mvn -q -DskipTests compile` passed after the final edit; narrow independent review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests or continuation diagnostic were run.
- **Residual/status:** Fatal JVM failures, full receipt/source replay, slot joins, remaining owner gates, and global dynamic same-bytes acceptance remain open. E3C.9 stays `IN_PROGRESS_WITH_GATES`; Career storage remains `UNSUPPORTED`.

## 2.264 E3C.9 slot-0 comparison memory peak (2026-12-02)

- **Implementation:** `CareerPublicIntelligenceTickInputHistoryBinaryCodec.hasSameEncoding` now keeps one complete encoded payload and streams the other snapshot through an exact byte comparator. The existing whole-payload encoded and decoded budgets remain active for both snapshots.
- **Scope/evidence:** This reduces temporary comparison allocation only. It does not change slot-0 source rows, append-only retention, decoded gameplay state, codec schema, or storage behavior. Production `mvn -q -DskipTests compile` passed; narrow independent review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests or continuation diagnostic were run.
- **Residual/status:** 30-day encoded/decoded workload capacity, unbounded active-owner heap growth, all-owner source closure, and dynamic same-bytes acceptance remain open. E3C.9 stays `IN_PROGRESS_WITH_GATES`; Career storage remains `UNSUPPORTED`.

## 2.265 E3C.9 slot-5 Career audit archive (2026-12-02)

- **Implementation:** Career `AccountLedger` now reserves archive list capacity and audit sequence before Career mutation writes. On a tail eviction it preserves the evicted immutable `AccountMutationResult` in a separate Career-only archive. Slot-5 owner revision/schema 2 carries archive plus tail; restore installs both separately and capture validates the combined sequence/state chain. Self-trades retain their two original rows and are validated as a net pair across the archive/tail boundary. The final same-bytes source evidence counts both archive and tail rows.
- **Scope/evidence:** The existing 1,000-row active tail and Legacy/Sandbox settlement audit values are preserved; generic restore skips the Career-only chain rule. Whole-envelope encoded/decoded limits remain 128 MiB/256 MiB; the slot-5 codec accepts payloads up to the existing whole-envelope encoded ceiling. The current decoder rejects older slot-5 payloads; no supported Career saves exist. Production compile passed and independent Terra Max re-review returned `PASS_WITH_RESIDUAL` with no P0–P3. No tests or continuation diagnostic were run. The focused Phase file diff check passed; a wider tracked diff check still reports an existing unrelated trailing-whitespace line at `StockMarketModel.java:4726`, left untouched.
- **Residual/status:** Slot-36 transaction/attribution eviction and exact slot-4 crosswalk remain open; slot-5 archive grows without pruning and 30-day capacity is unproven. E3C.9 all-owner coverage, dynamic same-bytes success/failure gates, durability, repository I/O, and Career save/load remain open. `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.266 E3C.9 slot-36 batch ordering and live alias separation (2026-12-03)

- **Architecture reopen:** The slot-36 addendum now separates reserved/settled/published sequence watermarks, freezes a full publication batch before actor callbacks, and separates immutable transaction facts (A) from current retained-tail runtime values and Order identity groups (B). Slot-4 exact crosswalk remains sequence + transaction ID + facts. Career storage stays `UNSUPPORTED`; Legacy/Sandbox, the 1,000-row tail, and 128/256 MiB envelope limits stay unchanged.
- **Implementation:** Slot 36 now separates reserved/settled/published high-waters; preflights batch and archive capacity; freezes immutable facts (A) before callbacks for regular and FOK fills; stores revision-3/schema-3 A/B values in a revision-4 typed payload; and restores the retained runtime transaction/order alias groups from B while slot 4 crosswalks against A. Multi-fill reservation rollback and sticky failure latching cover slot-36 journal, attribution and affected slot 4. Career storage remains `UNSUPPORTED`.
- **Evidence:** Final `mvn -q -DskipTests compile` exited 0. Independent Terra Max re-review returned `PASS_WITH_RESIDUAL`, no unresolved P0/P1. The review found the missing FOK A capture; it was fixed to snapshot after each book fill and before the next fill, then recompiled and re-reviewed. No tests or continuation diagnostic were run.
- **Status:** This slot-36/slot-4 child Phase is `DONE_WITH_RESIDUAL_RISK`. E3C.9 overall remains `IN_PROGRESS_WITH_GATES`; Career save/load remains disabled.
- **Residual limits:** FOK multi-fill, mutable Order alias restore, failure injection, and same-bytes continuation are dynamically unverified. Other E3C.9 owner coverage, same-bytes dynamic acceptance, 30-day encoded/decoded capacity proof, Windows durability, repository I/O, `COMMIT_UNKNOWN`, atomic publication and Career persistence remain open or out of scope.

## 2.267 E3C.9 slot-7 safe-release high-water evidence (2026-12-03)

- **Implementation:** The trusted Career player LIMIT owner counts safely released event and intent reservations separately. Capture reconciles those counts against event and intent high-waters, checks event ordering/uniqueness, and rejects pending or incomplete state. Sequence/pending arithmetic and event capacity are preflighted before high-water mutation. Slot-7 continuation wrapper revision 3 and binary/envelope codec revision 2 carry both counters; detached restore/readback and same-bytes binding compare them. FOK, ordinary fill and cancellation cleanup now process slot-4/slot-7 reservation markers independently and reach the sticky freeze on cleanup failure; wrapper preparation cleanup leaves admission open until the caller has resolved slot 4.
- **Evidence:** `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL` for AC7–12 with no unresolved P0/P1. No tests, fault injection or continuation diagnostic were run.
- **Residual/status:** This child Phase is `DONE_WITH_RESIDUAL_RISK`; release interleavings, malformed bytes and dynamic same-bytes behavior remain unverified. No capacity or 30-day retention proof was added. Overall E3C.9 remains `IN_PROGRESS_WITH_GATES`, and `CareerStorageCapability` remains `UNSUPPORTED`. No Career save/load or playable restart is enabled.

## 2.268 E3C.9 slot-0 structured receipt/sample compaction (2026-12-03)

- **Decision/implementation:** Replaced repeated immutable depth-source cores and exact-equal depth samples with versioned shared tables and per-fact ordered references. Fact-specific input keys/pass stamps, UNKNOWN rows, duplicates/order/sample positions, tick-zero prefix and slot-9 raw pins remain explicit. Trusted restore rebinds each unique source core once; the public slot-0 bridge enforces canonical original-byte readback; K7–K11 consume prior links incrementally. Snapshot/schema/typed codec revisions advance 9→10, 1→2 and 1→2. No trimming, generic compression wrapper, or checkpoint redesign was introduced.
- **Budget boundary:** Slot 0 has its own 128 MiB encoded cap and 256 MiB compact-retained accounting budget. Separately, the outer typed-envelope 256 MiB `decodedPayloadBudget` sums encoded owner payload bytes plus manifest string/fixed overhead; it is not a whole-owner decoded-object or JVM heap bound. Neither budget proves 30-day capacity.
- **Evidence/status:** `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1/P2. The child Phase is `DONE_WITH_RESIDUAL_RISK`. No tests, fault injection or continuation diagnostics were run.
- **Residual:** All-owner capacity, runtime heap, dynamic same-bytes continuation, Windows durability, repository I/O, atomic publication and Career save/load remain open. `CareerStorageCapability` remains `UNSUPPORTED`; no playable restart or persistence claim is enabled.

## 2.269 E3C.9 Career settlement-to-account audit link (2026-12-03)

- **Decision/Phase:** Adopted a Career-only per-ledger sidecar keyed by audit sequence and linked to the pre-reserved transaction-journal sequence plus BUY/SELL side. It is implemented under [Phase E3C.9-SETTLEMENT-LINK](../implementation/PHASE_3B_10_E3C_9_SETTLEMENT_LINK.md); slot-5 snapshot/schema/typed codec advance 2→3. Public `AccountMutationResult`, Legacy/Sandbox settlement, slot-4/36 wire, and Career storage behavior remain unchanged.
- **Boundary:** The sidecar records an exact per-row relation only. Slots 4/5/36 are still captured separately; equal tick/stamp does not establish one cut. A follow-on common-cut Phase must verify publication admission/drain and shared capture before source completeness can advance.
- **Status/evidence:** Child Phase `E3C.9-SETTLEMENT-LINK` is `DONE_WITH_RESIDUAL_RISK`. The final focused run passed 14/14, including a real root Career tick with a Noise Trader market SELL and the matching BUY/SELL links; Terra Max review/re-review found no unresolved P0/P1. The internal quote-history projection now uses a lock-held price/volume snapshot and avoids receipt-query re-entry. The participant snapshot/binary codec are under `model/`; typed codec registry/envelope remain under `persistence/career/`.
- **Residual:** FOK multi-fill link pairing, injected failure, broad lock interleavings, Legacy/Sandbox dynamic parity, and full runtime detached restore/readback were not dynamically exercised. This per-row relation does not prove slot 4/5/36 share a cut. No Career save/load, global source-complete, 30-day capacity, or durable continuation claim is enabled; `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.270 E3C.9 slot-4/5/36 settlement crosswalk (2026-12-03)

- **Implementation:** The trusted raw continuation candidate retains the slot-4 player-trade/journal join and adds slot-5 account-link to slot-36 journal reconciliation by reserved journal sequence. It verifies BUY/SELL side and account/participant identity; each journal row must have one link for each side, including two valid sides for same-account self-trade.
- **Gate/evidence:** Missing, duplicate, orphaned or mismatched references produce `UNKNOWN`; the source-bound same-bytes gate requires `EXACT`. The targeted real Career root-tick test passed 1/1 and independent Terra Max review found no unresolved P0/P1.
- **Residual:** Negative malformed-link cases and archive behavior beyond 1,000 transactions were not dynamically exercised. This does not complete remaining E3C.9 owners, global source coverage, 30-day capacity, dynamic same-bytes continuation, Windows durability, repository I/O, or Career save/load. `CareerStorageCapability` remains `UNSUPPORTED`.

## 2.271 E3C.9 slot-29 Kevin strategy-mode source link (2026-12-03)

- **Implementation:** The raw continuation source gate now requires exactly one trusted slot-29 mode snapshot and one named-agent runtime snapshot at the candidate capture stamp. It checks model/coordinator mode, migration flag, and Kevin's captured goal-aware path agree before the same-bytes source link can pass.
- **Boundary:** This is finite same-cut configuration evidence; it adds no event sequence and does not change owner DTO `UNKNOWN_UNPROVEN` / `INCOMPLETE` semantics. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed; independent review returned `PASS_WITH_RESIDUAL` with no P0/P1.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run for this slice.

- **Failure-path crosswalk (2026-12-04):** E0-8's transient Kevin mode switch runs before the expected Career OrderBook query consumers. A thrown setter may be caught by the model tick's broad handler, but the root wrapper still attempts to complete the query pass; missing consumers make completion fail, freeze query admission, mark input history in-doubt, and invoke the root failure handler to drain account aliases and stop the scheduler. Successful transient changes restore in root `finally`. This establishes fail-closed tick handling, not rollback of a partially mutated in-memory mode or complete mode-event history. No runtime behavior/DTO changed; no tests or continuation diagnostic were run.

## 2.272 E3C.9 slot-34 Retail strategy config source link (2026-12-03)

- **Implementation:** The raw candidate source gate now requires exactly one trusted `CAREER_RETAIL_CONFIG` snapshot whose capture identity matches the candidate stamp and the existing AFTER_MARKET/1,200-tick boundary.
- **Boundary:** This closes only a finite same-cut configuration link. The owner remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; no sequence or complete history is claimed. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused negative test or same-bytes continuation diagnostic was run.

## 2.273 E3C.9 slot-30 Kevin risk-recovery source link (2026-12-03)

- **Implementation:** The raw candidate source gate requires exactly one trusted Kevin risk-recovery owner snapshot with capture identity matching the candidate stamp, stable owner identity, and fixed actor/participant binding.
- **Boundary:** This links only the bounded current policy state. It does not add an event high-water or prove full evaluation history; the owner remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.274 E3C.9 slot-31 Kevin named-actor misread source link (2026-12-03)

- **Implementation:** The raw source gate now requires one trusted slot-31 owner snapshot matching the exact AFTER_MARKET/1,200-tick candidate stamp and a valid initialized or not-yet-initialized runtime-state shape.
- **Boundary:** This links the captured current state only; slot-1 inference/source relation remains a separate join and the DTO remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.275 E3C.9 slot-33 player PersonalAI source link (2026-12-03)

- **Implementation:** The raw source gate requires exactly one trusted slot-33 PersonalAI owner snapshot matching the AFTER_MARKET/1,200-tick candidate stamp, fixed `PLAYER:1` / `ACCOUNT:PLAYER:1` identity, and a present specialized-state payload.
- **Boundary:** This links current PersonalAI state only. Shared Retail fields stay in slot 32, and cross-owner consistency plus writer/failure history remain open. The owner remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run. The nested Retail payload was not compared against slot 32 in this slice; that cross-owner join remains open.

## 2.276 E3C.9 slot-32 Retail core roster source link (2026-12-03)

- **Implementation:** The raw candidate source gate requires exactly one trusted slot-32 Retail core owner snapshot matching the AFTER_MARKET/1,200-tick stamp and the fixed 15-slot roster.
- **Boundary:** This proves only same-cut roster/source identity. It does not close actor field writers, partial-mutation failure semantics, or cross-owner consistency; the owner remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.277 E3C.9 slot-35 Career Retail bot strategy roster source link (2026-12-03)

- **Implementation:** The raw source gate requires exactly one trusted slot-35 owner snapshot matching the AFTER_MARKET/1,200-tick stamp and all 15 ordered strategy/participant slots.
- **Boundary:** This links roster identity only; strategy field writer/failure/retention semantics and joins to actor owners remain open. The owner remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.278 E3C.9 slot-23 NamedAgent roster source link (2026-12-03)

- **Implementation:** The raw source gate requires exactly one trusted slot-23 snapshot matching the candidate stamp and the four fixed actor/participant slots.
- **Boundary:** This links current roster/state only; the 512-row goal-history retention/failure semantics, support/policy owners, high-water and shared joins remain open. The owner remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.279 E3C.9 slots-19–22 NPC decision owner set source link (2026-12-03)

- **Implementation:** The raw source gate requires one trusted MainForce, MarketMaker, NoiseTrader, and Institutional-core snapshot, each bound to the same candidate stamp and fixed owner identity. The snapshot types enforce their roster/state shape.
- **Boundary:** This links the current four-owner set only. Field-level writer/failure/retention semantics and cross-owner joins remain open; DTOs remain `UNKNOWN_UNPROVEN` / `INCOMPLETE`. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.280 E3C.9 slots-24–27 belief/support source link (2026-12-03)

- **Implementation:** The raw source gate requires one trusted same-stamp Black Shark belief, Lao Wang belief, Lao Wang support, and named-institutional tactical snapshot. Black Shark remains in `BELIEF_OFF`; the tactical owner must contain its fixed two actor/participant slots.
- **Boundary:** This links current owner state only. Belief/support capacity, retention, partial-failure semantics, source high-water and cross-owner joins remain open; DTOs stay `UNKNOWN_UNPROVEN` / `INCOMPLETE`. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.281 E3C.9 slot-28 Kevin cadence/support source link (2026-12-03)

- **Implementation:** The raw source gate requires exactly one trusted slot-28 Kevin cadence/support snapshot bound to the candidate stamp and fixed Kevin/participant identity.
- **Boundary:** This links current owner state only. Writer high-water, exception-after-mutation and cross-owner joins remain open; the owner stays `UNKNOWN_UNPROVEN` / `INCOMPLETE`. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1; production compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.282 E3C.9 slot-11 Career RNG source coordinates (2026-12-03)

- **Implementation:** The source gate requires one slot-11 RNG owner matching Career ID, generation, day, phase, logical tick, producer identity/revision, and the fixed 69-stream count.
- **Boundary:** Independent review returned `PASS_WITH_RESIDUAL` with no P0/P1. The RNG owner does not carry phase epoch, so this links available owner coordinates under the root capture cut rather than proving a field it does not contain. RNG state is current state, not draw history. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.283 E3C.9 slots-14–16 market-core source link (2026-12-03)

- **Implementation:** The raw source gate now requires unique typed market-analytics, stock-quote, and identity/day owner snapshots. Available Career/day/phase/tick/epoch coordinates and each fixed owner contract must match the candidate cut; unavailable stamp fields are not inferred.
- **Boundary:** This links the current owner set to the root cut only. It does not prove cross-owner quote/analytics/day derivation, complete history, or dynamic global same-bytes acceptance. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL` with no P0–P2; compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.284 E3C.9 slot-18 actor order-age active-order join (2026-12-03)

- **Implementation:** The raw source gate checks the participant when a slot-18 tracked ID is still active in slot 6, and requires each active MainForce/Retail order to have a tracker entry. Inactive stale MainForce/Retail age entries are accepted and captured as-is because owner maintenance may clear them on the next tick. Stale PLAYER entries fail closed; active Career player LIMIT orders remain outside the reverse requirement because their command path does not use this tracker.
- **Boundary:** A conflicting active participant link or missing active MainForce/Retail age entry fails closed. This proves current active-map membership only; it adds no event high-water or history-continuity claim. Slot-18 history remains `INCOMPLETE`; E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent re-review returned `PASS_WITH_RESIDUAL` with no P0/P1; compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.285 E3C.9 slot-35 Retail strategy-to-actor roster join (2026-12-03)

- **Implementation:** The raw source gate now requires the slot-35 strategy roster to match the already validated slot-32 RetailCore actor roster by all 15 ordered ordinals and participant IDs at the same candidate cut. Missing or duplicate owner snapshots, size mismatch, or any ordinal/participant mismatch returns `UNKNOWN` and fails closed.
- **Boundary:** This closes the fixed roster identity join only. Strategy delegate field writers, failure/retention/high-water and remaining cross-owner joins stay open; owner DTO coverage remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`. E3C.9 remains `IN_PROGRESS_WITH_GATES`, `CareerStorageCapability` remains `UNSUPPORTED`, and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS` with no P0–P3 findings; compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.288 E3C.9 slot-9 nested query decoded-budget gate (2026-12-03)

- **Evidence:** A deterministic Career run (seed `9361`) reached AFTER_MARKET at 1,200 ticks. The same-bytes diagnostic then failed closed while encoding slot 9. The captured cut had 20,064 quote/depth rows and 157,412 nested query occurrences; the decoded estimator's early-stop value was 268,438,396 bytes, above the adopted 256 MiB budget. This value is a lower bound, not the complete estimate.
- **Implementation:** The child Phase now uses canonical unique consumer manifests, query payloads, order rows and ordered result vectors, with one occurrence link retained per source consumer/query. Query snapshot/schema revisions are 5/2; quote/depth snapshot/schema revisions are 4/3; typed slot-9 codec and restore projection mapping are revision 3. The decoded estimator counts the compact representation without early stopping; old bytes and malformed indexes fail closed.
- **Evidence:** Production compile passed. The focused structured-sharing test passed 1/1, including two equal pass manifests sharing one canonical entry/list, duplicate/empty results, row multiplicity, raw NaN payload and negative-zero sentinel bits, canonical re-encode, old-schema rejection, invalid-index rejection, and over-budget fail-closed. Fixed seed `9361` reached AFTER_MARKET after 1,200 ticks and slot-9 quote/depth encode/decode/re-encode passed within the existing 128/256 MiB limits. Quote/depth decoded-cost estimation scans the complete raw/summary rows using saturating additions. Independent re-review found no P0/P1.
- **Boundary:** Query-pinned quote/depth rows remain raw under the adopted retention rules and every query occurrence retains its individual source/order semantics. This is slot-9-local evidence only; direct test coverage of the restore projection's decoded-cut/receipt binding remains a P2 evidence gap. Full target restore, source-position receipt validation across the complete candidate, 30-day capacity, and all-owner source gates remain open. No checkpoint was issued; E3C.9 remains `IN_PROGRESS_WITH_GATES`, source coverage remains `UNKNOWN_UNPROVEN`, and `CareerStorageCapability` remains `UNSUPPORTED`.
- **Unverified:** The full 37-slot same-bytes continuation and live-history 30-day capacity remain unproven. Career save/load remains disabled.

## 2.289 Career NoiseTrader single-sided quote guard (2026-12-03)

- **Bug/fix:** On a one-sided book, NoiseTrader's passive LIMIT branch could use a missing opposite quote as price 0. `OrderIntent` rejected it, leaving the Career query scope incomplete and freezing the market. Both buy and sell passive-limit branches now skip non-finite or non-positive normalized prices with the existing one-tick cooldown.
- **Evidence:** Fixed seed `9361` reproduced the sell-side failure at tick 8 before the fix. After the fix, the focused 16-tick Career regression test passed; production compile passed and independent review returned `PASS` with no blocking findings.
- **Boundary:** This prevents invalid NoiseTrader intents and supports normal tick progression. It does not close any E3C.9 source-coverage or continuation gate; Career storage remains `UNSUPPORTED`.

## 2.286 E3C.9 slot-18 Retail order-age-to-actor roster join (2026-12-03)

- **Implementation:** The slot-18 source gate now joins its 15 ordered Retail tracker slots to the already validated slot-32 RetailCore actor roster by ordinal and participant ID. Missing roster evidence, count mismatch, or any mismatch returns `UNKNOWN` and fails closed before OrderBook active-order reconciliation.
- **Boundary:** This links Retail tracker identity only; the order-age map still has no event high-water and its history coverage remains `INCOMPLETE`. Other slot-18 writer/retention and E3C.9 global same-bytes gates remain open; `CareerStorageCapability` stays `UNSUPPORTED` and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS` with no P0–P3 findings; compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.287 E3C.9 slot-34 Retail config-to-actor cache join (2026-12-03)

- **Implementation:** Slot-34 configuration coverage now reconciles the same-cut slot-32 RetailCore actor caches and all 15 slot-35 strategy configs. Present actor caches must match `lossCooldownPerLoss` and `minTradeWaitTicks`; absent caches must have zero cached values. Each strategy config must exactly match the fields passed from the model config through `currentRetailBotConfig()` and the per-tick `configure` routes.
- **Boundary:** This closes the mapped configuration fields only. Other actor state semantics, remaining cross-owner joins, history capacity, and global continuation gates remain open; Career storage stays `UNSUPPORTED` and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed.
- **Review/evidence:** Independent review returned `PASS` with no P0–P3 findings; compile passed.
- **Unverified:** No focused test or same-bytes continuation diagnostic was run.

## 2.290 E3C.9 slot-15 quote to slot-36 latest transaction join (2026-12-03)

- **Implementation:** The trusted raw source gate now requires the same-cut transaction-history owner and checks that the latest retained transaction's final fill price (or its committed single-price transaction value when fill rows are absent) and total volume match the captured quote and `lastTradeVolume`.
- **Boundary:** A missing transaction, missing retained tail, malformed fill volume, price mismatch, or volume mismatch returns `UNKNOWN`. When the trusted transaction and attribution prefixes are both empty, the quote is linked to the same-cut identity/day owner's previous-close reference only if the day has no trade, the journal and attribution high-waters are zero, `lastTradeVolume` is zero, both current/previous Stock prices match that reference, and slot 14 has the pristine no-fill MarketAnalyzer state. Any transaction history continues to require the exact latest retained transaction join and normal analyzer tail. This closes only the quote bootstrap/no-trade relationship; other market-core derivation, source/target gates, and complete continuation remain open. `CareerStorageCapability` remains `UNSUPPORTED`; Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed. `mvn -q -Dtest=CareerQuoteTransactionHistoryJoinTest test` passed 2/2, covering final-fill price vs average, total-volume match, both mismatch paths, and absent transaction history.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL`, with no P0/P1. Reviewer confirmed the per-fill writer and transaction publication semantics, same-cut owner stamp check, final-fill price behavior, and fail-closed mismatch paths.
- **2026-12-04 follow-up:** Added a fail-closed sequence-0 branch linking a never-traded quote to the same-cut identity/day previous-close reference; it also requires slot 14's pristine no-fill MarketAnalyzer state. Production compile passed; independent review/re-review closed the P2 branch-selection finding with no unresolved P0/P1. No tests or continuation diagnostic were run for this branch.
- **Residual:** P2: the focused test invokes the private raw-candidate join seam by reflection; it does not exercise a dynamic root capture of the slot-15/slot-36 owner-stamp join. Malformed fill price/volume guards are not separate test cases. The test's private-name reflection coupling is a non-blocking maintenance cost.
- **Unverified:** The sequence-0 branch has no focused runtime test. No end-of-day same-bytes continuation diagnostic or full test suite was run.

## 2.291 E3C.9 slot-16 daily trade marker to slot-36 transaction join (2026-12-03)

- **Implementation:** The raw market-core source gate requires `tradingDayLastTradePrice` to equal the latest retained transaction price on a traded day. It also binds that latest transaction to the current-day interval `(simulationTick - tradingTicksCompleted, simulationTick]`; on a no-trade day, the latest transaction must be at or before the day boundary and the marker must equal `previousCloseReferencePrice`. A zero high-water requires an empty transaction list.
- **Basis:** `StockMarketModel.addTransaction(...)` records the committed transaction price/tick as the day's last-trade marker, while Career day initialization/advance resets the marker to the previous-close reference. Thus equal prices alone do not establish that a transaction belongs to the current day.
- **Boundary:** This checks the daily marker's same-cut source relationship only. It does not prove day-event history, all failure paths, quote/analytics derivation, or global source completeness; Career storage remains `UNSUPPORTED` and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed. The existing `CareerQuoteTransactionHistoryJoinTest` had previously passed 3/3 for price/no-trade consistency; after adding tick-boundary enforcement its fixture was aligned to an AFTER_MARKET/1,200-tick closed cut, but tests were not rerun per the limited-validation request.
- **Review/evidence:** Independent review found the prior-day same-price false-positive (P2). After the tick-interval correction, independent re-review found no P0/P1 and confirmed both sides of the `hadTrade` equivalence and the interval boundary.
- **Unverified:** Dynamic cases for a prior-day same-price transaction with `hadTrade=true`, a current-day transaction with `hadTrade=false`, root-capture stamps, same-bytes continuation, and the full test suite were not run.

## 2.292 E3C.9 slot-14 MarketAnalyzer tail to slot-15 quote join (2026-12-03)

- **Implementation:** The same-cut source gate now requires MarketAnalyzer's latest `recentPriceData` and `recentTransactionPrices` values to equal the captured quote price, and its latest `recentVolumes` value to equal the quote owner's `lastTradeVolume`.
- **Basis:** The Career model-owned `CareerMarketAnalyzerRecorder` appends both price histories and the volume only from OrderBook committed-fill publication; the analyzer uses bounded tails, so the final entries represent the latest recorded fill while at least one transaction exists.
- **Boundary:** This checks latest analyzer tail values only. It does not prove full indicator/candle derivation, analyzer ring history completeness, all-owner source completeness, or same-bytes continuation. Career storage remains `UNSUPPORTED` and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed. `mvn -q -Dtest=CareerQuoteTransactionHistoryJoinTest test` passed 4/4, including analyzer price/volume matches, mismatches, and empty tails.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL`, no P0/P1. Reviewer confirmed the Career committed-fill recorder appends the analyzer tails in the same order as quote mutation.
- **Residual:** P2: focused tests call private raw-candidate join methods by reflection and do not exercise dynamic root capture/stamp joins; malformed analyzer-tail shapes are not separate test cases.
- **Unverified:** No same-bytes continuation diagnostic or full test suite was run.

## 2.293 E3C.9 slot-14 available indicator sample to last-known value join (2026-12-03)

- **Implementation:** The same-cut market-core source gate checks an AVAILABLE MACD histogram sample and K sample against their captured last-known values using raw double bits. UNAVAILABLE samples are not compared, because the model intentionally retains the previous last-known value when the current tick has no valid sample.
- **Basis:** The model writes `lastMacdHist` / `lastK` and the corresponding AVAILABLE sample from the same calculation result in the same admitted tick path.
- **Boundary:** This verifies current sample/cache consistency only. It does not prove technical-calculator history derivation, unavailable-sample event history, candle derivation, complete owner coverage, or same-bytes continuation. Career storage remains `UNSUPPORTED` and Career save/load remains disabled.
- **Evidence:** Production `mvn -q -DskipTests compile` passed. `mvn -q -Dtest=CareerQuoteTransactionHistoryJoinTest test` passed 5/5, covering available sample match/mismatch and unavailable sample retention behavior.
- **Review/evidence:** Independent review returned `PASS_WITH_RESIDUAL`, no P0/P1. Reviewer confirmed available MACD/K samples and last-known values are assigned from the same calculation result; unavailable samples retain previous last-known values.
- **Residual:** P2: focused tests invoke private raw-candidate joins by reflection and do not exercise dynamic root capture/stamp joins; malformed sample states are not tested separately.
- **Unverified:** No same-bytes continuation diagnostic or full test suite was run.

## 2.294 E3C.9 first same-byte detached-target diagnostic (2026-12-03)

- **Implementation:** The deterministic seed `9361` continuation path now decodes valid minimum-size Retail opportunity-pass rows, restores NoiseTrader state using actor IDs separately from participant/account IDs, and replays tick-input pre/fact stamps according to the actual tick and day-transition order.
- **Evidence:** Production `mvn -q -DskipTests compile` passed. The focused full-day test passed 1/1 after 1,200 ticks and the complete same-byte detached-target restore/readback diagnostic.
- **Boundary:** This proves one first-day detached target can be rebuilt and read back from the exact encoded source in the diagnostic. It does not publish or tick that target, enable Career save/load, or establish the 30-day capacity gate. Career storage remains `UNSUPPORTED`.
- **Residual (baseline, superseded by Gap 2.295):** Before slot-9 SoA, the two-day seed `9361` reached the second AFTER_MARKET cut and estimated 502,557,396 decoded bytes: 416,218,244 nested query bytes and 86,339,152 quote/depth bytes. The cut contained 36,312 quote/depth rows, 0 summary rows, and 311,738 nested query occurrences. No retention or byte-limit change was made. The two-day exact continuation later passed under the SoA implementation recorded in Gap 2.295; other E3C.9 gates remain open.

## 2.295 E3C.9 slot-9 nested query compact restore (2026-12-03)

- **Architecture decision:** The two-day budget failure and restore-time list expansion reopened the slot-9 contract. The adopted [primitive SoA and quarantined restore addendum](adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-primitive-query-soa-and-quarantined-restore) preserves 30-day/60-tick policy, query pins, and 128/256 MiB limits.
- **Phase:** [E3C.9-SLOT9-COMPACT-SOA-RESTORE](../implementation/PHASE_3B_10_E3C_9_SLOT9_COMPACT_SOA_RESTORE.md) is `IN_PROGRESS`. It converts nested query tables to primitive columns plus UTF-8 blob, and makes the detached restore owner retain immutable compact data without `addAll` materialization.
- **Baseline evidence:** Before the SoA implementation, the exact two-day seed `9361` AFTER_MARKET source cut estimated 502,557,396 decoded bytes total: nested query 416,218,244; quote/depth 86,339,152. This was logical codec accounting, not measured JVM peak heap.
- **Current implementation:** Source capture builds a budgeted canonical `SourcePlan` and fills primitive SoA columns directly, without per-occurrence/query-payload/result-vector staging lists. Unique map entries charge 192 bytes; old/new bucket arrays overlap during resize and map-plus-column cost is checked before column allocation.
- **Prior evidence (superseded):** Before bounded nested decode, the focused two-day test passed in 86.137 sec with 212,533,702 logical decoded-budget bytes, including the 57,195,684-byte nested query copy. This did not measure JVM peak heap.
- **Current evidence:** `seed9361SlotNineHistoryRoundTripsAfterTwoCareerDays` passed after the direct builder, map charge, complete component accounting, and bounded nested decode: 1 test, 0 failures/errors, 89.571 sec. It completes day 2 AFTER_MARKET capture, slot-9 encode/decode, compact-value and same-encoding comparison, explicit slot-1 replay gate, and quarantined source-bound continuation diagnostic. Current logical decoded-budget use is 155,338,018 bytes: nested query decoded state 68,998,866 plus quote/depth and outer state 86,339,152; nested query byte-copy allocation is 0. Nested-query breakdown: primitive columns/string blob 57,197,248; decoded string views 2,885,274; canonical lookup tables 5,266,552; SoA scratch 3,645,696; fixed overhead 4,096. The small bounded-slice/truncation codec test passed 1/1 in 0.139 sec. The seed run passes existing encoded/decoded limits; neither test measures JVM peak heap or 30-day capacity. Career storage/checkpoint remains disabled.
- **Review:** Independent re-review found no P0–P3 after the direct builder, 192-byte map-entry charge, and bounded-slice follow-up. Reviewer checked slice arithmetic/bounds, no retained input alias, exact parent skip/trailing rejection, unchanged wire/public API, and decoded-budget accounting.
- **Review/status:** Independent re-review found no P0–P3 and closed slot-9 child Phase AC 1. AC 4's malformed enum/offset/canonical-row/UTF-8/truncation/overflow cases remain unexercised, so the child Phase stays `IN_PROGRESS`. Thirty-day capacity, other E3C.9 owner gates, durability, storage, and playable restart remain open.

## 2.296 E3C.9 slot-1 player-inference positive replay gate (2026-12-03)

- **Implementation:** `runCareerContinuationDiagnostic()` now fails closed unless the captured slot-1 player-inference state is reproduced from slot-0 post-pass inputs with `PLAYER_POST_PASS_REPLAY_MATCH`. The existing source capture already checks the trusted history identity, complete pass metadata, contiguous producer sequences, input/frame identity, and replayed accumulator equality.
- **Evidence:** The fixed-seed two-day test, including the bounded slot-9 query decode and explicit slot-1 positive replay gate, passed 1/1 in 89.571 sec; the bounded-slice/truncation codec test passed 1/1 in 0.139 sec. It completed the quarantined detached-target continuation diagnostic.
- **Boundary:** This proves the positive replay path for the deterministic seed `9361` two-day cut. It does not prove malformed/missing slot-0 history rejection with an injected negative case, post-failure source closure, slot-1 lifetime capacity, all-owner completeness, or Career save/load. `CareerStorageCapability` remains `UNSUPPORTED`; no checkpoint is issued.
- **Review:** Independent re-review found no P0–P3; the exact replay-match check runs before byte sealing and target creation.
- **Unverified:** No replay-tampering/failure-injection test, 30-day capacity run, or full Maven suite was run.

## 2.297 E3C.9 slot-9 quote/depth compact representation (2026-12-04)

- **Current evidence:** Snapshot rows now retain explicit `sequence: long`, fixed operation/activity/phase/availability/side codes, and primitive columns. Lifecycle stamps and display headers use first-use canonical order; fact-level and retail-depth values live in separate exact-value primitive vectors. Slot-9 schema 5 encodes and decodes these tables directly. Quarantined restore retains compact data and projection avoids full row-list/sequence-map copies.
- **Verification:** Production compile passed through focused Maven runs. The compact-codec class passed 1/1 with non-empty bid/ask facts, raw/summary round-trip, same encoding, schema rejection, malformed count/index/offset/enum/canonical/sequence, truncated/trailing, and low-budget cases. A dedicated scratch-boundary method passed 1/1: 20,000 unique displays make validation scratch exceed nested-query cost; minimum-1 byte rejects and the minimum budget decodes to exact rows. The seed `9361` two-day continuation diagnostic passed 1/1 in 92.325 sec. Current logical decoded budget is 81,776,590 bytes: nested query 68,998,866 plus quote/depth and outer state 12,777,724; nested query byte-copy charge is 0. Budget accounting includes aligned arrays, wrappers, reference tables, and canonical validation scratch. Independent re-review found no P0/P1/P2.
- **Architecture/Phase:** The adopted [lossless compact representation addendum](adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-quote-depth-lossless-compact-representation) assigns immutable columns, full-value canonical tables, compact owner restore, and cursor/sequence projection to [E3C.9-SLOT9-QUOTE-DEPTH-COMPACT](../implementation/PHASE_3B_10_E3C_9_SLOT9_QUOTE_DEPTH_COMPACT.md). Product retention and byte limits are unchanged.
- **Boundary:** The 81,776,590-byte result is one two-day logical budget measurement. It is not JVM peak heap or 30-day capacity evidence; all-owner capture, strict durability, Career storage, and playable restart remain open. Over-budget data still fails closed and no checkpoint is issued.
- **Unverified:** No 30-day full 37-owner workload has completed. The full Maven suite was not run.

## 2.298 E3C.9 slot-14 candle signal derivation (2026-12-04)

- **Current evidence:** `StockMarketModel.runSimulationTickWithLifecycle()` updates `CandlePatternTracker` once per tick. The tracker computes its stored signal from the bounded closed-candle list when a candle closes; `CandlePatternAnalyzer.analyze(...)` is a pure function over that list. The root market-core source gate captures both values from the same immutable owner snapshot.
- **Implementation:** `GameSessionRuntime.reconcileMarketCoreSourceCoverage()` now recomputes the expected signal from the captured closed-candle prefix and requires the pattern enum and raw bits of score/confidence to match. Missing or conflicting values classify the market-core source as `UNKNOWN`.
- **Verification:** `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, with no unresolved P0–P3. No tests or long continuation diagnostic were added or run.
- **Boundary:** This proves only internal signal-to-closed-candle consistency. It does not prove candle input provenance, complete candle history, indicator derivation, whole-owner continuation, or 30-day capacity. Career storage remains `UNSUPPORTED`.

## 2.299 E3C.9 slot-14 technical indicator sample derivation (2026-12-04)

- **Current evidence:** `StockMarketModel.notifyListenersOfUpdates()` publishes Career MACD histogram and K samples from `TechnicalIndicatorsCalculator` outputs, while the analytics owner captures the calculator continuation state and the sample facts together under the model lifecycle lock.
- **Implementation:** For each AVAILABLE sample, the raw market-core source gate restores the captured calculator state into a detached scratch calculator, recomputes the existing MACD/K output, and requires exact raw-bit equality. UNAVAILABLE samples preserve existing retained last-known semantics. Scratch errors or missing outputs return `UNKNOWN`.
- **Verification:** `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, with no unresolved P0–P3. No tests or long continuation diagnostic were added or run.
- **Boundary:** This binds available sample values to the captured calculator state only. It does not establish full price-input provenance, retained indicator history beyond the current bounded state, all-owner continuation, or 30-day capacity. Career storage remains `UNSUPPORTED`.

## 2.300 E3C.9 slot-14 technical indicator input provenance (2026-12-04)

- **Current evidence:** `StockMarketModel.notifyListenersOfUpdates()` feeds the calculator the current `Stock` price and `MarketAnalyzer.getRecentHigh/Low(20)`, falling back to the current price when the analyzer has no fill-price history. The root captures quote, `MarketAnalyzer.State`, and calculator state within the same model lifecycle cut.
- **Implementation:** The raw market-core source gate now requires the calculator's latest captured price/high/low triple to match the same-cut quote price and the extrema of the analyzer's latest 20 fill prices, or the documented current-price fallback. Missing, invalid, or mismatched inputs classify source coverage as `UNKNOWN`.
- **Verification:** Production `mvn -q -DskipTests compile` passed; independent narrow review returned `PASS`, with no P0–P3. No tests or continuation diagnostic were run.
- **Boundary:** This proves only the latest technical-input triple's same-cut provenance. It does not prove retained calculator history, all-owner continuation, same-bytes target restore, or 30-day capacity. Career storage remains `UNSUPPORTED`.

## 2.301 E3C.9 slot-14 analyzer transaction-tail reconciliation (2026-12-04)

- **Current evidence:** The Career `OrderBook` committed-trade publication records one immutable slot-36 transaction and then calls the model-owned `CareerMarketAnalyzerRecorder` with that same committed trade's price and volume. `MarketAnalyzer` appends to its bounded recent fill-price history and its parallel recent transaction price/volume rings.
- **Implementation:** The raw market-core source gate compares the full retained analyzer fill-price history and transaction price/volume window with the corresponding same-cut suffix of slot-36 transaction history. It requires expected producer sequences, raw price bits, and volumes to match; empty, short, shifted, or conflicting tails fail closed. Market orders resolve their raw fill price from their single captured FillValue.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent review returned `PASS`, P0–P2=0; its P3 crosswalk omission was fixed and re-reviewed closed. No tests or continuation diagnostic were run.
- **Boundary:** This joins only bounded calculation tails, not all historical analyzer inputs. It does not prove all-owner continuation, same-bytes target restore, or 30-day capacity. Career storage remains `UNSUPPORTED`.

## 2.302 E3C.9 slot-14 MarketAnalyzer state validation (2026-12-04)

- **Current evidence:** `MarketAnalyzer.validateStateForRestore()` checks captured configuration, finite/range constraints, bounded histories, parallel transaction/volume sizes, price-volume accumulators, and `previousClose` linkage without restoring or mutating the state.
- **Implementation:** The market-core raw source gate now validates the captured analyzer state through a detached `MarketAnalyzer` configured with the captured SMA period. Validation exceptions or invalid state keep the source coverage `UNKNOWN`.
- **Verification:** Production `mvn -q -DskipTests compile` and independent narrow review returned `PASS`, with no P0–P3. No tests or continuation diagnostic were run.
- **Boundary:** This step checked structural/internal consistency of the captured bounded analyzer state. The subsequent Gap 2.304 adds full slot-36 transaction-history derivation for Wilder RSI and volatility. Other owner joins, same-bytes target restore, and 30-day capacity remain open; Career storage remains `UNSUPPORTED`.

## 2.303 E3C.9 slot-14 unavailable indicator state validation (2026-12-04)

- **Current evidence:** The market-core source gate derives AVAILABLE MACD/K samples from the detached calculator state, while UNAVAILABLE samples intentionally retain the adopted last-known display semantics.
- **Implementation:** The detached calculator now restores and validates every captured calculator state, including cuts where both samples are UNAVAILABLE. It only recomputes and compares values for AVAILABLE samples; invalid continuation caches or history remain `UNKNOWN` without touching the live calculator.
- **Verification:** Production compile and independent narrow review passed. No tests or continuation diagnostic were run.
- **Boundary:** This validates the calculator's existing bounded-state invariants. It does not reconstruct all retained indicators from full market history, prove all-owner continuation, same-bytes target restore, or 30-day capacity. Career storage remains `UNSUPPORTED`.

## 2.304 E3C.9 slot-14 MarketAnalyzer transaction-history replay (2026-12-04)

- **Current evidence:** Each Career committed OrderBook fill is first published to the trusted slot-36 transaction history and then passed with the same fill price/volume to the model-owned `CareerMarketAnalyzerRecorder`. Each completed simulation tick recalculates cached volatility after market decisions and fills.
- **Implementation:** The raw market-core source gate replays the complete archived prefix followed by the current slot-36 transaction tail into a detached `MarketAnalyzer`, using the same market-order FillValue mapping as the existing bounded-tail join. It recalculates volatility at the captured cut and requires exact full-State equality, covering bounded price/transaction rings, Wilder gain/loss history and averages, aggregate volume/value, `previousClose`, and volatility. Unsupported or inconsistent entries fail closed.
- **Verification:** Production `mvn -q -DskipTests compile` and independent narrow review passed with no P0–P3. No tests or continuation diagnostic were run.
- **Boundary:** This derives slot-14 analytics from the complete slot-36 transaction prefix at the captured cut. Replay cost is linear in transaction high-water and occurs only during raw candidate capture; measured 30-day capture capacity remains open. It does not close the other owner joins, same-bytes restore/publish gates, Windows durability, or 30-day whole-frame capacity. Career storage remains `UNSUPPORTED`.

## 2.305 E3C.9 slot-13 bounded activity suffix reconciliation (2026-12-04)

- **Current evidence:** Career installs the bounded public-activity journal only from a pristine OrderBook; slot-8 captures the complete contiguous activity prefix from the install baseline, while slot-13 retains at most the latest 256 events and tracks dropped-event metadata.
- **Implementation:** The raw source gate now requires baseline sequence zero and compares slot-13 with the exact suffix derived from slot-8, including retained count and event values, dropped count, last dropped tick, last recorded tick, and the fresh journal's earliest-complete tick. Any omitted, shifted, or altered retained activity fails closed.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P2. No tests or continuation diagnostic were run.
- **Boundary:** This closes one bounded-to-raw activity source join. P3 follow-up: capacity `256` is duplicated from `PublicMarketActivityJournal.MAX_EVENTS`. It does not prove slot-8 lifetime capacity, other owner joins, same-bytes target restore, or 30-day capacity. Career storage remains `UNSUPPORTED`.

## 2.306 E3C.9 slot-8 source lookup memory reduction (2026-12-04)

- **Current evidence:** The immutable slot-8 snapshot validates a contiguous post-install activity sequence from its baseline. G-06 source validation, raw candidate capture, and detached restore projection had each built a full-history `HashMap` to resolve event sequences.
- **Implementation:** All three paths now use checked sequence-to-list indexing over the immutable source prefix. G-06 still rejects duplicate consumed sequences; missing, shifted, or out-of-range source links remain `UNKNOWN`/fail-closed. No DTO, schema, wire, retention, or gameplay behavior changed.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent review of all three source-link paths returned `PASS`, no P0–P3. Tests and continuation diagnostic were not run.
- **Boundary:** This removes three full-source index maps from capture/restore joins; the separate consumed-sequence set remains to enforce uniqueness. It does not remove live history, snapshot, decoder, or restore copies and does not establish 30-day capacity. Career storage remains `UNSUPPORTED`.

## 2.307 E3C.9 transaction/account crosswalk index reduction (2026-12-04)

- **Implementation:** The raw slot-4/5/36 settlement crosswalk now resolves the complete contiguous slot-36 journal prefix by checked sequence-to-list index. Player committed-trade entries are reconciled in journal order; transaction-ID uniqueness remains checked. Slot-5 BUY/SELL audit counts use two byte arrays indexed by journal sequence, while the fixed 37-account identity lookup remains. The public-intelligence archive and committed-trade receipt joins also use direct indexing where their producer prefixes are contiguous; sparse LIMIT event sequences keep binary search.
- **Follow-up:** `matchesPlayerLimitFills()` now validates the committed-player-trade sequence prefix and resolves each LIMIT FILL's trade producer sequence with checked direct indexing. Non-FILL events are skipped, and the existing symbol, fill quantity, and player-side checks remain. Production compile passed; independent narrow review returned `PASS`, P0–P3=0. No tests were run.
- **Invariant boundary:** The change preserves exact transaction/order/account/participant/role/ordinal matching and requires exactly one BUY and one SELL audit link per journal row. It changes no DTO, schema, wire, retention, or gameplay behavior.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, P0–P3=0. No tests or continuation diagnostic were run.
- **Residual:** This reduces temporary per-history map allocation only. E3C.9 remains `IN_PROGRESS_WITH_GATES`; global owner completeness, same-byte continuation, 30-day capacity, strict durability, Career storage/publish, and playable restart remain open.

## 2.308 E3C.9 slot-3 canonical encoding comparison (2026-12-04)

- **Implementation:** `CareerPublicIntelligenceOwnerSnapshotBinaryCodec` now writes all schema-2 fields through one canonical writer. Exact comparisons retain one encoded side and stream the other through a bounded comparator. The comparator continues through every field and `Budget` check after mismatch, and rejects both truncated/oversized output and output above the existing 128 MiB encoded limit.
- **Compatibility:** Encoded bytes, schema revision, archive ordering, source binding, retention, and restore authority are unchanged. No 30-day cap or lossy history reduction was added.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, no P0–P3. No tests or 30-day capacity diagnostic were run.
- **Residual:** This removes a duplicate temporary full-archive encoding during comparisons; it does not reduce final encoded size or prove 30-day capacity. E3C.9 remains `IN_PROGRESS_WITH_GATES`, and Career save/load, strict Windows durability, publish, and playable restart remain open.

## 2.309 E3C.9 query/quote-depth canonical comparisons (2026-12-04)

- **Implementation:** `CareerOrderBookQueryHistoryBinaryCodec` and `CareerOrderBookQuoteDepthHistoryBinaryCodec` now use a shared canonical writer for encoding and exact byte comparison. `hasSameEncoding` retains the left encoding and streams the right through the bounded writer; mismatch does not short-circuit remaining fields. Schema revisions, field order, source/history representation, and 128 MiB limits are unchanged.
- **Residual detail:** Quote/depth still materializes one bounded nested query payload to write its length prefix; it no longer constructs a second complete quote/depth encoding. This slice reduces transient comparison memory only; it does not reduce final bytes or prove the adopted 30-day capacity.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests or capacity diagnostic were run.
- **Remaining:** E3C.9 remains `IN_PROGRESS_WITH_GATES`; Career save/load, strict Windows durability, publish, and playable restart are still unavailable.

## 2.310 E3C.9 slot-4/5 long-owner encoding comparisons (2026-12-04)

- **Implementation:** `CareerCommittedPlayerTradeHistoryOwnerBinaryCodec` and `CareerParticipantAccountOwnerBinaryCodec` now share each owner's canonical writer between encoding and exact comparison. `hasSameEncoding` retains the left encoded payload and streams the right payload; mismatch does not skip remaining validation. Existing schema revisions, event/audit order, account sidecars, and 128 MiB encoded bounds are unchanged.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, no P0–P3. No tests or lifetime-capacity diagnostic were run.
- **Residual:** This reduces peak temporary encoded buffers only. Slot-4/5 archives remain unbounded and their 30-day/whole-save capacity is unproven. E3C.9 remains `IN_PROGRESS_WITH_GATES`; Career save/load, strict Windows durability, publish, and playable restart remain open.

## 2.311 E3C.9 slot-7/8 raw-history encoding comparisons (2026-12-04)

- **Implementation:** `CareerPlayerLimitOrderContinuationBinaryCodec.roundTrip` now reuses its initial encoded payload and streams the decoded owner through the schema-2 writer before returning. `CareerOrderBookPublicActivityHistoryBinaryCodec.hasSameEncoding` streams the right owner through the schema-1 writer and clears the retained expected payload in `finally`.
- **Compatibility:** Full event order, active LIMIT orders, lifecycle stamps, schema revisions, and the existing 128 MiB encoded bounds remain unchanged. Mismatch does not short-circuit writer validation.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests or lifetime-capacity diagnostic were run.
- **Residual:** Slot-7/8 histories remain append-only/unbounded; this reduces transient comparison allocation only. E3C.9 remains `IN_PROGRESS_WITH_GATES`; Career save/load, strict Windows durability, publish, and playable restart remain unavailable.

## 2.312 E3B.24 per-fill position receipts for actor accounting (2026-12-04)

- **Current gap:** FOK and other multi-fill settlements commit the full batch before publishing per-fill callbacks. Built-in actors previously read the batch-final account position for every fill, which could corrupt average cost, realized PnL, or flat-position resets.
- **Implementation:** `AccountLedger` now returns immutable request-indexed before/after total-position receipts from its in-lock per-request simulation. `UserAccount` transports receipts through regular and Career-authorized settlement, and `OrderBook` attaches each receipt to its exact `CommittedTrade`. PersonalAI, RetailInvestorAI, and MainForce use those transitions while preserving the existing callback and listener order. Exact same-account fills retain the actual unchanged position and skip built-in average-cost/PnL accounting; their existing public callbacks and non-accounting per-fill effects remain. Custom Traders retain the old hooks.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Terra Max review and P1 re-review returned PASS, P0/P1/P2/P3=0. No tests were added or run.
- **Residual:** Multi-fill, FOK, same-account, and mixed-batch runtime paths were not dynamically exercised. This does not enable Career persistence; E3C.9 durability/restore/publish and playable restart gates remain open, and native UI remains deferred.

## 2.313 E3C.9 slot-30 Kevin RiskRecovery snapshot consistency guard (2026-12-04)

- **Gap:** The slot-30 source-cut check bound Career identity and capture stamp but did not reject inconsistent combinations of `stableTicks`, `lastEvaluationTick`, and `lastEvaluation` left by a partial policy update.
- **Implementation:** The private source gate and slot-30 binary codec now accept the pristine/reset state only with zero stable ticks and the unset tick sentinel, and an evaluated state only with a nonblank tracked goal, nonnegative evaluation tick, and matching policy/evaluation stable-tick values. Wire bytes/schema, owner DTO, gameplay decisions, and storage capability are unchanged; inconsistent decoded values fail closed.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, P0–P3=0. No tests were added or run.
- **Residual:** This checks local value coherence only. It does not prove every writer/failure path, event history, 30-day capacity, global E3C.9 source completeness, same-byte continuation, durability, or playable restart; Career storage remains `UNSUPPORTED`.

## 2.314 E3C.9 slot-10 G-06 streamed canonical comparison (2026-12-04)

- **Implementation:** `CareerAnonymousPlayerActivityOwnerBinaryCodec` now shares one canonical writer between `encode` and `hasSameEncoding`. Exact comparison keeps one bounded expected payload and streams the second owner through a comparator that does not stop at the first mismatch and enforces the existing 128 MiB encoded limit.
- **Compatibility:** Schema revision 1, field order, full observation receipt prefix, source binding, retention, and gameplay behavior are unchanged. No receipt cap or lossy reduction was introduced.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, P0–P3=0. No tests were added or run.
- **Residual:** This reduces temporary comparison allocation only. G-06 lifetime/30-day capacity, global owner completeness, same-byte continuation, strict durability, Career storage/publish, and playable restart remain open.

## 2.315 E3C.9 slot-36 transaction-history streamed canonical comparison (2026-12-04)

- **Implementation:** `CareerTransactionHistoryOwnerBinaryCodec` now shares one canonical writer between `encode` and `hasSameEncoding`. Exact comparison retains one bounded expected payload and streams the other owner through a comparator that continues after mismatch and enforces the existing 128 MiB encoded limit.
- **Compatibility:** Schema revision 3, transaction/archive/runtime/attribution field order, retention, source binding, and gameplay state are unchanged.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review returned `PASS`, P0–P3=0. No tests were added or run.
- **Residual:** This reduces temporary comparison allocation only. The 1,000-row cap does not establish 30-day capacity. Global owner completeness, dynamic same-byte continuation, strict durability, Career storage/publish, and playable restart remain open.

## 2.316 E3C.9 slot-26 Lao Wang support counter-coherence guard (2026-12-04)

- **Gap/fix:** Slot-26 source admission and binary decoding now fail closed unless `executionAttempts` equals accepted plus rejected executions, execution-attempt presence matches the last-execution trace, any counted decision has a last-decision trace, and the source-evaluation counter agrees with whether `lastSourceEvaluationTick` is unset. The predicate follows `LaoWangRuntimeSupport.onExecution()`, `onDecision()`, and `recordSourceEvaluation()` writer order.
- **Compatibility:** No owner fields, DTO, schema, wire bytes, or gameplay decision rules changed; only inconsistent support snapshots are rejected.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review passed with P0–P3=0; no tests were added or run.
- **Residual:** This is local counter coherence only. Per-field writer/failure inventory, owner joins, full source completeness, same-byte continuation, durability, and playable restart remain open.

## 2.317 E3C.9 typed-envelope canonical streaming comparison (2026-12-04)

- **Implementation:** `CareerTypedEnvelopeBinaryCodec.encode` and exact byte comparison now share the same canonical writer. Bytes-decoded restore compares the decoded envelope against its stable input clone through a bounded 128 MiB streaming comparator rather than allocating a second full canonical envelope array; serialization continues after mismatch so writer validation still runs.
- **Compatibility:** Revision 3, field order, source-byte clone, owner payloads, and encoded-size limit remain unchanged.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review passed with no P0–P2 findings; no tests were added or run.
- **Residual:** This removes one transient envelope-sized array only. It does not prove 30-day capacity, complete owner sources, dynamic continuation, durability, or Career storage; E3C.9 remains `IN_PROGRESS_WITH_GATES`.

## 2.318 E3C.9 Career Retail order-age stale-entry maintenance (2026-12-04)

- **Implementation:** Per-tick `RetailInvestorAI.maintainBotOrders()` now retains Career `OrderAgeTracker` entries against the same active order IDs already used to prune `botOrderTicks`. If cancellation reports false and the order is no longer in the book, the next owner maintenance removes the stale tracker entry. The additional prune is Career-only; Legacy and Sandbox keep their previous order-age behavior.
- **Verification:** Production `mvn -q -DskipTests compile` passed. Independent narrow review passed, P0–P3=0; no tests or continuation diagnostic were run.
- **Residual:** This closes only stale Retail tracker cleanup at the next maintenance. Slot-18 historical continuity and global E3C.9 source/capacity gates remain open.

## 2.319 E3C.9 slot-9 query 30-day capacity measurement (2026-12-04)

- **Current state:** The fixed seed `9361` two-day query screen measured 311,842 queries, a 58,429,272-byte nested query payload, and 83,113,126 bytes of slot-9 logical accounting. Vector encoding measured 7,767,836 bytes; 64 KiB raw-DEFLATE screening measured 2,557,998 bytes and yields a query-only estimate of 7,728,942 bytes. The same-cut full typed frame is 104,093,969 bytes, with `B=45,664,697` bytes after subtracting the current query payload. Replacing query with its screen gives 53,393,639 bytes for that two-day cut; `×15=800,904,585` is only a risk estimate, not proof of 30-day failure.
- **Owner growth:** The same cut has 36,505 quote/depth rows; their owner bytes excluding query are 6,545,942 (including the four-byte nested-query length field). Query history has 75,367,793 returned-order rows across occurrences, not heap bytes. Five largest non-query areas total 43,486,576 bytes (95.23% of B): tick-input history 16,258,053; transaction history 11,481,686; participant account ledger 5,080,962; public activity 4,119,933; quote/depth 6,545,942.
- **Integrated block screen:** The corrected fixed-seed diagnostic passed 1/1 in 106.725 sec. It screened four complete owner payloads plus the split quote/depth and nested-query components inside slot 9. The six components total 101,915,844 raw bytes and 9,524,731 QCH1-framed candidate bytes; retaining the remaining 2,178,125 payload/frame bytes gives an 11,702,856-byte two-day estimate. Per-component results are recorded in [the E3C.9 live-compression Phase](../implementation/PHASE_3B_10_E3C_9_SLOT9_QUERY_LIVE_COMPACT_CONTINUATION.md). The screen uses one 65,537-byte output scratch, charges the 20-byte header, directory and 17-byte block headers, but does not compute CRC, inflate, measure native Deflater memory or test live-owner allocation. An initial screen that compressed the whole slot-9 owner was discarded because it mixed Query into quote/depth.
- **Remaining owner evidence:** All 37 encoded owner lengths are measured at the same cut; QCH1 screening covers the five largest non-query areas and Query separately. Source counts/high-waters for other owners remain `UNKNOWN`. The two-day screen is not a codec correctness proof or 30-day capacity result.
- **Budget semantics:** The outer 256 MiB `decodedPayloadBudget` counts encoded owner payload lengths plus manifest/fixed overhead; it is not aggregate decoded-object/JVM heap. Slot 0 has its own 256 MiB compact-retained budget. Slot 9 now has an adopted 256 MiB logical allocation pool with generation/root/role/permit handles; this is not a shared JVM heap cap.
- **Status:** Production wire and storage remain unchanged; complete 30-day capacity, all-owner source closure, strict durability, Career storage and playable restart remain gated. `CareerStorageCapability` remains `UNSUPPORTED`.
- **Next:** The [full-frame owner capacity Phase](../implementation/PHASE_3B_10_E3C_9_SLOT9_QUERY_LIVE_COMPACT_CONTINUATION.md) remains `IN_PROGRESS_WITH_GATES`. Architect confirms the screen is sufficient to plan full 37-owner representations. The standalone [QCH1 bounded-transport Phase](../implementation/PHASE_3B_10_E3C_9_QCH1_BOUNDED_TRANSPORT.md) is `DONE_WITH_RESIDUAL_RISK`; focused tests pass 6/6 and independent review is `PASS` with no unresolved P0/P1/P2/P3. Next, one umbrella ADR must specify each changed owner's schema, source/retention, resume/rebase and failure contract. No owner writer changes until those contracts are adopted. Only after implementation and source closure comes one actual 30-day gate. Do not infer pass/fail by multiplying the two-day data.

## 2.320 E3C.9 QCH1 streaming helper and slot-9 query event contract (2026-12-04)

- **Transport helper / Query Stage 1:** Added Java-only `Qch1StreamingContainer`, `Qch1AllocationBudget`, and an initial Query event owner using QCH1 blocks. Raw logical streams may exceed 128 MiB while framed containers remain within the existing 128 MiB limit; cursors decode and verify one bounded block at a time. Fresh OrderBook installation uses one slot-9 pool with a generation handle. Live-source restore now derives the quarantined target handle from the same pool through the paired restore permit; bytes-only diagnostics remain standalone and unpromotable. Paired restore closes a staged Query owner when readback fails before attachment. A focused lifecycle-handle test passed 1/1; production compile is included in that test run. The owner slice is not accepted: source snapshot/candidate/decoded-restore allocations still lack reservations in the pool, Query snapshots still build SoA/`SourcePlan`, and Quote/Depth compact allocations and combined capture rollback are not budgeted.
- **Focused evidence:** `mvn "-Dtest=Qch1StreamingContainerTest" test` passed 13/13. This includes >128 MiB raw input, mutating output sink isolation, cursor cleanup after CRC failure, compose/legacy-codec interoperability, shared block leases, partial reservation rollback, and borrowed-stream IOException cleanup. Stage 0 narrow independent review returned `PASS_WITH_RESIDUAL`, with no P0/P1.
- **Residual:** The compose test checks decoded legacy-codec values rather than byte-for-byte source compressed-payload identity; the implementation copies the original payload slice without recompression. Same-budget rejection is explicit in code but lacks a negative test. These are P2 evidence gaps. No seed `9361`, full Maven suite, or native UI was run.
- **Query contract / budget reopen:** The [E3C.9 slot-9 event-stream ADR addendum](adr-career-exact-continuation-e3b.md#addendum-e3c9-slot-9-query-event-stream-and-occurrence-cursor) adopts QUERY/CONSUMER/PASS length-delimited records over QCH1 blocks, 16-query reference groups, occurrence offset indexes, bounded cursor-backed lists, existing `assertSame` and `manifestIndex` compatibility, and source revalidation. Independent Stage 1 review found P1: decode-local Query/Quote budget does not account for simultaneously live runtime and snapshot allocations. The [shared runtime budget reopen addendum](adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-shared-runtime-budget) requires a common source-bound slot-9 allocation pool; the [generation-handle addendum](adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-generation-handles-and-continuous-slot-9-pool) separates that pool from source/target authority. No schema or revision values change beyond the already adopted query/quote/typed-codec revisions. Outer envelope revision 3 and 37 slots remain fixed.
- **Next:** Stage 0 is complete. The dedicated owner Phase remains `IN_PROGRESS_WITH_GATES`; previous owner tests passed 3/3, and the latest handle/cleanup increment passed its focused test 1/1. Remaining Stage 1 gates are pre-reserving source snapshot/candidate/decoded restore allocations in the shared pool, bounded event-backed Query snapshots without SoA/`SourcePlan`, and pre-reserved Quote/Depth snapshots plus capture rollback. Then perform one whole-Stage-1 independent re-review. Integrated same-cut capacity, one actual 30-day 37-owner gate, other E3C.9 owner coverage, strict durability, repository publication and playable restart remain open; `CareerStorageCapability` remains `UNSUPPORTED`.
