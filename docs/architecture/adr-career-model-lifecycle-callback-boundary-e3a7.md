# ADR：Career model lifecycle callback boundary

## 狀態

工程決策，可由獨立 Phase 實作。此 ADR 延伸已採納的 [E3A.7 raw-information boundary](adr-career-information-boundary-e3a7.md)，不新增玩法或產品規則；不開啟 Career persistence、publish、Gate B、Career UI 或正式 Career 啟動。

## Context

實作本 Phase 前，Career 一般呼叫端可透過 `StockMarketModel.withSessionLifecycle(Supplier)` 在 model lifecycle lock 內執行任意程式。Supplier 雖未接收 model 參數，仍可閉包擷取 live model／runtime 讀取 raw facts，亦可建立 model → root 反向鎖路徑。E3A.7 要求 Career 使用固定用途 typed query／command，不能把任意 caller callback 帶入 model lock。

直接封鎖此入口會中斷 `GameSessionRuntime` 內部 query、tick、交易路由、speed 與場次管理，也會影響 detached restore 和舊場 publish。因此需在保持 Legacy／restore 相容與既有 root → model 原子範圍的前提下，分開 root 內部授權和一般公開 callback。

## Current State Evidence

- 實作前，`StockMarketModel.withSessionLifecycle(Supplier)` 為 `public final`，只檢查 closed／retired 後執行 Supplier；D2.3 ADR 要求保留 `final`／non-virtual 防護與非 Career 既有行為。本 Phase 實作後，NEW_CAREER 在 null 檢查後、取得 model lock 前拒絕一般 Supplier。
- 實作前盤點出 11 個 production callers：`GameSessionRuntime` 10 個、`GameSessionSnapshotRestoreService` 1 個。原 Runtime closures 涵蓋建構 claim、成交通知路由、存檔政策、兩個公開 `withCurrentSession` overload、速度、舊場 publish 及新 candidate publish。
- 實作前 `GameSessionRuntime` 內 query、workspace、tick、交易、研究等經公開 `withCurrentSession`，其 Function 可由外部呼叫端提供；本 Phase 已將 root 內部 caller 遷到私有 helper，再加入 Career rejection。
- `GameSessionSnapshotRestoreService` 在 `RESTORING`／detached、非 Career candidate 上使用 Supplier，並在一段 model lock 內完成 restore 與驗證。
- 此 ADR 記錄的 `closeLocked()` 路徑先將 root 設為 `RETIRED` 再 detach 玩家成交路由；一般操作仍須 `ACTIVE`，只有這條 detach cleanup 可在 `RETIRED` 使用短期權限。Career root shutdown 的專用 ACTIVE-only permit、checkpoint admission 與 model cleanup 順序另由 [root-owned shutdown ADR](adr-career-root-owned-shutdown.md) 定義，不擴大此處 RETIRED detach 權限。
- Model lifecycle lock 對 root 的可信操作順序為 root lifecycle lock → model lifecycle lock；既有同代 workspace／研究／tick 邊界不可拆散。

## Constraints

- 保留 `withSessionLifecycle(Supplier)` 的 method descriptor 與 `final`；保留 null 檢查契約和非 Career 的原有行為。
- Career 外來 Function／Supplier 不得在 root/model 鎖內執行。Root 私有固定用途 helper 可持有內部閉包，但不能轉交外部 callback。
- Runtime root lock → model lock 順序、generation 檢查及既有原子範圍不變。
- Legacy、Sandbox、`RESTORING`／detached restore、V1/V2 Legacy publish 維持既有 Supplier 行為。
- 新跨 package bridge 必須 `final` 或等價 non-virtual；不得依賴可覆寫的 `isCareerSession()` 作授權判斷。
- 不改存檔 wire、Career persistence／publish gates、`currentModel()`、其他 listeners／raw getters、UI 或正式 Career 啟動。

## Decision

1. **保留舊 model API。** `withSessionLifecycle(Supplier)` 維持 public descriptor 與 `final`。對私有 origin 為 `NEW_CAREER` 的 model，在取得 lifecycle lock、執行 Supplier 之前拒絕一般使用；保持既有 null 檢查順序。非 Career／detached restore／Legacy publish 走原本實作。

2. **Career root 使用受限的跨 package bridge。** Root 的 query、tick、交易、研究、speed、route install/check/detach 等固定用途操作改由 `GameSessionRuntime` 私有 helper 執行。若要在同一 root/model lock 範圍保留現有原子行為，可加入 `public final` model bridge，但它必須要求 root 私下簽發、短期、opaque 的 lifecycle permit；bridge 內的 Supplier 只由 root 私有 helper 建立。此 bridge 的 Java signature 仍有 Supplier，安全界線來自不可簽發／取得／保留的 permit，不得宣稱 API 完全無 callback。

3. **Permit 綁定與生命週期。** Permit 綁定確切 runtime、model、generation、呼叫執行緒及單一用途。Root 在進 model bridge 前確認自己持有 lifecycle lock；取得 model lifecycle lock 後，permit 先原子標記為已消耗，再驗證 thread、model、root state、generation 及用途。這些 permit 驗證失敗也會消耗 permit，不得重用。Model 另有 closed／retired／root-owned 前置檢查，且位於 permit 驗證之後。正常 query／command 要求 `ACTIVE`；僅 `closeLocked()` 中既有的成交 route detach 可在 `RETIRED` 使用專用用途。成功、拒絕或例外後都不可重用，且不得放入 DTO、listener、外部 Function 或長期 runtime state。

4. **Constructor claim 是獨立用途。** Runtime constructor 尚未初始化 current generation，沿用既有私發 `CareerRootClaimPermit` 的 claim 階段授權；綁定建構中的 root、model、thread 和 root lock，保留 journal／notebook 建立及 one-way ownership claim 順序，失敗撤銷。不可拿一般 active-generation permit 代替。

5. **Career 外部 callback 關閉。** 在 root 的所有內部 callers 遷移到私有 helper 後，兩個 public `GameSessionRuntime.withCurrentSession(Function)` overload 對 Career 拒絕呼叫端提供的 Function；Legacy／Sandbox 保留原行為。不得將該 Function 轉交 trusted bridge。CareerRootPermit／mutation admission 仍只在 root 私有路徑使用。

6. **Detached restore 和舊 publish 不改。** `RESTORING`／detached candidate 繼續用原 model Supplier 完成整段 restore；V1/V2 Legacy publish 保留現有舊／新 model 鎖及 failure handling。未來 Career restore／publish 須另立決策。

7. **成交 consumer 保持鎖外。** Career 玩家成交 consumer 仍在 root 與 model locks 釋放後執行；本 Phase 不得把外部 consumer 移入 trusted closure。`ModelListener`、raw getters、`currentModel()` 等仍是 E3A.7 的獨立缺口。

## Alternatives

- **只對 Career 直接 guard 現有 model 方法：**會中斷 root 建構、tick、query、交易路由和 speed，不採用。
- **把所有 root/model 作業重寫成無 callback 的多個 typed model 方法：**可消除 permit bridge 中的 Supplier，但會擴大 model 對 root-owned journal／notebook 的責任與重構範圍；本階段不採用。
- **只用長期 `CareerRootPermit` 執行 Supplier：**它不證明目前持有 root lock，也未綁定單次 generation／用途，不足以授權。
- **所有場次廢除 Supplier：**會影響 detached restore、Legacy publish 與相容性，超出範圍。

## Trade-offs

此方案短期保留一個由 opaque permit 保護的跨 package callback bridge，以保留現有 root/model 原子範圍；必須嚴格限制 permit issuer、閉包來源、用途與生命週期。Permit 能證明進入 bridge 時呼叫端已持有 root lock，但不能證明呼叫 root 之前沒有持有其他 model／child lock，因此不宣稱全專案已排除死鎖。

## Migration

1. 盤點並遷移 Runtime 所有內部 `withCurrentSession`／`withSessionLifecycle` callers；同代 workspace 保持單次 root/model 邊界。
2. 建立 constructor claim、一般 ACTIVE operation、RETIRE detach 三種明確用途與撤銷路徑。
3. 在同一切片同步拒絕 Career 公開 model Supplier 及 root 兩個外來 Function overload，避免留下中間可繞過路徑。
4. 保留 restore service、Legacy／Sandbox Controller 及 V1/V2 publish 行為；更新 gaps 與測試呼叫點。
5. 未驗證的錯誤用途、generation、thread、close/detach、restore 與相容情境不得標為 PASS。

## Compatibility

- Legacy、Sandbox、detached restore、V1/V2 publish 保持既有 Supplier 行為。
- Career 舊 callback 仍保留 source／binary descriptor，但其執行行為有意改為拒絕；workspace 外直接呼叫者尚未盤點。
- D2.3 的 `final`、capture gate 與其他 persistence contract 不變。
- Career origin 目前以私有 `NEW_CAREER` 辨認；未來若加入可 restore Career origin，須重開本決策。

## Rollback

若 trusted bridge、permit 邊界或 root/model 原子性不符，停用尚未開放的 Career 路徑並保留既有 Legacy／restore/publish；不可為修復 Career 重新開放一般 Supplier／Function。不得移除 `final`、改 V1/V2 wire 或解除 Career／G-06／News persistence gates。

## Reopen Trigger

新增 Career restore／publish origin、多 root／root transfer、generation 或鎖序變更、跨執行緒 permit、需要外部 closure、listener 同步性改變，或 permit/model 可由一般呼叫端取得時，重新審議。

## Decision Addendum：News Sandbox 固定用途政策查詢（2026-11-12）

### Context 與現況證據

- Controller 的兩個 News Sandbox policy read 已改走 `GameSessionRuntime.isCurrentSessionNewsSandbox()`，該 query 在 root 與 model lifecycle locks 內讀取目前場次。
- 原 `StockMarketModel.isNewsSandboxSession()` 是 public、可覆寫方法。若在 root-owned closure 中呼叫它，合法 subclass 可在鎖內執行任意 override，並回傳與實際 session policy 不同的值。
- `StockMarketModel.sessionGamePolicy` 是 private final 欄位；標準 session factory 建立 base model。Repository 內未找到 `isNewsSandboxSession()` override，但 workspace 外的 subclass 未盤點。

### Constraints 與 Decision

- 保留原 public virtual `isNewsSandboxSession()` 的簽名與可覆寫性，避免直接改變既有呼叫端的 extension hook。
- 新增不同名稱的 `public final boolean isNewsSandboxSessionPolicy()`，直接比較私有 `sessionGamePolicy`，不得委派給舊 virtual getter。Runtime 固定用途 query 改用此 final accessor，仍沿用單一 root → model lifecycle boundary；不接受 callback、不回傳 model 或 policy object，也不以 UI `GameMode` 推導。

### Alternatives 與 Trade-offs

- 繼續呼叫舊 virtual getter：可保留 subclass override 結果，但無法保證值反映 authoritative policy，且可能在鎖內執行 subclass 程式；不採用。
- 將舊 getter 改為 `final`：可能破壞既有 subclass source／binary compatibility；不採用。
- 新 accessor 直接讀取 private final policy：符合固定用途與權威值契約，但 Controller 這兩個 query 不再採用外部 subclass 對舊 getter 的 override。

### Migration、Compatibility 與 Rollback

- 本 Phase 將 Runtime method reference 改接新 final accessor，保留 Controller 兩處 query 與其餘呼叫端不變。
- Repository 未發現舊 getter override；外部 subclass 是否存在、是否定義同名 final accessor 尚未知。標準 factory policy 值不變；這不代表外部 subclass extension 行為完全相容。
- 若後續證明外部 override 必須決定 session policy，須重新定義 authoritative policy ownership 與鎖內呼叫界線；不得單純把 Runtime 改回在鎖內呼叫任意 virtual getter，也不得因此重新開放 Career 外來 callback。回退時可將 Controller Career query 保持 gated，另立安全的 policy contract。

### Reopen Trigger

發現 workspace 外 subclass 依賴舊 getter override 影響這兩處 Controller 行為、同名 final method 衝突、session policy 改為可變／可覆寫，或 query 不再由 root/model lifecycle boundary 保護時，重新審議本補充決策。

## 後續 Phase 限制

本 ADR 不代表 E3A.7 Gate A 完成。`currentModel()` 的 Career denial 由 [獨立 current-model Phase](../implementation/PHASE_3B_10_E3A_7_CAREER_CURRENT_MODEL_FAIL_CLOSED.md) 追蹤；raw `SessionListener` 在 Career 已拒絕註冊，但 typed non-model publish notification、其他 raw getter／listener／diagnostics、Career 啟動、Gate B、persistence／publish 和 UI 仍須分別處理。整體 [lifecycle callback Phase](../implementation/PHASE_3B_10_E3A_7_LIFECYCLE_CALLBACK_BOUNDARY.md) 後續已完成定向行為驗收與 Terra Max 複審，狀態為 `DONE_WITH_RESIDUAL_RISK`；helper 動態矩陣、真實 async delivery race、publish 後 generation mismatch、Career-origin permit 與 workspace 外呼叫者仍未驗證。獨立 `addSessionListener()` denial child 僅做 source-only acceptance，亦為 `DONE_WITH_RESIDUAL_RISK`；其 P2 UI 注入風險與註冊／publish 非原子性列於該 child，不能視為 Career publish 合約。之後發現的 root-owned Career model direct `retireSession()`／`close()` 缺口，由 [獨立 root-shutdown ADR](adr-career-root-owned-shutdown.md) 與 [E3A shutdown Phase](../implementation/PHASE_3B_10_E3A_CAREER_ROOT_SHUTDOWN_OWNERSHIP.md) 處理；不放寬既有 RETIRED detach permit。
