# ADR：Career E3A 一致擷取邊界與嚴格儲存閘門

## 狀態

已採納，適用於 Phase 3B.10E3A。此決策不開啟 Career capture、save、load、restore 或 publish。

## Context

使用者已採納 Career 存檔上限 128 MiB、解碼上限 256 MiB、最近 30 個交易日保留詳細歷史、此前合資格報價／深度每 60 logical ticks 摘要，以及 Windows 本機磁碟作為首發支援範圍。每個實際 volume 仍須通過 strict durability capability；目前沒有符合證據的 production backend。

Career E3 需要同時保存 OrderBook、帳務、研究、公開事實與所有實際啟用的決策狀態。既有 root lifecycle lock 不能獨自封住直接呼叫 `UserAccount` 的帳務修改，也不能把所有 owner 保證在同一擷取切面。

## Current State Evidence

- `UserAccount` 將 `AccountLedger` 保存在 private final 欄位；production 沒有 ledger getter。公開 freeze／unfreeze、restore 與靜態 settlement 可在 root lifecycle lock 外呼叫。
- `AccountLedger.settleTrades` 依 `ledgerSequence` 遞增順序鎖定多本 ledger。
- `OrderBook.engineLock` 與 `StockMarketModel.orderBookLock` 是不同鎖。下單、撮合及撤單持有 `engineLock` 時會呼叫帳務 mutation。
- 數個 actor mode/profile setter 未一致取得 model lifecycle lock；公開 runtime alias 仍可變更決策狀態。
- 現有 V1 repository 在檔案替換後才回報 directory sync，且有 best-effort replacement fallback；不能作 Career strict backend。
- Career 事件隔離場次的 event engine 為 null，不能直接重用整個 V1/V2 snapshot assembler。

## Constraints

- 保留 V1/V2 wire、fingerprint、既有 publish 路徑與 G-06／News persistence latch。
- 不建立第二本帳，不重播帳務、不使用可變 model／ledger alias。
- 不提供任意 callback 或可偽造、重用的 capture／storage capability。
- 未證明 strict durability 時，Career 必須在任何檔案系統操作前 fail closed。

## Decision

### 帳務 mutation 與擷取鎖序

1. 每個 Career session 使用一個不可替換的 account mutation gate。所有 Career `UserAccount` 必須在 model 對外發布前綁定同一 gate。未知 subclass、未綁定 account、跨 Career root 或 Career／legacy 混合 settlement 在任何帳務修改前拒絕。
2. `UserAccount` façade 的 freeze／unfreeze、兩個 `restoreState`、`settleTrade` 與 `settleTrades` 先取得 shared lease 再進入 ledger。`settleTrades` 驗證整批帳戶屬於同一 gate，只取得一次 lease，並保留原 `ledgerSequence` monitor 順序。未綁定 legacy account 保留既有行為。
3. `AccountLedger` 直接方法只作用於 standalone ledger；目前 `UserAccount` 不外洩 ledger alias。新增 alias 或 façade mutation 時，須重開此 ADR。
4. 固定鎖序：

   `root lifecycle → model lifecycle → model orderBookLock → OrderBook.engineLock → Career account exclusive gate → ledger monitor`

   不得先取得 account exclusive gate 再等待 `engineLock`；持有 account shared lease 時不得回呼 root／model。
5. `StockMarketModel` 只可在 root 授權、expected generation／day／phase／tick／simulation step 與 model locks 核對後，建立私有、單次、thread/model/book 綁定的 `CareerCapturePermit`。擷取前須確認 session 未 frozen、close 未進行或 IN_DOUBT、authoritative publication 無失敗且 admission receipt 已排空。固定 OrderBook capture seam 先取得 `engineLock`，驗證 permit 後取得 account exclusive lease，直到該 capture slice 的 immutable snapshot 完成；同執行緒持有 shared mutation lease 時必須拒絕升級，避免 read-to-write deadlock。不得接受任意 `Supplier`、外洩 lock 或 owner alias。
6. Account gate 不能封住 actor 狀態；E3A Done 前，owner inventory 中所有目前 active 的 actor mode setter、profile setter、公開 runtime alias 與其他決策 owner mutation 都須納入同一 capture/checkpoint admission boundary。任何已知 active owner 尚未封閉，或 inventory 尚未完成時，E3A 不得宣告完成且不得進行 full Career continuation capture。明確例外：E3A.6 可執行僅供測試／機制驗證的局部 OrderBook/account core probe；此 probe 不是 checkpoint、不是 full continuation、不得供 save/load/restore/publish 或 Career query 使用，也不構成 E3A Done 證據。E3B 負責完整 owner DTO／歷史，並只關閉 E3B 新增或新辨識出的 owner boundary；不得把 E3A 已知的 active mutation path 延後。
7. Checkpoint 進入 `CHECKPOINT_PENDING` 後，即使 gameplay locks 為了 I/O 釋放，tick、委託、帳戶、研究和 actor configuration mutation 仍拒絕。成功後在 root/model lock 重核 generation、day、step 才解除。明確尚未替換的失敗可凍結並重試同一 checkpoint；可能已替換的未知結果 latch `COMMIT_UNKNOWN`，禁止盲目重送。

### Strict storage capability

- Production capability 目前固定為 `UNSUPPORTED`。拒絕必須早於建立目錄、暫存檔或讀寫目標檔；不產生 write token，不呼叫 V1 repository，也不使用 fallback。
- 未來 capability 必須綁定已驗證 backend revision、實際 volume／directory／slot，處理 reparse point、跨 volume 與 preflight 至 commit 間的身份變動；不可由外部旗標注入「已支援」。
- 儲存結果須區分明確未寫入／未替換、已確認 durable commit、可能已替換的未知結果。任何無法證明未替換的失敗屬未知結果。
- `ATOMIC_MOVE`、`FileChannel.force(true)`、Windows API 名稱或 same-JVM 測試，單獨都不能證明此專案的斷電後檔案與目錄耐久性。[Java Files](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/nio/file/Files.html)、[FileChannel](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/nio/channels/FileChannel.html)、[Windows ReplaceFileW](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-replacefilew)、[Windows MoveFileExW](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-movefileexw)

### Phase closure boundary

- **E3A** closes mutation admission for every currently active owner found by its complete inventory, the one-use capture permit and the fixed `OrderBook.engineLock → account exclusive gate` seam. E3A.6's internal `CareerCoreCaptureFrame` is only a local OrderBook/account mechanism probe; it may contain the fixed OrderBook snapshot, sequence and complete participant-account snapshot inventory, but it is not a checkpoint or complete Career continuation. It must never feed a storage payload or Career query. Full continuation capture remains unavailable while the E3A owner inventory is open. The storage capability remains `UNSUPPORTED` and must reject before filesystem access. E3A evidence does not enable Career persistence.
- **E3B** supplies stable Career/fact/research identity, exact immutable DTOs and full-history owners, and closes mutation boundaries introduced by those new or newly identified owners. It must establish all-owner admission and perform a newly protected full continuation capture; it may reuse validated low-level conversion logic, but must never forward or treat an E3A mechanism-probe result as persistence input. It proves that all required owner frames form one consistent continuation capture before any Career save capability can be considered. E3B does not defer any known active mutation path required to close E3A.
- **E3C** supplies the production Windows strict-durability proof, trusted restore/publish and durable close checkpoints. Career capture/save/load/restore/publish remain unavailable until E3C's backend and continuation acceptance evidence both pass.
- Therefore, actual strict-backend proof is an E3C completion gate, not an E3A completion gate. `UNSUPPORTED` no-I/O behavior is still mandatory in E3A, and no phase may treat same-JVM tests or API names as crash-durability proof.

### Owner inventory 與重用邊界

E3A owner／mutation inventory 見 [`career-continuation-owner-inventory.md`](career-continuation-owner-inventory.md)。凡沒有明確 owner、revision、mutation boundary、restore authority 和跨域驗證的決策狀態，均維持 unsupported。可逐項重用 D2.3 的純 DTO converter、帳戶／委託／RNG validator 與 restore mutation guard 原則；不可重用其整體 envelope、公開 publish authority 或整個 V1/V2 assembler。

## Alternatives

- 只取得 root/model lock：無法阻止直接帳務 mutation，也不能封住未受 model lifecycle lock 保護的 actor alias。
- 先鎖帳戶、再讀 OrderBook：會反轉 `engineLock → account mutation` 鎖序，可能死鎖。
- 修改所有 `AccountLedger` 方法：擴大 legacy 影響面；private ledger 所有權允許先在 `UserAccount` façade 建 gate。
- 直接重用 V1 repository：事後 directory-sync 回報與 best-effort fallback 違反 write 前 preflight。

## Trade-offs

此 gate 保留舊 V1/V2 行為，也可擋 Career 外部帳務寫入；代價是需要嚴格綁定全部 Career account、actor mutation 與 capture permit。strict backend 尚無證據，因此即使 E3A/E3B 完成，Windows 本機磁碟仍不能寫入 Career save，直到 E3C 通過。

## Migration

E3A 建立 owner inventory、account gate、capture permit／鎖序與 unsupported storage preflight。E3B 才建立 Career 專屬 envelope、exact DTO 與全生涯歷史 owner。E3C 才加入 trusted Career publish 及 durable close checkpoint。每階段均維持舊 V1/V2 路徑與現有 latch。

## Compatibility

Legacy account 未綁定時維持既有 mutation 行為；Career account 必須全數同綁 session gate。Career／legacy 混合結算拒絕。V1/V2 bytes、fingerprint、repository fallback 和 public publish contract 不變，Career persistence capability 繼續關閉。

## Rollback

回退 E3A 時維持或重新關閉 Career persistence capability；不覆寫／降版既有 slot，不解除 G-06／News latch，不修改 V1/V2 save semantics。

## Reopen Trigger

新增 ledger alias／帳務 mutation、actor mode 或可變 runtime alias、Career News／event、跨程序 writer、volume／filesystem／backend，或新的 durability proof 時，重開相應決策。E3A owner admission、capture seam 或 `UNSUPPORTED` no-I/O preflight 未閉合前，不得宣告 E3A Done；E3C strict backend proof 與完整 continuation acceptance 未閉合前，不得開啟 Career 存讀。

## Addendum：E3B.30A 收盤 authority 的 shared-lease 同執行緒重入例外（2026-11-17）

### Status

`ADOPTED` 作為 E3B.30 的窄幅前置決策；此 addendum 與 Phase source crosswalk、runtime post-implementation review 均由獨立 Reviewer 簽核 `PASS_WITH_RESIDUAL`。此決策不宣稱已有動態跨執行緒鎖交錯證據。

### Context 與 Source Evidence

- E3A 第 4 項原則要求持 account shared lease 時不得 callback root/model，且 capture 的 `engineLock → account exclusive gate` 不可與 shared lease 混為一談。
- 已採納的 E3B.30A exact Career close 路徑在 root→model lifecycle 已由同一執行緒持有時，取得 model shared mutation lease，再取得 OrderBook `engineLock`；OrderBook 透過 exact close authority 重入既有 model 權限檢查、account identity、玩家限價歷史 reservation/publish/release 與 in-doubt signal。Account facade 的 close mutation 也在 inner shared lease 內驗證同一 authority，之後才操作 ledger。Source：`GameSessionRuntime.withRootOwnedSession/withRootModelLifecycleLocked`、`StockMarketModel.withCareerMutationAdmission/closeCareerTradingDayAdmitted/consumeCareerCloseCancellationAuthority/assertCareerCloseAccountMutation`、`OrderBook.cancelCareerCloseOrder`、`UserAccount.releaseFundsForCareerCloseOrder/releaseStocksForCareerCloseOrder`、`CareerAccountMutationGate`。
- Career 建構 roster 為 Main Force 1、玩家 1、MarketBehavior 5、Retail 15、Institutional 7、Noise 8；實際各 `getAccount()` 均為簡單欄位回傳，PersonalAI 繼承 Retail getter。Career account 綁定 exact `UserAccount` class。這是 source-constructed roster 的證據，不排除惡意 reflection、未知保留 alias 或超出受支援路徑的動態替換。
- 一般 cancellation observer 在 engine lock 釋放後排至 EDT；不能等待 observer。已有 Career close failure reason 與 observer-dispatch diagnostics 仍讀取可覆寫的 `Throwable.getMessage()`，須由 E3B.30 以固定內部文案移除這兩個鎖內呼叫並保留原始 Throwable。

### Decision

1. 只允許現有 E3B.30A exact `CAREER_CLOSE_CANCEL` receipt 在同一執行緒、root/model lifecycle 已由外層持有時作固定用途的 model re-entry。適用所有 root-owned `SessionOrigin.NEW_CAREER` close，包括 raw／`UNKNOWN` origin；這不是可信 summary owner、全域 history completeness 或一般 Career API 的授權，也不改 raw origin 的 coverage。
2. 允許的 bounded close call chain 為：root lifecycle → model lifecycle → model shared mutation lease → OrderBook engine lock → exact private-constructor/one-use close authority 回入已持有的 model → player-limit history/account typed operation → same-thread nested shared mutation lease → ledger。只可驗證 exact receipt/thread/model/book/order/actor/account/day/phase/epoch；authority consume 後 revoke。
3. Authority/account binding 使用的短暫 synchronized monitors，以及既有 engine/account lock，是上述 bounded 路徑的一部分；不得描述為完全無阻塞。不得在 lease 下重新取得／等待 root 或 model lock、跨 thread callback/future、執行任意外部 callback、等待 observer、把 shared lease 升級成 exclusive lease，或引入新的反向鎖。
4. `engineLock → account exclusive gate → ledger monitor` 仍是 capture path；它不同於 close path 的 shared mutation lease。持 shared lease 不得取得 exclusive gate。新 close-finalization latch 只以固定、no-wait 狀態更新記錄 failure；root 在 close call stack 返回、account lease 與 engine lock 釋放後才處理 scheduler detach/cleanup。不得排空 unrelated account aliases。
5. E3B.30 必須把 `StockMarketModel.recordCareerCloseFailure()` 的 `Throwable.getMessage()` 改成固定非空內部 reason（例如 `CareerTradeFailureMessages.INTERNAL_FAILURE`），並在 `OrderBook` 的 Career observer-dispatch failure 分支使用固定警告文字。保留原始 Throwable reference、primary/suppressed 與 Error identity；Legacy/Sandbox 文案及 EDT observer callback 不變。
6. Reflection-based test hooks、惡意 instrumentation、未受控 alias、JVM scheduling 與動態跨執行緒 interleavings 不在此 source guarantee。若正常受支援的 constructor/call path 發現動態覆寫、任意回入或反向等待，停止實作並重開本 ADR。

### Alternatives 與 Trade-offs

- 移除所有 model re-entry 需重排 E3B.30A 的 close/account/history admission 與 mutation 時序；目前沒有證據證明可在不改變 alias、retirement 或 capture 隔離的前提下安全完成，範圍超出本 Phase，拒絕。
- 把 E3A 的 exclusive capture lease 當成 close shared lease 會混淆讀寫權限並帶來 read-to-write deadlock，拒絕。
- 窄幅記錄現有固定路徑可保留 E3B.30A typed semantics，但限制嚴格，且不能宣稱一般 callback 或動態 actor 的安全性；採用。

### Migration、Compatibility 與 Rollback

E3B.30 只新增上述兩處固定錯誤診斷、root-owned daily summary/finalization 與必要 admission guard；close typed outcome、account gate、Legacy/Sandbox/manual/cancel-all/public boolean 行為維持不變。Rollback 停用 daily summary/finalization owner；任何結果不明的場次保持 frozen/incomplete，不降回 history-blind close，不回滾已確認 prefix。E3A capture sequence 與 strict-storage `UNSUPPORTED` 邊界不變。

### Reopen Trigger

若 close authority 增加 callback/producer、改變 lease/thread/order/account/lock sequence、需要 exclusive gate、引入跨 thread writer，或 source roster/callback 不再固定，重開本 addendum 與 E0/E3B 對應決策。靜態 source crosswalk 不代表已完成動態 deadlock proof；implementation review 必須記錄未跑的交錯情境。

## Addendum：E3C.1 Career 零 I/O capability preflight 順序（2026-11-17）

### Status

`ADOPTED`。Career capability 必須由 root-owned runtime 在外部 repository callback 前拒絕；此決策不授予 Career persistence capability，也不改變 V1/V2 repository semantics。

### Decision

- `GameSessionPersistenceService` 的所有 save/read/load/list/delete 路徑先呼叫 `GameSessionRuntime.assertCurrentCareerPersistenceUnsupported()`，再查詢外部 `GameSaveRepository.careerStorageCapability()`。
- Career runtime 由 root 本身判為 `UNSUPPORTED`；外部 repository 即使回傳公開的 `STRICT_DURABLE` enum，也不能作為 Career 授權來源，且其 callback 不應在 Career preflight 被呼叫。
- Legacy／Sandbox 仍沿用既有 repository capability 檢查；已關閉 runtime 的全域 slot inventory/deletion 行為維持原狀。
- 真正的 Windows 目標磁碟身分與 strict durability 證據不屬於零 I/O preflight；在相關 ADR 與 E3C backend gate 完成前，Career save/read/load/restore/publish 維持關閉。

### Compatibility 與 Reopen Trigger

此排序僅收緊 Career 呼叫外部 repository 前的拒絕順序，不改 Legacy／Sandbox 行為。若未來新增 Career publish、允許 Career capability 啟用，或允許 preflight 探測實際 filesystem target，必須重開 E3A/E3C ADR 並處理 generation/TOCTOU 與明確的 read-only I/O 契約。

## Addendum：E3C.2 隔離 Windows Career byte backend candidate（2026-11-17）

### Status and Context

`ADOPTED_FOR_ISOLATED_CANDIDATE_ONLY`。此決策允許建立 Career 專用、與正式 persistence service 完全隔離的 Windows byte-backend candidate；不授權 Career storage，也不產生 `COMMITTED` 結果。

E3C.1 已使活動 Career 在呼叫外部 repository capability callback 前拒絕。既有 `FileGameSaveRepository` 仍為 V1 路徑：atomic move 不支援時會 fallback 到一般 replace，directory force 亦為 best-effort；不得把它當 Career strict backend。Java 17 專案尚無 Windows native bridge。Microsoft 文件指出 `FILE_RENAME_INFO.RootDirectory` 可將 rename 目標綁到相對 directory handle，`FILE_ID_INFO` 可讀取 volume serial/file ID；`MoveFileExW(MOVEFILE_WRITE_THROUGH)` 是 pathname API，其文字保證不能直接套用到另一個 handle-relative rename。[FILE_RENAME_INFO](https://learn.microsoft.com/en-us/windows/win32/api/winbase/ns-winbase-file_rename_info)、[FILE_ID_INFO](https://learn.microsoft.com/en-us/windows/win32/api/winbase/ns-winbase-file_id_info)、[MoveFileExW](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-movefileexw)

### Constraints

- 保留已採納的 128 MiB encoded 上限、256 MiB decoded 上限、30 日細節歷史與每 60 logical ticks 摘要規則；byte backend 只可執行其 encoded byte 上限。
- 保留 E3C.1 no-callback/no-I/O preflight。不得讓一般 Career 啟動載入 JNA、萃取 native library、建立目錄或 probe target。
- 不修改 V1/V2 wire、`FileGameSaveRepository` fallback、既有 slot、`GameSessionPersistenceService`、正式 Career slot 或外部 repository contract。
- 不由 enum、mock、repository 自我回報或 candidate backend 授予 Career capability；production `CareerStorageCapability` 保持 `UNSUPPORTED`。

### Decision

1. 加入 JNA `jna-platform` 5.19.1 作為隔離 bridge。JNA/Kernel32 延遲到明確啟動的內部 scratch harness 才載入；任何 dependency 載入失敗、非 Windows、native 初始化或身份查詢失敗皆 fail closed。
2. Candidate 只能操作 workspace 內由本次 harness 專用持有的 scratch directory 及本次以 CREATE_NEW 建立的 basename。拒絕 UNC、remote、跨 volume、reparse、非乾淨 basename、目標身份變動或無法證明 source/target 仍由持有的 handles 綁定之操作。以活的 handle 查驗並比較 `(volumeSerialNumber, fileId)`；file ID 只在 handle 有效期間使用，不作跨重啟永久 identity。
3. 如能安全建立相對 directory handle 的 source，候選 rename 只用 `SetFileInformationByHandle(FileRenameInfo)` 並保留相關 handles 至操作返回；不得以 pathname recheck 後改呼叫 `MoveFileExW`，不得使用跨 volume copy/delete。若相對 source handle 無法由受支援呼叫鏈安全建立，rename 前拒絕。
4. 對外結果只允許 `NOT_REPLACED` 與 `COMMIT_UNKNOWN`：前者僅能在可正面證明本次尚未呼叫任何可能改變目標名稱的 rename/replace 時回傳；一旦進入 rename/replace 呼叫，不論 API 回傳成功、失敗或發生例外，一律回 `COMMIT_UNKNOWN`。E3C.2 禁止產生 `COMMITTED`。native 成功可留下內部診斷，但不得當作 durable outcome。
5. `COMMIT_UNKNOWN` 不得重送、覆寫或猜測清理目標。Scratch 清理只可操作本次持有且身份仍匹配的物件；身份證據不足便保留。資料 flush 是前置步驟，不能證明 rename 或目錄耐久性。
6. Candidate 僅服務隔離 scratch harness，不連接 `GameSaveRepository`、正式 service、Career slot 或 restore/publish；完成 candidate 亦不提升 `CareerStorageCapability`。

### Alternatives and Trade-offs

- 沿用 V1 fallback、只靠 `ATOMIC_MOVE`/`FileChannel.force(true)`、或只看 native API 名稱，不能建立本專案已採納的 strict durability 證據，拒絕。
- `MoveFileExW(MOVEFILE_WRITE_THROUGH)` 與 handle-relative rename 分別操作，官方文件不足以證明它們組成同一次身份綁定且 durable 的替換；前後 pathname/file-ID 核對不能消除 TOCTOU，拒絕。
- 選 JNA 而非自建 JNI 可避開專案自行編譯原生 binary，但增加 dependency/native extraction 風險，因此只能在隔離 harness 延遲載入。
- 此片可確認 native identity、handle 與錯誤分類的可行性；所有 rename 呼叫後仍為 unknown，不能提供 Career 存檔功能。

### Migration and Compatibility

只新增內部 candidate、native bridge、scratch harness、Phase/Gap 文件與 JNA dependency。V1/V2、Legacy/Sandbox、E3C.1 preflight、Career capability 與現有 slot 行為不變。尚未證明的 source-handle 建立或 native struct/layout 部分必須停在 rename 前並回報 `NOT_REPLACED`，不可由實作者補猜。

### Rollback

移除或停用 candidate/harness/JNA dependency；不切換至 V1，不讀寫或遷移現有 slot。任何已回報 `COMMIT_UNKNOWN` 的 scratch 資料只可在持有並核對本次 identity 時清理，否則保留。Career capability 維持 `UNSUPPORTED`。

### Reopen Trigger and Phase Limits

若要產生 `COMMITTED`、接入正式 repository/service/slot、開啟 Career storage、支援非 Windows/remote/reparse/cross-volume、改變 target binding 或取得新的同一 handle-bound replacement＋crash durability 證據，必須重開 E3A/E3C ADR 並完成完整 Career continuation gate。Scratch API 成功、同 JVM 測試、`MOVEFILE_WRITE_THROUGH` 名稱或 mock 均不能代替實際 volume 身分與斷電／重啟證據。
