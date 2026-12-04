# Phase Specification：3B.8D.2.2 — Schema 2 Actor Continuation Validation Path

## Phase Status

- Phase ID：`3B.8D.2.2`
- 狀態：D2.2 implementation Gate PASS（最終 Terra Max 獨立複審 PASS，無未解 P0/P1）；AC1–3、5–12 PASS，AC4 歷史 V1 provenance PARTIAL；P2 residual 已記錄。正式 V2 save/load/publish 仍待 D2.3。
- Architecture Decision：[3B.8D ADR 與 D2.2 validation-only 增補](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)
- Dependencies：D2.1 actor memory seam PASS；D2.0 state/lock audit PASS；Persistence V1 freeze contracts

## Goal

以同一 `POST_SETTLEMENT` 切面將 D2.1 Lao Wang actor continuation 加入 schema 2 snapshot，完成 projection consistency、fingerprint、schema-aware codec core、exact detached restore/recapture 與 generation publish evidence，同時保留 D2.3 前正式 V2 save/load/publish fail closed。

## In Scope

1. **Schema 2 snapshot、projection 與 fingerprint**
   - 新增版本化 `laoWangDepthV2Continuation` extension。V1 snapshot shape/fingerprint 保持不變；未曾啟用 V2 的場次仍為 schema 1，V2-ever（包含目前 OFF）只能由 schema 2 表示。
   - 同一 immutable actor bundle 產生或交叉驗證 V1-compatible projections；不得用多次 child-owner live reads 拼成權威狀態。
   - Schema 2 fingerprint 包含所有 exact actor continuation、以及有順序語義的 queue/window/contributor/cache；V1 canonical sorting 與 fingerprint 規則不變。

2. **Codec 與版本核心**
   - Envelope 保持 version 1，依 snapshot schema 嚴格分派 schema 1/2。
   - Schema 2 extension 欄位必填；驗證 envelope/payload schema、checksum、actor mode/latches、重複 projection、enum、bounds 與未知版本。
   - Production package-private codec core 支援 schema 2，但 D2.2 的 public encode/decode 對 schema 2 fail closed；schema 2 round trip 只由 test-source bridge 驗證。

3. **Detached restore、recapture 與 generation publish evidence**
   - 先完整驗證 wire DTO，再建立 detached model；schema 2 使用 D2.1 exact actor seam，不先套用 lossy V1 actor projection。
   - 同一 schema-aware assembler 進行 detached recapture、fingerprint、projection 及 actor/account/order graph 驗證；無效輸入不能產生可 publishable detached session。
   - 使用既有 generation-checked publish 核心驗證 success/stale/pre-commit failure 與舊 session 保留；D2.2 僅透過 validation-only test bridge 執行。

4. **正式 gate 保持關閉**
   - 兩個 `GameSessionPersistenceService.save` overload、public model/root capture、public codec encode/decode、正式 restore/load 與 `GameSessionRuntime.publish` 在 D2.3 前仍拒絕 V2/schema 2。
   - Save service 在 codec/repository I/O 前明確 fail closed；不得只依賴 repository byte sink 或 detached flag。

## Out of Scope

- D2.3 正式開放 V2 save/load/publish，或移除 V2 sticky no-save/capture gate。
- 修改 schema 1 payload shape、fingerprint 或 decode 語義；自動升級 V1 或降寫 V2 為 V1。
- 其他 actor continuation、玩法／交易行為、tick replay、下單／撮合／結算、UI、G-06。
- 改寫 repository 為領域感知元件；`GameSaveRepository` 保持 byte-oriented。

## Architecture Decision Reference

- [ADR 3B.8D](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)：schema 2 actor state、same-cut projection、lock order 與條件式 save-gate release。
- ADR「D2.2 validation-only 邊界增補」與「detached ownership 與 commit 前驗證增補」：validation-only bridge、token ownership、鎖內 gates/recheck、clock lease 與 commit cleanup。
- [D2.0 audit](PHASE_3B_8D_2_0_LAO_WANG_STATE_LOCK_AUDIT_REPORT.md)：actor ownership、root → model lifecycle → OrderBook → actor lock order。
- [D2.1 report](PHASE_3B_8D_2_1_LAO_WANG_ACTOR_MEMORY_SEAM_REPORT.md)：exact actor bundle、detached-only restore、loaded-V1 guard；獨立 Reviewer Gate PASS，無 findings。
- Persistence V1 freeze、codec、detached restore、atomic publish contracts：V1 相容與 session ownership 的限制來源。

## Dependencies

- **已通過進場 Gate：D2.1 independent Reviewer PASS。** Final re-review 無 P0/P1/P2/P3 findings。
- D1 exact Belief/Goal continuation seam 與 D2.0 owner/lock audit PASS。
- ADR validation-only boundary addendum 已採用；任何實作若需要放寬 public capture/save/codec/load/publish gate，立即停止並重開 ADR。
- 發現 D2.0 清單外 actor owner、lock-out mutation、反向鎖序、非空 `GOAL_SHADOW` 或無法用同一 bundle 驗證 projection 時，停止相關部分並重開 ADR。

## Affected Modules／Files／Contracts

- `persistence/snapshot/GameSessionSnapshot.java`：新增 schema 2 extension；schema 1 serializer 不輸出 extension。
- `persistence/capture/GameSessionSnapshotService.java`：使用單一 Lao Wang actor bundle 建立 schema 2 與 V1-compatible projection。
- `model/StockMarketModel.java`、`model/agent/LaoWangRuntime.java`：沿用 D2.1 capture/restore seam；只新增符合 ADR 的 validation-only capability/bridge，不新增一般 V2 capture API。
- `model/belief/ActorBeliefEngine.java`、`model/agent/LaoWangBeliefRuntime.java`、`model/agent/LaoWangGoalDecisionCoordinator.java`、`model/agent/NamedAgentRuntime.java`：提供純 DTO owner invariant 驗證，供建立 detached model 前使用；compatibility Goal owner/sequence 驗證由 prevalidator 與實際 restore 共用。
- `model/DetachedSchema2RecaptureVerifier.java`：提供固定用途的 detached schema 2 recapture 驗證；只回報成功／失敗，不回傳 snapshot、capability 或 caller-supplied callback。
- `persistence/validation/GameSessionSnapshotValidator.java`、`snapshot/GameSessionSnapshotFingerprint.java`、`continuation/GameplayContinuationFingerprint.java`：schema-aware owner/projection validation 與 fingerprint；schema 2 保留 order sequence↔age/placement 關係，V1 semantics 不變。
- `persistence/codec/GameSessionSaveCodec.java`：schema 1/2 共用 codec core；schema 2 在 DTO 建立前檢查巢狀 required fields、型別與原始 bounds；public encode/decode 在 D2.2 對 schema 2 fail closed。
- `persistence/restore/DetachedRestoredGameSession.java`、`GameSessionSnapshotPreValidator.java`、`GameSessionSnapshotRestoreService.java`、`RestoredWorldValidator.java`：非公開 schema 2 token factory/ownership、模型建立前 DTO validation、exact detached restore/recapture；正式 public load 仍拒絕。
- `persistence/service/GameSessionPersistenceService.java`：兩個 save overload 在 codec/repository 前 fail closed。
- `persistence/session/GameSessionRuntime.java`：public publish 僅接受 schema 1，於 new-model lifecycle boundary 內重查 latch/origin gate；validation-only schema 2 在 commit 前 exact recheck 並維持 atomic cleanup。
- Schema 2 detached validation clock lease：沿用 restore clock anchor 至 commit recheck 完成；本 Phase 已驗收的 success、stale、`SessionPublishException`／`RuntimeException` failure 與 dispose 路徑明確釋放。任意 JVM `Error` 的清理未獲證據，見 P2 residual；V1 clock 行為不變。
- `persistence/repository/GameSaveRepository.java`、`FileGameSaveRepository.java`：預期不需改動。
- 對應 persistence capture/codec/restore/session publish 定向測試、test-source validation bridges、spec/report 與 architecture/gap evidence。

如 validation-only capability 無法避免外洩或 bridge 無法共用 production core，停止相關實作，不得增加 public boolean、system property、任意 callback 或測試專屬替代 assembler。

## Acceptance Criteria

1. V2-ever continuation 僅由 schema 2 extension 表示；一般 session 保持 schema 1，Envelope version 保持 1。
2. Schema 2 精確保存 D2.1 bundle 中所有可達 Lao Wang state：model/actor latch、active/requested mode/ticks、Belief raw values/evidence/contributors/counters、Goal ordered window/two-way cooldown/cache/sequences、ordered own-execution queues、Goal-aware/compatibility/handoff、risk、shared lifecycle policy clocks/cache、support state。
3. V1 projections 與 schema 2 extension 由同一 immutable actor bundle、同一 capture cut 產生或交叉驗證；schema 1 canonical ordering 不當作 exact-state authority。
4. Schema 1 payload shape/bytes 與 semantic/continuation fingerprints 維持既有行為；目前沒有可追溯的修改前 bytes 與 fingerprint fixture 時，AC4 歷史相容性證據標 PARTIAL，不得把目前輸出當歷史 golden；不序列化空 schema 2 extension。
5. Schema 2 在 DTO 建立前對巢狀 required key（僅 DTO 真正保留 null 的 nullable 欄位可明確為 null）、JSON 型別、原始數值範圍、constructor-normalizing raw text（包含 null→empty 欄位）、envelope/payload schema 與 checksum fail closed；enum-typed 欄位由嚴格 DTO decode 拒絕，String 編碼的 enum 由 DTO validator 在 detached model 建立前拒絕。Projection、owner、latch 與其他 DTO invariants 在 DTO 建立後、detached model 建立前驗證；不可用 Jackson coercion、constructor clamp、trim/strip/default、排序或濾除把不合法 wire input 正規化為有效狀態。Belief raw continuation 與 policy/view 一致，Goal coordinator window/cache bounds 於建立 detached model 前驗證。
6. Schema 2 的 actor、belief latch 必須都為 true 且相同；model latch 可獨立為 true 或 false。model-only 組合在建立 detached model 前拒絕。所有 compatibility `NamedAgentRuntime` current/history Goal owner、symbol、sequence、progress 等 exact DTO invariants 由 prevalidator 與實際 restore 共用且在建立 detached model 前驗證。
7. Schema 2 全部可表達的 V1-compatible projections（Goal evidence、Risk、pending observation/Goal、Goal progress/history/counters 與 Belief queues/views）由同一 immutable actor bundle 建立或完整交叉驗證；validation-only restore 先完成 DTO/graph-input validation，再 exact restore。`lastEvaluation.progress` 保留 settlement 前 cache；`lastProgress` 可能是 settlement 後 sample，也可能因 terminal Goal／current Goal 清除而保留較早的歷史 sample。DTO prevalidation 與 restore 共用同一規則：current nonterminal Goal 的 progress 必須符合 settled account；terminal Goal 的 progress 依 Goal 與自身 settled-share sample 驗算，不要求等於目前 account；current Goal 為 null 時允許保留自洽歷史 progress。V1-compatible `GoalSnapshot.progress` 仍由同切面 account 重算，不用 actor cache 覆寫。Schema 2 token 在 commit 前不向 app 暴露 model、source DTO、fingerprint 或 consume method；publish 前同一 source/assembler 下 exact recapture、projection/object graph 驗證，失配拒絕。
8. Generation validation 覆蓋 success、stale generation、驗證失敗、`SessionPublishException`／`RuntimeException` activation/pre-commit failure、generation overflow 與 post-commit cleanup；本 Phase 驗收的 reference swap 前失敗維持舊 session/generation 並 dispose candidate/release clock lease；成功只遞增一次。任意 JVM `Error` 路徑未證實，列於 P2 residual。
9. D2.2 結束時 public capture 在 callback 前後、持有 lifecycle/OrderBook lock 時檢查 V2 latch；callback 期間 direct child restore 將該次 capture fail closed。第二次檢查後才變更的 V2 mutation 與 capture 有明確線性化順序。Public publish 僅接受 schema 1 且在 new-model lifecycle lock 內重查 V2 latch/origin；未知 schema、schema 2/V2 均 fail closed。兩個 save overload 對 active V2 與 V2→OFF 在 codec/repository I/O 前拒絕，repository write count 為 0。
10. Validation-only route 綁定 model/lifecycle/OrderBook/quiescent boundary；Schema 2 token 只能由 restore package 非公開工廠建立，model/DTO/capability 無一般 caller 可達 alias；使用 opaque、不可外洩且呼叫完即失效的 capability，不接受 boolean、system property 或任意 callback bypass。V1 detached-session constructor 僅限 restore package，避免一般 caller 以 current model 建立 alias token。

11. Schema 2 live capture 由同切面 OrderBook 投影 actor order age／placement tracking：existing same-owner working order 保留原值；不存在的 order ID 只從 immutable schema 2 projection 省略，不修改 live tracker；tracking key 指向 foreign-owner working order 時 capture 失敗。Wire/DTO validator 仍拒絕 orphan／foreign-owner key；V1 capture 與 fingerprint 不變。
12. Schema 2 fingerprint 對 actor order age 與 placement tick 以穩定 working-order sequence 保留各自對應；同值互換到不同委託必須產生不同 fingerprint。V1 fingerprint 規則完全不變。

## Test Strategy 與 Expected Evidence

- Snapshot/fingerprint：同切面 projection 一致性（包含 Goal evidence/Risk/pending/progress/counters）、actor/belief/model latch 合法組合、V2→OFF 仍 schema 2、ordered collection/cache 敏感度、order sequence↔age/placement 對應互換會改 fingerprint；normal-fill orphan projection 後 live map 原值不變；terminal Goal after-fill 與 V2→OFF 無 current Goal 的 historical progress 都可 exact capture/restore，projection progress 仍依 settled account 計算。
- Codec：V1 public round trip；schema 2 core round trip；巢狀 nullable key 缺漏、constructor-normalizing raw null/trim（包含 actor `phase` 與 Belief own-execution `reason`）、錯誤 JSON 型別、raw clamped bounds 在 DTO 建立前 fail closed；enum-typed 欄位於 DTO decode 拒絕，String 編碼的 enum 於 DTO validator、detached model 建立前拒絕；projection／owner／latch invariants 在 DTO 建立後、detached model 建立前 fail closed；wire orphan tracking 仍拒絕；public schema 2 encode/decode rejection。V1 coercion/decode policy 不變。
- Restore：V1 public restore regression；schema 2 exact restore→same assembler recapture；dormant compatibility wrong owner/sequence 在 model allocation 前拒絕；無效 DTO 不產生可 publish token；mutation-after-restore 在 commit recheck 被拒絕；graph consistency。
- Save gate：active V2 及 V2→OFF 各測兩個 save overload；repository write count 保持 0。
- Publish core：success/stale/invalid detached/public latch race/unknown schema/pre-commit failure/overflow/post-commit cleanup；驗證 old session/generation 與 token/candidate/clock lease。
- Clock：使用可前進 controllable clock，含 journal age、非空 retail tracked-order age 與 market-maker age；未修改 candidate 在 commit recheck 可通過，成功 publish 後 clock 恢復流動；V1 clock 行為回歸。
- 最新受影響範圍合併定向批次：11 類別 `59/59`（含 terminal/historical progress、raw null、public capture latch race、real-fill orphan projection、clock age/publish recheck）。完整 Maven suite、long-run、UI/native acceptance 未執行。
- 專用 `GameSessionPersistenceV2SaveGateTest` 已覆蓋兩個 save overload 在 active V2 與 V2→OFF 下的四種 0-write 組合；一般 `GameSessionPersistenceServiceTest` regression 類別未納入本次 59 項批次。
- 只跑上述受影響定向測試與必要強制重編譯；不跑全 Maven suite、long-run 或 UI/native acceptance。
- Evidence 包含 AC1-12 mapping、可追溯 V1 bytes/fingerprint baseline（若無可信歷史來源，AC4 bytes 與 fingerprint provenance 均標 PARTIAL）、capability/token/lock cut trace、schema 2 raw JSON/owner invariant/projection mapping、測試 bridge 共用 production core、gate matrix、generation/old-session/candidate/clock cleanup evidence、`git diff --check` 與 Terra Max 獨立 Reviewer Gate。
- 若沒有歷史舊版 reader binary，不得宣稱已執行舊版 runtime 拒讀；記錄為 D2.3 release evidence 限制。

## Risks、Rollback 與 Residuals

- 以第二次 live read 取得 V1 projection 會產生跨 owner 混合切面；exact bundle 必須是 single authority。
- 漏存 Goal window、queue/contributor 順序、雙向 cooldown 或同 tick cache 會造成 fingerprint 相同但續跑分歧。
- schema 1 serializer 意外輸出 `null` extension 會破壞 frozen payload shape。
- 將 V2 gate 只移至 persistence service，或 capability 外洩，可能提前開啟正式 save route。
- public codec/publish 即使仍為 schema 2 fail closed，也須對 V2→OFF 檢查 sticky latch；不能只檢查目前 mode。
- Rollback：移除 D2.2 schema 2 DTO/core/validation bridge 並回到 V1 codec/restore/public routes；保留 D2.1 seam，所有 V2 gates 維持 fail closed。
- Residual：舊版 reader binary 可用性未確認，留至 D2.3 release review。
- P2 residual：`GameSessionRuntime` 的 publish 邊界以 `SessionPublishException`／`RuntimeException` 處理 pre-commit cleanup；若可覆寫的 `withSessionLifecycle` 或 activation callback 丟出任意 JVM `Error`，目前沒有證據證明 root lifecycle 一定回復 ACTIVE，或在 swap 前一定 abort candidate 並釋放 clock lease。59 個定向測試沒有覆蓋此 Error 路徑；D2.3 開放正式 V2 publish 前須決定是否支援並補相應 cleanup evidence。本 Phase 不宣稱此 Error recovery 已驗證。

## Open Questions 與 Implementer Boundary

- Historical legacy reader executable 是否存在，待檢查 repo/artifacts；若沒有，只記錄 contract-level old-reader rejection，不聲稱 runtime binary proof。
- 找不到修改前可信的 V1 payload bytes 與 fingerprint provenance 時，AC4 歷史相容性證據均標記 PARTIAL；不得以目前輸出自行建立歷史 golden。
- 首輪 D2.2 reviewer report 有 6 個 P1 與 2 個 P2；第一次複審另找到 3 個 P1 與 2 個 P2，均已處理。最終完整複審確認驗證時序文件已更正，Gate PASS、無未解 P0/P1；任意 `Error` cleanup 的 P2 residual 列為 D2.3 前 follow-up。
- AC4 的歷史 V1 payload bytes 與 semantic/continuation fingerprint provenance 仍未確認；AC8 的三類相對 age 已加入 controllable-clock publish recheck fixture。Order restore seam 可重用 terminal ID，orphan projection 等價目前只涵蓋一般 gameplay UUID 不重用路徑，D2.3 前須裁定。
- 本次工作樹包含大量既存 dirty/untracked 檔案；獨立 Reviewer 僅審查 D2.2 scope，無法提供 repository-wide clean-baseline diff 證據。未清理或覆寫其他工作樹內容。
- V1 token constructor 已收緊為 restore-package-only；專案內沒有外部呼叫者證據，外部 source/binary compatibility 未驗證。低階 public model lifecycle API 的任意組合不在本 Phase 的 ownership claim 內。
- 僅實作 schema 2 persistence validation core 與 test-source bridge；不得解禁正式 V2 save/load/publish、修改 schema 1 或擴展到其他 actor/UI。
- 本 Phase 涉及 persistence/concurrency 高風險修復；獨立 Reviewer 必須對完整 phase、AC1-12、code diff 與本輪測試證據重新審查。
- 發現 architecture/contract/scope conflict，立即停止相關部分並更新 ADR/spec；未解 P0/P1 不得宣告 Done。
