# Phase：E3B.25B-D Trusted Career Public-Intelligence Producer Wiring

## 狀態

`DONE_WITH_RESIDUAL_RISK`。原 D runtime wiring 與既有獨立 reviews 保留 `PASS_WITH_RESIDUAL` 歷史結果；E3B.25B-F 對 failure dispatcher、account drain／scheduler stop、authority finally 與早期 local permit revoke 做的 targeted follow-up 已由獨立 Reviewer `PASS_WITH_RESIDUAL`，D AC8–12 通過，無未解 P0–P3。F 保留正常路徑 one-use bridge consume；invalid handler 不再依 permit 自述進 fallback，可信 root-private routes 在 handler failure 後立即走 own-cell fallback；finally 與 early revoke 均只撤銷 `permit.root == this`。F production compile 通過、failure-gate class 15/15 通過。原 D 五個 focused classes 41/41 與後續 authority-finally class 12/12 是歷史證據。Active scheduler archive-overflow/restart、after-reservation clean no-op、executor cancel/shutdown 雙失敗、JDK 內部 read-lock OOM 與任意動態交錯仍未驗證。Career storage 仍 `UNSUPPORTED`；E3B.25B-E coverage-start 保有獨立 `PASS_WITH_RESIDUAL`。

## Phase ID 與 Goal

- **Phase ID：**E3B.25B-D
- **Goal：**只為 trusted fresh Career root，將 tick 前 preflight、model tick、Public Intelligence producer、bounded source journal 與 append-only archive 串成具 confirmed-prefix／`IN_DOUBT` 語義的歷史寫入循環。
- **完成邊界：**完成此 root journal 的 L1/L2 transition writer。Career 全體歷史、存讀續玩、多日玩法與 UI 不在本 Phase。

## In Scope

1. 在既有 root/model lifecycle lock 內提供 ADR 授權的 fixed-purpose、無 caller callback Career tick probe：`StockMarketModel.probeCareerRootTickEligible(CareerRootPermit, CareerTickProbePermit)`。Probe 僅回 eligible/no-op，不執行 tick 或 producer；保留 root permit、巢狀 `activeCareerRootPermit`、model lifecycle/account mutation lease、closed／retired／detached／RESTORING、committed-trade freeze、settlement failure、paused／phase 次序。Temporary thread-local 在 `finally` 清除，mutation lease 在 probe 返回前釋放。
2. Eligible trusted fresh Career tick 先填 root-preallocated preparation identity，尚不建立 active pass 或 failure authority，再呼叫 C archive 執行 checked `archiveSize + 14`、`nextSequence + 14`、`timeStep + 1` preflight。Preflight 成功後才升為 active pass、簽發 one-use failure authority；authority 在 tick 前 issue，僅 `TICK_STARTED` 後可 consume。Preparation 與 active pass 必須是互斥且可辨識的狀態，不能只更名共用 active holder。
3. 保留正式 producer 順序與既有資料欄位：capture public fact frame；evaluate／apply L1、建立 view、按 enum 順序產生 L1 transitions；evaluate／apply L2、建立 view、按 enum 順序產生 L2 transitions；最後更新 views、current caches、produced tick、evaluation 與 pass counters。
4. 每個 transition candidate 先將 sequence/pass stamp 寫入預配置 primitive pending state，再建立 immutable record。沿用 `(CareerId, CAREER_ROOT_PUBLIC_INTELLIGENCE, PRIMARY, record.sequence)` stable identity，generation 保留 technical provenance。
5. 每筆 candidate 在 record/evidence 建立前，先將 sequence/pass stamp 寫入預配置 primitive pending state；sequence 不回收。Archive append 前，先從 confirmed source 建立獨立候選狀態，完成 deque copy、L1/L2 counters、retention/drop 與 sequence/high-water 計算；所有配置與淘汰均只作用於候選副本。之後將 record 暫存在 private staging、append C archive，成功後以單一 source-state reference 發布 rows/counters/retention/drop/confirmed sequence。Archive-local high-water 不等於 confirmed prefix；任一步結果未知即保留既有 confirmed prefix、標 pass `IN_DOUBT` 並走 B sticky failure gate，不回滾 tick／成交或重播。
6. pass 僅在 L1/L2 state、source/archive records、views、current caches、produced tick 與 counters 全完成後才可標 `COMPLETED`。先撤銷一般 failure authority，再完成 archive pass；從撤銷至 root finalization 之間，preallocated active identity 與不依賴 archive reservation 的 emergency fallback 必須保留。若 archive 已完成但 root finalize 失敗，整體結果仍是 `IN_DOUBT`，須 sticky-stop 並禁止 capture/full-frame。Eligible 零筆 pass 也更新完成 tick/pass counters但不消耗 sequence。Probe 判定 no-op 不建立 pass、不做 preflight、不推進 tick/owner state。
7. 未確認 candidate 不得由 history queries、head cursor、retained list/lookup、research evidence validation、metrics、retention/drop counters 或 Career owner/full-frame capture 暴露。History latch 後的 Career query 按本 Phase AC9 固定回安全 unavailable，不得回空集合、成功 cursor、過期或部分 workspace。
8. Reservation 後若發現可證明無 mutation 的 no-op，仍須清 reservation、撤銷 authority，並證明 sequence/high-water 不變；確認清理後維持既有 scheduler。其他 clean pre-tick refusal 只有在 reservation 清除、authority 撤銷且 confirmed high-water 未變時回報 `PREVENTED`；停止當前 scheduler repetition 避免 hot loop，不 latch，明確 start 可重試。Cleanup 未知或 tick 已開始後 outcome 未知，一律 `IN_DOUBT` 並 sticky-stop。
9. Failure handler 只在 journal、fact provider、OrderBook engine monitors 與 model mutation lease 退出後，仍持有原 root lifecycle lock 及 exact-bound model lifecycle monitor 時呼叫；依序 reject、drain account aliases、sticky-stop scheduler，並在釋放外層 locks 前完成。
10. 只讓 trusted fresh Career root 使用新 archive writer。Untrusted／unknown Career、Legacy 與 Sandbox 維持原 bounded producer 行為，不得升格宣稱完整歷史。
11. 維持 Career storage `UNSUPPORTED`；不新增 save/load、restore、publish、replacement／rebind。

## Out of Scope

- OrderBook activity、quote/depth、daily summary、玩家限價單、NPC／Belief 與其他 history owners。
- Career save/load、restore、publish、E3C、E4、UI。
- 改動 research identity／lookup semantics、Legacy／Sandbox、V1/V2、G-06／News、撮合或帳務。
- 改變已採納 ADR 的 14-slot 上界、sequence 消耗、coverage 起點、failure classification、retry 或 lock order。

## Architecture Decision Reference

- [E3B exact-continuation ADR，E3B.25B addendum](../architecture/adr-career-exact-continuation-e3b.md)：Decision 1–8、Preflight Admission 與 Clean Refusal Contract。
- [E3B.25B-D bridge ADR addendum](../architecture/adr-career-exact-continuation-e3b.md)：受限 public bridge 簽章、preparation/pass、staging/confirmed prefix、query failure 與 finalization fallback 的正式決策（見該 ADR 最後一節）。
- [E3B.25B-A 架構 Phase](PHASE_3B_10_E3B_25B_A_ARCHITECTURE_REOPEN.md)、[E3B.25B-B failure gate](PHASE_3B_10_E3B_25B_B_CAREER_HISTORY_FAILURE_GATE.md)、[E3B.25B-C archive component](PHASE_3B_10_E3B_25B_C_CAREER_TRANSITION_ARCHIVE.md)。
- [E3B.25B parent Phase](PHASE_3B_10_E3B_25B_CAREER_PUBLIC_INTELLIGENCE_HISTORY_OWNER.md)：其餘 owner／source gates 與 Career storage 邊界。

## Dependencies

- E3B.25B-A、B、C 完成；C archive/preflight 只有 component-level evidence，不能代替 D live writer evidence。
- E3B.25B-D ADR addendum 已完成 Architecture Gate；實作必須只使用其中固定用途 bridge shape，不擴張 public API 權限。
- 獨立 Reviewer 於實作前審閱本 Phase AC、實作範圍與 source crosswalk；未解 P0/P1 或任何必要路徑維持 `UNKNOWN` 時，producer wiring 保持 Pending。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：eligible probe、preparation/pass 生命週期、tick／producer 呼叫及 clean-PREVENTED scheduler 行為。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：加入 ADR 核准的 fixed-purpose root tick no-op／eligibility probe；既有 admission 順序不變。
- `StockMainAction/src/main/java/StockMainAction/model/user/CareerAccountMutationGate.java`：Career mutation lease 在取得 read lock 前完成應用程式 lease 配置；取得鎖後任何 admission 例外均經 finally 釋放。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`：Career producer dual-write、顯式 candidate sequence、confirmed read boundary。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/CareerPublicIntelligenceTransitionArchive.java`：使用 C 的 reservation、candidate、append/high-water、complete、cancel、`IN_DOUBT` primitive。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`、history view/query 與相關 focused tests：驗證僅複製／暴露已確認資料。
- `StockMainAction/src/test/java/StockMainAction/`：producer、journal/archive、root failure gate 聚焦測試。
- 本 Phase、parent Phase、`docs/architecture/gaps.md`、owner inventory 與 GDD 進度。

## Source Crosswalk：現況與接線目標

### 已由 source 確認

- Trusted `GameSessionRuntime.createCareer` 在 root claim 中建立並綁定 private journal；scheduler 在 claim 後才啟動。Coverage 從該 journal 安裝後開始，bootstrap 不回填。
- Root 的 `runSimulationTick()` 目前在 root/model lifecycle locks 內呼叫 model tick；Career tick 未前進時略過 producer，否則呼叫 `publicIntelligenceJournal.produce(model)`。
- Model tick 在 lifecycle monitor 與 account mutation lease 下，依序檢查 closed／retired／detached／RESTORING、root permit、committed-trade freeze 與 settlement failure；只有所有檢查通過後，才以 paused／非交易階段 no-op 返回。eligible tick 才開始 mutation 並增加 `timeStep`。
- Journal `produce()` 順序為 tick backward/same-tick gate → fact provider → L1 evaluate/apply/view/transitions → L2 evaluate/apply/view/transitions → current views/caches、produced tick 與 counters。
- L1 迴圈依 8 個 `MarketSignalType` enum 值最多產生 8 筆；L2 迴圈依 6 個 `ParticipantActivityType` 值最多產生 6 筆。每個 enum type 每 pass 最多一筆，預留上界為 14。
- 現行 transition builder 直接遞增 `nextSequence`；ACTIVATED／REACTIVATED 可能先改 `seen` set；bounded source append 會立即更新 count 並依筆數／tick retention 淘汰舊記錄。D 必須把 source provisional staging 與 dual-write 確認後的 counters/retention commit 分開，否則 archive 失敗時會改變已確認查詢視圖。
- `PublicMarketFactProvider` 不保留 model/order/transaction reference；capture 呼叫 model detached fact APIs 並只保存 frame/depth cache。Root journal field 為 private；production source 下的 journal 所有呼叫均經 `GameSessionRuntime`，外部 root 查詢回傳 view／list／metrics／snapshot 值。
- Root 已持 exact model lifecycle boundary 才進 producer；provider 對 model 的 synchronized fact call 是同執行緒重入。B failure path 要求退出 journal/provider/engine monitors 與 mutation lease 後，仍持 root/model lifecycle locks 才 drain aliases。
- ADR bridge 的唯一授權形狀為 model `probeCareerRootTickEligible(CareerRootPermit, CareerTickProbePermit)`，以及 journal `prepareCareerHistoryFromRoot(model, permit)`、`cancelCareerHistoryPreparationFromRoot(model, permit)`、`produceCareerHistoryFromRoot(model, permit)`、`completeCareerHistoryFromRoot(model, permit)`。所有新增 permit 為 `public static final`／private constructor，由 trusted root 簽發，綁 exact root/model/journal/CareerId/generation/thread/stamp/use；不得提供 owner/archive/reservation getter、callback 或可重用一般 handle。驗證 permit 時不得在 journal monitor 內等待 root/model lock。

### Reader／writer／replacement 與 lock crosswalk

| 路由 | 目前 owner／呼叫方向 | D 的 latch／alias 邊界 |
|---|---|---|
| Live journal 建立與 producer | Trusted `createCareer` 在 root claim 中建立並綁 root-private journal；正式 production `produce()` 呼叫經 `GameSessionRuntime.runSimulationTick()`，root → model tick → root-owned journal。 | 只 trusted fresh root 啟用 dual-write；coverage 自 journal 安裝後，沒有 bootstrap 回填。 |
| Journal public readers | Root wrappers：`readFormalTradingWorkspace`、`readPublicMarketIntelligence`、`readParticipantActivity`、`readPublicTransitions`、`publicIntelligenceHeadCursor`、`publicIntelligenceMetrics`、`readPlayerResearchWorkspace`；研究/取證另有 `findRetainedTransition` 與 retained evidence validation。 | 所有 history-derived routes latch 後 safe-unavailable；generation/retirement validation priority 保持。 |
| Query facades/adapters | `FormalTradingQueryFacade` 的 live root-backed methods，以及 `PublicMarketIntelligenceRuntime`、`ParticipantActivityRuntime` 都委派至 `GameSessionRuntime`；沒有直接 journal reference 或 live Career query 旁路。`FormalTradingQueryFacade.preview()` 走 `TradingSwingUiPreviewProvider`，屬 UI preview，非 live Career root 路徑。 | Live root queries 共用 root 的 latch unavailable policy，不建立另一套錯誤或 fallback 行為；UI preview 不屬 D 範圍。 |
| Safe independent readers | `readFormalTradingSnapshot`、`readPlayerNews`、`readCareerPublicTechnicalIndicatorSamples`、account、working orders、trade history、order-book exposure/depth 走各自 detached capture/query。 | 保持原 availability；history latch 不連帶封鎖 News、技術指標及不依賴 journal 的交易資料。 |
| Owner/full-frame capture | Career public-intelligence owner snapshot 與所有包含此 journal 的 full-frame/owner capture 由 root/model capture boundary 進入；一般 Career `captureSnapshot` 仍由 storage unsupported 規則拒絕。 | failure latch 後拒絕整體 capture/full-frame，不得拼出部分或舊 frame。 |
| Account/model mutation lease | Career tick 在持有 model lifecycle monitor 後取得 `CareerAccountMutationGate.MutationLease`，model 返回 root 前釋放；account aliases 共用 B 的 mutation gate lease。B failure drain 在 root/model locks 仍持有時拒絕新寫入並排空舊 lease。 | Producer failure handler 不得在 model/account mutation lease 內取得 gate writer；需在 lease 退出、journal/child monitor 退出後執行 reject → alias drain → scheduler stop。若發現 lease 期間有 callback/reverse wait，停止並保持 AC10 Pending。 |
| Replacement/rebind | Career publish replacement 在 `CareerStorageCapability.UNSUPPORTED` 下於 journal swap 前拒絕；journal live field 為 private，已檢查 production aliases 皆經 root。 | 這只證明本 Phase trusted fresh-root 範圍；E3C 開啟 replacement/rebind/restore 時重審，不推論未來安全。 |
| Child monitors/callback | `PublicMarketFactProvider` 保存 detached frame/depth cache，不持有 model/order/trade reference；producer capture 對 model 為同執行緒重入，再進 OrderBook engine；目前 source 未發現 child→root callback 或跨 thread callback。 | 這是已查 source 的靜態結論，不是動態無死鎖證明。實作中若發現反向等待、跨 thread callback 或新 live alias，立即停止並把 AC10 留 Pending。 |

Live order 為 `root lifecycle → model lifecycle → journal → provider/child → same-thread model re-entry → OrderBook engine`。Failure handler 僅在 journal/provider/engine monitor 與 model mutation lease 退出後、仍持 root/model lock 時執行 reject → account alias drain → sticky-stop。Legacy/Sandbox 與 untrusted Career 維持原 bounded producer，不能存入 trusted Career archive。

## Acceptance Criteria

1. **Admission／no-op：**probe 依 ADR 順序先確認既有所有拒絕條件；no-op 不 reservation、不產生 pass、不改 tick、sequence 或 owner state。Eligible 與 model tick 使用相同 admission 狀態；probe 無一般 callback／caller-supplied model operation。
2. **Preparation／active pass：**preallocated exact root/model/journal/CareerId/generation/thread/stamp preparation identity 在 reservation 前設置；preflight 成功前沒有 active pass 或 failure authority。Preflight 成功後才建立 active pass 並於 tick 前 issue one-use authority；僅 `TICK_STARTED` 後可 consume。所有已 issue authority 在完成、after-reservation no-op 或 clean PREVENTED 時均撤銷。
3. **Preflight：**eligible trusted tick checked 預檢 archive size、14 slots、sequence range、timeStep 與 preparation/pass stamp；overflow/refusal 不開始 model tick。Capacity reservation 不改 entry、sequence 或 confirmed high-water。
4. **Producer compatibility：**L1/L2 evaluation、enum iteration、record fields/evidence、source expiry、view、Legacy／Sandbox bounded query 與 research semantics 保持既有行為；來源 vocabulary 若非 8+6 必須拒絕接線並重新審查。
5. **Per-record confirmed prefix：**候選 sequence/pass stamp 先寫 primitive pending state，再建立 record；Career 先在未發布副本完成 source rows/counters/drop/retention/high-water，source private stage 不改已發布資料；archive append 成功後只用一次 source-state reference 發布。Archive-local high-water 不等於 confirmed high-water；失敗保留先前 prefix、pending 候選不可重用 sequence。Legacy／Sandbox 保持原 bounded producer 路徑。
6. **Exposure／latch query boundary：**未確認 candidate 不得由 history queries、head cursor、retained list/lookup、research evidence validation、metrics、retention/drop counters 或 capture 作為已確認資料讀取；provisional source stage 不更新公開 counters 或淘汰既有 confirmed rows。History latch 後整個 `readFormalTradingWorkspace` 及 `readPublicMarketIntelligence`、`readParticipantActivity`、`readPublicTransitions`、`publicIntelligenceHeadCursor`、`publicIntelligenceMetrics`、`readPlayerResearchWorkspace`、journal retained lookup/research evidence validation、Career owner/full-frame 一律丟出 `IllegalStateException`，訊息固定為 `Career public intelligence history is unavailable`；不同回傳型別使用相同例外類別與訊息，不回空資料、成功 cursor、過期或部分 workspace。Generation/retirement 入口驗證優先；`readFormalTradingSnapshot`、`readPlayerNews`、`readCareerPublicTechnicalIndicatorSamples`、account/orders/fills/depth 維持原 availability，retirement/cleanup 仍可用。Archive/source partial success 必須在 root locks 釋放前經 failure latch。
7. **Pass completion／root finalization：**pass 最後才於 source states、records/archive、views/current caches、produced tick 與 counters 均完成後標 `COMPLETED`。Archive completion 前先撤 authority，但 preallocated identity/fallback 留到 root finalization 成功。Archive complete 後 root finalize 失敗仍 `IN_DOUBT`、sticky-stop、禁止 capture/full-frame。Eligible zero-entry pass 更新 completed tick/counters，但不消耗 sequence。
8. **PREVENTED／IN_DOUBT：**reservation 後可證明 no-mutation 的 no-op 必須確認清 reservation／authority 且 sequence/high-water 不變，然後保留 scheduler。其他 clean PREVENTED 停止本次 scheduler repetition但不設 sticky latch，明確 start 可重新預檢。Cleanup 未知或 tick started 後任何 producer outcome 未知都保留 confirmed prefix、標 `IN_DOUBT` 並走 sticky latch，不回滾／重播。
9. **Failure lock cut：**handler 在 journal/provider/engine monitors 與 model mutation lease 離開後、仍持原 root lifecycle lock 及 exact-bound model lifecycle monitor 時執行；reject → account alias drain → scheduler stop 均在外層 locks 釋放前完成。
10. **Alias／reverse callback：**reader/writer/replacement 表列出 private root owner、所有 root query、capture、research lookup 與 publish replacement guard；detached query values 不含 mutable journal alias。已檢查 provider/child 沒有反向 callback，OrderBook/model 為同執行緒重入。未知反向等待、跨 thread callback 或 live alias 仍阻止本 AC 通過；靜態盤點不宣稱動態無死鎖，E3C replacement/rebind 另審。
11. **Trust／coverage：**只有 trusted fresh root 啟用 archive dual-write；coverage 自 fresh root journal 安裝後實際產生的 L1/L2 transition 開始。不回填 bootstrap、不宣稱全 Career history 或整個 model tick 原子成功。
12. **Review／scope：**Phase AC 全數有結果，production compile 與限定 focused tests 通過，獨立 Reviewer 無未解 P0/P1；Git scope、尚未驗證事項、Residual risk 與 rollback 均有記錄。任何 public/general API、sequence/failure/lock contract 變更需先回 Architect／ADR。

### 實作驗收現況（2026-11-16）

| AC | 結果 | Evidence／限制 |
|---|---|---|
| AC1–2 admission、no-op、preparation | `PASS_WITH_RESIDUAL` | 除 paused no-op／replay 外，新增 paused+closed 交叉測試確認 probe 與真實 root tick 先回相同 closed rejection；新增舊未使用 bridge permit 跨 pass reuse 拒絕測試，確認不 freeze root。Preparation 後 journal cancellation/no-op 的完整 live path仍未直接觸發。 |
| AC3 preflight | `PASS_WITH_RESIDUAL` | Archive component checked arithmetic／14-slot overflow tests 通過；root `timeStep == Integer.MAX_VALUE` 測試確認 tick 未推進、history 未 latch。Archive sequence/capacity overflow 的 active scheduled root 與其明確 restart 尚未直接注入。 |
| AC4 producer compatibility | `PASS_WITH_RESIDUAL` | Career successful pass/source/archive high-water 對齊；Legacy/Sandbox 維持舊 bounded append/read path。所有 runtime/error permutation 與長跑 parity 未驗證。 |
| AC5 per-record confirmed prefix | `PASS_WITH_RESIDUAL` | 兩個 live `runtime.runSimulationTick()` fault cases：source candidate copy failure 與 archive append failure；均保留先前 retained rows/counters/drop/sequence、拒絕查詢並 latch。正常 pass 的 owner snapshot 驗證 source/archive high-water 對齊。VM／process failure不在 in-memory guarantee 內。 |
| AC6–7 query latch、completion/finalization | `PASS_WITH_RESIDUAL` | 固定 unavailable query 測試通過；archive-complete 後 root finalization fault 走 fallback，拒絕 owner 與 full-frame capture。Career save/load 未開啟。 |
| AC8 PREVENTED／IN_DOUBT 與 scheduler | `PASS_WITH_RESIDUAL` | 原 PREVENTED／logical-stop evidence 保留；F 更新 trusted internal failure fallback 與 root-private completion progress，failure 後 sticky-stop 經獨立複審通過。Live after-reservation clean no-op 與 executor cancel/shutdown 雙失敗仍未直接測。 |
| AC9 Failure lock cut | `PASS_WITH_RESIDUAL` | 原 live producer-fault tests/source crosswalk 保留；F 使用 exact final original binding drain，root progress 在 root/model lifecycle locks 釋放前完成，獨立複審通過。動態鎖交錯與 repo 外 alias/callback 未涵蓋。 |
| AC10 Alias／reverse callback | `PASS_WITH_RESIDUAL` | 原 reader/writer/replacement crosswalk 保留；F mismatch containment drain call path經獨立複審通過。靜態盤點不宣稱動態無死鎖，E3C replacement/rebind 另審。 |
| AC11 Trust／coverage | `PASS_WITH_RESIDUAL` | E3B.25B-E trusted fresh-root coverage evidence保留；F local/foreign permit revoke 與 root-bound fallback 經複審通過。Coverage 仍從 fresh journal install 後開始。 |
| AC12 compile/tests/review/scope | `PASS_WITH_RESIDUAL` | 原 D compile、41/41 與 authority-finally 12/12 reviews保留；F production compile、failure-gate 15/15 及獨立 affected-AC review 通過。Whole-tree diff attribution受既有 dirty/untracked worktree限制。 |

## Test Strategy／Expected Evidence

- Production compile：原 D implementation `mvn -q -DskipTests compile` 通過；authority-finally 修正後由 focused test compile 覆蓋。
- Focused suite：原 D implementation 的五個 test classes 共 `41/41` 通過；authority-finally 修正後 `GameSessionRuntimeCareerHistoryFailureGateTest` 為 `12/12` 通過。
- Live failure cases 先鎖住 root lifecycle、啟動 scheduler，再實際呼叫 `runtime.runSimulationTick()`；source candidate copy 與 archive append 兩種失敗均保留原 source/archive prefix、拒絕 history query、latch 並停止 scheduler。正常 Career owner snapshot 驗證 source/archive high-water 一致。
- Gate 測試驗證 read admission 失敗不遺留 read lock；archive component tests 驗證 14-slot、checked overflow 與 reservation/cancellation；root finalization failure 驗證 owner 與 full-frame capture fail closed。
- 新增兩項 gate evidence：paused+closed 時 probe 與 `runSimulationTickFromRoot` 產生相同 closed rejection；未使用的舊 preparation bridge permit 在 pass object reuse 後因 immutable stamp 不同而拒絕，且不 latch root。Overflow 測試重設測試欄位前直接斷言 tick 未推進。
- 未動態驗證：live preparation 後 clean no-op/cancel、archive sequence/capacity overflow 的 active scheduled root/restart、cancel 與 shutdown 同時失敗的 executor、JDK readLock 內部 OOM、任意鎖交錯、完整 Legacy/Sandbox long-run parity。Scheduler same-runnable identity post-check 有 source implementation，仍不宣稱雙重 cleanup failure 或 restart interleaving 已動態證明；相關項保留為 residual，不新增 production seam。
- 不跑全套測試、UI、stress 或 desktop acceptance。
- 最終獨立 Reviewer 已檢查 bridge 範圍、source order、confirmed exposure、failure lock cut、scheduler、reader/replacement crosswalk、AC、測試證據與 residual。Authority-finally follow-up re-review 已確認 AC3/AC12 修正通過，無未解 P0–P3。

## 最終獨立複審

- 日期：2026-11-16；結果：`PASS_WITH_RESIDUAL`；未解 P0／P1／P2／P3：無。
- AC1–AC12 均有結果；五個 focused test classes 為 41/41，production compile 通過。複審確認新加的 paused+closed admission-order、舊 bridge permit 跨 pass stamp 拒絕、tick overflow 不推進，以及 live producer fault 保留 confirmed prefix 的證據與本 Phase 範圍一致。
- 仍未驗證：active-scheduler archive overflow/restart、after-reservation clean no-op/cancel、executor cancel/shutdown 雙失敗、JDK read-lock 內部 OOM、任意動態 lock interleavings、Legacy/Sandbox long-run parity、repo 外 aliases/callbacks、VM/process failure 與完整 dirty-tree diff attribution。Career storage 維持 `UNSUPPORTED`；coverage 從 trusted fresh journal 安裝後開始。
- Reviewer 核對 runtime SHA-256 前綴／摘要：`A252D356…21E720B5`；focused test SHA-256 前綴／摘要：`789D76AE…05A04B54E`。此紀錄作為本次複審識別，不取代完整 dirty-tree baseline。

### 受影響 AC follow-up re-review（2026-11-16）

- Parent review 發現 ADR 對 success/no-op/clean PREVENTED 路徑的文字要求 `finally` revoke。現已加入在 exact pass/stamp identity 下執行的冪等 final revoke；保留 archive completion 前與 no-op cleanup 前的顯式 revoke，failure dispatcher／fallback 仍先完成 reject → drain → scheduler stop。
- `GameSessionRuntimeCareerHistoryFailureGateTest` 修正後 12/12 通過；已增加 live source failure 後 permit inactive／authority-revoked assertions。
- 獨立 Reviewer re-review 結果：`PASS_WITH_RESIDUAL`，無未解 P0–P3。Runtime SHA-256：`668681904993280B2C42B78CFF8D3512848BAE5313A42D1AC9396B420A81E04D`；test SHA-256：`F692119C0844359FFF3ED4A0B4865A5F69947111BEC85D3805B778BA57ECC41E`。Reviewer 核對修正後 Surefire XML 為 12/12，未重跑測試。
- Coverage-start snapshot contract 由 E3B.25B-E 處理並獲獨立 `PASS_WITH_RESIDUAL`；parent AC6、AC8、AC12 均保留該 evidence。F 後續已完成 targeted re-review：parent AC1/2/3/5/10/11 與 D AC8–12 均為 `PASS_WITH_RESIDUAL`，無未解 P0–P3。此 D follow-up 的 12/12 是歷史證據；最新 failure-gate 類別 15/15 見 F Phase。

### E3B.25B-F failure-route re-review（2026-11-16）

- F 保留 B AC2 要求的健康 one-use bridge consume；invalid／replayed／cross-root handler 呼叫只拒絕，trusted root dispatcher 在內部驗證／consume 失敗後立即進入 own-cell fallback。
- Clean PREVENTED 使用 overflow 記錄成功後的 method-local 確認值。Root progress 與 drain target 使用原始 binding；finally 與 early local permit revoke 都要求 `permit.root == this`。
- 最新 production compile 通過，failure-gate class 15/15 通過。獨立 Reviewer 結果為 `PASS_WITH_RESIDUAL`，D AC8–12 無未解 P0–P3；動態交錯、executor 實體 shutdown 保證與 repo 外 aliases 仍不在目前 evidence 範圍。

## Risks

- Model tick 內部依既有契約捕捉部分錯誤並記錄後繼續；此 owner 只記 producer 實際輸出，不聲稱 model tick 全有或全無。
- Source provisional stage 可能在 archive append 前已持有 candidate；任何 staging、archive commit 或 source metadata commit 的中途失敗都須明確標記 `IN_DOUBT`，並在解除 root/model locks 前完成 sticky latch。Latch 後 history query 按 ADR 的固定安全 unavailable policy，不能只依賴 watermark filtering。
- Payload allocation、VM crash／process termination 無法由 in-memory latch 保證。
- Career 每筆 transition 需要複製 bounded retained source 與兩組 counters；成本隨設定的 retention 上限增加。JDK 17 `ReentrantReadWriteLock.readLock().lock()` 內部 partial-acquire OOM 仍是 gate residual；本次只處理應用程式 lease 配置與 lock 返回後的例外解鎖。
- Career storage 目前 `UNSUPPORTED`；此 Phase 不能供跨程序存讀。
- 既有 dirty/untracked worktree 限制完整 Phase-only Git baseline attribution。

## Rollback

Runtime rollback 須先停止應用並退役 live roots；不得 hot-remove failure latch、active pass 或 scheduler stop。回退 writer 不回滾已完成 tick／成交、不重播 producer、不重建已確認歷史。Career storage 保持 `UNSUPPORTED`，不涉及舊存檔格式。文件 rollback 只回退 D 狀態與本 Phase 進度引用，保留 A/B/C 結案記錄。

## Open Questions／Stop Conditions

- 目前無待產品決策的 open question；實作後 Phase Reviewer 尚待確認規格與 ADR 一致、AC 結果及 source crosswalk。必要 source route 若新發現 `UNKNOWN`，該驗收項保持 Pending。
- 若實作需要一般 public owner API、caller callback、reverse lock wait、改 source order、14-slot／sequence/high-water/retry/failure/coverage/query policy/lock contract，停止並重開 ADR。
- E3C 開啟 storage、restore、replacement、publish 或 generation rebind 時另行審查；不納入 D。

## Implementer Boundary

只可修改本 Phase 列出的 tick/no-op admission、trusted Career journal/archive writer、confirmed read filtering、mutation-gate lock cleanup、focused tests 與進度文件。不得修改 UI、Career persistence、其他 history owners、撮合／帳務、G-06／News 或 Legacy／Sandbox gameplay。
