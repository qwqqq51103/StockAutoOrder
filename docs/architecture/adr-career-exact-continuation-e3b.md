# ADR：Career E3B Exact Continuation Owners 與一致擷取

## 狀態

已採納，作為 E3B 子 Phase 的架構邊界。2026-11-14 依使用者核准重開，新增 E3B.3 `PLAYER_LIMIT_ORDER` history owner 與 joint reservation addendum；此 ADR 不開啟 Career 正式 capture、save、load、restore 或 publish，production `CareerStorageCapability` 繼續為 `UNSUPPORTED`，直到 E3C 通過。

## Context

E3A 已完成目前 active owner 的 mutation-admission source crosswalk、capture admission 邊界與 storage `UNSUPPORTED` preflight，並以 `DONE_WITH_RESIDUAL_RISK` 收尾。這些工作不代表存在可完整重建 Career 的資料框架。[E3A.12 closeout](../implementation/PHASE_3B_10_E3A_12_PARENT_GATE_ACCEPTANCE_CLOSEOUT.md) [E3A persistence ADR](adr-career-persistence-e3a.md)

現有多個資料 owner 只保留 bounded history，例如 `TransactionJournal`、OrderBook public activity 與 root public-intelligence journal。已淘汰的玩家成交、公開事實或研究來源無法從目前 snapshot 回補；新 Career 必須從第一個相關 mutation 前接上所需的完整歷史 owner。`PlayerHypothesisId` 與部分 evidence identity 綁 session generation，不能直接作跨 generation 的 continuation identity。[Career owner inventory](career-continuation-owner-inventory.md) [PlayerHypothesisId.java](../../StockMainAction/src/main/java/StockMainAction/application/research/PlayerHypothesisId.java) [PublicMarketActivityJournal.java](../../StockMainAction/src/main/java/StockMainAction/model/core/PublicMarketActivityJournal.java)

E3A 的 `CareerCoreCaptureFrame` 是 OrderBook／sequence／account 的局部機制 probe，不是完整 continuation，不得送入 E3B frame 或 persistence。E3B 需要新的 Career 專屬 identity、history owners、revisioned immutable DTO 與 all-owner 一致擷取；E3C 才負責 strict storage、trusted restore/publish 及 durable close checkpoint。[E3A/E3B/E3C boundary](adr-career-persistence-e3a.md#phase-closure-boundary)

## Current State Evidence

- `TransactionJournal` 為 bounded owner，淘汰超出保留量的舊成交；其現況見 [StockMarketModel.java](../../StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java)。
- OrderBook public activity 有固定 bounded capacity，並保存 drop/completeness 訊號；見 [PublicMarketActivityJournal.java](../../StockMainAction/src/main/java/StockMainAction/model/core/PublicMarketActivityJournal.java)。
- Root public intelligence 由 simulation tick 後產生，具有 bounded state、transition history 與 depth predecessor cache；見 [GameSessionRuntime.java](../../StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java) 與 [SimulationOwnedPublicIntelligenceJournal.java](../../StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java)。
- Research hypothesis/evidence identity 有 generation 綁定；跨 generation continuation 需要穩定 identity adapter，而不應放寬既有 stale-command 防護。
- `StockMarketModel.createCareerSession()` 先回傳 model，`GameSessionRuntime(StockMarketModel)` 才建立 root-owned research/intelligence owners 並 claim root；model 建構及 `bootstrapOnce()` 會先建立 stock、帳戶與 actor。因此「tick 為零」不能證明可信歷史起點。[GameSessionRuntime.java](../../StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java) [StockMarketModel.java](../../StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java)
- 現有 core capture seam 要求 quiescent tick，且在 `careerCloseInProgress` 時拒絕；它不能直接充當 E0-7 逐筆撤單 checkpoint。該 close-specific seam 留 E3C。
- 已採納的容量／歷史初值為 encoded save 128 MiB、decoded content 256 MiB、最近 30 個交易日保留詳細歷史；更早、且明確合資格的重複 quote/depth 每 60 logical ticks 彙整。這些值沿用既有決策，不在本 ADR 重定。

## Constraints

- 保留 E3A capture 鎖序：`root lifecycle → model lifecycle → model orderBookLock → OrderBook.engineLock → account exclusive → ledger monitor`。唯一 close-path shared-lease re-entry 例外見 E3A persistence ADR addendum；不得把兩種 account lease 混用。
- 不改 V1/V2 wire、fingerprint、舊 publish contract 或 G-06／News latch。
- 不以 test snapshot、bounded journal、UI projection、空列表或 E3A probe 代替 authoritative continuation。
- Career DTO 含 NPC 私有狀態，只能留在內部 capture/persistence boundary；不得由一般 Career query 或 UI projection 取得。
- E3B 不接正式 repository/service，不寫正式 slot，不 publish，不 restore；Career storage capability 維持 `UNSUPPORTED`。
- 只有可正面證明未被研究引用、未供 actor 決策且非重要語義事件的資料可進行核准摘要；來源或引用狀態未知時保留原始資料並讓後續 save preflight 拒絕超限。

## Decision

### 1. 穩定 Career 與歷史 identity

- 每個新 Career 建立一個獨立 `CareerId`（UUID）；它不消耗 gameplay RNG。Session generation 仍負責 stale-command rejection，兩者用途不得混用。
- Research identity 使用 `(CareerId, research sequence)`；事實與歷史 identity 使用 `(CareerId, producer kind, stable producer instance, producer sequence)`。各 producer 保存 next/high-water sequence，不回用序號；可逆階段若序號耗盡，拒絕後續 mutation。
- 將 generation-bound 的當前操作 handle 經內部 adapter 對應至穩定 identity；正式 command generation 與權限檢查維持現行語義。E3C restore/publish 更換 generation 時，穩定 identity 不變。
- 原始 order/transaction IDs 保留為資料欄位，不假定跨 Career 永遠唯一。`OrderAgeTracker` 維持已採納的現行 ID 對應語義。
- 現有場次若無法證明從第一個相關 mutation 起有連續覆蓋，標記 `INCOMPLETE` 並拒絕完整 frame；不得從 bounded history 猜補。New Career 的 identity/history owners 須在首個相關 mutation 前安裝。Model 在 root claim 前可運作，因此必須直接記錄該期間是否有未涵蓋 mutation；不得只憑 tick 為零推定完整。
- 唯一 trusted fresh-start API 為 `GameSessionRuntime.createCareer(...)`：runtime 內部建立 Career model、`CareerId` 與 origin owner，完成 root claim 後才回傳 runtime，不外露 claim 前的 model/root。該路徑使用私有建構、一次消耗的 origin capability，綁定 exact model、CareerId、建立 thread 與該次 root claim；於 root→model 鎖內消耗，失敗即撤銷。不得用 public boolean 或 caller callback 冒充可信起點。
- 既有 `StockMarketModel.createCareerSession()` 及接收外部 model 的 public runtime constructors 保留原有用途與 gameplay contract；透過這些路徑進入的 Career 一律標記 `UNKNOWN/INCOMPLETE`，即使 `timeStep == 0` 也不升級。Trusted origin 只證明建立過程未外露，**不證明所有 history owners 已完整**；在後續 history owners 接齊、bootstrap effect 清冊確認無漏後，coverage 才可標成 complete。E3B.1 本身不得開 full frame。

### 2. Owner manifest 與 immutable DTO

Career 專屬 envelope 使用獨立 schema revision 與固定 owner manifest。每個 owner 項目包含 owner kind、stable instance ID、DTO revision、capability state 與 immutable body。只允許明確 `PRESENT` 或已核定 `DISABLED`；缺漏、重複、未知 revision、未知 capability state 或不支援狀態均 fail closed。`null`、空集合或 absence 不得代表 disabled。

完整 owner manifest 至少需涵蓋：

- Career identity、day/phase、logical tick、clock epoch/zone、close state 與 root pacing。
- Stock、analyzer、indicator/candle；OrderBook queue/sequence/order age；所有 participant account/ledger/reservation；transaction journal/attribution。
- 所有 gameplay RNG streams 與各 stream state。
- Root public intelligence、transition sequence、bounded state、depth predecessor cache、history completeness/drop state。
- PlayerResearch、hypothesis/evidence links、stable IDs、revision 與 next IDs。
- G-06 config/candidates/raw evidence/sequences/high-water/attention/idle/decay clocks/per-tick weights/pending effects。
- 所有實際可切換 NPC modes 的 Goal/Belief/Risk/Memory/cadence/strategy/pending state；不得只保存畫面投影或測試 snapshot。
- 明確的 Career Event/News disabled-policy revision。日後啟用 News/Event 時，必須先有新 owner DTO/revision 與對應 gate。

各 owner 子 Phase 必須先列出 exact fields、revision、mutation/capture boundary、restore authority、cross-owner invariants 與不支援時的拒絕條件。某欄位清冊未完成時，該 owner slice 保持 Pending，不宣稱 full continuation 完成。

### 3. 歷史 owners、完整性與容量

- 玩家委託/成交、研究及引用、每日摘要、重要公開痕跡與其他核定保留資料，由其 authoritative OrderBook/model/root owner 記錄；不能以非同步 UI listener 補錄。
- 每個歷史 producer 保存 coverage start、sequence/high-water 與 completeness/drop state。必要紀錄必須在 bounded source 淘汰前進入 authoritative owner。
- 相關動作在可逆階段先準備必要容量。若已提交成交後的歷史發布失敗，沿用 committed-publication failure 的 freeze 語義，不得聲稱交易回滾或盲目重送。每個無法在 commit 前準備完成的 producer，需在子 Phase 明訂 post-commit failure/freeze 邊界；結果不明即禁止完整 frame。
- 每 60 logical ticks 摘要只適用於可正面證明未被研究引用、未供 actor 決策且非重要事件的重複 quote/depth。摘要保存來源、時間區間、筆數、首末與極值，並標示為摘要；引用或供決策資料不因容量壓縮而消失。
- 保留玩家明確刪除假設的操作語義；容量與時間到期不得自行刪除仍存在的研究或證據。若引用完整性未知，保守保留來源。
- 最近 30 個交易日保留詳細歷史；其前的合資格資料依採納規則摘要。若完整 frame 超出 128 MiB encoded 或 256 MiB decoded 限制，E3B 內部 frame validation 或未來 E3C save preflight 必須拒絕，不得丟棄上一有效資料。

### 4. 一致擷取與 E3C 邊界

- Root 先核對當前 generation、CareerId、day/phase/tick、coverage/completeness、無 in-flight admission 與無權威發布失敗，並持有既有 root/model lifecycle 邊界。
- 在固定 E3A 鎖序下建立一次性、thread/model/book/generation 綁定的 full-capture authority。固定 OrderBook 方法於 `engineLock → account exclusive` 下複製 book/sequence/all accounts；其他 owners 使用固定 typed capture 方法。不得把任意 `Supplier`、外部 callback、UI 或 mutable alias 帶入鎖區。
- E3B 自行建立完整 Career frame；可重用已驗證的純轉換器，但絕不轉交或包裝 E3A `CareerCoreCaptureFrame`。
- Frame completion 前驗證 owner manifest、mode/revision、ID/references、book/account/reservation、journal/history completeness、RNG streams、logical tick 與 cross-owner invariants。失敗只丟棄 frame，不重播 tick、撤單、帳務或 RNG 來補。
- E3B 只新增內部驗證／容量測量路徑，不連正式 repository、service、restore、publish 或一般玩家 query。
- E3C 另行定義並驗證 trusted Career publish、Windows strict durability、restore generation 與 `CLOSE_PENDING_START`/逐筆撤單 checkpoint。現有 quiescent capture 因 `careerCloseInProgress` 拒絕，不能授權 close 中擷取。

## Alternatives

- **延用 bounded journals/snapshots：**無法回補已淘汰的成交、公開事實與研究來源；拒絕。
- **以畫面投影或 test snapshot 作 frame：**缺少 G-06 clocks、NPC 決策及下一次決策所需狀態；拒絕。
- **由單一 root history writer 在 OrderBook callback 同步補錄：**可能在 engine lock 下反向取得 root lock；採 authoritative owner-local history、在 capture 時按固定鎖序組 frame。
- **未知來源預設可壓縮：**可能丟失角色決策依據；未知即保留，接受較高記憶體／容量壓力。
- **將 E3A core probe 當完整 frame 起點：**違反既有 persistence ADR 的 probe 邊界；拒絕。

## Trade-offs

完整歷史與穩定 ID 增加 owner-local mutation、容量預留和 schema revision 工作；好處是可以發現並明確拒絕資料缺口，不會把 bounded diagnostics 偽裝成可續存狀態。Unknown history 無法自動修復；新場次需要更早安裝 owner。若無法在安全邊界保留必要事件，相關 Career mutation 可能需 freeze 或拒絕。

## Migration

1. E3B.1 新增唯一 trusted `GameSessionRuntime.createCareer(...)` root factory 與私有 one-use origin capability，建立穩定 identity／origin marker，明訂 model 建立、`bootstrapOnce()` 至 root claim 的覆蓋與 failure cleanup；其他 Career entry routes 維持 `UNKNOWN/INCOMPLETE`，且不提供 complete frame。
2. 逐一將 Career 歷史 owner 接到權威 mutation 點，保存 coverage、sequence 與 failure state；先處理委託／成交，再接研究、公開事實與每日摘要。
3. 依 owner inventory 為 stock/account/order/RNG/research/G-06/NPC/intelligence/Event-News disabled policy 建立 immutable DTO、revision、field manifest 與 validator。
4. 新增 all-owner typed capture、跨 owner invariant、history completeness 與容量檢查；僅供內部驗證。
5. E3C 獨立完成 strict backend proof、trusted restore/publish、close checkpoint，通過前所有 Career persistence operation 繼續拒絕。

## Compatibility

既有 Legacy/Sandbox runtime 行為、generation-bound public commands、舊 `StockMarketModel.createCareerSession()` 與外部 model runtime constructors、V1/V2 bytes、fingerprint、repository fallback、G-06/News latch 與 `OrderAgeTracker` 現行 ID 語義不變。只有新 trusted factory 宣告 fresh lineage；其他舊 Career entry paths 保持可玩但標記 `UNKNOWN/INCOMPLETE`。穩定 ID 是 Career 內部身份，不放寬舊 API 的 stale generation 檢查。E3B 不讓一般 Career API 取得 full frame 或 NPC truth。

## Rollback

停用新 trusted factory、origin capability、穩定 identity 與 E3B 內部 frame path；新舊 Career entry 皆不取得完整 capture eligibility，Career persistence 保持 `UNSUPPORTED`。不得刪除、改寫或降版既有 V1/V2 slot，不解除 G-06/News latch，也不改 Legacy/Sandbox continuation semantics。若回退前的 Career 記錄已存在覆蓋缺口，保留 `INCOMPLETE` 狀態並拒絕完整 capture。

## Reopen Trigger

新增可變 owner 或跨 thread 歷史 producer、改變 root/model/book/account 鎖序、讓 full frame 外流、啟用 Career News/Event、允許 branch saves、改變 history-compression eligibility，或 E3C 要求 close 中擷取時，重開相應 ADR。若子 Phase 發現新的 owner、既有 mutation 無法在 authoritative source 保留、或無法在容量限制下證明完整性，也必須更新本 ADR 與 owner inventory。

## 後續 Phase 限制與 Open Questions

- 本 ADR 不宣稱 owner manifest 的每一欄已完成 source-level field inventory；actor/G-06 決策輸入清冊由對應 owner Phase 完成後才能標 Done。
- 必須確認 model 建立至 root claim 的實際呼叫鏈，為 pre-root mutation 建立明確 coverage 判定與失敗清理；tick 為零不等於無 mutation。
- 完整歷史於核准容量內的 20–30 日 workload 尚無證據；超限只能拒絕，不能臨時刪除玩家研究或角色依據。
- Career News source/frequency、PRE_MARKET publication contract、角色推測初值及其他 E4 玩法值仍是獨立產品決策，不由本 ADR 猜定。
- Career close-specific checkpoint 不在 E3B 內；由 E3C 單獨設計與驗收。

## Addendum：Career 玩家已提交成交歷史與結算前預留（2026-11-14）

### 狀態

`ADOPTED`。本附錄只核定新 trusted Career 的玩家參與成交歷史 owner、成交前容量準備與 settlement outcome unknown 邊界；不開啟完整 frame 或 Career persistence。accepted/cancelled/rejected player limit order events 由 2026-11-14 的 E3B.3 addendum 獨立核定。

### Context 與 Current State Evidence

- `TransactionJournal` 是 `StockMarketModel` 私有的 1,000 筆 bounded journal；它會淘汰舊交易，不能證明完整 Career 歷史。`PlayerTradeHistoryFacts` 只有 100 筆當前查詢窗口，也不是續存 DTO。
- 每筆實際成交由 `OrderBook` settlement/commit 路徑產生，之後經 `recordTransactionActive()` 與一次性 exact transaction publication scope 呼叫 `StockMarketModel.addTransaction(...)`。一般 limit/market partial fill 逐筆處理；FOK 先批次 settlement，再依序 publication。
- Career 的 `AccountLedger` 在寫入帳戶數值後才建立 audit record。若 `settleTrade(s)` 在回傳前拋出，呼叫端僅從例外不能證明未提交。現有 FOK Career catch 會在此例外後釋放 initiator reservation；此異常窗口由 source inspection 發現，尚未動態重現。
- 對應證據：[TransactionJournal](../../StockMainAction/src/main/java/StockMainAction/model/core/TransactionJournal.java)、[StockMarketModel](../../StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java)、[OrderBook](../../StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java)、[AccountLedger](../../StockMainAction/src/main/java/StockMainAction/model/account/AccountLedger.java)。

### Constraints

- OrderBook 保持撮合與提交 authority；不改成交價格來源、已成功成交順序或一般 observer 通知語義。
- 保留既有 root/lifecycle → model lifecycle → OrderBook engine → account exclusive → ledger 鎖序。新預留操作不得向 root 取鎖、取得額外等待鎖、執行 callback 或 I/O。
- `TransactionJournal`、attribution、E3A core probe 與玩家 query projection 保持既有用途，不作 Career 完整歷史來源。
- 只有新 trusted Career 安裝本 owner。舊 public Career factory 與外部 model constructors 維持 `UNKNOWN/INCOMPLETE` 和原有 gameplay 行為。
- Career persistence capability 維持 `UNSUPPORTED`；此 Phase 不提供 save/load/restore/publish。

### Decision

1. **Owner 與 bootstrap 覆蓋：**新增 model-private Career committed-player-trade history owner。`GameSessionRuntime.createCareer(...)` 在建立 model 前建立私有建構、單次、綁 issuing thread 與 CareerId 的 bootstrap permit。受限 model factory/constructor 消耗 permit，並在 `bootstrapOnce()` 前安裝 owner；root claim 再核對 permit 與 exact model。其他 entry 不安裝此 owner，既有場次不得回填升級。
2. **History 身分：**每筆實際成交只要玩家在買方或賣方任一側即記一筆；若兩側身份都符合，保留兩側旗標但不重複記錄。穩定識別採 `(CareerId, producer kind, stable producer instance, producer sequence)`；原始 transaction ID 只作資料欄位，不當跨 Career identity。producer sequence 單調、不回用，僅在 settlement 已確定成功後發出。
3. **預留狀態與時點：**owner 管理 `PREPARED`、`SETTLED`、`PUBLISHED`、`RELEASED`、`IN_DOUBT`。每筆 ordinary fill 在 `settleTrade` 前準備足夠 slot/容量；FOK 在 execution plan 完整成立後、發起方凍結資產及 `settleTrades` 前，為整批玩家成交一次預備。預留只保證容量與可用序號，不提早發出 producer ID。OrderBook 持有只綁 exact model/book 的受限 capability；engine lock 內只做 owner-local 非阻塞預留及 receipt 純檢查，不再次取得 account lease。
4. **發布與完整性：**確定 settlement 成功後才發 sequence。經既有 exact transaction scope，由 `recordTransactionActive → addTransaction` 同步補齊 immutable typed record 並標記 `PUBLISHED`。只有能證明尚未提交的 reservation 可以 `RELEASED`。若已提交後 publisher 失敗，使用既有 committed-publication freeze，history coverage 設為 incomplete，不回滾、不盲目重送。
5. **資源不足：**在確定未提交時，若不能預留容量或下一 sequence 已耗盡，拒絕該 fill；FOK 全批零成交。逐筆撮合已有確定成交前綴時，停止後續 fill，依既有順序發布前綴並保留 partial 結果。完整 frame 超限仍依既有 128/256 MiB gate 拒絕，不把該 save 上限臆定為獨立成交紀錄配額。
6. **Settlement outcome unknown：**任何 Career settlement 例外若沒有契約證明尚未提交，標記獨立 `SETTLEMENT_OUTCOME_UNKNOWN` failure，保留未決 reservation、設 owner/lineage coverage incomplete、停止後續 Career admission/tick/day 推進；不得釋放資產、宣稱已成交或回滾，也不得重送。FOK 不得沿用無條件 initiator unfreeze。此分類依 E0 addendum 實作，不得偽裝成 `committed-but-publication-failed`。

### Alternatives 與 Trade-offs

- 延長、解除或改寫既有 TransactionJournal 容量仍不能回補已淘汰資料，並會改變既有 caller 的保留語義；拒絕。
- 讓 root 或非同步 UI/listener 補錄會錯過權威提交邊界，且可能造成 engine→root 鎖反轉；拒絕。
- OrderBook 自行持有整份長期完整歷史可就近預留，但會擴大 engine owner 責任；採 model-private owner，由 OrderBook 使用固定 capability 在權威邊界預留/發布。
- owner 與 reservation 增加 bootstrap、receipt 純檢查、FOK batch 及 failure-state 工作。嚴重記憶體耗盡只能盡力 fail closed，不保證程序仍可恢復。

### Migration、Compatibility 與 Rollback

- 後續 Phase 先將 bootstrap permit 從 `createCareer` 接入受限 model construction，確保 owner 在 baseline bootstrap 前啟用；接著依 source inventory 定義 exact immutable DTO revision 與欄位，再接入 per-fill/FOK pre-reservation 和 publication。
- Legacy、Sandbox 與舊 Career 入口維持既有 bounded journal、reservation 和失敗行為；原 V1/V2 bytes/fingerprint、E3A committed-trade authority 與 public query contract 不變。
- rollback 停用 trusted Career 的新 history bootstrap/route；相關 Career 維持 `INCOMPLETE` 並拒絕 full frame。不得把已產生 coverage 缺口的場次升級或改寫舊存檔。

### Reopen Trigger 與後續 Phase 限制

若改變 lock ordering、exact transaction scope 生命週期、authority owner、publication/notification 順序、引入跨 thread history producer，或把 unknown settlement 重新分類為可重試，重開本 ADR 與相依 E0 決策。Producer exact field list/DTO revision、bootstrap coverage call-chain 與各異常的可證明 commit outcome 由 E3B.2 Phase 完成 source inventory；尚未核定前不得宣稱 owner 完整。E3B.2 只涵蓋玩家參與的 committed trades；accepted/cancelled/rejected order lifecycle 不在此 Phase。

### E3B.2 implementation status (2026-11-14)

- The source implementation installs the v1 player-trade owner through the trusted Career factory before bootstrap, reserves ordinary/FOK records before settlement, and publishes them from the existing exact transaction scope. Only new trusted Career uses typed settlement outcomes; Legacy, Sandbox and older Career entry points keep their existing settlement paths.
- `NOT_COMMITTED` releases the relevant history reservation; confirmed audit failure keeps the known trade and publishes it before sticky freeze; `SETTLEMENT_OUTCOME_UNKNOWN` keeps reservations in doubt, retains the FOK initiator reservation, omits the unknown fill from publication, and freezes after publishing any confirmed prefix. The history owner remains outside all save/load/restore/publish frames.
- The unknown result uses a distinct `CareerSettlementOutcomeUnknownException` and maps to the approved fixed internal-error message; it does not use wording or a committed-publication exception type that claims a trade was confirmed.
- Independent source review passed after correcting the settlement seam so unexpected post-entry failures map to `UNKNOWN`; no unresolved P0/P1 remain. Maven build/compile/tests and dynamic fault injection were not run under the Phase verification boundary; settlement fault windows, capacity exhaustion and mode parity remain unverified. Career continuation DTO and persistence remain fail closed.

## Addendum：E3B.3 Career 玩家限價委託歷史 owner 與聯合預留（2026-11-14）

### 狀態與 Context

`ADOPTED`，依使用者對 [E3B.3 proposal](proposal-e3b3-career-player-limit-order-history.md) 全文核准重開。E3B.2 只保存玩家參與且已確認 settlement 的成交，不保存 accepted、rejected、cancelled 或玩家 resting-order lifecycle。

現況呼叫鏈是 Career `executeLimitBuy/SellResult` → model admission → `PersonalTradeService` → `PersonalAI` → `StrategyPipeline` risk policy → `IntentExecutor` → `OrderBook`。風險拒絕可能早於建立 `Order`；`OrderBook.submitLimitOrder()` 先凍結 account，再入簿，失敗時會嘗試 rollback；`cancelOrder()` 先移除委託再釋放 reservation。`AccountLedger` 的 reserve/release 可能先改 account 欄位才遇到 arithmetic/audit 例外；`releaseStocks()` 會把特定 `IllegalStateException` 轉成 `false`。因此現行 boolean/exception 不能一概證明未提交。

`withCareerOrderAdmissionActive()` 允許有效 `TICK` receipt 下巢狀 OrderBook operation，故「存在 Career receipt」不能證明下單來源是玩家限價命令。E3B.2 producer sequence 在 confirmed settlement 後發出；E3B.3 fill event 必須由 exact transaction scope 帶入該 sequence 與 mutation cut 的 immutable order values，不得用 raw order/transaction ID、價格或 tick 回推。

### Constraints

- 保留 root → model lifecycle → model `orderBookLock`（需要時）→ OrderBook `engineLock` → account/ledger 的既有鎖序；不得由 engine 反取 root/model、等待新鎖、呼叫 observer 或 I/O。
- OrderBook 保持撮合 authority；不改價格來源、已提交 fill 順序、E3B.2 trade v1、E1 observer 順序、Legacy/Sandbox、舊 Career entry、V1/V2、玩家 query contract 或 existing G-06/News policy。
- 只覆蓋新 trusted Career 中經確認的 PLAYER_LIMIT intent 與實際被消耗的 player resting LIMIT order；不記錄 player MARKET whole-intent、player FOK command 或 NPC 全部委託歷史。
- 不把未知結果偽裝成安全拒絕、已成交或可重試；不以 bounded public activity、UI、listener 或事後掃描補寫 authoritative history。

### Decision

1. **Owner／bootstrap／identity：**新增 model-private revision 1 `PLAYER_LIMIT_ORDER` history owner，僅由 fresh trusted Career 在 baseline bootstrap 前安裝並綁定 exact CareerId/model/root origin。舊 Career、一般 model、Legacy、Sandbox 不回填或升格。Intent identity 是 `(CareerId, producer kind, stable producer instance, intent sequence)`；事件另有單調 event sequence。accepted 後以 OrderBook world sequence 綁定 working order，raw order ID 只作欄位資料。
2. **精確玩家 intent admission：**generation、preview 與相同權威 limit-input validity 規則須在發出市場 receipt/owner identity 前完成，不得改寫現有安全錯誤文案。只有正式 PLAYER_LIMIT_BUY/SELL 命令可取得一次性 intent context；context 綁定 player、side、root/model、generation、phase/tick/thread 與 intent ID。有效性檢查和 owner 容量/序號預留成功後才授權該玩家 intent，接著在 risk policy 前分配 intent identity；stale、preview、invalid 或 admission 前拒絕沒有 history。
3. **Receipt 不等於玩家意圖：**generic Career/TICK receipt 不能建立 E3B.3 intent。若 command 進入既有 TICK admission，必須證明玩家 command 不會由 NPC/tick callback 重入，或用命令來源綁定的 restricted one-use child capability 區分；無法證明時，在任何 account/book mutation 前拒絕並 freeze，不得把 NPC 委託記成玩家。
4. **Intent lifecycle：**在 risk evaluation 前取得 ID，使已 admission 的有效業務拒絕能以固定安全拒絕分類記錄。接受事件只在 account/book 已確認接受後提交，並保存 submitted/adjusted price、原始數量與實際 world sequence。每次消耗 player resting limit order 都保存 fill/remaining quantity；已送達 E3B.2 trade producer sequence 由 exact scope 傳入。雙方均為玩家 resting LIMIT 時，E3B.2 是一筆成交、E3B.3 兩筆 order fill events 共用一個 trade sequence。填入的是 engine mutation cut 捕獲的 immutable scalar payload，不在稍後重讀 live Order。
5. **聯合 settlement reservation：**每筆有玩家參與的 ordinary fill，在 account settlement 前同時預留一筆 E3B.2 trade entry 與所有受影響玩家 resting LIMIT order fill events；FOK 先建立完整 execution plan，再於 initiator asset freeze 或 batch settlement 前一次預留全批兩個 owner 的所有 slots/sequences。NPC↔NPC fill 不建立 E3B.2/E3B.3 玩家事件；玩家 MARKET synthetic 參與成交仍保留 E3B.2 entry，若同筆 fill 消耗玩家 resting LIMIT 則另預留其 E3B.3 event。任何一項預留不成功不得開始該 fill/batch。若第二 owner reserve 失敗，第一 owner 只有在能證明仍是 PREPARED 且未 mutation 時才可 release。不得因 MARKET/FOK synthetic initiator 而記其為玩家 LIMIT；但該 fill 若消耗玩家 resting LIMIT，仍要記錄。
6. **接受、撤銷與原因：**接受與撤銷 history capacity 必須在 account/book mutation 前預留。manual single cancel、cancelAll 與 CAREER_CLOSE_CANCEL 使用封閉 typed source，不得從共用 `PLAYER_CANCEL` receipt 猜來源。逐筆只記錄確認成功的取消及當時 remaining quantity；已完成批次前綴保留，不宣稱整批原子。容量不足且可證明未 mutation 時，玩家命令安全拒絕；close 回 `RETRY_REQUIRED` 並留在 CLOSE_PENDING。未知撤銷保持 IN_DOUBT，不重試。
7. **Typed mutation outcomes：**Career-only account/book mutation contracts 回報四種互斥結果：`SUCCESS`、`NOT_COMMITTED`、`COMMITTED_WITH_AUDIT_FAILURE`、`UNKNOWN`。判定順序為：domain mutation 與必要 audit/history publication 均確認完成→`SUCCESS`；能正面證明 account balances/frozen values 與 book/order state 未提交，且必要 audit 結果可完整判定→`NOT_COMMITTED`；domain mutation 已確認但必要 audit/history publication 失敗→`COMMITTED_WITH_AUDIT_FAILURE`；domain outcome 或必要 audit/history 完整性仍無法證明→`UNKNOWN`。`NOT_COMMITTED` 容許 audit tail 完全未變，或業務拒絕已完整寫入失敗 audit 並保留正確 sequence/high-water；不要求失敗 audit 必須回滾。容量預留不足若能證明尚未開始 receipt/account/book mutation，仍是零 mutation 拒絕。已確認 domain commit 的 audit/history failure 優先分類為 `COMMITTED_WITH_AUDIT_FAILURE`；只有 domain outcome 或必要 audit/history 完整性不明時才屬 `UNKNOWN`。不得用現有 boolean `false` 或一般 exception 代替 typed proof。Legacy/Sandbox 舊 API 與舊結果不變。
8. **Freeze／reservation：**`NOT_COMMITTED` 才能安全釋放預留並回已知未接受/未撤銷結果。已確認 mutation 但 history publication 失敗時保留已提交狀態、設 owner coverage `INCOMPLETE` 並 sticky freeze，不回滾、不重送。`UNKNOWN` 保留未決資產/owner reservation，標 `IN_DOUBT`／`INCOMPLETE`，不回滾、不盲目重試；以無等待 pending latch 通知，在離開 engine lock 後完成 root/model freeze。已確認前綴依原順序發布。
9. **容量與 DTO：**intent/event sequences 使用 checked monotonic allocation；mutation 前建立可提交的 immutable typed reservation payload。此 addendum 不設定獨立 hard capacity、eviction 或 retention policy，不以 save byte limit 猜成交記錄配額；無法預留時在 mutation 前拒絕，嚴重 VM resource failure 僅能盡力 fail closed。DTO 包含 Career/producer identity、revision、coverage start/high-water/completeness、side、submitted/adjusted price、quantities、lifecycle、logical day/tick、可得 world sequence、cancel source、安全 rejection category 與 E3B.2 producer reference；不得含 live Order/Trader/account、自由格式 exception 或對手方私人資料。
10. **Capture／續存邊界：**只在 active trusted Career、quiescent root/model boundary、無 in-flight admission、無未決 reservation、owner complete 且未 frozen 時形成 immutable copy。此 owner 不接 all-owner frame，不開 Career query/save/load/restore/publish；storage 仍 `UNSUPPORTED`。

### Alternatives 與 Trade-offs

- 以 bounded `PublicMarketActivityJournal` 或 working-order snapshot 代替 owner：無法保留被淘汰／拒絕／取消 intent 與 exact trade reference；拒絕。
- 由 root、UI、listener 或非同步 observer 補寫：錯過權威 mutation cut 並引入重入/鎖反轉；拒絕。
- 改寫 E3B.2 trade v1 將 order IDs 塞進成交紀錄：破壞已採納 wire/producer compatibility；拒絕。
- 繼續用 boolean/exception 猜帳務或 OrderBook mutation outcome：來源證據無法排除部分寫入；拒絕。
- 獨立 owner 與聯合預留會增加失敗分支和記憶體，但能保留成交 owner 不變並明確連結玩家限價歷史；採用。

### Migration、Compatibility 與 Rollback

- 本 addendum 重開 E3B owner boundary；後續已建立並完成正式 E3B.3 Phase，包含 source/call-chain crosswalk、Career typed mutation outcomes、聯合 reservation 與獨立 source review。Phase 為 `DONE_WITH_RESIDUAL_RISK`；不得因此將 owner-only DTO 接入 all-owner frame 或開啟 Career persistence。
- 新 trusted Career 從 owner 安裝後開始完整 coverage；過去場次維持 `UNKNOWN/INCOMPLETE`。Legacy/Sandbox、舊 Career entry、V1/V2 bytes/fingerprint、E3B.2 producer contract 與玩家 query 均不變。
- rollback 停用此 owner/capability；任何已出現 unknown、audit/publication failure 或缺漏的 Career 保持 frozen/incomplete，拒絕完整 frame。不得回滾已確認資產/簿 mutation、升格舊場次或盲目重試。

### Reopen Trigger 與後續 Phase 限制

改變 admission authority、root/model/book/account lock order、exact transaction scope/notification order、reservation 前綴語義、typed outcome 含義、跨 thread producer、history retention/壓縮，或將 `UNKNOWN` 改為可重試時，重開 E3B 與相依 E0 decision。後續 MARKET whole-intent、player FOK command、NPC 完整 order history、full frame、E3C durability/restore/publish、E4 gameplay 與 UI 必須另立 Phase/ADR；本 addendum 不啟用 Career persistence。

## Addendum：E3B.22 Career Retail Strategy Config owner（2026-11-14）

### 狀態與 Current State Evidence

`ADOPTED`。E3B.21 source review 指出 `StockMarketModel.RetailStrategyConfig` 是 actor decision-core 之外的 model-owned continuation state。`StockMarketModel.java` 的 `retailStrategyConfig` 為 volatile reference；config 欄位為 final，`RetailActivityConfig` 是七欄 immutable record。唯一 model setter 經 `withCareerActorConfigurationAdmission`，root claim 後拒絕直接變更。`randomTradeProb` 雖由其他值推導，`RetailInvestorAI` 仍直接讀取該 field，因此捕捉時須保留其原值。

### Constraints

- 逐欄位保存當前 effective config 與完整巢狀 activity state；不以新的 constructor 再正規化、不重算衍生值、不保留 live reference。
- `RetailInvestorAI.retailCfgCache` 與 paired adaptive bot 的 `RetailBotConfig` 為不同 owner，不得以 model config 取代。
- 沿用 E3B trusted root → model lifecycle/quiescent boundary；不新增鎖序，不開 Career persistence。

### Decision

1. 建立獨立 `CAREER_RETAIL_CONFIG/PRIMARY` revision 1 immutable owner snapshot，metadata 使用 `PRESENT`、`UNKNOWN_UNPROVEN`、`INCOMPLETE`。
2. 保存 `model.name()`、`riskPerTrade`、`opportunityEventsPerMinute`、`randomTradeProb`、`spreadLimitRatio`、`rsiBuy`、`rsiSell`、`trendEntry`、`macdHistEntry`、`minTradeWaitTicks`、`lossCooldownPerLoss`，以及 activity 的 `signalScale`、`maxCooldownTicks`、`recoveryTicks`、`orderLifetimeTicks`、`largeOrderProbability`、`largeBuyMin`、`largeBuyMax`。
3. Root 使用 private-constructor one-use permit 綁定 root/model/thread/CareerId/generation/day/phase/phaseEpoch/logical tick/symbol；model lifecycle lock 下 consume 後將 volatile reference 單次讀到 local，複製 detached scalar，完成後重驗 stamp，root 在 `finally` revoke。
4. null config、model enum 或 activity 一律 fail closed；不補 default、不重新建立 config/activity、不呼叫 actor 或 RNG。
5. 本契約以 E3B.22 獨立 Phase 實作；E3B.21 scope 不擴大。DTO 不接 all-owner frame、restore、save/load/publish；Career storage 維持 `UNSUPPORTED`。

### Alternatives、Trade-offs 與 Compatibility

不依 `opportunityEventsPerMinute` 重算 `randomTradeProb`，因現有 reader 直接使用該欄且未來公式可能變動。維持 scalar copy 避免 config alias 外洩；代價是未來新增或改變 reader 欄位時必須升版 owner manifest。Legacy/Sandbox、V1/V2、actor cache、paired bot 與既有 gameplay 均不變。分 owner capture 不代表 atomic all-owner frame。

### Rollback 與 Reopen Trigger

Rollback 僅移除 E3B.22 DTO/permit/capture seam 與此 addendum；完整 frame 缺此 owner 時必須拒絕，不補 defaults。若新增 config writer、root claim 後可改設定、reader 使用新欄位、鎖序改變或 restore 需要不同衍生值語義，重開本 addendum 與 E3B.22；跨 owner boundary 改變時重開 E3B 核心 ADR。

## Addendum：E3B.23 Career Paired Retail BotStrategy owner（2026-11-14）

### 狀態與 Current State Evidence

`ADOPTED`。E3B.21/E3B.22 已將 `RetailInvestorAI`、paired `BotStrategy`、模型 `RetailStrategyConfig` 分為獨立 owner。`StockMarketModel.initializeRetailInvestors()` 建立 15 個有序 `RegimeAwareBotStrategy`，各自建構一個 private final `AdaptiveBotStrategy` delegate，並將其 gameplay random stream 登記至 E3B.R1 registry。Kevin coordinator 共用第 4 槽、Lao Wang runtime 共用第 3 槽；Career elite bot roster 必須為空。

Source crosswalk 確認 `executeRetailInvestorDecisions()` 只由持 `simulationLifecycleLock` 的 admitted model tick 呼叫；Career model 設定入口在 root claim 後拒絕直接變更。Career strategy/runtime getters 與 actor identity getters 會拒絕 owner aliases。老王 Belief mode 的間接 cooldown writer 在 admitted tick 內；Kevin／老王 restore writer 受只允許 unpublished `RESTORING` candidate 的 guard 限制。此結論只涵蓋 trusted active root-owned `NEW_CAREER` source path，不是動態併發證明。

### Constraints

- paired strategy 是與 RetailInvestorAI core、model config、RNG 分離的 owner；Kevin／老王共用同一策略槽，不重複保存。
- capture 必須在 root → model lifecycle → adaptive strategy monitor 的既有順序執行；不可加入新的鎖序。
- 不使用會正規化 previous action 或容許不完整 bandit 的 `BotStrategyContinuationState` 作 raw source；不重建 `RetailBotConfig`。
- E3B.R1 保存 RNG；本 slice 不輸出 RNG alias，也不宣稱策略 delegate 與 stream 的跨 owner dynamic binding 已驗證。
- Career event effect 必須逐槽完整等於 `Effect.none()`，否則 fail closed。

### Decision

1. 建立獨立 `CAREER_RETAIL_BOT_STRATEGY/PRIMARY` revision 1 snapshot，metadata 為 `PRESENT`、`UNKNOWN_UNPROVEN`、`INCOMPLETE`。
2. 保存 15 個固定順序 slot，綁定 `RETAIL_INVESTOR:1..15` 與 `RETAIL_BOT_STRATEGY:1..15`；驗證 exact wrapper/delegate type、策略和 delegate identity 唯一性、personality roster 與 `learningEnabled=false`。
3. 保存 `RetailBotConfig` 全部欄位與 activity 七欄、signal price deque/imbalance/close/EMA/ATR、完整 `MarketRegime × StrategyArm` bandit values/counts，以及 previous arm/regime/action、equity/stocks、peak、cooldown、risk-pause、inventory-change 與 reference price 原值。
4. 使用 root private-constructor one-use permit 綁定 root/model/thread/CareerId/generation/day/phase/phaseEpoch/logical tick/symbol；model lifecycle lock 下驗證固定 roster 並依 slot 呼叫 synchronized raw detached copy，完成後重驗 stamp，root `finally` revoke。
5. capture 不讀取或修改 RNG、不執行決策／交易／I/O／callback、不回傳 delegate 或 mutable alias；Career storage 維持 `UNSUPPORTED`，不接 all-owner frame/restore/save/load。

### Alternatives、Trade-offs 與 Compatibility

- 直接沿用 `BotStrategyContinuationState` 會接受缺項 bandit 或將 null previous action 轉成 HOLD，不能證明 raw owner 欄位完整；拒絕。
- 透過 Kevin/Lao Wang runtime composite 重複保存共享策略會造成 owner 重複與恢復歧義；以固定 model-owned strategy roster 各槽保存一次。
- 獨立 owner DTO 增加後續 all-owner reconciliation 工作，但不改變 Legacy/Sandbox/V1/V2、策略 writer、AI 決策、撮合或 RNG stream contract。
- owner-only copy 並非 atomic all-owner frame；RNG stream identity binding 仍屬後續跨 owner gate。

### Rollback 與 Reopen Trigger

Rollback 僅移除 E3B.23 raw state value、owner DTO、capture seam、permit 與文件補充。後續完整 frame 缺此 owner 時必須拒絕，不得補 defaults 或以 actor/config/RNG owner 代替。若增加策略 writer、Career alias、改變 wrapper/delegate 形狀、event none policy、slot topology、鎖序或 RNG ownership，重開本 addendum 與 E3B.23；跨 owner frame 或 restore boundary 改變時重開 E3B 核心 ADR。

## Addendum：E3B.24 Career PersonalAI Owner（2026-11-14）

### 狀態

`ADOPTED`。沿用可信 Career owner-only continuation 模式，建立獨立玩家 owner；不擴大 E3B.21 的固定 15 個散戶槽。

### Context 與 Current State Evidence

- `StockMarketModel` 獨立建構玩家 `userInvestor`、註冊 `rng.actor.personal`／profile RNG 並建立私有 `PersonalTradeService`；玩家不在 15 槽散戶名冊內（`StockMarketModel.java:4109–4116,4798–4804`；`CareerRngOwnerSnapshot.java:89–90`）。`PersonalAI.makeDecision` 不進行自動交易，但 subclass 成交 hook 維護個人均價及目標價；均價用於玩家帳戶 facts 與下一次買入成本計算（`PersonalAI.java:108–130,140–171,373–439`；`StockMarketModel.java:8196–8204`）。目前目標價 getter 把 null 與 0 合併，舊 restore 僅還原均價。
- 玩家正常命令／tick 持 model lifecycle 與有效 admission；Career 撮合後在原 thread 同步 dispatch PERSONAL fill hook、再發布交易。撤單後非同步 callback 目前只記 log，不寫這些玩家欄位（`StockMarketModel.java:4919–4953,6385–6455`；`OrderBook.java:2479–2496,2637–2647,2682–2699,2790–2811,1547–1565`；`PersonalAI.java:360–366`）。
- Career `getUserInvestor()` 拒絕返回 actor；bounded source crosswalk 未發現其他正式玩家路徑回傳此 live actor，但 subclass 公開 setter、成交 override 與 `makeDecision` 本身不自行取得 lifecycle lock 或驗證 receipt，完整 alias／併發封閉尚未證明（`StockMarketModel.java:8393–8397`；`PersonalAI.java:108–130,147–171,373–439`）。
- 子類 `model/orderBook/stock` 與父類同名欄位是不同儲存；正常 player constructor 綁子類市場物件，父類 context 不使用 15 槽 retail 的同一綁法，而 player OrderAge clock 為 `SYSTEM_UTC`（`PersonalAI.java:35–38,83–89`；`RetailInvestorAI.java:295–311,386–391`；`StockMarketModel.java:9812–9816`）。

### Constraints

- 僅限 active、root-owned、bootstrap 完成且 quiescent 的 trusted `NEW_CAREER`。
- E3B.21 嚴格保留 15 個 exact retail slots，不能加入玩家，也不擴權其 permit。
- E3B.4 帳戶、E3B.3 玩家限價歷史、E3B.2 成交歷史、E3B.12 研究、E3B.13 OrderAge 與 E3B.R1 RNG 保持各自唯一 owner；不得靠其投影推導玩家均價或合併父子類同名狀態。

### Decision

1. 新增 revision 1 `CAREER_PERSONAL_AI/PRIMARY` immutable owner snapshot，引用 `PLAYER:1` 與 `ACCOUNT:PLAYER:1`；capture 保留 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。先核對 exact `PersonalAI`、`Personal`／`PERSONAL` identity、model 與 subclass book/stock 綁定、diagnostic owner、exact account 與 Career account gate。父類 model/context/clock 依實際玩家建構及 E3B.13 契約驗證；不得要求它符合散戶 logical-clock roster，亦不得在 capture 期間改綁 context。
2. 子類原始欄位保存 `personalAverageCost` 與 `personalTakeProfitPrice`，包含 nullable null/present 和原值；不透過會合併 null／0 的 getter，也不重算目標價。父類保存 E3B.21 ActorState 的 26 個 raw 欄位：`careerProfileRandomTransferred`、`buyThreshold`、`sellThreshold`、`ignoreThreshold`、`strategyProfileName`（enum name）、`riskFactor`、`marketOrderBias`、`fokBias`、`stopLossPrice`、`takeProfitPrice`、`averageCostPrice`、`realizedPnl`、`consecutiveLosses`、`lastTradeStep`、`cooldownSteps`、`peakPriceSinceEntry`、`orderCancelCounter`、`botOrderTicks`、`riskPerTrade`、`retailConfigCachePresent`、`cachedLossCooldownPerLoss`、`cachedMinTradeWaitTicks`、`smaWeight`、`rsiWeight`、`volatilityWeight`、`maxOffsetRatio`。保留 nullable、cache presence、stale map entries；map 深度 detached；不 clamp、過濾、依 profile hash 或現行 config 重算。欄位型別參照 `CareerRetailCoreOwnerSnapshot.java`。
3. 沿用 trusted root → model lifecycle/quiescent cut，另發 private-constructor、single-use root permit 與 player-specific child permit，綁 exact root/model/player、thread、CareerId、generation、day、phase／epoch、tick 及 symbol；前後核對 stamp，`finally` revoke。錯綁、重用、未完成 bootstrap、in-flight receipt、freeze／failure 或 context 不符均 fail closed。可共用內部 raw scalar-copy helper，但不可重用或放寬 E3B.21 的 15 槽 actor permit。capture 不執行決策、callback、RNG draw、I/O 或狀態修正，不新增鎖序。
4. 本決策依賴目前可信路徑的 bounded source 證據，不宣稱所有 public mutator／alias 已封閉或已通過動態併發驗證。Phase source crosswalk 若發現 active Career 可達非 lifecycle writer、actor alias 外洩或現有 cut 無法序列化 writer，相關實作須停止並重開 admission／locking 決策；不得僅因 DTO 標籤而宣稱 exact continuation。

### Alternatives 與 Trade-offs

- 僅保存子類兩欄較小，但不能關閉既有 PersonalAI base-state 缺口；不採用。
- 將玩家加入 E3B.21 第 16 槽會破壞固定散戶名冊及其 context/clock 約束；不採用。
- 沿用舊 getter/restore 會遺失 nullable 或正規化原值；不採用。
- 保存目前 Career 玩家通常不執行自動策略所用的父類值，增加 DTO 大小，但保留原始 base state 並避免重算及父子欄位混淆。單獨 capture 不證明跨 owner 同切面或目前 actor alias 永不洩漏。

### Migration、Compatibility 與 Rollback

- 依獨立 E3B.24 Phase 建立 player 專用 owner／permit／capture，更新 owner inventory 與 Gap；不回填或升格既有／不明來源 Career。舊 Legacy／Sandbox snapshot 不轉換；E3C 日後另定 detached restore、codec 與 all-owner consistency。
- 不更改玩家交易、Career 資訊邊界、E3B.21 固定 15-slot contract、Legacy／Sandbox、V1/V2 slot bytes 與既有 RNG／OrderAge 語義；不引入玩家自動策略或公開 live actor API。
- Rollback 移除本 owner DTO、專用 permit／capture seam 與本增補即可；缺此 owner 的未來完整 frame 必須 fail closed，不得補預設值或以 account/history 推算。不得刪改舊存檔，Career storage 維持 `UNSUPPORTED`。

### Reopen Trigger 與後續 Phase 限制

新增／發現可達的 player state writer 或 actor alias、改變父子 reference／clock／callback 語義、新增玩家自動策略、改變 nullable 或 raw 欄位契約、改變鎖序／admission／RNG ownership，或需要不同 restore／跨 owner 切面時，先重開本增補；影響跨 owner boundary 時重開 E3B 核心 ADR。E3B.24 必須有完整 Phase specification、source crosswalk 與獨立 review；此 owner 不代表 named NPC Belief/support/mode 已完成。所有 owner 的原子 frame、strict durable storage、restore/publish 與 E4 多日玩法仍待後續 Phase；本增補不開 Career save/load 或 UI。

## Addendum: E3B.25A Career Root Public Intelligence Transition History

### 狀態

`ADOPTED_FOR_E3B_25A_CONTRACT_ONLY`。本增補只定義 root public-intelligence transition history 的來源、失敗邊界及後續接線條件；E3B.25A 不新增 runtime writer，不開啟 Career save/load 或 full frame。E3B.25B producer wiring 維持 `PENDING`，直到逐項通過本增補列出的 gate。

### Context 與 Current State Evidence

E3B.1／.2／.3 建立 trusted Career origin、玩家成交及玩家限價委託歷史。E3B.7 只複製 root public-intelligence journal 的 bounded state，不能證明公開 transition 自第一筆起完整保留；玩家研究可能引用這些資料，來源淘汰會影響後續 continuation。

- `GameSessionRuntime.runSimulationTick()` 在 model tick、撮合及結算返回後才呼叫 journal `produce()`。
- `SimulationOwnedPublicIntelligenceJournal.produce()` 依序修改 L1、逐筆寫入 transition、修改 L2、逐筆寫入 transition，最後更新 views、tick 與 counters；中途失敗可能留下部分 pass。`append()` 會依容量及時間淘汰舊紀錄。
- 現有 scheduler 會吞掉一般 `IllegalStateException`。現有 model committed-trade freeze 要求有效成交 admission receipt；root post-tick producer 不能直接沿用該權限。
- `CareerPlayerResearchOwnerSnapshot` 目前以來源 generation／sequence 驗證公開證據；E3B.7 明確排除完整 writer、failure／overflow 與 restore rebind。
- E3B.24 仍是 owner-only DTO；all-owner frame、Career save/load/restore 尚未開啟。

### Constraints

- 沿用 E3B trusted origin、immutable typed owner、既有鎖序及完整性 fail-closed 規則。
- 既有 30 日詳細歷史、60 logical ticks 摘要、128 MiB encoded 與 256 MiB decoded 限制不變；不得臆定為每筆 transition 配額。此類重要 transition 保存原始內容，不自行套用 quote/depth 壓縮。
- 不更改 Legacy／Sandbox、V1/V2、舊 Career entry、公開 bounded query、研究來源到期行為或 Career 資訊邊界。既有未受信任的 Career constructor 不因本增補而升級。

### Decision

1. **範圍、安裝與 coverage：**後續 writer 只涵蓋 trusted fresh Career root journal 實際產生的 L1/L2 `PlayerPublicTransitionRecord`；不代表 OrderBook raw activity、quote/depth、每日摘要或完整生涯歷史。Owner 必須在同一次 root/model claim、root journal 首次 `produce()` 前安裝，並綁定 exact root/model/journal/CareerId/generation。安裝、每次寫入與 failure authority 各自綁定當次呼叫 thread；owner 不永久綁建構 thread。只有 producer 起點、bootstrap 影響及連續 pass coverage 均可證明，才標示該 producer coverage 完整；全 Career coverage 仍可為 `INCOMPLETE`。既有或來源未知場次不得由 bounded records 回填升級。
2. **資料與 identity：**按 source 原始順序保存完整 immutable record，包含原 generation、sequence、layer、type、kind、ticks、direction／strength、attribution 與 evidence。穩定 identity 使用 `(CareerId, producer kind, PRIMARY, producer sequence)`。另保存 coverage start、confirmed sequence high-water、最後完成 pass tick、in-flight／`IN_DOUBT` 與 sticky failure。
3. **逐筆及逐 pass：**採可證明的逐筆確認前綴，不假稱整個 pass 原子。每筆 source 與 archive 均確認一致後，才推進 confirmed high-water；L1/L2、views 與 counters 全部完成後才標記該 pass 完成，零筆 pass 亦須記錄完成。結果不明的筆標為 `IN_DOUBT`；不得回收 sequence、重播或宣稱已回滾。
4. **容量、overflow 與 post-tick failure：**在可逆階段盡量預留已知 payload 所需容量與可用 sequence，並在 producer increment 前檢查 sequence 耗盡；128/256 MiB storage limits 不是每筆配額。若無法於 model commit 前確保容量，必須承認已位於 post-tick 邊界：保留已確認前綴、將 producer coverage 設為 `INCOMPLETE`、設 sticky freeze 並禁止 full frame；不得回滾已完成的 tick／成交，也不得盲目重跑。
5. **Typed failure authority：**後續須建立 private-constructor、one-use root→model post-tick failure authority，綁 exact root/model/journal/CareerId/generation/thread/pass stamp。Root 僅可於捕捉該 producer failure、持 root→model lifecycle 且離開 journal monitor 後使用；不得接受任意 callback、自填 key 或一般 Career API 發放。Sticky failure 必須在釋鎖前阻擋後續 Career mutation；scheduler 必須特別辨識此失敗並停止，不能落入目前吞例外路徑。回固定安全訊息，不冒稱成交已確認。
6. **Research identity：**本增補不改目前 bounded lookup、來源到期或 stale-command 規則。後續 E3C 透過受限 adapter 將 stable producer identity 綁定新 generation，核對引用來源及內容；缺漏或衝突即拒絕 restore。Restore 延續 producer high-water，不得跨 generation 重用 sequence。

### Alternatives 與 Trade-offs

- 從 retained deque 反推歷史會漏掉已淘汰紀錄與 partial pass；拒絕。
- 由 UI listener／非同步通知補錄不能證明 source 順序與完整性；拒絕。
- 宣稱整個 pass 全有全無，缺乏現有 L1/L2 state owners 的 atomicity 證據；拒絕，採逐筆確認前綴＋失敗凍結。
- 重用成交 receipt／exception 會混淆權限與事件語義；拒絕。
- 保存原始 transition 增加記憶體與後續存檔壓力；來源失敗時 Career 可能停止，但可避免將不完整來源當成可續存歷史。

### Migration、Compatibility 與 Rollback

- E3B.25A 先完成 source/failure crosswalk 與正式 Phase/ADR，不接 producer。E3B.25B 通過 pending gates 後才接 trusted Career writer、coverage 與 typed failure authority；後續分別處理其他 history owners、research rebind、all-owner frame、E3C 與 E4。
- Legacy／Sandbox、V1/V2、公開 bounded query、research 來源到期、G-06／News latch 均維持現況；不公開 NPC private state。Career storage 仍 `UNSUPPORTED`。
- Rollback 停用並移除新 writer／authority，不回滾已完成交易、不重造歷史、不改寫舊存檔。已有缺口或停用後場次維持 `INCOMPLETE` 並拒絕 full frame；partial pass 不得升級為完整。

### E3B.25B Pending Gate、Reopen Trigger 與後續限制

E3B.25B 接線前必須證明：(a) 首次安裝、bootstrap、journal alias／換代不會漏掉 producer source；(b) 每個 source/archive mutation、allocation、overflow 與中途失敗均能識別 confirmed prefix 或 `IN_DOUBT`；(c) sticky failure 與 typed authority 失敗時仍 fail closed，所有相關 Career mutation 入口及 scheduler 均受控；(d) 鎖序固定為 `root lifecycle → model lifecycle → journal monitor → child monitor` 且無反向取得；(e) 容量預留時點有 source-level 證據。任一項未證明，E3B.25B 維持 `PENDING`，不得以空 owner、零 drop 或未執行 pass 推定完整。

變更 producer 範圍、coverage 起點、逐筆結果／重試語義、freeze authority、scheduler／鎖序、generation rebind、壓縮資格、允許跨 thread writer 或公開 owner 時，重開本 ADR。即使 E3B.25B 完成，也只涵蓋 root transition 一個 producer；不代表全部公開歷史、research rebind、all-owner frame、E3C durability 或 E4 可遊玩循環完成。

## Addendum: E3B.25B Career Root Public-Intelligence History Owner Architecture

### 狀態

`ADOPTED_AND_IMPLEMENTED_FOR_E3B_25B`。本增補重開並修訂 E3B.25A 的 producer 接線決策，限定 owner、逐筆確認、容量／序號、失敗封鎖與階段順序。E3B.25B-A 經獨立 Reviewer `PASS_WITH_RESIDUAL`，AC1–AC9 通過，無未解 P0–P3；後續 B–F 與 parent AC1–AC12 已完成，parent 為 `DONE_WITH_RESIDUAL_RISK`。Runtime 與 affected-AC evidence 見 parent Phase 及各子 Phase；剩餘動態鎖、executor、VM/process 與完整 dirty-tree attribution 風險不因此視為已驗證。Career storage 仍 `UNSUPPORTED`，本增補不授權 all-owner frame、E3C persistence 或 E4。

### Context 與 Current State Evidence

- `GameSessionRuntime.createCareer()` 建立新的 CareerId 與可信來源，建立完成 bootstrap 的 model 後才建構 root。root claim 區段建立初始 `SimulationOwnedPublicIntelligenceJournal`，root claim 完成後才啟動 scheduler。`GameSessionRuntime.java:2537-2619,2655-2676`。
- root simulation tick 先執行 model tick，再呼叫 journal `produce(model)`；兩者在 root/model lifecycle 邊界內，但 model tick 和 producer 不是一個原子提交。`GameSessionRuntime.java:2922-2938`。
- journal 的 `produce()` 依序評估並套用 L1、追加 L1 transitions、評估並套用 L2、追加 L2 transitions，最後更新 views、last tick 與 pass counter。record builder 先遞增 sequence；bounded deque append 後才更新 transition counters，seen sets 也可能早於 append 改變。中途例外可留下部分 source state。`SimulationOwnedPublicIntelligenceJournal.java:146-177,275-390`。
- L1 與 L2 每種 enum type 每次最多產生一筆 transition；目前 source 上界為 8 + 6 = 14 筆。此上界只供保守 reference-slot／sequence preflight，不保證 record、evidence、view 或其他 payload allocation 成功。
- model logical tick 是 int，於 tick path 使用 timeStep++；須在 tick 前處理耗盡，不能讓 overflow 形成倒退 tick。`StockMarketModel.java:5097`。
- 現有 `careerOrderAdmissionFrozen` 只由帶有效 committed-trade receipt 的路徑設定；一般 Career mutation admission 未共用此 freeze。`StockMarketModel.java:3855-3877,3978-4002`。
- `CareerAccountMutationGate` 目前的狀態是 OPEN、CHECKPOINT_PENDING、COMMIT_UNKNOWN、RETIRED；account alias 以 read lease 進行 mutation，獨佔 barrier 可排空既有 lease，但不能把 checkpoint、commit-unknown 或 retirement 語義直接當成 history failure。`CareerAccountMutationGate.java:14-53`。
- scheduler 現有一般 IllegalStateException 處理、手動 start、速度更新與 restart 路徑不是單一 sticky stop gate。所有 start/resume 入口須由後續 Phase 完整 crosswalk。
- 初始 journal 以外的 journal assignment 位於 publish commit/recovery 路徑；目前 Career 在 `assertRootPersistenceAllowed()` 因 storage capability 為 UNSUPPORTED 而於 publish replacement 前拒絕。這只證明目前 disabled-storage 狀態，E3C 啟用 storage／replacement 前必須重審 owner rebind。
- 靜態 source inspection 顯示已檢查的 account alias lease 內只進入 AccountLedger；此證據不是所有 callback、alias 或動態 interleaving 的完整證明。

### Constraints

- 只記錄 trusted fresh Career root journal 安裝後實際產生的 L1/L2 transitions。不得回填 bootstrap 活動、bounded journal 舊內容、其他 producer 或整個 model tick。
- 不改 Legacy／Sandbox、V1/V2、玩家研究 lookup/expiry、G-06／News、UI、OrderBook 成交規則或 Career storage `UNSUPPORTED`。
- 128 MiB encoded／256 MiB decoded 是未來存檔限制，不是 transition 數量配額；不得因容量壓力靜默 drop 或壓縮 transition。
- 不回滾已完成 tick／成交、不重播 producer、不回收已消耗 sequence。History failure 只凍結 Career，不改寫交易結果。
- 靜態鎖序盤點不等於動態無死鎖證明；不得宣稱 repo 外 alias、VM crash 或 process termination 可由 in-memory latch 保護。

### Decision

1. **階段拆分與安裝窗口：**保留 E3B.25B 作為尚未完成的 owner/writer 上位目標。先完成文件階段 E3B.25B-A；其後依序執行不接 producer 的 failure authority／latch 階段、archive／prefix 階段，最後才建立 fresh-root producer 接線 Phase。每一 runtime 子 Phase 都須有獨立完整 Phase Spec、AC、focused evidence 與 Reviewer。只有最終接線 Phase 可在 trusted fresh root 的首次 journal produce 前安裝 owner。
2. **Coverage：**coverage 起點為 root claim 內初始 journal 安裝後實際產生的 transition。bootstrap 早於 root/journal 安裝的活動不屬於 coverage。journal owner 綁定 exact root、model、journal、CareerId、generation；installation、append、failure authority 綁當次 thread/pass，不把 owner 永久綁定 construction thread。Career 全歷史及全 tick coverage 仍可為 `INCOMPLETE`。
3. **Confirmed prefix／sequence：**每個 pass 在 model tick 前保守預留至多 14 個 archive reference slots，並對 sequence 以 checked arithmetic 做同一上界預檢；近 Long.MAX_VALUE 時即使實際 transition 較少也可安全拒絕該 pass。每個候選 record 先將候選 sequence 與 pass stamp 放入預先配置的 primitive pending state，再建立 record；sequence 一旦被保留便不得回收。source append 與 archive append 都成功後才推進 confirmed high-water。任何 record construction、source append、archive append 或 high-water 更新結果未知時，保留已確認前綴，將 pending pass 標為 `IN_DOUBT`，不得重試或重播。
4. **No-op／preflight／pass completion：**root 在持有 root/model lifecycle locks 時，先使用與 model 相同的交易階段／paused admission 判斷此 logical tick 是否會進入 mutation；現有 model 在非交易階段或 paused 時於 mutation 前返回，root 比對 tick 前後的 timeStep 並略過 producer。此 no-op 不做容量／序號 preflight、不建立 pass，也不推進 owner tick／sequence。若已建立 pass reservation，之後又由已證明無 mutation 的 no-op branch 返回，root 可在尚無 candidate sequence 消耗時取消 reservation、清除 logical in-flight reservation、保留 backing array capacity，且不改 sequence/high-water。

   eligible tick 才做最多 14 個 reference slots、sequence checked arithmetic 與 int timeStep exhaustion preflight。預留的 sequence 範圍尚未消耗；capacity reservation 只可增大 backing array，不改 confirmed prefix/high-water。所有 preflight 通過後才建立 active pass 與 failure authority，再呼叫 model tick。任何 tick 前的拒絕只有在清除本次 logical reservation、保留未消耗 sequence、revoke 未消耗 authority 且確認 confirmed prefix/high-water 未變時，才可回報 PREVENTED；保留已配置 backing capacity，scheduler 停止目前重複排程以免 hot loop，後續明確 start 可重新 preflight。若 reservation/authority cleanup 結果未知，標記 owner-preparation IN_DOUBT，走 root-private emergency latch 並禁止 retry，不可假稱 PREVENTED。已證明無 mutation 的 no-op 也須完成相同 cleanup。

   producer pass 只有在 L1/L2 state、source records、archive records、views、tick 與 counters 全完成後才標 complete，零筆 pass 也須記錄完成。record/evidence/list/view allocation 仍不能由 slot reservation 保證；model tick 已開始後傳出 model 呼叫的例外，或 producer/source/archive 結果不明，一律標 IN_DOUBT。StockMarketModel 內部已捕捉並依既有契約記錄後繼續的錯誤不會全部傳到 root；owner 不判定它們，也不宣稱整個 model tick 全有或全無，只保存 producer 實際輸出。此設計不宣稱可跨 VM crash／process kill 保存 in-memory failure flag。
5. **Failure authority／sticky freeze：**新增 private-constructor、one-use 的 root-to-model pass failure authority，綁定 exact root/model/journal/CareerId/generation/thread/pass stamp。所有 preflight 通過後、tick 可能開始前建立；只有 root 標記 pass 為 TICK_STARTED 後才可供 post-tick failure path 消耗。成功 pass、no-op 與清理完成的 PREVENTED 路徑均須於 finally revoke 未消耗 authority，禁止保留或重播。

   Preparation identity 與 emergency fallback 規則見本增補的 Preflight Admission contract：尚無 active pass 的 tick 前 cleanup 不確定性以 exact preparation identity 識別，不假設 pass 已存在；tick started 後的 authority validation/consume 失敗以 exact active pass identity 識別。兩種情況都只能由 trusted root 內部、同 thread 且仍持 root/model lifecycle locks 的 failure path 啟動，不能接受外部 permit。

   emergency latch 不依賴失敗中的 authority；先以預配置 primitive/volatile flags 設定 root、model 及 account gate 的 sticky reject，再取得 account gate write barrier 排空已持有 alias leases，最後 sticky-stop scheduler，以上皆在 root/model locks 釋放前完成。錯誤外部 authority 呼叫只拒絕，不凍結其他 root。若 VM/process 已無法執行 fallback，本 in-memory 架構不宣稱可保證。history latch 與 committed-trade freeze、checkpoint、COMMIT_UNKNOWN、retirement 分開；既有 committed-trade publication exception 語義保留。唯有安全 read 與 retirement/cleanup 可以在 history failure 後繼續。

6. **Mutation／scheduler gate：**後續實作必須證明所有 root research writes、model/OrderBook admission、account aliases、capture eligibility、scheduler start/stop/restart、速度變更恢復路徑與 publish/replacement 都服從同一 history-failure outcome；任何 gate 缺口都禁止 producer 接線。Scheduler stop 必須 sticky，root start/resume 不得重啟失敗場次。History latch 不得取得 OrderBook engine lock 下的 account-gate write barrier。
7. **Lock order：**source baseline 為 root lifecycle → model lifecycle → journal monitor → fact-provider/child monitor → 同執行緒 model re-entry → OrderBook engine。現行 provider 在同一執行緒重新進入已持有的 model lifecycle monitor 是允許的 Java monitor re-entry；禁止的是 child monitor 內首次取得／等待 root 或 model monitor、跨 thread callback 回取 root/model，或任何反向等待循環。failure handler 必須在 journal/provider/engine monitors 退出後呼叫，但仍持 root/model locks；設定 reject flag 後取得 account gate write barrier 以 drain account aliases。所有 alias/callback reverse route 仍須在 runtime 子 Phase 前完成 crosswalk；若發現 account lease 反向等待 root/model，或需要在 engine lock 下取 gate writer，立即停止並重開 ADR。
8. **Replacement／storage：**現有 Career storage UNSUPPORTED 的 publish rejection 足以維持目前 fresh-root owner 不換代；這不是 future replacement 已安全的證明。E3C 開啟 publish、restore、root replacement 或 generation rebind 前，必須重審 owner transfer、sequence 與 coverage。

### Preflight Admission 與 Clean Refusal Contract

- Root 的 no-op/preflight probe 必須保留現行 admission 順序：root 的 runSimulationTickFromRoot 先驗 root permit；model 接著取得 lifecycle monitor 與 CareerAccountMutationGate mutation lease；再驗 closed/retired/detached/RESTORING、root-owned permit、committed-trade freeze、settlement failure；只有這些既有檢查全部通過後，才可把 paused 或非交易階段視為 no-op。不得讓 no-op/preflight 跳過或重分類任何既有拒絕。
- 在任何 capacity/sequence reservation 或 authority 變更前，root 先於預配置 primitive state 設置不需 allocation 的 preparation identity，綁 exact root/model/journal/CareerId/generation/current thread 與 checked monotonic preparation stamp。若 preparation stamp 本身耗盡，尚無 state mutation，可直接 PREVENTED。準備期間的 emergency fallback 以此 identity 驗證；tick started 後則以 active pass stamp 驗證。
- 預 tick capacity/sequence/timeStep 檢查與 failure-authority issue/arming 都在 model tick 前完成。active pass 和 authority 只在 preflight 通過後建立；sequence range 是未消耗的 logical reservation，尚未改 nextSequence/high-water。
- PREVENTED 必須證明本次 preparation/active pass、未消耗 sequence reservation 與未消耗 authority 已清除／撤銷，confirmed prefix/high-water 未變；已配置 backing capacity 可保留。僅當這些 cleanup 全部確認後，才可允許明確 start 重試。已知 no-op 也要清除 transient state，但不停止原本可繼續的 scheduler。
- 若 tick 前 cleanup 結果未知，標示 owner-preparation IN_DOUBT，使用 exact preparation identity 走 root-private emergency latch、drain account aliases 與 sticky-stop scheduler；不得回報可重試的 PREVENTED。此路徑沒有 model tick，因此不使用 post-tick authority，但 owner 不確定性仍拒絕 capture/full-frame。

### Alternatives 與 Trade-offs

- 沿用 committed-trade freeze：不採用，因 root post-tick producer 沒有 active trade receipt，會混淆不同失敗邊界。
- 只保留 source bounded deque：不採用，因 retention 會淘汰研究可能引用的 transitions，不能成為完整 archive。
- 以 128/256 MiB 存檔大小換算 transition 配額或靜默 drop：不採用，會變更已定案的持續歷史語義。
- 將整個 model tick、producer 與 history append 包成可回滾原子交易：不採用，OrderBook 成交與 account settlement 已提交，現有 model tick 也不具全有或全無語義。
- 預 tick 擴增 archive reference array 及 14 序號上界：會在稀少 transition 場景較早停止，但可於 tick 前辨識可預見耗盡；payload allocation 仍有中途失敗可能，故仍須 IN_DOUBT。
- 將所有 mutation freeze 合併進 checkpoint/retirement state：不採用，會改變既有 checkpoint、retirement 與已提交交易恢復契約。

### Migration、Compatibility 與 Rollback

- E3B.25B-A 僅修改 ADR、Phase 與狀態索引。後續先做 latch/authority，再做 archive/prefix，最後才接 producer；任何未審查的 gate 都維持 Pending。
- Career storage、Legacy／Sandbox、V1/V2、research projection、玩家命令、News/G-06 與撮合行為保持原狀；不新增公開 transition owner API。
- 文件 rollback 只移除 E3B.25B-A 增補與對應進度索引更新，保留 E3B.25A 原決策及歷史。Runtime code rollback 必須在離線／停止應用後執行，不得 hot-remove live root 的 admission latch 或 scheduler stop。已有 IN_DOUBT Career 在退役或 process exit 前維持凍結；不能以回退程式碼解除或重播。Career storage 仍 UNSUPPORTED，因此無跨版本 restore。

### Reopen Trigger 與後續 Phase 限制

改變 producer 次序/記錄上界、coverage 起點、sequence 消耗或確認規則、archive capacity、failure classification、authority、任何 mutation admission、account lease drain、scheduler lifecycle、lock order、journal replacement/rebind 或允許跨 thread writer 時，重開本 ADR。E3B.25B 即使最終完成，也只涵蓋 root public-intelligence transitions；不代表全 Career history、all-owner frame、E3C durability、restore/save/load 或 E4 playable multi-day loop 完成。

## Addendum：E3B.26 Career Black Shark Belief owner capture（2026-11-15）

### 狀態

`ADOPTED_FOR_E3B_26_OWNER_CAPTURE_ONLY`。本增補沿用 E3B 對既存 NPC Belief owner、immutable owner DTO 與 quiescent capture 的決策；不新增 live mutable gameplay owner，也不改變既有鎖序。新 DTO 與受限跨 package capture seam 的契約由本增補定義。它不宣稱完整 Career continuation、save/load、restore 或 publish 可用。

### Context 與 Current State Evidence

Career 最終必須保留會影響 NPC 後續決策的實際狀態。Black Shark Belief runtime 已存在；Career 預設 `BELIEF_OFF` 不代表可以把現有 owner 假設成空值。

- `BlackSharkBeliefRuntime` 持有 engine、current／next execution queues、`processedNewsIds`、requested／active mode、兩個 tick、`lastEvidence` 與實際 `lastView`（`StockMainAction/src/main/java/StockMainAction/model/agent/BlackSharkBeliefRuntime.java:41-53`）。Mode reset 清理多數欄位但不清除 `processedNewsIds`（同檔案 `resetPrivateState()`）。
- `ActorBeliefEngine.captureContinuationState()` 複製 raw signed score、belief ticks、contributors、policies 與 counters（`StockMainAction/src/main/java/StockMainAction/model/belief/ActorBeliefEngine.java:100-109`）。這是 engine owner 的實際狀態來源。
- 舊 `BlackSharkBeliefRuntime.captureState()`／`restoreContinuationState()` 透過 view 重建 engine、重設 last submission tick、清空已處理 News IDs 與 `lastEvidence`（`BlackSharkBeliefRuntime.java:232-286`）；不得用於此 owner 的 exact capture 或 Career restore。
- `StockMarketModel.blackSharkBeliefRuntimeMode` 初始為 `BELIEF_OFF`；model setter 經 actor configuration admission，且 Career root claim 後限制直接改動（`StockMarketModel.java:237,7672-7681`）。Black Shark 由固定 agent ID 的 adapter 綁定 Institutional `FOREIGN` actor（`StockMarketModel.java:4844-4860`），named-agent validator 另確認 wrapper 對應 `institutionalInvestors.get(0)`（`:10646-10680`）。
- E3B.20 named-agent owner 已固定 `actor.black_shark_capital` 對應 `INSTITUTIONAL:FOREIGN:1`；該 Goal owner 不涵蓋本增補的 Belief owner。
- `BlackSharkRuntime` 會將 Belief diagnostics duplicate count 傳遞到 Goal diagnostics；wrapper 的 `reportedBeliefDuplicateUpdateCount` 不可由 engine duplicate counter推算（`BlackSharkRuntime.java:185-201`）。此 wrapper cursor 與整個 `BlackSharkBeliefDiagnostics` owner 排除於本 revision，並保留為 diagnostics continuation residual。
- Architect 於 2026-11-15 關閉六項 bounded source gates，crosswalk 見 [E3B.26 Phase](../implementation/PHASE_3B_10_E3B_26_CAREER_BLACK_SHARK_BELIEF_OWNER.md)。Repo 外 alias／reflection 與 permit replay／動態 lock interleaving 仍未證明。

### Constraints

- Career 一般查詢、UI 與未授權呼叫者不得取得 NPC Belief、Goal 或其他私人狀態。
- 不啟用 Career Belief、News 或 Event，不改變 mode transition、observation、queue、strategy、撮合、帳務與 RNG 行為。
- 不以舊 `RuntimeState`、`BeliefView`、E3A probe 或空集合替代權威 owner state。
- E3B 不接正式 storage、all-owner frame、restore、save/load 或 publish；`CareerStorageCapability` 維持 `UNSUPPORTED`。
- 不增加 OrderBook engine lock 依賴；若既有 root→model capture cut 不能序列化全部相關 writer，Phase 必須保持 Pending，不得自行增加鎖或猜測。

### Decision

1. 建立 `CAREER_BLACK_SHARK_BELIEF/PRIMARY` revision 1 owner DTO，固定單一 `PRESENT` slot：`actor.black_shark_capital`／`INSTITUTIONAL:FOREIGN:1`。身份錯綁、缺 owner、未知 revision、非 trusted origin、未證明的 field source 或 capture cut 均 fail closed；owner-only DTO 的 production continuity 與全體 state coverage 分別維持 `UNKNOWN_UNPROVEN`／`INCOMPLETE`，不得因此偽稱 all-owner/full-frame 可用。`BELIEF_OFF` 不等於 `DISABLED`。
2. Capture identity 保存並核對 CareerId、generation、origin、day、phase／phase epoch、logical tick、symbol 與固定 actor／participant／wrapper／Belief runtime 綁定。
3. DTO 保存以下權威原值，不推導或正規化：
   - model 的 cached `blackSharkBeliefRuntimeMode`；
   - runtime actor ID、active／requested mode、`maxBeliefEntries`、`maxContributorsPerKey`、`lastObservationTick`、`lastSubmissionObservationTick`、`lastEvidence`、實際 `lastView`；
   - `currentTickExecutions`、`nextTickExecutions` 的原始元素與各自順序；
   - `processedNewsIds` 的完整成員；
   - `ActorBeliefEngine.ContinuationState` 的 version、owner、update／decay／capacity policy、last update tick、update／duplicate counters、每筆 belief key、raw signed score、`firstObservedTick`、`lastEvidenceTick`、`lastContradictedTick`、最後 evidence category 與 contributors。
4. `lastView`、engine state、ticks、queues 與 News IDs 各自保存，不相互重建。Snapshot 不假設其值一定相等，也不執行 observation、decay 或狀態修補。即使 `BELIEF_OFF`，仍需複製當下實際狀態。
5. DTO 及子集合 immutable、detached，不回傳 live runtime、engine、actor 或 mutable alias。Queue 保留原順序；`processedNewsIds` 保留集合成員語義，不由 mode 推定或清空。
6. Root 使用 private-constructor、thread-bound、one-use permit 綁定 exact root/model/lineage/stamp；model 核對 fixed roster 後，使用 actor-specific child permit 綁定 runtime、actor、thread 與同一 stamp。固定鎖序為 root → model lifecycle → Belief runtime monitor → engine monitor；不可在 actor monitor 內反向取得 root/model、呼叫外部 callback、取得 OrderBook lock 或執行 I/O。錯綁、重用、stamp 改變或失敗均 fail closed；permit 於 `finally` 撤銷。
7. 本 revision 排除整個 `BlackSharkBeliefDiagnostics` owner 的 metrics、trace、view、其自己的 `lastEvidence`、ticks 與 counters，以及 wrapper `reportedBeliefDuplicateUpdateCount`。這不排除 `BlackSharkBeliefRuntime.lastEvidence` 或 engine 原始 counters；它們仍依前述欄位保存。排除項目是 diagnostics continuation residual，故本 owner 不宣稱涵蓋 Black Shark 全部私有狀態。若 source gate 發現其參與 gameplay decision，須重開本增補；不得從 engine counter 推算 wrapper cursor。
8. 本 owner 只允許 source gate 已證實的 Career mode policy；未知／未支援 mode 或 model/runtime binding 不符時拒絕 capture。Career News 仍依 E3B.R2 維持 disabled，但仍逐欄捕捉 `processedNewsIds`。

### Alternatives 與 Trade-offs

- 沿用舊 `RuntimeState`／view restore 會丟失 raw score、last submission tick、已處理 News IDs 與 `lastEvidence`，拒絕。
- 因 Career 目前 OFF 而只記錄 disabled 會假設 owner 為空，拒絕。
- 將 Belief 合併進 E3B.20 Goal DTO 會混合不同 owner 和 revision，拒絕。
- 公開 actor／engine getter 會暴露 Career 私人資料與 mutable alias，拒絕。
- 獨立 DTO 和受限 permit 增加內部型別，但保留 owner 邊界；排除 diagnostics 縮小此切片並留下後續 continuation residual。

### Migration、Compatibility 與 Rollback

- 六項 bounded source gates 已由 Architect 於 2026-11-15 複審關閉，證據與 residual 記於 E3B.26 Phase；依核准範圍已新增 revision 1 DTO、root/model permits 與唯讀 copy seam，不修改既有 gameplay writers 或舊 restore。production compile 通過；獨立 review 狀態見 Phase。
- Legacy／Sandbox 的 mode、runtime、capture／restore 與診斷行為不變；Career 一般 query 不新增私人資訊；既有 V1／V2 bytes 不修改。
- Rollback 可移除此 owner DTO、permit 與 capture seam，不回復 gameplay state 或改寫存檔。回退後 owner coverage 未覆蓋，未來完整 frame 必須 fail closed；Career storage 持續 `UNSUPPORTED`。

### Source Gate Closeout、Reopen Trigger 與 Phase Restrictions

Architect 於 2026-11-15 確認 Phase bounded source crosswalk 足以支持 owner-only implementation，六項 gate 可關閉且無未解 P0/P1。核准範圍僅限此 owner 的 detached capture；動態 alias、permit replay、lock interleaving 與非空狀態仍是 residual。若實作發現 trusted Career instance 有 repo 可達 mutable alias，立即停止並重開決策。

以下來源條件是本決策的 implementation guard 與 reopen criteria：

1. **Career alias：**盤點 trusted factory、bootstrap、root claim，以及 actor／wrapper／Belief runtime getters、restore/test seams，確認 Career 可達 live alias 的限制與同步方式。
2. **Writers：**追蹤 mode request/apply、pre-decision observe、submission、committed fill、settlement queue、restore 及 indirect call；證明所有 Career 可達 writer 可由同一 capture cut 序列化。
3. **Lock order：**盤點 runtime、engine、diagnostics、wrapper monitors 與 reverse route；不能由局部 `synchronized` 推定全路徑安全。
4. **Diagnostics：**盤點 diagnostics、`reportedBeliefDuplicateUpdateCount` 及 Goal diagnostics 的 readers/impact，確認排除不影響 gameplay；否則停止並重開決策。
5. **Mode／identity：**證明 trusted bootstrap mode、model cache/runtime 關係及固定 FOREIGN participant 綁定；不支援或未知值拒絕 capture。
6. **Failure representation：**source review 確認 DTO 捕捉的是同一 capture cut 的當下權威原值；若 runtime／engine/view/tick 關係無法安全表示，拒絕 capture，不補預設值、不重排、不修復。
7. **Restore boundary：**本 Phase 不提供 restore。E3C 在承諾續玩前，須另行定義 raw engine、actual view、queues、News IDs、mode、跨 owner consistency 與 diagnostics 的 restore 契約。

在新增 Career Belief/News、改鎖序或 writer admission、發現未受控 Career alias/跨 thread writer、證實排除 diagnostics 影響 gameplay、改變 owner revision/data ownership，或要求 restore/publish 時，重開本增補及相依 ADR。不得接 all-owner frame、storage 或宣稱 Career 可存讀續玩。

## Addendum：E3B.25B-D Career root Public-Intelligence producer bridges（2026-11-16）

### Context

E3B.25B-C 已建立 detached append-only archive/preflight primitive 與 root-private preparation/failure scaffolding，但尚未接上正式 tick。D 要在 model tick 前完成 no-op admission probe、capacity/sequence preflight，再由可信 root 呼叫既有 journal producer。`GameSessionRuntime` 與 journal/model 位於不同 Java packages，跨界接線需要固定用途的 public bridge。原 ADR 禁止一般公開 transition-owner API，故這些 bridge 必須由本增補逐一授權並以私有建構的 one-use capability 限制可達性。

### Current-State Evidence

- Root 持 root/model lifecycle locks 時先呼叫 `StockMarketModel.runSimulationTickFromRoot()`，再呼叫 `SimulationOwnedPublicIntelligenceJournal.produce(model)`；現行兩步不是原子交易。
- Model 在 `runSimulationTickWithLifecycle()` 中先驗 lifecycle、root permit、committed-trade freeze 與 settlement failure，最後才把 paused／非交易階段分類為 no-op；目前沒有獨立 preflight probe。
- Journal source append 立即更新 transition counters、drop count 並可能淘汰舊 bounded records；只用 confirmed watermark 過濾 candidate 不足以還原這些副作用。
- C archive-local high-water 只證明 archive append；在 D 完成 source commit 前，不能把它解讀為 source/archive confirmed prefix。
- Root 的 live journal field 為 private；已檢查的 production call sites 經 `GameSessionRuntime`。`PublicMarketFactProvider` 只保存 detached facts/cache，不保存 model/order/trade reference，model capture 是同執行緒重入。這是已檢查 source 範圍證據，不代表 repo 外 alias 或動態無死鎖證明。

### Decision

1. **限定授權的 bridge symbols。**以下 method/type 名稱可依 Java 命名慣例調整，但呼叫形狀、能力與下述限制不可擴大：

   ```java
   // StockMarketModel
   public final boolean probeCareerRootTickEligible(
       CareerRootPermit rootPermit,
       CareerTickProbePermit probePermit);

   // SimulationOwnedPublicIntelligenceJournal
   public synchronized long prepareCareerHistoryFromRoot(
       StockMarketModel model,
       CareerHistoryPreparationPermit permit);
   public synchronized boolean cancelCareerHistoryPreparationFromRoot(
       StockMarketModel model,
       CareerHistoryPreparationPermit permit);
   public synchronized void produceCareerHistoryFromRoot(
       StockMarketModel model,
       CareerHistoryWriterPermit permit);
   public synchronized void completeCareerHistoryFromRoot(
       StockMarketModel model,
       CareerHistoryCompletionPermit permit);
   ```

   每個新增 Permit 都是 `public static final`、private constructor，由可信 `GameSessionRuntime` 簽發；綁 exact root、model、journal、CareerId、generation、current thread、preparation/pass stamp 與用途。不得提供可回傳 root/model/journal/archive/reservation 的 getter、任意 callback、caller operation、可重用 owner handle 或一般 archive writer。Bridge 必須先驗證 root/model lock 已由同一執行緒持有；journal monitor 內不可首次取得或等待 root/model locks。錯綁、過期、重放或跨執行緒呼叫只拒絕該呼叫，不得凍結其他 root。

2. **Probe 與 no-op 次序。**`probeCareerRootTickEligible` 僅回傳 eligible/no-op，不執行 tick 或 producer。它必須保留現有 root permit、巢狀 `activeCareerRootPermit`、model lifecycle/account mutation lease、closed／retired／detached／RESTORING、committed-trade freeze、settlement failure 檢查順序；只有這些拒絕條件全通過後，才檢查 paused／非交易階段。Probe 使用的 temporary thread-local／permit 必須在 `finally` 撤除，mutation lease 在返回前釋放。不得把既有錯誤重新分類成 no-op。

3. **Preparation 與 active pass 分離。**No-op probe 通過後、任何 reservation 前，使用 preallocated primitive holder 設定 exact preparation identity；此時沒有 active pass 或 failure authority。Checked capacity／14-slot／sequence／`timeStep + 1` preflight 成功後，才把 preparation 升為 active pass 並簽發 failure authority。只允許在標記 `TICK_STARTED` 後 consume authority。已證明無 mutation 的 post-reservation no-op 仍須清 reservation、revoke authority、證明 sequence/high-water 未變；cleanup 確認後維持原 scheduler。Clean `PREVENTED` 停止當前重複排程以避免 hot loop；明確 start 可重試。Cleanup unknown 以 exact preparation identity 走 emergency latch。

4. **每筆 source staging 與 archive commit。**保留現行 L1/L2 producer 順序、evidence 與 record 欄位。每筆候選在建立 record/evidence 前，先寫入 primitive pending sequence/pass stamp；sequence 不回收。然後依序：

   1. 將 record 暫存在 journal private single-candidate staging slot；此時不得更新 public transition counters、dropped count、cursor、retained count，也不得因 candidate 淘汰舊 confirmed record。
   2. 將 record append 至 C archive。
   3. 將 provisional source record commit 到 bounded deque，套用其 counters 與 retention。
   4. 最後推進獨立的 source/archive confirmed high-water。

   C archive-local high-water 不等於 dual-write confirmed high-water。只有完整的 source staging、archive append 與 source commit 都成功後，confirmed high-water 才能前進；正常完成後兩種 high-water 必須一致。任一步結果未知即保留此前已確認前綴、標 pass `IN_DOUBT`，不可重播或回收候選 sequence。

5. **Pass 完成與最終失敗窗口。**Producer 只有在 L1/L2 states、source/archive records、views、current caches、tick 與 counters 都更新後才可完成；零筆 eligible pass 仍記錄完成且不消耗 sequence。Root 在 archive completion 前先撤銷一般 failure authority；從 revoke 到 root 最終 finalize 之間，preallocated active identity 與 permit-independent emergency fallback 必須保持有效。若 archive 已完成但 root finalize 失敗，root 仍須記錄整體 `IN_DOUBT`、sticky-stop 並禁止 capture/full-frame；不得宣稱整體 pass complete，也不得依賴已清除的 archive reservation 執行 fallback。所有 tick started 後的未知結果不回滾交易或 tick。

6. **History latch 後的資訊讀取。**在 Career 中，遇 public-intelligence history latch 時下列路由使用固定安全 unavailable 結果；不得回空集合、成功 cursor、已過期或部分 workspace：

   - 整個 `readFormalTradingWorkspace`。
   - `readPublicMarketIntelligence`、`readParticipantActivity`、`readPublicTransitions`、`publicIntelligenceHeadCursor`、`publicIntelligenceMetrics`、`readPlayerResearchWorkspace`。
   - Journal retained-transition lookup、research evidence validation、Career owner capture 與 full-frame capture。

   原有 generation／retirement 入口驗證優先序不變。`readFormalTradingSnapshot`、`readPlayerNews`、`readCareerPublicTechnicalIndicatorSamples`、帳戶、工作委託、成交及五檔等不依賴此 journal 的讀取維持原 availability；News 與技術指標不因本 latch 一概封鎖。研究 writes 由 B mutation gate 拒絕；retirement／cleanup 仍允許。UI 不屬 D。

7. **鎖與 trust。**沿用 `root lifecycle → model lifecycle → journal → provider/child → same-thread model re-entry → OrderBook engine`。Post-tick failure handler 只能在 journal/provider/engine monitors 與 model mutation lease 已退出，仍持有 root lifecycle lock 與 exact-bound model lifecycle monitor 時執行：先 reject，再 drain account aliases，再 sticky-stop scheduler，全部在外層鎖釋放前完成。只對 trusted fresh Career root 啟用 archive writer；untrusted/unknown Career、Legacy、Sandbox 繼續現有 bounded producer 行為。Coverage 從該 root journal 安裝後開始，不回填 bootstrap。

### 2026-11-16 實作澄清（沿用既有決策）

- **Source/archive 發布：**Architect 確認可採 copy-on-write 作為本增補第 4 項的實作方式。每筆 Career transition 在 archive append 前先複製 bounded source rows 與 L1/L2 counters，在候選上套用 append、retention/drop 與 sequence/high-water；候選建構失敗不會改已發布 prefix。Archive append 成功後，以單一 source-state reference 發布整個 confirmed source state。Legacy／Sandbox 繼續使用既有 bounded producer。這不改 archive-first 的可確認順序或 dual-write 契約，但會增加依 retention 上限變動的每筆配置與複製成本。
- **PREVENTED 與排程：**只有 archive/preflight 明確 checked overflow 且此前未改 reservation、sequence、authority 或 confirmed prefix 時，才可分類 `PREVENTED`。分類後 logical scheduler stop 先清 `running`／scheduler references，cancel 與 shutdown 分別嘗試；該 stop failure 不得重新進入 history `IN_DOUBT` fallback。Periodic runnable 在 tick 正常返回或 lifecycle rejection 被處理後，會在退出 root lifecycle lock 前再次核對 `running` 與 exact scheduler identity；若已 stop/replaced，當次即拋預配置無 stack termination Error，避免固定速率排程多排一次。稍後才進入的 stale runnable 也使用同一 termination Error。Cancel/shutdown 同時失敗與 restart 交錯尚無動態 fault-injection 證據，保留為實作驗收 residual。
- **Mutation lease：**gate 在取得 read lock 前配置應用程式 `MutationLease`，取得後以 `finally` 解鎖任何未交付 lease 的失敗路徑。此修正不涵蓋 JDK 17 `ReentrantReadWriteLock.readLock().lock()` 內部部分 acquire 後發生的 OOM 或非同步中斷；若要求保證該 JVM 內部失敗，相關 AC 不可標 PASS。

### Alternatives 與 Trade-offs

- 不加入任何 public bridge，無法從 root 在 tick 前安全執行 probe/preflight 後再通知 journal 寫 archive；拒絕，因而無法完成 D。
- 只以 confirmed watermark 過濾 records 不足以保護 cursor、metrics、drop count、retention eviction 或被淘汰的已確認 source；拒絕。
- history failure 後繼續提供舊 workspace 需要重建一致的歷史、cursor、counts、retention 與 views，超出 D 範圍；本決策採固定 unavailable。
- 回滾整個 tick/成交要求現有撮合與帳務具備跨系統原子性，不成立；拒絕。

固定用途 public bridge 增加少量 Java method/type surface 與 permit 驗證責任；private constructors、精確 binding、一次性 state、無 getter/callback 可將一般可達性限於可信 root。此增補只授權上述 symbols，不豁免未來一般 owner API 的 Architecture Gate。

### Compatibility、Migration 與 Rollback

- 不改 Career save format、V1/V2、Career storage `UNSUPPORTED`、撮合/帳務、G-06／News、技術指標、Legacy／Sandbox 或其他 history owners。
- 新 bridge 只在 trusted fresh Career root 使用；固定 no-op/probe admission order 需由 implementation tests 證明與現行 model tick一致。
- Runtime rollback 前停止應用並退役 live roots；不 hot-remove latch、active pass 或 scheduler stop，不回滾已完成交易、不重播 producer、不重建歷史。文件 rollback 保留 A/B/C 結案證據。
- VM crash／process kill 不由 in-memory latch 保證；Career replacement/rebind/restore 在 E3C 前另行重審。

### Reopen Trigger

新增一般 owner/archive getter 或任意 callback、擴大 bridge 可達性、改 producer order、14-slot／sequence／confirmed-prefix／retry／failure semantics、coverage 起點、query unavailable 分類或 lock order，或於 E3C 開啟 storage/replacement/rebind 時，重新送 Architect 並重開本增補。發現 reverse wait、跨 thread callback、account alias lease 反向等 root/model 或新的 journal live alias 時立即停止 producer wiring。

## Addendum：E3B.25B Coverage-start representation 與 authority finalization（2026-11-16）

### Context 與 Current-state Evidence

E3B 核心決策與 E3B.25A 要求每個歷史 producer 另存 coverage start、confirmed high-water 與最後完成 pass tick；E3B.25B-D 又要求在 archive completion 前撤銷一般 failure authority。Parent acceptance source review 發現：

- `GameSessionRuntime.runSimulationTick()` 的成功與 no-op 分支有顯式 revoke，例外經 dispatcher／fallback revoke，但外層 pass 沒有 literal `finally` 最終撤銷。
- trusted fresh `SimulationOwnedPublicIntelligenceJournal` 建構時已收到 `initialTick`，但只把它寫入會隨 producer pass 更新的 `lastProducedSimulationTick`；目前 Career owner snapshot 與 archive metadata 沒有獨立 coverage-start 欄位。
- archive 第一筆記錄不能表示安裝 cut：空 archive 與一個或多個零筆 pass 均無首筆 transition；不得用當下 tick、首筆 event tick 或 `lastCompletedPassTick` 回填安裝 baseline。

### Decision

1. **Authority finalization：**在既有 root/model lifecycle boundary 的 pass `try/catch/finally` 中，依 exact preallocated pass identity 與 preparation stamp 執行冪等、無 callback 的最後 revoke。保留 archive completion 前與 no-op cleanup 前的顯式 revoke；catch 必須先完成既有 consume／emergency fallback 的 reject → account drain → scheduler logical stop，finally 才作最後保險。任何 revoke 不得清除新 pass、改寫 failure state 或跳過 freeze。
2. **Coverage baseline owner：**`SimulationOwnedPublicIntelligenceJournal` 私有保存 constructor `initialTick` 為不可變 `coverageStartTick`。可信 root/model capture 只在既有 exact binding/quiescent boundary 中讀取它，傳入 detached `CareerPublicIntelligenceOwnerSnapshot`；owner DTO 新增獨立欄位與 accessor，revision 從 2 升至 3。不得改 public `TransitionArchiveMetadata` record constructor。
3. **Coverage semantics：**baseline 是 trusted fresh journal 在 root claim lock cut 安裝時的 model tick。它只界定 journal 安裝後的 producer coverage window，不代表 bootstrap、raw market history 或 model tick 全原子成功。空 archive與任何數量的零筆完整 pass 都保留同一 baseline。現有 archive sequence/high-water 初值為 0，第一筆 transition 使用 sequence 1。
4. **Provenance與 completeness：**沿用 snapshot 既有 CareerId、journal generation、trusted root/model capture permit 綁定。capture 驗證 baseline 非負，且不晚於 captured authoritative simulation tick 與 journal `lastProducedSimulationTick`；coverage completeness 仍依既有來源/drop state 判定，新增 baseline 不得把 `UNKNOWN`／`INCOMPLETE` 升格為完整。沒有可信 fresh-install provenance 的舊、外部或未知 lineage 保持 `UNKNOWN`／`INCOMPLETE`，不猜測、不回填。

### Alternatives 與 Trade-offs

- 以首筆 archive entry 作 coverage start：拒絕；空 archive與零筆 pass 無法表示較早已存在的受保護安裝 cut。
- 僅以 Phase 文件描述安裝時間：拒絕；無法從 detached owner snapshot 重建或審核該欄位。
- 修改 public archive metadata record：拒絕；installation baseline 屬 owner provenance，不是 archive pass-local metadata，且會擴大既有 record contract。
- 新增 final revoke 有一個小型冪等 cleanup；獨立 snapshot 欄位使 revision 增加一次並保存少量不可變狀態，不改 runtime gameplay 或使用者可見行為。

### Compatibility、Migration 與 Rollback

- 僅 trusted fresh Career journal capture 能提供 revision 3 的 `coverageStartTick`；使用舊 revision 或缺失／未知來源的狀態不可補預設值，必須維持 `UNKNOWN`／`INCOMPLETE` 並拒絕宣稱完整 coverage。
- 目前 Career storage 為 `UNSUPPORTED`，沒有已發布存檔格式需要遷移；不改 V1/V2、Legacy/Sandbox、撮合、News、G-06、UI 或 storage capability。
- 回退前先停止應用並退役相關 live roots；回退後沒有可信 baseline 的 state 維持不完整。不可從現在 tick 回填、重播 producer 或熱移除 failure gate。

### Reopen Trigger 與後續 Phase Boundary

改變 coverage 起點、bootstrap 納入範圍、producer source/order、authority/failure semantics、lock order、generation rebind，或開啟 Career storage/restore 時重開相關 ADR。後續 implementation Phase 僅處理 idempotent finally revoke 與 revision 3 owner-only baseline capture；需新增空 archive/零筆 pass baseline、首筆 transition 後 baseline 不變、revision 3 與缺乏 trusted provenance 維持 unknown 的 focused evidence。所有 Career player-facing behavior、other owners、save/load/restore、UI 與 gameplay tuning 均不在 scope。

## Addendum：E3B.25B Trusted Internal Failure Containment（2026-11-16）

### Status

`ADOPTED_AND_IMPLEMENTED_FOR_E3B_25B_FAILURE_CONTAINMENT_FOLLOWUP`。此補充只處理可信 root 內部 failure dispatcher 遇到 pass identity 不一致時的最後 fail-closed 行為；不改玩法、跨 root 授權、資料 owner 或存檔格式。E3B.25B-F 與受影響 B/D/parent AC 已完成 targeted implementation/re-review，結果為 `PASS_WITH_RESIDUAL`、無未解 P0–P3；各 Phase 保存驗收證據與限制。

### Context 與 Current-state Evidence

以下 source gap 是 E3B.25B-F 實作前的狀態與觸發原因；修正後 runtime 與 residual 以本 addendum Decision 及 Phase F 的最新驗收記錄為準。

- B Phase AC3 明定 root-private handler 若發現內部 identity 不一致，必須關閉自己的 cell、標記 failure 並停止；外部無效 permit 只拒絕，不得凍結其他 root。
- `GameSessionRuntime.failCareerHistoryPassClosed()` 會在 freeze 未完成時重試 normal handler 或 emergency fallback。現有 fallback 在 reject 自有 cell 前先依賴 pass、stamp、thread、model、journal、CareerId 與 generation identity；若可信內部 pass identity 持續不符，fallback 可反覆失敗，account gate cell 尚未拒絕。
- `UserAccount` account aliases 透過 `CareerAccountMutationGate` 的共享 mutation lease；該路徑本身不取得 root/model lifecycle locks，因此只持 root/model locks 不能替代 reject bit 與成功的 write-barrier drain。
- trusted root 在建構 claim 時已綁定自身 cell、原始 model、root permit、journal、CareerId 與 generation。Career storage/replacement 目前維持 disabled；現行 `careerHistoryFailureBinding` 僅於 constructor claim 寫入一次，但欄位尚非 `final`。
- 上述是 source-level 失敗路徑證據；不代表已證明正常執行必然觸發 identity mismatch。

### Constraints

- 不改 Career gameplay、tick／成交結果、producer 順序、history coverage、Legacy／Sandbox、V1/V2、Career storage `UNSUPPORTED`、UI 或 public API。
- 不新增 public callback、呼叫者 boolean、一般 owner API 或可偽造的 internal permit。
- 外部錯誤、過期、重播或跨 root permit 維持拒絕該呼叫，不凍結來源或目標 root。
- account drain 只使用先前固定並驗證的原始 root/model binding；不依錯誤 pass、stamp 或可替換的 current slot 尋址。
- 繼續遵守 `reject → successful account drain → logical scheduler stop`，無 timeout；不能證明 binding／lock 時不得猜測 model 或假稱完成。

### Decision

1. **可信內部入口：**只有本 root 持有原 root/model lifecycle locks 時執行的 private root-owned tick failure、cancellation 或 pre-tick cleanup route，才可啟動 internal containment；包含 lexical catch／dispatcher 及其直接呼叫的 private cleanup handler。不得根據 permit 自述 root、caller flag 或失敗中的 pass identity 授予 internal containment 資格。
2. **先 latch own cell：**健康的 post-tick 路徑仍可先驗證並 consume 現有 one-use permit，以保留 B AC2。若 trusted lexical dispatcher 的 normal authority validation／consume 回報 pass identity mismatch 或拋錯，trusted caller 返回後的第一個 failure action 必須以預綁的 `this.careerHistoryFailureCell` 寫入 primitive volatile rejection bit；invalid handler 本身不得再用 `isCurrent...` 或其他 pass/stamp 判斷延後 fallback。fallback 不依賴正在失敗的 pass、stamp 或 permit，且不得透過不可信 identity 尋址其他 root、cell、journal 或 model。trusted 身分來自 root-owned lexical catch 與已持有的原 root/model lock，不來自 permit 自述。
   Clean preflight `PREVENTED` 只由本次呼叫的 method-local primitive outcome 表示；只有 checked overflow 已確認發生於 mutation/reservation 前，且 `recordCareerHistoryPreflightOverflow()` 成功後才設置。若 record／cleanup 自身失敗，outcome 不設置並走 trusted failure dispatcher；已確認 outcome 後 scheduler stop 的 cleanup exception 保留既有 `PREVENTED` 分類。
3. **固定 original binding：**`careerHistoryFailureBinding` 在 constructor claim 暫存並於 claim 返回後、scheduler 啟動前設為 private final；非 trusted origin 保持 null。這提供一般程式碼層級的 no-rebind 保護，但不能取代 failure path 對 model、root permit、鎖與 gate 的 runtime 驗證，也不涵蓋任意 JVM 記憶體破壞。
4. **預配置 failure progress：**在 root construction 時預配置 private primitive progress state，分別記錄 `IN_DOUBT`、成功 drain、logical scheduler stop；不在 failure path 配置新狀態物件，且不以損壞的 pass/stamp 判定完成。只有實際 drain 成功才能標記 drain 完成；只有 `running == false` 且 scheduler future/service references 均已清空，才能標記 logical stop 完成。
5. **Drain boundary：**reject 後，只有已驗證的 exact original binding 與原 root permit 可呼叫原 model account-alias drain bridge。若無法證明原 binding 與目前持有的 model lock 相符，只保留 own cell rejected／`IN_DOUBT`，不得 drain 猜測的 model、不得宣稱完成，也不得 timeout 後正常釋放鎖。
6. **Failure order 與 diagnostics：**保持 `reject → successful account drain → logical scheduler stop`，全部在 root/model lifecycle locks 釋放前完成。Archive `IN_DOUBT` 標記及 suppressed diagnostics 為 best effort，不能阻擋 first reject，亦不得藉 malformed pass 改寫錯誤 journal。實體 executor cancel/shutdown 可能失敗，不能將 logical stop 說成實體停止已證實。
7. **Permit revoke：**finally revoke 本次實際持有的 local permit，僅當其私有 root identity 為 `this` 才可撤銷；不得因壞 stamp 阻止 revoke，也不得撤銷 foreign permit。保留 archive completion 前既有的提早 revoke，但同樣先核對 `permit.root == this`。若 permit 發出途中失敗且 local reference 尚未取得，rejected cell 必須使其不可再用；僅在可安全證明屬於本 root 時冪等撤銷。
8. **External authority compatibility：**`handleCareerHistoryFailure()` 對錯誤、過期、重播及跨 root permit 仍先拒絕，不進入 internal containment，不 latch 任何 root 的 cell。

### Alternatives 與 Trade-offs

- 在 trusted lexical dispatcher 已收到 invalid result 後再做 `isCurrent...`／stamp 二次分類：不能履行 AC3 的 own-cell fail-closed 要求；拒絕。
- 放寬所有 fallback 的 identity 檢查：可能讓外部或跨 root authority 凍結其他場次；拒絕。
- 採用 lexical private tick catch、constructor 綁定的 own cell／original model 與預配置 progress state：增加少量 root-private 狀態與 constructor wiring，但可把 internal mismatch containment 與 external permit validation 分開。

若 alias reader 永不退出，drain 仍可能無限等待且保留 root/model locks；若無法證明 original model binding，場次只能維持 rejected／pending。VM/process crash、JVM lock 內部 OOM 與 executor 實體停止仍不保證有限時間完成。

### Migration、Compatibility 與 Rollback

- 不新增或變更公開 API、Career schema、V1/V2、Legacy/Sandbox、撮合／帳務、news、G-06、owner DTO 或 storage capability。
- 原有 live root 若已進入 in-doubt，不得清除 sticky rejection 後繼續使用；rollback 前須停止應用並退役受影響 roots，不能重建 archive 或回滾已完成交易。
- 後續 targeted Phase 更新 B failure gate、D authority/failure evidence 與 parent AC；不得接 all-owner frame、Career save/load/restore 或 E3C。

### Reopen Trigger

若改變 original binding、root/model lock order、cross-root authority、external permit rejection、failure progress completion 條件、account drain semantics 或持久化格式，重新開啟本補充並重審相依 E3B ADR。若發現 repo 外 alias 或新的 reverse callback，先停止 producer wiring。

### 後續 Phase 限制與必要證據

建立一個 targeted runtime follow-up Phase，最少修正 B AC3/4/8、D failure/lock/authority-finally AC 與 parent AC2/3/5/10/11。使用既有 test-only reflection mechanism 覆蓋可信內部 pass 的 journal/stamp mismatch、own-cell rejection、原 account alias drain 後 logical stop、本地 permit revocation，以及錯誤／跨 root permit 仍只拒絕。執行 production compile 與修改範圍所需的既有 focused tests；不跑 full Maven suite、UI、stress 或 E3C，不新增 production test seam。完成後由獨立 Reviewer 重新審查受影響 call path 與 AC。

## Addendum：E3B.27 Kevin cadence、support 與 tactical cache owner（2026-11-16）

### 狀態

ADOPTED_FOR_E3B_27_OWNER_ONLY_DESIGN; SOURCE_CROSSWALK_PASS_WITH_RESIDUAL; DONE_WITH_RESIDUAL_RISK。此增補限定 Kevin cadence、support callback 與 tactical cache 的 owner-only detached capture，不改玩法、profile 數值、Risk／Goal／mode、Career storage 或 restore。Source crosswalk 與受影響 call-path implementation review 均為獨立 Reviewer `PASS_WITH_RESIDUAL`；AC1 `PASS`、AC2–AC6 `PASS_WITH_RESIDUAL`，無未解 P0–P3。Revision 1 capture、focused test 與 production compile 已完成，未驗事項保留為 residual。

### Context 與 Current-state Evidence

- E3B.20 named-agent runtime owner 已保存 Kevin Goal／history 等 generic runtime state，但未包含 KevinCadencePolicy、KevinRuntimeSupport 或 KevinTacticalPolicyAdapter 私有 cache；owner inventory 已指出 cadence/support 缺口。
- KevinCadencePolicy 保存 profile、goal、recheck/trade/rejection deadlines、fingerprint、reason、last source tick、計數器與 last evaluation；source evaluation、proposal、execution、risk outcome，以及 profile/mode/restore transition 會透過 synchronized support/runtime 路徑更新其中部分欄位。Goal history transition callback 本身只更新 diagnostics。
- KevinRuntimeSupport 的 proposal/tick cache 會由 onExecution 讀取並可能更新 cadence deadline；lastCadenceGate 亦參與同 tick proposal/tick 清除。這些欄位不表示 execution callback 尚未執行或已執行。
- KevinTacticalPolicyAdapter 的 lastDecision/tick 可由 KevinRiskPolicyAdapter 在 paused Goal recovery 路徑讀取。
- Career ProductionNewsRuntime 為 disabled policy；trusted Career capture 必須在 tactical monitor 內確認 newsObservation 為 null，並保留 E3B.R2 News-disabled gate。
- 正常 model tick 在 simulationLifecycleLock 內同步執行 Kevin proposal 與 execution callbacks；例外路徑可重新開啟 snapshot boundary，而 `onExecution` 不清除 proposal/gate/tick cache。因此 non-null proposal 不代表 callback 尚未執行，snapshot boundary 重開也不代表 callback 已完成；本 owner 逐欄保存原值並維持 UNKNOWN_UNPROVEN／INCOMPLETE。

### Decision

1. 新增固定 owner identity：CAREER_KEVIN_CADENCE_SUPPORT／PRIMARY／actor.kevin／RETAIL_INVESTOR:4／revision 1；狀態保留 UNKNOWN_UNPROVEN／INCOMPLETE。此 owner 不代表 Kevin 全角色或 Career 已可 exact continuation。
2. 保存 model kevinCadenceProfile 與 KevinCadencePolicy.profile 兩份原值，不假設相等。Profile 欄位為 enabled、tacticalRecheckIntervalTicks、tradeCooldownTicks、rejectionBackoffTicks。另保存 policy 的 currentGoalId、三個 deadlines、fingerprint class/hash、lastCadenceReason、lastSourceEvaluationTick、三個 source counters 與 nullable lastEvaluation；完整保留 Evaluation 欄位、sentinel、nullable 和原始 long 值。
3. 保存 KevinRuntimeSupport 的 aggressiveOpportunity、nullable lastCadenceProposal、nullable lastCadenceGate、lastCadenceProposalTick。proposal detached 保存所有欄位與有序 intents；intent 保存 side/type/quantity/price/reason。
4. 保存 KevinTacticalPolicyAdapter 的 nullable lastDecision 與 lastDecisionTick；decision 保存 action/order type/quantity ratio/price offset/confidence/reason/risk disposition。News observation 必須在 tactical monitor 下實測為 null；非 null 即拒絕 capture。
5. 排除 KevinGoalDiagnostics 與無狀態 LegacyBotDecisionTacticalAdapter 物件引用；diagnostics continuation 明列 residual。不要因不同 cache 的 tick、goal、profile 或 nullable 值不一致而修復或拒絕；只依 DTO 結構與核准 gate 驗證。
6. 建立 Kevin 專用 private-constructor、thread-bound、one-use root→model→actor permit，不重用 Black Shark 或 named-runtime permit。綁 exact root/model/CareerId/generation/day/phase/trading tick/phase epoch/simulation tick/symbol/coordinator/named runtime/retail[3] participant/paired strategy/thread；各層於 finally revoke。
7. Capture lock order：root lifecycle → model lifecycle → Kevin coordinator → support → cadence；釋放 support/cadence 後，在同 coordinator/model cut 內讀 tactical monitor。禁止 child lock 內反向取 model/runtime/coordinator、執行決策/callback/RNG/I/O 或取得 OrderBook/account locks。
8. 只有 source crosswalk 證明 writer 受 model lifecycle 序列化、Career 不暴露 mutable alias、restore-only writer fail-fast、tactical News 為 null 且 identity/stamp 可驗，才可進 runtime implementation；否則維持 Pending。
9. E3B.27 revision 1 必須拒絕所有 `CLOSE_PENDING` capture（包含 1,200 trading ticks）；`AFTER_MARKET`／1,200 的 identity stamp 仍可接受，但 live capture 仍須通過既有 trusted/quiescent gate。此窄幅 owner phase boundary 與 E3B.11 peer owner 一致，close-pending capture 留待 E3C；不得因此改動 shared readiness gate 或開啟 save/restore。

### E3B.27 核准的 Java public bridge surface

`public` 只為跨 package 固定用途 capture bridge 與 detached value DTO 開放。它新增 Java symbol，但不改既有 gameplay/query/command API 的簽名、資訊可達性或行為。核准範圍如下；實際方法名稱可依專案命名一致性微調，責任、參數型別與授權範圍不得擴大：

- `persistence.session.GameSessionRuntime`：新增 `public static final CareerKevinCadenceSupportOwnerCapturePermit`；private constructor，只能由 root 在既有 root lifecycle 中簽發，僅供 model consume/驗證。新 root capture 入口保持 package-private，不新增 public root query。
- `model.StockMarketModel`：新增 `public static final CareerKevinCoordinatorCapturePermit` 與唯一 `public final captureCareerKevinCadenceSupportOwnerSnapshotFromRoot(rootPermit)` bridge。兩者只授權 exact-bound model capture，不提供一般 owner getter。
- `model.agent.KevinGoalCoordinator`：新增 `public static final CareerKevinTacticalCapturePermit` 與唯一 `public synchronized captureCareerKevinCadenceSupportOwnerSnapshotFromModel(modelPermit)` bridge；只複製本 addendum 的 owner 欄位。
- `model.agent.policy.KevinTacticalPolicyAdapter`：新增唯一 `public synchronized captureCareerKevinTacticalStateFromCoordinator(tacticalPermit)` bridge，只回傳 detached lastDecision/tick 並檢查 `newsObservation == null`。
- `model.CareerKevinCadenceSupportOwnerSnapshot`：可為 `public final` immutable DTO，並公開跨 package 必需的 immutable value types/accessors；不得包含 live root/model/actor/runtime/strategy/permit reference，也不得有一般 public construction 或 publish 路徑。
- `KevinRuntimeSupport`、`KevinCadencePolicy` 的 copy seam 位於 coordinator 同 package，保持 package-private；若 `NamedAgentRuntime` 需 binding helper，也限 package-private。不得新增 public raw-state getter、任意 callback、permit factory 或 Career player query。

Permit 必須 private-constructor、thread-bound、one-use、exact-bound，錯誤 permit 在讀取 owner 前拒絕；permit 不得由 DTO/getter/callback/query 外洩，各層在 `finally` revoke。Child monitor 內只驗證已綁定能力與持鎖條件，不得反向取得 root/model/coordinator；完整 stamp 在進入 coordinator 前及返回 model 後重驗。此表面僅核准 E3B.27；若需要一般 getter、可公開簽發 permit、擴大查詢可達性或改變 owner/lock/capture boundary，須重開 Architect review。

### Alternatives、相容性與回退

- 只保存 cadence deadlines 會丟失 proposal/gate/tick 與 risk assessment 所需 cache；拒絕。這些 cache 不標記 execution callback 的完成狀態。完整 diagnostics history 屬非 authoritative diagnostic state，排除並列 residual。
- 不改 runtime decisions、cadence 初值、Legacy/Sandbox/News 行為、既有 public gameplay/query/command API、save wire 或 CareerStorageCapability。唯一新增的 Java public symbols 限於上方核准的固定用途 bridge 與 immutable DTO；不做 restore、all-owner frame、publish 或 save/load。
- 回退只移除此 DTO、permits、capture seam 與文件；不回退 gameplay state、不重設 live cadence。

### Reopen Trigger 與 Phase Evidence

若變更 owner identity/manifest、News policy、permit authority、lock order、capture boundary 或 callback/thread model，或需要納入 Risk/mode/Goal/restore，重開本增補。若未來 E3C 要捕捉 `CLOSE_PENDING`，須按 close transaction consistency 重新決定 phase boundary。E3B.27 仍須處理其他 actor Belief/support/mode、all-owner consistency、E3C 與 E4；此 owner 完成不代表 Kevin 全續存。

E3B.27 Phase 必須 crosswalk ensureGoalBeforeStrategy、paused recovery、prepare/execution/settlement、committed transaction、mode/profile setter、restore-only、exact reference binding 與 all callbacks；獨立 Reviewer 先審文件 gate。Implementation 只跑 production compile 與一個 focused class，覆蓋 non-empty cadence/cache、immutability、capture 不改 runtime、non-null Career News 拒絕、錯誤／重播 permit 拒絕與 partial capture fail closed；不跑 full Maven、UI、stress 或 E3C。完成後另作 affected-call-path re-review。

### E3B.27 Implementation evidence (2026-11-16)

- Implemented the detached revision-1 DTO and the fixed-purpose root→model→coordinator→tactical capture chain. The DTO preserves UNKNOWN_UNPROVEN／INCOMPLETE and does not include diagnostics, Risk/Goal/mode, restore, or persistence.
- Production compile passed. The single focused owner-snapshot test class passed 4/4, covering trusted factory capture, non-empty state copy with ordered intents, immutability/source detachment, non-null News rejection, partial-copy failure, cross-root/root-permit replay rejection, and `CLOSE_PENDING`/`AFTER_MARKET` identity phase behavior.
- The first independent implementation review found a P1 child-monitor/full-stamp re-entry; it was corrected by keeping child checks local and moving full root/model stamp validation to the model bridge before and after the coordinator call. The same review identified source-line drift, the close-pending boundary, and single-intent ordering evidence; current locators, the Architect ruling, and a two-intent assertion were added.
- Independent implementation re-review returned `PASS_WITH_RESIDUAL`: AC1 PASS; AC2–AC6 PASS_WITH_RESIDUAL; no unresolved P0/P1/P3. The review's public-surface P2 was closed by removing unused root/tactical helpers and narrowing root/model permit revocation visibility. Production compile passed after that cleanup; focused test remains 4/4 from the implementation run.
- Wrong-thread permit attempts, all child-permit replay/stale-stamp variants, dynamic lock interleavings, complete live trading-day phase flow, Legacy/Sandbox runtime parity, and complete dirty-tree diff attribution remain unverified. The owner remains `UNKNOWN_UNPROVEN`／`INCOMPLETE`; this review does not enable Career persistence or claim complete Kevin/Career continuation.

## Addendum：E3B.28 Career Kevin RiskRecoveryPolicy owner（2026-11-16）

### 狀態

`ADOPTED_FOR_E3B_28_OWNER_ONLY_DESIGN`。本 addendum 核准單一 shared `RiskRecoveryPolicy` 的 revision-1 detached owner capture；不改 Goal、mode、風險演算法、Career save/load/restore/publish 或玩家可見行為。

### Context 與 Current-state Evidence

- `KevinGoalCoordinator` 建立一個 `RiskRecoveryPolicy`，將同一個 instance 傳給 `GoalAwareRetailExecutionStrategy` 與 `KevinRiskPolicyAdapter`；capture 必須由 coordinator 持有的同一 instance 完成一次，不能沿兩個 consumer reference 重複讀取。
- `RiskRecoveryPolicy` 的權威狀態是 `requiredStableTicks`、`maxPauseTicks`、`trackedGoalId`、`stableTicks`、`lastEvaluationTick` 與 nullable `lastEvaluation`。`evaluate()` 和 `reset()` 會改變 continuation state；`captureState()` 只複製但其 `StateSnapshot` constructor 會 strip `trackedGoalId` 並驗證欄位，因此不得未證明可達值等價就直接當 exact DTO。
- `Evaluation` 是 immutable value record，包含 state/cause、risk flags、stable/pause counters、stop distance 與 reason code；DTO 要逐欄保存 nullable 狀態與原值。
- 新 Career 的 Kevin mode 預設為 `LEGACY`；E3B.20 擁有 Goal/mode，E3B.27 擁有 cadence/support/tactical cache 並明確排除 Risk。E3B.28 只補共享 policy owner，不啟用 goal-aware mode，也不宣稱它目前會改變 fresh Career 行為。
- E3B.27 已建立 trusted root→model→coordinator 的 exact-stamp、one-use capture 範本；新 owner 不得新增一般 raw getter或跨 session 查詢。

### Decision

1. 新增固定 owner `CAREER_KEVIN_RISK_RECOVERY/PRIMARY` revision 1，綁 `actor.kevin`／`RETAIL_INVESTOR:4`，origin `TRUSTED_FACTORY`；production continuity 標 `UNKNOWN_UNPROVEN`、coverage 標 `INCOMPLETE`。
2. 一次保存 shared policy 的兩個設定值、四個 runtime fields 與 nullable evaluation 的所有 scalar/enum/string 欄位。直接複製現有權威值；不呼叫 `evaluate()`／`reset()`、不推導或重建值、不把 null/sentinel 轉成其他語義。若保留 `StateSnapshot` 為中介，須以 source proof 證明 constructor 對所有可達值無損；否則增加 owner-copy exact seam。
3. coordinator 在 construction 時保留傳給兩個 consumer 的同一 policy reference；固定用途 capture bridge 只由該 reference 取得狀態。此 binding assertion 不改既有 consumer／decision 呼叫順序。
4. capture authority 採 root lifecycle → model lifecycle → coordinator monitor → policy monitor。root/model permit private-constructor、thread-bound、one-use、exact-bound；拒絕 stale generation、錯誤 root、錯執行緒與重播 permit 時，不讀取 policy fields；每層在 `finally` revoke。不得於 policy monitor 內反向取得 coordinator/model/root lock，不取得 OrderBook/account lock，不執行 callback、RNG、I/O 或策略決策。
5. 新增 detached immutable DTO，不含 live root/model/actor/runtime/strategy/policy/permit reference，不提供 public raw getter、general constructor、restore setter 或 player query。
6. 未來 E3C 必須使用此 owner DTO 與 E3B.20 Goal/mode 一起還原，並在 strategy 與 adapter 間重建同一 `RiskRecoveryPolicy` instance；本 Phase 不實作 restore。
7. 本 Phase 不變更 E3B.20 mode owner、E3B.27 cadence owner、Career `LEGACY` default 或 persistence latch。

### Alternatives 與 Trade-offs

- 不新增 owner：將遺失 Goal pause recovery 的穩定 tick／上一評估與原始設定，all-owner exact continuation 仍缺一個已辨識的 mutable state owner；不採用。
- 分別從 GoalAware strategy 與 risk adapter 讀取：會重複捕捉同一 owner，且兩個 synchronized 路徑可能形成不一致切面；拒絕。
- 把 Risk 塞入 E3B.27 DTO：違反 E3B.27 已完成且明確排除 Risk 的 owner manifest，混淆 owner revision；拒絕。
- 使用會 normalize 的通用 snapshot：若任一可達原始值被改寫，存檔續跑不再 exact；只可在完整 reachability proof 成立時採用。

### Migration、Compatibility 與 Rollback

此增量只建立 owner DTO 與 capture bridge；既有 Career decision、LEGACY mode、Goal、Legacy/Sandbox 行為、V1/V2 wire 及 `CareerStorageCapability` 均不變。Rollback 僅移除新 DTO、permits、capture seam、測試與文件；不改動 live policy 或既有 owner。

### Reopen Trigger

若實際 policy instance 不再由兩個 consumer 共用、發現 model lifecycle 外 writer／mutable alias、lock order 必須改變、需要變更 mode/Goal owner、或 exact copy 必須正規化／推導 state，停止 implementation 並重開本 addendum。若未來 E3C restore 改變 policy reference binding 或捕捉 `CLOSE_PENDING`，須一併重審 shared-owner restore contract。


### E3B.28 Implementation evidence (2026-11-16)

- The exact-copy source review showed that `StateSnapshot` is not lossless for all raw owner values: it strips `trackedGoalId` and rejects negative `stableTicks`, while `evaluate()` writes its incremented counter and tick before constructing the validating `Evaluation`. The implementation therefore uses a package-private synchronized `OwnerState` copy seam and does not change policy writers or decision behavior.
- `CareerKevinRiskRecoveryOwnerSnapshot` preserves the captured raw counter, sentinel, nullable evaluation and all evaluation fields. The focused test includes a negative raw counter fixture to prevent accidental normalization/rejection.
- Production compile passed; the focused test class passed 3/3. Independent implementation review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. Its P2 finding on the Phase DTO path was fixed; docs-only re-review returned `PASS`, no unresolved P0–P3. Permit interleavings, long-run overflow execution, full live Career behavior, Legacy/Sandbox parity and complete dirty-tree attribution remain residuals.

## Addendum: E3B.29 Career Public-Intelligence Research Bridge

### Status

`ADOPTED_FOR_E3B_29` (2026-11-16). This narrowly reopens the E3B.25A restriction on bounded research lookup and source expiry. It adds a Career-only query and attach route over the already confirmed L1/L2 transition archive. It does not change the existing bounded API, archive writer, archive retention, Career storage capability, or any player-facing attribution rule.

### Context and Current-State Evidence

- `GameSessionRuntime.readPlayerResearchWorkspace()` and `attachPlayerResearchEvidence()` currently use the bounded journal deque. `PlayerResearchNotebook` exposes at most 20 recent options and stores an immutable evidence snapshot after attachment.
- E3B.25B archives the confirmed Career root L1/L2 transition prefix. Its coverage remains `UNKNOWN` or `INCOMPLETE`; the archive begins at its trusted installation point and does not backfill bootstrap history.
- Existing L2 attribution is `UNKNOWN`. `PublicMarketActivityEvent` has no actor identity and its ring is bounded; L1/L2 transitions are not per-order events.
- E3B.25A explicitly preserved bounded lookup and source-expiry behavior. A separate archive query therefore requires this limited reopen.

### Constraints

- Career may query only player-public L1/L2 `PlayerPublicTransitionRecord` values from the exact trusted fresh Career root, model, journal, CareerId, and generation.
- Do not read or expose NPC Goal, Belief, portfolio, memory, private order, internal attribution, un-delivered News, or raw actor identity. Never infer or label an anonymous record as Main Force or Lin Guo-Xiong.
- Keep the existing bounded lookup, expiry, Legacy/Sandbox behavior, V1/V2 semantics, archive writer, event/news latches, matching and account behavior unchanged.
- Preserve the adopted 30-day retention and encoded/decoded size limits; this addendum does not add compression or persistence behavior.

### Decision

1. Add a Career-only detached page query. The first page anchors to its confirmed archive high-water. Continuation cursors bind CareerId, producer kind/instance, current session generation, the anchor high-water, and the next sequence boundary. The immutable cursor has no public constructor or setter and is issued only by the query producer. Pages are ordered newest to oldest and capped at the existing 20 research-source option limit. Each page copies only its returned records, not the entire archive.
2. Query validation requires the source confirmed high-water, source next sequence, and archive high-water to match; no active reservation, candidate, or outstanding failure authority; and no `IN_DOUBT` or sticky history failure. A mismatch or uncertain prefix returns unavailable. A proven no-op `PREVENTED` preserves and may expose the previously confirmed prefix.
3. Report the actual coverage start, last completed archive-reservation pass tick, archive-owned last pass outcome, confirmed high-water, and existing `UNKNOWN`/`INCOMPLETE` coverage. A root preflight prevented before archive reservation does not update archive metadata and does not alter the confirmed prefix. Unknown global/bootstrap coverage does not invalidate a record in the confirmed prefix, but empty results must not be described as proof that no activity occurred or that history is complete.
4. Add a separate archive-evidence attach route. It revalidates the current Career, generation, hypothesis, producer identity, and source sequence against the confirmed archive before deriving an immutable snapshot from the authoritative record. Player-selected support/refutation, per-hypothesis evidence limits, duplicate semantics, and the existing retained-source attach route remain unchanged. The existing `sourceCurrentlyRetained` field continues to describe only bounded-deque retention; archive availability is a separate projection.
5. The stable producer key remains `(CareerId, CAREER_ROOT_PUBLIC_INTELLIGENCE, PRIMARY, producer sequence)`. `(generation, sequence)` is only a current-session command handle. This phase does not add the stable key to each existing research evidence snapshot or prove cross-generation reuse; E3C must perform cross-owner identity/content verification and generation rebind before persistence.
6. Preserve lock order `root lifecycle → model lifecycle → journal monitor → archive monitor`. Do not expose a live archive owner, arbitrary callback, or whole-owner snapshot through the query API. Attach uses the existing Career mutation admission and performs no I/O or callback under owner monitors.
7. The journal's page and source-resolve methods require a root-issued `CareerPublicResearchArchiveAccessPermit` with a private constructor. Bind it to the active root/model/journal, trusted Career identity, generation, day stamp, purpose, and issuing thread; consume it once at the journal boundary and revoke it in the root's `finally`. Holding a journal reference alone must not grant archive access.

### Alternatives and Trade-offs

- Keeping only bounded lookup cannot recover still-archived older records for same-session research.
- Exposing the full archive owner expands capability and lifetime boundaries and copies the whole history on each request.
- Reconstructing from a UI listener or the 256-entry OrderBook ring cannot prove source order or completeness.
- Adding raw OrderBook events requires a separate source, commit, capacity, and lock-order decision.

The bridge improves same-session research over confirmed anonymous transitions. It does not provide per-order cancel/fill history, identify the actor behind a signal, or prove complete lifetime coverage.

### Migration, Compatibility, and Rollback

Implement the page DTO/cursor and archive read seam first, then a Career query facade and explicit archive attach gateway. Existing writers, bounded APIs, evidence expiry, formats, and old modes remain unchanged. No storage migration is introduced.

Rollback disables/removes only the new Career query and attach adapter. It must not rewrite the archive, research evidence, history latch, or transactions. Retire the live Career root before removing an active capability; Career is not durably stored yet, so unpersisted same-session data is lost if the process ends.

### Reopen Triggers and Later Work

Reopen this decision if the source producer, public vocabulary, coverage/failure semantics, lock order, raw-event history, actor attribution, compression, News, or cross-generation behavior changes. E3C and E4 remain separate: all-owner continuation, strict durability/restore, Career News and PRE_MARKET rules, Lin Guo-Xiong inference, Kevin's actor-local misjudgment, and their product tuning remain incomplete.

## Addendum：E3B.30A close cancellation proof prerequisite for daily summary history

### Status

`ADOPTED` (2026-11-17), paired with the E0 Career close lifecycle addendum and the narrow E3B.3 reopen. This decision changes only `SessionOrigin.NEW_CAREER` exact `CAREER_CLOSE_CANCEL` paths, including raw Career sessions without an E3B.3 history owner. It does not upgrade their origin or coverage, add a new history owner, or enable all-owner capture, save/load, restore, publish, or UI.

### Decision

- Every new Career close must consume an authoritative typed result produced inside the OrderBook mutation boundary for the exact `CAREER_CLOSE_CANCEL` receipt and order/owner identity. The authority also binds model, exact book, thread, day, and phase; it verifies the order's cached account, current actor account, and model's Career account gate are reference-identical before mutation. It must preserve the four E0 outcomes and commit scope for account release, book removal, public activity, and required player-limit history. A typed wrapper around the existing public boolean is not authoritative.
- Only a positively evidenced `NOT_COMMITTED` result with resolved reservations permits safe retry. `SUCCESS` requires all required account/book/activity/history commits to be confirmed. Partial confirmed publication failure and indeterminate commit retain their confirmed prefix, freeze the Career close path, and are never rolled back or resent.
- A fatal `Error` is propagated unchanged after applicable safe cleanup or sticky `IN_DOUBT` handling. Secondary cleanup/finalization failures may be suppressed on the original error but cannot replace it.
- If the E3B.3 player-limit history owner exists, a player LIMIT cancellation still reserves and publishes its event. If absent, that history producer is not installed and coverage remains `UNKNOWN/INCOMPLETE`; the close still uses typed outcomes and verifies public activity. An owner-independent close failure latch must freeze unknown/partial outcomes without calling owner-required history failure methods or globally removing the history-owner gate for normal TICK/LIMIT mutations.
- Keep existing general `OrderBook.cancelOrder(String): boolean`, Legacy, Sandbox, manual cancel, cancel-all, and other Career entry behavior unchanged. The E3B.30 summary owner depends on a passing E3B.30A implementation and its typed-outcome evidence.

### Boundary and Follow-up

E3B.30A changes only the `NEW_CAREER` close cancellation seam, its exact authority/result types, the narrow E3B.3 re-open, required containment, and focused tests/docs. Raw Career sessions without a history owner remain `UNKNOWN/INCOMPLETE`; the typed close route does not upgrade their lineage. It does not promise that direct `UserAccount` aliases are blocked or drained and does not change the broader account concurrency guarantee. E3B.30 separately defines the close-finalization signal and in-memory daily-summary owner; E3C remains responsible for strict durability, restore, and publish. Career storage remains `UNSUPPORTED` until its separate gates pass.

The E3B.30A Phase must prove the close receipt/order/owner route, all four commit-scope classifications, reservation cleanup, original `Error` propagation through catch/finally, and compatibility of the public boolean adapter. Any unknown or uncovered source path keeps the Phase `PENDING` and blocks E3B.30 implementation.

The E3B.30A exact close authority also has the narrow shared-lease/same-thread model re-entry allowed by the E3A persistence ADR addendum. It applies to root-owned `NEW_CAREER` close paths including raw/unknown-origin sessions; it does not upgrade raw coverage or authorize new callback routes. Capture retains its separate `engineLock → account exclusive` gate.

## Addendum：E3B.30 root-owned daily close-summary history

### Status and Context

`ADOPTED` (2026-11-17), paired with the E0 close-finalization addendum. E3B.30A provides the typed per-order close proof prerequisite. Runtime currently retains only the latest `StockMarketModel.careerCloseResult`; it cannot establish a complete sequence of daily summaries. E0-6 already adopts full-career daily-summary retention, so this addendum introduces no new product value or retention cutoff. The new memory owner is not a durable continuation feature.

### Decision

- Install a private root-owned daily-summary history owner only through trusted `GameSessionRuntime.createCareer()` before the root is exposed, root claim completes, or any scheduler starts. In the same root→model cut, read and store origin coverage-start stamp `(CareerId, generation, day=1, phase=PRE_MARKET, tradingTicksCompleted=0, phaseEpoch, simulationTick)`; do not infer trusted origin from `simulationTick==0` alone or imply global Career history completeness. Bind it to the trusted CareerId and fixed owner identity `CAREER_DAILY_CLOSE_SUMMARY/PRIMARY` revision 1 with capability `PRESENT`, and producer identity `DAILY_CLOSE_SUMMARY/PRIMARY`. Producer `lastAssigned` and `confirmedHighWater` both start at zero; each reservation assigns `Math.incrementExact(lastAssigned)`, so the first is 1. A safely released reservation does not return its sequence, so retries may leave sequence gaps. Trading-day summaries must still cover each day exactly once in day order, independently of producer-sequence gaps. Coverage is `COMPLETE` only when installed by the trusted factory before exposure; unknown source, uncertain publication, or source mismatch makes it sticky `INCOMPLETE` and it cannot be upgraded. Raw Career sessions keep their `UNKNOWN/INCOMPLETE` lineage and are not backfilled; global `CareerLineage.historyCoverage` remains `INCOMPLETE`. Snapshot header stores owner/producer identity, CareerId, coverage-start stamp, owner coverage, lastAssignedSequence, confirmedHighWater and immutable entries. Entries have strictly increasing producer sequence and contiguous days from day 1. Empty history high-water is zero; otherwise it is the latest confirmed entry sequence, which may be below lastAssigned. Each entry stores producerSequence, before/after source stamps and the model's original `CareerCloseSummary`. Active PREPARED or IN_DOUBT rejects owner capture. A capture failure that leaves the confirmed prefix unchanged does not itself poison coverage. Retain all Career days. Do not claim these three fields constitute every post-market review field in the GDD.
- The final logical tick keeps the existing automatic transition to `CLOSE_PENDING`; the tick does not reserve or append a summary. After the root validates this close command's generation, day, phase and sticky-failure state while holding the same root→model lifecycle cut, a root-permit/expected-day-bound model read-only preflight returns `(CareerId, generation, day, phase, tradingTicksCompleted, phaseEpoch, simulationTick)`. Only `CLOSE_PENDING` with 1,200 completed trading ticks may proceed. The root reserves a summary slot and checked sequence before model close admission/sweep and the first cancellation; it must not move or rewrite the final-tick transition. Invoke the existing E3B.30A typed close only after reservation is confirmed. Model remains the single authority for `careerCloseResult`. After successful reconciliation, read the same source fields again within the same cut and require unchanged CareerId/generation/day/tick count/simulation tick, phase `CLOSE_PENDING → AFTER_MARKET`, after epoch equal to `Math.incrementExact(before.phaseEpoch)`, and `CareerCloseSummary.day` equal to the expected day. Store both stamps, producer sequence and the model's original summary in the entry. A preflight/reservation failure may be recorded as `RETRY_REQUIRED` through a close-only model seam bound to the same preflight/day/epoch/authority only if this attempt's model close/sweep, book/account/activity mutation, and close-finalization have not begun and the reservation is confirmed absent or safely released. A previously safe retry may have left a confirmed cancellation prefix; preserve it. If reservation cleanup or asset state cannot be proven, latch `IN_DOUBT`. Root must not construct a competing close result. A retry reserves a fresh sequence. The `AFTER_MARKET` path checks the sticky latch first, then reconciles and returns the existing result/entry without reservation.
- An already completed same-day close is idempotent: check sticky failure first, reconcile the model result with the existing owner entry, and return the existing result without appending. Missing or mismatched history in `AFTER_MARKET`, an unknown append, or completed model close without a confirmed owner entry latches `IN_DOUBT`. Do not backfill, roll back the confirmed cancellation prefix, or retry the close.
- Create a close-finalization-only private-constructor, one-use authority bound to root, model, CareerId, generation, day, attempt and thread. Its failure latch is independent of `CareerHistoryFailureCell`: it must not inherit that cell's journal binding or account-alias drain. On failure, root/model set a no-wait sticky latch that blocks affected gameplay mutations, capture, close/advance and scheduler start/resume/speed. Under the existing E3A narrow same-thread close exception, the model only records fixed failure state; the root does not re-acquire root/model from inside the shared lease. Root logically detaches exact scheduler handles while its lifecycle lock is held, then after the close stack/account shared lease and root/model locks are released, best-effort cancels/shuts down without waiting or draining unrelated account aliases. E3B.30 replaces the two locked Career failure-diagnostic `Throwable.getMessage()` reads with fixed internal wording while retaining the original Throwable and `Error` identity. Do not claim recovery if VM errors repeat during cleanup.
- Precompute checked `nextDay` and `nextPhaseEpoch` and construct candidate values before publishing close result/reference/phase or next-day reset state. This prevents `Math.incrementExact` overflow from leaving a partially published phase transition.
- Capture the new summary owner and `CareerIdentityDayOwnerSnapshot` in the same root→model cut and reconcile the latest summary, high-water and contiguous day count. Day 1 before close may have no result; `AFTER_MARKET` must match a completed summary for that day; other capturable Day > 1 phases must match the preceding day's completed summary. Keep the existing identity/day DTO honest; separate DTOs are not an all-owner frame.
- Keep Legacy, Sandbox, manual order paths, public boolean cancellation, and the E3B.30A contract unchanged. Persistence, durable checkpoints, restore/publish, player queries, E4 gameplay and UI are outside this decision. `CareerStorageCapability` remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Reconstructing history from the bounded public journal, current close result, or UI listeners cannot prove there was no missing day; rejected.
- Reusing `CareerHistoryFailureCell` would couple close-finalization to public-intelligence journal failure and unrelated account-alias draining; rejected.
- Reserving before model close admission/sweep and the first cancellation adds a root/model coordination and reconciliation path, but avoids discovering after a completed close that no summary slot was available. The automatic final-tick transition into `CLOSE_PENDING` remains unchanged and precedes the accepted close command; safe retry preserves its confirmed cancellation prefix and uses a fresh sequence.
- Rollback may disable the new owner/finalization route, but any session with an uncertain close stays frozen/incomplete or is retired; it cannot fall back to a history-blind close path. Confirmed account/order/activity/summary prefixes are not rolled back.

### Reopen Triggers and Phase Gates

Reopen for changes to summary source/fields, producer identity, coverage/retention, close-result classification, lock order, scheduler-stop guarantees, cross-generation continuation, or using this in-memory owner for E3C/E4. Before implementation, close source gates for trusted bootstrap and every close/day writer; model admission/config/close/advance/capture and root scheduler start/resume/speed/callback checks; the bounded E3A shared-lease close exception; scheduler cleanup without reverse waits/external callbacks; E3B.30A four-state semantics and its existing residuals; and same-cut cross-checking between the new history owner and identity/day snapshot. The two fixed-message Career diagnostics are implementation requirements under E3B.30 AC8, then receive post-implementation review; they are not pre-implementation source-gate prerequisites. These bounded source gates and the runtime implementation have been independently signed off `PASS_WITH_RESIDUAL`; the Phase is `DONE_WITH_RESIDUAL_RISK`. Dynamic lock interleavings remain unverified and must not be implied by static signoff.

## Addendum：E4.4 Career daily close-summary player query

### Status and Context

`ADOPTED` (2026-11-17), narrowly reopening the E3B.30 exclusion of Career player queries. The in-memory root owner already retains every confirmed public daily close summary under E0-6, but the formal Career query boundary could not return that history for post-market review. The existing `CareerCloseSummary` record contains only `day`, `referencePrice`, and `hadTrade`; when `hadTrade` is false, `referencePrice` is the adopted reference price and must not be described as a transaction price.

### Decision

- Add `FormalTradingQueryFacade.readCareerDailyCloseSummaries(expectedGeneration)`, returning a detached immutable view containing the request generation and an ascending, day-contiguous list of `CareerCloseSummary` values.
- Only trusted `NEW_CAREER` roots may answer. The root reuses the existing package-private E3B.30 owner snapshot capture and same-cut `CareerIdentityDayOwnerSnapshot` reconciliation, then projects the validated entries. The facade never receives an owner snapshot, CareerId, source stamp, producer sequence, coverage metadata, or NPC-private state.
- Return only fully confirmed owner-local history with `COMPLETE` coverage and all existing capture checks satisfied. Day 1 before close may return an actual empty list. `CLOSE_PENDING` (including safe retry), `PREPARED`, `IN_DOUBT`, `INCOMPLETE`, missing owner, raw/unknown Career, non-Career, stale generation, and preview are unavailable; never return an empty list or confirmed prefix to mask an unavailable history.
- This query does not claim that all CareerLineage owners are complete or that the history is durable. Generation identifies the capture request; the API makes no promise that the session cannot change after return or that the projection survives restore.

### Alternatives and Trade-offs

- Returning the owner snapshot would expose Career identity, producer sequence, source stamps, and continuation metadata; rejected.
- Reconstructing from the latest close result or bounded transaction journal cannot prove all days are present and can misstate no-trade days; rejected.
- Returning a confirmed prefix during `IN_DOUBT` would bypass the existing E3B.30 failure boundary and risk presenting incomplete data as complete; rejected.
- The immutable full-list projection is O(completed days). E0-6 adopts full-career retention; no truncation or pagination is added. Pagination or cross-page consistency requires a separate decision.

### Migration, Compatibility, and Rollback

Add only the detached application projection and generation-bound root/formal query. Reuse the existing owner, day-close flow, public fact vocabulary, Legacy/Sandbox behavior, and storage gates. A no-trade reference price remains distinguishable through `hadTrade=false`. Rollback removes the query and projection without changing confirmed entries, close behavior, or transactions; Career storage remains `UNSUPPORTED`.

### Reopen Triggers

Reopen for reading `CLOSE_PENDING` or failure prefixes, supporting raw/restored Career, crossing generations, exposing additional/private fields, combining other owners, changing coverage semantics, adding pagination, changing lock order, or integrating durability/restore/publish.

## Addendum：E4.5 Career player LIMIT lifecycle history query

### Status and Context

`ADOPTED` (2026-11-17), narrowly reopening the E3B.3 owner-only boundary for the player's own LIMIT lifecycle history. Existing player trade history exposes fills only, while working-order queries expose only currently active orders; neither supports the GDD §13 post-market review of accepted, rejected, filled, and canceled player LIMIT orders. The existing E3B.3 owner is trusted-origin, complete-coverage, and internally captured under root → model lifecycle → OrderBook lock → engine lock.

### Decision

- Add a generation-bound Career formal query scoped to a specified, already closed trading day. A requested day before the current day is eligible because day advance requires a completed close; the current day is eligible only in `AFTER_MARKET` with a `COMPLETED` close result. Invalid, future, or not-yet-closed days are unavailable. While the session is `CLOSE_PENDING`, the query remains unavailable even for an older day. Only a fully admitted closed-day query with no owner events for that day may return an empty list; this means no event within the E3B.3 LIMIT owner coverage, not no market activity or no other order type.
- Only trusted `NEW_CAREER` may answer. Reuse `GameSessionRuntime`'s root-issued, one-use E3B.3 owner capture and model/book consistency gate. Stale/closed/untrusted roots, non-Career, missing/incomplete owner, prepared reservation, in-flight/frozen/in-doubt state, stale generation, and owner/book mismatch fail closed. Preserve any existing mismatch-to-INCOMPLETE/freeze side effect; do not mask it with an empty result.
- Project event append order using a response-local intent group ordinal; the ordinal is not stable across queries. Expose only: event kind (`REJECTED`, `ACCEPTED`, `FILL`, `CANCELLED`), side, the player's own UUID order ID when one exists, submitted price, original quantity, requested day, logical tick, and the E3B.3 adjusted limit price for accepted/fill/cancel events. For FILL expose fill quantity and post-fill remaining quantity. For CANCELLED map the source event's remaining quantity to `cancelledQuantity`; it is the quantity removed from the book, not a live remainder. For cancellation, expose only the three adopted sources: manual single, cancel-all, or career close.
- A rejected event exposes no order ID, adjusted price, fill or remaining quantity, or rejection category. Replace the internal zero sentinels with absent fields and use the fixed neutral message `委託未接受或處理失敗，請核對委託狀態`. Do not disclose free-form error text or infer safe business reasons from `ORDER_BOOK_REJECTED`.
- Do not expose CareerId, owner/producer identity or revision, coverage/high-water, event/intent sequence, world OrderBook sequence, trade producer sequence, counterparty/NPC identity, or other owner data. E3B.3 FILL does not contain the actual execution price: never label adjusted limit price as fill price. Two player LIMIT fills from one self-cross remain two order lifecycle records, not two market trades; actual trades continue through the existing player-trade query and this Phase makes no cross-owner join claim.
- The event projection is detached and day-scoped. It does not enable player MARKET/FOK lifecycle history, NPC history, persistence/restore, UI, or a complete post-market review claim. Career storage remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Reusing current player trade history omits accepted, rejected, and canceled LIMIT lifecycle events; querying only active working orders loses completed orders; both are insufficient.
- Returning the internal E3B.3 owner DTO would leak world-order sequences, producer metadata, and internal identities; rejected.
- Reconstructing events from OrderBook or a bounded trade journal cannot prove accepted/rejected/canceled completeness or self-cross semantics; rejected.
- The query captures the existing full owner before filtering one day, so the copy cost remains proportional to lifetime owner history; no event is silently truncated. A paged owner capture requires a new bounded-consistency contract.

### Migration, Compatibility, and Rollback

Add only the player-safe DTO, root projection, and formal Career query. Keep the E3B.3 owner writer/capture, order matching, player trade history, Legacy/Sandbox behavior, and persistence capability unchanged. Rollback removes the query/projection but preserves owner events, trading state, and existing freeze semantics.

### Reopen Triggers

Reopen to query open/current-day partial data, raw/restored Career, expose rejection categories or internal sequences, add actual fill-price join, include MARKET/FOK/NPC events, change owner completeness/retention, paginate lifetime capture, combine owners, alter lock order, or add persistence/restore/publish.

## Addendum: E3B.32 Career Lao Wang Belief owner capture

### Context and Current Evidence

Career's fixed Lao Wang runtime owns an actor-local Belief engine, ordered execution queues, last evidence/view, diagnostics, mode latches, and wrapper handoff/origin flags. E3B.20 already captures Lao Wang's compatibility Goal runtime, but not this separate Belief owner. The existing `LaoWangRuntime.captureExactContinuationState()` requires the Depth V2 latch and includes Goal, Risk, support, and other owners; it is not a Career `LEGACY`/`BELIEF_OFF` capture source. `LaoWangBeliefRuntime.RuntimeState` omits the private V1-origin latch and configured diagnostic capacity, so E3B.32 must capture those separately. Its constructor bounds queued execution, trace, and evidence copies at 4096 and fails closed above those limits. The depth-pressure shadow is diagnostics-only and has no production reader in the bounded source crosswalk.

### Decision

- Add revision 1 `CAREER_LAO_WANG_BELIEF/PRIMARY`, fixed to `actor.lao_wang` → `RETAIL_INVESTOR:3`.
- Capture only trusted fresh Career at a root/model lifecycle cut. Career must remain model/wrapper `LEGACY`, model/Belief active and requested modes `BELIEF_OFF`, all V2 latches false, all V1-origin flags false, compatibility handoff false, and Event/News disabled. Any mismatch or incomplete copy fails closed.
- Preserve model cached modes/latches, wrapper mode/handoff/V1 origin, Belief active/requested modes, Belief V2/V1 latches, diagnostic capacity, tick counters, actual view/evidence, ordered queues, trace, and exact `ActorBeliefEngine.ContinuationState` including policies, signed scores, evidence ticks/categories, and contributors. Do not reconstruct signed engine state from `BeliefView`.
- Use root → model lifecycle → `LaoWangRuntime` → `LaoWangBeliefRuntime` → engine monitor order. Root and model permits are private-constructor, one-use, thread-bound and bound to exact Career/root/model/runtime/stamp. The wrapper issues a single exact Belief child permit while the wrapper and lifecycle locks are held; all permits revoke in `finally`.
- Copy immutable detached values only. Capture performs no mode normalization, reset, observation, callback, RNG draw, I/O, account access, or OrderBook locking. Coverage remains `UNKNOWN_UNPROVEN`／`INCOMPLETE`; this does not join the all-owner frame or enable storage.

### Alternatives and Trade-offs

- Reusing the composite V2 continuation is rejected because it requires V2 and captures Goal/Risk/support outside this owner.
- Treating `BELIEF_OFF` as an empty state is rejected because actual queues, diagnostics, counters, evidence, and raw engine values must remain distinct.
- Reconstructing the engine from `BeliefView` is rejected because the view does not retain signed scores or exact policies/contributors.
- The narrow owner adds internal DTO/permit code while leaving other Lao Wang continuation owners and the all-owner frame pending.

### Migration, Compatibility, and Rollback

This is capture-only. Legacy/Sandbox behavior, V1/V2 DTO bytes, setters, writers, restore, E4 commands, UI, and Career persistence remain unchanged. Rollback removes only the new DTO, root/model permits, capture seam, and documentation. Any later complete frame must reject missing this owner rather than supply defaults.

### Reopen Triggers

Reopen if Career enables a non-default Belief/wrapper mode, a V1/V2 restore path becomes reachable from trusted Career, a new Belief writer or live alias appears, the diagnostics shadow gains a production reader, permit/lock/identity boundaries change, or E3C needs restore semantics beyond the raw copied state.

## Addendum: E3B.33 Career named Institutional tactical cache owner

### Context and Current Evidence

E3B.18 captures the fixed seven InstitutionalTraderAI core/cadence slots, while E3B.20 captures the named actors' `NamedAgentRuntime` Goal continuation. Neither owns the separate `InstitutionalTacticalPolicyAdapter.lastDecision` and `lastDecisionTick` cache used by named Goal, risk, and execution consumers. Black Shark uses a `BlackSharkTacticalPolicyAdapter` subclass; Yongsheng uses a distinct `InstitutionalTacticalPolicyAdapter`. Each adapter's synchronized `assess()` is the only writer of both fields, and its `decisionFor(tick)` returns the cached decision only for the matching tick.

### Decision

- Add revision 1 `CAREER_NAMED_INSTITUTIONAL_TACTICAL/PRIMARY` with exactly two ordered slots: `actor.black_shark_capital` → `INSTITUTIONAL:FOREIGN:1`, then `actor.yongsheng_investment` → `INSTITUTIONAL:INVESTMENT_TRUST:1`.
- Preserve each adapter's raw nullable `lastDecision` and raw `lastDecisionTick`. When present, copy every `InstitutionalDecision` field as stored: scored direction, action, actionable, score, action chance, confidence, cash ratio, event activity, event volume multiplier, event aggression, quantity, quantity ratio, order type, price, price offset, reason, status, cooldown, cooldown commit, event suppression, and random draw count. Do not reconstruct or normalize the decision from actor trace, Goal, tick, or other owner state.
- Capture only a trusted fresh Career at the existing root/model lifecycle cut. Require both wrapper modes to remain `LEGACY`, exact actor/participant identity, fixed runtime and adapter classes, and distinct adapter instances. Mode is an admission check only; this owner does not save or infer the mode owner.
- Use a private-constructor, one-use root permit bound to root/model/thread/lineage/day/phase/epoch/tick/symbol. The model validates the fixed slot bindings and issues one child permit per adapter. Lock order is root lifecycle → model lifecycle → one tactical monitor at a time. Validate the complete stamp at model entry/return; each adapter child validates only its own reference/monitor/thread capability and never takes the model/root lock.
- Capture performs no decision, Goal evaluation, execution, callback, RNG, OrderBook/account locking, or I/O. E3B.18 core, E3B.20 Goal, E3B.26 Belief, and all actor decision traces remain separate owners. Coverage stays `UNKNOWN_UNPROVEN`／`INCOMPLETE`; Career storage remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Recomputing a missing decision from actor state or the current tick is rejected because the cache is an independently read owner and recomputation can change decision semantics or consume randomness.
- Reusing E3B.18 or E3B.20 is rejected because their DTOs own different state and do not contain this cache.
- The narrow two-slot DTO adds capture plumbing while leaving all other named actor state and all-owner atomicity pending.

### Migration, Compatibility, and Rollback

This is a capture-only owner revision. It changes no runtime decision, mode, restore, event/news, Legacy/Sandbox behavior, existing bytes, Career capability, or UI. Rollback removes only the DTO, permits, adapter copy seam, and linked documentation; no live state changes.

### Reopen Triggers

Reopen if the fixed actor/participant binding, adapter class, owner/revision, Career mode gate, `assess()` writer, root/model/adapter capture order, permit boundary, restore route, or public query boundary changes.

## Addendum: E3B.34 Career Kevin E0-8 misread owner

### Status

`ADOPTED` (2026-11-17). This narrow addendum permits an owner-only capture of the decision-relevant state added by E4.6. It does not authorize an all-owner frame or Career persistence.

### Context and Current Evidence

E4.6 added a model-private, lazily initialized `CareerKevinNamedActorMisreadRuntime`. It consumes only the previous confirmed anonymous public frame and its result can change Kevin's next eligible Goal/Risk/OrderIntent path. Its `CareerNamedActorInferenceAccumulator` retains ordered raw points, duplicate suppression watermarks, decay/source ticks, availability, and a latest evaluation that cannot be reconstructed from the public candidate projection. E0-8 §Decision 8 requires this state to be included in exact continuation before it can be resumed. The root-owned player candidate accumulator is a different owner and is outside this addendum.

### Decision

- Add owner `CAREER_KEVIN_NAMED_ACTOR_MISREAD` / `PRIMARY`, revision 1, fixed to `actor.kevin` / `RETAIL_INVESTOR:4`.
- Bind capture identity to CareerId, trusted `NEW_CAREER` origin, exact root/model, generation, day, phase, phase epoch, logical tick, and symbol. Generation is capture provenance and must not be treated as a stable cross-save identity.
- The capability is `PRESENT`; the owner body explicitly distinguishes `NOT_YET_INITIALIZED` (the exact model field is `null`) from `INITIALIZED`. Capture must not instantiate a runtime, synthesize an empty accumulator, or represent null as `DISABLED`.
- For an initialized owner preserve raw `eligibleDecisionTick` and `breakoutChaseMisread`; accumulator generation, threshold and minimum counts; every `(activityType, firstObservedTick)` key and full point value in `LinkedHashMap` insertion order; every actual `lastCountedObservationTicks` entry in `EnumMap` order; raw source/support/rising-price ticks; availability; and the complete latest Evaluation including score, sentinel, and ordered lists. Do not normalize, truncate, infer, or recompute. `clearEvidence()` leaves the last-counted map intact. The 64-item latest evidence projection limit is not a raw point retention limit.
- Preserve a previous completed tick's raw outer misread flag/tick. Capture must not force them to false. It must instead reject if the temporary Kevin Goal path/mode/previous-mode, active inference frame, or active root tick authority remains in progress.
- Use a fixed-purpose, private-constructor, one-use root permit bound to the exact active root/model/generation/stamp and issuing thread. Capture lock order is root lifecycle → model lifecycle → Kevin runtime → accumulator. The model validates Kevin's exact participant/coordinator binding and the trusted quiescent Career failure/close boundary. Recheck full root/model stamp outside child monitors; revoke all permits in `finally`.
- Copy detached immutable values only. Do not take account/OrderBook locks, wait on futures, invoke callbacks/decisions, advance ticks, draw RNG, or perform I/O. The snapshot remains owner-only with production continuity `UNKNOWN_UNPROVEN` and state coverage `INCOMPLETE`.
- Career save/load/restore/publish remains disabled; `CareerStorageCapability` remains `UNSUPPORTED`. The owner is not added to a complete all-owner frame by this addendum.

### Alternatives and Trade-offs

- Reconstructing Kevin from the root player candidate, latest public candidate view, score, or current evidence was rejected because it loses actor-local history, duplicate watermarks, raw evaluation ordering, and the independent misread result.
- Treating a null runtime as disabled or creating an empty accumulator during capture was rejected because lazy initialization is observable source state and the next tick owns initialization.
- Capturing the whole model or combining the player root owner was rejected because it expands scope and claims a common cut not proven by this owner-only phase.
- The full raw state makes the DTO larger, but keeps subsequent inference behavior exact at this owner boundary.

### Migration, Compatibility, and Rollback

Add only the revision-1 DTO, owner-copy seam, root/model permits, and capture route. Leave E4.6 writers and decision behavior, Legacy/Sandbox, V1/V2, News, UI, and all persistence capabilities unchanged. The player-side candidate accumulator remains a separate continuation gap. Rollback removes this capture path only; it must not reset a live Kevin state, and any future full-frame capture must fail closed if this owner is missing.

### Reopen Triggers

Reopen if the Kevin owner fields, evidence mapping/retention, initialization semantics, actor binding, producer/writer, permit authority, lock order, tick delivery boundary, generation rebind, or restore/full-frame behavior changes. Cross-generation restore must separately define a trusted rebind and a shared cut with the prior-confirmed public frame/journal.

## Addendum: E3B.34-R Kevin Misread Detached Rebind

### Status

`ADOPTED_WITH_GATES` (2026-11-24, Architect review). This narrowly reopens E3B.34 for private detached restore. It does not authorize candidate sealing, publication, scheduler/tick execution, or Career persistence.

### Context and Current Evidence

E3B.34 captures Kevin's lazy misread owner and records generation as capture provenance. E3B.36L-R constructs its detached target at `sourceGeneration + 1`. The accumulator rejects a frame with a different generation by clearing its evidence, so copying the old generation unchanged would lose captured evidence on the first target-generation frame. The next Kevin frame is produced from the restored public journal by the target root; it is not the last `MODEL_PRE_TICK` record in the 36I input history.

### Decision

- A private detached restore permit may bind the owner snapshot's trusted source generation and capture identity to the exact target Career, target model, target generation, Kevin participant, `RESTORING` lifecycle, and issuing thread. The snapshot and its capture identity retain the original source generation.
- If the captured runtime is `NOT_YET_INITIALIZED`, the target model field remains `null`; restore must not construct an empty runtime. For `INITIALIZED`, validate the source envelope, snapshot and accumulator source generations, fixed Kevin accumulator configuration, actor/participant binding, and capture stamp before mutation.
- Restore the initialized owner with only its accumulator generation rebound to the target generation. Preserve `eligibleDecisionTick`, the raw misread flag, every point/key and insertion order, actual watermarks and enum order, source/support/rising ticks, availability, and the complete latest Evaluation. Do not recompute, replay, normalize, or rewrite evidence provenance or producer sequence.
- The target's next Kevin frame must be generated from the restored public journal under target generation while its source watermark/pass state reconciles to the same 36K cut and 36I history. The last source-generation `MODEL_PRE_TICK` record is preserved as history and is not substituted for that next frame. Missing or mismatched required journal/frame/pass linkage rejects and discards the candidate.
- A successfully restored Kevin owner is only an intermediate owner result. The full candidate cannot be sealed or published until public journal, 36I input/pass history, and the target next-frame relationship pass their shared-cut reconciliation. No tick is run to prove it.

### Alternatives and Trade-offs

- Keeping the source generation in the target accumulator was rejected because the first target-generation frame would clear its evidence.
- Creating a fresh accumulator or replaying the public transition archive was rejected because it loses lazy initialization or raw continuation state and cannot reconstruct omitted inputs.
- This preserves Kevin's captured state at the owner boundary but does not establish exact-next-step behavior before the shared-cut gate is implemented.

### Compatibility and Rollback

The owner remains private and Career-only. E4.6 writers, current-root behavior, Legacy/Sandbox, News, UI, and V1/V2 remain unchanged; `CareerStorageCapability` remains `UNSUPPORTED`. Rollback removes only detached rebind and discards affected candidates; it does not reset a live Kevin runtime.

### Reopen Triggers

Reopen if the owner schema, generation-bound frame semantics, public-journal/36I shared cut, target frame producer, actor binding, or permit boundary changes. Candidate sealing remains blocked until the required same-cut linkage is implemented and reconciled.

## Addendum: E3B.35 Career player E0-8 candidate owner

### Status

`ADOPTED` (2026-11-17). This addendum authorizes a revision-1 owner-only raw capture. It does not authorize restore, all-owner composition, or Career persistence.

### Context and Current State Evidence

E4.6 keeps the player's named-actor candidate in the trusted `GameSessionRuntime` as a separate `CareerNamedActorInferenceRuntime`. The runtime is created at trusted Career construction and receives confirmed public frames after the public-intelligence pass. Its accumulator's de-duplication watermarks, ordered raw points, decay/source ticks, availability, and latest evaluation affect later candidate queries.

The public transition archive is not an exact input log: it records only `ACTIVATED`, `REACTIVATED`, `CHANGED`, and `EXPIRED`, omits semantically unchanged ticks, and does not retain every confirmed/incomplete/unavailable frame or all per-tick L1/L2 quality/freshness inputs. Existing public-intelligence history coverage is `UNKNOWN`/`INCOMPLETE`. Therefore neither archive replay nor candidate-projection reconstruction can prove an exact continuation.

### Constraints and Decision

- Add owner `CAREER_PLAYER_NAMED_ACTOR_INFERENCE` / `PRIMARY`, revision 1, for the trusted `NEW_CAREER` root owner. It is distinct from Kevin's actor-local owner.
- Trusted Career construction creates this runtime eagerly. A null runtime, mismatched generation, journal, root/model, or owner reference fails closed; do not synthesize an empty runtime or borrow Kevin's lazy-null state.
- Preserve the runtime generation and all accumulator raw state: generation/configuration, every key/value in `LinkedHashMap` insertion order, all actually present `EnumMap` watermarks, source/support/rising ticks, availability, and the complete latest evaluation including ordered lists and unavailable sentinel. Do not truncate raw points to the 64-entry public evidence projection.
- Capture binds Career id, trusted origin, exact root/model/runtime/journal references, generation, day/phase/trading ticks/phase epoch/simulation tick/symbol/journal generation. Owner and accumulator generations must agree.
- Use a private-constructor, one-use, same-thread root/model/child authority. Lock order is root lifecycle → model lifecycle → player runtime monitor → accumulator monitor. The capture route rejects root lifecycle re-entry and an active Career history pass; the model boundary rejects an active root tick permit or inference frame. Recheck the full stamp outside child monitors; child monitors check only their local permit/thread/lock/reference binding and never acquire root/model/journal/account/OrderBook locks. Revoke in `finally`.
- Reuse Career quiescent, history-failure, close-failure, and in-flight admission gates. A valid initial or unavailable inference frame is a capturable raw state; do not require a currently confirmed frame and do not synthesize state.
- Keep the DTO internal with `UNKNOWN_UNPROVEN` production continuity and `INCOMPLETE` state coverage. `CareerStorageCapability` remains `UNSUPPORTED`; no query, all-owner frame, or restore route is added.

### Alternatives and Trade-offs

- Replaying the public archive was rejected because it omits unchanged ticks and incomplete/unavailable inputs, and its coverage is explicitly unknown/incomplete.
- Saving the public candidate projection was rejected because it omits raw points, de-duplication watermarks, and decay/source state.
- A raw detached copy adds a bounded owner DTO but preserves same-generation future query semantics without claiming persistent restore.

### Migration, Compatibility, and Rollback

Add only the revision-1 owner DTO, fixed-purpose capture seam/permits, and linked Phase/inventory/gap records. Leave E4.6 inference, Kevin, player research, News, Legacy/Sandbox, matching, and UI unchanged. Rollback removes only this capture path and must not reset the live accumulator. Any future all-owner frame must fail closed if the owner is absent.

Cross-generation restore requires a separately adopted trusted rebind proving an exact Career/journal cut and owner generation compatibility; this addendum does not enable it.

### Reopen Triggers

Reopen if accumulator fields or E0-8 Balanced policy change, if public-history coverage/input semantics change, if root/runtime ownership or lock order changes, or before any restore, generation rebind, or all-owner frame is designed.

## Addendum: E3B.36A Career committed player-trade owner-only capture

### Status

`ADOPTED` (2026-11-17). This is a narrow follow-up to the E3B.2 player committed-trade producer. It does not close E3B.36 or enable persistence.

### Context and Current Evidence

E3B.2 installs `CareerCommittedPlayerTradeHistoryOwner` only for a fresh trusted Career. The owner retains revision-1 entries in producer sequence order and tracks `preparedReservations`, `lastSequence`, and actual coverage. Ordinary/FOK preparation, settlement, and exact transaction publication run through the Career OrderBook authority. `markSettled` advances the sequence before `publish` appends the corresponding entry, so checking `preparedReservations == 0` alone cannot exclude a settled-but-unpublished prefix. The current owner has no trusted root capture route; its existing package-private `snapshot()` is not sufficient evidence of a quiescent, continuous owner.

### Constraints and Decision

- Add owner `PLAYER_COMMITTED_TRADE / PLAYER_PRIMARY`, revision 1, for the exact E3B.2 owner. Preserve CareerId, coverage start tick, last sequence, actual coverage status, and every entry in insertion/producer-sequence order with the raw fields: producer sequence, transactionId, symbol, playerBuyer, playerSeller, price, quantity, timestampMillis, and simulationTick. Both player-side flags may be true. `transactionId` is a data reference, not a stable unique identity.
- Copy into an immutable detached DTO. Do not include Trader, Order, account, counterparty identity, or a live owner reference. Keep this owner’s actual `COMPLETE`/`INCOMPLETE` coverage distinct from the overall continuation’s `UNKNOWN_UNPROVEN`/`INCOMPLETE` status.
- Capture only through the active trusted root and exact model/owner under root lifecycle → model lifecycle → model `orderBookLock` → OrderBook `engineLock` → original owner copy. Use one-use, same-thread authority bound to exact root, model, CareerId, generation, day, phase, phase epoch, logical tick, and symbol. Validate the stamp before and after the copy and revoke permits in `finally`.
- Require no active root tick permit, in-flight admission/publication, settlement/history failure, close-in-doubt state, or `CLOSE_PENDING`. Do not add an account lock, callback, I/O, query facade, or actor monitor.
- Under the existing engine lock, reject nonzero `preparedReservations`; require revision-1 entry sequence values to be exactly 1..N and `lastSequence == entries.size()`. This also rejects a settled-but-not-yet-published prefix. Reject incomplete coverage or any inconsistent owner state without changing it.
- This is capture-only. Career storage remains `UNSUPPORTED`; no all-owner frame, codec, repository, save/load, restore, publish, generation rebind, or UI is authorized.

### Alternatives and Trade-offs

- Checking only `preparedReservations` is rejected because settlement consumes that count before exact transaction publication appends the entry.
- Reconstructing from the bounded transaction journal is rejected because it can evict earlier trades and does not own E3B.2 coverage or reservations.
- Capturing the whole frame or composing individually captured owners is rejected because E3B.36’s cross-owner cut remains blocked.
- The owner-only route adds a detached DTO and one-use capture authority while keeping the producer, fill order, account state, and continuation boundary unchanged.

### Migration, Compatibility, and Rollback

Add only the revision-1 detached DTO, validated owner copy, trusted root/model/OrderBook capture route, and linked Phase/inventory/gap records. Preserve E3B.2 writer and settlement semantics, Legacy/Sandbox and older Career behavior, V1/V2 bytes, player queries, and Career capability. Rollback removes the capture path only; it must not reset, repair, or reconstruct live owner state.

### Reopen Triggers

Reopen if revision-1 entries become compressed/deletable, the producer or publication order changes, owner coverage semantics change, the capture lock order or admitted phase changes, or this owner is incorporated into a shared frame or restore path.

## Addendum: E3B.36B Career Lao Wang support owner

### Status

`ADOPTED_WITH_GATES` (2026-11-17). This permits only an owner-level detached capture of Lao Wang's `LaoWangRuntimeSupport`; it does not close E3B.36 or authorize Career persistence.

### Context and Current State Evidence

E3B.20's four-slot `NamedAgentRuntime` snapshot captures Lao Wang's Goal runtime but not the separate `LaoWangRuntimeSupport` object. E3B.32 captures the Lao Wang Belief owner and its wrapper mode/latches, but not this support state. The support object is private and final in `LaoWangRuntime`; it owns a synchronized version-1 continuation snapshot containing actor id, aggressive-opportunity state, nine counters, five nullable decision/execution/account/open-order/goal-progress values, and `lastSourceEvaluationTick`. The nested trace/evidence values are immutable records; the proposal's intent collection is copied with `List.copyOf()`. The existing `captureExactContinuationState()` is unsuitable because it requires the V2 path and combines additional owners.

### Decision

- Add owner `CAREER_LAO_WANG_SUPPORT / PRIMARY`, revision 1, fixed to `actor.lao_wang` / `RetailInvestor3` / `RETAIL_INVESTOR:3`.
- Admit only the active trusted `NEW_CAREER` root and exact model/runtime/participant binding. Reuse E3B.32's Event/News isolation, model and wrapper `LEGACY`, model/active/requested Belief `BELIEF_OFF`, false V1/V2 latches, false compatibility handoff, paired Retail bot-strategy binding, and existing root quiescent/history/close gates. Missing or mismatched support state fails closed; capture must not create an empty default.
- Use fixed-purpose, one-use, same-thread root, model, and support permits bound to the exact root/model/runtime, CareerId, generation, day/phase/epoch/tick/symbol/thread. The root route rejects lock re-entry and active history passes; the model route rejects active tick/inference authority. Validate the full stamp before entering and after returning from the wrapper/support monitors; child monitors check only local authority, thread, held monitors, and exact object references. Use root lifecycle → model lifecycle → `LaoWangRuntime` monitor → support monitor ordering and revoke all permits in `finally`.
- Copy only the existing `LaoWangRuntimeSupport.captureContinuationState()` values. Preserve raw counters, nullable values and sentinel ticks; invalid state must fail closed through existing constructors, never be normalized, truncated, or swallowed. The immutable owner DTO separately reports `UNKNOWN_UNPROVEN` production continuity and `INCOMPLETE` state coverage.
- Validate only the exact Lao Wang participant/runtime identity and paired strategy without calling the broader roster validator, which acquires account monitors. Do not acquire account, OrderBook, or Stock monitors while copying, invoke callbacks/strategies, draw RNG, perform I/O, add public queries/getters, or modify support writers. This diagnostics evidence does not itself add gameplay behavior.
- Keep Legacy/Sandbox and current Career behavior, save bytes and `CareerStorageCapability` unchanged. No tactical-cache capture, restore, all-owner composition, save/load/publish, generation rebind, E3C, or UI is included.

### Alternatives and Trade-offs

- Reuse of the V2 `LaoWangRuntime.captureExactContinuationState()` was rejected because it changes the mode boundary and combines other owners.
- Synthesizing empty support state or omitting nullable/counter fields was rejected because it loses exact same-generation owner state.
- Capturing tactical cache in the same phase was deferred to keep the permitted owner and lock cut narrow; a tactical adapter's repeated-evaluation cache remains separate.

### Migration, Compatibility, and Rollback

Add only the revision-1 DTO, fixed-purpose root/model/support capture bridge, and linked Phase/inventory/gap records. Rollback removes those additions without resetting live support state. This owner remains separate; neither its existence nor its snapshot claims full Lao Wang continuation or a common all-owner cut.

### Reopen Triggers

Reopen if Career mode/origin, Event/News isolation, Belief or V1/V2 latches, support fields/writers, runtime alias, lock order, or restore/shared-frame behavior changes. E3B.36 remains blocked by account writer fencing and incomplete public-intelligence history; Lao Wang tactical/Goal-aware/lifecycle owners and E3C save/load remain pending.

## Addendum: E3B.36C three-owner account/book/committed-trade cut

### Status

`ADOPTED_WITH_GATES` (2026-11-17). This authorizes one fixed-purpose detached cut for the existing player committed-trade, participant account/ledger, and active OrderBook owners. It does not close E3B.36 or enable Career persistence.

### Context and Current State Evidence

E3B.5 already copies the 37 participant accounts/ledger and active OrderBook while one account-exclusive capture lease is held, then reconciles frozen cash/shares against active reservations. E3B.36A separately captures the exact committed-player-trade owner under the trusted root/model/book/engine boundary, requiring zero prepared reservations, complete coverage, and contiguous producer sequence/high-water. Their current root wrappers produce separate cuts and cannot be composed after the fact.

The committed-trade producer reserves/prepares, settles, and publishes from the Career model transaction path. Root/model lifecycle and OrderBook engine locks exclude those writer paths during the proposed composition. The common observation point is inside the E3B.5 account-exclusive region, after both snapshots have been copied and account/book reservations reconciled. This evidence is limited to the current trusted Career writer and does not establish a full continuation frame.

### Constraints and Decision

- Add one package-private trusted root operation that issues the existing E3B.36A and E3B.5 root permits during a single root lifecycle admission. Reject root re-entry, active history pass, history/close failure, and `CLOSE_PENDING` before copying.
- Add one fixed-purpose model/book composition path. Hold root lifecycle → model lifecycle → model `orderBookLock` → OrderBook `engineLock` continuously. Under the same engine lock, first consume the E3B.36A committed-trade permit and copy/validate that owner; then consume the E3B.5 account permit, acquire its existing exclusive account lease, copy accounts and OrderBook, and perform reservation reconciliation before releasing any cut lock.
- Bind both root permits to the same trusted root/model, CareerId, generation, day, phase, trading ticks, phase epoch, simulation tick, and issuing thread. Bind the committed-trade symbol to the model's current market symbol. Bind child permits to the exact same model/book and their owner references. Recheck stamps before and after capture; reject any mismatch or replay.
- Reuse the existing `preparedReservations == 0`, COMPLETE coverage, contiguous trade sequence/high-water, active receipt/publication, tick, close, and history-failure gates. Do not repair owners, publish a partial result, clear a sticky failure, call a callback/supplier, perform I/O, or invoke gameplay.
- Return a new immutable composite DTO with exactly three owners: `PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY`, `CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER`, and `CAREER_ORDER_BOOK/CAREER_ORDER_BOOK`. Preserve existing owner DTO values and stamps. Report overall continuity as `UNKNOWN_UNPROVEN` and coverage as `INCOMPLETE`.
- Revoke every root, child, and composite permit in `finally`; preserve E3B.5/E3B.36A single-owner APIs, all game modes, Career capability `UNSUPPORTED`, and V1/V2 behavior.

### Alternatives and Trade-offs

- Composing two root-captured DTOs was rejected: matching timestamps do not establish one shared observation cut.
- Acquiring an account gate before the engine lock was rejected because it introduces a new lock order.
- Capturing the growing trade history inside the account-exclusive lease was rejected because it unnecessarily extends the duration that all account writers are blocked. Copy it first while model/engine locks exclude its writers, then observe the joint cut inside the existing account-exclusive region.
- This three-owner slice advances cross-owner evidence but leaves NPC/RNG/public-history owners and all-owner completeness unresolved.

### Migration, Compatibility, and Rollback

This is an internal capture-only DTO/route addition; it changes no persisted bytes and introduces no repository/service/save/load/restore/publish route. Existing E3B.5 and E3B.36A routes remain available. Rollback removes only the composite DTO/route and its permit lifecycle seam; it does not reset or repair any live owner. Career storage remains `UNSUPPORTED`.

### Reopen Triggers

Reopen if any committed-trade writer can bypass the model lifecycle/engine boundary, if account mutation or engine lock order changes, if a new origin/mode or owner is included, or before designing restore, persistence, or the full all-owner frame.

## Addendum: E3B.36D player LIMIT history and four-owner cut

### Status

`ACCEPTED_WITH_GATES` (2026-11-17). This narrowly reopens E3B.36C's owner-inclusion boundary to add internal capture of the player LIMIT history and its active metadata. It does not authorize restore, persistence, or cross-process continuation.

### Context and Current State Evidence

E3B.36C captures committed player trades, 37 participant account/ledger states, and active OrderBook state under one continuous root lifecycle → model lifecycle → `orderBookLock` → engine-lock cut, with reservation reconciliation inside the existing account-exclusive lease. Its three root owners do not include E3B.3 player LIMIT history, and independently captured DTOs cannot be composed into a shared cut.

The E3B.3 V1 snapshot preserves owner identity, coverage, intent/event high-water marks, and the appended event list. The live `activePlayerLimitOrders` map additionally owns `(orderId, orderBookSequence) → (intentSequence, side, submittedPrice, adjustedPrice, originalQuantity)`, which later fill/cancel paths read. The existing capture verifies active keys but omits these values, so it is not an exact active-owner copy. See `CareerPlayerLimitOrderHistoryOwner.java` and `StockMarketModel.java`'s existing capture path.

FOK may consume a player's resting LIMIT and produce a valid LIMIT fill. Reservation release can leave event-sequence gaps; synthetic MARKET/FOK participation need not have a LIMIT fill; one trade may have two player LIMIT fills in a self-trade. Existing active-key mismatch handling marks history incomplete and freezes admission. These are existing source semantics and are not changed here.

### Constraints and Decision

- Add a fixed-purpose, package-private trusted root composite route issuing the participant-account, committed-trade, and player-LIMIT permits during one root lifecycle admission. Bind all permits to the same trusted root/model/thread and compatible CareerId, generation, day, phase, trading ticks, phase epoch, simulation tick, and symbol. Reject re-entry, active history/tick/inference work, `CLOSE_PENDING`, existing failure, incomplete owner coverage, unresolved reservations, or active player intent.
- Keep root lifecycle → model lifecycle → `orderBookLock` → OrderBook engine lock continuously held. Under the same engine lock, copy committed trades and the complete E3B.3 history plus raw active entries, then acquire the existing account-exclusive lease to copy the 37 accounts/book and reconcile frozen reservations. Do not compose independent root captures, reverse lock order, accept generic callbacks, perform I/O, or run gameplay decisions. Revoke all permits in `finally`.
- Add an internal revision-2 capture envelope that preserves every existing V1 snapshot value and event append order, plus detached copies of each active mapping key and its five scalar values. Do not infer or normalize values, expose live owner/order/account aliases, or change the existing V1 producer/query contract. The envelope is not a persisted schema.
- Cross-check active player LIMIT keys against the same-cut book. For each active mapping, verify side, adjusted price, and original quantity against its book order and the matching ACCEPTED event. Each LIMIT FILL's trade producer sequence must reference a same-cut committed trade; quantity and player buyer/seller side must match. Do not require every trade to have a LIMIT FILL or assume a trade has at most one LIMIT FILL; execution price comes from the trade.
- Preserve original event append order and high-water marks. Sequence gaps from prepared-then-released reservations are valid; do not require contiguous event sequence or `events.size() == lastEventSequence`.
- Preserve existing E3B.3 active-key mismatch `markIncomplete`/publication-failure/sticky-freeze behavior as an explicit narrow exception to E3B.36C's no-owner-mutation rule. Do not clear or repair that state. Any new cross-check failure rejects the composite without repair, replay, partial return, or new gameplay side effect.
- Return four owners and keep aggregate continuation `UNKNOWN_UNPROVEN` / `INCOMPLETE`. Preserve the E3B.36C three-owner API, E3B.3 V1 owner-only route, E4.5 player query, Legacy/Sandbox behavior, V1/V2 save behavior, and `CareerStorageCapability = UNSUPPORTED`. No save/load/restore/publish, UI, or gameplay change is authorized.

### Alternatives and Trade-offs

Joining separate owner captures by equal stamps was rejected because a mutation may occur between them. Saving active keys alone or reconstructing active values from ACCEPTED events was rejected because the live owner uses raw mapping values for future fills/cancellations and reconstruction equivalence is unproven. Expanding directly to every owner or persistence was rejected because shared-cut, history, restore, and durability evidence remain incomplete. The selected cut adds copy work while holding the engine lock but preserves one observable state boundary.

### Migration, Compatibility, and Rollback

Add only the internal revision-2 envelope and fixed-purpose capture seam plus linked Phase/inventory/gap records. Do not alter persisted bytes or owner writers. Rollback removes the new capture route/envelope only; it must not reset frozen/incomplete owners, roll back transactions, or overwrite saves.

### Remaining Gates and Reopen Triggers

Other owners still lack a proven shared cut; Lao Wang tactical/Goal-aware/lifecycle reachability and need remain to be source-closed. Public-intelligence coverage remains `UNKNOWN`/`INCOMPLETE`, including L1/L2/depth completeness and the adopted 30-trading-day detailed-retention capacity. E3C.2 Windows source-relative creation/reparse and durability gates remain blocked; pathname fallback is not authorized. Close checkpoint, all-owner restore/new generation, and persistence require separate decisions and evidence.

Reopen if owner fields/writers, event coverage/order, Career mode/origin, permits/stamps, lock order, account mutation, or coverage changes, or before restore, full all-owner composition, or persistence.

### Minimum Verification Boundary

For E3B.36D, perform production compile and independent narrow source review only. Do not add or run tests. FOK release gaps, self-trade, synthetic trades, permit misuse, concurrent interleavings, and failure injection remain residual unless separately authorized and tested; source review is not runtime proof.

## Addendum: E3B.36E trusted producer-transition archive completeness

### Status

`ACCEPTED_WITH_GATES` (2026-11-17). This adds a narrowly scoped post-install transition-archive completeness proof to the existing E3B.36D four-owner cut. It does not prove all public history, complete Career continuation, or persistence.

### Context and Current State Evidence

The trusted Career root installs `SimulationOwnedPublicIntelligenceJournal` and records its baseline before its scheduler starts. Each eligible root tick prepares the journal pass, advances the model once, produces the L1/L2 transitions, and completes the pass; a tick that does not advance can use the existing mutation-free `PREVENTED` cancellation path. `CareerPublicIntelligenceTransitionArchive` retains the confirmed transition prefix and per-pass metadata, while the player-facing query deque may independently evict old records. The current `rootTransitionHistoryCoverage()` consults that bounded deque's dropped count and cannot express that the archive has retained every producer transition since trusted installation.

Existing archive capture copies the complete retained archive, source sequence/high-water, production counts, and pass metadata. Its general public-intelligence coverage and production-continuity values remain `UNKNOWN`/`INCOMPLETE`; those values cannot be upgraded based on the new scoped proof. The archive does not contain unchanged per-tick frames, raw OrderBook activity, or every actor observation.

### Constraints and Decision

- Add a fixed-purpose trusted root operation producing a five-owner cut: the existing committed trade, participant account/ledger, active OrderBook, player LIMIT history, and public-intelligence transition archive owners.
- Under one root lifecycle → model lifecycle admission, first use the existing one-use public-intelligence permit to copy the journal/archive. Revoke it, but retain root/model lifecycle locks while issuing the existing E3B.36D permits and taking its four-owner cut. The journal monitor must be released before acquiring `orderBookLock`/engine lock; never acquire the journal monitor from inside the engine lock. Do not re-enter the standalone E3B.36D root wrapper.
- Require the journal and four existing owners to share trusted CareerId, generation, day, phase, trading ticks, phase epoch, simulation tick, and symbol stamps. Reuse all existing active-pass, pending-candidate, authority, sticky-failure, close, and owner gates. Any mismatch or `IN_DOUBT` state rejects the complete cut.
- A trusted validator derives only `POST_INSTALL_PRODUCER_TRANSITIONS_COMPLETE` from the actual root/archive snapshot; callers cannot self-assert this evidence. Let `delta = snapshotSimulationTick - coverageStartTick`. For `delta == 0`, accept no archive records, zero L1/L2/pass counts, `lastCompletedPassTick == -1`, and the existing `NONE` or proven mutation-free `PREVENTED` outcome. For `delta > 0`, require `lastProducedTick` and `lastCompletedPassTick` to equal the snapshot tick, the archive's confirmed source prefix/high-water to match the copied owner, and L1/L2 evaluation plus production-pass counts to equal `delta`. A final mutation-free `PREVENTED` may follow the last completed pass without invalidating its confirmed prefix. Preserve append order and existing sequence validation.
- Treat query-deque `droppedCount` only as query retention evidence; it does not prove archive loss. Do not change bounded query/expiry or claim any transition before the trusted installation baseline.
- The five-owner aggregate remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`. Do not upgrade the existing owner snapshot coverage, infer unchanged per-tick frames, change the adopted 30-day quote/depth retention policy, or enable save/load/restore/publish. `CareerStorageCapability` remains `UNSUPPORTED`.

### Alternatives and Trade-offs

Raw tick-frame history is unnecessary to prove completeness of the existing transition producer output and would create a separate retention/size owner; it is deferred. Treating a nonempty archive or a low query-deque drop count as completeness is insufficient. Combining separate captures by timestamp is rejected because a state change between root admissions would remain possible. The selected route adds archive copy work before the book lock while preserving one root/model lineage; the archive remains stable under those locks until the four-owner cut completes.

### Migration, Compatibility, and Rollback

Add only the five-owner detached envelope, trusted completeness validator, fixed-purpose root/model route, and linked Phase/inventory/gap records. Keep E3B.36D's four-owner API, E3B.25B producer/archive, bounded public query, V1/V2 behavior, Legacy/Sandbox behavior, and Career capability unchanged. Rollback removes the new composition/evidence route only; it does not mutate owners or repair history.

### Remaining Gates and Reopen Triggers

This proves only that producer transitions since trusted journal installation are archived through the captured tick. It does not prove 30-day quote/depth detail, 60-tick summaries, actor decision facts, other owner cuts, cross-generation restore, close checkpoint, all-owner continuation, or Windows strict durability. Reopen if root installation baseline, producer/cancel semantics, archive source sequence/coverage, lock order, owner stamps, or restore/rebind behavior changes.

### Minimum Verification Boundary

Run production compile and independent narrow source review only; do not add or run tests. Zero-transition, mutation-free `PREVENTED`, count/high-water mismatch, lock interleavings, permit misuse, and failure injection remain dynamic residuals and must not be described as runtime-proven.

## Addendum: E3B.36F player research and six-owner common cut

### Status

`ACCEPTED_WITH_GATES` (2026-11-17). This narrowly reopens the E3B owner-inclusion boundary to join the existing E3B.12 Career PlayerResearch owner to the E3B.36E five-owner cut. It does not authorize source-history reconciliation, restore, persistence, or cross-process continuation.

### Context and Current State Evidence

E3B.12 already captures the notebook's raw signed revision, local `nextId`, ordered hypotheses, both attached evidence lists with their immutable snapshots/roles/notes, and the stable Career research identity sequence high-water. Its root/model one-use permit route and shared quiescent/failure gate are already implemented. Research commands and attachments enter through the trusted `GameSessionRuntime` root and model lifecycle route.

E3B.36E captures the public-intelligence archive and E3B.36D's committed-trade, account/ledger, OrderBook, and player LIMIT owners at one shared root/model cut. A standalone research DTO and a standalone five-owner DTO cannot establish the same observation point if composed by timestamp.

Existing attached public evidence stores source generation plus source sequence; attached trade evidence stores generation plus transaction ID. The public archive's stable identity additionally includes Career ID, producer kind, and producer instance. The trade source selection de-duplicates transaction IDs only within the bounded visible window, so neither current key proves Career-lifetime source uniqueness. Attached evidence is intentionally a detached immutable snapshot and may remain valid after its source leaves bounded query retention.

### Constraints and Decision

- Add a fixed-purpose root route and immutable six-owner envelope containing E3B.12 PlayerResearch plus the existing E3B.36E five owners. Preserve the existing five-owner and standalone research APIs.
- Under one trusted root lifecycle → model lifecycle admission, first capture PlayerResearch through its existing one-use root permit and owner-copy path. When the copy returns, its short synchronized stable-identity-sequence state copy has completed; revoke the research root permit while retaining both lifecycle locks. Continue with the existing E3B.36E journal capture/revoke followed by issuance of the E3B.36D four-owner permits and its model route. Extract a private already-admitted helper as needed; do not call a root wrapper that requires a fresh `holdCount == 1` admission.
- Bind research and all five existing owners to matching CareerId, generation, day, phase, trading ticks, phase epoch, simulation tick, and symbol. Any stamp, owner, permit, root/model, active-history-pass, close, or owner failure mismatch rejects the whole six-owner cut.
- Preserve notebook hypotheses, both evidence lists and their order, attached source snapshots/roles/notes, raw signed revision, local `nextId`, and stable identity sequence high-water. Do not filter or delete attachments when their source is no longer retained.
- Do not invent a stable source key, infer lifetime transaction-ID uniqueness, drop an attachment, or claim that evidence references were cross-joined to complete source histories. The new envelope proves a common capture point only.
- Keep aggregate continuation `UNKNOWN_UNPROVEN` / `INCOMPLETE`; leave Career save/load/restore/publish and `CareerStorageCapability = UNSUPPORTED` unchanged. No gameplay behavior, query, mode, V1/V2 persistence, or UI changes are authorized.

### Alternatives and Trade-offs

Composing separately captured research and five-owner DTOs by matching timestamps is rejected because it does not prove a shared cut. Re-resolving attached evidence against current bounded source history is rejected because retention may legitimately remove a source while the notebook preserves its immutable snapshot. Treating current source keys as lifetime-unique would overstate the existing contract. The selected slice adds one same-cut owner while preserving current research semantics and limits its evidence claim to captured state consistency.

### Migration, Compatibility, and Rollback

This is a capture-only internal envelope and fixed-purpose root/model route; it adds no persisted bytes or schema and makes no repository/service/save/load/restore/publish route. Existing E3B.12 and E3B.36E APIs and their data remain unchanged. Rollback removes only the six-owner composition/helper and its direct documentation references; it does not alter or repair notebook, attached evidence, identity sequence, journal, or trading owners.

### Reopen Triggers and Remaining Gates

Reopen if the notebook owner fields, attachment source keys, notebook writer path, permit/lifecycle lock order, any included owner, or restore/rebind semantics change. This cut does not prove source-history reconciliation, 30-day quote/depth, other owner continuation, full all-owner completeness, cross-generation restore, or strict durability. Career storage remains `UNSUPPORTED` and native UI remains deferred.

### Minimum Verification Boundary

Run production compile and independent narrow source review only; do not add or run tests for this slice. Non-empty attachment/source combinations, source eviction, permit misuse, dynamic lock interleavings, stamp mismatch, and failure injection remain residual unless separately authorized and verified.

## Addendum: E4.10 Career player committed-trade history pages

### Status and Context

`ACCEPTED_WITH_GATES` (2026-11-17). This narrowly reopens E3B.2/E3B.36A's player-query exclusion to expose the trusted Career player's own confirmed committed-trade history as detached pages. It does not authorize research-evidence attachment, Career storage, or cross-generation continuation.

### Current State Evidence

`FormalTradingQueryFacade.playerTradeHistory()` calls the existing bounded recent query; `PlayerTradeHistoryFacts.LIMIT` is 100. E4.9 proved one Day-1 fill still existed in the E3B.36A owner at Day 20 but did not supply a lifetime player query. Trusted E3B.2 retains `PLAYER_COMMITTED_TRADE / PLAYER_PRIMARY` entries in producer-sequence order; entries contain only the player's side flags and trade values, no counterparty owner. `GameSessionRuntime.captureCareerCommittedPlayerTradeHistoryOwnerSnapshot()` already enforces active trusted Career and root → model lifecycle → book → engine capture; `CareerCommittedPlayerTradeHistoryOwner.captureSnapshotUnderEngineLock()` rejects prepared reservations, incomplete coverage, non-contiguous sequence and `lastSequence != entries.size()`. The 36F composite does not establish all-owner continuation. Existing research attachment uses generation plus transactionId and deduplicates only the bounded visible window; transactionId is not a stable lifetime identity.

### Constraints and Decision

1. Add a separate generation-bound Career formal query through `FormalTradingQueryFacade` and `GameSessionRuntime`, only for the active trusted fresh Career. Reuse the existing E3B.36A capture and root/model/book/engine gates, including root re-entry/active history pass, sticky/in-doubt, incomplete owner, and `CLOSE_PENDING` rejection. If factoring an already-admitted helper, retain the standalone E3B.36A wrapper and hold-count checks; never re-enter it under a second root admission. No new engine-to-root acquisition, owner mutation, callbacks, or I/O under these locks.
2. On the first page, set anchor high-water `H` to the captured confirmed last sequence. Return newest first, at most 20 entries. If H is zero, return an empty page without a next cursor. Otherwise first start at H inclusive. Each later cursor carries CareerId, current generation, `PLAYER_COMMITTED_TRADE`, `PLAYER_PRIMARY`, immutable H, and next inclusive sequence. The cursor is immutable and has no public constructor/setter. For each request, require matching Career, generation and producer identity, `1 <= next <= H <= captured lastSequence`, and a complete captured owner. Return sequences `next` down through `max(1,next-19)`; issue a next cursor with last returned sequence minus one only if this is positive. Appends above H do not enter an existing pagination traversal. Any invalid, stale, foreign, inconsistent, missing or unconfirmed state rejects; never fabricate an empty complete page.
3. The row's stable identity is `(CareerId, PLAYER_COMMITTED_TRADE, PLAYER_PRIMARY, producerSequence)`, detached as an opaque immutable equality token with no public constructor or raw identity/sequence getters. The cursor is a current-generation traversal handle, not a cross-generation capability. Project only the player's own transaction reference, symbol, price, quantity, simulation tick, timestamp, and the two player-side flags. Preserve a self-trade as one row with both flags true; do not guess one side or synthesize a second fill. Do not expose account objects, counterparties, NPC truth, raw owner, internal producer metadata/high-water, or live references. Preserve exact stored values; do not infer missing transactions or use bounded `TransactionJournal` as authority.
4. The minimal implementation may use the existing E3B.36A full immutable owner copy on each request, then project at most 20 records. It must disclose the O(lifetime history) allocation, scan and engine-lock hold as a residual; no claim of bounded capture cost. Direct owner paging is out of scope because it requires a separate source/locking decision. The new page is not a persistence frame and does not make the currently bounded research workspace or old evidence attachments lifetime-resolvable.

### Alternatives and Trade-offs

The recent 100-row view is insufficient for older still-retained fills. `transactionId`-based joins are rejected because uniqueness is not Career-wide; a separate producer-sequence-backed row token preserves repeated IDs. Exposing the owner snapshot would leak implementation metadata and live contracts; using its existing capture privately keeps the production change small but incurs full-copy cost. E3B.29's existing 20-item precedent avoids introducing a new game-tuning decision.

### Migration, Compatibility, and Rollback

No migration or persisted bytes. Preserve existing recent-trade query, research attach/dedup/expiry, E4.5 LIMIT history and its information boundary, E3B.36A/F APIs, writer/publication, Legacy/Sandbox, V1/V2 and UI. Rollback removes only the new query, cursor, player projection and their documentation; never delete, repair, replay, or mutate trade owner, notebook, or transactions.

### Reopen Triggers and Later-Phase Limits

Reopen before changing owner/producer identity, sequence/retention or deletion semantics, history coverage/failure gate, lock order, admitted modes/phases, page size/order, raw identity exposure, source join/attachment, direct bounded owner paging, restore/rebind or storage. This query proves only confirmed player-trade availability in one current in-memory Career; it does not close 30-day quote/depth coverage, other owners' shared cut, all-owner frame, E3C.2 Windows strict durability, close checkpoint, or cross-process continuation. `CareerStorageCapability` remains `UNSUPPORTED`; UI remains deferred.

### Minimum Verification Boundary

Run production compile and independent narrow source review. Do not add or run tests for this slice. Record unverified dynamic cases including stale/foreign cursors, duplicates, self-trades, new appends between pages, interleavings, incomplete history and allocation pressure. Source review is not runtime proof.

The E4 host ADR still requires host access to remain through `FormalTradingQueryFacade`; this addendum does not require changing the host ADR. Any new host/runtime public access that bypasses the facade requires a separate reopen.

## Addendum: E3B.36G player inference and seven-owner common cut

### Status

`ACCEPTED_WITH_GATES` (2026-11-17). This narrowly reopens E3B.35 and E3B.36C/F owner-inclusion limits to place the Career player's raw E0-8 candidate state in the existing trusted six-owner capture cut. It does not close the overall save gate.

### Context and Current State Evidence

E4.6 updates `CareerNamedActorInferenceRuntime` after the trusted Career root completes the public-intelligence pass, while root/model admission is still held (`GameSessionRuntime.runSimulationTick`, `acceptCareerInferenceFrame`). Ordered raw points, de-duplication watermarks and latest evaluation affect the player's later candidate query. The journal archive omits unchanged, incomplete and unavailable input frames, so E3B.35 captures raw state rather than reconstructing it. E3B.35 capture validates the model boundary before and after `runtime.captureCareerOwnerSnapshotFromRoot`, uses a root-issued one-use permit, and copies under root lifecycle → model lifecycle → player runtime monitor → accumulator monitor. `SimulationOwnedPublicIntelligenceJournal.generation()` and `.symbol()` read final fields without entering the journal monitor; the permit validates the exact current journal and runtime references. E3B.36F separately captures research → journal/archive → committed trades/accounts/OrderBook/player LIMIT within a root/model admission; independent E3B.35 and E3B.36F captures cannot prove one cut.

### Constraints and Decision

1. Add a fixed-purpose trusted-root route and immutable, root-private-constructed seven-owner envelope: `CAREER_PLAYER_NAMED_ACTOR_INFERENCE/PRIMARY` revision 1 plus the existing E3B.36F six-owner envelope. Keep E3B.35 and E3B.36F standalone APIs and metadata unchanged. Under one uninterrupted root lifecycle → model lifecycle admission, capture E3B.35 first through its existing permit, model-before/model-after assertions, root-consumed assertion and `finally` revocation; release runtime and accumulator monitors before continuing. Then execute E3B.36F research capture/revoke → E3B.36E journal monitor capture/revoke → E3B.36D book/engine/account cut. No journal/runtime/accumulator/identity-sequence monitor remains held when taking book/engine/account locks. Preserve the existing E3B.36E root-created, narrowly scoped permit-issuer callback; do not add a caller-supplied callback or I/O.
2. Extract private already-admitted helpers from existing E3B.35 and E3B.36F wrappers as needed, preserving existing guard and behavior. Do not re-enter either root wrapper, since each requires root hold count 1. Retain one-use, exact root/model/runtime/journal/accumulator, current-thread and active-permit checks; model boundary is checked before and after runtime copy, and all permits are revoked on every path. Reject untrusted/stale/inactive root, re-entry, active history pass, active root tick/inference-frame authority, close/failure/in-doubt/non-quiescent state, mismatched owner binding or any capture stamp. A valid initial or unavailable candidate is captured as-is; do not require a confirmed current frame or synthesize a default.
3. Require candidate owner kind, `PRIMARY`, revision 1, `PRESENT` and `TRUSTED_FACTORY`; candidate CareerId, generation, day, phase, tradingTicksCompleted, phaseEpoch and simulationTick must equal the corresponding shared E3B.36F stamp, transitively checked across the six existing owners. Candidate symbol must equal journal, research, trade and LIMIT symbols and the model's actual symbol. Account and book DTOs do not carry a symbol field: preserve the existing E3B.36C model-symbol/reference binding and shared cut; do not invent a field or claim direct seven-DTO symbol equality. Candidate `journalGeneration` must equal the copied journal stamp's `journalGeneration` and common generation; `runtimeGeneration` and `accumulator.generation` must match it. Reuse the exact current journal instance validated by the existing permits, not a separately supplied journal. Any mismatch rejects the entire envelope.
4. Preserve all E3B.35 raw candidate points in order, actually present watermark entries, configuration, source/support/rising ticks, availability and full latest evaluation. Do not limit to the public 64-item projection, correlate source ticks against the archive, require `lastSourceTick == simulationTick`, or replay transitions: initial/unavailable, sentinel and legitimate lag states remain valid. Preserve E3B.36F research attachments and E3B.36E transition evidence exactly; the latter proves only post-install producer-transition coverage and does not prove full public input or 30-day quote/depth history.
5. Aggregate remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`; `CareerStorageCapability` remains `UNSUPPORTED`. No all-owner frame, restore/rebind, save/load/publish, new query, E4.6/E4.8 inference behavior, Kevin, News, matching, UI or storage changes are authorized.

### Alternatives and Trade-offs

Timestamp-matching independent snapshots can mix a completed candidate with a different journal/trade cut; archive replay cannot recover omitted frames, and the public candidate view omits raw state. One continuous admission prevents those mixes but extends time under root/model locks and adds detached-copy cost. It does not prove the future restore algorithm or all historical inputs.

### Migration, Compatibility, and Rollback

Add only the internal envelope, fixed-purpose route/private helper refactor, and directly linked Phase/inventory/gap documentation. No persisted schema migration. Preserve existing E3B.35/36F/36E/36D routes and live owner semantics. Rollback removes the seven-owner route/envelope/helper refactor only; retain standalone APIs and never reset/reconstruct the inference accumulator, journal, research, accounts or trades.

### Reopen Triggers and Later Limits

Reopen for candidate fields/policy, runtime/journal binding or writer path, owner inclusion, admission/permit/lock order, journal coverage/input semantics, or restore/rebind/all-owner/storage design. Other owners, research/source identity reconciliation, 30-day quote/depth, cross-generation recovery, close checkpoint and Windows strict backend remain open; this is one common-cut precondition, not playable persistence.

### Minimum Verification Boundary

Production compile and independent narrow source review against lock lifetime, both model boundary checks, permit finally/revocation, candidate/journal generation and stamp validation, unchanged E3B.36F/E3B.35 routes, and no E4/storage behavior changes. No broad, 20-day or UI suite. Non-empty/unavailable candidate variants, stamp mismatch, permit reuse, dynamic lock interleavings and failure injection remain residual if not dynamically exercised.

## Addendum: E4.11 Career historical trade research attachment

### Status

`ADOPTED_WITH_GATES` (2026-11-18). This narrowly reopens E4.10's explicit evidence-attachment exclusion so a player can attach one confirmed historical Career trade page row to a research hypothesis. It does not establish a stable cross-generation source link or enable Career continuation/storage.

### Context and Current-State Evidence

- E4.10 exposes the trusted player's committed trades as detached pages. Its opaque row identity represents `(CareerId, PLAYER_COMMITTED_TRADE, PLAYER_PRIMARY, producerSequence)`; page display values are not authority for a mutation.
- E3B.36A captures the complete committed-trade owner. `transactionId` is not guaranteed unique across that owner's lifetime.
- Existing trade evidence attachment in `GameSessionRuntime` resolves from the bounded recent options, excludes duplicate transaction IDs and self-trades, and stores a detached `PlayerResearchTradeEvidenceSnapshot`. `PlayerResearchNotebook` deduplicates and removes attachments by `(generation, transactionId)`; the snapshot does not retain producer sequence.
- E4.10 expressly excluded attachment and set attachment/source joining as a reopen trigger. E3B.36G does not prove Career storage, all-owner continuation, or cross-generation restore.

### Constraints and Decision

1. Add a Career-only research command through `FormalTradingCommandGateway` that accepts a hypothesis ID, an E4.10 opaque `RowIdentity`, role, and note. Do not accept or trust a caller-provided trade projection.
2. Keep `RowIdentity` private-constructor and accessor-free. Retain its existing equality/hash key `(CareerId, producer kind, producer instance, producer sequence)` and add a private `issuedGeneration` set only by trusted page projection. Every command must check `issuedGeneration == expected generation == currently active generation`; equality or a cached token must not replace this check.
3. Within one trusted root → model lifecycle admission, reuse the E3B.36A complete owner capture and its active-history, sticky/in-doubt, close, in-flight, and quiescence gates. If needed, extract a private already-admitted helper shared with the standalone capture wrapper. Preserve the standalone `holdCount == 1`/re-entry checks and one-use permit cleanup; never re-enter the wrapper while already holding root admission.
4. Resolve the requested sequence only from the trusted same-cut owner. Validate Career ID, generation, producer kind/instance, complete owner coverage, sequence/high-water, and the source entry. Count the source `transactionId` across the entire captured owner and reject unless it occurs exactly once. Reject missing/foreign/stale identity, source mismatch, owner/gate failure, and self-trade (`playerBuyer == playerSeller`) before acquiring the notebook mutation lease.
5. Release the OrderBook engine/book locks after capture while retaining root/model lifecycle admission, then acquire the existing Career root mutation lease and attach an immutable snapshot built from the authoritative owner entry. Use the stored transaction ID, symbol, side, price, quantity, and tick; counterparty is fixed to UNKNOWN. Preserve the existing hypothesis limit, role/note validation, generation+transactionId deduplication/removal, and prior attachments. Preserve the existing evidence symbol `strip()` behavior; do not claim byte-for-byte projection identity.
6. Keep the existing bounded recent-trade attachment route, Legacy/Sandbox behavior, existing evidence DTO/schema, E3B.36A standalone route, E3B.36F/G semantics, persistence formats, and UI unchanged. This is same-session gameplay only.
7. Classify expected source/hypothesis business rejections and return safe player-facing messages. Any unclassified exception or internal owner/capture failure must map to the fixed Career-safe error; do not return its raw exception text.

### Alternatives and Trade-offs

Resolving from `transactionId` alone is rejected because duplicate IDs can select the wrong trade. A producer-sequence field in the evidence owner would enable stronger duplicate-ID and retention semantics, but requires a separate owner revision, restore/rebind and migration decision; it is deferred. Taking the notebook mutation lease before the engine/book capture is rejected because it reverses the required lock order. The selected path copies and scans the complete trade owner, so allocation, scan time, and capture lock cost grow with lifetime history.

### Compatibility, Migration, and Rollback

No existing attachment snapshot is rewritten and no persisted schema is added. Existing E4.10 row equality, E3B.36A capture API, E3B.36F/G owners, bounded recent attachment, Legacy/Sandbox routes, and V1/V2 formats remain unchanged. Rollback removes the new command, trusted row-generation issuance field, already-admitted helper only if no other route uses it, and direct Phase references. Any already attached snapshot remains readable/removable using the existing notebook behavior; rollback does not delete evidence, reset the notebook, or reconstruct source history.

### Residual Risk and Reopen Triggers

- Uniqueness is checked only at attachment time. A later transaction may reuse the same ID; the evidence snapshot retains only generation plus transaction ID and cannot preserve the producer sequence.
- `sourceCurrentlyRetained` still describes membership in the bounded research option window. A newly attached older trade can immediately display `false` while still present in the complete owner; later ID reuse can make it display `true`. This flag is not source identity validation and must not authorize deletion or reattachment.
- Reopen before changing evidence identity/format, duplicate-ID semantics, complete-owner retention reporting, token equality/generation rules, lock order, owner retention/compression, cross-generation restore/rebind, or Career storage.
- E4.11 does not close E3B.36 all-owner continuation, 30-trading-day quote/depth history, E3C Windows strict durability, or cross-process continuation. `CareerStorageCapability` remains `UNSUPPORTED`; native UI remains deferred.

### Minimum Verification Boundary

Production compile and independent narrow source review. Do not add or run tests for this slice. Residual dynamic cases include old-generation and foreign tokens, absent/duplicate IDs, self-trades, attachment beyond the recent 100-row window, dynamic lock interleavings, and failure injection.

## Addendum: E3B.36H Trusted Career account writer fencing

### Status

`ADOPTED_WITH_GATES` (2026-11-18). This decision permits a narrow trusted-new-Career account writer fence as one prerequisite for a future all-owner common cut. It does not close E3B.36, enable capture of all owners, or enable Career save/load/restore.

### Context and Current-State Evidence

- `UserAccount` currently admits general `freezeFunds`, `freezeStocks`, `unfreezeFunds`, `unfreezeStocks`, `restoreState`, and static settlement through `CareerAccountMutationGate` shared mutation leases. Shared leases do not serialize writers with each other and do not require model lifecycle admission.
- `CareerCapturePermit` and `CareerParticipantAccountCapturePermit` use the gate's exclusive capture lease while copying account state. This excludes admitted shared writers during that copy, but independent owner snapshots taken before the exclusive lease can be separated from account state by a direct account alias writer.
- `StockMarketModel` creates the account gate for new Career models and binds each account during model bootstrap. `GameSessionRuntime.createCareer` is the trusted factory; public model/runtime constructors and `createCareerSession()` remain non-trusted routes. A trusted-only fence therefore must be installed from the one-use bootstrap/origin capability, before bootstrap can publish any account alias, and must not be inferred from mode, a public boolean, or tick zero.
- Package membership is not itself a trusted boundary. The history bootstrap permit must accept only the private origin capability issued by `GameSessionRuntime.createCareer`, and each origin may issue that permit once; an arbitrary same-package caller or non-null object cannot establish trusted Career identity.
- `OrderBook` currently has generic account reservation, release, and settlement call sites for LIMIT/FOK, ordinary fills, cancellation, and cleanup. `CareerOrderBookTradePublicationAuthority` already provides Career-specific operations for a subset of these paths. The current `assertCareerSettlementAllowed` checks model admission but does not itself prove every settlement participant belongs to the exact model gate and roster or that the batch came from the active OrderBook plan.
- The account mutation/capture code uses model lifecycle admission around model-owned transaction paths. Preserve those existing exclusions and do not introduce a shared-account-lease holder that waits for model lifecycle/engine while a competing path can wait for the account gate. No shared-to-exclusive lease upgrade is permitted.

### Constraints and Decision

1. Fence only accounts belonging to a trusted fresh Career created by `GameSessionRuntime.createCareer` with the actual one-use origin/history bootstrap. Install the non-public, one-use, construction-thread-bound capability before account binding or alias publication. If construction order cannot establish that all 37 accounts are fenced before any writer can escape, fail closed and do not mark the Phase complete.
2. Leave untrusted `createCareerSession()` roots, Legacy, Sandbox, and detached `RESTORING` behavior unchanged. Do not upgrade an existing root to trusted. Keep `restoreState` disabled by the current model lifecycle/RESTORING/unpublished guard.
3. For a fenced account, reject general `freezeFunds`, `freezeStocks`, `unfreezeFunds`, `unfreezeStocks`, and static `settleTrade`/`settleTrades` before the first ledger or audit write. A settlement batch must be rejected atomically if any account is fenced, if accounts cross gates, or if the batch mixes bound and unbound accounts. Preserve generic behavior for unbound accounts.
4. Route legal trusted Career LIMIT reserve and failed cleanup, FOK batch reserve/rollback/release/settlement, ordinary/partial/market fill, player/NPC cancellation, and DAY-close cancellation through exact authorities bound to the current model, OrderBook, account identity, receipt/plan, and execution thread as applicable. A trusted owner path may not fall back to generic release/reserve helpers when authority is absent; it must fail closed. Validate every account in a multi-account settlement before the first ledger mutation, including exact gate, model roster identity, non-null participant, and active OrderBook plan/one-use receipt binding. Preserve existing valid self-trade behavior and existing `UNKNOWN`, `COMMITTED_WITH_AUDIT_FAILURE`, and fail-stop meanings.
5. Keep the current lifecycle exclusions and ledger multi-account ordering. Do not impose a new single linear lock order: tick paths currently hold model lifecycle → shared account lease → engine; capture is under the same model lifecycle and holds engine/book then account-exclusive. These paths are mutually excluded by the same model lifecycle. Shared-lease callbacks must be pure, short, and nonblocking; they must not wait for model/engine locks or arbitrary callbacks. No shared-to-exclusive upgrade is allowed. If a current reachable alias path violates these constraints, stop and reopen the ADR rather than adding a blocking order.
6. Account capture can be considered protected from direct account aliases only after the trusted fence prevents all general writes before lease admission. Do not use this as evidence that public-intelligence history is complete or that every other continuation owner is covered.

### Alternatives and Trade-offs

- Continuing to take independent snapshots without a trusted writer fence is rejected: a direct account alias can mutate between earlier owner snapshots and the account-exclusive copy.
- Holding the account-exclusive lease across all owner capture is rejected because it unnecessarily blocks all account writers during long journal/book/runtime copies and conflicts with existing lifecycle/engine sequencing.
- Disabling or fencing accounts in all modes is rejected because it changes Legacy, Sandbox, untrusted Career, and detached restore compatibility.
- Adding only a capture test or snapshot does not close the write-admission boundary. The selected route closes only trusted-new-Career account writers while preserving generic APIs for existing compatibility scopes.

### Compatibility, Migration, and Rollback

No persisted schema or wire format changes. Existing Career history gates, ledger outcome meanings, valid self-trade behavior, Legacy/Sandbox/untrusted Career behavior, and detached restore guard remain unchanged. Rollback removes the trusted-only fence capability and its account/OrderBook authority checks as one unit, restoring the prior implementation while retaining live ledger/history state; do not dynamically disable the fence on an already-running Career and do not claim a complete frame after rollback.

### Hard Gates, Residual Risk, and Reopen Triggers

Implementation may proceed, but this Phase may be marked complete only if all four gates are evidenced:

1. All 37 accounts are fenced from construction through binding before any mutable alias can escape.
2. LIMIT, FOK, fill, cancellation, close cancellation, and failure cleanup have a complete call-site crosswalk; trusted Career never reaches generic write/release fallbacks.
3. Each multi-account settlement validates the exact gate and roster account identities and consumes an unforgeable, one-use OrderBook proof built from the actual complete FOK execution plan or current single fill. The proof retains the immutable source plan, checks every fill and requested quantity against the settlement batch, and is consumed under the same engine lock before any ledger mutation.
4. Reachable shared-lease paths and close guards cannot wait in reverse across model lifecycle, engine, or account-exclusive capture; preserve the same-lifecycle exclusion and forbid lease upgrade.

If any gate cannot be proven within the approved implementation scope, leave E3B.36H `BLOCKED`, do not claim the account writer blocker is closed, and return to Architect. Reopen for changes to trusted-root/origin semantics, account creation or alias publication, OrderBook plan/receipt contract, settlement result meanings, lock/lifecycle boundaries, restore behavior, or any change intended to close public-intelligence history. E3B.36 remains blocked by the separate complete public-intelligence input-history gap; E3C, storage, cross-day persistence, and UI remain out of scope.

### Minimum Verification Boundary

Production compile plus independent Terra Max source review. Do not broaden into unrelated test suites. The review must inspect all four hard gates and the diff; dynamic lock interleavings, escaped-alias attempts, failure injection, and exact settlement-plan misuse remain residual unless directly exercised.

## Addendum: E3B.36I Trusted public-intelligence tick-input history

### Status

`ADOPTED_WITH_GATES` (2026-11-18). This permits a trusted Career owner for the exact public-intelligence inputs consumed on ticks. It closes only the missing tick-input streams listed here; it does not close complete public-market history, all-owner reconciliation, restore, or persistence.

### Context and Current-State Evidence

- `PublicMarketFactProvider.capture(model)` builds the immutable `PublicMarketFactFrame` used by L1, while the provider retains only the latest frame and a bounded set of prior depth samples. `SimulationOwnedPublicIntelligenceJournal` evaluates the frame and then drops it. The retained candidate is not the complete sequence of delivered facts.
- `GameSessionRuntime` separately builds a pre-tick `CareerNamedActorInferenceEvidenceFrame` delivered to the model and a post-pass frame delivered to the player accumulator. Their source tick, availability, content, and completion status can differ; one cannot be reconstructed from the other or from archived semantic transitions.
- E3B.36E proves only the trusted-install transition-archive prefix. It does not include unchanged, unavailable, or incomplete consumer inputs. Separately, Lao Wang reads the bounded `PublicMarketActivityJournal` during a model tick, while commands and close can add events between ticks; that event-level input is outside this addendum and remains for E3B.36J.

### Constraints and Decision

1. Add one private trusted history owner with composite identity `CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY / PRIMARY`, installed by the fresh trusted `GameSessionRuntime.createCareer` root before the first journal produce or prior-frame delivery. Bind it to the exact root, model, journal, CareerId, generation, and issuing thread. No old Career, general model, Legacy, Sandbox, or public API can be retroactively upgraded or backfilled.
2. Preserve three distinct append streams, with independent monotone non-reused producer sequences and per-stream baseline/high-water:
   - `CAREER_PUBLIC_MARKET_FACT_INPUT / PRIMARY`: the exact immutable `PublicMarketFactFrame` object/value actually passed to L1, including its original availability/state and bounded-provider projection. Do not re-query, substitute, merge, or deduplicate by tick.
   - `CAREER_MODEL_PRE_TICK_INFERENCE_INPUT / PRIMARY`: the exact frame actually consumed by a model tick that advanced into the decision path. A call that did not advance is not a consumed frame; a no-op may retain a mutation-free `PREVENTED` control outcome without advancing this stream's confirmed sequence.
   - `CAREER_PLAYER_POST_PASS_INFERENCE_INPUT / PRIMARY`: the exact frame actually consumed by the player inference accumulator after the current journal pass, including `CONFIRMED`, `INCOMPLETE`, or `UNAVAILABLE` state. Do not infer this stream from the pre-tick input or assume equal frames have equal identities.
3. Each record retains its stream identity and original value plus CareerId, generation, day, phase/epoch, source tick, symbol, pass/consumer identity, source state, and relevant coverage status. A source tick is correlation metadata, not an identity or deduplication key. A legal null/unavailable input must be represented as its actual state; do not synthesize an empty frame. If legality or delivery cannot be proven, fail closed.
4. Reserve required stream slots and checked sequence ranges before entering irreversible tick work. Confirm a stream prefix only after its actual consumer and the tick/pass outcome complete. A pre-advance `PREVENTED` outcome must be mutation-free. After a tick has advanced, any unknown publication, allocation, append, consumer mutation, or confirmation outcome retains the confirmed prefix, marks the relevant owner/root state `IN_DOUBT`, and freezes continuation; do not rollback, rerun the tick, or reuse an uncertain sequence.
5. Journal transition-pass semantics stay unchanged: journal completion remains before player post-pass inference. Use a separate exact root/model/journal/generation/pass/thread-bound failure authority spanning the post-archive gap through the player consumer completion; do not extend the existing archive reservation past its established `completePass` point or claim it covers a later failure.
6. Preserve exact raw input detail for at least the latest 30 trading days. Do not apply the adopted 60-logical-tick summary to records within that window or to decision/reference facts whose eligibility for lossy aggregation has not been proven. The adopted 128 MiB encoded / 256 MiB decoded limits are whole-save limits, not an invented per-owner eviction budget; no data may be silently discarded to meet them.
7. Extend the E3B.36G capture inside one root/model lifecycle admission. Copy this owner and release its monitor before copying the journal and the existing seven-owner cut. Validate each stream's origin, stamps, baseline, ordered sequence/high-water, completed pass/consumer counts, pending state, sticky failure, and cross-stamps against E3B.36E's delta/count/archive evidence. Reject any missing, duplicate, reversed, unconfirmed, mismatched, or `IN_DOUBT` prefix without repairing it.
8. The only positive coverage claim is `POST_INSTALL_TICK_INPUTS_COMPLETE` for these three trusted-install-to-capture consumer streams. Preserve the existing anonymous projections, transition archive semantics, E3B.36G API, general `UNKNOWN/INCOMPLETE` state, mode boundaries, and `CareerStorageCapability.UNSUPPORTED`.

### Alternatives and Trade-offs

- Replaying transition archives, retaining only the latest frame or 64 depth samples, re-querying by tick, or treating equal source ticks as duplicate evidence is rejected: each loses unchanged, incomplete, unavailable, or separately consumed input values.
- Extending the existing transition-archive reservation until player inference finishes is rejected because the journal pass completes before that consumer and already has a defined state machine. A separate failure scope owns the later gap.
- Lossy summaries or a guessed in-memory cap for these input records are rejected. Exact immutable frames increase memory use and capture time; 30-day workload and final encoded/decoded size still require later capacity evidence.

### Migration, Compatibility, and Rollback

This is trusted-new-Career in-memory evidence only. Existing Legacy/Sandbox behavior, G-06 and News behavior, public query/UI, V1/V2 bytes, matching, and E3B.36E/G standalone APIs remain unchanged. Rollback stops creation of new trusted roots using this owner and removes its producer/capture wiring after active sessions end; never unload it from a live root or backfill an older session. Keep existing E3B.36E/G APIs.

### Explicit Follow-up Boundary

- **E3B.36J** owns lossless event-level public activity and quote/depth history, including tick-between commands/close, 30-day day mapping, G-06 observation links, research references, and only then eligibility-based 60-tick summaries. A per-tick five-level frame does not prove intervening changes.
- **E3B.36K** owns bootstrap no-gap evidence, source/reference reconciliation across all owners, and the full same-cut all-owner frame/capacity gate. E3B.36I must not claim the complete public-intelligence or all-owner blocker is closed.
- E3C strict Windows durability, trusted restore/publish, cross-process continuation, and native UI retain their existing gates.

### Reopen Triggers and Verification Boundary

Reopen if a tick producer/consumer, input semantics, owner identity, decision/reference retention eligibility, failure scope, lock order, or future restore/rebind contract changes. Phase completion requires production compile and independent narrow source review of all three stream fidelities, bootstrap timing, reserve/confirm/PREVENTED/IN_DOUBT behavior, cross-stamps, 30-day detailed retention, and integration with E3B.36E/G. Dynamic allocation/append failures, lock interleavings, exact 30-day capacity, and runtime recovery remain explicit residuals unless directly exercised. Do not run unrelated full-suite, soak, or UI checks.

## Addendum: E3B.36J.1 Career OrderBook public-activity history owner

### Status

`ADOPTED_WITH_GATES` (2026-11-18). This permits a trusted fresh-Career owner for exact anonymous `PublicMarketActivityJournal` events from an explicit install-after baseline. It does not establish bootstrap completeness, post-mutation quote/depth history, G-06 consumption/reference links, all-owner continuation, or Career persistence.

### Context and Current-State Evidence

- `PublicMarketActivityJournal` is a bounded 256-event deque; its immutable event contains source tick, sequence, kind, side, price, and quantity. The bounded frame is consumed by Lao Wang and its completeness/high-water affect whether that consumer updates.
- `OrderBook` has activity preparation/commit paths for accepted LIMIT orders, cancellation, ordinary/fill publication, FOK batches, and DAY close. Close has dedicated commit-with-evidence paths. Some FOK trade activity is committed before the corresponding book fill mutation, so the event commit is not a post-fill quote/depth snapshot.
- `PublicMarketFactProvider` captures up to five levels per tick and retains only a bounded prior-depth sample; it cannot reconstruct order-book changes between ticks. Existing PlayerResearch evidence keys refer to L1/L2 transitions, not raw OrderBook events.
- Existing `CareerOrderBookTradePublicationAuthority.failCareerOrderMutation` can freeze order admission for an exact model/OrderBook boundary, but it does not itself mark a future activity owner `IN_DOUBT`; the close failure route is separately receipt-bound. The 36I tick-pass permit is not authority for command or close failures.

### Constraints and Decision

1. Add a private trusted fresh-Career OrderBook owner identified as `CAREER_PUBLIC_MARKET_ACTIVITY / ORDER_BOOK:PRIMARY`. Preserve the source event's immutable anonymous values and real producer sequence. Identity is CareerId + producer kind/instance + source sequence; tick is correlation metadata, never a deduplication key. Do not add participant identity or alter bounded-frame semantics.
2. Establish an explicit install-after source high-water baseline under trusted root/model/OrderBook admission. Coverage begins after that baseline only; do not backfill bootstrap or earlier activity. Retain source order and repeated events. Keep raw events append-only with no summary or eviction in 36J.1; the adopted 30-day detail rule and whole-save capacity limits still apply. Eligibility-based 60-logical-tick summary belongs to a later phase.
3. Crosswalk every accepted, cancelled, traded, FOK, and DAY-close source prepare/commit/cleanup branch. Reserve owner capacity and checked sequence evidence before irreversible account/book work. Capture the exact event and source high-water in the same engine-lock order as source commit; do not infer commit success from `commitPrepared()`'s void return or a later bounded-deque scan.
4. Obtain day/phase/epoch from a boundary already holding model lifecycle admission and pass the detached stamp into the engine path. Never call back into model lifecycle state while holding the engine lock.
5. On proven pre-mutation failure, release only an uncommitted reservation. If a source event committed or its outcome is unknown but the owner result is missing/unknown, mark the owner sticky `IN_DOUBT` before releasing the protected locks, then use the exact activity-history failure authority to freeze `careerOrderAdmissionFrozen` with a fixed safe failure reason. Preserve close's existing close-in-doubt outcome and committed-trade publication ordering. Do not reuse the E3B.36I tick-pass permit.
6. A failed activity owner blocks subsequent Career book/tick mutation. Root state-changing commands must check the activity failure gate before their first side effect; do not claim the root history failure cell was rejected or the scheduler drained unless a separate bridge proves it. Existing player-safe reads may remain available. Owner capture and any aggregate claiming to include 36J must reject pending, frozen, sticky failure, prefix mismatch, or `IN_DOUBT` before and after copy.
7. Positive coverage is limited to the exact post-install activity prefix. Bootstrap no-gap, tick-between quote/depth events, G-06 consumed links, reference eligibility, lossless/summary mapping across all owners, and all-owner continuation remain outside 36J.1.

### Alternatives and Trade-offs

- Re-copying the bounded 256-event deque can miss high-frequency between-tick events; tick snapshots or L1/L2 transitions cannot reconstruct raw activity or original ordering.
- Storing only after-tick depth on the current trade activity commit path would associate a pre-fill FOK activity with a post-fill state it does not prove.
- Adding synchronous model/root callbacks from under the engine lock risks lock inversion. The selected route passes lifecycle stamps inward and uses a purpose-bound failure authority that does not acquire root/model locks in reverse order.
- Append-only raw history increases memory and snapshot work. No guessed per-owner cap or silent loss is allowed; exact 30-day capacity and final 128/256 MiB whole-save fit remain unproven.

### Migration, Compatibility, and Rollback

Trusted fresh Career only, with no persisted schema change and no upgrade/backfill for an existing root. Preserve Legacy/Sandbox/untrusted Career behavior, the bounded activity frame's ordering/completeness semantics, and existing 36I/36G contracts. Rollback stops creation of new roots using the owner; after active roots end, remove the owner and wiring as one unit. Never hot-unload from a live root or replay/undo committed events.

### Hard Gates, Residual Risk, and Reopen Triggers

The Phase may complete only after source crosswalk covers all event kinds and close/FOK branches; install baseline and real source sequence are exact; lifecycle stamps arrive without reverse lock acquisition; pre-mutation reservation covers owner append; and unknown committed outcomes mark the owner `IN_DOUBT` and freeze model book/tick plus every root state-changing command before its first side effect. Snapshot and aggregate capture must reject this owner when pending, incomplete, frozen, or in doubt. If any state-changing root entry cannot be gated before mutation, stop that route and reopen the architecture for a root reject/drain bridge. Reopen for changes to event semantics, source sequence, receipt/authority, lock order, summary eligibility, owner identity, or restore/rebind.

### Minimum Verification Boundary

Production compile and independent narrow Terra Max source review only. Do not add or run tests, full Maven suite, soak, or UI checks. Source review must inspect the exact prepare/commit/outcome crosswalk, all root command admission points, failure latch ordering, capture rejection, and legacy-mode compatibility. Dynamic allocation/commit failures, 30-day capacity, and lock interleavings remain residual unless directly exercised.

## Addendum: E3B.36J.2 Career OrderBook quote/depth history owner

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes one fresh trusted Career owner for exact anonymous quote/depth projections taken after each confirmed outer OrderBook mutation. It does not claim that a player or NPC observed the projection, establish bootstrap completeness, or close all-owner continuation/storage.

### Context and Current-State Evidence

- `PublicMarketOrderBookProjector` produces the existing anonymous two-sided top-five projection, including side availability, price, remaining volume, order count, and tick size. `StockMainModel` owns the current quote; `OrderBook` owns the live depth.
- 36I records facts delivered at ticks, while 36J.1 records raw anonymous source activity. Neither records the final book state between ticks.
- FOK and ordinary matching can commit several activity events and apply several fills under one engine lock. The event commit may precede the corresponding book update; an intermediate state is not the final public projection for that outer operation.

### Constraints and Decision

1. Install the owner only for a trusted fresh Career, under root → model lifecycle → OrderBook → engine admission, with a baseline quote, depth, and 36J.1 activity high-water. Positive coverage is post-install only.
2. Emit one append-only record after each outermost engine-lock operation that confirms a source activity and a completed book mutation. Capture the current stock quote and the existing anonymous `PublicMarketOrderBookFacts` projection while the engine lock still owns the final state. Keep identical projections and same-tick operations; never deduplicate by tick.
3. Record Career/generation/book identity, monotone owner sequence, lifecycle stamp, operation kind, exact contiguous 36J.1 source activity sequence range and event kinds, quote price, and detached two-sided top-five facts. Do not infer participant identity or assert that a consumer observed the state.
4. Reserve owner append capacity and checked sequence before source/account/book side effects. Group FOK and ordinary multi-fill work by the outer lock; do not expose pairwise, per-fill, preflight, rollback, or restore intermediate snapshots. If source/book commitment is unknown or the final projection cannot be appended, mark the owner sticky `IN_DOUBT` and freeze through the existing exact-book/model activity failure authority before releasing the engine lock.
5. Reuse the 36J.1 root first-side-effect gate and capture admission. Detached copy must reject stale generation/baseline, source/high-water mismatch, pending state, `IN_DOUBT`, or frozen continuation. This owner is a separate capture and is not silently added to the 36I aggregate cut.
6. Keep history append-only in this phase. The adopted 30 trading day detail window, eligible 60-logical-tick summaries, and 128 MiB encoded / 256 MiB decoded whole-save limits remain unchanged; no per-owner quota or early eviction is invented.

### Alternatives and Trade-offs

- Capturing on each activity commit mislabels FOK and multi-fill intermediate state as the completed book result.
- Capturing after unlock can race another operation and no longer proves which source sequence range produced the projection.
- Capturing only tick input misses accepted/cancelled orders and multiple book transitions between ticks.
- The engine-lock hook avoids lock inversion but adds work to the committed mutation path; an append/projection failure must freeze the Career continuation.

### Migration, Compatibility, and Rollback

No wire, persistence, schema, or UI change. Legacy, Sandbox, untrusted Career, the bounded public activity frame, 36I delivered-input streams, and 36J.1 source values retain their existing behavior. Stop creating new Career roots that install this owner to roll back; remove its wiring after active roots end. Never undo committed account/book/activity changes.

### Hard Gates, Residual Risk, and Reopen Triggers

The Phase may complete only when every relevant activity-producing branch is covered by its outermost lock boundary; FOK and multi-fill capture only after all fills; links are contiguous and source-backed; quote/depth projection is equivalent to the current public projector; and every unknown post-commit outcome freezes before unlock. Reopen if source commit order, lock boundaries, projection semantics, capture identity, root failure gate, 36I capture, or summary eligibility changes. Runtime allocation failures, 30-day capacity/save-budget fit, and lock interleavings remain residual under the requested narrow validation.

### Minimum Verification Boundary

Production compile and independent narrow Terra Max source review only; do not add or run tests, full Maven suite, soak, or UI checks. Review source branches, finalization-before-unlock, FOK/multi-fill grouping, activity links, privacy, failure ordering, and mode compatibility.

## Addendum: E3B.36J.3A Career G-06 consumed activity links

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes recording the exact public activity events accepted by Lao Wang's G-06 observer in trusted fresh Career owner snapshots. It does not establish that G-06 observed 36J.2 quote/depth projections or complete actor coverage.

### Context and Current-State Evidence

- `StockMarketModel` supplies Lao Wang's observer with `OrderBook.publicMarketActivityFrame()` before his decision. `AnonymousPlayerActivityRuntime.observe` rejects unavailable, incomplete, stale, or future-containing frames; on accepted frames it processes only source sequences above its previous high-water and within the configured window. An accepted empty delta can still advance cognitive decay.
- PlayerResearch evidence is keyed by the stable hypothesis identity and the exact public-intelligence transition generation/sequence. It is not keyed by quote/depth and must not be joined by matching ticks or values.
- 36J.1 stores anonymous activity source facts; 36J.2 stores post-mutation quote/depth projections. Their separate identities remain separate unless a producer records an exact link.

### Decision

1. In trusted Career only, prepare and append one immutable G-06 observation receipt after each successfully accepted observer call. The receipt records the G-06 observation sequence, logical tick/window, prior and current activity high-water, and exact immutable source events newly processed. An accepted observation with no new events remains recorded because it may advance decay; rejected/incomplete frames are never labeled consumed.
2. Source event identity is `(CareerId, generation, CAREER_PUBLIC_MARKET_ACTIVITY, ORDER_BOOK:PRIMARY, source sequence)`, with source event values retained in the receipt for pre-install or otherwise unresolved crosswalks. Do not infer quote/depth consumption from these activity links.
3. Include the receipts in the existing detached G-06 owner snapshot. Do not change player/NPC decisions, public frame availability, Sandbox, or Legacy behavior.
4. Preserve PlayerResearch references under their existing stable hypothesis and transition identities. Do not infer a quote/depth fact from same-tick correspondence.
5. Generate a 60-logical-tick quote/depth summary only when each raw row is positively proven unreferenced, unused by every actor decision path, and semantically redundant. Missing provenance means raw retention. This addendum does not authorize eviction or claim a capacity reduction.

### Alternatives and Trade-offs

- Inferring consumed rows from tick, equal values, or current candidate evidence can misattribute stale/repeated frames and loses accepted empty observations; rejected.
- Linking G-06 activity to quote/depth would conflate separate inputs and does not prove what the actor received; rejected.
- A complete all-actor and research-to-quote provenance map costs more instrumentation. Until that exists, summaries may remain empty and raw records stay intact.

### Migration, Compatibility, and Rollback

This is an internal Career continuation-owner revision only; it changes no wire format, storage entry point, schema, UI, or gameplay decision. Legacy, Sandbox, and non-restricted production runtimes do not retain receipts. Rollback disables receipt capture for newly created Career roots after existing roots end; never discard source activity or research evidence.

## Addendum: E3B.36J.3B.1 Career L1 current-depth to quote/depth source receipt

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes one exact Career source receipt for the current depth projection consumed by each 36I `PublicMarketFactInput`. It does not prove provenance for the frame's retained prior-depth samples, any actor's decision snapshot, PlayerResearch attachment, or the full L1 frame.

### Context and Current-State Evidence

- `SimulationOwnedPublicIntelligenceJournal.producePass` calls `PublicMarketFactProvider.capture(model)` before L1 evaluation and then records that fact input in the existing Career tick-input pass.
- `PublicMarketFactProvider` caches one public fact frame per tick. Its `OrderBookFacts` includes the current depth projection and up to 64 prior depth samples; both are consumed by L1 analysis.
- E3B.36J.2 stores an append-only post-mutation anonymous quote/depth projection with Career/generation identity and owner sequence. The record sequence is zero for the trusted install baseline.
- Tick or value matching cannot prove which 36J.2 projection supplied the current L1 depth. A later high-water read can race a subsequent book mutation.

### Constraints and Decision

1. For trusted Career only, capture the current `PublicMarketOrderBookFacts` and its exact 36J.2 source identity in one engine-lock cut. The identity is `(CareerId, generation, CAREER_PUBLIC_MARKET_QUOTE_DEPTH, ORDER_BOOK:PRIMARY, ownerSequence)`; baseline owner sequence zero is valid.
2. The same immutable receipt records the 36I `CAREER_PUBLIC_MARKET_FACT_INPUT` EventKey and pass stamp when the journal registers the frame. Keep this as internal continuation metadata; do not add it to the player-visible `PublicMarketFactFrame` contract.
3. The provider cache owns the current-depth receipt with its cached frame. A same-tick cache hit reuses the original receipt and never rereads the source sequence.
4. Persist the receipt in the existing trusted Career tick-input owner/snapshot. Update the snapshot revision and validate Career/generation, source producer/book, owner sequence, fact EventKey, pass stamp, and the fact frame's consumer tick.
5. Only the current depth projection is in scope. Prior-depth samples keep their existing raw bounded values and remain unproven. Do not claim complete L1 frame provenance or make them eligible for summary/eviction.
6. Missing owner/capability, pending or in-doubt history, or unavailable exact source produces `UNKNOWN` while retaining the original frame and receipt attempt. A source facts/sequence mismatch also produces `UNKNOWN`; never infer from tick or matching values.
7. If fact input or receipt publication has committed but its result is unknown, use the existing 36I failure latch and freeze further Career admission before returning. Do not swallow the failure as ordinary `UNKNOWN`.
8. 36K reconciles exact source identity and sequence against its same-cut 36J.2 snapshot. Missing, out-of-range, or mismatched sources retain both raw histories and set link coverage to `UNKNOWN`.
9. Overall continuation remains `UNKNOWN_UNPROVEN`; this decision does not authorize summaries, eviction, Career storage, restore, or publish. Legacy and Sandbox behavior and public fact-frame fields remain unchanged.

### Alternatives and Trade-offs

- Joining by equal tick, price, size, or a later owner high-water can select a different same-tick mutation; rejected.
- Adding provenance to the public fact-frame payload would expose internal Career continuation identity through an API whose values are intended to be player-safe; rejected.
- Treating prior-depth values as sourced by the current 36J.2 row would incorrectly attribute older samples; rejected. They remain raw and unknown.
- Leaving the entire input unknown is safe but prevents any future source-backed compaction of the current depth facts; the receipt provides a bounded first link without claiming broader coverage.

### Migration, Compatibility, and Rollback

This is an internal trusted Career owner/snapshot revision only. It changes no public fact-frame fields, save format, storage entry point, schema, UI, or gameplay decision. Legacy and Sandbox continue to use the existing provider path without receipts. Rollback disables receipt production for new Career roots after active roots end and keeps the 36I and 36J.2 raw histories; never discard committed source facts.

### Hard Gates, Residual Risk, and Reopen Triggers

The Phase may complete only if the source facts and sequence are captured from one engine-lock cut, every confirmed 36I fact event has exactly one receipt with matching Career/generation/EventKey/pass identity, cache hits retain the original receipt, and 36K checks the exact 36J.2 prefix. Any uncertain source stays `UNKNOWN` and cannot support summary or eviction. Reopen if the L1 provider projection, cache lifetime, 36I pass contract, 36J.2 row schema/owner lifecycle, engine-lock boundary, or admission/failure gate changes. Prior-depth and other consumer provenance, 30-day capacity, and storage remain separate gates.

### Minimum Verification Boundary

Production compile and independent narrow Terra Max source review only. Do not add or run tests, broad Maven suites, services, soak, or UI checks. Review the same-lock source pair, receipt/cache identity, 36I prepare/record/confirm/failure order, 36K exact join, unknown/raw retention, and unchanged storage denial.

### Hard Gates, Residual Risk, and Reopen Triggers

Detached capture must validate contiguous observation sequence, source high-water, Career/generation identity, and stale/frozen admission. If observation history is incomplete or source identity cannot be joined, retain raw facts and report unresolved. Reopen if the G-06 observation window/consumer changes, research reference identity changes, any actor decision input gains/removes quote/depth, or 36J.2 summary eligibility changes. Runtime failure injection, long-run history memory, and 30-day/save-budget fit remain residual.

### Minimum Verification Boundary

One production compile and independent narrow source review only. Do not add or run tests, full Maven suite, soak, or UI checks.

## Addendum: E3B.36J.3B.2 L1 prior-depth sample source receipts

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This extends the internal 36I-to-36J.2 receipt contract from the current depth projection to each retained prior-depth sample. It does not establish provenance for model/player inference frames, other actors, G-06, PlayerResearch, or the complete L1 fact frame.

### Context and Current-State Evidence

- `PublicMarketFactProvider` currently copies its bounded prior `DepthSample` deque into each L1 fact frame, then appends the current sample and evicts entries beyond the 64-sample bound.
- E3B.36J.3B.1 records the exact 36J.2 source for the current depth projection, but expressly leaves prior samples unproven.
- Matching by depth values or tick cannot identify the source record; repeated equal values and multiple same-tick mutations are valid.

### Constraints and Decision

1. Keep each provider sample paired with its immutable source identity/status in one deque entry. Copy, append, cache, evict, reset, and detached owner capture preserve the pair. A trusted source with `UNKNOWN` status remains unknown permanently.
2. At 36I fact registration, create a receipt for every prior sample in frame order, bound to the exact fact `EventKey`, pass stamp, and sample index. Keep public `PublicMarketFactFrame` fields unchanged.
3. Reuse the 36J.3B.1 source identity `(CareerId, generation, CAREER_PUBLIC_MARKET_QUOTE_DEPTH, ORDER_BOOK:PRIMARY, ownerSequence)`. A source sequence may be referenced more than once; it is not a unique-sample key.
4. Bump the internal provider owner snapshot and 36I history snapshot revisions. Validate sample/receipt counts, order, source identity, fact/pass identity, and owner-prefix bounds.
5. In the private 36K candidate, reconcile each exact receipt to the same-cut 36J.2 record. Verify the sample's bid/ask availability and visible depth against that record. Missing, mismatched, out-of-range, or unverifiable sources retain raw histories and set prior-depth link coverage to `UNKNOWN`.
6. A known missing source may be recorded as `UNKNOWN`. If the fact or receipt has committed and publication outcome is uncertain, use the existing 36I failure latch and freeze further Career admission.
7. This decision does not authorize summary/eviction, capacity claims, Career storage, restore, or publish. Legacy/Sandbox and public fact-frame behavior remain unchanged.

### Alternatives and Trade-offs

- Reconstructing identities from tick, sample values, or later high-water is rejected because values can repeat and source rows can advance within one tick.
- Giving every sample a unique source sequence is rejected; one 36J.2 source can legitimately support multiple retained samples.
- Dropping unknown sample values or silently evicting them to limit memory is rejected; raw history remains available for later reconciliation.

### Migration, Compatibility, and Rollback

This changes only trusted Career in-memory owner/snapshot revisions and the private 36K candidate. It changes no public fact-frame fields, save format, storage entry point, schema, gameplay, or UI. Rollback stops receipt capture for new trusted Career roots after active roots end and keeps existing 36I/36J.2 raw histories; it never discards source facts.

### Hard Gates, Residual Risk, and Reopen Triggers

The Phase may complete only when every captured prior-depth sample remains paired with its original source identity/status through provider mutation and snapshotting, receipts are bound to the same fact/pass reservation, and 36K checks each receipt against the exact source row. If pairing or receipt confirmation is uncertain, retain the raw data, mark link coverage `UNKNOWN`, and use the existing failure latch after an uncertain committed outcome. Reopen this decision if the provider bound, snapshot contract, or 36J.2 record semantics change.

## Addendum: E3B.36K.5 PlayerResearch public transition source reconciliation

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes only a private same-cut join from existing Career PlayerResearch public-evidence attachments to the same trusted Career's E3B.36E transition archive. It does not authorize trade-evidence linkage, quote/depth-consumption claims, cross-generation identity, or overall continuation completeness.

### Context and Current-State Evidence

- E3B.36K.2 captures PlayerResearch and the current public-intelligence owner in one trusted root/model admission; E3B.36K.3 establishes the trusted-factory tick-zero baseline.
- `PlayerResearchEvidenceSnapshot` contains generation/sequence and its public projection, but not a durable Career producer key.
- The only current public-evidence writers in `GameSessionRuntime` are bounded-source attach and confirmed-archive attach. Both resolve a `PlayerPublicTransitionRecord` from the same current journal and call the same `PlayerResearchNotebook.snapshotSource` method.
- The Career journal publishes the same transition record to its confirmed archive and bounded source history. The detached archive snapshot retains a contiguous sequence prefix and matching high-water.
- E3B.36F did not authorize source-history reconciliation; this addendum is required before implementation.

### Constraints and Decision

1. Reconcile attachments only inside the private 36K same-cut candidate for a trusted fresh Career. The notebook, journal, root, and generation must remain the same from trusted installation through capture; no restore/rebind or owner alias is admitted.
2. The public-evidence writer crosswalk must remain closed to the two audited writers. Both resolve the current root's same journal source and use the same canonical projection. Under this invariant, attach route is not a source distinction and no attach-time receipt is required.
3. For each attachment, interpret `(same-session generation, sourceSequence)` only within the proven same-generation candidate. The source identity for the candidate link is the archive's `(CareerId, CAREER_ROOT_PUBLIC_INTELLIGENCE, PRIMARY, sequence)`; do not upgrade the persisted attachment fields into a cross-generation stable key.
4. Require the 36E archive to be a confirmed complete prefix, and resolve the attachment sequence uniquely to a record with matching Career, producer, instance, generation, and sequence.
5. Use the existing canonical `snapshotSource(record, approvedSymbol)` method and compare the complete resulting projection to the attached snapshot, including symbol, layer, public type, transition kind, observed tick, direction, strength, bounded summary, and `summaryComplete`. Do not compare only generation, sequence, tick, or similar values.
6. Any failed lineage/writer/prefix/uniqueness/projection check preserves the raw attachment and marks its private candidate link `UNKNOWN`. Different hypotheses may reference the same unique archive record.
7. Zero public attachments are represented as `NO_REFERENCES` (or an explicit zero count), never as proof of source completeness. Do not classify trade attachments or infer quote/depth use.
8. The exact link proves only that this same-session public transition matches the attached public projection. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; `CareerStorageCapability` remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Joining by tick, time, summary resemblance, or partial source fields is rejected because it does not prove the canonical source record.
- Forcing all bounded-source attachments to `UNKNOWN` is rejected while both audited writers resolve the same journal records and use the same projection; route-independent exact linkage is supported by the closed writer invariant.
- Adding a permanent attachment receipt would support stronger cross-generation identity but would change writer/owner contracts and is out of scope unless this invariant is reopened.

### Migration, Compatibility, and Rollback

This is an internal candidate-only classification. Do not change attachment DTOs, notebook APIs, bounded-source retention meaning, public query behavior, Legacy/Sandbox, save format, or storage entry points. Rollback removes the private join/classification and leaves existing evidence/archive untouched with link coverage `UNKNOWN`.

### Reopen and Stop Conditions

Stop exact classification and reopen architecture if a new writer appears, the notebook or journal can be replaced/rebound, source sequence can be reused, archive/source dual-write or prefix semantics change, the canonical projection changes, or same-cut authority is missing. If cross-generation rebind becomes a requirement, design an attach-time stable receipt in a separate ADR and Phase.

## Addendum: E3B.36K.6 E4.11 committed-trade evidence source receipt

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes a narrow source receipt for newly attached E4.11 committed-trade evidence in trusted fresh Career sessions, plus its private same-cut reconciliation against E3B.36A. It does not authorize generic/Legacy/Sandbox trade evidence linkage, all-owner completeness, persistence, restore, or UI.

### Context and Current-State Evidence

- E4.11 resolves a trusted Career history-page row by E3B.36A producer sequence, verifies its transaction ID is unique in the complete current owner, then attaches a `PlayerResearchTradeEvidenceSnapshot` containing generation and transaction ID but not producer sequence.
- `transactionId` can be reused later. Current uniqueness at attach time cannot identify which committed-trade owner entry an older attachment represents after reuse.
- E3B.36K.2 captures the PlayerResearch and E3B.36A committed-trade owners in the same trusted root/model cut. E3B.36K.5 reconciles public transition attachments but explicitly excludes trade evidence.
- Each `Hypothesis` stores trade evidence in one `List<TradeEvidence>`. `TradeEvidence` is an immutable record; remove deletes the matching record and hypothesis deletion removes the entire hypothesis.
- The E4.11 route holds root/model lifecycle admission from source capture through mutation. Its 36A book/engine locks are released in `finally` before the shared research mutation lease is acquired. Before the single list insertion, the route can build and validate both evidence and receipt. After insertion, the current path performs only scalar tick/revision assignments; do not add a second publication or callback.

### Constraints and Decision

1. Only the trusted Career E4.11 row-identity route may issue a new receipt. The source authority is the verified E3B.36A owner entry, never caller-supplied identity or projection. Generic trade attachment, old attachments, and non-Career modes receive no receipt and remain `UNKNOWN` in 36K.
2. The exact receipt identity is `(CareerId, PLAYER_COMMITTED_TRADE, PLAYER_PRIMARY, producerSequence)`. Store current generation as provenance for same-cut validation, not as part of a cross-generation stable identity. Rebinding across restore/generation remains out of scope.
3. Store the immutable receipt inside the same immutable `TradeEvidence` item as the attached snapshot. Attach by one `List<TradeEvidence>` insertion; validate and allocate the full record before insertion. Do not use a sidecar map/list or a second owner write. Existing generation+transactionId deduplication/removal semantics remain unchanged.
4. Capture the receipt together with the evidence in the trusted `CareerPlayerResearchOwnerSnapshot.TradeEvidenceState`, bump that owner snapshot revision, and do not add receipt fields to `PlayerResearchTradeEvidenceSnapshot`, `PlayerResearchTradeEvidenceView`, workspace/query DTOs, or public gameplay surfaces.
5. In the private 36K same-cut candidate, reconcile only receipts created by E4.11. Require trusted Career/root lineage, matching same-cut Career and generation, a complete confirmed E3B.36A prefix, one unique producer sequence, exact producer identity, and equality with the canonical trade projection: stripped symbol, side, price, quantity, simulation tick, transaction ID, and counterparty fixed to `UNKNOWN`.
6. Receipt absent, old/generic attachment, missing/duplicate/foreign sequence, owner/prefix mismatch, or projection mismatch preserves the original evidence and classifies the private link `UNKNOWN`. Zero trade evidence reports `NO_REFERENCES`, never completeness. Multiple hypotheses may refer to one owner entry when existing notebook semantics allow it.
7. Preserve the current root → model lock order. E3B.36A capture and its locks complete before the research mutation lease. Complete all validation/allocation before insertion; after insertion allow only the existing non-allocating scalar tick/revision updates. If a second owner, sidecar, callback, post-insert allocation, or other fallible publication is proposed, stop and reopen architecture for a research-specific failure authority. The tick-only 36I failure permit is not reusable here.
8. This proves only same-session identity between a newly attached trade evidence item and one committed-trade record. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`, and `CareerStorageCapability` remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Joining old attachments by transaction ID, tick, price, or quantity is rejected because reused IDs and matching projections cannot prove historical source identity.
- Storing the receipt in the public evidence snapshot or a separate mutable owner is rejected because it would expose implementation identity or permit attachment/receipt orphaning.
- Adding a general mutation failure latch is not required for this slice: the evidence and receipt are one immutable list element, allocation/gates precede insertion, and no new fallible operation follows insertion. This does not claim recovery from VM termination, asynchronous thread stop, or storage/process failure.

### Compatibility, Migration, and Rollback

Only newly attached E4.11 evidence in trusted fresh Career receives a receipt. Existing and generic trade evidence remains readable and removable with unchanged transactionId keys and is classified `UNKNOWN`. Workspace views, public queries, bounded recent-trade behavior, Legacy/Sandbox, save format, and Career capability remain unchanged. Rollback removes only the E4.11 receipt issuance, owner snapshot field, and private 36K link; preserve every existing evidence item and existing dedup/remove behavior.

### Reopen and Stop Conditions

Stop if writer crosswalk expands, root/model admission or lock order changes, receipt and evidence cannot be inserted/copied/deleted as one immutable entry, any validation/allocation/callback can fail after insertion, owner revision cannot distinguish receipt-bearing snapshots, or cross-generation restore/rebind becomes required. Reopen before changing transactionId deduplication/removal, exposing receipt identity publicly, adding another writer/owner, or enabling storage.

### Minimum Verification Boundary

Use production compile and independent narrow source review only; do not add or run tests. Review the E4.11 source→permit→single-entry mutation route, same-entry removal/copy semantics, exact E3B.36A sequence crosswalk, canonical projection comparison, old/generic `UNKNOWN` handling, and unchanged storage denial. Runtime failure injection, dynamic lock interleavings, restore/rebind, and process durability remain unverified.

## Addendum: E3B.36K.7 Career player E0-8 accumulator reconciliation from 36I POST_PASS inputs

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes one private detached replay to check the same-cut trusted Career player's raw E0-8 accumulator against its exact recorded 36I POST_PASS consumer-input prefix. It does not authorize transition-archive reconstruction, live-state replacement, quote/depth provenance claims, all-owner completeness, persistence, restore, or UI.

### Context and Current-State Evidence

- E3B.35 installs the player's E0-8 inference runtime eagerly for a trusted fresh Career. `GameSessionRuntime` has two live `acceptFrame` call sites; the normal trusted Career path records the player POST_PASS input before accepting a non-null frame and confirms the 36I pass only after acceptance.
- The 36I history snapshot stores the immutable POST_PASS frame/status and producer sequence, and its capture validates confirmed contiguous prefixes with no pending/in-doubt pass.
- E3B.36K.2 captures the 36I input owner and E3B.35 player raw owner under the same trusted root/model admission. E3B.36K.3 supplies the trusted tick-zero install baseline.
- `CareerNamedActorInferenceAccumulator.accept` is deterministic from its current state, the input frame, and fixed policy. It uses no clock, random source, I/O, or external callback. Its exact raw owner copy includes configuration, ordered point entries, ordered observation watermarks, source/support/rising ticks, availability, and the complete latest evaluation.
- E3B.35 rejects replay from the incomplete public transition archive. This decision does not use that archive: the 36I POST_PASS stream is the exact consumer input recorded before the single audited live writer applies it.

### Constraints and Decision

1. Reconcile only inside the private 36K candidate and only for the same fresh trusted Career root/runtime/generation/journal/capture identity. Require the trusted install baseline at tick zero and the full confirmed contiguous POST_PASS producer prefix with no pending, in-doubt, frozen, or failed history state.
2. Before adopting this link, preserve the audited writer closure: the trusted Career player accumulator is initialized empty before the scheduler starts and is mutated only by the recorded post-pass input path. A newly discovered writer or alias invalidates positive classification.
3. After both owners have been detached at the same cut, create a new temporary accumulator with the captured generation and configuration. Replay immutable POST_PASS values in original producer-sequence order. Do not sort or deduplicate by tick.
4. A `NO_INPUT` entry with no frame skips `accept`, matching the live path's null behavior. Every recorded non-null frame, including `UNAVAILABLE` and `INCOMPLETE`, is passed unchanged to the existing `accept` implementation so its clearing and watermark semantics are preserved.
5. Compare every raw accumulator field and collection order against the same-cut player owner: generation/configuration, point keys and values, observation watermarks, source/support/rising ticks, availability, and all latest-evaluation fields and list order. A zero-entry stream must be compared against the genuine initial state of a new accumulator; an empty prefix is never automatically a match.
6. Positive link status means only `PLAYER_POST_PASS_REPLAY_MATCH`: this player's current raw state equals replay of its confirmed recorded POST_PASS inputs. It does not claim that other 36I streams were consumed, that the E0-8 player consumed quote/depth directly, or that all other owners are complete.
7. Any failed lineage, baseline, prefix, writer, configuration, replay, or raw-comparison check preserves both detached raw owners and classifies this link as `UNKNOWN`. Do not repair or replace the live accumulator, and do not substitute transition archive rows, PRE_TICK inputs, or a public candidate view.
8. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; `CareerStorageCapability` remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Replaying the public transition archive or PRE_TICK inputs is rejected because neither is the exact POST_PASS consumer stream.
- Comparing only the public candidate view is rejected because it omits raw watermarks, ordered points, configuration, and other continuation fields.
- Rebuilding or correcting the live accumulator from replay is rejected; this is diagnostic source reconciliation only.
- Skipping reconciliation and treating the captured owner alone as exact would leave the source-to-consumer relationship unproven.

### Compatibility, Migration, and Rollback

This adds only a pure detached replay and private candidate link classification. It does not change the live accumulator writer, E0-8 policy, input streams, owner DTO/revisions, player/NPC decisions, public DTOs, persistence format, storage entry points, or UI. Rollback removes the private replay/classification and leaves the actual raw owners and 36I inputs untouched with this link `UNKNOWN`.

### Hard Gates, Residual Risk, and Reopen Triggers

If the tick-zero baseline, trusted complete prefix, single writer, captured configuration, or full raw-state comparison cannot be proven, remain `UNKNOWN`. Keep live semantics unchanged. Replay is O(prefix length) and allocates temporary state; move it outside live root/model admission after detached capture if possible, without weakening same-cut identity. Reopen if the accumulator algorithm/state fields, policy, writer closure, history retention/prefix contract, bootstrap, lock order, or restore/rebind semantics change. Dynamic lock interleavings, long-run cost/capacity, other actors' provenance, and Career durability are not proven by this decision.

### Minimum Verification Boundary

Run production compile and obtain an independent narrow Terra Max source review only. Do not add or run tests, launch UI, or enable storage. Review the trusted writer closure, tick-zero baseline and confirmed prefix, original sequence replay, `NO_INPUT` behavior, unavailable/incomplete handling, genuine empty-state comparison, all raw fields/order, and unknown-on-mismatch behavior.

## Addendum: E3B.36K.8 L1 fact-input replay reconciliation

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes one private detached replay of the confirmed 36I public-market-fact input prefix against the same-cut trusted Career L1 owner. It does not authorize replay of journal transitions/archive, other consumers, source completeness upstream of the recorded frames, all-owner completeness, persistence, restore, or UI.

### Context and Current-State Evidence

- The trusted Career root installs the public-intelligence journal and 36I input-history owner at the fresh tick-zero baseline before the scheduler starts.
- The live journal processes each immutable public-market fact frame in the order `evaluate → apply → view`; `view` performs expiry/removal work and is part of the state transition.
- 36I records the exact immutable frame delivered to L1 and confirms the pass only after downstream consumers complete. Its detached snapshot captures a contiguous confirmed prefix and the public-intelligence owner in the same root/model admission.
- `PublicMarketSignalEngine` is deterministic and performs no clock, random, I/O, or external reads. `BoundedMarketSignalState` exposes an immutable copy of its current map, ordered bounded transitions, and counters.
- The journal's `l1TransitionCounts` and `seenL1Types` are maintained by a separate transition producer/archive dual-write. Reconstructing them would require replaying transition-kind and archive-commit semantics and would exceed this raw L1 consumer reconciliation.

### Constraints and Decision

1. Reconcile only inside the private 36K candidate for the same fresh trusted Career root/runtime/generation/journal/capture identity. Require tick-zero install baseline and the complete confirmed contiguous 36I public-market-fact prefix with no pending or in-doubt input history.
2. After the detached owners have been captured and root/model admission locks are released, create a new `PublicMarketSignalEngine` and `BoundedMarketSignalState`. Replay every original immutable frame in producer-sequence order without tick deduplication or market requery.
3. For every input, call the existing `evaluate(frame)`, `apply(evaluation)`, and `view(consumerTick, symbol, insufficientSignals, deferredSignals)` in order. `view` expiry/removal effects must be included.
4. Compare the full L1 raw state: current map and values, ordered transition list, coalesced observation count, and expired-signal count. Compare journal `currentMarketView`, `lastL1Current`, L1 evaluation count, and last produced simulation tick. Production-pass count and the 36I prefix count are lineage/pass consistency gates only.
5. A zero-input prefix must compare the new state's genuine empty raw state and initial empty view against the same-cut tick-zero journal state; it cannot be an automatic match.
6. Explicitly exclude journal `l1TransitionCounts` and `seenL1Types`: these are owned by `appendL1Transitions` and its archive publication path, not by `BoundedMarketSignalState`. Their reconciliation requires a separate architecture decision.
7. Any failed lineage, baseline, prefix, input, replay, or comparison check retains all raw snapshots and classifies only this L1 link as `UNKNOWN`. Never repair/replace live state or infer upstream price/trade/candle/depth source completeness from a replay match.
8. A positive result means only that the captured L1 raw state and listed final outputs match replay of the same 36I fact prefix. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Replaying transition archive rows or deriving `l1TransitionCounts`/`seenL1Types` is rejected because that duplicates the separate transition producer and cannot establish its archive dual-write.
- Replaying a different 36I consumer stream is rejected because those are not the exact L1 inputs.
- Replacing the live owner with replay output is rejected; this is source reconciliation only.
- Skipping replay and accepting the captured owner alone would leave its recorded-input relationship unchecked.

### Compatibility, Migration, and Rollback

This adds a private detached replay and private link classification only. It changes no live writer, input DTO, public API, gameplay rule, owner storage format, persistence entry point, or UI. Rollback removes only the replay/classification and returns this link to `UNKNOWN`; it preserves all source and owner snapshots.

### Hard Gates, Residual Risk, and Reopen Triggers

If the trusted tick-zero baseline, confirmed contiguous prefix, same-cut owner identity, exact recorded frames, or full raw/output comparison cannot be established, remain `UNKNOWN`. Replay is O(prefix length) and allocates temporary state; long-run cost and capacity/save-budget fit remain unmeasured. The existing eight-owner capture may reject before this L1 classification when its separate archive-completeness gate fails; K8 does not weaken that gate. Reopen if the L1 evaluator, state/view side effects, writer order, input retention/prefix contract, capture identity, lock boundary, or restore/rebind semantics change. This decision does not close upstream source completeness, other consumer/archive reconciliation, all-owner completeness, or Career durability.

### Minimum Verification Boundary

Run production compile and obtain an independent narrow Terra Max source review only; do not add or run tests, launch UI, or enable storage. Review the same-cut trusted capture, complete prefix, replay after lock release, original producer order, `evaluate → apply → view`, genuine zero-input state, full raw/final output comparisons, and `UNKNOWN` on uncertainty. Confirm that transition counts/archive semantics remain outside scope.

## Addendum: E3B.36K.9 L2 activity replay from confirmed public-market facts

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes one private detached replay of the exact trusted Career 36I public-market-fact prefix through the audited L1-to-L2 writer path and a same-cut L2 owner comparison. It does not authorize archive-transition replay, upstream fact-source completeness, all-owner completeness, persistence, restore, or UI.

### Context and Current-State Evidence

- E3B.36I records the immutable fact frame consumed by the trusted public-intelligence journal and captures the confirmed prefix and L1/L2 owner snapshots in one same-cut root/model admission.
- The journal's single live producer processes each frame through L1 `evaluate → apply → view`; it then runs L1 transition append and feeds the same immutable L1 view to L2 `evaluate → apply → view`.
- L1 transition append does not mutate the already-created immutable L1 view consumed by L2. The L2 engine is deterministic and reads only that L1 view; the L2 state is a private journal owner with no other live writer.
- `BoundedParticipantActivityState.view` performs expiry work and must be called after every detached `apply`. Its Career owner copy includes all current values, ordered candidate windows, per-type and total counters, ordered transitions, and last-applied tick.
- E3B.36K.8 classifies whether the same-cut L1 raw owner and specified final outputs match the confirmed fact prefix. A final L1 state match alone does not prove each intermediate view; K9 must reconstruct each one from the original fact prefix.

### Constraints and Decision

1. Reconcile only inside the private 36K candidate after root/model capture admission releases. Require the same trusted Career root/generation/journal/capture identity, tick-zero baseline, complete confirmed contiguous 36I fact prefix, and `L1_FACT_INPUT_REPLAY_MATCH` from K8. Any failed prerequisite yields L2 `UNKNOWN`.
2. Create fresh detached L1 engine/state and L2 activity engine/state. Replay every original fact in producer sequence. For each frame, run L1 `evaluate → apply → view`; feed that exact newly reconstructed view into L2 `evaluate → apply → view`. Do not use only K8's final L1 view, sort/deduplicate facts, or requery market state. Do not run `appendL1Transitions` in replay: its archive producer side effect is out of scope and does not mutate the immutable L1 view consumed by L2.
3. Compare the full L2 raw owner state: `current`, every `candidateWindows` key and ordered observation list, candidate/activation/expiry/coalesced/conflict per-type maps, ordered transitions, `lastAppliedTick`, and all five aggregate counters.
4. Compare journal `currentActivityView`, `lastL2Current`, L2 evaluation count, and last produced simulation tick. Production-pass count and the 36I prefix count are consistency gates only.
5. A zero-input prefix must compare a fresh L2 state with genuine `lastAppliedTick = -1`, the tick-zero empty activity view, and empty last-current map; it is never an automatic match.
6. Exclude `l2TransitionCounts`, `seenL2Types`, journal/archive transitions and archive dual-write. Those belong to a distinct transition producer and need a separate decision. Do not claim upstream facts are complete or correct.
7. Any source, replay, output, or raw-state uncertainty/mismatch retains both snapshots and classifies only this L2 link as `UNKNOWN`; never repair or replace live state.
8. A positive result means only that the same-cut L2 raw state and listed final outputs match replay through the audited L1/L2 writer sequence. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Feeding only the final K8 view to L2 is rejected because L2 state depends on every tick and its candidate windows, expiry, and counters.
- Replaying archive transitions or deriving `l2TransitionCounts`/`seenL2Types` is rejected because that duplicates archive dual-write behavior.
- Replacing the live state with replay output is rejected; this remains diagnostic source reconciliation only.

### Compatibility, Migration, and Rollback

No migration is required. This changes only a private detached replay and private classification; live journal writers, DTOs, gameplay, save format, public APIs, storage entry points, and UI remain unchanged. Rollback removes the replay/classification and returns the L2 link to `UNKNOWN`, preserving the raw owners and 36I inputs.

### Hard Gates, Residual Risk, and Reopen Triggers

If the trusted baseline, complete prefix, K8 L1 match, audited L1/L2 single-writer path, or complete L2 raw/output comparison cannot be established, remain `UNKNOWN`. Extra time/allocation is O(prefix length); capacity, 30-day performance, runtime interleavings, and cross-version algorithm compatibility remain unmeasured. The prior K8 archive-completeness gate may reject the candidate before this classification; K9 does not weaken that gate. Reopen if either engine/state/view, writer order, input prefix, capture identity, lock boundary, or restore/rebind semantics changes.

### Minimum Verification Boundary

Run production compile and independent narrow Terra Max source review only. Do not add or run tests, launch UI, or enable storage. Review K8 prerequisite, same-cut fact prefix, lock-free replay, per-fact L1 view reconstruction, L2 evaluate/apply/view, full raw L2 state/order/counters, zero-input initial state, exact output comparisons, and fail-closed mismatch behavior.

## Addendum: E3B.36K.10 Kevin E0-8 PRE_TICK input replay reconciliation

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes one private detached replay of the trusted Career's confirmed 36I MODEL PRE_TICK stream against Kevin's same-cut E0-8 misread owner. It does not prove journal-to-frame upstream completeness, Kevin Goal/order outcomes, other consumers, all-owner continuation, persistence, restore, or UI.

### Context and Current-State Evidence

- Trusted Career model construction initializes the fixed 15-retail roster and Kevin coordinator before the root exposes the session. Career getters do not expose these live aliases; the relevant owner capture rejects a changed or closed binding.
- The normal trusted tick path records the exact MODEL PRE_TICK input before the model tick. During each successful tick, the single Kevin misread writer runs before the Kevin decision: if the frame is non-null it lazily creates the misread runtime and calls `observeBeforeDecision(frame, timeStep)`.
- 36I records the exact frame or `NO_INPUT` for every pass and confirms only after the model tick and downstream consumers complete. A non-null frame must have `sourceTick <= consumerTick - 1`.
- The misread runtime delegates to `CareerNamedActorInferenceAccumulator.accept`. Its raw owner includes fixed Kevin configuration, ordered evidence points and observation watermarks, source/support/rising ticks, availability, and the full latest evaluation. `UNAVAILABLE` and `INCOMPLETE` frames are meaningful inputs that clear/update state according to existing behavior.
- The owner snapshot preserves actual lazy initialization. With no non-null PRE_TICK frames, the model field remains `NOT_YET_INITIALIZED`; creating an empty runtime would change the raw state.

### Constraints and Decision

1. Reconcile only inside the private 36K candidate after root/model admission releases. Require K8 `L1_FACT_INPUT_REPLAY_MATCH`, K9 `L2_FACT_INPUT_REPLAY_MATCH`, trusted tick-zero baseline, the complete confirmed contiguous MODEL PRE_TICK prefix, and exact same-cut Career/generation/journal/symbol stamps.
2. Validate the detached Kevin owner revision, stable instance, actor identity `actor.kevin`, participant identity `RETAIL_INVESTOR:4`, trusted origin, and every capture stamp before replay.
3. Process input records in producer sequence. A null `NO_INPUT` frame skips runtime creation and `observeBeforeDecision`. Every non-null frame, including `UNAVAILABLE` and `INCOMPLETE`, is passed unchanged to a fresh detached replay using its recorded `consumerTick`; require `sourceTick < consumerTick`.
4. Compare actual initialization state. If the prefix contains no non-null frame, require the exact `NOT_YET_INITIALIZED` snapshot with null initialized state. Otherwise require `INITIALIZED` and compare `eligibleDecisionTick`, `breakoutChaseMisread`, and every accumulator raw field/order against a fresh replay using the fixed Kevin threshold, minimum distinct-tick policy, and zero minimum activity types.
5. Any source, lineage, prefix, identity, lazy-init, replay, or raw comparison uncertainty/mismatch preserves both snapshots and classifies only this PRE_TICK-to-Kevin link as `UNKNOWN`.
6. A static comparison helper may be public only if it accepts detached expected owner state and immutable recorded frames/ticks, constructs its own accumulator, and returns a boolean. It must never accept a live runtime/accumulator, expose a live raw getter, or forge/reuse a capture permit.
7. A positive result means only that Kevin's captured E0-8 misread raw state matches replay of his confirmed recorded PRE_TICK inputs under the audited fixed writer. It does not prove the frame's upstream completeness or other runtime decisions. Overall continuation stays `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Adding a per-tick consumption receipt would modify the live writer. Existing trusted bootstrap, fixed roster/coordinator lifetime, recorded PRE_TICK input, and single writer permit the narrower detached replay without changing gameplay.
- Treating all-null input as an empty initialized accumulator is rejected because the model's actual field remains lazily null.
- Replaying only confirmed frames is rejected because unavailable/incomplete frames clear evidence and affect watermarks/latest evaluation.
- Repairing live state or inferring Kevin's Goal/order result is out of scope.

### Compatibility, Migration, and Rollback

This adds only a detached helper and private candidate classification. It does not change the live Kevin writer, accumulator policy, PRE_TICK history, public APIs, DTOs, gameplay, storage, restore, or UI. Rollback removes the replay helper/classification and returns this link to `UNKNOWN`; raw owners and 36I inputs remain untouched.

### Hard Gates, Residual Risk, and Reopen Triggers

If the fixed trusted roster/coordinator, single writer, tick-zero baseline, confirmed prefix, actual lazy initialization state, or complete raw comparison cannot be proven, remain `UNKNOWN`. Replay is O(prefix length) and allocates temporary state; runtime lock interleavings, long-run cost/capacity, cross-version algorithm compatibility, and Career durability remain unverified. Reopen if roster/coordinator lifetime, frame delivery, writer, policy/configuration, accumulator fields, capture binding, or restore/rebind semantics change.

### Minimum Verification Boundary

Run production compile and independent narrow Terra Max source review only. Do not add or run tests, launch UI, or enable storage. Review trusted roster/writer evidence, exact 36I prefix, producer-order/null/unavailable handling, recorded consumer ticks, genuine lazy-null comparison, complete accumulator/runtime raw state, lock-free replay, and `UNKNOWN` on uncertainty.

### Implementation Record

E3B.36K.10 is `DONE_WITH_RESIDUAL_RISK`: the private candidate gates on K8/K9 exact results and compares Kevin's same-cut raw owner with replay of the confirmed MODEL PRE_TICK prefix, preserving true lazy-null behavior and all raw collection order. Production compile passed; independent narrow Terra Max review returned `PASS_WITH_RESIDUAL`, no unresolved P0–P3. No tests were added or run. Upstream frame completeness, replay cost/capacity, runtime interleavings, the existing archive-completeness gate, all-owner continuation, and Career persistence remain unresolved.

## Addendum: E3B.36K.11 MODEL PRE_TICK source reconciliation

### Status

`ADOPTED_WITH_GATES` (2026-11-23). This authorizes only a private, detached source reconciliation for the trusted Career MODEL PRE_TICK inference frame already recorded by 36I. It does not change player/NPC decisions, public contracts, storage, restore, or UI.

### Context and Current-State Evidence

- K10 proves only that Kevin's captured E0-8 raw state matches replay of the recorded PRE_TICK frames; it does not prove how a frame was produced from prior public intelligence.
- `GameSessionRuntime.buildCareerInferenceFrame` reads the prior tick's public L1 market view and L2 activity view, then applies status/attribution/freshness/time guards and maps ordered activity fields plus the rising-price flag. The PRE_TICK frame is created before the current model tick and its public-intelligence pass.
- Frame availability also depends on the same journal's committed-source state, its confirmed archive/pass metadata, and prior pass outcome. A prior clean `PREVENTED` pass can make the frame unavailable; a complete archive with no committed transition source also yields unavailable.
- K8/K9 can reconstruct per-tick L1/L2 views from the trusted 36I public fact prefix, while the same cut carries the complete 36E public transition archive and 36I pass/completion/prevention prefix.

### Constraints and Decision

1. A private 36K.11 classification may run only after exact K8 and K9 results, trusted tick-zero bootstrap, same trusted Career/journal identity, complete 36I public-fact and MODEL PRE_TICK prefixes, and a complete same-cut 36E archive/pass cut.
2. Replay the L1 `evaluate → apply → view` and L2 `evaluate → apply → view` sequence from original 36I fact inputs. Rebuild each recorded PRE_TICK frame from the preceding consumer tick (`sourceTick == consumerTick - 1`) using the same view-to-frame mapping and the pass/archive state that existed before that PRE_TICK pass.
3. Derive frame availability only from the complete source/archive prefix. If the archive proves there was no committed transition source at the relevant tick, expect `UNAVAILABLE`; if a trusted `PREVENTED` pass lies between the last completed public-intelligence pass and this PRE_TICK, expect `UNAVAILABLE`. Otherwise apply the existing mapping guards and compare the full frame: generation, source tick, symbol, status, ordered activities and all their values, and `risingPriceTrend`.
4. Validate producer identity, sequence, pass stamps, tick alignment, transition sequence continuity, generation, and nondecreasing `observedTick` bounded by the complete fact prefix. A missing/null `NO_INPUT`, unresolved source state, archive/pass gap, exception, or content mismatch stays `UNKNOWN`; never interpret absent/unverified transitions as a zero-transition history.
5. Run only after root/model admission locks release. Do not consult live journal/model state during replay or mutate the live frame writer. If a pure mapping helper is extracted, preserve its exact behavior and exception boundary.
6. A positive result proves only the recorded 36I fact-to-MODEL PRE_TICK frame relationship for this same cut. It does not prove all fact inputs' upstream source provenance, general archive transition semantics, other consumers, or all-owner continuation. Aggregate remains `UNKNOWN_UNPROVEN / INCOMPLETE`; Career storage remains `UNSUPPORTED`.

### Alternatives and Trade-offs

- Comparing only the previous L2 view is insufficient because `risingPriceTrend` depends on L1 and availability depends on archive/pass state.
- Treating K9's final L2 state or a prior POST_PASS frame as every historical PRE_TICK source loses intermediate state and cannot represent intervening `PREVENTED` passes.
- Adding a new live per-tick receipt would expand the producer/writer contract; the first implementation should use the already recorded detached inputs and complete archive.
- Replaying L1/L2 and scanning the archive adds O(prefix + archive) time and temporary allocation per candidate, without dynamic timing proof.

### Compatibility, Migration, Rollback, and Reopen Triggers

K11 adds only private candidate classification and detached comparison helpers. It does not change live producer behavior, 36I history, public DTOs, save format, gameplay, or non-Career modes. Rollback removes only K11 replay/classification and leaves the PRE_TICK source link `UNKNOWN`. Reopen if journal single-writer ownership, frame mapping, PRE/POST ordering, archive initialization/commit behavior, pass-stamp continuity, version compatibility, or capture lock boundaries change.

### Minimum Verification Boundary

Run production compile and independent narrow Terra Max source review only; do not add or run tests, launch UI, or enable storage. Review exact pass-to-tick alignment, complete archive ordering and observed ticks, zero-transition and prevented-pass handling, all frame fields/order, replay after admission-lock release, and mismatch-to-`UNKNOWN` behavior.

### Implementation Record

E3B.36K.11 is `DONE_WITH_RESIDUAL_RISK`: the private candidate now replays every same-cut 36I public fact through L1/L2 and reconstructs each recorded PRE_TICK frame from its exact prior-tick views plus complete archive/pass evidence. It compares the full immutable frame and keeps any missing `NO_INPUT`, source uncertainty, archive/pass gap, exception, or mismatch at `UNKNOWN`. A pure view-to-frame mapper is shared with the live path without changing its journal-read or exception boundary. Archive and prevented-pass checks use monotonic cursors, keeping replay and those scans O(prefix + archive). Production compile passed; independent narrow Terra Max review and re-review returned `PASS`, no unresolved P0–P3. No tests were added or run. Upstream 36I fact provenance, runtime interleavings, cross-version compatibility, other consumers, all-owner continuation, and Career durability remain open.

## Addendum: E3B.36J.3B.3 Career Kevin prepare quote/depth provenance

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This authorizes one exact source chain for the trusted Career shared retail quote frame delivered to Kevin's `prepare` call. It does not establish provenance for other Kevin consumers, other actors, PlayerResearch, all-owner continuation, storage, restore, or UI.

### Context and Current-State Evidence

- `StockMarketModel.createBotMarketFrame` reads the first five buy/sell orders using separate `OrderBook.getTop*Orders(5)` calls, then derives best prices and sums each order's remaining volume with Java `int` stream semantics. `createInstitutionalMarketSnapshot` separately consumes the first order's quantity.
- `OrderBook.snapshotOrders` acquires and releases the engine lock for each getter. A later 36J.2 source sequence cannot establish that these independent reads used one cut.
- 36J.2 records the first five price levels and their aggregate quantity. Multiple orders at one price level mean those aggregates cannot recover the first-five-order quantities.
- The trusted root already retains `CareerPublicIntelligenceTickInputFailurePermit` until a tick's 36I pass completes. The fixed-purpose 36I pass permit currently records only the fact, MODEL PRE_TICK, and PLAYER POST_PASS streams and is not passed to Kevin's call site.
- Retail decision exceptions are caught inside `StockMarketModel`; an uncertain delivery must therefore set the current trusted tick's fail-closed marker and escape through those catches to the root while its failure permit is still active.

### Constraints and Decision

1. Extend only trusted Career 36J.2 records with ordered first-five buy/sell order price and remaining-volume values, their derived best prices, and their Java `int` aggregate volumes. Capture these values and the 36J.2 owner sequence under one OrderBook engine-lock cut, including install baseline and every committed outer mutation. Preserve the existing five-price-level projection unchanged.
2. For a trusted Career shared retail frame, use the detached values from one exact 36J.2 current source. Verify that the existing `MarketSnapshot` best bid/ask and bid/ask volume fields equal the stored projection; do not add provenance fields to the shared `MarketSnapshot` contract. If the trusted source owner is missing, in doubt, or inconsistent, fail the current pass closed. Legacy, Sandbox, and non-Career frame construction keep existing getter behavior and make no exact provenance claim.
3. Extend the existing 36I pass with a separate, pass-aligned Kevin prepare delivery entry. The entry records whether the call was not reached or delivered, the exact source identity/sequence, and the four delivered quote/depth values. It is distinct from MODEL PRE_TICK and does not assert that Goal establishment, opportunity selection, other Kevin calls, or other actors consumed the same source.
4. Reserve the entry before the Kevin `prepare` call's first side effect. Permit only one preparation and one completion per pass. Confirm only after the call returns. If a source check, preparation, call, or completion may have left Kevin state changed while the receipt is incomplete, mark the active pass in doubt, set the trusted Career tick fail-closed marker, and propagate through the retail catches to the root's still-active tick-input failure permit. The root then marks the 36I owner in doubt and freezes Career admission. Do not continue to later actors or settlement after uncertainty.
5. In the detached 36K candidate, reconcile every delivered entry to the same-cut 36J.2 record using CareerId, generation, producer kind/instance, owner sequence, lifecycle stamp, and exact top-five values. Any missing entry, old revision, sequence mismatch, field mismatch, incomplete pass, or uncertainty remains `UNKNOWN`; retain all raw histories.
6. This chain proves only the selected Kevin `prepare` call's depth input. No timing similarity, equal values, latest high-water, or reused receipt may stand in for the exact same-cut source.

### Alternatives and Trade-offs

- Reconstructing first-five-order quantities from 36J.2 price-level totals is rejected because it is not invertible when a level has multiple orders.
- Recording only a post-call sequence/high-water or matching equal values is rejected because the getters are separate lock cuts and do not identify the consumed source.
- Modifying `MarketSnapshot` or globally replacing getters is rejected because that changes a shared Legacy/Sandbox contract. The trusted Career path gets a private source-bound projection; other modes remain unchanged.
- Reusing MODEL PRE_TICK for Kevin's market snapshot is rejected because it represents another consumer and occurs at a different point in the tick.

### Compatibility, Migration, and Rollback

No save format or schema migration is introduced. Increase only the in-memory 36J.2 and 36I owner revisions. Existing/older snapshots without the new top-five data or Kevin delivery entries remain `UNKNOWN`; do not infer missing values. Rollback disables the trusted Career receipt path for new sessions and preserves prior raw histories. A session whose delivery result became uncertain remains frozen and is not repaired or resumed.

### Hard Gates, Residual Risk, and Reopen Triggers

Stop before the Kevin call if same-lock source values cannot be produced with the current `int` sum behavior. Stop and mark the Phase `BLOCKED` if an uncertain delivery cannot be made to escape all retail catches into the still-active root failure permit before another actor side effect. Do not claim this slice resolves the other Kevin frame consumers, institutional first-order volume, other actor sources, PlayerResearch causality, 30-day capacity, all-owner continuation, or Career storage.

Reopen if OrderBook order priority/projection changes, 36J.2 mutation boundaries or record identity change, `MarketSnapshot` fields change, Kevin's `prepare` call gains/removes a quote/depth input, tick exception handling/root failure authority changes, or 36I pass capture semantics change.

### Minimum Verification Boundary

Run production compile and independent narrow Terra Max source review only. Do not add or run tests, launch UI, or enable storage. Review same-lock reads, exact `int` sum, trusted Career-only routing, pre-side-effect reservation, single-use delivery, propagation through both retail exception layers, and 36K same-cut matching. Dynamic lock interleavings, allocation failure injection, 30-day capacity, runtime crash/durability, and non-Career parity beyond unchanged call paths remain unverified.

## Addendum: E3B.36J.3B complete Career quote/depth consumer provenance

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This addendum completes Career consumer provenance beyond the Kevin `prepare` slice in E3B.36J.3B.3. It does not enable Career storage, restore, publish, or UI.

### Context and Current-State Evidence

- E3B.36J.2 revision 2 preserves only the first five price-level facts, while E3B.36J.3B.3 now preserves ordered first-five-order values and one Kevin `prepare` receipt. Those records do not establish other actor consumers or full-book reads.
- The trusted Career shared retail frame is consumed by retail Goal, opportunity, decision, and prepare paths. Institutional snapshots consume first-order price/volume. MarketBehavior and NoiseTrader read best-order data; MainForce reads ordered depth and price-conditioned available volume. The full book and price-conditioned projections cannot be reconstructed from the top-five rows.
- `OrderBook.getBuyOrders()` and `getSellOrders()` are detached reads performed under separate engine-lock acquisitions. Separate reads cannot be represented as one cut unless the call path proves no intervening writer.
- PlayerResearch L1 current/prior depth receipts and the confirmed-public-archive attachment link are already covered by E3B.36J.3B.1/.2 and E3B.36K.5. They do not automatically prove other research consumers or every upstream archive field.
- Lao Wang's extra public-depth observation is currently conditional: the trusted Career capture requires `BELIEF_OFF`. This decision does not enable that belief route.

### Constraints and Decision

1. Complete a trusted Career callsite/branch inventory for shared retail Goal/opportunity/decision/prepare consumers; institutional first-order consumers; MarketBehavior maker; NoiseTrader; MainForce full-list and price-conditioned-volume consumers; conditional Lao Wang depth; and research inputs. Prove disabled branches explicitly. Reuse the already adopted PlayerResearch receipts where their exact coverage applies.
2. Reuse E3B.36J.2 identity for projections fully represented by its same-cut data. Add a revisioned, private OrderBook query-source history for complete order lists, price-conditioned available quantities, and any other query projection not reconstructible from the first-five data. Capture the actual input and result under the same engine lock, preserving order, side, price, quantity, stable internal order/actor identity where required, and existing Java arithmetic semantics. Do not expose this source to public DTOs or player queries.
3. Record one receipt for each actual consumer invocation, bound to CareerId, generation, producer kind/instance/sequence, lifecycle stamp, root pass, consumer/call kind, and invocation ordinal. Preserve repeated calls and separate source cuts. A shared source may serve multiple calls only when the captured callsite and lock boundary prove that exact reuse.
4. Reserve each receipt before the first related consumer side effect; record delivery only after the consumer returns. A completed pass must reconcile expected and actual consumer calls. Any failed or uncertain post-side-effect delivery must mark the pass `IN_DOUBT`, stop later actors and settlement, and propagate through an active root failure authority. A route outside that authority remains blocked until an equivalent private authority is proven.
5. The private 36K candidate may mark a route `EXACT` only when same-cut source prefix, consumer/call/pass/ordinal, delivered projection, and full source input reconcile. Missing, duplicated, stale, out-of-order, mismatched, or uncertain evidence remains `UNKNOWN`, with all raw history retained.
6. Follow the adopted E0-6 and E3 retention rules: keep detailed referenced/decision-used evidence; summarize only rows positively proven redundant, unreferenced, and unused by actor decisions. Do not invent a per-owner cap. The whole-frame limits remain 128 MiB encoded and 256 MiB decoded; an over-limit frame is rejected without discarding prior valid data.
7. Do not change Strategy, matching, public information, player-visible APIs, `MarketSnapshot` fields, Legacy/Sandbox behavior, or the existing `BELIEF_OFF` policy.

### Alternatives and Trade-offs

- Recording only best prices, reusing the Kevin receipt, or matching values/ticks is rejected: it cannot identify full-depth input, call order, or distinct lock cuts.
- Inferring a full book from top-five rows is rejected. Persist only the exact query projection needed to reproduce/compare the real consumer input, linked to its same-lock source entry.
- Recording every full book state without reference to actual consumers is not required. Per-call projection capture is smaller, but adds owner allocations and lock-held work and must preserve the original call order and arithmetic.
- Broad replacement of shared getters or changes to public `MarketSnapshot` are rejected to preserve Legacy/Sandbox and public contract compatibility.

### Compatibility, Migration, and Rollback

Add only trusted Career private history/receipt revisions and detached candidate reconciliation. No public DTO, wire format, save schema, player query, matching rule, Legacy/Sandbox path, or Career belief policy changes. Older revisions stay `UNKNOWN`; do not infer missing receipts. Rollback disables new query-source capture for new Career roots and retains existing raw histories. Never clear an in-doubt latch or resume an uncertain session.

### Hard Gates, Residual Risk, and Reopen Triggers

Implementation must stop for any consumer route whose source projection, call frequency/order, same-lock boundary, or active failure authority cannot be proven. Overall continuation remains `UNKNOWN_UNPROVEN / INCOMPLETE` until the full source roster, all actual invocations, and explicitly disabled routes reconcile. This addendum closes only quote/depth consumer provenance; other owner gaps, capacity/performance evidence, and E3C storage/restore remain independent.

Reopen if the consumer roster or call order changes; OrderBook writers, locks, source projections, or Java arithmetic change; the failure authority, retention/summary rules, Career policy, or restore/rebind contract changes.

### Minimum Verification Boundary

Run production compile and independent narrow source review only. Do not add/run tests, start UI, or enable storage. Review the active caller/branch crosswalk, same-lock full-order projection, per-call identity and ordinal, pre-side-effect reservation, complete-pass receipt reconciliation, failure propagation, unknown/raw retention, and unchanged Legacy/Sandbox/public contracts. Dynamic lock interleavings and capacity/runtime failure injection remain unverified.

## Addendum: E3B.36J.3C.1 L1 fact quote source receipt

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This slice records the immutable `StockSnapshot` used to build each trusted Career L1 fact frame's name, current-price, and previous-price fields. It does not establish upstream quote/trade causality or complete L1 provenance.

### Context and Current-State Evidence

- `PublicMarketFactProvider.capture` obtains one `StockSnapshot`, maps `name`, `price`, and `previousPrice` into the L1 frame, and caches one frame per simulation tick. The existing 36I fact event records the frame and quote/depth receipts, but not the `StockSnapshot` used to create those three quote fields.
- `StockMarketModel.captureStockSnapshot` captures under the model lifecycle lock and the `Stock` monitor. The trusted Career journal runs inside the root/model lifecycle boundary, then acquires its journal/provider monitors and calls the provider. First acquisition is `root lifecycle → model lifecycle → journal → fact provider → Stock monitor`; the provider re-enters the already-held model lifecycle monitor on the same thread before taking the `Stock` monitor. This slice must not add a reverse acquisition.
- 36J.2 quote/depth history contains OrderBook projections, not the Stock snapshot's name/current/previous values. Equal ticks or equal values do not establish which snapshot the provider used.

### Decision

1. Preserve the exact immutable `StockSnapshot` object used by the provider alongside its cached frame. Same-tick cache hits return that original object and frame without recapturing or inferring a source. Detached owner state carries only the quote-source name and raw current/previous-price bits; it does not expose the complete snapshot or its volume.
2. Each trusted Career 36I fact event receives a private revisioned quote-source receipt bound to its fact `EventKey`, CareerId, generation, consumer/source tick, root pass stamp, fixed source kind/instance, and captured snapshot name plus raw current/previous price bits. Record it with the already reserved fact event; add no separate producer or publication boundary.
3. The 36K candidate may mark L1 quote-source coverage exact only when every receipt is exact and correctly stamped; the receipt's source values produce the frame's name/current/previous fields using the provider's existing `positiveOr` rules; and the latest receipt matches the provider's cached frame and exact cached snapshot. Use raw double bits for receipt values and preserve the provider's evaluation order. Missing, old-revision, unknown, or mismatched evidence remains `UNKNOWN`.
4. Coverage is limited to L1 name/current/previous price capture. It excludes `lastTradeVolume`, recent trades, candles, volume, quote-to-trade causality, origin of a `Stock` mutation, other consumers, and complete continuation. It does not imply storage eligibility.
5. Preserve the lock order above. Stop and reopen if a trusted source path can first hold journal/provider/Stock and then wait for model lifecycle, or if another writer can invalidate the object-to-frame pairing before it is recorded.

### Alternatives and Trade-offs

- Inferring a source from the fact tick, matching prices, or reusing the 36J.2 OrderBook receipt is rejected because none identifies the `StockSnapshot` actually consumed.
- Capturing another snapshot after frame construction is rejected because it can produce different values and a false receipt.
- Adding a public frame field, separate quote journal, persistence wire change, or save/restore contract is unnecessary and excluded.

### Compatibility, Migration, Rollback, and Reopen Triggers

Add only a private provider cache value, 36I receipt revision, and private 36K classification. Legacy/Sandbox capture results, public `PublicMarketFactFrame`, gameplay, matching, storage, restore, publish, and UI remain unchanged. Old/missing receipts remain unknown. Rollback removes this receipt/cache classification for new roots while preserving existing 36I raw facts; Career storage remains disabled. Reopen if `StockSnapshot` fields, provider conversion rules, lock order, 36I reservation/failure semantics, or restore/rebind boundaries change.

### Minimum Verification Boundary

Run one production compile and independent narrow source review of snapshot/frame pairing, same-tick cache behavior, 36I reservation binding, 36K raw-bit/value reconciliation, and the lock order. Do not add/run tests, start the app, inspect UI, or enable storage. Dynamic lock interleavings and runtime failure injection remain unverified.

## Addendum: E3B.36J.3C.2 L1 last-trade-volume getter source receipt

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This slice proves only the direct source of `PublicMarketFactFrame.VolumeFacts.lastTradeVolume` in trusted Career L1 facts. It does not identify a transaction or prove transaction-history completeness.

### Context and Current-State Evidence

- `PublicMarketFactProvider` invokes `StockMarketModel.getLastTradeVolume()` once while constructing the frame and applies `Math.max(0, rawValue)`. Same-tick cache hits return the original frame.
- `getLastTradeVolume()` is a public non-final method. Its single invocation point and Java argument-evaluation order are observable compatibility behavior; moving it before existing quote/depth work, reading a model field directly, or invoking it twice is not authorized.
- 36J.3C.1 covers only `StockSnapshot.name/price/previousPrice`. The L1 frame's last-trade-volume getter value has no 36I receipt or 36K classification.
- The trusted tick already holds root/model lifecycle before journal/provider; this getter introduces no new lock. Do not describe the earlier Stock monitor acquisition as held while invoking this getter.

### Decision

1. Capture the result of the existing `getLastTradeVolume()` call exactly once at its original frame-construction position, after the already evaluated price facts and before later frame arguments, and feed that local raw `int` through the same `Math.max(0, rawValue)` mapping. Preserve virtual dispatch, exception behavior, and surrounding evaluation order.
2. Pair the raw getter value with the exact cached frame and return it on same-tick cache hits. Reset/cache failure must not carry it into another frame. If the frame/source pairing is absent or uncertain, the receipt is `UNKNOWN`.
3. Add a 36I receipt bound to the same fact EventKey, CareerId, generation, producer sequence, source/consumer tick, root pass stamp, and fixed source kind/instance. Record it in the existing fact reservation; add no producer, lock, or publication boundary. E3B.36J.3C.1 already advanced the 36I snapshot from revision 7 to revision 8, so this slice advances it to revision 9. This is an approved extension of the internal Career continuation Java typed contract (`public record` shapes and a public permit method), not a player-facing API change. Preserve all pre-slice and 3C.1 Java constructor/method signatures with overloads; legacy entry points lacking the raw value create an `UNKNOWN` receipt.
4. The private 36K candidate may classify this field exact only when every receipt has the expected identity/source and `frame.volume().lastTradeVolume() == Math.max(0, receipt.rawValue())`; also reconcile the latest provider cache to the latest fact. Empty history, old/missing receipt, or mismatch is `UNKNOWN`. Zero is a valid raw value.
5. This is limited to the getter-to-frame mapping. Do not link to the latest transaction by equal volume/tick, and do not claim specific transaction identity, recent trade window, `recentVolumes`, trade flow, candles, upstream cause, all-owner continuation, or save eligibility.
6. The existing trusted Career failure authority remains active through fact append and pass confirmation. A committed or uncertain receipt outcome uses the existing 36I fail-closed path.

### Alternatives and Trade-offs

- Inferring a transaction from equal volume or tick is rejected because multiple/no transactions can produce the same scalar and the field is a getter projection.
- Reading the field directly, reading it a second time after frame creation, or changing call order is rejected because it changes existing public/virtual dispatch semantics and cannot prove which value the frame consumed.
- Adding transaction IDs, a transaction producer, public frame members, player/formal trading API fields, wire/schema/persistence behavior, or UI is unnecessary and excluded.

### Compatibility, Migration, and Rollback

Only the internal Career continuation fact receipt/cache contracts receive a narrow revision. Existing constructor and permit signatures remain available through overloads; a legacy call without the raw getter source is represented as `UNKNOWN`. The player-facing `PublicMarketFactFrame`, formal trading APIs, save wire/schema, matching, gameplay, Legacy/Sandbox output, storage, restore, publish, and UI do not change. Older/missing receipts remain unknown. Rollback disables the new receipt for new Career roots and preserves existing fact history; Career storage remains disabled.

### Reopen Triggers and Minimum Verification Boundary

Reopen if the getter implementation/override contract, frame evaluation order, normalization, source ownership, root failure authority, or restore/rebind boundary changes. Run one production compile and independent narrow source review for exact one-call placement, cache/reset pairing, EventKey/pass binding, unknown behavior, and compatibility overloads. Do not add/run tests, start UI, or enable storage. Capacity, dynamic lock interleavings, and runtime failure injection remain unverified.

## Addendum: E3B.36K.13 Career L1 EventFacts / disabled-policy consistency

### Status and Context

`ADOPTED_WITH_GATES` (2026-11-24). This slice adds a private 36K consistency classification for confirmed Career L1 `PublicEventFacts` against the fixed Career event/news disabled policy. It does not add an Event/News producer receipt, establish event history or complete L1/all-owner provenance, or enable Career storage. No new product value is required. 36K.2 explicitly left cross-owner source reconciliation open; R2 captures policy but does not itself authorize this cross-check, so this addendum and a child Phase are required.

### Current-State Evidence

- `GameSessionRuntime.createCareer()` claims a one-use origin capability and calls `StockMarketModel.createCareerSessionWithCommittedTradeHistory()`; the factory constructs the exact base `StockMarketModel` with `NEW_CAREER` origin and `CAREER_EVENT_ISOLATION` policy. `mainForceDiagnosticRoute` is final and initialized from origin; `isCareerInformationRestricted()` is final.
- `capturePublicMarketEventFacts()` is overridable. The base implementation holds the model lifecycle lock and returns `PublicEventFacts.unavailable()` for Career, but the policy/value alone cannot prove that an override was not used.
- The trusted journal's private final fact provider produces the frame and records that same frame through the existing restricted 36I permit. The 36I owner binds its model/journal, while root pass admission checks binding, slot, generation, and active pass. Same-tick provider hits reuse the same frame.
- R2 revision 1 captures the fixed policy and Event/News `DISABLED` in the same trusted root/model cut; 36K.2 already includes that owner. 36K.3 supplies the trusted origin tick-zero baseline. 36I already enforces confirmed prefix, pass/tick alignment, and pending/in-doubt rejection.

### Decision

1. Reconcile only within the same active, un-restored, unrebound trusted Career root and existing root/model lifecycle admission. Read the existing 36I owner cut, 36K bootstrap, and R2 snapshot; do not re-read live events, rerun gameplay, or change provider, 36I writer/DTO/revision, R2 DTO, fact frame, matching, or player query.
2. Source closure is mandatory. Preserve and check the chain `trusted factory → exact base StockMarketModel → original model/journal binding → journal private final provider → captureForCareer → sole production fact-recording path`; model/journal binding must remain unchanged from tick zero. Require `model.getClass() == StockMarketModel.class` and equality with the current trusted root binding for model, journal, generation, and CareerId. Missing proof remains `UNKNOWN`. Do not infer historical source from equal values or a current disabled policy alone.
3. Add a private 36K `L1EventPolicyConsistency` result with `L1_EVENT_DISABLED_POLICY_CONSISTENT` and `UNKNOWN`. Check exactly one R2 owner, producer identity, revision 1, policy key/revision `CAREER_EVENT_ISOLATION/1`, Event and News `DISABLED`, and each R2 field that actually exists against the capture stamp. Do not claim R2 supplies symbol, epoch, or tradingTicks fields that it does not contain.
4. Require the 36K.3 `TRUSTED_FACTORY_PRE_TICK_BASELINE`, 36I `TRUSTED_FACTORY` and `POST_INSTALL_TICK_INPUTS_COMPLETE`, fact-stream producer/instance, zero baseline, count/high-water, no pending/in-doubt state, and confirmed pass/tick prefix aligned by EventKey sequence and source/consumer tick. For every immutable 36I input, require `frame.events()` to equal `PublicEventFacts.unavailable()` in all fields: availability, ID/title/description/history, active flag, event tick, and phase. If a provider cached frame exists and the existing cache contract links it to the last fact, require full equality. Empty prefix or any missing/mismatched evidence remains `UNKNOWN`; equal unavailable values do not identify separate events or create receipts.
5. The classification means only that this process's confirmed 36I event facts for this trusted Career match its fixed disabled route. It does not prove Event/News history, absence of undelivered news, recent prices/trades/candles, other actor consumers, or complete owner continuation; it does not authorize summarization, eviction, save, restore, or publish. Preserve all raw facts and R2 state; replay-copy constructors preserve the classification without upgrading `UNKNOWN`.
6. Read only detached scalars and immutable frames. Add no lock, callback, model getter, I/O, or production pass mutation. Source mismatch/absence yields candidate `UNKNOWN` without changing the live session. Existing upstream admission rejection, including in-doubt or close-pending state, remains authoritative.

### Alternatives and Trade-offs

A per-tick EventFacts receipt is unnecessary while the trusted Career route remains permanently unavailable and source closure is proven; it would add a 36I revision and bounded receipt per tick. Comparing values alone or checking only the current R2 snapshot is rejected because it cannot establish the historical producer route. Trade-window and candle provenance remain separate work. The immutable-prefix scan costs O(confirmed fact count); capacity and dynamic interleavings remain unverified.

### Compatibility, Migration, and Rollback

Only the private 36K candidate classification/reconciliation changes. Public constructors/records, frames, wire/schema, Legacy/Sandbox, Event/News gameplay, retention, and storage policy remain unchanged; no persisted migration is needed. Old R2 revisions, missing baseline, and unknown source remain `UNKNOWN`. Rollback removes the private classification/check while preserving 36I/R2 snapshots and existing gates; do not repair uncertain data.

### Reopen Triggers, Subsequent Phase Restrictions, and Minimum Evidence

Reopen if the trusted factory/model type, Career route, EventFacts implementation, provider writer/cache, 36I binding/pass/revision, R2 policy/fields, root generation/rebind/restore, Event/News enablement, or source closure changes. If closure cannot be proven by source crosswalk and the current cut, do not classify as consistent; stop and design a per-call receipt if needed. E3C storage/restore, 30-day capacity, and other source provenance remain independently pending. Require one production compile and independent narrow source review of source closure, same-cut bindings, full unavailable-field and 36I-prefix/cache reconciliation, `UNKNOWN` behavior, replay-copy preservation, and absence of new locks/public contracts. Do not add/run tests or inspect UI; dynamic override/rebind injection, lock interleavings, and long-prefix cost remain unverified.

## Addendum: E4.13 Career player LIMIT cancellation research evidence

### Status and Context

`ADOPTED_WITH_GATES` (2026-11-24). E0-6 and GDD 09 §5 already allow the player to use cancellation history as research evidence. E4.5 exposes the player's own LIMIT lifecycle history for confirmed closed days; E4.11 attaches confirmed player fills to hypotheses. The missing gameplay path is attaching a player's own confirmed `CANCELLED` LIMIT event to an existing hypothesis. This addendum adds that path without reopening product tuning.

### Current-State Evidence

- `CareerPlayerLimitOrderHistoryOwner.Event` carries `eventSequence`, event kind, order fields, day/tick and cancellation source. Its full trusted snapshot can contain sequence holes because an event sequence is reserved before publication and failed reservations are released.
- `CareerPlayerLimitOrderHistoryView.Event` is a public record with response-local `intentGroupOrdinal`; neither that ordinal nor `orderId` is a stable source identity. Its constructors and equality semantics must remain unchanged.
- `PlayerResearchNotebook`, `PlayerResearchHypothesisView`, and `CareerPlayerResearchOwnerSnapshot` currently have public-evidence and player-trade evidence lanes only. The owner snapshot is revision 2 and validates the combined two-lane capacity.
- E4.11 resolves an opaque row token against a complete trusted owner inside one root admission, then mutates the notebook after releasing the trade owner/book capture locks.

### Constraints

- Accept only the player's trusted Career LIMIT `CANCELLED` source row from a confirmed closed day. Do not add general-order, REJECTED, ACCEPTED, or FILL evidence through this addendum.
- Do not trust caller-supplied event projection, `orderId`, response ordinal, or cancellation quantity as source authority.
- A cancellation evidence attachment means the player chose to review that fact. It is not a fill, does not imply a transaction, and does not prove or invalidate the hypothesis.
- Preserve the common 32-evidence-per-hypothesis bound, role/note validation, per-hypothesis deduplication, immutable detached projections, and Legacy/Sandbox behavior.
- Career storage remains `UNSUPPORTED`; adding this owner lane does not claim exact continuation or enable save/load.

### Decision

1. Add a Career-only confirmed-day cancellation-source query separate from the existing `CareerPlayerLimitOrderHistoryView.Event` record. It reuses E4.5's trusted root, current generation, close-summary, `CLOSE_PENDING`, trading-frozen, and complete-owner gates. Only `CANCELLED` rows receive a token.
2. Issue an opaque, non-caller-constructible row identity bound to CareerId, generation, producer kind/instance, eventSequence, and day. On attach, capture the full trusted `CareerPlayerLimitOrderOwnerSnapshot` within the same root admission, scan the complete event prefix, and require exactly one event matching the token; require that event to be `CANCELLED` and match the confirmed day. Never derive a list index from eventSequence; reservation release can leave holes.
3. Build the immutable evidence snapshot from the matched owner event. Use `remainingQuantity` as the cancelled quantity and the adjusted accepted limit price as a limit price, never as an execution price. The event has no symbol field, so copy the symbol from the trusted owner capture identity from that same root admission. The player command accepts only hypothesis ID, opaque row token, role, and note.
4. Add an independent `OrderEvidence` lane to `PlayerResearchNotebook` and its detached hypothesis view. Count public, player-trade, and player-order evidence together against 32. Deduplicate within one hypothesis by CareerId, generation, producer kind/instance, and eventSequence; the same source may be attached to a different hypothesis. Return a separate opaque attached-evidence identity so removal does not need to re-query the source owner.
5. Preserve the source lane in `CareerPlayerResearchOwnerSnapshot` as revision 3, including immutable snapshot, private source receipt, role, note, and list order. Validate all three evidence counts together. Existing E3B.36K.5 public-transition and .6 trade-receipt classifications remain lane-specific; the new order lane's cross-owner reconciliation remains `UNKNOWN` until a later exact-continuation slice. This addendum does not broaden either existing classification or enable storage.
6. Keep the lock order `root → model lifecycle → OrderBook → engine` for source capture. Revoke the capture permit in `finally`; release OrderBook/engine locks before acquiring the existing research mutation admission, while retaining the root boundary. Prepare and validate the complete attachment before one notebook insertion so failures cannot leave partial evidence. Removal checks the attached opaque identity and current generation only; source retention does not prevent removal.

### Implementation Status

The runtime slice now exposes a separate confirmed-day cancellation page and Career command, stores the immutable order-evidence lane in the research projection, and captures it in owner revision 3. The source receipt remains outside the player-facing evidence projection. Production compile passed; independent narrow review found no P0–P3. Tests, UI, cross-owner reconciliation, and Career storage remain out of scope.

### Alternatives and Trade-offs

Reusing the E4.10 trade RowIdentity is rejected because it identifies a different producer. Using orderId or `intentGroupOrdinal` is rejected because neither uniquely identifies a source event. Treating eventSequence as a list index is rejected because released reservations create gaps. Resolving against the complete owner is O(n) and uses the existing trusted capture/lock path, but it preserves exact source attribution and avoids a new mutable journal or retention policy.

### Compatibility, Migration, and Rollback

Keep the existing E4.5 event query and record constructors/equality untouched; add a separate cancellation-evidence source projection/token and command. Keep prior notebook and hypothesis constructors through compatibility overloads while documenting that the new record component participates in equality/hashCode. No persisted migration is needed while Career storage is disabled. If attachments exist, rollback may stop new attachments but must preserve reading, removal, and owner capture; do not drop the lane or downgrade owner revision 3 while that would discard attached research.

### Reopen Triggers and Verification Boundary

Reopen if the feature expands to active days, other order types, changes the order-history writer/retention, modifies lock order, adds cross-generation restore, or enables storage. Require production compile and one independent narrow source review of token issuance/revalidation, exact owner source resolution, capacity/dedup/remove semantics, atomic notebook insertion, snapshot revision 3, and old-mode compatibility. Do not add/run tests, start the UI, or claim dynamic/concurrent/persistent behavior in this Phase; those remain outside its scope.

## Addendum: E3B.36L Career Typed Envelope and Isolated Rebuild

### Status

ADOPTED_WITH_GATES (2026-11-24). This narrowly reopens the E3B/E3C boundary for a Career-only in-memory envelope and detached rebuild. It does not authorize Career filesystem persistence, repository access, publication, or CareerStorageCapability changes.

### Context and Current-State Evidence

- E3B.36K.1/.2 capture the currently inventoried raw owners under one trusted root/model admission; 36K.3 records the trusted factory tick-zero baseline.
- CareerRawContinuationCandidateFrame is private, stores some owner payloads as Object, and remains UNKNOWN_UNPROVEN; it is not a complete continuation frame.
- Existing V1/V2 codecs, detached restore builders, and publish authority do not represent the complete Career owner set, stable Career identities, G-06, or research revision 3 across generations.
- The Career research owner is revision 3 and contains public, trade, and order evidence lanes plus nextOrderEvidenceAttachmentId. E4.13 order evidence does not yet have a positive same-cut E3B.3 source reconciliation.

### Constraints

- Input must be one trusted fresh Career's same-cut 36K capture at confirmed AFTER_MARKET, with no in-flight work, frozen admission, IN_DOUBT, pending close, or inconsistent owner state.
- Missing or unknown required fields, owner revisions, identities, references, or roster entries fail closed. The overall candidate coverage remains UNKNOWN_UNPROVEN; a diagnostic rebuild cannot upgrade it.
- No filesystem I/O, repository/slot integration, publication, scheduler start, callback, CLOSE_PENDING reconstruction, or public query/API.
- Do not modify V1/V2 formats, Legacy/Sandbox behavior, live owner writers, information access, or Career storage capability.

### Decision

1. Add a Career-only fixed-revision typed envelope and owner manifest sourced exclusively from one 36K cut. Preserve account and ledger state, ordered working orders, RNG streams, actor/strategy state, G-06 clocks and pending effects, public history, close summaries, disabled Event/News policy, and PlayerResearch.
2. Add a pure in-memory byte codec with an explicit owner/revision allowlist, strict version/length/duplicate/missing-field rejection, and the adopted 128 MiB encoded / 256 MiB decoded limits. Preserve raw quote/depth and history; do not summarize or evict. Passing one round-trip does not prove 30-day capacity.
3. Validate every included research reference against its source in the same cut. K5/K6 NO_REFERENCES applies only to a lane with no attachments. For a non-empty E4.13 order-evidence lane, resolve each receipt against the same-cut E3B.3 owner and require exactly one matching eventSequence, CANCELLED state, day, and complete public projection. Missing or mismatched evidence rejects the envelope; attachments are never silently dropped.
4. Add a private restore-only authority that creates a detached, isolated world from a decoded envelope. Preserve CareerId, stable hypothesis/fact/source identities, collection order, allocator values, and raw RNG state. Rebind only explicitly generation-bound hypothesis/evidence handles to a new generation; old-generation tokens must not work against the new candidate. Preserve all three revision-3 evidence lanes, nextHypothesisId, nextOrderEvidenceAttachmentId, and stable identity allocator state.
5. Keep the detached candidate inaccessible until every required owner and cross-reference validates. If no safe construction path exists, stop rather than filling missing state from a fresh Career default.
6. Verify raw-owner and required cross-reference equality across encode/decode/rebuild. Comparison allows only the explicit old-to-new generation mapping for listed ephemeral handles; stable IDs, values, RNG bits, order, and allocators remain exact. Do not run a tick or transaction on the detached candidate and do not claim next-tick equivalence or playable restore.
7. The result has no publish authority and does not enable cross-process continuation. CareerStorageCapability remains UNSUPPORTED.

### Alternatives and Trade-offs

- Reuse V1/V2 or a player-facing projection: rejected because they omit Career-private decision state and stable references.
- Treat raw owner Object payloads as a finished envelope: rejected because no explicit wire/revision contract or safe generation rebinding exists.
- Add only more provenance receipts: rejected as insufficient to reconstruct state. Add a receipt only where a required reference cannot be positively resolved from the existing same-cut owners.
- Preserve raw histories: uses more memory and encoded space but avoids guessing which evidence or actor inputs are safe to discard.

### Compatibility and Migration

Add separate private Career envelope/codec/rebuilder types. Keep active roots, existing owner writers, V1/V2 semantics, Legacy/Sandbox behavior, and E3C.1's no-I/O refusal unchanged. The detached candidate cannot be exposed through player or NPC queries.

### Rollback

Remove the unpublished envelope, codec, validators, and detached builder; discard any detached candidate. Do not mutate the active root, owner state, research, accounts, or existing saves. No slot migration is needed because this addendum authorizes no formal storage.

### Reopen Triggers and Remaining Gates

Reopen before adding owners or changing field/lock semantics, supporting migration, enabling News/Event, publishing a Career root, or rebuilding CLOSE_PENDING.

This addendum does not close E3C.2 Windows source/durability proof, E0-7 durable close checkpoints, trusted production restore/publish, or 30-day retention/capacity. It does not open Career save/load. A later exact-next-step decision must separately define how to execute and observe a controlled detached continuation without suppressing matching, publication, or callbacks.

## Addendum: E3B.36L-R Career Detached Restore Seam

### Status

ADOPTED_WITH_GATES (2026-11-24). This addendum reopens the 36L implementation boundary to define a Career-only detached restore authority and the minimum cross-package owner bridges required to construct a candidate. It does not authorize formal persistence, publication, scheduler start, or playable continuation.

### Context and Current-State Evidence

- The 36K capture candidate and RawOwnerSnapshot are private nested types in GameSessionRuntime. RawOwnerSnapshot now preserves payload types through a private generic holder, but it is not yet a closed typed owner manifest or persistence DTO.
- Owner snapshots are captured through constructors that are private/package-private and capture-identity-bound. Since this addendum was adopted, E3B.36L-R has added permit-bound restores for PlayerResearch revision 3 and its stable Career identity sequence, confirmed daily close-summary history, the public-intelligence journal, player named-actor inference, and a 36I source-segment/target-projection pair into the detached root aggregate. All six root-owner slots are populated; remaining same-cut cross-owner reconciliation remains outstanding. The latest journal slice preserves L1/L2/provider/archive state and producer sequences while rebinding generation-bearing transition records to the target generation; production compile passed and independent review returned `PASS_WITH_RESIDUAL` with no P0/P1 or concrete source defect. The 36I source snapshot remains unchanged beside its normalized N+1 target projection; production compile passed and independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 source findings. E3B.34-S now restores the source journal committed-state presence from a trusted archive proof and compares a target-only frame preview; production compile passed and independent narrow review returned `PASS_WITH_RESIDUAL` with no P0/P1. Required 36I/36J receipt links remain fail-closed, restore-focused tests and baseline-diff attribution remain residuals, and no seal caller exists. The implementation status is tracked in the [36L-R Phase](../implementation/PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md).
- GameSessionSnapshotRestoreService restores the V1/V2 GameSessionSnapshot contract and does not establish complete Career owner restoration.
- StockMarketModel.createRestoreCandidate has a fixed G-06-off policy and its existing restore guard is not a complete Career restore path.

### Constraints

- Rebuild only a trusted fresh Career at confirmed AFTER_MARKET, with no pending/in-flight close, frozen admission, or IN_DOUBT owner.
- Capture one same-cut 36K candidate under the existing root/model capture boundary; release all active-root locks before assembling the detached target.
- Do not expose the raw candidate, NPC private values, arbitrary callbacks, or publication authority through a public API.
- A Java-visible technical bridge may be added only when it accepts fixed typed Career DTOs and an unforgeable one-use restore permit tied to CareerId, source/target generation, target model, thread, and RESTORING state.
- Preserve overall UNKNOWN_UNPROVEN / INCOMPLETE classifications as-is. They are not by themselves grounds to reject a diagnostic clone, but known missing required data, a required unresolved reference, or a coverage state whose owner contract means required mutations were lost must reject.
- No filesystem I/O, repository/slot integration, publication, scheduler/tick, CLOSE_PENDING restore, or CareerStorageCapability change.

### Decision

1. Keep the only coordinator and candidate issuance inside GameSessionRuntime. Convert the same-cut raw capture into a closed, explicit owner/revision DTO manifest; do not reflect over private objects, serialize arbitrary Object graphs, or wrap raw snapshots in opaque bytes.
2. Create a one-use CareerDetachedRestorePermit bound to the exact source envelope, CareerId, source generation, detached target model, new target generation, issuing thread, and fixed AFTER_MARKET/RESTORING boundary. The permit cannot be caller-constructed or replayed.
3. The coordinator issues fixed-purpose child permits for owner groups and revokes every permit in finally. A technical bridge across Java packages may be public only if all mutation is typed and every call requires a valid one-use permit; it is not a player API or a publish token.
4. Restore each mutable owner through its owning module: (a) Career/root identity, day/phase, close summary and bootstrap; (b) participant accounts/ledger, OrderBook active state/allocator/reservations, transaction/trade/limit-order/order-age histories; (c) exact RNG streams, public-intelligence facts/archive, 36I tick inputs, 36J activity/quote/depth and G-06; (d) PlayerResearch revision 3 with all lanes, source receipts and allocators; (e) every actor/strategy/runtime owner and disabled Event/News policy. Reconcile the fixed owner manifest and all required cross-owner references before sealing the detached candidate.
5. Reuse existing AccountLedger.restoreState and OrderBook.restoreWorkingOrders only behind the Career restore guard and after injecting the newly created detached account instances. UserAccount and target model lifecycle identity checks must remain in force.
6. Preserve CareerId, stable fact/research/source IDs, producer/event sequences, raw RNG state, values, order, and allocators. Rebind only explicitly listed generation-bound hypothesis/evidence/command handles. The active root and generation never change.
7. Candidate construction is all-or-discard. No mutable account/order/journal/RNG/collection alias may be shared with the active root. Any owner or required reference failure discards the candidate before it becomes externally accessible.
8. The overall candidate classification remains UNKNOWN_UNPROVEN / INCOMPLETE where that is the source classification. A diagnostic clone must not be described as complete, exact-next-step, playable, persisted, or publishable.

### Alternatives and Trade-offs

- Open the raw capture candidate or its internal payload container to persistence/career: rejected because it exposes a private mutable object graph and makes type/revision validation optional.
- Reuse the existing V1/V2 restore path: rejected because it lacks required Career owners and uses incompatible G-06/restore guards.
- Restore only accounts or research as a standalone completed phase: rejected because a partial owner graph is not a safe continuation candidate. Internal owner factories may be implemented in sequence only as part of the all-owner Phase; missing owners keep the candidate unavailable.
- Use reflection, arbitrary callbacks, default state, or replay to fill absent owners: rejected because those can change behavior, bypass guards, or lose state.

### Compatibility and Migration

Preserve current live owner writers, capture APIs, V1/V2 semantics, Legacy/Sandbox behavior, and E3C.1 no-I/O refusal. New public technical bridge methods must not be callable without the restore permit and must not offer general mutation callbacks.

### Rollback

Remove the unpublished restore authority and owner bridges, discard all detached candidates, and preserve active roots and owner state. No on-disk data or existing save format is modified.

### Reopen Triggers and Remaining Gates

Reopen for any owner roster/revision or lock-order change, support for CLOSE_PENDING, filesystem persistence, root publication, scheduler execution, or altered generation/stable-ID policy.

This addendum enables only detached in-memory candidate construction. E3C.2 Windows strict durability, E0-7 close checkpoints, 30-day retention/capacity, trusted production restore/publish, and exact next-step/playable continuation remain separate gates.

## Addendum: E3B.36I-R Detached Tick-Input Rehydrate

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This reopens only the 36I restore/rebind boundary for the private E3B.36L-R detached target. It does not change the revision-9 live snapshot contract, enable target execution, or close Career persistence.

### Context and Current-State Evidence

- E3B.36I preserves the exact three inputs delivered to consumers, including original generation, and lists future restore/rebind as a reopen trigger. The revision-9 snapshot validates row, frame, and receipt generations against its capture identity.
- `CareerPublicIntelligenceTickInputHistoryOwner` binds model, journal, CareerId, generation, and sequences; its live constructor requires install-baseline tick to equal current model tick. A source-generation snapshot therefore cannot be installed directly into a target at `sourceGeneration + 1`.
- E3B.36L-R permits only explicitly enumerated generation-bound handles to be rebound. The 36I history fields were not enumerated. E3B.34-R preserves the final source-generation MODEL_PRE_TICK row as history; it is not the target's next frame.
- Evidence: [E3B.36I addendum](#addendum-e3b36i-trusted-public-intelligence-tick-input-history), [revision-9 snapshot](../../StockMainAction/src/main/java/StockMainAction/persistence/session/CareerPublicIntelligenceTickInputHistorySnapshot.java), and [36L-R Phase](../implementation/PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md).

### Decision

1. In the existing private `CareerRestoreTarget` aggregate, retain both (a) the complete immutable source-generation 36I revision-9 snapshot, unchanged, and (b) a separately typed target-generation projection used only to reconstruct the detached target owner. The projection is not a claim about inputs actually delivered in the source generation. Source-side 36K evidence and source reconciliation use the original segment. Do not claim that the detached target has a fresh `TRUSTED_FACTORY` origin.
2. Rebuild the target owner only through a dedicated restore-only factory and one-use root-issued permit bound to the exact source snapshot, same-cut source identity, CareerId, source/target generations, target aggregate/model/journal, symbol, AFTER_MARKET/RESTORING boundary, and issuing thread. Keep the existing live constructor and writer guards unchanged. Revoke the permit in `finally`; install the owner only after its complete projection is validated and built.
3. Project only these explicitly listed runtime-bound generation fields from N to N+1:
   - Set projection capture identity generation and journal generation to N+1; retain CareerId and day/phase/ticks/epoch/simulation tick/symbol. Keep the original source identity at N.
   - Rebind generation on each public-fact, model-pre-tick, and player-post-pass input row. `PublicMarketFactFrame` has no generation and remains value-identical. Rebind only non-null inference-frame generations; preserve null/NO_INPUT, source tick `-1`, availability, activities, rising bits, and every status.
   - Rebind `L1FactQuoteSourceReceipt.generation` and `L1FactLastTradeVolumeSourceReceipt.generation` to N+1, including UNKNOWN receipts because these types require a positive runtime generation. Preserve status, source kind/instance/name, raw price bits or volume, EventKey, source tick, and pass stamp.
   - Rebind only `EXACT` current/prior `QuoteDepthSourceReceipt.sourceGeneration`; leave UNKNOWN receipts' null CareerId, zero generation, empty producer, and `-1` sequence sentinels unchanged. Preserve source identities, sequences, EventKeys, sample indexes, and pass stamps.
   - Rebind `sourceGeneration` only on `DELIVERED` Kevin prepare/Goal-preflight deliveries and recorded retail actor/opportunity deliveries. Preserve NOT_REACHED sentinels exactly. Preserve delivery identities/sequences, actor indexes, invocation ordinals, consumer kinds, ticks, pass stamps, prices, and quantities.
4. Preserve EventKeys, CareerId, producer sequences, ordering, pass/tick/day/phase/epoch, source/consumer ticks, availability/status/coverage, baselines, high-waters, event/pass counts, PREVENTED stamps, last-pass outcome, frame values, and all non-generation fields. The projection maps one-to-one in stream order. Never infer identity from equal values, merge or delete rows, synthesize a frame, or upgrade UNKNOWN/INCOMPLETE to EXACT/COMPLETE. Reject any required EXACT/DELIVERED source whose generation or identity does not equal N.
5. Bind source segment, projection mapping, target owner, restored target journal, and 36K source cut to the same immutable source identity and target. Known missing values or required mismatched 36J/source/34-R links reject sealing. Successful owner reconstruction alone does not pass shared-cut reconciliation or permit candidate sealing.
6. This bridge does not enable target tick, order, consumer, callback, scheduler, storage, serialization, or publication. Future append across multiple generations, another restore, or mixed-generation public capture requires a separate segmented owner/DTO contract.

### Alternatives and Trade-offs

- Retaining only source generation N fails target owner binding and revision-9 capture validation; rejected.
- Rewriting source history in place to N+1 erases its original generation provenance; rejected.
- Replaying consumers or substituting an empty owner loses state or changes behavior; rejected.
- The private source-plus-projection representation costs O(n) detached memory and mapping work. Immutable frames may be shared only where immutability is established. This does not alter retention or prove 30-day capacity.

### Compatibility, Rollback, and Reopen Triggers

Do not change the revision-9 public snapshot DTO, trusted live constructor/writer, Legacy/Sandbox, V1/V2, UI, or `CareerStorageCapability`. Rollback removes only the unpublished private projection/factory/permit and discards the detached target; active source roots and snapshots remain untouched. Reopen before target execution or append across generations, mixed-generation capture, repeated restore, serialization/persistence/publication, any row/receipt schema change, source-generation identity change, or changes to owner/pass/failure/lock/shared-cut contracts. A later multi-generation continuation must define and migrate an explicitly segmented source/projection DTO.

### Verification Boundary

Production compile and independent narrow source review. Do not add or run tests under the current user direction. Review the one-to-one field mapping, UNKNOWN/NOT_REACHED sentinels, exact source/target/permit binding, target-only installation, failure discard, and the remaining sealing gate. Dynamic execution and multi-generation append remain unverified and out of scope.

## Addendum: E3B.34-S Detached Kevin PRE_TICK Shared-Cut Gate

### Status and Context

`ADOPTED_WITH_GATES` (2026-11-24). This decision defines only the private, detached restore checks needed before a future candidate seal. It does not add a seal caller or authorize target execution, storage, publication, or playable-continuation claims.

`CareerPublicIntelligenceOwnerSnapshot` revision 7 does not store whether the live journal's `careerCommittedSourceState` was null. The live state starts null and becomes non-null only after a trusted committed transition; `isCareerInferenceFrameConfirmed` checks this presence. Current restore always creates that state, so a valid zero-transition source could be restored with different behavior. Views alone do not expose the difference, and a terminal `PREVENTED` pass can make both projected frames unavailable while hiding the mismatch. E3B.36K.11 already defines the trusted full-archive prefix needed to distinguish committed source presence; bounded retained transitions are not sufficient.

### Decision

1. Keep the revision-7 snapshot unchanged. The root restore coordinator may derive `sourceCommittedPresent = archiveHighWater > 0` only for a fresh trusted-factory Career whose journal remained the same tick-zero-installed single-writer instance and whose same-cut 36E/36K evidence proves a complete confirmed archive prefix. Require exact source/snapshot/36I/36J identity and cut stamps; trusted tick-zero baseline; 36E `POST_INSTALL_PRODUCER_TRANSITIONS_COMPLETE`; source counters with `nextSequence == sourceConfirmedHighWater == archiveHighWater`; an ordered archive prefix for this Career and producer from sequence 1 through high-water; valid event ticks not later than capture; aligned 36I pass, archive outcome, completed tick, and PREVENTED metadata; and no pending, in-doubt, active-pass, or failure-authority state. For zero high-water, require no retained source transitions or nonzero dropped/count evidence. Any missing, duplicate, mismatched, overflowed, replaced, rebound, or unproven source condition is UNKNOWN and rejects this restore path; it is never defaulted to false.
2. Carry that presence result only through a root-created, unforgeable, one-use public-journal restore permit bound to the exact source cut and snapshot, CareerId, source/target generations, target aggregate/model/journal, tick, symbol, RESTORING/AFTER_MARKET state, and issuing thread. The detached journal restores a separate committed-source state only when present; when absent it remains null and keeps the captured fallback counters and collections. Revoke in `finally`. Do not mutate the active source journal or snapshot.
3. Add a fixed-purpose, permit-guarded, read-only comparator on the unpublished target journal. Under one target-journal monitor, inspect presence, generation/symbol, last-produced tick, views, source high-water/next sequence, archive high-water, completed tick/outcome, preparation stamp, and pending/failure flags. Return no mutable aliases. Do not call the live root's `careerInferenceFrameFor`, `captureForCareer`, producer, engine evaluation, consumer, callback, or scheduler.
4. At source cut T, derive the expected source frame using the live gate conditions and the existing pure `buildCareerInferenceFrameFromViews` mapper. If source presence is false, the terminal result is not `COMPLETED`, or another live gate condition fails, preserve `UNAVAILABLE`; otherwise preserve the mapper's `CONFIRMED` or `INCOMPLETE` result. Build the target preview from its actual restored journal gate/views with that same mapper. Compare source tick, symbol, status, ordered activities and every activity field, and rising-price flag; the only permitted generation change is N to N+1. Unknown scope, read failure, or mismatched target state blocks the gate and must not be reclassified as valid `UNAVAILABLE`.
5. Reconcile the original N-generation 36I source segment, its 36I-R projection, their pass/outcome/high-water metadata, and the same-cut 36J source records. Required quote/depth/fact links must match CareerId, producer identity, owner sequence, EventKey, pass/tick, sample index, and source value. Validate delivered Kevin/retail rows against their source receipts when present; preserve captured no-delivery and NOT_REACHED states. A normalized N+1 receipt is never treated as the original source receipt. Missing or unknown required links leave AC6 open and prevent any future seal.
6. This gate does not seal the candidate by itself. Non-required aggregate UNKNOWN/INCOMPLETE classifications remain unchanged and are not upgraded. A future seal can be considered only after this gate and every other 36L-R owner/cross-link condition pass.

### Alternatives and Trade-offs

Comparing only views, using the final source-generation 36I PRE_TICK row as the next frame, or replaying a tick/consumer was rejected because each can hide zero-transition or PREVENTED semantics, change state, or use the wrong generation. Proving source presence from the full trusted archive requires a bounded linear scan; reusing its immutable same-cut evidence avoids changing the snapshot contract.

### Compatibility, Rollback, and Reopen

Only detached target restore state, its private permit, and a private read-only comparator/preview may change. Keep revision 7, 36I-R source/projection, live writers, Legacy/Sandbox, V1/V2, UI, and public intelligence behavior unchanged. `CareerStorageCapability` remains `UNSUPPORTED`. Rollback removes the target-only presence/preview and discards the detached candidate; sealing returns to UNKNOWN without touching the source. Reopen if journal null/commit rules, bootstrap or single-writer provenance, archive/pass semantics, 36I/36J receipts, frame mapper, generation, permit/lock boundary, or target execution/publication changes. If the trusted source proof or pure read cannot be established, stop and preserve the gate as UNKNOWN.

### Verification Boundary

Use production compile and independent narrow source review only. Do not add or run tests under the current user direction. Record zero-transition, PREVENTED, frame-status, source/target mismatch, and invalid-permit dynamic cases as unverified residuals.

## Addendum: E3B.36J.1-R Detached Public-Activity Projection

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This narrowly reopens E3B.36J.1 for a detached read-only projection. It does not restore a mutable producer owner, the bounded activity journal, 36J.2, or playable continuation.

### Context and Current-State Evidence

- The E3B.36J.1 decision explicitly lists restore/rebind as a reopen trigger. E3B.36L-R Decision 4 names 36J among owners to restore but does not define its N-to-N+1 mapping.
- `CareerRawContinuationCandidateFrame.activityHistory` already contains the exact immutable same-cut revision-1 source snapshot. Its activity records contain immutable events and lifecycle stamps, without generation-bearing fields inside each row.
- A new `OrderBook` starts with an empty bounded `PublicMarketActivityJournal`; `restorePublicMarketActivityHistoryAtTick()` only establishes the new tick boundary. `installCareerPublicActivityHistoryOwner()` instead seeds new append owners from that current bounded-journal high-water, so it cannot restore the captured prefix.

### Constraints and Decision

1. Preserve the exact source snapshot at generation N and add a separate private, read-only projection in the detached `CareerRestoreTarget` aggregate. Bind its wrapper to the same CareerId, exact snapshot, source cut, target model, target generation N+1, AFTER_MARKET/RESTORING state, and issuing thread.
2. Keep the snapshot revision, CareerId, producer kind/instance, source generation, day/phase/trading ticks/phase epoch/simulation tick, install baseline, source and owner high-waters, pending count, coverage, failure state, and every event/lifecycle row unchanged. The projection copies the immutable row list and preserves source order, duplicates, sequence, tick, kind, side, raw price, quantity, and lifecycle stamp. Only the wrapper's target-generation binding is N+1.
3. Preserve a legal empty post-install prefix: `sourceHighWater == ownerHighWater == baselineSourceSequence` with zero activity rows is valid. Do not synthesize events or require a nonempty list.
4. Validate the source contract and compare the target projection metadata and every row against the exact source snapshot before accepting it into the private aggregate. Any missing, unsupported, stale, or mismatched data rejects the candidate.
5. Keep the projection read-only evidence. Do not install it into `OrderBook.careerPublicActivityHistoryOwner`, invoke its live owner installation path, rebuild or claim completeness for the bounded `PublicMarketActivityJournal`, or expose append/capture/tick/callback/publication/storage operations.
6. This projection does not satisfy a mutable 36J owner restore, AC4/AC6, 36J.2, any seal condition, exact-next-step continuation, or playability. Preserve the parent candidate as unsealed and unavailable.

### Alternatives and Trade-offs

- Installing the source prefix as a live append owner was rejected because the restored bounded journal starts empty at the target tick; its sequence and retained-frame coverage would disagree with the restored prefix and could falsely imply continuation safety.
- Reconstructing the source from the bounded deque was rejected because it may have evicted install-after events and cannot recover the full append-only prefix.
- The selected projection provides typed, same-cut data for later private cross-link reconciliation while intentionally leaving target execution unavailable.

### Compatibility, Migration, and Rollback

Only private detached restore state and its one-use root permit change. The active source owner, source snapshot, OrderBook live writers, bounded journal behavior, V1/V2, Legacy/Sandbox, storage, and public APIs remain unchanged. Rollback removes the private projection/permit and discards the unpublished target; it does not touch the active root or source snapshot.

### Reopen Triggers and Verification Boundary

Reopen before treating the projection as an executable owner, changing producer sequence or source-record semantics, rebuilding bounded-journal history, restoring 36J.2, enabling target ticks/publication, or claiming AC4/AC6/seal/playability. Verify with one production compile and independent narrow source review; no tests are added or run under the current user direction. Empty-prefix runtime cases, permit replay/foreign-thread cases, bounded-journal continuity, and target execution remain unverified.

## Addendum: E3B.36J.2-R Detached Quote/Depth and Query Projection

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This narrowly reopens E3B.36J.2 for a private read-only target projection of its quote/depth snapshot and nested query-history snapshot. It does not restore mutable OrderBook owners, the bounded activity journal, or playable continuation.

### Context and Current-State Evidence

- The E3B.36J.1-R decision names restoring 36J.2 as a reopen trigger. E3B.36L-R requests restoration of 36J owners but does not define cross-generation handling for quote/depth or its nested query history.
- The source candidate carries an immutable `CareerOrderBookQuoteDepthHistorySnapshot` revision 2, which contains a nested `CareerOrderBookQueryHistorySnapshot` revision 4. Both snapshots include source-generation and cut identity; their record and nested value types are immutable.
- A restored `OrderBook` has no reconstructed pre-target append-owner history. Installing the live quote/depth or query owners would create new producer state from the target's current empty/baseline state and would imply continuity that has not been restored.

### Constraints and Decision

1. Preserve the exact source quote/depth revision-2 snapshot and nested query revision-4 snapshot at generation N. Add a separate private, read-only projection in the detached `CareerRestoreTarget` aggregate. Bind only the projection wrapper to CareerId, the exact source snapshot, source cut, target model, generation N+1, AFTER_MARKET/RESTORING, and issuing thread. Do not rewrite either source snapshot's generation or source provenance.
2. Preserve quote/depth metadata: fixed producer identity, install day/phase/ticks/epoch/tick, baseline activity sequence, cut day/phase/ticks/epoch/tick, activity and owner high-waters, pending count, coverage, and failure state. The quote/depth rows must retain exact count, order, and immutable record references, including sequence, lifecycle stamp, operation, activity sequence range/kinds, quote price, facts, and retail top-five order depths.
3. Preserve the nested query snapshot's source generation N and every metadata field and row reference: pass, consumer, and query records; sequence, ordinal, pass stamp, consumer manifest/profile, activity source depth sequence, conditions/results, returned-order fields, and order. Do not normalize doubles, predicate/tolerance special values, or `-1` sentinels. Query rows may contain private trader labels and remain accessible only through the private detached aggregate.
4. Preserve the complete ordered source prefixes and accept the legal edge cases: a baseline-only quote history has one sequence-0 `BASELINE` row with first/last activity sequence equal to `baselineActivitySequence`, no activity kinds, and `ownerHighWater == 0`; an empty nested query history has pass/consumer/query high-waters all `-1`. These are valid states, not limits on non-empty source prefixes; do not synthesize rows or change high-waters.
5. Verify same-cut identity, revision, producer, generations, complete post-install coverage, zero pending state, query-to-quote high-water, and every metadata/row reference before accepting the projection. For quote/activity links, use only the existing producer-sequence classification and preserve its `EXACT` or `UNKNOWN` state; do not upgrade UNKNOWN.
6. Keep the projection read-only. Do not install `careerQuoteDepthHistoryOwner` or `careerOrderBookQueryHistoryOwner`, invoke their live install/query/append/capture paths, rebuild the bounded activity journal, or add target tick, callback, I/O, publication, or storage behavior. Any failed check discards the detached candidate.
7. This projection is evidence only. It does not count as mutable 36J owner restoration, complete AC4/AC6, a seal condition, exact-next-step continuation, or playability.

### Alternatives and Trade-offs

- Reconstructing rows or recalculating facts was rejected because it could normalize raw floating-point values, alter returned-query results, or silently change nested source provenance.
- Installing the live append owners was rejected because the target bounded journal and 36J owners do not contain the captured pre-target prefix; appending to them could create false sequence/coverage continuity.
- The selected wrapper and copied immutable list containers preserve exact source records for private cross-link checks while keeping target execution unavailable.

### Compatibility, Migration, and Rollback

Only the private detached aggregate and one-use root permit change. The active source snapshots, OrderBook owner writers, bounded journal, snapshot revisions, Legacy/Sandbox, V1/V2, storage, and public API remain unchanged. Rollback removes this projection/permit slot and discards the detached target; it does not alter source owner state.

### Reopen Triggers and Verification Boundary

Reopen before changing either snapshot revision, row/source identity, generation mapping, nested query semantics, bounded-journal continuity, live owner installation, target execution/publication, or any AC4/AC6/seal/playability claim. Verify with one production compile and independent narrow source review; do not add or run tests under the current user direction. Empty query high-water, baseline-only quote data, raw floating-point preservation, permit replay/foreign-thread cases, and target execution remain runtime residuals.

## Addendum: E3B.8-R Detached G-06 Owner Restore

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This decision authorizes restoration of the captured Career G-06 raw owner state into the unpublished detached target. It does not activate G-06, enable target execution, seal the candidate, or enable Career storage/playability.

### Context and Current-State Evidence

- The original [E3B.8 owner snapshot Phase](../implementation/PHASE_3B_10_E3B_8_CAREER_G06_OWNER_SNAPSHOT.md) explicitly puts restore behind a separate Architecture Decision and Phase. The existing revision-2 `CareerAnonymousPlayerActivityOwnerSnapshot` captures the complete bounded raw owner and consumed-frame observations at source generation N.
- `StockMarketModel` owns a private final `laoWangAnonymousPlayerActivity`. The trusted Career restore factory creates this runtime with the fixed Career config and `captureConsumedFrames=true`; it begins empty. Replacing the runtime would change ownership and is unnecessary.
- The target remains in `RESTORING`; `anonymousPlayerTraceLatched` must stay false because existing restore/mutation admission depends on that latch. Source `enabled=true` is therefore preserved only as staged private policy until a separate activation boundary is authorized.
- 36J.1 carries the same-cut immutable append-only public activity source needed to validate G-06 consumed events. 36J.2 carries quote/depth activity ranges; its existing `EXACT`/`UNKNOWN` classification does not prove that G-06 observed quote/depth.

### Constraints and Decision

1. Retain the exact revision-2 source snapshot at generation N with its `CaptureIdentity`, owner kind/stable ID, `PRESENT` capability, `UNKNOWN_UNPROVEN` production continuity, `UNKNOWN` history coverage, enabled flag, config, raw state, and observation receipts unchanged. Do not change the DTO revision or source events.
2. Restore in place into the target model's existing private final G-06 runtime. Use a root → model → runtime fixed-purpose one-use permit chain bound to the exact snapshot, CareerId, source generation N, target model and owner object, target generation N+1, source AFTER_MARKET cut/day/symbol/tick, RESTORING state, and issuing thread. Revoke child permits in `finally`; any failure discards the detached target.
3. Before installation, require the fresh target runtime to have the trusted Career `captureConsumedFrames=true` setup, be empty, and have a config exactly equal to the source config and adopted target defaults. Do not replace it or mutate the active source owner.
4. Copy all raw values and original order without observation or recalculation: sequence high-water, last observed/completed ticks, side groups, candidates, evidence events, created sequence and last-match tick, score, evidence counts, hypothesis, attention, idle/decay clocks, pending effect, hypothesis-since tick, and every applied-attention weight key/value in snapshot iteration order. Accepted observations retain sequence, logical tick, window start, prior/frame high-waters, and consumed events, including observations with empty event lists.
5. Revision 2 does not store `consumedFrameObservationSequence`. Derive it only as the last entry's sequence (or zero for an empty list) after verifying that Career capture always records a complete accepted-observation prefix beginning at 1, with no gaps, on the same single-writer runtime and `captureConsumedFrames=true`. If this invariant is absent or contradictory, fail closed; do not guess a cursor.
6. Link every consumed observation event and retained candidate evidence event to the exact 36J.1 source by `(CareerId, producer kind, producer instance, sequence)` and full immutable event content. Do not infer from price, tick, or the N+1 target. Use 36J.2 only to validate its recorded activity ranges/kinds under its existing exact-link classification; never claim that G-06 consumed quote/depth. Preserve `UNKNOWN` classifications and keep the candidate unsealed.
7. Restore only after 36J.1/36J.2 projections and the fixed 15-slot retail core have been installed, with the Lao Wang actor bound at retail index 2; restore before the remaining actor owners and final shared-cut gate. Under the target model lifecycle lock, do not execute actor callbacks, observe, recalculate, consume pending effects, draw gameplay RNG, or acquire locks in reverse order.
8. Keep the target latch false. The source enabled flag is stored as staged private state only. This restore does not authorize G-06 observation, OrderIntent effects, target tick, bounded-journal reconstruction, publication, storage, candidate sealing, or playable continuation.

### Alternatives and Trade-offs

- Replacing the final model runtime or creating a second runtime was rejected because it would change the single-owner boundary and risk callbacks using a different instance.
- Replaying accepted observations, re-running `observe`, recalculating scores/attention, or consuming pending effects was rejected because it can change clocks, decay, hypotheses, or effects.
- Rewriting source event generations or treating target N+1 identity as source provenance was rejected because it erases producer history.
- The detached restore uses an ordered map representation for the captured attention-weight entries so a later exact capture retains snapshot iteration order. The target remains unexecutable in this Phase; any activation/execution boundary must separately decide and verify subsequent map semantics.

### Compatibility, Rollback, and Reopen Triggers

Only the private unpublished target restore path and its permits/projection change. Preserve source capture/runtime writers, snapshot revision, Legacy/Sandbox behavior, the active source root, V1/V2, public APIs, and `CareerStorageCapability.UNSUPPORTED`. Rollback removes the restore permits/bridge and staged target slot, then discards the target without touching the source. Reopen if G-06 config defaults, snapshot fields, observation writer/sequence guarantees, 36J source contracts, actor roster/index, latch behavior, lock order, target activation, or generation mapping changes.

### Verification Boundary

Use one production compile and independent narrow source review only; do not add or run tests under current user direction. Dynamic field-by-field restore, non-empty candidates/observations, map-order retention, permit replay/foreign-thread cases, event-link mismatch, and future target execution remain explicit residuals. Unknown required event identity or content rejects the candidate; unknown unrelated 36J.2 coverage remains UNKNOWN and keeps sealing blocked.

## Addendum: E3B.36L-R.6-R Detached Bounded Public-Activity Journal Restore

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This narrowly reopens detached restore of the E3B.6 revision-1 bounded `PublicMarketActivityJournal`. It does not install the mutable 36J.1/36J.2 runtime owners, close the parent all-owner gate, enable target execution, seal the candidate, or enable Career storage/playability.

### Context and Current-State Evidence

- E3B.6 captures the exact bounded FIFO and authoritative `latestSequence`, `droppedEventCount`, `lastDroppedTick`, `lastRecordedTick`, and `earliestCompleteTick`. The fixed 36K manifest key is `CAREER_PUBLIC_MARKET_ACTIVITY/ORDER_BOOK:PRIMARY#BOUNDED_STATE`.
- The Career detached factory creates a new `OrderBook`. `restoreCareerIdentityDayOwner()` sets Career day/phase/clock/tick directly; it does not call the generic V1/V2 `restoreDetachedCoreState()` or `beginAtTick()`. Restoring the active OrderBook core inserts working orders without publishing activity. The target journal therefore remains at constructor values: empty events, latest 0, drops 0, last-dropped -1, last-recorded -1, earliest-complete 0.
- Existing 36J.1 and 36J.2 detached wrappers are read-only source projections. Normal live owner installation creates new owners from the current target journal state and cannot restore the captured bounded deque or its drop metadata.
- The same candidate carries the 36J.1 append-only activity prefix and 36J.2 quote/depth history; these supply the exact high-water reconciliation and retained post-baseline event source checks.

### Decision and Constraints

1. Read exactly one raw owner from the fixed bounded-state manifest key. Require revision 1/PRESENT, producer `CAREER_PUBLIC_MARKET_ACTIVITY`, instance `ORDER_BOOK:PRIMARY`, and full Career/source generation N/day/phase/ticks/epoch/simulation-tick equality with the immutable 36K source cut and same-cut 36J.1/36J.2 snapshots.
2. Restore only after detached OrderBook/account core restoration and before installing the 36J.1/36J.2 read-only projections. Bind a root-issued one-use permit to the exact source snapshot, detached target model and OrderBook, CareerId, source N, target N+1, AFTER_MARKET source, RESTORING lifecycle, and issuing thread. The active-root lifecycle lock must already be released.
3. On the target, accept only the constructor-fresh journal and uninstalled 36J activity, quote/depth, and query owners. Under target model lifecycle → model `orderBookLock` → target `engineLock`, create new target-owned committed entries from the immutable event values and preserve FIFO order.
4. Copy all five authoritative metadata values verbatim. Never call `prepare`/`commitPrepared`, derive counters from the event tail, normalize sequence gaps, or rewrite the source DTO. Accept empty event lists, legal sequence gaps, a retained tail below latest, saturated `Long.MAX_VALUE` drop counters/sentinels, and `lastRecordedTick == -1` when valid under revision 1.
5. Require `bounded.latestSequence == 36J.1.sourceHighWater == 36J.1.ownerHighWater == 36J.2.activityHighWater`. For every retained event strictly after the 36J.1 install baseline, require an exact sequence and full immutable event-value match in the same-cut 36J.1 prefix. Retain pre-baseline bounded events as captured; do not invent producer evidence for them.
6. Verify FIFO, event fields, and every metadata field by readback. Any missing, duplicate, stale, mismatched, replayed, foreign-thread, foreign-target, or non-fresh state rejects the candidate; the coordinator discards the entire detached target. Keep the source root, immutable source snapshots, and existing 36J.2 `EXACT`/`UNKNOWN` classification unchanged.
7. This operation does not install mutable 36J.1 append, 36J.2 quote/depth, or query owners. It adds no tick, writer, query, callback, scheduler, I/O, storage, publish, or seal route. It does not complete parent AC4/AC6 or make a playable target.

### Alternatives and Trade-offs

- Keeping only read-only projections cannot restore the actual bounded runtime journal.
- Rebuilding the deque from the 36J.1 prefix would omit install-before events and cannot reproduce drop counters/ticks or bounded retention exactly.
- Calling normal fresh-Career owner installation would create new empty owners and a new baseline, changing the captured source state.
- In-place hydration on the unpublished target preserves the existing OrderBook ownership boundary while limiting the new capability to the one candidate construction path.

### Compatibility, Rollback, and Reopen Triggers

Only private detached restore permits and the target journal hydration seam change. Preserve source writers, DTO revision, journal capacity/retention, normal V1/V2 restore, Legacy/Sandbox behavior, public APIs, active source state, and `CareerStorageCapability.UNSUPPORTED`. Rollback removes this bridge and discards the unpublished target without touching the source or committed events. Reopen if journal schema/retention, producer sequence, generation mapping, owner installation, lock order, target execution/publication, or source DTO contract changes.

### Verification Boundary

Use one production compile and independent narrow source review only; do not add or run tests under current user direction. Bounded eviction/overflow source construction, runtime hydration failure, permit replay/foreign-thread misuse, lock interleavings, and eventual target continuation remain explicit residuals. `UNKNOWN` classifications are not upgraded.

## Addendum: E3B.36L-R.36J.1-M Detached Activity-Owner Restore Quarantine

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This narrowly reopens detached restoration of the mutable 36J.1 public-activity append owner after E3B.36L-R.6-R bounded-journal restoration. The owner remains quarantined and cannot append, publish, or participate in normal capture. No 36J.2/query owner, seal, storage, or playable continuation is authorized.

### Context and Current-State Evidence

- The original E3B.36J.1 and 36J.1-R decisions list restore/rebind as reopen triggers. The source candidate retains an exact revision-1 generation-N `CareerOrderBookPublicActivityHistorySnapshot` and the same-cut bounded journal snapshot.
- A successfully captured 36J.1 snapshot proves that source `pendingEventCount` was zero and that the source owner was not in doubt or failed: the owner snapshot route rejects pending, `inDoubt`, failure, stale cut, and unavailable/frozen day state. These runtime flags are not fields in the revision-1 DTO and must not be fabricated as snapshot values.
- The source owner keeps an entire `CareerTradingDaySnapshot`, but the DTO records only install day, phase, trading ticks, phase epoch, and simulation tick. Its frozen/reason fields are absent and cannot be guessed for the detached owner. The owner only uses the captured install stamp fields, so retain those directly as a `CareerPublicActivityLifecycleStamp`.
- Existing 36L-R now restores the bounded journal and keeps the exact source-generation-N 36J.1 read-only projection. Normal owner installation would instead create activity, quote/depth, and query owners together and start a new baseline; it is not an owner restore.
- Revision 1 has one owner generation and no per-row generation segment. Rebinding the runtime owner to N+1 while retaining N rows therefore requires a restore-only quarantine until a later decision defines cross-generation provenance and the joint 36J.2/query/capture activation contract.

### Decision and Constraints

1. After bounded journal restore and the read-only 36J.1 source projection, restore one mutable activity owner from the exact `source.activityHistory` into the detached target OrderBook. Use a root-issued one-use permit bound to the exact activity and bounded snapshots, target model/book, CareerId, source generation N, target N+1, source cut, RESTORING lifecycle, and issuing thread. Active-root locks must be released.
2. Preserve source DTO generation N, immutable source rows, event/lifecycle values, install baseline, and high-waters unchanged. Construct a new mutable activity list for the target; immutable row/event/stamp values may retain their source object references. Bind only the new runtime owner to target generation N+1.
3. Require the bounded journal has already been restored from the same E3B.6 source. Under target model lifecycle → model `orderBookLock` → target `engineLock`, verify the bounded FIFO/high-water and exact 36J.1 source projection before creating the owner. The 36J.2 and query runtime owner slots must remain absent.
4. Restore the install stamp from the exact snapshot fields: install day, phase, completed trading ticks, phase epoch, and simulation tick. Do not reconstruct `CareerTradingDaySnapshot.tradingFrozen` or `freezeReason`.
5. Restore `latestSequence` from the source owner high-water. For non-empty history derive last logical tick/day/phase epoch from the final lifecycle stamp; for an empty post-install prefix use the install stamp. Do not use the later capture cut as the last event stamp. Restore pending count as zero, `inDoubt=false`, and `failure=null` only because successful source snapshot capture establishes those conditions.
6. Fully construct and permit-readback every owner field and ordered row before publishing the owner reference into `OrderBook`. Any invalid source, mismatch, existing owner, nonmatching bounded journal, stale/replayed/foreign-thread permit, or target mismatch discards the entire detached target.
7. Keep the restored owner in private restore-only quarantine. Reject `prepare`, `prepareBatch`, normal owner snapshot, bounded public-activity frame access, and live Career activity stamp scope. Keep `StockMarketModel.careerPublicActivityHistoryInstalled == false`. Do not alter fresh-Career installation or Legacy/Sandbox behavior.
8. The source projection stays generation N and is not rewritten as an N+1 producer history. 36J.2 `EXACT`/`UNKNOWN` is unchanged. This does not install quote/depth/query owners, release quarantine, enable target ticks, complete parent AC4/AC6, seal, store, publish, or establish playability.

### Alternatives and Trade-offs

- Keeping only the read-only projection would leave the target without its actual append owner.
- Normal fresh-Career installation creates a new baseline and all three runtime owners from the target's current state, which does not preserve the captured owner history.
- Enabling the restored owner to append under N+1 without per-segment generation provenance would misrepresent the revision-1 source history. Quarantine preserves exact N history while keeping execution unavailable.

### Compatibility, Rollback, and Reopen Triggers

Only detached restore owner construction and quarantine checks change. Fresh Career install continues storing equivalent install stamp fields and creating its normal activity/quote/query owners; source capture, writer semantics, row schema, retention, V1/V2, public APIs, Legacy/Sandbox, and Career storage remain unchanged. Rollback removes the detached owner bridge/quarantine attachment and discards the unpublished target. Reopen before allowing append/capture, removing quarantine, changing snapshot revision or provenance, installing 36J.2/query owners, changing the model install flag, enabling ticks/publication, sealing, or Career storage.

### Verification Boundary

Use one production compile and independent narrow source review only; do not add or run tests under current user direction. Empty/non-empty prefix runtime behavior, quarantine bypass attempts, permit replay/foreign-thread misuse, owner readback failure, lock interleavings, and any future cross-generation capture remain residuals. The quarantine can only be removed by a later explicit decision covering 36J.1/36J.2/query/source-segment provenance together.

## Addendum: E3B.36L-R.36J.2-M Detached Quote/Query Owner Restore Quarantine

### Status

`ADOPTED_WITH_GATES` (2026-11-24). This decision authorizes only restoring the detached target's quote/depth revision-2 and nested query revision-4 mutable owners at generation N+1, then attaching them together under restore-only quarantine. It does not remove the 36J.1 quarantine, enable queries or ticks, seal/publish the candidate, enable storage, or claim playability.

### Context and Current-State Evidence

- 36J.1-M restores the activity owner at N+1 while keeping its revision-1 source snapshot and rows at N under quarantine. The quote/depth and query runtime owners are still absent; only their exact source projections exist.
- Normal `OrderBook` installation creates the quote/depth and nested query owners under one install scope. The quote/depth owner retains a complete baseline-plus-row prefix; query history retains completed pass, consumer, and query prefixes.
- Quote/depth `currentSource()` derives `EXACT` from the runtime owner generation. Rebinding source-N records to an N+1 owner without quarantine would falsely label source events/quotes as produced by N+1.
- Quote/depth source capture requires no pending/failure state and a valid complete snapshot. Query source capture requires no active pass/consumer, no incomplete consumer, and no failure. The source DTOs retain immutable exact rows and cut metadata, while their revision-2/revision-4 constructors already validate contiguous prefixes and nested high-waters.
- The existing coordinator order is bounded journal → 36J.1 projection and quarantined owner → 36J.2 source projection. A target must never reacquire source/root locks while holding target locks.

### Constraints

- Preserve source snapshots, source generation N, revisions, rows, numerical values, sentinels, source labels, and existing `EXACT`/`UNKNOWN` classifications. Do not infer or upgrade cross-generation provenance.
- Preserve legal baseline-only quote history and empty query history. Do not reconstruct source decisions, rerun consumers, regenerate query results, or infer an install freeze/reason not stored in the source DTO.
- Unknown consumer kinds, missing required sources, mismatched source cuts/high-waters, invalid or overflowing fields, and non-empty target owner slots fail closed. No new gameplay values are required.
- Keep G-06 and 36J.1 quarantines in force and keep `careerPublicActivityHistoryInstalled == false`.

### Decision

1. Restore quote/depth and its nested query history from the exact same-cut source snapshot into two target-owned mutable owners at N+1. Preserve the quote/depth install stamp's five recorded fields, ordered quote rows and activity links; preserve all completed pass, consumer, and query fields and order. Immutable records may be shared; mutable owner collections may not.
2. Rebuild query consumers only from the deterministic existing `allowedQueryKinds(consumerKind)` roster. Reject unsupported consumer kinds. Keep all restored consumers complete and no pass/consumer active. Restore `lastPassStamp` from the final completed query pass, or zero for an empty pass prefix; do not substitute a 36I latest pass that may include a prevented pass. Reuse the quote install simulation tick for query install state only when the same source cut proves it.
3. Issue a root-owned one-use permit bound to the exact quote/depth and nested query snapshots, source N and capture cut, CareerId, target model/book, target N+1, RESTORING state, and issuing thread. Issue/consume while no active-root lifecycle lock is held. Under target model lifecycle → `orderBookLock` → `OrderBook.engineLock`, fully construct and read back both owners before attaching either; attach both together or discard the entire detached candidate.
4. Reconcile bounded/activity/quote high-waters, query quote-source high-water, and the already-defined 36I pass/consumer/query-to-quote source joins. Preserve any existing `UNKNOWN`; fail closed on missing or contradictory required evidence.
5. Keep both owners in restore-only quarantine. Quote `currentSource()` returns `UNKNOWN`; quote append and normal capture reject. Query begin/append/complete, order-book query execution and normal capture reject. Only the dedicated restore readback route is allowed. Do not change source projections, 36J.1 quarantine, model install flag, or ordinary fresh-Career installs.

### Alternatives and Trade-offs

- Keeping only projections leaves no target runtime owners for a later continuation.
- Directly activating N+1 owners would misattribute N rows and the old snapshot schema cannot describe mixed-generation segments.
- A second detached shadow OrderBook would duplicate state ownership and make later reconciliation more complex.
- Restoring both actual owners and quarantining them advances reconstruction while preserving source truth; the cost is that this slice still cannot execute or prove cross-generation source identity.

### Migration

After target OrderBook core, bounded journal, 36J.1 projection/quarantined owner, and 36J.2 projections are ready, restore quote/depth plus query owners through one root → model → OrderBook permit chain. Read back every owner field and ordered row, then atomically attach both. Only private constructors/restore helpers, restore permits/coordinator, and documentation change; source DTO revisions remain unchanged.

### Compatibility

Active Career source behavior, immutable snapshots, Legacy/Sandbox, ordinary fresh-Career installation, public contracts, and storage format remain unchanged. The detached source projections stay generation N; target owners are N+1 but return only `UNKNOWN` for ordinary quote-source access until a later provenance/activation decision.

### Rollback and Reopen Triggers

Rollback removes only the new detached restore bridge/permits and discards the unpublished target; never edit source snapshots, live owners, journal, or committed transactions. Reopen before releasing either quarantine, enabling query/append/capture, treating a cross-generation link as `EXACT`, changing DTO revisions/retention/source rules, changing owner lifetime/lock order, publishing/sealing, enabling target execution, or enabling Career storage.

### Phase Limits and Verification Boundary

The child Phase covers only the paired owner reconstruction, exact same-cut reconciliation/readback, and restore-only route denial. It does not complete parent 36L-R AC4/AC6/AC9/AC11, cross-generation provenance, candidate sealing, storage, or playability. Required `UNKNOWN` receipts continue to block claims of exact continuation. Use one production compile and an independent Terra Max narrow review; do not add or run tests under current user direction. Empty/non-empty prefix runtime behavior, permit misuse/thread behavior, atomic attachment failure, lock interleavings, and target execution remain residuals.

## Addendum: E3B.36L-R.AC4 Detached Transaction and Player LIMIT History Restore

### Status

`ADOPTED_WITH_GATES` (2026-11-24). Restore these two history owners as separate child slices. Implement player LIMIT lifecycle history first; transaction journal restoration remains a later, independent slice.

### Context and Current-State Evidence

- The E3B.36L-R source candidate captures `CareerTransactionHistoryOwnerSnapshot` revision 1 and `CareerPlayerLimitOrderOwnerSnapshot` revision 1 inside its revision-2 LIMIT continuation cut. The detached restore sequence currently restores committed player trades, accounts, OrderBook, and other owners, but does not restore either transaction history or player LIMIT lifecycle history.
- `CareerPlayerLimitOrderHistoryOwner` owns events, intent/event high-waters, active-order mappings, and coverage; it has no restore seam. The source four-owner cut already checks active LIMIT metadata against the OrderBook and checks LIMIT FILL events against committed player trades.
- `CareerTransactionHistoryOwnerSnapshot` preserves transaction scalar values, both embedded `OrderValue`s, fills, and attribution. Existing `Transaction.restoreDetached` omits embedded orders/fills and reconstructs some transaction values; it cannot implement exact Career restoration.
- `OrderBook` and `Transaction` may share mutable `Order` references. Same `orderId`, sequence, and scalar values do not prove Java object identity: detached copies can preserve all those values while being distinct objects.

### Constraints

- Preserve the E3B.36L-R detached-only boundary, source generation N and target generation N+1, Career lifecycle locks, and existing target OrderBook/account restore order.
- Do not replay fills, submit/cancel orders, run callbacks, expose source objects, mutate source owners, or activate/seal/publish the target.
- Keep Legacy/Sandbox behavior and the existing general `Transaction.restoreDetached` behavior unchanged.
- Under user direction, do not add or run tests. Each child slice uses one production compile and an independent narrow source review.

### Decision

#### Slice 1 — Player LIMIT History

1. Restore the revision-2 `CareerPlayerLimitOrderContinuationOwnerSnapshot`, including revision-1 history and active-order metadata, after target accounts, OrderBook, and committed player trades have been restored.
2. Use a root/child one-use permit bound to the exact source frame, target model, source/target generation, and issuing thread. Require the target model to be in `RESTORING`, Career/day/symbol/stamps to match, and the bootstrap-created target LIMIT owner to be pristine with no prepared reservations.
3. Keep the target owner's own Career origin capability. Its final CareerId and `coverageStartTick` must be compatible with the source; never copy the source origin capability into the target.
4. Under existing root → model lifecycle → OrderBook lock order, reconcile the actual target active player LIMIT key set, side, adjusted price, original quantity, and fixed player roster with source active metadata and ACCEPTED events. Retain the source four-owner FILL-to-committed-trade validation.
5. Restore event order, exact intent/event high-waters, active mapping, and source coverage directly. Preserve legal sequence holes; do not synthesize events, sequences, or coverage. Read back all restored state before returning the detached candidate.
6. Any missing, contradictory, stale, replayed, foreign-thread, non-pristine, or mismatched value revokes permits and discards the entire detached candidate. `UNKNOWN`/`INCOMPLETE` is never upgraded.

#### Slice 2 — Transaction History

1. Preserve the revision-1 `CareerTransactionHistoryOwnerSnapshot`. In the same trusted source cut and engine-lock admission, add a private immutable identity sidecar that assigns groups with `IdentityHashMap` in transaction-journal FIFO order, including each transaction's buy and sell order and proof of `==` linkage to any active source-book order. No source object may escape the capture.
2. Rebuild one target `Order` per identity group. Reuse the target OrderBook's restored object only when the sidecar proves the source transaction order was that exact active-book object. Distinct groups remain distinct even when order keys and scalar values match. Reject mismatched group/order/book/participant/stamp evidence.
3. Rebind all trader, participant, and account references to the target Career's fixed roster. Do not retain source model, order, trader, or account references.
4. Add a dedicated restore-only `Transaction` factory that preserves all captured transaction, embedded order, and fill values, including timestamps, status, transaction type, market flag, and execution fields. Bind each Transaction's final clock to the target model's logical clock; set captured transaction/execution/fill timestamps through the restore-only path. Do not reuse `Transaction.restoreDetached` for this.
5. Restore the bounded TransactionJournal FIFO and attribution index insertion order independently, each retaining its 1,000-entry capacity. Do not infer a one-to-one relationship or regenerate attribution.
6. Preserve `UNKNOWN_UNPROVEN` and `INCOMPLETE` exactly. They do not alone reject a diagnostic candidate; known lost required rows or unresolved required object references do reject it.

### Alternatives and Trade-offs

- A single combined restore would unnecessarily block the independently verifiable LIMIT owner; keep the two slices separate.
- Reconstructing transaction order aliases from `(orderId, sequence)` and equal values is simpler but can merge distinct source objects and cause later fills to mutate historical transaction views.
- Reconstructing every embedded order as an independent copy loses source sharing between the active book and transaction history.
- The transaction identity sidecar adds private capture/restore complexity but keeps the existing revision-1 value DTO unchanged. Persisting this identity evidence later requires a separate versioned design.

### Migration and Compatibility

- The LIMIT slice consumes the already captured revision-2 continuation and installs the existing bootstrap-created target owner in place.
- The transaction slice adds only private same-cut identity evidence and a dedicated Career restore path. Neither slice changes storage schema, public query APIs, UI, Legacy/Sandbox, or general restore semantics.
- Completing either slice alone does not complete AC4/AC6, create a candidate seal, enable Career save/load, meet E3C durability, or establish playable continuation.

### Rollback and Reopen Triggers

Rollback removes only the relevant restore permit, bridge, factory, and sidecar, returning to a closed source-captured/target-unrestored state. Discard any partial detached candidate; preserve the live source and existing workspace changes.

Reopen this decision if writer closure or identity sharing changes; OrderBook, participant roster, lock order, owner coverage, transaction clock/timestamps, journal capacity/eviction, or LIMIT active-order mapping changes; the source cut cannot prove the required identity; or either slice is extended to persistence, publication, activation, or public API behavior.

### Phase Limits and Verification Boundary

The first child Phase may implement only revision-2 player LIMIT owner restoration, target active-order/trade reconciliation, one-use permits, and exact readback. It must not restore transaction history, change schema/API/UI/storage, execute/publish/seal the candidate, or claim AC4 complete. Use one production compile and independent narrow review; no tests under current user direction. Non-empty restoration, mismatch/failure injection, active-order runtime behavior, and lock interleavings remain unverified.

## Addendum: E3B.36L-R Private Diagnostic Seal

### Status

`ADOPTED_WITH_GATES` (2026-11-25, Architect decision). This narrowly reopens the private detached-candidate lifecycle to add `REBUILDING → SEALED_DIAGNOSTIC`. It does not authorize candidate execution, publication, Career storage, or playable continuation.

### Context and Current-State Evidence

- `CareerRestoreTarget.closeRestoreAuthorityAfterRebuild()` previously required only aggregate completion and that the shared-cut preview had run; it did not require `journalSharedCutGatePassed()`.
- Root restore permits already track a fixed issue/consume pair for every restore scope and reject revocation until all are consumed. The typed root aggregate separately checks the restored public-intelligence journal, PlayerResearch/lineage, close history, 36I projection, and 36J/anonymous activity projections.
- E3B.36L-R child slices have added target-side receipt reconciliation for the 36I projection and required 36J/Kevin/Retail/PlayerResearch/L1 links. `createCareerRestoreTarget()` still has no caller; source review is not evidence of a constructed or playable candidate.
- See [private restore target](../../StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java), [36L-R Phase](../implementation/PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md), and [diagnostic-seal Phase](../implementation/PHASE_3B_10_E3B_36L_R_DIAGNOSTIC_SEAL.md).

### Constraints

- Same trusted Career; source generation N at `AFTER_MARKET`; target generation N+1; same issuing thread; active-root lifecycle lock released before detached restore.
- Preserve the fixed 36K owner/revision manifest, owner-specific exact readbacks, existing lifecycle and lock order, and fail-closed required links.
- Preserve source aggregate `UNKNOWN_UNPROVEN` / `INCOMPLETE` classifications. A diagnostic seal is not permission to upgrade them or claim formal persistence completeness.
- Keep all detached 36J/G-06 mutable owners under restore-only quarantine. No target execution or exposure.

### Decision

1. Add a private irreversible transition `REBUILDING → SEALED_DIAGNOSTIC` to the detached restore target. It is a diagnostic lifecycle marker only.
2. Before sealing, require the typed root owner aggregate to be complete, every fixed root restore scope to have been issued and consumed, and `journalSharedCutGatePassed() == true`. The fixed scope accounting must accompany owner-specific readbacks; permit consumption alone is not readback evidence.
3. The gate maps parent AC1/4/6/8/9/11 to the existing fixed manifest and owner restore evidence. AC1 remains explicitly incomplete as a formal persistence manifest; AC4 depends on each owner readback; AC6 depends on exact required cross-owner joins; AC8 uses all-or-discard factory cleanup; AC9 preserves the no-route/quarantine boundary; AC11 uses the same-cut Kevin/36I reconciliation without running a tick.
4. Preserve valid non-required `UNKNOWN` / `INCOMPLETE` values as recorded. Any missing, unknown, or contradictory required link rejects the seal. A permitted `NO_REFERENCES` case follows its existing owner-specific empty-lane rule.
5. On the issuing thread, validate all gates while restore authority is still active; then revoke the root restore permit, revoke bootstrap origin, and only then mark the candidate sealed. A failure before return discards the entire detached candidate through the existing factory cleanup.
6. After sealing, no restore permit or restore mutation can be acquired. The candidate remains private and quarantined; only close/discard is allowed. Source root scheduler `running` and resume-after-pause values are retained only as a generation-bound detached future-publish intent; the intent is not applied and no scheduler is started. No storage, publication, scheduler, tick, order, transaction, callback, or external query route is added.
7. Use the existing fixed keys, snapshots, typed restore bridges and one-use scopes; do not introduce a public manifest DTO or change revisions for this diagnostic slice. The evidence does not complete parent AC1 or formal exact-continuation storage.

### Alternatives and Trade-offs

- Keeping only a “preview evaluated” bit lets failed shared-cut comparisons reach authority closure, so it is rejected.
- Sealing based only on the shared-cut boolean omits owner restoration evidence, so both aggregate completion and all fixed scope/readback closure are required.
- A public typed persistence manifest would broaden the contract and still would not establish durability; retain the private existing manifest for this diagnostic transition. The trade-off is that this seal remains static/private evidence rather than a persisted or runnable candidate.

### Migration and Compatibility

Change only private detached lifecycle checks, the fixed private readback evidence ledger, and typed readbacks inside existing owner restore boundaries. Live writers, Legacy/Sandbox, V1/V2, public APIs, snapshot revisions, schema, Career storage, and fresh-session behavior remain unchanged. No caller is added to the private target factory. If a required owner cannot be read back without changing its existing contract/lock boundary, keep seal gated and reopen the decision before widening scope.

### Rollback

Remove the diagnostic state/transition and its caller; discard the unpublished target. Preserve the active root, source snapshots, restore owners, and quarantine.

### Reopen Triggers

Reopen before releasing quarantine; adding any caller or public exposure; allowing storage/publication, scheduler/tick/order/transaction/callback/query; changing the fixed owner roster/revisions, owner provenance, lifecycle/lock order, or generation mapping; upgrading a required cross-generation reference to `EXACT`; or claiming formal persistence, exact-next-step, or playable continuation.

### Phase Restrictions

The child Phase may only close the fixed private owner/readback and same-cut gates, revoke restore authority, and mark the candidate `SEALED_DIAGNOSTIC`. Every required owner needs a typed target readback in its owning module; a consumed scope alone is insufficient. Use one production compile and independent narrow source review per grouped owner-readback slice; do not add or run tests under current user direction. Constructed candidate/failure-injection/thread/permit/lock behavior and target execution remain unverified.

## Addendum: E3B.36L-R Transaction Order Identity Evidence Versioning

### Status

`ADOPTED_WITH_GATES` (2026-12-01). This versions the transaction-order identity evidence already required by the private detached restore seam. It does not add a caller, execute or expose the target, enable storage/publication, or change `CareerStorageCapability`.

### Context and Current-State Evidence

- `CareerTransactionOrderIdentitySidecar` captures transaction buy/sell order identity groups in transaction FIFO order and identifies which groups alias active source OrderBook orders.
- The current slot-36 transaction-history codec serializes transaction and attribution values only. The 37-slot envelope currently rebinds the decoded transaction snapshot to the original in-memory sidecar, so its bytes do not independently contain this alias evidence.
- The existing E3B.36L-R transaction restore needs this evidence to preserve shared transaction-order objects and active-book aliases. The adopted E3B.36L-R ADR already requires exact identity semantics and states that persistence of the identity evidence needs a separate versioned design.

### Constraints

- Keep the exact 37 owner keys and outer Career envelope revision 1. Keep the transaction owner snapshot at revision 1; this decision versions only slot 36's envelope payload codec.
- Identity evidence is plain immutable value data. It cannot contain source `Order`, model, account, trader, callback, permit, or authority references.
- Decoding evidence must not grant restore authority. Existing source/target, thread, generation, lifecycle, owner-readback, and quarantine gates remain in force.
- No filesystem I/O, repository/slot integration, public API, candidate execution, publication, scheduler, callback, or Career capability change.

### Decision

1. Encode slot 36 as codec revision 2. Its payload contains the existing revision-1 transaction-history owner bytes plus an identity evidence section: transaction-position group IDs in FIFO buy/sell order, `groupCount`, and active OrderBook group IDs. The outer envelope remains revision 1 and the fixed 37-slot manifest is unchanged.
2. Group IDs are dense, non-negative, and assigned by first appearance in the transaction-position vector. The vector has exactly two positions per transaction. Active group IDs are strictly ascending in the wire representation and form a subset of present groups. Equal values or order IDs never merge distinct groups.
3. Decode strictly bounds every length/count, rejects unsupported payload revisions, malformed group vectors, inconsistent owner identity/stamp, unsorted/duplicate active groups, trailing bytes, and non-canonical encodings. Re-encode the complete slot-36 value and require byte equality.
4. After exact outer-stamp/manifest validation, construct the private restore sidecar from the decoded owner snapshot and decoded evidence. Do not rebind the source sidecar. Existing target restore then reconciles these groups against the decoded target OrderBook under its current permits and lock order.
5. Slot-36 revision-1 payloads lack identity evidence and cannot be used for exact detached restore; reject them for this route. No silent inference or migration from order ID/equal values is allowed. Current envelope data is diagnostic/in-memory only, so there is no persisted-user migration.
6. Keep this payload slice independent of the later controlled-candidate caller, execution, source-free bootstrap proof, formal storage, and publish authority. Successful byte round-trip does not establish full continuation or playability.

### Alternatives and Trade-offs

- Retaining the private sidecar and rebinding from the live source is smaller but leaves the payload insufficient to reconstruct its order aliases independently.
- Inferring identity from order IDs or equal values can merge distinct Java objects and change later transaction/order behavior.
- Adding a 38th owner or changing the outer envelope revision would expand the fixed manifest. Versioning only slot 36 preserves the agreed owner roster at the cost of an explicit per-slot revision allowlist.

### Migration and Compatibility

V1/V2 saves and the transaction owner DTO revision 1 remain unchanged. The current non-persisted 36L envelope with slot-36 revision 1 is not upgraded and is rejected by exact restore. New Career envelope writes use slot-36 revision 2; all other slots stay revision 1.

### Rollback

Remove the slot-36 revision-2 payload/dispatch and decoded-evidence installation, then discard any detached candidate. Preserve the live root, existing transaction snapshots, V1/V2 saves, and `CareerStorageCapability.UNSUPPORTED`.

### Reopen Triggers and Remaining Gates

Reopen this decision if the transaction journal's order identity semantics, OrderBook aliasing, fixed manifest, slot revision map, source trust boundary, or target reconstruction contract changes. Source-free bootstrap/authority, remaining shared-reference reconciliation, controlled candidate execution, E3C strict durability, close checkpoints, Career save/load, and formal publish remain separate gates.

### Phase Restriction

Implement only the slot-36 revision-2 value payload and its detached-input installation. Use one production compile and a narrow independent source review; do not add or run tests under current user direction. Malformed/non-empty runtime behavior remains dynamically unverified. No caller, execution, storage, or playability claim is authorized by this addendum.

## Addendum: E3B.36L-R Bytes-Decoded Bootstrap Metadata

### Status

`ADOPTED_WITH_GATES` (2026-12-01). This reopens only the outer Career envelope revision to carry bootstrap metadata needed by a future bytes-decoded restore path. It does not authorize source-free candidate restoration, caller activation, storage, publication, or playability.

### Context and Current-State Evidence

- The current revision-1 envelope stores the AFTER_MARKET capture stamp and 37 typed owner slots, but not the original signed `randomSeed`, the trusted factory's tick-zero bootstrap baseline, or the captured EventFacts source-route state.
- `CareerBootstrapContinuityEvidence` is created only under the trusted Career origin capability while the root lock is held. The raw candidate constructor uses it to classify bootstrap coverage as `TRUSTED_FACTORY_PRE_TICK_BASELINE` and rechecks research evidence against the live notebook/journal.
- A decoder can validate bytes and values; it cannot infer that a file historically came from a trusted factory. Existing detached restore permits are bound to the active source root and raw frame. They must not be issued from bytes alone.

### Constraints

- Preserve the 37 owner keys and slot-36 revision-2 transaction identity payload. V1/V2 formats and Legacy/Sandbox remain unchanged.
- Keep bytes-decoded metadata explicitly unverified as to historical source. It cannot upgrade `BootstrapCoverage`, source route coverage, or `CareerStorageCapability`.
- Existing trusted live-origin checks, source-bound permits, and raw-frame constructor remain unchanged.
- No disk I/O, repository/slot route, source-free candidate authority, candidate return/seal/execution, quarantine release, publication, callback, scheduler, or public API.

### Decision

1. Upgrade the outer Career typed envelope to revision 2. Keep its exact ordered 37-slot owner manifest and per-slot revisions; add one fixed bootstrap metadata section before the owner payload table.
2. Capture the original signed `long randomSeed` on the existing trusted `createCareer(randomSeed, clock)` path and retain it in the private bootstrap evidence. Do not read the Career-blocked model seed getter or substitute a guessed seed.
3. Store the tick-zero bootstrap identity/stamp values (CareerId, source generation, day, phase, trading ticks, phase epoch, simulation tick 0, symbol), the original seed, and the captured EventFacts source-route boolean. Require CareerId/generation/symbol consistency with the envelope AFTER_MARKET stamp; reject invalid phase/enums, negative counters/epochs, nonzero bootstrap tick, malformed boolean, unsupported revision, and trailing bytes.
4. During same-root round-trip installation, compare every decoded metadata value with the original private trusted capture before installing decoded owner state. A mismatch discards the candidate.
5. `CareerTypedEnvelopeBinaryCodec.decode` returns immutable value data only. Its fields are assertions about capture contents, not proof of source authority. A future source-free restore must use a separate bytes-decoded cut and one-use authority that can mutate only an isolated `RESTORING` target; it must never reuse the trusted raw-frame constructor or issue authority to an active root.
6. Research and EventFacts classifications that require the live notebook/journal remain unverified when decoding from bytes. Until their DTO-only reconciliation is implemented, keep them UNKNOWN/incomplete and do not seal or publish a partial target.

### Alternatives and Trade-offs

- Keeping the revision-1 envelope prevents it from carrying the data needed for source-free construction.
- Treating a stored `TRUSTED_FACTORY` flag, tick-zero stamp, checksum, or route boolean as historical authority is rejected because those bytes do not prove who created them.
- Reading a default or current model seed can change future RNG behavior; preserve the actual signed seed captured by the trusted factory.

### Migration and Compatibility

The non-persisted revision-1 Career envelope is not automatically migrated and remains unsuitable for detached exact restore. New in-memory Career envelope data uses outer revision 2, the same 37 slots, and slot-36 payload revision 2. V1/V2 save formats do not change. No user save migration is required because Career persistence is not enabled.

### Rollback and Reopen Triggers

Rollback removes revision-2 bootstrap metadata/capture and returns the Career envelope to its prior in-memory-only state; discard decoded cuts/candidates and leave active roots untouched. Reopen before adding source-free restore authority, changing trusted-origin classification, allowing partial targets to escape, enabling disk I/O, or publishing/activating a Career candidate.

### Remaining Gates and Phase Restriction

This metadata slice does not make the envelope a trusted save, does not establish full all-owner completeness or source-free permit issuance, and does not enable playable restore. E3C strict durability, close checkpoints, all-owner/cross-reference reconciliation, generation rebinding, controlled candidate lifecycle, and Career publish remain separate gates. Implement only the revision-2 metadata value/capture/readback slice; use one production compile and narrow independent review, with no tests under current user direction.

## Addendum: E3B.36L-R Bytes-Decoded Isolated Identity/Day and RNG Restore

### Status

`ADOPTED_WITH_GATES` (2026-12-01). This reopens only the private detached restore authority boundary for a source-free, two-owner diagnostic restore. It does not authorize full Career reconstruction, save/load, target return, execution, publication, or playability.

### Context and Current-State Evidence

- The revision-2 envelope now carries the signed seed, tick-zero bootstrap values, EventFacts route assertion, and the fixed 37-owner manifest. Decoding still yields values, not historical source authority.
- Existing RNG and identity/day child permits are bound to the live-root `CareerDetachedRestorePermit` and an existing `CareerRestoreTarget`; the raw-frame constructor assigns trusted-factory bootstrap coverage and cannot be reused for bytes-only input.
- `StockMarketModel` already has permit-protected RNG and identity/day restore methods with exact owner readback.
- E4.12 stores a root `careerCollapseOutcome` plus model/account ended latches. These are not present in the 37-owner envelope; absence must never be treated as evidence that a Career is active.

### Constraints

- Preserve the revision-2 Career envelope, the exact 37 owner slots, slot 36 revision 2, all V1/V2 formats, and Legacy/Sandbox behavior.
- Keep the current live-root trusted-origin checks and source-bound permit semantics unchanged.
- The bytes-only path may use only identity/day and RNG. It must not read a live root, raw frame, notebook, journal, caller-supplied model, clock, or callback.
- Do not issue a public API or disk I/O, and do not return, seal, execute, schedule, publish, or unquarantine a partial candidate.
- Treat decoded `TRUSTED_FACTORY` and EventFacts route values as format data only. They cannot establish trusted lineage, bootstrap coverage, research closure, or EventFacts source closure.

### Decision

1. Add a private immutable decoded cut and a distinct one-use bytes-only authority. The authority is bound to the exact decoded envelope, CareerId, source generation, target generation, isolated `RESTORING` model, and issuing thread.
2. Accept only bytes. Enforce the existing envelope size cap, make a defensive copy, decode all 37 slots, canonical re-encode, and require byte equality before creating a target.
3. Cross-check the envelope/bootstrap stamp with the identity/day owner and shared cut values. Cross-check RNG only against values its DTO actually carries: CareerId, generation, day, phase, and logical tick. Do not invent RNG phaseEpoch or symbol fields.
4. Create the isolated model using the decoded seed and identity/day clock epoch and zone. Compute target generation with `Math.addExact(sourceGeneration, 1)`; overflow fails closed.
5. Use private sealed two-owner target/scope interfaces to adapt the existing typed child permits. Reuse the existing identity/day and RNG restore methods and exact readback. Other owner permits are not delegated to this path. Root/current-slot/source-frame/generation/thread checks on the live-root path remain intact.
6. Never return a candidate or a handle that can access it. On success or failure revoke every child, root, and bootstrap authority and close the target. A cleanup failure is reported as failure. Root pacing values remain data; no scheduler is started.
7. Keep source, EventFacts, research, and Collapse status `UNKNOWN`/incomplete where the decoded owners do not prove them. In particular, missing Collapse fields must not be interpreted as “not collapsed.” Before any future Career publish, require either trusted evidence that the source is non-terminal or complete persistence/restoration of the terminal outcome and model/account latches. The latter is required to preserve a collapsed Career as read-only across processes.

### Alternatives and Trade-offs

- Reusing the trusted raw frame is rejected because it promotes bytes with unverified origin to trusted bootstrap coverage.
- Reimplementing model mutations is rejected because parallel restore logic can diverge from the existing typed restore and readback behavior.
- Restoring all owners in one step is deferred because cross-owner research, source receipts, terminal state, and generation references remain open. This two-owner slice establishes a reusable source-free seam but is not a playable restore.

### Migration and Compatibility

No persisted Career envelope exists, so no user save migration is required. Preserve outer revision 2, all 37 keys, slot 36 revision 2, V1/V2 save formats, and Legacy/Sandbox behavior. Add no player-facing API and no storage route.

### Rollback

Remove only the bytes-only coordinator, authority, and two-owner adapter. Discard every unpublished candidate. Preserve active roots, live-root source-bound restoration, existing saves, and `CareerStorageCapability.UNSUPPORTED`.

### Reopen Triggers

Reopen before allowing a partial target to escape, adding another owner, changing source-trust classification, generation mapping, lock order, or schema, enabling disk I/O, releasing quarantine, or publishing/activating a Career candidate.

### Prohibited Claims and Remaining Gates

This slice cannot claim historical `TRUSTED_FACTORY` provenance, full restore, exact continuation, strict durability, or playability. It performs no tick, matching, callback, scheduler work, Career save/load, or publication. Full owner and reference reconciliation, terminal Collapse continuation, quarantine release, Career publication, E3C strict storage, and durable close checkpoints remain required before a restartable Career is playable.

## Addendum: E3B.36L-R Career Terminal-State Envelope

### Status

`ADOPTED_WITH_GATES` (2026-12-01). This fixes the typed Career envelope contract for terminal-state capture and byte decoding only. It does not enable Career storage, full restoration, candidate publication, or playability.

### Context and Current-State Evidence

- E3B.36L-R currently decodes Career envelope bytes and restores only identity/day and RNG into an isolated candidate that is immediately destroyed.
- E4.12 stores `careerCollapseOutcome` at the session root, while ended latches are independently held by `StockMarketModel` and `CareerAccountMutationGate`. None is represented in the fixed 37-owner envelope.
- `AFTER_MARKET` and low asset value do not prove that a player chose to end Career; an eligible player may continue. Missing bytes therefore cannot mean `OPEN`.
- The existing envelope is revision 2 with a fixed ordered 37-owner manifest; slot 36 carries the adopted revision-2 transaction identity payload.
- Existing terminal lifecycle rules retain read-only queries after Collapse while rejecting gameplay, account, scheduler, and next-day writes.

### Constraints

- Keep the 37 owner keys, their order, each owner revision, and slot-36 revision 2 unchanged.
- Capture terminal state from the real root, model, and account under the established root → model → book → account lock order.
- Preserve Collapse's committed outcome and ended latches. Do not revalue assets, rerun eligibility, or emit a second Collapse event during capture or restore.
- Byte decoding and canonical re-encoding prove structural consistency only; they do not prove historical source authority, durable storage, or safe publication.
- Existing source trust, G-06, News, owner reconciliation, quarantine, E3C durability, and Career publication gates remain in force.

### Decision

1. Upgrade the private Career typed envelope outer format to revision 3 and add a root-owned typed terminal section. Preserve the exact existing 37-owner manifest and slot-36 revision 2.
2. At one capture cut, read the committed root outcome and both model/account ended latches:
   - `OPEN` requires no committed root outcome and both ended latches false.
   - `COLLAPSED` requires a complete committed `COLLAPSED` outcome and both ended latches true.
   - Missing, contradictory, or unsupported combinations fail closed. Never infer `OPEN` from absent fields, assets, or market phase.
3. Encode and decode the complete committed Collapse outcome without revaluation, eligibility checks, or new events. Retain its source generation as provenance data; any later restored runtime outcome must bind to the target generation while preserving the remaining outcome values.
4. Use the existing bytes-decoded path for structural/canonical validation only. The current two-owner candidate remains private and is destroyed after diagnostics; no partial candidate can escape.
5. Only after the terminal section is established may later phases connect the other 35 owner restore adapters. A future candidate may receive terminal latches only after all owner restoration and cross-owner gates pass. `OPEN` may become an operational Career and `COLLAPSED` a read-only Career only after all trust, exact-continuation, durability, and publication gates pass.

### Alternatives and Trade-offs

- Restoring the other 35 owners first leaves an ambiguous terminal state and would force a schema change before publication; establish the terminal section first.
- Adding a 38th owner changes the fixed owner manifest; use a root-owned envelope section to preserve the existing owner indexes.
- Inferring terminal status from `AFTER_MARKET`, low assets, or missing state confuses an eligible Career that continued with one that ended; reject inference and validate all three state owners.

### Migration and Compatibility

No formal Career disk envelope has been published. The revision-2 internal envelope is explicitly rejected by this route and is never interpreted as `OPEN`; V1/V2 save formats and Legacy/Sandbox behavior remain unchanged. Revision 3 only preserves terminal state captured after this change and cannot reconstruct earlier unsaved Collapse outcomes.

### Rollback

Remove or disable the private revision-3 terminal section path while retaining `CareerStorageCapability.UNSUPPORTED` and all existing publication gates. If revision-3 data is later written as a formal save, rollback must retain a reader or provide an explicit migration rather than silently downgrade it.

### Reopen Triggers

Reopen before publishing an operational or read-only root, enabling formal Career disk storage, changing Collapse outcome or generation semantics, consuming a pre-revision-3 Career envelope, changing the 37-owner manifest, or relaxing the source-trust/durability/continuation gates.

### Phase Restrictions

The child Phase may implement same-cut source capture, revision-3 terminal-section encode/decode, and structural validation through the existing diagnostic bytes path. It must not connect the remaining 35 owners, return or publish any candidate, enable Career save/load, or claim full restore/playability. Validate real-source `OPEN` and `COLLAPSED` round-trips plus contradictory/missing-state rejection; keep malformed/unknown versions fail-closed. Production compile and one focused round-trip/contradiction check are sufficient for this slice; do not expand into broad tests.

## Addendum: E3B.36L-R Detached Terminal-State Restore

### Status

`ADOPTED_WITH_GATES` (2026-12-02). This authorizes only private source-bound installation and readback of the existing revision-3 terminal section in the detached `CareerRestoreTarget`. It does not enable Career storage, return/publish a candidate, start a scheduler, or claim playable continuation. The existing all-owner and AC6 gates remain mandatory.

### Context and Current-State Evidence

- The revision-3 envelope captures an `OPEN` or `COLLAPSED` root-owned terminal section at source generation N. The fixed 37-owner manifest is unchanged.
- `CareerCollapseOutcome` retains CareerId, generation, day, simulation tick, portfolio value, and status. For a committed Collapse, the active source root, model, and account mutation gate must agree at capture.
- `CareerRestoreTarget` reconstructs owners into an isolated model at target generation N+1. Its existing diagnostic seal requires the complete owner aggregate, all fixed target readbacks, exact envelope round-trip, and the required shared-cut/receipt links. It has no public candidate-return or publication path.
- The terminal envelope Phase intentionally kept decoded terminal bytes as assertions and did not install ended latches. E4.12's existing live root permit cannot be reused for a detached model.

### Constraints

- Restore only from the exact terminal section in the source-bound revision-3 envelope already bound to the same CareerId/source cut and exact byte round-trip. Bytes-only diagnostics, `TRUSTED_FACTORY` markers, phase, or asset value are not source authority.
- Preserve all existing AC4 owner readbacks, root-scope closure, AC6 required cross-owner gates, terminal validation, candidate quarantine, and all-or-discard cleanup. Unknown or incomplete mandatory links remain closed.
- Keep E4.12's outcome semantics. Never revalue assets, rerun eligibility, or emit another end event.
- The source outcome's generation N remains immutable provenance. The detached target's runtime outcome is a distinct value rebased only to generation N+1; CareerId, day, simulation tick, status, and portfolio raw bits remain identical.
- Keep terminal restore private and one-use. Do not add a general model/account mutation API or borrow a live-root permit for the target.

### Decision

1. Run terminal installation only after all owner scopes and readbacks are complete, the root aggregate is complete, the revision-3 envelope round-trip matches the same source stamp, and the existing required shared-cut gate has passed. Do not weaken or replace any of these checks.
2. Validate the decoded terminal section against the exact source stamp and source terminal outcome/latches. `OPEN` requires no source outcome and both source latches false. `COLLAPSED` requires a complete matching `COLLAPSED` outcome and both source latches true; `NOT_ELIGIBLE`, missing, contradictory, and unsupported states fail closed.
3. For `OPEN`, require the fresh target's outcome to be absent and both candidate latches false, then record explicit terminal readback evidence. Do not infer OPEN from an unprocessed target.
4. For `COLLAPSED`, additionally require the target's restored AFTER_MARKET day and close summary to match the source outcome and require no working orders, unresolved close state, or nonzero resume intent. Issue a terminal-only child bound to the exact source section/cut, target/model, thread, CareerId, and N→N+1 generations. Under the model lifecycle lock, the restore-only model seam sets the irreversible account-ended latch before the model-ended latch. Only after both succeed does the private target store a new `CareerCollapseOutcome` at N+1. Then read back all three target values and relevant terminal pacing/close state exactly.
5. Install and verify terminal state before the existing diagnostic seal. If any precondition, child consumption, mutation, or readback fails, do not mark terminal evidence and discard the entire isolated candidate; never attempt to reverse an irreversible account latch or mutate the active source.
6. Revoke terminal/root/bootstrap authority during existing successful seal or failure cleanup. The target stays private, sealed for diagnostics only, and disposable. No tick, scheduler, transaction, callback, I/O, storage, or publication route is added.

### Alternatives and Trade-offs

- Reusing `latchCareerGameplayEndedFromRoot` is rejected because it requires a live active-root permit and would impersonate that authority for a detached candidate.
- Treating a missing terminal section as OPEN, inferring Collapse from low assets/AFTER_MARKET, or installing only the model/account flags without a root-owned target outcome is rejected because it can reopen an ended Career or produce contradictory read-only state.
- Installing before owner/readback and AC6 completion is rejected because terminal state would be attached to an unverified target. Installing after the target is sealed is also rejected because it would invalidate fixed readback evidence.
- The narrow child and terminal readback add private checks; they preserve the existing manifest, wire format, E4.12 values, and source-bound authority boundary.

### Migration, Compatibility, Rollback, and Reopen Triggers

No envelope/schema/owner revision, public API, or gameplay value changes. Revision 2 remains rejected and is never treated as OPEN. Legacy/Sandbox and active-root E4.12 behavior remain unchanged. Rollback removes only detached terminal installation/readback and discards candidates; retain the revision-3 reader. Reopen before changing the outcome fields, source/target generation policy, close/latch semantics, lock order, candidate quarantine, storage, or publication boundary.

### Phase Restrictions

The child Phase may add only the private terminal authority, candidate model/account restore seam, exact readback, and pre-seal ordering. It must require the existing full AC4/AC6 gate; it may not declare those parent gates complete merely because diagnostic bytes restore succeeds. Career storage remains `UNSUPPORTED`; formal save/load, candidate return/publication, scheduler/tick, and UI remain out of scope. Under the user's current direction, add/run no tests; production compile and one independent narrow review are the evidence for this bounded source change, with actual OPEN/COLLAPSED runtime round-trips retained as explicit unverified risk.

### Implementation Evidence (2026-12-02)

The detached terminal restore is implemented in `GameSessionRuntime.createCareerRestoreTarget(...)` and the fixed-purpose restore/readback seam in `StockMarketModel`. Final production compile exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. No tests were added or run. Runtime OPEN/COLLAPSED round-trips, failure injection, permit misuse, and lock interleavings remain unverified; AC4/AC6, storage, save/load, publication, and playable continuation remain open.

## Addendum: E3B.36L-R Bytes Quote and Analytics Owners

### Status

`ADOPTED_WITH_GATES` (2026-12-01). This extends the private bytes-decoded diagnostic restore by exactly two paired owners, slots 14 and 15. It does not authorize any other owner restore, candidate return, execution, publication, storage, or playability.

### Context and Current-State Evidence

- The revision-3 envelope now decodes the terminal section and all 37 typed owners; the source-free candidate currently restores identity/day and RNG only, then is destroyed.
- The trusted source-bound factory restores in this order: identity/day → quote and analytics → RNG. Quote and analytics are restored atomically through one child permit and one model restore method.
- The existing child permit validates source-bound Career identity, generation, stamp, and original owner snapshots. The model restore method validates the paired snapshots and reads back the target raw state.
- The current source-free authority/target abstractions are private and intentionally permit only identity/day and RNG.

### Constraints

- The bytes-only capability may access only slot 14 model analytics and slot 15 stock quote, together as one joint scope.
- Do not construct a fake trusted source frame or issue a source-bound permit from bytes. Do not weaken any existing active-root, source snapshot, thread, generation, or readback check.
- Preserve the public child permit classes, method signatures, envelope schema, owner order, slot revisions, and Career terminal semantics.
- The target remains isolated in `RESTORING`; the terminal section is decoded but does not install latches or change candidate lifecycle.
- Revoke every child/root/bootstrap authority and close/destroy the target on success or failure. No candidate, storage route, execution route, or publish route may escape.

### Decision

1. Add private sealed target and authority abstractions for the paired quote/analytics child permit. The existing source-bound authority and the bytes-decoded authority implement the same private contract; the public permit class and `StockMarketModel` restore signature remain unchanged.
2. The bytes authority may issue the paired scope only from analytics and quote DTOs decoded from the exact canonical revision-3 envelope cut, bound to its CareerId, source/target generations, stamp, target model, and issuing thread.
3. Maintain restore order: identity/day, paired quote/analytics, then RNG. The paired restore reuses the existing model method, target identity/stamp checks, joint mutation, and complete raw-state readback.
4. Require that analytics and quote DTO identities and stamps agree with each other and with the envelope/shared cut. Any mismatch, replay, wrong-thread use, wrong-target use, or repeated consumption fails closed.
5. Keep terminal outcome and model/account ended latches as decoded values only. Continue to revoke all authority and destroy the target after the diagnostic restore, regardless of outcome.

### Alternatives and Trade-offs

- Reusing a source-bound permit for byte input or fabricating a raw source frame would mix source authority with untrusted byte assertions; reject both.
- Adding new public restore APIs or changing the public permit signatures is unnecessary and expands the contract; use a private adapter instead.
- Restoring each member separately would weaken the existing paired atomicity; retain the single joint quote/analytics scope.
- The private adapter adds a small internal delegation layer but preserves the proven source-bound path and same-cut semantics.

### Migration and Compatibility

No wire schema, owner order, payload revision, public API, V1/V2 format, terminal contract, or existing source-bound behavior changes. No persisted Career save exists, so no user save migration is needed. Career storage remains unsupported.

### Rollback

Remove the bytes quote/analytics branch and its private authority/target adapter, returning the diagnostic path to identity/day plus RNG only. Preserve the source-bound factory path, envelope revision 3, terminal section, and all storage/publication gates.

### Reopen Triggers

Reopen before adding any additional owner, returning or executing a candidate, changing public permit or model method signatures, modifying source-bound checks, enabling storage/publication, or applying terminal latches. Further owner groups require their own explicit Phase and review.

### Phase Restrictions

The child Phase may authorize only slots 14 and 15 as one pair. It must reuse the existing public permit and model restore contracts, preserve the identity → pair → RNG sequence, and close/destroy the isolated target on every outcome. It must not install the terminal section, connect other owners, enable storage, or claim continuation/playability. Production compile and an independent narrow source review are required; no broad tests are added under the current user direction.

## Addendum: E3B.36L-R Bytes Participant Accounts and OrderBook

### Status

Adopted for the bounded diagnostic restore Phase on 2026-12-01. It adds no gameplay value or public contract.

### Context and Current State Evidence

The revision-3 bytes diagnostic currently restores identity/day → quote and analytics → RNG, then destroys its isolated candidate. This addendum authorizes only the next joint core batch: zero-based slot 5 (`CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER`) and slot 6 (`CAREER_ORDER_BOOK/CAREER_ORDER_BOOK`). The existing source-bound restore already restores accounts before OrderBook and has participant-ledger and full book readback (`GameSessionRuntime.java`, `StockMarketModel.java`, `UserAccount.java`, and `OrderBook.java`).

Career orders are DAY orders. E2 cancels all remaining DAY orders before a valid `AFTER_MARKET` state, and Career does not support overnight GTC orders. Therefore every valid `AFTER_MARKET` owner cut, whether its terminal section is `OPEN` or `COLLAPSED`, must have an empty working OrderBook and zero frozen cash and share reservations.

### Constraints

- Preserve envelope revision 3, the fixed ordered 37-owner manifest, all owner codec revisions, public permit/model method signatures, existing lock order, and existing source-bound checks.
- The bytes authority must not construct a fake source frame or issue a source-bound permit from byte assertions. Canonical bytes establish structural/value consistency only, not historical source trust.
- Slot 5 and slot 6 must agree with each other and the envelope capture cut on CareerId, source generation, day, phase, trading ticks, phase epoch, and simulation tick. These DTOs contain no symbol field; do not infer one.
- An accepted `AFTER_MARKET` cut must describe no working orders and zero frozen cash/share reservations. Keep the original OrderBook allocator high-water and matching configuration even when the active book is empty.
- A decoded `COLLAPSED` terminal section must match the same capture stamp. This Phase must not install terminal outcome or ended latches.
- The target remains private and `RESTORING`; all outcomes revoke authority and destroy it. Per-account writes may partially mutate the isolated target before failure, so the guarantee is all-or-discard at the candidate boundary, not transactional rollback inside the target.

### Decision

1. Extend the existing private diagnostic target/authority to read slots 5 and 6 from the exact canonical revision-3 cut and issue single-use account and OrderBook child scopes bound to that cut, target, and issuing thread. Keep all public APIs unchanged.
2. Validate both DTO identities and stamps against the envelope/shared cut. Before mutating the target, validate the `AFTER_MARKET` empty-book and zero-reservation requirements and their same-cut account/book relationship. Any non-empty or contradictory value fails closed.
3. Preserve this restore order: identity/day → quote/analytics pair → RNG → participant accounts → OrderBook. Restore all 37 roster accounts and read back each raw ledger state, audit sequence, and tail before issuing the paired OrderBook scope.
4. Restore the OrderBook against the exact decoded account DTO. Read back active orders, FIFO/index state, allocator high-water, matching configuration, and reservation correspondence. Do not reset allocator or matching configuration merely because the valid active book is empty.
5. On success or any failure, revoke all child/root/bootstrap authorities and close/destroy the target. No candidate, storage, execution, scheduler, callback, or publish capability may escape.

### Alternatives and Trade-offs

- Restoring accounts without the OrderBook would defer the core frozen-asset/reservation consistency boundary; handle both owners in the same bounded Phase.
- Fabricating a trusted source frame or reusing source-bound permits would turn untrusted bytes into source authority; reject both.
- Adding public restore methods, changing lock order, or changing the envelope would expand contracts without need; reuse the existing model restore methods and private adapter.
- Although valid `AFTER_MARKET` books are empty, restoring their allocator high-water and matching configuration preserves exact state rather than synthesizing defaults.

### Migration and Compatibility

No wire schema, owner order, codec revision, public signature, legacy mode, source-bound behavior, or E4.12 rule changes. There is no formal Career disk save to migrate. `CareerStorageCapability` remains `UNSUPPORTED`.

### Rollback

Remove the bytes-only slot-5/slot-6 branch and private authority delegation, returning to the existing four-owner diagnostic restore followed by immediate target destruction. Preserve source-bound restore, revision-3 envelope/terminal section, and storage/publication gates.

### Reopen Triggers

Reopen before adding other owners, allowing any candidate to escape or execute, installing terminal latches, enabling formal storage or publication, changing DAY/overnight-order rules, changing the roster or public permit contracts, or changing lock order/source-bound checks.

### Phase Restrictions

The child Phase may restore only slot 5 accounts and slot 6 OrderBook. It must use valid `AFTER_MARKET` empty-book/zero-reservation cuts, reject controlled contradictory DTOs, preserve all existing trust and isolation gates, and never claim playable continuation. Build and one focused verification are sufficient; no broad suite is required. Remaining owners, full shared-cut/history reconciliation, terminal-latch restore, trusted-source proof, exact continuation, strict durability, and publication remain separate gates.

## Addendum: E3B.36L-R Bytes Bounded Activity and 36J.1 History

### Status

Adopted for the next bounded diagnostic restore Phase on 2026-12-01. It adds no gameplay values or public contracts.

### Context and Current State Evidence

The revision-3 bytes diagnostic code is now wired to restore identity/day → quote and analytics → RNG → participant accounts → OrderBook before unconditional candidate disposal; dynamic restore/cleanup behavior remains unverified. The existing source-bound factory next restores zero-based slot 13 bounded market activity, establishes a slot-8 36J.1 history projection, then installs the quarantined mutable slot-8 owner. The existing bounded-source check also depends on slot 8 history and slot 9 quote/depth values. The current source path validates this relationship before mutable restore (`GameSessionRuntime.java` around the existing bounded activity checks); model/book methods provide bounded, projection, and quarantined-owner state readback.

### Constraints

- This addendum authorizes restoration only of slot 13 and slot 8. Slot 9 is decoded for cross-checking only; it is not restored.
- Preserve revision 3, the fixed 37-slot manifest, owner payload revisions, public permit/model signatures, source-bound `ACTIVE`-root checks, and lock order.
- Keep the candidate private and `RESTORING`. The slot-8 mutable owner remains restore-only quarantined, and the model installed flag stays false.
- Never create a trusted raw frame, install terminal latches, start ticks/callbacks, execute, return, or publish the candidate.
- This is byte-to-byte value consistency only. It does not establish historical source trust, complete shared-cut provenance, or any `UNKNOWN` reference coverage. Preserve `UNKNOWN` as `UNKNOWN`.

### Decision

1. Decode slots 13, 8, and 9 from the exact canonical revision-3 cut. Compare only fields actually present in each DTO against the envelope identity/stamp (CareerId, source generation, day, phase, trading ticks, phase epoch, simulation tick); compare slot-15 quote symbol only where the relevant owner carries it.
2. Reuse the existing bounded-source contract: slot-8 source high-water and owner high-water equal slot-13 latest sequence; baseline is not after latest; slot-8 post-baseline prefix is contiguous; slot-13 retained post-baseline events match slot 8 by sequence and complete value; slot-9 baseline activity sequence equals slot-8 baseline and its activity high-water equals slot-13 latest. Slot 8 and slot 9 must satisfy their existing `POST_INSTALL_PREFIX`, `COMPLETE`, and zero-pending requirements. Do not synthesize pre-baseline source links.
3. After successful OrderBook readback, restore slot 13 through one one-use child scope and read back bounded FIFO and counters. Next establish and read back the slot-8 private immutable source-N/target-N+1 projection, then use a separate child scope to install/read back the quarantined mutable slot-8 owner. Slot 9 mutable quote/depth/query is not installed or marked restored.
4. Use private sealed authority/target delegation for source-bound and bytes branches. The bytes branch binds only canonical DTOs, target, issuing thread, N/N+1 generations, and one-use children. If projection needs a stamp, use a private value adapter held only by the bytes target; it is not source proof and cannot mint a `CareerDetachedRestorePermit`. Partial owner aggregates must never be marked complete.
5. Revoke child/root/bootstrap authority on every outcome. Closing the bytes target must clear its projection/aggregate state and then close the model; no target or handle may escape.

### Alternatives and Trade-offs

- Restoring bounded slot 13 without validating slots 8 and 9 would weaken the existing source contract; reject it.
- Restoring slot 9 mutable/query state in the same Phase adds a larger paired dependency group; defer it.
- Full shared reconciliation cannot replace this Phase because the required target owners are not installed yet. A private projection adapter adds limited internal work but avoids a new public API.

### Migration and Compatibility

No schema, wire, revision, source-bound behavior, or legacy-mode changes. There is no formal Career disk save to migrate.

### Rollback

Remove the bytes-only slot-13/slot-8 branches and private projection support, returning to the existing account/OrderBook isolated restore. Preserve the source-bound path, terminal section, and `CareerStorageCapability.UNSUPPORTED`.

### Reopen Triggers

Reopen before adding slot-9 mutable/query restoration or any other owner, weakening quarantine/source-bound checks, changing public contracts/wire/lock order, allowing candidate escape/execution, installing terminal latches, or enabling formal storage/publication.

### Phase Restrictions

The child Phase may restore only slots 13 and 8; slot 9 is cross-check-only. It must preserve exact owner values, same-cut/high-water/event correspondence, generation rebind and readback; reject mismatches; retain `UNKNOWN`; and clear projection/candidate on success or failure. No full shared-cut, trusted source, exact-continuation, durability, publication, or playability claim is authorized. A focused consistency/mismatch verification is sufficient; do not expand into a broad suite.

## Addendum: E3B.36L-R Bytes 36J.2 Quote/Depth and Nested Query

### Status

Adopted for the next bounded diagnostic restore Phase on 2026-12-01. It adds no gameplay values, public contracts, schema revisions, or owner slots.

### Context and Current State Evidence

The revision-3 bytes diagnostic route now restores identity/day, quote/analytics, RNG, participant accounts, OrderBook, slot-13 bounded activity, and the slot-8 36J.1 projection plus quarantined mutable owner. Slot 9 (36J.2 quote/depth history with nested query history) is currently decoded only for same-cut/high-water checks. The source-bound factory next establishes a private 36J.2 projection and then jointly restores the quote/depth and nested query mutable owners. Existing model/book code reads both owners back under the current engine lock before attaching them together and keeps them quarantined. This source path is structural evidence only; it does not prove source-free runtime behavior or playability.

### Constraints

- This addendum authorizes only the slot-9 quote/depth owner and its nested query owner; nested query is not a separate envelope slot.
- Preserve outer revision 3, the fixed 37-slot manifest, owner codec revisions, public permit/model signatures, source-bound `ACTIVE`-root checks, and lock order.
- Keep source DTOs and rows at generation N. Private projections and mutable target owners bind to N+1. Do not construct a trusted raw frame or grant candidate execution/publication authority.
- Slot 8 and slot 9 mutable owners remain quarantined, with public installation/access flags false. Do not run ticks, callbacks, or queries; do not install terminal latches or enable storage, save/load, or publication.
- Bytes-level consistency does not prove historical source provenance. Byte-sourced quote/activity reference coverage stays `UNKNOWN`; do not upgrade it to `EXACT` from local DTO correspondence.

### Decision

1. Decode slot 9 only from the same canonical revision-3 cut. Reuse existing same-cut identity, generation N, day, phase, trading-tick, phase-epoch, tick, producer/revision, bounded/activity/quote high-water, slot-8/slot-9 install-stamp, and baseline checks. Compare only fields present in DTOs; do not infer missing symbols or fields. Slots 13 and 8 and the OrderBook restore/readback must already be complete. The nested query owner must be the exact nested object carried by slot 9.
2. Keep existing source-bound `QuoteActivityReferenceCoverage` behavior unchanged. For the bytes branch, source provenance and quote/activity coverage remain `UNKNOWN`; local byte consistency never upgrades historical source trust. Full 36I/pass/receipt reconciliation is a later gate and cannot pass this Phase's seal or publication.
3. Use two private one-use children bound to the same issuing thread, private `RESTORING` target, source N, target N+1, and exact decoded DTOs. First establish and read back the immutable slot-9 quote/depth, pass/consumer, and nested-query projection. Then use the existing paired model/book restore contract to create both mutable target owners under the established lifecycle → order-book → engine lock order; read back all values and ordered rows before attaching the pair. Use only the existing allowed-query-kind mapping; do not replay queries, consumers, or events.
4. Fail closed on canonical/type/revision/identity/cut mismatch; quote baseline or contiguous owner sequence mismatch; row count/high-water mismatch; slot-8/slot-9 install stamp or baseline mismatch; nested pass→consumer→query prefix, roster, ordinal, sequence, reference-range, or quote-source high-water mismatch; unsupported query consumer; nonzero pending work; incomplete/failure coverage; occupied target owner slots; wrong target/thread or permit replay; or any readback mismatch. A legal baseline-only quote and empty query history remain valid (`queryHighWater == -1`). Preserve the existing last completed query-pass stamp (`0` if no pass); do not derive it from unrelated histories. Missing source provenance stays `UNKNOWN`.
5. Use private sealed diagnostic authority/target delegation for the bytes branch. Generalize the private quote/depth projection's stamp binding to the existing private `CareerActivityProjectionStamp` value adapter; preserve source-bound raw-stamp identity/value checks and keep `sourceStamp == null` aggregates incomplete. Do not weaken source-bound checks or expose a public stamp adapter.
6. On every outcome, revoke both children and root/bootstrap authority, clear projection/aggregate state, and destroy the candidate. No partial paired owner or capability may escape.

### Alternatives and Trade-offs

- Projection-only restore would not advance target continuation state; restoring either mutable owner alone would break the existing joint attach/readback contract. Use the projection followed by the paired mutable restore.
- Treating byte-to-byte equality as source `EXACT`, releasing quarantine, or replaying nested queries would overstate provenance or create new side effects. Those alternatives are rejected.
- Reusing a private value stamp adapter and diagnostic delegation adds internal plumbing while preserving public contracts and source-bound authority.

### Migration and Compatibility

No wire, owner-slot, codec-revision, public-signature, legacy-mode, fresh-Career, or lock-order change. No formal Career disk saves exist to migrate.

### Rollback

Remove the private slot-9 projection and paired bytes restore delegation, returning to the slot-13/slot-8 diagnostic route followed by candidate destruction. Preserve the source-bound path, quarantine, terminal section, and `CareerStorageCapability.UNSUPPORTED`.

### Reopen Triggers

Reopen before adding any further owner, upgrading `UNKNOWN` to historical `EXACT`, changing provenance or DTO/wire/public signatures/lock order, releasing quarantine, allowing candidate escape or execution, installing terminal latches, completing full reconciliation/seal, or enabling save/load/publication.

### Phase Restrictions

The child Phase may add only slot-9 immutable projection and its paired mutable quote/depth plus nested query restore/readback. It must retain byte-source coverage as `UNKNOWN`, allow valid baseline-only/empty-query values, reject structural/authority/readback contradictions, and clear the candidate on success or failure. Other owners, 36I receipt reconciliation, trusted source proof, exact continuation, terminal-latch installation, durable Career storage, publication, and playable restart remain outside this Phase.

## Addendum: E3B.36L-R Bytes Slot 4 Committed Player-Trade History

### Status

Adopted for the next bounded diagnostic restore Phase on 2026-12-01. It adds no gameplay values, public contracts, schema revisions, or owner slots.

### Context and Current State Evidence

The revision-3 bytes diagnostic currently restores through slot 9 quote/depth and nested-query state, then keeps the candidate isolated and destroys it. The existing source factory proceeds slot 9 → zero-based slot 4 committed player-trade history → slot 7 LIMIT history → slot 36 transaction identity (`GameSessionRuntime.java`, around lines 9433–9437). The source-bound slot-4 permit requires participant accounts, OrderBook, slot-8 activity projection, and slot-9 quote/depth projection to have been consumed, and validates the active source root, exact source snapshot, Career identity, generation, and capture cut. Its child permit currently binds directly to `CareerDetachedRestorePermit` and `CareerRestoreTarget` (`GameSessionRuntime.java`, around lines 4963 and 6656). The existing model restore checks the Career cut and N→N+1 generation; the owner restore requires a pristine owner and performs ordered value/sequence readback (`StockMarketModel.java` around line 18465; `CareerCommittedPlayerTradeHistoryOwner.java` around lines 219–259). These source-bound checks and the existing diagnostic compile do not establish dynamic source-free continuation or playability.

### Constraints

- This addendum authorizes only the zero-based slot 4 `PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY` owner.
- Preserve revision 3, the fixed ordered 37-slot manifest, owner codec revisions, public child-permit and model method signatures, source-bound `ACTIVE`-root checks, existing source snapshots, and lock order.
- Keep the decoded candidate private and `RESTORING`; retain all existing quarantine, slot-9 `UNKNOWN` provenance, terminal-section handling, and `CareerStorageCapability.UNSUPPORTED`.
- Do not construct a trusted raw source frame, issue a source-bound permit from byte claims, replay trades, generate matching effects, publish or execute a candidate, start schedulers/callbacks, install terminal latches, or access formal saves.
- `TRUSTED_FACTORY` and `COMPLETE` in decoded bytes are format values only. They do not prove historical source trust or complete source history.
- Treat source-factory sequence separately from direct permit dependencies; do not claim every preceding owner is a direct slot-4 permit gate.

### Decision

1. Decode slot 4 only from the same canonical revision-3 cut. Compare the DTO's represented CareerId, source generation N, day, phase, trading ticks, phase epoch, simulation tick, symbol, producer identity, revision, coverage, and mode with the envelope and target. Do not infer fields absent from the DTO.
2. Follow the existing factory order. Require completed readback for prior identity/day, quote/analytics, RNG, accounts, OrderBook, bounded activity, slot-8 history, and slot-9 quote/depth/query restores before slot 4. Separately retain the source permit's actual direct checks for accounts, book, slot-8 projection, and slot-9 projection.
3. Delegate the existing child permit through the private sealed diagnostic authority/target while preserving its public `targetGenerationFor` and `consumeFor` signatures. Keep all source-bound checks unchanged. The bytes authority may issue one child only for the exact decoded slot-4 DTO, the issuing thread, the private `RESTORING` target, and source N → target N+1. It must not fabricate a source frame or source-bound permit.
4. Reuse the existing model and owner restore. Require the committed-trade target owner to be pristine with zero of its own prepared reservations, and use the target-bootstrap coverage start. The shared bytes cut separately requires an empty AFTER_MARKET OrderBook and zero frozen account cash/shares; no separate OrderBook prepared-reservation counter/API is introduced. Preserve entries in original order with every field unchanged, producer sequence contiguous from 1, `lastSequence == entries.size()`, same-symbol rows, and no row tick after the cut. Empty history is valid. Preserve existing field-by-field and sequence readback; do not replay matching, emit callbacks, or infer slot-7/slot-36 transaction links.
5. Fail closed on identity/cut, owner, authority, target/thread, one-use, overflow, or readback mismatch. Revoke child/root/bootstrap authority, clear projections/aggregate state, and close the candidate after both success and failure. The guarantee is all-or-discard at the private candidate boundary, not rollback of writes inside that isolated candidate.

### Alternatives and Trade-offs

- Jumping to G-06 would bypass existing retail-core prerequisites; reject it.
- Treating byte `COMPLETE` as source proof or manufacturing a source permit would convert untrusted bytes into authority; reject both.
- Adding slot 7 and slot 36 in the same slice would expand into order-lifecycle and transaction-identity reconciliation; leave those owners to later bounded phases.
- A slot-4-only slice reuses existing model/owner readback and keeps scope small, but it does not establish complete transaction history or playable continuation.

### Migration and Compatibility

No formal Career disk save exists to migrate. Preserve source-bound restoration, public contracts, fresh Career behavior, Legacy/Sandbox behavior, schema, and lock order. No V1/V2 or wire change.

### Rollback

Remove the bytes-only slot-4 authority/target delegation and restore call, returning to the previous slot-13/8/9 diagnostic path followed by candidate destruction. Preserve all source-bound behavior, live source state, terminal behavior, and storage gates.

### Reopen Triggers

Reopen before adding slot 7/36 or any other owner, changing source/provenance/coverage semantics, public contracts, wire/schema, lock order, allowing candidate escape or execution, installing terminal latches, enabling storage/publication, or claiming shared-cut or durable continuation.

### Phase Restrictions

The child Phase may restore only slot 4. Acceptance must cover same-cut identity, N→N+1 binding, valid empty and contiguous history, complete owner readback, fail-closed mismatch handling, and all-outcome authority/candidate cleanup. Use production compile, necessary focused verification, and independent narrow review; record dynamic gaps instead of running a broad suite. Slot 7/36 reconciliation, root histories, retail/G-06, source trust, 36I/shared-cut, terminal-latch restore, exact continuation, durability, and publication remain separate gates. No playable-continuation claim is authorized.

## Addendum: E3B.36L-R Bytes Diagnostic Player LIMIT History Restore

### Status

Adopted for the next bounded bytes-diagnostic restore Phase on 2026-12-01. It extends the existing adopted E3B.36L-R.AC4 Slice 1 decision; it does not re-authorize or change the source-bound LIMIT restore rules.

### Context and Current State Evidence

The revision-3 bytes diagnostic restores through slot 4 committed player-trade history and then destroys its private candidate. The fixed manifest's zero-based slot 7 is `PLAYER_LIMIT_ORDER/PLAYER_PRIMARY` and carries a revision-2 continuation wrapper with revision-1 history. The existing source factory order is slots 8/9 → slot 4 → slot 7 → slot 36 (`GameSessionRuntime.java`, around lines 9564–9570). The source-bound slot-7 permit's direct prerequisites are participant accounts (slot 5), OrderBook (slot 6), and committed trades (slot 4); slots 8/9 are earlier in factory sequence but are not direct slot-7 permit dependencies. Existing E3B.36L-R.AC4 Slice 1 already adopts slot-7 LIMIT restoration before the independent slot-36 transaction-history restoration. `CareerLimitHistoryFourOwnerCaptureCut` validates the four-owner cut and its LIMIT FILL → committed-trade references, while the existing model restore revalidates target book/owner relationships under lifecycle → model OrderBook → engine locks. This addendum authorizes only the additional source-free bytes route.

### Constraints

- Preserve the existing AC4 Slice 1 source-bound decision and its `ACTIVE`-root, exact frame/snapshot, target, thread, one-use, Career-cut, and N→N+1 checks. Do not weaken or route bytes through source-bound authority.
- Preserve outer revision 3, the fixed 37-slot manifest, owner codec revisions, public permit/model signatures, lock order, and all other mode behavior.
- Keep the target private, quarantined, and `RESTORING`; it must be discarded after success or failure. Keep Career storage `UNSUPPORTED` and do not install terminal latches, run callbacks/ticks, execute, publish, or save/load.
- The accepted capture cut is `AFTER_MARKET` with no active OrderBook orders and zero frozen account cash/shares. The LIMIT event history may be non-empty, but its active-order map must be consistent with the empty target book.
- Byte values claiming `TRUSTED_FACTORY` or `COMPLETE` are format assertions only. They do not prove historical source trust, global history completeness, or shared-object provenance.
- Preserve legal LIMIT event sequence holes and valid zero-activity/empty-history state. Do not synthesize sequences/events or replay fills.

### Decision

1. Decode slot 7 from the exact canonical revision-3 cut. Validate the represented CareerId, producer, source generation N, day, phase, trading ticks, phase epoch, simulation tick, symbol, wrapper/history revisions, origin, coverage, high-waters, and bootstrap coverage start against the envelope and target as applicable. Keep the target Career origin capability; never copy the source capability.
2. Follow the source factory order and require completed diagnostic readback for identity/day, quote/analytics, RNG, slots 5/6, slot 13, slots 8/9, and slot 4 before slot 7. Separately preserve the source-bound permit's actual direct dependencies as slots 5, 6, and 4 only.
3. Extend the existing private sealed diagnostic authority/target with a single-use bytes child bound to the exact decoded slot-7 snapshot object, same cut, issuing thread, private target model and OrderBook, and N→N+1 target generation. Preserve the existing public `bindTargetOrderBookFor`, `assertUsableFor`, `targetGenerationFor`, and `consumeFor` signatures. Do not construct a trusted source frame or mint a source-bound permit from bytes.
4. Before restore, cross-check slot-7 LIMIT FILL events against slot-4 committed trades using the existing four-owner value rules: every FILL's trade producer sequence resolves to one committed trade; symbol, fill quantity, and player BUY/SELL side agree; duplicate trade sequences, missing references, or mismatches fail closed. Do not require every committed trade to have a LIMIT FILL; one self-trade may support distinct BUY and SELL FILL events. Preserve legal event-sequence holes. Do not claim slot-36 transaction linkage or historical source provenance.
5. Reuse `StockMarketModel.restoreCareerPlayerLimitOrderHistoryOwner` and the existing owner/OrderBook restore path. Require a pristine target LIMIT owner with no prepared reservations, the target's own Career origin capability and compatible bootstrap coverage, the fixed player roster, and exact agreement between the active-order map and the AFTER_MARKET empty target book. Preserve accepted/rejected/fill/cancel event order, exact high-waters, all event fields, and active mappings; complete the existing readback before recording restore success. Do not submit/cancel orders, synthesize fills, or invoke callbacks.
6. Fail closed on any cut, identity, FILL reference, target/order, authority, thread, one-use, owner, high-water, or readback mismatch. On every outcome revoke child/root/bootstrap authority, clear projections/aggregate state, and destroy the private target. Atomicity ends at the all-or-discard candidate boundary; do not claim internal transaction rollback.

### Alternatives and Trade-offs

- Reusing source-bound authority for bytes would require source trust the diagnostic route does not possess; reject it.
- Treating byte `TRUSTED_FACTORY`/`COMPLETE` claims as provenance would overstate evidence; reject it.
- Restoring slot 7 without rechecking the slot-4 FILL reference values would bypass the adopted four-owner consistency rule; reject it.
- Combining slot 36 would expand into a separate transaction identity and object-alias reconstruction gate; leave it for its own slice.
- A private value check may repeat a small part of the source-cut validation, but it preserves the existing public contract and avoids manufacturing trusted capture authority.

### Migration and Compatibility

No formal Career save exists to migrate. Preserve the canonical envelope, public API, lock order, source-bound path, fresh Career behavior, Legacy/Sandbox behavior, and V1/V2 formats. Decoded bytes can only enter this isolated diagnostic route.

### Rollback

Remove only the bytes slot-7 child/authority/target/readback and private FILL-reference value check; return to the slot-4 diagnostic restore followed by candidate destruction. Do not alter active source state or the adopted source-bound AC4 Slice 1 behavior.

### Reopen Triggers

Reopen before slot 36 or any other owner, allowing non-empty AFTER_MARKET books or overnight GTC state, changing DTO/wire/public contracts, source trust/coverage semantics, LIMIT FILL linkage, lock/lifetime rules, permitting candidate escape/execution/publication, installing terminal latches, or enabling storage/save/load.

### Phase Restrictions


## Addendum: E3B.36L-R Bytes Diagnostic Slot 36 Transaction History Restore

### Status

`ADOPTED` (2026-12-01). This addendum extends the existing E3B.36L-R.AC4 Slice 2 source-bound transaction-history decision with a bytes-only, quarantined diagnostic restore. It does not change the source-bound decision or authorize playable continuation.

### Context and Current State Evidence

- The fixed 37-owner manifest's zero-based slot 36 is `CAREER_TRANSACTION_HISTORY/PRIMARY#OWNER`. The source factory order is slots 8/9 → slot 4 → slot 7 → slot 36 (`CareerTypedEnvelope.java`; `GameSessionRuntime.java`).
- Slot 36 source-bound permit direct dependencies are participant accounts (slot 5), OrderBook (slot 6), committed player trades (slot 4), and player LIMIT history (slot 7). Slots 8/9 are earlier factory steps, but not direct permit dependencies.
- Slot 36 payload codec revision 2 contains the revision-1 transaction-history owner, FIFO buy/sell identity group vector, group count, and active-book group set (`CareerTransactionHistoryEnvelopePayloadCodec.java`).
- The source-bound sidecar uses an `IdentityHashMap` of source `Order` objects. A canonical bytes payload cannot prove that those original Java object identities were shared as asserted.

### Constraints

- Preserve source-bound `ACTIVE` root, exact source frame/snapshot/sidecar, thread, target, N→N+1 generation, cut, and single-use permit checks. Bytes must not create a trusted raw frame or source-bound authority.
- Preserve outer envelope revision 3, the fixed owner manifest, slot-36 payload revision 2, owner revision 1, public APIs, and lifecycle → model book → engine lock order.
- The candidate remains private, quarantined, and `RESTORING`, then is destroyed on success or failure. No transaction, tick, callback, publication, formal save/load, or terminal latch may run.
- The adopted `AFTER_MARKET` cut has an empty slot-6 OrderBook, zero frozen slot-5 cash/shares, and an empty slot-7 active map. Therefore the slot-36 active-book group set must be empty, although transaction history may be non-empty.
- Preserve `UNKNOWN_UNPROVEN` / `INCOMPLETE`. The bytes value `TRUSTED_FACTORY` does not prove source trust, history completeness, or original object identity.

### Decision

1. Decode slot 36 from the same canonical revision-3 cut. Validate owner kind, stable ID, revisions, capability, Career ID, source generation, day/phase/ticks/epoch, simulation tick, symbol, capacity, codec length, canonical encoding, and all format checks. Do not infer missing identity evidence for a slot-36 revision-1 payload.
2. Require one buy and one sell identity-group position per transaction. Group IDs must follow the codec's dense first-appearance rules; active-book groups must be a subset of valid groups. Repeated IDs in the FIFO identity vector are legal and necessary alias assertions; duplicate entries in the active-book set are invalid.
3. Keep source capture sidecars separate from decoded byte alias assertions. The assertions may create target object relationships only inside the candidate that will be destroyed. Never inject them into a source raw frame or promote them to source proof. Do not infer identity from order ID, sequence, or equal values.
4. After the existing source-factory sequence has completed identity/day, quote/analytics, RNG, slots 5/6, 13, 8/9, 4, and 7 restore/readback, restore slot 36. Its private bytes authority and child bind the same cut, exact DTO and assertions, target model/book, issuing thread, and N→N+1 generation, and are consumed once. Preserve public permit signatures and all source-bound checks.
5. Values and participant references at positions in one asserted group must agree. Build one target `Order` for each asserted group; all positions in that group reuse it. Distinct groups remain distinct even when every value is equal. Reject a non-empty active-book group set for this empty-book cut.
6. Reuse the existing model/OrderBook restore seam. Complete owner codec round-trip and encoded-value equality before binding decoded assertions to the decoded snapshot. Rebind traders, accounts, and participants to the target Career's fixed roster; use its `CareerLogicalClock`. Restore all transaction, embedded-order, and fill values/times without reusing source objects or replaying matching.
7. Restore TransactionJournal FIFO and attribution-index insertion order independently, each with the existing 1,000-entry bound. Do not assume a one-to-one mapping or regenerate attribution. Use the existing transaction-value, clock, alias, FIFO, and attribution readback checks.
8. Preserve the existing post-restore slot-36↔slot-4 join: retained player transactions must match committed-trade transaction ID, symbol, price, quantity, timestamp, tick, participant side, and sequence rules. A missing transaction is valid only when the journal is full and the trade tick is strictly earlier than the oldest retained transaction tick under the existing eviction rule. Slot-7 FILL already joins through slot 4; add no one-to-one slot-7↔36 assumption.
9. Fail closed on required identity, group, roster, book, trade-link, scalar, clock, FIFO, readback, or permit mismatch. On all outcomes revoke child/root/bootstrap authority, clear projections, and close the candidate. This is private all-or-discard behavior, not a claim of internal stepwise rollback. `UNKNOWN_UNPROVEN`/`INCOMPLETE` alone need not block diagnostic restoration, but missing required data or unresolved required references must fail.

### Alternatives and Trade-offs

- Inferring groups from order ID, sequence, or value equality can merge distinct objects; rejected.
- Creating a separate Order for every transaction position loses encoded sharing; rejected.
- Treating byte sidecars as trusted source proof crosses the trust boundary; rejected.
- Rejecting all private diagnostics because source identity is unknown would discard useful encoded assertions. The accepted path uses them only in a quarantined candidate that is destroyed, retaining the unknown provenance state.
- The approach reuses the codec and existing target restore/readback. It can establish consistency with bytes, but cannot establish historical source identity, trusted provenance, or completeness.

### Migration, Compatibility, and Rollback

No schema, wire, public API, source-bound path, Legacy/Sandbox, or V1/V2 change. No formal Career saves exist to migrate; do not auto-upgrade slot-36 payloads lacking identity evidence. Rollback removes only the bytes slot-36 cut, authority/child, the existing nested permit's bytes-specific constructor/authority branch, assertion binding, and readback, returning to candidate destruction after slot 7. Keep the permit's source-bound constructor/behavior, existing codec, source-bound restore, and active source.

### Reopen Triggers

Reopen before promoting bytes assertions to source proof; allowing non-empty after-market books or GTC; changing alias groups, roster, clock, retention, wire, API, or lock order; allowing candidate escape, execution, or publication; installing a terminal latch; enabling formal save/load; or connecting another owner.

### Phase Restrictions

The next Phase may add only slot-36 bytes decode, private authority/target restore, alias assertion binding, FIFO/attribution readback, and the existing slot-4 reconciliation. Require one production compile and independent narrow review; do not add or run tests under the current user direction. The other 25 owners, trusted-source and complete shared-cut proof, terminal latches, E3C strict durability, formal save/load, and publication remain open. `CareerStorageCapability` remains `UNSUPPORTED`; no playable-restart claim is authorized. This slice requires no new gameplay values or user decision.

## Addendum: E3B.36L-R Bytes Diagnostic NPC Decision Owners (Slots 19–21)

### Status

`ADOPTED` (2026-12-02). This addendum authorizes one private, disposable bytes diagnostic slice for Main Force, Market Maker, and Noise Trader decision state. It does not authorize candidate execution or continuation.

### Context and Current State Evidence

- In the fixed revision-3 manifest, zero-based slots 19, 20, and 21 are `CAREER_MAIN_FORCE_DECISION/MAIN_FORCE:1#OWNER`, `CAREER_MARKET_MAKER_DECISION/PRIMARY#OWNER`, and `CAREER_NOISE_TRADER_DECISION/PRIMARY#OWNER` (`CareerTypedEnvelope.java`). Each has an existing revision-1 DTO, source-bound child permit, model restore method, and exact target-state readback (`StockMarketModel.java`).
- Existing source-bound permit dependencies are 19 = identity/day + OrderBook; 20 = 19 + OrderBook; 21 = 20 + participant accounts + OrderBook (`GameSessionRuntime.java`). The Noise Trader permit binds the same participant-account snapshot. This dependency order differs from the full source factory order, which includes several intermediate owners.
- Main Force restore currently installs an empty order-age map. Slot 18 separately owns actor order-age state and is restored later by the source path. A successful slot-19 restore does not mean order age has been restored.
- Career restore candidates use the existing `CAREER_EVENT_ISOLATION` mode. Slot 12 is the disabled Event/News policy. The three source permits do not directly depend on slot 12, but the private bytes diagnostic must confirm that the bytes policy remains disabled and compatible with this candidate.

### Constraints

- Preserve source-bound `ACTIVE` root, exact source frame/snapshot, existing child checks, target/thread/one-use/N→N+1/stamp checks, public APIs, wire/codecs, outer revision 3, fixed 37-slot manifest, lock order, and Legacy/Sandbox behavior. Bytes may not fabricate a trusted frame or authority.
- Keep the candidate private, quarantined, and `RESTORING`; destroy it after success or failure. Do not tick, make decisions, match orders, run callbacks, execute, publish, store, or expose it.
- Preserve `UNKNOWN` / `INCOMPLETE` source coverage. The bytes value `TRUSTED_FACTORY` is only a DTO assertion, never source trust or complete-cut proof.
- Slot 12 is decoded for disabled-policy cross-check only. Do not issue a slot-12 restore permit, record it as restored, or infer fields absent from its DTO.
- Slot 18 remains unrestored. Because the Main Force seam sets its order-age map empty, that value is explicitly incomplete. A future slot-18 restore must follow slot 19 and use its own ADR/Phase; do not interpret the temporary empty map as source state.

### Decision

1. Decode slots 19–21 from the same canonical revision-3 cut and validate each DTO's owner kind/stable instance, revision, capability, Career ID, source generation N, day/phase/trading ticks/epoch/simulation tick/symbol, and accepted AFTER_MARKET cut. Validate `TRUSTED_FACTORY` only as an encoded DTO value. Bind the target to generation N+1 and require prior identity/day, RNG, account, OrderBook, slot-36, and other already-adopted bytes readbacks.
2. Cross-check slot 12 from the same envelope for the values it actually carries: Career ID, generation, day, phase, logical tick, producer/policy identity, and disabled Event/News state. Keep it cross-check-only. The candidate continues to use the existing Career isolation bootstrap; do not initialize or use News/Event. Reject incompatible bytes policy. This check is a diagnostic safety condition, not a new direct dependency of the source-bound permits.
3. After slot 36 readback, restore slots 19 → 20 → 21 in direct permit-dependency order. Do not claim the complete source factory order or mark any intermediate owner consumed/restored. Each private one-use child binds its exact DTO, candidate model, issuing thread, and target generation N+1. Slot 21 also binds the exact slot-5 account DTO.
4. Restore slot 19 through the existing Main Force model/codec seam and verify its fixed actor/account roster and exact decision state. Do not execute a decision. Explicitly retain the temporary empty order-age state as incomplete until a separate slot-18 Phase restores it after slot 19.
5. Restore slot 20 through the existing Career clock, account writer-fence, and model→book lock boundary. Verify all five Market Maker actors' ordinals, participant/account bindings, model/clock links, and each stored decision state; do not recompute state.
6. Restore slot 21 through the existing Career clock, account writer-fence, and model→book boundary using the exact slot-5 account DTO. Verify all eight Noise Trader actors' ordinals, participant/account bindings, model configuration, adaptive/signal-quality settings, and stored actor decision states; do not invent defaults or recompute them.
7. Each step requires the prior dependency's successful consumption and target readback. Any cut, stamp, roster, clock, writer-fence, owner, or readback mismatch fails closed. Revoke all children/root/bootstrap, clear projections, and close the candidate on every outcome. Partial internal writes are contained by discarding the private candidate; no per-owner rollback is claimed.

### Alternatives and Trade-offs

- Waiting for every source-factory intermediate owner before restoring these three decisions would delay a private diagnostic of owners whose direct dependencies are already read back. The accepted path follows only direct permit dependencies and explicitly makes no full-candidate claim.
- Omitting slot-12 policy cross-check could admit bytes that conflict with the current isolation bootstrap; cross-checking fields absent from its DTO or treating it as restored would overstate evidence. Both are rejected.
- The three owners can be connected as one dependency-ordered batch, but any failure discards the whole candidate. Slot 19's empty order-age state remains incomplete until slot 18 is separately restored.

### Migration and Compatibility

No formal Career save migration. No outer wire, owner codec, public API, source-bound restore, lock, Event/News behavior, Legacy/Sandbox, or V1/V2 changes. Do not restore slot 18 or alter its ID matching semantics in this slice.

### Rollback

Remove only the bytes slots-19–21 cut/children/authority/readbacks and slot-12 cross-check, returning to candidate destruction after slot 36. Preserve source-bound restore, DTO codecs, and source state.

### Reopen Triggers

Reopen before adding slot 18 or another owner; changing age/cadence semantics, direct permit prerequisites, roster/account writer fence, clock/lock, News/Event enablement, provenance/coverage, owner/wire/public contracts; or allowing candidate execution/escape, terminal latch, save/load, or publication.

### Phase Restrictions

The next Phase may add only private bytes restore/readback for slots 19–21 and slot-12 disabled-policy cross-check. It must destroy the candidate after all three existing model readbacks or any failure. Do not restore slot 18, research/G-06, or intermediate owners; do not claim full factory ordering, News restoration, trusted source, exact continuation, or playability. Require one production compile and independent narrow review; add/run no tests under current user direction. Other owners, order-age/shared-cut/source proof, terminal latches, E3C durability, formal save/load and publication remain open. `CareerStorageCapability` stays `UNSUPPORTED`. No gameplay decision is required.

### Implementation Closeout

Phase `E3B.36L-R.BYTES-NPC-DECISIONS-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. The private bytes coordinator now restores slots 19 → 20 → 21 after slot 36 and destroys the candidate through the existing unconditional cleanup path. Slot 12 remains a disabled-policy value check only; Noise Trader is bound to the exact slot-5 DTO. `mvn -q -DskipTests compile` exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run. Slot 18 remains unrestored, malformed-input/permit/thread/cleanup/lock behavior is dynamically unverified, and the untracked runtime file has no full baseline-diff attribution. This does not prove trusted source, complete continuation, storage, or playability; `CareerStorageCapability` remains `UNSUPPORTED`.

## Addendum: E3B.36L-R Bytes Diagnostic Actor Order-Age Owner (Slot 18)

### Status

`ADOPTED` (2026-12-02). This addendum authorizes a private disposable bytes diagnostic restore for the fixed 17-slot actor order-age owner after slots 19–21. It preserves the previously accepted order-ID-to-timestamp semantics and does not enable execution or continuation.

### Context and Current State Evidence

- Zero-based slot 18 is `CAREER_ACTOR_ORDER_AGE/PRIMARY#OWNER` in the fixed revision-3 manifest (`CareerTypedEnvelope.java`). Its revision-1 DTO has fixed entries for `MAIN_FORCE:1`, `PLAYER:1`, and `RETAIL_INVESTOR:1..15`, with explicit clock bindings (`CareerActorOrderAgeOwnerSnapshot.java`).
- The existing `StockMarketModel.restoreCareerActorOrderAgeOwner` round-trips the DTO, validates the fixed roster, converts stored creation timestamps to actor-relative ages, restores all 17 trackers, and compares each tracker after restore (`StockMarketModel.java`). Main Force and retail use the candidate model clock; the player uses `System.currentTimeMillis()` (`SYSTEM_UTC`).
- Existing source-bound permit issue guards require identity/day, quote/analytics, and OrderBook. The source factory restores actor order age after decision owners. In the bytes diagnostic, slots 19–21 already run after slot 36; slot 19 clears the Main Force order-age map, so slot 18 must follow all three decision-owner readbacks.
- The user previously accepted the existing `OrderAgeTracker` order-ID mapping semantics. This addendum does not create an order-generation identifier or infer one from current book state.

### Constraints

- Preserve source-bound root/snapshot/thread/target/generation/one-use checks; add only private bytes authority. Do not change the public permit signature, model API, owner DTO/codec, wire or manifest.
- The candidate remains private, quarantined, and `RESTORING`, and is destroyed on success or failure. Do not execute decisions, tick, match, publish, store, seal, or expose it.
- `TRUSTED_FACTORY` is a decoded DTO assertion only. Keep production continuity `UNKNOWN_UNPROVEN` and history coverage `INCOMPLETE`; no source trust, all-owner proof, or full clock-continuity claim follows.
- Preserve the fixed 17-slot roster and its clock bindings. Do not discard entries because the OrderBook is empty, and do not merge or filter IDs across actors.
- Slot 18 must be restored after the final relevant tracker reset. Any future owner that can rewrite these trackers must preserve ordering or invalidate and repeat the slot-18 readback.

### Decision

1. Decode slot 18 only from the same canonical revision-3 envelope and validate its fixed identity, revision, capability, roster, clock bindings, Career stamp, and accepted AFTER_MARKET cut. Validate `TRUSTED_FACTORY` only as an encoded value.
2. Keep the existing source-bound direct prerequisites: identity/day, quote/analytics, and OrderBook. In this bytes-only path, additionally require successful slots 19 → 20 → 21 model readbacks before issuing the slot-18 child, so its restored Main Force ages are not erased by slot 19.
3. Reuse the existing model restore seam and codec. Preserve its per-restore clock reads: one candidate model-clock value for Main Force and the 15 retail trackers, and one `System.currentTimeMillis()` value for the player tracker. The DTO stores original creation timestamps; the existing conversion/readback rejects future timestamps, overflow, and lossy saturation cases. It does not claim that player age excludes offline time because the DTO has no source wall-clock capture time.
4. Preserve current `orderId → timestamp` semantics exactly. Do not use current OrderBook contents or LIMIT history to clear/filter ages; do not add order generations. Repeated IDs remain independently owned by their actor tracker.
5. Record the target owner readback only after the existing model method has completed round-trip and comparisons for all 17 trackers. Any mismatch fails closed. Revoke all authority and destroy the whole private candidate on all outcomes; no per-tracker rollback is claimed.

### Alternatives and Trade-offs

- Restoring slot 18 before slot 19 is rejected because the Main Force restore clears its tracker map.
- Filtering by the empty AFTER_MARKET OrderBook or inventing order generations is rejected because it changes the accepted order-ID semantics and may discard valid history.
- Replacing the player `SYSTEM_UTC` clock with the Career model clock, or assuming offline-time behavior not recorded by the DTO, is rejected. Existing two-clock behavior remains; cross-process time continuity is not established.

### Migration, Compatibility, and Rollback

No data migration. No change to wire/revision, manifest, public API, model API, locks, Legacy/Sandbox, V1/V2, News policy, or tracker ID semantics. Rollback removes only the private slot-18 bytes decode/authority/readback, returning to candidate destruction after slots 19–21. Preserve all source-bound restore behavior and the existing codec/model seam.

### Reopen Triggers

Reopen before changing order-ID generation semantics, fixed roster or clock bindings, player offline/wall-clock policy, relevant tracker writers or restore ordering, source-trust/coverage claims, wire/API/locks, or allowing candidate execution, publication, formal save/load, terminal latch, or escape.

### Phase Restrictions

The next Phase may add only private bytes slot-18 restore/readback after slots 19–21 and the existing model-level exact comparison. Require one production compile and independent narrow review; do not add or run tests under current user direction. Other owners, shared-cut/source proof, terminal continuation, E3C durability, formal save/load, and publication remain open. `CareerStorageCapability` stays `UNSUPPORTED`; this slice cannot claim playable continuation.

### Implementation Closeout

Phase `E3B.36L-R.BYTES-ACTOR-ORDER-AGE-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. The private bytes coordinator now restores slot 18 after slots 19 → 20 → 21 and records it only after the existing 17-tracker model readback succeeds. `mvn -q -DskipTests compile` exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run. Order-ID reuse and PLAYER cross-process clock behavior remain residual; malformed-input, permit/thread misuse, cleanup, and lock interleavings remain dynamically unverified. The candidate remains private and destroyed, and this does not enable storage, publication, trusted continuation, or playability.

## Addendum: E3B.36L-R Bytes Diagnostic Institutional Core and Named-Agent Runtime Owners (Slots 22–23)

### Status

`ADOPTED` (2026-12-02). This addendum authorizes one private disposable bytes diagnostic slice for the Institutional Core and NamedAgentRuntime owners, in direct dependency order. It does not authorize execution, persistence, publication, or playable continuation.

### Context and Current State Evidence

- In the fixed revision-3 manifest, zero-based slot 22 is `CAREER_INSTITUTIONAL_CORE/PRIMARY#OWNER` and slot 23 is `CAREER_NAMED_AGENT_RUNTIME/PRIMARY#OWNER` (`CareerTypedEnvelope.java`). Both have existing typed snapshots, source-bound restore permits, model restore seams, and exact target readbacks.
- Existing source-bound issue prerequisites are slot 22 = consumed Noise Trader decision owner (slot 21), participant accounts (slot 5), and OrderBook (slot 6); slot 23 = consumed slot 22, participant accounts, and OrderBook (`GameSessionRuntime.java`). The current private bytes candidate has read back each of these prerequisites and slot 18.
- Slot 22 restores seven fixed Institutional actors with participant/account/model/book/stock bindings. Slot 23 restores four distinct NamedAgent runtimes: Black Shark, Yongsheng, Kevin, and Lao Wang.
- Slot 23 restore invokes `refreshCadenceMode()`, which may reset Kevin cadence-related state or change tactical ownership. The later owners remain unrestored at this cut. The full source restore continues with slots 24 → 25 → 26 → 27 → 29 → 28 → 30 → 31; that order must be respected when later owners are added. Slot 25 must validate its Goal handoff against slot 23's `goalAwarePath` and current disabled conditions; do not infer agreement.

### Constraints

- Preserve source-bound root/snapshot/thread/target/generation/one-use checks, public permit signatures, existing model APIs/codecs, lock order, 37-slot manifest, outer revision 3, owner schemas, Career/Legacy/Sandbox behavior, and Event/News policy.
- Keep the candidate private, quarantined, and `RESTORING`; destroy it after success or failure. Do not tick, execute decisions, match, run callbacks, publish, store, seal, or expose it.
- Bind both bytes children to the exact snapshot, same decoded cut, same candidate, issuing thread, and target generation N+1. Both additionally use the exact slot-5 participant-account DTO already restored and read back.
- Treat encoded `TRUSTED_FACTORY` as a DTO assertion only; preserve `UNKNOWN_UNPROVEN` / `INCOMPLETE` and do not promote bytes to source trust or full-cut proof.
- Treat slot 23 cadence refresh as a lifecycle side effect within the isolated candidate. Later cadence/tactical owners must be restored in their adopted dependency order and read back after this operation; no strategy-readiness claim follows this partial cut.

### Decision

1. Decode slots 22 and 23 from the same canonical revision-3 envelope; validate each owner's actual stamp, revision, identity, capability, Career ID, source generation, symbol, day/phase/ticks/epoch, and accepted AFTER_MARKET cut.
2. After prior bytes readbacks, issue and consume slot 22's private one-use child only when slot 21, slot 5, and slot 6 are consumed/read back. Reuse the existing model restore seam and exact seven-actor/account/model/book/stock validation.
3. Issue and consume slot 23's child only after slot 22 target readback plus slot 5 and slot 6 readback. Reuse the existing model method and exact four-runtime/account/Goal readback; do not synthesize or recompute state.
4. Record each target owner only after its existing model restore returns successfully. Fail closed on cut, stamp, candidate, account fence, roster, owner state, permit, or readback mismatch.
5. Revoke all children/authority and destroy the private candidate on every outcome. If the second owner fails after the first has mutated the candidate, discard the entire candidate; no per-owner rollback is claimed.

### Alternatives and Trade-offs

- Implementing slot 22 alone would be smaller; the direct slot-23 dependency is already met by slot 22, so one ordered batch avoids an extra candidate lifecycle. The batch remains source-free and disposable.
- Adding slots 24–26 in this batch would implicitly assume Belief/Goal handoff compatibility; deferred until their direct contracts are separately checked. In particular, slot 25 must not be presumed consistent with slot 23.
- Treating slot 23's cadence refresh as proof of later Kevin cadence/tactical state is rejected; those owners remain separate and must restore after slot 23.

### Migration, Compatibility, and Rollback

No data migration. No outer wire, owner codec, source-bound route, public API, lock, or gameplay rule changes. Rollback removes only the private slot-22/23 bytes decode/authority/target-readback calls and returns to candidate destruction after slot 18. Preserve existing source-bound methods and all prior private bytes scopes.

### Reopen Triggers

Reopen before changing direct prerequisites, owner snapshots/codecs, lock order, roster/account binding, `goalAwarePath`/Belief handoff, cadence/tactical restore order, Event/News policy, source-trust claims, or candidate lifecycle. Also reopen before any candidate execution, publication, terminal latch, formal save/load, or escape.

### Phase Restrictions

The next Phase may add only private bytes restore/readback for slots 22 → 23 after slot 18. Require one production compile and independent narrow review; do not add or run tests under current user direction. Slots 24–26 and later callback-sensitive owners, shared-cut/source proof, terminal continuation, E3C durability, formal save/load, and publication remain open. `CareerStorageCapability` stays `UNSUPPORTED`; this diagnostic slice cannot claim playable continuation.

### Implementation Closeout

- Private canonical bytes restore/readback for slots 22 → 23 is implemented after slots 19 → 21 and slot 18. Both owners use exact slot-5 account DTO binding and existing model restore/readback methods; source-bound checks and public APIs remain unchanged.
- Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run.
- Residual: slot 23 cadence refresh can change Kevin cadence or tactical ownership until later owners restore; slot 25 Goal-handoff compatibility is still an explicit gate. Dynamic malformed-input, permit/thread, cleanup, and lock behavior remain unverified. The untracked runtime source prevents full baseline-diff attribution.
- The candidate remains quarantined and disposable. This does not establish historical source trust, complete continuation, Career storage, publication, or playability.

## Addendum: E3B.36L-R Bytes Diagnostic Belief and Support Owners (Slots 24–26)

### Status

`ADOPTED` (2026-12-02). This addendum authorizes private disposable bytes restore/readback for fixed manifest slots 24 → 25 → 26 after slots 22 → 23. It does not authorize execution, persistence, publication, or playable continuation.

### Context and Current State Evidence

- Revision-3 manifest slots 24, 25, and 26 are Black Shark Belief, Lao Wang Belief, and Lao Wang Support (`CareerTypedEnvelope.java:41`). Existing snapshots, source-bound permits, model restore seams, and target readbacks exist.
- Source-bound prerequisite chains are slot 24 = slots 23, 22, 5, 6; slot 25 = slots 24, 23, 22, 5, 6; slot 26 = slots 25, 23, 22, 5, 6 (`GameSessionRuntime.java:9133, 9194, 9255`). The bytes candidate already reads back slots 22 and 23; each new owner must be recorded only after its model restore and readback succeeds.
- Slot 24 uses the fixed Black Shark identity `INSTITUTIONAL:FOREIGN:1`. `BELIEF_OFF` is a mode, not proof of an empty runtime: preserve its raw engine, ordered queues, view/evidence, and processed News IDs as encoded. Do not synthesize empty state or reconstruct it from the view (`BlackSharkBeliefRuntime.java:292–360`; existing ADR on Belief mode at `adr-career-exact-continuation-e3b.md:462–493`). Excluded diagnostic/wrapper cursors are not thereby proven restored.
- Slot 25 uses the fixed Lao Wang identity `RETAIL_INVESTOR:3`. Its `compatibilityGoalHandoffActive` must equal slot 23 Lao Wang `goalAwarePath`, and both must be `false`. Existing `restoreDetachedBeliefState()` calls `setGoalAwarePath(false)` and refreshes cadence; a mismatch must be rejected before mutation, never normalized (`StockMarketModel.java:17074–17120`; `CareerLaoWangBeliefOwnerSnapshot.java:98–117`; `LaoWangRuntime.java:729–774`). That refresh can affect paired legacy tactical cooldown ownership while slot 35 BotStrategy remains unrestored.
- Slot 26 must retain the same `RetailInvestor3` actor, Lao Wang wrapper, and `localBotStrategies[2] == legacyStrategy` object bindings while restoring existing support counters, nullable values, trace, watermark, and exact readback (`StockMarketModel.java:17161–17233`; `LaoWangRuntime.java:779–793`). It does not establish strategy readiness.

### Constraints

- Preserve source-bound root/snapshot/thread/target/generation/one-use checks, public permit signatures, existing codecs/model APIs, lock order, revision-3 envelope, fixed 37-slot manifest, Career/Legacy/Sandbox behavior, and disabled Event/News policy.
- Keep the candidate private, quarantined, and `RESTORING`; destroy it on success or failure. Do not tick, execute decisions, match, run callbacks, seal, publish, store, or expose it.
- Bind each private bytes child to the exact snapshot, decoded cut, candidate, issuing thread, target generation N+1, direct prerequisite readbacks, and owner DTO. Preserve encoded `TRUSTED_FACTORY` as a DTO assertion only; do not upgrade `UNKNOWN_UNPROVEN` / `INCOMPLETE`.
- Keep cadence refresh side effects inert inside the disposable candidate. Later owners, including slot 35 BotStrategy and cadence/tactical owners, remain required before any future active continuation.

### Decision

1. Decode slots 24, 25, and 26 only from the same canonical revision-3 envelope and validate their full stamps, identities, mode flags, cut, and owner-specific bindings.
2. Restore slot 24 only after slots 23, 22, 5, and 6 are consumed and read back. Reuse the existing model path; preserve the full encoded Black Shark belief state, including raw engine/queue state while BELIEF_OFF, then require exact target readback.
3. Before slot 25 mutation, require `compatibilityGoalHandoffActive == slot23.LaoWang.goalAwarePath == false`, plus the adopted LEGACY/BELIEF_OFF/V1/V2 disabled state, Event/News policy, valid stamps, and logical ticks. Restore and read back through the existing model path; if any check fails, discard the candidate without changing the source or normalizing the target.
4. Restore slot 26 only after slot 25 and slots 23, 22, 5, and 6 have completed their required readbacks. Require exact actor/wrapper/legacy-strategy identity bindings and preserve nullable/counter/trace/watermark values through the existing support restore/readback.
5. Revoke each one-use authority and destroy the entire candidate after success or failure. If a later owner fails after an earlier mutation, candidate destruction is containment; no per-owner rollback is claimed.

### Alternatives and Trade-offs

- Implementing slot 24 alone would leave its direct slot-25/26 dependency chain for another candidate cycle; the three-owner batch follows the exact manifest/source order and avoids an intermediate lifecycle.
- Treating BELIEF_OFF as empty or forcing slot-25 handoff false to match slot 23 is rejected because either would silently discard/alter captured state.
- Claiming slot 25's cadence refresh restores later tactical state is rejected; slot 35 and other later callback-sensitive owners remain separate.

### Migration, Compatibility, and Rollback

No data migration or schema/manifest/API/lock change. Rollback removes only the private bytes slots-24/25/26 decode, authority, ordered restore, and target readbacks, returning candidate cleanup to slot 23. Preserve all source-bound routes and prior bytes scopes.

### Reopen Triggers

Reopen before changing belief mode semantics, slot-23/25 handoff behavior, disabled conditions, fixed identities/object bindings, slot order, codec/schema, News policy, locks/public APIs, source-trust claims, or candidate lifecycle. Reopen before any candidate execution, publication, terminal continuation, or formal save/load.

### Phase Restrictions

The Phase may add only private bytes restore/readback for slots 24 → 25 → 26 after slots 22 → 23. Require one production compile and independent narrow review; do not add or run tests under current user direction. Later owners including slots 27 → 29 → 28 → 30 → 31 and slot 35, shared-cut/source proof, terminal continuation, E3C durability, formal Career storage, and publication remain open. `CareerStorageCapability` remains `UNSUPPORTED`; this slice cannot claim playable continuation.

### Implementation Closeout

- Private canonical bytes restore/readback now covers slots 24 → 25 → 26 after slots 22 → 23. Black Shark's exact decoded DTO passes through the existing model path; no empty BELIEF_OFF state is synthesized.
- The cut requires slot-25 compatibility handoff and slot-23 Lao Wang `goalAwarePath` to match and both be false before candidate creation or mutation. Slot 26 uses the existing actor/wrapper/legacy-strategy binding checks and restore path.
- Production compile passed; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests were added or run.
- Residual: slot 25 can refresh cadence/tactical cooldown ownership before slot 35 and other later owners restore. Malformed input, permit/thread misuse, cleanup failure, and lock interleavings remain dynamically unverified; the untracked runtime source prevents full baseline-diff attribution.
- The candidate remains private and disposable. This does not establish historical source trust, full shared-cut proof, Career storage, publication, or playable continuation.

## Addendum: E3B.36L-R Bytes Diagnostic Institutional Tactical and Kevin Runtime Owners (Slots 27, 29, 28, 30)

### Status

`ADOPTED` (2026-12-02). This addendum authorizes private disposable bytes restore/readback for slots 27 → 29 → 28 → 30 after slots 24 → 25 → 26. It does not authorize candidate execution, persistence, publication, or playable continuation. No new gameplay value or parameter is introduced.

### Context and Current State Evidence

- The revision-3 owner manifest places slot 27 `CAREER_NAMED_INSTITUTIONAL_TACTICAL`, slot 28 `CAREER_KEVIN_CADENCE_SUPPORT`, slot 29 `CAREER_KEVIN_STRATEGY_MODE`, and slot 30 `CAREER_KEVIN_RISK_RECOVERY` (`CareerTypedEnvelope.java`). The existing source-factory restore order is 27 → 29 → 28 → 30 → 31 (`GameSessionRuntime.java:11181–11185`).
- Existing source-bound prerequisites are slot 27 = 26/23/22/5/6; slot 29 = 27/23/5/6; slot 28 = 29/23/5/6; slot 30 = 28/29/23/5/6 (`GameSessionRuntime.java:9737–10018`). The private bytes candidate has read back slots through 24 → 25 → 26 plus 22/23 and the shared account/OrderBook cut.
- Slot 27 restores the fixed Black Shark and Yongsheng tactical adapter caches, preserving encoded nullable/sentinel fields and actor/adapter bindings; existing `StockMarketModel.restoreCareerNamedInstitutionalTacticalOwner` and adapter restore paths perform exact readback (`StockMarketModel.java:17238–17329`; `InstitutionalTacticalPolicyAdapter.java:53–77`).
- Slot 29 restores Kevin's strategy mode and coordinator mode. The existing setter can invoke goal-aware path refresh and can reset cadence or paused-goal risk state (`StockMarketModel.java:17334–17429`; `KevinGoalCoordinator.java:351–353`; `NamedAgentRuntime.java:400–413`). It must run before the separate cadence and risk owners.
- Slot 28 restores the captured model/coordinator cadence profiles, tactical/support values, nullable/sentinel state, and paired Kevin strategy identity (`StockMarketModel.java:17435–17528`; `KevinGoalCoordinator.java:247–269`; `KevinTacticalPolicyAdapter.java:93–117`). It cannot be inferred from slot 29's refresh.
- Slot 30 restores Kevin's RiskRecovery episode/policy values after slot 29 callbacks and slot 28 cadence/support (`StockMarketModel.java:17534–17632`; `KevinGoalCoordinator.java:295–313`). It must retain the same shared policy instance and use existing readback.
- Slot 31 is deliberately excluded. Its current model restore requires `RESTORING` then calls a helper requiring `NEW_CAREER && sessionRootOwned`, which is a confirmed P1 lifecycle conflict. That source-bound issue must be addressed by a separate ADR/Phase without weakening the root capture gate before slot 31 can be restored.

### Constraints

- Preserve source-bound ACTIVE-root and exact-source checks, public permit signatures, owner codecs, model APIs, lock order, outer revision 3, 37-slot manifest, Career/Legacy/Sandbox behavior, and Event/News policy.
- Keep the bytes candidate private, quarantined, `RESTORING`, and disposable. Do not tick, run callbacks, make decisions, match, seal, publish, store, or expose it.
- Bind each private one-use bytes child to the exact snapshot/cut/candidate/thread/N→N+1 and require its direct prerequisites plus model readback in factory order.
- Preserve `UNKNOWN_UNPROVEN` / `INCOMPLETE`; encoded `TRUSTED_FACTORY` does not establish historical trust. Any mismatch fails closed and discards the candidate.
- Treat slot 29 callbacks as possible mutations of later owners. Restore slot 28 and then slot 30 after that callback; do not claim slot 35 or slot 31 has been restored.

### Decision

1. Decode slots 27, 29, 28, and 30 from the same canonical revision-3 envelope and validate the complete capture stamps, fixed identities, modes, participant bindings, and same-cut fields before mutation.
2. Restore slot 27 only after slots 26, 23, 22, 5, and 6 are consumed/read back. Reuse existing tactical adapters and model readback for both fixed actors.
3. Restore slot 29 only after slot 27, 23, 5, and 6 readbacks. Reuse the existing strategy-mode setter and exact model/coordinator/NamedAgent readback; do not claim its side effects as cadence/risk restoration.
4. Restore slot 28 only after slot 29 and slots 23, 5, and 6 readbacks. Preserve both source profiles and all existing coordinator/tactical/support values; rely on the established restore path and exact readback.
5. Restore slot 30 only after slots 28, 29, 23, 5, and 6 readbacks. Preserve the captured RiskRecovery policy/episode and same shared instance; do not recompute or replay it.
6. Record each owner readback only after the existing model restore returns successfully. Revoke all permits and destroy the entire candidate on success or failure; no per-owner rollback is claimed.

### Alternatives and Trade-offs

- Restoring slots numerically (27 → 28 → 29 → 30) is rejected because slot 29 can refresh cadence and risk state; slot 29 must precede 28 and 30.
- Including slot 31 in this batch is rejected because its current source-bound restore path has a separate lifecycle P1, not a missing bytes wrapper. Mixing a lifecycle-boundary change into this slice would obscure authority and rollback.
- Treating a strategy-mode refresh as proof of the separately captured cadence or RiskRecovery owner is rejected; their exact snapshots remain the source of their own state.

### Migration, Compatibility, and Rollback

No data migration, wire/schema/manifest/public API/model API/lock change. Rollback removes only private bytes decode/authority/restore/readback for slots 27, 29, 28, and 30, returning candidate cleanup to after slot 26. Preserve existing source-bound methods and prior bytes scopes.

### Reopen Triggers

Reopen before changing owner order, strategy-mode callback behavior, fixed actor/adapter/coordinator/policy identities, codec/schema, permit contract, source trust, lock order, or candidate lifecycle. Slot 31 requires its own architecture decision to separate capture admission from detached restore admission while preserving both safety boundaries.

### Phase Restrictions

The Phase added only private bytes restore/readback for slots 27 → 29 → 28 → 30. Slot 31 remains excluded from that completed slice and is addressed by the separate lifecycle decision below. Slot 35, other later owners, full shared-cut/source proof, terminal continuation, E3C durability, formal Career storage, and publication remain open. `CareerStorageCapability` remains `UNSUPPORTED`; the completed slice cannot claim playable continuation.

### Implementation Closeout

Phase `E3B.36L-R.BYTES-TACTICAL-KEVIN-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. The private bytes candidate now restores/readbacks slots 27 → 29 → 28 → 30 in the adopted callback-safe order, using one-use children and the existing model seams. `mvn -q -DskipTests compile` exited 0; independent narrow review returned `PASS_WITH_RESIDUAL` with no P0–P3. No tests were added or run. Candidate cleanup and source-bound gates remain intact by static inspection. Dynamic malformed-input, permit/thread misuse, cleanup-failure, and lock behavior remain unverified; the untracked runtime source prevents full baseline-diff attribution. Slot 31's lifecycle P1, slot 35 and later owners, complete shared-cut/source proof, storage, publication, and playable continuation remain open.

## Addendum: E3B.36L-R Slot 31 Kevin Misread Restore Lifecycle Admission

### Status

`ADOPTED_WITH_GATES` (2026-12-02). This decision authorizes a private lifecycle-admission repair for the existing source-bound slot-31 restore plus its private decoded-bytes restore/readback. It does not authorize candidate execution, persistence, publication, or playable continuation. No gameplay values change.

### Context and Current State Evidence

- `StockMarketModel.restoreCareerKevinNamedActorMisreadOwner` first requires `RESTORING`, then calls `assertCareerKevinNamedActorMisreadBoundaryLocked`; that helper enters `assertCareerRootPublicIntelligenceOwnerReadyLocked`, which requires `NEW_CAREER` and a session-root-owned model. These lifecycle conditions are mutually exclusive for a detached restore candidate (`StockMarketModel.java:14470–14480, 14545–14548, 13453–13459`).
- The source-bound restore coordinator issues this owner after slots 27, 29, 28, and 30 and the required shared owners have been consumed (`GameSessionRuntime.java:10366–10430, 12402–12413`). Therefore the current source-bound restore call cannot pass the lifecycle gate even with an otherwise valid source-bound permit.
- The private bytes path currently ends at slot 30. It has a decoded cut, target readbacks, and one-use children through 30, but no slot-31 decoded child/readback (`GameSessionRuntime.java:2657, 3666–3668, 12071–12084`). The source capture route checks the current capture boundary twice and must keep both checks (`StockMarketModel.java:14435–14464`; model child around `3673–3694`).
- The fixed owner is Kevin's `CAREER_KEVIN_NAMED_ACTOR_MISREAD/PRIMARY` state. Existing restore validation checks the same Career/day/phase/epoch/tick/symbol identity, AFTER_MARKET and 1200-tick boundary, disabled Event/News policy, fixed 15-retail roster, Kevin participant/coordinator/strategy/NamedAgent bindings, initialization mode, and exact raw accumulator readback.

### Constraints

- Preserve the existing active-root capture admission and both capture stamp checks, including trusted root, quiescence/history/close readiness, root permit, and child stamp validation. Do not weaken or impersonate this authority during restore.
- Share only the domain owner validator between capture and restore. Keep separate lifecycle admission methods so their allowed model states cannot be confused.
- Restore admission is private and requires the existing `RESTORING` candidate state, `assertRestoreMutationAllowed`, Career information restrictions, and the model's actual `isRestoreCandidate()` result. Do not accept a caller-supplied boolean, root-owned marker, or synthetic capture permit as a substitute.
- Keep Event/News-disabled, no in-flight inference/temporary-mode, fixed roster/class, stable identity, reference binding, and duplicate-slot checks identical in both paths.
- Preserve owner codec, method signatures, lock order, AFTER_MARKET/1200-tick boundary, generation rebinding, null lazy initialization, and all raw initialized accumulator fields.
- For bytes, preserve one canonical revision-3 cut, source stamp and identity checks, one-use/thread/candidate binding, target generation exactly N+1 with overflow rejection, and candidate isolation/disposal. Encoded `TRUSTED_FACTORY` remains a DTO assertion and does not establish historical source trust.

### Decision

1. Extract the existing shared Kevin misread domain/owner checks into one private model validator without weakening or changing their semantics.
2. Keep a capture-specific admission that calls the unchanged active-root readiness gate and then the shared owner validator. Both existing capture checks continue to use this capture-specific route.
3. Add a restore-specific admission that, under `simulationLifecycleLock`, requires `ensureRestoringSession`, `assertRestoreMutationAllowed`, Career information restrictions, and `isRestoreCandidate()`, then obtains the target day stamp and runs the same shared owner validator. The source-bound restore permit remains exact and source-bound; the repair changes only lifecycle admission.
4. Add the slot-31 DTO to the same canonical decoded cut and private authority chain. Issue its child only after slot 30 plus slot 27/29/28, NamedAgent, participant-account, and OrderBook prerequisites are read back. Bind exact DTO/cut/candidate/thread, Career identity and complete capture stamp, and N→N+1 target generation. Reject a `TRUSTED_FACTORY` assertion as source proof.
5. Reuse the existing model restore seam and its exact raw readback. Keep `NOT_YET_INITIALIZED` as null; for initialized state preserve raw points, watermarks, evaluation, and generation rebinding. Consume authority only after local reconstruction/readback succeeds and install only into the quarantined candidate.
6. Revoke slot-31 child and authority on all outcomes. Preserve existing candidate cleanup and failure propagation. Do not publish or tick the candidate.

### Alternatives and Trade-offs

- Weakening the existing `NEW_CAREER`/root-owned capture gate to admit a restore target is rejected because it would grant detached state capture authority.
- Duplicating the complete owner checks is rejected because capture and restore could drift. A shared private owner validator keeps domain semantics aligned while lifecycle gates remain separate.
- Fixing only the source-bound branch and leaving slot 31 absent from bytes continuation is rejected for this bounded restore objective. The extra bytes child/readback authority adds code but preserves the existing source and bytes ownership boundaries.

### Migration and Compatibility

No data migration, codec/envelope revision, manifest change, public API/signature change, gameplay parameter change, or storage capability change. Valid source-bound slot-31 restore becomes reachable under its existing authority; invalid lifecycle, identity, Event/News, roster, or owner state continues to fail closed. The private bytes diagnostic extends the current disposable candidate through slot 31.

### Rollback

Rollback this Phase as a unit: remove the restore-only lifecycle admission split and slot-31 bytes decode/authority/readback, returning to the known source-bound lifecycle P1 and unsupported bytes slot. Preserve the original active-root capture gate, all capture checks, source-bound permit structure, codec, earlier byte slots, and candidate cleanup.

### Reopen Triggers

Reopen before changing the source capture gate, shared owner validator semantics, Career/News policy, roster or identity bindings, lock order, permit lifetime, raw state/null behavior, generation rebinding, codec/envelope/manifest, candidate lifecycle, source trust, or publication boundary.

### Phase Restrictions

The dedicated Phase may only split capture versus restore lifecycle admission for this owner and add slot-31 private bytes restore/readback. It must preserve source-bound authority and earlier owner state, compile once, and receive one independent narrow review; do not add or run tests under current user direction. Malformed-input, permit/thread misuse, dynamic mismatch, cleanup failure, and lock interleavings remain explicitly unverified. Slot 35 BotStrategy and later owners, complete source/shared-cut proof, Career durability, publication, and playable continuation remain open; `CareerStorageCapability` stays `UNSUPPORTED`.

### Implementation Closeout

Phase `E3B.36L-R.BYTES-SLOT31-LIFECYCLE-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. Capture retains the active-root gate and both stamp checks; detached restore now uses a separate `RESTORING` admission while sharing the original owner/domain checks. The private canonical bytes route restores slot 31 only after required prior readbacks and exact raw/null state readback. Production compile exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Dynamic lifecycle, malformed/mismatch, overflow execution, wrong-thread, cleanup-failure, and lock-interleaving behavior remain unverified. Slot 35 and later owners, complete source/shared-cut proof, durable Career storage, publication, and playable continuation remain open.

## Addendum：E3B.36L-R 私有 bytes Retail BotStrategy 恢復（slot 35）

### 狀態

`ADOPTED_WITH_GATES`：只核准 private bytes diagnostic 在隔離的 Career `RESTORING` candidate 還原並讀回 slot 35；不代表正式存檔、發布或可玩續玩已完成。此決策明確延伸 E3B.23 原先排除 restore 的界線；E3B.23 capture owner、source-bound authority 與既有 model seam 保持不變，沒有新增玩法數值。

### Context／Current State Evidence

- E3B.23 已定義 `CAREER_RETAIL_BOT_STRATEGY/PRIMARY` revision 1、固定 15 槽 paired RetailInvestor/`RegimeAwareBotStrategy` owner capture；Kevin 與 Lao Wang 分別共用第 4、3 槽，RNG 由另一 owner 管理。固定 envelope 已有 slot 35 manifest，但 `CareerBytesDecodedRestoreCut` 尚未解出該 owner，bytes diagnostic 目前只恢復到 slot 31（`CareerTypedEnvelope.java:18–55`；`GameSessionRuntime.java:2657–2689,2782–2797,2810–2819,12258–12270`）。
- `StockMarketModel.restoreCareerRetailBotStrategyOwner` 已提供受限 `RESTORING` model seam：檢查 Career 資訊邊界、News/Event disabled、stamp、AFTER_MARKET/1200、revision 與固定 roster，再逐槽 restore/readback（`StockMarketModel.java:17929–18025`）。此候選仍要求既有 bootstrap、roster 與 model binding；本 Phase 不放寬 lifecycle gate。
- 既有 source-bound permit 有 active source root、source snapshot/stamp、target N+1、同執行緒與前置 owner 檢查（`GameSessionRuntime.java:8199–8231,10967–11028`）。它不是 bytes authority，必須原樣保留。
- slot 25 的 Belief handoff 與 slot 29 的 StrategyMode callback 會刷新 cadence/tactical adapter，可能清除或改寫共享策略 cooldown；slot 31 只恢復 misread owner，不恢復該策略 state。因此 slot 35 必須排在 slots `25 → 26 → 27 → 29 → 28 → 30 → 31` 之後（`LaoWangRuntime.java:729–774`；`KevinGoalCoordinator.java:351–354`；`LegacyRetailTacticalPolicyAdapter.java:73–77`；`KevinTacticalPolicyAdapter.java:121–125`；`AdaptiveBotStrategy.java:272–280`）。

### Constraints

- 僅限 private、unpublished Career diagnostic；沿用固定 15-slot roster、既有 codec／snapshot revision、model lifecycle → wrapper → delegate lock order與 News/Event disabled 規則。
- 不新增 public raw-state API，不暴露 DTO、strategy alias 或 permit factory；不啟動 tick/gameplay，不改 source-bound gate，不接正式 storage／publish。`CareerStorageCapability` 維持 `UNSUPPORTED`。
- `TRUSTED_FACTORY` 只代表 decoded value 的結構 assertion，不證明來源、同一原始切面、跨 owner 一致性或可續玩；維持 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。

### Decision

1. 從同一 canonical envelope 的固定 slot 35 解碼 `CareerRetailBotStrategyOwnerSnapshot`。Owner kind、`PRIMARY#OWNER`、revision/capability、CareerId、generation、day/phase/tradingTicks/epoch/simulationTick/symbol 與 envelope stamp 任一不合即 fail closed；沿用既有 manifest、大小限制與 codec，不補 default、不重建 strategy。
2. 只允許既有私有 bytes diagnostic 建立 one-use authority child。它必須綁定完全相同的 canonical cut、decoded snapshot、candidate、執行緒及 source N／checked target N+1，且只在 slots `25 → 26 → 27 → 29 → 28 → 30 → 31` 與既有傳遞前置 owner readback 完成後發出。source-bound permit 的簽發、消耗、root 驗證與 model 呼叫不變；不得假裝 active root 或借用 source-bound 例外路徑。
3. 重用既有 model restore seam 與 private raw state readback，不增加一般 public API。完成 stamp/roster preflight 後先消耗 bytes child，再逐槽檢查 15 個唯一配對，使用既有 coordinator authority，並要求每個 delegate 的 raw state `equals` readback 全部成功；僅全數成功後記錄 slot 35 readback，部分成功或只驗一槽不得標為完成。
4. 逐欄保留 revision-1 DTO 的 config/activity、signal history/EMA/ATR、完整 regime×arm bandit、previous state、equity/stocks/peak、cooldown、risk pause、inventory 與 reference price 原值及 null/sentinel。Career event effect 必須維持 `Effect.none()`。不讀寫 RNG，也不宣稱 RNG stream binding 已驗證。
5. 任何中途失敗都不得重試、交付或 publish 部分變更的 candidate；依既有 finally revoke child/authority 並關閉 candidate，保留主失敗與 cleanup failure。`diagnostic complete` 只代表所列 private bytes owner 子集完成。

### Alternatives／Trade-offs

- 使用 generic `BotStrategyContinuationState` 或從 config/core 重建會正規化或容許缺項，無法保留 raw state，故不採用。
- 由 Kevin／Lao Wang 各自恢復會重複還原共享策略槽，故不採用。
- 放寬 roster/lifecycle、借 source-bound permit 或提前於 callback restore 會造成權限錯置或 cooldown 被覆寫，故不採用。新增 bytes child 與逐槽 readback 有額外私有驗證成本，但失敗只影響可丟棄 candidate。

### Migration／Compatibility／Rollback／Reopen Trigger

不改 envelope/schema 版本、manifest、GDD、存檔遷移或公開行為。Legacy/Sandbox、既有 capture/source-bound restore、正式 gameplay 與 API 相容。Rollback 僅移除此 bytes slot-35 decode/authority/readback 編排，保留 E3B.23 owner capture 與既有 model seam；缺 owner/readback 時拒絕，不補值。固定 roster、identity/raw fields、codec、RNG ownership、callback writer 順序、鎖序、News/Event policy、authority lifetime、source/public boundary 或 seal/publish/storage 改變時，必須重開 ADR。

### 後續 Phase 限制

建議 Phase：`E3B.36L-R.BYTES-RETAIL-BOT-STRATEGY-RESTORE-1`。只可完成 slot 35 canonical decode、private one-use authority、依 callback-safe 順序 restore 與完整 15 槽 raw readback、失敗關閉與 cleanup；沿用 envelope 對全部 slots 的既有解碼驗證，但不為 slots 32–34 簽發 restore authority 或安裝其候選狀態。source/shared-cut 真實性、all-owner consistency、Career storage、publication 與 playable restart 均不納入。依使用者指示不新增／執行測試；compile 與獨立窄幅 review 作為 Phase evidence。Malformed input、wrong thread、部分 mutation/cleanup failure、lock interleaving 與 RNG cross-binding 保留為未驗證風險。

### Implementation Closeout

Phase `E3B.36L-R.BYTES-RETAIL-BOT-STRATEGY-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. The private canonical-bytes candidate now decodes and validates slot 35 before mutation, rejects any raw config/activity value that the existing constructors would clamp or replace, and restores/readbacks all fifteen paired strategies after slots 25 → 26 → 27 → 29 → 28 → 30 → 31. Source-bound authority and the model API remain unchanged; slots 32–34 are not installed. Production compile exited 0; independent re-review returned `PASS_WITH_RESIDUAL`, no P0–P3. The first review's P1 normalization and P2 wording findings were corrected. No tests were added or run. Dynamic malformed-input, wrong-thread, partial-mutation, cleanup-failure, lock-interleaving, and RNG cross-binding remain unverified; storage, publication, source/shared-cut proof, and playable continuation remain open.

## Addendum：E3B.36L-R Private Bytes Retail Configuration、PersonalAI 與 Retail Core 恢復（slots 34 → 33 → 32）

### Status / Context

`ADOPTED_WITH_GATES`：只核准 private bytes diagnostic 在未發布 Career `RESTORING` candidate 還原及讀回 slots 34、33、32。實作已依本 addendum 完成；不代表動態驗證、正式存檔、發布或可玩續玩已完成。E3B.21/22/24 原決策分別授權 Retail Core、Retail Config、PersonalAI owner capture，沒有授權 bytes restore；本 addendum 只擴展隔離診斷，不改 capture boundary。

### Current State Evidence

- 固定 envelope 包含 slot32 `CAREER_RETAIL_CORE/PRIMARY#OWNER`、slot33 `CAREER_PERSONAL_AI/PRIMARY#OWNER`、slot34 `CAREER_RETAIL_CONFIG/PRIMARY#OWNER`。bytes diagnostic 目前在 TransactionHistory 後直接接 MainForce/NPC，尚未安裝這三個 owner；source-bound rebuild 已明確採用 `RetailStrategyConfig → PersonalAI → RetailCore`，再進後續 actor/NPC owners（`GameSessionRuntime.java:12085–12115,12301–12314`）。
- 此順序有資料依賴：`RetailInvestorAI` 的 PersonalAI 繼承狀態和 15 個 RetailCore actor state 會比對其 present raw config cache 與已安裝 model config；不匹配即拒絕，absent cache 則需保留 null/zero。不得由 account、defaults 或 BotStrategy 推導 raw actor state（`RetailInvestorAI.java:469–480,519–532,548–551`）。
- 三個既有 model seams 已有 `RESTORING`、Career information restriction、News/Event disabled、AFTER_MARKET/1,200 stamp、固定 identity 與 readback gate。slot34 檢查 config/activity 和 `randomTradeProb` 等值；slot33 綁定 `PLAYER:1`／`ACCOUNT:PLAYER:1`、PersonalAI 子類與 player context；slot32 綁定 15 個 RetailInvestor/account 並逐 actor 讀回（`StockMarketModel.java:17656–17782,17785–17843,17846–17925`）。

### Constraints

- 僅限同一 canonical envelope 的私有 source-free diagnostic 與 unpublished `RESTORING` candidate。`CareerStorageCapability` 維持 `UNSUPPORTED`；不啟動 tick、交易、RNG draw、publish、storage 或 runnable continuation。
- 保留 Event/News disabled policy、model/actor binding、鎖序、DTO/codec/manifest revision、source-bound permit branch 與 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。encoded `TRUSTED_FACTORY` 只作 DTO assertion，不證明 source authenticity 或 all-owner exactness。
- 各 owner 獨立保存。不得改 personality/profile、model/account/book/clock binding，或在 owner 間互相推導狀態；任何 mismatch 都 fail closed。

### Decision

1. 將 slots 34、33、32 由同一 canonical envelope 依既有 typed codec 解碼至 `CareerBytesDecodedRestoreCut`；各自驗 exact owner kind、`PRIMARY#OWNER`、revision/capability、CareerId、source generation、day、phase、trading ticks、phase epoch、simulation tick、symbol 與 envelope capture stamp，且符合 AFTER_MARKET/1,200。缺 owner、unknown、mismatch 或不同 cut 一律拒絕。
2. 在 bytes diagnostic TransactionHistory readback 後、MainForce/NPC 與 slots24–31/35 前，嚴格依 `34 RetailStrategyConfig → 33 PersonalAI → 32 RetailCore` 執行；將三個各自成功的 readback 加入 `readbackCompleteBeforeNpcDecisions` gate。後續現有 slots24–31 → 35 callback-safe 順序保持不變。
3. 每個 owner 各用一個 private one-use bytes child，沿用既有 permit class 的 private bytes issuer branch 與既有 model seam；檢查 authority、同一 cut/snapshot/candidate/thread、來源 N 與 `Math.addExact(N,1)` target N+1，並拒絕 stale、revoke、reuse 或跨 owner/cut/thread/candidate。source-bound permit、active-root validation 與 public model signature 完全不變，不偽造 active root。
4. slot34 必須在 accounts/OrderBook 及既有前序 readback 完成後才可恢復；slot33 要求 slot34 已消耗且 exact readback；slot32 要求 slot33 已消耗且 readback，以及既有 accounts/OrderBook 前置條件。`record*Readback` 只能在相應 seam 正常返回、child consumed 且 prerequisite readbacks 成功後執行。
5. 沿用既有 seam 的精確狀態契約：slot34 所有 model config/activity 欄位與 `randomTradeProb` 必須相容且等值；slot33 保留 PersonalAI subclass mean-cost、nullable take-profit 與完整 inherited ActorState、PLAYER/account/model/book/stock/clock context；slot32 綁定 15 個唯一 RetailInvestor/account，逐 actor 比對完整 ActorState，包含 null、cache-present/absent、stale `botOrderTicks` 與 profile RNG transfer latch。不得用 consumed permit 或 snapshot 自相等替代 seam readback。
6. 任一 owner 可能在 consume 後局部寫入；失敗即丟棄 candidate、不重試、不記 readback。finally 撤銷所有 children/authority 並關閉隔離 candidate；cleanup failure 沿用 suppressed/propagation 語義，不聲稱必然清除。Cross-owner reconciliation 與 RNG object-to-stream proof 留待另階段。

### Alternatives／Trade-offs

- 把三個 owner 放在 slot35 後會偏離 source-bound 次序，並可能讓 PersonalAI/RetailCore 以未安裝或不匹配 config cache 還原，故不採用。
- 由 defaults、帳戶或 BotStrategy 推算玩家／actor 欄位會丟失 nullable、stale map、cache 與 raw 值，故不採用。
- 共用單一 permit 不足以分別限制 config→PersonalAI→RetailCore 的先後、單次消耗及半途失敗；選用三個窄 child，增加少量私有 gate 但保持 owner 與 failure boundary。

### Migration／Compatibility／Rollback／Reopen Trigger

不新增 schema/manifest/codec 版本、公開 API、玩法值或存檔格式；沿用 fixed envelope 與 revision-1 owner DTO。Legacy/Sandbox、Career gameplay 與 source-bound capture/restore 不變。Rollback 僅移除三個 bytes decode/child/readback 與編排；candidate 仍只能按剩餘 owners 診斷，不能缺值補 defaults 或宣稱完整續玩。若 owner 欄位、config/cache 依賴、identity/roster/clock、profile/RNG ownership、callback 順序、鎖序、News/Event、permit lifetime 或 storage/seal/publish boundary 改變，重開本 ADR。

### 後續 Phase 限制

建議 Phase：`E3B.36L-R.BYTES-RETAIL-PLAYER-CORE-RESTORE-1`。只可 restore/readback slots `34 → 33 → 32` 並接入既有 callback-safe bytes 順序；其後沿用既有 NPC/owner 順序到 slots24–31→35。AC 必須覆蓋同 cut/stamp、三個 one-use child 的 N→N+1/thread/candidate binding、config cache 相依、PersonalAI 父子狀態、15 個 RetailCore actor 全欄位讀回、source-bound preservation 與 all-outcome cleanup。依使用者要求不新增或執行測試，僅一次 production compile 與一次獨立窄幅 review；malformed/wrong-thread、partial write/cleanup、lock interleaving、RNG cross-binding 保留為未驗證。完成只代表三個 private owner diagnostics，不代表 shared-cut/source proof、all-owner seal、E3C durability、正式存讀、publication 或 playable restart。

### Implementation Closeout

Phase `E3B.36L-R.BYTES-RETAIL-PLAYER-CORE-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. The private bytes diagnostic restores slots 34 → 33 → 32 after TransactionHistory readback and before MainForce/NPC; every owner is gated on the previous exact model readback. Production compile exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, no P0–P3. No tests were added or run. Source-bound permit paths, public model signatures, DTO/codecs, and the fixed manifest remain unchanged. The candidate is still isolated and destroyed. Malformed payloads, wrong-thread/permit misuse, partial mutation, cleanup failure, lock interleavings, and RNG cross-owner binding remain dynamically unverified; source/shared-cut proof, candidate seal, E3C durability, formal save/load, publication, and playable continuation remain open.

## Addendum: E3B.36L-R In-Process Detached Continuation Diagnostic Entry

**Status:** `ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This authorizes one explicit engineering-only in-process diagnostic entry on an existing `GameSessionRuntime`; it does not authorize Career save/load, publication, or gameplay execution.

### Context / Current State Evidence

- `captureCareerRawContinuationCandidateFrame()` captures an existing trusted Career root at one generation and releases the root lock before detached reconstruction.
- `createCareerRestoreTarget()` performs the existing typed-envelope encode/decode readback, source-bound owner restoration, AC4/AC6 checks, terminal-state readback, and private diagnostic seal, but currently has no caller.
- The sealed candidate remains `RESTORING`/quarantined and can only be closed. `CareerStorageCapability` remains `UNSUPPORTED`.
- E3B.36L-R's diagnostic-seal Phase explicitly requires an ADR reopen before adding a caller. There is no existing non-UI, non-gameplay diagnostic invocation route.

### Decision

Add one public, parameterless `void runCareerContinuationDiagnostic()` on `GameSessionRuntime` as an explicit in-process engineering diagnostic. It may only use that runtime's current trusted ACTIVE Career root and generation. A per-root non-blocking single-flight guard rejects overlap without waiting while holding the root lock.

The method captures the current source generation once; it never retries against a changed generation. It requires the existing capture admission to establish trusted Career identity, `AFTER_MARKET`, and complete source evidence. It derives the checked target generation with `Math.addExact(N, 1)`, the seed from the same source bootstrap evidence, and the logical clock from the same identity/day owner. After capture releases the source root lock, the same entry encodes only that captured frame and invokes the existing private source-free bytes-decoded owner diagnostic. That isolated candidate must finish readback and close before the entry invokes the existing source-bound detached restore coordinator on the issuing thread. All existing owner readbacks, required AC6 links, terminal checks, and diagnostic seal remain mandatory for the source-bound candidate, which is immediately closed in try-with-resources. The bytes-only child remains owner-diagnostic scope only; it does not install terminal state or establish source authenticity.

The method returns no source, envelope, bytes, model, owner, or detailed diagnostic state. Success only means this diagnostic invocation and target cleanup returned normally. Ordinary runtime failures are converted to one fixed safe `IllegalStateException` message with no cause or suppressed details; fatal `Error` values are not caught or reported as success. The single-flight flag is always released.

This is an in-process engineering entry only. Do not call it from `FormalTradingCommandGateway`, controller, UI, scheduler, tick, order, callback, persistence, publication, or player-query routes. It performs no filesystem/network I/O, submits no task, starts no scheduler, and executes no target tick. If source review cannot establish these restrictions, do not implement or expose the method.

### Alternatives / Trade-offs

- Leaving the restore factory without a caller preserves the narrowest API but does not make the AC4/AC6 diagnostic path explicitly invocable.
- Calling the diagnostic from ordinary Career capture or a gameplay lifecycle would add hidden latency and couple diagnostics to normal play; rejected.
- Returning detailed failure state or the candidate would expose private owner data and break quarantine; rejected.
- The public method adds a small in-process API surface, accepted to provide one explicit trigger without introducing a UI or gameplay hook.

### Migration / Compatibility

No snapshot, owner, codec, envelope, or storage schema changes. Existing Career, Sandbox, Legacy, V1/V2 save, player command, and UI behavior remain unchanged. No change to `CareerStorageCapability`, which remains `UNSUPPORTED`.

### Rollback

Remove only `runCareerContinuationDiagnostic()`, its single-flight state, and this addendum/Phase evidence. Preserve all existing owner restore seams, source-bound permits, AC4/AC6 gates, terminal checks, and diagnostic seal.

### Reopen Trigger

Reopen before adding any second caller, returning diagnostic data, accepting external source/seed/model/bytes, changing same-thread or single-flight behavior, connecting this method to player/gameplay/UI/scheduler/tick/persistence/publication paths, or changing storage capability.

### Follow-up Phase

`E3B.36L-R.AC4-AC6.DIAGNOSTIC-ROUNDTRIP-1` may implement only this entry and its source-bound capture → typed envelope round-trip → detached restore/seal → immediate discard path. Compile and one independent narrow source review are required; no tests or native UI are added or run under the current user direction. No result from this Phase may be described as completing parent AC4/AC6, formal save/load, publication, or playable continuation.

### Implementation Closeout

The entry is implemented in `GameSessionRuntime.runCareerContinuationDiagnostic()`. It first runs the existing private bytes-decoded owner diagnostic from the exact capture's canonical envelope, clears the temporary bytes, then runs the source-bound restore/seal. Production compile exited 0; independent review returned `PASS_WITH_RESIDUAL`, no P0–P3. The review confirmed statically that bytes are not externally supplied, the first candidate is disposed before the second is constructed, existing source-bound AC4/AC6/terminal/seal checks remain in order, and the traced restore/close routes have no filesystem/network I/O, submitted executor task, or scheduler start. A cleanup `Error` directly suppressed on a caught `RuntimeException` is rethrown before safe-message mapping. No tests or dynamic invocation were performed. Both candidates remain private and are immediately discarded; Career storage remains `UNSUPPORTED`, and parent AC4/AC6, save/load, publication, and playability are not claimed complete.

## Addendum: E3B.36L-R Bytes Diagnostic Daily-Close-Summary Owner (Slot 17)

### Status

`ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This authorizes only slot-17 bytes decoding and readback in the existing isolated, immediately-discarded diagnostic candidate. It does not authorize all-owner completion, AC6, terminal-state bytes restore, Career storage, publication, or playability.

### Context and Current-State Evidence

- The fixed revision-3 envelope already has slot 17 `CAREER_DAILY_CLOSE_SUMMARY/PRIMARY#HISTORY`; its owner codec and `CareerDailyCloseSummaryHistoryOwner.restoreDetachedSnapshot` seam exist.
- The current source-free bytes diagnostic validates the canonical 37-slot envelope and restores an existing owner subset, but slot 17 is not installed. `CareerBytesDecodedRestoreTarget.readbackComplete()` is not a full-manifest or AC6 gate.
- The existing slot-17 restore permit is bound to `CareerDetachedRestorePermit` and a source-bound target. It cannot be borrowed for a bytes-only target.
- E4.12 terminal-state handling later reads the target daily-close-summary owner. Slot 17 is therefore a prerequisite to any future source-free terminal-state restore, but this addendum does not authorize that terminal restore.

### Constraints

- Preserve envelope revision, the fixed 37-slot manifest, owner codec, source-bound permit branch, source-bound restore order, and Career `UNSUPPORTED` storage state.
- The bytes candidate remains isolated, quarantined, and unreturnable; dispose it on success or failure. Do not synthesize an active-root/source stamp from decoded bytes.
- Slot 17 is full-career `COMPLETE` history: retained entries equal the confirmed closed-day count. Preserve valid sequence gaps from reservation retry; sequences remain strictly increasing, `confirmedHighWater` follows the existing empty/last-confirmed rule, and `lastAssignedSequence` may exceed it. Do not require contiguous sequence numbers or equate high-water to entry count.
- Do not use bounded transaction, quote, or activity retention as a reason to reject a valid daily-summary snapshot.
- Rebase only coverage-start and entry before/after generations from N to checked N+1. Preserve every other field and the original source snapshot.

### Decision

1. Decode slot 17 from the same canonical bytes cut as the other owners and validate it with the existing daily-summary identity/coverage validator against the decoded IdentityDay owner.
2. Issue one private bytes-only child after slot-16 IdentityDay restoration and exact readback. Bind it to the exact decoded cut, source snapshot, rebased target snapshot, private candidate, new owner, issuing thread, CareerId, and checked source-N/target-N+1 generations.
3. Extend the existing restore-permit implementation with a private bytes issuer/consumer branch. Keep the existing source-bound branch and public owner restore signature unchanged.
4. Reuse the existing generation-rebase helper and owner restore seam. Record slot-17 readback only after the owner restore returns, the exact rebased snapshot is read back from the target owner, and the aggregate holds that same owner instance.
5. Any validation, permit, restore, readback, or cleanup failure revokes authority and discards the whole private candidate. Do not try to roll back a partially mutated isolated owner or let the candidate escape.
6. Keep `CareerDetachedSessionOwnerAggregate.isComplete()` and its `sourceStamp == null` bytes boundary unchanged. Slot-17 success alone must never satisfy all-owner, AC6, seal, source-trust, or publication gates.

### Alternatives and Trade-offs

- Reusing the source-bound permit would conflate active-root authority with decoded bytes, so it is rejected.
- Duplicating the existing owner restore logic would drift from owner validation and rebase behavior, so reuse the existing seam and validator.
- This slice restores one missing root owner and establishes no durable or trusted-load claim; the candidate remains disposable.

### Migration and Compatibility

No save format, codec, owner, public API, source-bound behavior, Career lifecycle, or Legacy/Sandbox behavior changes. No existing data migration is required.

### Rollback

Remove only slot-17 bytes decode, its private bytes permit branch, install/readback state, and coordinator ordering. Keep the source-bound restore path, owner codec, owner seam, and Career `UNSUPPORTED` storage state.

### Reopen Trigger

Reopen before changing the owner schema or retention semantics, generation rebasing, sequence/high-water rules, permit/public API contract, candidate lifecycle, terminal restore, AC6/all-owner completion, storage, or publication.

### Phase Restriction

Implement only `E3B.36L-R.BYTES-DAILY-CLOSE-SUMMARY-RESTORE-1`. Use one production compile and one independent narrow review; do not add or run tests under the current user direction. Malformed bytes, wrong-thread/permit misuse, partial mutation before disposal, and cleanup failures remain explicit residuals. Do not claim all-owner completeness, AC6, terminal bytes restore, storage, publication, or playable continuation.

### Implementation Closeout

`E3B.36L-R.BYTES-DAILY-CLOSE-SUMMARY-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. The private bytes diagnostic restores slot 17 after transaction-history readback and before Retail Strategy Config, using the existing validator, binary codec, generation rebase, and detached owner seam. The target reads back the full rebased snapshot and confirms the same owner instance is installed in its isolated aggregate. Production compile exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests or diagnostic invocation were performed. Malformed bytes, permit misuse, partial mutation, and cleanup remain dynamically unverified; the runtime file is untracked, so baseline diff attribution is unavailable. Source-bound behavior remains separately implemented. All-owner completion, AC6, terminal bytes restore, trusted source proof, Career storage, publication, and playable continuation remain open.

## Addendum: E3B.36L-R Bytes PlayerResearch Owner Restore (Slot 2)

### Status

`ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This authorizes only slot-2 PlayerResearch restoration into private quarantine fields on the existing isolated bytes diagnostic target.

### Context and Current-State Evidence

- The canonical revision-3 envelope includes slot 2 `CAREER_PLAYER_RESEARCH/PRIMARY`; its owner codec, stable research-identity sequence restore, and notebook detached restore/readback already exist.
- The current bytes diagnostic restores identity/day, participant accounts, OrderBook, committed player trades, player LIMIT history, transaction history, and slot-17 daily close-summary history before Retail Strategy Config. Slot 2 is decoded by the envelope but is not yet restored by the bytes target.
- The existing `CareerPlayerResearchOwnerRestorePermit` is bound to a source-bound root/target. The shared detached owner aggregate's `installPlayerResearchOwner` requires a `TRUSTED_FACTORY` lineage; the origin encoded in bytes is an assertion and cannot establish that trust.
- Later public-intelligence slot 3 depends on PlayerResearch and daily close-summary; tick-input slot 0 and player inference slot 1 follow those owners. Cross-owner evidence-source reconciliation remains an AC6 gate.

### Constraints

- Preserve the revision-3 envelope, fixed manifest, slot-2 schema, source-bound permit branch, public model API, Legacy/Sandbox behavior, and Career `UNSUPPORTED` storage capability.
- Restore only after existing identity/day, accounts, OrderBook, player-trade, player-LIMIT, transaction-history, and slot-17 readbacks. Bind exact cut, source DTO, candidate target, notebook, stable sequence, issuing thread, CareerId, and checked source-N/target-N+1 generations.
- Preserve hypotheses, evidence order and values, receipts, revisions, stable IDs, allocator state, and source generation semantics using the existing notebook restore seam and exact readback. Rebind only generation-scoped state as the existing seam defines.
- Do not create a `CareerLineage`, call `installPlayerResearchOwner`, install the notebook or sequence into the model/shared aggregate, interpret encoded `TRUSTED_FACTORY` as provenance, or allow bytes diagnostic completion to satisfy `isComplete()`.
- Keep the restored notebook and sequence only in private quarantine fields on `CareerBytesDecodedRestoreTarget`; clear those references and revoke authority on every result. Slot 3 must not gain access in this Phase; any future private accessor/caller needs its own decision.
- Do not reject a valid research owner because a bounded public source history was legitimately evicted. Receipts establish stored references only; source facts remain unreconciled until AC6.

### Decision

1. Decode slot 2 from the same canonical cut and validate its existing capture identity against the cut's CareerId, generation, day, phase, trading ticks, phase epoch, simulation tick, and symbol.
2. Add a private bytes issuer/consumer branch to the existing restore-permit type. Reuse the existing stable-sequence construction and notebook restore seam; require complete snapshot readback before recording slot-2 success.
3. Store the exact restored `PlayerResearchNotebook` and `CareerResearchIdentitySequence` in the bytes target's private quarantine fields only. Do not alter the shared detached aggregate or model API.
4. Preserve the source-bound permit constructor, binding, installation, and consumption behavior independently.
5. On validation, permit, restore, readback, or cleanup failure, revoke authority, clear quarantine references, and discard the candidate. Partial mutation is contained by immediate candidate disposal; no rollback guarantee is claimed.

### Alternatives and Trade-offs

- Extending the shared aggregate to accept an `UNKNOWN` lineage would change its trust contract and could affect source-bound completeness. Rejected.
- Reusing a decoded `TRUSTED_FACTORY` lineage would turn an encoded assertion into source authority. Rejected.
- A private target quarantine preserves exact bytes diagnostics while keeping the existing trusted aggregate and `isComplete()` gate unchanged. The trade-off is that future slot-3 work must receive separate same-cut private access authority.

### Compatibility and Migration

No envelope/schema, owner codec, manifest, public API, source-bound behavior, data migration, gameplay, or other-mode behavior changes. Career storage remains `UNSUPPORTED`.

### Rollback

Remove only the slot-2 bytes decode, private bytes permit branch, quarantine fields, coordinator ordering, and readback gate. Preserve the owner codec, existing source-bound restore path, envelope, and all prior bytes scopes.

### Reopen Trigger and Phase Restriction

Reopen before exposing the notebook to another owner, installing lineage or the aggregate/model state, treating decoded origin as provenance, changing stable-ID/generation semantics, or claiming AC6/all-owner completion. Implement only `E3B.36L-R.BYTES-PLAYER-RESEARCH-RESTORE-1`. Do not change slot 3, slots 0/1/10/12, terminal restore, storage, publication, scheduler, UI, or gameplay. Use one production compile and one independent narrow review; add/run no tests. Dynamic malformed-input, permit misuse, partial-mutation, and cleanup behavior remain residuals.

### Implementation Closeout

`E3B.36L-R.BYTES-PLAYER-RESEARCH-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. Slot 2 is restored after slot-17 daily close-summary readback and before slot 34. The existing notebook seam round-trips and reads back the full research state, while the stable sequence and notebook remain only in private bytes-target quarantine. The source-bound permit and trusted aggregate installation branch remain separate; no slot-3 access was added. Production compile exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, with no P0–P3 findings. No tests or diagnostic invocation were performed. Malformed input, permit misuse, partial mutation, and cleanup remain dynamically unverified; the runtime file is untracked, so baseline diff attribution is unavailable. Source trust, slot 3, AC6/all-owner, Career storage, publication, and playable continuation remain open.

## Reopen Addendum: E3B.34-S Slot 3 Presence Assertion for Private Bytes Restore

### Status and Scope

`ADOPTED_WITH_GATES` (2026-12-02). This narrowly reopens E3B.34-S's revision-7/schema-1 decision to permit an isolated bytes-only slot-3 diagnostic readback. It does not weaken the source-bound trusted proof, establish that encoded bytes came from a trusted root, or authorize a runnable target, storage, publication, AC6, or playable continuation.

### Context and Current-State Evidence

- `CareerPublicIntelligenceOwnerSnapshot` revision 7 and its `DecodedValues` do not preserve whether `SimulationOwnedPublicIntelligenceJournal.careerCommittedSourceState` was null at capture.
- The live journal captures its owner under synchronization. Detached restoration uses a permit-provided boolean to recreate or omit the separate committed-source state, and readback verifies that state.
- E3B.34-S derives this value only from a trusted tick-zero bootstrap plus same-cut 36I and complete archive evidence. It explicitly defines missing proof as `UNKNOWN`, never false.
- A bytes-decoded candidate has no live bootstrap proof, so it cannot infer the missing bit from archive high-water, transition count, or other encoded owner fields.
- Evidence: `CareerPublicIntelligenceOwnerSnapshot.java`, `SimulationOwnedPublicIntelligenceJournal.java`, `CareerPublicIntelligenceOwnerSnapshotBinaryCodec.java`, and the E3B.34-S addendum above.

### Constraints and Decision

1. At the existing synchronized journal capture cut, record the raw value `careerCommittedSourceState != null` as a binary field in slot 3 owner revision 8 and codec schema 2. Do not derive it from archive, L1/L2, ticks, counters, or other owners. Encode only canonical boolean values. The public `DecodedValues` record changes shape as part of this versioned DTO contract; do not add a public model/gameplay accessor for the journal state.
2. Revision 7/schema 1 has `UNKNOWN` presence. A bytes exact-restore request with that revision must reject before mutating or creating the restore target. Do not migrate it, default it to false, or infer it from high-water.
3. Keep the source-bound E3B.34-S proof intact: require its existing live bootstrap, 36I, complete archive, identity, lifecycle, and one-use authority checks, then require the proved result to equal the revision-8 raw assertion. The assertion never replaces or reduces source evidence.
4. In the bytes branch, treat the field only as an untrusted input assertion. Use a separate one-use private authority bound to the same canonical cut, decoded DTO, slot-9 source, candidate, journal, thread, CareerId, and checked N→N+1 generation. Restore to a private quarantine journal, compare the complete target state and source-reference aliases, then discard it with the candidate. Never install it into the shared aggregate or model, or permit tick, consumer, commit, scheduler, storage, publication, or continuation access.
5. Require the existing identity/day, slot-17, slot-2 quarantine, and slot-9 quote/depth projection/query readbacks before issuance. Slot 2 must be complete but its notebook must remain private; slots 0 and 1 need not be installed. Resolve slot-3 source references only against the same decoded slot-9 prefix: preserve UNKNOWN rows; resolve EXACT rows only when identity, sequence, facts, and complete retail depth match; reject missing or conflicting rows. Preserve same-ID aliases and distinct IDs, and require canonical codec round-trip.
6. Reuse the existing journal restore seam and its documented generation-rebase rules. Read back journal, L1/L2, fact provider/cache/receipts, transition archive, raw presence, and source-handle aliases. Record success only after the permit is consumed and the full readback passes. On any failure revoke authority and dispose the entire candidate; do not retry partial state or claim rollback atomicity.
7. Keep source-bound and bytes permit branches separate. They cannot borrow or impersonate each other's authority. Do not change `isComplete()`, create `CareerLineage`, or claim trusted provenance from the encoded assertion.

### Alternatives and Trade-offs

- Inferring presence from archive high-water violates E3B.34-S's trusted-evidence gate.
- Defaulting to false changes behavior for non-null source state, including valid empty-prefix or prevented-pass cases.
- Installing the journal in the shared aggregate would require a null `sourceStamp` in the bytes aggregate or would cross the trust/completeness boundary.
- The chosen versioned field adds a one-bit value and changes the public `DecodedValues` record contract. Old schema-1/revision-7 data remains unknown and cannot use this exact bytes restore path; it is not silently upgraded.

### Compatibility, Migration, and Rollback

Keep the fixed owner key, outer envelope manifest/revision, and all unrelated slot schemas unchanged. Source-bound captures emit slot-3 revision 8/schema 2 and preserve every existing proof requirement. Schema-1/revision-7 remains unsupported for exact restore; there is no automatic migration. Legacy/Sandbox, UI, Career storage, and publication behavior do not change. Rollback removes the revision-8 field/codec and private bytes branch while retaining the original trusted source-bound proof; revision-8 bytes must not be represented as readable by the old codec.

### Reopen Triggers and Phase Boundary

Reopen before treating the raw bit as trusted source evidence, exposing the journal beyond its private quarantine, installing it into a shared aggregate/model, enabling tick/commit/publication, changing committed-source null semantics, or revising old-schema compatibility. The implementation Phase is limited to slot-3 capture/DTO/codec and private bytes issuer, source bridge, quarantine, and exact readback. Do not expand slots 0/1/10/12, terminal restore, AC6/all-owner, storage, publication, scheduler, UI, or gameplay. Per the user direction, run one production compile and one independent narrow review only; add and run no tests. Dynamic malformed-input, foreign-thread, partial-mutation, and cleanup cases remain residual risk.

### Implementation Closeout

`E3B.36L-R.BYTES-PUBLIC-INTELLIGENCE-RESTORE-1` is `DONE_WITH_RESIDUAL_RISK`. Revision 8/schema 2 captures the raw committed-source presence in the synchronized journal cut. Source-bound restore still derives it only from the original trusted bootstrap/36I/archive proof and rejects disagreement. The bytes-only path decodes slot 3 after slot 17, slot 2 quarantine, and slot 9 source readbacks; its separate one-use bridge/read permit restores and reads back the journal in private quarantine, then clears the reference on close. Production compile exited 0 before the last revision-constant and cleanup-order micro-edits; independent narrow review inspected final source and returned `PASS_WITH_RESIDUAL`, no unresolved P0–P1 or actionable P2–P3. No tests or diagnostic invocation were run. Malformed bytes, foreign-thread/permit misuse, partial mutation, cleanup exceptions, and dynamic round-trip remain unverified. Old revision-7/schema-1 bytes remain unsupported for exact restore. Career storage is still `UNSUPPORTED`; this does not complete source authenticity, AC6/all-owner, storage, publication, or playable continuation.
## Addendum: E3C.4 Source-Free Career Candidate Rehydrator

### Status

`ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This authorizes a complete, private, source-free Career candidate rehydrator for the existing typed envelope. It does not authorize trusted provenance, Career storage, candidate publication, execution, or playable continuation.

### Context and Current-State Evidence

- The current runCareerContinuationDiagnostic entry builds and discards a bytes-decoded owner subset, then separately runs the live source-bound coordinator. The bytes candidate is not the target that passes source-bound AC4/AC6 and terminal checks.
- CareerTypedEnvelope has a fixed 37-slot manifest. The bytes coordinator already restores and reads back 33 owners, with slots 2 and 3 held in private quarantine. The missing target restores are slot 0 public-intelligence tick-input projection, slot 1 player named-actor inference, slot 10 G-06 anonymous player activity, slot 12 disabled Event/News policy, and the terminal section.
- Identity/day is slot 16; RNG is slot 11. Both already have bytes restore/readback and are not missing.
- CareerDetachedSessionOwnerAggregate.isComplete requires trusted lineage and a source stamp. The bytes target lacks that provenance; PlayerResearch and the public-intelligence journal are quarantined and must not be installed through the trusted aggregate seams.
- Slot 0 restore creates a detached projection and treats encoded TRUSTED_FACTORY origin as a value assertion. It is not an active producer or trusted history. Slot 12 is a disabled-policy owner, not an enabled News runtime.
- The bytes cut fixes target generation to source N+1. Live-root publication allocates current M+1; when N differs from M these generations are not interchangeable.
- Slot 8/9 mutable owners also remain restore-only quarantine, and slot 0 remains a projection. Completing this Phase cannot claim that all active producers have been resumed.

### Constraints

Preserve the 128 MiB encoded and 256 MiB decoded limits, the fixed 37-owner manifest and current slot schemas, AFTER_MARKET/1,200-tick cut, current raw values/order/aliases, Career information boundary, and every existing source-bound AC4/AC6 and terminal gate. Keep CareerStorageCapability UNSUPPORTED and E3C no-I/O preflight unchanged. Do not interpret decoded origin, slot-3 presence, checksum, repository enum, or scratch rename as trusted provenance or strict durability. Do not start a scheduler, tick, transaction, callback, or player command from the candidate.

### Decision

1. Refactor restoreCareerBytesDecodedOwnersForDiagnostics(byte[]) into a private source-free candidate builder returning a closeable private CareerBytesDecodedRestoreTarget to an in-process controlled caller. The target carries fixed trust state DECODED_UNTRUSTED and lifecycle BUILDING → STRUCTURALLY_COMPLETE → CLOSED. It exposes no mutable model or owner references outside the private target boundary and is never returned to a live root.
2. Treat the bytes target itself as the logical aggregate for the exact 37 owner keys plus terminal section. Its readback ledger becomes complete only after each target restore seam has run and returned exact readback. Slots 2 and 3 count as strongly held quarantined instances in this logical aggregate; they are not installed into CareerDetachedSessionOwnerAggregate or StockMarketModel. Do not synthesize sourceStamp or trusted lineage; the existing rootOwners.isComplete remains false.
3. Restore missing owners from the same canonical cut: slot 0 as a detached tick-input projection; slot 1 as the player inference owner; slot 10 through the existing anonymous activity seam after RetailCore and before callback-sensitive named-agent owners; and slot 12 through the disabled Event/News policy restore/readback seam. Preserve source order and the existing one-use, same-cut, same-thread private authority pattern. The slot-0 TRUSTED_FACTORY value remains an assertion and cannot create an active history producer.
4. Add a bytes-only terminal child authority after the owner readbacks and any checks derivable from the decoded cut and target. OPEN requires no outcome and false target ended latches. COLLAPSED requires a consistent close summary, empty working orders/reservations, valid pacing intent, and matching outcome; preserve the outcome fields and raw portfolio value while rebinding only the already authorized source N to target N+1 fields. Read back the installed latches and target outcome. Missing or contradictory required values reject and discard the candidate; never infer defaults.
5. Mark the candidate STRUCTURALLY_COMPLETE only after all 37 keys, disabled policy, detached terminal state, and applicable target readbacks are present. This label is not CareerDetachedSessionOwnerAggregate.isComplete, trusted provenance, source-bound AC4/AC6, a diagnostic seal, active producer continuation, or permission to publish or execute.
6. Make the existing diagnostic the builder's first caller. It immediately closes the completed bytes candidate on success and closes/revokes it on every failure, preserving primary and suppressed cleanup failures. Keep the subsequent source-bound diagnostic path and all its gates unchanged.
7. Keep source N+1 only inside this diagnostic candidate. Do not publish it into a live root whose current generation is M, and do not assume N equals M. Any future load publication must separately define the mapping to M+1, including overflow and stale-command behavior.

### Alternatives and Trade-offs

- Further per-slot disposable diagnostics are rejected because they never yield one complete same-cut candidate that a future loader can reuse. A single fixed-manifest builder spans more owners but reduces duplicate assembly paths.
- Installing slots 2/3 through the trusted root aggregate, fabricating sourceStamp/lineage, or letting null sourceStamp satisfy isComplete is rejected because decoded bytes do not establish source trust.
- Treating slot 0 projection as a live producer, or treating disabled policy bytes as enabled News, is rejected. These owners remain non-executable until a separate provenance/publication decision.
- Opening formal service or using checksum/repository capability/scratch replacement as trust or durability evidence is rejected.

### Migration and Compatibility

No envelope, owner schema, V1/V2, Legacy/Sandbox, public model API, source-bound restore/seal, formal repository/service, capability, or UI changes. Existing revision-7/schema-1 slot-3 bytes remain unsupported. Existing Career writes remain rejected before repository I/O.

### Rollback

Restore the current private bytes diagnostic coordinator and dispose behavior; remove only slots 0/1/10/12, terminal restore, logical completeness ledger, and builder lifecycle. Preserve already completed slot-2/3 quarantines, slot-3 revision 8/schema 2, codecs, and all source-bound proof. Do not migrate or delete saves.

### Reopen Triggers and Follow-on Gates

- Before any external bytes source, trusted provenance claim, storage/repository callback, active-root publication, candidate execution, scheduler/tick, or quarantine release, reopen the architecture decision.
- A future formal load must bind trusted capture cut and owner completeness to the exact committed bytes. Decoded TRUSTED_FACTORY, raw presence, checksum, or source DTO self-assertion is insufficient. Define a durable commit/recovery chain and keep unknown outcomes fail closed.
- A future publisher must define source N to live current M+1 generation rebasing across every owner, stale command rejection, and overflow. Do not assume N equals M.
- E3C production storage still requires verified Windows local-volume durability and COMMIT_UNKNOWN recovery semantics. E3B structural completeness alone cannot enable CareerStorageCapability.
- Slot 0 projections and slot 8/9 quarantined owners need a separately designed safe transition to active producers before exact-next-step play.

### Phase Restrictions

Implement only the private source-free candidate builder, the missing slot 0/1/10/12 target restores, bytes terminal restore/readback, the logical 37-owner-plus-terminal ledger, the existing diagnostic as its first immediate-discard caller, and linked documents. Use one production compile and independent narrow review; add/run no tests or diagnostic invocation under the current user direction. This Phase must not open storage, publish, execute, or claim playable continuation.

### Implementation Closeout

`E3C.4-SOURCE-FREE-REHYDRATOR-1` is `DONE_WITH_RESIDUAL_RISK`. The diagnostic now builds a private `DECODED_UNTRUSTED` candidate and completes the fixed 37-owner ledger plus terminal readback before immediately closing it. Slots 2/3 remain quarantined, slot 0 remains a detached projection, and COLLAPSED restore rejects active or pending-resume pacing state. Production `mvn -q -DskipTests compile` exited 0 after the pacing guard correction. Independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0–P3. No tests or diagnostic invocation were run. Malformed bytes, cross-thread permit misuse, partial mutation, and cleanup exceptions remain dynamically unverified. `CareerStorageCapability` remains `UNSUPPORTED`; trusted provenance, AC4/AC6, publication, active producer continuation, and playable continuation remain open.

## Addendum: E3C.5 Trusted Capture and Byte Seal

### Status

`ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This authorizes an in-process, private origin-to-bytes seal for the existing trusted Career capture path. It does not authorize a complete checkpoint, storage, repository access, publication, or playable restart.

### Context and Current-State Evidence

- E3C.4 builds a fixed 37-owner plus terminal candidate from bytes, but its trust state remains `DECODED_UNTRUSTED`; structural readback is not source provenance.
- `CareerRawContinuationCandidateFrame.coverage()` is fixed to `UNKNOWN_UNPROVEN`. The trusted root can produce a canonical envelope, but current evidence does not prove source all-owner completeness.
- The source-bound diagnostic seal belongs to a different detached target and cannot certify the E3C.4 bytes target.
- E3C.3 native replacement remains `COMMIT_UNKNOWN` after entering the native operation. No strict Windows durability or restart recovery proof authorizes Career storage.
- Encoded candidate generation is source `N+1`; a future live root may be at `M`, so publication must separately map every generation-bearing reference to `M+1`.

### Constraints

Preserve the 128 MiB encoded / 256 MiB decoded limits, fixed 37-slot manifest and schemas, 30-day detailed retention and 60-logical-tick eligible quote/depth summary, Windows-local strict-durability target, E3C no-I/O preflight, and `CareerStorageCapability=UNSUPPORTED`. Do not treat checksum, repository enum, decoded DTO assertions, or the other source-bound target's seal as provenance or durability proof. The threat model for this in-process seal is trusted application code and OS; it does not claim resistance to malicious code running as the same Windows user or arbitrary same-JVM callers.

### Decision

1. The trusted active root capture path may issue a private, one-use origin-byte seal only for the exact canonical Career envelope produced from that same capture cut. Bind the CareerId, source generation, complete cut stamps, outer revision, fixed manifest, per-slot schema revisions, terminal revision, root / issuer identity, issuing thread, private nonce, exact encoded bytes and state transitions.
2. Encode the source canonical envelope once to produce the bytes owned by the seal; do not re-encode the source to mint or replace that seal. The following source-bound diagnostic round-trip reuses the same sealed byte content. Existing decoder-side re-encode/byte comparison may still run solely as the current canonicality/readback check. The seal exposes no mutable array alias and cannot be constructed from caller-supplied DTOs, bytes, booleans, hashes, repository capability, or metadata assertions.
3. Bind the frame's existing `UNKNOWN_UNPROVEN` coverage into the seal unchanged. Its only status is `ORIGIN_BOUND_BUT_INCOMPLETE`; it is not an `EXACT_CHECKPOINT`, does not prove all-owner completeness, and cannot authorize a save or a repository callback.
4. Consume at most once through the existing controlled diagnostic path. On consume, failure, or close, revoke the capability and clear its owned bytes while preserving primary and suppressed cleanup failure behavior.
5. This phase adds no file, network, repository, or other I/O; does not implement DPAPI / HMAC / key management; does not publish or execute a candidate; and does not enable Career save/load/news.

### Alternatives and Trade-offs

- A caller-supplied byte array or serialized trust bit can be fabricated and is rejected.
- A checksum proves byte consistency only; it cannot show that bytes came from a trusted active root capture.
- Reusing the source-bound target's diagnostic seal would certify a different candidate and is rejected.
- The chosen in-process seal gives a production-shaped exact origin-to-byte contract, but stops at `ORIGIN_BOUND_BUT_INCOMPLETE` while coverage is unproven. It adds no durability guarantee.

### Compatibility, Migration, and Rollback

No envelope, owner schema, V1/V2, Legacy/Sandbox, public API, repository contract, storage capability, or UI changes. Rollback removes the private seal and its controlled caller; all existing save/load rejection and source-bound paths remain. No saves are migrated, replaced, or deleted.

### Reopen Triggers and Follow-on Gates

- Before setting coverage complete or issuing an `EXACT_CHECKPOINT`, prove source all-owner completeness and run AC4/AC6 on this exact bytes candidate.
- Before repository use, define and prove Windows durable commit plus `COMMIT_UNKNOWN` restart recovery; native return values or rereading the new file alone are insufficient.
- Before publication, define and verify source `N` to live `M+1` rebasing for all generation-bearing owner references, stale-command rejection, slot 0/8/9 producer admission, and atomic root publication. Keep the scheduler stopped until the complete root and producer gates are committed. A COLLAPSED target remains terminal.
- Career News remains disabled until E3 exact continuation and the PRE_MARKET delivery contract are both complete.
- If cross-Windows-account or cross-device save portability, key-loss recovery, or resistance to same-user malicious modification is required, reopen the threat model and decide a key migration / portability policy before claiming that support.

### Phase Restrictions

Implement only the private one-use origin-byte seal and wire it into the existing controlled diagnostic caller. Run one production compile and one independent narrow review; under the current user direction, add/run no tests and do not execute the diagnostic. Do not connect storage, repository, UI, news, candidate publication, or gameplay execution.

### Implementation Closeout

`E3C.5-TRUSTED-CAPTURE-AND-BYTE-SEAL` is `DONE_WITH_RESIDUAL_RISK`. The controlled diagnostic captures one trusted root cut, creates the canonical envelope, and source-encodes it once; the bytes-only and source-bound diagnostic paths reuse the same sealed content. The private one-use seal binds the origin/cut metadata and clears its owned bytes when consumed or closed. Production compile exited 0, and independent narrow review returned `PASS_WITH_RESIDUAL` with no unresolved P0–P3. No tests or diagnostic invocation were run, so actual round-trip, concurrency and failure-cleanup behavior remain dynamically unverified. Coverage remains `UNKNOWN_UNPROVEN`, status remains `ORIGIN_BOUND_BUT_INCOMPLETE`, and `CareerStorageCapability` remains `UNSUPPORTED`; all-owner completeness, same-bytes AC4/AC6, durable commit/recovery, N→M+1 publication, producer admission and playable restart remain open.

## Addendum: E3C.6 Same-Bytes Required-Link Reconciliation

### Status

`ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This authorizes only private reconciliation of the currently comparable AC4 readbacks and AC6 required links on the same exact bytes candidate produced from the E3C.5 trusted origin receipt. It does not close the complete AC4/AC6 or all-owner gates.

### Context and Current-State Evidence

- E3C.4 restores a fixed 37-owner plus terminal bytes candidate and keeps PlayerResearch/public-intelligence owners in private quarantine.
- E3C.5 binds one canonical encoded envelope to a trusted source cut, but coverage remains `UNKNOWN_UNPROVEN` and the seal status remains `ORIGIN_BOUND_BUT_INCOMPLETE`.
- `runCareerContinuationDiagnostic()` currently closes the bytes candidate before building a separate source-bound target and applying `reconcileCareerDetachedJournalSharedCut`; the second target cannot certify the first.
- The bytes candidate's 37-key structural ledger is not equivalent to the source-bound AC4's 29 readbacks or `CareerDetachedSessionOwnerAggregate.isComplete()`.
- Existing shared-cut reconciliation compares research evidence, committed trades/LIMIT history, journal preview, 36I projection, 36J.1 activity, 36J.2 quote/depth and query owners, L1 provider/cache sources, and Kevin/Retail delivery links.

### Constraints

Keep the fixed manifest/schema, 128 MiB encoded and 256 MiB decoded bounds, AFTER_MARKET/1,200-tick cut, E3C.5 exact-byte binding, E3C no-I/O preflight, `CareerStorageCapability=UNSUPPORTED`, and all source-bound AC4/AC6 gates unchanged. Do not install trusted lineage or release the PlayerResearch/public-intelligence quarantine. The encoded slot-3 committed-source bit is only an assertion; source/archive proof must independently derive and match the expected value.

### Decision

1. Run reconciliation against the exact candidate constructed from the E3C.5-sealed bytes; do not create or use a second candidate as evidence.
2. Add a private one-use validation/preview child bound to the origin receipt, source frame/cut, exact bytes, bytes candidate, CareerId, source generation N, target generation N+1, quarantined notebook/journal identities, prior readbacks and issuing thread. A restricted `VALIDATING` lifecycle may be used so owner restoration remains closed while reconciliation runs.
3. Reuse the existing source-bound comparison logic for only the AC4 readbacks and AC6 links directly comparable on this bytes candidate. The 29 `CareerRestoreReadback` values are bytes-side raw owner readback markers; they do not prove the full source-bound `IDENTITY_DAY` pacing check or `PLAYER_RESEARCH_FULL` lineage/aggregate check. Do not equate the bytes structural ledger with all source-bound readbacks or aggregate completeness. Any requirement depending on trusted lineage or complete aggregate remains pending.
4. The private result is named `SAME_BYTES_REQUIRED_LINKS_RECONCILED_BUT_INCOMPLETE`. It is one-use evidence only; it does not change `DECODED_UNTRUSTED`, `UNKNOWN_UNPROVEN`, or `ORIGIN_BOUND_BUT_INCOMPLETE`.
5. Preserve quarantine and the source-derived slot-3 trust check. Unknown/mismatch, missing trusted derivation, wrong thread/target/cut or replay fails closed, revokes authority and closes the candidate.
6. Do not add I/O, repository, storage, publish, producer admission, tick/RNG, News, UI or N→M+1 rebasing. Do not change the existing source-bound coordinator or its permit APIs.

### Alternatives and Trade-offs

- Reusing the other source-bound target's successful seal is rejected because it certifies a different restored object.
- Treating all 37 structural owner keys as equivalent to AC4/AC6 is rejected because structural readback does not prove trusted lineage or source completeness.
- Installing quarantined owners into the aggregate to make existing permits fit is rejected because it would erase the bytes candidate's trust boundary.

### Compatibility, Migration, and Rollback

No public API, owner schema, envelope, repository, Career capability, Legacy/Sandbox behavior, News, or UI changes. Rollback removes only the private E3C.6 validator/preview child and its diagnostic wiring; keep E3C.4/E3C.5 and the existing source-bound proof path. No save migration is involved.

### Reopen Triggers and Follow-on Gates

Reopen before claiming full AC4/AC6/all-owner completeness, changing coverage/seal state, releasing quarantine, publishing or executing the bytes candidate, enabling storage, or changing N→N+1 mapping to live M+1. Remaining gates include strict Windows durable commit and `COMMIT_UNKNOWN` recovery, source all-owner completeness, N→M+1 generation mapping, slot 0/8/9 producer admission, atomic root publication and the Career News PRE_MARKET contract.

### Implementation Closeout (2026-12-02)

E3C.6 is implemented in the private `GameSessionRuntime` diagnostic path. The exact sealed byte receipt, trusted source and decoded cut are bound to one `DECODED_UNTRUSTED` candidate; comparable bytes-side owner markers and required links are reconciled before the private one-use result is consumed. The source-derived slot-3 bit is checked against the encoded assertion and journal preview while PlayerResearch and journal remain quarantined. The source-bound wrappers retain their previous identity checks.

Production `mvn -q -DskipTests compile` exited 0. Independent narrow re-review returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1. No tests or diagnostic were run, so dynamic success, concurrent close/tick interleavings, and failure cleanup remain unverified. `GameSessionRuntime.java` is untracked in the current worktree, so this closeout has no pre-change Git diff to cite. `CareerStorageCapability` remains `UNSUPPORTED`; this addendum does not enable save/load or playable restart.

## Reopen Addendum: E3C.8 Single-Target Same-Bytes Source-Bound Candidate

### Status

`ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This reopens only the E3C.4–E3C.7 diagnostic orchestration boundary so the exact sealed bytes and the existing source-bound owner gates can be exercised by one detached target. It does not enable Career save/load, publish, producer admission, or playable continuation.

### Context and Current-State Evidence

- E3C.5 captures one trusted ACTIVE Career cut, creates and encodes one canonical envelope, and issues a private origin receipt bound to the active root, original lineage, source frame, stamp, envelope revision, byte length/digest, nonce and issuing thread.
- The current diagnostic first builds and closes a `CareerBytesDecodedRestoreTarget`, consumes its incomplete same-bytes evidence, then creates a separate `CareerRestoreTarget` from the same bytes. One target cannot certify the other.
- `createCareerRestoreTarget` already decodes the supplied bytes and uses the existing `CareerDetachedRestorePermit`, owner restore order, actual owner readbacks, `CareerDetachedSessionOwnerAggregate`, shared-cut reconciliation, terminal restore and diagnostic seal.
- The detached aggregate requires its source capture stamp and actual restored lineage/research/journal/projection owners. Its `isComplete()` proves only that the detached target aggregate was assembled; it does not prove source history was continuously captured.
- `CareerRawContinuationCandidateFrame.coverage()` remains `UNKNOWN_UNPROVEN`. A complete fixed manifest and resolved references do not prove bootstrap-before-first-mutation, every enabled writer, retention/drop behavior, reservation completion or committed-failure continuity.
- E3C.6 required-link reconciliation and E3C.7 pacing/PlayerResearch staging are private checks on a different bytes target and are not substitutes for the source-bound checks on the target that would be sealed.

### Constraints

Preserve the E3C.5 single capture, one source encode, exact byte digest/length, fixed manifest/schema, AFTER_MARKET/1,200-tick boundary, checked source N → target N+1, and the current Career information boundary. Keep the existing public API, permit semantics, owner contracts, lock ordering, 128 MiB encoded / 256 MiB decoded limits, product decisions, G-06/News latches and `CareerStorageCapability=UNSUPPORTED`. Do not add I/O, repository/storage, scheduler, tick/RNG, publication, UI or public producer access.

### Decision

1. `runCareerContinuationDiagnostic()` captures the trusted source once and encodes its canonical envelope once. Preserve immutable raw capture evidence needed by E3C.4–E3C.7, including slot 2 PlayerResearch, slot 16 identity/day pacing and source-derived slot-3 committed-source evidence, before decoded envelope owners can replace frame projections. The raw source is never re-encoded to prove itself.
2. Use one `CareerRestoreTarget` as the sole candidate. Extend the private E3C.5 receipt with a mutually exclusive, one-use binding branch for this target. Bind it after detached model construction but before issuing the detached restore permit or mutating any owner. Bind the issuer/root/model/original trusted lineage reference, source frame/stamp, receipt nonce, exact byte digest/length, envelope and manifest revisions, candidate cut/model, CareerId, N/N+1 generations and issuing thread. A receipt cannot bind both target types or be replayed.
3. Restore decoded owners into that same target using the existing `CareerDetachedRestorePermit`, callback-safe restore order and actual owner readbacks. Preserve the original source-bound owner scopes; do not synthesize `allRestoreScopesConsumed`, owner readbacks or aggregate completeness from the bytes structural ledger.
4. Map every E3C.4–E3C.7 required check to an equivalent actual scope/readback or a shared pure helper on this same target. Retain the exact original source-side slot 2, slot 16, slot-3 derived value, archive and link inputs. If decoded installation has replaced an input, preserve its immutable original before install. A missing or non-equivalent mapping fails closed; do not delete a gate or claim equivalence by matching slot count, enum, hash or other candidate.
5. Before target restore/seal and at the existing pre-seal gate, recheck that the receipt still refers to the same active root, model, lineage identity, source day/phase/tick, candidate, cut, exact bytes and thread. The receipt proves the captured cut's origin; it does not freeze unrelated mutable state after capture. Do not read a mutable active research sequence after receipt validation as a substitute for the capture-time snapshot.
6. The same target must pass its existing `allRestoreScopesConsumed()`, actual 29 owner readbacks, `rootOwners.isComplete()`, shared-cut/AC6 reconciliation (required unknowns still fail), terminal/latch readback and exact-envelope diagnostic seal. `CareerIdentityDayOwnerSnapshot` pacing remains a staged value; it never starts or resumes a scheduler. Slots 0/8/9 remain restore/readback-only and never become active producers.
7. Receipt and restore scopes transition `ISSUED → BOUND_ONE_TARGET → REVOKED`. Success and every failure revoke authority, clear byte material and detached staging, and close the same candidate. The private restore/cleanup chain retains its primary failure and suppressed cleanup failures until the public boundary. Before returning through the public diagnostic, replace ordinary failures with a fixed safe exception without the original message, cause or suppressed details. Map a primary or cleanup `Error` to a new fixed-message fatal `Error` representation with no cause or suppressed details; preserve the `VirtualMachineError` and `ThreadDeath` fatal categories without exposing the original throwable. No candidate model or mutable owner may escape the diagnostic.
8. If and only if the one target actually passes all of the same-cut source-bound checks, the result may be described as **local in-process source-bound AC4/AC6 evidence for this candidate and cut**. Global source coverage remains `UNKNOWN_UNPROVEN`; this is not parent AC4/AC6 completion, complete historical source coverage, `EXACT_CHECKPOINT`, durable save, publication or a playable restart. Compile and source review alone do not prove the diagnostic ran successfully.

### Alternatives and Trade-offs

- Retaining two targets and treating the first target's result as evidence for the second is rejected: they are different restored objects.
- Reimplementing all source-bound scopes and readbacks on a second bytes target is rejected: it duplicates authority and creates a parallel trust implementation.
- The single existing `CareerRestoreTarget` is selected because it already owns the original restore scopes, actual readbacks, aggregate, AC6, terminal and seal. The cost is that E3C.4–E3C.7 checks must be explicitly mapped onto this same target, and any missing raw capture value remains a hard stop.
- Promoting the 37-owner manifest or `hasResolvedCareerContinuationSourceLinks` to complete global coverage is rejected; neither proves the full enabled-writer history.

### Compatibility and Migration

Only private runtime receipt/coordinator wiring, any required private shared comparisons, this ADR, the E3C.8 Phase, gaps and progress index may change. No wire/schema/manifest revision, data migration, public method signature, Legacy/Sandbox behavior, product rule or UI change is authorized. The separately adopted diagnostic failure-boundary addendum governs its fixed public error mapping. Existing source-bound permit behavior outside the new receipt-bound diagnostic branch must remain unchanged.

### Rollback

Remove the new receipt binding branch and single-target diagnostic wiring, and restore the E3C.7 bytes-first diagnostic sequence. Preserve E3C.4–E3C.7 code and gates, the E3C.5 seal, existing source-bound restore, schemas and stored data. Any detached candidate is closed and discarded; no active Career data is rewritten.

### Reopen Triggers and Follow-on Gates

Stop and return to Architect if any E3C.4–E3C.7 gate lacks a same-target equivalent; raw source slot 2/16/slot-3 evidence is unavailable after capture; receipt binding requires public permit changes; lock ordering changes; or an owner contract/schema/product rule must change. A separate decision is required for global source all-owner coverage, `EXACT_CHECKPOINT`, external bytes, storage/repository, durable commit/`COMMIT_UNKNOWN`, generation N→M+1, producer release or atomic publication. Career save/load and playable restart remain disabled until those gates pass.

## Reopen Addendum: Career diagnostic public failure boundary

### Status

`ADOPTED` (2026-12-02; Architect decision). This narrowly reopens the E3B diagnostic failure contract only for the public `GameSessionRuntime.runCareerContinuationDiagnostic()` boundary. It does not change transaction errors, gameplay behavior, or the Career storage gate.

### Context and Current-State Evidence

The earlier E3B diagnostic decision converted ordinary runtime failures to a fixed safe `IllegalStateException` while allowing fatal `Error` values to propagate. E3C.8 adds private restore/cleanup paths whose original and suppressed failures must remain available while cleanup unwinds, but raw throwable propagation across the public Career boundary can expose private restore details. E3A.7 requires sensitive Career diagnostics to remain internal.

### Decision

1. Preserve the primary throwable and try-with-resources suppressed cleanup failures inside the diagnostic's private restore/cleanup chain. Do not add a public diagnostic store, logger, query or buffer.
2. Before an ordinary runtime failure crosses the public boundary, throw a new `IllegalStateException` with the fixed message `Career continuation diagnostic unavailable`, null cause and no suppressed details.
3. If the primary throwable or its cause/suppressed graph contains an `Error`, do not propagate the original Error. Throw a newly allocated fixed-message fatal representation with null cause and no suppressed details. Keep `VirtualMachineError` as a safe `VirtualMachineError` subtype and `ThreadDeath` as a safe `ThreadDeath` subtype; represent other `Error` values as a plain safe `Error`. If more than one category is present, `VirtualMachineError` takes precedence, then `ThreadDeath`.
4. A sanitized failure never reports success. If the process is so resource-exhausted that it cannot allocate the safe throwable, the wrapper guarantee cannot be made; this remains a fatal-runtime residual.

### Compatibility and Rollback

This overrides only the former E3B diagnostic statement that fatal Error values propagate unchanged. The public method signature and Legacy/Sandbox behavior remain unchanged. Revert only if the Career information boundary is formally reopened; until then, keep the public boundary cause-free and suppressed-free.

### E3C.8 Implementation Evidence (2026-12-02)

The runtime now binds the sole `CareerRestoreTarget` to the sealed source bytes and retains raw source evidence before decoded owner installation. Slot 3 reconciliation reads the codec's actual `CareerPublicIntelligenceOwnerSnapshot.DecodedValues` and compares it to the captured source value. Public failure mapping follows this addendum. Final `mvn -q -DskipTests compile` exited 0; independent narrow review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1. No tests or diagnostic invocation were run. The dynamic diagnostic path, malformed bytes, failure cleanup and lock interleavings remain unverified; source coverage remains `UNKNOWN_UNPROVEN` and `CareerStorageCapability` remains `UNSUPPORTED`. See the [E3C.8 Phase](../implementation/PHASE_3B_10_E3C_8_SINGLE_TARGET_SAME_BYTES_SOURCE_BOUND_CANDIDATE.md) and [Gap 2.250](gaps.md#2250-e3c8-single-target-same-bytes-source-bound-candidate-2026-12-02).

## Reopen Addendum: E3C.9 Source All-Owner Consistent Cut

### Status

`ADOPTED_WITH_GATES` (2026-12-02; Architect decision). This authorizes one source-only phase to prove global Career history coverage and a consistent all-owner cut, then exercise the existing E3C.8 same-bytes restore gates. It does not enable repository I/O, durable save, cross-process load, publication or producer admission.

### Context and Current-State Evidence

- `createCareer` builds the model before `GameSessionRuntime` claims the root. Player transaction/LIMIT history is installed before model bootstrap, while public-activity, tick-input and close-summary owners are installed during root claim. Tick-zero identity/day/symbol/seed evidence does not prove that no required mutation was lost before those histories were installed.
- `CareerOrderBookPublicActivityHistoryOwner` proves only a post-install prefix. Its installation baseline cannot prove completeness of the earlier bootstrap window.
- Raw capture holds root and model-lifecycle boundaries, but several owners are captured in separate subcuts. Account aliases may mutate without acquiring the root lock; equal stamps alone do not prove one consistent cross-owner state.
- Some owners explicitly report `INCOMPLETE` or `UNKNOWN_UNPROVEN`. `CareerDetachedSessionOwnerAggregate.installPlayerResearchOwner()` rejects a lineage marked `COMPLETE`, so source completeness and detached restore lifecycle semantics must be reconciled without weakening existing checks.

### Decision

1. Within one E3C.9 gate, inventory and prove the trusted new-session bootstrap-to-history-install window. Every required mutation must be captured, or source evidence must show the window had no relevant mutation; otherwise remain incomplete.
2. Crosswalk every enabled owner and writer to its authoritative source, sequence/high-water, admission or failure cell, retention/drop semantics, and capture scope. Close any uncovered writer through a scope-specific admission/drain or owner capture seam. Preserve the approved E3A lock order and typed book/account exclusive capture; do not rely on root locking, matching stamps, check-then-stamp, or arbitrary callbacks while locks are held.
3. Capture all required owners from one consistent source cut. If a writer cannot be shown to remain stable across the cut, stop and retain `UNKNOWN_UNPROVEN`/`INCOMPLETE`; do not mint a marker to mask it.
4. Define the source-complete versus detached-restore lineage state transition explicitly. Keep current owner validators and target gates intact; do not silently overwrite `INCOMPLETE`, `UNKNOWN_UNPROVEN`, or schema/DTO semantics. If exact same-target validation cannot accept complete source evidence without weakening the existing aggregate, stop and reopen this ADR before changing contracts.
5. Only when every required owner-source gate and the existing same-bytes E3C.8 actual restore readbacks, aggregate, terminal and AC4/AC6 checks pass on the same candidate may the diagnostic issue a private, one-use, non-serialized `EXACT_CHECKPOINT` evidence object. It authorizes no I/O, repository, candidate execution or cross-process continuation.
6. A checkpoint evidence object is revoked/cleared on any failure or close. `CareerStorageCapability` remains `UNSUPPORTED` until later durability and publication gates pass.

### Scope and Follow-On Gates

E3C.9 excludes Windows durability proof, repository/storage I/O, durable commit/`COMMIT_UNKNOWN`, N→M+1 rebasing, atomic publication and restore-time producer admission. Those remain independent later gates. Existing approved save-size, history-retention, quote/depth compaction and Windows-local-filesystem parameters remain in force; this addendum introduces no new product value. Career save/load and playable cross-process restart remain disabled.

### Validation, Stop Conditions and Rollback

Require one actual same-bytes successful round-trip and one known missing-owner/history fail-closed case, plus production compile and independent narrow review; do not run the full test suite for this gate. Stop if any active writer, account alias, bootstrap mutation, failure/drop path or lock order is unaccounted for, or if the existing `INCOMPLETE` target contract cannot be reconciled without changing an owner contract. Rollback removes only E3C.9 source-evidence/closure and one-use checkpoint issuance, preserving existing live history and the current incomplete/`UNSUPPORTED` behavior.

### E3C.9 Implementation Progress (2026-12-02)

The first implementation slice rejects public-activity owner installation unless the trusted Career bootstrap is complete, stopped, still at tick zero, the OrderBook journal has no retained event/sequence/drop/history-start marker, the working book and price levels are empty, and the order-sequence high-water is initial. The zero activity baseline is carried in private root bootstrap evidence and compared with both the activity and quote/depth owner snapshots. A source audit confirms the trusted model bootstrap constructs OrderBook before actors and reaches root ownership before starting the root scheduler; actor constructors do not call OrderBook order/cancel operations. This narrows the public-activity bootstrap prefix but does not close non-OrderBook owner mutations, the all-owner writer inventory, or shared-cut requirements. A further crosswalk audit found slots 8 and 9 append into unbounded continuation `ArrayList`s; the 256-row public journal is a separate bounded source and does not cap those owners. Slot 8 retains raw activity (including the latest 30 days) without a lifetime capacity proof; slot 9 also retains raw detail but has no proven capacity or eligible old-row summary path. Unknown consumer provenance must keep quote/depth rows raw under the existing retention decision. The slot-18 follow-up now preserves order-age state when a Career cancel attempt returns false; Legacy/Sandbox keep their prior behavior. `mvn -q -DskipTests compile` passed after the Career-only boundary adjustment. No tests, diagnostic invocation, or independent review were performed; `CareerStorageCapability` remains `UNSUPPORTED`.

The slot-36 follow-up now records journal append/eviction counts and attribution record/eviction counts at the existing shared capture cut. A private transaction-order sidecar marks this source complete only when both owners still contain every row from a fresh baseline and their transaction IDs align exactly; restore, eviction, or an attribution mismatch fails closed. The owner DTO and binary schema are unchanged. Production compile passed, and independent Terra Max narrow review returned `PASS_WITH_RESIDUAL` with no P0–P3 findings. No tests or diagnostic invocation were run. The 1,000-row capacity still leaves the adopted 30-day window unproven for dense trading, and this slice does not close the remaining owner gates or same-bytes dynamic acceptance.

The slot-5 account follow-up binds private evidence for the 37 participant ledgers to the existing common capture and E3C.8 same-bytes gate. It accepts only full audit prefixes from sequence 1 (or an empty sequence-0 baseline), rejects truncated/inconsistent histories, and compares decoded account values with the captured source before final evidence acceptance. The existing 1,000-row cap therefore fails closed after eviction. No DTO/schema or gameplay behavior changed. Production `mvn -q -DskipTests compile` passed; the narrow independent review found no P0–P3 findings. No tests or diagnostic invocation were run. This closes only the participant-account audit-prefix source check, not the 37-slot source cut, 30-day capacity, or global continuation gates.

The slot-4 committed player-trade source now also binds its trusted complete prefix and capture stamp to exact decoded slot-4 values at the final same-bytes gate. The owner must still have complete coverage and contiguous producer sequences from its first entry. No transaction-sequence association was added to account audit results. Production compile passed; the combined slot-4/5 narrow review returned no P0–P3 findings. The append-only trade list has no proven 30-day/encoded-size capacity, and E3C.9 remains open.

The existing four-owner source cut now also binds slot-6 active OrderBook and slot-7 player LIMIT values to their exact decoded representations, preserving FIFO level order, allocator/high-water state, LIMIT events and active mapping values. Existing reservation and LIMIT-fill joins remain unchanged, and valid event sequence gaps are retained. This value binding does not prove slot-7 lifetime retention. Production compile passed; combined slot-4–7 review returned no P0–P3 findings, with no tests or diagnostic run.

## Reopen Addendum: E3B.36J.2R Career slot-9 raw/summary retention

### Status

`ADOPTED_WITH_GATES` (2026-12-02). This reopens only the private Career quote/depth continuation representation to implement already-adopted retention values. It does not reopen product values or enable Career storage.

### Context and Current-State Evidence

- The current `CareerOrderBookQuoteDepthHistorySnapshot` stores only raw rows. Its validator requires the baseline plus every sequence through `ownerHighWater` (`records.size == highWater + 1`) and contiguous sequence/list-index alignment.
- `GameSessionRuntime` currently resolves several quote/depth sources by treating a source sequence as a `records` list index. Removing rows, rewriting the baseline, or merging events would break stable references and prefix semantics.
- Slot 8 activity history independently requires a contiguous post-install event prefix. The adopted summary rule applies only to eligible older quote/depth display data; it does not authorize compression of activity, trades, G-06, research evidence, or decision inputs.
- The accepted values remain: the latest 30 trading days stay detailed; older quote/depth may be summarized per 60 logical ticks only when the exact source is proven unreferenced, unused by every actor decision/query path, and semantically redundant; encoded/decoded whole-envelope limits remain 128/256 MiB.

### Decision

1. Add a private revisioned slot-9 representation that distinguishes raw quote/depth rows from summary segments. Keep each source producer sequence stable and maintain `ownerHighWater`; across raw rows and non-overlapping summary coverage, every source sequence after the baseline must be represented exactly once.
2. Summary segments carry source identity, covered source-sequence interval, logical-tick interval, row count, first/last values, and required extrema. When a pinned raw row splits a 60-tick bucket, retain that row and use multiple non-overlapping segments; query projection merges them into the same bucket without crossing the pinned row.
3. Preserve raw detail for the latest 30 trading days and for any row with a research, G-06, actor-decision, query-receipt, or other exact source reference. A row with unknown provenance remains raw. Evidence/reference lookup resolves by stable source sequence and must resolve to a raw row; it may never treat a summary as the original source.
4. Keep slot 8 activity, committed trades, LIMIT events, research evidence, G-06 state, and actor decision state under their existing raw retention semantics. Do not apply quote/depth summarization to those owners.
5. First implement summary compaction at detached capture, leaving the active source owner unchanged. Live heap compaction is a separate follow-on because it needs an atomic root→model→book→engine cut and proof that neither current nor future consumers can reference removed rows. No live history is evicted in this addendum.
6. Preserve the whole-envelope limits. Reject an over-limit candidate without deleting previously valid source data or relaxing completeness gates.

### Alternatives and Trade-offs

- Deleting old rows or renumbering the list is rejected because it breaks source sequence identity, references, and exact-prefix validation.
- Encoding a summary inside an existing `QuoteDepthRecord` kind is rejected because revision 1 has no summary interval/count/extrema contract and readers would misinterpret it as a raw state.
- Keeping only raw rows remains the fail-closed behavior for unknown or referenced data, but it does not meet the accepted save-size retention policy for eligible rows.
- Capture-time summaries reduce encoded continuation size but do not bound the active session's history heap. Live compaction therefore remains a separate performance/consistency gate.

### Compatibility, Migration, Rollback, and Reopen Triggers

- Increment the private slot-9 snapshot revision 2→3, inner binary schema 1→2, typed-envelope slot codec 1→2, and restore-projection mapping revision 1→2. Update the per-slot registry, source lookup, same-cut candidate reconciliation, and quarantined restore/readback; keep outer typed-envelope revision 3 because its framing and 37-slot manifest do not change.
- Legacy slot-9 codec/schema payloads fail closed. Career storage remains `UNSUPPORTED`, so there are no supported user saves to migrate and this addendum makes no cross-version save compatibility claim. A new diagnostic always encodes from the current raw source owner.
- Rollback disables creation of new summary segments but retains the new reader. Do not downgrade a summarized payload to revision 1 or fabricate missing raw rows.
- Reopen if consumer/reference identity, summary eligibility, 60-tick boundaries, source sequence semantics, lock order, or target restore behavior changes.

### Conservative slot-9 eligibility and link-proof clarification

The initially adopted retention decision did not define a canonical duplicate predicate or bucket anchor. This clarification fixes an implementation-conservative subset without changing the approved 30-trading-day/60-logical-tick values:

- At capture on trading day `D`, a row is old enough only when `sourceDay <= D - 30`. Its bucket is `(sourceDay, floor(simulationTick / 60))`, with intervals `[60k, 60(k+1))` anchored at absolute Career simulation tick zero. Buckets never cross trading days, raw rows, source-sequence gaps, or ineligible rows.
- A segment requires at least two contiguous rows whose `operationKind` is the same and is only `ORDER_ACCEPTANCE` or `ORDER_CANCELLATION`; their quote price (raw double bits), complete `PublicMarketOrderBookFacts`, and complete retail top-five depth must be exactly equal. The representative display projection therefore also supplies identical first/last/minimum/maximum values. Baseline, `TRADE_SETTLEMENT`, `MIXED`, differing display values, or uncertain semantic classification remains raw. Slot-8 activity remains raw and retains event details.
- Any source sequence named by nested query history, an exact 36I/current-or-prior depth receipt, a Kevin/Retail depth-delivery receipt, or another known research/G-06/actor/query consumer remains raw. If the consumer roster or a reference status is unknown, that row remains raw; if slot-8 activity-link coverage is unknown, no row may be summarized.
- Every summarized source sequence retains its original sequence, lifecycle stamp, operation kind, first/last activity sequence, and ordered activity-kind list as compact link metadata. Capture and detached restore compare this metadata directly, sequence by sequence, to slot 8; they do not reconstruct quote/depth links from slot 8. Summaries never satisfy raw evidence or query references.
- This clarifies the already adopted conservative eligibility boundary and bucket alignment only. It does not authorize broader coalescing, per-owner eviction, live heap compaction, or a memory-bound claim. Link metadata remains O(number of source rows).

### Follow-On Gates

This addendum does not close E3C.9 all-owner source coverage, its same-bytes positive/negative gates, 30-day capacity proof, live heap compaction, Windows durability, repository I/O, `COMMIT_UNKNOWN`, generation rebase, atomic publication, producer admission, or Career save/load. All such gates remain fail-closed.

## Reopen Addendum: E3C.9 Career account audit eviction archive

### Status

`ADOPTED_WITH_GATES` (2026-12-02). This reopens only Career participant account audit retention after the existing 1,000-row tail. It does not enable Career storage or change the 1,000-row live tail, envelope limits, or Legacy/Sandbox behavior.

### Context and Current-State Evidence

- Each Career `AccountLedger` retains only its latest 1,000 `AccountMutationResult` rows. The current slot-5 source gate requires a full sequence-1 prefix, so the first eviction makes source capture incomplete.
- `AccountMutationResult`, `AccountSnapshot`, and their nested values are immutable. The ledger already has an opaque Career owner key and a Career-only capture/restore route.
- Settlement batches lock all participating ledgers in stable ledger order, compute the full batch before writing balances, then append audit rows. Career single-ledger reserve/release operations pass through the typed account mutation boundary.

### Decision

1. Career ledgers retain every evicted immutable `AccountMutationResult` in sequence order, in addition to the existing 1,000-row active tail. Legacy and Sandbox ledgers keep the existing bounded-only behavior.
2. The archive is ledger-owned. Participant/account identity is bound by the existing fixed Career roster when the detached owner snapshot is captured; no account identity is inferred from the ledger's process-local sequence.
3. A Career account mutation must reserve archive capacity and the next audit sequence before changing balances. Multi-account settlement reserves all affected ledgers for the exact audit-row count before the first balance write. If reservation fails, no balance changes. If an unexpected failure occurs after balance writes begin, existing settlement failure handling remains in force and the account owner must fail closed; no compensation or replay is authorized.
4. Slot-5 snapshot revision and binary schema are advanced to carry archived rows plus the retained tail. Validation requires archive sequences from 1 through the retained tail's predecessor, no duplicate/gap, a contiguous tail through the high-water, and the final row state equal to the current account state. Restore preserves the archive separately from the live tail and verifies exact raw-state readback.
5. The whole-envelope encoded/decoded limits remain 128 MiB / 256 MiB. No archive pruning, date-based deletion, summarization, or capacity increase is introduced. An oversized candidate remains rejected and the previously valid save remains untouched.
6. Career settlement rows retain their continuous per-fill state chain. A self-trade keeps the existing BUY row (self-trade fill start to combined final state) followed by the zero-delta SELL row; validation checks the adjacent pair against that combined start/final state even when the two rows straddle the archive/tail boundary. It does not synthesize intermediate states. Legacy and Sandbox settlement audit rows retain their established batch-start/final-state values, and their generic restore path does not apply the Career archive continuity rule.

### Compatibility, Rollback, and Reopen Trigger

- The Career account owner payload uses schema and typed-codec revision 2. The current decoder rejects older slot-5 payloads; there are no supported durable Career saves to migrate. Previously evicted source rows cannot be reconstructed or promoted to complete provenance.
- Rollback disables the new Career capture/restore route and preserves the prior owner behavior; it does not discard archive rows from a running Career session or reinterpret them as live state.
- Reopen before pruning/summarizing audit rows, changing participant identity ownership, changing the 1,000-row live tail, enabling durable save/load, or weakening a failed/incomplete account source.

### Follow-On Limits

This addendum does not solve slot-36 transaction/attribution eviction, slot-4 committed-trade crosswalk, the all-owner E3C.9 gate, dynamic same-bytes acceptance, 30-day capacity evidence, Windows durability, repository I/O, or Career save/load. Those gates remain fail-closed and `CareerStorageCapability` remains `UNSUPPORTED`.

## Reopen Addendum: E3C.9 Career transaction archive and slot-4 sequence crosswalk

### Status

`ADOPTED_WITH_GATES` (2026-12-02). This records the existing Career-only lossless eviction-archive direction for slot 36 and the exact slot-4 crosswalk; it does not enable Career storage or change the fixed 1,000-row active tails or envelope budgets.

### Context and Current-State Evidence

- Slot 36's transaction journal and attribution index each retain 1,000 rows. Their current capture evidence detects append/eviction counts and fails closed after eviction, but does not preserve evicted rows. Restoring either bounded owner resets its counters and marks fresh-baseline continuity unknown.
- A retained `Transaction` contains references to mutable `Order` objects. Projecting those orders only after eviction can capture later remaining-volume/status values; a Career archive must use detached scalar values captured at the committed transaction writer boundary.
- Slot 4 already stores committed player trades with a transaction ID and its own producer sequence. Its current bounded-eviction reconciliation uses simulation-tick ordering, which cannot distinguish multiple commits at one tick.
- Career transaction publication already has a trusted OrderBook scope. It records attribution, invokes actor callbacks, appends the journal row, and publishes related slot-4 data under the model lifecycle boundary. An exception after any committed trade cannot be repaired by replay or compensation.

### Decision

1. Keep the existing 1,000-row transaction and attribution tails. For Career only, archive every immutable evicted value in producer order, without date pruning, summarization, or a larger envelope. Each archived transaction and attribution carries the shared transaction-journal producer sequence and exact nonblank transaction ID; duplicate IDs or sequence gaps fail closed.
2. Snapshot the transaction's full scalar value, embedded order scalar values, and fills at the trusted committed-publication boundary before actor callbacks can mutate live objects. The archive stores only detached values and never a live `Transaction`, `Order`, `Trader`, or account reference. The active tail remains the existing bounded owner.
3. Reserve the next shared producer sequence and required archive capacity during the existing Career committed-trade preflight, before the first irreversible account/order mutation. Commit attribution and journal under the same admitted publication scope. Any unexpected failure after committed state or either owner write begins marks slot 36 and related slot-4 source incomplete, freezes later Career order writes, and rejects capture; no replay, synthetic repair, or partial-completeness claim is allowed.
4. Add the assigned transaction-journal producer sequence to each slot-4 committed player-trade value. Reconcile slot 4 to slot 36 by exact sequence and transaction ID, then compare existing symbol/side/price/quantity/timestamp/tick facts. Remove tick-based eviction inference; absent or mismatched exact references fail closed.
5. Encode archived prefix and retained tail with separate boundaries/high-waters. Detached restore preserves archive provenance, restores only the current tail as the active journal/index, restores producer high-waters, and verifies exact readback before candidate acceptance. Old bounded-only payloads cannot be promoted to complete history.
6. Preserve the whole-envelope encoded/decoded limits at 128 MiB/256 MiB. Archive growth may reject a new candidate; it does not justify deleting rows or asserting the adopted 30-day capacity.
7. Legacy, Sandbox, active journal/index behavior, and non-Career slot-4 semantics remain unchanged.

### Alternatives and Trade-offs

- Raising the 1,000-row caps only postpones loss and does not prove a complete source; rejected.
- Retaining counts/high-waters without rows cannot prove transaction values or exact slot-4 references; rejected.
- Tick-based missing-row inference is ambiguous at same-tick eviction boundaries; rejected.
- Date-pruning or summarizing archive rows is outside the adopted exact-history contract; deferred.

### Compatibility, Rollback, and Reopen Triggers

- Increment the private slot-36 and slot-4 owner revisions, binary schemas, and per-slot typed codec revisions. The current decoder rejects old bounded-only revisions; there are no supported durable Career saves to migrate. Missing historical rows remain unknown and are never reconstructed.
- Rollback disables Career archive capture/restore and the new slot-4 sequence field path as one unit, preserves running archive bytes, and keeps storage disabled. Do not downgrade an archive-bearing candidate to an older owner revision.
- Reopen before changing producer-sequence ownership, cross-owner publication order, archive retention, mutable-order snapshot timing, 1,000-row tails, envelope limits, or any Career fail-stop boundary.

### Follow-On Gates

This decision does not complete other E3C.9 owners, same-bytes dynamic acceptance, 30-day capacity proof, Windows durability, repository I/O, `COMMIT_UNKNOWN`, atomic publication, or Career save/load. `CareerStorageCapability` remains `UNSUPPORTED`.

## Reopen Addendum: E3C.9 slot-36 settlement batches and live transaction aliases

### Context and Current-State Evidence

- A normal Career market order may settle multiple fills before `finishCommittedTrades()` publishes them. The current slot-36 journal rejects a later reservation while an earlier reservation is `SETTLED` but not yet published, so a multi-counterparty match can fail after the first settlement.
- `OrderBook.publishCommittedTrades()` currently invokes participant callbacks before creating the transaction ID and recording the transaction. Copying the immutable value inside `StockMarketModel.addTransaction()` is therefore later than the first actor callback.
- Slot-36 immutable `OrderValue` is also used to rebuild and validate live `Transaction` → `Order` aliases. A partial fill or later cancellation legitimately makes the current `Order` state differ from an earlier committed-trade value.
- The overall committed-publication failure latch marks slot 4 incomplete but does not always mark slot-36 journal and attribution incomplete.

### Constraints

- Keep Career storage `UNSUPPORTED`, the 1,000-row active journal/index tails, and the whole-envelope encoded/decoded limits at 128 MiB/256 MiB.
- Preserve Legacy/Sandbox behavior, existing matching and callback order, and the current runtime alias between retained `Transaction` rows and active slot-6 orders.
- No replay, synthetic repair, compensation, or promotion of untrusted old values is allowed. No tests or continuation diagnostics are run for this implementation slice.

### Decision

1. Slot 36 tracks `reservedHighWater`, `settledHighWater`, and `publishedHighWater` independently. A later sequence may be reserved while prior entries are settled but pending publication. Capacity preflight includes every outstanding reservation. Only a confirmed-uncommitted tail `PREPARED` reservation may be released, in reverse order. Capture rejects any prepared or settled-but-unpublished sequence.
2. Each committed fill receives its stable transaction ID and immutable fact value immediately after the corresponding book fill is applied. For a publication batch, all fact values are frozen before the first Trader/NPC/listener callback; existing callback and journal publication order is then preserved.
3. Slot-36 A stores immutable committed transaction facts, including per-fill order values. Slot-36 B stores the complete current runtime values of the retained 1,000 `Transaction` rows plus each current `Order` identity group at the same capture cut. Restore uses B to preserve shared runtime aliases and slot-6 active-order bindings. A and B may differ in order remaining volume/status; A never overwrites B. Identity comes from the captured object-identity sidecar and is never inferred from order ID.
4. Slot-4 and slot-36 crosswalks continue to use exact journal sequence, transaction ID, and existing trade facts across archive and tail; tick inference is forbidden.
5. Any uncertain settlement/publication or reservation-cleanup result marks slot-36 journal, slot-36 attribution, and affected slot-4 history sticky incomplete, freezes later Career order mutation, and rejects capture. A proven `NOT_COMMITTED` result with successful reverse release preserves the prior complete prefix.
6. Slot-36 owner revision advances from 2 to 3, its binary schema from 2 to 3, and its typed envelope codec revision from 3 to 4. Slot 4 remains revision/schema 2 because its wire fields do not change.

### Alternatives and Trade-offs

- Allowing reservations without separate settled/published high-waters loses FIFO and rollback evidence; rejected.
- Capturing inside `addTransaction()` remains after earlier actor callbacks; rejected.
- Reconstructing each retained transaction from immutable A values breaks shared live `Order` identity and current active-order state; rejected.
- Raising tail or envelope limits, pruning archive facts, or changing Legacy/Sandbox semantics remains out of scope.

### Compatibility, Rollback, and Reopen Trigger

- Old private Career slot-36 revisions without both A and B remain fail-closed; no supported durable Career saves exist to migrate. Legacy/Sandbox payloads and their dispatch remain unchanged.
- Rollback disables the new Career slot-36 capture/restore route and keeps Career storage unsupported; it preserves valid archive-bearing bytes and never downgrades them.
- Reopen again before changing producer-sequence ownership, callback order, A/B value semantics, runtime alias behavior, retention, envelope limits, or the Career fail-stop boundary.

### Residual Limits

This addendum does not complete other E3C.9 owners, same-bytes dynamic acceptance, 30-day capacity proof, Windows durability, repository I/O, `COMMIT_UNKNOWN`, atomic publication, or Career save/load. `CareerStorageCapability` remains `UNSUPPORTED`.

## Reopen Addendum: E3C.9 slot-7 safe-release high-water evidence

### Context and Current-State Evidence

- Slot 7's Career player LIMIT owner allocates intent and event sequence high-waters before publication. A positively proven pre-mutation or `NOT_COMMITTED` path may release a prepared reservation without reusing its sequence.
- The current continuation value contains the two high-waters, published events, and `COMPLETE`, but no value proves why an allocated sequence is absent. Same-bytes equality proves only that the decoded fields equal the captured fields; it cannot distinguish a safely released reservation from a missing publication.
- E3B.3 already adopts no event hard cap, eviction, or retention policy; safe `NOT_COMMITTED` remains a normal non-freezing result. Career storage is still `UNSUPPORTED`.

### Constraints

- Preserve all Career player LIMIT events, do not add a cap/eviction/retention policy, and never reuse an allocated sequence.
- Count a release only when the exact owner reservation transitions once from `PREPARED` to `RELEASED` after positive proof that no relevant mutation committed. Unknown or post-commit failure stays `INCOMPLETE`/frozen and cannot increment a safe-release count.
- Preserve accepted/rejected intent events, fill/cancel event order, Legacy/Sandbox behavior, envelope limits, and disabled Career storage.

### Decision

1. Track `safeReleasedEventCount` and `safeReleasedIntentCount` in the Career slot-7 continuation owner. Use checked arithmetic and update only from the single-use trusted release methods. A release receipt remains distinct from a published event; no high-water is decremented or reused.
2. Before reserving, preflight all required array and counter arithmetic. Capture requires `COMPLETE`, no prepared reservation, unique ordered published event sequences within the event high-water, and `lastEventSequence == events.size() + safeReleasedEventCount`.
3. Validate intent coverage similarly: each published intent has exactly one ACCEPTED or REJECTED event, and `lastIntentSequence` equals the count of those published intents plus `safeReleasedIntentCount`. FILL/CANCEL events reference an already published intent and do not count as new intents.
4. Carry both counters through the slot-7 continuation snapshot, binary codec, trusted capture/restore, and same-bytes value binding. Restore preserves the original counters and high-waters; later sequence allocation continues above the source high-water. Bytes alone never establish source trust.
5. Advance the slot-7 continuation wrapper revision 2→3 and its binary schema and typed envelope codec revision 1→2. Keep the underlying E3B.3 owner event DTO revision unchanged because its event payload contract does not change.

### Alternatives and Trade-offs

- Inferring safe releases as `high-water - event count` is rejected; it cannot prove the origin of a gap.
- Reusing released sequence numbers by rolling back the high-water is rejected; allocated sequence identity remains monotonic.
- Storing every released sequence/range is unnecessary if source review proves reservations are unique and publish/release are mutually exclusive; otherwise the counter approach must be replaced by exact release ranges before claiming completeness.
- Adding an event limit, eviction, pruning, or a retention window conflicts with the adopted E3B.3 product decision and is not included.

### Compatibility, Rollback, and Reopen Trigger

- Old slot-7 continuation bytes lack safe-release evidence and fail the new revision check; they are not migrated or promoted to complete. No durable Career saves are supported.
- Rollback disables only the new slot-7 capture/restore evidence path and preserves Career storage as `UNSUPPORTED`; it does not change live E3B.3 event behavior, Legacy/Sandbox semantics, or prior valid bytes.
- Reopen before changing the no-cap/no-retention decision, sequence ownership/reuse, safe-release classification, event ordering, or Career fail-closed boundary.

### Residual Limits

This decision proves sequence gaps only when every reserve/publish/release writer is closed and the owner remains complete. It does not prove 30-day memory or encoded-size capacity, all-owner source coverage, dynamic same-bytes acceptance, durability, repository I/O, atomic publication, or Career save/load. `CareerStorageCapability` remains `UNSUPPORTED`.

### Implementation and Review Evidence

- Implemented in [Phase E3C.9-SLOT7-SAFE-RELEASE-HIGH-WATER](../implementation/PHASE_3B_10_E3C_9_SLOT7_SAFE_RELEASE_HIGH_WATER.md). Slot-7 safe-release counters, wrapper revision 3, binary/envelope codec revision 2, trusted readback binding, and abnormal reservation cleanup/freeze handling are in place.
- `mvn -q -DskipTests compile` exited 0. Independent Terra Max review returned `PASS_WITH_RESIDUAL` for the Phase's cleanup acceptance criteria, with no unresolved P0/P1.
- No tests, fault injection, or dynamic continuation diagnostics were run. Release interleavings and dynamic same-bytes behavior remain unverified; Career persistence remains `UNSUPPORTED`.

## Reopen Addendum: E3C.9 slot-0 structured receipt and sample compaction

### Status

Adopted for the child Phase `E3C.9-SLOT0-STRUCTURED-RECEIPT-SAMPLE-COMPACTION`. This decision changes only the internal representation and codec of Career public-intelligence tick-input history. Career storage remains `UNSUPPORTED`.

### Context and Current-State Evidence

- Slot 0 retains append-only confirmed inputs for three Career public-intelligence streams and preserves the tick-zero prefix needed by E3B.36K replay and reconciliation.
- Each public-market fact currently stores a full `QuoteDepthSourceReceipt` for every prior depth sample. A receipt repeats the source identity together with the fact-specific input key and pass stamp. The frame also repeats up to 64 depth samples per fact.
- The source codec charges at least 200 bytes for each prior receipt and 48 bytes for each depth sample. At roughly 36,000 trading ticks with up to 64 prior samples, the code-derived lower bound is about 2.3 million receipt links and 2.3 million sample references, before the remaining owner fields. This is a static codec estimate, not a measured heap or runtime capacity result.
- The existing 128 MiB encoded envelope ceiling remains. The outer typed envelope's 256 MiB `decodedPayloadBudget` sums encoded owner payload lengths plus manifest string/fixed overhead; it is not an aggregate decoded-object or JVM heap bound. Slot 0 also applies its own 256 MiB compact-retained accounting budget, independently. This evidence does not establish 30-day capacity.

### Constraints

- Preserve every confirmed input, source sequence, tick-zero prefix, sample position, ordering, duplicate, UNKNOWN receipt, and source-pin relationship. No input trimming, eviction, aggregation, or inference from source sequence is allowed.
- Fact-specific `factInputKey` and `passStamp` must remain attached to each fact. They may not be moved into a shared source record.
- Career must continue to reject unsupported or incomplete continuation evidence. This decision does not enable Career save/load.

### Decision

1. Replace repeated receipt and depth-sample payloads with versioned lossless structured references. Intern immutable depth-source cores by the exact tuple `(status, CareerId, generation, producer kind, producer instance, owner sequence)`. Keep each fact's key and pass stamp in that fact's metadata; keep its ordered sample positions and references explicitly.
2. Share depth samples only when all fields match exactly, including raw floating-point bits. Preserve each original sample position. Equal source sequence alone is not sufficient to merge sample values.
3. Keep the active owner, detached snapshot, binary codec, and restored owner in compact table/reference form. Consumers expand at most one fact or stream at a time; do not materialize a second whole expanded graph during capture, comparison, decode, or restore.
4. Preserve UNKNOWN and duplicate receipt links exactly, including their order and sample index. Rebind the unique source-core table during trusted restore; the bytes themselves do not establish trust.
5. K7–K11 replay and reconciliation must consume the compact representation incrementally while retaining exact current/prior source receipt semantics. Any slot-9 source sequences referenced by slot 0 remain pinned to raw slot-9 history; compaction never makes them eligible for summaries.
6. Advance the slot-0 snapshot revision 9→10, inner binary schema revision 1→2, and typed envelope slot-0 codec revision 1→2. Keep outer envelope framing unchanged. Reject old slot-0 bytes; do not silently migrate or expand them into a supposedly complete new source.
7. Keep the 128 MiB encoded envelope ceiling. Slot 0 independently caps its encoded payload at 128 MiB and its compact-retained accounting at 256 MiB, counting unique core/sample table entries and compact references. The outer envelope's existing 256 MiB decodedPayloadBudget remains its encoded-owner-payload-plus-manifest accounting check; it does not bound the aggregate decoded objects or JVM heap. Per-fact prior links are capped at 64. These payload checks are not a 30-day capacity guarantee.

### Alternatives and Trade-offs

- String dictionaries or a generic compression wrapper are rejected as the primary fix: they retain the expanded object graph and do not correct decoded accounting or transient expansion peaks.
- Trimming tick-zero inputs or applying slot-9's 60-tick summaries is rejected because it breaks replay/source coverage or converts pinned raw sources into summaries.
- A checkpoint-based replay redesign is deferred; it reopens the adopted E3B.36I/K trusted-base and replay scope and could require product retention decisions.
- Structured references add a versioned codec and lazy-expansion complexity, but directly remove repeated immutable payloads while preserving exact source identity.

### Compatibility, Rollback, and Reopen Trigger

- Slot-0 revisions 9/schema 1/codec 1 are rejected by the new typed slot. No durable Career saves are supported, and no previous bytes are promoted to the new complete representation.
- Rollback disables the new slot-0 capture/restore codec path and keeps Career storage `UNSUPPORTED`; it does not truncate or rewrite source history, alter Legacy/Sandbox behavior, or change slot-9 retention.
- Reopen before changing tick-zero retention, receipt/sample equality, UNKNOWN/duplicate ordering, slot-9 raw pinning, codec budgets, or the Career fail-closed boundary.

### Residual Limits

This child Phase reduces repeated retained representation only. The outer 256 MiB decodedPayloadBudget and slot-0's separate 256 MiB compact-retained budget do not prove aggregate decoded-object or active-process heap limits. It does not prove 30-day owner/envelope capacity, all-owner source closure, dynamic same-bytes acceptance, Windows durability, repository I/O, atomic publication, or Career save/load. `CareerStorageCapability` remains `UNSUPPORTED`.

### Implementation and Review Evidence

- Slot 0 now stores compact source/sample tables and ordered links. The public slot-0 codec bridge compares the original bytes against canonical re-encoding; trusted restore rebinds each unique source core once; K7–K11 consume compact prior links incrementally.
- `mvn -q -DskipTests compile` exited 0 after the final source edits. Independent Terra Max review returned `PASS_WITH_RESIDUAL`, with no unresolved P0/P1/P2.
- No tests, fault injection, or dynamic continuation diagnostics were run. Career storage remains `UNSUPPORTED`.

## Reopen Addendum: E3C.9 Career settlement-to-account audit link

### Status

Adopted for the child Phase `E3C.9-SETTLEMENT-LINK`. This decision adds a Career-only exact relationship between a committed transaction journal fill and each participant account audit row. It does not claim that slots 4, 5 and 36 were captured in one consistent cut; that is a separate follow-on Phase. Career storage remains `UNSUPPORTED`.

### Context and Current-State Evidence

- `TransactionJournal.prepareCareerBatch` reserves a transaction-journal sequence per fill before settlement, including each fill in FOK batches. The reservation is the earliest trusted per-fill transaction identity available to both account sides.
- The slot-4 player LIMIT history receives its own producer sequence at settlement and already retains `transactionJournalSequence`; it can be crosswalked later through that existing value.
- `AccountLedger` assigns an independent audit sequence and retains Career archive plus active-tail `AccountMutationResult` rows, but current audit rows do not retain an exact transaction-journal relationship.
- `AccountMutationResult` is a shared public six-field value. Transaction UUIDs are assigned after settlement/publication and cannot serve as an account-settlement input. Matching later by tick, price, quantity, account name, or order ID is ambiguous, including FOK and self-trades.
- `GameSessionRuntime` currently captures the four-owner book/account cut and slot 36 in separate capture calls. Equal tick/stamp values do not prove the cuts are identical.

### Constraints

- Preserve public `AccountMutationResult`, Legacy/Sandbox settlement behavior, participant audit ordering, Career account values, existing fail-stop behavior, and Career storage `UNSUPPORTED`.
- Obtain the transaction link only from the exact `PREPARED` per-fill journal reservation. It must be bound to model, book, issuing thread, fill participants/sides, and one-use settlement authority.
- Never infer missing links from tick, amount, price, order ID, participant name, or a post-settlement transaction UUID.
- Keep this Phase separate from same-cut proof and from any persistence/storage enablement.

### Decision

1. Add Career-only sidecar values keyed by each ledger's `auditSequence`, carrying the reserved `transactionJournalSequence` and `BUY` or `SELL` side. Non-trade audit rows have no sidecar link.
2. Extend the existing one-use Career settlement plan/proof path to carry the opaque per-fill journal reservation through `UserAccount.TradeSettlement` into each `AccountLedger`. Validate Career root/model, book, thread, participant identity, BUY/SELL pair, `PREPARED` state, and single consumption before settlement.
3. Preflight audit/archive and sidecar capacity before account mutation. On successful settlement, append each audit row and its sidecar link while holding the ledger's existing synchronization. Confirmed `NOT_COMMITTED` creates no trade link. A partial, ambiguous, or post-commit sidecar failure marks existing Career history incomplete and freezes subsequent Career mutation; it never publishes a complete-looking link set.
4. Every Career fill, including NPC-to-NPC, records both sides. Each FOK fill uses its own reserved journal sequence. A self-trade keeps the existing buyer/seller ledger row semantics, gives both rows the same transaction-journal sequence with distinct sides, and preserves their separate audit sequences.
5. Carry links with the participant account owner's archive and active tail through snapshot, binary codec, detached restore and exact readback. Advance slot-5 snapshot, binary schema, and typed codec revisions from 2 to 3. Slot-4 and slot-36 wire formats remain unchanged. Old slot-5 bytes lacking these links are rejected; no links are synthesized.
6. Do not mark source coverage complete or claim slots 4/5/36 share one capture cut. A follow-on `E3C.9-COMMON-CUT-CROSSWALK` must establish shared admission and capture before checking the joined values.

### Alternatives and Trade-offs

- Extending public `AccountMutationResult` would change the shared Legacy/Sandbox API and leak Career persistence semantics into the general ledger contract; rejected.
- Retrospective matching by order ID, tick, amount, or transaction UUID can misassociate FOK fills and self-trades; rejected.
- Adding exact links costs one bounded sidecar row per linked audit mutation and introduces a new slot-5 schema revision, but preserves the existing audit DTO/API and creates an unambiguous crosswalk key.

### Compatibility, Rollback, and Reopen Trigger

- Slot-5 revision/schema/typed codec advance 2→3. Because Career storage is disabled and old bytes lack proven links, old slot-5 payloads are rejected rather than migrated or promoted.
- Legacy/Sandbox and the public six-field `AccountMutationResult` remain unchanged. No slot-4 or slot-36 wire change is made.
- Rollback disables the new slot-5 capture/restore route and keeps Career storage `UNSUPPORTED`; it must not synthesize links or alter live account settlement results.
- Reopen before changing participant identity, settlement semantics, audit retention/archive policy, public audit APIs, or enabling Career storage. If any Career fill bypasses the one-use reservation route, keep affected source coverage UNKNOWN and stop that route.

### Residual Limits

This decision supplies an exact per-row relationship, not a same-cut proof. It does not complete slot-4/5/36 shared capture, global E3C.9 coverage, 30-day capacity, dynamic same-bytes continuation, durability, repository I/O, atomic publication, or Career save/load.

### Implementation Evidence (2026-12-03)

- All Career fills use the prepared Journal sequence and one-use settlement plan, including Career models without the optional player-trade-history owner. The optional owner still controls player-private history publication only.
- Career order admission now takes the model OrderBook owner lock before entering the book engine boundary so the immutable transaction value can copy the fixed participant roster. The existing model-lifecycle → owner-lock → engine-lock order is preserved.
- Slot-5 owner capture/codec round-trip includes `auditSequence → (transactionJournalSequence, side)`; detached ledger restore and exact readback include the links. Slot-5 snapshot/schema/typed codec revisions are 3.
- Career tick settlement now holds the existing model lifecycle and mutation lease before acquiring the OrderBook owner lock; NPC decisions and order processing remain inside that boundary. Quote/depth owner projection uses a detached lock-held price/volume snapshot through the bound Career reader, so it no longer re-enters receipt-checked general book queries while an append is pending.
- Account link readback now rejects failed linked settlements, decreasing journal sequences, invalid repeated sequences, and self-trade sides that do not share one journal sequence.
- The final focused Maven command `mvn -q "-Dtest=AccountLedgerTest,GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest" test` passed 14/14. It includes a real root Career tick with Noise Trader market SELL and verifies both account-side links share its journal sequence.
- Terra Max independent review/re-review found no unresolved P0/P1. FOK multi-fill link pairing, injected failure, broad lock interleavings, Legacy/Sandbox dynamic parity, and full runtime detached-restore/readback remain unverified. Career storage remains `UNSUPPORTED`.

### Follow-On Implementation Evidence: E3C.9-COMMON-CUT-CROSSWALK (2026-12-03)

- The existing trusted raw candidate now keeps the slot-4 player trade/journal checks and also joins slot-5 account settlement links to slot-36 transaction rows by reserved journal sequence. Each side is checked against account ID, participant ID, role and constructor ordinal; every journal row requires exactly one BUY and one SELL link. Same-account self-trade remains valid.
- Any missing or ambiguous relation reports `UNKNOWN`; the source-bound same-bytes gate requires the crosswalk status to be `EXACT`. No schema, capture route, settlement behavior or Career storage gate changed.
- `GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest#realCareerTickKeepsNpcMarketFillAndJournalLinksLive` passed 1/1. Independent Terra Max review found no unresolved P0/P1.
- Self-trade and malformed-link negative paths plus journal archive behavior beyond 1,000 rows remain dynamically unverified. This child Phase does not complete other E3C.9 owners, global coverage, 30-day capacity, durable continuation or Career save/load; `CareerStorageCapability` remains `UNSUPPORTED`.

## Reopen Addendum: E3C.9 Slot-9 Nested Query Structured Sharing

### Status

`ADOPTED_WITH_GATES` (2026-12-03). This decision reopens the detached slot-9 nested query representation, codec, and restore-projection contract. It preserves the adopted 30 trading-day detailed-history policy, 60-logical-tick quote/depth summary cadence, 128 MiB encoded limit, and 256 MiB decoded limit. It does not complete E3C.9 source coverage or enable Career storage.

### Context and Current-State Evidence

- A deterministic Career session (seed `9361`, fixed clock) reached AFTER_MARKET after 1,200 ticks, but the same-bytes continuation diagnostic rejected slot 9 during `CareerOrderBookQuoteDepthHistoryBinaryCodec.requireSupported`.
- The captured slot-9 cut contained 20,064 quote/depth records and 157,412 nested query occurrences. The decoded-size estimator stopped at its first over-budget result of 268,438,396 bytes; this is a lower bound, not the complete estimate. The budget is 256 MiB (268,435,456 bytes).
- The nested query snapshot retains every pass, consumer, query occurrence, predicate, source sequence, returned order value and result order. Its codec estimates query occurrences and returned orders individually. The outer decoder passes remaining budget to the nested decoder and accounts for the nested cost once; no duplicate-counting defect was found.
- Slot-9 summaries may only cover old, positively unreferenced and semantically redundant quote/depth rows. Query-pinned sources remain raw. Existing restore projection requires the decoded pass, consumer and query Java objects to be the same references as the expected source objects; table-backed or lazy representations change that contract.
- The E3C.9 source cut remains `UNKNOWN_UNPROVEN`, the byte seal remains `ORIGIN_BOUND_BUT_INCOMPLETE`, and `CareerStorageCapability` remains `UNSUPPORTED`. No `EXACT_CHECKPOINT` may be issued from E3C.8 target readbacks alone.

### Constraints

- Preserve every query occurrence, its sequence, consumer, ordinal, source sequence, predicate raw bits, returned result order and repeated returned rows.
- Preserve quote/depth raw pinning and the adopted retention and byte limits. Do not infer source identity from equal tick, price, order ID or hash.
- Do not change live writers, Career gameplay, matching, locking, Legacy/Sandbox behavior, or user-visible information.
- Keep storage fail-closed; reject malformed indices, missing references, noncanonical tables, truncated data and over-budget payloads before unbounded allocation.
- Do not issue `EXACT_CHECKPOINT` until all E3C.9 owner-source coverage and the source-complete to detached-target-incomplete transition are proven.

### Decision

1. Replace repeated immutable nested query payloads with a deterministic, reversible structured table/reference representation. Keep each query occurrence independent; share only immutable values that are field-for-field equal.
2. Intern `OrderInput` values only when every field matches, including order identity, participant fields, status, raw floating-point bits, quantity and time. Store ordered result vectors as references to canonical value rows; preserve duplicate elements and empty results exactly.
3. Share repeated query payload and consumer-manifest values only by complete value equality. Keep occurrence identity, ordering, consumer sequence, query ordinal and quote/depth source sequence on every occurrence. Preserve UNKNOWN values, duplicate links and existing floating-point sentinels.
4. Keep capture, codec, detached decode, restore and readback compact. Validate indices and canonical ordering before allocation, use checked arithmetic, and compare each compact entry against the same trusted source snapshot, cut, receipt and source position. Do not rebuild a second whole expanded object graph.
5. Replace the reference-identity readback contract only for the new compact slot-9 representation with source-position-bound, field-by-field exact comparison. This remains tied to the same trusted capture; value equality alone does not establish trust.
6. Advance nested query snapshot revision `4→5` and binary schema `1→2`; quote/depth snapshot revision `3→4` and binary schema `2→3`; typed envelope slot-9 codec `2→3`; restore projection mapping `2→3`. Keep outer envelope framing and the 37-slot manifest unchanged. Old slot-9 payloads fail closed.
7. Apply the existing 128 MiB encoded and 256 MiB decoded limits to the compact representation, counting unique retained values, occurrence references, indexes and required temporary state. A successful one-day round-trip does not prove 30-day capacity or global source completeness.

### Alternatives and Trade-offs

- Reducing estimate constants or increasing the limit is rejected: no duplicated accounting was found, and either choice would weaken an adopted boundary without evidence.
- Summarizing or deleting recent/query-pinned rows is rejected because it violates the adopted 30-day raw-detail and source-pin rules.
- A generic compression wrapper or string dictionary alone is insufficient if decode and restore still expand the full object graph; it does not satisfy the decoded-allocation contract.
- Retaining the current representation remains a safe fail-closed option, but the observed one-day diagnostic already exceeds the decoded limit.
- Structured sharing adds codec/index validation and capture CPU cost. It preserves every occurrence and order while reducing repeated immutable payload storage.

### Migration and Compatibility

- The new slot-9 revisions are accepted only by the new decoder. Old slot-9 payloads are rejected; no supported Career user save exists to migrate, and no missing source data is synthesized.
- Live source owners and writers remain unchanged. New diagnostics capture from the current trusted source and create the compact detached representation.
- Legacy/Sandbox and the outer typed-envelope framing remain unchanged.

### Rollback

Disable the compact slot-9 capture/codec/restore path and keep `CareerStorageCapability=UNSUPPORTED`. Do not truncate or rewrite live source histories, and do not interpret compact payloads as legacy raw payloads.

### Reopen Trigger and Residual Limits

Reopen before changing retention periods, summary cadence, byte limits, query occurrence identity, quote/depth raw pinning, source trust, lock order, live writers, or target execution/publication authority. This decision does not bound live history arrays or prove 30-day capacity, complete E3C.9 source coverage, durability, repository I/O, atomic publication, or Career save/load.

### Implementation Gate

Implement only through [E3C.9-SLOT9-NESTED-QUERY-STRUCTURED-SHARING](../implementation/PHASE_3B_10_E3C_9_SLOT9_QUERY_STRUCTURED_SHARING.md), which defines canonical table layout, per-occurrence source binding, exact compact readback, revision migration, cleanup, focused same-bytes positive/negative checks, and rollback. Keep `EXACT_CHECKPOINT` disabled until the global E3C.9 gates pass.

## Reopen Addendum: E3C.9 Slot-9 Primitive Query SoA and Quarantined Restore

### Status

`ADOPTED_WITH_GATES` (2026-12-03). This narrow reopen addresses the observed two-day slot-9 decoded-budget failure and the restore path that expands lazy query lists. It preserves the adopted 30-trading-day detailed-history policy, 60-logical-tick eligible quote/depth summary cadence, 128 MiB encoded limit, 256 MiB decoded limit, and query-pinned raw source semantics.

### Context and Current-State Evidence

- The fixed seed `9361` first-day same-byte diagnostic reached a detached target and passed source-bound readback.
- The same seed at the second AFTER_MARKET cut produced a 502,557,396-byte decoded estimate: 416,218,244 bytes for nested query history and 86,339,152 bytes for quote/depth records. The cut contained 36,312 quote/depth rows, no eligible summaries, and 311,738 query occurrences. The estimate is the codec's logical budget calculation, not a measurement of JVM peak heap.
- `CareerOrderBookQueryHistoryOwner.restoreQuarantined()` expands lazy `passes()` and `queries()` views with `addAll`; the query restore path therefore creates a full record object graph even when the decoded snapshot is compact.
- The 30-day capacity remains unproven. A two-day rate extrapolation is a risk estimate only; it is not a 30-day measurement or proof of acceptance within the fixed budgets.

### Constraints

- Preserve every pass, consumer, query occurrence, source position, order row, scalar result, returned result order, duplicate result and empty result.
- Preserve query-pinned quote/depth raw rows, same-cut source binding, predicate/tolerance/price raw double bits, and the existing fail-closed retention and byte limits.
- Do not change live writers, trading behavior, model locking, Legacy/Sandbox behavior, the outer envelope framing, or the 37-slot manifest.
- Do not issue `EXACT_CHECKPOINT` or enable Career storage from this slice.

### Decision

1. Store the nested query snapshot as immutable primitive structure-of-arrays (SoA) columns plus one strict UTF-8 byte blob and offset arrays. The wire representation is fixed-order big-endian. Counts and indexes are non-negative signed `int32`; overflow, invalid cardinality, and out-of-range values fail closed before allocation.
2. The header retains Career identity, generation, day, phase, completed ticks, phase epoch, simulation tick, quote/depth high-water, and each table count. Table columns are:
   - Pass occurrence: `passStamp: long`, `firstConsumerSequence: int`, `consumerCount: int`, `manifestIndex: int`.
   - Pass manifest: `offsets: int[manifestCount+1]`, flattened `consumerKindStringIndex: int[]`.
   - Consumer occurrence: `passStamp: long`, `ordinal: int`, `firstQuerySequence: long`, `lastQuerySequence: long`, `payloadIndex: int`.
   - Consumer payload: lifecycle `day: int`, `phase: byte`, `tradingTicksCompleted: int`, `phaseEpoch: long`, `simulationTick: int`; plus `consumerKindStringIndex`, `sourceProfileStringIndex`, `reservedQueryCapacity`, and `queryCount` as `int`.
   - Query occurrence: `consumerSequence: long`, `ordinal: int`, `quoteDepthSourceSequence: long`, `payloadIndex: int`.
   - Query payload: `kind: byte`, `side: byte`, `countLimit: int`, `predicatePriceBits: long`, `toleranceBits: long`, `traderTypeStringIndex: int`, `callsiteStringIndex: int`, `resultVectorIndex: int`, `intResult: int`.
   - Order row: `idStringIndex: int`, `sequence: long`, `traderTypeStringIndex: int`, `traderDisplayNameStringIndex: int`, `side/type/status: byte`, `priceBits: long`, `originalVolume/remainingVolume: int`, `timestamp/logicalPlacementTick: long`, `simulation: byte`.
   - Result vector: `offsets: int[vectorCount+1]` and flattened `orderRowIndex: int[]`. Equal adjacent offsets represent empty vectors; repeated indexes and order are preserved.
   - String table: `offsets: int[stringCount+1]` and one UTF-8 `byte[]` blob. Strings use strict UTF-8 and keep the existing one-MiB per-string limit.
3. Pass, consumer and query sequence values may be reconstructed from a zero-based row index only after capture and decode both prove the corresponding contiguous prefix. This rule does not infer consumer, order, query-source, or cross-owner identity. All other source-position fields remain explicit and are checked per occurrence.
4. Preserve complete-value sharing for manifests, consumer payloads, order rows, result vectors, and query payloads. Canonical string entries follow deterministic first-use order: manifest, consumer payload, order row, query payload; then table and field order. Hashes only find candidate duplicates; collisions require full field/byte comparison. Reject duplicate, orphaned, non-first-use, non-monotone-offset, and out-of-range entries.
5. Save floating-point `predicatePrice`, `tolerance`, and order `price` as raw long bits. Wire enum mappings are fixed and do not use Java `ordinal()`: OrderSide BUY=0/SELL=1; OrderType LIMIT=0/MARKET=1/FOK=2; OrderStatus NEW=0, OPEN=1, PARTIALLY_FILLED=2, FILLED=3, CANCELLED=4, REJECTED=5; CareerTradingPhase PRE_MARKET=0, OPEN=1, INTRADAY=2, LATE=3, CLOSE_PENDING=4, AFTER_MARKET=5; QueryKind BUY_ORDERS=0, SELL_ORDERS=1, TOP_BUY_ORDERS=2, TOP_SELL_ORDERS=3, BUY_ORDERS_BY_TRADER_TYPE=4, SELL_ORDERS_BY_TRADER_TYPE=5, AVAILABLE_BUY_VOLUME=6, AVAILABLE_SELL_VOLUME=7, BUY_VOLUME_AT_PRICE=8, SELL_VOLUME_AT_PRICE=9. Unknown codes are rejected.
6. Preserve the existing `passes()`, `consumers()`, and `queries()` API as immutable, no-cache lazy list views; `get(index)` creates only the requested record. Codec, validation, and source-bound readback use compact index/cursor operations and must not invoke whole-list `addAll`, `toArray`, or `List.copyOf`. Returned-order lists use the same immutable lazy access pattern.
7. Quarantined restore stores the private immutable decoded compact snapshot directly. It must not call `addAll(snapshot.queries())` or create one `PreparedConsumer` per occurrence. It validates the allowed query kinds and compares each source occurrence field-by-field at its original position. The arrays are decoder-owned and immutable, shareable only with the same target; active source owners keep no mutable alias. Restore remains bound to the same source, cut, sealed bytes, receipt, candidate, target, generation and issuing thread. Owner mutation and target publication stay rejected.
8. Enforce the existing budgets with checked `long` accounting before allocation. For each simultaneously live primitive array, charge `align8(32 + width × count)` (byte=1, int=4, long=8). Also charge wrappers, uniqueness hash tables, seen indexes, UTF-8 validation scratch, nested encoded-byte copies, and old/new arrays simultaneously live during growth. Reusable primitive scratch is preferred; full-value comparison remains required on hash collision. The quote/depth outer allocation, query decode, source readback and required scratch must be counted in the same slot-9 decoded budget; whole-envelope encoded bytes remain a separate limit. This is a conservative logical budget, not JVM heap measurement.
9. Advance query snapshot revision `5→6`, query binary schema `2→3`, quote/depth snapshot revision `4→5`, quote/depth binary schema `3→4`, typed slot-9 codec `3→4`, and restore projection mapping `3→4`. Keep outer envelope framing and the 37-slot manifest unchanged. Old slot-9 bytes fail closed; no supported Career user save exists to migrate.

### Alternatives and Trade-offs

- Further interning inside the current object lists is rejected because the two-day nested query estimate alone is already 416,218,244 bytes and lazy restore still materializes occurrences.
- Raising the budgets, truncating history, or summarizing query-pinned/under-30-day rows is rejected because each changes an adopted product boundary.
- Generic compression without compact decode and quarantined ownership is insufficient; target restore would still expand the full object graph.
- Primitive SoA adds fixed index validation, offsets, string-table canonicality, and codec CPU cost; it reduces repeated object and string overhead while preserving every occurrence.

### Migration and Compatibility

The new slot-9 schema is accepted only by the new decoder. Old slot-9 bytes fail closed. Career storage remains `UNSUPPORTED`, so there are no supported user saves to migrate. Live owner histories are not rewritten, and outer envelope identity remains unchanged.

### Rollback

Disable the new slot-9 SoA decode and quarantined-restore path and keep the diagnostic fail closed. Do not truncate or rewrite live source history, and do not interpret new bytes as an old schema.

### Reopen Trigger and Residual Limits

Reopen before changing retention, summary cadence, byte limits, source identity, array ownership, canonical rules, lock order, live writers, or producer release/rebase. If the second-day fixture remains over either budget, keep the gate closed and record the dominant table cost before proposing any further representation change. A successful second-day diagnostic still does not prove 30-day capacity, global E3C.9 owner completeness, strict durability, storage, publication, or playable restart.

### Implementation Gate

Implement only through [E3C.9-SLOT9-COMPACT-SOA-RESTORE](../implementation/PHASE_3B_10_E3C_9_SLOT9_COMPACT_SOA_RESTORE.md). Require a second-day same-source encode/decode/quarantined-restore/readback under the fixed budgets, malformed and over-budget fail-closed cases, compile, and narrow independent review. Keep `EXACT_CHECKPOINT` and `CareerStorageCapability` disabled.

## Reopen Addendum: E3C.9 Slot-9 Quote/Depth Lossless Compact Representation

### Status

`ADOPTED_WITH_GATES` (2026-12-04). This addendum reopens only the detached slot-9 quote/depth snapshot, codec, quarantined owner, and restore projection representation. It preserves the adopted 30-trading-day detailed retention, 60-logical-tick eligible summary cadence, query-pinned raw rows, and 128 MiB encoded / 256 MiB decoded limits. It does not enable Career storage or issue `EXACT_CHECKPOINT`.

### Context and Current-State Evidence

- `CareerOrderBookQuoteDepthHistorySnapshot` stores raw quote/depth rows as an object `List`; the binary decoder constructs one nested object graph per row, and the quarantined owner copies all rows with `addAll`.
- The restore projection copies all source rows to another `List`, builds a `Map<Long, QuoteDepthRecord>`, and expands activity links during source comparison. Compacting only the codec would therefore recreate O(n) row and map allocations before readback.
- `summarizeEligible()` returns unchanged before trading day 31. Later it summarizes only rows older than the 30-day detail window, unreferenced, in the same tick bucket and operation, and with an exactly equal display. Query-, research-, and actor-pinned source rows remain raw.
- The fixed seed `9361` two-day cut contains 36,312 quote/depth rows and 311,738 nested query occurrences, with no summary rows. The latest slot-9 logical decoded-budget report is 155,338,018 bytes after bounded nested query decoding: 68,998,866 nested query state plus 86,339,152 quote/depth and outer state. This is logical accounting, not measured JVM peak heap or a 30-day result.
- A two-day linear extrapolation is only a risk estimate. No 30-day frame has been measured.

### Constraints

1. Preserve 30-day detail, 60-logical-tick eligibility, 128 MiB encoded / 256 MiB decoded limits, and fail-closed rejection. Do not delete source rows or overwrite a previous valid save to fit a candidate.
2. Preserve every raw source sequence, lifecycle stamp, operation kind, activity range/kind, quote value, public fact, retail depth, summary segment, and source activity link exactly. Raw references resolve to the original raw sequence.
3. Do not change the live OrderBook writer, matching, locking, Legacy/Sandbox behavior, outer envelope framing, 37-slot manifest, or Career information boundary.
4. Do not infer identity from equal price, tick, hash, or display alone. Hashes may locate canonicalization candidates only; full fields and raw floating-point bits must match.
5. Keep source root, source snapshot, capture cut, receipt, sealed bytes, target, generation, and issuing-thread bindings. Value equality cannot replace authoritative source identity.

### Decision

Use immutable primitive columns and exact-value sharing for the detached quote/depth snapshot, binary codec, quarantined restore owner, and source-bound projection. Keep the active source owner and its live writer unchanged.

1. Raw-row columns explicitly retain `sequence: long`, `stampIndex: int`, `operationKind: byte`, `firstActivitySequence: long`, `lastActivitySequence: long`, and `displayIndex: int`. Activity kinds use `int[] offsets` with flattened fixed-code `byte[] kinds`. Sequence is explicit because summaries can split the raw prefix.
2. A stamp table stores day, phase, completed trading ticks, phase epoch, and simulation tick. A display table stores quote-price raw bits, tick-size availability/value raw bits, both sides' side/availability/visible-depth fields, and indexes for their fact-level and retail-depth vectors.
3. Fact-level vectors preserve ordered `priceBits: long`, `remainingVolume: long`, and `orderCount: int`. Retail-depth vectors preserve ordered `priceBits: long` and `remainingVolume: int`. Empty vectors, repeated values, side identity, availability, and ordering remain explicit.
4. Stamp, display, fact-level vector, and retail-depth vector tables use deterministic first-use order. Canonicalization requires full field comparison, including raw double bits; hashes are candidate lookup aids only. Enum codes are fixed by the codec and do not use Java `ordinal()`.
5. Summary segments retain the existing eligibility and projection semantics, including every source activity link. They never answer a query or research reference that requires a raw source row.
6. Preserve the existing immutable snapshot query APIs as no-cache, on-demand views. `rawRecord(sequence)` uses a compact sequence index or a checked binary search over the ordered sequence column. Codec, validation, readback, and projection use compact cursors and must not materialize a whole row list/map.
7. Quarantined restore retains decoder-owned immutable compact data. The projection retains the authoritative source snapshot and uses compact cursors/sequence lookups instead of `List.copyOf(records)`, `Map<Long, QuoteDepthRecord>`, or `activityLinks()` expansion. Replace local Java row-reference comparisons with exact field comparisons at the original source position while preserving all root/snapshot/cut/receipt/target/generation/thread identity checks.
8. Validate counts, lengths, offsets, indexes, enums, canonical first-use order, prefix coverage, and checked arithmetic before allocation or readback. Malformed, truncated, trailing, duplicate/orphaned, missing-source, and over-budget inputs fail closed.
9. Charge new columns, canonical tables, dictionaries, lookup structures, required scratch, and simultaneously live copy/projection/readback allocations to the existing slot-9 logical budget. Count the same byte array only once at its existing budget boundary. Report logical costs separately from live-source memory and JVM peak heap.
10. Advance quote/depth snapshot revision `5→6`, quote/depth binary schema `4→5`, typed slot-9 codec `4→5`, and restore projection mapping `4→5`. Query snapshot/schema revisions, outer envelope framing, and the 37-slot manifest remain unchanged.

### Alternatives and Trade-offs

- Removing only the nested query byte copy reduces one decode-time allocation, but does not compact quote/depth rows, restore copies, or prove 30-day capacity; it is implemented as a separate no-wire-change follow-up.
- Generic compression without compact decode, restore, and projection is insufficient because downstream paths would expand the object graph again.
- Summarizing or deleting recent and pinned records violates the adopted raw-detail and source-reference rules.
- Primitive columns and exact-value tables add index validation, canonicalization, and CPU work while preserving every source occurrence and reducing repeated object and display structure. This is a representation change only; it does not itself prove the full 37-owner 30-day frame fits.

### Migration and Compatibility

The slot-9 typed decoder accepts only the new schema; old slot-9 bytes fail closed. Career storage remains `UNSUPPORTED`, so no supported user Career saves require migration. Capture starts from the existing live source. Active histories are not rewritten, moved, or truncated, and the outer envelope identity remains unchanged.

### Rollback

Disable the compact slot-9 capture/decode/restore/projection path and keep Career storage `UNSUPPORTED`. Reject new bytes as unsupported under the old decoder. Do not truncate or rewrite live history, alter retention, or change Legacy/Sandbox behavior.

### Reopen Trigger and Residual Limits

Reopen before changing retention days, summary cadence/eligibility, byte limits, source identity, lock order, live writers, canonical rules, array ownership, or publication/rebase authority. A passing two-day or slot-9-only budget is not a 30-day or whole-envelope capacity proof. Other owners and the full 37-owner frame, strict durability, repository I/O, and playable restart remain separate gates.

### Phase Boundary and Acceptance Criteria

This Phase covers only detached slot-9 quote/depth compact representation and same-target restore. It does not cover repository I/O, Windows durability, producer release, Career save/load enablement, or UI.

1. Raw rows, summary segments, activity links, and query-pinned sources round-trip losslessly; raw/summary ranges cover the captured source prefix without gaps or overlaps.
2. The same captured source, decoded payload, quarantined target, and readback match field-by-field at every source position under the existing identity and receipt bindings. Restore/projection do not rebuild a full raw object graph.
3. Invalid counts/indexes/offsets/enums/canonical tables, truncation, trailing data, overflow, missing source, and over-budget candidates fail closed before checkpoint issuance.
4. The fixed seed `9361` two-day cut reports updated slot-9 component costs and compares them at the same accounting boundary against the bounded-query-decoder result; this only establishes that cut.
5. A 30-day capacity claim requires the full 37-owner frame from a selected actual 30-day workload to complete capture, same-byte restore/readback, and both fixed whole-envelope limits. Slot-9 success alone cannot close that global gate.

### Implementer Gate

Implement only through [E3C.9-SLOT9-QUOTE-DEPTH-COMPACT](../implementation/PHASE_3B_10_E3C_9_SLOT9_QUOTE_DEPTH_COMPACT.md). Require focused codec/cursor/readback checks, the fixed two-day same-source continuation diagnostic, malformed and over-budget rejection, production compile, and independent narrow review. Keep `EXACT_CHECKPOINT` and `CareerStorageCapability` disabled until the parent E3C.9 gates pass.

## Addendum: E3B.24-FILL Position Receipts for Committed Trade Callbacks

### Status

`ADOPTED` (2026-12-04). This narrowly reopens the committed-fill callback input contract to carry immutable per-settlement position transitions to built-in actors. It does not change Career admission, settlement atomicity, callback order, persistence, or the E3B.24 PersonalAI owner contract.

### Context and Current-State Evidence

- `AccountLedger.settleTradesLocked()` simulates each request in list order and already has each buyer/seller `AccountSnapshot` before and after that request while the ledger locks are held.
- FOK and other multi-fill paths settle the complete batch before `OrderBook.publishCommittedTrades()` publishes each fill in buyer → seller → transaction → listener order. Actor callbacks that query live accounts therefore observe the batch-final position on every callback.
- `PersonalAI`, `RetailInvestorAI`, and `MainForceStrategyWithOrderBook` update average cost and/or realized PnL from those callback-time account counts. Multiple fills in one batch can consequently use the wrong per-fill position.
- A same-account trade leaves the actual account position and net cash unchanged in `AccountLedger.simulateTrade()`, while the existing OrderBook still publishes BUY then SELL callbacks. Retail's PnL hook can also change cooldown state when called with zero PnL.

### Constraints

- Keep one atomic settlement for the full FOK/batch; no partial account commit or callback-before-commit.
- Keep fill publication and notification order, callback lock boundary, transaction journal, Career fail-stop, Career admission and owner inventory unchanged.
- Preserve legacy `Trader` callback compatibility. Only built-in actors with position bookkeeping consume the new receipt; other traders keep the existing callback.
- A receipt is derived from the settlement request's in-lock snapshots and bound by request index. It is never reconstructed from audit summaries, transaction IDs, prices, or post-batch account reads.
- `UNKNOWN` and `NOT_COMMITTED` outcomes publish no position receipt. A known committed settlement with an audit failure retains its existing committed-fill publication/fail-stop behavior and may carry the already-derived receipt.

### Decision

1. Produce one immutable position receipt per settlement request, in request order, containing each side's total position (`available + frozen`) before and after that request. Carry it through the existing settlement outcome and attach it to the matching `CommittedTrade` by request index.
2. Keep callbacks outside engine and ledger locks and preserve buyer → seller → transaction → listener ordering. FOK and multi-fill batches remain settled atomically once before publication.
3. Route receipt-aware callbacks only to the built-in `PersonalAI`, `RetailInvestorAI`, and `MainForceStrategyWithOrderBook`; each uses receipt before/after values for average cost, realized PnL, and actual-flat reset. External/custom `Trader` implementations continue through the existing callback methods.
4. Identify same-account fills by exact account-ledger identity in the settlement request. Keep the actual before/after positions unchanged in the receipt. Built-in actor accounting must not change average cost, realized PnL, or PnL-driven risk/cooldown state for that fill; in particular, do not call Retail's `onRealizedPnlDelta(0)`. Preserve both public BUY→SELL callbacks and their transaction/listener order. Keep non-accounting per-fill effects that are part of the existing callback contract, including Retail `touchTradeStep()` and MainForce target-price recalculation on BUY. Do not synthesize `N+Q` positions.
5. A batch with missing, duplicate, out-of-range, or mismatched receipt indices fails closed before publishing receipt-aware callbacks. Do not replay committed fills to repair actor state.

### Alternatives and Trade-offs

- Re-reading the account in each callback is incorrect because settlement has already applied the full batch and later concurrent operations may advance it further.
- Aggregating each actor's fills loses per-fill realized-PnL and strategy side-effect order, and does not preserve the existing callback sequence.
- Synthesizing an intermediate position for self-trades can create realized PnL and risk-state changes even though the ledger has no net account transition; this was rejected after independent review.
- Moving callbacks into settlement would change atomicity, lock boundaries, Career writer ordering and failure behavior; it is rejected.
- Per-request immutable receipts add a narrow internal settlement-result contract and a compatibility dispatch seam, but preserve the existing publication model and make every callback use its own committed position transition.

### Migration, Compatibility, and Rollback

- No persisted schema, slot, journal, account audit, save format, Career capability, or RNG changes. Legacy and Sandbox receive corrected built-in actor bookkeeping; Career continues through its existing authorized settlement path.
- Existing `Trader` callback methods remain available and are used as fallback for custom actors.
- Rollback removes receipt creation/transport and receipt-aware dispatch, restoring the former callback inputs. Keep the available-plus-frozen total-position semantics already used by built-in actor bookkeeping; do not revert unrelated trading, account, or Career work.

### Reopen Trigger and Phase Boundary

Reopen this addendum before changing callback order or thread/lock boundary, moving actor state ownership, changing exact same-account identity or its built-in accounting policy, changing Career admission or journal binding, or adding persisted receipt state. Implement only through [E3B.24-FILL-POSITION-RECEIPT Phase](../implementation/PHASE_3B_10_E3B_24_FILL_POSITION_RECEIPT.md). Career storage remains `UNSUPPORTED`; no UI or save/load work is authorized by this addendum.

## Reopen Addendum: E3C.9 Slot-9 Query Block Codec Capacity Measurement

### Status

`ADOPTED_WITH_GATES` (2026-12-04). This narrow reopen authorizes measurement of bounded nested-query block-encoding candidates only. It does not promote a production codec, change restore, or enable Career storage.

### Context and Current-State Evidence

- Earlier evidence recorded a 57,195,684-byte two-day nested query payload. The latest fixed seed `9361` two-day probe reports 58,429,272 bytes, 311,842 query occurrences, and 83,113,126 bytes of logical slot-9 state. The 24-byte occurrence fields account for approximately 13%; occurrence-index compression alone cannot establish the required capacity.
- The current query source is retained as append-only record lists. Snapshot compaction builds whole-history canonical lookup tables and primitive SoA columns. A serializer-only change would leave those source and capture allocations in place.
- The adopted product constraints remain 30 trading days of detailed history, query-pinned rows retained raw, 60 logical-tick summaries only for eligible unpinned quote/depth rows, 128 MiB whole-frame encoded and 256 MiB decoded lifecycle budgets. The outer envelope revision 3 and 37-slot manifest remain fixed.
- Two-day bytes multiplied by 15 is a risk estimate only. No 30-day full-frame capacity result exists.

### Constraints

1. Preserve every query/pass/consumer occurrence, source position, sequence, full order scalar, result ordering, duplicates and raw IEEE floating-point bits.
2. Do not change the 30-day retention, query pinning, quote/depth summary rules, byte limits, outer envelope/manifest, live OrderBook writer, matching, locking, Career information boundary, or Legacy/Sandbox behavior.
3. Candidate accounting includes block headers and indexes and uses checked arithmetic before allocation. A 1,024-row limit does not bound one query's returned-orders payload by itself.
4. A measured prototype is not a production compatibility contract. Old slot-9 payloads continue to fail closed; no supported Career user save currently requires migration.

### Decision

First measure bounded candidates against the same trusted slot-9 source cut before implementing a production writer/restore path:

1. Candidate A groups source-order primitive columns into blocks of at most 1,024 values. Long/int values use block-local XOR residuals and shortest unsigned varints; byte values remain raw. Each column/block chooses the smaller of encoded and RAW; equal length chooses RAW. Block offsets, lengths, counts, and index costs are explicit.
2. Candidate B serializes the same primitive columns into equivalent bounded blocks and applies raw DEFLATE with level 9, nowrap, and default strategy; it chooses compressed bytes only when shorter, otherwise RAW. Measurements record the Java runtime. This candidate's output is not declared byte-canonical across JDK/zlib implementations and cannot be promoted without a later compatibility decision.
3. The seed `9361` two-day column screen reports 58,429,272 current nested-query bytes, 15,413,462 bytes for candidate A, and 19,409,587 bytes for candidate B. These estimates use existing globally shared SoA columns and do not include a future production block-local dictionary contract.
4. The result-vector screen resets references every 16 vectors, inspects up to four preceding vectors, and selects RAW, common-prefix/common-suffix with bit-packed middle, or equal-length positional-difference bitmap with bit-packed changed values. On the measured cut it encoded the vector stream in 7,767,836 bytes; a secondary 64 KiB raw-DEFLATE screen measured 2,557,998 bytes including 17 bytes per block index. Combined query-only screening estimate is 7,728,942 bytes. The probe reconstructs exact order and duplicates, but this is not a production offset/index, random-access, or full-frame format.
5. The ×15 query-only estimate is 115,934,130 bytes and leaves about 18,283,598 bytes under 128 MiB for all non-query owners. It is a risk indicator only. The same two-day cut has 9,587,829 distinct-vector index values; because the live owner stores an `OrderInput` per returned row, this is a lower bound on live source object count, not a heap measurement. Snapshot-only compaction cannot reduce live source growth.
6. The next necessary diagnostic must capture the same-cut full 37-owner encoded bytes, owner/source counts, and quote/depth row/bytes; missing values remain `UNKNOWN`. A separate follow-up must then define and implement bounded live-source representation/capture/readback before one complete 30-day workload and all 37 owners can establish capacity.
7. Do not build a full 30-day object/SoA copy for screening, do not infer pass/fail from linear extrapolation, and do not alter product limits or retention. If no candidate has a plausible capacity path, reopen this same ADR with measured alternatives.
8. Any production live-source change requires a separate architecture decision specifying chunk/directory format, bounded source-to-block writing, restore cursors without a full row graph, lifecycle-deduplicated scratch/alias charging, exact same-source readback, sequence/high-water ownership, reservation/append failure freeze, lock order and restore rebase. Keep live JVM heap growth separate from the existing 256 MiB decoded lifecycle accounting.

### Alternatives and Trade-offs

- Compressing only the 24-byte query occurrence columns has a small ceiling because they are approximately 13% of current nested-query bytes.
- `resultOrderIndexes` contains 9,587,829 values across the distinct-vector table. Its raw `int` payload is 38,351,316 bytes; the bounded vector/DEFLATE candidate is only a screen and its query-only ×15 estimate still leaves little room for all other owners.
- An earlier, different cut contained 36,312 quote/depth rows. The existing 45-byte/row wire would occupy 1,634,040 bytes; this cannot be added to the latest query estimate as a same-cut measurement. The next full-owner diagnostic must measure both together.
- Replacing the current nested-query payload with one whole-payload compressed array could lower size but would not provide bounded random access or solve source/SoA capture costs; it is not a production candidate in this addendum.
- Selecting a production wire codec before measuring the same source data risks spending implementation time on a format that cannot meet the adopted fixed budgets.
- Reducing history days, dropping query-pinned rows, or raising either byte limit is rejected because it changes adopted product constraints.

### Migration, Compatibility, and Rollback

- No production schema/revision changes are made by this measurement addendum. Intended future production revisions, if approved by a later Phase, are query snapshot `6→7` / nested schema `3→4`, quote/depth snapshot `6→7` / schema `5→6`, typed slot-9 codec `5→6`, and projection mapping `5→6`; outer revision 3 and the 37-slot manifest remain unchanged.
- Rollback removes only the isolated candidate measurement helper and its diagnostic wiring. Production codec, live owners, existing saves, and `CareerStorageCapability=UNSUPPORTED` remain unchanged.

### Reopen Trigger and Phase Boundary

Reopen this addendum before promoting a candidate, changing wire/schema revisions, changing array/source ownership, changing live writers, or adjusting retention/budget values. Implement only through [E3C.9-SLOT9-QUERY-CODEC-CAPACITY-MEASUREMENT](../implementation/PHASE_3B_10_E3C_9_SLOT9_QUERY_CODEC_CAPACITY_MEASUREMENT.md). A passing two-day screening is not a 30-day or whole-envelope capacity proof. Career storage remains `UNSUPPORTED`.

## Addendum: E3C.9 Slot-9 Query Live Compression and Continuation

### Status

`ADOPTED_WITH_GATES` (2026-12-04) for the bounded query container/lifecycle and the full-owner capacity-planning gate below. The live query record/schema and any other owner representation remain `PENDING` until the integrated owner screen and each source/retention contract are specified. No production writer or codec is changed by this decision alone.

### Context and Current-State Evidence

- The fixed seed `9361` two-day screens measured 58,429,272 current nested-query bytes and 83,113,126 bytes of logical slot-9 state. The vector screen measured 7,767,836 bytes before a second 64 KiB raw-DEFLATE screen; the latter measured 2,557,998 bytes and produced a query-only estimate of 7,728,942 bytes.
- The query-only estimate multiplied by 15 is 115,934,130 bytes. Under the adopted 128 MiB whole-frame limit, that leaves about 18,283,598 bytes for every non-query owner. This is a risk estimate, not a complete frame or 30-day result.
- The integrated same-cut two-day diagnostic passed 1/1 in 106.725 seconds. Current full typed frame is 104,093,969 bytes; `B`, full frame minus the 58,429,272-byte nested query, is 45,664,697 bytes. Replacing the query with its 7,728,942-byte global-SoA screen estimates a 53,393,639-byte two-day frame; `×15=800,904,585` is only a risk estimate and not a 30-day failure result.
- The preceding query-only run did not report quote/depth rows. The integrated same-cut diagnostic below supplies the row count and owner-byte split; do not mix it with the earlier 36,312-row cut.
- Latest same-cut quote/depth has 36,505 rows (1,642,725 bytes at 45 bytes/row as a row-only lower bound); the quote/depth-only owner payload is 6,545,942 bytes because it includes other fields/tables. Slot-9's full owner payload is 64,975,214 bytes including query.
- The five largest non-query areas total 43,486,576 bytes, 95.23% of `B`: `CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY/PRIMARY` 16,258,053; `CAREER_TRANSACTION_HISTORY/PRIMARY#OWNER` 11,481,686; `CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER` 5,080,962; `CAREER_PUBLIC_MARKET_ACTIVITY/ORDER_BOOK:PRIMARY#POST_INSTALL` 4,119,933; and quote/depth-only 6,545,942.
- `CareerOrderBookQueryHistoryOwner` retains `ArrayList` query/pass/consumer history (`StockMainAction/src/main/java/StockMainAction/model/core/CareerOrderBookQueryHistoryOwner.java:53-60`). `recordOrders` and `recordVolume` create an `OrderInput` for every returned order, then append each `QueryRecord` to the owner (`:246-300`). The same cut has 2,400 passes, 124,975 consumers, 311,842 queries, 37,156 distinct result vectors, 9,587,829 distinct-vector index values, and 75,367,793 returned-order rows summed over all query occurrences. This is a row count, not heap bytes or a JVM peak.
- The same cut's slot-9 logical budget is 83,113,126 bytes: 70,264,250 nested-query and 12,848,876 quote/depth plus outer decoded state. A post-restore JVM used-heap sample was 11,425,972,288 bytes without an explicit GC; it includes diagnostic/test temporaries and is not live-owner or peak-heap evidence.
- Existing slot-9 screening uses globally shared SoA values. Its 7,728,942-byte estimate cannot be carried over to an implementation that expands every query occurrence into block-local records without measuring that representation.
- The integrated 64 KiB QCH1 size screen measured six separate components: tick-input owner 16,258,053→1,147,084 bytes; participant ledger 5,080,962→957,960; public activity 4,119,933→271,753; quote/depth prefix within slot 9 6,545,938→1,011,594; nested query within slot 9 58,429,272→4,177,509; transaction history 11,481,686→1,958,831. The component raw total is 101,915,844 bytes and the framed candidate total is 9,524,731 bytes. The frame estimate is 11,702,856 bytes after retaining 2,178,125 bytes of un-screened owners/envelope overhead; `×15=175,542,840` is a risk indicator only.
- The slot-9 owner has a four-byte nested-query length field between its quote/depth prefix and query bytes; the screen preserves that field and compresses the two byte ranges independently. Candidate framing includes the 20-byte container header, 16-byte directory entry per block, and 17-byte block header per block. It uses one 65,537-byte output scratch; it does not compute CRCs, inflate blocks, include native Deflater memory, or establish live-owner capacity.
- All 37 owner payload lengths are present in the full-frame report, but QCH1 sizing covers only the five largest non-query areas plus the separate query component. Other owners' source counts/high-waters remain `UNKNOWN`; the screen does not validate 30-day capacity or any production wire.

### Constraints

- Preserve the adopted 30 trading days of raw detail, query-pinned source rows, 60-logical-tick summaries only for eligible unpinned quote/depth rows, 128 MiB encoded limit, outer envelope revision 3 and 37-slot manifest.
- Preserve query/pass/consumer and source sequence identity, every occurrence, returned order, duplicate, complete order value and raw floating-point bits. No query-pinned source may be deleted or summarized to fit.
- Keep matching, account state, Career information boundaries, other owners, Legacy/Sandbox behavior, UI and Career storage availability unchanged.
- The outer `decodedPayloadBudget` limit of 256 MiB counts encoded owner payload lengths plus manifest/fixed overhead; it is not an aggregate decoded-object or JVM heap bound. Slot 0 separately has a local 256 MiB compact-retained budget, and slot 9 has its local logical decoded accounting. Do not describe these as one shared full-envelope lifecycle cap.
- Report JVM heap and owner-local allocations separately. This addendum does not add a shared decoded-object/JVM heap cap; proposing one would require a separate owner decision.

### Decision

1. The same-cut full 37-owner baseline and the required six-component 64 KiB QCH1 size screen are measured in one focused diagnostic. The screen charges header/directory/block-header bytes and one 65,537-byte output scratch; it does not validate CRC/decode, native memory, or production ownership. Missing source metrics remain `UNKNOWN`; do not fill them with zero or run a stand-alone repeat solely to reprint this baseline.
2. Stage 2 is a full-owner capacity plan, not query-only work. It must first preserve and review the existing source contracts for the five largest non-query areas: tick-input replay prefix/order/UNKNOWN; transaction lifetime archive, 1,000-row active tail, sequence/ID and runtime aliases; 37-account ledger continuity/reservation/self-trade pairing; public-activity post-install prefix and its separation from bounded journal/G-06 links; and quote/depth 30-day detail with only eligible unpinned summary. Adopt a measured representation per owner before changing it.
3. For the query owner, use append-only immutable compressed chunks plus one published mutable raw tail capped at 65,536 bytes. A full tail is sealed as an immutable block. One additional 65,536-byte staging buffer is permitted; staging and capture-tail copies are charged separately when simultaneously live. Larger single records stream across blocks.
4. Reserve all required capacity before publication. Build staged blocks and query metadata under the established root → model → book → engine lock order; publish the block references and sequence/high-water as one owner transition. Failed work before publication may be discarded. If publication outcome is uncertain, mark the owner in-doubt and freeze through the existing Career fail-stop path. Preserve pass/consumer/query sequences and rebase a restored source generation `N` into a quarantined target generation `N+1` without changing prior chunk bytes or advancing high-water twice.
5. Capture and restore use bounded cursors directly over the trusted owner. Do not construct the full `resultOrderIndexes`, full SoA/global `SourcePlan`, full `ByteArrayOutputStream` stream, or complete row-object graph. Capture copies an unpublished mutable tail into private snapshot bytes; a mutable live-tail alias is never retained by the snapshot.
6. Use private container `QCH1`, version 1, with a 20-byte big-endian header: magic `int32=0x51434831`, version `int32=1`, raw logical length `int64`, and block count `int32`. Follow it with `blockCount` directory entries of `rawStart:int64, bodyOffset:int64` relative to the uncompressed stream/body. Each body block is a 17-byte header (`ordinal:int32, rawLen:int32, encodedLen:int32, mode:uint8, crc32:int32`) followed by `encodedLen` bytes. Blocks are contiguous from ordinal/rawStart/bodyOffset zero; each next start equals the checked prior end; the last raw end equals `rawTotal` and the last body end equals body length. Empty count and zero raw length occur together with an empty body.
7. `rawLen` is 1..65,536 for nonempty blocks. Mode 0 is RAW and requires `encodedLen == rawLen`; mode 1 is raw DEFLATE and requires `0 < encodedLen < rawLen`. The Java 17 writer uses nowrap, level 9, `DEFAULT_STRATEGY`, and no preset dictionary; it selects DEFLATE only when strictly shorter, and RAW on ties. The output staging limit is `rawLen+1`; if compression does not finish within that bound, write RAW.
8. Use IEEE CRC-32 (`java.util.zip.CRC32`, reflected polynomial `0xedb88320`, init/final xor `0xffffffff`) over each block's full uncompressed bytes; the known vector `123456789` is `0xcbf43926`. CRC is corruption detection only and never replaces source receipts. Before allocating a directory, checked arithmetic must prove the outer slice has at least `20 + 34*blockCount` bytes; then validate exact `20 + 16*blockCount + bodyLength` length. The decoder rejects unknown modes/versions, negative or overflowing unsigned lengths, invalid offsets/counts, directory gaps/overlaps, CRC mismatch, non-finished/truncated DEFLATE, preset dictionary, wrong decoded length, and trailing compressed/body bytes.
9. Reopen the prior slot-9 canonical-byte assumption for this private container: canonicality applies to the logical record order and the block-local first-use rules, while more than one valid DEFLATE byte sequence may represent those values. The decoder retains the privately owned immutable input container bytes and re-emits those exact bytes for the sealed candidate/receipt. Mutable caller arrays are copied and charged unless ownership is explicitly transferred. Same-source validation must independently decode and compare every logical value, sequence, occurrence, source cut, generation, receipt, candidate, target and issuing thread; `encode(decoded)==input` cannot be its sole proof.
10. Before slot-9 block capacity is treated as a production path, Architect must specify the query/pass/consumer record order, cross-block large-record syntax, occurrence seek/index contract, and complete-value dictionary scope from the same-cut owner screen. The existing global-SoA screen is not evidence for those block-local choices. Until that addendum is adopted, this live schema/codec work is `PENDING`.

### Alternatives and Trade-offs

- Compressing only the detached snapshot leaves the millions of live `OrderInput` instances and full source-side object growth intact.
- Recompressing decoded data to establish byte identity would require a version-pinned deterministic DEFLATE implementation across JDK/zlib updates. This decision instead retains and re-emits the original private immutable container bytes, with strict logical decode and trusted-source comparison. It costs retention/alias bytes that must be charged.
- Raising limits, shortening retention, or summarizing query-pinned evidence is rejected because it changes adopted product constraints.
- A full 30-day copy for screening is rejected; same-cut two-day evidence selects whether to proceed, and only a real 30-day 37-owner run can prove the capacity gate.

### Migration, Compatibility, Rollback, and Reopen Trigger

- Proposed private revision changes, to be verified before implementation: query snapshot `6→7`, query schema `3→4`, quote/depth snapshot `6→7`, quote/depth schema `5→6`, typed slot-9 codec `5→6`, and projection mapping `5→6`. Outer envelope revision 3 and the 37-slot manifest remain unchanged. Unknown/old slot-9 revisions fail closed; Career save remains unsupported, so no supported user save migration is introduced.
- Before the first new-format live append, the writer path may be disabled. After a new chunk is published, rollback must retain its reader through the active Career; it may not drop history or switch to an unaware writer. If the retained format cannot be read safely, freeze the Career owner until a compatible reader or verified lossless rebase is available.
- Reopen before changing retention, byte limits, source identity, sequence/lock order, tail/staging limits, record ordering, dictionary scope, container modes, checksum/framing, canonical logical rules, or publication/rebase authority.

### Phase Boundary

Implement through [E3C.9 slot-9 query/live compact continuation](../implementation/PHASE_3B_10_E3C_9_SLOT9_QUERY_LIVE_COMPACT_CONTINUATION.md). Stage 1's two-day baseline and split-component block screen are complete. The standalone [QCH1 bounded-transport codec](../implementation/PHASE_3B_10_E3C_9_QCH1_BOUNDED_TRANSPORT.md) is `DONE_WITH_RESIDUAL_RISK`, with focused tests 6/6 and independent review `PASS`. Stage 2 owner writers/schemas remain pending the source/retention/resume contracts in Decision 2 and the query record/index contract in Decision 10. Stage 3 is one actual 30-day 37-owner capture and same-source quarantined restore/readback. Do not issue `EXACT_CHECKPOINT`, enable `CareerStorageCapability`, perform repository I/O/durability/publication, or claim playable cross-process restart in this Phase.

## Addendum: QCH1 bounded streaming transport

**Status:** `ADOPTED_WITH_GATES` (2026-12-04; transport helper only). This decision does not adopt any Career owner schema or enable Career persistence.

### Context and Current-State Evidence

- The standalone QCH1 byte-array codec is a format-level helper. Its raw input and decoded output are capped at 128 MiB, and decode materializes one complete raw array; it cannot serve a logical owner stream larger than that limit.
- Its focused tests pass 6/6, including arbitrary contiguous partial raw blocks and a structurally valid DEFLATE slice with a trailing byte. This is codec evidence only; owner writers, source ownership, save/load and 30-day capacity remain pending.
- QCH1 v1 already defines a nonnegative signed `int64 rawTotal`, with each nonempty block length in 1..65,536 and contiguous raw/body ranges. The decoder must accept arbitrary partial blocks; changing this would reopen the existing wire decision.
- Encoded container and outer frame limits remain 128 MiB. The existing 256 MiB `decodedPayloadBudget` and owner-local budgets retain their separate meanings; no aggregate decoded-object/JVM heap cap is introduced.

### Decision

1. Place the shared bounded transport helper in `StockMainAction.util.qch1`, with Java 17 dependencies only. Model and persistence may depend on this utility; model must not depend on persistence. Preserve the current `CareerQch1BoundedContainerCodec` package, signatures and byte-array limits.
2. The streaming writer reads a borrowed `InputStream` in blocks. It retains only private immutable encoded block payloads and primitive directory data, not the complete raw stream. It uses at most one 65,536-byte raw scratch and one 65,537-byte compression scratch at a time. Each block addition uses checked arithmetic to enforce both the complete encoded-container limit and the caller-provided remaining frame budget before allocation/publication.
3. QCH1 v1 writer output may use full 65,536-byte interior blocks plus a final partial block. Readers must accept any contiguous 1..65,536-byte blocks and use the directory to locate a logical offset; they must not calculate block number as `offset / 65,536`.
4. A streaming reader privately retains at most one encoded container copy (<=128 MiB) and never allocates `rawTotal` bytes. Each open cursor owns at most one 65,536-byte raw scratch and one Inflater. It decodes and checks CRC for a complete block before exposing its bytes. Directory and full container framing are validated before a cursor is issued.
5. Retain the actual sealed encoded bytes, either as a private encoded copy or as immutable payload blocks plus fixed framing that emit the identical byte sequence. Re-emission writes those bytes without recompression. Do not expose internal mutable arrays, or a read-only view that still aliases mutable internal storage.
6. Use a caller-supplied owner-local allocation reservation for every new byte/primitive/reference array, directory, encoded copy, cursor scratch, and old-plus-new array pair during growth. Transfer or release reservations exactly once with object ownership; count a shared immutable allocation once. Native Deflater/Inflater memory remains `UNKNOWN`; do not add a global heap cap.
7. Input and output streams are borrowed: helpers do not close or flush them. A writer owns one Deflater; each cursor owns at most one Inflater; all native codec state is ended on close/failure. A cursor close clears its scratch and releases its container lease. Closing a container with open cursors fails and leaves the container bytes intact; after all leases close, container close clears owned bytes. Repeated successful close is safe; operations after close fail.
8. Truncation, invalid framing or offsets, overflow, size/reservation limits, CRC mismatch, unfinished or invalid DEFLATE, dictionary use, wrong output length, and compressed/body trailing bytes fail closed. I/O failures are returned to the caller. An incompletely staged value is never returned as a complete QCH1 container; atomic publication to a destination remains the caller/owner's responsibility.
9. Successful block decoding alone is not an owner receipt. Full source logical values, cut, receipt, generation, candidate and target remain subject to their owner continuation gates. Owner reservation, in-doubt/freeze, publication and source-cut authority are not defined by this shared helper.

### Alternatives and Trade-offs

- Full-array decode is simpler but cannot support raw streams over 128 MiB and recreates the large allocation this transport is intended to avoid.
- Recompressing to prove identity depends on JDK/zlib output. Retaining exact sealed bytes avoids that dependency but requires explicit encoded-storage and lease accounting.
- Accepting arbitrary partial blocks requires directory lookup instead of fixed arithmetic, while preserving the already adopted QCH1 v1 contract.

### Migration, Compatibility, Rollback and Reopen Trigger

- Keep the existing byte-array API and 128 MiB raw limit. The new streaming API may handle v1 logical streams above 128 MiB while complete encoded container/frame limits remain unchanged. This is an API capability boundary, not a wire version change.
- Owner adoption still requires the relevant private schema/typed-codec revision and source/capture/restore gates. No Career owner is connected in the streaming-helper Phase.
- Before any owner adopts the helper, it can be removed without changing Career data. After an owner publishes a new format, retain a compatible reader until that Career ends or complete a verified lossless rebase; never discard active history or switch to an unaware writer.
- Reopen this decision before changing QCH1 magic/version, fields, partial-block legality, CRC, modes, offset/order rules, exact original-byte identity, or owner publication/rebase authority.

### Phase Boundary

The Java-only streaming writer/cursor is implemented in [E3C.9-QCH1-STREAMING-HELPER](../implementation/PHASE_3B_10_E3C_9_QCH1_STREAMING_HELPER.md); it remains disconnected from all 37 owners. This helper Phase does not change Career behavior/storage, repository, or UI. Its focused evidence includes partial blocks, CRC/trailing rejection, exact re-emission, lease/close, reservation failure, and a generated raw stream above 128 MiB without first allocating that raw payload. Do not rerun seed 9361 or claim owner continuation/capacity from helper tests.

## Addendum: E3C.9 Slot-9 Query Event Stream and Occurrence Cursor

### Status

`ADOPTED_WITH_GATES` (2026-12-04). This decision specifies the slot-9 query/pass/consumer owner representation and continuation contract. It does not enable Career storage, repository I/O, durability, or publication to a playable save.

### Context and Current-State Evidence

- The fixed-seed two-day diagnostic recorded 311,842 query occurrences and 75,367,793 returned-order occurrences. The previous global-SoA/vector screen is not a size estimate for this event-stream schema; the integrated owner must measure its actual bytes against the full frame.
- The current query owner retains nested query/pass/consumer records. A complete row graph and a global `resultOrderIndexes`/`SourcePlan` materialization would recreate large memory peaks during capture and restore.
- `OrderBook` records order/volume observations while holding `engineLock` and obtains the EXACT quote/depth source in the same lock path (`StockOrderBook`/`OrderBook` query and volume branches around lines 4816–4890). Capture can compare bounded detached values before publishing without retaining the entire `OrderInput` object graph.
- `CareerOrderBookQueryHistoryStructuredSharingTest` verifies observable `assertSame` behavior for equal returned-order lists, equal `OrderInput` values and equal manifest lists. `PassRecord.manifestIndex()` and equality are public; the first global manifest index must remain stable.
- Existing product constraints remain 30 trading days of detailed history, query pins, eligible quote/depth summary policy, 128 MiB encoded frame and 256 MiB decoded lifecycle budget. The outer envelope revision 3 and 37-slot manifest remain fixed. Two-day values multiplied by 15 are risk estimates only.

### Constraints

1. Preserve complete occurrence order, duplicate results, every public scalar/raw floating-point bit, source identity/cut, lifecycle, sequence/high-water, `PassRecord.manifestIndex()`, and existing public sharing identity.
2. Do not change OrderBook lock order, market behavior, 30-day retention, quote/depth rules, frame/budget limits, Career information boundary, Legacy/Sandbox behavior, or outer envelope/manifest.
3. Do not retain a full live or restored row graph, full result-index vector, global source plan, or complete uncompressed query stream. Large records, individual text fields, and individual results may cross any number of QCH1 blocks.
4. Query and quote/depth must share one source-bound slot-9 256 MiB logical `budget.remaining()`; no subsystem cap or global heap cap is added. Runtime wiring is specified by the shared-runtime-budget reopen addendum below.

### Decision

#### Event stream and framing

1. Use a single QCH1 v1 raw stream in actual owner completion order: each `QUERY` event for a consumer, then that `CONSUMER` event, and each completed `PASS` after its consumers. Event type codes are `1=QUERY`, `2=CONSUMER`, `3=PASS`.
2. Each event begins with `type:uint8, payloadLength:int64` (9-byte big-endian header), followed by exactly `payloadLength` bytes. Length is nonnegative and checked; it excludes the event header. No padding or alignment is permitted. Event headers, text, `OrderInput`, and an entire large query can cross any 1..65,536-byte QCH1 block. Bounded cursors enforce record boundaries; truncation, overrun, extra bytes, or length overflow fail closed.
3. The nested query container uses schema 4 and the query snapshot advances 6→7. Header fields, in order, are: magic `0x434f5148:int32`, schema `4:int32`, snapshot revision `7:int32`, coverage `int32=0`, failure `int32=0`, Career UUID two `int64`, generation `int64`, day `int32`, phase `int32`, tradingTicks `int32`, phaseEpoch `int64`, simulationTick `int32`, quoteDepthHighWater `int64`, passCount/consumerCount/queryCount each `int32`, and QCH1 container length `int32`, followed by exactly that QCH1 v1 container. Counts are nonnegative and remain within existing `List`/`int` bounds. Header/container length must match exactly; trailing bytes reject.

#### Query, consumer and pass payloads

4. A `QUERY` payload is `sequence:int64`, `consumerSequence:int64`, `ordinal:int32`, `quoteDepthSourceSequence:int64`, `kind:uint8`, `side:uint8`, `countLimit:int32`, `predicatePriceRaw:int64`, `toleranceRaw:int64`, `traderType:text`, `callsite:text`, `intResult:int32`, `resultCount:int32`, `resultMode:uint8`, then its result representation. Mode 0 stores `resultCount` complete `OrderInput` values. Mode 1 stores `backDelta:uint8`, `prefixCount:int32`, `suffixCount:int32`, `middleCount:int32`, and `middleCount` complete values.
5. `OrderInput` field order is `id:text`, `sequence:int64`, `traderType:text`, `traderDisplayName:text`, `side:uint8`, `orderType:uint8`, `status:uint8`, `priceRaw:int64`, `originalVolume:int32`, `remainingVolume:int32`, `timestamp:int64`, `logicalPlacementTick:int64`, `simulation:uint8`. Enum codes use explicit stable mappings from the adopted owner representation; Java enum ordinals are forbidden. Boolean accepts only 0/1. Text is length-prefixed `int32` strict UTF-8, bounded to the existing 1 MiB per-value limit; reuse each constructor's own null/strip/finite/volume validation without imposing new normalization. Doubles preserve raw bits.
6. A `CONSUMER` payload stores `sequence:int64`, `passStamp:int64`, `ordinal:int32`, lifecycle `(day:int32, phase:uint8, tradingTicks:int32, phaseEpoch:int64, simulationTick:int32)`, `consumerKind:text`, `sourceProfile:text`, `reservedQueryCapacity:int32`, `firstQuerySequence:int64`, `lastQuerySequence:int64`, and `queryCount:int32`. For zero queries, first and last query sequences are both -1.
7. A completed `PASS` payload stores `sequence:int64`, `passStamp:int64`, `firstConsumerSequence:int32`, `consumerCount:int32`, and `manifestIndex:int32`, followed by the complete expected consumer-kind text values in original order. A pass may append expected consumers; serialize its final manifest only at completion. `manifestIndex` is the first full-value occurrence index across the entire manifest and remains unchanged; hash collisions require full comparison.

#### Bounded result references and compatibility identity

8. Partition queries into consecutive groups of 16. For a result with a previous occurrence, RAW is the default. A REF may reference only one of the preceding four occurrences in the same group (`backDelta=1..4`); the group-first result is always RAW. Forward, cyclic, and cross-group references reject.
9. Compare complete `OrderInput` field values, including raw floating-point bits, to find the longest non-overlapping common prefix and suffix; store the middle inline. Checked arithmetic must prove `resultCount = prefixCount + middleCount + suffixCount`, and prefix plus suffix cannot exceed the referenced vector length. REF is selected only when its actual inline middle representation is smaller than RAW; ties among valid candidates select the nearest preceding occurrence. Hashes may index candidates but never prove equality. Restore verifies RAW is canonical when no legal shorter representation exists and verifies each REF's maximal prefix/suffix and deterministic tie-break.
10. Snapshot-facing immutable `returnedOrders` lists, equal `OrderInput` objects and equal manifest lists preserve the current public `assertSame` behavior. Use snapshot-local thread-safe weak-value interning: hashes locate candidates, full value comparison proves equality, and a live object already returned to a caller remains stable while that reference is held. Immutable snapshot/views strongly retain their required source. If owner budget cannot reserve an intern/view, fail closed; do not silently return a different identity. Do not build a permanent graph for every occurrence. Old package-private SoA-table size assertions move to the v6 compatibility tests; v7 tests assert public values, identity, occurrence order and source receipt.

#### Index, streaming and source publication

11. Keep primitive sequence-to-QCH raw-offset indexes for pass, consumer and query occurrences off wire. Sequences are contiguous from zero. Rebuild indexes during full structure/CRC validation using checked/reserved growth; locate raw offsets by the QCH directory rather than `offset / 65,536`. Cursor-backed immutable lists preserve `List` `size`, `get`, iteration, ordering and duplicates without retaining result rows. Random access may replay at most 16 explicit result references; no more than 16 block decode scratches of 65,536 bytes may be live. Public iteration must not leave an Inflater/native cursor open.
12. For every text/record length, perform a checked counting pass with the same strict UTF-8/field encoding rules, then bounded streaming output. Do not allocate a full UTF-8 array for a value up to 1 MiB or a complete record/result vector. Verify counted and written byte lengths exactly match. Choose query result encoding by streaming over detached values and prior records; do not first build complete `OrderInput` or vector lists.
13. In the existing `engineLock` scope, stage each query from the detached result and captured EXACT quote/depth source, compare fields and each result occurrence using an independent bounded cursor, then publish sealed blocks, occurrence index and high-water atomically. Pre-reserve every required allocation before publication. Failure before publication discards staging; uncertain publication enters the existing in-doubt freeze path. Consumer and pass publication retain current sequence and validation. Snapshot only at a complete cut with no active pass/consumer; copied tails may not alias the live mutable tail. Full trusted-source readback is required before issuing a receipt or promoting a candidate.
14. Logical accounting includes simultaneously live encoded buffers, directory/offset/hash primitive arrays, occurrence references, mutable and staged tails, compression/decode scratch, weak intern/cache entries/views, manifest index, candidate and restore copies, and old+new growth arrays. Charge aligned primitive arrays using the existing `align8(32 + capacity*width)`, at least 192 bytes per map/cache entry plus bucket arrays, and text views at `64 + 2*byteLength`. Shared immutable allocations count once and existing `encodedBytesAlreadyCounted` semantics remain. Overflow or insufficient `budget.remaining()` fails closed. Logical budget is not JVM/native heap measurement.

#### Restore and revisions

15. Query revisions become snapshot `6→7` / schema `3→4`; quote/depth becomes snapshot `6→7` / schema `5→6`; typed slot-9 codec becomes `5→6`; projection mapping becomes `5→6`. The outer envelope remains revision 3 with 37 slots. Older/unknown slot-9 revisions fail closed. `CareerStorageCapability` remains `UNSUPPORTED`.
16. Restore validates counts, event order, record lengths, text, enum/boolean codes, constructors, QCH block CRC, index continuity, reference shortestness and full manifest indexes before issuing private receipt. After full source readback, restored source generation N rebases to quarantined target generation N+1; old bytes remain unchanged, high-water does not repeat, and live publication remains unauthorized without a separate gate.
17. `hasSameCompactValues` streams positional field comparisons, including raw bits and public `manifestIndex`, and retains source/cut/receipt/candidate/target/thread identity binding. Equal values or a QCH CRC are not proof of trusted source identity.

#### Incremental block integration

18. Begin the owner Phase with Stage 0: extend `StockMainAction.util.qch1` with the minimum incremental sealed-block/container API. Preserve the existing `encode(InputStream)` and byte-array APIs. The new API seals one 1..65,536-byte raw block, exposes immutable container/block leases and raw/encoded lengths, emits an existing block header plus its original payload by ordinal, and assembles a set of leases into one QCH1 container.
19. The live owner retains immutable compressed block leases plus one published raw tail capped at 65,536 bytes. Each query is encoded into isolated staged tail/blocks; reserve all block, tail, index and old+new growth allocations before publication. After source readback succeeds, publish block head, indexes and high-water as one transition under the existing lock. Pre-publication failure discards staging; uncertain publication freezes the owner. An empty tail never creates an empty block.
20. A snapshot reuses sealed-block leases and copies/seals its current tail. The utility performs two metadata passes to emit one QCH1 header, directory and the original block payloads; it must not expand the full raw stream or recompress prior blocks. Checked arithmetic proves `20 + 33*blockCount + sum(encodedLen)` fits both the existing container limit and caller frame remainder before emission.
21. A restored container retains its private encoded allocation. Restored block leases may refer to slices of that allocation; shared immutable bytes are charged once. Container close is rejected without clearing bytes while any block lease remains live. Reassembled candidate bytes preserve each block's payload and CRC; source receipts remain independently required.

### Alternatives and Trade-offs

- Retaining nested lists, full `OrderInput` rows, or a global result-vector table preserves easy access but keeps the measured multi-million-row source and large capture/restore allocation peak.
- Rebuilding a full object graph on restore simplifies existing getters but defeats the bounded source representation; cursor-backed views preserve public `List` behavior and identity at the cost of bounded replay and local interning.
- Hash-only interning or equality-based reassignment of `manifestIndex` would break public identity/index behavior. Full comparisons and preserved first-use indexes cost budget and CPU but preserve compatibility.
- A single hard maximum record size would reject legitimate values that fit the adopted QCH1 and per-field bounds; length-delimited cursors instead stream records across blocks.
- The old SoA screen and its size cannot be transferred to this event format. The implementation must measure actual query bytes and full-frame `B`; only one actual 30-day 37-owner run can establish capacity.

### Migration, Compatibility, and Rollback

- The revision changes are private Career continuation revisions only. No supported Career storage format exists; old/unknown query or slot-9 revisions fail closed. No product retention/limit change or Legacy/Sandbox change is allowed.
- Before first new-format owner publication, disable the new writer and return to the old in-memory owner. After publishing a new chunk, preserve its reader until that Career ends; do not drop data or switch to an unaware writer. If no compatible reader exists, freeze the Career owner pending a verified lossless path.
- Reopen this decision before changing field order/codes, event order, 16-query groups, four-reference window, public list/element/manifest identity, `manifestIndex`, text normalization, QCH1, budget, lock order, source binding, rebase or publication authority.

### Phase Boundary

Implement only through the next dedicated slot-9 query-stream Phase. It begins with Stage 0 incremental sealed-block/lease/container framing in `util.qch1`; owner write remains stopped until that utility stage passes focused checks. Then implement the v7/schema-4 owner writer, bounded reader/index and cursor-backed public snapshot under this contract, and measure the actual integrated two-day full-frame size as a diagnostic. It does not complete other owner gates, strict durability, repository publication, the actual 30-day full-frame gate, `CareerStorageCapability`, or playable cross-process restart. Native UI remains deferred.

## Reopen Addendum: E3C.9 Slot-9 Shared Runtime Budget

### Status

`ADOPTED_WITH_GATES` (2026-12-04). This addendum reopens only the runtime budget ownership and the minimum quote/depth snapshot/decode accounting required by the query event-stream Phase. It does not change any wire field, schema/revision, QCH1 framing, retention rule, outer frame limit, or storage capability.

### Context and Current-State Evidence

- The prior query event-stream decision requires Query and Quote/Depth to consume one existing 256 MiB logical budget. The current `CareerOrderBookQueryHistoryEventStream` creates a private 256 MiB `LogicalBudget`; `CareerOrderBookQuoteDepthHistoryOwner` has no runtime reservation source.
- `CareerOrderBookQuoteDepthHistoryBinaryCodec.DecodeBudget` shares remaining decoded bytes between quote/depth and its nested query during one decode operation only. That decode-local object does not account for the live Query owner, quote/depth compact snapshot, or concurrently retained source/candidate/restore values.
- `CareerOrderBookQuoteDepthHistoryOwner.snapshot` constructs `CareerOrderBookQuoteDepthHistorySnapshot` and `CompactRows` from the retained records/summaries. `compactLogicalDecodedBytes()` and `compactValidationScratchBytes()` provide existing logical sizing inputs, but reservation after allocation would not enforce the adopted boundary.
- Separate 256 MiB caps do not enforce a 256 MiB aggregate. The older uncompressed quote/depth source graph already exists and retains its current lifecycle; this addendum does not retroactively introduce a new cap for that graph.

### Constraints

1. One source-bound slot-9 lifecycle has one 256 MiB logical ledger shared by Query and Quote/Depth, including a quarantined N+1 target and simultaneously live source snapshot, typed candidate, and decoded restore values.
2. A detached standalone decode with no source identity may own a separate ledger. It may not bypass reservations and later be promoted to a source-bound target.
3. Preserve the current `OrderBook` lock order. The budget's internal lock tracks counters only and never calls back into `OrderBook` or the model.
4. Preserve quote/depth source rows, retention, pins, query semantics, wire/schema revisions, 128/256 MiB product limits, outer revision 3, and 37-slot manifest.
5. Charge actual managed allocations before creation/growth. Follow existing `align8(32 + capacity * width)` for primitive arrays; do not add a second array header/alignment charge where the QCH1 utility already includes it. Charge independently allocated object/lease/view costs at their allocation sites.

### Decision

1. `OrderBook` creates one `CareerOrderBookSlot9LifecycleBudget` when it installs the Quote/Depth and Query owners. That object exposes checked reservation/release and the `Qch1AllocationBudget` lease contract and is injected into both owners. It is not a per-owner or per-codec 256 MiB allowance.
2. Query stream allocations remain charged before allocation: encoded payloads and copies, block/directory/index arrays, tail/stage, maps/intern/views, cursor/compression scratch, snapshot tails, candidate/restore copies, and old+new growth. Shared immutable storage is charged once by allocation identity; distinct copies are charged separately. Lease transfer/refcount release must not invalidate an immutable view that is still live.
3. Quote/Depth keeps its current raw owner records, prepare/commit path, and retention. Its snapshot builder passes the shared ledger into `CompactRows.fromLists`; compact row/stamp/display/summary columns, canonical lookup, array growth overlap, and validation scratch reserve before allocation/growth. Temporary reservations release when their work ends; a successful snapshot retains the lease for its lifetime. Snapshot encoded/decoded candidate and restore copies use the same source-bound ledger.
4. Quote/depth stored source-record decode and its nested query decode consume the same remaining value. An independent decode can create one standalone ledger of the same limit. Existing `encodedBytesAlreadyCounted` semantics remain: borrowed already charged bytes are not charged twice; a new byte copy is charged again.
5. Candidate work uses reserve → construct → validate → atomic lease transfer. Any failed or over-budget attempt releases its temporary reservations and preserves published owners/high-waters. Snapshot/restore budget exhaustion rejects only that candidate. Only uncertain owner publication uses the existing in-doubt freeze. The complete 37-owner frame remains under its existing outer encoded-owner budget and is not charged again as a slot-9 allocation.
6. The legacy uncompressed quote/depth source graph remains separately measured; this addendum does not claim the 256 MiB logical ledger is a total JVM/native heap cap.

### Alternatives and Trade-offs

- Keeping one budget per owner or per decode preserves local simplicity but permits aggregate slot-9 allocation to exceed the adopted 256 MiB boundary.
- Adding a new limit to legacy uncompressed quote/depth source rows would change retention behavior and impose a new runtime cap; this is outside the adopted decision.
- Charging after `CompactRows` construction can report an overrun but cannot fail before allocation, so it does not meet the reservation contract.

### Migration, Compatibility, Rollback, and Reopen Trigger

- This is an in-memory accounting/API change only. No persisted bytes, revisions, public APIs, outer frames, or Career gameplay semantics change. Existing QCH1 public byte-array/stream APIs remain unchanged.
- Before the new shared budget owner is installed, the previous writer remains available. If reservation accounting fails before publication, discard the candidate and preserve the last complete state. After new-format publication, retain the compatible reader; do not drop history or switch to a writer that bypasses the shared ledger.
- Reopen before changing the 256 MiB limit, quote/depth retention/pin rules, Query event encoding, QCH1 framing, outer owner frame budget, source binding, or `OrderBook` lock order.

### Phase Boundary

The query event-stream Phase is amended to implement the shared lifecycle ledger and minimum Quote/Depth snapshot/decode hooks in addition to the Query owner. It may modify `OrderBook`, `CareerOrderBookSlot9LifecycleBudget`, Query event stream/owner/snapshot/codecs, and Quote/Depth owner/snapshot/codec plus directly required slot-9 decode-context propagation through the typed codec/runtime route. It must not change the other 36 owners or any wire/schema revision. Focused budget fixtures and a narrow independent review are required; this addendum does not authorize the 30-day gate, full-suite run, Career storage enablement, or UI work.

## Reopen Addendum: E3C.9 Generation Handles and Continuous Slot-9 Pool

### Status

`ADOPTED_WITH_GATES` (2026-12-04). This narrow addendum clarifies lifetime and authority across source/candidate/restore generations. It does not change the 256 MiB limit, wire/schema revisions, retention, or restore-only quarantine.

### Context and Current-State Evidence

- `CareerOrderBookSlot9LifecycleBudget` currently combines the 256 MiB allocation counter with one generation number.
- `OrderBook.restoreCareerPublicActivityHistoryOwner` currently creates a new budget for target generation N+1 before the paired Quote/Depth and Query owners are attached. The paired restore then validates that this fresh budget has generation N+1 and injects it into both target owners.
- `Qch1StreamingContainer.compose` requires block leases to originate from the same `Qch1AllocationBudget` object. A per-generation budget object therefore cannot safely compose source N blocks with target N+1 leases, even if both counters happen to carry the same limit.
- The source-bound restore permit chain already authenticates the active source cut, candidate target root, restore thread, target generation, and detached owner readback. N+1 remains restore-only and is not authorized to append or capture as a source.

### Constraints

1. One source-bound Career slot-9 lifecycle owns one allocation pool for its entire lifetime, including N source, snapshots/candidates, quarantined N+1, and any later authorized N+1-to-N+2 transition.
2. Pool identity is distinct from generation authority. A budget/pool object cannot stand in for a generation, root, role, or restore permit.
3. Same immutable block allocation is charged once while any source/snapshot/target lease retains it. A new byte copy, index, lease, or metadata allocation is reserved separately before allocation.
4. An independent standalone decode may use a separate pool but has no authority to become source-bound or publish a target.
5. Preserve existing restore cut validation, thread/root identity, lock order, fail-closed behavior, wire format, and target quarantine.

### Decision

1. Keep one immutable-lifetime 256 MiB allocation pool and introduce a distinct immutable generation handle. The handle records Career ID, generation, exact root identity, role (`SOURCE`, `RESTORE_TARGET`, or `STANDALONE`), restore authority identity when applicable, and a reference to the shared pool.
2. Each Query and Quote/Depth owner validates its generation handle. `Qch1AllocationBudget` receives the shared pool object, never a per-generation handle, so QCH1 block leases retain allocation identity across generations.
3. Restoring the 36J.1 activity owner does not allocate or bind a fresh slot-9 pool. Only after the paired 36J.2/query restore permit verifies the exact source cut and target root may it derive an N+1 `RESTORE_TARGET` handle from the live source `SOURCE` handle. Missing, standalone, cross-Career/root, wrong-generation, wrong-role, stale-permit, or wrong-thread sources fail closed.
4. The N+1 handle remains restore-only quarantined. Only a separately authorized atomic publication can promote the same pool into a new N+1 `SOURCE` handle. The next candidate then derives N+2 from that handle; it does not reset the 256 MiB allowance.
5. Releasing one generation releases only its references. An immutable block reservation is released when its final holder closes. Failed restore/candidate work releases its temporary reservations and leaves the published source and high-waters intact; existing uncertain-publication freeze rules remain unchanged.

### Alternatives and Trade-offs

- Creating a new pool per generation is simpler but resets the 256 MiB allowance and breaks QCH1 lease identity across source and target.
- Keeping generation on the pool conflates resource accounting with restore authority and makes future N+1 publication either reject valid reuse or silently grant a fresh allowance.
- Re-encoding immutable source blocks per generation avoids lease identity sharing but adds a full byte copy and requires charging that copy before allocation.

### Migration, Compatibility, Rollback, and Reopen Trigger

- This is an in-memory ownership and permit-propagation change. No persisted bytes, schema/revisions, public gameplay, or Career storage capability changes.
- Standalone decode remains isolated and cannot be promoted. Existing source readers and QCH1 byte-array APIs remain compatible.
- Before source-bound restore publishes anything, failure discards only target handles and temporary leases. Keep the source handle and pool unchanged. N+1 remains quarantined until existing publication authority is separately available.
- Reopen before changing the limit, QCH1 allocation identity/lease rules, wire/schema format, restore thread/root/cut authority, or target publication/quarantine boundary.

### Phase Boundary

Implement this handle/pool distinction and source-permit plumbing within `E3C.9-SLOT9-QUERY-EVENT-STREAM-OWNER`. Add focused evidence for pool identity and aggregate accounting across N→N+1 and simulated authorized N+1→N+2; do not enable source publication, storage, the 30-day gate, or UI. Full Stage 1 review remains required after the plumbing and query/quote snapshot accounting are complete.
