# Phase Specification：3B.8D.2.3 — Schema 2 正式 save/load/publish Gate

**狀態：**正式 V2 release Gate Pending。使用者已選擇保留現行 `Order ID → age／placement tick` alias 語義；AC8 的 validation-only capture／codec／restore 定向證據通過，且確認 tracker provenance 無法分辨委託世代。這不開放正式 V2 save/load/publish；其餘 release 條件仍包含完整 AC 矩陣、獨立 Phase review 及可信 V1 provenance 證據。D2.2 已完成 validation-only Gate；歷史 V1 bytes／fingerprint provenance 為 PARTIAL。

## Goal

正式開放既有 schema 2 continuation 的 save、list／inspect、read／restore、publish 流程；保留 V1 契約、V2-ever sticky latch 與 session 原子性。不得以 D2.2 validation-only 通過代替正式 Gate 證據。

## In Scope

1. **分離 sticky latch 與 capture support。** 增加明確 V2-ever 查詢語義，供 schema 選擇與 publish 驗證使用；移除以 `!isSnapshotCaptureSupported()` 推導歷史 latch 的做法。V2 曾啟用後即使切回 OFF，仍寫 schema 2。`isSnapshotCaptureSupported()` 不得再充當 V2-ever 的反向判斷。
2. **正式 capture／save／codec／restore／publish。** 以固定用途 production assembler 開放 schema 2 路徑；不得由 public 任意 callback、boolean、system property 或 test-only bridge 繞過驗證。完整 D2.3 Gate 通過前，V2 save/load/publish 必須維持 fail closed。
3. **schema-aware inspect/list。** `inspect()` 與 `listSaves()` 認識 schema 1、2；inspect 僅做 bounded envelope、schema、metadata 與 checksum 檢查，不建立 snapshot、不 restore model 或宣稱 save 可發布。
4. **Schema 2 detached token。** 僅由完成驗證的 restore 路徑建立；保留 opaque ownership、model alias 限制、commit 前 exact recheck、single-consume、generation／research revision 檢查與 restore clock lease。
5. **Atomic publish／Error cleanup。** 對可測且 JVM 尚能執行 cleanup 的 `Error` 保留原錯；依實際 current slot 或等價一致 commit marker 判斷 swap 前／後結果並清理。不得回滾已提交的新 session。
6. **V2 save fail-closed 情況。** Schema 2 capture 遇到 orphan／foreign-owner tracker，或 active `ScenarioEvent` definition 與目前同 ID definition 完整不一致時，拒絕 capture；save repository 寫入數為零，live tracker／事件狀態保持不變。
7. **保留 V1 來源保護與契約。** Model setter 與 actor direct request 兩條 V1-origin guard 均維持有效；schema 1 payload、fingerprint、decode／restore 語義不變。
8. **不新增 G-06 或 Event-News continuation。** D2.3 只保存 D2.1／D2.2 已定義的 Lao Wang continuation。原生 UI acceptance 仍延後。

## Out of Scope

- 修改 schema 1 wire、fingerprint、存檔內容或讀取語義；自動升級 V1、將 schema 2 降寫成 V1、改 envelope version。
- 新增 G-06 玩家候選／Attention、新聞 delivery、事件或角色解讀的 continuation。若發現會影響決策的新狀態，停止開 Gate 並重開 ADR，不能默默略存。
- 修改 OrderBook 撮合、帳務、scenario 行為或產品 UI。
- 完整 Maven suite、long-run、原生 UI acceptance。

## Architecture Decision Reference

- `docs/architecture/adr-lao-wang-depth-v2-continuation-3b8d.md`：schema 2、lock order、validation-only 與 D2.3 正式 save/load/publish 架構決策。
- `docs/architecture/adr-schema2-restore-alias-3b8d2_3.md`：釐清公開 codec DTO 與 token-owned restore source 的 alias 邊界，並要求正式 safe receipt API。
- `docs/implementation/PHASE_3B_8D_2_2_SCHEMA_2_PERSISTENCE_VALIDATION_SPEC.md`：D2.2 已通過的 validation-only 核心與 residual。

## Dependencies

- D2.0 state／lock audit、D2.1 actor continuation seam 與 D2.2 validation-only Gate 已完成。
- 保留既有鎖序：root/runtime → old model lifecycle → detached token → new model lifecycle → OrderBook；codec 與 repository I/O 在 gameplay locks 外。
- D2.2 final review 與 59/59 定向測試為既有文件證據，本次不重跑；AC4 歷史 V1 provenance 為 PARTIAL。D2.3 recoverable Error cleanup 子範圍已實作、定向測試與 Terra Max re-review PASS；AC8 alias 語義已決且 validation-only 測試及窄範圍 review 通過。正式 release Gate 仍待其餘 AC 證據及完整 D2.3 Phase review。
- `GameSaveRepository` 維持 byte-oriented，不承擔 schema 判斷或 V2 save gate。

## Affected Modules／Files／Contracts

- `model/StockMarketModel.java`、`model/agent/LaoWangRuntime.java`、`model/belief/ActorBeliefEngine.java`：明確查詢 V2-ever latch，保留雙入口 V1-origin guard。
- `persistence/capture/GameSessionSnapshotService.java`：依 sticky latch 選 schema；移除用 capture support 反推歷史狀態；在 V2 同切面檢查 tracker 與 active event definition。
- `persistence/snapshot/GameSessionSnapshot.java`、`GameSessionSnapshotValidator.java`、`GameSessionSnapshotFingerprint.java`、`GameplayContinuationFingerprint.java`：保留既有 schema 2 exact projection；不得改 V1 結果。
- `persistence/codec/GameSessionSaveCodec.java`、`persistence/service/GameSessionPersistenceService.java`、`SaveInventoryEntry`／metadata：正式支援 schema 2 encode/decode，inspect/list 顯示 schema-aware metadata。
- `persistence/restore/DetachedRestoredGameSession.java`、`GameSessionSnapshotPreValidator.java`、`GameSessionSnapshotRestoreService.java`、`RestoredWorldValidator.java`：opaque token ownership、exact validation 與 clock lease。
- `persistence/session/GameSessionRuntime.java`：正式 publish gate、generation／research revision recheck、single-consume、swap 前後 cleanup 與 commit 判定。
- `model/game/ScenarioEventEngine.java`、`MarketEventDefinition.java`：僅讀取 V2 capture 所需的 active definition 完整一致性；不改 event runtime。
- `persistence/repository/GameSaveRepository.java`、`FileGameSaveRepository.java`：預期不需改 production contract；以測試 spy 證明零寫入。
- 相關 persistence、V1-origin、scenario event、tracker、runtime publish 測試與 Phase／ADR／Gap 文件。

## Acceptance Criteria

1. **Schema selection／latch：**由明確 V2-ever sticky latch 選擇 schema。Actor direct request 設定 actor latch、model request 設定 model latch，兩種合法 V2-ever 路徑均選 schema 2；V2→OFF 仍為 schema 2。Capture support 與 latch 分別測試。
2. **Capture boundary：**正式 capture 使用固定 assembler 與鎖內一致切面；舊 `StockMarketModel.captureAtQuiescentBoundary(Supplier<GameSessionSnapshot>)` descriptor 保留為 `@Deprecated public final` fail-closed tombstone，進入方法即拒絕且不呼叫 Supplier、不取得 gameplay locks；`StockMarketModel.captureSnapshot()` 與 `withSessionLifecycle(Supplier<T>)` 為 `public final`，阻斷 runtime／session-root 透過 model subclass virtual dispatch 取代 capture 或 root 提供的 lifecycle action。Schema 選擇依 model 簽發的固定用途 capability／入口語義，並在持有 lifecycle lock 時以私有 sticky latch 核對回傳 DTO schema；不可依可覆寫的公開 latch getter。AC2 僅保證正式 runtime capture/save 不能採用 caller 提供 DTO 或繞過固定 assembler、model capability 與持鎖切面；不宣稱隔離任意惡意同 JVM subclass／reflection，也不表示一般 callback／public codec 不存在。
3. **Codec／inspect／list：**正式 encode/decode 可處理合法 schema 1、2；inspect 驗證 envelope／payload schema 一致、格式、界限與 checksum，支援兩種 schema並拒絕未知 schema。Inspect 不建立 DTO snapshot、不 restore、不宣稱 publishability。List 保留 metadata 中的 schema version；metadata 可讀不等同完整 restore 成功。
4. **Exact restore／token：**依 [D2.3 alias addendum](../architecture/adr-schema2-restore-alias-3b8d2_3.md)，Schema 2 只可由固定用途 trusted coordinator 從其私有 bytes 建立 token，不得把 public `DecodedSave`／snapshot 當可信 source。Publish 前在既定鎖序內重驗 source、fingerprint、projection、actor／account／order graph 與必要 raw ID 對應；token single-consume；commit 前一般 caller 不可取得 token-owned source DTO、detached model／child alias 或 permit。Public codec／low-level read 可回傳獨立 Schema 2 DTO。正式 V2 load/save 只回安全 receipt，不回 DTO、model、token 或 raw bytes；舊 V1 load/save 契約維持，舊 `loadAndPublish()` 對 V2 繼續 fail closed。
5. **Generation／research／clock：**Publish 前驗證 expected generation；提供 research revision 時，確認其仍符合 current revision。Clock lease 在 exact recheck 期間保持一致，成功 swap 後且新 session 對外可見前釋放；所有失敗、stale、dispose 與 overflow 路徑均釋放。
6. **Recoverable `Error`：**可注入且 JVM 仍能執行 cleanup 的 `Error` 在 swap 前保留舊 current slot、generation 與 research state，dispose candidate 並釋放 lease；swap 後保留新 slot 與一致 generation，不誤 dispose 新 session，完成可執行的 old-session cleanup。重拋原始 Error；cleanup 次要錯誤可附為 suppressed。不得只依晚設定的 `committed` boolean 判定，須依實際 current slot 或等價一致 commit marker。未承諾在 JVM 無法再執行 cleanup 時恢復。
7. **Orphan／foreign tracker：**V2 capture 若 tracker key 對不到同切面 working order，或對到 foreign owner order，拒絕該次 capture／save；透過 repository spy 證明零寫入，且 live tracker 和帳務／委託不變。另測合法一致 tracker 可成功存取。
8. **Terminal order ID reuse：**依使用者於 2026-11-05 選擇保留現行 ID-keyed alias 語義。以 terminal A → 同 owner／同 ID 的 active NEW B fixture，經 validation-only snapshot capture、schema 2 codec encode/decode 與 restore，驗證 age／placement tick 沿 ID key 保留，並驗證後續 production order-management 對 B 的結果。明確記錄 tracker provenance 無法區分 A／B；不得宣稱辨認了原始委託世代，也不得把此 validation-only 測試當作正式 V2 save/load/publish 證據。
9. **Active event definition：**V2 capture 比較 active frame 的完整 immutable definition 與目前同 ID definition，含所有 scalar、文字與兩階段 impact map。不同即拒絕 capture／save、零寫入、live frame／definitions 不變；完全相同可成功。新增保護不得改寫 V1 路徑語義。
10. **V1-origin guard／contract：**V1 restore candidate 在公開入口與 actor direct request 兩條路徑都不能進入 V2；V1 payload、fingerprint、codec 與 restore regression 不變。不得重新公開可包裝 live model 的 token constructor。
11. **V1 provenance：**只有可追溯的可信舊 reader、舊檔或權威來源，才能宣稱 V1 外部相容 provenance 完整。沒有實際執行舊 reader binary 時，不得報稱已驗證舊 binary 拒讀。修改前歷史 payload bytes 與 semantic／continuation fingerprint baseline 若缺失，持續標 **PARTIAL**，不可拿目前輸出冒充 historical golden。
12. **Scope：**D2.3 不新增 G-06／Event-News continuation，不改 UI；發現新 decision-relevant state 時，formal V2 release Gate 保持關閉直到另有 exact continuation 或 fail-closed 決策。

## Test Strategy

採風險相稱的定向 Maven 測試，不要求全 Maven 或原生 UI：

- Capture/schema：`GameSessionSnapshotCaptureTest`、`GameSessionSnapshotSchema2ValidationTest`、`GameSessionSnapshotSchema2TrackingProjectionTest`、`GameSessionSnapshotV1OriginTest`。
- Codec／list／save：`GameSessionSaveCodecTest`、`GameSessionPersistenceServiceTest`、`GameSessionPersistenceV2SaveGateTest`；更新原有「V2 必須拒絕」預期為「合法 V2 成功、非法狀態零寫入」。
- Restore／publish／revision／race／clock：`GameSessionSnapshotRestoreTest`、`GameSessionSnapshotInvalidRestoreTest`、`GameSessionRuntimePublishGateRaceTest`、`GameSessionRuntimePublishTest`、`Schema2PublishValidationTest`、`GameSessionRuntimeContinuationTest`、`GameSessionRuntimePlayerResearchTest`。
- 新增 recoverable Error、active ScenarioEvent definition mutation、orphan／terminal ID reuse 的定向測試。
- `git diff --check` 及必要 compile；不跑完整 Maven suite、long-run 或原生 UI acceptance。

## Expected Evidence

- AC 對照表及 V1 provenance 來源記錄。
- V1、V2、V2→OFF、actor direct request 的 capture／save／list／read／publish gate matrix。
- V2 success path 的存檔、載入、發布及 seeded 後續決策／市場 continuation 一致證據。
- Error swap 前／後的 slot、generation、research、token lifecycle、clock lease、candidate cleanup 與原始錯誤證據。
- Orphan、foreign owner、terminal ID reuse、active event mismatch 的零寫入與 live state 未變證據。
- Inspect/list 只做 metadata 檢查的測試證據；Reviewer 對完整 D2.3 diff、AC 和 residual 的獨立審查。

## Risks

- 若 schema selection 仍由 capture support 的反向推論決定，V2→OFF 或 actor-only latch 可能錯寫 schema 1。
- Public callback 或 token alias 可能繞過同切面、owner 或 sticky gate。
- 若 publish 將 current slot 換成新 session 後才更新其他狀態，recoverable Error 可能留下 model／generation／research 不一致；commit marker 必須代表一致狀態。
- 正常成交後留下的 tracker orphan 可能降低可存檔時點；本 Phase 選擇 fail closed，不清理 live tracker。
- 相同 terminal ID 重用時，既有 ID-keyed runtime 會把 tracker 值 alias 到同 ID 新單；此行為已由產品選擇保留。追蹤器不保存建立時委託世代，無法回溯 age／placement 值最初屬於哪張單；本次測試證明行為延續，不證明 provenance。
- Active event definition 更新後仍以目前 definition restore，可能改變原事件 Effect；V2 capture 必須先拒絕完整 definition 不一致。
- 缺乏可信舊來源時，V1 外部相容性與歷史 fingerprint 證據不能靠新測試偽造。
- 外部使用者是否依賴 `DetachedRestoredGameSession` constructor 未驗證；發現正式相依須重開 ADR。

## Rollback

- 關閉 public V2 capture／encode／decode／save／load／publish routes，恢復 D2.2 validation-only 路徑。
- 保留已產生 schema 2 檔案，不刪除、不降寫；不支援版本的舊程式應明確拒讀。
- 保留 D2.1 actor seam、V1 契約與現有研究資料；回滾前確認沒有外部流程已依賴正式 V2 存檔。

## Open Questions

1. 是否能找到可信舊 reader、舊 V1 檔案或權威歷史來源；來源不足則 release Gate 保持 Pending。
2. 是否存在 repo 外 caller 依賴目前 constructor 的 source／binary API；目前沒有 repo 內證據，不得宣稱外部相容已驗證。
3. 已於 2026-11-05 決定保留同 owner／同 Order ID 重用時的 ID-keyed alias 語義；若未來要求辨識或阻止委託世代 alias，需重開 ADR 並重新定義 order identity、ownership/API、schema/fingerprint 與遷移。
4. Recoverable Error 可測邊界以注入點界定；JVM 無法執行 cleanup 的 fatal 狀態不在恢復承諾內。

## Implementer Boundary

僅依 D2.3 ADR 增補實作 schema 2 正式 Gate 與上述保護。不得順帶加入 G-06／Event-News continuation、修改 schema 1 或進行 UI 重構。發現新增 decision-relevant owner、需改 schema／fingerprint／鎖序、V1 語義變更或 callback/token 可繞過時，停止相關工作並回到 Architect。

Persistence 與 concurrency 是本 Phase 高風險範圍；未解 P0／P1 不得宣告 Gate PASS。AC8 alias 語義已決定且有 validation-only 測試證據，但不會單獨開啟正式 V2 save/load/publish。歷史 V1 bytes／fingerprints baseline 缺失必須保留 **PARTIAL**。

## AC2 rework subphase — 3B.8D.2.3-AC2-R1

**狀態：**AC2-R1 實作、定向證據及 Terra Max 獨立 re-review 已 PASS，無未解 P0／P1／P2／P3。這只結束 AC2 rework，不開啟正式 Schema 2 save/load/publish；D2.3 其他 AC 與整體 release Gate 仍 Pending。

- **Goal：**封閉任意 Supplier 對正式 capture 的控制權，並確保 `GameSessionRuntime` 經由不可覆寫的固定 model capture 路徑。
- **In Scope：**僅限 capture／session-root lifecycle authority。保留既有 Supplier descriptor 為立即拒絕的相容 tombstone；將 `captureSnapshot()` 與 `withSessionLifecycle(Supplier<T>)` 設為 final；維持 model 簽發的單次 opaque capability、固定 assembler、鎖序及離開路徑後 revoke；Schema 由固定路徑提供，且回傳前以鎖內私有 sticky latch 核對。
- **Out of Scope：**其他 D2.3 AC、正式 Schema 2 save/load/publish、schema／fingerprint／V1 wire、G-06／News continuation、其他 persistence 子系統及 UI。
- **Architecture Decision Reference：**`adr-lao-wang-depth-v2-continuation-3b8d.md` 的「D2.3 public capture authority closure 增補」及原 D2.3 Decision #1。
- **Dependencies：**D2.2 validation-only capture；目前 D2.3 AC2 P1 review finding；existing lifecycle → OrderBook lock order。
- **Affected Modules／Contracts：**`StockMarketModel` capture／session-root lifecycle API、`GameSessionSnapshotService` 固定 assembler、`GameSessionRuntime` method-reference route、`GameSessionSnapshotSchema2ValidationTest`、`GameSessionSnapshotCaptureTest`、`GameSessionPersistenceV2SaveGateTest` 與既有 publish-race 測試。
- **Acceptance Criteria：**(1) 反射確認 Supplier descriptor 存在、public/final/Deprecated；呼叫在任何 latch／lock/callback 操作前 fail fast，Supplier counter 為零。(2) 反射確認 `captureSnapshot()` 與 `withSessionLifecycle(Supplier<T>)` final；runtime 兩個 capture overload 不會將 caller 提供的 DTO 帶入 save。(3) 正常 V1 model/service/runtime capture 仍走固定 assembler。(4) V2、G-06、News 的既有 capture/save fail-closed 行為維持。(5) capability 仍檢查 owner、thread、鎖與 quiescent boundary，且 capture 結束後失效。(6) 不宣稱 D2.3 AC2 通過即代表正式 V2 save/load/publish 開放。
- **Test Strategy：**定向跑 `GameSessionSnapshotSchema2ValidationTest`、`GameSessionSnapshotCaptureTest`、`GameSessionSnapshotV1OriginTest`、`GameSessionPersistenceV2SaveGateTest`、`GameSessionPersistenceServiceTest`、`GameSessionRuntimePublishGateRaceTest`、`GameSessionSnapshotRestoreTest`，並執行 Maven compile 與 scoped `git diff --check`；不跑全套 Maven、長時間 soak 或原生 UI。
- **Expected Evidence：**測試結果；AC2 逐項結果；限定檔案的 diff；獨立 Reviewer 對 tombstone 無 Supplier／latch／lock side effect、final capture authority、capability lifecycle、V1 fixed capture 與 residual 的確認。
- **Risks／Compatibility：**descriptor 保留只維持一般呼叫端 linkage，不保留 callback 行為；外部 override `captureSnapshot()` 或 `withSessionLifecycle(Supplier<T>)` 的 subclass 可能 source／binary 不相容，外部 consumer inventory 未知。正常 clock/test hooks 仍可覆寫。本決策不隔離其他惡意同 JVM subclass 或 reflection，也不使所有 assembler getter 不可覆寫。
- **Rollback：**不可恢復會執行任意 Supplier 的舊路徑。若移除 `withSessionLifecycle` final 而沒有等價 non-virtual runtime route，必須停用受影響的 runtime capture/save（包括 V1），撤銷 AC2 PASS；V2／G-06／News gates 仍關閉。若 fixed capture path 驗收失敗，保持 fail closed，並在撤銷 final 前先建立受審查的等價 authority boundary。
- **Open Questions：**是否存在 repo 外 caller／subclass 依賴舊 callback 執行或覆寫 capture 方法；目前未知，若取得正向證據需重開 ADR。
- **Implementer Boundary：**只修改上述 capture API／assembler／定向測試及 D2.3 文件；不得擴大到其他 AC 或放開存檔 gate。
