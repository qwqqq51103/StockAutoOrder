# Phase Report：3B.8D.2.3 — Schema 2 正式 persistence Gate（進度）

## 狀態

- D2.3 局部實作進行中；**正式 Schema 2 save/load/publish Gate 維持 Pending**。
- 使用者於 2026-11-05 選擇保留同 owner 重用 terminal Order ID 時的現行 ID-keyed tracker alias 語義。AC8 的 validation-only capture／codec／restore 定向測試通過；追蹤資料不能識別原始委託世代。此結果不開放正式 V2 save/load/publish，Gate 仍為 Pending。
- 歷史 V1 payload bytes／semantic 與 continuation fingerprint provenance 仍為 **PARTIAL**。
- 原生 UI acceptance 依使用者指示延後；本次沒有修改 UI。
- Restore authority 前置條件由 L1 tracked Phase 處理；L2 one-shot bootstrap candidate 的 7 個定向測試類別 48/48 通過並獨立 Review PASS。L1 re-review 發現的 retired candidate RNG restore 漏檢已修正，受影響測試 27/27 通過；該 finding 與 L1 全部 AC 的獨立 re-review 均 PASS（無未解 P0–P3）。L1 restore-authority Phase 為 PASS；Schema 2 restore／publish Gate 仍 Pending／fail closed，AC11 provenance 仍 PARTIAL。

## 已完成的局部項目

1. `StockMarketModel` 明確提供 V2-ever sticky latch 查詢；fixed live-model capture support predicate 與歷史 latch 保持獨立。capture 與 publish 依 sticky latch 判斷，避免 V2→OFF 被當作從未啟用。
2. Schema 2 capture 在同一切面檢查 active event frame 與目前同 ID immutable definition；definition 不一致時拒絕 capture。
3. Schema 2 tracker projection 對 orphan 與 foreign-owner key fail closed；orphan 分支比較 age／placement snapshot projection，foreign-owner 分支比較原始 age creation-time／placement-tick maps。
4. Codec metadata inspect 支援 schema 1／2；存檔清單保留 schema version，Schema 2 顯示為 `UNSUPPORTED`，metadata 可讀不代表可 restore 或 publish。
5. Public Schema 2 save 仍在 repository write 前 fail closed。
6. Atomic publish 對可恢復的 `Error` 依實際 current slot 判斷 commit。Swap 前清除 candidate 並釋放 clock lease；swap 後保留新 session 與 generation，更新 journal/research state、釋放 lease、清理舊 session，最後重拋原始 Error。修正 clock lease cleanup 時，依 `SessionPublishPermit` 的 monitor 要求，在 detached token 同步區塊內完成釋放。

## Acceptance Criteria 進度

| AC | 狀態 | 證據／未完成項目 |
|---|---|---|
| AC1 Schema selection／sticky latch | PASS | 本輪重跑 model request、actor direct request、V2→OFF 與 capture-support 分離矩陣；相關 capture、schema validation、fingerprint、actor continuation 測試通過。 |
| AC2 Capture boundary | PASS | 舊 Supplier descriptor 是 `@Deprecated public final` fail-fast tombstone；`captureSnapshot()` 與 `withSessionLifecycle(Supplier<T>)` 均為 final；固定 assembler 依 capability route 選 Schema，model 在持 lifecycle lock 下以私有 sticky latch 比對回傳 schema。修正後七個定向測試類別 37/37 通過、compile exit 0；Terra Max post-fix re-review PASS，無 P0／P1／P2／P3。此 PASS 僅涵蓋 AC2，不開啟正式 Schema 2 save/load/publish。 |
| AC3 Codec／inspect／list | PASS | Public codec 可處理通過 validator 的 Schema 1／2 DTO；inspect/list 保留 schema metadata 並拒絕未知版本。Schema 2 metadata 不代表 restore 或 publish 可用。 |
| AC4 Exact restore／token | 部分完成 | Validation-only detached restore 與 token recheck 定向測試通過；正式 public Schema 2 restore 仍拒絕，尚未完成受信任 restore→token→public publish 路徑。 |
| AC5 Generation／research／clock | PASS（目前 validation gate） | 定向矩陣涵蓋 research revision、generation race、stale／dispose、clock lease 與 swap 前／後 recoverable Error／overflow cleanup。正式 Schema 2 public publish 仍由其他 gate 關閉。 |
| AC6 Recoverable Error | Error cleanup subgate PASS | `Schema2PublishValidationTest` 11/11 通過；Terra Max 窄範圍 Reviewer re-review 無 findings，含 swap 前／後 cleanup、recoverable／fatal listener Error 與主要例外優先序。完整 D2.3 Phase review 尚未完成。 |
| AC7 Orphan／foreign tracker | 部分完成 | Schema 2 validation capture 對 orphan 與 foreign-owner tracker 均 fail closed；orphan 分支比較 age／placement snapshot projection，foreign-owner 分支比較原始 age creation-time／placement-tick maps，`GameSessionSnapshotSchema2TrackingProjectionTest` 2/2 通過。正式 save 仍先被全域 V2 gate 拒絕；tracker-specific repository zero-write matrix 尚未完成。 |
| AC8 Terminal Order ID reuse | validation-only 範圍 PASS | 使用者選擇保留 alias 語義；terminal A→同 owner／同 ID active B 經 validation-only capture、codec、restore 後保留 age／placement key，後續管理行為符合現行 ID-keyed 語義。Reviewer 確認可作此範圍證據，無 findings。無法辨識 tracker provenance；正式 V2 gate 仍 Pending。 |
| AC9 Active event definition | 部分完成 | `GameSessionSnapshotSchema2EventDefinitionTest` 證明同 ID definition mismatch 的 Schema 2 capture 被拒絕，且 active Frame 身分與 definitions list 仍相同（1/1）。Public save 先經 `GameSessionRuntime.captureSnapshot()`／model capture gate，再 encode/write；目前 GOAL_AWARE_DEPTH_V2 與 G-06 session policy 會在此之前拒絕 save，因此 repository zero-write 只能證明較早的 session gate，不能冒稱為 active-definition mismatch 的 AC9 專屬證據。維持 AC9 部分完成，不放寬 G-06／V2 continuation gate。 |
| AC10 V1-origin／contract | PASS | 本輪重跑 V1-origin guard、actor direct request 與 publish race 定向測試；V1 session 不能由兩個入口切入 V2，Schema 1 路徑維持既有語義。 |
| AC11 V1 provenance | PARTIAL | 找不到可信歷史 bytes／fingerprint baseline 的證據仍缺。 |
| AC12 Scope | PASS（本輪範圍） | 未新增 G-06／Event-News continuation，未改 UI。 |

## 驗證

定向 Maven 測試分批執行：

- `GameSessionSaveCodecTest`：7/7。
- `GameSessionSnapshotCaptureTest`：9/9。
- `GameSessionSnapshotSchema2EventDefinitionTest`：1/1。
- `GameSessionSnapshotSchema2TrackingProjectionTest`：1/1。
- `GameSessionSchema2InventoryTest`：1/1。
- `GameSessionPersistenceV2SaveGateTest`：1/1。
- `Schema2PublishValidationTest`：修正 clock lease 與 listener Error cleanup 後重跑，11/11。

以上共 31 個定向案例均有通過結果；最初合併執行時 publish 類別有 1 個 clock lease assertion 失敗，修正 authority monitor 範圍後通過。獨立 Reviewer 曾發現 listener Error 重複／遺漏通知、取代原始發布例外及清理 helper 吞掉 fatal Error；已逐項修正並 re-review，Recoverable Error cleanup subgate **PASS，無 P0／P1／P2／P3**。未執行完整 Maven suite、長時間測試或原生 UI。`git diff --check` exit 0；Git 對既有 LF 檔案顯示 LF→CRLF 工作樹警告，未做全工作樹換行正規化。

AC8 後續定向執行：

- `GameSessionSnapshotSchema2TrackingProjectionTest`：2/2 通過。此為新增後的獨立執行，不與上列 31 案合併宣稱同一次 run；跨本報告所列批次合計 33 個已記錄的定向通過結果。
- 窄範圍 Reviewer 審查測試與測試 bridge：無 P0／P1／P2／P3 findings。測試證明 ID-keyed alias 行為於 validation-only capture／codec／restore 後延續，並由 production order-management 管理 active B；不證明 tracker 原始 provenance，也不驗證 public V2 save/load/publish。

AC3 codec follow-up 定向執行：

- `GameSessionSaveCodecTest` 與 `GameSessionSnapshotSchema2ValidationTest`：17/17 通過。public Schema 2 encode/decode 保持語義 fingerprint；未知 schema 3 拒絕；live model capture 仍因 V2 sticky latch fail closed。
- 本次執行涵蓋 codec／capture gate，不代表完整 D2.3 regression matrix；正式 Schema 2 save／restore／publish 仍關閉。

## 追加驗證（2026-11-05）

本次依 D2.3 AC 矩陣分三次執行定向 Maven 測試：首批 16 類別 **86/86** 通過；另跑 `LaoWangActorContinuationTest` **3/3** 與 `GameSessionSchema2InventoryTest` **1/1**，合計 **18 類別、90 個測試通過，0 failures／errors／skips**。覆蓋 schema latch／actor direct request、codec／inspect／list、detached validation、generation／research／clock、Error cleanup、V1-origin、event definition 與 tracker alias。這不是完整 release gate 證據：Reviewer 隨後發現 AC2 public callback bypass；public V2 restore／publish 仍 fail closed，AC7／AC9 的具體 zero-write 路徑仍未由該失敗狀態隔離證明。

AC11 provenance 查核只找到目前工作樹內的程式與測試；Git 已追蹤清單未包含歷史 persistence source，工作樹也沒有可辨識的舊 V1 存檔樣本或舊 reader binary。因此未能建立 trusted historical bytes／fingerprint baseline，AC11 維持 **PARTIAL**，不以目前輸出代替歷史證據。

## AC2 rework 證據（2026-11-05）

- 依 `Phase 3B.8D.2.3-AC2-R1` 與 ADR「D2.3 public capture authority closure 增補」執行。保留舊 Supplier descriptor 作 fail-fast tombstone；正式無參數 capture API 設為 final，並保留固定 assembler 與 call-scoped capability。
- Schema 1／2 預期版本由 capability route 決定；capture 返回前，`StockMarketModel` 在 lifecycle lock 內用私有 sticky latch 核對 DTO schema，沒有呼叫可覆寫的 public latch getter。
- `GameSessionSnapshotSchema2ValidationTest`、`GameSessionSnapshotCaptureTest`、`GameSessionSnapshotV1OriginTest`、`GameSessionPersistenceV2SaveGateTest`：**24/24 通過，0 failures／errors／skips**。`mvn -q -DskipTests compile`：exit 0。
- Tombstone regression 驗證 V1 與 V2-latched model 均立即拒絕，Supplier 呼叫計數為 0；反射驗證 legacy descriptor 的 public/final/Deprecated 以及固定 capture API final。V1 fixed capture、validation-only Schema 2 capture、既有 child mutation/capture boundary 與 V2 save fail-closed 測試均通過。
- 首輪 tombstone／固定 capture API 定向執行 4 類別 24/24 通過、compile exit 0。完整 Terra Max review 發現兩個 runtime capture overload 可經 `withSessionLifecycle(Supplier<T>)` 虛擬派送繞過 root action；依 Architect 增補將 lifecycle authority 設為 final，保留方法體、descriptor、鎖序與一般 subclass hooks。
- 修正後定向執行 `GameSessionSnapshotSchema2ValidationTest`、`GameSessionSnapshotCaptureTest`、`GameSessionSnapshotV1OriginTest`、`GameSessionPersistenceV2SaveGateTest`、`GameSessionPersistenceServiceTest`、`GameSessionRuntimePublishGateRaceTest`、`GameSessionSnapshotRestoreTest`：**7 類別、37/37 通過，0 failures／errors／skips**；`mvn -q -DskipTests compile` exit 0。涵蓋 Supplier 0-call、final modifier、V1 fixed capture/save、V2 repository zero-write、publish race 與合法 restore。
- Source Javadoc 與 report 已修正 callback support 的過時說明。Terra Max Reviewer 對完整 D2.3 rework 範圍確認兩項 P1 與 callback 文案 P2 已解除，未發現新增 P0／P1／P2／P3；Reviewer 未重跑測試，核對 7 份 Surefire 報告合計 37/37。**AC2-R1 獨立 review PASS；**正式 V2 save/load/publish、AC4／AC7／AC9、AC11 不因本修正而改變。

## 尚未完成與風險

- AC8 語義已決；若未來要求辨識或阻止委託世代 alias，需 Architect 重開 order identity、API／ownership、schema／fingerprint 與 migration 決策。
- 歷史 V1 provenance 仍為 PARTIAL；沒有執行舊 reader binary 的證據，不宣稱舊程式拒讀已實測。
- AC2-R1 已有獨立 Terra Max review PASS，無未解 P0–P3。外部 subclass 是否依賴 final 化的 lifecycle／capture override 未知，source／binary 相容性未驗證。AC4 正式 public Schema 2 restore／publish 尚未開放；AC7 tracker-specific repository zero-write 與 AC9 active-definition mismatch 的 save zero-write 證據仍未隔離完成。本次測試不代表正式 V2 save/load/publish 成功。
- 歷史 V1 provenance 缺少可信來源，AC11 維持 PARTIAL；本次 Reviewer 僅審查 recoverable Error cleanup 子範圍，尚未審完整 D2.3 phase。
- 工作樹包含大量既有 dirty／untracked 檔案；本報告只記錄 D2.3 局部證據，不代表 repository-wide clean diff。

## 下一步

1. 補完 AC4、AC7、AC9 未完成的正式路徑證據；不可用 validation-only bridge 代替 public Gate。
2. 若使用者提供可信舊 reader／V1 檔案或權威來源，驗證並記錄 provenance；否則維持 AC11 PARTIAL。
3. AC4／AC7／AC9 與可信 V1 provenance 證據到位後，對整個 D2.3 release gate 作 final Reviewer/re-review；此前保持正式 Schema 2 save/load/publish fail closed。
