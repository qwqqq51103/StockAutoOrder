# Phase 3B.10E3A：Career 一致擷取邊界與嚴格儲存能力閘門

## 狀態

`DONE_WITH_RESIDUAL_RISK`（E3A.12 closeout review）。AC1–7 已由既有 evidence 支持，Independent Reviewer 未發現未解 P0/P1；記錄中的 P2 evidence limits 保留。Career persistence 仍維持 `UNSUPPORTED`／fail closed。

**Phase boundary:** E3A must inventory and close mutation admission for every currently active owner, prove the one-use capture permit and fixed engine/account lock seam, and prove `UNSUPPORTED` rejection before filesystem access. E3A.10 reconciles the NPC owner/mutation source subinventory; E3A.11 completes the disabled Event/News row and cross-owner AC5 source inventory map. This source reconciliation does not prove dynamic alias/concurrency behavior or complete Career continuation. E3A does not claim a full Career continuation frame or strict Windows durability. E3B supplies complete immutable owner DTOs/history and closes boundaries introduced by new or newly identified owners; it does not defer known E3A mutation paths. E3C proves the production durable backend and trusted restore/publish. Career save/load remains closed until E3C passes.

### E3A.1 帳務 mutation gate 進度

- **切片狀態：**已實作並經獨立審查；無未解 P0／P1。Career 初始化時，既有角色帳戶綁定同一私有 gate；混合／跨 gate settlement 在帳務異動前拒絕。freeze／unfreeze、restore、單筆與批次 settlement 經過 admission；底層 `AccountLedger` 與 `ledgerSequence` 排序未改。
- **checkpoint primitive（E3A.1 當時）：**已加入 exclusive lease、`CHECKPOINT_PENDING`、`COMMIT_UNKNOWN`；該切片當時已接入部分 root／tick／phase／research admission，尚未接到 OrderBook capture permit 及全部 actor owners，因此不代表完整 checkpoint admission。
- **Career fail-closed：**root persistence check 與 live snapshot capture 對 Career 拒絕。服務層 spy 測試證明 `save`、`read`、`loadAndPublish`、`listSaves()`、`deleteSave()` 在 repository I/O 前拒絕；正式 Controller 使用延遲檔案 repository，Career 組裝本身不建立存檔目錄。仍未完成完整 strict-storage capability preflight 與 durable backend proof。
- **定向驗證：**`mvn -q '-Dtest=CareerAccountMutationGateTest,StockMarketModelCareerLifecycleTest,GameSessionPersistenceCareerGateTest' test`，17 tests、0 failures/errors。
- **併發測試補強：**新增 shared mutation lease 阻擋 exclusive lease，以及相反輸入順序的並行 `settleTrades` batch 測試；`CareerAccountMutationGateTest` 9/9 通過。獨立複審關閉 shared/exclusive 測試的 false-positive 缺口。反序輸入測試只證明 API 層並行完成與帳戶 snapshot 守恆；`AccountLedger.settleTrades` 仍依 `ledgerSequence` 排序，故未證明 monitor lock-order 退化，保留此 P2 證據邊界。生產鎖定程式未改。
- **E3A 整體（此段為 2026-11-13 前狀態摘要）：**帳務 gate、已列 model-owned setters、tick／day／PlayerResearch root command、OrderBook mutation admission、Career service repository entry preflight 與 E3A.6 core capture seam 已有分片實作；Career NPC actor/runtime getter aliases 已增加拒絕入口。`GameSaveRepository` 現提供 side-effect-free `CareerStorageCapability` 宣告，預設 `UNSUPPORTED`，所有 persistence service 操作會先查 capability。原九個測試類別矩陣為 56/56；之後依複審修正，`GameSessionPersistenceCareerGateTest` 4/4、`StockMarketModelCareerAliasGuardTest` 3/3 另行通過。六種 persistence service 操作逐項確認例外來自 `GameSessionPersistenceService.assertCareerStorageCapability`，Legacy Kevin getter 斷言 Optional 有值。2026-11-13 補強後，targeted gate 共 4/4；repository spy 確認操作不進入 repository，預置 slot 的檔名集合與 bytes 在拒絕後不變。此證據不是 OS 層檔案系統 syscall trace。獨立複審 PASS，無未解 P0/P1/P2/P3。該日期完整 owner admission inventory 尚未完成；後續 source crosswalk 見 E3A.8–E3A.12。完整 checkpoint I/O 不屬 E3A。

### E3A.2 Model-owned actor/configuration admission

- **切片狀態：**已實作並由獨立 Terra Max Reviewer 審查通過；Career setter 先持有 `simulationLifecycleLock`，再取得 account gate shared lease。Legacy 場次保留原 setter 路徑。
- **已接線：**噪音交易／自適應／訊號品質設定、散戶策略、Elite bot configuration、Black Shark、Yongsheng、Lao Wang 與 Kevin 的 model-owned mode/profile setters。
- **定向驗證：**`mvn -q '-Dtest=StockMarketModelCareerMutationAdmissionTest' test`，2 tests、0 failures/errors；包含 pending 時拒絕且設定值不變，以及 BEGINNER 設定相容。
- **邊界（E3A.2 當時）：**此切片只封住上述 StockMarketModel setters；當時不包含 tick、Career phase/day commands、PlayerResearch root commands、OrderBook capture permit 或 actor/runtime mutable aliases。這些路徑另列後續切片；尚未閉合前不代表 checkpoint admission 完整。

### E3A.3 Tick、交易日與玩家研究 admission

- **切片狀態：**已實作並經獨立 Re-review PASS（2026-11-11），無未解 P0／P1；四個定向測試類別共 20 項通過。
- **已接線：**Career tick 在 model lifecycle lock 後持有 shared mutation lease 至 tick 完成；速度、開市、收盤及跨日命令在改動 scheduler／phase/day state 前取得相同 lease；`GameSessionRuntime` 的假設新增／修改／刪除、證據附加／移除命令透過 root → model → gate 順序執行。
- **排程器：**model-owned scheduler 只吞 checkpoint gate 專用 admission exception，保留後續週期；root-owned scheduler 沿用既有 lifecycle rejection handling。測試覆蓋直接 tick 拒絕、close／advance 拒絕及 tick/phase/research/speed/day 狀態不變，尚未做 scheduler concurrency stress。
- **定向驗證：**`mvn -q '-Dtest=CareerAccountMutationGateTest,StockMarketModelCareerMutationAdmissionTest,GameSessionRuntimePlayerResearchTest,GameSessionRuntimeCareerMutationAdmissionTest' test`，20 tests、0 failures/errors/skips。
- **Residual P2：**尚無 scheduler 在 checkpoint 暫拒 tick 後持續運作的並行測試。
- **邊界（E3A.3 當時）：**OrderBook capture permit／engine lock 接線、公開 actor/runtime mutable aliases、完整 active owner inventory、strict-storage preflight 尚未完成；不能宣稱完整 checkpoint admission 或開放 Career persistence。

### E3A.4 OrderBook mutation checkpoint admission

- **切片狀態：**已實作並經獨立 Reviewer 複審通過；無未解 P0／P1。
- **已接線：**model-owned Career order commands 在建立／重用 admission receipt 前，以 shared lease 做 point-in-time gate check；`OrderBook` 經 model receipt 呼叫的 mutation admission 在 `engineLock` 已持有時再次檢查。兩處 lease 都立即釋放，不會持 shared lease 等待 `engineLock`；model lifecycle lock 序列化 gate check 與未來 capture 轉 pending 的邊界。
- **定向驗證：**`StockMarketModelCareerMutationAdmissionTest` 確認 pending 時新送單／撤單拒絕，且 account snapshot、working order count、OrderBook sequence 與 admission receipt high-water 不變。搭配 E1/E2 order lifecycle regression，執行 `CareerAccountMutationGateTest`、`StockMarketModelCareerMutationAdmissionTest`、`StockMarketModelCareerLifecycleTest`、`StockMarketModelCareerCloseTest`，29 tests、0 failures/errors/skips。
- **邊界（E3A.4 當時）：**這只封住目前有 receipt 的 OrderBook mutation 路徑；當時沒有建立單次 `CareerCapturePermit`、engine-lock capture seam 或完整 actor owner admission。不得宣稱 E3A 完成或開放 Career persistence。
- **Residual P2：**scheduler pending 後續週期仍無 concurrency stress 證據；此項未由本 slice 改變。

### E3A.5 Career save inventory/deletion preflight

- **切片狀態：**已實作並通過定向驗證。
- **已接線：**Career service 的 `listSaves()` 與 `deleteSave()` 在呼叫 repository 前檢查 Career gate；production Controller 改用延遲建立的檔案 repository，Career session 組裝不會先建立存檔目錄。Career model 被關閉／退休但 runtime 仍 active 時仍拒絕存檔 I/O；runtime 關閉後可管理全域 save inventory。G-06/News 舊模式不受 Career gate 攔截。
- **定向驗證：**`mvn -q '-Dtest=GameSessionPersistenceCareerGateTest,GameSessionPersistenceServiceG06GateTest,StockMarketControllerCareerPersistenceGateTest' test`，6 tests、0 failures/errors/skips。Career repository spy 證明 save/read/load/list/delete 均未觸及 repository、retired Career model 仍拒絕 list/delete、runtime 關閉後可管理 slots；Controller persistence composition 測試確認存檔目錄未建立；G-06 regression 證明 list/delete 可在 active 及 closed model 下呼叫原 repository。
- **獨立複審：**PASS，無未解 P0／P1；確認 Controller helper 使用延遲 repository，Career persistence composition 測試涵蓋存檔目錄未建立。
- **邊界（E3A.5 當時）：**這封住 production Controller／`GameSessionPersistenceService` 路徑；當時未建立通用 strict-storage capability abstraction 或 Windows durability proof，也未建立單次 capture permit／完整 checkpoint I/O 邊界。

### E3A.6 Career capture permit 與 OrderBook/account mechanism probe

- **狀態：**已實作並經獨立 Reviewer PASS；機制 probe 的定向測試通過，Career persistence 維持 fail closed。exclusive lease 取得後組裝途中故障只由 `try-with-resources`／`finally` 靜態確認，沒有動態故障注入，保留 P2。
- **Goal：**依 root→model→model orderBook→OrderBook engine→account gate 的固定鎖序，建立一次性 capture permit 與私有、不可變的 OrderBook/account mechanism probe，供 E3B 的完整 continuation assembler 驗證可重用的核心 seam；probe 本身不是 checkpoint，也不是可供存檔的 frame。
- **In Scope：**`GameSessionRuntime` generation-bound root route；model/thread/book-bound single-use permit；OrderBook engine-lock capture seam；完整 participant account inventory（不得從 working orders 推導）；OrderBook snapshot、sequence 與各 participant `AccountSnapshot` 的 detached frame。
- **Out of Scope：**actor Goal/Belief/Memory/G-06/News/history DTO；Career schema/envelope、codec、repository I/O、restore/publish、strict Windows backend proof、開啟 Career persistence 與 UI。
- **Architecture Decision Reference：**本文件引用的 E3A ADR Phase closure boundary；完整鎖序與相容策略見 [E3A ADR](../architecture/adr-career-persistence-e3a.md)。
- **Dependencies：**E1/E2、E3A.1–E3A.5；Career root session、account gate、OrderBook engine lock 與已採納 E3A ADR。
- **Affected Modules／Contracts：**`GameSessionRuntime`、`StockMarketModel`、`OrderBook`、Career capture/account gate focused tests。Probe 僅供 persistence package 內部機制測試／銜接使用，不可暴露至 Controller、UI、存檔 payload 或一般 Career query，也不得宣稱完整 continuation。
- **Acceptance Criteria：**
  1. 呼叫端在請求 core probe 時先取得綁定 generation、完整 Career day snapshot（day／phase／phase epoch／trading ticks／freeze 狀態）與 simulation tick 的 expectation。只有仍 active 的 root 在執行 probe 時重新核對全部 expectation、model、root permit、authoritative publication、close 狀態、空 admission receipts 與 quiescent boundary 後可開始；過期 expectation 必須拒絕，不得改擷取較新的日／階段／步數。
  2. Permit 綁定 issuing thread、model、該 model 的 OrderBook 與 expected generation；只能消耗一次。錯 thread、錯 book、stale generation、retired/closed model、非 quiescent 或 permit reuse 均在回傳 frame 前拒絕。
  3. 實際鎖序為 root lifecycle→model lifecycle→model `orderBookLock`→`OrderBook.engineLock`→account exclusive gate→ledger monitor；不得先取得 account gate 等待 engine lock，同執行緒持有 account shared lease 時必須立即拒絕 read-to-write upgrade。任何失敗都釋放已取得的鎖；失敗或拒絕不得改變 orders、account、sequence 或 gate state。
  4. 在 engine lock 與 account exclusive lease 同時持有期間，固定 assembler 擷取 immutable OrderBook snapshot、order sequence 及完整 participant account snapshots；帳戶集合由 model participant inventory 建立，包含目前無掛單的 actor。不得回傳或保留 mutable model、OrderBook、Trader、UserAccount、ledger 或 lock alias。
  5. Core probe 不代表 checkpoint 或完整 continuation，也不得送入 V1/V2 assembler、codec、repository、UI 或 public Career query。所有 Career save/read/load/list/delete、restore 與 publish 路徑仍 fail closed；E3A owner inventory 未閉合前，不得存在 full continuation capture。
  6. 既有 V1/V2、G-06/News latch 與非 Career 行為不變。
- **Test Strategy：**只跑 capture permit/lock-order mechanism probe 的定向 JUnit：single-use/identity/thread/generation/day/phase/tick、engine-before-account gate、frame completeness/immutability、failure release 與 Career persistence fail-closed。不得跑完整 Maven suite 或 UI。
- **Expected Evidence：**source-located 鎖序；包含無掛單 actor 的完整帳戶清單及非空掛單拒絕狀態保全證據；過期 generation/day/phase/tick、frozen、close-in-progress／IN_DOUBT、非空 receipt、pending gate、closed root 的拒絕證據；拒絕後由另一執行緒確認 OrderBook lock 可取得、detached order/account state 與 gate 不變。錯 book/thread 等未授權前置拒絕不消耗 permit；一旦嘗試 account exclusive admission（含 pending 或 probe 中途例外）即消耗 permit，不得重用。既有 Career repository-I/O rejection 測試保持通過。
- **Risks：**鎖順序反轉造成死鎖、漏掉無掛單帳戶、核心 frame 外洩造成 NPC portfolio 洩漏，或被誤當成可保存 continuation。
- **Rollback：**移除 permit／core-frame seam 與本切片測試；保留 E3A.1–E3A.5；Career persistence 繼續 fail closed。
- **Open Questions：**無新增產品決策；E3A 必須先盤完並封住目前 active actor mutation aliases，否則不算完成。E3B 負責 complete owner DTO／history 與新增 owner 的 boundary。
- **Implementer Boundary：**只實作本節固定的核心 capture slice；不得產生存檔、開啟 capability、改 V1/V2 wire 或回傳 NPC private state 給 UI。

**實作證據（2026-11-11；獨立複審 PASS）：**`GameSessionRuntime.captureCareerCoreProbe` 僅限 `persistence.session` package，接受在 probe 請求時取樣的 generation／Career day snapshot／simulation tick expectation，並在執行時重新核對；model 只有在 lifecycle／`orderBookLock` 下且未 frozen、未 close／IN_DOUBT、無 publication failure、無 in-flight receipt 時才產生綁定 root/model/book/thread/generation/day/phase/tick 的一次性 `CareerCapturePermit`。`OrderBook.captureCareerCore` 依 engine lock→account exclusive gate 擷取固定 order/sequence frame 與完整參與者帳戶快照。這是局部機制 probe，不是 checkpoint 或完整 continuation；不接 V1/V2 assembler、codec、repository，Career 正式 save/read/load/list/delete、restore/publish 仍拒絕。

**定向測試（35 項）：**`mvn -q '-Dtest=GameSessionRuntimeCareerCaptureTest,CareerCapturePermitTest,CareerAccountMutationGateTest,GameSessionPersistenceCareerGateTest,GameSessionPersistenceServiceG06GateTest,StockMarketControllerCareerPersistenceGateTest,StockMarketModelCareerLifecycleTest' test`：35 tests、0 failures/errors/skips。涵蓋過期 generation/day/phase/tick、close/frozen/in-doubt/receipt/non-quiescent/pending 拒絕、stale root、empty inventory、非空掛單 detached state、pending permit 消耗與跨執行緒釋鎖。

**相鄰相容性 gate（12 項）：**`mvn -q '-Dtest=GameSessionPersistenceV2SaveGateTest,StockMarketModelNewsLifecycleTest' test`：12 tests、0 failures/errors/skips；另含上述 35 項中的 G-06 list/delete gate。Surefire 2.12.4 不支援單一方法篩選，方法篩選指令本身報 `StringIndexOutOfBoundsException`；改跑 News lifecycle 類別後通過。exclusive lease 取得後組裝途中例外目前僅由 `try-with-resources`／`finally` 靜態確認釋鎖，未做動態故障注入，列為 P2 證據限制。任何 probe 測試結果都不證明全 owner continuation、durable storage 或 Career 存讀可用。

## Goal

建立 Career 帳務／決策 mutation admission 與單次一致 capture permit，完成 owner／mutation inventory，並在 strict durability backend 尚未證明時於任何 filesystem touch 前拒絕。

## In Scope

- `UserAccount` shared mutation lease 與 Career account 綁定；批次 settlement 同 gate 並保留既有 `ledgerSequence` lock order。
- Root/model/orderbook/engine/account/ledger capture lock order 與私有、單次、thread/model/book 綁定的 `CareerCapturePermit`。
- `CHECKPOINT_PENDING` I/O 期間持續封鎖 tick、order、account、research、actor configuration mutation；結果未知時 latch `COMMIT_UNKNOWN`。
- Actor setter、profile setter、可變 runtime alias 與所有實際啟用決策 owner 的 mutation inventory／admission。
- Strict storage capability preflight；目前固定為 `UNSUPPORTED`，必須在任何目錄、暫存檔或 target 操作前拒絕。
- 持續保留 G-06／News persistence gate，以及 V1/V2 行為與 wire 相容性。

## Out of Scope

- Career envelope、exact continuation DTO、full-history owner／compression format。
- Career save slot 寫入、Career load／restore／publish 與 close checkpoint I/O。
- 宣稱或實作 strict crash-safe backend；`ATOMIC_MOVE`、`FileChannel.force` 或 Windows API 名稱不足以證明耐久性。
- 改變 V1/V2 wire、fingerprint、latch 或 fallback。
- 原生 UI implementation／acceptance。

## Architecture Decision Reference

- [ADR：Career E3A 一致擷取邊界與嚴格儲存閘門](../architecture/adr-career-persistence-e3a.md)
- [Career continuation owner／mutation inventory](../architecture/career-continuation-owner-inventory.md)
- Career lifecycle：[adr-career-day-lifecycle-e0.md](../architecture/adr-career-day-lifecycle-e0.md)
- D2.3 alias boundary：[adr-schema2-restore-alias-3b8d2_3.md](../architecture/adr-schema2-restore-alias-3b8d2_3.md)

## Dependencies

- E1、E2 已完成。
- 使用者已採納：encoded cap 128 MiB、decoded cap 256 MiB、最近 30 個交易日詳細保留、此前合資格報價／深度每 60 logical ticks 摘要、Windows 本機磁碟為首發支援範圍。
- E3A ADR 已採納；production storage capability 固定為 `UNSUPPORTED`。此 Phase 需證明其拒絕發生於任何 filesystem access 前；實際 Windows strict durability proof 屬 E3C gate。

## Affected Modules／Contracts

- `persistence/session/GameSessionRuntime.java`：root lifecycle 與 checkpoint admission。
- `model/StockMarketModel.java`：Career account binding、model lifecycle／orderBook lock、capture permit、actor setter admission、existing persistence gate。
- `model/core/OrderBook.java`、`model/core/Stock.java`：engine lock、固定 capture seam、交易與撤單路徑、Career market-state mutation guard。
- `model/user/UserAccount.java`、`model/account/AccountLedger.java`：shared mutation lease 與 batch settlement compatibility。
- persistence storage capability boundary；現有 `FileGameSaveRepository` V1 contract 不變。
- 實際 actor runtimes、`PlayerResearchNotebook`、public intelligence/activity owners；最終清單以 inventory 為準。

## Acceptance Criteria

1. 所有 Career `UserAccount` 在對外發布前綁定唯一 gate；public freeze/unfreeze、restore、settlement 皆經 shared lease。Batch settlement 必須同 gate，且原有 `ledgerSequence` 順序與語義不變；legacy 未綁定 account 行為不變。
2. Capture permit 為私有、單次、thread/model/book 綁定；只在 `OrderBook.engineLock` 已持有時取得 account exclusive gate，符合 ADR 鎖序，不接受任意 callback 或外洩 owner alias。
3. 進入 `CHECKPOINT_PENDING` 後，即使 gameplay locks 釋放執行 I/O，相關 tick、order、account、research 與 actor mutation 仍拒絕；只有成功且重新核對 generation/day/step 後可解除。可能已替換的未知結果 latch `COMMIT_UNKNOWN`，不得盲重送。
4. Strict capability 為 `UNSUPPORTED` 時，preflight 在建立目錄、暫存檔或觸碰 target 前拒絕；不留新檔、不改舊檔、不呼叫 V1 fallback。
5. 所有 active actor setters、profile setters、runtime aliases、Career／clock、OrderBook、account、RNG、history、G-06、research、event/news capability owner 均列入 inventory；有任一未封閉的 mutation path／DTO 時維持 unsupported，不宣稱一致 capture。
6. G-06／News latch 持續拒絕其既有受限 persistence operation；V1/V2 wire、fingerprint、repository 與一般 legacy account 行為不變。
7. 沒有 strict backend proof 前，Career save/load/restore/publish 入口持續關閉。

## Test Strategy

只執行本 phase 定向 JUnit：account shared/exclusive gate、batch `settleTrades` lock order／sequence、capture permit single-use／identity／lock order、`CHECKPOINT_PENDING` interleaving、storage `UNSUPPORTED` 無 filesystem touch、既有 latch。不得跑完整 Maven suite 或 UI。

## Expected Evidence

- 完成並 source-locate owner／mutation inventory。
- 可重現的 lock-order／account admission tests，並確認 settlement sequence 未變。
- filesystem spy 證明 unsupported preflight 前無 directory/temp/target 存取、原 slot bytes 不變。
- 既有 G-06／News gate 定向結果與 diff scope。
- Strict platform durability proof 仍未具備時明確標為 E3C blocker，不將 same-JVM test 當作 crash proof；E3A 的 `UNSUPPORTED` preflight 必須獨立證明無 filesystem touch。

## Risks

- Lock order 反轉可能造成死鎖；未納入的 actor alias 會破壞 capture boundary。
- `CHECKPOINT_PENDING` 未涵蓋所有決策 mutation，可能在 I/O 期間改變被保存狀態。
- 任何 filesystem touch 若先於 capability preflight，可能破壞前一有效 slot。
- 不完整 owner inventory 或 test snapshot 會造成表面可存但無法 exact continue。

## Rollback

回退本 phase 的 gate／permit／preflight 變更，不改既有 save bytes 與 V1/V2 行為。回退或狀態不明時 Career persistence 保持關閉，不解除 G-06／News latch。

## Open Questions / Pending Gates

- E3A.11 已把現有 cross-owner source/mutation rows 彙整到 owner inventory，包含 Career Event/News 固定 disabled policy；這只完成 source inventory，不構成 exact continuation DTO 或動態隔離證據。E3A.12 將 Institutional no-session profile API 接受為已採納資訊邊界的一部分，未知 repo 外 caller compatibility 與 runtime parity 留 P2；E3A.3 scheduler admission 持續性仍有 P2 concurrency-stress residual。此段在 closeout 當時記錄為 review 尚未完成；E3A.12 現已完成 review 並將 parent 標示 `DONE_WITH_RESIDUAL_RISK`。通用 capture 仍必須 fail closed。
- OrderBook mutation admission、單次 capture permit／engine-lock core seam 已接線；尚須保留 E3A.3 scheduler 暫拒持續性未有 concurrency stress 的 P2 證據邊界。
- `GameSessionPersistenceService` 的 Career save/read/load/list/delete 現在先檢查 side-effect-free repository capability，預設 `UNSUPPORTED`；定向測試逐項確認 capability preflight 後未進入 persistence method。repository spy 與 lazy repository fixture 證明拒絕後沒有 repository operation，且已存在的目錄項目和 slot bytes 不變；未執行 OS 層 syscall trace。這不證明 strict backend durability，該項仍屬 E3C。
- Windows 本機 strict durability proof 尚無；production storage capability 保持 `UNSUPPORTED`。
- G-06 exact DTO、stable Career/fact identity、全生涯 history owner 與容量 workload evidence 留到 E3B/E3C。
- 新增 lifecycle owner finding：Career root 曾可經保留的 model alias 直接呼叫 `retireSession()`／`close()`，使 ACTIVE Runtime 指向已退役模型，且 `close()` 會清除模型持有的 actor runtime/list state。此邊界由 [Career root shutdown ADR](../architecture/adr-career-root-owned-shutdown.md) 定案，並已在 [專用 E3A Phase](PHASE_3B_10_E3A_CAREER_ROOT_SHUTDOWN_OWNERSHIP.md) 實作；shutdown/gate/Legacy publish 定向測試 22/22 通過，Terra Max 獨立複審 PASS，無未解 P0/P1/P2。既有 RETIRED permit 仍僅供成交 route detach，Legacy publish 維持原有 `withSessionLifecycle()` 路徑。這只關閉 direct lifecycle owner gap；該切片當時 E3A parent 尚未收尾，現已由 E3A.12 標示 `DONE_WITH_RESIDUAL_RISK`，Career persistence 仍 fail closed。

## Implementer Boundary

- 僅修改帳務／決策 mutation admission、capture permit 與 storage preflight 邊界；不得啟用 Career persistence 或改存檔 wire。
- 每個尚未列入同一 admission boundary 的 owner 必須保持 fail closed，不得用預設模式推定未啟用。
- `UserAccount`／OrderBook／lock ordering 相關實作與獨立複審使用 `gpt-6.1-terra/max`；Reviewer 不得由實作者自我代替。

### Alias Sweep Progress (2026-11-11)

- `StockMarketModel.getStock()` exposed `Stock.setPrice/setVolume`, which could bypass Career OrderBook admission and let external callers change price outside a fill. The model-owned Stock now checks model lifecycle ownership, the OrderBook engine lock, and an eligible active receipt before either public setter mutates state. `getMarketAnalyzer()` also exposed `addPrice/addTransaction`; these now require model lifecycle ownership and the active transaction receipt used by committed-trade publication. Restore keeps its separate guard; legacy standalone Stock/Analyzer behavior is unchanged.
- Career `NamedAgentAdapter` objects now retain public identity metadata but reject `getDelegate/getAccount` after Career binding, closing the direct adapter-to-Trader/account escape. This guard is bound after OrderBook's initialization inventory check; legacy and Sandbox adapter behavior is unchanged.
- Public Career access to `getMainForce`, market-maker/noise/institutional/retail actor rosters, and the four named runtime getters now rejects; the legacy and Sandbox access paths remain unchanged. The Main Force decision/action/config/RNG entry points retain their receipt guards. `getOrderBook()` still exposes working-order Trader references and remains open for a separate safe-query boundary.
- Career access now throws from `getBlackSharkRuntimeForVerification`, `getYongshengRuntimeForVerification`, `getLaoWangRuntime`, and `getKevinGoalCoordinator`; their mutable runtime objects remain available to legacy/Sandbox snapshot paths. Main-source call sites are limited to snapshot capture/restore, whose Career routes remain fail closed; future Career continuation must use a dedicated owner DTO path rather than these public getters.
- A broader read-boundary sweep found raw Career information paths still open: `getOrderBook()` orders can lead to Trader/account references; `getTraderSnapshots()` includes NPC balances/holdings; transaction history and listeners expose live `Transaction` objects; `currentModel()`, `withCurrentSession(Function)`, and session publication listeners expose live models. These consumers must move to separate immutable public-market and player-private projections before the corresponding Career raw aliases are closed. `OrderBookSnapshot` is not an acceptable public projection because it retains per-order identifiers, sequence, volume, and trader type.
- The same sweep found `ModelListener` events and global MarketLogger carry Main Force private account/cost state; exact Lao Wang continuation, all-RNG snapshots, and retail-average account getters must remain in restricted continuation/diagnostic paths. `getUserInvestor()` also exposes mutable player strategy fields outside the typed command gateway. Player-private counterparty labels in research must follow the accepted Phase 3B contract and cannot imply global tape attribution.
- Targeted verification on 2026-11-11: the original nine-class regression matrix (`StockMarketModelCareerAliasGuardTest`, `GameSessionPersistenceCareerGateTest`, `CareerAccountMutationGateTest`, `GameSessionRuntimeCareerCaptureTest`, `CareerCapturePermitTest`, `StockMarketModelCareerCloseTest`, `StockMarketModelCareerLifecycleTest`, `StockMarketModelCareerEventPolicyTest`, and `GameSessionRuntimePlayerResearchTest`) passed 56/56. After review-driven assertions, `GameSessionPersistenceCareerGateTest` passed 4/4 and `StockMarketModelCareerAliasGuardTest` passed 3/3. The alias test covers nine rejected Career actor/runtime getters plus News Sandbox and Legacy access; for each of six service operations, the persistence test verifies rejection originates at `GameSessionPersistenceService.assertCareerStorageCapability`. Save/read/load/list/delete persistence methods are not reached, and the lazy save directory is not created. This does not prove absence of all filesystem probes or unchanged target bytes. Independent re-review passed with no unresolved P0/P1/P2/P3. These results do not close raw market/history/session aliases: `getOrderBook()`, the player-owned actor/account alias, other owners, full inventory, and Career continuation remain open.

### E3A.5 Filesystem State Follow-up (2026-11-13)

- `mvn -q -Dtest=GameSessionPersistenceCareerGateTest test`: **4/4 PASS**.
- The lazy file repository test now starts with an existing Career save directory and slot, invokes Career save/read/load/list/delete while capability is `UNSUPPORTED`, then confirms the directory entry set and existing slot bytes are unchanged. The repository spy separately verifies the service operations stop at capability preflight without invoking repository persistence methods.
- This is not an OS-level filesystem syscall trace and does not prove strict storage durability. Career persistence remains fail closed; E3A owner inventory and E3B/E3C remain incomplete.

### Career indicator update admission follow-up (2026-11-13)

- The bounded `StockMarketModel` public mutation API sweep found that public `notifyListenersOfUpdates()` mutates `TechnicalIndicatorsCalculator` history and the cached `lastMacdHist` / `lastK` values, while its only production caller is the simulation tick. Career now requires the current thread's in-flight `TICK` receipt, matching phase epoch/day, and model lifecycle lock before this method can update indicator state. Calls outside an admitted Career tick fail before indicator mutation; Legacy/Sandbox and the normal tick callback sequence are unchanged.
- The guard uses the model's constructor-fixed Career information route, so changing mutable `sessionOrigin` cannot reopen the direct indicator-write path. No test was run for this reflection boundary.
- Production source compilation passed. No tests were added or run; direct Career rejection and indicator-state immutability are therefore source-only in this follow-up. This closes one identified E3A admission path but does not complete the full owner inventory or strict-storage proof; Career persistence remains unsupported.
- The follow-up lifecycle review found `openCareerMarket()` was another public Career phase mutation without root ownership: it was callable on the root-owned model, while `GameSessionRuntime` had no open command. Root-owned open now requires the short-lived runtime lifecycle bridge plus the Career root permit and expected generation/day; the model-level convenience command remains available only before root ownership. This implements the already-adopted E0 `PRE_MARKET → OPEN` transition and closes this specific mutation route; it does not close the remaining owner inventory.

### E3A AC5 RNG owner source inventory (2026-11-14)

- **Bounded source inventory complete for RNG:** Career uses the registered stateful master plus model-owned actor stream families documented in the [owner inventory](../architecture/career-continuation-owner-inventory.md#career-rng-source-inventory-2026-11-14-e3a-ac5-partial). Career TICK consumes the master for Retail opportunity selection and actor streams for NPC decisions under the lifecycle lock/shared mutation lease. Elite topology changes are rejected for Career; `rng.event.scenario` is Legacy-only.
- **Career access boundary:** seed, RNG snapshot capture, and stream-ID queries reject Career access; RNG restore is permitted only for an unpublished `RESTORING` candidate before `sessionDetached` is set.
- **Gate status (at this partial inventory entry):** this closes only the bounded RNG subitem; at this point the other source rows were not yet reconciled. E3A.8–E3A.11 later add the transaction, intelligence/activity, NPC and Event/News owner families; current AC5 disposition and residuals are recorded in [E3A.12](PHASE_3B_10_E3A_12_PARENT_GATE_ACCEPTANCE_CLOSEOUT.md). Exact Career stream DTO/revision/state remains E3B work. No code changed and no tests ran for this source-inventory update; the existing Career fail-closed capability is unchanged. See [Gap 2.97](../architecture/gaps.md#297-career-rng-owner-source-inventory-2026-11-14-e3a-ac5-partial).

### E3A.8 Career committed-trade source admission (2026-11-14)

- **Slice status:** `DONE_WITH_RESIDUAL_RISK`; independent Review and re-review passed with no unresolved P0/P1. The first review found a P1 in non-Career one-argument virtual dispatch; it was fixed and the affected Legacy/Sandbox/override path was re-tested. The new [Career trade-publication ADR](../architecture/adr-career-committed-trade-publication-authority-e3a.md) adds a source-bound scope while preserving the E0/E3A.7 `OrderBook.recordTransactionActive()` → `StockMarketModel.addTransaction()` route.
- **Closed path:** Career OrderBook receives a private-constructor, exact-model/exact-book authority. Every committed fill opens a thread/model/book/Transaction-identity/tick-bound single-use scope, calls the existing two-argument model method, then closes the scope in `finally`. Both public Career `addTransaction` overloads reject before authoritative state changes without the required scope; lifecycle receipt/checkpoint checks remain in place. Existing OrderBook constructor descriptors remain present, with Career missing-capability rejection before executor creation.
- **Focused evidence:** the initial five-class targeted run passed **39/39** and `mvn -q -DskipTests compile` passed. After rework, `StockMarketModelCareerListenerBoundaryTest` passed **3/3**, including real OrderBook fill dispatch to a subclass override of the single-argument method; `StockMarketModelCareerPlayerTradeNotificationTest` passed **10/10**, including a per-fill partial/FOK `simulationTick` assertion. The full five-class set was not rerun after these narrow changes.
- **Review evidence:** Independent Reviewer found and the re-review closed the non-Career overload-dispatch P1. No unresolved P0/P1. Non-Career RESTORING runtime and constructor binary linkage remain source-inspected, not specifically runtime/binary tested.
- **Boundary (at E3A.8 completion):** this closes only the Career transaction-source mutation entry. The later E3A.9–E3A.11 slices add the remaining source-map families; current AC5 acceptance remains pending the disposition recorded in [E3A.12](PHASE_3B_10_E3A_12_PARENT_GATE_ACCEPTANCE_CLOSEOUT.md). Career exact history DTO/revision and full historical retention remain E3B; Career persistence remains fail closed. See [E3A.8 Phase](PHASE_3B_10_E3A_8_CAREER_COMMITTED_TRADE_SOURCE_ADMISSION.md) and [Gap 2.98](../architecture/gaps.md#298-career-committed-trade-source-admission-2026-11-14).

### E3A.9 Career market intelligence/activity owner inventory (2026-11-14)

- **Slice status:** `DONE_WITH_RESIDUAL_RISK`; independent review and re-review passed with no unresolved P0/P1. The initial P2 prepare/commit timing wording was corrected. No runtime code, tests, or build were changed/run for this documentation slice.
- **Owner/callsite result:** `GameSessionRuntime` privately owns the active `SimulationOwnedPublicIntelligenceJournal`; the sole production writer call is after a root-owned model tick returns. Its private `PublicMarketFactProvider` owns a bounded depth predecessor/per-tick frame cache. Root journal replacement is restricted to `publishAtBoundary()`, whose current-model persistence/quiescence and detached-session gates still deny the active Career route.
- **Activity journal result:** `OrderBook` privately owns `PublicMarketActivityJournal`; under `engineLock`, prepare stages each candidate before its reservation/removal/settlement action and commit occurs only after the corresponding acceptance, cancellation, or settlement succeeds. Callers are limit acceptance/cancel, `processOrders()`/`marketBuy()`/`marketSell()` regular fills, and FOK batch fills. The model's Career raw OrderBook getter rejects. The G-06 consumer reads the detached activity frame in its admitted TICK path; restore initialization goes through the detached RESTORING seam and does not constitute Career continuation.
- **Evidence/boundary (at E3A.9 completion):** source and caller scans found no reachable active Career write alias/bypass for this bounded owner family. The owner inventory records mutation points, lock/restore guards, bounded retention/drop/completeness state, and consumers. No runtime/concurrency parity was dynamically proved. E3A.10–E3A.11 later complete the remaining owner-family source maps; current AC5 acceptance and residuals are recorded in [E3A.12](PHASE_3B_10_E3A_12_PARENT_GATE_ACCEPTANCE_CLOSEOUT.md). Exact Career DTO/revision, full history, cross-owner restore, and Career persistence remain open. See [E3A.9 Phase](PHASE_3B_10_E3A_9_CAREER_MARKET_INTELLIGENCE_ACTIVITY_OWNER_INVENTORY.md), [owner inventory](../architecture/career-continuation-owner-inventory.md#career-market-intelligenceactivity-owner-source-inventory-2026-11-14-e3a9), and [Gap 2.99](../architecture/gaps.md#299-career-market-intelligenceactivity-owner-source-inventory-2026-11-14-e3a9).

### E3A.10 Career NPC owner/mutation source reconciliation (2026-11-14)

- **Slice status:** `DONE_WITH_RESIDUAL_RISK`; independent Reviewer re-review passed with no unresolved P0–P3. No runtime code, tests, or build were changed/run.
- **Owner/callsite result:** Main Force, MarketBehavior, NoiseTraderAI, RetailInvestorAI/BotStrategy, InstitutionalTraderAI, Black Shark/Yongsheng, and Kevin/Lao Wang decisions, per-tick after-settlement callbacks, per-fill publications, setter-specific Career configuration/decision admission, raw owner aliases, and detached restore routes are cross-mapped in the [owner inventory](../architecture/career-continuation-owner-inventory.md#career-npc-ownermutation-reconciliation-2026-11-14-e3a10). Main Force interval/phase/limit setters use the TICK decision admission, not a root-owned configuration command. The `StockMarketModel.java:3924–3995` progress callbacks follow a successful `OrderBook.processOrders()` inside the current TICK; they are distinct from the per-fill publication at `StockMarketModel.java:5480–5492`.
- **Alias/callback result:** no currently reachable Career NPC mutation bypass was found. Some actor-level getters lack local guards but have no model/root Career owner-return route. Retail/BotStrategy has no asynchronous callback owner; Elite provider futures are not active on Career because Career rejects positive Elite activation before topology mutation.
- **Boundary (at E3A.10 completion):** this closes only the NPC source-inventory subitem. Institutional profile API acceptance and overall AC5 were still open at this point; E3A.11 later completes the Event/News source row. Current AC5 disposition is recorded in [E3A.12](PHASE_3B_10_E3A_12_PARENT_GATE_ACCEPTANCE_CLOSEOUT.md). Exact actor/strategy continuation DTOs remain E3B; E3A.7 Gate A/B remain separate. Career persistence stays fail closed. See [E3A.10 Phase](PHASE_3B_10_E3A_10_CAREER_NPC_OWNER_RECONCILIATION.md) and [Gap 2.100](../architecture/gaps.md#2100-career-npc-owner-mutation-source-reconciliation-2026-11-14).

### E3A.11 Career disabled Event/News owner and AC5 source inventory reconciliation (2026-11-14)

- **Slice status:** `DONE_WITH_RESIDUAL_RISK`; independent Reviewer PASS with no P0–P3. Source/docs only; no runtime code, tests, or build changed/run.
- **Owner/callsite result:** `createCareerSession()` fixes `CAREER_EVENT_ISOLATION`; `ScenarioEventEngine` is constructed only for `LEGACY`; `ProductionNewsRuntime` is initialized only for fresh `SANDBOX_EVENT_NEWS`. Career typed News commands are rejected by the model, player News query has no production owner and returns an empty projection, actor observations are Sandbox-gated, and Career event effects/settings are neutral or rejected. An empty query projection is not a continuation DTO.
- **Inventory result:** the owner inventory now records the explicit disabled Event/News owner state, its mutation/query/restore boundary, and the requirement that E3B serialize a versioned disabled-policy value. The cross-owner rows distinguish completed source maps from pending exact DTO/history, profile API acceptance, scheduler stress, and Windows durability.
- **Review evidence:** independent Reviewer cross-checked the specified production source and four documentation files; confirmed the policy/owner/callsite claims, restore/persistence caveat, AC5 matrix, and fail-closed boundary. No P0–P3 findings. Existing uncommitted Java changes were reviewed as current source evidence and not attributed to this documentation slice.
- **Boundary (at E3A.11 completion):** this closes the Event/News source-inventory row and reconciles the AC5 owner map only. At that time E3A remained `IN_PROGRESS` and the Institutional profile API child was `PENDING_ACCEPTANCE`; E3A.12 later dispositioned the API's unknown external compatibility as P2, pending parent review. E3A.3 retains the scheduler concurrency-stress P2 residual; E3B/E3C and E3A.7 Gate A/B remain open, and Career persistence remains fail closed. See [E3A.11 Phase](PHASE_3B_10_E3A_11_CAREER_NON_NPC_OWNER_AC5_RECONCILIATION.md), [E3A.12 closeout](PHASE_3B_10_E3A_12_PARENT_GATE_ACCEPTANCE_CLOSEOUT.md), and [Gap 2.101](../architecture/gaps.md#2101-career-disabled-eventnews-owner-reconciliation-2026-11-14-e3a11).
