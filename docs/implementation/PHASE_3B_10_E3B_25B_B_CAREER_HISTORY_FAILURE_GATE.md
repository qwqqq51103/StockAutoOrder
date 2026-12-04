# Phase：E3B.25B-B Career History Failure Gate

## 狀態

`DONE_WITH_RESIDUAL_RISK`。原 B implementation、AC1–AC9 review 與 E3B.25B-C follow-up evidence 保留；parent overall review 後發現的 AC3 internal identity-mismatch 缺口已由 E3B.25B-F 修正。Production compile 通過，failure-gate test 15/15；B AC2/3/4/8/9 獨立 targeted re-review `PASS_WITH_RESIDUAL`，無未解 P0–P3。此 Phase 本身不連 producer、archive 或 confirmed-prefix。

## Phase ID 與 Goal

- **Phase ID：**E3B.25B-B
- **Goal：**為 trusted Career root 建立 one-use failure authority、獨立 sticky history latch、root/model/account mutation admission、alias lease drain、capture eligibility 與 scheduler sticky stop/restart gate。
- **完成邊界：**只完成後續 producer 可使用的 failure gate；本 Phase 不新增 transition owner、archive、confirmed prefix 或 producer wiring。

## In Scope

- trusted fresh root claim 中，於 scheduler 啟動前建立並綁定 exact root/model/journal/CareerId/generation 的單向 reject cell。Root 私有持有只能設為 rejected 的 writer；model 與該 Career 的 `CareerAccountMutationGate` 只持有同一 cell 的唯讀引用。跨套件安裝以 private-constructor、one-use attach permit 完成；任一綁定失敗則 root claim 失敗清理，不暴露半綁定 root。
- 建立 private-constructor、one-use post-tick failure permit，綁 exact root/model/journal/CareerId/generation/thread/pass stamp；以 fixed-purpose `public final` model bridge 消耗。它不是一般 public owner/domain API，不回傳 owner、mutable alias 或 caller-controlled operation。
- 建立獨立 root-private emergency failure path：在既有 root/model lifecycle locks 仍持有、journal/provider/engine monitors 已退出後，由可信 root-private failure／cleanup route 透過預綁 writer 單向設定 reject cell；normal one-use permit 驗證／consume 失敗後立即進入 fallback，不再用目前／受損的 preparation/pass identity 再分類。
- Emergency path 設定 cell 後，以 fixed-purpose `public final` model bridge 和既有 exact root binding drain account aliases。Drain 前 fail fast 確認本 thread 無 gate read lease、無 OrderBook engine lock；write barrier 等待既有 readers 後立即釋放。`CareerAccountMutationGate` 的 retirement/checkpoint enum state 不承載 history failure。
- 封鎖 root research writes、model／OrderBook／account mutations、owner captures、E3A core probe、scheduler start/resume/speed recovery；保留安全 reads、明確 stop 與 root shutdown／retirement cleanup。
- 覆蓋 AccountGate read lease、exclusive capture 及所有 known lease holder；保留 committed-trade publication error 語義及 Legacy／Sandbox 行為。

## Out of Scope

- `SimulationOwnedPublicIntelligenceJournal.produce()` producer 接線。
- transition archive、confirmed prefix、capacity／sequence reservation、pass completion、history owner DTO 或 `IN_DOUBT` metadata。
- Career save/load、restore、publish、generation rebind、E3C、E4、UI。
- 一般 public failure/domain API、writer setter/holder getter、callback／Supplier／Predicate 注入、production failure trigger 或測試專用 production seam。允許為跨套件 transport 使用的專用 public read-only view 型別與 `isRejected()`，但它和 writer 均不得從一般入口取得或洩漏。
- 更動 OrderBook 撮合、帳務結算或既有 committed-trade publication contract。

## Architecture Decision Reference

- [E3B.25B ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b25b-career-root-public-intelligence-history-owner-architecture)，尤其 Decision 5–7、Preflight Admission 與 Clean Refusal Contract。
- [E3B.25B-A architecture Phase](PHASE_3B_10_E3B_25B_A_ARCHITECTURE_REOPEN.md)：`DONE_WITH_RESIDUAL_RISK`。
- [E3B.25B parent Phase](PHASE_3B_10_E3B_25B_CAREER_PUBLIC_INTELLIGENCE_HISTORY_OWNER.md)：B 開始時仍待子階段完成；後續 A–F 與 parent acceptance 已完成，現況以 parent Phase 最新狀態為準。
- Architect bridge／fallback 澄清：固定用途的 guarded `public final` bridge 是 E3B.25B-A 已採納 authority 的實作方式；預綁 reject cell 是獨立 emergency fallback，不可由普通 pass permit 取代。

## Dependencies

- E3B.25B-A architecture／文件契約已通過 Reviewer。
- Trusted Career root/model lifecycle admission 與 CareerAccountMutationGate 現況。
- root claim、scheduler 啟動、account gate alias lease、model mutation admission、capture eligibility、close/retirement 的 source crosswalk。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/user/CareerAccountMutationGate.java`：shared reject read-only reference、mutation/capture rejection、drain barrier 與 retirement/checkpoint 正交性。
- `StockMainAction/src/main/java/StockMainAction/model/user/UserAccount.java`：Career alias mutation／settlement 使用共同 gate。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：cell attach、normal failure consume bridge、emergency drain bridge、model/OrderBook admission、capture readiness 與 scheduler ownership。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：root-private writer／identities、history failure handler、research gate、scheduler start/resume/speed recovery/stop。
- 聚焦測試：CareerAccountMutationGate、UserAccount、GameSessionRuntime；不得加 production test hook。
- 新增 source-level public Java contracts：專用 read-only view／`isRejected()`、一次性 attach bridge、one-use normal failure bridge、fixed-purpose emergency drain bridge。每個 public symbol 均須在 diff 與 Reviewer 結果中單獨列明可見性原因、持有者、呼叫端約束、驗證條件及不暴露內容；view 引用不提供任何 getter/accessor，writer 不可由 view 取得。不得誤稱 package-private。

### Public symbol inventory

| Public symbol | 存取理由與持有者 | 呼叫限制／不暴露內容 |
|---|---|---|
| `CareerHistoryFailureView.isRejected()` | Career root private cell 以唯讀 view 綁到 model 與 account gate。 | view 只回 sticky bit；不提供 cell、writer、root 或 holder accessor。 |
| `GameSessionRuntime.CareerHistoryFailureAttachPermit`、`CareerHistoryFailurePermit` | root-to-model attach 與 post-tick one-use failure identity。 | constructors private；exact root/model/journal/CareerId/generation/thread/pass 綁定；attach/failure 方法只驗證並消耗各自 capability。 |
| `StockMarketModel.CareerHistoryFailureGateBindPermit` | model 在 exact lifecycle monitor 內建立，傳給 `CareerAccountMutationGate` 綁定唯讀 view。 | constructor private、one-use、exact model/gate/view/thread 檢查。 |
| `CareerAccountMutationGate.bindHistoryFailureViewFromModel(...)` | model 是唯一持 gate 的 production caller。 | 要求不可由一般呼叫端建構的 model permit；只能一次綁 view。 |
| `CareerAccountMutationGate.tryAcquireHistoryFailureDrainLease()`、`HistoryFailureDrainLease` | model drain bridge 需要非阻塞 write barrier，證明先前 alias mutation lease 已離開。 | 只有 exact trusted model 的 private gate 可達；必須先有 latched view；lease constructor private 且 close thread-bound。未找到一般 API 可取得 trusted gate。 |
| `StockMarketModel.attachCareerHistoryFailureViewFromRoot(...)`、`consumeCareerHistoryFailurePermitFromRoot(...)`、`drainCareerAccountAliasesAfterHistoryFailureFromRoot(...)` | 跨 package root/model 的固定用途 guarded bridge。 | `public final`；需 exact `CareerRootPermit` 與 attach／one-use pass identity；綁定 exact model，不接受 callback、自由 key、boolean 或 Throwable。 |
| `StockMarketModel.assertCareerHistoryFailureBoundaryFromRoot(...)` | root 在 pass preparation、failure handler 與 fallback 入口驗證原有鎖包絡。 | `public final`；只驗 exact root-owned model monitor 已由外層持有、且 engine/root tick lock 已離開；不取得或轉交 lock。 |

Root cell／writer、`CareerHistoryFailureBinding`、pass identity 與 fallback handler 均為 private；一般查詢、錯誤、logger、snapshot 或 permit response 不回傳它們。

## Production Source Crosswalk

| 範圍 | 已定位 source evidence | 本 Phase 必須完成／停止條件 |
|---|---|---|
| Root install／scheduler window | `GameSessionRuntime.java:2537-2619,2655-2676`；fresh journal 在 root/model claim 中設置，claim 後 scheduler 才啟動。 | 在 trusted claim 綁定 cell／writer/model/gate；partial bind 不能發布 root 或啟動 scheduler。 |
| Account alias leases | `UserAccount.java:58-65,155-170,183-208,220-273`；restore guard 在 lease 前；`AccountLedger` 未見 model callback/listener。 | 所有已定位 alias 在 read lease 內檢查同一 cell；若發現 lease 內 callback/wait 回 root/model，停止並回 Architect。 |
| Account gate semantics | `CareerAccountMutationGate.java:14-30,34-69`；retirement 目前只接受 `OPEN`，capture／retirement barrier 會拒絕本 thread read-lock upgrade。`UserAccount.endMutation()` 在 lease 釋放後執行，`activeMutations` 目前只阻止 gate bind/rebind。 | Reject cell 與 checkpoint/retirement enum 分開；mutation 在 read lock 前後檢查 bit。Root failure source route 須證明本 thread 沒有 gate read/write lease，不能在 fallback 用可能初始化 ThreadLocal 的 `getReadHoldCount()` 推定；drain 以 write `tryLock()` 成功證明，不讀 read-count 充當 drain proof。Barrier 排空 ledger mutation，但不表示 facade `endMutation()` 已返回；須確認該 counter 不支援遊戲寫入且不影響 shutdown/capture。 |
| Model mutation／order admission | `StockMarketModel.java:3740-4002`，包含 pending committed-publication path、`assertCareerOrderAdmissionAllowed()`、checkpoint/general mutation gate 與 `withCareerMutationAdmission()`。 | 所有新 mutation 先讀同一 cell；pending committed publication 不能繞過 history reject；保留既有 committed-trade exception。 |
| Tick／failure lock cut | `GameSessionRuntime.java:2922-2938`；model tick lease 在 `StockMarketModel.java:5059-5065` 結束後返回 root，之後才 producer。 | Failure handler 只可在 model tick lease 釋放、journal/provider/engine monitor 離開，但 root/model lifecycle locks 仍持有時進入；B 不接 producer。 |
| Research writes | `GameSessionRuntime.java:3122-3200` 經 `withCareerRootMutationAdmission()`；root read/write 共用 `withRootOwnedSession()`。 | 封鎖明確 research writes，不在共同 root read helper 全面拒絕安全 read。 |
| Market/day writes | `GameSessionRuntime.java:4385-4455`；`StockMarketModel.java:3409-3454`；OrderBook admission `StockMarketModel.java:3740+`。 | 開收市、跨日、玩家交易與所有 model mutation 均檢查 cell；新發現的 bypass 使 AC fail。 |
| Capture eligibility | Root wrappers `GameSessionRuntime.java:3273-3650`；model root readiness `StockMarketModel.java:9902-9930`；participant account readiness `:11203-11225`；E3A probe `:11311-11340`；Career snapshot unsupported `:9198-9219,9254-9260`。 | 所有 owner readiness/probe 檢查 history cell；一般 Career snapshot 仍維持 unsupported。 |
| Scheduler start/recovery | `GameSessionRuntime.java:2616-2619,4466-4483,4509-4542,5039-5075`；model scheduler `StockMarketModel.java:4975-5007`。 | Sticky stop 清除 resume intent；manual start、pause/speed recovery、generic exception catch 不得重啟或吞 history failure。 |
| Retirement | `CareerAccountMutationGate.java:34-53`；Architect 定位 root close route `StockMarketModel.java:8768`。 | History-only failure 且原 gate `OPEN` 時仍可沿 root shutdown permit 退役，不清 cell；若需要覆寫 `CHECKPOINT_PENDING`／`COMMIT_UNKNOWN` 才能退役，或該狀態可與 history failure 同時成立而無安全處理，停止並重開 ADR。 |

## Acceptance Criteria

1. **Identity／cell binding：**cell、root writer、model view 與 account gate view 只建立一次，綁 exact root/model/journal/CareerId/generation；三者確認為同一 cell。Root 只取得 write-once writer；model/gate 只有 read-only view。專用 view 型別及其 public `isRejected()` 是跨套件讀取需要的 Java public contract，但 constructor 私有、不得透過任何一般 API／permit response 取得 view，且不提供 holder/writer accessor；writer 不可由 view 取得。任何一般 API、exception、logger、callback、snapshot 或 permit response 均不洩漏 cell/writer；不可 clear、replace 或 rebind。
2. **Cross-package contracts：**normal post-tick failure 使用 private-constructor one-use pass permit 與 exact guarded `public final` model bridge；只接受 `TICK_STARTED` 的 exact active pass，tick 前不得消耗 permit。Emergency drain bridge 使用既有 exact root binding，不把長壽 `CareerRootPermit` 冒充 pass authority。跨套件唯讀 view 的 public method 僅回 rejection bit，不回 cell/holder/writer。錯綁、過期、重播或外部無效 permit 只拒絕，不可凍結另一個 Career。各 public symbol 必須限制呼叫端和 lifecycle/cell/pass 身份，且不接受 arbitrary callback、自由 key、boolean、Throwable 或 DTO。
3. **Emergency fallback：**root-private tick 前路徑只有在 transient reservation／未消耗 authority cleanup 結果未知時，才透過預綁 writer 設定 shared volatile reject bit；clean `PREVENTED` 由本次呼叫的 method-local outcome 確認，不能依 holder/stamp 推定。Tick started 後，健康 normal one-use permit 可依 exact active pass 驗證並 consume；若 validation／consume 失敗，trusted root-private caller 立即以自有 cell 進入 fallback，不再檢查受損 pass/stamp。fallback 的可信來源是 root-owned private call path 與已持有的 root/model lifecycle locks，不是 permit identity；錯誤／過期／重播／跨 root 的獨立 handler 呼叫只拒絕，不進 fallback。Fallback reject bit 寫入不分配、不依賴 normal failure permit。Reject bit 設定後 root 持 root/model lifecycle locks，以非阻塞 write `tryLock()` 反覆 drain；只有實際成功取得 write lock 才算 barrier 完成，隨即釋放 gate write lease，然後才 sticky-stop scheduler，最後釋放 root/model locks。不得設 timeout 或以「drain 未完成但標 frozen」正常返回。若 reader 不退出，root 持雙鎖繼續 fail closed、該場次失去 liveness；只有 VM/process 無法再執行 fallback 時不宣稱保證。
4. **Account drain：**mutation 在取得 read lock 前先檢查 reject bit，取得後再檢查一次；exclusive capture 也須在取得 write lock 前後檢查。已持 lease 的 readers 完成後 write `tryLock()` 才會成功；新 admission 不得越過 reject bit。本 thread 無 read/write lease 與無 OrderBook engine lock，必須由 failure call path／armed identity 靜態證明，不能靠低記憶體 fallback 中可能初始化 ThreadLocal 的 `getReadHoldCount()`。不得 read-to-write upgrade／engine-to-gate-writer。`tryLock()` 重試不承諾有限時間成功；遇 reader 不退出時持有 root/model locks 繼續 fail closed，不可 timeout 後正常釋鎖。
5. **Admission closure：**只有已綁定此 exact cell 的 trusted fresh Career，其 model/OrderBook/account mutations、root research writes、market/day writes、owner capture readiness、participant-account capture 與 E3A core probe 才讀同一 bit 並 fail closed。舊／未受信任 Career entry 未安裝此 cell 時維持原既有語義，不因 `isCareerSession()` 一概拒絕，也不得升格為 trusted；Legacy/Sandbox、V1/V2、Career research lookup/storage 與既有 committed-trade publication semantics 均保持原狀。
6. **Retirement／state compatibility：**history cell 與 gate 的 checkpoint/retirement state 正交且永不清除。History failure 且 gate 原為 `OPEN` 可完成既有 root-owned shutdown/retirement/cleanup；不得為此轉回 `OPEN` 或覆寫 `CHECKPOINT_PENDING`／`COMMIT_UNKNOWN`。若 source 不能證明並存狀態如何安全退役，Phase 保持 Pending。
7. **Scheduler：**對已綁定 cell 的 trusted fresh Career，history failure 發生後 scheduler sticky-stop、清除 resume intent；manual start、解除 pause、speed change failure recovery、一般 exception catch 及 model scheduler 不可重啟或吞掉此狀態。舊／未受信任 Career entry 維持原 scheduler 語義；明確 stop 與 retirement cleanup 保持可用。
8. **Tick boundary／compatibility：**normal permit 只在 root 已標記 exact pass `TICK_STARTED` 後可消耗；成功、no-op 及 cleanup 確認的 PREVENTED 均 revoke 未消耗 permit。Post-tick failure handler 僅在 model tick lease 已釋放、journal/provider/engine child monitor 已退出，root/model lifecycle locks 仍持有時呼叫。不得修改 tick、成交或交易記錄，不改 Legacy/Sandbox/V1/V2/research/storage/UI。
9. **Verification／scope：**完成指定 focused tests、production compile、AC 對照、source diff 與獨立 Reviewer；不得加入 producer/archive/prefix 或其他無關變更。Reflection 測試只證明被呼叫私有路徑，不能宣稱 public bridge 外部呼叫行為已覆蓋。

## Test Strategy／Expected Evidence

- `CareerAccountMutationGateTest`：單一既有 read lease 未釋放時 write `tryLock()` 不成功，lease close 後 drain 才能完成；reject bit 後 read lock 前後的新 admission 與 capture lease 均被拒；retirement 後 reject bit 仍為 true；history latch 不清除 checkpoint/retirement state。Failure call path 不得持有 gate lease，須由 source/armed identity crosswalk 證明，不用 `getReadHoldCount()` 作 fallback 驗證。
- `UserAccount` targeted tests：直接 mutate、multi-account settlement、reservation/release 在 reject 後拒絕；restore guard 仍在 read lease 之外。
- `GameSessionRuntime` targeted tests：以 test-only reflection 或既有 package-private surface 驅動 private preparation/pass handler，檢查 pre-tick refusal 的已確認 cleanup 保持 PREVENTED、cleanup unknown 走 preparation fallback、`TICK_STARTED` 前不得消耗 normal permit、tick started 後錯誤 consume 走 permit-independent latch、normal permit replay／錯綁／跨 root permit 不凍結其他 root，以及受信任新 Career 的 research/capture/start/resume/speed recovery 被拒、safe reads/retirement 可行；另證明舊／未受信任 Career 與 Legacy/Sandbox scheduler/admission 維持原行為。不得新增 production test seam。若既有測試能力無法證明某路徑，對應 AC 保持 Pending。
- Build：只跑 `mvn -q -DskipTests compile` 與上述 focused test classes；不跑 full suite、UI、failure injection stress 或全量 Maven 測試。
- Review：獨立 Reviewer 審 public bridge 契約、cell 不外洩／不重綁、source callgraph、read/write lock order、scheduler restart、retirement 及差異範圍。
- 僅執行 Phase 指定的 production compile 與三個 focused test classes；沒有執行 full Maven suite、UI、failure-injection stress 或整合 runtime。

## Runtime implementation 與驗收結果（2026-11-16）

| AC | 結果 | Evidence／限制 |
|---|---|---|
| 1 Identity／cell binding | `PASS_WITH_RESIDUAL` | private root cell、model/gate read-only view 綁定在 fresh trusted Career root claim；reflection focused test 涵蓋同 root latch 與跨 root permit 拒絕。 |
| 2 Cross-package contracts | `PASS_WITH_RESIDUAL` | 公開 bridge／permit 已列於上方 inventory；private constructors 與 exact identity guards 經 source review。沒有把 reflection 測試當作 public external caller 測試。 |
| 3 Emergency fallback | `PASS_WITH_RESIDUAL` | E3B.25B-F 保留健康 one-use bridge；identity mismatch／consume failure 返回 trusted dispatcher 後立即 latch own cell。Private completion progress 不依 damaged pass/stamp，drain 僅使用 final original binding。Compile 與 mismatch focused evidence 完成；獨立複審通過。 |
| 4 Account barrier | `PASS_WITH_RESIDUAL` | 原 gate tests evidence 保留；F mismatch test 檢查 root-drain completion flag。實際 read-lease 交錯與 drain OOM 仍未覆蓋；獨立複審通過。 |
| 5 Admission closure | `PASS_WITH_RESIDUAL` | source checks cover model/OrderBook/account admission、root research writes、market/day writes、owner readiness；runtime tests涵蓋交易、開市、research write 拒絕與安全 research read。 |
| 6 Retirement/state compatibility | `PASS_WITH_RESIDUAL` | gate tests 驗 checkpoint completion 不清除 history latch；runtime failure test 驗 close 可用。沒有執行併發 close/failure stress。 |
| 7 Scheduler | `PASS_WITH_RESIDUAL` | failure tests 驗 scheduler stop 後 manual start、tick 與 speed change 拒絕；未執行 scheduler race stress。 |
| 8 Tick boundary／compatibility | `PASS_WITH_RESIDUAL` | 原 PREVENTED、unknown cleanup、tick-started permit、wrong-root authority 與 E3A core-probe evidence 保留；F 加入 pass journal/stamp mismatch dispatcher evidence。鎖序以 source/entry assertion 為主；獨立複審通過。 |
| 9 Verification／scope | `PASS_WITH_RESIDUAL` | 原 19/19 focused tests 與 prior review 保留；F production compile 通過、failure-gate test 15/15，affected-AC re-review 無未解 P0–P3。Dirty/untracked 工作樹限制完整 Git baseline attribution。 |

驗證命令：`mvn -q -DskipTests compile`；`mvn -q '-Dtest=CareerAccountMutationGateTest,GameSessionRuntimeCareerHistoryFailureGateTest,GameSessionRuntimeCareerMutationAdmissionTest' test`。未執行全套測試，符合本 Phase 限定範圍。

獨立 Reviewer 初審發現兩項 P2：emergency fallback 鎖包絡與 E3A core-probe 測試覆蓋。前者已用 exact model monitor 入口 assertion 修正，後者已增加 latch 後 expectation／capture 拒絕 assertion；該次 review evidence 保留為歷史紀錄。E3B.25B-F 受 parent review 新發現影響，B AC3/4/8/9 仍等待最新 targeted re-review。

## E3B.25B-C 對 B pass scaffolding 的 follow-up（2026-11-16）

- Root 改用建構時配置、按 primitive stamp 重用的 preparation holder；failure permit 在 preflight 通過後、model tick 前核發，只有標記 `TICK_STARTED` 後才可使用。舊 `cleanupConfirmed` boolean 已移除。
- `PREVENTED` 只接受明確的 `NO_MUTATION_CONFIRMED` preflight evidence，或 reservation 清除後 archive size／sequence／high-water 與 baseline 完全相同且 permit 已撤銷；未回報 preflight 或結果不一致會以 exact preparation stamp 進 emergency fallback。
- Production compile 通過；`CareerPublicIntelligenceTransitionArchiveTest`、`GameSessionRuntimeCareerHistoryFailureGateTest`、`GameSessionRuntimeCareerPublicIntelligenceOwnerSnapshotTest` 共 11/11 通過。該 helper 尚無 production tick caller；測試不證明實際 scheduler／producer failure path。
- E3B.25B-C 獨立 Reviewer 已複審此 follow-up 與 snapshot integration，確認上述修正，無未解 P0/P1/P2；因此本次 affected-AC review closeout 完成。Producer 尚未接線，不能據此宣稱正式 tick failure path 已驗證。

## E3B.25B-F affected-AC follow-up（2026-11-16）

- 健康的一次性 failure 路徑保留既有 bridge 驗證／consume。pass/stamp 驗證或 consume 失敗時，`handleCareerHistoryFailure()` 只拒絕；trusted lexical dispatcher 立即進入 own-cell fallback，不再二次檢查 pass/stamp。
- Clean preflight overflow 只在 overflow 記錄成功後，透過 method-local primitive 標記；failure handler 不再依可能受損的 pass holder 判定 `PREVENTED`。
- finally 與 early revoke 都檢查私有 `permit.root == this`；root-private failure completion 使用 final original binding 與 root primitive progress。
- Production compile 通過；`GameSessionRuntimeCareerHistoryFailureGateTest` 15/15 通過。未執行較大測試套件。

### E3B.25B-F 獨立 affected-AC 複審（2026-11-16）

- 結果：`PASS_WITH_RESIDUAL`；B AC2/3/4/8/9 無未解 P0–P3。
- Reviewer 確認健康 one-use bridge consume 保留、invalid/replayed/cross-root permit 只拒絕，own-cell fallback 使用 root-private trust route、root progress 與 final original binding；foreign early revoke 不會撤銷另一 root permit。
- Reviewer 核對最新 Surefire XML 15/15，未重跑測試；outer `finally` 的 damaged-stamp revoke 保證由 source review確認。read-lease 交錯、OOM、動態鎖、executor 實體停止與完整 dirty-tree attribution 保留為 residual。

## Risks

- source 靜態盤點未發現 alias lease 內反向 callback，不代表動態無死鎖，也不涵蓋 repo 外持有者；完整 journal/provider reverse-route crosswalk 仍屬上位 Phase gate。
- 本機 Oracle JDK 17.0.12 的 `WriteLock.tryLock()` inspected source 一般路徑沒有顯式 AQS 等待節點配置；這不是所有 JVM、class loading 或極端故障的 no-allocation 保證，也不保證 reader 有限時間內退出。若 reader 不退出，root/model locks 會持續被佔用以維持 fail-closed，造成該場次失去 liveness。
- Account barrier 只證明 read-lease 內的 ledger mutation 已排空；`UserAccount.endMutation()` 在 lease close 後執行，`activeMutations` counter 可能短暫仍非零。
- 沒有接入 producer，故測試直接經 private reflection 驅動 failure gate；實際 public-intelligence producer 觸發結果與全系統 interleaving 留給後續 Phase。
- 累積 dirty/untracked 工作樹限制完整 Git baseline diff attribution；Reviewer 已按目前 source 和 call path 審查，未把既有大範圍變更歸因本 Phase。
- B 完成後仍無 producer、transition history/archive、E3C 存讀或 playable multi-day loop。

## Rollback

Runtime rollback 須停止應用後執行：移除本 Phase 的 reject cell、writer/permit bridges、account gate state 與 scheduler guard；不得重啟或解凍曾觸發 history failure 的 live root。B 尚未接 producer，測試場次可在關閉後重建；後續 D 接線後發現故障時，退役或 process exit 前仍須維持原 failure freeze。

## Open Questions／Stop Conditions

以下任一項成立時，Phase 保持 `PENDING`：

- root claim 無法原子綁同一 cell 到 exact model 與 account gate，或 partial bind 可能啟動 scheduler／外洩 root。
- 任一 account read-lease holder 在 lease 內回呼／等待 root/model，或 root handler 無法證明持 root/model locks 且已離開 journal/provider/engine monitor。
- Failure call path 無法從 source/armed identity 證明本 thread 無 gate read/write lease，或在 OrderBook engine lock 下才能取得 account write barrier。
- 不同的 root/model/account admission path 未全部讀取同一 reject cell；含 pending committed-publication bypass、capture probe、speed recovery 與 model scheduler。
- History failure 與 `CHECKPOINT_PENDING`／`COMMIT_UNKNOWN` 可併存且無保留兩者語義的 retirement 路徑。
- cell/writer 可外洩、clear、replace、重綁；normal permit 不為 one-use；emergency fallback 依賴 normal permit 或可被錯誤外部 authority 觸發。
- Drain 無法以非阻塞 write `tryLock()` 重試並於 root/model locks 釋放前成功；實作者打算加 timeout、未完成即釋鎖，或宣稱有限時間／所有 JVM/OOM 下必定成功。
- public bridge 變成一般 public owner/domain API、任意 callback 或不受限制的 mutation route。
- 發現必須改變 E3B.25B-A 的 authority、coverage、failure、admission 或 lock semantics；依 ADR trigger 重新開 Architect decision。

## Implementer Boundary

只可修改本 Phase 列出的 CareerAccountMutationGate、UserAccount mutation admission、StockMarketModel root/model/capture/scheduler gate、GameSessionRuntime claim／failure／scheduler path 與本 Phase 專用 tests/report。不得修改 `SimulationOwnedPublicIntelligenceJournal` producer、archive/prefix、research lookup、交易撮合、Career storage、UI 或其他 history owners。任何新增入口須先在 diff 列出並確認符合 guarded bridge contract。
