# ADR：老王匿名深度 Belief V2 續跑狀態（Phase 3B.8D）

狀態：3B.8D.1 已採用；3B.8D.2 採用 schema 2 方向但條件式。D2.2 validation-only 邊界已採用；D2.3 正式 V2 save/load/publish 架構決策已採用，Phase implementation 與 release Gate 仍 Pending。

## Context 與現況證據

- `ActorBeliefEngine.restoreState()` 從顯示用 `BeliefView` 還原；`UNKNOWN` 的非零有號分數會歸零，最後 evidence category 及 contributor 順序也不是完整內部狀態。
- `LaoWangGoalDecisionCoordinator.restoreContinuationState()` 從窗口彙總重建樣本，不能保留原樣本順序、完整雙方向 cooldown、candidate 與同 tick cached evaluation。
- Lao Wang V2 可回退至 `BELIEF_OFF`，但 session sticky latch 仍會阻止存檔。Actor 層另有 compatibility handoff 與 lifecycle policy 時鐘，尚未由目前 V1 snapshot 完整表示。
- model 與 actor runtime 各自擁有 V2-ever latch；直接呼叫 actor runtime 可只設 actor latch，不能互相推定。V2→OFF 也可能保留 compatibility Goal handoff 與共享 lifecycle policy 狀態。
- Snapshot V1 將多份 actor Goal／Belief／Risk 欄位作為 projection 輸出；root pending queue 會排序，而 actor own-execution queue 的順序會影響後續行為。只靠獨立 live reads 無法假設跨 owner 的同一狀態切面。
- `GameSessionSaveCodec` 只接受 snapshot schema 1，並忽略未知欄位。直接在 V1 增加可選欄位會讓舊讀取器靜默忽略續跑狀態。
- Persistence V1 freeze manifest 要求 capture／detached restore／驗證／atomic publish 的完整資料與 ownership 契約，不允許只放寬 V2 禁存檢查。
- 3B.8C 要求載入 V1 後不得切換至 V2；目前入口主要以 tick 0 判斷，不能單獨證明 session 來源。D.2 須補上載入來源 guard，並同時涵蓋 model mode setter 與 actor direct request。

## Constraints

- `POST_SETTLEMENT` capture 時點與既有 session root → model lifecycle → OrderBook 鎖序維持不變；capture 僅讀取狀態，codec 與磁碟 I/O 在 gameplay lock 外執行。
- Restore 必須先完整驗證 immutable DTO，再一次套用；錯誤輸入不得部分改動既有 owner。
- 延用 session root → model lifecycle → OrderBook → actor/owner 鎖序；先核對現有 actor synchronized call 的鎖序，禁止新增 owner → lifecycle 反向取得。不可在 gameplay lock 內執行 codec 或磁碟 I/O。
- Belief、Goal、Risk、Execution、OrderBook、AccountLedger 與 Stock 的既有單一狀態所有權不變；不得重播 tick、送單、撮合或結算。
- Career 不可取得 NPC 真實 Belief／Goal；本決策只涉及內部續跑資料。
- 本決策不定義玩家身份、PLAYER Belief、Attention 或其數值。

## Decision

### Phase 3B.8D.1：精確元件狀態 API

新增 `ActorBeliefEngine` 與 `LaoWangGoalDecisionCoordinator` 各自的 immutable、版本化 continuation state 與 restore API。狀態至少涵蓋：

- Belief owner 與政策設定；每個 key 的原始有號 score、首次觀察／最後 evidence／最後反證時間、最後 evidence category、依原順序保存的 contributors，以及 update／duplicate counters。
- Goal owner／symbol；目前與 terminal `ShadowGoal`；最多八筆原順序 evidence window；兩方向 cooldown；last candidate；support／contradiction streak；qualifying ticks；cross-direction stabilization；conflict／uncertainty counters；last evaluated tick、next Goal sequence、duplicate count 及同 tick cached evaluation。
- DTO 的容量與政策版本必須與現有 owner 一致。Restore 先驗證所有欄位、集合、時間及快取一致性，成功後才整批替換狀態。

3B.8D.1 僅提供記憶體狀態 seam；V2 場次繼續禁止 snapshot/save/restore。現有 V1 restore 語義與玩法行為不變。

### Phase 3B.8D.2：版本化 actor continuation 與存檔

採用獨立 snapshot schema 2，並在 envelope version 1 下版本分派。**此為條件式決策：** 只有狀態盤點、同一 capture 切面、projection 一致性、detached restore／recapture、generation-checked publish 與 seeded continuation evidence 全通過後，才可解除 V2 sticky 禁存。

#### Actor 狀態與 ownership

Schema 2 必須保存以下 Lao Wang actor 私有續跑狀態，不得以 V1 projection 反推精確值：

- 分開保存 model 與 actor V2-ever latch、actor runtime mode、belief active/requested mode 與各自 tick。Actor 與 Belief latch 必須都為 true 且相等；model latch 可獨立為 true 或 false。model-only latch 不支援 exact capture/restore；schema 2 DTO 建立後由 continuation validator 拒絕，且必須在 detached model 建立前 fail closed。
- D1 exact Belief／Goal continuation state、last observation tick、兩條 own-execution queue 的完整元素與原順序，以及會影響同 tick 決策或既有 projection 的 actor-local counters/cache。
- Goal-aware current/terminal Goal、progress、ordered history、T+1 pending CREATE、獨立 sequence、evaluation/record/risk ticks、risk assessment/cache 與 `RiskRecoveryPolicy.StateSnapshot`。
- NamedAgentRuntime compatibility current/progress/history、`goalAwarePath`、decision count、sequence、原始 `lastTerminalTick` 和 `compatibilityGoalHandoffActive`；共享 `LaoWangGoalLifecyclePolicy` 的 Goal、opposite evidence、progress/evaluation/termination clocks 與雙方向 cooldown。
- `LaoWangGoalShadowRuntime` 為獨立 coordinator；fresh V2→OFF 契約不能留下有效 GOAL_SHADOW 狀態，故 schema 2 必須驗證其狀態可合法為 inactive。若發現有效非空狀態，先擴充狀態契約並重開 ADR，不可丟棄。

其他 actor-local state 僅在證明不影響後續決策、V1 projection 或 recapture 後才可排除。其他 actor 與共用市場、RNG、委託、價格和帳務仍沿用其既有 owner，不建立第二份權威。

#### Capture、projection 與一致性

在既有鎖邊界取得一次 immutable actor state 切面，再由它產生或交叉檢查 V1 projection。比對同一 actor 的 actor runtime、Goal/Belief/Risk projection、nested queues、root pending、account/Goal ID、mode、tick、policy、cache、owner、數值及容量。V1 排序後的 root pending 依其既有 canonical multiset 語義比對；schema 2 精確 queue 按實際順序保存與 fingerprint。對 `lastTerminalTick` 等 lossy projection 依 V1 原有規則比對，不能當成 exact authority。

現有各 actor 子物件有各自 synchronized API。若不能證明所有 mutation 受共同 lifecycle lock 或相容的 owner 鎖序保護，就必須從同一 immutable detached 切面產生 projection，或拒絕 capture；不得以兩次 live read 假設原子一致。

#### Schema、相容性與 V1 來源 guard

- 曾啟用 V2 的 session（即使目前與 requested mode 都是 OFF）寫 schema 2；普通 session 繼續寫 schema 1。
- 建議新增版本化 `laoWangDepthV2Continuation` extension；V1 JSON writer 完全省略 extension，維持既有 payload shape。Schema 2 extension 欄位皆必填。
- 新版本可讀 V1 與 schema 2；舊版本在 envelope schema check 明確拒絕 schema 2。Envelope/payload schema、required fields、checksum、actor/mode 與重複 projection 必須嚴格交叉驗證；unknown、不完整或不支援版本 fail closed。
- V1 snapshot／fingerprint 維持原語義，不自動升級、不偽造 raw Belief state。增加 loaded-V1 session origin guard，同時涵蓋 model mode setter 與 actor direct request；schema 2 detached restore 使用內部 exact restore seam，不經 public mode-switch 路徑。

#### Fingerprint、restore 與解除禁存

Schema 2 semantic 與 continuation fingerprint 必須包含所有 exact actor state、queue/window/contributor order 與 cache，採穩定 canonical 欄位與有限數值表示；不含 object identity、session generation、UUID 或絕對儲存時間。Schema 1 clock/relative-age/RNG 規則維持不變。

Load 順序為：完整驗證 wire DTO → 建立 detached model → 以 exact seam 還原 actor state（不可先 lossy restore 再覆寫）→ detached recapture、fingerprint 與 object graph 關聯比對 → 持 root lock 驗證 expected generation → atomic publish。任一步失敗都保留舊世界並清理 detached model。Capture 入口仍在共同 lifecycle lock 內決定 sticky latch 與 schema；任何狀態缺漏、矛盾、非 quiescent 或 unknown 格式都 fail closed，不可降寫 V1。

解除禁存的工程證據至少包含：V1 舊檔 shape/讀取相容；舊 reader 拒絕 schema 2；exact state、同 tick cache、queue 順序、pending CREATE、risk、V2→OFF handoff 與 sticky latch round trip；schema/integrity/重複 projection 衝突 fail closed；seeded save/load 於關鍵後續 tick 的決策一致；stale generation 保留原 session。仍不得跑 gameplay replay、下單、撮合或結算來造出存檔成功。

## Alternatives

- 直接移除 V2 禁存：不採用。已知 V1 snapshot 會遺失 Belief 有號分數、Goal window 順序等狀態，可能造成靜默續跑分歧。
- 在 schema 1 加入 optional 欄位：不採用。舊讀取器忽略未知欄位，不能保證精確續跑。
- V2 切回 OFF 後改寫成 V1：不採用。sticky history、handoff、cooldown 或 queue order 可能已超出 V1 可表達範圍。
- 以 replay ticks 重建 actor state：不採用。會改變 tick/ownership 邊界，並可能重送委託、撮合或重複結算。
- 一次完成所有 V2 persistence：不採用於 3B.8D.1。Actor continuation 範圍尚未完整盤點，與元件內部精確狀態 API 混作一階段會擴大實作和回歸範圍。

## Trade-offs

- 分階段先建立精確元件狀態 seam，可直接測出目前 V1 projection 的資訊損失，且不改存檔、交易或 session ownership。
- 3B.8D.1 完成後，V2 場次仍不可存檔；要解除此限制，仍需完成 3B.8D.2 的完整 actor 與 schema 2 工作。

## Migration 與 Compatibility

- 3B.8D.1 不遷移任何資料，也不改 schema 1。
- 3B.8D.2 不自動改寫既有 V1 檔案；新 reader 保持 V1 原語義，舊 reader 在 envelope 明確拒絕 schema 2。版本未知、required field 缺漏、projection 不一致、checksum 失敗或 generation 過期時，restore fail closed 並保留現有 session。
- 若產品需要降版，V1 與 schema 2 存檔必須分開保留；不得把 schema 2 轉寫成缺少認知狀態的 schema 1。

## Rollback

- 回滾 3B.8D.1 只移除新 continuation DTO／方法與測試；V2 sticky 禁存保持不變。
- 回滾 3B.8D.2 必須恢復 V2 sticky 禁存，且保留既有 schema 2 檔案；不可把它們降轉成 V1。

## Reopen Trigger

- 改變撮合／帳務 ownership、鎖序、tick boundary、認知政策、V2→OFF 語義、schema 或 fingerprint 規則。
- 在 3B.8D.1 新增其他 actor、PLAYER attribution／Attention、UI 或 Persistence。
- 新發現任何未納入 D.2 的 Lao Wang 狀態會影響後續更新、Goal 決策、風險或委託。
- 發現 V2→OFF 可達的非空 GOAL_SHADOW state、任何反向鎖序、無法取得一致 capture 切面，或 loaded-V1 origin guard 無法涵蓋兩個 V2 request 入口。

## 後續 Phase 限制

- 3B.8D.1 僅修改 Belief engine、Goal coordinator、各自的新 continuation DTO、定向測試與 Phase 文件；不得接入 persistence。
- 3B.8D.2 的 actor state 清單、鎖序、wire mapping、projection consistency 或 seeded continuation 任一驗收未完成時，保持 V2 禁存，不得宣稱可跨 save/load 續跑。
- G-06 玩家身份／attention 規則維持獨立 Pending；此 ADR 不替代其產品決策。

## D2.2 validation-only 邊界增補（2026-11-04）

### Context 與現況證據

- `GameSessionPersistenceService.save()` 透過 `GameSessionRuntime.captureSnapshot()` 進入 `StockMarketModel.captureSnapshot()` 與 `GameSessionSnapshotService`，之後才 encode 並寫入 repository。
- V2 sticky guard 目前位於 model 的 capture lifecycle bridge，會在取得 OrderBook lock 前拒絕完整 snapshot；`RestoredWorldValidator` 又以 `restored.captureSnapshot()` 執行 detached recapture。因此此 guard 同時封鎖 D2.2 的 in-memory exact capture 與正式 save。
- D2.1 已完成 actor-owned immutable exact continuation seam 與 detached-only restore；獨立 Reviewer Gate PASS。D2.2 需驗證 schema 2 assembler／codec／restore，但 D2.3 前不得開放正式 V2 save/load/publish。

### Constraints

- 正式 session root、model、capture service、codec、restore/load、publish 與兩個 save overload 在 D2.3 前對 V2-ever session 維持 fail closed，包含目前已切回 OFF 的 V2 session。
- D2.2 的 schema 2 capture／codec／restore／publish 證據僅能走 validation-only 路徑，且必須共用 production schema 2 assembler、codec core、restore 驗證與 publish 核心；不得在測試自行拼出另一份 snapshot projection。
- validation-only 路徑不得使用 public `allowV2` boolean、system property、可傳入任意 callback 的 bypass，或僅依可變 detached flag 開放正式 route。
- 若跨 package bridge 無法維持 package-private，必須使用由 model 建立、綁定該 model 與當前持鎖執行緒、檢查 lifecycle/order-book/quiescent 狀態、並在呼叫結束即失效的 opaque capability；不得回傳或保存 capability。
- codec／repository I/O 仍在 gameplay lock 外；File repository 是 byte sink，不承擔 schema 或 V2 no-save gate。

### Decision

1. D2.2 不移除或放寬現有 public model/root snapshot capture gate；V2 sticky save/capture 支援狀態仍回報 unsupported。
2. D2.2 可建立受限 validation-only schema 2 路徑，供定向測試驗證同切面 capture、schema 2 round trip、exact detached restore/recapture 與 generation publish 的核心行為。此路徑須共用正式 assembler；優先採 package-private test bridge。跨 package 時只可使用符合上述條件的 opaque capability，不得增加一般 app caller 可直接呼叫的 V2 capture API。
3. Public codec encode/decode、formal restore/load、兩個 persistence save overload 與 `GameSessionRuntime.publish` 在 D2.3 前仍拒絕 schema 2/V2 continuation。D2.2 的 wire 與 publish proof 透過 package-private production core 和 test-source bridge 執行；正式 service 需在 codec/repository I/O 前 fail closed，repository 不作為安全邊界。
4. D2.3 才能在完成完整證據與獨立 review 後，將 validation-only route 接到正式 save/load/publish 並移除相應 V2 拒絕；不能因 D2.2 的內部 round trip 通過而提前宣告可存檔。

### Alternatives 與 Trade-offs

- 直接移除 model capture gate、只在 save service 檢查：不採用。會讓現有 public capture、codec 或其他正式呼叫端取得 schema 2，擴大繞過面。
- 用 public boolean、system property 或任意 callback 控制 bypass：不採用。測試設定可能洩漏到正式執行，且 callback 會在 gameplay lock 內執行任意程式。
- 由測試重新拼裝 projection：不採用。不能證明 production 同切面 assembler 正確。
- validation-only 核心增加少量封裝與測試 bridge 成本，但可在保留現有 V2 no-save gate 時，驗證未來正式路徑會共用的實作。

### Migration、Compatibility 與 Rollback

- V1 payload bytes/shape、fingerprints、decode/read 語義與正式 session 行為維持不變；D2.2 不開放 schema 2 檔案讀寫或正式 V2 publish。
- 回滾 D2.2 時移除 schema 2 DTO／core 與 validation-only bridge；既有 public V2 gate 與 D2.1 actor memory seam 保持不變。

### Reopen Trigger

- 無法讓 validation-only 測試與 production 共用同一 assembler/core，或 capability 可外洩、重用、由正式 save/load/publish caller 取得時，D2.2 保持 Pending。
- 若 D2.2 實作需要放寬任一 public capture/save/codec/load/publish gate、改變 V1 相容語義或改變鎖序，必須重開本 ADR，不得由 Implementer 自行決定。

## D2.2 support diagnostic ID fingerprint 增補（2026-11-04）

### Context 與現況證據

- D2.1 exact bundle 的 `supportState.snapshot.lastExecution.result.submission.orderId` 可能是 `UUID.randomUUID()` 產生的臨時 ID。`LaoWangRuntimeSupport` 只在執行證據 callback 記下它，capture/restore 原樣讀寫；後續 Goal、策略、Risk 與委託管理不依此診斷副本決策。
- 同一提交結果中的 order ID 另由 `RetailInvestorAI` 記錄為活躍限價單索引；該 bookkeeping 是 authoritative order lifecycle state，與 support diagnostic 副本是不同欄位責任。
- V1 semantic fingerprint 目前納入部分 ephemeral IDs，continuation fingerprint 會忽略部分 ID keys。此既有 V1 行為屬 frozen contract，schema 2 不可直接沿用其 `includeEphemeralIds=true` semantic 路徑。

### Decision

1. Schema 2 wire DTO 與 exact actor state 保留 `supportState.snapshot.lastExecution.result.submission.orderId` 原字串，detached restore 必須原樣還原。
2. Schema 2 semantic 與 continuation fingerprints 都不輸入上述唯一 diagnostic `orderId` 的字串值；仍輸入 submission/result 是否存在、accepted、failure reason、tick、intent、execution result、Goal 及其他非 ID 欄位，使 null/presence 與 gameplay-relevant data 可區分。
3. 此例外只適用上述完整欄位路徑；不全域略過 `OrderSubmissionResult`、所有名為 orderId 的欄位或所有 UUID 字串。OrderBook working orders、交易紀錄、帳戶／追蹤關聯的 authoritative IDs 必須保留於 wire、restore 與跨域 identity 驗證；schema 2 canonical fingerprint 以穩定 order sequence、tick、placement 與對應欄位表達可持續性語義，並維持原始 ID mapping 的獨立 restore 檢查。
4. 由於 diagnostic ID 被刻意排除於 fingerprint，exact restore 證據必須另外比較 source 與 recapture 的原始 ID／完整 actor bundle；不得只以 fingerprint 相等宣稱該欄 exact。
5. Schema 2 semantic fingerprint 採用不含 ephemeral ID values 的 canonical base；schema 1 semantic/continuation fingerprints 與 bytes 完全維持既有規則。

### Alternatives 與 Trade-offs

- 將 diagnostic UUID 原文放入兩種 fingerprint：不採用，獨立 seeded session 可能因隨機識別字造成 fingerprint 分歧。
- 從 wire 清空或 restore 時重造 UUID：不採用，違反 D2.1 exact memory capture/restore。
- 對全部 `OrderSubmissionResult` 或所有 UUID 全域略過：不採用，會遮蔽 authoritative order lifecycle identity。
- 保留 wire 原值但由 fingerprint 排除這個 diagnostic 副本，會要求額外 raw-ID equality evidence；這是保留 exact 診斷續跑與穩定 canonical fingerprint 的明確取捨。

### Compatibility、Rollback 與 Reopen Trigger

- V1 payload/fingerprint、正式 gate 與 runtime 行為不變；D2.2 仍是 validation-only，正式 V2 save/load/publish 仍待 D2.3。
- 回滾 D2.2 schema 2 fingerprint 時，schema 2 validation-only core 與其測試一併回退；若未來已存在正式 schema 2 存檔，不可無聲改變 fingerprint，必須另立相容／遷移決策。
- 若 Goal、策略、風控、委託管理、同 tick cache 或 projection 開始依 support diagnostic ID 查詢或決策，停止此排除並重開 ADR。新 actor 或其他 ID path 不自動沿用本例外。

## D2.2 detached recapture verifier 增補（2026-11-04）

### Context 與限制

- `GameSessionSnapshotRestoreService` 位於 `persistence.restore`，無法呼叫 `StockMarketModel` 內 package-private validation capture；D2.2 必須在正式 public raw capture gate 維持關閉時證明 exact detached restore／recapture。
- Java package access 無法在不搬移既有模組的前提下讓 restore package 成為 model package 的 friend。讓 capability 或 raw schema 2 snapshot 跨 package 傳遞會擴大存取面。

### Decision

1. 新增固定用途的 `StockMainAction.model.DetachedSchema2RecaptureVerifier.verify(StockMarketModel, GameSessionSnapshot)` 公開驗證器。它只接受 detached model 與 schema 2 source，內部呼叫 model package-private、lifecycle 鎖內檢查 detached/quiescent/V2 sticky 的共用 validation assembler，完成 schema validation、fingerprint 與排除 ID 的精確比對後只回報成功或固定類型失敗。
2. Verifier 不回傳或記錄 recapture snapshot、capability、fingerprint、ID 或其他 actual DTO 值，也不接受 callback、Supplier、predicate 或 bypass 參數。它只供 validation-only restore core 使用，不構成 raw V2 capture、save、load 或 publish API。
3. `RestoredWorldValidator` 的既有 public schema 1 Result/recapture 行為凍結；schema 2 由 package-private validation core 執行 graph 檢查並呼叫 verifier，只有驗證通過後才以 source fingerprint 建立 detached token。
4. public codec、restore/load、save、model/root capture 與 publish gates 維持 D2.2 原決策。此跨 package verifier 是本 phase 明列的固定接口；若需要任何 snapshot/capability 外洩、動態 callback 或 gate 放寬，停止並重開 ADR。

### Trade-offs、Compatibility 與 Rollback

- 固定 void 比對器增加一個 public validation method，但沒有 snapshot 或 capability 輸出。它不是同 JVM 惡意程式的隔離邊界；反射、byte sink 與反覆猜值的 equality oracle 不在目前 package API 防誤用承諾內。
- V1 bytes/fingerprint/restore/publish 不變。Rollback 移除 verifier 與 schema 2 package-private restore core；D2.1 exact actor seam 和所有正式 V2 gates 保留。

### Reopen Trigger

- 若驗證器無法只回報固定成功／失敗、detached 狀態不能在 lifecycle lock 下確認、或正式 app flow 可藉此取得 raw schema 2 snapshot／開啟 V2 persistence，D2.2 不得 Done，並須重開本 ADR。

## D2.2 detached ownership 與 commit 前驗證增補（2026-11-04）

### Context 與現況證據

- `DetachedRestoredGameSession.model()` 可在初次 recapture 後暴露可變 detached model；`GameSessionRuntime.publishLocked()` 目前只比對 token 中 source fingerprint，沒有在 commit 前重驗 live model。
- Public publish 在取得新 model lifecycle lock 前讀 V2 sticky latch；等待期間 root setter 可修改狀態。公開 token constructor 亦可包裝未設 V1-origin guard 的 model，並傳入 schema 3 snapshot。
- `LaoWangRuntime.beliefRuntime()` 公開 child；child `requestMode()` 與 `restoreContinuationState()` 只鎖 child monitor，model lifecycle lock 單獨不能阻止 mutation。
- Schema 2 detached restore 返回前會釋放 `RestoreValidationClock`；age-sensitive journal/order tracking recapture 因真實時鐘前進可與 source 不同。現有相關測試使用 fixed clock。
- `publishAtBoundary()` 在 token 消耗與 activation 後才建立 next generation／新 journal；generation overflow 可落入 precommit cleanup，卻留下已消耗且未提交的 candidate。

### Constraints

- D2.2 與 D2.3 前，正式 V2 capture/save/codec/restore/load/public publish 均維持 fail closed；V1 payload、fingerprint、restore 與時間語義維持既有相容性。
- 鎖序維持 root/runtime → old model lifecycle → detached token monitor → new model lifecycle → OrderBook；不得由 actor/child lock 反向取得 model lifecycle lock。
- 固定用途 schema 2 驗證不回傳 DTO、fingerprint、ID 或 capability，不接受任意 callback；commit 驗證至 swap 間不得暴露 model、執行外部 callback。

### Decision

1. Schema 2 detached token 只能由 restore package 非公開工廠在初次 graph/recapture 成功後建立；public constructor 不得建立 schema 2 token。提交前不得經 public `model()` 暴露 model/child alias，schema 2 的 `sourceSnapshot()`、`restoredFingerprint()` 與 `markPublished()` 也不得輸出 DTO 或提前消耗 token。跨 package root 取用只可用 root 私有建立、綁定 token/thread/publish、一次性且 `finally` 撤銷的 permit；permit 不得逸出。V1 token 的既有 public model access 保留。
2. Public publish 僅接受 schema 1，拒絕 schema 2、未知 schema 與 V2 sticky model。權威檢查在 new model lifecycle lock 內、commit 前執行。Restore package 建立的 schema 1 candidate 先在同一臨界區建立 loaded-V1 origin guard，再檢查 model 與 actor sticky latch；guard 與 child V2 restore 共用 child monitor，使 guard 前已置 V2 的 model 被拒絕，guard 後不得進入 V2。正式 V1 restore 語義不變。
3. Validation-only schema 2 publish 在 root、old model、token、new model 鎖序中檢查 generation/token/schema/detached/quiescent/latch，然後以相同 source、production assembler 與 graph validator 執行 exact recapture；提交前比對 fingerprint、projection，以及 fingerprint 不含但需原樣保存的 diagnostic submission ID、working order、transaction 與 order-tracking 對應。Schema 2 restore 建立的 candidate 在提交前由 restore core 獨占，不得有其他可達 model alias。
4. 僅 schema 2 validation-only token 持有同一 `RestoreValidationClock` lease 至 commit 前重驗完成。成功 swap 後、listener 或外部可觀察新 session 前釋放 lease；restore/publish 失敗、stale、overflow、dispose 均釋放。V1 仍在 restore 返回前釋放 clock；lease 不提供給 app 或 caller 指定時間。
5. `generation.next()`、新 session slot、journal 及其他可失敗準備須先於 activation/token consume。Swap 前失敗保留 old current/generation 並處置 candidate/lease；swap 後只走 postcommit cleanup，不回滾已發布 model。若 token consume 後仍有可能在 swap 前失敗，須提供 root-only precommit abort。

### Alternatives 與 Trade-offs

- 只把 gate／recapture 移入 lifecycle lock 不足，因公開 child mutation 不遵守該 lock。
- 對所有 model/actor/account/order-book owner 加 seal，或逐一持有所有 child monitor 至 commit，會擴大鎖序與回歸面，且容易漏掉新 owner；本增補採 schema 2 token 獨占、root-private permit 及固定用途重驗。
- 忽略 age-sensitive 欄位或弱化 fingerprint 會降低 continuation 證據；保留原比較並使用同一 validation clock。
- 這會增加內部 token/permit/lease 管理，但不改 schema wire 格式，也不開正式 V2 路徑。

### Migration、Compatibility、Rollback 與 Reopen Trigger

- 先封閉 schema 2 token/model 存取，再增加 commit-time recheck、clock lease 與原子清理；不遷移存檔。V1 wire/fingerprint/restore/time behavior 不變；自行建構 schema 1 token 在 publish 後受 loaded-V1 origin guard 限制。
- Rollback 一併移除 schema 2 token factory/permit/recheck/lease 與 validation bridge，保留 D2.1 actor seam 及所有正式 V2 gates；不得留下未封裝的半成品 schema 2 publish path。
- 若 model/child alias、DTO 或 permit 在 commit 前可由一般 app caller 取得，clock lease 無法在所有路徑釋放，新增 owner mutation 不受 ownership/lock 約束，或需改變 V1 wire/fingerprint/time/lock contract／放寬 public V2 gate，D2.2 維持 Pending 並再次重開 ADR。

### 後續 Phase 限制與 Narrow Acceptance

- D2.2 必須用定向證據涵蓋 post-restore mutation 被 commit-time verifier 拒絕、schema 1 publish 的 latch race/未知 schema、會前進 clock 下 age recapture、generation overflow/precommit cleanup 與 post-swap cleanup；V2 public routes 持續 fail closed。
- D2.3 仍須另行驗證並批准正式 V2 save/load/publish；本增補不處理 G-06 或原生 UI。

## D2.2 continuation progress 與 public capture race 複審增補（2026-11-04）

### Context 與 Current State Evidence

- D2.2 複審確認 Goal progress 有歷史快取語義：Goal 在決策階段終止後，`lastProgress` 仍保留當時 sample；同 tick OrderBook 成交可在 `POST_SETTLEMENT` 改變持股，但 terminal Goal 的 `onAfterSettlement` 不重算歷史值。
- Goal-aware 關閉且沒有新 compatibility Goal 時，`NamedAgentRuntime.currentGoal` 可為 null，而 `progress` 仍保留上一 Goal 的 progress。此值是續接歷史，不能強制視為 current account mirror。
- V1-compatible `GoalSnapshot.progress` 由同切面 settled account 重新投影；它與 exact actor cache 用途不同，必須維持 account-derived projection。
- Public capture 持有 model lifecycle 與 OrderBook lock，但 direct `LaoWangBeliefRuntime.restoreContinuationState` 只持 child monitor。若 sticky V2 latch 在 capture callback 內變成 true，單靠 callback 前的 gate 可回傳 schema 1 或 schema 2 public capture。

### Decision

1. 由共用 `GoalProgressEvaluator` 驗證 continuation progress。當前 Goal 為非 terminal 時，progress 必須具正確內部算術，並等於 captured settled account；terminal Goal 的 progress 必須符合該 Goal 與 progress 自帶的 settled-share sample，但可與目前 account 不同；current Goal 為 null 時允許保留自洽的歷史 progress。DTO prevalidation 與 detached runtime restore 共用同一規則。
2. V1-compatible `GoalSnapshot.progress` 繼續以同一 capture cut 的 account 重算，不以 terminal／historical actor cache 覆蓋。
3. `StockMarketModel.captureAtQuiescentBoundary` 在 capture callback 返回後、仍持有原 lifecycle／OrderBook lock 時重查 sticky V2 latch。若 direct child restore 在 callback 期間完成，public capture 失敗；若 latch 在第二次檢查後才改變，該 capture 線性化於 mutation 前，回傳的仍是完整 V1 cut。Schema 2 只能由原 validation-only capability 路徑回傳。
4. Schema 2 `STRIP_ALLOW_EMPTY` 欄位也必須拒絕 wire null，因其 DTO constructor 會將 null 正規化為空字串；只有 DTO 保留 null 的明確 nullable 規則可接受 null。V1 decode 不變。
5. D2.2 historical compatibility evidence 同時涵蓋 V1 payload bytes 與 semantic/continuation fingerprint provenance。沒有可追溯的變更前基線時均標為 PARTIAL，不用目前輸出偽造 historical golden。
6. 本節之前提及自行建立 V1 token 的敘述，以 D2.2 raw DTO／ownership 增補為準：`DetachedRestoredGameSession` constructor 現為 restore-package-only；public `model()` getter 仍保留其既有 V1 access contract。

### Alternatives、Compatibility、Rollback 與 Reopen Trigger

- 將 terminal cache 覆寫成 post-fill account 會破壞 exact same-tick continuation；拒絕 currentGoal-null historical progress 會拒絕 V2→OFF 無新 Goal 的合法路徑。僅對 current nonterminal Goal 要求帳戶同步。
- 在 child runtime 新增全域 model owner／鎖反向取得會擴大鎖序。本決策在既有 model → OrderBook → child 讀取順序下重查 sticky latch，並以同步控制測試覆蓋 callback 期間的 direct child mutation。
- Rollback 時保留 public capture pre/post gate；不得只移除第二次 latch recheck 而讓 V2 public capture 可達。V1 payload/fingerprint 計算與 actor progress projection 方式不變。
- 若 direct child mutation 可在第二次 latch check 與 snapshot linearization point 間改寫已捕捉 actor DTO，或 active nonterminal progress 與 settled account 在合法 `POST_SETTLEMENT` cut 不一致，D2.2 維持 Pending 並重開此決策。

## D2.2 raw DTO、post-settlement cache 與 order-tracking projection 增補（2026-11-04）

### Context 與 Current State Evidence

- Terra Max re-review 找到 schema 2 continuation 中 constructor 正規化造成的 wire 值遺失、dormant `NamedAgentRuntime` compatibility owner invariant 未在建立 model 前檢查、model-only latch 契約與 exact restore 不一致，以及合法 post-settlement Goal cache 被錯誤拒絕。
- Order age／placement tracker 在正常成交後可能暫留已離開 OrderBook 的 ID；舊 schema 2 capture 會因 orphan 直接失敗。V1 不保存 schema 2 exact tracking mapping。
- V1 `DetachedRestoredGameSession` 公開 constructor 可用既有 current model 建立 token，constructor 在驗證 publish 前就標記該 model detached。專案內直接建構呼叫只有 restore package 與 test-source bridge。

### Decision

1. Schema 2 codec 在 DTO constructor 前保留 wire canonicality。對會 trim/strip、以 default 取代 null 或把空文字正規化的欄位，明確檢查原始 node；真正 nullable 欄位仍允許明確 null。Schema 1 decode 行為不變。D2.2 已針對 BeliefSubject display label、compatibility actor/symbol、lifecycle currentGoalId 與 risk trackedGoalId 補 checksum-valid malformed-wire evidence。
2. 抽出無 model/account/clock/mutation 依賴的 `NamedAgentRuntime` exact continuation DTO validator，由 snapshot prevalidator 與實際 runtime restore 共用。Dormant compatibility state 的 Goal owner、symbol、active progress 與 next-sequence invariants 必須在 detached model 建立前成立。
3. Actor latch 與 Belief latch 都必須為 true 且相同；model latch 是獨立歷史欄位，可為 true 或 false。`(model=false, actor=true, belief=true)` 代表公開 actor direct request 的合法路徑；`(model=true, actor=false, belief=false)` 不支援並須於 prevalidation 拒絕。不得為放行 model-only 組合擴大 D1 seam。
4. `LaoWangGoalAwareRuntime.lastEvaluation.progress` 保留該 tick settlement 前的 cached evaluation；`lastProgress` 在 active nonterminal Goal 可重算時反映 settlement 後 account，但 terminal Goal 或已清除 current Goal 時可保留較早的歷史 sample。兩者可不同，必須分別保留與 fingerprint；validation 依 current Goal 狀態檢查：current nonterminal progress 須與 settled account 相符，terminal/historical progress 則按 Goal 與自身 sample 做內部驗算，不得以相等式覆寫兩個時間點語義。
5. Schema 2 live capture 只對 actor tracking map 做同 cut projection：existing same-owner working order 保留原 age/tick；tracker key 找不到 working order 時只從 schema 2 snapshot 省略；key 對到 foreign-owner working order 時 capture 失敗。不得 mutate live tracker 或補造 tracking。Wire/DTO validation 對 orphan 與 foreign-owner key 仍 fail closed；schema 1 capture/fingerprint 不變。
6. `DetachedRestoredGameSession` V1 constructor 改為 restore-package-only，阻止一般 caller 以 current model 任意包裝新的 detached token。既有 public token accessors 維持。專案以 app-internal 使用為相容性假設；外部 source/binary caller 不在 repo 內，若該 class 是承諾給外部使用的 API，必須重開此決策。此限制不宣稱可封住所有低階 public model lifecycle 組合；後續要保證任意公開 API 序列的 ownership，須另決定 root lease 或 opaque activation authority。

### Alternatives 與 Trade-offs

- 在一般 string deserializer 全域禁止 null 會破壞合法 nullable 欄位；故 schema 2 只按 record constructor 正規化契約列 canonical field rules，schema 1 仍使用既有 decode 路徑。
- 要求 model/actor latch 相等會拒絕合法 actor direct request；放寬 actor／Belief false 則與 exact actor restore 不符。分別保留三個 latch 並在 DTO boundary 明確核對。
- 將 post-settlement lastProgress 覆寫進同 tick Evaluation 會改變重入 cache 的行為；保留兩個不同時間點，接受 snapshot 多存一份語義有效進度。
- 把 live tracking map 就地清理會改變運行中的 owner state；將 orphan 排除限制在 immutable schema 2 projection，並讓 wire DTO 繼續嚴格拒絕 orphan。
- 全域 model ownership lease／child monitor 方案能涵蓋更多手動 API 組合，但會擴大 ownership 與鎖序；本 Phase 只封閉已證實的 public token-constructor alias，並記錄低階 API residual。

### Compatibility、Rollback 與 Reopen Trigger

- Schema 1 wire/fingerprint/capture、V1 public restore 行為及正式 V2 gates 不變；V1 token constructor 由 public 轉為 package-private 是唯一 API 可見度收緊，依本專案不對外發布 class 的假設採用。
- Schema 2 orphan filter 不改 live tracker。公開 restore-only Order API 可重用 terminal order ID；2026-11-05 使用者選擇保留現行 ID-keyed tracker alias 語義，D2.3 以 validation-only terminal A→同 owner／同 ID active B fixture 證明 capture／codec／restore 後的 tracking 值及後續管理行為一致。此語義不提供 tracker provenance，也不代表正式 V2 save/load/publish 已開放。
- Rollback 移除 canonical checks/DTO validator/cache rule/order projection 與 constructor visibility change 時，必須保留 public V2 save/load/publish fail-closed gates；不能把 schema 2 存檔降寫為 V1。
- 若發現外部 caller 依賴 V1 constructor、public low-level API 能違反 phase 所需 token ownership，constructor 限制仍未封住真實 route，或 schema 2 filter 改變 V1 行為，D2.2 停止並重開 ADR。

## D2.3 正式 Schema 2 save/load/publish 增補（2026-11-05）

### Context 與 Current State Evidence

- D2.2 的 schema 2 capture、codec、exact restore 與 generation publish 僅經 validation-only route；正式 V2 save/load/publish 仍 fail closed。D2.2 歷史 V1 payload bytes 與 fingerprint provenance 為 PARTIAL。
- `GameSessionSnapshotService` 與 `GameSessionRuntime` 目前以 `!isSnapshotCaptureSupported()` 反推 V2-ever；正式開放 V2 後，capture support 與歷史 sticky latch 必須分離。
- `GameSessionSaveCodec.inspect()` 僅接受 schema 1，`GameSessionPersistenceService.listSaves()` 以 inspect 建存檔清單。
- `GameSessionRuntime` 的 publish cleanup 未涵蓋可注入且仍能執行清理的 `Error`；reference swap 先於 generation／journal／research／committed 更新，因此不能只用晚設定的 `committed` boolean 判斷是否已提交。
- Schema 2 capture 目前會在 immutable projection 中省略找不到 working order 的 tracker key。Order restore API 可重用 terminal ID，若省略或誤配舊追蹤資料可能改變續跑。使用者已選擇保留 ID-keyed alias 語義；新增的 `GameSessionSnapshotSchema2TrackingProjectionTest` 以 validation-only codec／restore 證明 tracker age／placement tick 依 ID 延續，並驗證 restored active B 的後續管理。測試不證明原始 tracker provenance，也不測正式 V2 repository save/load/publish。
- Active event frame 保留啟動時的 immutable definition；schema 2 wire 只帶有限 frame 欄位，restore 依目前 definitions 重建。進行中 event 的舊 definition 與目前同 ID definition 不同時，checksum-valid 存檔可能改變角色反應。
- `DetachedRestoredGameSession` schema 2 token 已有 opaque ownership、single-consume 與 validation clock；正式路徑必須沿用，不能降成公開 model 的 V1 token。

### Constraints

- 保持 `POST_SETTLEMENT` 與既有 root/runtime → model lifecycle → OrderBook → actor 鎖序；codec 與 repository I/O 位於 gameplay locks 外。
- schema 1 payload、fingerprint、decode／restore 語義不變；V2-ever 即使目前 OFF 仍使用 schema 2。
- V1-origin guard 持續涵蓋 model setter 與 actor direct request；不得讓 V1 restored session 在 tick 0 進入 V2。
- 不重播 tick、下單、撮合或結算重建狀態；不暴露 NPC 真實認知。
- 本決策不新增 G-06 cognition／Attention 或 Event／News continuation。

### Decision

1. 正式 schema 2 路徑沿用 D2.2 assembler／codec／restore 核心，但以獨立的 V2-ever sticky latch 選 schema，不以 capture support 反向推論歷史狀態。Schema 2 capture 使用固定用途 assembler 與 model 建立、綁定持鎖執行緒、限時有效的 opaque capability；不可由 public 任意 callback、boolean、system property 或 validation-only bridge 繞過。既有 `StockMarketModel.captureAtQuiescentBoundary(Supplier<GameSessionSnapshot>)` public descriptor 保留為 `@Deprecated public final` fail-closed tombstone，呼叫即拒絕，不檢查 latch、不取得 gameplay lock、也不呼叫 Supplier；保留 descriptor 不代表保留 callback 行為。合法 V1 capture 改走固定 assembler 的無參數 model API。`StockMarketModel.captureSnapshot()` 與 `withSessionLifecycle(Supplier<T>)` 為 `public final`，避免 `GameSessionRuntime` 對 model subclass 的虛擬派送繞過；Schema 由固定用途 capture 路徑決定，並在 lifecycle lock 內以私有 sticky latch 核對回傳 DTO schema，不使用可覆寫的公開 latch getter。
2. Codec `inspect()` 與存檔清單支援 schema 1/2，檢查 envelope／payload schema 一致、格式、界限、metadata 與 checksum；unknown schema 明確拒絕。Inspect 僅提供 metadata 可讀性，不等於完整 decode、restore 或 publishability。
3. Schema 2 detached token 僅由完整驗證的 restore route 建立；保留 opaque ownership、alias 防護、exact commit-time recheck、single-consume、generation／research revision 檢查與 clock lease。不得改成可公開 model 的 V1 token。
4. 對可注入且 JVM 仍能執行 cleanup 的 `Error` 保留並重拋原錯，並完成可執行的資源清理。Swap 前維持舊 current slot、generation 與 research 狀態，dispose candidate 並釋放 lease；swap 後維持新 session，不回滾已提交狀態，完成一致更新與必要舊 session cleanup。Commit 判斷依實際 current slot 或等價一致 marker，不依較晚更新的 `committed` boolean。JVM 已無法執行清理時不承諾恢復。
5. 正式 schema 2 capture 若任一 age／placement tracker 項目無法在同一切面對應至同 owner working order，拒絕該次 capture/save、保證 repository 零寫入且不改 live tracking。此路徑 fail closed；不保證下一 tick 一定可存，因 actor 清理取決於其訂單管理路徑。
6. 正式 schema 2 capture 若 active event frame 的完整 immutable definition 與目前同 ID definition 不一致，拒絕該次 capture/save、repository 零寫入且 live event 不變。事件結束或 definition 恢復一致後才可存；不改 schema 或 V1 行為。
7. V1 provenance 僅依可信且可追溯的舊 reader、舊檔或權威來源判定。未實際執行舊 reader binary 時不得宣稱其拒讀已實測；缺少變更前 bytes 或 semantic／continuation fingerprint baseline 時持續標 PARTIAL，不以目前輸出冒充歷史 golden。證據不足可完成實作，但不得宣告完整 release Gate PASS。
8. 保留 restore-package-only `DetachedRestoredGameSession` constructor，依 app-internal 假設處理；外部 source／binary compatibility 未驗證。若發現正式外部 caller 依賴，重開決策。

### Alternatives 與 Trade-offs

- 只移除 capture／codec／restore／publish 版本 guard 不足以涵蓋 inspect/list、token ownership、Error cleanup 與已知 continuation 缺口，因此不採用。
- 將 orphan tracker 全部加進 schema 2 會改 wire、fingerprint 與資料量策略；本 Phase 選擇 fail closed，接受部分時點無法存檔。
- 自動清除 live tracker 或替換 active event definition 會讓存檔改變運行狀態，因此不採用。
- 把未知歷史相容性宣稱為完整通過會混淆現行 contract 與歷史證據，因此不採用。

### Migration、Compatibility、Rollback 與 Reopen Trigger

- 不改寫既有 V1 檔；新 reader 分派 schema 1/2，舊 reader 對 schema 2 明確拒讀；不得將 schema 2 降寫成 schema 1。Repository 維持 byte-oriented，不新增領域責任。
- Rollback 時關閉正式 V2 capture／encode／decode／save／load／publish，恢復 D2.2 validation-only 與正式 V2 fail-closed gates；保留已產生 schema 2 檔，不刪除或降轉。
- 若發現額外 decision-relevant state、無法形成同切面、反向鎖序、public API 可繞過 token ownership、必須改 schema／fingerprint、V1 語義變更或外部 constructor 相依，停止相關實作並重開 ADR。
- 即使本 Phase 通過，之後新增的 G-06 Attention／玩家候選、新聞傳播或角色解讀狀態不會自動納入存檔；其影響決策前須另定 exact continuation，否則維持 fail closed。

### Order ID 重用與 tracker provenance gate（2026-11-05）

- `OrderAgeTracker` 與 schema 2 actor continuation 目前只有 `orderId → age／placement tick`，沒有建立 tracker 時的 Order sequence。Fingerprint 以 capture 當下的 ID 對應到目前 working order sequence，無法證明 tracker 原本屬於該 sequence。
- `Order.restoreWorkingOrder()` 可建立 explicit-ID `NEW` order；OrderBook 對歷史 terminal ID 不保留全域唯一性。因此同 owner、同 ID 的 A→B 重用在 source-level 可達。使用者已選擇保留目前 ID-keyed alias 行為；新增 fixture 驗證 terminal A→同 owner／同 ID active B 的 validation-only capture／codec／restore 後追蹤與管理行為。
- 無法辨識 tracker provenance 不等於已證實存讀檔一定造成續跑分歧；live runtime 本身也以 ID 查 tracker，可能已將舊 tracker alias 到新 order。已接受語義是按 ID 延續資料，不宣稱識別舊／新委託。
- 正式 schema 2 save/load/publish 繼續 fail closed，直到完整 D2.3 release gate 通過。若未來要求辨識或防止 alias，須重開 Architecture Decision，重新定義 order identity、ownership/API、schema/fingerprint 與遷移，不得由 Implementer 自行補猜。

## Restore mutation guard 鎖序增補（2026-11-05）

### Context 與現況證據

- `LaoWangBeliefRuntime.restoreContinuationState()` 等子物件 restore API 是同步方法，先取得 child monitor，再呼叫綁定的 `StockMarketModel.assertRestoreMutationAllowed()`；後者會等待 model lifecycle lock。tick 與 capture 則先持 lifecycle lock，再取得相同 child monitor。這是靜態可達的反向鎖序；本次沒有宣稱已重現正式死鎖。
- `StockMarketModel.configureEliteBots()` 目前先取得 model `this` monitor，再進 lifecycle lock；`prepareDetachedRngTopology()` 已持有 lifecycle lock 後會呼叫該方法，形成另一組可達反序。`restoreDetachedCoreState()` 與 close/lifecycle transition 的 monitor 順序也須在實作 Phase 中核對。
- `KevinGoalCoordinator.runtime()` 可公開取得其 `NamedAgentRuntime`，但 `initializeKevinGoalCoordinator()` 尚未綁定 model-owned restore guard，與其他 model-owned actor runtime 的 authority 不一致。
- `LaoWangRuntime.requireLifecycleLock()` 已採 `Thread.holdsLock` 契約；此機制可作為非阻塞鎖序檢查依據，但不是獨立 restore 權限。

### Constraints

- 維持 root/runtime → model lifecycle → model `this`（如需）→ OrderBook／child monitor 的順序。
- Restore authority、session origin、root ownership、G-06 latch 與 detached token／publish 驗證語義不變；持有 lifecycle lock 不會單獨授權 restore。
- Schema 1／2 wire、fingerprint、capture 格式及正式 V2 fail-closed gate 不變；不新增 G-06 或 Event／News continuation。
- 不全面重寫一般同步查詢或 gameplay mutation；只修 restore authority 路徑及已證實的反序依賴。

### Decision

1. model-bound `RestoreMutationGuard` 使用非阻塞檢查：呼叫執行緒未持有 model lifecycle lock 時立即拒絕；已持有時才檢查既有 `RESTORING`、未 root-owned、未 retired、未 closed 及 G-06 policy 條件。`sessionDetached` 可在仍為 `RESTORING` 時成立，並非拒絕條件。Guard 不得從 child monitor 等待 lifecycle lock。
2. 正式 restore coordinator 在接觸任何 guarded child 前取得 lifecycle lock，並持有至對應還原 mutation 完成。Model-level 公開 restore 入口也必須先取得 lifecycle，再取得 model `this`、OrderBook engine lock 或 child monitor；不得以 guard 外移或 check-then-mutate 取代原子邊界。
3. 對 `configureEliteBots()` 調整為 lifecycle 優先；檢查 `close` 與 `restoreDetachedCoreState()` 等 model-level monitor 入口，避免持有 `this` 等待 lifecycle 或在拒絕時先部分改寫狀態。
4. 所有 model-owned child 對外可達前須綁定 owner guard，包含 Kevin continuation runtime。獨立建構、未綁 model 的測試物件維持既有 standalone 行為。
5. 未先持 lifecycle lock 的直接 child restore 呼叫改為 fail fast；正式 restore coordinator 與測試 fixture 必須使用合法入口。不得為了讓舊 fixture 通過而放寬 restore guard。

### Alternatives 與取捨

- 逐一為每個 child API 加 lifecycle→child wrapper 可提供直接呼叫便利，但需改動多個套件與同步方法；本次選擇 coordinator lifecycle lease 搭配 guard 的非阻塞持鎖檢查，保留較小責任面。
- 只把 guard 移出 synchronized 方法會留下 lifecycle 在檢查後轉換的競態，不採用。
- Atomic state/epoch 與在途 restore lease 可取代 intrinsic lock，但需新增 lease、轉換等待及重入語義，超出本次範圍，不採用。
- 僅靠 detached token 身分不能保護檢查至 mutation 完成的期間，不取代 lifecycle lock。

### Migration、Compatibility、Rollback 與 Reopen Trigger

- 先修 model `this`／lifecycle 反序，再讓正式 restore coordinator 取得 lifecycle 邊界，接著切換 guard 為 fail fast，最後補齊 model-owned child binding 及受影響 fixture。保持 restore cleanup 在既有 token／candidate 路徑。
- 來源相容性只收緊 model-bound child 的低階 restore-only 直接呼叫；正式 coordinator、獨立 standalone 測試物件與產品 API 不變。Schema 1／2 檔案、fingerprint、G-06／News latch 與 V2 formal gate 不變。
- Rollback 須整組回退 coordinator 與 guard 契約；不能只恢復 child monitor 內等待 lifecycle 的舊 guard 後宣稱鎖序安全。所有 capture/save/load/publish fail-closed gate 必須保留。
- 若有 model-owned child 無法在對外可達前綁定、仍存在 child→lifecycle 等待路徑、出現外部 caller 依賴低階 direct restore，或需要改變 restore authority、schema、fingerprint、publish ownership 或一般 gameplay mutation，停止並重開 Architecture Decision。

## Model bootstrap 與 child restore guard 安全發布增補（2026-11-05）

### Context 與現況證據

- L1 restore-lock Phase 的初次獨立 Terra Max Review 曾判定 **No Pass**；AC2 不成立，存在兩個初始化安全發布缺口。這是 follow-up 的歷史輸入；經 L2 bootstrap 修正與 L1 separate re-review 後，L1 AC1–7 已於 2026-11-05 判定 PASS。
- `StockMarketModel` 的公開建構式在 `initializeSimulation()` 建立部分 model-owned actors 後，才於 `bindAccountRestoreMutationGuards()` 批次綁定各 actor 的 `UserAccount` facade。若中途例外，`initializeSimulation()` 目前會捕捉並吞掉 `Exception`，constructor 仍可能返回可讀取的部分 model。呼叫端可由公開 actor getter 到達尚未綁 guard 的 account facade。
- `UserAccount` 的 `AccountLedger` 欄位為 private；model-bound restore 經由 `UserAccount.restoreState()` facade 先執行 facade owner guard，再委派至 ledger。未發現公開 ledger alias 或 model-owned restore 直達路徑；獨立建構的 `AccountLedger` 保持 standalone 行為。不得在 inventory 中描述為 ledger 自身綁有 model guard。
- `initializeBlackSharkRuntime()`、`initializeYongshengRuntime()`、`initializeKevinGoalCoordinator()` 與 `initializeLaoWangRuntime()` 目前先寫入可由 getter 讀取的 runtime 欄位，再綁 owner guard；volatile 欄位發布因此可能先於 guard 初始化。`initializeSimulation()` 是 public，並吞掉初始化例外，允許未來重試造成可觀察的初始化窗口。
- constructor 在 `initializeSimulation()` 返回後才建立 `technicalCalculator` 與 `marketEvents`；完整 constructor bootstrap 的失敗清理必須覆蓋這些資源及任何已建立 worker／callback，不可只包住 method 內部。

### Constraints

- 保留成功新場次的 gameplay、帳務、撮合、G-06／News latch、V1 payload、Schema 2、fingerprint 與既有 restore authority 語義。
- 保留 `public void initializeSimulation()` 簽章；不得假設 repository 內沒有外部 caller。初始化改為一次性；任何重複或重入呼叫都必須在 RNG、資源或 model field 改變前拒絕。
- 不能讓 `this`、尚未完成初始化的 child、callback 或 worker 在 bootstrap 完成前逸出。
- D2.3 正式 Schema 2 save／load／publish、G-06 及 News continuation gates 均保持 fail closed；此增補不提供 persistence continuation。

### Decision

1. 由 constructor 呼叫私有的一次性 bootstrap；public `initializeSimulation()` 保留二進位簽章，但對已開始或已完成 bootstrap 的 model 在任何狀態變動前 fail fast。禁止把公開重呼叫當作 live reset。
2. Bootstrap 任何階段失敗時，constructor 保留原始 cause、清理已建立的資源並失敗；不得吞例外後返回部分 model。清理涵蓋 constructor 全流程，包括在 `initializeSimulation()` 後建立的 event engine、已啟動 worker 與註冊 callback。不得在持有 lifecycle lock 時等待 worker；清理失敗不可遮蔽原始錯誤。
3. 各六類 model-owned `UserAccount` facade（main force、personal、market maker、retail、institutional、noise）必須在所屬 actor 可加入公開集合、getter 可達或 callback 可執行前完成 owner guard binding。一次性綁定責任由 facade 持有；其 private `AccountLedger` restore 只能經 facade owner guard 與 model lifecycle 邊界呼叫。最終全體批次 binder 不得重複綁定。
4. 四個 named runtime（Black Shark、Yongsheng、Kevin、Lao Wang）以 local variable 建立並完成設定與 owner guard binding，再寫入對外可讀欄位。`MarketAnalyzer`、`ScenarioEventEngine` 及其餘對外可達的 guarded child 也須盤點；任何 callback／worker 發布點都須證明 happens-before 與無未完成 owner escape。
5. 安全發布必須同時成立：guard 綁定發生於 child 發布之前，且取得 child 的執行緒能觀察 guard 寫入。volatile field publication 可用於 named runtime；actor/account collections 與 callback 需各自證明其發布邊界。將 callback 改為 volatile 不能取代先綁後發布。
6. 不重寫整個 object graph 的 transactional builder；只增加一次性 bootstrap 狀態、必要的 staged local child 建立／綁定／發布及確定的失敗清理。若需讓呼叫者觀察 staging model，停止並重開決策。

### Alternatives 與取捨

- 讓初始化失敗後保留部分 model，可維持舊式容錯，但違反「所有 model-owned restore mutator 都受 owner guard 保護」；不採用。
- 保留 public reinitialize／live reset 會要求重定義 callback、worker、帳務與 root publish 的生命週期，超出此修復；不採用。
- 把整個 model 改為先建完整 immutable graph 再一次替換，能提供更強原子建構，但會大幅擴大改動與相容風險；本次僅要求個別 guarded child 先 bind 再 publish，constructor 失敗時不讓 model 逸出。
- 只將 guard callback 欄位改成 volatile 可改善可見性，無法修正 child 已先被 getter／collection 暴露的發布順序；不可單獨採用。

### Migration、Compatibility、Rollback 與 Reopen Trigger

- Follow-up Phase 先盤點全部 constructor/bootstrap 資源及 actor／runtime／callback 發布點，再實作 one-shot bootstrap、guard-before-publication、例外傳播與資源清理；補 fault-injection 測試證明 constructor 失敗不返回部分 model，以及公開 initialize 重複呼叫在無副作用下拒絕。最後針對 named runtime 與六類帳戶證明綁定先於發布及合法 restore 仍通過。
- 成功 constructor 的既有行為與 `initializeSimulation()` 簽章維持；行為相容性明確收緊兩點：重複初始化由重建改為拒絕，初始化失敗由記錄後返回部分 model 改為 constructor 失敗。repo 目前未發現 constructor 以外的 source caller，但外部 binary/source caller 不能由此排除。
- Constructor 將改呼叫 private bootstrap，不再對 public、可覆寫的 `initializeSimulation()` 做 virtual dispatch；外部 subclass 若依賴在 base construction 期間 override 此方法，將不再攔截初始化。Base method 的 binary signature 保留，正常完成的 base model 呼叫它會 fail fast；若發現有相依子類，停止並重開 ADR，不能讓 virtual override 重新取得 bootstrap ownership。
- Rollback 可獨立保留 guard-before-publication 與 safe publication 修正。若回退 one-shot／失敗清理而恢復吞例外或可返回部分 model，已知未綁 guard 缺口亦隨之恢復；此時不得宣稱 L1 authority 安全，並須維持 D2.3 restore/publish 及其他受影響 persistence gate fail closed。
- 若外部使用者需要重複 `initializeSimulation()`／partial-model recovery、需支援 live reset、任何 child／callback 在完成前逸出，或無法證明 account collection／runtime field 的 guard happens-before，停止 implementation 並重開 ADR。

### 對後續 Phase 的限制

- 此 follow-up bootstrap Phase 已獨立 Review PASS；L1 restore-authority Phase 的 separate re-review 亦 PASS（2026-11-05）。L2/L1 PASS 不替代 D2.3 Gate 證據。
- D2.3 Schema 2 正式 release Gate 仍 Pending，AC11 歷史 V1 provenance 仍 PARTIAL。G-06／Event-News 的 session-latched persistence policy 不變，原生 UI acceptance 繼續延期。

## Model 繼承邊界與 bootstrap cleanup 增補（2026-11-05）

### Context / Current State Evidence

- `StockMarketModel` 非 final。`assertRestoreMutationAllowed()` 原為 public 且可 override；L2 將 account、Stock、Analyzer、event、named runtime 與 bot 的 guard 先 bind 後發布，但 method reference 仍對實際 subclass virtual dispatch。若 subclass 以 no-op 覆寫，model-owned child restore-only mutation 可繞過 lifecycle／session 檢查。各 actor 及 `model.core.OrderBook` 直接呼叫 `model.assertRestoreMutationAllowed()` 也有相同問題。此結論為 source 可達分析，不宣稱已動態重現所有路徑。
- Base constructor 尚未返回前，subclass 欄位尚未完成初始化。若 failure cleanup 對 model 呼叫可覆寫的 `close()`，或透過它 virtual dispatch 到 `stopAutoPriceFluctuation()`，subclass 可能不清理資源、觸碰未初始化欄位、吞掉或遮蔽原始失敗。
- L2 worktree 已改為 private `cleanupAfterFailedBootstrap`，直接關閉本 constructor 建立的 `OrderBook`，而非呼叫 model overridable lifecycle methods；其有效性依 bootstrap 僅以 `new OrderBook(this, clock)` 建立該欄位、constructor 無 scheduler／外部 callback escape 的既有 inventory。`OrderBook.close()` 本身會 shutdown 並可能等待 publication executor。
- Repository 目前的 `BlockingCaptureModel` 只 override snapshot clock；L2 測試 `LifecycleOverrideModel` override `close()` 與 `stopAutoPriceFluctuation()`；均未 override restore guard。不能由 repo scan 推定外部 subclass 不存在。

### Constraints

- L1 既定 owner guard：model lifecycle lock 的非阻塞持有檢查，以及 RESTORING、未 root-owned、未 retired／closed、G-06 policy 檢查均維持；鎖序仍為 root → model lifecycle → model／OrderBook／child，不可把 guard 改成 child lock 內等待 lifecycle。
- 保留 model 類別可繼承、正常 subclass 的其他 hooks、standalone child 行為、L2 guard-before-publication／happens-before、一次性 bootstrap 和 failure cleanup。所有等待 worker 的行為須在 lifecycle monitor 外。
- 此決策僅涵蓋 base model-owned guarded children 的 restore authority，不是對任意惡意 subclass／reflection 的全面隔離。Schema、fingerprint、session origin、G-06／News 和正式 persistence gate 不變。

### Decision

1. 將現有 `StockMarketModel.assertRestoreMutationAllowed()` 宣告為 `public final`；保持名稱、參數、返回型別、方法實作及 `StockMarketModel` 類別非 final。所有既有 method reference、model 內呼叫及 actor／OrderBook 的直接 model call 共用同一不可覆寫 guard。`final` 不取代 detached restore authority，也不單獨授權取得 lifecycle 的呼叫者。
2. Constructor failure 只能透過 private／非 overridable cleanup 路徑處理當時確實由此 constructor 建立的資源，不呼叫 model 可覆寫的 `close()`、`stopAutoPriceFluctuation()`、其他 overridable model lifecycle hook 或外部 callback。依目前 exact concrete `new OrderBook(...)` 及無 escape 盤點，可由 private helper 對該 constructor 自建的 OrderBook 執行 close；若日後改成可注入、可替換或先逸出的 OrderBook，須重開決策。
3. 保留最先的 constructor failure；cleanup 失敗作 suppressed／診斷，不能覆寫 primary failure。不得持 lifecycle 等待 OrderBook executor，不清理 process-wide logger 或其他 model 的資源。成功建立後，原 public close／stop 的 subclass 行為不因本決策改變。
4. 此增補擴充 L2 scope：先更新 L2 spec 的 authority caller inventory、受影響公開 extension contract、AC、測試、風險與 rollback，然後實作與獨立 review。L2 P1 修復與 review 通過後才回到 L1 re-review；D2.3、G-06／News persistence gates 不因此開啟。

### Alternatives / Trade-offs

- 僅以 private helper 綁 callback 仍留 actor／OrderBook 的 virtual direct call；若增加 public final／static bridge 或注入 private helper 至全部 actor／OrderBook，可避開修改舊 public 方法覆寫契約，但需更改跨 package contract／全部呼叫與 constructor，且舊 public virtual assertion 不再可靠，遺漏風險較大；本次不採用。
- 整個 class final、拒絕建立所有 subclass，會不必要破壞現有 capture / cleanup subclass 測試與全部外部擴充；不採用。僅在文件排除 subclass、實際仍讓其進入 API，無法滿足既有 model-owned child guard 契約。
- Constructor cleanup 呼叫 public `close()` 可減少少量重複，但會向未完成 subclass 派送，且可能無法保證資源釋放／原始 failure；不採用。private helper 依 constructor resource inventory 精確清理，代價是 future resource 新增須同步盤點。

### Migration / Compatibility

- 正常 base model 與未 override 該 guard 的 subclass 保留方法 descriptor 和既有呼叫；`BlockingCaptureModel` 與 `LifecycleOverrideModel` 均可繼續使用。但外部 source 若 override 此方法將無法編譯；已編譯的外部 overriding subclass 可能在載入／連結時失敗。descriptor 不變不等於 binary compatibility。若外部依賴被證實，停止並重開，不能暗自恢復 virtual dispatch。
- 驗證以 reflection 確認方法為 final、未覆寫 guard 的 model subclass 對 account callback 與 OrderBook direct restore 都在 lifecycle lock 外拒絕且狀態不變，並重跑合法 detached restore 與 snapshot capture subclass 的定向案例。不得撰寫無法編譯的 final override 測試或新增 production hook。
- 回退 final modifier 會恢復 subclass 動態繞過；回退時必須撤銷 L2／L1 authority PASS 並保留 persistence fail closed，除非先有等價且經審查的 non-virtual guard 替代。
- 發現外部 subclass 依賴 override、任何 model-bound restore route 未經 final guard、需要變更 origin／lock／schema，或要求把任意不可信 subclass 納入安全邊界時，停止並重開 ADR，重新比較 non-virtual bridge／injection 與 compatibility contract。

## D2.3 public capture authority closure 增補（2026-11-05）

### Context 與 Current State Evidence

- 獨立 AC2 review 發現原 public `captureAtQuiescentBoundary(Supplier<GameSessionSnapshot>)` 可在 lifecycle 與 OrderBook locks 內執行 caller callback，且僅在 callback 後重查 session latch，無法證明回傳 DTO 來自固定 assembler／同一 live model cut；這是 P1 capture-authority bypass。
- `GameSessionRuntime` 接受 `StockMarketModel` subclass，並經 `captureSnapshot()` 虛擬派送後把回傳 DTO 交給 persistence service；若 subclass override，固定 base capture 無法單獨封閉該 route。進一步 review 發現兩個 root capture overload 亦經可覆寫的 `withSessionLifecycle(Supplier<T>)`，subclass 可不執行 root 指定 action 而回傳 DTO，避開 final capture。repo 目前未發現這些 override，但外部 consumer/subclass inventory 未知。
- assembler 曾使用 public、可覆寫的 `hasLaoWangDepthV2EverBeenEnabled()` 選 schema；production V2 capture 仍 fail closed，但固定 schema 意圖不應依賴該可覆寫 getter。

### Constraints

- 維持 model lifecycle → OrderBook 鎖序、POST_SETTLEMENT capture、V1 wire／fingerprint／decode／restore 語義及所有 V2／G-06／News fail-closed gates。
- 不把整個 `StockMarketModel` final 化，不移除受信任的 clock/test subclass hooks，也不改其他 D2.3 AC。`withSessionLifecycle` 仍可執行 caller 提供的 action；final 只阻止 subclass 用 override 取代 root 傳入的 action，不宣稱消除所有 public callback。
- 同 JVM 惡意 subclass、reflection 或任意被覆寫的 assembler getter 不屬本增補提供的安全隔離保證。

### Decision

1. 保留舊 Supplier public descriptor 為 `@Deprecated public final` tombstone，立即拋出明確 `IllegalStateException` 子類；方法不得呼叫 Supplier、檢查 latch 或取得 lifecycle／OrderBook locks。這維持一般舊呼叫點的 linkage，不承諾 callback 執行行為相容。V1 caller 必須使用無 callback 的 `StockMarketModel.captureSnapshot()` 固定路徑。
2. 將 `StockMarketModel.captureSnapshot()` 與 `withSessionLifecycle(Supplier<T>)` 設為 `public final`，阻止 `GameSessionRuntime` 的兩個 capture overload 及其他 session-root route 對 subclass 的 lifecycle/capture 虛擬派送覆寫；保留 model 類別及其他既有 hooks 可繼承。`withSessionLifecycle` 的 method descriptor、方法體與鎖序不變。
3. 正式 V1 capture 與 validation-only Schema 2 capture 各經 model 簽發、owner／thread／lock／boundary 綁定且限時有效的 capability 進入固定 assembler，並於 finally revoke。Schema selection 依 capture entry 的固定語義，不讀可覆寫 public latch getter；返回前在持 lifecycle lock 下以 model 私有 sticky latch 比對 DTO schema，不匹配即拒絕。
4. 維持 D2.3 正式 Schema 2 save／load／publish、G-06 與 News continuation fail closed；此修補不代表其他 AC 完成或 release gate 開啟。

### Alternatives / Trade-offs

- 直接刪除 Supplier descriptor 可移除舊方法，但會額外破壞一般 caller source／binary linkage；保留 tombstone 只降低此種 linkage break，不保留執行行為。
- 繼續執行 Supplier 後驗證 DTO 無法證明 DTO 由固定 assembler 及同一 model cut 產生，也會在 gameplay locks 內執行任意程式，因此不採用。
- 僅 final 化 `captureSnapshot()` 並留可覆寫的 `withSessionLifecycle`，root 可被 subclass 略過指定 action；只改 runtime capture 會留下共用 root lifecycle authority 在 publish／其他 route 的相同問題。把全 model final 化則不必要破壞其他擴充點。

### Migration / Compatibility

- 必須盤點可見 repo callers；舊 callback caller 遷移至無參數 fixed capture。外部依賴未知。覆寫 `captureSnapshot()` 或 `withSessionLifecycle(Supplier<T>)` 的外部 subclass 可能 source／binary 不相容，須明確揭露且不以 repo 無命中宣稱外部相容已驗證。
- V1 payload、fingerprint、decode／restore 契約不變；AC11 歷史 V1 provenance 仍維持 PARTIAL。

### Rollback / Reopen Trigger

- 不可回滾為可執行任意 Supplier 的 capture API。若移除 `withSessionLifecycle` final 且無等價 non-virtual runtime route，必須停用受影響的 runtime capture/save（包括 V1）並撤銷 AC2 PASS；單靠 V2 gate 不足，因 override 可直接回傳 DTO。V2／G-06／News 原 gates 仍保持 fail closed。若需回退 final modifier，先提供等價且獨立審查的 non-virtual authority boundary。
- 發現正式外部 callback／override 相依、需要支援不可信同 JVM subclass、改變鎖序、schema、fingerprint 或 V1 行為時，停止並重開此決策。
